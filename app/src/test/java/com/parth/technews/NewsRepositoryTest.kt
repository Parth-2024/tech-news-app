package com.parth.technews

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.emptyPreferences
import com.parth.technews.data.Downloads
import com.parth.technews.data.EditionRow
import com.parth.technews.data.GuideRow
import com.parth.technews.data.Headlines
import com.parth.technews.data.NewsDao
import com.parth.technews.data.NewsRepository
import com.parth.technews.data.Photos
import com.parth.technews.data.RankedModel
import com.parth.technews.data.SavedRow
import com.parth.technews.data.Settings
import com.parth.technews.data.Source
import com.parth.technews.data.Story
import com.parth.technews.data.paidModels
import com.parth.technews.data.unconfirmed
import com.parth.technews.data.bestAt
import com.parth.technews.data.ranked
import com.parth.technews.data.startPair
import com.parth.technews.data.moves
import com.parth.technews.data.readEdition
import com.parth.technews.data.search
import java.io.IOException
import java.time.LocalTime
import java.time.ZonedDateTime
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class NewsRepositoryTest {
    private val photos = FakePhotos()
    private val guideText = javaClass.getResource("/models.json")!!.readText()
    private val files = mutableMapOf("news.json" to news("2026-12-29"), "models.json" to guideText)
    private val morning = ZonedDateTime.parse("2026-12-29T08:00:00+05:30[Asia/Kolkata]")

    private fun news(date: String, url: String = "https://a.com/1") = """{"schema":1,"edition":"$date","extra":true,"stories":[
        {"id":"1","headline":"H","summary":"S","why":"W","topic":"AI","source":"A","url":"$url","published_at":"2026-12-28T10:00:00+00:00"},
        {"id":"2","headline":"H","summary":"S","why":"W","topic":"AI","source":"A","url":"javascript:alert(1)","published_at":"x"}]}"""

    private fun settings() = Settings(MemoryStore())

    private fun repository(settings: Settings = settings()) =
        NewsRepository(FakeDao(), Downloads { files[it] ?: throw IOException("offline") }, settings, photos)

    @Test fun `the job's real guide can be read`() = runTest {
        val news = repository()
        assertTrue(news.refresh())
        val guide = news.guide.first()!!
        assertEquals(8, guide.fields.size)
        assertTrue(guide.fields.all { it.top.size == 3 && (it.free.isNotEmpty() || it.noFree != null) })
        for (field in guide.fields) {
            assertTrue(field.id, field.paid.isNotEmpty() && field.paid.all { it.access == "paid" } && field.free.all { it.access == "free" })
            assertTrue(field.id, (field.paid + field.free + field.unconfirmed).map { it.name }.containsAll(field.top.map { it.name }))
        }
        assertTrue(guide.fields.flatMap { it.top + it.paid + it.free }.all { it.cost != null && it.costNote != null })
    }

    @Test fun `a newer version is offered only from the app's own releases`() = runTest {
        fun file(code: Int, url: String) = """{"schema":1,"version_code":$code,"version_name":"9.0","url":"$url"}"""
        val own = BuildConfig.RELEASES_URL + "download/v9.0/tech-news.apk"
        val news = repository()
        assertTrue("a missing file is not a failure", news.refresh())
        assertNull(news.update(5).first())
        files["app.json"] = file(6, own)
        news.refresh()
        assertEquals(own, news.update(5).first()!!.url)
        assertNull("already installed", news.update(6).first())
        for (bad in listOf(file(9, "https://evil.example/a.apk"), "<html>")) {
            files["app.json"] = bad
            news.refresh()
            assertEquals("the last good file stays", 6, news.update(5).first()!!.versionCode)
        }
    }

    @Test fun `a guide saved before the paid list still sorts its top three`() = runTest {
        val news = repository().apply { refresh() }
        for (field in news.guide.first()!!.fields) {
            val old = field.copy(paid = emptyList())
            assertEquals(field.top.filter { it.access == "paid" }, old.paidModels)
            assertEquals(field.unconfirmed, old.unconfirmed)
        }
    }

    @Test fun `the widget waits for the reader's time, then puts favourites first`() = runTest {
        fun story(id: String, topic: String) =
            """{"id":"$id","headline":"H","summary":"S","why":"W","topic":"$topic","source":"A","url":"https://a.com/$id","published_at":"x"}"""
        files["news.json"] = """{"schema":1,"edition":"2026-12-29","stories":[${story("1", "Security")},${story("2", "AI")}]}"""
        val settings = settings()
        val news = repository(settings)
        val now = MutableStateFlow(morning.withHour(6))
        assertEquals("nothing downloaded", Headlines(null, null), news.headlines(now).first())
        news.refresh()
        assertEquals(Headlines(null, LocalTime.of(7, 0)), news.headlines(now).first())
        now.value = morning
        settings.setFavourite("AI", true)
        val shown = news.headlines(now).first()
        assertEquals(listOf("2", "1"), shown.edition!!.stories.map { it.id })
        assertNull(shown.arrivesAt)
    }

    @Test fun `a tapped headline finds its story in any edition here`() = runTest {
        val news = repository().apply { refresh() }
        assertEquals("1", news.story("1")?.id)
        assertNull(news.story("gone"))
    }

    @Test fun `a recording must come from the app's own releases`() = runTest {
        fun story(id: String, audio: String) =
            """{"id":"$id","headline":"H","summary":"S","why":"W","topic":"AI","source":"A","url":"https://a.com/$id","published_at":"x","audio":"$audio","audio_seconds":61}"""
        val own = BuildConfig.RELEASES_URL + "download/audio/1.mp3"
        files["news.json"] = """{"schema":1,"edition":"2026-12-29","stories":[${story("1", own)},${story("2", "https://evil.example/2.mp3")}]}"""
        val news = repository().apply { refresh() }
        val stories = news.editions.first().single().stories
        assertEquals(listOf(own, null), stories.map { it.audio })
        news.save(stories[0], 1)
        assertEquals("a saved story keeps its recording", stories[0], news.saved.first().single())
    }

    @Test fun `the headlines recording must come from the app's own releases too`() {
        fun edition(audio: String) = news("2026-12-29").replaceFirst("{", """{"headlines_audio":"$audio",""")
        val own = BuildConfig.RELEASES_URL + "download/audio/h.mp3"
        assertEquals(own, readEdition(edition(own)).headlinesAudio)
        assertEquals(null, readEdition(edition("https://evil.example/h.mp3")).headlinesAudio)
    }

    @Test fun `a story saved before its recording was ready gets it later`() = runTest {
        fun edition(extra: String) =
            """{"schema":1,"edition":"2026-12-29","stories":[{"id":"1","headline":"H","summary":"S","why":"W","topic":"AI","source":"A","url":"https://a.com/1","published_at":"x"$extra}]}"""
        val own = BuildConfig.RELEASES_URL + "download/audio/1.mp3"
        files["news.json"] = edition("")
        val news = repository()
        news.refresh()
        news.save(news.editions.first().single().stories.single(), 5)
        files["news.json"] = edition(""","audio":"$own","audio_seconds":61""")
        news.refresh()
        assertEquals(own to 61, news.saved.first().single().run { audio to audioSeconds })
    }

    @Test fun `missed days are fetched and one bad day doesn't stop the rest`() = runTest {
        files["editions/index.json"] = """{"schema":1,"editions":["2026-12-29","2026-12-28","2026-12-27","2026-12-26","2026-12-25"]}"""
        files["editions/2026-12-28.json"] = news("2026-12-28")
        files["editions/2026-12-27.json"] = "<html>"
        files["editions/2026-12-26.json"] = news("2026-12-01")
        files["editions/2026-12-25.json"] = news("2026-12-25")
        val news = repository()
        assertTrue(news.refresh())
        assertEquals(listOf("2026-12-29", "2026-12-28", "2026-12-25"), news.editions.first().map { it.edition })
        assertEquals("2026-12-29", news.editionAt(morning)!!.edition)
    }

    @Test fun `a broken list of days changes nothing`() = runTest {
        for (bad in listOf("<html>", """{"schema":1,"editions":["../models"]}""")) {
            files["editions/index.json"] = bad
            val news = repository()
            assertTrue(news.refresh())
            assertEquals(1, news.editions.first().size)
        }
    }

    @Test fun `the announced edition starts with a favourite topic`() = runTest {
        files["news.json"] = """{"schema":1,"edition":"2026-12-29","stories":[${listOf("Security", "AI", "Security", "Science").mapIndexed { i, topic ->
            """{"id":"$i","headline":"H","summary":"S","why":"W","topic":"$topic","source":"A","url":"https://a.com/$i","published_at":"x"}"""
        }.joinToString()}]}"""
        val settings = settings()
        val news = repository(settings).apply { refresh() }
        settings.setFavourite("AI", true)
        settings.setFavourite("Science", true)
        assertEquals(listOf("1", "3", "0", "2"), news.editionAt(morning)!!.stories.map { it.id })
        settings.setFavourite("AI", false)
        assertEquals(setOf("Science"), settings.favourites.first())
    }

    @Test fun `only https stories are kept`() = runTest {
        val news = repository().apply { refresh() }
        assertEquals(listOf("1"), news.editionAt(morning)!!.stories.map { it.id })
    }

    @Test fun `offline keeps the last edition`() = runTest {
        val news = repository().apply { refresh() }
        files.clear()
        assertFalse(news.refresh())
        assertEquals("2026-12-29", news.editionAt(morning.plusDays(1))!!.edition)
    }

    @Test fun `a broken file changes nothing and the other file still arrives`() = runTest {
        for (bad in listOf("<html>", "{}", news("not a date"), news("2026-12-29", "http://a.com"))) {
            files["news.json"] = bad
            val news = NewsRepository(FakeDao(), Downloads { files[it] ?: throw IOException("missing") }, settings(), photos)
            assertFalse(news.refresh())
            assertNull(news.editionAt(morning))
            assertNotNull(news.guide.first())
        }
    }

    @Test fun `a later time does not hide an edition that was shown`() = runTest {
        val settings = settings()
        val news = repository(settings).apply { refresh() }
        news.markShown(news.editionAt(morning)!!)
        settings.setRevealTime(LocalTime.of(21, 0))
        assertNotNull(news.editionAt(morning))
        assertEquals(LocalTime.of(21, 0), settings.revealTime.first())
    }

    @Test fun `saved stories stay after their edition is gone`() = runTest {
        val news = repository().apply { refresh() }
        val story = news.editionAt(morning)!!.stories.first()
        news.save(story, 1)
        assertEquals(listOf(story), news.saved.first())
        assertEquals(setOf(story.id), photos.kept)
        news.unsave(story.id)
        assertTrue(news.saved.first().isEmpty())
        assertTrue(photos.kept.isEmpty())
    }

    @Test fun `photo and sources are read and saved, and unsafe ones are dropped`() = runTest {
        val extra = """"image":"https://a.com/p.jpg","sources":[{"id":"1","name":"A","url":"https://a.com/1"},{"id":"2","name":"B","url":"http://b.com"}],"id":"1""""
        files["news.json"] = news("2026-12-29").replaceFirst(""""id":"1"""", extra)
        val news = repository().apply { refresh() }
        val story = news.editionAt(morning)!!.stories.first()
        assertEquals("https://a.com/p.jpg", story.image)
        assertEquals(listOf(Source("A", "https://a.com/1")), story.links)
        news.save(story, 1)
        assertEquals(listOf(story), news.saved.first())
    }

    private fun week(url: String = "https://a.com/1") = """{"schema":1,"week":"2026-12-27","stories":[{"day":"2026-12-26","recap":"R","story":
        {"id":"1","headline":"H","summary":"S","why":"W","topic":"AI","source":"A","url":"$url","published_at":"x"}}]}"""

    @Test fun `the weekly recap waits for the reader's time on Sunday`() = runTest {
        files["week.json"] = week()
        val news = repository()
        val now = MutableStateFlow(ZonedDateTime.parse("2026-12-27T06:59:00+05:30[Asia/Kolkata]"))
        assertNull("nothing downloaded", news.week(now).first())
        assertTrue(news.refresh())
        assertNull(news.week(now).first())
        now.value = now.value.plusMinutes(1)
        assertEquals("2026-12-21", news.week(now).first()!!.monday)
    }

    @Test fun `a recap story gets the recording made after the recap`() = runTest {
        val own = BuildConfig.RELEASES_URL + "download/audio/1.mp3"
        files["week.json"] = week()
        files["news.json"] = news("2026-12-29").replaceFirst(""""id":"1"""", """"id":"1","audio":"$own"""")
        val news = repository().apply { refresh() }
        assertEquals(own, news.week(MutableStateFlow(morning)).first()!!.stories.single().story.audio)
    }

    @Test fun `a missing or broken recap changes nothing else`() = runTest {
        val news = repository()
        assertTrue("no recap has been made yet", news.refresh())
        for (bad in listOf("<html>", week("javascript:alert(1)"), week().replace("2026-12-27", "soon"))) {
            files["week.json"] = bad
            assertTrue(news.refresh())
            assertNull(news.week(MutableStateFlow(morning)).first())
        }
        assertNotNull(news.guide.first())
    }

    @Test fun `each field names its best ranked model that moved`() = runTest {
        val news = repository().apply { refresh() }
        val guide = news.guide.first()!!
        val field = guide.fields.first()
        fun model(name: String, rank: Int, change: Int? = null, isNew: Boolean = false) = field.top[0].copy(name = name, rank = rank, change = change, isNew = isNew)
        val still = field.copy(top = listOf(model("a", 1, 0), model("b", 2)), paid = emptyList(), free = emptyList())
        val moved = still.copy(paid = listOf(model("c", 5, isNew = true), model("d", 4, -2)))
        val low = still.copy(free = listOf(model("e", 11, isNew = true)))
        assertEquals(listOf("d"), guide.copy(fields = listOf(still, moved, low)).moves().map { it.second.name })
    }

    @Test fun `explained words stay with a saved story`() = runTest {
        files["news.json"] = news("2026-12-29").replaceFirst(""""source"""", """"terms":[{"term":"CLI","meaning":"Typed commands."}],"source"""")
        val news = repository()
        news.refresh()
        news.save(news.story("1")!!, 1)
        assertEquals(listOf("CLI" to "Typed commands."), news.saved.first().single().terms.map { it.term to it.meaning })
        assertTrue(readEdition(news("2026-12-29")).stories.single().terms.isEmpty())
    }

    @Test fun `two models can be compared`() = runTest {
        val news = repository()
        news.refresh()
        val real = news.guide.first()!!
        assertTrue(real.compare.map { it.model.name }.containsAll(real.fields.flatMap { it.top }.map { it.name }))
        assertTrue(real.fields.all { field -> field.top.all { real.ranked(it.name)!!.ranks[field.id] == it.rank } })
        val (daily, coding) = real.fields
        fun ranked(name: String, vararg ranks: Pair<String, Int>) = RankedModel(daily.top[0].copy(name = name), mapOf(*ranks))
        val guide = real.copy(compare = listOf(ranked("a", daily.id to 3), ranked("b", daily.id to 1, coding.id to 1), ranked("c", coding.id to 2), ranked("d")))
        assertEquals("b" to "a", guide.startPair(daily))
        assertEquals("c" to "b", guide.startPair(daily, "c"))
        assertEquals("b" to "c", guide.startPair(coding, "gone"))
        assertEquals(listOf(daily, coding) to 1, guide.bestAt(guide.ranked("b")!!))
        assertNull(guide.bestAt(guide.ranked("d")!!))
        assertNull("a guide from an older version", guide.copy(compare = emptyList()).startPair(daily))
    }

    private fun withEvening(date: String, id: String = "9", url: String = "https://a.com/9") = news(date).replaceFirst("{", """{"evening":[
        {"id":"$id","headline":"Outage","summary":"S","why":"W","topic":"AI","source":"A","url":"$url","published_at":"x"}],""")

    @Test fun `an evening update is told once, in the evening, and not after it was seen`() = runTest {
        val settings = settings()
        val news = repository(settings)
        news.refresh()
        val evening = morning.withHour(19)
        assertTrue("a quiet day", news.eveningNews(evening).isEmpty())
        files["news.json"] = withEvening("2026-12-29")
        news.refresh()
        assertEquals(listOf("9"), news.eveningNews(evening).map { it.id })
        assertTrue("too late at night", news.eveningNews(morning.withHour(22)).isEmpty())
        assertTrue("the next day", news.eveningNews(evening.plusDays(1)).isEmpty())
        settings.setRevealTime(LocalTime.of(20, 0))
        assertTrue("before the reader's time", news.eveningNews(evening).isEmpty())
        news.markEveningTold(evening)
        assertEquals("nothing was told yet", 1, news.eveningNews(morning.withHour(20)).size)
        news.markShown(news.edition(MutableStateFlow(morning.withHour(20))).first()!!)
        assertTrue(news.eveningNews(morning.withHour(20)).isEmpty())
    }

    @Test fun `evening stories come first, open, and can be found`() = runTest {
        files["news.json"] = withEvening("2026-12-29")
        val news = repository()
        news.refresh()
        assertEquals(listOf("9", "1"), news.editionAt(morning)!!.stories.map { it.id })
        assertEquals("Outage", news.story("9")!!.headline)
        assertEquals("9", search("outage", news.editions.first(), emptyList()).single().hits.single().story.id)
        assertTrue("no repeats", readEdition(withEvening("2026-12-29", id = "1")).evening.isEmpty())
        assertTrue("only safe links", readEdition(withEvening("2026-12-29", url = "http://a.com")).evening.isEmpty())
    }

    @Test fun `a past day gets the evening update the phone missed`() = runTest {
        val news = repository()
        news.refresh()
        files["news.json"] = news("2026-12-30")
        files["editions/index.json"] = """{"schema":1,"editions":["2026-12-30","2026-12-29"],"evenings":["2026-12-29"]}"""
        files["editions/2026-12-29.json"] = withEvening("2026-12-29")
        news.refresh()
        assertEquals(listOf(0, 1), news.editions.first().map { it.evening.size })
    }

    @Test fun `an older story still links to its source`() = runTest {
        val news = repository().apply { refresh() }
        assertEquals(listOf(Source("A", "https://a.com/1")), news.editionAt(morning)!!.stories.first().links)
    }

    @Test fun `alerts that are turned off stay quiet`() = runTest {
        val settings = settings()
        val news = repository(settings)
        files["news.json"] = withEvening("2026-12-29")
        news.refresh()
        settings.follow("H")
        news.markShown(news.editionAt(morning)!!)
        assertEquals(1, news.mentions(news.editionAt(morning)!!).size)
        assertEquals(1, news.eveningNews(morning.withHour(20)).size)
        settings.setNameAlerts(false)
        settings.setEveningAlerts(false)
        assertTrue(news.mentions(news.editionAt(morning)!!).isEmpty())
        assertTrue(news.eveningNews(morning.withHour(20)).isEmpty())
    }
}

internal class FakePhotos : Photos {
    val kept = mutableSetOf<String>()
    override suspend fun warm(stories: List<Story>) = Unit
    override suspend fun keep(story: Story) { kept += story.id }
    override suspend fun drop(id: String) { kept -= id }
}

internal class FakeDao : NewsDao {
    private val editions = MutableStateFlow(emptyMap<String, EditionRow>())
    private val guide = MutableStateFlow<String?>(null)
    private val saved = MutableStateFlow(emptyMap<String, SavedRow>())
    override fun editions() = editions.map { all -> all.values.sortedByDescending { it.date } }
    override suspend fun putEdition(row: EditionRow) = editions.update { it + (row.date to row) }
    override suspend fun dropOldEditions() = Unit
    override fun guide() = guide
    private val week = MutableStateFlow<String?>(null)
    override fun week() = week
    override suspend fun putGuide(row: GuideRow) { (if (row.key == 0) guide else week).value = row.json }
    override fun saved() = saved.map { all -> all.values.sortedByDescending { it.savedAt } }
    override suspend fun save(row: SavedRow) = saved.update { it + (row.story.id to row) }
    override suspend fun addRecording(id: String, audio: String, seconds: Int?) =
        saved.update { it + (id to it.getValue(id).run { copy(story = story.copy(audio = audio, audioSeconds = seconds)) }) }
    override suspend fun unsave(id: String) = saved.update { it - id }
}

/** DataStore's real file can't be replaced on Windows while a test holds it. */
internal class MemoryStore : DataStore<Preferences> {
    override val data = MutableStateFlow(emptyPreferences())
    override suspend fun updateData(transform: suspend (t: Preferences) -> Preferences) = transform(data.value).also { data.value = it }
}
