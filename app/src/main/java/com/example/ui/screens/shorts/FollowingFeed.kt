package com.example.ui.screens.shorts

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import com.example.ui.icons.outlined.Subscriptions
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.ExoPlayer
import com.example.data.model.VideoItem
import com.example.ui.components.CupertinoActivityIndicator
import com.example.ui.components.LiquidGlassButton
import com.example.ui.theme.CrimsonCoral

/**
 * FollowingFeed ("İzləyir") — Shorts from user's subscribed channels.
 * Shows "Hələ heç kimi izləmirsən" + "Kəşf et" button when user has no subscriptions.
 */
@androidx.annotation.OptIn(UnstableApi::class)
@Composable
fun FollowingFeed(
    followingState: FollowingFeedUiState,
    playerState: ShortsUiState,
    savedVideoIds: Set<String>,
    shortsPlayer: ExoPlayer,
    shouldPlay: Boolean,
    bottomContentPadding: Dp,
    onExploreForYou: () -> Unit,
    onRetry: () -> Unit,
    onPageSelected: (Int) -> Unit,
    onRegisterAdvanceCallback: ((() -> Unit)?) -> Unit,
    onExplicitStartShort: () -> Unit,
    onEnableVisibility: () -> Unit,
    onTogglePlayPause: () -> Unit,
    onRetryActive: () -> Unit,
    onOpenChannel: (String) -> Unit,
    onToggleLike: (VideoItem) -> Unit,
    onToggleDislike: (VideoItem) -> Unit,
    onOpenComments: (VideoItem) -> Unit,
    onOpenPlaylistPicker: (VideoItem) -> Unit,
    onShareVideo: (VideoItem) -> Unit,
    onOpenDownload: (VideoItem) -> Unit,
    onOpenGemini: (VideoItem) -> Unit,
    modifier: Modifier = Modifier,
    savedVideoCounts: Map<String, Int> = emptyMap(),
    onDoubleTapLike: (VideoItem) -> Unit = onToggleLike,
    onOpenShareSheet: (VideoItem) -> Unit = onShareVideo,
    onOpenSoundTrends: (VideoItem) -> Unit = {}
) {
    Box(
        modifier = modifier
            .fillMaxSize()
            .background(Color.Black)
            .testTag("following_feed")
    ) {
        when {
            !followingState.hasSubscriptions -> {
                EmptyFollowingState(
                    title = "Hələ heç kimi izləmirsən",
                    subtitle = "Abunə olduğun kanalların Shorts videoları burada görünəcək.",
                    showRetry = false,
                    onExplore = onExploreForYou,
                    onRetry = onRetry,
                    bottomContentPadding = bottomContentPadding
                )
            }

            followingState.isLoading && followingState.videos.isEmpty() -> {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(bottom = bottomContentPadding),
                    contentAlignment = Alignment.Center
                ) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        CupertinoActivityIndicator(size = 36.dp, color = Color(0xFFAEAEB2))
                        Spacer(modifier = Modifier.height(10.dp))
                        Text(
                            text = "İzlənən Shorts-lar yüklənir...",
                            color = Color.White,
                            style = MaterialTheme.typography.bodyMedium
                        )
                    }
                }
            }

            followingState.errorMessage != null && followingState.videos.isEmpty() -> {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(24.dp)
                        .padding(bottom = bottomContentPadding),
                    contentAlignment = Alignment.Center
                ) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(
                            text = followingState.errorMessage,
                            color = Color.White,
                            textAlign = TextAlign.Center
                        )
                        Spacer(modifier = Modifier.height(14.dp))
                        LiquidGlassButton(onClick = onRetry, isAccent = true) {
                            Text("Yenidən cəhd et", color = Color.White)
                        }
                    }
                }
            }

            followingState.videos.isEmpty() -> {
                EmptyFollowingState(
                    title = "İzlədiyin kanallarda Shorts tapılmadı",
                    subtitle = "Yeni yaradıcıları kəşf etmək üçün \"Sizin üçün\" bölməsinə bax.",
                    showRetry = true,
                    onExplore = onExploreForYou,
                    onRetry = onRetry,
                    bottomContentPadding = bottomContentPadding
                )
            }

            else -> {
                ShortsVideoPagerContent(
                    videos = followingState.videos,
                    initialPage = followingState.activeIndex,
                    pendingScrollIndex = followingState.activeIndex,
                    scrollTriggerNonce = 0L,
                    hasMore = false,
                    isLoadingMore = false,
                    shouldPlayShorts = shouldPlay,
                    activeVideoAspectRatio = playerState.activeVideoAspectRatio,
                    isActiveBuffering = playerState.isActiveBuffering,
                    isActivePlaying = playerState.isActivePlaying,
                    activeError = playerState.activeError,
                    likedIds = playerState.likedIds,
                    dislikedIds = playerState.dislikedIds,
                    savedVideoIds = savedVideoIds,
                    savedVideoCounts = savedVideoCounts,
                    shareCounts = playerState.shareCounts,
                    shortsPlayer = shortsPlayer,
                    bottomContentPadding = bottomContentPadding,
                    pagerTag = "following_shorts_vertical_pager",
                    showStandaloneHeader = false,
                    onBack = null,
                    onPageSelected = onPageSelected,
                    onLoadMore = {},
                    onRegisterAdvanceCallback = onRegisterAdvanceCallback,
                    onExplicitStartShort = onExplicitStartShort,
                    onEnableVisibility = onEnableVisibility,
                    onTogglePlayPause = onTogglePlayPause,
                    onRetryActive = onRetryActive,
                    onOpenChannel = onOpenChannel,
                    onToggleLike = onToggleLike,
                    onDoubleTapLike = onDoubleTapLike,
                    onToggleDislike = onToggleDislike,
                    onOpenComments = onOpenComments,
                    onOpenPlaylistPicker = onOpenPlaylistPicker,
                    onOpenShareSheet = onOpenShareSheet,
                    onOpenSoundTrends = onOpenSoundTrends
                )
            }
        }
    }
}

