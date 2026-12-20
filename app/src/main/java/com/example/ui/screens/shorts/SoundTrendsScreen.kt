package com.example.ui.screens.shorts

import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.BackHandler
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
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.example.R
import com.example.data.api.SoundTrendItem
import com.example.data.model.VideoItem
import com.example.ui.components.CupertinoActivityIndicator
import com.example.ui.icons.filled.GraphicEq
import com.example.ui.icons.filled.LocalFireDepartment
import com.example.ui.icons.filled.Videocam
import com.example.ui.icons.outlined.ErrorOutline
import com.example.ui.theme.CrimsonCoral
import com.example.ui.theme.LocalLiquidGlassColors

/**
 * SoundTrendsScreen ("Trendlər") — Clean YouTube-style Shorts trending sounds & inspiration screen:
 * Top bar (Back, Search, Menu), red Shorts logo + title, "Sizin üçün ilham mənbəyi" vertical Shorts carousel,
 * and sound sections with 1:1 cover, flame "Populyar • Artist • X Shorts", bookmark button, and horizontal sample Shorts.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SoundTrendsScreen(
    state: SoundTrendsUiState,
    onBack: () -> Unit,
    onLoadTrends: (Boolean) -> Unit,
    onSelectSoundForCreation: (SoundTrendItem) -> Unit,
    onDismissCreationSheet: () -> Unit,
    onOpenSampleVideo: (VideoItem, List<VideoItem>) -> Unit,
    modifier: Modifier = Modifier,
    onOpenSearch: () -> Unit = {}
) {
    val context = LocalContext.current
    val glass = LocalLiquidGlassColors.current
    val bgColor = if (glass.isDark) Color(0xFF0B0B0F) else Color(0xFFFFFFFF)
    val cardSurface = if (glass.isDark) Color(0xFF171821) else Color(0xFFF3F4F6)
    val subtleBorder = if (glass.isDark) Color.White.copy(alpha = 0.08f) else Color.Black.copy(alpha = 0.06f)

    var showMoreMenu by remember { mutableStateOf(false) }
    var bookmarkedSoundIds by remember { mutableStateOf<Set<String>>(emptySet()) }

    BackHandler(onBack = onBack)

    LaunchedEffect(Unit) {
        if (!state.hasLoadedOnce && !state.isLoading) {
            onLoadTrends(false)
        }
    }

    val inspirationShorts = remember(state.items) {
        state.items
            .flatMap { it.sampleShorts.ifEmpty { listOfNotNull(it.representativeVideo) } }
            .distinctBy { it.id }
            .take(12)
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(bgColor)
            .statusBarsPadding()
            .navigationBarsPadding()
            .testTag("sound_trends_screen")
    ) {
        // Top navigation bar (Back, Search, More menu)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 6.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            IconButton(
                onClick = onBack,
                modifier = Modifier
                    .minimumInteractiveComponentSize()
                    .testTag("sound_trends_back_button")
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                    contentDescription = "Geri",
                    tint = glass.textPrimary
                )
            }

            Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(
                    onClick = onOpenSearch,
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .testTag("sound_trends_search_button")
                ) {
                    Icon(
                        imageVector = Icons.Filled.Search,
                        contentDescription = "Axtar",
                        tint = glass.textPrimary
                    )
                }

                Box {
                    IconButton(
                        onClick = { showMoreMenu = true },
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("sound_trends_refresh_button")
                    ) {
                        if (state.isRefreshing) {
                            CupertinoActivityIndicator(size = 20.dp, color = glass.textPrimary)
                        } else {
                            Icon(
                                imageVector = Icons.Filled.MoreVert,
                                contentDescription = "Daha çox",
                                tint = glass.textPrimary
                            )
                        }
                    }

                    DropdownMenu(
                        expanded = showMoreMenu,
                        onDismissRequest = { showMoreMenu = false }
                    ) {
                        DropdownMenuItem(
                            text = { Text("Yenilə") },
                            leadingIcon = {
                                Icon(
                                    imageVector = Icons.Filled.Refresh,
                                    contentDescription = null
                                )
                            },
                            onClick = {
                                showMoreMenu = false
                                onLoadTrends(true)
                            }
                        )
                    }
                }
            }
        }

        Box(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth(),
            contentAlignment = Alignment.TopCenter
        ) {
            when {
                state.isLoading && state.items.isEmpty() -> {
                    LazyColumn(
                        modifier = Modifier
                            .fillMaxSize()
                            .widthIn(max = 760.dp)
                            .testTag("sound_trends_skeleton"),
                        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 10.dp),
                        verticalArrangement = Arrangement.spacedBy(20.dp)
                    ) {
                        item(key = "shorts_skel_header") {
                            ShortsBrandHeader(textColor = glass.textPrimary)
                        }
                        items(3) {
                            SoundTrendSectionSkeleton(cardColor = cardSurface)
                        }
                    }
                }

                state.errorMessage != null && state.items.isEmpty() -> {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(24.dp)
                            .testTag("sound_trends_error_card"),
                        contentAlignment = Alignment.Center
                    ) {
                        Surface(
                            color = cardSurface,
                            shape = RoundedCornerShape(22.dp),
                            modifier = Modifier
                                .widthIn(max = 460.dp)
                                .border(1.dp, subtleBorder, RoundedCornerShape(22.dp))
                        ) {
                            Column(
                                modifier = Modifier.padding(22.dp),
                                horizontalAlignment = Alignment.CenterHorizontally
                            ) {
                                Icon(
                                    imageVector = if (state.isQuotaExceeded || state.isMissingApiKey) {
                                        Icons.Outlined.ErrorOutline
                                    } else {
                                        Icons.Filled.GraphicEq
                                    },
                                    contentDescription = null,
                                    tint = CrimsonCoral,
                                    modifier = Modifier.size(36.dp)
                                )
                                Spacer(modifier = Modifier.height(12.dp))
                                Text(
                                    text = if (state.isQuotaExceeded) "API kvotası aşılıb" else "Səs trendləri",
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.Bold,
                                    color = glass.textPrimary
                                )
                                Spacer(modifier = Modifier.height(6.dp))
                                Text(
                                    text = state.errorMessage,
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = glass.textSecondary,
                                    textAlign = TextAlign.Center
                                )
                                Spacer(modifier = Modifier.height(16.dp))
                                Button(
                                    onClick = { onLoadTrends(true) },
                                    colors = ButtonDefaults.buttonColors(
                                        containerColor = CrimsonCoral,
                                        contentColor = Color.White
                                    ),
                                    modifier = Modifier.testTag("sound_trends_retry_button")
                                ) {
                                    Text("Yenidən cəhd et")
                                }
                            }
                        }
                    }
                }

                else -> {
                    LazyColumn(
                        modifier = Modifier
                            .fillMaxSize()
                            .widthIn(max = 760.dp)
                            .testTag("sound_trends_list"),
                        contentPadding = PaddingValues(bottom = 28.dp),
                        verticalArrangement = Arrangement.spacedBy(22.dp)
                    ) {
                        // Bold red Shorts logo + "Shorts" header
                        item(key = "sound_trends_brand_header") {
                            ShortsBrandHeader(
                                textColor = glass.textPrimary,
                                modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp)
                            )
                        }

                        // "Sizin üçün ilham mənbəyi" horizontal vertical-Shorts shelf
                        if (inspirationShorts.isNotEmpty()) {
                            item(key = "sound_trends_inspiration_shelf") {
                                Column(modifier = Modifier.fillMaxWidth()) {
                                    Text(
                                        text = "Sizin üçün ilham mənbəyi",
                                        style = MaterialTheme.typography.titleMedium,
                                        fontSize = 18.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = glass.textPrimary,
                                        modifier = Modifier.padding(horizontal = 16.dp)
                                    )
                                    Spacer(modifier = Modifier.height(12.dp))
                                    LazyRow(
                                        contentPadding = PaddingValues(horizontal = 16.dp),
                                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                                    ) {
                                        items(
                                            items = inspirationShorts,
                                            key = { "insp_${it.id}" }
                                        ) { video ->
                                            SoundTrendVerticalShortCard(
                                                video = video,
                                                onClick = { onOpenSampleVideo(video, inspirationShorts) }
                                            )
                                        }
                                    }
                                }
                            }
                        }

                        // Each trending sound section matching Screenshot 1
                        items(
                            items = state.items,
                            key = { "sound_trend_${it.id}" }
                        ) { item ->
                            val isSaved = bookmarkedSoundIds.contains(item.id)
                            SoundTrendSectionBlock(
                                item = item,
                                isBookmarked = isSaved,
                                onToggleBookmark = {
                                    bookmarkedSoundIds = if (isSaved) {
                                        bookmarkedSoundIds - item.id
                                    } else {
                                        bookmarkedSoundIds + item.id
                                    }
                                    Toast.makeText(
                                        context,
                                        if (!isSaved) "Səs yadda saxlandı" else "Səs siyahıdan çıxarıldı",
                                        Toast.LENGTH_SHORT
                                    ).show()
                                },
                                onOpenSoundSheet = { onSelectSoundForCreation(item) },
                                onOpenSampleVideo = { video ->
                                    val queue = item.sampleShorts.ifEmpty { listOfNotNull(item.representativeVideo) }
                                    onOpenSampleVideo(video, queue)
                                }
                            )
                        }
                    }
                }
            }
        }
    }

    state.selectedSoundForCreation?.let { selectedSound ->
        ModalBottomSheet(
            onDismissRequest = onDismissCreationSheet,
            containerColor = if (glass.isDark) Color(0xFF171822) else Color.White
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp, vertical = 12.dp)
                    .navigationBarsPadding()
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    AsyncImage(
                        model = selectedSound.thumbnailUrl,
                        contentDescription = selectedSound.soundTitle,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier
                            .size(56.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .background(cardSurface)
                    )
                    Spacer(modifier = Modifier.width(12.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = selectedSound.soundTitle,
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            color = glass.textPrimary,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = "${selectedSound.artistName} • ${selectedSound.shortsCountText}",
                            style = MaterialTheme.typography.bodySmall,
                            color = glass.textSecondary
                        )
                    }
                }

                Spacer(modifier = Modifier.height(14.dp))
                Text(
                    text = "Bu səslə çəkilən nümunə videoları izləyə və ya səsi YouTube Shorts studiyasında aça bilərsiniz.",
                    style = MaterialTheme.typography.bodySmall,
                    color = glass.textSecondary
                )

                if (selectedSound.sampleShorts.isNotEmpty()) {
                    Spacer(modifier = Modifier.height(14.dp))
                    selectedSound.sampleShorts.take(3).forEach { sample ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 4.dp)
                                .clip(RoundedCornerShape(14.dp))
                                .background(cardSurface)
                                .clickable {
                                    onDismissCreationSheet()
                                    onOpenSampleVideo(sample, selectedSound.sampleShorts)
                                }
                                .padding(10.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            AsyncImage(
                                model = sample.thumbnailUrl,
                                contentDescription = sample.title,
                                contentScale = ContentScale.Crop,
                                modifier = Modifier
                                    .size(44.dp)
                                    .clip(RoundedCornerShape(8.dp))
                            )
                            Spacer(modifier = Modifier.width(10.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = sample.title,
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = glass.textPrimary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = sample.channelName,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = glass.textSecondary
                                )
                            }
                            Icon(
                                imageVector = Icons.Filled.PlayArrow,
                                contentDescription = "Oynat",
                                tint = glass.textPrimary
                            )
                        }
                    }
                }

                Spacer(modifier = Modifier.height(16.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    val rep = selectedSound.representativeVideo
                    if (rep != null) {
                        OutlinedButton(
                            onClick = {
                                onDismissCreationSheet()
                                onOpenSampleVideo(rep, selectedSound.sampleShorts)
                            },
                            modifier = Modifier.weight(1f)
                        ) {
                            Text("Nümunəni izlə", color = glass.textPrimary)
                        }
                    }
                    Button(
                        onClick = {
                            val targetUri = rep?.let {
                                Uri.parse("https://www.youtube.com/source/${it.id}/shorts")
                            } ?: Uri.parse("https://youtube.com/source/inspire/shorts")
                            runCatching {
                                context.startActivity(Intent(Intent.ACTION_VIEW, targetUri))
                            }
                            onDismissCreationSheet()
                        },
                        colors = ButtonDefaults.buttonColors(
                            containerColor = CrimsonCoral,
                            contentColor = Color.White
                        ),
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Videocam,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Shorts-da aç")
                    }
                }
                Spacer(modifier = Modifier.height(16.dp))
            }
        }
    }
}

@Composable
private fun ShortsBrandHeader(
    textColor: Color,
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Image(
            painter = painterResource(id = R.drawable.ic_shorts_home_logo),
            contentDescription = "Shorts",
            contentScale = ContentScale.Fit,
            modifier = Modifier.size(34.dp)
        )
        Spacer(modifier = Modifier.width(10.dp))
        Text(
            text = "Shorts",
            fontSize = 26.sp,
            fontWeight = FontWeight.ExtraBold,
            color = textColor
        )
    }
}

@Composable
private fun SoundTrendSectionBlock(
    item: SoundTrendItem,
    isBookmarked: Boolean,
    onToggleBookmark: () -> Unit,
    onOpenSoundSheet: () -> Unit,
    onOpenSampleVideo: (VideoItem) -> Unit
) {
    val glass = LocalLiquidGlassColors.current
    val previewVideos = remember(item.sampleShorts, item.representativeVideo) {
        item.sampleShorts.ifEmpty { listOfNotNull(item.representativeVideo) }
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("sound_trend_item_${item.id}")
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clickable(onClick = onOpenSoundSheet)
                .padding(start = 16.dp, end = 6.dp, top = 2.dp, bottom = 10.dp)
                .testTag("sound_trend_header_${item.id}"),
            verticalAlignment = Alignment.CenterVertically
        ) {
            AsyncImage(
                model = item.thumbnailUrl,
                contentDescription = item.soundTitle,
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .size(48.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .background(if (glass.isDark) Color.White.copy(alpha = 0.08f) else Color(0xFFECEEF2))
            )

            Spacer(modifier = Modifier.width(12.dp))

            Column(modifier = Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = item.soundTitle,
                        style = MaterialTheme.typography.titleMedium,
                        fontSize = 17.sp,
                        fontWeight = FontWeight.Bold,
                        color = glass.textPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false)
                    )
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                        contentDescription = null,
                        tint = glass.textPrimary,
                        modifier = Modifier.size(20.dp)
                    )
                }

                Spacer(modifier = Modifier.height(2.dp))

                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        imageVector = Icons.Filled.LocalFireDepartment,
                        contentDescription = null,
                        tint = Color(0xFFEF4444),
                        modifier = Modifier.size(14.dp)
                    )
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(
                        text = buildString {
                            append("Populyar")
                            if (item.artistName.isNotBlank()) {
                                append(" • ")
                                append(item.artistName)
                            }
                            if (item.shortsCountText.isNotBlank()) {
                                append(" • ")
                                append(item.shortsCountText)
                            }
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = glass.textSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            IconButton(
                onClick = onToggleBookmark,
                modifier = Modifier
                    .minimumInteractiveComponentSize()
                    .testTag("sound_trend_use_${item.id}")
            ) {
                Icon(
                    painter = painterResource(
                        id = if (isBookmarked) R.drawable.ic_bookmark_filled
                        else R.drawable.ic_bookmark_outline
                    ),
                    contentDescription = if (isBookmarked) "Səsi saxlamadan çıxar" else "Səsi yadda saxla",
                    tint = if (isBookmarked) CrimsonCoral else glass.textPrimary,
                    modifier = Modifier.size(22.dp)
                )
            }
        }

        if (previewVideos.isNotEmpty()) {
            LazyRow(
                contentPadding = PaddingValues(horizontal = 16.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                items(
                    items = previewVideos,
                    key = { "sound_${item.id}_${it.id}" }
                ) { sample ->
                    SoundTrendVerticalShortCard(
                        video = sample,
                        onClick = { onOpenSampleVideo(sample) }
                    )
                }
            }
        }
    }
}

@Composable
private fun SoundTrendVerticalShortCard(
    video: VideoItem,
    onClick: () -> Unit
) {
    Box(
        modifier = Modifier
            .width(120.dp)
            .height(206.dp)
            .clip(RoundedCornerShape(12.dp))
            .background(Color(0xFF1F2230))
            .clickable(onClick = onClick)
            .testTag("sound_trend_sample_${video.id}")
    ) {
        AsyncImage(
            model = video.thumbnailUrl,
            contentDescription = video.title,
            contentScale = ContentScale.Crop,
            modifier = Modifier.fillMaxSize()
        )
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(48.dp)
                .align(Alignment.BottomCenter)
                .background(
                    Brush.verticalGradient(
                        listOf(Color.Transparent, Color.Black.copy(alpha = 0.55f))
                    )
                )
        )
    }
}

@Composable
private fun SoundTrendSectionSkeleton(cardColor: Color) {
    Column(modifier = Modifier.fillMaxWidth()) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(
                modifier = Modifier
                    .size(48.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .background(cardColor)
            )
            Spacer(modifier = Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth(0.55f)
                        .height(15.dp)
                        .clip(RoundedCornerShape(6.dp))
                        .background(cardColor)
                )
                Spacer(modifier = Modifier.height(6.dp))
                Box(
                    modifier = Modifier
                        .fillMaxWidth(0.75f)
                        .height(12.dp)
                        .clip(RoundedCornerShape(6.dp))
                        .background(cardColor.copy(alpha = 0.7f))
                )
            }
        }
        Spacer(modifier = Modifier.height(12.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            repeat(3) {
                Box(
                    modifier = Modifier
                        .width(120.dp)
                        .height(206.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(cardColor)
                )
            }
        }
    }
}
