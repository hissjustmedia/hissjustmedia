package com.example.data.api

import com.example.data.extractor.PlaylistInnertubeHelper
import com.example.data.model.AzFormatters
import com.example.data.model.ChannelDetailsData
import com.example.data.model.ChannelItemModel
import com.example.data.model.CommentModel
import com.example.data.model.DescriptionParser
import com.example.data.model.MusicVideoClassifier
import com.example.data.model.PlaylistDetailsData
import com.example.data.model.PlaylistItemModel
import com.example.data.model.VideoItem
import java.util.Locale
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.longOrNull

data class ExtractedYouTubeLink(
    val originalUrl: String,
    val videoId: String
)

data class ParsedSearchPage(
    val videoIds: List<String>,
    val videos: List<VideoItem> = emptyList(),
    val channels: List<ChannelItemModel>,
    val playlists: List<PlaylistItemModel>,
    val nextPageToken: String?
)

data class ParsedPlaylistPage(
    val videoIds: List<String>,
    val nextPageToken: String?,
    val totalResults: Long
)

data class ParsedCommentsPage(
    val comments: List<CommentModel>,
    val nextPageToken: String?,
    val totalResults: Long
)

data class YouTubeApiErrorInfo(
    val statusCode: Int,
    val reason: String,
    val message: String
)

object YouTubeLinkExtractor {
    private val YOUTUBE_URL_REGEX = Regex(
        """https?://(?:www\.|m\.|music\.)?(?:youtube\.com/(?:watch\?[^\s]*?v=|shorts/|live/|embed/)|youtu\.be/)([a-zA-Z0-9_-]{11})(?:[^\s]*)""",
        RegexOption.IGNORE_CASE
    )

    fun extractLinks(text: String): List<ExtractedYouTubeLink> {
        if (text.isBlank()) return emptyList()
        return YOUTUBE_URL_REGEX.findAll(text)
            .map { match ->
                val url = match.value.trimEnd('.', ',', ')', ']', ';')
                val id = match.groupValues[1]
                ExtractedYouTubeLink(originalUrl = url, videoId = id)
            }
            .distinctBy { it.videoId }
            .toList()
    }

    fun extractFirstVideoId(text: String): ExtractedYouTubeLink? {
        return extractLinks(text).firstOrNull()
    }
}

object YouTubeDataApiParser {

    private val json = Json { ignoreUnknownKeys = true }
    private val ISO_DURATION_REGEX = Regex("""^PT(?:(\d+)H)?(?:(\d+)M)?(?:(\d+)S)?$""")

    fun parseIso8601Duration(iso: String?): Long {
        if (iso.isNullOrBlank()) return 0L
        val match = ISO_DURATION_REGEX.matchEntire(iso.trim()) ?: return 0L
        val h = match.groupValues[1].toLongOrNull() ?: 0L
        val m = match.groupValues[2].toLongOrNull() ?: 0L
        val s = match.groupValues[3].toLongOrNull() ?: 0L
        return h * 3600L + m * 60L + s
    }

    fun extractChannelId(urlOrId: String): String {
        val trimmed = urlOrId.trim()
        if (trimmed.startsWith("UC") && trimmed.length >= 20 && !trimmed.contains("/")) {
            return trimmed
        }
        val channelMatch = Regex("""/channel/(UC[a-zA-Z0-9_-]+)""").find(trimmed)
        if (channelMatch != null) return channelMatch.groupValues[1]
        return trimmed
    }

    fun extractPlaylistId(urlOrId: String): String {
        val trimmed = urlOrId.trim()
        val listMatch = Regex("""[?&]list=([a-zA-Z0-9_-]+)""").find(trimmed)
        if (listMatch != null) return listMatch.groupValues[1]
        return trimmed
    }

    fun parseVideosResponse(jsonText: String, languageCode: String = "az"): Pair<List<VideoItem>, String?> {
        val root = json.parseToJsonElement(jsonText).jsonObject
        val nextPageToken = root["nextPageToken"]?.jsonPrimitive?.contentOrNull
        val items = root["items"]?.jsonArray.orEmpty()
        val videos = items.mapNotNull { el -> parseVideoObject(el.jsonObject, languageCode) }
        return videos to nextPageToken
    }

