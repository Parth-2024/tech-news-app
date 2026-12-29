package com.parth.technews

import com.parth.technews.data.FileJson
import com.parth.technews.data.Story
import com.parth.technews.data.topicsOf
import org.junit.Assert.assertEquals
import org.junit.Test

class TopicsTest {
    private fun story(topic: String) = FileJson.decodeFromString<Story>(
        """{"id":"$topic","headline":"h","summary":"s","why":"w","topic":"$topic","source":"x","url":"https://x.test/","published_at":"2026-12-29T00:00:00Z"}""",
    )

    @Test fun `lists each topic once in the order it appears`() =
        assertEquals(listOf("Policy", "Security", "AI"), topicsOf(listOf("Policy", "Security", "Security", "AI", "Policy").map(::story)))

    @Test fun `Other comes last`() = assertEquals(listOf("AI", "Other"), topicsOf(listOf("Other", "AI").map(::story)))

    @Test fun `no stories means no topics`() = assertEquals(emptyList<String>(), topicsOf(emptyList()))
}
