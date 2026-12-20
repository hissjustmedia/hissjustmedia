package com.example.ui.navigation

import androidx.annotation.DrawableRes
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.Person
import androidx.compose.material3.DrawerValue
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalNavigationDrawer
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.material3.rememberDrawerState
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavDestination.Companion.hasRoute
import androidx.navigation.NavDestination.Companion.hierarchy
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.toRoute
import com.example.R
import com.example.data.model.ShortsEligibilityRules
import com.example.data.model.VideoItem
import com.example.player.PlayerDisplayMode
import com.example.player.PlayerViewModel
import com.example.link.YouTubeDeepLink
import com.example.link.YouTubeDeepLinkManager
import com.example.ui.components.LiquidGlassBackdrop
import com.example.ui.components.LiquidGlassIconButton
import com.example.ui.player.ExpandedPlayerScreen
import com.example.ui.player.FloatingMiniPlayer
import com.example.ui.screens.detail.ChannelDetailScreen
import com.example.ui.screens.detail.CommunityPostDetailScreen
import com.example.ui.screens.detail.GlobalMusicTop100Screen
import com.example.ui.screens.detail.PlaylistDetailScreen
import com.example.ui.screens.downloads.DownloadsScreen
import com.example.ui.screens.home.HomeScreen
import com.example.ui.screens.home.HomeViewModel
import com.example.ui.screens.music.MusicScreen
import com.example.ui.screens.music.MusicViewModel
import com.example.ui.screens.posts.PostsScreen
import com.example.ui.screens.posts.PostsViewModel
import com.example.ui.screens.search.SearchScreen
import com.example.ui.screens.search.SearchViewModel
import com.example.ui.screens.shorts.LiveFeed
import com.example.ui.screens.shorts.PendingShortsLaunchHolder
import com.example.ui.screens.shorts.ShortsScreen
import com.example.ui.screens.shorts.ShortsViewModel
import com.example.ui.screens.shorts.SoundTrendsScreen
import com.example.ui.screens.trending.TrendingScreen
import com.example.ui.screens.trending.TrendingViewModel
import com.example.ui.screens.you.GoogleAuthWebViewScreen
import com.example.ui.screens.you.LikedVideosScreen
import com.example.ui.screens.you.SettingsScreen
import com.example.ui.screens.you.SettingsViewModel
import com.example.ui.screens.you.SubscriptionsScreen
import com.example.ui.screens.you.UserPlaylistsScreen
import com.example.ui.screens.you.WatchHistoryScreen
import com.example.ui.screens.you.YouScreen
import com.example.ui.screens.you.YouViewModel
import android.content.Intent
import android.net.Uri
import com.example.ui.icons.filled.Download
import com.example.ui.icons.filled.LocalFireDepartment
import com.example.ui.icons.filled.MusicNote
import com.example.ui.icons.filled.Subscriptions
import com.example.ui.icons.outlined.Download
import com.example.ui.icons.outlined.LocalFireDepartment
import com.example.ui.icons.outlined.MusicNote
import com.example.ui.icons.outlined.Subscriptions
import com.example.ui.screens.you.YouSubscriptionsContent
import com.example.data.model.TrendingCategory
import com.example.YouTubeGoApp
import com.example.data.remote.RemoteAction
import com.example.data.remote.RemoteConfigValidator
import com.example.data.remote.RemoteTabItem
import com.example.ui.theme.AppStrings
import com.example.ui.theme.LocalAppStrings
import com.example.ui.theme.LocalLiquidGlassColors
import com.example.ui.theme.LocalRemoteConfigSnapshot
import com.example.ui.theme.YouTubeGoTheme
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.serialization.Serializable

@Serializable
data object HomeRoute

@Serializable
data object ShortsRoute

@Serializable
data object PostsRoute

@Serializable
data object SubscriptionsTabRoute

@Serializable
data class ShortsPlayerRoute(val videoId: String, val launchNonce: Long = 0L)

@Serializable
data object MusicRoute

@Serializable
data object TrendingRoute

@Serializable
data object YouRoute

@Serializable
data class GoogleAuthRoute(val switchAccount: Boolean = false)

@Serializable
data object SearchRoute

@Serializable
data object SettingsRoute

@Serializable
data class PlaylistDetailRoute(val playlistUrl: String)

@Serializable
data class ChannelDetailRoute(val channelUrl: String, val initialTab: String = "HOME")

@Serializable
data class CommunityPostDetailRoute(val postId: String, val channelUrl: String = "")

@Serializable
data object GlobalMusicChartRoute

@Serializable
data object DownloadsRoute

@Serializable
data object LiveFeedRoute

@Serializable
data object SoundTrendsRoute

@Serializable
data object WatchHistoryRoute

@Serializable
data object LikedVideosRoute

@Serializable
data object UserPlaylistsRoute

@Serializable
data object SubscriptionsRoute

enum class TopTab(
    val id: String,
    val route: Any,
    val labelAz: String,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector,
    val testTag: String,
    @DrawableRes val customIconRes: Int? = null
) {
    HOME("home", HomeRoute, "Ana səhifə", Icons.Filled.Home, Icons.Outlined.Home, "nav_home"),
    SHORTS("shorts", ShortsRoute, "Shorts", Icons.Filled.Home, Icons.Outlined.Home, "nav_shorts", R.drawable.ic_nav_shorts),
    POSTS("posts", PostsRoute, "Postlar", Icons.Filled.Home, Icons.Outlined.Home, "nav_posts", R.drawable.ic_nav_posts),
    SUBSCRIPTIONS("subscriptions", SubscriptionsTabRoute, "İzlənilənlər", Icons.Filled.Subscriptions, Icons.Outlined.Subscriptions, "nav_subscriptions", R.drawable.ic_nav_following),
    YOU("you", YouRoute, "Siz", Icons.Filled.Person, Icons.Outlined.Person, "nav_you")
}

