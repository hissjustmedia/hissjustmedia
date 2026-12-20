package com.example.data.remote

import kotlinx.serialization.Serializable

const val SUPPORTED_REMOTE_SCHEMA_VERSION = 1

@Serializable
data class RemoteConfigPayload(
    val schemaVersion: Int = SUPPORTED_REMOTE_SCHEMA_VERSION,
    val configVersion: Long = 1L,
    val publishedAt: String = "",
    val ttlSeconds: Long = 300L,
    val compatibility: RemoteCompatibilityConfig = RemoteCompatibilityConfig(),
    val apkUpdate: RemoteApkUpdateConfig = RemoteApkUpdateConfig(),
    val theme: RemoteThemeConfig = RemoteThemeConfig(),
    val navigation: RemoteNavigationConfig = RemoteNavigationConfig(),
    val sections: RemoteSectionsConfig = RemoteSectionsConfig(),
    val buttons: RemoteButtonsConfig = RemoteButtonsConfig(),
    val features: RemoteFeatureFlags = RemoteFeatureFlags(),
    val parameters: RemoteFunctionalParameters = RemoteFunctionalParameters(),
    val versionOverrides: List<RemoteVersionOverride> = emptyList()
)

@Serializable
data class RemoteCompatibilityConfig(
    val minAppVersionCode: Int = 1,
    val maxAppVersionCode: Int? = null,
    val minSupportedSchemaVersion: Int = 1,
    val legacyFallbackNote: String = ""
)

@Serializable
data class RemoteApkUpdateConfig(
    val latestVersionCode: Int = 1,
    val latestVersionName: String = "1.0",
    val minSupportedVersionCode: Int = 1,
    val forceUpdate: Boolean = false,
    val title: String = "Yeni APK versiyası mövcuddur",
    val message: String = "Yeni native funksiyalar üçün rəsmi tətbiq yeniləməsini quraşdırın.",
    val officialUpdateUrl: String = "",
    val releaseNotes: String = ""
)

@Serializable
data class RemoteThemeConfig(
    val useServerThemeColors: Boolean = true,
    val primaryColorHex: String = "#FF2D55",
    val secondaryColorHex: String = "#38BDF8",
    val tertiaryColorHex: String = "#2DD4BF",
    val darkBackgroundTopHex: String = "#0A0D16",
    val darkBackgroundBottomHex: String = "#06080D",
    val lightBackgroundTopHex: String = "#F4F7FC",
    val lightBackgroundBottomHex: String = "#E7EDF8",
    val ambientGlowPrimaryHex: String = "#38FF2D55",
    val ambientGlowSecondaryHex: String = "#2838BDF8",
    val cardCornerRadiusDp: Float = 22f,
    val glassSurfaceAlphaScale: Float = 1.0f,
    val compactDensity: Boolean = false
)

@Serializable
data class RemoteNavigationConfig(
    val bottomTabs: List<RemoteTabItem> = RemoteConfigDefaults.defaultBottomTabs(),
    val exploreMenuItems: List<RemoteExploreItem> = RemoteConfigDefaults.defaultExploreMenuItems(),
    val homeFilters: List<RemoteHomeFilterItem> = RemoteConfigDefaults.defaultHomeFilters(),
    val defaultHomeFilterId: String = "ALL"
)

@Serializable
data class RemoteTabItem(
    val id: String,
    val label: String = "",
    val enabled: Boolean = true,
    val order: Int = 0,
    val badgeText: String? = null
)

@Serializable
data class RemoteExploreItem(
    val id: String,
    val label: String,
    val enabled: Boolean = true,
    val order: Int = 0,
    val iconName: String = "explore",
    val badgeText: String? = null,
    val action: RemoteAction = RemoteAction(type = "route", target = "trending")
)

@Serializable
data class RemoteHomeFilterItem(
    val id: String,
    val label: String = "",
    val enabled: Boolean = true,
    val order: Int = 0
)

@Serializable
data class RemoteAction(
    val type: String = "route",
    val target: String = "home",
    val extraParam: String? = null
)

