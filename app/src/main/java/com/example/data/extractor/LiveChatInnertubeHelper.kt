package com.example.data.extractor

import android.util.Log
import com.example.account.YouTubeWebSessionProvider
import com.example.data.model.LiveChatAvailability
import com.example.data.model.LiveChatMessage
import com.example.data.model.LiveChatMode
import com.example.data.model.LiveChatPageResult
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.longOrNull
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonObject
import org.schabi.newpipe.extractor.NewPipe
import org.schabi.newpipe.extractor.downloader.Request
import java.util.Locale

object LiveChatInnertubeHelper {

    private const val TAG = "YouTubeGoLiveChat"
    private const val WEB_VERSION = "2.20260401.01.00"
    private val json = Json { ignoreUnknownKeys = true }

    suspend fun discoverLiveChat(
        videoId: String,
        countryCode: String = "AZ",
        languageCode: String = "az",
        authSessionProvider: YouTubeWebSessionProvider? = null
    ): LiveChatAvailability = withContext(Dispatchers.IO) {
        val cleanId = videoId.trim()
        if (cleanId.isBlank()) return@withContext LiveChatAvailability()

        val body = buildJsonObject {
            putJsonObject("context") {
                putJsonObject("client") {
                    put("clientName", "WEB")
                    put("clientVersion", WEB_VERSION)
                    put("hl", languageCode.ifBlank { "az" }.lowercase(Locale.US))
                    put("gl", countryCode.ifBlank { "AZ" }.uppercase(Locale.US))
                }
            }
            put("videoId", cleanId)
        }.toString()

        val raw = postInnertubeJson(
            endpointUrl = "https://www.youtube.com/youtubei/v1/next?prettyPrint=false",
            jsonBody = body,
            authSessionProvider = authSessionProvider
        ) ?: return@withContext LiveChatAvailability()

        parseAvailabilityFromNextResponse(raw)
    }

    internal fun parseAvailabilityFromNextResponse(rawJson: String): LiveChatAvailability {
        return runCatching {
            val root = json.parseToJsonElement(rawJson).jsonObject
            val liveChatRenderer = root["contents"]?.jsonObject
                ?.get("twoColumnWatchNextResults")?.jsonObject
                ?.get("conversationBar")?.jsonObject
                ?.get("liveChatRenderer")?.jsonObject
                ?: findFirstObjectByKey(root, "liveChatRenderer")
                ?: return@runCatching LiveChatAvailability()

            val isReplay = liveChatRenderer["isReplay"]?.jsonPrimitive?.booleanOrNull == true
            val initialContinuation = extractContinuationFromArray(
                liveChatRenderer["continuations"]?.jsonArray
            )
            val (topCont, allCont) = extractFilterContinuations(liveChatRenderer)

            if (initialContinuation.isNullOrBlank() && topCont.isNullOrBlank() && allCont.isNullOrBlank()) {
                return@runCatching LiveChatAvailability()
            }

            LiveChatAvailability(
                mode = if (isReplay) LiveChatMode.REPLAY else LiveChatMode.ACTIVE,
                initialContinuation = initialContinuation ?: topCont ?: allCont,
                topContinuation = topCont,
                allContinuation = allCont,
                isReplay = isReplay
            )
        }.getOrElse { e ->
            Log.w(TAG, "Failed to parse live chat availability: ${e.message}")
            LiveChatAvailability()
        }
    }

    suspend fun fetchLiveChatPage(
        continuation: String,
        isReplay: Boolean,
        playerOffsetMs: Long = 0L,
        countryCode: String = "AZ",
        languageCode: String = "az",
        authSessionProvider: YouTubeWebSessionProvider? = null
    ): Result<LiveChatPageResult> = withContext(Dispatchers.IO) {
        if (continuation.isBlank()) {
            return@withContext Result.failure(IllegalArgumentException("Live chat token boşdur"))
        }

        val endpointPath = if (isReplay) {
            "live_chat/get_live_chat_replay"
        } else {
            "live_chat/get_live_chat"
        }
        val body = buildJsonObject {
            putJsonObject("context") {
                putJsonObject("client") {
                    put("clientName", "WEB")
                    put("clientVersion", WEB_VERSION)
                    put("hl", languageCode.ifBlank { "az" }.lowercase(Locale.US))
                    put("gl", countryCode.ifBlank { "AZ" }.uppercase(Locale.US))
                }
            }
            put("continuation", continuation)
            if (isReplay && playerOffsetMs > 0L) {
                putJsonObject("currentPlayerState") {
                    put("playerOffsetMs", playerOffsetMs.toString())
                }
            }
        }.toString()

        val raw = postInnertubeJson(
            endpointUrl = "https://www.youtube.com/youtubei/v1/$endpointPath?prettyPrint=false",
            jsonBody = body,
            authSessionProvider = authSessionProvider
        ) ?: return@withContext Result.failure(Exception("Canlı söhbət mesajları alına bilmədi."))

        runCatching {
            parseLiveChatPageResponse(raw)
        }
    }

