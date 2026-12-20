package com.example.ui.screens.home

import androidx.compose.foundation.Image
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import com.example.ui.icons.filled.Cast
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.Search
import com.example.ui.icons.filled.WifiOff
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.unit.dp
import com.example.BuildConfig
import com.example.R
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.data.model.FeedEntry
import com.example.data.model.HomeFilter
import com.example.data.model.ShortsEligibilityRules
import com.example.data.model.VideoItem
import com.example.data.remote.RemoteAction
import com.example.ui.components.CupertinoActivityIndicator
import com.example.ui.components.GlassChannelCard
import com.example.ui.components.GlassCommunityPostCard
import com.example.ui.components.GlassHomeShortsShelf
import com.example.ui.components.GlassPlaylistCard
import com.example.ui.components.GlassVideoCard
import com.example.ui.components.LiquidGlassButton
import com.example.ui.components.LiquidGlassCard
import com.example.ui.components.LiquidGlassFilterChip
import com.example.ui.components.LiquidGlassIconButton
import com.example.ui.components.OfficialApkUpdateBanner
import com.example.ui.components.RemoteBannerCard
import com.example.ui.components.RemoteQuickActionsRow
import com.example.ui.theme.LocalAppStrings
import com.example.ui.theme.LocalLiquidGlassColors
import com.example.ui.theme.LocalRemoteConfigSnapshot