@Serializable
data class RemoteSectionsConfig(
    val homeBanners: List<RemoteSectionBanner> = emptyList(),
    val youBanners: List<RemoteSectionBanner> = emptyList(),
    val showShortsShelf: Boolean = true,
    val shortsShelfMaxItems: Int = 2,
    val shortsShelfInsertIndex: Int = 1,
    val showInfoNotices: Boolean = true,
    val showYouHeroCard: Boolean = true,
    val youHeroTitleOverride: String? = null,
    val youHeroSubtitleOverride: String? = null,
    val showYouDownloadsCard: Boolean = true
)

@Serializable
data class RemoteSectionBanner(
    val id: String,
    val placement: String = "home_top",
    val title: String,
    val subtitle: String = "",
    val badgeText: String? = null,
    val iconName: String = "info",
    val accentColorHex: String? = null,
    val visible: Boolean = true,
    val order: Int = 0,
    val dismissible: Boolean = true,
    val action: RemoteAction? = null,
    val actionLabel: String? = null
)

@Serializable
data class RemoteButtonsConfig(
    val showHeaderCastButton: Boolean = true,
    val showHeaderNotificationsButton: Boolean = true,
    val showHeaderSearchButton: Boolean = true,
    val searchHintOverride: String? = null,
    val showPlayerDownloadButton: Boolean = true,
    val showPlayerShareButton: Boolean = true,
    val showPlayerCommentsSection: Boolean = true,
    val showPlayerRelatedVideos: Boolean = true,
    val homeQuickActions: List<RemoteQuickActionButton> = emptyList()
)

@Serializable
data class RemoteQuickActionButton(
    val id: String,
    val label: String,
    val iconName: String = "trending",
    val isAccent: Boolean = false,
    val visible: Boolean = true,
    val order: Int = 0,
    val action: RemoteAction = RemoteAction(type = "route", target = "trending")
)

@Serializable
data class RemoteFeatureFlags(
    val shortsEnabled: Boolean = true,
    val postsEnabled: Boolean = true,
    val musicHubEnabled: Boolean = true,
    val trendingEnabled: Boolean = true,
    val downloadsEnabled: Boolean = true,
    val globalMusicChartEnabled: Boolean = true,
    val deepLinksEnabled: Boolean = true
)

@Serializable
data class RemoteFunctionalParameters(
    val feedPageSize: Int = 24,
    val configRefreshIntervalMinutes: Int = 15,
    val networkTimeoutSeconds: Int = 12,
    val enableDataSaverMode: Boolean = false,
    val defaultQualityOverride: String? = null,
    val shortsAutoPlayDefault: Boolean? = null,
    val maxConcurrentDownloads: Int = 2
)

@Serializable
data class RemoteVersionOverride(
    val minVersionCode: Int = 1,
    val maxVersionCode: Int? = null,
    val description: String = "",
    val theme: RemoteThemeConfig? = null,
    val navigation: RemoteNavigationConfig? = null,
    val sections: RemoteSectionsConfig? = null,
    val buttons: RemoteButtonsConfig? = null,
    val features: RemoteFeatureFlags? = null,
    val parameters: RemoteFunctionalParameters? = null
)

enum class RemoteConfigSource {
    BUNDLED_DEFAULT,
    DISK_CACHE,
    REMOTE_HTTPS
}

enum class RemoteSyncStatus {
    IDLE,
    CHECKING,
    UPDATED,
    UP_TO_DATE,
    OFFLINE_FALLBACK,
    REJECTED_INVALID,
    INCOMPATIBLE_VERSION,
    SERVER_UNREACHABLE,
    NOT_CONFIGURED
}

data class RemoteConfigSnapshot(
    val config: RemoteConfigPayload = RemoteConfigDefaults.defaultPayload(),
    val source: RemoteConfigSource = RemoteConfigSource.BUNDLED_DEFAULT,
    val syncStatus: RemoteSyncStatus = RemoteSyncStatus.IDLE,
    val serverUrl: String = RemoteConfigDefaults.DEFAULT_SERVER_URL,
    val pinnedSha256: String = "",
    val etag: String? = null,
    val lastAttemptEpochMs: Long = 0L,
    val lastSuccessEpochMs: Long = 0L,
    val lastErrorSummary: String? = null,
    val hasPreviousRollback: Boolean = false,
    val appliedVersionRuleDescription: String? = null,
    val dismissedBannerIds: Set<String> = emptySet()
)

