package com.example.data.download

import android.content.Context
import android.util.Log
import com.example.data.extractor.CommentsInnertubeHelper
import com.example.data.extractor.StreamClientHelper
import com.example.data.local.DownloadDao
import com.example.data.local.DownloadEntity
import com.example.data.model.CommentModel
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.io.FileOutputStream
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit

class DownloadManager(
    private val context: Context,
    private val downloadDao: DownloadDao,
    httpClient: OkHttpClient
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val activeJobs = ConcurrentHashMap<String, Job>()
    private val pausedIds = ConcurrentHashMap.newKeySet<String>()

    private val downloadHttpClient: OkHttpClient = httpClient.newBuilder()
        .connectTimeout(25, TimeUnit.SECONDS)
        .readTimeout(45, TimeUnit.SECONDS)
        .writeTimeout(30, TimeUnit.SECONDS)
        .build()

    private val downloadsDir: File by lazy {
        File(context.filesDir, "offline_downloads").apply {
            if (!exists()) mkdirs()
        }
    }

    val downloadsFlow: Flow<List<DownloadEntity>> = downloadDao.observeAll()

    fun observeForVideo(videoId: String): Flow<List<DownloadEntity>> = downloadDao.observeByVideoId(videoId)

    init {
        // Recover cleanly from process restarts: any previously interrupted active downloads move to PAUSED
        scope.launch {
            runCatching {
                val stale = downloadDao.getInProgressSync()
                stale.forEach { entity ->
                    downloadDao.updateStatus(entity.id, DownloadStatus.PAUSED.storageValue, null)
                }
            }
        }
    }

    fun enqueueDownload(
        analysis: VideoDownloadAnalysis,
        option: DownloadOption,
        preloadedComments: List<CommentModel> = emptyList()
    ): String {
        val safeQuality = option.qualityLabel
            .replace(Regex("""[^a-zA-Z0-9_-]"""), "_")
            .take(24)
        val downloadId = "${analysis.videoId}_${option.mediaType.storageValue}_$safeQuality"

        val (videoUrl, audioUrl, ua, targetBitrate, mime) = when (option) {
            is DownloadVideoOption -> DownloadParams(
                videoUrl = option.videoStream.url,
                audioUrl = option.audioStream?.url.orEmpty(),
                ua = option.videoStream.clientUserAgent,
                targetBitrateKbps = 0,
                mimeType = option.mimeType
            )
            is DownloadAudioOption -> DownloadParams(
                videoUrl = "",
                audioUrl = option.audioStream.url,
                ua = option.audioStream.clientUserAgent,
                targetBitrateKbps = option.bitrateKbps,
                mimeType = "audio/mp4"
            )
            is DownloadThumbnailOption -> DownloadParams(
                videoUrl = "",
                audioUrl = "",
                ua = "",
                targetBitrateKbps = 0,
                mimeType = if (option.mediaType == DownloadMediaType.THUMBNAIL_PNG) "image/png" else "image/jpeg"
            )
        }

        val initialCommentsJson = OfflineCommentSerializer.serialize(preloadedComments)

        val entity = DownloadEntity(
            id = downloadId,
            videoId = analysis.videoId,
            title = analysis.title,
            channelName = analysis.channelName,
            channelUrl = analysis.channelUrl,
            channelAvatarUrl = analysis.channelAvatarUrl,
            durationSeconds = analysis.durationSeconds,
            durationText = analysis.durationText,
            isShort = analysis.isShort,
            aspectRatio = analysis.aspectRatio,
            mediaType = option.mediaType.storageValue,
            qualityLabel = option.qualityLabel,
            mimeType = mime,
            videoStreamUrl = videoUrl,
            audioStreamUrl = audioUrl,
            thumbnailSourceUrl = if (option is DownloadThumbnailOption) option.imageUrl else analysis.thumbnailPreviewUrl,
            clientUserAgent = ua,
            targetBitrateKbps = targetBitrate,
            expectedTotalBytes = option.sizeBytes.coerceAtLeast(0L),
            downloadedBytes = 0L,
            speedBytesPerSec = 0L,
            progressPercent = 0,
            status = DownloadStatus.QUEUED.storageValue,
            errorMessage = null,
            localFilePath = "",
            localThumbnailPath = "",
            cachedCommentsJson = initialCommentsJson,
            createdAt = System.currentTimeMillis(),
            completedAt = 0L
        )

        pausedIds.remove(downloadId)
        activeJobs.remove(downloadId)?.cancel()

        scope.launch {
            // Remove stale partial files for a fresh download attempt
            partVideoFile(downloadId).delete()
            partAudioFile(downloadId).delete()
            partThumbFile(downloadId).delete()
            downloadDao.upsert(entity)
            startExecutionJob(downloadId)
        }
        return downloadId
    }

    fun pauseDownload(id: String) {
        pausedIds.add(id)
        activeJobs.remove(id)?.cancel()
        scope.launch {
            downloadDao.updateStatus(id, DownloadStatus.PAUSED.storageValue, null)
        }
    }

    fun resumeDownload(id: String) {
        pausedIds.remove(id)
        if (activeJobs[id]?.isActive == true) return
        scope.launch {
            val current = downloadDao.getById(id) ?: return@launch
            if (current.status == DownloadStatus.COMPLETED.storageValue) return@launch
            downloadDao.updateStatus(id, DownloadStatus.QUEUED.storageValue, null)
            startExecutionJob(id)
        }
    }

    fun cancelAndDelete(id: String) {
        pausedIds.add(id)
        activeJobs.remove(id)?.cancel()
        scope.launch {
            val entity = downloadDao.getById(id)
            if (entity != null) {
                runCatching { File(entity.localFilePath).takeIf { entity.localFilePath.isNotBlank() }?.delete() }
                runCatching { partVideoFile(id).delete() }
                runCatching { partAudioFile(id).delete() }
                runCatching { partThumbFile(id).delete() }
                // Delete local thumbnail only if no other download references it
                if (entity.localThumbnailPath.isNotBlank()) {
                    val others = downloadDao.getCompletedForVideo(entity.videoId).filter { it.id != id }
                    if (others.isEmpty()) {
                        runCatching { File(entity.localThumbnailPath).delete() }
                    }
                }
            }
            downloadDao.deleteById(id)
        }
    }

    private fun startExecutionJob(downloadId: String) {
        DownloadForegroundService.startServiceIfNeeded(context)
        val job = scope.launch {
            executeDownload(downloadId)
        }
        activeJobs[downloadId] = job
        job.invokeOnCompletion {
            activeJobs.remove(downloadId, job)
        }
    }

    private suspend fun executeDownload(downloadId: String) {
        val entity = downloadDao.getById(downloadId) ?: return
        if (pausedIds.contains(downloadId)) return

        try {
            downloadDao.updateStatus(downloadId, DownloadStatus.DOWNLOADING.storageValue, null)

            // 1. Cache local thumbnail for offline display
            val localThumbFile = ensureLocalThumbnail(entity.videoId, entity.thumbnailSourceUrl)
            val localThumbPath = localThumbFile?.absolutePath.orEmpty()

            // 2. Fetch comments snapshot if not already captured & video/short download
            var commentsJson = entity.cachedCommentsJson
            if (commentsJson.isBlank() &&
                (entity.mediaType == DownloadMediaType.VIDEO_MP4.storageValue ||
                    entity.mediaType == DownloadMediaType.AUDIO_MP3.storageValue)
            ) {
                commentsJson = fetchCommentsSnapshotQuietly(entity.videoId)
            }

            val mediaType = DownloadMediaType.fromStorage(entity.mediaType)
            val finalFile: File = when (mediaType) {
                DownloadMediaType.VIDEO_MP4 -> executeVideoDownload(entity)
                DownloadMediaType.AUDIO_MP3 -> executeAudioDownload(entity)
                DownloadMediaType.THUMBNAIL_JPG, DownloadMediaType.THUMBNAIL_PNG -> executeThumbnailDownload(entity)
            }

            if (pausedIds.contains(downloadId)) {
                downloadDao.updateStatus(downloadId, DownloadStatus.PAUSED.storageValue, null)
                return
            }

            // Optional zero-permission MediaStore export (Gallery / Movies / Music)
            MediaMuxingHelper.exportToMediaStoreIfSupported(
                context = context,
                localFile = finalFile,
                displayName = buildExportFileName(entity.title, entity.qualityLabel, finalFile.extension),
                mimeType = entity.mimeType,
                mediaType = mediaType
            )

            val finalBytes = finalFile.length().coerceAtLeast(entity.expectedTotalBytes)
            val completedEntity = (downloadDao.getById(downloadId) ?: entity).copy(
                status = DownloadStatus.COMPLETED.storageValue,
                progressPercent = 100,
                downloadedBytes = finalBytes,
                expectedTotalBytes = finalBytes,
                speedBytesPerSec = 0L,
                errorMessage = null,
                localFilePath = finalFile.absolutePath,
                localThumbnailPath = localThumbPath,
                cachedCommentsJson = commentsJson,
                completedAt = System.currentTimeMillis()
            )
            downloadDao.upsert(completedEntity)
            DownloadForegroundService.notifyCompleted(
                context = context,
                title = entity.title,
                qualityLabel = entity.qualityLabel,
                idHash = downloadId.hashCode()
            )
        } catch (ce: CancellationException) {
            if (pausedIds.contains(downloadId)) {
                downloadDao.updateStatus(downloadId, DownloadStatus.PAUSED.storageValue, null)
            }
            throw ce
        } catch (e: Exception) {
            Log.e(TAG, "Download failed ($downloadId): ${e.message}", e)
            downloadDao.updateStatus(
                id = downloadId,
                status = DownloadStatus.FAILED.storageValue,
                errorMessage = e.message ?: "Endirmə zamanı xəta baş verdi."
            )
        }
    }

    private suspend fun executeVideoDownload(entity: DownloadEntity): File {
        val hasSeparateAudio = entity.audioStreamUrl.isNotBlank()
        val ext = if (entity.mimeType.contains("webm", ignoreCase = true)) "webm" else "mp4"
        val finalFile = File(downloadsDir, "vid_${entity.videoId}_${entity.id.hashCode()}.$ext")
        val vPart = partVideoFile(entity.id)

        if (!hasSeparateAudio) {
            downloadResumable(
                downloadId = entity.id,
                url = entity.videoStreamUrl,
                targetFile = vPart,
                userAgent = entity.clientUserAgent,
                baseOffsetBytes = 0L,
                knownTotalBytes = entity.expectedTotalBytes,
                maxPercent = 99
            )
            if (finalFile.exists()) finalFile.delete()
            vPart.renameTo(finalFile)
            return finalFile
        }

        // Adaptive video + audio: download both sequentially with combined byte progress, then mux
        val aPart = partAudioFile(entity.id)
        val estimatedVideoShare = (entity.expectedTotalBytes * 85L) / 100L
        val vDownloaded = downloadResumable(
            downloadId = entity.id,
            url = entity.videoStreamUrl,
            targetFile = vPart,
            userAgent = entity.clientUserAgent,
            baseOffsetBytes = 0L,
            knownTotalBytes = entity.expectedTotalBytes,
            maxPercent = 85
        )
        val totalSoFar = maxOf(vDownloaded, estimatedVideoShare)
        downloadResumable(
            downloadId = entity.id,
            url = entity.audioStreamUrl,
            targetFile = aPart,
            userAgent = entity.clientUserAgent,
            baseOffsetBytes = vDownloaded,
            knownTotalBytes = maxOf(entity.expectedTotalBytes, totalSoFar + (entity.expectedTotalBytes * 15L) / 100L),
            maxPercent = 95
        )

        downloadDao.updateStatus(entity.id, DownloadStatus.MUXING.storageValue, null)
        val muxResult = MediaMuxingHelper.muxVideoAndAudio(
            videoFile = vPart,
            audioFile = aPart,
            outputFile = finalFile,
            preferWebm = entity.mimeType.contains("webm", ignoreCase = true)
        )
        val output = muxResult.getOrElse { err -> throw err }
        vPart.delete()
        aPart.delete()
        return output
    }

    private suspend fun executeAudioDownload(entity: DownloadEntity): File {
        val aPart = partAudioFile(entity.id)
        val finalFile = File(downloadsDir, "aud_${entity.videoId}_${entity.targetBitrateKbps}kbps.m4a")

        downloadResumable(
            downloadId = entity.id,
            url = entity.audioStreamUrl,
            targetFile = aPart,
            userAgent = entity.clientUserAgent,
            baseOffsetBytes = 0L,
            knownTotalBytes = entity.expectedTotalBytes,
            maxPercent = 92
        )

        downloadDao.updateStatus(entity.id, DownloadStatus.MUXING.storageValue, null)
        val output = MediaMuxingHelper.transcodeAudioToBitrate(
            sourceFile = aPart,
            outputFile = finalFile,
            targetBitrateKbps = entity.targetBitrateKbps.takeIf { it > 0 } ?: 128
        )
        aPart.delete()
        return output
    }

    private suspend fun executeThumbnailDownload(entity: DownloadEntity): File {
        val isPng = entity.mediaType == DownloadMediaType.THUMBNAIL_PNG.storageValue
        val ext = if (isPng) "png" else "jpg"
        val finalFile = File(downloadsDir, "cover_${entity.videoId}_${entity.id.hashCode()}.$ext")
        val tPart = partThumbFile(entity.id)

        downloadResumable(
            downloadId = entity.id,
            url = entity.thumbnailSourceUrl,
            targetFile = tPart,
            userAgent = "",
            baseOffsetBytes = 0L,
            knownTotalBytes = entity.expectedTotalBytes,
            maxPercent = 95
        )
        val rawBytes = tPart.readBytes()
        MediaMuxingHelper.convertThumbnailImage(
            sourceBytes = rawBytes,
            outputFile = finalFile,
            formatExtension = ext.uppercase()
        )
        tPart.delete()
        return finalFile
    }

    private suspend fun downloadResumable(
        downloadId: String,
        url: String,
        targetFile: File,
        userAgent: String,
        baseOffsetBytes: Long,
        knownTotalBytes: Long,
        maxPercent: Int
    ): Long = withContext(Dispatchers.IO) {
        require(url.isNotBlank()) { "Endirmə linki mövcud deyil." }
        var existingBytes = if (targetFile.exists()) targetFile.length() else 0L
        val resolvedUa = if (userAgent.isNotBlank()) {
            userAgent
        } else {
            StreamClientHelper.userAgentForStreamUrl(url, "")
        }

        val reqBuilder = Request.Builder()
            .url(url)
            .get()
            .header("User-Agent", resolvedUa)
        if (existingBytes > 0L) {
            reqBuilder.header("Range", "bytes=$existingBytes-")
        }

        downloadHttpClient.newCall(reqBuilder.build()).execute().use { resp ->
            // If server returned 416 Range Not Satisfiable, file may already be complete
            if (resp.code == 416 && existingBytes > 0L) {
                return@withContext existingBytes
            }
            if (!resp.isSuccessful) {
                throw IllegalStateException("Endirmə xətası (HTTP ${resp.code})")
            }

            val isPartial = resp.code == 206
            if (!isPartial && existingBytes > 0L) {
                // Server ignored Range and sent full stream -> restart targetFile cleanly
                targetFile.delete()
                existingBytes = 0L
            }

            val body = resp.body ?: throw IllegalStateException("Boş media cavabı.")
            val bodyLen = body.contentLength()
            val thisStreamTotal = if (bodyLen > 0L) existingBytes + bodyLen else -1L
            val combinedTotal = maxOf(
                knownTotalBytes,
                if (thisStreamTotal > 0L) baseOffsetBytes + thisStreamTotal else 0L
            )

            FileOutputStream(targetFile, isPartial).use { out ->
                body.byteStream().use { input ->
                    val buf = ByteArray(32 * 1024)
                    var fileBytes = existingBytes
                    var lastReportTime = System.currentTimeMillis()
                    var bytesSinceReport = 0L

                    while (true) {
                        if (pausedIds.contains(downloadId)) {
                            throw CancellationException("Paused by user")
                        }
                        val read = input.read(buf)
                        if (read == -1) break
                        out.write(buf, 0, read)
                        fileBytes += read
                        bytesSinceReport += read

                        val now = System.currentTimeMillis()
                        val elapsedMs = now - lastReportTime
                        if (elapsedMs >= 350L) {
                            val totalBytesDone = baseOffsetBytes + fileBytes
                            val speedBps = if (elapsedMs > 0L) (bytesSinceReport * 1000L) / elapsedMs else 0L
                            val pct = if (combinedTotal > 0L) {
                                ((totalBytesDone * maxPercent) / combinedTotal).toInt().coerceIn(1, maxPercent)
                            } else 0
                            downloadDao.updateProgress(
                                id = downloadId,
                                downloadedBytes = totalBytesDone,
                                expectedTotalBytes = combinedTotal,
                                progressPercent = pct,
                                speedBytesPerSec = speedBps,
                                status = DownloadStatus.DOWNLOADING.storageValue
                            )
                            lastReportTime = now
                            bytesSinceReport = 0L
                        }
                    }

                    val totalDone = baseOffsetBytes + fileBytes
                    val finalPct = if (combinedTotal > 0L) {
                        ((totalDone * maxPercent) / combinedTotal).toInt().coerceIn(1, maxPercent)
                    } else maxPercent
                    downloadDao.updateProgress(
                        id = downloadId,
                        downloadedBytes = totalDone,
                        expectedTotalBytes = combinedTotal,
                        progressPercent = finalPct,
                        speedBytesPerSec = 0L,
                        status = DownloadStatus.DOWNLOADING.storageValue
                    )
                    return@withContext fileBytes
                }
            }
        }
    }

    private fun ensureLocalThumbnail(videoId: String, thumbUrl: String): File? {
        val thumbFile = File(downloadsDir, "thumb_$videoId.jpg")
        if (thumbFile.exists() && thumbFile.length() > 1024L) return thumbFile
        if (thumbUrl.isBlank()) return null
        return runCatching {
            val req = Request.Builder().url(thumbUrl).get().build()
            downloadHttpClient.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) return@runCatching null
                val bytes = resp.body?.bytes() ?: return@runCatching null
                if (bytes.size < 512) return@runCatching null
                FileOutputStream(thumbFile).use { it.write(bytes) }
                thumbFile
            }
        }.getOrNull()
    }

    private suspend fun fetchCommentsSnapshotQuietly(videoId: String): String {
        return runCatching {
            val res = CommentsInnertubeHelper.fetchCommentsMetadataAndInitial(
                videoId = videoId,
                countryCode = "AZ",
                languageCode = "az"
            ).getOrNull()
            val list = res?.comments.orEmpty()
            OfflineCommentSerializer.serialize(list, maxCount = 50)
        }.getOrDefault("")
    }

    private fun buildExportFileName(title: String, qualityLabel: String, ext: String): String {
        val cleanTitle = title
            .replace(Regex("""[^\p{L}\p{N}_ -]"""), "")
            .trim()
            .replace(Regex("""\s+"""), "_")
            .take(40)
            .ifBlank { "YouTube_Go" }
        val cleanQuality = qualityLabel
            .replace(Regex("""[^a-zA-Z0-9_-]"""), "_")
            .take(18)
        return "${cleanTitle}_$cleanQuality.$ext"
    }

    private fun partVideoFile(id: String) = File(downloadsDir, "part_${id.hashCode()}_video.tmp")
    private fun partAudioFile(id: String) = File(downloadsDir, "part_${id.hashCode()}_audio.tmp")
    private fun partThumbFile(id: String) = File(downloadsDir, "part_${id.hashCode()}_thumb.tmp")

    private data class DownloadParams(
        val videoUrl: String,
        val audioUrl: String,
        val ua: String,
        val targetBitrateKbps: Int,
        val mimeType: String
    )

    companion object {
        private const val TAG = "YouTubeGoDownloadMgr"
    }
}
