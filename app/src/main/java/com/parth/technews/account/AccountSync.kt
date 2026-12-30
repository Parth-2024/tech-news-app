package com.parth.technews.account

import com.parth.technews.data.FileJson
import com.parth.technews.data.NewsRepository
import com.parth.technews.data.Settings
import com.parth.technews.data.Story
import java.io.IOException
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.serialization.Serializable

/** What the phone and the account both had after the last sync, and whose account it was. */
@Serializable
data class LastSync(val reader: String, val data: AccountData, val at: Long)

enum class SyncState { Idle, Running, Failed }

/** Keeps the reader's choices and saved stories the same on every phone they sign in on. */
@Singleton
class AccountSync @Inject constructor(
    private val account: Account,
    private val cloud: Cloud,
    private val settings: Settings,
    private val news: NewsRepository,
) {
    private val lock = Mutex()
    private val now = MutableStateFlow(SyncState.Idle)
    val state: StateFlow<SyncState> = now

    /** What is on the phone now. */
    private val phone: Flow<AccountData> = combine(settings.choices, news.savedAt, ::AccountData)

    /** Syncs at the start, after signing in, and shortly after each change. Never returns. */
    @OptIn(FlowPreview::class)
    suspend fun keepUp() {
        combine(account.reader, phone) { reader, data -> reader?.let { it.id to data } }.distinctUntilChanged().debounce(2_000).collect { if (it != null) sync() }
    }

    /** Returns false if it couldn't finish. It is safe to try again at any time. */
    suspend fun sync(): Boolean = lock.withLock { syncNow() }

    private suspend fun syncNow(): Boolean {
        if (account.reader.value == null) return false
        now.value = SyncState.Running
        val done = try {
            val pass = account.pass()
            pass != null && (1..3).any { attempt(pass) }
        } catch (_: IOException) {
            false
        } catch (_: IllegalArgumentException) {
            false
        } catch (_: AccountGoneException) {
            settings.setLastSync(null)
            account.signOut()
            true
        }
        now.value = if (done) SyncState.Idle else SyncState.Failed
        return done
    }

    /** One round. False if another phone changed the account meanwhile, or the reader changed something here. */
    private suspend fun attempt(pass: Pass): Boolean {
        val here = phone.first()
        val last = settings.lastSync.first()?.let(::readLast)
        val stored = cloud.read(pass)
        val there = stored?.let { readAccount(it.text) }
        val merged = merge(here, last?.data, there, sameAccount = last == null || last.reader == pass.reader)

        if (merged != there) {
            val mine = news.saved.first().associateBy { it.id }
            val known = there?.saved?.keys.orEmpty()
            val add = (merged.saved.keys - known).mapNotNull { mine[it] }.associate { it.id to FileJson.encodeToString(it) }
            if (!cloud.write(pass, writeAccount(merged, stored?.text), stored?.version, add, known - merged.saved.keys)) return false
        }

        if (!settings.setChoices(here.choices, merged.choices)) return false
        val arriving = cloud.stories(pass, merged.saved.keys - here.saved.keys)
        val missing = merged.saved.keys - here.saved.keys - arriving.keys
        for ((id, json) in arriving) news.saveSynced(FileJson.decodeFromString<Story>(json), merged.saved.getValue(id))
        for (id in here.saved.keys - merged.saved.keys) news.unsave(id)
        // A story that couldn't be fetched stays out of the record, or its absence here would look like the reader removed it.
        val record = LastSync(pass.reader, merged.copy(saved = merged.saved - missing), System.currentTimeMillis())
        settings.setLastSync(FileJson.encodeToString(record))
        return true
    }

    /** Signs out. What's on the phone stays, and so does the record of it, in case someone else signs in next. */
    suspend fun signOut() {
        sync()
        lock.withLock { account.signOut() }
        now.value = SyncState.Idle
    }

    /** Deletes the account and all it keeps online. The phone keeps its own copy. Throws [IOException] if it couldn't. */
    suspend fun delete(googleToken: String): Unit = lock.withLock {
        try {
            account.confirm(googleToken)
            val pass = account.pass() ?: return
            cloud.erase(pass)
            account.delete()
        } catch (_: AccountGoneException) {
            // Deleted on another phone already.
        }
        settings.setLastSync(null)
        account.signOut()
    }

    /** When the signed-in reader's things were last the same everywhere, or null. */
    val lastDone: Flow<Long?> = combine(settings.lastSync, account.reader) { text, reader -> text?.let(::readLast)?.takeIf { it.reader == reader?.id }?.at }

    private fun readLast(text: String): LastSync? = try {
        FileJson.decodeFromString<LastSync>(text)
    } catch (_: IllegalArgumentException) {
        null
    }
}