private data class ResolvedTopTab(
    val id: String,
    val route: Any,
    val defaultLabelAz: String,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector,
    val testTag: String,
    @DrawableRes val customIconRes: Int? = null,
    val customLabel: String? = null,
    val badgeText: String? = null
) {
    fun localizedLabel(strings: AppStrings): String = customLabel ?: when (id) {
        "home" -> strings.navHome
        "shorts" -> strings.navShorts
        "posts" -> strings.navPosts
        "subscriptions" -> "İzlənilənlər"
        "music" -> strings.navMusic
        "trending" -> strings.navTrending
        "downloads" -> "Endirilənlər"
        "you" -> strings.navYou
        else -> defaultLabelAz
    }

    fun matchesDestination(destination: androidx.navigation.NavDestination?): Boolean = when (id) {
        "home" -> destination?.hierarchy?.any { it.hasRoute<HomeRoute>() } == true
        "shorts" -> destination?.hierarchy?.any { it.hasRoute<ShortsRoute>() } == true
        "posts" -> destination?.hierarchy?.any { it.hasRoute<PostsRoute>() } == true
        "subscriptions" -> destination?.hierarchy?.any { it.hasRoute<SubscriptionsTabRoute>() } == true
        "music" -> destination?.hierarchy?.any { it.hasRoute<MusicRoute>() } == true
        "trending" -> destination?.hierarchy?.any { it.hasRoute<TrendingRoute>() } == true
        "downloads" -> destination?.hierarchy?.any { it.hasRoute<DownloadsRoute>() } == true
        "you" -> destination?.hierarchy?.any { it.hasRoute<YouRoute>() } == true
        else -> false
    }

    companion object {
        fun fromRemoteItem(item: RemoteTabItem): ResolvedTopTab? {
            val labelOverride = item.label.takeIf { it.isNotBlank() }
            val badge = item.badgeText?.takeIf { it.isNotBlank() }
            return when (item.id.lowercase()) {
                "home" -> ResolvedTopTab("home", HomeRoute, TopTab.HOME.labelAz, TopTab.HOME.selectedIcon, TopTab.HOME.unselectedIcon, TopTab.HOME.testTag, TopTab.HOME.customIconRes, labelOverride, badge)
                "shorts" -> ResolvedTopTab("shorts", ShortsRoute, TopTab.SHORTS.labelAz, TopTab.SHORTS.selectedIcon, TopTab.SHORTS.unselectedIcon, TopTab.SHORTS.testTag, TopTab.SHORTS.customIconRes, labelOverride, badge)
                "posts" -> ResolvedTopTab("posts", PostsRoute, TopTab.POSTS.labelAz, TopTab.POSTS.selectedIcon, TopTab.POSTS.unselectedIcon, TopTab.POSTS.testTag, TopTab.POSTS.customIconRes, labelOverride, badge)
                "subscriptions" -> ResolvedTopTab("subscriptions", SubscriptionsTabRoute, TopTab.SUBSCRIPTIONS.labelAz, TopTab.SUBSCRIPTIONS.selectedIcon, TopTab.SUBSCRIPTIONS.unselectedIcon, TopTab.SUBSCRIPTIONS.testTag, TopTab.SUBSCRIPTIONS.customIconRes, labelOverride, badge)
                "music" -> ResolvedTopTab("music", MusicRoute, "Music", Icons.Filled.MusicNote, Icons.Outlined.MusicNote, "nav_music", null, labelOverride, badge)
                "trending" -> ResolvedTopTab("trending", TrendingRoute, "Trend", Icons.Filled.LocalFireDepartment, Icons.Outlined.LocalFireDepartment, "nav_trending", null, labelOverride, badge)
                "downloads" -> ResolvedTopTab("downloads", DownloadsRoute, "Endirilənlər", Icons.Filled.Download, Icons.Outlined.Download, "nav_downloads", null, labelOverride, badge)
                "you" -> ResolvedTopTab("you", YouRoute, TopTab.YOU.labelAz, TopTab.YOU.selectedIcon, TopTab.YOU.unselectedIcon, TopTab.YOU.testTag, TopTab.YOU.customIconRes, labelOverride, badge)
                else -> null
            }
        }
    }
}

