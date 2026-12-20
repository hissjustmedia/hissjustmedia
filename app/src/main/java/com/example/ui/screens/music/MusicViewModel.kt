package com.example.ui.screens.music

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.YouTubeGoApp
import com.example.data.model.MusicHubData
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class MusicUiState(
    val data: MusicHubData? = null,
    val isLoading: Boolean = true,
    val errorMessage: String? = null
)

class MusicViewModel(application: Application) : AndroidViewModel(application) {
    private val app = application as YouTubeGoApp
    private val repository = app.newPipeRepository
    private val dataApi = app.dataApiRepository
    private val settingsRepo = app.settingsRepository

    private val _uiState = MutableStateFlow(MusicUiState())
    val uiState: StateFlow<MusicUiState> = _uiState.asStateFlow()

    private var countryCode = "AZ"
    private var languageCode = "az"

    init {
        viewModelScope.launch {
            settingsRepo.settingsFlow
                .map { it.countryCode to it.languageCode }
                .distinctUntilChanged()
                .collect { (country, lang) ->
                    val changed = country != countryCode
                    countryCode = country
                    languageCode = lang
                    app.updateRegionalLocalization(lang, country)
                    loadMusic(forceRefresh = changed)
                }
        }
    }

    fun refresh() = loadMusic(forceRefresh = true)

    private fun loadMusic(forceRefresh: Boolean) {
        viewModelScope.launch {
            _uiState.update { it.copy(isLoading = true, errorMessage = null) }
            repository.fetchMusicHub(countryCode, languageCode, forceRefresh)
                .onSuccess { rawHub ->
                    val apiEnrichedHub = if (dataApi.isDataApiUsable()) {
                        val allIds = (rawHub.popularSongs + rawHub.newSongs + rawHub.musicVideos + rawHub.officialClips)
                            .map { it.id }
                            .distinct()
                        val apiMap = dataApi.fetchVideoMetadataBatch(allIds).getOrDefault(emptyMap())
                        fun List<com.example.data.model.VideoItem>.mergeApi() = map { track ->
                            val api = apiMap[track.id] ?: return@map track
                            track.copy(
                                viewCount = api.viewCount,
                                viewCountText = track.albumName.ifBlank { api.viewCountText },
                                durationSeconds = if (track.durationSeconds > 0) track.durationSeconds else api.durationSeconds,
                                durationText = track.durationText.ifBlank { api.durationText },
                                likeCount = api.likeCount,
                                dislikeCount = if (api.dislikeCount >= 0L) api.dislikeCount else track.dislikeCount,
                                isOfficialArtistChannel = api.isOfficialArtistChannel || track.isOfficialArtistChannel,
                                isVerified = track.isVerified || api.isVerified || api.isOfficialArtistChannel
                            )
                        }
                        rawHub.copy(
                            popularSongs = rawHub.popularSongs.mergeApi(),
                            newSongs = rawHub.newSongs.mergeApi(),
                            musicVideos = rawHub.musicVideos.mergeApi(),
                            officialClips = rawHub.officialClips.mergeApi()
                        )
                    } else rawHub

                    val allChannelRefs = buildList {
                        (apiEnrichedHub.musicVideos + apiEnrichedHub.newSongs + apiEnrichedHub.popularSongs + apiEnrichedHub.officialClips).forEach {
                            if (!it.isTopicMusic && !com.example.data.extractor.TopicChannelRules.isTopicChannel(it.channelName)) {
                                add(it.channelUrl)
                            }
                        }
                        apiEnrichedHub.playlists.forEach {
                            if (!com.example.data.extractor.TopicChannelRules.isTopicChannel(it.uploaderName)) {
                                add(it.uploaderUrl)
                            }
                        }
                        apiEnrichedHub.musicChannels.forEach {
                            if (!com.example.data.extractor.TopicChannelRules.isTopicChannel(it.name)) {
                                add(it.url)
                            }
                        }
                    }.distinct()

                    val oacMap = dataApi.resolveOfficialArtistChannels(allChannelRefs, countryCode, languageCode)
                    fun List<com.example.data.model.VideoItem>.applyOac() = map { v ->
                        val isTopic = v.isTopicMusic || com.example.data.extractor.TopicChannelRules.isTopicChannel(v.channelName)
                        if (isTopic) {
                            v.copy(isOfficialArtistChannel = false)
                        } else {
                            val cid = com.example.data.api.YouTubeDataApiParser.extractChannelId(v.channelUrl)
                            val oac = oacMap[cid] ?: v.isOfficialArtistChannel
                            v.copy(isOfficialArtistChannel = oac, isVerified = v.isVerified || oac)
                        }
                    }

                    val enrichedHub = apiEnrichedHub.copy(
                        musicVideos = apiEnrichedHub.musicVideos.applyOac(),
                        newSongs = apiEnrichedHub.newSongs.applyOac(),
                        popularSongs = apiEnrichedHub.popularSongs.applyOac(),
                        officialClips = apiEnrichedHub.officialClips.applyOac(),
                        playlists = apiEnrichedHub.playlists.map { pl ->
                            val isTopic = com.example.data.extractor.TopicChannelRules.isTopicChannel(pl.uploaderName)
                            val cid = com.example.data.api.YouTubeDataApiParser.extractChannelId(pl.uploaderUrl)
                            val oac = !isTopic && (oacMap[cid] ?: pl.isOfficialArtistChannel)
                            pl.copy(isOfficialArtistChannel = oac, isVerified = pl.isVerified || oac)
                        },
                        musicChannels = apiEnrichedHub.musicChannels.map { ch ->
                            val isTopic = com.example.data.extractor.TopicChannelRules.isTopicChannel(ch.name)
                            val cid = com.example.data.api.YouTubeDataApiParser.extractChannelId(ch.url)
                            val oac = !isTopic && (oacMap[cid] ?: ch.isOfficialArtistChannel)
                            ch.copy(isOfficialArtistChannel = oac, isVerified = ch.isVerified || oac)
                        }
                    )

                    _uiState.update { it.copy(data = enrichedHub, isLoading = false, errorMessage = null) }
                }
                .onFailure { err ->
                    _uiState.update {
                        it.copy(
                            isLoading = false,
                            errorMessage = err.message ?: "Musiqi bölməsi yüklənə bilmədi."
                        )
                    }
                }
        }
    }
}
