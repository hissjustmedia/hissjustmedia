package com.example.account

import com.example.data.model.CommentModel

class AccountAuthRequiredException(
    message: String = "Bu əməliyyat üçün YouTube hesabınıza («Siz» -> Google hesabı ilə daxil ol) daxil olun."
) : IllegalStateException(message)

class AccountTransientNetworkException(
    message: String = "İnternet bağlantısı zəifdir. Əməliyyat arxa planda yenidən yoxlanılacaq."
) : Exception(message)

data class YouTubeWebSessionConfig(
    val apiKey: String,
    val clientVersion: String,
    val visitorData: String? = null,
    val delegatedSessionId: String? = null,
    val sessionIndex: String = "0",
    val userSessionId: String? = null,
    val cookieHeader: String,
    val cookieMap: Map<String, String>,
    val fetchedAtMs: Long = System.currentTimeMillis(),
    val webClientVersion: String = clientVersion,
    val mwebClientVersion: String = YouTubeWebSessionProvider.DEFAULT_MWEB_CLIENT_VERSION
) {
    fun clientVersionFor(clientName: String): String {
        return if (clientName.equals("MWEB", ignoreCase = true)) {
            mwebClientVersion.ifBlank { YouTubeWebSessionProvider.DEFAULT_MWEB_CLIENT_VERSION }
        } else {
            webClientVersion.ifBlank { clientVersion.ifBlank { YouTubeWebSessionProvider.DEFAULT_WEB_CLIENT_VERSION } }
        }
    }
}

data class RemoteSubscriptionChannel(
    val channelId: String,
    val channelName: String,
    val channelUrl: String,
    val avatarUrl: String,
    val handle: String = ""
)

data class SubscriptionsPageResult(
    val channels: List<RemoteSubscriptionChannel>,
    val nextContinuationToken: String? = null,
    val clientName: String = "MWEB"
)

data class RemotePlaylistEntry(
    val playlistId: String,
    val title: String,
    val containsVideo: Boolean = false,
    val isWatchLater: Boolean = false,
    val videoCount: Int = 0,
    val setVideoId: String? = null
)

data class VideoAccountEngagementState(
    val videoId: String,
    val isLiked: Boolean? = null,
    val isSubscribed: Boolean? = null,
    val resolvedChannelId: String? = null,
    val createCommentParams: String? = null
)

data class CommentMutationResult(
    val comment: CommentModel,
    val totalCommentCount: Long? = null
)

data class RemotePlaylistVideoItem(
    val videoId: String,
    val url: String,
    val title: String,
    val channelName: String,
    val thumbnailUrl: String,
    val durationText: String,
    val setVideoId: String? = null
)

data class RemoteHistoryVideoItem(
    val videoId: String,
    val url: String,
    val title: String,
    val channelName: String,
    val thumbnailUrl: String,
    val durationText: String,
    val watchedAtMs: Long
)