    fun parseVideoObject(obj: JsonObject, languageCode: String = "az"): VideoItem? {
        val id = obj["id"]?.jsonPrimitive?.contentOrNull ?: return null
        val snippet = obj["snippet"]?.jsonObject ?: return null
        val contentDetails = obj["contentDetails"]?.jsonObject
        val statistics = obj["statistics"]?.jsonObject

        val title = DescriptionParser.unescapeHtml(snippet["title"]?.jsonPrimitive?.contentOrNull.orEmpty())
        val channelTitle = DescriptionParser.unescapeHtml(snippet["channelTitle"]?.jsonPrimitive?.contentOrNull.orEmpty())
        val channelId = snippet["channelId"]?.jsonPrimitive?.contentOrNull.orEmpty()
        val description = DescriptionParser.unescapeHtml(snippet["description"]?.jsonPrimitive?.contentOrNull.orEmpty())
        val rawPublishedAt = snippet["publishedAt"]?.jsonPrimitive?.contentOrNull
        val publishedAt = formatIsoDate(rawPublishedAt, languageCode)
        val publishedTimestampMs = com.example.data.model.DescriptionParser.parseIsoTimestampMs(rawPublishedAt)
        val hasExactPublishTime = com.example.data.model.DescriptionParser.hasExplicitTimeInIso(rawPublishedAt)
        val liveBroadcast = snippet["liveBroadcastContent"]?.jsonPrimitive?.contentOrNull.orEmpty()
        val isLive = liveBroadcast.equals("live", ignoreCase = true)

        val thumbObj = snippet["thumbnails"]?.jsonObject
        val (thumbUrl, thumbAspect) = bestThumbnailWithAspect(thumbObj)
        val resolvedThumb = thumbUrl.ifBlank { "https://i.ytimg.com/vi/$id/hqdefault.jpg" }

        val durationSeconds = parseIso8601Duration(
            contentDetails?.get("duration")?.jsonPrimitive?.contentOrNull
        )
        val categoryId = snippet["categoryId"]?.jsonPrimitive?.contentOrNull

        // YouTube Data API v3 provides no direct Shorts identifier.
        // Never mark a video as Shorts solely by duration or hashtags.
        val isShort = false

        val isTopicMusic = channelTitle.endsWith(" - Topic", ignoreCase = true) ||
            channelTitle.endsWith(" – Topic", ignoreCase = true) ||
            description.contains("Auto-generated by YouTube", ignoreCase = true)

        val isMusicVideo = MusicVideoClassifier.isReliableMusicVideo(
            title = title,
            channelName = channelTitle,
            description = description,
            categoryId = categoryId,
            isTopicMusic = isTopicMusic,
            isShort = false,
            isLive = isLive,
            durationSeconds = durationSeconds
        )

        val viewCount = statistics?.get("viewCount")?.jsonPrimitive?.contentOrNull?.toLongOrNull() ?: -1L
        val likeCount = statistics?.get("likeCount")?.jsonPrimitive?.contentOrNull?.toLongOrNull() ?: -1L
        val dislikeCount = statistics?.get("dislikeCount")?.jsonPrimitive?.contentOrNull?.toLongOrNull() ?: -1L
        val commentCount = statistics?.get("commentCount")?.jsonPrimitive?.contentOrNull?.toLongOrNull() ?: -1L

        return VideoItem(
            id = id,
            url = "https://www.youtube.com/watch?v=$id",
            title = title,
            channelName = channelTitle,
            channelUrl = if (channelId.isNotBlank()) "https://www.youtube.com/channel/$channelId" else "",
            channelAvatarUrl = "",
            thumbnailUrl = resolvedThumb,
            viewCount = viewCount,
            viewCountText = AzFormatters.formatViews(viewCount, isLive, languageCode),
            uploadDateText = publishedAt,
            durationSeconds = durationSeconds,
            durationText = AzFormatters.formatDuration(durationSeconds, isLive, languageCode),
            isShort = isShort,
            isLive = isLive,
            isVerified = false,
            shortDescription = description.take(240),
            isTopicMusic = isTopicMusic,
            likeCount = likeCount,
            dislikeCount = dislikeCount,
            commentCount = commentCount,
            aspectRatio = thumbAspect ?: if (isTopicMusic) 1f else null,
            isMusicVideo = isMusicVideo,
            fullDescription = description,
            publishedTimestampMs = publishedTimestampMs,
            hasExactPublishTime = hasExactPublishTime
        )
    }

