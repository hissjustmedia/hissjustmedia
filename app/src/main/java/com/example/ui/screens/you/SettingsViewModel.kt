package com.example.ui.screens.you

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import coil.Coil
import com.example.YouTubeGoApp
import com.example.data.api.QuotaStatus
import com.example.data.local.UserSettings
import com.example.data.model.VideoQualityPreference
import com.example.ui.theme.AppThemeMode
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.util.Locale

class SettingsViewModel(application: Application) : AndroidViewModel(application) {
    private val app = application as YouTubeGoApp
    private val settingsRepo = app.settingsRepository
    private val db = app.database

    val settings: StateFlow<UserSettings> = settingsRepo.settingsFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), UserSettings())

    private val _cacheSizeText = MutableStateFlow("0 MB")
    val cacheSizeText: StateFlow<String> = _cacheSizeText.asStateFlow()

    private val _quotaStatus = MutableStateFlow(app.dataApiRepository.getQuotaStatus())
    val quotaStatus: StateFlow<QuotaStatus> = _quotaStatus.asStateFlow()

    private val _statusMessage = MutableStateFlow<String?>(null)
    val statusMessage: StateFlow<String?> = _statusMessage.asStateFlow()

    init {
        refreshCacheSize()
        refreshQuotaStatus()
    }

    fun refreshQuotaStatus() {
        _quotaStatus.value = app.dataApiRepository.getQuotaStatus()
    }

    fun refreshCacheSize() {
        viewModelScope.launch {
            val bytes = withContext(Dispatchers.IO) {
                val httpBytes = app.downloader.cacheSizeBytes()
                val imageCacheDir = File(app.cacheDir, "image_cache")
                val imgBytes = folderSize(imageCacheDir)
                val mediaBytes = com.example.player.MediaCacheProvider.getCacheSizeBytes(app)
                httpBytes + imgBytes + mediaBytes
            }
            val mb = bytes / (1024.0 * 1024.0)
            _cacheSizeText.value = String.format(Locale.US, "%.1f MB", mb)
        }
    }

    fun setThemeMode(mode: AppThemeMode) {
        viewModelScope.launch { settingsRepo.setThemeMode(mode) }
    }

    fun setLanguage(code: String) {
        viewModelScope.launch {
            settingsRepo.setLanguageCode(code)
            app.updateRegionalLocalization(code, settings.value.countryCode)
            app.newPipeRepository.clearMemoryCaches()
        }
    }

    fun setCountry(code: String, autoEnabled: Boolean) {
        viewModelScope.launch {
            settingsRepo.setCountry(code, autoEnabled)
            val resolvedCountry = if (autoEnabled) {
                com.example.data.model.SupportedCountries.detectDeviceCountry(app).code
            } else code
            app.updateRegionalLocalization(settings.value.languageCode, resolvedCountry)
            app.newPipeRepository.clearMemoryCaches()
        }
    }

    fun setQualityPreference(pref: VideoQualityPreference) {
        viewModelScope.launch { settingsRepo.setQualityPreference(pref) }
    }

    fun setShortsAutoPlay(enabled: Boolean) {
        viewModelScope.launch { settingsRepo.setShortsAutoPlay(enabled) }
    }

    fun setWatchHistoryEnabled(enabled: Boolean) {
        viewModelScope.launch { settingsRepo.setWatchHistoryEnabled(enabled) }
    }

    fun setNotificationsEnabled(enabled: Boolean) {
        viewModelScope.launch { settingsRepo.setNotificationsEnabled(enabled) }
    }

    fun clearWatchHistory() {
        viewModelScope.launch {
            db.watchHistoryDao().clearAll(app.authRepository.currentAccountId())
            _statusMessage.value = "Baxış tarixçəsi təmizləndi."
        }
    }

    @Suppress("DEPRECATION")
    fun clearAllCaches() {
        viewModelScope.launch {
            withContext(Dispatchers.IO) {
                app.downloader.clearHttpCache()
                app.newPipeRepository.clearMemoryCaches()
                app.dataApiRepository.clearCaches()
                com.example.player.MediaCacheProvider.clearCache(app)
                runCatching {
                    val loader = Coil.imageLoader(app)
                    loader.memoryCache?.clear()
                    loader.diskCache?.clear()
                }
            }
            refreshCacheSize()
            refreshQuotaStatus()
            _statusMessage.value = "Bütün keş təmizləndi."
        }
    }

    fun dismissMessage() {
        _statusMessage.value = null
    }

    private fun folderSize(dir: File): Long {
        if (!dir.exists()) return 0L
        var total = 0L
        dir.listFiles()?.forEach { file ->
            total += if (file.isDirectory) folderSize(file) else file.length()
        }
        return total
    }
}
