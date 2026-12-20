package com.example.ui.screens.detail

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.MoreVert
import com.example.ui.icons.filled.MusicNote
import com.example.ui.icons.filled.NotificationsActive
import com.example.ui.icons.outlined.NotificationsNone
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.example.R
import com.example.data.extractor.ChannelInnertubeHelper
import com.example.data.model.AzFormatters
import com.example.data.model.ChannelProfileData
import com.example.ui.components.ChannelBadgeIcon
import com.example.ui.components.LiquidGlassButton
import com.example.ui.components.LiquidGlassIconButton
import com.example.ui.theme.LocalLiquidGlassColors

@Composable
fun ChannelStickyTopBar(
    profile: ChannelProfileData,
    showCollapsedBar: Boolean,
    isSubscribed: Boolean,
    notificationsEnabled: Boolean,
    onBack: () -> Unit,
    onToggleSubscribe: () -> Unit,
    onToggleNotifications: () -> Unit,
    onShareChannel: () -> Unit,
    onOpenAbout: () -> Unit,
    onOpenFollowing: () -> Unit,
    modifier: Modifier = Modifier,
    showBottomDivider: Boolean = true
) {
    val glass = LocalLiquidGlassColors.current
    var showMoreMenu by remember { mutableStateOf(false) }

    val barBackground = if (showCollapsedBar) glass.backgroundTop else Color.Transparent

    Column(
        modifier = modifier
            .fillMaxWidth()
            .background(barBackground)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .statusBarsPadding()
                .padding(horizontal = 12.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            LiquidGlassIconButton(
                onClick = onBack,
                size = 40.dp,
                modifier = Modifier.testTag("channel_back_button")
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                    contentDescription = "Geri",
                    tint = glass.textPrimary
                )
            }

            AnimatedVisibility(
                visible = showCollapsedBar,
                enter = fadeIn(),
                exit = fadeOut(),
                modifier = Modifier
                    .weight(1f)
                    .padding(horizontal = 8.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    if (profile.avatarUrl.isNotBlank()) {
                        AsyncImage(
                            model = profile.avatarUrl,
                            contentDescription = profile.name,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier
                                .size(28.dp)
                                .clip(CircleShape)
                                .background(MaterialTheme.colorScheme.surfaceVariant)
                        )
                    }
                    Text(
                        text = profile.name,
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        color = glass.textPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false)
                    )
                    ChannelBadgeIcon(
                        isOfficialArtistChannel = profile.isOfficialArtistChannel,
                        isVerified = profile.isVerified,
                        size = 14.dp
                    )
                    LiquidGlassButton(
                        onClick = onToggleSubscribe,
                        isAccent = !isSubscribed,
                        shape = RoundedCornerShape(50),
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 5.dp),
                        modifier = Modifier.testTag("sticky_subscribe_button")
                    ) {
                        Text(
                            text = if (isSubscribed) "Abunəsən" else "Abunə ol",
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.SemiBold,
                            color = if (isSubscribed) glass.textPrimary else Color.White,
                            maxLines = 1
                        )
                    }
                }
            }

            if (!showCollapsedBar) {
                Spacer(modifier = Modifier.weight(1f))
            }

            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                if (!showCollapsedBar) {
                    LiquidGlassIconButton(
                        onClick = onToggleNotifications,
                        size = 40.dp,
                        modifier = Modifier.testTag("channel_bell_button")
                    ) {
                        Icon(
                            imageVector = if (notificationsEnabled) Icons.Filled.NotificationsActive else Icons.Outlined.NotificationsNone,
                            contentDescription = "Bildirişlər",
                            tint = glass.textPrimary
                        )
                    }

                    LiquidGlassIconButton(
                        onClick = onShareChannel,
                        size = 40.dp,
                        modifier = Modifier.testTag("channel_share_button")
                    ) {
                        Icon(
                            painter = painterResource(id = R.drawable.ic_share_curved),
                            contentDescription = "Paylaş",
                            tint = glass.textPrimary,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }

                Box {
                    LiquidGlassIconButton(
                        onClick = { showMoreMenu = true },
                        size = 40.dp,
                        modifier = Modifier.testTag("channel_more_button")
                    ) {
                        Icon(
                            imageVector = Icons.Filled.MoreVert,
                            contentDescription = "Digər seçimlər",
                            tint = glass.textPrimary
                        )
                    }
                    DropdownMenu(
                        expanded = showMoreMenu,
                        onDismissRequest = { showMoreMenu = false }
                    ) {
                        DropdownMenuItem(
                            text = { Text(if (notificationsEnabled) "Bildirişləri söndür" else "Bildirişləri aç") },
                            onClick = {
                                showMoreMenu = false
                                onToggleNotifications()
                            }
                        )
                        DropdownMenuItem(
                            text = { Text("Kanal haqqında (Ətraflı)") },
                            onClick = {
                                showMoreMenu = false
                                onOpenAbout()
                            }
                        )
                        DropdownMenuItem(
                            text = { Text("İzlədikləri") },
                            onClick = {
                                showMoreMenu = false
                                onOpenFollowing()
                            }
                        )
                        DropdownMenuItem(
                            text = { Text("Kanal linkini paylaş") },
                            onClick = {
                                showMoreMenu = false
                                onShareChannel()
                            }
                        )
                    }
                }
            }
        }
        if (showCollapsedBar && showBottomDivider) {
            HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.22f))
        }
    }
}

