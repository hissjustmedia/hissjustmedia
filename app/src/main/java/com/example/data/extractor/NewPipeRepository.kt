package com.example.data.extractor

import android.util.Log
import android.util.LruCache
import com.example.data.api.YouTubeDataApiParser
import com.example.data.api.YouTubeDataApiRepository
import com.example.data.api.YouTubeLinkExtractor
import com.example.data.model.AudioStreamOption
import com.example.data.model.AzFormatters
import com.example.data.model.ChannelDetailsData
import com.example.data.model.ChannelItemModel
import com.example.data.model.ChannelTabType
import com.example.data.model.CommentModel
import com.example.data.model.CommunityPostModel
import com.example.data.model.DescriptionParser
import com.example.data.model.FeedEntry
import com.example.data.model.HomeFilter
import com.example.data.model.MusicHubData
import com.example.data.model.MusicVideoClassifier
import com.example.data.model.PagedCommentsResult
import com.example.data.model.PagedFeedResult
import com.example.data.model.PagedVideosResult
import com.example.data.model.PlaylistDetailsData
import com.example.data.model.PlaylistItemModel
import com.example.data.model.SearchFilter
import com.example.data.model.ShortsEligibilityRules
import com.example.data.model.StreamPlaybackData
import com.example.data.model.TrendingCategory
import com.example.data.model.VideoItem
import com.example.data.model.VideoStreamOption
import com.example.data.extractor.ShortsInnertubeHelper.toVideoItem
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import org.schabi.newpipe.extractor.Image
import org.schabi.newpipe.extractor.InfoItem
import org.schabi.newpipe.extractor.NewPipe
import org.schabi.newpipe.extractor.Page
import org.schabi.newpipe.extractor.ServiceList
import org.schabi.newpipe.extractor.channel.ChannelInfo
import org.schabi.newpipe.extractor.channel.ChannelInfoItem
import org.schabi.newpipe.extractor.channel.tabs.ChannelTabInfo
import org.schabi.newpipe.extractor.channel.tabs.ChannelTabs
import org.schabi.newpipe.extractor.comments.CommentsInfo
import org.schabi.newpipe.extractor.comments.CommentsInfoItem
import org.schabi.newpipe.extractor.exceptions.ContentNotAvailableException
import org.schabi.newpipe.extractor.exceptions.ExtractionException
import org.schabi.newpipe.extractor.kiosk.KioskInfo
import org.schabi.newpipe.extractor.localization.ContentCountry
import org.schabi.newpipe.extractor.localization.Localization
import org.schabi.newpipe.extractor.playlist.PlaylistInfo
import org.schabi.newpipe.extractor.playlist.PlaylistInfoItem
import org.schabi.newpipe.extractor.search.SearchInfo
import org.schabi.newpipe.extractor.services.youtube.linkHandler.YoutubeSearchQueryHandlerFactory
import org.schabi.newpipe.extractor.stream.StreamInfo
import org.schabi.newpipe.extractor.stream.StreamInfoItem
import org.schabi.newpipe.extractor.stream.StreamType
import java.io.IOException
import java.net.SocketTimeoutException
import java.net.UnknownHostException

class NewPipeRepository {

    private data class CachedValue<T>(val data: T, val timestampMs: Long)
    private data class VerifiedTopicInfo(
        val isTopic: Boolean,
        val rawChannelName: String,
        val avatarUrl: String,
        val subscriberCount: Long,
        val description: String
    )

    // RAM-friendly bounded caches to avoid re-fetching identical videos/feeds
    private val streamCache = LruCache<String, CachedValue<StreamPlaybackData>>(28)
    private val trendingCache = LruCache<String, CachedValue<PagedVideosResult>>(24)
    private val musicCache = LruCache<String, CachedValue<MusicHubData>>(6)
    private val topicChannelCache = LruCache<String, VerifiedTopicInfo>(120)
    private val channelTabHandlerCache = LruCache<String, org.schabi.newpipe.extractor.linkhandler.ListLinkHandler>(40)
    private val commentRepliesPageCache = LruCache<String, Page>(200)
    private val pagedFallbackTokens = LruCache<String, Page>(200)

    // KioskList mutates shared localization/country on YoutubeService if accessed concurrently
    private val countryMutex = Mutex()

    private val youtube get() = ServiceList.YouTube

    fun clearMemoryCaches() {
        streamCache.evictAll()
        trendingCache.evictAll()
        musicCache.evictAll()
        topicChannelCache.evictAll()
        channelTabHandlerCache.evictAll()
        commentRepliesPageCache.evictAll()
        pagedFallbackTokens.evictAll()
    }

    fun encodeNewPipePage(page: Page?): String? {
        if (page == null) return null
        val token = "NP_PAGE::${System.nanoTime()}_${page.url.hashCode()}"
        pagedFallbackTokens.put(token, page)
        return token
    }

    fun resolveNewPipePage(token: String?): Page? {
        if (token.isNullOrBlank() || !token.startsWith("NP_PAGE::")) return null
        return pagedFallbackTokens.get(token)
    }

    suspend fun fetchTrendingKioskWithToken(
        category: TrendingCategory,
        countryCode: String,
        languageCode: String,
        pageToken: String? = null,
        forceRefresh: Boolean = false
    ): Result<PagedVideosResult> = fetchTrendingKiosk(
        category = category,
        countryCode = countryCode,
        languageCode = languageCode,
        nextPage = resolveNewPipePage(pageToken),
        forceRefresh = forceRefresh
    )

    suspend fun fetchHomeFeedWithToken(
        filter: HomeFilter,
        countryCode: String,
        languageCode: String,
        pageToken: String? = null
    ): Result<PagedFeedResult> {
        if (filter == HomeFilter.MIXES) {
            return fetchMixesFeed(
                seeds = emptyList(),
                countryCode = countryCode,
                languageCode = languageCode,
                pageToken = pageToken
            )
        }
        return fetchHomeFeed(
            filter = filter,
            countryCode = countryCode,
            languageCode = languageCode,
            nextPage = resolveNewPipePage(pageToken)
        )
    }

    suspend fun searchWithToken(
        query: String,
        filter: SearchFilter,
        pageToken: String? = null,
        countryCode: String = "AZ",
        languageCode: String = "az"
    ): Result<PagedFeedResult> = search(
        query = query,
        filter = filter,
        nextPage = resolveNewPipePage(pageToken),
        countryCode = countryCode,
        languageCode = languageCode
    )

    fun invalidateStreamCache(videoUrlOrId: String) {
        val videoId = AzFormatters.extractVideoId(videoUrlOrId)
        if (videoId.isNotBlank()) {
            streamCache.remove(videoId)
        }
    }