object RemoteConfigDefaults {
    // Configure your own HTTPS JSON endpoint here or in Settings -> Uzaqdan Yeniləmə.
    // Leaving this blank keeps the app cleanly on its bundled/cached config until configured.
    const val DEFAULT_SERVER_URL = ""

    fun defaultBottomTabs(): List<RemoteTabItem> = listOf(
        RemoteTabItem(id = "home", label = "", enabled = true, order = 0),
        RemoteTabItem(id = "shorts", label = "", enabled = true, order = 1),
        RemoteTabItem(id = "posts", label = "", enabled = true, order = 2),
        RemoteTabItem(id = "subscriptions", label = "", enabled = true, order = 3),
        RemoteTabItem(id = "you", label = "", enabled = true, order = 4)
    )

    fun defaultExploreMenuItems(): List<RemoteExploreItem> = listOf(
        RemoteExploreItem(
            id = "TRENDING",
            label = "Trending",
            enabled = true,
            order = 0,
            iconName = "trending",
            action = RemoteAction(type = "route", target = "trending")
        ),
        RemoteExploreItem(
            id = "CHARTS",
            label = "Charts",
            enabled = false,
            order = 1,
            iconName = "charts",
            action = RemoteAction(type = "route", target = "global_chart")
        ),
        RemoteExploreItem(
            id = "MUSIC",
            label = "Music",
            enabled = true,
            order = 2,
            iconName = "music",
            action = RemoteAction(type = "route", target = "music")
        ),
        RemoteExploreItem(
            id = "HYPE",
            label = "Hype",
            enabled = false,
            order = 3,
            iconName = "hype",
            action = RemoteAction(type = "trending", target = "NOW")
        ),
        RemoteExploreItem(
            id = "FILMS",
            label = "Films",
            enabled = false,
            order = 4,
            iconName = "films",
            action = RemoteAction(type = "trending", target = "MOVIES")
        ),
        RemoteExploreItem(
            id = "LIVE",
            label = "Live",
            enabled = false,
            order = 5,
            iconName = "live",
            action = RemoteAction(type = "search", target = "live stream")
        ),
        RemoteExploreItem(
            id = "GAMING",
            label = "Gaming",
            enabled = false,
            order = 6,
            iconName = "gaming",
            action = RemoteAction(type = "trending", target = "GAMES")
        ),
        RemoteExploreItem(
            id = "SPORTS",
            label = "Sports",
            enabled = false,
            order = 7,
            iconName = "sports",
            action = RemoteAction(type = "search", target = "sports highlights")
        ),
        RemoteExploreItem(
            id = "NEWS",
            label = "News",
            enabled = false,
            order = 8,
            iconName = "news",
            action = RemoteAction(type = "search", target = "world news")
        ),
        RemoteExploreItem(
            id = "PODCAST",
            label = "Podcast",
            enabled = false,
            order = 9,
            iconName = "podcast",
            action = RemoteAction(type = "search", target = "podcast")
        )
    )

    fun defaultHomeFilters(): List<RemoteHomeFilterItem> = listOf(
        RemoteHomeFilterItem(id = "ALL", enabled = true, order = 0),
        RemoteHomeFilterItem(id = "VIDEOS", enabled = true, order = 1),
        RemoteHomeFilterItem(id = "MIXES", enabled = true, order = 2),
        RemoteHomeFilterItem(id = "PLAYLISTS", enabled = true, order = 3),
        RemoteHomeFilterItem(id = "PODCASTS", enabled = true, order = 4),
        RemoteHomeFilterItem(id = "RELEASES", enabled = true, order = 5),
        RemoteHomeFilterItem(id = "POSTS", enabled = true, order = 6),
        RemoteHomeFilterItem(id = "LIVE", enabled = true, order = 7)
    )

    fun defaultPayload(): RemoteConfigPayload = RemoteConfigPayload()
}
