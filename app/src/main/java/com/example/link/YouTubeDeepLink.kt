package com.example.link

/**
 * YouTube Go tətbiqində tanınan və daxili səhifələrə yönləndirilən
 * bütün YouTube link növləri.
 */
sealed interface YouTubeDeepLink {
    val rawUrl: String

    data class Video(
        val videoId: String,
        val startSeconds: Long? = null,
        val playlistId: String? = null,
        override val rawUrl: String
    ) : YouTubeDeepLink

    data class Shorts(
        val videoId: String,
        override val rawUrl: String
    ) : YouTubeDeepLink

    data class Playlist(
        val playlistId: String,
        override val rawUrl: String
    ) : YouTubeDeepLink

    data class Channel(
        val channelIdOrHandleOrUrl: String,
        override val rawUrl: String
    ) : YouTubeDeepLink

    data class CommunityPost(
        val postId: String,
        val channelUrl: String = "",
        override val rawUrl: String
    ) : YouTubeDeepLink

    data class Music(
        val subPath: String? = null,
        override val rawUrl: String
    ) : YouTubeDeepLink

    data class Charts(
        val chartType: String? = null,
        val countryCode: String? = null,
        override val rawUrl: String
    ) : YouTubeDeepLink

    data class Search(
        val query: String,
        override val rawUrl: String
    ) : YouTubeDeepLink

    data class Unknown(
        override val rawUrl: String
    ) : YouTubeDeepLink
}
