package com.example.ui.screens.shorts

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.ExoPlayer
import com.example.data.model.VideoItem
import com.example.ui.components.CupertinoActivityIndicator
import com.example.ui.components.LiquidGlassButton
import com.example.ui.theme.LocalAppStrings

/**
 * ForYouFeed ("Sizin üçün") — Default Shorts discovery feed with vertical swipe.
 */
@androidx.annotation.OptIn(UnstableApi::class)
@Composable
fun ForYouFeed(
    state: ShortsUiState,
    savedVideoIds: Set<String>,
    shortsPlayer: ExoPlayer,
    shouldPlay: Boolean,
    bottomContentPadding: Dp,
    showStandaloneHeader: Boolean,
    onBack: (() -> Unit)?,
    onRetryFeed: () -> Unit,
    onPageSelected: (Int) -> Unit,
    onLoadMore: () -> Unit,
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
    val strings = LocalAppStrings.current

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(Color.Black)
            .testTag("for_you_feed")
    ) {
        when {
            state.isLoading && state.videos.isEmpty() -> {
                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        CupertinoActivityIndicator(size = 36.dp, color = Color(0xFFAEAEB2))
                        Spacer(modifier = Modifier.height(10.dp))
                        Text(strings.loadingShorts, color = Color.White)
                    }
                }
            }

            state.errorMessage != null && state.videos.isEmpty() -> {
                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        modifier = Modifier.padding(24.dp)
                    ) {
                        Text(state.errorMessage, color = Color.White)
                        Spacer(modifier = Modifier.height(12.dp))
                        LiquidGlassButton(onClick = onRetryFeed, isAccent = true) {
                            Text(strings.retry, color = Color.White)
                        }
                    }
                }
            }

            else -> {
                ShortsVideoPagerContent(
                    videos = state.videos,
                    initialPage = state.pendingScrollIndex,
                    pendingScrollIndex = state.pendingScrollIndex,
                    scrollTriggerNonce = state.scrollTriggerNonce,
                    hasMore = state.hasMore,
                    isLoadingMore = state.isLoadingMore,
                    shouldPlayShorts = shouldPlay,
                    activeVideoAspectRatio = state.activeVideoAspectRatio,
                    isActiveBuffering = state.isActiveBuffering,
                    isActivePlaying = state.isActivePlaying,
                    activeError = state.activeError,
                    likedIds = state.likedIds,
                    dislikedIds = state.dislikedIds,
                    savedVideoIds = savedVideoIds,
                    savedVideoCounts = savedVideoCounts,
                    shareCounts = state.shareCounts,
                    shortsPlayer = shortsPlayer,
                    bottomContentPadding = bottomContentPadding,
                    pagerTag = "shorts_vertical_pager",
                    showStandaloneHeader = showStandaloneHeader,
                    onBack = onBack,
                    onPageSelected = onPageSelected,
                    onLoadMore = onLoadMore,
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
