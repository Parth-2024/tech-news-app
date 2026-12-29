package com.parth.technews.data

import android.content.Context
import coil3.SingletonImageLoader
import coil3.request.ImageRequest
import dagger.hilt.android.qualifiers.ApplicationContext
import java.io.File
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

interface Photos {
    /** Puts an edition's photos in the image cache, so the morning works offline. */
    suspend fun warm(stories: List<Story>)

    /** Keeps a saved story's photo on the phone. The cache alone may drop it. */
    suspend fun keep(story: Story)

    suspend fun drop(id: String)
}

@Singleton
class PhonePhotos @Inject constructor(@ApplicationContext private val context: Context) : Photos {
    override suspend fun warm(stories: List<Story>) = stories.forEach { story ->
        if (story.image != null) SingletonImageLoader.get(context).execute(ImageRequest.Builder(context).data(story.image).size(1080).build())
    }

    override suspend fun keep(story: Story): Unit = withContext(Dispatchers.IO) {
        val file = file(context, story.id)
        if (story.image == null || file.length() > 0) return@withContext
        val partial = File(file.path + ".part")
        try {
            val connection = URL(story.image).openConnection() as HttpURLConnection
            try {
                connection.connectTimeout = 15_000
                connection.readTimeout = 20_000
                if (connection.responseCode != 200 || connection.contentLengthLong > MAX_BYTES) return@withContext
                file.parentFile!!.mkdirs()
                connection.inputStream.use { input -> partial.outputStream().use { input.copyTo(it); it.fd.sync() } }
                partial.renameTo(file)
            } finally {
                connection.disconnect()
            }
        } catch (_: IOException) {
            // The next download tries again.
        } finally {
            partial.delete()
        }
    }

    override suspend fun drop(id: String): Unit = withContext(Dispatchers.IO) { file(context, id).delete() }

    companion object {
        private const val MAX_BYTES = 15_000_000L

        private fun file(context: Context, id: String) = File(context.filesDir, "photos/" + id.filter(Char::isLetterOrDigit))

        /** What to show: the kept file if there is one, else the publisher's address. */
        fun source(context: Context, story: Story): Any? = file(context, story.id).takeIf { it.length() > 0 } ?: story.image
    }
}
