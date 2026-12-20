package com.example.data.extractor

import android.util.Log
import com.example.data.model.AzFormatters
import com.example.data.model.CommentModel
import com.example.data.model.CommentTextParser
import com.example.data.model.CommentTopicModel
import com.example.data.model.PagedCommentsResult
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.longOrNull
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonObject
import org.schabi.newpipe.extractor.NewPipe
import org.schabi.newpipe.extractor.downloader.Request
import java.util.Locale

object CommentsInnertubeHelper {

    private const val TAG = "YouTubeGoComments"
    private const val WEB_VERSION = "2.20260401.01.00"
    private const val ANDROID_VERSION = "20.10.38"
    private const val PREFIX_ANDROID = "IT_ANDR::"
    private const val PREFIX_WEB = "IT_WEB::"

    private val json = Json { ignoreUnknownKeys = true }

    enum class ClientType {
        ANDROID,
        WEB
    }

    private data class EntityLookup(
        val commentsByKey: Map<String, JsonObject>,
        val toolbarByKey: Map<String, JsonObject>,
        val surfaceByKey: Map<String, JsonObject>
    )

    internal data class SortAndFilterDiscovery(
        val topContinuation: String? = null,
        val newestContinuation: String? = null,
        val timedContinuation: String? = null,
        val topicsContinuation: String? = null,
        val topics: List<CommentTopicModel> = emptyList(),
        val totalCommentCount: Long = -1L,
        val commentsDisabled: Boolean = false,
        val initialContinuation: String? = null
    )

