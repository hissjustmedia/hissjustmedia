package com.example.account

import com.example.data.api.YouTubeDataApiParser
import com.example.data.model.AzFormatters
import com.example.data.model.CommentModel
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import java.util.Locale

object YouTubeAccountParsers {

    internal val json = Json { ignoreUnknownKeys = true }

    fun mapHttpErrorOrBodyError(httpCode: Int, rawBody: String): Throwable? {
        if (httpCode == 401 || httpCode == 403) {
            return AccountAuthRequiredException(
                "YouTube sessiyası bitib və ya təsdiqlənməyib. Zəhmət olmasa «Siz» bölməsindən yenidən Google hesabı ilə daxil olun."
            )
        }
        val root = runCatching { json.parseToJsonElement(rawBody) as? JsonObject }.getOrNull()
        val errorObj = root?.get("error")?.jsonObject
        if (errorObj != null) {
            val errCode = errorObj["code"]?.jsonPrimitive?.intOrNull ?: httpCode
            val errMsg = errorObj["message"]?.jsonPrimitive?.contentOrNull.orEmpty()
            val status = errorObj["status"]?.jsonPrimitive?.contentOrNull.orEmpty()
            if (errCode == 401 || errCode == 403 || status.equals("UNAUTHENTICATED", ignoreCase = true)) {
                return AccountAuthRequiredException(
                    "Hesab autentifikasiyası tələb olunur. Zəhmət olmasa yenidən daxil olun."
                )
            }
            return IllegalStateException(
                errMsg.ifBlank { "YouTube server xətası (kod: $errCode)." }
            )
        }
        if (httpCode !in 200..299) {
            return IllegalStateException("YouTube sorğusu uğursuz oldu (HTTP $httpCode).")
        }
        return null
    }

    fun extractYtInitialDataJson(html: String): JsonObject? {
        if (html.isBlank()) return null

        val patterns = listOf(
            "var ytInitialData = ",
            "window[\"ytInitialData\"] = ",
            "window['ytInitialData'] = ",
            "ytInitialData = "
        )

        for (marker in patterns) {
            var idx = html.indexOf(marker)
            while (idx >= 0) {
                val afterMarker = idx + marker.length
                val firstCharIdx = skipWhitespace(html, afterMarker)
                if (firstCharIdx < html.length) {
                    val ch = html[firstCharIdx]
                    if (ch == '{') {
                        val end = findMatchingBrace(html, firstCharIdx)
                        if (end > firstCharIdx) {
                            val candidate = html.substring(firstCharIdx, end + 1)
                            val parsed = runCatching { json.parseToJsonElement(candidate) as? JsonObject }.getOrNull()
                            if (parsed != null) return parsed
                        }
                    } else if (ch == '\'' || ch == '"') {
                        // Mobile web sometimes embeds ytInitialData = '\x7b...\x7d';
                        val endQuote = findClosingJsString(html, firstCharIdx, ch)
                        if (endQuote > firstCharIdx) {
                            val decoded = decodeJsEscapedJson(html.substring(firstCharIdx + 1, endQuote))
                            val parsed = runCatching { json.parseToJsonElement(decoded) as? JsonObject }.getOrNull()
                            if (parsed != null) return parsed
                        }
                    }
                }
                idx = html.indexOf(marker, afterMarker)
            }
        }
        return null
    }

    fun parseSubscriptionsFromHtml(html: String): Pair<List<RemoteSubscriptionChannel>, String?> {
        val root = extractYtInitialDataJson(html) ?: return emptyList<RemoteSubscriptionChannel>() to null
        return parseSubscriptionsFromJsonObject(root)
    }

    fun parseSubscriptionsFromBrowseResponse(rawJson: String): Pair<List<RemoteSubscriptionChannel>, String?> {
        val root = runCatching { json.parseToJsonElement(rawJson) as? JsonObject }.getOrNull()
            ?: return emptyList<RemoteSubscriptionChannel>() to null
        return parseSubscriptionsFromJsonObject(root)
    }

