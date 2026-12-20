package com.example.auth

import android.util.Base64
import kotlinx.serialization.Serializable
import okhttp3.FormBody
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONObject
import java.nio.charset.StandardCharsets
import java.security.SecureRandom

enum class AuthMode(val storageValue: String) {
    SIGNED_OUT("signed_out"),
    GUEST("guest"),
    GOOGLE("google");

    companion object {
        fun fromStorage(raw: String?): AuthMode =
            entries.firstOrNull { it.storageValue == raw } ?: SIGNED_OUT
    }
}

@Serializable
data class AuthUserProfile(
    val userId: String,
    val email: String,
    val displayName: String,
    val givenName: String,
    val channelHandle: String? = null,
    val photoUrl: String? = null,
    val authMethod: String = AUTH_METHOD_GOOGLE_WEB,
    val signedInAtMs: Long = System.currentTimeMillis()
) {
    companion object {
        const val AUTH_METHOD_GOOGLE_WEB = "google_web"
        const val AUTH_METHOD_GOOGLE_IDENTITY = "google_identity"
    }
}

data class AuthSessionState(
    val mode: AuthMode = AuthMode.SIGNED_OUT,
    val profile: AuthUserProfile? = null,
    val isLoaded: Boolean = false
) {
    val isSignedInWithGoogle: Boolean
        get() = mode == AuthMode.GOOGLE && profile != null

    val isGuest: Boolean
        get() = mode == AuthMode.GUEST
}

sealed interface GoogleIdentityResult {
    data class Success(val profile: AuthUserProfile) : GoogleIdentityResult
    data object Cancelled : GoogleIdentityResult
    data object NoGoogleAccounts : GoogleIdentityResult
    data object ClientIdNotConfigured : GoogleIdentityResult
    data class Error(val messageAz: String) : GoogleIdentityResult
}

object GoogleAuthConfig {

    const val GOOGLE_YOUTUBE_SIGNIN_URL =
        "https://accounts.google.com/v3/signin/identifier?continue=https://www.youtube.com/signin?action_handle_signin=true&app=m&hl=az&next=%2F&dsh=S218631470:1797420968640340&flowEntry=ServiceLogin&flowName=GlifWebSignIn&hl=az&service=youtube"

    /**
     * Standard mobile Chrome User-Agent without the `; wv)` WebView marker so Google serves its
     * native mobile GlifWebSignIn layout inside the in-app browser without desktop distortion.
     */
    const val MOBILE_USER_AGENT =
        "Mozilla/5.0 (Linux; Android 14; Mobile) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.6778.200 Mobile Safari/537.36"

    private val accountsCcTldRegex =
        Regex("""^accounts\.google\.[a-z]{2,3}(\.[a-z]{2})?$""")

    private val allowedDomainSuffixes = listOf(
        ".google.com",
        ".youtube.com",
        ".googleapis.com",
        ".gstatic.com",
        ".googleusercontent.com"
    )

    private val allowedExactHosts = setOf(
        "google.com",
        "youtube.com",
        "googleapis.com",
        "gstatic.com",
        "googleusercontent.com"
    )

    fun extractHttpsHost(url: String): String? {
        val trimmed = url.trim()
        if (!trimmed.startsWith("https://", ignoreCase = true)) return null
        val afterScheme = trimmed.substring(8)
        val authority = afterScheme
            .substringBefore('/')
            .substringBefore('?')
            .substringBefore('#')
            .substringAfterLast('@')
            .substringBefore(':')
            .lowercase()
        return authority.takeIf { it.isNotBlank() && !it.contains(' ') }
    }

    fun extractPath(url: String): String {
        val trimmed = url.trim()
        val schemeIdx = trimmed.indexOf("://")
        val afterScheme = if (schemeIdx >= 0) trimmed.substring(schemeIdx + 3) else trimmed
        val slashIdx = afterScheme.indexOf('/')
        if (slashIdx < 0) return "/"
        return afterScheme.substring(slashIdx)
            .substringBefore('?')
            .substringBefore('#')
            .ifBlank { "/" }
    }

