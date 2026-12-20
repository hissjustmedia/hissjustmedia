package com.example.data.extractor

import android.util.Log
import com.example.data.model.AzFormatters
import com.example.data.model.DescriptionParser
import com.example.data.model.MusicVideoClassifier
import com.example.data.model.PlaylistDetailsData
import com.example.data.model.PlaylistItemModel
import com.example.data.model.ShortsEligibilityRules
import com.example.data.model.VideoItem
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.longOrNull
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonObject
import okhttp3.OkHttpClient
import org.schabi.newpipe.extractor.NewPipe
import org.schabi.newpipe.extractor.downloader.Request
import java.util.Locale

data class RawShortCandidate(
    val videoId: String,
    val title: String = "",
    val channelName: String = "",
    val channelId: String = "",
    val channelAvatarUrl: String = "",
    val thumbnailUrl: String = "",
    val viewCountText: String = "",
    val viewCount: Long = -1L,
    val likeCount: Long = -1L,
    val uploadDateText: String = "",
    val durationSeconds: Long = 0L,
    val aspectRatio: Float? = null,
    val sequenceParams: String? = null,
    val isLive: Boolean = false
)

data class ShortsInnertubePage(
    val candidates: List<RawShortCandidate>,
    val nextContinuation: String?
)

data class ListeningSeed(
    val videoId: String,
    val title: String,
    val channelName: String
)

object ShortsInnertubeHelper {

    private const val WEB_VERSION = "2.20260401.01.00"
    private const val TAG = "YouTubeGoShorts"
    private val json = Json { ignoreUnknownKeys = true }

    fun fetchOfficialShortsFeed(
        countryCode: String,
        languageCode: String,
        continuationToken: String? = null,
        targetCount: Int = 18
    ): ShortsInnertubePage {
        val collected = linkedMapOf<String, RawShortCandidate>()
        var currentContinuation = continuationToken
        var seedSequenceParams: String? = null

        if (currentContinuation.isNullOrBlank()) {
            val browseJson = postInnertube(
                endpoint = "browse",
                countryCode = countryCode,
                languageCode = languageCode,
                body = buildJsonObject {
                    putContext(languageCode, countryCode)
                    put("browseId", "FEshorts")
                }.toString()
            )
            if (browseJson != null) {
                val parsed = parseShortsFeedJson(browseJson)
                parsed.candidates.forEach { cand ->
                    collected.putIfAbsent(cand.videoId, cand)
                    if (seedSequenceParams == null && !cand.sequenceParams.isNullOrBlank()) {
                        seedSequenceParams = cand.sequenceParams
                    }
                }
                currentContinuation = parsed.nextContinuation
            }
            if (collected.isEmpty() && currentContinuation.isNullOrBlank() && seedSequenceParams.isNullOrBlank()) {
                seedSequenceParams = "CA8%3D"
            }
        }

        // Fetch additional sequence batches via reel_watch_sequence so each page has diverse Shorts
        var steps = 0
        while (collected.size < targetCount && steps < 4 &&
            (!currentContinuation.isNullOrBlank() || !seedSequenceParams.isNullOrBlank())
        ) {
            steps++
            val seqJson = postInnertube(
                endpoint = "reel/reel_watch_sequence",
                countryCode = countryCode,
                languageCode = languageCode,
                body = buildJsonObject {
                    putContext(languageCode, countryCode)
                    if (!currentContinuation.isNullOrBlank()) {
                        put("continuation", currentContinuation)
                    } else if (!seedSequenceParams.isNullOrBlank()) {
                        put("sequenceParams", seedSequenceParams)
                    }
                }.toString()
            ) ?: break

            val parsedSeq = parseShortsFeedJson(seqJson)
            if (parsedSeq.candidates.isEmpty() && parsedSeq.nextContinuation == currentContinuation) {
                break
            }
            parsedSeq.candidates.forEach { cand ->
                collected.putIfAbsent(cand.videoId, cand)
            }
            currentContinuation = parsedSeq.nextContinuation
            seedSequenceParams = null
        }

        return ShortsInnertubePage(
            candidates = collected.values.toList(),
            nextContinuation = currentContinuation
        )
    }

    fun searchOfficialShortsShelf(
        query: String,
        countryCode: String,
        languageCode: String,
        continuationToken: String? = null
    ): ShortsInnertubePage {
        val payload = buildJsonObject {
            putContext(languageCode, countryCode)
            if (!continuationToken.isNullOrBlank()) {
                put("continuation", continuationToken)
            } else {
                put("query", query)
                // YouTube short-duration search filter param
                put("params", "EgIYAQ==")
            }
        }.toString()
        val rawJson = postInnertube("search", countryCode, languageCode, payload)
        val filteredPage = rawJson?.let(::parseShortsShelfOnlyJson) ?: ShortsInnertubePage(emptyList(), null)
        if (!continuationToken.isNullOrBlank() || filteredPage.candidates.size >= 6) {
            return filteredPage
        }

        // Fallback/supplement: unfiltered search often returns native Shorts shelves (shortsLockupViewModel / reelShelfRenderer)
        val unfilteredPayload = buildJsonObject {
            putContext(languageCode, countryCode)
            put("query", query)
        }.toString()
        val unfilteredJson = postInnertube("search", countryCode, languageCode, unfilteredPayload)
            ?: return filteredPage
        val unfilteredPage = parseShortsShelfOnlyJson(unfilteredJson)

        val merged = linkedMapOf<String, RawShortCandidate>()
        (unfilteredPage.candidates + filteredPage.candidates).forEach { cand ->
            val prev = merged[cand.videoId]
            if (prev == null) {
                merged[cand.videoId] = cand
            } else {
                merged[cand.videoId] = prev.copy(
                    title = prev.title.ifBlank { cand.title },
                    channelName = prev.channelName.ifBlank { cand.channelName },
                    channelId = prev.channelId.ifBlank { cand.channelId },
                    channelAvatarUrl = prev.channelAvatarUrl.ifBlank { cand.channelAvatarUrl },
                    thumbnailUrl = prev.thumbnailUrl.ifBlank { cand.thumbnailUrl },
                    viewCountText = prev.viewCountText.ifBlank { cand.viewCountText },
                    uploadDateText = prev.uploadDateText.ifBlank { cand.uploadDateText },
                    durationSeconds = if (prev.durationSeconds > 0) prev.durationSeconds else cand.durationSeconds,
                    aspectRatio = prev.aspectRatio ?: cand.aspectRatio
                )
            }
        }
        return ShortsInnertubePage(
            candidates = merged.values.toList(),
            nextContinuation = filteredPage.nextContinuation ?: unfilteredPage.nextContinuation
        )
    }