    private fun parseSubscriptionsFromJsonObject(root: JsonObject): Pair<List<RemoteSubscriptionChannel>, String?> {
        val collected = LinkedHashMap<String, RemoteSubscriptionChannel>()
        var continuationToken: String? = null

        fun extractHandle(rawCandidate: String?, fallbackUrl: String): String {
            val direct = rawCandidate?.trim().orEmpty()
            if (direct.startsWith("@") && direct.length > 1 && !direct.contains(' ')) {
                return direct.substringBefore('/').substringBefore('?')
            }
            val pathSource = if (direct.contains("/@")) direct else fallbackUrl
            val idx = pathSource.indexOf("/@")
            if (idx >= 0) {
                val slug = pathSource.substring(idx + 1)
                    .substringBefore('/')
                    .substringBefore('?')
                    .substringBefore('#')
                    .trim()
                if (slug.startsWith("@") && slug.length > 1 && !slug.contains(' ')) {
                    return slug
                }
            }
            return ""
        }

        fun addChannel(channelId: String, name: String, url: String, avatar: String, handle: String = "") {
            val cleanId = normalizeChannelId(channelId, url)
            val cleanName = name.trim()
            if (cleanName.isBlank()) return
            val canonicalUrl = when {
                cleanId.startsWith("UC") -> "https://www.youtube.com/channel/$cleanId"
                url.startsWith("http") -> url
                url.startsWith("/") -> "https://www.youtube.com$url"
                else -> return
            }
            val cleanHandle = extractHandle(handle, url)
            val key = cleanId.ifBlank { canonicalUrl.lowercase(Locale.ROOT) }
            val existing = collected[key]
            val finalAvatar = normalizeImageUrl(avatar).ifBlank { existing?.avatarUrl.orEmpty() }
            val finalHandle = cleanHandle.ifBlank { existing?.handle.orEmpty() }
            if (existing == null ||
                (existing.avatarUrl.isBlank() && finalAvatar.isNotBlank()) ||
                (existing.handle.isBlank() && finalHandle.isNotBlank())
            ) {
                collected[key] = RemoteSubscriptionChannel(
                    channelId = cleanId,
                    channelName = cleanName,
                    channelUrl = canonicalUrl,
                    avatarUrl = finalAvatar,
                    handle = finalHandle
                )
            }
        }

        fun walk(node: JsonElement?) {
            when (node) {
                is JsonObject -> {
                    // 1. Classic desktop/mobile channel renderers (FEchannels & browse)
                    for (key in listOf(
                        "channelRenderer",
                        "gridChannelRenderer",
                        "compactChannelRenderer",
                        "channelListItemRenderer"
                    )) {
                        node[key]?.jsonObject?.let { ch ->
                            val cid = ch["channelId"]?.jsonPrimitive?.contentOrNull
                                ?: extractBrowseId(ch["navigationEndpoint"])
                                ?: ""
                            val title = readText(ch["title"])
                                ?: readText(ch["channelTitle"])
                                ?: readText(ch["displayName"])
                                ?: ""
                            val url = extractUrlFromNavigationEndpoint(ch["navigationEndpoint"])
                                ?: if (cid.startsWith("UC")) "https://www.youtube.com/channel/$cid" else ""
                            val avatar = extractBestThumbnail(ch["thumbnail"])
                                ?: extractBestThumbnail(ch["avatar"])
                                ?: ""
                            val canonicalBase = ch["navigationEndpoint"]?.jsonObject
                                ?.get("browseEndpoint")?.jsonObject
                                ?.get("canonicalBaseUrl")?.jsonPrimitive?.contentOrNull
                            val subText = readText(ch["subscriberCountText"])
                            val handleField = readText(ch["handle"])
                            val rawHandle = listOfNotNull(handleField, canonicalBase, subText, url)
                                .firstOrNull { it.trim().startsWith("@") || it.contains("/@") }
                                .orEmpty()
                            if (title.isNotBlank() && (cid.isNotBlank() || url.isNotBlank())) {
                                addChannel(cid, title, url, avatar, rawHandle)
                            }
                        }
                    }

                    // 2. Mobile & Desktop top bar avatar strip inside feed/subscriptions
                    node["channelListSubMenuAvatarRenderer"]?.jsonObject?.let { item ->
                        val cid = extractBrowseId(item["navigationEndpoint"])
                            ?: item["channelId"]?.jsonPrimitive?.contentOrNull
                            ?: ""
                        val name = readText(item["title"])
                            ?: item["accessibility"]?.jsonObject
                                ?.get("accessibilityData")?.jsonObject
                                ?.get("label")?.jsonPrimitive?.contentOrNull
                            ?: ""
                        val url = extractUrlFromNavigationEndpoint(item["navigationEndpoint"]) ?: ""
                        val avatar = extractBestThumbnail(item["thumbnail"]) ?: ""
                        val canonicalBase = item["navigationEndpoint"]?.jsonObject
                            ?.get("browseEndpoint")?.jsonObject
                            ?.get("canonicalBaseUrl")?.jsonPrimitive?.contentOrNull
                        if (name.isNotBlank() && (cid.isNotBlank() || url.isNotBlank())) {
                            addChannel(cid, name, url, avatar, canonicalBase ?: url)
                        }
                    }

                    // 3. MWEB subscriptions horizontal channel bar (compactChannelWithPreview / channelListAvatar)
                    node["pivotVideoRenderer"]?.jsonObject?.let { } // ignore
                    node["subscriptionNotificationToggleButtonRenderer"]?.jsonObject?.let { } // ignore

                    // 4. Mobile feed video owner extraction as supplementary fallback when shelf items appear
                    for (videoKey in listOf("videoWithContextRenderer", "compactVideoRenderer", "videoRenderer")) {
                        node[videoKey]?.jsonObject?.let { vid ->
                            val ownerNav = vid["shortBylineText"]?.jsonObject
                                ?.get("runs")?.jsonArray?.firstOrNull()?.jsonObject
                                ?.get("navigationEndpoint")
                                ?: vid["longBylineText"]?.jsonObject
                                    ?.get("runs")?.jsonArray?.firstOrNull()?.jsonObject
                                    ?.get("navigationEndpoint")
                                ?: vid["channelThumbnailSupportedRenderers"]?.jsonObject
                                    ?.get("channelThumbnailWithLinkRenderer")?.jsonObject
                                    ?.get("navigationEndpoint")
                            val ownerName = readText(vid["shortBylineText"])
                                ?: readText(vid["longBylineText"])
                                ?: ""
                            val ownerCid = extractBrowseId(ownerNav) ?: ""
                            val ownerUrl = extractUrlFromNavigationEndpoint(ownerNav) ?: ""
                            val ownerAvatar = extractBestThumbnail(
                                vid["channelThumbnailSupportedRenderers"]?.jsonObject
                                    ?.get("channelThumbnailWithLinkRenderer")?.jsonObject
                                    ?.get("thumbnail")
                            ) ?: extractBestThumbnail(vid["channelThumbnail"]) ?: ""
                            if (ownerCid.startsWith("UC") && ownerName.isNotBlank()) {
                                addChannel(ownerCid, ownerName, ownerUrl, ownerAvatar, ownerUrl)
                            }
                        }
                    }

                    // 5. Continuation tokens inside list items
                    node["continuationItemRenderer"]?.jsonObject?.let { cont ->
                        val tok = extractContinuationToken(cont)
                        if (!tok.isNullOrBlank() && continuationToken == null) {
                            continuationToken = tok
                        }
                    }
                    node["nextContinuationData"]?.jsonObject?.let { nextData ->
                        val tok = nextData["continuation"]?.jsonPrimitive?.contentOrNull
                        if (!tok.isNullOrBlank() && continuationToken == null) {
                            continuationToken = tok
                        }
                    }

                    node.values.forEach { walk(it) }
                }
                is JsonArray -> node.forEach { walk(it) }
                else -> Unit
            }
        }

        walk(root)
        return collected.values.toList() to continuationToken
    }