    fun isAllowedInAppAuthUrl(url: String): Boolean {
        val host = extractHttpsHost(url) ?: return false
        if (host in allowedExactHosts) return true
        if (accountsCcTldRegex.matches(host)) return true
        return allowedDomainSuffixes.any { suffix -> host.endsWith(suffix) }
    }

    fun isYouTubePostLoginLandingUrl(url: String): Boolean {
        val host = extractHttpsHost(url) ?: return false
        val isYouTubeHost = host == "www.youtube.com" || host == "m.youtube.com" || host == "youtube.com"
        if (!isYouTubeHost) return false
        val path = extractPath(url).lowercase()
        return !path.startsWith("/signin") &&
            !path.startsWith("/signin_prompt") &&
            !path.startsWith("/account_transfer") &&
            !path.startsWith("/logout")
    }

    fun isWebViewBlockedUrl(url: String): Boolean {
        val lower = url.lowercase()
        return lower.contains("disallowed_useragent") ||
            lower.contains("/signin/rejected") ||
            lower.contains("/embedded/rejected") ||
            lower.contains("error=disallowed_useragent")
    }

    fun isWebViewBlockedPageContent(text: String?): Boolean {
        if (text.isNullOrBlank()) return false
        val lower = text.lowercase()
        return lower.contains("disallowed_useragent") ||
            lower.contains("this browser or app may not be secure") ||
            lower.contains("bu brauzer və ya tətbiq təhlükəsiz olmaya bilər") ||
            lower.contains("bu tarayıcı veya uygulama güvenli olmayabilir") ||
            lower.contains("403. that’s an error") ||
            lower.contains("403. that's an error")
    }

    fun parseCookieMap(cookieHeader: String?): Map<String, String> {
        if (cookieHeader.isNullOrBlank()) return emptyMap()
        val result = LinkedHashMap<String, String>()
        cookieHeader.split(';').forEach { part ->
            val eqIdx = part.indexOf('=')
            if (eqIdx > 0) {
                val key = part.substring(0, eqIdx).trim()
                val value = part.substring(eqIdx + 1).trim()
                if (key.isNotEmpty() && value.isNotEmpty()) {
                    result[key] = value
                }
            }
        }
        return result
    }

    fun hasAuthenticatedYouTubeCookies(cookieHeader: String?): Boolean {
        val cookies = parseCookieMap(cookieHeader)
        if (cookies.isEmpty()) return false
        val hasSid = !cookies["SID"].isNullOrBlank()
        val hasSapisid = !cookies["SAPISID"].isNullOrBlank() ||
            !cookies["__Secure-3PAPISID"].isNullOrBlank() ||
            !cookies["__Secure-1PAPISID"].isNullOrBlank()
        return hasSid && hasSapisid
    }
}

data class JwtPayloadClaims(
    val subject: String,
    val email: String?,
    val emailVerified: Boolean,
    val name: String?,
    val givenName: String?,
    val pictureUrl: String?,
    val audience: String?,
    val issuer: String?,
    val nonce: String?,
    val expiresAtEpochSec: Long
)

object GoogleIdTokenVerifier {

    private val secureRandom = SecureRandom()
    private val validIssuers = setOf("https://accounts.google.com", "accounts.google.com")
    private const val TOKEN_INFO_ENDPOINT = "https://oauth2.googleapis.com/tokeninfo"

    fun generateNonce(): String {
        val bytes = ByteArray(32)
        secureRandom.nextBytes(bytes)
        return Base64.encodeToString(bytes, Base64.URL_SAFE or Base64.NO_WRAP or Base64.NO_PADDING)
    }

