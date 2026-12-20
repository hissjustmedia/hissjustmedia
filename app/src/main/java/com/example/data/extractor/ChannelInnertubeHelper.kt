package com.example.data.extractor

import android.util.Log
import com.example.data.model.AzFormatters
import com.example.data.model.ChannelExternalLink
import com.example.data.model.ChannelHomeShelf
import com.example.data.model.ChannelItemModel
import com.example.data.model.ChannelLinkPlatform
import com.example.data.model.ChannelProfileData
import com.example.data.model.ChannelTabDescriptor
import com.example.data.model.ChannelTabSortTokens
import com.example.data.model.ChannelTabType
import com.example.data.model.CommentModel
import com.example.data.model.CommunityPollOption
import com.example.data.model.CommunityPostModel
import com.example.data.model.DescriptionParser
import com.example.data.model.PagedCommentsResult
import com.example.data.model.PagedPlaylistsResult
import com.example.data.model.PagedPostsResult
import com.example.data.model.PlaylistItemModel
import com.example.data.model.ShortsEligibilityRules
import com.example.data.model.SupportedCountries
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
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.floatOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.longOrNull
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonObject
import org.schabi.newpipe.extractor.NewPipe
import org.schabi.newpipe.extractor.downloader.Request
import java.net.URI
import java.util.Locale

data class PagedChannelVideosResult(
    val videos: List<VideoItem>,
    val nextContinuation: String? = null,
    val hasMore: Boolean = false,
    val sortTokens: ChannelTabSortTokens = ChannelTabSortTokens()
)

data class ChannelAboutDetails(
    val description: String = "",
    val links: List<ChannelExternalLink> = emptyList(),
    val canonicalUrl: String = "",
    val handle: String = "",
    val country: String = "",
    val joinedDateText: String = "",
    val viewCountText: String = "",
    val viewCount: Long = -1L,
    val subscriberCountText: String = "",
    val videoCountText: String = "",
    val messageUrl: String? = null
)

object ChannelInnertubeHelper {

    private const val WEB_VERSION = "2.20260401.01.00"
    private const val TAG = "YouTubeGoChannel"
    private const val PARAMS_ABOUT = "EgVhYm91dPIGBAoCEgA%3D"
    private const val PARAMS_CHANNELS = "EghjaGFubmVsc_IGBAoCUAA%3D"

    private val json = Json { ignoreUnknownKeys = true }

    fun upgradeToHighResAvatar(url: String): String {
        if (url.isBlank()) return ""
        val clean = if (url.startsWith("//")) "https:$url" else url
        return if (clean.contains("yt3.googleusercontent.com") || clean.contains("yt3.ggpht.com")) {
            clean.replace(Regex("""=s\d+[^/?#]*"""), "=s0")
                .let { if (!it.contains("=s")) "$it=s0" else it }
        } else clean
    }

    fun upgradeToHighResBanner(url: String): String {
        if (url.isBlank()) return ""
        val clean = if (url.startsWith("//")) "https:$url" else url
        return if (clean.contains("yt3.googleusercontent.com") || clean.contains("lh3.googleusercontent.com")) {
            clean.replace(Regex("""=w\d+[^/?#]*"""), "=w2560-fcrop64=1,00005a57ffffa5a8-k-c0xffffffff-no-nd-rj")
        } else clean
    }

    fun upgradeToOriginalUncroppedBanner(url: String): String {
        if (url.isBlank()) return ""
        val clean = if (url.startsWith("//")) "https:$url" else url
        return if (clean.contains("yt3.googleusercontent.com") || clean.contains("lh3.googleusercontent.com")) {
            clean.replace(Regex("""=[ws]\d+[^/?#]*"""), "=s0")
        } else clean
    }

    suspend fun resolveChannelId(urlOrId: String, countryCode: String = "AZ", languageCode: String = "az"): String? =
        withContext(Dispatchers.IO) {
            val trimmed = urlOrId.trim()
            if (trimmed.isBlank()) return@withContext null
            if (trimmed.startsWith("UC") && trimmed.length >= 20 && !trimmed.contains("/")) {
                return@withContext trimmed
            }
            Regex("""/channel/(UC[a-zA-Z0-9_-]+)""").find(trimmed)?.groupValues?.getOrNull(1)?.let {
                return@withContext it
            }
            val fullUrl = when {
                trimmed.startsWith("http://") || trimmed.startsWith("https://") -> trimmed
                trimmed.startsWith("@") -> "https://www.youtube.com/$trimmed"
                else -> "https://www.youtube.com/$trimmed"
            }
            val resolvedJson = postInnertube(
                endpoint = "navigation/resolve_url",
                countryCode = countryCode,
                languageCode = languageCode,
                body = buildJsonObject {
                    putContext(languageCode, countryCode)
                    put("url", fullUrl)
                }.toString()
            ) ?: return@withContext null
            val root = runCatching { json.parseToJsonElement(resolvedJson) }.getOrNull() ?: return@withContext null
            findFirstBrowseIdStartingWithUC(root)
        }

    suspend fun fetchChannelProfile(
        channelUrlOrId: String,
        countryCode: String = "AZ",
        languageCode: String = "az"
    ): ChannelProfileData? = withContext(Dispatchers.IO) {
        val channelId = resolveChannelId(channelUrlOrId, countryCode, languageCode)
            ?: return@withContext null

        val homeJson = browseChannel(channelId, null, countryCode, languageCode) ?: return@withContext null
        val homeRoot = runCatching { json.parseToJsonElement(homeJson).jsonObject }.getOrNull()
            ?: return@withContext null

        // Also fetch About tab or aboutChannelRenderer continuation for links, joined date, country, total views
        val aboutDetails = fetchChannelAbout(channelId, homeRoot, countryCode, languageCode)

        val headerMeta = parseHeader(homeRoot, channelId)
        val allTabsRaw = parseTabs(homeRoot)

        // Fetch /channels tab to check following channels count & list
        val channelsTab = allTabsRaw.firstOrNull { it.urlPath.endsWith("/channels") || it.params == PARAMS_CHANNELS }
        val homeShelves = parseHomeShelves(homeRoot)
        val homeFollowing = homeShelves.flatMap { it.channels }.distinctBy { it.url }

        val followingList = if (channelsTab != null) {
            fetchChannelFollowing(channelId, channelsTab.params, countryCode, languageCode)
                .ifEmpty { homeFollowing }
        } else {
            fetchChannelFollowing(channelId, PARAMS_CHANNELS, countryCode, languageCode)
                .ifEmpty { homeFollowing }
        }

        val isTopic = TopicChannelRules.isTopicChannel(headerMeta.title)
        val isOac = !isTopic && headerMeta.isOac

        val orderedTabs = buildOrderedTabs(allTabsRaw, isOac)
        val bio = aboutDetails.description.ifBlank { headerMeta.descriptionPreview }
        val allLinks = mergeLinks(aboutDetails.links, bio)
        val detectedMessageUrl = aboutDetails.messageUrl ?: detectMessageLink(allLinks)

        val canonical = aboutDetails.canonicalUrl.ifBlank {
            if (headerMeta.handle.isNotBlank()) "https://www.youtube.com/${headerMeta.handle}"
            else "https://www.youtube.com/channel/$channelId"
        }

        val handle = headerMeta.handle.ifBlank { aboutDetails.handle }.let { h ->
            if (h.isNotBlank() && !h.startsWith("@")) "@$h" else h
        }

        ChannelProfileData(
            channelId = channelId,
            canonicalUrl = canonical,
            handle = handle,
            name = headerMeta.title.ifBlank { "YouTube Kanalı" },
            avatarUrl = headerMeta.avatarUrl,
            highResAvatarUrl = upgradeToHighResAvatar(headerMeta.avatarUrl),
            bannerUrl = headerMeta.bannerUrl,
            highResBannerUrl = upgradeToOriginalUncroppedBanner(headerMeta.bannerUrl),
            subscriberCount = headerMeta.subscriberCount,
            subscriberCountText = headerMeta.subscriberCountText.ifBlank {
                if (headerMeta.subscriberCount >= 0L) AzFormatters.formatSubscribers(headerMeta.subscriberCount, languageCode) else ""
            },
            videoCount = headerMeta.videoCount,
            followingCount = followingList.size.toLong(),
            description = bio,
            isVerified = headerMeta.isVerified,
            isOfficialArtistChannel = isOac,
            links = allLinks,
            messageUrl = detectedMessageUrl,
            country = aboutDetails.country,
            joinedDateText = aboutDetails.joinedDateText,
            totalViewCount = aboutDetails.viewCount,
            totalViewCountText = aboutDetails.viewCountText,
            availableTabs = orderedTabs,
            homeShelves = homeShelves,
            trailerVideo = parseTrailerVideo(homeRoot, headerMeta.title, headerMeta.avatarUrl, channelId, languageCode),
            initialFollowingChannels = followingList
        )
    }

    suspend fun verifyOacBadgesBatch(
        channelIds: List<String>,
        countryCode: String = "AZ",
        languageCode: String = "az"
    ): Map<String, Boolean> = withContext(Dispatchers.IO) {
        val cleanIds = channelIds.map { it.trim() }.filter { it.startsWith("UC") }.distinct()
        if (cleanIds.isEmpty()) return@withContext emptyMap()
        val result = mutableMapOf<String, Boolean>()
        cleanIds.chunked(6).forEach { chunk ->
            val chunkResults = coroutineScope {
                chunk.map { cid ->
                    async {
                        val isOac = runCatching {
                            val homeJson = browseChannel(cid, null, countryCode, languageCode) ?: return@runCatching false
                            val homeRoot = json.parseToJsonElement(homeJson).jsonObject
                            val headerMeta = parseHeader(homeRoot, cid)
                            !TopicChannelRules.isTopicChannel(headerMeta.title) && headerMeta.isOac
                        }.getOrDefault(false)
                        cid to isOac
                    }
                }.awaitAll()
            }
            chunkResults.forEach { (cid, isOac) -> result[cid] = isOac }
        }
        result
    }

