package com.parth.technews.data

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.core.stringSetPreferencesKey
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

    /** The last app.json that was downloaded. */
    val appFile: Flow<String?> = store.data.map { it[APP_FILE] }
    /** The day the reader put off an update. It is offered again the next day. */
    val updatePutOff: Flow<LocalDate?> = store.data.map { it[UPDATE_PUT_OFF]?.let(LocalDate::parse) }

    /** How fast stories in a row are read, 1 being normal. */
    val speed: Flow<Float> = store.data.map { it[SPEED] ?: 1f }
    /** The last weekly recap the reader opened or put away. */
    val weekSeen: Flow<String?> = store.data.map { it[WEEK_SEEN] }

    /** The day whose evening update the reader has seen or was told about. */
    val eveningTold: Flow<LocalDate?> = store.data.map { it[EVENING_TOLD]?.let(LocalDate::parse) }

    /** Topics whose stories come first. */
    val favourites: Flow<Set<String>> = store.data.map { it[FAVOURITES].orEmpty() }

    /** Companies and products whose stories come first, before favourite topics. */
    val followed: Flow<Set<String>> = store.data.map { it[FOLLOWED].orEmpty() }

    /** Follows [name] unless it is followed already, however it was typed. */
    suspend fun follow(name: String) {
        store.edit { now ->
            val names = now[FOLLOWED].orEmpty()
            if (names.size < MAX_FOLLOWED && names.none { it.equals(name, ignoreCase = true) }) now[FOLLOWED] = names + name
        }
    }

    suspend fun unfollow(name: String) {
        store.edit { it[FOLLOWED] = it[FOLLOWED].orEmpty() - name }
    }

    suspend fun setFavourite(topic: String, on: Boolean) {
        store.edit { it[FAVOURITES] = if (on) it[FAVOURITES].orEmpty() + topic else it[FAVOURITES].orEmpty() - topic }
    }

    suspend fun setSpeed(speed: Float) {
        store.edit { it[SPEED] = speed }
    }

    suspend fun setWeekSeen(week: String) {
        store.edit { it[WEEK_SEEN] = week }
    }

    suspend fun setEveningTold(date: LocalDate) {
        store.edit { it[EVENING_TOLD] = date.toString() }
    }

    suspend fun setAppFile(text: String) {
        store.edit { it[APP_FILE] = text }
    }

    suspend fun putOffUpdate(date: LocalDate) {
        store.edit { it[UPDATE_PUT_OFF] = date.toString() }
    }

    suspend fun setRevealTime(time: LocalTime) {
        store.edit { it[MINUTE] = time.hour * 60 + time.minute }
    }

    suspend fun setLastShown(date: LocalDate) {
        store.edit { it[LAST_SHOWN] = date.toString() }
    }

    private companion object {
        const val DEFAULT_MINUTE = 7 * 60
        val MINUTE = intPreferencesKey("reveal_minute")
        val APP_FILE = stringPreferencesKey("app_file")
        val UPDATE_PUT_OFF = stringPreferencesKey("update_put_off")
        val FAVOURITES = stringSetPreferencesKey("favourite_topics")
        val FOLLOWED = stringSetPreferencesKey("followed_names")
        val SPEED = floatPreferencesKey("listen_speed")
        val WEEK_SEEN = stringPreferencesKey("week_seen")
        val EVENING_TOLD = stringPreferencesKey("evening_told")
        val LAST_SHOWN = stringPreferencesKey("last_shown")
    }
}
