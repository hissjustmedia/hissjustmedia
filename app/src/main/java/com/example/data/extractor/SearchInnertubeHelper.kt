package com.example.data.extractor

import android.util.Log
import com.example.data.model.AzFormatters
import com.example.data.model.ChannelItemModel
import com.example.data.model.DescriptionParser
import com.example.data.model.FeedEntry
import com.example.data.model.HomeFilter
import com.example.data.model.MusicVideoClassifier
import com.example.data.model.PagedFeedResult
import com.example.data.model.PagedVideosResult
import com.example.data.model.PlaylistItemModel
import com.example.data.model.SearchFilter
import com.example.data.model.ShortsEligibilityRules
import com.example.data.model.TrendingCategory
import com.example.data.model.VideoItem
import com.example.data.extractor.ShortsInnertubeHelper.toVideoItem
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonObject
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.RequestBody.Companion.toRequestBody
import org.schabi.newpipe.extractor.NewPipe
import org.schabi.newpipe.extractor.downloader.Request
import java.net.URLEncoder
import java.util.Locale

data class OembedVideoMeta(
    val title: String = "",
    val authorName: String = "",
    val authorUrl: String = "",
    val thumbnailUrl: String = ""
)

object SearchInnertubeHelper {

    private const val TAG = "YouTubeGoSearchIT"
    private const val WEB_VERSION = "2.20260401.01.00"
    private const val REMIX_VERSION = "1.20250219.01.00"
    private const val NEXT_META_TTL_MS = 45_000L
    const val TOKEN_PREFIX = "IT_SEARCH::"

    private const val GAMING_TRENDING_CHANNEL_ID = "UCOpNcN46UbXVtpKMrmU4Abg"
    private const val GAMING_TRENDING_PARAMS = "Egh0cmVuZGluZ7gBAJIDAPIGBAoCMgA%3D"
    private const val MUSIC_TRENDING_CHANNEL_ID = "UC-9-kyTW8ZkZNDHQJ6FgpwQ"
    private const val MUSIC_TRENDING_PARAMS = "EgC4AQCSAwDyBgQKAjIA"
    private const val TRAILERS_CHANNEL_ID = "UCi8e0iOVk1fEOogdfu4YgfA"
    private const val TRAILERS_CHANNEL_NAME = "Rotten Tomatoes Trailers"
    private const val TRAILERS_VIDEOS_PARAMS = "EgZ2aWRlb3PyBgQKAjoA"
    private const val GLOBAL_TOP_100_CHART_PLAYLIST = "PL4fGSI1pDJn5kI81J1fYWK5eZRl1zJ5kM"

    private const val PARAMS_VIDEOS = "EgIQAQ=="
    private const val PARAMS_CHANNELS = "EgIQAg=="
    private const val PARAMS_PLAYLISTS = "EgIQAw=="

    private data class NextEnrichMeta(
        val viewCount: Long = -1L,
        val uploadDateRaw: String = "",
        val channelName: String = "",
        val channelUrl: String = "",
        val channelAvatarUrl: String = "",
        val isVerified: Boolean = false,
        val isOac: Boolean = false,
        val isLive: Boolean = false,
        val fetchedAtMs: Long = 0L
    )

