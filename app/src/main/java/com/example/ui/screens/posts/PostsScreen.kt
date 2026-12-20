package com.example.ui.screens.posts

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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import com.example.ui.icons.outlined.Forum
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.R
import com.example.data.model.VideoItem
import com.example.ui.components.CupertinoActivityIndicator
import com.example.ui.components.LiquidGlassButton
import com.example.ui.components.LiquidGlassCard
import com.example.ui.components.LiquidGlassIconButton
import com.example.ui.screens.detail.PostCommentsBottomSheet
import com.example.ui.screens.detail.RichCommunityPostCard
import com.example.ui.screens.detail.ZoomableImageViewerDialog
import com.example.ui.theme.LocalAppStrings
import com.example.ui.theme.LocalLiquidGlassColors

@Composable
fun PostsScreen(
    onOpenSearch: () -> Unit,
    onPlayVideo: (VideoItem) -> Unit,
    onOpenChannel: (String) -> Unit,
    bottomContentPadding: Dp,
    viewModel: PostsViewModel = viewModel()
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val glass = LocalLiquidGlassColors.current
    val strings = LocalAppStrings.current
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
            viewModel.loadMore()
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .statusBarsPadding()
            .testTag("posts_screen")
    ) {
        Column(modifier = Modifier.fillMaxSize()) {
            // Liquid Glass Top Header
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier.weight(1f, fill = false)
                ) {
                    Icon(
                        painter = painterResource(id = R.drawable.ic_nav_posts),
                        contentDescription = strings.navPosts,
                        tint = glass.textPrimary,
                        modifier = Modifier.size(24.dp)
                    )
                    Text(
                        text = strings.navPosts,
                        style = MaterialTheme.typography.headlineSmall,
                        fontWeight = FontWeight.Bold,
                        color = glass.textPrimary
                    )
                }

                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    LiquidGlassIconButton(
                        onClick = { viewModel.refresh() },
                        modifier = Modifier.testTag("posts_refresh_button")
                    ) {
                        if (state.isRefreshing) {
                            CupertinoActivityIndicator(size = 18.dp)
                        } else {
                            Icon(
                                imageVector = Icons.Filled.Refresh,
                                contentDescription = strings.refresh,
                                tint = glass.textPrimary
                            )
                        }
                    }
                    LiquidGlassIconButton(
                        onClick = onOpenSearch,
                        modifier = Modifier.testTag("posts_search_button")
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Search,
                            contentDescription = strings.search,
                            tint = glass.textPrimary
                        )
                    }
                }
            }

            when {
                state.isLoading && state.posts.isEmpty() -> {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(bottom = bottomContentPadding),
                        contentAlignment = Alignment.Center
                    ) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            CupertinoActivityIndicator(size = 34.dp)
                            Spacer(modifier = Modifier.height(12.dp))
                            Text(
                                text = strings.loadingContent,
                                style = MaterialTheme.typography.bodyMedium,
                                color = glass.textSecondary
                            )
                        }
                    }
                }

                state.errorMessage != null && state.posts.isEmpty() -> {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(24.dp)
                            .padding(bottom = bottomContentPadding),
                        contentAlignment = Alignment.Center
                    ) {
                        LiquidGlassCard(
                            shape = RoundedCornerShape(24.dp),
                            contentPadding = PaddingValues(20.dp),
                            modifier = Modifier.widthIn(max = 520.dp)
                        ) {
                            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                Icon(
                                    painter = painterResource(id = R.drawable.ic_comment_custom),
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(34.dp)
                                )
                                Spacer(modifier = Modifier.height(10.dp))
                                Text(
                                    text = state.errorMessage.orEmpty(),
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = glass.textPrimary
                                )
                                Spacer(modifier = Modifier.height(14.dp))
                                LiquidGlassButton(
                                    onClick = { viewModel.refresh() },
                                    isAccent = true
                                ) {
                                    Text(text = strings.retry, color = Color.White)
                                }
                            }
                        }
                    }
                }

                else -> {
                    Box(
                        modifier = Modifier.fillMaxSize(),
                        contentAlignment = Alignment.TopCenter
                    ) {
                        LazyColumn(
                            state = listState,
                            modifier = Modifier
                                .fillMaxSize()
                                .widthIn(max = 720.dp)
                                .testTag("posts_feed_list"),
                            contentPadding = PaddingValues(
                                start = 14.dp,
                                end = 14.dp,
                                top = 6.dp,
                                bottom = bottomContentPadding
                            ),
                            verticalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            // Strictly Community Posts ONLY (no standalone videos, channels, or playlists)
                            items(
                                items = state.posts,
                                key = { "post_${it.id}" },
                                contentType = { "community_post" }
                            ) { post ->
                                RichCommunityPostCard(
                                    post = post,
                                    onOpenLinkedVideo = onPlayVideo,
                                    onOpenImageViewer = { imgUrl, title ->
                                        zoomViewerData = Triple(imgUrl, title, "ytgo_post")
                                    },
                                    onOpenComments = { selectedPost ->
                                        viewModel.openPostComments(selectedPost)
                                    },
                                    onOpenChannel = onOpenChannel
                                )
                            }

                            if (state.isLoadingMore) {
                                item(key = "posts_loading_more") {
                                    Box(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(vertical = 16.dp),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Row(verticalAlignment = Alignment.CenterVertically) {
                                            CupertinoActivityIndicator(size = 22.dp)
                                            Spacer(modifier = Modifier.width(8.dp))
                                            Text(
                                                text = strings.loadingMore,
                                                style = MaterialTheme.typography.bodySmall,
                                                color = glass.textSecondary
                                            )
                                        }
                                    }
                                }
                            } else if (state.hasMore) {
                                item(key = "posts_load_more_btn") {
                                    Box(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(vertical = 10.dp),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        LiquidGlassButton(onClick = { viewModel.loadMore() }) {
                                            Text(
                                                text = strings.loadMoreVideos,
                                                color = glass.textPrimary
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

        if (zoomViewerData != null) {
            val (imgUrl, imgTitle, prefix) = zoomViewerData!!
            ZoomableImageViewerDialog(
                imageUrl = imgUrl,
                title = imgTitle,
                filePrefix = prefix,
                onDismiss = { zoomViewerData = null }
            )
        }

        if (state.activeCommentPost != null) {
            PostCommentsBottomSheet(
                post = state.activeCommentPost!!,
                comments = state.postComments,
                isLoading = state.isLoadingPostComments,
                onDismiss = { viewModel.closePostComments() }
            )
        }
    }
}
