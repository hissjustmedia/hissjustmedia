package com.example.player

import com.example.account.YouTubeAccountRepository
import com.example.data.api.YouTubeDataApiRepository
import com.example.data.extractor.LiveChatInnertubeHelper
import com.example.data.model.LiveChatAvailability
import com.example.data.model.LiveChatFilter
import com.example.data.model.LiveChatMessage
import com.example.data.model.LiveChatMode
import com.example.data.model.LiveChatUiState
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

class LiveChatController(
    private val scope: CoroutineScope,
    private val dataApi: YouTubeDataApiRepository,
    private val accountRepository: YouTubeAccountRepository,
    private val countryCodeProvider: () -> String,
    private val languageCodeProvider: () -> String
) {
    private val _state = MutableStateFlow(LiveChatUiState())
    val state: StateFlow<LiveChatUiState> = _state.asStateFlow()

    private var availabilityJob: Job? = null
    private var pollingJob: Job? = null
    private var currentAvailability: LiveChatAvailability = LiveChatAvailability()
    private var currentContinuation: String? = null
    private var currentDataApiPageToken: String? = null
    private var isChatPanelOpen: Boolean = false

    fun checkAvailabilityForVideo(videoId: String) {
        val cleanId = videoId.trim()
        if (cleanId.isBlank()) {
            reset()
            return
        }
        if (_state.value.videoId == cleanId && !_state.value.isCheckingAvailability) {
            return
        }
        reset()
        _state.update {
            it.copy(videoId = cleanId, isCheckingAvailability = true)
        }
        availabilityJob = scope.launch(Dispatchers.IO) {
            val availability = coroutineScope {
                val officialChatIdDeferred = async {
                    if (dataApi.isDataApiUsable()) {
                        dataApi.fetchActiveLiveChatId(cleanId)
                    } else null
                }
                val innertubeDeferred = async {
                    LiveChatInnertubeHelper.discoverLiveChat(
                        videoId = cleanId,
                        countryCode = countryCodeProvider(),
                        languageCode = languageCodeProvider(),
                        authSessionProvider = accountRepository.sessionProvider
                    )
                }
                val officialChatId = officialChatIdDeferred.await()
                val itAvail = innertubeDeferred.await()
                when {
                    !officialChatId.isNullOrBlank() -> itAvail.copy(
                        mode = LiveChatMode.ACTIVE,
                        activeLiveChatId = officialChatId,
                        isReplay = false
                    )
                    itAvail.mode != LiveChatMode.NONE -> itAvail
                    else -> LiveChatAvailability(mode = LiveChatMode.NONE)
                }
            }

            if (_state.value.videoId != cleanId) return@launch
            currentAvailability = availability
            currentContinuation = when (_state.value.filter) {
                LiveChatFilter.TOP -> availability.topContinuation ?: availability.initialContinuation
                LiveChatFilter.ALL -> availability.allContinuation ?: availability.initialContinuation
            }
            currentDataApiPageToken = null
            _state.update {
                it.copy(
                    mode = availability.mode,
                    isCheckingAvailability = false,
                    hasFilterSwitch = !availability.topContinuation.isNullOrBlank() &&
                        !availability.allContinuation.isNullOrBlank(),
                    canSendMessages = availability.mode == LiveChatMode.ACTIVE &&
                        accountRepository.isSignedInWithYouTubeSession() &&
                        !availability.sendMessageParams.isNullOrBlank()
                )
            }
        }
    }

    fun openChat(playerOffsetMsProvider: () -> Long = { 0L }) {
        if (!_state.value.isAvailable) return
        isChatPanelOpen = true
        if (_state.value.messages.isEmpty()) {
            loadInitialAndStartPolling(playerOffsetMsProvider)
        } else if (!_state.value.isReplay && pollingJob?.isActive != true) {
            startActivePollingLoop(playerOffsetMsProvider)
        }
    }

    fun closeChat() {
        isChatPanelOpen = false
        pollingJob?.cancel()
        pollingJob = null
    }

    fun selectFilter(filter: LiveChatFilter, playerOffsetMsProvider: () -> Long = { 0L }) {
        if (_state.value.filter == filter) return
        val newContinuation = when (filter) {
            LiveChatFilter.TOP -> currentAvailability.topContinuation ?: currentAvailability.initialContinuation
            LiveChatFilter.ALL -> currentAvailability.allContinuation ?: currentAvailability.initialContinuation
        }
        if (newContinuation.isNullOrBlank() && currentAvailability.activeLiveChatId.isNullOrBlank()) return
        pollingJob?.cancel()
        currentContinuation = newContinuation
        currentDataApiPageToken = null
        _state.update {
            it.copy(
                filter = filter,
                messages = emptyList(),
                errorMessage = null,
                isLoading = true
            )
        }
        loadInitialAndStartPolling(playerOffsetMsProvider)
    }

    fun retry(playerOffsetMsProvider: () -> Long = { 0L }) {
        if (!_state.value.isAvailable) return
        currentContinuation = when (_state.value.filter) {
            LiveChatFilter.TOP -> currentAvailability.topContinuation ?: currentAvailability.initialContinuation
            LiveChatFilter.ALL -> currentAvailability.allContinuation ?: currentAvailability.initialContinuation
        }
        currentDataApiPageToken = null
        loadInitialAndStartPolling(playerOffsetMsProvider)
    }

    fun loadMoreReplay(playerOffsetMsProvider: () -> Long = { 0L }) {
        val current = _state.value
        if (!current.isReplay || current.isLoading || current.isLoadingMore) return
        val nextCont = currentContinuation ?: return
        scope.launch(Dispatchers.IO) {
            _state.update { it.copy(isLoadingMore = true, errorMessage = null) }
            val result = LiveChatInnertubeHelper.fetchLiveChatPage(
                continuation = nextCont,
                isReplay = true,
                playerOffsetMs = playerOffsetMsProvider(),
                countryCode = countryCodeProvider(),
                languageCode = languageCodeProvider(),
                authSessionProvider = accountRepository.sessionProvider
            )
            result.onSuccess { page ->
                currentContinuation = page.nextContinuation
                _state.update { state ->
                    state.copy(
                        messages = mergeMessages(state.messages, page.messages),
                        isLoadingMore = false
                    )
                }
            }.onFailure { err ->
                _state.update {
                    it.copy(
                        isLoadingMore = false,
                        errorMessage = if (it.messages.isEmpty()) err.message ?: "Canlı söhbət yüklənə bilmədi." else null
                    )
                }
            }
        }
    }

    fun sendMessage(rawText: String, playerOffsetMsProvider: () -> Long = { 0L }) {
        val text = rawText.trim()
        if (text.isBlank() || _state.value.isSending) return
        if (!accountRepository.isSignedInWithYouTubeSession()) {
            _state.update {
                it.copy(sendError = "Mesaj göndərmək üçün Google hesabınızla daxil olun.")
            }
            return
        }
        val params = currentAvailability.sendMessageParams
        if (params.isNullOrBlank()) {
            _state.update {
                it.copy(sendError = "Bu canlı yayımda mesaj göndərmək hazırda mümkün deyil.")
            }
            return
        }
        scope.launch(Dispatchers.IO) {
            _state.update { it.copy(isSending = true, sendError = null) }
            accountRepository.innertubeClient.sendLiveChatMessage(
                sendParams = params,
                text = text,
                countryCode = countryCodeProvider(),
                languageCode = languageCodeProvider()
            ).onSuccess {
                _state.update {
                    it.copy(
                        isSending = false,
                        sendError = null,
                        sendSuccessNonce = System.currentTimeMillis()
                    )
                }
                // Immediately refresh live chat from YouTube so the real posted message appears
                fetchOnePage(isInitial = false, playerOffsetMs = playerOffsetMsProvider())
            }.onFailure { err ->
                _state.update {
                    it.copy(
                        isSending = false,
                        sendError = err.message ?: "Mesaj göndərilə bilmədi."
                    )
                }
            }
        }
    }

    fun clearSendError() {
        _state.update { it.copy(sendError = null) }
    }

    fun reset() {
        availabilityJob?.cancel()
        pollingJob?.cancel()
        availabilityJob = null
        pollingJob = null
        isChatPanelOpen = false
        currentAvailability = LiveChatAvailability()
        currentContinuation = null
        currentDataApiPageToken = null
        _state.value = LiveChatUiState()
    }

    private fun loadInitialAndStartPolling(playerOffsetMsProvider: () -> Long) {
        pollingJob?.cancel()
        pollingJob = scope.launch(Dispatchers.IO) {
            _state.update { it.copy(isLoading = true, errorMessage = null) }
            val intervalMs = fetchOnePage(isInitial = true, playerOffsetMs = playerOffsetMsProvider())
            if (_state.value.mode == LiveChatMode.ACTIVE && isChatPanelOpen) {
                var nextDelay = intervalMs
                while (isActive && isChatPanelOpen && _state.value.mode == LiveChatMode.ACTIVE) {
                    delay(nextDelay.coerceIn(3000L, 15000L))
                    if (!isActive || !isChatPanelOpen) break
                    nextDelay = fetchOnePage(isInitial = false, playerOffsetMs = playerOffsetMsProvider())
                }
            }
        }
    }

    private fun startActivePollingLoop(playerOffsetMsProvider: () -> Long) {
        pollingJob?.cancel()
        pollingJob = scope.launch(Dispatchers.IO) {
            var nextDelay = 4000L
            while (isActive && isChatPanelOpen && _state.value.mode == LiveChatMode.ACTIVE) {
                delay(nextDelay.coerceIn(3000L, 15000L))
                if (!isActive || !isChatPanelOpen) break
                nextDelay = fetchOnePage(isInitial = false, playerOffsetMs = playerOffsetMsProvider())
            }
        }
    }

    private suspend fun fetchOnePage(isInitial: Boolean, playerOffsetMs: Long): Long {
        val avail = currentAvailability
        val targetVideoId = _state.value.videoId

        // 1. For active live/premiere with official liveChatId, prefer YouTube Data API v3 GET liveChat/messages
        val officialChatId = avail.activeLiveChatId
        if (!avail.isReplay && !officialChatId.isNullOrBlank() && dataApi.isDataApiUsable()) {
            val apiRes = dataApi.fetchOfficialLiveChatMessages(
                liveChatId = officialChatId,
                pageToken = currentDataApiPageToken
            )
            val page = apiRes.getOrNull()
            if (page != null && _state.value.videoId == targetVideoId) {
                currentDataApiPageToken = page.nextPageToken
                // Also lazily grab sendMessageParams from authenticated InnerTube when signed in and missing
                if (avail.sendMessageParams.isNullOrBlank() &&
                    !avail.initialContinuation.isNullOrBlank() &&
                    accountRepository.isSignedInWithYouTubeSession()
                ) {
                    LiveChatInnertubeHelper.fetchLiveChatPage(
                        continuation = avail.initialContinuation,
                        isReplay = false,
                        countryCode = countryCodeProvider(),
                        languageCode = languageCodeProvider(),
                        authSessionProvider = accountRepository.sessionProvider
                    ).getOrNull()?.sendMessageParams?.let { params ->
                        currentAvailability = currentAvailability.copy(sendMessageParams = params)
                    }
                }
                _state.update { state ->
                    state.copy(
                        messages = mergeMessages(state.messages, page.messages),
                        isLoading = false,
                        errorMessage = null,
                        canSendMessages = state.mode == LiveChatMode.ACTIVE &&
                            accountRepository.isSignedInWithYouTubeSession() &&
                            !currentAvailability.sendMessageParams.isNullOrBlank()
                    )
                }
                return page.pollingIntervalMs
            }
        }

        // 2. InnerTube live chat / live chat replay
        val cont = currentContinuation
        if (cont.isNullOrBlank()) {
            _state.update { state ->
                state.copy(
                    isLoading = false,
                    errorMessage = if (isInitial && state.messages.isEmpty()) {
                        "Canlı söhbət mesajları hazırda əlçatan deyil."
                    } else null
                )
            }
            return 6000L
        }

        val itRes = LiveChatInnertubeHelper.fetchLiveChatPage(
            continuation = cont,
            isReplay = avail.isReplay,
            playerOffsetMs = playerOffsetMs,
            countryCode = countryCodeProvider(),
            languageCode = languageCodeProvider(),
            authSessionProvider = accountRepository.sessionProvider
        )
        if (_state.value.videoId != targetVideoId) return 6000L

        return itRes.fold(
            onSuccess = { page ->
                if (!page.nextContinuation.isNullOrBlank()) {
                    currentContinuation = page.nextContinuation
                }
                if (!page.sendMessageParams.isNullOrBlank()) {
                    currentAvailability = currentAvailability.copy(sendMessageParams = page.sendMessageParams)
                }
                if (!page.topContinuation.isNullOrBlank() || !page.allContinuation.isNullOrBlank()) {
                    currentAvailability = currentAvailability.copy(
                        topContinuation = page.topContinuation ?: currentAvailability.topContinuation,
                        allContinuation = page.allContinuation ?: currentAvailability.allContinuation
                    )
                }
                _state.update { state ->
                    state.copy(
                        messages = mergeMessages(state.messages, page.messages),
                        isLoading = false,
                        errorMessage = null,
                        hasFilterSwitch = !currentAvailability.topContinuation.isNullOrBlank() &&
                            !currentAvailability.allContinuation.isNullOrBlank(),
                        canSendMessages = state.mode == LiveChatMode.ACTIVE &&
                            accountRepository.isSignedInWithYouTubeSession() &&
                            !currentAvailability.sendMessageParams.isNullOrBlank()
                    )
                }
                page.pollingIntervalMs
            },
            onFailure = { err ->
                _state.update { state ->
                    state.copy(
                        isLoading = false,
                        errorMessage = if (isInitial && state.messages.isEmpty()) {
                            err.message ?: "Canlı söhbət yüklənə bilmədi."
                        } else state.errorMessage
                    )
                }
                6000L
            }
        )
    }

    private fun mergeMessages(
        existing: List<LiveChatMessage>,
        incoming: List<LiveChatMessage>
    ): List<LiveChatMessage> {
        if (incoming.isEmpty()) return existing
        val combined = (existing + incoming).distinctBy { it.id }
        return if (combined.size > MAX_CACHED_MESSAGES) {
            combined.takeLast(MAX_CACHED_MESSAGES)
        } else combined
    }

    companion object {
        private const val MAX_CACHED_MESSAGES = 350
    }
}
