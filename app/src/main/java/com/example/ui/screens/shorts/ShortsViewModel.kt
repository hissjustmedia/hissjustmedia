package com.example.ui.screens.shorts

import android.app.Application
import android.os.Handler
import android.os.Looper
import androidx.annotation.OptIn
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.VideoSize
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.DefaultLoadControl
import androidx.media3.exoplayer.ExoPlayer
import com.example.YouTubeGoApp
import com.example.data.api.SoundTrendItem
import com.example.data.api.YoutubeServiceException
import com.example.data.extractor.ChannelInnertubeHelper
import com.example.data.extractor.VideoEngagementHelper
import com.example.data.local.LikedVideoEntity
import com.example.data.local.PlaylistVideoEntity
import com.example.data.local.SubscribedChannelEntity
import com.example.data.local.UserPlaylistEntity
import com.example.data.model.CommentFilter
import com.example.data.model.CommentModel
import com.example.data.model.CommentTopicModel
import com.example.data.model.CommentsUiState
import com.example.data.model.CommunityPostModel
import com.example.data.model.VideoItem
import com.example.data.model.VideoQualityPreference
import com.example.player.CommentsSectionController
import com.example.player.MediaSourceHelper
import com.example.player.PlaybackSessionBridge
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

data class PendingShortsLaunch(
    val initialVideo: VideoItem,
    val queue: List<VideoItem>,
    val launchNonce: Long,
    val offlineDownloadsByVideoId: Map<String, com.example.data.local.DownloadEntity> = emptyMap()
)

object PendingShortsLaunchHolder {
    @Volatile
    private var pending: PendingShortsLaunch? = null
    private var nonceCounter = 0L

    @Synchronized
    fun set(initialVideo: VideoItem, queue: List<VideoItem>): Long {
        nonceCounter++
        pending = PendingShortsLaunch(
            initialVideo = initialVideo,
            queue = queue,
            launchNonce = nonceCounter
        )
        return nonceCounter
    }

    @Synchronized
    fun setOffline(
        download: com.example.data.local.DownloadEntity,
        allOfflineShorts: List<com.example.data.local.DownloadEntity>
    ): Long {
        nonceCounter++
        val allMapped = allOfflineShorts
            .filter {
                it.isShort &&
                    it.mediaType == com.example.data.download.DownloadMediaType.VIDEO_MP4.storageValue &&
                    it.localFilePath.isNotBlank() &&
                    java.io.File(it.localFilePath).exists()
            }
        val toVideo: (com.example.data.local.DownloadEntity) -> VideoItem = { dl ->
            val thumb = dl.localThumbnailPath
                .takeIf { it.isNotBlank() && java.io.File(it).exists() }
                ?: dl.thumbnailSourceUrl
            VideoItem(
                id = dl.videoId,
                url = "https://www.youtube.com/shorts/${dl.videoId}",
                title = dl.title,
                channelName = dl.channelName,
                channelUrl = dl.channelUrl,
                channelAvatarUrl = dl.channelAvatarUrl,
                thumbnailUrl = thumb,
                viewCount = -1L,
                viewCountText = "Oflayn",
                uploadDateText = dl.qualityLabel,
                durationSeconds = dl.durationSeconds,
                durationText = dl.durationText,
                isShort = true,
                aspectRatio = dl.aspectRatio.takeIf { it > 0.1f } ?: (9f / 16f)
            )
        }
        val initial = toVideo(download)
        val queue = allMapped.filter { it.videoId != download.videoId }.map(toVideo)
        val downloadMap = (listOf(download) + allMapped).associateBy { it.videoId }

        pending = PendingShortsLaunch(
            initialVideo = initial,
            queue = queue,
            launchNonce = nonceCounter,
            offlineDownloadsByVideoId = downloadMap
        )
        return nonceCounter
    }

    @Synchronized
    fun consume(expectedNonce: Long): PendingShortsLaunch? {
        val current = pending ?: return null
        if (current.launchNonce != expectedNonce) return null
        pending = null
        return current
    }
}

data class ShortsUiState(
    val videos: List<VideoItem> = emptyList(),
    val isLoading: Boolean = true,
    val isLoadingMore: Boolean = false,
    val errorMessage: String? = null,
    val hasMore: Boolean = true,
    val activeIndex: Int = 0,
    val pendingScrollIndex: Int = 0,
    val scrollTriggerNonce: Long = 0L,
    val activeVideoAspectRatio: Float? = null,
    val isActivePlaying: Boolean = false,
    val isActiveBuffering: Boolean = false,
    val activeError: String? = null,
    val shortsAutoPlay: Boolean = true,
    val likedIds: Set<String> = emptySet(),
    val dislikedIds: Set<String> = emptySet(),
    val shareCounts: Map<String, Long> = emptyMap(),
    val selectedGeminiVideo: VideoItem? = null,
    val geminiSummaryText: String? = null,
    val isGeminiLoading: Boolean = false,
    val comments: List<CommentModel> = emptyList(),
    val commentsLoading: Boolean = false,
    val commentsDisabled: Boolean = false,
    val commentsNextPageToken: String? = null
)

@OptIn(UnstableApi::class)
class ShortsViewModel(application: Application) : AndroidViewModel(application) {

    private val app = application as YouTubeGoApp
    private val repository = app.newPipeRepository
    private val dataApi = app.dataApiRepository
    private val youtubeService = app.youtubeService
    private val db = app.database
    private val accountRepo = app.accountRepository
    private val settingsRepo = app.settingsRepository
    private val okHttpClient = app.downloader.streamClient

    private val _uiState = MutableStateFlow(ShortsUiState())
    val uiState: StateFlow<ShortsUiState> = _uiState.asStateFlow()

    private val _actionMessage = MutableSharedFlow<String>(extraBufferCapacity = 8)
    val actionMessage: SharedFlow<String> = _actionMessage.asSharedFlow()

    val isSyncingPlaylists: StateFlow<Boolean> = accountRepo.isSyncingPlaylists

    val isSignedInForAccountActions: Boolean
        get() = accountRepo.isSignedInWithYouTubeSession()

