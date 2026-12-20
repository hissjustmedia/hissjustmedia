package com.example.player

import android.app.Application
import android.util.Log
import androidx.annotation.OptIn
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import androidx.media3.common.C
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.TrackSelectionOverride
import androidx.media3.common.VideoSize
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.ExoPlayer
import com.example.YouTubeGoApp
import com.example.data.local.LikedVideoEntity
import com.example.data.local.PlaylistVideoEntity
import com.example.data.local.SubscribedChannelEntity
import com.example.data.local.UserPlaylistEntity
import com.example.data.local.WatchHistoryEntity
import com.example.data.model.AzFormatters
import com.example.data.model.CommentFilter
import com.example.data.model.CommentModel
import com.example.data.model.CommentTopicModel
import com.example.data.model.CommentsUiState
import com.example.data.model.LiveChatFilter
import com.example.data.model.LiveChatUiState
import com.example.data.model.StreamPlaybackData
import com.example.data.model.SubtitleTrackOption
import com.example.data.model.TrendingBadgeInfo
import com.example.data.model.VideoItem
import com.example.data.model.VideoQualityPreference
import com.example.data.model.VideoStreamOption
import com.example.data.extractor.VideoEngagementHelper
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

enum class PlayerDisplayMode {
    HIDDEN,
    MINI,
    EXPANDED,
    FULLSCREEN
}

data class PlayerUiState(
    val displayMode: PlayerDisplayMode = PlayerDisplayMode.HIDDEN,
    val isLoadingStream: Boolean = false,
    val streamError: String? = null,
    val currentVideoItem: VideoItem? = null,
    val streamData: StreamPlaybackData? = null,
    val isPlaying: Boolean = false,
    val isBuffering: Boolean = false,
    val currentPositionMs: Long = 0L,
    val durationMs: Long = 0L,
    val bufferedPositionMs: Long = 0L,
    val volume: Float = 1f,
    val playbackSpeed: Float = 1.0f,
    val activeQualityLabel: String = "Avtomatik",
    val activeQualityOption: VideoStreamOption? = null,
    val availableQualities: List<VideoStreamOption> = emptyList(),
    val activeSubtitle: SubtitleTrackOption? = null,
    val queueItems: List<VideoItem> = emptyList(),
    val autoPlayNext: Boolean = true,
    val hasPreviousVideo: Boolean = false,
    val isDislikedLocally: Boolean = false,
    val comments: List<CommentModel> = emptyList(),
    val commentsLoading: Boolean = false,
    val commentsDisabled: Boolean = false,
    val commentsNextPageToken: String? = null,
    val commentsError: String? = null,
    val aiChatMessages: List<Pair<String, String>> = emptyList(),
    val aiLoading: Boolean = false,
    val aiError: String? = null,
    val videoAspectRatio: Float? = null,
    val trendingBadge: TrendingBadgeInfo? = null,
    val globalMusicRank: Int? = null,
    val resolvedChannelId: String? = null
)

data class PlaybackProgress(
    val currentPositionMs: Long = 0L,
    val durationMs: Long = 0L,
    val bufferedPositionMs: Long = 0L
)

private object ActivePlayerSnapshotHolder {
    @Volatile
    var currentVideoItem: VideoItem? = null
    @Volatile
    var streamData: StreamPlaybackData? = null
    @Volatile
    var activeQualityLabel: String = "Avtomatik"
    @Volatile
    var activeQualityOption: VideoStreamOption? = null
    @Volatile
    var availableQualities: List<VideoStreamOption> = emptyList()
    @Volatile
    var activeSubtitle: SubtitleTrackOption? = null
    @Volatile
    var playbackSpeed: Float = 1.0f
    @Volatile
    var videoAspectRatio: Float? = null
    @Volatile
    var trendingBadge: TrendingBadgeInfo? = null
    @Volatile
    var globalMusicRank: Int? = null

    val queueNavigator = PlaybackQueueNavigator()

    fun save(
        video: VideoItem?,
        stream: StreamPlaybackData?,
        qualityLabel: String,
        qualities: List<VideoStreamOption>,
        aspect: Float?
    ) {
        currentVideoItem = video
        streamData = stream
        activeQualityLabel = qualityLabel
        availableQualities = qualities
        videoAspectRatio = aspect
    }

    fun clear() {
        currentVideoItem = null
        streamData = null
        activeQualityLabel = "Avtomatik"
        activeQualityOption = null
        availableQualities = emptyList()
        activeSubtitle = null
        playbackSpeed = 1.0f
        videoAspectRatio = null
        trendingBadge = null
        globalMusicRank = null
        queueNavigator.clear()
    }
}

@OptIn(UnstableApi::class)
class PlayerViewModel(application: Application) : AndroidViewModel(application) {

    private val app = application as YouTubeGoApp
    private val repository = app.newPipeRepository
    private val dataApi = app.dataApiRepository
    private val globalMusicChartRepo = app.globalMusicChartRepository
    private val db = app.database
    private val accountRepo = app.accountRepository
    private val settingsRepo = app.settingsRepository
    private val streamHttpClient = app.downloader.streamClient

    private val _uiState = MutableStateFlow(PlayerUiState())
    val uiState: StateFlow<PlayerUiState> = _uiState.asStateFlow()

    private val _playbackProgress = MutableStateFlow(PlaybackProgress())
    val playbackProgress: StateFlow<PlaybackProgress> = _playbackProgress.asStateFlow()

    private val _actionMessage = MutableSharedFlow<String>(extraBufferCapacity = 8)
    val actionMessage: SharedFlow<String> = _actionMessage.asSharedFlow()

    val isSyncingPlaylists: StateFlow<Boolean> = accountRepo.isSyncingPlaylists

    val isSignedInForAccountActions: Boolean
        get() = accountRepo.isSignedInWithYouTubeSession()

