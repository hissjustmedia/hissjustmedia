package com.example.data.download

import android.content.ContentValues
import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.media.MediaCodec
import android.media.MediaCodecInfo
import android.media.MediaExtractor
import android.media.MediaFormat
import android.media.MediaMuxer
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import android.util.Log
import java.io.File
import java.io.FileOutputStream
import java.nio.ByteBuffer

object MediaMuxingHelper {

    private const val TAG = "YouTubeGoMuxer"

    fun muxVideoAndAudio(
        videoFile: File,
        audioFile: File,
        outputFile: File,
        preferWebm: Boolean
    ): Result<File> {
        val tempOut = File(outputFile.parentFile, "${outputFile.name}.mux.tmp")
        if (tempOut.exists()) tempOut.delete()

        val initialFormat = if (preferWebm) {
            MediaMuxer.OutputFormat.MUXER_OUTPUT_WEBM
        } else {
            MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4
        }

        val firstAttempt = runCatching {
            performMux(videoFile, audioFile, tempOut, initialFormat)
        }
        if (firstAttempt.isSuccess) {
            if (outputFile.exists()) outputFile.delete()
            tempOut.renameTo(outputFile)
            return Result.success(outputFile)
        }

        // Retry with alternate container if codec/container mismatch occurred
        tempOut.delete()
        val fallbackFormat = if (initialFormat == MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4) {
            MediaMuxer.OutputFormat.MUXER_OUTPUT_WEBM
        } else {
            MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4
        }
        val secondAttempt = runCatching {
            performMux(videoFile, audioFile, tempOut, fallbackFormat)
        }
        if (secondAttempt.isSuccess) {
            if (outputFile.exists()) outputFile.delete()
            tempOut.renameTo(outputFile)
            return Result.success(outputFile)
        }

        tempOut.delete()
        return Result.failure(
            firstAttempt.exceptionOrNull()
                ?: secondAttempt.exceptionOrNull()
                ?: IllegalStateException("Video və audio birləşdirilə bilmədi.")
        )
    }

    private fun performMux(
        videoFile: File,
        audioFile: File,
        outputFile: File,
        muxerFormat: Int
    ) {
        val videoExtractor = MediaExtractor()
        val audioExtractor = MediaExtractor()
        var muxer: MediaMuxer? = null

        try {
            videoExtractor.setDataSource(videoFile.absolutePath)
            audioExtractor.setDataSource(audioFile.absolutePath)

            val videoTrackIdx = findTrackIndex(videoExtractor, "video/")
            val audioTrackIdx = findTrackIndex(audioExtractor, "audio/")
            require(videoTrackIdx >= 0) { "Video axını oxunmadı." }

            videoExtractor.selectTrack(videoTrackIdx)
            val videoFormat = videoExtractor.getTrackFormat(videoTrackIdx)

            muxer = MediaMuxer(outputFile.absolutePath, muxerFormat)
            val muxVideoTrack = muxer.addTrack(videoFormat)

            var muxAudioTrack = -1
            if (audioTrackIdx >= 0) {
                audioExtractor.selectTrack(audioTrackIdx)
                val audioFormat = audioExtractor.getTrackFormat(audioTrackIdx)
                muxAudioTrack = muxer.addTrack(audioFormat)
            }

            muxer.start()

            val bufferSize = 1024 * 1024 // 1 MB buffer for up to 4K frames
            val buffer = ByteBuffer.allocate(bufferSize)
            val bufferInfo = MediaCodec.BufferInfo()

            // Copy video samples
            while (true) {
                bufferInfo.offset = 0
                val sampleSize = videoExtractor.readSampleData(buffer, 0)
                if (sampleSize < 0) break
                bufferInfo.size = sampleSize
                bufferInfo.presentationTimeUs = videoExtractor.sampleTime
                bufferInfo.flags = mapSampleFlags(videoExtractor.sampleFlags)
                muxer.writeSampleData(muxVideoTrack, buffer, bufferInfo)
                videoExtractor.advance()
            }

            // Copy audio samples
            if (muxAudioTrack >= 0) {
                while (true) {
                    bufferInfo.offset = 0
                    val sampleSize = audioExtractor.readSampleData(buffer, 0)
                    if (sampleSize < 0) break
                    bufferInfo.size = sampleSize
                    bufferInfo.presentationTimeUs = audioExtractor.sampleTime
                    bufferInfo.flags = mapSampleFlags(audioExtractor.sampleFlags)
                    muxer.writeSampleData(muxAudioTrack, buffer, bufferInfo)
                    audioExtractor.advance()
                }
            }
        } finally {
            runCatching { muxer?.stop() }
            runCatching { muxer?.release() }
            runCatching { videoExtractor.release() }
            runCatching { audioExtractor.release() }
        }
    }

