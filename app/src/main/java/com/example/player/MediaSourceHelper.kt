package com.example.player

import android.content.Context
import android.media.MediaCodecList
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.net.Uri
import android.os.Build
import android.util.Log
import androidx.annotation.OptIn
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DataSource
import androidx.media3.datasource.DefaultDataSource
import androidx.media3.datasource.cache.CacheDataSource
import androidx.media3.datasource.okhttp.OkHttpDataSource
import androidx.media3.exoplayer.dash.DashMediaSource
import androidx.media3.exoplayer.hls.HlsMediaSource
import androidx.media3.exoplayer.source.MediaSource
import androidx.media3.exoplayer.source.MergingMediaSource
import androidx.media3.exoplayer.source.ProgressiveMediaSource
import androidx.media3.exoplayer.source.SingleSampleMediaSource
import androidx.media3.extractor.DefaultExtractorsFactory
import com.example.data.extractor.StreamClientHelper
import com.example.data.model.AudioStreamOption
import com.example.data.model.StreamPlaybackData
import com.example.data.model.SubtitleTrackOption
import com.example.data.model.VideoQualityPreference
import com.example.data.model.VideoStreamOption
import okhttp3.OkHttpClient
import java.io.File

data class SelectedQualityResult(
    val mediaSource: MediaSource,
    val activeLabel: String,
    val availableQualities: List<VideoStreamOption>,
    val primaryMediaItem: MediaItem
)

@OptIn(UnstableApi::class)
object MediaSourceHelper {

    private const val TAG = "YouTubeGoMedia"

    private val extractorsFactory: DefaultExtractorsFactory by lazy {
        DefaultExtractorsFactory()
            .setConstantBitrateSeekingEnabled(true)
    }

    fun createDataSourceFactory(
        client: OkHttpClient,
        streamUrl: String = "",
        explicitUa: String = ""
    ): OkHttpDataSource.Factory {
        val ua = StreamClientHelper.userAgentForStreamUrl(streamUrl, explicitUa)
        return OkHttpDataSource.Factory(client)
            .setUserAgent(ua)
    }

    private fun wrapWithCache(
        upstreamFactory: DataSource.Factory,
        context: Context?,
        enableCache: Boolean
    ): DataSource.Factory {
        if (context == null || !enableCache) return upstreamFactory
        val cache = runCatching { MediaCacheProvider.getSimpleCache(context) }.getOrNull()
            ?: return upstreamFactory
        return CacheDataSource.Factory()
            .setCache(cache)
            .setUpstreamDataSourceFactory(upstreamFactory)
            .setFlags(CacheDataSource.FLAG_IGNORE_CACHE_ON_ERROR)
    }

    fun buildMediaMetadata(data: StreamPlaybackData): MediaMetadata {
        val artwork = data.thumbnailUrl
            .takeIf { it.isNotBlank() }
            ?.let {
                val f = File(it)
                if (f.exists()) Uri.fromFile(f) else runCatching { Uri.parse(it) }.getOrNull()
            }

        val title = data.title.ifBlank { "YouTube Go" }
        val artist = data.channelName.ifBlank { "YouTube" }

        return MediaMetadata.Builder()
            .setTitle(title)
            .setArtist(artist)
            .setDisplayTitle(title)
            .setSubtitle(artist)
            .apply {
                if (artwork != null) setArtworkUri(artwork)
            }
            .build()
    }

    fun buildMediaItem(
        streamUri: Uri,
        data: StreamPlaybackData
    ): MediaItem {
        return MediaItem.Builder()
            .setMediaId(data.videoId.ifBlank { streamUri.toString() })
            .setUri(streamUri)
            .setMediaMetadata(buildMediaMetadata(data))
            .build()
    }

