package com.example.ui.screens.downloads

import android.app.Application
import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import com.example.ui.icons.automirrored.filled.Comment
import androidx.compose.material.icons.filled.Close
import com.example.ui.icons.filled.DeleteOutline
import com.example.ui.icons.filled.DownloadDone
import com.example.ui.icons.filled.Downloading
import com.example.ui.icons.filled.Image
import com.example.ui.icons.filled.MusicNote
import com.example.ui.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.compose.viewModel
import coil.compose.AsyncImage
import com.example.R
import com.example.YouTubeGoApp
import com.example.data.download.DownloadFormatters
import com.example.data.download.DownloadMediaType
import com.example.data.download.DownloadStatus
import com.example.data.download.OfflineCommentSerializer
import com.example.data.local.DownloadEntity
import com.example.ui.components.LiquidGlassBackdrop
import com.example.ui.components.LiquidGlassCard
import com.example.ui.components.LiquidGlassIconButton
import com.example.ui.components.joinWithSmallDots
import com.example.ui.screens.detail.ZoomableImageViewerDialog
import com.example.ui.theme.LocalLiquidGlassColors
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import java.io.File

enum class DownloadsFilterTab(val label: String) {
    ALL("Hamısı"),
    VIDEOS("Videolar"),
    SHORTS("Shorts"),
    MUSIC("Musiqi"),
    COVERS("Üz qabığı")
}

class DownloadsViewModel(application: Application) : AndroidViewModel(application) {
    private val app = application as YouTubeGoApp
    private val manager = app.downloadManager

    val downloads: StateFlow<List<DownloadEntity>> = manager.downloadsFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    fun pause(id: String) = manager.pauseDownload(id)
    fun resume(id: String) = manager.resumeDownload(id)
    fun delete(id: String) = manager.cancelAndDelete(id)
}

@Composable
fun DownloadsScreen(
    onBack: () -> Unit,
    onPlayOfflineVideo: (DownloadEntity) -> Unit,
    onPlayOfflineShort: (DownloadEntity) -> Unit,
    onPlayOfflineAudio: (DownloadEntity) -> Unit,
    bottomContentPadding: Dp = 16.dp,
    viewModel: DownloadsViewModel = viewModel()
) {
    val downloads by viewModel.downloads.collectAsStateWithLifecycle()
    DownloadsScreenContent(
        downloads = downloads,
        onBack = onBack,
        onPause = viewModel::pause,
        onResume = viewModel::resume,
        onDelete = viewModel::delete,
        onPlayOfflineVideo = onPlayOfflineVideo,
        onPlayOfflineShort = onPlayOfflineShort,
        onPlayOfflineAudio = onPlayOfflineAudio,
        bottomContentPadding = bottomContentPadding
    )
}