    private val nextMetaCache = java.util.Collections.synchronizedMap(
        object : LinkedHashMap<String, NextEnrichMeta>(128, 0.75f, true) {
            override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, NextEnrichMeta>?): Boolean {
                return size > 300
            }
        }
    )

    private val json = Json { ignoreUnknownKeys = true }

    private val EXCLUDED_UNRELATED_SHELF_TITLES = listOf(
        "people also watched",
        "for you",
        "previously watched",
        "from related searches",
        "digər istifadəçilər bunlara da baxıb",
        "bunlara da baxıb",
        "sizin üçün",
        "əvvəl baxdıqlarınız",
        "başqa kullanıcıların izledikleri",
        "sizin için"
    )

    private val GENERIC_LOCKUP_LABELS = setOf(
        "playlist",
        "pleylist",
        "album",
        "albom",
        "podcast",
        "podkast",
        "course",
        "kurs",
        "view full playlist",
        "view full podcast",
        "view full course",
        "tam pleylisti göstər",
        "tam podkasta bax",
        "oynatma listesinin tamamını görüntüle",
        "updated today",
        "updated yesterday",
        "youtube"
    )

    private val oembedCache = java.util.Collections.synchronizedMap(
        object : LinkedHashMap<String, OembedVideoMeta>(128, 0.75f, true) {
            override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, OembedVideoMeta>?): Boolean {
                return size > 250
            }
        }
    )

    suspend fun search(
        query: String,
        filter: SearchFilter,
        countryCode: String = "AZ",
        languageCode: String = "az",
        pageToken: String? = null,
        httpClient: OkHttpClient = ShortsInnertubeHelper.sharedHttpClient
    ): Result<PagedFeedResult> = withContext(Dispatchers.IO) {
        val trimmed = query.trim()
        if (trimmed.isBlank()) {
            return@withContext Result.success(PagedFeedResult(emptyList(), null, false))
        }

        try {
            val rawContinuation = pageToken?.takeIf { it.startsWith(TOKEN_PREFIX) }
                ?.removePrefix(TOKEN_PREFIX)
                ?.takeIf { it.isNotBlank() }

            if (filter == SearchFilter.SHORTS) {
                return@withContext searchShorts(
                    query = trimmed,
                    countryCode = countryCode,
                    languageCode = languageCode,
                    pageToken = pageToken,
                    httpClient = httpClient
                )
            }

            if (filter == SearchFilter.MUSIC && rawContinuation == null) {
                return@withContext searchMusic(
                    query = trimmed,
                    countryCode = countryCode,
                    languageCode = languageCode
                )
            }

            val effectiveQuery = when (filter) {
                SearchFilter.PODCASTS -> "$trimmed podcast"
                else -> trimmed
            }

            val params = when (filter) {
                SearchFilter.VIDEOS -> PARAMS_VIDEOS
                SearchFilter.CHANNELS -> PARAMS_CHANNELS
                SearchFilter.PLAYLISTS -> PARAMS_PLAYLISTS
                else -> null
            }

            val body = buildJsonObject {
                putContext(languageCode, countryCode)
                if (rawContinuation != null) {
                    put("continuation", rawContinuation)
                } else {
                    put("query", effectiveQuery)
                    if (!params.isNullOrBlank()) {
                        put("params", params)
                    }
                }
            }.toString()

            val responseJson = postInnertubeSearch(body, countryCode, languageCode)
                ?: return@withContext Result.failure(Exception("Şəbəkə xətası: YouTube axtarış cavabı alınmadı."))

            val parsed = parseSearchJson(
                jsonText = responseJson,
                filter = filter,
                languageCode = languageCode,
                pageKey = rawContinuation ?: "p0"
            )

            // Enrich any Shorts shelf items that lack channel names via reel_item_watch / oEmbed
            val enrichedEntries = enrichShortsShelfEntries(
                entries = parsed.entries,
                countryCode = countryCode,
                languageCode = languageCode,
                httpClient = httpClient
            )

            Result.success(
                parsed.copy(
                    entries = enrichedEntries,
                    hasMore = !parsed.nextPageToken.isNullOrBlank()
                )
            )
        } catch (e: Exception) {
            runCatching { Log.w(TAG, "InnerTube search failed: ${e.message}") }
            Result.failure(e)
        }
    }

    private suspend fun searchShorts(
        query: String,
        countryCode: String,
        languageCode: String,
        pageToken: String?,
        httpClient: OkHttpClient
    ): Result<PagedFeedResult> = coroutineScope {
        val rawCont = pageToken?.removePrefix("it_shorts:")?.removePrefix(TOKEN_PREFIX)?.takeIf { it.isNotBlank() }
        val shelfPage = ShortsInnertubeHelper.searchOfficialShortsShelf(
            query = query,
            countryCode = countryCode,
            languageCode = languageCode,
            continuationToken = rawCont
        )
        val enriched = enrichCandidatesWithOembedAndReel(
            candidates = shelfPage.candidates,
            countryCode = countryCode,
            languageCode = languageCode,
            httpClient = httpClient
        )
        val nextTok = shelfPage.nextContinuation?.takeIf { it.isNotBlank() }?.let { "it_shorts:$it" }
        Result.success(
            PagedFeedResult(
                entries = enriched.map { FeedEntry.VideoEntry(it) },
                nextPage = null,
                hasMore = !nextTok.isNullOrBlank() && enriched.isNotEmpty(),
                nextPageToken = nextTok
            )
        )
    }

    private suspend fun searchMusic(
        query: String,
        countryCode: String,
        languageCode: String
    ): Result<PagedFeedResult> = coroutineScope {
        val ytmDeferred = async {
            runCatching { YtmRemixSearchHelper.searchSongs(query, countryCode, languageCode) }.getOrDefault(emptyList())
        }
        val webMusicDeferred = async {
            val body = buildJsonObject {
                putContext(languageCode, countryCode)
                put("query", "$query official audio")
                put("params", PARAMS_VIDEOS)
            }.toString()
            postInnertubeSearch(body, countryCode, languageCode)?.let { raw ->
                parseSearchJson(raw, SearchFilter.MUSIC, languageCode, "music0")
            }
        }

        val ytmSongs = ytmDeferred.await()
        val webPage = webMusicDeferred.await()

        val ytmEntries = ytmSongs.map { song ->
            val artist = TopicChannelRules.formatArtistName(DescriptionParser.unescapeHtml(song.artistName))
            val cleanTitle = DescriptionParser.unescapeHtml(song.title)
            val cleanAlbum = DescriptionParser.unescapeHtml(song.albumName)
            val channelUrl = song.artistChannelId
                ?.takeIf { it.startsWith("UC") }
                ?.let { "https://www.youtube.com/channel/$it" }
                .orEmpty()
            val item = VideoItem(
                id = song.videoId,
                url = "https://www.youtube.com/watch?v=${song.videoId}",
                title = cleanTitle,
                channelName = artist,
                channelUrl = channelUrl,
                channelAvatarUrl = "",
                thumbnailUrl = normalizeImageUrl(song.thumbnailUrl).ifBlank {
                    "https://i.ytimg.com/vi/${song.videoId}/hqdefault.jpg"
                },
                viewCount = -1L,
                viewCountText = cleanAlbum,
                uploadDateText = "",
                durationSeconds = song.durationSeconds,
                durationText = song.durationText.ifBlank { AzFormatters.formatDuration(song.durationSeconds, false, languageCode) },
                isShort = false,
                isLive = false,
                isVerified = true,
                albumName = cleanAlbum,
                isTopicMusic = true,
                aspectRatio = 1f,
                isMusicVideo = true
            )
            FeedEntry.VideoEntry(item)
        }

        val webEntries = webPage?.entries.orEmpty()
        val combined = (ytmEntries + webEntries).distinctBy { it.stableKey }
        Result.success(
            PagedFeedResult(
                entries = combined,
                nextPage = null,
                hasMore = !webPage?.nextPageToken.isNullOrBlank(),
                nextPageToken = webPage?.nextPageToken
            )
        )
    }

    suspend fun enrichCandidatesWithOembedAndReel(
        candidates: List<RawShortCandidate>,
        countryCode: String,
        languageCode: String,
        httpClient: OkHttpClient = ShortsInnertubeHelper.sharedHttpClient
    ): List<VideoItem> = coroutineScope {
        if (candidates.isEmpty()) return@coroutineScope emptyList()
        val missingMetaCandidates = candidates.filter {
            it.channelName.isBlank() || it.title.isBlank()
        }.take(18)

        val oembedById = missingMetaCandidates.map { cand ->
            async { cand.videoId to fetchOembedMeta(cand.videoId, httpClient) }
        }.awaitAll().toMap()

        val stillMissingForReel = missingMetaCandidates.filter { cand ->
            val oe = oembedById[cand.videoId]
            (cand.channelAvatarUrl.isBlank() || (cand.channelName.isBlank() && oe?.authorName.isNullOrBlank()))
        }.take(10)

        val reelById = stillMissingForReel.map { cand ->
            async {
                cand.videoId to runCatching {
                    ShortsInnertubeHelper.fetchReelItemMetadata(cand.videoId, countryCode, languageCode)
                }.getOrNull()
            }
        }.awaitAll().toMap()

        candidates.mapNotNull { cand ->
            val oe = oembedById[cand.videoId]
            val reel = reelById[cand.videoId]
            val merged = cand.copy(
                title = DescriptionParser.unescapeHtml(
                    cand.title.ifBlank { reel?.title.orEmpty() }.ifBlank { oe?.title.orEmpty() }
                ),
                channelName = DescriptionParser.unescapeHtml(
                    cand.channelName.ifBlank { reel?.channelName.orEmpty() }.ifBlank { oe?.authorName.orEmpty() }
                ),
                channelId = cand.channelId.ifBlank { reel?.channelId.orEmpty() },
                channelAvatarUrl = normalizeImageUrl(cand.channelAvatarUrl.ifBlank { reel?.channelAvatarUrl.orEmpty() }),
                uploadDateText = cand.uploadDateText.ifBlank { reel?.uploadDateText.orEmpty() },
                likeCount = if (cand.likeCount > 0) cand.likeCount else (reel?.likeCount ?: -1L)
            )
            val item = with(ShortsInnertubeHelper) { merged.toVideoItem(languageCode = languageCode) }
            val resolvedChannelUrl = item.channelUrl.ifBlank { oe?.authorUrl.orEmpty() }
            val finalItem = if (resolvedChannelUrl != item.channelUrl) {
                item.copy(channelUrl = resolvedChannelUrl)
            } else item

            if (ShortsEligibilityRules.isEligibleShort(
                    isYouTubeClassifiedShort = true,
                    isLive = finalItem.isLive,
                    durationSeconds = finalItem.durationSeconds,
                    explicitVideoAspectRatio = finalItem.aspectRatio,
                    publishedTimestampMs = finalItem.publishedTimestampMs
                )
            ) {
                finalItem
            } else null
        }
    }

    private suspend fun enrichShortsShelfEntries(
        entries: List<FeedEntry>,
        countryCode: String,
        languageCode: String,
        httpClient: OkHttpClient
    ): List<FeedEntry> = coroutineScope {
        val shelvesToEnrich = entries.filterIsInstance<FeedEntry.ShortsShelfEntry>()
        if (shelvesToEnrich.isEmpty()) return@coroutineScope entries

        val missingIds = shelvesToEnrich.flatMap { it.shorts }
            .filter { it.channelName.isBlank() || it.channelUrl.isBlank() }
            .map { it.id }
            .distinct()
            .take(8)
        if (missingIds.isEmpty()) return@coroutineScope entries

        val oembedById = missingIds.map { id ->
            async { id to fetchOembedMeta(id, httpClient) }
        }.awaitAll().toMap()

        entries.map { entry ->
            if (entry !is FeedEntry.ShortsShelfEntry) return@map entry
            val updatedShorts = entry.shorts.map { short ->
                val oe = oembedById[short.id] ?: return@map short
                short.copy(
                    title = short.title.takeIf { it.isNotBlank() && it != "YouTube Shorts" }
                        ?: oe.title.ifBlank { short.title },
                    channelName = short.channelName.ifBlank { oe.authorName },
                    channelUrl = short.channelUrl.ifBlank { oe.authorUrl }
                )
            }
            entry.copy(shorts = updatedShorts)
        }
    }

    fun fetchOembedMeta(
        videoId: String,
        httpClient: OkHttpClient = ShortsInnertubeHelper.sharedHttpClient
    ): OembedVideoMeta? {
        if (videoId.isBlank()) return null
        oembedCache[videoId]?.let { return it }
        return runCatching {
            val encodedWatch = URLEncoder.encode("https://www.youtube.com/watch?v=$videoId", "UTF-8")
            val url = "https://www.youtube.com/oembed?url=$encodedWatch&format=json"
            val req = okhttp3.Request.Builder()
                .url(url)
                .header("User-Agent", StreamClientHelper.UA_WEB)
                .get()
                .build()
            httpClient.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) return@use null
                val body = resp.body?.string().orEmpty()
                if (body.isBlank()) return@use null
                val obj = json.parseToJsonElement(body).jsonObject
                OembedVideoMeta(
                    title = DescriptionParser.unescapeHtml(obj["title"]?.jsonPrimitive?.contentOrNull.orEmpty()),
                    authorName = DescriptionParser.unescapeHtml(obj["author_name"]?.jsonPrimitive?.contentOrNull.orEmpty()),
                    authorUrl = obj["author_url"]?.jsonPrimitive?.contentOrNull.orEmpty(),
                    thumbnailUrl = obj["thumbnail_url"]?.jsonPrimitive?.contentOrNull.orEmpty()
                )
            }
        }.getOrNull()?.also { oembedCache[videoId] = it }
    }

    suspend fun fetchTrendingFallback(
        category: TrendingCategory,
        countryCode: String,
        languageCode: String,
        httpClient: OkHttpClient = ShortsInnertubeHelper.sharedHttpClient,
        forceRefresh: Boolean = false
    ): Result<PagedVideosResult> = withContext(Dispatchers.IO) {
        val cc = countryCode.uppercase(Locale.US).ifBlank { "AZ" }
        val lang = languageCode.ifBlank { "az" }

        val videos: List<VideoItem> = when (category) {
            TrendingCategory.NOW -> fetchTrendingNow(cc, lang, category.targetCount, httpClient, forceRefresh)
            TrendingCategory.MUSIC -> fetchTrendingMusic(cc, lang, category.targetCount, httpClient, forceRefresh)
            TrendingCategory.GAMES -> fetchTrendingGames(cc, lang, category.targetCount, httpClient)
            TrendingCategory.MOVIES -> fetchTrendingMovies(cc, lang, category.targetCount, httpClient, forceRefresh)
        }

        if (videos.isNotEmpty()) {
            Result.success(
                PagedVideosResult(
                    videos = videos.take(category.targetCount),
                    nextPage = null,
                    hasMore = false,
                    isSupported = true
                )
            )
        } else {
            val countryName = com.example.data.model.SupportedCountries.byCode(cc).nameAz
            Result.success(
                PagedVideosResult(
                    videos = emptyList(),
                    nextPage = null,
                    hasMore = false,
                    isSupported = false,
                    statusMessage = "Hazırda \"$countryName\" regionu üçün \"${category.labelAz}\" üzrə trend videoları yüklənə bilmədi."
                )
            )
        }
    }

    private suspend fun fetchTrendingNow(
        countryCode: String,
        languageCode: String,
        targetCount: Int,
        httpClient: OkHttpClient,
        forceRefresh: Boolean
    ): List<VideoItem> {
        val hypeBody = buildJsonObject {
            putContext(languageCode, countryCode)
            put("browseId", "FEhype_leaderboard")
        }.toString()
        val hypeRaw = postInnertubeEndpoint("browse", hypeBody, httpClient = httpClient)
        var items = parseVideosFromBrowseJson(hypeRaw, languageCode, "trend_now")
        if (items.isEmpty() && countryCode != "US") {
            val usBody = buildJsonObject {
                putContext(languageCode, "US")
                put("browseId", "FEhype_leaderboard")
            }.toString()
            items = parseVideosFromBrowseJson(
                postInnertubeEndpoint("browse", usBody, httpClient = httpClient),
                languageCode,
                "trend_now_us"
            )
        }
        if (items.isEmpty()) {
            // Safe popular fallback if Hype leaderboard is temporarily unavailable
            val popBody = buildJsonObject {
                putContext(languageCode, countryCode)
                put("query", "trending")
                put("params", "CAMSBAgCEAE%3D")
            }.toString()
            items = parseVideosFromBrowseJson(
                postInnertubeEndpoint("search", popBody, httpClient = httpClient),
                languageCode,
                "trend_now_pop"
            )
        }
        val capped = items.distinctBy { it.id }.take(targetCount)
        return enrichTrendingVideosWithNext(
            videos = capped,
            countryCode = countryCode,
            languageCode = languageCode,
            httpClient = httpClient,
            forceRefresh = forceRefresh,
            maxToEnrich = 30
        )
    }

    private suspend fun fetchTrendingMusic(
        countryCode: String,
        languageCode: String,
        targetCount: Int,
        httpClient: OkHttpClient,
        forceRefresh: Boolean
    ): List<VideoItem> {
        val chartsBody = buildJsonObject {
            putJsonObject("context") {
                putJsonObject("client") {
                    put("clientName", "WEB_REMIX")
                    put("clientVersion", REMIX_VERSION)
                    put("hl", languageCode)
                    put("gl", countryCode)
                }
            }
            put("browseId", "FEmusic_charts")
        }.toString()
        val chartsRaw = postMusicInnertubeEndpoint("browse", chartsBody, httpClient)
        val chartPlaylistIds = extractMusicChartPlaylistIds(chartsRaw)
            .ifEmpty { listOf(GLOBAL_TOP_100_CHART_PLAYLIST) }

        val collected = mutableListOf<VideoItem>()
        val seenIds = HashSet<String>()

        for (playlistId in chartPlaylistIds.take(3)) {
            if (collected.size >= targetCount) break
            val browseId = if (playlistId.startsWith("VL")) playlistId else "VL$playlistId"
            val plBody = buildJsonObject {
                putContext(languageCode, countryCode)
                put("browseId", browseId)
            }.toString()
            val plRaw = postInnertubeEndpoint(
                endpoint = "browse",
                body = plBody,
                referer = "https://www.youtube.com/playlist?list=${playlistId.removePrefix("VL")}",
                httpClient = httpClient
            )
            parseVideosFromBrowseJson(plRaw, languageCode, "trend_music_$playlistId").forEach { item ->
                if (!item.isShort && seenIds.add(item.id)) {
                    collected.add(item.copy(isMusicVideo = true))
                }
            }
        }

        if (collected.size < 10) {
            val chBody = buildJsonObject {
                putContext(languageCode, countryCode)
                put("browseId", MUSIC_TRENDING_CHANNEL_ID)
                put("params", MUSIC_TRENDING_PARAMS)
            }.toString()
            val chRaw = postInnertubeEndpoint("browse", chBody, httpClient = httpClient)
            parseVideosFromBrowseJson(chRaw, languageCode, "trend_music_ch").forEach { item ->
                if (!item.isShort && seenIds.add(item.id)) {
                    collected.add(item.copy(isMusicVideo = true))
                }
            }
        }

        return enrichTrendingVideosWithNext(
            videos = collected.take(targetCount),
            countryCode = countryCode,
            languageCode = languageCode,
            httpClient = httpClient,
            forceRefresh = forceRefresh,
            maxToEnrich = 15
        )
    }

    private fun fetchTrendingGames(
        countryCode: String,
        languageCode: String,
        targetCount: Int,
        httpClient: OkHttpClient
    ): List<VideoItem> {
        fun browseGames(gl: String): List<VideoItem> {
            val body = buildJsonObject {
                putContext(languageCode, gl)
                put("browseId", GAMING_TRENDING_CHANNEL_ID)
                put("params", GAMING_TRENDING_PARAMS)
            }.toString()
            val raw = postInnertubeEndpoint(
                endpoint = "browse",
                body = body,
                referer = "https://www.youtube.com/gaming/trending",
                httpClient = httpClient
            )
            return parseVideosFromBrowseJson(raw, languageCode, "trend_games_$gl")
                .filter { !it.isShort }
                .distinctBy { it.id }
        }
        val regional = browseGames(countryCode)
        val result = if (regional.isNotEmpty() || countryCode == "US") regional else browseGames("US")
        return result.take(targetCount)
    }

    private suspend fun fetchTrendingMovies(
        countryCode: String,
        languageCode: String,
        targetCount: Int,
        httpClient: OkHttpClient,
        forceRefresh: Boolean
    ): List<VideoItem> = coroutineScope {
        val studioTrailersDeferred = async {
            val searchBody = buildJsonObject {
                putContext(languageCode, countryCode)
                put("query", "official movie trailer")
                put("params", "CAMSBAgDEAE%3D")
            }.toString()
            val raw = postInnertubeEndpoint("search", searchBody, httpClient = httpClient)
            parseVideosFromBrowseJson(raw, languageCode, "trend_movies_search")
                .filter { !it.isShort && !it.isLive && (it.durationSeconds == 0L || it.durationSeconds >= 30L) }
        }
        val channelTrailersDeferred = async {
            val browseBody = buildJsonObject {
                putContext(languageCode, countryCode)
                put("browseId", TRAILERS_CHANNEL_ID)
                put("params", TRAILERS_VIDEOS_PARAMS)
            }.toString()
            val raw = postInnertubeEndpoint("browse", browseBody, httpClient = httpClient)
            parseVideosFromBrowseJson(raw, languageCode, "trend_movies_rt")
                .filter { !it.isShort && !it.isLive && (it.durationSeconds == 0L || it.durationSeconds >= 30L) }
                .map { v ->
                    if (v.channelName.isBlank()) {
                        v.copy(
                            channelName = TRAILERS_CHANNEL_NAME,
                            channelUrl = v.channelUrl.ifBlank { "https://www.youtube.com/channel/$TRAILERS_CHANNEL_ID" },
                            isVerified = true
                        )
                    } else v
                }
        }

        val studio = studioTrailersDeferred.await()
        val channel = channelTrailersDeferred.await()
        val merged = mutableListOf<VideoItem>()
        val seenIds = HashSet<String>()
        val maxLen = maxOf(studio.size, channel.size)
        for (i in 0 until maxLen) {
            if (i < studio.size && seenIds.add(studio[i].id)) merged.add(studio[i])
            if (i < channel.size && seenIds.add(channel[i].id)) merged.add(channel[i])
            if (merged.size >= targetCount) break
        }
        enrichTrendingVideosWithNext(
            videos = merged.take(targetCount),
            countryCode = countryCode,
            languageCode = languageCode,
            httpClient = httpClient,
            forceRefresh = forceRefresh,
            maxToEnrich = 15
        )
    }

    private fun parseVideosFromBrowseJson(
        rawJson: String?,
        languageCode: String,
        pageKey: String
    ): List<VideoItem> {
        if (rawJson.isNullOrBlank()) return emptyList()
        val videoFiltered = parseSearchJson(rawJson, SearchFilter.VIDEOS, languageCode, pageKey)
            .entries.filterIsInstance<FeedEntry.VideoEntry>().map { it.video }
        if (videoFiltered.isNotEmpty()) return videoFiltered
        return parseSearchJson(rawJson, SearchFilter.ALL, languageCode, pageKey)
            .entries.filterIsInstance<FeedEntry.VideoEntry>().map { it.video }
    }

    fun extractMusicChartPlaylistIds(chartsJson: String?): List<String> {
        if (chartsJson.isNullOrBlank()) return emptyList()
        val root = runCatching { json.parseToJsonElement(chartsJson) }.getOrNull() ?: return emptyList()
        val found = linkedSetOf<String>()
        fun walk(el: JsonElement) {
            when (el) {
                is JsonObject -> {
                    el["playlistId"]?.jsonPrimitive?.contentOrNull?.takeIf { it.isNotBlank() }?.let {
                        found.add(it.removePrefix("VL"))
                    }
                    el["browseEndpoint"]?.jsonObject?.get("browseId")?.jsonPrimitive?.contentOrNull
                        ?.takeIf { it.startsWith("VL") && it.length > 6 }
                        ?.let { found.add(it.removePrefix("VL")) }
                    el.values.forEach(::walk)
                }
                is JsonArray -> el.forEach(::walk)
                else -> Unit
            }
        }
        walk(root)
        val plFirst = found.filter { it.startsWith("PL4fGSI1pDJn") }
        val olakNext = found.filter { it.startsWith("OLAK5uy_") }
        val rest = found.filter { !it.startsWith("PL4fGSI1pDJn") && !it.startsWith("OLAK5uy_") }
        return (plFirst + olakNext + rest).distinct()
    }

    private suspend fun enrichTrendingVideosWithNext(
        videos: List<VideoItem>,
        countryCode: String,
        languageCode: String,
        httpClient: OkHttpClient,
        forceRefresh: Boolean,
        maxToEnrich: Int = 30
    ): List<VideoItem> = coroutineScope {
        val candidates = videos
            .filter { it.viewCount < 0L || it.uploadDateText.isBlank() || it.channelAvatarUrl.isBlank() }
            .take(maxToEnrich)
        if (candidates.isEmpty()) return@coroutineScope videos

        val semaphore = Semaphore(12)
        val nowMs = System.currentTimeMillis()
        val metaById = candidates.map { video ->
            async(Dispatchers.IO) {
                val cacheKey = "${video.id}_$languageCode"
                val cached = if (!forceRefresh) nextMetaCache[cacheKey] else null
                if (cached != null && nowMs - cached.fetchedAtMs < NEXT_META_TTL_MS) {
                    return@async video.id to cached
                }
                semaphore.withPermit {
                    val fetched = runCatching {
                        fetchNextVideoMeta(video.id, countryCode, languageCode, httpClient)
                    }.getOrNull()
                    if (fetched != null) {
                        nextMetaCache[cacheKey] = fetched
                    }
                    video.id to (fetched ?: cached)
                }
            }
        }.awaitAll().toMap()

        videos.map { v ->
            val meta = metaById[v.id] ?: return@map v
            val resolvedViews = if (v.viewCount >= 0L) v.viewCount else meta.viewCount
            val resolvedIsLive = v.isLive || meta.isLive
            val resolvedViewText = when {
                resolvedViews >= 0L -> AzFormatters.formatViews(resolvedViews, resolvedIsLive, languageCode)
                v.viewCountText.isNotBlank() -> v.viewCountText
                else -> ""
            }
            val resolvedDateText = v.uploadDateText.ifBlank {
                AzFormatters.formatRelativeDate(meta.uploadDateRaw, languageCode = languageCode)
            }
            val resolvedChannelName = v.channelName.ifBlank { meta.channelName }
            val resolvedChannelUrl = v.channelUrl.ifBlank { meta.channelUrl }
            val resolvedAvatar = v.channelAvatarUrl.ifBlank { meta.channelAvatarUrl }
            v.copy(
                viewCount = resolvedViews,
                viewCountText = resolvedViewText,
                uploadDateText = resolvedDateText,
                channelName = resolvedChannelName,
                channelUrl = resolvedChannelUrl,
                channelAvatarUrl = resolvedAvatar,
                isLive = resolvedIsLive,
                isVerified = v.isVerified || meta.isVerified,
                isOfficialArtistChannel = v.isOfficialArtistChannel ||
                    (!TopicChannelRules.isTopicChannel(resolvedChannelName) && meta.isOac)
            )
        }
    }

    private fun fetchNextVideoMeta(
        videoId: String,
        countryCode: String,
        languageCode: String,
        httpClient: OkHttpClient
    ): NextEnrichMeta? {
        val body = buildJsonObject {
            putContext("en", countryCode)
            put("videoId", videoId)
        }.toString()
        val raw = postInnertubeEndpoint("next", body, httpClient = httpClient) ?: return null
        val root = runCatching { json.parseToJsonElement(raw).jsonObject }.getOrNull() ?: return null

        var primary: JsonObject? = null
        var owner: JsonObject? = null
        fun walk(el: JsonElement) {
            if (primary != null && owner != null) return
            when (el) {
                is JsonObject -> {
                    if (primary == null) {
                        el["videoPrimaryInfoRenderer"]?.jsonObject?.let { primary = it }
                    }
                    if (owner == null) {
                        el["videoOwnerRenderer"]?.jsonObject?.let { owner = it }
                    }
                    el.values.forEach(::walk)
                }
                is JsonArray -> el.forEach(::walk)
                else -> Unit
            }
        }
        walk(root)

        val vvr = primary?.get("viewCount")?.jsonObject?.get("videoViewCountRenderer")?.jsonObject
        val viewRaw = readText(vvr?.get("viewCount")?.jsonObject)
            ?: readText(vvr?.get("extraShortViewCount")?.jsonObject)
            ?: readText(vvr?.get("shortViewCount")?.jsonObject)
            ?: ""
        val isLive = vvr?.get("isLive")?.jsonPrimitive?.booleanOrNull == true || isWatchingMetaText(viewRaw)
        val viewCount = AzFormatters.parseCompactCount(viewRaw, "en")
        val dateRaw = readText(primary?.get("dateText")?.jsonObject).orEmpty()

        val ownerTitleObj = owner?.get("title")?.jsonObject
        val chName = DescriptionParser.unescapeHtml(readText(ownerTitleObj).orEmpty().trim())
        val chUrl = extractChannelUrlFromRuns(ownerTitleObj)
            .ifBlank { extractChannelUrlFromEndpoint(owner?.get("navigationEndpoint")?.jsonObject) }
        val chAvatar = normalizeImageUrl(
            extractBestThumb(owner?.get("thumbnail")?.jsonObject?.get("thumbnails")?.jsonArray)
        )
        val badgesStr = owner?.get("badges")?.toString().orEmpty()
        val isOac = badgesStr.contains("OFFICIAL_ARTIST", true) || badgesStr.contains("AUDIO_BADGE", true)
        val isVerified = isOac || badgesStr.contains("CHECK", true) || badgesStr.contains("VERIFIED", true)

        return NextEnrichMeta(
            viewCount = viewCount,
            uploadDateRaw = dateRaw,
            channelName = chName,
            channelUrl = chUrl,
            channelAvatarUrl = chAvatar,
            isVerified = isVerified,
            isOac = isOac,
            isLive = isLive,
            fetchedAtMs = System.currentTimeMillis()
        )
    }

    suspend fun fetchHomeFallback(
        filter: HomeFilter,
        countryCode: String,
        languageCode: String,
        pageToken: String?
    ): Result<PagedFeedResult> {
        val cc = countryCode.uppercase(Locale.US).ifBlank { "AZ" }
        val (query, searchFilter) = when (filter) {
            HomeFilter.ALL -> when (cc) {
                "AZ" -> "azerbaycan vlog musiqi texnologiya"
                "TR" -> "turkiye vlog muzik teknoloji"
                else -> "documentary tech music vlog"
            } to SearchFilter.VIDEOS
            HomeFilter.VIDEOS -> when (cc) {
                "AZ" -> "azerbaycan yeni video icmal"
                "TR" -> "turkiye yeni video inceleme"
                else -> "new video review documentary"
            } to SearchFilter.VIDEOS
            HomeFilter.PLAYLISTS -> (if (cc == "AZ") "azerbaycan mahni playlist" else "official music playlist") to SearchFilter.PLAYLISTS
            HomeFilter.PODCASTS -> (if (cc == "AZ") "azerbaycan podcast" else "podcast full episode") to SearchFilter.PODCASTS
            HomeFilter.RELEASES -> (if (cc == "AZ") "azerbaycan yeni musiqi klip" else "new official music video") to SearchFilter.VIDEOS
            HomeFilter.LIVE -> (if (cc == "AZ") "azerbaycan canli yayim" else "live stream now") to SearchFilter.VIDEOS
            HomeFilter.MIXES, HomeFilter.POSTS -> return Result.success(PagedFeedResult(emptyList(), null, false))
        }
        return search(
            query = query,
            filter = searchFilter,
            countryCode = cc,
            languageCode = languageCode,
            pageToken = pageToken
        )
    }

    fun parseSearchJson(
        jsonText: String,
        filter: SearchFilter,
        languageCode: String = "az",
        pageKey: String = "p0"
    ): PagedFeedResult {
        val root = runCatching { json.parseToJsonElement(jsonText).jsonObject }.getOrNull()
            ?: return PagedFeedResult(emptyList(), null, false)

        val entries = mutableListOf<FeedEntry>()
        val seenKeys = HashSet<String>()
        var nextContinuation: String? = null

        fun addEntry(entry: FeedEntry) {
            if (seenKeys.add(entry.stableKey)) {
                entries.add(entry)
            }
        }

        fun extractShelfShorts(container: JsonObject): List<VideoItem> {
            val out = linkedMapOf<String, VideoItem>()
            fun collectShorts(el: JsonElement) {
                when (el) {
                    is JsonObject -> {
                        el["shortsLockupViewModel"]?.jsonObject?.let { vm ->
                            parseSearchShortsLockup(vm, languageCode)?.let { out.putIfAbsent(it.id, it) }
                        }
                        el["reelItemRenderer"]?.jsonObject?.let { r ->
                            parseSearchReelItem(r, languageCode)?.let { out.putIfAbsent(it.id, it) }
                        }
                        el["videoRenderer"]?.jsonObject?.let { vr ->
                            parseSearchVideoRenderer(vr, languageCode)?.takeIf { it.isShort }
                                ?.let { out.putIfAbsent(it.id, it) }
                        }
                        el.values.forEach(::collectShorts)
                    }
                    is JsonArray -> el.forEach(::collectShorts)
                    else -> Unit
                }
            }
            collectShorts(container)
            return out.values.toList()
        }

        fun isUnrelatedSuggestionShelf(shelfObj: JsonObject): Boolean {
            val header = readText(shelfObj["title"]?.jsonObject).orEmpty()
                .ifBlank {
                    shelfObj["header"]?.jsonObject?.get("shelfHeaderRenderer")?.jsonObject
                        ?.let { readText(it["title"]?.jsonObject) }.orEmpty()
                }
                .trim()
                .lowercase(Locale.US)
            if (header.isBlank()) return false
            return EXCLUDED_UNRELATED_SHELF_TITLES.any { header.contains(it) }
        }

        fun walk(el: JsonElement) {
            when (el) {
                is JsonObject -> {
                    // Check shelfRenderer & skip "People also watched" / "For you" unrelated recommendations
                    el["shelfRenderer"]?.jsonObject?.let { shelf ->
                        if (isUnrelatedSuggestionShelf(shelf)) {
                            return
                        }
                    }

                    // Extract Shorts shelves natively when searching ALL
                    val reelShelf = el["reelShelfRenderer"] as? JsonObject
                    val gridShelf = el["gridShelfViewModel"] as? JsonObject
                    val shelfObj = reelShelf ?: gridShelf
                    if (shelfObj != null) {
                        val shorts = extractShelfShorts(shelfObj)
                        if (shorts.isNotEmpty()) {
                            if (filter == SearchFilter.SHORTS) {
                                shorts.forEach { addEntry(FeedEntry.VideoEntry(it)) }
                            } else if (filter == SearchFilter.ALL) {
                                addEntry(
                                    FeedEntry.ShortsShelfEntry(
                                        shorts = shorts.take(4),
                                        shelfKey = "it_shelf_${pageKey}_${entries.size}"
                                    )
                                )
                            }
                        }
                        return
                    }

                    el["channelRenderer"]?.jsonObject?.let { cr ->
                        if (filter == SearchFilter.ALL || filter == SearchFilter.CHANNELS) {
                            parseSearchChannelRenderer(cr, languageCode)?.let { ch ->
                                addEntry(FeedEntry.ChannelEntry(ch))
                            }
                        }
                        return
                    }

                    el["playlistRenderer"]?.jsonObject?.let { pr ->
                        if (filter == SearchFilter.ALL || filter == SearchFilter.PLAYLISTS || filter == SearchFilter.PODCASTS) {
                            parseSearchPlaylistRenderer(pr)?.let { pl ->
                                addEntry(FeedEntry.PlaylistEntry(pl))
                            }
                        }
                        return
                    }

                    el["lockupViewModel"]?.jsonObject?.let { vm ->
                        parseSearchLockupViewModel(vm, filter, languageCode)?.let(::addEntry)
                        return
                    }

                    el["videoRenderer"]?.jsonObject?.let { vr ->
                        parseSearchVideoRenderer(vr, languageCode)?.let { video ->
                            when (filter) {
                                SearchFilter.SHORTS -> {
                                    if (ShortsEligibilityRules.isShortVideo(video)) {
                                        addEntry(FeedEntry.VideoEntry(video))
                                    }
                                }
                                SearchFilter.VIDEOS -> {
                                    if (!ShortsEligibilityRules.isShortVideo(video)) {
                                        addEntry(FeedEntry.VideoEntry(video))
                                    }
                                }
                                SearchFilter.CHANNELS, SearchFilter.PLAYLISTS -> Unit
                                else -> addEntry(FeedEntry.VideoEntry(video))
                            }
                        }
                        return
                    }

                    val compactOrGrid = el["compactVideoRenderer"]?.jsonObject
                        ?: el["gridVideoRenderer"]?.jsonObject
                        ?: el["playlistVideoRenderer"]?.jsonObject
                    if (compactOrGrid != null) {
                        if (filter != SearchFilter.CHANNELS && filter != SearchFilter.PLAYLISTS) {
                            parseSearchVideoRenderer(compactOrGrid, languageCode)?.let { video ->
                                when (filter) {
                                    SearchFilter.SHORTS -> {
                                        if (ShortsEligibilityRules.isShortVideo(video)) {
                                            addEntry(FeedEntry.VideoEntry(video))
                                        }
                                    }
                                    SearchFilter.VIDEOS -> {
                                        if (!ShortsEligibilityRules.isShortVideo(video)) {
                                            addEntry(FeedEntry.VideoEntry(video))
                                        }
                                    }
                                    else -> addEntry(FeedEntry.VideoEntry(video))
                                }
                            }
                        }
                        return
                    }

                    el["shortsLockupViewModel"]?.jsonObject?.let { vm ->
                        if (filter == SearchFilter.SHORTS || filter == SearchFilter.ALL) {
                            parseSearchShortsLockup(vm, languageCode)?.let { short ->
                                addEntry(FeedEntry.VideoEntry(short))
                            }
                        }
                        return
                    }

                    if (nextContinuation.isNullOrBlank()) {
                        nextContinuation = el["continuationItemRenderer"]?.jsonObject
                            ?.get("continuationEndpoint")?.jsonObject
                            ?.get("continuationCommand")?.jsonObject
                            ?.get("token")?.jsonPrimitive?.contentOrNull
                            ?: el["nextContinuationData"]?.jsonObject
                                ?.get("continuation")?.jsonPrimitive?.contentOrNull
                    }

                    el.values.forEach(::walk)
                }
                is JsonArray -> el.forEach(::walk)
                else -> Unit
            }
        }

        // Prefer primary search contents to avoid sidebar secondary promos
        val primaryContents = root["contents"]?.jsonObject
            ?.get("twoColumnSearchResultsRenderer")?.jsonObject
            ?.get("primaryContents")
        val actions = root["onResponseReceivedCommands"] ?: root["onResponseReceivedActions"]
        when {
            primaryContents != null -> walk(primaryContents)
            actions != null -> walk(actions)
            else -> walk(root)
        }

        val token = nextContinuation?.takeIf { it.isNotBlank() }?.let { "$TOKEN_PREFIX$it" }
        return PagedFeedResult(
            entries = entries,
            nextPage = null,
            hasMore = token != null && entries.isNotEmpty(),
            nextPageToken = token
        )
    }

    fun parseSearchVideoRenderer(vr: JsonObject, languageCode: String = "az"): VideoItem? {
        val vid = vr["videoId"]?.jsonPrimitive?.contentOrNull?.takeIf { it.isNotBlank() } ?: return null
        val title = DescriptionParser.unescapeHtml(readText(vr["title"]?.jsonObject).orEmpty().trim())
        if (title.isBlank()) return null

        val bylineObj = vr["ownerText"]?.jsonObject
            ?: vr["longBylineText"]?.jsonObject
            ?: vr["shortBylineText"]?.jsonObject
        val rawChannelName = DescriptionParser.unescapeHtml(readText(bylineObj).orEmpty().trim())
        val channelUrl = extractChannelUrlFromRuns(bylineObj)
            .ifBlank {
                extractChannelUrlFromEndpoint(
                    vr["channelThumbnailSupportedRenderers"]?.jsonObject
                        ?.get("channelThumbnailWithLinkRenderer")?.jsonObject
                        ?.get("navigationEndpoint")?.jsonObject
                )
            }

        val avatarFromClassic = extractBestThumb(
            vr["channelThumbnailSupportedRenderers"]?.jsonObject
                ?.get("channelThumbnailWithLinkRenderer")?.jsonObject
                ?.get("thumbnail")?.jsonObject
                ?.get("thumbnails")?.jsonArray
                ?: vr["channelThumbnail"]?.jsonObject?.get("thumbnails")?.jsonArray
        )
        val avatarFromModern = extractBestThumb(
            vr["avatar"]?.jsonObject
                ?.get("decoratedAvatarViewModel")?.jsonObject
                ?.get("avatar")?.jsonObject
                ?.get("avatarViewModel")?.jsonObject
                ?.get("image")?.jsonObject
                ?.get("sources")?.jsonArray
        )
        val channelAvatarUrl = normalizeImageUrl(avatarFromClassic.ifBlank { avatarFromModern })

        val badgesStr = vr["badges"]?.toString().orEmpty() + vr["thumbnailOverlays"]?.toString().orEmpty()
        val ownerBadgesStr = vr["ownerBadges"]?.toString().orEmpty()
        val isOacBadge = ownerBadgesStr.contains("OFFICIAL_ARTIST", ignoreCase = true) ||
            ownerBadgesStr.contains("AUDIO_BADGE", ignoreCase = true)
        val isVerified = ownerBadgesStr.contains("CHECK", ignoreCase = true) ||
            ownerBadgesStr.contains("VERIFIED", ignoreCase = true) ||
            isOacBadge

        val durationFromOverlays = vr["thumbnailOverlays"]?.jsonArray.orEmpty().firstNotNullOfOrNull { overlay ->
            overlay.jsonObject["thumbnailOverlayTimeStatusRenderer"]?.jsonObject
                ?.get("text")?.jsonObject
                ?.let { readText(it) }
                ?.trim()
                ?.takeIf { it.contains(":") }
        }.orEmpty()
        val durationText = readText(vr["lengthText"]?.jsonObject).orEmpty().trim()
            .ifBlank { durationFromOverlays }
        val durationSec = TopicChannelRules.parseDurationSeconds(durationText)
        val liveViewText = readText(vr["viewCountText"]?.jsonObject).orEmpty()
        val isLive = badgesStr.contains("\"LIVE\"", ignoreCase = true) ||
            badgesStr.contains("BADGE_STYLE_TYPE_LIVE_NOW", ignoreCase = true) ||
            (durationText.isBlank() && isWatchingMetaText(liveViewText))

        val navObj = vr["navigationEndpoint"]?.jsonObject
        val navUrl = navObj?.get("commandMetadata")?.jsonObject
            ?.get("webCommandMetadata")?.jsonObject
            ?.get("url")?.jsonPrimitive?.contentOrNull.orEmpty()

        val (rawThumb, thumbAspect) = extractBestThumbAndAspect(vr["thumbnail"]?.jsonObject?.get("thumbnails")?.jsonArray)
        val explicitShort = navUrl.contains("/shorts/", ignoreCase = true) ||
            navObj?.get("reelWatchEndpoint") != null ||
            badgesStr.contains("\"SHORTS\"", ignoreCase = true)
        val isShort = explicitShort &&
            !isLive &&
            (durationSec == 0L || durationSec <= ShortsEligibilityRules.MAX_SHORTS_DURATION_SECONDS) &&
            (thumbAspect == null || thumbAspect <= 1.08f)

        val viewTextRaw = DescriptionParser.unescapeHtml(
            readText(vr["viewCountText"]?.jsonObject)
                ?: readText(vr["shortViewCountText"]?.jsonObject)
                ?: ""
        )
        val viewCount = parseCompactCount(viewTextRaw, languageCode)
        val formattedViews = if (viewCount >= 0L) {
            AzFormatters.formatViews(viewCount, isLive, languageCode)
        } else viewTextRaw

        val publishedRaw = readText(vr["publishedTimeText"]?.jsonObject).orEmpty()
        val uploadDateText = AzFormatters.formatRelativeText(publishedRaw, languageCode = languageCode)
        val isTopic = TopicChannelRules.isTopicChannel(rawChannelName)
        val snippetText = DescriptionParser.unescapeHtml(
            vr["detailedMetadataSnippets"]?.jsonArray?.firstOrNull()?.jsonObject
                ?.get("snippetText")?.jsonObject?.let { readText(it) }
                ?: readText(vr["descriptionSnippet"]?.jsonObject)
                ?: ""
        )

        return VideoItem(
            id = vid,
            url = if (isShort) "https://www.youtube.com/shorts/$vid" else "https://www.youtube.com/watch?v=$vid",
            title = title,
            channelName = rawChannelName,
            channelUrl = channelUrl,
            channelAvatarUrl = channelAvatarUrl,
            thumbnailUrl = normalizeImageUrl(rawThumb).ifBlank { "https://i.ytimg.com/vi/$vid/hqdefault.jpg" },
            viewCount = viewCount,
            viewCountText = formattedViews,
            uploadDateText = uploadDateText,
            durationSeconds = durationSec,
            durationText = if (isLive) AzFormatters.formatDuration(0L, isLive = true, languageCode = languageCode) else durationText,
            isShort = isShort,
            isLive = isLive,
            isVerified = isVerified,
            shortDescription = snippetText,
            isTopicMusic = isTopic,
            aspectRatio = thumbAspect ?: if (isTopic) 1f else null,
            isMusicVideo = MusicVideoClassifier.isReliableMusicVideo(
                title = title,
                channelName = rawChannelName,
                description = snippetText,
                isTopicMusic = isTopic,
                isVerifiedChannel = isVerified,
                isShort = isShort,
                isLive = isLive,
                durationSeconds = durationSec
            ),
            isOfficialArtistChannel = !isTopic && isOacBadge
        )
    }

    fun parseSearchChannelRenderer(cr: JsonObject, languageCode: String = "az"): ChannelItemModel? {
        val channelId = cr["channelId"]?.jsonPrimitive?.contentOrNull?.takeIf { it.isNotBlank() } ?: return null
        val name = DescriptionParser.unescapeHtml(readText(cr["title"]?.jsonObject).orEmpty().trim())
        if (name.isBlank()) return null

        val avatar = normalizeImageUrl(
            extractBestThumb(cr["thumbnail"]?.jsonObject?.get("thumbnails")?.jsonArray)
        )
        val subField = DescriptionParser.unescapeHtml(readText(cr["subscriberCountText"]?.jsonObject).orEmpty().trim())
        val vidField = DescriptionParser.unescapeHtml(readText(cr["videoCountText"]?.jsonObject).orEmpty().trim())

        // Modern YouTube channelRenderer often puts "@handle" in subscriberCountText and "185K subscribers" in videoCountText!
        val navWebUrl = cr["navigationEndpoint"]?.jsonObject
            ?.get("commandMetadata")?.jsonObject
            ?.get("webCommandMetadata")?.jsonObject
            ?.get("url")?.jsonPrimitive?.contentOrNull.orEmpty()
        val canonicalBase = cr["navigationEndpoint"]?.jsonObject
            ?.get("browseEndpoint")?.jsonObject
            ?.get("canonicalBaseUrl")?.jsonPrimitive?.contentOrNull.orEmpty()

        val handle = when {
            subField.startsWith("@") -> subField
            vidField.startsWith("@") -> vidField
            canonicalBase.startsWith("/@") -> canonicalBase.removePrefix("/")
            navWebUrl.startsWith("/@") -> navWebUrl.removePrefix("/")
            else -> ""
        }

        val subsRaw = when {
            subField.isNotBlank() && !subField.startsWith("@") &&
                !subField.contains("video", ignoreCase = true) -> subField
            vidField.isNotBlank() && !vidField.startsWith("@") &&
                (vidField.contains("sub", ignoreCase = true) ||
                    vidField.contains("abunə", ignoreCase = true) ||
                    vidField.contains("abone", ignoreCase = true) ||
                    vidField.contains("подпис", ignoreCase = true)) -> vidField
            else -> ""
        }
        val subsCount = parseCompactCount(subsRaw)
        val subsFormatted = when {
            subsCount >= 0L -> AzFormatters.formatSubscribers(subsCount, languageCode)
            subsRaw.isNotBlank() -> subsRaw
            else -> ""
        }

        val ownerBadgesStr = cr["ownerBadges"]?.toString().orEmpty()
        val isOac = !TopicChannelRules.isTopicChannel(name) && (
            ownerBadgesStr.contains("OFFICIAL_ARTIST", ignoreCase = true) ||
                ownerBadgesStr.contains("AUDIO_BADGE", ignoreCase = true)
            )
        val isVerified = isOac ||
            ownerBadgesStr.contains("CHECK", ignoreCase = true) ||
            ownerBadgesStr.contains("VERIFIED", ignoreCase = true)

        val desc = DescriptionParser.unescapeHtml(readText(cr["descriptionSnippet"]?.jsonObject).orEmpty().trim())

        return ChannelItemModel(
            url = "https://www.youtube.com/channel/$channelId",
            name = name,
            avatarUrl = avatar,
            subscriberCount = subsCount,
            subscriberCountText = subsFormatted,
            streamCount = -1L,
            isVerified = isVerified,
            description = desc,
            handle = handle,
            isOfficialArtistChannel = isOac
        )
    }

    fun parseSearchPlaylistRenderer(pr: JsonObject): PlaylistItemModel? {
        val pid = pr["playlistId"]?.jsonPrimitive?.contentOrNull?.takeIf { it.isNotBlank() } ?: return null
        val title = DescriptionParser.unescapeHtml(readText(pr["title"]?.jsonObject).orEmpty().trim())
        if (title.isBlank()) return null

        val bylineObj = pr["shortBylineText"]?.jsonObject ?: pr["longBylineText"]?.jsonObject
        val uploaderRaw = DescriptionParser.unescapeHtml(readText(bylineObj).orEmpty().trim())
        val uploaderName = cleanPlaylistUploaderName(uploaderRaw)
        val uploaderUrl = extractChannelUrlFromRuns(bylineObj)

        val countText = readText(pr["videoCountText"]?.jsonObject)
            ?: pr["videoCount"]?.jsonPrimitive?.contentOrNull
            ?: ""
        val count = Regex("""\d+""").find(countText.replace(",", "").replace(" ", ""))?.value?.toLongOrNull() ?: -1L
        val thumb = normalizeImageUrl(
            extractBestThumb(
                pr["thumbnails"]?.jsonArray?.firstOrNull()?.jsonObject?.get("thumbnails")?.jsonArray
                    ?: pr["thumbnail"]?.jsonObject?.get("thumbnails")?.jsonArray
                    ?: pr["thumbnailRenderer"]?.jsonObject?.get("playlistVideoThumbnailRenderer")?.jsonObject
                        ?.get("thumbnail")?.jsonObject?.get("thumbnails")?.jsonArray
            )
        )
        val ownerBadges = pr["ownerBadges"]?.toString().orEmpty()
        val isOac = !TopicChannelRules.isTopicChannel(uploaderName) && (
            ownerBadges.contains("OFFICIAL_ARTIST", true) ||
                ownerBadges.contains("AUDIO_BADGE", true)
            )
        val isVerified = isOac || ownerBadges.contains("CHECK", true)

        return PlaylistItemModel(
            id = pid,
            url = "https://www.youtube.com/playlist?list=$pid",
            title = title,
            uploaderName = uploaderName,
            uploaderUrl = uploaderUrl,
            thumbnailUrl = thumb,
            streamCount = count,
            isVerified = isVerified,
            isMix = MixInnertubeHelper.isRealMixPlaylistId(pid),
            isAlbum = PlaylistInnertubeHelper.isAlbumPlaylistId(pid),
            isOfficialArtistChannel = isOac
        )
    }

    fun parseSearchLockupViewModel(
        vm: JsonObject,
        filter: SearchFilter,
        languageCode: String = "az"
    ): FeedEntry? {
        val contentType = vm["contentType"]?.jsonPrimitive?.contentOrNull.orEmpty()
        val contentId = vm["contentId"]?.jsonPrimitive?.contentOrNull.orEmpty()
        val metaVm = vm["metadata"]?.jsonObject?.get("lockupMetadataViewModel")?.jsonObject ?: return null
        val title = DescriptionParser.unescapeHtml(
            metaVm["title"]?.jsonObject?.get("content")?.jsonPrimitive?.contentOrNull.orEmpty().trim()
        )
        if (title.isBlank()) return null

        val rows = metaVm["metadata"]?.jsonObject
            ?.get("contentMetadataViewModel")?.jsonObject
            ?.get("metadataRows")?.jsonArray.orEmpty()

        val rowTexts = rows.map { row ->
            row.jsonObject["metadataParts"]?.jsonArray.orEmpty().mapNotNull { part ->
                val textObj = part.jsonObject["text"]?.jsonObject ?: return@mapNotNull null
                val content = DescriptionParser.unescapeHtml(textObj["content"]?.jsonPrimitive?.contentOrNull.orEmpty().trim())
                    .takeIf { it.isNotBlank() } ?: return@mapNotNull null
                val commandRuns = textObj["commandRuns"]?.jsonArray.orEmpty()
                val cmdEndpoint = commandRuns.firstOrNull()?.jsonObject
                    ?.get("onTap")?.jsonObject
                    ?.get("innertubeCommand")?.jsonObject
                val partUrl = extractChannelUrlFromEndpoint(cmdEndpoint)
                content to partUrl
            }
        }

        val isPlaylistLike = contentType.contains("PLAYLIST", true) ||
            contentType.contains("ALBUM", true) ||
            contentType.contains("PODCAST", true) ||
            contentId.startsWith("PL") ||
            contentId.startsWith("OLAK5uy_") ||
            contentId.startsWith("RD")

        if (isPlaylistLike) {
            if (filter == SearchFilter.VIDEOS || filter == SearchFilter.CHANNELS || filter == SearchFilter.SHORTS) {
                return null
            }
            if (contentId.isBlank()) return null

            var uploaderName = ""
            var uploaderUrl = ""
            for (parts in rowTexts) {
                for ((txt, partUrl) in parts) {
                    val lower = txt.lowercase(Locale.US)
                    if (partUrl.isNotBlank()) {
                        uploaderName = cleanPlaylistUploaderName(txt)
                        uploaderUrl = partUrl
                        break
                    }
                    if (uploaderName.isBlank() &&
                        lower !in GENERIC_LOCKUP_LABELS &&
                        !Regex("""^\d+\s*(?:video|videos|episode|track|tracks|mahni|mahnı).*""", RegexOption.IGNORE_CASE).matches(lower)
                    ) {
                        uploaderName = cleanPlaylistUploaderName(txt)
                    }
                }
                if (uploaderName.isNotBlank() && uploaderUrl.isNotBlank()) break
            }

            if (uploaderUrl.isBlank()) {
                uploaderUrl = extractChannelUrlFromEndpoint(
                    metaVm["image"]?.jsonObject
                        ?.get("decoratedAvatarViewModel")?.jsonObject
                        ?.get("rendererContext")?.jsonObject
                        ?.get("commandContext")?.jsonObject
                        ?.get("onTap")?.jsonObject
                        ?.get("innertubeCommand")?.jsonObject
                )
            }

            val thumbSources = vm["contentImage"]?.jsonObject
                ?.get("collectionThumbnailViewModel")?.jsonObject
                ?.get("primaryThumbnail")?.jsonObject
                ?.get("thumbnailViewModel")?.jsonObject
                ?.get("image")?.jsonObject
                ?.get("sources")?.jsonArray
                ?: vm["contentImage"]?.jsonObject
                    ?.get("thumbnailViewModel")?.jsonObject
                    ?.get("image")?.jsonObject
                    ?.get("sources")?.jsonArray
            val thumb = normalizeImageUrl(extractBestThumb(thumbSources))

            val badgeStr = vm["contentImage"]?.toString().orEmpty()
            val count = Regex("""(\d[\d,\s]*)\s*(?:video|episode|track|mahni|mahnı)""", RegexOption.IGNORE_CASE)
                .find(badgeStr)
                ?.groupValues?.getOrNull(1)
                ?.replace(",", "")
                ?.replace(" ", "")
                ?.toLongOrNull() ?: -1L

            return FeedEntry.PlaylistEntry(
                PlaylistItemModel(
                    id = contentId,
                    url = "https://www.youtube.com/playlist?list=$contentId",
                    title = title,
                    uploaderName = uploaderName,
                    uploaderUrl = uploaderUrl,
                    thumbnailUrl = thumb,
                    streamCount = count,
                    isVerified = metaVm.toString().contains("CHECK", true),
                    isMix = MixInnertubeHelper.isRealMixPlaylistId(contentId),
                    isAlbum = PlaylistInnertubeHelper.isAlbumPlaylistId(contentId) ||
                        contentType.contains("ALBUM", true)
                )
            )
        }

        // Video lockupViewModel
        if (filter == SearchFilter.CHANNELS || filter == SearchFilter.PLAYLISTS) return null
        val vid = contentId.takeIf { it.length == 11 } ?: return null

        val flatParts = rowTexts.flatten()
        val channelPart = flatParts.firstOrNull { (_, url) -> url.isNotBlank() }
            ?: flatParts.firstOrNull { (txt, _) ->
                val l = txt.lowercase(Locale.US)
                !isViewCountMetaText(txt) && !isRelativeDateMetaText(txt) &&
                    !isWatchingMetaText(txt) && l !in GENERIC_LOCKUP_LABELS
            }
        val channelName = channelPart?.first.orEmpty()
        val avatarFromDecorated = metaVm["image"]?.jsonObject
            ?.get("decoratedAvatarViewModel")?.jsonObject
            ?.get("avatar")?.jsonObject
            ?.get("avatarViewModel")?.jsonObject
            ?.get("image")?.jsonObject
            ?.get("sources")?.jsonArray
        val avatarFromStack = metaVm["image"]?.jsonObject
            ?.get("avatarStackViewModel")?.jsonObject
            ?.get("avatars")?.jsonArray
            ?.firstOrNull()?.jsonObject
            ?.get("avatarViewModel")?.jsonObject
            ?.get("image")?.jsonObject
            ?.get("sources")?.jsonArray
        val channelAvatar = normalizeImageUrl(extractBestThumb(avatarFromDecorated ?: avatarFromStack))
        val channelUrl = channelPart?.second.orEmpty().ifBlank {
            extractChannelUrlFromEndpoint(
                metaVm["image"]?.jsonObject
                    ?.get("decoratedAvatarViewModel")?.jsonObject
                    ?.get("rendererContext")?.jsonObject
                    ?.get("commandContext")?.jsonObject
                    ?.get("onTap")?.jsonObject
                    ?.get("innertubeCommand")?.jsonObject
                    ?: metaVm["image"]?.jsonObject
                        ?.get("avatarStackViewModel")?.jsonObject
                        ?.get("rendererContext")?.jsonObject
                        ?.get("commandContext")?.jsonObject
                        ?.get("onTap")?.jsonObject
                        ?.get("innertubeCommand")?.jsonObject
            )
        }

        val viewsRaw = flatParts.firstOrNull { (t, _) ->
            isViewCountMetaText(t) || isWatchingMetaText(t)
        }?.first.orEmpty()
        val dateRaw = flatParts.firstOrNull { (t, _) ->
            isRelativeDateMetaText(t)
        }?.first.orEmpty()
        val isLive = isWatchingMetaText(viewsRaw)
        val viewCount = parseCompactCount(viewsRaw, languageCode)
        val thumbVm = vm["contentImage"]?.jsonObject?.get("thumbnailViewModel")?.jsonObject
        val (bestThumb, aspect) = extractBestThumbAndAspect(thumbVm?.get("image")?.jsonObject?.get("sources")?.jsonArray)
        val durationText = findBadgeText(thumbVm).orEmpty()
        val durationSec = TopicChannelRules.parseDurationSeconds(durationText)
        val isShort = (contentType.contains("SHORT", true) || vm.toString().contains("reelWatchEndpoint", true)) &&
            (durationSec == 0L || durationSec <= ShortsEligibilityRules.MAX_SHORTS_DURATION_SECONDS)

        if (filter == SearchFilter.SHORTS && !isShort) return null
        if (filter == SearchFilter.VIDEOS && isShort) return null

        val metaStr = metaVm.toString()
        val isTopic = TopicChannelRules.isTopicChannel(channelName)
        val isOac = metaStr.contains("AUDIO_BADGE", true) || metaStr.contains("OFFICIAL_ARTIST", true)
        val isVerified = isOac || metaStr.contains("CHECK", true) || metaStr.contains("VERIFIED", true)

        return FeedEntry.VideoEntry(
            VideoItem(
                id = vid,
                url = if (isShort) "https://www.youtube.com/shorts/$vid" else "https://www.youtube.com/watch?v=$vid",
                title = title,
                channelName = channelName,
                channelUrl = channelUrl,
                channelAvatarUrl = channelAvatar,
                thumbnailUrl = normalizeImageUrl(bestThumb).ifBlank { "https://i.ytimg.com/vi/$vid/hqdefault.jpg" },
                viewCount = viewCount,
                viewCountText = if (viewCount >= 0L) AzFormatters.formatViews(viewCount, isLive, languageCode) else viewsRaw,
                uploadDateText = AzFormatters.formatRelativeText(dateRaw, languageCode = languageCode),
                durationSeconds = durationSec,
                durationText = if (isLive && durationText.isBlank()) AzFormatters.formatDuration(0L, true, languageCode) else durationText,
                isShort = isShort,
                isLive = isLive,
                isVerified = isVerified,
                isTopicMusic = isTopic,
                aspectRatio = aspect,
                isOfficialArtistChannel = !isTopic && isOac
            )
        )
    }

    private fun parseSearchShortsLockup(vm: JsonObject, languageCode: String): VideoItem? {
        val onTapCmd = vm["onTap"]?.jsonObject?.get("innertubeCommand")?.jsonObject
        val watchEp = onTapCmd?.get("reelWatchEndpoint")?.jsonObject ?: onTapCmd?.get("watchEndpoint")?.jsonObject
        val navUrl = onTapCmd?.get("commandMetadata")?.jsonObject
            ?.get("webCommandMetadata")?.jsonObject
            ?.get("url")?.jsonPrimitive?.contentOrNull.orEmpty()
        val entityId = vm["entityId"]?.jsonPrimitive?.contentOrNull.orEmpty()

        val vid = watchEp?.get("videoId")?.jsonPrimitive?.contentOrNull?.takeIf { it.isNotBlank() }
            ?: Regex("""/shorts/([a-zA-Z0-9_-]{11})""").find(navUrl)?.groupValues?.getOrNull(1)
            ?: entityId.removePrefix("shorts-shelf-item-").takeIf { it.length == 11 }
            ?: return null

        val overlay = vm["overlayMetadata"]?.jsonObject
        val rawTitle = overlay?.get("primaryText")?.jsonObject?.get("content")?.jsonPrimitive?.contentOrNull
            ?: vm["accessibilityText"]?.jsonPrimitive?.contentOrNull?.substringBefore(",")
            ?: ""
        val title = DescriptionParser.unescapeHtml(rawTitle.trim()).ifBlank { "YouTube Shorts" }
        val viewsRaw = overlay?.get("secondaryText")?.jsonObject?.get("content")?.jsonPrimitive?.contentOrNull.orEmpty()
        val viewCount = parseCompactCount(viewsRaw, languageCode)
        val thumbSources = vm["thumbnailViewModel"]?.jsonObject
            ?.get("thumbnailViewModel")?.jsonObject
            ?.get("image")?.jsonObject
            ?.get("sources")?.jsonArray
            ?: watchEp?.get("thumbnail")?.jsonObject?.get("thumbnails")?.jsonArray
        val (thumb, aspect) = extractBestThumbAndAspect(thumbSources)

        return VideoItem(
            id = vid,
            url = "https://www.youtube.com/shorts/$vid",
            title = title,
            channelName = "",
            channelUrl = "",
            channelAvatarUrl = "",
            thumbnailUrl = normalizeImageUrl(thumb).ifBlank { "https://i.ytimg.com/vi/$vid/hqdefault.jpg" },
            viewCount = viewCount,
            viewCountText = if (viewCount >= 0L) AzFormatters.formatViews(viewCount, false, languageCode) else viewsRaw,
            uploadDateText = "",
            durationSeconds = 30L,
            durationText = "",
            isShort = true,
            aspectRatio = aspect ?: (9f / 16f)
        )
    }

    private fun parseSearchReelItem(r: JsonObject, languageCode: String): VideoItem? {
        val vid = r["videoId"]?.jsonPrimitive?.contentOrNull?.takeIf { it.isNotBlank() } ?: return null
        val title = DescriptionParser.unescapeHtml(readText(r["headline"]?.jsonObject).orEmpty().trim()).ifBlank { "YouTube Shorts" }
        val viewTextRaw = DescriptionParser.unescapeHtml(readText(r["viewCountText"]?.jsonObject).orEmpty())
        val viewCount = parseCompactCount(viewTextRaw, languageCode)
        val bylineObj = r["shortBylineText"]?.jsonObject ?: r["longBylineText"]?.jsonObject
        val channelName = DescriptionParser.unescapeHtml(readText(bylineObj).orEmpty().trim())
        val channelUrl = extractChannelUrlFromRuns(bylineObj)
        val avatar = normalizeImageUrl(
            extractBestThumb(
                r["channelThumbnailSupportedRenderers"]?.jsonObject
                    ?.get("channelThumbnailWithLinkRenderer")?.jsonObject
                    ?.get("thumbnail")?.jsonObject
                    ?.get("thumbnails")?.jsonArray
            )
        )
        val (thumb, aspect) = extractBestThumbAndAspect(r["thumbnail"]?.jsonObject?.get("thumbnails")?.jsonArray)
        return VideoItem(
            id = vid,
            url = "https://www.youtube.com/shorts/$vid",
            title = title,
            channelName = channelName,
            channelUrl = channelUrl,
            channelAvatarUrl = avatar,
            thumbnailUrl = normalizeImageUrl(thumb).ifBlank { "https://i.ytimg.com/vi/$vid/hqdefault.jpg" },
            viewCount = viewCount,
            viewCountText = if (viewCount >= 0L) AzFormatters.formatViews(viewCount, false, languageCode) else viewTextRaw,
            uploadDateText = AzFormatters.formatRelativeText(readText(r["publishedTimeText"]?.jsonObject), languageCode = languageCode),
            durationSeconds = 30L,
            durationText = "",
            isShort = true,
            aspectRatio = aspect ?: (9f / 16f)
        )
    }

    private fun cleanPlaylistUploaderName(raw: String): String {
        val trimmed = raw.trim()
        return when {
            trimmed.startsWith("by ", ignoreCase = true) -> trimmed.substring(3).trim()
            trimmed.endsWith(" tərəfindən", ignoreCase = true) -> trimmed.removeSuffix("tərəfindən").trim()
            else -> trimmed
        }
    }

    private fun extractChannelUrlFromRuns(obj: JsonObject?): String {
        val runs = obj?.get("runs")?.jsonArray ?: return ""
        for (el in runs) {
            val nav = el.jsonObject["navigationEndpoint"]?.jsonObject ?: continue
            val url = extractChannelUrlFromEndpoint(nav)
            if (url.isNotBlank()) return url
        }
        return ""
    }

    private fun extractChannelUrlFromEndpoint(nav: JsonObject?): String {
        if (nav == null) return ""
        val browse = nav["browseEndpoint"]?.jsonObject
        val browseId = browse?.get("browseId")?.jsonPrimitive?.contentOrNull.orEmpty()
        if (browseId.startsWith("UC")) {
            return "https://www.youtube.com/channel/$browseId"
        }
        val canonical = browse?.get("canonicalBaseUrl")?.jsonPrimitive?.contentOrNull.orEmpty()
        if (canonical.startsWith("/@") || canonical.startsWith("/channel/")) {
            return "https://www.youtube.com$canonical"
        }
        val webUrl = nav["commandMetadata"]?.jsonObject
            ?.get("webCommandMetadata")?.jsonObject
            ?.get("url")?.jsonPrimitive?.contentOrNull.orEmpty()
        if (webUrl.startsWith("/@") || webUrl.startsWith("/channel/")) {
            return "https://www.youtube.com$webUrl"
        }
        return ""
    }

    private fun findBadgeText(el: JsonElement?): String? {
        return when (el) {
            is JsonObject -> {
                el["thumbnailBadgeViewModel"]?.jsonObject?.get("text")?.jsonPrimitive?.contentOrNull
                    ?.takeIf { it.contains(":") }
                    ?: el.values.firstNotNullOfOrNull { findBadgeText(it) }
            }
            is JsonArray -> el.firstNotNullOfOrNull { findBadgeText(it) }
            else -> null
        }
    }

    private fun isViewCountMetaText(text: String): Boolean {
        val l = text.lowercase(Locale.US)
        return l.contains("view") ||
            l.contains("baxış") ||
            l.contains("baxis") ||
            l.contains("görüntüleme") ||
            l.contains("goruntuleme") ||
            l.contains("izlenme") ||
            l.contains("просм") ||
            l.contains("vues") ||
            l.contains("aufruf") ||
            l.contains("vistas") ||
            l.contains("перегл") ||
            l.contains("marta") ||
            l.contains("қаралым") ||
            l.contains("مشاهد")
    }

    private fun isWatchingMetaText(text: String): Boolean {
        val l = text.lowercase(Locale.US)
        return l.contains("watching") ||
            l.contains("izləy") ||
            l.contains("izleyici") ||
            l.contains("baxır") ||
            l.contains("baxir") ||
            l.contains("зрител")
    }

    private fun isRelativeDateMetaText(text: String): Boolean {
        val l = text.lowercase(Locale.US)
        return l.contains("ago") ||
            l.contains("əvvəl") ||
            l.contains("evvel") ||
            l.contains("önce") ||
            l.contains("once") ||
            l.contains("назад") ||
            l.contains("тому") ||
            l.contains("vor ") ||
            l.contains("il y a") ||
            l.contains("hace ") ||
            l.contains("oldin") ||
            l.contains("бұрын") ||
            l.contains("قبل")
    }

    private fun parseCompactCount(raw: String, languageCode: String = ""): Long =
        AzFormatters.parseCompactCount(raw, languageCode)

    private fun normalizeImageUrl(url: String): String {
        val trimmed = url.trim()
        return when {
            trimmed.startsWith("//") -> "https:$trimmed"
            else -> trimmed
        }
    }

    private fun postInnertubeSearch(body: String, countryCode: String, languageCode: String): String? {
        return postInnertubeEndpoint("search", body)
    }

    private fun postMusicInnertubeEndpoint(
        endpoint: String,
        body: String,
        httpClient: OkHttpClient = ShortsInnertubeHelper.sharedHttpClient
    ): String? {
        val downloader = NewPipe.getDownloader()
        val url = "https://music.youtube.com/youtubei/v1/$endpoint?prettyPrint=false"
        val headers = mapOf(
            "Content-Type" to listOf("application/json"),
            "User-Agent" to listOf(StreamClientHelper.UA_WEB),
            "Origin" to listOf("https://music.youtube.com"),
            "Referer" to listOf("https://music.youtube.com/charts"),
            "X-YouTube-Client-Name" to listOf("67"),
            "X-YouTube-Client-Version" to listOf(REMIX_VERSION)
        )
        return try {
            if (downloader != null) {
                val resp = downloader.execute(
                    Request("POST", url, headers, body.toByteArray(Charsets.UTF_8), null, false)
                )
                if (resp.responseCode() == 200) resp.responseBody() else null
            } else {
                val mediaType = "application/json; charset=utf-8".toMediaType()
                val req = okhttp3.Request.Builder()
                    .url(url)
                    .post(body.toRequestBody(mediaType))
                    .header("User-Agent", StreamClientHelper.UA_WEB)
                    .header("Origin", "https://music.youtube.com")
                    .header("Referer", "https://music.youtube.com/charts")
                    .header("X-YouTube-Client-Name", "67")
                    .header("X-YouTube-Client-Version", REMIX_VERSION)
                    .build()
                httpClient.newCall(req).execute().use { resp ->
                    if (resp.isSuccessful) resp.body?.string() else null
                }
            }
        } catch (e: Exception) {
            runCatching { Log.w(TAG, "Music InnerTube $endpoint failed: ${e.message}") }
            null
        }
    }

    private fun postInnertubeEndpoint(
        endpoint: String,
        body: String,
        referer: String = "https://www.youtube.com/",
        httpClient: OkHttpClient = ShortsInnertubeHelper.sharedHttpClient
    ): String? {
        val downloader = NewPipe.getDownloader()
        val url = "https://www.youtube.com/youtubei/v1/$endpoint?prettyPrint=false"
        val headers = mapOf(
            "Content-Type" to listOf("application/json"),
            "User-Agent" to listOf(StreamClientHelper.UA_WEB),
            "Origin" to listOf("https://www.youtube.com"),
            "Referer" to listOf(referer),
            "X-YouTube-Client-Name" to listOf("1"),
            "X-YouTube-Client-Version" to listOf(WEB_VERSION)
        )
        return try {
            if (downloader != null) {
                val resp = downloader.execute(
                    Request(
                        "POST",
                        url,
                        headers,
                        body.toByteArray(Charsets.UTF_8),
                        null,
                        false
                    )
                )
                if (resp.responseCode() == 200) resp.responseBody() else null
            } else {
                val mediaType = "application/json; charset=utf-8".toMediaType()
                val req = okhttp3.Request.Builder()
                    .url(url)
                    .post(body.toRequestBody(mediaType))
                    .header("User-Agent", StreamClientHelper.UA_WEB)
                    .header("Origin", "https://www.youtube.com")
                    .header("Referer", referer)
                    .header("X-YouTube-Client-Name", "1")
                    .header("X-YouTube-Client-Version", WEB_VERSION)
                    .build()
                httpClient.newCall(req).execute().use { resp ->
                    if (resp.isSuccessful) resp.body?.string() else null
                }
            }
        } catch (e: Exception) {
            runCatching { Log.w(TAG, "InnerTube $endpoint failed: ${e.message}") }
            null
        }
    }

    private fun extractBestThumb(thumbs: JsonArray?): String = extractBestThumbAndAspect(thumbs).first

    private fun extractBestThumbAndAspect(thumbs: JsonArray?): Pair<String, Float?> {
        if (thumbs == null || thumbs.isEmpty()) return "" to null
        var bestUrl = ""
        var bestWidth = 0
        var bestHeight = 0
        thumbs.forEach { el ->
            val obj = el as? JsonObject ?: return@forEach
            val url = obj["url"]?.jsonPrimitive?.contentOrNull.orEmpty()
            val w = obj["width"]?.jsonPrimitive?.intOrNull ?: 0
            val h = obj["height"]?.jsonPrimitive?.intOrNull ?: 0
            if (url.isNotBlank() && w >= bestWidth) {
                bestUrl = if (url.startsWith("//")) "https:$url" else url
                bestWidth = w
                bestHeight = h
            }
        }
        if (bestUrl.isBlank()) {
            val raw = (thumbs.lastOrNull() as? JsonObject)?.get("url")?.jsonPrimitive?.contentOrNull.orEmpty()
            bestUrl = if (raw.startsWith("//")) "https:$raw" else raw
        }
        val aspect = if (bestWidth > 0 && bestHeight > 0 && (bestHeight > bestWidth || bestWidth == bestHeight)) {
            bestWidth.toFloat() / bestHeight.toFloat()
        } else {
            null
        }
        return bestUrl to aspect
    }

    private fun readText(obj: JsonObject?): String? {
        if (obj == null) return null
        (obj["simpleText"] as? kotlinx.serialization.json.JsonPrimitive)?.contentOrNull?.let { return it }
        val runs = obj["runs"] as? JsonArray ?: return null
        val joined = runs.joinToString("") {
            ((it as? JsonObject)?.get("text") as? kotlinx.serialization.json.JsonPrimitive)?.contentOrNull.orEmpty()
        }.trim()
        return joined.takeIf { it.isNotBlank() }
    }

    private fun kotlinx.serialization.json.JsonObjectBuilder.putContext(
        languageCode: String,
        countryCode: String
    ) {
        putJsonObject("context") {
            putJsonObject("client") {
                put("clientName", "WEB")
                put("clientVersion", WEB_VERSION)
                put("hl", languageCode.ifBlank { "az" })
                put("gl", countryCode.ifBlank { "AZ" }.uppercase(Locale.US))
            }
        }
    }
}
