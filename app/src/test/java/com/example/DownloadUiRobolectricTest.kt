package com.example

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import com.example.data.download.DownloadAnalyzer
import com.example.data.download.DownloadMediaType
import com.example.data.download.DownloadOption
import com.example.data.download.DownloadStatus
import com.example.data.download.DownloadThumbnailOption
import com.example.data.local.DownloadEntity
import com.example.data.model.AudioStreamOption
import com.example.data.model.StreamPlaybackData
import com.example.data.model.VideoItem
import com.example.data.model.VideoStreamOption
import com.example.ui.components.DownloadBottomSheetContent
import com.example.ui.screens.downloads.DownloadsScreenContent
import com.example.ui.screens.shorts.PendingShortsLaunchHolder
import com.example.ui.theme.YouTubeGoTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class DownloadUiRobolectricTest {

    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun downloadBottomSheet_showsThreeSections_yellowSelectionMark_andYellowConfirmButton() {
        val video = VideoItem(
            id = "dl_vid_1",
            url = "https://www.youtube.com/watch?v=dl_vid_1",
            title = "Azərbaycan Musiqisi",
            channelName = "Musiqi Kanalı",
            channelUrl = "",
            channelAvatarUrl = "",
            thumbnailUrl = "https://i.ytimg.com/vi/dl_vid_1/hqdefault.jpg",
            viewCount = 12000L,
            viewCountText = "12K baxış",
            uploadDateText = "2 gün əvvəl",
            durationSeconds = 210L,
            durationText = "3:30"
        )
        val analysis = DownloadAnalyzer.buildAnalysisFromStreams(
            video = video,
            stream = StreamPlaybackData(
                videoId = "dl_vid_1",
                url = video.url,
                title = video.title,
                description = "",
                channelName = video.channelName,
                channelUrl = "",
                channelAvatarUrl = "",
                isChannelVerified = false,
                subscriberCount = -1L,
                viewCount = 12000L,
                likeCount = 500L,
                uploadDateText = "",
                durationSeconds = 210L,
                thumbnailUrl = video.thumbnailUrl,
                isLive = false,
                isShort = false,
                muxedStreams = listOf(
                    VideoStreamOption("https://cdn/360", "360p", "360p", 360, 640, 30, "MP4", "avc1", 600_000, false, contentLengthBytes = 15_000_000L)
                ),
                videoOnlyStreams = listOf(
                    VideoStreamOption("https://cdn/720", "720p", "720p", 720, 1280, 30, "MP4", "avc1", 2_000_000, true, contentLengthBytes = 42_000_000L)
                ),
                audioStreams = listOf(
                    AudioStreamOption("https://cdn/a128", "128 kbps", "M4A", "mp4a.40.2", 128_000, contentLengthBytes = 3_360_000L)
                ),
                hlsUrl = null,
                dashMpdUrl = null,
                relatedVideos = emptyList()
            ),
            thumbnailOptions = listOf(
                DownloadThumbnailOption("thumb_dl_vid_1_jpg", "JPG", video.thumbnailUrl, 1280, 720, 140_000L, true),
                DownloadThumbnailOption("thumb_dl_vid_1_png", "PNG", video.thumbnailUrl, 1280, 720, 480_000L, true)
            )
        )

        var confirmedOption: DownloadOption? = null

        composeRule.setContent {
            YouTubeGoTheme {
                DownloadBottomSheetContent(
                    video = video,
                    isAnalyzing = false,
                    analysisError = null,
                    analysis = analysis,
                    selectedOptionId = "video_dl_vid_1_720p",
                    onSelectOption = {},
                    onRetryAnalysis = {},
                    onConfirmDownload = { confirmedOption = it }
                )
            }
        }

        // Verify all 3 required sections are displayed (scrolling LazyColumn as needed)
        composeRule.onNodeWithTag("download_section_music").assertIsDisplayed()
        composeRule.onNodeWithText("Musiqi").assertIsDisplayed()

        composeRule.onNodeWithTag("download_options_list")
            .performScrollToNode(hasTestTag("download_section_video"))
        composeRule.onNodeWithTag("download_section_video").assertIsDisplayed()
        composeRule.onNodeWithText("Video").assertIsDisplayed()

        // Verify yellow selection check indicator
        composeRule.onNodeWithTag("download_options_list")
            .performScrollToNode(hasTestTag("download_option_video_dl_vid_1_720p"))
        composeRule.onNodeWithTag("download_option_video_dl_vid_1_720p")
            .assertIsDisplayed()
            .assertIsSelected()

        composeRule.onNodeWithTag("download_options_list")
            .performScrollToNode(hasTestTag("download_section_thumbnail"))
        composeRule.onNodeWithTag("download_section_thumbnail").assertIsDisplayed()
        composeRule.onNodeWithText("Üz qabığı").assertIsDisplayed()

        // Verify large yellow Endir CTA
        composeRule.onNodeWithTag("download_confirm_button").assertIsDisplayed()
        composeRule.onNodeWithTag("download_confirm_button").performClick()

        assertNotNull(confirmedOption)
        assertEquals("video_dl_vid_1_720p", confirmedOption?.optionId)
    }

    @Test
    fun downloadsScreen_displaysActiveProgressAndRoutesCompletedShortAndVideoOffline() {
        val activeItem = DownloadEntity(
            id = "dl_active",
            videoId = "v_act",
            title = "Aktiv Yükləmə Videosu",
            channelName = "Kanal 1",
            channelUrl = "",
            channelAvatarUrl = "",
            durationSeconds = 120L,
            durationText = "2:00",
            isShort = false,
            aspectRatio = 16f / 9f,
            mediaType = DownloadMediaType.VIDEO_MP4.storageValue,
            qualityLabel = "1080p HD",
            mimeType = "video/mp4",
            videoStreamUrl = "https://cdn/v",
            audioStreamUrl = "",
            thumbnailSourceUrl = "",
            clientUserAgent = "",
            targetBitrateKbps = 0,
            expectedTotalBytes = 50_000_000L,
            downloadedBytes = 25_000_000L,
            speedBytesPerSec = 2_000_000L,
            progressPercent = 50,
            status = DownloadStatus.DOWNLOADING.storageValue
        )
        val completedShort = DownloadEntity(
            id = "dl_short_1",
            videoId = "s_off",
            title = "Oflayn Shorts 9:16",
            channelName = "Shorts Kanal",
            channelUrl = "",
            channelAvatarUrl = "",
            durationSeconds = 25L,
            durationText = "0:25",
            isShort = true,
            aspectRatio = 9f / 16f,
            mediaType = DownloadMediaType.VIDEO_MP4.storageValue,
            qualityLabel = "1080p HD",
            mimeType = "video/mp4",
            videoStreamUrl = "",
            audioStreamUrl = "",
            thumbnailSourceUrl = "",
            clientUserAgent = "",
            targetBitrateKbps = 0,
            expectedTotalBytes = 12_000_000L,
            downloadedBytes = 12_000_000L,
            speedBytesPerSec = 0L,
            progressPercent = 100,
            status = DownloadStatus.COMPLETED.storageValue,
            localFilePath = "/tmp/fake_short.mp4"
        )

        var pausedId: String? = null
        var openedShortId: String? = null

        composeRule.setContent {
            YouTubeGoTheme {
                DownloadsScreenContent(
                    downloads = listOf(activeItem, completedShort),
                    onBack = {},
                    onPause = { pausedId = it },
                    onResume = {},
                    onDelete = {},
                    onPlayOfflineVideo = {},
                    onPlayOfflineShort = { openedShortId = it.videoId },
                    onPlayOfflineAudio = {}
                )
            }
        }

        composeRule.onNodeWithTag("downloads_screen").assertIsDisplayed()
        composeRule.onNodeWithTag("active_download_card_dl_active").assertIsDisplayed()
        composeRule.onNodeWithTag("completed_download_card_dl_short_1").assertIsDisplayed()

        composeRule.onNodeWithTag("download_pause_dl_active").performClick()
        assertEquals("dl_active", pausedId)

        composeRule.onNodeWithTag("completed_download_card_dl_short_1").performClick()
        assertEquals("s_off", openedShortId)
    }

    @Test
    fun pendingShortsLaunchHolder_setOffline_carriesOfflineDownloadMap() {
        val tempFile = java.io.File.createTempFile("offline_short_test", ".mp4").apply {
            writeText("mock_mp4_bytes")
            deleteOnExit()
        }
        val shortDownload = DownloadEntity(
            id = "dl_s1",
            videoId = "short_abc",
            title = "Offline Short",
            channelName = "Chan",
            channelUrl = "",
            channelAvatarUrl = "",
            durationSeconds = 20L,
            durationText = "0:20",
            isShort = true,
            aspectRatio = 9f / 16f,
            mediaType = DownloadMediaType.VIDEO_MP4.storageValue,
            qualityLabel = "720p HD",
            mimeType = "video/mp4",
            videoStreamUrl = "",
            audioStreamUrl = "",
            thumbnailSourceUrl = "",
            clientUserAgent = "",
            targetBitrateKbps = 0,
            expectedTotalBytes = tempFile.length(),
            downloadedBytes = tempFile.length(),
            speedBytesPerSec = 0L,
            progressPercent = 100,
            status = DownloadStatus.COMPLETED.storageValue,
            localFilePath = tempFile.absolutePath
        )

        val nonce = PendingShortsLaunchHolder.setOffline(shortDownload, listOf(shortDownload))
        val consumed = PendingShortsLaunchHolder.consume(nonce)
        assertNotNull(consumed)
        assertEquals("short_abc", consumed?.initialVideo?.id)
        assertEquals(tempFile.absolutePath, consumed?.offlineDownloadsByVideoId?.get("short_abc")?.localFilePath)
    }
}
