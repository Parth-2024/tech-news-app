package com.parth.technews.data

import android.content.Context
import android.net.Uri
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

    /** Keeps a saved story's photo and recording on the phone, so it works offline. */
    suspend fun keep(story: Story)

    suspend fun drop(id: String)
}

@Singleton
class PhonePhotos @Inject constructor(@ApplicationContext private val context: Context) : Photos {
    override suspend fun warm(stories: List<Story>) = stories.forEach { story ->
        if (story.image != null) SingletonImageLoader.get(context).execute(ImageRequest.Builder(context).data(story.image).size(1080).build())
    }

    override suspend fun keep(story: Story): Unit = withContext(Dispatchers.IO) {
        fetch(story.image, photo(context, story.id))
        fetch(story.audio, audio(context, story.id))
    }

    private fun fetch(url: String?, file: File) {
        if (url == null || file.length() > 0) return
        val partial = File(file.path + ".part")
        try {
            val connection = URL(url).openConnection() as HttpURLConnection
            try {
                connection.connectTimeout = 15_000
                connection.readTimeout = 20_000
                if (connection.responseCode != 200 || connection.contentLengthLong > MAX_BYTES) return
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

    override suspend fun drop(id: String): Unit = withContext(Dispatchers.IO) {
        photo(context, id).delete()
        audio(context, id).delete()
    }

    companion object {
        private const val MAX_BYTES = 15_000_000L

        private fun name(id: String) = id.filter(Char::isLetterOrDigit)
        private fun photo(context: Context, id: String) = File(context.filesDir, "photos/" + name(id))
        private fun audio(context: Context, id: String) = File(context.filesDir, "audio/" + name(id))

        /** What to show: the kept file if there is one, else the publisher's address. */
        fun source(context: Context, story: Story): Any? = photo(context, story.id).takeIf { it.length() > 0 } ?: story.image

        /** What to play: the kept file if there is one, else the published recording. */
        fun recording(context: Context, story: Story): Uri? =
            audio(context, story.id).takeIf { it.length() > 0 }?.let(Uri::fromFile) ?: story.audio?.let(Uri::parse)
    }
}
