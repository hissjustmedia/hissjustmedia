package com.example.data.download

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import com.example.data.extractor.NewPipeRepository
import com.example.data.extractor.StreamClientHelper
import com.example.data.model.AudioStreamOption
import com.example.data.model.AzFormatters
import com.example.data.model.ShortsEligibilityRules
import com.example.data.model.StreamPlaybackData
import com.example.data.model.VideoItem
import com.example.data.model.VideoStreamOption
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.ByteArrayOutputStream
import java.util.concurrent.TimeUnit
import kotlin.math.roundToInt

class DownloadAnalyzer(
    private val newPipeRepository: NewPipeRepository,
    private val httpClient: OkHttpClient
) {
    private val probeClient: OkHttpClient = httpClient.newBuilder()
        .connectTimeout(6, TimeUnit.SECONDS)
        .readTimeout(6, TimeUnit.SECONDS)
        .build()

    suspend fun analyzeVideo(video: VideoItem): Result<VideoDownloadAnalysis> = withContext(Dispatchers.IO) {
        val videoId = AzFormatters.extractVideoId(video.id.ifBlank { video.url })
        if (videoId.isBlank()) {
            return@withContext Result.failure(IllegalArgumentException("Video identifikatoru tapılmadı."))
        }

        // Always bypass cache to analyze this exact video freshly and never leak another video's qualities
        val streamResult = newPipeRepository.extractStream(videoId, bypassCache = true)
        val stream = streamResult.getOrElse { err ->
            return@withContext Result.failure(
                Exception(err.message ?: "Video analiz edilə bilmədi. İnternet bağlantısını yoxlayın.", err)
            )
        }

        if (stream.isLive) {
            return@withContext Result.failure(
                IllegalStateException("Canlı yayımlar oflayn endirmə üçün dəstəklənmir.")
            )
        }

        val hasAnyVideo = stream.muxedStreams.isNotEmpty() || stream.videoOnlyStreams.isNotEmpty()
        val hasAnyAudio = stream.audioStreams.isNotEmpty() || stream.muxedStreams.isNotEmpty()
        if (!hasAnyVideo && !hasAnyAudio) {
            return@withContext Result.failure(
                IllegalStateException("Bu video üçün endirilə bilən axın tapılmadı (DRM və ya məhdudiyyətli ola bilər).")
            )
        }

        // Probe missing Content-Length headers for distinct candidate streams + genuine thumbnail in parallel
        val resolvedStream = enrichStreamByteLengths(stream)
        val thumbOptions = probeThumbnails(videoId, video.thumbnailUrl, resolvedStream.thumbnailUrl)

        val analysis = buildAnalysisFromStreams(
            video = video,
            stream = resolvedStream,
            thumbnailOptions = thumbOptions
        )

        if (analysis.allOptions.isEmpty()) {
            return@withContext Result.failure(
                IllegalStateException("Endirmə üçün uyğun keyfiyyət tapılmadı.")
            )
        }
        Result.success(analysis)
    }

    private suspend fun enrichStreamByteLengths(stream: StreamPlaybackData): StreamPlaybackData = coroutineScope {
        val videoUrlsNeedingProbe = (stream.muxedStreams + stream.videoOnlyStreams)
            .filter { it.contentLengthBytes <= 0L && it.url.isNotBlank() }
            .distinctBy { it.url }
            .take(12)

        val audioUrlsNeedingProbe = stream.audioStreams
            .filter { it.contentLengthBytes <= 0L && it.url.isNotBlank() }
            .distinctBy { it.url }
            .take(4)

        val videoLengthDeferred = videoUrlsNeedingProbe.map { opt ->
            async(Dispatchers.IO) {
                opt.url to probeContentLength(opt.url, opt.clientUserAgent)
            }
        }
        val audioLengthDeferred = audioUrlsNeedingProbe.map { opt ->
            async(Dispatchers.IO) {
                opt.url to probeContentLength(opt.url, opt.clientUserAgent)
            }
        }

        val videoSizeMap = videoLengthDeferred.awaitAll().toMap()
        val audioSizeMap = audioLengthDeferred.awaitAll().toMap()

        stream.copy(
            muxedStreams = stream.muxedStreams.map { opt ->
                val probed = videoSizeMap[opt.url] ?: -1L
                if (opt.contentLengthBytes <= 0L && probed > 0L) opt.copy(contentLengthBytes = probed) else opt
            },
            videoOnlyStreams = stream.videoOnlyStreams.map { opt ->
                val probed = videoSizeMap[opt.url] ?: -1L
                if (opt.contentLengthBytes <= 0L && probed > 0L) opt.copy(contentLengthBytes = probed) else opt
            },
            audioStreams = stream.audioStreams.map { opt ->
                val probed = audioSizeMap[opt.url] ?: -1L
                if (opt.contentLengthBytes <= 0L && probed > 0L) opt.copy(contentLengthBytes = probed) else opt
            }
        )
    }

    private fun probeContentLength(url: String, explicitUa: String): Long {
        return runCatching {
            val ua = StreamClientHelper.userAgentForStreamUrl(url, explicitUa)
            val headReq = Request.Builder()
                .url(url)
                .head()
                .header("User-Agent", ua)
                .build()
            probeClient.newCall(headReq).execute().use { resp ->
                val len = resp.header("Content-Length")?.toLongOrNull() ?: -1L
                if (resp.isSuccessful && len > 0L) return@runCatching len
            }
            // Fallback: 0-0 byte range request returns Content-Range: bytes 0-0/TOTAL
            val rangeReq = Request.Builder()
                .url(url)
                .get()
                .header("User-Agent", ua)
                .header("Range", "bytes=0-0")
                .build()
            probeClient.newCall(rangeReq).execute().use { resp ->
                val contentRange = resp.header("Content-Range").orEmpty()
                val total = contentRange.substringAfter("/", "").trim().toLongOrNull() ?: -1L
                if (total > 0L) return@runCatching total
                val len = resp.header("Content-Length")?.toLongOrNull() ?: -1L
                if (len > 1L) len else -1L
            }
        }.getOrDefault(-1L)
    }

    private fun probeThumbnails(
        videoId: String,
        fallbackVideoThumb: String,
        streamThumb: String
    ): List<DownloadThumbnailOption> {
        val candidates = buildList {
            if (streamThumb.isNotBlank()) add(streamThumb)
            if (fallbackVideoThumb.isNotBlank() && fallbackVideoThumb != streamThumb) add(fallbackVideoThumb)
            add("https://i.ytimg.com/vi/$videoId/maxresdefault.jpg")
            add("https://i.ytimg.com/vi/$videoId/sddefault.jpg")
            add("https://i.ytimg.com/vi/$videoId/hqdefault.jpg")
        }.distinct()

        for (candidateUrl in candidates) {
            val downloaded = runCatching {
                val req = Request.Builder().url(candidateUrl).get().build()
                probeClient.newCall(req).execute().use { resp ->
                    if (!resp.isSuccessful) return@runCatching null
                    val bytes = resp.body?.bytes() ?: return@runCatching null
                    if (bytes.size < 1024) return@runCatching null
                    val opts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                    BitmapFactory.decodeByteArray(bytes, 0, bytes.size, opts)
                    // YouTube placeholder grey 120x90 image for missing maxresdefault
                    if (opts.outWidth <= 120 && opts.outHeight <= 90) return@runCatching null
                    Triple(bytes, opts.outWidth, opts.outHeight)
                }
            }.getOrNull()

            if (downloaded != null) {
                val (rawBytes, width, height) = downloaded
                val decoded = runCatching { BitmapFactory.decodeByteArray(rawBytes, 0, rawBytes.size) }.getOrNull()
                val pngBytesSize = if (decoded != null) {
                    val baos = ByteArrayOutputStream()
                    decoded.compress(Bitmap.CompressFormat.PNG, 100, baos)
                    decoded.recycle()
                    baos.size().toLong()
                } else {
                    (rawBytes.size * 3L)
                }
                val jpgBytesSize = rawBytes.size.toLong()
                return listOf(
                    DownloadThumbnailOption(
                        optionId = "thumb_${videoId}_jpg",
                        formatExtension = "JPG",
                        imageUrl = candidateUrl,
                        width = width,
                        height = height,
                        sizeBytes = jpgBytesSize,
                        isExactSize = true
                    ),
                    DownloadThumbnailOption(
                        optionId = "thumb_${videoId}_png",
                        formatExtension = "PNG",
                        imageUrl = candidateUrl,
                        width = width,
                        height = height,
                        sizeBytes = pngBytesSize,
                        isExactSize = decoded != null
                    )
                )
            }
        }
        return emptyList()
    }

    companion object {
        val STANDARD_VIDEO_TIERS = listOf(2160, 1440, 1080, 720, 480, 360, 240, 144)
        val STANDARD_AUDIO_KBPS = listOf(320, 256, 192, 128, 96, 64)

        /**
         * Pure stream-to-options analysis function.
         * Never guesses or invents qualities above what exists in [stream].
         */
        fun buildAnalysisFromStreams(
            video: VideoItem,
            stream: StreamPlaybackData,
            thumbnailOptions: List<DownloadThumbnailOption> = emptyList()
        ): VideoDownloadAnalysis {
            val videoId = stream.videoId.ifBlank { AzFormatters.extractVideoId(video.id.ifBlank { video.url }) }
            val durationSec = stream.durationSeconds.takeIf { it > 0L } ?: video.durationSeconds.coerceAtLeast(1L)
            val allVideoStreams = stream.muxedStreams + stream.videoOnlyStreams

            // Determine aspect ratio & Shorts classification accurately
            val firstWithDims = allVideoStreams.firstOrNull { it.width > 0 && it.height > 0 }
            val computedAspect = when {
                firstWithDims != null -> firstWithDims.width.toFloat() / firstWithDims.height.toFloat()
                video.aspectRatio != null && video.aspectRatio > 0f -> video.aspectRatio
                stream.isShort || video.isShort -> 9f / 16f
                else -> 16f / 9f
            }
            val isShortVideo = stream.isShort ||
                ShortsEligibilityRules.isShortVideo(video) ||
                computedAspect < 0.92f ||
                (firstWithDims != null && firstWithDims.height > firstWithDims.width)

            // Pick best compatible audio per codec family
            val bestM4aAudio = stream.audioStreams
                .filter { isM4aCompatible(it) }
                .maxByOrNull { effectiveAudioKbps(it, durationSec) }
            val bestWebmAudio = stream.audioStreams
                .filter { !isM4aCompatible(it) }
                .maxByOrNull { effectiveAudioKbps(it, durationSec) }
            val anyBestAudio = stream.audioStreams.maxByOrNull { effectiveAudioKbps(it, durationSec) }

            // Build video options ONLY for standard tiers genuinely present in this video's streams
            val videoOptions = mutableListOf<DownloadVideoOption>()
            val matchedByTier = allVideoStreams
                .mapNotNull { opt ->
                    val tier = resolveStandardTier(opt)
                    if (tier in STANDARD_VIDEO_TIERS) tier to opt else null
                }
                .groupBy({ it.first }, { it.second })

            for (tier in STANDARD_VIDEO_TIERS) {
                val candidates = matchedByTier[tier].orEmpty()
                if (candidates.isEmpty()) continue

                val chosenVideo = pickBestVideoStreamForDownload(
                    candidates = candidates,
                    hasAudioStreams = stream.audioStreams.isNotEmpty()
                ) ?: continue

                val pairedAudio = if (chosenVideo.isVideoOnly) {
                    if (isMp4Video(chosenVideo)) {
                        bestM4aAudio ?: anyBestAudio
                    } else {
                        bestWebmAudio ?: bestM4aAudio ?: anyBestAudio
                    }
                } else null

                // If stream is videoOnly and zero audio streams exist anywhere, skip unless no muxed exists
                val (sizeBytes, isExact) = calculateVideoDownloadSizeBytes(
                    videoOption = chosenVideo,
                    audioOption = pairedAudio,
                    tierHeight = tier,
                    durationSeconds = durationSec
                )

                val container = if (isMp4Video(chosenVideo) && (pairedAudio == null || isM4aCompatible(pairedAudio))) {
                    "MP4"
                } else if (chosenVideo.formatName.equals("WEBM", ignoreCase = true) &&
                    (pairedAudio == null || !isM4aCompatible(pairedAudio))
                ) {
                    "WEBM"
                } else {
                    "MP4"
                }

                val isVertical = (chosenVideo.width in 1 until chosenVideo.height) || isShortVideo
                videoOptions.add(
                    DownloadVideoOption(
                        optionId = "video_${videoId}_${tier}p",
                        qualityLabel = tierDisplayLabel(tier),
                        tierHeight = tier,
                        width = chosenVideo.width,
                        height = chosenVideo.height,
                        fps = chosenVideo.fps,
                        codec = chosenVideo.codec,
                        mimeType = if (container == "WEBM") "video/webm" else "video/mp4",
                        containerLabel = container,
                        videoStream = chosenVideo,
                        audioStream = pairedAudio,
                        requiresMuxing = chosenVideo.isVideoOnly && pairedAudio != null,
                        isShortVertical = isVertical,
                        sizeBytes = sizeBytes,
                        isExactSize = isExact
                    )
                )
            }

            // Build genuine audio (MP3) options bounded strictly by source audio quality
            val audioOptions = mutableListOf<DownloadAudioOption>()
            val rankedAudioStreams = stream.audioStreams
                .filter { it.url.isNotBlank() }
                .sortedByDescending { effectiveAudioKbps(it, durationSec) }
            val topAudio = rankedAudioStreams.firstOrNull()
            val maxAudioKbps = topAudio?.let { effectiveAudioKbps(it, durationSec) } ?: 0

            if (topAudio != null && maxAudioKbps > 0) {
                val allowedTiers = STANDARD_AUDIO_KBPS.filter { tier -> tier <= maxAudioKbps + 4 }
                if (allowedTiers.isNotEmpty()) {
                    for (tierKbps in allowedTiers) {
                        val matchingStream = rankedAudioStreams
                            .filter { effectiveAudioKbps(it, durationSec) >= tierKbps - 4 }
                            .minByOrNull { effectiveAudioKbps(it, durationSec) }
                            ?: topAudio

                        val targetBytes = ((tierKbps.toLong() * 1000L) * durationSec) / 8L
                        audioOptions.add(
                            DownloadAudioOption(
                                optionId = "audio_${videoId}_${tierKbps}kbps",
                                bitrateKbps = tierKbps,
                                sourceBitrateKbps = maxAudioKbps,
                                audioStream = matchingStream,
                                sizeBytes = targetBytes.coerceAtLeast(1024L),
                                isExactSize = false
                            )
                        )
                    }
                } else {
                    // Ultra-low bitrate source (e.g. 48 Kbps) -> reflect real bitrate rather than faking 64+ Kbps
                    val exactSize = topAudio.contentLengthBytes.takeIf { it > 0L }
                        ?: ((maxAudioKbps.toLong() * 1000L * durationSec) / 8L).coerceAtLeast(1024L)
                    audioOptions.add(
                        DownloadAudioOption(
                            optionId = "audio_${videoId}_${maxAudioKbps}kbps",
                            bitrateKbps = maxAudioKbps,
                            sourceBitrateKbps = maxAudioKbps,
                            audioStream = topAudio,
                            sizeBytes = exactSize,
                            isExactSize = topAudio.contentLengthBytes > 0L
                        )
                    )
                }
            }

            val maxResLabel = videoOptions.firstOrNull()?.qualityLabel ?: "Mövcud deyil"
            val previewThumb = thumbnailOptions.firstOrNull()?.imageUrl
                ?: stream.thumbnailUrl.ifBlank { video.thumbnailUrl }

            return VideoDownloadAnalysis(
                videoId = videoId,
                title = stream.title.ifBlank { video.title },
                channelName = stream.channelName.ifBlank { video.channelName },
                channelUrl = stream.channelUrl.ifBlank { video.channelUrl },
                channelAvatarUrl = stream.channelAvatarUrl.ifBlank { video.channelAvatarUrl },
                durationSeconds = durationSec,
                durationText = AzFormatters.formatDuration(durationSec).ifBlank { video.durationText },
                isShort = isShortVideo,
                aspectRatio = computedAspect.coerceIn(0.45f, 2.2f),
                maxVideoResolutionLabel = maxResLabel,
                maxAudioKbps = maxAudioKbps,
                hasVideoStreams = videoOptions.isNotEmpty(),
                hasAudioStreams = audioOptions.isNotEmpty(),
                thumbnailPreviewUrl = previewThumb,
                videoOptions = videoOptions,
                audioOptions = audioOptions,
                thumbnailOptions = thumbnailOptions
            )
        }

        /**
         * Correctly classifies both landscape (1920x1080 -> 1080) and vertical Shorts (1080x1920 -> 1080).
         */
        fun resolveStandardTier(option: VideoStreamOption): Int {
            val labelHeight = Regex("""(\d{3,4})p""", RegexOption.IGNORE_CASE)
                .find(option.qualityLabel)
                ?.groupValues
                ?.getOrNull(1)
                ?.toIntOrNull()

            val shortSide = when {
                option.width > 0 && option.height > 0 -> minOf(option.width, option.height)
                labelHeight != null -> labelHeight
                else -> option.height
            }

            return when {
                shortSide >= 2000 -> 2160
                shortSide >= 1380 -> 1440
                shortSide >= 1000 -> 1080
                shortSide >= 680 -> 720
                shortSide >= 440 -> 480
                shortSide >= 320 -> 360
                shortSide >= 210 -> 240
                shortSide >= 120 -> 144
                else -> -1
            }
        }

        fun tierDisplayLabel(tierHeight: Int): String = when (tierHeight) {
            2160 -> "4K (2160p)"
            1440 -> "2K (1440p)"
            1080 -> "1080p HD"
            720 -> "720p HD"
            else -> "${tierHeight}p"
        }

        private fun isMp4Video(opt: VideoStreamOption): Boolean {
            return opt.formatName.equals("MP4", ignoreCase = true) ||
                opt.mimeType.contains("mp4", ignoreCase = true) ||
                opt.codec.contains("avc", ignoreCase = true)
        }

        private fun isH264Avc(opt: VideoStreamOption): Boolean {
            return opt.codec.contains("avc", ignoreCase = true) ||
                (isMp4Video(opt) && !opt.codec.contains("av01", ignoreCase = true) &&
                    !opt.codec.contains("vp", ignoreCase = true))
        }

        private fun isM4aCompatible(opt: AudioStreamOption): Boolean {
            return opt.formatName.equals("M4A", ignoreCase = true) ||
                opt.mimeType.contains("mp4", ignoreCase = true) ||
                opt.codec.contains("mp4a", ignoreCase = true)
        }

        private fun pickBestVideoStreamForDownload(
            candidates: List<VideoStreamOption>,
            hasAudioStreams: Boolean
        ): VideoStreamOption? {
            if (candidates.isEmpty()) return null
            // Prefer muxed MP4 first (zero muxing), then H.264/avc1 MP4 (universal MediaMuxer compatibility),
            // then other MP4/HEVC, then WEBM/VP9/AV1.
            return candidates
                .filter { !it.isVideoOnly || hasAudioStreams }
                .ifEmpty { candidates }
                .sortedWith(
                    compareByDescending<VideoStreamOption> { !it.isVideoOnly && isMp4Video(it) }
                        .thenByDescending { isH264Avc(it) }
                        .thenByDescending { isMp4Video(it) }
                        .thenByDescending { it.fps }
                        .thenByDescending { it.bitrate }
                )
                .firstOrNull()
        }

        fun effectiveAudioKbps(opt: AudioStreamOption, durationSeconds: Long): Int {
            if (opt.averageBitrate > 0) {
                return (opt.averageBitrate / 1000.0).roundToInt().coerceAtLeast(1)
            }
            if (opt.contentLengthBytes > 0L && durationSeconds > 0L) {
                return (((opt.contentLengthBytes * 8.0) / durationSeconds) / 1000.0).roundToInt().coerceAtLeast(1)
            }
            val parsed = Regex("""(\d{2,3})\s*kbps""", RegexOption.IGNORE_CASE)
                .find(opt.qualityLabel)
                ?.groupValues
                ?.getOrNull(1)
                ?.toIntOrNull()
            return parsed ?: 128
        }

        fun calculateVideoDownloadSizeBytes(
            videoOption: VideoStreamOption,
            audioOption: AudioStreamOption?,
            tierHeight: Int,
            durationSeconds: Long
        ): Pair<Long, Boolean> {
            val vLen = videoOption.contentLengthBytes
            val aLen = audioOption?.contentLengthBytes ?: 0L

            if (!videoOption.isVideoOnly && vLen > 0L) {
                return vLen to true
            }
            if (videoOption.isVideoOnly && vLen > 0L && (audioOption == null || aLen > 0L)) {
                return (vLen + aLen) to true
            }

            val vBitrate = if (videoOption.bitrate > 0) {
                videoOption.bitrate.toLong()
            } else {
                fallbackVideoBitrateBps(tierHeight)
            }
            val aBitrate = if (videoOption.isVideoOnly && audioOption != null) {
                if (audioOption.averageBitrate > 0) audioOption.averageBitrate.toLong() else 128_000L
            } else 0L

            val vBytes = if (vLen > 0L) vLen else (vBitrate * durationSeconds) / 8L
            val aBytes = when {
                !videoOption.isVideoOnly || audioOption == null -> 0L
                aLen > 0L -> aLen
                else -> (aBitrate * durationSeconds) / 8L
            }
            return (vBytes + aBytes).coerceAtLeast(16_384L) to false
        }

        private fun fallbackVideoBitrateBps(tierHeight: Int): Long = when (tierHeight) {
            2160 -> 14_000_000L
            1440 -> 8_000_000L
            1080 -> 4_200_000L
            720 -> 2_200_000L
            480 -> 1_100_000L
            360 -> 650_000L
            240 -> 360_000L
            else -> 180_000L
        }
    }
}