    suspend fun fetchCommentsMetadataAndInitial(
        videoId: String,
        countryCode: String = "AZ",
        languageCode: String = "az",
        authSessionProvider: com.example.account.YouTubeWebSessionProvider? = null
    ): Result<PagedCommentsResult> = withContext(Dispatchers.IO) {
        if (videoId.isBlank()) {
            return@withContext Result.failure(IllegalArgumentException("Video ID boşdur"))
        }
        try {
            val isAuth = authSessionProvider?.hasAuthenticatedWebSession() == true
            // 1. Try ANDROID client first (exposes Comment Topics & Timed Comments)
            val androidNextRaw = postNextWithClient(
                client = ClientType.ANDROID,
                countryCode = countryCode,
                languageCode = languageCode,
                videoId = videoId,
                continuation = null,
                authSessionProvider = null
            )
            val androidResult = androidNextRaw?.let {
                processInitialNextResponse(
                    rawJson = it,
                    client = ClientType.ANDROID,
                    countryCode = countryCode,
                    languageCode = languageCode,
                    authSessionProvider = authSessionProvider
                )
            }

            // 2. Fetch WEB (authenticated if signed in so createCommentParams, createReplyParams, deleteActionParams are returned)
            val webNeeded = isAuth || androidResult == null ||
                (!androidResult.commentsDisabled && !androidResult.hasTopicsFilter && !androidResult.hasTimedFilter)

            val webResult = if (webNeeded) {
                val webNextRaw = postNextWithClient(
                    client = ClientType.WEB,
                    countryCode = countryCode,
                    languageCode = languageCode,
                    videoId = videoId,
                    continuation = null,
                    authSessionProvider = authSessionProvider
                )
                webNextRaw?.let {
                    processInitialNextResponse(
                        rawJson = it,
                        client = ClientType.WEB,
                        countryCode = countryCode,
                        languageCode = languageCode,
                        authSessionProvider = authSessionProvider
                    )
                }
            } else null

            val merged = mergeInitialResults(primary = androidResult, secondary = webResult, preferSecondaryComments = isAuth)
            if (merged != null) {
                Result.success(merged)
            } else {
                Result.failure(Exception("Şərhlər məlumatı əldə edilə bilmədi."))
            }
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun fetchCommentsByContinuation(
        continuationToken: String,
        countryCode: String = "AZ",
        languageCode: String = "az",
        markAsTimed: Boolean = false,
        authSessionProvider: com.example.account.YouTubeWebSessionProvider? = null
    ): Result<PagedCommentsResult> = withContext(Dispatchers.IO) {
        if (continuationToken.isBlank()) {
            return@withContext Result.success(PagedCommentsResult(emptyList(), null, false))
        }
        try {
            val (client, rawToken) = unwrapToken(continuationToken)
            val rawJson = postNextWithClient(
                client = client,
                countryCode = countryCode,
                languageCode = languageCode,
                videoId = null,
                continuation = rawToken,
                authSessionProvider = if (client == ClientType.WEB) authSessionProvider else null
            ) ?: return@withContext Result.failure(Exception("Şərh səhifəsi yüklənə bilmədi."))

            val parsed = parseContinuationResponse(
                rawJson = rawJson,
                client = client,
                markAsTimed = markAsTimed
            )
            Result.success(parsed)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    private fun processInitialNextResponse(
        rawJson: String,
        client: ClientType,
        countryCode: String,
        languageCode: String,
        authSessionProvider: com.example.account.YouTubeWebSessionProvider? = null
    ): PagedCommentsResult? {
        val discovery = parseNextCommentsMetadata(rawJson, client)
        if (discovery.commentsDisabled) {
            return PagedCommentsResult(
                comments = emptyList(),
                nextPage = null,
                hasMore = false,
                commentsDisabled = true,
                totalCommentCount = discovery.totalCommentCount
            )
        }

        val initialToken = discovery.topContinuation ?: discovery.initialContinuation
        var initialPage: PagedCommentsResult? = null
        if (!initialToken.isNullOrBlank()) {
            val (_, rawInitialTok) = unwrapToken(initialToken)
            val contJson = postNextWithClient(
                client = client,
                countryCode = countryCode,
                languageCode = languageCode,
                videoId = null,
                continuation = rawInitialTok,
                authSessionProvider = if (client == ClientType.WEB) authSessionProvider else null
            )
            if (!contJson.isNullOrBlank()) {
                initialPage = parseContinuationResponse(contJson, client, markAsTimed = false)
            }
        }

        // Collect Topics from discovery and from initial continuation header (if any)
        var collectedTopics = (discovery.topics + initialPage?.topics.orEmpty())
            .filter { it.title.isNotBlank() && it.continuationToken.isNotBlank() }
            .distinctBy { it.title.lowercase(Locale.ROOT) }

        val topicsCont = discovery.topicsContinuation ?: initialPage?.topicsContinuation
        if (collectedTopics.isEmpty() && !topicsCont.isNullOrBlank()) {
            val (_, rawTopicsTok) = unwrapToken(topicsCont)
            val topicsJson = postNextWithClient(
                client = client,
                countryCode = countryCode,
                languageCode = languageCode,
                videoId = null,
                continuation = rawTopicsTok,
                authSessionProvider = if (client == ClientType.WEB) authSessionProvider else null
            )
            if (!topicsJson.isNullOrBlank()) {
                val parsedTopicsPage = parseContinuationResponse(topicsJson, client, markAsTimed = false)
                collectedTopics = parsedTopicsPage.topics
                    .filter { it.title.isNotBlank() && it.continuationToken.isNotBlank() }
                    .distinctBy { it.title.lowercase(Locale.ROOT) }
            }
        }

        val topCont = discovery.topContinuation ?: initialPage?.topContinuation
        val newestCont = discovery.newestContinuation ?: initialPage?.newestContinuation
        val timedCont = discovery.timedContinuation ?: initialPage?.timedContinuation
        val finalDisabled = discovery.commentsDisabled || (initialPage?.commentsDisabled == true)

        if (initialPage == null && topCont == null && newestCont == null && timedCont == null && collectedTopics.isEmpty()) {
            return null
        }

        return PagedCommentsResult(
            comments = initialPage?.comments.orEmpty(),
            nextPage = null,
            hasMore = initialPage?.hasMore == true,
            commentsDisabled = finalDisabled,
            nextPageToken = initialPage?.nextPageToken,
            totalCommentCount = discovery.totalCommentCount.takeIf { it >= 0L }
                ?: initialPage?.totalCommentCount ?: -1L,
            topContinuation = topCont,
            newestContinuation = newestCont,
            timedContinuation = timedCont,
            topicsContinuation = topicsCont,
            topics = collectedTopics,
            hasTopicsFilter = collectedTopics.isNotEmpty(),
            hasTimedFilter = !timedCont.isNullOrBlank(),
            createCommentParams = initialPage?.createCommentParams ?: extractCreateCommentParamsFromJson(rawJson)
        )
    }

    private fun mergeInitialResults(
        primary: PagedCommentsResult?,
        secondary: PagedCommentsResult?,
        preferSecondaryComments: Boolean = false
    ): PagedCommentsResult? {
        if (primary == null) return secondary
        if (secondary == null) return primary
        if (primary.commentsDisabled && secondary.commentsDisabled) return primary

        val mergedTopics = if (primary.topics.isNotEmpty()) primary.topics else secondary.topics
        val mergedTimedCont = primary.timedContinuation ?: secondary.timedContinuation
        val mergedNewestCont = primary.newestContinuation ?: secondary.newestContinuation
        val mergedTopCont = primary.topContinuation ?: secondary.topContinuation
        val mergedCreateParams = secondary.createCommentParams ?: primary.createCommentParams
        val primaryHasComments = primary.comments.isNotEmpty()
        val chosenBase = if (preferSecondaryComments && secondary.comments.isNotEmpty()) {
            secondary
        } else if (primaryHasComments || secondary.comments.isEmpty()) {
            primary
        } else {
            secondary
        }

        return chosenBase.copy(
            totalCommentCount = primary.totalCommentCount.takeIf { it >= 0L }
                ?: secondary.totalCommentCount,
            topContinuation = mergedTopCont,
            newestContinuation = mergedNewestCont,
            timedContinuation = mergedTimedCont,
            topicsContinuation = primary.topicsContinuation ?: secondary.topicsContinuation,
            topics = mergedTopics,
            hasTopicsFilter = mergedTopics.isNotEmpty(),
            hasTimedFilter = !mergedTimedCont.isNullOrBlank(),
            createCommentParams = mergedCreateParams
        )
    }

    internal fun parseNextCommentsMetadata(
        rawJson: String,
        client: ClientType = ClientType.WEB
    ): SortAndFilterDiscovery {
        val root = runCatching { json.parseToJsonElement(rawJson).jsonObject }.getOrNull()
            ?: return SortAndFilterDiscovery()

        var commentsPanel: JsonObject? = null
        val extraTopicPanels = mutableListOf<JsonObject>()

        val panels = root["engagementPanels"]?.jsonArray.orEmpty()
        for (el in panels) {
            val renderer = el.jsonObject["engagementPanelSectionListRenderer"]?.jsonObject ?: continue
            val panelId = renderer["panelIdentifier"]?.jsonPrimitive?.contentOrNull.orEmpty()
            if (panelId.contains("comment-topics", ignoreCase = true) ||
                panelId.contains("comments-topics", ignoreCase = true)
            ) {
                extraTopicPanels.add(renderer)
            } else if (panelId.contains("comments", ignoreCase = true) ||
                panelId.contains("comment-item-section", ignoreCase = true)
            ) {
                if (commentsPanel == null) commentsPanel = renderer
            }
        }

        val disabledPanelPresent = panels.any { el ->
            val renderer = el.jsonObject["engagementPanelSectionListRenderer"]?.jsonObject ?: return@any false
            val panelId = renderer["panelIdentifier"]?.jsonPrimitive?.contentOrNull.orEmpty()
            panelId.contains("comment", ignoreCase = true) &&
                renderer["content"]?.jsonObject?.get("disabledEngagementPanelSectionRenderer") != null
        }

        val panelText = commentsPanel?.toString().orEmpty()
        val disabledByMessage = panelText.contains("Comments are turned off", ignoreCase = true) ||
            panelText.contains("Şərhlər deaktiv edilib", ignoreCase = true)

        var totalCount = -1L
        var topCont: String? = null
        var newestCont: String? = null
        var timedCont: String? = null
        var topicsCont: String? = null
        var initialCont: String? = null
        val topics = mutableListOf<CommentTopicModel>()

        if (commentsPanel != null) {
            val header = commentsPanel["header"]?.jsonObject
                ?.get("engagementPanelTitleHeaderRenderer")?.jsonObject
            val countRaw = readText(header?.get("contextualInfo")?.jsonObject).orEmpty()
            totalCount = parseCompactOrExactCount(countRaw)

            // Parse sortFilterSubMenuRenderer if exposed in panel header
            header?.get("menu")?.jsonObject
                ?.get("sortFilterSubMenuRenderer")?.jsonObject
                ?.get("subMenuItems")?.jsonArray?.forEach { itemEl ->
                    val item = itemEl.jsonObject
                    val title = item["title"]?.jsonPrimitive?.contentOrNull.orEmpty()
                    val tok = extractContinuationTokenFromNode(item)
                    if (!tok.isNullOrBlank()) {
                        val wrapped = wrapToken(client, tok)
                        classifySortLabel(
                            label = title,
                            iconType = "",
                            token = wrapped,
                            onTop = { if (topCont == null) topCont = it },
                            onNewest = { if (newestCont == null) newestCont = it },
                            onTimed = { if (timedCont == null) timedCont = it },
                            onTopics = { if (topicsCont == null) topicsCont = it }
                        )
                    }
                }

            // Parse chipCloudRenderer if exposed in panel header or subheader
            collectChipsFromSubtree(commentsPanel) { chip ->
                val label = extractChipLabel(chip)
                val iconType = extractChipIconType(chip)
                val tok = extractContinuationTokenFromNode(chip)
                if (!tok.isNullOrBlank()) {
                    val wrapped = wrapToken(client, tok)
                    classifySortLabel(
                        label = label,
                        iconType = iconType,
                        token = wrapped,
                        onTop = { if (topCont == null) topCont = it },
                        onNewest = { if (newestCont == null) newestCont = it },
                        onTimed = { if (timedCont == null) timedCont = it },
                        onTopics = { if (topicsCont == null) topicsCont = it }
                    )
                }
            }

            // Extract topics embedded directly in comments panel
            extractTopicsFromSubtree(commentsPanel, client, topics)

            // Extract initial continuation token from comments sectionListRenderer
            val sectionContents = commentsPanel["content"]?.jsonObject
                ?.get("sectionListRenderer")?.jsonObject
                ?.get("contents")?.jsonArray.orEmpty()
            for (secEl in sectionContents) {
                val itemSection = secEl.jsonObject["itemSectionRenderer"]?.jsonObject ?: continue
                val secId = itemSection["sectionIdentifier"]?.jsonPrimitive?.contentOrNull.orEmpty()
                if (secId.contains("comment", ignoreCase = true) || initialCont == null) {
                    val tok = extractDirectContinuationToken(itemSection["contents"]?.jsonArray)
                        ?: extractContinuationTokenFromNode(itemSection["continuations"])
                    if (!tok.isNullOrBlank()) {
                        initialCont = wrapToken(client, tok)
                    }
                }
            }
            if (initialCont == null) {
                extractDirectContinuationToken(sectionContents)?.let {
                    initialCont = wrapToken(client, it)
                }
            }
        }

        // Also check dedicated topic panels in engagementPanels
        extraTopicPanels.forEach { panel ->
            extractTopicsFromSubtree(panel, client, topics)
            if (topics.isEmpty() && topicsCont == null) {
                extractDirectContinuationToken(
                    panel["content"]?.jsonObject?.get("sectionListRenderer")?.jsonObject?.get("contents")?.jsonArray
                )?.let { tok ->
                    topicsCont = wrapToken(client, tok)
                }
            }
        }

        return SortAndFilterDiscovery(
            topContinuation = topCont,
            newestContinuation = newestCont,
            timedContinuation = timedCont,
            topicsContinuation = topicsCont,
            topics = topics.distinctBy { it.title.lowercase(Locale.ROOT) },
            totalCommentCount = totalCount,
            commentsDisabled = disabledPanelPresent || disabledByMessage,
            initialContinuation = initialCont
        )
    }

    internal fun parseContinuationResponse(
        rawJson: String,
        client: ClientType = ClientType.WEB,
        markAsTimed: Boolean = false
    ): PagedCommentsResult {
        val root = runCatching { json.parseToJsonElement(rawJson).jsonObject }.getOrNull()
            ?: return PagedCommentsResult(emptyList(), null, false)

        val entities = buildEntityLookup(root)
        val comments = mutableListOf<CommentModel>()
        val topics = mutableListOf<CommentTopicModel>()

        var topCont: String? = null
        var newestCont: String? = null
        var timedCont: String? = null
        var topicsCont: String? = null
        var nextCont: String? = null
        var totalCount = -1L
        var commentsDisabled = false
        var createCommentParams: String? = null

        val endpoints = root["onResponseReceivedEndpoints"]?.jsonArray.orEmpty()
        for (epEl in endpoints) {
            val ep = epEl.jsonObject
            val reloadItems = ep["reloadContinuationItemsCommand"]?.jsonObject
                ?.get("continuationItems")?.jsonArray
            val appendItems = ep["appendContinuationItemsAction"]?.jsonObject
                ?.get("continuationItems")?.jsonArray

            listOfNotNull(reloadItems, appendItems).forEach { itemsArray ->
                for (itemEl in itemsArray) {
                    val itemObj = itemEl.jsonObject

                    // 1. Header inside comments reload
                    itemObj["commentsHeaderRenderer"]?.jsonObject?.let { hdr ->
                        if (createCommentParams == null) {
                            createCommentParams = extractCreateCommentParamsFromElement(hdr)
                        }
                        val countRaw = readText(hdr["countText"]?.jsonObject)
                            ?: readText(hdr["commentsCount"]?.jsonObject)
                            ?: ""
                        val parsedCount = parseCompactOrExactCount(countRaw)
                        if (parsedCount >= 0L) totalCount = parsedCount

                        hdr["sortMenu"]?.jsonObject
                            ?.get("sortFilterSubMenuRenderer")?.jsonObject
                            ?.get("subMenuItems")?.jsonArray?.forEach { subEl ->
                                val sub = subEl.jsonObject
                                val title = sub["title"]?.jsonPrimitive?.contentOrNull.orEmpty()
                                val tok = extractContinuationTokenFromNode(sub)
                                if (!tok.isNullOrBlank()) {
                                    val wrapped = wrapToken(client, tok)
                                    classifySortLabel(
                                        label = title,
                                        iconType = "",
                                        token = wrapped,
                                        onTop = { if (topCont == null) topCont = it },
                                        onNewest = { if (newestCont == null) newestCont = it },
                                        onTimed = { if (timedCont == null) timedCont = it },
                                        onTopics = { if (topicsCont == null) topicsCont = it }
                                    )
                                }
                            }

                        collectChipsFromSubtree(hdr) { chip ->
                            val label = extractChipLabel(chip)
                            val iconType = extractChipIconType(chip)
                            val tok = extractContinuationTokenFromNode(chip)
                            if (!tok.isNullOrBlank()) {
                                val wrapped = wrapToken(client, tok)
                                classifySortLabel(
                                    label = label,
                                    iconType = iconType,
                                    token = wrapped,
                                    onTop = { if (topCont == null) topCont = it },
                                    onNewest = { if (newestCont == null) newestCont = it },
                                    onTimed = { if (timedCont == null) timedCont = it },
                                    onTopics = { if (topicsCont == null) topicsCont = it }
                                )
                            }
                        }

                        extractTopicsFromSubtree(hdr, client, topics)
                    }

                    // 2. Topics container or chip cloud items
                    extractTopicsFromSubtree(itemObj, client, topics)

                    // 3. Comment Thread Renderer (top-level comment + inline replies/continuation)
                    itemObj["commentThreadRenderer"]?.jsonObject?.let { thread ->
                        parseCommentThreadRenderer(
                            thread = thread,
                            entities = entities,
                            client = client,
                            markAsTimed = markAsTimed
                        )?.let { comments.add(it) }
                    }

                    // 4. Direct Comment ViewModel / CommentRenderer (used in Replies continuations)
                    if (itemObj["commentThreadRenderer"] == null) {
                        val directVm = itemObj["commentViewModel"]?.jsonObject
                        val directRenderer = itemObj["commentRenderer"]?.jsonObject
                        when {
                            directVm != null -> parseCommentViewModel(
                                vm = directVm,
                                entities = entities,
                                isPinned = false,
                                markAsTimed = markAsTimed
                            )?.let { comments.add(it) }
                            directRenderer != null -> parseLegacyCommentRenderer(
                                cr = directRenderer,
                                markAsTimed = markAsTimed
                            )?.let { comments.add(it) }
                        }
                    }

                    // 5. Empty / disabled message
                    itemObj["messageRenderer"]?.jsonObject?.let { msg ->
                        val msgText = readText(msg["text"]?.jsonObject).orEmpty()
                        if (msgText.contains("turned off", ignoreCase = true) ||
                            msgText.contains("deaktiv", ignoreCase = true)
                        ) {
                            commentsDisabled = true
                        }
                    }

                    // 6. Top-level pagination continuationItemRenderer (not nested inside replies)
                    itemObj["continuationItemRenderer"]?.jsonObject?.let { contRenderer ->
                        val tok = extractContinuationTokenFromNode(contRenderer)
                        if (!tok.isNullOrBlank()) {
                            nextCont = wrapToken(client, tok)
                        }
                    }
                }
            }
        }

        // Also scan continuationContents / frameworkUpdates mutations fallback if endpoints didn't list topics
        if (topics.isEmpty()) {
            extractTopicsFromSubtree(root["continuationContents"] ?: root, client, topics)
        }

        val cleanTopics = topics
            .filter { it.title.isNotBlank() && it.continuationToken.isNotBlank() }
            .distinctBy { it.title.lowercase(Locale.ROOT) }

        if (createCommentParams == null) {
            createCommentParams = extractCreateCommentParamsFromElement(root)
        }

        return PagedCommentsResult(
            comments = comments.distinctBy { it.id },
            nextPage = null,
            hasMore = !nextCont.isNullOrBlank(),
            commentsDisabled = commentsDisabled,
            nextPageToken = nextCont,
            totalCommentCount = totalCount,
            topContinuation = topCont,
            newestContinuation = newestCont,
            timedContinuation = timedCont,
            topicsContinuation = topicsCont,
            topics = cleanTopics,
            hasTopicsFilter = cleanTopics.isNotEmpty() || !topicsCont.isNullOrBlank(),
            hasTimedFilter = !timedCont.isNullOrBlank(),
            createCommentParams = createCommentParams
        )
    }

    private fun parseCommentThreadRenderer(
        thread: JsonObject,
        entities: EntityLookup,
        client: ClientType,
        markAsTimed: Boolean
    ): CommentModel? {
        val renderingPriority = thread["renderingPriority"]?.jsonPrimitive?.contentOrNull.orEmpty()
        val isPinnedPriority = renderingPriority.contains("PINNED", ignoreCase = true)

        val commentNode = thread["comment"]?.jsonObject
        val vm = thread["commentViewModel"]?.jsonObject?.get("commentViewModel")?.jsonObject
            ?: thread["commentViewModel"]?.jsonObject
            ?: commentNode?.get("commentViewModel")?.jsonObject
        val legacy = commentNode?.get("commentRenderer")?.jsonObject

        var topComment = when {
            vm != null -> parseCommentViewModel(
                vm = vm,
                entities = entities,
                isPinned = isPinnedPriority,
                markAsTimed = markAsTimed
            )
            legacy != null -> parseLegacyCommentRenderer(
                cr = legacy,
                isPinnedOverride = isPinnedPriority,
                markAsTimed = markAsTimed
            )
            else -> null
        } ?: return null

        // Check thread-level timed comment cues if any
        if (!topComment.isTimedComment) {
            val threadTimedSec = extractTimedSecondsFromObject(thread)
            if (threadTimedSec != null) {
                topComment = topComment.copy(
                    isTimedComment = true,
                    timedTimestampSeconds = threadTimedSec,
                    timedTimestampText = AzFormatters.formatDuration(threadTimedSec, false)
                )
            }
        }

        // Parse replies (inline preview + continuation token)
        val repliesRenderer = thread["replies"]?.jsonObject
            ?.get("commentRepliesRenderer")?.jsonObject

        if (repliesRenderer != null) {
            val inlineReplies = mutableListOf<CommentModel>()
            repliesRenderer["contents"]?.jsonArray.orEmpty().forEach { repEl ->
                val repObj = repEl.jsonObject
                repObj["commentViewModel"]?.jsonObject?.let { repVm ->
                    parseCommentViewModel(repVm, entities, isPinned = false, markAsTimed = false)
                        ?.let { inlineReplies.add(it) }
                }
                repObj["commentRenderer"]?.jsonObject?.let { repCr ->
                    parseLegacyCommentRenderer(repCr, markAsTimed = false)
                        ?.let { inlineReplies.add(it) }
                }
                // Continuation inside replies contents
            }

            val repCont = extractRepliesContinuation(repliesRenderer)?.let { wrapToken(client, it) }
            val subThreadsCount = repliesRenderer["subThreads"]?.jsonArray?.size ?: 0
            val inferredReplyCount = maxOf(
                topComment.replyCount,
                inlineReplies.size,
                subThreadsCount
            )
            topComment = topComment.copy(
                replyCount = inferredReplyCount,
                replies = inlineReplies.distinctBy { it.id },
                repliesContinuation = repCont
            )
        }

        return topComment
    }

    private fun parseCommentViewModel(
        vm: JsonObject,
        entities: EntityLookup,
        isPinned: Boolean,
        markAsTimed: Boolean
    ): CommentModel? {
        val actualVm = vm["commentViewModel"]?.jsonObject ?: vm
        val commentKey = actualVm["commentKey"]?.jsonPrimitive?.contentOrNull
        val commentIdHint = actualVm["commentId"]?.jsonPrimitive?.contentOrNull
        val payload = commentKey?.let { entities.commentsByKey[it] }
            ?: commentIdHint?.let { entities.commentsByKey[it] }
            ?: return null

        val props = payload["properties"]?.jsonObject
        val authorObj = payload["author"]?.jsonObject
        val toolbar = payload["toolbar"]?.jsonObject

        val cid = props?.get("commentId")?.jsonPrimitive?.contentOrNull
            ?: commentIdHint
            ?: return null
        val text = props?.get("content")?.jsonObject?.get("content")?.jsonPrimitive?.contentOrNull.orEmpty()
        val rawPublished = props?.get("publishedTime")?.jsonPrimitive?.contentOrNull.orEmpty()
        val isEdited = isEditedTimeText(rawPublished) ||
            props?.get("isEdited")?.jsonPrimitive?.booleanOrNull == true
        val cleanedTime = stripEditedMarker(rawPublished)
        val dateText = AzFormatters.formatRelativeText(cleanedTime)

        val authorName = authorObj?.get("displayName")?.jsonPrimitive?.contentOrNull.orEmpty()
        val avatarUrl = authorObj?.get("avatarThumbnailUrl")?.jsonPrimitive?.contentOrNull.orEmpty()
        val channelId = authorObj?.get("channelId")?.jsonPrimitive?.contentOrNull.orEmpty()
        val channelUrl = if (channelId.isNotBlank()) "https://www.youtube.com/channel/$channelId" else ""
        val isVerified = authorObj?.get("isVerified")?.jsonPrimitive?.booleanOrNull == true ||
            authorObj?.get("isArtist")?.jsonPrimitive?.booleanOrNull == true

        val likes = toolbar?.get("likeCountNotliked")?.jsonPrimitive?.contentOrNull
            ?: toolbar?.get("likeCountLiked")?.jsonPrimitive?.contentOrNull
            ?: ""
        val cleanLikes = AzFormatters.normalizeCompactCountText(likes)
        val replyCountStr = toolbar?.get("replyCount")?.jsonPrimitive?.contentOrNull.orEmpty()
        val replyCount = parseCompactOrExactCount(replyCountStr).toInt().coerceAtLeast(0)

        val toolbarStateKey = actualVm["toolbarStateKey"]?.jsonPrimitive?.contentOrNull
        val toolbarState = toolbarStateKey?.let { entities.toolbarByKey[it] }
        val isHearted = toolbarState?.get("heartState")?.jsonPrimitive?.contentOrNull
            ?.contains("HEARTED", ignoreCase = true) == true ||
            !toolbar?.get("heartActiveTooltip")?.jsonPrimitive?.contentOrNull.isNullOrBlank() &&
            toolbarState == null && payload.toString().contains("HEARTED")

        val pinnedText = actualVm["pinnedText"]?.jsonPrimitive?.contentOrNull.orEmpty()
        val finalPinned = isPinned || pinnedText.isNotBlank()

        val surfaceKey = actualVm["commentSurfaceKey"]?.jsonPrimitive?.contentOrNull
        val surface = surfaceKey?.let { entities.surfaceByKey[it] }
        val explicitTimedSec = extractTimedSecondsFromObject(actualVm)
            ?: extractTimedSecondsFromObject(payload)
            ?: surface?.let { extractTimedSecondsFromObject(it) }

        val firstBodyTimestamp = if (markAsTimed || explicitTimedSec != null) {
            CommentTextParser.parseCommentText(text)
                .filterIsInstance<com.example.data.model.CommentTextSegment.Timestamp>()
                .firstOrNull()
        } else null

        val timedSeconds = explicitTimedSec ?: firstBodyTimestamp?.seconds
        val isTimed = markAsTimed || explicitTimedSec != null
        val timedLabel = when {
            timedSeconds != null -> AzFormatters.formatDuration(timedSeconds, false).ifBlank { "0:00" }
            else -> ""
        }

        val replyParams = extractReplyParamsFromElements(actualVm, payload, toolbar, surface)
        val deleteParams = extractDeleteActionParamsFromElements(actualVm, payload, toolbar, surface)

        return CommentModel(
            id = cid,
            authorName = authorName,
            authorAvatarUrl = avatarUrl,
            text = text,
            dateText = dateText,
            likeCountText = cleanLikes,
            replyCount = replyCount,
            isHearted = isHearted,
            isPinned = finalPinned,
            isVerified = isVerified,
            isEdited = isEdited,
            authorChannelUrl = channelUrl,
            isTimedComment = isTimed,
            timedTimestampSeconds = timedSeconds,
            timedTimestampText = timedLabel,
            isOwnComment = !deleteParams.isNullOrBlank(),
            createReplyParams = replyParams,
            deleteActionParams = deleteParams
        )
    }

    private fun parseLegacyCommentRenderer(
        cr: JsonObject,
        isPinnedOverride: Boolean = false,
        markAsTimed: Boolean = false
    ): CommentModel? {
        val cid = cr["commentId"]?.jsonPrimitive?.contentOrNull ?: return null
        val author = readText(cr["authorText"]?.jsonObject).orEmpty()
        val avatar = extractBestThumb(cr["authorThumbnail"]?.jsonObject?.get("thumbnails")?.jsonArray)
        val text = readText(cr["contentText"]?.jsonObject).orEmpty()
        val rawPublished = readText(cr["publishedTimeText"]?.jsonObject).orEmpty()
        val isEdited = isEditedTimeText(rawPublished)
        val date = AzFormatters.formatRelativeText(stripEditedMarker(rawPublished))
        val likes = AzFormatters.normalizeCompactCountText(readText(cr["voteCount"]?.jsonObject))
        val replies = cr["replyCount"]?.jsonPrimitive?.intOrNull ?: 0
        val channelId = cr["authorEndpoint"]?.jsonObject
            ?.get("browseEndpoint")?.jsonObject
            ?.get("browseId")?.jsonPrimitive?.contentOrNull.orEmpty()
        val channelUrl = if (channelId.isNotBlank()) "https://www.youtube.com/channel/$channelId" else ""
        val explicitTimedSec = extractTimedSecondsFromObject(cr)
        val firstBodyTs = if (markAsTimed || explicitTimedSec != null) {
            CommentTextParser.parseCommentText(text)
                .filterIsInstance<com.example.data.model.CommentTextSegment.Timestamp>()
                .firstOrNull()
        } else null
        val timedSeconds = explicitTimedSec ?: firstBodyTs?.seconds
        val isTimed = markAsTimed || explicitTimedSec != null
        val replyParams = extractReplyParamsFromElements(cr)
        val deleteParams = extractDeleteActionParamsFromElements(cr)

        return CommentModel(
            id = cid,
            authorName = author,
            authorAvatarUrl = avatar,
            text = text,
            dateText = date,
            likeCountText = likes,
            replyCount = replies,
            isHearted = cr["actionButtons"]?.jsonObject?.toString()?.contains("creatorHeart") == true,
            isPinned = isPinnedOverride || cr["pinnedCommentBadge"] != null,
            isVerified = cr["authorCommentBadge"] != null,
            isEdited = isEdited,
            authorChannelUrl = channelUrl,
            isTimedComment = isTimed,
            timedTimestampSeconds = timedSeconds,
            timedTimestampText = timedSeconds?.let { AzFormatters.formatDuration(it, false).ifBlank { "0:00" } }.orEmpty(),
            isOwnComment = !deleteParams.isNullOrBlank(),
            createReplyParams = replyParams,
            deleteActionParams = deleteParams
        )
    }

    private fun buildEntityLookup(root: JsonObject): EntityLookup {
        val commentsMap = mutableMapOf<String, JsonObject>()
        val toolbarMap = mutableMapOf<String, JsonObject>()
        val surfaceMap = mutableMapOf<String, JsonObject>()

        val mutations = root["frameworkUpdates"]?.jsonObject
            ?.get("entityBatchUpdate")?.jsonObject
            ?.get("mutations")?.jsonArray.orEmpty()

        for (mutEl in mutations) {
            val mut = mutEl.jsonObject
            val entityKey = mut["entityKey"]?.jsonPrimitive?.contentOrNull.orEmpty()
            val payload = mut["payload"]?.jsonObject ?: continue

            payload["commentEntityPayload"]?.jsonObject?.let { cPayload ->
                if (entityKey.isNotBlank()) commentsMap[entityKey] = cPayload
                val cid = cPayload["properties"]?.jsonObject
                    ?.get("commentId")?.jsonPrimitive?.contentOrNull
                if (!cid.isNullOrBlank()) commentsMap[cid] = cPayload
            }
            payload["engagementToolbarStateEntityPayload"]?.jsonObject?.let { tPayload ->
                if (entityKey.isNotBlank()) toolbarMap[entityKey] = tPayload
            }
            (payload["commentSurfaceEntityPayload"]?.jsonObject
                ?: payload["engagementToolbarSurfaceEntityPayload"]?.jsonObject)?.let { sPayload ->
                if (entityKey.isNotBlank()) surfaceMap[entityKey] = sPayload
            }
        }
        return EntityLookup(commentsMap, toolbarMap, surfaceMap)
    }

    private fun extractTopicsFromSubtree(
        node: JsonElement,
        client: ClientType,
        out: MutableList<CommentTopicModel>
    ) {
        when (node) {
            is JsonObject -> {
                // Variant 1: Explicit commentTopicRenderer / commentTopicsViewModel / topicCommentCardRenderer
                for (key in listOf(
                    "commentTopicRenderer",
                    "commentTopicViewModel",
                    "commentsTopicViewModel",
                    "topicCommentCardRenderer",
                    "commentTopicCardRenderer"
                )) {
                    node[key]?.jsonObject?.let { topicObj ->
                        parseTopicCardObject(topicObj, client)?.let { out.add(it) }
                    }
                }

                // Variant 2: commentTopicsViewModel / commentsTopicsRenderer holding topics array
                for (containerKey in listOf(
                    "commentTopicsViewModel",
                    "commentsTopicsRenderer",
                    "commentTopicsRenderer",
                    "topicChips"
                )) {
                    node[containerKey]?.jsonObject?.let { container ->
                        container["topics"]?.jsonArray?.forEach { tEl ->
                            (tEl as? JsonObject)?.let { tObj ->
                                parseTopicCardObject(tObj, client)?.let { out.add(it) }
                            }
                        }
                    }
                }

                // Variant 3: chipCloudRenderer explicitly marked as topics (not sort chips)
                node["chipCloudRenderer"]?.jsonObject?.let { cloud ->
                    val chips = cloud["chips"]?.jsonArray.orEmpty()
                    val looksLikeTopicCloud = chips.any { chipEl ->
                        val chip = chipEl.jsonObject["chipCloudChipRenderer"]?.jsonObject
                            ?: chipEl.jsonObject["chipViewModel"]?.jsonObject
                            ?: return@any false
                        val label = extractChipLabel(chip)
                        !isKnownSortLabel(label) && extractTopicSnippet(chip).isNotBlank()
                    }
                    if (looksLikeTopicCloud) {
                        chips.forEach { chipEl ->
                            val chip = chipEl.jsonObject["chipCloudChipRenderer"]?.jsonObject
                                ?: chipEl.jsonObject["chipViewModel"]?.jsonObject
                                ?: return@forEach
                            val label = extractChipLabel(chip)
                            val tok = extractContinuationTokenFromNode(chip)
                            if (label.isNotBlank() && !isKnownSortLabel(label) && !tok.isNullOrBlank()) {
                                out.add(
                                    CommentTopicModel(
                                        id = "topic_${label.hashCode()}",
                                        title = label,
                                        summarySnippet = extractTopicSnippet(chip),
                                        continuationToken = wrapToken(client, tok)
                                    )
                                )
                            }
                        }
                    }
                }

                node.values.forEach { child -> extractTopicsFromSubtree(child, client, out) }
            }
            is JsonArray -> node.forEach { child -> extractTopicsFromSubtree(child, client, out) }
            else -> Unit
        }
    }

    private fun parseTopicCardObject(
        obj: JsonObject,
        client: ClientType
    ): CommentTopicModel? {
        val title = readText(obj["title"]?.jsonObject)
            ?: obj["title"]?.jsonPrimitive?.contentOrNull
            ?: readText(obj["topicTitle"]?.jsonObject)
            ?: obj["topicName"]?.jsonPrimitive?.contentOrNull
            ?: readText(obj["text"]?.jsonObject)
            ?: ""
        if (title.isBlank() || isKnownSortLabel(title)) return null

        val tok = extractContinuationTokenFromNode(obj) ?: return null
        val snippet = extractTopicSnippet(obj)
        val avatar = obj["sampleComment"]?.jsonObject?.get("authorAvatarUrl")?.jsonPrimitive?.contentOrNull
            ?: obj["authorThumbnail"]?.jsonObject?.get("thumbnails")?.jsonArray?.let { extractBestThumb(it) }
            ?: obj["avatar"]?.jsonObject?.get("sources")?.jsonArray?.let { extractBestThumb(it) }
            ?: ""
        val sampleAuthor = obj["sampleComment"]?.jsonObject?.get("authorName")?.jsonPrimitive?.contentOrNull
            ?: readText(obj["authorText"]?.jsonObject)
            ?: ""
        val countText = readText(obj["commentCountText"]?.jsonObject)
            ?: obj["commentCountText"]?.jsonPrimitive?.contentOrNull
            ?: ""

        return CommentTopicModel(
            id = "topic_${title.lowercase(Locale.ROOT).hashCode()}_${tok.take(8)}",
            title = title.trim(),
            summarySnippet = snippet.trim(),
            sampleAuthorAvatarUrl = avatar,
            sampleAuthorName = sampleAuthor,
            continuationToken = wrapToken(client, tok),
            commentCountText = countText
        )
    }

    private fun extractTopicSnippet(obj: JsonObject): String {
        return readText(obj["snippet"]?.jsonObject)
            ?: obj["snippet"]?.jsonPrimitive?.contentOrNull
            ?: readText(obj["subtitle"]?.jsonObject)
            ?: obj["subtitle"]?.jsonPrimitive?.contentOrNull
            ?: readText(obj["commentSnippet"]?.jsonObject)
            ?: obj["sampleComment"]?.jsonObject?.get("text")?.jsonPrimitive?.contentOrNull
            ?: ""
    }

    private fun collectChipsFromSubtree(node: JsonElement, onChip: (JsonObject) -> Unit) {
        when (node) {
            is JsonObject -> {
                node["chipCloudChipRenderer"]?.jsonObject?.let(onChip)
                node["chipViewModel"]?.jsonObject?.let(onChip)
                node.values.forEach { collectChipsFromSubtree(it, onChip) }
            }
            is JsonArray -> node.forEach { collectChipsFromSubtree(it, onChip) }
            else -> Unit
        }
    }

    private fun extractChipLabel(chip: JsonObject): String {
        return readText(chip["text"]?.jsonObject)
            ?: chip["text"]?.jsonPrimitive?.contentOrNull
            ?: chip["button"]?.jsonObject?.get("buttonViewModel")?.jsonObject?.get("title")?.jsonPrimitive?.contentOrNull
            ?: readText(chip["title"]?.jsonObject)
            ?: chip["title"]?.jsonPrimitive?.contentOrNull
            ?: ""
    }

    private fun extractChipIconType(chip: JsonObject): String {
        return chip["icon"]?.jsonObject?.get("iconType")?.jsonPrimitive?.contentOrNull
            ?: chip["leadingImage"]?.jsonObject?.toString()
            ?: ""
    }

    private fun classifySortLabel(
        label: String,
        iconType: String,
        token: String,
        onTop: (String) -> Unit,
        onNewest: (String) -> Unit,
        onTimed: (String) -> Unit,
        onTopics: (String) -> Unit
    ) {
        val lower = label.trim().lowercase(Locale.ROOT)
        val iconLower = iconType.lowercase(Locale.ROOT)
        when {
            lower.contains("topic") || lower.contains("mövzu") || lower.contains("mövcud mövzu") ||
                lower.contains("konu") || lower.contains("темы") ||
                iconLower.contains("spark") -> onTopics(token)
            lower.contains("timed") || lower.contains("vaxtlı") || lower.contains("vaxt") ||
                lower.contains("zaman") || lower.contains("время") ||
                iconLower.contains("clock") || iconLower.contains("timer") -> onTimed(token)
            lower.contains("newest") || lower.contains("recent") || lower.contains("ən yeni") ||
                lower.contains("ən son") || lower.contains("en yeni") || lower.contains("новые") -> onNewest(token)
            lower == "top" || lower.contains("top comments") || lower.contains("yuxarı") ||
                lower.contains("populyar") || lower.contains("сначала популярные") -> onTop(token)
        }
    }

    private fun isKnownSortLabel(label: String): Boolean {
        val lower = label.trim().lowercase(Locale.ROOT)
        return lower == "top" || lower.contains("top comments") || lower.contains("yuxarı") ||
            lower.contains("newest") || lower.contains("ən yeni") || lower.contains("ən son") ||
            lower.contains("timed") || lower.contains("vaxtlı") ||
            lower == "topics" || lower == "mövzular"
    }

    private fun extractRepliesContinuation(repliesRenderer: JsonObject): String? {
        repliesRenderer["continuations"]?.jsonArray?.firstOrNull()?.jsonObject
            ?.get("nextContinuationData")?.jsonObject
            ?.get("continuation")?.jsonPrimitive?.contentOrNull
            ?.takeIf { it.isNotBlank() }?.let { return it }

        repliesRenderer["contents"]?.jsonArray?.forEach { el ->
            el.jsonObject["continuationItemRenderer"]?.jsonObject?.let { cont ->
                extractContinuationTokenFromNode(cont)?.let { return it }
            }
        }
        return extractContinuationTokenFromNode(repliesRenderer["viewReplies"])
    }

    private fun extractDirectContinuationToken(array: List<JsonElement>?): String? {
        if (array == null) return null
        for (el in array) {
            val obj = el.jsonObject
            obj["continuationItemRenderer"]?.jsonObject?.let { cont ->
                extractContinuationTokenFromNode(cont)?.let { return it }
            }
        }
        return null
    }

    private fun extractContinuationTokenFromNode(node: JsonElement?): String? {
        if (node == null) return null
        return when (node) {
            is JsonObject -> {
                node["continuationCommand"]?.jsonObject?.get("token")?.jsonPrimitive?.contentOrNull
                    ?.takeIf { it.isNotBlank() }?.let { return it }
                node["nextContinuationData"]?.jsonObject?.get("continuation")?.jsonPrimitive?.contentOrNull
                    ?.takeIf { it.isNotBlank() }?.let { return it }
                node["reloadContinuationData"]?.jsonObject?.get("continuation")?.jsonPrimitive?.contentOrNull
                    ?.takeIf { it.isNotBlank() }?.let { return it }
                for (child in node.values) {
                    extractContinuationTokenFromNode(child)?.let { return it }
                }
                null
            }
            is JsonArray -> {
                for (child in node) {
                    extractContinuationTokenFromNode(child)?.let { return it }
                }
                null
            }
            else -> null
        }
    }

    private fun extractTimedSecondsFromObject(obj: JsonObject): Long? {
        val usec = obj["timestampUsec"]?.jsonPrimitive?.longOrNull
        if (usec != null && usec >= 0L) return usec / 1_000_000L

        val ms = obj["videoTimeMs"]?.jsonPrimitive?.longOrNull
            ?: obj["timestampMs"]?.jsonPrimitive?.longOrNull
        if (ms != null && ms >= 0L) return ms / 1000L

        val sec = obj["videoTimeSeconds"]?.jsonPrimitive?.longOrNull
            ?: obj["timestampSeconds"]?.jsonPrimitive?.longOrNull
        if (sec != null && sec >= 0L) return sec

        val textBadge = readText(obj["timestampText"]?.jsonObject)
            ?: obj["timestampText"]?.jsonPrimitive?.contentOrNull
        if (!textBadge.isNullOrBlank()) {
            CommentTextParser.parseTimestampSeconds(textBadge)?.let { return it }
        }
        return null
    }

    private fun isEditedTimeText(raw: String): Boolean {
        val lower = raw.lowercase(Locale.ROOT)
        return lower.contains("(edited)") ||
            lower.contains("(redaktə edilib)") ||
            lower.contains("(düzenlendi)") ||
            lower.contains("(изменено)")
    }

    private fun stripEditedMarker(raw: String): String {
        return raw.replace(Regex("""\s*\((?:edited|redaktə edilib|düzenlendi|изменено)\)\s*$""", RegexOption.IGNORE_CASE), "")
            .trim()
    }

    private fun wrapToken(client: ClientType, rawToken: String): String {
        if (rawToken.startsWith(PREFIX_ANDROID) || rawToken.startsWith(PREFIX_WEB)) return rawToken
        return when (client) {
            ClientType.ANDROID -> "$PREFIX_ANDROID$rawToken"
            ClientType.WEB -> "$PREFIX_WEB$rawToken"
        }
    }

    private fun unwrapToken(wrapped: String): Pair<ClientType, String> {
        return when {
            wrapped.startsWith(PREFIX_ANDROID) -> ClientType.ANDROID to wrapped.removePrefix(PREFIX_ANDROID)
            wrapped.startsWith(PREFIX_WEB) -> ClientType.WEB to wrapped.removePrefix(PREFIX_WEB)
            else -> ClientType.WEB to wrapped
        }
    }

    private fun postNextWithClient(
        client: ClientType,
        countryCode: String,
        languageCode: String,
        videoId: String?,
        continuation: String?,
        authSessionProvider: com.example.account.YouTubeWebSessionProvider? = null
    ): String? {
        val downloader = NewPipe.getDownloader() ?: return null
        val hl = languageCode.ifBlank { "az" }.lowercase(Locale.US)
        val gl = countryCode.ifBlank { "AZ" }.uppercase(Locale.US)

        val body = buildJsonObject {
            putJsonObject("context") {
                putJsonObject("client") {
                    if (client == ClientType.ANDROID) {
                        put("clientName", "ANDROID")
                        put("clientVersion", ANDROID_VERSION)
                        put("androidSdkVersion", 34)
                        put("osName", "Android")
                        put("osVersion", "14")
                    } else {
                        put("clientName", "WEB")
                        put("clientVersion", WEB_VERSION)
                    }
                    put("hl", hl)
                    put("gl", gl)
                }
            }
            if (!videoId.isNullOrBlank()) {
                put("videoId", videoId)
            }
            if (!continuation.isNullOrBlank()) {
                put("continuation", continuation)
            }
        }.toString()

        val headers = if (client == ClientType.ANDROID) {
            mapOf(
                "Content-Type" to listOf("application/json"),
                "User-Agent" to listOf(StreamClientHelper.UA_ANDROID),
                "Origin" to listOf("https://www.youtube.com"),
                "X-YouTube-Client-Name" to listOf("3"),
                "X-YouTube-Client-Version" to listOf(ANDROID_VERSION)
            )
        } else {
            val baseHeaders = linkedMapOf(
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
                    baseHeaders["X-Goog-AuthUser"] = listOf("0")
                    baseHeaders["X-Youtube-Bootstrap-Logged-In"] = listOf("true")
                }
            }
            baseHeaders
        }

        return try {
            val resp = downloader.execute(
                Request(
                    "POST",
                    "https://www.youtube.com/youtubei/v1/next?prettyPrint=false",
                    headers,
                    body.toByteArray(Charsets.UTF_8),
                    null,
                    false
                )
            )
            if (resp.responseCode() == 200) resp.responseBody() else null
        } catch (e: Exception) {
            runCatching { Log.w(TAG, "InnerTube comments next (${client.name}) failed: ${e.message}") }
            null
        }
    }

    private fun extractCreateCommentParamsFromJson(rawJson: String): String? {
        val root = runCatching { json.parseToJsonElement(rawJson) }.getOrNull() ?: return null
        return extractCreateCommentParamsFromElement(root)
    }

    private fun extractCreateCommentParamsFromElement(node: JsonElement?): String? {
        if (node == null) return null
        return when (node) {
            is JsonObject -> {
                node["createCommentEndpoint"]?.jsonObject?.get("createCommentParams")?.jsonPrimitive?.contentOrNull
                    ?.takeIf { it.isNotBlank() }?.let { return it }
                node["createCommentParams"]?.jsonPrimitive?.contentOrNull
                    ?.takeIf { it.isNotBlank() }?.let { return it }
                for (child in node.values) {
                    extractCreateCommentParamsFromElement(child)?.let { return it }
                }
                null
            }
            is JsonArray -> {
                for (child in node) {
                    extractCreateCommentParamsFromElement(child)?.let { return it }
                }
                null
            }
            else -> null
        }
    }

    private fun extractReplyParamsFromElements(vararg nodes: JsonElement?): String? {
        for (node in nodes) {
            extractReplyParamsFromNode(node)?.let { return it }
        }
        return null
    }

    private fun extractReplyParamsFromNode(node: JsonElement?): String? {
        if (node == null) return null
        return when (node) {
            is JsonObject -> {
                node["createCommentReplyEndpoint"]?.jsonObject?.get("createReplyParams")?.jsonPrimitive?.contentOrNull
                    ?.takeIf { it.isNotBlank() }?.let { return it }
                node["createReplyParams"]?.jsonPrimitive?.contentOrNull
                    ?.takeIf { it.isNotBlank() }?.let { return it }
                for (child in node.values) {
                    extractReplyParamsFromNode(child)?.let { return it }
                }
                null
            }
            is JsonArray -> {
                for (child in node) {
                    extractReplyParamsFromNode(child)?.let { return it }
                }
                null
            }
            else -> null
        }
    }

    private fun extractDeleteActionParamsFromElements(vararg nodes: JsonElement?): String? {
        for (node in nodes) {
            extractDeleteActionFromNode(node)?.let { return it }
        }
        return null
    }

    private fun extractDeleteActionFromNode(node: JsonElement?, inDeleteContext: Boolean = false): String? {
        if (node == null) return null
        return when (node) {
            is JsonObject -> {
                val ownIcon = (node["icon"] as? JsonObject)
                    ?.get("iconType")
                    ?.let { (it as? JsonPrimitive)?.contentOrNull }
                    .orEmpty()
                val textEl = node["text"]
                val ownText = when (textEl) {
                    is JsonObject -> readText(textEl).orEmpty()
                    is JsonPrimitive -> textEl.contentOrNull.orEmpty()
                    else -> ""
                }
                val titleEl = node["title"]
                val ownTitle = when (titleEl) {
                    is JsonObject -> readText(titleEl).orEmpty()
                    is JsonPrimitive -> titleEl.contentOrNull.orEmpty()
                    else -> ""
                }
                val combined = "$ownIcon $ownText $ownTitle".lowercase(Locale.ROOT)
                val isDeleteContext = inDeleteContext ||
                    combined.contains("delete") ||
                    combined.contains("trash") ||
                    combined.contains("sil") ||
                    combined.contains("remove") ||
                    combined.contains("удал")

                val pce = node["performCommentActionEndpoint"] as? JsonObject
                if (pce != null) {
                    val action = (pce["action"] as? JsonPrimitive)?.contentOrNull
                    if (!action.isNullOrBlank() && isDeleteContext) {
                        return action
                    }
                }
                val directAction = (node["performCommentActionCommand"] as? JsonObject)
                    ?.get("action")
                    ?.let { (it as? JsonPrimitive)?.contentOrNull }
                if (!directAction.isNullOrBlank()) {
                    val textStr = node.toString().lowercase(Locale.ROOT)
                    if (isDeleteContext || textStr.contains("delete") || textStr.contains("trash") || textStr.contains("sil")) {
                        return directAction
                    }
                }
                for (child in node.values) {
                    extractDeleteActionFromNode(child, isDeleteContext)?.let { return it }
                }
                null
            }
            is JsonArray -> {
                for (child in node) {
                    extractDeleteActionFromNode(child, inDeleteContext)?.let { return it }
                }
                null
            }
            else -> null
        }
    }

    private fun parseCompactOrExactCount(raw: String): Long {
        val clean = raw.trim().replace("\u00A0", " ")
        if (clean.isBlank()) return -1L
        val m = Regex("""([0-9]+(?:[.,][0-9]+)?)\s*(?:([KMBkmb]|min|mln|mlrd|тыс\.?|млн)(?![\p{L}]))?""").find(clean)
            ?: return -1L
        val numStr = m.groupValues[1].replace(",", ".")
        val suffix = m.groupValues[2].lowercase(Locale.ROOT)
        val base = numStr.toDoubleOrNull() ?: return -1L
        val multiplier = when (suffix) {
            "k", "min", "тыс", "тыс." -> 1_000.0
            "m", "mln", "млн" -> 1_000_000.0
            "b", "mlrd" -> 1_000_000_000.0
            else -> {
                val digitsOnly = clean.filter { it.isDigit() }
                return digitsOnly.toLongOrNull() ?: base.toLong()
            }
        }
        return (base * multiplier).toLong()
    }

    private fun readText(obj: JsonObject?): String? {
        if (obj == null) return null
        obj["simpleText"]?.jsonPrimitive?.contentOrNull?.let { return it }
        obj["content"]?.jsonPrimitive?.contentOrNull?.let { return it }
        val runs = obj["runs"]?.jsonArray ?: return null
        val joined = runs.joinToString("") { it.jsonObject["text"]?.jsonPrimitive?.contentOrNull.orEmpty() }.trim()
        return joined.takeIf { it.isNotBlank() }
    }

    private fun extractBestThumb(thumbs: JsonArray?): String {
        if (thumbs == null || thumbs.isEmpty()) return ""
        val url = thumbs.lastOrNull()?.jsonObject?.get("url")?.jsonPrimitive?.contentOrNull.orEmpty()
        return if (url.startsWith("//")) "https:$url" else url
    }
}
