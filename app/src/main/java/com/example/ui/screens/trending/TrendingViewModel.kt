package com.example.ui.screens.trending

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.YouTubeGoApp
import com.example.data.model.SupportedCountries
import com.example.data.model.TrendingCategory
import com.example.data.model.VideoItem
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class TrendingCategoryUiState(
    val videos: List<VideoItem> = emptyList(),
    val isLoading: Boolean = true,
    val isLoadingMore: Boolean = false,
    val isRefreshing: Boolean = false,
    val isSupported: Boolean = true,
    val statusMessage: String? = null,
    val errorMessage: String? = null,
    val hasMore: Boolean = false,
    val nextPageToken: String? = null,
    val lastUpdatedMs: Long = 0L,
    val hasAttemptedLoad: Boolean = false
)

data class TrendingUiState(
    val selectedCategory: TrendingCategory = TrendingCategory.NOW,
    val selectedCountryCode: String = SupportedCountries.detectDefaultCountry().code,
    val autoCountryEnabled: Boolean = true,
    val categoryStates: Map<TrendingCategory, TrendingCategoryUiState> = TrendingCategory.entries.associateWith {
        TrendingCategoryUiState(isLoading = true)
    },
    val videos: List<VideoItem> = emptyList(),
    val isLoading: Boolean = true,
    val isLoadingMore: Boolean = false,
    val isSupported: Boolean = true,
    val statusMessage: String? = null,
    val errorMessage: String? = null,
    val hasMore: Boolean = false
) {
    fun stateFor(category: TrendingCategory): TrendingCategoryUiState =
        categoryStates[category] ?: TrendingCategoryUiState(isLoading = true)
}

class TrendingViewModel(application: Application) : AndroidViewModel(application) {

    private val app = application as YouTubeGoApp
    private val dataApi = app.dataApiRepository
    private val settingsRepo = app.settingsRepository

    private val _uiState = MutableStateFlow(
        TrendingUiState(
            selectedCountryCode = SupportedCountries.detectDeviceCountry(application).code
        )
    )
    val uiState: StateFlow<TrendingUiState> = _uiState.asStateFlow()

    private var currentLanguage: String = "az"
    private var previousCountryCode: String? = null
    private var settingsReady: Boolean = false
    private val fetchJobs = mutableMapOf<TrendingCategory, Job>()

    init {
        viewModelScope.launch {
            settingsRepo.settingsFlow
                .map { Triple(it.countryCode, it.autoCountryEnabled, it.languageCode) }
                .distinctUntilChanged()
                .collect { (country, auto, lang) ->
                    val countryChanged = previousCountryCode != null && previousCountryCode != country
                    val wasReady = settingsReady
                    previousCountryCode = country
                    currentLanguage = lang
                    settingsReady = true
                    app.updateRegionalLocalization(lang, country)

                    if (countryChanged || !wasReady) {
                        fetchJobs.values.forEach { it.cancel() }
                        fetchJobs.clear()
                        _uiState.update { current ->
                            val resetMap = TrendingCategory.entries.associateWith {
                                TrendingCategoryUiState(isLoading = it == current.selectedCategory)
                            }
                            syncMirrorFields(
                                current.copy(
                                    selectedCountryCode = country,
                                    autoCountryEnabled = auto,
                                    categoryStates = resetMap
                                )
                            )
                        }
                        loadCategory(
                            category = _uiState.value.selectedCategory,
                            reset = true,
                            forceRefresh = countryChanged,
                            silent = false
                        )
                    } else {
                        _uiState.update { current ->
                            current.copy(
                                selectedCountryCode = country,
                                autoCountryEnabled = auto
                            )
                        }
                    }
                }
        }
    }

    fun selectCategory(category: TrendingCategory) {
        _uiState.update { current ->
            if (current.selectedCategory == category) current
            else syncMirrorFields(current.copy(selectedCategory = category))
        }
        ensureCategoryLoaded(category)
    }

    fun ensureCategoryLoaded(category: TrendingCategory) {
        if (!settingsReady) return
        val catState = _uiState.value.stateFor(category)
        val isStale = catState.lastUpdatedMs <= 0L ||
            (System.currentTimeMillis() - catState.lastUpdatedMs) >= AUTO_REFRESH_INTERVAL_MS
        if (!catState.hasAttemptedLoad && catState.videos.isEmpty()) {
            loadCategory(
                category = category,
                reset = true,
                forceRefresh = false,
                silent = false
            )
        } else if (isStale && fetchJobs[category]?.isActive != true) {
            loadCategory(
                category = category,
                reset = true,
                forceRefresh = true,
                silent = catState.videos.isNotEmpty()
            )
        }
    }

    fun selectCountry(countryCode: String, autoEnabled: Boolean = false) {
        viewModelScope.launch {
            settingsRepo.setCountry(countryCode, autoEnabled)
        }
    }

