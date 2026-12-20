package com.example.ui.player

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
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
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import com.example.ui.icons.automirrored.filled.QueueMusic
import com.example.ui.icons.filled.ClosedCaption
import com.example.ui.icons.filled.Fullscreen
import com.example.ui.icons.filled.FullscreenExit
import androidx.compose.material.icons.filled.KeyboardArrowDown
import com.example.ui.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Settings
import com.example.ui.icons.filled.SkipNext
import com.example.ui.icons.filled.SkipPrevious
import com.example.ui.icons.outlined.ClosedCaption
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.model.AzFormatters
import kotlin.math.abs
import kotlin.math.roundToInt

val YouTubeScrubberRed = Color(0xFFFF0000)

/**
 * YouTube-style thin red animated progress bar with buffered indicator, smooth thumb expansion
 * while scrubbing, and responsive tap + horizontal drag seeking.
 */
@Composable
fun YouTubeThinProgressBar(
    progress: Float,
    bufferedFraction: Float,
    isLive: Boolean,
    onSeekFraction: (Float) -> Unit,
    onScrubStateChanged: (isScrubbing: Boolean, previewFraction: Float) -> Unit,
    modifier: Modifier = Modifier
) {
    val clampedProgress = if (isLive) 1f else progress.coerceIn(0f, 1f)
    val clampedBuffer = if (isLive) 1f else bufferedFraction.coerceIn(0f, 1f)

    var isDragging by remember { mutableStateOf(false) }
    var dragFraction by remember { mutableFloatStateOf(clampedProgress) }

    val targetFraction = if (isDragging) dragFraction else clampedProgress
    val animatedFraction by animateFloatAsState(
        targetValue = targetFraction,
        animationSpec = if (isDragging) tween(durationMillis = 0) else tween(durationMillis = 220, easing = FastOutSlowInEasing),
        label = "yt_progress_fraction"
    )
    val animatedBuffer by animateFloatAsState(
        targetValue = clampedBuffer,
        animationSpec = tween(durationMillis = 300),
        label = "yt_buffer_fraction"
    )
    val trackHeight by animateDpAsState(
        targetValue = if (isDragging) 4.dp else 2.5.dp,
        animationSpec = spring(stiffness = Spring.StiffnessMedium),
        label = "yt_track_height"
    )
    val thumbRadius by animateDpAsState(
        targetValue = if (isDragging) 7.5.dp else 5.dp,
        animationSpec = spring(dampingRatio = Spring.DampingRatioMediumBouncy, stiffness = Spring.StiffnessMedium),
        label = "yt_thumb_radius"
    )

    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(24.dp)
            .pointerInput(isLive) {
                if (isLive) return@pointerInput
                detectTapGestures { offset ->
                    val w = size.width.toFloat().coerceAtLeast(1f)
                    val frac = (offset.x / w).coerceIn(0f, 1f)
                    onSeekFraction(frac)
                }
            }
            .pointerInput(isLive) {
                if (isLive) return@pointerInput
                detectHorizontalDragGestures(
                    onDragStart = { offset ->
                        val w = size.width.toFloat().coerceAtLeast(1f)
                        dragFraction = (offset.x / w).coerceIn(0f, 1f)
                        isDragging = true
                        onScrubStateChanged(true, dragFraction)
                    },
                    onHorizontalDrag = { change, _ ->
                        change.consume()
                        val w = size.width.toFloat().coerceAtLeast(1f)
                        dragFraction = (change.position.x / w).coerceIn(0f, 1f)
                        onScrubStateChanged(true, dragFraction)
                    },
                    onDragEnd = {
                        val finalFrac = dragFraction
                        isDragging = false
                        onScrubStateChanged(false, finalFrac)
                        onSeekFraction(finalFrac)
                    },
                    onDragCancel = {
                        isDragging = false
                        onScrubStateChanged(false, clampedProgress)
                    }
                )
            }
            .testTag("player_scrubber")
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val trackH = trackHeight.toPx()
            val radiusPx = thumbRadius.toPx()
            // Position track close to the bottom edge like YouTube's docked red bar
            val centerY = size.height - maxOf(radiusPx, 5.dp.toPx())
            val topY = centerY - trackH / 2f
            val corner = CornerRadius(trackH / 2f, trackH / 2f)

            // Background track
            drawRoundRect(
                color = Color.White.copy(alpha = 0.28f),
                topLeft = Offset(0f, topY),
                size = Size(size.width, trackH),
                cornerRadius = corner
            )

            // Buffered track
            val bufWidth = (size.width * animatedBuffer).coerceIn(0f, size.width)
            if (bufWidth > 0f) {
                drawRoundRect(
                    color = Color.White.copy(alpha = 0.52f),
                    topLeft = Offset(0f, topY),
                    size = Size(bufWidth, trackH),
                    cornerRadius = corner
                )
            }

            // Played YouTube red track
            val playedWidth = (size.width * animatedFraction).coerceIn(0f, size.width)
            if (playedWidth > 0f) {
                drawRoundRect(
                    color = YouTubeScrubberRed,
                    topLeft = Offset(0f, topY),
                    size = Size(playedWidth, trackH),
                    cornerRadius = corner
                )
            }

            // Red thumb dot (with subtle glow halo while dragging)
            val thumbX = playedWidth.coerceIn(radiusPx, (size.width - radiusPx).coerceAtLeast(radiusPx))
            if (isDragging) {
                drawCircle(
                    color = YouTubeScrubberRed.copy(alpha = 0.28f),
                    radius = radiusPx * 1.75f,
                    center = Offset(thumbX, centerY)
                )
            }
            drawCircle(
                color = YouTubeScrubberRed,
                radius = radiusPx,
                center = Offset(thumbX, centerY)
            )
        }
    }
}