    suspend fun fetchChannelTabVideos(
        browseId: String,
        params: String?,
        continuationToken: String? = null,
        isShortsTab: Boolean = false,
        isLiveTab: Boolean = false,
        fallbackChannelName: String = "",
        fallbackChannelAvatar: String = "",
        countryCode: String = "AZ",
        languageCode: String = "az"
    ): PagedChannelVideosResult = withContext(Dispatchers.IO) {
        val body = buildJsonObject {
            putContext(languageCode, countryCode)
            if (!continuationToken.isNullOrBlank()) {
                put("continuation", continuationToken)
            } else {
                put("browseId", browseId)
                if (!params.isNullOrBlank()) put("params", params)
            }
        }.toString()

        val raw = postInnertube("browse", countryCode, languageCode, body)
            ?: return@withContext PagedChannelVideosResult(emptyList())
        val root = runCatching { json.parseToJsonElement(raw).jsonObject }.getOrNull()
            ?: return@withContext PagedChannelVideosResult(emptyList())

        val headerMeta = parseHeader(root, browseId)
        val sortTokens = parseSortTokens(root)
        val nextCont = extractGridContinuationToken(root)
        val videos = parseGridVideos(
            root = root,
            channelName = headerMeta.title.ifBlank { fallbackChannelName },
            channelAvatar = headerMeta.avatarUrl.ifBlank { fallbackChannelAvatar },
            channelId = browseId,
            forceShort = isShortsTab,
            forceLiveTab = isLiveTab,
            languageCode = languageCode
        )

        PagedChannelVideosResult(
            videos = videos,
            nextContinuation = nextCont,
            hasMore = !nextCont.isNullOrBlank(),
            sortTokens = sortTokens
        )
    }

    suspend fun fetchChannelPlaylists(
        browseId: String,
        params: String?,
        continuationToken: String? = null,
        countryCode: String = "AZ",
        languageCode: String = "az"
    ): PagedPlaylistsResult = withContext(Dispatchers.IO) {
        val body = buildJsonObject {
            putContext(languageCode, countryCode)
            if (!continuationToken.isNullOrBlank()) {
                put("continuation", continuationToken)
            } else {
                put("browseId", browseId)
                if (!params.isNullOrBlank()) put("params", params)
            }
        }.toString()

        val raw = postInnertube("browse", countryCode, languageCode, body)
            ?: return@withContext PagedPlaylistsResult(emptyList())
        val root = runCatching { json.parseToJsonElement(raw).jsonObject }.getOrNull()
            ?: return@withContext PagedPlaylistsResult(emptyList())

        val playlists = parsePlaylistsFromElement(root)
        val nextCont = extractGridContinuationToken(root)
        PagedPlaylistsResult(
            playlists = playlists,
            nextPageToken = nextCont,
            hasMore = !nextCont.isNullOrBlank()
        )
    }

    suspend fun fetchChannelPosts(
        browseId: String,
        params: String?,
        continuationToken: String? = null,
        isViewerCommunity: Boolean = false,
        countryCode: String = "AZ",
        languageCode: String = "az"
    ): PagedPostsResult = withContext(Dispatchers.IO) {
        val body = buildJsonObject {
            putContext(languageCode, countryCode)
            if (!continuationToken.isNullOrBlank()) {
                put("continuation", continuationToken)
            } else {
                put("browseId", browseId)
                if (!params.isNullOrBlank()) put("params", params)
            }
        }.toString()

        val raw = postInnertube("browse", countryCode, languageCode, body)
            ?: return@withContext PagedPostsResult(emptyList())
        val root = runCatching { json.parseToJsonElement(raw).jsonObject }.getOrNull()
            ?: return@withContext PagedPostsResult(emptyList())

        val posts = parseRichPostsFromElement(root, browseId, isViewerCommunity)
        val nextCont = extractGridContinuationToken(root)
        PagedPostsResult(
            posts = posts,
            nextPageToken = nextCont,
            hasMore = !nextCont.isNullOrBlank()
        )
    }

    suspend fun fetchPostComments(
        commentsContinuation: String,
        postId: String = "",
        countryCode: String = "AZ",
        languageCode: String = "az"
    ): Result<PagedCommentsResult> = withContext(Dispatchers.IO) {
        var raw: String? = if (commentsContinuation.isNotBlank() && !commentsContinuation.startsWith("UC")) {
            val body = buildJsonObject {
                putContext(languageCode, countryCode)
                put("continuation", commentsContinuation)
            }.toString()
            postInnertube("browse", countryCode, languageCode, body)
                ?: postInnertube("next", countryCode, languageCode, body)
        } else null

        if (raw == null && postId.isNotBlank()) {
            val resolvedJson = postInnertube(
                endpoint = "navigation/resolve_url",
                countryCode = countryCode,
                languageCode = languageCode,
                body = buildJsonObject {
                    putContext(languageCode, countryCode)
                    put("url", "https://www.youtube.com/post/$postId")
                }.toString()
            )
            val resolvedObj = resolvedJson?.let { runCatching { json.parseToJsonElement(it).jsonObject }.getOrNull() }
            val browseEp = resolvedObj?.let { findFirstObjectNamed(it, "browseEndpoint") }
            val bid = browseEp?.get("browseId")?.jsonPrimitive?.contentOrNull
            val bParams = browseEp?.get("params")?.jsonPrimitive?.contentOrNull
            if (!bid.isNullOrBlank()) {
                val browseRaw = browseChannel(bid, bParams, countryCode, languageCode)
                raw = browseRaw
                // Often the post detail page puts the comments section in a continuation token
                val browseRoot = browseRaw?.let { runCatching { json.parseToJsonElement(it).jsonObject }.getOrNull() }
                val inlineComments = browseRoot?.let { extractFirstContinuationToken(it) }
                if (!inlineComments.isNullOrBlank() && browseRaw?.contains("commentEntityPayload") != true && browseRaw?.contains("commentRenderer") != true) {
                    val contBody = buildJsonObject {
                        putContext(languageCode, countryCode)
                        put("continuation", inlineComments)
                    }.toString()
                    raw = postInnertube("browse", countryCode, languageCode, contBody) ?: browseRaw
                }
            }
        }

        val finalRaw = raw ?: return@withContext Result.success(PagedCommentsResult(emptyList(), null, false))
        val root = runCatching { json.parseToJsonElement(finalRaw).jsonObject }.getOrNull()
            ?: return@withContext Result.success(PagedCommentsResult(emptyList(), null, false))

        val comments = mutableListOf<CommentModel>()
        fun walk(el: JsonElement) {
            when (el) {
                is JsonObject -> {
                    el["commentRenderer"]?.jsonObject?.let { cr ->
                        val cid = cr["commentId"]?.jsonPrimitive?.contentOrNull ?: return@let
                        val author = readText(cr["authorText"]?.jsonObject).orEmpty()
                        val avatar = extractBestThumb(cr["authorThumbnail"]?.jsonObject?.get("thumbnails")?.jsonArray)
                        val text = readText(cr["contentText"]?.jsonObject).orEmpty()
                        val date = AzFormatters.formatRelativeText(readText(cr["publishedTimeText"]?.jsonObject))
                        val likes = readText(cr["voteCount"]?.jsonObject).orEmpty()
                        val replies = cr["replyCount"]?.jsonPrimitive?.intOrNull ?: 0
                        comments.add(
                            CommentModel(
                                id = cid,
                                authorName = author,
                                authorAvatarUrl = avatar,
                                text = text,
                                dateText = date,
                                likeCountText = likes,
                                replyCount = replies,
                                isHearted = cr["actionButtons"]?.jsonObject?.toString()?.contains("creatorHeart") == true,
                                isPinned = cr["pinnedCommentBadge"] != null,
                                isVerified = cr["authorCommentBadge"] != null
                            )
                        )
                    }
                    el["commentEntityPayload"]?.jsonObject?.let { payload ->
                        val props = payload["properties"]?.jsonObject
                        val authorObj = payload["author"]?.jsonObject
                        val toolbar = payload["toolbar"]?.jsonObject
                        val cid = props?.get("commentId")?.jsonPrimitive?.contentOrNull ?: return@let
                        val text = props["content"]?.jsonObject?.get("content")?.jsonPrimitive?.contentOrNull.orEmpty()
                        val author = authorObj?.get("displayName")?.jsonPrimitive?.contentOrNull.orEmpty()
                        val avatar = authorObj?.get("avatarThumbnailUrl")?.jsonPrimitive?.contentOrNull.orEmpty()
                        val date = AzFormatters.formatRelativeText(props["publishedTime"]?.jsonPrimitive?.contentOrNull)
                        val likes = toolbar?.get("likeCountNotliked")?.jsonPrimitive?.contentOrNull
                            ?: toolbar?.get("likeCountLiked")?.jsonPrimitive?.contentOrNull ?: ""
                        comments.add(
                            CommentModel(
                                id = cid,
                                authorName = author,
                                authorAvatarUrl = avatar,
                                text = text,
                                dateText = date,
                                likeCountText = likes,
                                replyCount = toolbar?.get("replyCount")?.jsonPrimitive?.contentOrNull?.toIntOrNull() ?: 0,
                                isHearted = false,
                                isPinned = false,
                                isVerified = authorObj?.get("isVerified")?.jsonPrimitive?.booleanOrNull == true
                            )
                        )
                    }
                    el.values.forEach(::walk)
                }
                is JsonArray -> el.forEach(::walk)
                else -> Unit
            }
        }
        walk(root)
        val nextCont = extractFirstContinuationToken(root)
        Result.success(
            PagedCommentsResult(
                comments = comments.distinctBy { it.id },
                nextPage = null,
                hasMore = !nextCont.isNullOrBlank(),
                nextPageToken = nextCont
            )
        )
    }

    suspend fun fetchChannelFollowing(
        browseId: String,
        params: String = PARAMS_CHANNELS,
        countryCode: String = "AZ",
        languageCode: String = "az"
    ): List<ChannelItemModel> = withContext(Dispatchers.IO) {
        val raw = browseChannel(browseId, params, countryCode, languageCode) ?: return@withContext emptyList()
        val root = runCatching { json.parseToJsonElement(raw).jsonObject }.getOrNull()
            ?: return@withContext emptyList()
        parseChannelsFromElement(root)
    }

