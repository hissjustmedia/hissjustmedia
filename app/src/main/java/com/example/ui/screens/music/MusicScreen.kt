package com.example.ui.screens.music

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import com.example.ui.icons.filled.MusicNote
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.data.model.VideoItem
import com.example.ui.components.CupertinoActivityIndicator
import com.example.ui.components.GlassChannelCard
import com.example.ui.components.GlassMusicSongRow
import com.example.ui.components.GlassMusicTrackCard
import com.example.ui.components.GlassPlaylistCard
import com.example.ui.components.LiquidGlassButton
import com.example.ui.components.LiquidGlassCard
import com.example.ui.components.LiquidGlassIconButton
import com.example.ui.theme.LocalAppStrings
import com.example.ui.theme.LocalLiquidGlassColors

@Composable
fun MusicScreen(
    onPlayVideo: (VideoItem) -> Unit,
    onOpenPlaylist: (String) -> Unit,
    onOpenChannel: (String) -> Unit,
    onOpenSearch: () -> Unit,
    bottomContentPadding: Dp,
    viewModel: MusicViewModel = viewModel(),
    onPlayQueue: (VideoItem, List<VideoItem>) -> Unit = { v, _ -> onPlayVideo(v) },
    onBack: (() -> Unit)? = null
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val glass = LocalLiquidGlassColors.current
    val strings = LocalAppStrings.current

    Column(
        modifier = Modifier
            .fillMaxSize()
            .statusBarsPadding()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.weight(1f, fill = false)
            ) {
                if (onBack != null) {
                    LiquidGlassIconButton(
                        onClick = onBack,
                        modifier = Modifier.testTag("music_back_button")
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = strings.back,
                            tint = glass.textPrimary
                        )
                    }
                    Spacer(modifier = Modifier.width(10.dp))
                }
                Icon(
                    imageVector = Icons.Filled.MusicNote,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.secondary,
                    modifier = Modifier.size(28.dp)
                )
                Spacer(modifier = Modifier.width(8.dp))
                Column {
                    Text(
                        text = strings.navMusic,
                        style = MaterialTheme.typography.headlineSmall,
                        color = glass.textPrimary,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = strings.musicSubtitle,
                        style = MaterialTheme.typography.labelSmall,
                        color = glass.textSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                LiquidGlassIconButton(
                    onClick = { viewModel.refresh() },
                    modifier = Modifier.testTag("music_refresh_button")
                ) {
                    Icon(Icons.Filled.Refresh, contentDescription = strings.refresh, tint = glass.textPrimary)
                }
                LiquidGlassIconButton(
                    onClick = onOpenSearch,
                    modifier = Modifier.testTag("music_search_button")
                ) {
                    Icon(Icons.Filled.Search, contentDescription = strings.search, tint = glass.textPrimary)
                }
            }
        }

        when {
            state.isLoading && state.data == null -> {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(bottom = bottomContentPadding),
                    contentAlignment = Alignment.Center
                ) {
                    CupertinoActivityIndicator(size = 34.dp)
                }
            }

            state.errorMessage != null && state.data == null -> {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(24.dp)
                        .padding(bottom = bottomContentPadding),
                    contentAlignment = Alignment.Center
                ) {
                    LiquidGlassCard(shape = RoundedCornerShape(22.dp), contentPadding = PaddingValues(20.dp)) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Text(state.errorMessage.orEmpty(), color = glass.textPrimary)
                            Spacer(modifier = Modifier.height(12.dp))
                            LiquidGlassButton(onClick = { viewModel.refresh() }, isAccent = true) {
                                Text(strings.retry, color = Color.White)
                            }
                        }
                    }
                }
            }

            state.data != null -> {
                val hub = state.data!!
                val hasAnyContent = hub.popularSongs.isNotEmpty() ||
                    hub.newSongs.isNotEmpty() ||
                    hub.musicVideos.isNotEmpty() ||
                    hub.playlists.isNotEmpty() ||
                    hub.musicChannels.isNotEmpty()

                if (!hasAnyContent) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(24.dp)
                            .padding(bottom = bottomContentPadding),
                        contentAlignment = Alignment.Center
                    ) {
                        LiquidGlassCard(shape = RoundedCornerShape(22.dp), contentPadding = PaddingValues(20.dp)) {
                            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                Text(
                                    text = strings.noContentFound,
                                    color = glass.textPrimary
                                )
                                Spacer(modifier = Modifier.height(12.dp))
                                LiquidGlassButton(onClick = { viewModel.refresh() }, isAccent = true) {
                                    Text(strings.refresh, color = Color.White)
                                }
                            }
                        }
                    }
                } else {
                    LazyColumn(
                        modifier = Modifier.fillMaxSize(),
                        contentPadding = PaddingValues(top = 6.dp, bottom = bottomContentPadding),
                        verticalArrangement = Arrangement.spacedBy(18.dp)
                    ) {
                        if (hub.popularSongs.isNotEmpty()) {
                            item(key = "sec_popular", contentType = "music_row") {
                                SectionTitle(strings.popularTopicSongs)
                                Spacer(modifier = Modifier.height(8.dp))
                                LazyRow(
                                    contentPadding = PaddingValues(horizontal = 16.dp),
                                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                                ) {
                                    items(hub.popularSongs, key = { "pop_${it.id}" }, contentType = { "track_card" }) { track ->
                                        GlassMusicTrackCard(
                                            video = track,
                                            onClick = { onPlayQueue(track, hub.popularSongs) },
                                            onChannelClick = if (track.channelUrl.isNotBlank()) {
                                                { onOpenChannel(track.channelUrl) }
                                            } else null
                                        )
                                    }
                                }
                            }
                        }

                        if (hub.newSongs.isNotEmpty()) {
                            item(key = "sec_new", contentType = "music_row") {
                                SectionTitle(strings.newTopicReleases)
                                Spacer(modifier = Modifier.height(8.dp))
                                LazyRow(
                                    contentPadding = PaddingValues(horizontal = 16.dp),
                                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                                ) {
                                    items(hub.newSongs, key = { "new_${it.id}" }, contentType = { "track_card" }) { track ->
                                        GlassMusicTrackCard(
                                            video = track,
                                            onClick = { onPlayQueue(track, hub.newSongs) },
                                            onChannelClick = if (track.channelUrl.isNotBlank()) {
                                                { onOpenChannel(track.channelUrl) }
                                            } else null
                                        )
                                    }
                                }
                            }
                        }

                        if (hub.musicVideos.isNotEmpty()) {
                            val albumQueue = hub.musicVideos.take(10)
                            item(key = "sec_album_hdr", contentType = "header") { SectionTitle(strings.albumSingleTracks) }
                            items(albumQueue, key = { "album_tr_${it.id}" }, contentType = { "song_row" }) { track ->
                                GlassMusicSongRow(
                                    video = track,
                                    onClick = { onPlayQueue(track, albumQueue) },
                                    modifier = Modifier.padding(horizontal = 16.dp),
                                    onChannelClick = if (track.channelUrl.isNotBlank()) {
                                        { onOpenChannel(track.channelUrl) }
                                    } else null
                                )
                            }
                        }

                        if (hub.playlists.isNotEmpty()) {
                            item(key = "sec_pl_hdr", contentType = "header") { SectionTitle(strings.officialAlbums) }
                            items(hub.playlists.take(8), key = { "mpl_${it.url}" }, contentType = { "playlist_card" }) { pl ->
                                GlassPlaylistCard(
                                    playlist = pl,
                                    onClick = { onOpenPlaylist(pl.url) },
                                    modifier = Modifier.padding(horizontal = 16.dp)
                                )
                            }
                        }

                        if (hub.musicChannels.isNotEmpty()) {
                            item(key = "sec_ch_hdr", contentType = "header") { SectionTitle(strings.topicChannels) }
                            items(hub.musicChannels.take(8), key = { "mc_${it.url}" }, contentType = { "channel_card" }) { ch ->
                                GlassChannelCard(
                                    channel = ch,
                                    onClick = { onOpenChannel(ch.url) },
                                    modifier = Modifier.padding(horizontal = 16.dp)
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun SectionTitle(title: String) {
    val glass = LocalLiquidGlassColors.current
    Text(
        text = title,
        style = MaterialTheme.typography.titleLarge,
        color = glass.textPrimary,
        fontWeight = FontWeight.Bold,
        modifier = Modifier.padding(horizontal = 16.dp)
    )
}
