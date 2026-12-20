package com.example.auth

import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.nio.charset.StandardCharsets
import java.security.MessageDigest

/**
 * Fetches public Google/YouTube account profile details (display name, email, handle, avatar URL)
 * after the user completes Google Sign-In in the in-app WebView. Never reads or stores passwords.
 */
object YouTubeWebProfileFetcher {

    private const val YOUTUBE_ORIGIN = "https://www.youtube.com"
    private const val MOBILE_YOUTUBE_ORIGIN = "https://m.youtube.com"
    private const val ACCOUNT_MENU_WEB_URL = "https://www.youtube.com/youtubei/v1/account/account_menu?prettyPrint=false"
    private const val ACCOUNT_MENU_MWEB_URL = "https://m.youtube.com/youtubei/v1/account/account_menu?prettyPrint=false"
    private val jsonMediaType = "application/json; charset=utf-8".toMediaType()

    fun fetchSignedInProfile(
        httpClient: OkHttpClient,
        youtubeCookieHeader: String,
        googleCookieHeader: String? = null
    ): AuthUserProfile {
        val mergedCookies = mergeCookieHeaders(youtubeCookieHeader, googleCookieHeader)
        val cookieMap = GoogleAuthConfig.parseCookieMap(mergedCookies)

        val webProfile = fetchFromAccountMenu(
            httpClient = httpClient,
            endpointUrl = ACCOUNT_MENU_WEB_URL,
            origin = YOUTUBE_ORIGIN,
            clientName = "WEB",
            clientVersion = "2.20241120.01.00",
            cookieHeader = mergedCookies,
            cookieMap = cookieMap
        )
        if (webProfile != null) return webProfile

        val mwebProfile = fetchFromAccountMenu(
            httpClient = httpClient,
            endpointUrl = ACCOUNT_MENU_MWEB_URL,
            origin = MOBILE_YOUTUBE_ORIGIN,
            clientName = "MWEB",
            clientVersion = "2.20241120.01.00",
            cookieHeader = mergedCookies,
            cookieMap = cookieMap
        )
        if (mwebProfile != null) return mwebProfile

        val fallbackId = deriveStableSessionUserId(cookieMap)
        return AuthUserProfile(
            userId = fallbackId,
            email = "Google Hesabı",
            displayName = "Google İstifadəçisi",
            givenName = "İstifadəçi",
            channelHandle = null,
            photoUrl = null,
            authMethod = AuthUserProfile.AUTH_METHOD_GOOGLE_WEB
        )
    }

    private fun fetchFromAccountMenu(
        httpClient: OkHttpClient,
        endpointUrl: String,
        origin: String,
        clientName: String,
        clientVersion: String,
        cookieHeader: String,
        cookieMap: Map<String, String>
    ): AuthUserProfile? {
        return runCatching {
            val authHeader = buildSapisidAuthorization(cookieMap, origin)
            val payload = JSONObject()
                .put(
                    "context",
                    JSONObject().put(
                        "client",
                        JSONObject()
                            .put("clientName", clientName)
                            .put("clientVersion", clientVersion)
                            .put("hl", "az")
                    )
                )
                .toString()

            val requestBuilder = Request.Builder()
                .url(endpointUrl)
                .post(payload.toRequestBody(jsonMediaType))
                .header("Cookie", cookieHeader)
                .header("Origin", origin)
                .header("Referer", "$origin/")
                .header("X-Origin", origin)
                .header("User-Agent", GoogleAuthConfig.MOBILE_USER_AGENT)
                .header("Content-Type", "application/json")

            if (!authHeader.isNullOrBlank()) {
                requestBuilder.header("Authorization", authHeader)
            }

            httpClient.newCall(requestBuilder.build()).execute().use { response ->
                if (!response.isSuccessful) return@use null
                val body = response.body?.string().orEmpty()
                if (body.isBlank()) return@use null
                parseAccountMenuJson(body, deriveStableSessionUserId(cookieMap))
            }
        }.getOrNull()
    }

    fun parseAccountMenuJson(
        rawJson: String,
        fallbackUserId: String = "google_web_user"
    ): AuthUserProfile? {
        return runCatching {
            val root = JSONObject(rawJson)
            val header = findJsonObjectByKey(root, "activeAccountHeaderRenderer") ?: return null

            val displayName = extractText(header.opt("accountName"))
                ?.takeIf { it.isNotBlank() }
                ?: return null
            val email = extractText(header.opt("email"))
                ?.takeIf { it.isNotBlank() }
                ?: extractText(header.opt("channelHandle"))?.takeIf { it.isNotBlank() }
                ?: "Google Hesabı"
            val handle = extractText(header.opt("channelHandle"))
                ?.takeIf { it.isNotBlank() }
            val photoUrl = extractLargestThumbnailUrl(header.optJSONObject("accountPhoto"))
            val givenName = displayName.substringBefore(' ').ifBlank { displayName }
            val userIdSource = handle ?: email
            val userId = "gweb_${sha256Short(userIdSource.ifBlank { fallbackUserId })}"

            AuthUserProfile(
                userId = userId,
                email = email,
                displayName = displayName,
                givenName = givenName,
                channelHandle = handle,
                photoUrl = photoUrl,
                authMethod = AuthUserProfile.AUTH_METHOD_GOOGLE_WEB
            )
        }.getOrNull()
    }