@Composable
private fun EmptyFollowingState(
    title: String,
    subtitle: String,
    showRetry: Boolean,
    onExplore: () -> Unit,
    onRetry: () -> Unit,
    bottomContentPadding: Dp
) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 28.dp)
            .padding(bottom = bottomContentPadding)
            .testTag("following_empty_state"),
        contentAlignment = Alignment.Center
    ) {
        Column(
            modifier = Modifier.widthIn(max = 420.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Box(
                modifier = Modifier
                    .size(72.dp)
                    .clip(CircleShape)
                    .background(Color.White.copy(alpha = 0.08f)),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Outlined.Subscriptions,
                    contentDescription = null,
                    tint = Color.White.copy(alpha = 0.88f),
                    modifier = Modifier.size(34.dp)
                )
            }
            Spacer(modifier = Modifier.height(18.dp))
            Text(
                text = title,
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold,
                color = Color.White,
                textAlign = TextAlign.Center
            )
            Spacer(modifier = Modifier.height(8.dp))
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodyMedium,
                color = Color.White.copy(alpha = 0.72f),
                textAlign = TextAlign.Center
            )
            Spacer(modifier = Modifier.height(22.dp))
            Row(
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                if (showRetry) {
                    OutlinedButton(
                        onClick = onRetry,
                        modifier = Modifier.testTag("following_retry_button")
                    ) {
                        Text("Yenilə", color = Color.White)
                    }
                }
                Button(
                    onClick = onExplore,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = CrimsonCoral,
                        contentColor = Color.White
                    ),
                    modifier = Modifier.testTag("following_explore_button")
                ) {
                    Text(
                        text = "Kəşf et",
                        fontWeight = FontWeight.SemiBold
                    )
                }
            }
        }
    }
}