    fun parseAddToPlaylistResponse(rawJson: String): List<RemotePlaylistEntry> {
        val root = runCatching { json.parseToJsonElement(rawJson) as? JsonObject }.getOrNull()
            ?: return emptyList()
        val entries = LinkedHashMap<String, RemotePlaylistEntry>()

        fun walk(node: JsonElement?) {
            when (node) {
                is JsonObject -> {
                    node["playlistAddToOptionRenderer"]?.jsonObject?.let { opt ->
                        val pid = opt["playlistId"]?.jsonPrimitive?.contentOrNull.orEmpty()
                        val rawTitle = readText(opt["title"]).orEmpty()
                        val containsStatus = opt["containsSelectedVideos"]?.jsonPrimitive?.contentOrNull.orEmpty()
                        val selectedBool = opt["isSelected"]?.jsonPrimitive?.booleanOrNull == true
                        val contains = selectedBool ||
                            containsStatus.equals("ALL", ignoreCase = true) ||
                            containsStatus.equals("INDIVIDUAL", ignoreCase = true) ||
                            containsStatus.equals("PARTIAL", ignoreCase = true)
                        if (pid.isNotBlank()) {
                            val isWl = pid == "WL"
                            val localizedTitle = if (isWl && (rawTitle.equals("Watch later", ignoreCase = true) || rawTitle.isBlank())) {
                                "Sonra bax"
                            } else {
                                rawTitle.ifBlank { "Pleylist" }
                            }
                            entries[pid] = RemotePlaylistEntry(
                                playlistId = pid,
                                title = localizedTitle,
                                containsVideo = contains,
                                isWatchLater = isWl
                            )
                        }
                    }
                    node.values.forEach { walk(it) }
                }
                is JsonArray -> node.forEach { walk(it) }
                else -> Unit
            }
        }

        walk(root)
        return entries.values.sortedByDescending { it.isWatchLater }
    }

    fun parsePlaylistCreatedId(rawJson: String): String? {
        val root = runCatching { json.parseToJsonElement(rawJson) as? JsonObject }.getOrNull() ?: return null
        return root["playlistId"]?.jsonPrimitive?.contentOrNull?.takeIf { it.isNotBlank() }
    }

    fun parseSetVideoIdFromEditResponse(rawJson: String): String? {
        val root = runCatching { json.parseToJsonElement(rawJson) as? JsonObject }.getOrNull() ?: return null
        val results = root["playlistEditResults"]?.jsonArray ?: return null
        for (item in results) {
            val added = item.jsonObject["playlistEditVideoAddedResultData"]?.jsonObject
            val setId = added?.get("setVideoId")?.jsonPrimitive?.contentOrNull
            if (!setId.isNullOrBlank()) return setId
        }
        return null
    }

    fun findSetVideoIdInPlaylistBrowse(rawJson: String, targetVideoId: String): Pair<String?, String?> {
        val root = runCatching { json.parseToJsonElement(rawJson) as? JsonObject }.getOrNull()
            ?: return null to null
        var foundSetId: String? = null
        var nextCont: String? = null

        fun walk(node: JsonElement?) {
            if (foundSetId != null) return
            when (node) {
                is JsonObject -> {
                    for (key in listOf("playlistVideoRenderer", "playlistPanelVideoRenderer")) {
                        node[key]?.jsonObject?.let { item ->
                            val vid = item["videoId"]?.jsonPrimitive?.contentOrNull
                            val sid = item["setVideoId"]?.jsonPrimitive?.contentOrNull
                            if (vid == targetVideoId && !sid.isNullOrBlank()) {
                                foundSetId = sid
                                return
                            }
                        }
                    }
                    node["continuationItemRenderer"]?.jsonObject?.let { cont ->
                        val tok = extractContinuationToken(cont)
                        if (!tok.isNullOrBlank() && nextCont == null) {
                            nextCont = tok
                        }
                    }
                    node.values.forEach { walk(it) }
                }
                is JsonArray -> node.forEach { walk(it) }
                else -> Unit
            }
        }

        walk(root)
        return foundSetId to nextCont
    }