    fun buildSapisidAuthorization(
        cookieMap: Map<String, String>,
        origin: String = YOUTUBE_ORIGIN,
        timestampSec: Long = System.currentTimeMillis() / 1000L
    ): String? {
        val parts = mutableListOf<String>()
        cookieMap["SAPISID"]?.takeIf { it.isNotBlank() }?.let { sapisid ->
            parts += "SAPISIDHASH ${timestampSec}_${sha1Hex("$timestampSec $sapisid $origin")}"
        }
        cookieMap["__Secure-1PAPISID"]?.takeIf { it.isNotBlank() }?.let { sapisid1p ->
            parts += "SAPISID1PHASH ${timestampSec}_${sha1Hex("$timestampSec $sapisid1p $origin")}"
        }
        cookieMap["__Secure-3PAPISID"]?.takeIf { it.isNotBlank() }?.let { sapisid3p ->
            parts += "SAPISID3PHASH ${timestampSec}_${sha1Hex("$timestampSec $sapisid3p $origin")}"
        }
        return parts.takeIf { it.isNotEmpty() }?.joinToString(" ")
    }

    private fun mergeCookieHeaders(primary: String, secondary: String?): String {
        val merged = LinkedHashMap<String, String>()
        GoogleAuthConfig.parseCookieMap(secondary).forEach { (k, v) -> merged[k] = v }
        GoogleAuthConfig.parseCookieMap(primary).forEach { (k, v) -> merged[k] = v }
        return merged.entries.joinToString("; ") { "${it.key}=${it.value}" }
    }

    private fun deriveStableSessionUserId(cookieMap: Map<String, String>): String {
        val seed = cookieMap["SAPISID"]
            ?: cookieMap["__Secure-3PAPISID"]
            ?: cookieMap["SID"]
            ?: "session"
        return "gweb_${sha256Short(seed)}"
    }

    private fun findJsonObjectByKey(node: Any?, targetKey: String): JSONObject? {
        when (node) {
            is JSONObject -> {
                if (node.has(targetKey)) {
                    node.optJSONObject(targetKey)?.let { return it }
                }
                val keys = node.keys()
                while (keys.hasNext()) {
                    val key = keys.next()
                    val found = findJsonObjectByKey(node.opt(key), targetKey)
                    if (found != null) return found
                }
            }
            is JSONArray -> {
                for (i in 0 until node.length()) {
                    val found = findJsonObjectByKey(node.opt(i), targetKey)
                    if (found != null) return found
                }
            }
        }
        return null
    }

    private fun extractText(node: Any?): String? {
        val obj = node as? JSONObject ?: return null
        val simple = obj.optString("simpleText", "").trim()
        if (simple.isNotEmpty()) return simple
        val runs = obj.optJSONArray("runs") ?: return null
        val sb = StringBuilder()
        for (i in 0 until runs.length()) {
            val part = runs.optJSONObject(i)?.optString("text", "").orEmpty()
            sb.append(part)
        }
        return sb.toString().trim().takeIf { it.isNotEmpty() }
    }

    private fun extractLargestThumbnailUrl(photoObj: JSONObject?): String? {
        val thumbnails = photoObj?.optJSONArray("thumbnails") ?: return null
        var bestUrl: String? = null
        var bestWidth = -1
        for (i in 0 until thumbnails.length()) {
            val item = thumbnails.optJSONObject(i) ?: continue
            val rawUrl = item.optString("url", "").trim()
            if (rawUrl.isEmpty()) continue
            val normalized = when {
                rawUrl.startsWith("//") -> "https:$rawUrl"
                rawUrl.startsWith("http://") -> rawUrl.replaceFirst("http://", "https://")
                else -> rawUrl
            }
            val width = item.optInt("width", 0)
            if (width >= bestWidth) {
                bestWidth = width
                bestUrl = normalized
            }
        }
        return bestUrl
    }

    private fun sha1Hex(input: String): String {
        val digest = MessageDigest.getInstance("SHA-1").digest(input.toByteArray(StandardCharsets.UTF_8))
        return digest.joinToString("") { "%02x".format(it) }
    }

    private fun sha256Short(input: String): String {
        val digest = MessageDigest.getInstance("SHA-256").digest(input.toByteArray(StandardCharsets.UTF_8))
        return digest.take(10).joinToString("") { "%02x".format(it) }
    }
}