    fun parseSearchResponse(jsonText: String): ParsedSearchPage {
        val root = json.parseToJsonElement(jsonText).jsonObject
        val nextPageToken = root["nextPageToken"]?.jsonPrimitive?.contentOrNull
        val items = root["items"]?.jsonArray.orEmpty()

        val videoIds = mutableListOf<String>()
        val videos = mutableListOf<VideoItem>()
        val channels = mutableListOf<ChannelItemModel>()
        val playlists = mutableListOf<PlaylistItemModel>()

        items.forEach { el ->
            val obj = el.jsonObject
            val idElement = obj["id"] ?: return@forEach
            val snippet = obj["snippet"]?.jsonObject ?: return@forEach
            val thumb = bestThumbnailUrl(snippet["thumbnails"]?.jsonObject)

            val idObj = runCatching { idElement.jsonObject }.getOrNull()
            val kind = idObj?.get("kind")?.jsonPrimitive?.contentOrNull.orEmpty()
            val videoId = idObj?.get("videoId")?.jsonPrimitive?.contentOrNull
                ?: if (idElement is kotlinx.serialization.json.JsonPrimitive && idElement.isString) idElement.content else null
            val channelId = idObj?.get("channelId")?.jsonPrimitive?.contentOrNull
                ?: snippet["channelId"]?.jsonPrimitive?.contentOrNull.orEmpty()
            val playlistId = idObj?.get("playlistId")?.jsonPrimitive?.contentOrNull

            when {
                kind == "youtube#video" || (!videoId.isNullOrBlank() && kind.isEmpty()) -> {
                    if (!videoId.isNullOrBlank()) {
                        videoIds.add(videoId)
                        val title = DescriptionParser.unescapeHtml(snippet["title"]?.jsonPrimitive?.contentOrNull.orEmpty())
                        val channelTitle = DescriptionParser.unescapeHtml(snippet["channelTitle"]?.jsonPrimitive?.contentOrNull.orEmpty())
                        val description = DescriptionParser.unescapeHtml(snippet["description"]?.jsonPrimitive?.contentOrNull.orEmpty())
                        val rawPublishedAt = snippet["publishedAt"]?.jsonPrimitive?.contentOrNull
                        val publishedAt = formatIsoDate(rawPublishedAt)
                        val publishedTimestampMs = com.example.data.model.DescriptionParser.parseIsoTimestampMs(rawPublishedAt)
                        val hasExactPublishTime = com.example.data.model.DescriptionParser.hasExplicitTimeInIso(rawPublishedAt)
                        val liveBroadcast = snippet["liveBroadcastContent"]?.jsonPrimitive?.contentOrNull.orEmpty()
                        val isLive = liveBroadcast.equals("live", ignoreCase = true)
                        val resolvedThumb = thumb.ifBlank { "https://i.ytimg.com/vi/$videoId/hqdefault.jpg" }

                        videos.add(
                            VideoItem(
                                id = videoId,
                                url = "https://www.youtube.com/watch?v=$videoId",
                                title = title,
                                channelName = channelTitle,
                                channelUrl = if (channelId.isNotBlank()) "https://www.youtube.com/channel/$channelId" else "",
                                channelAvatarUrl = "",
                                thumbnailUrl = resolvedThumb,
                                viewCount = -1L,
                                viewCountText = "",
                                uploadDateText = publishedAt,
                                durationSeconds = 0L,
                                durationText = if (isLive) "CANLI" else "",
                                isShort = false,
                                isLive = isLive,
                                isVerified = false,
                                shortDescription = description.take(240),
                                isTopicMusic = channelTitle.endsWith(" - Topic", ignoreCase = true) || channelTitle.endsWith(" – Topic", ignoreCase = true),
                                fullDescription = description,
                                publishedTimestampMs = publishedTimestampMs,
                                hasExactPublishTime = hasExactPublishTime
                            )
                        )
                    }
                }
                kind == "youtube#channel" || (channelId.isNotBlank() && kind.isEmpty() && playlistId == null && videoId == null) -> {
                    val resolvedName = DescriptionParser.unescapeHtml(
                        snippet["title"]?.jsonPrimitive?.contentOrNull
                            ?: snippet["channelTitle"]?.jsonPrimitive?.contentOrNull.orEmpty()
                    )
                    channels.add(
                        ChannelItemModel(
                            url = "https://www.youtube.com/channel/$channelId",
                            name = resolvedName,
                            avatarUrl = thumb,
                            subscriberCount = -1L,
                            subscriberCountText = "",
                            streamCount = -1L,
                            isVerified = false,
                            description = DescriptionParser.unescapeHtml(snippet["description"]?.jsonPrimitive?.contentOrNull.orEmpty())
                        )
                    )
                }
                kind == "youtube#playlist" || !playlistId.isNullOrBlank() -> {
                    val pid = playlistId ?: return@forEach
                    val cid = snippet["channelId"]?.jsonPrimitive?.contentOrNull.orEmpty()
                    playlists.add(
                        PlaylistItemModel(
                            id = pid,
                            url = "https://www.youtube.com/playlist?list=$pid",
                            title = DescriptionParser.unescapeHtml(snippet["title"]?.jsonPrimitive?.contentOrNull.orEmpty()),
                            uploaderName = DescriptionParser.unescapeHtml(snippet["channelTitle"]?.jsonPrimitive?.contentOrNull.orEmpty()),
                            uploaderUrl = if (cid.isNotBlank()) "https://www.youtube.com/channel/$cid" else "",
                            thumbnailUrl = thumb,
                            streamCount = -1L,
                            isVerified = false,
                            isMix = pid.startsWith("RD"),
                            isAlbum = PlaylistInnertubeHelper.isAlbumPlaylistId(pid)
                        )
                    )
                }
            }
        }
        return ParsedSearchPage(
            videoIds = videoIds,
            videos = videos,
            channels = channels,
            playlists = playlists,
            nextPageToken = nextPageToken
        )
    }

