package com.example.ui.screens.detail

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil.compose.AsyncImage
import com.example.R
import com.example.YouTubeGoApp
import com.example.data.model.AzFormatters
import com.example.data.model.GlobalMusicChartItem
import com.example.data.model.VideoItem
import com.example.ui.components.ChannelBadgeIcon
import com.example.ui.components.CupertinoActivityIndicator
import com.example.ui.components.LiquidGlassBackdrop
import com.example.ui.components.LiquidGlassButton
import com.example.ui.components.LiquidGlassCard
import com.example.ui.components.LiquidGlassIconButton
import com.example.ui.components.VideoPreviewMoreMenuButton
import com.example.ui.theme.LocalAppStrings
import com.example.ui.theme.LocalLiquidGlassColors
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

@Composable
fun GlobalMusicTop100Screen(
    onBack: () -> Unit,
    onPlayVideo: (VideoItem) -> Unit,
    onPlayQueue: (VideoItem, List<VideoItem>) -> Unit = { v, _ -> onPlayVideo(v) },
    onOpenChannel: (String) -> Unit = {}
) {
    val context = LocalContext.current
    val app = context.applicationContext as YouTubeGoApp
    val chartRepo = app.globalMusicChartRepository
    val glass = LocalLiquidGlassColors.current
    val strings = LocalAppStrings.current
    val scope = rememberCoroutineScope()

    val chartState by chartRepo.state.collectAsStateWithLifecycle()

    // Silent periodic refresh check every 5 minutes (no network request per second)
    LaunchedEffect(Unit) {
        chartRepo.ensureStarted()
        chartRepo.refreshIfStale()
        while (true) {
            delay(5_000L)
            val nextAt = chartState.nextRefreshAtMs
            if (nextAt > 0L && System.currentTimeMillis() >= nextAt && !chartState.isLoading) {
                chartRepo.refreshIfStale()
            }
        }
    }

    BackHandler { onBack() }

    val chartBlue = if (glass.isDark) Color(0xFF64B5F6) else Color(0xFF065FD4)
    val chartBadgeBg = if (glass.isDark) Color(0xFF0A2E5C) else Color(0xFFE3F0FF)
    val chartBadgeBorder = if (glass.isDark) Color(0xFF3EA6FF).copy(alpha = 0.72f) else Color(0xFF1A73E8).copy(alpha = 0.65f)

    LiquidGlassBackdrop(modifier = Modifier.fillMaxSize()) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding()
                .testTag("global_music_chart_screen")
        ) {
            // Top Bar
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 840.dp)
                    .align(Alignment.CenterHorizontally)
                    .padding(horizontal = 16.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                LiquidGlassIconButton(
                    onClick = onBack,
                    modifier = Modifier.testTag("global_chart_back_button")
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                        contentDescription = strings.back,
                        tint = glass.textPrimary
                    )
                }

                Spacer(modifier = Modifier.width(12.dp))

                Box(
                    modifier = Modifier
                        .size(36.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .background(chartBadgeBg)
                        .border(1.dp, chartBadgeBorder, RoundedCornerShape(10.dp)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        painter = painterResource(id = R.drawable.ic_global_music_chart),
                        contentDescription = strings.globalMusicTop100Title,
                        tint = chartBlue,
                        modifier = Modifier.size(20.dp)
                    )
                }

                Spacer(modifier = Modifier.width(10.dp))

                Text(
                    text = strings.globalMusicTop100Title,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = glass.textPrimary,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
            }

            Spacer(modifier = Modifier.height(4.dp))

            when {
                chartState.isLoading && chartState.items.isEmpty() -> {
                    Box(
                        modifier = Modifier.fillMaxSize(),
                        contentAlignment = Alignment.Center
                    ) {
                        CupertinoActivityIndicator(size = 34.dp, color = Color(0xFFC7C7CC))
                    }
                }

                chartState.items.isEmpty() -> {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(24.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        LiquidGlassCard(
                            modifier = Modifier
                                .fillMaxWidth()
                                .widthIn(max = 520.dp)
                                .testTag("global_chart_error_card")
                        ) {
                            Column(
                                horizontalAlignment = Alignment.CenterHorizontally,
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text(
                                    text = chartState.errorMessage ?: strings.globalChartEmptyError,
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = glass.textPrimary
                                )
                                Spacer(modifier = Modifier.height(12.dp))
                                LiquidGlassButton(
                                    onClick = { scope.launch { chartRepo.refresh(force = true) } },
                                    isAccent = true,
                                    modifier = Modifier.testTag("global_chart_retry_button")
                                ) {
                                    Text(text = strings.retry, color = Color.White)
                                }
                            }
                        }
                    }
                }

                else -> {
                    val queueVideos = remember(chartState.items) {
                        chartState.items.map { it.video }
                    }
                    LazyColumn(
                        modifier = Modifier
                            .fillMaxSize()
                            .widthIn(max = 840.dp)
                            .align(Alignment.CenterHorizontally)
                            .testTag("global_chart_list"),
                        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 6.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        items(
                            items = chartState.items,
                            key = { "global_rank_${it.rank}_${it.video.id}" }
                        ) { item ->
                            GlobalChartVideoRow(
                                item = item,
                                chartBlue = chartBlue,
                                chartBadgeBg = chartBadgeBg,
                                chartBadgeBorder = chartBadgeBorder,
                                onClick = { onPlayQueue(item.video, queueVideos) },
                                onChannelClick = if (item.video.channelUrl.isNotBlank()) {
                                    { onOpenChannel(item.video.channelUrl) }
                                } else null
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun GlobalChartVideoRow(
    item: GlobalMusicChartItem,
    chartBlue: Color,
    chartBadgeBg: Color,
    chartBadgeBorder: Color,
    onClick: () -> Unit,
    onChannelClick: (() -> Unit)? = null
) {
    val glass = LocalLiquidGlassColors.current
    val video = item.video
    val isTopThree = item.rank <= 3
    val viewText = remember(video.viewCount, video.viewCountText, video.isLive) {
        when {
            video.viewCountText.isNotBlank() -> video.viewCountText
            video.viewCount >= 0L -> AzFormatters.formatViews(video.viewCount, video.isLive)
            else -> ""
        }
    }

    LiquidGlassCard(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("global_chart_item_${item.rank}"),
        shape = RoundedCornerShape(16.dp),
        contentPadding = PaddingValues(10.dp),
        onClick = onClick
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            // Rank Number Pill (#1 .. #100)
            Box(
                modifier = Modifier
                    .width(44.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .background(
                        if (isTopThree) chartBadgeBg
                        else if (glass.isDark) Color(0x18FFFFFF)
                        else Color(0x0D0F172A)
                    )
                    .border(
                        width = if (isTopThree) 1.2.dp else 1.dp,
                        color = if (isTopThree) chartBadgeBorder else glass.textSecondary.copy(alpha = 0.22f),
                        shape = RoundedCornerShape(10.dp)
                    )
                    .padding(vertical = 8.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = "#${item.rank}",
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.ExtraBold,
                    color = if (isTopThree) chartBlue else glass.textPrimary,
                    maxLines = 1
                )
            }

            Spacer(modifier = Modifier.width(10.dp))

            // Thumbnail
            Box(
                modifier = Modifier
                    .width(114.dp)
                    .height(64.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .background(MaterialTheme.colorScheme.surfaceVariant)
            ) {
                AsyncImage(
                    model = video.thumbnailUrl,
                    contentDescription = video.title,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize()
                )
                if (video.durationText.isNotBlank()) {
                    Box(
                        modifier = Modifier
                            .align(Alignment.BottomEnd)
                            .padding(4.dp)
                            .clip(RoundedCornerShape(5.dp))
                            .background(Color.Black.copy(alpha = 0.78f))
                            .padding(horizontal = 5.dp, vertical = 1.dp)
                    ) {
                        Text(
                            text = video.durationText,
                            style = MaterialTheme.typography.labelSmall,
                            color = Color.White,
                            maxLines = 1
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.width(10.dp))

            // Title, Channel Name, View Count
            Column(modifier = Modifier.weight(1f)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.Top
                ) {
                    Text(
                        text = video.title,
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold,
                        color = glass.textPrimary,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                    Spacer(modifier = Modifier.width(2.dp))
                    VideoPreviewMoreMenuButton(
                        video = video,
                        onPlay = onClick,
                        onChannelClick = onChannelClick,
                        iconTint = glass.textSecondary,
                        iconSize = 18.dp,
                        buttonSize = 28.dp,
                        buttonTestTag = "chart_video_more_${video.id}"
                    )
                }
                if (video.channelName.isNotBlank()) {
                    Spacer(modifier = Modifier.height(2.dp))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            text = video.channelName,
                            style = MaterialTheme.typography.bodySmall,
                            color = glass.textSecondary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f, fill = false)
                        )
                        ChannelBadgeIcon(
                            isOfficialArtistChannel = video.isOfficialArtistChannel,
                            isVerified = video.isVerified,
                            size = 12.dp
                        )
                    }
                }
                if (viewText.isNotBlank()) {
                    Spacer(modifier = Modifier.height(2.dp))
                    Text(
                        text = viewText,
                        style = MaterialTheme.typography.labelSmall,
                        color = glass.textSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
    }
}