/**
 * Slim bottom red hairline displayed when controls are hidden while playing.
 */
@Composable
fun HiddenControlsRedHairline(
    progress: Float,
    bufferedFraction: Float,
    isLive: Boolean,
    modifier: Modifier = Modifier
) {
    val targetProgress = if (isLive) 1f else progress.coerceIn(0f, 1f)
    val targetBuffer = if (isLive) 1f else bufferedFraction.coerceIn(0f, 1f)

    val animatedProgress by animateFloatAsState(
        targetValue = targetProgress,
        animationSpec = tween(durationMillis = 220),
        label = "hidden_red_progress"
    )
    Canvas(
        modifier = modifier
            .fillMaxWidth()
            .height(2.5.dp)
    ) {
        drawRect(color = Color.White.copy(alpha = 0.22f))
        val bufW = (size.width * targetBuffer).coerceIn(0f, size.width)
        if (bufW > 0f) {
            drawRect(
                color = Color.White.copy(alpha = 0.42f),
                size = Size(bufW, size.height)
            )
        }
        val playW = (size.width * animatedProgress).coerceIn(0f, size.width)
        if (playW > 0f) {
            drawRect(
                color = YouTubeScrubberRed,
                size = Size(playW, size.height)
            )
        }
    }
}

/**
 * YouTube-style Autoplay pill toggle in top bar: compact track with sliding Play/Pause circular thumb.
 */
@Composable
fun YouTubeAutoplayPill(
    enabled: Boolean,
    onToggle: () -> Unit,
    modifier: Modifier = Modifier
) {
    val trackColor by animateColorAsState(
        targetValue = if (enabled) Color.White.copy(alpha = 0.36f) else Color.Black.copy(alpha = 0.45f),
        animationSpec = tween(180),
        label = "autoplay_track_color"
    )
    val thumbBias by animateFloatAsState(
        targetValue = if (enabled) 1f else 0f,
        animationSpec = spring(dampingRatio = Spring.DampingRatioNoBouncy, stiffness = Spring.StiffnessMedium),
        label = "autoplay_thumb_bias"
    )

    Box(
        modifier = modifier
            .size(48.dp)
            .clip(CircleShape)
            .clickable(
                role = Role.Switch,
                onClick = onToggle
            )
            .semantics {
                contentDescription = if (enabled) "Avtomatik oynatma aktivdir" else "Avtomatik oynatma söndürülüb"
            }
            .testTag("player_autoplay_toggle"),
        contentAlignment = Alignment.Center
    ) {
        Box(
            modifier = Modifier
                .width(38.dp)
                .height(20.dp)
                .clip(RoundedCornerShape(50))
                .background(trackColor)
                .border(0.75.dp, Color.White.copy(alpha = 0.22f), RoundedCornerShape(50))
                .padding(2.dp),
            contentAlignment = Alignment.CenterStart
        ) {
            Box(
                modifier = Modifier
                    .offset { IntOffset((thumbBias * 18.dp.toPx()).roundToInt(), 0) }
                    .size(16.dp)
                    .clip(CircleShape)
                    .background(if (enabled) Color.White else Color.White.copy(alpha = 0.72f)),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = if (enabled) Icons.Filled.PlayArrow else Icons.Filled.Pause,
                    contentDescription = null,
                    tint = Color(0xFF1E1E1E),
                    modifier = Modifier.size(11.dp)
                )
            }
        }
    }
}