    fun fetchReelItemMetadata(
        videoId: String,
        countryCode: String,
        languageCode: String
    ): RawShortCandidate? {
        if (videoId.isBlank()) return null
        val payload = buildJsonObject {
            putContext(languageCode, countryCode)
            putJsonObject("playerRequest") {
                put("videoId", videoId)
            }
        }.toString()
        val raw = postInnertube("reel/reel_item_watch", countryCode, languageCode, payload) ?: return null
        return parseShortsFeedJson(raw).candidates.firstOrNull { it.videoId == videoId }
    }

    private val shortVerificationCache = java.util.Collections.synchronizedMap(
        object : LinkedHashMap<String, Boolean>(256, 0.75f, true) {
            override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, Boolean>?): Boolean {
                return size > 400
            }
        }
    )

    val sharedHttpClient: OkHttpClient by lazy {
        OkHttpClient.Builder()
            .followRedirects(false)
            .followSslRedirects(false)
            .build()
    }

    /**
     * Checks YouTube's canonical /shorts/{videoId} endpoint without following redirects.
     * YouTube returns HTTP 200 ONLY for genuine Shorts, and HTTP 303 redirect to /watch?v=
     * for regular videos, music clips, or vertical non-Shorts.
     */
    fun verifyIsYouTubeShortUrl(httpClient: OkHttpClient = sharedHttpClient, videoId: String): Boolean {
        if (videoId.isBlank()) return false
        shortVerificationCache[videoId]?.let { return it }
        val isShort = runCatching {
            val noRedirectClient = if (httpClient === sharedHttpClient) {
                sharedHttpClient
            } else {
                httpClient.newBuilder()
                    .followRedirects(false)
                    .followSslRedirects(false)
                    .build()
            }
            val req = okhttp3.Request.Builder()
                .url("https://www.youtube.com/shorts/$videoId")
                .head()
                .header("User-Agent", StreamClientHelper.UA_WEB)
                .build()
            noRedirectClient.newCall(req).execute().use { resp ->
                if (resp.code == 200) {
                    true
                } else if (resp.code in 300..399) {
                    val loc = resp.header("Location").orEmpty()
                    loc.contains("/shorts/", ignoreCase = true)
                } else {
                    false
                }
            }
        }.getOrNull()
        if (isShort != null) {
            shortVerificationCache[videoId] = isShort
            return isShort
        }
        return false
    }

    suspend fun verifyShortVideoIds(
        httpClient: OkHttpClient = sharedHttpClient,
        videoIds: List<String>
    ): Set<String> = withContext(Dispatchers.IO) {
        if (videoIds.isEmpty()) return@withContext emptySet()
        coroutineScope {
            videoIds.distinct().take(36).map { id ->
                async {
                    if (verifyIsYouTubeShortUrl(httpClient, id)) id else null
                }
            }.awaitAll().filterNotNull().toSet()
        }
    }

    /**
     * Removes any video that is a YouTube Short so Shorts never appear as regular long-form cards.
     */
    suspend fun excludeGenuineShorts(
        videos: List<VideoItem>,
        httpClient: OkHttpClient = sharedHttpClient
    ): List<VideoItem> {
        if (videos.isEmpty()) return emptyList()
        val obviousFiltered = videos.filterNot { ShortsEligibilityRules.looksLikeShortMetadata(it) }
        val shortDurationCandidates = obviousFiltered
            .filter { !it.isLive && it.durationSeconds in 1L..ShortsEligibilityRules.MAX_SHORTS_DURATION_SECONDS }
            .map { it.id }
            .distinct()
        if (shortDurationCandidates.isEmpty()) return obviousFiltered
        val confirmedShortIds = verifyShortVideoIds(httpClient, shortDurationCandidates)
        return if (confirmedShortIds.isEmpty()) {
            obviousFiltered
        } else {
            obviousFiltered.filterNot { it.id in confirmedShortIds }
        }
    }

    fun parseShortsFeedJson(jsonText: String): ShortsInnertubePage {
        val root = runCatching { json.parseToJsonElement(jsonText) }.getOrNull()
            ?: return ShortsInnertubePage(emptyList(), null)

        val byId = linkedMapOf<String, RawShortCandidate>()
        var nextCont: String? = null

        fun addOrMerge(cand: RawShortCandidate) {
            if (cand.videoId.isBlank()) return
            val prev = byId[cand.videoId]
            if (prev == null) {
                byId[cand.videoId] = cand
            } else {
                byId[cand.videoId] = prev.copy(
                    title = prev.title.ifBlank { cand.title },
                    channelName = prev.channelName.ifBlank { cand.channelName },
                    channelId = prev.channelId.ifBlank { cand.channelId },
                    channelAvatarUrl = prev.channelAvatarUrl.ifBlank { cand.channelAvatarUrl },
                    thumbnailUrl = prev.thumbnailUrl.ifBlank { cand.thumbnailUrl },
                    viewCountText = prev.viewCountText.ifBlank { cand.viewCountText },
                    viewCount = if (prev.viewCount > 0) prev.viewCount else cand.viewCount,
                    likeCount = if (prev.likeCount > 0) prev.likeCount else cand.likeCount,
                    uploadDateText = prev.uploadDateText.ifBlank { cand.uploadDateText },
                    durationSeconds = if (prev.durationSeconds > 0) prev.durationSeconds else cand.durationSeconds,
                    aspectRatio = prev.aspectRatio ?: cand.aspectRatio,
                    sequenceParams = prev.sequenceParams ?: cand.sequenceParams,
                    isLive = prev.isLive || cand.isLive
                )
            }
        }

        fun walk(el: JsonElement) {
            when (el) {
                is JsonObject -> {
                    el["shortsLockupViewModel"]?.jsonObject?.let { vm ->
                        parseShortsLockup(vm)?.let(::addOrMerge)
                    }
                    el["reelItemRenderer"]?.jsonObject?.let { r ->
                        parseReelItemRenderer(r)?.let(::addOrMerge)
                    }
                    el["videoRenderer"]?.jsonObject?.let { vr ->
                        parseExplicitShortVideoRenderer(vr)?.let(::addOrMerge)
                    }
                    el["gridVideoRenderer"]?.jsonObject?.let { vr ->
                        parseExplicitShortVideoRenderer(vr)?.let(::addOrMerge)
                    }
                    el["reelPlayerOverlayRenderer"]?.jsonObject?.let { overlay ->
                        parseReelPlayerOverlay(overlay)?.let(::addOrMerge)
                    }
                    el["reelWatchEndpoint"]?.jsonObject?.let { ep ->
                        parseReelWatchEndpoint(ep, el["sequenceParams"]?.jsonPrimitive?.contentOrNull)?.let(::addOrMerge)
                    }
                    if (nextCont.isNullOrBlank()) {
                        nextCont = el["continuation"]?.jsonPrimitive?.contentOrNull
                            ?: el["continuationCommand"]?.jsonObject?.get("token")?.jsonPrimitive?.contentOrNull
                            ?: el["nextContinuationData"]?.jsonObject?.get("continuation")?.jsonPrimitive?.contentOrNull
                    }
                    el.values.forEach(::walk)
                }
                is JsonArray -> el.forEach(::walk)
                else -> Unit
            }
        }

        walk(root)
        return ShortsInnertubePage(
            candidates = byId.values.toList(),
            nextContinuation = nextCont?.takeIf { it.isNotBlank() }
        )
    }

    fun parseShortsShelfOnlyJson(jsonText: String): ShortsInnertubePage {
        val root = runCatching { json.parseToJsonElement(jsonText) }.getOrNull()
            ?: return ShortsInnertubePage(emptyList(), null)

        val byId = linkedMapOf<String, RawShortCandidate>()
        var nextCont: String? = null

        fun addOrMergeShelf(cand: RawShortCandidate) {
            if (cand.videoId.isBlank()) return
            val prev = byId[cand.videoId]
            if (prev == null) {
                byId[cand.videoId] = cand
            } else {
                byId[cand.videoId] = prev.copy(
                    title = prev.title.ifBlank { cand.title },
                    channelName = prev.channelName.ifBlank { cand.channelName },
                    channelId = prev.channelId.ifBlank { cand.channelId },
                    channelAvatarUrl = prev.channelAvatarUrl.ifBlank { cand.channelAvatarUrl },
                    thumbnailUrl = prev.thumbnailUrl.ifBlank { cand.thumbnailUrl },
                    viewCountText = prev.viewCountText.ifBlank { cand.viewCountText },
                    uploadDateText = prev.uploadDateText.ifBlank { cand.uploadDateText },
                    durationSeconds = if (prev.durationSeconds > 0) prev.durationSeconds else cand.durationSeconds,
                    aspectRatio = prev.aspectRatio ?: cand.aspectRatio
                )
            }
        }

        fun walk(el: JsonElement) {
            when (el) {
                is JsonObject -> {
                    el["shortsLockupViewModel"]?.jsonObject?.let { vm ->
                        parseShortsLockup(vm)?.let(::addOrMergeShelf)
                    }
                    el["reelItemRenderer"]?.jsonObject?.let { r ->
                        parseReelItemRenderer(r)?.let(::addOrMergeShelf)
                    }
                    el["videoRenderer"]?.jsonObject?.let { vr ->
                        parseExplicitShortVideoRenderer(vr)?.let(::addOrMergeShelf)
                    }
                    el["gridVideoRenderer"]?.jsonObject?.let { vr ->
                        parseExplicitShortVideoRenderer(vr)?.let(::addOrMergeShelf)
                    }
                    if (nextCont.isNullOrBlank()) {
                        nextCont = el["continuationCommand"]?.jsonObject?.get("token")?.jsonPrimitive?.contentOrNull
                            ?: el["nextContinuationData"]?.jsonObject?.get("continuation")?.jsonPrimitive?.contentOrNull
                    }
                    el.values.forEach(::walk)
                }
                is JsonArray -> el.forEach(::walk)
                else -> Unit
            }
        }

        walk(root)
        return ShortsInnertubePage(byId.values.toList(), nextCont?.takeIf { it.isNotBlank() })
    }

    private fun parseReelWatchEndpoint(ep: JsonObject, outerSeqParams: String?): RawShortCandidate? {
        val videoId = ep["videoId"]?.jsonPrimitive?.contentOrNull?.takeIf { it.isNotBlank() } ?: return null
        val (thumb, aspect) = extractBestThumbAndAspect(ep["thumbnail"]?.jsonObject?.get("thumbnails")?.jsonArray)
        return RawShortCandidate(
            videoId = videoId,
            thumbnailUrl = thumb.ifBlank { "https://i.ytimg.com/vi/$videoId/hqdefault.jpg" },
            aspectRatio = aspect,
            sequenceParams = outerSeqParams ?: ep["sequenceParams"]?.jsonPrimitive?.contentOrNull
        )
    }

    private fun parseShortsLockup(vm: JsonObject): RawShortCandidate? {
        val onTapCmd = vm["onTap"]?.jsonObject?.get("innertubeCommand")?.jsonObject
        val watchEp = onTapCmd?.get("reelWatchEndpoint")?.jsonObject
        val navUrl = onTapCmd?.get("commandMetadata")?.jsonObject
            ?.get("webCommandMetadata")?.jsonObject
            ?.get("url")?.jsonPrimitive?.contentOrNull.orEmpty()
        val videoId = watchEp?.get("videoId")?.jsonPrimitive?.contentOrNull?.takeIf { it.isNotBlank() }
            ?: onTapCmd?.get("watchEndpoint")?.jsonObject?.get("videoId")?.jsonPrimitive?.contentOrNull
                ?.takeIf { it.isNotBlank() && navUrl.contains("/shorts/", ignoreCase = true) }
            ?: return null

        val title = DescriptionParser.unescapeHtml(
            vm["overlayMetadata"]?.jsonObject
                ?.get("primaryText")?.jsonObject
                ?.get("content")?.jsonPrimitive?.contentOrNull
                .orEmpty()
        )
        val viewsText = vm["overlayMetadata"]?.jsonObject
            ?.get("secondaryText")?.jsonObject
            ?.get("content")?.jsonPrimitive?.contentOrNull
            .orEmpty()

        val sources = vm["thumbnailViewModel"]?.jsonObject
            ?.get("thumbnailViewModel")?.jsonObject
            ?.get("image")?.jsonObject
            ?.get("sources")?.jsonArray
            ?: watchEp?.get("thumbnail")?.jsonObject?.get("thumbnails")?.jsonArray
        val (thumb, aspect) = extractBestThumbAndAspect(sources)

        return RawShortCandidate(
            videoId = videoId,
            title = title,
            thumbnailUrl = thumb.ifBlank { "https://i.ytimg.com/vi/$videoId/hqdefault.jpg" },
            viewCountText = viewsText,
            aspectRatio = aspect
        )
    }

    private fun parseReelItemRenderer(r: JsonObject): RawShortCandidate? {
        val videoId = r["videoId"]?.jsonPrimitive?.contentOrNull?.takeIf { it.isNotBlank() } ?: return null
        val title = DescriptionParser.unescapeHtml(readText(r["headline"]?.jsonObject).orEmpty())
        val viewText = readText(r["viewCountText"]?.jsonObject).orEmpty()
        val bylineObj = r["shortBylineText"]?.jsonObject ?: r["longBylineText"]?.jsonObject
        val channelName = DescriptionParser.unescapeHtml(readText(bylineObj).orEmpty())
        val channelId = bylineObj?.get("runs")?.jsonArray
            ?.firstOrNull()?.jsonObject
            ?.get("navigationEndpoint")?.jsonObject
            ?.get("browseEndpoint")?.jsonObject
            ?.get("browseId")?.jsonPrimitive?.contentOrNull.orEmpty()
        val avatar = extractBestThumbAndAspect(
            r["channelThumbnailSupportedRenderers"]?.jsonObject
                ?.get("channelThumbnailWithLinkRenderer")?.jsonObject
                ?.get("thumbnail")?.jsonObject
                ?.get("thumbnails")?.jsonArray
        ).first
        val published = readText(r["publishedTimeText"]?.jsonObject).orEmpty()
        val (thumb, aspect) = extractBestThumbAndAspect(r["thumbnail"]?.jsonObject?.get("thumbnails")?.jsonArray)
        return RawShortCandidate(
            videoId = videoId,
            title = title,
            channelName = channelName,
            channelId = channelId,
            channelAvatarUrl = avatar,
            thumbnailUrl = thumb.ifBlank { "https://i.ytimg.com/vi/$videoId/hqdefault.jpg" },
            viewCountText = viewText,
            uploadDateText = AzFormatters.formatRelativeText(published),
            aspectRatio = aspect
        )
    }

    private fun parseExplicitShortVideoRenderer(vr: JsonObject): RawShortCandidate? {
        val videoId = vr["videoId"]?.jsonPrimitive?.contentOrNull?.takeIf { it.isNotBlank() } ?: return null
        val nav = vr["navigationEndpoint"]?.jsonObject
        val hasReelEndpoint = nav?.get("reelWatchEndpoint") != null
        val webUrl = nav?.get("commandMetadata")?.jsonObject
            ?.get("webCommandMetadata")?.jsonObject
            ?.get("url")?.jsonPrimitive?.contentOrNull.orEmpty()
        val hasShortsUrl = webUrl.contains("/shorts/", ignoreCase = true)
        val hasShortsOverlay = vr["thumbnailOverlays"]?.jsonArray.orEmpty().any { el ->
            el.jsonObject["thumbnailOverlayTimeStatusRenderer"]?.jsonObject
                ?.get("style")?.jsonPrimitive?.contentOrNull
                .equals("SHORTS", ignoreCase = true)
        }
        if (!hasReelEndpoint && !hasShortsUrl && !hasShortsOverlay) return null

        val title = DescriptionParser.unescapeHtml(readText(vr["title"]?.jsonObject).orEmpty())
        val bylineObj = vr["ownerText"]?.jsonObject
            ?: vr["longBylineText"]?.jsonObject
            ?: vr["shortBylineText"]?.jsonObject
        val channelName = DescriptionParser.unescapeHtml(readText(bylineObj).orEmpty())
        val channelId = bylineObj?.get("runs")?.jsonArray
            ?.firstOrNull()?.jsonObject
            ?.get("navigationEndpoint")?.jsonObject
            ?.get("browseEndpoint")?.jsonObject
            ?.get("browseId")?.jsonPrimitive?.contentOrNull.orEmpty()
        val avatar = extractBestThumbAndAspect(
            vr["channelThumbnailSupportedRenderers"]?.jsonObject
                ?.get("channelThumbnailWithLinkRenderer")?.jsonObject
                ?.get("thumbnail")?.jsonObject
                ?.get("thumbnails")?.jsonArray
        ).first
        val viewText = readText(vr["shortViewCountText"]?.jsonObject)
            ?: readText(vr["viewCountText"]?.jsonObject)
            ?: ""
        val published = readText(vr["publishedTimeText"]?.jsonObject).orEmpty()
        val durationText = readText(vr["lengthText"]?.jsonObject).orEmpty()
        val durationSec = TopicChannelRules.parseDurationSeconds(durationText)
        val (thumb, aspect) = extractBestThumbAndAspect(vr["thumbnail"]?.jsonObject?.get("thumbnails")?.jsonArray)
        return RawShortCandidate(
            videoId = videoId,
            title = title,
            channelName = channelName,
            channelId = channelId,
            channelAvatarUrl = avatar,
            thumbnailUrl = thumb.ifBlank { "https://i.ytimg.com/vi/$videoId/hqdefault.jpg" },
            viewCountText = viewText,
            uploadDateText = AzFormatters.formatRelativeText(published),
            durationSeconds = durationSec,
            aspectRatio = aspect
        )
    }

    private fun parseReelPlayerOverlay(overlay: JsonObject): RawShortCandidate? {
        val header = overlay["reelPlayerHeaderSupportedRenderers"]?.jsonObject
            ?.get("reelPlayerHeaderRenderer")?.jsonObject
            ?: return null
        val videoId = overlay["likeButton"]?.jsonObject
            ?.get("likeButtonRenderer")?.jsonObject
            ?.get("target")?.jsonObject
            ?.get("videoId")?.jsonPrimitive?.contentOrNull
            ?: return null
        val title = DescriptionParser.unescapeHtml(readText(header["reelTitleText"]?.jsonObject).orEmpty())
        val channelName = DescriptionParser.unescapeHtml(readText(header["channelTitleText"]?.jsonObject).orEmpty())
        val channelId = header["channelNavigationEndpoint"]?.jsonObject
            ?.get("browseEndpoint")?.jsonObject
            ?.get("browseId")?.jsonPrimitive?.contentOrNull
            .orEmpty()
        val avatar = extractBestThumbAndAspect(
            header["channelThumbnail"]?.jsonObject?.get("thumbnails")?.jsonArray
        ).first
        val timestamp = readText(header["timestampText"]?.jsonObject).orEmpty()
        val likes = overlay["likeButton"]?.jsonObject
            ?.get("likeButtonRenderer")?.jsonObject
            ?.get("likeCount")?.jsonPrimitive?.longOrNull
            ?: -1L

        return RawShortCandidate(
            videoId = videoId,
            title = title,
            channelName = channelName,
            channelId = channelId,
            channelAvatarUrl = avatar,
            likeCount = likes,
            uploadDateText = AzFormatters.formatRelativeText(timestamp)
        )
    }

    fun RawShortCandidate.toVideoItem(
        durationFallbackSec: Long = durationSeconds,
        overrideChannelName: String? = null,
        overrideTitle: String? = null,
        languageCode: String = "az"
    ): VideoItem {
        val resolvedTitle = overrideTitle?.takeIf { it.isNotBlank() } ?: title.ifBlank { "YouTube Shorts" }
        val resolvedChannel = overrideChannelName?.takeIf { it.isNotBlank() } ?: channelName
        val isTopic = TopicChannelRules.isTopicChannel(resolvedChannel)
        val parsedViews = if (viewCount >= 0L) viewCount else AzFormatters.parseCompactCount(viewCountText, languageCode)
        val formattedViews = if (parsedViews >= 0L) {
            AzFormatters.formatViews(parsedViews, isLive = isLive, languageCode = languageCode)
        } else {
            ""
        }
        val finalRatio = aspectRatio ?: if (isTopic) 1f else null
        return VideoItem(
            id = videoId,
            url = "https://www.youtube.com/shorts/$videoId",
            title = resolvedTitle,
            channelName = resolvedChannel,
            channelUrl = if (channelId.startsWith("UC")) "https://www.youtube.com/channel/$channelId" else "",
            channelAvatarUrl = channelAvatarUrl,
            thumbnailUrl = thumbnailUrl.ifBlank { "https://i.ytimg.com/vi/$videoId/hqdefault.jpg" },
            viewCount = parsedViews,
            viewCountText = formattedViews,
            uploadDateText = uploadDateText,
            durationSeconds = durationFallbackSec,
            durationText = AzFormatters.formatDuration(durationFallbackSec, isLive = false),
            isShort = true,
            isLive = isLive,
            isVerified = false,
            isTopicMusic = isTopic,
            likeCount = likeCount,
            aspectRatio = finalRatio,
            isMusicVideo = MusicVideoClassifier.isReliableMusicVideo(
                title = resolvedTitle,
                channelName = resolvedChannel,
                isTopicMusic = isTopic,
                isShort = true,
                isLive = isLive,
                durationSeconds = durationFallbackSec
            )
        )
    }

    private fun postInnertube(
        endpoint: String,
        countryCode: String,
        languageCode: String,
        body: String
    ): String? {
        val downloader = NewPipe.getDownloader() ?: return null
        val headers = mapOf(
            "Content-Type" to listOf("application/json"),
            "User-Agent" to listOf(StreamClientHelper.UA_WEB),
            "Origin" to listOf("https://www.youtube.com"),
            "Referer" to listOf("https://www.youtube.com/shorts"),
            "X-YouTube-Client-Name" to listOf("1"),
            "X-YouTube-Client-Version" to listOf(WEB_VERSION)
        )
        return try {
            val resp = downloader.execute(
                Request(
                    "POST",
                    "https://www.youtube.com/youtubei/v1/$endpoint?prettyPrint=false",
                    headers,
                    body.toByteArray(Charsets.UTF_8),
                    null,
                    false
                )
            )
            if (resp.responseCode() == 200) resp.responseBody() else null
        } catch (e: Exception) {
            runCatching { Log.w(TAG, "InnerTube $endpoint failed: ${e.message}") }
            null
        }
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
                put("gl", countryCode.ifBlank { "AZ" })
            }
        }
    }
}

