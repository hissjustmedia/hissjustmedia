package com.example.ui.screens.detail

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.YouTubeGoApp
import com.example.data.extractor.ChannelInnertubeHelper
import com.example.data.model.ChannelLiveFilter
import com.example.data.model.ChannelPlaylistFilter
import com.example.data.model.ChannelProfileData
import com.example.data.model.ChannelTabDescriptor
import com.example.data.model.ChannelTabSortTokens
import com.example.data.model.ChannelTabType
import com.example.data.model.ChannelVideoFilter
import com.example.data.model.CommentModel
import com.example.data.model.CommunityPostModel
import com.example.data.model.PlaylistItemModel
import com.example.data.model.ShortsEligibilityRules
import com.example.data.model.VideoItem
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.firstOrNull
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import org.schabi.newpipe.extractor.Page

data class ChannelTabContentState(
    val videos: List<VideoItem> = emptyList(),
    val playlists: List<PlaylistItemModel> = emptyList(),
    val posts: List<CommunityPostModel> = emptyList(),
    val isLoadingInitial: Boolean = false,
    val isLoadingMore: Boolean = false,
    val hasMore: Boolean = false,
    val nextContinuation: String? = null,
    val dataApiNextToken: String? = null,
    val newPipeNextPage: Page? = null,
    val hasTriedNewPipeFallback: Boolean = false,
    val sortTokens: ChannelTabSortTokens = ChannelTabSortTokens(),
    val hasAttemptedLoad: Boolean = false,
    val error: String? = null
)

data class ChannelUiState(
    val isLoadingProfile: Boolean = true,
    val profile: ChannelProfileData? = null,
    val visibleTabs: List<ChannelTabDescriptor> = emptyList(),
    val selectedTab: ChannelTabType = ChannelTabType.HOME,
    val videoFilter: ChannelVideoFilter = ChannelVideoFilter.LATEST,
    val shortsFilter: ChannelVideoFilter = ChannelVideoFilter.LATEST,
    val liveFilter: ChannelLiveFilter = ChannelLiveFilter.LATEST,
    val playlistFilter: ChannelPlaylistFilter = ChannelPlaylistFilter.LATEST,
    val tabStates: Map<ChannelTabType, ChannelTabContentState> = emptyMap(),
    val hiddenEmptyTabs: Set<ChannelTabType> = emptySet(),
    val hasUnlistedVideos: Boolean = false,
    val hasUnlistedShorts: Boolean = false,
    val unlistedRegularCache: List<VideoItem> = emptyList(),
    val unlistedShortsCache: List<VideoItem> = emptyList(),
    val error: String? = null,
    val activeCommentPost: CommunityPostModel? = null,
    val postComments: List<CommentModel> = emptyList(),
    val isLoadingPostComments: Boolean = false
)

