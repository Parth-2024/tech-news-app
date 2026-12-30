package com.parth.technews.account

import com.parth.technews.BuildConfig
import com.parth.technews.data.FileJson
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import javax.inject.Inject
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonObjectBuilder
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.addJsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonArray
import kotlinx.serialization.json.putJsonObject

/**
 * Firestore, over its web interface. Each reader has users/ID and users/ID/stories/STORY, both with one text called "data".
 * The rules in firebase/firestore.rules let a reader reach only their own.
 */
class FirestoreCloud(private val place: String, project: String) : Cloud {
    @Inject constructor() : this("https://firestore.googleapis.com/v1", BuildConfig.FIREBASE_PROJECT)

    private val database = "projects/$project/databases/(default)/documents"

    override suspend fun read(pass: Pass): Stored? {
        val found = batchGet(pass, listOf(home(pass))).singleOrNull()?.get("found")?.jsonObject ?: return null
        return Stored(data(found), found.getValue("updateTime").jsonPrimitive.content)
    }

    override suspend fun stories(pass: Pass, ids: Collection<String>): Map<String, String> =
        ids.filter(::safeId).chunked(100).flatMap { some -> batchGet(pass, some.map { story(pass, it) }) }.mapNotNull { it["found"]?.jsonObject }
            .associate { it.getValue("name").jsonPrimitive.content.substringAfterLast('/') to data(it) }

    override suspend fun write(pass: Pass, text: String, version: String?, add: Map<String, String>, remove: Collection<String>): Boolean {
        // One call takes 500 changes. Stories sent ahead do no harm if the last call then fails.
        val parts = add.entries.filter { safeId(it.key) }.chunked(200)
        for (some in parts.dropLast(1)) {
            val (code) = post(pass, "commit", buildJsonObject {
                putJsonArray("writes") { for ((id, json) in some) addJsonObject { putJsonObject("update") { document(story(pass, id), json) } } }
            })
            if (code != 200) throw IOException("commit: HTTP $code")
        }
        val gone = remove.filter(::safeId).chunked(200)
        val body = buildJsonObject {
            putJsonArray("writes") {
                addJsonObject {
                    putJsonObject("update") { document(home(pass), text) }
                    putJsonObject("currentDocument") { if (version == null) put("exists", false) else put("updateTime", version) }
                }
                for ((id, json) in parts.lastOrNull().orEmpty()) addJsonObject { putJsonObject("update") { document(story(pass, id), json) } }
                for (id in gone.firstOrNull().orEmpty()) addJsonObject { put("delete", story(pass, id)) }
            }
        }
        val (code, answer) = post(pass, "commit", body)
        if (code == 409 || code == 400 && "FAILED_PRECONDITION" in answer) return false
        if (code != 200) throw IOException("commit: HTTP $code")
        for (some in gone.drop(1)) delete(pass, some.map { story(pass, it) })
        return true
    }

    override suspend fun erase(pass: Pass) {
        while (true) {
            val (code, answer) = call(pass, "$place/${home(pass)}/stories?pageSize=300&mask.fieldPaths=none")
            if (code != 200) throw IOException("list: HTTP $code")
            val names = read(answer).jsonObject["documents"]?.jsonArray.orEmpty().map { it.jsonObject.getValue("name").jsonPrimitive.content }
            if (names.isEmpty()) break
            delete(pass, names)
        }
        delete(pass, listOf(home(pass)))
    }

    private suspend fun delete(pass: Pass, names: List<String>) {
        val (code) = post(pass, "commit", buildJsonObject { putJsonArray("writes") { names.forEach { addJsonObject { put("delete", it) } } } })
        if (code != 200) throw IOException("delete: HTTP $code")
    }

    private suspend fun batchGet(pass: Pass, names: List<String>): List<JsonObject> {
        val (code, answer) = post(pass, "batchGet", buildJsonObject { putJsonArray("documents") { names.forEach { add(JsonPrimitive(it)) } } })
        if (code != 200) throw IOException("batchGet: HTTP $code")
        return read(answer).jsonArray.map { it.jsonObject }
    }

    private fun read(answer: String): JsonElement = try {
        FileJson.parseToJsonElement(answer)
    } catch (error: SerializationException) {
        throw IOException(error)
    }

    private suspend fun post(pass: Pass, method: String, body: JsonElement) = call(pass, "$place/$database:$method", body)

    /** Sends [body], or only asks if there is none. Returns the HTTP code and the answer. */
    private suspend fun call(pass: Pass, address: String, body: JsonElement? = null): Pair<Int, String> = withContext(Dispatchers.IO) {
        val connection = URL(address).openConnection() as HttpURLConnection
        try {
            connection.connectTimeout = 15_000
            connection.readTimeout = 20_000
            connection.setRequestProperty("Authorization", "Bearer ${pass.token}")
            if (body != null) {
                connection.requestMethod = "POST"
                connection.doOutput = true
                connection.setRequestProperty("Content-Type", "application/json")
                connection.outputStream.use { it.write(body.toString().toByteArray()) }
            }
            val code = connection.responseCode
            code to (if (code < 400) connection.inputStream else connection.errorStream)?.bufferedReader()?.use { it.readText() }.orEmpty()
        } finally {
            connection.disconnect()
        }
    }

    private fun home(pass: Pass) = "$database/users/${pass.reader}"
    private fun story(pass: Pass, id: String) = "${home(pass)}/stories/$id"

    private companion object {
        /** An id becomes part of an address, so it may hold nothing that changes where that leads. */
        fun safeId(id: String) = id.isNotEmpty() && id.length <= 64 && id.all { it.isLetterOrDigit() && it.code < 128 || it == '-' || it == '_' }

        fun data(document: JsonObject): String =
            document["fields"]?.jsonObject?.get("data")?.jsonObject?.get("stringValue")?.jsonPrimitive?.content ?: throw IOException("no data")
    }

    private fun JsonObjectBuilder.document(name: String, text: String) {
        put("name", name)
        putJsonObject("fields") { putJsonObject("data") { put("stringValue", text) } }
    }
}
