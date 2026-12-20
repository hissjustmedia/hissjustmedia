package com.example.ui.screens.you

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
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
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import com.example.ui.icons.automirrored.filled.PlaylistPlay
import androidx.compose.material.icons.filled.Add
import com.example.ui.icons.filled.DeleteOutline
import com.example.ui.icons.filled.History
import com.example.ui.icons.filled.NotificationsOff
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import com.example.ui.icons.filled.Subscriptions
import androidx.compose.material.icons.filled.ThumbUp
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil.compose.AsyncImage
import com.example.data.local.LikedVideoEntity
import com.example.data.local.PlaylistVideoEntity
import com.example.data.local.WatchHistoryEntity
import com.example.data.model.VideoItem
import com.example.ui.components.LiquidGlassBackdrop
import com.example.ui.components.LiquidGlassButton
import com.example.ui.components.LiquidGlassCard
import com.example.ui.components.LiquidGlassFilterChip
import com.example.ui.components.LiquidGlassIconButton

@Composable
fun WatchHistoryScreen(
    onBack: () -> Unit,
    onPlayVideo: (VideoItem) -> Unit,
    viewModel: YouViewModel
) {
    val history by viewModel.watchHistory.collectAsStateWithLifecycle()
    val isSyncing by viewModel.isSyncingHistory.collectAsStateWithLifecycle()
    val disclosure by viewModel.watchHistoryDisclosure.collectAsStateWithLifecycle()
    val statusMessage by viewModel.statusMessage.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val glass = com.example.ui.theme.LocalLiquidGlassColors.current
    var showClearDialog by remember { mutableStateOf(false) }

    BackHandler { onBack() }

    LaunchedEffect(Unit) {
        viewModel.refreshWatchHistoryFromAccount(force = false)
    }

    LaunchedEffect(statusMessage) {
        statusMessage?.let { msg ->
            android.widget.Toast.makeText(context, msg, android.widget.Toast.LENGTH_SHORT).show()
            viewModel.clearStatusMessage()
        }
    }

    LibraryScaffold(
        title = "Tarixçə",
        onBack = onBack,
        screenTestTag = "watch_history_screen",
        trailingAction = {
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(
                    onClick = { viewModel.refreshWatchHistoryFromAccount(force = true) },
                    modifier = Modifier.testTag("history_refresh_button")
                ) {
                    Icon(
                        imageVector = Icons.Filled.Refresh,
                        contentDescription = "Tarixçəni yenilə",
                        tint = glass.textPrimary
                    )
                }
                if (history.isNotEmpty()) {
                    LiquidGlassFilterChip(
                        selected = false,
                        onClick = { showClearDialog = true },
                        modifier = Modifier.testTag("history_clear_all_button"),
                        leadingIcon = {
                            Icon(
                                imageVector = Icons.Filled.DeleteOutline,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.error,
                                modifier = Modifier.size(16.dp)
                            )
                        },
                        label = {
                            Text(
                                text = "Hamısını sil",
                                style = MaterialTheme.typography.labelMedium,
                                color = glass.textPrimary
                            )
                        }
                    )
                }
            }
        }
    ) {
        Column(modifier = Modifier.fillMaxSize()) {
            if (isSyncing) {
                LinearProgressIndicator(
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("history_sync_progress")
                )
            }
            if (disclosure.isNotBlank()) {
                LiquidGlassCard(
                    shape = RoundedCornerShape(16.dp),
                    contentPadding = PaddingValues(12.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 6.dp)
                        .testTag("watch_history_api_notice_banner")
                ) {
                    Text(
                        text = disclosure,
                        style = MaterialTheme.typography.bodySmall,
                        color = glass.textSecondary
                    )
                }
            }
            if (history.isEmpty()) {
                LibraryEmptyState(
                    icon = Icons.Filled.History,
                    title = if (isSyncing) "Tarixçə yoxlanılır..." else "İzləmə tarixçəsi boşdur",
                    body = "İzlədiyiniz videolar və Shorts kliplər cihazdakı aktiv hesab profilinizdə burada toplanacaq."
                )
            } else {
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    items(history, key = { "${it.accountId}_${it.videoId}" }) { item ->
                        LibraryVideoRowCard(
                            title = item.title,
                            channelName = item.channelName,
                            thumbnailUrl = item.thumbnailUrl,
                            durationText = item.durationText,
                            onPlay = { onPlayVideo(item.toVideoItem()) },
                            onRemove = { viewModel.removeHistoryItem(item.videoId) },
                            removeContentDescription = "Tarixçədən sil",
                            testTag = "history_item_${item.videoId}"
                        )
                    }
                }
            }
        }
    }

    if (showClearDialog) {
        AlertDialog(
            onDismissRequest = { showClearDialog = false },
            title = { Text("Tarixçəni təmizlə") },
            text = { Text("Bu cihazdakı aktiv profilin izləmə tarixçəsi silinəcək. Davam etmək istəyirsiniz?") },
            confirmButton = {
                TextButton(
                    onClick = {
                        showClearDialog = false
                        viewModel.clearHistory()
                    }
                ) {
                    Text("Təmizlə", color = MaterialTheme.colorScheme.error)
                }
            },
            dismissButton = {
                TextButton(onClick = { showClearDialog = false }) {
                    Text("Ləğv et")
                }
            }
        )
    }
}

