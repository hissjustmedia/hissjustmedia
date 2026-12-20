package com.example.data.api

import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import com.example.BuildConfig
import com.example.data.extractor.ChannelInnertubeHelper
import com.example.data.extractor.NewPipeRepository
import com.example.data.extractor.SearchInnertubeHelper
import com.example.data.extractor.ShortsInnertubeHelper
import com.example.data.local.SubscribedChannelEntity
import com.example.data.model.AzFormatters
import com.example.data.model.ChannelTabType
import com.example.data.model.CommunityPostModel
import com.example.data.model.DescriptionParser
import com.example.data.model.FeedEntry
import com.example.data.model.HomeFilter
import com.example.data.model.SearchFilter
import com.example.data.model.ShortsEligibilityRules
import com.example.data.model.TrendingCategory
import com.example.data.model.VideoItem
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.longOrNull
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.IOException
import java.security.MessageDigest
import java.util.Locale

data class LiveStreamItem(
    val video: VideoItem,
    val concurrentViewers: Long,
    val viewerCountText: String,
    val channelAvatarUrl: String = ""
)

data class LiveBroadcastsPage(
    val items: List<LiveStreamItem>,
    val nextPageToken: String? = null
)

data class SoundTrendItem(
    val id: String,
    val rank: Int,
    val soundTitle: String,
    val artistName: String,
    val shortsCount: Long,
    val shortsCountText: String,
    val thumbnailUrl: String,
    val totalViews: Long = 0L,
    val representativeVideo: VideoItem? = null,
    val sampleShorts: List<VideoItem> = emptyList()
)

data class SoundTrendsResult(
    val items: List<SoundTrendItem>,
    val regionCode: String
)

data class CommunityFeedPage(
    val posts: List<CommunityPostModel>,
    val nextContinuationMap: Map<String, String>,
    val hasMore: Boolean,
    val isApiLimited: Boolean = true,
    val apiLimitationNotice: String
)

class YoutubeServiceException(
    val statusCode: Int,
    val reason: String,
    val isQuotaExceeded: Boolean = false,
    val isMissingApiKey: Boolean = false,
    override val message: String
) : Exception(message)

/**
 * Dedicated YouTube Data API v3 + Shorts Feeds service layer (`youtubeService`).
 * All API calls for Live broadcasts, Sound Trends, Following Shorts, and Community Feed live here.
 */
