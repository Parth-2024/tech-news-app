package com.parth.technews.data

import com.parth.technews.BuildConfig
import java.io.IOException
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZonedDateTime
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.serialization.SerializationException

/** What the home screen widget shows. Without an [edition], [arrivesAt] is set if one is waiting for its time. */
data class Headlines(val edition: Edition?, val arrivesAt: LocalTime?)

@Singleton
class NewsRepository @Inject constructor(
    private val dao: NewsDao,
    private val downloads: Downloads,
    private val settings: Settings,
    private val photos: Photos,
) {
    val guide: Flow<ModelGuide?> = dao.guide().map { it?.let(::readGuide) }
    val hasEdition: Flow<Boolean> = dao.editions().map { it.isNotEmpty() }
    /** Every edition on the phone, newest first. Some may still be waiting for their time. */
    val editions: Flow<List<Edition>> = dao.editions().map { rows -> rows.mapNotNull { readEditionOrNull(it.json) } }.flowOn(Dispatchers.Default)
    val saved: Flow<List<Story>> = dao.saved().map { rows -> rows.map { it.story.toStory() } }

    /** A newer version of the app than [installed], or null. */
    fun update(installed: Int = BuildConfig.VERSION_CODE): Flow<AppUpdate?> =
        settings.appFile.map { text -> text?.let(::readUpdate)?.takeIf { it.versionCode > installed } }

    /** The edition to show at the moment [now] emits. Null until one has been downloaded and its time has come. */
    fun edition(now: Flow<ZonedDateTime>): Flow<Edition?> =
        combine(dao.editions(), settings.revealTime, settings.lastShown, now) { rows, time, lastShown, at ->
            visible(rows, at, time, lastShown)
        }

    /** The newest weekly recap, once its Sunday's time has come. */
    fun week(now: Flow<ZonedDateTime>): Flow<WeekRecap?> =
        combine(dao.week().map { it?.let(::readWeek) }, editions, settings.revealTime, settings.lastShown, now) { week, editions, time, lastShown, at ->
            if (week == null || RevealClock.newestVisible(listOf(LocalDate.parse(week.week)), at, time, lastShown) == null) return@combine null
            // The recap is written before Sunday's stories are recorded, so take the edition's own copy.
            val here = editions.flatMap { it.stories }.associateBy { it.id }
            week.copy(stories = week.stories.map { it.copy(story = here[it.story.id] ?: it.story) })
        }.distinctUntilChanged()

    /** The edition to announce at [now], with what the reader follows first. */
    suspend fun editionAt(now: ZonedDateTime): Edition? =
        visible(dao.editions().first(), now, settings.revealTime.first(), settings.lastShown.first())
            ?.let { it.copy(stories = yoursFirst(it.stories, settings.favourites.first(), settings.followed.first())) }

    /** The stories in [edition] that mention a name the reader follows. */
    suspend fun mentions(edition: Edition): List<Mention> {
        val followed = settings.followed.first()
        return edition.stories.map { Mention(it, it.mentions(followed)) }.filter { it.names.isNotEmpty() }
    }

    /** The same edition as the News tab, with what the reader follows first. Emits only when the widget should change. */
    fun headlines(now: Flow<ZonedDateTime>): Flow<Headlines> =
        combine(edition(now), settings.favourites, settings.followed, settings.revealTime, hasEdition) { edition, favourites, followed, time, hasAny ->
            Headlines(edition?.let { it.copy(stories = yoursFirst(it.stories, favourites, followed)) }, time.takeIf { edition == null && hasAny })
        }.distinctUntilChanged()

    /** A story in any edition on the phone. */
    suspend fun story(id: String): Story? = editions.first().firstNotNullOfOrNull { edition -> edition.stories.find { it.id == id } }

    suspend fun markShown(edition: Edition) {
        val date = LocalDate.parse(edition.edition)
        val last = settings.lastShown.first()
        if (last == null || date > last) settings.setLastShown(date)
    }

    /** Fetches the files. One failing doesn't stop the others. Returns false if the news or the guide failed. */
    suspend fun refresh(): Boolean {
        val news = attempt {
            val text = downloads.get("news.json")
            val edition = readEdition(text)
            dao.putEdition(EditionRow(LocalDate.parse(edition.edition).toString(), text))
            photos.warm(edition.stories)
            // A story can be saved before its recording is ready.
            val silent = saved.first().filter { it.audio == null }.map { it.id }.toSet()
            for (story in edition.stories) if (story.id in silent && story.audio != null) dao.addRecording(story.id, story.audio, story.audioSeconds)
        }
        attempt { fetchMissedDays() }
        val guide = attempt {
            val text = downloads.get("models.json")
            readGuide(text)
            dao.putGuide(GuideRow(json = text))
        }
        attempt {
            val text = downloads.get("week.json")
            readWeek(text)
            dao.putGuide(GuideRow(WEEK_KEY, text))
        }
        attempt {
            val text = downloads.get("app.json")
            if (readUpdate(text) != null) settings.setAppFile(text)
        }
        saved.first().forEach { photos.keep(it) }
        return news && guide
    }

    /** Gets the past days this phone doesn't have, for example because it was off. */
    private suspend fun fetchMissedDays() {
        val index = FileJson.decodeFromString<EditionIndex>(downloads.get("editions/index.json"))
        val here = dao.editions().first().map { it.date }.toSet()
        for (date in index.editions.map { LocalDate.parse(it).toString() }.sortedDescending().take(KEPT_DAYS) - here) {
            attempt {
                val text = downloads.get("editions/$date.json")
                if (readEdition(text).edition == date) dao.putEdition(EditionRow(date, text))
            }
        }
        dao.dropOldEditions()
    }

    suspend fun save(story: Story, at: Long) {
        dao.save(SavedRow(story.toColumns(), at))
        photos.keep(story)
    }

    suspend fun unsave(id: String) {
        dao.unsave(id)
        photos.drop(id)
    }

    private fun visible(rows: List<EditionRow>, now: ZonedDateTime, time: LocalTime, lastShown: LocalDate?): Edition? {
        val date = RevealClock.newestVisible(rows.map { LocalDate.parse(it.date) }, now, time, lastShown) ?: return null
        return readEdition(rows.first { it.date == date.toString() }.json)
    }

    private suspend fun attempt(block: suspend () -> Unit): Boolean = try {
        block()
        true
    } catch (_: IOException) {
        false
    } catch (_: SerializationException) {
        false
    } catch (_: IllegalArgumentException) {
        false
    } catch (_: java.time.DateTimeException) {
        false
    }
}

