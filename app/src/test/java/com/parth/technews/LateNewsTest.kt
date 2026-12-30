package com.parth.technews

import com.parth.technews.work.LateNews
import java.time.ZonedDateTime
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class LateNewsTest {
    private fun india(time: String) = ZonedDateTime.parse("${time}+05:30[Asia/Kolkata]")

    @Test fun `yesterday's edition is late from five`() {
        assertFalse(LateNews.isLate("2026-12-30", india("2026-12-31T04:59:00")))
        assertTrue(LateNews.isLate("2026-12-30", india("2026-12-31T05:00:00")))
        assertFalse(LateNews.isLate("2026-12-31", india("2026-12-31T05:00:00")))
    }

    @Test fun `the day is India's, wherever the phone is`() {
        val london = ZonedDateTime.parse("2026-12-30T23:30:00+00:00[Europe/London]")
        assertTrue(LateNews.isLate("2026-12-30", london))
        assertEquals(india("2027-01-01T05:00:00").toInstant(), LateNews.next(london).toInstant())
    }
}