object MixInnertubeHelper {

    private const val WEB_VERSION = "2.20250219.01.00"
    private const val WEB_REMIX_VERSION = "1.20250219.01.00"
    private const val TAG = "YouTubeGoMixes"
    private val json = Json { ignoreUnknownKeys = true }

    fun isRealMixPlaylistId(playlistId: String): Boolean {
        val id = playlistId.trim()
        return id.startsWith("RD") || id.startsWith("VLRD")
    }

    fun normalizeMixPlaylistId(rawId: String): String {
        val trimmed = rawId.trim()
        return if (trimmed.startsWith("VLRD")) trimmed.removePrefix("VL") else trimmed
    }

    suspend fun fetchPersonalizedMixes(
        seeds: List<ListeningSeed>,
        countryCode: String,
        languageCode: String,
        pageIndex: Int = 0
    ): List<PlaylistItemModel> = withContext(Dispatchers.IO) {
        val collected = linkedMapOf<String, PlaylistItemModel>()

        val regionArtists = when (countryCode.uppercase(Locale.US)) {
            "AZ" -> listOf("Üzeyir Mehdizadə", "Miro", "Hiss", "Röya", "Talıb Tale", "Elçin Cəfərov", "Miri Yusif", "Jony")
            "TR" -> listOf("Tarkan", "Semicenk", "Mabel Matiz", "Sezen Aksu", "Duman", "Hadise", "Mert Demir", "Reynmen")
            "RU" -> listOf("Miyagi", "Basta", "Zivert", "Mot", "HammAli", "Anna Asti", "Artik Asti", "Macan")
            else -> listOf("The Weeknd", "Dua Lipa", "Billie Eilish", "Coldplay", "Ed Sheeran", "Bruno Mars", "Taylor Swift", "Drake")
        }

        val userArtists = seeds
            .map { TopicChannelRules.formatArtistName(it.channelName) }
            .filter { it.isNotBlank() && it.length <= 48 }
            .distinct()

        val allArtistQueries = (userArtists + regionArtists).distinct()

        if (pageIndex == 0) {
            // 1. Query YouTube `next` for user's watched/liked video seeds (native RD... Mix playlists)
            val seedVideoIds = seeds.map { it.videoId }.filter { it.length == 11 }.distinct().take(4)
            coroutineScope {
                val nextJobs = seedVideoIds.map { vid ->
                    async { fetchMixesFromNextEndpoint(vid, countryCode, languageCode) }
                }
                val remixHomeJob = async { fetchMixesFromYtmHome(countryCode, languageCode) }
                val artistSubset = allArtistQueries.take(4).map { artist ->
                    async { searchMixesForArtist(artist, countryCode, languageCode) }
                }
                (nextJobs.awaitAll().flatten() + remixHomeJob.await() + artistSubset.awaitAll().flatten())
                    .forEach { mix -> collected.putIfAbsent(mix.id, mix) }
            }
        } else {
            val offset = (pageIndex * 4).coerceAtMost((allArtistQueries.size - 1).coerceAtLeast(0))
            val batchArtists = allArtistQueries.drop(offset).take(4).ifEmpty { regionArtists.shuffled().take(4) }
            coroutineScope {
                batchArtists.map { artist ->
                    async { searchMixesForArtist(artist, countryCode, languageCode) }
                }.awaitAll().flatten().forEach { mix ->
                    collected.putIfAbsent(mix.id, mix)
                }
            }
        }

        // Balance across diverse artists (avoid repeating same artist Mix consecutively)
        diversifyMixesByTitle(collected.values.toList())
    }