/**
 * Animated left/right tap-to-seek visual feedback overlay showing curved radial highlight,
 * animated directional chevrons, and exact accumulated seconds ("+10 saniyə", "-20 saniyə", ...).
 */
@Composable
fun SeekTapFeedbackOverlay(
    seekDeltaSeconds: Int,
    visible: Boolean,
    tapGeneration: Int,
    modifier: Modifier = Modifier
) {
    val isForward = seekDeltaSeconds >= 0
    val absSeconds = abs(seekDeltaSeconds).coerceAtLeast(10)

    val pulseScale = remember { Animatable(0.92f) }
    LaunchedEffect(tapGeneration, visible) {
        if (visible) {
            pulseScale.snapTo(0.86f)
            pulseScale.animateTo(
                targetValue = 1.04f,
                animationSpec = tween(durationMillis = 120, easing = FastOutSlowInEasing)
            )
            pulseScale.animateTo(
                targetValue = 1.0f,
                animationSpec = spring(stiffness = Spring.StiffnessMediumLow)
            )
        }
    }

    val infiniteTransition = rememberInfiniteTransition(label = "seek_chevrons")
    val phase by infiniteTransition.animateFloat(
        initialValue = 0f,
        targetValue = 3f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 650, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "chevron_phase"
    )

    AnimatedVisibility(
        visible = visible && seekDeltaSeconds != 0,
        enter = fadeIn(tween(110)) + scaleIn(initialScale = 0.94f, animationSpec = tween(140)),
        exit = fadeOut(tween(220)) + scaleOut(targetScale = 0.96f, animationSpec = tween(180)),
        modifier = modifier.fillMaxSize()
    ) {
        Box(modifier = Modifier.fillMaxSize()) {
            val sideAlignment = if (isForward) Alignment.CenterEnd else Alignment.CenterStart

            Box(
                modifier = Modifier
                    .fillMaxWidth(0.46f)
                    .fillMaxHeight()
                    .align(sideAlignment),
                contentAlignment = Alignment.Center
            ) {
                // Curved YouTube-like translucent half-circle radial overlay
                Canvas(modifier = Modifier.fillMaxSize()) {
                    val centerX = if (isForward) size.width * 1.15f else -size.width * 0.15f
                    val centerY = size.height / 2f
                    val radius = maxOf(size.width, size.height) * 0.92f
                    drawCircle(
                        brush = Brush.radialGradient(
                            colors = listOf(
                                Color.White.copy(alpha = 0.28f),
                                Color.White.copy(alpha = 0.14f),
                                Color.Transparent
                            ),
                            center = Offset(centerX, centerY),
                            radius = radius
                        ),
                        radius = radius,
                        center = Offset(centerX, centerY)
                    )
                }

                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    modifier = Modifier.graphicsLayer {
                        scaleX = pulseScale.value
                        scaleY = pulseScale.value
                    }
                ) {
                    // Three sequential animated chevrons
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(2.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        val indices = if (isForward) listOf(0, 1, 2) else listOf(2, 1, 0)
                        indices.forEach { idx ->
                            val dist = abs(phase - idx)
                            val alpha = (1f - (dist * 0.45f)).coerceIn(0.28f, 1f)
                            ChevronGlyph(
                                pointRight = isForward,
                                alpha = alpha,
                                modifier = Modifier.size(14.dp, 18.dp)
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(6.dp))

                    Text(
                        text = if (isForward) "+$absSeconds saniyə" else "-$absSeconds saniyə",
                        style = MaterialTheme.typography.labelLarge.copy(
                            fontSize = 13.sp,
                            fontWeight = FontWeight.SemiBold
                        ),
                        color = Color.White,
                        modifier = Modifier
                            .clip(RoundedCornerShape(50))
                            .background(Color.Black.copy(alpha = 0.42f))
                            .padding(horizontal = 10.dp, vertical = 3.dp)
                            .testTag("player_seek_feedback_label")
                    )
                }
            }
        }
    }
}

@Composable
private fun ChevronGlyph(
    pointRight: Boolean,
    alpha: Float,
    modifier: Modifier = Modifier
) {
    Canvas(modifier = modifier.alpha(alpha)) {
        val w = size.width
        val h = size.height
        val path = Path().apply {
            if (pointRight) {
                moveTo(w * 0.25f, h * 0.18f)
                lineTo(w * 0.78f, h * 0.50f)
                lineTo(w * 0.25f, h * 0.82f)
            } else {
                moveTo(w * 0.75f, h * 0.18f)
                lineTo(w * 0.22f, h * 0.50f)
                lineTo(w * 0.75f, h * 0.82f)
            }
        }
        drawPath(
            path = path,
            color = Color.White,
            style = Stroke(width = 2.4.dp.toPx(), cap = StrokeCap.Round)
        )
    }
}

/**
 * Redesigned YouTube-inspired player controls matching the second reference mockup:
 * - Clean top bar (minimize chevron left; autoplay switch, queue, CC, settings right)
 * - Clean circular translucent center buttons (Previous, Play/Pause, Next)
 * - Bottom compact time pill + fullscreen toggle + thin red animated progress bar
 */
@Composable
fun YouTubePlayerControlsOverlay(
    isPlaying: Boolean,
    isLive: Boolean,
    currentPositionMs: Long,
    durationMs: Long,
    bufferedPositionMs: Long,
    isFullscreen: Boolean,
    autoPlayNext: Boolean,
    subtitlesEnabled: Boolean,
    hasPrevious: Boolean,
    hasNext: Boolean,
    activeQualityBadge: String,
    playbackSpeed: Float,
    onMinimize: () -> Unit,
    onToggleAutoPlay: () -> Unit,
    onOpenQueue: () -> Unit,
    onOpenSubtitles: () -> Unit,
    onOpenSettings: () -> Unit,
    onPrevious: () -> Unit,
    onTogglePlayPause: () -> Unit,
    onNext: () -> Unit,
    onSeekFraction: (Float) -> Unit,
    onScrubActiveChanged: (Boolean) -> Unit,
    onToggleFullscreen: () -> Unit,
    modifier: Modifier = Modifier
) {
    var isScrubbing by remember { mutableStateOf(false) }
    var scrubFraction by remember { mutableFloatStateOf(0f) }

    val totalMs = durationMs.coerceAtLeast(1L)
    val baseProgress = (currentPositionMs.toFloat() / totalMs.toFloat()).coerceIn(0f, 1f)
    val bufferedFrac = (bufferedPositionMs.toFloat() / totalMs.toFloat()).coerceIn(0f, 1f)
    val displayedPositionMs = if (isScrubbing && !isLive) {
        (scrubFraction * totalMs).toLong()
    } else {
        currentPositionMs
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(
                    colors = listOf(
                        Color.Black.copy(alpha = 0.56f),
                        Color.Black.copy(alpha = 0.16f),
                        Color.Black.copy(alpha = 0.22f),
                        Color.Black.copy(alpha = 0.62f)
                    )
                )
            )
    ) {
        // 1. Top Control Row
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .align(Alignment.TopCenter)
                .padding(horizontal = 6.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            PlayerBarIconButton(
                onClick = onMinimize,
                contentDescription = if (isFullscreen) "Tam ekrandan çıx" else "Kiçilt",
                testTag = "player_minimize_button"
            ) {
                Icon(
                    imageVector = Icons.Filled.KeyboardArrowDown,
                    contentDescription = null,
                    tint = Color.White,
                    modifier = Modifier.size(28.dp)
                )
            }

            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                YouTubeAutoplayPill(
                    enabled = autoPlayNext,
                    onToggle = onToggleAutoPlay
                )

                PlayerBarIconButton(
                    onClick = onOpenQueue,
                    contentDescription = "Növbə və playlist",
                    testTag = "player_queue_button"
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.QueueMusic,
                        contentDescription = null,
                        tint = Color.White,
                        modifier = Modifier.size(22.dp)
                    )
                }

                PlayerBarIconButton(
                    onClick = onOpenSubtitles,
                    contentDescription = "Subtitrlər",
                    testTag = "player_subtitles_button"
                ) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Icon(
                            imageVector = if (subtitlesEnabled) Icons.Filled.ClosedCaption else Icons.Outlined.ClosedCaption,
                            contentDescription = null,
                            tint = Color.White,
                            modifier = Modifier.size(22.dp)
                        )
                        if (subtitlesEnabled) {
                            Box(
                                modifier = Modifier
                                    .width(14.dp)
                                    .height(2.dp)
                                    .background(YouTubeScrubberRed, RoundedCornerShape(1.dp))
                            )
                        }
                    }
                }

                PlayerBarIconButton(
                    onClick = onOpenSettings,
                    contentDescription = "Parametrlər ($activeQualityBadge, ${formatSpeedShort(playbackSpeed)})",
                    testTag = "player_settings_button"
                ) {
                    Icon(
                        imageVector = if (playbackSpeed != 1.0f) Icons.Filled.Settings else Icons.Outlined.Settings,
                        contentDescription = null,
                        tint = Color.White,
                        modifier = Modifier.size(22.dp)
                    )
                }
            }
        }

        // 2. Center Simple Circular Transport Controls (Previous, Play/Pause, Next)
        Row(
            modifier = Modifier.align(Alignment.Center),
            horizontalArrangement = Arrangement.spacedBy(24.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            CompactCircleControlButton(
                onClick = onPrevious,
                visualSize = 42.dp,
                enabled = true,
                alpha = if (hasPrevious) 1f else 0.78f,
                contentDescription = "Əvvəlki video",
                testTag = "player_previous_button"
            ) {
                Icon(
                    imageVector = Icons.Filled.SkipPrevious,
                    contentDescription = null,
                    tint = Color.White,
                    modifier = Modifier.size(24.dp)
                )
            }

            CompactCircleControlButton(
                onClick = onTogglePlayPause,
                visualSize = 54.dp,
                containerColor = Color.Black.copy(alpha = 0.50f),
                enabled = true,
                alpha = 1f,
                contentDescription = if (isPlaying) "Dayandır" else "Oynat",
                testTag = "player_play_pause_button"
            ) {
                Icon(
                    imageVector = if (isPlaying) Icons.Filled.Pause else Icons.Filled.PlayArrow,
                    contentDescription = null,
                    tint = Color.White,
                    modifier = Modifier.size(30.dp)
                )
            }

            CompactCircleControlButton(
                onClick = onNext,
                visualSize = 42.dp,
                enabled = hasNext,
                alpha = if (hasNext) 1f else 0.42f,
                contentDescription = "Növbəti video",
                testTag = "player_next_button"
            ) {
                Icon(
                    imageVector = Icons.Filled.SkipNext,
                    contentDescription = null,
                    tint = Color.White,
                    modifier = Modifier.size(24.dp)
                )
            }
        }

        // 3. Bottom Bar: Time Pill + Fullscreen Button + Edge Thin Red Progress Bar
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .align(Alignment.BottomCenter)
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                // Dark rounded timestamp pill
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(50))
                        .background(Color.Black.copy(alpha = 0.56f))
                        .padding(horizontal = 10.dp, vertical = 4.dp)
                        .testTag("player_time_pill")
                ) {
                    if (isLive) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Box(
                                modifier = Modifier
                                    .size(6.dp)
                                    .clip(CircleShape)
                                    .background(YouTubeScrubberRed)
                            )
                            Spacer(modifier = Modifier.width(5.dp))
                            Text(
                                text = "CANLI",
                                style = MaterialTheme.typography.labelMedium.copy(
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.SemiBold
                                ),
                                color = Color.White
                            )
                        }
                    } else {
                        Text(
                            text = "${AzFormatters.formatMillis(displayedPositionMs)} / ${AzFormatters.formatMillis(durationMs)}",
                            style = MaterialTheme.typography.labelMedium.copy(
                                fontSize = 11.5.sp,
                                fontWeight = FontWeight.Medium
                            ),
                            color = Color.White
                        )
                    }
                }

                // Compact Fullscreen icon button (48dp touch target)
                Box(
                    modifier = Modifier
                        .size(48.dp)
                        .clip(CircleShape)
                        .clickable(
                            role = Role.Button,
                            onClick = onToggleFullscreen
                        )
                        .semantics {
                            contentDescription = if (isFullscreen) "Tam ekrandan çıx" else "Tam ekran"
                        }
                        .testTag("player_fullscreen_button"),
                    contentAlignment = Alignment.CenterEnd
                ) {
                    Box(
                        modifier = Modifier
                            .size(34.dp)
                            .clip(RoundedCornerShape(10.dp))
                            .background(Color.Black.copy(alpha = 0.48f)),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = if (isFullscreen) Icons.Filled.FullscreenExit else Icons.Filled.Fullscreen,
                            contentDescription = null,
                            tint = Color.White,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }
            }

            // Thin red progress bar hugging the bottom edge
            YouTubeThinProgressBar(
                progress = baseProgress,
                bufferedFraction = bufferedFrac,
                isLive = isLive,
                onSeekFraction = onSeekFraction,
                onScrubStateChanged = { scrubbing, previewFrac ->
                    isScrubbing = scrubbing
                    scrubFraction = previewFrac
                    onScrubActiveChanged(scrubbing)
                },
                modifier = Modifier.padding(horizontal = if (isFullscreen) 12.dp else 0.dp)
            )
        }
    }
}