@Composable
fun ChannelProfileHeaderSection(
    profile: ChannelProfileData,
    isSubscribed: Boolean,
    notificationsEnabled: Boolean,
    onToggleSubscribe: () -> Unit,
    onToggleNotifications: () -> Unit,
    onShareChannel: () -> Unit,
    onOpenMessage: (String) -> Unit,
    onOpenAbout: () -> Unit,
    onOpenBannerFullscreen: () -> Unit,
    onOpenAvatarFullscreen: () -> Unit,
    onOpenFollowing: () -> Unit,
    onOpenFollowers: () -> Unit,
    modifier: Modifier = Modifier
) {
    val glass = LocalLiquidGlassColors.current
    val hasBanner = profile.bannerUrl.isNotBlank()

    Column(
        modifier = modifier.fillMaxWidth(),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        if (hasBanner) {
            val bannerModel = remember(profile.bannerUrl) {
                ChannelInnertubeHelper.upgradeToHighResBanner(profile.bannerUrl)
            }

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 680.dp)
                    .statusBarsPadding()
                    .padding(top = 58.dp, start = 16.dp, end = 16.dp, bottom = 10.dp)
            ) {
                // Compact rounded channel banner cleanly separated from top bar and identity info
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(94.dp)
                        .clip(RoundedCornerShape(14.dp))
                        .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f))
                        .clickable { onOpenBannerFullscreen() }
                        .testTag("channel_banner_image")
                ) {
                    AsyncImage(
                        model = bannerModel,
                        contentDescription = "${profile.name} banneri",
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize()
                    )
                }

                Spacer(modifier = Modifier.height(14.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        ChannelTitleWithBadge(
                            name = profile.name,
                            isVerified = profile.isVerified,
                            isOac = profile.isOfficialArtistChannel,
                            centered = false
                        )
                        if (profile.handle.isNotBlank()) {
                            Spacer(modifier = Modifier.height(2.dp))
                            Text(
                                text = profile.handle,
                                style = MaterialTheme.typography.bodyMedium,
                                color = glass.textSecondary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        Spacer(modifier = Modifier.height(10.dp))
                        ChannelStatsRowLeftAligned(
                            followingCount = profile.followingCount,
                            subscriberCount = profile.subscriberCount,
                            videoCount = profile.videoCount,
                            onOpenFollowing = onOpenFollowing,
                            onOpenFollowers = onOpenFollowers
                        )
                    }

                    Spacer(modifier = Modifier.width(12.dp))

                    ChannelAvatarCircle(
                        avatarUrl = profile.avatarUrl,
                        channelName = profile.name,
                        size = 78.dp,
                        onClick = onOpenAvatarFullscreen,
                        modifier = Modifier
                            .testTag("channel_avatar_right")
                    )
                }

                Spacer(modifier = Modifier.height(12.dp))

                ChannelActionButtonsRow(
                    isSubscribed = isSubscribed,
                    notificationsEnabled = notificationsEnabled,
                    messageUrl = profile.messageUrl,
                    onToggleSubscribe = onToggleSubscribe,
                    onToggleNotifications = onToggleNotifications,
                    onShareChannel = onShareChannel,
                    onOpenMessage = onOpenMessage,
                    onOpenAbout = onOpenAbout,
                    centered = false
                )

                Spacer(modifier = Modifier.height(10.dp))

                ChannelShortBioRow(
                    description = profile.description,
                    centered = false,
                    onOpenAbout = onOpenAbout
                )
            }
        } else {
            // No banner: Centered layout matching the no-banner reference screenshot
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 600.dp)
                    .statusBarsPadding()
                    .padding(top = 56.dp, start = 16.dp, end = 16.dp, bottom = 12.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                ChannelAvatarCircle(
                    avatarUrl = profile.avatarUrl,
                    channelName = profile.name,
                    size = 96.dp,
                    onClick = onOpenAvatarFullscreen,
                    modifier = Modifier.testTag("channel_avatar_centered")
                )
                Spacer(modifier = Modifier.height(12.dp))

                ChannelTitleWithBadge(
                    name = profile.name,
                    isVerified = profile.isVerified,
                    isOac = profile.isOfficialArtistChannel,
                    centered = true
                )

                if (profile.handle.isNotBlank()) {
                    Spacer(modifier = Modifier.height(3.dp))
                    Text(
                        text = profile.handle,
                        style = MaterialTheme.typography.bodyMedium,
                        color = glass.textSecondary,
                        textAlign = TextAlign.Center,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                Spacer(modifier = Modifier.height(14.dp))

                ChannelStatsRowCentered(
                    followingCount = profile.followingCount,
                    subscriberCount = profile.subscriberCount,
                    videoCount = profile.videoCount,
                    onOpenFollowing = onOpenFollowing,
                    onOpenFollowers = onOpenFollowers
                )

                Spacer(modifier = Modifier.height(14.dp))

                ChannelActionButtonsRow(
                    isSubscribed = isSubscribed,
                    notificationsEnabled = notificationsEnabled,
                    messageUrl = profile.messageUrl,
                    onToggleSubscribe = onToggleSubscribe,
                    onToggleNotifications = onToggleNotifications,
                    onShareChannel = onShareChannel,
                    onOpenMessage = onOpenMessage,
                    onOpenAbout = onOpenAbout,
                    centered = true
                )

                Spacer(modifier = Modifier.height(12.dp))

                ChannelShortBioRow(
                    description = profile.description,
                    centered = true,
                    onOpenAbout = onOpenAbout
                )
            }
        }
    }
}