    internal fun parseLiveChatPageResponse(rawJson: String): LiveChatPageResult {
        val root = json.parseToJsonElement(rawJson).jsonObject
        val continuationContents = root["continuationContents"]?.jsonObject
        val liveChatCont = continuationContents?.get("liveChatContinuation")?.jsonObject
            ?: return LiveChatPageResult(messages = emptyList(), isEnded = true)

        val actions = liveChatCont["actions"]?.jsonArray.orEmpty()
        val messages = mutableListOf<LiveChatMessage>()
        actions.forEach { el ->
            val actionObj = runCatching { el.jsonObject }.getOrNull() ?: return@forEach
            // Handle normal actions and replayChatItemAction wrapper
            val innerActions = actionObj["replayChatItemAction"]?.jsonObject
                ?.get("actions")?.jsonArray
            if (innerActions != null) {
                innerActions.forEach { sub ->
                    val subObj = runCatching { sub.jsonObject }.getOrNull() ?: return@forEach
                    parseActionMessage(subObj)?.let { messages.add(it) }
                }
            } else {
                parseActionMessage(actionObj)?.let { messages.add(it) }
            }
        }

        val continuationsArr = liveChatCont["continuations"]?.jsonArray
        val nextCont = extractContinuationFromArray(continuationsArr)
        val timeoutMs = extractTimeoutMs(continuationsArr)
        val (topCont, allCont) = extractFilterContinuations(liveChatCont)
        val sendParams = extractSendMessageParams(liveChatCont)

        return LiveChatPageResult(
            messages = messages.distinctBy { it.id },
            nextContinuation = nextCont,
            pollingIntervalMs = timeoutMs,
            sendMessageParams = sendParams,
            topContinuation = topCont,
            allContinuation = allCont,
            isEnded = nextCont.isNullOrBlank()
        )
    }

    private fun parseActionMessage(actionObj: JsonObject): LiveChatMessage? {
        val itemObj = actionObj["addChatItemAction"]?.jsonObject
            ?.get("item")?.jsonObject
            ?: return null

        val textRenderer = itemObj["liveChatTextMessageRenderer"]?.jsonObject
        val paidRenderer = itemObj["liveChatPaidMessageRenderer"]?.jsonObject
        val membershipRenderer = itemObj["liveChatMembershipItemRenderer"]?.jsonObject

        val renderer = textRenderer ?: paidRenderer ?: membershipRenderer ?: return null
        val id = renderer["id"]?.jsonPrimitive?.contentOrNull?.takeIf { it.isNotBlank() } ?: return null
        val authorName = extractTextFromElement(renderer["authorName"]).ifBlank { "İstifadəçi" }
        val authorChannelId = renderer["authorExternalChannelId"]?.jsonPrimitive?.contentOrNull.orEmpty()
        val avatarUrl = renderer["authorPhoto"]?.jsonObject
            ?.get("thumbnails")?.jsonArray
            ?.lastOrNull()?.jsonObject
            ?.get("url")?.jsonPrimitive?.contentOrNull
            .orEmpty()
            .let { if (it.startsWith("//")) "https:$it" else it }

        val messageText = when {
            textRenderer != null -> extractMessageRuns(textRenderer["message"]?.jsonObject)
            paidRenderer != null -> extractMessageRuns(paidRenderer["message"]?.jsonObject)
            membershipRenderer != null -> extractMessageRuns(membershipRenderer["headerSubtext"]?.jsonObject)
                .ifBlank { extractMessageRuns(membershipRenderer["headerPrimaryText"]?.jsonObject) }
            else -> ""
        }
        if (messageText.isBlank() && paidRenderer == null && membershipRenderer == null) return null

        val timestampText = extractTextFromElement(renderer["timestampText"])
        val timestampUsec = renderer["timestampUsec"]?.jsonPrimitive?.contentOrNull?.toLongOrNull() ?: 0L
        val timestampMs = if (timestampUsec > 0L) timestampUsec / 1000L else 0L

        var isOwner = false
        var isModerator = false
        var isMember = false
        var isVerified = false
        renderer["authorBadges"]?.jsonArray?.forEach { badgeEl ->
            val badge = runCatching {
                badgeEl.jsonObject["liveChatAuthorBadgeRenderer"]?.jsonObject
            }.getOrNull() ?: return@forEach
            val iconType = badge["icon"]?.jsonObject?.get("iconType")?.jsonPrimitive?.contentOrNull.orEmpty()
            val tooltip = badge["tooltip"]?.jsonPrimitive?.contentOrNull.orEmpty()
            when {
                iconType.equals("OWNER", ignoreCase = true) -> isOwner = true
                iconType.equals("MODERATOR", ignoreCase = true) -> isModerator = true
                iconType.equals("VERIFIED", ignoreCase = true) -> isVerified = true
                badge["customThumbnail"] != null || tooltip.contains("member", ignoreCase = true) -> isMember = true
            }
        }

        val badgeText = paidRenderer?.get("purchaseAmountText")?.let { extractTextFromElement(it) }.orEmpty()

        return LiveChatMessage(
            id = id,
            authorName = authorName,
            authorAvatarUrl = avatarUrl,
            authorChannelId = authorChannelId,
            text = messageText,
            timestampText = timestampText,
            timestampMs = timestampMs,
            isVerified = isVerified,
            isOwner = isOwner,
            isModerator = isModerator,
            isMember = isMember,
            badgeText = badgeText
        )
    }

