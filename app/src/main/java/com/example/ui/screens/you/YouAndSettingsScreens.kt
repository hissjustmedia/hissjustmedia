package com.example.ui.screens.you

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.CheckCircle
import com.example.ui.icons.filled.CleaningServices
import com.example.ui.icons.filled.DarkMode
import com.example.ui.icons.filled.DeleteOutline
import com.example.ui.icons.filled.HighQuality
import com.example.ui.icons.filled.History
import androidx.compose.material.icons.filled.Info
import com.example.ui.icons.filled.Language
import androidx.compose.material.icons.filled.Notifications
import com.example.ui.icons.filled.PlayCircleOutline
import com.example.ui.icons.filled.Public
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Snackbar
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.data.model.SupportedCountries
import com.example.data.model.VideoQualityPreference
import com.example.ui.components.LiquidGlassBackdrop
import com.example.ui.components.LiquidGlassCard
import com.example.ui.components.LiquidGlassIconButton
import com.example.ui.theme.AppThemeMode
import com.example.ui.theme.LocalAppStrings
import com.example.ui.theme.LocalLiquidGlassColors

private enum class SettingsSubScreen {
    MAIN, LANGUAGE, COUNTRY, THEME, QUALITY
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(
    onBack: () -> Unit,
    viewModel: SettingsViewModel = viewModel()
) {
    val settings by viewModel.settings.collectAsStateWithLifecycle()
    val cacheSize by viewModel.cacheSizeText.collectAsStateWithLifecycle()
    val quotaStatus by viewModel.quotaStatus.collectAsStateWithLifecycle()
    val statusMsg by viewModel.statusMessage.collectAsStateWithLifecycle()
    val glass = LocalLiquidGlassColors.current
    val strings = LocalAppStrings.current

    var subScreen by remember { mutableStateOf(SettingsSubScreen.MAIN) }
    var showAboutDialog by remember { mutableStateOf(false) }

    BackHandler {
        if (subScreen != SettingsSubScreen.MAIN) {
            subScreen = SettingsSubScreen.MAIN
        } else {
            onBack()
        }
    }

    LiquidGlassBackdrop(modifier = Modifier.fillMaxSize()) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding()
        ) {
            when (subScreen) {
                SettingsSubScreen.MAIN -> {
                    Column(modifier = Modifier.fillMaxSize()) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            LiquidGlassIconButton(
                                onClick = onBack,
                                modifier = Modifier.testTag("settings_back_button")
                            ) {
                                Icon(
                                    imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                                    contentDescription = strings.back,
                                    tint = glass.textPrimary
                                )
                            }
                            Spacer(modifier = Modifier.width(12.dp))
                            Text(
                                text = strings.settings,
                                style = MaterialTheme.typography.headlineSmall,
                                color = glass.textPrimary,
                                fontWeight = FontWeight.Bold
                            )
                        }

                        LazyColumn(
                            modifier = Modifier.fillMaxSize(),
                            contentPadding = PaddingValues(16.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            item {
                                SettingsActionRow(
                                    icon = Icons.Filled.Language,
                                    title = strings.language,
                                    subtitle = when (settings.languageCode) {
                                        "az" -> "Azərbaycan dili"
                                        "tr" -> "Türkçe"
                                        "en" -> "English"
                                        "ru" -> "Русский"
                                        "de" -> "Deutsch"
                                        "fr" -> "Français"
                                        "es" -> "Español"
                                        "uk" -> "Українська"
                                        else -> settings.languageCode
                                    },
                                    onClick = { subScreen = SettingsSubScreen.LANGUAGE },
                                    tag = "settings_language"
                                )
                            }
                            item {
                                val c = SupportedCountries.byCode(settings.countryCode)
                                SettingsActionRow(
                                    icon = Icons.Filled.Public,
                                    title = strings.country,
                                    subtitle = if (settings.autoCountryEnabled) {
                                        "${strings.autoLabel} (${c.flagEmoji} ${c.nameAz})"
                                    } else {
                                        "${c.flagEmoji} ${c.nameAz}"
                                    },
                                    onClick = { subScreen = SettingsSubScreen.COUNTRY },
                                    tag = "settings_country"
                                )
                            }
                            item {
                                SettingsActionRow(
                                    icon = Icons.Filled.DarkMode,
                                    title = strings.appearanceMode,
                                    subtitle = strings.themeLabel(settings.themeMode),
                                    onClick = { subScreen = SettingsSubScreen.THEME },
                                    tag = "settings_theme"
                                )
                            }
                            item {
                                SettingsActionRow(
                                    icon = Icons.Filled.HighQuality,
                                    title = strings.autoVideoQuality,
                                    subtitle = strings.qualityLabel(settings.qualityPreference),
                                    onClick = { subScreen = SettingsSubScreen.QUALITY },
                                    tag = "settings_quality"
                                )
                            }
                            item {
                                SettingsToggleRow(
                                    icon = Icons.Filled.PlayCircleOutline,
                                    title = strings.shortsAutoPlayTitle,
                                    subtitle = strings.shortsAutoPlaySubtitle,
                                    checked = settings.shortsAutoPlay,
                                    onCheckedChange = { viewModel.setShortsAutoPlay(it) },
                                    tag = "settings_shorts_autoplay"
                                )
                            }
                            item {
                                SettingsToggleRow(
                                    icon = Icons.Filled.History,
                                    title = strings.watchHistoryTitle,
                                    subtitle = strings.watchHistorySubtitle,
                                    checked = settings.watchHistoryEnabled,
                                    onCheckedChange = { viewModel.setWatchHistoryEnabled(it) },
                                    tag = "settings_watch_history"
                                )
                            }
                            item {
                                SettingsActionRow(
                                    icon = Icons.Filled.DeleteOutline,
                                    title = strings.clearWatchHistoryTitle,
                                    subtitle = strings.clearWatchHistorySubtitle,
                                    onClick = { viewModel.clearWatchHistory() },
                                    tag = "settings_clear_history"
                                )
                            }
                            item {
                                SettingsActionRow(
                                    icon = Icons.Filled.CleaningServices,
                                    title = strings.clearCacheTitle,
                                    subtitle = "${strings.cacheCurrentSizePrefix} $cacheSize",
                                    onClick = { viewModel.clearAllCaches() },
                                    tag = "settings_clear_cache"
                                )
                            }
                            item {
                                SettingsToggleRow(
                                    icon = Icons.Filled.Notifications,
                                    title = strings.notificationsTitle,
                                    subtitle = strings.notificationsSubtitle,
                                    checked = settings.notificationsEnabled,
                                    onCheckedChange = { viewModel.setNotificationsEnabled(it) },
                                    tag = "settings_notifications"
                                )
                            }
                            item {
                                val apiSummary = if (quotaStatus.apiKeyConfigured) {
                                    "Quota: ${quotaStatus.usedUnitsToday} / ${quotaStatus.dailyLimitUnits}"
                                } else {
                                    "Daxili YouTube rejimi aktivdir"
                                }
                                SettingsActionRow(
                                    icon = Icons.Filled.Info,
                                    title = "YouTube Data API v3 & ${strings.about}",
                                    subtitle = apiSummary,
                                    onClick = { showAboutDialog = true },
                                    tag = "settings_about"
                                )
                            }
                        }
                    }
                }
                SettingsSubScreen.LANGUAGE -> {
                    SubScreenContainer(
                        title = strings.contentLanguage,
                        onBack = { subScreen = SettingsSubScreen.MAIN }
                    ) {
                        val options = listOf(
                            "az" to "Azərbaycan dili",
                            "tr" to "Türkçe",
                            "en" to "English",
                            "ru" to "Русский",
                            "de" to "Deutsch",
                            "fr" to "Français",
                            "es" to "Español",
                            "uk" to "Українська"
                        )
                        items(options, key = { it.first }) { (value, label) ->
                            val isSel = value == settings.languageCode
                            LiquidGlassCard(
                                onClick = {
                                    viewModel.setLanguage(value)
                                    subScreen = SettingsSubScreen.MAIN
                                },
                                elevated = isSel,
                                shape = RoundedCornerShape(16.dp),
                                contentPadding = PaddingValues(14.dp)
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(label, style = MaterialTheme.typography.titleMedium, color = glass.textPrimary)
                                    if (isSel) {
                                        Icon(
                                            imageVector = Icons.Filled.CheckCircle,
                                            contentDescription = null,
                                            tint = MaterialTheme.colorScheme.primary
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
                SettingsSubScreen.COUNTRY -> {
                    SubScreenContainer(
                        title = strings.country,
                        onBack = { subScreen = SettingsSubScreen.MAIN }
                    ) {
                        item {
                            val detected = SupportedCountries.detectDefaultCountry()
                            LiquidGlassCard(
                                onClick = {
                                    viewModel.setCountry(detected.code, autoEnabled = true)
                                    subScreen = SettingsSubScreen.MAIN
                                },
                                elevated = settings.autoCountryEnabled,
                                shape = RoundedCornerShape(16.dp),
                                contentPadding = PaddingValues(14.dp)
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text("${strings.autoLabel} (${detected.nameAz})", color = glass.textPrimary)
                                    if (settings.autoCountryEnabled) {
                                        Icon(Icons.Filled.CheckCircle, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                                    }
                                }
                            }
                        }
                        items(SupportedCountries.list, key = { it.code }) { c ->
                            val isSel = !settings.autoCountryEnabled && c.code == settings.countryCode
                            LiquidGlassCard(
                                onClick = {
                                    viewModel.setCountry(c.code, autoEnabled = false)
                                    subScreen = SettingsSubScreen.MAIN
                                },
                                elevated = isSel,
                                shape = RoundedCornerShape(16.dp),
                                contentPadding = PaddingValues(14.dp)
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text("${c.flagEmoji} ${c.nameAz}", color = glass.textPrimary)
                                    if (isSel) {
                                        Icon(Icons.Filled.CheckCircle, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                                    }
                                }
                            }
                        }
                    }
                }
                SettingsSubScreen.THEME -> {
                    SubScreenContainer(
                        title = strings.appearanceMode,
                        onBack = { subScreen = SettingsSubScreen.MAIN }
                    ) {
                        val options = listOf(
                            AppThemeMode.SYSTEM to strings.themeSystem,
                            AppThemeMode.LIGHT to strings.themeLight,
                            AppThemeMode.DARK to strings.themeDark
                        )
                        items(options, key = { it.first.name }) { (value, label) ->
                            val isSel = value == settings.themeMode
                            LiquidGlassCard(
                                onClick = {
                                    viewModel.setThemeMode(value)
                                    subScreen = SettingsSubScreen.MAIN
                                },
                                elevated = isSel,
                                shape = RoundedCornerShape(16.dp),
                                contentPadding = PaddingValues(14.dp)
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(label, style = MaterialTheme.typography.titleMedium, color = glass.textPrimary)
                                    if (isSel) {
                                        Icon(
                                            imageVector = Icons.Filled.CheckCircle,
                                            contentDescription = null,
                                            tint = MaterialTheme.colorScheme.primary
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
                SettingsSubScreen.QUALITY -> {
                    SubScreenContainer(
                        title = strings.autoVideoQuality,
                        onBack = { subScreen = SettingsSubScreen.MAIN }
                    ) {
                        val options = VideoQualityPreference.entries.map { it to strings.qualityLabel(it) }
                        items(options, key = { it.first.name }) { (value, label) ->
                            val isSel = value == settings.qualityPreference
                            LiquidGlassCard(
                                onClick = {
                                    viewModel.setQualityPreference(value)
                                    subScreen = SettingsSubScreen.MAIN
                                },
                                elevated = isSel,
                                shape = RoundedCornerShape(16.dp),
                                contentPadding = PaddingValues(14.dp)
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(label, style = MaterialTheme.typography.titleMedium, color = glass.textPrimary)
                                    if (isSel) {
                                        Icon(
                                            imageVector = Icons.Filled.CheckCircle,
                                            contentDescription = null,
                                            tint = MaterialTheme.colorScheme.primary
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }

            statusMsg?.let { msg ->
                Snackbar(
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .padding(16.dp),
                    action = {
                        TextButton(onClick = { viewModel.dismissMessage() }) {
                            Text(strings.close)
                        }
                    }
                ) {
                    Text(msg)
                }
            }
        }
    }

    if (showAboutDialog) {
        AboutDialog(onDismiss = { showAboutDialog = false })
    }
}

@Composable
private fun SubScreenContainer(
    title: String,
    onBack: () -> Unit,
    content: androidx.compose.foundation.lazy.LazyListScope.() -> Unit
) {
    val glass = LocalLiquidGlassColors.current
    val strings = LocalAppStrings.current

    Column(modifier = Modifier.fillMaxSize()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            LiquidGlassIconButton(
                onClick = onBack,
                modifier = Modifier.testTag("subscreen_back_button")
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                    contentDescription = strings.back,
                    tint = glass.textPrimary
                )
            }
            Spacer(modifier = Modifier.width(12.dp))
            Text(
                text = title,
                style = MaterialTheme.typography.headlineSmall,
                color = glass.textPrimary,
                fontWeight = FontWeight.Bold
            )
        }

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
            content = content
        )
    }
}

@Composable
private fun SettingsActionRow(
    icon: ImageVector,
    title: String,
    subtitle: String,
    onClick: () -> Unit,
    tag: String
) {
    val glass = LocalLiquidGlassColors.current
    LiquidGlassCard(
        onClick = onClick,
        shape = RoundedCornerShape(20.dp),
        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 14.dp),
        modifier = Modifier.testTag(tag)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(icon, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
            Spacer(modifier = Modifier.width(14.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(title, style = MaterialTheme.typography.titleMedium, color = glass.textPrimary)
                Text(subtitle, style = MaterialTheme.typography.bodySmall, color = glass.textSecondary)
            }
            Icon(
                imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                contentDescription = null,
                tint = glass.textSecondary
            )
        }
    }
}

@Composable
private fun SettingsToggleRow(
    icon: ImageVector,
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    tag: String
) {
    val glass = LocalLiquidGlassColors.current
    LiquidGlassCard(
        shape = RoundedCornerShape(20.dp),
        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 10.dp),
        modifier = Modifier.testTag(tag)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(icon, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
            Spacer(modifier = Modifier.width(14.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(title, style = MaterialTheme.typography.titleMedium, color = glass.textPrimary)
                Text(subtitle, style = MaterialTheme.typography.bodySmall, color = glass.textSecondary)
            }
            Switch(checked = checked, onCheckedChange = onCheckedChange)
        }
    }
}


@Composable
internal fun AboutDialog(onDismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("YouTube Go haqqında") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Versiya: 1.0")
                Text("Paket adı: com.google.android.apps.youtube.mango")
                Text(
                    "İkili Arxitektura: YouTube Data API v3 (kataloq, axtarış, playlistlər, statistika, trendlər) + YouTube InnerTube & Media3 ExoPlayer (birbaşa video oynatma)."
                )
                Text(
                    "Lisenziya bildirişi: NewPipe Extractor GNU General Public License v3.0 və ya daha yeni (GPL-3.0-or-later) lisenziyası ilə yayılır. Mənbə kodu: https://github.com/TeamNewPipe/NewPipeExtractor",
                    style = MaterialTheme.typography.bodySmall
                )
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text("Bağla")
            }
        }
    )
}

