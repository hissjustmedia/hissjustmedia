package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import com.example.ui.icons.filled.Download
import com.example.ui.icons.filled.ErrorOutline
import com.example.ui.icons.filled.Image
import com.example.ui.icons.filled.MusicNote
import com.example.ui.icons.filled.OndemandVideo
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.example.R
import com.example.YouTubeGoApp
import com.example.data.download.DownloadAudioOption
import com.example.data.download.DownloadOption
import com.example.data.download.DownloadThumbnailOption
import com.example.data.download.DownloadVideoOption
import com.example.data.download.VideoDownloadAnalysis
import com.example.data.model.CommentModel
import com.example.data.model.VideoItem
import com.example.ui.theme.LocalLiquidGlassColors

private val DownloadYellowAccent = Color(0xFFFACC15)
private val DownloadYellowDarkText = Color(0xFF141414)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DownloadBottomSheet(
    video: VideoItem,
    preloadedComments: List<CommentModel> = emptyList(),
    onOpenDownloads: (() -> Unit)? = null,
    onDownloadStarted: ((String) -> Unit)? = null,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val app = context.applicationContext as YouTubeGoApp
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    var isAnalyzing by remember(video.id) { mutableStateOf(true) }
    var analysisError by remember(video.id) { mutableStateOf<String?>(null) }
    var analysis by remember(video.id) { mutableStateOf<VideoDownloadAnalysis?>(null) }
    var selectedOptionId by remember(video.id) { mutableStateOf<String?>(null) }
    var retryCounter by remember(video.id) { mutableIntStateOf(0) }

    LaunchedEffect(video.id, retryCounter) {
        isAnalyzing = true
        analysisError = null
        analysis = null
        selectedOptionId = null

        val result = app.downloadAnalyzer.analyzeVideo(video)
        result.onSuccess { resolved ->
            analysis = resolved
            val defaultChoice = resolved.videoOptions.firstOrNull { it.tierHeight == 720 }
                ?: resolved.videoOptions.firstOrNull { it.tierHeight == 1080 }
                ?: resolved.videoOptions.firstOrNull()
                ?: resolved.audioOptions.firstOrNull()
                ?: resolved.thumbnailOptions.firstOrNull()
            selectedOptionId = defaultChoice?.optionId
            isAnalyzing = false
        }.onFailure { err ->
            analysisError = err.message ?: "Video analiz edilə bilmədi."
            isAnalyzing = false
        }
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surface
    ) {
        DownloadBottomSheetContent(
            video = video,
            isAnalyzing = isAnalyzing,
            analysisError = analysisError,
            analysis = analysis,
            selectedOptionId = selectedOptionId,
            onSelectOption = { selectedOptionId = it.optionId },
            onRetryAnalysis = { retryCounter++ },
            onOpenDownloads = onOpenDownloads,
            onConfirmDownload = { option ->
                val currentAnalysis = analysis ?: return@DownloadBottomSheetContent
                app.downloadManager.enqueueDownload(
                    analysis = currentAnalysis,
                    option = option,
                    preloadedComments = preloadedComments
                )
                onDownloadStarted?.invoke("${option.qualityLabel} endirilir...")
                onDismiss()
            }
        )
    }
}