    fun parsePlaylistVideosBrowseResponse(rawJson: String): Pair<List<RemotePlaylistVideoItem>, String?> {
        val root = runCatching { json.parseToJsonElement(rawJson) as? JsonObject }.getOrNull()
            ?: return emptyList<RemotePlaylistVideoItem>() to null
        val collected = LinkedHashMap<String, RemotePlaylistVideoItem>()
        var nextCont: String? = null

        fun addItem(
            videoId: String?,
            title: String?,
            channelName: String?,
            thumb: String?,
            duration: String?,
            setVideoId: String?
        ) {
            val cleanId = videoId?.trim().orEmpty()
            if (cleanId.isBlank()) return
            val cleanTitle = title?.trim().orEmpty().ifBlank { "Video ($cleanId)" }
            val existing = collected[cleanId]
            val finalThumb = thumb?.takeIf { it.isNotBlank() }?.let { normalizeImageUrl(it) }
                ?: existing?.thumbnailUrl?.takeIf { it.isNotBlank() }
                ?: "https://i.ytimg.com/vi/$cleanId/hqdefault.jpg"
            val finalChannel = channelName?.trim().orEmpty().ifBlank { existing?.channelName.orEmpty() }
            val finalDuration = duration?.trim().orEmpty().ifBlank { existing?.durationText.orEmpty() }
            val finalSetId = setVideoId?.takeIf { it.isNotBlank() } ?: existing?.setVideoId
            collected[cleanId] = RemotePlaylistVideoItem(
                videoId = cleanId,
                url = "https://www.youtube.com/watch?v=$cleanId",
                title = cleanTitle,
                channelName = finalChannel,
                thumbnailUrl = finalThumb,
                durationText = finalDuration,
                setVideoId = finalSetId
            )
        }

        fun walk(node: JsonElement?) {
            when (node) {
                is JsonObject -> {
                    for (key in listOf(
                        "playlistVideoRenderer",
                        "playlistPanelVideoRenderer",
                        "videoRenderer",
                        "compactVideoRenderer",
                        "videoWithContextRenderer"
                    )) {
                        node[key]?.jsonObject?.let { item ->
                            val vid = item["videoId"]?.jsonPrimitive?.contentOrNull
                            val title = readText(item["title"]) ?: readText(item["headline"])
                            val channel = readText(item["shortBylineText"])
                                ?: readText(item["longBylineText"])
                                ?: readText(item["ownerText"])
                            val thumb = extractBestThumbnail(item["thumbnail"])
                            val duration = readText(item["lengthText"]) ?: extractDurationFromOverlays(item["thumbnailOverlays"])
                            val setId = item["setVideoId"]?.jsonPrimitive?.contentOrNull
                            addItem(vid, title, channel, thumb, duration, setId)
                        }
                    }

                    node["lockupViewModel"]?.jsonObject?.let { lockup ->
                        val contentType = lockup["contentType"]?.jsonPrimitive?.contentOrNull.orEmpty()
                        val contentId = lockup["contentId"]?.jsonPrimitive?.contentOrNull.orEmpty()
                        if (contentId.isNotBlank() &&
                            (contentType.isBlank() || contentType.contains("VIDEO", ignoreCase = true)) &&
                            !contentId.startsWith("PL") &&
                            !contentId.startsWith("VL")
                        ) {
                            val meta = lockup["metadata"]?.jsonObject?.get("lockupMetadataViewModel")?.jsonObject
                            val title = readText(meta?.get("title"))
                            val firstRow = meta?.get("metadata")?.jsonObject
                                ?.get("contentMetadataViewModel")?.jsonObject
                                ?.get("metadataRows")?.jsonArray?.firstOrNull()?.jsonObject
                                ?.get("metadataParts")?.jsonArray?.firstOrNull()?.jsonObject
                                ?.get("text")
                            val channel = readText(firstRow)
                            val thumb = extractLockupThumbnail(lockup)
                            val duration = extractLockupBadgeText(lockup)
                            addItem(contentId, title, channel, thumb, duration, null)
                        }
                    }

                    node["continuationItemRenderer"]?.jsonObject?.let { cont ->
                        val tok = extractContinuationToken(cont)
                        if (!tok.isNullOrBlank() && nextCont == null) {
                            nextCont = tok
                        }
                    }
                    node["nextContinuationData"]?.jsonObject?.let { nextData ->
                        val tok = nextData["continuation"]?.jsonPrimitive?.contentOrNull
                        if (!tok.isNullOrBlank() && nextCont == null) {
                            nextCont = tok
                        }
                    }

                    node.values.forEach { walk(it) }
                }
                is JsonArray -> node.forEach { walk(it) }
                else -> Unit
            }
        }

        walk(root)
        return collected.values.toList() to nextCont
    }

