package com.parth.technews

import com.parth.technews.account.Account
import com.parth.technews.account.AccountData
import com.parth.technews.account.AccountGoneException
import com.parth.technews.account.AccountSync
import com.parth.technews.account.Cloud
import com.parth.technews.account.Pass
import com.parth.technews.account.Reader
import com.parth.technews.account.Stored
import com.parth.technews.account.SyncState
import com.parth.technews.account.merge
import com.parth.technews.account.readAccount
import com.parth.technews.account.writeAccount
import com.parth.technews.data.Choices
import com.parth.technews.data.Downloads
import com.parth.technews.data.Look
import com.parth.technews.data.NewsRepository
import com.parth.technews.data.Settings
import com.parth.technews.data.Story
import java.io.IOException
import java.time.LocalTime
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class AccountSyncTest {
    private val cloud = FakeCloud()

    private inner class Phone(reader: String? = "ann") {
        val account = FakeAccount(reader)
        val settings = Settings(MemoryStore())
        val news = NewsRepository(FakeDao(), Downloads { throw IOException("offline") }, settings, FakePhotos())
        val sync = AccountSync(account, cloud, settings, news)
        suspend fun saved() = news.saved.first().map { it.id }.toSet()
        suspend fun save(id: String, at: Long = 1) = news.save(story(id), at)
    }

    private fun story(id: String) = Story(id, "Headline $id", "S", "W", "AI", "A", "https://a.com/$id", "2026-12-28T10:00:00+00:00")

    @Test fun `a second phone gets the settings and saved stories`() = runTest {
        val old = Phone().apply {
            settings.setRevealTime(LocalTime.of(6, 0)); settings.follow("Nvidia"); settings.setFavourite("AI", true); settings.setSpeed(1.5f)
            settings.setLook(Look.Dark); settings.setEveningAlerts(false); save("1", 5); save("2", 9)
        }
        assertTrue(old.sync.sync())
        val new = Phone()
        assertTrue(new.sync.sync())
        assertEquals(old.settings.choices.first(), new.settings.choices.first())
        assertEquals(LocalTime.of(6, 0), new.settings.revealTime.first())
        assertEquals("the newest first, as on the old phone", listOf(story("2"), story("1")), new.news.saved.first())
    }

    @Test fun `signing in loses nothing that is on the phone`() = runTest {
        Phone().apply { save("1"); settings.follow("Apple"); settings.setLook(Look.Dark); sync.sync() }
        val phone = Phone().apply { save("2"); settings.follow("Tesla"); settings.setLook(Look.Light); settings.setSpeed(2f) }
        phone.sync.sync()
        assertEquals(setOf("1", "2"), phone.saved())
        assertEquals(setOf("Apple", "Tesla"), phone.settings.followed.first())
        assertEquals("the account's choice", Look.Dark, phone.settings.look.first())
        assertEquals("the account had none", 2f, phone.settings.speed.first())
    }

    @Test fun `removing and changing things reaches the other phone`() = runTest {
        val a = Phone().apply { save("1"); save("2"); settings.follow("Apple"); sync.sync() }
        val b = Phone().apply { sync.sync() }
        a.news.unsave("1"); a.settings.unfollow("Apple"); a.settings.setLook(Look.Dark)
        b.save("3"); b.settings.setSpeed(1.25f)
        a.sync.sync(); b.sync.sync(); a.sync.sync()
        for (phone in listOf(a, b)) {
            assertEquals(setOf("2", "3"), phone.saved())
            assertEquals(emptySet<String>(), phone.settings.followed.first())
            assertEquals(Look.Dark, phone.settings.look.first())
            assertEquals(1.25f, phone.settings.speed.first())
        }
        assertEquals("the removed story is gone online too", setOf("2", "3"), cloud.stories.getValue("ann").keys)
    }

    @Test fun `another reader's things stay out of an account`() = runTest {
        val phone = Phone().apply { save("1"); settings.follow("Apple"); sync.sync(); sync.signOut() }
        assertNull(phone.account.reader.value)
        phone.save("2")
        phone.account.reader.value = Reader("bob", null, null)
        phone.sync.sync()
        assertEquals("only what was added after Ann signed out", setOf("2"), readAccount(cloud.texts.getValue("bob")).saved.keys)
        assertTrue(readAccount(cloud.texts.getValue("bob")).choices.followed.isEmpty())
        assertEquals(setOf("1"), readAccount(cloud.texts.getValue("ann")).saved.keys)
    }

    @Test fun `no connection changes nothing and can be tried again`() = runTest {
        val phone = Phone().apply { save("1") }
        cloud.offline = true
        assertFalse(phone.sync.sync())
        assertEquals(SyncState.Failed, phone.sync.state.value)
        assertEquals(setOf("1"), phone.saved())
        cloud.offline = false
        assertTrue(phone.sync.sync())
        assertEquals(SyncState.Idle, phone.sync.state.value)
    }

    @Test fun `two phones syncing at once keep both changes`() = runTest {
        val a = Phone().apply { sync.sync() }
        val b = Phone().apply { sync.sync(); save("2") }
        a.save("1")
        cloud.beforeWrite = { cloud.beforeWrite = {}; b.sync.sync() }
        assertTrue(a.sync.sync())
        assertEquals(setOf("1", "2"), a.saved())
        assertEquals(setOf("1", "2"), readAccount(cloud.texts.getValue("ann")).saved.keys)
    }

    @Test fun `a story that can't be fetched isn't taken for a removed one`() = runTest {
        Phone().apply { save("1"); sync.sync() }
        val lost = cloud.stories.getValue("ann").remove("1")!!
        val phone = Phone().apply { sync.sync(); sync.sync() }
        assertEquals(setOf("1"), readAccount(cloud.texts.getValue("ann")).saved.keys)
        cloud.stories.getValue("ann")["1"] = lost
        phone.sync.sync()
        assertEquals(setOf("1"), phone.saved())
    }

    @Test fun `deleting the account empties it but not the phone`() = runTest {
        val phone = Phone().apply { save("1"); sync.sync() }
        phone.sync.delete("token")
        assertTrue(cloud.texts.isEmpty() && cloud.stories["ann"].isNullOrEmpty() && phone.account.deleted)
        assertEquals(setOf("1"), phone.saved())
        assertNull(phone.account.reader.value)
        assertNull(phone.settings.lastSync.first())
    }

    @Test fun `an account deleted elsewhere signs the phone out and keeps its things`() = runTest {
        val phone = Phone().apply { save("1"); sync.sync() }
        phone.account.gone = true
        phone.sync.sync()
        assertNull(phone.account.reader.value)
        assertEquals(setOf("1"), phone.saved())
    }

    @Test fun `without signing in nothing is sent`() = runTest {
        assertFalse(Phone(reader = null).apply { save("1") }.sync.sync())
        assertTrue(cloud.texts.isEmpty())
    }

    @Test fun `an emptied account is filled again instead of clearing the phone`() {
        val phone = AccountData(Choices(minute = 360, followed = setOf("Apple")), mapOf("1" to 1))
        assertEquals(phone, merge(phone, phone, null))
    }

    @Test fun `the same name typed two ways is followed once`() {
        val merged = merge(AccountData(Choices(followed = setOf("openai"))), null, AccountData(Choices(followed = setOf("OpenAI"))))
        assertEquals(setOf("OpenAI"), merged.choices.followed)
    }

    @Test fun `what a newer version keeps isn't lost`() {
        val text = writeAccount(AccountData(Choices(look = "Dark")), """{"choices":{"look":"Light","font":"big","followed":["Apple"]},"saved":{"1":1},"more":7}""")
        assertTrue(text, "\"font\":\"big\"" in text && "\"more\":7" in text)
        assertEquals(AccountData(Choices(look = "Dark")), readAccount(text))
    }

    @Test fun `odd values from an account are left out`() = runTest {
        val settings = Settings(MemoryStore())
        settings.setChoices(Choices(), Choices(minute = 5000, speed = 90f, look = "Purple"))
        assertEquals(LocalTime.of(7, 0), settings.revealTime.first())
        assertEquals(1f, settings.speed.first())
        assertEquals(Look.System, settings.look.first())
    }
}

