package com.example.ui.screens.search

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.YouTubeGoApp
import com.example.data.local.SearchHistoryEntity
import com.example.data.model.FeedEntry
import com.example.data.model.SearchFilter
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class SearchUiState(
    val query: String = "",
    val submittedQuery: String = "",
    val selectedFilter: SearchFilter = SearchFilter.ALL,
    val results: List<FeedEntry> = emptyList(),
    val isLoading: Boolean = false,
    val isLoadingMore: Boolean = false,
    val hasMore: Boolean = false,
    val errorMessage: String? = null
)

class SearchViewModel(application: Application) : AndroidViewModel(application) {
    private val app = application as YouTubeGoApp
    private val dataApi = app.dataApiRepository
    private val settingsRepo = app.settingsRepository
    private val searchDao = app.database.searchHistoryDao()

    private val _uiState = MutableStateFlow(SearchUiState())
    val uiState: StateFlow<SearchUiState> = _uiState.asStateFlow()

    val searchHistory: StateFlow<List<String>> = searchDao.observeRecent()
        .map { list -> list.map { it.query } }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    private var nextPageToken: String? = null
    private var currentCountryCode = "AZ"
    private var currentLanguageCode = "az"
    private var hasInitializedLocale = false
    private var searchJob: Job? = null

    init {
        viewModelScope.launch {
            settingsRepo.settingsFlow
                .map { it.countryCode to it.languageCode }
                .distinctUntilChanged()
                .collect { (country, lang) ->
                    val changed = hasInitializedLocale && (country != currentCountryCode || lang != currentLanguageCode)
                    hasInitializedLocale = true
                    currentCountryCode = country
                    currentLanguageCode = lang
                    app.updateRegionalLocalization(lang, country)
                    val activeQuery = _uiState.value.submittedQuery
                    if (changed && activeQuery.isNotBlank()) {
                        performSearch(activeQuery, reset = true)
                    }
                }
        }
    }

    fun onQueryChange(newQuery: String) {
        _uiState.update { it.copy(query = newQuery) }
    }

    fun selectFilter(filter: SearchFilter) {
        if (_uiState.value.selectedFilter == filter) return
        _uiState.update { it.copy(selectedFilter = filter) }
        val q = _uiState.value.submittedQuery.ifBlank { _uiState.value.query }
        if (q.isNotBlank()) {
            performSearch(q, reset = true)
        }
    }

    fun submitSearch(queryOverride: String? = null) {
        val target = (queryOverride ?: _uiState.value.query).trim()
        if (target.isBlank()) return
        _uiState.update { it.copy(query = target, submittedQuery = target) }
        viewModelScope.launch {
            searchDao.upsert(SearchHistoryEntity(query = target))
        }
        performSearch(target, reset = true)
    }

    fun deleteHistoryItem(query: String) {
        viewModelScope.launch { searchDao.deleteQuery(query) }
    }

    fun clearHistory() {
        viewModelScope.launch { searchDao.clearAll() }
    }

    fun clearResults() {
        searchJob?.cancel()
        nextPageToken = null
        _uiState.update {
            it.copy(
                query = "",
                submittedQuery = "",
                results = emptyList(),
                isLoading = false,
                isLoadingMore = false,
                hasMore = false,
                errorMessage = null
            )
        }
    }

    fun loadMore() {
        val state = _uiState.value
        if (state.isLoading || state.isLoadingMore || !state.hasMore || nextPageToken == null) return
        if (state.submittedQuery.isBlank()) return
        performSearch(state.submittedQuery, reset = false)
    }

    private fun performSearch(query: String, reset: Boolean) {
        searchJob?.cancel()
        val filter = _uiState.value.selectedFilter
        val tokenToLoad = if (reset) null else nextPageToken

        searchJob = viewModelScope.launch {
            _uiState.update {
                if (reset) it.copy(isLoading = true, errorMessage = null)
                else it.copy(isLoadingMore = true)
            }

            dataApi.search(query, filter, currentCountryCode, tokenToLoad, currentLanguageCode)
                .onSuccess { res ->
                    nextPageToken = res.nextPageToken
                    _uiState.update { curr ->
                        val merged = if (reset) res.entries else (curr.results + res.entries).distinctBy { it.stableKey }
                        curr.copy(
                            results = merged,
                            isLoading = false,
                            isLoadingMore = false,
                            hasMore = res.hasMore && !res.nextPageToken.isNullOrBlank(),
                            errorMessage = if (merged.isEmpty()) "Axtarışa uyğun nəticə tapılmadı." else null
                        )
                    }
                }
                .onFailure { err ->
                    _uiState.update {
                        it.copy(
                            isLoading = false,
                            isLoadingMore = false,
                            errorMessage = err.message ?: "Axtarış zamanı xəta baş verdi."
                        )
                    }
                }
        }
    }
}

