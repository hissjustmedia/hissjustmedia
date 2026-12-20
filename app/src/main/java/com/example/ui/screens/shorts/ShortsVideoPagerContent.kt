package com.example.ui.screens.shorts

import android.view.ViewGroup
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.pager.VerticalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.ThumbUp
import androidx.compose.material.icons.outlined.ThumbUp
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.ui.AspectRatioFrameLayout
import androidx.media3.ui.PlayerView
import coil.compose.AsyncImage
import com.example.R
import com.example.data.model.AzFormatters
import com.example.data.model.VideoItem
import com.example.ui.components.ChannelBadgeIcon
import com.example.ui.components.CupertinoActivityIndicator
import com.example.ui.components.LiquidGlassButton
import com.example.ui.components.LiquidGlassIconButton
import com.example.ui.components.joinWithSmallDots
import com.example.ui.icons.automirrored.filled.Comment
import com.example.ui.icons.filled.MusicNote
import com.example.ui.icons.filled.Pause
import com.example.ui.icons.filled.ThumbDown
import com.example.ui.icons.outlined.ThumbDown
import com.example.ui.theme.CrimsonCoral
import com.example.ui.theme.LocalAppStrings
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

/**
 * Computes polite Azerbaijani label for Shorts action rail buttons following exact user rules:
 * - Like hidden from YouTube Studio (`likeCount < 0` or `0` without user like): "Bəyənin"
 * - Dislike: `0` -> "Bəyənməyin"; `>= 1` -> count only (hides "Bəyənməyin")
 * - Comments: `0` -> "Şərhlər"; `> 0` -> count only (replaces "Şərhlər")
 * - Save: `0` -> "Yadda saxlayın"; `> 0` -> count only (replaces "Yadda saxlayın")
 */
internal object ShortsActionLabelFormatter {
    fun likeLabel(likeCount: Long, isLiked: Boolean): String = when {
        likeCount > 0L -> AzFormatters.formatLikes(likeCount + if (isLiked) 1L else 0L)
        likeCount == 0L && isLiked -> "1"
        else -> "Bəyənin"
    }

    fun dislikeLabel(dislikeCount: Long, isDisliked: Boolean): String {
        val total = (if (dislikeCount >= 0L) dislikeCount else 0L) + if (isDisliked) 1L else 0L
        return if (total >= 1L) AzFormatters.formatCompactCount(total) else "Bəyənməyin"
    }

    fun commentLabel(commentCount: Long): String =
        if (commentCount > 0L) AzFormatters.formatCompactCount(commentCount) else "Şərhlər"

    fun saveLabel(saveCount: Int): String =
        if (saveCount > 0) AzFormatters.formatCompactCount(saveCount.toLong()) else "Yadda saxlayın"

    // YouTube API does not expose public share counts; never show local tap counts as global shares.
    fun shareLabel(@Suppress("UNUSED_PARAMETER") shareCount: Long): String = "Paylaşın"
}

