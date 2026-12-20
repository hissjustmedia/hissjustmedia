package com.example.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.graphics.Color
import androidx.compose.material.icons.Icons
import com.example.ui.icons.automirrored.filled.QueueMusic
import com.example.ui.icons.automirrored.filled.VolumeOff
import com.example.ui.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.Add
import com.example.ui.icons.filled.Autorenew
import com.example.ui.icons.filled.CheckBox
import com.example.ui.icons.filled.CheckBoxOutlineBlank
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.CheckCircle
import com.example.ui.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.Close
import com.example.ui.icons.filled.ClosedCaption
import com.example.ui.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Favorite
import com.example.ui.icons.filled.HighQuality
import com.example.ui.icons.filled.PushPin
import androidx.compose.material.icons.filled.Send
import com.example.ui.icons.filled.Speed
import androidx.compose.material.icons.filled.ThumbUp
import com.example.ui.icons.filled.WatchLater
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.example.data.local.UserPlaylistEntity
import com.example.data.model.CommentModel
import com.example.data.model.SubtitleTrackOption
import com.example.data.model.VideoItem
import com.example.data.model.VideoStreamOption
import com.example.ui.player.formatSpeedShort
import com.example.ui.theme.CrimsonCoral
import com.example.ui.theme.LocalLiquidGlassColors
import kotlin.math.roundToInt


