package com.parth.technews.data

import com.parth.technews.BuildConfig
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import javax.inject.Inject
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put

const val MAX_QUESTION = 300
const val MAX_FEEDBACK = 2000

/** What a reader wrote to whoever runs the app. */
@Serializable
data class Feedback(val id: Long, val at: String, val text: String, val headline: String? = null, val app: String = "")

/** Why the helper said no. [Offline] also covers trouble at its end. */
enum class HelpProblem { Offline, MyLimit, EveryonesLimit, StoryGone }

class HelpException(val problem: HelpProblem) : Exception(problem.name)

/** Answers questions about a story and passes on feedback. Every call throws [HelpException] when it fails. */
interface Help {
    /** False in a build without the helper's address. Then neither feature shows. */
    val available: Boolean
    suspend fun ask(story: Story, question: String): String
    suspend fun send(text: String, story: Story?, app: String)

    /** Only for the owner, whose sign-in gives the [token]. */
    suspend fun feedback(token: String): List<Feedback>
    suspend fun remove(token: String, id: Long)
}

/** The helper in help/worker.js. It holds the AI, so the app needs no key. */
class HttpHelp @Inject constructor() : Help {
    override val available = BuildConfig.HELP_URL.isNotEmpty()

    @Serializable private data class Answer(val answer: String)
    @Serializable private data class Listing(val feedback: List<Feedback>)

    override suspend fun ask(story: Story, question: String): String = read<Answer>(
        // The helper looks the story up itself. The day tells it where.
        call("ask", buildJsonObject { put("story", story.id); put("day", story.publishedAt.take(10)); put("question", question) })
    ).answer

    override suspend fun send(text: String, story: Story?, app: String) {
        call("feedback", buildJsonObject { put("text", text); put("story", story?.id); put("headline", story?.headline); put("app", app) })
    }

    override suspend fun feedback(token: String) = read<Listing>(call("feedback", token = token)).feedback

    override suspend fun remove(token: String, id: Long) {
        call("feedback/done", buildJsonObject { put("id", id) }, token)
    }

    private inline fun <reified T> read(text: String): T = try {
        FileJson.decodeFromString<T>(text)
    } catch (_: SerializationException) {
        throw HelpException(HelpProblem.Offline)
    }

    /** Sends [body], or only asks if there is none. */
    private suspend fun call(path: String, body: JsonObject? = null, token: String? = null): String = withContext(Dispatchers.IO) {
        try {
            val connection = URL("${BuildConfig.HELP_URL}/$path").openConnection() as HttpURLConnection
            try {
                connection.connectTimeout = 15_000
                connection.readTimeout = 45_000
                if (token != null) connection.setRequestProperty("Authorization", "Bearer $token")
                if (body != null) {
                    connection.requestMethod = "POST"
                    connection.doOutput = true
                    connection.setRequestProperty("Content-Type", "application/json")
                    connection.outputStream.use { it.write(body.toString().toByteArray()) }
                }
                val code = connection.responseCode
                if (code != 200) throw HelpException(helpProblem(code, connection.errorStream?.bufferedReader()?.use { it.readText() }.orEmpty()))
                connection.inputStream.bufferedReader().use { it.readText() }
            } finally {
                connection.disconnect()
            }
        } catch (_: IOException) {
            throw HelpException(HelpProblem.Offline)
        }
    }
}

/** What the helper's refusal means for the reader. */
fun helpProblem(code: Int, answer: String): HelpProblem = when {
    code == 404 -> HelpProblem.StoryGone
    code == 429 && "yours" in answer -> HelpProblem.MyLimit
    code == 429 -> HelpProblem.EveryonesLimit
    else -> HelpProblem.Offline
}
