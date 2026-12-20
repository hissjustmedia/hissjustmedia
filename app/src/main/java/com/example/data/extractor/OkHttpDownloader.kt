package com.example.data.extractor

import android.content.Context
import okhttp3.Cache
import okhttp3.ConnectionPool
import okhttp3.OkHttpClient
import okhttp3.RequestBody.Companion.toRequestBody
import org.schabi.newpipe.extractor.downloader.Downloader
import org.schabi.newpipe.extractor.downloader.Request
import org.schabi.newpipe.extractor.downloader.Response
import org.schabi.newpipe.extractor.exceptions.ReCaptchaException
import java.io.File
import java.io.IOException
import java.util.concurrent.TimeUnit

class OkHttpDownloader private constructor(
    val client: OkHttpClient,
    val streamClient: OkHttpClient
) : Downloader() {

    @Throws(IOException::class, ReCaptchaException::class)
    override fun execute(request: Request): Response {
        val httpMethod = request.httpMethod()
        val url = request.url()
        val headers = request.headers()
        val dataToSend = request.dataToSend()

        val requestBody = when {
            dataToSend != null -> dataToSend.toRequestBody(null)
            httpMethod.equals("POST", ignoreCase = true) ||
                httpMethod.equals("PUT", ignoreCase = true) -> ByteArray(0).toRequestBody(null)
            else -> null
        }

        val builder = okhttp3.Request.Builder()
            .method(httpMethod, requestBody)
            .url(url)
            .header("User-Agent", USER_AGENT)

        // Forward YouTube consent cookie only for GET webpage requests, not youtubei JSON POST calls
        val isYoutubeHost = url.contains("youtube.com", ignoreCase = true) ||
            url.contains("youtu.be", ignoreCase = true)
        val isYoutubeiCall = url.contains("/youtubei/", ignoreCase = true)
        if (isYoutubeHost && !isYoutubeiCall && httpMethod.equals("GET", ignoreCase = true)) {
            builder.header("Cookie", "CONSENT=YES+cb.20210328-17-p0.en+FX+999; SOCS=CAI")
        }

        headers.forEach { (key, values) ->
            builder.removeHeader(key)
            values.forEach { value ->
                builder.addHeader(key, value)
            }
        }

        val targetClient = if (isYoutubeiCall) streamClient else client
        val okResponse = targetClient.newCall(builder.build()).execute()
        val statusCode = okResponse.code
        if (statusCode == 429) {
            okResponse.close()
            throw ReCaptchaException("reCaptcha Challenge requested", url)
        }

        val bodyString = okResponse.body?.string().orEmpty()
        val latestUrl = okResponse.request.url.toString()

        return Response(
            statusCode,
            okResponse.message,
            okResponse.headers.toMultimap(),
            bodyString,
            latestUrl
        )
    }

    fun clearHttpCache() {
        try {
            client.cache?.evictAll()
        } catch (_: Exception) {
        }
    }

    fun cacheSizeBytes(): Long {
        return try {
            client.cache?.size() ?: 0L
        } catch (_: Exception) {
            0L
        }
    }

    companion object {
        private const val USER_AGENT =
            "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.0.0 Safari/537.36"

        @Volatile
        private var INSTANCE: OkHttpDownloader? = null

        fun getInstance(context: Context): OkHttpDownloader {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: create(context.applicationContext).also { INSTANCE = it }
            }
        }

        private fun create(context: Context): OkHttpDownloader {
            val pool = ConnectionPool(6, 5, TimeUnit.MINUTES)
            val cacheDir = File(context.cacheDir, "newpipe_http_cache")
            val cache = Cache(cacheDir, 24L * 1024L * 1024L) // 24 MB HTTP cache for HTML/metadata
            val client = OkHttpClient.Builder()
                .cache(cache)
                .connectionPool(pool)
                .connectTimeout(20, TimeUnit.SECONDS)
                .readTimeout(25, TimeUnit.SECONDS)
                .writeTimeout(20, TimeUnit.SECONDS)
                .followRedirects(true)
                .followSslRedirects(true)
                .build()

            // Dedicated cache-free client for ExoPlayer byte-range media streams and youtubei API calls
            val streamClient = OkHttpClient.Builder()
                .connectionPool(pool)
                .connectTimeout(20, TimeUnit.SECONDS)
                .readTimeout(30, TimeUnit.SECONDS)
                .writeTimeout(20, TimeUnit.SECONDS)
                .followRedirects(true)
                .followSslRedirects(true)
                .build()

            return OkHttpDownloader(client = client, streamClient = streamClient)
        }
    }
}
