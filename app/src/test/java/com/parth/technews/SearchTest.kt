package com.parth.technews

import com.parth.technews.data.Edition
import com.parth.technews.data.Story
import com.parth.technews.data.search
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SearchTest {
    private fun story(id: String, headline: String, summary: String = "Nothing here.", topic: String = "Business") =
        Story(id, headline, summary, "It matters.", topic, "The Verge", "https://a.com/$id", "x")

    private val today = Edition(1, "2026-12-29", listOf(
        story("1", "Phones get cheaper", "Shops aim high. Google said prices fell. More is coming."),
        story("2", "Google opens a caf\u00e9"),
        story("3", "A new AI law"),
    ))
    private val before = Edition(1, "2026-12-28", listOf(story("4", "Google's old news"), story("5", "Air travel")))
    private fun ids(query: String, saved: List<Story> = emptyList()) = search(query, listOf(today, before), saved).map { day -> day.date to day.hits.map { it.story.id } }

    @Test fun `newest day first and headlines before summaries`() =
        assertEquals(listOf("2026-12-29" to listOf("2", "1"), "2026-12-28" to listOf("4")), ids("goog"))

    @Test fun `short words match whole words only`() = assertEquals(listOf("2026-12-29" to listOf("3")), ids("ai"))

    @Test fun `every word must match, in any order, without accents or case`() {
        assertEquals(listOf("2026-12-29" to listOf("2")), ids("CAFE google"))
        assertTrue(ids("google banana").isEmpty())
    }

    @Test fun `the topic and the source count`() = assertEquals(5, ids("verge business").sumOf { it.second.size })

    @Test fun `a summary match shows its sentence`() {
        val hits = search("google", listOf(today), emptyList()).single().hits
        assertNull(hits[0].snippet)
        assertEquals("Google said prices fell.", hits[1].snippet)
    }

    @Test fun `a saved story is listed once, and older ones come last`() =
        assertEquals(listOf("2026-12-29" to listOf("2", "1"), "2026-12-28" to listOf("4"), null to listOf("9")), ids("google", listOf(today.stories[1], story("9", "Google in 2025"))))

    @Test fun `nothing to look for finds nothing`() = assertTrue(ids("  -?! ").isEmpty())
}