    private val _activeTopTab = MutableStateFlow(ShortsTopTab.FOR_YOU)
    val activeTopTab: StateFlow<ShortsTopTab> = _activeTopTab.asStateFlow()

    private val _followingState = MutableStateFlow(FollowingFeedUiState())
    val followingState: StateFlow<FollowingFeedUiState> = _followingState.asStateFlow()

    private val _communityState = MutableStateFlow(CommunityFeedUiState())
    val communityState: StateFlow<CommunityFeedUiState> = _communityState.asStateFlow()

    private val _liveState = MutableStateFlow(LiveFeedUiState())
    val liveState: StateFlow<LiveFeedUiState> = _liveState.asStateFlow()

    private val _soundTrendsState = MutableStateFlow(SoundTrendsUiState())
    val soundTrendsState: StateFlow<SoundTrendsUiState> = _soundTrendsState.asStateFlow()

    private val commentsController = CommentsSectionController(
        scope = viewModelScope,
        dataApi = dataApi,
        newPipeRepository = repository,
        countryCodeProvider = { countryCode },
        languageCodeProvider = { languageCode },
        accountRepository = accountRepo,
        onLegacyCommentsSync = { cState ->
            _uiState.update {
                it.copy(
                    comments = cState.activeComments,
                    commentsLoading = cState.activeLoading,
                    commentsDisabled = cState.commentsDisabled,
                    commentsNextPageToken = if (cState.activeHasMore) "more" else null
                )
            }
        }
    )

    val commentsState: StateFlow<CommentsUiState> = commentsController.state

    val playlists: StateFlow<List<UserPlaylistEntity>> = app.authRepository.activeAccountId
        .flatMapLatest { accountId -> db.playlistDao().observePlaylists(accountId) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val savedVideoIds: StateFlow<Set<String>> = app.authRepository.activeAccountId
        .flatMapLatest { accountId -> db.playlistDao().observeSavedVideoIds(accountId) }
        .map { it.toSet() }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptySet())

