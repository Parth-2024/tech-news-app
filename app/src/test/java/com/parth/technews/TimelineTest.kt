package com.parth.technews

import com.parth.technews.data.Downloads
import com.parth.technews.data.Edition
import com.parth.technews.data.FileJson
import com.parth.technews.data.NewsRepository
import com.parth.technews.data.Settings
import com.parth.technews.data.Story
import com.parth.technews.data.Telling
import com.parth.technews.data.readEdition
import com.parth.technews.data.timelineOf
import java.io.IOException
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class TimelineTest {
    private fun story(id: String, vararg earlier: Telling) =
        Story(id, "Headline $id", "S", "W", "AI", "A", "https://a.com/$id", "2026-12-20T10:00:00+00:00", earlier = earlier.toList())
    private fun telling(id: String, day: Int) = Telling(id, "2026-12-$day", "Headline $id")
    private fun edition(day: Int, vararg stories: Story, evening: List<Story> = emptyList()) = Edition(1, "2026-12-$day", stories.toList(), evening = evening)

    private val first = edition(27, story("a"), story("x"))
    private val second = edition(28, story("b", telling("a", 27)))
    private val third = edition(30, story("c", telling("a", 27), telling("b", 28)))
    private val whole = listOf(telling("a", 27), telling("b", 28), telling("c", 30))

    @Test fun `every story of an affair shows the whole timeline`() {
        val editions = listOf(third, second, first)
        for (story in listOf(first.stories[0], second.stories[0], third.stories[0])) assertEquals(whole, timelineOf(story, editions))
        assertTrue("a story on its own has none", timelineOf(first.stories[1], editions).isEmpty())
    }

    @Test fun `a story that hasn't come out yet stays hidden`() {
        assertEquals(whole.take(2), timelineOf(first.stories[0], listOf(second, first)))
    }

    @Test fun `two stories can continue the same one, also on its evening`() {
        val late = edition(27, story("a"), evening = listOf(story("e", telling("a", 27))))
        assertEquals(listOf("a", "e", "b"), timelineOf(late.stories[0], listOf(second, late)).map { it.id })
    }

    @Test fun `a saved story whose edition is gone keeps its timeline`() {
        assertEquals(listOf(telling("a", 10), telling("old", 20)), timelineOf(story("old", telling("a", 10)), listOf(third)))
        assertEquals(listOf("old", "z"), timelineOf(story("old"), listOf(edition(30, story("z", telling("old", 20))))).map { it.id })
    }

    @Test fun `saving keeps the timeline, and a broken day is left out`() = runTest {
        val news = NewsRepository(FakeDao(), Downloads { throw IOException("offline") }, Settings(MemoryStore()), FakePhotos())
        news.save(third.stories[0], 1)
        assertEquals(third.stories[0].earlier, news.saved.first().single().earlier)
        val broken = edition(30, story("c", Telling("a", "soon", "H"), telling("b", 28)))
        assertEquals(listOf(telling("b", 28)), readEdition(FileJson.encodeToString(broken)).stories.single().earlier)
    }

    @Test fun `an earlier story is fetched when its edition is no longer on the phone`() = runTest {
        val asked = mutableListOf<String>()
        val news = NewsRepository(FakeDao(), Downloads { asked += it; if (it == "editions/2026-12-27.json") FileJson.encodeToString(first) else throw IOException("offline") }, Settings(MemoryStore()), FakePhotos())
        assertEquals("a", news.story(telling("a", 27))?.id)
        assertNull("offline", news.story(telling("b", 28)))
        news.save(second.stories[0], 1)
        asked.clear()
        assertEquals("a saved one needs no download", "b", news.story(telling("b", 28))?.id)
        assertTrue(asked.isEmpty())
    }
}
