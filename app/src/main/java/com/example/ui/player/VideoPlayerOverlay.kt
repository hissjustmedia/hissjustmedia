package com.example.ui.player

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.content.pm.ActivityInfo
import android.net.Uri
import android.view.LayoutInflater
import android.view.ViewGroup
import androidx.activity.compose.BackHandler
import androidx.annotation.OptIn
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import com.example.ui.icons.automirrored.filled.Comment
import androidx.compose.material.icons.filled.Close
import com.example.ui.icons.filled.Download
import com.example.ui.icons.filled.OpenInFull
import com.example.ui.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import com.example.ui.icons.filled.ThumbDown
import androidx.compose.material.icons.filled.ThumbUp
import com.example.ui.icons.outlined.ThumbDown
import androidx.compose.material.icons.outlined.ThumbUp
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.ui.AspectRatioFrameLayout
import androidx.media3.ui.CaptionStyleCompat
import androidx.media3.ui.PlayerView
import kotlin.math.roundToInt
import coil.compose.AsyncImage
import com.example.data.model.AzFormatters
import com.example.data.model.DescriptionParser
import com.example.data.model.ShortsEligibilityRules
import com.example.data.model.TrendingCategory
import com.example.data.model.VideoItem
import com.example.player.PlayerDisplayMode
import com.example.player.PlayerUiState
import com.example.player.PlayerViewModel
import com.example.ui.components.AiChatBottomSheet
import com.example.ui.components.ChannelBadgeIcon
import com.example.ui.components.CommentsBottomSheet
import com.example.ui.components.CupertinoActivityIndicator
import com.example.ui.components.DownloadBottomSheet
import com.example.ui.components.GlassCompactVideoRow
import com.example.ui.components.LiquidGlassBackdrop
import com.example.ui.components.LiquidGlassButton
import com.example.ui.components.LiquidGlassCard
import com.example.ui.components.LiquidGlassIconButton
import com.example.ui.components.PlayerSettingsSheet
import com.example.ui.components.PlaylistPickerSheet
import com.example.ui.components.QualityPickerSheet
import com.example.ui.components.QueueBottomSheet
import com.example.ui.components.SubtitlePickerSheet
import com.example.ui.components.appendSmallMetaDot
import com.example.ui.theme.LocalAppStrings
import com.example.player.PlaybackProgress
import com.example.ui.theme.LocalLiquidGlassColors
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.StateFlow

@OptIn(UnstableApi::class)
@Composable
fun FloatingMiniPlayer(
    state: PlayerUiState,
    exoPlayer: ExoPlayer,
    attachVideoSurface: Boolean,
    bottomNavReservedHeight: Dp,
    onExpand: () -> Unit,
    onTogglePlay: () -> Unit,
    onClose: () -> Unit,
    modifier: Modifier = Modifier,
    progressFlow: StateFlow<PlaybackProgress>? = null
) {
    val video = state.currentVideoItem ?: return
    val density = LocalDensity.current

    val statusBarTopPx = WindowInsets.statusBars.getTop(density).toFloat()
    val navBarBottomPx = WindowInsets.navigationBars.getBottom(density).toFloat()

    BoxWithConstraints(modifier = modifier.fillMaxSize()) {
        val miniWidth = if (maxWidth >= 840.dp) 240.dp else 192.dp
        val maxWpx = with(density) { maxWidth.toPx() }
        val maxHpx = with(density) { maxHeight.toPx() }
        val marginPx = with(density) { 12.dp.toPx() }
        val topSafePx = statusBarTopPx + marginPx
        val bottomReservedPx = navBarBottomPx + with(density) { bottomNavReservedHeight.toPx() } + marginPx

        val miniAspect = (state.videoAspectRatio ?: video.aspectRatio ?: (16f / 9f)).coerceIn(0.75f, 2.39f)
        val fallbackWidthPx = with(density) { miniWidth.toPx() }
        val fallbackHeightPx = fallbackWidthPx / miniAspect
        var cardSize by remember { mutableStateOf(IntSize(fallbackWidthPx.roundToInt(), fallbackHeightPx.roundToInt())) }

        val cardWpx = cardSize.width.toFloat().coerceAtLeast(fallbackWidthPx)
        val cardHpx = cardSize.height.toFloat().coerceAtLeast(fallbackHeightPx)
        val minX = marginPx
        val maxX = (maxWpx - cardWpx - marginPx).coerceAtLeast(minX)
        val minY = topSafePx
        val maxY = (maxHpx - cardHpx - bottomReservedPx).coerceAtLeast(minY)

        var hasDragged by remember { mutableStateOf(false) }
        var offsetX by remember { mutableFloatStateOf(maxX) }
        var offsetY by remember { mutableFloatStateOf(maxY) }

        val displayX = if (!hasDragged) maxX else offsetX.coerceIn(minX, maxX)
        val displayY = if (!hasDragged) maxY else offsetY.coerceIn(minY, maxY)

        LiquidGlassCard(
            modifier = Modifier
                .offset { IntOffset(displayX.roundToInt(), displayY.roundToInt()) }
                .width(miniWidth)
                .onSizeChanged { newSize ->
                    if (newSize.width > 0 && newSize.height > 0) {
                        cardSize = newSize
                    }
                }
                .pointerInput(maxX, maxY, minX, minY) {
                    detectDragGestures(
                        onDragStart = {
                            if (!hasDragged) {
                                offsetX = maxX
                                offsetY = maxY
                                hasDragged = true
                            }
                        },
                        onDragEnd = {
                            val curX = if (!hasDragged) maxX else offsetX.coerceIn(minX, maxX)
                            val curY = if (!hasDragged) maxY else offsetY.coerceIn(minY, maxY)
                            val targetX = if (curX < (minX + maxX) / 2f) minX else maxX
                            val targetY = if (curY < (minY + maxY) / 2f) minY else maxY
                            offsetX = targetX
                            offsetY = targetY
                            hasDragged = true
                        }
                    ) { change, dragAmount ->
                        change.consume()
                        offsetX = (offsetX + dragAmount.x).coerceIn(minX, maxX)
                        offsetY = (offsetY + dragAmount.y).coerceIn(minY, maxY)
                    }
                }
                .testTag("mini_player_bar"),
            shape = RoundedCornerShape(16.dp),
            elevated = true,
            contentPadding = PaddingValues(0.dp),
            onClick = onExpand
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .aspectRatio(miniAspect)
                    .background(Color.Black)
            ) {
                AsyncImage(
                    model = video.thumbnailUrl,
                    contentDescription = video.title,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize()
                )

                if (attachVideoSurface && state.streamError == null) {
                    AndroidView(
                        factory = { ctx ->
                            createTexturePlayerView(ctx).apply {
                                useController = false
                                setShowBuffering(PlayerView.SHOW_BUFFERING_NEVER)
                                resizeMode = AspectRatioFrameLayout.RESIZE_MODE_FIT
                                keepScreenOn = false
                                layoutParams = ViewGroup.LayoutParams(
                                    ViewGroup.LayoutParams.MATCH_PARENT,
                                    ViewGroup.LayoutParams.MATCH_PARENT
                                )
                                player = exoPlayer
                            }
                        },
                        update = { pv ->
                            val target = if (attachVideoSurface) exoPlayer else null
                            if (pv.player !== target) {
                                pv.player = target
                            }
                        },
                        onRelease = { pv ->
                            pv.player = null
                        },
                        modifier = Modifier.fillMaxSize()
                    )
                }

                // Top-left play/pause toggle button & top-right close button
                LiquidGlassIconButton(
                    onClick = onTogglePlay,
                    size = 32.dp,
                    containerColor = Color.Black.copy(alpha = 0.56f),
                    modifier = Modifier
                        .align(Alignment.TopStart)
                        .padding(6.dp)
                        .testTag("mini_player_play_pause")
                ) {
                    Icon(
                        imageVector = if (state.isPlaying) Icons.Filled.Pause else Icons.Filled.PlayArrow,
                        contentDescription = if (state.isPlaying) "Dayandır" else "Oynat",
                        tint = Color.White,
                        modifier = Modifier.size(16.dp)
                    )
                }

                LiquidGlassIconButton(
                    onClick = onClose,
                    size = 32.dp,
                    containerColor = Color.Black.copy(alpha = 0.56f),
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(6.dp)
                        .testTag("mini_player_close")
                ) {
                    Icon(
                        imageVector = Icons.Filled.Close,
                        contentDescription = "Bağla",
                        tint = Color.White,
                        modifier = Modifier.size(16.dp)
                    )
                }

                if (state.isLoadingStream || state.isBuffering) {
                    CupertinoActivityIndicator(
                        size = 22.dp,
                        color = Color(0xFFC7C7CC),
                        modifier = Modifier.align(Alignment.Center)
                    )
                }
            }
        }
    }
}