@Composable
fun DownloadsScreenContent(
    downloads: List<DownloadEntity>,
    onBack: () -> Unit,
    onPause: (String) -> Unit,
    onResume: (String) -> Unit,
    onDelete: (String) -> Unit,
    onPlayOfflineVideo: (DownloadEntity) -> Unit,
    onPlayOfflineShort: (DownloadEntity) -> Unit,
    onPlayOfflineAudio: (DownloadEntity) -> Unit,
    bottomContentPadding: Dp = 16.dp
) {
    val glass = LocalLiquidGlassColors.current
    var selectedTab by remember { mutableStateOf(DownloadsFilterTab.ALL) }
    var imagePreviewItem by remember { mutableStateOf<DownloadEntity?>(null) }

    BackHandler { onBack() }

    val filtered = remember(downloads, selectedTab) {
        when (selectedTab) {
            DownloadsFilterTab.ALL -> downloads
            DownloadsFilterTab.VIDEOS -> downloads.filter {
                it.mediaType == DownloadMediaType.VIDEO_MP4.storageValue && !it.isShort
            }
            DownloadsFilterTab.SHORTS -> downloads.filter {
                it.mediaType == DownloadMediaType.VIDEO_MP4.storageValue && it.isShort
            }
            DownloadsFilterTab.MUSIC -> downloads.filter {
                it.mediaType == DownloadMediaType.AUDIO_MP3.storageValue
            }
            DownloadsFilterTab.COVERS -> downloads.filter {
                it.mediaType == DownloadMediaType.THUMBNAIL_JPG.storageValue ||
                    it.mediaType == DownloadMediaType.THUMBNAIL_PNG.storageValue
            }
        }
    }

    val activeItems = remember(filtered) {
        filtered.filter { it.status != DownloadStatus.COMPLETED.storageValue }
    }
    val completedItems = remember(filtered) {
        filtered.filter { it.status == DownloadStatus.COMPLETED.storageValue }
    }

    val totalCompletedBytes = remember(downloads) {
        downloads.filter { it.status == DownloadStatus.COMPLETED.storageValue }
            .sumOf { it.expectedTotalBytes.coerceAtLeast(it.downloadedBytes) }
    }

    LiquidGlassBackdrop(modifier = Modifier.fillMaxSize()) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .padding(bottom = bottomContentPadding)
                .testTag("downloads_screen")
        ) {
            // Top Bar
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                LiquidGlassIconButton(
                    onClick = onBack,
                    modifier = Modifier.testTag("downloads_back_button")
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                        contentDescription = "Geri",
                        tint = glass.textPrimary
                    )
                }
                Spacer(modifier = Modifier.width(12.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Endirilənlər",
                        style = MaterialTheme.typography.headlineSmall,
                        fontWeight = FontWeight.Bold,
                        color = glass.textPrimary
                    )
                    if (downloads.isNotEmpty()) {
                        Text(
                            text = "${completedItems.size} hazır • ${DownloadFormatters.formatFileSizeMb(totalCompletedBytes)}",
                            style = MaterialTheme.typography.labelSmall,
                            color = glass.textSecondary
                        )
                    }
                }
            }

            // Filter Chips
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState())
                    .padding(horizontal = 14.dp, vertical = 4.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                DownloadsFilterTab.entries.forEach { tab ->
                    FilterChip(
                        selected = selectedTab == tab,
                        onClick = { selectedTab = tab },
                        label = { Text(tab.label) },
                        modifier = Modifier.testTag("downloads_filter_${tab.name}")
                    )
                }
            }

            if (filtered.isEmpty()) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(24.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Icon(
                            imageVector = Icons.Filled.DownloadDone,
                            contentDescription = null,
                            tint = Color(0xFFFACC15),
                            modifier = Modifier.size(54.dp)
                        )
                        Spacer(modifier = Modifier.height(12.dp))
                        Text(
                            text = "Hələ endirilmiş məzmun yoxdur",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = glass.textPrimary
                        )
                        Spacer(modifier = Modifier.height(6.dp))
                        Text(
                            text = "Videoları, Shorts-ları, MP3 musiqiləri və üz qabıqlarını endirərək internet olmadan izləyə bilərsiniz.",
                            style = MaterialTheme.typography.bodySmall,
                            color = glass.textSecondary
                        )
                    }
                }
            } else {
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(horizontal = 14.dp, vertical = 10.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    if (activeItems.isNotEmpty()) {
                        item(key = "active_header") {
                            Text(
                                text = "Davam edən və ya gözləyən (${activeItems.size})",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold,
                                color = glass.textPrimary,
                                modifier = Modifier.padding(vertical = 4.dp)
                            )
                        }
                        items(items = activeItems, key = { it.id }) { item ->
                            ActiveDownloadCard(
                                item = item,
                                onPause = { onPause(item.id) },
                                onResume = { onResume(item.id) },
                                onDelete = { onDelete(item.id) }
                            )
                        }
                    }

                    if (completedItems.isNotEmpty()) {
                        item(key = "completed_header") {
                            Text(
                                text = "Oflayn kitabxana (${completedItems.size})",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold,
                                color = glass.textPrimary,
                                modifier = Modifier.padding(top = 6.dp, bottom = 4.dp)
                            )
                        }
                        items(items = completedItems, key = { it.id }) { item ->
                            CompletedDownloadCard(
                                item = item,
                                onOpen = {
                                    when (DownloadMediaType.fromStorage(item.mediaType)) {
                                        DownloadMediaType.VIDEO_MP4 -> {
                                            if (item.isShort) onPlayOfflineShort(item)
                                            else onPlayOfflineVideo(item)
                                        }
                                        DownloadMediaType.AUDIO_MP3 -> onPlayOfflineAudio(item)
                                        DownloadMediaType.THUMBNAIL_JPG,
                                        DownloadMediaType.THUMBNAIL_PNG -> imagePreviewItem = item
                                    }
                                },
                                onDelete = { onDelete(item.id) }
                            )
                        }
                    }
                }
            }
        }
    }

    imagePreviewItem?.let { thumbItem ->
        val localFile = File(thumbItem.localFilePath)
        val uriString = if (localFile.exists()) Uri.fromFile(localFile).toString() else thumbItem.thumbnailSourceUrl
        ZoomableImageViewerDialog(
            imageUrl = uriString,
            title = thumbItem.title,
            filePrefix = "cover_${thumbItem.videoId}",
            onDismiss = { imagePreviewItem = null }
        )
    }
}

