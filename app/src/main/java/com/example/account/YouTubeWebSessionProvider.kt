package com.example.account

import android.webkit.CookieManager
import com.example.auth.GoogleAuthConfig
import com.example.auth.YouTubeWebProfileFetcher
import com.example.data.extractor.StreamClientHelper
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonPrimitive
import okhttp3.OkHttpClient
import okhttp3.Request
import java.util.Locale

interface WebCookieSource {
    fun getYoutubeCookieHeader(): String
    fun getMobileYoutubeCookieHeader(): String
    fun getGoogleCookieHeader(): String
}

class SystemWebCookieSource : WebCookieSource {
    override fun getYoutubeCookieHeader(): String = runCatching {
        CookieManager.getInstance().getCookie("https://www.youtube.com").orEmpty()
    }.getOrDefault("")

    override fun getMobileYoutubeCookieHeader(): String = runCatching {
        CookieManager.getInstance().getCookie("https://m.youtube.com").orEmpty()
    }.getOrDefault("")

    override fun getGoogleCookieHeader(): String = runCatching {
        CookieManager.getInstance().getCookie("https://accounts.google.com").orEmpty()
    }.getOrDefault("")
}

class YouTubeWebSessionProvider(
    private val httpClient: OkHttpClient,
    private val cookieSource: WebCookieSource = SystemWebCookieSource()
) {
    private val mutex = Mutex()

    @Volatile
    private var cachedConfig: YouTubeWebSessionConfig? = null

    fun hasAuthenticatedWebSession(): Boolean {
        val cookieMap = GoogleAuthConfig.parseCookieMap(buildMergedCookieHeader())
        return !cookieMap["SAPISID"].isNullOrBlank() ||
            !cookieMap["__Secure-1PAPISID"].isNullOrBlank() ||
            !cookieMap["__Secure-3PAPISID"].isNullOrBlank()
    }

    fun getCurrentCookieHeader(): String = buildMergedCookieHeader()

    fun getCurrentCookieMap(): Map<String, String> = GoogleAuthConfig.parseCookieMap(buildMergedCookieHeader())

    fun buildAuthorizationHeader(
        origin: String,
        cookieMap: Map<String, String> = getCurrentCookieMap()
    ): String? {
        return YouTubeWebProfileFetcher.buildSapisidAuthorization(
            cookieMap = cookieMap,
            origin = origin
        )
    }

    fun invalidateConfigCache() {
        cachedConfig = null
    }

    suspend fun getOrFetchSessionConfig(forceRefresh: Boolean = false): Result<YouTubeWebSessionConfig> {
        val cookieHeader = buildMergedCookieHeader()
        val cookieMap = GoogleAuthConfig.parseCookieMap(cookieHeader)
        val hasSapisid = !cookieMap["SAPISID"].isNullOrBlank() ||
            !cookieMap["__Secure-1PAPISID"].isNullOrBlank() ||
            !cookieMap["__Secure-3PAPISID"].isNullOrBlank()

        if (!hasSapisid) {
            return Result.failure(AccountAuthRequiredException())
        }

        val now = System.currentTimeMillis()
        val existing = cachedConfig
        if (!forceRefresh &&
            existing != null &&
            existing.cookieHeader == cookieHeader &&
            (now - existing.fetchedAtMs) < CONFIG_TTL_MS
        ) {
            return Result.success(existing)
        }

        return mutex.withLock {
            val freshHeader = buildMergedCookieHeader()
            val freshMap = GoogleAuthConfig.parseCookieMap(freshHeader)
            val rechecked = cachedConfig
            val nowLocked = System.currentTimeMillis()
            if (!forceRefresh &&
                rechecked != null &&
                rechecked.cookieHeader == freshHeader &&
                (nowLocked - rechecked.fetchedAtMs) < CONFIG_TTL_MS
            ) {
                return@withLock Result.success(rechecked)
            }

            withContext(Dispatchers.IO) {
                val html = fetchHomepageHtml(freshHeader)
                val parsed = parseYtCfgFromHtml(
                    html = html.orEmpty(),
                    cookieHeader = freshHeader,
                    cookieMap = freshMap
                )
                if (parsed.apiKey.isNotBlank()) {
                    cachedConfig = parsed
                }
                Result.success(parsed)
            }
        }
    }

    private fun fetchHomepageHtml(cookieHeader: String): String? {
        val targets = listOf(
            "https://www.youtube.com/?hl=az&persist_hl=1" to StreamClientHelper.UA_WEB,
            "https://m.youtube.com/?hl=az&persist_hl=1" to GoogleAuthConfig.MOBILE_USER_AGENT
        )
        for ((url, userAgent) in targets) {
            val req = Request.Builder()
                .url(url)
                .get()
                .header("Cookie", cookieHeader)
                .header("User-Agent", userAgent)
                .header("Accept-Language", "az,en-US;q=0.9,en;q=0.8")
                .build()
            val body = runCatching {
                httpClient.newCall(req).execute().use { resp ->
                    if (resp.isSuccessful) resp.body?.string() else null
                }
            }.getOrNull()
            if (!body.isNullOrBlank() && body.contains("INNERTUBE_API_KEY")) {
                return body
            }
        }
        return null
    }

    private fun buildMergedCookieHeader(): String {
        val merged = LinkedHashMap<String, String>()
        GoogleAuthConfig.parseCookieMap(cookieSource.getGoogleCookieHeader()).forEach { (k, v) -> merged[k] = v }
        GoogleAuthConfig.parseCookieMap(cookieSource.getMobileYoutubeCookieHeader()).forEach { (k, v) -> merged[k] = v }
        GoogleAuthConfig.parseCookieMap(cookieSource.getYoutubeCookieHeader()).forEach { (k, v) -> merged[k] = v }
        return merged.entries.joinToString("; ") { "${it.key}=${it.value}" }
    }

    companion object {
        private const val CONFIG_TTL_MS = 15L * 60L * 1000L
        const val DEFAULT_WEB_CLIENT_VERSION = "2.20260401.01.00"
        const val DEFAULT_MWEB_CLIENT_VERSION = "2.20260401.01.00"
        internal val NUMERIC_ID_REGEX = Regex("""^\d+$""")
        private val INVALID_HEADER_VALUE_REGEX = Regex("""[\s"'\\]""")
        private val json = Json { ignoreUnknownKeys = true }

        fun sanitizeDelegatedSessionId(raw: String?): String? {
            val cleaned = raw?.trim().orEmpty()
            return cleaned.takeIf { it.isNotEmpty() && NUMERIC_ID_REGEX.matches(it) }
        }

        fun sanitizeVisitorData(raw: String?): String? {
            val cleaned = raw?.trim().orEmpty()
            return cleaned.takeIf { it.isNotEmpty() && !INVALID_HEADER_VALUE_REGEX.containsMatchIn(it) }
        }

        fun parseYtCfgFromHtml(
            html: String,
            cookieHeader: String,
            cookieMap: Map<String, String>
        ): YouTubeWebSessionConfig {
            val cfgObj = extractYtCfgJson(html)
            val apiKey = (cfgObj?.get("INNERTUBE_API_KEY")?.jsonPrimitive?.contentOrNull
                ?: extractStringValue(html, "INNERTUBE_API_KEY"))
                ?.trim()
                .orEmpty()
            val clientName = (cfgObj?.get("INNERTUBE_CLIENT_NAME")?.jsonPrimitive?.contentOrNull
                ?: extractStringValue(html, "INNERTUBE_CLIENT_NAME"))
                ?.trim()
                .orEmpty()
            val isMwebCfg = clientName.equals("MWEB", ignoreCase = true) || clientName == "2"
            val parsedClientVersion = (cfgObj?.get("INNERTUBE_CLIENT_VERSION")?.jsonPrimitive?.contentOrNull
                ?: extractStringValue(html, "INNERTUBE_CLIENT_VERSION"))
                ?.trim()
                ?.takeIf { it.isNotEmpty() }
            val webClientVersion = if (isMwebCfg) {
                DEFAULT_WEB_CLIENT_VERSION
            } else {
                parsedClientVersion ?: DEFAULT_WEB_CLIENT_VERSION
            }
            val mwebClientVersion = if (isMwebCfg) {
                parsedClientVersion ?: DEFAULT_MWEB_CLIENT_VERSION
            } else {
                DEFAULT_MWEB_CLIENT_VERSION
            }
            val visitorData = sanitizeVisitorData(
                cfgObj?.get("VISITOR_DATA")?.jsonPrimitive?.contentOrNull
                    ?: extractStringValue(html, "VISITOR_DATA")
            )
            // Only DELEGATED_SESSION_ID (numeric Brand Account ID) is valid for X-Goog-PageId / onBehalfOfUser.
            // Never fall back to DATASYNC_ID (format "id||gaiaId"), which triggers HTTP 400 INVALID_ARGUMENT
            // on personal Google accounts.
            val delegatedSessionId = sanitizeDelegatedSessionId(
                cfgObj?.get("DELEGATED_SESSION_ID")?.jsonPrimitive?.contentOrNull
                    ?: extractStringValue(html, "DELEGATED_SESSION_ID")
            )
            val rawSessionIndex = cfgObj?.get("SESSION_INDEX")?.jsonPrimitive?.contentOrNull
                ?: extractStringValue(html, "SESSION_INDEX")
                ?: "0"
            val sessionIndex = rawSessionIndex.trim().filter { it.isDigit() }.ifBlank { "0" }
            val userSessionId = (cfgObj?.get("USER_SESSION_ID")?.jsonPrimitive?.contentOrNull
                ?: extractStringValue(html, "USER_SESSION_ID"))
                ?.trim()
                ?.takeIf { it.isNotEmpty() }

            return YouTubeWebSessionConfig(
                apiKey = apiKey,
                clientVersion = parsedClientVersion ?: DEFAULT_WEB_CLIENT_VERSION,
                visitorData = visitorData,
                delegatedSessionId = delegatedSessionId,
                sessionIndex = sessionIndex,
                userSessionId = userSessionId,
                cookieHeader = cookieHeader,
                cookieMap = cookieMap,
                webClientVersion = webClientVersion,
                mwebClientVersion = mwebClientVersion
            )
        }

        private fun extractYtCfgJson(html: String): JsonObject? {
            if (html.isBlank()) return null
            val marker = "ytcfg.set("
            var idx = html.indexOf(marker)
            while (idx >= 0) {
                val start = html.indexOf('{', idx + marker.length)
                if (start >= 0) {
                    val end = findMatchingBrace(html, start)
                    if (end > start) {
                        val candidate = html.substring(start, end + 1)
                        val parsed = runCatching { json.parseToJsonElement(candidate) as? JsonObject }.getOrNull()
                        if (parsed != null && (parsed.containsKey("INNERTUBE_API_KEY") || parsed.containsKey("VISITOR_DATA"))) {
                            return parsed
                        }
                    }
                }
                idx = html.indexOf(marker, idx + marker.length)
            }
            return null
        }

        private fun findMatchingBrace(text: String, openIndex: Int): Int {
            var depth = 0
            var inString = false
            var escaped = false
            for (i in openIndex until text.length) {
                val c = text[i]
                if (escaped) {
                    escaped = false
                    continue
                }
                if (c == '\\' && inString) {
                    escaped = true
                    continue
                }
                if (c == '"') {
                    inString = !inString
                    continue
                }
                if (!inString) {
                    if (c == '{') depth++
                    else if (c == '}') {
                        depth--
                        if (depth == 0) return i
                    }
                }
            }
            return -1
        }

        private fun extractStringValue(html: String, key: String): String? {
            val regex = Regex(""""$key"\s*:\s*"([^"]+)"""")
            return regex.find(html)?.groupValues?.getOrNull(1)?.takeIf { it.isNotBlank() }
        }
    }
}