/** Reads an edition and keeps only safe links. */
fun readEdition(text: String): Edition {
    val edition = FileJson.decodeFromString<Edition>(text)
    val stories = edition.stories.mapNotNull(::safe)
    require(edition.schema == 1 && stories.isNotEmpty()) { "not an edition this app can read" }
    return edition.copy(stories = stories, headlinesAudio = edition.headlinesAudio?.let(::ownRecording))
}

/** The story with only safe links, or null if its own link isn't. */
private fun safe(story: Story): Story? = if (!story.url.startsWith("https://")) null else story.copy(
    image = story.image?.takeIf { it.startsWith("https://") }, audio = story.audio?.let(::ownRecording),
    sources = story.sources.filter { it.url.startsWith("https://") },
)

fun readWeek(text: String): WeekRecap {
    val week = FileJson.decodeFromString<WeekRecap>(text)
    LocalDate.parse(week.week)
    val stories = week.stories.mapNotNull { pick -> safe(pick.story)?.let { pick.copy(story = it) } }
    require(week.schema == 1 && stories.isNotEmpty()) { "not a recap this app can read" }
    return week.copy(stories = stories)
}

private fun ownRecording(url: String): String? = url.takeIf { it.startsWith(BuildConfig.RELEASES_URL) }

private fun readEditionOrNull(text: String): Edition? = try {
    readEdition(text)
} catch (_: IllegalArgumentException) {
    null
}

/** Reads the update file. Null if it is broken or points anywhere but this app's own releases. */
fun readUpdate(text: String): AppUpdate? = try {
    FileJson.decodeFromString<AppUpdate>(text).takeIf { it.schema == 1 && it.url.startsWith(BuildConfig.RELEASES_URL) }
} catch (_: IllegalArgumentException) {
    null
}

fun readGuide(text: String): ModelGuide =
    FileJson.decodeFromString<ModelGuide>(text).also { require(it.schema == 1 && it.fields.isNotEmpty()) }

private fun Story.toColumns() =
    StoryColumns(id, headline, summary, why, topic, source, url, publishedAt, image, FileJson.encodeToString(sources), audio, audioSeconds, FileJson.encodeToString(terms))

private fun StoryColumns.toStory() =
    Story(id, headline, summary, why, topic, source, url, publishedAt, image, FileJson.decodeFromString(sources), audio, audioSeconds, FileJson.decodeFromString(terms))