    val savedVideoCounts: StateFlow<Map<String, Int>> = app.authRepository.activeAccountId
        .flatMapLatest { accountId -> db.playlistDao().observeSavedVideoCounts(accountId) }
        .map { rows -> rows.associate { it.videoId to it.saveCount } }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyMap())

    val shortsPlayer: ExoPlayer = ExoPlayer.Builder(application)
        .setLoadControl(
            DefaultLoadControl.Builder()
                .setBufferDurationsMs(3_000, 15_000, 400, 800)
                .build()
        )
        .setAudioAttributes(
            AudioAttributes.Builder()
                .setContentType(C.AUDIO_CONTENT_TYPE_MOVIE)
                .setUsage(C.USAGE_MEDIA)
                .build(),
            true
        )
        .build()

    private var nextPageToken: String? = null
    private var countryCode = "AZ"
    private var languageCode = "az"
    private var currentlyLoadedUrl: String? = null
    private var isTabVisible = false
    private var isStandaloneSession = false
    private var extractJob: Job? = null
    private var loadFeedJob: Job? = null
    private var followingJob: Job? = null
    private var communityJob: Job? = null
    private var liveJob: Job? = null
    private var soundTrendsJob: Job? = null
    private var hasExplicitSessionQueue = false
    private var pinnedHeadVideo: VideoItem? = null
    private var shortFallbackAttempted = false
    private val enrichedShortIds = mutableSetOf<String>()
    private val offlineDownloadsByVideoId = mutableMapOf<String, com.example.data.local.DownloadEntity>()
    private var latestSubscriptions: List<SubscribedChannelEntity> = emptyList()
    private val communityContinuations = linkedMapOf<String, String>()
    private val advanceCallbacks = mutableMapOf<ShortsTopTab, (() -> Unit)?>()
    private val mainHandler = Handler(Looper.getMainLooper())
    private val stopForMainPlaybackListener: () -> Unit = {
        mainHandler.post {
            if (isTabVisible || shortsPlayer.isPlaying || shortsPlayer.playWhenReady) {
                setTabVisibility(false)
            }
        }
    }

    private val listener = object : Player.Listener {
        override fun onIsPlayingChanged(isPlaying: Boolean) {
            _uiState.update { it.copy(isActivePlaying = isPlaying) }
        }

        override fun onVideoSizeChanged(videoSize: VideoSize) {
            if (videoSize.width > 0 && videoSize.height > 0) {
                val ratio = (videoSize.width.toFloat() * videoSize.pixelWidthHeightRatio) / videoSize.height.toFloat()
                if (ratio > 0.1f) {
                    _uiState.update { it.copy(activeVideoAspectRatio = ratio) }
                }
            }
        }

        override fun onPlaybackStateChanged(playbackState: Int) {
            _uiState.update { it.copy(isActiveBuffering = playbackState == Player.STATE_BUFFERING) }
            if (playbackState == Player.STATE_ENDED && isTabVisible) {
                val currentTab = if (isStandaloneSession) ShortsTopTab.FOR_YOU else _activeTopTab.value
                if (_uiState.value.shortsAutoPlay) {
                    advanceCallbacks[currentTab]?.invoke()
                } else {
                    shortsPlayer.seekTo(0)
                    shortsPlayer.play()
                }
            }
        }

        override fun onPlayerError(error: PlaybackException) {
            val activeVideo = currentPlayableVideoForActiveTab()
            if (!shortFallbackAttempted && activeVideo != null && isTabVisible) {
                shortFallbackAttempted = true
                val targetUrl = activeVideo.url
                val targetId = activeVideo.id.ifBlank { targetUrl }
                repository.invalidateStreamCache(targetId)
                _uiState.update { it.copy(isActiveBuffering = true, activeError = null) }
                extractJob?.cancel()
                extractJob = viewModelScope.launch {
                    val fallback = repository.reExtractWithClientFallback(targetId)
                    if (!isTabVisible || currentlyLoadedUrl != targetUrl) return@launch
                    val stream = fallback.getOrNull()
                    val sourceResult = stream?.let {
                        MediaSourceHelper.buildMediaSource(
                            data = it,
                            client = okHttpClient,
                            qualityPref = VideoQualityPreference.AUTO,
                            context = app
                        )
                    }
                    if (sourceResult != null) {
                        shortsPlayer.setMediaSource(sourceResult.mediaSource)
                        shortsPlayer.prepare()
                        shortsPlayer.playWhenReady = true
                    } else {
                        _uiState.update {
                            it.copy(
                                isActiveBuffering = false,
                                isActivePlaying = false,
                                activeError = fallback.exceptionOrNull()?.message ?: "Short oynadıla bilmədi."
                            )
                        }
                    }
                }
                return
            }
            _uiState.update {
                it.copy(
                    isActiveBuffering = false,
                    isActivePlaying = false,
                    activeError = "Short oynadıla bilmədi."
                )
            }
        }
    }

    init {
        shortsPlayer.addListener(listener)
        PlaybackSessionBridge.addOnMainPlaybackStartedListener(stopForMainPlaybackListener)

        viewModelScope.launch {
            app.authRepository.activeAccountId
                .flatMapLatest { accountId -> db.likedVideosDao().observeAll(accountId) }
                .map { list -> list.map { it.videoId }.toSet() }
                .collect { liked -> _uiState.update { it.copy(likedIds = liked) } }
        }

        viewModelScope.launch {
            db.videoShareDao().observeAll()
                .map { list -> list.associate { it.videoId to it.shareCount } }
                .collect { shares -> _uiState.update { it.copy(shareCounts = shares) } }
        }

        viewModelScope.launch {
            app.authRepository.activeAccountId
                .flatMapLatest { accountId -> db.subscriptionDao().observeAll(accountId) }
                .collect { subs ->
                val changed = subs.map { it.channelUrl } != latestSubscriptions.map { it.channelUrl }
                latestSubscriptions = subs
                _followingState.update { it.copy(hasSubscriptions = subs.isNotEmpty()) }
                if (subs.isEmpty()) {
                    followingJob?.cancel()
                    _followingState.update {
                        it.copy(
                            videos = emptyList(),
                            isLoading = false,
                            hasLoadedOnce = true,
                            hasSubscriptions = false,
                            errorMessage = null,
                            activeIndex = 0
                        )
                    }
                    if (!isStandaloneSession && _activeTopTab.value == ShortsTopTab.FOLLOWING) {
                        pauseAndResetPlayer()
                    }
                } else if (changed || !_followingState.value.hasLoadedOnce) {
                    if (_activeTopTab.value == ShortsTopTab.FOLLOWING || changed) {
                        loadFollowingShorts(forceRefresh = true)
                    }
                }
            }
        }

        viewModelScope.launch {
            settingsRepo.settingsFlow
                .map { Triple(it.countryCode, it.languageCode, it.shortsAutoPlay) }
                .distinctUntilChanged()
                .collect { (country, lang, autoPlay) ->
                    val localeChanged = country != countryCode || lang != languageCode
                    countryCode = country
                    languageCode = lang
                    _uiState.update { it.copy(shortsAutoPlay = autoPlay) }
                    if ((!hasExplicitSessionQueue && _uiState.value.videos.isEmpty()) ||
                        (localeChanged && !hasExplicitSessionQueue)
                    ) {
                        loadShorts(reset = true)
                    }
                }
        }
    }

    fun setAdvanceCallback(callback: (() -> Unit)?) {
        advanceCallbacks[ShortsTopTab.FOR_YOU] = callback
    }

    fun setAdvanceCallbackForTab(tab: ShortsTopTab, callback: (() -> Unit)?) {
        advanceCallbacks[tab] = callback
    }

    fun selectTopTab(tab: ShortsTopTab) {
        if (isStandaloneSession) return
        val previous = _activeTopTab.value
        if (previous != tab) {
            // Pause and clear old tab's playback immediately before switching
            pauseAndResetPlayer()
            _activeTopTab.value = tab
        }

        when (tab) {
            ShortsTopTab.FOR_YOU -> {
                if (_uiState.value.videos.isEmpty() && !_uiState.value.isLoading) {
                    loadShorts(reset = true)
                } else if (isTabVisible) {
                    currentPlayableVideoForActiveTab()?.let { playActiveShort(it) }
                }
            }
            ShortsTopTab.FOLLOWING -> {
                if (!latestSubscriptions.isEmpty() && !_followingState.value.hasLoadedOnce && !_followingState.value.isLoading) {
                    loadFollowingShorts(forceRefresh = false)
                } else if (isTabVisible) {
                    currentPlayableVideoForActiveTab()?.let { playActiveShort(it) }
                }
            }
            ShortsTopTab.COMMUNITY -> {
                pauseAndResetPlayer()
                if (!_communityState.value.hasLoadedOnce && !_communityState.value.isLoading) {
                    loadCommunityFeed(forceRefresh = false)
                }
            }
        }
    }

    fun openShortSession(
        initialVideo: VideoItem,
        queue: List<VideoItem>,
        offlineDownloads: Map<String, com.example.data.local.DownloadEntity> = emptyMap()
    ) {
        isStandaloneSession = true
        loadFeedJob?.cancel()
        extractJob?.cancel()
        offlineDownloadsByVideoId.clear()
        offlineDownloadsByVideoId.putAll(offlineDownloads)
        hasExplicitSessionQueue = true
        val normalizedInitial = initialVideo.copy(
            isShort = true,
            url = "https://www.youtube.com/shorts/${initialVideo.id}"
        )
        pinnedHeadVideo = normalizedInitial
        nextPageToken = null
        currentlyLoadedUrl = null

        val normalizedQueue = queue
            .filter { it.id.isNotBlank() && it.id != normalizedInitial.id }
            .map { v ->
                v.copy(
                    isShort = true,
                    url = "https://www.youtube.com/shorts/${v.id}"
                )
            }
        val merged = (listOf(normalizedInitial) + normalizedQueue).distinctBy { it.id }

        _uiState.update { curr ->
            curr.copy(
                videos = merged,
                isLoading = false,
                isLoadingMore = false,
                errorMessage = null,
                hasMore = offlineDownloads.isEmpty(),
                activeIndex = 0,
                pendingScrollIndex = 0,
                scrollTriggerNonce = curr.scrollTriggerNonce + 1L,
                activeVideoAspectRatio = normalizedInitial.aspectRatio ?: (9f / 16f),
                activeError = null
            )
        }

        if (isTabVisible) {
            playActiveShort(normalizedInitial)
        }
        if (merged.size < 8 && offlineDownloads.isEmpty()) {
            loadShorts(reset = false)
        }
    }

    fun injectInitialShort(video: VideoItem) {
        val normalized = video.copy(
            isShort = true,
            url = "https://www.youtube.com/shorts/${video.id}"
        )
        pinnedHeadVideo = normalized
        val current = _uiState.value.videos
        val existingIdx = current.indexOfFirst { it.id == normalized.id }
        val updatedList = if (existingIdx >= 0) {
            listOf(normalized) + current.filterNot { it.id == normalized.id }
        } else {
            listOf(normalized) + current
        }
        currentlyLoadedUrl = null
        _uiState.update {
            it.copy(
                videos = updatedList,
                isLoading = false,
                errorMessage = null,
                activeIndex = 0,
                pendingScrollIndex = 0,
                scrollTriggerNonce = it.scrollTriggerNonce + 1L,
                activeVideoAspectRatio = normalized.aspectRatio,
                activeError = null
            )
        }
        if (isTabVisible && (isStandaloneSession || _activeTopTab.value == ShortsTopTab.FOR_YOU)) {
            playActiveShort(normalized)
        }
    }

    fun setTabVisibility(visible: Boolean) {
        isTabVisible = visible
        if (!visible) {
            extractJob?.cancel()
            shortsPlayer.pause()
        } else {
            val active = currentPlayableVideoForActiveTab()
            if (active != null) {
                playActiveShort(active)
            } else {
                shortsPlayer.pause()
            }
        }
    }

    fun onPageSelected(index: Int) {
        val videos = _uiState.value.videos
        if (index !in videos.indices) return
        val selected = videos[index]
        _uiState.update {
            it.copy(
                activeIndex = index,
                activeError = null,
                activeVideoAspectRatio = selected.aspectRatio
            )
        }

        if (index >= videos.size - 3 && _uiState.value.hasMore && !_uiState.value.isLoadingMore) {
            loadShorts(reset = false)
        }

        if (isTabVisible && (isStandaloneSession || _activeTopTab.value == ShortsTopTab.FOR_YOU)) {
            playActiveShort(selected)
            val nextVideo = videos.getOrNull(index + 1)
            if (nextVideo != null) {
                viewModelScope.launch(Dispatchers.IO) {
                    runCatching { repository.extractStream(nextVideo.id.ifBlank { nextVideo.url }) }
                }
            }
        }
    }

    fun onFollowingPageSelected(index: Int) {
        val videos = _followingState.value.videos
        if (index !in videos.indices) return
        val selected = videos[index]
        _followingState.update { it.copy(activeIndex = index) }
        _uiState.update {
            it.copy(
                activeError = null,
                activeVideoAspectRatio = selected.aspectRatio
            )
        }
        if (isTabVisible && !isStandaloneSession && _activeTopTab.value == ShortsTopTab.FOLLOWING) {
            playActiveShort(selected)
            val nextVideo = videos.getOrNull(index + 1)
            if (nextVideo != null) {
                viewModelScope.launch(Dispatchers.IO) {
                    runCatching { repository.extractStream(nextVideo.id.ifBlank { nextVideo.url }) }
                }
            }
        }
    }

    fun retryActiveShortForTab(tab: ShortsTopTab) {
        if (tab == ShortsTopTab.FOR_YOU) {
            onPageSelected(_uiState.value.activeIndex)
        } else if (tab == ShortsTopTab.FOLLOWING) {
            onFollowingPageSelected(_followingState.value.activeIndex)
        }
    }

    fun togglePlayPause() {
        if (shortsPlayer.isPlaying) {
            shortsPlayer.pause()
        } else {
            if (shortsPlayer.playbackState == Player.STATE_ENDED) {
                shortsPlayer.seekTo(0)
            }
            shortsPlayer.play()
        }
    }

    private fun currentPlayableVideoForActiveTab(): VideoItem? {
        if (isStandaloneSession) {
            return _uiState.value.videos.getOrNull(_uiState.value.activeIndex)
        }
        return when (_activeTopTab.value) {
            ShortsTopTab.FOR_YOU -> _uiState.value.videos.getOrNull(_uiState.value.activeIndex)
            ShortsTopTab.FOLLOWING -> _followingState.value.videos.getOrNull(_followingState.value.activeIndex)
            ShortsTopTab.COMMUNITY -> null
        }
    }

    private fun pauseAndResetPlayer() {
        extractJob?.cancel()
        shortsPlayer.pause()
        shortsPlayer.stop()
        shortsPlayer.clearMediaItems()
        currentlyLoadedUrl = null
        _uiState.update {
            it.copy(
                isActivePlaying = false,
                isActiveBuffering = false,
                activeError = null
            )
        }
    }

    private fun playActiveShort(video: VideoItem) {
        if (currentlyLoadedUrl == video.url && shortsPlayer.mediaItemCount > 0) {
            if (!shortsPlayer.isPlaying) {
                shortsPlayer.playWhenReady = true
            }
            return
        }

        extractJob?.cancel()
        shortFallbackAttempted = false
        shortsPlayer.stop()
        shortsPlayer.clearMediaItems()
        currentlyLoadedUrl = video.url
        _uiState.update {
            it.copy(
                isActiveBuffering = true,
                activeError = null,
                activeVideoAspectRatio = video.aspectRatio
            )
        }

        val offlineEntry = offlineDownloadsByVideoId[video.id]
        if (offlineEntry != null && offlineEntry.localFilePath.isNotBlank() &&
            java.io.File(offlineEntry.localFilePath).exists()
        ) {
            val offlineData = buildOfflineStreamData(offlineEntry)
            val sourceResult = MediaSourceHelper.buildMediaSource(
                data = offlineData,
                client = okHttpClient,
                qualityPref = VideoQualityPreference.AUTO,
                context = app
            )
            if (sourceResult != null) {
                _uiState.update {
                    it.copy(
                        activeVideoAspectRatio = offlineEntry.aspectRatio.takeIf { r -> r > 0.1f } ?: (9f / 16f),
                        isActiveBuffering = false
                    )
                }
                shortsPlayer.setMediaSource(sourceResult.mediaSource)
                shortsPlayer.prepare()
                shortsPlayer.playWhenReady = true
                return
            }
        }

        enrichShortEngagementStats(video)
        syncShortAccountEngagement(video)

        extractJob = viewModelScope.launch {
            repository.extractStream(video.id.ifBlank { video.url })
                .onSuccess { stream ->
                    if (!isTabVisible || currentlyLoadedUrl != video.url) return@onSuccess
                    val sourceResult = MediaSourceHelper.buildMediaSource(
                        data = stream,
                        client = okHttpClient,
                        qualityPref = VideoQualityPreference.AUTO,
                        context = app
                    )
                    if (sourceResult == null) {
                        _uiState.update {
                            it.copy(
                                isActiveBuffering = false,
                                activeError = "Video stream tapılmadı."
                            )
                        }
                    } else {
                        shortsPlayer.setMediaSource(sourceResult.mediaSource)
                        shortsPlayer.prepare()
                        shortsPlayer.playWhenReady = true
                    }
                }
                .onFailure { err ->
                    val offlineDb = db.downloadDao().getCompletedForVideo(video.id)
                        .firstOrNull { dl ->
                            dl.mediaType == com.example.data.download.DownloadMediaType.VIDEO_MP4.storageValue &&
                                dl.localFilePath.isNotBlank() &&
                                java.io.File(dl.localFilePath).exists()
                        }
                    if (offlineDb != null && isTabVisible && currentlyLoadedUrl == video.url) {
                        offlineDownloadsByVideoId[video.id] = offlineDb
                        val sourceResult = MediaSourceHelper.buildMediaSource(
                            data = buildOfflineStreamData(offlineDb),
                            client = okHttpClient,
                            qualityPref = VideoQualityPreference.AUTO,
                            context = app
                        )
                        if (sourceResult != null) {
                            _uiState.update {
                                it.copy(
                                    activeVideoAspectRatio = offlineDb.aspectRatio.takeIf { r -> r > 0.1f } ?: (9f / 16f),
                                    isActiveBuffering = false,
                                    activeError = null
                                )
                            }
                            shortsPlayer.setMediaSource(sourceResult.mediaSource)
                            shortsPlayer.prepare()
                            shortsPlayer.playWhenReady = true
                            return@onFailure
                        }
                    }
                    _uiState.update {
                        it.copy(
                            isActiveBuffering = false,
                            activeError = err.message ?: "Yükləmə xətası."
                        )
                    }
                }
        }
    }

    private fun buildOfflineStreamData(download: com.example.data.local.DownloadEntity): com.example.data.model.StreamPlaybackData {
        return com.example.data.model.StreamPlaybackData(
            videoId = download.videoId,
            url = "https://www.youtube.com/shorts/${download.videoId}",
            title = download.title,
            description = "",
            channelName = download.channelName,
            channelUrl = download.channelUrl,
            channelAvatarUrl = download.channelAvatarUrl,
            isChannelVerified = false,
            subscriberCount = -1L,
            viewCount = -1L,
            likeCount = -1L,
            uploadDateText = download.qualityLabel,
            durationSeconds = download.durationSeconds,
            thumbnailUrl = download.localThumbnailPath.ifBlank { download.thumbnailSourceUrl },
            isLive = false,
            isShort = true,
            muxedStreams = emptyList(),
            videoOnlyStreams = emptyList(),
            audioStreams = emptyList(),
            hlsUrl = null,
            dashMpdUrl = null,
            relatedVideos = emptyList(),
            localFilePath = download.localFilePath,
            isOfflinePlayback = true
        )
    }

    fun loadShorts(reset: Boolean) {
        val state = _uiState.value
        if (!reset && (state.isLoading || state.isLoadingMore || !state.hasMore)) return

        if (reset) {
            loadFeedJob?.cancel()
            hasExplicitSessionQueue = false
        }
        val seenIds = if (reset) emptySet() else state.videos.map { it.id }.toSet()

        loadFeedJob = viewModelScope.launch {
            _uiState.update {
                if (reset) it.copy(isLoading = true, errorMessage = null)
                else it.copy(isLoadingMore = true)
            }
            repository.fetchGenuineShortsFeed(
                countryCode = countryCode,
                languageCode = languageCode,
                pageToken = if (reset) null else nextPageToken,
                dataApiRepository = dataApi,
                seenIds = seenIds
            )
                .onSuccess { res ->
                    nextPageToken = res.nextPageToken
                    _uiState.update { curr ->
                        val head = if (reset) pinnedHeadVideo else null
                        val merged = if (reset) {
                            (listOfNotNull(head) + res.videos).distinctBy { it.id }
                        } else {
                            (curr.videos + res.videos).distinctBy { it.id }
                        }
                        curr.copy(
                            videos = merged,
                            isLoading = false,
                            isLoadingMore = false,
                            hasMore = res.hasMore && !res.nextPageToken.isNullOrBlank(),
                            errorMessage = if (merged.isEmpty()) "Shorts videoları tapılmadı." else null
                        )
                    }
                    if (reset && isTabVisible && (isStandaloneSession || _activeTopTab.value == ShortsTopTab.FOR_YOU)) {
                        _uiState.value.videos.getOrNull(_uiState.value.activeIndex)?.let { playActiveShort(it) }
                    }
                }
                .onFailure { err ->
                    _uiState.update { curr ->
                        curr.copy(
                            isLoading = false,
                            isLoadingMore = false,
                            errorMessage = if (curr.videos.isEmpty()) {
                                err.message ?: "Shorts yüklənə bilmədi."
                            } else null
                        )
                    }
                }
        }
    }

    fun loadFollowingShorts(forceRefresh: Boolean = false) {
        val subs = latestSubscriptions
        if (subs.isEmpty()) {
            _followingState.update {
                it.copy(
                    videos = emptyList(),
                    isLoading = false,
                    hasLoadedOnce = true,
                    hasSubscriptions = false,
                    errorMessage = null,
                    activeIndex = 0
                )
            }
            return
        }
        if (!forceRefresh && _followingState.value.isLoading) return

        followingJob?.cancel()
        followingJob = viewModelScope.launch {
            _followingState.update {
                it.copy(
                    isLoading = true,
                    hasSubscriptions = true,
                    errorMessage = null
                )
            }
            youtubeService.fetchFollowingShorts(
                subscriptions = subs,
                countryCode = countryCode,
                languageCode = languageCode
            ).onSuccess { videos ->
                _followingState.update { curr ->
                    val clampedIdx = if (videos.isEmpty()) 0 else curr.activeIndex.coerceIn(0, videos.lastIndex)
                    curr.copy(
                        videos = videos,
                        isLoading = false,
                        hasLoadedOnce = true,
                        hasSubscriptions = true,
                        errorMessage = null,
                        activeIndex = clampedIdx
                    )
                }
                if (isTabVisible && !isStandaloneSession && _activeTopTab.value == ShortsTopTab.FOLLOWING) {
                    _followingState.value.videos.getOrNull(_followingState.value.activeIndex)?.let { playActiveShort(it) }
                }
            }.onFailure { err ->
                _followingState.update { curr ->
                    curr.copy(
                        isLoading = false,
                        hasLoadedOnce = true,
                        hasSubscriptions = true,
                        errorMessage = if (curr.videos.isEmpty()) {
                            err.message ?: "İzlənən kanalların Shorts videoları yüklənə bilmədi."
                        } else null
                    )
                }
            }
        }
    }

    fun loadCommunityFeed(forceRefresh: Boolean = false) {
        if (!forceRefresh && _communityState.value.isLoading) return
        communityJob?.cancel()
        communityJob = viewModelScope.launch {
            val hadPosts = _communityState.value.posts.isNotEmpty()
            _communityState.update {
                it.copy(
                    isLoading = !hadPosts || !forceRefresh,
                    isRefreshing = hadPosts && forceRefresh,
                    errorMessage = null
                )
            }
            if (forceRefresh) {
                communityContinuations.clear()
            }
            youtubeService.fetchCommunityFeed(
                subscriptions = latestSubscriptions,
                countryCode = countryCode,
                languageCode = languageCode
            ).onSuccess { page ->
                communityContinuations.clear()
                communityContinuations.putAll(page.nextContinuationMap)
                _communityState.update {
                    it.copy(
                        posts = page.posts,
                        isLoading = false,
                        isRefreshing = false,
                        hasMore = page.hasMore,
                        hasLoadedOnce = true,
                        apiLimitationNotice = page.apiLimitationNotice,
                        errorMessage = if (page.posts.isEmpty()) "Hazırda icma paylaşımı tapılmadı." else null
                    )
                }
            }.onFailure { err ->
                _communityState.update { curr ->
                    curr.copy(
                        isLoading = false,
                        isRefreshing = false,
                        hasLoadedOnce = true,
                        errorMessage = if (curr.posts.isEmpty()) {
                            err.message ?: "İcma axını yüklənərkən xəta baş verdi."
                        } else null
                    )
                }
            }
        }
    }

    fun loadMoreCommunityFeed() {
        val state = _communityState.value
        if (state.isLoading || state.isLoadingMore || communityContinuations.isEmpty()) return
        viewModelScope.launch {
            _communityState.update { it.copy(isLoadingMore = true) }
            val nextBatch = communityContinuations.toMap()
            communityContinuations.clear()
            youtubeService.fetchCommunityFeed(
                subscriptions = latestSubscriptions,
                countryCode = countryCode,
                languageCode = languageCode,
                existingContinuations = nextBatch
            ).onSuccess { page ->
                communityContinuations.putAll(page.nextContinuationMap)
                _communityState.update { curr ->
                    curr.copy(
                        posts = (curr.posts + page.posts).distinctBy { it.id },
                        isLoadingMore = false,
                        hasMore = communityContinuations.isNotEmpty()
                    )
                }
            }.onFailure {
                _communityState.update { it.copy(isLoadingMore = false) }
            }
        }
    }

    fun openPostComments(post: CommunityPostModel) {
        _communityState.update {
            it.copy(
                activeCommentPost = post,
                postComments = emptyList(),
                isLoadingPostComments = true
            )
        }
        viewModelScope.launch {
            val res = ChannelInnertubeHelper.fetchPostComments(
                commentsContinuation = post.commentsContinuation.orEmpty(),
                postId = post.id,
                countryCode = countryCode,
                languageCode = languageCode
            )
            _communityState.update {
                it.copy(
                    postComments = res.getOrNull()?.comments.orEmpty(),
                    isLoadingPostComments = false
                )
            }
        }
    }

    fun closePostComments() {
        _communityState.update {
            it.copy(
                activeCommentPost = null,
                postComments = emptyList(),
                isLoadingPostComments = false
            )
        }
    }

    fun loadLiveFeed(forceRefresh: Boolean = false) {
        if (!forceRefresh && _liveState.value.hasLoadedOnce && _liveState.value.items.isNotEmpty()) return
        liveJob?.cancel()
        liveJob = viewModelScope.launch {
            val hadItems = _liveState.value.items.isNotEmpty()
            _liveState.update {
                it.copy(
                    isLoading = !hadItems || !forceRefresh,
                    isRefreshing = hadItems && forceRefresh,
                    errorMessage = null,
                    isQuotaExceeded = false,
                    isMissingApiKey = false
                )
            }
            youtubeService.fetchLiveStreams(regionCode = "AZ")
                .onSuccess { page ->
                    _liveState.update {
                        it.copy(
                            items = page.items,
                            isLoading = false,
                            isRefreshing = false,
                            hasLoadedOnce = true,
                            nextPageToken = page.nextPageToken,
                            errorMessage = if (page.items.isEmpty()) "Hazırda aktiv canlı yayım tapılmadı." else null
                        )
                    }
                }
                .onFailure { err ->
                    val apiErr = err as? YoutubeServiceException
                    _liveState.update { curr ->
                        curr.copy(
                            isLoading = false,
                            isRefreshing = false,
                            hasLoadedOnce = true,
                            isQuotaExceeded = apiErr?.isQuotaExceeded == true,
                            isMissingApiKey = apiErr?.isMissingApiKey == true,
                            errorMessage = err.message ?: "Canlı yayımlar yüklənə bilmədi."
                        )
                    }
                }
        }
    }

    fun loadSoundTrends(forceRefresh: Boolean = false) {
        if (!forceRefresh && _soundTrendsState.value.hasLoadedOnce && _soundTrendsState.value.items.isNotEmpty()) return
        soundTrendsJob?.cancel()
        soundTrendsJob = viewModelScope.launch {
            val hadItems = _soundTrendsState.value.items.isNotEmpty()
            _soundTrendsState.update {
                it.copy(
                    isLoading = !hadItems || !forceRefresh,
                    isRefreshing = hadItems && forceRefresh,
                    errorMessage = null,
                    isQuotaExceeded = false,
                    isMissingApiKey = false
                )
            }
            youtubeService.fetchSoundTrends(regionCode = "AZ")
                .onSuccess { res ->
                    _soundTrendsState.update {
                        it.copy(
                            items = res.items,
                            isLoading = false,
                            isRefreshing = false,
                            hasLoadedOnce = true,
                            errorMessage = if (res.items.isEmpty()) "Hazırda səs trendləri tapılmadı." else null
                        )
                    }
                }
                .onFailure { err ->
                    val apiErr = err as? YoutubeServiceException
                    _soundTrendsState.update {
                        it.copy(
                            isLoading = false,
                            isRefreshing = false,
                            hasLoadedOnce = true,
                            isQuotaExceeded = apiErr?.isQuotaExceeded == true,
                            isMissingApiKey = apiErr?.isMissingApiKey == true,
                            errorMessage = err.message ?: "Səs trendləri yüklənə bilmədi."
                        )
                    }
                }
        }
    }

    fun openUseSoundSheet(item: SoundTrendItem) {
        _soundTrendsState.update { it.copy(selectedSoundForCreation = item) }
    }

    fun dismissUseSoundSheet() {
        _soundTrendsState.update { it.copy(selectedSoundForCreation = null) }
    }

    private fun syncShortAccountEngagement(video: VideoItem) {
        if (!accountRepo.isSignedInWithYouTubeSession() || video.id.isBlank()) return
        viewModelScope.launch {
            val state = accountRepo.syncVideoEngagement(
                video = video,
                countryCode = countryCode,
                languageCode = languageCode
            ) ?: return@launch
            commentsController.setCreateCommentParams(video.id, state.createCommentParams)
        }
    }

    fun observePlaylistIdsForVideo(videoId: String): Flow<Set<Long>> {
        if (videoId.isBlank()) return flowOf(emptySet())
        return app.authRepository.activeAccountId
            .flatMapLatest { accountId -> db.playlistDao().observePlaylistIdsForVideo(videoId, accountId) }
            .map { it.toSet() }
    }

    fun ensureLiked(video: VideoItem) {
        if (_uiState.value.likedIds.contains(video.id)) return
        toggleLike(video)
    }

    fun toggleLike(video: VideoItem) {
        val targetLike = !_uiState.value.likedIds.contains(video.id)
        if (targetLike) {
            _uiState.update { it.copy(dislikedIds = it.dislikedIds - video.id) }
        }
        viewModelScope.launch {
            val res = accountRepo.toggleVideoLike(
                video = video,
                shouldLike = targetLike,
                countryCode = countryCode,
                languageCode = languageCode
            )
            res.onSuccess { liked ->
                _actionMessage.tryEmit(if (liked) "Video bəyənildi" else "Bəyənmə geri götürüldü")
            }.onFailure { err ->
                _actionMessage.tryEmit(err.message ?: "Bəyənmə əməliyyatı uğursuz oldu.")
            }
        }
    }

    fun toggleDislike(video: VideoItem) {
        val willDislike = !_uiState.value.dislikedIds.contains(video.id)
        _uiState.update { state ->
            val set = state.dislikedIds.toMutableSet()
            if (willDislike) set.add(video.id) else set.remove(video.id)
            state.copy(dislikedIds = set)
        }
        if (willDislike && _uiState.value.likedIds.contains(video.id)) {
            viewModelScope.launch {
                if (accountRepo.isSignedInWithYouTubeSession()) {
                    accountRepo.toggleVideoLike(video, shouldLike = false, countryCode = countryCode, languageCode = languageCode)
                } else {
                    db.likedVideosDao().unlike(video.id, app.authRepository.currentAccountId())
                }
            }
        }
    }

    fun recordShare(videoId: String) {
        if (videoId.isBlank()) return
        viewModelScope.launch {
            db.videoShareDao().incrementShare(videoId)
        }
    }

    private fun enrichShortEngagementStats(video: VideoItem) {
        val vid = video.id
        if (vid.isBlank() || !enrichedShortIds.add(vid)) return
        viewModelScope.launch {
            val apiMeta = if (dataApi.isDataApiUsable()) {
                dataApi.fetchVideoMetadataBatch(listOf(vid)).getOrNull()?.get(vid)
            } else null

            var resolvedDislikes = apiMeta?.dislikeCount?.takeIf { it >= 0L } ?: video.dislikeCount
            var resolvedLikes = apiMeta?.likeCount?.takeIf { it >= 0L } ?: video.likeCount
            var resolvedViews = apiMeta?.viewCount?.takeIf { it >= 0L } ?: video.viewCount
            var resolvedComments = apiMeta?.commentCount?.takeIf { it >= 0L } ?: video.commentCount

            if (resolvedDislikes < 0L || resolvedLikes < 0L || resolvedComments < 0L) {
                val engagement = withContext(Dispatchers.IO) {
                    VideoEngagementHelper.fetchRealEngagementStats(vid, okHttpClient)
                }
                if (resolvedDislikes < 0L && engagement.dislikeCount >= 0L) resolvedDislikes = engagement.dislikeCount
                if (resolvedLikes < 0L && engagement.likeCount >= 0L) resolvedLikes = engagement.likeCount
                if (resolvedViews < 0L && engagement.viewCount >= 0L) resolvedViews = engagement.viewCount
                if (resolvedComments < 0L && engagement.commentCount >= 0L) resolvedComments = engagement.commentCount
            }

            val soundMeta = withContext(Dispatchers.IO) {
                VideoEngagementHelper.fetchShortSoundInfo(vid)
            }

            val channelCid = com.example.data.api.YouTubeDataApiParser.extractChannelId(
                apiMeta?.channelUrl?.ifBlank { video.channelUrl } ?: video.channelUrl
            )
            val resolvedOac = if (apiMeta != null) {
                apiMeta.isOfficialArtistChannel
            } else if (channelCid.startsWith("UC") && !com.example.data.extractor.TopicChannelRules.isTopicChannel(video.channelName)) {
                dataApi.resolveOfficialArtistChannels(listOf(channelCid))[channelCid] ?: video.isOfficialArtistChannel
            } else {
                video.isOfficialArtistChannel
            }

            val applyStats: (List<VideoItem>) -> List<VideoItem> = { list ->
                list.map { item ->
                    if (item.id == vid) {
                        val nextViewCount = if (resolvedViews >= 0L) resolvedViews else item.viewCount
                        val nextViewCountText = if (resolvedViews >= 0L) {
                            com.example.data.model.AzFormatters.formatViews(resolvedViews, item.isLive, languageCode)
                        } else {
                            item.viewCountText
                        }
                        item.copy(
                            viewCount = nextViewCount,
                            viewCountText = nextViewCountText,
                            likeCount = if (resolvedLikes >= 0L) resolvedLikes else item.likeCount,
                            dislikeCount = if (resolvedDislikes >= 0L) resolvedDislikes else item.dislikeCount,
                            commentCount = if (resolvedComments >= 0L) resolvedComments else item.commentCount,
                            isOfficialArtistChannel = resolvedOac,
                            isVerified = item.isVerified || (apiMeta?.isVerified == true) || resolvedOac,
                            soundTitle = soundMeta.soundTitle.ifBlank { item.soundTitle },
                            soundOwnerAvatarUrl = item.soundOwnerAvatarUrl.ifBlank { item.channelAvatarUrl },
                            soundArtworkUrl = soundMeta.artworkUrl.ifBlank { item.soundArtworkUrl },
                            isRemixedSound = soundMeta.isRemixedSound || item.isRemixedSound
                        )
                    } else item
                }
            }

            _uiState.update { curr -> curr.copy(videos = applyStats(curr.videos)) }
            _followingState.update { curr -> curr.copy(videos = applyStats(curr.videos)) }
        }
    }

    fun openGeminiSummary(video: VideoItem) {
        _uiState.update {
            it.copy(
                selectedGeminiVideo = video,
                isGeminiLoading = true,
                geminiSummaryText = null
            )
        }
        viewModelScope.launch {
            kotlinx.coroutines.delay(500)
            val summary = "Gemini AI Təhlili:\n\n• Video: \"${video.title}\"\n• Kanal: ${video.channelName}\n• Xülasə: Bu Shorts videosu dinamik məzmunu və yüksək baxış potensialı ilə seçilir. Kanalın auditoriya cəlb etmə strategiyasına tam uyğundur."
            _uiState.update {
                it.copy(
                    isGeminiLoading = false,
                    geminiSummaryText = summary
                )
            }
        }
    }

    fun dismissGeminiSummary() {
        _uiState.update { it.copy(selectedGeminiVideo = null, geminiSummaryText = null) }
    }

    fun seekActiveShortAndPlay(positionMs: Long) {
        val clamped = positionMs.coerceAtLeast(0L)
        shortsPlayer.seekTo(clamped)
        shortsPlayer.playWhenReady = true
        shortsPlayer.play()
    }

    fun openComments(video: VideoItem) {
        val offline = offlineDownloadsByVideoId[video.id]
        if (offline != null) {
            val cached = com.example.data.download.OfflineCommentSerializer.deserialize(offline.cachedCommentsJson)
            commentsController.loadOfflineComments(video.id, cached)
            return
        }
        commentsController.loadInitial(video.id, forceReload = true)
    }

    fun loadMoreComments(video: VideoItem) {
        commentsController.loadMore()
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

    fun openPlaylistPicker(video: VideoItem) {
        if (!accountRepo.isSignedInWithYouTubeSession()) return
        viewModelScope.launch {
            accountRepo.syncPlaylistsForVideo(
                video = video,
                countryCode = countryCode,
                languageCode = languageCode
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
                countryCode = countryCode,
                languageCode = languageCode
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

    fun addToPlaylist(playlistId: Long, video: VideoItem) {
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
                countryCode = countryCode,
                languageCode = languageCode
            )
            res.onSuccess { pl ->
                _actionMessage.tryEmit("\"${pl.name}\" yaradıldı və video əlavə edildi")
            }.onFailure { err ->
                _actionMessage.tryEmit(err.message ?: "Pleylist yaradıla bilmədi.")
            }
        }
    }

    override fun onCleared() {
        super.onCleared()
        extractJob?.cancel()
        followingJob?.cancel()
        communityJob?.cancel()
        liveJob?.cancel()
        soundTrendsJob?.cancel()
        PlaybackSessionBridge.removeOnMainPlaybackStartedListener(stopForMainPlaybackListener)
        shortsPlayer.removeListener(listener)
        shortsPlayer.release()
    }
}