    fun parseLibraryPlaylistsResponse(rawJson: String): List<RemotePlaylistEntry> {
        val root = runCatching { json.parseToJsonElement(rawJson) as? JsonObject }.getOrNull()
            ?: return emptyList()
        val entries = LinkedHashMap<String, RemotePlaylistEntry>()

        fun addPlaylist(rawPid: String?, rawTitle: String?, rawCount: String?) {
            val pid = rawPid?.trim()?.removePrefix("VL").orEmpty()
            if (pid.isBlank() || pid == "LL" || pid == "LM" || pid == "HL") return
            val isWl = pid == "WL"
            val title = rawTitle?.trim().orEmpty()
            val localizedTitle = if (isWl && (title.equals("Watch later", ignoreCase = true) || title.isBlank())) {
                "Sonra bax"
            } else {
                title.ifBlank { "Pleylist" }
            }
            val parsedCount = rawCount
                ?.let { Regex("""(\d+)""").find(it.replace(",", "").replace(".", ""))?.groupValues?.getOrNull(1)?.toIntOrNull() }
                ?: 0
            val existing = entries[pid]
            entries[pid] = RemotePlaylistEntry(
                playlistId = pid,
                title = localizedTitle,
                containsVideo = existing?.containsVideo ?: false,
                isWatchLater = isWl,
                videoCount = maxOf(parsedCount, existing?.videoCount ?: 0),
                setVideoId = existing?.setVideoId
            )
        }

        fun walk(node: JsonElement?) {
            when (node) {
                is JsonObject -> {
                    for (key in listOf("gridPlaylistRenderer", "playlistRenderer", "compactPlaylistRenderer")) {
                        node[key]?.jsonObject?.let { pl ->
                            val pid = pl["playlistId"]?.jsonPrimitive?.contentOrNull
                                ?: extractBrowseId(pl["navigationEndpoint"])
                            val title = readText(pl["title"])
                            val countText = readText(pl["videoCountText"])
                                ?: readText(pl["videoCountShortText"])
                                ?: readText(pl["videoCount"])
                            addPlaylist(pid, title, countText)
                        }
                    }

                    node["lockupViewModel"]?.jsonObject?.let { lockup ->
                        val contentType = lockup["contentType"]?.jsonPrimitive?.contentOrNull.orEmpty()
                        val contentId = lockup["contentId"]?.jsonPrimitive?.contentOrNull.orEmpty()
                        if (contentType.contains("PLAYLIST", ignoreCase = true) ||
                            contentId.startsWith("PL") ||
                            contentId == "WL"
                        ) {
                            val meta = lockup["metadata"]?.jsonObject?.get("lockupMetadataViewModel")?.jsonObject
                            val title = readText(meta?.get("title"))
                            val badge = extractLockupBadgeText(lockup)
                            addPlaylist(contentId, title, badge)
                        }
                    }

                    node["playlistAddToOptionRenderer"]?.jsonObject?.let { opt ->
                        val pid = opt["playlistId"]?.jsonPrimitive?.contentOrNull
                        val title = readText(opt["title"])
                        addPlaylist(pid, title, null)
                    }

                    node.values.forEach { walk(it) }
                }
                is JsonArray -> node.forEach { walk(it) }
                else -> Unit
            }
        }

        walk(root)
        return entries.values.sortedByDescending { it.isWatchLater }
    }

    fun parseWatchHistoryBrowseResponse(
        rawJson: String,
        baseTimestampMs: Long = System.currentTimeMillis()
    ): Pair<List<RemoteHistoryVideoItem>, String?> {
        val (videos, nextCont) = parsePlaylistVideosBrowseResponse(rawJson)
        val historyItems = videos.mapIndexed { idx, item ->
            RemoteHistoryVideoItem(
                videoId = item.videoId,
                url = item.url,
                title = item.title,
                channelName = item.channelName,
                thumbnailUrl = item.thumbnailUrl,
                durationText = item.durationText,
                watchedAtMs = baseTimestampMs - (idx * 1_000L)
            )
        }
        return historyItems to nextCont
    }

    private fun extractDurationFromOverlays(overlays: JsonElement?): String? {
        val arr = overlays as? JsonArray ?: return null
        for (el in arr) {
            val text = readText(el.jsonObject["thumbnailOverlayTimeStatusRenderer"]?.jsonObject?.get("text"))
            if (!text.isNullOrBlank()) return text
        }
        return null
    }

    private fun extractLockupThumbnail(lockup: JsonObject): String? {
        val contentImage = lockup["contentImage"]?.jsonObject ?: return null
        val directImage = contentImage["thumbnailViewModel"]?.jsonObject?.get("image")
        extractBestThumbnail(directImage)?.let { return it }
        val collectionImage = contentImage["collectionThumbnailViewModel"]?.jsonObject
            ?.get("primaryThumbnail")?.jsonObject
            ?.get("thumbnailViewModel")?.jsonObject
            ?.get("image")
        return extractBestThumbnail(collectionImage)
    }

    private fun extractLockupBadgeText(lockup: JsonObject): String? {
        val overlays = lockup["contentImage"]?.jsonObject
            ?.get("thumbnailViewModel")?.jsonObject
            ?.get("overlays")?.jsonArray ?: return null
        for (ov in overlays) {
            val badges = ov.jsonObject["thumbnailOverlayBadgeViewModel"]?.jsonObject
                ?.get("thumbnailBadges")?.jsonArray ?: continue
            for (b in badges) {
                val txt = b.jsonObject["thumbnailBadgeViewModel"]?.jsonObject
                    ?.get("text")?.jsonPrimitive?.contentOrNull
                if (!txt.isNullOrBlank()) return txt
            }
        }
        return null
    }