@Composable
private fun ChannelAvatarCircle(
    avatarUrl: String,
    channelName: String,
    size: androidx.compose.ui.unit.Dp,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val glass = LocalLiquidGlassColors.current
    Box(
        modifier = modifier
            .size(size)
            .clip(CircleShape)
            .background(MaterialTheme.colorScheme.surfaceVariant)
            .border(2.dp, Color.White.copy(alpha = 0.78f), CircleShape)
            .clickable { onClick() },
        contentAlignment = Alignment.Center
    ) {
        if (avatarUrl.isNotBlank()) {
            AsyncImage(
                model = avatarUrl,
                contentDescription = "$channelName profil şəkli",
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize()
            )
        } else {
            Text(
                text = channelName.take(1).uppercase(),
                style = MaterialTheme.typography.headlineMedium,
                fontWeight = FontWeight.Bold,
                color = glass.textPrimary
            )
        }
    }
}

@Composable
private fun ChannelTitleWithBadge(
    name: String,
    isVerified: Boolean,
    isOac: Boolean,
    centered: Boolean
) {
    val glass = LocalLiquidGlassColors.current
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = if (centered) Arrangement.Center else Arrangement.Start
    ) {
        Text(
            text = name,
            style = MaterialTheme.typography.titleLarge,
            fontWeight = FontWeight.Bold,
            color = glass.textPrimary,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            textAlign = if (centered) TextAlign.Center else TextAlign.Start,
            modifier = Modifier.weight(1f, fill = false)
        )
        ChannelBadgeIcon(
            isOfficialArtistChannel = isOac,
            isVerified = isVerified,
            size = 18.dp
        )
    }
}

