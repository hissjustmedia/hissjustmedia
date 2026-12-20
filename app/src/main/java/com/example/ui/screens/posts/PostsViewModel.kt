package com.example.ui.screens.posts

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.YouTubeGoApp
import com.example.data.api.YouTubeDataApiParser
import com.example.data.extractor.ChannelInnertubeHelper
import com.example.data.model.CommentModel
import com.example.data.model.CommunityPostModel
import com.example.data.model.TrendingCategory
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.firstOrNull
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

data class PostsUiState(
    val posts: List<CommunityPostModel> = emptyList(),
    val isLoading: Boolean = true,
    val isRefreshing: Boolean = false,
    val isLoadingMore: Boolean = false,
    val hasMore: Boolean = false,
    val errorMessage: String? = null,
    val activeCommentPost: CommunityPostModel? = null,
    val postComments: List<CommentModel> = emptyList(),
    val isLoadingPostComments: Boolean = false
)

class PostsViewModel(application: Application) : AndroidViewModel(application) {
    private val app = application as YouTubeGoApp
    private val dataApi = app.dataApiRepository
    private val newPipeRepo = app.newPipeRepository
    private val db = app.database

    private val _uiState = MutableStateFlow(PostsUiState())
    val uiState: StateFlow<PostsUiState> = _uiState.asStateFlow()

    private var countryCode: String = "AZ"
    private var languageCode: String = "az"
    private val continuationByChannel = linkedMapOf<String, String>()
    private val seenPostIds = LinkedHashSet<String>()

    init {
        viewModelScope.launch {
            app.settingsRepository.settingsFlow
                .map { it.countryCode to it.languageCode }
                .distinctUntilChanged()
                .collect { (country, lang) ->
                    val regionChanged = country != countryCode || lang != languageCode
                    countryCode = country
                    languageCode = lang
                    app.updateRegionalLocalization(lang, country)
                    if (regionChanged || _uiState.value.posts.isEmpty()) {
                        loadInitialPosts(forceRefresh = regionChanged)
                    }
                }
        }
    }

    fun refresh() {
        loadInitialPosts(forceRefresh = true)
    }

    private fun loadInitialPosts(forceRefresh: Boolean) {
        viewModelScope.launch {
            val hadContent = _uiState.value.posts.isNotEmpty()
            _uiState.update {
                it.copy(
                    isLoading = !hadContent || !forceRefresh,
                    isRefreshing = hadContent && forceRefresh,
                    errorMessage = null
                )
            }

            if (forceRefresh) {
                continuationByChannel.clear()
                seenPostIds.clear()
            }

            runCatching {
                val candidateChannels = discoverCandidateChannelIds()
                val fetched = withContext(Dispatchers.IO) {
                    coroutineScope {
                        candidateChannels.map { cid ->
                            async {
                                cid to ChannelInnertubeHelper.fetchChannelPosts(
                                    browseId = cid,
                                    params = POSTS_TAB_PARAMS,
                                    continuationToken = null,
                                    countryCode = countryCode,
                                    languageCode = languageCode
                                )
                            }
                        }.awaitAll()
                    }
                }

                val perChannelLists = mutableListOf<List<CommunityPostModel>>()
                val nextTokens = linkedMapOf<String, String>()
                fetched.forEach { (cid, page) ->
                    val valid = page.posts.filter(::isValidCommunityPost)
                    if (valid.isNotEmpty()) {
                        perChannelLists.add(valid)
                    }
                    val token = page.nextPageToken
                    if (!token.isNullOrBlank()) {
                        nextTokens[cid] = token
                    }
                }

                val interleaved = interleavePosts(perChannelLists).filter { post ->
                    seenPostIds.add(post.id)
                }
                val enriched = dataApi.enrichPostsWithOac(interleaved)

                continuationByChannel.clear()
                continuationByChannel.putAll(nextTokens)

                enriched
            }.onSuccess { posts ->
                _uiState.update {
                    it.copy(
                        posts = posts,
                        isLoading = false,
                        isRefreshing = false,
                        hasMore = continuationByChannel.isNotEmpty(),
                        errorMessage = if (posts.isEmpty()) "Hazırda icma postları tapılmadı." else null
                    )
                }
            }.onFailure { err ->
                _uiState.update {
                    it.copy(
                        isLoading = false,
                        isRefreshing = false,
                        errorMessage = if (it.posts.isEmpty()) {
                            err.message ?: "Postlar yüklənərkən xəta baş verdi."
                        } else null
                    )
                }
            }
        }
    }