    fun parseEngagementStateFromNext(rawJson: String, videoId: String): VideoAccountEngagementState {
        val root = runCatching { json.parseToJsonElement(rawJson) as? JsonObject }.getOrNull()
            ?: return VideoAccountEngagementState(videoId = videoId)

        var isLiked: Boolean? = null
        var isSubscribed: Boolean? = null
        var resolvedChannelId: String? = null
        var createCommentParams: String? = null

        // Check frameworkUpdates mutations first (modern InnerTube)
        val mutations = root["frameworkUpdates"]?.jsonObject
            ?.get("entityBatchUpdate")?.jsonObject
            ?.get("mutations")?.jsonArray.orEmpty()
        for (mutEl in mutations) {
            val payload = mutEl.jsonObject["payload"]?.jsonObject ?: continue
            payload["likeStatusEntityPayload"]?.jsonObject?.let { likePayload ->
                val status = likePayload["likeStatus"]?.jsonPrimitive?.contentOrNull
                if (!status.isNullOrBlank()) {
                    isLiked = status.equals("LIKE", ignoreCase = true)
                }
            }
            payload["subscriptionStateEntityPayload"]?.jsonObject?.let { subPayload ->
                val sub = subPayload["subscribed"]?.jsonPrimitive?.booleanOrNull
                if (sub != null) {
                    isSubscribed = sub
                }
            }
        }

        fun walk(node: JsonElement?) {
            when (node) {
                is JsonObject -> {
                    // Like status via toggleButtonRenderer / likeButtonViewModel
                    node["likeButtonViewModel"]?.jsonObject?.let { likeVm ->
                        val toggled = likeVm["toggleButtonViewModel"]?.jsonObject
                            ?.get("toggleButtonViewModel")?.jsonObject
                            ?.get("isToggled")?.jsonPrimitive?.booleanOrNull
                        if (toggled != null && isLiked == null) isLiked = toggled
                        val statusStr = likeVm["likeStatusEntity"]?.jsonObject
                            ?.get("likeStatus")?.jsonPrimitive?.contentOrNull
                        if (!statusStr.isNullOrBlank() && isLiked == null) {
                            isLiked = statusStr.equals("LIKE", ignoreCase = true)
                        }
                    }

                    // Subscribe button renderer (classic)
                    node["subscribeButtonRenderer"]?.jsonObject?.let { sub ->
                        val cid = sub["channelId"]?.jsonPrimitive?.contentOrNull
                        if (!cid.isNullOrBlank() && resolvedChannelId == null) {
                            resolvedChannelId = cid
                        }
                        val subBool = sub["subscribed"]?.jsonPrimitive?.booleanOrNull
                        if (subBool != null && isSubscribed == null) {
                            isSubscribed = subBool
                        }
                    }

                    // Subscribe button view model (modern)
                    node["subscribeButtonViewModel"]?.jsonObject?.let { subVm ->
                        val cid = subVm["channelId"]?.jsonPrimitive?.contentOrNull
                        if (!cid.isNullOrBlank() && resolvedChannelId == null) {
                            resolvedChannelId = cid
                        }
                        val subBool = subVm["subscribed"]?.jsonPrimitive?.booleanOrNull
                        if (subBool != null && isSubscribed == null) {
                            isSubscribed = subBool
                        }
                    }

                    // Create comment params from commentSimpleboxRenderer
                    node["createCommentEndpoint"]?.jsonObject?.let { cce ->
                        val params = cce["createCommentParams"]?.jsonPrimitive?.contentOrNull
                        if (!params.isNullOrBlank() && createCommentParams == null) {
                            createCommentParams = params
                        }
                    }

                    // Watch owner channelId
                    node["videoOwnerRenderer"]?.jsonObject?.let { owner ->
                        val cid = extractBrowseId(owner["navigationEndpoint"])
                        if (!cid.isNullOrBlank() && cid.startsWith("UC") && resolvedChannelId == null) {
                            resolvedChannelId = cid
                        }
                    }

                    node.values.forEach { walk(it) }
                }
                is JsonArray -> node.forEach { walk(it) }
                else -> Unit
            }
        }

        walk(root)
        return VideoAccountEngagementState(
            videoId = videoId,
            isLiked = isLiked,
            isSubscribed = isSubscribed,
            resolvedChannelId = resolvedChannelId,
            createCommentParams = createCommentParams
        )
    }

    fun parseChannelIdFromResolveUrl(rawJson: String): String? {
        val root = runCatching { json.parseToJsonElement(rawJson) as? JsonObject }.getOrNull() ?: return null
        val browseId = root["endpoint"]?.jsonObject
            ?.get("browseEndpoint")?.jsonObject
            ?.get("browseId")?.jsonPrimitive?.contentOrNull
        if (!browseId.isNullOrBlank() && browseId.startsWith("UC")) return browseId
        return extractBrowseId(root)?.takeIf { it.startsWith("UC") }
    }

