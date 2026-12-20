package com.example.data.remote

import android.content.Context
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.core.stringSetPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import java.io.File
import java.io.IOException

private val Context.remoteConfigDataStore by preferencesDataStore(name = "youtube_go_remote_config")

data class RemoteConfigMetadata(
    val serverUrl: String = RemoteConfigDefaults.DEFAULT_SERVER_URL,
    val pinnedSha256: String = "",
    val etag: String? = null,
    val lastAttemptEpochMs: Long = 0L,
    val lastSuccessEpochMs: Long = 0L,
    val lastSyncStatus: RemoteSyncStatus = RemoteSyncStatus.IDLE,
    val lastErrorSummary: String? = null,
    val dismissedBannerIds: Set<String> = emptySet()
)

data class CachedConfigFiles(
    val currentJson: String?,
    val hasPreviousJson: Boolean
)

class RemoteConfigStore(private val context: Context) {

    private object Keys {
        val SERVER_URL = stringPreferencesKey("remote_server_url")
        val PINNED_SHA256 = stringPreferencesKey("remote_pinned_sha256")
        val ETAG = stringPreferencesKey("remote_etag")
        val LAST_ATTEMPT_MS = longPreferencesKey("remote_last_attempt_ms")
        val LAST_SUCCESS_MS = longPreferencesKey("remote_last_success_ms")
        val LAST_STATUS = stringPreferencesKey("remote_last_status")
        val LAST_ERROR = stringPreferencesKey("remote_last_error")
        val DISMISSED_BANNERS = stringSetPreferencesKey("remote_dismissed_banners")
    }

    private val storageDir: File by lazy {
        File(context.filesDir, "remote_config").apply { mkdirs() }
    }
    private val currentFile: File get() = File(storageDir, "current_config.json")
    private val previousFile: File get() = File(storageDir, "previous_config.json")

    suspend fun readMetadata(): RemoteConfigMetadata {
        val prefs = context.remoteConfigDataStore.data.first()
        return RemoteConfigMetadata(
            serverUrl = prefs[Keys.SERVER_URL] ?: RemoteConfigDefaults.DEFAULT_SERVER_URL,
            pinnedSha256 = prefs[Keys.PINNED_SHA256].orEmpty(),
            etag = prefs[Keys.ETAG]?.takeIf { it.isNotBlank() },
            lastAttemptEpochMs = prefs[Keys.LAST_ATTEMPT_MS] ?: 0L,
            lastSuccessEpochMs = prefs[Keys.LAST_SUCCESS_MS] ?: 0L,
            lastSyncStatus = RemoteSyncStatus.entries.firstOrNull {
                it.name == prefs[Keys.LAST_STATUS]
            } ?: RemoteSyncStatus.IDLE,
            lastErrorSummary = prefs[Keys.LAST_ERROR]?.takeIf { it.isNotBlank() },
            dismissedBannerIds = prefs[Keys.DISMISSED_BANNERS].orEmpty()
        )
    }

    suspend fun readCachedConfigs(): CachedConfigFiles = withContext(Dispatchers.IO) {
        val current = runCatching {
            if (currentFile.exists() && currentFile.length() in 1L..(512L * 1024L)) {
                currentFile.readText(Charsets.UTF_8)
            } else null
        }.getOrNull()
        val hasPrev = previousFile.exists() && previousFile.length() > 0L
        CachedConfigFiles(currentJson = current, hasPreviousJson = hasPrev)
    }