@Composable
private fun PlayerBarIconButton(
    onClick: () -> Unit,
    contentDescription: String,
    testTag: String,
    content: @Composable () -> Unit
) {
    Box(
        modifier = Modifier
            .size(48.dp)
            .clip(CircleShape)
            .clickable(
                role = Role.Button,
                onClick = onClick
            )
            .semantics {
                this.contentDescription = contentDescription
            }
            .testTag(testTag),
        contentAlignment = Alignment.Center
    ) {
        content()
    }
}

@Composable
private fun CompactCircleControlButton(
    onClick: () -> Unit,
    visualSize: Dp,
    containerColor: Color = Color.Black.copy(alpha = 0.42f),
    enabled: Boolean,
    alpha: Float,
    contentDescription: String,
    testTag: String,
    content: @Composable () -> Unit
) {
    val touchSize = maxOf(48.dp, visualSize)
    Box(
        modifier = Modifier
            .size(touchSize)
            .clip(CircleShape)
            .then(
                if (enabled) {
                    Modifier.clickable(
                        role = Role.Button,
                        onClick = onClick
                    )
                } else {
                    Modifier.clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        onClick = {}
                    )
                }
            )
            .semantics {
                this.contentDescription = contentDescription
            }
            .testTag(testTag),
        contentAlignment = Alignment.Center
    ) {
        Box(
            modifier = Modifier
                .size(visualSize)
                .alpha(alpha)
                .clip(CircleShape)
                .background(containerColor),
            contentAlignment = Alignment.Center
        ) {
            content()
        }
    }
}

fun formatSpeedShort(speed: Float): String {
    return when {
        abs(speed - 1.0f) < 0.01f -> "Normal"
        abs(speed - 0.25f) < 0.01f -> "0.25x"
        abs(speed - 0.5f) < 0.01f -> "0.5x"
        abs(speed - 0.75f) < 0.01f -> "0.75x"
        abs(speed - 1.25f) < 0.01f -> "1.25x"
        abs(speed - 1.5f) < 0.01f -> "1.5x"
        abs(speed - 1.75f) < 0.01f -> "1.75x"
        abs(speed - 2.0f) < 0.01f -> "2x"
        else -> "${((speed * 100f).roundToInt() / 100f)}x"
    }
}