@Composable
private fun ActiveDownloadCard(
    item: DownloadEntity,
    onPause: () -> Unit,
    onResume: () -> Unit,
    onDelete: () -> Unit
) {
    val glass = LocalLiquidGlassColors.current
    val status = DownloadStatus.fromStorage(item.status)
    val isDownloading = status == DownloadStatus.DOWNLOADING ||
        status == DownloadStatus.QUEUED ||
        status == DownloadStatus.MUXING

    LiquidGlassCard(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("active_download_card_${item.id}"),
        shape = RoundedCornerShape(18.dp),
        contentPadding = PaddingValues(12.dp)
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                DownloadThumbnailBox(item = item)
                Spacer(modifier = Modifier.width(12.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = item.title,
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold,
                        color = glass.textPrimary,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                    Spacer(modifier = Modifier.height(3.dp))
                    val statusText = when (status) {
                        DownloadStatus.QUEUED -> "Gözləyir..."
                        DownloadStatus.DOWNLOADING -> {
                            val speed = DownloadFormatters.formatSpeed(item.speedBytesPerSec)
                            val bytesLabel = "${DownloadFormatters.formatFileSizeMb(item.downloadedBytes)} / ${DownloadFormatters.formatFileSizeMb(item.expectedTotalBytes)}"
                            if (speed.isNotBlank()) "${item.progressPercent}% • $bytesLabel • $speed"
                            else "${item.progressPercent}% • $bytesLabel"
                        }
                        DownloadStatus.MUXING -> "Fayl birləşdirilir (${item.progressPercent}%)..."
                        DownloadStatus.PAUSED -> "Dayandırılıb (${item.progressPercent}%)"
                        DownloadStatus.FAILED -> item.errorMessage ?: "Xəta baş verdi"
                        DownloadStatus.COMPLETED -> "Tamamlandı"
                    }
                    Text(
                        text = "${item.qualityLabel} • $statusText",
                        style = MaterialTheme.typography.labelSmall,
                        color = if (status == DownloadStatus.FAILED) MaterialTheme.colorScheme.error else glass.textSecondary,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                if (isDownloading) {
                    IconButton(
                        onClick = onPause,
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("download_pause_${item.id}")
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Pause,
                            contentDescription = "Fasilə",
                            tint = Color(0xFFFACC15)
                        )
                    }
                } else {
                    IconButton(
                        onClick = onResume,
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("download_resume_${item.id}")
                    ) {
                        Icon(
                            imageVector = if (status == DownloadStatus.FAILED) Icons.Filled.Refresh else Icons.Filled.PlayArrow,
                            contentDescription = "Davam et",
                            tint = Color(0xFFFACC15)
                        )
                    }
                }

                IconButton(
                    onClick = onDelete,
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .testTag("download_cancel_${item.id}")
                ) {
                    Icon(
                        imageVector = Icons.Filled.Close,
                        contentDescription = "Ləğv et",
                        tint = glass.textSecondary
                    )
                }
            }

            Spacer(modifier = Modifier.height(8.dp))

            LinearProgressIndicator(
                progress = { (item.progressPercent.coerceIn(0, 100) / 100f) },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(6.dp)
                    .clip(RoundedCornerShape(3.dp)),
                color = if (status == DownloadStatus.FAILED) MaterialTheme.colorScheme.error else Color(0xFFFACC15),
                trackColor = glass.textSecondary.copy(alpha = 0.18f)
            )
        }
    }
}