    fun fetchMixesFromNextEndpoint(
        videoId: String,
        countryCode: String,
        languageCode: String
    ): List<PlaylistItemModel> {
        val body = buildJsonObject {
            putJsonObject("context") {
                putJsonObject("client") {
                    put("clientName", "WEB")
                    put("clientVersion", WEB_VERSION)
                    put("hl", languageCode.ifBlank { "az" })
                    put("gl", countryCode.ifBlank { "AZ" })
                }
            }
            put("videoId", videoId)
        }.toString()
        val raw = postYoutubeWeb("next", body) ?: return emptyList()
        return parseMixPlaylistsFromJson(raw)
    }

    fun fetchMixesFromYtmHome(
        countryCode: String,
        languageCode: String
    ): List<PlaylistItemModel> {
        val downloader = NewPipe.getDownloader() ?: return emptyList()
        val body = buildJsonObject {
            putJsonObject("context") {
                putJsonObject("client") {
                    put("clientName", "WEB_REMIX")
                    put("clientVersion", WEB_REMIX_VERSION)
                    put("hl", languageCode.ifBlank { "az" })
                    put("gl", countryCode.ifBlank { "AZ" })
                }
            }
            put("browseId", "FEmusic_home")
        }.toString()
        val headers = mapOf(
            "Content-Type" to listOf("application/json"),
            "User-Agent" to listOf(StreamClientHelper.UA_WEB),
            "Origin" to listOf("https://music.youtube.com"),
            "Referer" to listOf("https://music.youtube.com/"),
            "X-YouTube-Client-Name" to listOf("67"),
            "X-YouTube-Client-Version" to listOf(WEB_REMIX_VERSION)
        )
        return try {
            val resp = downloader.execute(
                Request(
                    "POST",
                    "https://music.youtube.com/youtubei/v1/browse?prettyPrint=false",
                    headers,
                    body.toByteArray(Charsets.UTF_8),
                    null,
                    false
                )
            )
            if (resp.responseCode() == 200) parseMixPlaylistsFromJson(resp.responseBody()) else emptyList()
        } catch (e: Exception) {
            runCatching { Log.w(TAG, "YTM home mixes failed: ${e.message}") }
            emptyList()
        }
    }