    private fun fetchChannelAbout(
        channelId: String,
        homeRoot: JsonObject,
        countryCode: String,
        languageCode: String
    ): ChannelAboutDetails {
        // Check if homeRoot already contains continuation token for aboutChannelRenderer
        val aboutToken = findAboutContinuationToken(homeRoot)
        val aboutJson = if (!aboutToken.isNullOrBlank()) {
            postInnertube(
                endpoint = "browse",
                countryCode = countryCode,
                languageCode = languageCode,
                body = buildJsonObject {
                    putContext(languageCode, countryCode)
                    put("continuation", aboutToken)
                }.toString()
            )
        } else {
            browseChannel(channelId, PARAMS_ABOUT, countryCode, languageCode)
        }

        val root = aboutJson?.let { runCatching { json.parseToJsonElement(it).jsonObject }.getOrNull() }
            ?: homeRoot

        val aboutVm = findFirstObjectNamed(root, "aboutChannelViewModel")
            ?: findFirstObjectNamed(root, "channelAboutFullMetadataRenderer")

        if (aboutVm != null) {
            val desc = aboutVm["description"]?.jsonPrimitive?.contentOrNull
                ?: readText(aboutVm["description"]?.jsonObject)
                ?: ""
            val canonical = aboutVm["canonicalChannelUrl"]?.jsonPrimitive?.contentOrNull.orEmpty()
            val country = aboutVm["country"]?.jsonPrimitive?.contentOrNull
                ?: readText(aboutVm["country"]?.jsonObject)
                ?: ""
            val joined = aboutVm["joinedDateText"]?.jsonObject?.get("content")?.jsonPrimitive?.contentOrNull
                ?: readText(aboutVm["joinedDateText"]?.jsonObject)
                ?: ""
            val viewText = aboutVm["viewCountText"]?.jsonPrimitive?.contentOrNull
                ?: readText(aboutVm["viewCountText"]?.jsonObject)
                ?: ""
            val subsText = aboutVm["subscriberCountText"]?.jsonPrimitive?.contentOrNull
                ?: readText(aboutVm["subscriberCountText"]?.jsonObject)
                ?: ""
            val vidText = aboutVm["videoCountText"]?.jsonPrimitive?.contentOrNull
                ?: readText(aboutVm["videoCountText"]?.jsonObject)
                ?: ""
            val handle = aboutVm["displayCanonicalChannelUrl"]?.jsonPrimitive?.contentOrNull
                ?.substringAfter("youtube.com/", "")
                ?.takeIf { it.startsWith("@") }
                .orEmpty()

            val links = mutableListOf<ChannelExternalLink>()
            aboutVm["links"]?.jsonArray?.forEach { linkEl ->
                val vm = linkEl.jsonObject["channelExternalLinkViewModel"]?.jsonObject ?: linkEl.jsonObject
                val title = vm["title"]?.jsonObject?.get("content")?.jsonPrimitive?.contentOrNull
                    ?: readText(vm["title"]?.jsonObject)
                    ?: ""
                val rawLink = vm["link"]?.jsonObject?.get("commandRuns")?.jsonArray?.firstOrNull()
                    ?.jsonObject?.get("onTap")?.jsonObject?.get("innertubeCommand")?.jsonObject
                    ?.get("urlEndpoint")?.jsonObject?.get("url")?.jsonPrimitive?.contentOrNull
                    ?: vm["navigationEndpoint"]?.jsonObject?.get("urlEndpoint")?.jsonObject?.get("url")?.jsonPrimitive?.contentOrNull
                    ?: vm["link"]?.jsonObject?.get("content")?.jsonPrimitive?.contentOrNull
                    ?: ""
                val cleanUrl = DescriptionParser.unwrapYouTubeRedirect(rawLink).let { u ->
                    if (u.isNotBlank() && !u.startsWith("http", ignoreCase = true) && !u.startsWith("mailto:", ignoreCase = true)) {
                        "https://$u"
                    } else u
                }
                if (cleanUrl.isNotBlank()) {
                    links.add(
                        ChannelExternalLink(
                            title = title.ifBlank { cleanUrl },
                            url = cleanUrl,
                            platform = detectPlatform(cleanUrl, title)
                        )
                    )
                }
            }

            // Also check primaryLinks in classic renderer
            aboutVm["primaryLinks"]?.jsonArray?.forEach { plEl ->
                val obj = plEl.jsonObject
                val title = readText(obj["title"]?.jsonObject).orEmpty()
                val rawUrl = obj["navigationEndpoint"]?.jsonObject?.get("urlEndpoint")?.jsonObject?.get("url")?.jsonPrimitive?.contentOrNull.orEmpty()
                val cleanUrl = DescriptionParser.unwrapYouTubeRedirect(rawUrl)
                if (cleanUrl.isNotBlank()) {
                    links.add(
                        ChannelExternalLink(
                            title = title.ifBlank { cleanUrl },
                            url = cleanUrl,
                            platform = detectPlatform(cleanUrl, title)
                        )
                    )
                }
            }

            val email = aboutVm["businessEmailLabel"]?.jsonObject?.get("content")?.jsonPrimitive?.contentOrNull
                ?.takeIf { it.contains("@") }
            val msgUrl = email?.let { "mailto:$it" }

            return ChannelAboutDetails(
                description = desc,
                links = links.distinctBy { it.url.lowercase(Locale.US) },
                canonicalUrl = canonical,
                handle = handle,
                country = translateCountryIfPossible(country, languageCode),
                joinedDateText = joined,
                viewCountText = viewText,
                viewCount = viewText.filter { it.isDigit() }.toLongOrNull() ?: -1L,
                subscriberCountText = subsText,
                videoCountText = vidText,
                messageUrl = msgUrl
            )
        }

        return ChannelAboutDetails()
    }

    private fun browseChannel(
        browseId: String,
        params: String?,
        countryCode: String,
        languageCode: String
    ): String? {
        val body = buildJsonObject {
            putContext(languageCode, countryCode)
            put("browseId", browseId)
            if (!params.isNullOrBlank()) {
                put("params", params)
            }
        }.toString()
        return postInnertube("browse", countryCode, languageCode, body)
    }

    private data class ParsedHeaderMeta(
        val title: String = "",
        val handle: String = "",
        val avatarUrl: String = "",
        val bannerUrl: String = "",
        val subscriberCount: Long = -1L,
        val subscriberCountText: String = "",
        val videoCount: Long = -1L,
        val descriptionPreview: String = "",
        val isVerified: Boolean = false,
        val isOac: Boolean = false
    )

    private fun parseHeader(root: JsonObject, channelId: String): ParsedHeaderMeta {
        val header = root["header"]?.jsonObject ?: return ParsedHeaderMeta()

        // 1. Modern pageHeaderRenderer -> pageHeaderViewModel
        val pageHeaderVm = header["pageHeaderRenderer"]?.jsonObject
            ?.get("content")?.jsonObject
            ?.get("pageHeaderViewModel")?.jsonObject
        if (pageHeaderVm != null) {
            val title = pageHeaderVm["title"]?.jsonObject
                ?.get("dynamicTextViewModel")?.jsonObject
                ?.get("text")?.jsonObject
                ?.get("content")?.jsonPrimitive?.contentOrNull
                ?: header["pageHeaderRenderer"]?.jsonObject?.get("pageTitle")?.jsonPrimitive?.contentOrNull
                ?: ""

            val avatarSources = pageHeaderVm["image"]?.jsonObject
                ?.get("decoratedAvatarViewModel")?.jsonObject
                ?.get("avatar")?.jsonObject
                ?.get("avatarViewModel")?.jsonObject
                ?.get("image")?.jsonObject
                ?.get("sources")?.jsonArray
            val avatarUrl = extractBestThumb(avatarSources)

            val bannerSources = pageHeaderVm["banner"]?.jsonObject
                ?.get("imageBannerViewModel")?.jsonObject
                ?.get("image")?.jsonObject
                ?.get("sources")?.jsonArray
            val bannerUrl = extractBestThumb(bannerSources)

            var handle = ""
            var subsText = ""
            var videoCount = -1L
            val metaRows = pageHeaderVm["metadata"]?.jsonObject
                ?.get("contentMetadataViewModel")?.jsonObject
                ?.get("metadataRows")?.jsonArray.orEmpty()
            metaRows.forEach { rowEl ->
                rowEl.jsonObject["metadataParts"]?.jsonArray.orEmpty().forEach { partEl ->
                    val txt = partEl.jsonObject["text"]?.jsonObject?.get("content")?.jsonPrimitive?.contentOrNull
                        ?.trim().orEmpty()
                    when {
                        txt.startsWith("@") && handle.isBlank() -> handle = txt
                        txt.contains("subscriber", ignoreCase = true) ||
                            txt.contains("abunə", ignoreCase = true) -> subsText = txt
                        txt.contains("video", ignoreCase = true) -> {
                            videoCount = parseCompactCount(txt)
                        }
                    }
                }
            }

            val descPreview = pageHeaderVm["description"]?.jsonObject
                ?.get("descriptionPreviewViewModel")?.jsonObject
                ?.get("description")?.jsonObject
                ?.get("content")?.jsonPrimitive?.contentOrNull.orEmpty()

            val titleAndBadgesStr = buildString {
                append(pageHeaderVm["title"]?.toString().orEmpty())
                append(header["pageHeaderRenderer"]?.jsonObject?.get("badges")?.toString().orEmpty())
            }
            val isTopicTitle = TopicChannelRules.isTopicChannel(title)
            val isOac = !isTopicTitle && (
                titleAndBadgesStr.contains("AUDIO_BADGE", ignoreCase = true) ||
                    titleAndBadgesStr.contains("OFFICIAL_ARTIST", ignoreCase = true) ||
                    titleAndBadgesStr.contains("MUSIC_NOTE", ignoreCase = true) ||
                    titleAndBadgesStr.contains("Official Artist", ignoreCase = true)
                )
            val isVerified = isOac ||
                titleAndBadgesStr.contains("CHECK_CIRCLE_FILLED", ignoreCase = true) ||
                titleAndBadgesStr.contains("CHECK_CIRCLE", ignoreCase = true)

            return ParsedHeaderMeta(
                title = title,
                handle = handle,
                avatarUrl = avatarUrl,
                bannerUrl = bannerUrl,
                subscriberCount = parseCompactCount(subsText),
                subscriberCountText = subsText,
                videoCount = videoCount,
                descriptionPreview = descPreview,
                isVerified = isVerified,
                isOac = isOac
            )
        }

        // 2. Classic c4TabbedHeaderRenderer
        val c4 = header["c4TabbedHeaderRenderer"]?.jsonObject
        if (c4 != null) {
            val title = c4["title"]?.jsonPrimitive?.contentOrNull.orEmpty()
            val handle = readText(c4["channelHandleText"]?.jsonObject).orEmpty()
            val avatar = extractBestThumb(c4["avatar"]?.jsonObject?.get("thumbnails")?.jsonArray)
            val banner = extractBestThumb(c4["banner"]?.jsonObject?.get("thumbnails")?.jsonArray)
            val subsText = readText(c4["subscriberCountText"]?.jsonObject).orEmpty()
            val videosText = readText(c4["videosCountText"]?.jsonObject).orEmpty()
            val badgesStr = c4["badges"]?.toString().orEmpty()
            val isTopicC4 = TopicChannelRules.isTopicChannel(title)
            val isOac = !isTopicC4 && (
                badgesStr.contains("AUDIO_BADGE", ignoreCase = true) ||
                    badgesStr.contains("OFFICIAL_ARTIST", ignoreCase = true) ||
                    badgesStr.contains("VERIFIED_ARTIST", ignoreCase = true) ||
                    badgesStr.contains("Official Artist", ignoreCase = true)
                )
            val isVerified = isOac || badgesStr.contains("CHECK", ignoreCase = true) ||
                badgesStr.contains("VERIFIED", ignoreCase = true)
            return ParsedHeaderMeta(
                title = title,
                handle = handle,
                avatarUrl = avatar,
                bannerUrl = banner,
                subscriberCount = parseCompactCount(subsText),
                subscriberCountText = subsText,
                videoCount = parseCompactCount(videosText),
                isVerified = isVerified,
                isOac = isOac
            )
        }

        return ParsedHeaderMeta()
    }

