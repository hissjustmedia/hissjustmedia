package com.example.data.api

import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import android.util.Log
import android.util.LruCache
import com.example.BuildConfig
import com.example.data.extractor.ChannelInnertubeHelper
import com.example.data.extractor.CommentsInnertubeHelper
import com.example.data.extractor.MixInnertubeHelper
import com.example.data.extractor.NewPipeRepository
import com.example.data.extractor.PagedChannelVideosResult
import com.example.data.extractor.SearchInnertubeHelper
import com.example.data.extractor.ShortsInnertubeHelper
import com.example.data.extractor.TopicChannelRules
import com.example.data.model.DescriptionParser
import com.example.data.model.AzFormatters
import com.example.data.model.ChannelDetailsData
import com.example.data.model.ChannelItemModel
import com.example.data.model.ChannelProfileData
import com.example.data.model.ChannelTabDescriptor
import com.example.data.model.ChannelTabType
import com.example.data.model.CommunityPostModel
import com.example.data.model.FeedEntry
import com.example.data.model.HomeFilter
import com.example.data.model.PagedCommentsResult
import com.example.data.model.PagedFeedResult
import com.example.data.model.PagedPlaylistsResult
import com.example.data.model.PagedVideosResult
import com.example.data.model.PlaylistDetailsData
import com.example.data.model.PlaylistItemModel
import com.example.data.model.SearchFilter
import com.example.data.model.ShortsEligibilityRules
import com.example.data.model.TrendingBadgeInfo
import com.example.data.model.TrendingCategory
import com.example.data.model.TrendingRankHelper
import com.example.data.model.VideoItem
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.withContext
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.IOException
import java.security.MessageDigest
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicInteger

data class QuotaStatus(
    val usedUnitsToday: Int,
    val dailyLimitUnits: Int,
    val apiKeyConfigured: Boolean,
    val lastQuotaError: Boolean
)

class YouTubeApiException(
    val statusCode: Int,
    val reason: String,
    override val message: String
) : Exception(message)