    @Suppress("DEPRECATION")
    private fun mapSampleFlags(extractorFlags: Int): Int {
        var flags = 0
        if ((extractorFlags and MediaExtractor.SAMPLE_FLAG_SYNC) != 0) {
            flags = flags or MediaCodec.BUFFER_FLAG_KEY_FRAME
        }
        return flags
    }

    /**
     * Transcodes source audio stream into AAC/M4A at [targetBitrateKbps].
     * Falls back cleanly to copying source audio if hardware/software codec is unavailable.
     */
    fun transcodeAudioToBitrate(
        sourceFile: File,
        outputFile: File,
        targetBitrateKbps: Int
    ): File {
        val tempOut = File(outputFile.parentFile, "${outputFile.name}.enc.tmp")
        if (tempOut.exists()) tempOut.delete()

        val encoded = runCatching {
            encodeAudioToAacM4a(sourceFile, tempOut, targetBitrateKbps.coerceIn(48, 320) * 1000)
        }
        if (encoded.isSuccess && tempOut.exists() && tempOut.length() > 1024L) {
            if (outputFile.exists()) outputFile.delete()
            tempOut.renameTo(outputFile)
            return outputFile
        }

        Log.w(TAG, "Audio transcode fallback to direct container copy: ${encoded.exceptionOrNull()?.message}")
        tempOut.delete()
        sourceFile.copyTo(outputFile, overwrite = true)
        return outputFile
    }