    fun refresh(category: TrendingCategory = _uiState.value.selectedCategory) {
        if (!settingsReady) return
        val existingVideos = _uiState.value.stateFor(category).videos
        loadCategory(
            category = category,
            reset = true,
            forceRefresh = true,
            silent = existingVideos.isNotEmpty()
        )
    }

    fun autoRefreshActiveCategory() {
        if (!settingsReady) return
        val activeCategory = _uiState.value.selectedCategory
        val catState = _uiState.value.stateFor(activeCategory)
        if (catState.isLoading || catState.isLoadingMore || catState.isRefreshing) return
        loadCategory(
            category = activeCategory,
            reset = true,
            forceRefresh = true,
            silent = catState.videos.isNotEmpty()
        )
    }

    fun loadMore(category: TrendingCategory = _uiState.value.selectedCategory) {
        if (!settingsReady) return
        val state = _uiState.value.stateFor(category)
        if (state.isLoading || state.isLoadingMore || !state.hasMore || state.nextPageToken.isNullOrBlank()) return
        if (state.videos.size >= category.targetCount) return
        loadCategory(
            category = category,
            reset = false,
            forceRefresh = false,
            silent = false
        )
    }

    private fun loadCategory(
        category: TrendingCategory,
        reset: Boolean,
        forceRefresh: Boolean,
        silent: Boolean
    ) {
        fetchJobs[category]?.cancel()
        val stateSnapshot = _uiState.value
        val country = stateSnapshot.selectedCountryCode
        val tokenToLoad = if (reset) null else stateSnapshot.stateFor(category).nextPageToken

        fetchJobs[category] = viewModelScope.launch {
            updateCategoryState(category) { current ->
                when {
                    !reset -> current.copy(isLoadingMore = true)
                    silent && current.videos.isNotEmpty() -> current.copy(isRefreshing = true)
                    else -> current.copy(
                        isLoading = true,
                        isRefreshing = false,
                        errorMessage = null,
                        statusMessage = null,
                        isSupported = true
                    )
                }
            }

            dataApi.fetchTrending(
                category = category,
                countryCode = country,
                pageToken = tokenToLoad,
                forceRefresh = forceRefresh,
                languageCode = currentLanguage
            ).onSuccess { result ->
                val nowMs = System.currentTimeMillis()
                updateCategoryState(category) { current ->
                    // During a silent background refresh, keep previous real videos if remote briefly returns empty unsupported response.
                    if (silent && reset && result.videos.isEmpty() && current.videos.isNotEmpty()) {
                        return@updateCategoryState current.copy(
                            isLoading = false,
                            isLoadingMore = false,
                            isRefreshing = false,
                            hasAttemptedLoad = true,
                            lastUpdatedMs = nowMs
                        )
                    }
                    val merged = if (reset) {
                        result.videos.distinctBy { it.id }
                    } else {
                        (current.videos + result.videos).distinctBy { it.id }
                    }
                    val capped = merged.take(category.targetCount)
                    current.copy(
                        videos = capped,
                        isLoading = false,
                        isLoadingMore = false,
                        isRefreshing = false,
                        isSupported = result.isSupported,
                        statusMessage = result.statusMessage,
                        errorMessage = null,
                        nextPageToken = result.nextPageToken,
                        hasMore = result.hasMore &&
                            capped.size < category.targetCount &&
                            !result.nextPageToken.isNullOrBlank(),
                        hasAttemptedLoad = true,
                        lastUpdatedMs = nowMs
                    )
                }
            }.onFailure { err ->
                val nowMs = System.currentTimeMillis()
                updateCategoryState(category) { current ->
                    if (silent && current.videos.isNotEmpty()) {
                        current.copy(
                            isLoading = false,
                            isLoadingMore = false,
                            isRefreshing = false,
                            hasAttemptedLoad = true,
                            lastUpdatedMs = nowMs
                        )
                    } else {
                        current.copy(
                            isLoading = false,
                            isLoadingMore = false,
                            isRefreshing = false,
                            errorMessage = err.message ?: "",
                            hasAttemptedLoad = true,
                            lastUpdatedMs = nowMs
                        )
                    }
                }
            }
        }
    }

    private fun updateCategoryState(
        category: TrendingCategory,
        transform: (TrendingCategoryUiState) -> TrendingCategoryUiState
    ) {
        _uiState.update { current ->
            val updated = transform(current.stateFor(category))
            val newMap = current.categoryStates.toMutableMap().apply {
                put(category, updated)
            }
            syncMirrorFields(current.copy(categoryStates = newMap))
        }
    }

    private fun syncMirrorFields(state: TrendingUiState): TrendingUiState {
        val active = state.stateFor(state.selectedCategory)
        return state.copy(
            videos = active.videos,
            isLoading = active.isLoading,
            isLoadingMore = active.isLoadingMore,
            isSupported = active.isSupported,
            statusMessage = active.statusMessage,
            errorMessage = active.errorMessage,
            hasMore = active.hasMore
        )
    }

    companion object {
        const val AUTO_REFRESH_INTERVAL_MS = 60_000L
    }
}
