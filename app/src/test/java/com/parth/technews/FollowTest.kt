package com.parth.technews

import com.parth.technews.data.Story
import com.parth.technews.data.cleanName
import com.parth.technews.data.mentions
import com.parth.technews.data.yoursFirst
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class FollowTest {
    private fun story(headline: String, summary: String = "S", topic: String = "AI") = Story(headline, headline, summary, "W", topic, "A", "https://a.com", "x")

    @Test fun `a name is found however it was typed`() {
        assertEquals(listOf("nvidia"), story("Nvidia's new chip").mentions(setOf("nvidia")))
        assertEquals(listOf("Pixel 11"), story("H", "Google showed the Pixel 11.").mentions(setOf("Pixel 11")))
        assertEquals(listOf("iphone"), story("New iPhones arrive").mentions(setOf("iphone")))
        assertEquals(listOf("Pokemon"), story("Pokémon app hacked").mentions(setOf("Pokemon")))
    }

    @Test fun `only whole names count`() {
        assertEquals(emptyList<String>(), story("Metadata leak at a bank").mentions(setOf("Meta")))
        assertEquals(emptyList<String>(), story("Robot arm opens windows").mentions(setOf("Arm", "Windows")))
        assertEquals(emptyList<String>(), story("Pixel sales rise", "11 new phones").mentions(setOf("Pixel 11")))
        assertEquals("a name doesn't run from the headline into the summary", emptyList<String>(), story("News from Open", "AI is here").mentions(setOf("Open AI")))
    }

    @Test fun `followed names come first, then topics, then the job's order`() {
        val stories = listOf(story("a"), story("b", topic = "Science"), story("c Nvidia"), story("d", topic = "Science"))
        assertEquals(listOf("c Nvidia", "b", "d", "a"), yoursFirst(stories, setOf("Science"), setOf("Nvidia")).map { it.id })
        assertEquals(stories, yoursFirst(stories, emptySet(), emptySet()))
    }

    @Test fun `typed names are tidied`() {
        assertEquals("Open AI", cleanName("  Open   AI "))
        assertNull(cleanName(" !? "))
    }
}
