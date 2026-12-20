package com.example

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.dp
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.exoplayer.ExoPlayer
import com.example.data.api.LiveStreamItem
import com.example.data.api.SoundTrendItem
import com.example.data.api.YoutubeService
import com.example.data.model.VideoItem
import com.example.ui.screens.shorts.CommunityFeed
import com.example.ui.screens.shorts.CommunityFeedUiState
import com.example.ui.screens.shorts.FollowingFeed
import com.example.ui.screens.shorts.FollowingFeedUiState
import com.example.ui.screens.shorts.LiveFeed
import com.example.ui.screens.shorts.LiveFeedUiState
import com.example.ui.screens.shorts.ShortsActionLabelFormatter
import com.example.ui.screens.shorts.ShortsTopTab
import com.example.ui.screens.shorts.ShortsTopTabs
import com.example.ui.screens.shorts.ShortsUiState
import com.example.ui.screens.shorts.SoundTrendsScreen
import com.example.ui.screens.shorts.SoundTrendsUiState
import com.example.ui.theme.YouTubeGoTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class ShortsTabsAndServiceTest {

    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun shortsTopTabs_displaysLiveCommunityFollowingForYouAndSearch() {
        var selected = ShortsTopTab.FOR_YOU
        var liveClicked = false
        var searchClicked = false

        composeRule.setContent {
            YouTubeGoTheme {
                ShortsTopTabs(
                    selectedTab = selected,
                    onSelectTab = { selected = it },
                    onOpenLive = { liveClicked = true },
                    onOpenSearch = { searchClicked = true }
                )
            }
        }

        composeRule.onNodeWithTag("shorts_top_live_button").assertIsDisplayed()
        composeRule.onNodeWithTag("shorts_tab_community").assertIsDisplayed()
        composeRule.onNodeWithTag("shorts_tab_following").assertIsDisplayed()
        composeRule.onNodeWithTag("shorts_tab_for_you").assertIsDisplayed()
        composeRule.onNodeWithTag("shorts_top_search_button").assertIsDisplayed()

        composeRule.onNodeWithText("Trendlər").assertIsDisplayed()
        composeRule.onNodeWithText("İzləyir").assertIsDisplayed()
        composeRule.onNodeWithText("Sizin üçün").assertIsDisplayed()

        composeRule.onNodeWithTag("shorts_tab_following").performClick()
        assertEquals(ShortsTopTab.FOLLOWING, selected)

        composeRule.onNodeWithTag("shorts_top_live_button").performClick()
        assertTrue(liveClicked)

        composeRule.onNodeWithTag("shorts_top_search_button").performClick()
        assertTrue(searchClicked)
    }

    @Test
    fun followingFeed_whenNoSubscriptions_showsEmptyMessageAndExploreButton() {
        val context = RuntimeEnvironment.getApplication()
        val dummyPlayer = ExoPlayer.Builder(context)
            .setAudioAttributes(
                AudioAttributes.Builder()
                    .setContentType(C.AUDIO_CONTENT_TYPE_MOVIE)
                    .setUsage(C.USAGE_MEDIA)
                    .build(),
                false
            )
            .build()
        var exploreClicked = false

        try {
            composeRule.setContent {
                YouTubeGoTheme {
                    FollowingFeed(
                        followingState = FollowingFeedUiState(hasSubscriptions = false),
                        playerState = ShortsUiState(),
                        savedVideoIds = emptySet(),
                        shortsPlayer = dummyPlayer,
                        shouldPlay = false,
                        bottomContentPadding = 24.dp,
                        onExploreForYou = { exploreClicked = true },
                        onRetry = {},
                        onPageSelected = {},
                        onRegisterAdvanceCallback = {},
                        onExplicitStartShort = {},
                        onEnableVisibility = {},
                        onTogglePlayPause = {},
                        onRetryActive = {},
                        onOpenChannel = {},
                        onToggleLike = {},
                        onToggleDislike = {},
                        onOpenComments = {},
                        onOpenPlaylistPicker = {},
                        onShareVideo = {},
                        onOpenDownload = {},
                        onOpenGemini = {}
                    )
                }
            }

            composeRule.onNodeWithText("Hələ heç kimi izləmirsən").assertIsDisplayed()
            composeRule.onNodeWithTag("following_explore_button").assertIsDisplayed()
            composeRule.onNodeWithText("Kəşf et").assertIsDisplayed()

            composeRule.onNodeWithTag("following_explore_button").performClick()
            assertTrue(exploreClicked)
        } finally {
            dummyPlayer.release()
        }
    }

    @Test
    fun communityFeed_showsSoundTrendsEntryButtonAndApiNotice() {
        var trendsOpened = false

        composeRule.setContent {
            YouTubeGoTheme {
                CommunityFeed(
                    state = CommunityFeedUiState(
                        posts = emptyList(),
                        isLoading = false,
                        hasLoadedOnce = true
                    ),
                    bottomContentPadding = 24.dp,
                    onOpenSoundTrends = { trendsOpened = true },
                    onRefresh = {},
                    onLoadMore = {},
                    onPlayVideo = {},
                    onOpenChannel = {},
                    onOpenComments = {},
                    onCloseComments = {}
                )
            }
        }

        composeRule.onNodeWithTag("community_trends_button").assertIsDisplayed()
        composeRule.onNodeWithText("Trendlər").assertIsDisplayed()
        composeRule.onNodeWithTag("community_api_notice").assertIsDisplayed()

        composeRule.onNodeWithTag("community_trends_button").performClick()
        assertTrue(trendsOpened)
    }

    @Test
    fun liveFeed_rendersCanliBadgeChannelTitleAndViewerCount() {
        val sampleLive = LiveStreamItem(
            video = VideoItem(
                id = "live123",
                url = "https://www.youtube.com/watch?v=live123",
                title = "Bakıdan Canlı Yayım",
                channelName = "AzTV Canlı",
                channelUrl = "https://www.youtube.com/channel/UC123",
                channelAvatarUrl = "",
                thumbnailUrl = "https://i.ytimg.com/vi/live123/hqdefault.jpg",
                viewCount = 1540L,
                viewCountText = "1,5K izləyici",
                uploadDateText = "",
                durationSeconds = 0L,
                durationText = "CANLI",
                isLive = true
            ),
            concurrentViewers = 1540L,
            viewerCountText = "1,5K izləyici"
        )
        var playedId: String? = null

        composeRule.setContent {
            YouTubeGoTheme {
                LiveFeed(
                    state = LiveFeedUiState(
                        items = listOf(sampleLive),
                        isLoading = false,
                        hasLoadedOnce = true
                    ),
                    onBack = {},
                    onLoadLive = {},
                    onPlayVideo = { playedId = it.id },
                    onOpenChannel = {}
                )
            }
        }

        composeRule.onNodeWithText("Canlı").assertIsDisplayed()
        composeRule.onNodeWithText("CANLI").assertIsDisplayed()
        composeRule.onNodeWithText("Bakıdan Canlı Yayım").assertIsDisplayed()
        composeRule.onNodeWithTag("live_card_live123").performClick()
        assertEquals("live123", playedId)
    }

    @Test
    fun soundTrendsScreen_displaysSoundArtistCountAndUseSoundButton() {
        val trend = SoundTrendItem(
            id = "snd1",
            rank = 1,
            soundTitle = "Gecələr",
            artistName = "Röya",
            shortsCount = 12_400L,
            shortsCountText = "12,4K Shorts",
            thumbnailUrl = "https://i.ytimg.com/vi/snd1/hqdefault.jpg"
        )
        var selectedTrend: SoundTrendItem? = null

        composeRule.setContent {
            YouTubeGoTheme {
                SoundTrendsScreen(
                    state = SoundTrendsUiState(
                        items = listOf(trend),
                        isLoading = false,
                        hasLoadedOnce = true
                    ),
                    onBack = {},
                    onLoadTrends = {},
                    onSelectSoundForCreation = { selectedTrend = it },
                    onDismissCreationSheet = {},
                    onOpenSampleVideo = { _, _ -> }
                )
            }
        }

        composeRule.onNodeWithText("Shorts").assertIsDisplayed()
        composeRule.onNodeWithText("Gecələr").assertIsDisplayed()
        composeRule.onNodeWithText("Populyar • Röya • 12,4K Shorts").assertIsDisplayed()
        composeRule.onNodeWithTag("sound_trend_header_snd1").performClick()
        assertEquals("snd1", selectedTrend?.id)
    }

    @Test
    fun shortsActionLabelFormatter_followsPoliteAzerbaijaniAndCountRules() {
        assertEquals("Bəyənin", ShortsActionLabelFormatter.likeLabel(likeCount = -1L, isLiked = false))
        assertEquals("Bəyənin", ShortsActionLabelFormatter.likeLabel(likeCount = -1L, isLiked = true))
        assertEquals("1", ShortsActionLabelFormatter.likeLabel(likeCount = 0L, isLiked = true))
        assertEquals("210", ShortsActionLabelFormatter.likeLabel(likeCount = 210L, isLiked = false))
        assertEquals("211", ShortsActionLabelFormatter.likeLabel(likeCount = 210L, isLiked = true))

        assertEquals("Bəyənməyin", ShortsActionLabelFormatter.dislikeLabel(dislikeCount = 0L, isDisliked = false))
        assertEquals("Bəyənməyin", ShortsActionLabelFormatter.dislikeLabel(dislikeCount = -1L, isDisliked = false))
        assertEquals("1", ShortsActionLabelFormatter.dislikeLabel(dislikeCount = 0L, isDisliked = true))
        assertEquals("1", ShortsActionLabelFormatter.dislikeLabel(dislikeCount = 1L, isDisliked = false))
        assertEquals("5", ShortsActionLabelFormatter.dislikeLabel(dislikeCount = 4L, isDisliked = true))

        assertEquals("Şərhlər", ShortsActionLabelFormatter.commentLabel(commentCount = 0L))
        assertEquals("Şərhlər", ShortsActionLabelFormatter.commentLabel(commentCount = -1L))
        assertEquals("9", ShortsActionLabelFormatter.commentLabel(commentCount = 9L))

        assertEquals("Yadda saxlayın", ShortsActionLabelFormatter.saveLabel(saveCount = 0))
        assertEquals("1", ShortsActionLabelFormatter.saveLabel(saveCount = 1))
        assertEquals("12", ShortsActionLabelFormatter.saveLabel(saveCount = 12))

        assertEquals("Paylaşın", ShortsActionLabelFormatter.shareLabel(shareCount = 0L))
        assertEquals("Paylaşın", ShortsActionLabelFormatter.shareLabel(shareCount = 3L))
    }

    @Test
    fun youtubeService_parsesLiveSearchAndBuildsSoundTrends() {
        val liveJson = """
            {
              "nextPageToken": "NEXT1",
              "items": [
                {
                  "id": {"kind": "youtube#video", "videoId": "vidLive1"},
                  "snippet": {
                    "title": "Xəbərlər Canlı",
                    "channelId": "UCabc123",
                    "channelTitle": "Baku TV",
                    "liveBroadcastContent": "live",
                    "thumbnails": {
                      "high": {"url": "https://i.ytimg.com/vi/vidLive1/hqdefault.jpg"}
                    }
                  }
                }
              ]
            }
        """.trimIndent()

        val livePage = YoutubeService.parseLiveSearchResponse(liveJson)
        assertEquals(1, livePage.items.size)
        assertEquals("vidLive1", livePage.items.first().video.id)
        assertTrue(livePage.items.first().video.isLive)

        val musicTrack = VideoItem(
            id = "m1",
            url = "https://www.youtube.com/watch?v=m1",
            title = "Miri Yusif - Ağ Təyyarə (Official Video)",
            channelName = "Miri Yusif",
            channelUrl = "",
            channelAvatarUrl = "",
            thumbnailUrl = "https://i.ytimg.com/vi/m1/hqdefault.jpg",
            viewCount = 500_000L,
            viewCountText = "500K baxış",
            uploadDateText = "",
            durationSeconds = 210L,
            durationText = "3:30"
        )
        val matchingShort = VideoItem(
            id = "sh1",
            url = "https://www.youtube.com/shorts/sh1",
            title = "Ağ Təyyarə rəqs #shorts",
            channelName = "CreatorAZ",
            channelUrl = "",
            channelAvatarUrl = "",
            thumbnailUrl = "https://i.ytimg.com/vi/sh1/hqdefault.jpg",
            viewCount = 120_000L,
            viewCountText = "120K baxış",
            uploadDateText = "",
            durationSeconds = 25L,
            durationText = "0:25",
            isShort = true
        )

        val trends = YoutubeService.buildSoundTrendsList(listOf(musicTrack), listOf(matchingShort))
        assertTrue(trends.isNotEmpty())
        assertEquals("Ağ Təyyarə", trends.first().soundTitle)
        assertEquals("Miri Yusif", trends.first().artistName)
        assertEquals(1, trends.first().sampleShorts.size)
    }
}
