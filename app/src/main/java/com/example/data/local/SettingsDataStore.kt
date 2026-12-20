package com.example.data.local

import android.content.Context
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.data.model.SupportedCountries
import com.example.data.model.VideoQualityPreference
import com.example.ui.theme.AppThemeMode
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.settingsDataStore by preferencesDataStore(name = "youtube_go_settings")

data class UserSettings(
    val themeMode: AppThemeMode = AppThemeMode.SYSTEM,
    val languageCode: String = "az",
    val countryCode: String = SupportedCountries.detectDefaultCountry().code,
    val autoCountryEnabled: Boolean = true,
    val qualityPreference: VideoQualityPreference = VideoQualityPreference.AUTO,
    val shortsAutoPlay: Boolean = true,
    val watchHistoryEnabled: Boolean = true,
    val notificationsEnabled: Boolean = true,
    val autoPlayNext: Boolean = true
)

class SettingsRepository(private val context: Context) {

    private object Keys {
        val THEME_MODE = stringPreferencesKey("theme_mode")
        val LANGUAGE_CODE = stringPreferencesKey("language_code")
        val COUNTRY_CODE = stringPreferencesKey("country_code")
        val AUTO_COUNTRY = booleanPreferencesKey("auto_country")
        val QUALITY_PREF = stringPreferencesKey("quality_pref")
        val SHORTS_AUTO_PLAY = booleanPreferencesKey("shorts_auto_play")
        val WATCH_HISTORY_ENABLED = booleanPreferencesKey("watch_history_enabled")
        val NOTIFICATIONS_ENABLED = booleanPreferencesKey("notifications_enabled")
        val AUTO_PLAY_NEXT = booleanPreferencesKey("auto_play_next")
    }

    val settingsFlow: Flow<UserSettings> = context.settingsDataStore.data.map { prefs ->
        val autoCountry = prefs[Keys.AUTO_COUNTRY] ?: true
        val detectedCountry = SupportedCountries.detectDeviceCountry(context).code
        val storedCountry = prefs[Keys.COUNTRY_CODE] ?: detectedCountry

        UserSettings(
            themeMode = AppThemeMode.entries.firstOrNull {
                it.name == prefs[Keys.THEME_MODE]
            } ?: AppThemeMode.SYSTEM,
            languageCode = prefs[Keys.LANGUAGE_CODE] ?: "az",
            countryCode = if (autoCountry) detectedCountry else storedCountry,
            autoCountryEnabled = autoCountry,
            qualityPreference = VideoQualityPreference.entries.firstOrNull {
                it.name == prefs[Keys.QUALITY_PREF]
            } ?: VideoQualityPreference.AUTO,
            shortsAutoPlay = prefs[Keys.SHORTS_AUTO_PLAY] ?: true,
            watchHistoryEnabled = prefs[Keys.WATCH_HISTORY_ENABLED] ?: true,
            notificationsEnabled = prefs[Keys.NOTIFICATIONS_ENABLED] ?: true,
            autoPlayNext = prefs[Keys.AUTO_PLAY_NEXT] ?: true
        )
    }

    suspend fun setThemeMode(mode: AppThemeMode) {
        context.settingsDataStore.edit { it[Keys.THEME_MODE] = mode.name }
    }

    suspend fun setLanguageCode(code: String) {
        context.settingsDataStore.edit { it[Keys.LANGUAGE_CODE] = code }
    }

    suspend fun setCountry(code: String, autoEnabled: Boolean = false) {
        val resolvedCode = if (autoEnabled) {
            SupportedCountries.detectDeviceCountry(context).code
        } else {
            code.uppercase().ifBlank { SupportedCountries.detectDeviceCountry(context).code }
        }
        context.settingsDataStore.edit {
            it[Keys.AUTO_COUNTRY] = autoEnabled
            it[Keys.COUNTRY_CODE] = resolvedCode
        }
    }

    suspend fun setQualityPreference(pref: VideoQualityPreference) {
        context.settingsDataStore.edit { it[Keys.QUALITY_PREF] = pref.name }
    }

    suspend fun setShortsAutoPlay(enabled: Boolean) {
        context.settingsDataStore.edit { it[Keys.SHORTS_AUTO_PLAY] = enabled }
    }

    suspend fun setWatchHistoryEnabled(enabled: Boolean) {
        context.settingsDataStore.edit { it[Keys.WATCH_HISTORY_ENABLED] = enabled }
    }

    suspend fun setNotificationsEnabled(enabled: Boolean) {
        context.settingsDataStore.edit { it[Keys.NOTIFICATIONS_ENABLED] = enabled }
    }

    suspend fun setAutoPlayNext(enabled: Boolean) {
        context.settingsDataStore.edit { it[Keys.AUTO_PLAY_NEXT] = enabled }
    }
}