    private fun extractMessageRuns(messageObj: JsonObject?): String {
        if (messageObj == null) return ""
        val simple = messageObj["simpleText"]?.jsonPrimitive?.contentOrNull
        if (!simple.isNullOrBlank()) return simple
        val runs = messageObj["runs"]?.jsonArray ?: return ""
        return buildString {
            runs.forEach { runEl ->
                val runObj = runEl as? JsonObject ?: return@forEach
                val text = runObj["text"]?.jsonPrimitive?.contentOrNull
                if (!text.isNullOrEmpty()) {
                    append(text)
                } else {
                    val emojiObj = runObj["emoji"]?.jsonObject
                    val shortcut = emojiObj?.get("shortcuts")?.jsonArray
                        ?.firstOrNull()?.jsonPrimitive?.contentOrNull
                    val emojiId = emojiObj?.get("emojiId")?.jsonPrimitive?.contentOrNull
                    val isCustom = emojiObj?.get("isCustomEmoji")?.jsonPrimitive?.booleanOrNull == true
                    when {
                        !isCustom && !emojiId.isNullOrBlank() -> append(emojiId)
                        !shortcut.isNullOrBlank() -> append(shortcut)
                        !emojiId.isNullOrBlank() -> append(emojiId)
                    }
                }
            }
        }.trim()
    }

    private fun extractTextFromElement(element: JsonElement?): String {
        val obj = element as? JsonObject ?: return ""
        obj["simpleText"]?.jsonPrimitive?.contentOrNull?.let { if (it.isNotBlank()) return it }
        return obj["runs"]?.jsonArray?.joinToString("") { runEl ->
            (runEl as? JsonObject)?.get("text")?.jsonPrimitive?.contentOrNull.orEmpty()
        }.orEmpty()
    }

    private fun extractContinuationFromArray(arr: JsonArray?): String? {
        if (arr == null) return null
        for (el in arr) {
            val obj = el as? JsonObject ?: continue
            val keys = listOf(
                "invalidationContinuationData",
                "timedContinuationData",
                "liveChatReplayContinuationData",
                "reloadContinuationData"
            )
            for (k in keys) {
                val tok = obj[k]?.jsonObject?.get("continuation")?.jsonPrimitive?.contentOrNull
                if (!tok.isNullOrBlank()) return tok
            }
        }
        return null
    }

    private fun extractTimeoutMs(arr: JsonArray?): Long {
        if (arr == null) return 4000L
        for (el in arr) {
            val obj = el as? JsonObject ?: continue
            val keys = listOf(
                "invalidationContinuationData",
                "timedContinuationData",
                "liveChatReplayContinuationData"
            )
            for (k in keys) {
                val ms = obj[k]?.jsonObject?.get("timeoutMs")?.jsonPrimitive?.longOrNull
                if (ms != null && ms > 0L) return ms.coerceIn(3000L, 15000L)
            }
        }
        return 4000L
    }

