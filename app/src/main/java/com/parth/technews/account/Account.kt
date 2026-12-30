package com.parth.technews.account

import com.parth.technews.BuildConfig
import java.io.IOException
import kotlinx.coroutines.flow.StateFlow

/** The signed-in reader. */
data class Reader(val id: String, val name: String?, val email: String?) {
    /** Whoever runs the news job. */
    val owner: Boolean get() = id == BuildConfig.OWNER
}

/** Lets one reader reach their own data for about an hour. */
class Pass(val reader: String, val token: String)

/** The account was deleted, perhaps on another phone. */
class AccountGoneException : Exception()

/** Who is signed in. Network trouble is an [IOException]. */
interface Account {
    /** False in a build without the Firebase settings. Then the app has no accounts. */
    val available: Boolean
    val reader: StateFlow<Reader?>

    /** Signs in with the token that Google's own window gave. */
    suspend fun signIn(googleToken: String)
    fun signOut()

    /** Null when nobody is signed in. Throws [AccountGoneException] if the account no longer exists. */
    suspend fun pass(): Pass?

    /** Deletes the account. The reader must confirm with a fresh [googleToken] of the same account. */
    suspend fun confirm(googleToken: String)
    suspend fun delete()
}

/** The account's text, and the version to name when replacing it. */
class Stored(val text: String, val version: String)

/** The account's place online. Every call throws [IOException] when it fails. */
interface Cloud {
    /** Null if this account has nothing yet. */
    suspend fun read(pass: Pass): Stored?

    /** Stories by id, as their JSON. A missing one is left out. */
    suspend fun stories(pass: Pass, ids: Collection<String>): Map<String, String>

    /** Changes everything or nothing. Returns false if the account changed since [version]. A null [version] means it was empty. */
    suspend fun write(pass: Pass, text: String, version: String?, add: Map<String, String>, remove: Collection<String>): Boolean

    /** Removes everything the account keeps. */
    suspend fun erase(pass: Pass)
}