    fun searchMixesForArtist(
        artist: String,
        countryCode: String,
        languageCode: String
    ): List<PlaylistItemModel> {
        val body = buildJsonObject {
            putJsonObject("context") {
                putJsonObject("client") {
                    put("clientName", "WEB")
                    put("clientVersion", WEB_VERSION)
                    put("hl", languageCode.ifBlank { "az" })
                    put("gl", countryCode.ifBlank { "AZ" })
                }
            }
            put("query", "Mix - $artist")
        }.toString()
        val raw = postYoutubeWeb("search", body) ?: return emptyList()
        return parseMixPlaylistsFromJson(raw)
    }

    fun fetchMixPlaylistDetails(
        playlistUrlOrId: String,
        countryCode: String = "AZ",
        languageCode: String = "az"
    ): PlaylistDetailsData? {
        val playlistId = extractMixOrPlaylistId(playlistUrlOrId).let(::normalizeMixPlaylistId)
        if (playlistId.isBlank()) return null

        val seedFromUrl = Regex("""[?&]v=([a-zA-Z0-9_-]{11})""").find(playlistUrlOrId)?.groupValues?.getOrNull(1)
        val inferredSeed = if (seedFromUrl != null) {
            seedFromUrl
        } else if (playlistId.startsWith("RD") && playlistId.length == 13) {
            playlistId.removePrefix("RD")
        } else {
            null
        }

        val body = buildJsonObject {
            putJsonObject("context") {
                putJsonObject("client") {
                    put("clientName", "WEB")
                    put("clientVersion", WEB_VERSION)
                    put("hl", languageCode.ifBlank { "az" })
                    put("gl", countryCode.ifBlank { "AZ" })
                }
            }
            put("playlistId", playlistId)
            if (!inferredSeed.isNullOrBlank()) {
                put("videoId", inferredSeed)
            }
        }.toString()

        val raw = postYoutubeWeb("next", body) ?: return null
        return parseMixPlaylistDetailsJson(raw, playlistId)
    }

