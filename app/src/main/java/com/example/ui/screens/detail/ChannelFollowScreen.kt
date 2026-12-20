package com.example.ui.screens.detail

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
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
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.Lock
import com.example.ui.icons.outlined.People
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.example.data.model.AzFormatters
import com.example.data.model.ChannelItemModel
import com.example.data.model.ChannelProfileData
import com.example.data.model.DescriptionParser
import com.example.ui.components.ChannelBadgeIcon
import com.example.ui.components.LiquidGlassBackdrop
import com.example.ui.components.LiquidGlassCard
import com.example.ui.components.LiquidGlassFilterChip
import com.example.ui.components.LiquidGlassIconButton
import com.example.ui.theme.LocalLiquidGlassColors

enum class ChannelFollowSection {
    FOLLOWING,
    FOLLOWERS
}

@Composable
fun ChannelFollowScreen(
    profile: ChannelProfileData,
    initialSection: ChannelFollowSection,
    onBack: () -> Unit,
    onOpenChannel: (String) -> Unit
) {
    val glass = LocalLiquidGlassColors.current
    var activeSection by remember(initialSection) { mutableStateOf(initialSection) }

    BackHandler { onBack() }

    LiquidGlassBackdrop(modifier = Modifier.fillMaxSize()) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding()
                .testTag("channel_follow_screen")
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                LiquidGlassIconButton(
                    onClick = onBack,
                    modifier = Modifier.testTag("follow_screen_back_button")
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                        contentDescription = "Geri",
                        tint = glass.textPrimary
                    )
                }
                Spacer(modifier = Modifier.width(12.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = profile.name,
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold,
                        color = glass.textPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    if (profile.handle.isNotBlank()) {
                        Text(
                            text = profile.handle,
                            style = MaterialTheme.typography.bodySmall,
                            color = glass.textSecondary,
                            maxLines = 1
                        )
                    }
                }
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 4.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                val followingSelected = activeSection == ChannelFollowSection.FOLLOWING
                LiquidGlassFilterChip(
                    selected = followingSelected,
                    onClick = { activeSection = ChannelFollowSection.FOLLOWING },
                    modifier = Modifier
                        .weight(1f)
                        .testTag("follow_tab_following")
                ) {
                    Text(
                        text = "İzləyir (${AzFormatters.formatCompactCount(profile.followingCount)})",
                        color = if (followingSelected) Color.White else glass.textPrimary,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1
                    )
                }
                val followersSelected = activeSection == ChannelFollowSection.FOLLOWERS
                val subsText = if (profile.subscriberCount >= 0L) {
                    AzFormatters.formatCompactCount(profile.subscriberCount)
                } else "Gizli"
                LiquidGlassFilterChip(
                    selected = followersSelected,
                    onClick = { activeSection = ChannelFollowSection.FOLLOWERS },
                    modifier = Modifier
                        .weight(1f)
                        .testTag("follow_tab_followers")
                ) {
                    Text(
                        text = "İzləyicilər ($subsText)",
                        color = if (followersSelected) Color.White else glass.textPrimary,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1
                    )
                }
            }

            LazyColumn(
                modifier = Modifier
                    .fillMaxSize()
                    .widthIn(max = 680.dp)
                    .align(Alignment.CenterHorizontally),
                contentPadding = PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                when (activeSection) {
                    ChannelFollowSection.FOLLOWING -> {
                        if (profile.initialFollowingChannels.isEmpty()) {
                            item {
                                LiquidGlassCard(
                                    shape = RoundedCornerShape(22.dp),
                                    contentPadding = PaddingValues(18.dp),
                                    modifier = Modifier.testTag("following_empty_card")
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.Top,
                                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                                    ) {
                                        Icon(
                                            imageVector = Icons.Outlined.Info,
                                            contentDescription = null,
                                            tint = glass.textSecondary
                                        )
                                        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                            Text(
                                                text = "İzlənilən ictimai kanallar yoxdur",
                                                style = MaterialTheme.typography.titleSmall,
                                                fontWeight = FontWeight.SemiBold,
                                                color = glass.textPrimary
                                            )
                                            Text(
                                                text = "Bu kanal abunə olduğu kanalları gizli saxlayır və ya ictimai kanal bölməsində paylaşmayıb.",
                                                style = MaterialTheme.typography.bodySmall,
                                                color = glass.textSecondary
                                            )
                                        }
                                    }
                                }
                            }
                        } else {
                            items(
                                items = profile.initialFollowingChannels,
                                key = { "following_${it.url}" }
                            ) { channel ->
                                FollowingChannelRow(
                                    channel = channel,
                                    onClick = { onOpenChannel(channel.url) }
                                )
                            }
                        }
                    }

                    ChannelFollowSection.FOLLOWERS -> {
                        item {
                            LiquidGlassCard(
                                shape = RoundedCornerShape(22.dp),
                                contentPadding = PaddingValues(18.dp),
                                modifier = Modifier.testTag("followers_summary_card")
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(44.dp)
                                            .clip(CircleShape)
                                            .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.14f)),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Icon(
                                            imageVector = Icons.Outlined.People,
                                            contentDescription = "İzləyicilər",
                                            tint = MaterialTheme.colorScheme.primary
                                        )
                                    }
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = if (profile.subscriberCount >= 0L) {
                                                "${DescriptionParser.formatExactNumber(profile.subscriberCount)} izləyici"
                                            } else {
                                                "İzləyici sayı kanal tərəfindən gizlədilib"
                                            },
                                            style = MaterialTheme.typography.titleMedium,
                                            fontWeight = FontWeight.Bold,
                                            color = glass.textPrimary
                                        )
                                        if (profile.subscriberCountText.isNotBlank()) {
                                            Text(
                                                text = profile.subscriberCountText,
                                                style = MaterialTheme.typography.bodySmall,
                                                color = glass.textSecondary
                                            )
                                        }
                                    }
                                }
                            }
                        }
                        item {
                            LiquidGlassCard(
                                shape = RoundedCornerShape(22.dp),
                                contentPadding = PaddingValues(18.dp),
                                modifier = Modifier.testTag("followers_privacy_notice_card")
                            ) {
                                Row(
                                    verticalAlignment = Alignment.Top,
                                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Outlined.Lock,
                                        contentDescription = "Məxfilik məlumatı",
                                        tint = glass.textSecondary
                                    )
                                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                        Text(
                                            text = "İzləyici profilləri məhdudiyyəti",
                                            style = MaterialTheme.typography.titleSmall,
                                            fontWeight = FontWeight.SemiBold,
                                            color = glass.textPrimary
                                        )
                                        Text(
                                            text = "YouTube təhlükəsizlik və məxfilik siyasətinə əsasən digər kanalların abunəçi siyahısını (ictimai və ya gizli profilləri) açıq API və InnerTube üzərindən təqdim etmir. Yalnız rəsmi izləyici sayı göstərilir.",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = glass.textSecondary
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun FollowingChannelRow(
    channel: ChannelItemModel,
    onClick: () -> Unit
) {
    val glass = LocalLiquidGlassColors.current
    LiquidGlassCard(
        shape = RoundedCornerShape(20.dp),
        onClick = onClick,
        contentPadding = PaddingValues(12.dp),
        modifier = Modifier
            .fillMaxWidth()
            .minimumInteractiveComponentSize()
            .testTag("following_channel_${channel.name}")
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            if (channel.avatarUrl.isNotBlank()) {
                AsyncImage(
                    model = channel.avatarUrl,
                    contentDescription = channel.name,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier
                        .size(50.dp)
                        .clip(CircleShape)
                        .background(MaterialTheme.colorScheme.surfaceVariant)
                )
            } else {
                Box(
                    modifier = Modifier
                        .size(50.dp)
                        .clip(CircleShape)
                        .background(MaterialTheme.colorScheme.primaryContainer),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = channel.name.take(1).uppercase(),
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onPrimaryContainer
                    )
                }
            }

            Spacer(modifier = Modifier.width(12.dp))

            Column(modifier = Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = channel.name,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = glass.textPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false)
                    )
                    ChannelBadgeIcon(
                        isOfficialArtistChannel = channel.isOfficialArtistChannel,
                        isVerified = channel.isVerified,
                        size = 15.dp
                    )
                }
                if (channel.handle.isNotBlank()) {
                    Text(
                        text = channel.handle,
                        style = MaterialTheme.typography.bodySmall,
                        color = glass.textSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                if (channel.subscriberCountText.isNotBlank()) {
                    Text(
                        text = channel.subscriberCountText,
                        style = MaterialTheme.typography.labelSmall,
                        color = glass.textSecondary.copy(alpha = 0.85f),
                        maxLines = 1
                    )
                }
            }
        }
    }
}