@Composable
fun YouTubeGoAppRoot(
    settingsViewModel: SettingsViewModel = viewModel(),
    playerViewModel: PlayerViewModel = viewModel(),
    homeViewModel: HomeViewModel = viewModel(),
    shortsViewModel: ShortsViewModel = viewModel(),
    postsViewModel: PostsViewModel = viewModel(),
    musicViewModel: MusicViewModel = viewModel(),
    trendingViewModel: TrendingViewModel = viewModel(),
    searchViewModel: SearchViewModel = viewModel(),
    youViewModel: YouViewModel = viewModel()
) {
    val context = LocalContext.current
    val app = context.applicationContext as YouTubeGoApp
    val remoteSnapshot by app.remoteConfigManager.snapshot.collectAsStateWithLifecycle()
    val remoteConfig = remoteSnapshot.config
    val settings by settingsViewModel.settings.collectAsStateWithLifecycle()
    val playerState by playerViewModel.uiState.collectAsStateWithLifecycle()
    val navController = rememberNavController()
    val backStackEntry by navController.currentBackStackEntryAsState()
    val currentDestination = backStackEntry?.destination
    val lifecycleOwner = LocalLifecycleOwner.current

    val isOnShortsRoute = currentDestination?.hierarchy?.any { it.hasRoute<ShortsRoute>() } == true
    val isOnShortsPlayerRoute = currentDestination?.hierarchy?.any { it.hasRoute<ShortsPlayerRoute>() } == true
    val isOnGoogleAuthRoute = currentDestination?.hierarchy?.any { it.hasRoute<GoogleAuthRoute>() } == true
    val showTopLevelNav = currentDestination?.hierarchy?.any { dest ->
        dest.hasRoute<HomeRoute>() ||
            dest.hasRoute<ShortsRoute>() ||
            dest.hasRoute<PostsRoute>() ||
            dest.hasRoute<SubscriptionsTabRoute>() ||
            dest.hasRoute<MusicRoute>() ||
            dest.hasRoute<YouRoute>()
    } ?: true

    val isExpandedPlayer = playerState.displayMode == PlayerDisplayMode.EXPANDED ||
        playerState.displayMode == PlayerDisplayMode.FULLSCREEN
    val isMiniPlayer = playerState.displayMode == PlayerDisplayMode.MINI &&
        playerState.currentVideoItem != null

    val isShortsActive = isOnShortsRoute && !isExpandedPlayer && !isOnShortsPlayerRoute
    val allowShortsAutoPlay = isShortsActive && !(isMiniPlayer && playerState.isPlaying)

    var isAppInForeground by remember { mutableStateOf(true) }
    var askedNotificationPermission by remember { mutableStateOf(false) }

    val notificationPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { }

    LaunchedEffect(playerState.currentVideoItem?.id) {
        if (playerState.currentVideoItem != null &&
            !askedNotificationPermission &&
            Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU
        ) {
            val granted = ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED
            if (!granted) {
                askedNotificationPermission = true
                notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
            }
        }
    }

    // Single coordinated playback: main/mini player active -> pause Shorts immediately
    LaunchedEffect(playerState.isPlaying) {
        if (playerState.isPlaying) {
            shortsViewModel.setTabVisibility(false)
        }
    }

    // Keep long-form/music audio playing in background (MediaSessionService); pause Shorts & UI ticker only
    DisposableEffect(lifecycleOwner, allowShortsAutoPlay) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_STOP) {
                isAppInForeground = false
                playerViewModel.setUiForeground(false)
                shortsViewModel.setTabVisibility(false)
            } else if (event == Lifecycle.Event.ON_START) {
                isAppInForeground = true
                playerViewModel.setUiForeground(true)
                app.remoteConfigManager.onAppForegrounded()
                if (allowShortsAutoPlay) {
                    shortsViewModel.setTabVisibility(true)
                }
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    val minimizeIfExpanded: () -> Unit = {
        if (playerState.displayMode == PlayerDisplayMode.EXPANDED ||
            playerState.displayMode == PlayerDisplayMode.FULLSCREEN
        ) {
            playerViewModel.setDisplayMode(PlayerDisplayMode.MINI)
        }
    }

    val openShortsFromItem: (VideoItem, List<VideoItem>) -> Unit = { video, queue ->
        playerViewModel.pauseForExternalPlayer()
        minimizeIfExpanded()
        shortsViewModel.setTabVisibility(false)
        val shortItem = if (ShortsEligibilityRules.isShortVideo(video)) {
            video
        } else {
            video.copy(isShort = true, url = "https://www.youtube.com/shorts/${video.id}")
        }
        val launchNonce = PendingShortsLaunchHolder.set(shortItem, queue)
        navController.navigate(ShortsPlayerRoute(videoId = shortItem.id, launchNonce = launchNonce)) {
            launchSingleTop = false
        }
    }

    val playStandardVideo: (VideoItem) -> Unit = { video ->
        if (ShortsEligibilityRules.isShortVideo(video)) {
            openShortsFromItem(video, listOf(video))
        } else {
            shortsViewModel.setTabVisibility(false)
            playerViewModel.playVideo(video)
        }
    }

    val playQueuedVideo: (VideoItem, List<VideoItem>) -> Unit = { video, queue ->
        if (ShortsEligibilityRules.isShortVideo(video)) {
            openShortsFromItem(video, queue.filter { ShortsEligibilityRules.isShortVideo(it) })
        } else {
            shortsViewModel.setTabVisibility(false)
            playerViewModel.playVideo(video, queue = queue)
        }
    }

    val navigateToResolvedTab: (ResolvedTopTab) -> Unit = { resolved ->
        // Keep Mini Player playing across all tabs; auto-minimize if expanded
        minimizeIfExpanded()
        if (resolved.id != "shorts") {
            shortsViewModel.setTabVisibility(false)
        }
        navController.navigate(resolved.route) {
            popUpTo(navController.graph.findStartDestination().id) {
                saveState = true
            }
            launchSingleTop = true
            restoreState = true
        }
    }

    val navigateToTab: (TopTab) -> Unit = { tab ->
        minimizeIfExpanded()
        if (tab != TopTab.SHORTS) {
            shortsViewModel.setTabVisibility(false)
        }
        navController.navigate(tab.route) {
            popUpTo(navController.graph.findStartDestination().id) {
                saveState = true
            }
            launchSingleTop = true
            restoreState = true
        }
    }

    val handleDeepLink: (YouTubeDeepLink) -> Unit = { link ->
        when (link) {
            is YouTubeDeepLink.Video -> {
                shortsViewModel.setTabVisibility(false)
                val videoItem = VideoItem(
                    id = link.videoId,
                    url = "https://www.youtube.com/watch?v=${link.videoId}",
                    title = "YouTube Video",
                    channelName = "",
                    channelUrl = "",
                    channelAvatarUrl = "",
                    thumbnailUrl = "https://i.ytimg.com/vi/${link.videoId}/hqdefault.jpg",
                    viewCount = -1L,
                    viewCountText = "",
                    uploadDateText = "",
                    durationSeconds = 0L,
                    durationText = ""
                )
                val initialSeek = (link.startSeconds ?: 0L) * 1000L
                playerViewModel.playVideo(videoItem, openFullscreen = false, initialSeekMs = initialSeek)
            }
            is YouTubeDeepLink.Shorts -> {
                val shortItem = VideoItem(
                    id = link.videoId,
                    url = "https://www.youtube.com/shorts/${link.videoId}",
                    title = "YouTube Shorts",
                    channelName = "",
                    channelUrl = "",
                    channelAvatarUrl = "",
                    thumbnailUrl = "https://i.ytimg.com/vi/${link.videoId}/hqdefault.jpg",
                    viewCount = -1L,
                    viewCountText = "",
                    uploadDateText = "",
                    durationSeconds = 0L,
                    durationText = "",
                    isShort = true
                )
                openShortsFromItem(shortItem, listOf(shortItem))
            }
            is YouTubeDeepLink.Playlist -> {
                minimizeIfExpanded()
                val playlistUrl = if (link.playlistId.startsWith("http")) link.playlistId
                else "https://www.youtube.com/playlist?list=${link.playlistId}"
                navController.navigate(PlaylistDetailRoute(playlistUrl))
            }
            is YouTubeDeepLink.Channel -> {
                minimizeIfExpanded()
                val chUrl = when {
                    link.channelIdOrHandleOrUrl.startsWith("http://") || link.channelIdOrHandleOrUrl.startsWith("https://") -> link.channelIdOrHandleOrUrl
                    link.channelIdOrHandleOrUrl.startsWith("UC") -> "https://www.youtube.com/channel/${link.channelIdOrHandleOrUrl}"
                    link.channelIdOrHandleOrUrl.startsWith("@") -> "https://www.youtube.com/${link.channelIdOrHandleOrUrl}"
                    else -> "https://www.youtube.com/${link.channelIdOrHandleOrUrl}"
                }
                navController.navigate(ChannelDetailRoute(chUrl))
            }
            is YouTubeDeepLink.CommunityPost -> {
                minimizeIfExpanded()
                navController.navigate(CommunityPostDetailRoute(postId = link.postId, channelUrl = link.channelUrl))
            }
            is YouTubeDeepLink.Music -> {
                minimizeIfExpanded()
                shortsViewModel.setTabVisibility(false)
                navController.navigate(MusicRoute) {
                    popUpTo(navController.graph.findStartDestination().id) {
                        saveState = true
                    }
                    launchSingleTop = true
                    restoreState = true
                }
            }
            is YouTubeDeepLink.Charts -> {
                minimizeIfExpanded()
                if (!link.countryCode.isNullOrBlank()) {
                    trendingViewModel.selectCountry(link.countryCode)
                }
                if (link.chartType == "music") {
                    trendingViewModel.selectCategory(com.example.data.model.TrendingCategory.MUSIC)
                }
                navController.navigate(TrendingRoute) {
                    popUpTo(navController.graph.findStartDestination().id) {
                        saveState = true
                    }
                    launchSingleTop = true
                    restoreState = true
                }
            }
            is YouTubeDeepLink.Search -> {
                minimizeIfExpanded()
                searchViewModel.onQueryChange(link.query)
                searchViewModel.submitSearch()
                navController.navigate(SearchRoute)
            }
            is YouTubeDeepLink.Unknown -> {
                minimizeIfExpanded()
                navController.navigate(HomeRoute) {
                    popUpTo(navController.graph.findStartDestination().id) {
                        saveState = true
                    }
                    launchSingleTop = true
                }
            }
        }
    }

    LaunchedEffect(Unit) {
        YouTubeDeepLinkManager.consumePendingLink()?.let { link ->
            if (remoteConfig.features.deepLinksEnabled) handleDeepLink(link)
        }
        YouTubeDeepLinkManager.deepLinkEvents.collect { link ->
            if (remoteConfig.features.deepLinksEnabled) handleDeepLink(link)
        }
    }

    val resolvedTopTabs = remember(remoteConfig.navigation.bottomTabs, remoteConfig.features) {
        val features = remoteConfig.features
        val baseTabs = remoteConfig.navigation.bottomTabs
            .filter { tabCfg ->
                tabCfg.enabled && when (tabCfg.id.lowercase()) {
                    "shorts" -> features.shortsEnabled
                    "posts" -> features.postsEnabled
                    "music" -> features.musicHubEnabled
                    "trending" -> features.trendingEnabled
                    "downloads" -> features.downloadsEnabled
                    else -> true
                }
            }
            .sortedBy { it.order }
            .mapNotNull { tabCfg: RemoteTabItem -> ResolvedTopTab.fromRemoteItem(tabCfg) }
            .toMutableList()
        if (baseTabs.none { it.id == "subscriptions" }) {
            val subTab = ResolvedTopTab.fromRemoteItem(RemoteTabItem(id = "subscriptions"))
            if (subTab != null) {
                val postsIndex = baseTabs.indexOfFirst { it.id == "posts" }
                if (postsIndex >= 0) {
                    baseTabs.add(postsIndex + 1, subTab)
                } else {
                    val youIndex = baseTabs.indexOfFirst { it.id == "you" }
                    if (youIndex >= 0) baseTabs.add(youIndex, subTab) else baseTabs.add(subTab)
                }
            }
        }
        baseTabs.ifEmpty {
            listOfNotNull(
                ResolvedTopTab.fromRemoteItem(RemoteTabItem(id = "home")),
                ResolvedTopTab.fromRemoteItem(RemoteTabItem(id = "subscriptions")),
                ResolvedTopTab.fromRemoteItem(RemoteTabItem(id = "you"))
            )
        }
    }

    val dispatchRemoteAction: (RemoteAction) -> Unit = { action ->
        minimizeIfExpanded()
        shortsViewModel.setTabVisibility(false)
        when (action.type.lowercase()) {
            "route" -> when (action.target.lowercase()) {
                "home" -> navigateToTab(TopTab.HOME)
                "shorts" -> if (remoteConfig.features.shortsEnabled) navigateToTab(TopTab.SHORTS)
                "posts" -> if (remoteConfig.features.postsEnabled) navigateToTab(TopTab.POSTS)
                "subscriptions" -> navigateToTab(TopTab.SUBSCRIPTIONS)
                "you" -> navigateToTab(TopTab.YOU)
                "music" -> if (remoteConfig.features.musicHubEnabled) {
                    navController.navigate(MusicRoute) {
                        popUpTo(navController.graph.findStartDestination().id) { saveState = true }
                        launchSingleTop = true
                        restoreState = true
                    }
                }
                "trending" -> if (remoteConfig.features.trendingEnabled) {
                    navController.navigate(TrendingRoute) {
                        popUpTo(navController.graph.findStartDestination().id) { saveState = true }
                        launchSingleTop = true
                        restoreState = true
                    }
                }
                "global_chart" -> if (remoteConfig.features.globalMusicChartEnabled) {
                    navController.navigate(GlobalMusicChartRoute) { launchSingleTop = true }
                }
                "search" -> navController.navigate(SearchRoute) { launchSingleTop = true }
                "downloads" -> if (remoteConfig.features.downloadsEnabled) {
                    navController.navigate(DownloadsRoute) { launchSingleTop = true }
                }
                "settings" -> navController.navigate(SettingsRoute) { launchSingleTop = true }
            }
            "trending" -> if (remoteConfig.features.trendingEnabled) {
                val cat = com.example.data.model.TrendingCategory.entries.firstOrNull {
                    it.name.equals(action.target, ignoreCase = true)
                } ?: com.example.data.model.TrendingCategory.NOW
                trendingViewModel.selectCategory(cat)
                navController.navigate(TrendingRoute) {
                    popUpTo(navController.graph.findStartDestination().id) { saveState = true }
                    launchSingleTop = true
                    restoreState = true
                }
            }
            "search" -> {
                val query = action.target.trim()
                if (query.isNotEmpty()) {
                    searchViewModel.onQueryChange(query)
                    searchViewModel.submitSearch(query)
                }
                navController.navigate(SearchRoute) { launchSingleTop = true }
            }
            "playlist" -> if (action.target.isNotBlank()) {
                val url = if (action.target.startsWith("http")) action.target
                else "https://www.youtube.com/playlist?list=${action.target}"
                navController.navigate(PlaylistDetailRoute(url))
            }
            "channel" -> if (action.target.isNotBlank()) {
                navController.navigate(ChannelDetailRoute(action.target))
            }
            "https_url" -> if (RemoteConfigValidator.isValidHttpsUrl(action.target)) {
                runCatching {
                    context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(action.target)))
                }
            }
            "refresh_config" -> app.remoteConfigManager.refreshNow(force = true)
            "open_apk_update" -> {
                val updateUrl = remoteConfig.apkUpdate.officialUpdateUrl
                if (RemoteConfigValidator.isValidHttpsUrl(updateUrl)) {
                    runCatching {
                        context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(updateUrl)))
                    }
                }
            }
        }
    }

    val appStrings = remember(settings.languageCode) { AppStrings.forLanguage(settings.languageCode) }

    CompositionLocalProvider(
        LocalAppStrings provides appStrings,
        LocalRemoteConfigSnapshot provides remoteSnapshot
    ) {
        YouTubeGoTheme(
            themeMode = settings.themeMode,
            remoteTheme = remoteConfig.theme
        ) {
            val drawerState = rememberDrawerState(initialValue = DrawerValue.Closed)
            val coroutineScope = rememberCoroutineScope()
            val isOnHomeRoute = currentDestination?.hierarchy?.any { it.hasRoute<HomeRoute>() } == true
            val selectedExploreCategory = when {
                currentDestination?.hierarchy?.any { it.hasRoute<TrendingRoute>() } == true -> ExploreCategory.TRENDING
                currentDestination?.hierarchy?.any { it.hasRoute<MusicRoute>() } == true -> ExploreCategory.MUSIC
                currentDestination?.hierarchy?.any { it.hasRoute<GlobalMusicChartRoute>() } == true -> ExploreCategory.CHARTS
                else -> null
            }

            BackHandler(enabled = drawerState.isOpen) {
                coroutineScope.launch { drawerState.close() }
            }

            ModalNavigationDrawer(
                drawerState = drawerState,
                gesturesEnabled = (isOnHomeRoute && !isExpandedPlayer) || drawerState.isOpen,
                scrimColor = Color.Black.copy(alpha = 0.58f),
                drawerContent = {
                    ExploreDrawerContent(
                        selectedCategory = selectedExploreCategory,
                        onSelectCategory = { category ->
                            if (!category.isEnabled) return@ExploreDrawerContent
                            coroutineScope.launch { drawerState.close() }
                            minimizeIfExpanded()
                            shortsViewModel.setTabVisibility(false)
                            when (category) {
                                ExploreCategory.TRENDING -> dispatchRemoteAction(RemoteAction("route", "trending"))
                                ExploreCategory.MUSIC -> dispatchRemoteAction(RemoteAction("route", "music"))
                                ExploreCategory.CHARTS -> dispatchRemoteAction(RemoteAction("route", "global_chart"))
                                else -> Unit
                            }
                        },
                        remoteItems = remoteConfig.navigation.exploreMenuItems,
                        onSelectRemoteItem = { remoteItem ->
                            if (!remoteItem.enabled) return@ExploreDrawerContent
                            coroutineScope.launch { drawerState.close() }
                            dispatchRemoteAction(remoteItem.action)
                        }
                    )
                }
            ) {
            BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
            val isWideScreen = maxWidth >= 840.dp
            val density = LocalDensity.current
            var measuredBottomBarHeightDp by remember { mutableStateOf(60.dp) }
            val targetBottomPadding = when {
                isWideScreen -> 24.dp
                showTopLevelNav -> maxOf(68.dp, measuredBottomBarHeightDp + 8.dp)
                else -> 24.dp
            }
            val bottomContentPadding by animateDpAsState(
                targetValue = targetBottomPadding,
                animationSpec = tween(durationMillis = 180),
                label = "bottom_content_padding"
            )

            LiquidGlassBackdrop(modifier = Modifier.fillMaxSize()) {
                Row(modifier = Modifier.fillMaxSize()) {
                    AnimatedVisibility(
                        visible = isWideScreen && showTopLevelNav && !isExpandedPlayer,
                        enter = slideInHorizontally(animationSpec = tween(200)) { -it } + fadeIn(tween(180)),
                        exit = slideOutHorizontally(animationSpec = tween(170)) { -it } + fadeOut(tween(150))
                    ) {
                        LiquidGlassNavigationRail(
                            tabs = resolvedTopTabs,
                            selectedRouteMatches = { tab -> tab.matchesDestination(currentDestination) },
                            onSelectTab = navigateToResolvedTab,
                            onOpenSearch = { navController.navigate(SearchRoute) },
                            forceDarkStyle = isOnShortsRoute
                        )
                    }

                    Box(modifier = Modifier.weight(1f).fillMaxHeight()) {
                        NavHost(
                            navController = navController,
                            startDestination = HomeRoute,
                            enterTransition = { fadeIn(tween(110)) },
                            exitTransition = { fadeOut(tween(90)) },
                            popEnterTransition = { fadeIn(tween(110)) },
                            popExitTransition = { fadeOut(tween(90)) }
                        ) {
                            composable<HomeRoute> {
                                HomeScreen(
                                    onOpenSearch = { navController.navigate(SearchRoute) },
                                    onPlayVideo = playStandardVideo,
                                    onOpenShortsVideo = openShortsFromItem,
                                    onOpenPlaylist = { url -> navController.navigate(PlaylistDetailRoute(url)) },
                                    onOpenChannel = { url -> navController.navigate(ChannelDetailRoute(url)) },
                                    bottomContentPadding = bottomContentPadding,
                                    onOpenExplore = { coroutineScope.launch { drawerState.open() } },
                                    onRemoteAction = dispatchRemoteAction,
                                    onDismissBanner = { app.remoteConfigManager.dismissBanner(it) },
                                    viewModel = homeViewModel
                                )
                            }

                            composable<ShortsRoute> {
                                ShortsScreen(
                                    isTabActive = isShortsActive,
                                    allowAutoPlay = allowShortsAutoPlay,
                                    bottomContentPadding = if (isWideScreen) 16.dp else measuredBottomBarHeightDp + 16.dp,
                                    onExplicitStartShort = { playerViewModel.pauseForExternalPlayer() },
                                    onOpenChannel = { url -> navController.navigate(ChannelDetailRoute(url)) },
                                    onOpenSearch = {
                                        shortsViewModel.setTabVisibility(false)
                                        navController.navigate(SearchRoute) { launchSingleTop = true }
                                    },
                                    onOpenLiveFeed = {
                                        shortsViewModel.setTabVisibility(false)
                                        navController.navigate(LiveFeedRoute) { launchSingleTop = true }
                                    },
                                    onOpenSoundTrends = {
                                        shortsViewModel.setTabVisibility(false)
                                        navController.navigate(SoundTrendsRoute) { launchSingleTop = true }
                                    },
                                    onPlayVideo = playStandardVideo,
                                    viewModel = shortsViewModel,
                                    onOpenDownloads = {
                                        shortsViewModel.setTabVisibility(false)
                                        navController.navigate(DownloadsRoute)
                                    }
                                )
                            }

                            composable<PostsRoute> {
                                PostsScreen(
                                    onOpenSearch = { navController.navigate(SearchRoute) },
                                    onPlayVideo = playStandardVideo,
                                    onOpenChannel = { url -> navController.navigate(ChannelDetailRoute(url)) },
                                    bottomContentPadding = bottomContentPadding,
                                    viewModel = postsViewModel
                                )
                            }

                            composable<SubscriptionsTabRoute> {
                                YouSubscriptionsContent(
                                    showBackButton = false,
                                    bottomContentPadding = bottomContentPadding,
                                    onBack = {},
                                    onOpenChannel = { url -> navController.navigate(ChannelDetailRoute(url)) },
                                    onOpenSearch = { navController.navigate(SearchRoute) },
                                    onOpenGoogleLogin = { switchAccount ->
                                        navController.navigate(GoogleAuthRoute(switchAccount = switchAccount)) {
                                            launchSingleTop = true
                                        }
                                    },
                                    viewModel = youViewModel
                                )
                            }

                            composable<ShortsPlayerRoute> { entry ->
                                val route = entry.toRoute<ShortsPlayerRoute>()
                                val standaloneVm: ShortsViewModel = viewModel(entry)
                                LaunchedEffect(route.launchNonce) {
                                    PendingShortsLaunchHolder.consume(route.launchNonce)?.let { launch ->
                                        standaloneVm.openShortSession(
                                            initialVideo = launch.initialVideo,
                                            queue = launch.queue,
                                            offlineDownloads = launch.offlineDownloadsByVideoId
                                        )
                                    } ?: run {
                                        if (standaloneVm.uiState.value.videos.isEmpty() && route.videoId.isNotBlank()) {
                                            standaloneVm.openShortSession(
                                                VideoItem(
                                                    id = route.videoId,
                                                    url = "https://www.youtube.com/shorts/${route.videoId}",
                                                    title = "YouTube Shorts",
                                                    channelName = "",
                                                    channelUrl = "",
                                                    channelAvatarUrl = "",
                                                    thumbnailUrl = "https://i.ytimg.com/vi/${route.videoId}/hqdefault.jpg",
                                                    viewCount = -1L,
                                                    viewCountText = "",
                                                    uploadDateText = "",
                                                    durationSeconds = 0L,
                                                    durationText = "",
                                                    isShort = true
                                                ),
                                                emptyList()
                                            )
                                        }
                                    }
                                }
                                val canPlayStandalone = isOnShortsPlayerRoute && !isExpandedPlayer && isAppInForeground
                                ShortsScreen(
                                    isTabActive = canPlayStandalone,
                                    allowAutoPlay = true,
                                    bottomContentPadding = 12.dp,
                                    onExplicitStartShort = { playerViewModel.pauseForExternalPlayer() },
                                    onOpenChannel = { url ->
                                        standaloneVm.setTabVisibility(false)
                                        navController.navigate(ChannelDetailRoute(url))
                                    },
                                    viewModel = standaloneVm,
                                    onBack = { navController.popBackStack() },
                                    isStandalonePlayer = true,
                                    onOpenDownloads = {
                                        standaloneVm.setTabVisibility(false)
                                        navController.navigate(DownloadsRoute)
                                    }
                                )
                            }

                            composable<MusicRoute> {
                                MusicScreen(
                                    onPlayVideo = playStandardVideo,
                                    onPlayQueue = playQueuedVideo,
                                    onOpenPlaylist = { url -> navController.navigate(PlaylistDetailRoute(url)) },
                                    onOpenChannel = { url -> navController.navigate(ChannelDetailRoute(url)) },
                                    onOpenSearch = { navController.navigate(SearchRoute) },
                                    bottomContentPadding = bottomContentPadding,
                                    viewModel = musicViewModel,
                                    onBack = { navController.popBackStack() }
                                )
                            }

                            composable<TrendingRoute> {
                                TrendingScreen(
                                    onPlayVideo = playStandardVideo,
                                    onOpenSearch = { navController.navigate(SearchRoute) },
                                    onOpenSettings = { navController.navigate(SettingsRoute) },
                                    bottomContentPadding = bottomContentPadding,
                                    onBack = { navController.popBackStack() },
                                    onOpenChannel = { url -> navController.navigate(ChannelDetailRoute(url)) },
                                    viewModel = trendingViewModel
                                )
                            }

                            composable<YouRoute> {
                                YouScreen(
                                    onOpenSettings = { navController.navigate(SettingsRoute) },
                                    onOpenSearch = { navController.navigate(SearchRoute) },
                                    onOpenDownloads = { navController.navigate(DownloadsRoute) },
                                    onOpenHistory = { navController.navigate(WatchHistoryRoute) },
                                    onOpenLikedVideos = { navController.navigate(LikedVideosRoute) },
                                    onOpenPlaylists = { navController.navigate(UserPlaylistsRoute) },
                                    onOpenSubscriptions = { navController.navigate(SubscriptionsRoute) },
                                    onOpenMovies = {
                                        trendingViewModel.selectCategory(TrendingCategory.MOVIES)
                                        navController.navigate(TrendingRoute) { launchSingleTop = true }
                                    },
                                    onOpenChannel = { url -> navController.navigate(ChannelDetailRoute(url)) },
                                    onOpenRemotePlaylist = { url -> navController.navigate(PlaylistDetailRoute(url)) },
                                    onOpenGoogleLogin = { switchAccount ->
                                        navController.navigate(GoogleAuthRoute(switchAccount = switchAccount)) {
                                            launchSingleTop = true
                                        }
                                    },
                                    onPlayVideo = playStandardVideo,
                                    onRemoteAction = dispatchRemoteAction,
                                    onDismissBanner = { app.remoteConfigManager.dismissBanner(it) },
                                    bottomContentPadding = bottomContentPadding,
                                    viewModel = youViewModel
                                )
                            }

                            composable<GoogleAuthRoute> { entry ->
                                val route = entry.toRoute<GoogleAuthRoute>()
                                GoogleAuthWebViewScreen(
                                    switchAccount = route.switchAccount,
                                    viewModel = youViewModel,
                                    onClose = { navController.popBackStack() },
                                    onLoginSuccess = { navController.popBackStack() }
                                )
                            }

                            composable<SearchRoute> {
                                SearchScreen(
                                    onBack = { navController.popBackStack() },
                                    onPlayVideo = playStandardVideo,
                                    onOpenShortsVideo = openShortsFromItem,
                                    onOpenPlaylist = { url -> navController.navigate(PlaylistDetailRoute(url)) },
                                    onOpenChannel = { url -> navController.navigate(ChannelDetailRoute(url)) },
                                    bottomContentPadding = bottomContentPadding,
                                    viewModel = searchViewModel
                                )
                            }

                            composable<SettingsRoute> {
                                SettingsScreen(
                                    onBack = { navController.popBackStack() },
                                    viewModel = settingsViewModel
                                )
                            }

                            composable<PlaylistDetailRoute> { entry ->
                                val route = entry.toRoute<PlaylistDetailRoute>()
                                PlaylistDetailScreen(
                                    playlistUrl = route.playlistUrl,
                                    onBack = { navController.popBackStack() },
                                    onPlayVideo = playStandardVideo,
                                    onPlayQueue = playQueuedVideo,
                                    onOpenChannel = { url -> navController.navigate(ChannelDetailRoute(url)) },
                                    onOpenSearch = {
                                        navController.navigate(SearchRoute) {
                                            launchSingleTop = true
                                        }
                                    },
                                    onOpenDownloads = {
                                        navController.navigate(DownloadsRoute) {
                                            launchSingleTop = true
                                        }
                                    }
                                )
                            }

                            composable<ChannelDetailRoute> { entry ->
                                val route = entry.toRoute<ChannelDetailRoute>()
                                ChannelDetailScreen(
                                    channelUrl = route.channelUrl,
                                    onBack = { navController.popBackStack() },
                                    onPlayVideo = playStandardVideo,
                                    initialTab = route.initialTab,
                                    onOpenPlaylist = { url -> navController.navigate(PlaylistDetailRoute(url)) },
                                    onOpenChannel = { url -> navController.navigate(ChannelDetailRoute(url)) },
                                    onOpenShortsVideo = openShortsFromItem
                                )
                            }

                            composable<CommunityPostDetailRoute> { entry ->
                                val route = entry.toRoute<CommunityPostDetailRoute>()
                                CommunityPostDetailScreen(
                                    postId = route.postId,
                                    channelUrl = route.channelUrl,
                                    onBack = { navController.popBackStack() },
                                    onPlayVideo = playStandardVideo,
                                    onOpenChannel = { url -> navController.navigate(ChannelDetailRoute(url)) }
                                )
                            }

                            composable<GlobalMusicChartRoute> {
                                GlobalMusicTop100Screen(
                                    onBack = { navController.popBackStack() },
                                    onPlayVideo = playStandardVideo,
                                    onPlayQueue = playQueuedVideo,
                                    onOpenChannel = { url -> navController.navigate(ChannelDetailRoute(url)) }
                                )
                            }

                            composable<DownloadsRoute> {
                                val downloadsVm: com.example.ui.screens.downloads.DownloadsViewModel = viewModel()
                                val allDownloads by downloadsVm.downloads.collectAsStateWithLifecycle()
                                DownloadsScreen(
                                    onBack = { navController.popBackStack() },
                                    onPlayOfflineVideo = { download ->
                                        shortsViewModel.setTabVisibility(false)
                                        playerViewModel.playOfflineDownload(download)
                                    },
                                    onPlayOfflineShort = { download ->
                                        playerViewModel.pauseForExternalPlayer()
                                        shortsViewModel.setTabVisibility(false)
                                        val nonce = PendingShortsLaunchHolder.setOffline(download, allDownloads)
                                        navController.navigate(ShortsPlayerRoute(download.videoId, nonce))
                                    },
                                    onPlayOfflineAudio = { download ->
                                        shortsViewModel.setTabVisibility(false)
                                        playerViewModel.playOfflineDownload(download)
                                    },
                                    bottomContentPadding = bottomContentPadding,
                                    viewModel = downloadsVm
                                )
                            }

                            composable<LiveFeedRoute> {
                                val liveState by shortsViewModel.liveState.collectAsStateWithLifecycle()
                                LiveFeed(
                                    state = liveState,
                                    onBack = { navController.popBackStack() },
                                    onLoadLive = { force -> shortsViewModel.loadLiveFeed(forceRefresh = force) },
                                    onPlayVideo = { liveVideo ->
                                        shortsViewModel.setTabVisibility(false)
                                        playerViewModel.playVideo(liveVideo)
                                    },
                                    onOpenChannel = { url -> navController.navigate(ChannelDetailRoute(url)) }
                                )
                            }

                            composable<SoundTrendsRoute> {
                                val trendsState by shortsViewModel.soundTrendsState.collectAsStateWithLifecycle()
                                SoundTrendsScreen(
                                    state = trendsState,
                                    onBack = { navController.popBackStack() },
                                    onLoadTrends = { force -> shortsViewModel.loadSoundTrends(forceRefresh = force) },
                                    onSelectSoundForCreation = { item -> shortsViewModel.openUseSoundSheet(item) },
                                    onDismissCreationSheet = { shortsViewModel.dismissUseSoundSheet() },
                                    onOpenSampleVideo = { video, queue ->
                                        if (ShortsEligibilityRules.isShortVideo(video)) {
                                            openShortsFromItem(video, queue)
                                        } else {
                                            playStandardVideo(video)
                                        }
                                    },
                                    onOpenSearch = {
                                        navController.navigate(SearchRoute) { launchSingleTop = true }
                                    }
                                )
                            }

                            composable<WatchHistoryRoute> {
                                WatchHistoryScreen(
                                    onBack = { navController.popBackStack() },
                                    onPlayVideo = playStandardVideo,
                                    viewModel = youViewModel
                                )
                            }

                            composable<LikedVideosRoute> {
                                LikedVideosScreen(
                                    onBack = { navController.popBackStack() },
                                    onPlayVideo = playStandardVideo,
                                    viewModel = youViewModel
                                )
                            }

                            composable<UserPlaylistsRoute> {
                                UserPlaylistsScreen(
                                    onBack = { navController.popBackStack() },
                                    onPlayVideo = playStandardVideo,
                                    onOpenRemotePlaylist = { url -> navController.navigate(PlaylistDetailRoute(url)) },
                                    viewModel = youViewModel
                                )
                            }

                            composable<SubscriptionsRoute> {
                                SubscriptionsScreen(
                                    onBack = { navController.popBackStack() },
                                    onOpenChannel = { url -> navController.navigate(ChannelDetailRoute(url)) },
                                    viewModel = youViewModel,
                                    onOpenSearch = { navController.navigate(SearchRoute) },
                                    onOpenGoogleLogin = { switchAccount ->
                                        navController.navigate(GoogleAuthRoute(switchAccount = switchAccount)) {
                                            launchSingleTop = true
                                        }
                                    }
                                )
                            }
                        }

                        // Minimalist Official YouTube-Style Bottom Navigation Bar
                        androidx.compose.animation.AnimatedVisibility(
                            visible = !isWideScreen && showTopLevelNav && !isExpandedPlayer,
                            enter = slideInVertically(animationSpec = tween(180)) { it } + fadeIn(tween(150)),
                            exit = slideOutVertically(animationSpec = tween(150)) { it } + fadeOut(tween(130)),
                            modifier = Modifier
                                .align(Alignment.BottomCenter)
                                .fillMaxWidth()
                        ) {
                            LiquidGlassBottomBar(
                                tabs = resolvedTopTabs,
                                selectedRouteMatches = { tab -> tab.matchesDestination(currentDestination) },
                                onSelectTab = navigateToResolvedTab,
                                forceDarkStyle = isOnShortsRoute,
                                modifier = Modifier.onSizeChanged { size ->
                                    val measuredDp = with(density) { size.height.toDp() }
                                    if (measuredDp > 0.dp && measuredDp != measuredBottomBarHeightDp) {
                                        measuredBottomBarHeightDp = measuredDp
                                    }
                                }
                            )
                        }

                        // Floating Draggable Bottom-Right Mini Player
                        if (isMiniPlayer && !isExpandedPlayer && !isOnShortsPlayerRoute && !isOnGoogleAuthRoute) {
                            var miniSurfaceReady by remember { mutableStateOf(false) }
                            LaunchedEffect(isAppInForeground, isExpandedPlayer, isMiniPlayer) {
                                if (isAppInForeground && isMiniPlayer && !isExpandedPlayer) {
                                    delay(32L)
                                    miniSurfaceReady = true
                                } else {
                                    miniSurfaceReady = false
                                }
                            }
                            val bottomBarClearance = if (!isWideScreen && showTopLevelNav) measuredBottomBarHeightDp + 8.dp else 8.dp
                            FloatingMiniPlayer(
                                state = playerState,
                                exoPlayer = playerViewModel.exoPlayer,
                                attachVideoSurface = isAppInForeground && !isExpandedPlayer && miniSurfaceReady,
                                bottomNavReservedHeight = bottomBarClearance,
                                onExpand = {
                                    shortsViewModel.setTabVisibility(false)
                                    playerViewModel.setDisplayMode(PlayerDisplayMode.EXPANDED)
                                },
                                onTogglePlay = { playerViewModel.togglePlayPause() },
                                onClose = { playerViewModel.setDisplayMode(PlayerDisplayMode.HIDDEN) },
                                progressFlow = playerViewModel.playbackProgress
                            )
                        }

                        // Fullscreen / Expanded Video Player Overlay
                        androidx.compose.animation.AnimatedVisibility(
                            visible = isExpandedPlayer,
                            enter = slideInVertically { it } + fadeIn(tween(150)),
                            exit = slideOutVertically { it } + fadeOut(tween(130))
                        ) {
                            ExpandedPlayerScreen(
                                playerViewModel = playerViewModel,
                                isUiForeground = isAppInForeground,
                                onOpenChannel = { url ->
                                    playerViewModel.setDisplayMode(PlayerDisplayMode.MINI)
                                    navController.navigate(ChannelDetailRoute(url))
                                },
                                onOpenChannelTab = { url, tab ->
                                    playerViewModel.setDisplayMode(PlayerDisplayMode.MINI)
                                    navController.navigate(ChannelDetailRoute(url, initialTab = tab))
                                },
                                onSearchHashtag = { hashtag ->
                                    playerViewModel.setDisplayMode(PlayerDisplayMode.MINI)
                                    searchViewModel.onQueryChange(hashtag)
                                    searchViewModel.submitSearch(hashtag)
                                    navController.navigate(SearchRoute) {
                                        launchSingleTop = true
                                    }
                                },
                                onOpenTrendingCategory = { category ->
                                    playerViewModel.setDisplayMode(PlayerDisplayMode.MINI)
                                    shortsViewModel.setTabVisibility(false)
                                    trendingViewModel.selectCategory(category)
                                    navController.navigate(TrendingRoute) {
                                        popUpTo(navController.graph.findStartDestination().id) {
                                            saveState = true
                                        }
                                        launchSingleTop = true
                                        restoreState = true
                                    }
                                },
                                onOpenGlobalMusicChart = {
                                    playerViewModel.setDisplayMode(PlayerDisplayMode.MINI)
                                    shortsViewModel.setTabVisibility(false)
                                    navController.navigate(GlobalMusicChartRoute) {
                                        launchSingleTop = true
                                    }
                                },
                                onOpenShortsVideo = openShortsFromItem,
                                onOpenDownloads = {
                                    playerViewModel.setDisplayMode(PlayerDisplayMode.MINI)
                                    shortsViewModel.setTabVisibility(false)
                                    navController.navigate(DownloadsRoute) {
                                        launchSingleTop = true
                                    }
                                }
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

@Composable
private fun LiquidGlassBottomBar(
    tabs: List<ResolvedTopTab>,
    selectedRouteMatches: (ResolvedTopTab) -> Boolean,
    onSelectTab: (ResolvedTopTab) -> Unit,
    forceDarkStyle: Boolean,
    modifier: Modifier = Modifier
) {
    val glass = LocalLiquidGlassColors.current
    val strings = LocalAppStrings.current
    val useDarkChrome = forceDarkStyle || glass.isDark

    val barBackground = if (useDarkChrome) Color(0xFF0F0F0F) else MaterialTheme.colorScheme.background
    val dividerColor = if (useDarkChrome) Color(0x22FFFFFF) else Color(0x1A000000)
    val activeColor = if (useDarkChrome) Color(0xFFFFFFFF) else Color(0xFF0F0F0F)
    val inactiveColor = if (useDarkChrome) Color(0xFFAAAAAA) else Color(0xFF606060)

    Column(
        modifier = modifier
            .fillMaxWidth()
            .background(barBackground)
            .navigationBarsPadding()
    ) {
        HorizontalDivider(
            thickness = 0.5.dp,
            color = dividerColor
        )
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(58.dp)
                .padding(horizontal = 2.dp),
            horizontalArrangement = Arrangement.SpaceEvenly,
            verticalAlignment = Alignment.CenterVertically
        ) {
            tabs.forEach { tab ->
                val selected = selectedRouteMatches(tab)
                val labelText = tab.localizedLabel(strings)
                val itemColor = if (selected) activeColor else inactiveColor
                val interactionSource = remember { MutableInteractionSource() }

                Column(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight()
                        .minimumInteractiveComponentSize()
                        .clickable(
                            interactionSource = interactionSource,
                            indication = ripple(bounded = false, color = activeColor)
                        ) { onSelectTab(tab) }
                        .padding(vertical = 6.dp, horizontal = 2.dp)
                        .testTag(tab.testTag),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center
                ) {
                    TopTabIcon(
                        tab = tab,
                        selected = selected,
                        label = labelText,
                        tint = itemColor,
                        modifier = Modifier.size(24.dp)
                    )
                    Spacer(modifier = Modifier.height(3.dp))
                    Text(
                        text = labelText,
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontSize = if (tabs.size >= 5) androidx.compose.ui.unit.TextUnit(10f, androidx.compose.ui.unit.TextUnitType.Sp) else androidx.compose.ui.unit.TextUnit(11f, androidx.compose.ui.unit.TextUnitType.Sp)
                        ),
                        fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
                        color = itemColor,
                        maxLines = 1,
                        softWrap = false,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
    }
}

@Composable
private fun TopTabIcon(
    tab: ResolvedTopTab,
    selected: Boolean,
    label: String,
    tint: Color,
    modifier: Modifier = Modifier
) {
    val customRes = tab.customIconRes
    if (customRes != null) {
        Icon(
            painter = painterResource(id = customRes),
            contentDescription = label,
            tint = tint,
            modifier = modifier
        )
    } else {
        Icon(
            imageVector = if (selected) tab.selectedIcon else tab.unselectedIcon,
            contentDescription = label,
            tint = tint,
            modifier = modifier
        )
    }
}

@Composable
private fun LiquidGlassNavigationRail(
    tabs: List<ResolvedTopTab>,
    selectedRouteMatches: (ResolvedTopTab) -> Boolean,
    onSelectTab: (ResolvedTopTab) -> Unit,
    onOpenSearch: () -> Unit,
    forceDarkStyle: Boolean
) {
    val glass = LocalLiquidGlassColors.current
    val strings = LocalAppStrings.current
    val useDarkChrome = forceDarkStyle || glass.isDark
    val bgColor = if (useDarkChrome) Color(0xFF0F0F0F) else MaterialTheme.colorScheme.background
    val dividerColor = if (useDarkChrome) Color(0x22FFFFFF) else Color(0x1A000000)
    val activeColor = if (useDarkChrome) Color(0xFFFFFFFF) else Color(0xFF0F0F0F)
    val inactiveColor = if (useDarkChrome) Color(0xFFAAAAAA) else Color(0xFF606060)

    Row(modifier = Modifier.fillMaxHeight()) {
        Column(
            modifier = Modifier
                .fillMaxHeight()
                .width(80.dp)
                .background(bgColor)
                .statusBarsPadding()
                .navigationBarsPadding()
                .padding(vertical = 12.dp, horizontal = 4.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            LiquidGlassIconButton(
                onClick = onOpenSearch,
                size = 44.dp,
                modifier = Modifier.testTag("rail_search_button")
            ) {
                Icon(
                    imageVector = Icons.Filled.Search,
                    contentDescription = strings.search,
                    tint = activeColor
                )
            }

            Spacer(modifier = Modifier.height(6.dp))

            tabs.forEach { tab ->
                val selected = selectedRouteMatches(tab)
                val labelText = tab.localizedLabel(strings)
                val tint = if (selected) activeColor else inactiveColor
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .minimumInteractiveComponentSize()
                        .clip(RoundedCornerShape(8.dp))
                        .clickable { onSelectTab(tab) }
                        .padding(vertical = 8.dp, horizontal = 4.dp)
                        .testTag(tab.testTag),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    TopTabIcon(
                        tab = tab,
                        selected = selected,
                        label = labelText,
                        tint = tint,
                        modifier = Modifier.size(24.dp)
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = labelText,
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
                        color = tint,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
        Box(
            modifier = Modifier
                .fillMaxHeight()
                .width(0.5.dp)
                .background(dividerColor)
        )
    }
}
