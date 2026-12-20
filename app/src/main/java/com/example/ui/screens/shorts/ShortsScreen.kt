package com.example.ui.screens.shorts

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.media3.common.util.UnstableApi
import coil.compose.AsyncImage
import com.example.R
import com.example.data.model.VideoItem
import com.example.ui.components.CommentsBottomSheet
import com.example.ui.components.CupertinoActivityIndicator
import com.example.ui.components.DownloadBottomSheet
import com.example.ui.components.PlaylistPickerSheet
import com.example.ui.icons.filled.Download
import com.example.ui.icons.outlined.ContentCopy
import com.example.ui.theme.CrimsonCoral
import kotlinx.coroutines.launch

@androidx.annotation.OptIn(UnstableApi::class)
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ShortsScreen(
    isTabActive: Boolean,
    allowAutoPlay: Boolean = true,
    bottomContentPadding: Dp,
    onExplicitStartShort: () -> Unit = {},
    onOpenChannel: (String) -> Unit,
    onOpenSearch: () -> Unit = {},
    onOpenLiveFeed: () -> Unit = {},
    onOpenSoundTrends: () -> Unit = {},
    onPlayVideo: (VideoItem) -> Unit = {},
    viewModel: ShortsViewModel = viewModel(),
    onBack: (() -> Unit)? = null,
    isStandalonePlayer: Boolean = false,
    onOpenDownloads: () -> Unit = {}
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val activeTopTab by viewModel.activeTopTab.collectAsStateWithLifecycle()
    val followingState by viewModel.followingState.collectAsStateWithLifecycle()
    val communityState by viewModel.communityState.collectAsStateWithLifecycle()
    val commentsState by viewModel.commentsState.collectAsStateWithLifecycle()
    val playlists by viewModel.playlists.collectAsStateWithLifecycle()
    val savedVideoIds by viewModel.savedVideoIds.collectAsStateWithLifecycle()
    val savedVideoCounts by viewModel.savedVideoCounts.collectAsStateWithLifecycle()
    val isSyncingPlaylists by viewModel.isSyncingPlaylists.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var commentsTarget by remember { mutableStateOf<VideoItem?>(null) }
    var playlistTarget by remember { mutableStateOf<VideoItem?>(null) }
    var downloadTarget by remember { mutableStateOf<VideoItem?>(null) }
    var shareTarget by remember { mutableStateOf<VideoItem?>(null) }

    LaunchedEffect(viewModel) {
        viewModel.actionMessage.collect { msg ->
            Toast.makeText(context, msg, Toast.LENGTH_SHORT).show()
        }
    }

    val shouldPlayShorts = isTabActive && allowAutoPlay

    if (onBack != null) {
        BackHandler { onBack() }
    }

    LaunchedEffect(shouldPlayShorts) {
        viewModel.setTabVisibility(shouldPlayShorts)
    }

    DisposableEffect(Unit) {
        onDispose {
            viewModel.setTabVisibility(false)
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black)
    ) {
        if (isStandalonePlayer) {
            ForYouFeed(
                state = state,
                savedVideoIds = savedVideoIds,
                savedVideoCounts = savedVideoCounts,
                shortsPlayer = viewModel.shortsPlayer,
                shouldPlay = shouldPlayShorts,
                bottomContentPadding = bottomContentPadding,
                showStandaloneHeader = true,
                onBack = onBack,
                onRetryFeed = { viewModel.loadShorts(reset = true) },
                onPageSelected = { viewModel.onPageSelected(it) },
                onLoadMore = { viewModel.loadShorts(reset = false) },
                onRegisterAdvanceCallback = { cb -> viewModel.setAdvanceCallbackForTab(ShortsTopTab.FOR_YOU, cb) },
                onExplicitStartShort = onExplicitStartShort,
                onEnableVisibility = { viewModel.setTabVisibility(true) },
                onTogglePlayPause = { viewModel.togglePlayPause() },
                onRetryActive = { viewModel.retryActiveShortForTab(ShortsTopTab.FOR_YOU) },
                onOpenChannel = onOpenChannel,
                onToggleLike = { viewModel.toggleLike(it) },
                onDoubleTapLike = { viewModel.ensureLiked(it) },
                onToggleDislike = { viewModel.toggleDislike(it) },
                onOpenComments = { target ->
                    commentsTarget = target
                    viewModel.openComments(target)
                },
                onOpenPlaylistPicker = { playlistTarget = it },
                onShareVideo = { viewModel.recordShare(it.id) },
                onOpenShareSheet = { shareTarget = it },
                onOpenDownload = { downloadTarget = it },
                onOpenGemini = { viewModel.openGeminiSummary(it) },
                onOpenSoundTrends = {
                    viewModel.setTabVisibility(false)
                    onOpenSoundTrends()
                }
            )
        } else {
            val horizontalPagerState = rememberPagerState(
                initialPage = activeTopTab.pageIndex,
                pageCount = { ShortsTopTab.entries.size }
            )

            LaunchedEffect(horizontalPagerState.currentPage) {
                val swipedTab = ShortsTopTab.fromPageIndex(horizontalPagerState.currentPage)
                if (swipedTab != activeTopTab) {
                    viewModel.selectTopTab(swipedTab)
                }
            }

            LaunchedEffect(activeTopTab) {
                if (horizontalPagerState.currentPage != activeTopTab.pageIndex) {
                    horizontalPagerState.animateScrollToPage(activeTopTab.pageIndex)
                }
            }

            HorizontalPager(
                state = horizontalPagerState,
                modifier = Modifier.fillMaxSize(),
                beyondViewportPageCount = 1
            ) { pageIndex ->
                when (ShortsTopTab.fromPageIndex(pageIndex)) {
                    ShortsTopTab.COMMUNITY -> {
                        CommunityFeed(
                            state = communityState,
                            bottomContentPadding = bottomContentPadding,
                            onOpenSoundTrends = {
                                viewModel.setTabVisibility(false)
                                onOpenSoundTrends()
                            },
                            onRefresh = { viewModel.loadCommunityFeed(forceRefresh = true) },
                            onLoadMore = { viewModel.loadMoreCommunityFeed() },
                            onPlayVideo = { video ->
                                viewModel.setTabVisibility(false)
                                onPlayVideo(video)
                            },
                            onOpenChannel = { chUrl ->
                                viewModel.setTabVisibility(false)
                                onOpenChannel(chUrl)
                            },
                            onOpenComments = { post -> viewModel.openPostComments(post) },
                            onCloseComments = { viewModel.closePostComments() }
                        )
                    }

                    ShortsTopTab.FOLLOWING -> {
                        FollowingFeed(
                            followingState = followingState,
                            playerState = state,
                            savedVideoIds = savedVideoIds,
                            savedVideoCounts = savedVideoCounts,
                            shortsPlayer = viewModel.shortsPlayer,
                            shouldPlay = shouldPlayShorts && activeTopTab == ShortsTopTab.FOLLOWING,
                            bottomContentPadding = bottomContentPadding,
                            onExploreForYou = {
                                viewModel.selectTopTab(ShortsTopTab.FOR_YOU)
                                scope.launch {
                                    horizontalPagerState.animateScrollToPage(ShortsTopTab.FOR_YOU.pageIndex)
                                }
                            },
                            onRetry = { viewModel.loadFollowingShorts(forceRefresh = true) },
                            onPageSelected = { viewModel.onFollowingPageSelected(it) },
                            onRegisterAdvanceCallback = { cb ->
                                viewModel.setAdvanceCallbackForTab(ShortsTopTab.FOLLOWING, cb)
                            },
                            onExplicitStartShort = onExplicitStartShort,
                            onEnableVisibility = { viewModel.setTabVisibility(true) },
                            onTogglePlayPause = { viewModel.togglePlayPause() },
                            onRetryActive = { viewModel.retryActiveShortForTab(ShortsTopTab.FOLLOWING) },
                            onOpenChannel = { chUrl ->
                                viewModel.setTabVisibility(false)
                                onOpenChannel(chUrl)
                            },
                            onToggleLike = { viewModel.toggleLike(it) },
                            onDoubleTapLike = { viewModel.ensureLiked(it) },
                            onToggleDislike = { viewModel.toggleDislike(it) },
                            onOpenComments = { target ->
                                commentsTarget = target
                                viewModel.openComments(target)
                            },
                            onOpenPlaylistPicker = { playlistTarget = it },
                            onShareVideo = { viewModel.recordShare(it.id) },
                            onOpenShareSheet = { shareTarget = it },
                            onOpenDownload = { downloadTarget = it },
                            onOpenGemini = { viewModel.openGeminiSummary(it) },
                            onOpenSoundTrends = {
                                viewModel.setTabVisibility(false)
                                onOpenSoundTrends()
                            }
                        )
                    }

                    ShortsTopTab.FOR_YOU -> {
                        ForYouFeed(
                            state = state,
                            savedVideoIds = savedVideoIds,
                            savedVideoCounts = savedVideoCounts,
                            shortsPlayer = viewModel.shortsPlayer,
                            shouldPlay = shouldPlayShorts && activeTopTab == ShortsTopTab.FOR_YOU,
                            bottomContentPadding = bottomContentPadding,
                            showStandaloneHeader = false,
                            onBack = null,
                            onRetryFeed = { viewModel.loadShorts(reset = true) },
                            onPageSelected = { viewModel.onPageSelected(it) },
                            onLoadMore = { viewModel.loadShorts(reset = false) },
                            onRegisterAdvanceCallback = { cb ->
                                viewModel.setAdvanceCallbackForTab(ShortsTopTab.FOR_YOU, cb)
                            },
                            onExplicitStartShort = onExplicitStartShort,
                            onEnableVisibility = { viewModel.setTabVisibility(true) },
                            onTogglePlayPause = { viewModel.togglePlayPause() },
                            onRetryActive = { viewModel.retryActiveShortForTab(ShortsTopTab.FOR_YOU) },
                            onOpenChannel = { chUrl ->
                                viewModel.setTabVisibility(false)
                                onOpenChannel(chUrl)
                            },
                            onToggleLike = { viewModel.toggleLike(it) },
                            onDoubleTapLike = { viewModel.ensureLiked(it) },
                            onToggleDislike = { viewModel.toggleDislike(it) },
                            onOpenComments = { target ->
                                commentsTarget = target
                                viewModel.openComments(target)
                            },
                            onOpenPlaylistPicker = { playlistTarget = it },
                            onShareVideo = { viewModel.recordShare(it.id) },
                            onOpenShareSheet = { shareTarget = it },
                            onOpenDownload = { downloadTarget = it },
                            onOpenGemini = { viewModel.openGeminiSummary(it) },
                            onOpenSoundTrends = {
                                viewModel.setTabVisibility(false)
                                onOpenSoundTrends()
                            }
                        )
                    }
                }
            }

            ShortsTopTabs(
                selectedTab = activeTopTab,
                onSelectTab = { selected ->
                    viewModel.selectTopTab(selected)
                    scope.launch {
                        if (horizontalPagerState.currentPage != selected.pageIndex) {
                            horizontalPagerState.animateScrollToPage(selected.pageIndex)
                        }
                    }
                },
                onOpenLive = {
                    viewModel.setTabVisibility(false)
                    onOpenLiveFeed()
                },
                onOpenSearch = {
                    viewModel.setTabVisibility(false)
                    onOpenSearch()
                },
                modifier = Modifier.align(Alignment.TopCenter)
            )
        }
    }

    // Share bottom sheet containing Download ("Videonu yüklə") & Ask ("Soruşun")
    shareTarget?.let { target ->
        ShortsShareBottomSheet(
            video = target,
            onShareExternal = {
                viewModel.recordShare(target.id)
                val send = Intent(Intent.ACTION_SEND).apply {
                    type = "text/plain"
                    putExtra(Intent.EXTRA_TEXT, "${target.title}\n${target.url}")
                }
                context.startActivity(Intent.createChooser(send, "Paylaşın"))
                shareTarget = null
            },
            onCopyLink = {
                val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                cm?.setPrimaryClip(ClipData.newPlainText("YouTube Short", target.url))
                Toast.makeText(context, "Keçid kopyalandı", Toast.LENGTH_SHORT).show()
                shareTarget = null
            },
            onDownload = {
                shareTarget = null
                downloadTarget = target.copy(isShort = true)
            },
            onAsk = {
                shareTarget = null
                viewModel.openGeminiSummary(target)
            },
            onDismiss = { shareTarget = null }
        )
    }

    commentsTarget?.let { target ->
        CommentsBottomSheet(
            commentsState = commentsState,
            totalCountHint = target.commentCount,
            onSelectFilter = { viewModel.selectCommentFilter(it) },
            onOpenTopic = { viewModel.openCommentTopic(it) },
            onCloseTopic = { viewModel.closeCommentTopic() },
            onLoadMore = { viewModel.loadMoreComments(target) },
            onRetry = { viewModel.retryComments() },
            onToggleReplies = { viewModel.toggleCommentReplies(it) },
            onLoadMoreReplies = { viewModel.loadMoreCommentReplies(it) },
            onSeekTimestampMs = { ms -> viewModel.seekActiveShortAndPlay(ms) },
            onOpenChannel = { chUrl ->
                commentsTarget = null
                viewModel.setTabVisibility(false)
                onOpenChannel(chUrl)
            },
            onDismiss = { commentsTarget = null },
            isSignedIn = viewModel.isSignedInForAccountActions,
            onSubmitComment = { viewModel.submitComment(it) },
            onStartReply = { viewModel.startReplyingToComment(it) },
            onCancelReply = { viewModel.cancelReplyingToComment() },
            onDeleteComment = { comment, parentId -> viewModel.deleteComment(comment, parentId) },
            onClearActionFeedback = { viewModel.clearCommentFeedback() }
        )
    }

    playlistTarget?.let { target ->
        val memberPlaylistIds by remember(target.id) {
            viewModel.observePlaylistIdsForVideo(target.id)
        }.collectAsStateWithLifecycle(initialValue = emptySet())
        LaunchedEffect(target.id) {
            viewModel.openPlaylistPicker(target)
        }
        PlaylistPickerSheet(
            video = target,
            playlists = playlists,
            onAddToPlaylist = { pid, v -> viewModel.addToPlaylist(pid, v) },
            onCreatePlaylistAndAdd = { name, v -> viewModel.createPlaylistAndAdd(name, v) },
            onDismiss = { playlistTarget = null },
            memberPlaylistIds = memberPlaylistIds,
            isSyncing = isSyncingPlaylists,
            isSignedIn = viewModel.isSignedInForAccountActions,
            onTogglePlaylist = { pl, shouldAdd -> viewModel.toggleVideoInPlaylist(pl, target, shouldAdd) }
        )
    }

    state.selectedGeminiVideo?.let { geminiVideo ->
        GeminiBottomSheet(
            video = geminiVideo,
            isLoading = state.isGeminiLoading,
            summaryText = state.geminiSummaryText,
            onDismiss = { viewModel.dismissGeminiSummary() }
        )
    }

    downloadTarget?.let { target ->
        DownloadBottomSheet(
            video = target,
            preloadedComments = if (commentsState.videoId == target.id) commentsState.activeComments else emptyList(),
            onOpenDownloads = {
                downloadTarget = null
                viewModel.setTabVisibility(false)
                onOpenDownloads()
            },
            onDownloadStarted = { msg ->
                Toast.makeText(context, msg, Toast.LENGTH_SHORT).show()
            },
            onDismiss = { downloadTarget = null }
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ShortsShareBottomSheet(
    video: VideoItem,
    onShareExternal: () -> Unit,
    onCopyLink: () -> Unit,
    onDownload: () -> Unit,
    onAsk: () -> Unit,
    onDismiss: () -> Unit
) {
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        containerColor = Color(0xFF181A24),
        modifier = Modifier.testTag("shorts_share_sheet")
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 18.dp)
                .padding(bottom = 24.dp)
                .navigationBarsPadding()
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.fillMaxWidth()
            ) {
                AsyncImage(
                    model = video.thumbnailUrl,
                    contentDescription = video.title,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier
                        .size(48.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .background(Color.White.copy(alpha = 0.08f))
                )
                Spacer(modifier = Modifier.width(12.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = video.title,
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold,
                        color = Color.White,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = video.channelName,
                        style = MaterialTheme.typography.bodySmall,
                        color = Color.White.copy(alpha = 0.68f),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            Spacer(modifier = Modifier.height(14.dp))
            HorizontalDivider(color = Color.White.copy(alpha = 0.1f))
            Spacer(modifier = Modifier.height(10.dp))

            // Primary share actions row inside Share sheet
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                ShortsShareRowAction(
                    title = "Cəld paylaşım",
                    subtitle = "Digər tətbiqlər",
                    painter = painterResource(id = R.drawable.ic_share_curved),
                    tint = Color.White,
                    bgColor = Color.White.copy(alpha = 0.12f),
                    onClick = onShareExternal,
                    testTag = "shorts_share_external_${video.id}",
                    modifier = Modifier.weight(1f)
                )
                ShortsShareRowAction(
                    title = "Linki kopyalayın",
                    subtitle = "Linki saxla",
                    icon = Icons.Outlined.ContentCopy,
                    tint = Color.White,
                    bgColor = Color.White.copy(alpha = 0.12f),
                    onClick = onCopyLink,
                    testTag = "shorts_share_copy_${video.id}",
                    modifier = Modifier.weight(1f)
                )
            }

            Spacer(modifier = Modifier.height(10.dp))

            // Moved here from Shorts right-side rail: Download ("Videonu yüklə") & Ask ("Soruşun")
            ShortsShareListOption(
                title = "Videonu yüklə",
                subtitle = "Oflayn izləmək üçün yadda saxlayın",
                icon = Icons.Filled.Download,
                iconTint = Color(0xFFFACC15),
                onClick = onDownload,
                testTag = "shorts_download_${video.id}"
            )
            Spacer(modifier = Modifier.height(6.dp))
            ShortsShareListOption(
                title = "Soruşun",
                subtitle = "Video haqqında qısa təhlil və məlumat",
                painter = painterResource(id = R.drawable.ic_ask_ai_star),
                iconTint = Color(0xFF8AB4F8),
                onClick = onAsk,
                testTag = "shorts_gemini_${video.id}"
            )
        }
    }
}

@Composable
private fun ShortsShareRowAction(
    title: String,
    subtitle: String,
    tint: Color,
    bgColor: Color,
    onClick: () -> Unit,
    testTag: String,
    modifier: Modifier = Modifier,
    icon: ImageVector? = null,
    painter: Painter? = null
) {
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(16.dp))
            .background(bgColor)
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 14.dp)
            .testTag(testTag),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        if (painter != null) {
            Icon(painter = painter, contentDescription = title, tint = tint, modifier = Modifier.size(24.dp))
        } else if (icon != null) {
            Icon(imageVector = icon, contentDescription = title, tint = tint, modifier = Modifier.size(24.dp))
        }
        Spacer(modifier = Modifier.height(6.dp))
        Text(
            text = title,
            style = MaterialTheme.typography.labelLarge,
            fontWeight = FontWeight.SemiBold,
            color = Color.White,
            maxLines = 1
        )
        Text(
            text = subtitle,
            style = MaterialTheme.typography.labelSmall,
            color = Color.White.copy(alpha = 0.65f),
            maxLines = 1
        )
    }
}

