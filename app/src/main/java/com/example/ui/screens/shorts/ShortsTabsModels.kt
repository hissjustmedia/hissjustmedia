package com.example.ui.screens.shorts

import com.example.data.api.LiveStreamItem
import com.example.data.api.SoundTrendItem
import com.example.data.api.YoutubeService
import com.example.data.model.CommentModel
import com.example.data.model.CommunityPostModel
import com.example.data.model.VideoItem

enum class ShortsTopTab(val labelAz: String, val pageIndex: Int) {
    COMMUNITY("Trendlər", 0),
    FOLLOWING("İzləyir", 1),
    FOR_YOU("Sizin üçün", 2);

    companion object {
        fun fromPageIndex(index: Int): ShortsTopTab =
            entries.firstOrNull { it.pageIndex == index } ?: FOR_YOU
    }
}

data class FollowingFeedUiState(
    val videos: List<VideoItem> = emptyList(),
    val isLoading: Boolean = false,
    val hasLoadedOnce: Boolean = false,
    val hasSubscriptions: Boolean = true,
    val errorMessage: String? = null,
    val activeIndex: Int = 0
)

data class CommunityFeedUiState(
    val posts: List<CommunityPostModel> = emptyList(),
    val isLoading: Boolean = false,
    val isRefreshing: Boolean = false,
    val isLoadingMore: Boolean = false,
    val hasMore: Boolean = false,
    val hasLoadedOnce: Boolean = false,
    val errorMessage: String? = null,
    val apiLimitationNotice: String = YoutubeService.COMMUNITY_API_PLACEHOLDER_AZ,
    val activeCommentPost: CommunityPostModel? = null,
    val postComments: List<CommentModel> = emptyList(),
    val isLoadingPostComments: Boolean = false
)

data class LiveFeedUiState(
    val items: List<LiveStreamItem> = emptyList(),
    val isLoading: Boolean = false,
    val isRefreshing: Boolean = false,
    val hasLoadedOnce: Boolean = false,
    val errorMessage: String? = null,
    val isQuotaExceeded: Boolean = false,
    val isMissingApiKey: Boolean = false,
    val nextPageToken: String? = null
)

data class SoundTrendsUiState(
    val items: List<SoundTrendItem> = emptyList(),
    val isLoading: Boolean = false,
    val isRefreshing: Boolean = false,
    val hasLoadedOnce: Boolean = false,
    val errorMessage: String? = null,
    val isQuotaExceeded: Boolean = false,
    val isMissingApiKey: Boolean = false,
    val selectedSoundForCreation: SoundTrendItem? = null
)