    fun parseMixPlaylistsFromJson(jsonText: String): List<PlaylistItemModel> {
        val root = runCatching { json.parseToJsonElement(jsonText) }.getOrNull() ?: return emptyList()
        val out = linkedMapOf<String, PlaylistItemModel>()

        fun walk(el: JsonElement) {
            when (el) {
                is JsonObject -> {
                    el["lockupViewModel"]?.jsonObject?.let { vm ->
                        parseLockupMix(vm)?.let { out.putIfAbsent(it.id, it) }
                    }
                    el["compactRadioRenderer"]?.jsonObject?.let { r ->
                        parseRadioRenderer(r)?.let { out.putIfAbsent(it.id, it) }
                    }
                    el["radioRenderer"]?.jsonObject?.let { r ->
                        parseRadioRenderer(r)?.let { out.putIfAbsent(it.id, it) }
                    }
                    el["musicTwoRowItemRenderer"]?.jsonObject?.let { r ->
                        parseYtmTwoRowMix(r)?.let { out.putIfAbsent(it.id, it) }
                    }
                    el.values.forEach(::walk)
                }
                is JsonArray -> el.forEach(::walk)
                else -> Unit
            }
        }

        walk(root)
        return out.values.toList()
    }

    fun parseMixPlaylistDetailsJson(jsonText: String, playlistId: String): PlaylistDetailsData? {
        val root = runCatching { json.parseToJsonElement(jsonText) }.getOrNull() ?: return null
        val playlistObj = findFirstObjectNamed(root, "playlist")
            ?.let { outer -> outer["playlist"]?.jsonObject ?: outer }
            ?: return null

        val title = playlistObj["title"]?.jsonPrimitive?.contentOrNull
            ?: readText(playlistObj["titleText"]?.jsonObject)
            ?: "YouTube Mix"

        val items = playlistObj["contents"]?.jsonArray.orEmpty()
        val videos = items.mapNotNull { itemEl ->
            val vr = itemEl.jsonObject["playlistPanelVideoRenderer"]?.jsonObject ?: return@mapNotNull null
            val vid = vr["videoId"]?.jsonPrimitive?.contentOrNull?.takeIf { it.isNotBlank() } ?: return@mapNotNull null
            val vTitle = readText(vr["title"]?.jsonObject).orEmpty()
            val bylineRuns = vr["longBylineText"]?.jsonObject?.get("runs")?.jsonArray
                ?: vr["shortBylineText"]?.jsonObject?.get("runs")?.jsonArray
            val channelName = bylineRuns?.firstOrNull()?.jsonObject?.get("text")?.jsonPrimitive?.contentOrNull.orEmpty()
            val channelId = bylineRuns?.firstOrNull()?.jsonObject
                ?.get("navigationEndpoint")?.jsonObject
                ?.get("browseEndpoint")?.jsonObject
                ?.get("browseId")?.jsonPrimitive?.contentOrNull.orEmpty()
            val durationText = readText(vr["lengthText"]?.jsonObject).orEmpty()
            val durationSec = TopicChannelRules.parseDurationSeconds(durationText)
            val (thumb, aspect) = extractBestThumbAndAspect(vr["thumbnail"]?.jsonObject?.get("thumbnails")?.jsonArray)
            val isTopic = TopicChannelRules.isTopicChannel(channelName)

            VideoItem(
                id = vid,
                url = "https://www.youtube.com/watch?v=$vid&list=$playlistId",
                title = vTitle,
                channelName = channelName,
                channelUrl = if (channelId.startsWith("UC")) "https://www.youtube.com/channel/$channelId" else "",
                channelAvatarUrl = "",
                thumbnailUrl = thumb.ifBlank { "https://i.ytimg.com/vi/$vid/hqdefault.jpg" },
                viewCount = -1L,
                viewCountText = "",
                uploadDateText = "",
                durationSeconds = durationSec,
                durationText = durationText,
                isShort = false,
                isLive = false,
                isTopicMusic = isTopic,
                aspectRatio = aspect ?: if (isTopic) 1f else null,
                isMusicVideo = true
            )
        }.distinctBy { it.id }

        if (videos.isEmpty()) return null

        return PlaylistDetailsData(
            url = "https://www.youtube.com/playlist?list=$playlistId",
            title = title,
            uploaderName = "YouTube Mix",
            thumbnailUrl = videos.first().thumbnailUrl,
            streamCount = videos.size.toLong(),
            videos = videos,
            nextPage = null,
            nextPageToken = null
        )
    }

