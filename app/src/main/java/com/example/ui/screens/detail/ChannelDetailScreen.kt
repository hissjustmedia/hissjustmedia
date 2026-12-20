package com.example.ui.screens.detail

import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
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
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.YouTubeGoApp
import com.example.data.local.SubscribedChannelEntity
import com.example.data.model.ChannelTabType
import com.example.data.model.VideoItem
import com.example.ui.components.CupertinoActivityIndicator
import com.example.ui.components.GlassCompactVideoRow
import com.example.ui.components.GlassPlaylistCard
import com.example.ui.components.GlassVideoCard
import com.example.ui.components.LiquidGlassBackdrop
import com.example.ui.components.LiquidGlassButton
import com.example.ui.components.LiquidGlassCard
import com.example.ui.components.LiquidGlassIconButton
import com.example.ui.theme.LocalAppStrings
import com.example.ui.theme.LocalLiquidGlassColors
import kotlinx.coroutines.launch

@Composable
fun ChannelDetailScreen(
    channelUrl: String,
    onBack: () -> Unit,
    onPlayVideo: (VideoItem) -> Unit,
    initialTab: String = "HOME",
    onOpenPlaylist: (String) -> Unit = {},
    onOpenChannel: (String) -> Unit = {},
    onOpenShortsVideo: (VideoItem, List<VideoItem>) -> Unit = { v, _ -> onPlayVideo(v) }
) {
    val context = LocalContext.current
    val app = context.applicationContext as YouTubeGoApp
    val glass = LocalLiquidGlassColors.current
    val strings = LocalAppStrings.current
    val scope = rememberCoroutineScope()
    val density = LocalDensity.current

    val channelViewModel: ChannelViewModel = viewModel(
        key = "channel_vm_${channelUrl}_${initialTab}",
        factory = ChannelViewModel.Factory(app, channelUrl, initialTab)
    )
    val uiState by channelViewModel.uiState.collectAsStateWithLifecycle()

    var showAboutScreen by remember(channelUrl, initialTab) {
        mutableStateOf(initialTab.equals("ABOUT", ignoreCase = true))
    }
    var followOverlaySection by remember(channelUrl) {
        mutableStateOf<ChannelFollowSection?>(null)
    }
    var zoomViewerData by remember { mutableStateOf<Triple<String, String, String>?>(null) }
    var notificationsEnabled by remember(channelUrl) { mutableStateOf(false) }

    val profile = uiState.profile
    val resolvedChannelId = remember(profile?.channelId, channelUrl) {
        profile?.channelId?.takeIf { it.startsWith("UC") }
            ?: com.example.data.api.YouTubeDataApiParser.extractChannelId(channelUrl).takeIf { it.startsWith("UC") }
            ?: ""
    }
    val canonicalSubUrl = remember(resolvedChannelId, channelUrl) {
        if (resolvedChannelId.isNotBlank()) {
            "https://www.youtube.com/channel/$resolvedChannelId"
        } else {
            channelUrl
        }
    }
    val activeAccountId by app.authRepository.activeAccountId.collectAsStateWithLifecycle()
    val isSubscribedCanonical by remember(canonicalSubUrl, resolvedChannelId, activeAccountId) {
        app.database.subscriptionDao().observeIsSubscribed(canonicalSubUrl, resolvedChannelId, activeAccountId)
    }.collectAsStateWithLifecycle(initialValue = false)
    val isSubscribedRaw by remember(channelUrl, resolvedChannelId, activeAccountId) {
        app.database.subscriptionDao().observeIsSubscribed(channelUrl, resolvedChannelId, activeAccountId)
    }.collectAsStateWithLifecycle(initialValue = false)
    val isSubscribed = isSubscribedCanonical || isSubscribedRaw

    val toggleSubscribe: () -> Unit = {
        val currentProfile = profile
        if (currentProfile != null) {
            val targetSubscribe = !isSubscribed
            scope.launch {
                val res = app.accountRepository.toggleChannelSubscription(
                    channelUrlOrId = resolvedChannelId.ifBlank { canonicalSubUrl },
                    channelName = currentProfile.name,
                    avatarUrl = currentProfile.avatarUrl,
                    shouldSubscribe = targetSubscribe
                )
                res.onSuccess { subscribed ->
                    if (!subscribed) notificationsEnabled = false
                    Toast.makeText(
                        context,
                        if (subscribed) "${currentProfile.name} • Abunəsən" else "Abunəlikdən çıxarıldı",
                        Toast.LENGTH_SHORT
                    ).show()
                }.onFailure { err ->
                    Toast.makeText(
                        context,
                        err.message ?: "Abunəlik əməliyyatı uğursuz oldu.",
                        Toast.LENGTH_SHORT
                    ).show()
                }
            }
        }
    }

    val openExternalUrl: (String) -> Unit = { targetUrl ->
        runCatching {
            val intent = Intent(Intent.ACTION_VIEW, Uri.parse(targetUrl)).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(intent)
        }.onFailure {
            Toast.makeText(context, "Link açıla bilmədi", Toast.LENGTH_SHORT).show()
        }
    }

    val shareChannel: () -> Unit = {
        val url = profile?.canonicalUrl?.ifBlank { channelUrl } ?: channelUrl
        val shareIntent = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_TEXT, url)
        }
        runCatching {
            context.startActivity(Intent.createChooser(shareIntent, "Kanalı paylaş"))
        }
    }

    BackHandler {
        when {
            zoomViewerData != null -> zoomViewerData = null
            uiState.activeCommentPost != null -> channelViewModel.closePostComments()
            followOverlaySection != null -> followOverlaySection = null
            showAboutScreen -> showAboutScreen = false
            else -> onBack()
        }
    }

    LiquidGlassBackdrop(modifier = Modifier.fillMaxSize()) {
        when {
            uiState.isLoadingProfile -> {
                Box(modifier = Modifier.fillMaxSize()) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .statusBarsPadding()
                            .padding(horizontal = 16.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        LiquidGlassIconButton(onClick = onBack) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                                contentDescription = strings.back,
                                tint = glass.textPrimary
                            )
                        }
                    }
                    Box(
                        modifier = Modifier.fillMaxSize(),
                        contentAlignment = Alignment.Center
                    ) {
                        CupertinoActivityIndicator(size = 34.dp)
                    }
                }
            }

            uiState.error != null && profile == null -> {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .statusBarsPadding()
                        .navigationBarsPadding()
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        LiquidGlassIconButton(onClick = onBack) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                                contentDescription = strings.back,
                                tint = glass.textPrimary
                            )
                        }
                    }
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(24.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        LiquidGlassCard(
                            shape = RoundedCornerShape(22.dp),
                            contentPadding = PaddingValues(20.dp)
                        ) {
                            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                Text(uiState.error.orEmpty(), color = glass.textPrimary)
                                Spacer(modifier = Modifier.height(12.dp))
                                LiquidGlassButton(
                                    onClick = { channelViewModel.loadChannelProfile() },
                                    isAccent = true
                                ) {
                                    Text(strings.retry, color = Color.White)
                                }
                            }
                        }
                    }
                }
            }

            profile != null -> {
                val listState = rememberLazyListState()
                val hasBanner = profile.bannerUrl.isNotBlank()
                var stickyTopBarHeightPx by remember { mutableIntStateOf(0) }
                var headerHeightPx by remember { mutableIntStateOf(0) }
                val collapseThresholdPx = remember(density, hasBanner) {
                    with(density) { (if (hasBanner) 140.dp else 135.dp).roundToPx() }
                }
                val showCollapsedBar by remember(collapseThresholdPx) {
                    derivedStateOf {
                        listState.firstVisibleItemIndex > 0 ||
                            listState.firstVisibleItemScrollOffset > collapseThresholdPx
                    }
                }
                val showPinnedTabBar by remember(uiState.visibleTabs.isNotEmpty()) {
                    derivedStateOf {
                        if (uiState.visibleTabs.isEmpty()) {
                            false
                        } else {
                            val tabItem = listState.layoutInfo.visibleItemsInfo
                                .firstOrNull { it.key == "channel_tab_strip" }
                            if (tabItem != null) {
                                stickyTopBarHeightPx > 0 && tabItem.offset <= stickyTopBarHeightPx
                            } else {
                                listState.firstVisibleItemIndex >= 2
                            }
                        }
                    }
                }

                val selectedTab = uiState.selectedTab
                val tabState = uiState.tabStates[selectedTab] ?: ChannelTabContentState()

                LaunchedEffect(selectedTab) {
                    if (listState.firstVisibleItemIndex > 1) {
                        val targetOffset = (headerHeightPx - stickyTopBarHeightPx).coerceAtLeast(0)
                        listState.scrollToItem(0, targetOffset)
                    }
                }

                // Infinite Scroll observer (tracks continuation cursors + fallback flags so subsequent pages re-trigger)
                LaunchedEffect(
                    listState,
                    selectedTab,
                    tabState.hasMore,
                    tabState.isLoadingMore,
                    tabState.isLoadingInitial,
                    tabState.nextContinuation,
                    tabState.dataApiNextToken,
                    tabState.newPipeNextPage,
                    tabState.hasTriedNewPipeFallback,
                    tabState.videos.size,
                    tabState.playlists.size,
                    tabState.posts.size
                ) {
                    snapshotFlow {
                        val info = listState.layoutInfo
                        val total = info.totalItemsCount
                        val lastVisible = info.visibleItemsInfo.lastOrNull()?.index ?: 0
                        total > 2 && lastVisible >= total - 5
                    }.collect { nearEnd ->
                        if (nearEnd &&
                            selectedTab != ChannelTabType.HOME &&
                            tabState.hasMore &&
                            !tabState.isLoadingInitial &&
                            !tabState.isLoadingMore
                        ) {
                            channelViewModel.loadNextPage(selectedTab)
                        }
                    }
                }

                Box(modifier = Modifier.fillMaxSize()) {
                    LazyColumn(
                        state = listState,
                        modifier = Modifier
                            .fillMaxSize()
                            .navigationBarsPadding()
                            .testTag("channel_detail_list"),
                        contentPadding = PaddingValues(bottom = 84.dp)
                    ) {
                        // Item 0: Adaptive Channel Header (Banner fades/scrolls away naturally)
                        item(key = "channel_header") {
                            ChannelProfileHeaderSection(
                                profile = profile,
                                isSubscribed = isSubscribed,
                                notificationsEnabled = notificationsEnabled,
                                onToggleSubscribe = toggleSubscribe,
                                onToggleNotifications = {
                                    notificationsEnabled = !notificationsEnabled
                                    Toast.makeText(
                                        context,
                                        if (notificationsEnabled) "Kanal bildirişləri aktiv edildi" else "Bildirişlər söndürüldü",
                                        Toast.LENGTH_SHORT
                                    ).show()
                                },
                                onShareChannel = shareChannel,
                                onOpenMessage = openExternalUrl,
                                onOpenAbout = { showAboutScreen = true },
                                onOpenBannerFullscreen = {
                                    val url = profile.highResBannerUrl.ifBlank { profile.bannerUrl }
                                    if (url.isNotBlank()) {
                                        zoomViewerData = Triple(url, "${profile.name} • Banner", "${profile.name}_banner")
                                    }
                                },
                                onOpenAvatarFullscreen = {
                                    val url = profile.highResAvatarUrl.ifBlank { profile.avatarUrl }
                                    if (url.isNotBlank()) {
                                        zoomViewerData = Triple(url, "${profile.name} • Profil şəkli", "${profile.name}_avatar")
                                    }
                                },
                                onOpenFollowing = { followOverlaySection = ChannelFollowSection.FOLLOWING },
                                onOpenFollowers = { followOverlaySection = ChannelFollowSection.FOLLOWERS },
                                modifier = Modifier.onSizeChanged { headerHeightPx = it.height }
                            )
                        }

                        // Item 1: Ordered Channel Tabs
                        if (uiState.visibleTabs.isNotEmpty()) {
                            item(key = "channel_tab_strip") {
                                ChannelTabBar(
                                    tabs = uiState.visibleTabs,
                                    selectedTab = selectedTab,
                                    onSelectTab = { tab -> channelViewModel.selectTab(tab) }
                                )
                            }
                        }

                        // Item 2: Tab-specific filter bar
                        when (selectedTab) {
                            ChannelTabType.VIDEOS -> {
                                item(key = "videos_filter_bar") {
                                    ChannelVideosFilterBar(
                                        selectedFilter = uiState.videoFilter,
                                        onSelectFilter = { channelViewModel.selectVideoFilter(it) },
                                        showUnlistedFilter = uiState.hasUnlistedVideos
                                    )
                                }
                            }
                            ChannelTabType.SHORTS -> {
                                item(key = "shorts_filter_bar") {
                                    ChannelVideosFilterBar(
                                        selectedFilter = uiState.shortsFilter,
                                        onSelectFilter = { channelViewModel.selectShortsFilter(it) },
                                        showUnlistedFilter = uiState.hasUnlistedShorts
                                    )
                                }
                            }
                            ChannelTabType.LIVE -> {
                                item(key = "live_filter_bar") {
                                    ChannelLiveFilterBar(
                                        selectedFilter = uiState.liveFilter,
                                        onSelectFilter = { channelViewModel.selectLiveFilter(it) }
                                    )
                                }
                            }
                            ChannelTabType.PLAYLISTS -> {
                                item(key = "playlist_filter_bar") {
                                    ChannelPlaylistFilterBar(
                                        selectedFilter = uiState.playlistFilter,
                                        onSelectFilter = { channelViewModel.selectPlaylistFilter(it) }
                                    )
                                }
                            }
                            else -> Unit
                        }

                        // Tab Content
                        when (selectedTab) {
                            ChannelTabType.HOME -> {
                                val trailer = profile.trailerVideo
                                if (trailer != null) {
                                    item(key = "home_trailer_${trailer.id}") {
                                        Box(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .padding(vertical = 8.dp)
                                        ) {
                                            GlassVideoCard(
                                                video = trailer,
                                                badgeLabel = "Kanal treyleri",
                                                onClick = { onPlayVideo(trailer) }
                                            )
                                        }
                                    }
                                }
                                if (profile.homeShelves.isNotEmpty()) {
                                    itemsIndexed(
                                        items = profile.homeShelves,
                                        key = { idx, shelf -> "shelf_${idx}_${shelf.id}" }
                                    ) { _, shelf ->
                                        ChannelHomeShelfSection(
                                            shelf = shelf,
                                            onPlayVideo = onPlayVideo,
                                            onOpenShort = { clicked -> onOpenShortsVideo(clicked, shelf.videos) },
                                            onOpenPlaylist = onOpenPlaylist,
                                            onOpenChannel = onOpenChannel
                                        )
                                    }
                                } else if (trailer == null) {
                                    item(key = "home_empty") {
                                        Box(modifier = Modifier.padding(16.dp)) {
                                            ChannelEmptyStateCard("Əsas səhifədə göstəriləcək bölmə tapılmadı.")
                                        }
                                    }
                                }
                            }

                            ChannelTabType.VIDEOS -> {
                                if (tabState.isLoadingInitial) {
                                    item(key = "videos_loading") {
                                        Box(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .padding(vertical = 48.dp),
                                            contentAlignment = Alignment.Center
                                        ) {
                                            CupertinoActivityIndicator(size = 30.dp)
                                        }
                                    }
                                } else if (tabState.videos.isEmpty()) {
                                    item(key = "videos_empty") {
                                        val msg = if (uiState.videoFilter.name == "UNLISTED") {
                                            "Kanalın ictimai playlistlərində siyahılaşdırılmış (Unlisted) video tapılmadı."
                                        } else {
                                            "Bu kanalda adi video tapılmadı."
                                        }
                                        Box(modifier = Modifier.padding(16.dp)) {
                                            ChannelEmptyStateCard(msg)
                                        }
                                    }
                                } else {
                                    itemsIndexed(
                                        items = tabState.videos,
                                        key = { idx, vid -> "vid_${idx}_${vid.id}" }
                                    ) { _, video ->
                                        Box(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .widthIn(max = 680.dp)
                                                .padding(horizontal = 16.dp, vertical = 5.dp)
                                        ) {
                                            GlassCompactVideoRow(
                                                video = video,
                                                onClick = { onPlayVideo(video) }
                                            )
                                        }
                                    }
                                }
                            }

                            ChannelTabType.SHORTS -> {
                                if (tabState.isLoadingInitial) {
                                    item(key = "shorts_loading") {
                                        Box(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .padding(vertical = 48.dp),
                                            contentAlignment = Alignment.Center
                                        ) {
                                            CupertinoActivityIndicator(size = 30.dp)
                                        }
                                    }
                                } else if (tabState.videos.isEmpty()) {
                                    item(key = "shorts_empty") {
                                        val msg = if (uiState.shortsFilter.name == "UNLISTED") {
                                            "Siyahılaşdırılmış Shorts videosu tapılmadı."
                                        } else {
                                            "Bu kanalda Shorts videosu tapılmadı."
                                        }
                                        Box(modifier = Modifier.padding(16.dp)) {
                                            ChannelEmptyStateCard(msg)
                                        }
                                    }
                                } else {
                                    val chunkedRows = tabState.videos.chunked(3)
                                    itemsIndexed(
                                        items = chunkedRows,
                                        key = { idx, row -> "shorts_row_${idx}_${row.first().id}" }
                                    ) { _, rowItems ->
                                        Box(modifier = Modifier.padding(vertical = 1.5.dp)) {
                                            ChannelShortsGridRow(
                                                rowItems = rowItems,
                                                onOpenShort = { clicked -> onOpenShortsVideo(clicked, tabState.videos) }
                                            )
                                        }
                                    }
                                }
                            }

                            ChannelTabType.LIVE -> {
                                if (tabState.isLoadingInitial) {
                                    item(key = "live_loading") {
                                        Box(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .padding(vertical = 48.dp),
                                            contentAlignment = Alignment.Center
                                        ) {
                                            CupertinoActivityIndicator(size = 30.dp)
                                        }
                                    }
                                } else if (tabState.videos.isEmpty()) {
                                    item(key = "live_empty") {
                                        Box(modifier = Modifier.padding(16.dp)) {
                                            ChannelEmptyStateCard("Seçilmiş filtr üzrə canlı yayım tapılmadı.")
                                        }
                                    }
                                } else {
                                    itemsIndexed(
                                        items = tabState.videos,
                                        key = { idx, liveVid -> "live_${idx}_${liveVid.id}" }
                                    ) { _, liveVideo ->
                                        Box(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .padding(horizontal = 16.dp, vertical = 5.dp)
                                        ) {
                                            GlassCompactVideoRow(
                                                video = liveVideo,
                                                onClick = { onPlayVideo(liveVideo) }
                                            )
                                        }
                                    }
                                }
                            }

                            ChannelTabType.RELEASES -> {
                                if (tabState.isLoadingInitial) {
                                    item(key = "releases_loading") {
                                        Box(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .padding(vertical = 48.dp),
                                            contentAlignment = Alignment.Center
                                        ) {
                                            CupertinoActivityIndicator(size = 30.dp)
                                        }
                                    }
                                } else if (tabState.playlists.isEmpty()) {
                                    val homeReleaseShelves = profile.homeShelves.filter { it.isReleaseShelf }
                                    if (homeReleaseShelves.isNotEmpty()) {
                                        itemsIndexed(
                                            items = homeReleaseShelves,
                                            key = { idx, shelf -> "rel_shelf_${idx}_${shelf.id}" }
                                        ) { _, shelf ->
                                            ChannelHomeShelfSection(
                                                shelf = shelf,
                                                onPlayVideo = onPlayVideo,
                                                onOpenShort = { clicked -> onOpenShortsVideo(clicked, shelf.videos) },
                                                onOpenPlaylist = onOpenPlaylist,
                                                onOpenChannel = onOpenChannel
                                            )
                                        }
                                    } else {
                                        item(key = "releases_empty") {
                                            Box(modifier = Modifier.padding(16.dp)) {
                                                ChannelEmptyStateCard("Rəsmi buraxılış tapılmadı.")
                                            }
                                        }
                                    }
                                } else {
                                    itemsIndexed(
                                        items = tabState.playlists,
                                        key = { idx, pl -> "rel_${idx}_${pl.id}" }
                                    ) { _, pl ->
                                        Box(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .padding(horizontal = 16.dp, vertical = 5.dp)
                                        ) {
                                            GlassPlaylistCard(
                                                playlist = pl,
                                                onClick = { onOpenPlaylist(pl.url) }
                                            )
                                        }
                                    }
                                }
                            }

                            ChannelTabType.PODCASTS,
                            ChannelTabType.PLAYLISTS -> {
                                if (tabState.isLoadingInitial) {
                                    item(key = "pl_loading") {
                                        Box(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .padding(vertical = 48.dp),
                                            contentAlignment = Alignment.Center
                                        ) {
                                            CupertinoActivityIndicator(size = 30.dp)
                                        }
                                    }
                                } else if (tabState.playlists.isEmpty()) {
                                    item(key = "pl_empty") {
                                        Box(modifier = Modifier.padding(16.dp)) {
                                            ChannelEmptyStateCard(
                                                if (selectedTab == ChannelTabType.PODCASTS) {
                                                    "Bu kanalda podkast tapılmadı."
                                                } else {
                                                    "Bu kanalda playlist tapılmadı."
                                                }
                                            )
                                        }
                                    }
                                } else {
                                    itemsIndexed(
                                        items = tabState.playlists,
                                        key = { idx, pl -> "pl_${selectedTab.name}_${idx}_${pl.id}" }
                                    ) { _, pl ->
                                        Box(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .padding(horizontal = 16.dp, vertical = 5.dp)
                                        ) {
                                            GlassPlaylistCard(
                                                playlist = pl,
                                                onClick = { onOpenPlaylist(pl.url) }
                                            )
                                        }
                                    }
                                }
                            }

                            ChannelTabType.POSTS,
                            ChannelTabType.COMMUNITY -> {
                                if (tabState.isLoadingInitial) {
                                    item(key = "posts_loading") {
                                        Box(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .padding(vertical = 48.dp),
                                            contentAlignment = Alignment.Center
                                        ) {
                                            CupertinoActivityIndicator(size = 30.dp)
                                        }
                                    }
                                } else if (tabState.posts.isEmpty()) {
                                    item(key = "posts_empty") {
                                        Box(modifier = Modifier.padding(16.dp)) {
                                            ChannelEmptyStateCard("Bu bölmədə paylaşım tapılmadı.")
                                        }
                                    }
                                } else {
                                    itemsIndexed(
                                        items = tabState.posts,
                                        key = { idx, post -> "post_${selectedTab.name}_${idx}_${post.id}" }
                                    ) { _, post ->
                                        Box(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .padding(horizontal = 16.dp, vertical = 6.dp)
                                        ) {
                                            RichCommunityPostCard(
                                                post = post,
                                                onOpenLinkedVideo = onPlayVideo,
                                                onOpenImageViewer = { imgUrl, title ->
                                                    zoomViewerData = Triple(imgUrl, title, "${title}_post")
                                                },
                                                onOpenComments = { p ->
                                                    channelViewModel.openPostComments(p)
                                                },
                                                onOpenChannel = onOpenChannel
                                            )
                                        }
                                    }
                                }
                            }
                        }

                        // Infinite Scroll Bottom Pagination Indicator
                        if (tabState.isLoadingMore) {
                            item(key = "tab_loading_more") {
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(vertical = 18.dp),
                                    contentAlignment = Alignment.Center
                                ) {
                                    CupertinoActivityIndicator(size = 24.dp)
                                }
                            }
                        } else if (tabState.hasMore && selectedTab != ChannelTabType.HOME && !tabState.isLoadingInitial) {
                            item(key = "tab_load_more_button") {
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(vertical = 14.dp),
                                    contentAlignment = Alignment.Center
                                ) {
                                    LiquidGlassButton(
                                        onClick = { channelViewModel.loadNextPage(selectedTab) },
                                        modifier = Modifier.testTag("channel_load_more_button")
                                    ) {
                                        Text("Daha çox yüklə", color = glass.textPrimary)
                                    }
                                }
                            }
                        }
                    }

                    // Sticky / Collapsing Top Navigation Bar + Optional Pinned Tab Bar
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .align(Alignment.TopCenter)
                    ) {
                        ChannelStickyTopBar(
                            profile = profile,
                            showCollapsedBar = showCollapsedBar,
                            showBottomDivider = !showPinnedTabBar,
                            isSubscribed = isSubscribed,
                            notificationsEnabled = notificationsEnabled,
                            onBack = onBack,
                            onToggleSubscribe = toggleSubscribe,
                            onToggleNotifications = {
                                notificationsEnabled = !notificationsEnabled
                                Toast.makeText(
                                    context,
                                    if (notificationsEnabled) "Kanal bildirişləri aktiv edildi" else "Bildirişlər söndürüldü",
                                    Toast.LENGTH_SHORT
                                ).show()
                            },
                            onShareChannel = shareChannel,
                            onOpenAbout = { showAboutScreen = true },
                            onOpenFollowing = { followOverlaySection = ChannelFollowSection.FOLLOWING },
                            modifier = Modifier.onSizeChanged { stickyTopBarHeightPx = it.height }
                        )

                        AnimatedVisibility(
                            visible = showPinnedTabBar && uiState.visibleTabs.isNotEmpty(),
                            enter = fadeIn(),
                            exit = fadeOut()
                        ) {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .background(glass.backgroundTop)
                                    .testTag("channel_pinned_tab_bar")
                            ) {
                                ChannelTabBar(
                                    tabs = uiState.visibleTabs,
                                    selectedTab = selectedTab,
                                    onSelectTab = { tab -> channelViewModel.selectTab(tab) }
                                )
                            }
                        }
                    }
                }
            }
        }

        // Fullscreen About Page Overlay
        if (showAboutScreen && profile != null) {
            ChannelAboutFullScreen(
                profile = profile,
                onBack = { showAboutScreen = false },
                onOpenUrl = openExternalUrl
            )
        }

        // Fullscreen Following / Followers Overlay
        if (followOverlaySection != null && profile != null) {
            ChannelFollowScreen(
                profile = profile,
                initialSection = followOverlaySection!!,
                onBack = { followOverlaySection = null },
                onOpenChannel = { targetChannelUrl ->
                    followOverlaySection = null
                    onOpenChannel(targetChannelUrl)
                }
            )
        }

        // Fullscreen Zoomable & Downloadable Image Viewer (Banner / Avatar / Post Image)
        if (zoomViewerData != null) {
            val (imgUrl, imgTitle, prefix) = zoomViewerData!!
            ZoomableImageViewerDialog(
                imageUrl = imgUrl,
                title = imgTitle,
                filePrefix = prefix,
                onDismiss = { zoomViewerData = null }
            )
        }

        // Post Comments Bottom Sheet
        if (uiState.activeCommentPost != null) {
            PostCommentsBottomSheet(
                post = uiState.activeCommentPost!!,
                comments = uiState.postComments,
                isLoading = uiState.isLoadingPostComments,
                onDismiss = { channelViewModel.closePostComments() }
            )
        }
    }
}