    private fun attachAllSubtitles(
        baseSource: MediaSource,
        client: OkHttpClient,
        subtitles: List<SubtitleTrackOption>
    ): MediaSource {
        if (subtitles.isEmpty()) return baseSource
        val sources = mutableListOf<MediaSource>(baseSource)
        for (sub in subtitles) {
            if (sub.url.isBlank()) continue
            val subDs = createDataSourceFactory(client, sub.url, StreamClientHelper.UA_WEB)
            val subConfig = MediaItem.SubtitleConfiguration.Builder(Uri.parse(sub.url))
                .setId(sub.id)
                .setMimeType(sub.mimeType)
                .setLanguage(sub.languageCode)
                .setLabel(sub.displayName)
                .setSelectionFlags(0)
                .build()
            val subSource = SingleSampleMediaSource.Factory(subDs)
                .setTreatLoadErrorsAsEndOfStream(true)
                .createMediaSource(subConfig, C.TIME_UNSET)
            sources.add(subSource)
        }
        return MergingMediaSource(*sources.toTypedArray())
    }

    fun buildMediaSource(
        data: StreamPlaybackData,
        client: OkHttpClient,
        qualityPref: VideoQualityPreference,
        explicitOption: VideoStreamOption? = null,
        context: Context? = null
    ): SelectedQualityResult? {
        // 0. Offline local file playback (works 100% without internet)
        val localPath = data.localFilePath
        if (!localPath.isNullOrBlank() && context != null) {
            val localFile = File(localPath)
            if (localFile.exists() && localFile.length() > 0L) {
                val localUri = Uri.fromFile(localFile)
                val localFactory = DefaultDataSource.Factory(context)
                val mediaItem = buildMediaItem(localUri, data)
                val source = ProgressiveMediaSource.Factory(localFactory, extractorsFactory)
                    .createMediaSource(mediaItem)
                val label = data.muxedStreams.firstOrNull()?.qualityLabel?.ifBlank { "Oflayn" } ?: "Oflayn"
                return SelectedQualityResult(source, label, data.muxedStreams, mediaItem)
            }
        }

        val allOptions = buildUniqueQualityOptions(data)
        val allowDiskCache = context != null && !data.isLive

        // 1. Live stream via HLS
        if (data.isLive && !data.hlsUrl.isNullOrBlank()) {
            val hlsFactory = createDataSourceFactory(client, data.hlsUrl)
            val mediaItem = buildMediaItem(Uri.parse(data.hlsUrl), data)
            val source = HlsMediaSource.Factory(hlsFactory).createMediaSource(mediaItem)
            return SelectedQualityResult(attachAllSubtitles(source, client, data.subtitles), "Canlı", allOptions, mediaItem)
        }

        // 2. Choose target video stream
        val chosenVideo = explicitOption ?: pickPreferredStream(allOptions, qualityPref, context)
        if (chosenVideo != null) {
            val rawVideoDs = createDataSourceFactory(client, chosenVideo.url, chosenVideo.clientUserAgent)
            val videoDs = wrapWithCache(rawVideoDs, context, allowDiskCache)
            val primaryItem = buildMediaItem(Uri.parse(chosenVideo.url), data)
            if (!chosenVideo.isVideoOnly) {
                val source = ProgressiveMediaSource.Factory(videoDs, extractorsFactory)
                    .createMediaSource(primaryItem)
                Log.d(TAG, "Built muxed source ${chosenVideo.qualityLabel} (${chosenVideo.formatName})")
                return SelectedQualityResult(
                    attachAllSubtitles(source, client, data.subtitles),
                    chosenVideo.qualityLabel,
                    allOptions,
                    primaryItem
                )
            } else {
                val matchedAudio = pickCompatibleAudio(chosenVideo, data.audioStreams)
                if (matchedAudio != null) {
                    val rawAudioDs = createDataSourceFactory(client, matchedAudio.url, matchedAudio.clientUserAgent)
                    val audioDs = wrapWithCache(rawAudioDs, context, allowDiskCache)
                    val videoSource = ProgressiveMediaSource.Factory(videoDs, extractorsFactory)
                        .createMediaSource(primaryItem)
                    val audioSource = ProgressiveMediaSource.Factory(audioDs, extractorsFactory)
                        .createMediaSource(MediaItem.fromUri(Uri.parse(matchedAudio.url)))
                    val merged = MergingMediaSource(
                        /* adjustPeriodTimeOffsets = */ true,
                        /* clipDurations = */ true,
                        videoSource,
                        audioSource
                    )
                    Log.d(
                        TAG,
                        "Built merged A/V source ${chosenVideo.qualityLabel} (${chosenVideo.formatName}+${matchedAudio.formatName})"
                    )
                    return SelectedQualityResult(
                        attachAllSubtitles(merged, client, data.subtitles),
                        chosenVideo.qualityLabel,
                        allOptions,
                        primaryItem
                    )
                }
            }
        }

        // 3. Fallback to HLS or DASH manifest
        if (!data.hlsUrl.isNullOrBlank()) {
            val hlsDs = createDataSourceFactory(client, data.hlsUrl)
            val mediaItem = buildMediaItem(Uri.parse(data.hlsUrl), data)
            val source = HlsMediaSource.Factory(hlsDs).createMediaSource(mediaItem)
            return SelectedQualityResult(attachAllSubtitles(source, client, data.subtitles), "Avtomatik (HLS)", allOptions, mediaItem)
        }
        if (!data.dashMpdUrl.isNullOrBlank()) {
            val dashDs = createDataSourceFactory(client, data.dashMpdUrl)
            val mediaItem = buildMediaItem(Uri.parse(data.dashMpdUrl), data)
            val source = DashMediaSource.Factory(dashDs).createMediaSource(mediaItem)
            return SelectedQualityResult(attachAllSubtitles(source, client, data.subtitles), "Avtomatik (DASH)", allOptions, mediaItem)
        }

        // 4. Fallback to any muxed stream
        val fallbackMuxed = data.muxedStreams.firstOrNull()
        if (fallbackMuxed != null) {
            val rawMuxedDs = createDataSourceFactory(client, fallbackMuxed.url, fallbackMuxed.clientUserAgent)
            val muxedDs = wrapWithCache(rawMuxedDs, context, allowDiskCache)
            val mediaItem = buildMediaItem(Uri.parse(fallbackMuxed.url), data)
            val source = ProgressiveMediaSource.Factory(muxedDs, extractorsFactory)
                .createMediaSource(mediaItem)
            return SelectedQualityResult(
                attachAllSubtitles(source, client, data.subtitles),
                fallbackMuxed.qualityLabel,
                allOptions,
                mediaItem
            )
        }

        return null
    }