class ChannelViewModel(
    private val app: YouTubeGoApp,
    private val channelUrl: String,
    private val initialTabArg: String
) : ViewModel() {

    private val _uiState = MutableStateFlow(ChannelUiState())
    val uiState: StateFlow<ChannelUiState> = _uiState.asStateFlow()

    private var countryCode: String = "AZ"
    private var languageCode: String = "az"
    private val confirmedShortIds = mutableSetOf<String>()

    init {
        loadChannelProfile()
    }

    fun loadChannelProfile() {
        viewModelScope.launch {
            _uiState.update { it.copy(isLoadingProfile = true, error = null) }
            val settings = runCatching { app.settingsRepository.settingsFlow.firstOrNull() }.getOrNull()
            countryCode = settings?.countryCode ?: "AZ"
            languageCode = settings?.languageCode ?: "az"

            app.dataApiRepository.fetchFullChannelProfile(
                channelUrlOrId = channelUrl,
                countryCode = countryCode,
                languageCode = languageCode
            ).onSuccess { profile ->
                val tabs = ensureVideosAndShortsTabs(profile)
                val targetTab = resolveInitialTab(initialTabArg, tabs)
                _uiState.update {
                    it.copy(
                        isLoadingProfile = false,
                        profile = profile,
                        visibleTabs = tabs,
                        selectedTab = targetTab,
                        error = null
                    )
                }
                checkUnlistedAvailability(profile.channelId)
                if (app.accountRepository.isSignedInWithYouTubeSession()) {
                    viewModelScope.launch {
                        app.accountRepository.syncChannelSubscriptionStatus(
                            channelUrlOrId = profile.channelId.ifBlank { channelUrl },
                            channelName = profile.name,
                            avatarUrl = profile.avatarUrl,
                            countryCode = countryCode,
                            languageCode = languageCode
                        )
                    }
                }
                if (targetTab != ChannelTabType.HOME) {
                    loadTabInitial(targetTab)
                }
            }.onFailure { err ->
                _uiState.update {
                    it.copy(
                        isLoadingProfile = false,
                        error = err.message ?: "Kanal məlumatı yüklənə bilmədi."
                    )
                }
            }
        }
    }

    private fun ensureVideosAndShortsTabs(profile: ChannelProfileData): List<ChannelTabDescriptor> {
        val current = profile.availableTabs.toMutableList()
        if (current.none { it.type == ChannelTabType.VIDEOS }) {
            current.add(
                ChannelTabDescriptor(
                    type = ChannelTabType.VIDEOS,
                    title = ChannelTabType.VIDEOS.labelAz,
                    browseId = profile.channelId,
                    params = "EgZ2aWRlb3PyBgQKAjoA"
                )
            )
        }
        if (current.none { it.type == ChannelTabType.SHORTS } &&
            (profile.homeShelves.any { it.isShortsShelf } || !profile.uploadsPlaylistId.isNullOrBlank())
        ) {
            current.add(
                ChannelTabDescriptor(
                    type = ChannelTabType.SHORTS,
                    title = ChannelTabType.SHORTS.labelAz,
                    browseId = profile.channelId,
                    params = "EgZzaG9ydHPyBgUKA5oBAA%3D%3D"
                )
            )
        }
        val order = ChannelTabType.entries
        return current.distinctBy { it.type }.sortedBy { order.indexOf(it.type) }
    }

    private fun checkUnlistedAvailability(channelId: String) {
        if (channelId.isBlank()) return
        viewModelScope.launch {
            val (regularUnlisted, shortsUnlisted) = app.dataApiRepository.fetchAllChannelUnlistedPartitioned(channelId)
            _uiState.update { state ->
                val resetVideoFilter = if (regularUnlisted.isEmpty() && state.videoFilter == ChannelVideoFilter.UNLISTED) {
                    ChannelVideoFilter.LATEST
                } else state.videoFilter
                val resetShortsFilter = if (shortsUnlisted.isEmpty() && state.shortsFilter == ChannelVideoFilter.UNLISTED) {
                    ChannelVideoFilter.LATEST
                } else state.shortsFilter
                state.copy(
                    hasUnlistedVideos = regularUnlisted.isNotEmpty(),
                    hasUnlistedShorts = shortsUnlisted.isNotEmpty(),
                    unlistedRegularCache = regularUnlisted,
                    unlistedShortsCache = shortsUnlisted,
                    videoFilter = resetVideoFilter,
                    shortsFilter = resetShortsFilter
                )
            }
        }
    }

    private fun resolveInitialTab(arg: String, tabs: List<ChannelTabDescriptor>): ChannelTabType {
        if (tabs.isEmpty()) return ChannelTabType.HOME
        val preferred = when (arg.uppercase()) {
            "VIDEOS" -> ChannelTabType.VIDEOS
            "SHORTS" -> ChannelTabType.SHORTS
            "LIVE" -> ChannelTabType.LIVE
            "RELEASES" -> ChannelTabType.RELEASES
            "PODCASTS" -> ChannelTabType.PODCASTS
            "PLAYLISTS" -> ChannelTabType.PLAYLISTS
            "POSTS" -> ChannelTabType.POSTS
            "COMMUNITY" -> ChannelTabType.COMMUNITY
            else -> ChannelTabType.HOME
        }
        return if (tabs.any { it.type == preferred }) preferred else tabs.first().type
    }

    fun selectTab(tab: ChannelTabType) {
        _uiState.update { it.copy(selectedTab = tab) }
        val existing = _uiState.value.tabStates[tab]
        if (tab != ChannelTabType.HOME && (existing == null || !existing.hasAttemptedLoad)) {
            loadTabInitial(tab)
        }
    }

    fun selectVideoFilter(filter: ChannelVideoFilter) {
        if (filter == ChannelVideoFilter.UNLISTED && !_uiState.value.hasUnlistedVideos) return
        if (_uiState.value.videoFilter == filter) return
        _uiState.update { it.copy(videoFilter = filter) }
        loadTabInitial(ChannelTabType.VIDEOS, forceReload = true)
    }

    fun selectShortsFilter(filter: ChannelVideoFilter) {
        if (filter == ChannelVideoFilter.UNLISTED && !_uiState.value.hasUnlistedShorts) return
        if (_uiState.value.shortsFilter == filter) return
        _uiState.update { it.copy(shortsFilter = filter) }
        loadTabInitial(ChannelTabType.SHORTS, forceReload = true)
    }

    fun selectLiveFilter(filter: ChannelLiveFilter) {
        if (_uiState.value.liveFilter == filter) return
        _uiState.update { it.copy(liveFilter = filter) }
        loadTabInitial(ChannelTabType.LIVE, forceReload = true)
    }

    fun selectPlaylistFilter(filter: ChannelPlaylistFilter) {
        if (_uiState.value.playlistFilter == filter) return
        _uiState.update { state ->
            val current = state.tabStates[ChannelTabType.PLAYLISTS]
            val updated = if (current != null && filter == ChannelPlaylistFilter.LAST_UPDATED) {
                current.copy(playlists = current.playlists.reversed())
            } else current
            state.copy(
                playlistFilter = filter,
                tabStates = if (updated != null) state.tabStates + (ChannelTabType.PLAYLISTS to updated) else state.tabStates
            )
        }
        if (filter == ChannelPlaylistFilter.LATEST) {
            loadTabInitial(ChannelTabType.PLAYLISTS, forceReload = true)
        }
    }

    fun loadTabInitial(tab: ChannelTabType, forceReload: Boolean = false) {
        if (tab == ChannelTabType.HOME) return
        val profile = _uiState.value.profile ?: return
        val descriptor = _uiState.value.visibleTabs.firstOrNull { it.type == tab }
            ?: profile.availableTabs.firstOrNull { it.type == tab }
            ?: return
        val currentTabState = _uiState.value.tabStates[tab]
        if (!forceReload && currentTabState?.isLoadingInitial == true) return

        viewModelScope.launch {
            updateTabState(tab) {
                it.copy(isLoadingInitial = true, error = null)
            }

            when (tab) {
                ChannelTabType.VIDEOS -> loadVideosTab(profile, descriptor, _uiState.value.videoFilter)
                ChannelTabType.SHORTS -> loadShortsTab(profile, descriptor, _uiState.value.shortsFilter)
                ChannelTabType.LIVE -> loadLiveTab(profile, descriptor, _uiState.value.liveFilter)
                ChannelTabType.RELEASES,
                ChannelTabType.PODCASTS,
                ChannelTabType.PLAYLISTS -> loadPlaylistsTab(tab, descriptor)
                ChannelTabType.POSTS,
                ChannelTabType.COMMUNITY -> loadPostsTab(tab, descriptor)
                ChannelTabType.HOME -> Unit
            }
        }
    }

    fun loadNextPage(tab: ChannelTabType) {
        if (tab == ChannelTabType.HOME) return
        val profile = _uiState.value.profile ?: return
        val descriptor = _uiState.value.visibleTabs.firstOrNull { it.type == tab }
            ?: profile.availableTabs.firstOrNull { it.type == tab }
            ?: return
        val tabState = _uiState.value.tabStates[tab] ?: return
        if (tabState.isLoadingInitial || tabState.isLoadingMore || !tabState.hasMore) return

        viewModelScope.launch {
            updateTabState(tab) { it.copy(isLoadingMore = true) }

            when (tab) {
                ChannelTabType.VIDEOS -> {
                    var cont = tabState.nextContinuation
                    var apiTok = tabState.dataApiNextToken
                    var npPage = tabState.newPipeNextPage
                    var triedNp = tabState.hasTriedNewPipeFallback
                    val effectiveUploadsId = profile.uploadsPlaylistId
                        ?: if (profile.channelId.startsWith("UC")) "UU" + profile.channelId.removePrefix("UC") else null
                    val canUseDataApi = !effectiveUploadsId.isNullOrBlank() && app.dataApiRepository.isDataApiUsable()
                    val existingIds = tabState.videos.mapTo(HashSet()) { it.id }
                    val newItems = linkedMapOf<String, VideoItem>()
                    var hops = 0

                    while (newItems.isEmpty() && hops < 4) {
                        hops++
                        if (!cont.isNullOrBlank()) {
                            val res = ChannelInnertubeHelper.fetchChannelTabVideos(
                                browseId = descriptor.browseId,
                                params = descriptor.params,
                                continuationToken = cont,
                                isShortsTab = false,
                                isLiveTab = false,
                                fallbackChannelName = profile.name,
                                fallbackChannelAvatar = profile.avatarUrl,
                                countryCode = countryCode,
                                languageCode = languageCode
                            )
                            val regularOnly = filterRegularVideosStrict(res.videos, fromUploadsPlaylist = false)
                            regularOnly.forEach { v ->
                                if (v.id !in existingIds) {
                                    newItems.putIfAbsent(v.id, v)
                                    existingIds.add(v.id)
                                }
                            }
                            cont = res.nextContinuation?.takeIf { it != cont }
                            if (cont.isNullOrBlank() && newItems.isEmpty() && (canUseDataApi || !triedNp)) {
                                continue
                            }
                        } else if (canUseDataApi && apiTok != "__DONE__") {
                            val res = app.dataApiRepository.fetchChannelUploadsPage(effectiveUploadsId!!, apiTok)
                            val regularOnly = filterRegularVideosStrict(res.videos, fromUploadsPlaylist = true)
                            regularOnly.forEach { v ->
                                if (v.id !in existingIds) {
                                    newItems.putIfAbsent(v.id, v)
                                    existingIds.add(v.id)
                                }
                            }
                            apiTok = res.nextPageToken ?: "__DONE__"
                            if (!res.hasMore || res.nextPageToken.isNullOrBlank()) {
                                apiTok = "__DONE__"
                            }
                        } else if (npPage != null || !triedNp) {
                            val res = app.dataApiRepository.fetchNewPipeChannelTabPage(
                                channelUrl = profile.canonicalUrl.ifBlank { channelUrl },
                                tabType = ChannelTabType.VIDEOS,
                                nextPage = npPage
                            )
                            triedNp = true
                            val regularOnly = filterRegularVideosStrict(res.videos, fromUploadsPlaylist = false)
                            regularOnly.forEach { v ->
                                if (v.id !in existingIds) {
                                    newItems.putIfAbsent(v.id, v)
                                    existingIds.add(v.id)
                                }
                            }
                            npPage = if (res.hasMore) res.nextPage else null
                        } else {
                            break
                        }
                    }

                    val stillHasMore = !cont.isNullOrBlank() ||
                        (canUseDataApi && apiTok != "__DONE__") ||
                        npPage != null ||
                        (!triedNp && existingIds.isNotEmpty() && cont.isNullOrBlank())

                    updateTabState(tab) { cur ->
                        cur.copy(
                            videos = (cur.videos + newItems.values).distinctBy { it.id },
                            nextContinuation = cont,
                            dataApiNextToken = apiTok,
                            newPipeNextPage = npPage,
                            hasTriedNewPipeFallback = triedNp,
                            hasMore = stillHasMore,
                            isLoadingMore = false
                        )
                    }
                }

                ChannelTabType.SHORTS -> {
                    var cont = tabState.nextContinuation
                    var apiTok = tabState.dataApiNextToken
                    var npPage = tabState.newPipeNextPage
                    var triedNp = tabState.hasTriedNewPipeFallback
                    val effectiveUploadsId = profile.uploadsPlaylistId
                        ?: if (profile.channelId.startsWith("UC")) "UU" + profile.channelId.removePrefix("UC") else null
                    val canUseDataApi = !effectiveUploadsId.isNullOrBlank() && app.dataApiRepository.isDataApiUsable()
                    val existingIds = tabState.videos.mapTo(HashSet()) { it.id }
                    val newItems = linkedMapOf<String, VideoItem>()
                    var hops = 0

                    while (newItems.isEmpty() && hops < 4) {
                        hops++
                        if (!cont.isNullOrBlank()) {
                            val res = ChannelInnertubeHelper.fetchChannelTabVideos(
                                browseId = descriptor.browseId,
                                params = descriptor.params,
                                continuationToken = cont,
                                isShortsTab = true,
                                isLiveTab = false,
                                fallbackChannelName = profile.name,
                                fallbackChannelAvatar = profile.avatarUrl,
                                countryCode = countryCode,
                                languageCode = languageCode
                            )
                            res.videos
                                .filter { it.durationSeconds == 0L || it.durationSeconds <= ShortsEligibilityRules.MAX_SHORTS_DURATION_SECONDS }
                                .map { it.copy(isShort = true) }
                                .forEach { v ->
                                    if (v.id !in existingIds) {
                                        newItems.putIfAbsent(v.id, v)
                                        existingIds.add(v.id)
                                    }
                                }
                            cont = res.nextContinuation?.takeIf { it != cont }
                            if (cont.isNullOrBlank() && newItems.isEmpty() && (canUseDataApi || !triedNp)) {
                                continue
                            }
                        } else if (canUseDataApi && apiTok != "__DONE__") {
                            val res = app.dataApiRepository.fetchChannelUploadsPage(effectiveUploadsId!!, apiTok)
                            res.videos
                                .filter { it.isShort }
                                .map { it.copy(isShort = true) }
                                .forEach { v ->
                                    if (v.id !in existingIds) {
                                        newItems.putIfAbsent(v.id, v)
                                        existingIds.add(v.id)
                                    }
                                }
                            apiTok = if (res.hasMore && !res.nextPageToken.isNullOrBlank()) res.nextPageToken else "__DONE__"
                        } else if (npPage != null || !triedNp) {
                            val res = app.dataApiRepository.fetchNewPipeChannelTabPage(
                                channelUrl = profile.canonicalUrl.ifBlank { channelUrl },
                                tabType = ChannelTabType.SHORTS,
                                nextPage = npPage
                            )
                            triedNp = true
                            res.videos
                                .filter { it.durationSeconds == 0L || it.durationSeconds <= ShortsEligibilityRules.MAX_SHORTS_DURATION_SECONDS }
                                .map { it.copy(isShort = true) }
                                .forEach { v ->
                                    if (v.id !in existingIds) {
                                        newItems.putIfAbsent(v.id, v)
                                        existingIds.add(v.id)
                                    }
                                }
                            npPage = if (res.hasMore) res.nextPage else null
                        } else {
                            break
                        }
                    }

                    val stillHasMore = !cont.isNullOrBlank() ||
                        (canUseDataApi && apiTok != "__DONE__") ||
                        npPage != null ||
                        (!triedNp && existingIds.isNotEmpty() && cont.isNullOrBlank())

                    updateTabState(tab) { cur ->
                        cur.copy(
                            videos = (cur.videos + newItems.values).distinctBy { it.id },
                            nextContinuation = cont,
                            dataApiNextToken = apiTok,
                            newPipeNextPage = npPage,
                            hasTriedNewPipeFallback = triedNp,
                            hasMore = stillHasMore,
                            isLoadingMore = false
                        )
                    }
                }

                ChannelTabType.LIVE -> {
                    val cont = tabState.nextContinuation
                    val npPage = tabState.newPipeNextPage
                    if (!cont.isNullOrBlank()) {
                        val res = ChannelInnertubeHelper.fetchChannelTabVideos(
                            browseId = descriptor.browseId,
                            params = descriptor.params,
                            continuationToken = cont,
                            isShortsTab = false,
                            isLiveTab = true,
                            fallbackChannelName = profile.name,
                            fallbackChannelAvatar = profile.avatarUrl,
                            countryCode = countryCode,
                            languageCode = languageCode
                        )
                        val filtered = applyLiveSubFilter(res.videos, _uiState.value.liveFilter)
                        val nextCont = res.nextContinuation?.takeIf { it != cont }
                        updateTabState(tab) { cur ->
                            cur.copy(
                                videos = (cur.videos + filtered).distinctBy { it.id },
                                nextContinuation = nextCont,
                                hasMore = !nextCont.isNullOrBlank() || cur.newPipeNextPage != null,
                                isLoadingMore = false
                            )
                        }
                    } else if (npPage != null) {
                        val res = app.dataApiRepository.fetchNewPipeChannelTabPage(
                            channelUrl = profile.canonicalUrl.ifBlank { channelUrl },
                            tabType = ChannelTabType.LIVE,
                            nextPage = npPage
                        )
                        val filtered = applyLiveSubFilter(res.videos, _uiState.value.liveFilter)
                        updateTabState(tab) { cur ->
                            cur.copy(
                                videos = (cur.videos + filtered).distinctBy { it.id },
                                newPipeNextPage = if (res.hasMore) res.nextPage else null,
                                hasTriedNewPipeFallback = true,
                                hasMore = res.hasMore && res.nextPage != null,
                                isLoadingMore = false
                            )
                        }
                    } else {
                        updateTabState(tab) { it.copy(isLoadingMore = false, hasMore = false) }
                    }
                }

                ChannelTabType.RELEASES,
                ChannelTabType.PODCASTS,
                ChannelTabType.PLAYLISTS -> {
                    val cont = tabState.nextContinuation
                    if (!cont.isNullOrBlank()) {
                        val res = ChannelInnertubeHelper.fetchChannelPlaylists(
                            browseId = descriptor.browseId,
                            params = descriptor.params,
                            continuationToken = cont,
                            countryCode = countryCode,
                            languageCode = languageCode
                        )
                        val nextCont = res.nextPageToken?.takeIf { it != cont }
                        updateTabState(tab) { cur ->
                            cur.copy(
                                playlists = (cur.playlists + res.playlists).distinctBy { it.id },
                                nextContinuation = nextCont,
                                hasMore = !nextCont.isNullOrBlank(),
                                isLoadingMore = false
                            )
                        }
                    } else {
                        updateTabState(tab) { it.copy(isLoadingMore = false, hasMore = false) }
                    }
                }

                ChannelTabType.POSTS,
                ChannelTabType.COMMUNITY -> {
                    val cont = tabState.nextContinuation
                    if (!cont.isNullOrBlank()) {
                        val res = ChannelInnertubeHelper.fetchChannelPosts(
                            browseId = descriptor.browseId,
                            params = descriptor.params,
                            continuationToken = cont,
                            isViewerCommunity = tab == ChannelTabType.COMMUNITY,
                            countryCode = countryCode,
                            languageCode = languageCode
                        )
                        val nextCont = res.nextPageToken?.takeIf { it != cont }
                        updateTabState(tab) { cur ->
                            cur.copy(
                                posts = (cur.posts + res.posts).distinctBy { it.id },
                                nextContinuation = nextCont,
                                hasMore = !nextCont.isNullOrBlank(),
                                isLoadingMore = false
                            )
                        }
                    } else {
                        updateTabState(tab) { it.copy(isLoadingMore = false, hasMore = false) }
                    }
                }

                ChannelTabType.HOME -> Unit
            }
        }
    }

    private suspend fun loadVideosTab(
        profile: ChannelProfileData,
        descriptor: ChannelTabDescriptor,
        filter: ChannelVideoFilter
    ) {
        if (filter == ChannelVideoFilter.UNLISTED) {
            val unlisted = _uiState.value.unlistedRegularCache.ifEmpty {
                app.dataApiRepository.fetchChannelUnlistedVideos(profile.channelId, onlyShorts = false)
            }
            updateTabState(ChannelTabType.VIDEOS) {
                ChannelTabContentState(
                    videos = unlisted,
                    hasMore = false,
                    hasAttemptedLoad = true,
                    sortTokens = it.sortTokens
                )
            }
            return
        }

        val cachedTokens = _uiState.value.tabStates[ChannelTabType.VIDEOS]?.sortTokens ?: ChannelTabSortTokens()
        val sortCont = when (filter) {
            ChannelVideoFilter.LATEST -> cachedTokens.latestToken
            ChannelVideoFilter.POPULAR -> cachedTokens.popularToken
            ChannelVideoFilter.OLDEST -> cachedTokens.oldestToken
            ChannelVideoFilter.UNLISTED -> null
        }

        var res = ChannelInnertubeHelper.fetchChannelTabVideos(
            browseId = descriptor.browseId,
            params = descriptor.params,
            continuationToken = sortCont,
            isShortsTab = false,
            isLiveTab = false,
            fallbackChannelName = profile.name,
            fallbackChannelAvatar = profile.avatarUrl,
            countryCode = countryCode,
            languageCode = languageCode
        )
        val effectiveTokens = cachedTokens.copy(
            latestToken = cachedTokens.latestToken ?: res.sortTokens.latestToken,
            popularToken = cachedTokens.popularToken ?: res.sortTokens.popularToken,
            oldestToken = cachedTokens.oldestToken ?: res.sortTokens.oldestToken
        )

        if (sortCont == null && filter != ChannelVideoFilter.LATEST) {
            val pickedToken = when (filter) {
                ChannelVideoFilter.POPULAR -> effectiveTokens.popularToken
                ChannelVideoFilter.OLDEST -> effectiveTokens.oldestToken
                else -> null
            }
            if (!pickedToken.isNullOrBlank()) {
                res = ChannelInnertubeHelper.fetchChannelTabVideos(
                    browseId = descriptor.browseId,
                    params = descriptor.params,
                    continuationToken = pickedToken,
                    isShortsTab = false,
                    isLiveTab = false,
                    fallbackChannelName = profile.name,
                    fallbackChannelAvatar = profile.avatarUrl,
                    countryCode = countryCode,
                    languageCode = languageCode
                )
            }
        }

        val collected = linkedMapOf<String, VideoItem>()
        filterRegularVideosStrict(res.videos, fromUploadsPlaylist = false).forEach { collected.putIfAbsent(it.id, it) }

        var nextCont = res.nextContinuation
        var extraFetches = 0
        // If filtering out Shorts left the initial batch small, eagerly load next continuation pages
        while (collected.size < 20 && !nextCont.isNullOrBlank() && extraFetches < 3) {
            extraFetches++
            val more = ChannelInnertubeHelper.fetchChannelTabVideos(
                browseId = descriptor.browseId,
                params = descriptor.params,
                continuationToken = nextCont,
                isShortsTab = false,
                isLiveTab = false,
                fallbackChannelName = profile.name,
                fallbackChannelAvatar = profile.avatarUrl,
                countryCode = countryCode,
                languageCode = languageCode
            )
            filterRegularVideosStrict(more.videos, fromUploadsPlaylist = false).forEach { collected.putIfAbsent(it.id, it) }
            val newCont = more.nextContinuation
            if (newCont == nextCont) {
                nextCont = null
                break
            }
            nextCont = newCont
        }

        val effectiveUploadsId = profile.uploadsPlaylistId
            ?: if (profile.channelId.startsWith("UC")) "UU" + profile.channelId.removePrefix("UC") else null
        val canUseDataApi = !effectiveUploadsId.isNullOrBlank() && app.dataApiRepository.isDataApiUsable()
        var dataApiNext: String? = null
        var newPipeNext: Page? = null
        var triedNp = false

        if (collected.isEmpty() && canUseDataApi) {
            val apiPage = app.dataApiRepository.fetchChannelUploadsPage(effectiveUploadsId!!, null)
            filterRegularVideosStrict(apiPage.videos, fromUploadsPlaylist = true).forEach { collected.putIfAbsent(it.id, it) }
            dataApiNext = if (apiPage.hasMore && !apiPage.nextPageToken.isNullOrBlank()) apiPage.nextPageToken else "__DONE__"
        }

        if (collected.isEmpty()) {
            val npRes = app.dataApiRepository.fetchNewPipeChannelTabPage(
                channelUrl = profile.canonicalUrl.ifBlank { channelUrl },
                tabType = ChannelTabType.VIDEOS,
                nextPage = null
            )
            triedNp = true
            filterRegularVideosStrict(npRes.videos, fromUploadsPlaylist = false).forEach { collected.putIfAbsent(it.id, it) }
            newPipeNext = if (npRes.hasMore) npRes.nextPage else null
        }

        var regularVideos = collected.values.toList()
        if (sortCont == null && filter == ChannelVideoFilter.POPULAR) {
            regularVideos = regularVideos.sortedByDescending { it.viewCount }
        } else if (sortCont == null && filter == ChannelVideoFilter.OLDEST) {
            regularVideos = regularVideos.reversed()
        }

        val hasMoreFromUploads = canUseDataApi && dataApiNext != "__DONE__"
        val hasMoreFromNewPipe = newPipeNext != null || (!triedNp && nextCont.isNullOrBlank() && !canUseDataApi)
        updateTabState(ChannelTabType.VIDEOS) {
            ChannelTabContentState(
                videos = regularVideos,
                isLoadingInitial = false,
                hasMore = !nextCont.isNullOrBlank() || hasMoreFromUploads || hasMoreFromNewPipe,
                nextContinuation = nextCont,
                dataApiNextToken = dataApiNext,
                newPipeNextPage = newPipeNext,
                hasTriedNewPipeFallback = triedNp,
                sortTokens = effectiveTokens,
                hasAttemptedLoad = true
            )
        }
    }

    private suspend fun loadShortsTab(
        profile: ChannelProfileData,
        descriptor: ChannelTabDescriptor,
        filter: ChannelVideoFilter
    ) {
        if (filter == ChannelVideoFilter.UNLISTED) {
            val unlistedShorts = _uiState.value.unlistedShortsCache.ifEmpty {
                app.dataApiRepository.fetchChannelUnlistedVideos(profile.channelId, onlyShorts = true)
            }
            updateTabState(ChannelTabType.SHORTS) {
                ChannelTabContentState(
                    videos = unlistedShorts,
                    hasMore = false,
                    hasAttemptedLoad = true,
                    sortTokens = it.sortTokens
                )
            }
            return
        }

        val cachedTokens = _uiState.value.tabStates[ChannelTabType.SHORTS]?.sortTokens ?: ChannelTabSortTokens()
        val sortCont = when (filter) {
            ChannelVideoFilter.LATEST -> cachedTokens.latestToken
            ChannelVideoFilter.POPULAR -> cachedTokens.popularToken
            ChannelVideoFilter.OLDEST -> cachedTokens.oldestToken
            ChannelVideoFilter.UNLISTED -> null
        }

        var res = ChannelInnertubeHelper.fetchChannelTabVideos(
            browseId = descriptor.browseId,
            params = descriptor.params,
            continuationToken = sortCont,
            isShortsTab = true,
            isLiveTab = false,
            fallbackChannelName = profile.name,
            fallbackChannelAvatar = profile.avatarUrl,
            countryCode = countryCode,
            languageCode = languageCode
        )
        val effectiveTokens = cachedTokens.copy(
            latestToken = cachedTokens.latestToken ?: res.sortTokens.latestToken,
            popularToken = cachedTokens.popularToken ?: res.sortTokens.popularToken,
            oldestToken = cachedTokens.oldestToken ?: res.sortTokens.oldestToken
        )

        if (sortCont == null && filter != ChannelVideoFilter.LATEST) {
            val pickedToken = when (filter) {
                ChannelVideoFilter.POPULAR -> effectiveTokens.popularToken
                ChannelVideoFilter.OLDEST -> effectiveTokens.oldestToken
                else -> null
            }
            if (!pickedToken.isNullOrBlank()) {
                res = ChannelInnertubeHelper.fetchChannelTabVideos(
                    browseId = descriptor.browseId,
                    params = descriptor.params,
                    continuationToken = pickedToken,
                    isShortsTab = true,
                    isLiveTab = false,
                    fallbackChannelName = profile.name,
                    fallbackChannelAvatar = profile.avatarUrl,
                    countryCode = countryCode,
                    languageCode = languageCode
                )
            }
        }

        var shortsList = res.videos
            .filter { it.durationSeconds == 0L || it.durationSeconds <= ShortsEligibilityRules.MAX_SHORTS_DURATION_SECONDS }
            .map { it.copy(isShort = true) }
            .distinctBy { it.id }
        val effectiveUploadsId = profile.uploadsPlaylistId
            ?: if (profile.channelId.startsWith("UC")) "UU" + profile.channelId.removePrefix("UC") else null
        val canUseDataApi = !effectiveUploadsId.isNullOrBlank() && app.dataApiRepository.isDataApiUsable()
        var dataApiNext: String? = null
        var newPipeNext: Page? = null
        var triedNp = false

        if (shortsList.isEmpty() && canUseDataApi) {
            val apiPage = app.dataApiRepository.fetchChannelUploadsPage(effectiveUploadsId!!, null)
            shortsList = apiPage.videos.filter { it.isShort }.map { it.copy(isShort = true) }
            dataApiNext = if (apiPage.hasMore && !apiPage.nextPageToken.isNullOrBlank()) apiPage.nextPageToken else "__DONE__"
        }

        if (shortsList.isEmpty()) {
            val npRes = app.dataApiRepository.fetchNewPipeChannelTabPage(
                channelUrl = profile.canonicalUrl.ifBlank { channelUrl },
                tabType = ChannelTabType.SHORTS,
                nextPage = null
            )
            triedNp = true
            shortsList = npRes.videos
                .filter { it.durationSeconds == 0L || it.durationSeconds <= ShortsEligibilityRules.MAX_SHORTS_DURATION_SECONDS }
                .map { it.copy(isShort = true) }
                .distinctBy { it.id }
            newPipeNext = if (npRes.hasMore) npRes.nextPage else null
        }

        if (sortCont == null && filter == ChannelVideoFilter.POPULAR) {
            shortsList = shortsList.sortedByDescending { it.viewCount }
        } else if (sortCont == null && filter == ChannelVideoFilter.OLDEST) {
            shortsList = shortsList.reversed()
        }

        val hasMoreUploads = canUseDataApi && dataApiNext != "__DONE__" && shortsList.isNotEmpty()
        val hasMoreNewPipe = newPipeNext != null || (!triedNp && res.nextContinuation.isNullOrBlank() && !canUseDataApi && shortsList.isNotEmpty())
        updateTabState(ChannelTabType.SHORTS) {
            ChannelTabContentState(
                videos = shortsList,
                isLoadingInitial = false,
                hasMore = !res.nextContinuation.isNullOrBlank() || hasMoreUploads || hasMoreNewPipe,
                nextContinuation = res.nextContinuation,
                dataApiNextToken = dataApiNext,
                newPipeNextPage = newPipeNext,
                hasTriedNewPipeFallback = triedNp,
                sortTokens = effectiveTokens,
                hasAttemptedLoad = true
            )
        }
    }

    private suspend fun loadLiveTab(
        profile: ChannelProfileData,
        descriptor: ChannelTabDescriptor,
        filter: ChannelLiveFilter
    ) {
        val cachedTokens = _uiState.value.tabStates[ChannelTabType.LIVE]?.sortTokens ?: ChannelTabSortTokens()
        val sortCont = if (filter == ChannelLiveFilter.POPULAR) cachedTokens.popularToken else null

        var res = ChannelInnertubeHelper.fetchChannelTabVideos(
            browseId = descriptor.browseId,
            params = descriptor.params,
            continuationToken = sortCont,
            isShortsTab = false,
            isLiveTab = true,
            fallbackChannelName = profile.name,
            fallbackChannelAvatar = profile.avatarUrl,
            countryCode = countryCode,
            languageCode = languageCode
        )
        val effectiveTokens = cachedTokens.copy(
            latestToken = cachedTokens.latestToken ?: res.sortTokens.latestToken,
            popularToken = cachedTokens.popularToken ?: res.sortTokens.popularToken
        )

        if (filter == ChannelLiveFilter.POPULAR && sortCont == null && effectiveTokens.popularToken != null) {
            res = ChannelInnertubeHelper.fetchChannelTabVideos(
                browseId = descriptor.browseId,
                params = descriptor.params,
                continuationToken = effectiveTokens.popularToken,
                isShortsTab = false,
                isLiveTab = true,
                fallbackChannelName = profile.name,
                fallbackChannelAvatar = profile.avatarUrl,
                countryCode = countryCode,
                languageCode = languageCode
            )
        }

        var filtered = applyLiveSubFilter(res.videos, filter)
        if (filter == ChannelLiveFilter.POPULAR && sortCont == null) {
            filtered = filtered.sortedByDescending { it.viewCount }
        }

        updateTabState(ChannelTabType.LIVE) {
            ChannelTabContentState(
                videos = filtered.distinctBy { v -> v.id },
                isLoadingInitial = false,
                hasMore = !res.nextContinuation.isNullOrBlank(),
                nextContinuation = res.nextContinuation,
                sortTokens = effectiveTokens,
                hasAttemptedLoad = true
            )
        }
    }

    private suspend fun loadPlaylistsTab(
        tab: ChannelTabType,
        descriptor: ChannelTabDescriptor
    ) {
        val res = ChannelInnertubeHelper.fetchChannelPlaylists(
            browseId = descriptor.browseId,
            params = descriptor.params,
            continuationToken = null,
            countryCode = countryCode,
            languageCode = languageCode
        )
        val list = if (tab == ChannelTabType.PLAYLISTS && _uiState.value.playlistFilter == ChannelPlaylistFilter.LAST_UPDATED) {
            res.playlists.reversed()
        } else res.playlists

        updateTabState(tab) {
            ChannelTabContentState(
                playlists = list,
                isLoadingInitial = false,
                hasMore = res.hasMore,
                nextContinuation = res.nextPageToken,
                hasAttemptedLoad = true
            )
        }

        if (list.isEmpty() && !res.hasMore && tab != ChannelTabType.RELEASES) {
            hideEmptyOptionalTab(tab)
        }
    }

    private suspend fun loadPostsTab(
        tab: ChannelTabType,
        descriptor: ChannelTabDescriptor
    ) {
        val res = ChannelInnertubeHelper.fetchChannelPosts(
            browseId = descriptor.browseId,
            params = descriptor.params,
            continuationToken = null,
            isViewerCommunity = tab == ChannelTabType.COMMUNITY,
            countryCode = countryCode,
            languageCode = languageCode
        )
        updateTabState(tab) {
            ChannelTabContentState(
                posts = res.posts,
                isLoadingInitial = false,
                hasMore = res.hasMore,
                nextContinuation = res.nextPageToken,
                hasAttemptedLoad = true
            )
        }
        if (res.posts.isEmpty() && !res.hasMore) {
            hideEmptyOptionalTab(tab)
        }
    }

    fun openPostComments(post: CommunityPostModel) {
        _uiState.update {
            it.copy(
                activeCommentPost = post,
                postComments = emptyList(),
                isLoadingPostComments = true
            )
        }
        viewModelScope.launch {
            val result = ChannelInnertubeHelper.fetchPostComments(
                commentsContinuation = post.commentsContinuation.orEmpty(),
                postId = post.id,
                countryCode = countryCode,
                languageCode = languageCode
            )
            _uiState.update {
                it.copy(
                    postComments = result.getOrNull()?.comments.orEmpty(),
                    isLoadingPostComments = false
                )
            }
        }
    }

    fun closePostComments() {
        _uiState.update {
            it.copy(activeCommentPost = null, postComments = emptyList(), isLoadingPostComments = false)
        }
    }

    private fun hideEmptyOptionalTab(tab: ChannelTabType) {
        if (tab == ChannelTabType.HOME || tab == ChannelTabType.VIDEOS || tab == ChannelTabType.SHORTS) return
        _uiState.update { state ->
            val updatedVisible = state.visibleTabs.filterNot { it.type == tab }
            val nextSelected = if (state.selectedTab == tab) {
                updatedVisible.firstOrNull()?.type ?: ChannelTabType.HOME
            } else state.selectedTab
            state.copy(
                visibleTabs = updatedVisible,
                hiddenEmptyTabs = state.hiddenEmptyTabs + tab,
                selectedTab = nextSelected
            )
        }
    }

    private suspend fun filterRegularVideosStrict(
        videos: List<VideoItem>,
        fromUploadsPlaylist: Boolean = false
    ): List<VideoItem> {
        if (videos.isEmpty()) return emptyList()
        val preFiltered = videos.filter { v ->
            !v.isShort &&
                !v.url.contains("/shorts/", ignoreCase = true) &&
                v.id !in confirmedShortIds
        }
        val candidates = if (fromUploadsPlaylist) {
            // Mixed UU... uploads playlist contains both Shorts & regular videos: check non-landscape <=180s items
            preFiltered
                .filter {
                    !it.isLive &&
                        it.durationSeconds in 0L..ShortsEligibilityRules.MAX_SHORTS_DURATION_SECONDS &&
                        (it.aspectRatio == null || it.aspectRatio <= 1.08f)
                }
                .map { it.id }
                .distinct()
        } else {
            // Channel Videos tab comes pre-partitioned by YouTube; only double-check ambiguous non-landscape items
            preFiltered
                .filter {
                    !it.isLive &&
                        it.durationSeconds in 1L..ShortsEligibilityRules.MAX_SHORTS_DURATION_SECONDS &&
                        it.aspectRatio != null && it.aspectRatio <= 1.08f
                }
                .map { it.id }
                .distinct()
        }
        if (candidates.isNotEmpty()) {
            val foundShorts = app.dataApiRepository.verifyShortVideoIds(candidates)
            confirmedShortIds.addAll(foundShorts)
        }
        return preFiltered.filter { v ->
            v.id !in confirmedShortIds || ShortsEligibilityRules.isLandscapeRegularVideo(v)
        }
    }

    private fun applyLiveSubFilter(videos: List<VideoItem>, filter: ChannelLiveFilter): List<VideoItem> {
        return when (filter) {
            ChannelLiveFilter.LIVE_NOW -> videos.filter { it.isLive }
            ChannelLiveFilter.PAST_STREAMS -> videos.filter { !it.isLive }
            else -> videos
        }
    }

    private inline fun updateTabState(
        tab: ChannelTabType,
        crossinline transform: (ChannelTabContentState) -> ChannelTabContentState
    ) {
        _uiState.update { state ->
            val current = state.tabStates[tab] ?: ChannelTabContentState()
            state.copy(tabStates = state.tabStates + (tab to transform(current)))
        }
    }

    class Factory(
        private val app: YouTubeGoApp,
        private val channelUrl: String,
        private val initialTabArg: String
    ) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            return ChannelViewModel(app, channelUrl, initialTabArg) as T
        }
    }
}
