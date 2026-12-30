package com.parth.technews.data

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.MutablePreferences
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.core.stringSetPreferencesKey
import java.time.LocalDate
import java.time.LocalTime
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.serialization.Serializable

enum class Look { System, Light, Dark }

/** Everything the reader can choose. This is what an account keeps. Null means never changed. */
@Serializable
data class Choices(
    /** The news time, in minutes after midnight. */
    val minute: Int? = null,
    val favourites: Set<String> = emptySet(),
    val followed: Set<String> = emptySet(),
    val speed: Float? = null,
    /** The name of a [Look]. */
    val look: String? = null,
    val morning: Boolean? = null,
    val evening: Boolean? = null,
    val names: Boolean? = null,
    /** Whether crash reports are sent. */
    val crashes: Boolean? = null,
    /** Whether the owner is warned about late news. */
    val late: Boolean? = null,
)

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

    val look: Flow<Look> = store.data.map { now -> Look.entries.find { it.name == now[LOOK] } ?: Look.System }.distinctUntilChanged()

    /** Which alerts the reader wants, as far as the phone allows any. */
    val morningAlerts: Flow<Boolean> = store.data.map { it[MORNING] ?: true }
    val eveningAlerts: Flow<Boolean> = store.data.map { it[EVENING] ?: true }
    val nameAlerts: Flow<Boolean> = store.data.map { it[NAMES] ?: true }

    val crashReports: Flow<Boolean> = store.data.map { it[CRASHES] ?: true }.distinctUntilChanged()
    val lateAlert: Flow<Boolean> = store.data.map { it[LATE] ?: true }

    val choices: Flow<Choices> = store.data.map(::read).distinctUntilChanged()

    /** The record of the last account sync, as JSON. */
    val lastSync: Flow<String?> = store.data.map { it[LAST_SYNC] }

    /** Puts [new] in place of [old]. Returns false, changing nothing, if the choices are no longer [old]. */
    suspend fun setChoices(old: Choices, new: Choices): Boolean {
        var done = false
        store.edit { now ->
            done = read(now) == old
            if (!done) return@edit
            // A value from another phone must not break this one.
            new.minute?.takeIf { it in 0 until 24 * 60 }?.let { now[MINUTE] = it }
            now[FAVOURITES] = new.favourites
            now[FOLLOWED] = new.followed
            new.speed?.takeIf { it in 0.5f..3f }?.let { now[SPEED] = it }
            now.put(LOOK, new.look)
            now.put(MORNING, new.morning)
            now.put(EVENING, new.evening)
            now.put(NAMES, new.names)
            now.put(CRASHES, new.crashes)
            now.put(LATE, new.late)
        }
        return done
    }

    private fun read(now: Preferences) = Choices(
        now[MINUTE], now[FAVOURITES].orEmpty(), now[FOLLOWED].orEmpty(), now[SPEED], now[LOOK], now[MORNING], now[EVENING], now[NAMES], now[CRASHES], now[LATE],
    )

    private fun <T : Any> MutablePreferences.put(key: Preferences.Key<T>, value: T?) {
        if (value != null) this[key] = value
    }

    suspend fun setLastSync(text: String?) {
        store.edit { if (text == null) it.remove(LAST_SYNC) else it[LAST_SYNC] = text }
    }

    suspend fun setLook(look: Look) {
        store.edit { it[LOOK] = look.name }
    }

    suspend fun setMorningAlerts(on: Boolean) {
        store.edit { it[MORNING] = on }
    }

    suspend fun setEveningAlerts(on: Boolean) {
        store.edit { it[EVENING] = on }
    }

    suspend fun setNameAlerts(on: Boolean) {
        store.edit { it[NAMES] = on }
    }

    suspend fun setCrashReports(on: Boolean) {
        store.edit { it[CRASHES] = on }
    }

    suspend fun setLateAlert(on: Boolean) {
        store.edit { it[LATE] = on }
    }

    /** The newest feedback the owner has been told of or has seen. */
    val feedbackSeen: Flow<Long> = store.data.map { it[FEEDBACK] ?: 0 }

    suspend fun setFeedbackSeen(id: Long) {
        store.edit { it[FEEDBACK] = maxOf(id, it[FEEDBACK] ?: 0) }
    }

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
        val LOOK = stringPreferencesKey("look")
        val MORNING = booleanPreferencesKey("alert_morning")
        val EVENING = booleanPreferencesKey("alert_evening")
        val NAMES = booleanPreferencesKey("alert_names")
        val CRASHES = booleanPreferencesKey("crash_reports")
        val LATE = booleanPreferencesKey("alert_late")
        val FEEDBACK = longPreferencesKey("feedback_seen")
        val LAST_SYNC = stringPreferencesKey("last_sync")
        val LAST_SHOWN = stringPreferencesKey("last_shown")
    }
}
