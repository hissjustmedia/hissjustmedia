package com.example.ui.screens.home

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.YouTubeGoApp
import com.example.data.extractor.ListeningSeed
import com.example.data.model.FeedEntry
import com.example.data.model.HomeFilter
import com.example.data.model.ShortsEligibilityRules
import com.example.data.model.VideoItem
import com.example.data.remote.RemoteConfigPayload
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.firstOrNull
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class HomeUiState(
    val selectedFilter: HomeFilter = HomeFilter.ALL,
    val entries: List<FeedEntry> = emptyList(),
    val isLoading: Boolean = true,
    val isLoadingMore: Boolean = false,
    val errorMessage: String? = null,
    val infoNotice: String? = null,
    val hasMore: Boolean = false,
    val countryCode: String = "AZ"
)

private data class HomeRemoteSectionSpec(
    val defaultFilterId: String,
    val showShortsShelf: Boolean,
    val shortsShelfMaxItems: Int,
    val shortsShelfInsertIndex: Int,
    val shortsEnabled: Boolean,
    val postsEnabled: Boolean,
    val feedPageSize: Int
)

class HomeViewModel(application: Application) : AndroidViewModel(application) {

    private val app = application as YouTubeGoApp
    private val dataApi = app.dataApiRepository
    private val innerTubeRepo = app.newPipeRepository
    private val settingsRepo = app.settingsRepository
    private val db = app.database
    private val remoteConfigManager = app.remoteConfigManager

    private val _uiState = MutableStateFlow(HomeUiState())
    val uiState: StateFlow<HomeUiState> = _uiState.asStateFlow()

    private var nextPageToken: String? = null
    private var currentLanguage = "az"
    private var fetchJob: Job? = null
    private var excludedShortIds = mutableSetOf<String>()
    private var hasUserSelectedFilter = false
    private var hasCountryInitialized = false
    private var lastAllBaseEntries: List<FeedEntry> = emptyList()
    private var lastAllShorts: List<VideoItem> = emptyList()

    init {
        viewModelScope.launch {
            settingsRepo.settingsFlow
                .map { it.countryCode to it.languageCode }
                .distinctUntilChanged()
                .collect { (country, lang) ->
                    currentLanguage = lang
                    app.updateRegionalLocalization(lang, country)
                    _uiState.update { it.copy(countryCode = country) }
                    hasCountryInitialized = true
                    loadFeed(reset = true, forceRefresh = false)
                }
        }

        viewModelScope.launch {
            remoteConfigManager.snapshot
                .map { snap ->
                    val cfg = snap.config
                    HomeRemoteSectionSpec(
                        defaultFilterId = cfg.navigation.defaultHomeFilterId,
                        showShortsShelf = cfg.sections.showShortsShelf,
                        shortsShelfMaxItems = cfg.sections.shortsShelfMaxItems,
                        shortsShelfInsertIndex = cfg.sections.shortsShelfInsertIndex,
                        shortsEnabled = cfg.features.shortsEnabled,
                        postsEnabled = cfg.features.postsEnabled,
                        feedPageSize = cfg.parameters.feedPageSize
                    )
                }
                .distinctUntilChanged()
                .collect { spec ->
                    val currentConfig = remoteConfigManager.snapshot.value.config
                    val currentFilter = _uiState.value.selectedFilter
                    if (!spec.postsEnabled && currentFilter == HomeFilter.POSTS) {
                        _uiState.update { it.copy(selectedFilter = HomeFilter.ALL, infoNotice = null) }
                        if (hasCountryInitialized) loadFeed(reset = true, forceRefresh = false)
                        return@collect
                    }

                    if (!hasUserSelectedFilter) {
                        val desiredDefault = HomeFilter.entries.firstOrNull {
                            it.name.equals(spec.defaultFilterId, ignoreCase = true)
                        }
                        if (desiredDefault != null && desiredDefault != currentFilter &&
                            (spec.postsEnabled || desiredDefault != HomeFilter.POSTS)
                        ) {
                            _uiState.update { it.copy(selectedFilter = desiredDefault, infoNotice = null) }
                            if (hasCountryInitialized) loadFeed(reset = true, forceRefresh = false)
                            return@collect
                        }
                    }

                    if (_uiState.value.selectedFilter == HomeFilter.ALL && lastAllBaseEntries.isNotEmpty()) {
                        val updated = applyRemoteAllSections(lastAllBaseEntries, lastAllShorts, currentConfig)
                        _uiState.update { it.copy(entries = updated) }
                    }
                }
        }
    }

