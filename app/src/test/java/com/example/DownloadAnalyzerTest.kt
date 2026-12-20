package com.example

import com.example.data.download.DownloadAnalyzer
import com.example.data.download.DownloadThumbnailOption
import com.example.data.download.OfflineCommentSerializer
import com.example.data.model.AudioStreamOption
import com.example.data.model.CommentModel
import com.example.data.model.StreamPlaybackData
import com.example.data.model.VideoItem
import com.example.data.model.VideoStreamOption
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class DownloadAnalyzerTest {

    private fun baseVideo(
        id: String,
        title: String,
        durationSec: Long = 120L,
        isShort: Boolean = false
    ) = VideoItem(
        id = id,
        url = if (isShort) "https://www.youtube.com/shorts/$id" else "https://www.youtube.com/watch?v=$id",
        title = title,
        channelName = "Test Kanal",
        channelUrl = "https://www.youtube.com/channel/UCtest",
        channelAvatarUrl = "",
        thumbnailUrl = "https://i.ytimg.com/vi/$id/hqdefault.jpg",
        viewCount = 1000L,
        viewCountText = "1K baxış",
        uploadDateText = "1 gün əvvəl",
        durationSeconds = durationSec,
        durationText = "2:00",
        isShort = isShort
    )

    private fun baseStream(
        id: String,
        durationSec: Long = 120L,
        isShort: Boolean = false,
        muxed: List<VideoStreamOption> = emptyList(),
        videoOnly: List<VideoStreamOption> = emptyList(),
        audio: List<AudioStreamOption> = emptyList()
    ) = StreamPlaybackData(
        videoId = id,
        url = "https://www.youtube.com/watch?v=$id",
        title = "Video $id",
        description = "",
        channelName = "Test Kanal",
        channelUrl = "",
        channelAvatarUrl = "",
        isChannelVerified = false,
        subscriberCount = -1L,
        viewCount = 1000L,
        likeCount = 100L,
        uploadDateText = "",
        durationSeconds = durationSec,
        thumbnailUrl = "https://i.ytimg.com/vi/$id/maxresdefault.jpg",
        isLive = false,
        isShort = isShort,
        muxedStreams = muxed,
        videoOnlyStreams = videoOnly,
        audioStreams = audio,
        hlsUrl = null,
        dashMpdUrl = null,
        relatedVideos = emptyList()
    )

    @Test
    fun max1080pVideo_neverShows4kOr2k_while4kVideo_showsAllAvailableTiers() {
        val audio128 = AudioStreamOption(
            url = "https://cdn/audio128",
            qualityLabel = "128 kbps",
            formatName = "M4A",
            codec = "mp4a.40.2",
            averageBitrate = 128_000,
            contentLengthBytes = 1_920_000L
        )
        val hd1080Streams = listOf(
            VideoStreamOption("https://cdn/1080", "1080p", "1080p", 1080, 1920, 30, "MP4", "avc1.640028", 4_000_000, true, contentLengthBytes = 60_000_000L),
            VideoStreamOption("https://cdn/720", "720p", "720p", 720, 1280, 30, "MP4", "avc1.4d401f", 2_000_000, true, contentLengthBytes = 30_000_000L),
            VideoStreamOption("https://cdn/360", "360p", "360p", 360, 640, 30, "MP4", "avc1.42001E", 600_000, false, contentLengthBytes = 10_000_000L)
        )
        val uhd4kStreams = hd1080Streams + listOf(
            VideoStreamOption("https://cdn/2160", "2160p", "2160p", 2160, 3840, 60, "WEBM", "vp9", 15_000_000, true, contentLengthBytes = 225_000_000L),
            VideoStreamOption("https://cdn/1440", "1440p", "1440p", 1440, 2560, 60, "WEBM", "vp9", 8_000_000, true, contentLengthBytes = 120_000_000L)
        )

        val analysis1080 = DownloadAnalyzer.buildAnalysisFromStreams(
            video = baseVideo("vid1080", "Max 1080p"),
            stream = baseStream("vid1080", videoOnly = hd1080Streams.filter { it.isVideoOnly }, muxed = hd1080Streams.filter { !it.isVideoOnly }, audio = listOf(audio128))
        )
        val tiers1080 = analysis1080.videoOptions.map { it.tierHeight }
        assertEquals(listOf(1080, 720, 360), tiers1080)
        assertFalse(tiers1080.contains(2160))
        assertFalse(tiers1080.contains(1440))
        assertEquals("1080p HD", analysis1080.maxVideoResolutionLabel)

        val analysis4k = DownloadAnalyzer.buildAnalysisFromStreams(
            video = baseVideo("vid4k", "4K Video"),
            stream = baseStream("vid4k", videoOnly = uhd4kStreams.filter { it.isVideoOnly }, muxed = uhd4kStreams.filter { !it.isVideoOnly }, audio = listOf(audio128))
        )
        val tiers4k = analysis4k.videoOptions.map { it.tierHeight }
        assertEquals(listOf(2160, 1440, 1080, 720, 360), tiers4k)
        assertEquals("4K (2160p)", analysis4k.maxVideoResolutionLabel)
    }

    @Test
    fun verticalShort1080x1920_isClassifiedAs1080p_andPreserves9by16AspectRatio() {
        val audio = AudioStreamOption("https://cdn/a", "128 kbps", "M4A", "mp4a.40.2", 128_000, contentLengthBytes = 480_000L)
        val short1080 = VideoStreamOption(
            url = "https://cdn/short1080",
            qualityLabel = "1080p",
            resolution = "1080p",
            height = 1920,
            width = 1080,
            fps = 30,
            formatName = "MP4",
            codec = "avc1",
            bitrate = 3_500_000,
            isVideoOnly = true,
            contentLengthBytes = 13_125_000L
        )
        val short720 = VideoStreamOption(
            url = "https://cdn/short720",
            qualityLabel = "720p",
            resolution = "720p",
            height = 1280,
            width = 720,
            fps = 30,
            formatName = "MP4",
            codec = "avc1",
            bitrate = 1_800_000,
            isVideoOnly = true,
            contentLengthBytes = 6_750_000L
        )

        val analysis = DownloadAnalyzer.buildAnalysisFromStreams(
            video = baseVideo("shortXYZ", "Şaquli Short", durationSec = 30L, isShort = true),
            stream = baseStream("shortXYZ", durationSec = 30L, isShort = true, videoOnly = listOf(short1080, short720), audio = listOf(audio))
        )

        assertTrue(analysis.isShort)
        assertEquals(9f / 16f, analysis.aspectRatio, 0.01f)
        // Must classify 1080x1920 strictly as 1080p, never falsely as 2K (1440p) or 4K (2160p)
        assertEquals(listOf(1080, 720), analysis.videoOptions.map { it.tierHeight })
        assertTrue(analysis.videoOptions.all { it.isShortVertical })
    }

    @Test
    fun audioMp3Options_neverExceedRealSourceBitrate() {
        val source128 = AudioStreamOption("https://cdn/a128", "128 kbps", "M4A", "mp4a.40.2", 128_000)
        val analysis128 = DownloadAnalyzer.buildAnalysisFromStreams(
            video = baseVideo("a1", "Audio 128", durationSec = 100L),
            stream = baseStream("a1", durationSec = 100L, audio = listOf(source128))
        )
        assertEquals(listOf(128, 96, 64), analysis128.audioOptions.map { it.bitrateKbps })
        assertFalse(analysis128.audioOptions.any { it.bitrateKbps > 128 })

        val source320 = AudioStreamOption("https://cdn/a320", "320 kbps", "M4A", "mp4a.40.2", 320_000)
        val analysis320 = DownloadAnalyzer.buildAnalysisFromStreams(
            video = baseVideo("a2", "Audio 320", durationSec = 100L),
            stream = baseStream("a2", durationSec = 100L, audio = listOf(source320))
        )
        assertEquals(listOf(320, 256, 192, 128, 96, 64), analysis320.audioOptions.map { it.bitrateKbps })
    }

    @Test
    fun offlineCommentSerializer_roundTripsCommentsWithRepliesAndTimedData() {
        val comments = listOf(
            CommentModel(
                id = "c1",
                authorName = "Elvin",
                authorAvatarUrl = "https://img/a.jpg",
                text = "01:25 Əla hissədir!",
                dateText = "2 gün əvvəl",
                likeCountText = "42",
                replyCount = 1,
                isHearted = true,
                isPinned = true,
                isVerified = false,
                isTimedComment = true,
                timedTimestampSeconds = 85L,
                timedTimestampText = "01:25",
                replies = listOf(
                    CommentModel(
                        id = "r1",
                        authorName = "Aysel",
                        authorAvatarUrl = "",
                        text = "Tamamilə razıyam",
                        dateText = "1 gün əvvəl",
                        likeCountText = "5",
                        replyCount = 0,
                        isHearted = false,
                        isPinned = false,
                        isVerified = true
                    )
                )
            )
        )
        val json = OfflineCommentSerializer.serialize(comments)
        val restored = OfflineCommentSerializer.deserialize(json)
        assertEquals(1, restored.size)
        assertEquals("Elvin", restored[0].authorName)
        assertTrue(restored[0].isTimedComment)
        assertEquals(85L, restored[0].timedTimestampSeconds)
        assertEquals(1, restored[0].replies.size)
        assertEquals("Aysel", restored[0].replies[0].authorName)
    }

    @Test
    fun thumbnailOptions_exposeBothJpgAndPngWithMbFormattedSizes() {
        val thumbs = listOf(
            DownloadThumbnailOption("t_jpg", "JPG", "https://i.ytimg.com/vi/x/maxresdefault.jpg", 1280, 720, 185_000L, true),
            DownloadThumbnailOption("t_png", "PNG", "https://i.ytimg.com/vi/x/maxresdefault.jpg", 1280, 720, 620_000L, true)
        )
        val analysis = DownloadAnalyzer.buildAnalysisFromStreams(
            video = baseVideo("x", "Thumb test"),
            stream = baseStream("x", muxed = listOf(VideoStreamOption("u", "360p", "360p", 360, 640, 30, "MP4", "avc1", 500_000, false))),
            thumbnailOptions = thumbs
        )
        assertEquals(2, analysis.thumbnailOptions.size)
        assertTrue(analysis.thumbnailOptions[0].sizeFormatted.contains("MB"))
        assertTrue(analysis.thumbnailOptions[1].sizeFormatted.contains("MB"))
    }
}
