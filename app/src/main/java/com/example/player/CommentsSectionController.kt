package com.example.player

import com.example.account.YouTubeAccountRepository
import com.example.data.api.YouTubeDataApiRepository
import com.example.data.extractor.CommentsInnertubeHelper
import com.example.data.extractor.NewPipeRepository
import com.example.data.model.AzFormatters
import com.example.data.model.CommentFilter
import com.example.data.model.CommentModel
import com.example.data.model.CommentTopicModel
import com.example.data.model.CommentsUiState
import com.example.data.model.PagedCommentsResult
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import org.schabi.newpipe.extractor.Page

class CommentsSectionController(
    private val scope: CoroutineScope,
    private val dataApi: YouTubeDataApiRepository,
    private val newPipeRepository: NewPipeRepository,
    private val countryCodeProvider: () -> String = { "AZ" },
    private val languageCodeProvider: () -> String = { "az" },
    private val accountRepository: YouTubeAccountRepository? = null,
    private val onLegacyCommentsSync: ((CommentsUiState) -> Unit)? = null
) {
    private val _state = MutableStateFlow(CommentsUiState())
    val state: StateFlow<CommentsUiState> = _state.asStateFlow()

    private var activeLoadJob: Job? = null
    private var filterJob: Job? = null
    private var topicJob: Job? = null
    private var newPipeTopPage: Page? = null

    private fun updateState(transform: (CommentsUiState) -> CommentsUiState) {
        _state.update(transform)
        onLegacyCommentsSync?.invoke(_state.value)
    }

    fun resetForNewVideo(videoIdOrUrl: String = "") {
        activeLoadJob?.cancel()
        filterJob?.cancel()
        topicJob?.cancel()
        newPipeTopPage = null
        val vid = if (videoIdOrUrl.isBlank()) "" else AzFormatters.extractVideoId(videoIdOrUrl)
        updateState { CommentsUiState(videoId = vid) }
    }

    fun loadInitial(videoIdOrUrl: String, forceReload: Boolean = false) {
        val videoId = AzFormatters.extractVideoId(videoIdOrUrl)
        if (videoId.isBlank()) return
        val current = _state.value
        if (!forceReload && current.videoId == videoId &&
            (current.loadingByFilter.contains(CommentFilter.TOP) ||
                current.commentsByFilter[CommentFilter.TOP]?.isNotEmpty() == true ||
                current.commentsDisabled)
        ) {
            return
        }

        activeLoadJob?.cancel()
        filterJob?.cancel()
        topicJob?.cancel()
        newPipeTopPage = null

        updateState {
            CommentsUiState(
                videoId = videoId,
                selectedFilter = CommentFilter.TOP,
                loadingByFilter = setOf(CommentFilter.TOP)
            )
        }

        activeLoadJob = scope.launch {
            val country = countryCodeProvider()
            val lang = languageCodeProvider()
            val watchUrl = "https://www.youtube.com/watch?v=$videoId"

            // Primary: Official InnerTube /next to get Top comments + genuine Comment Topics + Timed comments + Newest token
            val innertubeRes = CommentsInnertubeHelper.fetchCommentsMetadataAndInitial(
                videoId = videoId,
                countryCode = country,
                languageCode = lang,
                authSessionProvider = accountRepository?.sessionProvider
            )

            var finalResult = innertubeRes.getOrNull()

            // If InnerTube failed or returned neither disabled nor comments, fall back to Data API v3 or NewPipe for Top comments
            if (finalResult == null || (!finalResult.commentsDisabled && finalResult.comments.isEmpty())) {
                val fallbackRes = if (dataApi.isDataApiUsable()) {
                    val apiRes = dataApi.fetchComments(videoId, null, order = "relevance")
                    if (apiRes.isSuccess) apiRes else newPipeRepository.fetchComments(watchUrl, null)
                } else {
                    newPipeRepository.fetchComments(watchUrl, null)
                }

                fallbackRes.onSuccess { fb ->
                    newPipeTopPage = fb.nextPage
                    val mergedTopics = finalResult?.topics.orEmpty()
                    val timedCont = finalResult?.timedContinuation
                    val newestCont = finalResult?.newestContinuation
                    val topCont = finalResult?.topContinuation
                    val nextTok = fb.nextPageToken ?: if (fb.hasMore && fb.nextPage != null) NEWPIPE_MORE_MARKER else null
                    finalResult = PagedCommentsResult(
                        comments = fb.comments,
                        nextPage = fb.nextPage,
                        hasMore = !nextTok.isNullOrBlank(),
                        commentsDisabled = fb.commentsDisabled,
                        nextPageToken = nextTok,
                        totalCommentCount = fb.totalCommentCount.takeIf { it >= 0L }
                            ?: finalResult?.totalCommentCount ?: -1L,
                        topContinuation = topCont,
                        newestContinuation = newestCont,
                        timedContinuation = timedCont,
                        topicsContinuation = finalResult?.topicsContinuation,
                        topics = mergedTopics,
                        hasTopicsFilter = mergedTopics.isNotEmpty(),
                        hasTimedFilter = !timedCont.isNullOrBlank(),
                        createCommentParams = finalResult?.createCommentParams
                    )
                }.onFailure { err ->
                    if (finalResult == null) {
                        updateState { curr ->
                            if (curr.videoId != videoId) return@updateState curr
                            curr.copy(
                                loadingByFilter = curr.loadingByFilter - CommentFilter.TOP,
                                errorByFilter = curr.errorByFilter + (CommentFilter.TOP to (err.message ?: "Şərhlər yüklənə bilmədi."))
                            )
                        }
                        return@launch
                    }
                }
            }

            val res = finalResult ?: return@launch
            updateState { curr ->
                if (curr.videoId != videoId) return@updateState curr
                val nextTok = res.nextPageToken
                    ?: if (res.hasMore && res.nextPage != null) NEWPIPE_MORE_MARKER else null
                curr.copy(
                    commentsByFilter = curr.commentsByFilter + (CommentFilter.TOP to res.comments.distinctBy { it.id }),
                    nextTokenByFilter = curr.nextTokenByFilter + (CommentFilter.TOP to nextTok),
                    loadingByFilter = curr.loadingByFilter - CommentFilter.TOP,
                    errorByFilter = curr.errorByFilter - CommentFilter.TOP,
                    topics = res.topics,
                    hasTopicsFilter = res.hasTopicsFilter && res.topics.isNotEmpty(),
                    hasTimedFilter = res.hasTimedFilter && !res.timedContinuation.isNullOrBlank(),
                    timedContinuation = res.timedContinuation,
                    newestContinuation = res.newestContinuation,
                    topContinuation = res.topContinuation,
                    topicsContinuation = res.topicsContinuation,
                    commentsDisabled = res.commentsDisabled,
                    totalCommentCount = res.totalCommentCount.takeIf { it >= 0L } ?: curr.totalCommentCount,
                    metadataLoaded = true,
                    createCommentParams = res.createCommentParams ?: curr.createCommentParams
                )
            }
        }
    }

    fun loadOfflineComments(videoIdOrUrl: String, cachedComments: List<CommentModel>) {
        val videoId = AzFormatters.extractVideoId(videoIdOrUrl)
        activeLoadJob?.cancel()
        filterJob?.cancel()
        topicJob?.cancel()
        newPipeTopPage = null

        val timedComments = cachedComments.filter { it.isTimedComment }
        updateState {
            CommentsUiState(
                videoId = videoId,
                selectedFilter = CommentFilter.TOP,
                commentsByFilter = buildMap {
                    put(CommentFilter.TOP, cachedComments)
                    if (timedComments.isNotEmpty()) {
                        put(CommentFilter.TIMED, timedComments)
                    }
                },
                hasTopicsFilter = false,
                hasTimedFilter = timedComments.isNotEmpty(),
                commentsDisabled = false,
                totalCommentCount = cachedComments.size.toLong(),
                metadataLoaded = true
            )
        }
    }

    fun selectFilter(filter: CommentFilter) {
        val curr = _state.value
        if (filter == CommentFilter.TOPICS && (!curr.hasTopicsFilter || curr.topics.isEmpty())) return
        if (filter == CommentFilter.TIMED && (!curr.hasTimedFilter || curr.timedContinuation.isNullOrBlank())) return

        updateState {
            it.copy(
                selectedFilter = filter,
                selectedTopic = if (filter == CommentFilter.TOPICS) it.selectedTopic else null
            )
        }

        when (filter) {
            CommentFilter.TOP -> {
                if (curr.commentsByFilter[CommentFilter.TOP].isNullOrEmpty() && !curr.commentsDisabled) {
                    loadInitial(curr.videoId, forceReload = true)
                }
            }
            CommentFilter.TOPICS -> Unit // Real topics already loaded cleanly in state.topics
            CommentFilter.TIMED -> {
                if (curr.commentsByFilter[CommentFilter.TIMED].isNullOrEmpty() &&
                    !curr.loadingByFilter.contains(CommentFilter.TIMED)
                ) {
                    loadFilterInitial(CommentFilter.TIMED)
                }
            }
            CommentFilter.NEWEST -> {
                if (curr.commentsByFilter[CommentFilter.NEWEST].isNullOrEmpty() &&
                    !curr.loadingByFilter.contains(CommentFilter.NEWEST)
                ) {
                    loadFilterInitial(CommentFilter.NEWEST)
                }
            }
        }
    }

    private fun loadFilterInitial(filter: CommentFilter) {
        val curr = _state.value
        val videoId = curr.videoId
        if (videoId.isBlank() || curr.commentsDisabled) return

        filterJob?.cancel()
        updateState {
            it.copy(
                loadingByFilter = it.loadingByFilter + filter,
                errorByFilter = it.errorByFilter - filter
            )
        }

        filterJob = scope.launch {
            val country = countryCodeProvider()
            val lang = languageCodeProvider()

            val result: Result<PagedCommentsResult> = when (filter) {
                CommentFilter.TIMED -> {
                    val timedTok = _state.value.timedContinuation
                    if (timedTok.isNullOrBlank()) {
                        Result.success(PagedCommentsResult(emptyList(), null, false))
                    } else {
                        CommentsInnertubeHelper.fetchCommentsByContinuation(
                            continuationToken = timedTok,
                            countryCode = country,
                            languageCode = lang,
                            markAsTimed = true,
                            authSessionProvider = accountRepository?.sessionProvider
                        )
                    }
                }
                CommentFilter.NEWEST -> {
                    val newestTok = _state.value.newestContinuation
                    val innertubeRes = if (!newestTok.isNullOrBlank()) {
                        CommentsInnertubeHelper.fetchCommentsByContinuation(
                            continuationToken = newestTok,
                            countryCode = country,
                            languageCode = lang,
                            markAsTimed = false,
                            authSessionProvider = accountRepository?.sessionProvider
                        )
                    } else null

                    if (innertubeRes != null && innertubeRes.isSuccess) {
                        innertubeRes
                    } else if (dataApi.isDataApiUsable()) {
                        dataApi.fetchComments(videoId, pageToken = null, order = "time")
                    } else {
                        innertubeRes ?: Result.failure(Exception("Ən son şərhlər yüklənə bilmədi."))
                    }
                }
                else -> Result.success(PagedCommentsResult(emptyList(), null, false))
            }

            result.onSuccess { res ->
                updateState { state ->
                    if (state.videoId != videoId) return@updateState state
                    val nextTok = res.nextPageToken
                    state.copy(
                        commentsByFilter = state.commentsByFilter + (filter to res.comments.distinctBy { it.id }),
                        nextTokenByFilter = state.nextTokenByFilter + (filter to nextTok),
                        loadingByFilter = state.loadingByFilter - filter,
                        errorByFilter = state.errorByFilter - filter
                    )
                }
            }.onFailure { err ->
                updateState { state ->
                    if (state.videoId != videoId) return@updateState state
                    state.copy(
                        loadingByFilter = state.loadingByFilter - filter,
                        errorByFilter = state.errorByFilter + (filter to (err.message ?: "Şərhlər yüklənə bilmədi."))
                    )
                }
            }
        }
    }

    fun openTopic(topic: CommentTopicModel) {
        val curr = _state.value
        val videoId = curr.videoId
        if (videoId.isBlank() || topic.continuationToken.isBlank()) return

        topicJob?.cancel()
        updateState {
            it.copy(
                selectedFilter = CommentFilter.TOPICS,
                selectedTopic = topic,
                topicComments = emptyList(),
                topicNextToken = null,
                topicCommentsLoading = true,
                topicCommentsError = null
            )
        }

        topicJob = scope.launch {
            val res = CommentsInnertubeHelper.fetchCommentsByContinuation(
                continuationToken = topic.continuationToken,
                countryCode = countryCodeProvider(),
                languageCode = languageCodeProvider(),
                markAsTimed = false,
                authSessionProvider = accountRepository?.sessionProvider
            )
            res.onSuccess { page ->
                updateState { state ->
                    if (state.videoId != videoId || state.selectedTopic?.id != topic.id) return@updateState state
                    state.copy(
                        topicComments = page.comments.distinctBy { it.id },
                        topicNextToken = page.nextPageToken,
                        topicCommentsLoading = false,
                        topicCommentsError = null
                    )
                }
            }.onFailure { err ->
                updateState { state ->
                    if (state.videoId != videoId || state.selectedTopic?.id != topic.id) return@updateState state
                    state.copy(
                        topicCommentsLoading = false,
                        topicCommentsError = err.message ?: "Mövzu şərhləri yüklənə bilmədi."
                    )
                }
            }
        }
    }

    fun closeSelectedTopic() {
        topicJob?.cancel()
        updateState {
            it.copy(
                selectedTopic = null,
                topicComments = emptyList(),
                topicNextToken = null,
                topicCommentsLoading = false,
                topicCommentsError = null
            )
        }
    }

    fun loadMore() {
        val curr = _state.value
        val videoId = curr.videoId
        if (videoId.isBlank() || curr.commentsDisabled) return

        // Case 1: Selected Topic pagination
        if (curr.selectedFilter == CommentFilter.TOPICS && curr.selectedTopic != null) {
            val topic = curr.selectedTopic
            val token = curr.topicNextToken ?: return
            if (curr.topicCommentsLoading) return

            topicJob = scope.launch {
                updateState { it.copy(topicCommentsLoading = true, topicCommentsError = null) }
                val res = CommentsInnertubeHelper.fetchCommentsByContinuation(
                    continuationToken = token,
                    countryCode = countryCodeProvider(),
                    languageCode = languageCodeProvider(),
                    markAsTimed = false,
                    authSessionProvider = accountRepository?.sessionProvider
                )
                res.onSuccess { page ->
                    updateState { state ->
                        if (state.videoId != videoId || state.selectedTopic?.id != topic.id) return@updateState state
                        state.copy(
                            topicComments = (state.topicComments + page.comments).distinctBy { it.id },
                            topicNextToken = page.nextPageToken,
                            topicCommentsLoading = false
                        )
                    }
                }.onFailure { err ->
                    updateState { state ->
                        if (state.videoId != videoId) return@updateState state
                        state.copy(
                            topicCommentsLoading = false,
                            topicCommentsError = err.message ?: "Əlavə şərhlər yüklənə bilmədi."
                        )
                    }
                }
            }
            return
        }

        // Case 2: Filter tab pagination (TOP / TIMED / NEWEST)
        val filter = curr.selectedFilter
        if (filter == CommentFilter.TOPICS) return
        if (curr.loadingByFilter.contains(filter)) return
        val nextTok = curr.nextTokenByFilter[filter] ?: return

        scope.launch {
            updateState { it.copy(loadingByFilter = it.loadingByFilter + filter, errorByFilter = it.errorByFilter - filter) }

            val watchUrl = "https://www.youtube.com/watch?v=$videoId"
            val result: Result<PagedCommentsResult> = when {
                nextTok.startsWith(PREFIX_IT_ANDROID) || nextTok.startsWith(PREFIX_IT_WEB) -> {
                    CommentsInnertubeHelper.fetchCommentsByContinuation(
                        continuationToken = nextTok,
                        countryCode = countryCodeProvider(),
                        languageCode = languageCodeProvider(),
                        markAsTimed = filter == CommentFilter.TIMED,
                        authSessionProvider = accountRepository?.sessionProvider
                    )
                }
                nextTok == NEWPIPE_MORE_MARKER && newPipeTopPage != null -> {
                    newPipeRepository.fetchComments(watchUrl, newPipeTopPage)
                }
                else -> {
                    val order = if (filter == CommentFilter.NEWEST) "time" else "relevance"
                    dataApi.fetchComments(videoId, pageToken = nextTok, order = order)
                }
            }

            result.onSuccess { page ->
                if (nextTok == NEWPIPE_MORE_MARKER) {
                    newPipeTopPage = page.nextPage
                }
                updateState { state ->
                    if (state.videoId != videoId) return@updateState state
                    val existing = state.commentsByFilter[filter].orEmpty()
                    val merged = (existing + page.comments).distinctBy { it.id }
                    val updatedTok = page.nextPageToken
                        ?: if (page.hasMore && page.nextPage != null) NEWPIPE_MORE_MARKER else null
                    state.copy(
                        commentsByFilter = state.commentsByFilter + (filter to merged),
                        nextTokenByFilter = state.nextTokenByFilter + (filter to updatedTok),
                        loadingByFilter = state.loadingByFilter - filter
                    )
                }
            }.onFailure { err ->
                updateState { state ->
                    if (state.videoId != videoId) return@updateState state
                    state.copy(
                        loadingByFilter = state.loadingByFilter - filter,
                        errorByFilter = state.errorByFilter + (filter to (err.message ?: "Daha çox şərh yüklənə bilmədi."))
                    )
                }
            }
        }
    }

    fun toggleReplies(comment: CommentModel) {
        val currentExpanded = comment.areRepliesExpanded
        if (currentExpanded) {
            mutateCommentById(comment.id) { it.copy(areRepliesExpanded = false) }
            return
        }

        // Expand immediately
        mutateCommentById(comment.id) { it.copy(areRepliesExpanded = true, repliesError = null) }

        val hasMoreToFetch = !comment.repliesContinuation.isNullOrBlank() ||
            !comment.repliesNextPageToken.isNullOrBlank()
        if (comment.replies.isEmpty() && hasMoreToFetch && !comment.isLoadingReplies) {
            loadMoreReplies(comment)
        }
    }

    fun loadMoreReplies(comment: CommentModel) {
        if (comment.isLoadingReplies) return
        val contToken = comment.repliesContinuation
        val apiToken = comment.repliesNextPageToken
        if (contToken.isNullOrBlank() && apiToken.isNullOrBlank()) return

        val videoId = _state.value.videoId
        val watchUrl = "https://www.youtube.com/watch?v=$videoId"

        mutateCommentById(comment.id) {
            it.copy(isLoadingReplies = true, areRepliesExpanded = true, repliesError = null)
        }

        scope.launch {
            val res: Result<PagedCommentsResult> = when {
                !contToken.isNullOrBlank() && (contToken.startsWith(PREFIX_IT_ANDROID) || contToken.startsWith(PREFIX_IT_WEB)) -> {
                    CommentsInnertubeHelper.fetchCommentsByContinuation(
                        continuationToken = contToken,
                        countryCode = countryCodeProvider(),
                        languageCode = languageCodeProvider(),
                        markAsTimed = false,
                        authSessionProvider = accountRepository?.sessionProvider
                    )
                }
                !contToken.isNullOrBlank() && contToken.startsWith("np_rep_") -> {
                    newPipeRepository.fetchCommentReplies(watchUrl, contToken)
                }
                !apiToken.isNullOrBlank() -> {
                    dataApi.fetchCommentReplies(comment.id, apiToken)
                }
                else -> Result.success(PagedCommentsResult(emptyList(), null, false))
            }

            res.onSuccess { page ->
                mutateCommentById(comment.id) { existing ->
                    val mergedReplies = (existing.replies + page.comments).distinctBy { it.id }
                    val newCont = if (contToken?.startsWith(PREFIX_IT_ANDROID) == true ||
                        contToken?.startsWith(PREFIX_IT_WEB) == true ||
                        contToken?.startsWith("np_rep_") == true
                    ) {
                        page.nextPageToken
                    } else existing.repliesContinuation
                    val newApiTok = if (contToken == null && apiToken != null) {
                        page.nextPageToken
                    } else existing.repliesNextPageToken

                    existing.copy(
                        replies = mergedReplies,
                        repliesContinuation = newCont,
                        repliesNextPageToken = newApiTok,
                        isLoadingReplies = false,
                        areRepliesExpanded = true,
                        repliesError = null
                    )
                }
            }.onFailure { err ->
                mutateCommentById(comment.id) { existing ->
                    existing.copy(
                        isLoadingReplies = false,
                        repliesError = err.message ?: "Cavablar yüklənə bilmədi."
                    )
                }
            }
        }
    }

    fun retryActive() {
        val curr = _state.value
        val videoId = curr.videoId
        if (videoId.isBlank()) return
        if (curr.selectedFilter == CommentFilter.TOPICS && curr.selectedTopic != null) {
            if (curr.topicComments.isEmpty()) {
                openTopic(curr.selectedTopic)
            } else {
                loadMore()
            }
        } else if (curr.activeComments.isEmpty()) {
            if (curr.selectedFilter == CommentFilter.TOP) {
                loadInitial(videoId, forceReload = true)
            } else {
                loadFilterInitial(curr.selectedFilter)
            }
        } else {
            loadMore()
        }
    }

    private fun mutateCommentById(commentId: String, transform: (CommentModel) -> CommentModel) {
        updateState { state ->
            val updatedByFilter = state.commentsByFilter.mapValues { (_, list) ->
                var changed = false
                val mapped = list.map { c ->
                    if (c.id == commentId) {
                        changed = true
                        transform(c)
                    } else c
                }
                if (changed) mapped else list
            }
            val updatedTopicComments = state.topicComments.map { c ->
                if (c.id == commentId) transform(c) else c
            }
            state.copy(
                commentsByFilter = updatedByFilter,
                topicComments = updatedTopicComments
            )
        }
    }

    fun setCreateCommentParams(videoId: String, params: String?) {
        if (videoId.isBlank() || params.isNullOrBlank()) return
        updateState { curr ->
            if (curr.videoId != videoId || !curr.createCommentParams.isNullOrBlank()) curr
            else curr.copy(createCommentParams = params)
        }
    }

    fun startReplyingTo(comment: CommentModel) {
        updateState {
            it.copy(
                replyingToComment = comment,
                commentActionError = null,
                commentActionMessage = null
            )
        }
    }

    fun cancelReplyingTo() {
        updateState { it.copy(replyingToComment = null) }
    }

    fun clearActionFeedback() {
        updateState { it.copy(commentActionError = null, commentActionMessage = null) }
    }

    fun submitComment(rawText: String) {
        val text = rawText.trim()
        if (text.isBlank()) return
        val repo = accountRepository
        if (repo == null || !repo.isSignedInWithYouTubeSession()) {
            updateState {
                it.copy(commentActionError = "Şərh yazmaq üçün «Siz» bölməsindən Google hesabı ilə daxil olun.")
            }
            return
        }

        val curr = _state.value
        val videoId = curr.videoId
        if (videoId.isBlank()) return
        val replyTarget = curr.replyingToComment

        if (replyTarget != null) {
            if (curr.isPostingReply) return
            updateState {
                it.copy(
                    isPostingReply = true,
                    commentActionError = null,
                    commentActionMessage = null
                )
            }
            scope.launch {
                val res = repo.replyToComment(
                    parentComment = replyTarget,
                    text = text,
                    countryCode = countryCodeProvider(),
                    languageCode = languageCodeProvider()
                )
                res.onSuccess { createdReply ->
                    mutateCommentById(replyTarget.id) { parent ->
                        val updatedReplies = (listOf(createdReply) + parent.replies).distinctBy { it.id }
                        parent.copy(
                            replies = updatedReplies,
                            replyCount = parent.replyCount + 1,
                            areRepliesExpanded = true,
                            repliesError = null
                        )
                    }
                    updateState { state ->
                        if (state.videoId != videoId) state
                        else state.copy(
                            isPostingReply = false,
                            replyingToComment = null,
                            commentActionMessage = "Cavab göndərildi"
                        )
                    }
                }.onFailure { err ->
                    updateState { state ->
                        if (state.videoId != videoId) state
                        else state.copy(
                            isPostingReply = false,
                            commentActionError = err.message ?: "Cavab göndərilə bilmədi."
                        )
                    }
                }
            }
            return
        }

        if (curr.isPostingComment) return
        updateState {
            it.copy(
                isPostingComment = true,
                commentActionError = null,
                commentActionMessage = null
            )
        }
        scope.launch {
            val res = repo.createComment(
                videoId = videoId,
                text = text,
                createCommentParams = curr.createCommentParams,
                countryCode = countryCodeProvider(),
                languageCode = languageCodeProvider()
            )
            res.onSuccess { created ->
                updateState { state ->
                    if (state.videoId != videoId) return@updateState state
                    val updatedByFilter = state.commentsByFilter.toMutableMap()
                    val topExisting = updatedByFilter[CommentFilter.TOP].orEmpty()
                    updatedByFilter[CommentFilter.TOP] = (listOf(created) + topExisting).distinctBy { it.id }
                    if (updatedByFilter.containsKey(CommentFilter.NEWEST)) {
                        val newestExisting = updatedByFilter[CommentFilter.NEWEST].orEmpty()
                        updatedByFilter[CommentFilter.NEWEST] = (listOf(created) + newestExisting).distinctBy { it.id }
                    }
                    state.copy(
                        commentsByFilter = updatedByFilter,
                        totalCommentCount = if (state.totalCommentCount >= 0L) state.totalCommentCount + 1L else state.totalCommentCount,
                        isPostingComment = false,
                        commentActionMessage = "Şərh göndərildi"
                    )
                }
            }.onFailure { err ->
                updateState { state ->
                    if (state.videoId != videoId) state
                    else state.copy(
                        isPostingComment = false,
                        commentActionError = err.message ?: "Şərh göndərilə bilmədi."
                    )
                }
            }
        }
    }

    fun deleteComment(comment: CommentModel, parentCommentId: String? = null) {
        val repo = accountRepository
        if (repo == null || !repo.isSignedInWithYouTubeSession()) {
            updateState {
                it.copy(commentActionError = "Şərhi silmək üçün Google hesabı ilə daxil olun.")
            }
            return
        }
        if (!comment.isOwnComment) {
            updateState { it.copy(commentActionError = "Yalnız öz şərhlərinizi silə bilərsiniz.") }
            return
        }
        val curr = _state.value
        val videoId = curr.videoId
        if (videoId.isBlank() || curr.deletingCommentIds.contains(comment.id)) return

        updateState {
            it.copy(
                deletingCommentIds = it.deletingCommentIds + comment.id,
                commentActionError = null,
                commentActionMessage = null
            )
        }

        scope.launch {
            val res = repo.deleteComment(
                comment = comment,
                countryCode = countryCodeProvider(),
                languageCode = languageCodeProvider()
            )
            res.onSuccess {
                updateState { state ->
                    if (state.videoId != videoId) return@updateState state
                    val updatedByFilter = state.commentsByFilter.mapValues { (_, list) ->
                        if (parentCommentId == null) {
                            list.filterNot { it.id == comment.id }
                        } else {
                            list.map { c ->
                                if (c.id == parentCommentId) {
                                    val filteredReplies = c.replies.filterNot { it.id == comment.id }
                                    c.copy(
                                        replies = filteredReplies,
                                        replyCount = (c.replyCount - 1).coerceAtLeast(filteredReplies.size)
                                    )
                                } else c
                            }
                        }
                    }
                    val updatedTopics = if (parentCommentId == null) {
                        state.topicComments.filterNot { it.id == comment.id }
                    } else {
                        state.topicComments.map { c ->
                            if (c.id == parentCommentId) {
                                val filteredReplies = c.replies.filterNot { it.id == comment.id }
                                c.copy(
                                    replies = filteredReplies,
                                    replyCount = (c.replyCount - 1).coerceAtLeast(filteredReplies.size)
                                )
                            } else c
                        }
                    }
                    state.copy(
                        commentsByFilter = updatedByFilter,
                        topicComments = updatedTopics,
                        deletingCommentIds = state.deletingCommentIds - comment.id,
                        totalCommentCount = if (parentCommentId == null && state.totalCommentCount > 0L) {
                            state.totalCommentCount - 1L
                        } else state.totalCommentCount,
                        replyingToComment = if (state.replyingToComment?.id == comment.id) null else state.replyingToComment,
                        commentActionMessage = "Şərh silindi"
                    )
                }
            }.onFailure { err ->
                updateState { state ->
                    if (state.videoId != videoId) state
                    else state.copy(
                        deletingCommentIds = state.deletingCommentIds - comment.id,
                        commentActionError = err.message ?: "Şərh silinə bilmədi."
                    )
                }
            }
        }
    }

    companion object {
        private const val NEWPIPE_MORE_MARKER = "NEWPIPE_MORE"
        private const val PREFIX_IT_ANDROID = "IT_ANDR::"
        private const val PREFIX_IT_WEB = "IT_WEB::"
    }
}
