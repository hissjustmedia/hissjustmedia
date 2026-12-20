package com.example.ui.screens.detail

import android.content.Intent
import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.outlined.Info
import com.example.ui.icons.outlined.Link
import com.example.ui.icons.outlined.People
import com.example.ui.icons.outlined.VideoLibrary
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.example.YouTubeGoApp
import com.example.data.api.YouTubeDataApiParser
import com.example.data.extractor.CommunityPostInnertubeHelper
import com.example.ui.components.joinWithSmallDots
import com.example.data.extractor.MixInnertubeHelper
import com.example.data.model.AzFormatters
import com.example.data.model.ChannelDetailsData
import com.example.data.model.CommunityPostModel
import com.example.data.model.PlaylistDetailsData
import com.example.data.model.VideoItem
import com.example.data.model.DescriptionParser
import com.example.ui.components.ChannelBadgeIcon
import com.example.ui.components.CupertinoActivityIndicator
import com.example.ui.components.GlassCommunityPostCard
import com.example.ui.components.GlassCompactVideoRow
import com.example.ui.components.LiquidGlassBackdrop
import com.example.ui.components.LiquidGlassButton
import com.example.ui.components.LiquidGlassCard
import com.example.ui.components.LiquidGlassFilterChip
import com.example.ui.components.LiquidGlassIconButton
import com.example.ui.theme.LocalAppStrings
import com.example.ui.theme.LocalLiquidGlassColors
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.firstOrNull
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

