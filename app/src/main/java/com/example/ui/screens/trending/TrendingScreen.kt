package com.example.ui.screens.trending

import android.view.TextureView
import android.view.ViewGroup
import android.widget.Toast
import androidx.annotation.OptIn
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInParent
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.repeatOnLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.RawResourceDataSource
import androidx.media3.exoplayer.ExoPlayer
import com.example.R
import com.example.data.model.TrendingCategory
import com.example.data.model.VideoItem
import com.example.ui.components.CupertinoActivityIndicator
import com.example.ui.components.GlassVideoCard
import com.example.ui.components.LiquidGlassButton
import com.example.ui.components.LiquidGlassCard
import com.example.ui.icons.filled.Cast
import com.example.ui.theme.DisplayFontFamily
import com.example.ui.theme.LocalAppStrings
import com.example.ui.theme.LocalLiquidGlassColors
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

@Composable
fun TrendingScreen(
    onPlayVideo: (VideoItem) -> Unit,
    onOpenSearch: () -> Unit = {},
    onOpenSettings: () -> Unit = {},
    bottomContentPadding: Dp,
    onBack: (() -> Unit)? = null,
    onOpenChannel: (String) -> Unit = {},
    viewModel: TrendingViewModel = viewModel()
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val glass = LocalLiquidGlassColors.current
    val strings = LocalAppStrings.current
    val context = LocalContext.current
    val density = LocalDensity.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val coroutineScope = rememberCoroutineScope()

    val categories = remember { TrendingCategory.entries }
    val initialPageIndex = remember {
        categories.indexOf(state.selectedCategory).coerceAtLeast(0)
    }
    val pagerState = rememberPagerState(
        initialPage = initialPageIndex,
        pageCount = { categories.size }
    )
    val listStates = remember {
        categories.associateWith { LazyListState() }
    }
    val tabBoundsPx = remember { mutableStateMapOf<Int, Pair<Float, Float>>() }
    val tabScrollState = rememberScrollState()
    var showMoreMenu by remember { mutableStateOf(false) }

    // Sync pager swipes -> ViewModel active category
    LaunchedEffect(pagerState.settledPage) {
        val cat = categories.getOrNull(pagerState.settledPage) ?: return@LaunchedEffect
        viewModel.selectCategory(cat)
    }

    // Sync external category selection (e.g., from Movies shortcut or Trending rank hashtag) -> pager
    LaunchedEffect(state.selectedCategory) {
        val targetIdx = categories.indexOf(state.selectedCategory)
        if (targetIdx >= 0 && targetIdx != pagerState.currentPage && !pagerState.isScrollInProgress) {
            pagerState.animateScrollToPage(targetIdx)
        }
    }

    // Lifecycle-aware 1-minute auto-refresh for active trending category
    LaunchedEffect(lifecycleOwner) {
        lifecycleOwner.lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) {
            while (true) {
                delay(TrendingViewModel.AUTO_REFRESH_INTERVAL_MS)
                viewModel.autoRefreshActiveCategory()
            }
        }
    }

    val currentCategory = categories.getOrElse(pagerState.currentPage) { TrendingCategory.NOW }
    val activeListState = listStates[currentCategory] ?: listStates.values.first()
    val activeCategoryState = state.stateFor(currentCategory)

    val collapseRangePx = with(density) { 56.dp.toPx() }
    val targetCollapse by remember(activeListState, collapseRangePx) {
        derivedStateOf {
            if (activeListState.firstVisibleItemIndex > 0) 1f
            else (activeListState.firstVisibleItemScrollOffset / collapseRangePx).coerceIn(0f, 1f)
        }
    }
    val collapseProgress by animateFloatAsState(
        targetValue = targetCollapse,
        animationSpec = spring(stiffness = 700f, dampingRatio = 1f),
        label = "trending_header_collapse"
    )

    val activeTabColor = if (glass.isDark) Color.White else Color.Black
    val baselineDividerColor = if (glass.isDark) {
        Color.White.copy(alpha = 0.14f)
    } else {
        Color.Black.copy(alpha = 0.12f)
    }
    val collapsedHeaderBg = if (glass.isDark) {
        MaterialTheme.colorScheme.background.copy(alpha = 0.92f * collapseProgress)
    } else {
        MaterialTheme.colorScheme.background.copy(alpha = 0.94f * collapseProgress)
    }

    // Compute smooth sliding underline indicator matching pager swipe offset
    val indicatorState by remember {
        derivedStateOf {
            val currentIdx = pagerState.currentPage
            val offset = pagerState.currentPageOffsetFraction
            val curBounds = tabBoundsPx[currentIdx]
            if (curBounds == null) {
                0.dp to 0.dp
            } else {
                val neighborIdx = if (offset >= 0f) currentIdx + 1 else currentIdx - 1
                val neighborBounds = tabBoundsPx[neighborIdx]
                val t = kotlin.math.abs(offset).coerceIn(0f, 1f)
                val startPx = if (neighborBounds != null) {
                    curBounds.first + (neighborBounds.first - curBounds.first) * t
                } else curBounds.first
                val widthPx = if (neighborBounds != null) {
                    curBounds.second + (neighborBounds.second - curBounds.second) * t
                } else curBounds.second
                with(density) { startPx.toDp() to widthPx.toDp() }
            }
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .statusBarsPadding()
    ) {
        // Collapsing Header + Pinned Tab Bar wrapper
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .background(collapsedHeaderBg)
        ) {
            // Top Bar Row 1: Back Arrow + Collapsing Title (appears on scroll) + Compact Larger Actions
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(52.dp)
                    .padding(start = 4.dp, end = 4.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                if (onBack != null) {
                    IconButton(
                        onClick = onBack,
                        modifier = Modifier.testTag("trending_back_button")
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = strings.back,
                            tint = glass.textPrimary,
                            modifier = Modifier.size(23.dp)
                        )
                    }
                } else {
                    Spacer(modifier = Modifier.width(12.dp))
                }

                // Compact title revealed smoothly as user scrolls down (matching "Hazır oyunlar" video)
                val compactTitleAlpha = ((collapseProgress - 0.35f) / 0.65f).coerceIn(0f, 1f)
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .padding(start = 4.dp, end = 4.dp),
                    contentAlignment = Alignment.CenterStart
                ) {
                    Text(
                        text = strings.navTrending,
                        fontFamily = DisplayFontFamily,
                        fontWeight = FontWeight.Bold,
                        fontSize = 19.sp,
                        letterSpacing = (-0.3).sp,
                        color = glass.textPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier
                            .graphicsLayer {
                                alpha = compactTitleAlpha
                                translationY = (1f - compactTitleAlpha) * 8.dp.toPx()
                            }
                            .testTag("trending_collapsed_title")
                    )
                }

                // Tightly grouped, slightly larger action icons (Cast, Search, MoreVert)
                Row(
                    horizontalArrangement = Arrangement.spacedBy((-6).dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    IconButton(
                        onClick = {
                            Toast.makeText(context, strings.tvConnectToast, Toast.LENGTH_SHORT).show()
                        },
                        modifier = Modifier.testTag("trending_tv_connect_button")
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Cast,
                            contentDescription = "TV Connect",
                            tint = glass.textPrimary,
                            modifier = Modifier.size(22.dp)
                        )
                    }

                    IconButton(
                        onClick = onOpenSearch,
                        modifier = Modifier.testTag("trending_search_button")
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Search,
                            contentDescription = strings.search,
                            tint = glass.textPrimary,
                            modifier = Modifier.size(23.dp)
                        )
                    }

                    Box {
                        IconButton(
                            onClick = { showMoreMenu = true },
                            modifier = Modifier.testTag("trending_more_button")
                        ) {
                            Icon(
                                imageVector = Icons.Filled.MoreVert,
                                contentDescription = strings.moreOptions,
                                tint = glass.textPrimary,
                                modifier = Modifier.size(23.dp)
                            )
                        }

                        DropdownMenu(
                            expanded = showMoreMenu,
                            onDismissRequest = { showMoreMenu = false }
                        ) {
                            DropdownMenuItem(
                                text = { Text(strings.refresh) },
                                leadingIcon = {
                                    Icon(Icons.Filled.Refresh, contentDescription = null)
                                },
                                onClick = {
                                    showMoreMenu = false
                                    viewModel.refresh(currentCategory)
                                }
                            )
                            DropdownMenuItem(
                                text = { Text(strings.settings) },
                                leadingIcon = {
                                    Icon(Icons.Filled.Settings, contentDescription = null)
                                },
                                onClick = {
                                    showMoreMenu = false
                                    onOpenSettings()
                                }
                            )
                        }
                    }
                }
            }

            // Header Row 2 (Below Back Arrow): Collapses smoothly on scroll, hiding logo & shrinking into top bar
            val expandedTitleAlpha = (1f - collapseProgress * 1.45f).coerceIn(0f, 1f)
            val expandedLogoScale = 1f - 0.35f * collapseProgress
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clipToBounds()
                    .layout { measurable, constraints ->
                        val placeable = measurable.measure(constraints)
                        val collapsedHeight = (placeable.height * (1f - collapseProgress))
                            .roundToInt()
                            .coerceAtLeast(0)
                        layout(placeable.width, collapsedHeight) {
                            placeable.placeRelative(
                                x = 0,
                                y = -((placeable.height - collapsedHeight) * 0.45f).roundToInt()
                            )
                        }
                    }
                    .graphicsLayer { alpha = expandedTitleAlpha }
                    .padding(start = 16.dp, end = 16.dp, top = 2.dp, bottom = 10.dp)
                    .testTag("trending_title_row"),
                verticalAlignment = Alignment.CenterVertically
            ) {
                TrendingLogoAnimation(
                    isPlaying = collapseProgress < 0.95f,
                    modifier = Modifier
                        .size(42.dp)
                        .graphicsLayer {
                            scaleX = expandedLogoScale
                            scaleY = expandedLogoScale
                        }
                )
                Spacer(modifier = Modifier.width(12.dp))
                Text(
                    text = strings.navTrending,
                    fontFamily = DisplayFontFamily,
                    fontWeight = FontWeight.Bold,
                    fontSize = 27.sp,
                    lineHeight = 32.sp,
                    letterSpacing = (-0.5).sp,
                    color = glass.textPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.testTag("trending_header_title")
                )
            }

            // Swipe-synced Underlined Tab Row: İndi, Musiqi, Oyunlar, Filmlər
            Box(modifier = Modifier.fillMaxWidth()) {
                HorizontalDivider(
                    thickness = 1.dp,
                    color = baselineDividerColor,
                    modifier = Modifier.align(Alignment.BottomCenter)
                )

                val indicatorStartDp = indicatorState.first
                val indicatorWidthDp = indicatorState.second
                val fallbackIndicatorWidth by animateDpAsState(
                    targetValue = if (indicatorWidthDp > 0.dp) indicatorWidthDp else 48.dp,
                    animationSpec = spring(stiffness = 600f),
                    label = "tab_indicator_width"
                )

                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(tabScrollState)
                        .padding(start = 8.dp, end = 12.dp)
                ) {
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        categories.forEachIndexed { index, category ->
                            val selected = index == pagerState.currentPage
                            val textColor by animateColorAsState(
                                targetValue = if (selected) activeTabColor else glass.textSecondary,
                                animationSpec = tween(180),
                                label = "trending_tab_text_${category.name}"
                            )
                            val interactionSource = remember { MutableInteractionSource() }

                            Box(
                                modifier = Modifier
                                    .width(IntrinsicSize.Max)
                                    .minimumInteractiveComponentSize()
                                    .onGloballyPositioned { coords ->
                                        tabBoundsPx[index] =
                                            coords.positionInParent().x to coords.size.width.toFloat()
                                    }
                                    .clickable(
                                        interactionSource = interactionSource,
                                        indication = ripple(bounded = true, color = activeTabColor)
                                    ) {
                                        viewModel.selectCategory(category)
                                        coroutineScope.launch {
                                            pagerState.animateScrollToPage(index)
                                        }
                                    }
                                    .testTag("trending_tab_${category.name.lowercase()}"),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = strings.trendingCategoryLabel(category),
                                    fontFamily = DisplayFontFamily,
                                    fontSize = 15.5.sp,
                                    fontWeight = if (selected) FontWeight.Bold else FontWeight.SemiBold,
                                    letterSpacing = (-0.15).sp,
                                    color = textColor,
                                    maxLines = 1,
                                    softWrap = false,
                                    modifier = Modifier.padding(vertical = 11.dp, horizontal = 12.dp)
                                )
                            }
                        }
                    }

                    // Sliding active underline tracking HorizontalPager drag smoothly
                    if (indicatorWidthDp > 0.dp) {
                        Box(
                            modifier = Modifier
                                .align(Alignment.BottomStart)
                                .offset {
                                    val xOffsetPx = with(density) { (indicatorStartDp + 8.dp).roundToPx() }
                                    IntOffset(xOffsetPx, 0)
                                }
                                .width((fallbackIndicatorWidth - 16.dp).coerceAtLeast(18.dp))
                                .height(2.5.dp)
                                .background(
                                    color = activeTabColor,
                                    shape = RoundedCornerShape(topStart = 2.dp, topEnd = 2.dp)
                                )
                        )
                    }
                }

                // Subtle hairline progress bar during silent 1-minute background refresh
                if (activeCategoryState.isRefreshing) {
                    LinearProgressIndicator(
                        color = MaterialTheme.colorScheme.primary,
                        trackColor = Color.Transparent,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(2.dp)
                            .align(Alignment.BottomCenter)
                    )
                }
            }
        }

        // Swipeable Pages for İndi, Musiqi, Oyunlar, Filmlər
        HorizontalPager(
            state = pagerState,
            beyondViewportPageCount = 1,
            modifier = Modifier
                .fillMaxSize()
                .testTag("trending_pager")
        ) { pageIndex ->
            val pageCategory = categories[pageIndex]
            val pageState = state.stateFor(pageCategory)
            val pageListState = listStates[pageCategory] ?: remember { LazyListState() }

            LaunchedEffect(pageCategory, pagerState.settledPage) {
                if (pageIndex == pagerState.settledPage) {
                    viewModel.ensureCategoryLoaded(pageCategory)
                }
            }

            val shouldLoadMore by remember(pageListState) {
                derivedStateOf {
                    val total = pageListState.layoutInfo.totalItemsCount
                    val lastVisible = pageListState.layoutInfo.visibleItemsInfo.lastOrNull()?.index ?: 0
                    total > 0 && lastVisible >= total - 4
                }
            }

            LaunchedEffect(shouldLoadMore, pageCategory, pageState.hasMore, pageState.isLoadingMore, pageState.isLoading) {
                if (shouldLoadMore && pageState.hasMore && !pageState.isLoadingMore && !pageState.isLoading) {
                    viewModel.loadMore(pageCategory)
                }
            }

            TrendingCategoryPage(
                category = pageCategory,
                countryCode = state.selectedCountryCode,
                pageState = pageState,
                listState = pageListState,
                bottomContentPadding = bottomContentPadding,
                onPlayVideo = onPlayVideo,
                onOpenChannel = onOpenChannel,
                onRetry = { viewModel.refresh(pageCategory) }
            )
        }
    }
}

