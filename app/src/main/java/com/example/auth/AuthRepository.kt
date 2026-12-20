package com.example.auth

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.content.MutableContextWrapper
import android.webkit.CookieManager
import android.webkit.WebStorage
import androidx.credentials.ClearCredentialStateRequest
import androidx.credentials.CredentialManager
import androidx.credentials.CustomCredential
import androidx.credentials.GetCredentialRequest
import androidx.credentials.exceptions.GetCredentialCancellationException
import androidx.credentials.exceptions.GetCredentialException
import androidx.credentials.exceptions.NoCredentialException
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.BuildConfig
import com.google.android.libraries.identity.googleid.GetGoogleIdOption
import com.google.android.libraries.identity.googleid.GetSignInWithGoogleOption
import com.google.android.libraries.identity.googleid.GoogleIdTokenCredential
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import okhttp3.OkHttpClient

private val Context.authDataStore: DataStore<Preferences> by preferencesDataStore(
    name = "youtube_go_auth_session_store"
)

class AuthRepository(
    private val appContext: Context,
    private val httpClient: OkHttpClient,
    private val cryptoHelper: SessionCryptoHelper = SessionCryptoHelper()
) {
    companion object {
        const val ACCOUNT_ID_GUEST = "guest"
        private const val PLACEHOLDER_CLIENT_ID = "MY_GOOGLE_WEB_CLIENT_ID"
        private val KEY_AUTH_MODE = stringPreferencesKey("auth_mode")
        private val KEY_ENCRYPTED_PROFILE = stringPreferencesKey("encrypted_profile")
    }

    private val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
    }

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    private val _sessionState = MutableStateFlow(AuthSessionState())
    val sessionState: StateFlow<AuthSessionState> = _sessionState.asStateFlow()

    private val _activeAccountId = MutableStateFlow(ACCOUNT_ID_GUEST)
    val activeAccountId: StateFlow<String> = _activeAccountId.asStateFlow()

    init {
        scope.launch {
            appContext.authDataStore.data.collectLatest { prefs ->
                val mode = AuthMode.fromStorage(prefs[KEY_AUTH_MODE])
                val encrypted = prefs[KEY_ENCRYPTED_PROFILE]
                val profile = if (mode == AuthMode.GOOGLE && !encrypted.isNullOrBlank()) {
                    cryptoHelper.decrypt(encrypted)?.let { decrypted ->
                        runCatching { json.decodeFromString<AuthUserProfile>(decrypted) }.getOrNull()
                    }
                } else {
                    null
                }
                val resolvedMode = if (mode == AuthMode.GOOGLE && profile == null) {
                    AuthMode.SIGNED_OUT
                } else {
                    mode
                }
                val newState = AuthSessionState(
                    mode = resolvedMode,
                    profile = profile,
                    isLoaded = true
                )
                _activeAccountId.value = resolveAccountId(newState)
                _sessionState.value = newState
            }
        }
    }

    fun currentAccountId(): String = resolveAccountId(_sessionState.value)

    private fun resolveAccountId(state: AuthSessionState): String {
        if (state.mode == AuthMode.GOOGLE && state.profile != null) {
            val id = state.profile.userId.trim().ifBlank { state.profile.email.trim() }
            if (id.isNotBlank()) return id
        }
        return ACCOUNT_ID_GUEST
    }

    fun isGoogleIdentityConfigured(): Boolean {
        val raw = BuildConfig.GOOGLE_WEB_CLIENT_ID.trim()
        return raw.isNotEmpty() && raw != PLACEHOLDER_CLIENT_ID
    }

    suspend fun enterGuestMode() {
        withContext(Dispatchers.IO) {
            appContext.authDataStore.edit { prefs ->
                prefs[KEY_AUTH_MODE] = AuthMode.GUEST.storageValue
                prefs.remove(KEY_ENCRYPTED_PROFILE)
            }
        }
    }

    suspend fun persistVerifiedGoogleProfile(profile: AuthUserProfile) {
        withContext(Dispatchers.IO) {
            val serialized = json.encodeToString(profile)
            val encrypted = cryptoHelper.encrypt(serialized)
            appContext.authDataStore.edit { prefs ->
                prefs[KEY_AUTH_MODE] = AuthMode.GOOGLE.storageValue
                prefs[KEY_ENCRYPTED_PROFILE] = encrypted
            }
        }
    }

    /**
     * Completes sign-in after the in-app Google WebView reaches YouTube with authenticated cookies.
     * Persists WebView cookies and saves the encrypted profile locally so the user stays signed in.
     */
    suspend fun completeWebSignIn(
        youtubeCookies: String,
        googleCookies: String? = null
    ): Result<AuthUserProfile> {
        return withContext(Dispatchers.IO) {
            runCatching {
                val hasCookies = GoogleAuthConfig.hasAuthenticatedYouTubeCookies(youtubeCookies) ||
                    GoogleAuthConfig.hasAuthenticatedYouTubeCookies(googleCookies)
                require(hasCookies) {
                    "Google giriş sessiyası təsdiqlənmədi. Zəhmət olmasa yenidən daxil olun."
                }
                runCatching { CookieManager.getInstance().flush() }
                val profile = YouTubeWebProfileFetcher.fetchSignedInProfile(
                    httpClient = httpClient,
                    youtubeCookieHeader = youtubeCookies,
                    googleCookieHeader = googleCookies
                )
                persistVerifiedGoogleProfile(profile)
                profile
            }
        }
    }

    /**
     * Official Google Identity (Credential Manager) fallback used when Google blocks embedded WebView
     * login on the device or network. Never opens Chrome or any external browser.
     */
    suspend fun signInWithGoogleIdentityFallback(
        uiContext: Context,
        forceAccountPicker: Boolean = true
    ): GoogleIdentityResult {
        val clientId = BuildConfig.GOOGLE_WEB_CLIENT_ID.trim()
        if (clientId.isEmpty() || clientId == PLACEHOLDER_CLIENT_ID) {
            return GoogleIdentityResult.ClientIdNotConfigured
        }

        val activityContext = uiContext.findActivity() ?: uiContext
        val wrappedUiContext = MutableContextWrapper(activityContext)
        val credentialManager = CredentialManager.create(activityContext)
        val nonce = GoogleIdTokenVerifier.generateNonce()

        val credentialResponse = try {
            if (forceAccountPicker) {
                requestViaSignInButtonSheet(credentialManager, wrappedUiContext, clientId, nonce)
            } else {
                try {
                    val googleIdOption = GetGoogleIdOption.Builder()
                        .setFilterByAuthorizedAccounts(true)
                        .setServerClientId(clientId)
                        .setAutoSelectEnabled(true)
                        .setNonce(nonce)
                        .build()
                    val request = GetCredentialRequest.Builder()
                        .addCredentialOption(googleIdOption)
                        .build()
                    credentialManager.getCredential(
                        request = request,
                        context = wrappedUiContext
                    )
                } catch (_: NoCredentialException) {
                    requestViaSignInButtonSheet(credentialManager, wrappedUiContext, clientId, nonce)
                }
            }
        } catch (_: GetCredentialCancellationException) {
            return GoogleIdentityResult.Cancelled
        } catch (_: NoCredentialException) {
            return GoogleIdentityResult.NoGoogleAccounts
        } catch (e: GetCredentialException) {
            return GoogleIdentityResult.Error(
                e.errorMessage?.toString()?.takeIf { it.isNotBlank() }
                    ?: "Google Identity girişi alınmadı."
            )
        } catch (e: Exception) {
            return GoogleIdentityResult.Error(
                e.localizedMessage?.takeIf { it.isNotBlank() }
                    ?: "Giriş zamanı gözlənilməz xəta baş verdi."
            )
        }

        val credential = credentialResponse.credential
        if (credential !is CustomCredential ||
            credential.type != GoogleIdTokenCredential.TYPE_GOOGLE_ID_TOKEN_CREDENTIAL
        ) {
            return GoogleIdentityResult.Error("Gözlənilməyən giriş məlumatı formatı alındı.")
        }

        val googleCredential = runCatching {
            GoogleIdTokenCredential.createFrom(credential.data)
        }.getOrElse {
            return GoogleIdentityResult.Error("Google ID məlumatı oxunmadı.")
        }

        val verifiedClaims = withContext(Dispatchers.IO) {
            GoogleIdTokenVerifier.verifyWithGoogleTokenInfo(
                httpClient = httpClient,
                idToken = googleCredential.idToken,
                expectedClientId = clientId,
                expectedNonce = nonce
            )
        }.getOrElse { err ->
            return GoogleIdentityResult.Error(
                err.message?.takeIf { it.isNotBlank() }
                    ?: "Google hesab doğrulaması uğursuz oldu."
            )
        }

        val resolvedEmail = verifiedClaims.email ?: googleCredential.id
        val fallbackName = resolvedEmail.substringBefore("@").ifBlank { "Google İstifadəçisi" }
        val resolvedName = verifiedClaims.name
            ?: googleCredential.displayName?.takeIf { it.isNotBlank() }
            ?: fallbackName
        val resolvedGivenName = verifiedClaims.givenName
            ?: googleCredential.givenName?.takeIf { it.isNotBlank() }
            ?: resolvedName.substringBefore(" ")
        val resolvedPhoto = verifiedClaims.pictureUrl
            ?: googleCredential.profilePictureUri?.toString()?.takeIf { it.isNotBlank() }

        val profile = AuthUserProfile(
            userId = verifiedClaims.subject,
            email = resolvedEmail,
            displayName = resolvedName,
            givenName = resolvedGivenName,
            channelHandle = null,
            photoUrl = resolvedPhoto,
            authMethod = AuthUserProfile.AUTH_METHOD_GOOGLE_IDENTITY,
            signedInAtMs = System.currentTimeMillis()
        )
        persistVerifiedGoogleProfile(profile)
        return GoogleIdentityResult.Success(profile)
    }

    private suspend fun requestViaSignInButtonSheet(
        credentialManager: CredentialManager,
        uiContext: Context,
        clientId: String,
        nonce: String
    ) = credentialManager.getCredential(
        request = GetCredentialRequest.Builder()
            .addCredentialOption(
                GetSignInWithGoogleOption.Builder(clientId)
                    .setNonce(nonce)
                    .build()
            )
            .build(),
        context = uiContext
    )

    fun clearWebAuthCookies() {
        runCatching {
            val cookieManager = CookieManager.getInstance()
            cookieManager.removeAllCookies(null)
            cookieManager.removeSessionCookies(null)
            cookieManager.flush()
        }
    }

    suspend fun signOut(uiContext: Context? = null) {
        withContext(Dispatchers.IO) {
            appContext.authDataStore.edit { prefs ->
                prefs[KEY_AUTH_MODE] = AuthMode.SIGNED_OUT.storageValue
                prefs.remove(KEY_ENCRYPTED_PROFILE)
            }
        }
        clearWebAuthCookies()
        val targetContext = uiContext ?: appContext
        scope.launch {
            runCatching {
                withTimeoutOrNull(1_500L) {
                    CredentialManager.create(targetContext)
                        .clearCredentialState(ClearCredentialStateRequest())
                }
            }
        }
    }
}

tailrec fun Context.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}