@Composable
private fun CompletedDownloadCard(
    item: DownloadEntity,
    onOpen: () -> Unit,
    onDelete: () -> Unit
) {
    val glass = LocalLiquidGlassColors.current
    val mediaType = DownloadMediaType.fromStorage(item.mediaType)
    val savedCommentsCount = remember(item.cachedCommentsJson) {
        if (item.cachedCommentsJson.isBlank()) 0
        else OfflineCommentSerializer.deserialize(item.cachedCommentsJson).size
    }

    LiquidGlassCard(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("completed_download_card_${item.id}"),
        shape = RoundedCornerShape(18.dp),
        onClick = onOpen,
        contentPadding = PaddingValues(12.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            DownloadThumbnailBox(item = item)

            Spacer(modifier = Modifier.width(12.dp))

            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = item.title,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                    color = glass.textPrimary,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(modifier = Modifier.height(3.dp))
                val typeTag = when {
                    mediaType == DownloadMediaType.AUDIO_MP3 -> "MP3"
                    mediaType == DownloadMediaType.THUMBNAIL_JPG -> "JPG"
                    mediaType == DownloadMediaType.THUMBNAIL_PNG -> "PNG"
                    item.isShort -> "Shorts 9:16"
                    else -> "MP4"
                }
                val fileBytes = File(item.localFilePath).takeIf { it.exists() }?.length()
                    ?: item.expectedTotalBytes
                Text(
                    text = joinWithSmallDots(
                        listOfNotNull(
                            item.channelName.takeIf { it.isNotBlank() },
                            "$typeTag • ${item.qualityLabel}",
                            DownloadFormatters.formatFileSizeMb(fileBytes)
                        )
                    ),
                    style = MaterialTheme.typography.labelSmall,
                    color = glass.textSecondary,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(modifier = Modifier.height(4.dp))
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Row(
                        modifier = Modifier
                            .clip(RoundedCornerShape(8.dp))
                            .background(Color(0xFFFACC15).copy(alpha = 0.16f))
                            .padding(horizontal = 6.dp, vertical = 2.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = Icons.Filled.DownloadDone,
                            contentDescription = null,
                            tint = Color(0xFFFACC15),
                            modifier = Modifier.size(12.dp)
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(
                            text = "Oflayn hazır",
                            style = MaterialTheme.typography.labelSmall,
                            color = glass.textPrimary,
                            fontWeight = FontWeight.Medium
                        )
                    }
                    if (savedCommentsCount > 0) {
                        Row(
                            modifier = Modifier
                                .clip(RoundedCornerShape(8.dp))
                                .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.14f))
                                .padding(horizontal = 6.dp, vertical = 2.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                painter = painterResource(id = R.drawable.ic_comment_custom),
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(12.dp)
                            )
                            Spacer(modifier = Modifier.width(4.dp))
                            Text(
                                text = "$savedCommentsCount şərh",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.primary
                            )
                        }
                    }
                }
            }

            IconButton(
                onClick = onDelete,
                modifier = Modifier
                    .minimumInteractiveComponentSize()
                    .testTag("download_delete_${item.id}")
            ) {
                Icon(
                    imageVector = Icons.Filled.DeleteOutline,
                    contentDescription = "Sil",
                    tint = glass.textSecondary
                )
            }
        }
    }
}

