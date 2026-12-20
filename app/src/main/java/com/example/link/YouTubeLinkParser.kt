package com.example.link

import java.net.URLDecoder
import java.util.Locale

object YouTubeLinkParser {

    private val RECOGNIZED_HOSTS = setOf(
        "youtube.com",
        "www.youtube.com",
        "m.youtube.com",
        "youtu.be",
        "music.youtube.com",
        "charts.youtube.com"
    )

    private val VIDEO_ID_REGEX = Regex("^[a-zA-Z0-9_-]{11}$")

    fun isYouTubeUrl(input: String?): Boolean {
        if (input.isNullOrBlank()) return false
        val host = extractHost(input) ?: return false
        return RECOGNIZED_HOSTS.contains(host) || RECOGNIZED_HOSTS.any { host.endsWith(".$it") }
    }

    fun findYouTubeUrls(text: String?): List<String> {
        if (text.isNullOrBlank()) return emptyList()
        val regex = Regex("""https?://[^\s<>"'{}|\\^`]+""", RegexOption.IGNORE_CASE)
        return regex.findAll(text)
            .map { it.value.trimEnd('.', ',', ')', ']', ';', '!', '?') }
            .filter { isYouTubeUrl(it) }
            .distinct()
            .toList()
    }

    fun parse(inputUrl: String?): YouTubeDeepLink? {
        if (inputUrl.isNullOrBlank()) return null
        val cleanUrl = inputUrl.trim().trim('"', '\'')
        if (!isYouTubeUrl(cleanUrl)) return null

        val host = extractHost(cleanUrl) ?: return null
        val pathAndQuery = extractPathAndQuery(cleanUrl)
        val path = pathAndQuery.path
        val queryParams = pathAndQuery.queryParams

        if (host == "charts.youtube.com" || host.endsWith(".charts.youtube.com")) {
            return parseChartsUrl(cleanUrl, path)
        }
        if (host == "music.youtube.com" || host.endsWith(".music.youtube.com")) {
            return parseMusicUrl(cleanUrl, path, queryParams)
        }
        if (host == "youtu.be" || host.endsWith(".youtu.be")) {
            return parseYoutuBeUrl(cleanUrl, path, queryParams)
        }
        return parseStandardYouTubeUrl(cleanUrl, path, queryParams)
    }

    private fun parseChartsUrl(rawUrl: String, path: String): YouTubeDeepLink.Charts {
        val countryMatch = Regex("""/([a-zA-Z]{2})$""").find(path)
        val country = countryMatch?.groupValues?.get(1)?.uppercase(Locale.US)
        val chartType = when {
            path.contains("top_songs", ignoreCase = true) ||
                path.contains("topsongs", ignoreCase = true) ||
                path.contains("music", ignoreCase = true) -> "music"
            path.contains("trending", ignoreCase = true) -> "trending"
            path.contains("top_artists", ignoreCase = true) -> "artists"
            else -> null
        }
        return YouTubeDeepLink.Charts(
            chartType = chartType,
            countryCode = country,
            rawUrl = rawUrl
        )
    }

    private fun parseMusicUrl(
        rawUrl: String,
        path: String,
        queryParams: Map<String, String>
    ): YouTubeDeepLink {
        val normalizedPath = path.lowercase(Locale.US)

        if (normalizedPath.startsWith("/watch")) {
            val videoId = queryParams["v"]?.takeIf { VIDEO_ID_REGEX.matches(it) }
            if (videoId != null) {
                val start = parseTimestamp(queryParams["t"] ?: queryParams["time_continue"])
                val list = queryParams["list"]
                return YouTubeDeepLink.Video(
                    videoId = videoId,
                    startSeconds = start,
                    playlistId = list,
                    rawUrl = rawUrl
                )
            }
        }

        if (normalizedPath.startsWith("/playlist")) {
            val listId = queryParams["list"]
            if (!listId.isNullOrBlank()) {
                return YouTubeDeepLink.Playlist(playlistId = listId, rawUrl = rawUrl)
            }
        }

        if (normalizedPath.startsWith("/channel/") || normalizedPath.startsWith("/browse/")) {
            val id = path.substringAfterLast('/').substringBefore('?').substringBefore('&')
            if (id.isNotBlank()) {
                val fullUrl = if (id.startsWith("UC")) "https://www.youtube.com/channel/$id" else rawUrl
                return YouTubeDeepLink.Channel(channelIdOrHandleOrUrl = fullUrl, rawUrl = rawUrl)
            }
        }

        return YouTubeDeepLink.Music(subPath = path.takeIf { it.isNotBlank() && it != "/" }, rawUrl = rawUrl)
    }