    fun extractChannelIdFromHtml(html: String): String? {
        if (html.isBlank()) return null
        val regexes = listOf(
            Regex(""""channelId"\s*:\s*"(UC[a-zA-Z0-9_-]{20,})""""),
            Regex(""""externalId"\s*:\s*"(UC[a-zA-Z0-9_-]{20,})""""),
            Regex(""""browseId"\s*:\s*"(UC[a-zA-Z0-9_-]{20,})"""")
        )
        for (rx in regexes) {
            val found = rx.find(html)?.groupValues?.getOrNull(1)
            if (!found.isNullOrBlank()) return found
        }
        return null
    }

    fun parseCreatedCommentResponse(
        rawJson: String,
        fallbackAuthorName: String,
        fallbackAvatarUrl: String,
        fallbackText: String
    ): CommentModel? {
        val root = runCatching { json.parseToJsonElement(rawJson) as? JsonObject }.getOrNull() ?: return null

        var commentId: String? = root["commentId"]?.jsonPrimitive?.contentOrNull
            ?: root["actions"]?.jsonArray?.firstOrNull()?.jsonObject?.get("createCommentAction")?.jsonObject
                ?.get("contents")?.jsonObject?.get("commentThreadRenderer")?.jsonObject
                ?.get("comment")?.jsonObject?.get("commentRenderer")?.jsonObject
                ?.get("commentId")?.jsonPrimitive?.contentOrNull
        var authorName = fallbackAuthorName.ifBlank { "Siz" }
        var avatarUrl = fallbackAvatarUrl
        var commentText = fallbackText
        var dateText = "İndi"
        var replyParams: String? = null
        var deleteParams: String? = null

        // Check actions -> createCommentAction / createCommentReplyAction / frameworkUpdates
        val mutations = root["frameworkUpdates"]?.jsonObject
            ?.get("entityBatchUpdate")?.jsonObject
            ?.get("mutations")?.jsonArray.orEmpty()
        for (mutEl in mutations) {
            val payload = mutEl.jsonObject["payload"]?.jsonObject ?: continue
            payload["commentEntityPayload"]?.jsonObject?.let { cp ->
                val props = cp["properties"]?.jsonObject
                val author = cp["author"]?.jsonObject
                commentId = props?.get("commentId")?.jsonPrimitive?.contentOrNull ?: commentId
                commentText = props?.get("content")?.jsonObject?.get("content")?.jsonPrimitive?.contentOrNull ?: commentText
                author?.get("displayName")?.jsonPrimitive?.contentOrNull?.takeIf { it.isNotBlank() }?.let {
                    authorName = it
                }
                author?.get("avatarThumbnailUrl")?.jsonPrimitive?.contentOrNull?.takeIf { it.isNotBlank() }?.let {
                    avatarUrl = it
                }
                val rawTime = props?.get("publishedTime")?.jsonPrimitive?.contentOrNull
                if (!rawTime.isNullOrBlank()) dateText = AzFormatters.formatRelativeText(rawTime)
            }
        }

        fun walk(node: JsonElement?, inDeleteMenuContext: Boolean = false) {
            when (node) {
                is JsonObject -> {
                    val menuTextOrIcon = node["menuServiceItemRenderer"]?.jsonObject?.let { menu ->
                        val label = menu["text"]?.toString().orEmpty()
                        val iconType = menu["icon"]?.toString().orEmpty()
                        label.contains("DELETE", ignoreCase = true) ||
                            label.contains("Sil", ignoreCase = true) ||
                            label.contains("Remove", ignoreCase = true) ||
                            iconType.contains("DELETE", ignoreCase = true)
                    } ?: false
                    val isDeleteContext = inDeleteMenuContext || menuTextOrIcon

                    node["commentRenderer"]?.jsonObject?.let { cr ->
                        commentId = cr["commentId"]?.jsonPrimitive?.contentOrNull ?: commentId
                        readText(cr["authorText"])?.let { authorName = it }
                        extractBestThumbnail(cr["authorThumbnail"])?.let { avatarUrl = it }
                        readText(cr["contentText"])?.let { commentText = it }
                        readText(cr["publishedTimeText"])?.let { dateText = AzFormatters.formatRelativeText(it) }
                    }
                    node["createCommentReplyEndpoint"]?.jsonObject?.get("createReplyParams")?.jsonPrimitive?.contentOrNull
                        ?.takeIf { it.isNotBlank() }?.let { if (replyParams == null) replyParams = it }
                    node["createReplyParams"]?.jsonPrimitive?.contentOrNull
                        ?.takeIf { it.isNotBlank() }?.let { if (replyParams == null) replyParams = it }
                    node["performCommentActionEndpoint"]?.jsonObject?.let { pce ->
                        val action = pce["action"]?.jsonPrimitive?.contentOrNull
                        val fullStr = node.toString()
                        if (!action.isNullOrBlank() &&
                            (isDeleteContext ||
                                fullStr.contains("DELETE", ignoreCase = true) ||
                                fullStr.contains("Sil", ignoreCase = true))
                        ) {
                            if (deleteParams == null) deleteParams = action
                        }
                    }
                    node.values.forEach { walk(it, isDeleteContext) }
                }
                is JsonArray -> node.forEach { walk(it, inDeleteMenuContext) }
                else -> Unit
            }
        }

        walk(root)
        val finalId = commentId?.takeIf { it.isNotBlank() } ?: return null
        return CommentModel(
            id = finalId,
            authorName = authorName,
            authorAvatarUrl = normalizeImageUrl(avatarUrl),
            text = commentText,
            dateText = dateText,
            likeCountText = "",
            replyCount = 0,
            isHearted = false,
            isPinned = false,
            isVerified = false,
            isOwnComment = true,
            createReplyParams = replyParams,
            deleteActionParams = deleteParams
        )
    }

    private fun normalizeChannelId(channelId: String, url: String): String {
        val trimmed = channelId.trim()
        if (trimmed.startsWith("UC")) return trimmed
        val extracted = YouTubeDataApiParser.extractChannelId(url)
        return if (extracted.startsWith("UC")) extracted else trimmed
    }

    private fun normalizeImageUrl(url: String): String {
        val trimmed = url.trim()
        return when {
            trimmed.startsWith("//") -> "https:$trimmed"
            trimmed.startsWith("http://") -> trimmed.replaceFirst("http://", "https://")
            else -> trimmed
        }
    }

    private fun extractBrowseId(node: JsonElement?): String? {
        if (node == null) return null
        return when (node) {
            is JsonObject -> {
                node["browseEndpoint"]?.jsonObject?.get("browseId")?.jsonPrimitive?.contentOrNull
                    ?.takeIf { it.isNotBlank() }?.let { return it }
                for (child in node.values) {
                    extractBrowseId(child)?.let { return it }
                }
                null
            }
            is JsonArray -> {
                for (child in node) {
                    extractBrowseId(child)?.let { return it }
                }
                null
            }
            else -> null
        }
    }

    private fun extractUrlFromNavigationEndpoint(node: JsonElement?): String? {
        val obj = node as? JsonObject ?: return null
        val browseUrl = obj["browseEndpoint"]?.jsonObject
            ?.get("canonicalBaseUrl")?.jsonPrimitive?.contentOrNull
        if (!browseUrl.isNullOrBlank()) return browseUrl
        return obj["commandMetadata"]?.jsonObject
            ?.get("webCommandMetadata")?.jsonObject
            ?.get("url")?.jsonPrimitive?.contentOrNull
    }

    private fun extractBestThumbnail(node: JsonElement?): String? {
        val obj = node as? JsonObject ?: return null
        val thumbs = obj["thumbnails"]?.jsonArray ?: obj["sources"]?.jsonArray ?: return null
        val url = thumbs.lastOrNull()?.jsonObject?.get("url")?.jsonPrimitive?.contentOrNull
        return url?.takeIf { it.isNotBlank() }?.let { normalizeImageUrl(it) }
    }

    private fun extractContinuationToken(node: JsonElement?): String? {
        if (node == null) return null
        return when (node) {
            is JsonObject -> {
                node["continuationCommand"]?.jsonObject?.get("token")?.jsonPrimitive?.contentOrNull
                    ?.takeIf { it.isNotBlank() }?.let { return it }
                node["nextContinuationData"]?.jsonObject?.get("continuation")?.jsonPrimitive?.contentOrNull
                    ?.takeIf { it.isNotBlank() }?.let { return it }
                for (v in node.values) {
                    extractContinuationToken(v)?.let { return it }
                }
                null
            }
            is JsonArray -> {
                for (v in node) {
                    extractContinuationToken(v)?.let { return it }
                }
                null
            }
            else -> null
        }
    }

    private fun readText(node: JsonElement?): String? {
        val obj = node as? JsonObject ?: return (node as? kotlinx.serialization.json.JsonPrimitive)?.contentOrNull
        obj["simpleText"]?.jsonPrimitive?.contentOrNull?.takeIf { it.isNotBlank() }?.let { return it }
        obj["content"]?.jsonPrimitive?.contentOrNull?.takeIf { it.isNotBlank() }?.let { return it }
        val runs = obj["runs"]?.jsonArray ?: return null
        val joined = runs.joinToString("") { it.jsonObject["text"]?.jsonPrimitive?.contentOrNull.orEmpty() }.trim()
        return joined.takeIf { it.isNotBlank() }
    }

    private fun skipWhitespace(text: String, start: Int): Int {
        var i = start
        while (i < text.length && text[i].isWhitespace()) i++
        return i
    }

    private fun findMatchingBrace(text: String, openIndex: Int): Int {
        var depth = 0
        var inString = false
        var escaped = false
        for (i in openIndex until text.length) {
            val c = text[i]
            if (escaped) {
                escaped = false
                continue
            }
            if (c == '\\' && inString) {
                escaped = true
                continue
            }
            if (c == '"') {
                inString = !inString
                continue
            }
            if (!inString) {
                if (c == '{') depth++
                else if (c == '}') {
                    depth--
                    if (depth == 0) return i
                }
            }
        }
        return -1
    }

    private fun findClosingJsString(text: String, openQuoteIdx: Int, quoteChar: Char): Int {
        var escaped = false
        for (i in (openQuoteIdx + 1) until text.length) {
            val c = text[i]
            if (escaped) {
                escaped = false
                continue
            }
            if (c == '\\') {
                escaped = true
                continue
            }
            if (c == quoteChar) return i
        }
        return -1
    }

    private fun decodeJsEscapedJson(raw: String): String {
        return raw
            .replace("\\x7b", "{")
            .replace("\\x7d", "}")
            .replace("\\x22", "\"")
            .replace("\\x5b", "[")
            .replace("\\x5d", "]")
            .replace("\\x3d", "=")
            .replace("\\x26", "&")
            .replace("\\'", "'")
            .replace("\\\\", "\\")
    }
}