@Composable
fun DownloadBottomSheetContent(
    video: VideoItem,
    isAnalyzing: Boolean,
    analysisError: String?,
    analysis: VideoDownloadAnalysis?,
    selectedOptionId: String?,
    onSelectOption: (DownloadOption) -> Unit,
    onRetryAnalysis: () -> Unit,
    onOpenDownloads: (() -> Unit)? = null,
    onConfirmDownload: (DownloadOption) -> Unit
) {
    val glass = LocalLiquidGlassColors.current
    val selectedOption = remember(analysis, selectedOptionId) {
        analysis?.allOptions?.firstOrNull { it.optionId == selectedOptionId }
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .navigationBarsPadding()
            .padding(horizontal = 16.dp)
            .padding(bottom = 16.dp)
            .testTag("download_bottom_sheet")
    ) {
        // Sheet Title Row
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    imageVector = Icons.Filled.Download,
                    contentDescription = null,
                    tint = DownloadYellowAccent,
                    modifier = Modifier.size(22.dp)
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = "Endir",
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold,
                    color = glass.textPrimary
                )
            }
            if (onOpenDownloads != null) {
                TextButton(
                    onClick = onOpenDownloads,
                    modifier = Modifier.testTag("download_sheet_open_library")
                ) {
                    Text(
                        text = "Endirilənlər",
                        color = MaterialTheme.colorScheme.primary,
                        fontWeight = FontWeight.SemiBold
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(10.dp))

        // Video / Short Preview Header
        val previewThumb = analysis?.thumbnailPreviewUrl?.ifBlank { video.thumbnailUrl } ?: video.thumbnailUrl
        val isShortPreview = analysis?.isShort ?: video.isShort
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(16.dp))
                .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f))
                .padding(10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = if (isShortPreview) {
                    Modifier
                        .width(46.dp)
                        .aspectRatio(9f / 16f)
                        .clip(RoundedCornerShape(10.dp))
                        .background(Color.Black)
                } else {
                    Modifier
                        .width(102.dp)
                        .aspectRatio(16f / 9f)
                        .clip(RoundedCornerShape(10.dp))
                        .background(Color.Black)
                }
            ) {
                AsyncImage(
                    model = previewThumb,
                    contentDescription = video.title,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize()
                )
                if (isShortPreview) {
                    Image(
                        painter = painterResource(id = R.drawable.ic_shorts_orange),
                        contentDescription = "Shorts",
                        modifier = Modifier
                            .align(Alignment.TopStart)
                            .padding(4.dp)
                            .size(16.dp)
                    )
                }
            }

            Spacer(modifier = Modifier.width(12.dp))

            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = analysis?.title?.ifBlank { video.title } ?: video.title,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                    color = glass.textPrimary,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(modifier = Modifier.height(3.dp))
                val metaParts = listOfNotNull(
                    (analysis?.channelName ?: video.channelName).takeIf { it.isNotBlank() },
                    (analysis?.durationText ?: video.durationText).takeIf { it.isNotBlank() }
                )
                if (metaParts.isNotEmpty()) {
                    Text(
                        text = joinWithSmallDots(metaParts),
                        style = MaterialTheme.typography.bodySmall,
                        color = glass.textSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                if (analysis != null) {
                    Spacer(modifier = Modifier.height(4.dp))
                    val capabilitySummary = buildString {
                        if (analysis.isShort) append("Shorts 9:16 • ")
                        append("Maks: ${analysis.maxVideoResolutionLabel}")
                        if (analysis.maxAudioKbps > 0) append(" • ${analysis.maxAudioKbps} Kbps")
                    }
                    Text(
                        text = capabilitySummary,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.primary,
                        fontWeight = FontWeight.Medium,
                        modifier = Modifier.testTag("download_analysis_summary")
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(12.dp))

        when {
            isAnalyzing -> {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(220.dp)
                        .testTag("download_analyzing_indicator"),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center
                ) {
                    CupertinoActivityIndicator(size = 34.dp, color = DownloadYellowAccent)
                    Spacer(modifier = Modifier.height(12.dp))
                    Text(
                        text = "Video analiz edilir...",
                        style = MaterialTheme.typography.titleSmall,
                        color = glass.textPrimary,
                        fontWeight = FontWeight.Medium
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = "Real keyfiyyət, audio bitreti və fayl ölçüləri hesablanır",
                        style = MaterialTheme.typography.bodySmall,
                        color = glass.textSecondary
                    )
                }
            }

            analysisError != null -> {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 24.dp)
                        .testTag("download_analysis_error"),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Icon(
                        imageVector = Icons.Filled.ErrorOutline,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.error,
                        modifier = Modifier.size(36.dp)
                    )
                    Spacer(modifier = Modifier.height(10.dp))
                    Text(
                        text = analysisError,
                        style = MaterialTheme.typography.bodyMedium,
                        color = glass.textPrimary
                    )
                    Spacer(modifier = Modifier.height(12.dp))
                    LiquidGlassButton(
                        onClick = onRetryAnalysis,
                        isAccent = true,
                        modifier = Modifier.testTag("download_retry_analysis")
                    ) {
                        Text("Yenidən yoxla", color = Color.White)
                    }
                }
            }

            analysis != null -> {
                LazyColumn(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f, fill = false)
                        .heightIn(max = 390.dp)
                        .testTag("download_options_list"),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                    contentPadding = PaddingValues(bottom = 12.dp)
                ) {
                    // 1. Musiqi (MP3)
                    if (analysis.audioOptions.isNotEmpty()) {
                        item(key = "header_music") {
                            DownloadSectionHeader(
                                title = "Musiqi",
                                icon = Icons.Filled.MusicNote,
                                tag = "download_section_music"
                            )
                        }
                        items(
                            items = analysis.audioOptions,
                            key = { it.optionId }
                        ) { option ->
                            DownloadOptionRow(
                                option = option,
                                isSelected = option.optionId == selectedOptionId,
                                onClick = { onSelectOption(option) }
                            )
                        }
                    }

                    // 2. Video (MP4)
                    if (analysis.videoOptions.isNotEmpty()) {
                        item(key = "header_video") {
                            DownloadSectionHeader(
                                title = "Video",
                                icon = Icons.Filled.OndemandVideo,
                                tag = "download_section_video"
                            )
                        }
                        items(
                            items = analysis.videoOptions,
                            key = { it.optionId }
                        ) { option ->
                            DownloadOptionRow(
                                option = option,
                                isSelected = option.optionId == selectedOptionId,
                                onClick = { onSelectOption(option) }
                            )
                        }
                    }

                    // 3. Üz qabığı (Thumbnail JPG/PNG)
                    if (analysis.thumbnailOptions.isNotEmpty()) {
                        item(key = "header_thumbnail") {
                            DownloadSectionHeader(
                                title = "Üz qabığı",
                                icon = Icons.Filled.Image,
                                tag = "download_section_thumbnail"
                            )
                        }
                        items(
                            items = analysis.thumbnailOptions,
                            key = { it.optionId }
                        ) { option ->
                            DownloadOptionRow(
                                option = option,
                                isSelected = option.optionId == selectedOptionId,
                                onClick = { onSelectOption(option) }
                            )
                        }
                    }
                }

                Spacer(modifier = Modifier.height(8.dp))

                // Large Yellow "Endir" Action Button
                val buttonLabel = if (selectedOption != null) {
                    "Endir • ${selectedOption.qualityLabel} (${selectedOption.sizeFormatted})"
                } else {
                    "Endir"
                }
                Button(
                    onClick = { selectedOption?.let(onConfirmDownload) },
                    enabled = selectedOption != null,
                    shape = RoundedCornerShape(16.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = DownloadYellowAccent,
                        contentColor = DownloadYellowDarkText,
                        disabledContainerColor = DownloadYellowAccent.copy(alpha = 0.4f),
                        disabledContentColor = DownloadYellowDarkText.copy(alpha = 0.6f)
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(54.dp)
                        .testTag("download_confirm_button")
                ) {
                    Icon(
                        imageVector = Icons.Filled.Download,
                        contentDescription = null,
                        modifier = Modifier.size(20.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = buttonLabel,
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
    }
}

@Composable
private fun DownloadSectionHeader(
    title: String,
    icon: ImageVector,
    tag: String
) {
    val glass = LocalLiquidGlassColors.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 6.dp, bottom = 2.dp)
            .testTag(tag),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = DownloadYellowAccent,
            modifier = Modifier.size(18.dp)
        )
        Spacer(modifier = Modifier.width(8.dp))
        Text(
            text = title,
            style = MaterialTheme.typography.titleSmall,
            fontWeight = FontWeight.Bold,
            color = glass.textPrimary
        )
    }
}