import android.widget.Toast
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.heightIn
import com.example.ui.icons.filled.Bookmark
import androidx.compose.material.icons.filled.MoreVert
import com.example.ui.icons.filled.MusicNote
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Search
import com.example.ui.icons.outlined.BookmarkBorder
import com.example.ui.icons.outlined.FileDownload
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.IconButton
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.ui.draw.blur
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.R
import com.example.data.extractor.PlaylistInnertubeHelper
import com.example.data.local.SavedPlaylistEntity
import com.example.ui.components.DownloadBottomSheet

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PlaylistDetailScreen(
    playlistUrl: String,
    onBack: () -> Unit,
    onPlayVideo: (VideoItem) -> Unit,
    onPlayQueue: (VideoItem, List<VideoItem>) -> Unit = { v, _ -> onPlayVideo(v) },
    onOpenChannel: (String) -> Unit = {},
    onOpenSearch: () -> Unit = {},
    onOpenDownloads: () -> Unit = {}
) {
    val context = LocalContext.current
    val app = context.applicationContext as YouTubeGoApp
    val glass = LocalLiquidGlassColors.current
    val strings = LocalAppStrings.current
    val scope = rememberCoroutineScope()
    var data by remember { mutableStateOf<PlaylistDetailsData?>(null) }
    var isLoading by remember { mutableStateOf(true) }
    var isLoadingMore by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    var reloadKey by remember { mutableIntStateOf(0) }
    var downloadTargetVideo by remember { mutableStateOf<VideoItem?>(null) }
    var showMultiTrackDownloadSheet by remember { mutableStateOf(false) }

    val playlistId = remember(playlistUrl) { YouTubeDataApiParser.extractPlaylistId(playlistUrl) }
    val isMix = remember(playlistId) { MixInnertubeHelper.isRealMixPlaylistId(playlistId) }
    val activeAccountId by app.authRepository.activeAccountId.collectAsStateWithLifecycle()
    val isSaved by remember(playlistId, activeAccountId) {
        app.database.savedPlaylistDao().observeIsSaved(playlistId, activeAccountId)
    }.collectAsStateWithLifecycle(initialValue = false)

    BackHandler { onBack() }

    LaunchedEffect(playlistUrl, reloadKey) {
        isLoading = true
        error = null
        val settings = runCatching { app.settingsRepository.settingsFlow.firstOrNull() }.getOrNull()
        val country = settings?.countryCode ?: "AZ"
        val lang = settings?.languageCode ?: "az"

        val primaryResult = if (isMix) {
            app.newPipeRepository.fetchPlaylistDetails(
                playlistUrl = playlistUrl,
                countryCode = country,
                languageCode = lang
            )
        } else {
            val apiRes = app.dataApiRepository.fetchPlaylistDetails(playlistUrl)
            if (apiRes.isSuccess) apiRes
            else app.newPipeRepository.fetchPlaylistDetails(
                playlistUrl = playlistUrl,
                countryCode = country,
                languageCode = lang
            )
        }

        primaryResult
            .onSuccess { baseData ->
                val needsHeaderEnrichment = baseData.uploaderAvatarUrl.isBlank() ||
                    baseData.viewCountText.isBlank() ||
                    (!baseData.isAlbum && PlaylistInnertubeHelper.isAlbumPlaylistId(playlistId))
                val enriched = if (needsHeaderEnrichment && !isMix) {
                    val header = withContext(Dispatchers.IO) {
                        PlaylistInnertubeHelper.fetchHeaderMetadata(
                            playlistId = playlistId,
                            httpClient = app.downloader.streamClient,
                            languageCode = lang,
                            countryCode = country
                        )
                    }
                    val isAlbumResolved = baseData.isAlbum ||
                        (header?.isAlbum == true) ||
                        PlaylistInnertubeHelper.isAlbumPlaylistId(playlistId)
                    val coverResolved = when {
                        isAlbumResolved && !header?.coverThumbnailUrl.isNullOrBlank() ->
                            header!!.coverThumbnailUrl
                        baseData.thumbnailUrl.isNotBlank() -> baseData.thumbnailUrl
                        !header?.coverThumbnailUrl.isNullOrBlank() -> header!!.coverThumbnailUrl
                        else -> baseData.videos.firstOrNull()?.thumbnailUrl.orEmpty()
                    }
                    baseData.copy(
                        title = baseData.title.ifBlank { header?.title.orEmpty() },
                        uploaderName = baseData.uploaderName.ifBlank { header?.uploaderName.orEmpty() },
                        uploaderUrl = baseData.uploaderUrl.ifBlank { header?.uploaderUrl.orEmpty() },
                        uploaderAvatarUrl = baseData.uploaderAvatarUrl
                            .ifBlank { header?.uploaderAvatarUrl.orEmpty() }
                            .ifBlank { baseData.videos.firstOrNull()?.channelAvatarUrl.orEmpty() },
                        thumbnailUrl = coverResolved,
                        viewCountText = baseData.viewCountText.ifBlank { header?.viewCountText.orEmpty() },
                        isAlbum = isAlbumResolved
                    )
                } else {
                    baseData.copy(
                        isAlbum = baseData.isAlbum || PlaylistInnertubeHelper.isAlbumPlaylistId(playlistId),
                        uploaderAvatarUrl = baseData.uploaderAvatarUrl
                            .ifBlank { baseData.videos.firstOrNull()?.channelAvatarUrl.orEmpty() }
                    )
                }
                data = app.dataApiRepository.enrichPlaylistWithOac(enriched)
                isLoading = false
            }
            .onFailure {
                error = it.message ?: strings.playlistLoadError
                isLoading = false
            }
    }

    when {
        isLoading -> {
            LiquidGlassBackdrop(modifier = Modifier.fillMaxSize()) {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .statusBarsPadding()
                        .navigationBarsPadding()
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        LiquidGlassIconButton(onClick = onBack) {
                            Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = strings.back, tint = glass.textPrimary)
                        }
                    }
                    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        CupertinoActivityIndicator(size = 34.dp)
                    }
                }
            }
        }
        error != null -> {
            LiquidGlassBackdrop(modifier = Modifier.fillMaxSize()) {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .statusBarsPadding()
                        .navigationBarsPadding()
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        LiquidGlassIconButton(onClick = onBack) {
                            Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = strings.back, tint = glass.textPrimary)
                        }
                    }
                    Box(Modifier.fillMaxSize().padding(24.dp), contentAlignment = Alignment.Center) {
                        LiquidGlassCard(shape = RoundedCornerShape(22.dp), contentPadding = PaddingValues(20.dp)) {
                            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                Text(error.orEmpty(), color = glass.textPrimary)
                                Spacer(modifier = Modifier.height(12.dp))
                                LiquidGlassButton(onClick = { reloadKey++ }, isAccent = true) {
                                    Text(strings.retry, color = Color.White)
                                }
                            }
                        }
                    }
                }
            }
        }
        data != null -> {
            val pl = data!!
            PlaylistDetailScreenContent(
                playlist = pl,
                isMix = isMix,
                isSaved = isSaved,
                isLoadingMore = isLoadingMore,
                onBack = onBack,
                onSearch = onOpenSearch,
                onRefresh = { reloadKey++ },
                onOpenChannel = { chUrl ->
                    if (chUrl.isNotBlank()) onOpenChannel(chUrl)
                },
                onPlayAll = {
                    val first = pl.videos.firstOrNull()
                    if (first != null) {
                        onPlayQueue(first, pl.videos)
                    }
                },
                onPlayTrack = { video -> onPlayQueue(video, pl.videos) },
                onToggleSave = {
                    scope.launch {
                        val accountId = app.authRepository.currentAccountId()
                        if (isSaved) {
                            app.database.savedPlaylistDao().unsave(playlistId, accountId)
                            Toast.makeText(context, "Yadda saxlananlardan silindi", Toast.LENGTH_SHORT).show()
                        } else {
                            app.database.savedPlaylistDao().save(
                                SavedPlaylistEntity(
                                    playlistId = playlistId,
                                    url = pl.url,
                                    title = pl.title,
                                    uploaderName = pl.uploaderName,
                                    uploaderAvatarUrl = pl.uploaderAvatarUrl,
                                    thumbnailUrl = pl.thumbnailUrl,
                                    streamCount = pl.streamCount.coerceAtLeast(pl.videos.size.toLong()),
                                    viewCountText = pl.viewCountText,
                                    isAlbum = pl.isAlbum,
                                    accountId = accountId
                                )
                            )
                            Toast.makeText(context, "Yadda saxlanıldı", Toast.LENGTH_SHORT).show()
                        }
                    }
                },
                onShare = {
                    val shareUrl = pl.url.ifBlank { "https://www.youtube.com/playlist?list=$playlistId" }
                    val intent = Intent(Intent.ACTION_SEND).apply {
                        type = "text/plain"
                        putExtra(Intent.EXTRA_SUBJECT, pl.title)
                        putExtra(Intent.EXTRA_TEXT, "${pl.title}\n$shareUrl")
                    }
                    context.startActivity(Intent.createChooser(intent, "Paylaş"))
                },
                onDownload = {
                    when {
                        pl.videos.size == 1 -> downloadTargetVideo = pl.videos.first()
                        pl.videos.size > 1 -> showMultiTrackDownloadSheet = true
                        else -> Toast.makeText(context, "Endirmə üçün video tapılmadı", Toast.LENGTH_SHORT).show()
                    }
                },
                onDownloadTrack = { video ->
                    downloadTargetVideo = video
                },
                onLoadMore = {
                    val nextTok = pl.nextPageToken
                    val nextNewPipePage = pl.nextPage
                    if (!isLoadingMore && (!nextTok.isNullOrBlank() || nextNewPipePage != null)) {
                        isLoadingMore = true
                        scope.launch {
                            val settings = runCatching { app.settingsRepository.settingsFlow.firstOrNull() }.getOrNull()
                            val country = settings?.countryCode ?: "AZ"
                            val lang = settings?.languageCode ?: "az"
                            val moreRes = if (!nextTok.isNullOrBlank()) {
                                app.dataApiRepository.fetchPlaylistDetails(playlistUrl, nextTok)
                            } else {
                                app.newPipeRepository.fetchPlaylistDetails(
                                    playlistUrl = playlistUrl,
                                    countryCode = country,
                                    languageCode = lang,
                                    nextPage = nextNewPipePage
                                )
                            }
                            moreRes.onSuccess { more ->
                                data = pl.copy(
                                    videos = (pl.videos + more.videos).distinctBy { it.id },
                                    nextPageToken = more.nextPageToken,
                                    nextPage = more.nextPage
                                )
                            }
                            isLoadingMore = false
                        }
                    }
                }
            )
        }
    }

    if (showMultiTrackDownloadSheet && data != null) {
        val pl = data!!
        ModalBottomSheet(
            onDismissRequest = { showMultiTrackDownloadSheet = false },
            containerColor = MaterialTheme.colorScheme.surface
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .navigationBarsPadding()
                    .padding(horizontal = 16.dp, vertical = 10.dp)
            ) {
                Text(
                    text = if (pl.isAlbum) "Albomdan endir" else "Pleylistdən endir",
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold,
                    color = glass.textPrimary
                )
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = "Analiz edib endirmək üçün videonu seçin",
                    style = MaterialTheme.typography.bodySmall,
                    color = glass.textSecondary
                )
                Spacer(modifier = Modifier.height(12.dp))
                LazyColumn(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 380.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    items(pl.videos, key = { "dl_pick_${it.id}" }) { vid ->
                        GlassCompactVideoRow(
                            video = vid,
                            onClick = {
                                showMultiTrackDownloadSheet = false
                                downloadTargetVideo = vid
                            }
                        )
                    }
                }
                Spacer(modifier = Modifier.height(12.dp))
            }
        }
    }

    downloadTargetVideo?.let { target ->
        DownloadBottomSheet(
            video = target,
            onOpenDownloads = {
                downloadTargetVideo = null
                onOpenDownloads()
            },
            onDownloadStarted = { msg ->
                Toast.makeText(context, msg, Toast.LENGTH_SHORT).show()
            },
            onDismiss = { downloadTargetVideo = null }
        )
    }
}