    fun selectFilter(filter: HomeFilter) {
        hasUserSelectedFilter = true
        if (_uiState.value.selectedFilter == filter && _uiState.value.entries.isNotEmpty()) return
        _uiState.update { it.copy(selectedFilter = filter, infoNotice = null) }
        loadFeed(reset = true, forceRefresh = false)
    }

    fun refresh() {
        loadFeed(reset = true, forceRefresh = true)
    }

    fun loadMore() {
        val state = _uiState.value
        if (state.isLoading || state.isLoadingMore || !state.hasMore || nextPageToken == null) return
        loadFeed(reset = false, forceRefresh = false)
    }

    private fun applyRemoteAllSections(
        baseEntries: List<FeedEntry>,
        shorts: List<VideoItem>,
        config: RemoteConfigPayload
    ): List<FeedEntry> {
        val pageLimit = config.parameters.feedPageSize.coerceIn(5, 60)
        val cleanBase = baseEntries
            .filterNot { it is FeedEntry.ShortsShelfEntry }
            .take(pageLimit)
            .toMutableList()
        val allowShortsShelf = config.features.shortsEnabled && config.sections.showShortsShelf
        if (allowShortsShelf && shorts.isNotEmpty()) {
            val maxItems = config.sections.shortsShelfMaxItems.coerceIn(1, 12)
            val shelfShorts = shorts.distinctBy { it.id }.take(maxItems)
            if (shelfShorts.isNotEmpty()) {
                val defaultInsert = cleanBase.indexOfFirst { it is FeedEntry.VideoEntry }.let { firstVideoIdx ->
                    if (firstVideoIdx >= 0) firstVideoIdx + 1 else 0
                }
                val requestedInsert = config.sections.shortsShelfInsertIndex
                val insertIdx = (if (requestedInsert >= 0) requestedInsert else defaultInsert)
                    .coerceIn(0, cleanBase.size)
                cleanBase.add(insertIdx, FeedEntry.ShortsShelfEntry(shorts = shelfShorts))
            }
        }
        return cleanBase
    }