@OptIn(UnstableApi::class)
@Composable
fun ExpandedPlayerScreen(
    playerViewModel: PlayerViewModel,
    onOpenChannel: (String) -> Unit,
    isUiForeground: Boolean = true,
    onOpenChannelTab: (String, String) -> Unit = { url, _ -> onOpenChannel(url) },
    onSearchHashtag: (String) -> Unit = {},
    onOpenTrendingCategory: (TrendingCategory) -> Unit = {},
    onOpenGlobalMusicChart: () -> Unit = {},
    onOpenShortsVideo: (VideoItem, List<VideoItem>) -> Unit = { _, _ -> },
    onOpenDownloads: () -> Unit = {}
) {
    val state by playerViewModel.uiState.collectAsStateWithLifecycle()
    val commentsState by playerViewModel.commentsState.collectAsStateWithLifecycle()
    val liveChatState by playerViewModel.liveChatState.collectAsStateWithLifecycle()
    val countryCode by playerViewModel.selectedCountryCode.collectAsStateWithLifecycle()
    val isLiked by playerViewModel.isCurrentLiked.collectAsStateWithLifecycle()
    val isSubscribed by playerViewModel.isCurrentSubscribed.collectAsStateWithLifecycle()
    val isSaved by playerViewModel.isCurrentSaved.collectAsStateWithLifecycle()
    val playlists by playerViewModel.playlists.collectAsStateWithLifecycle()
    val activePlaylistIds by playerViewModel.activeVideoPlaylistIds.collectAsStateWithLifecycle()
    val isSyncingPlaylists by playerViewModel.isSyncingPlaylists.collectAsStateWithLifecycle()

    val context = LocalContext.current
    val view = LocalView.current
    val glass = LocalLiquidGlassColors.current
    val isFullscreen = state.displayMode == PlayerDisplayMode.FULLSCREEN

    var showControls by remember { mutableStateOf(true) }
    var isScrubbing by remember { mutableStateOf(false) }
    var showQualitySheet by remember { mutableStateOf(false) }
    var showSettingsSheet by remember { mutableStateOf(false) }
    var showSubtitlesSheet by remember { mutableStateOf(false) }
    var showQueueSheet by remember { mutableStateOf(false) }
    var showCommentsSheet by remember { mutableStateOf(false) }
    var showLiveChatSheet by remember { mutableStateOf(false) }
    var showReportDialog by remember { mutableStateOf(false) }
    var showPlaylistSheet by remember { mutableStateOf(false) }
    var showAiSheet by remember { mutableStateOf(false) }
    var showDescriptionSheet by remember { mutableStateOf(false) }
    var descriptionOpenCounter by remember { mutableIntStateOf(0) }
    var showDownloadSheet by remember { mutableStateOf(false) }

    var seekDeltaSeconds by remember { mutableIntStateOf(0) }
    var seekFeedbackVisible by remember { mutableStateOf(false) }
    var seekTapGeneration by remember { mutableIntStateOf(0) }
    var lastTapSide by remember { mutableIntStateOf(0) } // -1 = left, 1 = right

    // Auto-hide controls while playing (paused while user is dragging the scrubber)
    LaunchedEffect(showControls, state.isPlaying, isScrubbing) {
        if (showControls && state.isPlaying && !isScrubbing) {
            delay(3500)
            showControls = false
        }
    }

    // Auto-hide tap-to-seek animation feedback after inactivity
    LaunchedEffect(seekTapGeneration, seekFeedbackVisible) {
        if (seekFeedbackVisible) {
            delay(950)
            seekFeedbackVisible = false
            seekDeltaSeconds = 0
            lastTapSide = 0
        }
    }

    // Handle fullscreen orientation and immersive system bars
    DisposableEffect(isFullscreen) {
        val activity = context as? Activity
        val window = activity?.window
        if (activity != null && window != null) {
            val controller = WindowCompat.getInsetsController(window, view)
            if (isFullscreen) {
                activity.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
                controller.hide(WindowInsetsCompat.Type.systemBars())
                controller.systemBarsBehavior =
                    WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
            } else {
                activity.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
                controller.show(WindowInsetsCompat.Type.systemBars())
            }
        }
        onDispose {
            if (isFullscreen && activity != null && window != null) {
                activity.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
                WindowCompat.getInsetsController(window, view).show(WindowInsetsCompat.Type.systemBars())
            }
        }
    }

    val video = state.currentVideoItem ?: return
    val stream = state.streamData

    // YouTube-style opening sequence: show video + title immediately, briefly shimmer
    // placeholder bars below the title, then smoothly reveal actions/channel/comments/related.
    // Never delays or blocks video playback itself.
    var revealedForVideoId by remember { mutableStateOf<String?>(null) }
    val showInteractiveSections = revealedForVideoId == video.id
    LaunchedEffect(video.id) {
        if (revealedForVideoId != video.id) {
            delay(300L)
            // Wait briefly if stream metadata is still loading (cap at 350ms extra so slow networks stay snappy)
            var waited = 0L
            while (playerViewModel.uiState.value.isLoadingStream && waited < 350L) {
                delay(50L)
                waited += 50L
            }
            revealedForVideoId = video.id
        }
    }

    LaunchedEffect(state.currentVideoItem?.id) {
        showDescriptionSheet = false
        showLiveChatSheet = false
        showReportDialog = false
        playerViewModel.closeLiveChat()
        seekFeedbackVisible = false
        seekDeltaSeconds = 0
        lastTapSide = 0
    }

    LaunchedEffect(playerViewModel) {
        playerViewModel.actionMessage.collect { msg ->
            android.widget.Toast.makeText(context, msg, android.widget.Toast.LENGTH_SHORT).show()
        }
    }

    LaunchedEffect(showPlaylistSheet, state.currentVideoItem?.id) {
        if (showPlaylistSheet) {
            playerViewModel.openPlaylistPickerForCurrent()
        }
    }

    BackHandler(enabled = showLiveChatSheet && !isFullscreen) {
        showLiveChatSheet = false
        playerViewModel.closeLiveChat()
    }

    BackHandler(enabled = showDescriptionSheet && !isFullscreen) {
        showDescriptionSheet = false
    }

    BackHandler {
        if (isFullscreen) {
            playerViewModel.setDisplayMode(PlayerDisplayMode.EXPANDED)
        } else {
            playerViewModel.setDisplayMode(PlayerDisplayMode.MINI)
        }
    }

    val feedListState = rememberLazyListState()
    val isFeedScrolledDown by remember {
        derivedStateOf {
            feedListState.firstVisibleItemIndex > 0 ||
                feedListState.firstVisibleItemScrollOffset > 48
        }
    }
    var swipeCollapseOffsetPx by remember { mutableFloatStateOf(0f) }
    LaunchedEffect(state.displayMode) {
        swipeCollapseOffsetPx = 0f
    }
    val animatedCollapseOffsetPx by animateFloatAsState(
        targetValue = swipeCollapseOffsetPx,
        animationSpec = spring(stiffness = Spring.StiffnessMediumLow),
        label = "player_swipe_collapse"
    )

    LiquidGlassBackdrop(
        modifier = Modifier
            .fillMaxSize()
            .graphicsLayer {
                translationY = animatedCollapseOffsetPx.coerceAtLeast(0f)
            }
    ) {
        BoxWithConstraints(
            modifier = Modifier
                .fillMaxSize()
                .then(if (!isFullscreen) Modifier.statusBarsPadding().navigationBarsPadding() else Modifier)
        ) {
            val resolvedAspect = (state.videoAspectRatio ?: video.aspectRatio ?: (16f / 9f)).coerceIn(0.5f, 2.5f)
            val maxPlayerHeight = maxHeight * 0.65f
            val fitsFullWidth = (maxWidth / resolvedAspect) <= maxPlayerHeight
            val expandedPlayerHeight = if (fitsFullWidth) {
                maxWidth / resolvedAspect
            } else {
                maxPlayerHeight
            }
            val targetPlayerHeight = computeFoldablePlayerHeightDp(
                maxWidthDp = maxWidth.value,
                maxPlayerHeightDp = maxPlayerHeight.value,
                aspectRatio = resolvedAspect,
                shouldFold = !isFullscreen && (showDescriptionSheet || showCommentsSheet || isFeedScrolledDown)
            ).dp
            val animatedPlayerHeight by animateDpAsState(
                targetValue = targetPlayerHeight,
                animationSpec = tween(durationMillis = 250, easing = FastOutSlowInEasing),
                label = "player_fold_height"
            )

            Column(modifier = Modifier.fillMaxSize()) {
                // Video Surface + YouTube Controls + Tap-to-Seek + Swipe-to-Mini Gestures
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .then(
                            if (isFullscreen) {
                                Modifier.fillMaxSize()
                            } else {
                                Modifier
                                    .height(animatedPlayerHeight)
                                    .clipToBounds()
                            }
                        )
                        .background(Color.Black)
                        .testTag("player_video_container")
                        .pointerInput(isFullscreen, isScrubbing) {
                            if (!isFullscreen) {
                                detectVerticalDragGestures(
                                    onDragEnd = {
                                        if (swipeCollapseOffsetPx > 140f) {
                                            swipeCollapseOffsetPx = 0f
                                            playerViewModel.setDisplayMode(PlayerDisplayMode.MINI)
                                        } else {
                                            swipeCollapseOffsetPx = 0f
                                        }
                                    },
                                    onDragCancel = {
                                        swipeCollapseOffsetPx = 0f
                                    }
                                ) { _, dragAmount ->
                                    if (!isScrubbing) {
                                        val next = (swipeCollapseOffsetPx + dragAmount * 0.65f).coerceAtLeast(0f)
                                        swipeCollapseOffsetPx = next
                                    }
                                }
                            }
                        }
                        .pointerInput(stream?.isLive) {
                            detectTapGestures { offset ->
                                val width = size.width.toFloat().coerceAtLeast(1f)
                                val isLiveStream = stream?.isLive == true
                                when {
                                    !isLiveStream && offset.x < width * 0.34f -> {
                                        seekDeltaSeconds = if (seekFeedbackVisible && lastTapSide == -1) {
                                            seekDeltaSeconds - 10
                                        } else {
                                            -10
                                        }
                                        lastTapSide = -1
                                        seekFeedbackVisible = true
                                        seekTapGeneration++
                                        playerViewModel.seekBy(-10_000L)
                                    }
                                    !isLiveStream && offset.x > width * 0.66f -> {
                                        seekDeltaSeconds = if (seekFeedbackVisible && lastTapSide == 1) {
                                            seekDeltaSeconds + 10
                                        } else {
                                            10
                                        }
                                        lastTapSide = 1
                                        seekFeedbackVisible = true
                                        seekTapGeneration++
                                        playerViewModel.seekBy(10_000L)
                                    }
                                    else -> {
                                        showControls = !showControls
                                    }
                                }
                            }
                        }
                ) {
                    val attachExpandedSurface = isUiForeground && (
                        state.displayMode == PlayerDisplayMode.EXPANDED ||
                            state.displayMode == PlayerDisplayMode.FULLSCREEN
                        )
                    // Keep inner TextureView PlayerView bounds constant while outer Box folds/unfolds smoothly,
                    // preventing MediaCodec re-layout stalls or frame freezes on 1:1 videos.
                    val surfaceModifier = when {
                        isFullscreen -> Modifier.fillMaxSize()
                        fitsFullWidth -> Modifier
                            .align(Alignment.Center)
                            .fillMaxWidth()
                            .height(expandedPlayerHeight)
                        else -> Modifier
                            .align(Alignment.Center)
                            .height(maxPlayerHeight)
                            .aspectRatio(resolvedAspect)
                    }
                    AndroidView(
                        factory = { ctx ->
                            createTexturePlayerView(ctx).apply {
                                useController = false
                                setShowBuffering(PlayerView.SHOW_BUFFERING_NEVER)
                                resizeMode = AspectRatioFrameLayout.RESIZE_MODE_FIT
                                keepScreenOn = true
                                subtitleView?.setApplyEmbeddedStyles(true)
                                subtitleView?.setApplyEmbeddedFontSizes(true)
                                subtitleView?.setStyle(
                                    CaptionStyleCompat(
                                        android.graphics.Color.WHITE,
                                        android.graphics.Color.argb(175, 0, 0, 0),
                                        android.graphics.Color.TRANSPARENT,
                                        CaptionStyleCompat.EDGE_TYPE_DROP_SHADOW,
                                        android.graphics.Color.BLACK,
                                        null
                                    )
                                )
                                layoutParams = ViewGroup.LayoutParams(
                                    ViewGroup.LayoutParams.MATCH_PARENT,
                                    ViewGroup.LayoutParams.MATCH_PARENT
                                )
                                player = if (attachExpandedSurface) playerViewModel.exoPlayer else null
                            }
                        },
                        update = { pv ->
                            val target = if (attachExpandedSurface) playerViewModel.exoPlayer else null
                            if (pv.player !== target) {
                                pv.player = target
                            }
                        },
                        onRelease = { pv ->
                            pv.player = null
                        },
                        modifier = surfaceModifier
                    )

                    // Instant thumbnail backdrop during loading to eliminate black screen
                    if (state.isLoadingStream || (state.isBuffering && state.currentPositionMs <= 200L)) {
                        AsyncImage(
                            model = video.thumbnailUrl,
                            contentDescription = video.title,
                            contentScale = ContentScale.Crop,
                            modifier = surfaceModifier
                        )
                    }

                    // Loading / Buffering / Error states
                    if (state.isLoadingStream || state.isBuffering) {
                        Box(
                            modifier = Modifier
                                .align(Alignment.Center)
                                .clip(CircleShape)
                                .background(Color.Black.copy(alpha = 0.5f))
                                .padding(14.dp)
                        ) {
                            CupertinoActivityIndicator(
                                size = 34.dp,
                                color = Color(0xFFC7C7CC)
                            )
                        }
                    }

                if (state.streamError != null) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(Color.Black.copy(alpha = 0.78f))
                            .padding(20.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Text(
                                text = state.streamError ?: "",
                                style = MaterialTheme.typography.bodyMedium,
                                color = Color.White
                            )
                            Spacer(modifier = Modifier.height(12.dp))
                            LiquidGlassButton(
                                onClick = { playerViewModel.retryCurrent() },
                                isAccent = true
                            ) {
                                Text("Yenidən cəhd et", color = Color.White)
                            }
                        }
                    }
                }

                // Animated left/right tap-to-seek feedback (+10s / -10s accumulation)
                SeekTapFeedbackOverlay(
                    seekDeltaSeconds = seekDeltaSeconds,
                    visible = seekFeedbackVisible && state.streamError == null,
                    tapGeneration = seekTapGeneration
                )

                // Thin red progress hairline when controls are hidden (collects progress locally to avoid full-screen recompositions)
                if (!showControls && state.streamError == null && !state.isLoadingStream) {
                    val liveProgress by playerViewModel.playbackProgress.collectAsStateWithLifecycle()
                    val totalMs = liveProgress.durationMs.takeIf { it > 0L } ?: state.durationMs.coerceAtLeast(1L)
                    HiddenControlsRedHairline(
                        progress = (liveProgress.currentPositionMs.toFloat() / totalMs.toFloat()).coerceIn(0f, 1f),
                        bufferedFraction = (liveProgress.bufferedPositionMs.toFloat() / totalMs.toFloat()).coerceIn(0f, 1f),
                        isLive = stream?.isLive == true,
                        modifier = Modifier.align(Alignment.BottomCenter)
                    )
                }

                // Redesigned YouTube Controls Overlay (collects progress locally so 450ms ticks never recompose the feed below)
                androidx.compose.animation.AnimatedVisibility(
                    visible = showControls && state.streamError == null,
                    enter = fadeIn(animationSpec = tween(160)),
                    exit = fadeOut(animationSpec = tween(180)),
                    modifier = Modifier.fillMaxSize()
                ) {
                    val liveProgress by playerViewModel.playbackProgress.collectAsStateWithLifecycle()
                    val effectiveDurationMs = liveProgress.durationMs.takeIf { it > 0L } ?: state.durationMs
                    val hasNextVideo = state.queueItems.isNotEmpty() || !stream?.relatedVideos.isNullOrEmpty()
                    YouTubePlayerControlsOverlay(
                        isPlaying = state.isPlaying,
                        isLive = stream?.isLive == true,
                        currentPositionMs = liveProgress.currentPositionMs,
                        durationMs = effectiveDurationMs,
                        bufferedPositionMs = liveProgress.bufferedPositionMs,
                        isFullscreen = isFullscreen,
                        autoPlayNext = state.autoPlayNext,
                        subtitlesEnabled = state.activeSubtitle != null,
                        hasPrevious = state.hasPreviousVideo || liveProgress.currentPositionMs > 3000L,
                        hasNext = hasNextVideo,
                        activeQualityBadge = state.activeQualityLabel,
                        playbackSpeed = state.playbackSpeed,
                        onMinimize = {
                            if (isFullscreen) playerViewModel.setDisplayMode(PlayerDisplayMode.EXPANDED)
                            else playerViewModel.setDisplayMode(PlayerDisplayMode.MINI)
                        },
                        onToggleAutoPlay = { playerViewModel.toggleAutoPlayNext() },
                        onOpenQueue = { showQueueSheet = true },
                        onOpenSubtitles = { showSubtitlesSheet = true },
                        onOpenSettings = { showSettingsSheet = true },
                        onPrevious = { playerViewModel.playPrevious() },
                        onTogglePlayPause = { playerViewModel.togglePlayPause() },
                        onNext = { playerViewModel.playNextRelated() },
                        onSeekFraction = { frac ->
                            val totalMs = effectiveDurationMs.coerceAtLeast(1L)
                            playerViewModel.seekTo((frac * totalMs).toLong())
                        },
                        onScrubActiveChanged = { scrubbing -> isScrubbing = scrubbing },
                        onToggleFullscreen = {
                            playerViewModel.setDisplayMode(
                                if (isFullscreen) PlayerDisplayMode.EXPANDED
                                else PlayerDisplayMode.FULLSCREEN
                            )
                        }
                    )
                }
            }

            // Below Video: Details, Actions, Comments & Related Videos
            if (!isFullscreen) {

                val remotePlayerConfig = com.example.ui.theme.LocalRemoteConfigSnapshot.current.config
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                ) {
                    LazyColumn(
                        state = feedListState,
                        modifier = Modifier.fillMaxSize(),
                        contentPadding = PaddingValues(14.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        item {
                            Column(modifier = Modifier.fillMaxWidth()) {
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(12.dp))
                                        .clickable {
                                            descriptionOpenCounter++
                                            showDescriptionSheet = true
                                        }
                                        .padding(horizontal = 4.dp, vertical = 4.dp)
                                        .testTag("player_title_button")
                                ) {
                                    Text(
                                        text = stream?.title?.ifBlank { video.title } ?: video.title,
                                        style = MaterialTheme.typography.titleLarge,
                                        color = glass.textPrimary,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Spacer(modifier = Modifier.height(4.dp))
                                    val strings = LocalAppStrings.current
                                    val viewsTxt = stream
                                        ?.takeIf { it.viewCount >= 0L || it.isLive }
                                        ?.let { AzFormatters.formatViews(it.viewCount, it.isLive) }
                                        ?: video.viewCountText
                                    val dateTxt = stream?.uploadDateText?.ifBlank { video.uploadDateText }
                                        ?: video.uploadDateText
                                    val effectiveTrendingBadge = state.trendingBadge
                                        ?: com.example.data.model.TrendingRankHelper.parseInnertubeTrendingLabel(
                                            stream?.innertubeTrendingLabel
                                        )
                                    val trendingTxt = effectiveTrendingBadge?.let {
                                        strings.trendingRankHashtag(it.category, it.rank)
                                    }
                                    val metaParts = remember(viewsTxt, dateTxt, trendingTxt) {
                                        listOfNotNull(
                                            viewsTxt.takeIf { it.isNotBlank() },
                                            dateTxt.takeIf { it.isNotBlank() },
                                            trendingTxt?.takeIf { it.isNotBlank() }
                                        )
                                    }
                                    val moreTextColor = glass.textPrimary.copy(alpha = 0.88f)
                                    val annotatedMeta = remember(metaParts, moreTextColor) {
                                        buildAnnotatedString {
                                            metaParts.forEachIndexed { idx, part ->
                                                if (idx > 0) appendSmallMetaDot()
                                                append(part)
                                            }
                                            if (metaParts.isNotEmpty()) {
                                                append(" ")
                                            }
                                            withStyle(SpanStyle(fontWeight = FontWeight.Medium, color = moreTextColor)) {
                                                append("...daha çox")
                                            }
                                        }
                                    }
                                    Text(
                                        text = annotatedMeta,
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = glass.textSecondary,
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier
                                            .clickable {
                                                descriptionOpenCounter++
                                                showDescriptionSheet = true
                                            }
                                            .testTag("video_meta_more_button")
                                    )
                                }

                                Spacer(modifier = Modifier.height(10.dp))

                            // Channel Row + Action Buttons reveal smoothly after brief YouTube-style opening shimmer
                            androidx.compose.animation.AnimatedVisibility(
                                visible = showInteractiveSections,
                                enter = fadeIn(tween(220, easing = FastOutSlowInEasing)) +
                                    slideInVertically(tween(240, easing = FastOutSlowInEasing)) { it / 4 },
                                exit = fadeOut(tween(100))
                            ) {
                                Column(modifier = Modifier.fillMaxWidth()) {
                                    // 1. Frameless Channel Row (Avatar + Channel Name + Badge + Compact Sub Count + Subscribe)
                                    val channelName = stream?.channelName?.ifBlank { video.channelName } ?: video.channelName
                                    val channelAvatar = stream?.channelAvatarUrl?.ifBlank { video.channelAvatarUrl } ?: video.channelAvatarUrl
                                    val channelUrl = stream?.channelUrl?.ifBlank { video.channelUrl } ?: video.channelUrl
                                    val subs = stream?.subscriberCount ?: -1L
                                    val compactSubs = remember(subs) {
                                        if (subs > 0L) AzFormatters.formatCompactCount(subs) else ""
                                    }

                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(horizontal = 2.dp, vertical = 4.dp)
                                            .testTag("player_channel_row"),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Row(
                                            modifier = Modifier
                                                .weight(1f)
                                                .clip(RoundedCornerShape(8.dp))
                                                .clickable(enabled = channelUrl.isNotBlank()) {
                                                    onOpenChannel(channelUrl)
                                                }
                                                .padding(vertical = 4.dp),
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            AsyncImage(
                                                model = channelAvatar,
                                                contentDescription = channelName,
                                                contentScale = ContentScale.Crop,
                                                modifier = Modifier
                                                    .size(36.dp)
                                                    .clip(CircleShape)
                                                    .background(MaterialTheme.colorScheme.surfaceVariant)
                                            )
                                            Spacer(modifier = Modifier.width(10.dp))
                                            Text(
                                                text = channelName,
                                                style = MaterialTheme.typography.titleSmall,
                                                fontWeight = FontWeight.SemiBold,
                                                color = glass.textPrimary,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis,
                                                modifier = Modifier.weight(1f, fill = false)
                                            )
                                            ChannelBadgeIcon(
                                                isOfficialArtistChannel = stream?.isOfficialArtistChannel ?: video.isOfficialArtistChannel,
                                                isVerified = stream?.isChannelVerified ?: video.isVerified,
                                                size = 14.dp
                                            )
                                            if (compactSubs.isNotBlank()) {
                                                Spacer(modifier = Modifier.width(8.dp))
                                                Text(
                                                    text = compactSubs,
                                                    style = MaterialTheme.typography.bodySmall,
                                                    color = glass.textSecondary,
                                                    maxLines = 1,
                                                    modifier = Modifier.testTag("player_channel_sub_count")
                                                )
                                            }
                                        }
                                        Spacer(modifier = Modifier.width(8.dp))
                                        LiquidGlassButton(
                                            onClick = { playerViewModel.toggleSubscribeCurrent() },
                                            isAccent = !isSubscribed,
                                            contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp),
                                            modifier = Modifier.testTag("player_subscribe_button")
                                        ) {
                                            Text(
                                                text = if (isSubscribed) "Abunəsən" else "Abunə ol",
                                                style = MaterialTheme.typography.labelLarge,
                                                color = if (isSubscribed) glass.textPrimary else Color.White
                                            )
                                        }
                                    }

                                    Spacer(modifier = Modifier.height(10.dp))

                                    // 2. Action Buttons: Like/Dislike (combined) -> Share -> Live Chat -> Save -> Download -> ...
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .horizontalScroll(rememberScrollState()),
                                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        val effectiveLikes = stream?.likeCount?.takeIf { it > 0 }
                                            ?: video.likeCount.takeIf { it > 0 }
                                            ?: -1L
                                        val effectiveDislikes = stream?.dislikeCount?.takeIf { it >= 0L }
                                            ?: video.dislikeCount.takeIf { it >= 0L }
                                            ?: -1L

                                        // 1. Combined Like & Dislike Container
                                        LiquidGlassCard(
                                            shape = RoundedCornerShape(16.dp),
                                            contentPadding = PaddingValues(0.dp),
                                            modifier = Modifier.testTag("player_like_dislike_container")
                                        ) {
                                            Row(
                                                verticalAlignment = Alignment.CenterVertically,
                                                modifier = Modifier.padding(horizontal = 4.dp, vertical = 2.dp)
                                            ) {
                                                Row(
                                                    modifier = Modifier
                                                        .clip(RoundedCornerShape(12.dp))
                                                        .clickable { playerViewModel.toggleLikeCurrent() }
                                                        .padding(horizontal = 10.dp, vertical = 7.dp),
                                                    verticalAlignment = Alignment.CenterVertically
                                                ) {
                                                    Icon(
                                                        imageVector = if (isLiked) Icons.Filled.ThumbUp else Icons.Outlined.ThumbUp,
                                                        contentDescription = "Bəyən",
                                                        tint = glass.textPrimary,
                                                        modifier = Modifier.size(18.dp)
                                                    )
                                                    Spacer(modifier = Modifier.width(6.dp))
                                                    val displayLikes = if (effectiveLikes > 0) {
                                                        AzFormatters.formatLikes(effectiveLikes + if (isLiked) 1L else 0L)
                                                    } else if (isLiked) "1" else "Bəyən"
                                                    Text(
                                                        text = displayLikes,
                                                        color = glass.textPrimary,
                                                        style = MaterialTheme.typography.labelLarge
                                                    )
                                                }

                                                Box(
                                                    modifier = Modifier
                                                        .width(1.dp)
                                                        .height(20.dp)
                                                        .background(glass.textSecondary.copy(alpha = 0.32f))
                                                )

                                                Row(
                                                    modifier = Modifier
                                                        .clip(RoundedCornerShape(12.dp))
                                                        .clickable { playerViewModel.toggleDislikeLocal() }
                                                        .padding(horizontal = 10.dp, vertical = 7.dp),
                                                    verticalAlignment = Alignment.CenterVertically
                                                ) {
                                                    Icon(
                                                        imageVector = if (state.isDislikedLocally) Icons.Filled.ThumbDown else Icons.Outlined.ThumbDown,
                                                        contentDescription = "Bəyənmə",
                                                        tint = glass.textPrimary,
                                                        modifier = Modifier.size(18.dp)
                                                    )
                                                    Spacer(modifier = Modifier.width(6.dp))
                                                    val displayDislikes = when {
                                                        effectiveDislikes >= 0L -> AzFormatters.formatCompactCount(
                                                            effectiveDislikes + if (state.isDislikedLocally) 1L else 0L
                                                        )
                                                        state.isDislikedLocally -> "1"
                                                        else -> "Bəyənmə"
                                                    }
                                                    Text(
                                                        text = displayDislikes,
                                                        style = MaterialTheme.typography.labelLarge,
                                                        color = glass.textPrimary
                                                    )
                                                }
                                            }
                                        }

                                        // 2. Share Button (with ic_share_curved)
                                        if (remotePlayerConfig.buttons.showPlayerShareButton) {
                                            LiquidGlassCard(
                                                onClick = {
                                                    playerViewModel.recordCurrentShare()
                                                    val shareUrl = video.url.ifBlank { "https://www.youtube.com/watch?v=${video.id}" }
                                                    val shareIntent = Intent(Intent.ACTION_SEND).apply {
                                                        type = "text/plain"
                                                        putExtra(Intent.EXTRA_SUBJECT, video.title)
                                                        putExtra(Intent.EXTRA_TEXT, "${video.title}\n$shareUrl")
                                                    }
                                                    context.startActivity(Intent.createChooser(shareIntent, "Paylaş"))
                                                },
                                                shape = RoundedCornerShape(16.dp),
                                                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                                                modifier = Modifier.testTag("player_share_button")
                                            ) {
                                                Row(verticalAlignment = Alignment.CenterVertically) {
                                                    Icon(
                                                        painter = painterResource(id = com.example.R.drawable.ic_share_curved),
                                                        contentDescription = "Paylaş",
                                                        tint = glass.textPrimary,
                                                        modifier = Modifier.size(18.dp)
                                                    )
                                                    Spacer(modifier = Modifier.width(6.dp))
                                                    // YouTube Data API v3 does not expose public share counts; show clean label only
                                                    Text(
                                                        text = "Paylaş",
                                                        color = glass.textPrimary,
                                                        style = MaterialTheme.typography.labelLarge
                                                    )
                                                }
                                            }
                                        }

                                        // 2b. Live Chat Icon-only Button (shown ONLY when video has real Live Chat or Replay)
                                        if (liveChatState.isAvailable) {
                                            LiquidGlassCard(
                                                onClick = {
                                                    showDescriptionSheet = false
                                                    playerViewModel.openLiveChat()
                                                    showLiveChatSheet = true
                                                },
                                                shape = RoundedCornerShape(16.dp),
                                                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                                                modifier = Modifier.testTag("player_live_chat_button")
                                            ) {
                                                Icon(
                                                    painter = painterResource(id = com.example.R.drawable.ic_live_chat),
                                                    contentDescription = liveChatState.titleAz,
                                                    tint = glass.textPrimary,
                                                    modifier = Modifier.size(18.dp)
                                                )
                                            }
                                        }

                                        // 3. Save / Playlist Button (with bookmark icon)
                                        LiquidGlassCard(
                                            onClick = { showPlaylistSheet = true },
                                            shape = RoundedCornerShape(16.dp),
                                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                                            modifier = Modifier.testTag("player_playlist_button")
                                        ) {
                                            Row(verticalAlignment = Alignment.CenterVertically) {
                                                Icon(
                                                    painter = painterResource(
                                                        id = if (isSaved) com.example.R.drawable.ic_bookmark_filled
                                                             else com.example.R.drawable.ic_bookmark_outline
                                                    ),
                                                    contentDescription = if (isSaved) "Saxlandı" else "Saxla",
                                                    tint = if (isSaved) MaterialTheme.colorScheme.primary else glass.textPrimary,
                                                    modifier = Modifier.size(18.dp)
                                                )
                                                Spacer(modifier = Modifier.width(6.dp))
                                                Text(
                                                    text = if (isSaved) "Saxlandı" else "Saxla",
                                                    color = if (isSaved) MaterialTheme.colorScheme.primary else glass.textPrimary,
                                                    style = MaterialTheme.typography.labelLarge
                                                )
                                            }
                                        }

                                        // 5. Download Button
                                        if (remotePlayerConfig.buttons.showPlayerDownloadButton && remotePlayerConfig.features.downloadsEnabled) {
                                            LiquidGlassCard(
                                                onClick = { showDownloadSheet = true },
                                                shape = RoundedCornerShape(16.dp),
                                                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                                                modifier = Modifier.testTag("player_download_button")
                                            ) {
                                                Row(verticalAlignment = Alignment.CenterVertically) {
                                                    Icon(
                                                        imageVector = Icons.Filled.Download,
                                                        contentDescription = "Endir",
                                                        tint = glass.textPrimary,
                                                        modifier = Modifier.size(18.dp)
                                                    )
                                                    Spacer(modifier = Modifier.width(6.dp))
                                                    Text("Endir", color = glass.textPrimary, style = MaterialTheme.typography.labelLarge)
                                                }
                                            }
                                        }

                                        // 6. Ask AI ("Soruşun") Button
                                        LiquidGlassCard(
                                            onClick = { showAiSheet = true },
                                            shape = RoundedCornerShape(16.dp),
                                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                                            modifier = Modifier.testTag("player_ask_ai_button")
                                        ) {
                                            Row(verticalAlignment = Alignment.CenterVertically) {
                                                Icon(
                                                    painter = painterResource(id = com.example.R.drawable.ic_ask_ai_star),
                                                    contentDescription = "Soruşun",
                                                    tint = MaterialTheme.colorScheme.primary,
                                                    modifier = Modifier.size(18.dp)
                                                )
                                                Spacer(modifier = Modifier.width(6.dp))
                                                Text("Soruşun", color = glass.textPrimary, style = MaterialTheme.typography.labelLarge)
                                            }
                                        }

                                        // 7. Report ("Xəbər edin") Button — exact stepped hollow flag icon
                                        LiquidGlassCard(
                                            onClick = { showReportDialog = true },
                                            shape = RoundedCornerShape(16.dp),
                                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                                            modifier = Modifier.testTag("player_report_button")
                                        ) {
                                            Row(verticalAlignment = Alignment.CenterVertically) {
                                                Icon(
                                                    painter = painterResource(id = com.example.R.drawable.ic_report_flag),
                                                    contentDescription = "Xəbər edin",
                                                    tint = glass.textPrimary,
                                                    modifier = Modifier.size(18.dp)
                                                )
                                                Spacer(modifier = Modifier.width(6.dp))
                                                Text("Xəbər edin", color = glass.textPrimary, style = MaterialTheme.typography.labelLarge)
                                            }
                                        }
                                    }
                                }
                            } // End AnimatedVisibility (channel row + action buttons)
                        }
                    }

                    // Show YouTube-style shimmer skeleton placeholders briefly while video opens
                    if (!showInteractiveSections) {
                        item(key = "player_opening_skeleton") {
                            PlayerOpeningSkeletonSection()
                        }
                    } else {



                    // Comments Entry + Swipeable Live Chat / Live Chat Replay card (when available)
                    if (remotePlayerConfig.buttons.showPlayerCommentsSection) {
                        item(key = "player_comments_carousel") {
                            val showLiveChatCard = liveChatState.isAvailable
                            val carouselPagerState = rememberPagerState(
                                initialPage = 0,
                                pageCount = { if (showLiveChatCard) 2 else 1 }
                            )
                            val apiCommentsCount = stream?.commentCount?.takeIf { it >= 0 }
                                ?: video.commentCount.takeIf { it >= 0 }
                                ?: -1L
                            val commentsSubtitle = when {
                                apiCommentsCount >= 0 -> "${AzFormatters.formatCompactCount(apiCommentsCount)} şərh"
                                state.comments.isNotEmpty() -> "${state.comments.size}+ şərhə bax"
                                else -> "Şərhləri aç"
                            }

                            if (!showLiveChatCard) {
                                LiquidGlassCard(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .testTag("player_comments_card"),
                                    shape = RoundedCornerShape(18.dp),
                                    onClick = {
                                        playerViewModel.loadComments(video.id)
                                        showCommentsSheet = true
                                    },
                                    contentPadding = PaddingValues(12.dp)
                                ) {
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Icon(
                                            painter = painterResource(id = com.example.R.drawable.ic_comment_custom),
                                            contentDescription = "Şərhlər",
                                            tint = MaterialTheme.colorScheme.secondary,
                                            modifier = Modifier.size(22.dp)
                                        )
                                        Spacer(modifier = Modifier.width(8.dp))
                                        Column {
                                            Text(
                                                text = "Şərhlər",
                                                style = MaterialTheme.typography.titleSmall,
                                                color = glass.textPrimary
                                            )
                                            Text(
                                                text = commentsSubtitle,
                                                style = MaterialTheme.typography.bodySmall,
                                                color = glass.textSecondary
                                            )
                                        }
                                    }
                                }
                            } else {
                                HorizontalPager(
                                    state = carouselPagerState,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .testTag("player_comments_live_chat_pager")
                                ) { page ->
                                    if (page == 0) {
                                        LiquidGlassCard(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .testTag("player_comments_card"),
                                            shape = RoundedCornerShape(18.dp),
                                            onClick = {
                                                playerViewModel.loadComments(video.id)
                                                showCommentsSheet = true
                                            },
                                            contentPadding = PaddingValues(12.dp)
                                        ) {
                                            Row(
                                                modifier = Modifier.fillMaxWidth(),
                                                verticalAlignment = Alignment.CenterVertically
                                            ) {
                                                Icon(
                                                    painter = painterResource(id = com.example.R.drawable.ic_comment_custom),
                                                    contentDescription = "Şərhlər",
                                                    tint = MaterialTheme.colorScheme.secondary,
                                                    modifier = Modifier.size(22.dp)
                                                )
                                                Spacer(modifier = Modifier.width(8.dp))
                                                Column(modifier = Modifier.weight(1f)) {
                                                    Text(
                                                        text = "Şərhlər",
                                                        style = MaterialTheme.typography.titleSmall,
                                                        color = glass.textPrimary
                                                    )
                                                    Text(
                                                        text = commentsSubtitle,
                                                        style = MaterialTheme.typography.bodySmall,
                                                        color = glass.textSecondary
                                                    )
                                                }
                                                CarouselIndicatorDots(
                                                    selectedIndex = 0,
                                                    activeColor = glass.textPrimary,
                                                    inactiveColor = glass.textSecondary.copy(alpha = 0.4f)
                                                )
                                            }
                                        }
                                    } else {
                                        LiquidGlassCard(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .testTag("player_live_chat_card"),
                                            shape = RoundedCornerShape(18.dp),
                                            onClick = {
                                                showDescriptionSheet = false
                                                playerViewModel.openLiveChat()
                                                showLiveChatSheet = true
                                            },
                                            contentPadding = PaddingValues(12.dp)
                                        ) {
                                            Row(
                                                modifier = Modifier.fillMaxWidth(),
                                                verticalAlignment = Alignment.CenterVertically
                                            ) {
                                                Icon(
                                                    painter = painterResource(id = com.example.R.drawable.ic_live_chat),
                                                    contentDescription = liveChatState.titleAz,
                                                    tint = glass.textPrimary,
                                                    modifier = Modifier.size(22.dp)
                                                )
                                                Spacer(modifier = Modifier.width(8.dp))
                                                Column(modifier = Modifier.weight(1f)) {
                                                    Text(
                                                        text = liveChatState.titleAz,
                                                        style = MaterialTheme.typography.titleSmall,
                                                        color = glass.textPrimary,
                                                        maxLines = 1,
                                                        overflow = TextOverflow.Ellipsis
                                                    )
                                                    Text(
                                                        text = liveChatState.previewSubtitleAz,
                                                        style = MaterialTheme.typography.bodySmall,
                                                        color = glass.textSecondary,
                                                        maxLines = 2,
                                                        overflow = TextOverflow.Ellipsis
                                                    )
                                                }
                                                Spacer(modifier = Modifier.width(6.dp))
                                                CarouselIndicatorDots(
                                                    selectedIndex = 1,
                                                    activeColor = glass.textPrimary,
                                                    inactiveColor = glass.textSecondary.copy(alpha = 0.4f)
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }

                    // Related Videos
                    val related = stream?.relatedVideos.orEmpty()
                    if (remotePlayerConfig.buttons.showPlayerRelatedVideos && related.isNotEmpty()) {
                        val relatedShorts = related.filter { ShortsEligibilityRules.isShortVideo(it) }
                        item {
                            Text(
                                text = "Növbəti videolar",
                                style = MaterialTheme.typography.titleLarge,
                                color = glass.textPrimary,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier.padding(top = 4.dp)
                            )
                        }
                        items(related, key = { "rel_${it.id}" }) { relVideo: VideoItem ->
                            GlassCompactVideoRow(
                                video = relVideo,
                                onClick = {
                                    if (ShortsEligibilityRules.isShortVideo(relVideo)) {
                                        onOpenShortsVideo(
                                            relVideo,
                                            relatedShorts.ifEmpty { listOf(relVideo) }
                                        )
                                    } else {
                                        playerViewModel.playVideo(relVideo)
                                    }
                                },
                                onChannelClick = if (relVideo.channelUrl.isNotBlank()) {
                                    { onOpenChannel(relVideo.channelUrl) }
                                } else null
                            )
                        }
                    }
                    } // End if (showInteractiveSections)
                }

                    // Dedicated YouTube-style Description Section (slides smoothly below the video player)
                    androidx.compose.animation.AnimatedVisibility(
                        visible = showDescriptionSheet,
                        enter = slideInVertically(
                            animationSpec = spring(
                                dampingRatio = Spring.DampingRatioNoBouncy,
                                stiffness = Spring.StiffnessMediumLow
                            ),
                            initialOffsetY = { it }
                        ) + fadeIn(animationSpec = tween(150)),
                        exit = slideOutVertically(
                            animationSpec = tween(180),
                            targetOffsetY = { it }
                        ) + fadeOut(animationSpec = tween(130)),
                        modifier = Modifier.fillMaxSize()
                    ) {
                        VideoDescriptionSheet(
                            video = video,
                            stream = stream,
                            isLiked = isLiked,
                            isDislikedLocally = state.isDislikedLocally,
                            isSubscribed = isSubscribed,
                            commentsDisabled = state.commentsDisabled,
                            loadedCommentsCount = state.comments.size,
                            shareCount = 0L,
                            countryCode = countryCode,
                            trendingBadge = state.trendingBadge,
                            globalMusicRank = state.globalMusicRank,
                            onClose = { showDescriptionSheet = false },
                            onToggleSubscribe = { playerViewModel.toggleSubscribeCurrent() },
                            onOpenChannelVideos = { chUrl ->
                                showDescriptionSheet = false
                                onOpenChannelTab(chUrl, "VIDEOS")
                            },
                            onOpenChannelAbout = { chUrl ->
                                showDescriptionSheet = false
                                onOpenChannelTab(chUrl, "ABOUT")
                            },
                            onSearchHashtag = { tag ->
                                showDescriptionSheet = false
                                onSearchHashtag(tag)
                            },
                            onOpenTrendingCategory = { category ->
                                showDescriptionSheet = false
                                onOpenTrendingCategory(category)
                            },
                            onOpenGlobalMusicChart = {
                                showDescriptionSheet = false
                                onOpenGlobalMusicChart()
                            },
                            onSeekTimestampMs = { ms ->
                                playerViewModel.seekTo(ms)
                            },
                            openInstanceKey = descriptionOpenCounter,
                            onShareVideo = {
                                playerViewModel.recordCurrentShare()
                                val shareUrl = video.url.ifBlank { "https://www.youtube.com/watch?v=${video.id}" }
                                val shareIntent = Intent(Intent.ACTION_SEND).apply {
                                    type = "text/plain"
                                    putExtra(Intent.EXTRA_SUBJECT, video.title)
                                    putExtra(Intent.EXTRA_TEXT, "${video.title}\n$shareUrl")
                                }
                                context.startActivity(Intent.createChooser(shareIntent, "Paylaş"))
                            }
                        )
                    }

                    // Dedicated YouTube-style Live Chat / Live Chat Replay Panel (slides directly below the video player)
                    androidx.compose.animation.AnimatedVisibility(
                        visible = showLiveChatSheet,
                        enter = slideInVertically(
                            animationSpec = spring(
                                dampingRatio = Spring.DampingRatioNoBouncy,
                                stiffness = Spring.StiffnessMediumLow
                            ),
                            initialOffsetY = { it }
                        ) + fadeIn(animationSpec = tween(150)),
                        exit = slideOutVertically(
                            animationSpec = tween(180),
                            targetOffsetY = { it }
                        ) + fadeOut(animationSpec = tween(130)),
                        modifier = Modifier.fillMaxSize()
                    ) {
                        LiveChatSheet(
                            state = liveChatState,
                            isSignedIn = playerViewModel.isSignedInForAccountActions,
                            onSelectFilter = { playerViewModel.selectLiveChatFilter(it) },
                            onLoadMoreReplay = { playerViewModel.loadMoreLiveChatReplay() },
                            onRetry = { playerViewModel.retryLiveChat() },
                            onSendMessage = { playerViewModel.sendLiveChatMessage(it) },
                            onClearSendError = { playerViewModel.clearLiveChatSendError() },
                            onClose = {
                                showLiveChatSheet = false
                                playerViewModel.closeLiveChat()
                            }
                        )
                    }
                }
            }
            }
        }
    }

    if (showReportDialog) {
        AlertDialog(
            onDismissRequest = { showReportDialog = false },
            icon = {
                Icon(
                    painter = painterResource(id = com.example.R.drawable.ic_report_flag),
                    contentDescription = "Xəbər edin",
                    tint = glass.textPrimary,
                    modifier = Modifier.size(24.dp)
                )
            },
            title = { Text("Videoya xəbər edin") },
            text = {
                Text(
                    "Bu videoda qaydaların pozulduğunu düşünürsünüzsə, rəsmi YouTube səhifəsində şikayət göndərə bilərsiniz."
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        showReportDialog = false
                        val watchUrl = video.url.ifBlank { "https://www.youtube.com/watch?v=${video.id}" }
                        runCatching {
                            context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(watchUrl)))
                        }.onFailure {
                            android.widget.Toast.makeText(
                                context,
                                "YouTube səhifəsi açıla bilmədi",
                                android.widget.Toast.LENGTH_SHORT
                            ).show()
                        }
                    }
                ) {
                    Text("Şikayət et")
                }
            },
            dismissButton = {
                TextButton(onClick = { showReportDialog = false }) {
                    Text("Ləğv et")
                }
            }
        )
    }

    if (showQualitySheet) {
        QualityPickerSheet(
            options = state.availableQualities,
            activeLabel = state.activeQualityLabel,
            onSelect = { playerViewModel.selectQuality(it) },
            onDismiss = { showQualitySheet = false }
        )
    }

    if (showSettingsSheet) {
        PlayerSettingsSheet(
            activeQualityLabel = state.activeQualityLabel,
            activeSubtitle = state.activeSubtitle,
            subtitlesAvailableCount = stream?.subtitles?.size ?: 0,
            playbackSpeed = state.playbackSpeed,
            volume = state.volume,
            autoPlayNext = state.autoPlayNext,
            onOpenQualityPicker = { showQualitySheet = true },
            onOpenSubtitlePicker = { showSubtitlesSheet = true },
            onSelectSpeed = { playerViewModel.setPlaybackSpeed(it) },
            onChangeVolume = { playerViewModel.setVolume(it) },
            onToggleAutoPlay = { playerViewModel.toggleAutoPlayNext() },
            onDismiss = { showSettingsSheet = false }
        )
    }

    if (showSubtitlesSheet) {
        SubtitlePickerSheet(
            subtitles = stream?.subtitles.orEmpty(),
            activeSubtitle = state.activeSubtitle,
            onSelect = { playerViewModel.selectSubtitle(it) },
            onDismiss = { showSubtitlesSheet = false }
        )
    }

    if (showQueueSheet) {
        QueueBottomSheet(
            currentVideo = video,
            queueItems = state.queueItems,
            onPlayVideo = { playerViewModel.playFromQueue(it) },
            onRemoveFromQueue = { playerViewModel.removeFromQueue(it) },
            onSaveToPlaylist = { showPlaylistSheet = true },
            onDismiss = { showQueueSheet = false }
        )
    }

    if (showCommentsSheet) {
        val totalHint = stream?.commentCount?.takeIf { it >= 0L }
            ?: video.commentCount.takeIf { it >= 0L }
            ?: -1L
        CommentsBottomSheet(
            commentsState = commentsState,
            totalCountHint = totalHint,
            onSelectFilter = { playerViewModel.selectCommentFilter(it) },
            onOpenTopic = { playerViewModel.openCommentTopic(it) },
            onCloseTopic = { playerViewModel.closeCommentTopic() },
            onLoadMore = { playerViewModel.loadComments(video.id, loadMore = true) },
            onRetry = { playerViewModel.retryComments() },
            onToggleReplies = { playerViewModel.toggleCommentReplies(it) },
            onLoadMoreReplies = { playerViewModel.loadMoreCommentReplies(it) },
            onSeekTimestampMs = { ms -> playerViewModel.seekToTimestampAndPlay(ms) },
            onOpenChannel = { chUrl ->
                showCommentsSheet = false
                onOpenChannel(chUrl)
            },
            onDismiss = { showCommentsSheet = false },
            isSignedIn = playerViewModel.isSignedInForAccountActions,
            onSubmitComment = { playerViewModel.submitComment(it) },
            onStartReply = { playerViewModel.startReplyingToComment(it) },
            onCancelReply = { playerViewModel.cancelReplyingToComment() },
            onDeleteComment = { comment, parentId -> playerViewModel.deleteComment(comment, parentId) },
            onClearActionFeedback = { playerViewModel.clearCommentFeedback() }
        )
    }

    if (showPlaylistSheet) {
        PlaylistPickerSheet(
            video = video,
            playlists = playlists,
            onAddToPlaylist = { pid, v -> playerViewModel.addVideoToPlaylist(pid, v) },
            onCreatePlaylistAndAdd = { name, v -> playerViewModel.createPlaylistAndAdd(name, v) },
            onDismiss = { showPlaylistSheet = false },
            memberPlaylistIds = activePlaylistIds,
            isSyncing = isSyncingPlaylists,
            isSignedIn = playerViewModel.isSignedInForAccountActions,
            onTogglePlaylist = { pl, shouldAdd -> playerViewModel.toggleVideoInPlaylist(pl, video, shouldAdd) }
        )
    }

    if (showAiSheet) {
        AiChatBottomSheet(
            messages = state.aiChatMessages,
            isLoading = state.aiLoading,
            onSend = { prompt ->
                val videoTitle = stream?.title?.ifBlank { video.title } ?: video.title
                playerViewModel.askAiQuestion(prompt, videoTitle)
            },
            onDismiss = { showAiSheet = false }
        )
    }

    if (showDownloadSheet) {
        val sheetVideo = stream?.let {
            video.copy(
                title = it.title.ifBlank { video.title },
                channelName = it.channelName.ifBlank { video.channelName },
                durationSeconds = it.durationSeconds.takeIf { d -> d > 0L } ?: video.durationSeconds,
                thumbnailUrl = it.thumbnailUrl.ifBlank { video.thumbnailUrl },
                isShort = it.isShort || video.isShort
            )
        } ?: video
        DownloadBottomSheet(
            video = sheetVideo,
            preloadedComments = commentsState.activeComments,
            onOpenDownloads = {
                showDownloadSheet = false
                onOpenDownloads()
            },
            onDownloadStarted = { msg ->
                android.widget.Toast.makeText(context, msg, android.widget.Toast.LENGTH_SHORT).show()
            },
            onDismiss = { showDownloadSheet = false }
        )
    }
}

