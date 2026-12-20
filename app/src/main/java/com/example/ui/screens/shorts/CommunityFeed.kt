package com.example.ui.screens.shorts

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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import com.example.ui.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.Refresh
import com.example.ui.icons.outlined.Forum
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.model.CommunityPostModel
import com.example.data.model.VideoItem
import com.example.ui.components.CupertinoActivityIndicator
import com.example.ui.screens.detail.PostCommentsBottomSheet
import com.example.ui.screens.detail.RichCommunityPostCard
import com.example.ui.screens.detail.ZoomableImageViewerDialog
import com.example.ui.theme.AppThemeMode
import com.example.ui.theme.CrimsonCoral
import com.example.ui.theme.YouTubeGoTheme

/**
 * CommunityFeed ("Trendlər") — Community posts feed with entry button to Sound Trends ("Trendlər")
 * and clear placeholder notice about YouTube Data API v3 Community Posts limitation.
 */
@Composable
fun CommunityFeed(
    state: CommunityFeedUiState,
    bottomContentPadding: Dp,
    onOpenSoundTrends: () -> Unit,
    onRefresh: () -> Unit,
    onLoadMore: () -> Unit,
    onPlayVideo: (VideoItem) -> Unit,
    onOpenChannel: (String) -> Unit,
    onOpenComments: (CommunityPostModel) -> Unit,
    onCloseComments: () -> Unit,
    modifier: Modifier = Modifier
) {
    // TODO: YouTube Data API v3 currently has no public Community Posts endpoint.
    // Switch to official YouTube Data API Community Posts endpoint once supported.
    val listState = rememberLazyListState()
    var zoomViewerData by remember { mutableStateOf<Triple<String, String, String>?>(null) }

    val shouldLoadMore by remember {
        derivedStateOf {
            val layoutInfo = listState.layoutInfo
            val total = layoutInfo.totalItemsCount
            val lastVisible = layoutInfo.visibleItemsInfo.lastOrNull()?.index ?: 0
            total > 0 && lastVisible >= total - 3
        }
    }

    LaunchedEffect(shouldLoadMore) {
        if (shouldLoadMore && state.hasMore && !state.isLoadingMore && !state.isLoading) {
            onLoadMore()
        }
    }

    YouTubeGoTheme(themeMode = AppThemeMode.DARK) {
        Box(
            modifier = modifier
                .fillMaxSize()
                .background(Color(0xFF0B0B0F))
                .statusBarsPadding()
                .padding(top = 54.dp)
                .testTag("community_feed"),
            contentAlignment = Alignment.TopCenter
        ) {
            LazyColumn(
                state = listState,
                modifier = Modifier
                    .fillMaxSize()
                    .widthIn(max = 720.dp)
                    .testTag("community_feed_list"),
                contentPadding = PaddingValues(
                    start = 14.dp,
                    end = 14.dp,
                    top = 8.dp,
                    bottom = bottomContentPadding + 12.dp
                ),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                // Entry button to Sound Trends ("Trendlər")
                item(key = "sound_trends_entry") {
                    SoundTrendsEntryCard(
                        onClick = onOpenSoundTrends
                    )
                }

                // Clear API limitation placeholder notice
                item(key = "community_api_notice") {
                    CommunityApiNoticeBanner(
                        notice = state.apiLimitationNotice,
                        isRefreshing = state.isRefreshing,
                        onRefresh = onRefresh
                    )
                }

                when {
                    state.isLoading && state.posts.isEmpty() -> {
                        items(4, key = { "community_skel_$it" }) {
                            CommunitySkeletonCard()
                        }
                    }

                    state.errorMessage != null && state.posts.isEmpty() -> {
                        item(key = "community_error") {
                            Surface(
                                color = Color(0xFF171821),
                                shape = RoundedCornerShape(20.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .border(1.dp, Color.White.copy(alpha = 0.08f), RoundedCornerShape(20.dp))
                            ) {
                                Column(
                                    modifier = Modifier.padding(20.dp),
                                    horizontalAlignment = Alignment.CenterHorizontally
                                ) {
                                    Icon(
                                        painter = painterResource(id = R.drawable.ic_comment_custom),
                                        contentDescription = null,
                                        tint = CrimsonCoral,
                                        modifier = Modifier.size(32.dp)
                                    )
                                    Spacer(modifier = Modifier.height(10.dp))
                                    Text(
                                        text = state.errorMessage,
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = Color.White
                                    )
                                    Spacer(modifier = Modifier.height(12.dp))
                                    Button(
                                        onClick = onRefresh,
                                        colors = ButtonDefaults.buttonColors(
                                            containerColor = CrimsonCoral,
                                            contentColor = Color.White
                                        )
                                    ) {
                                        Text("Yenidən cəhd et")
                                    }
                                }
                            }
                        }
                    }

                    else -> {
                        items(
                            items = state.posts,
                            key = { "shorts_community_post_${it.id}" }
                        ) { post ->
                            RichCommunityPostCard(
                                post = post,
                                onOpenLinkedVideo = onPlayVideo,
                                onOpenImageViewer = { imgUrl, title ->
                                    zoomViewerData = Triple(imgUrl, title, "ytgo_community")
                                },
                                onOpenComments = onOpenComments,
                                onOpenChannel = onOpenChannel
                            )
                        }

                        if (state.isLoadingMore) {
                            item(key = "community_loading_more") {
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(vertical = 14.dp),
                                    contentAlignment = Alignment.Center
                                ) {
                                    CupertinoActivityIndicator(size = 24.dp, color = Color(0xFFAEAEB2))
                                }
                            }
                        }
                    }
                }
            }
        }

        state.activeCommentPost?.let { post ->
            PostCommentsBottomSheet(
                post = post,
                comments = state.postComments,
                isLoading = state.isLoadingPostComments,
                onDismiss = onCloseComments
            )
        }

        zoomViewerData?.let { (imgUrl, title, prefix) ->
            ZoomableImageViewerDialog(
                imageUrl = imgUrl,
                title = title,
                filePrefix = prefix,
                onDismiss = { zoomViewerData = null }
            )
        }
    }
}