@Composable
fun LikedVideosScreen(
    onBack: () -> Unit,
    onPlayVideo: (VideoItem) -> Unit,
    viewModel: YouViewModel
) {
    val liked by viewModel.likedVideos.collectAsStateWithLifecycle()
    val isSyncing by viewModel.isSyncingLikes.collectAsStateWithLifecycle()
    val syncError by viewModel.likesSyncError.collectAsStateWithLifecycle()
    val statusMessage by viewModel.statusMessage.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val glass = com.example.ui.theme.LocalLiquidGlassColors.current

    BackHandler { onBack() }

    LaunchedEffect(Unit) {
        viewModel.refreshLikedVideosFromAccount(force = false)
    }

    LaunchedEffect(statusMessage) {
        statusMessage?.let { msg ->
            android.widget.Toast.makeText(context, msg, android.widget.Toast.LENGTH_SHORT).show()
            viewModel.clearStatusMessage()
        }
    }

    LibraryScaffold(
        title = "Bəyəndiyim videolar",
        onBack = onBack,
        screenTestTag = "liked_videos_screen",
        trailingAction = {
            IconButton(
                onClick = { viewModel.refreshLikedVideosFromAccount(force = true) },
                modifier = Modifier.testTag("liked_videos_refresh_button")
            ) {
                Icon(
                    imageVector = Icons.Filled.Refresh,
                    contentDescription = "Bəyənilən videoları yenilə",
                    tint = glass.textPrimary
                )
            }
        }
    ) {
        Column(modifier = Modifier.fillMaxSize()) {
            if (isSyncing) {
                LinearProgressIndicator(
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("liked_videos_sync_progress")
                )
            }
            if (!isSyncing && !syncError.isNullOrBlank()) {
                LiquidGlassCard(
                    shape = RoundedCornerShape(16.dp),
                    contentPadding = PaddingValues(12.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 6.dp)
                        .testTag("liked_videos_sync_error_banner")
                ) {
                    Text(
                        text = syncError.orEmpty(),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error
                    )
                }
            }
            if (liked.isEmpty()) {
                LibraryEmptyState(
                    icon = Icons.Filled.ThumbUp,
                    title = if (isSyncing) "Bəyənilən videolar yüklənir..." else "Bəyəndiyiniz video yoxdur",
                    body = "Videolara və Shorts kliplərə bəyənmə verdikdə YouTube hesabınızla sinxronlaşdırılaraq burada göstəriləcək."
                )
            } else {
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    items(liked, key = { "${it.accountId}_${it.videoId}" }) { item ->
                        LibraryVideoRowCard(
                            title = item.title,
                            channelName = item.channelName,
                            thumbnailUrl = item.thumbnailUrl,
                            durationText = item.durationText,
                            onPlay = { onPlayVideo(item.toVideoItem()) },
                            onRemove = { viewModel.unlikeVideo(item.videoId) },
                            removeContentDescription = "Bəyənməni ləğv et",
                            testTag = "liked_item_${item.videoId}"
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun UserPlaylistsScreen(
    onBack: () -> Unit,
    onPlayVideo: (VideoItem) -> Unit,
    onOpenRemotePlaylist: (String) -> Unit,
    viewModel: YouViewModel
) {
    val userPlaylists by viewModel.userPlaylists.collectAsStateWithLifecycle()
    val savedPlaylists by viewModel.savedPlaylists.collectAsStateWithLifecycle()
    val isSyncing by viewModel.isSyncingPlaylists.collectAsStateWithLifecycle()
    val syncError by viewModel.playlistsSyncError.collectAsStateWithLifecycle()
    val statusMessage by viewModel.statusMessage.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val glass = com.example.ui.theme.LocalLiquidGlassColors.current
    var selectedPlaylistId by remember { mutableStateOf<Long?>(null) }
    var showCreateDialog by remember { mutableStateOf(false) }
    var newPlaylistName by remember { mutableStateOf("") }

    BackHandler {
        when {
            showCreateDialog -> showCreateDialog = false
            selectedPlaylistId != null -> selectedPlaylistId = null
            else -> onBack()
        }
    }

    LaunchedEffect(Unit) {
        viewModel.refreshUserPlaylistsFromAccount(force = false)
    }

    LaunchedEffect(statusMessage) {
        statusMessage?.let { msg ->
            android.widget.Toast.makeText(context, msg, android.widget.Toast.LENGTH_SHORT).show()
            viewModel.clearStatusMessage()
        }
    }

    val selectedPlaylist = remember(userPlaylists, selectedPlaylistId) {
        userPlaylists.firstOrNull { it.id == selectedPlaylistId }
    }

    if (selectedPlaylist != null) {
        val videos by viewModel.observePlaylistVideos(selectedPlaylist.id)
            .collectAsStateWithLifecycle(initialValue = emptyList())

        LaunchedEffect(selectedPlaylist.id, selectedPlaylist.remotePlaylistId) {
            viewModel.refreshPlaylistVideosFromAccount(selectedPlaylist)
        }

        LibraryScaffold(
            title = selectedPlaylist.name,
            onBack = { selectedPlaylistId = null },
            screenTestTag = "playlist_detail_local_screen",
            trailingAction = {
                if (!selectedPlaylist.remotePlaylistId.isNullOrBlank()) {
                    IconButton(
                        onClick = { viewModel.refreshPlaylistVideosFromAccount(selectedPlaylist) },
                        modifier = Modifier.testTag("playlist_videos_refresh_button")
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Refresh,
                            contentDescription = "Pleylisti yenilə",
                            tint = glass.textPrimary
                        )
                    }
                }
            }
        ) {
            Column(modifier = Modifier.fillMaxSize()) {
                if (isSyncing) {
                    LinearProgressIndicator(
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("playlist_videos_sync_progress")
                    )
                }
                if (videos.isEmpty()) {
                    LibraryEmptyState(
                        icon = Icons.AutoMirrored.Filled.PlaylistPlay,
                        title = if (isSyncing) "Pleylist videoları yüklənir..." else "Bu pleylist boşdur",
                        body = "Videoları izləyərkən \"Pleylistə saxla\" düyməsi ilə bura əlavə edə bilərsiniz."
                    )
                } else {
                    LazyColumn(
                        modifier = Modifier.fillMaxSize(),
                        contentPadding = PaddingValues(16.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        items(videos, key = { "${it.playlistId}_${it.videoId}" }) { item ->
                            LibraryVideoRowCard(
                                title = item.title,
                                channelName = item.channelName,
                                thumbnailUrl = item.thumbnailUrl,
                                durationText = item.durationText,
                                onPlay = { onPlayVideo(item.toVideoItem()) },
                                onRemove = { viewModel.removeVideoFromPlaylist(selectedPlaylist.id, item.videoId) },
                                removeContentDescription = "Pleylistdən çıxar",
                                testTag = "playlist_video_${item.videoId}"
                            )
                        }
                    }
                }
            }
        }
        return
    }

    Box(modifier = Modifier.fillMaxSize()) {
    LibraryScaffold(
        title = "Pleylistlər",
        onBack = onBack,
        screenTestTag = "user_playlists_screen",
        trailingAction = {
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(
                    onClick = { viewModel.refreshUserPlaylistsFromAccount(force = true) },
                    modifier = Modifier.testTag("playlists_refresh_button")
                ) {
                    Icon(
                        imageVector = Icons.Filled.Refresh,
                        contentDescription = "Pleylistləri yenilə",
                        tint = glass.textPrimary
                    )
                }
                LiquidGlassFilterChip(
                    selected = true,
                    onClick = { showCreateDialog = true },
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .testTag("create_playlist_button"),
                    leadingIcon = {
                        Icon(
                            imageVector = Icons.Filled.Add,
                            contentDescription = null,
                            tint = Color.White,
                            modifier = Modifier.size(16.dp)
                        )
                    },
                    label = {
                        Text(
                            text = "Yeni",
                            style = MaterialTheme.typography.labelMedium,
                            color = Color.White,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                )
            }
        }
    ) {
        Column(modifier = Modifier.fillMaxSize()) {
            if (isSyncing) {
                LinearProgressIndicator(
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("playlists_sync_progress")
                )
            }
            if (!isSyncing && !syncError.isNullOrBlank()) {
                LiquidGlassCard(
                    shape = RoundedCornerShape(16.dp),
                    contentPadding = PaddingValues(12.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 6.dp)
                        .testTag("playlists_sync_error_banner")
                ) {
                    Text(
                        text = syncError.orEmpty(),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error
                    )
                }
            }
            if (userPlaylists.isEmpty() && savedPlaylists.isEmpty()) {
                LibraryEmptyState(
                    icon = Icons.AutoMirrored.Filled.PlaylistPlay,
                    title = if (isSyncing) "Pleylistlər yüklənir..." else "Pleylist tapılmadı",
                    body = "Yeni pleylist yaradın və ya YouTube pleylistlərini yadda saxlayın."
                )
            } else {
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    if (userPlaylists.isNotEmpty()) {
                        item(key = "header_user_playlists") {
                            Text(
                                text = "Şəxsi pleylistlərim",
                                style = MaterialTheme.typography.titleSmall,
                                color = glass.textSecondary,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                        items(userPlaylists, key = { "user_pl_${it.id}" }) { playlist ->
                            LiquidGlassCard(
                                onClick = { selectedPlaylistId = playlist.id },
                                shape = RoundedCornerShape(20.dp),
                                contentPadding = PaddingValues(14.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("user_playlist_card_${playlist.id}")
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(44.dp)
                                            .clip(RoundedCornerShape(12.dp))
                                            .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.14f)),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Icon(
                                            imageVector = Icons.AutoMirrored.Filled.PlaylistPlay,
                                            contentDescription = null,
                                            tint = MaterialTheme.colorScheme.primary
                                        )
                                    }
                                    Spacer(modifier = Modifier.width(12.dp))
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = playlist.name,
                                            style = MaterialTheme.typography.titleMedium,
                                            color = glass.textPrimary,
                                            fontWeight = FontWeight.SemiBold,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        val subLabel = when {
                                            playlist.videoCount > 0 -> "${playlist.videoCount} video • YouTube hesabında"
                                            !playlist.remotePlaylistId.isNullOrBlank() -> "YouTube pleylisti • Videolar üçün toxunun"
                                            else -> "Videoları görmək üçün toxunun"
                                        }
                                        Text(
                                            text = subLabel,
                                            style = MaterialTheme.typography.bodySmall,
                                            color = glass.textSecondary
                                        )
                                    }
                                    if (!playlist.isWatchLater && playlist.remotePlaylistId != "WL") {
                                        IconButton(onClick = { viewModel.deletePlaylist(playlist.id) }) {
                                            Icon(
                                                imageVector = Icons.Filled.DeleteOutline,
                                                contentDescription = "Pleylisti sil",
                                                tint = glass.textSecondary
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }

                    if (savedPlaylists.isNotEmpty()) {
                        item(key = "header_saved_playlists") {
                            Text(
                                text = "Yadda saxlanılan YouTube pleylistləri",
                                style = MaterialTheme.typography.titleSmall,
                                color = glass.textSecondary,
                                fontWeight = FontWeight.SemiBold,
                                modifier = Modifier.padding(top = 6.dp)
                            )
                        }
                        items(savedPlaylists, key = { "saved_pl_${it.playlistId}" }) { saved ->
                            LiquidGlassCard(
                                onClick = { onOpenRemotePlaylist(saved.url) },
                                shape = RoundedCornerShape(20.dp),
                                contentPadding = PaddingValues(12.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("saved_playlist_card_${saved.playlistId}")
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    AsyncImage(
                                        model = saved.thumbnailUrl,
                                        contentDescription = saved.title,
                                        contentScale = ContentScale.Crop,
                                        modifier = Modifier
                                            .width(88.dp)
                                            .aspectRatio(16f / 9f)
                                            .clip(RoundedCornerShape(10.dp))
                                            .background(Color.Black.copy(alpha = 0.25f))
                                    )
                                    Spacer(modifier = Modifier.width(12.dp))
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = saved.title,
                                            style = MaterialTheme.typography.titleSmall,
                                            color = glass.textPrimary,
                                            fontWeight = FontWeight.SemiBold,
                                            maxLines = 2,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        Text(
                                            text = "${saved.uploaderName} • ${saved.streamCount} video",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = glass.textSecondary,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                    IconButton(onClick = { viewModel.unsaveRemotePlaylist(saved.playlistId) }) {
                                        Icon(
                                            imageVector = Icons.Filled.DeleteOutline,
                                            contentDescription = "Yaddaşdan çıxar",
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

    if (showCreateDialog) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Black.copy(alpha = 0.55f))
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClick = { showCreateDialog = false }
                )
                .padding(24.dp),
            contentAlignment = Alignment.Center
        ) {
            LiquidGlassCard(
                shape = RoundedCornerShape(26.dp),
                elevated = true,
                contentPadding = PaddingValues(20.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        onClick = {}
                    )
                    .testTag("create_playlist_dialog")
            ) {
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    Text(
                        text = "Yeni pleylist",
                        style = MaterialTheme.typography.titleLarge,
                        color = glass.textPrimary,
                        fontWeight = FontWeight.Bold
                    )
                    OutlinedTextField(
                        value = newPlaylistName,
                        onValueChange = { newPlaylistName = it },
                        label = { Text("Pleylist adı") },
                        singleLine = true,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("new_playlist_name_input")
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        LiquidGlassButton(
                            onClick = { showCreateDialog = false },
                            modifier = Modifier.weight(1f)
                        ) {
                            Box(
                                modifier = Modifier.fillMaxWidth(),
                                contentAlignment = Alignment.Center
                            ) {
                                Text("Ləğv et", color = glass.textPrimary)
                            }
                        }
                        LiquidGlassButton(
                            onClick = {
                                viewModel.createPlaylist(newPlaylistName)
                                newPlaylistName = ""
                                showCreateDialog = false
                            },
                            isAccent = true,
                            enabled = newPlaylistName.trim().isNotEmpty(),
                            modifier = Modifier
                                .weight(1f)
                                .testTag("confirm_create_playlist_button")
                        ) {
                            Box(
                                modifier = Modifier.fillMaxWidth(),
                                contentAlignment = Alignment.Center
                            ) {
                                Text("Yarat", color = Color.White, fontWeight = FontWeight.SemiBold)
                            }
                        }
                    }
                }
            }
        }
    }
    }
}

@Composable
fun SubscriptionsScreen(
    onBack: () -> Unit,
    onOpenChannel: (String) -> Unit,
    viewModel: YouViewModel,
    onOpenSearch: () -> Unit = {},
    onOpenGoogleLogin: (Boolean) -> Unit = {}
) {
    YouSubscriptionsContent(
        showBackButton = true,
        bottomContentPadding = 0.dp,
        onBack = onBack,
        onOpenChannel = onOpenChannel,
        onOpenSearch = onOpenSearch,
        onOpenGoogleLogin = onOpenGoogleLogin,
        viewModel = viewModel
    )
}

@Composable
private fun LibraryScaffold(
    title: String,
    onBack: () -> Unit,
    screenTestTag: String,
    trailingAction: @Composable () -> Unit = {},
    content: @Composable () -> Unit
) {
    val glass = com.example.ui.theme.LocalLiquidGlassColors.current
    val strings = com.example.ui.theme.LocalAppStrings.current

    LiquidGlassBackdrop(
        modifier = Modifier
            .fillMaxSize()
            .testTag(screenTestTag)
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding()
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                LiquidGlassIconButton(
                    onClick = onBack,
                    modifier = Modifier.testTag("${screenTestTag}_back_button")
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                        contentDescription = strings.back,
                        tint = glass.textPrimary
                    )
                }
                Spacer(modifier = Modifier.width(12.dp))
                Text(
                    text = title,
                    style = MaterialTheme.typography.headlineSmall,
                    color = glass.textPrimary,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
                trailingAction()
            }
            Box(modifier = Modifier.fillMaxSize()) {
                content()
            }
        }
    }
}

@Composable
private fun LibraryVideoRowCard(
    title: String,
    channelName: String,
    thumbnailUrl: String,
    durationText: String,
    onPlay: () -> Unit,
    onRemove: () -> Unit,
    removeContentDescription: String,
    testTag: String
) {
    val glass = com.example.ui.theme.LocalLiquidGlassColors.current
    LiquidGlassCard(
        onClick = onPlay,
        shape = RoundedCornerShape(20.dp),
        contentPadding = PaddingValues(10.dp),
        modifier = Modifier
            .fillMaxWidth()
            .testTag(testTag)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .width(124.dp)
                    .aspectRatio(16f / 9f)
                    .clip(RoundedCornerShape(12.dp))
                    .background(Color.Black.copy(alpha = 0.28f))
            ) {
                AsyncImage(
                    model = thumbnailUrl,
                    contentDescription = title,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize()
                )
                Box(
                    modifier = Modifier
                        .align(Alignment.Center)
                        .size(28.dp)
                        .clip(CircleShape)
                        .background(Color.Black.copy(alpha = 0.45f)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Filled.PlayArrow,
                        contentDescription = null,
                        tint = Color.White,
                        modifier = Modifier.size(18.dp)
                    )
                }
                if (durationText.isNotBlank()) {
                    Box(
                        modifier = Modifier
                            .align(Alignment.BottomEnd)
                            .padding(5.dp)
                            .clip(RoundedCornerShape(5.dp))
                            .background(Color.Black.copy(alpha = 0.78f))
                            .padding(horizontal = 5.dp, vertical = 1.dp)
                    ) {
                        Text(
                            text = durationText,
                            color = Color.White,
                            fontSize = 10.sp,
                            style = MaterialTheme.typography.labelSmall
                        )
                    }
                }
            }
            Spacer(modifier = Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleSmall,
                    color = glass.textPrimary,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
                if (channelName.isNotBlank()) {
                    Spacer(modifier = Modifier.height(3.dp))
                    Text(
                        text = channelName,
                        style = MaterialTheme.typography.bodySmall,
                        color = glass.textSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
            IconButton(onClick = onRemove) {
                Icon(
                    imageVector = Icons.Filled.DeleteOutline,
                    contentDescription = removeContentDescription,
                    tint = glass.textSecondary
                )
            }
        }
    }
}

@Composable
private fun LibraryEmptyState(
    icon: ImageVector,
    title: String,
    body: String
) {
    val glass = com.example.ui.theme.LocalLiquidGlassColors.current
    Box(
        modifier = Modifier
            .fillMaxSize()
            .padding(24.dp),
        contentAlignment = Alignment.Center
    ) {
        LiquidGlassCard(
            shape = RoundedCornerShape(26.dp),
            elevated = true,
            contentPadding = PaddingValues(24.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier.fillMaxWidth(),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(44.dp)
                )
                Spacer(modifier = Modifier.height(12.dp))
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleMedium,
                    color = glass.textPrimary,
                    fontWeight = FontWeight.Bold,
                    textAlign = TextAlign.Center
                )
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    text = body,
                    style = MaterialTheme.typography.bodyMedium,
                    color = glass.textSecondary,
                    textAlign = TextAlign.Center
                )
            }
        }
    }
}

fun WatchHistoryEntity.toVideoItem(): VideoItem = VideoItem(
    id = videoId,
    url = url.ifBlank { "https://www.youtube.com/watch?v=$videoId" },
    title = title,
    channelName = channelName,
    channelUrl = "",
    channelAvatarUrl = "",
    thumbnailUrl = thumbnailUrl,
    viewCount = -1L,
    viewCountText = "",
    uploadDateText = "",
    durationSeconds = 0L,
    durationText = durationText,
    isShort = url.contains("/shorts/")
)

fun LikedVideoEntity.toVideoItem(): VideoItem = VideoItem(
    id = videoId,
    url = url.ifBlank { "https://www.youtube.com/watch?v=$videoId" },
    title = title,
    channelName = channelName,
    channelUrl = "",
    channelAvatarUrl = "",
    thumbnailUrl = thumbnailUrl,
    viewCount = -1L,
    viewCountText = "",
    uploadDateText = "",
    durationSeconds = 0L,
    durationText = durationText,
    isShort = url.contains("/shorts/")
)

fun PlaylistVideoEntity.toVideoItem(): VideoItem = VideoItem(
    id = videoId,
    url = url.ifBlank { "https://www.youtube.com/watch?v=$videoId" },
    title = title,
    channelName = channelName,
    channelUrl = "",
    channelAvatarUrl = "",
    thumbnailUrl = thumbnailUrl,
    viewCount = -1L,
    viewCountText = "",
    uploadDateText = "",
    durationSeconds = 0L,
    durationText = durationText,
    isShort = url.contains("/shorts/")
)