    fun parseAndValidateJwtClaims(
        idToken: String,
        expectedClientId: String,
        expectedNonce: String,
        nowEpochSec: Long = System.currentTimeMillis() / 1000L
    ): Result<JwtPayloadClaims> {
        return runCatching {
            val parts = idToken.split('.')
            require(parts.size == 3) { "ID token formatı etibarsızdır." }
            val payloadBytes = Base64.decode(
                parts[1],
                Base64.URL_SAFE or Base64.NO_WRAP or Base64.NO_PADDING
            )
            val json = JSONObject(String(payloadBytes, StandardCharsets.UTF_8))

            val subject = json.optString("sub", "").trim()
            require(subject.isNotEmpty()) { "Hesab identifikatoru tapılmadı." }

            val audience = json.optString("aud", "").trim()
            require(audience == expectedClientId) { "Token auditoriyası (aud) uyğun deyil." }

            val issuer = json.optString("iss", "").trim()
            require(issuer in validIssuers) { "Token buraxıcısı (iss) etibarlı deyil." }

            val nonce = json.optString("nonce", "").trim()
            require(nonce == expectedNonce) { "Təhlükəsizlik nonce dəyəri uyğun gəlmədi." }

            val expiresAt = json.optLong("exp", 0L)
            require(expiresAt > nowEpochSec) { "Giriş sessiyasının vaxtı bitib." }

            val email = json.optString("email", "").trim().takeIf { it.isNotEmpty() }
            val emailVerified = json.optBoolean("email_verified", false)
            val name = json.optString("name", "").trim().takeIf { it.isNotEmpty() }
            val givenName = json.optString("given_name", "").trim().takeIf { it.isNotEmpty() }
            val picture = json.optString("picture", "").trim().takeIf { it.isNotEmpty() }

            JwtPayloadClaims(
                subject = subject,
                email = email,
                emailVerified = emailVerified,
                name = name,
                givenName = givenName,
                pictureUrl = picture,
                audience = audience,
                issuer = issuer,
                nonce = nonce,
                expiresAtEpochSec = expiresAt
            )
        }
    }

    fun verifyWithGoogleTokenInfo(
        httpClient: OkHttpClient,
        idToken: String,
        expectedClientId: String,
        expectedNonce: String,
        nowEpochSec: Long = System.currentTimeMillis() / 1000L
    ): Result<JwtPayloadClaims> {
        val localClaims = parseAndValidateJwtClaims(
            idToken = idToken,
            expectedClientId = expectedClientId,
            expectedNonce = expectedNonce,
            nowEpochSec = nowEpochSec
        ).getOrElse { return Result.failure(it) }

        return runCatching {
            val requestBody = FormBody.Builder()
                .add("id_token", idToken)
                .build()
            val request = Request.Builder()
                .url(TOKEN_INFO_ENDPOINT)
                .post(requestBody)
                .build()

            httpClient.newCall(request).execute().use { response ->
                if (!response.isSuccessful) {
                    error("Google token doğrulaması rədd edildi (HTTP ${response.code}).")
                }
                val bodyString = response.body?.string().orEmpty()
                val json = JSONObject(bodyString)
                val remoteAud = json.optString("aud", "").trim()
                val remoteSub = json.optString("sub", "").trim()
                val remoteIss = json.optString("iss", "").trim()
                val remoteExp = json.optString("exp", "0").toLongOrNull() ?: json.optLong("exp", 0L)

                require(remoteAud == expectedClientId) { "Server token auditoriyası uyğun deyil." }
                require(remoteSub == localClaims.subject) { "Hesab identifikatoru uyğunlaşmadı." }
                require(remoteIss.isEmpty() || remoteIss in validIssuers) { "Server token buraxıcısı etibarlı deyil." }
                require(remoteExp > nowEpochSec) { "Token müddəti bitib." }

                val remoteEmail = json.optString("email", "").trim().takeIf { it.isNotEmpty() }
                val remoteEmailVerified = json.optString("email_verified", "").let {
                    it.equals("true", ignoreCase = true) || json.optBoolean("email_verified", false)
                }
                val remoteName = json.optString("name", "").trim().takeIf { it.isNotEmpty() }
                val remoteGivenName = json.optString("given_name", "").trim().takeIf { it.isNotEmpty() }
                val remotePicture = json.optString("picture", "").trim().takeIf { it.isNotEmpty() }

                localClaims.copy(
                    email = remoteEmail ?: localClaims.email,
                    emailVerified = remoteEmailVerified || localClaims.emailVerified,
                    name = remoteName ?: localClaims.name,
                    givenName = remoteGivenName ?: localClaims.givenName,
                    pictureUrl = remotePicture ?: localClaims.pictureUrl
                )
            }
        }
    }
}