    private fun loadFeed(reset: Boolean, forceRefresh: Boolean) {
        fetchJob?.cancel()
        val filter = _uiState.value.selectedFilter
        val country = _uiState.value.countryCode
        val tokenToLoad = if (reset) null else nextPageToken
        val remoteConfig = remoteConfigManager.snapshot.value.config
        val pageLimit = remoteConfig.parameters.feedPageSize.coerceIn(5, 60)

        fetchJob = viewModelScope.launch {
            _uiState.update {
                if (reset) it.copy(isLoading = true, errorMessage = null, infoNotice = null)
                else it.copy(isLoadingMore = true)
            }

            val result = when (filter) {
                HomeFilter.POSTS -> {
                    innerTubeRepo.fetchCommunityPostsFeed(
                        countryCode = country,
                        languageCode = currentLanguage,
                        dataApiRepository = dataApi
                    )
                }

                HomeFilter.MIXES -> {
                    val accountId = app.authRepository.currentAccountId()
                    val liked = runCatching { db.likedVideosDao().observeAll(accountId).firstOrNull().orEmpty() }
                        .getOrDefault(emptyList())
                    val watched = runCatching { db.watchHistoryDao().observeAll(accountId).firstOrNull().orEmpty() }
                        .getOrDefault(emptyList())
                    val seeds = (
                        liked.take(5).map { ListeningSeed(it.videoId, it.title, it.channelName) } +
                            watched.take(8).map { ListeningSeed(it.videoId, it.title, it.channelName) }
                        ).distinctBy { it.videoId }

                    innerTubeRepo.fetchMixesFeed(
                        seeds = seeds,
                        countryCode = country,
                        languageCode = currentLanguage,
                        pageToken = tokenToLoad
                    )
                }

                HomeFilter.ALL -> coroutineScope {
                    val feedDeferred = async {
                        dataApi.fetchHomeFeed(
                            filter = HomeFilter.ALL,
                            countryCode = country,
                            pageToken = tokenToLoad,
                            forceRefresh = forceRefresh,
                            languageCode = currentLanguage
                        )
                    }
                    val allowShortsShelf = remoteConfig.features.shortsEnabled && remoteConfig.sections.showShortsShelf
                    val shortsDeferred = if (reset && allowShortsShelf) {
                        async {
                            innerTubeRepo.fetchGenuineShortsFeed(
                                countryCode = country,
                                languageCode = currentLanguage,
                                pageToken = null,
                                dataApiRepository = dataApi
                            )
                        }
                    } else null

                    val feedResult = feedDeferred.await()
                    val fetchedShorts = shortsDeferred?.await()?.getOrNull()?.videos.orEmpty()
                    if (reset) {
                        excludedShortIds = fetchedShorts.map { it.id }.toMutableSet()
                        lastAllShorts = fetchedShorts.distinctBy { it.id }
                    }
                    val shelfShorts = lastAllShorts.take(remoteConfig.sections.shortsShelfMaxItems.coerceIn(1, 12))
                    if (shelfShorts.isNotEmpty()) {
                        excludedShortIds.addAll(shelfShorts.map { it.id })
                    }

                    feedResult.map { res ->
                        val cleanEntries = res.entries.filterNot { entry ->
                            entry is FeedEntry.VideoEntry && (
                                entry.video.id in excludedShortIds ||
                                    ShortsEligibilityRules.looksLikeShortMetadata(entry.video)
                                )
                        }
                        if (reset) {
                            lastAllBaseEntries = cleanEntries
                            res.copy(entries = applyRemoteAllSections(cleanEntries, lastAllShorts, remoteConfigManager.snapshot.value.config))
                        } else {
                            lastAllBaseEntries = (lastAllBaseEntries + cleanEntries).distinctBy { it.stableKey }
                            res.copy(entries = cleanEntries.take(pageLimit))
                        }
                    }
                }

                else -> {
                    dataApi.fetchHomeFeed(
                        filter = filter,
                        countryCode = country,
                        pageToken = tokenToLoad,
                        forceRefresh = forceRefresh,
                        languageCode = currentLanguage
                    ).map { res ->
                        res.copy(
                            entries = res.entries.filterNot { entry ->
                                entry is FeedEntry.VideoEntry && (
                                    entry.video.id in excludedShortIds ||
                                        ShortsEligibilityRules.looksLikeShortMetadata(entry.video)
                                    )
                            }.take(pageLimit)
                        )
                    }
                }
            }

            result.onSuccess { res ->
                nextPageToken = res.nextPageToken
                _uiState.update { state ->
                    val combined = if (reset) res.entries else (state.entries + res.entries).distinctBy { it.stableKey }
                    state.copy(
                        entries = combined,
                        isLoading = false,
                        isLoadingMore = false,
                        hasMore = res.hasMore && !res.nextPageToken.isNullOrBlank(),
                        infoNotice = res.infoNotice,
                        errorMessage = if (combined.isEmpty()) res.statusMessage ?: "Bu kateqoriyada məzmun tapılmadı." else null
                    )
                }
            }.onFailure { err ->
                _uiState.update {
                    it.copy(
                        isLoading = false,
                        isLoadingMore = false,
                        errorMessage = err.message ?: "Məzmun yüklənə bilmədi."
                    )
                }
            }
        }
    }
}

