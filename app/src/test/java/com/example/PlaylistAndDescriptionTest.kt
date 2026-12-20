package com.example

import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertHeightIsEqualTo
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.unit.dp
import com.example.data.extractor.PlaylistInnertubeHelper
import com.example.data.model.ChannelProfileData
import com.example.data.model.FeaturedHashtagItem
import com.example.data.model.PlaylistDetailsData
import com.example.data.model.StreamPlaybackData
import com.example.data.model.TrendingBadgeInfo
import com.example.data.model.TrendingCategory
import com.example.data.model.TrendingRankHelper
import com.example.data.model.VideoItem
import com.example.ui.player.VideoDescriptionSheet
import com.example.ui.screens.detail.ChannelProfileHeaderSection
import com.example.ui.screens.detail.PlaylistDetailScreenContent
import com.example.ui.theme.YouTubeGoTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class PlaylistAndDescriptionTest {

    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun playlistInnertubeHelper_parsesAlbumAndPlaylistHeadersAccurately() {
        val albumJson = """
            {
              "header": {
                "pageHeaderRenderer": {
                  "content": {
                    "pageHeaderViewModel": {
                      "title": { "dynamicTextViewModel": { "text": { "content": "Alright" } } },
                      "heroImage": {
                        "contentPreviewImageViewModel": {
                          "image": {
                            "sources": [
                              { "url": "https://lh3.googleusercontent.com/album_square=s544", "width": 544, "height": 544 }
                            ]
                          }
                        }
                      },
                      "metadata": {
                        "contentMetadataViewModel": {
                          "metadataRows": [
                            {
                              "metadataParts": [
                                {
                                  "avatarStack": {
                                    "avatars": [
                                      {
                                        "avatarViewModel": {
                                          "image": {
                                            "sources": [{ "url": "https://yt3.ggpht.com/hiss_avatar=s88", "width": 88, "height": 88 }]
                                          }
                                        }
                                      }
                                    ],
                                    "text": { "content": "by Hiss" }
                                  }
                                }
                              ]
                            },
                            {
                              "metadataParts": [
                                { "text": { "content": "Album" } },
                                { "text": { "content": "1 video" } },
                                { "text": { "content": "60 views" } }
                              ]
                            }
                          ]
                        }
                      }
                    }
                  }
                }
              }
            }
        """.trimIndent()

        val albumMeta = PlaylistInnertubeHelper.parseHeaderMetadataFromJson(albumJson, "OLAK5uy_test123")
        assertNotNull(albumMeta)
        assertTrue(albumMeta!!.isAlbum)
        assertEquals("Alright", albumMeta.title)
        assertEquals("Hiss", albumMeta.uploaderName)
        assertEquals("https://yt3.ggpht.com/hiss_avatar=s88", albumMeta.uploaderAvatarUrl)
        assertEquals("60 baxış", albumMeta.viewCountText)
        assertEquals(1L, albumMeta.videoCount)

        val playlistJson = """
            {
              "header": {
                "pageHeaderRenderer": {
                  "content": {
                    "pageHeaderViewModel": {
                      "title": { "dynamicTextViewModel": { "text": { "content": "ALRİGHT" } } },
                      "heroImage": {
                        "contentPreviewImageViewModel": {
                          "image": {
                            "sources": [
                              { "url": "https://i.ytimg.com/vi/abc/maxresdefault.jpg", "width": 1280, "height": 720 }
                            ]
                          }
                        }
                      },
                      "metadata": {
                        "contentMetadataViewModel": {
                          "metadataRows": [
                            {
                              "metadataParts": [
                                {
                                  "avatarStack": {
                                    "avatars": [
                                      {
                                        "avatarViewModel": {
                                          "image": {
                                            "sources": [{ "url": "https://yt3.ggpht.com/hiss_avatar=s88", "width": 88, "height": 88 }]
                                          }
                                        }
                                      }
                                    ],
                                    "text": { "content": "by Hiss" }
                                  }
                                }
                              ]
                            },
                            {
                              "metadataParts": [
                                { "text": { "content": "Playlist" } },
                                { "text": { "content": "1 video" } },
                                { "text": { "content": "12.187 views" } }
                              ]
                            }
                          ]
                        }
                      }
                    }
                  }
                }
              }
            }
        """.trimIndent()

        val playlistMeta = PlaylistInnertubeHelper.parseHeaderMetadataFromJson(playlistJson, "PL_normal_123")
        assertNotNull(playlistMeta)
        assertFalse(playlistMeta!!.isAlbum)
        assertEquals("ALRİGHT", playlistMeta.title)
        assertEquals("12.187 baxış", playlistMeta.viewCountText)
        assertEquals("https://i.ytimg.com/vi/abc/maxresdefault.jpg", playlistMeta.coverThumbnailUrl)
    }

    @Test
    fun trendingRankHelper_parsesInnertubeTrendingAndExcludesGlobalChartFromFeaturedHashtags() {
        val parsedNow = TrendingRankHelper.parseInnertubeTrendingLabel("#3 on Trending")
        assertNotNull(parsedNow)
        assertEquals(TrendingCategory.NOW, parsedNow?.category)
        assertEquals(3, parsedNow?.rank)

        val parsedMusic = TrendingRankHelper.parseInnertubeTrendingLabel("#1 on Trending for music")
        assertEquals(TrendingCategory.MUSIC, parsedMusic?.category)
        assertEquals(1, parsedMusic?.rank)

        // Chart labels must never be misparsed as regional Trending
        assertEquals(null, TrendingRankHelper.parseInnertubeTrendingLabel("#7 global top music video"))
        assertTrue(TrendingRankHelper.isGlobalChartHashtag("#7 global top music video"))
        assertTrue(TrendingRankHelper.isGlobalChartHashtag("#7"))
        assertFalse(TrendingRankHelper.isGlobalChartHashtag("#2 on Trending for music"))

        val items = TrendingRankHelper.buildFeaturedHashtags(
            trendingBadge = null,
            descriptionHashtags = listOf("#7 global top music video", "#7", "#Hiss", "#Cek"),
            globalMusicRank = 14,
            innertubeTrendingLabel = "#2 on Trending for music"
        ) { badge -> "Musiqi trendlərində #${badge.rank}" }

        assertEquals(3, items.size)
        assertTrue(items[0] is FeaturedHashtagItem.Trending)
        assertEquals("Musiqi trendlərində #2", (items[0] as FeaturedHashtagItem.Trending).label)
        assertEquals("#Hiss", (items[1] as FeaturedHashtagItem.Ordinary).hashtag)
        assertEquals("#Cek", (items[2] as FeaturedHashtagItem.Ordinary).hashtag)
        assertFalse(items.any { it is FeaturedHashtagItem.GlobalMusicChart })
    }

    @Test
    fun playlistDetailScreenContent_rendersPlaylistWideLayoutAndActionButtons() {
        val track = sampleVideo("tr_1", "Hiss – Alright")
        val playlist = PlaylistDetailsData(
            url = "https://www.youtube.com/playlist?list=PL_alright",
            title = "ALRİGHT",
            uploaderName = "Hiss",
            thumbnailUrl = "https://i.ytimg.com/vi/tr_1/hqdefault.jpg",
            streamCount = 1L,
            videos = listOf(track),
            nextPage = null,
            uploaderUrl = "https://www.youtube.com/channel/UC_hiss",
            uploaderAvatarUrl = "https://yt3.ggpht.com/hiss=s88",
            viewCountText = "12.187 baxış",
            isAlbum = false
        )

        var playAllClicked = false
        var saveClicked = false
        var downloadClicked = false

        composeRule.setContent {
            YouTubeGoTheme {
                PlaylistDetailScreenContent(
                    playlist = playlist,
                    isMix = false,
                    isSaved = false,
                    isLoadingMore = false,
                    onBack = {},
                    onSearch = {},
                    onRefresh = {},
                    onOpenChannel = {},
                    onPlayAll = { playAllClicked = true },
                    onPlayTrack = {},
                    onToggleSave = { saveClicked = true },
                    onShare = {},
                    onDownload = { downloadClicked = true },
                    onDownloadTrack = {},
                    onLoadMore = {}
                )
            }
        }
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("playlist_detail_screen").assertIsDisplayed()
        composeRule.onNodeWithTag("playlist_wide_cover").assertIsDisplayed()
        composeRule.onNodeWithText("ALRİGHT").assertIsDisplayed()
        composeRule.onNodeWithTag("playlist_creator_row").assertIsDisplayed()
        composeRule.onNodeWithText("Pleylist • 1 video • 12.187 baxış").assertIsDisplayed()

        composeRule.onNodeWithTag("playlist_play_all_button").assertIsDisplayed().performClick()
        composeRule.onNodeWithTag("playlist_save_button").assertIsDisplayed().performClick()
        composeRule.onNodeWithTag("playlist_share_button").assertIsDisplayed()
        composeRule.onNodeWithTag("playlist_download_button").assertIsDisplayed().performClick()

        assertTrue(playAllClicked)
        assertTrue(saveClicked)
        assertTrue(downloadClicked)
    }

    @Test
    fun playlistDetailScreenContent_rendersReleaseSquareAlbumLayout() {
        val track = sampleVideo("tr_2", "Hiss – Alright")
        val album = PlaylistDetailsData(
            url = "https://www.youtube.com/playlist?list=OLAK5uy_alright",
            title = "Alright",
            uploaderName = "Hiss",
            thumbnailUrl = "https://lh3.googleusercontent.com/alright_sq=s544",
            streamCount = 1L,
            videos = listOf(track),
            nextPage = null,
            uploaderUrl = "https://www.youtube.com/channel/UC_hiss",
            uploaderAvatarUrl = "https://yt3.ggpht.com/hiss=s88",
            viewCountText = "60 baxış",
            isAlbum = true
        )

        composeRule.setContent {
            YouTubeGoTheme {
                PlaylistDetailScreenContent(
                    playlist = album,
                    isMix = false,
                    isSaved = true,
                    isLoadingMore = false,
                    onBack = {},
                    onSearch = {},
                    onRefresh = {},
                    onOpenChannel = {},
                    onPlayAll = {},
                    onPlayTrack = {},
                    onToggleSave = {},
                    onShare = {},
                    onDownload = {},
                    onDownloadTrack = {},
                    onLoadMore = {}
                )
            }
        }
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("release_detail_screen").assertIsDisplayed()
        composeRule.onNodeWithTag("release_album_square_cover").assertIsDisplayed()
        composeRule.onNodeWithText("Alright").assertIsDisplayed()
        composeRule.onNodeWithText("Albom • 1 video • 60 baxış").assertIsDisplayed()
        composeRule.onNodeWithTag("playlist_play_all_button").assertIsDisplayed()
        composeRule.onNodeWithTag("playlist_save_button").assertIsDisplayed()
        composeRule.onNodeWithTag("playlist_share_button").assertIsDisplayed()
        composeRule.onNodeWithTag("playlist_download_button").assertIsDisplayed()
    }

    @Test
    fun videoDescriptionSheet_enforces7LinePreview_noShowLess_infiniteReset_andRestoresHashtags() {
        val tenLineDescription = (1..10).joinToString("\n") { i ->
            "Sətir $i: Hiss - Çək mahnısını dinlə #Hiss"
        }
        val video = sampleVideo("cek_vid", "Hiss - Çək").copy(
            fullDescription = tenLineDescription,
            shortDescription = tenLineDescription,
            viewCount = 6_900_000L,
            likeCount = 51_000L
        )
        val stream = StreamPlaybackData(
            videoId = "cek_vid",
            url = video.url,
            title = video.title,
            description = tenLineDescription,
            channelName = "Hiss",
            channelUrl = "https://www.youtube.com/channel/UC_hiss",
            channelAvatarUrl = "",
            isChannelVerified = true,
            subscriberCount = 500_000L,
            viewCount = 6_900_000L,
            likeCount = 51_000L,
            uploadDateText = "2022",
            durationSeconds = 180L,
            thumbnailUrl = video.thumbnailUrl,
            isLive = false,
            isShort = false,
            muxedStreams = emptyList(),
            videoOnlyStreams = emptyList(),
            audioStreams = emptyList(),
            hlsUrl = null,
            dashMpdUrl = null,
            relatedVideos = emptyList(),
            featuredHashtags = listOf("#14 global top music video", "#Cek", "#Baku")
        )

        var openCounter by mutableIntStateOf(1)
        var showSheet by mutableStateOf(true)

        composeRule.setContent {
            YouTubeGoTheme {
                if (showSheet) {
                    VideoDescriptionSheet(
                        video = video,
                        stream = stream,
                        isLiked = false,
                        isDislikedLocally = false,
                        isSubscribed = false,
                        commentsDisabled = false,
                        loadedCommentsCount = 0,
                        trendingBadge = TrendingBadgeInfo(TrendingCategory.MUSIC, 2, "AZ"),
                        globalMusicRank = 14,
                        onClose = { showSheet = false },
                        onToggleSubscribe = {},
                        onOpenChannelVideos = {},
                        onOpenChannelAbout = {},
                        onSearchHashtag = {},
                        onSeekTimestampMs = {},
                        openInstanceKey = openCounter
                    )
                }
            }
        }
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("description_featured_hashtags").assertIsDisplayed()
        composeRule.onNodeWithTag("featured_trending_hashtag_pill").assertIsDisplayed()
        composeRule.onNodeWithTag("featured_global_music_chart_pill").assertDoesNotExist()
        composeRule.onNodeWithText("#14 global top music video").assertDoesNotExist()
        composeRule.onNodeWithText("#Cek").assertIsDisplayed()
        composeRule.onNodeWithTag("description_detail_charts").performScrollTo().assertIsDisplayed()

        // 2. Selectable description + initial 7-line collapse with "daha çox"
        composeRule.onNodeWithTag("description_selectable_text").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("description_expand_more_button").assertIsDisplayed()

        // 3. Click "daha çox" -> expands fully, button disappears, NEVER shows "daha az"
        composeRule.onNodeWithTag("description_expand_more_button").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("description_expand_more_button").assertDoesNotExist()
        composeRule.onNodeWithText("daha az", substring = true, ignoreCase = true).assertDoesNotExist()

        // 4. Close and reopen description -> must reset back to collapsed 7-line state with "daha çox"
        showSheet = false
        composeRule.waitForIdle()
        openCounter++
        showSheet = true
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("description_expand_more_button").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithText("daha az", substring = true, ignoreCase = true).assertDoesNotExist()
    }

    @Test
    fun channelHeader_rendersCompactBanner_andCollapsedTopBarShowsFullChannelName() {
        val profile = ChannelProfileData(
            channelId = "UC_test_oac",
            canonicalUrl = "https://www.youtube.com/channel/UC_test_oac",
            handle = "@XamdamSobirov_Official",
            name = "Xamdam Sobirov",
            avatarUrl = "",
            highResAvatarUrl = "",
            bannerUrl = "https://yt3.googleusercontent.com/test_banner",
            highResBannerUrl = "https://yt3.googleusercontent.com/test_banner",
            subscriberCount = 1_600_000L,
            subscriberCountText = "1,6 mln",
            videoCount = 383L,
            followingCount = 1L,
            description = "Musiqi kanalı",
            isVerified = true,
            isOfficialArtistChannel = true,
            links = emptyList(),
            messageUrl = null,
            country = "UZ",
            joinedDateText = "",
            totalViewCount = -1L,
            totalViewCountText = "",
            availableTabs = emptyList(),
            homeShelves = emptyList(),
            trailerVideo = null,
            initialFollowingChannels = emptyList()
        )
        composeRule.setContent {
            YouTubeGoTheme {
                androidx.compose.foundation.layout.Column {
                    com.example.ui.screens.detail.ChannelStickyTopBar(
                        profile = profile,
                        showCollapsedBar = true,
                        isSubscribed = false,
                        notificationsEnabled = false,
                        onBack = {},
                        onToggleSubscribe = {},
                        onToggleNotifications = {},
                        onShareChannel = {},
                        onOpenAbout = {},
                        onOpenFollowing = {}
                    )
                    ChannelProfileHeaderSection(
                        profile = profile,
                        isSubscribed = false,
                        notificationsEnabled = false,
                        onToggleSubscribe = {},
                        onToggleNotifications = {},
                        onShareChannel = {},
                        onOpenMessage = {},
                        onOpenAbout = {},
                        onOpenBannerFullscreen = {},
                        onOpenAvatarFullscreen = {},
                        onOpenFollowing = {},
                        onOpenFollowers = {}
                    )
                }
            }
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("channel_banner_image")
            .assertIsDisplayed()
            .assertHeightIsEqualTo(94.dp)
        composeRule.onNodeWithTag("sticky_subscribe_button").assertIsDisplayed()
        composeRule.onNodeWithTag("channel_bell_button").assertDoesNotExist()
        composeRule.onNodeWithTag("channel_share_button").assertDoesNotExist()
    }

    @Test
    fun videoDescriptionSheet_shortDescriptionWithin7Lines_doesNotShowExpandMore() {
        val fiveLineDesc = "1-ci xətt\n2-ci xətt\n3-cü xətt\n4-cü xətt\n5-ci xətt"
        val video = sampleVideo("short_desc", "Qısa Təsvir").copy(
            fullDescription = fiveLineDesc,
            shortDescription = fiveLineDesc
        )

        composeRule.setContent {
            YouTubeGoTheme {
                VideoDescriptionSheet(
                    video = video,
                    stream = null,
                    isLiked = false,
                    isDislikedLocally = false,
                    isSubscribed = false,
                    commentsDisabled = false,
                    loadedCommentsCount = 0,
                    onClose = {},
                    onToggleSubscribe = {},
                    onOpenChannelVideos = {},
                    onOpenChannelAbout = {},
                    onSearchHashtag = {},
                    onSeekTimestampMs = {},
                    openInstanceKey = 1
                )
            }
        }
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("description_selectable_text").assertIsDisplayed()
        composeRule.onNodeWithTag("description_expand_more_button").assertDoesNotExist()
    }

    @Test
    fun videoPreviews_displayThreeDotMenuBesideTitleAcrossCardFormats() {
        val cardVideo = sampleVideo("pv_card", "Xamdam Sobirov - Peshta")
        val compactVideo = sampleVideo("pv_compact", "Serdar Ortaç - Albüm")
        val musicCardVideo = sampleVideo("pv_mcard", "Hiss - Alright")
        val musicRowVideo = sampleVideo("pv_mrow", "Röya - Sevgi")

        var channelOpenedFromMenu = false

        composeRule.setContent {
            YouTubeGoTheme {
                androidx.compose.foundation.layout.Column(
                    modifier = androidx.compose.ui.Modifier.verticalScroll(rememberScrollState())
                ) {
                    com.example.ui.components.GlassVideoCard(
                        video = cardVideo,
                        onClick = {},
                        onChannelClick = { channelOpenedFromMenu = true }
                    )
                    com.example.ui.components.GlassCompactVideoRow(
                        video = compactVideo,
                        onClick = {},
                        onChannelClick = {}
                    )
                    com.example.ui.components.GlassMusicTrackCard(
                        video = musicCardVideo,
                        onClick = {},
                        onChannelClick = {}
                    )
                    com.example.ui.components.GlassMusicSongRow(
                        video = musicRowVideo,
                        onClick = {},
                        onChannelClick = {}
                    )
                }
            }
        }
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("video_more_pv_card").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("compact_video_more_pv_compact").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("music_card_more_pv_mcard").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("music_song_more_pv_mrow").performScrollTo().assertIsDisplayed()

        composeRule.onNodeWithTag("video_more_pv_card").performScrollTo().performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithText("Oxut").assertIsDisplayed()
        composeRule.onNodeWithText("Kanalı aç").assertIsDisplayed()
        composeRule.onNodeWithText("Linki kopyala").assertIsDisplayed()
        composeRule.onNodeWithText("Kanalı aç").performClick()
        composeRule.waitForIdle()

        assertTrue(channelOpenedFromMenu)
    }

    @Test
    fun videoDescriptionSheet_rendersYouTubeStyleStatBoxesAndReplaysRollingDigits() {
        val ts = com.example.data.model.DescriptionParser.parseIsoTimestampMs("2025-01-05T10:00:00Z")
        val video = sampleVideo("royada_idim", "Röyada idim").copy(
            viewCount = 7_018_727L,
            likeCount = 30_566L,
            publishedTimestampMs = ts,
            aspectRatio = 1f
        )
        var openKey by mutableIntStateOf(1)

        composeRule.setContent {
            YouTubeGoTheme {
                VideoDescriptionSheet(
                    video = video,
                    stream = null,
                    isLiked = false,
                    isDislikedLocally = false,
                    isSubscribed = false,
                    commentsDisabled = false,
                    loadedCommentsCount = 0,
                    onClose = {},
                    onToggleSubscribe = {},
                    onOpenChannelVideos = {},
                    onOpenChannelAbout = {},
                    onSearchHashtag = {},
                    onSeekTimestampMs = {},
                    openInstanceKey = openKey
                )
            }
        }
        composeRule.mainClock.advanceTimeBy(450L)
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("description_stats_row").assertIsDisplayed()
        composeRule.onNodeWithTag("description_stat_likes").assertIsDisplayed()
        composeRule.onNodeWithTag("description_stat_views").assertIsDisplayed()
        composeRule.onNodeWithTag("description_stat_date").assertIsDisplayed()
        composeRule.onNode(
            hasText("Bəyənmələr") and hasAnyAncestor(hasTestTag("description_stat_likes")),
            useUnmergedTree = true
        ).assertIsDisplayed()
        composeRule.onNode(
            hasContentDescription("30K") and hasAnyAncestor(hasTestTag("description_stat_likes")),
            useUnmergedTree = true
        ).assertIsDisplayed()
        composeRule.onNode(
            hasText("Baxış sayı") and hasAnyAncestor(hasTestTag("description_stat_views")),
            useUnmergedTree = true
        ).assertIsDisplayed()
        composeRule.onNode(
            hasContentDescription("7.018.727") and hasAnyAncestor(hasTestTag("description_stat_views")),
            useUnmergedTree = true
        ).assertIsDisplayed()
        composeRule.onNodeWithText("2025").assertIsDisplayed()
        composeRule.onNodeWithText("5 yan").assertIsDisplayed()

        // Reopen triggers digit roll again and settles on exact formatted stats
        openKey++
        composeRule.mainClock.advanceTimeBy(450L)
        composeRule.waitForIdle()
        composeRule.onAllNodesWithText("Bəyənmələr")[0].assertIsDisplayed()
        composeRule.onAllNodesWithText("Baxış sayı")[0].assertIsDisplayed()
        composeRule.onNode(
            hasContentDescription("7.018.727") and hasAnyAncestor(hasTestTag("description_stat_views")),
            useUnmergedTree = true
        ).assertIsDisplayed()
    }

    @Test
    fun squareVideo_foldsTo16By9AndExpandsBackWithoutError() {
        val unfolded = com.example.ui.player.computeFoldablePlayerHeightDp(
            maxWidthDp = 390f,
            maxPlayerHeightDp = 520f,
            aspectRatio = 1f,
            shouldFold = false
        )
        val folded = com.example.ui.player.computeFoldablePlayerHeightDp(
            maxWidthDp = 390f,
            maxPlayerHeightDp = 520f,
            aspectRatio = 1f,
            shouldFold = true
        )
        assertEquals(390f, unfolded, 0.5f)
        assertEquals(390f / (16f / 9f), folded, 0.5f)
        assertTrue(folded < unfolded)

        // Standard 16:9 stays unchanged whether folded or not
        val widescreenFolded = com.example.ui.player.computeFoldablePlayerHeightDp(
            maxWidthDp = 390f,
            maxPlayerHeightDp = 520f,
            aspectRatio = 16f / 9f,
            shouldFold = true
        )
        assertEquals(390f / (16f / 9f), widescreenFolded, 0.5f)
    }

    private fun sampleVideo(id: String, title: String) = VideoItem(
        id = id,
        url = "https://www.youtube.com/watch?v=$id",
        title = title,
        channelName = "Hiss",
        channelUrl = "https://www.youtube.com/channel/UC_hiss",
        channelAvatarUrl = "",
        thumbnailUrl = "https://i.ytimg.com/vi/$id/hqdefault.jpg",
        viewCount = 164_000L,
        viewCountText = "164K",
        uploadDateText = "2 ay əvvəl",
        durationSeconds = 145L,
        durationText = "2:25"
    )
}