    fun loadMore() {
        val current = _uiState.value
        if (current.isLoadingMore || current.isLoading || continuationByChannel.isEmpty()) return

        viewModelScope.launch {
            _uiState.update { it.copy(isLoadingMore = true) }
            val batchTokens = continuationByChannel.entries.take(6).map { it.key to it.value }
            batchTokens.forEach { (cid, _) -> continuationByChannel.remove(cid) }

            runCatching {
                val fetched = withContext(Dispatchers.IO) {
                    coroutineScope {
                        batchTokens.map { (cid, token) ->
                            async {
                                cid to ChannelInnertubeHelper.fetchChannelPosts(
                                    browseId = cid,
                                    params = POSTS_TAB_PARAMS,
                                    continuationToken = token,
                                    countryCode = countryCode,
                                    languageCode = languageCode
                                )
                            }
                        }.awaitAll()
                    }
                }

                val perChannelLists = mutableListOf<List<CommunityPostModel>>()
                fetched.forEach { (cid, page) ->
                    val valid = page.posts.filter(::isValidCommunityPost)
                    if (valid.isNotEmpty()) {
                        perChannelLists.add(valid)
                    }
                    val nextTok = page.nextPageToken
                    if (!nextTok.isNullOrBlank()) {
                        continuationByChannel[cid] = nextTok
                    }
                }

                val newPosts = interleavePosts(perChannelLists).filter { post ->
                    seenPostIds.add(post.id)
                }
                dataApi.enrichPostsWithOac(newPosts)
            }.onSuccess { nextBatch ->
                _uiState.update { st ->
                    st.copy(
                        posts = st.posts + nextBatch,
                        isLoadingMore = false,
                        hasMore = continuationByChannel.isNotEmpty()
                    )
                }
            }.onFailure {
                _uiState.update { st ->
                    st.copy(
                        isLoadingMore = false,
                        hasMore = continuationByChannel.isNotEmpty()
                    )
                }
            }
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
            it.copy(
                activeCommentPost = null,
                postComments = emptyList(),
                isLoadingPostComments = false
            )
        }
    }

    private suspend fun discoverCandidateChannelIds(): List<String> {
        val ids = LinkedHashSet<String>()

        // 1. User's subscribed channels first
        runCatching {
            val subs = db.subscriptionDao().observeAll(app.authRepository.currentAccountId()).firstOrNull()
            subs?.forEach { sub ->
                val cid = YouTubeDataApiParser.extractChannelId(sub.channelUrl)
                if (cid.startsWith("UC")) ids.add(cid)
            }
        }

        // 2. Dynamic channels from regional trending + music trending
        if (dataApi.isDataApiUsable()) {
            val nowTrending = dataApi.fetchTrending(TrendingCategory.NOW, countryCode, forceRefresh = false)
                .getOrNull()?.videos.orEmpty()
            val musicTrending = dataApi.fetchTrending(TrendingCategory.MUSIC, countryCode, forceRefresh = false)
                .getOrNull()?.videos.orEmpty()
            (nowTrending + musicTrending).forEach { v ->
                val cid = YouTubeDataApiParser.extractChannelId(v.channelUrl)
                if (cid.startsWith("UC")) ids.add(cid)
            }
        } else {
            val trendingResult = runCatching {
                newPipeRepo.fetchTrendingKiosk(TrendingCategory.NOW, countryCode, languageCode, null, false).getOrNull()?.videos.orEmpty()
            }.getOrDefault(emptyList())
            trendingResult.forEach { v ->
                val cid = YouTubeDataApiParser.extractChannelId(v.channelUrl)
                if (cid.startsWith("UC")) ids.add(cid)
            }
        }

        // 3. Regional/active fallback creator channels if trending yielded too few
        if (ids.size < 8) {
            FALLBACK_ACTIVE_CHANNELS.forEach { ids.add(it) }
        }

        return ids.take(12)
    }

    private fun isValidCommunityPost(post: CommunityPostModel): Boolean {
        if (post.id.isBlank()) return false
        return post.text.isNotBlank() ||
            post.imageUrls.isNotEmpty() ||
            post.pollOptions.isNotEmpty() ||
            post.linkedVideo != null
    }

    private fun interleavePosts(lists: List<List<CommunityPostModel>>): List<CommunityPostModel> {
        if (lists.isEmpty()) return emptyList()
        val result = mutableListOf<CommunityPostModel>()
        val maxLen = lists.maxOfOrNull { it.size } ?: 0
        for (idx in 0 until maxLen) {
            lists.forEach { list ->
                if (idx < list.size) {
                    result.add(list[idx])
                }
            }
        }
        return result
    }

    companion object {
        private const val POSTS_TAB_PARAMS = "EgVwb3N0c_IGBAoCEgA%3D"
        private val FALLBACK_ACTIVE_CHANNELS = listOf(
            "UCX6OQ3DkcsbYNE6H8uQQuVA",
            "UC-lHJZR3Gqxm24_Vd_AJ5Yw",
            "UCBJycsmduvYEL83R_U4JriQ",
            "UC_x5XG1OV2P6uZZ5FSM9Ttw",
            "UCXuqSBlHAE6Xw-yeJA0Tunw",
            "UCq-Fj5jknLsUf-MWSy4_brA",
            "UC9-y-6csu5WGm29I7JiwpnA",
            "UCVHFbqXqoYvEWM1Ddxl0QDg"
        )
    }
}