    suspend fun saveValidatedConfigAtomically(
        rawJson: String,
        etag: String?,
        attemptMs: Long,
        successMs: Long
    ) {
        withContext(Dispatchers.IO) {
            storageDir.mkdirs()
            val tempFile = File(storageDir, "current_config.json.tmp")
            tempFile.writeText(rawJson, Charsets.UTF_8)
            if (currentFile.exists() && currentFile.length() > 0L) {
                val existing = runCatching { currentFile.readText(Charsets.UTF_8) }.getOrNull()
                if (!existing.isNullOrBlank() && existing != rawJson) {
                    val prevTemp = File(storageDir, "previous_config.json.tmp")
                    prevTemp.writeText(existing, Charsets.UTF_8)
                    replaceFile(prevTemp, previousFile)
                }
            }
            replaceFile(tempFile, currentFile)
        }
        context.remoteConfigDataStore.edit { prefs ->
            if (!etag.isNullOrBlank()) prefs[Keys.ETAG] = etag else prefs.remove(Keys.ETAG)
            prefs[Keys.LAST_ATTEMPT_MS] = attemptMs
            prefs[Keys.LAST_SUCCESS_MS] = successMs
            prefs[Keys.LAST_STATUS] = RemoteSyncStatus.UPDATED.name
            prefs.remove(Keys.LAST_ERROR)
        }
    }

    suspend fun rollbackToPreviousJson(appVersionCode: Int): Pair<String, RemoteValidationResult.Valid>? {
        val prevJson = withContext(Dispatchers.IO) {
            if (!previousFile.exists() || previousFile.length() == 0L) return@withContext null
            runCatching { previousFile.readText(Charsets.UTF_8) }.getOrNull()
        } ?: return null

        val validation = RemoteConfigValidator.parseAndValidate(
            rawJson = prevJson,
            appVersionCode = appVersionCode
        )
        if (validation !is RemoteValidationResult.Valid) return null

        withContext(Dispatchers.IO) {
            val tempFile = File(storageDir, "current_config.json.tmp")
            tempFile.writeText(prevJson, Charsets.UTF_8)
            replaceFile(tempFile, currentFile)
            previousFile.delete()
        }
        context.remoteConfigDataStore.edit { prefs ->
            prefs.remove(Keys.ETAG)
            prefs[Keys.LAST_STATUS] = RemoteSyncStatus.IDLE.name
            prefs.remove(Keys.LAST_ERROR)
        }
        return prevJson to validation
    }

    suspend fun clearCachedConfigs() {
        withContext(Dispatchers.IO) {
            runCatching { currentFile.delete() }
            runCatching { previousFile.delete() }
        }
        context.remoteConfigDataStore.edit { prefs ->
            prefs.remove(Keys.ETAG)
            prefs[Keys.LAST_STATUS] = RemoteSyncStatus.IDLE.name
            prefs.remove(Keys.LAST_ERROR)
            prefs.remove(Keys.DISMISSED_BANNERS)
        }
    }

    suspend fun updateSyncMetadata(
        status: RemoteSyncStatus,
        attemptMs: Long,
        successMs: Long? = null,
        errorSummary: String? = null
    ) {
        context.remoteConfigDataStore.edit { prefs ->
            prefs[Keys.LAST_ATTEMPT_MS] = attemptMs
            if (successMs != null) prefs[Keys.LAST_SUCCESS_MS] = successMs
            prefs[Keys.LAST_STATUS] = status.name
            if (errorSummary.isNullOrBlank()) prefs.remove(Keys.LAST_ERROR)
            else prefs[Keys.LAST_ERROR] = errorSummary.take(300)
        }
    }

    suspend fun setServerConfig(serverUrl: String, pinnedSha256: String) {
        context.remoteConfigDataStore.edit { prefs ->
            prefs[Keys.SERVER_URL] = serverUrl.trim()
            prefs[Keys.PINNED_SHA256] = RemoteConfigValidator.normalizeSha256Pin(pinnedSha256)
            prefs.remove(Keys.ETAG)
        }
    }

    suspend fun dismissBanner(bannerId: String) {
        if (bannerId.isBlank()) return
        context.remoteConfigDataStore.edit { prefs ->
            val current = prefs[Keys.DISMISSED_BANNERS].orEmpty().toMutableSet()
            current.add(bannerId)
            prefs[Keys.DISMISSED_BANNERS] = current
        }
    }

    private fun replaceFile(source: File, target: File) {
        if (target.exists() && !target.delete()) {
            throw IOException("Hədəf faylı yenilənə bilmədi: ${target.name}")
        }
        if (!source.renameTo(target)) {
            source.copyTo(target, overwrite = true)
            source.delete()
        }
    }
}