    private fun encodeAudioToAacM4a(sourceFile: File, outputFile: File, targetBitrateBps: Int) {
        val extractor = MediaExtractor()
        var decoder: MediaCodec? = null
        var encoder: MediaCodec? = null
        var muxer: MediaMuxer? = null

        try {
            extractor.setDataSource(sourceFile.absolutePath)
            val audioIdx = findTrackIndex(extractor, "audio/")
            require(audioIdx >= 0) { "Audio axını tapılmadı." }
            extractor.selectTrack(audioIdx)
            val inputFormat = extractor.getTrackFormat(audioIdx)
            val inputMime = inputFormat.getString(MediaFormat.KEY_MIME)
                ?: throw IllegalStateException("Audio MIME növü yoxdur.")

            val sampleRate = if (inputFormat.containsKey(MediaFormat.KEY_SAMPLE_RATE)) {
                inputFormat.getInteger(MediaFormat.KEY_SAMPLE_RATE)
            } else 44100
            val channelCount = if (inputFormat.containsKey(MediaFormat.KEY_CHANNEL_COUNT)) {
                inputFormat.getInteger(MediaFormat.KEY_CHANNEL_COUNT).coerceIn(1, 2)
            } else 2

            decoder = MediaCodec.createDecoderByType(inputMime)
            decoder.configure(inputFormat, null, null, 0)
            decoder.start()

            val outFormat = MediaFormat.createAudioFormat(
                MediaFormat.MIMETYPE_AUDIO_AAC,
                sampleRate,
                channelCount
            ).apply {
                setInteger(MediaFormat.KEY_AAC_PROFILE, MediaCodecInfo.CodecProfileLevel.AACObjectLC)
                setInteger(MediaFormat.KEY_BIT_RATE, targetBitrateBps)
                setInteger(MediaFormat.KEY_MAX_INPUT_SIZE, 64 * 1024)
            }
            encoder = MediaCodec.createEncoderByType(MediaFormat.MIMETYPE_AUDIO_AAC)
            encoder.configure(outFormat, null, null, MediaCodec.CONFIGURE_FLAG_ENCODE)
            encoder.start()

            muxer = MediaMuxer(outputFile.absolutePath, MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4)

            val decInfo = MediaCodec.BufferInfo()
            val encInfo = MediaCodec.BufferInfo()
            var extractorDone = false
            var decoderDone = false
            var encoderDone = false
            var muxerStarted = false
            var muxTrackIdx = -1

            while (!encoderDone) {
                // Feed extractor -> decoder
                if (!extractorDone) {
                    val inIdx = decoder.dequeueInputBuffer(5_000)
                    if (inIdx >= 0) {
                        val inBuf = decoder.getInputBuffer(inIdx)!!
                        val sampleSize = extractor.readSampleData(inBuf, 0)
                        if (sampleSize < 0) {
                            decoder.queueInputBuffer(
                                inIdx,
                                0,
                                0,
                                0L,
                                MediaCodec.BUFFER_FLAG_END_OF_STREAM
                            )
                            extractorDone = true
                        } else {
                            decoder.queueInputBuffer(inIdx, 0, sampleSize, extractor.sampleTime, 0)
                            extractor.advance()
                        }
                    }
                }

                // Drain decoder PCM -> feed encoder
                if (!decoderDone) {
                    val decOutIdx = decoder.dequeueOutputBuffer(decInfo, 5_000)
                    if (decOutIdx >= 0) {
                        val decOutBuf = decoder.getOutputBuffer(decOutIdx)
                        val isEos = (decInfo.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM) != 0
                        if (decOutBuf != null && decInfo.size > 0) {
                            decOutBuf.position(decInfo.offset)
                            decOutBuf.limit(decInfo.offset + decInfo.size)
                            val encInIdx = encoder.dequeueInputBuffer(10_000)
                            if (encInIdx >= 0) {
                                val encInBuf = encoder.getInputBuffer(encInIdx)!!
                                encInBuf.clear()
                                val toCopy = minOf(decOutBuf.remaining(), encInBuf.remaining())
                                val slice = decOutBuf.slice().apply { limit(toCopy) }
                                encInBuf.put(slice)
                                encoder.queueInputBuffer(
                                    encInIdx,
                                    0,
                                    toCopy,
                                    decInfo.presentationTimeUs,
                                    if (isEos) MediaCodec.BUFFER_FLAG_END_OF_STREAM else 0
                                )
                            }
                        } else if (isEos) {
                            val encInIdx = encoder.dequeueInputBuffer(10_000)
                            if (encInIdx >= 0) {
                                encoder.queueInputBuffer(
                                    encInIdx,
                                    0,
                                    0,
                                    decInfo.presentationTimeUs,
                                    MediaCodec.BUFFER_FLAG_END_OF_STREAM
                                )
                            }
                        }
                        decoder.releaseOutputBuffer(decOutIdx, false)
                        if (isEos) decoderDone = true
                    }
                }

                // Drain encoder -> write to muxer
                var drainingEncoder = true
                while (drainingEncoder) {
                    val encOutIdx = encoder.dequeueOutputBuffer(encInfo, 5_000)
                    when {
                        encOutIdx == MediaCodec.INFO_TRY_AGAIN_LATER -> drainingEncoder = false
                        encOutIdx == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED -> {
                            if (!muxerStarted) {
                                muxTrackIdx = muxer.addTrack(encoder.outputFormat)
                                muxer.start()
                                muxerStarted = true
                            }
                        }
                        encOutIdx >= 0 -> {
                            val encBuf = encoder.getOutputBuffer(encOutIdx)
                            val isConfig = (encInfo.flags and MediaCodec.BUFFER_FLAG_CODEC_CONFIG) != 0
                            if (!isConfig && encInfo.size > 0 && muxerStarted && encBuf != null) {
                                encBuf.position(encInfo.offset)
                                encBuf.limit(encInfo.offset + encInfo.size)
                                muxer.writeSampleData(muxTrackIdx, encBuf, encInfo)
                            }
                            encoder.releaseOutputBuffer(encOutIdx, false)
                            if ((encInfo.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM) != 0) {
                                encoderDone = true
                                drainingEncoder = false
                            }
                        }
                    }
                }
            }
        } finally {
            runCatching { muxer?.stop() }
            runCatching { muxer?.release() }
            runCatching { decoder?.stop() }
            runCatching { decoder?.release() }
            runCatching { encoder?.stop() }
            runCatching { encoder?.release() }
            runCatching { extractor.release() }
        }
    }