@Composable
private fun ChannelStatsRowLeftAligned(
    followingCount: Long,
    subscriberCount: Long,
    videoCount: Long,
    onOpenFollowing: () -> Unit,
    onOpenFollowers: () -> Unit
) {
    val followingText = if (followingCount >= 0L) AzFormatters.formatCompactCount(followingCount) else "0"
    val subscribersText = if (subscriberCount >= 0L) AzFormatters.formatCompactCount(subscriberCount) else "Gizli"
    val videosText = if (videoCount >= 0L) AzFormatters.formatCompactCount(videoCount) else "—"

    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(18.dp)
    ) {
        ChannelStatItem(
            value = followingText,
            label = "İzləyir",
            onClick = onOpenFollowing,
            centered = false,
            modifier = Modifier.testTag("stat_following")
        )
        ChannelStatItem(
            value = subscribersText,
            label = "İzləyicilər",
            onClick = null,
            centered = false,
            modifier = Modifier.testTag("stat_followers")
        )
        ChannelStatItem(
            value = videosText,
            label = "Videolar",
            onClick = null,
            centered = false,
            modifier = Modifier.testTag("stat_videos")
        )
    }
}

@Composable
private fun ChannelStatsRowCentered(
    followingCount: Long,
    subscriberCount: Long,
    videoCount: Long,
    onOpenFollowing: () -> Unit,
    onOpenFollowers: () -> Unit
) {
    val followingText = if (followingCount >= 0L) AzFormatters.formatCompactCount(followingCount) else "0"
    val subscribersText = if (subscriberCount >= 0L) AzFormatters.formatCompactCount(subscriberCount) else "Gizli"
    val videosText = if (videoCount >= 0L) AzFormatters.formatCompactCount(videoCount) else "—"

    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceEvenly
    ) {
        ChannelStatItem(
            value = followingText,
            label = "İzləyir",
            onClick = onOpenFollowing,
            centered = true,
            modifier = Modifier
                .weight(1f)
                .testTag("stat_following")
        )
        ChannelStatItem(
            value = subscribersText,
            label = "İzləyicilər",
            onClick = null,
            centered = true,
            modifier = Modifier
                .weight(1f)
                .testTag("stat_followers")
        )
        ChannelStatItem(
            value = videosText,
            label = "Videolar",
            onClick = null,
            centered = true,
            modifier = Modifier
                .weight(1f)
                .testTag("stat_videos")
        )
    }
}

@Composable
private fun ChannelStatItem(
    value: String,
    label: String,
    onClick: (() -> Unit)?,
    centered: Boolean,
    modifier: Modifier = Modifier
) {
    val glass = LocalLiquidGlassColors.current
    Column(
        modifier = modifier
            .minimumInteractiveComponentSize()
            .clip(RoundedCornerShape(10.dp))
            .then(if (onClick != null) Modifier.clickable { onClick() } else Modifier)
            .padding(vertical = 2.dp, horizontal = 2.dp),
        horizontalAlignment = if (centered) Alignment.CenterHorizontally else Alignment.Start
    ) {
        Text(
            text = value,
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.Bold,
            color = glass.textPrimary,
            maxLines = 1
        )
        Text(
            text = label,
            style = MaterialTheme.typography.bodySmall,
            color = glass.textSecondary,
            maxLines = 1
        )
    }
}