@Composable
private fun TrendingCategoryPage(
    category: TrendingCategory,
    countryCode: String,
    pageState: TrendingCategoryUiState,
    listState: LazyListState,
    bottomContentPadding: Dp,
    onPlayVideo: (VideoItem) -> Unit,
    onOpenChannel: (String) -> Unit,
    onRetry: () -> Unit
) {
    val glass = LocalLiquidGlassColors.current
    val strings = LocalAppStrings.current

    when {
        pageState.isLoading && pageState.videos.isEmpty() -> {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(bottom = bottomContentPadding),
                contentAlignment = Alignment.Center
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    CupertinoActivityIndicator(size = 34.dp)
                    Spacer(modifier = Modifier.height(10.dp))
                    Text(
                        text = strings.loadingContent,
                        style = MaterialTheme.typography.bodyMedium,
                        color = glass.textSecondary
                    )
                }
            }
        }

        !pageState.isSupported || pageState.errorMessage != null || pageState.videos.isEmpty() -> {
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
                            imageVector = Icons.Filled.Info,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.secondary,
                            modifier = Modifier.size(40.dp)
                        )
                        Spacer(modifier = Modifier.height(10.dp))
                        Text(
                            text = pageState.statusMessage ?: pageState.errorMessage
                                ?: strings.noContentFound,
                            style = MaterialTheme.typography.bodyMedium,
                            color = glass.textPrimary
                        )
                        Spacer(modifier = Modifier.height(14.dp))
                        LiquidGlassButton(
                            onClick = onRetry,
                            isAccent = true
                        ) {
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
                    top = 12.dp,
                    bottom = bottomContentPadding
                ),
                verticalArrangement = Arrangement.spacedBy(18.dp)
            ) {
                item(
                    key = "heading_${category.name}",
                    contentType = "section_heading"
                ) {
                    Text(
                        text = strings.trendingVideosHeading(),
                        fontFamily = DisplayFontFamily,
                        fontWeight = FontWeight.Bold,
                        fontSize = 18.sp,
                        letterSpacing = (-0.25).sp,
                        color = glass.textPrimary,
                        modifier = Modifier
                            .padding(horizontal = 16.dp, vertical = 2.dp)
                            .testTag("trending_videos_heading")
                    )
                }

                itemsIndexed(
                    items = pageState.videos,
                    key = { idx, item -> "tr_${countryCode}_${category.name}_${idx}_${item.id}" },
                    contentType = { _, _ -> "trending_video" }
                ) { _, video ->
                    GlassVideoCard(
                        video = video,
                        onClick = { onPlayVideo(video) },
                        inlineChannelMeta = true,
                        onChannelClick = if (video.channelUrl.isNotBlank()) {
                            { onOpenChannel(video.channelUrl) }
                        } else null
                    )
                }

                if (pageState.isLoadingMore) {
                    item(key = "loading_more_${category.name}") {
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

@OptIn(UnstableApi::class)
@Composable
private fun TrendingLogoAnimation(
    isPlaying: Boolean = true,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    var hasRenderedFrame by remember { mutableStateOf(false) }

    val logoPlayer = remember {
        val rawUri = RawResourceDataSource.buildRawResourceUri(R.raw.alov_trending_anim)
        val audioAttrs = AudioAttributes.Builder()
            .setUsage(C.USAGE_MEDIA)
            .setContentType(C.AUDIO_CONTENT_TYPE_MOVIE)
            .build()
        ExoPlayer.Builder(context)
            .setAudioAttributes(audioAttrs, /* handleAudioFocus = */ false)
            .build()
            .apply {
                volume = 0f
                repeatMode = Player.REPEAT_MODE_ALL
                setMediaItem(MediaItem.fromUri(rawUri))
                prepare()
                playWhenReady = isPlaying
            }
    }

    LaunchedEffect(isPlaying, logoPlayer) {
        logoPlayer.playWhenReady = isPlaying
    }

    DisposableEffect(logoPlayer) {
        val listener = object : Player.Listener {
            override fun onRenderedFirstFrame() {
                hasRenderedFrame = true
            }
        }
        logoPlayer.addListener(listener)
        onDispose {
            logoPlayer.removeListener(listener)
            logoPlayer.release()
        }
    }

    DisposableEffect(lifecycleOwner, logoPlayer, isPlaying) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_RESUME -> logoPlayer.playWhenReady = isPlaying
                Lifecycle.Event.ON_PAUSE -> logoPlayer.playWhenReady = false
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
        }
    }

    Box(
        modifier = modifier
            .clip(CircleShape)
            .background(Color(0xFFFF0E38))
            .testTag("trending_animated_logo"),
        contentAlignment = Alignment.Center
    ) {
        AndroidView(
            factory = { ctx ->
                TextureView(ctx).apply {
                    isOpaque = false
                    layoutParams = ViewGroup.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT,
                        ViewGroup.LayoutParams.MATCH_PARENT
                    )
                    logoPlayer.setVideoTextureView(this)
                }
            },
            onRelease = { tv ->
                logoPlayer.clearVideoTextureView(tv)
            },
            modifier = Modifier
                .fillMaxSize()
                .graphicsLayer {
                    // Clip outer white margin from 1080x1080 source so red badge fills CircleShape edge-to-edge
                    scaleX = 1.15f
                    scaleY = 1.15f
                }
        )

        if (!hasRenderedFrame) {
            Icon(
                painter = painterResource(id = R.drawable.ic_nav_trending),
                contentDescription = null,
                tint = Color.White,
                modifier = Modifier.size(22.dp)
            )
        }
    }
}
