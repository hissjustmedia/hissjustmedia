package com.example.ui.navigation

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import com.example.ui.icons.outlined.EmojiEvents
import com.example.ui.icons.outlined.Movie
import com.example.ui.icons.outlined.MusicNote
import com.example.ui.icons.outlined.Newspaper
import com.example.ui.icons.outlined.Podcasts
import com.example.ui.icons.outlined.Sensors
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalDrawerSheet
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.remote.RemoteConfigDefaults
import com.example.data.remote.RemoteExploreItem
import com.example.ui.components.resolveRemoteIcon
import com.example.ui.theme.LocalLiquidGlassColors

enum class ExploreCategory(
    val label: String,
    val isEnabled: Boolean,
    val testTag: String,
    val icon: ImageVector? = null,
    val drawableRes: Int? = null
) {
    TRENDING("Trending", true, "explore_item_trending", drawableRes = R.drawable.ic_nav_trending),
    CHARTS("Charts", false, "explore_item_charts", drawableRes = R.drawable.ic_explore_charts),
    MUSIC("Music", true, "explore_item_music", icon = Icons.Outlined.MusicNote),
    HYPE("Hype", false, "explore_item_hype", drawableRes = R.drawable.ic_explore_hype),
    FILMS("Films", false, "explore_item_films", icon = Icons.Outlined.Movie),
    LIVE("Live", false, "explore_item_live", icon = Icons.Outlined.Sensors),
    GAMING("Gaming", false, "explore_item_gaming", drawableRes = R.drawable.ic_explore_gaming),
    SPORTS("Sports", false, "explore_item_sports", icon = Icons.Outlined.EmojiEvents),
    NEWS("News", false, "explore_item_news", icon = Icons.Outlined.Newspaper),
    PODCAST("Podcast", false, "explore_item_podcast", icon = Icons.Outlined.Podcasts)
}

@Composable
fun ExploreDrawerContent(
    selectedCategory: ExploreCategory?,
    onSelectCategory: (ExploreCategory) -> Unit,
    modifier: Modifier = Modifier,
    remoteItems: List<RemoteExploreItem> = RemoteConfigDefaults.defaultExploreMenuItems(),
    onSelectRemoteItem: ((RemoteExploreItem) -> Unit)? = null
) {
    val glass = LocalLiquidGlassColors.current
    val containerColor = if (glass.isDark) Color(0xFF0F131C) else Color(0xFFFFFFFF)
    val dividerColor = if (glass.isDark) Color.White.copy(alpha = 0.10f) else Color.Black.copy(alpha = 0.08f)
    val activeBgColor = MaterialTheme.colorScheme.primary.copy(alpha = if (glass.isDark) 0.18f else 0.12f)
    val activeTint = MaterialTheme.colorScheme.primary

    val sortedRemoteItems = remember(remoteItems) {
        remoteItems.sortedBy { it.order }
    }

    ModalDrawerSheet(
        modifier = modifier
            .widthIn(min = 256.dp, max = 304.dp)
            .fillMaxHeight()
            .testTag("explore_drawer"),
        drawerContainerColor = containerColor,
        drawerContentColor = glass.textPrimary,
        drawerShape = RoundedCornerShape(topEnd = 24.dp, bottomEnd = 24.dp),
        windowInsets = WindowInsets.safeDrawing.only(WindowInsetsSides.Vertical + WindowInsetsSides.Start)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(bottom = 20.dp)
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp, vertical = 16.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Image(
                    painter = painterResource(
                        id = if (glass.isDark) R.drawable.ic_youtube_go_logo_dark else R.drawable.ic_youtube_go_logo_light
                    ),
                    contentDescription = "YouTube Go",
                    contentScale = ContentScale.Fit,
                    modifier = Modifier.height(26.dp)
                )
            }

            HorizontalDivider(
                color = dividerColor,
                thickness = 1.dp,
                modifier = Modifier.padding(horizontal = 16.dp)
            )

            Spacer(modifier = Modifier.height(8.dp))

            sortedRemoteItems.forEach { item ->
                val legacyMatch = ExploreCategory.entries.firstOrNull {
                    it.name.equals(item.id, ignoreCase = true)
                }
                val isSelected = legacyMatch != null && selectedCategory == legacyMatch
                val interactionSource = remember { MutableInteractionSource() }
                val contentAlpha = if (item.enabled) 1f else 0.45f
                val itemTint = when {
                    isSelected -> activeTint
                    item.enabled -> glass.textPrimary
                    else -> glass.textSecondary.copy(alpha = 0.65f)
                }

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 2.dp)
                        .minimumInteractiveComponentSize()
                        .clip(RoundedCornerShape(14.dp))
                        .background(if (isSelected) activeBgColor else Color.Transparent)
                        .then(
                            if (isSelected) {
                                Modifier.border(
                                    1.dp,
                                    activeTint.copy(alpha = 0.35f),
                                    RoundedCornerShape(14.dp)
                                )
                            } else {
                                Modifier
                            }
                        )
                        .clickable(
                            enabled = item.enabled,
                            interactionSource = interactionSource,
                            indication = ripple(color = activeTint),
                            onClick = {
                                if (onSelectRemoteItem != null) {
                                    onSelectRemoteItem(item)
                                } else if (legacyMatch != null) {
                                    onSelectCategory(legacyMatch)
                                }
                            }
                        )
                        .padding(horizontal = 14.dp, vertical = 12.dp)
                        .testTag(legacyMatch?.testTag ?: "explore_item_${item.id.lowercase()}"),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(
                        modifier = Modifier.size(24.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        val customDrawable = legacyMatch?.drawableRes
                        if (customDrawable != null) {
                            Icon(
                                painter = painterResource(id = customDrawable),
                                contentDescription = item.label,
                                tint = itemTint.copy(alpha = contentAlpha),
                                modifier = Modifier.size(22.dp)
                            )
                        } else {
                            val iconVector = legacyMatch?.icon ?: resolveRemoteIcon(item.iconName)
                            Icon(
                                imageVector = iconVector,
                                contentDescription = item.label,
                                tint = itemTint.copy(alpha = contentAlpha),
                                modifier = Modifier.size(22.dp)
                            )
                        }
                    }

                    Spacer(modifier = Modifier.width(18.dp))

                    Text(
                        text = item.label,
                        style = MaterialTheme.typography.bodyLarge,
                        fontWeight = if (isSelected || item.enabled) FontWeight.Medium else FontWeight.Normal,
                        color = itemTint.copy(alpha = contentAlpha),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )

                    if (!item.badgeText.isNullOrBlank()) {
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = item.badgeText,
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Bold,
                            color = Color.White,
                            modifier = Modifier
                                .clip(RoundedCornerShape(8.dp))
                                .background(MaterialTheme.colorScheme.primary)
                                .padding(horizontal = 6.dp, vertical = 2.dp)
                        )
                    }
                }
            }
        }
    }
}
