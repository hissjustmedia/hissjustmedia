package com.example.data.remote

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.ConnectionSpec
import okhttp3.Interceptor
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.IOException
import java.net.SocketTimeoutException
import java.net.UnknownHostException
import java.util.concurrent.TimeUnit
import javax.net.ssl.SSLException

sealed interface RemoteFetchOutcome {
    data class Success(
        val rawJson: String,
        val etag: String?,
        val headerSha256: String?
    ) : RemoteFetchOutcome

    data class NotModified(val etag: String?) : RemoteFetchOutcome

    data class HttpError(val code: Int, val message: String) : RemoteFetchOutcome

    data class NetworkError(
        val isOfflineLikely: Boolean,
        val message: String
    ) : RemoteFetchOutcome

    data class SecurityRejected(val message: String) : RemoteFetchOutcome
}

class RemoteConfigApiClient(baseClient: OkHttpClient) {

    private val httpsOnlyInterceptor = Interceptor { chain ->
        val request = chain.request()
        if (!request.url.isHttps) {
            throw IOException("Təhlükəsizlik xətası: Yalnız HTTPS bağlantısına icazə verilir.")
        }
        val response = chain.proceed(request)
        if (!response.request.url.isHttps) {
            response.close()
            throw IOException("Təhlükəsizlik xətası: HTTPS olmayan ünvana yönləndirmə bloklandı.")
        }
        response
    }

    private val tlsClient: OkHttpClient = baseClient.newBuilder()
        .connectionSpecs(listOf(ConnectionSpec.MODERN_TLS, ConnectionSpec.RESTRICTED_TLS))
        .followRedirects(true)
        .followSslRedirects(true)
        .addNetworkInterceptor(httpsOnlyInterceptor)
        .build()

    suspend fun fetchConfig(
        url: String,
        etag: String?,
        appVersionCode: Int,
        appVersionName: String,
        timeoutSeconds: Int
    ): RemoteFetchOutcome = withContext(Dispatchers.IO) {
        if (!RemoteConfigValidator.isValidHttpsUrl(url)) {
            return@withContext RemoteFetchOutcome.SecurityRejected(
                "Yalnız etibarlı HTTPS URL ünvanları qəbul edilir."
            )
        }

        val boundedTimeout = timeoutSeconds.coerceIn(3, 60).toLong()
        val callClient = tlsClient.newBuilder()
            .connectTimeout(boundedTimeout, TimeUnit.SECONDS)
            .readTimeout(boundedTimeout, TimeUnit.SECONDS)
            .callTimeout(boundedTimeout + 4L, TimeUnit.SECONDS)
            .build()

        val reqBuilder = Request.Builder()
            .url(url.trim())
            .get()
            .header("Accept", "application/json")
            .header("Cache-Control", "no-cache")
            .header("X-App-Package", "com.google.android.apps.youtube.mango")
            .header("X-App-Version-Code", appVersionCode.toString())
            .header("X-App-Version-Name", appVersionName)
            .header("X-Config-Schema", SUPPORTED_REMOTE_SCHEMA_VERSION.toString())

        if (!etag.isNullOrBlank()) {
            reqBuilder.header("If-None-Match", etag)
        }

        try {
            callClient.newCall(reqBuilder.build()).execute().use { response ->
                val code = response.code
                val respEtag = response.header("ETag") ?: etag
                if (code == 304) {
                    return@withContext RemoteFetchOutcome.NotModified(respEtag)
                }
                if (!response.isSuccessful) {
                    return@withContext RemoteFetchOutcome.HttpError(
                        code = code,
                        message = "Server HTTP $code cavabı qaytardı."
                    )
                }

                val body = response.body
                    ?: return@withContext RemoteFetchOutcome.HttpError(code, "Server boş cavab qaytardı.")

                val declaredLength = body.contentLength()
                if (declaredLength > MAX_PAYLOAD_BYTES) {
                    return@withContext RemoteFetchOutcome.SecurityRejected(
                        "Server konfiqurasiyası maksimum ölçüdən böyükdür."
                    )
                }

                val rawBytes = body.source().use { source ->
                    val buffer = okio.Buffer()
                    var totalRead = 0L
                    while (true) {
                        val read = source.read(buffer, 8192L)
                        if (read == -1L) break
                        totalRead += read
                        if (totalRead > MAX_PAYLOAD_BYTES) {
                            return@withContext RemoteFetchOutcome.SecurityRejected(
                                "Server cavabı 512 KB təhlükəsizlik limitini aşdı."
                            )
                        }
                    }
                    buffer.readByteArray()
                }

                val rawJson = rawBytes.toString(Charsets.UTF_8)
                val headerSha = response.header("X-Config-Sha256")
                RemoteFetchOutcome.Success(
                    rawJson = rawJson,
                    etag = respEtag,
                    headerSha256 = headerSha
                )
            }
        } catch (e: SSLException) {
            RemoteFetchOutcome.SecurityRejected("SSL/TLS sertifikat doğrulaması uğursuz oldu: ${e.message ?: "TLS xətası"}")
        } catch (e: UnknownHostException) {
            RemoteFetchOutcome.NetworkError(isOfflineLikely = true, message = "Serverə qoşulmaq mümkün olmadı (oflayn rejim).")
        } catch (e: SocketTimeoutException) {
            RemoteFetchOutcome.NetworkError(isOfflineLikely = false, message = "Server cavab vaxtı bitdi.")
        } catch (e: IOException) {
            val msg = e.message.orEmpty()
            if (msg.contains("HTTPS", ignoreCase = true)) {
                RemoteFetchOutcome.SecurityRejected(msg)
            } else {
                RemoteFetchOutcome.NetworkError(
                    isOfflineLikely = true,
                    message = "Şəbəkə əlaqəsi yoxdur və ya server əlçatmazdır."
                )
            }
        } catch (e: Exception) {
            RemoteFetchOutcome.NetworkError(
                isOfflineLikely = false,
                message = "Uzaqdan yoxlama zamanı xəta: ${e.localizedMessage ?: "naməlum"}"
            )
        }
    }

    private companion object {
        const val MAX_PAYLOAD_BYTES = 512L * 1024L
    }
}