    fun buildFallbackMediaSource(
        data: StreamPlaybackData,
        client: OkHttpClient,
        context: Context? = null
    ): SelectedQualityResult? {
        val allOptions = buildUniqueQualityOptions(data)
        val allowDiskCache = context != null && !data.isLive
        val muxed = data.muxedStreams.firstOrNull()
        if (muxed != null) {
            val rawDs = createDataSourceFactory(client, muxed.url, muxed.clientUserAgent)
            val ds = wrapWithCache(rawDs, context, allowDiskCache)
            val mediaItem = buildMediaItem(Uri.parse(muxed.url), data)
            val source = ProgressiveMediaSource.Factory(ds, extractorsFactory)
                .createMediaSource(mediaItem)
            return SelectedQualityResult(attachAllSubtitles(source, client, data.subtitles), "${muxed.qualityLabel} (Ehtiyat)", allOptions, mediaItem)
        }
        if (!data.hlsUrl.isNullOrBlank()) {
            val ds = createDataSourceFactory(client, data.hlsUrl)
            val mediaItem = buildMediaItem(Uri.parse(data.hlsUrl), data)
            val source = HlsMediaSource.Factory(ds).createMediaSource(mediaItem)
            return SelectedQualityResult(attachAllSubtitles(source, client, data.subtitles), "HLS (Ehtiyat)", allOptions, mediaItem)
        }
        if (!data.dashMpdUrl.isNullOrBlank()) {
            val ds = createDataSourceFactory(client, data.dashMpdUrl)
            val mediaItem = buildMediaItem(Uri.parse(data.dashMpdUrl), data)
            val source = DashMediaSource.Factory(ds).createMediaSource(mediaItem)
            return SelectedQualityResult(attachAllSubtitles(source, client, data.subtitles), "DASH (Ehtiyat)", allOptions, mediaItem)
        }
        return null
    }