@Composable
private fun DownloadOptionRow(
    option: DownloadOption,
    isSelected: Boolean,
    onClick: () -> Unit
) {
    val glass = LocalLiquidGlassColors.current
    val bgColor = if (isSelected) {
        DownloadYellowAccent.copy(alpha = 0.14f)
    } else {
        MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.42f)
    }
    val borderStroke = if (isSelected) {
        BorderStroke(1.5.dp, DownloadYellowAccent)
    } else {
        BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.22f))
    }

    Surface(
        shape = RoundedCornerShape(14.dp),
        color = bgColor,
        border = borderStroke,
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .semantics { selected = isSelected }
            .clickable(onClick = onClick)
            .testTag("download_option_${option.optionId}")
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            // Yellow Checkmark / Radio Indicator
            if (isSelected) {
                Box(
                    modifier = Modifier
                        .size(22.dp)
                        .clip(CircleShape)
                        .background(DownloadYellowAccent)
                        .testTag("download_option_selected_${option.optionId}"),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Filled.Check,
                        contentDescription = "Seçilmiş",
                        tint = DownloadYellowDarkText,
                        modifier = Modifier.size(14.dp)
                    )
                }
            } else {
                Box(
                    modifier = Modifier
                        .size(22.dp)
                        .clip(CircleShape)
                        .border(1.8.dp, glass.textSecondary.copy(alpha = 0.6f), CircleShape)
                )
            }

            Spacer(modifier = Modifier.width(12.dp))

            Column(modifier = Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = option.qualityLabel,
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = if (isSelected) FontWeight.Bold else FontWeight.SemiBold,
                        color = glass.textPrimary
                    )
                    if (option is DownloadVideoOption && option.tierHeight >= 1080) {
                        Spacer(modifier = Modifier.width(6.dp))
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(6.dp))
                                .background(
                                    if (isSelected) DownloadYellowAccent else MaterialTheme.colorScheme.primary.copy(alpha = 0.16f)
                                )
                                .padding(horizontal = 6.dp, vertical = 1.dp)
                        ) {
                            Text(
                                text = when {
                                    option.tierHeight >= 2160 -> "4K"
                                    option.tierHeight >= 1440 -> "2K"
                                    else -> "HD"
                                },
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.Bold,
                                color = if (isSelected) DownloadYellowDarkText else MaterialTheme.colorScheme.primary
                            )
                        }
                    }
                }
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = option.subtitleLabel,
                    style = MaterialTheme.typography.labelSmall,
                    color = glass.textSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }

            Spacer(modifier = Modifier.width(8.dp))

            Text(
                text = option.sizeFormatted,
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.SemiBold,
                color = if (isSelected) DownloadYellowAccent else glass.textPrimary,
                modifier = Modifier.testTag("download_option_size_${option.optionId}")
            )
        }
    }
}
