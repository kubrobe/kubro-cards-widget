package com.kubrobe.kubrocards.data

import com.kubrobe.kubrocards.core.Review
import com.kubrobe.kubrocards.core.StudyItem
import com.kubrobe.kubrocards.core.SyncRequest
import com.kubrobe.kubrocards.core.SyncResponse
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import java.io.IOException
import java.util.concurrent.TimeUnit

/**
 * Talks to the Kubro Cards Apps Script web app (its doPost, "sync" action).
 * One call saves your widget reviews and minutes, then brings back fresh cards, progress and stats.
 */
object Api {
    private val client = OkHttpClient.Builder()
        .connectTimeout(20, TimeUnit.SECONDS)
        .readTimeout(60, TimeUnit.SECONDS)
        .callTimeout(90, TimeUnit.SECONDS)
        .followRedirects(true) // Apps Script answers with a redirect to googleusercontent.com
        .build()

    suspend fun sync(url: String, key: String, reviews: List<Review>, study: List<StudyItem>): SyncResponse =
        withContext(Dispatchers.IO) {
            val json = AppJson.encodeToString(SyncRequest.serializer(), SyncRequest(key, "sync", reviews, study))
            val request = Request.Builder()
                .url(url)
                .post(json.toRequestBody("text/plain; charset=utf-8".toMediaType()))
                .build()
            client.newCall(request).execute().use { r ->
                val text = r.body?.string().orEmpty()
                if (!r.isSuccessful) throw IOException("The tracker answered with error ${r.code}.")
                if (text.trimStart().startsWith("<")) {
                    throw IOException("Got a web page instead of data. Use the link of the deployment whose access is \"Anyone\", ending in /exec.")
                }
                val res = AppJson.decodeFromString(SyncResponse.serializer(), text)
                if (!res.ok) throw IOException(res.error ?: "The tracker said no.")
                res
            }
        }
}
