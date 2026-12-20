package com.example.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.example.data.remote.RemoteConfigSnapshot
import com.example.data.remote.RemoteConfigValidator
import com.example.data.remote.RemoteThemeConfig

@Immutable
data class LiquidGlassColors(
    val isDark: Boolean,
    val backgroundTop: Color,
    val backgroundBottom: Color,
    val glassSurface: Color,
    val glassSurfaceElevated: Color,
    val glassBorderTop: Color,
    val glassBorderBottom: Color,
    val ambientGlowPrimary: Color,
    val ambientGlowSecondary: Color,
    val textPrimary: Color,
    val textSecondary: Color,
    val accent: Color
)

private val DarkLiquidColors = LiquidGlassColors(
    isDark = true,
    backgroundTop = DarkBackground,
    backgroundBottom = DarkBackground,
    glassSurface = Color(0xFF1A1A1A),
    glassSurfaceElevated = Color(0xFF272727),
    glassBorderTop = Color.Transparent,
    glassBorderBottom = Color(0x1FFFFFFF),
    ambientGlowPrimary = Color.Transparent,
    ambientGlowSecondary = Color.Transparent,
    textPrimary = DarkTextPrimary,
    textSecondary = DarkTextSecondary,
    accent = CrimsonCoral
)

private val LightLiquidColors = LiquidGlassColors(
    isDark = false,
    backgroundTop = LightBackground,
    backgroundBottom = LightBackground,
    glassSurface = Color(0xFFF6F6F6),
    glassSurfaceElevated = Color(0xFFEEEEEE),
    glassBorderTop = Color.Transparent,
    glassBorderBottom = Color(0x1A000000),
    ambientGlowPrimary = Color.Transparent,
    ambientGlowSecondary = Color.Transparent,
    textPrimary = LightTextPrimary,
    textSecondary = LightTextSecondary,
    accent = CrimsonCoral
)

val LocalLiquidGlassColors = staticCompositionLocalOf { DarkLiquidColors }
val LocalRemoteConfigSnapshot = staticCompositionLocalOf { RemoteConfigSnapshot() }

private val DarkColorScheme = darkColorScheme(
    primary = CrimsonCoral,
    onPrimary = Color.White,
    primaryContainer = Color(0xFF3F121A),
    onPrimaryContainer = Color(0xFFFFDADE),
    secondary = ElectricCyan,
    onSecondary = Color(0xFF00202E),
    secondaryContainer = Color(0xFF1A2F42),
    onSecondaryContainer = Color(0xFFD0E8FF),
    tertiary = AquaMint,
    background = DarkBackground,
    onBackground = DarkTextPrimary,
    surface = DarkSurface,
    onSurface = DarkTextPrimary,
    surfaceVariant = DarkSurfaceVariant,
    onSurfaceVariant = DarkTextSecondary,
    outline = Color(0x28FFFFFF),
    outlineVariant = Color(0x1AFFFFFF),
    error = LiveRed,
    onError = Color.White
)

private val LightColorScheme = lightColorScheme(
    primary = CrimsonCoral,
    onPrimary = Color.White,
    primaryContainer = Color(0xFFFFE5E9),
    onPrimaryContainer = Color(0xFF680015),
    secondary = Color(0xFF065FD4),
    onSecondary = Color.White,
    secondaryContainer = Color(0xFFDEF1FF),
    onSecondaryContainer = Color(0xFF003B85),
    tertiary = Color(0xFF107C10),
    background = LightBackground,
    onBackground = LightTextPrimary,
    surface = LightSurface,
    onSurface = LightTextPrimary,
    surfaceVariant = LightSurfaceVariant,
    onSurfaceVariant = LightTextSecondary,
    outline = Color(0x1F000000),
    outlineVariant = Color(0x14000000),
    error = LiveRed,
    onError = Color.White
)

val AppShapes = Shapes(
    small = RoundedCornerShape(8.dp),
    medium = RoundedCornerShape(12.dp),
    large = RoundedCornerShape(16.dp),
    extraLarge = RoundedCornerShape(24.dp)
)

enum class AppThemeMode {
    SYSTEM, LIGHT, DARK
}

fun parseRemoteColorOrNull(hex: String?): Color? {
    if (hex.isNullOrBlank() || !RemoteConfigValidator.isValidColorHex(hex)) return null
    return runCatching {
        Color(android.graphics.Color.parseColor(hex.trim()))
    }.getOrNull()
}

@Composable
fun YouTubeGoTheme(
    themeMode: AppThemeMode = AppThemeMode.SYSTEM,
    remoteTheme: RemoteThemeConfig = RemoteThemeConfig(),
    content: @Composable () -> Unit
) {
    val isDark = when (themeMode) {
        AppThemeMode.SYSTEM -> isSystemInDarkTheme()
        AppThemeMode.LIGHT -> false
        AppThemeMode.DARK -> true
    }

    val colorScheme = remember(isDark, remoteTheme.useServerThemeColors, remoteTheme.primaryColorHex, remoteTheme.secondaryColorHex, remoteTheme.tertiaryColorHex) {
        val base = if (isDark) DarkColorScheme else LightColorScheme
        if (!remoteTheme.useServerThemeColors) {
            base
        } else {
            val primary = parseRemoteColorOrNull(remoteTheme.primaryColorHex) ?: base.primary
            val secondary = parseRemoteColorOrNull(remoteTheme.secondaryColorHex) ?: base.secondary
            val tertiary = parseRemoteColorOrNull(remoteTheme.tertiaryColorHex) ?: base.tertiary
            base.copy(
                primary = primary,
                secondary = secondary,
                tertiary = tertiary
            )
        }
    }

    // Keep solid opaque Android surfaces — glass alpha scaling and ambient glow overrides are disabled.
    val surfaceColors = remember(isDark, remoteTheme.useServerThemeColors, remoteTheme.primaryColorHex) {
        val base = if (isDark) DarkLiquidColors else LightLiquidColors
        if (!remoteTheme.useServerThemeColors) {
            base
        } else {
            val accent = parseRemoteColorOrNull(remoteTheme.primaryColorHex) ?: base.accent
            base.copy(
                ambientGlowPrimary = Color.Transparent,
                ambientGlowSecondary = Color.Transparent,
                accent = accent
            )
        }
    }

    CompositionLocalProvider(LocalLiquidGlassColors provides surfaceColors) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = Typography,
            shapes = AppShapes,
            content = content
        )
    }
}
