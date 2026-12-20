package com.example.account

import com.example.auth.GoogleAuthConfig
import com.example.data.api.YouTubeDataApiParser
import com.example.data.extractor.StreamClientHelper
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonArray
import kotlinx.serialization.json.putJsonObject
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import java.io.IOException
import java.util.Locale

data class HttpResponseData(
    val code: Int,
    val body: String
)

interface YouTubeHttpTransport {
    fun get(url: String, headers: Map<String, String>): HttpResponseData
    fun postJson(url: String, headers: Map<String, String>, jsonBody: String): HttpResponseData
}

class OkHttpYouTubeTransport(
    private val okHttpClient: OkHttpClient
) : YouTubeHttpTransport {
    private val jsonMediaType = "application/json; charset=utf-8".toMediaType()

    override fun get(url: String, headers: Map<String, String>): HttpResponseData {
        val builder = Request.Builder().url(url).get()
        headers.forEach { (k, v) -> builder.header(k, v) }
        okHttpClient.newCall(builder.build()).execute().use { resp ->
            return HttpResponseData(resp.code, resp.body?.string().orEmpty())
        }
    }

    override fun postJson(url: String, headers: Map<String, String>, jsonBody: String): HttpResponseData {
        val builder = Request.Builder()
            .url(url)
            .post(jsonBody.toRequestBody(jsonMediaType))
        headers.forEach { (k, v) -> builder.header(k, v) }
        okHttpClient.newCall(builder.build()).execute().use { resp ->
            return HttpResponseData(resp.code, resp.body?.string().orEmpty())
        }
    }
}