@OptIn(UnstableApi::class)
private fun createTexturePlayerView(context: Context): PlayerView {
    return runCatching {
        LayoutInflater.from(context).inflate(
            com.example.R.layout.view_exo_texture_player,
            null,
            false
        ) as PlayerView
    }.getOrElse {
        PlayerView(context)
    }
}

internal fun computeFoldablePlayerHeightDp(
    maxWidthDp: Float,
    maxPlayerHeightDp: Float,
    aspectRatio: Float,
    shouldFold: Boolean
): Float {
    val safeAspect = aspectRatio.coerceIn(0.5f, 2.5f)
    val expandedHeight = (maxWidthDp / safeAspect).coerceAtMost(maxPlayerHeightDp)
    val compactHeight = (maxWidthDp / (16f / 9f)).coerceAtMost(maxPlayerHeightDp)
    val isFoldable = safeAspect < 1.55f
    return if (shouldFold && isFoldable && expandedHeight > compactHeight) {
        compactHeight
    } else {
        expandedHeight
    }
}

/**
 * Lightweight YouTube-style opening skeleton shown briefly right below the video title
 * while playback starts immediately at the top. Uses a single infinite shimmer transition
 * so rendering stays smooth at 60fps.
 */
@Composable
private fun PlayerOpeningSkeletonSection() {
    val glass = LocalLiquidGlassColors.current
    val baseColor = if (glass.isDark) Color.White.copy(alpha = 0.08f) else Color(0xFFE9EDF3)
    val highlightColor = if (glass.isDark) Color.White.copy(alpha = 0.16f) else Color(0xFFF6F8FC)

    val transition = rememberInfiniteTransition(label = "player_skeleton_shimmer")
    val shimmerAlpha by transition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 760, easing = LinearEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "player_skeleton_alpha"
    )
    val fill = androidx.compose.ui.graphics.lerp(baseColor, highlightColor, shimmerAlpha)

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("player_opening_skeleton"),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // Frameless channel row skeleton
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 2.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(36.dp)
                    .clip(CircleShape)
                    .background(fill)
            )
            Spacer(modifier = Modifier.width(10.dp))
            Row(
                modifier = Modifier.weight(1f),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Box(
                    modifier = Modifier
                        .width(120.dp)
                        .height(14.dp)
                        .clip(RoundedCornerShape(6.dp))
                        .background(fill)
                )
                Box(
                    modifier = Modifier
                        .width(38.dp)
                        .height(11.dp)
                        .clip(RoundedCornerShape(5.dp))
                        .background(fill)
                )
            }
            Box(
                modifier = Modifier
                    .width(86.dp)
                    .height(34.dp)
                    .clip(RoundedCornerShape(17.dp))
                    .background(fill)
            )
        }

        // Action pills row skeleton (Like/Dislike, Share, Save, Download)
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Box(
                modifier = Modifier
                    .width(126.dp)
                    .height(36.dp)
                    .clip(RoundedCornerShape(18.dp))
                    .background(fill)
            )
            Box(
                modifier = Modifier
                    .width(86.dp)
                    .height(36.dp)
                    .clip(RoundedCornerShape(18.dp))
                    .background(fill)
            )
            Box(
                modifier = Modifier
                    .width(82.dp)
                    .height(36.dp)
                    .clip(RoundedCornerShape(18.dp))
                    .background(fill)
            )
            Box(
                modifier = Modifier
                    .width(74.dp)
                    .height(36.dp)
                    .clip(RoundedCornerShape(18.dp))
                    .background(fill)
            )
        }

        // Comments card skeleton
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(18.dp))
                .background(fill.copy(alpha = fill.alpha * 0.55f))
                .padding(12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(28.dp)
                    .clip(CircleShape)
                    .background(fill)
            )
            Spacer(modifier = Modifier.width(10.dp))
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Box(
                    modifier = Modifier
                        .width(80.dp)
                        .height(13.dp)
                        .clip(RoundedCornerShape(5.dp))
                        .background(fill)
                )
                Box(
                    modifier = Modifier
                        .width(170.dp)
                        .height(11.dp)
                        .clip(RoundedCornerShape(5.dp))
                        .background(fill)
                )
            }
        }

        // Related video skeleton
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .aspectRatio(16f / 9f)
                    .clip(RoundedCornerShape(16.dp))
                    .background(fill)
            )
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    modifier = Modifier
                        .size(36.dp)
                        .clip(CircleShape)
                        .background(fill)
                )
                Spacer(modifier = Modifier.width(10.dp))
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth(0.78f)
                            .height(13.dp)
                            .clip(RoundedCornerShape(5.dp))
                            .background(fill)
                    )
                    Box(
                        modifier = Modifier
                            .fillMaxWidth(0.46f)
                            .height(11.dp)
                            .clip(RoundedCornerShape(5.dp))
                            .background(fill)
                    )
                }
            }
        }
    }
}

@Composable
private fun CarouselIndicatorDots(
    selectedIndex: Int,
    activeColor: Color,
    inactiveColor: Color,
    count: Int = 2
) {
    Row(
        horizontalArrangement = Arrangement.spacedBy(4.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        repeat(count) { idx ->
            val isSelected = idx == selectedIndex
            Box(
                modifier = Modifier
                    .width(if (isSelected) 12.dp else 6.dp)
                    .height(6.dp)
                    .clip(CircleShape)
                    .background(if (isSelected) activeColor else inactiveColor)
            )
        }
    }
}