    private data class RawTabItem(
        val type: ChannelTabType?,
        val title: String,
        val browseId: String,
        val params: String,
        val urlPath: String
    )

    private fun parseTabs(root: JsonObject): List<RawTabItem> {
        val tabs = root["contents"]?.jsonObject
            ?.get("twoColumnBrowseResultsRenderer")?.jsonObject
            ?.get("tabs")?.jsonArray.orEmpty()

        val result = mutableListOf<RawTabItem>()
        tabs.forEach { el ->
            val tr = el.jsonObject["tabRenderer"]?.jsonObject ?: return@forEach
            val title = tr["title"]?.jsonPrimitive?.contentOrNull.orEmpty()
            val ep = tr["endpoint"]?.jsonObject
            val browseEp = ep?.get("browseEndpoint")?.jsonObject
            val browseId = browseEp?.get("browseId")?.jsonPrimitive?.contentOrNull.orEmpty()
            val params = browseEp?.get("params")?.jsonPrimitive?.contentOrNull.orEmpty()
            val webUrl = ep?.get("commandMetadata")?.jsonObject
                ?.get("webCommandMetadata")?.jsonObject
                ?.get("url")?.jsonPrimitive?.contentOrNull.orEmpty().lowercase(Locale.US)

            val type = when {
                webUrl.endsWith("/featured") || params.startsWith("EghmZWF0dXJl") ||
                    title.equals("Home", true) || title.equals("Əsas səhifə", true) -> ChannelTabType.HOME
                webUrl.endsWith("/videos") || params.startsWith("EgZ2aWRlb3") ||
                    title.equals("Videos", true) || title.equals("Videolar", true) -> ChannelTabType.VIDEOS
                webUrl.endsWith("/shorts") || params.startsWith("EgZzaG9ydH") ||
                    title.equals("Shorts", true) -> ChannelTabType.SHORTS
                webUrl.endsWith("/streams") || params.startsWith("EgdzdHJlYW1z") ||
                    title.equals("Live", true) || title.equals("Canlı", true) -> ChannelTabType.LIVE
                webUrl.endsWith("/releases") || params.startsWith("EghyZWxlYXNl") ||
                    title.equals("Releases", true) || title.equals("Buraxılışlar", true) || title.equals("Buraxılış", true) -> ChannelTabType.RELEASES
                webUrl.endsWith("/podcasts") || params.startsWith("Eghwb2RjYXN0") ||
                    title.equals("Podcasts", true) || title.equals("Podkastlar", true) -> ChannelTabType.PODCASTS
                webUrl.endsWith("/playlists") || params.startsWith("EglwbGF5bGlzd") ||
                    title.equals("Playlists", true) || title.equals("Playlistlər", true) -> ChannelTabType.PLAYLISTS
                webUrl.endsWith("/posts") || params.startsWith("EgVwb3N0c") ||
                    title.equals("Posts", true) || title.equals("Postlar", true) -> ChannelTabType.POSTS
                webUrl.endsWith("/community") -> {
                    if (result.any { it.type == ChannelTabType.POSTS }) ChannelTabType.COMMUNITY
                    else ChannelTabType.POSTS
                }
                title.equals("Community", ignoreCase = true) || title.equals("İctimai", ignoreCase = true) -> {
                    if (result.any { it.type == ChannelTabType.POSTS }) ChannelTabType.COMMUNITY
                    else ChannelTabType.POSTS
                }
                else -> null
            }

            if (browseId.isNotBlank()) {
                result.add(RawTabItem(type, title, browseId, params, webUrl))
            }
        }
        return result
    }

    private fun buildOrderedTabs(rawTabs: List<RawTabItem>, isOac: Boolean): List<ChannelTabDescriptor> {
        val byType = linkedMapOf<ChannelTabType, ChannelTabDescriptor>()
        rawTabs.forEach { raw ->
            val type = raw.type ?: return@forEach
            if (type == ChannelTabType.RELEASES && !isOac) return@forEach
            if (!byType.containsKey(type)) {
                byType[type] = ChannelTabDescriptor(
                    type = type,
                    title = type.labelAz,
                    browseId = raw.browseId,
                    params = raw.params
                )
            }
        }
        val desiredOrder = listOf(
            ChannelTabType.HOME,
            ChannelTabType.VIDEOS,
            ChannelTabType.SHORTS,
            ChannelTabType.LIVE,
            ChannelTabType.RELEASES,
            ChannelTabType.PODCASTS,
            ChannelTabType.PLAYLISTS,
            ChannelTabType.POSTS,
            ChannelTabType.COMMUNITY
        )
        return desiredOrder.mapNotNull { byType[it] }
    }

    private fun parseTrailerVideo(
        root: JsonObject,
        channelName: String,
        channelAvatar: String,
        channelId: String,
        languageCode: String = "az"
    ): VideoItem? {
        val trailer = findFirstObjectNamed(root, "channelVideoPlayerRenderer")
            ?: findFirstObjectNamed(root, "channelFeaturedContentRenderer")
            ?: return null

        val vid = trailer["videoId"]?.jsonPrimitive?.contentOrNull?.takeIf { it.isNotBlank() }
            ?: trailer["items"]?.jsonArray?.firstOrNull()?.jsonObject
                ?.get("videoRenderer")?.jsonObject?.get("videoId")?.jsonPrimitive?.contentOrNull
            ?: return null

        val title = readText(trailer["title"]?.jsonObject)
            ?: readText(trailer["items"]?.jsonArray?.firstOrNull()?.jsonObject?.get("videoRenderer")?.jsonObject?.get("title")?.jsonObject)
            ?: "Kanal treyleri"

        val viewText = readText(trailer["viewCountText"]?.jsonObject).orEmpty()
        val parsedViews = parseCompactCount(viewText, languageCode)
        val formattedViews = if (parsedViews >= 0L) AzFormatters.formatViews(parsedViews, false, languageCode) else viewText
        val dateText = AzFormatters.formatRelativeText(readText(trailer["publishedTimeText"]?.jsonObject), languageCode = languageCode)
        return VideoItem(
            id = vid,
            url = "https://www.youtube.com/watch?v=$vid",
            title = title,
            channelName = channelName,
            channelUrl = "https://www.youtube.com/channel/$channelId",
            channelAvatarUrl = channelAvatar,
            thumbnailUrl = "https://i.ytimg.com/vi/$vid/hqdefault.jpg",
            viewCount = parsedViews,
            viewCountText = formattedViews,
            uploadDateText = dateText,
            durationSeconds = 0L,
            durationText = ""
        )
    }

    private fun parseHomeShelves(root: JsonObject): List<ChannelHomeShelf> {
        val shelves = mutableListOf<ChannelHomeShelf>()
        val seenIds = mutableSetOf<String>()

        fun walk(el: JsonElement) {
            when (el) {
                is JsonObject -> {
                    el["shelfRenderer"]?.jsonObject?.let { shelf ->
                        val title = readText(shelf["title"]?.jsonObject).orEmpty()
                        val subtitle = readText(shelf["subtitle"]?.jsonObject).orEmpty()
                        val videos = parseGridVideos(shelf, "", "", "", forceShort = false, forceLiveTab = false)
                        val playlists = parsePlaylistsFromElement(shelf)
                        val channels = parseChannelsFromElement(shelf)
                        val isShorts = title.contains("Shorts", ignoreCase = true) ||
                            (videos.isNotEmpty() && videos.all { it.isShort })
                        val isRelease = title.contains("Release", ignoreCase = true) ||
                            title.contains("Album", ignoreCase = true) ||
                            title.contains("Buraxılış", ignoreCase = true)
                        if (videos.isNotEmpty() || playlists.isNotEmpty() || channels.isNotEmpty()) {
                            val sid = "shelf_${title}_${shelves.size}"
                            if (seenIds.add(sid)) {
                                shelves.add(
                                    ChannelHomeShelf(
                                        id = sid,
                                        title = title.ifBlank { "Videolar" },
                                        subtitle = subtitle,
                                        videos = videos,
                                        playlists = playlists,
                                        channels = channels,
                                        isShortsShelf = isShorts,
                                        isReleaseShelf = isRelease
                                    )
                                )
                            }
                        }
                    }
                    el["reelShelfRenderer"]?.jsonObject?.let { reelShelf ->
                        val title = readText(reelShelf["title"]?.jsonObject).orEmpty().ifBlank { "Shorts" }
                        val shorts = parseGridVideos(reelShelf, "", "", "", forceShort = true, forceLiveTab = false)
                        if (shorts.isNotEmpty()) {
                            val sid = "reels_${title}_${shelves.size}"
                            if (seenIds.add(sid)) {
                                shelves.add(
                                    ChannelHomeShelf(
                                        id = sid,
                                        title = title,
                                        videos = shorts,
                                        isShortsShelf = true
                                    )
                                )
                            }
                        }
                    }
                    el.values.forEach(::walk)
                }
                is JsonArray -> el.forEach(::walk)
                else -> Unit
            }
        }
        walk(root)
        return shelves
    }

