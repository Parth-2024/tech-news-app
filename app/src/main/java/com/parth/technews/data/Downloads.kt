package com.parth.technews.data

import com.parth.technews.BuildConfig
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import javax.inject.Inject
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

fun interface Downloads {
    /** The text of a published file. Throws [IOException] when it can't be fetched. */
    suspend fun get(name: String): String
}

class HttpDownloads @Inject constructor() : Downloads {
    override suspend fun get(name: String): String = withContext(Dispatchers.IO) {
        val connection = URL(BuildConfig.FILES_URL + name).openConnection() as HttpURLConnection
        try {
            connection.connectTimeout = 15_000
            connection.readTimeout = 20_000
            if (connection.responseCode != 200) throw IOException("$name: HTTP ${connection.responseCode}")
            connection.inputStream.bufferedReader().use { it.readText() }
        } finally {
            connection.disconnect()
        }
    }
}