class YouTubeAccountInnertubeClient(
    private val sessionProvider: YouTubeWebSessionProvider,
    private val transport: YouTubeHttpTransport
) {
    constructor(
        sessionProvider: YouTubeWebSessionProvider,
        okHttpClient: OkHttpClient
    ) : this(sessionProvider, OkHttpYouTubeTransport(okHttpClient))

    suspend fun setVideoLike(
        videoId: String,
        like: Boolean,
        countryCode: String = "AZ",
        languageCode: String = "az"
    ): Result<Unit> = withContext(Dispatchers.IO) {
        val cleanVideoId = extractValidVideoId(videoId)
            ?: return@withContext Result.failure(IllegalArgumentException("Video ID düzgün deyil və ya boşdur."))
        val endpoint = if (like) "like/like" else "like/removelike"
        postAuthenticatedInnertube(
            endpointPath = endpoint,
            origin = ORIGIN_WEB,
            clientName = "WEB",
            clientIdHeader = "1",
            countryCode = countryCode,
            languageCode = languageCode
        ) { cfg ->
            buildJsonObject {
                put("context", buildContextJson(cfg, "WEB", countryCode, languageCode))
                putJsonObject("target") {
                    put("videoId", cleanVideoId)
                }
            }.toString()
        }.map { }
    }

    suspend fun fetchVideoAccountEngagement(
        videoId: String,
        countryCode: String = "AZ",
        languageCode: String = "az"
    ): Result<VideoAccountEngagementState> = withContext(Dispatchers.IO) {
        val cleanVideoId = extractValidVideoId(videoId)
            ?: return@withContext Result.failure(IllegalArgumentException("Video ID düzgün deyil və ya boşdur."))
        postAuthenticatedInnertube(
            endpointPath = "next",
            origin = ORIGIN_WEB,
            clientName = "WEB",
            clientIdHeader = "1",
            countryCode = countryCode,
            languageCode = languageCode
        ) { cfg ->
            buildJsonObject {
                put("context", buildContextJson(cfg, "WEB", countryCode, languageCode))
                put("videoId", cleanVideoId)
            }.toString()
        }.map { rawJson ->
            YouTubeAccountParsers.parseEngagementStateFromNext(rawJson, cleanVideoId)
        }
    }

    suspend fun resolveCanonicalChannelId(
        channelUrlOrId: String,
        countryCode: String = "AZ",
        languageCode: String = "az"
    ): Result<String> = withContext(Dispatchers.IO) {
        val direct = YouTubeDataApiParser.extractChannelId(channelUrlOrId.trim())
        if (direct.startsWith("UC")) {
            return@withContext Result.success(direct)
        }
        val normalizedUrl = when {
            channelUrlOrId.startsWith("http") -> channelUrlOrId
            channelUrlOrId.startsWith("@") -> "https://www.youtube.com/$channelUrlOrId"
            channelUrlOrId.startsWith("/") -> "https://www.youtube.com$channelUrlOrId"
            channelUrlOrId.isNotBlank() -> "https://www.youtube.com/@$channelUrlOrId"
            else -> return@withContext Result.failure(IllegalArgumentException("Kanal ünvanı boşdur."))
        }

        // 1. Try InnerTube navigation/resolve_url
        val resolvedFromApi = postAuthenticatedInnertube(
            endpointPath = "navigation/resolve_url",
            origin = ORIGIN_WEB,
            clientName = "WEB",
            clientIdHeader = "1",
            countryCode = countryCode,
            languageCode = languageCode
        ) { cfg ->
            buildJsonObject {
                put("context", buildContextJson(cfg, "WEB", countryCode, languageCode))
                put("url", normalizedUrl)
            }.toString()
        }.getOrNull()?.let { YouTubeAccountParsers.parseChannelIdFromResolveUrl(it) }

        if (!resolvedFromApi.isNullOrBlank()) {
            return@withContext Result.success(resolvedFromApi)
        }

        // 2. Fallback: fetch channel page HTML with session cookies
        val cfg = sessionProvider.getOrFetchSessionConfig().getOrElse {
            return@withContext Result.failure(it)
        }
        val htmlRes = runCatching {
            transport.get(
                url = normalizedUrl,
                headers = mapOf(
                    "Cookie" to cfg.cookieHeader,
                    "User-Agent" to GoogleAuthConfig.MOBILE_USER_AGENT,
                    "Accept-Language" to "$languageCode,en-US;q=0.9"
                )
            )
        }
        val htmlBody = htmlRes.getOrNull()?.takeIf { it.code in 200..299 }?.body.orEmpty()
        val cidFromHtml = YouTubeAccountParsers.extractChannelIdFromHtml(htmlBody)
        if (!cidFromHtml.isNullOrBlank()) {
            Result.success(cidFromHtml)
        } else {
            Result.failure(IllegalStateException("Kanal ID müəyyən edilə bilmədi."))
        }
    }

    suspend fun setChannelSubscription(
        channelIdOrUrl: String,
        subscribe: Boolean,
        countryCode: String = "AZ",
        languageCode: String = "az"
    ): Result<String> = withContext(Dispatchers.IO) {
        val canonicalId = resolveCanonicalChannelId(channelIdOrUrl, countryCode, languageCode)
            .getOrElse { return@withContext Result.failure(it) }

        val endpoint = if (subscribe) "subscription/subscribe" else "subscription/unsubscribe"
        postAuthenticatedInnertube(
            endpointPath = endpoint,
            origin = ORIGIN_WEB,
            clientName = "WEB",
            clientIdHeader = "1",
            countryCode = countryCode,
            languageCode = languageCode
        ) { cfg ->
            buildJsonObject {
                put("context", buildContextJson(cfg, "WEB", countryCode, languageCode))
                putJsonArray("channelIds") {
                    add(kotlinx.serialization.json.JsonPrimitive(canonicalId))
                }
            }.toString()
        }.map { canonicalId }
    }

    suspend fun fetchAllSubscriptions(
        countryCode: String = "AZ",
        languageCode: String = "az"
    ): Result<List<RemoteSubscriptionChannel>> = withContext(Dispatchers.IO) {
        val cfg = sessionProvider.getOrFetchSessionConfig().getOrElse {
            return@withContext Result.failure(it)
        }

        val collected = LinkedHashMap<String, RemoteSubscriptionChannel>()
        fun merge(list: List<RemoteSubscriptionChannel>) {
            list.forEach { ch ->
                val key = ch.channelId.ifBlank { ch.channelUrl.lowercase(Locale.ROOT) }
                val prev = collected[key]
                if (prev == null) {
                    collected[key] = ch
                } else {
                    val bestAvatar = ch.avatarUrl.ifBlank { prev.avatarUrl }
                    val bestHandle = ch.handle.ifBlank { prev.handle }
                    val bestUrl = if (ch.channelId.startsWith("UC")) {
                        "https://www.youtube.com/channel/${ch.channelId}"
                    } else ch.channelUrl.ifBlank { prev.channelUrl }
                    collected[key] = prev.copy(
                        channelName = ch.channelName.ifBlank { prev.channelName },
                        channelUrl = bestUrl,
                        avatarUrl = bestAvatar,
                        handle = bestHandle
                    )
                }
            }
        }

        // 1. Fetch https://m.youtube.com/feed/subscriptions (explicit requirement)
        val mwebFeedRes = runCatching {
            val mwebAuth = sessionProvider.buildAuthorizationHeader(ORIGIN_MWEB, cfg.cookieMap)
            val headers = buildMap {
                put("Cookie", cfg.cookieHeader)
                put("Origin", ORIGIN_MWEB)
                put("Referer", "$ORIGIN_MWEB/")
                put("User-Agent", GoogleAuthConfig.MOBILE_USER_AGENT)
                put("Accept-Language", "$languageCode,en-US;q=0.9,en;q=0.8")
                if (!mwebAuth.isNullOrBlank()) put("Authorization", mwebAuth)
            }
            transport.get(MWEB_SUBSCRIPTIONS_URL, headers)
        }.onFailure { err ->
            if (err is IOException && collected.isEmpty()) {
                return@withContext Result.failure(AccountTransientNetworkException())
            }
        }.getOrNull()

        if (mwebFeedRes != null) {
            val authErr = YouTubeAccountParsers.mapHttpErrorOrBodyError(mwebFeedRes.code, mwebFeedRes.body)
            if (authErr is AccountAuthRequiredException) {
                return@withContext Result.failure(authErr)
            }
            if (mwebFeedRes.code in 200..299 && mwebFeedRes.body.isNotBlank()) {
                val (htmlChannels, _) = YouTubeAccountParsers.parseSubscriptionsFromHtml(mwebFeedRes.body)
                merge(htmlChannels)
            }
        }

        // 2. Fetch full subscription channels directory via FEchannels browse + ALL continuations
        val browseClients = listOf(
            Triple(ORIGIN_MWEB, "MWEB", "2"),
            Triple(ORIGIN_WEB, "WEB", "1")
        )
        var browseSucceeded = false
        var lastError: Throwable? = null

        for ((origin, clientName, clientIdHeader) in browseClients) {
            var continuation: String? = null
            var pagesFetched = 0
            val seenTokens = HashSet<String>()

            while (pagesFetched < 50) {
                pagesFetched++
                val pageRes = postAuthenticatedInnertube(
                    endpointPath = "browse",
                    origin = origin,
                    clientName = clientName,
                    clientIdHeader = clientIdHeader,
                    countryCode = countryCode,
                    languageCode = languageCode
                ) { activeCfg ->
                    buildJsonObject {
                        put("context", buildContextJson(activeCfg, clientName, countryCode, languageCode))
                        if (continuation == null) {
                            put("browseId", "FEchannels")
                        } else {
                            put("continuation", continuation!!)
                        }
                    }.toString()
                }

                if (pageRes.isFailure) {
                    val err = pageRes.exceptionOrNull()
                    if (err is AccountAuthRequiredException) {
                        return@withContext Result.failure(err)
                    }
                    lastError = err
                    break
                }

                browseSucceeded = true
                val rawJson = pageRes.getOrThrow()
                val (channels, nextToken) = YouTubeAccountParsers.parseSubscriptionsFromBrowseResponse(rawJson)
                merge(channels)

                if (nextToken.isNullOrBlank() || !seenTokens.add(nextToken)) {
                    break
                }
                continuation = nextToken
            }

            if (browseSucceeded && collected.isNotEmpty()) {
                break
            }
        }

        if (collected.isEmpty() && !browseSucceeded && lastError != null) {
            return@withContext Result.failure(lastError)
        }
        Result.success(collected.values.toList())
    }

    suspend fun fetchSubscriptionsContinuationPage(
        continuationToken: String,
        preferredClientName: String = "MWEB",
        countryCode: String = "AZ",
        languageCode: String = "az"
    ): Result<SubscriptionsPageResult> = withContext(Dispatchers.IO) {
        val isMweb = preferredClientName.equals("MWEB", ignoreCase = true)
        val origin = if (isMweb) ORIGIN_MWEB else ORIGIN_WEB
        val clientName = if (isMweb) "MWEB" else "WEB"
        val clientIdHeader = if (isMweb) "2" else "1"
        postAuthenticatedInnertube(
            endpointPath = "browse",
            origin = origin,
            clientName = clientName,
            clientIdHeader = clientIdHeader,
            countryCode = countryCode,
            languageCode = languageCode
        ) { activeCfg ->
            buildJsonObject {
                put("context", buildContextJson(activeCfg, clientName, countryCode, languageCode))
                put("continuation", continuationToken)
            }.toString()
        }.map { rawJson ->
            val (channels, nextToken) = YouTubeAccountParsers.parseSubscriptionsFromBrowseResponse(rawJson)
            SubscriptionsPageResult(
                channels = channels,
                nextContinuationToken = nextToken,
                clientName = clientName
            )
        }
    }

    suspend fun fetchPlaylistsForVideo(
        videoId: String,
        countryCode: String = "AZ",
        languageCode: String = "az"
    ): Result<List<RemotePlaylistEntry>> = withContext(Dispatchers.IO) {
        val cleanVideoId = extractValidVideoId(videoId)
            ?: return@withContext Result.failure(IllegalArgumentException("Video ID düzgün deyil və ya boşdur."))
        postAuthenticatedInnertube(
            endpointPath = "playlist/get_add_to_playlist",
            origin = ORIGIN_WEB,
            clientName = "WEB",
            clientIdHeader = "1",
            countryCode = countryCode,
            languageCode = languageCode
        ) { cfg ->
            buildJsonObject {
                put("context", buildContextJson(cfg, "WEB", countryCode, languageCode))
                putJsonArray("videoIds") {
                    add(kotlinx.serialization.json.JsonPrimitive(cleanVideoId))
                }
                put("excludeWatchLater", false)
            }.toString()
        }.map { rawJson ->
            val parsed = YouTubeAccountParsers.parseAddToPlaylistResponse(rawJson)
            if (parsed.any { it.isWatchLater }) parsed
            else listOf(
                RemotePlaylistEntry(
                    playlistId = "WL",
                    title = "Sonra bax",
                    containsVideo = false,
                    isWatchLater = true
                )
            ) + parsed
        }
    }

    suspend fun addVideoToPlaylist(
        playlistId: String,
        videoId: String,
        countryCode: String = "AZ",
        languageCode: String = "az"
    ): Result<String?> = withContext(Dispatchers.IO) {
        val cleanPlaylistId = normalizePlaylistId(playlistId)
        val cleanVideoId = extractValidVideoId(videoId)
        if (cleanPlaylistId.isBlank() || cleanVideoId == null) {
            return@withContext Result.failure(IllegalArgumentException("Pleylist və ya video məlumatı natamamdır."))
        }
        postAuthenticatedInnertube(
            endpointPath = "browse/edit_playlist",
            origin = ORIGIN_WEB,
            clientName = "WEB",
            clientIdHeader = "1",
            countryCode = countryCode,
            languageCode = languageCode
        ) { cfg ->
            buildJsonObject {
                put("context", buildContextJson(cfg, "WEB", countryCode, languageCode))
                put("playlistId", cleanPlaylistId)
                putJsonArray("actions") {
                    add(
                        buildJsonObject {
                            put("action", "ACTION_ADD_VIDEO")
                            put("addedVideoId", cleanVideoId)
                        }
                    )
                }
            }.toString()
        }.map { rawJson ->
            YouTubeAccountParsers.parseSetVideoIdFromEditResponse(rawJson)
        }
    }

    suspend fun removeVideoFromPlaylist(
        playlistId: String,
        videoId: String,
        knownSetVideoId: String? = null,
        countryCode: String = "AZ",
        languageCode: String = "az"
    ): Result<Unit> = withContext(Dispatchers.IO) {
        val cleanPlaylistId = normalizePlaylistId(playlistId)
        val cleanVideoId = extractValidVideoId(videoId)
        if (cleanPlaylistId.isBlank() || cleanVideoId == null) {
            return@withContext Result.failure(IllegalArgumentException("Pleylist və ya video məlumatı natamamdır."))
        }

        val resolvedSetId = knownSetVideoId?.takeIf { it.isNotBlank() }
            ?: lookupSetVideoId(cleanPlaylistId, cleanVideoId, countryCode, languageCode)

        // First try ACTION_REMOVE_VIDEO if setVideoId is known, else ACTION_REMOVE_VIDEO_BY_VIDEO_ID
        val primaryAction = if (!resolvedSetId.isNullOrBlank()) {
            buildJsonObject {
                put("action", "ACTION_REMOVE_VIDEO")
                put("setVideoId", resolvedSetId)
                put("removedVideoId", cleanVideoId)
            }
        } else {
            buildJsonObject {
                put("action", "ACTION_REMOVE_VIDEO_BY_VIDEO_ID")
                put("removedVideoId", cleanVideoId)
            }
        }

        val primaryRes = postAuthenticatedInnertube(
            endpointPath = "browse/edit_playlist",
            origin = ORIGIN_WEB,
            clientName = "WEB",
            clientIdHeader = "1",
            countryCode = countryCode,
            languageCode = languageCode
        ) { cfg ->
            buildJsonObject {
                put("context", buildContextJson(cfg, "WEB", countryCode, languageCode))
                put("playlistId", cleanPlaylistId)
                put("actions", JsonArray(listOf(primaryAction)))
            }.toString()
        }

        if (primaryRes.isSuccess || resolvedSetId.isNullOrBlank()) {
            return@withContext primaryRes.map { }
        }

        // Fallback attempt with ACTION_REMOVE_VIDEO_BY_VIDEO_ID if setVideoId was stale
        postAuthenticatedInnertube(
            endpointPath = "browse/edit_playlist",
            origin = ORIGIN_WEB,
            clientName = "WEB",
            clientIdHeader = "1",
            countryCode = countryCode,
            languageCode = languageCode
        ) { cfg ->
            buildJsonObject {
                put("context", buildContextJson(cfg, "WEB", countryCode, languageCode))
                put("playlistId", cleanPlaylistId)
                putJsonArray("actions") {
                    add(
                        buildJsonObject {
                            put("action", "ACTION_REMOVE_VIDEO_BY_VIDEO_ID")
                            put("removedVideoId", cleanVideoId)
                        }
                    )
                }
            }.toString()
        }.map { }
    }

    private suspend fun lookupSetVideoId(
        playlistId: String,
        targetVideoId: String,
        countryCode: String,
        languageCode: String
    ): String? {
        val browseId = if (playlistId.startsWith("VL")) playlistId else "VL$playlistId"
        var continuation: String? = null
        val seen = HashSet<String>()
        var pages = 0
        while (pages < 10) {
            pages++
            val res = postAuthenticatedInnertube(
                endpointPath = "browse",
                origin = ORIGIN_WEB,
                clientName = "WEB",
                clientIdHeader = "1",
                countryCode = countryCode,
                languageCode = languageCode
            ) { cfg ->
                buildJsonObject {
                    put("context", buildContextJson(cfg, "WEB", countryCode, languageCode))
                    if (continuation == null) put("browseId", browseId)
                    else put("continuation", continuation!!)
                }.toString()
            }.getOrNull() ?: return null

            val (setId, nextCont) = YouTubeAccountParsers.findSetVideoIdInPlaylistBrowse(res, targetVideoId)
            if (!setId.isNullOrBlank()) return setId
            if (nextCont.isNullOrBlank() || !seen.add(nextCont)) break
            continuation = nextCont
        }
        return null
    }

    suspend fun createPlaylist(
        title: String,
        initialVideoId: String? = null,
        privacyStatus: String = "PRIVATE",
        countryCode: String = "AZ",
        languageCode: String = "az"
    ): Result<String> = withContext(Dispatchers.IO) {
        val trimmed = title.trim()
        if (trimmed.isBlank()) {
            return@withContext Result.failure(IllegalArgumentException("Pleylist adı boş ola bilməz."))
        }
        val cleanInitialVideoId = initialVideoId?.takeIf { it.isNotBlank() }?.let { extractValidVideoId(it) }
        postAuthenticatedInnertube(
            endpointPath = "playlist/create",
            origin = ORIGIN_WEB,
            clientName = "WEB",
            clientIdHeader = "1",
            countryCode = countryCode,
            languageCode = languageCode
        ) { cfg ->
            buildJsonObject {
                put("context", buildContextJson(cfg, "WEB", countryCode, languageCode))
                put("title", trimmed)
                put("privacyStatus", privacyStatus)
                if (!cleanInitialVideoId.isNullOrBlank()) {
                    putJsonArray("videoIds") {
                        add(kotlinx.serialization.json.JsonPrimitive(cleanInitialVideoId))
                    }
                }
            }.toString()
        }.mapCatching { rawJson ->
            YouTubeAccountParsers.parsePlaylistCreatedId(rawJson)
                ?: throw IllegalStateException("Pleylist yaradıldı, lakin ID alınmadı.")
        }
    }

    suspend fun deletePlaylist(
        playlistId: String,
        countryCode: String = "AZ",
        languageCode: String = "az"
    ): Result<Unit> = withContext(Dispatchers.IO) {
        val cleanId = playlistId.trim().removePrefix("VL")
        if (cleanId.isBlank()) {
            return@withContext Result.failure(IllegalArgumentException("Pleylist ID boşdur."))
        }
        if (cleanId == "WL" || cleanId == "LL") {
            return@withContext Result.failure(IllegalArgumentException("Sistem pleylisti silinə bilməz."))
        }
        postAuthenticatedInnertube(
            endpointPath = "playlist/delete",
            origin = ORIGIN_WEB,
            clientName = "WEB",
            clientIdHeader = "1",
            countryCode = countryCode,
            languageCode = languageCode
        ) { cfg ->
            buildJsonObject {
                put("context", buildContextJson(cfg, "WEB", countryCode, languageCode))
                put("playlistId", cleanId)
            }.toString()
        }.map { }
    }

    suspend fun fetchLikedVideos(
        countryCode: String = "AZ",
        languageCode: String = "az"
    ): Result<List<RemotePlaylistVideoItem>> = withContext(Dispatchers.IO) {
        val vlllRes = fetchBrowseVideoPlaylistInternal(
            browseId = "VLLL",
            maxPages = 15,
            countryCode = countryCode,
            languageCode = languageCode
        )
        val items = vlllRes.getOrNull().orEmpty()
        if (vlllRes.isSuccess && items.isNotEmpty()) {
            return@withContext Result.success(items)
        }
        val err = vlllRes.exceptionOrNull()
        if (err is AccountAuthRequiredException || err is AccountTransientNetworkException) {
            return@withContext Result.failure(err)
        }
        val fallbackRes = fetchBrowseVideoPlaylistInternal(
            browseId = "FEliking",
            maxPages = 10,
            countryCode = countryCode,
            languageCode = languageCode
        )
        if (fallbackRes.isSuccess) fallbackRes else vlllRes
    }

    suspend fun fetchPlaylistVideos(
        remotePlaylistId: String,
        countryCode: String = "AZ",
        languageCode: String = "az"
    ): Result<List<RemotePlaylistVideoItem>> = withContext(Dispatchers.IO) {
        val clean = remotePlaylistId.trim()
        if (clean.isBlank()) {
            return@withContext Result.failure(IllegalArgumentException("Pleylist ID boşdur."))
        }
        val browseId = if (clean.startsWith("VL")) clean else "VL$clean"
        fetchBrowseVideoPlaylistInternal(
            browseId = browseId,
            maxPages = 15,
            countryCode = countryCode,
            languageCode = languageCode
        )
    }

    suspend fun fetchUserPlaylists(
        countryCode: String = "AZ",
        languageCode: String = "az"
    ): Result<List<RemotePlaylistEntry>> = withContext(Dispatchers.IO) {
        val merged = LinkedHashMap<String, RemotePlaylistEntry>()

        // 1. Primary authoritative list of editable playlists + Watch Later via get_add_to_playlist
        val addToRes = fetchPlaylistsForVideo(
            videoId = "dQw4w9WgXcQ",
            countryCode = countryCode,
            languageCode = languageCode
        )
        val err = addToRes.exceptionOrNull()
        if (err is AccountAuthRequiredException || err is AccountTransientNetworkException) {
            return@withContext Result.failure(err)
        }
        addToRes.getOrNull().orEmpty().forEach { entry ->
            merged[entry.playlistId] = entry.copy(containsVideo = false, setVideoId = null)
        }

        // 2. Enrich with video counts & any additional playlists from library/aggregation browse
        for (libraryBrowseId in listOf("FEplaylist_aggregation", "FElibrary")) {
            val browseRes = postAuthenticatedInnertube(
                endpointPath = "browse",
                origin = ORIGIN_WEB,
                clientName = "WEB",
                clientIdHeader = "1",
                countryCode = countryCode,
                languageCode = languageCode
            ) { cfg ->
                buildJsonObject {
                    put("context", buildContextJson(cfg, "WEB", countryCode, languageCode))
                    put("browseId", libraryBrowseId)
                }.toString()
            }
            val parsed = browseRes.getOrNull()?.let { YouTubeAccountParsers.parseLibraryPlaylistsResponse(it) }.orEmpty()
            parsed.forEach { entry ->
                val prev = merged[entry.playlistId]
                merged[entry.playlistId] = if (prev == null) {
                    entry
                } else {
                    prev.copy(
                        title = prev.title.ifBlank { entry.title },
                        videoCount = maxOf(prev.videoCount, entry.videoCount),
                        isWatchLater = prev.isWatchLater || entry.isWatchLater
                    )
                }
            }
            if (parsed.isNotEmpty()) break
        }

        if (merged.isEmpty() && addToRes.isFailure) {
            return@withContext Result.failure(addToRes.exceptionOrNull() ?: IllegalStateException("Pleylistlər yüklənə bilmədi."))
        }

        if (!merged.containsKey("WL")) {
            merged["WL"] = RemotePlaylistEntry(
                playlistId = "WL",
                title = "Sonra bax",
                containsVideo = false,
                isWatchLater = true
            )
        }
        Result.success(merged.values.sortedByDescending { it.isWatchLater })
    }

    suspend fun fetchWatchHistory(
        countryCode: String = "AZ",
        languageCode: String = "az"
    ): Result<List<RemoteHistoryVideoItem>> = withContext(Dispatchers.IO) {
        val collected = LinkedHashMap<String, RemoteHistoryVideoItem>()
        var continuation: String? = null
        val seenTokens = HashSet<String>()
        var pages = 0
        val baseTs = System.currentTimeMillis()
        var lastError: Throwable? = null
        var succeededAtLeastOnce = false

        while (pages < 4) {
            pages++
            val res = postAuthenticatedInnertube(
                endpointPath = "browse",
                origin = ORIGIN_WEB,
                clientName = "WEB",
                clientIdHeader = "1",
                countryCode = countryCode,
                languageCode = languageCode
            ) { cfg ->
                buildJsonObject {
                    put("context", buildContextJson(cfg, "WEB", countryCode, languageCode))
                    if (continuation == null) put("browseId", "FEhistory")
                    else put("continuation", continuation!!)
                }.toString()
            }
            if (res.isFailure) {
                val err = res.exceptionOrNull()
                if (err is AccountAuthRequiredException) return@withContext Result.failure(err)
                lastError = err
                break
            }
            succeededAtLeastOnce = true
            val (items, nextCont) = YouTubeAccountParsers.parseWatchHistoryBrowseResponse(
                rawJson = res.getOrThrow(),
                baseTimestampMs = baseTs - (collected.size * 1_000L)
            )
            items.forEach { item ->
                if (!collected.containsKey(item.videoId)) {
                    collected[item.videoId] = item
                }
            }
            if (nextCont.isNullOrBlank() || !seenTokens.add(nextCont)) break
            continuation = nextCont
        }

        if (!succeededAtLeastOnce && lastError != null) {
            Result.failure(lastError)
        } else {
            Result.success(collected.values.toList())
        }
    }

    private suspend fun fetchBrowseVideoPlaylistInternal(
        browseId: String,
        maxPages: Int,
        countryCode: String,
        languageCode: String
    ): Result<List<RemotePlaylistVideoItem>> {
        val collected = LinkedHashMap<String, RemotePlaylistVideoItem>()
        var continuation: String? = null
        val seenTokens = HashSet<String>()
        var pages = 0
        var lastError: Throwable? = null
        var succeededOnce = false

        while (pages < maxPages) {
            pages++
            val pageRes = postAuthenticatedInnertube(
                endpointPath = "browse",
                origin = ORIGIN_WEB,
                clientName = "WEB",
                clientIdHeader = "1",
                countryCode = countryCode,
                languageCode = languageCode
            ) { cfg ->
                buildJsonObject {
                    put("context", buildContextJson(cfg, "WEB", countryCode, languageCode))
                    if (continuation == null) put("browseId", browseId)
                    else put("continuation", continuation!!)
                }.toString()
            }
            if (pageRes.isFailure) {
                val err = pageRes.exceptionOrNull()
                if (err is AccountAuthRequiredException) return Result.failure(err)
                lastError = err
                break
            }
            succeededOnce = true
            val (items, nextCont) = YouTubeAccountParsers.parsePlaylistVideosBrowseResponse(pageRes.getOrThrow())
            items.forEach { item ->
                if (!collected.containsKey(item.videoId)) {
                    collected[item.videoId] = item
                }
            }
            if (nextCont.isNullOrBlank() || !seenTokens.add(nextCont)) break
            continuation = nextCont
        }

        return if (!succeededOnce && lastError != null) {
            Result.failure(lastError)
        } else {
            Result.success(collected.values.toList())
        }
    }

    suspend fun createComment(
        videoId: String,
        text: String,
        createCommentParams: String?,
        authorName: String,
        authorAvatarUrl: String,
        countryCode: String = "AZ",
        languageCode: String = "az"
    ): Result<CommentMutationResult> = withContext(Dispatchers.IO) {
        val cleanText = text.trim()
        if (cleanText.isBlank()) {
            return@withContext Result.failure(IllegalArgumentException("Şərh mətni boşdur."))
        }
        val resolvedParams = createCommentParams?.takeIf { it.isNotBlank() }
            ?: fetchVideoAccountEngagement(videoId, countryCode, languageCode).getOrNull()?.createCommentParams
            ?: return@withContext Result.failure(
                IllegalStateException("Bu video üçün şərh göndərmə icazəsi (token) əldə edilə bilmədi.")
            )

        postAuthenticatedInnertube(
            endpointPath = "comment/create_comment",
            origin = ORIGIN_WEB,
            clientName = "WEB",
            clientIdHeader = "1",
            countryCode = countryCode,
            languageCode = languageCode
        ) { cfg ->
            buildJsonObject {
                put("context", buildContextJson(cfg, "WEB", countryCode, languageCode))
                put("commentText", cleanText)
                put("createCommentParams", resolvedParams)
            }.toString()
        }.mapCatching { rawJson ->
            val created = YouTubeAccountParsers.parseCreatedCommentResponse(
                rawJson = rawJson,
                fallbackAuthorName = authorName,
                fallbackAvatarUrl = authorAvatarUrl,
                fallbackText = cleanText
            ) ?: throw IllegalStateException("Şərh server tərəfindən təsdiqlənmədi.")
            CommentMutationResult(comment = created)
        }
    }

    suspend fun createCommentReply(
        text: String,
        createReplyParams: String,
        authorName: String,
        authorAvatarUrl: String,
        countryCode: String = "AZ",
        languageCode: String = "az"
    ): Result<CommentMutationResult> = withContext(Dispatchers.IO) {
        val cleanText = text.trim()
        if (cleanText.isBlank() || createReplyParams.isBlank()) {
            return@withContext Result.failure(IllegalArgumentException("Cavab mətni və ya parametri boşdur."))
        }
        postAuthenticatedInnertube(
            endpointPath = "comment/create_comment_reply",
            origin = ORIGIN_WEB,
            clientName = "WEB",
            clientIdHeader = "1",
            countryCode = countryCode,
            languageCode = languageCode
        ) { cfg ->
            buildJsonObject {
                put("context", buildContextJson(cfg, "WEB", countryCode, languageCode))
                put("commentText", cleanText)
                put("createReplyParams", createReplyParams)
            }.toString()
        }.mapCatching { rawJson ->
            val created = YouTubeAccountParsers.parseCreatedCommentResponse(
                rawJson = rawJson,
                fallbackAuthorName = authorName,
                fallbackAvatarUrl = authorAvatarUrl,
                fallbackText = cleanText
            ) ?: throw IllegalStateException("Cavab server tərəfindən təsdiqlənmədi.")
            CommentMutationResult(comment = created)
        }
    }

    suspend fun deleteComment(
        deleteActionParams: String,
        countryCode: String = "AZ",
        languageCode: String = "az"
    ): Result<Unit> = withContext(Dispatchers.IO) {
        if (deleteActionParams.isBlank()) {
            return@withContext Result.failure(IllegalStateException("Bu şərh üçün silmə parametri mövcud deyil."))
        }
        postAuthenticatedInnertube(
            endpointPath = "comment/perform_comment_action",
            origin = ORIGIN_WEB,
            clientName = "WEB",
            clientIdHeader = "1",
            countryCode = countryCode,
            languageCode = languageCode
        ) { cfg ->
            buildJsonObject {
                put("context", buildContextJson(cfg, "WEB", countryCode, languageCode))
                putJsonArray("actions") {
                    add(kotlinx.serialization.json.JsonPrimitive(deleteActionParams))
                }
            }.toString()
        }.map { }
    }

    suspend fun sendLiveChatMessage(
        sendParams: String,
        text: String,
        countryCode: String = "AZ",
        languageCode: String = "az"
    ): Result<Unit> = withContext(Dispatchers.IO) {
        val cleanParams = sendParams.trim()
        val cleanText = text.trim()
        if (cleanParams.isBlank()) {
            return@withContext Result.failure(IllegalArgumentException("Live Chat mesaj parametri tapılmadı."))
        }
        if (cleanText.isBlank()) {
            return@withContext Result.failure(IllegalArgumentException("Mesaj mətni boş ola bilməz."))
        }
        val clientMessageId = "ytgo-${java.util.UUID.randomUUID()}"
        postAuthenticatedInnertube(
            endpointPath = "live_chat/send_message",
            origin = ORIGIN_WEB,
            clientName = "WEB",
            clientIdHeader = "1",
            countryCode = countryCode,
            languageCode = languageCode
        ) { cfg ->
            buildJsonObject {
                put("context", buildContextJson(cfg, "WEB", countryCode, languageCode))
                put("params", cleanParams)
                put("clientMessageId", clientMessageId)
                putJsonObject("richMessage") {
                    putJsonArray("textSegments") {
                        add(
                            buildJsonObject {
                                put("text", cleanText)
                            }
                        )
                    }
                }
            }.toString()
        }.map { }
    }

    private suspend fun postAuthenticatedInnertube(
        endpointPath: String,
        origin: String,
        clientName: String,
        clientIdHeader: String,
        countryCode: String,
        languageCode: String,
        bodyBuilder: (YouTubeWebSessionConfig) -> String
    ): Result<String> {
        var cfg = sessionProvider.getOrFetchSessionConfig(forceRefresh = false).getOrElse {
            return Result.failure(it)
        }

        repeat(2) { attempt ->
            val authHeader = sessionProvider.buildAuthorizationHeader(origin, cfg.cookieMap)
                ?: return Result.failure(AccountAuthRequiredException())

            val url = buildString {
                append(origin)
                append("/youtubei/v1/")
                append(endpointPath)
                append("?prettyPrint=false")
                if (cfg.apiKey.isNotBlank()) {
                    append("&key=").append(cfg.apiKey)
                }
            }

            val delegatedId = YouTubeWebSessionProvider.sanitizeDelegatedSessionId(cfg.delegatedSessionId)
            val visitorId = YouTubeWebSessionProvider.sanitizeVisitorData(cfg.visitorData)
            val clientVersion = cfg.clientVersionFor(clientName)
            val effectiveCfg = if (delegatedId == cfg.delegatedSessionId && visitorId == cfg.visitorData) {
                cfg
            } else {
                cfg.copy(delegatedSessionId = delegatedId, visitorData = visitorId)
            }

            val headers = buildMap {
                put("Cookie", effectiveCfg.cookieHeader)
                put("Authorization", authHeader)
                put("Origin", origin)
                put("X-Origin", origin)
                put("Referer", "$origin/")
                put("Content-Type", "application/json")
                put("User-Agent", if (clientName == "MWEB") GoogleAuthConfig.MOBILE_USER_AGENT else StreamClientHelper.UA_WEB)
                put("X-YouTube-Client-Name", clientIdHeader)
                put("X-YouTube-Client-Version", clientVersion)
                put("X-Goog-AuthUser", effectiveCfg.sessionIndex.filter { it.isDigit() }.ifBlank { "0" })
                put("X-Youtube-Bootstrap-Logged-In", "true")
                delegatedId?.let { put("X-Goog-PageId", it) }
                visitorId?.let { put("X-Goog-Visitor-Id", it) }
            }

            val resp = try {
                transport.postJson(url, headers, bodyBuilder(effectiveCfg))
            } catch (_: IOException) {
                return Result.failure(AccountTransientNetworkException())
            } catch (e: Exception) {
                return Result.failure(e)
            }

            val err = YouTubeAccountParsers.mapHttpErrorOrBodyError(resp.code, resp.body)
            if (err == null) {
                return Result.success(resp.body)
            }
            if (err is AccountAuthRequiredException && attempt == 0) {
                // Force refresh ytcfg once in case cookies updated after WebView login
                cfg = sessionProvider.getOrFetchSessionConfig(forceRefresh = true).getOrElse {
                    return Result.failure(err)
                }
            } else if (
                attempt == 0 &&
                isInvalidArgumentError(resp.code, resp.body) &&
                (delegatedId != null || visitorId != null)
            ) {
                // Retry once without optional Brand Account / visitor headers if YouTube rejected them
                cfg = effectiveCfg.copy(delegatedSessionId = null, visitorData = null)
            } else {
                return Result.failure(err)
            }
        }
        return Result.failure(AccountAuthRequiredException())
    }

    private fun isInvalidArgumentError(httpCode: Int, rawBody: String): Boolean {
        if (httpCode != 400 && !rawBody.contains("INVALID_ARGUMENT", ignoreCase = true)) {
            return false
        }
        return rawBody.contains("INVALID_ARGUMENT", ignoreCase = true) ||
            rawBody.contains("invalid argument", ignoreCase = true)
    }

    private fun buildContextJson(
        cfg: YouTubeWebSessionConfig,
        clientName: String,
        countryCode: String,
        languageCode: String
    ): JsonObject {
        val hl = languageCode.ifBlank { "az" }.lowercase(Locale.US)
        val gl = countryCode.ifBlank { "AZ" }.uppercase(Locale.US)
        val safeVisitorData = YouTubeWebSessionProvider.sanitizeVisitorData(cfg.visitorData)
        val safeDelegatedId = YouTubeWebSessionProvider.sanitizeDelegatedSessionId(cfg.delegatedSessionId)
        val clientVersion = cfg.clientVersionFor(clientName)
        return buildJsonObject {
            putJsonObject("client") {
                put("clientName", clientName)
                put("clientVersion", clientVersion)
                put("hl", hl)
                put("gl", gl)
                safeVisitorData?.let { put("visitorData", it) }
            }
            putJsonObject("user") {
                put("lockedSafetyMode", false)
                safeDelegatedId?.let { put("onBehalfOfUser", it) }
            }
        }
    }

    companion object {
        const val ORIGIN_WEB = "https://www.youtube.com"
        const val ORIGIN_MWEB = "https://m.youtube.com"
        const val MWEB_SUBSCRIPTIONS_URL = "https://m.youtube.com/feed/subscriptions"

        private val VIDEO_ID_REGEX = Regex("""^[a-zA-Z0-9_-]{11}$""")
        private val QUERY_VIDEO_ID_REGEX = Regex("""[?&]v=([a-zA-Z0-9_-]{11})""")
        private val PATH_VIDEO_ID_REGEX = Regex("""/(?:shorts|live|embed|v)/([a-zA-Z0-9_-]{11})""")
        private val SHORT_VIDEO_ID_REGEX = Regex("""youtu\.be/([a-zA-Z0-9_-]{11})""")

        fun extractValidVideoId(raw: String): String? {
            val trimmed = raw.trim()
            if (trimmed.isBlank()) return null
            if (VIDEO_ID_REGEX.matches(trimmed)) return trimmed
            QUERY_VIDEO_ID_REGEX.find(trimmed)?.groupValues?.getOrNull(1)?.let { return it }
            PATH_VIDEO_ID_REGEX.find(trimmed)?.groupValues?.getOrNull(1)?.let { return it }
            SHORT_VIDEO_ID_REGEX.find(trimmed)?.groupValues?.getOrNull(1)?.let { return it }
            return null
        }

        fun normalizePlaylistId(raw: String): String {
            return raw.trim().removePrefix("VL")
        }
    }
}