@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PlaylistPickerSheet(
    video: VideoItem,
    playlists: List<UserPlaylistEntity>,
    onAddToPlaylist: (Long, VideoItem) -> Unit,
    onCreatePlaylistAndAdd: (String, VideoItem) -> Unit,
    onDismiss: () -> Unit,
    memberPlaylistIds: Set<Long> = emptySet(),
    isSyncing: Boolean = false,
    isSignedIn: Boolean = true,
    onTogglePlaylist: ((UserPlaylistEntity, Boolean) -> Unit)? = null
) {
    val glass = LocalLiquidGlassColors.current
    var newName by remember { mutableStateOf("") }
    val sortedPlaylists = remember(playlists) {
        playlists.sortedWith(
            compareByDescending<UserPlaylistEntity> { it.isWatchLater || it.remotePlaylistId == "WL" }
                .thenByDescending { it.createdAt }
        )
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        containerColor = MaterialTheme.colorScheme.surface
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp, vertical = 8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = "Yadda saxla",
                    style = MaterialTheme.typography.headlineSmall,
                    color = glass.textPrimary
                )
                TextButton(
                    onClick = onDismiss,
                    modifier = Modifier.testTag("playlist_picker_done_button")
                ) {
                    Text("Hazır")
                }
            }

            if (isSyncing) {
                Spacer(modifier = Modifier.height(6.dp))
                LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
            }

            if (!isSignedIn) {
                Spacer(modifier = Modifier.height(8.dp))
                Text(
                    text = "YouTube hesabınızdakı «Sonra bax» və pleylistlərlə sinxronizasiya üçün «Siz» bölməsindən Google hesabı ilə daxil olun.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.error
                )
            }

            Spacer(modifier = Modifier.height(12.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                OutlinedTextField(
                    value = newName,
                    onValueChange = { newName = it },
                    placeholder = { Text("Yeni pleylist adı") },
                    singleLine = true,
                    modifier = Modifier
                        .weight(1f)
                        .testTag("new_playlist_input")
                )
                Spacer(modifier = Modifier.width(8.dp))
                LiquidGlassButton(
                    onClick = {
                        if (newName.isNotBlank()) {
                            onCreatePlaylistAndAdd(newName, video)
                            newName = ""
                        }
                    },
                    isAccent = true,
                    modifier = Modifier.testTag("create_playlist_button")
                ) {
                    Icon(Icons.Filled.Add, contentDescription = null, tint = MaterialTheme.colorScheme.onPrimary)
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("Yarat", color = MaterialTheme.colorScheme.onPrimary)
                }
            }

            Spacer(modifier = Modifier.height(16.dp))

            if (sortedPlaylists.isEmpty()) {
                Text(
                    text = if (isSyncing) {
                        "«Sonra bax» və pleylistlər yüklənir..."
                    } else {
                        "Pleylist tapılmadı. Yuxarıda yeni pleylist yaradın."
                    },
                    style = MaterialTheme.typography.bodyMedium,
                    color = glass.textSecondary,
                    modifier = Modifier.padding(bottom = 24.dp)
                )
            } else {
                LazyColumn(
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                    contentPadding = PaddingValues(bottom = 24.dp),
                    modifier = Modifier.heightIn(max = 320.dp)
                ) {
                    items(sortedPlaylists, key = { it.id }) { pl ->
                        val isSavedHere = memberPlaylistIds.contains(pl.id)
                        val isWatchLater = pl.isWatchLater || pl.remotePlaylistId == "WL"
                        LiquidGlassCard(
                            onClick = {
                                if (onTogglePlaylist != null) {
                                    onTogglePlaylist(pl, !isSavedHere)
                                } else {
                                    onAddToPlaylist(pl.id, video)
                                    onDismiss()
                                }
                            },
                            elevated = isSavedHere,
                            shape = RoundedCornerShape(16.dp),
                            contentPadding = PaddingValues(horizontal = 14.dp, vertical = 12.dp),
                            modifier = Modifier.testTag("playlist_option_${pl.id}")
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                if (isWatchLater) {
                                    Icon(
                                        imageVector = Icons.Filled.WatchLater,
                                        contentDescription = "Sonra bax",
                                        tint = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.size(22.dp)
                                    )
                                } else {
                                    Icon(
                                        painter = painterResource(
                                            id = if (isSavedHere) com.example.R.drawable.ic_bookmark_filled
                                            else com.example.R.drawable.ic_bookmark_outline
                                        ),
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.size(20.dp)
                                    )
                                }
                                Spacer(modifier = Modifier.width(12.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = if (isWatchLater && pl.name.isBlank()) "Sonra bax" else pl.name,
                                        style = MaterialTheme.typography.titleMedium,
                                        color = glass.textPrimary,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    if (isWatchLater) {
                                        Text(
                                            text = "Watch Later",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = glass.textSecondary
                                        )
                                    }
                                }
                                Icon(
                                    imageVector = if (isSavedHere) Icons.Filled.CheckBox else Icons.Filled.CheckBoxOutlineBlank,
                                    contentDescription = if (isSavedHere) "Pleylistdən sil" else "Pleylistə əlavə et",
                                    tint = if (isSavedHere) MaterialTheme.colorScheme.primary else glass.textSecondary,
                                    modifier = Modifier.size(22.dp)
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun QualityPickerSheet(
    options: List<VideoStreamOption>,
    activeLabel: String,
    onSelect: (VideoStreamOption) -> Unit,
    onDismiss: () -> Unit
) {
    val glass = LocalLiquidGlassColors.current
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        containerColor = MaterialTheme.colorScheme.surface
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp, vertical = 8.dp)
        ) {
            Text(
                text = "Video keyfiyyəti",
                style = MaterialTheme.typography.headlineSmall,
                color = glass.textPrimary
            )
            Spacer(modifier = Modifier.height(12.dp))

            if (options.isEmpty()) {
                Text(
                    text = "Bu video üçün əlavə keyfiyyət variantı mövcud deyil.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = glass.textSecondary,
                    modifier = Modifier.padding(bottom = 24.dp)
                )
            } else {
                LazyColumn(
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                    contentPadding = PaddingValues(bottom = 24.dp),
                    modifier = Modifier.heightIn(max = 360.dp)
                ) {
                    items(options, key = { "${it.height}_${it.isVideoOnly}_${it.fps}" }) { option ->
                        val isSelected = option.qualityLabel == activeLabel
                        LiquidGlassCard(
                            onClick = {
                                onSelect(option)
                                onDismiss()
                            },
                            elevated = isSelected,
                            shape = RoundedCornerShape(16.dp),
                            contentPadding = PaddingValues(horizontal = 14.dp, vertical = 12.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Column {
                                    Text(
                                        text = buildString {
                                            append(option.qualityLabel)
                                            if (option.fps > 30) append(" (${option.fps}fps)")
                                        },
                                        style = MaterialTheme.typography.titleMedium,
                                        color = if (isSelected) MaterialTheme.colorScheme.primary else glass.textPrimary
                                    )
                                    Text(
                                        text = joinWithSmallDots(
                                            listOf(
                                                option.formatName,
                                                if (option.isVideoOnly) "Yüksək keyfiyyət (Adaptive)" else "Sürətli (Muxed)"
                                            )
                                        ),
                                        style = MaterialTheme.typography.bodySmall,
                                        color = glass.textSecondary
                                    )
                                }
                                if (isSelected) {
                                    Icon(
                                        imageVector = Icons.Filled.CheckCircle,
                                        contentDescription = "Seçilmiş keyfiyyət",
                                        tint = MaterialTheme.colorScheme.primary
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AiChatBottomSheet(
    messages: List<Pair<String, String>>,
    isLoading: Boolean,
    onSend: (String) -> Unit,
    onDismiss: () -> Unit
) {
    val glass = LocalLiquidGlassColors.current
    var input by remember { mutableStateOf("") }
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        containerColor = MaterialTheme.colorScheme.surface
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp)
                .heightIn(min = 320.dp, max = 560.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        painter = painterResource(id = com.example.R.drawable.ic_ask_ai_star),
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(22.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = "Soruşun (Süni İntellekt)",
                        style = MaterialTheme.typography.titleMedium,
                        color = glass.textPrimary
                    )
                }
                androidx.compose.material3.IconButton(onClick = onDismiss) {
                    Icon(
                        imageVector = androidx.compose.material.icons.Icons.Filled.Close,
                        contentDescription = "Bağla",
                        tint = glass.textPrimary
                    )
                }
            }
            Spacer(modifier = Modifier.height(8.dp))
            HorizontalDivider(color = MaterialTheme.colorScheme.outline)
            Spacer(modifier = Modifier.height(12.dp))

            LazyColumn(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                if (messages.isEmpty()) {
                    item {
                        Text(
                            text = "Bu video haqqında süni intellektdən istədiyiniz sualı verin (məsələn: 'Bu videonu xülasə et' və ya 'Əsas məqamlar nələrdir?').",
                            style = MaterialTheme.typography.bodyMedium,
                            color = glass.textSecondary,
                            modifier = Modifier.padding(vertical = 24.dp)
                        )
                    }
                }
                items(messages) { (sender, text) ->
                    val isUser = sender == "user"
                    Box(
                        modifier = Modifier.fillMaxWidth(),
                        contentAlignment = if (isUser) Alignment.CenterEnd else Alignment.CenterStart
                    ) {
                        androidx.compose.material3.Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = if (isUser) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceVariant,
                            modifier = Modifier.widthIn(max = 300.dp)
                        ) {
                            Text(
                                text = text,
                                style = MaterialTheme.typography.bodyMedium,
                                color = glass.textPrimary,
                                modifier = Modifier.padding(12.dp)
                            )
                        }
                    }
                }
                if (isLoading) {
                    item {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.Start,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            CupertinoActivityIndicator(size = 24.dp)
                            Spacer(modifier = Modifier.width(8.dp))
                            Text("Cavab yazılır...", style = MaterialTheme.typography.bodySmall, color = glass.textSecondary)
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(8.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedTextField(
                    value = input,
                    onValueChange = { input = it },
                    placeholder = { Text("Sualınızı yazın...") },
                    modifier = Modifier.weight(1f),
                    shape = RoundedCornerShape(24.dp),
                    maxLines = 2
                )
                LiquidGlassButton(
                    onClick = {
                        if (input.isNotBlank()) {
                            onSend(input)
                            input = ""
                        }
                    },
                    isAccent = true,
                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp)
                ) {
                    Icon(
                        imageVector = androidx.compose.material.icons.Icons.Filled.Send,
                        contentDescription = "Göndər",
                        tint = Color.White
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PlayerSettingsSheet(
    activeQualityLabel: String,
    activeSubtitle: SubtitleTrackOption?,
    subtitlesAvailableCount: Int,
    playbackSpeed: Float,
    volume: Float,
    autoPlayNext: Boolean,
    onOpenQualityPicker: () -> Unit,
    onOpenSubtitlePicker: () -> Unit,
    onSelectSpeed: (Float) -> Unit,
    onChangeVolume: (Float) -> Unit,
    onToggleAutoPlay: () -> Unit,
    onDismiss: () -> Unit
) {
    val glass = LocalLiquidGlassColors.current
    val speedOptions = remember { listOf(0.25f, 0.5f, 0.75f, 1.0f, 1.25f, 1.5f, 1.75f, 2.0f) }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        containerColor = MaterialTheme.colorScheme.surface
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Text(
                text = "Pleyer parametrləri",
                style = MaterialTheme.typography.headlineSmall,
                color = glass.textPrimary
            )

            // Quality selector (144p–4K)
            LiquidGlassCard(
                onClick = {
                    onDismiss()
                    onOpenQualityPicker()
                },
                shape = RoundedCornerShape(16.dp),
                contentPadding = PaddingValues(horizontal = 14.dp, vertical = 12.dp),
                modifier = Modifier.testTag("settings_quality_row")
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            imageVector = Icons.Filled.HighQuality,
                            contentDescription = "Keyfiyyət",
                            tint = glass.textPrimary
                        )
                        Spacer(modifier = Modifier.width(12.dp))
                        Text("Keyfiyyət", style = MaterialTheme.typography.titleMedium, color = glass.textPrimary)
                    }
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            text = activeQualityLabel,
                            style = MaterialTheme.typography.bodyMedium,
                            color = glass.textSecondary
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                        Icon(
                            imageVector = Icons.Filled.ChevronRight,
                            contentDescription = null,
                            tint = glass.textSecondary
                        )
                    }
                }
            }

            // Subtitles selector
            LiquidGlassCard(
                onClick = {
                    onDismiss()
                    onOpenSubtitlePicker()
                },
                shape = RoundedCornerShape(16.dp),
                contentPadding = PaddingValues(horizontal = 14.dp, vertical = 12.dp),
                modifier = Modifier.testTag("settings_subtitles_row")
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            imageVector = Icons.Filled.ClosedCaption,
                            contentDescription = "Subtitrlər",
                            tint = glass.textPrimary
                        )
                        Spacer(modifier = Modifier.width(12.dp))
                        Text("Subtitrlər", style = MaterialTheme.typography.titleMedium, color = glass.textPrimary)
                    }
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        val subLabel = activeSubtitle?.displayName
                            ?: if (subtitlesAvailableCount > 0) "Söndürülüb" else "Mövcud deyil"
                        Text(
                            text = subLabel,
                            style = MaterialTheme.typography.bodyMedium,
                            color = if (activeSubtitle != null) MaterialTheme.colorScheme.primary else glass.textSecondary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.widthIn(max = 150.dp)
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                        Icon(
                            imageVector = Icons.Filled.ChevronRight,
                            contentDescription = null,
                            tint = glass.textSecondary
                        )
                    }
                }
            }

            // Playback Speed chips
            LiquidGlassCard(
                shape = RoundedCornerShape(16.dp),
                contentPadding = PaddingValues(horizontal = 14.dp, vertical = 12.dp)
            ) {
                Column(modifier = Modifier.fillMaxWidth()) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                imageVector = Icons.Filled.Speed,
                                contentDescription = "Oynatma sürəti",
                                tint = glass.textPrimary
                            )
                            Spacer(modifier = Modifier.width(12.dp))
                            Text("Oynatma sürəti", style = MaterialTheme.typography.titleMedium, color = glass.textPrimary)
                        }
                        Text(
                            text = formatSpeedShort(playbackSpeed),
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                    Spacer(modifier = Modifier.height(10.dp))
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        speedOptions.forEach { spd ->
                            val selected = kotlin.math.abs(playbackSpeed - spd) < 0.01f
                            Surface(
                                shape = RoundedCornerShape(50),
                                color = if (selected) Color(0xFFFF0000) else MaterialTheme.colorScheme.surfaceVariant,
                                modifier = Modifier
                                    .clip(RoundedCornerShape(50))
                                    .clickable { onSelectSpeed(spd) }
                                    .testTag("speed_chip_${spd}")
                            ) {
                                Text(
                                    text = formatSpeedShort(spd),
                                    style = MaterialTheme.typography.labelLarge,
                                    color = if (selected) Color.White else glass.textPrimary,
                                    fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp)
                                )
                            }
                        }
                    }
                }
            }

            // Volume Control
            LiquidGlassCard(
                shape = RoundedCornerShape(16.dp),
                contentPadding = PaddingValues(horizontal = 14.dp, vertical = 10.dp)
            ) {
                Column(modifier = Modifier.fillMaxWidth()) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            IconButton(
                                onClick = { onChangeVolume(if (volume <= 0.01f) 1f else 0f) },
                                modifier = Modifier.size(36.dp)
                            ) {
                                Icon(
                                    imageVector = if (volume <= 0.01f) Icons.AutoMirrored.Filled.VolumeOff
                                    else Icons.AutoMirrored.Filled.VolumeUp,
                                    contentDescription = "Səsi aç/bağla",
                                    tint = glass.textPrimary
                                )
                            }
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Səs səviyyəsi", style = MaterialTheme.typography.titleMedium, color = glass.textPrimary)
                        }
                        Text(
                            text = "${(volume * 100f).roundToInt()}%",
                            style = MaterialTheme.typography.labelLarge,
                            color = glass.textSecondary
                        )
                    }
                    Slider(
                        value = volume,
                        onValueChange = onChangeVolume,
                        colors = SliderDefaults.colors(
                            thumbColor = Color(0xFFFF0000),
                            activeTrackColor = Color(0xFFFF0000),
                            inactiveTrackColor = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.2f)
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("settings_volume_slider")
                    )
                }
            }

            // Autoplay Switch
            LiquidGlassCard(
                onClick = onToggleAutoPlay,
                shape = RoundedCornerShape(16.dp),
                contentPadding = PaddingValues(horizontal = 14.dp, vertical = 10.dp),
                modifier = Modifier.testTag("settings_autoplay_row")
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            imageVector = Icons.Filled.Autorenew,
                            contentDescription = "Avtomatik oynatma",
                            tint = glass.textPrimary
                        )
                        Spacer(modifier = Modifier.width(12.dp))
                        Text("Avtomatik oynatma", style = MaterialTheme.typography.titleMedium, color = glass.textPrimary)
                    }
                    Switch(
                        checked = autoPlayNext,
                        onCheckedChange = { onToggleAutoPlay() }
                    )
                }
            }

            Spacer(modifier = Modifier.height(14.dp))
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SubtitlePickerSheet(
    subtitles: List<SubtitleTrackOption>,
    activeSubtitle: SubtitleTrackOption?,
    onSelect: (SubtitleTrackOption?) -> Unit,
    onDismiss: () -> Unit
) {
    val glass = LocalLiquidGlassColors.current
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        containerColor = MaterialTheme.colorScheme.surface
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp, vertical = 8.dp)
        ) {
            Text(
                text = "Subtitrlər",
                style = MaterialTheme.typography.headlineSmall,
                color = glass.textPrimary
            )
            Spacer(modifier = Modifier.height(12.dp))

            LazyColumn(
                verticalArrangement = Arrangement.spacedBy(8.dp),
                contentPadding = PaddingValues(bottom = 24.dp),
                modifier = Modifier.heightIn(max = 380.dp)
            ) {
                item(key = "sub_off") {
                    val isSelected = activeSubtitle == null
                    LiquidGlassCard(
                        onClick = {
                            onSelect(null)
                            onDismiss()
                        },
                        elevated = isSelected,
                        shape = RoundedCornerShape(16.dp),
                        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 12.dp),
                        modifier = Modifier.testTag("subtitle_off_option")
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                text = "Söndürülüb",
                                style = MaterialTheme.typography.titleMedium,
                                color = if (isSelected) MaterialTheme.colorScheme.primary else glass.textPrimary
                            )
                            if (isSelected) {
                                Icon(
                                    imageVector = Icons.Filled.CheckCircle,
                                    contentDescription = "Seçilib",
                                    tint = MaterialTheme.colorScheme.primary
                                )
                            }
                        }
                    }
                }

                if (subtitles.isEmpty()) {
                    item(key = "sub_empty") {
                        Text(
                            text = "Bu video üçün subtitr mövcud deyil.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = glass.textSecondary,
                            modifier = Modifier.padding(vertical = 14.dp, horizontal = 4.dp)
                        )
                    }
                } else {
                    items(subtitles, key = { it.id }) { sub ->
                        val isSelected = activeSubtitle?.id == sub.id
                        LiquidGlassCard(
                            onClick = {
                                onSelect(sub)
                                onDismiss()
                            },
                            elevated = isSelected,
                            shape = RoundedCornerShape(16.dp),
                            contentPadding = PaddingValues(horizontal = 14.dp, vertical = 12.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = sub.displayName,
                                        style = MaterialTheme.typography.titleMedium,
                                        color = if (isSelected) MaterialTheme.colorScheme.primary else glass.textPrimary
                                    )
                                    Text(
                                        text = sub.languageCode.uppercase(),
                                        style = MaterialTheme.typography.bodySmall,
                                        color = glass.textSecondary
                                    )
                                }
                                if (isSelected) {
                                    Icon(
                                        imageVector = Icons.Filled.CheckCircle,
                                        contentDescription = "Seçilib",
                                        tint = MaterialTheme.colorScheme.primary
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun QueueBottomSheet(
    currentVideo: VideoItem,
    queueItems: List<VideoItem>,
    onPlayVideo: (VideoItem) -> Unit,
    onRemoveFromQueue: (String) -> Unit,
    onSaveToPlaylist: () -> Unit,
    onDismiss: () -> Unit
) {
    val glass = LocalLiquidGlassColors.current
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        containerColor = MaterialTheme.colorScheme.surface
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 18.dp, vertical = 8.dp)
                .heightIn(min = 240.dp, max = 520.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.QueueMusic,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = "Növbə siyahısı",
                        style = MaterialTheme.typography.headlineSmall,
                        color = glass.textPrimary
                    )
                }
                TextButton(
                    onClick = {
                        onDismiss()
                        onSaveToPlaylist()
                    },
                    modifier = Modifier.testTag("queue_save_to_playlist_button")
                ) {
                    Icon(
                        painter = painterResource(id = com.example.R.drawable.ic_bookmark_outline),
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("Playlistə saxla")
                }
            }

            Spacer(modifier = Modifier.height(8.dp))

            // Currently playing item header
            LiquidGlassCard(
                elevated = true,
                shape = RoundedCornerShape(16.dp),
                contentPadding = PaddingValues(10.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    AsyncImage(
                        model = currentVideo.thumbnailUrl,
                        contentDescription = currentVideo.title,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier
                            .width(84.dp)
                            .height(48.dp)
                            .clip(RoundedCornerShape(10.dp))
                            .background(MaterialTheme.colorScheme.surfaceVariant)
                    )
                    Spacer(modifier = Modifier.width(10.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "İndi oynadılır",
                            style = MaterialTheme.typography.labelSmall,
                            color = Color(0xFFFF0000),
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = currentVideo.title,
                            style = MaterialTheme.typography.titleSmall,
                            color = glass.textPrimary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = currentVideo.channelName,
                            style = MaterialTheme.typography.bodySmall,
                            color = glass.textSecondary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(10.dp))
            HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.4f))
            Spacer(modifier = Modifier.height(8.dp))

            if (queueItems.isEmpty()) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(28.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = "Növbədə hələ əlavə video yoxdur.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = glass.textSecondary
                    )
                }
            } else {
                LazyColumn(
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                    contentPadding = PaddingValues(bottom = 24.dp)
                ) {
                    items(queueItems, key = { "q_${it.id}" }) { item ->
                        LiquidGlassCard(
                            onClick = {
                                onPlayVideo(item)
                                onDismiss()
                            },
                            shape = RoundedCornerShape(14.dp),
                            contentPadding = PaddingValues(8.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                AsyncImage(
                                    model = item.thumbnailUrl,
                                    contentDescription = item.title,
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier
                                        .width(80.dp)
                                        .height(46.dp)
                                        .clip(RoundedCornerShape(8.dp))
                                        .background(MaterialTheme.colorScheme.surfaceVariant)
                                )
                                Spacer(modifier = Modifier.width(10.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = item.title,
                                        style = MaterialTheme.typography.labelLarge,
                                        color = glass.textPrimary,
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = item.channelName,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = glass.textSecondary,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                                IconButton(
                                    onClick = { onRemoveFromQueue(item.id) }
                                ) {
                                    Icon(
                                        imageVector = Icons.Filled.DeleteOutline,
                                        contentDescription = "Növbədən çıxar",
                                        tint = glass.textSecondary
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