class YouTubeDataApiRepository(
    context: Context,
    private val httpClient: OkHttpClient
) {

    private data class CachedEntry<T>(val value: T, val timestampMs: Long)

    private val appContext = context.applicationContext
    private val packageName = appContext.packageName
    private val signingSha1Hex: String by lazy { resolveSigningSha1Hex(appContext) }
    private val newPipeFallback by lazy { NewPipeRepository() }

    private val videoCache = LruCache<String, CachedEntry<VideoItem>>(160)
    private val channelCache = LruCache<String, CachedEntry<ChannelItemModel>>(100)
    private val trendingCache = LruCache<String, CachedEntry<PagedVideosResult>>(24)
    private val homeFeedCache = LruCache<String, CachedEntry<PagedFeedResult>>(24)
    private val playlistCache = LruCache<String, CachedEntry<PlaylistDetailsData>>(20)
    private val oacStatusCache = ConcurrentHashMap<String, CachedEntry<Boolean>>()
    private val oacHintCache = ConcurrentHashMap<String, CachedEntry<YouTubeDataApiParser.ChannelOacHint>>()

    private val liveTrendingLists = ConcurrentHashMap<String, CachedEntry<List<VideoItem>>>()
    private val _trendingSnapshotVersion = MutableStateFlow(0L)
    val trendingSnapshotVersion: StateFlow<Long> = _trendingSnapshotVersion.asStateFlow()

    private val usedUnitsToday = AtomicInteger(0)
    @Volatile
    private var currentUtcDay: String = utcDayKey()
    @Volatile
    private var remoteQuotaExceeded = false
    @Volatile
    private var remoteApiUnavailable = false

    fun isApiKeyConfigured(): Boolean {
        val key = BuildConfig.YOUTUBE_DATA_API_KEY.trim().removeSurrounding("\"").removeSurrounding("'")
        return key.isNotBlank() && key != PLACEHOLDER_KEY
    }

    fun isDataApiUsable(): Boolean =
        isApiKeyConfigured() && !remoteQuotaExceeded && !remoteApiUnavailable

    fun getQuotaStatus(): QuotaStatus {
        resetDayIfNeeded()
        return QuotaStatus(
            usedUnitsToday = usedUnitsToday.get(),
            dailyLimitUnits = DAILY_QUOTA_BUDGET,
            apiKeyConfigured = isApiKeyConfigured(),
            lastQuotaError = remoteQuotaExceeded || remoteApiUnavailable
        )
    }

    fun clearCaches() {
        remoteApiUnavailable = false
        remoteQuotaExceeded = false
        videoCache.evictAll()
        channelCache.evictAll()
        trendingCache.evictAll()
        liveTrendingLists.clear()
        homeFeedCache.evictAll()
        playlistCache.evictAll()
    }

    private fun liveTrendingKey(category: TrendingCategory, countryCode: String): String {
        return "${category.name}_${countryCode.uppercase(Locale.US)}"
    }

    private fun recordLiveTrendingSnapshot(
        category: TrendingCategory,
        countryCode: String,
        videos: List<VideoItem>
    ) {
        liveTrendingLists[liveTrendingKey(category, countryCode)] =
            CachedEntry(videos, System.currentTimeMillis())
        _trendingSnapshotVersion.update { it + 1L }
    }

    fun getCachedTrendingBadge(videoId: String, countryCode: String): TrendingBadgeInfo? {
        val cc = countryCode.uppercase(Locale.US)
        val map = TrendingRankHelper.BADGE_CATEGORIES.associateWith { category ->
            liveTrendingLists[liveTrendingKey(category, cc)]?.value.orEmpty()
        }
        return TrendingRankHelper.findBestTrendingBadge(videoId, map, cc)
    }

    suspend fun resolveVideoTrendingBadge(
        videoId: String,
        countryCode: String,
        forceRefresh: Boolean = false,
        languageCode: String = "az"
    ): TrendingBadgeInfo? = withContext(Dispatchers.IO) {
        val cleanId = com.example.data.model.AzFormatters.extractVideoId(videoId).trim()
        if (cleanId.isBlank()) return@withContext null
        val cc = countryCode.uppercase(Locale.US)
        val now = System.currentTimeMillis()

        val categoryVideos = coroutineScope {
            TrendingRankHelper.BADGE_CATEGORIES.map { category ->
                async {
                    val key = liveTrendingKey(category, cc)
                    val existing = liveTrendingLists[key]
                    val isFresh = existing != null && (now - existing.timestampMs) < TRENDING_BADGE_TTL_MS
                    val videos = if (!forceRefresh && isFresh) {
                        existing.value
                    } else {
                        val fetched = fetchTrending(
                            category = category,
                            countryCode = cc,
                            pageToken = null,
                            forceRefresh = forceRefresh || existing != null,
                            languageCode = languageCode
                        )
                        fetched.getOrNull()?.videos ?: existing?.value.orEmpty()
                    }
                    category to videos
                }
            }.awaitAll().toMap()
        }

        TrendingRankHelper.findBestTrendingBadge(cleanId, categoryVideos, cc)
    }

    suspend fun fetchTrending(
        category: TrendingCategory,
        countryCode: String,
        pageToken: String? = null,
        forceRefresh: Boolean = false,
        languageCode: String = "az"
    ): Result<PagedVideosResult> = withContext(Dispatchers.IO) {
        val cc = countryCode.uppercase(Locale.US).ifBlank { "AZ" }
        val cacheKey = "tr_${category.name}_${cc}_${languageCode}_${pageToken.orEmpty()}"
        if (!forceRefresh && pageToken?.startsWith("NP_PAGE::") != true) {
            trendingCache.get(cacheKey)?.let {
                if (System.currentTimeMillis() - it.timestampMs < TRENDING_TTL_MS && it.value.videos.isNotEmpty()) {
                    if (pageToken == null && it.value.isSupported) {
                        liveTrendingLists.putIfAbsent(
                            liveTrendingKey(category, cc),
                            CachedEntry(it.value.videos, it.timestampMs)
                        )
                    }
                    return@withContext Result.success(it.value)
                }
            }
        }

        suspend fun tryWorkingFallback(): PagedVideosResult? {
            if (pageToken == null) {
                val itTrending = SearchInnertubeHelper.fetchTrendingFallback(
                    category = category,
                    countryCode = cc,
                    languageCode = languageCode,
                    httpClient = httpClient,
                    forceRefresh = forceRefresh
                )
                val itRes = itTrending.getOrNull()
                if (itRes != null && itRes.isSupported && itRes.videos.isNotEmpty()) {
                    val oacVideos = enrichVideosWithOac(itRes.videos)
                    val updatedRes = itRes.copy(videos = oacVideos)
                    trendingCache.put(cacheKey, CachedEntry(updatedRes, System.currentTimeMillis()))
                    recordLiveTrendingSnapshot(category, cc, oacVideos)
                    return updatedRes
                }
            }
            val fallback = newPipeFallback.fetchTrendingKioskWithToken(
                category = category,
                countryCode = cc,
                languageCode = languageCode,
                pageToken = pageToken,
                forceRefresh = forceRefresh
            )
            val npRes = fallback.getOrNull()
            if (npRes != null && npRes.isSupported && npRes.videos.isNotEmpty()) {
                val oacVideos = enrichVideosWithOac(npRes.videos)
                val updatedRes = npRes.copy(videos = oacVideos)
                trendingCache.put(cacheKey, CachedEntry(updatedRes, System.currentTimeMillis()))
                if (pageToken == null) {
                    recordLiveTrendingSnapshot(category, cc, oacVideos)
                }
                return updatedRes
            }
            return null
        }

        if (!isDataApiUsable() || pageToken?.startsWith("NP_PAGE::") == true) {
            val resolved = tryWorkingFallback()
            if (resolved != null) {
                return@withContext Result.success(resolved)
            }
            if (pageToken == null) {
                return@withContext SearchInnertubeHelper.fetchTrendingFallback(
                    category = category,
                    countryCode = cc,
                    languageCode = languageCode,
                    httpClient = httpClient,
                    forceRefresh = forceRefresh
                )
            }
            return@withContext Result.success(PagedVideosResult(emptyList(), null, false, isSupported = true))
        }

        try {
            ensureApiReady(COST_LIST)
            val maxResults = category.targetCount.coerceIn(1, 50)
            val categoryIdsToTry = when (category) {
                TrendingCategory.NOW -> listOf<String?>(null)
                TrendingCategory.MUSIC -> listOf("10")
                TrendingCategory.GAMES -> listOf("20")
                TrendingCategory.MOVIES -> listOf("1", "30")
            }

            var lastError: YouTubeApiException? = null
            var videos: List<VideoItem> = emptyList()
            var nextToken: String? = null

            for (catId in categoryIdsToTry) {
                try {
                    val urlBuilder = "$BASE_URL/videos".toHttpUrl().newBuilder()
                        .addQueryParameter("part", "snippet,contentDetails,statistics")
                        .addQueryParameter("chart", "mostPopular")
                        .addQueryParameter("regionCode", cc)
                        .addQueryParameter("maxResults", maxResults.toString())
                        .addQueryParameter("fields", VIDEOS_LIST_FIELDS)
                    if (!catId.isNullOrBlank()) {
                        urlBuilder.addQueryParameter("videoCategoryId", catId)
                    }
                    if (!pageToken.isNullOrBlank()) {
                        urlBuilder.addQueryParameter("pageToken", pageToken)
                    }

                    val jsonText = executeGet(urlBuilder.build().toString(), COST_LIST)
                    val parsed = YouTubeDataApiParser.parseVideosResponse(jsonText, languageCode)
                    videos = parsed.first.take(category.targetCount)
                    nextToken = parsed.second
                    lastError = null
                    break
                } catch (e: YouTubeApiException) {
                    lastError = e
                    if (e.statusCode !in listOf(400, 404)) break
                }
            }

            if (lastError != null || videos.isEmpty()) {
                val resolvedFallback = tryWorkingFallback()
                if (resolvedFallback != null) {
                    return@withContext Result.success(resolvedFallback)
                }
                if (lastError != null) {
                    if (pageToken == null) {
                        recordLiveTrendingSnapshot(category, cc, emptyList())
                    }
                    return@withContext Result.success(
                        PagedVideosResult(
                            videos = emptyList(),
                            nextPage = null,
                            hasMore = false,
                            isSupported = false,
                            statusMessage = "\"${category.labelAz}\" kateqoriyası $cc regionu üçün hazırda əlçatan deyil."
                        )
                    )
                }
            }

            val baseEnriched = enrichVideosWithChannelAvatars(videos)
            val shortCandidateIds = baseEnriched
                .filter { !it.isLive && it.durationSeconds in 1L..ShortsEligibilityRules.MAX_SHORTS_DURATION_SECONDS }
                .map { it.id }
            val verifiedTrendingShorts = if (shortCandidateIds.isNotEmpty()) {
                ShortsInnertubeHelper.verifyShortVideoIds(httpClient, shortCandidateIds)
            } else emptySet()
            val shortTagged = baseEnriched.map { v ->
                if (v.id in verifiedTrendingShorts &&
                    ShortsEligibilityRules.isEligibleShort(
                        isYouTubeClassifiedShort = true,
                        isLive = v.isLive,
                        durationSeconds = v.durationSeconds,
                        explicitVideoAspectRatio = v.aspectRatio,
                        publishedTimestampMs = v.publishedTimestampMs
                    )
                ) {
                    v.copy(isShort = true, url = "https://www.youtube.com/shorts/${v.id}")
                } else v
            }
            val enriched = enrichVideosWithOac(shortTagged)
            enriched.forEach { videoCache.put(it.id, CachedEntry(it, System.currentTimeMillis())) }

            val result = PagedVideosResult(
                videos = enriched,
                nextPage = null,
                hasMore = !nextToken.isNullOrBlank() && enriched.size < category.targetCount,
                isSupported = enriched.isNotEmpty(),
                statusMessage = if (enriched.isEmpty()) "$cc ölkəsi üçün \"${category.labelAz}\" bölməsində video tapılmadı." else null,
                nextPageToken = nextToken
            )
            trendingCache.put(cacheKey, CachedEntry(result, System.currentTimeMillis()))
            if (pageToken == null && result.isSupported) {
                recordLiveTrendingSnapshot(category, cc, enriched)
            }
            Result.success(result)
        } catch (e: Exception) {
            val resolvedFallback = tryWorkingFallback()
            if (resolvedFallback != null) {
                return@withContext Result.success(resolvedFallback)
            }
            Result.failure(Exception(mapApiErrorAz(e), e))
        }
    }

    suspend fun fetchHomeFeed(
        filter: HomeFilter,
        countryCode: String,
        pageToken: String? = null,
        forceRefresh: Boolean = false,
        languageCode: String = "az"
    ): Result<PagedFeedResult> = withContext(Dispatchers.IO) {
        if (pageToken?.startsWith(SearchInnertubeHelper.TOKEN_PREFIX) == true) {
            return@withContext SearchInnertubeHelper.fetchHomeFallback(filter, countryCode, languageCode, pageToken)
        }
        if (!isDataApiUsable() || pageToken?.startsWith("NP_PAGE::") == true) {
            val npRes = newPipeFallback.fetchHomeFeedWithToken(filter, countryCode, languageCode, pageToken)
            val entries = npRes.getOrNull()?.entries.orEmpty()
            if (npRes.isSuccess && (entries.isNotEmpty() || filter == HomeFilter.MIXES || filter == HomeFilter.POSTS)) {
                return@withContext npRes
            }
            val itRes = SearchInnertubeHelper.fetchHomeFallback(filter, countryCode, languageCode, pageToken)
            if (itRes.isSuccess) return@withContext itRes
            return@withContext npRes
        }
        val cacheKey = "home_${filter.name}_${countryCode}_${languageCode}_${pageToken.orEmpty()}"
        if (!forceRefresh && pageToken == null) {
            homeFeedCache.get(cacheKey)?.let {
                if (System.currentTimeMillis() - it.timestampMs < FEED_TTL_MS && it.value.entries.isNotEmpty()) {
                    return@withContext Result.success(it.value)
                }
            }
        }

        try {
            val result = when (filter) {
                HomeFilter.ALL -> {
                    val primaryDiscoveryQuery = when (countryCode.uppercase(Locale.US)) {
                        "AZ" -> "azerbaycan vlog texnologiya elm musiqi"
                        "TR" -> "turkiye vlog teknoloji bilim muzik"
                        else -> "documentary tech music vlog podcast"
                    }
                    if (pageToken == null) {
                        val rawTrendingPool = runCatching {
                            fetchMostPopularVideos(countryCode, maxResults = 25).first
                        }.getOrDefault(emptyList())
                        val discoveryA = runCatching {
                            searchVideoItems(primaryDiscoveryQuery, countryCode, maxResults = 22)
                        }.getOrNull()
                        val discoveryBQuery = when (countryCode.uppercase(Locale.US)) {
                            "AZ" -> "azerbaycan maraqli faktlar oyun icmal"
                            "TR" -> "turkiye egitim oyun inceleme"
                            else -> "science history travel review video"
                        }
                        val discoveryB = runCatching {
                            searchVideoItems(discoveryBQuery, countryCode, maxResults = 16).first
                        }.getOrDefault(emptyList())
                        val live = runCatching { searchVideoItems("canlı yayım live", countryCode, eventType = "live", maxResults = 3).first }
                            .getOrDefault(emptyList())
                            .map { it.copy(isLive = true) }
                        val playlists = runCatching { searchPlaylistsOnly("azerbaijan music playlist", countryCode, maxResults = 3) }
                            .getOrDefault(emptyList())
                            .filter { !it.isMix }

                        val rawNonTrending = (discoveryA?.first.orEmpty() + discoveryB + live)
                            .distinctBy { it.id }
                        val nonTrendingVideos = ShortsInnertubeHelper.excludeGenuineShorts(rawNonTrending, httpClient)
                        val trendingPool = ShortsInnertubeHelper.excludeGenuineShorts(rawTrendingPool, httpClient)

                        val mixedVideos = com.example.data.model.HomeFeedMixer.mixVideoFeed(
                            nonTrending = nonTrendingVideos,
                            trending = trendingPool
                        )

                        val entries = buildList {
                            mixedVideos.forEach { add(FeedEntry.VideoEntry(it)) }
                            playlists.forEachIndexed { idx, pl ->
                                val insertAt = ((idx + 1) * 7).coerceAtMost(size)
                                add(insertAt, FeedEntry.PlaylistEntry(pl))
                            }
                        }.distinctBy { it.stableKey }

                        val nextTok = discoveryA?.second?.takeIf { it.isNotBlank() } ?: "home_page_token_1"
                        PagedFeedResult(
                            entries = entries,
                            nextPage = null,
                            hasMore = true,
                            nextPageToken = nextTok
                        )
                    } else {
                        val moreNonTrending = searchVideoItems(
                            query = primaryDiscoveryQuery,
                            countryCode = countryCode,
                            maxResults = 20,
                            pageToken = pageToken
                        )
                        val rawTrendingPool = runCatching {
                            fetchMostPopularVideos(countryCode, maxResults = 20).first
                        }.getOrDefault(emptyList())
                        val cleanNonTrending = ShortsInnertubeHelper.excludeGenuineShorts(moreNonTrending.first, httpClient)
                        val cleanTrending = ShortsInnertubeHelper.excludeGenuineShorts(rawTrendingPool, httpClient)
                        val mixedMore = com.example.data.model.HomeFeedMixer.mixVideoFeed(
                            nonTrending = cleanNonTrending,
                            trending = cleanTrending
                        )
                        val nextMoreTok = moreNonTrending.second?.takeIf { it.isNotBlank() } ?: "home_more_token_${System.currentTimeMillis()}"
                        PagedFeedResult(
                            entries = mixedMore.map { FeedEntry.VideoEntry(it) },
                            nextPage = null,
                            hasMore = true,
                            nextPageToken = nextMoreTok
                        )
                    }
                }

                HomeFilter.VIDEOS -> {
                    val query = when (countryCode.uppercase(Locale.US)) {
                        "AZ" -> "azerbaycan yeni video icmal bloq"
                        "TR" -> "turkiye yeni video inceleme vlog"
                        else -> "new video review documentary vlog"
                    }
                    val page = searchVideoItems(
                        query = query,
                        countryCode = countryCode,
                        maxResults = 24,
                        pageToken = pageToken
                    )
                    val trendingPool = runCatching {
                        fetchMostPopularVideos(countryCode, maxResults = 20).first
                    }.getOrDefault(emptyList())
                    val nonTrending = ShortsInnertubeHelper.excludeGenuineShorts(
                        page.first.filter { !it.isShort && !it.isLive },
                        httpClient
                    )
                    val cleanTrending = ShortsInnertubeHelper.excludeGenuineShorts(
                        trendingPool.filter { !it.isShort && !it.isLive },
                        httpClient
                    )
                    val mixed = com.example.data.model.HomeFeedMixer.mixVideoFeed(
                        nonTrending = nonTrending,
                        trending = cleanTrending
                    )
                    PagedFeedResult(
                        entries = mixed.map { FeedEntry.VideoEntry(it) },
                        nextPage = null,
                        hasMore = !page.second.isNullOrBlank(),
                        nextPageToken = page.second
                    )
                }

                HomeFilter.MIXES -> {
                    // Mixes are fetched via MixInnertubeHelper in HomeViewModel / NewPipeRepository
                    PagedFeedResult(
                        entries = emptyList(),
                        nextPage = null,
                        hasMore = false
                    )
                }

                HomeFilter.PLAYLISTS -> {
                    val res = search(
                        query = if (countryCode == "AZ") "azerbaycan mahni playlist" else "official music playlist",
                        filter = SearchFilter.PLAYLISTS,
                        countryCode = countryCode,
                        pageToken = pageToken
                    ).getOrThrow()
                    res.copy(entries = res.entries.filterNot { it is FeedEntry.PlaylistEntry && it.playlist.isMix })
                }

                HomeFilter.PODCASTS -> {
                    val (videos, nextTok) = searchVideoItems("podcast full episode", countryCode, maxResults = 16, pageToken = pageToken)
                    val cleanPodcasts = ShortsInnertubeHelper.excludeGenuineShorts(videos, httpClient)
                    PagedFeedResult(
                        entries = cleanPodcasts.map { FeedEntry.VideoEntry(it, "Podkast") },
                        nextPage = null,
                        hasMore = !nextTok.isNullOrBlank(),
                        nextPageToken = nextTok
                    )
                }

                HomeFilter.RELEASES -> {
                    val musicPopular = runCatching {
                        fetchMostPopularVideos(countryCode, categoryId = "10", maxResults = 20, pageToken = pageToken)
                    }.getOrNull()
                    if (musicPopular != null && musicPopular.first.isNotEmpty()) {
                        val cleanReleases = ShortsInnertubeHelper.excludeGenuineShorts(musicPopular.first, httpClient)
                        PagedFeedResult(
                            entries = cleanReleases.map { FeedEntry.VideoEntry(it, "Buraxılış") },
                            nextPage = null,
                            hasMore = !musicPopular.second.isNullOrBlank(),
                            nextPageToken = musicPopular.second
                        )
                    } else {
                        val (videos, nextTok) = searchVideoItems("new official release music", countryCode, categoryId = "10", maxResults = 16, pageToken = pageToken)
                        val cleanReleases = ShortsInnertubeHelper.excludeGenuineShorts(videos, httpClient)
                        PagedFeedResult(
                            entries = cleanReleases.map { FeedEntry.VideoEntry(it, "Buraxılış") },
                            nextPage = null,
                            hasMore = !nextTok.isNullOrBlank(),
                            nextPageToken = nextTok
                        )
                    }
                }

                HomeFilter.LIVE -> {
                    val (videos, nextTok) = searchVideoItems(
                        query = if (countryCode == "AZ") "azerbaycan xeber canli" else "live stream",
                        countryCode = countryCode,
                        eventType = "live",
                        maxResults = 16,
                        pageToken = pageToken
                    )
                    PagedFeedResult(
                        entries = videos.map { FeedEntry.VideoEntry(it.copy(isLive = true), "Canlı") },
                        nextPage = null,
                        hasMore = !nextTok.isNullOrBlank(),
                        nextPageToken = nextTok
                    )
                }

                HomeFilter.POSTS -> {
                    // Handled separately via CommunityPost coordinator so Data API limitation is explicit
                    PagedFeedResult(
                        entries = emptyList(),
                        nextPage = null,
                        hasMore = false,
                        infoNotice = COMMUNITY_POSTS_API_LIMITATION_AZ
                    )
                }
            }

            if (filter != HomeFilter.MIXES && filter != HomeFilter.POSTS && result.entries.isEmpty()) {
                val fallback = newPipeFallback.fetchHomeFeedWithToken(filter, countryCode, languageCode, pageToken)
                val npFeed = fallback.getOrNull()
                if (npFeed != null && npFeed.entries.isNotEmpty()) {
                    return@withContext Result.success(npFeed.copy(entries = enrichEntriesWithOac(npFeed.entries)))
                }
                val itRes = SearchInnertubeHelper.fetchHomeFallback(filter, countryCode, languageCode, pageToken)
                val itFeed = itRes.getOrNull()
                if (itFeed != null && itFeed.entries.isNotEmpty()) {
                    return@withContext Result.success(itFeed.copy(entries = enrichEntriesWithOac(itFeed.entries)))
                }
            }

            val oacEnrichedResult = if (result.entries.isNotEmpty()) {
                result.copy(entries = enrichEntriesWithOac(result.entries))
            } else {
                result
            }
            if (pageToken == null && filter != HomeFilter.POSTS && oacEnrichedResult.entries.isNotEmpty()) {
                homeFeedCache.put(cacheKey, CachedEntry(oacEnrichedResult, System.currentTimeMillis()))
            }
            Result.success(oacEnrichedResult)
        } catch (e: Exception) {
            val fallback = newPipeFallback.fetchHomeFeedWithToken(filter, countryCode, languageCode, pageToken)
            val npFeed = fallback.getOrNull()
            if (npFeed != null && npFeed.entries.isNotEmpty()) {
                return@withContext Result.success(npFeed.copy(entries = enrichEntriesWithOac(npFeed.entries)))
            }
            val itRes = SearchInnertubeHelper.fetchHomeFallback(filter, countryCode, languageCode, pageToken)
            val itFeed = itRes.getOrNull()
            if (itFeed != null && itFeed.entries.isNotEmpty()) {
                return@withContext Result.success(itFeed.copy(entries = enrichEntriesWithOac(itFeed.entries)))
            }
            Result.failure(Exception(mapApiErrorAz(e), e))
        }
    }

    suspend fun fetchShortsFeed(
        countryCode: String,
        pageToken: String? = null,
        languageCode: String = "az"
    ): Result<PagedVideosResult> = withContext(Dispatchers.IO) {
        if (!isDataApiUsable()) {
            return@withContext newPipeFallback.fetchGenuineShortsFeed(countryCode, languageCode, pageToken, this@YouTubeDataApiRepository)
        }
        try {
            val query = when (countryCode.uppercase(Locale.US)) {
                "AZ" -> "azerbaijan #shorts"
                "TR" -> "turkiye #shorts"
                else -> "#shorts"
            }
            val (videos, nextTok) = searchVideoItems(
                query = query,
                countryCode = countryCode,
                duration = "short",
                maxResults = 24,
                pageToken = pageToken
            )
            // Data API v3 has no direct Shorts field: strictly verify against youtube.com/shorts/{id}
            val verifiedIds = ShortsInnertubeHelper.verifyShortVideoIds(
                httpClient = httpClient,
                videoIds = videos.map { it.id }
            )
            val shorts = videos
                .filter { v ->
                    v.id in verifiedIds && ShortsEligibilityRules.isEligibleShort(
                        isYouTubeClassifiedShort = true,
                        isLive = v.isLive,
                        durationSeconds = v.durationSeconds,
                        publishedTimestampMs = v.publishedTimestampMs
                    )
                }
                .map { it.copy(isShort = true, url = "https://www.youtube.com/shorts/${it.id}") }
            val finalShorts = enrichVideosWithOac(ShortsEligibilityRules.diversifyByChannel(shorts))
            if (finalShorts.isEmpty()) {
                val fallback = newPipeFallback.fetchGenuineShortsFeed(countryCode, languageCode, pageToken, this@YouTubeDataApiRepository)
                val fb = fallback.getOrNull()
                if (fb != null && fb.videos.isNotEmpty()) {
                    return@withContext Result.success(fb.copy(videos = enrichVideosWithOac(fb.videos)))
                }
            }
            Result.success(
                PagedVideosResult(
                    videos = finalShorts,
                    nextPage = null,
                    hasMore = !nextTok.isNullOrBlank(),
                    isSupported = finalShorts.isNotEmpty(),
                    nextPageToken = nextTok
                )
            )
        } catch (e: Exception) {
            val fallback = newPipeFallback.fetchGenuineShortsFeed(countryCode, languageCode, pageToken, this@YouTubeDataApiRepository)
            val fb = fallback.getOrNull()
            if (fb != null && fb.videos.isNotEmpty()) {
                return@withContext Result.success(fb.copy(videos = enrichVideosWithOac(fb.videos)))
            }
            Result.failure(Exception(mapApiErrorAz(e), e))
        }
    }

    suspend fun search(
        query: String,
        filter: SearchFilter,
        countryCode: String,
        pageToken: String? = null,
        languageCode: String = "az"
    ): Result<PagedFeedResult> = withContext(Dispatchers.IO) {
        if (query.isBlank()) {
            return@withContext Result.success(PagedFeedResult(emptyList(), null, false))
        }
        val trimmedQuery = query.trim()

        // Preserve cursor continuity across InnerTube and NewPipe paginators
        if (pageToken?.startsWith(SearchInnertubeHelper.TOKEN_PREFIX) == true ||
            pageToken?.startsWith("it_shorts:") == true
        ) {
            val itRes = SearchInnertubeHelper.search(
                query = trimmedQuery,
                filter = filter,
                countryCode = countryCode,
                languageCode = languageCode,
                pageToken = pageToken,
                httpClient = httpClient
            )
            if (itRes.isSuccess) return@withContext itRes
        }
        if (pageToken?.startsWith("NP_PAGE::") == true) {
            return@withContext newPipeFallback.searchWithToken(
                query = trimmedQuery,
                filter = filter,
                pageToken = pageToken,
                countryCode = countryCode,
                languageCode = languageCode
            )
        }

        if (!isDataApiUsable()) {
            val itRes = SearchInnertubeHelper.search(
                query = trimmedQuery,
                filter = filter,
                countryCode = countryCode,
                languageCode = languageCode,
                pageToken = null,
                httpClient = httpClient
            )
            if (itRes.isSuccess && itRes.getOrNull()?.entries.orEmpty().isNotEmpty()) {
                return@withContext itRes
            }
            val npFallback = newPipeFallback.searchWithToken(
                query = trimmedQuery,
                filter = filter,
                pageToken = null,
                countryCode = countryCode,
                languageCode = languageCode
            )
            if (npFallback.isSuccess) {
                return@withContext npFallback
            }
            return@withContext if (itRes.isSuccess) {
                itRes
            } else {
                npFallback
            }
        }

        try {
            if (filter == SearchFilter.SHORTS) {
                return@withContext searchShortsWithApiAndShelf(
                    query = trimmedQuery,
                    countryCode = countryCode,
                    pageToken = pageToken,
                    languageCode = languageCode
                )
            }

            ensureApiReady(COST_SEARCH)
            val typeParam = when (filter) {
                SearchFilter.CHANNELS -> "channel"
                SearchFilter.PLAYLISTS -> "playlist"
                else -> "video"
            }
            val effectiveQuery = when (filter) {
                SearchFilter.PODCASTS -> "$trimmedQuery podcast"
                else -> trimmedQuery
            }

            // In ALL mode, also fetch genuine InnerTube channels, playlists & Shorts shelf in parallel
            // because Data API v3 `type=video` only returns videos.
            val innertubeComplement = if (filter == SearchFilter.ALL && pageToken == null) {
                coroutineScope {
                    async {
                        runCatching {
                            SearchInnertubeHelper.search(
                                query = trimmedQuery,
                                filter = SearchFilter.ALL,
                                countryCode = countryCode,
                                languageCode = languageCode,
                                pageToken = null,
                                httpClient = httpClient
                            ).getOrNull()
                        }.getOrNull()
                    }
                }
            } else null

            val urlBuilder = "$BASE_URL/search".toHttpUrl().newBuilder()
                .addQueryParameter("part", "snippet")
                .addQueryParameter("q", effectiveQuery)
                .addQueryParameter("type", typeParam)
                .addQueryParameter("maxResults", "20")
                .addQueryParameter("regionCode", countryCode.ifBlank { "AZ" }.uppercase(Locale.US))

            if (filter == SearchFilter.MUSIC) {
                urlBuilder.addQueryParameter("videoCategoryId", "10")
            }
            if (!pageToken.isNullOrBlank()) {
                urlBuilder.addQueryParameter("pageToken", pageToken)
            }

            val searchJson = executeGet(urlBuilder.build().toString(), COST_SEARCH)
            val parsed = YouTubeDataApiParser.parseSearchResponse(searchJson)

            val enrichedVideosMap = if (parsed.videoIds.isNotEmpty()) {
                runCatching { fetchVideoMetadataBatchInternal(parsed.videoIds) }.getOrDefault(emptyMap())
            } else emptyMap()

            val baseVideos = parsed.videos.map { parsedVideo ->
                enrichedVideosMap[parsedVideo.id] ?: parsedVideo
            }

            val shortCandidateIds = baseVideos
                .filter { !it.isLive && it.durationSeconds in 1L..ShortsEligibilityRules.MAX_SHORTS_DURATION_SECONDS }
                .map { it.id }
            val verifiedShortIds = if (shortCandidateIds.isNotEmpty()) {
                ShortsInnertubeHelper.verifyShortVideoIds(httpClient, shortCandidateIds)
            } else emptySet()

            val flaggedVideos = baseVideos.map { video ->
                val isVerifiedShort = video.id in verifiedShortIds &&
                    ShortsEligibilityRules.isEligibleShort(
                        isYouTubeClassifiedShort = true,
                        isLive = video.isLive,
                        durationSeconds = video.durationSeconds,
                        explicitVideoAspectRatio = video.aspectRatio,
                        publishedTimestampMs = video.publishedTimestampMs
                    )
                if (isVerifiedShort) {
                    video.copy(isShort = true, url = "https://www.youtube.com/shorts/${video.id}")
                } else {
                    video
                }
            }

            val complementEntries = innertubeComplement?.await()?.entries.orEmpty()

            val entries = when (filter) {
                SearchFilter.ALL -> {
                    val itChannels = complementEntries.filterIsInstance<FeedEntry.ChannelEntry>().take(2)
                    val itPlaylists = complementEntries.filterIsInstance<FeedEntry.PlaylistEntry>().take(2)
                    val itShelves = complementEntries.filterIsInstance<FeedEntry.ShortsShelfEntry>().take(1)

                    val inlineShorts = flaggedVideos.filter { it.isShort }
                    val regularVideos = flaggedVideos.filterNot { it.isShort }
                    val extraShelfShorts = if (pageToken == null && itShelves.isEmpty() && inlineShorts.size < 2) {
                        runCatching {
                            val shelfPage = ShortsInnertubeHelper.searchOfficialShortsShelf(
                                query = trimmedQuery,
                                countryCode = countryCode,
                                languageCode = languageCode
                            )
                            val extraCandidates = shelfPage.candidates
                                .filter { cand -> inlineShorts.none { it.id == cand.videoId } }
                                .take(4)
                            enrichShortCandidatesWithDataApi(extraCandidates, countryCode, languageCode)
                        }.getOrDefault(emptyList())
                    } else emptyList()

                    val combinedShelfShorts = (
                        itShelves.firstOrNull()?.shorts.orEmpty() +
                            inlineShorts +
                            extraShelfShorts
                        ).distinctBy { it.id }.take(4)

                    buildList<FeedEntry> {
                        itChannels.forEach { add(it) }
                        regularVideos.forEach { add(FeedEntry.VideoEntry(it)) }
                        parsed.playlists.forEach { add(FeedEntry.PlaylistEntry(it)) }
                        itPlaylists.forEach { add(it) }
                        parsed.channels.forEach { add(FeedEntry.ChannelEntry(it)) }
                        if (combinedShelfShorts.isNotEmpty()) {
                            val insertIdx = minOf(2, size)
                            add(
                                insertIdx,
                                FeedEntry.ShortsShelfEntry(
                                    shorts = combinedShelfShorts,
                                    shelfKey = "search_shorts_${pageToken ?: "p0"}"
                                )
                            )
                        }
                    }.distinctBy { it.stableKey }
                }
                SearchFilter.VIDEOS -> {
                    flaggedVideos
                        .filterNot { it.isShort }
                        .map { FeedEntry.VideoEntry(it) }
                }
                else -> {
                    buildList<FeedEntry> {
                        flaggedVideos.forEach { add(FeedEntry.VideoEntry(it)) }
                        parsed.playlists.forEach { add(FeedEntry.PlaylistEntry(it)) }
                        parsed.channels.forEach { add(FeedEntry.ChannelEntry(it)) }
                    }
                }
            }

            if (entries.isEmpty() && pageToken == null) {
                val itFallback = SearchInnertubeHelper.search(
                    query = trimmedQuery,
                    filter = filter,
                    countryCode = countryCode,
                    languageCode = languageCode,
                    pageToken = null,
                    httpClient = httpClient
                )
                val itFeed = itFallback.getOrNull()
                if (itFeed != null && itFeed.entries.isNotEmpty()) {
                    return@withContext Result.success(itFeed.copy(entries = enrichEntriesWithOac(itFeed.entries)))
                }
                val fallback = newPipeFallback.searchWithToken(trimmedQuery, filter, null, countryCode, languageCode)
                val npFeed = fallback.getOrNull()
                if (npFeed != null && npFeed.entries.isNotEmpty()) {
                    return@withContext Result.success(npFeed.copy(entries = enrichEntriesWithOac(npFeed.entries)))
                }
            }

            Result.success(
                PagedFeedResult(
                    entries = enrichEntriesWithOac(entries),
                    nextPage = null,
                    hasMore = !parsed.nextPageToken.isNullOrBlank(),
                    nextPageToken = parsed.nextPageToken
                )
            )
        } catch (e: Exception) {
            val itFallback = runCatching {
                SearchInnertubeHelper.search(
                    query = trimmedQuery,
                    filter = filter,
                    countryCode = countryCode,
                    languageCode = languageCode,
                    pageToken = null,
                    httpClient = httpClient
                )
            }.getOrNull()
            val itFeed = itFallback?.getOrNull()
            if (itFeed != null && itFeed.entries.isNotEmpty()) {
                return@withContext Result.success(itFeed.copy(entries = enrichEntriesWithOac(itFeed.entries)))
            }
            val fallback = runCatching {
                newPipeFallback.searchWithToken(trimmedQuery, filter, null, countryCode, languageCode)
            }.getOrNull()
            val npFeed = fallback?.getOrNull()
            if (npFeed != null) {
                return@withContext Result.success(npFeed.copy(entries = enrichEntriesWithOac(npFeed.entries)))
            }
            if (itFeed != null) {
                return@withContext Result.success(itFeed.copy(entries = enrichEntriesWithOac(itFeed.entries)))
            }
            Result.failure(Exception(mapApiErrorAz(e), e))
        }
    }

    private suspend fun searchShortsWithApiAndShelf(
        query: String,
        countryCode: String,
        pageToken: String?,
        languageCode: String
    ): Result<PagedFeedResult> = coroutineScope {
        if (pageToken?.startsWith("it_shorts:") == true ||
            pageToken?.startsWith(SearchInnertubeHelper.TOKEN_PREFIX) == true
        ) {
            return@coroutineScope SearchInnertubeHelper.search(
                query = query,
                filter = SearchFilter.SHORTS,
                countryCode = countryCode,
                languageCode = languageCode,
                pageToken = pageToken,
                httpClient = httpClient
            )
        }

        if (!isDataApiUsable()) {
            val itRes = SearchInnertubeHelper.search(
                query = query,
                filter = SearchFilter.SHORTS,
                countryCode = countryCode,
                languageCode = languageCode,
                pageToken = pageToken,
                httpClient = httpClient
            )
            if (itRes.isSuccess && itRes.getOrNull()?.entries.orEmpty().isNotEmpty()) {
                return@coroutineScope itRes
            }
            return@coroutineScope newPipeFallback.searchWithToken(
                query = query,
                filter = SearchFilter.SHORTS,
                pageToken = pageToken,
                countryCode = countryCode,
                languageCode = languageCode
            )
        }

        val shelfDeferred = if (pageToken == null) {
            async {
                runCatching {
                    ShortsInnertubeHelper.searchOfficialShortsShelf(
                        query = query,
                        countryCode = countryCode,
                        languageCode = languageCode
                    )
                }.getOrNull()
            }
        } else null

        var apiError: Exception? = null
        var apiVideoIds: List<String> = emptyList()
        var apiParsedVideos: Map<String, VideoItem> = emptyMap()
        var apiNextToken: String? = null

        try {
            ensureApiReady(COST_SEARCH)
            val urlBuilder = "$BASE_URL/search".toHttpUrl().newBuilder()
                .addQueryParameter("part", "snippet")
                .addQueryParameter("q", query)
                .addQueryParameter("type", "video")
                .addQueryParameter("videoDuration", "short")
                .addQueryParameter("maxResults", "20")
                .addQueryParameter("regionCode", countryCode.ifBlank { "AZ" }.uppercase(Locale.US))
            if (!pageToken.isNullOrBlank()) {
                urlBuilder.addQueryParameter("pageToken", pageToken)
            }
            val searchJson = executeGet(urlBuilder.build().toString(), COST_SEARCH)
            val parsed = YouTubeDataApiParser.parseSearchResponse(searchJson)
            apiVideoIds = parsed.videoIds
            apiParsedVideos = parsed.videos.associateBy { it.id }
            apiNextToken = parsed.nextPageToken
        } catch (e: Exception) {
            apiError = e
        }

        val shelfPage = shelfDeferred?.await()
        val verifiedApiIds = if (apiVideoIds.isNotEmpty()) {
            ShortsInnertubeHelper.verifyShortVideoIds(httpClient, apiVideoIds)
        } else emptySet()

        val shelfById = shelfPage?.candidates.orEmpty().associateBy { it.videoId }
        val orderedShortIds = (shelfPage?.candidates.orEmpty().map { it.videoId } +
            apiVideoIds.filter { it in verifiedApiIds }).distinct()

        if (orderedShortIds.isEmpty()) {
            val itFallback = runCatching {
                SearchInnertubeHelper.search(
                    query = query,
                    filter = SearchFilter.SHORTS,
                    countryCode = countryCode,
                    languageCode = languageCode,
                    pageToken = null,
                    httpClient = httpClient
                )
            }.getOrNull()
            if (itFallback != null && itFallback.isSuccess && itFallback.getOrNull()?.entries.orEmpty().isNotEmpty()) {
                return@coroutineScope itFallback
            }
            val fallback = runCatching {
                newPipeFallback.searchWithToken(query, SearchFilter.SHORTS, null, countryCode, languageCode)
            }.getOrNull()
            if (fallback != null && fallback.isSuccess && fallback.getOrNull()?.entries.orEmpty().isNotEmpty()) {
                return@coroutineScope fallback
            }
            return@coroutineScope Result.success(PagedFeedResult(emptyList(), null, false))
        }

        val enrichedById = if (isDataApiUsable()) {
            runCatching { fetchVideoMetadataBatchInternal(orderedShortIds) }.getOrDefault(emptyMap())
        } else emptyMap()

        val finalShorts = orderedShortIds.mapNotNull { id ->
            val apiItem = enrichedById[id] ?: apiParsedVideos[id]
            val shelfItem = shelfById[id]
            val resolved = when {
                apiItem != null -> {
                    val title = apiItem.title.ifBlank { shelfItem?.title.orEmpty().ifBlank { "YouTube Shorts" } }
                    val channel = apiItem.channelName.ifBlank { shelfItem?.channelName.orEmpty() }
                    apiItem.copy(
                        url = "https://www.youtube.com/shorts/$id",
                        title = title,
                        channelName = channel,
                        channelAvatarUrl = apiItem.channelAvatarUrl.ifBlank { shelfItem?.channelAvatarUrl.orEmpty() },
                        isShort = true,
                        aspectRatio = shelfItem?.aspectRatio ?: apiItem.aspectRatio
                    )
                }
                shelfItem != null -> {
                    enrichShortCandidatesWithDataApi(listOf(shelfItem), countryCode, languageCode).firstOrNull()
                }
                else -> null
            } ?: return@mapNotNull null

            if (ShortsEligibilityRules.isEligibleShort(
                    isYouTubeClassifiedShort = true,
                    isLive = resolved.isLive,
                    durationSeconds = resolved.durationSeconds,
                    explicitVideoAspectRatio = resolved.aspectRatio,
                    publishedTimestampMs = resolved.publishedTimestampMs
                )
            ) resolved else null
        }

        val nextTok = shelfPage?.nextContinuation?.let { "it_shorts:$it" } ?: apiNextToken
        Result.success(
            PagedFeedResult(
                entries = finalShorts.map { FeedEntry.VideoEntry(it) },
                nextPage = null,
                hasMore = !nextTok.isNullOrBlank() && finalShorts.isNotEmpty(),
                nextPageToken = nextTok
            )
        )
    }

    private suspend fun enrichShortCandidatesWithDataApi(
        candidates: List<com.example.data.extractor.RawShortCandidate>,
        countryCode: String,
        languageCode: String
    ): List<VideoItem> = coroutineScope {
        if (candidates.isEmpty()) return@coroutineScope emptyList()
        val ids = candidates.map { it.videoId }.distinct()
        val apiMap = if (isDataApiUsable()) {
            runCatching { fetchVideoMetadataBatchInternal(ids) }.getOrDefault(emptyMap())
        } else emptyMap()

        val missingIds = candidates.filter { cand ->
            apiMap[cand.videoId] == null && (cand.channelName.isBlank() || cand.title.isBlank())
        }.map { it.videoId }.distinct().take(12)

        val oembedById = if (missingIds.isNotEmpty()) {
            missingIds.map { vid ->
                async { vid to SearchInnertubeHelper.fetchOembedMeta(vid, httpClient) }
            }.awaitAll().toMap()
        } else emptyMap()

        val needReelIds = candidates.filter { cand ->
            val api = apiMap[cand.videoId]
            val oe = oembedById[cand.videoId]
            api == null && (cand.channelAvatarUrl.isBlank() || (cand.channelName.isBlank() && oe?.authorName.isNullOrBlank()))
        }.map { it.videoId }.distinct().take(8)

        val reelById = if (needReelIds.isNotEmpty()) {
            needReelIds.map { vid ->
                async {
                    vid to runCatching { ShortsInnertubeHelper.fetchReelItemMetadata(vid, countryCode, languageCode) }.getOrNull()
                }
            }.awaitAll().toMap()
        } else emptyMap()

        candidates.mapNotNull { cand ->
            val api = apiMap[cand.videoId]
            val oe = oembedById[cand.videoId]
            val reelMeta = reelById[cand.videoId]
            val item = if (api != null) {
                api.copy(
                    url = "https://www.youtube.com/shorts/${cand.videoId}",
                    title = api.title.ifBlank { cand.title.ifBlank { oe?.title.orEmpty() }.ifBlank { "YouTube Shorts" } },
                    channelName = api.channelName.ifBlank { cand.channelName.ifBlank { oe?.authorName.orEmpty() } },
                    channelUrl = api.channelUrl.ifBlank { oe?.authorUrl.orEmpty() },
                    channelAvatarUrl = api.channelAvatarUrl.ifBlank { cand.channelAvatarUrl },
                    isShort = true,
                    aspectRatio = cand.aspectRatio ?: api.aspectRatio
                )
            } else {
                with(ShortsInnertubeHelper) {
                    val merged = cand.copy(
                        title = DescriptionParser.unescapeHtml(
                            cand.title.ifBlank { reelMeta?.title.orEmpty() }.ifBlank { oe?.title.orEmpty() }
                        ),
                        channelName = DescriptionParser.unescapeHtml(
                            cand.channelName.ifBlank { reelMeta?.channelName.orEmpty() }.ifBlank { oe?.authorName.orEmpty() }
                        ),
                        channelId = cand.channelId.ifBlank { reelMeta?.channelId.orEmpty() },
                        channelAvatarUrl = cand.channelAvatarUrl.ifBlank { reelMeta?.channelAvatarUrl.orEmpty() },
                        uploadDateText = cand.uploadDateText.ifBlank { reelMeta?.uploadDateText.orEmpty() },
                        likeCount = if (cand.likeCount > 0) cand.likeCount else (reelMeta?.likeCount ?: -1L)
                    )
                    merged.toVideoItem().let { v ->
                        val authorUrl = oe?.authorUrl.orEmpty()
                        if (v.channelUrl.isBlank() && authorUrl.isNotBlank()) {
                            v.copy(channelUrl = authorUrl)
                        } else v
                    }
                }
            }
            if (ShortsEligibilityRules.isEligibleShort(
                    isYouTubeClassifiedShort = true,
                    isLive = item.isLive,
                    durationSeconds = item.durationSeconds,
                    explicitVideoAspectRatio = item.aspectRatio,
                    publishedTimestampMs = item.publishedTimestampMs
                )
            ) item else null
        }
    }

    suspend fun fetchPlaylistDetails(
        playlistUrlOrId: String,
        pageToken: String? = null
    ): Result<PlaylistDetailsData> = withContext(Dispatchers.IO) {
        val playlistId = YouTubeDataApiParser.extractPlaylistId(playlistUrlOrId)
        if (MixInnertubeHelper.isRealMixPlaylistId(playlistId)) {
            return@withContext Result.failure(IllegalArgumentException("YouTube Mix playlist uses InnerTube."))
        }
        val cacheKey = "pl_${playlistId}_${pageToken.orEmpty()}"
        playlistCache.get(cacheKey)?.let {
            if (System.currentTimeMillis() - it.timestampMs < DETAIL_TTL_MS) {
                return@withContext Result.success(it.value)
            }
        }

        if (!isDataApiUsable()) {
            val fallback = newPipeFallback.fetchPlaylistDetails("https://www.youtube.com/playlist?list=$playlistId")
            val pl = fallback.getOrNull()
            return@withContext if (pl != null) {
                Result.success(enrichPlaylistWithOac(enrichPlaylistDetailsWithInnertube(pl, playlistId)))
            } else {
                fallback
            }
        }

        try {
            ensureApiReady(COST_LIST * 2)
            val innertubeHeader = runCatching {
                com.example.data.extractor.PlaylistInnertubeHelper.fetchHeaderMetadata(playlistId, httpClient)
            }.getOrNull()

            val metaUrl = "$BASE_URL/playlists".toHttpUrl().newBuilder()
                .addQueryParameter("part", "snippet,contentDetails")
                .addQueryParameter("id", playlistId)
                .addQueryParameter("fields", PLAYLIST_META_FIELDS)
                .build()
                .toString()

            val metaJson = executeGet(metaUrl, COST_LIST)
            val meta = YouTubeDataApiParser.parsePlaylistMetadata(metaJson)

            val itemsBuilder = "$BASE_URL/playlistItems".toHttpUrl().newBuilder()
                .addQueryParameter("part", "snippet,contentDetails")
                .addQueryParameter("playlistId", playlistId)
                .addQueryParameter("maxResults", "25")
                .addQueryParameter("fields", PLAYLIST_ITEMS_FIELDS)
            if (!pageToken.isNullOrBlank()) {
                itemsBuilder.addQueryParameter("pageToken", pageToken)
            }
            val itemsJson = executeGet(itemsBuilder.build().toString(), COST_LIST)
            val page = YouTubeDataApiParser.parsePlaylistItemsPage(itemsJson)

            val videosById = if (page.videoIds.isNotEmpty()) {
                fetchVideoMetadataBatchInternal(page.videoIds)
            } else emptyMap()

            val orderedVideos = page.videoIds.mapNotNull { videosById[it] }
            val resolvedUploaderUrl = meta?.uploaderUrl.orEmpty()
                .ifBlank { innertubeHeader?.uploaderUrl.orEmpty() }
                .ifBlank { orderedVideos.firstOrNull()?.channelUrl.orEmpty() }
            val resolvedUploaderAvatar = resolvePlaylistOwnerAvatar(
                uploaderUrl = resolvedUploaderUrl,
                innertubeAvatar = innertubeHeader?.uploaderAvatarUrl.orEmpty(),
                orderedVideos = orderedVideos
            )
            val isAlbum = (innertubeHeader?.isAlbum == true) ||
                com.example.data.extractor.PlaylistInnertubeHelper.isAlbumPlaylistId(playlistId)
            val innertubeCover = innertubeHeader?.coverThumbnailUrl.orEmpty()
            val apiCover = meta?.thumbnailUrl.orEmpty()
            val resolvedCover = when {
                isAlbum && innertubeCover.isNotBlank() -> innertubeCover
                apiCover.isNotBlank() -> apiCover
                innertubeCover.isNotBlank() -> innertubeCover
                else -> orderedVideos.firstOrNull()?.thumbnailUrl.orEmpty()
            }

            val rawResult = PlaylistDetailsData(
                url = "https://www.youtube.com/playlist?list=$playlistId",
                title = meta?.title.orEmpty()
                    .ifBlank { innertubeHeader?.title.orEmpty() }
                    .ifBlank { if (isAlbum) "Albom" else "Pleylist" },
                uploaderName = meta?.uploaderName.orEmpty()
                    .ifBlank { innertubeHeader?.uploaderName.orEmpty() }
                    .ifBlank { orderedVideos.firstOrNull()?.channelName.orEmpty() },
                thumbnailUrl = resolvedCover,
                streamCount = meta?.streamCount?.takeIf { it >= 0 }
                    ?: innertubeHeader?.videoCount?.takeIf { it >= 0 }
                    ?: page.totalResults,
                videos = orderedVideos,
                nextPage = null,
                nextPageToken = page.nextPageToken,
                uploaderUrl = resolvedUploaderUrl,
                uploaderAvatarUrl = resolvedUploaderAvatar,
                viewCountText = innertubeHeader?.viewCountText.orEmpty(),
                isAlbum = isAlbum
            )
            val result = enrichPlaylistWithOac(rawResult)
            playlistCache.put(cacheKey, CachedEntry(result, System.currentTimeMillis()))
            Result.success(result)
        } catch (e: Exception) {
            val fallback = newPipeFallback.fetchPlaylistDetails("https://www.youtube.com/playlist?list=$playlistId")
            val pl = fallback.getOrNull()
            if (pl != null) {
                return@withContext Result.success(enrichPlaylistWithOac(enrichPlaylistDetailsWithInnertube(pl, playlistId)))
            }
            Result.failure(Exception(mapApiErrorAz(e), e))
        }
    }

    private fun enrichPlaylistDetailsWithInnertube(
        base: PlaylistDetailsData,
        playlistId: String
    ): PlaylistDetailsData {
        val header = runCatching {
            com.example.data.extractor.PlaylistInnertubeHelper.fetchHeaderMetadata(playlistId, httpClient)
        }.getOrNull()
        val isAlbum = base.isAlbum ||
            (header?.isAlbum == true) ||
            com.example.data.extractor.PlaylistInnertubeHelper.isAlbumPlaylistId(playlistId)
        val uploaderUrl = base.uploaderUrl.ifBlank { header?.uploaderUrl.orEmpty() }
            .ifBlank { base.videos.firstOrNull()?.channelUrl.orEmpty() }
        val avatar = base.uploaderAvatarUrl
            .ifBlank { header?.uploaderAvatarUrl.orEmpty() }
            .ifBlank { base.videos.firstOrNull()?.channelAvatarUrl.orEmpty() }
        val headerCover = header?.coverThumbnailUrl.orEmpty()
        val cover = when {
            isAlbum && headerCover.isNotBlank() -> headerCover
            base.thumbnailUrl.isNotBlank() -> base.thumbnailUrl
            headerCover.isNotBlank() -> headerCover
            else -> base.videos.firstOrNull()?.thumbnailUrl.orEmpty()
        }
        return base.copy(
            title = base.title.ifBlank { header?.title.orEmpty() },
            uploaderName = base.uploaderName.ifBlank { header?.uploaderName.orEmpty() },
            thumbnailUrl = cover,
            streamCount = base.streamCount.takeIf { it >= 0 } ?: header?.videoCount ?: base.videos.size.toLong(),
            uploaderUrl = uploaderUrl,
            uploaderAvatarUrl = avatar,
            viewCountText = base.viewCountText.ifBlank { header?.viewCountText.orEmpty() },
            isAlbum = isAlbum
        )
    }

    private fun resolvePlaylistOwnerAvatar(
        uploaderUrl: String,
        innertubeAvatar: String,
        orderedVideos: List<VideoItem>
    ): String {
        if (innertubeAvatar.isNotBlank()) return innertubeAvatar
        val cid = YouTubeDataApiParser.extractChannelId(uploaderUrl)
        if (cid.startsWith("UC")) {
            channelCache.get(cid)?.value?.avatarUrl?.takeIf { it.isNotBlank() }?.let { return it }
            if (hasQuotaFor(COST_LIST)) {
                runCatching {
                    val url = "$BASE_URL/channels".toHttpUrl().newBuilder()
                        .addQueryParameter("part", "snippet,statistics")
                        .addQueryParameter("id", cid)
                        .addQueryParameter("fields", "items(id,snippet(title,description,thumbnails),statistics(subscriberCount,hiddenSubscriberCount,videoCount))")
                        .build()
                        .toString()
                    val jsonText = executeGet(url, COST_LIST)
                    YouTubeDataApiParser.parseChannelMap(jsonText).forEach { (id, ch) ->
                        channelCache.put(id, CachedEntry(ch, System.currentTimeMillis()))
                    }
                }
                channelCache.get(cid)?.value?.avatarUrl?.takeIf { it.isNotBlank() }?.let { return it }
            }
        }
        return orderedVideos.firstOrNull { it.channelAvatarUrl.isNotBlank() }?.channelAvatarUrl.orEmpty()
    }

    suspend fun fetchPlaylistAllItemsOrdered(
        playlistId: String,
        maxItems: Int = 100
    ): Result<List<VideoItem>> = withContext(Dispatchers.IO) {
        if (!isDataApiUsable()) {
            return@withContext newPipeFallback.fetchPlaylistDetails("https://www.youtube.com/playlist?list=$playlistId")
                .map { it.videos.take(maxItems) }
        }
        try {
            val collectedIds = mutableListOf<String>()
            var nextPageToken: String? = null
            var pages = 0
            while (collectedIds.size < maxItems && pages < 4) {
                pages++
                ensureApiReady(COST_LIST)
                val builder = "$BASE_URL/playlistItems".toHttpUrl().newBuilder()
                    .addQueryParameter("part", "snippet,contentDetails")
                    .addQueryParameter("playlistId", playlistId)
                    .addQueryParameter("maxResults", "50")
                    .addQueryParameter("fields", PLAYLIST_ITEMS_FIELDS)
                if (!nextPageToken.isNullOrBlank()) {
                    builder.addQueryParameter("pageToken", nextPageToken)
                }
                val jsonText = executeGet(builder.build().toString(), COST_LIST)
                val parsed = YouTubeDataApiParser.parsePlaylistItemsPage(jsonText)
                parsed.videoIds.forEach { vid ->
                    if (collectedIds.size < maxItems && vid !in collectedIds) {
                        collectedIds.add(vid)
                    }
                }
                nextPageToken = parsed.nextPageToken
                if (nextPageToken.isNullOrBlank()) break
            }
            if (collectedIds.isEmpty()) {
                return@withContext Result.success(emptyList())
            }
            val metaMap = fetchVideoMetadataBatchInternal(collectedIds)
            val ordered = enrichVideosWithOac(collectedIds.mapNotNull { vid -> metaMap[vid] })
            Result.success(ordered)
        } catch (e: Exception) {
            val fallback = newPipeFallback.fetchPlaylistDetails("https://www.youtube.com/playlist?list=$playlistId")
            if (fallback.isSuccess) {
                return@withContext fallback.map { it.videos.take(maxItems) }
            }
            Result.failure(Exception(mapApiErrorAz(e), e))
        }
    }

    suspend fun fetchChannelDetails(channelUrlOrId: String): Result<ChannelDetailsData> = withContext(Dispatchers.IO) {
        val channelId = YouTubeDataApiParser.extractChannelId(channelUrlOrId)
        val fallbackChannelUrl = if (channelUrlOrId.startsWith("http", ignoreCase = true)) {
            channelUrlOrId
        } else {
            "https://www.youtube.com/channel/$channelId"
        }
        if (!isDataApiUsable()) {
            return@withContext newPipeFallback.fetchChannelDetails(fallbackChannelUrl)
        }
        try {
            ensureApiReady(COST_LIST)
            val url = "$BASE_URL/channels".toHttpUrl().newBuilder()
                .addQueryParameter("part", "snippet,statistics,contentDetails,brandingSettings,topicDetails")
                .addQueryParameter("id", channelId)
                .build()
                .toString()

            val jsonText = executeGet(url, COST_LIST)
            val (baseDetails, uploadsPlaylistId) = YouTubeDataApiParser.parseChannelFullDetails(jsonText)
                ?: return@withContext newPipeFallback.fetchChannelDetails(fallbackChannelUrl)
            val now = System.currentTimeMillis()
            YouTubeDataApiParser.parseChannelOacHints(jsonText).forEach { (cid, hint) ->
                oacHintCache[cid] = CachedEntry(hint, now)
                if (hint.isAutoGeneratedTopic || !hint.hasMusicTopic) {
                    oacStatusCache[cid] = CachedEntry(false, now)
                }
            }
            val oacMap = resolveOfficialArtistChannels(listOf(channelId))
            val isChannelOac = !TopicChannelRules.isTopicChannel(baseDetails.name) && (oacMap[channelId] == true)

            val uploadsVideos = if (!uploadsPlaylistId.isNullOrBlank()) {
                runCatching {
                    val plItemsUrl = "$BASE_URL/playlistItems".toHttpUrl().newBuilder()
                        .addQueryParameter("part", "contentDetails")
                        .addQueryParameter("playlistId", uploadsPlaylistId)
                        .addQueryParameter("maxResults", "20")
                        .build()
                        .toString()
                    val itemsJson = executeGet(plItemsUrl, COST_LIST)
                    val ids = YouTubeDataApiParser.parsePlaylistItemsPage(itemsJson).videoIds
                    val map = fetchVideoMetadataBatchInternal(ids)
                    ids.mapNotNull { map[it]?.copy(isOfficialArtistChannel = isChannelOac) }
                }.getOrDefault(emptyList())
            } else emptyList()

            val shorts = uploadsVideos.filter { it.isShort }
            val regular = uploadsVideos.filter { !it.isShort }

            Result.success(
                baseDetails.copy(
                    videos = regular.ifEmpty { uploadsVideos },
                    shorts = shorts,
                    isOfficialArtistChannel = isChannelOac,
                    isVerified = baseDetails.isVerified || isChannelOac
                )
            )
        } catch (e: Exception) {
            val fallback = newPipeFallback.fetchChannelDetails(fallbackChannelUrl)
            if (fallback.isSuccess) return@withContext fallback
            Result.failure(Exception(mapApiErrorAz(e), e))
        }
    }

    suspend fun fetchFullChannelProfile(
        channelUrlOrId: String,
        countryCode: String = "AZ",
        languageCode: String = "az"
    ): Result<ChannelProfileData> = withContext(Dispatchers.IO) {
        try {
            val innertubeProfile = ChannelInnertubeHelper.fetchChannelProfile(
                channelUrlOrId = channelUrlOrId,
                countryCode = countryCode,
                languageCode = languageCode
            )
            val resolvedChannelId = innertubeProfile?.channelId
                ?: YouTubeDataApiParser.extractChannelId(channelUrlOrId).takeIf { it.startsWith("UC") }
                ?: ChannelInnertubeHelper.resolveChannelId(channelUrlOrId, countryCode, languageCode)

            var apiDetails: ChannelDetailsData? = null
            var uploadsPlaylistId: String? = null
            var apiOacHint: YouTubeDataApiParser.ChannelOacHint? = null
            if (!resolvedChannelId.isNullOrBlank() && isDataApiUsable()) {
                runCatching {
                    ensureApiReady(COST_LIST)
                    val url = "$BASE_URL/channels".toHttpUrl().newBuilder()
                        .addQueryParameter("part", "snippet,statistics,contentDetails,brandingSettings,topicDetails")
                        .addQueryParameter("id", resolvedChannelId)
                        .build()
                        .toString()
                    val jsonText = executeGet(url, COST_LIST)
                    val parsed = YouTubeDataApiParser.parseChannelFullDetails(jsonText)
                    apiDetails = parsed?.first
                    uploadsPlaylistId = parsed?.second
                    val hints = YouTubeDataApiParser.parseChannelOacHints(jsonText)
                    val now = System.currentTimeMillis()
                    hints.forEach { (cid, hint) -> oacHintCache[cid] = CachedEntry(hint, now) }
                    apiOacHint = hints[resolvedChannelId]
                }
            }

            if (innertubeProfile != null) {
                val mergedName = innertubeProfile.name.ifBlank { apiDetails?.name.orEmpty() }
                val isTopicChannel = TopicChannelRules.isTopicChannel(mergedName) ||
                    (apiOacHint?.isAutoGeneratedTopic == true)
                val dataApiAllowsOac = apiOacHint == null || (!apiOacHint.isAutoGeneratedTopic && apiOacHint.hasMusicTopic)
                val verifiedOac = !isTopicChannel && dataApiAllowsOac && innertubeProfile.isOfficialArtistChannel
                if (!resolvedChannelId.isNullOrBlank()) {
                    oacStatusCache[resolvedChannelId] = CachedEntry(verifiedOac, System.currentTimeMillis())
                }

                val mergedAvatar = innertubeProfile.avatarUrl.ifBlank { apiDetails?.avatarUrl.orEmpty() }
                val mergedBanner = innertubeProfile.bannerUrl.ifBlank { apiDetails?.bannerUrl.orEmpty() }
                val mergedSubs = if (innertubeProfile.subscriberCount >= 0L) innertubeProfile.subscriberCount else (apiDetails?.subscriberCount ?: -1L)
                val mergedVideos = if (innertubeProfile.videoCount >= 0L) innertubeProfile.videoCount else (apiDetails?.videoCount ?: -1L)
                val mergedHandle = innertubeProfile.handle.ifBlank { apiDetails?.handle.orEmpty() }
                val mergedCountry = innertubeProfile.country.ifBlank { apiDetails?.country.orEmpty() }
                val mergedJoined = innertubeProfile.joinedDateText.ifBlank { apiDetails?.joinedDateText.orEmpty() }
                val mergedViews = if (innertubeProfile.totalViewCount >= 0L) innertubeProfile.totalViewCount else (apiDetails?.totalViewCount ?: -1L)
                val mergedViewsText = innertubeProfile.totalViewCountText.ifBlank { apiDetails?.totalViewCountText.orEmpty() }
                val mergedDesc = innertubeProfile.description.ifBlank { apiDetails?.description.orEmpty() }

                return@withContext Result.success(
                    innertubeProfile.copy(
                        name = mergedName,
                        handle = mergedHandle,
                        avatarUrl = mergedAvatar,
                        highResAvatarUrl = ChannelInnertubeHelper.upgradeToHighResAvatar(mergedAvatar),
                        bannerUrl = mergedBanner,
                        highResBannerUrl = ChannelInnertubeHelper.upgradeToOriginalUncroppedBanner(mergedBanner),
                        subscriberCount = mergedSubs,
                        subscriberCountText = innertubeProfile.subscriberCountText.ifBlank {
                            if (mergedSubs >= 0L) AzFormatters.formatSubscribers(mergedSubs) else ""
                        },
                        videoCount = mergedVideos,
                        description = mergedDesc,
                        isOfficialArtistChannel = verifiedOac,
                        isVerified = verifiedOac || innertubeProfile.isVerified,
                        country = mergedCountry,
                        joinedDateText = mergedJoined,
                        totalViewCount = mergedViews,
                        totalViewCountText = mergedViewsText,
                        uploadsPlaylistId = uploadsPlaylistId ?: if (innertubeProfile.channelId.startsWith("UC")) {
                            "UU" + innertubeProfile.channelId.removePrefix("UC")
                        } else null
                    )
                )
            }

            // Fallback to Data API + NewPipe if Innertube browse failed
            val fallbackUrl = if (channelUrlOrId.startsWith("http", true)) channelUrlOrId
            else "https://www.youtube.com/channel/${resolvedChannelId ?: channelUrlOrId}"
            val npDetails = newPipeFallback.fetchChannelDetails(fallbackUrl).getOrNull()
            val details = apiDetails ?: npDetails
                ?: return@withContext Result.failure(Exception("Kanal məlumatı yüklənə bilmədi."))

            val cid = YouTubeDataApiParser.extractChannelId(details.url).ifBlank { resolvedChannelId.orEmpty() }
            val resolvedUploadsId = uploadsPlaylistId ?: if (cid.startsWith("UC")) "UU" + cid.removePrefix("UC") else null
            val fallbackTabs = buildList {
                add(ChannelTabDescriptor(ChannelTabType.HOME, ChannelTabType.HOME.labelAz, cid, "EghmZWF0dXJlZPIKBQoDsgEA"))
                if (details.videos.isNotEmpty() || !resolvedUploadsId.isNullOrBlank()) {
                    add(ChannelTabDescriptor(ChannelTabType.VIDEOS, ChannelTabType.VIDEOS.labelAz, cid, "EgZ2aWRlb3PyBgQKAjoA"))
                    add(ChannelTabDescriptor(ChannelTabType.SHORTS, ChannelTabType.SHORTS.labelAz, cid, "EgZzaG9ydHPyBgUKA5oBAA%3D%3D"))
                }
            }
            Result.success(
                ChannelProfileData(
                    channelId = cid,
                    canonicalUrl = if (details.handle.isNotBlank()) "https://www.youtube.com/${details.handle}" else details.url,
                    handle = details.handle,
                    name = details.name,
                    avatarUrl = details.avatarUrl,
                    highResAvatarUrl = ChannelInnertubeHelper.upgradeToHighResAvatar(details.avatarUrl),
                    bannerUrl = details.bannerUrl,
                    highResBannerUrl = ChannelInnertubeHelper.upgradeToOriginalUncroppedBanner(details.bannerUrl),
                    subscriberCount = details.subscriberCount,
                    subscriberCountText = if (details.subscriberCount >= 0L) AzFormatters.formatSubscribers(details.subscriberCount) else "",
                    videoCount = details.videoCount,
                    followingCount = 0L,
                    description = details.description,
                    isVerified = details.isVerified,
                    isOfficialArtistChannel = details.isOfficialArtistChannel,
                    links = emptyList(),
                    messageUrl = null,
                    country = details.country,
                    joinedDateText = details.joinedDateText,
                    totalViewCount = details.totalViewCount,
                    totalViewCountText = details.totalViewCountText,
                    availableTabs = fallbackTabs,
                    homeShelves = emptyList(),
                    trailerVideo = null,
                    initialFollowingChannels = emptyList(),
                    uploadsPlaylistId = resolvedUploadsId
                )
            )
        } catch (e: Exception) {
            Result.failure(Exception(mapApiErrorAz(e), e))
        }
    }

    suspend fun verifyShortVideoIds(videoIds: List<String>): Set<String> = withContext(Dispatchers.IO) {
        if (videoIds.isEmpty()) return@withContext emptySet()
        ShortsInnertubeHelper.verifyShortVideoIds(httpClient, videoIds.distinct())
    }

    suspend fun fetchNewPipeChannelTabPage(
        channelUrl: String,
        tabType: ChannelTabType,
        nextPage: org.schabi.newpipe.extractor.Page? = null
    ): PagedVideosResult = newPipeFallback.fetchChannelTabVideosPage(channelUrl, tabType, nextPage)

    suspend fun fetchChannelUploadsPage(
        uploadsPlaylistId: String,
        pageToken: String? = null
    ): PagedVideosResult = withContext(Dispatchers.IO) {
        if (uploadsPlaylistId.isBlank() || !isDataApiUsable()) {
            return@withContext PagedVideosResult(emptyList(), null, false)
        }
        runCatching {
            ensureApiReady(COST_LIST)
            val builder = "$BASE_URL/playlistItems".toHttpUrl().newBuilder()
                .addQueryParameter("part", "contentDetails")
                .addQueryParameter("playlistId", uploadsPlaylistId)
                .addQueryParameter("maxResults", "35")
            if (!pageToken.isNullOrBlank()) {
                builder.addQueryParameter("pageToken", pageToken)
            }
            val itemsJson = executeGet(builder.build().toString(), COST_LIST)
            val page = YouTubeDataApiParser.parsePlaylistItemsPage(itemsJson)
            val map = fetchVideoMetadataBatchInternal(page.videoIds)
            val rawOrdered = page.videoIds.mapNotNull { map[it] }
            val shortCandidates = rawOrdered
                .filter { !it.isLive && it.durationSeconds in 0L..ShortsEligibilityRules.MAX_SHORTS_DURATION_SECONDS }
                .map { it.id }
            val verifiedShortIds = if (shortCandidates.isNotEmpty()) {
                ShortsInnertubeHelper.verifyShortVideoIds(httpClient, shortCandidates)
            } else emptySet()

            val ordered = rawOrdered.map { v ->
                val isGenuineShort = v.id in verifiedShortIds &&
                    ShortsEligibilityRules.isEligibleShort(
                        isYouTubeClassifiedShort = true,
                        isLive = v.isLive,
                        durationSeconds = v.durationSeconds,
                        explicitVideoAspectRatio = v.aspectRatio,
                        publishedTimestampMs = v.publishedTimestampMs
                    )
                if (isGenuineShort) {
                    v.copy(
                        isShort = true,
                        url = "https://www.youtube.com/shorts/${v.id}"
                    )
                } else v
            }
            PagedVideosResult(
                videos = ordered,
                nextPage = null,
                hasMore = !page.nextPageToken.isNullOrBlank(),
                nextPageToken = page.nextPageToken
            )
        }.getOrDefault(PagedVideosResult(emptyList(), null, false))
    }

    /**
     * Checks public playlists on the channel for any unlisted videos (Data API v3 `videos?part=status`
     * returns `privacyStatus == "unlisted"` if a video in a public playlist is unlisted).
     * Returns Pair(regularUnlisted, shortsUnlisted).
     */
    suspend fun fetchAllChannelUnlistedPartitioned(
        channelId: String
    ): Pair<List<VideoItem>, List<VideoItem>> = withContext(Dispatchers.IO) {
        if (channelId.isBlank() || !isDataApiUsable()) return@withContext (emptyList<VideoItem>() to emptyList())
        runCatching {
            ensureApiReady(COST_LIST)
            val plUrl = "$BASE_URL/playlists".toHttpUrl().newBuilder()
                .addQueryParameter("part", "id")
                .addQueryParameter("channelId", channelId)
                .addQueryParameter("maxResults", "10")
                .build()
                .toString()
            val plJson = executeGet(plUrl, COST_LIST)
            val jsonParser = Json { ignoreUnknownKeys = true }
            val plIds = jsonParser.parseToJsonElement(plJson).jsonObject["items"]?.jsonArray.orEmpty()
                .mapNotNull { it.jsonObject["id"]?.jsonPrimitive?.contentOrNull }
                .take(5)
            val candidateVideoIds = mutableListOf<String>()
            plIds.forEach { pid ->
                val itemsUrl = "$BASE_URL/playlistItems".toHttpUrl().newBuilder()
                    .addQueryParameter("part", "contentDetails")
                    .addQueryParameter("playlistId", pid)
                    .addQueryParameter("maxResults", "25")
                    .build()
                    .toString()
                val itemsJson = executeGet(itemsUrl, COST_LIST)
                candidateVideoIds.addAll(YouTubeDataApiParser.parsePlaylistItemsPage(itemsJson).videoIds)
            }
            val uniqueIds = candidateVideoIds.distinct().take(50)
            if (uniqueIds.isEmpty()) return@withContext (emptyList<VideoItem>() to emptyList())

            val statusUrl = "$BASE_URL/videos".toHttpUrl().newBuilder()
                .addQueryParameter("part", "status")
                .addQueryParameter("id", uniqueIds.joinToString(","))
                .build()
                .toString()
            val statusJson = executeGet(statusUrl, COST_LIST)
            val unlistedIds = jsonParser.parseToJsonElement(statusJson).jsonObject["items"]?.jsonArray.orEmpty()
                .mapNotNull { el ->
                    val obj = el.jsonObject
                    val status = obj["status"]?.jsonObject?.get("privacyStatus")?.jsonPrimitive?.contentOrNull
                    if (status.equals("unlisted", ignoreCase = true)) {
                        obj["id"]?.jsonPrimitive?.contentOrNull
                    } else null
                }
            if (unlistedIds.isEmpty()) return@withContext (emptyList<VideoItem>() to emptyList())
            val meta = fetchVideoMetadataBatchInternal(unlistedIds)
            val verifiedShortIds = ShortsInnertubeHelper.verifyShortVideoIds(httpClient, unlistedIds)
            val regular = mutableListOf<VideoItem>()
            val shorts = mutableListOf<VideoItem>()
            unlistedIds.forEach { id ->
                val v = meta[id] ?: return@forEach
                if (id in verifiedShortIds) {
                    shorts.add(v.copy(isShort = true, url = "https://www.youtube.com/shorts/$id"))
                } else {
                    regular.add(v.copy(isShort = false))
                }
            }
            regular.toList() to shorts.toList()
        }.getOrDefault(emptyList<VideoItem>() to emptyList())
    }

    suspend fun fetchChannelUnlistedVideos(
        channelId: String,
        onlyShorts: Boolean
    ): List<VideoItem> {
        val (regular, shorts) = fetchAllChannelUnlistedPartitioned(channelId)
        return if (onlyShorts) shorts else regular
    }

    suspend fun fetchVideoMetadataBatch(videoIds: List<String>): Result<Map<String, VideoItem>> =
        withContext(Dispatchers.IO) {
            if (!isDataApiUsable()) {
                return@withContext Result.success(emptyMap())
            }
            try {
                val map = fetchVideoMetadataBatchInternal(videoIds)
                val enriched = enrichVideosWithOac(map.values.toList()).associateBy { it.id }
                Result.success(enriched)
            } catch (e: Exception) {
                Result.success(emptyMap())
            }
        }

    suspend fun fetchComments(
        videoId: String,
        pageToken: String? = null,
        order: String = "relevance"
    ): Result<PagedCommentsResult> = withContext(Dispatchers.IO) {
        val watchUrl = "https://www.youtube.com/watch?v=$videoId"

        suspend fun fetchCommentsViaFallback(): Result<PagedCommentsResult> {
            if (pageToken?.startsWith("NP_PAGE::") == true) {
                val resolvedPage = newPipeFallback.resolveNewPipePage(pageToken)
                    ?: return Result.success(PagedCommentsResult(emptyList(), null, false))
                return newPipeFallback.fetchComments(watchUrl, resolvedPage)
            }
            if (!pageToken.isNullOrBlank()) {
                return CommentsInnertubeHelper.fetchCommentsByContinuation(
                    continuationToken = pageToken,
                    countryCode = "AZ",
                    languageCode = "az",
                    markAsTimed = false
                )
            }
            val initialRes = CommentsInnertubeHelper.fetchCommentsMetadataAndInitial(
                videoId = videoId,
                countryCode = "AZ",
                languageCode = "az"
            ).getOrNull()

            if (order == "time") {
                val newestCont = initialRes?.newestContinuation
                return if (!newestCont.isNullOrBlank()) {
                    CommentsInnertubeHelper.fetchCommentsByContinuation(
                        continuationToken = newestCont,
                        countryCode = "AZ",
                        languageCode = "az",
                        markAsTimed = false
                    )
                } else {
                    Result.success(PagedCommentsResult(emptyList(), null, false))
                }
            }

            if (initialRes != null && (initialRes.commentsDisabled || initialRes.comments.isNotEmpty())) {
                return Result.success(initialRes)
            }
            return newPipeFallback.fetchComments(watchUrl, null)
        }

        if (!isDataApiUsable() || pageToken?.startsWith("NP_PAGE::") == true) {
            return@withContext fetchCommentsViaFallback()
        }
        try {
            ensureApiReady(COST_LIST)
            val safeOrder = if (order == "time") "time" else "relevance"
            val builder = "$BASE_URL/commentThreads".toHttpUrl().newBuilder()
                .addQueryParameter("part", "snippet,replies")
                .addQueryParameter("videoId", videoId)
                .addQueryParameter("order", safeOrder)
                .addQueryParameter("textFormat", "plainText")
                .addQueryParameter("maxResults", "20")
            if (!pageToken.isNullOrBlank()) {
                builder.addQueryParameter("pageToken", pageToken)
            }

            val jsonText = executeGet(builder.build().toString(), COST_LIST)
            val parsed = YouTubeDataApiParser.parseCommentThreadsPage(jsonText)
            Result.success(
                PagedCommentsResult(
                    comments = parsed.comments,
                    nextPage = null,
                    hasMore = !parsed.nextPageToken.isNullOrBlank(),
                    commentsDisabled = false,
                    nextPageToken = parsed.nextPageToken,
                    totalCommentCount = parsed.totalResults
                )
            )
        } catch (e: YouTubeApiException) {
            if (e.reason.equals("commentsDisabled", ignoreCase = true) ||
                (e.statusCode == 403 && e.message.contains("disabled", ignoreCase = true))
            ) {
                Result.success(
                    PagedCommentsResult(
                        comments = emptyList(),
                        nextPage = null,
                        hasMore = false,
                        commentsDisabled = true
                    )
                )
            } else {
                val fallback = fetchCommentsViaFallback()
                if (fallback.isSuccess) return@withContext fallback
                Result.failure(Exception(mapApiErrorAz(e), e))
            }
        } catch (e: Exception) {
            val fallback = fetchCommentsViaFallback()
            if (fallback.isSuccess) return@withContext fallback
            Result.failure(Exception(mapApiErrorAz(e), e))
        }
    }

    suspend fun fetchCommentReplies(
        parentCommentId: String,
        pageToken: String? = null
    ): Result<PagedCommentsResult> = withContext(Dispatchers.IO) {
        if (parentCommentId.isBlank()) {
            return@withContext Result.success(PagedCommentsResult(emptyList(), null, false))
        }
        if (!isDataApiUsable()) {
            return@withContext when {
                parentCommentId.startsWith("np_rep_") ->
                    newPipeFallback.fetchCommentReplies("https://www.youtube.com", parentCommentId)
                !pageToken.isNullOrBlank() && !pageToken.startsWith("PARENT::") ->
                    CommentsInnertubeHelper.fetchCommentsByContinuation(
                        continuationToken = pageToken,
                        countryCode = "AZ",
                        languageCode = "az",
                        markAsTimed = false
                    )
                else -> Result.success(PagedCommentsResult(emptyList(), null, false))
            }
        }
        try {
            ensureApiReady(COST_LIST)
            val builder = "$BASE_URL/comments".toHttpUrl().newBuilder()
                .addQueryParameter("part", "snippet")
                .addQueryParameter("parentId", parentCommentId)
                .addQueryParameter("textFormat", "plainText")
                .addQueryParameter("maxResults", "20")
            if (!pageToken.isNullOrBlank() && !pageToken.startsWith("PARENT::")) {
                builder.addQueryParameter("pageToken", pageToken)
            }
            val jsonText = executeGet(builder.build().toString(), COST_LIST)
            val parsed = YouTubeDataApiParser.parseCommentRepliesPage(jsonText)
            Result.success(
                PagedCommentsResult(
                    comments = parsed.comments,
                    nextPage = null,
                    hasMore = !parsed.nextPageToken.isNullOrBlank(),
                    nextPageToken = parsed.nextPageToken,
                    totalCommentCount = parsed.totalResults
                )
            )
        } catch (e: Exception) {
            if (!pageToken.isNullOrBlank() && !pageToken.startsWith("PARENT::")) {
                val fallback = CommentsInnertubeHelper.fetchCommentsByContinuation(
                    continuationToken = pageToken,
                    countryCode = "AZ",
                    languageCode = "az",
                    markAsTimed = false
                )
                if (fallback.isSuccess) return@withContext fallback
            }
            Result.success(PagedCommentsResult(emptyList(), null, false))
        }
    }

    suspend fun fetchActiveLiveChatId(videoId: String): String? = withContext(Dispatchers.IO) {
        val cleanId = AzFormatters.extractVideoId(videoId).trim()
        if (cleanId.isBlank() || !isDataApiUsable()) return@withContext null
        runCatching {
            ensureApiReady(COST_LIST)
            val url = "$BASE_URL/videos".toHttpUrl().newBuilder()
                .addQueryParameter("part", "liveStreamingDetails")
                .addQueryParameter("id", cleanId)
                .addQueryParameter("fields", "items(id,liveStreamingDetails(activeLiveChatId))")
                .build()
                .toString()
            val body = executeGet(url, COST_LIST)
            val root = Json { ignoreUnknownKeys = true }.parseToJsonElement(body).jsonObject
            root["items"]?.jsonArray
                ?.firstOrNull()?.jsonObject
                ?.get("liveStreamingDetails")?.jsonObject
                ?.get("activeLiveChatId")?.jsonPrimitive?.contentOrNull
                ?.takeIf { it.isNotBlank() }
        }.getOrNull()
    }

    suspend fun fetchOfficialLiveChatMessages(
        liveChatId: String,
        pageToken: String? = null
    ): Result<com.example.data.model.LiveChatPageResult> = withContext(Dispatchers.IO) {
        if (liveChatId.isBlank()) {
            return@withContext Result.failure(IllegalArgumentException("liveChatId boşdur"))
        }
        try {
            ensureApiReady(COST_LIST)
            val builder = "$BASE_URL/liveChat/messages".toHttpUrl().newBuilder()
                .addQueryParameter("liveChatId", liveChatId)
                .addQueryParameter("part", "snippet,authorDetails")
                .addQueryParameter("maxResults", "200")
            if (!pageToken.isNullOrBlank()) {
                builder.addQueryParameter("pageToken", pageToken)
            }
            val body = executeGet(builder.build().toString(), COST_LIST)
            val root = Json { ignoreUnknownKeys = true }.parseToJsonElement(body).jsonObject
            val nextTok = root["nextPageToken"]?.jsonPrimitive?.contentOrNull
            val pollingMs = (root["pollingIntervalMillis"]?.jsonPrimitive?.contentOrNull?.toLongOrNull() ?: 4000L)
                .coerceIn(3000L, 15000L)
            val items = root["items"]?.jsonArray.orEmpty()
            val messages = items.mapNotNull { el ->
                val obj = el.jsonObject
                val id = obj["id"]?.jsonPrimitive?.contentOrNull?.takeIf { it.isNotBlank() } ?: return@mapNotNull null
                val snippet = obj["snippet"]?.jsonObject ?: return@mapNotNull null
                val author = obj["authorDetails"]?.jsonObject
                val text = snippet["displayMessage"]?.jsonPrimitive?.contentOrNull
                    ?: snippet["textMessageDetails"]?.jsonObject?.get("messageText")?.jsonPrimitive?.contentOrNull
                    ?: return@mapNotNull null
                val publishedAt = snippet["publishedAt"]?.jsonPrimitive?.contentOrNull
                val timestampMs = DescriptionParser.parseIsoTimestampMs(publishedAt)
                com.example.data.model.LiveChatMessage(
                    id = id,
                    authorName = author?.get("displayName")?.jsonPrimitive?.contentOrNull.orEmpty().ifBlank { "İstifadəçi" },
                    authorAvatarUrl = author?.get("profileImageUrl")?.jsonPrimitive?.contentOrNull.orEmpty(),
                    authorChannelId = author?.get("channelId")?.jsonPrimitive?.contentOrNull.orEmpty(),
                    text = text,
                    timestampMs = timestampMs,
                    isVerified = author?.get("isVerified")?.jsonPrimitive?.contentOrNull == "true",
                    isOwner = author?.get("isChatOwner")?.jsonPrimitive?.contentOrNull == "true",
                    isModerator = author?.get("isChatModerator")?.jsonPrimitive?.contentOrNull == "true",
                    isMember = author?.get("isChatSponsor")?.jsonPrimitive?.contentOrNull == "true"
                )
            }
            Result.success(
                com.example.data.model.LiveChatPageResult(
                    messages = messages,
                    nextPageToken = nextTok,
                    pollingIntervalMs = pollingMs,
                    isEnded = nextTok.isNullOrBlank()
                )
            )
        } catch (e: Exception) {
            Result.failure(Exception(mapApiErrorAz(e), e))
        }
    }

    private fun fetchMostPopularVideos(
        countryCode: String,
        categoryId: String? = null,
        maxResults: Int = 20,
        pageToken: String? = null
    ): Pair<List<VideoItem>, String?> {
        ensureApiReady(COST_LIST)
        val builder = "$BASE_URL/videos".toHttpUrl().newBuilder()
            .addQueryParameter("part", "snippet,contentDetails,statistics")
            .addQueryParameter("chart", "mostPopular")
            .addQueryParameter("regionCode", countryCode.uppercase(Locale.US))
            .addQueryParameter("maxResults", maxResults.coerceIn(1, 50).toString())
            .addQueryParameter("fields", VIDEOS_LIST_FIELDS)
        if (!categoryId.isNullOrBlank()) {
            builder.addQueryParameter("videoCategoryId", categoryId)
        }
        if (!pageToken.isNullOrBlank()) {
            builder.addQueryParameter("pageToken", pageToken)
        }
        val jsonText = executeGet(builder.build().toString(), COST_LIST)
        val (videos, nextTok) = YouTubeDataApiParser.parseVideosResponse(jsonText)
        return enrichVideosWithChannelAvatars(videos) to nextTok
    }

    private fun searchVideoItems(
        query: String,
        countryCode: String,
        duration: String? = null,
        eventType: String? = null,
        categoryId: String? = null,
        maxResults: Int = 16,
        pageToken: String? = null
    ): Pair<List<VideoItem>, String?> {
        ensureApiReady(COST_SEARCH)
        val builder = "$BASE_URL/search".toHttpUrl().newBuilder()
            .addQueryParameter("part", "snippet")
            .addQueryParameter("q", query)
            .addQueryParameter("type", "video")
            .addQueryParameter("maxResults", maxResults.coerceIn(1, 50).toString())
            .addQueryParameter("regionCode", countryCode.uppercase(Locale.US))
            .addQueryParameter("fields", SEARCH_LIST_FIELDS)
        if (!duration.isNullOrBlank()) builder.addQueryParameter("videoDuration", duration)
        if (!eventType.isNullOrBlank()) builder.addQueryParameter("eventType", eventType)
        if (!categoryId.isNullOrBlank()) builder.addQueryParameter("videoCategoryId", categoryId)
        if (!pageToken.isNullOrBlank()) builder.addQueryParameter("pageToken", pageToken)

        val searchJson = executeGet(builder.build().toString(), COST_SEARCH)
        val parsed = YouTubeDataApiParser.parseSearchResponse(searchJson)
        val map = fetchVideoMetadataBatchInternal(parsed.videoIds)
        val ordered = parsed.videoIds.mapNotNull { map[it] }
        return ordered to parsed.nextPageToken
    }

    private fun searchPlaylistsOnly(
        query: String,
        countryCode: String,
        maxResults: Int = 5
    ): List<com.example.data.model.PlaylistItemModel> {
        ensureApiReady(COST_SEARCH)
        val url = "$BASE_URL/search".toHttpUrl().newBuilder()
            .addQueryParameter("part", "snippet")
            .addQueryParameter("q", query)
            .addQueryParameter("type", "playlist")
            .addQueryParameter("maxResults", maxResults.toString())
            .addQueryParameter("regionCode", countryCode.uppercase(Locale.US))
            .addQueryParameter("fields", SEARCH_LIST_FIELDS)
            .build()
            .toString()
        val searchJson = executeGet(url, COST_SEARCH)
        return YouTubeDataApiParser.parseSearchResponse(searchJson).playlists
    }

    private fun fetchVideoMetadataBatchInternal(videoIds: List<String>): Map<String, VideoItem> {
        val uniqueIds = videoIds.filter { it.isNotBlank() }.distinct()
        if (uniqueIds.isEmpty()) return emptyMap()

        val result = mutableMapOf<String, VideoItem>()
        val missingIds = mutableListOf<String>()
        val now = System.currentTimeMillis()

        uniqueIds.forEach { id ->
            val cached = videoCache.get(id)
            if (cached != null && now - cached.timestampMs < DETAIL_TTL_MS) {
                result[id] = cached.value
            } else {
                missingIds.add(id)
            }
        }

        if (missingIds.isEmpty()) return result

        ensureApiReady(COST_LIST)
        missingIds.chunked(50).forEach { chunk ->
            val url = "$BASE_URL/videos".toHttpUrl().newBuilder()
                .addQueryParameter("part", "snippet,contentDetails,statistics")
                .addQueryParameter("id", chunk.joinToString(","))
                .addQueryParameter("fields", VIDEOS_LIST_FIELDS)
                .build()
                .toString()
            val jsonText = executeGet(url, COST_LIST)
            val parsed = YouTubeDataApiParser.parseVideosResponse(jsonText).first
            val enriched = enrichVideosWithChannelAvatars(parsed)
            enriched.forEach { video ->
                videoCache.put(video.id, CachedEntry(video, now))
                result[video.id] = video
            }
        }
        return result
    }

    private fun enrichVideosWithChannelAvatars(videos: List<VideoItem>): List<VideoItem> {
        if (videos.isEmpty()) return videos
        val now = System.currentTimeMillis()
        val missingChannelIds = videos.mapNotNull {
            YouTubeDataApiParser.extractChannelId(it.channelUrl).takeIf { cid -> cid.startsWith("UC") }
        }.distinct().filter { cid ->
            val cached = channelCache.get(cid)
            cached == null || now - cached.timestampMs >= DETAIL_TTL_MS || oacHintCache[cid] == null
        }

        if (missingChannelIds.isNotEmpty() && hasQuotaFor(COST_LIST)) {
            runCatching {
                missingChannelIds.chunked(50).forEach { chunk ->
                    val url = "$BASE_URL/channels".toHttpUrl().newBuilder()
                        .addQueryParameter("part", "snippet,statistics,topicDetails")
                        .addQueryParameter("id", chunk.joinToString(","))
                        .addQueryParameter(
                            "fields",
                            "items(id,snippet(title,description,thumbnails),statistics(subscriberCount,hiddenSubscriberCount,videoCount),topicDetails(topicCategories))"
                        )
                        .build()
                        .toString()
                    val jsonText = executeGet(url, COST_LIST)
                    YouTubeDataApiParser.parseChannelMap(jsonText).forEach { (cid, ch) ->
                        channelCache.put(cid, CachedEntry(ch, now))
                    }
                    YouTubeDataApiParser.parseChannelOacHints(jsonText).forEach { (cid, hint) ->
                        oacHintCache[cid] = CachedEntry(hint, now)
                        if (hint.isAutoGeneratedTopic || !hint.hasMusicTopic) {
                            oacStatusCache[cid] = CachedEntry(false, now)
                        }
                    }
                }
            }
        }

        return videos.map { v ->
            val cid = YouTubeDataApiParser.extractChannelId(v.channelUrl)
            val avatar = channelCache.get(cid)?.value?.avatarUrl.orEmpty()
            val cachedOac = oacStatusCache[cid]?.takeIf { now - it.timestampMs < OAC_TTL_MS }?.value
            val isTopic = v.isTopicMusic || TopicChannelRules.isTopicChannel(v.channelName)
            val isOac = !isTopic && (cachedOac ?: v.isOfficialArtistChannel)
            v.copy(
                channelAvatarUrl = if (avatar.isNotBlank()) avatar else v.channelAvatarUrl,
                isOfficialArtistChannel = isOac,
                isVerified = v.isVerified || isOac
            )
        }
    }

    suspend fun resolveOfficialArtistChannels(
        channelIdsOrUrls: Collection<String>,
        countryCode: String = "AZ",
        languageCode: String = "az"
    ): Map<String, Boolean> = withContext(Dispatchers.IO) {
        val cleanIds = channelIdsOrUrls
            .map { YouTubeDataApiParser.extractChannelId(it).ifBlank { it.trim() } }
            .filter { it.startsWith("UC") && it.length >= 20 }
            .distinct()
        if (cleanIds.isEmpty()) return@withContext emptyMap()

        val now = System.currentTimeMillis()
        val resolved = mutableMapOf<String, Boolean>()
        val uncached = mutableListOf<String>()
        cleanIds.forEach { cid ->
            val cached = oacStatusCache[cid]
            if (cached != null && now - cached.timestampMs < OAC_TTL_MS) {
                resolved[cid] = cached.value
            } else {
                uncached.add(cid)
            }
        }
        if (uncached.isEmpty()) return@withContext resolved

        // Step 1: Query Data API channels(part=snippet,statistics,topicDetails) for any uncached hints
        val needApiHints = uncached.filter { cid ->
            val h = oacHintCache[cid]
            h == null || now - h.timestampMs >= OAC_TTL_MS
        }
        if (needApiHints.isNotEmpty() && isDataApiUsable() && hasQuotaFor(COST_LIST)) {
            runCatching {
                needApiHints.chunked(50).forEach { chunk ->
                    val url = "$BASE_URL/channels".toHttpUrl().newBuilder()
                        .addQueryParameter("part", "snippet,statistics,topicDetails")
                        .addQueryParameter("id", chunk.joinToString(","))
                        .addQueryParameter(
                            "fields",
                            "items(id,snippet(title,description,thumbnails),statistics(subscriberCount,hiddenSubscriberCount,videoCount),topicDetails(topicCategories))"
                        )
                        .build()
                        .toString()
                    val jsonText = executeGet(url, COST_LIST)
                    YouTubeDataApiParser.parseChannelMap(jsonText).forEach { (cid, ch) ->
                        channelCache.put(cid, CachedEntry(ch, now))
                    }
                    YouTubeDataApiParser.parseChannelOacHints(jsonText).forEach { (cid, hint) ->
                        oacHintCache[cid] = CachedEntry(hint, now)
                    }
                }
            }
        }

        // Step 2: Filter out non-music and auto-generated "- Topic" channels; verify remaining candidates via official OAC badge
        val verificationCandidates = mutableListOf<String>()
        uncached.forEach { cid ->
            val hint = oacHintCache[cid]?.takeIf { now - it.timestampMs < OAC_TTL_MS }?.value
            if (hint != null && (hint.isAutoGeneratedTopic || !hint.hasMusicTopic)) {
                oacStatusCache[cid] = CachedEntry(false, now)
                resolved[cid] = false
            } else {
                verificationCandidates.add(cid)
            }
        }

        if (verificationCandidates.isNotEmpty()) {
            val verifiedMap = ChannelInnertubeHelper.verifyOacBadgesBatch(
                channelIds = verificationCandidates,
                countryCode = countryCode,
                languageCode = languageCode
            )
            verificationCandidates.forEach { cid ->
                val isOac = verifiedMap[cid] == true
                oacStatusCache[cid] = CachedEntry(isOac, now)
                resolved[cid] = isOac
            }
        }

        resolved
    }

    suspend fun enrichVideosWithOac(videos: List<VideoItem>): List<VideoItem> {
        if (videos.isEmpty()) return videos
        val channelIds = videos
            .filterNot { it.isTopicMusic || TopicChannelRules.isTopicChannel(it.channelName) }
            .mapNotNull { YouTubeDataApiParser.extractChannelId(it.channelUrl).takeIf { cid -> cid.startsWith("UC") } }
            .distinct()
        val oacMap = resolveOfficialArtistChannels(channelIds)
        return videos.map { v ->
            val isTopic = v.isTopicMusic || TopicChannelRules.isTopicChannel(v.channelName)
            if (isTopic) {
                if (v.isOfficialArtistChannel) v.copy(isOfficialArtistChannel = false) else v
            } else {
                val cid = YouTubeDataApiParser.extractChannelId(v.channelUrl)
                val resolvedOac = oacMap[cid] ?: v.isOfficialArtistChannel
                if (resolvedOac != v.isOfficialArtistChannel || (resolvedOac && !v.isVerified)) {
                    v.copy(isOfficialArtistChannel = resolvedOac, isVerified = v.isVerified || resolvedOac)
                } else v
            }
        }
    }

    suspend fun enrichPostsWithOac(posts: List<CommunityPostModel>): List<CommunityPostModel> {
        if (posts.isEmpty()) return posts
        val ids = buildList {
            posts.forEach { post ->
                YouTubeDataApiParser.extractChannelId(post.channelUrl)
                    .takeIf { it.startsWith("UC") }?.let { add(it) }
                post.linkedVideo?.channelUrl?.let { url ->
                    YouTubeDataApiParser.extractChannelId(url)
                        .takeIf { it.startsWith("UC") }?.let { add(it) }
                }
            }
        }.distinct()
        val oacMap = resolveOfficialArtistChannels(ids)
        return posts.map { post ->
            val isTopicAuthor = TopicChannelRules.isTopicChannel(post.authorName)
            val authorCid = YouTubeDataApiParser.extractChannelId(post.channelUrl)
            val authorOac = !isTopicAuthor && (oacMap[authorCid] ?: post.isOfficialArtistChannel)
            val updatedLinked = post.linkedVideo?.let { lv ->
                val isTopicLv = lv.isTopicMusic || TopicChannelRules.isTopicChannel(lv.channelName)
                val lvCid = YouTubeDataApiParser.extractChannelId(lv.channelUrl)
                val lvOac = !isTopicLv && (oacMap[lvCid] ?: lv.isOfficialArtistChannel)
                lv.copy(isOfficialArtistChannel = lvOac, isVerified = lv.isVerified || lvOac)
            }
            post.copy(
                isOfficialArtistChannel = authorOac,
                isAuthorVerified = post.isAuthorVerified || authorOac,
                linkedVideo = updatedLinked
            )
        }
    }

    suspend fun enrichEntriesWithOac(entries: List<FeedEntry>): List<FeedEntry> {
        if (entries.isEmpty()) return entries
        val ids = buildList {
            entries.forEach { entry ->
                when (entry) {
                    is FeedEntry.VideoEntry -> {
                        if (!entry.video.isTopicMusic && !TopicChannelRules.isTopicChannel(entry.video.channelName)) {
                            YouTubeDataApiParser.extractChannelId(entry.video.channelUrl)
                                .takeIf { it.startsWith("UC") }?.let { add(it) }
                        }
                    }
                    is FeedEntry.ChannelEntry -> {
                        if (!TopicChannelRules.isTopicChannel(entry.channel.name)) {
                            YouTubeDataApiParser.extractChannelId(entry.channel.url)
                                .takeIf { it.startsWith("UC") }?.let { add(it) }
                        }
                    }
                    is FeedEntry.PlaylistEntry -> {
                        if (!TopicChannelRules.isTopicChannel(entry.playlist.uploaderName)) {
                            YouTubeDataApiParser.extractChannelId(entry.playlist.uploaderUrl)
                                .takeIf { it.startsWith("UC") }?.let { add(it) }
                        }
                    }
                    is FeedEntry.PostEntry -> {
                        YouTubeDataApiParser.extractChannelId(entry.post.channelUrl)
                            .takeIf { it.startsWith("UC") }?.let { add(it) }
                        entry.post.linkedVideo?.channelUrl?.let { url ->
                            YouTubeDataApiParser.extractChannelId(url)
                                .takeIf { it.startsWith("UC") }?.let { add(it) }
                        }
                    }
                    is FeedEntry.ShortsShelfEntry -> {
                        entry.shorts.forEach { s ->
                            if (!s.isTopicMusic && !TopicChannelRules.isTopicChannel(s.channelName)) {
                                YouTubeDataApiParser.extractChannelId(s.channelUrl)
                                    .takeIf { it.startsWith("UC") }?.let { add(it) }
                            }
                        }
                    }
                }
            }
        }.distinct()
        if (ids.isEmpty()) return entries
        val oacMap = resolveOfficialArtistChannels(ids)

        fun applyVideo(v: VideoItem): VideoItem {
            val isTopic = v.isTopicMusic || TopicChannelRules.isTopicChannel(v.channelName)
            if (isTopic) return if (v.isOfficialArtistChannel) v.copy(isOfficialArtistChannel = false) else v
            val cid = YouTubeDataApiParser.extractChannelId(v.channelUrl)
            val oac = oacMap[cid] ?: v.isOfficialArtistChannel
            return if (oac != v.isOfficialArtistChannel || (oac && !v.isVerified)) {
                v.copy(isOfficialArtistChannel = oac, isVerified = v.isVerified || oac)
            } else v
        }

        return entries.map { entry ->
            when (entry) {
                is FeedEntry.VideoEntry -> entry.copy(video = applyVideo(entry.video))
                is FeedEntry.ChannelEntry -> {
                    val ch = entry.channel
                    val isTopic = TopicChannelRules.isTopicChannel(ch.name)
                    val cid = YouTubeDataApiParser.extractChannelId(ch.url)
                    val oac = !isTopic && (oacMap[cid] ?: ch.isOfficialArtistChannel)
                    entry.copy(channel = ch.copy(isOfficialArtistChannel = oac, isVerified = ch.isVerified || oac))
                }
                is FeedEntry.PlaylistEntry -> {
                    val pl = entry.playlist
                    val isTopic = TopicChannelRules.isTopicChannel(pl.uploaderName)
                    val cid = YouTubeDataApiParser.extractChannelId(pl.uploaderUrl)
                    val oac = !isTopic && (oacMap[cid] ?: pl.isOfficialArtistChannel)
                    entry.copy(playlist = pl.copy(isOfficialArtistChannel = oac, isVerified = pl.isVerified || oac))
                }
                is FeedEntry.PostEntry -> {
                    val p = entry.post
                    val isTopic = TopicChannelRules.isTopicChannel(p.authorName)
                    val cid = YouTubeDataApiParser.extractChannelId(p.channelUrl)
                    val oac = !isTopic && (oacMap[cid] ?: p.isOfficialArtistChannel)
                    entry.copy(
                        post = p.copy(
                            isOfficialArtistChannel = oac,
                            isAuthorVerified = p.isAuthorVerified || oac,
                            linkedVideo = p.linkedVideo?.let { applyVideo(it) }
                        )
                    )
                }
                is FeedEntry.ShortsShelfEntry -> {
                    entry.copy(shorts = entry.shorts.map { applyVideo(it) })
                }
            }
        }
    }

    suspend fun enrichPlaylistWithOac(playlist: PlaylistDetailsData): PlaylistDetailsData {
        val ids = buildList {
            YouTubeDataApiParser.extractChannelId(playlist.uploaderUrl)
                .takeIf { it.startsWith("UC") }?.let { add(it) }
            playlist.videos.forEach { v ->
                if (!v.isTopicMusic && !TopicChannelRules.isTopicChannel(v.channelName)) {
                    YouTubeDataApiParser.extractChannelId(v.channelUrl)
                        .takeIf { it.startsWith("UC") }?.let { add(it) }
                }
            }
        }.distinct()
        if (ids.isEmpty()) return playlist
        val oacMap = resolveOfficialArtistChannels(ids)
        val uploaderCid = YouTubeDataApiParser.extractChannelId(playlist.uploaderUrl)
        val uploaderIsTopic = TopicChannelRules.isTopicChannel(playlist.uploaderName)
        val ownerOac = !uploaderIsTopic && (oacMap[uploaderCid] ?: playlist.isOfficialArtistChannel)
        val updatedVideos = playlist.videos.map { v ->
            val isTopic = v.isTopicMusic || TopicChannelRules.isTopicChannel(v.channelName)
            if (isTopic) v.copy(isOfficialArtistChannel = false)
            else {
                val cid = YouTubeDataApiParser.extractChannelId(v.channelUrl)
                val oac = oacMap[cid] ?: v.isOfficialArtistChannel
                v.copy(isOfficialArtistChannel = oac, isVerified = v.isVerified || oac)
            }
        }
        return playlist.copy(
            isOfficialArtistChannel = ownerOac,
            videos = updatedVideos
        )
    }

    private fun ensureApiReady(estimatedCost: Int) {
        if (!isApiKeyConfigured()) {
            throw IllegalStateException(MISSING_KEY_MESSAGE_AZ)
        }
        if (remoteApiUnavailable) {
            throw YouTubeApiException(403, "forbidden", "Data API əlçatan deyil; ehtiyat mənbə istifadə olunur.")
        }
        if (!hasQuotaFor(estimatedCost)) {
            remoteQuotaExceeded = true
            throw YouTubeApiException(403, "quotaExceeded", QUOTA_EXCEEDED_MESSAGE_AZ)
        }
    }

    private fun hasQuotaFor(cost: Int): Boolean {
        resetDayIfNeeded()
        return !remoteQuotaExceeded && !remoteApiUnavailable && (usedUnitsToday.get() + cost <= DAILY_QUOTA_BUDGET)
    }

    private fun executeGet(urlWithoutKey: String, quotaCost: Int): String {
        val apiKey = BuildConfig.YOUTUBE_DATA_API_KEY.trim().removeSurrounding("\"").removeSurrounding("'")
        val fullUrl = urlWithoutKey.toHttpUrl().newBuilder()
            .addQueryParameter("key", apiKey)
            .build()

        fun performCall(includeAndroidHeaders: Boolean): Pair<Int, String> {
            val reqBuilder = Request.Builder()
                .url(fullUrl)
                .get()
            if (includeAndroidHeaders) {
                reqBuilder.header("X-Android-Package", packageName)
                if (signingSha1Hex.isNotBlank()) {
                    reqBuilder.header("X-Android-Cert", signingSha1Hex)
                }
            }
            httpClient.newCall(reqBuilder.build()).execute().use { response ->
                return response.code to response.body?.string().orEmpty()
            }
        }

        var (statusCode, body) = performCall(includeAndroidHeaders = true)
        usedUnitsToday.addAndGet(quotaCost)

        if (statusCode == 403) {
            val errPreview = YouTubeDataApiParser.parseApiError(statusCode, body)
            val shouldRetryWithoutAndroidHeaders =
                errPreview.reason.equals("ipRefererBlocked", ignoreCase = true) ||
                    errPreview.reason.equals("forbidden", ignoreCase = true) ||
                    errPreview.reason.equals("API_KEY_ANDROID_APP_BLOCKED", ignoreCase = true) ||
                    errPreview.message.contains("Android", ignoreCase = true)
            if (shouldRetryWithoutAndroidHeaders) {
                val (retryCode, retryBody) = performCall(includeAndroidHeaders = false)
                statusCode = retryCode
                body = retryBody
            }
        }

        if (statusCode !in 200..299) {
            val err = YouTubeDataApiParser.parseApiError(statusCode, body)
            Log.e(TAG, "Data API HTTP ${err.statusCode} reason=${err.reason} msg=${err.message}")
            if (err.reason.contains("quota", ignoreCase = true) ||
                err.reason.contains("dailyLimit", ignoreCase = true)
            ) {
                remoteQuotaExceeded = true
            } else if (
                err.reason.equals("keyInvalid", ignoreCase = true) ||
                err.reason.equals("accessNotConfigured", ignoreCase = true) ||
                err.reason.equals("ipRefererBlocked", ignoreCase = true) ||
                err.reason.equals("forbidden", ignoreCase = true) ||
                err.reason.equals("keyExpired", ignoreCase = true) ||
                err.message.contains("API key", ignoreCase = true)
            ) {
                remoteApiUnavailable = true
            }
            throw YouTubeApiException(err.statusCode, err.reason, err.message)
        }
        remoteQuotaExceeded = false
        remoteApiUnavailable = false
        return body
    }

    private fun resetDayIfNeeded() {
        val today = utcDayKey()
        if (today != currentUtcDay) {
            currentUtcDay = today
            usedUnitsToday.set(0)
            remoteQuotaExceeded = false
        }
    }

    private fun mapApiErrorAz(e: Throwable): String {
        if (e is IllegalStateException && e.message == MISSING_KEY_MESSAGE_AZ) {
            return MISSING_KEY_MESSAGE_AZ
        }
        if (e is YouTubeApiException) {
            return when (e.statusCode) {
                400 -> "Yanlış sorğu (400 - Bad Request): ${e.message.ifBlank { e.reason }}"
                403 -> when {
                    e.reason.contains("quota", ignoreCase = true) || e.reason.contains("dailyLimit", ignoreCase = true) ->
                        QUOTA_EXCEEDED_MESSAGE_AZ
                    e.reason.equals("keyInvalid", ignoreCase = true) ->
                        "YouTube Data API v3 açarı etibarsızdır (403 - Key Invalid)."
                    e.reason.equals("accessNotConfigured", ignoreCase = true) ->
                        "Google Cloud layihəsində YouTube Data API v3 aktivləşdirilməyib (403)."
                    e.reason.equals("ipRefererBlocked", ignoreCase = true) || e.reason.equals("forbidden", ignoreCase = true) ->
                        "API açarı məhdudiyyəti və ya icazə problemi (${e.reason})."
                    else -> "API Key, icazə və ya quota problemi (403): ${e.reason.ifBlank { e.message }}"
                }
                404 -> "Yanlış endpoint və ya resurs tapılmadı (404 - Not Found)."
                429 -> "Sorğu limiti aşıldı (429 - Too Many Requests). Xahiş edirik bir az gözləyin."
                else -> "YouTube Data API xətası (${e.statusCode}): ${e.message}"
            }
        }
        if (e is IOException) {
            return "Şəbəkə xətası: İnternet bağlantısı yoxdur və ya YouTube API-yə qoşulmaq mümkün olmadı."
        }
        if (e is kotlinx.serialization.SerializationException || (e is IllegalArgumentException && e.message?.contains("JSON") == true)) {
            return "JSON parsing xətası: API cavabı gözlənilən formatda deyil."
        }
        return e.localizedMessage ?: "Məlumat alınarkən xəta baş verdi."
    }

    companion object {
        private const val TAG = "YouTubeDataAPI"
        private const val BASE_URL = "https://www.googleapis.com/youtube/v3"
        private const val PLACEHOLDER_KEY = "MY_YOUTUBE_DATA_API_KEY"
        private const val DAILY_QUOTA_BUDGET = 10_000
        private const val COST_SEARCH = 100
        private const val COST_LIST = 1
        private const val FEED_TTL_MS = 5 * 60 * 1000L
        private const val TRENDING_TTL_MS = 60 * 1000L
        private const val TRENDING_BADGE_TTL_MS = 60 * 1000L
        private const val DETAIL_TTL_MS = 10 * 60 * 1000L
        private const val OAC_TTL_MS = 6 * 60 * 60 * 1000L

        private const val VIDEOS_LIST_FIELDS =
            "nextPageToken,items(id,snippet(publishedAt,channelId,title,description,thumbnails,channelTitle,liveBroadcastContent,categoryId),contentDetails(duration),statistics(viewCount,likeCount,dislikeCount,commentCount))"
        private const val SEARCH_LIST_FIELDS =
            "nextPageToken,items(id(kind,videoId,channelId,playlistId),snippet(publishedAt,channelId,title,description,thumbnails,channelTitle))"
        private const val PLAYLIST_META_FIELDS =
            "items(id,snippet(title,channelId,channelTitle,thumbnails),contentDetails(itemCount))"
        private const val PLAYLIST_ITEMS_FIELDS =
            "nextPageToken,pageInfo(totalResults),items(snippet(resourceId(videoId)),contentDetails(videoId))"

        const val MISSING_KEY_MESSAGE_AZ =
            "YouTube Data API v3 açarı (YOUTUBE_DATA_API_KEY) təyin edilməyib. Zəhmət olmasa AI Studio Secrets panelinə əlavə edin."
        const val QUOTA_EXCEEDED_MESSAGE_AZ =
            "Gündəlik YouTube Data API v3 kvotası (10,000 vahid) dolub. Bir az sonra yenidən cəhd edin."
        const val COMMUNITY_POSTS_API_LIMITATION_AZ =
            "Qeyd: YouTube Data API v3 İcma Postlarını (Community Posts) rəsmi açıq API endpointi kimi təqdim etmir. Aşağıda açıq paylaşımlardan çıxarılan video linkləri göstərilir; linkə toxunduqda video InnerTube + ExoPlayer ilə açılır."

        private fun utcDayKey(): String {
            val fmt = SimpleDateFormat("yyyy-MM-dd", Locale.US)
            fmt.timeZone = TimeZone.getTimeZone("UTC")
            return fmt.format(Date())
        }

        private fun resolveSigningSha1Hex(context: Context): String {
            return runCatching {
                val pm = context.packageManager
                val signatures = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                    pm.getPackageInfo(context.packageName, PackageManager.GET_SIGNING_CERTIFICATES)
                        .signingInfo?.apkContentsSigners
                } else {
                    @Suppress("DEPRECATION")
                    pm.getPackageInfo(context.packageName, PackageManager.GET_SIGNATURES).signatures
                }
                val certBytes = signatures?.firstOrNull()?.toByteArray() ?: return@runCatching ""
                val digest = MessageDigest.getInstance("SHA-1").digest(certBytes)
                digest.joinToString("") { "%02X".format(it) }
            }.getOrDefault("")
        }
    }
}
