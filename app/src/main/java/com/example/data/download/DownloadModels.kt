package com.example.data.download

import com.example.data.model.AudioStreamOption
import com.example.data.model.VideoStreamOption
import java.util.Locale

enum class DownloadMediaType(val storageValue: String) {
    VIDEO_MP4("VIDEO_MP4"),
    AUDIO_MP3("AUDIO_MP3"),
    THUMBNAIL_JPG("THUMBNAIL_JPG"),
    THUMBNAIL_PNG("THUMBNAIL_PNG");

    companion object {
        fun fromStorage(value: String): DownloadMediaType {
            return entries.firstOrNull { it.storageValue == value } ?: VIDEO_MP4
        }
    }
}

enum class DownloadStatus(val storageValue: String) {
    QUEUED("QUEUED"),
    DOWNLOADING("DOWNLOADING"),
    MUXING("MUXING"),
    PAUSED("PAUSED"),
    COMPLETED("COMPLETED"),
    FAILED("FAILED");

    companion object {
        fun fromStorage(value: String): DownloadStatus {
            return entries.firstOrNull { it.storageValue == value } ?: QUEUED
        }
    }
}

sealed interface DownloadOption {
    val optionId: String
    val mediaType: DownloadMediaType
    val qualityLabel: String
    val sizeBytes: Long
    val sizeFormatted: String
    val isExactSize: Boolean
    val subtitleLabel: String
}

data class DownloadVideoOption(
    override val optionId: String,
    override val qualityLabel: String,
    val tierHeight: Int,
    val width: Int,
    val height: Int,
    val fps: Int,
    val codec: String,
    val mimeType: String,
    val containerLabel: String,
    val videoStream: VideoStreamOption,
    val audioStream: AudioStreamOption?,
    val requiresMuxing: Boolean,
    val isShortVertical: Boolean,
    override val sizeBytes: Long,
    override val isExactSize: Boolean
) : DownloadOption {
    override val mediaType: DownloadMediaType = DownloadMediaType.VIDEO_MP4
    override val sizeFormatted: String = DownloadFormatters.formatFileSizeMb(sizeBytes)
    override val subtitleLabel: String = buildString {
        append(containerLabel)
        if (fps >= 50) append(" • ${fps}fps")
        if (isShortVertical) append(" • 9:16 Şaquli")
    }
}

data class DownloadAudioOption(
    override val optionId: String,
    val bitrateKbps: Int,
    val sourceBitrateKbps: Int,
    val audioStream: AudioStreamOption,
    override val sizeBytes: Long,
    override val isExactSize: Boolean
) : DownloadOption {
    override val mediaType: DownloadMediaType = DownloadMediaType.AUDIO_MP3
    override val qualityLabel: String = "$bitrateKbps Kbps"
    override val sizeFormatted: String = DownloadFormatters.formatFileSizeMb(sizeBytes)
    override val subtitleLabel: String = "MP3 Audio • Mənbə: ${sourceBitrateKbps} Kbps"
}

data class DownloadThumbnailOption(
    override val optionId: String,
    val formatExtension: String, // JPG or PNG
    val imageUrl: String,
    val width: Int,
    val height: Int,
    override val sizeBytes: Long,
    override val isExactSize: Boolean
) : DownloadOption {
    override val mediaType: DownloadMediaType = if (formatExtension.equals("PNG", ignoreCase = true)) {
        DownloadMediaType.THUMBNAIL_PNG
    } else {
        DownloadMediaType.THUMBNAIL_JPG
    }
    override val qualityLabel: String = if (width > 0 && height > 0) {
        "${width}×${height} • $formatExtension"
    } else {
        "Orijinal • $formatExtension"
    }
    override val sizeFormatted: String = DownloadFormatters.formatFileSizeMb(sizeBytes)
    override val subtitleLabel: String = if (formatExtension.equals("PNG", ignoreCase = true)) {
        "İtkisiz yüksək keyfiyyətli PNG"
    } else {
        "Orijinal JPG üz qabığı"
    }
}

data class VideoDownloadAnalysis(
    val videoId: String,
    val title: String,
    val channelName: String,
    val channelUrl: String,
    val channelAvatarUrl: String,
    val durationSeconds: Long,
    val durationText: String,
    val isShort: Boolean,
    val aspectRatio: Float,
    val maxVideoResolutionLabel: String,
    val maxAudioKbps: Int,
    val hasVideoStreams: Boolean,
    val hasAudioStreams: Boolean,
    val thumbnailPreviewUrl: String,
    val videoOptions: List<DownloadVideoOption>,
    val audioOptions: List<DownloadAudioOption>,
    val thumbnailOptions: List<DownloadThumbnailOption>,
    val analyzedAtMs: Long = System.currentTimeMillis()
) {
    val allOptions: List<DownloadOption>
        get() = videoOptions + audioOptions + thumbnailOptions
}

object DownloadFormatters {
    fun formatFileSizeMb(bytes: Long): String {
        if (bytes <= 0L) return "Hesablanır..."
        val mb = bytes.toDouble() / (1024.0 * 1024.0)
        return when {
            mb >= 1024.0 -> String.format(Locale.US, "%.2f GB", mb / 1024.0)
            mb >= 10.0 -> String.format(Locale.US, "%.1f MB", mb)
            else -> String.format(Locale.US, "%.2f MB", mb)
        }
    }

    fun formatSpeed(bytesPerSec: Long): String {
        if (bytesPerSec <= 0L) return ""
        val kbPerSec = bytesPerSec / 1024.0
        return if (kbPerSec >= 1024.0) {
            String.format(Locale.US, "%.1f MB/s", kbPerSec / 1024.0)
        } else {
            String.format(Locale.US, "%.0f KB/s", kbPerSec.coerceAtLeast(1.0))
        }
    }
}
