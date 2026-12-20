package com.example.data.remote

import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.util.Log
import com.example.BuildConfig
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import okhttp3.OkHttpClient

enum class RefreshTrigger {
    APP_LAUNCH,
    FOREGROUND_RESUME,
    MANUAL
}

class RemoteConfigManager(
    private val context: Context,
    baseHttpClient: OkHttpClient,
    private val appVersionCode: Int = BuildConfig.VERSION_CODE,
    private val appVersionName: String = BuildConfig.VERSION_NAME
) {
    private val store = RemoteConfigStore(context.applicationContext)
    private val apiClient = RemoteConfigApiClient(baseHttpClient)
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val refreshMutex = Mutex()

    private val _snapshot = MutableStateFlow(RemoteConfigSnapshot())
    val snapshot: StateFlow<RemoteConfigSnapshot> = _snapshot.asStateFlow()

    @Volatile
    private var initializedFromDisk = false

    @Volatile
    private var lastLaunchCheckMs = 0L

    private var activeRefreshJob: Job? = null

    fun initializeAndSyncOnLaunch() {
        scope.launch {
            ensureDiskCacheLoaded()
            refreshInternal(trigger = RefreshTrigger.APP_LAUNCH, force = false)
        }
    }

    fun onAppForegrounded() {
        scope.launch {
            ensureDiskCacheLoaded()
            val now = System.currentTimeMillis()
            // Avoid redundant network hits during rapid rotation, but check on every real app open/resume
            if (now - lastLaunchCheckMs >= LAUNCH_DEBOUNCE_MS) {
                refreshInternal(trigger = RefreshTrigger.FOREGROUND_RESUME, force = false)
            }
        }
    }

    fun refreshNow(force: Boolean = true) {
        activeRefreshJob?.cancel()
        activeRefreshJob = scope.launch {
            ensureDiskCacheLoaded()
            refreshInternal(trigger = RefreshTrigger.MANUAL, force = force)
        }
    }

    fun updateServerSettings(serverUrl: String, pinnedSha256: String, checkImmediately: Boolean = true) {
        scope.launch {
            ensureDiskCacheLoaded()
            val cleanedUrl = serverUrl.trim()
            val cleanedPin = RemoteConfigValidator.normalizeSha256Pin(pinnedSha256)
            store.setServerConfig(cleanedUrl, cleanedPin)
            _snapshot.update {
                it.copy(
                    serverUrl = cleanedUrl,
                    pinnedSha256 = cleanedPin,
                    etag = null,
                    lastErrorSummary = null
                )
            }
            if (checkImmediately && cleanedUrl.isNotBlank()) {
                refreshInternal(trigger = RefreshTrigger.MANUAL, force = true)
            } else if (cleanedUrl.isBlank()) {
                _snapshot.update {
                    it.copy(syncStatus = RemoteSyncStatus.NOT_CONFIGURED)
                }
            }
        }
    }

    fun rollbackToPrevious() {
        scope.launch {
            ensureDiskCacheLoaded()
            val restored = store.rollbackToPreviousJson(appVersionCode)
            if (restored != null) {
                val (_, valid) = restored
                val meta = store.readMetadata()
                _snapshot.update {
                    it.copy(
                        config = valid.resolvedPayload,
                        source = RemoteConfigSource.DISK_CACHE,
                        syncStatus = RemoteSyncStatus.IDLE,
                        etag = null,
                        lastErrorSummary = null,
                        hasPreviousRollback = false,
                        appliedVersionRuleDescription = valid.appliedRuleDescription
                    )
                }
            }
        }
    }

    fun resetToBundledDefaults() {
        scope.launch {
            store.clearCachedConfigs()
            val meta = store.readMetadata()
            _snapshot.update {
                RemoteConfigSnapshot(
                    config = RemoteConfigDefaults.defaultPayload(),
                    source = RemoteConfigSource.BUNDLED_DEFAULT,
                    syncStatus = if (meta.serverUrl.isBlank()) RemoteSyncStatus.NOT_CONFIGURED else RemoteSyncStatus.IDLE,
                    serverUrl = meta.serverUrl,
                    pinnedSha256 = meta.pinnedSha256,
                    dismissedBannerIds = emptySet()
                )
            }
        }
    }

    fun dismissBanner(bannerId: String) {
        scope.launch {
            store.dismissBanner(bannerId)
            _snapshot.update {
                it.copy(dismissedBannerIds = it.dismissedBannerIds + bannerId)
            }
        }
    }

    private suspend fun ensureDiskCacheLoaded() {
        if (initializedFromDisk) return
        refreshMutex.withLock {
            if (initializedFromDisk) return
            val meta = store.readMetadata()
            val cached = store.readCachedConfigs()

            var resolvedConfig = RemoteConfigDefaults.defaultPayload()
            var source = RemoteConfigSource.BUNDLED_DEFAULT
            var ruleDesc: String? = null

            if (!cached.currentJson.isNullOrBlank()) {
                val validation = RemoteConfigValidator.parseAndValidate(
                    rawJson = cached.currentJson,
                    appVersionCode = appVersionCode,
                    expectedSha256Pin = ""
                )
                if (validation is RemoteValidationResult.Valid) {
                    resolvedConfig = validation.resolvedPayload
                    source = RemoteConfigSource.DISK_CACHE
                    ruleDesc = validation.appliedRuleDescription
                } else {
                    Log.w(TAG, "Cached remote config rejected; reverting to bundled default")
                }
            }

            _snapshot.value = RemoteConfigSnapshot(
                config = resolvedConfig,
                source = source,
                syncStatus = if (meta.serverUrl.isBlank()) RemoteSyncStatus.NOT_CONFIGURED else meta.lastSyncStatus,
                serverUrl = meta.serverUrl,
                pinnedSha256 = meta.pinnedSha256,
                etag = meta.etag,
                lastAttemptEpochMs = meta.lastAttemptEpochMs,
                lastSuccessEpochMs = meta.lastSuccessEpochMs,
                lastErrorSummary = meta.lastErrorSummary,
                hasPreviousRollback = cached.hasPreviousJson,
                appliedVersionRuleDescription = ruleDesc,
                dismissedBannerIds = meta.dismissedBannerIds
            )
            initializedFromDisk = true
        }
    }

    private suspend fun refreshInternal(trigger: RefreshTrigger, force: Boolean) {
        refreshMutex.withLock {
            val current = _snapshot.value
            val serverUrl = current.serverUrl.trim()
            val now = System.currentTimeMillis()
            lastLaunchCheckMs = now

            if (serverUrl.isBlank()) {
                _snapshot.update {
                    it.copy(
                        syncStatus = RemoteSyncStatus.NOT_CONFIGURED,
                        lastErrorSummary = null
                    )
                }
                return
            }

            if (!RemoteConfigValidator.isValidHttpsUrl(serverUrl)) {
                val err = "Yalnız etibarlı HTTPS server URL-i icazəlidir."
                store.updateSyncMetadata(RemoteSyncStatus.REJECTED_INVALID, now, errorSummary = err)
                _snapshot.update {
                    it.copy(
                        syncStatus = RemoteSyncStatus.REJECTED_INVALID,
                        lastAttemptEpochMs = now,
                        lastErrorSummary = err
                    )
                }
                return
            }

            if (!isNetworkConnected()) {
                val offlineMsg = "İnternet bağlantısı yoxdur; son uğurlu konfiqurasiya aktivdir."
                store.updateSyncMetadata(RemoteSyncStatus.OFFLINE_FALLBACK, now, errorSummary = offlineMsg)
                _snapshot.update {
                    it.copy(
                        syncStatus = RemoteSyncStatus.OFFLINE_FALLBACK,
                        lastAttemptEpochMs = now,
                        lastErrorSummary = offlineMsg
                    )
                }
                return
            }

            _snapshot.update { it.copy(syncStatus = RemoteSyncStatus.CHECKING) }

            val timeoutSec = current.config.parameters.networkTimeoutSeconds
            val outcome = apiClient.fetchConfig(
                url = serverUrl,
                etag = if (force) null else current.etag,
                appVersionCode = appVersionCode,
                appVersionName = appVersionName,
                timeoutSeconds = timeoutSec
            )

            when (outcome) {
                is RemoteFetchOutcome.NotModified -> {
                    store.updateSyncMetadata(
                        status = RemoteSyncStatus.UP_TO_DATE,
                        attemptMs = now,
                        successMs = now,
                        errorSummary = null
                    )
                    _snapshot.update {
                        it.copy(
                            syncStatus = RemoteSyncStatus.UP_TO_DATE,
                            etag = outcome.etag ?: it.etag,
                            lastAttemptEpochMs = now,
                            lastSuccessEpochMs = now,
                            lastErrorSummary = null
                        )
                    }
                }

                is RemoteFetchOutcome.Success -> {
                    val validation = RemoteConfigValidator.parseAndValidate(
                        rawJson = outcome.rawJson,
                        appVersionCode = appVersionCode,
                        expectedSha256Pin = current.pinnedSha256,
                        headerSha256 = outcome.headerSha256
                    )
                    when (validation) {
                        is RemoteValidationResult.Valid -> {
                            store.saveValidatedConfigAtomically(
                                rawJson = outcome.rawJson,
                                etag = outcome.etag,
                                attemptMs = now,
                                successMs = now
                            )
                            val cachedAfter = store.readCachedConfigs()
                            _snapshot.update {
                                it.copy(
                                    config = validation.resolvedPayload,
                                    source = RemoteConfigSource.REMOTE_HTTPS,
                                    syncStatus = RemoteSyncStatus.UPDATED,
                                    etag = outcome.etag,
                                    lastAttemptEpochMs = now,
                                    lastSuccessEpochMs = now,
                                    lastErrorSummary = null,
                                    hasPreviousRollback = cachedAfter.hasPreviousJson,
                                    appliedVersionRuleDescription = validation.appliedRuleDescription
                                )
                            }
                        }

                        is RemoteValidationResult.Invalid -> {
                            val status = if (validation.isVersionIncompatible) {
                                RemoteSyncStatus.INCOMPATIBLE_VERSION
                            } else {
                                RemoteSyncStatus.REJECTED_INVALID
                            }
                            val summary = validation.reasons.firstOrNull() ?: "JSON doğrulama xətası"
                            Log.w(TAG, "Remote config rejected ($trigger): ${validation.reasons.joinToString("; ")}")
                            store.updateSyncMetadata(status, now, errorSummary = summary)
                            _snapshot.update {
                                it.copy(
                                    syncStatus = status,
                                    lastAttemptEpochMs = now,
                                    lastErrorSummary = summary
                                )
                            }
                        }
                    }
                }

                is RemoteFetchOutcome.HttpError -> {
                    val err = outcome.message
                    store.updateSyncMetadata(RemoteSyncStatus.SERVER_UNREACHABLE, now, errorSummary = err)
                    _snapshot.update {
                        it.copy(
                            syncStatus = RemoteSyncStatus.SERVER_UNREACHABLE,
                            lastAttemptEpochMs = now,
                            lastErrorSummary = err
                        )
                    }
                }

                is RemoteFetchOutcome.NetworkError -> {
                    val status = if (outcome.isOfflineLikely) {
                        RemoteSyncStatus.OFFLINE_FALLBACK
                    } else {
                        RemoteSyncStatus.SERVER_UNREACHABLE
                    }
                    store.updateSyncMetadata(status, now, errorSummary = outcome.message)
                    _snapshot.update {
                        it.copy(
                            syncStatus = status,
                            lastAttemptEpochMs = now,
                            lastErrorSummary = outcome.message
                        )
                    }
                }

                is RemoteFetchOutcome.SecurityRejected -> {
                    store.updateSyncMetadata(RemoteSyncStatus.REJECTED_INVALID, now, errorSummary = outcome.message)
                    _snapshot.update {
                        it.copy(
                            syncStatus = RemoteSyncStatus.REJECTED_INVALID,
                            lastAttemptEpochMs = now,
                            lastErrorSummary = outcome.message
                        )
                    }
                }
            }
        }
    }

    private fun isNetworkConnected(): Boolean {
        return runCatching {
            val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
                ?: return true
            val network = cm.activeNetwork ?: return false
            val caps = cm.getNetworkCapabilities(network) ?: return false
            caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
        }.getOrDefault(true)
    }

    private companion object {
        const val TAG = "RemoteConfigManager"
        const val LAUNCH_DEBOUNCE_MS = 5_000L
    }
}