    fun parsePlaylistMetadata(jsonText: String): PlaylistItemModel? {
        val root = json.parseToJsonElement(jsonText).jsonObject
        val item = root["items"]?.jsonArray?.firstOrNull()?.jsonObject ?: return null
        val id = item["id"]?.jsonPrimitive?.contentOrNull ?: return null
        val snippet = item["snippet"]?.jsonObject ?: return null
        val contentDetails = item["contentDetails"]?.jsonObject
        val channelId = snippet["channelId"]?.jsonPrimitive?.contentOrNull.orEmpty()
        return PlaylistItemModel(
            id = id,
            url = "https://www.youtube.com/playlist?list=$id",
            title = DescriptionParser.unescapeHtml(snippet["title"]?.jsonPrimitive?.contentOrNull.orEmpty()),
            uploaderName = DescriptionParser.unescapeHtml(snippet["channelTitle"]?.jsonPrimitive?.contentOrNull.orEmpty()),
            uploaderUrl = if (channelId.isNotBlank()) "https://www.youtube.com/channel/$channelId" else "",
            thumbnailUrl = bestThumbnailUrl(snippet["thumbnails"]?.jsonObject),
            streamCount = contentDetails?.get("itemCount")?.jsonPrimitive?.longOrNull ?: -1L,
            isAlbum = PlaylistInnertubeHelper.isAlbumPlaylistId(id)
        )
    }

    fun parsePlaylistItemsPage(jsonText: String): ParsedPlaylistPage {
        val root = json.parseToJsonElement(jsonText).jsonObject
        val nextPageToken = root["nextPageToken"]?.jsonPrimitive?.contentOrNull
        val totalResults = root["pageInfo"]?.jsonObject
            ?.get("totalResults")?.jsonPrimitive?.longOrNull ?: -1L
        val ids = root["items"]?.jsonArray.orEmpty().mapNotNull { el ->
            val obj = el.jsonObject
            obj["contentDetails"]?.jsonObject?.get("videoId")?.jsonPrimitive?.contentOrNull
                ?: obj["snippet"]?.jsonObject?.get("resourceId")?.jsonObject?.get("videoId")?.jsonPrimitive?.contentOrNull
        }
        return ParsedPlaylistPage(ids, nextPageToken, totalResults)
    }

