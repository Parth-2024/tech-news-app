package com.parth.technews.data

import java.time.LocalDate
import java.time.LocalTime
import java.time.ZonedDateTime
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow

/** The time now, then again on every minute. */
fun minutes(): Flow<ZonedDateTime> = flow {
    while (true) {
        val now = ZonedDateTime.now()
        emit(now)
        delay(60_000L - (now.second * 1000L + now.nano / 1_000_000L))
    }
}

/** Decides when an edition may be shown. It only looks at the clock, so a late alarm never hides news. */
object RevealClock {
    fun isRevealed(edition: LocalDate, now: ZonedDateTime, time: LocalTime): Boolean =
        !now.isBefore(edition.atTime(time).atZone(now.zone))

    /** The next time the alarm should ring, always after [now]. */
    fun next(now: ZonedDateTime, time: LocalTime): ZonedDateTime {
        val today = now.toLocalDate().atTime(time).atZone(now.zone)
        return if (today.isAfter(now)) today else now.toLocalDate().plusDays(1).atTime(time).atZone(now.zone)
    }

    /**
     * The newest edition to show. One that was already shown stays, even if the reader then picks a later time
     * or travels west.
     */
    fun newestVisible(editions: List<LocalDate>, now: ZonedDateTime, time: LocalTime, lastShown: LocalDate?): LocalDate? =
        editions.filter { isRevealed(it, now, time) || (lastShown != null && it <= lastShown) }.maxOrNull()
}