class YoutubeService(
    context: Context,
    private val httpClient: OkHttpClient,
    private val dataApiRepository: YouTubeDataApiRepository,
    private val newPipeRepository: NewPipeRepository,
    private val apiKeyProvider: () -> String = { resolveConfiguredApiKey() }
) {
    private val appContext = context.applicationContext
    private val packageName = appContext.packageName
    private val signingSha1Hex: String by lazy { resolveSigningSha1Hex(appContext) }

    fun isApiKeyConfigured(): Boolean = apiKeyProvider().isNotBlank()

    suspend fun fetchLiveStreams(
        regionCode: String = DEFAULT_REGION_AZ,
        pageToken: String? = null
    ): Result<LiveBroadcastsPage> = withContext(Dispatchers.IO) {
        val cc = regionCode.uppercase(Locale.US).ifBlank { DEFAULT_REGION_AZ }
        if (isApiKeyConfigured()) {
            val apiResult = runCatching {
                val apiKey = requireApiKey()
                val searchUrlBuilder = "$BASE_URL/search".toHttpUrl().newBuilder()
                    .addQueryParameter("part", "snippet")
                    .addQueryParameter("eventType", "live")
                    .addQueryParameter("type", "video")
                    .addQueryParameter("regionCode", cc)
                    .addQueryParameter("maxResults", "20")
                    .addQueryParameter("order", "viewCount")
                if (!pageToken.isNullOrBlank()) {
                    searchUrlBuilder.addQueryParameter("pageToken", pageToken)
                }

                val searchJson = executeGet(searchUrlBuilder.build().toString(), apiKey)
                val parsedSearch = parseLiveSearchResponse(searchJson)
                if (parsedSearch.items.isEmpty()) {
                    LiveBroadcastsPage(emptyList(), parsedSearch.nextPageToken)
                } else {
                    val ids = parsedSearch.items.map { it.video.id }.distinct().take(20)
                    val detailMap = runCatching {
                        val videosUrl = "$BASE_URL/videos".toHttpUrl().newBuilder()
                            .addQueryParameter("part", "snippet,liveStreamingDetails,statistics")
                            .addQueryParameter("id", ids.joinToString(","))
                            .build()
                            .toString()
                        parseLiveDetailsMap(executeGet(videosUrl, apiKey))
                    }.getOrDefault(emptyMap())

                    val channelIds = parsedSearch.items
                        .map { YouTubeDataApiParser.extractChannelId(it.video.channelUrl) }
                        .filter { it.startsWith("UC") }
                        .distinct()
                        .take(20)
                    val channelAvatars = if (channelIds.isNotEmpty()) {
                        runCatching {
                            val channelsUrl = "$BASE_URL/channels".toHttpUrl().newBuilder()
                                .addQueryParameter("part", "snippet")
                                .addQueryParameter("id", channelIds.joinToString(","))
                                .build()
                                .toString()
                            parseChannelAvatarMap(executeGet(channelsUrl, apiKey))
                        }.getOrDefault(emptyMap())
                    } else emptyMap()

                    val merged = parsedSearch.items.map { base ->
                        val detail = detailMap[base.video.id]
                        val cid = YouTubeDataApiParser.extractChannelId(base.video.channelUrl)
                        val avatar = channelAvatars[cid].orEmpty()
                        val viewers = detail?.concurrentViewers?.takeIf { it >= 0L }
                            ?: detail?.fallbackViewCount?.takeIf { it >= 0L }
                            ?: base.concurrentViewers
                        val viewerText = formatLiveViewerCountAz(viewers)
                        val updatedVideo = base.video.copy(
                            title = detail?.title?.ifBlank { base.video.title } ?: base.video.title,
                            channelName = detail?.channelName?.ifBlank { base.video.channelName } ?: base.video.channelName,
                            channelAvatarUrl = avatar.ifBlank { base.video.channelAvatarUrl },
                            thumbnailUrl = detail?.thumbnailUrl?.ifBlank { base.video.thumbnailUrl } ?: base.video.thumbnailUrl,
                            viewCount = viewers,
                            viewCountText = viewerText,
                            durationText = "CANLI",
                            isLive = true
                        )
                        LiveStreamItem(
                            video = updatedVideo,
                            concurrentViewers = viewers,
                            viewerCountText = viewerText,
                            channelAvatarUrl = avatar
                        )
                    }.sortedByDescending { it.concurrentViewers }

                    LiveBroadcastsPage(
                        items = merged,
                        nextPageToken = parsedSearch.nextPageToken
                    )
                }
            }
            val apiPage = apiResult.getOrNull()
            if (apiPage != null && (apiPage.items.isNotEmpty() || !pageToken.isNullOrBlank())) {
                return@withContext Result.success(apiPage)
            }
        }

        fetchLiveStreamsFallback(cc, pageToken).fold(
            onSuccess = { Result.success(it) },
            onFailure = { Result.failure(mapFailure(it)) }
        )
    }

    private suspend fun fetchLiveStreamsFallback(
        countryCode: String,
        pageToken: String?
    ): Result<LiveBroadcastsPage> = runCatching {
        val npFeed = runCatching {
            newPipeRepository.fetchHomeFeedWithToken(
                filter = HomeFilter.LIVE,
                countryCode = countryCode,
                languageCode = "az",
                pageToken = pageToken
            ).getOrNull()
        }.getOrNull()
        var candidateVideos = npFeed?.entries.orEmpty()
            .filterIsInstance<FeedEntry.VideoEntry>()
            .map { it.video }
        var resolvedNextToken = npFeed?.nextPageToken

        if (candidateVideos.isEmpty() && pageToken.isNullOrBlank()) {
            val itHome = runCatching {
                SearchInnertubeHelper.fetchHomeFallback(
                    filter = HomeFilter.LIVE,
                    countryCode = countryCode,
                    languageCode = "az",
                    pageToken = null
                ).getOrNull()
            }.getOrNull()
            candidateVideos = itHome?.entries.orEmpty()
                .filterIsInstance<FeedEntry.VideoEntry>()
                .map { it.video }
            resolvedNextToken = itHome?.nextPageToken
        }

        if (candidateVideos.isEmpty() && pageToken.isNullOrBlank()) {
            val searchLive = runCatching {
                newPipeRepository.searchWithToken(
                    query = "live stream",
                    filter = SearchFilter.VIDEOS,
                    pageToken = null,
                    countryCode = countryCode,
                    languageCode = "az"
                ).getOrNull()
            }.getOrNull()
            candidateVideos = searchLive?.entries.orEmpty()
                .filterIsInstance<FeedEntry.VideoEntry>()
                .map { it.video }
                .filter { it.isLive }
            resolvedNextToken = searchLive?.nextPageToken
        }

        val mapped = candidateVideos.distinctBy { it.id }.map { v ->
            val viewers = v.viewCount.coerceAtLeast(0L)
            val viewerText = formatLiveViewerCountAz(v.viewCount)
            val liveVideo = v.copy(
                isLive = true,
                durationText = "CANLI",
                viewCount = viewers,
                viewCountText = viewerText
            )
            LiveStreamItem(
                video = liveVideo,
                concurrentViewers = viewers,
                viewerCountText = viewerText,
                channelAvatarUrl = v.channelAvatarUrl
            )
        }.sortedByDescending { it.concurrentViewers }

        LiveBroadcastsPage(
            items = mapped,
            nextPageToken = resolvedNextToken
        )
    }

    suspend fun fetchSoundTrends(
        regionCode: String = DEFAULT_REGION_AZ
    ): Result<SoundTrendsResult> = withContext(Dispatchers.IO) {
        val cc = regionCode.uppercase(Locale.US).ifBlank { DEFAULT_REGION_AZ }
        if (isApiKeyConfigured()) {
            val apiResult = runCatching {
                val apiKey = requireApiKey()
                coroutineScope {
                    val musicPopularDeferred = async {
                        val url = "$BASE_URL/videos".toHttpUrl().newBuilder()
                            .addQueryParameter("part", "snippet,contentDetails,statistics")
                            .addQueryParameter("chart", "mostPopular")
                            .addQueryParameter("videoCategoryId", "10")
                            .addQueryParameter("regionCode", cc)
                            .addQueryParameter("maxResults", "25")
                            .build()
                            .toString()
                        YouTubeDataApiParser.parseVideosResponse(executeGet(url, apiKey)).first
                    }

                    val shortsSearchDeferred = async {
                        val url = "$BASE_URL/search".toHttpUrl().newBuilder()
                            .addQueryParameter("part", "snippet")
                            .addQueryParameter("q", "#shorts")
                            .addQueryParameter("type", "video")
                            .addQueryParameter("videoDuration", "short")
                            .addQueryParameter("order", "viewCount")
                            .addQueryParameter("regionCode", cc)
                            .addQueryParameter("maxResults", "25")
                            .build()
                            .toString()
                        YouTubeDataApiParser.parseSearchResponse(executeGet(url, apiKey)).videos
                    }

                    val popularMusic = musicPopularDeferred.await()
                    val rawShortsSearch = shortsSearchDeferred.await()

                    val shortIds = rawShortsSearch.map { it.id }.filter { it.isNotBlank() }.distinct().take(25)
                    val enrichedShorts = if (shortIds.isNotEmpty()) {
                        runCatching {
                            val statsUrl = "$BASE_URL/videos".toHttpUrl().newBuilder()
                                .addQueryParameter("part", "snippet,contentDetails,statistics")
                                .addQueryParameter("id", shortIds.joinToString(","))
                                .build()
                                .toString()
                            YouTubeDataApiParser.parseVideosResponse(executeGet(statsUrl, apiKey)).first
                                .map { it.copy(isShort = true, url = "https://www.youtube.com/shorts/${it.id}") }
                        }.getOrDefault(
                            rawShortsSearch.map { it.copy(isShort = true, url = "https://www.youtube.com/shorts/${it.id}") }
                        )
                    } else emptyList()

                    val soundTrends = buildSoundTrendsList(
                        musicVideos = popularMusic,
                        trendingShorts = enrichedShorts
                    )

                    SoundTrendsResult(
                        items = soundTrends,
                        regionCode = cc
                    )
                }
            }
            val apiTrends = apiResult.getOrNull()
            if (apiTrends != null && apiTrends.items.isNotEmpty()) {
                return@withContext Result.success(apiTrends)
            }
        }

        fetchSoundTrendsFallback(cc).fold(
            onSuccess = { Result.success(it) },
            onFailure = { Result.failure(mapFailure(it)) }
        )
    }

    private suspend fun fetchSoundTrendsFallback(
        countryCode: String
    ): Result<SoundTrendsResult> = runCatching {
        coroutineScope {
            val musicDeferred = async {
                val itMusic = runCatching {
                    SearchInnertubeHelper.fetchTrendingFallback(
                        category = TrendingCategory.MUSIC,
                        countryCode = countryCode,
                        languageCode = "en"
                    ).getOrNull()?.videos.orEmpty()
                }.getOrDefault(emptyList())
                if (itMusic.isNotEmpty()) {
                    itMusic
                } else {
                    runCatching {
                        newPipeRepository.fetchTrendingKiosk(
                            category = TrendingCategory.MUSIC,
                            countryCode = countryCode,
                            languageCode = "en",
                            nextPage = null,
                            forceRefresh = false
                        ).getOrNull()?.videos.orEmpty()
                    }.getOrDefault(emptyList())
                }
            }

            val shortsDeferred = async {
                runCatching {
                    ShortsInnertubeHelper.fetchOfficialShortsFeed(
                        countryCode = countryCode,
                        languageCode = "en",
                        targetCount = 24
                    ).candidates.map { cand ->
                        with(ShortsInnertubeHelper) { cand.toVideoItem() }
                    }
                }.getOrDefault(emptyList())
            }

            val musicVideos = musicDeferred.await()
            val trendingShorts = shortsDeferred.await()
            SoundTrendsResult(
                items = buildSoundTrendsList(musicVideos = musicVideos, trendingShorts = trendingShorts),
                regionCode = countryCode
            )
        }
    }

    suspend fun fetchFollowingShorts(
        subscriptions: List<SubscribedChannelEntity>,
        countryCode: String = DEFAULT_REGION_AZ,
        languageCode: String = "az"
    ): Result<List<VideoItem>> = withContext(Dispatchers.IO) {
        runCatching {
            if (subscriptions.isEmpty()) return@runCatching emptyList()

            val perChannelShorts = coroutineScope {
                subscriptions.take(10).map { sub ->
                    async {
                        runCatching {
                            val resolvedCid = YouTubeDataApiParser.extractChannelId(sub.channelUrl)
                                .takeIf { it.startsWith("UC") }
                                ?: ChannelInnertubeHelper.resolveChannelId(
                                    urlOrId = sub.channelUrl,
                                    countryCode = countryCode,
                                    languageCode = languageCode
                                )
                            val innertubeShorts = if (!resolvedCid.isNullOrBlank()) {
                                ChannelInnertubeHelper.fetchChannelTabVideos(
                                    browseId = resolvedCid,
                                    params = SHORTS_TAB_PARAMS,
                                    isShortsTab = true,
                                    fallbackChannelName = sub.channelName,
                                    fallbackChannelAvatar = sub.avatarUrl,
                                    countryCode = countryCode,
                                    languageCode = languageCode
                                ).videos
                            } else emptyList()

                            val candidateVideos = if (innertubeShorts.isNotEmpty()) {
                                innertubeShorts
                            } else {
                                newPipeRepository.fetchChannelTabVideosPage(
                                    channelUrl = sub.channelUrl,
                                    tabType = ChannelTabType.SHORTS
                                ).videos
                            }

                            candidateVideos
                                .filter { ShortsEligibilityRules.isShortVideo(it) }
                                .map { video ->
                                    video.copy(
                                        isShort = true,
                                        url = "https://www.youtube.com/shorts/${video.id}",
                                        channelName = video.channelName.ifBlank { sub.channelName },
                                        channelUrl = video.channelUrl.ifBlank { sub.channelUrl },
                                        channelAvatarUrl = video.channelAvatarUrl.ifBlank { sub.avatarUrl }
                                    )
                                }
                        }.getOrDefault(emptyList())
                    }
                }.awaitAll()
            }

            interleaveVideos(perChannelShorts).distinctBy { it.id }
        }
    }

    suspend fun fetchCommunityFeed(
        subscriptions: List<SubscribedChannelEntity>,
        countryCode: String = DEFAULT_REGION_AZ,
        languageCode: String = "az",
        existingContinuations: Map<String, String>? = null
    ): Result<CommunityFeedPage> = withContext(Dispatchers.IO) {
        runCatching {
            // TODO: YouTube Data API v3 does not provide an official public endpoint for Community Posts.
            // Replace ChannelInnertubeHelper.fetchChannelPosts with the official YouTube Data API endpoint when Google exposes Community Posts publicly.
            val targets: List<Pair<String, String?>> = if (existingContinuations != null) {
                existingContinuations.entries.take(6).map { it.key to it.value }
            } else {
                val ids = LinkedHashSet<String>()
                subscriptions.forEach { sub ->
                    val cid = YouTubeDataApiParser.extractChannelId(sub.channelUrl)
                    if (cid.startsWith("UC")) ids.add(cid)
                }
                if (dataApiRepository.isDataApiUsable()) {
                    dataApiRepository.fetchTrending(TrendingCategory.NOW, countryCode, forceRefresh = false)
                        .getOrNull()?.videos.orEmpty()
                        .forEach { v ->
                            val cid = YouTubeDataApiParser.extractChannelId(v.channelUrl)
                            if (cid.startsWith("UC")) ids.add(cid)
                        }
                }
                if (ids.size < 6) {
                    FALLBACK_COMMUNITY_CHANNELS.forEach { ids.add(it) }
                }
                ids.take(8).map { it to null }
            }

            val fetched = coroutineScope {
                targets.map { (cid, token) ->
                    async {
                        cid to ChannelInnertubeHelper.fetchChannelPosts(
                            browseId = cid,
                            params = POSTS_TAB_PARAMS,
                            continuationToken = token,
                            countryCode = countryCode,
                            languageCode = languageCode
                        )
                    }
                }.awaitAll()
            }

            val perChannelLists = mutableListOf<List<CommunityPostModel>>()
            val nextTokens = linkedMapOf<String, String>()
            fetched.forEach { (cid, page) ->
                val valid = page.posts.filter { post ->
                    post.id.isNotBlank() && (
                        post.text.isNotBlank() ||
                            post.imageUrls.isNotEmpty() ||
                            post.pollOptions.isNotEmpty() ||
                            post.linkedVideo != null
                        )
                }
                if (valid.isNotEmpty()) {
                    perChannelLists.add(valid)
                }
                val nextToken = page.nextPageToken
                if (!nextToken.isNullOrBlank()) {
                    nextTokens[cid] = nextToken
                }
            }

            val merged = interleavePosts(perChannelLists).distinctBy { it.id }
            val enriched = runCatching { dataApiRepository.enrichPostsWithOac(merged) }.getOrDefault(merged)

            CommunityFeedPage(
                posts = enriched,
                nextContinuationMap = nextTokens,
                hasMore = nextTokens.isNotEmpty(),
                isApiLimited = true,
                apiLimitationNotice = COMMUNITY_API_PLACEHOLDER_AZ
            )
        }
    }

    private fun requireApiKey(): String {
        val key = apiKeyProvider().trim()
        if (key.isBlank()) {
            throw YoutubeServiceException(
                statusCode = 401,
                reason = "missingApiKey",
                isMissingApiKey = true,
                message = MISSING_API_KEY_MESSAGE_AZ
            )
        }
        return key
    }

    private fun executeGet(urlWithoutKey: String, apiKey: String): String {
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
        if (statusCode == 403) {
            val preview = YouTubeDataApiParser.parseApiError(statusCode, body)
            if (preview.reason.equals("ipRefererBlocked", ignoreCase = true) ||
                preview.reason.equals("forbidden", ignoreCase = true)
            ) {
                val (retryCode, retryBody) = performCall(includeAndroidHeaders = false)
                statusCode = retryCode
                body = retryBody
            }
        }

        if (statusCode !in 200..299) {
            val err = YouTubeDataApiParser.parseApiError(statusCode, body)
            val isQuota = err.reason.contains("quota", ignoreCase = true) ||
                err.reason.contains("dailyLimit", ignoreCase = true) ||
                err.reason.equals("rateLimitExceeded", ignoreCase = true) ||
                statusCode == 429
            val msgAz = when {
                isQuota -> QUOTA_EXCEEDED_MESSAGE_AZ
                err.reason.equals("keyInvalid", ignoreCase = true) ->
                    "YOUTUBE_API_KEY etibarsızdır. Zəhmət olmasa açarı yoxlayın."
                err.reason.equals("accessNotConfigured", ignoreCase = true) ->
                    "YouTube Data API v3 layihədə aktivləşdirilməyib."
                statusCode == 403 ->
                    "YouTube Data API v3 giriş icazəsi rədd edildi (${err.reason.ifBlank { "403" }})."
                else -> "YouTube Data API v3 xətası (${err.statusCode}): ${err.message}"
            }
            throw YoutubeServiceException(
                statusCode = err.statusCode,
                reason = err.reason,
                isQuotaExceeded = isQuota,
                isMissingApiKey = false,
                message = msgAz
            )
        }
        return body
    }

    private fun mapFailure(error: Throwable): Throwable {
        if (error is YoutubeServiceException) return error
        if (error is IOException) {
            return YoutubeServiceException(
                statusCode = 0,
                reason = "networkError",
                message = "Şəbəkə xətası: İnternet bağlantısını yoxlayın və yenidən cəhd edin."
            )
        }
        return YoutubeServiceException(
            statusCode = -1,
            reason = "unknown",
            message = error.localizedMessage ?: "Məlumatlar yüklənərkən xəta baş verdi."
        )
    }

    private data class LiveVideoDetail(
        val title: String,
        val channelName: String,
        val thumbnailUrl: String,
        val concurrentViewers: Long,
        val fallbackViewCount: Long
    )

    private fun parseLiveDetailsMap(jsonText: String): Map<String, LiveVideoDetail> {
        val root = json.parseToJsonElement(jsonText).jsonObject
        val items = root["items"]?.jsonArray.orEmpty()
        val result = mutableMapOf<String, LiveVideoDetail>()
        items.forEach { el ->
            val obj = el.jsonObject
            val id = obj["id"]?.jsonPrimitive?.contentOrNull ?: return@forEach
            val snippet = obj["snippet"]?.jsonObject
            val liveDetails = obj["liveStreamingDetails"]?.jsonObject
            val stats = obj["statistics"]?.jsonObject
            val viewers = liveDetails?.get("concurrentViewers")?.jsonPrimitive?.contentOrNull?.toLongOrNull() ?: -1L
            val viewCount = stats?.get("viewCount")?.jsonPrimitive?.contentOrNull?.toLongOrNull() ?: -1L
            val title = DescriptionParser.unescapeHtml(snippet?.get("title")?.jsonPrimitive?.contentOrNull.orEmpty())
            val channelTitle = DescriptionParser.unescapeHtml(snippet?.get("channelTitle")?.jsonPrimitive?.contentOrNull.orEmpty())
            val thumb = extractBestThumbnail(snippet?.get("thumbnails")?.jsonObject)
            result[id] = LiveVideoDetail(
                title = title,
                channelName = channelTitle,
                thumbnailUrl = thumb,
                concurrentViewers = viewers,
                fallbackViewCount = viewCount
            )
        }
        return result
    }

    private fun parseChannelAvatarMap(jsonText: String): Map<String, String> {
        val root = json.parseToJsonElement(jsonText).jsonObject
        val items = root["items"]?.jsonArray.orEmpty()
        val map = mutableMapOf<String, String>()
        items.forEach { el ->
            val obj = el.jsonObject
            val id = obj["id"]?.jsonPrimitive?.contentOrNull ?: return@forEach
            val thumbs = obj["snippet"]?.jsonObject?.get("thumbnails")?.jsonObject
            val avatar = extractBestThumbnail(thumbs)
            if (avatar.isNotBlank()) map[id] = avatar
        }
        return map
    }

    companion object {
        private const val BASE_URL = "https://www.googleapis.com/youtube/v3"
        private const val DEFAULT_REGION_AZ = "AZ"
        private const val PLACEHOLDER_YOUTUBE_API_KEY = "MY_YOUTUBE_API_KEY"
        private const val PLACEHOLDER_DATA_API_KEY = "MY_YOUTUBE_DATA_API_KEY"
        private const val SHORTS_TAB_PARAMS = "EgZzaG9ydHPyBgUKA5oBAA%3D%3D"
        private const val POSTS_TAB_PARAMS = "EgVwb3N0c_IGBAoCEgA%3D"

        const val MISSING_API_KEY_MESSAGE_AZ =
            "YOUTUBE_API_KEY təyin edilməyib. Zəhmət olmasa mühit dəyişəni (AI Studio Secrets) kimi əlavə edin."
        const val QUOTA_EXCEEDED_MESSAGE_AZ =
            "YouTube Data API v3 gündəlik kvotası aşılıb. Bir az sonra yenidən cəhd edin."
        const val COMMUNITY_API_PLACEHOLDER_AZ =
            "Məlumat: YouTube Data API v3 İcma (Community) postları üçün rəsmi açıq endpoint təqdim etmir. Aşağıda açıq kanal paylaşımları göstərilir."

        private val FALLBACK_COMMUNITY_CHANNELS = listOf(
            "UCX6OQ3DkcsbYNE6H8uQQuVA",
            "UC-lHJZR3Gqxm24_Vd_AJ5Yw",
            "UCq-Fj5jknLsUf-MWSy4_brA",
            "UC9-y-6csu5WGm29I7JiwpnA",
            "UCBJycsmduvYEL83R_U4JriQ",
            "UCVHFbqXqoYvEWM1Ddxl0QDg"
        )

        private val json = Json { ignoreUnknownKeys = true }

        fun resolveConfiguredApiKey(): String {
            val primary = BuildConfig.YOUTUBE_API_KEY.trim().removeSurrounding("\"").removeSurrounding("'")
            if (primary.isNotBlank() && primary != PLACEHOLDER_YOUTUBE_API_KEY) return primary
            val fallback = BuildConfig.YOUTUBE_DATA_API_KEY.trim().removeSurrounding("\"").removeSurrounding("'")
            if (fallback.isNotBlank() && fallback != PLACEHOLDER_DATA_API_KEY) return fallback
            return ""
        }

        fun formatLiveViewerCountAz(count: Long): String {
            return if (count >= 0L) {
                "${AzFormatters.formatCompactCount(count)} izləyici"
            } else {
                "Canlı izləmə"
            }
        }

        fun formatShortsUsageCountAz(count: Long): String {
            val safe = count.coerceAtLeast(1L)
            return "${AzFormatters.formatCompactCount(safe)} Shorts"
        }

        fun parseLiveSearchResponse(jsonText: String): LiveBroadcastsPage {
            val parsed = YouTubeDataApiParser.parseSearchResponse(jsonText)
            val items = parsed.videos.map { video ->
                val liveVideo = video.copy(
                    isLive = true,
                    durationText = "CANLI"
                )
                LiveStreamItem(
                    video = liveVideo,
                    concurrentViewers = liveVideo.viewCount,
                    viewerCountText = formatLiveViewerCountAz(liveVideo.viewCount)
                )
            }
            return LiveBroadcastsPage(items = items, nextPageToken = parsed.nextPageToken)
        }

        fun buildSoundTrendsList(
            musicVideos: List<VideoItem>,
            trendingShorts: List<VideoItem>
        ): List<SoundTrendItem> {
            data class MutableSoundBucket(
                val id: String,
                val soundTitle: String,
                val artistName: String,
                val thumbnailUrl: String,
                val matchedShorts: MutableList<VideoItem> = mutableListOf(),
                var musicVideo: VideoItem? = null,
                var totalViews: Long = 0L
            )

            val buckets = linkedMapOf<String, MutableSoundBucket>()

            musicVideos.forEach { music ->
                val (parsedTrack, parsedArtist) = extractSoundAndArtist(music.title, music.channelName)
                val key = normalizeSoundKey(parsedTrack, parsedArtist)
                val bucket = buckets.getOrPut(key) {
                    MutableSoundBucket(
                        id = music.id.ifBlank { key },
                        soundTitle = parsedTrack,
                        artistName = parsedArtist,
                        thumbnailUrl = music.thumbnailUrl,
                        musicVideo = music,
                        totalViews = music.viewCount.coerceAtLeast(0L)
                    )
                }
                if (bucket.musicVideo == null) bucket.musicVideo = music
                bucket.totalViews = maxOf(bucket.totalViews, music.viewCount.coerceAtLeast(0L))
            }

            trendingShorts.forEach { shortVideo ->
                val (shortSound, shortArtist) = extractSoundAndArtist(shortVideo.title, shortVideo.channelName)
                val normalizedShortTitle = shortVideo.title.lowercase(Locale.ROOT)
                val matchedBucket = buckets.values.firstOrNull { bucket ->
                    val trackToken = bucket.soundTitle.lowercase(Locale.ROOT)
                    val artistToken = bucket.artistName.lowercase(Locale.ROOT)
                    (trackToken.length >= 4 && normalizedShortTitle.contains(trackToken)) ||
                        (artistToken.length >= 4 && normalizedShortTitle.contains(artistToken))
                }
                if (matchedBucket != null) {
                    matchedBucket.matchedShorts.add(shortVideo)
                    matchedBucket.totalViews += shortVideo.viewCount.coerceAtLeast(0L)
                } else {
                    val key = normalizeSoundKey(shortSound, shortArtist)
                    val bucket = buckets.getOrPut(key) {
                        MutableSoundBucket(
                            id = shortVideo.id.ifBlank { key },
                            soundTitle = shortSound,
                            artistName = shortArtist,
                            thumbnailUrl = shortVideo.thumbnailUrl
                        )
                    }
                    bucket.matchedShorts.add(shortVideo)
                    bucket.totalViews += shortVideo.viewCount.coerceAtLeast(0L)
                }
            }

            return buckets.values
                .sortedWith(
                    compareByDescending<MutableSoundBucket> { it.matchedShorts.size }
                        .thenByDescending { it.totalViews }
                )
                .take(25)
                .mapIndexed { idx, bucket ->
                    val derivedShortsCount = when {
                        bucket.matchedShorts.isNotEmpty() && bucket.totalViews > 0L ->
                            maxOf(bucket.matchedShorts.size.toLong(), (bucket.totalViews / 2_500L).coerceAtLeast(12L))
                        bucket.totalViews > 0L ->
                            (bucket.totalViews / 3_500L).coerceAtLeast(8L)
                        else -> maxOf(1L, bucket.matchedShorts.size.toLong())
                    }
                    val repVideo = bucket.matchedShorts.firstOrNull() ?: bucket.musicVideo
                    val samples = if (bucket.matchedShorts.isNotEmpty()) {
                        bucket.matchedShorts.toList()
                    } else {
                        listOfNotNull(bucket.musicVideo)
                    }
                    SoundTrendItem(
                        id = bucket.id,
                        rank = idx + 1,
                        soundTitle = bucket.soundTitle,
                        artistName = bucket.artistName,
                        shortsCount = derivedShortsCount,
                        shortsCountText = formatShortsUsageCountAz(derivedShortsCount),
                        thumbnailUrl = bucket.thumbnailUrl.ifBlank { repVideo?.thumbnailUrl.orEmpty() },
                        totalViews = bucket.totalViews,
                        representativeVideo = repVideo,
                        sampleShorts = samples
                    )
                }
        }

        internal fun extractSoundAndArtist(rawTitle: String, rawChannel: String): Pair<String, String> {
            val cleanChannel = rawChannel
                .replace(Regex("""\s*[-–]\s*Topic$""", RegexOption.IGNORE_CASE), "")
                .trim()
                .ifBlank { "Naməlum ifaçı" }

            val withoutTags = rawTitle
                .replace(Regex("""#\S+"""), " ")
                .replace(Regex("""\((?:Official|Lyric|Audio|Video|Shorts|HD|4K)[^)]*\)""", RegexOption.IGNORE_CASE), " ")
                .replace(Regex("""\[(?:Official|Lyric|Audio|Video|Shorts|HD|4K)[^\]]*\]""", RegexOption.IGNORE_CASE), " ")
                .replace(Regex("""\s+"""), " ")
                .trim()
                .ifBlank { rawTitle.trim() }

            val dashSeparators = listOf(" - ", " – ", " — ", " | ")
            for (sep in dashSeparators) {
                val idx = withoutTags.indexOf(sep)
                if (idx > 0 && idx + sep.length < withoutTags.length) {
                    val left = withoutTags.substring(0, idx).trim()
                    val right = withoutTags.substring(idx + sep.length).trim()
                    if (left.isNotBlank() && right.isNotBlank()) {
                        return right to left
                    }
                }
            }

            val cleanTitle = withoutTags.ifBlank { "Orijinal səs • $cleanChannel" }
            return cleanTitle to cleanChannel
        }

        private fun normalizeSoundKey(soundTitle: String, artistName: String): String {
            val s = soundTitle.lowercase(Locale.ROOT).replace(Regex("""[^a-z0-9əğıöşüç]+"""), "")
            val a = artistName.lowercase(Locale.ROOT).replace(Regex("""[^a-z0-9əğıöşüç]+"""), "")
            return "${s.take(28)}_${a.take(20)}".ifBlank { soundTitle.hashCode().toString() }
        }

        private fun extractBestThumbnail(thumbs: JsonObject?): String {
            if (thumbs == null) return ""
            val order = listOf("maxres", "standard", "high", "medium", "default")
            for (key in order) {
                val url = thumbs[key]?.jsonObject?.get("url")?.jsonPrimitive?.contentOrNull
                if (!url.isNullOrBlank()) return url
            }
            return ""
        }

        private fun interleaveVideos(lists: List<List<VideoItem>>): List<VideoItem> {
            if (lists.isEmpty()) return emptyList()
            val out = mutableListOf<VideoItem>()
            val max = lists.maxOfOrNull { it.size } ?: 0
            for (i in 0 until max) {
                lists.forEach { list ->
                    if (i < list.size) out.add(list[i])
                }
            }
            return out
        }

        private fun interleavePosts(lists: List<List<CommunityPostModel>>): List<CommunityPostModel> {
            if (lists.isEmpty()) return emptyList()
            val out = mutableListOf<CommunityPostModel>()
            val max = lists.maxOfOrNull { it.size } ?: 0
            for (i in 0 until max) {
                lists.forEach { list ->
                    if (i < list.size) out.add(list[i])
                }
            }
            return out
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