@Composable
fun HomeScreen(
    onOpenSearch: () -> Unit,
    onPlayVideo: (VideoItem) -> Unit,
    onOpenShortsVideo: (VideoItem, List<VideoItem>) -> Unit,
    onOpenPlaylist: (String) -> Unit,
    onOpenChannel: (String) -> Unit,
    bottomContentPadding: androidx.compose.ui.unit.Dp,
    onOpenExplore: () -> Unit = {},
    onRemoteAction: (RemoteAction) -> Unit = {},
    onDismissBanner: (String) -> Unit = {},
    viewModel: HomeViewModel = viewModel()
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val glass = LocalLiquidGlassColors.current
    val strings = LocalAppStrings.current
    val remoteSnapshot = LocalRemoteConfigSnapshot.current
    val remoteConfig = remoteSnapshot.config
    val listState = rememberLazyListState()

    val resolvedHomeFilters = remember(
        remoteConfig.navigation.homeFilters,
        remoteConfig.features.postsEnabled
    ) {
        val mapped = remoteConfig.navigation.homeFilters
            .filter { item ->
                item.enabled && (remoteConfig.features.postsEnabled || !item.id.equals("POSTS", ignoreCase = true))
            }
            .sortedBy { it.order }
            .mapNotNull { item ->
                val filter = HomeFilter.entries.firstOrNull { it.name.equals(item.id, ignoreCase = true) }
                    ?: return@mapNotNull null
                filter to item.label.takeIf { it.isNotBlank() }
            }
        if (mapped.isNotEmpty()) mapped else HomeFilter.entries.map { it to null }
    }

    val homeTopBanners = remember(
        remoteConfig.sections.homeBanners,
        remoteSnapshot.dismissedBannerIds
    ) {
        remoteConfig.sections.homeBanners
            .filter { it.visible && it.placement == "home_top" && it.id !in remoteSnapshot.dismissedBannerIds }
            .sortedBy { it.order }
    }

    val homeInlineBanners = remember(
        remoteConfig.sections.homeBanners,
        remoteSnapshot.dismissedBannerIds
    ) {
        remoteConfig.sections.homeBanners
            .filter { it.visible && it.placement == "home_inline" && it.id !in remoteSnapshot.dismissedBannerIds }
            .sortedBy { it.order }
    }

    val shouldLoadMore by remember {
        derivedStateOf {
            val layoutInfo = listState.layoutInfo
            val total = layoutInfo.totalItemsCount
            val lastVisible = layoutInfo.visibleItemsInfo.lastOrNull()?.index ?: 0
            total > 0 && lastVisible >= total - 4
        }
    }

    LaunchedEffect(shouldLoadMore) {
        if (shouldLoadMore && state.hasMore && !state.isLoadingMore && !state.isLoading) {
            viewModel.loadMore()
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .statusBarsPadding()
    ) {
        // Liquid Glass Header
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.weight(1f, fill = false),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                // Official Go Logo from uploaded photo
                Image(
                    painter = painterResource(
                        id = if (glass.isDark) R.drawable.ic_youtube_go_logo_dark else R.drawable.ic_youtube_go_logo_light
                    ),
                    contentDescription = "YouTube Go Logo",
                    contentScale = ContentScale.Fit,
                    modifier = Modifier
                        .height(30.dp)
                        .padding(vertical = 2.dp)
                )
            }

            val context = androidx.compose.ui.platform.LocalContext.current
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                if (remoteConfig.buttons.showHeaderCastButton) {
                    LiquidGlassIconButton(
                        onClick = {
                            android.widget.Toast.makeText(context, strings.tvConnectToast, android.widget.Toast.LENGTH_SHORT).show()
                        },
                        modifier = Modifier.testTag("home_tv_connect_button")
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Cast,
                            contentDescription = "TV Connect",
                            tint = glass.textPrimary
                        )
                    }
                }
                if (remoteConfig.buttons.showHeaderNotificationsButton) {
                    LiquidGlassIconButton(
                        onClick = {
                            android.widget.Toast.makeText(context, strings.noNotificationsToast, android.widget.Toast.LENGTH_SHORT).show()
                        },
                        modifier = Modifier.testTag("home_notifications_button")
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Notifications,
                            contentDescription = strings.notificationsTitle,
                            tint = glass.textPrimary
                        )
                    }
                }
                if (remoteConfig.buttons.showHeaderSearchButton) {
                    LiquidGlassIconButton(
                        onClick = onOpenSearch,
                        modifier = Modifier.testTag("home_search_button")
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Search,
                            contentDescription = remoteConfig.buttons.searchHintOverride?.takeIf { it.isNotBlank() } ?: strings.search,
                            tint = glass.textPrimary
                        )
                    }
                }
            }
        }

        // Horizontal Filter Bar
        LazyRow(
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 6.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.fillMaxWidth()
        ) {
            item(key = "home_explore_chip") {
                LiquidGlassFilterChip(
                    selected = false,
                    onClick = onOpenExplore,
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .testTag("home_explore_button")
                ) {
                    Icon(
                        painter = painterResource(id = R.drawable.ic_explore_compass),
                        contentDescription = stringResource(id = R.string.explore_title),
                        tint = glass.textPrimary,
                        modifier = Modifier
                            .size(18.dp)
                            .graphicsLayer {
                                scaleX = 1.32f
                                scaleY = 1.32f
                            }
                    )
                }
            }
            items(resolvedHomeFilters, key = { it.first.name }) { (filter, customLabel) ->
                val selected = filter == state.selectedFilter
                LiquidGlassFilterChip(
                    selected = selected,
                    onClick = { viewModel.selectFilter(filter) },
                    modifier = Modifier.testTag("home_filter_${filter.name.lowercase()}")
                ) {
                    Text(
                        text = customLabel ?: strings.homeFilterLabel(filter),
                        style = MaterialTheme.typography.labelLarge,
                        color = if (selected) Color.White else glass.textPrimary
                    )
                }
            }
        }

        RemoteQuickActionsRow(
            buttons = remoteConfig.buttons.homeQuickActions,
            onAction = onRemoteAction
        )

        // Feed Body
        when {
            state.isLoading && state.entries.isEmpty() -> {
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

            state.errorMessage != null && state.entries.isEmpty() -> {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(horizontal = 24.dp)
                        .padding(bottom = bottomContentPadding),
                    contentAlignment = Alignment.Center
                ) {
                    LiquidGlassCard(
                        shape = RoundedCornerShape(24.dp),
                        contentPadding = PaddingValues(20.dp)
                    ) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Icon(
                                imageVector = Icons.Filled.WifiOff,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(40.dp)
                            )
                            Spacer(modifier = Modifier.height(10.dp))
                            val displayError = when (state.errorMessage) {
                                "Bu kateqoriyada məzmun tapılmadı." -> when (state.selectedFilter) {
                                    HomeFilter.MIXES -> strings.noMixesFound
                                    else -> strings.noContentFound
                                }
                                else -> state.errorMessage.orEmpty()
                            }
                            Text(
                                text = displayError,
                                style = MaterialTheme.typography.bodyMedium,
                                color = glass.textPrimary
                            )
                            Spacer(modifier = Modifier.height(14.dp))
                            LiquidGlassButton(
                                onClick = { viewModel.refresh() },
                                isAccent = true,
                                modifier = Modifier.testTag("home_retry_button")
                            ) {
                                Text(strings.retry, color = Color.White)
                            }
                        }
                    }
                }
            }

            else -> {
                val showApkBanner = remoteConfig.apkUpdate.latestVersionCode > BuildConfig.VERSION_CODE
                val splitIdx = if (homeInlineBanners.isNotEmpty() && state.entries.size > 2) 2 else state.entries.size
                val headEntries = remember(state.entries, splitIdx) { state.entries.take(splitIdx) }
                val tailEntries = remember(state.entries, splitIdx) { state.entries.drop(splitIdx) }

                LazyColumn(
                    state = listState,
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(
                        top = 6.dp,
                        bottom = bottomContentPadding
                    ),
                    verticalArrangement = Arrangement.spacedBy(18.dp)
                ) {
                    if (showApkBanner) {
                        item(key = "home_official_apk_update") {
                            Box(modifier = Modifier.padding(horizontal = 16.dp)) {
                                OfficialApkUpdateBanner(
                                    apkUpdate = remoteConfig.apkUpdate,
                                    currentVersionCode = BuildConfig.VERSION_CODE,
                                    onOpenOfficialUpdateUrl = { url ->
                                        onRemoteAction(RemoteAction(type = "open_apk_update", target = url))
                                    }
                                )
                            }
                        }
                    }

                    items(
                        items = homeTopBanners,
                        key = { "home_top_banner_${it.id}" }
                    ) { banner ->
                        RemoteBannerCard(
                            banner = banner,
                            onAction = onRemoteAction,
                            onDismiss = if (banner.dismissible) {
                                { onDismissBanner(banner.id) }
                            } else null,
                            modifier = Modifier.padding(horizontal = 16.dp)
                        )
                    }

                    val notice = state.infoNotice
                    if (remoteConfig.sections.showInfoNotices && !notice.isNullOrBlank()) {
                        item(key = "home_info_notice") {
                            LiquidGlassCard(
                                modifier = Modifier.padding(horizontal = 16.dp),
                                shape = RoundedCornerShape(12.dp),
                                contentPadding = PaddingValues(12.dp)
                            ) {
                                Row(verticalAlignment = Alignment.Top) {
                                    Icon(
                                        imageVector = Icons.Filled.Info,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.secondary,
                                        modifier = Modifier.size(18.dp)
                                    )
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Text(
                                        text = notice,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = glass.textSecondary
                                    )
                                }
                            }
                        }
                    }

                    items(
                        items = headEntries,
                        key = { it.stableKey },
                        contentType = { entry ->
                            when (entry) {
                                is FeedEntry.VideoEntry -> "video"
                                is FeedEntry.ShortsShelfEntry -> "shorts_shelf"
                                is FeedEntry.PlaylistEntry -> "playlist"
                                is FeedEntry.ChannelEntry -> "channel"
                                is FeedEntry.PostEntry -> "post"
                            }
                        }
                    ) { entry ->
                        when (entry) {
                            is FeedEntry.VideoEntry -> {
                                GlassVideoCard(
                                    video = entry.video,
                                    showMusicNoteOnDuration = true,
                                    onClick = {
                                        if (ShortsEligibilityRules.isShortVideo(entry.video)) {
                                            onOpenShortsVideo(entry.video, listOf(entry.video))
                                        } else {
                                            onPlayVideo(entry.video)
                                        }
                                    }
                                )
                            }
                            is FeedEntry.ShortsShelfEntry -> {
                                GlassHomeShortsShelf(
                                    shorts = entry.shorts,
                                    onOpenShort = { clicked -> onOpenShortsVideo(clicked, entry.shorts) },
                                    modifier = Modifier.padding(horizontal = 16.dp)
                                )
                            }
                            is FeedEntry.PlaylistEntry -> {
                                GlassPlaylistCard(
                                    playlist = entry.playlist,
                                    onClick = { onOpenPlaylist(entry.playlist.url) },
                                    modifier = Modifier.padding(horizontal = 16.dp)
                                )
                            }
                            is FeedEntry.ChannelEntry -> {
                                GlassChannelCard(
                                    channel = entry.channel,
                                    onClick = { onOpenChannel(entry.channel.url) },
                                    modifier = Modifier.padding(horizontal = 16.dp)
                                )
                            }
                            is FeedEntry.PostEntry -> {
                                GlassCommunityPostCard(
                                    post = entry.post,
                                    onOpenLinkedVideo = { linked ->
                                        if (ShortsEligibilityRules.isShortVideo(linked)) {
                                            onOpenShortsVideo(linked, listOf(linked))
                                        } else {
                                            onPlayVideo(linked)
                                        }
                                    },
                                    onOpenChannel = onOpenChannel,
                                    modifier = Modifier.padding(horizontal = 16.dp)
                                )
                            }
                        }
                    }

                    items(
                        items = homeInlineBanners,
                        key = { "home_inline_banner_${it.id}" }
                    ) { banner ->
                        RemoteBannerCard(
                            banner = banner,
                            onAction = onRemoteAction,
                            onDismiss = if (banner.dismissible) {
                                { onDismissBanner(banner.id) }
                            } else null,
                            modifier = Modifier.padding(horizontal = 16.dp)
                        )
                    }

                    items(
                        items = tailEntries,
                        key = { it.stableKey },
                        contentType = { entry ->
                            when (entry) {
                                is FeedEntry.VideoEntry -> "video"
                                is FeedEntry.ShortsShelfEntry -> "shorts_shelf"
                                is FeedEntry.PlaylistEntry -> "playlist"
                                is FeedEntry.ChannelEntry -> "channel"
                                is FeedEntry.PostEntry -> "post"
                            }
                        }
                    ) { entry ->
                        when (entry) {
                            is FeedEntry.VideoEntry -> {
                                GlassVideoCard(
                                    video = entry.video,
                                    showMusicNoteOnDuration = true,
                                    onClick = {
                                        if (ShortsEligibilityRules.isShortVideo(entry.video)) {
                                            onOpenShortsVideo(entry.video, listOf(entry.video))
                                        } else {
                                            onPlayVideo(entry.video)
                                        }
                                    }
                                )
                            }
                            is FeedEntry.ShortsShelfEntry -> {
                                GlassHomeShortsShelf(
                                    shorts = entry.shorts,
                                    onOpenShort = { clicked -> onOpenShortsVideo(clicked, entry.shorts) },
                                    modifier = Modifier.padding(horizontal = 16.dp)
                                )
                            }
                            is FeedEntry.PlaylistEntry -> {
                                GlassPlaylistCard(
                                    playlist = entry.playlist,
                                    onClick = { onOpenPlaylist(entry.playlist.url) },
                                    modifier = Modifier.padding(horizontal = 16.dp)
                                )
                            }
                            is FeedEntry.ChannelEntry -> {
                                GlassChannelCard(
                                    channel = entry.channel,
                                    onClick = { onOpenChannel(entry.channel.url) },
                                    modifier = Modifier.padding(horizontal = 16.dp)
                                )
                            }
                            is FeedEntry.PostEntry -> {
                                GlassCommunityPostCard(
                                    post = entry.post,
                                    onOpenLinkedVideo = { linked ->
                                        if (ShortsEligibilityRules.isShortVideo(linked)) {
                                            onOpenShortsVideo(linked, listOf(linked))
                                        } else {
                                            onPlayVideo(linked)
                                        }
                                    },
                                    onOpenChannel = onOpenChannel,
                                    modifier = Modifier.padding(horizontal = 16.dp)
                                )
                            }
                        }
                    }

                    if (state.isLoadingMore) {
                        item {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = 16.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                CupertinoActivityIndicator(size = 28.dp)
                            }
                        }
                    }
                }
            }
        }
    }
}