@Composable
private fun ChannelActionButtonsRow(
    isSubscribed: Boolean,
    notificationsEnabled: Boolean,
    messageUrl: String?,
    onToggleSubscribe: () -> Unit,
    onToggleNotifications: () -> Unit,
    onShareChannel: () -> Unit,
    onOpenMessage: (String) -> Unit,
    onOpenAbout: () -> Unit,
    centered: Boolean
) {
    val glass = LocalLiquidGlassColors.current
    var showDropdown by remember { mutableStateOf(false) }

    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(10.dp, if (centered) Alignment.CenterHorizontally else Alignment.Start),
        verticalAlignment = Alignment.CenterVertically
    ) {
        LiquidGlassButton(
            onClick = onToggleSubscribe,
            isAccent = !isSubscribed,
            shape = RoundedCornerShape(50),
            contentPadding = PaddingValues(horizontal = 20.dp, vertical = 12.dp),
            modifier = Modifier
                .weight(1f)
                .testTag("channel_follow_button")
        ) {
            Text(
                text = if (isSubscribed) "Abunəsən" else "Abunə ol",
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.SemiBold,
                color = if (isSubscribed) glass.textPrimary else Color.White
            )
        }

        if (!messageUrl.isNullOrBlank()) {
            LiquidGlassButton(
                onClick = { onOpenMessage(messageUrl) },
                shape = RoundedCornerShape(50),
                contentPadding = PaddingValues(horizontal = 20.dp, vertical = 12.dp),
                modifier = Modifier
                    .weight(1f)
                    .testTag("channel_message_button")
            ) {
                Text(
                    text = "Mesaj",
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.SemiBold,
                    color = glass.textPrimary
                )
            }
        }

        Box {
            LiquidGlassIconButton(
                onClick = { showDropdown = true },
                size = 46.dp,
                modifier = Modifier.testTag("channel_dropdown_button")
            ) {
                Icon(
                    imageVector = Icons.Filled.KeyboardArrowDown,
                    contentDescription = "Digər kanal düymələri",
                    tint = glass.textPrimary,
                    modifier = Modifier.size(22.dp)
                )
            }
            DropdownMenu(
                expanded = showDropdown,
                onDismissRequest = { showDropdown = false }
            ) {
                DropdownMenuItem(
                    text = {
                        Text(if (notificationsEnabled) "Bildirişləri söndür" else "Bildirişləri aç")
                    },
                    onClick = {
                        showDropdown = false
                        onToggleNotifications()
                    }
                )
                DropdownMenuItem(
                    text = { Text("Kanalı paylaş") },
                    onClick = {
                        showDropdown = false
                        onShareChannel()
                    }
                )
                DropdownMenuItem(
                    text = { Text("Ətraflı məlumat") },
                    onClick = {
                        showDropdown = false
                        onOpenAbout()
                    }
                )
            }
        }
    }
}

@Composable
private fun ChannelShortBioRow(
    description: String,
    centered: Boolean,
    onOpenAbout: () -> Unit
) {
    val glass = LocalLiquidGlassColors.current
    var isOverflowing by remember(description) { mutableStateOf(false) }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .clickable { onOpenAbout() }
            .padding(vertical = 4.dp)
            .testTag("channel_bio_preview"),
        horizontalAlignment = if (centered) Alignment.CenterHorizontally else Alignment.Start
    ) {
        if (description.isNotBlank()) {
            Text(
                text = description.replace('\n', ' ').trim(),
                style = MaterialTheme.typography.bodyMedium,
                color = glass.textSecondary,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                textAlign = if (centered) TextAlign.Center else TextAlign.Start,
                onTextLayout = { layoutResult ->
                    if (layoutResult.hasVisualOverflow) {
                        isOverflowing = true
                    }
                }
            )
            Spacer(modifier = Modifier.height(3.dp))
        }

        Text(
            text = if (isOverflowing || description.length > 85) "... Ətraflı" else "Ətraflı",
            style = MaterialTheme.typography.labelLarge,
            fontWeight = FontWeight.SemiBold,
            color = glass.textPrimary,
            modifier = Modifier.testTag("channel_bio_more_button")
        )
    }
}