    fun parseChannelMap(jsonText: String): Map<String, ChannelItemModel> {
        val root = json.parseToJsonElement(jsonText).jsonObject
        val items = root["items"]?.jsonArray.orEmpty()
        val map = mutableMapOf<String, ChannelItemModel>()
        items.forEach { el ->
            val obj = el.jsonObject
            val id = obj["id"]?.jsonPrimitive?.contentOrNull ?: return@forEach
            val snippet = obj["snippet"]?.jsonObject ?: return@forEach
            val stats = obj["statistics"]?.jsonObject
            val subs = if (stats?.get("hiddenSubscriberCount")?.jsonPrimitive?.contentOrNull == "true") {
                -1L
            } else {
                stats?.get("subscriberCount")?.jsonPrimitive?.contentOrNull?.toLongOrNull() ?: -1L
            }
            val videosCount = stats?.get("videoCount")?.jsonPrimitive?.contentOrNull?.toLongOrNull() ?: -1L
            map[id] = ChannelItemModel(
                url = "https://www.youtube.com/channel/$id",
                name = DescriptionParser.unescapeHtml(snippet["title"]?.jsonPrimitive?.contentOrNull.orEmpty()),
                avatarUrl = bestThumbnailUrl(snippet["thumbnails"]?.jsonObject),
                subscriberCount = subs,
                subscriberCountText = AzFormatters.formatSubscribers(subs),
                streamCount = videosCount,
                isVerified = false,
                description = DescriptionParser.unescapeHtml(snippet["description"]?.jsonPrimitive?.contentOrNull.orEmpty())
            )
        }
        return map
    }

    fun parseChannelFullDetails(jsonText: String): Pair<ChannelDetailsData, String?>? {
        val root = json.parseToJsonElement(jsonText).jsonObject
        val item = root["items"]?.jsonArray?.firstOrNull()?.jsonObject ?: return null
        val id = item["id"]?.jsonPrimitive?.contentOrNull ?: return null
        val snippet = item["snippet"]?.jsonObject ?: return null
        val stats = item["statistics"]?.jsonObject
        val uploadsPlaylistId = item["contentDetails"]?.jsonObject
            ?.get("relatedPlaylists")?.jsonObject
            ?.get("uploads")?.jsonPrimitive?.contentOrNull
        val bannerUrl = item["brandingSettings"]?.jsonObject
            ?.get("image")?.jsonObject
            ?.get("bannerExternalUrl")?.jsonPrimitive?.contentOrNull.orEmpty()
        val subs = if (stats?.get("hiddenSubscriberCount")?.jsonPrimitive?.contentOrNull == "true") {
            -1L
        } else {
            stats?.get("subscriberCount")?.jsonPrimitive?.contentOrNull?.toLongOrNull() ?: -1L
        }

        val videosCount = stats?.get("videoCount")?.jsonPrimitive?.contentOrNull?.toLongOrNull() ?: -1L
        val totalViews = stats?.get("viewCount")?.jsonPrimitive?.contentOrNull?.toLongOrNull() ?: -1L
        val rawCustomUrl = snippet["customUrl"]?.jsonPrimitive?.contentOrNull.orEmpty().trim()
        val handle = when {
            rawCustomUrl.startsWith("@") -> rawCustomUrl
            rawCustomUrl.isNotBlank() -> "@$rawCustomUrl"
            else -> ""
        }
        val rawCountry = snippet["country"]?.jsonPrimitive?.contentOrNull.orEmpty().trim()
        val countryDisplay = if (rawCountry.isNotBlank()) {
            val found = com.example.data.model.SupportedCountries.list.firstOrNull {
                it.code.equals(rawCountry, ignoreCase = true)
            }
            if (found != null) "${found.flagEmoji} ${found.nameAz}" else rawCountry
        } else ""
        val publishedMs = com.example.data.model.DescriptionParser.parseIsoTimestampMs(
            snippet["publishedAt"]?.jsonPrimitive?.contentOrNull
        )
        val joinedDateText = if (publishedMs > 0L) {
            com.example.data.model.DescriptionParser.formatFullDateAz(publishedMs, "")
        } else ""
        val totalViewCountText = if (totalViews >= 0L) {
            "${com.example.data.model.DescriptionParser.formatExactNumber(totalViews)} baxış"
        } else ""

        val details = ChannelDetailsData(
            url = "https://www.youtube.com/channel/$id",
            name = DescriptionParser.unescapeHtml(snippet["title"]?.jsonPrimitive?.contentOrNull.orEmpty()),
            avatarUrl = bestThumbnailUrl(snippet["thumbnails"]?.jsonObject),
            bannerUrl = bannerUrl,
            subscriberCount = subs,
            description = DescriptionParser.unescapeHtml(snippet["description"]?.jsonPrimitive?.contentOrNull.orEmpty()),
            isVerified = false,
            videos = emptyList(),
            shorts = emptyList(),
            videoCount = videosCount,
            handle = handle,
            country = countryDisplay,
            joinedDateText = joinedDateText,
            totalViewCount = totalViews,
            totalViewCountText = totalViewCountText
        )
        return details to uploadsPlaylistId
    }

