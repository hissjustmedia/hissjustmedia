package com.example.ui.screens.search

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
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Close
import com.example.ui.icons.filled.DeleteSweep
import com.example.ui.icons.filled.History
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.data.model.FeedEntry
import com.example.data.model.SearchFilter
import com.example.data.model.ShortsEligibilityRules
import com.example.data.model.VideoItem
import com.example.ui.components.CupertinoActivityIndicator
import com.example.ui.components.GlassChannelCard
import com.example.ui.components.GlassCommunityPostCard
import com.example.ui.components.GlassPlaylistCard
import com.example.ui.components.GlassSearchShortsShelfSection
import com.example.ui.components.GlassShortsTwoColumnRow
import com.example.ui.components.GlassVideoCard
import com.example.ui.components.LiquidGlassButton
import com.example.ui.components.LiquidGlassCard
import com.example.ui.components.LiquidGlassFilterChip
import com.example.ui.components.LiquidGlassIconButton
import com.example.ui.theme.LocalAppStrings
import com.example.ui.theme.LocalLiquidGlassColors

@Composable
fun SearchScreen(
    onBack: () -> Unit,
    onPlayVideo: (VideoItem) -> Unit,
    onOpenShortsVideo: (VideoItem, List<VideoItem>) -> Unit,
    onOpenPlaylist: (String) -> Unit,
    onOpenChannel: (String) -> Unit,
    bottomContentPadding: Dp,
    viewModel: SearchViewModel = viewModel()
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val history by viewModel.searchHistory.collectAsStateWithLifecycle()
    val glass = LocalLiquidGlassColors.current
    val strings = LocalAppStrings.current
    val keyboard = LocalSoftwareKeyboardController.current
    val focusRequester = remember { FocusRequester() }
    val listState = rememberLazyListState()

    LaunchedEffect(Unit) {
        if (state.submittedQuery.isBlank()) {
            runCatching { focusRequester.requestFocus() }
        }
    }

    val shouldLoadMore by remember {
        derivedStateOf {
            val total = listState.layoutInfo.totalItemsCount
            val lastVisible = listState.layoutInfo.visibleItemsInfo.lastOrNull()?.index ?: 0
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
        // Liquid Glass Search Bar
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            LiquidGlassIconButton(
                onClick = onBack,
                size = 44.dp,
                modifier = Modifier.testTag("search_back_button")
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                    contentDescription = strings.back,
                    tint = glass.textPrimary
                )
            }
            Spacer(modifier = Modifier.width(8.dp))

            LiquidGlassCard(
                modifier = Modifier.weight(1f),
                shape = RoundedCornerShape(50),
                elevated = true,
                contentPadding = PaddingValues(horizontal = 14.dp, vertical = 10.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = Icons.Filled.Search,
                        contentDescription = null,
                        tint = glass.textSecondary,
                        modifier = Modifier.size(20.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Box(modifier = Modifier.weight(1f)) {
                        if (state.query.isEmpty()) {
                            Text(
                                text = strings.searchPlaceholder,
                                style = MaterialTheme.typography.bodyMedium,
                                color = glass.textSecondary
                            )
                        }
                        BasicTextField(
                            value = state.query,
                            onValueChange = { viewModel.onQueryChange(it) },
                            singleLine = true,
                            textStyle = MaterialTheme.typography.bodyLarge.copy(color = glass.textPrimary),
                            cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
                            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                            keyboardActions = KeyboardActions(
                                onSearch = {
                                    keyboard?.hide()
                                    val q = state.query.trim()
                                    if (com.example.link.YouTubeLinkParser.isYouTubeUrl(q)) {
                                        com.example.link.YouTubeDeepLinkManager.openInternal(q)
                                    } else {
                                        viewModel.submitSearch()
                                    }
                                }
                            ),
                            modifier = Modifier
                                .fillMaxWidth()
                                .focusRequester(focusRequester)
                                .testTag("search_input_field")
                        )
                    }
                    if (state.query.isNotEmpty()) {
                        IconButton(
                            onClick = { viewModel.clearResults() },
                            modifier = Modifier.size(28.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Close,
                                contentDescription = strings.clear,
                                tint = glass.textSecondary,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }
                }
            }
        }

        // Direct YouTube link banner if user entered/pasted a recognized link
        val isPastedYouTubeLink = remember(state.query) {
            com.example.link.YouTubeLinkParser.isYouTubeUrl(state.query.trim())
        }
        if (isPastedYouTubeLink) {
            val linkUrl = state.query.trim()
            LiquidGlassCard(
                onClick = {
                    keyboard?.hide()
                    com.example.link.YouTubeDeepLinkManager.openInternal(linkUrl)
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 14.dp, vertical = 2.dp)
                    .testTag("search_direct_link_open"),
                shape = RoundedCornerShape(16.dp),
                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp)
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        imageVector = Icons.Filled.Search,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "YouTube linki tanındı",
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.primary
                        )
                        Text(
                            text = linkUrl,
                            style = MaterialTheme.typography.bodySmall,
                            color = glass.textSecondary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = "Birbaşa aç →",
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.primary
                    )
                }
            }
        }

        // Content Type Filters
        LazyRow(
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 6.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            items(SearchFilter.entries, key = { it.name }) { filter ->
                val selected = filter == state.selectedFilter
                LiquidGlassFilterChip(
                    selected = selected,
                    onClick = { viewModel.selectFilter(filter) },
                    modifier = Modifier.testTag("search_filter_${filter.name.lowercase()}")
                ) {
                    Text(
                        text = strings.searchFilterLabel(filter),
                        style = MaterialTheme.typography.labelLarge,
                        color = if (selected) Color.White else glass.textPrimary
                    )
                }
            }
        }

        when {
            state.submittedQuery.isBlank() -> {
                // Show Search History
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(
                        start = 16.dp,
                        end = 16.dp,
                        top = 10.dp,
                        bottom = bottomContentPadding
                    ),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    if (history.isNotEmpty()) {
                        item {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text(
                                    text = strings.recentSearches,
                                    style = MaterialTheme.typography.titleMedium,
                                    color = glass.textPrimary
                                )
                                TextButton(
                                    onClick = { viewModel.clearHistory() },
                                    modifier = Modifier.testTag("clear_search_history_button")
                                ) {
                                    Icon(
                                        imageVector = Icons.Filled.DeleteSweep,
                                        contentDescription = null,
                                        modifier = Modifier.size(18.dp)
                                    )
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Text(strings.clearAll)
                                }
                            }
                        }

                        items(history, key = { "hist_$it" }) { itemQuery ->
                            LiquidGlassCard(
                                onClick = {
                                    keyboard?.hide()
                                    if (com.example.link.YouTubeLinkParser.isYouTubeUrl(itemQuery)) {
                                        com.example.link.YouTubeDeepLinkManager.openInternal(itemQuery)
                                    } else {
                                        viewModel.submitSearch(itemQuery)
                                    }
                                },
                                shape = RoundedCornerShape(16.dp),
                                contentPadding = PaddingValues(horizontal = 14.dp, vertical = 10.dp)
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Icon(
                                        imageVector = Icons.Filled.History,
                                        contentDescription = null,
                                        tint = glass.textSecondary,
                                        modifier = Modifier.size(20.dp)
                                    )
                                    Spacer(modifier = Modifier.width(12.dp))
                                    Text(
                                        text = itemQuery,
                                        style = MaterialTheme.typography.bodyLarge,
                                        color = glass.textPrimary,
                                        modifier = Modifier.weight(1f)
                                    )
                                    IconButton(
                                        onClick = { viewModel.deleteHistoryItem(itemQuery) },
                                        modifier = Modifier.size(32.dp)
                                    ) {
                                        Icon(
                                            imageVector = Icons.Filled.Close,
                                            contentDescription = strings.clear,
                                            tint = glass.textSecondary,
                                            modifier = Modifier.size(18.dp)
                                        )
                                    }
                                }
                            }
                        }
                    } else {
                        item {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(top = 60.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                    Icon(
                                        imageVector = Icons.Filled.Search,
                                        contentDescription = null,
                                        tint = glass.textSecondary.copy(alpha = 0.6f),
                                        modifier = Modifier.size(48.dp)
                                    )
                                    Spacer(modifier = Modifier.height(10.dp))
                                    Text(
                                        text = strings.searchEmptyHint,
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = glass.textSecondary
                                    )
                                }
                            }
                        }
                    }
                }
            }

            state.isLoading && state.results.isEmpty() -> {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(bottom = bottomContentPadding),
                    contentAlignment = Alignment.Center
                ) {
                    CupertinoActivityIndicator(size = 34.dp)
                }
            }

            state.errorMessage != null && state.results.isEmpty() -> {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(24.dp)
                        .padding(bottom = bottomContentPadding),
                    contentAlignment = Alignment.Center
                ) {
                    LiquidGlassCard(shape = RoundedCornerShape(22.dp), contentPadding = PaddingValues(20.dp)) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Text(state.errorMessage.orEmpty(), color = glass.textPrimary)
                            Spacer(modifier = Modifier.height(12.dp))
                            LiquidGlassButton(onClick = { viewModel.submitSearch() }, isAccent = true) {
                                Text(strings.retry, color = Color.White)
                            }
                        }
                    }
                }
            }

            else -> {
                LazyColumn(
                    state = listState,
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(
                        top = 6.dp,
                        bottom = bottomContentPadding
                    ),
                    verticalArrangement = Arrangement.spacedBy(18.dp)
                ) {
                    if (state.selectedFilter == SearchFilter.SHORTS) {
                        val shortQueue = state.results.mapNotNull { entry ->
                            when (entry) {
                                is FeedEntry.VideoEntry -> entry.video
                                is FeedEntry.ShortsShelfEntry -> entry.shorts.firstOrNull()
                                else -> null
                            }
                        }
                        val shortRows = shortQueue.chunked(2)
                        items(
                            items = shortRows,
                            key = { row -> "sr_short_row_${row.first().id}" },
                            contentType = { "shorts_grid_row" }
                        ) { rowItems ->
                            GlassShortsTwoColumnRow(
                                rowItems = rowItems,
                                onOpenShort = { clicked -> onOpenShortsVideo(clicked, shortQueue) },
                                onOpenChannel = onOpenChannel,
                                modifier = Modifier.padding(horizontal = 16.dp)
                            )
                        }
                    } else {
                        val allInlineShorts = state.results
                            .filterIsInstance<FeedEntry.VideoEntry>()
                            .map { it.video }
                            .filter { ShortsEligibilityRules.isShortVideo(it) }
                        items(
                            items = state.results,
                            key = { "sr_${it.stableKey}" },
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
                                    val isShort = ShortsEligibilityRules.isShortVideo(entry.video)
                                    GlassVideoCard(
                                        video = entry.video,
                                        badgeLabel = if (isShort) strings.shortsTitle else null,
                                        onClick = {
                                            if (isShort) {
                                                onOpenShortsVideo(
                                                    entry.video,
                                                    allInlineShorts.ifEmpty { listOf(entry.video) }
                                                )
                                            } else {
                                                onPlayVideo(entry.video)
                                            }
                                        },
                                        onChannelClick = {
                                            val url = entry.video.channelUrl
                                            if (url.isNotBlank()) onOpenChannel(url)
                                        }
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
                                is FeedEntry.ShortsShelfEntry -> {
                                    GlassSearchShortsShelfSection(
                                        shorts = entry.shorts,
                                        onOpenShort = { clicked -> onOpenShortsVideo(clicked, entry.shorts) },
                                        onOpenChannel = onOpenChannel,
                                        modifier = Modifier.padding(horizontal = 16.dp)
                                    )
                                }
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