    fun convertThumbnailImage(sourceBytes: ByteArray, outputFile: File, formatExtension: String): File {
        val bitmap = BitmapFactory.decodeByteArray(sourceBytes, 0, sourceBytes.size)
        if (bitmap == null) {
            FileOutputStream(outputFile).use { it.write(sourceBytes) }
            return outputFile
        }
        try {
            val compressFormat = if (formatExtension.equals("PNG", ignoreCase = true)) {
                Bitmap.CompressFormat.PNG
            } else {
                Bitmap.CompressFormat.JPEG
            }
            val quality = if (compressFormat == Bitmap.CompressFormat.PNG) 100 else 95
            FileOutputStream(outputFile).use { out ->
                bitmap.compress(compressFormat, quality, out)
            }
        } finally {
            bitmap.recycle()
        }
        return outputFile
    }

    /**
     * Optionally exports completed file to Android MediaStore (Android 10+ zero-permission scoped storage)
     * so users can also find downloaded videos, audio, and thumbnails in Gallery/Music/Files.
     */
    fun exportToMediaStoreIfSupported(
        context: Context,
        localFile: File,
        displayName: String,
        mimeType: String,
        mediaType: DownloadMediaType
    ): Uri? {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) return null
        if (!localFile.exists() || localFile.length() == 0L) return null
        return runCatching {
            val resolver = context.contentResolver
            val (collection, relativePath) = when (mediaType) {
                DownloadMediaType.VIDEO_MP4 ->
                    MediaStore.Video.Media.EXTERNAL_CONTENT_URI to "${Environment.DIRECTORY_MOVIES}/YouTube Go"
                DownloadMediaType.AUDIO_MP3 ->
                    MediaStore.Audio.Media.EXTERNAL_CONTENT_URI to "${Environment.DIRECTORY_MUSIC}/YouTube Go"
                DownloadMediaType.THUMBNAIL_JPG, DownloadMediaType.THUMBNAIL_PNG ->
                    MediaStore.Images.Media.EXTERNAL_CONTENT_URI to "${Environment.DIRECTORY_PICTURES}/YouTube Go"
            }
            val values = ContentValues().apply {
                put(MediaStore.MediaColumns.DISPLAY_NAME, displayName)
                put(MediaStore.MediaColumns.MIME_TYPE, mimeType)
                put(MediaStore.MediaColumns.RELATIVE_PATH, relativePath)
                put(MediaStore.MediaColumns.IS_PENDING, 1)
            }
            val uri = resolver.insert(collection, values) ?: return@runCatching null
            resolver.openOutputStream(uri)?.use { out ->
                localFile.inputStream().use { input -> input.copyTo(out) }
            } ?: return@runCatching null
            values.clear()
            values.put(MediaStore.MediaColumns.IS_PENDING, 0)
            resolver.update(uri, values, null, null)
            uri
        }.getOrNull()
    }

    private fun findTrackIndex(extractor: MediaExtractor, mimePrefix: String): Int {
        for (i in 0 until extractor.trackCount) {
            val format = extractor.getTrackFormat(i)
            val mime = format.getString(MediaFormat.KEY_MIME).orEmpty()
            if (mime.startsWith(mimePrefix, ignoreCase = true)) return i
        }
        return -1
    }
}