    private fun parseSortTokens(root: JsonObject): ChannelTabSortTokens {
        val bar = findFirstObjectNamed(root, "feedFilterChipBarRenderer") ?: return ChannelTabSortTokens()
        var latest: String? = null
        var popular: String? = null
        var oldest: String? = null
        val contents = bar["contents"]?.jsonArray.orEmpty()
        contents.forEachIndexed { idx, el ->
            val chip = el.jsonObject["chipCloudChipRenderer"]?.jsonObject ?: return@forEachIndexed
            val text = readText(chip["text"]?.jsonObject).orEmpty().lowercase(Locale.US)
            val token = chip["navigationEndpoint"]?.jsonObject
                ?.get("continuationCommand")?.jsonObject
                ?.get("token")?.jsonPrimitive?.contentOrNull
            when {
                idx == 0 || text.contains("latest") || text.contains("recent") || text.contains("ən son") ->
                    if (latest == null) latest = token
                text.contains("popular") || text.contains("populyar") ->
                    if (popular == null) popular = token
                text.contains("oldest") || text.contains("köhnə") ->
                    if (oldest == null) oldest = token
            }
        }
        return ChannelTabSortTokens(latestToken = latest, popularToken = popular, oldestToken = oldest)
    }

    private fun parseGridVideos(
        root: JsonObject,
        channelName: String,
        channelAvatar: String,
        channelId: String,
        forceShort: Boolean,
        forceLiveTab: Boolean,
        languageCode: String = "az"
    ): List<VideoItem> {
        val out = linkedMapOf<String, VideoItem>()

        fun addVideo(v: VideoItem) {
            if (v.id.isBlank()) return
            out.putIfAbsent(v.id, v)
        }

        fun walk(el: JsonElement) {
            when (el) {
                is JsonObject -> {
                    el["shortsLockupViewModel"]?.jsonObject?.let { vm ->
                        parseShortsLockup(vm, channelName, channelAvatar, channelId, languageCode)?.let(::addVideo)
                    }
                    el["reelItemRenderer"]?.jsonObject?.let { r ->
                        parseReelItem(r, channelName, channelAvatar, channelId, languageCode)?.let(::addVideo)
                    }
                    el["videoRenderer"]?.jsonObject?.let { vr ->
                        parseVideoRenderer(vr, channelName, channelAvatar, channelId, forceShort, forceLiveTab, languageCode)?.let(::addVideo)
                    }
                    el["gridVideoRenderer"]?.jsonObject?.let { gvr ->
                        parseVideoRenderer(gvr, channelName, channelAvatar, channelId, forceShort, forceLiveTab, languageCode)?.let(::addVideo)
                    }
                    el["playlistVideoRenderer"]?.jsonObject?.let { pvr ->
                        parseVideoRenderer(pvr, channelName, channelAvatar, channelId, forceShort, forceLiveTab, languageCode)?.let(::addVideo)
                    }
                    el["lockupViewModel"]?.jsonObject?.let { lvm ->
                        parseLockupVideo(lvm, channelName, channelAvatar, channelId, forceShort, forceLiveTab, languageCode)?.let(::addVideo)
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

    private fun parseLockupVideo(
        vm: JsonObject,
        channelName: String,
        channelAvatar: String,
        channelId: String,
        forceShort: Boolean,
        forceLiveTab: Boolean,
        languageCode: String = "az"
    ): VideoItem? {
        val contentType = vm["contentType"]?.jsonPrimitive?.contentOrNull.orEmpty()
        if (contentType.isNotBlank() &&
            !contentType.contains("VIDEO", ignoreCase = true) &&
            !contentType.contains("SHORT", ignoreCase = true)
        ) {
            return null
        }
        val vid = vm["contentId"]?.jsonPrimitive?.contentOrNull?.takeIf { it.length == 11 } ?: return null
        val meta = vm["metadata"]?.jsonObject?.get("lockupMetadataViewModel")?.jsonObject ?: return null
        val title = meta["title"]?.jsonObject?.get("content")?.jsonPrimitive?.contentOrNull.orEmpty()
        if (title.isBlank()) return null

        val rows = meta["metadata"]?.jsonObject?.get("contentMetadataViewModel")?.jsonObject
            ?.get("metadataRows")?.jsonArray.orEmpty()
        val parts = rows.flatMap { r ->
            r.jsonObject["metadataParts"]?.jsonArray.orEmpty().mapNotNull { p ->
                p.jsonObject["text"]?.jsonObject?.get("content")?.jsonPrimitive?.contentOrNull?.trim()
            }
        }
        val viewsTextRaw = parts.firstOrNull {
            it.contains("view", true) ||
                it.contains("baxış", true) ||
                it.contains("baxis", true) ||
                it.contains("watching", true) ||
                it.contains("izləy", true) ||
                it.contains("görüntüleme", true) ||
                it.contains("izlenme", true) ||
                it.contains("просм", true) ||
                it.contains("vues", true) ||
                it.contains("aufruf", true)
        }.orEmpty()
        val dateRaw = parts.firstOrNull {
            it.contains("ago", true) ||
                it.contains("əvvəl", true) ||
                it.contains("önce", true) ||
                it.contains("назад", true) ||
                it.contains("тому", true)
        }.orEmpty()
        val viewCount = parseCompactCount(viewsTextRaw, languageCode)
        val thumbViewModel = vm["contentImage"]?.jsonObject?.get("thumbnailViewModel")?.jsonObject
        val thumbSources = thumbViewModel?.get("image")?.jsonObject?.get("sources")?.jsonArray
        val (bestThumb, thumbAspect) = extractBestThumbAndAspect(thumbSources)
        val thumb = bestThumb.ifBlank { "https://i.ytimg.com/vi/$vid/hqdefault.jpg" }

        val badgeDurationText = findBadgeDurationText(thumbViewModel).orEmpty()
        val durationSec = if (badgeDurationText.isNotBlank()) {
            TopicChannelRules.parseDurationSeconds(badgeDurationText)
        } else 0L
        val explicitShortCue = forceShort ||
            contentType.contains("SHORT", true) ||
            vm.toString().contains("reelWatchEndpoint", true)
        val isShort = explicitShortCue &&
            (durationSec == 0L || durationSec <= ShortsEligibilityRules.MAX_SHORTS_DURATION_SECONDS) &&
            (thumbAspect == null || thumbAspect <= 1.08f)

        return VideoItem(
            id = vid,
            url = if (isShort) "https://www.youtube.com/shorts/$vid" else "https://www.youtube.com/watch?v=$vid",
            title = title,
            channelName = channelName,
            channelUrl = if (channelId.isNotBlank()) "https://www.youtube.com/channel/$channelId" else "",
            channelAvatarUrl = channelAvatar,
            thumbnailUrl = thumb,
            viewCount = viewCount,
            viewCountText = if (viewCount >= 0L) AzFormatters.formatViews(viewCount, forceLiveTab, languageCode) else viewsTextRaw,
            uploadDateText = AzFormatters.formatRelativeText(dateRaw, languageCode = languageCode),
            durationSeconds = durationSec,
            durationText = badgeDurationText,
            isShort = isShort,
            isLive = forceLiveTab && viewsTextRaw.contains("watching", true),
            aspectRatio = thumbAspect
        )
    }

    private fun parseVideoRenderer(
        vr: JsonObject,
        fallbackChannelName: String,
        fallbackAvatar: String,
        fallbackChannelId: String,
        forceShort: Boolean,
        forceLiveTab: Boolean,
        languageCode: String = "az"
    ): VideoItem? {
        val vid = vr["videoId"]?.jsonPrimitive?.contentOrNull?.takeIf { it.isNotBlank() } ?: return null
        val title = readText(vr["title"]?.jsonObject).orEmpty()
        if (title.isBlank()) return null

        val durationText = readText(vr["lengthText"]?.jsonObject).orEmpty()
        val durationSec = TopicChannelRules.parseDurationSeconds(durationText)
        val badgesStr = vr["badges"]?.toString().orEmpty() + vr["thumbnailOverlays"]?.toString().orEmpty()
        val isLive = badgesStr.contains("\"LIVE\"", ignoreCase = true) ||
            badgesStr.contains("BADGE_STYLE_TYPE_LIVE_NOW", ignoreCase = true) ||
            (forceLiveTab && durationText.isBlank() && readText(vr["viewCountText"]?.jsonObject)?.contains("watching", true) == true)

        val navObj = vr["navigationEndpoint"]?.jsonObject
        val navUrl = navObj?.get("commandMetadata")?.jsonObject
            ?.get("webCommandMetadata")?.jsonObject
            ?.get("url")?.jsonPrimitive?.contentOrNull.orEmpty()

        val (rawThumb, thumbAspect) = extractBestThumbAndAspect(vr["thumbnail"]?.jsonObject?.get("thumbnails")?.jsonArray)
        val explicitShort = forceShort ||
            navUrl.contains("/shorts/", ignoreCase = true) ||
            navObj?.get("reelWatchEndpoint") != null ||
            badgesStr.contains("\"SHORTS\"", ignoreCase = true)
        val isShort = explicitShort &&
            !isLive &&
            (durationSec == 0L || durationSec <= ShortsEligibilityRules.MAX_SHORTS_DURATION_SECONDS) &&
            (thumbAspect == null || thumbAspect <= 1.08f)

        val viewTextRaw = readText(vr["viewCountText"]?.jsonObject)
            ?: readText(vr["shortViewCountText"]?.jsonObject)
            ?: ""
        val viewCount = parseCompactCount(viewTextRaw, languageCode)
        val formattedView = if (viewCount >= 0L) AzFormatters.formatViews(viewCount, isLive, languageCode) else viewTextRaw

        val dateRaw = readText(vr["publishedTimeText"]?.jsonObject).orEmpty()
        val formattedDate = AzFormatters.formatRelativeText(dateRaw, languageCode = languageCode)

        val thumb = rawThumb.ifBlank { "https://i.ytimg.com/vi/$vid/hqdefault.jpg" }

        val chName = readText(vr["shortBylineText"]?.jsonObject)
            ?: readText(vr["ownerText"]?.jsonObject)
            ?: fallbackChannelName
        val chId = fallbackChannelId

        return VideoItem(
            id = vid,
            url = if (isShort) "https://www.youtube.com/shorts/$vid" else "https://www.youtube.com/watch?v=$vid",
            title = title,
            channelName = chName,
            channelUrl = if (chId.isNotBlank()) "https://www.youtube.com/channel/$chId" else "",
            channelAvatarUrl = fallbackAvatar,
            thumbnailUrl = thumb,
            viewCount = viewCount,
            viewCountText = formattedView,
            uploadDateText = formattedDate,
            durationSeconds = durationSec,
            durationText = if (isLive) AzFormatters.formatDuration(0L, isLive = true, languageCode = languageCode) else durationText,
            isShort = isShort,
            isLive = isLive,
            aspectRatio = thumbAspect
        )
    }

    private fun parseShortsLockup(
        vm: JsonObject,
        channelName: String,
        channelAvatar: String,
        channelId: String,
        languageCode: String = "az"
    ): VideoItem? {
        val cmd = vm["onTap"]?.jsonObject?.get("innertubeCommand")?.jsonObject
        val watchEp = cmd?.get("reelWatchEndpoint")?.jsonObject ?: cmd?.get("watchEndpoint")?.jsonObject
        val navUrl = cmd?.get("commandMetadata")?.jsonObject
            ?.get("webCommandMetadata")?.jsonObject
            ?.get("url")?.jsonPrimitive?.contentOrNull.orEmpty()
        val entityId = vm["entityId"]?.jsonPrimitive?.contentOrNull.orEmpty()

        val vid = watchEp?.get("videoId")?.jsonPrimitive?.contentOrNull?.takeIf { it.isNotBlank() }
            ?: Regex("""/shorts/([a-zA-Z0-9_-]{11})""").find(navUrl)?.groupValues?.getOrNull(1)
            ?: entityId.removePrefix("shorts-shelf-item-").takeIf { it.length == 11 }
            ?: return null

        val overlayMeta = vm["overlayMetadata"]?.jsonObject
        val title = overlayMeta?.get("primaryText")?.jsonObject?.get("content")?.jsonPrimitive?.contentOrNull
            ?: vm["accessibilityText"]?.jsonPrimitive?.contentOrNull?.substringBefore(",")
            ?: "Shorts"
        val viewsText = overlayMeta?.get("secondaryText")?.jsonObject?.get("content")?.jsonPrimitive?.contentOrNull.orEmpty()
        val thumbSources = vm["thumbnailViewModel"]?.jsonObject?.get("thumbnailViewModel")?.jsonObject
            ?.get("image")?.jsonObject?.get("sources")?.jsonArray
            ?: watchEp?.get("thumbnail")?.jsonObject?.get("thumbnails")?.jsonArray
        val (bestThumb, aspect) = extractBestThumbAndAspect(thumbSources)
        val thumb = bestThumb.ifBlank { "https://i.ytimg.com/vi/$vid/hqdefault.jpg" }
        val viewsCount = parseCompactCount(viewsText, languageCode)
        return VideoItem(
            id = vid,
            url = "https://www.youtube.com/shorts/$vid",
            title = title,
            channelName = channelName,
            channelUrl = if (channelId.isNotBlank()) "https://www.youtube.com/channel/$channelId" else "",
            channelAvatarUrl = channelAvatar,
            thumbnailUrl = thumb,
            viewCount = viewsCount,
            viewCountText = if (viewsCount >= 0L) AzFormatters.formatViews(viewsCount, false, languageCode) else viewsText,
            uploadDateText = "",
            durationSeconds = 30L,
            durationText = "",
            isShort = true,
            aspectRatio = aspect ?: (9f / 16f)
        )
    }

    private fun parseReelItem(
        r: JsonObject,
        channelName: String,
        channelAvatar: String,
        channelId: String,
        languageCode: String = "az"
    ): VideoItem? {
        val vid = r["videoId"]?.jsonPrimitive?.contentOrNull?.takeIf { it.isNotBlank() } ?: return null
        val title = readText(r["headline"]?.jsonObject).orEmpty().ifBlank { "Shorts" }
        val viewsText = readText(r["viewCountText"]?.jsonObject).orEmpty()
        val (bestThumb, aspect) = extractBestThumbAndAspect(r["thumbnail"]?.jsonObject?.get("thumbnails")?.jsonArray)
        val thumb = bestThumb.ifBlank { "https://i.ytimg.com/vi/$vid/hqdefault.jpg" }
        val viewsCount = parseCompactCount(viewsText, languageCode)
        return VideoItem(
            id = vid,
            url = "https://www.youtube.com/shorts/$vid",
            title = title,
            channelName = channelName,
            channelUrl = if (channelId.isNotBlank()) "https://www.youtube.com/channel/$channelId" else "",
            channelAvatarUrl = channelAvatar,
            thumbnailUrl = thumb,
            viewCount = viewsCount,
            viewCountText = if (viewsCount >= 0L) AzFormatters.formatViews(viewsCount, false, languageCode) else viewsText,
            uploadDateText = "",
            durationSeconds = 30L,
            durationText = "",
            isShort = true,
            aspectRatio = aspect ?: (9f / 16f)
        )
    }

    private fun parsePlaylistsFromElement(root: JsonObject): List<PlaylistItemModel> {
        val out = linkedMapOf<String, PlaylistItemModel>()

        fun walk(el: JsonElement) {
            when (el) {
                is JsonObject -> {
                    el["gridPlaylistRenderer"]?.jsonObject?.let { pr ->
                        parsePlaylistRenderer(pr)?.let { out.putIfAbsent(it.id, it) }
                    }
                    el["playlistRenderer"]?.jsonObject?.let { pr ->
                        parsePlaylistRenderer(pr)?.let { out.putIfAbsent(it.id, it) }
                    }
                    el["lockupViewModel"]?.jsonObject?.let { vm ->
                        parseLockupPlaylist(vm)?.let { out.putIfAbsent(it.id, it) }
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

    private fun parsePlaylistRenderer(pr: JsonObject): PlaylistItemModel? {
        val pid = pr["playlistId"]?.jsonPrimitive?.contentOrNull?.takeIf { it.isNotBlank() } ?: return null
        val title = readText(pr["title"]?.jsonObject).orEmpty()
        if (title.isBlank()) return null
        val countText = readText(pr["videoCountText"]?.jsonObject) ?: pr["videoCount"]?.jsonPrimitive?.contentOrNull.orEmpty()
        val count = Regex("""\d+""").find(countText.replace(",", "").replace(" ", ""))?.value?.toLongOrNull() ?: -1L
        val thumb = extractBestThumb(
            pr["thumbnail"]?.jsonObject?.get("thumbnails")?.jsonArray
                ?: pr["thumbnails"]?.jsonArray?.firstOrNull()?.jsonObject?.get("thumbnails")?.jsonArray
                ?: pr["thumbnailRenderer"]?.jsonObject?.get("playlistVideoThumbnailRenderer")?.jsonObject
                    ?.get("thumbnail")?.jsonObject?.get("thumbnails")?.jsonArray
        )
        val subtitle = readText(pr["shortBylineText"]?.jsonObject)
            ?: readText(pr["publishedTimeText"]?.jsonObject)
            ?: ""
        return PlaylistItemModel(
            id = pid,
            url = "https://www.youtube.com/playlist?list=$pid",
            title = title,
            uploaderName = subtitle,
            uploaderUrl = "",
            thumbnailUrl = thumb,
            streamCount = count,
            isAlbum = PlaylistInnertubeHelper.isAlbumPlaylistId(pid)
        )
    }

    private fun parseLockupPlaylist(vm: JsonObject): PlaylistItemModel? {
        val contentType = vm["contentType"]?.jsonPrimitive?.contentOrNull.orEmpty()
        if (contentType.isNotBlank() &&
            !contentType.contains("PLAYLIST", ignoreCase = true) &&
            !contentType.contains("ALBUM", ignoreCase = true) &&
            !contentType.contains("PODCAST", ignoreCase = true)
        ) {
            return null
        }
        val pid = vm["contentId"]?.jsonPrimitive?.contentOrNull?.takeIf { it.isNotBlank() } ?: return null
        val meta = vm["metadata"]?.jsonObject?.get("lockupMetadataViewModel")?.jsonObject
        val title = meta?.get("title")?.jsonObject?.get("content")?.jsonPrimitive?.contentOrNull.orEmpty()
        if (title.isBlank()) return null

        val rows = meta?.get("metadata")?.jsonObject?.get("contentMetadataViewModel")?.jsonObject
            ?.get("metadataRows")?.jsonArray.orEmpty()
        val parts = rows.flatMap { r ->
            r.jsonObject["metadataParts"]?.jsonArray.orEmpty().mapNotNull { p ->
                p.jsonObject["text"]?.jsonObject?.get("content")?.jsonPrimitive?.contentOrNull?.trim()
                    ?.takeIf { it.isNotBlank() }
            }
        }.filterNot { it.equals("View full playlist", true) || it.equals("View full podcast", true) }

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
        val thumb = extractBestThumb(thumbSources)

        val badgeText = vm["contentImage"]?.jsonObject?.toString().orEmpty()
        val count = Regex("""(\d+)\s*(?:video|episode|track)""", RegexOption.IGNORE_CASE)
            .find(badgeText)?.groupValues?.getOrNull(1)?.toLongOrNull() ?: -1L

        return PlaylistItemModel(
            id = pid,
            url = "https://www.youtube.com/playlist?list=$pid",
            title = title,
            uploaderName = parts.joinToString(" • "),
            uploaderUrl = "",
            thumbnailUrl = thumb,
            streamCount = count,
            isAlbum = PlaylistInnertubeHelper.isAlbumPlaylistId(pid) ||
                contentType.contains("ALBUM", ignoreCase = true)
        )
    }

    private fun parseChannelsFromElement(root: JsonObject): List<ChannelItemModel> {
        val out = linkedMapOf<String, ChannelItemModel>()
        fun walk(el: JsonElement) {
            when (el) {
                is JsonObject -> {
                    (el["gridChannelRenderer"]?.jsonObject ?: el["channelRenderer"]?.jsonObject)?.let { cr ->
                        val cid = cr["channelId"]?.jsonPrimitive?.contentOrNull ?: return@let
                        val name = readText(cr["title"]?.jsonObject).orEmpty()
                        if (name.isBlank()) return@let
                        val avatar = extractBestThumb(cr["thumbnail"]?.jsonObject?.get("thumbnails")?.jsonArray)
                        val subsText = readText(cr["subscriberCountText"]?.jsonObject).orEmpty()
                        val subs = parseCompactCount(subsText)
                        val webUrl = cr["navigationEndpoint"]?.jsonObject?.get("commandMetadata")?.jsonObject
                            ?.get("webCommandMetadata")?.jsonObject?.get("url")?.jsonPrimitive?.contentOrNull.orEmpty()
                        val handle = if (webUrl.startsWith("/@")) webUrl.removePrefix("/") else ""
                        val isVerified = cr["ownerBadges"]?.toString()?.contains("CHECK", ignoreCase = true) == true
                        out.putIfAbsent(
                            cid,
                            ChannelItemModel(
                                url = "https://www.youtube.com/channel/$cid",
                                name = name,
                                avatarUrl = avatar,
                                subscriberCount = subs,
                                subscriberCountText = if (subs >= 0L) AzFormatters.formatSubscribers(subs) else subsText,
                                streamCount = -1L,
                                isVerified = isVerified,
                                description = readText(cr["descriptionSnippet"]?.jsonObject).orEmpty(),
                                handle = handle
                            )
                        )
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

    private fun parseRichPostsFromElement(
        root: JsonObject,
        fallbackChannelId: String,
        isViewerCommunity: Boolean
    ): List<CommunityPostModel> {
        val out = linkedMapOf<String, CommunityPostModel>()

        fun parsePostObject(post: JsonObject) {
            val postId = post["postId"]?.jsonPrimitive?.contentOrNull?.takeIf { it.isNotBlank() } ?: return
            val author = readText(post["authorText"]?.jsonObject).orEmpty()
            val avatar = extractBestThumb(post["authorThumbnail"]?.jsonObject?.get("thumbnails")?.jsonArray)
            val cid = post["authorEndpoint"]?.jsonObject?.get("browseEndpoint")?.jsonObject
                ?.get("browseId")?.jsonPrimitive?.contentOrNull ?: fallbackChannelId
            val published = AzFormatters.formatRelativeText(readText(post["publishedTimeText"]?.jsonObject))
            val text = readRunsWithLinks(post["contentText"]?.jsonObject).trim()

            // Images (single or multi-image)
            val images = mutableListOf<String>()
            val attachment = post["backstageAttachment"]?.jsonObject
            attachment?.get("backstageImageRenderer")?.jsonObject?.let { imgR ->
                val url = extractBestThumb(imgR["image"]?.jsonObject?.get("thumbnails")?.jsonArray)
                if (url.isNotBlank()) images.add(upgradeToOriginalUncroppedBanner(url))
            }
            attachment?.get("postMultiImageRenderer")?.jsonObject?.get("images")?.jsonArray?.forEach { imgEl ->
                val imgR = imgEl.jsonObject["backstageImageRenderer"]?.jsonObject ?: return@forEach
                val url = extractBestThumb(imgR["image"]?.jsonObject?.get("thumbnails")?.jsonArray)
                if (url.isNotBlank()) images.add(upgradeToOriginalUncroppedBanner(url))
            }

            // Linked Video
            val vr = attachment?.get("videoRenderer")?.jsonObject
            val vid = vr?.get("videoId")?.jsonPrimitive?.contentOrNull
            val linkedVideo = if (!vid.isNullOrBlank()) {
                parseVideoRenderer(vr, author, avatar, cid, forceShort = false, forceLiveTab = false)
            } else {
                val fromText = com.example.data.api.YouTubeLinkExtractor.extractFirstVideoId(text)?.videoId
                fromText?.let { id ->
                    VideoItem(
                        id = id,
                        url = "https://www.youtube.com/watch?v=$id",
                        title = "Paylaşılan YouTube Videosu",
                        channelName = author,
                        channelUrl = "https://www.youtube.com/channel/$cid",
                        channelAvatarUrl = avatar,
                        thumbnailUrl = "https://i.ytimg.com/vi/$id/hqdefault.jpg",
                        viewCount = -1L,
                        viewCountText = "",
                        uploadDateText = published,
                        durationSeconds = 0L,
                        durationText = ""
                    )
                }
            }

            // Poll
            val pollRenderer = attachment?.get("pollRenderer")?.jsonObject
            val pollOptions = pollRenderer?.get("choices")?.jsonArray.orEmpty().mapNotNull { chEl ->
                val ch = chEl.jsonObject
                val optText = readText(ch["text"]?.jsonObject).orEmpty()
                if (optText.isBlank()) return@mapNotNull null
                val pct = ch["votePercentageIfSelected"]?.jsonPrimitive?.floatOrNull
                    ?: ch["votePercentage"]?.jsonPrimitive?.floatOrNull
                val voteText = readText(ch["numVotes"]?.jsonObject).orEmpty()
                CommunityPollOption(text = optText, votePercentage = pct, voteText = voteText)
            }
            val totalVotesText = readText(pollRenderer?.get("totalVotes")?.jsonObject).orEmpty()

            // Likes & Comments
            val likeText = readText(post["voteCount"]?.jsonObject).orEmpty()
            val likeCount = parseCompactCount(likeText)
            val actionButtons = post["actionButtons"]?.jsonObject?.get("commentActionButtonsRenderer")?.jsonObject
            val replyBtn = actionButtons?.get("replyButton")?.jsonObject?.get("buttonRenderer")?.jsonObject
            val commentCountText = readText(replyBtn?.get("text")?.jsonObject).orEmpty()
            val commentsCont = replyBtn?.get("navigationEndpoint")?.jsonObject
                ?.get("browseEndpoint")?.jsonObject?.get("browseId")?.jsonPrimitive?.contentOrNull
                ?: post["actionButtons"]?.toString()?.let { null }

            out.putIfAbsent(
                postId,
                CommunityPostModel(
                    id = postId,
                    authorName = author,
                    authorAvatarUrl = avatar,
                    channelUrl = if (cid.startsWith("UC")) "https://www.youtube.com/channel/$cid" else "",
                    publishedText = published,
                    text = text,
                    extractedVideoId = linkedVideo?.id,
                    extractedVideoUrl = linkedVideo?.url,
                    linkedVideo = linkedVideo,
                    imageUrls = images,
                    pollOptions = pollOptions,
                    pollTotalVotesText = totalVotesText,
                    likeCountText = likeText,
                    likeCount = likeCount,
                    commentCountText = commentCountText,
                    commentsContinuation = commentsCont,
                    isViewerCommunityPost = isViewerCommunity
                )
            )
        }

        fun walk(el: JsonElement) {
            when (el) {
                is JsonObject -> {
                    el["backstagePostRenderer"]?.jsonObject?.let(::parsePostObject)
                    el["sharedPostRenderer"]?.jsonObject?.get("originalPost")?.jsonObject
                        ?.get("backstagePostRenderer")?.jsonObject?.let(::parsePostObject)
                    el.values.forEach(::walk)
                }
                is JsonArray -> el.forEach(::walk)
                else -> Unit
            }
        }
        walk(root)
        return out.values.toList()
    }

    private fun detectPlatform(url: String, title: String): ChannelLinkPlatform {
        val lowerUrl = url.lowercase(Locale.US)
        val lowerTitle = title.lowercase(Locale.US)
        return when {
            lowerUrl.contains("instagram.com") || lowerTitle.contains("instagram") -> ChannelLinkPlatform.INSTAGRAM
            lowerUrl.contains("facebook.com") || lowerUrl.contains("fb.com") || lowerTitle.contains("facebook") -> ChannelLinkPlatform.FACEBOOK
            lowerUrl.contains("tiktok.com") || lowerTitle.contains("tiktok") -> ChannelLinkPlatform.TIKTOK
            lowerUrl.contains("spotify.com") || lowerTitle.contains("spotify") -> ChannelLinkPlatform.SPOTIFY
            lowerUrl.contains("music.apple.com") || lowerTitle.contains("apple music") -> ChannelLinkPlatform.APPLE_MUSIC
            lowerUrl.contains("itunes.apple.com") || lowerTitle.contains("itunes") -> ChannelLinkPlatform.ITUNES
            lowerUrl.contains("soundcloud.com") || lowerTitle.contains("soundcloud") -> ChannelLinkPlatform.SOUNDCLOUD
            lowerUrl.contains("twitter.com") || lowerUrl.contains("x.com") || lowerTitle == "x" || lowerTitle.contains("twitter") -> ChannelLinkPlatform.TWITTER_X
            lowerUrl.contains("threads.net") || lowerTitle.contains("threads") -> ChannelLinkPlatform.THREADS
            lowerUrl.contains("t.me") || lowerUrl.contains("telegram") || lowerTitle.contains("telegram") -> ChannelLinkPlatform.TELEGRAM
            lowerUrl.contains("discord.gg") || lowerUrl.contains("discord.com") || lowerTitle.contains("discord") -> ChannelLinkPlatform.DISCORD
            lowerUrl.contains("twitch.tv") || lowerTitle.contains("twitch") -> ChannelLinkPlatform.TWITCH
            lowerUrl.contains("wa.me") || lowerUrl.contains("whatsapp.com") || lowerTitle.contains("whatsapp") -> ChannelLinkPlatform.WHATSAPP
            lowerUrl.startsWith("mailto:") -> ChannelLinkPlatform.EMAIL
            lowerUrl.contains("youtube.com") || lowerUrl.contains("youtu.be") -> ChannelLinkPlatform.YOUTUBE
            else -> ChannelLinkPlatform.WEBSITE
        }
    }

    private fun mergeLinks(existing: List<ChannelExternalLink>, description: String): List<ChannelExternalLink> {
        val byNormalizedUrl = linkedMapOf<String, ChannelExternalLink>()
        existing.forEach { link ->
            byNormalizedUrl.putIfAbsent(link.url.lowercase(Locale.US).trimEnd('/'), link)
        }
        val urlRegex = Regex("""https?://[^\s<>()"']+""", RegexOption.IGNORE_CASE)
        urlRegex.findAll(description).forEach { match ->
            val clean = match.value.trimEnd('.', ',', ')', ']', ';', '!', '?')
            val key = clean.lowercase(Locale.US).trimEnd('/')
            if (!byNormalizedUrl.containsKey(key)) {
                val host = runCatching { URI(clean).host?.removePrefix("www.") }.getOrNull().orEmpty()
                val platform = detectPlatform(clean, host)
                val title = if (platform != ChannelLinkPlatform.WEBSITE) platform.displayName else host.ifBlank { clean }
                byNormalizedUrl[key] = ChannelExternalLink(title = title, url = clean, platform = platform)
            }
        }
        return byNormalizedUrl.values.toList()
    }

    private fun detectMessageLink(links: List<ChannelExternalLink>): String? {
        return links.firstOrNull {
            it.platform == ChannelLinkPlatform.EMAIL ||
                it.platform == ChannelLinkPlatform.TELEGRAM ||
                it.platform == ChannelLinkPlatform.WHATSAPP
        }?.url
    }

    private fun translateCountryIfPossible(rawCountry: String, languageCode: String = "az"): String {
        val trimmed = rawCountry.trim()
        if (trimmed.isBlank()) return ""
        val byCode = SupportedCountries.list.firstOrNull { it.code.equals(trimmed, ignoreCase = true) }
        if (byCode != null) return "${byCode.flagEmoji} ${SupportedCountries.localizedName(byCode, languageCode)}"
        val englishMap = mapOf(
            "azerbaijan" to "AZ",
            "turkey" to "TR",
            "türkiye" to "TR",
            "united states" to "US",
            "russia" to "RU",
            "united kingdom" to "GB",
            "germany" to "DE",
            "france" to "FR",
            "georgia" to "GE",
            "ukraine" to "UA",
            "kazakhstan" to "KZ",
            "uzbekistan" to "UZ"
        )
        val matchedCode = englishMap[trimmed.lowercase(Locale.US)]
        if (matchedCode != null) {
            val opt = SupportedCountries.byCode(matchedCode)
            return "${opt.flagEmoji} ${SupportedCountries.localizedName(opt, languageCode)}"
        }
        return trimmed
    }

    private fun parseCompactCount(raw: String?, languageCode: String = ""): Long =
        AzFormatters.parseCompactCount(raw, languageCode)

    internal fun extractGridContinuationToken(root: JsonObject): String? {
        // 1. Continuation response (browse with continuation token)
        val actions = root["onResponseReceivedActions"]?.jsonArray
        if (actions != null) {
            for (actionEl in actions.reversed()) {
                val actionObj = actionEl.jsonObject
                val items = actionObj["appendContinuationItemsAction"]?.jsonObject?.get("continuationItems")?.jsonArray
                    ?: actionObj["reloadContinuationItemsCommand"]?.jsonObject?.get("continuationItems")?.jsonArray
                if (items != null) {
                    for (itemEl in items.reversed()) {
                        extractTokenFromContinuationRenderer(itemEl.jsonObject["continuationItemRenderer"]?.jsonObject)
                            ?.let { return it }
                    }
                }
            }
        }

        // 2. Selected tab's richGridRenderer / sectionListRenderer
        val tabs = root["contents"]?.jsonObject
            ?.get("twoColumnBrowseResultsRenderer")?.jsonObject
            ?.get("tabs")?.jsonArray
        val selectedTab = tabs?.firstOrNull {
            it.jsonObject["tabRenderer"]?.jsonObject?.get("selected")?.jsonPrimitive?.booleanOrNull == true
        }?.jsonObject?.get("tabRenderer")?.jsonObject
            ?: tabs?.firstOrNull { it.jsonObject["tabRenderer"]?.jsonObject?.get("content") != null }
                ?.jsonObject?.get("tabRenderer")?.jsonObject

        val tabContent = selectedTab?.get("content")?.jsonObject
        if (tabContent != null) {
            // richGridRenderer trailing continuation
            val richContents = tabContent["richGridRenderer"]?.jsonObject?.get("contents")?.jsonArray
            if (richContents != null) {
                for (itemEl in richContents.reversed()) {
                    extractTokenFromContinuationRenderer(itemEl.jsonObject["continuationItemRenderer"]?.jsonObject)
                        ?.let { return it }
                }
            }
            // sectionListRenderer -> itemSectionRenderer / gridRenderer / continuationItemRenderer
            val sections = tabContent["sectionListRenderer"]?.jsonObject?.get("contents")?.jsonArray
            if (sections != null) {
                for (secEl in sections.reversed()) {
                    val secObj = secEl.jsonObject
                    extractTokenFromContinuationRenderer(secObj["continuationItemRenderer"]?.jsonObject)
                        ?.let { return it }
                    val subContents = secObj["itemSectionRenderer"]?.jsonObject?.get("contents")?.jsonArray
                    if (subContents != null) {
                        for (subEl in subContents.reversed()) {
                            val subObj = subEl.jsonObject
                            extractTokenFromContinuationRenderer(subObj["continuationItemRenderer"]?.jsonObject)
                                ?.let { return it }
                            val gridItems = subObj["gridRenderer"]?.jsonObject?.get("items")?.jsonArray
                            if (gridItems != null) {
                                for (gEl in gridItems.reversed()) {
                                    extractTokenFromContinuationRenderer(gEl.jsonObject["continuationItemRenderer"]?.jsonObject)
                                        ?.let { return it }
                                }
                            }
                        }
                    }
                }
            }
        }

        // 3. Fallback DFS
        return extractFirstContinuationToken(root)
    }

    private fun extractTokenFromContinuationRenderer(cir: JsonObject?): String? {
        if (cir == null) return null
        cir["continuationEndpoint"]?.jsonObject
            ?.get("continuationCommand")?.jsonObject
            ?.get("token")?.jsonPrimitive?.contentOrNull
            ?.takeIf { it.isNotBlank() }
            ?.let { return it }
        return findFirstObjectNamed(cir, "continuationCommand")
            ?.get("token")?.jsonPrimitive?.contentOrNull
            ?.takeIf { it.isNotBlank() }
    }

    private fun extractFirstContinuationToken(el: JsonElement): String? {
        return when (el) {
            is JsonObject -> {
                extractTokenFromContinuationRenderer(el["continuationItemRenderer"]?.jsonObject)
                    ?.let { return it }
                el["nextContinuationData"]?.jsonObject
                    ?.get("continuation")?.jsonPrimitive?.contentOrNull
                    ?.takeIf { it.isNotBlank() }
                    ?.let { return it }
                el.values.forEach { child ->
                    extractFirstContinuationToken(child)?.let { return it }
                }
                null
            }
            is JsonArray -> {
                el.forEach { child ->
                    extractFirstContinuationToken(child)?.let { return it }
                }
                null
            }
            else -> null
        }
    }

    private fun findAboutContinuationToken(root: JsonObject): String? {
        val str = findFirstObjectNamed(root, "showEngagementPanelEndpoint") ?: return null
        val panelId = str["panelIdentifier"]?.jsonPrimitive?.contentOrNull.orEmpty()
        if (!panelId.contains("about", ignoreCase = true)) return null
        return findFirstObjectNamed(str, "continuationCommand")
            ?.get("token")?.jsonPrimitive?.contentOrNull
    }

    private fun findFirstBrowseIdStartingWithUC(el: JsonElement): String? {
        return when (el) {
            is JsonObject -> {
                val bid = el["browseId"]?.jsonPrimitive?.contentOrNull
                if (!bid.isNullOrBlank() && bid.startsWith("UC")) return bid
                el.values.forEach { child ->
                    findFirstBrowseIdStartingWithUC(child)?.let { return it }
                }
                null
            }
            is JsonArray -> {
                el.forEach { child ->
                    findFirstBrowseIdStartingWithUC(child)?.let { return it }
                }
                null
            }
            else -> null
        }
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

    private fun extractBestThumb(thumbs: JsonArray?): String = extractBestThumbAndAspect(thumbs).first

    private fun extractBestThumbAndAspect(thumbs: JsonArray?): Pair<String, Float?> {
        if (thumbs == null || thumbs.isEmpty()) return "" to null
        var bestUrl = ""
        var bestW = -1
        var bestAspect: Float? = null
        thumbs.forEach { el ->
            val obj = el.jsonObject
            val url = obj["url"]?.jsonPrimitive?.contentOrNull.orEmpty()
            val w = obj["width"]?.jsonPrimitive?.intOrNull ?: 0
            val h = obj["height"]?.jsonPrimitive?.intOrNull ?: 0
            if (url.isNotBlank() && w >= bestW) {
                bestW = w
                bestUrl = if (url.startsWith("//")) "https:$url" else url
                if (w > 0 && h > 0) {
                    bestAspect = w.toFloat() / h.toFloat()
                }
            }
        }
        return bestUrl to bestAspect
    }

    private fun findBadgeDurationText(thumbViewModel: JsonObject?): String? {
        if (thumbViewModel == null) return null
        val overlays = thumbViewModel["overlays"]?.jsonArray ?: return null
        overlays.forEach { ov ->
            val badgeText = ov.jsonObject["thumbnailBottomOverlayViewModel"]?.jsonObject
                ?.get("badges")?.jsonArray?.firstOrNull()?.jsonObject
                ?.get("thumbnailBadgeViewModel")?.jsonObject
                ?.get("text")?.jsonPrimitive?.contentOrNull?.trim()
                ?: ov.jsonObject["thumbnailBadgeViewModel"]?.jsonObject
                    ?.get("text")?.jsonPrimitive?.contentOrNull?.trim()
            if (!badgeText.isNullOrBlank() && Regex("""^\d+:\d{2}(?::\d{2})?$""").matches(badgeText)) {
                return badgeText
            }
        }
        return null
    }

    private fun readText(obj: JsonObject?): String? {
        if (obj == null) return null
        obj["simpleText"]?.jsonPrimitive?.contentOrNull?.let { return it }
        obj["content"]?.jsonPrimitive?.contentOrNull?.let { return it }
        val runs = obj["runs"]?.jsonArray ?: return null
        val joined = runs.joinToString("") { it.jsonObject["text"]?.jsonPrimitive?.contentOrNull.orEmpty() }.trim()
        return joined.takeIf { it.isNotBlank() }
    }

    private fun readRunsWithLinks(obj: JsonObject?): String {
        if (obj == null) return ""
        obj["simpleText"]?.jsonPrimitive?.contentOrNull?.let { return it }
        val runs = obj["runs"]?.jsonArray ?: return ""
        return buildString {
            runs.forEach { el ->
                val runObj = el.jsonObject
                val txt = runObj["text"]?.jsonPrimitive?.contentOrNull.orEmpty()
                val watchVid = runObj["navigationEndpoint"]?.jsonObject
                    ?.get("watchEndpoint")?.jsonObject
                    ?.get("videoId")?.jsonPrimitive?.contentOrNull
                val urlEp = runObj["navigationEndpoint"]?.jsonObject
                    ?.get("urlEndpoint")?.jsonObject
                    ?.get("url")?.jsonPrimitive?.contentOrNull
                when {
                    !watchVid.isNullOrBlank() && !txt.contains("youtu", ignoreCase = true) ->
                        append("https://www.youtube.com/watch?v=$watchVid")
                    !urlEp.isNullOrBlank() && txt.endsWith("...") ->
                        append(DescriptionParser.unwrapYouTubeRedirect(urlEp))
                    else -> append(txt)
                }
            }
        }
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