@Composable
fun PlaylistDetailScreenContent(
    playlist: PlaylistDetailsData,
    isMix: Boolean,
    isSaved: Boolean,
    isLoadingMore: Boolean,
    onBack: () -> Unit,
    onSearch: () -> Unit,
    onRefresh: () -> Unit,
    onOpenChannel: (String) -> Unit,
    onPlayAll: () -> Unit,
    onPlayTrack: (VideoItem) -> Unit,
    onToggleSave: () -> Unit,
    onShare: () -> Unit,
    onDownload: () -> Unit,
    onDownloadTrack: (VideoItem) -> Unit,
    onLoadMore: () -> Unit
) {
    val glass = LocalLiquidGlassColors.current
    val strings = LocalAppStrings.current
    var showOverflowMenu by remember { mutableStateOf(false) }

    val totalCount = playlist.streamCount.coerceAtLeast(playlist.videos.size.toLong())
    val typeLabel = when {
        isMix -> strings.mixBadge
        playlist.isAlbum -> "Albom"
        else -> "Pleylist"
    }
    val metaLineText = remember(typeLabel, totalCount, playlist.viewCountText) {
        joinWithSmallDots(
            listOfNotNull(
                typeLabel,
                if (totalCount > 0L) "$totalCount video" else null,
                playlist.viewCountText.takeIf { it.isNotBlank() }
            )
        )
    }

    Surface(
        modifier = Modifier
            .fillMaxSize()
            .testTag(if (playlist.isAlbum) "release_detail_screen" else "playlist_detail_screen"),
        color = MaterialTheme.colorScheme.background
    ) {
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .navigationBarsPadding(),
            contentPadding = PaddingValues(bottom = 24.dp)
        ) {
            // Ambient Blurred Gradient Header (Matches Screenshots 1 & 2)
            item(key = "playlist_hero_header") {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("playlist_hero_header")
                ) {
                    // Ambient blurred artwork background
                    if (playlist.thumbnailUrl.isNotBlank()) {
                        AsyncImage(
                            model = playlist.thumbnailUrl,
                            contentDescription = null,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.matchParentSize()
                        )
                    }
                    // Atmospheric dark gradient overlay matching YouTube Playlist / Release header
                    Box(
                        modifier = Modifier
                            .matchParentSize()
                            .background(
                                Brush.verticalGradient(
                                    colors = listOf(
                                        Color(0xA614222B),
                                        Color(0xC8102A38),
                                        Color(0xEB0B212D)
                                    )
                                )
                            )
                    )

                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .statusBarsPadding()
                            .padding(bottom = 20.dp)
                    ) {
                        // Top Navigation Bar: Back | Search + 3-dot Menu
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
                                    .testTag("playlist_back_button")
                            ) {
                                Icon(
                                    imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                                    contentDescription = strings.back,
                                    tint = Color.White
                                )
                            }

                            Row(verticalAlignment = Alignment.CenterVertically) {
                                IconButton(
                                    onClick = onSearch,
                                    modifier = Modifier
                                        .minimumInteractiveComponentSize()
                                        .testTag("playlist_search_button")
                                ) {
                                    Icon(
                                        imageVector = Icons.Filled.Search,
                                        contentDescription = strings.search,
                                        tint = Color.White
                                    )
                                }
                                Box {
                                    IconButton(
                                        onClick = { showOverflowMenu = true },
                                        modifier = Modifier
                                            .minimumInteractiveComponentSize()
                                            .testTag("playlist_more_button")
                                    ) {
                                        Icon(
                                            imageVector = Icons.Filled.MoreVert,
                                            contentDescription = "Daha çox",
                                            tint = Color.White
                                        )
                                    }
                                    DropdownMenu(
                                        expanded = showOverflowMenu,
                                        onDismissRequest = { showOverflowMenu = false }
                                    ) {
                                        DropdownMenuItem(
                                            text = { Text("Hamısını oxut") },
                                            onClick = {
                                                showOverflowMenu = false
                                                onPlayAll()
                                            }
                                        )
                                        DropdownMenuItem(
                                            text = { Text("Paylaş") },
                                            onClick = {
                                                showOverflowMenu = false
                                                onShare()
                                            }
                                        )
                                        DropdownMenuItem(
                                            text = { Text("Endir") },
                                            onClick = {
                                                showOverflowMenu = false
                                                onDownload()
                                            }
                                        )
                                        DropdownMenuItem(
                                            text = { Text("Yenilə") },
                                            onClick = {
                                                showOverflowMenu = false
                                                onRefresh()
                                            }
                                        )
                                    }
                                }
                            }
                        }

                        // Cover Art: Square 1:1 Centered for Releases/Albums, Wide 16:9 for Playlists
                        if (playlist.thumbnailUrl.isNotBlank()) {
                            if (playlist.isAlbum) {
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(top = 6.dp, bottom = 18.dp),
                                    contentAlignment = Alignment.Center
                                ) {
                                    AsyncImage(
                                        model = playlist.thumbnailUrl,
                                        contentDescription = playlist.title,
                                        contentScale = ContentScale.Crop,
                                        modifier = Modifier
                                            .size(200.dp)
                                            .clip(RoundedCornerShape(16.dp))
                                            .background(Color(0xFF1A252E))
                                            .testTag("release_album_square_cover")
                                    )
                                }
                            } else {
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 16.dp)
                                        .padding(top = 4.dp, bottom = 14.dp)
                                ) {
                                    AsyncImage(
                                        model = playlist.thumbnailUrl,
                                        contentDescription = playlist.title,
                                        contentScale = ContentScale.Crop,
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .aspectRatio(16f / 9f)
                                            .clip(RoundedCornerShape(16.dp))
                                            .background(Color(0xFF1A252E))
                                            .testTag("playlist_wide_cover")
                                    )
                                }
                            }
                        }

                        // Title, Creator Avatar + Name, Type • Video Count • View Count, Action Buttons
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp)
                        ) {
                            Text(
                                text = playlist.title,
                                color = Color.White,
                                fontSize = 23.sp,
                                lineHeight = 29.sp,
                                fontWeight = FontWeight.Bold,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.testTag("playlist_header_title")
                            )

                            Spacer(modifier = Modifier.height(10.dp))

                            if (playlist.uploaderName.isNotBlank()) {
                                Row(
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(50))
                                        .clickable(enabled = playlist.uploaderUrl.isNotBlank()) {
                                            onOpenChannel(playlist.uploaderUrl)
                                        }
                                        .padding(vertical = 2.dp)
                                        .testTag("playlist_creator_row"),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    if (playlist.uploaderAvatarUrl.isNotBlank()) {
                                        AsyncImage(
                                            model = playlist.uploaderAvatarUrl,
                                            contentDescription = playlist.uploaderName,
                                            contentScale = ContentScale.Crop,
                                            modifier = Modifier
                                                .size(26.dp)
                                                .clip(CircleShape)
                                                .background(Color.White.copy(alpha = 0.2f))
                                                .testTag("playlist_creator_avatar")
                                        )
                                    } else {
                                        Box(
                                            modifier = Modifier
                                                .size(26.dp)
                                                .clip(CircleShape)
                                                .background(Color.White.copy(alpha = 0.24f))
                                                .testTag("playlist_creator_avatar"),
                                            contentAlignment = Alignment.Center
                                        ) {
                                            Text(
                                                text = playlist.uploaderName.take(1).uppercase(),
                                                color = Color.White,
                                                fontSize = 12.sp,
                                                fontWeight = FontWeight.Bold
                                            )
                                        }
                                    }
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Text(
                                        text = playlist.uploaderName,
                                        style = MaterialTheme.typography.bodyMedium,
                                        fontWeight = FontWeight.SemiBold,
                                        color = Color.White,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier
                                            .weight(1f, fill = false)
                                            .testTag("playlist_creator_name")
                                    )
                                    ChannelBadgeIcon(
                                        isOfficialArtistChannel = playlist.isOfficialArtistChannel,
                                        isVerified = false,
                                        size = 15.dp,
                                        forceDarkBackground = true
                                    )
                                }
                                Spacer(modifier = Modifier.height(6.dp))
                            }

                            if (metaLineText.isNotBlank()) {
                                Text(
                                    text = metaLineText,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = Color.White.copy(alpha = 0.86f),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.testTag("playlist_header_meta")
                                )
                            }

                            Spacer(modifier = Modifier.height(14.dp))

                            // Action Bar: White Pill "Hamısını oxut" + Save + Curved Share + Download
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Surface(
                                    onClick = onPlayAll,
                                    enabled = playlist.videos.isNotEmpty(),
                                    shape = RoundedCornerShape(50),
                                    color = Color.White,
                                    contentColor = Color(0xFF0F0F0F),
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(44.dp)
                                        .testTag("playlist_play_all_button")
                                ) {
                                    Row(
                                        modifier = Modifier
                                            .fillMaxSize()
                                            .padding(horizontal = 16.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.Center
                                    ) {
                                        Icon(
                                            imageVector = Icons.Filled.PlayArrow,
                                            contentDescription = null,
                                            tint = Color(0xFF0F0F0F),
                                            modifier = Modifier.size(22.dp)
                                        )
                                        Spacer(modifier = Modifier.width(6.dp))
                                        Text(
                                            text = "Hamısını oxut",
                                            color = Color(0xFF0F0F0F),
                                            style = MaterialTheme.typography.labelLarge,
                                            fontWeight = FontWeight.SemiBold,
                                            maxLines = 1
                                        )
                                    }
                                }

                                Surface(
                                    onClick = onToggleSave,
                                    shape = CircleShape,
                                    color = Color.White.copy(alpha = 0.16f),
                                    border = BorderStroke(0.5.dp, Color.White.copy(alpha = 0.18f)),
                                    modifier = Modifier
                                        .size(44.dp)
                                        .testTag("playlist_save_button")
                                ) {
                                    Box(contentAlignment = Alignment.Center) {
                                        Icon(
                                            imageVector = if (isSaved) Icons.Filled.Bookmark else Icons.Outlined.BookmarkBorder,
                                            contentDescription = "Yadda saxla",
                                            tint = Color.White,
                                            modifier = Modifier.size(21.dp)
                                        )
                                    }
                                }

                                Surface(
                                    onClick = onShare,
                                    shape = CircleShape,
                                    color = Color.White.copy(alpha = 0.16f),
                                    border = BorderStroke(0.5.dp, Color.White.copy(alpha = 0.18f)),
                                    modifier = Modifier
                                        .size(44.dp)
                                        .testTag("playlist_share_button")
                                ) {
                                    Box(contentAlignment = Alignment.Center) {
                                        Icon(
                                            painter = painterResource(id = R.drawable.ic_share_curved),
                                            contentDescription = "Paylaş",
                                            tint = Color.White,
                                            modifier = Modifier.size(20.dp)
                                        )
                                    }
                                }

                                Surface(
                                    onClick = onDownload,
                                    shape = CircleShape,
                                    color = Color.White.copy(alpha = 0.16f),
                                    border = BorderStroke(0.5.dp, Color.White.copy(alpha = 0.18f)),
                                    modifier = Modifier
                                        .size(44.dp)
                                        .testTag("playlist_download_button")
                                ) {
                                    Box(contentAlignment = Alignment.Center) {
                                        Icon(
                                            imageVector = Icons.Outlined.FileDownload,
                                            contentDescription = "Endir",
                                            tint = Color.White,
                                            modifier = Modifier.size(22.dp)
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }

            item(key = "list_top_spacer") {
                Spacer(modifier = Modifier.height(10.dp))
            }

            items(playlist.videos, key = { "plv_${it.id}" }, contentType = { "playlist_video" }) { video ->
                Box(modifier = Modifier.padding(horizontal = 14.dp, vertical = 5.dp)) {
                    PlaylistTrackItemRow(
                        video = video,
                        onPlay = { onPlayTrack(video) },
                        onDownload = { onDownloadTrack(video) }
                    )
                }
            }

            val hasMore = !playlist.nextPageToken.isNullOrBlank() || playlist.nextPage != null
            if (hasMore) {
                item(key = "playlist_load_more") {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 12.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        LiquidGlassButton(onClick = onLoadMore) {
                            if (isLoadingMore) {
                                CupertinoActivityIndicator(size = 18.dp)
                                Spacer(modifier = Modifier.width(8.dp))
                            }
                            Text(
                                text = if (isLoadingMore) strings.loadingMore else strings.loadMoreVideos,
                                color = glass.textPrimary
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun PlaylistTrackItemRow(
    video: VideoItem,
    onPlay: () -> Unit,
    onDownload: () -> Unit
) {
    val glass = LocalLiquidGlassColors.current
    var showMenu by remember { mutableStateOf(false) }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .clickable(onClick = onPlay)
            .padding(vertical = 4.dp, horizontal = 2.dp)
            .testTag("playlist_track_${video.id}"),
        verticalAlignment = Alignment.Top
    ) {
        Box(
            modifier = Modifier
                .width(152.dp)
                .height(86.dp)
                .clip(RoundedCornerShape(10.dp))
                .background(MaterialTheme.colorScheme.surfaceVariant)
        ) {
            AsyncImage(
                model = video.thumbnailUrl,
                contentDescription = video.title,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize()
            )
            if (video.durationText.isNotBlank()) {
                Row(
                    modifier = Modifier
                        .align(Alignment.BottomEnd)
                        .padding(5.dp)
                        .clip(RoundedCornerShape(5.dp))
                        .background(Color.Black.copy(alpha = 0.78f))
                        .padding(horizontal = 5.dp, vertical = 2.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    if (video.isMusicVideo) {
                        Icon(
                            imageVector = Icons.Filled.MusicNote,
                            contentDescription = null,
                            tint = Color.White,
                            modifier = Modifier.size(11.dp)
                        )
                        Spacer(modifier = Modifier.width(2.dp))
                    }
                    Text(
                        text = video.durationText,
                        style = MaterialTheme.typography.labelSmall,
                        color = Color.White,
                        fontWeight = FontWeight.Medium
                    )
                }
            }
        }

        Spacer(modifier = Modifier.width(12.dp))

        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = video.title,
                style = MaterialTheme.typography.bodyLarge,
                fontWeight = FontWeight.Medium,
                color = glass.textPrimary,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
            Spacer(modifier = Modifier.height(3.dp))
            if (video.channelName.isNotBlank()) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = video.channelName,
                        style = MaterialTheme.typography.bodySmall,
                        color = glass.textSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false)
                    )
                    ChannelBadgeIcon(
                        isOfficialArtistChannel = video.isOfficialArtistChannel,
                        isVerified = video.isVerified,
                        size = 12.dp
                    )
                }
            }
            val statsLine = joinWithSmallDots(
                listOfNotNull(
                    video.viewCountText.takeIf { it.isNotBlank() },
                    video.uploadDateText.takeIf { it.isNotBlank() }
                )
            )
            if (statsLine.isNotBlank()) {
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = statsLine,
                    style = MaterialTheme.typography.bodySmall,
                    color = glass.textSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }

        Box {
            IconButton(
                onClick = { showMenu = true },
                modifier = Modifier
                    .minimumInteractiveComponentSize()
                    .testTag("playlist_track_menu_${video.id}")
            ) {
                Icon(
                    imageVector = Icons.Filled.MoreVert,
                    contentDescription = "Seçimlər",
                    tint = glass.textSecondary,
                    modifier = Modifier.size(20.dp)
                )
            }
            DropdownMenu(
                expanded = showMenu,
                onDismissRequest = { showMenu = false }
            ) {
                DropdownMenuItem(
                    text = { Text("Oxut") },
                    onClick = {
                        showMenu = false
                        onPlay()
                    }
                )
                DropdownMenuItem(
                    text = { Text("Endir") },
                    onClick = {
                        showMenu = false
                        onDownload()
                    }
                )
            }
        }
    }
}

@Composable
fun CommunityPostDetailScreen(
    postId: String,
    channelUrl: String,
    onBack: () -> Unit,
    onPlayVideo: (VideoItem) -> Unit,
    onOpenChannel: (String) -> Unit
) {
    val glass = LocalLiquidGlassColors.current
    val strings = LocalAppStrings.current
    var post by remember { mutableStateOf<CommunityPostModel?>(null) }
    var isLoading by remember { mutableStateOf(true) }
    var reloadKey by remember { mutableIntStateOf(0) }

    BackHandler { onBack() }

    LaunchedEffect(postId, reloadKey) {
        isLoading = true
        withContext(Dispatchers.IO) {
            val raw = CommunityPostInnertubeHelper.fetchSinglePost(postId)
            if (raw != null) {
                val linkedVid = if (!raw.attachedVideoId.isNullOrBlank()) {
                    VideoItem(
                        id = raw.attachedVideoId,
                        url = "https://www.youtube.com/watch?v=${raw.attachedVideoId}",
                        title = raw.attachedVideoTitle ?: "Video",
                        channelName = raw.authorName,
                        channelUrl = if (raw.channelId.isNotBlank()) "https://www.youtube.com/channel/${raw.channelId}" else channelUrl,
                        channelAvatarUrl = raw.authorAvatarUrl,
                        thumbnailUrl = raw.attachedThumbnailUrl ?: "https://i.ytimg.com/vi/${raw.attachedVideoId}/hqdefault.jpg",
                        viewCount = -1L,
                        viewCountText = "",
                        uploadDateText = "",
                        durationSeconds = 0L,
                        durationText = raw.attachedDurationText ?: ""
                    )
                } else null

                post = CommunityPostModel(
                    id = raw.postId,
                    authorName = raw.authorName,
                    authorAvatarUrl = raw.authorAvatarUrl,
                    channelUrl = if (raw.channelId.isNotBlank()) "https://www.youtube.com/channel/${raw.channelId}" else channelUrl,
                    publishedText = raw.publishedText,
                    text = raw.text,
                    extractedVideoId = raw.attachedVideoId,
                    extractedVideoUrl = raw.attachedVideoId?.let { "https://youtu.be/$it" },
                    linkedVideo = linkedVid
                )
            } else {
                val chUrl = channelUrl.ifBlank { "https://www.youtube.com" }
                post = CommunityPostModel(
                    id = postId,
                    authorName = "YouTube İcma Postu",
                    authorAvatarUrl = "",
                    channelUrl = chUrl,
                    publishedText = "İcma Postu",
                    text = "Post ID: $postId",
                    extractedVideoId = null,
                    extractedVideoUrl = null,
                    linkedVideo = null
                )
            }
            isLoading = false
        }
    }

    LiquidGlassBackdrop(modifier = Modifier.fillMaxSize()) {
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
                LiquidGlassIconButton(onClick = onBack) {
                    Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = strings.back, tint = glass.textPrimary)
                }
                Spacer(modifier = Modifier.width(12.dp))
                Text(
                    text = strings.filterPosts,
                    style = MaterialTheme.typography.titleLarge,
                    color = glass.textPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }

            when {
                isLoading -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    CupertinoActivityIndicator(size = 34.dp)
                }
                post != null -> {
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(16.dp)
                    ) {
                        GlassCommunityPostCard(
                            post = post!!,
                            onOpenLinkedVideo = { vid -> onPlayVideo(vid) },
                            onOpenChannel = { ch -> onOpenChannel(ch) }
                        )
                    }
                }
                else -> {
                    Box(Modifier.fillMaxSize().padding(24.dp), contentAlignment = Alignment.Center) {
                        LiquidGlassCard(shape = RoundedCornerShape(22.dp), contentPadding = PaddingValues(20.dp)) {
                            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                Text(strings.noContentFound, color = glass.textPrimary)
                                Spacer(modifier = Modifier.height(12.dp))
                                LiquidGlassButton(onClick = { reloadKey++ }, isAccent = true) {
                                    Text(strings.retry, color = Color.White)
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