    private fun parseLockupMix(vm: JsonObject): PlaylistItemModel? {
        val rawId = vm["contentId"]?.jsonPrimitive?.contentOrNull
            ?: vm["rendererContext"]?.jsonObject
                ?.get("commandContext")?.jsonObject
                ?.get("onTap")?.jsonObject
                ?.get("innertubeCommand")?.jsonObject
                ?.get("watchEndpoint")?.jsonObject
                ?.get("playlistId")?.jsonPrimitive?.contentOrNull
            ?: return null
        val playlistId = normalizeMixPlaylistId(rawId)
        if (!isRealMixPlaylistId(playlistId)) return null

        val metaVm = vm["metadata"]?.jsonObject?.get("lockupMetadataViewModel")?.jsonObject
        val title = metaVm?.get("title")?.jsonObject?.get("content")?.jsonPrimitive?.contentOrNull.orEmpty()
        if (title.isBlank()) return null

        val rows = metaVm?.get("metadata")?.jsonObject
            ?.get("contentMetadataViewModel")?.jsonObject
            ?.get("metadataRows")?.jsonArray.orEmpty()
        val metaParts = rows.flatMap { row ->
            row.jsonObject["metadataParts"]?.jsonArray.orEmpty().mapNotNull { part ->
                part.jsonObject["text"]?.jsonObject?.get("content")?.jsonPrimitive?.contentOrNull?.trim()
                    ?.takeIf { it.isNotBlank() }
            }
        }
        val subtitle = metaParts.filterNot {
            it.equals("YouTube", ignoreCase = true) ||
                it.equals("Updated today", ignoreCase = true) ||
                it.equals("View full playlist", ignoreCase = true)
        }.joinToString(" • ").ifBlank { "YouTube Mix" }

        val sources = vm["contentImage"]?.jsonObject
            ?.get("collectionThumbnailViewModel")?.jsonObject
            ?.get("primaryThumbnail")?.jsonObject
            ?.get("thumbnailViewModel")?.jsonObject
            ?.get("image")?.jsonObject
            ?.get("sources")?.jsonArray
            ?: vm["contentImage"]?.jsonObject
                ?.get("thumbnailViewModel")?.jsonObject
                ?.get("image")?.jsonObject
                ?.get("sources")?.jsonArray
        val thumb = extractBestThumbAndAspect(sources).first

        val watchVid = vm["rendererContext"]?.jsonObject
            ?.get("commandContext")?.jsonObject
            ?.get("onTap")?.jsonObject
            ?.get("innertubeCommand")?.jsonObject
            ?.get("watchEndpoint")?.jsonObject
            ?.get("videoId")?.jsonPrimitive?.contentOrNull

        val mixUrl = if (!watchVid.isNullOrBlank()) {
            "https://www.youtube.com/watch?v=$watchVid&list=$playlistId"
        } else {
            "https://www.youtube.com/playlist?list=$playlistId"
        }

        return PlaylistItemModel(
            id = playlistId,
            url = mixUrl,
            title = title,
            uploaderName = subtitle,
            uploaderUrl = "",
            thumbnailUrl = thumb,
            streamCount = -1L,
            isVerified = true,
            isMix = true
        )
    }

