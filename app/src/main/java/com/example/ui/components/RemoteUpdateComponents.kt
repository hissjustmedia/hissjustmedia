package com.example.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import com.example.ui.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Close
import com.example.ui.icons.filled.Download
import com.example.ui.icons.filled.EmojiEvents
import com.example.ui.icons.filled.Explore
import androidx.compose.material.icons.filled.Info
import com.example.ui.icons.filled.Movie
import com.example.ui.icons.filled.MusicNote
import com.example.ui.icons.filled.Newspaper
import com.example.ui.icons.filled.Podcasts
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import com.example.ui.icons.filled.Sensors
import com.example.ui.icons.filled.SportsEsports
import com.example.ui.icons.filled.SystemUpdate
import com.example.ui.icons.filled.TrendingUp
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.remote.RemoteAction
import com.example.data.remote.RemoteApkUpdateConfig
import com.example.data.remote.RemoteQuickActionButton
import com.example.data.remote.RemoteSectionBanner
import com.example.ui.theme.LocalLiquidGlassColors
import com.example.ui.theme.parseRemoteColorOrNull

fun resolveRemoteIcon(iconName: String): ImageVector = when (iconName.trim().lowercase()) {
    "sparkles", "hype" -> Icons.Filled.AutoAwesome
    "music" -> Icons.Filled.MusicNote
    "trending" -> Icons.Filled.TrendingUp
    "charts" -> Icons.Filled.EmojiEvents
    "download" -> Icons.Filled.Download
    "update" -> Icons.Filled.SystemUpdate
    "search" -> Icons.Filled.Search
    "refresh" -> Icons.Filled.Refresh
    "films", "movie" -> Icons.Filled.Movie
    "live" -> Icons.Filled.Sensors
    "gaming", "games" -> Icons.Filled.SportsEsports
    "sports" -> Icons.Filled.EmojiEvents
    "news" -> Icons.Filled.Newspaper
    "podcast", "podcasts" -> Icons.Filled.Podcasts
    "explore" -> Icons.Filled.Explore
    else -> Icons.Filled.Info
}

@Composable
fun RemoteBannerCard(
    banner: RemoteSectionBanner,
    onAction: (RemoteAction) -> Unit,
    onDismiss: (() -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    val glass = LocalLiquidGlassColors.current
    val accent = parseRemoteColorOrNull(banner.accentColorHex) ?: MaterialTheme.colorScheme.primary

    LiquidGlassCard(
        modifier = modifier
            .fillMaxWidth()
            .testTag("remote_banner_${banner.id}"),
        shape = MaterialTheme.shapes.medium,
        elevated = true,
        contentPadding = PaddingValues(14.dp)
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.Top
            ) {
                Box(
                    modifier = Modifier
                        .size(36.dp)
                        .clip(CircleShape)
                        .background(accent.copy(alpha = 0.16f)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = resolveRemoteIcon(banner.iconName),
                        contentDescription = banner.title,
                        tint = accent,
                        modifier = Modifier.size(20.dp)
                    )
                }

                Spacer(modifier = Modifier.width(12.dp))

                Column(modifier = Modifier.weight(1f)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text(
                            text = banner.title,
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.SemiBold,
                            color = glass.textPrimary,
                            modifier = Modifier.weight(1f, fill = false),
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                        if (!banner.badgeText.isNullOrBlank()) {
                            Text(
                                text = banner.badgeText,
                                style = MaterialTheme.typography.labelSmall,
                                color = Color.White,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier
                                    .clip(RoundedCornerShape(8.dp))
                                    .background(accent)
                                    .padding(horizontal = 6.dp, vertical = 2.dp)
                            )
                        }
                    }

                    if (banner.subtitle.isNotBlank()) {
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = banner.subtitle,
                            style = MaterialTheme.typography.bodySmall,
                            color = glass.textSecondary
                        )
                    }
                }

                if (banner.dismissible && onDismiss != null) {
                    IconButton(
                        onClick = onDismiss,
                        modifier = Modifier
                            .size(32.dp)
                            .testTag("remote_banner_dismiss_${banner.id}")
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Close,
                            contentDescription = "Bağla",
                            tint = glass.textSecondary,
                            modifier = Modifier.size(16.dp)
                        )
                    }
                }
            }

            if (banner.action != null && !banner.actionLabel.isNullOrBlank()) {
                Spacer(modifier = Modifier.height(10.dp))
                LiquidGlassButton(
                    onClick = { onAction(banner.action) },
                    isAccent = true,
                    contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp),
                    modifier = Modifier.testTag("remote_banner_action_${banner.id}")
                ) {
                    Text(
                        text = banner.actionLabel,
                        style = MaterialTheme.typography.labelLarge,
                        color = Color.White
                    )
                }
            }
        }
    }
}