    data class ChannelOacHint(
        val channelId: String,
        val isAutoGeneratedTopic: Boolean,
        val hasMusicTopic: Boolean
    )

    fun parseChannelOacHints(jsonText: String): Map<String, ChannelOacHint> {
        val root = runCatching { json.parseToJsonElement(jsonText).jsonObject }.getOrNull() ?: return emptyMap()
        val items = root["items"]?.jsonArray.orEmpty()
        val result = mutableMapOf<String, ChannelOacHint>()
        items.forEach { el ->
            val obj = el.jsonObject
            val id = obj["id"]?.jsonPrimitive?.contentOrNull?.takeIf { it.isNotBlank() } ?: return@forEach
            val snippet = obj["snippet"]?.jsonObject
            val title = DescriptionParser.unescapeHtml(snippet?.get("title")?.jsonPrimitive?.contentOrNull.orEmpty()).trim()
            val desc = DescriptionParser.unescapeHtml(snippet?.get("description")?.jsonPrimitive?.contentOrNull.orEmpty())
            val isTopic = title.endsWith(" - Topic", ignoreCase = true) ||
                title.endsWith(" – Topic", ignoreCase = true) ||
                desc.contains("Auto-generated by YouTube", ignoreCase = true) ||
                desc.contains("Provided to YouTube by", ignoreCase = true)
            val topicUrls = obj["topicDetails"]?.jsonObject
                ?.get("topicCategories")?.jsonArray.orEmpty()
                .mapNotNull { it.jsonPrimitive.contentOrNull }
            val hasMusicTopic = topicUrls.any { url ->
                val lower = url.lowercase(Locale.US)
                lower.contains("music") ||
                    lower.contains("singer") ||
                    lower.contains("musician") ||
                    lower.contains("rhythm_and_blues") ||
                    lower.contains("jazz") ||
                    lower.contains("reggae") ||
                    lower.contains("hip_hop") ||
                    lower.contains("electronic")
            }
            result[id] = ChannelOacHint(
                channelId = id,
                isAutoGeneratedTopic = isTopic,
                hasMusicTopic = hasMusicTopic
            )
        }
        return result
    }

    fun parseCommentThreadsPage(jsonText: String): ParsedCommentsPage {
        val root = json.parseToJsonElement(jsonText).jsonObject
        val nextPageToken = root["nextPageToken"]?.jsonPrimitive?.contentOrNull
        val totalResults = root["pageInfo"]?.jsonObject
            ?.get("totalResults")?.jsonPrimitive?.longOrNull ?: -1L
        val comments = root["items"]?.jsonArray.orEmpty().mapNotNull { el ->
            val thread = el.jsonObject
            val id = thread["id"]?.jsonPrimitive?.contentOrNull ?: return@mapNotNull null
            val snippet = thread["snippet"]?.jsonObject ?: return@mapNotNull null
            val topLevelObj = snippet["topLevelComment"]?.jsonObject
            val topCommentId = topLevelObj?.get("id")?.jsonPrimitive?.contentOrNull ?: id
            val topLevel = topLevelObj?.get("snippet")?.jsonObject ?: return@mapNotNull null

            val inlineReplies = thread["replies"]?.jsonObject
                ?.get("comments")?.jsonArray.orEmpty()
                .mapNotNull { replyEl ->
                    parseSingleDataApiComment(replyEl.jsonObject)
                }

            val base = parseSingleDataApiComment(
                commentObj = topLevelObj,
                fallbackId = topCommentId,
                replyCountOverride = snippet["totalReplyCount"]?.jsonPrimitive?.intOrNull ?: 0
            ) ?: return@mapNotNull null

            val needsMoreRepliesToken = if (base.replyCount > inlineReplies.size) {
                "PARENT::$topCommentId"
            } else null

            base.copy(
                replies = inlineReplies,
                repliesNextPageToken = needsMoreRepliesToken
            )
        }
        return ParsedCommentsPage(comments, nextPageToken, totalResults)
    }