    fun pickCompatibleAudio(
        video: VideoStreamOption,
        audioStreams: List<AudioStreamOption>
    ): AudioStreamOption? {
        if (audioStreams.isEmpty()) return null
        val isWebmVideo = video.formatName.equals("WEBM", ignoreCase = true) ||
            video.codec.contains("vp", ignoreCase = true) ||
            video.codec.contains("av01", ignoreCase = true)

        return if (isWebmVideo) {
            audioStreams.firstOrNull {
                it.formatName.equals("WEBM", ignoreCase = true) ||
                    it.codec.contains("opus", ignoreCase = true)
            } ?: audioStreams.firstOrNull()
        } else {
            audioStreams.firstOrNull {
                it.codec.contains("mp4a", ignoreCase = true) ||
                    it.formatName.equals("M4A", ignoreCase = true)
            } ?: audioStreams.firstOrNull()
        }
    }

    private fun buildUniqueQualityOptions(data: StreamPlaybackData): List<VideoStreamOption> {
        val combined = mutableListOf<VideoStreamOption>()
        val hasAudio = data.audioStreams.isNotEmpty()
        if (hasAudio) {
            combined.addAll(
                data.videoOnlyStreams
                    .filter { it.height in 144..2160 }
                    .map { formatQualityLabel(it) }
            )
        }
        combined.addAll(data.muxedStreams.map { formatQualityLabel(it) })

        return combined
            .sortedWith(
                compareByDescending<VideoStreamOption> { it.height }
                    .thenBy { it.isVideoOnly } // prefer muxed at same resolution for rock-solid A/V sync
                    .thenByDescending { it.fps }
            )
            .distinctBy { it.height }
    }

    private fun formatQualityLabel(option: VideoStreamOption): VideoStreamOption {
        val label = when {
            option.height >= 2160 -> "2160p 4K"
            option.height >= 1440 -> "1440p 2K"
            option.height >= 1080 -> "1080p HD"
            option.height >= 720 -> "720p HD"
            option.height > 0 -> "${option.height}p"
            else -> option.qualityLabel
        }
        return if (option.qualityLabel.isBlank() || !option.qualityLabel.contains("p", ignoreCase = true)) {
            option.copy(qualityLabel = label)
        } else {
            if (option.height >= 2160 && !option.qualityLabel.contains("4K", ignoreCase = true)) {
                option.copy(qualityLabel = "$label")
            } else if (option.height >= 1440 && !option.qualityLabel.contains("2K", ignoreCase = true)) {
                option.copy(qualityLabel = "$label")
            } else option
        }
    }

    fun is4kSupportedOnDevice(): Boolean {
        return runCatching {
            if (Build.VERSION.SDK_INT < Build.VERSION_CODES.LOLLIPOP) return@runCatching false
            val codecList = MediaCodecList(MediaCodecList.REGULAR_CODECS)
            for (info in codecList.codecInfos) {
                if (info.isEncoder) continue
                for (type in info.supportedTypes) {
                    if (type.equals("video/avc", ignoreCase = true) ||
                        type.equals("video/hevc", ignoreCase = true) ||
                        type.equals("video/x-vnd.on2.vp9", ignoreCase = true) ||
                        type.equals("video/av01", ignoreCase = true)
                    ) {
                        val caps = info.getCapabilitiesForType(type)?.videoCapabilities ?: continue
                        if (caps.areSizeAndRateSupported(3840, 2160, 30.0)) {
                            return@runCatching true
                        }
                    }
                }
            }
            false
        }.getOrDefault(true)
    }

    private fun isHighSpeedConnection(context: Context): Boolean {
        return runCatching {
            val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
            val network = cm?.activeNetwork ?: return@runCatching true
            val caps = cm.getNetworkCapabilities(network) ?: return@runCatching true
            caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) ||
                caps.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET) ||
                caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_NOT_METERED)
        }.getOrDefault(true)
    }

    private fun pickPreferredStream(
        options: List<VideoStreamOption>,
        pref: VideoQualityPreference,
        context: Context? = null
    ): VideoStreamOption? {
        if (options.isEmpty()) return null
        val targetMax = when (pref) {
            VideoQualityPreference.AUTO -> {
                val isHighSpeed = context?.let { isHighSpeedConnection(it) } ?: true
                val canDo4K = is4kSupportedOnDevice()
                when {
                    isHighSpeed && canDo4K -> 2160
                    isHighSpeed -> 1080
                    else -> 720
                }
            }
            else -> pref.maxHeight
        }
        return options.firstOrNull { it.height <= targetMax } ?: options.lastOrNull()
    }
}