@Composable
fun RemoteQuickActionsRow(
    buttons: List<RemoteQuickActionButton>,
    onAction: (RemoteAction) -> Unit,
    modifier: Modifier = Modifier
) {
    val glass = LocalLiquidGlassColors.current
    val visibleButtons = buttons.filter { it.visible }.sortedBy { it.order }
    if (visibleButtons.isEmpty()) return

    Row(
        modifier = modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 4.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        visibleButtons.forEach { btn ->
            LiquidGlassButton(
                onClick = { onAction(btn.action) },
                isAccent = btn.isAccent,
                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                modifier = Modifier.testTag("remote_quick_btn_${btn.id}")
            ) {
                Icon(
                    imageVector = resolveRemoteIcon(btn.iconName),
                    contentDescription = null,
                    tint = if (btn.isAccent) Color.White else MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(16.dp)
                )
                Spacer(modifier = Modifier.width(6.dp))
                Text(
                    text = btn.label,
                    style = MaterialTheme.typography.labelLarge,
                    color = if (btn.isAccent) Color.White else glass.textPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

@Composable
fun OfficialApkUpdateBanner(
    apkUpdate: RemoteApkUpdateConfig,
    currentVersionCode: Int,
    onOpenOfficialUpdateUrl: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    if (apkUpdate.latestVersionCode <= currentVersionCode) return
    val glass = LocalLiquidGlassColors.current
    val isMandatory = apkUpdate.forceUpdate || currentVersionCode < apkUpdate.minSupportedVersionCode

    LiquidGlassCard(
        modifier = modifier
            .fillMaxWidth()
            .testTag("official_apk_update_banner"),
        shape = MaterialTheme.shapes.medium,
        elevated = true,
        contentPadding = PaddingValues(14.dp)
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    imageVector = Icons.Filled.SystemUpdate,
                    contentDescription = apkUpdate.title,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(24.dp)
                )
                Spacer(modifier = Modifier.width(10.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = apkUpdate.title.ifBlank { "Yeni APK versiyası mövcuddur" },
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        color = glass.textPrimary
                    )
                    Text(
                        text = "v${apkUpdate.latestVersionName} (${apkUpdate.latestVersionCode}) • " +
                            if (isMandatory) "Məcburi rəsmi yeniləmə" else "Rəsmi yeniləmə tövsiyə olunur",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.primary
                    )
                }
            }
            if (apkUpdate.message.isNotBlank()) {
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    text = apkUpdate.message,
                    style = MaterialTheme.typography.bodySmall,
                    color = glass.textSecondary
                )
            }
            if (apkUpdate.releaseNotes.isNotBlank()) {
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = apkUpdate.releaseNotes,
                    style = MaterialTheme.typography.bodySmall,
                    color = glass.textSecondary
                )
            }
            if (apkUpdate.officialUpdateUrl.isNotBlank()) {
                Spacer(modifier = Modifier.height(10.dp))
                LiquidGlassButton(
                    onClick = { onOpenOfficialUpdateUrl(apkUpdate.officialUpdateUrl) },
                    isAccent = true,
                    contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp),
                    modifier = Modifier.testTag("official_apk_update_button")
                ) {
                    Text("Rəsmi səhifədən yenilə", color = Color.White, style = MaterialTheme.typography.labelLarge)
                }
            }
        }
    }
}