@androidx.annotation.OptIn(UnstableApi::class)
@Composable
fun ShortsVideoPagerContent(
    videos: List<VideoItem>,
    initialPage: Int,
    pendingScrollIndex: Int,
    scrollTriggerNonce: Long,
    hasMore: Boolean,
    isLoadingMore: Boolean,
    shouldPlayShorts: Boolean,
    activeVideoAspectRatio: Float?,
    isActiveBuffering: Boolean,
    isActivePlaying: Boolean,
    activeError: String?,
    likedIds: Set<String>,
    dislikedIds: Set<String>,
    savedVideoIds: Set<String>,
    savedVideoCounts: Map<String, Int> = emptyMap(),
    shareCounts: Map<String, Long>,
    shortsPlayer: ExoPlayer,
    bottomContentPadding: Dp,
    pagerTag: String,
    showStandaloneHeader: Boolean,
    onBack: (() -> Unit)?,
    onPageSelected: (Int) -> Unit,
    onLoadMore: () -> Unit,
    onRegisterAdvanceCallback: ((() -> Unit)?) -> Unit,
    onExplicitStartShort: () -> Unit,
    onEnableVisibility: () -> Unit,
    onTogglePlayPause: () -> Unit,
    onRetryActive: () -> Unit,
    onOpenChannel: (String) -> Unit,
    onToggleLike: (VideoItem) -> Unit,
    onDoubleTapLike: (VideoItem) -> Unit = onToggleLike,
    onToggleDislike: (VideoItem) -> Unit,
    onOpenComments: (VideoItem) -> Unit,
    onOpenPlaylistPicker: (VideoItem) -> Unit,
    onOpenShareSheet: (VideoItem) -> Unit,
    onOpenSoundTrends: (VideoItem) -> Unit = {},
    modifier: Modifier = Modifier
) {
    val strings = LocalAppStrings.current
    val scope = rememberCoroutineScope()

    val safeInitialPage = initialPage.coerceIn(0, (videos.size - 1).coerceAtLeast(0))
    val pagerState = rememberPagerState(
        initialPage = safeInitialPage,
        pageCount = { videos.size }
    )
    val latestVideosSize by rememberUpdatedState(videos.size)
    val latestHasMore by rememberUpdatedState(hasMore)
    val latestIsLoadingMore by rememberUpdatedState(isLoadingMore)

    LaunchedEffect(pagerState.currentPage, videos.size, shouldPlayShorts) {
        if (videos.isNotEmpty() && pagerState.currentPage in videos.indices) {
            onPageSelected(pagerState.currentPage)
        }
    }

    LaunchedEffect(scrollTriggerNonce, pendingScrollIndex, videos.size) {
        if (scrollTriggerNonce > 0L && pendingScrollIndex in videos.indices) {
            if (pagerState.currentPage != pendingScrollIndex) {
                pagerState.scrollToPage(pendingScrollIndex)
            }
            onPageSelected(pendingScrollIndex)
        }
    }

    DisposableEffect(pagerState) {
        onRegisterAdvanceCallback {
            val nextIdx = pagerState.currentPage + 1
            if (nextIdx < latestVideosSize) {
                scope.launch { pagerState.animateScrollToPage(nextIdx) }
            } else if (latestHasMore && !latestIsLoadingMore) {
                onLoadMore()
            }
        }
        onDispose {
            onRegisterAdvanceCallback(null)
        }
    }

    VerticalPager(
        state = pagerState,
        modifier = modifier
            .fillMaxSize()
            .testTag(pagerTag),
        beyondViewportPageCount = 1
    ) { pageIndex ->
        val video = videos[pageIndex]
        val isCurrent = pageIndex == pagerState.currentPage

        val heartScale = remember(video.id) { Animatable(0f) }
        val heartAlpha = remember(video.id) { Animatable(0f) }
        var heartOffset by remember(video.id) { mutableStateOf<Offset?>(null) }

        val triggerHeartBurst: (Offset) -> Unit = { tapOffset ->
            heartOffset = tapOffset
            scope.launch {
                heartScale.snapTo(0.4f)
                heartAlpha.snapTo(1f)
                launch {
                    heartScale.animateTo(
                        targetValue = 1.25f,
                        animationSpec = spring(
                            dampingRatio = Spring.DampingRatioMediumBouncy,
                            stiffness = Spring.StiffnessMedium
                        )
                    )
                }
                heartAlpha.animateTo(
                    targetValue = 0f,
                    animationSpec = tween(durationMillis = 620, delayMillis = 120)
                )
                heartOffset = null
            }
        }

        BoxWithConstraints(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Black),
            contentAlignment = Alignment.Center
        ) {
            val containerRatio = if (maxHeight > 0.dp) maxWidth / maxHeight else (9f / 16f)
            val isWideContainer = containerRatio > 0.65f
            val effectiveAspect = ((if (isCurrent) activeVideoAspectRatio else null)
                ?: video.aspectRatio)?.takeIf { it > 0.1f } ?: (9f / 16f)
            val shortAspect = effectiveAspect.coerceIn(0.45f, 1.8f)

            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .pointerInput(video.id, isCurrent, shouldPlayShorts) {
                        detectTapGestures(
                            onTap = {
                                if (isCurrent) {
                                    if (!shouldPlayShorts) {
                                        onExplicitStartShort()
                                        onEnableVisibility()
                                    } else {
                                        onTogglePlayPause()
                                    }
                                }
                            },
                            onDoubleTap = { offset ->
                                onDoubleTapLike(video)
                                triggerHeartBurst(offset)
                            }
                        )
                    }
                    .testTag("shorts_video_surface_${video.id}"),
                contentAlignment = Alignment.Center
            ) {
                val targetResizeMode = if (isWideContainer || effectiveAspect >= 0.78f) {
                    AspectRatioFrameLayout.RESIZE_MODE_FIT
                } else {
                    AspectRatioFrameLayout.RESIZE_MODE_ZOOM
                }
                val thumbnailModifier = when {
                    isWideContainer -> Modifier
                        .fillMaxHeight()
                        .aspectRatio(shortAspect, matchHeightConstraintsFirst = true)
                    effectiveAspect >= 0.78f -> Modifier
                        .fillMaxWidth()
                        .aspectRatio(shortAspect)
                    else -> Modifier.fillMaxSize()
                }
                AsyncImage(
                    model = video.thumbnailUrl,
                    contentDescription = video.title,
                    contentScale = if (isWideContainer || effectiveAspect >= 0.78f) ContentScale.Fit else ContentScale.Crop,
                    modifier = thumbnailModifier
                )

                if (isCurrent && shouldPlayShorts) {
                    AndroidView(
                        factory = { ctx ->
                            PlayerView(ctx).apply {
                                useController = false
                                setShowBuffering(PlayerView.SHOW_BUFFERING_NEVER)
                                resizeMode = targetResizeMode
                                keepScreenOn = true
                                layoutParams = ViewGroup.LayoutParams(
                                    ViewGroup.LayoutParams.MATCH_PARENT,
                                    ViewGroup.LayoutParams.MATCH_PARENT
                                )
                                player = shortsPlayer
                            }
                        },
                        update = { pv ->
                            if (pv.resizeMode != targetResizeMode) {
                                pv.resizeMode = targetResizeMode
                            }
                            if (pv.player !== shortsPlayer) {
                                pv.player = shortsPlayer
                            }
                        },
                        onRelease = { pv ->
                            pv.player = null
                        },
                        modifier = Modifier.fillMaxSize()
                    )

                    if (isActiveBuffering) {
                        CupertinoActivityIndicator(
                            size = 38.dp,
                            color = Color(0xFFC7C7CC),
                            modifier = Modifier.align(Alignment.Center)
                        )
                    } else if (activeError != null) {
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            modifier = Modifier
                                .align(Alignment.Center)
                                .padding(horizontal = 24.dp)
                        ) {
                            Text(
                                text = activeError,
                                color = Color.White,
                                style = MaterialTheme.typography.bodyMedium
                            )
                            Spacer(modifier = Modifier.height(10.dp))
                            LiquidGlassButton(
                                onClick = onRetryActive,
                                isAccent = true
                            ) {
                                Text(strings.retry, color = Color.White)
                            }
                        }
                    } else if (!isActivePlaying) {
                        Box(
                            modifier = Modifier
                                .size(64.dp)
                                .clip(CircleShape)
                                .background(Color.Black.copy(alpha = 0.5f))
                                .align(Alignment.Center),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Filled.PlayArrow,
                                contentDescription = strings.play,
                                tint = Color.White,
                                modifier = Modifier.size(36.dp)
                            )
                        }
                    }
                }

                // Double-tap animated heart burst feedback
                heartOffset?.let { pos ->
                    val halfSizePx = with(LocalDensity.current) { 46.dp.toPx() }
                    Box(
                        modifier = Modifier
                            .align(Alignment.TopStart)
                            .offset {
                                IntOffset(
                                    (pos.x - halfSizePx).roundToInt(),
                                    (pos.y - halfSizePx).roundToInt()
                                )
                            }
                            .size(92.dp)
                            .graphicsLayer {
                                scaleX = heartScale.value
                                scaleY = heartScale.value
                                alpha = heartAlpha.value
                            }
                            .testTag("shorts_double_tap_heart"),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Favorite,
                            contentDescription = "Bəyənildi",
                            tint = CrimsonCoral,
                            modifier = Modifier.size(80.dp)
                        )
                    }
                }
            }

            // Subtle bottom gradient for clean readability of metadata and boxless action rail
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .fillMaxHeight(0.42f)
                    .heightIn(min = 240.dp, max = 380.dp)
                    .align(Alignment.BottomCenter)
                    .background(
                        Brush.verticalGradient(
                            listOf(Color.Transparent, Color.Black.copy(alpha = 0.85f))
                        )
                    )
            )

            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .statusBarsPadding()
                    .navigationBarsPadding()
                    .windowInsetsPadding(WindowInsets.displayCutout.only(WindowInsetsSides.Horizontal))
                    .padding(bottom = bottomContentPadding)
            ) {
                if (showStandaloneHeader) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 10.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            if (onBack != null) {
                                LiquidGlassIconButton(
                                    onClick = onBack,
                                    size = 48.dp,
                                    containerColor = Color.Black.copy(alpha = 0.45f),
                                    modifier = Modifier.testTag("shorts_player_back_button")
                                ) {
                                    Icon(
                                        imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                                        contentDescription = strings.back,
                                        tint = Color.White
                                    )
                                }
                                Spacer(modifier = Modifier.width(10.dp))
                            }
                            Text(
                                text = strings.shortsTitle,
                                style = MaterialTheme.typography.headlineSmall,
                                color = Color.White,
                                fontWeight = FontWeight.Bold
                            )
                        }
                        if (isCurrent && isActivePlaying) {
                            LiquidGlassIconButton(
                                onClick = onTogglePlayPause,
                                size = 42.dp,
                                containerColor = Color.Black.copy(alpha = 0.45f)
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.Pause,
                                    contentDescription = strings.pause,
                                    tint = Color.White
                                )
                            }
                        }
                    }
                } else {
                    Spacer(modifier = Modifier.height(52.dp))
                }

                BoxWithConstraints(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                ) {
                    val availableHeight = maxHeight
                    val actionSpacing = when {
                        availableHeight >= 520.dp -> 12.dp
                        availableHeight >= 460.dp -> 8.dp
                        else -> 4.dp
                    }
                    val actionIconSize = when {
                        availableHeight >= 500.dp -> 28.dp
                        availableHeight >= 430.dp -> 25.dp
                        else -> 22.dp
                    }

                    Row(
                        modifier = Modifier
                            .align(Alignment.BottomCenter)
                            .fillMaxWidth()
                            .padding(start = 16.dp, end = 10.dp, bottom = 10.dp),
                        verticalAlignment = Alignment.Bottom,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Column(
                            modifier = Modifier
                                .weight(1f)
                                .padding(bottom = 2.dp)
                                .testTag("shorts_metadata_column")
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier.clickable {
                                    if (video.channelUrl.isNotBlank()) onOpenChannel(video.channelUrl)
                                }
                            ) {
                                AsyncImage(
                                    model = video.channelAvatarUrl.ifBlank { video.thumbnailUrl },
                                    contentDescription = video.channelName,
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier
                                        .size(38.dp)
                                        .clip(CircleShape)
                                        .border(1.dp, Color.White.copy(alpha = 0.6f), CircleShape)
                                )
                                Spacer(modifier = Modifier.width(10.dp))
                                Text(
                                    text = video.channelName,
                                    style = MaterialTheme.typography.titleMedium.copy(
                                        shadow = Shadow(
                                            color = Color.Black.copy(alpha = 0.7f),
                                            offset = Offset(0f, 1.5f),
                                            blurRadius = 4f
                                        )
                                    ),
                                    color = Color.White,
                                    fontWeight = FontWeight.Bold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f, fill = false)
                                )
                                ChannelBadgeIcon(
                                    isOfficialArtistChannel = video.isOfficialArtistChannel,
                                    isVerified = video.isVerified,
                                    size = 15.dp,
                                    forceDarkBackground = true
                                )
                            }

                            Spacer(modifier = Modifier.height(8.dp))

                            Text(
                                text = video.title,
                                style = MaterialTheme.typography.bodyMedium.copy(
                                    shadow = Shadow(
                                        color = Color.Black.copy(alpha = 0.7f),
                                        offset = Offset(0f, 1f),
                                        blurRadius = 3f
                                    )
                                ),
                                color = Color.White,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis
                            )

                            Spacer(modifier = Modifier.height(8.dp))

                            Row(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(50))
                                    .background(Color.Black.copy(alpha = 0.35f))
                                    .border(1.dp, Color.White.copy(alpha = 0.25f), RoundedCornerShape(50))
                                    .clickable { onOpenSoundTrends(video) }
                                    .padding(horizontal = 10.dp, vertical = 5.dp)
                                    .testTag("shorts_original_audio_pill"),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.MusicNote,
                                    contentDescription = null,
                                    tint = Color.White,
                                    modifier = Modifier.size(14.dp)
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                val audioLabel = if (video.soundTitle.isNotBlank()) {
                                    video.soundTitle
                                } else {
                                    joinWithSmallDots(listOf(strings.originalAudio, video.channelName)).toString()
                                }
                                Text(
                                    text = audioLabel,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = Color.White,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f, fill = false)
                                )
                            }
                        }

                        // Clean boxless Right-Side Action Rail (Like, Dislike, Comment, Save, Share + 1:1 Sound Square)
                        Box(
                            modifier = Modifier.fillMaxHeight(),
                            contentAlignment = Alignment.BottomCenter
                        ) {
                            Column(
                                modifier = Modifier
                                    .widthIn(min = 60.dp, max = 92.dp)
                                    .verticalScroll(rememberScrollState()),
                                verticalArrangement = Arrangement.spacedBy(actionSpacing),
                                horizontalAlignment = Alignment.CenterHorizontally
                            ) {
                                val isLiked = likedIds.contains(video.id)
                                val isDisliked = dislikedIds.contains(video.id)
                                val isShortSaved = savedVideoIds.contains(video.id)
                                val saveCount = savedVideoCounts[video.id] ?: if (isShortSaved) 1 else 0
                                val shortShares = shareCounts[video.id] ?: 0L

                                // 1. Bəyənin (Like)
                                ShortsBoxlessActionItem(
                                    icon = if (isLiked) Icons.Filled.ThumbUp else Icons.Outlined.ThumbUp,
                                    label = ShortsActionLabelFormatter.likeLabel(video.likeCount, isLiked),
                                    tint = if (isLiked) CrimsonCoral else Color.White,
                                    onClick = { onToggleLike(video) },
                                    tag = "shorts_like_${video.id}",
                                    iconSize = actionIconSize
                                )

                                // 2. Bəyənməyin (Dislike)
                                ShortsBoxlessActionItem(
                                    icon = if (isDisliked) Icons.Filled.ThumbDown else Icons.Outlined.ThumbDown,
                                    label = ShortsActionLabelFormatter.dislikeLabel(video.dislikeCount, isDisliked),
                                    tint = if (isDisliked) MaterialTheme.colorScheme.error else Color.White,
                                    onClick = { onToggleDislike(video) },
                                    tag = "shorts_dislike_${video.id}",
                                    iconSize = actionIconSize
                                )

                                // 3. Şərhlər (Comments)
                                ShortsBoxlessActionItem(
                                    painter = painterResource(id = R.drawable.ic_comment_custom),
                                    label = ShortsActionLabelFormatter.commentLabel(video.commentCount),
                                    tint = Color.White,
                                    onClick = { onOpenComments(video) },
                                    tag = "shorts_comment_${video.id}",
                                    iconSize = actionIconSize
                                )

                                // 4. Yadda saxlayın (Save)
                                ShortsBoxlessActionItem(
                                    painter = painterResource(
                                        id = if (isShortSaved) R.drawable.ic_bookmark_filled
                                        else R.drawable.ic_bookmark_outline
                                    ),
                                    label = ShortsActionLabelFormatter.saveLabel(saveCount),
                                    tint = if (isShortSaved) CrimsonCoral else Color.White,
                                    onClick = { onOpenPlaylistPicker(video) },
                                    tag = "shorts_playlist_${video.id}",
                                    iconSize = actionIconSize
                                )

                                // 5. Paylaşın (Share sheet containing Download & Ask)
                                ShortsBoxlessActionItem(
                                    painter = painterResource(id = R.drawable.ic_share_curved),
                                    label = ShortsActionLabelFormatter.shareLabel(shortShares),
                                    tint = Color.White,
                                    onClick = { onOpenShareSheet(video) },
                                    tag = "shorts_share_${video.id}",
                                    iconSize = actionIconSize
                                )

                                Spacer(modifier = Modifier.height(2.dp))

                                // 6. 1:1 Sound Artwork Square (Original owner avatar or remixed video/track cover)
                                val soundImageUrl = if (video.isRemixedSound && video.soundArtworkUrl.isNotBlank()) {
                                    video.soundArtworkUrl
                                } else {
                                    video.soundOwnerAvatarUrl.ifBlank {
                                        video.channelAvatarUrl.ifBlank { video.thumbnailUrl }
                                    }
                                }
                                Box(
                                    modifier = Modifier
                                        .minimumInteractiveComponentSize()
                                        .size(44.dp)
                                        .shadow(
                                            elevation = 6.dp,
                                            shape = RoundedCornerShape(8.dp),
                                            ambientColor = Color.Black.copy(alpha = 0.55f),
                                            spotColor = Color.Black.copy(alpha = 0.55f)
                                        )
                                        .clip(RoundedCornerShape(8.dp))
                                        .background(Color(0xFF1F2230))
                                        .border(1.5.dp, Color.White.copy(alpha = 0.9f), RoundedCornerShape(8.dp))
                                        .clickable { onOpenSoundTrends(video) }
                                        .testTag("shorts_sound_artwork_${video.id}"),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(
                                        imageVector = Icons.Filled.MusicNote,
                                        contentDescription = null,
                                        tint = Color.White.copy(alpha = 0.7f),
                                        modifier = Modifier.size(18.dp)
                                    )
                                    if (soundImageUrl.isNotBlank()) {
                                        AsyncImage(
                                            model = soundImageUrl,
                                            contentDescription = if (video.isRemixedSound) "Remiks səsinin üz qabığı" else "Orijinal səs sahibi",
                                            contentScale = ContentScale.Crop,
                                            modifier = Modifier.fillMaxSize()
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
private fun ShortsBoxlessActionItem(
    label: String,
    tint: Color,
    onClick: () -> Unit,
    tag: String,
    iconSize: Dp = 28.dp,
    icon: ImageVector? = null,
    painter: Painter? = null
) {
    val interactionSource = remember { MutableInteractionSource() }
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier
            .minimumInteractiveComponentSize()
            .clip(RoundedCornerShape(12.dp))
            .clickable(
                interactionSource = interactionSource,
                indication = ripple(bounded = false, radius = 26.dp, color = Color.White),
                onClick = onClick
            )
            .padding(horizontal = 4.dp, vertical = 2.dp)
            .testTag(tag)
    ) {
        // Subtle dark offset icon beneath creates crisp shadow readability directly over bright video frames
        Box(contentAlignment = Alignment.Center) {
            if (painter != null) {
                Icon(
                    painter = painter,
                    contentDescription = null,
                    tint = Color.Black.copy(alpha = 0.45f),
                    modifier = Modifier
                        .size(iconSize)
                        .offset(y = 1.5.dp)
                )
                Icon(
                    painter = painter,
                    contentDescription = label,
                    tint = tint,
                    modifier = Modifier.size(iconSize)
                )
            } else if (icon != null) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = Color.Black.copy(alpha = 0.45f),
                    modifier = Modifier
                        .size(iconSize)
                        .offset(y = 1.5.dp)
                )
                Icon(
                    imageVector = icon,
                    contentDescription = label,
                    tint = tint,
                    modifier = Modifier.size(iconSize)
                )
            }
        }
        Spacer(modifier = Modifier.height(3.dp))
        Text(
            text = label,
            style = TextStyle(
                fontSize = 11.5.sp,
                fontWeight = FontWeight.Medium,
                color = Color.White,
                shadow = Shadow(
                    color = Color.Black.copy(alpha = 0.78f),
                    offset = Offset(0f, 1.5f),
                    blurRadius = 4f
                )
            ),
            maxLines = 1,
            softWrap = false,
            overflow = TextOverflow.Ellipsis
        )
    }
}