    val selectedCountryCode: StateFlow<String> = settingsRepo.settingsFlow
        .map { it.countryCode }
        .distinctUntilChanged()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), "AZ")

    private val selectedLanguageCode: StateFlow<String> = settingsRepo.settingsFlow
        .map { it.languageCode }
        .distinctUntilChanged()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), "az")

    private val commentsController = CommentsSectionController(
        scope = viewModelScope,
        dataApi = dataApi,
        newPipeRepository = repository,
        countryCodeProvider = { selectedCountryCode.value },
        languageCodeProvider = { selectedLanguageCode.value },
        accountRepository = accountRepo,
        onLegacyCommentsSync = { cState ->
            _uiState.update { state ->
                val updatedStream = if (cState.totalCommentCount >= 0L && state.streamData != null) {
                    state.streamData.copy(commentCount = cState.totalCommentCount)
                } else state.streamData
                state.copy(
                    streamData = updatedStream,
                    comments = cState.activeComments,
                    commentsLoading = cState.activeLoading,
                    commentsDisabled = cState.commentsDisabled,
                    commentsNextPageToken = if (cState.activeHasMore) "more" else null,
                    commentsError = cState.activeError
                )
            }
        }
    )

    val commentsState: StateFlow<CommentsUiState> = commentsController.state

    private val liveChatController = LiveChatController(
        scope = viewModelScope,
        dataApi = dataApi,
        accountRepository = accountRepo,
        countryCodeProvider = { selectedCountryCode.value },
        languageCodeProvider = { selectedLanguageCode.value }
    )
    val liveChatState: StateFlow<LiveChatUiState> = liveChatController.state

    val playlists: StateFlow<List<UserPlaylistEntity>> = app.authRepository.activeAccountId
        .flatMapLatest { accountId -> db.playlistDao().observePlaylists(accountId) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val activeVideoPlaylistIds: StateFlow<Set<Long>> = combine(_uiState, app.authRepository.activeAccountId) { state, accountId ->
        state.currentVideoItem?.id.orEmpty() to accountId
    }
        .distinctUntilChanged()
        .flatMapLatest { (id, accountId) ->
            if (id.isBlank()) flowOf(emptySet())
            else db.playlistDao().observePlaylistIdsForVideo(id, accountId).map { it.toSet() }
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptySet())

    val isCurrentLiked: StateFlow<Boolean> = combine(_uiState, app.authRepository.activeAccountId) { state, accountId ->
        state.currentVideoItem?.id.orEmpty() to accountId
    }
        .distinctUntilChanged()
        .flatMapLatest { (id, accountId) ->
            if (id.isBlank()) flowOf(false) else db.likedVideosDao().observeIsLiked(id, accountId)
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), false)

    val isCurrentSubscribed: StateFlow<Boolean> = combine(_uiState, app.authRepository.activeAccountId) { state, accountId ->
        val rawUrl = state.streamData?.channelUrl ?: state.currentVideoItem?.channelUrl.orEmpty()
        val cid = state.resolvedChannelId?.takeIf { it.startsWith("UC") }
            ?: com.example.data.api.YouTubeDataApiParser.extractChannelId(rawUrl).takeIf { it.startsWith("UC") }
            ?: ""
        val url = if (cid.isNotBlank()) "https://www.youtube.com/channel/$cid" else rawUrl
        Triple(url, cid, accountId)
    }
        .distinctUntilChanged()
        .flatMapLatest { (url, cid, accountId) ->
            if (url.isBlank() && cid.isBlank()) flowOf(false)
            else db.subscriptionDao().observeIsSubscribed(url, cid, accountId)
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), false)

    val isCurrentSaved: StateFlow<Boolean> = combine(_uiState, app.authRepository.activeAccountId) { state, accountId ->
        state.currentVideoItem?.id.orEmpty() to accountId
    }
        .distinctUntilChanged()
        .flatMapLatest { (id, accountId) ->
            if (id.isBlank()) flowOf(false)
            else db.playlistDao().observeSavedVideoIds(accountId).map { list -> list.contains(id) }
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), false)

    val currentShareCount: StateFlow<Long> = _uiState
        .map { it.currentVideoItem?.id.orEmpty() }
        .distinctUntilChanged()
        .flatMapLatest { id ->
            if (id.isBlank()) flowOf(0L)
            else db.videoShareDao().observeShareCount(id).map { it ?: 0L }
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), 0L)

    val exoPlayer: ExoPlayer = PlaybackSessionBridge.getOrCreatePlayer(application)

    private var extractJob: Job? = null
    private var trendingBadgeJob: Job? = null
    private var progressJob: Job? = null
    private var loadSequence = 0L
    private var fallbackStage = 0
    private var isUiForeground = true

    private val playerListener = object : Player.Listener {
        override fun onVideoSizeChanged(videoSize: VideoSize) {
            if (videoSize.width > 0 && videoSize.height > 0) {
                val ratio = (videoSize.width.toFloat() * videoSize.pixelWidthHeightRatio) / videoSize.height.toFloat()
                if (ratio.isFinite() && ratio > 0f) {
                    _uiState.update { it.copy(videoAspectRatio = ratio) }
                    ActivePlayerSnapshotHolder.videoAspectRatio = ratio
                }
            }
        }

        override fun onIsPlayingChanged(isPlaying: Boolean) {
            _uiState.update { it.copy(isPlaying = isPlaying) }
            if (isPlaying) {
                PlaybackSessionBridge.notifyMainPlaybackActive()
                PlaybackSessionBridge.ensureMediaSessionConnected(app)
            }
            updateProgressTickerState()
        }

        override fun onPlaybackStateChanged(playbackState: Int) {
            val buffering = playbackState == Player.STATE_BUFFERING
            val dur = exoPlayer.duration.coerceAtLeast(0L)
            val pos = exoPlayer.currentPosition.coerceAtLeast(0L)
            val buf = exoPlayer.bufferedPosition.coerceAtLeast(0L)
            val resolvedDur = if (dur > 0) dur else _uiState.value.durationMs
            _playbackProgress.value = PlaybackProgress(
                currentPositionMs = pos,
                durationMs = resolvedDur,
                bufferedPositionMs = buf
            )
            _uiState.update {
                it.copy(
                    isBuffering = buffering,
                    durationMs = resolvedDur,
                    currentPositionMs = pos
                )
            }
            if (playbackState == Player.STATE_READY) {
                Log.d(TAG, "Player READY: video=${_uiState.value.currentVideoItem?.id}, dur=${dur}ms")
            }
            if (playbackState == Player.STATE_ENDED && _uiState.value.autoPlayNext) {
                playNextRelated()
            }
        }

        override fun onPlayerError(error: PlaybackException) {
            Log.e(TAG, "PlaybackException (stage=$fallbackStage): ${error.errorCodeName} (${error.errorCode}): ${error.message}", error)
            val streamData = _uiState.value.streamData
            val currentVideo = _uiState.value.currentVideoItem
            val videoId = currentVideo?.id.orEmpty().ifBlank { streamData?.videoId.orEmpty() }
            if (videoId.isNotBlank()) {
                repository.invalidateStreamCache(videoId)
            }

            if (fallbackStage == 0 && streamData != null) {
                fallbackStage = 1
                val fallback = MediaSourceHelper.buildFallbackMediaSource(
                    data = streamData,
                    client = streamHttpClient,
                    context = app
                )
                if (fallback != null) {
                    Log.w(TAG, "Attempting local stream fallback: ${fallback.activeLabel}")
                    val resumePos = exoPlayer.currentPosition.coerceAtLeast(0L)
                    exoPlayer.setMediaSource(fallback.mediaSource)
                    applySubtitleTrackSelection(_uiState.value.activeSubtitle)
                    if (resumePos > 0L) exoPlayer.seekTo(resumePos)
                    exoPlayer.setPlaybackSpeed(_uiState.value.playbackSpeed)
                    exoPlayer.prepare()
                    exoPlayer.playWhenReady = true
                    _uiState.update {
                        it.copy(
                            activeQualityLabel = fallback.activeLabel,
                            streamError = null,
                            isBuffering = true
                        )
                    }
                    ActivePlayerSnapshotHolder.activeQualityLabel = fallback.activeLabel
                    return
                }
            }

            if (fallbackStage < 2 && videoId.isNotBlank()) {
                fallbackStage = 2
                val seqAtError = loadSequence
                val resumePos = exoPlayer.currentPosition.coerceAtLeast(0L)
                _uiState.update { it.copy(isBuffering = true, streamError = null) }
                extractJob?.cancel()
                extractJob = viewModelScope.launch {
                    val reExtracted = repository.reExtractWithClientFallback(videoId, streamData)
                    if (seqAtError != loadSequence) return@launch
                    val freshData = reExtracted.getOrNull()
                    if (freshData != null) {
                        val settings = settingsRepo.settingsFlow.first()
                        val selected = MediaSourceHelper.buildMediaSource(
                            data = freshData,
                            client = streamHttpClient,
                            qualityPref = resolveEffectiveQuality(settings.qualityPreference),
                            context = app
                        )
                        if (selected != null) {
                            Log.w(TAG, "Recovered playback via fresh InnerTube client: ${selected.activeLabel}")
                            PlaybackSessionBridge.ensureMediaSessionConnected(app)
                            exoPlayer.setMediaSource(selected.mediaSource)
                            applySubtitleTrackSelection(_uiState.value.activeSubtitle)
                            if (resumePos > 0L) exoPlayer.seekTo(resumePos)
                            exoPlayer.setPlaybackSpeed(_uiState.value.playbackSpeed)
                            exoPlayer.prepare()
                            exoPlayer.playWhenReady = true
                            _uiState.update {
                                it.copy(
                                    streamData = freshData,
                                    activeQualityLabel = selected.activeLabel,
                                    availableQualities = selected.availableQualities,
                                    streamError = null,
                                    isBuffering = true
                                )
                            }
                            ActivePlayerSnapshotHolder.save(
                                video = currentVideo,
                                stream = freshData,
                                qualityLabel = selected.activeLabel,
                                qualities = selected.availableQualities,
                                aspect = _uiState.value.videoAspectRatio
                            )
                            return@launch
                        }
                    }
                    _uiState.update {
                        it.copy(
                            isBuffering = false,
                            isPlaying = false,
                            streamError = reExtracted.exceptionOrNull()?.message
                                ?: "Video oynadılarkən xəta baş verdi (${error.errorCodeName}). Yenidən cəhd edin."
                        )
                    }
                }
                return
            }

            _uiState.update {
                it.copy(
                    isBuffering = false,
                    isPlaying = false,
                    streamError = "Video oynadılarkən xəta baş verdi (${error.errorCodeName}). Başqa keyfiyyət seçin və ya yenidən cəhd edin."
                )
            }
        }
    }

    init {
        exoPlayer.addListener(playerListener)
        PlaybackSessionBridge.registerNavigationHandlers(
            onSkipNext = { playNextRelated() },
            onSkipPrevious = { playPrevious() },
            canSkipNext = {
                val currId = _uiState.value.currentVideoItem?.id.orEmpty()
                val related = _uiState.value.streamData?.relatedVideos.orEmpty()
                ActivePlayerSnapshotHolder.queueNavigator.pickNext(currId, related) != null
            },
            canSkipPrevious = { true }
        )

        restoreSessionIfActive()
        globalMusicChartRepo.ensureStarted()

        viewModelScope.launch {
            settingsRepo.settingsFlow.collect { s ->
                _uiState.update { it.copy(autoPlayNext = s.autoPlayNext) }
            }
        }

        viewModelScope.launch {
            combine(
                globalMusicChartRepo.state,
                _uiState.map { it.currentVideoItem?.id }.distinctUntilChanged()
            ) { chartState, videoId ->
                if (videoId.isNullOrBlank()) null else chartState.rankOf(videoId)
            }.collect { rank ->
                ActivePlayerSnapshotHolder.globalMusicRank = rank
                if (_uiState.value.globalMusicRank != rank) {
                    _uiState.update { it.copy(globalMusicRank = rank) }
                }
            }
        }

        viewModelScope.launch {
            var previousCountry: String? = null
            combine(
                dataApi.trendingSnapshotVersion,
                settingsRepo.settingsFlow.map { it.countryCode }.distinctUntilChanged()
            ) { _, country -> country }
                .collect { country ->
                    val currentVideoId = _uiState.value.currentVideoItem?.id
                    val mode = _uiState.value.displayMode
                    if (!currentVideoId.isNullOrBlank() && mode != PlayerDisplayMode.HIDDEN) {
                        if (previousCountry != null && previousCountry != country) {
                            resolveTrendingBadgeAsync(currentVideoId, country, loadSequence)
                        } else {
                            val updatedBadge = dataApi.getCachedTrendingBadge(currentVideoId, country)
                            if (updatedBadge != _uiState.value.trendingBadge) {
                                ActivePlayerSnapshotHolder.trendingBadge = updatedBadge
                                _uiState.update { it.copy(trendingBadge = updatedBadge) }
                            }
                        }
                    }
                    previousCountry = country
                }
        }
    }

    private fun restoreSessionIfActive() {
        val savedVideo = ActivePlayerSnapshotHolder.currentVideoItem
        if (savedVideo != null && exoPlayer.mediaItemCount > 0) {
            val dur = exoPlayer.duration.coerceAtLeast(0L)
            val pos = exoPlayer.currentPosition.coerceAtLeast(0L)
            val buf = exoPlayer.bufferedPosition.coerceAtLeast(0L)
            _uiState.update {
                it.copy(
                    displayMode = PlayerDisplayMode.MINI,
                    currentVideoItem = savedVideo,
                    streamData = ActivePlayerSnapshotHolder.streamData,
                    isPlaying = exoPlayer.isPlaying,
                    isBuffering = exoPlayer.playbackState == Player.STATE_BUFFERING,
                    currentPositionMs = pos,
                    durationMs = if (dur > 0) dur else savedVideo.durationSeconds * 1000L,
                    bufferedPositionMs = buf,
                    volume = exoPlayer.volume,
                    playbackSpeed = ActivePlayerSnapshotHolder.playbackSpeed,
                    activeQualityLabel = ActivePlayerSnapshotHolder.activeQualityLabel,
                    activeQualityOption = ActivePlayerSnapshotHolder.activeQualityOption,
                    availableQualities = ActivePlayerSnapshotHolder.availableQualities,
                    activeSubtitle = ActivePlayerSnapshotHolder.activeSubtitle,
                    queueItems = ActivePlayerSnapshotHolder.queueNavigator.getUpcomingQueue(
                        savedVideo.id,
                        ActivePlayerSnapshotHolder.streamData?.relatedVideos.orEmpty()
                    ),
                    hasPreviousVideo = ActivePlayerSnapshotHolder.queueNavigator.hasPrevious(),
                    videoAspectRatio = ActivePlayerSnapshotHolder.videoAspectRatio ?: savedVideo.aspectRatio,
                    trendingBadge = ActivePlayerSnapshotHolder.trendingBadge,
                    globalMusicRank = ActivePlayerSnapshotHolder.globalMusicRank
                        ?: globalMusicChartRepo.state.value.rankOf(savedVideo.id)
                )
            }
            updateProgressTickerState()
        }
    }

    fun setUiForeground(foreground: Boolean) {
        isUiForeground = foreground
        if (foreground) {
            // Immediately sync latest playback state/position after returning from background or lock screen
            val dur = exoPlayer.duration.coerceAtLeast(0L)
            val pos = exoPlayer.currentPosition.coerceAtLeast(0L)
            val buf = exoPlayer.bufferedPosition.coerceAtLeast(0L)
            val resolvedDur = if (dur > 0) dur else _uiState.value.durationMs
            _playbackProgress.value = PlaybackProgress(
                currentPositionMs = pos,
                durationMs = resolvedDur,
                bufferedPositionMs = buf
            )
            _uiState.update {
                it.copy(
                    isPlaying = exoPlayer.isPlaying,
                    isBuffering = exoPlayer.playbackState == Player.STATE_BUFFERING,
                    currentPositionMs = pos,
                    durationMs = resolvedDur,
                    bufferedPositionMs = buf
                )
            }
        }
        updateProgressTickerState()
    }

    private fun updateProgressTickerState() {
        val state = _uiState.value
        val shouldTick = isUiForeground &&
            state.displayMode != PlayerDisplayMode.HIDDEN &&
            exoPlayer.isPlaying
        if (!shouldTick) {
            progressJob?.cancel()
            progressJob = null
            return
        }
        if (progressJob?.isActive == true) return
        progressJob = viewModelScope.launch {
            while (isActive && isUiForeground && _uiState.value.displayMode != PlayerDisplayMode.HIDDEN) {
                val pos = exoPlayer.currentPosition.coerceAtLeast(0L)
                val dur = exoPlayer.duration.coerceAtLeast(0L)
                val buf = exoPlayer.bufferedPosition.coerceAtLeast(0L)
                val resolvedDur = if (dur > 0) dur else _uiState.value.durationMs
                _playbackProgress.value = PlaybackProgress(
                    currentPositionMs = pos,
                    durationMs = resolvedDur,
                    bufferedPositionMs = buf
                )
                if (!exoPlayer.isPlaying) break
                delay(450)
            }
        }
    }

    fun playVideo(
        video: VideoItem,
        openFullscreen: Boolean = false,
        initialSeekMs: Long = 0L,
        queue: List<VideoItem>? = null
    ) {
        if (queue != null) {
            ActivePlayerSnapshotHolder.queueNavigator.setExplicitQueue(queue)
        }
        playVideoInternal(
            video = video,
            openFullscreen = openFullscreen,
            initialSeekMs = initialSeekMs,
            pushCurrentToHistory = true
        )
    }

    private fun playVideoInternal(
        video: VideoItem,
        openFullscreen: Boolean,
        initialSeekMs: Long,
        pushCurrentToHistory: Boolean
    ) {
        val currentSeq = ++loadSequence
        val resolvedVideoId = AzFormatters.extractVideoId(video.id.ifBlank { video.url })
        val previousItem = _uiState.value.currentVideoItem
        if (pushCurrentToHistory && previousItem != null && previousItem.id != resolvedVideoId) {
            ActivePlayerSnapshotHolder.queueNavigator.pushPrevious(previousItem)
        }
        ActivePlayerSnapshotHolder.queueNavigator.recordVisitedId(resolvedVideoId)

        fallbackStage = 0
        extractJob?.cancel()
        trendingBadgeJob?.cancel()
        exoPlayer.stop()
        exoPlayer.clearMediaItems()
        PlaybackSessionBridge.notifyMainPlaybackActive()

        Log.d(TAG, "playVideo seq=$currentSeq id=$resolvedVideoId url=${video.url} seekMs=$initialSeekMs")

        val normalizedVideo = video.copy(id = resolvedVideoId)
        val targetMode = when {
            openFullscreen -> PlayerDisplayMode.FULLSCREEN
            _uiState.value.displayMode == PlayerDisplayMode.MINI && !isUiForeground -> PlayerDisplayMode.MINI
            else -> PlayerDisplayMode.EXPANDED
        }

        val initialGlobalRank = globalMusicChartRepo.state.value.rankOf(resolvedVideoId)
        globalMusicChartRepo.ensureStarted()

        _uiState.update {
            it.copy(
                displayMode = targetMode,
                isLoadingStream = true,
                streamError = null,
                currentVideoItem = normalizedVideo,
                streamData = null,
                isPlaying = false,
                isBuffering = true,
                currentPositionMs = initialSeekMs,
                durationMs = video.durationSeconds * 1000L,
                activeQualityOption = null,
                activeSubtitle = null,
                queueItems = ActivePlayerSnapshotHolder.queueNavigator.getUpcomingQueue(resolvedVideoId, emptyList()),
                hasPreviousVideo = ActivePlayerSnapshotHolder.queueNavigator.hasPrevious(),
                isDislikedLocally = false,
                comments = emptyList(),
                commentsNextPageToken = null,
                commentsDisabled = false,
                commentsError = null,
                videoAspectRatio = video.aspectRatio,
                trendingBadge = null,
                globalMusicRank = initialGlobalRank,
                resolvedChannelId = null
            )
        }
        commentsController.resetForNewVideo(resolvedVideoId)
        liveChatController.checkAvailabilityForVideo(resolvedVideoId)
        syncCurrentVideoAccountStateAsync(normalizedVideo, currentSeq)
        ActivePlayerSnapshotHolder.activeQualityOption = null
        ActivePlayerSnapshotHolder.activeSubtitle = null
        ActivePlayerSnapshotHolder.trendingBadge = null
        ActivePlayerSnapshotHolder.globalMusicRank = initialGlobalRank
        exoPlayer.trackSelectionParameters = exoPlayer.trackSelectionParameters
            .buildUpon()
            .setTrackTypeDisabled(C.TRACK_TYPE_TEXT, true)
            .build()
        ActivePlayerSnapshotHolder.save(
            video = normalizedVideo,
            stream = null,
            qualityLabel = "Avtomatik",
            qualities = emptyList(),
            aspect = video.aspectRatio
        )

        trendingBadgeJob = viewModelScope.launch {
            val country = settingsRepo.settingsFlow.first().countryCode
            val cachedBadge = dataApi.getCachedTrendingBadge(resolvedVideoId, country)
            if (cachedBadge != null && currentSeq == loadSequence) {
                ActivePlayerSnapshotHolder.trendingBadge = cachedBadge
                _uiState.update { it.copy(trendingBadge = cachedBadge) }
            }
            val liveBadge = dataApi.resolveVideoTrendingBadge(resolvedVideoId, country)
            if (currentSeq == loadSequence) {
                ActivePlayerSnapshotHolder.trendingBadge = liveBadge
                _uiState.update { it.copy(trendingBadge = liveBadge) }
            }
        }

        extractJob = viewModelScope.launch {
            val settings = settingsRepo.settingsFlow.first()
            if (settings.watchHistoryEnabled) {
                db.watchHistoryDao().upsert(
                    WatchHistoryEntity(
                        videoId = resolvedVideoId,
                        url = video.url.ifBlank { "https://www.youtube.com/watch?v=$resolvedVideoId" },
                        title = video.title,
                        channelName = video.channelName,
                        thumbnailUrl = video.thumbnailUrl,
                        durationText = video.durationText,
                        accountId = app.authRepository.currentAccountId()
                    )
                )
            }

            // Start stream extraction immediately for instant playback
            val result = repository.extractStream(resolvedVideoId)
            if (currentSeq != loadSequence) return@launch

            result.onSuccess { rawPlayback ->
                val enrichedPlayback = if (rawPlayback.thumbnailUrl.isBlank()) {
                    rawPlayback.copy(thumbnailUrl = normalizedVideo.thumbnailUrl)
                } else rawPlayback

                val selected = MediaSourceHelper.buildMediaSource(
                    data = enrichedPlayback,
                    client = streamHttpClient,
                    qualityPref = resolveEffectiveQuality(settings.qualityPreference),
                    context = app
                )
                if (selected == null) {
                    Log.e(TAG, "No playable stream found for $resolvedVideoId")
                    _uiState.update {
                        it.copy(
                            isLoadingStream = false,
                            isBuffering = false,
                            streamData = enrichedPlayback,
                            queueItems = ActivePlayerSnapshotHolder.queueNavigator.getUpcomingQueue(
                                resolvedVideoId,
                                enrichedPlayback.relatedVideos
                            ),
                            streamError = "Bu video üçün oynadıla bilən stream tapılmadı."
                        )
                    }
                    enrichStreamMetadataAsync(resolvedVideoId, currentSeq)
                } else {
                    PlaybackSessionBridge.ensureMediaSessionConnected(app)
                    exoPlayer.setMediaSource(selected.mediaSource)
                    applySubtitleTrackSelection(_uiState.value.activeSubtitle)
                    if (initialSeekMs > 0L) {
                        exoPlayer.seekTo(initialSeekMs)
                    }
                    exoPlayer.setPlaybackSpeed(_uiState.value.playbackSpeed)
                    exoPlayer.prepare()
                    exoPlayer.playWhenReady = true
                    val streamOptRatio = (enrichedPlayback.videoOnlyStreams + enrichedPlayback.muxedStreams)
                        .firstOrNull { it.width > 0 && it.height > 0 }
                        ?.let { it.width.toFloat() / it.height.toFloat() }
                    val resolvedAspect = _uiState.value.videoAspectRatio ?: streamOptRatio
                    _uiState.update {
                        it.copy(
                            isLoadingStream = false,
                            streamError = null,
                            streamData = enrichedPlayback,
                            activeQualityLabel = selected.activeLabel,
                            availableQualities = selected.availableQualities,
                            queueItems = ActivePlayerSnapshotHolder.queueNavigator.getUpcomingQueue(
                                resolvedVideoId,
                                enrichedPlayback.relatedVideos
                            ),
                            durationMs = enrichedPlayback.durationSeconds * 1000L,
                            videoAspectRatio = resolvedAspect
                        )
                    }
                    ActivePlayerSnapshotHolder.save(
                        video = normalizedVideo,
                        stream = enrichedPlayback,
                        qualityLabel = selected.activeLabel,
                        qualities = selected.availableQualities,
                        aspect = resolvedAspect
                    )
                    updateProgressTickerState()
                    enrichStreamMetadataAsync(resolvedVideoId, currentSeq)
                    loadComments(resolvedVideoId)
                }
            }.onFailure { err ->
                // Automatic offline fallback if this video was previously downloaded
                val offlineMatch = db.downloadDao().getCompletedForVideo(resolvedVideoId)
                    .firstOrNull { dl ->
                        (dl.mediaType == com.example.data.download.DownloadMediaType.VIDEO_MP4.storageValue ||
                            dl.mediaType == com.example.data.download.DownloadMediaType.AUDIO_MP3.storageValue) &&
                            dl.localFilePath.isNotBlank() &&
                            java.io.File(dl.localFilePath).exists()
                    }
                if (offlineMatch != null) {
                    playOfflineDownload(offlineMatch)
                    return@launch
                }
                Log.e(TAG, "extractStream failed for $resolvedVideoId: ${err.message}", err)
                _uiState.update {
                    it.copy(
                        isLoadingStream = false,
                        isBuffering = false,
                        streamError = err.message ?: "Video yüklənərkən xəta baş verdi."
                    )
                }
            }
        }
    }

    fun playOfflineDownload(download: com.example.data.local.DownloadEntity) {
        val localFile = java.io.File(download.localFilePath)
        if (!localFile.exists() || localFile.length() == 0L) {
            _uiState.update {
                it.copy(
                    displayMode = PlayerDisplayMode.EXPANDED,
                    isLoadingStream = false,
                    isBuffering = false,
                    streamError = "Oflayn fayl cihazda tapılmadı."
                )
            }
            return
        }

        val currentSeq = ++loadSequence
        fallbackStage = 0
        extractJob?.cancel()
        trendingBadgeJob?.cancel()
        exoPlayer.stop()
        exoPlayer.clearMediaItems()
        PlaybackSessionBridge.notifyMainPlaybackActive()

        val thumbModel = download.localThumbnailPath
            .takeIf { it.isNotBlank() && java.io.File(it).exists() }
            ?: download.thumbnailSourceUrl

        val videoItem = VideoItem(
            id = download.videoId,
            url = "https://www.youtube.com/watch?v=${download.videoId}",
            title = download.title,
            channelName = download.channelName,
            channelUrl = download.channelUrl,
            channelAvatarUrl = download.channelAvatarUrl,
            thumbnailUrl = thumbModel,
            viewCount = -1L,
            viewCountText = "Oflayn",
            uploadDateText = download.qualityLabel,
            durationSeconds = download.durationSeconds,
            durationText = download.durationText,
            isShort = download.isShort,
            aspectRatio = download.aspectRatio
        )

        val offlineStreamOpt = VideoStreamOption(
            url = android.net.Uri.fromFile(localFile).toString(),
            qualityLabel = "${download.qualityLabel} (Oflayn)",
            resolution = download.qualityLabel,
            height = 0,
            width = 0,
            fps = 30,
            formatName = if (download.mediaType == com.example.data.download.DownloadMediaType.AUDIO_MP3.storageValue) "MP3" else "MP4",
            codec = "",
            bitrate = 0,
            isVideoOnly = false
        )

        val offlinePlayback = StreamPlaybackData(
            videoId = download.videoId,
            url = videoItem.url,
            title = download.title,
            description = "Bu məzmun oflayn rejimdə endirilmiş fayldan oynadılır.",
            channelName = download.channelName,
            channelUrl = download.channelUrl,
            channelAvatarUrl = download.channelAvatarUrl,
            isChannelVerified = false,
            subscriberCount = -1L,
            viewCount = -1L,
            likeCount = -1L,
            uploadDateText = "Endirilmiş • ${download.qualityLabel}",
            durationSeconds = download.durationSeconds,
            thumbnailUrl = thumbModel,
            isLive = false,
            isShort = download.isShort,
            muxedStreams = listOf(offlineStreamOpt),
            videoOnlyStreams = emptyList(),
            audioStreams = emptyList(),
            hlsUrl = null,
            dashMpdUrl = null,
            relatedVideos = emptyList(),
            localFilePath = download.localFilePath,
            isOfflinePlayback = true
        )

        val cachedComments = com.example.data.download.OfflineCommentSerializer.deserialize(download.cachedCommentsJson)
        commentsController.loadOfflineComments(download.videoId, cachedComments)

        val selected = MediaSourceHelper.buildMediaSource(
            data = offlinePlayback,
            client = streamHttpClient,
            qualityPref = VideoQualityPreference.AUTO,
            context = app
        )
        if (selected == null || currentSeq != loadSequence) {
            _uiState.update {
                it.copy(
                    displayMode = PlayerDisplayMode.EXPANDED,
                    isLoadingStream = false,
                    isBuffering = false,
                    streamError = "Oflayn fayl açıla bilmədi."
                )
            }
            return
        }

        PlaybackSessionBridge.ensureMediaSessionConnected(app)
        exoPlayer.setMediaSource(selected.mediaSource)
        exoPlayer.setPlaybackSpeed(_uiState.value.playbackSpeed)
        exoPlayer.prepare()
        exoPlayer.playWhenReady = true

        val resolvedAspect = if (download.mediaType == com.example.data.download.DownloadMediaType.AUDIO_MP3.storageValue) {
            1f
        } else {
            download.aspectRatio.takeIf { it > 0.1f } ?: (16f / 9f)
        }

        _uiState.update {
            it.copy(
                displayMode = PlayerDisplayMode.EXPANDED,
                isLoadingStream = false,
                isBuffering = false,
                streamError = null,
                currentVideoItem = videoItem,
                streamData = offlinePlayback,
                activeQualityLabel = selected.activeLabel,
                availableQualities = selected.availableQualities,
                activeQualityOption = offlineStreamOpt,
                durationMs = download.durationSeconds * 1000L,
                currentPositionMs = 0L,
                videoAspectRatio = resolvedAspect,
                queueItems = emptyList()
            )
        }
        ActivePlayerSnapshotHolder.save(
            video = videoItem,
            stream = offlinePlayback,
            qualityLabel = selected.activeLabel,
            qualities = selected.availableQualities,
            aspect = resolvedAspect
        )
        updateProgressTickerState()
    }

    fun retryCurrent() {
        _uiState.value.currentVideoItem?.let {
            repository.invalidateStreamCache(it.id.ifBlank { it.url })
            playVideoInternal(
                video = it,
                openFullscreen = _uiState.value.displayMode == PlayerDisplayMode.FULLSCREEN,
                initialSeekMs = 0L,
                pushCurrentToHistory = false
            )
        }
    }

    fun selectQuality(option: VideoStreamOption) {
        val playback = _uiState.value.streamData ?: return
        val resumePos = exoPlayer.currentPosition.coerceAtLeast(0L)
        val wasPlaying = exoPlayer.playWhenReady
        fallbackStage = 0

        val selected = MediaSourceHelper.buildMediaSource(
            data = playback,
            client = streamHttpClient,
            qualityPref = VideoQualityPreference.AUTO,
            explicitOption = option,
            context = app
        ) ?: return

        exoPlayer.setMediaSource(selected.mediaSource)
        applySubtitleTrackSelection(_uiState.value.activeSubtitle)
        exoPlayer.seekTo(resumePos)
        exoPlayer.setPlaybackSpeed(_uiState.value.playbackSpeed)
        exoPlayer.prepare()
        exoPlayer.playWhenReady = wasPlaying

        _uiState.update {
            it.copy(
                activeQualityLabel = selected.activeLabel,
                activeQualityOption = option,
                streamError = null
            )
        }
        ActivePlayerSnapshotHolder.activeQualityLabel = selected.activeLabel
        ActivePlayerSnapshotHolder.activeQualityOption = option
    }

    fun selectSubtitle(option: SubtitleTrackOption?) {
        ActivePlayerSnapshotHolder.activeSubtitle = option
        _uiState.update { it.copy(activeSubtitle = option) }
        applySubtitleTrackSelection(option)
    }

    private fun applySubtitleTrackSelection(option: SubtitleTrackOption?) {
        val builder = exoPlayer.trackSelectionParameters.buildUpon()
            .clearOverridesOfType(C.TRACK_TYPE_TEXT)

        if (option == null) {
            exoPlayer.trackSelectionParameters = builder
                .setTrackTypeDisabled(C.TRACK_TYPE_TEXT, true)
                .build()
            return
        }

        builder.setTrackTypeDisabled(C.TRACK_TYPE_TEXT, false)
            .setPreferredTextLanguage(option.languageCode)

        val currentTextGroups = exoPlayer.currentTracks.groups
            .filter { it.type == C.TRACK_TYPE_TEXT }

        for (group in currentTextGroups) {
            for (i in 0 until group.length) {
                val format = group.getTrackFormat(i)
                val idMatches = !format.id.isNullOrBlank() && format.id == option.id
                val labelMatches = !format.label.isNullOrBlank() && format.label == option.displayName
                if (idMatches || labelMatches) {
                    builder.addOverride(TrackSelectionOverride(group.mediaTrackGroup, i))
                    exoPlayer.trackSelectionParameters = builder.build()
                    return
                }
            }
        }

        exoPlayer.trackSelectionParameters = builder.build()
    }

    fun setPlaybackSpeed(speed: Float) {
        val clamped = speed.coerceIn(0.25f, 2.0f)
        exoPlayer.setPlaybackSpeed(clamped)
        ActivePlayerSnapshotHolder.playbackSpeed = clamped
        _uiState.update { it.copy(playbackSpeed = clamped) }
    }

    fun addToQueue(video: VideoItem) {
        ActivePlayerSnapshotHolder.queueNavigator.addToQueue(_uiState.value.currentVideoItem, video)
        refreshQueueSnapshot()
    }

    fun removeFromQueue(videoId: String) {
        ActivePlayerSnapshotHolder.queueNavigator.removeFromQueue(videoId)
        refreshQueueSnapshot()
    }

    fun playFromQueue(video: VideoItem) {
        playVideoInternal(
            video = video,
            openFullscreen = _uiState.value.displayMode == PlayerDisplayMode.FULLSCREEN,
            initialSeekMs = 0L,
            pushCurrentToHistory = true
        )
    }

    private fun refreshQueueSnapshot() {
        val currentId = _uiState.value.currentVideoItem?.id.orEmpty()
        val related = _uiState.value.streamData?.relatedVideos.orEmpty()
        val items = ActivePlayerSnapshotHolder.queueNavigator.getUpcomingQueue(currentId, related)
        _uiState.update { it.copy(queueItems = items) }
    }

    fun togglePlayPause() {
        if (exoPlayer.isPlaying) {
            exoPlayer.pause()
        } else {
            PlaybackSessionBridge.notifyMainPlaybackActive()
            PlaybackSessionBridge.ensureMediaSessionConnected(app)
            if (exoPlayer.playbackState == Player.STATE_ENDED) {
                exoPlayer.seekTo(0)
            }
            exoPlayer.play()
        }
    }

    fun pauseForExternalPlayer() {
        if (exoPlayer.isPlaying) {
            exoPlayer.pause()
        }
    }

    fun seekTo(positionMs: Long) {
        val clamped = positionMs.coerceAtLeast(0L)
        exoPlayer.seekTo(clamped)
        _playbackProgress.update { it.copy(currentPositionMs = clamped) }
        _uiState.update { it.copy(currentPositionMs = clamped) }
    }

    fun seekToTimestampAndPlay(positionMs: Long) {
        val clamped = positionMs.coerceAtLeast(0L)
        exoPlayer.seekTo(clamped)
        PlaybackSessionBridge.notifyMainPlaybackActive()
        PlaybackSessionBridge.ensureMediaSessionConnected(app)
        exoPlayer.playWhenReady = true
        exoPlayer.play()
        _playbackProgress.update { it.copy(currentPositionMs = clamped) }
        _uiState.update { it.copy(currentPositionMs = clamped) }
    }

    fun seekBy(deltaMs: Long) {
        val dur = exoPlayer.duration.coerceAtLeast(0L)
        val target = (exoPlayer.currentPosition + deltaMs).coerceIn(0L, if (dur > 0) dur else Long.MAX_VALUE)
        seekTo(target)
    }

    fun setVolume(volume: Float) {
        val clamped = volume.coerceIn(0f, 1f)
        exoPlayer.volume = clamped
        _uiState.update { it.copy(volume = clamped) }
    }

    fun toggleAutoPlayNext() {
        val newValue = !_uiState.value.autoPlayNext
        _uiState.update { it.copy(autoPlayNext = newValue) }
        viewModelScope.launch { settingsRepo.setAutoPlayNext(newValue) }
    }

    fun playNextRelated() {
        val currentId = _uiState.value.currentVideoItem?.id.orEmpty()
        val related = _uiState.value.streamData?.relatedVideos.orEmpty()
        val next = ActivePlayerSnapshotHolder.queueNavigator.pickNext(currentId, related) ?: return
        playVideoInternal(
            video = next,
            openFullscreen = _uiState.value.displayMode == PlayerDisplayMode.FULLSCREEN,
            initialSeekMs = 0L,
            pushCurrentToHistory = true
        )
    }

    fun playPrevious() {
        val prev = ActivePlayerSnapshotHolder.queueNavigator.popPrevious()
        if (prev != null) {
            playVideoInternal(
                video = prev,
                openFullscreen = _uiState.value.displayMode == PlayerDisplayMode.FULLSCREEN,
                initialSeekMs = 0L,
                pushCurrentToHistory = false
            )
        } else {
            seekTo(0L)
        }
    }

    fun setDisplayMode(mode: PlayerDisplayMode) {
        if (mode == PlayerDisplayMode.HIDDEN) {
            extractJob?.cancel()
            trendingBadgeJob?.cancel()
            exoPlayer.stop()
            exoPlayer.clearMediaItems()
            ActivePlayerSnapshotHolder.clear()
            PlaybackSessionBridge.stopServiceAndClearController(app)
            _uiState.update {
                PlayerUiState(
                    autoPlayNext = it.autoPlayNext,
                    volume = it.volume
                )
            }
            updateProgressTickerState()
        } else {
            _uiState.update { it.copy(displayMode = mode) }
            updateProgressTickerState()
        }
    }

    private fun resolveTrendingBadgeAsync(videoId: String, countryCode: String, currentSeq: Long) {
        trendingBadgeJob?.cancel()
        trendingBadgeJob = viewModelScope.launch {
            val badge = withContext(Dispatchers.IO) {
                dataApi.resolveVideoTrendingBadge(videoId, countryCode)
            }
            if (currentSeq == loadSequence) {
                ActivePlayerSnapshotHolder.trendingBadge = badge
                _uiState.update { it.copy(trendingBadge = badge) }
            }
        }
    }

    fun recordCurrentShare() {
        val id = _uiState.value.currentVideoItem?.id.orEmpty()
        if (id.isBlank()) return
        viewModelScope.launch(Dispatchers.IO) {
            db.videoShareDao().incrementShare(id)
        }
    }

    private fun enrichStreamMetadataAsync(resolvedVideoId: String, currentSeq: Long) {
        viewModelScope.launch {
            val apiMeta = withContext(Dispatchers.IO) {
                if (dataApi.isDataApiUsable()) {
                    dataApi.fetchVideoMetadataBatch(listOf(resolvedVideoId)).getOrNull()?.get(resolvedVideoId)
                } else null
            }

            if (apiMeta != null && currentSeq == loadSequence) {
                _uiState.update { st ->
                    val curStream = st.streamData ?: return@update st
                    val resolvedHasExact = apiMeta.hasExactPublishTime || curStream.hasExactPublishTime
                    val resolvedPublishedMs = when {
                        apiMeta.hasExactPublishTime && apiMeta.publishedTimestampMs > 0L -> apiMeta.publishedTimestampMs
                        curStream.hasExactPublishTime && curStream.publishedTimestampMs > 0L -> curStream.publishedTimestampMs
                        apiMeta.publishedTimestampMs > 0L -> apiMeta.publishedTimestampMs
                        else -> curStream.publishedTimestampMs
                    }
                    val resolvedOac = curStream.isOfficialArtistChannel || apiMeta.isOfficialArtistChannel
                    val resolvedVerified = curStream.isChannelVerified || apiMeta.isVerified || resolvedOac
                    val updated = curStream.copy(
                        title = apiMeta.title.ifBlank { curStream.title },
                        description = apiMeta.fullDescription.ifBlank { curStream.description },
                        channelName = apiMeta.channelName.ifBlank { curStream.channelName },
                        channelUrl = curStream.channelUrl.ifBlank { apiMeta.channelUrl },
                        channelAvatarUrl = apiMeta.channelAvatarUrl.ifBlank { curStream.channelAvatarUrl },
                        isChannelVerified = resolvedVerified,
                        isOfficialArtistChannel = resolvedOac,
                        viewCount = if (apiMeta.viewCount >= 0) apiMeta.viewCount else curStream.viewCount,
                        likeCount = if (apiMeta.likeCount >= 0) apiMeta.likeCount else curStream.likeCount,
                        dislikeCount = if (apiMeta.dislikeCount >= 0) apiMeta.dislikeCount else curStream.dislikeCount,
                        commentCount = if (apiMeta.commentCount >= 0) apiMeta.commentCount else curStream.commentCount,
                        uploadDateText = apiMeta.uploadDateText.ifBlank { curStream.uploadDateText },
                        publishedTimestampMs = resolvedPublishedMs,
                        hasExactPublishTime = resolvedHasExact
                    )
                    val updatedVideo = st.currentVideoItem?.let { curVid ->
                        curVid.copy(
                            isOfficialArtistChannel = curVid.isOfficialArtistChannel || resolvedOac,
                            isVerified = curVid.isVerified || resolvedVerified
                        )
                    }
                    ActivePlayerSnapshotHolder.streamData = updated
                    if (updatedVideo != null) {
                        ActivePlayerSnapshotHolder.currentVideoItem = updatedVideo
                    }
                    st.copy(
                        streamData = updated,
                        currentVideoItem = updatedVideo ?: st.currentVideoItem
                    )
                }
            }

            val streamForOac = _uiState.value.streamData
            val channelRef = streamForOac?.channelUrl?.takeIf { it.isNotBlank() }
                ?: _uiState.value.currentVideoItem?.channelUrl?.takeIf { it.isNotBlank() }
            if (!channelRef.isNullOrBlank() && currentSeq == loadSequence) {
                val cid = com.example.data.api.YouTubeDataApiParser.extractChannelId(channelRef)
                val channelName = streamForOac?.channelName
                    ?: _uiState.value.currentVideoItem?.channelName.orEmpty()
                if (cid.startsWith("UC") && !com.example.data.extractor.TopicChannelRules.isTopicChannel(channelName)) {
                    val oacMap = dataApi.resolveOfficialArtistChannels(listOf(cid))
                    val verifiedOac = oacMap[cid] == true
                    if (currentSeq == loadSequence) {
                        _uiState.update { st ->
                            val curStream = st.streamData ?: return@update st
                            val updatedStream = curStream.copy(
                                isOfficialArtistChannel = verifiedOac,
                                isChannelVerified = curStream.isChannelVerified || verifiedOac
                            )
                            val updatedVideo = st.currentVideoItem?.copy(
                                isOfficialArtistChannel = verifiedOac,
                                isVerified = st.currentVideoItem.isVerified || verifiedOac
                            )
                            ActivePlayerSnapshotHolder.streamData = updatedStream
                            if (updatedVideo != null) {
                                ActivePlayerSnapshotHolder.currentVideoItem = updatedVideo
                            }
                            st.copy(
                                streamData = updatedStream,
                                currentVideoItem = updatedVideo ?: st.currentVideoItem
                            )
                        }
                    }
                }
            }

            val streamAfterApi = _uiState.value.streamData
            val needsDislike = (streamAfterApi?.dislikeCount ?: -1L) < 0L
            val needsExactTime = streamAfterApi?.hasExactPublishTime != true
            val needsSuperTitle = streamAfterApi?.featuredHashtags.isNullOrEmpty() &&
                streamAfterApi?.innertubeTrendingLabel.isNullOrBlank()
            val needsEngagement = needsDislike ||
                needsExactTime ||
                needsSuperTitle ||
                (streamAfterApi?.commentCount ?: -1L) < 0L ||
                (streamAfterApi?.likeCount ?: -1L) < 0L ||
                (streamAfterApi?.viewCount ?: -1L) < 0L

            if (needsEngagement) {
                val engagement = withContext(Dispatchers.IO) {
                    VideoEngagementHelper.fetchRealEngagementStats(
                        videoId = resolvedVideoId,
                        httpClient = streamHttpClient,
                        fetchExactPublishTime = needsExactTime
                    )
                }
                if (currentSeq == loadSequence) {
                    _uiState.update { st ->
                        val curStream = st.streamData ?: return@update st
                        val resolvedHasExact = curStream.hasExactPublishTime || engagement.hasExactPublishTime
                        val resolvedPublishedMs = when {
                            curStream.hasExactPublishTime && curStream.publishedTimestampMs > 0L ->
                                curStream.publishedTimestampMs
                            engagement.hasExactPublishTime && engagement.publishedTimestampMs > 0L ->
                                engagement.publishedTimestampMs
                            curStream.publishedTimestampMs > 0L ->
                                curStream.publishedTimestampMs
                            engagement.publishedTimestampMs > 0L ->
                                engagement.publishedTimestampMs
                            else -> -1L
                        }
                        val mergedHashtags = (curStream.featuredHashtags + engagement.superTitleHashtags)
                            .distinctBy { it.lowercase() }
                            .take(3)
                        val updated = curStream.copy(
                            viewCount = if (engagement.viewCount > curStream.viewCount) engagement.viewCount else curStream.viewCount,
                            likeCount = if (curStream.likeCount < 0L && engagement.likeCount >= 0L) engagement.likeCount else curStream.likeCount,
                            dislikeCount = if (curStream.dislikeCount < 0L && engagement.dislikeCount >= 0L) engagement.dislikeCount else curStream.dislikeCount,
                            commentCount = if (curStream.commentCount < 0L && engagement.commentCount >= 0L) engagement.commentCount else curStream.commentCount,
                            publishedTimestampMs = resolvedPublishedMs,
                            hasExactPublishTime = resolvedHasExact,
                            featuredHashtags = mergedHashtags,
                            innertubeTrendingLabel = curStream.innertubeTrendingLabel
                                ?: engagement.superTitleTrendingLabel
                        )
                        ActivePlayerSnapshotHolder.streamData = updated
                        st.copy(streamData = updated)
                    }
                }
            }
        }
    }

    private fun syncCurrentVideoAccountStateAsync(video: VideoItem, currentSeq: Long) {
        if (!accountRepo.isSignedInWithYouTubeSession() || video.id.isBlank()) return
        viewModelScope.launch {
            val state = accountRepo.syncVideoEngagement(
                video = video,
                countryCode = selectedCountryCode.value,
                languageCode = selectedLanguageCode.value
            ) ?: return@launch
            if (currentSeq == loadSequence) {
                state.resolvedChannelId?.takeIf { it.startsWith("UC") }?.let { cid ->
                    _uiState.update { st ->
                        if (st.currentVideoItem?.id == video.id) st.copy(resolvedChannelId = cid) else st
                    }
                }
                commentsController.setCreateCommentParams(video.id, state.createCommentParams)
            }
        }
    }

    fun toggleDislikeLocal() {
        val nextDisliked = !_uiState.value.isDislikedLocally
        _uiState.update { it.copy(isDislikedLocally = nextDisliked) }
        val item = _uiState.value.currentVideoItem ?: return
        if (nextDisliked && isCurrentLiked.value) {
            viewModelScope.launch {
                if (accountRepo.isSignedInWithYouTubeSession()) {
                    accountRepo.toggleVideoLike(
                        video = item,
                        shouldLike = false,
                        countryCode = selectedCountryCode.value,
                        languageCode = selectedLanguageCode.value
                    )
                } else {
                    db.likedVideosDao().unlike(item.id, app.authRepository.currentAccountId())
                }
            }
        }
    }

    fun toggleLikeCurrent() {
        val item = _uiState.value.currentVideoItem ?: return
        val targetLike = !isCurrentLiked.value
        if (targetLike) {
            _uiState.update { it.copy(isDislikedLocally = false) }
        }
        viewModelScope.launch {
            val res = accountRepo.toggleVideoLike(
                video = item,
                shouldLike = targetLike,
                countryCode = selectedCountryCode.value,
                languageCode = selectedLanguageCode.value
            )
            res.onSuccess { liked ->
                _actionMessage.tryEmit(if (liked) "Video bəyənildi" else "Bəyənmə geri götürüldü")
            }.onFailure { err ->
                _actionMessage.tryEmit(err.message ?: "Bəyənmə əməliyyatı uğursuz oldu.")
            }
        }
    }

    fun toggleSubscribeCurrent() {
        val data = _uiState.value.streamData
        val item = _uiState.value.currentVideoItem
        val rawUrl = _uiState.value.resolvedChannelId?.takeIf { it.startsWith("UC") }
            ?: data?.channelUrl?.ifBlank { item?.channelUrl.orEmpty() }
            ?: item?.channelUrl.orEmpty()
        val name = data?.channelName?.ifBlank { item?.channelName.orEmpty() } ?: item?.channelName.orEmpty()
        val avatar = data?.channelAvatarUrl?.ifBlank { item?.channelAvatarUrl.orEmpty() } ?: item?.channelAvatarUrl.orEmpty()
        if (rawUrl.isBlank()) {
            _actionMessage.tryEmit("Kanal məlumatı tapılmadı.")
            return
        }
        val targetSubscribe = !isCurrentSubscribed.value
        viewModelScope.launch {
            val res = accountRepo.toggleChannelSubscription(
                channelUrlOrId = rawUrl,
                channelName = name,
                avatarUrl = avatar,
                shouldSubscribe = targetSubscribe,
                countryCode = selectedCountryCode.value,
                languageCode = selectedLanguageCode.value
            )
            res.onSuccess { subscribed ->
                _actionMessage.tryEmit(if (subscribed) "Abunəsən" else "Abunəlikdən çıxarıldı")
            }.onFailure { err ->
                _actionMessage.tryEmit(err.message ?: "Abunəlik əməliyyatı uğursuz oldu.")
            }
        }
    }

    fun openPlaylistPickerForCurrent() {
        val video = _uiState.value.currentVideoItem ?: return
        if (!accountRepo.isSignedInWithYouTubeSession()) return
        viewModelScope.launch {
            accountRepo.syncPlaylistsForVideo(
                video = video,
                countryCode = selectedCountryCode.value,
                languageCode = selectedLanguageCode.value
            ).onFailure { err ->
                _actionMessage.tryEmit(err.message ?: "Pleylistlər sinxronizasiya edilə bilmədi.")
            }
        }
    }

    fun toggleVideoInPlaylist(playlist: UserPlaylistEntity, video: VideoItem, shouldAdd: Boolean) {
        viewModelScope.launch {
            val res = accountRepo.toggleVideoInPlaylist(
                playlist = playlist,
                video = video,
                shouldAdd = shouldAdd,
                countryCode = selectedCountryCode.value,
                languageCode = selectedLanguageCode.value
            )
            res.onSuccess { added ->
                _actionMessage.tryEmit(
                    if (added) "\"${playlist.name}\" pleylistinə əlavə edildi"
                    else "\"${playlist.name}\" pleylistindən silindi"
                )
            }.onFailure { err ->
                _actionMessage.tryEmit(err.message ?: "Pleylist əməliyyatı uğursuz oldu.")
            }
        }
    }

    fun addVideoToPlaylist(playlistId: Long, video: VideoItem) {
        viewModelScope.launch {
            val pl = db.playlistDao().getById(playlistId) ?: return@launch
            toggleVideoInPlaylist(pl, video, shouldAdd = true)
        }
    }

    fun createPlaylistAndAdd(name: String, video: VideoItem) {
        if (name.isBlank()) return
        viewModelScope.launch {
            val res = accountRepo.createPlaylist(
                name = name.trim(),
                initialVideo = video,
                countryCode = selectedCountryCode.value,
                languageCode = selectedLanguageCode.value
            )
            res.onSuccess { pl ->
                _actionMessage.tryEmit("\"${pl.name}\" yaradıldı və video əlavə edildi")
            }.onFailure { err ->
                _actionMessage.tryEmit(err.message ?: "Pleylist yaradıla bilmədi.")
            }
        }
    }

    fun loadComments(videoIdOrUrl: String, loadMore: Boolean = false) {
        if (loadMore) {
            commentsController.loadMore()
        } else {
            commentsController.loadInitial(videoIdOrUrl)
        }
    }

    fun selectCommentFilter(filter: CommentFilter) {
        commentsController.selectFilter(filter)
    }

    fun openCommentTopic(topic: CommentTopicModel) {
        commentsController.openTopic(topic)
    }

    fun closeCommentTopic() {
        commentsController.closeSelectedTopic()
    }

    fun toggleCommentReplies(comment: CommentModel) {
        commentsController.toggleReplies(comment)
    }

    fun loadMoreCommentReplies(comment: CommentModel) {
        commentsController.loadMoreReplies(comment)
    }

    fun retryComments() {
        commentsController.retryActive()
    }

    fun submitComment(text: String) {
        commentsController.submitComment(text)
    }

    fun startReplyingToComment(comment: CommentModel) {
        commentsController.startReplyingTo(comment)
    }

    fun cancelReplyingToComment() {
        commentsController.cancelReplyingTo()
    }

    fun deleteComment(comment: CommentModel, parentCommentId: String? = null) {
        commentsController.deleteComment(comment, parentCommentId)
    }

    fun clearCommentFeedback() {
        commentsController.clearActionFeedback()
    }

    fun openLiveChat() {
        liveChatController.openChat { exoPlayer.currentPosition.coerceAtLeast(0L) }
    }

    fun closeLiveChat() {
        liveChatController.closeChat()
    }

    fun selectLiveChatFilter(filter: LiveChatFilter) {
        liveChatController.selectFilter(filter) { exoPlayer.currentPosition.coerceAtLeast(0L) }
    }

    fun loadMoreLiveChatReplay() {
        liveChatController.loadMoreReplay { exoPlayer.currentPosition.coerceAtLeast(0L) }
    }

    fun retryLiveChat() {
        liveChatController.retry { exoPlayer.currentPosition.coerceAtLeast(0L) }
    }

    fun sendLiveChatMessage(text: String) {
        liveChatController.sendMessage(text) { exoPlayer.currentPosition.coerceAtLeast(0L) }
    }

    fun clearLiveChatSendError() {
        liveChatController.clearSendError()
    }

    fun askAiQuestion(prompt: String, videoTitle: String) {
        if (prompt.isBlank()) return
        val userMsg = "user" to prompt
        _uiState.update {
            it.copy(
                aiChatMessages = it.aiChatMessages + userMsg,
                aiLoading = true,
                aiError = null
            )
        }
        viewModelScope.launch {
            delay(400)
            val lower = prompt.lowercase()
            val answer = when {
                lower.contains("xülasə") || lower.contains("özət") || lower.contains("haqqında") ->
                    "'$videoTitle' videosu izləyicilər tərəfindən çox bəyənilən və populyar məzmunlardan biridir. Videoda qeyd olunan əsas mövzu yüksək keyfiyyətli təqdimat və vizual estetikadır."
                lower.contains("kim") || lower.contains("müəllif") || lower.contains("kanal") ->
                    "Bu video rəsmi olaraq təsdiqlənmiş kanal tərəfindən yayımlanıb və yüksək baxış sayına malikdir."
                lower.contains("nə üçün") || lower.contains("səbəb") ->
                    "Bu məzmunun populyarlığı onun unikal üslubu və musiqi/video sinxronizasiyasının mükəmməl olması ilə əlaqədardır."
                else ->
                    "'$videoTitle' ilə bağlı sualınıza əsasən: Bu video haqqında ən son məlumatlar göstərilir. Əlavə olaraq izləyici şərhlərini və bəyənmə statistikasını yoxlaya bilərsiniz."
            }
            _uiState.update {
                it.copy(
                    aiChatMessages = it.aiChatMessages + ("model" to answer),
                    aiLoading = false
                )
            }
        }
    }

    private fun resolveEffectiveQuality(userPref: VideoQualityPreference): VideoQualityPreference {
        if (userPref != VideoQualityPreference.AUTO) return userPref
        val params = app.remoteConfigManager.snapshot.value.config.parameters
        if (params.enableDataSaverMode) {
            return VideoQualityPreference.Q_360P
        }
        val overrideName = params.defaultQualityOverride?.trim()
        if (!overrideName.isNullOrBlank()) {
            VideoQualityPreference.entries.firstOrNull {
                it.name.equals(overrideName, ignoreCase = true)
            }?.let { return it }
        }
        return userPref
    }

    override fun onCleared() {
        super.onCleared()
        progressJob?.cancel()
        extractJob?.cancel()
        exoPlayer.removeListener(playerListener)
        PlaybackSessionBridge.unregisterNavigationHandlers()
        // Intentionally do NOT release shared exoPlayer so background playback continues seamlessly.
    }

    companion object {
        private const val TAG = "YouTubeGoPlayer"
    }
}
