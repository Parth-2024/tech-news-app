package com.parth.technews.data

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import java.time.LocalDate
import java.time.LocalTime
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

@Singleton
class Settings @Inject constructor(private val store: DataStore<Preferences>) {
    /** When the morning edition appears. 7:00 until the reader changes it. */
    val revealTime: Flow<LocalTime> = store.data.map { LocalTime.ofSecondOfDay((it[MINUTE] ?: DEFAULT_MINUTE) * 60L) }
    /** False until the reader has picked or confirmed a time. */
    val timeChosen: Flow<Boolean> = store.data.map { MINUTE in it }
    val lastShown: Flow<LocalDate?> = store.data.map { it[LAST_SHOWN]?.let(LocalDate::parse) }

    suspend fun setRevealTime(time: LocalTime) {
        store.edit { it[MINUTE] = time.hour * 60 + time.minute }
    }

    suspend fun setLastShown(date: LocalDate) {
        store.edit { it[LAST_SHOWN] = date.toString() }
    }

    private companion object {
        const val DEFAULT_MINUTE = 7 * 60
        val MINUTE = intPreferencesKey("reveal_minute")
        val LAST_SHOWN = stringPreferencesKey("last_shown")
    }
}