@Composable
private fun ShortsShareListOption(
    title: String,
    subtitle: String,
    iconTint: Color,
    onClick: () -> Unit,
    testTag: String,
    icon: ImageVector? = null,
    painter: Painter? = null
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(Color.White.copy(alpha = 0.08f))
            .clickable(onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 12.dp)
            .testTag(testTag),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier
                .size(40.dp)
                .clip(CircleShape)
                .background(iconTint.copy(alpha = 0.16f)),
            contentAlignment = Alignment.Center
        ) {
            if (painter != null) {
                Icon(painter = painter, contentDescription = title, tint = iconTint, modifier = Modifier.size(22.dp))
            } else if (icon != null) {
                Icon(imageVector = icon, contentDescription = title, tint = iconTint, modifier = Modifier.size(22.dp))
            }
        }
        Spacer(modifier = Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.bodyLarge,
                fontWeight = FontWeight.SemiBold,
                color = Color.White
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = Color.White.copy(alpha = 0.68f),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun GeminiBottomSheet(
    video: VideoItem,
    isLoading: Boolean,
    summaryText: String?,
    onDismiss: () -> Unit
) {
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        containerColor = Color(0xFF1E1E2C)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(24.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    painter = painterResource(id = R.drawable.ic_ask_ai_star),
                    contentDescription = "Soruşun",
                    tint = Color(0xFF8AB4F8),
                    modifier = Modifier.size(28.dp)
                )
                Spacer(modifier = Modifier.width(10.dp))
                Text(
                    text = "Soruşun & Təhlil",
                    style = MaterialTheme.typography.titleLarge,
                    color = Color.White,
                    fontWeight = FontWeight.Bold
                )
            }
            Spacer(modifier = Modifier.height(16.dp))
            if (isLoading) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(120.dp),
                    contentAlignment = Alignment.Center
                ) {
                    CupertinoActivityIndicator(size = 32.dp, color = CrimsonCoral)
                }
            } else {
                Text(
                    text = summaryText ?: "Məlumat mövcud deyil.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = Color.White.copy(alpha = 0.9f)
                )
            }
            Spacer(modifier = Modifier.height(32.dp))
        }
    }
}
