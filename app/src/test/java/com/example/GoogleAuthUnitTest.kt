package com.example

import android.content.Context
import android.util.Base64
import androidx.test.core.app.ApplicationProvider
import com.example.auth.AuthMode
import com.example.auth.AuthRepository
import com.example.auth.AuthUserProfile
import com.example.auth.GoogleAuthConfig
import com.example.auth.GoogleIdTokenVerifier
import com.example.auth.SessionCryptoHelper
import com.example.auth.YouTubeWebProfileFetcher
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import okhttp3.OkHttpClient
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.nio.charset.StandardCharsets

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class GoogleAuthUnitTest {

    @Test
    fun `google auth config enforces exact url allowlists domains and detects post login state`() {
        assertEquals(
            "https://accounts.google.com/v3/signin/identifier?continue=https://www.youtube.com/signin?action_handle_signin=true&app=m&hl=az&next=%2F&dsh=S218631470:1797420968640340&flowEntry=ServiceLogin&flowName=GlifWebSignIn&hl=az&service=youtube",
            GoogleAuthConfig.GOOGLE_YOUTUBE_SIGNIN_URL
        )

        assertTrue(GoogleAuthConfig.isAllowedInAppAuthUrl("https://accounts.google.com/v3/signin/identifier"))
        assertTrue(GoogleAuthConfig.isAllowedInAppAuthUrl("https://accounts.google.az/ServiceLogin"))
        assertTrue(GoogleAuthConfig.isAllowedInAppAuthUrl("https://m.youtube.com/?hl=az"))
        assertTrue(GoogleAuthConfig.isAllowedInAppAuthUrl("https://myaccount.google.com/"))

        assertFalse(GoogleAuthConfig.isAllowedInAppAuthUrl("http://accounts.google.com/"))
        assertFalse(GoogleAuthConfig.isAllowedInAppAuthUrl("intent://accounts.google.com/#Intent;end"))
        assertFalse(GoogleAuthConfig.isAllowedInAppAuthUrl("javascript:alert(1)"))
        assertFalse(GoogleAuthConfig.isAllowedInAppAuthUrl("https://evil-phishing.example.com/login"))

        assertFalse(GoogleAuthConfig.isYouTubePostLoginLandingUrl("https://accounts.google.com/v3/signin/identifier"))
        assertFalse(GoogleAuthConfig.isYouTubePostLoginLandingUrl("https://www.youtube.com/signin?action_handle_signin=true"))
        assertTrue(GoogleAuthConfig.isYouTubePostLoginLandingUrl("https://m.youtube.com/"))
        assertTrue(GoogleAuthConfig.isYouTubePostLoginLandingUrl("https://www.youtube.com/?hl=az"))

        assertFalse(GoogleAuthConfig.hasAuthenticatedYouTubeCookies("VISITOR_INFO1_LIVE=abc; CONSENT=YES+1"))
        assertTrue(GoogleAuthConfig.hasAuthenticatedYouTubeCookies("SID=sid_val; SAPISID=sapi_val; PREF=tz=Asia.Baku"))
        assertTrue(GoogleAuthConfig.hasAuthenticatedYouTubeCookies("SID=sid_val; __Secure-3PAPISID=sec_val"))

        assertTrue(GoogleAuthConfig.isWebViewBlockedUrl("https://accounts.google.com/signin/rejected?error=disallowed_useragent"))
        assertTrue(GoogleAuthConfig.isWebViewBlockedPageContent("403. That's an error. Error: disallowed_useragent"))
    }

    @Test
    fun `youtube web profile fetcher parses account menu json and builds sapisid hash`() {
        val sampleJson = """
            {
              "actions": [
                {
                  "openPopupAction": {
                    "popup": {
                      "multiPageMenuRenderer": {
                        "header": {
                          "activeAccountHeaderRenderer": {
                            "accountName": { "simpleText": "Aysel Kərimova" },
                            "email": { "simpleText": "aysel.kerimova@gmail.com" },
                            "channelHandle": { "simpleText": "@ayselkerimova" },
                            "accountPhoto": {
                              "thumbnails": [
                                { "url": "//yt3.ggpht.com/small.jpg", "width": 48, "height": 48 },
                                { "url": "https://yt3.ggpht.com/large.jpg", "width": 176, "height": 176 }
                              ]
                            }
                          }
                        }
                      }
                    }
                  }
                }
              ]
            }
        """.trimIndent()

        val profile = YouTubeWebProfileFetcher.parseAccountMenuJson(sampleJson)
        assertNotNull(profile)
        assertEquals("Aysel Kərimova", profile?.displayName)
        assertEquals("aysel.kerimova@gmail.com", profile?.email)
        assertEquals("@ayselkerimova", profile?.channelHandle)
        assertEquals("https://yt3.ggpht.com/large.jpg", profile?.photoUrl)
        assertEquals(AuthUserProfile.AUTH_METHOD_GOOGLE_WEB, profile?.authMethod)

        val authHeader = YouTubeWebProfileFetcher.buildSapisidAuthorization(
            cookieMap = mapOf("SAPISID" to "test_sapisid_value"),
            origin = "https://www.youtube.com",
            timestampSec = 1_750_000_000L
        )
        assertNotNull(authHeader)
        assertTrue(authHeader!!.startsWith("SAPISIDHASH 1750000000_"))
    }

    @Test
    fun `jwt verifier validates matching claims and rejects invalid nonce aud iss or expiry`() {
        val nonce1 = GoogleIdTokenVerifier.generateNonce()
        val nonce2 = GoogleIdTokenVerifier.generateNonce()
        assertNotEquals(nonce1, nonce2)
        assertTrue(nonce1.length >= 32)

        val clientId = "test-web-client-id.apps.googleusercontent.com"
        val nowSec = 1_750_000_000L

        val validJwt = buildFakeUnsignedJwt(
            JSONObject()
                .put("sub", "109876543210")
                .put("aud", clientId)
                .put("iss", "https://accounts.google.com")
                .put("nonce", nonce1)
                .put("exp", nowSec + 3600L)
                .put("email", "istifadeci@example.com")
                .put("email_verified", true)
                .put("name", "Leyla Əliyeva")
                .put("given_name", "Leyla")
                .put("picture", "https://lh3.googleusercontent.com/a/avatar")
        )

        val validResult = GoogleIdTokenVerifier.parseAndValidateJwtClaims(
            idToken = validJwt,
            expectedClientId = clientId,
            expectedNonce = nonce1,
            nowEpochSec = nowSec
        )
        assertTrue(validResult.isSuccess)
        val claims = validResult.getOrThrow()
        assertEquals("109876543210", claims.subject)
        assertEquals("istifadeci@example.com", claims.email)
        assertEquals("Leyla Əliyeva", claims.name)
        assertTrue(claims.emailVerified)

        val badNonceResult = GoogleIdTokenVerifier.parseAndValidateJwtClaims(
            idToken = validJwt,
            expectedClientId = clientId,
            expectedNonce = nonce2,
            nowEpochSec = nowSec
        )
        assertTrue(badNonceResult.isFailure)

        val badAudResult = GoogleIdTokenVerifier.parseAndValidateJwtClaims(
            idToken = validJwt,
            expectedClientId = "other-client.apps.googleusercontent.com",
            expectedNonce = nonce1,
            nowEpochSec = nowSec
        )
        assertTrue(badAudResult.isFailure)

        val expiredResult = GoogleIdTokenVerifier.parseAndValidateJwtClaims(
            idToken = validJwt,
            expectedClientId = clientId,
            expectedNonce = nonce1,
            nowEpochSec = nowSec + 7200L
        )
        assertTrue(expiredResult.isFailure)
    }

    @Test
    fun `session crypto helper encrypts decrypts and rejects corrupted payloads`() {
        val crypto = SessionCryptoHelper()
        val original = """{"userId":"123","email":"test@example.com","displayName":"Kamran"}"""
        val encrypted = crypto.encrypt(original)
        assertNotEquals(original, encrypted)
        assertEquals(original, crypto.decrypt(encrypted))
        assertNull(crypto.decrypt("not_valid_base64_payload"))
    }

    @Test
    fun `auth repository persists verified profile rejects unauthenticated cookies and clears on sign out`() = runBlocking(kotlinx.coroutines.Dispatchers.Default) {
        val app = ApplicationProvider.getApplicationContext<YouTubeGoApp>()
        val repo = app.authRepository

        val badCookieResult = repo.completeWebSignIn("PREF=tz=Asia.Baku", null)
        assertTrue(badCookieResult.isFailure)

        val profile = AuthUserProfile(
            userId = "sub_42",
            email = "kamran@example.com",
            displayName = "Kamran Məmmədov",
            givenName = "Kamran",
            channelHandle = "@kamran",
            photoUrl = null
        )
        repo.persistVerifiedGoogleProfile(profile)

        val signedInState = repo.sessionState.first { it.isLoaded && it.mode == AuthMode.GOOGLE }
        assertEquals("Kamran Məmmədov", signedInState.profile?.displayName)
        assertEquals("kamran@example.com", signedInState.profile?.email)
        assertEquals("@kamran", signedInState.profile?.channelHandle)

        repo.signOut(app)
        val signedOutState = repo.sessionState.first { it.isLoaded && it.mode == AuthMode.SIGNED_OUT }
        assertNull(signedOutState.profile)
    }

    private fun buildFakeUnsignedJwt(payload: JSONObject): String {
        val header = Base64.encodeToString(
            """{"alg":"RS256","typ":"JWT"}""".toByteArray(StandardCharsets.UTF_8),
            Base64.URL_SAFE or Base64.NO_WRAP or Base64.NO_PADDING
        )
        val body = Base64.encodeToString(
            payload.toString().toByteArray(StandardCharsets.UTF_8),
            Base64.URL_SAFE or Base64.NO_WRAP or Base64.NO_PADDING
        )
        return "$header.$body.signature"
    }
}