    private fun extractFilterContinuations(container: JsonObject): Pair<String?, String?> {
        val subItems = container["header"]?.jsonObject
            ?.get("liveChatHeaderRenderer")?.jsonObject
            ?.get("viewSelector")?.jsonObject
            ?.get("sortFilterSubMenuRenderer")?.jsonObject
            ?.get("subMenuItems")?.jsonArray
            ?: return null to null

        var topCont: String? = null
        var allCont: String? = null
        subItems.forEachIndexed { idx, el ->
            val item = el as? JsonObject ?: return@forEachIndexed
            val title = item["title"]?.jsonPrimitive?.contentOrNull.orEmpty().lowercase(Locale.US)
            val cont = item["continuation"]?.jsonObject
                ?.get("reloadContinuationData")?.jsonObject
                ?.get("continuation")?.jsonPrimitive?.contentOrNull
                ?: return@forEachIndexed

            when {
                idx == 0 || title.contains("top") || title.contains("yaxşı") || title.contains("лучш") -> {
                    if (topCont == null) topCont = cont
                }
                idx == 1 || title.contains("all") || title.contains("live") || title.contains("bütün") || title.contains("все") -> {
                    if (allCont == null) allCont = cont
                }
            }
        }
        return topCont to allCont
    }

    private fun extractSendMessageParams(liveChatCont: JsonObject): String? {
        val actionPanel = liveChatCont["actionPanel"]?.jsonObject ?: return null
        val sendEndpoint = findFirstObjectByKey(actionPanel, "sendLiveChatMessageEndpoint") ?: return null
        return sendEndpoint["params"]?.jsonPrimitive?.contentOrNull?.takeIf { it.isNotBlank() }
    }

    private fun findFirstObjectByKey(element: JsonElement, key: String): JsonObject? {
        when (element) {
            is JsonObject -> {
                val direct = element[key]
                if (direct is JsonObject) return direct
                element.values.forEach { child ->
                    findFirstObjectByKey(child, key)?.let { return it }
                }
            }
            is JsonArray -> {
                element.forEach { child ->
                    findFirstObjectByKey(child, key)?.let { return it }
                }
            }
            else -> Unit
        }
        return null
    }

    private suspend fun postInnertubeJson(
        endpointUrl: String,
        jsonBody: String,
        authSessionProvider: YouTubeWebSessionProvider?
    ): String? {
        return runCatching {
            val baseHeaders = mutableMapOf<String, List<String>>(
                "Content-Type" to listOf("application/json"),
                "User-Agent" to listOf(StreamClientHelper.UA_WEB),
                "Origin" to listOf("https://www.youtube.com"),
                "Referer" to listOf("https://www.youtube.com/"),
                "X-YouTube-Client-Name" to listOf("1"),
                "X-YouTube-Client-Version" to listOf(WEB_VERSION)
            )
            if (authSessionProvider?.hasAuthenticatedWebSession() == true) {
                val cookieHeader = authSessionProvider.getCurrentCookieHeader()
                val sapisidAuth = authSessionProvider.buildAuthorizationHeader("https://www.youtube.com")
                if (cookieHeader.isNotBlank() && !sapisidAuth.isNullOrBlank()) {
                    baseHeaders["Cookie"] = listOf(cookieHeader)
                    baseHeaders["Authorization"] = listOf(sapisidAuth)
                    baseHeaders["X-Origin"] = listOf("https://www.youtube.com")
                    baseHeaders["X-Youtube-Bootstrap-Logged-In"] = listOf("true")
                }
            }
            val request = Request.Builder()
                .httpMethod("POST")
                .url(endpointUrl)
                .headers(baseHeaders)
                .dataToSend(jsonBody.toByteArray(Charsets.UTF_8))
                .build()
            val response = NewPipe.getDownloader().execute(request)
            if (response.responseCode() in 200..299) {
                response.responseBody()
            } else {
                Log.w(TAG, "InnerTube live chat HTTP ${response.responseCode()} for $endpointUrl")
                null
            }
        }.getOrElse { e ->
            Log.w(TAG, "InnerTube live chat request failed: ${e.message}")
            null
        }
    }
}
