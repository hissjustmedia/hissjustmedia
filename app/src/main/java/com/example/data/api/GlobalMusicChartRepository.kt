package com.example.data.api

import android.util.Log
import com.example.data.extractor.NewPipeRepository
import com.example.data.extractor.SearchInnertubeHelper
import com.example.data.extractor.StreamClientHelper
import com.example.data.extractor.TopicChannelRules
import com.example.data.model.AzFormatters
import com.example.data.model.FeedEntry
import com.example.data.model.GlobalMusicChartItem
import com.example.data.model.GlobalMusicChartState
import com.example.data.model.MusicVideoClassifier
import com.example.data.model.SearchFilter
import com.example.data.model.VideoItem
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonObject
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import java.util.concurrent.atomic.AtomicBoolean

class GlobalMusicChartRepository(
    private val dataApiRepository: YouTubeDataApiRepository,
    private val newPipeRepository: NewPipeRepository,
    private val httpClient: OkHttpClient
) {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val refreshMutex = Mutex()
    private val started = AtomicBoolean(false)
    private val json = Json { ignoreUnknownKeys = true }

    private val _state = MutableStateFlow(GlobalMusicChartState())
    val state: StateFlow<GlobalMusicChartState> = _state.asStateFlow()

    fun ensureStarted() {
        if (started.compareAndSet(false, true)) {
            scope.launch {
                while (isActive) {
                    runCatching { refreshIfStale() }
                    val now = System.currentTimeMillis()
                    val waitMs = (_state.value.nextRefreshAtMs - now).coerceIn(15_000L, REFRESH_INTERVAL_MS)
                    delay(waitMs)
                }
            }
        }
    }

    suspend fun refreshIfStale() {
        val current = _state.value
        val now = System.currentTimeMillis()
        if (current.items.isEmpty() || current.nextRefreshAtMs <= 0L || now >= current.nextRefreshAtMs) {
            refresh(force = false)
        }
    }

    suspend fun refresh(force: Boolean = false) = withContext(Dispatchers.IO) {
        refreshMutex.withLock {
            val current = _state.value
            val now = System.currentTimeMillis()
            if (!force && current.items.isNotEmpty() && now < current.nextRefreshAtMs) {
                return@withLock
            }

            _state.update { it.copy(isLoading = true, errorMessage = null) }

            val result = fetchTop100VideosOrdered()
            val updatedAt = System.currentTimeMillis()
            result.onSuccess { videos ->
                val ranked = videos.take(MAX_ITEMS).mapIndexed { index, video ->
                    GlobalMusicChartItem(
                        rank = index + 1,
                        video = video
                    )
                }
                if (ranked.isNotEmpty()) {
                    _state.value = GlobalMusicChartState(
                        items = ranked,
                        lastUpdatedMs = updatedAt,
                        nextRefreshAtMs = updatedAt + REFRESH_INTERVAL_MS,
                        isLoading = false,
                        errorMessage = null
                    )
                } else {
                    val prev = _state.value
                    _state.value = if (prev.items.isNotEmpty()) {
                        prev.copy(
                            nextRefreshAtMs = updatedAt + REFRESH_INTERVAL_MS,
                            isLoading = false,
                            errorMessage = null
                        )
                    } else {
                        GlobalMusicChartState(
                            items = emptyList(),
                            lastUpdatedMs = -1L,
                            nextRefreshAtMs = updatedAt + RETRY_INTERVAL_MS,
                            isLoading = false,
                            errorMessage = "Qlobal TOP 100 siyahısı hazırda əlçatan deyil."
                        )
                    }
                }
            }.onFailure { err ->
                Log.w(TAG, "Global TOP 100 fetch failed: ${err.message}")
                val prev = _state.value
                _state.value = if (prev.items.isNotEmpty()) {
                    prev.copy(
                        nextRefreshAtMs = updatedAt + REFRESH_INTERVAL_MS,
                        isLoading = false,
                        errorMessage = null
                    )
                } else {
                    GlobalMusicChartState(
                        items = emptyList(),
                        lastUpdatedMs = -1L,
                        nextRefreshAtMs = updatedAt + RETRY_INTERVAL_MS,
                        isLoading = false,
                        errorMessage = err.message ?: "Qlobal TOP 100 məlumatları yüklənə bilmədi."
                    )
                }
            }
        }
    }

    private suspend fun fetchTop100VideosOrdered(): Result<List<VideoItem>> {
        // 1. Try YouTube Data API v3 first when configured & within quota (gives exact views + timestamps + metadata)
        if (dataApiRepository.isDataApiUsable()) {
            val apiResult = dataApiRepository.fetchPlaylistAllItemsOrdered(
                playlistId = GLOBAL_TOP_100_PLAYLIST_ID,
                maxItems = MAX_ITEMS
            )
            val apiVideos = apiResult.getOrNull().orEmpty()
            if (apiVideos.isNotEmpty()) {
                return Result.success(apiVideos.take(MAX_ITEMS))
            }
        }

        // 2. Innertube WEB /browse fallback for playlist VLPL4fGSI1pDJn5kI81J1fYWK5eZRl1zJ5kM
        val innertubeResult = runCatching { fetchPlaylistViaInnertubeBrowse(GLOBAL_TOP_100_PLAYLIST_ID) }
        val innertubeVideos = innertubeResult.getOrNull().orEmpty()
        if (innertubeVideos.isNotEmpty()) {
            val enriched = dataApiRepository.enrichVideosWithOac(innertubeVideos.take(MAX_ITEMS))
            return Result.success(enriched)
        }

        // 3. NewPipe PlaylistInfo fallback (+ pagination up to 100)
        val newPipeVideos = runCatching {
            val playlistUrl = GLOBAL_TOP_100_PLAYLIST_URL
            val firstPage = newPipeRepository.fetchPlaylistDetails(playlistUrl, "US", "en", null).getOrThrow()
            val accumulated = firstPage.videos.toMutableList()
            var nextPage = firstPage.nextPage
            var guard = 0
            while (nextPage != null && accumulated.size < MAX_ITEMS && guard < 4) {
                guard++
                val more = newPipeRepository.fetchPlaylistDetails(playlistUrl, "US", "en", nextPage).getOrNull()
                    ?: break
                if (more.videos.isEmpty()) break
                more.videos.forEach { v ->
                    if (accumulated.size < MAX_ITEMS && accumulated.none { it.id == v.id }) {
                        accumulated.add(v)
                    }
                }
                nextPage = more.nextPage
            }
            accumulated.toList()
        }.getOrNull().orEmpty()

        return if (newPipeVideos.isNotEmpty()) {
            Result.success(dataApiRepository.enrichVideosWithOac(newPipeVideos.take(MAX_ITEMS)))
        } else {
            Result.failure(
                innertubeResult.exceptionOrNull()
                    ?: Exception("Qlobal TOP 100 playlist məlumatları yüklənə bilmədi.")
            )
        }
    }

    private fun fetchPlaylistViaInnertubeBrowse(playlistId: String): List<VideoItem> {
        val collected = mutableListOf<VideoItem>()
        val seenIds = HashSet<String>()
        var continuationToken: String? = null
        var pageCount = 0

        while (collected.size < MAX_ITEMS && pageCount < 4) {
            pageCount++
            val bodyJson = buildJsonObject {
                putJsonObject("context") {
                    putJsonObject("client") {
                        put("clientName", "WEB")
                        put("clientVersion", WEB_VERSION)
                        put("hl", "en")
                        put("gl", "US")
                    }
                }
                if (continuationToken == null) {
                    put("browseId", "VL$playlistId")
                } else {
                    put("continuation", continuationToken)
                }
            }.toString()

            val request = Request.Builder()
                .url("https://www.youtube.com/youtubei/v1/browse?prettyPrint=false")
                .header("Content-Type", "application/json")
                .header("User-Agent", StreamClientHelper.UA_WEB)
                .header("Origin", "https://www.youtube.com")
                .header("Referer", "https://www.youtube.com/playlist?list=$playlistId")
                .header("X-YouTube-Client-Name", "1")
                .header("X-YouTube-Client-Version", WEB_VERSION)
                .post(bodyJson.toRequestBody("application/json; charset=utf-8".toMediaType()))
                .build()

            val responseBody = httpClient.newCall(request).execute().use { resp ->
                if (!resp.isSuccessful) {
                    throw IllegalStateException("Innertube HTTP ${resp.code}")
                }
                resp.body?.string().orEmpty()
            }

            if (responseBody.isBlank()) break
            val (pageVideos, nextToken) = parsePlaylistViaInnertubeJson(responseBody, seenIds)
            var addedThisPage = 0
            pageVideos.forEach { video ->
                if (collected.size < MAX_ITEMS) {
                    collected.add(video)
                    addedThisPage++
                }
            }

            if (nextToken.isNullOrBlank() || nextToken == continuationToken || addedThisPage == 0) {
                break
            }
            continuationToken = nextToken
        }

        return collected
    }

    internal fun parsePlaylistViaInnertubeJson(
        responseBody: String,
        seenIds: MutableSet<String> = HashSet()
    ): Pair<List<VideoItem>, String?> {
        if (responseBody.isBlank()) return emptyList<VideoItem>() to null
        val root = runCatching { json.parseToJsonElement(responseBody) }.getOrNull()
            ?: return emptyList<VideoItem>() to null
        val added = mutableListOf<VideoItem>()

        val playlistRenderers = mutableListOf<JsonObject>()
        collectObjectsByKey(root, "playlistVideoRenderer", playlistRenderers)
        playlistRenderers.forEach { renderer ->
            val video = parsePlaylistVideoRenderer(renderer) ?: return@forEach
            if (seenIds.add(video.id)) {
                added.add(video)
            }
        }

        val lockups = mutableListOf<JsonObject>()
        collectObjectsByKey(root, "lockupViewModel", lockups)
        lockups.forEach { vm ->
            val entry = SearchInnertubeHelper.parseSearchLockupViewModel(vm, SearchFilter.VIDEOS, "az")
            val video = (entry as? FeedEntry.VideoEntry)?.video ?: return@forEach
            val isMusic = !video.isShort && !video.isLive
            val finalVideo = if (isMusic != video.isMusicVideo) video.copy(isMusicVideo = isMusic) else video
            if (seenIds.add(finalVideo.id)) {
                added.add(finalVideo)
            }
        }

        val nextToken = extractFirstContinuationToken(root)
        return added to nextToken
    }

    private fun parsePlaylistVideoRenderer(renderer: JsonObject): VideoItem? {
        val videoId = renderer["videoId"]?.jsonPrimitive?.contentOrNull?.takeIf { it.isNotBlank() }
            ?: return null
        val title = readText(renderer["title"]?.jsonObject).orEmpty().trim()
        if (title.isBlank()) return null

        val bylineObj = renderer["shortBylineText"]?.jsonObject ?: renderer["longBylineText"]?.jsonObject
        val bylineRuns = bylineObj?.get("runs")?.jsonArray
        val firstRun = bylineRuns?.firstOrNull()?.jsonObject
        val channelName = readText(bylineObj).orEmpty().trim()
        val channelId = firstRun?.get("navigationEndpoint")?.jsonObject
            ?.get("browseEndpoint")?.jsonObject
            ?.get("browseId")?.jsonPrimitive?.contentOrNull
            .orEmpty()
        val channelUrl = if (channelId.isNotBlank()) "https://www.youtube.com/channel/$channelId" else ""

        val thumbs = renderer["thumbnail"]?.jsonObject?.get("thumbnails")?.jsonArray
        val thumbUrl = thumbs?.lastOrNull()?.jsonObject?.get("url")?.jsonPrimitive?.contentOrNull
            ?.let { if (it.startsWith("//")) "https:$it" else it }
            ?.takeIf { it.isNotBlank() }
            ?: "https://i.ytimg.com/vi/$videoId/hqdefault.jpg"

        val lengthSeconds = renderer["lengthSeconds"]?.jsonPrimitive?.contentOrNull?.toLongOrNull() ?: 0L
        val lengthText = readText(renderer["lengthText"]?.jsonObject).orEmpty().trim()
        val resolvedDurationText = lengthText.ifBlank { AzFormatters.formatDuration(lengthSeconds, false) }

        val videoInfoRuns = renderer["videoInfo"]?.jsonObject?.get("runs")?.jsonArray.orEmpty()
        var viewCount = -1L
        var uploadText = ""
        videoInfoRuns.forEach { el ->
            val txt = el.jsonObject["text"]?.jsonPrimitive?.contentOrNull.orEmpty().trim()
            if (txt.isBlank() || txt == "•") return@forEach
            val lowerTxt = txt.lowercase(java.util.Locale.US)
            if (viewCount < 0L && (
                    lowerTxt.contains("view") ||
                        lowerTxt.contains("bax") ||
                        lowerTxt.contains("görüntüleme") ||
                        lowerTxt.contains("izlenme") ||
                        lowerTxt.contains("просм")
                    )
            ) {
                viewCount = AzFormatters.parseCompactCount(txt).let { if (it >= 0L) it else parseCompactViews(txt) }
            } else if (uploadText.isBlank() && (
                    lowerTxt.contains("ago") ||
                        lowerTxt.contains("əvvəl") ||
                        lowerTxt.contains("önce") ||
                        lowerTxt.contains("назад")
                    )
            ) {
                uploadText = AzFormatters.formatRelativeText(txt)
            }
        }
        val viewCountText = if (viewCount >= 0L) AzFormatters.formatViews(viewCount, false) else ""
        val isTopic = TopicChannelRules.isTopicChannel(channelName)
        val isMusic = MusicVideoClassifier.isReliableMusicVideo(
            title = title,
            channelName = channelName,
            isTopicMusic = isTopic,
            durationSeconds = lengthSeconds
        )

        return VideoItem(
            id = videoId,
            url = "https://www.youtube.com/watch?v=$videoId",
            title = title,
            channelName = channelName,
            channelUrl = channelUrl,
            channelAvatarUrl = "",
            thumbnailUrl = thumbUrl,
            viewCount = viewCount,
            viewCountText = viewCountText,
            uploadDateText = uploadText,
            durationSeconds = lengthSeconds,
            durationText = resolvedDurationText,
            isShort = false,
            isLive = false,
            isVerified = false,
            isTopicMusic = isTopic,
            isMusicVideo = isMusic
        )
    }

    private fun parseCompactViews(raw: String): Long = AzFormatters.parseCompactCount(raw)

    private fun extractFirstContinuationToken(root: JsonElement): String? {
        val tokens = mutableListOf<String>()
        collectContinuationTokens(root, tokens)
        return tokens.firstOrNull { it.isNotBlank() }
    }

    private fun collectContinuationTokens(element: JsonElement, out: MutableList<String>) {
        when (element) {
            is JsonObject -> {
                element["continuationCommand"]?.jsonObject
                    ?.get("token")?.jsonPrimitive?.contentOrNull
                    ?.let { out.add(it) }
                element.values.forEach { collectContinuationTokens(it, out) }
            }
            is JsonArray -> element.forEach { collectContinuationTokens(it, out) }
            else -> Unit
        }
    }

    private fun collectObjectsByKey(
        element: JsonElement,
        targetKey: String,
        out: MutableList<JsonObject>
    ) {
        when (element) {
            is JsonObject -> {
                element[targetKey]?.jsonObject?.let { out.add(it) }
                element.values.forEach { collectObjectsByKey(it, targetKey, out) }
            }
            is JsonArray -> element.forEach { collectObjectsByKey(it, targetKey, out) }
            else -> Unit
        }
    }

    private fun readText(obj: JsonObject?): String? {
        if (obj == null) return null
        obj["simpleText"]?.jsonPrimitive?.contentOrNull?.let { return it }
        val runs = obj["runs"]?.jsonArray ?: return null
        return runs.joinToString("") { it.jsonObject["text"]?.jsonPrimitive?.contentOrNull.orEmpty() }
    }

    companion object {
        private const val TAG = "GlobalMusicChartRepo"
        const val GLOBAL_TOP_100_PLAYLIST_ID = "PL4fGSI1pDJn5kI81J1fYWK5eZRl1zJ5kM"
        const val GLOBAL_TOP_100_PLAYLIST_URL =
            "https://www.youtube.com/playlist?list=$GLOBAL_TOP_100_PLAYLIST_ID"
        const val REFRESH_INTERVAL_MS = 5 * 60 * 1000L
        private const val RETRY_INTERVAL_MS = 60 * 1000L
        const val MAX_ITEMS = 100
        private const val WEB_VERSION = "2.20250219.01.00"
    }
}