    suspend fun fetchTrendingKiosk(
        category: TrendingCategory,
        countryCode: String,
        languageCode: String,
        nextPage: Page? = null,
        forceRefresh: Boolean = false
    ): Result<PagedVideosResult> = withContext(Dispatchers.IO) {
        val cacheKey = "${category.kioskId}_${countryCode}_${languageCode}"
        if (nextPage == null && !forceRefresh) {
            val cached = trendingCache.get(cacheKey)
            if (cached != null && System.currentTimeMillis() - cached.timestampMs < TRENDING_TTL_MS) {
                return@withContext Result.success(cached.data)
            }
        }

        try {
            val result = countryMutex.withLock {
                val targetCountry = ContentCountry(countryCode)
                val targetLocalization = Localization("en", countryCode)
                val kioskList = youtube.getKioskList()
                kioskList.forceContentCountry(targetCountry)
                kioskList.forceLocalization(targetLocalization)

                if (!kioskList.availableKiosks.contains(category.kioskId)) {
                    return@withLock PagedVideosResult(
                        videos = emptyList(),
                        nextPage = null,
                        hasMore = false,
                        isSupported = false,
                        statusMessage = "\"${category.labelAz}\" kateqoriyası hazırda dəstəklənmir."
                    )
                }

                val extractor = kioskList.getExtractorById(category.kioskId, nextPage)
                extractor.forceContentCountry(targetCountry)
                extractor.forceLocalization(targetLocalization)

                val pageItems: List<StreamInfoItem>
                val returnedNextPage: Page?
                val hasMore: Boolean

                if (nextPage == null) {
                    val info = KioskInfo.getInfo(extractor)
                    pageItems = info.relatedItems
                    returnedNextPage = info.nextPage
                    hasMore = info.hasNextPage()
                } else {
                    val more = KioskInfo.getMoreItems(youtube, extractor.url, nextPage)
                    pageItems = more.items
                    returnedNextPage = more.nextPage
                    hasMore = more.hasNextPage()
                }

                val rawMapped = pageItems.map { it.toVideoItem(languageCode = languageCode) }.take(category.targetCount)
                val shortCandidateIds = rawMapped
                    .filter { !it.isLive && it.durationSeconds in 1L..ShortsEligibilityRules.MAX_SHORTS_DURATION_SECONDS }
                    .map { it.id }
                val verifiedShorts = if (shortCandidateIds.isNotEmpty()) {
                    ShortsInnertubeHelper.verifyShortVideoIds(videoIds = shortCandidateIds)
                } else emptySet()
                val mapped = rawMapped.map { v ->
                    if ((v.isShort || v.id in verifiedShorts) &&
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
                if (mapped.isEmpty()) {
                    PagedVideosResult(
                        videos = emptyList(),
                        nextPage = null,
                        hasMore = false,
                        isSupported = false,
                        statusMessage = "$countryCode ölkəsi üçün \"${category.labelAz}\" bölməsində trend məlumatı tapılmadı."
                    )
                } else {
                    val canMore = hasMore && mapped.size < category.targetCount && returnedNextPage != null
                    PagedVideosResult(
                        videos = mapped,
                        nextPage = returnedNextPage,
                        hasMore = canMore,
                        isSupported = true,
                        nextPageToken = if (canMore) encodeNewPipePage(returnedNextPage) else null
                    )
                }
            }
            if (nextPage == null && result.isSupported) {
                trendingCache.put(cacheKey, CachedValue(result, System.currentTimeMillis()))
            }
            Result.success(result)
        } catch (e: ContentNotAvailableException) {
            Result.success(
                PagedVideosResult(
                    videos = emptyList(),
                    nextPage = null,
                    hasMore = false,
                    isSupported = false,
                    statusMessage = "Bu ölkə və ya kateqoriya (${category.labelAz}) YouTube tərəfindən dəstəklənmir."
                )
            )
        } catch (e: ExtractionException) {
            Result.success(
                PagedVideosResult(
                    videos = emptyList(),
                    nextPage = null,
                    hasMore = false,
                    isSupported = false,
                    statusMessage = "Seçilmiş ölkədə (${countryCode}) \"${category.labelAz}\" məlumatı əldə edilə bilmədi."
                )
            )
        } catch (e: Exception) {
            Result.failure(Exception(mapErrorMessage(e), e))
        }
    }

    suspend fun fetchHomeFeed(
        filter: HomeFilter,
        countryCode: String,
        languageCode: String,
        nextPage: Page? = null
    ): Result<PagedFeedResult> = withContext(Dispatchers.IO) {
        try {
            val result = when (filter) {
                HomeFilter.ALL -> {
                    if (nextPage == null) {
                        val trending = fetchKioskItemsInternal("Trending", countryCode, languageCode, 20)
                        val discovery = searchItemsInternal("new video tech music vlog", YoutubeSearchQueryHandlerFactory.VIDEOS, null, 24)
                        val live = fetchKioskItemsInternal("live", countryCode, languageCode, 4)
                        val podcasts = fetchKioskItemsInternal("trending_podcasts_episodes", countryCode, languageCode, 4)
                        val playlists = searchPlaylistsInternal("official music playlist", 3)
                            .filter { !it.isMix }

                        val rawNonTrending = (
                            discovery.first.filterIsInstance<StreamInfoItem>().map { it.toVideoItem(languageCode = languageCode) } +
                                live.first +
                                podcasts.first
                            ).distinctBy { it.id }
                        val nonTrendingVideos = ShortsInnertubeHelper.excludeGenuineShorts(rawNonTrending)
                        val cleanTrending = ShortsInnertubeHelper.excludeGenuineShorts(trending.first)

                        val mixed = com.example.data.model.HomeFeedMixer.mixVideoFeed(
                            nonTrending = nonTrendingVideos,
                            trending = cleanTrending
                        )

                        val entries = buildList<FeedEntry> {
                            mixed.forEach { add(FeedEntry.VideoEntry(it)) }
                            playlists.forEachIndexed { idx, pl ->
                                val insertAt = ((idx + 1) * 7).coerceAtMost(size)
                                add(insertAt, FeedEntry.PlaylistEntry(pl))
                            }
                        }.distinctBy { it.stableKey }

                        PagedFeedResult(
                            entries = entries,
                            nextPage = discovery.second,
                            hasMore = discovery.second != null
                        )
                    } else {
                        val more = searchItemsInternal("new video tech music vlog", YoutubeSearchQueryHandlerFactory.VIDEOS, nextPage, 20)
                        val trending = runCatching { fetchKioskItemsInternal("Trending", countryCode, languageCode, 10).first }.getOrDefault(emptyList())
                        val nonTrending = ShortsInnertubeHelper.excludeGenuineShorts(
                            more.first.filterIsInstance<StreamInfoItem>().map { it.toVideoItem(languageCode = languageCode) }
                        )
                        val cleanTrending = ShortsInnertubeHelper.excludeGenuineShorts(trending)
                        val mixed = com.example.data.model.HomeFeedMixer.mixVideoFeed(
                            nonTrending = nonTrending,
                            trending = cleanTrending
                        )
                        val entries = mixed.map { FeedEntry.VideoEntry(it) }
                        PagedFeedResult(entries = entries, nextPage = more.second, hasMore = more.second != null)
                    }
                }

                HomeFilter.VIDEOS -> {
                    val more = searchItemsInternal("new videos 2026 review vlog", YoutubeSearchQueryHandlerFactory.VIDEOS, nextPage, 24)
                    val trending = runCatching { fetchKioskItemsInternal("Trending", countryCode, languageCode, 15).first }.getOrDefault(emptyList())
                    val nonTrending = ShortsInnertubeHelper.excludeGenuineShorts(
                        more.first.filterIsInstance<StreamInfoItem>()
                            .map { it.toVideoItem(languageCode = languageCode) }
                            .filter { !it.isShort && !it.isLive }
                    )
                    val cleanTrending = ShortsInnertubeHelper.excludeGenuineShorts(
                        trending.filter { !it.isShort && !it.isLive }
                    )
                    val mixed = com.example.data.model.HomeFeedMixer.mixVideoFeed(
                        nonTrending = nonTrending,
                        trending = cleanTrending
                    )
                    PagedFeedResult(
                        entries = mixed.map { FeedEntry.VideoEntry(it) },
                        nextPage = more.second,
                        hasMore = more.second != null
                    )
                }

                HomeFilter.MIXES -> {
                    val mixesRes = fetchMixesFeed(
                        seeds = emptyList(),
                        countryCode = countryCode,
                        languageCode = languageCode,
                        pageToken = null
                    ).getOrThrow()
                    mixesRes
                }

                HomeFilter.PLAYLISTS -> {
                    val res = searchItemsInternal("official music playlist", YoutubeSearchQueryHandlerFactory.PLAYLISTS, nextPage, 20)
                    val entries = res.first.filterIsInstance<PlaylistInfoItem>()
                        .map { it.toPlaylistModel() }
                        .filter { !it.isMix }
                        .map { FeedEntry.PlaylistEntry(it) }
                    PagedFeedResult(entries = entries, nextPage = res.second, hasMore = res.second != null)
                }

                HomeFilter.PODCASTS -> {
                    if (nextPage == null) {
                        val kiosk = runCatching {
                            fetchKioskItemsInternal("trending_podcasts_episodes", countryCode, languageCode, 20)
                        }.getOrNull()
                        if (kiosk != null && kiosk.first.isNotEmpty()) {
                            val clean = ShortsInnertubeHelper.excludeGenuineShorts(kiosk.first)
                            PagedFeedResult(
                                entries = clean.map { FeedEntry.VideoEntry(it, "Podkast") },
                                nextPage = kiosk.second,
                                hasMore = kiosk.second != null
                            )
                        } else {
                            val search = searchItemsInternal("podcast episode full", YoutubeSearchQueryHandlerFactory.VIDEOS, null, 20)
                            val clean = ShortsInnertubeHelper.excludeGenuineShorts(
                                search.first.filterIsInstance<StreamInfoItem>().map { it.toVideoItem(languageCode = languageCode) }
                            )
                            PagedFeedResult(
                                entries = clean.map { FeedEntry.VideoEntry(it, "Podkast") },
                                nextPage = search.second,
                                hasMore = search.second != null
                            )
                        }
                    } else {
                        val search = searchItemsInternal("podcast episode full", YoutubeSearchQueryHandlerFactory.VIDEOS, nextPage, 20)
                        val clean = ShortsInnertubeHelper.excludeGenuineShorts(
                            search.first.filterIsInstance<StreamInfoItem>().map { it.toVideoItem(languageCode = languageCode) }
                        )
                        PagedFeedResult(
                            entries = clean.map { FeedEntry.VideoEntry(it, "Podkast") },
                            nextPage = search.second,
                            hasMore = search.second != null
                        )
                    }
                }

                HomeFilter.RELEASES -> {
                    val res = searchItemsInternal("official music video new release", YoutubeSearchQueryHandlerFactory.MUSIC_VIDEOS, nextPage, 20)
                    val fallback = if (res.first.isEmpty()) {
                        searchItemsInternal("new official release music", YoutubeSearchQueryHandlerFactory.VIDEOS, nextPage, 20)
                    } else res
                    val clean = ShortsInnertubeHelper.excludeGenuineShorts(
                        fallback.first.filterIsInstance<StreamInfoItem>().map { it.toVideoItem(languageCode = languageCode) }
                    )
                    val entries = clean.map { FeedEntry.VideoEntry(it, "Buraxılış") }
                    PagedFeedResult(entries = entries, nextPage = fallback.second, hasMore = fallback.second != null)
                }

                HomeFilter.POSTS -> {
                    // Extract real active creator channels & recent updates from NewPipeExtractor
                    val channelsRes = searchItemsInternal("Azerbaijan creators vlogs news", YoutubeSearchQueryHandlerFactory.CHANNELS, nextPage, 16)
                    val entries = channelsRes.first.filterIsInstance<ChannelInfoItem>()
                        .map { FeedEntry.ChannelEntry(it.toChannelModel()) }
                    PagedFeedResult(entries = entries, nextPage = channelsRes.second, hasMore = channelsRes.second != null)
                }

                HomeFilter.LIVE -> {
                    val live = runCatching {
                        fetchKioskItemsInternal("live", countryCode, languageCode, 25)
                    }.getOrNull()
                    if (live != null && live.first.isNotEmpty() && nextPage == null) {
                        PagedFeedResult(
                            entries = live.first.map { FeedEntry.VideoEntry(it.copy(isLive = true), "Canlı") },
                            nextPage = live.second,
                            hasMore = live.second != null
                        )
                    } else {
                        val search = searchItemsInternal("live stream now", YoutubeSearchQueryHandlerFactory.VIDEOS, nextPage, 20)
                        PagedFeedResult(
                            entries = search.first.filterIsInstance<StreamInfoItem>()
                                .map { FeedEntry.VideoEntry(it.toVideoItem(languageCode = languageCode), "Canlı") },
                            nextPage = search.second,
                            hasMore = search.second != null
                        )
                    }
                }
            }
            val finalResult = if (result.hasMore && result.nextPage != null && result.nextPageToken.isNullOrBlank()) {
                result.copy(nextPageToken = encodeNewPipePage(result.nextPage))
            } else {
                result
            }
            Result.success(finalResult)
        } catch (e: Exception) {
            Result.failure(Exception(mapErrorMessage(e), e))
        }
    }

    suspend fun fetchCommunityPostsFeed(
        countryCode: String,
        languageCode: String,
        dataApiRepository: YouTubeDataApiRepository
    ): Result<PagedFeedResult> = withContext(Dispatchers.IO) {
        try {
            val candidateChannels = mutableListOf<Pair<String, String>>()
            if (dataApiRepository.isDataApiUsable()) {
                dataApiRepository.fetchTrending(TrendingCategory.NOW, countryCode, forceRefresh = false)
                    .getOrNull()
                    ?.videos
                    ?.forEach { v ->
                        val cid = YouTubeDataApiParser.extractChannelId(v.channelUrl)
                        if (cid.startsWith("UC")) {
                            candidateChannels.add(cid to v.channelName)
                        }
                    }
            }
            if (candidateChannels.isEmpty()) {
                val query = when (countryCode.uppercase()) {
                    "AZ" -> "azerbaycan youtube kanal vlog"
                    "TR" -> "turkiye youtube kanallari"
                    else -> "official creator channel youtube"
                }
                val chItems = runCatching {
                    searchItemsInternal(query, YoutubeSearchQueryHandlerFactory.CHANNELS, null, 10)
                        .first.filterIsInstance<ChannelInfoItem>()
                }.getOrDefault(emptyList())
                chItems.forEach { ch ->
                    val cid = YouTubeDataApiParser.extractChannelId(ch.url)
                    if (cid.startsWith("UC")) candidateChannels.add(cid to ch.name.orEmpty())
                }
            }

            val uniqueIds = candidateChannels.map { it.first }.distinct().take(8)
            val rawPosts = coroutineScope {
                uniqueIds.map { cid ->
                    async {
                        CommunityPostInnertubeHelper.fetchChannelCommunityPosts(cid, countryCode, languageCode)
                    }
                }.awaitAll().flatten()
            }

            // Extract embedded YouTube video IDs from post text + attachments
            val extractedIdByPost = rawPosts.associate { post ->
                val fromText = YouTubeLinkExtractor.extractFirstVideoId(post.text)?.videoId
                val resolvedId = fromText ?: post.attachedVideoId
                post.postId to resolvedId
            }

            val allVideoIds = extractedIdByPost.values.filterNotNull().distinct()
            val metadataById = if (allVideoIds.isNotEmpty() && dataApiRepository.isDataApiUsable()) {
                dataApiRepository.fetchVideoMetadataBatch(allVideoIds).getOrDefault(emptyMap())
            } else {
                emptyMap()
            }

            val posts = rawPosts.map { raw ->
                val vid = extractedIdByPost[raw.postId]
                val linkedVideo = vid?.let { id ->
                    metadataById[id] ?: VideoItem(
                        id = id,
                        url = "https://www.youtube.com/watch?v=$id",
                        title = raw.attachedVideoTitle?.ifBlank { "YouTube Video ($id)" } ?: "Paylaşılan YouTube Videosu ($id)",
                        channelName = raw.authorName,
                        channelUrl = "https://www.youtube.com/channel/${raw.channelId}",
                        channelAvatarUrl = raw.authorAvatarUrl,
                        thumbnailUrl = raw.attachedThumbnailUrl?.takeIf { it.isNotBlank() }
                            ?: "https://i.ytimg.com/vi/$id/hqdefault.jpg",
                        viewCount = -1L,
                        viewCountText = "",
                        uploadDateText = AzFormatters.formatRelativeText(raw.publishedText),
                        durationSeconds = TopicChannelRules.parseDurationSeconds(raw.attachedDurationText.orEmpty()),
                        durationText = raw.attachedDurationText.orEmpty()
                    )
                }
                CommunityPostModel(
                    id = raw.postId,
                    authorName = raw.authorName,
                    authorAvatarUrl = raw.authorAvatarUrl,
                    channelUrl = "https://www.youtube.com/channel/${raw.channelId}",
                    publishedText = AzFormatters.formatRelativeText(raw.publishedText),
                    text = raw.text,
                    extractedVideoId = vid,
                    extractedVideoUrl = vid?.let { "https://www.youtube.com/watch?v=$it" },
                    linkedVideo = linkedVideo
                )
            }

            // Sort posts with extracted/linked YouTube videos first
            val sortedPosts = posts.sortedByDescending { it.linkedVideo != null }
            val entries = sortedPosts.map { FeedEntry.PostEntry(it) }

            Result.success(
                PagedFeedResult(
                    entries = entries,
                    nextPage = null,
                    hasMore = false,
                    statusMessage = if (entries.isEmpty()) "Bu regiondakı kanallardan açıq icma postu tapılmadı." else null,
                    infoNotice = YouTubeDataApiRepository.COMMUNITY_POSTS_API_LIMITATION_AZ
                )
            )
        } catch (e: Exception) {
            Result.failure(Exception(mapErrorMessage(e), e))
        }
    }

    suspend fun fetchGenuineShortsFeed(
        countryCode: String,
        languageCode: String,
        pageToken: String? = null,
        dataApiRepository: YouTubeDataApiRepository? = null,
        seenIds: Set<String> = emptySet()
    ): Result<PagedVideosResult> = withContext(Dispatchers.IO) {
        try {
            val collected = mutableListOf<VideoItem>()
            var nextCursor: String? = null

            val isChannelMode = pageToken?.startsWith("chshorts:") == true
            val isShelfMode = pageToken?.startsWith("shelf:") == true

            if (!isChannelMode && !isShelfMode) {
                val rawContinuation = pageToken?.removePrefix("reel:")?.takeIf { it.isNotBlank() }
                val officialPage = ShortsInnertubeHelper.fetchOfficialShortsFeed(
                    countryCode = countryCode,
                    languageCode = languageCode,
                    continuationToken = rawContinuation,
                    targetCount = 18
                )
                val freshCandidates = officialPage.candidates.filter { it.videoId !in seenIds }
                if (freshCandidates.isNotEmpty()) {
                    val enriched = enrichShortCandidates(
                        candidates = freshCandidates,
                        countryCode = countryCode,
                        languageCode = languageCode,
                        dataApiRepository = dataApiRepository
                    )
                    collected.addAll(enriched)
                }
                if (!officialPage.nextContinuation.isNullOrBlank()) {
                    nextCursor = "reel:${officialPage.nextContinuation}"
                }
            }

            // Supplement or continue via diverse channels' official SHORTS tab / YouTube Shorts search shelf
            if (collected.size < 10) {
                val channelPageIdx = pageToken?.removePrefix("chshorts:")?.toIntOrNull() ?: 0
                val channelShorts = fetchShortsFromDiverseChannels(
                    countryCode = countryCode,
                    languageCode = languageCode,
                    pageOffset = channelPageIdx
                ).filter { it.id !in seenIds && collected.none { existing -> existing.id == it.id } }

                if (channelShorts.isNotEmpty()) {
                    collected.addAll(channelShorts)
                    if (nextCursor == null) {
                        nextCursor = "chshorts:${channelPageIdx + 1}"
                    }
                } else {
                    val shelfToken = pageToken?.removePrefix("shelf:")?.takeIf { it.isNotBlank() }
                    val query = when (countryCode.uppercase()) {
                        "AZ" -> "azerbaycan shorts"
                        "TR" -> "turkiye shorts"
                        else -> "trending shorts"
                    }
                    val shelfPage = ShortsInnertubeHelper.searchOfficialShortsShelf(
                        query = query,
                        countryCode = countryCode,
                        languageCode = languageCode,
                        continuationToken = shelfToken
                    )
                    val freshShelf = shelfPage.candidates.filter { cand ->
                        cand.videoId !in seenIds && collected.none { it.id == cand.videoId }
                    }
                    if (freshShelf.isNotEmpty()) {
                        collected.addAll(
                            enrichShortCandidates(
                                candidates = freshShelf,
                                countryCode = countryCode,
                                languageCode = languageCode,
                                dataApiRepository = dataApiRepository
                            )
                        )
                    }
                    if (nextCursor == null && !shelfPage.nextContinuation.isNullOrBlank()) {
                        nextCursor = "shelf:${shelfPage.nextContinuation}"
                    }
                }
            }

            // Always assign a continuation cursor for channel-tab pagination if FEshorts finished
            if (nextCursor == null && !isChannelMode && collected.isNotEmpty()) {
                nextCursor = "chshorts:0"
            }

            val finalShorts = ShortsEligibilityRules.diversifyByChannel(
                collected.filter { v ->
                    v.id !in seenIds && ShortsEligibilityRules.isEligibleShort(
                        isYouTubeClassifiedShort = true,
                        isLive = v.isLive,
                        durationSeconds = v.durationSeconds,
                        explicitVideoAspectRatio = v.aspectRatio
                    )
                }
            )

            Result.success(
                PagedVideosResult(
                    videos = finalShorts,
                    nextPage = null,
                    hasMore = nextCursor != null && finalShorts.isNotEmpty(),
                    isSupported = finalShorts.isNotEmpty(),
                    nextPageToken = nextCursor
                )
            )
        } catch (e: Exception) {
            Result.failure(Exception(mapErrorMessage(e), e))
        }
    }

    private suspend fun enrichShortCandidates(
        candidates: List<RawShortCandidate>,
        countryCode: String,
        languageCode: String,
        dataApiRepository: YouTubeDataApiRepository?
    ): List<VideoItem> = coroutineScope {
        val ids = candidates.map { it.videoId }.distinct()
        val apiMetadata = if (dataApiRepository != null && dataApiRepository.isDataApiUsable()) {
            dataApiRepository.fetchVideoMetadataBatch(ids).getOrDefault(emptyMap())
        } else {
            emptyMap()
        }

        // Fill any missing titles/channels from oEmbed + reel_item_watch when Data API isn't available
        val missingIds = candidates.filter { cand ->
            val api = apiMetadata[cand.videoId]
            api == null && (cand.title.isBlank() || cand.channelName.isBlank())
        }.map { it.videoId }.distinct().take(16)

        val oembedById = if (missingIds.isNotEmpty()) {
            missingIds.map { vid ->
                async { vid to SearchInnertubeHelper.fetchOembedMeta(vid) }
            }.awaitAll().toMap()
        } else emptyMap()

        val stillMissingForReel = candidates.filter { cand ->
            val api = apiMetadata[cand.videoId]
            val oe = oembedById[cand.videoId]
            api == null && (cand.channelAvatarUrl.isBlank() || (cand.channelName.isBlank() && oe?.authorName.isNullOrBlank()))
        }.map { it.videoId }.distinct().take(10)

        val reelMetaById = if (stillMissingForReel.isNotEmpty()) {
            stillMissingForReel.map { vid ->
                async {
                    vid to ShortsInnertubeHelper.fetchReelItemMetadata(vid, countryCode, languageCode)
                }
            }.awaitAll().toMap()
        } else {
            emptyMap()
        }

        candidates.mapNotNull { cand ->
            val api = apiMetadata[cand.videoId]
            val oe = oembedById[cand.videoId]
            val reelMeta = reelMetaById[cand.videoId]
            val duration = api?.durationSeconds ?: cand.durationSeconds
            val isLive = api?.isLive == true || cand.isLive

            if (!ShortsEligibilityRules.isEligibleShort(
                    isYouTubeClassifiedShort = true,
                    isLive = isLive,
                    durationSeconds = duration,
                    explicitVideoAspectRatio = cand.aspectRatio,
                    publishedTimestampMs = api?.publishedTimestampMs ?: -1L
                )
            ) {
                return@mapNotNull null
            }

            if (api != null) {
                val resolvedTitle = api.title.ifBlank { cand.title.ifBlank { oe?.title.orEmpty() }.ifBlank { "YouTube Shorts" } }
                val resolvedChannel = api.channelName.ifBlank { cand.channelName.ifBlank { oe?.authorName.orEmpty() } }
                api.copy(
                    url = "https://www.youtube.com/shorts/${cand.videoId}",
                    title = resolvedTitle,
                    channelName = resolvedChannel,
                    channelUrl = api.channelUrl.ifBlank { oe?.authorUrl.orEmpty() },
                    channelAvatarUrl = api.channelAvatarUrl.ifBlank { cand.channelAvatarUrl },
                    dislikeCount = api.dislikeCount,
                    isShort = true,
                    aspectRatio = cand.aspectRatio ?: api.aspectRatio,
                    isMusicVideo = MusicVideoClassifier.isReliableMusicVideo(
                        title = resolvedTitle,
                        channelName = resolvedChannel,
                        description = api.shortDescription,
                        isTopicMusic = api.isTopicMusic,
                        isShort = true,
                        isLive = isLive,
                        durationSeconds = api.durationSeconds
                    )
                )
            } else {
                val mergedCand = cand.copy(
                    title = DescriptionParser.unescapeHtml(
                        cand.title.ifBlank { reelMeta?.title.orEmpty() }.ifBlank { oe?.title.orEmpty() }
                    ),
                    channelName = DescriptionParser.unescapeHtml(
                        cand.channelName.ifBlank { reelMeta?.channelName.orEmpty() }.ifBlank { oe?.authorName.orEmpty() }
                    ),
                    channelId = cand.channelId.ifBlank { reelMeta?.channelId.orEmpty() },
                    channelAvatarUrl = cand.channelAvatarUrl.ifBlank { reelMeta?.channelAvatarUrl.orEmpty() },
                    likeCount = if (cand.likeCount > 0) cand.likeCount else (reelMeta?.likeCount ?: -1L),
                    uploadDateText = cand.uploadDateText.ifBlank { reelMeta?.uploadDateText.orEmpty() }
                )
                mergedCand.toVideoItem(languageCode = languageCode).let { item ->
                    val authorUrl = oe?.authorUrl.orEmpty()
                    if (item.channelUrl.isBlank() && authorUrl.isNotBlank()) {
                        item.copy(channelUrl = authorUrl)
                    } else item
                }
            }
        }
    }

    private suspend fun fetchShortsFromDiverseChannels(
        countryCode: String,
        languageCode: String,
        pageOffset: Int
    ): List<VideoItem> = coroutineScope {
        val searchQueries = when (countryCode.uppercase()) {
            "AZ" -> listOf("azerbaycan vlog", "baku creators", "azerbaycan tech komediya")
            "TR" -> listOf("turkiye youtube kanallari", "turkce vlog eglence", "turkce teknoloji")
            else -> listOf("top creators youtube", "science art comedy channels", "sports travel creators")
        }
        val query = searchQueries[pageOffset % searchQueries.size]
        val channels = runCatching {
            searchItemsInternal(query, YoutubeSearchQueryHandlerFactory.CHANNELS, null, 12)
                .first.filterIsInstance<ChannelInfoItem>()
        }.getOrDefault(emptyList())

        val selectedChannels = channels.drop((pageOffset / searchQueries.size) * 4).take(5)
            .ifEmpty { channels.take(5) }

        val perChannel = selectedChannels.map { ch ->
            async {
                runCatching {
                    val info = ChannelInfo.getInfo(youtube, ch.url)
                    val shortsTab = info.tabs.firstOrNull { it.contentFilters.contains(ChannelTabs.SHORTS) }
                        ?: return@runCatching emptyList()
                    ChannelTabInfo.getInfo(youtube, shortsTab).relatedItems
                        .filterIsInstance<StreamInfoItem>()
                        .take(5)
                        .map { item ->
                            item.toVideoItem(forceShort = true, languageCode = languageCode).let { v ->
                                if (v.channelName.isBlank()) v.copy(channelName = info.name.orEmpty()) else v
                            }
                        }
                        .filter {
                            ShortsEligibilityRules.isEligibleShort(
                                isYouTubeClassifiedShort = true,
                                isLive = it.isLive,
                                durationSeconds = it.durationSeconds,
                                explicitVideoAspectRatio = it.aspectRatio
                            )
                        }
                }.getOrDefault(emptyList())
            }
        }.awaitAll().flatten()

        ShortsEligibilityRules.diversifyByChannel(perChannel)
    }

    suspend fun fetchMixesFeed(
        seeds: List<ListeningSeed>,
        countryCode: String,
        languageCode: String,
        pageToken: String? = null
    ): Result<PagedFeedResult> = withContext(Dispatchers.IO) {
        try {
            val pageIndex = pageToken?.removePrefix("mix_page:")?.toIntOrNull() ?: 0
            val mixes = MixInnertubeHelper.fetchPersonalizedMixes(
                seeds = seeds,
                countryCode = countryCode,
                languageCode = languageCode,
                pageIndex = pageIndex
            )
            val nextTok = if (mixes.isNotEmpty() && pageIndex < 5) "mix_page:${pageIndex + 1}" else null
            Result.success(
                PagedFeedResult(
                    entries = mixes.map { FeedEntry.PlaylistEntry(it) },
                    nextPage = null,
                    hasMore = nextTok != null,
                    nextPageToken = nextTok
                )
            )
        } catch (e: Exception) {
            Result.failure(Exception(mapErrorMessage(e), e))
        }
    }

    suspend fun fetchShortsFeed(
        countryCode: String,
        languageCode: String = "az",
        nextPage: Page? = null
    ): Result<PagedVideosResult> = fetchGenuineShortsFeed(
        countryCode = countryCode,
        languageCode = languageCode,
        pageToken = null
    )

    suspend fun fetchMusicHub(
        countryCode: String,
        languageCode: String,
        forceRefresh: Boolean = false
    ): Result<MusicHubData> = withContext(Dispatchers.IO) {
        val cacheKey = "topic_music_${countryCode}_${languageCode}"
        if (!forceRefresh) {
            musicCache.get(cacheKey)?.let {
                if (System.currentTimeMillis() - it.timestampMs < FEED_TTL_MS) {
                    return@withContext Result.success(it.data)
                }
            }
        }

        try {
            val (popularQuery, newReleaseQuery, albumQuery, topicChannelQuery) = when (countryCode.uppercase()) {
                "AZ" -> listOf(
                    "azerbaijan mahnilar",
                    "yeni azerbaycan mahnisi",
                    "azerbaijan music album",
                    "- Topic azerbaijan"
                )
                "TR" -> listOf(
                    "turkce pop hits",
                    "yeni turkce sarkilar",
                    "turkce album music",
                    "- Topic turkiye"
                )
                "RU" -> listOf(
                    "russian pop hits",
                    "новые русские песни",
                    "russian music album",
                    "- Topic russia"
                )
                "UA" -> listOf(
                    "ukrainian hits music",
                    "нові українські пісні",
                    "ukrainian music album",
                    "- Topic ukraine"
                )
                "UZ" -> listOf(
                    "uzbek music hits",
                    "yangi uzbek qo'shiqlar",
                    "uzbek music album",
                    "- Topic uzbekistan"
                )
                "KZ" -> listOf(
                    "kazakh music hits",
                    "qazaqsha ander",
                    "kazakhstan music album",
                    "- Topic kazakhstan"
                )
                "DE" -> listOf(
                    "deutsch pop hits",
                    "neue deutsche musik",
                    "german music album",
                    "- Topic germany"
                )
                "FR" -> listOf(
                    "musique francaise hits",
                    "nouveautes musique francaise",
                    "french music album",
                    "- Topic france"
                )
                "ES", "MX", "AR", "CO" -> listOf(
                    "musica latina hits",
                    "estrenos musica",
                    "latin music album",
                    "- Topic music"
                )
                "SA", "AE", "EG" -> listOf(
                    "arabic music hits",
                    "اغاني عربية جديدة",
                    "arabic music album",
                    "- Topic arabic"
                )
                else -> {
                    val countryObj = com.example.data.model.SupportedCountries.byCode(countryCode)
                    val countryEn = java.util.Locale("", countryObj.code).getDisplayCountry(java.util.Locale.ENGLISH).takeIf { it.isNotBlank() } ?: countryObj.nameAz
                    listOf(
                        "$countryEn top music hits",
                        "$countryEn new music release",
                        "$countryEn official music album",
                        "- Topic $countryEn"
                    )
                }
            }

            // 1. Fetch official YouTube Music songs (WEB_REMIX gives exact Title + Artist UC ID + Album Name + Duration)
            val rawPopular = YtmRemixSearchHelper.searchSongs(popularQuery, countryCode, languageCode)
            val rawNew = YtmRemixSearchHelper.searchSongs(newReleaseQuery, countryCode, languageCode)

            val allRawSongs = (rawPopular + rawNew).distinctBy { it.videoId }
            val uniqueChannelIds = allRawSongs.mapNotNull { it.artistChannelId }.distinct().take(24)

            // Strictly verify each candidate channel via ChannelInfo ("- Topic" or "Auto-generated by YouTube")
            val verifiedChannelMap = coroutineScope {
                uniqueChannelIds.map { cid ->
                    async {
                        val url = "https://www.youtube.com/channel/$cid"
                        cid to verifyTopicChannel(url)
                    }
                }.awaitAll().toMap()
            }

            fun RawYtmSong.toVerifiedTopicVideo(): VideoItem? {
                val cid = artistChannelId ?: return null
                val check = verifiedChannelMap[cid] ?: return null
                if (!check.isTopic) return null
                val cleanArtist = artistName.ifBlank { TopicChannelRules.formatArtistName(check.rawChannelName) }
                return VideoItem(
                    id = videoId,
                    url = "https://www.youtube.com/watch?v=$videoId",
                    title = title,
                    channelName = cleanArtist,
                    channelUrl = "https://www.youtube.com/channel/$cid",
                    channelAvatarUrl = check.avatarUrl,
                    thumbnailUrl = thumbnailUrl,
                    viewCount = -1L,
                    viewCountText = albumName.ifBlank { "YouTube Music" },
                    uploadDateText = "",
                    durationSeconds = durationSeconds,
                    durationText = durationText,
                    isShort = false,
                    isLive = false,
                    isVerified = true,
                    albumName = albumName,
                    isTopicMusic = true
                )
            }

            val popularTopicSongs = rawPopular.mapNotNull { it.toVerifiedTopicVideo() }.distinctBy { it.id }
            val newTopicSongs = rawNew.mapNotNull { it.toVerifiedTopicVideo() }.distinctBy { it.id }

            // 2. Official Album & Single Releases (only OLAK5uy_ playlists from MUSIC_ALBUMS)
            val officialAlbums = runCatching {
                searchItemsInternal(
                    albumQuery,
                    YoutubeSearchQueryHandlerFactory.MUSIC_ALBUMS,
                    null,
                    14
                ).first.filterIsInstance<PlaylistInfoItem>()
                    .map { it.toPlaylistModel() }
                    .filter { TopicChannelRules.isOfficialAlbumPlaylist(it.url) }
            }.getOrDefault(emptyList())

            // Extract verified Topic tracks from the top official OLAK5uy_ album/single releases
            val albumReleaseTracks = coroutineScope {
                officialAlbums.take(4).map { albumPl ->
                    async {
                        runCatching {
                            val info = PlaylistInfo.getInfo(youtube, albumPl.url)
                            val cleanAlbumTitle = TopicChannelRules.cleanAlbumTitle(info.name.orEmpty())
                            info.relatedItems.take(5).mapNotNull { item ->
                                val uploaderName = item.uploaderName.orEmpty()
                                val uploaderUrl = item.uploaderUrl.orEmpty()
                                val isTopic = TopicChannelRules.isTopicChannel(uploaderName) ||
                                    (uploaderUrl.isNotBlank() && verifyTopicChannel(uploaderUrl).isTopic)
                                if (!isTopic) return@mapNotNull null

                                val video = item.toVideoItem(languageCode = languageCode)
                                video.copy(
                                    channelName = TopicChannelRules.formatArtistName(
                                        uploaderName.ifBlank { video.channelName }
                                    ),
                                    albumName = cleanAlbumTitle,
                                    isTopicMusic = true,
                                    isVerified = true
                                )
                            }
                        }.getOrDefault(emptyList())
                    }
                }.awaitAll().flatten().distinctBy { it.id }
            }

            // 3. Verified Artist - Topic Channels only (strict filtering)
            val candidateChannels = runCatching {
                searchItemsInternal(
                    topicChannelQuery,
                    YoutubeSearchQueryHandlerFactory.CHANNELS,
                    null,
                    18
                ).first.filterIsInstance<ChannelInfoItem>().map { it.toChannelModel() }
            }.getOrDefault(emptyList())

            val verifiedTopicChannels = candidateChannels
                .filter { TopicChannelRules.isTopicChannel(it.name, it.description) }
                .distinctBy { it.url }

            val combinedPopular = popularTopicSongs.ifEmpty { albumReleaseTracks }
            val combinedNew = (newTopicSongs + albumReleaseTracks)
                .distinctBy { it.id }
                .filter { track -> combinedPopular.none { it.id == track.id } }
                .ifEmpty { albumReleaseTracks }

            val hub = MusicHubData(
                musicVideos = albumReleaseTracks,
                newSongs = combinedNew.take(15),
                popularSongs = combinedPopular.take(15),
                playlists = officialAlbums,
                officialClips = emptyList(),
                musicChannels = verifiedTopicChannels
            )
            Log.d(
                TAG_MUSIC,
                "Topic MusicHub loaded: popular=${hub.popularSongs.size}, new=${hub.newSongs.size}, albumTracks=${hub.musicVideos.size}, albums=${hub.playlists.size}, topicChannels=${hub.musicChannels.size}"
            )
            musicCache.put(cacheKey, CachedValue(hub, System.currentTimeMillis()))
            Result.success(hub)
        } catch (e: Exception) {
            Result.failure(Exception(mapErrorMessage(e), e))
        }
    }

    suspend fun search(
        query: String,
        filter: SearchFilter,
        nextPage: Page? = null,
        countryCode: String = "AZ",
        languageCode: String = "az"
    ): Result<PagedFeedResult> = withContext(Dispatchers.IO) {
        if (query.isBlank()) {
            return@withContext Result.success(PagedFeedResult(emptyList(), null, false))
        }
        try {
            val trimmedQuery = query.trim()
            val contentFilter = when (filter) {
                SearchFilter.ALL -> YoutubeSearchQueryHandlerFactory.ALL
                SearchFilter.VIDEOS -> YoutubeSearchQueryHandlerFactory.VIDEOS
                SearchFilter.SHORTS -> YoutubeSearchQueryHandlerFactory.VIDEOS
                SearchFilter.CHANNELS -> YoutubeSearchQueryHandlerFactory.CHANNELS
                SearchFilter.MUSIC -> YoutubeSearchQueryHandlerFactory.MUSIC_SONGS
                SearchFilter.PLAYLISTS -> YoutubeSearchQueryHandlerFactory.PLAYLISTS
                SearchFilter.PODCASTS -> YoutubeSearchQueryHandlerFactory.VIDEOS
            }
            val effectiveQuery = when (filter) {
                SearchFilter.PODCASTS -> "$trimmedQuery podcast"
                else -> trimmedQuery
            }

            val shelfCandidates = if ((filter == SearchFilter.SHORTS || filter == SearchFilter.ALL) && nextPage == null) {
                runCatching {
                    ShortsInnertubeHelper.searchOfficialShortsShelf(
                        query = trimmedQuery,
                        countryCode = countryCode,
                        languageCode = languageCode
                    ).candidates
                }.getOrDefault(emptyList())
            } else emptyList()

            val (items, returnedNextPage, hasMore) = countryMutex.withLock {
                val targetCountry = ContentCountry(countryCode)
                val targetLocalization = Localization("en", countryCode)
                val qh = youtube.getSearchQHFactory().fromQuery(effectiveQuery, listOf(contentFilter), "")
                if (nextPage == null) {
                    val extractor = youtube.getSearchExtractor(qh)
                    extractor.forceContentCountry(targetCountry)
                    extractor.forceLocalization(targetLocalization)
                    val info = SearchInfo.getInfo(extractor)
                    Triple(info.relatedItems, info.nextPage, info.hasNextPage())
                } else {
                    val more = SearchInfo.getMoreItems(youtube, qh, nextPage)
                    Triple(more.items, more.nextPage, more.hasNextPage())
                }
            }

            val rawVideos = items.filterIsInstance<StreamInfoItem>().map { it.toVideoItem(languageCode = languageCode) }
            val shortCandidateIds = rawVideos
                .filter { !it.isLive && it.durationSeconds in 1L..ShortsEligibilityRules.MAX_SHORTS_DURATION_SECONDS }
                .map { it.id }
            val verifiedShortIds = if (shortCandidateIds.isNotEmpty()) {
                ShortsInnertubeHelper.verifyShortVideoIds(videoIds = shortCandidateIds)
            } else emptySet()

            val videoById = rawVideos.associate { video ->
                val isVerifiedShort = video.isShort ||
                    video.url.contains("/shorts/", ignoreCase = true) ||
                    (video.id in verifiedShortIds &&
                        ShortsEligibilityRules.isEligibleShort(
                            isYouTubeClassifiedShort = true,
                            isLive = video.isLive,
                            durationSeconds = video.durationSeconds,
                            explicitVideoAspectRatio = video.aspectRatio,
                            publishedTimestampMs = video.publishedTimestampMs
                        ))
                val updated = if (isVerifiedShort) {
                    video.copy(isShort = true, url = "https://www.youtube.com/shorts/${video.id}")
                } else video
                video.id to updated
            }

            if (filter == SearchFilter.SHORTS) {
                val enrichedShelf = if (shelfCandidates.isNotEmpty()) {
                    enrichShortCandidates(
                        candidates = shelfCandidates,
                        countryCode = countryCode,
                        languageCode = languageCode,
                        dataApiRepository = null
                    )
                } else emptyList()

                val npShorts = videoById.values.filter {
                    ShortsEligibilityRules.isShortVideo(it) &&
                        ShortsEligibilityRules.isEligibleShort(
                            isYouTubeClassifiedShort = true,
                            isLive = it.isLive,
                            durationSeconds = it.durationSeconds,
                            explicitVideoAspectRatio = it.aspectRatio,
                            publishedTimestampMs = it.publishedTimestampMs
                        )
                }

                val mergedShorts = (enrichedShelf + npShorts).distinctBy { it.id }
                val nextTok = if (hasMore && returnedNextPage != null) encodeNewPipePage(returnedNextPage) else null
                return@withContext Result.success(
                    PagedFeedResult(
                        entries = mergedShorts.map { FeedEntry.VideoEntry(it) },
                        nextPage = returnedNextPage,
                        hasMore = hasMore && returnedNextPage != null,
                        nextPageToken = nextTok
                    )
                )
            }

            val mappedVideos = items.filterIsInstance<StreamInfoItem>().mapNotNull { item ->
                videoById[AzFormatters.extractVideoId(item.url)] ?: item.toVideoItem(languageCode = languageCode)
            }
            val playlists = items.filterIsInstance<PlaylistInfoItem>().map { FeedEntry.PlaylistEntry(it.toPlaylistModel()) }
            val channels = items.filterIsInstance<ChannelInfoItem>().map { FeedEntry.ChannelEntry(it.toChannelModel()) }

            val mapped = when (filter) {
                SearchFilter.ALL -> {
                    val inlineShorts = mappedVideos.filter { ShortsEligibilityRules.isShortVideo(it) }
                    val regularVideos = mappedVideos.filterNot { ShortsEligibilityRules.isShortVideo(it) }
                    val extraShelf = if (nextPage == null && inlineShorts.size < 2 && shelfCandidates.isNotEmpty()) {
                        val missingCandidates = shelfCandidates
                            .filter { cand -> inlineShorts.none { it.id == cand.videoId } }
                            .take(4)
                        enrichShortCandidates(
                            candidates = missingCandidates,
                            countryCode = countryCode,
                            languageCode = languageCode,
                            dataApiRepository = null
                        )
                    } else emptyList()
                    val combinedShorts = (inlineShorts + extraShelf).distinctBy { it.id }.take(4)

                    buildList<FeedEntry> {
                        channels.forEach { add(it) }
                        regularVideos.forEach { add(FeedEntry.VideoEntry(it)) }
                        addAll(playlists)
                        if (combinedShorts.isNotEmpty()) {
                            val insertIdx = minOf(2, size)
                            add(
                                insertIdx,
                                FeedEntry.ShortsShelfEntry(
                                    shorts = combinedShorts,
                                    shelfKey = "np_search_shorts_${nextPage?.url.orEmpty()}"
                                )
                            )
                        }
                    }
                }
                SearchFilter.VIDEOS -> {
                    mappedVideos
                        .filterNot { ShortsEligibilityRules.isShortVideo(it) }
                        .map { FeedEntry.VideoEntry(it) }
                }
                else -> {
                    buildList<FeedEntry> {
                        mappedVideos.forEach { add(FeedEntry.VideoEntry(it)) }
                        addAll(playlists)
                        addAll(channels)
                    }
                }
            }

            val nextTok = if (hasMore && returnedNextPage != null) encodeNewPipePage(returnedNextPage) else null
            Result.success(
                PagedFeedResult(
                    entries = mapped,
                    nextPage = returnedNextPage,
                    hasMore = hasMore && returnedNextPage != null,
                    nextPageToken = nextTok
                )
            )
        } catch (e: Exception) {
            Result.failure(Exception(mapErrorMessage(e), e))
        }
    }

    suspend fun extractStream(
        videoUrlOrId: String,
        bypassCache: Boolean = false,
        languageCode: String = "az"
    ): Result<StreamPlaybackData> = withContext(Dispatchers.IO) {
        val videoId = AzFormatters.extractVideoId(videoUrlOrId)
        val videoUrl = if (videoUrlOrId.startsWith("http://", ignoreCase = true) ||
            videoUrlOrId.startsWith("https://", ignoreCase = true)
        ) {
            videoUrlOrId
        } else {
            "https://www.youtube.com/watch?v=$videoId"
        }

        if (!bypassCache) {
            val cached = streamCache.get(videoId)
            if (cached != null && System.currentTimeMillis() - cached.timestampMs < STREAM_TTL_MS) {
                return@withContext Result.success(cached.data)
            }
        }

        var partialMetadata: StreamPlaybackData? = null
        var primaryError: Exception? = null

        try {
            val info = StreamInfo.getInfo(youtube, videoUrl)
            val muxed = info.videoStreams
                .filter { it.isUrl && it.content.isNotBlank() }
                .map { stream ->
                    VideoStreamOption(
                        url = stream.content,
                        qualityLabel = stream.resolution.ifBlank { stream.quality ?: "${stream.height}p" },
                        resolution = stream.resolution.orEmpty(),
                        height = stream.height,
                        width = stream.width,
                        fps = stream.fps,
                        formatName = stream.format?.name ?: "MP4",
                        codec = stream.codec.orEmpty(),
                        bitrate = stream.bitrate,
                        isVideoOnly = false,
                        contentLengthBytes = stream.itagItem?.contentLength ?: -1L,
                        mimeType = stream.format?.mimeType.orEmpty(),
                        itag = stream.itag
                    )
                }
                .sortedByDescending { it.height }

            val videoOnly = info.videoOnlyStreams
                .filter { it.isUrl && it.content.isNotBlank() }
                .map { stream ->
                    VideoStreamOption(
                        url = stream.content,
                        qualityLabel = stream.resolution.ifBlank { stream.quality ?: "${stream.height}p" },
                        resolution = stream.resolution.orEmpty(),
                        height = stream.height,
                        width = stream.width,
                        fps = stream.fps,
                        formatName = stream.format?.name ?: "WEBM",
                        codec = stream.codec.orEmpty(),
                        bitrate = stream.bitrate,
                        isVideoOnly = true,
                        contentLengthBytes = stream.itagItem?.contentLength ?: -1L,
                        mimeType = stream.format?.mimeType.orEmpty(),
                        itag = stream.itag
                    )
                }
                .sortedWith(compareByDescending<VideoStreamOption> { it.height }.thenByDescending { it.bitrate })

            val audio = info.audioStreams
                .filter { it.isUrl && it.content.isNotBlank() }
                .map { stream ->
                    AudioStreamOption(
                        url = stream.content,
                        qualityLabel = stream.quality ?: "${stream.averageBitrate} kbps",
                        formatName = stream.format?.name ?: "M4A",
                        codec = stream.codec.orEmpty(),
                        averageBitrate = stream.averageBitrate,
                        contentLengthBytes = stream.itagItem?.contentLength ?: -1L,
                        mimeType = stream.format?.mimeType.orEmpty(),
                        itag = stream.itag
                    )
                }
                .sortedByDescending { it.averageBitrate }

            val rawRelated = info.relatedItems
                .filterIsInstance<StreamInfoItem>()
                .map { it.toVideoItem(languageCode = languageCode) }
            val relatedShortCandidateIds = rawRelated
                .filter { !it.isLive && it.durationSeconds in 1L..ShortsEligibilityRules.MAX_SHORTS_DURATION_SECONDS }
                .map { it.id }
            val verifiedRelatedShorts = if (relatedShortCandidateIds.isNotEmpty()) {
                ShortsInnertubeHelper.verifyShortVideoIds(videoIds = relatedShortCandidateIds)
            } else emptySet()
            val related = rawRelated.map { rel ->
                if ((rel.isShort || rel.id in verifiedRelatedShorts) &&
                    ShortsEligibilityRules.isEligibleShort(
                        isYouTubeClassifiedShort = true,
                        isLive = rel.isLive,
                        durationSeconds = rel.durationSeconds,
                        explicitVideoAspectRatio = rel.aspectRatio,
                        publishedTimestampMs = rel.publishedTimestampMs
                    )
                ) {
                    rel.copy(isShort = true, url = "https://www.youtube.com/shorts/${rel.id}")
                } else rel
            }

            val hls = info.hlsUrl.takeIf { !it.isNullOrBlank() }
            val dash = info.dashMpdUrl.takeIf { !it.isNullOrBlank() }
            val subtitles = runCatching {
                info.subtitles
                    .filter { it.isUrl && it.content.isNotBlank() }
                    .map { sub ->
                        val rawUrl = sub.content
                        val suffix = sub.format?.suffix?.lowercase().orEmpty()
                        val mime = when (suffix) {
                            "vtt" -> "text/vtt"
                            "ttml" -> "application/ttml+xml"
                            "srt" -> "application/x-subrip"
                            else -> sub.format?.mimeType?.takeIf {
                                it == "text/vtt" || it == "application/ttml+xml" || it == "application/x-subrip"
                            } ?: "text/vtt"
                        }
                        val finalUrl = if (mime == "text/vtt" && !rawUrl.contains("fmt=")) {
                            if (rawUrl.contains("?")) "$rawUrl&fmt=vtt" else "$rawUrl?fmt=vtt"
                        } else rawUrl
                        val lang = sub.languageTag.orEmpty().ifBlank { "und" }
                        val name = sub.displayLanguageName.orEmpty().ifBlank { lang.uppercase() }
                        com.example.data.model.SubtitleTrackOption(
                            id = "${lang}_${sub.isAutoGenerated}",
                            url = finalUrl,
                            languageCode = lang,
                            displayName = if (sub.isAutoGenerated) "$name (Avtomatik)" else name,
                            mimeType = mime,
                            isAutoGenerated = sub.isAutoGenerated
                        )
                    }
                    .distinctBy { it.id }
            }.getOrDefault(emptyList())

            val rawDescription = runCatching { info.description?.content() }.getOrNull().orEmpty()
            val cleanedDescription = com.example.data.model.DescriptionParser.cleanDescriptionHtml(rawDescription)
            val uploadOffsetDateTime = runCatching { info.uploadDate?.offsetDateTime() }.getOrNull()
            val publishedEpochMs = runCatching { uploadOffsetDateTime?.toInstant()?.toEpochMilli() }
                .getOrNull() ?: -1L
            val newPipeHasExactTime = runCatching {
                val dateWrapper = info.uploadDate
                dateWrapper != null &&
                    !dateWrapper.isApproximation &&
                    uploadOffsetDateTime != null &&
                    (uploadOffsetDateTime.hour != 0 || uploadOffsetDateTime.minute != 0 || uploadOffsetDateTime.second != 0)
            }.getOrDefault(false)
            val playback = StreamPlaybackData(
                videoId = videoId,
                url = info.url.ifBlank { videoUrl },
                title = info.name.orEmpty(),
                description = cleanedDescription,
                channelName = info.uploaderName.orEmpty(),
                channelUrl = info.uploaderUrl.orEmpty(),
                channelAvatarUrl = info.uploaderAvatars.bestUrl(),
                isChannelVerified = info.isUploaderVerified,
                subscriberCount = info.uploaderSubscriberCount,
                viewCount = info.viewCount,
                likeCount = info.likeCount,
                dislikeCount = info.dislikeCount,
                uploadDateText = publishedEpochMs
                    .takeIf { it > 0L }
                    ?.let { AzFormatters.formatRelativeDateFromEpoch(it) }
                    ?: AzFormatters.formatRelativeText(info.textualUploadDate),
                publishedTimestampMs = publishedEpochMs,
                hasExactPublishTime = newPipeHasExactTime,
                durationSeconds = info.duration,
                thumbnailUrl = info.thumbnails.bestUrl(),
                isLive = info.streamType == StreamType.LIVE_STREAM || info.streamType == StreamType.AUDIO_LIVE_STREAM,
                isShort = info.isShortFormContent,
                muxedStreams = muxed,
                videoOnlyStreams = videoOnly,
                audioStreams = audio,
                hlsUrl = hls,
                dashMpdUrl = dash,
                relatedVideos = related,
                subtitles = subtitles
            )

            Log.d(
                TAG_STREAM,
                "NewPipe StreamInfo $videoId: muxed=${muxed.size}, vOnly=${videoOnly.size}, audio=${audio.size}, hls=${hls != null}, dash=${dash != null}"
            )

            val hasPlayable = muxed.isNotEmpty() ||
                (videoOnly.isNotEmpty() && audio.isNotEmpty()) ||
                hls != null ||
                dash != null

            if (hasPlayable) {
                streamCache.put(videoId, CachedValue(playback, System.currentTimeMillis()))
                return@withContext Result.success(playback)
            }

            partialMetadata = playback
            Log.w(TAG_STREAM, "NewPipe StreamInfo returned 0 playable streams for $videoId; trying fallback clients")
        } catch (e: Exception) {
            primaryError = e
            Log.w(TAG_STREAM, "NewPipe StreamInfo failed for $videoId: ${e.javaClass.simpleName}: ${e.message}")
        }

        // Multi-client InnerTube fallback (ANDROID_VR, IOS, ANDROID, TVHTML5_SIMPLY_EMBEDDED_PLAYER)
        val activeCountry = runCatching { NewPipe.getPreferredContentCountry()?.countryCode }.getOrNull().orEmpty().ifBlank { "AZ" }
        val activeLang = runCatching { NewPipe.getPreferredLocalization()?.languageCode }.getOrNull().orEmpty().ifBlank { "az" }
        val fallback = StreamClientHelper.fetchPlayerStreamsFallback(
            videoId = videoId,
            videoUrl = videoUrl,
            existingMetadata = partialMetadata,
            countryCode = activeCountry,
            languageCode = activeLang
        )
        if (fallback.data != null) {
            streamCache.put(videoId, CachedValue(fallback.data, System.currentTimeMillis()))
            return@withContext Result.success(fallback.data)
        }

        val err = primaryError ?: Exception(fallback.lastReason ?: "Stream tapılmadı")
        val msg = if (fallback.sawBotCheck || StreamClientHelper.isBotBlockedException(err)) {
            BOT_BLOCKED_MESSAGE_AZ
        } else {
            mapErrorMessage(err)
        }
        Log.e(TAG_STREAM, "All stream clients failed for $videoId: $msg")
        Result.failure(Exception(msg, err))
    }

    suspend fun reExtractWithClientFallback(
        videoUrlOrId: String,
        existingMetadata: StreamPlaybackData? = null
    ): Result<StreamPlaybackData> = withContext(Dispatchers.IO) {
        val videoId = AzFormatters.extractVideoId(videoUrlOrId)
        val videoUrl = if (videoUrlOrId.startsWith("http://", ignoreCase = true) ||
            videoUrlOrId.startsWith("https://", ignoreCase = true)
        ) {
            videoUrlOrId
        } else {
            "https://www.youtube.com/watch?v=$videoId"
        }
        streamCache.remove(videoId)

        val activeCountry = runCatching { NewPipe.getPreferredContentCountry()?.countryCode }.getOrNull().orEmpty().ifBlank { "AZ" }
        val activeLang = runCatching { NewPipe.getPreferredLocalization()?.languageCode }.getOrNull().orEmpty().ifBlank { "az" }
        val fallback = StreamClientHelper.fetchPlayerStreamsFallback(
            videoId = videoId,
            videoUrl = videoUrl,
            existingMetadata = existingMetadata,
            countryCode = activeCountry,
            languageCode = activeLang
        )
        if (fallback.data != null) {
            streamCache.put(videoId, CachedValue(fallback.data, System.currentTimeMillis()))
            return@withContext Result.success(fallback.data)
        }
        val errMsg = if (fallback.sawBotCheck) {
            BOT_BLOCKED_MESSAGE_AZ
        } else {
            fallback.lastReason ?: "Ehtiyat video stream tapılmadı."
        }
        Result.failure(Exception(errMsg))
    }

    private fun verifyTopicChannel(channelUrl: String): VerifiedTopicInfo {
        topicChannelCache.get(channelUrl)?.let { return it }
        val resolved = runCatching {
            val info = ChannelInfo.getInfo(youtube, channelUrl)
            val name = info.name.orEmpty()
            val desc = info.description.orEmpty()
            val isTopic = TopicChannelRules.isTopicChannel(name, desc)
            VerifiedTopicInfo(
                isTopic = isTopic,
                rawChannelName = name,
                avatarUrl = info.avatars.bestUrl(),
                subscriberCount = info.subscriberCount,
                description = desc
            )
        }.getOrElse {
            VerifiedTopicInfo(
                isTopic = false,
                rawChannelName = "",
                avatarUrl = "",
                subscriberCount = -1L,
                description = ""
            )
        }
        topicChannelCache.put(channelUrl, resolved)
        return resolved
    }

    suspend fun fetchComments(
        videoUrl: String,
        nextPage: Page? = null
    ): Result<PagedCommentsResult> = withContext(Dispatchers.IO) {
        try {
            if (nextPage == null) {
                val info = CommentsInfo.getInfo(youtube, videoUrl)
                val nextTok = if (info.hasNextPage() && info.nextPage != null) encodeNewPipePage(info.nextPage) else null
                Result.success(
                    PagedCommentsResult(
                        comments = info.relatedItems.map { it.toCommentModel() },
                        nextPage = info.nextPage,
                        hasMore = info.hasNextPage(),
                        commentsDisabled = info.isCommentsDisabled,
                        nextPageToken = nextTok
                    )
                )
            } else {
                val page = CommentsInfo.getMoreItems(youtube, videoUrl, nextPage)
                val nextTok = if (page.hasNextPage() && page.nextPage != null) encodeNewPipePage(page.nextPage) else null
                Result.success(
                    PagedCommentsResult(
                        comments = page.items.map { it.toCommentModel() },
                        nextPage = page.nextPage,
                        hasMore = page.hasNextPage(),
                        commentsDisabled = false,
                        nextPageToken = nextTok
                    )
                )
            }
        } catch (e: Exception) {
            Result.failure(Exception(mapErrorMessage(e), e))
        }
    }

    suspend fun fetchCommentReplies(
        videoUrl: String,
        repliesToken: String
    ): Result<PagedCommentsResult> = withContext(Dispatchers.IO) {
        try {
            val page = commentRepliesPageCache.get(repliesToken)
                ?: return@withContext Result.success(PagedCommentsResult(emptyList(), null, false))
            val result = CommentsInfo.getMoreItems(youtube, videoUrl, page)
            val nextTok = if (result.hasNextPage() && result.nextPage != null) {
                val nextKey = "np_rep_${repliesToken.substringAfter("np_rep_")}_${System.nanoTime()}"
                commentRepliesPageCache.put(nextKey, result.nextPage)
                nextKey
            } else null
            Result.success(
                PagedCommentsResult(
                    comments = result.items.map { it.toCommentModel() },
                    nextPage = result.nextPage,
                    hasMore = nextTok != null,
                    commentsDisabled = false,
                    nextPageToken = nextTok
                )
            )
        } catch (e: Exception) {
            Result.failure(Exception(mapErrorMessage(e), e))
        }
    }

    suspend fun fetchPlaylistDetails(
        playlistUrl: String,
        countryCode: String = "AZ",
        languageCode: String = "az",
        nextPage: Page? = null
    ): Result<PlaylistDetailsData> = withContext(Dispatchers.IO) {
        try {
            val extractedId = YouTubeDataApiParser.extractPlaylistId(playlistUrl)
            if (nextPage == null && MixInnertubeHelper.isRealMixPlaylistId(extractedId)) {
                MixInnertubeHelper.fetchMixPlaylistDetails(
                    playlistUrlOrId = playlistUrl,
                    countryCode = countryCode,
                    languageCode = languageCode
                )?.let { return@withContext Result.success(it) }
            }
            if (nextPage != null) {
                val more = PlaylistInfo.getMoreItems(youtube, playlistUrl, nextPage)
                return@withContext Result.success(
                    PlaylistDetailsData(
                        url = playlistUrl,
                        title = "",
                        uploaderName = "",
                        thumbnailUrl = "",
                        streamCount = -1L,
                        videos = more.items.map { it.toVideoItem(languageCode = languageCode) },
                        nextPage = more.nextPage
                    )
                )
            }
            val info = PlaylistInfo.getInfo(youtube, playlistUrl)
            Result.success(
                PlaylistDetailsData(
                    url = info.url,
                    title = info.name.orEmpty(),
                    uploaderName = info.uploaderName.orEmpty(),
                    thumbnailUrl = info.thumbnails.bestUrl(),
                    streamCount = info.streamCount,
                    videos = info.relatedItems.map { it.toVideoItem(languageCode = languageCode) },
                    nextPage = info.nextPage
                )
            )
        } catch (e: Exception) {
            Result.failure(Exception(mapErrorMessage(e), e))
        }
    }

    suspend fun fetchChannelDetails(
        channelUrl: String,
        languageCode: String = "az"
    ): Result<ChannelDetailsData> = withContext(Dispatchers.IO) {
        try {
            val info = ChannelInfo.getInfo(youtube, channelUrl)
            val videosTab = info.tabs.firstOrNull { it.contentFilters.contains(ChannelTabs.VIDEOS) }
                ?: info.tabs.firstOrNull()
            val shortsTab = info.tabs.firstOrNull { it.contentFilters.contains(ChannelTabs.SHORTS) }

            val videos = if (videosTab != null) {
                runCatching {
                    ChannelTabInfo.getInfo(youtube, videosTab).relatedItems
                        .filterIsInstance<StreamInfoItem>()
                        .map { it.toVideoItem(languageCode = languageCode) }
                }.getOrDefault(emptyList())
            } else emptyList()

            val shorts = if (shortsTab != null) {
                runCatching {
                    ChannelTabInfo.getInfo(youtube, shortsTab).relatedItems
                        .filterIsInstance<StreamInfoItem>()
                        .map { it.toVideoItem(forceShort = true, languageCode = languageCode) }
                }.getOrDefault(emptyList())
            } else emptyList()

            Result.success(
                ChannelDetailsData(
                    url = info.url,
                    name = info.name.orEmpty(),
                    avatarUrl = info.avatars.bestUrl(),
                    bannerUrl = info.banners.bestUrl(),
                    subscriberCount = info.subscriberCount,
                    description = info.description.orEmpty(),
                    isVerified = info.isVerified,
                    videos = videos,
                    shorts = shorts
                )
            )
        } catch (e: Exception) {
            Result.failure(Exception(mapErrorMessage(e), e))
        }
    }

    suspend fun fetchChannelTabVideosPage(
        channelUrl: String,
        tabType: ChannelTabType,
        nextPage: Page? = null,
        languageCode: String = "az"
    ): PagedVideosResult = withContext(Dispatchers.IO) {
        runCatching {
            val cacheKey = "${channelUrl}_${tabType.name}"
            var tabHandler = channelTabHandlerCache.get(cacheKey)
            if (tabHandler == null) {
                val info = ChannelInfo.getInfo(youtube, channelUrl)
                val targetFilter = when (tabType) {
                    ChannelTabType.SHORTS -> ChannelTabs.SHORTS
                    ChannelTabType.LIVE -> ChannelTabs.LIVESTREAMS
                    else -> ChannelTabs.VIDEOS
                }
                tabHandler = info.tabs.firstOrNull { it.contentFilters.contains(targetFilter) }
                    ?: if (tabType == ChannelTabType.VIDEOS) info.tabs.firstOrNull() else null
                if (tabHandler != null) {
                    channelTabHandlerCache.put(cacheKey, tabHandler)
                }
            }
            val resolvedHandler = tabHandler
                ?: return@runCatching PagedVideosResult(emptyList(), null, false)

            val forceShort = tabType == ChannelTabType.SHORTS
            if (nextPage == null) {
                val tabInfo = ChannelTabInfo.getInfo(youtube, resolvedHandler)
                val videos = tabInfo.relatedItems
                    .filterIsInstance<StreamInfoItem>()
                    .map { it.toVideoItem(forceShort = forceShort, languageCode = languageCode) }
                PagedVideosResult(
                    videos = videos,
                    nextPage = tabInfo.nextPage,
                    hasMore = tabInfo.hasNextPage() && tabInfo.nextPage != null
                )
            } else {
                val more = ChannelTabInfo.getMoreItems(youtube, resolvedHandler, nextPage)
                val videos = more.items
                    .filterIsInstance<StreamInfoItem>()
                    .map { it.toVideoItem(forceShort = forceShort, languageCode = languageCode) }
                PagedVideosResult(
                    videos = videos,
                    nextPage = more.nextPage,
                    hasMore = more.hasNextPage() && more.nextPage != null
                )
            }
        }.getOrDefault(PagedVideosResult(emptyList(), null, false))
    }

    private suspend fun fetchKioskItemsInternal(
        kioskId: String,
        countryCode: String,
        languageCode: String,
        limit: Int
    ): Pair<List<VideoItem>, Page?> = countryMutex.withLock {
        val targetCountry = ContentCountry(countryCode)
        val targetLocalization = Localization("en", countryCode)
        val kioskList = youtube.getKioskList()
        kioskList.forceContentCountry(targetCountry)
        kioskList.forceLocalization(targetLocalization)
        val extractor = kioskList.getExtractorById(kioskId, null)
        extractor.forceContentCountry(targetCountry)
        extractor.forceLocalization(targetLocalization)
        val info = KioskInfo.getInfo(extractor)
        info.relatedItems.take(limit).map { it.toVideoItem(languageCode = languageCode) } to info.nextPage
    }

    private fun searchItemsInternal(
        query: String,
        filter: String,
        page: Page?,
        limit: Int
    ): Pair<List<InfoItem>, Page?> {
        val qh = youtube.getSearchQHFactory().fromQuery(query, listOf(filter), "")
        return if (page == null) {
            val info = SearchInfo.getInfo(youtube, qh)
            info.relatedItems.take(limit) to info.nextPage
        } else {
            val more = SearchInfo.getMoreItems(youtube, qh, page)
            more.items.take(limit) to more.nextPage
        }
    }

    private fun searchPlaylistsInternal(query: String, limit: Int): List<PlaylistItemModel> {
        val res = searchItemsInternal(query, YoutubeSearchQueryHandlerFactory.PLAYLISTS, null, limit)
        return res.first.filterIsInstance<PlaylistInfoItem>().map { it.toPlaylistModel() }
    }

    private fun StreamInfoItem.toVideoItem(
        forceShort: Boolean = false,
        languageCode: String = "az"
    ): VideoItem {
        val isLiveStream = streamType == StreamType.LIVE_STREAM || streamType == StreamType.AUDIO_LIVE_STREAM
        val shortFlag = forceShort || isShortFormContent || url.contains("/shorts/", ignoreCase = true)
        val videoId = AzFormatters.extractVideoId(url)
        val uploader = uploaderName.orEmpty()
        val isTopic = TopicChannelRules.isTopicChannel(uploader)
        val epochMs = runCatching { uploadDate?.offsetDateTime()?.toInstant()?.toEpochMilli() }.getOrNull()
        val formattedDate = if (epochMs != null && epochMs > 0L) {
            AzFormatters.formatRelativeDateFromEpoch(epochMs, languageCode = languageCode)
        } else {
            AzFormatters.formatRelativeText(textualUploadDate, languageCode = languageCode)
        }
        val thumbRatio = thumbnails.bestSquareAspectRatio() ?: if (isTopic) 1f else null
        val isMusic = MusicVideoClassifier.isReliableMusicVideo(
            title = name.orEmpty(),
            channelName = uploader,
            description = shortDescription.orEmpty(),
            isTopicMusic = isTopic,
            isVerifiedChannel = isUploaderVerified,
            isShort = shortFlag,
            isLive = isLiveStream,
            durationSeconds = duration
        )
        return VideoItem(
            id = videoId,
            url = url,
            title = DescriptionParser.unescapeHtml(name.orEmpty()),
            channelName = DescriptionParser.unescapeHtml(uploader),
            channelUrl = uploaderUrl.orEmpty(),
            channelAvatarUrl = uploaderAvatars.bestUrl(),
            thumbnailUrl = thumbnails.bestUrl().ifBlank { "https://i.ytimg.com/vi/$videoId/hqdefault.jpg" },
            viewCount = viewCount,
            viewCountText = AzFormatters.formatViews(viewCount, isLiveStream, languageCode),
            uploadDateText = formattedDate,
            durationSeconds = duration,
            durationText = AzFormatters.formatDuration(duration, isLiveStream, languageCode),
            isShort = shortFlag,
            isLive = isLiveStream,
            isVerified = isUploaderVerified,
            shortDescription = DescriptionParser.unescapeHtml(shortDescription.orEmpty()),
            isTopicMusic = isTopic,
            aspectRatio = thumbRatio,
            isMusicVideo = isMusic
        )
    }

    private fun PlaylistInfoItem.toPlaylistModel(): PlaylistItemModel {
        val pid = url.substringAfter("list=", url).substringBefore("&")
        return PlaylistItemModel(
            id = pid,
            url = url,
            title = DescriptionParser.unescapeHtml(name.orEmpty()),
            uploaderName = DescriptionParser.unescapeHtml(uploaderName.orEmpty()),
            uploaderUrl = uploaderUrl.orEmpty(),
            thumbnailUrl = thumbnails.bestUrl(),
            streamCount = streamCount,
            isVerified = isUploaderVerified,
            isMix = MixInnertubeHelper.isRealMixPlaylistId(pid)
        )
    }

    private fun ChannelInfoItem.toChannelModel(): ChannelItemModel {
        return ChannelItemModel(
            url = url,
            name = DescriptionParser.unescapeHtml(name.orEmpty()),
            avatarUrl = thumbnails.bestUrl(),
            subscriberCount = subscriberCount,
            subscriberCountText = AzFormatters.formatSubscribers(subscriberCount),
            streamCount = streamCount,
            isVerified = isVerified,
            description = DescriptionParser.unescapeHtml(description.orEmpty())
        )
    }

    private fun CommentsInfoItem.toCommentModel(): CommentModel {
        val epochMs = runCatching { uploadDate?.offsetDateTime()?.toInstant()?.toEpochMilli() }.getOrNull()
        val formattedDate = if (epochMs != null && epochMs > 0L) {
            AzFormatters.formatRelativeDateFromEpoch(epochMs)
        } else {
            AzFormatters.formatRelativeText(textualUploadDate)
        }
        val cid = commentId ?: url.hashCode().toString()
        val repliesKey = if (replies != null) {
            "np_rep_$cid".also { key ->
                commentRepliesPageCache.put(key, replies)
            }
        } else null
        return CommentModel(
            id = cid,
            authorName = uploaderName.orEmpty(),
            authorAvatarUrl = uploaderAvatars.bestUrl(),
            text = runCatching { commentText?.content() }.getOrNull().orEmpty(),
            dateText = formattedDate,
            likeCountText = if (likeCount > 0) {
                AzFormatters.formatLikes(likeCount.toLong())
            } else {
                AzFormatters.normalizeCompactCountText(textualLikeCount)
            },
            replyCount = replyCount,
            isHearted = isHeartedByUploader,
            isPinned = isPinned,
            isVerified = isUploaderVerified,
            authorChannelUrl = uploaderUrl.orEmpty(),
            repliesContinuation = repliesKey
        )
    }

    private fun List<Image>?.bestSquareAspectRatio(): Float? {
        if (this.isNullOrEmpty()) return null
        val best = sortedByDescending { it.width.coerceAtLeast(it.height) }.firstOrNull { it.url.isNotBlank() } ?: return null
        return if (best.width > 0 && best.height > 0 && best.width == best.height) 1f else null
    }

    private fun List<Image>?.bestUrl(): String {
        if (this.isNullOrEmpty()) return ""
        return sortedByDescending { it.width.coerceAtLeast(it.height) }
            .firstOrNull { it.url.isNotBlank() }?.url.orEmpty()
    }

    private fun mapErrorMessage(e: Throwable): String {
        if (StreamClientHelper.isBotBlockedException(e)) {
            return BOT_BLOCKED_MESSAGE_AZ
        }
        return when (e) {
            is UnknownHostException, is SocketTimeoutException, is IOException ->
                "İnternet bağlantısı zəifdir və ya şəbəkəyə qoşulmaq mümkün olmadı. Zəhmət olmasa bağlantınızı yoxlayın."
            is ContentNotAvailableException ->
                "Bu məzmun hazırda əlçatan deyil və ya məhdudlaşdırılıb."
            is ExtractionException ->
                "YouTube məlumatları oxunarkən xəta baş verdi. Yenidən cəhd edin."
            else ->
                e.localizedMessage ?: "Gözlənilməz xəta baş verdi."
        }
    }

    companion object {
        private const val TAG_STREAM = "YouTubeGoStream"
        private const val TAG_MUSIC = "YouTubeGoMusic"
        private const val STREAM_TTL_MS = 15 * 60 * 1000L // 15 min
        private const val FEED_TTL_MS = 5 * 60 * 1000L    // 5 min
        private const val TRENDING_TTL_MS = 60 * 1000L     // 1 min
        private const val BOT_BLOCKED_MESSAGE_AZ =
            "YouTube bu şəbəkə ünvanını müvəqqəti bot yoxlaması ilə məhdudlaşdırıb (LOGIN_REQUIRED). Şəbəkəni dəyişib və ya bir az sonra yenidən cəhd edin."
    }
}