    private fun parseRadioRenderer(r: JsonObject): PlaylistItemModel? {
        val rawId = r["playlistId"]?.jsonPrimitive?.contentOrNull ?: return null
        val playlistId = normalizeMixPlaylistId(rawId)
        val title = readText(r["title"]?.jsonObject).orEmpty()
        if (title.isBlank()) return null

        val byline = readText(r["longBylineText"]?.jsonObject)
            ?: readText(r["shortBylineText"]?.jsonObject)
            ?: "YouTube Mix"
        val thumb = extractBestThumbAndAspect(
            r["thumbnail"]?.jsonObject?.get("thumbnails")?.jsonArray
                ?: r["thumbnailRenderer"]?.jsonObject
                    ?.get("playlistVideoThumbnailRenderer")?.jsonObject
                    ?.get("thumbnail")?.jsonObject
                    ?.get("thumbnails")?.jsonArray
        ).first
        val countNum = readText(r["videoCountText"]?.jsonObject)
            ?.let { Regex("""\d+""").find(it)?.value?.toLongOrNull() }
            ?: -1L
        val watchVid = r["navigationEndpoint"]?.jsonObject
            ?.get("watchEndpoint")?.jsonObject
            ?.get("videoId")?.jsonPrimitive?.contentOrNull
        val mixUrl = if (!watchVid.isNullOrBlank()) {
            "https://www.youtube.com/watch?v=$watchVid&list=$playlistId"
        } else {
            "https://www.youtube.com/playlist?list=$playlistId"
        }

        return PlaylistItemModel(
            id = playlistId,
            url = mixUrl,
            title = title,
            uploaderName = byline,
            uploaderUrl = "",
            thumbnailUrl = thumb,
            streamCount = countNum,
            isVerified = true,
            isMix = true
        )
    }

    private fun parseYtmTwoRowMix(r: JsonObject): PlaylistItemModel? {
        val nav = r["navigationEndpoint"]?.jsonObject
        val watchPlId = nav?.get("watchPlaylistEndpoint")?.jsonObject?.get("playlistId")?.jsonPrimitive?.contentOrNull
        val browseId = nav?.get("browseEndpoint")?.jsonObject?.get("browseId")?.jsonPrimitive?.contentOrNull
        val rawId = watchPlId ?: browseId ?: return null
        val playlistId = normalizeMixPlaylistId(rawId)
        if (!isRealMixPlaylistId(playlistId)) return null

        val title = readText(r["title"]?.jsonObject).orEmpty()
        if (title.isBlank()) return null
        val subtitle = readText(r["subtitle"]?.jsonObject).orEmpty().ifBlank { "YouTube Music Mix" }
        val thumb = extractBestThumbAndAspect(
            r["thumbnailRenderer"]?.jsonObject
                ?.get("musicThumbnailRenderer")?.jsonObject
                ?.get("thumbnail")?.jsonObject
                ?.get("thumbnails")?.jsonArray
        ).first

        return PlaylistItemModel(
            id = playlistId,
            url = "https://www.youtube.com/playlist?list=$playlistId",
            title = title,
            uploaderName = subtitle,
            uploaderUrl = "",
            thumbnailUrl = thumb,
            streamCount = -1L,
            isVerified = true,
            isMix = true
        )
    }

    private fun diversifyMixesByTitle(list: List<PlaylistItemModel>): List<PlaylistItemModel> {
        val distinct = list.distinctBy { it.id }
        if (distinct.size <= 2) return distinct
        val remaining = distinct.toMutableList()
        val result = mutableListOf<PlaylistItemModel>()
        var lastArtistPrefix = ""

        while (remaining.isNotEmpty()) {
            val pickIdx = remaining.indexOfFirst { item ->
                val prefix = item.title.removePrefix("Mix - ").removePrefix("Miks - ")
                    .substringBefore(",").trim().lowercase(Locale.US)
                prefix != lastArtistPrefix
            }.let { if (it >= 0) it else 0 }
            val picked = remaining.removeAt(pickIdx)
            lastArtistPrefix = picked.title.removePrefix("Mix - ").removePrefix("Miks - ")
                .substringBefore(",").trim().lowercase(Locale.US)
            result.add(picked)
        }
        return result
    }

    private fun extractMixOrPlaylistId(urlOrId: String): String {
        val trimmed = urlOrId.trim()
        val m = Regex("""[?&]list=([a-zA-Z0-9_-]+)""").find(trimmed)
        return m?.groupValues?.getOrNull(1) ?: trimmed
    }

    private fun findFirstObjectNamed(el: JsonElement, name: String): JsonObject? {
        return when (el) {
            is JsonObject -> {
                el[name]?.jsonObject?.let { return it }
                el.values.forEach { child ->
                    findFirstObjectNamed(child, name)?.let { return it }
                }
                null
            }
            is JsonArray -> {
                el.forEach { child ->
                    findFirstObjectNamed(child, name)?.let { return it }
                }
                null
            }
            else -> null
        }
    }

    private fun postYoutubeWeb(endpoint: String, body: String): String? {
        val downloader = NewPipe.getDownloader() ?: return null
        val headers = mapOf(
            "Content-Type" to listOf("application/json"),
            "User-Agent" to listOf(StreamClientHelper.UA_WEB),
            "Origin" to listOf("https://www.youtube.com"),
            "Referer" to listOf("https://www.youtube.com/"),
            "X-YouTube-Client-Name" to listOf("1"),
            "X-YouTube-Client-Version" to listOf(WEB_VERSION)
        )
        return try {
            val resp = downloader.execute(
                Request(
                    "POST",
                    "https://www.youtube.com/youtubei/v1/$endpoint?prettyPrint=false",
                    headers,
                    body.toByteArray(Charsets.UTF_8),
                    null,
                    false
                )
            )
            if (resp.responseCode() == 200) resp.responseBody() else null
        } catch (e: Exception) {
            runCatching { Log.w(TAG, "InnerTube $endpoint failed: ${e.message}") }
            null
        }
    }
}

private fun extractBestThumbAndAspect(thumbs: JsonArray?): Pair<String, Float?> {
    if (thumbs == null || thumbs.isEmpty()) return "" to null
    var bestUrl = ""
    var bestWidth = 0
    var bestHeight = 0
    thumbs.forEach { el ->
        val obj = el.jsonObject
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
        val raw = thumbs.lastOrNull()?.jsonObject?.get("url")?.jsonPrimitive?.contentOrNull.orEmpty()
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
    obj["simpleText"]?.jsonPrimitive?.contentOrNull?.let { return it }
    val runs = obj["runs"]?.jsonArray ?: return null
    val joined = runs.joinToString("") { it.jsonObject["text"]?.jsonPrimitive?.contentOrNull.orEmpty() }.trim()
    return joined.takeIf { it.isNotBlank() }
}