@Composable
private fun DownloadThumbnailBox(item: DownloadEntity) {
    val mediaType = DownloadMediaType.fromStorage(item.mediaType)
    val thumbModel = remember(item.localThumbnailPath, item.thumbnailSourceUrl, item.localFilePath) {
        when {
            (mediaType == DownloadMediaType.THUMBNAIL_JPG || mediaType == DownloadMediaType.THUMBNAIL_PNG) &&
                item.localFilePath.isNotBlank() && File(item.localFilePath).exists() ->
                File(item.localFilePath)
            item.localThumbnailPath.isNotBlank() && File(item.localThumbnailPath).exists() ->
                File(item.localThumbnailPath)
            else -> item.thumbnailSourceUrl
        }
    }

    val boxModifier = when {
        item.isShort && mediaType == DownloadMediaType.VIDEO_MP4 -> Modifier
            .width(52.dp)
            .aspectRatio(9f / 16f)
        mediaType == DownloadMediaType.AUDIO_MP3 -> Modifier
            .size(64.dp)
        else -> Modifier
            .width(108.dp)
            .aspectRatio(16f / 9f)
    }

    Box(
        modifier = boxModifier
            .clip(RoundedCornerShape(12.dp))
            .background(Color.Black.copy(alpha = 0.85f))
            .border(0.8.dp, Color.White.copy(alpha = 0.2f), RoundedCornerShape(12.dp))
    ) {
        AsyncImage(
            model = thumbModel,
            contentDescription = item.title,
            contentScale = ContentScale.Crop,
            modifier = Modifier.fillMaxSize()
        )
        when {
            item.isShort && mediaType == DownloadMediaType.VIDEO_MP4 -> {
                Image(
                    painter = painterResource(id = R.drawable.ic_shorts_orange),
                    contentDescription = "Shorts",
                    modifier = Modifier
                        .align(Alignment.TopStart)
                        .padding(4.dp)
                        .size(16.dp)
                )
            }
            mediaType == DownloadMediaType.AUDIO_MP3 -> {
                Box(
                    modifier = Modifier
                        .align(Alignment.BottomEnd)
                        .padding(4.dp)
                        .size(22.dp)
                        .clip(CircleShape)
                        .background(Color.Black.copy(alpha = 0.72f)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Filled.MusicNote,
                        contentDescription = null,
                        tint = Color(0xFFFACC15),
                        modifier = Modifier.size(13.dp)
                    )
                }
            }
            mediaType == DownloadMediaType.THUMBNAIL_JPG || mediaType == DownloadMediaType.THUMBNAIL_PNG -> {
                Box(
                    modifier = Modifier
                        .align(Alignment.BottomEnd)
                        .padding(4.dp)
                        .clip(RoundedCornerShape(6.dp))
                        .background(Color.Black.copy(alpha = 0.72f))
                        .padding(horizontal = 4.dp, vertical = 1.dp)
                ) {
                    Icon(
                        imageVector = Icons.Filled.Image,
                        contentDescription = null,
                        tint = Color(0xFFFACC15),
                        modifier = Modifier.size(12.dp)
                    )
                }
            }
            item.durationText.isNotBlank() -> {
                Box(
                    modifier = Modifier
                        .align(Alignment.BottomEnd)
                        .padding(4.dp)
                        .clip(RoundedCornerShape(6.dp))
                        .background(Color.Black.copy(alpha = 0.74f))
                        .padding(horizontal = 5.dp, vertical = 1.dp)
                ) {
                    Text(
                        text = item.durationText,
                        style = MaterialTheme.typography.labelSmall,
                        color = Color.White
                    )
                }
            }
        }
    }
}