    private fun parseYoutuBeUrl(
        rawUrl: String,
        path: String,
        queryParams: Map<String, String>
    ): YouTubeDeepLink {
        val segments = path.trim('/').split('/').filter { it.isNotBlank() }
        if (segments.isEmpty()) {
            return YouTubeDeepLink.Unknown(rawUrl)
        }

        if (segments.size >= 2 && segments[0].equals("shorts", ignoreCase = true)) {
            val id = segments[1].substringBefore('?').substringBefore('&')
            if (VIDEO_ID_REGEX.matches(id)) {
                return YouTubeDeepLink.Shorts(videoId = id, rawUrl = rawUrl)
            }
        }

        val firstSegment = segments[0].substringBefore('?').substringBefore('&')
        if (VIDEO_ID_REGEX.matches(firstSegment)) {
            val start = parseTimestamp(queryParams["t"] ?: queryParams["time_continue"])
            val list = queryParams["list"]
            return YouTubeDeepLink.Video(
                videoId = firstSegment,
                startSeconds = start,
                playlistId = list,
                rawUrl = rawUrl
            )
        }

        return YouTubeDeepLink.Unknown(rawUrl)
    }

    private fun parseStandardYouTubeUrl(
        rawUrl: String,
        path: String,
        queryParams: Map<String, String>
    ): YouTubeDeepLink {
        val lowerPath = path.lowercase(Locale.US)

        val shortsMatch = Regex("""^/shorts/([a-zA-Z0-9_-]{11})(?:/|$)""").find(path)
        if (shortsMatch != null) {
            return YouTubeDeepLink.Shorts(videoId = shortsMatch.groupValues[1], rawUrl = rawUrl)
        }

        val postDirectMatch = Regex("""^/post/([a-zA-Z0-9_-]+)""").find(path)
        if (postDirectMatch != null) {
            return YouTubeDeepLink.CommunityPost(postId = postDirectMatch.groupValues[1], rawUrl = rawUrl)
        }

        if (lowerPath.contains("/community")) {
            val lb = queryParams["lb"]
            val channelPart = path.substringBefore("/community")
            val channelUrl = if (channelPart.startsWith("/")) "https://www.youtube.com$channelPart" else ""
            if (!lb.isNullOrBlank()) {
                return YouTubeDeepLink.CommunityPost(postId = lb, channelUrl = channelUrl, rawUrl = rawUrl)
            } else {
                return YouTubeDeepLink.Channel(channelIdOrHandleOrUrl = channelUrl.ifBlank { rawUrl }, rawUrl = rawUrl)
            }
        }

        if (lowerPath.startsWith("/watch")) {
            val videoId = queryParams["v"]?.takeIf { VIDEO_ID_REGEX.matches(it) }
            val list = queryParams["list"]
            val start = parseTimestamp(queryParams["t"] ?: queryParams["time_continue"])
            if (videoId != null) {
                return YouTubeDeepLink.Video(
                    videoId = videoId,
                    startSeconds = start,
                    playlistId = list,
                    rawUrl = rawUrl
                )
            } else if (!list.isNullOrBlank()) {
                return YouTubeDeepLink.Playlist(playlistId = list, rawUrl = rawUrl)
            }
        }

        val embedMatch = Regex("""^/(?:embed|v|e|live)/([a-zA-Z0-9_-]{11})(?:/|$)""").find(path)
        if (embedMatch != null) {
            val start = parseTimestamp(queryParams["t"] ?: queryParams["time_continue"])
            return YouTubeDeepLink.Video(videoId = embedMatch.groupValues[1], startSeconds = start, rawUrl = rawUrl)
        }

        if (lowerPath.startsWith("/playlist")) {
            val listId = queryParams["list"]
            if (!listId.isNullOrBlank()) {
                return YouTubeDeepLink.Playlist(playlistId = listId, rawUrl = rawUrl)
            }
        }

        val handleMatch = Regex("""^/@([a-zA-Z0-9_.-]+)""").find(path)
        if (handleMatch != null) {
            return YouTubeDeepLink.Channel(channelIdOrHandleOrUrl = "@" + handleMatch.groupValues[1], rawUrl = rawUrl)
        }

        val channelMatch = Regex("""^/channel/(UC[a-zA-Z0-9_-]+)""").find(path)
        if (channelMatch != null) {
            return YouTubeDeepLink.Channel(channelIdOrHandleOrUrl = channelMatch.groupValues[1], rawUrl = rawUrl)
        }

        val customChannelMatch = Regex("""^/(?:c|user)/([a-zA-Z0-9_.-]+)""").find(path)
        if (customChannelMatch != null) {
            return YouTubeDeepLink.Channel(channelIdOrHandleOrUrl = rawUrl, rawUrl = rawUrl)
        }

        if (lowerPath.startsWith("/feed/trending") || lowerPath == "/trending") {
            return YouTubeDeepLink.Charts(rawUrl = rawUrl)
        }

        if (lowerPath.startsWith("/feed/music") || lowerPath == "/music") {
            return YouTubeDeepLink.Music(rawUrl = rawUrl)
        }

        if (lowerPath.startsWith("/hashtag/")) {
            val tag = path.substringAfter("/hashtag/", "").substringBefore('/').substringBefore('?').trim()
            if (tag.isNotBlank()) {
                val decoded = runCatching { URLDecoder.decode(tag, "UTF-8") }.getOrDefault(tag)
                val query = if (decoded.startsWith("#")) decoded else "#$decoded"
                return YouTubeDeepLink.Search(query = query, rawUrl = rawUrl)
            }
        }

        if (lowerPath.startsWith("/results")) {
            val q = queryParams["search_query"] ?: queryParams["q"]
            if (!q.isNullOrBlank()) {
                return YouTubeDeepLink.Search(query = q, rawUrl = rawUrl)
            }
        }

        return YouTubeDeepLink.Unknown(rawUrl = rawUrl)
    }