@Composable
private fun SoundTrendsEntryCard(
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(20.dp))
            .background(
                Brush.horizontalGradient(
                    listOf(Color(0xFF28121B), Color(0xFF1A1B27))
                )
            )
            .border(1.dp, CrimsonCoral.copy(alpha = 0.45f), RoundedCornerShape(20.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 14.dp)
            .testTag("community_trends_button"),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier
                .size(44.dp)
                .clip(CircleShape)
                .background(CrimsonCoral.copy(alpha = 0.2f)),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = Icons.Filled.GraphicEq,
                contentDescription = "Trendlər",
                tint = CrimsonCoral,
                modifier = Modifier.size(24.dp)
            )
        }
        Spacer(modifier = Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = "Trendlər",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                color = Color.White
            )
            Text(
                text = "Shorts-da populyar olan səs trendlərini aç",
                style = MaterialTheme.typography.bodySmall,
                color = Color.White.copy(alpha = 0.74f),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
        Spacer(modifier = Modifier.width(8.dp))
        Icon(
            imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
            contentDescription = null,
            tint = Color.White.copy(alpha = 0.85f)
        )
    }
}

@Composable
private fun CommunityApiNoticeBanner(
    notice: String,
    isRefreshing: Boolean,
    onRefresh: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(Color(0xFF161822))
            .border(1.dp, Color.White.copy(alpha = 0.1f), RoundedCornerShape(16.dp))
            .padding(start = 12.dp, top = 8.dp, bottom = 8.dp, end = 6.dp)
            .testTag("community_api_notice"),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(
            imageVector = Icons.Outlined.Info,
            contentDescription = null,
            tint = Color(0xFF93C5FD),
            modifier = Modifier.size(18.dp)
        )
        Spacer(modifier = Modifier.width(8.dp))
        Text(
            text = notice,
            style = MaterialTheme.typography.bodySmall,
            color = Color.White.copy(alpha = 0.78f),
            modifier = Modifier.weight(1f)
        )
        IconButton(
            onClick = onRefresh,
            modifier = Modifier.testTag("community_refresh_button")
        ) {
            if (isRefreshing) {
                CupertinoActivityIndicator(size = 18.dp, color = Color.White)
            } else {
                Icon(
                    imageVector = Icons.Filled.Refresh,
                    contentDescription = "Yenilə",
                    tint = Color.White
                )
            }
        }
    }
}

@Composable
private fun CommunitySkeletonCard() {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(20.dp))
            .background(Color(0xFF151720))
            .padding(14.dp)
            .testTag("community_loading_skeleton")
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(
                modifier = Modifier
                    .size(38.dp)
                    .clip(CircleShape)
                    .background(Color.White.copy(alpha = 0.1f))
            )
            Spacer(modifier = Modifier.width(10.dp))
            Column {
                Box(
                    modifier = Modifier
                        .width(140.dp)
                        .height(12.dp)
                        .clip(RoundedCornerShape(6.dp))
                        .background(Color.White.copy(alpha = 0.12f))
                )
                Spacer(modifier = Modifier.height(6.dp))
                Box(
                    modifier = Modifier
                        .width(80.dp)
                        .height(10.dp)
                        .clip(RoundedCornerShape(5.dp))
                        .background(Color.White.copy(alpha = 0.08f))
                )
            }
        }
        Spacer(modifier = Modifier.height(12.dp))
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(14.dp)
                .clip(RoundedCornerShape(6.dp))
                .background(Color.White.copy(alpha = 0.1f))
        )
        Spacer(modifier = Modifier.height(8.dp))
        Box(
            modifier = Modifier
                .fillMaxWidth(0.72f)
                .height(14.dp)
                .clip(RoundedCornerShape(6.dp))
                .background(Color.White.copy(alpha = 0.08f))
        )
    }
}