    fun parseCommentRepliesPage(jsonText: String): ParsedCommentsPage {
        val root = json.parseToJsonElement(jsonText).jsonObject
        val nextPageToken = root["nextPageToken"]?.jsonPrimitive?.contentOrNull
        val totalResults = root["pageInfo"]?.jsonObject
            ?.get("totalResults")?.jsonPrimitive?.longOrNull ?: -1L
        val comments = root["items"]?.jsonArray.orEmpty().mapNotNull { el ->
            parseSingleDataApiComment(el.jsonObject)
        }
        return ParsedCommentsPage(comments, nextPageToken, totalResults)
    }

    private fun parseSingleDataApiComment(
        commentObj: JsonObject,
        fallbackId: String? = null,
        replyCountOverride: Int = 0
    ): CommentModel? {
        val id = commentObj["id"]?.jsonPrimitive?.contentOrNull ?: fallbackId ?: return null
        val snippet = commentObj["snippet"]?.jsonObject ?: return null
        val likeCount = snippet["likeCount"]?.jsonPrimitive?.longOrNull ?: 0L
        val publishedAt = snippet["publishedAt"]?.jsonPrimitive?.contentOrNull
        val updatedAt = snippet["updatedAt"]?.jsonPrimitive?.contentOrNull
        val pubMs = com.example.data.model.DescriptionParser.parseIsoTimestampMs(publishedAt)
        val updMs = com.example.data.model.DescriptionParser.parseIsoTimestampMs(updatedAt)
        val isEdited = pubMs > 0L && updMs > pubMs + 60_000L

        return CommentModel(
            id = id,
            authorName = DescriptionParser.unescapeHtml(snippet["authorDisplayName"]?.jsonPrimitive?.contentOrNull.orEmpty()),
            authorAvatarUrl = snippet["authorProfileImageUrl"]?.jsonPrimitive?.contentOrNull.orEmpty(),
            text = DescriptionParser.unescapeHtml(snippet["textDisplay"]?.jsonPrimitive?.contentOrNull.orEmpty()),
            dateText = formatIsoDate(publishedAt),
            likeCountText = if (likeCount > 0L) AzFormatters.formatLikes(likeCount) else "",
            replyCount = replyCountOverride,
            isHearted = false,
            isPinned = false,
            isVerified = false,
            isEdited = isEdited,
            authorChannelUrl = snippet["authorChannelUrl"]?.jsonPrimitive?.contentOrNull.orEmpty()
        )
    }

    fun parseApiError(statusCode: Int, jsonText: String): YouTubeApiErrorInfo {
        return runCatching {
            val errObj = json.parseToJsonElement(jsonText).jsonObject["error"]?.jsonObject
            val message = errObj?.get("message")?.jsonPrimitive?.contentOrNull ?: "HTTP $statusCode"
            val reason = errObj?.get("errors")?.jsonArray?.firstOrNull()?.jsonObject
                ?.get("reason")?.jsonPrimitive?.contentOrNull.orEmpty()
            YouTubeApiErrorInfo(statusCode = statusCode, reason = reason, message = message)
        }.getOrElse {
            YouTubeApiErrorInfo(statusCode = statusCode, reason = "", message = "HTTP $statusCode")
        }
    }

    private fun bestThumbnailUrl(thumbs: JsonObject?): String = bestThumbnailWithAspect(thumbs).first

    private fun bestThumbnailWithAspect(thumbs: JsonObject?): Pair<String, Float?> {
        if (thumbs == null) return "" to null
        val order = listOf("maxres", "standard", "high", "medium", "default")
        for (key in order) {
            val obj = thumbs[key]?.jsonObject ?: continue
            val url = obj["url"]?.jsonPrimitive?.contentOrNull
            if (!url.isNullOrBlank()) {
                val normalizedUrl = if (url.startsWith("//")) "https:$url" else url
                val w = obj["width"]?.jsonPrimitive?.intOrNull ?: 0
                val h = obj["height"]?.jsonPrimitive?.intOrNull ?: 0
                val aspect = if (w > 0 && h > 0 && w == h) 1f else null
                return normalizedUrl to aspect
            }
        }
        return "" to null
    }

    private fun formatIsoDate(iso: String?, languageCode: String = "az"): String {
        return AzFormatters.formatRelativeDate(iso, languageCode = languageCode)
    }
}