    private fun extractHost(url: String): String? {
        val trimmed = url.trim()
        val withoutScheme = when {
            trimmed.startsWith("http://", ignoreCase = true) -> trimmed.substring(7)
            trimmed.startsWith("https://", ignoreCase = true) -> trimmed.substring(8)
            else -> trimmed
        }
        val hostWithPort = withoutScheme.substringBefore('/').substringBefore('?').substringBefore('#')
        val host = hostWithPort.substringBefore(':').trim().lowercase(Locale.US)
        return host.ifBlank { null }
    }

    private data class PathAndQuery(val path: String, val queryParams: Map<String, String>)

    private fun extractPathAndQuery(url: String): PathAndQuery {
        val withoutScheme = when {
            url.startsWith("http://", ignoreCase = true) -> url.substring(7)
            url.startsWith("https://", ignoreCase = true) -> url.substring(8)
            else -> url
        }
        val firstSlash = withoutScheme.indexOf('/')
        val pathAndBeyond = if (firstSlash >= 0) withoutScheme.substring(firstSlash) else "/"
        val pathPart = pathAndBeyond.substringBefore('?').substringBefore('#')
        val queryPart = if (pathAndBeyond.contains('?')) {
            pathAndBeyond.substringAfter('?').substringBefore('#')
        } else ""

        val params = mutableMapOf<String, String>()
        if (queryPart.isNotBlank()) {
            queryPart.split('&').forEach { pair ->
                val eq = pair.indexOf('=')
                if (eq > 0) {
                    val key = pair.substring(0, eq).trim()
                    val rawVal = pair.substring(eq + 1).trim()
                    val decodedVal = runCatching { URLDecoder.decode(rawVal, "UTF-8") }.getOrDefault(rawVal)
                    params[key] = decodedVal
                } else if (pair.isNotBlank()) {
                    params[pair.trim()] = ""
                }
            }
        }
        return PathAndQuery(pathPart, params)
    }

    fun parseTimestamp(input: String?): Long? {
        if (input.isNullOrBlank()) return null
        val clean = input.trim().lowercase(Locale.US)
        val pureNum = clean.removeSuffix("s").toLongOrNull()
        if (pureNum != null && pureNum >= 0L) return pureNum

        var totalSeconds = 0L
        var found = false
        Regex("""(\d+)([hms])""").findAll(clean).forEach { match ->
            val num = match.groupValues[1].toLongOrNull() ?: 0L
            when (match.groupValues[2]) {
                "h" -> { totalSeconds += num * 3600; found = true }
                "m" -> { totalSeconds += num * 60; found = true }
                "s" -> { totalSeconds += num; found = true }
            }
        }
        return if (found) totalSeconds else null
    }
}
