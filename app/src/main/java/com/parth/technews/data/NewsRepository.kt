package com.parth.technews.data

import com.parth.technews.BuildConfig
import java.io.IOException
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZonedDateTime
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.serialization.SerializationException

@Singleton
class NewsRepository @Inject constructor(
    private val dao: NewsDao,
    private val downloads: Downloads,
    private val settings: Settings,
    private val photos: Photos,
) {
    val guide: Flow<ModelGuide?> = dao.guide().map { it?.let(::readGuide) }
    val hasEdition: Flow<Boolean> = dao.editions().map { it.isNotEmpty() }
    val saved: Flow<List<Story>> = dao.saved().map { rows -> rows.map { it.story.toStory() } }

    /** A newer version of the app than [installed], or null. */
    fun update(installed: Int = BuildConfig.VERSION_CODE): Flow<AppUpdate?> =
        settings.appFile.map { text -> text?.let(::readUpdate)?.takeIf { it.versionCode > installed } }

    /** The edition to show at the moment [now] emits. Null until one has been downloaded and its time has come. */
    fun edition(now: Flow<ZonedDateTime>): Flow<Edition?> =
        combine(dao.editions(), settings.revealTime, settings.lastShown, now) { rows, time, lastShown, at ->
            visible(rows, at, time, lastShown)
        }

    suspend fun editionAt(now: ZonedDateTime): Edition? =
        visible(dao.editions().first(), now, settings.revealTime.first(), settings.lastShown.first())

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
            dao.dropOldEditions()
            photos.warm(edition.stories)
        }
        val guide = attempt {
            val text = downloads.get("models.json")
            readGuide(text)
            dao.putGuide(GuideRow(json = text))
        }
        attempt {
            val text = downloads.get("app.json")
            if (readUpdate(text) != null) settings.setAppFile(text)
        }
        saved.first().forEach { photos.keep(it) }
        return news && guide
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
    val stories = edition.stories.filter { it.url.startsWith("https://") }.map { story ->
        story.copy(image = story.image?.takeIf { it.startsWith("https://") }, sources = story.sources.filter { it.url.startsWith("https://") })
    }
    require(edition.schema == 1 && stories.isNotEmpty()) { "not an edition this app can read" }
    return edition.copy(stories = stories)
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
    StoryColumns(id, headline, summary, why, topic, source, url, publishedAt, image, FileJson.encodeToString(sources))

private fun StoryColumns.toStory() =
    Story(id, headline, summary, why, topic, source, url, publishedAt, image, FileJson.decodeFromString(sources))