private class FakeAccount(id: String?) : Account {
    override val available = true
    override val reader = MutableStateFlow(id?.let { Reader(it, null, null) })
    var gone = false
    var deleted = false
    override suspend fun signIn(googleToken: String) = Unit
    override fun signOut() { reader.value = null }
    override suspend fun pass(): Pass? = if (gone) throw AccountGoneException() else reader.value?.let { Pass(it.id, "t") }
    override suspend fun confirm(googleToken: String) = Unit
    override suspend fun delete() { deleted = true }
}

private class FakeCloud : Cloud {
    val texts = mutableMapOf<String, String>()
    val stories = mutableMapOf<String, MutableMap<String, String>>()
    private val versions = mutableMapOf<String, Int>()
    var offline = false
    var beforeWrite: suspend () -> Unit = {}

    override suspend fun read(pass: Pass): Stored? {
        if (offline) throw IOException("offline")
        return texts[pass.reader]?.let { Stored(it, versions[pass.reader].toString()) }
    }

    override suspend fun stories(pass: Pass, ids: Collection<String>) = stories[pass.reader].orEmpty().filterKeys { it in ids }

    override suspend fun write(pass: Pass, text: String, version: String?, add: Map<String, String>, remove: Collection<String>): Boolean {
        beforeWrite()
        if (version != versions[pass.reader]?.toString()) return false
        texts[pass.reader] = text
        versions[pass.reader] = (versions[pass.reader] ?: 0) + 1
        stories.getOrPut(pass.reader) { mutableMapOf() }.apply { putAll(add); remove.forEach { this.remove(it) } }
        return true
    }

    override suspend fun erase(pass: Pass) {
        texts -= pass.reader
        versions -= pass.reader
        stories -= pass.reader
    }
}
