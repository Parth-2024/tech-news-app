package com.parth.technews.account

import com.parth.technews.data.Choices
import com.parth.technews.data.FileJson
import kotlinx.serialization.Serializable
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.encodeToJsonElement
import kotlinx.serialization.json.jsonObject

/** What an account keeps: the reader's choices, and which stories are saved, each with the time it was saved. */
@Serializable
data class AccountData(val choices: Choices = Choices(), val saved: Map<String, Long> = emptyMap())

/**
 * Joins what changed on this phone since [base], the last sync, with what is in the account now. What only one side changed
 * wins. Without a [base], for example at the first sign-in, nothing saved is lost and the account's choices win.
 * [sameAccount] is false when someone else was signed in at the last sync. Their things then don't go into this account.
 */
fun merge(phone: AccountData, base: AccountData?, account: AccountData?, sameAccount: Boolean = true): AccountData {
    // An empty account under a known base was emptied somewhere else. Fill it again instead of clearing the phone.
    val last = base.takeUnless { account == null && sameAccount }
    val there = account ?: AccountData()
    val before = last?.choices.takeIf { sameAccount }
    fun <T> pick(value: (Choices) -> T?): T? {
        val here = value(phone.choices)
        return if (before != null && here != null && here != value(before)) here else value(there.choices) ?: here
    }
    fun <T> join(here: Set<T>, was: Set<T>, others: Set<T>): Set<T> = (others + (here - was)) - (was - here).filter { sameAccount }.toSet()
    fun names(value: (Choices) -> Set<String>) = join(value(phone.choices), last?.choices?.let(value).orEmpty(), value(there.choices))
    val kept = join(phone.saved.keys, last?.saved?.keys.orEmpty(), there.saved.keys)
    return AccountData(
        Choices(
            minute = pick { it.minute }, favourites = names { it.favourites }, followed = names { it.followed }.distinctBy { it.lowercase() }.toSet(),
            speed = pick { it.speed }, look = pick { it.look }, morning = pick { it.morning }, evening = pick { it.evening }, names = pick { it.names },
            crashes = pick { it.crashes }, late = pick { it.late },
        ),
        kept.associateWith { there.saved[it] ?: phone.saved.getValue(it) },
    )
}

/** Reads the account's text. Throws [SerializationException] if it is broken. */
fun readAccount(text: String): AccountData = FileJson.decodeFromString(text)

/** Writes empty lists too, so that removing the last name counts. */
private val AccountJson = Json { encodeDefaults = true; explicitNulls = false }

/** Writes [data] over [before], so what a newer version of the app keeps there isn't lost. */
fun writeAccount(data: AccountData, before: String?): String {
    val old = before?.let { FileJson.parseToJsonElement(it).jsonObject }.orEmpty()
    val new = AccountJson.encodeToJsonElement(data).jsonObject
    val choices = (old["choices"] as? JsonObject).orEmpty() + new["choices"]?.jsonObject.orEmpty()
    return JsonObject(old + new + ("choices" to JsonObject(choices))).toString()
}
