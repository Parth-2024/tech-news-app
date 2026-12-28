package com.parth.technews

import com.parth.technews.data.RevealClock
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZonedDateTime
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class RevealClockTest {
    private val seven = LocalTime.of(7, 0)
    private val day = LocalDate.of(2026, 12, 29)
    private fun india(text: String) = ZonedDateTime.parse("$text+05:30[Asia/Kolkata]")

    @Test fun `an edition appears exactly at the chosen time`() {
        assertFalse(RevealClock.isRevealed(day, india("2026-12-29T06:59:59"), seven))
        assertTrue(RevealClock.isRevealed(day, india("2026-12-29T07:00:00"), seven))
    }

    @Test fun `yesterday's edition stays until then`() {
        val editions = listOf(day, day.minusDays(1))
        assertEquals(day.minusDays(1), RevealClock.newestVisible(editions, india("2026-12-29T03:00:00"), seven, null))
        assertEquals(day, RevealClock.newestVisible(editions, india("2026-12-29T07:00:00"), seven, null))
        assertNull(RevealClock.newestVisible(listOf(day), india("2026-12-29T03:00:00"), seven, null))
    }

    @Test fun `an edition that was shown does not vanish when the time or zone changes`() {
        val evening = LocalTime.of(20, 0)
        assertEquals(day, RevealClock.newestVisible(listOf(day), india("2026-12-29T09:00:00"), evening, day))
        val newYork = ZonedDateTime.parse("2026-12-28T22:30:00-05:00[America/New_York]")
        assertEquals(day, RevealClock.newestVisible(listOf(day), newYork, seven, day))
    }

    @Test fun `the next alarm is always in the future`() {
        assertEquals(india("2026-12-29T07:00:00"), RevealClock.next(india("2026-12-29T06:59:00"), seven))
        assertEquals(india("2026-12-30T07:00:00"), RevealClock.next(india("2026-12-29T07:00:00"), seven))
    }

    @Test fun `a time skipped by daylight saving still rings that day`() {
        val now = ZonedDateTime.parse("2026-03-08T00:30:00-05:00[America/New_York]")
        val next = RevealClock.next(now, LocalTime.of(2, 30))
        assertEquals(LocalDate.of(2026, 3, 8), next.toLocalDate())
        assertTrue(next.isAfter(now))
    }
}
