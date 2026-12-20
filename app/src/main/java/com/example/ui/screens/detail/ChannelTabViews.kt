package com.example.ui.screens.detail

import android.content.Intent
import androidx.compose.animation.animateContentSize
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
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import com.example.ui.icons.filled.MusicNote
import androidx.compose.material.icons.filled.PlayArrow
import com.example.ui.icons.filled.ThumbDown
import androidx.compose.material.icons.filled.ThumbUp
import com.example.ui.icons.outlined.ChatBubbleOutline
import androidx.compose.material.icons.outlined.Info
import com.example.ui.icons.outlined.Link
import androidx.compose.material.icons.outlined.PlayArrow
import com.example.ui.icons.outlined.ThumbDown
import androidx.compose.material.icons.outlined.ThumbUp
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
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
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.example.R
import com.example.data.model.AzFormatters
import com.example.data.model.ChannelHomeShelf
import com.example.data.model.ChannelLiveFilter
import com.example.data.model.ChannelPlaylistFilter
import com.example.data.model.ChannelTabDescriptor
import com.example.data.model.ChannelTabType
import com.example.ui.components.ChannelBadgeIcon
import com.example.data.model.ChannelVideoFilter
import com.example.data.model.CommentModel
import com.example.data.model.CommunityPostModel
import com.example.data.model.PlaylistItemModel
import com.example.data.model.VideoItem
import com.example.link.YouTubeDeepLinkManager
import com.example.ui.components.CupertinoActivityIndicator
import com.example.ui.components.GlassChannelCard
import com.example.ui.components.GlassCompactVideoRow
import com.example.ui.components.GlassPlaylistCard
import com.example.ui.components.LiquidGlassCard
import com.example.ui.components.LiquidGlassFilterChip
import com.example.ui.theme.LocalLiquidGlassColors

@Composable
fun ChannelTabBar(
    tabs: List<ChannelTabDescriptor>,
    selectedTab: ChannelTabType,
    onSelectTab: (ChannelTabType) -> Unit,
    modifier: Modifier = Modifier
) {
    val glass = LocalLiquidGlassColors.current
    Column(modifier = modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState())
                .padding(horizontal = 12.dp),
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            tabs.forEach { tab ->
                val isSelected = tab.type == selectedTab
                Column(
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .clip(RoundedCornerShape(10.dp))
                        .clickable { onSelectTab(tab.type) }
                        .padding(horizontal = 12.dp, vertical = 10.dp)
                        .testTag("channel_tab_${tab.type.name.lowercase()}"),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Text(
                        text = tab.title,
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                        color = if (isSelected) glass.textPrimary else glass.textSecondary,
                        maxLines = 1
                    )
                    Spacer(modifier = Modifier.height(6.dp))
                    Box(
                        modifier = Modifier
                            .width(if (isSelected) 28.dp else 0.dp)
                            .height(2.5.dp)
                            .clip(RoundedCornerShape(2.dp))
                            .background(if (isSelected) MaterialTheme.colorScheme.primary else Color.Transparent)
                    )
                }
            }
        }
        HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.28f))
    }
}

@Composable
fun ChannelVideosFilterBar(
    selectedFilter: ChannelVideoFilter,
    onSelectFilter: (ChannelVideoFilter) -> Unit,
    modifier: Modifier = Modifier,
    showUnlistedFilter: Boolean = false
) {
    val glass = LocalLiquidGlassColors.current
    val visibleFilters = remember(showUnlistedFilter) {
        ChannelVideoFilter.entries.filter { showUnlistedFilter || it != ChannelVideoFilter.UNLISTED }
    }
    Row(
        modifier = modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 8.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        visibleFilters.forEach { filter ->
            val selected = filter == selectedFilter
            LiquidGlassFilterChip(
                selected = selected,
                onClick = { onSelectFilter(filter) },
                modifier = Modifier.testTag("filter_video_${filter.name.lowercase()}")
            ) {
                Text(
                    text = filter.labelAz,
                    style = MaterialTheme.typography.labelMedium,
                    color = if (selected) Color.White else glass.textPrimary
                )
            }
        }
    }
}

@Composable
fun ChannelLiveFilterBar(
    selectedFilter: ChannelLiveFilter,
    onSelectFilter: (ChannelLiveFilter) -> Unit,
    modifier: Modifier = Modifier
) {
    val glass = LocalLiquidGlassColors.current
    Row(
        modifier = modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 8.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        ChannelLiveFilter.entries.forEach { filter ->
            val selected = filter == selectedFilter
            LiquidGlassFilterChip(
                selected = selected,
                onClick = { onSelectFilter(filter) },
                modifier = Modifier.testTag("filter_live_${filter.name.lowercase()}")
            ) {
                Text(
                    text = filter.labelAz,
                    style = MaterialTheme.typography.labelMedium,
                    color = if (selected) Color.White else glass.textPrimary
                )
            }
        }
    }
}

@Composable
fun ChannelPlaylistFilterBar(
    selectedFilter: ChannelPlaylistFilter,
    onSelectFilter: (ChannelPlaylistFilter) -> Unit,
    modifier: Modifier = Modifier
) {
    val glass = LocalLiquidGlassColors.current
    Row(
        modifier = modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 8.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        ChannelPlaylistFilter.entries.forEach { filter ->
            val selected = filter == selectedFilter
            LiquidGlassFilterChip(
                selected = selected,
                onClick = { onSelectFilter(filter) },
                modifier = Modifier.testTag("filter_playlist_${filter.name.lowercase()}")
            ) {
                Text(
                    text = filter.labelAz,
                    style = MaterialTheme.typography.labelMedium,
                    color = if (selected) Color.White else glass.textPrimary
                )
            }
        }
    }
}

@Composable
fun ChannelShortsGridRow(
    rowItems: List<VideoItem>,
    onOpenShort: (VideoItem) -> Unit,
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 2.dp),
        horizontalArrangement = Arrangement.spacedBy(3.dp)
    ) {
        for (idx in 0 until 3) {
            val item = rowItems.getOrNull(idx)
            if (item != null) {
                ChannelShortGridTile(
                    video = item,
                    onClick = { onOpenShort(item) },
                    modifier = Modifier.weight(1f)
                )
            } else {
                Spacer(modifier = Modifier.weight(1f))
            }
        }
    }
}

@Composable
private fun ChannelShortGridTile(
    video: VideoItem,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val viewLabel = remember(video.viewCount, video.viewCountText) {
        when {
            video.viewCount >= 0L -> AzFormatters.formatCompactCount(video.viewCount)
            video.viewCountText.isNotBlank() -> video.viewCountText
            else -> ""
        }
    }
    Box(
        modifier = modifier
            .aspectRatio(9f / 14f)
            .clip(RoundedCornerShape(4.dp))
            .background(Color.Black.copy(alpha = 0.85f))
            .clickable { onClick() }
            .testTag("channel_short_tile_${video.id}")
    ) {
        AsyncImage(
            model = video.thumbnailUrl,
            contentDescription = video.title,
            contentScale = ContentScale.Crop,
            modifier = Modifier.fillMaxSize()
        )
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    Brush.verticalGradient(
                        0.55f to Color.Transparent,
                        1.0f to Color.Black.copy(alpha = 0.72f)
                    )
                )
        )
        if (viewLabel.isNotBlank()) {
            Row(
                modifier = Modifier
                    .align(Alignment.BottomStart)
                    .padding(horizontal = 6.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(3.dp)
            ) {
                Icon(
                    imageVector = Icons.Outlined.PlayArrow,
                    contentDescription = null,
                    tint = Color.White,
                    modifier = Modifier.size(14.dp)
                )
                Text(
                    text = viewLabel,
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.SemiBold,
                    color = Color.White,
                    maxLines = 1
                )
            }
        }
    }
}

@Composable
fun ChannelHomeShelfSection(
    shelf: ChannelHomeShelf,
    onPlayVideo: (VideoItem) -> Unit,
    onOpenShort: (VideoItem) -> Unit,
    onOpenPlaylist: (String) -> Unit,
    onOpenChannel: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val glass = LocalLiquidGlassColors.current
    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(vertical = 6.dp)
            .testTag("home_shelf_${shelf.id}")
    ) {
        Column(modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (shelf.isReleaseShelf) {
                    Icon(
                        imageVector = Icons.Filled.MusicNote,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.secondary,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                }
                Text(
                    text = shelf.title,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = glass.textPrimary
                )
            }
            if (shelf.subtitle.isNotBlank()) {
                Text(
                    text = shelf.subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = glass.textSecondary
                )
            }
        }

        Spacer(modifier = Modifier.height(6.dp))

        when {
            shelf.isShortsShelf && shelf.videos.isNotEmpty() -> {
                LazyRow(
                    contentPadding = PaddingValues(horizontal = 16.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    itemsIndexed(shelf.videos, key = { idx, item -> "hs_${shelf.id}_${idx}_${item.id}" }) { _, shortItem ->
                        Box(modifier = Modifier.width(126.dp)) {
                            ChannelShortGridTile(
                                video = shortItem,
                                onClick = { onOpenShort(shortItem) },
                                modifier = Modifier.fillMaxWidth()
                            )
                        }
                    }
                }
            }

            shelf.playlists.isNotEmpty() -> {
                Column(
                    modifier = Modifier.padding(horizontal = 16.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    shelf.playlists.forEach { pl ->
                        GlassPlaylistCard(
                            playlist = pl,
                            onClick = { onOpenPlaylist(pl.url) }
                        )
                    }
                }
            }

            shelf.channels.isNotEmpty() -> {
                Column(
                    modifier = Modifier.padding(horizontal = 16.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    shelf.channels.forEach { ch ->
                        GlassChannelCard(
                            channel = ch,
                            onClick = { onOpenChannel(ch.url) }
                        )
                    }
                }
            }

            shelf.videos.isNotEmpty() -> {
                Column(
                    modifier = Modifier.padding(horizontal = 16.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    shelf.videos.forEach { vid ->
                        GlassCompactVideoRow(
                            video = vid,
                            onClick = { onPlayVideo(vid) }
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun RichCommunityPostCard(
    post: CommunityPostModel,
    onOpenLinkedVideo: (VideoItem) -> Unit,
    onOpenImageViewer: (String, String) -> Unit,
    onOpenComments: (CommunityPostModel) -> Unit,
    onOpenChannel: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val glass = LocalLiquidGlassColors.current
    val context = LocalContext.current
    var isLiked by remember(post.id) { mutableStateOf(false) }
    var isDisliked by remember(post.id) { mutableStateOf(false) }
    var selectedPollIdx by remember(post.id) { mutableIntStateOf(-1) }

    val displayedLikeCount = remember(post.likeCount, post.likeCountText, isLiked) {
        when {
            post.likeCount >= 0L -> AzFormatters.formatCompactCount(post.likeCount + if (isLiked) 1L else 0L)
            post.likeCountText.isNotBlank() -> post.likeCountText
            isLiked -> "1"
            else -> ""
        }
    }

    LiquidGlassCard(
        modifier = modifier
            .fillMaxWidth()
            .testTag("rich_post_card_${post.id}"),
        shape = RoundedCornerShape(22.dp),
        contentPadding = PaddingValues(14.dp)
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable(enabled = post.channelUrl.isNotBlank()) { onOpenChannel(post.channelUrl) },
                verticalAlignment = Alignment.CenterVertically
            ) {
                if (post.authorAvatarUrl.isNotBlank()) {
                    AsyncImage(
                        model = post.authorAvatarUrl,
                        contentDescription = post.authorName,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier
                            .size(38.dp)
                            .clip(CircleShape)
                            .background(MaterialTheme.colorScheme.surfaceVariant)
                    )
                } else {
                    Box(
                        modifier = Modifier
                            .size(38.dp)
                            .clip(CircleShape)
                            .background(MaterialTheme.colorScheme.primaryContainer),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = post.authorName.take(1).uppercase(),
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
                Spacer(modifier = Modifier.width(10.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            text = post.authorName.ifBlank { "YouTube Kanalı" },
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.SemiBold,
                            color = glass.textPrimary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f, fill = false)
                        )
                        ChannelBadgeIcon(
                            isOfficialArtistChannel = post.isOfficialArtistChannel,
                            isVerified = post.isAuthorVerified,
                            size = 14.dp
                        )
                    }
                    if (post.publishedText.isNotBlank()) {
                        Text(
                            text = post.publishedText,
                            style = MaterialTheme.typography.labelSmall,
                            color = glass.textSecondary
                        )
                    }
                }
            }

            if (post.text.isNotBlank()) {
                Spacer(modifier = Modifier.height(10.dp))
                Text(
                    text = post.text,
                    style = MaterialTheme.typography.bodyMedium,
                    color = glass.textPrimary
                )
            }

            // Images (single or carousel)
            if (post.imageUrls.size == 1) {
                val imgUrl = post.imageUrls.first()
                Spacer(modifier = Modifier.height(10.dp))
                AsyncImage(
                    model = imgUrl,
                    contentDescription = "Post şəkli",
                    contentScale = ContentScale.Crop,
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 180.dp, max = 360.dp)
                        .clip(RoundedCornerShape(16.dp))
                        .background(MaterialTheme.colorScheme.surfaceVariant)
                        .clickable { onOpenImageViewer(imgUrl, post.authorName) }
                        .testTag("post_image_${post.id}_0")
                )
            } else if (post.imageUrls.size > 1) {
                Spacer(modifier = Modifier.height(10.dp))
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(post.imageUrls.size) { idx ->
                        val imgUrl = post.imageUrls[idx]
                        AsyncImage(
                            model = imgUrl,
                            contentDescription = "Post şəkli ${idx + 1}",
                            contentScale = ContentScale.Crop,
                            modifier = Modifier
                                .size(width = 240.dp, height = 220.dp)
                                .clip(RoundedCornerShape(16.dp))
                                .background(MaterialTheme.colorScheme.surfaceVariant)
                                .clickable { onOpenImageViewer(imgUrl, "${post.authorName}_${idx + 1}") }
                                .testTag("post_image_${post.id}_$idx")
                        )
                    }
                }
            }

            // Poll options
            if (post.pollOptions.isNotEmpty()) {
                Spacer(modifier = Modifier.height(10.dp))
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .animateContentSize(),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    post.pollOptions.forEachIndexed { idx, opt ->
                        val picked = selectedPollIdx == idx
                        val pct = opt.votePercentage
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(12.dp))
                                .border(
                                    width = 1.dp,
                                    color = if (picked) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline.copy(alpha = 0.45f),
                                    shape = RoundedCornerShape(12.dp)
                                )
                                .clickable { selectedPollIdx = idx }
                                .testTag("post_poll_${post.id}_$idx")
                        ) {
                            if (selectedPollIdx >= 0 && pct != null) {
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth((pct / 100f).coerceIn(0f, 1f))
                                        .height(42.dp)
                                        .background(
                                            if (picked) MaterialTheme.colorScheme.primary.copy(alpha = 0.25f)
                                            else glass.textSecondary.copy(alpha = 0.14f)
                                        )
                                )
                            }
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 12.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text(
                                    text = opt.text,
                                    style = MaterialTheme.typography.bodyMedium,
                                    fontWeight = if (picked) FontWeight.SemiBold else FontWeight.Normal,
                                    color = glass.textPrimary,
                                    modifier = Modifier.weight(1f)
                                )
                                if (selectedPollIdx >= 0 && pct != null) {
                                    Text(
                                        text = "${pct.toInt()}%",
                                        style = MaterialTheme.typography.labelMedium,
                                        fontWeight = FontWeight.Bold,
                                        color = if (picked) MaterialTheme.colorScheme.primary else glass.textSecondary
                                    )
                                }
                            }
                        }
                    }
                    if (post.pollTotalVotesText.isNotBlank()) {
                        Text(
                            text = post.pollTotalVotesText,
                            style = MaterialTheme.typography.labelSmall,
                            color = glass.textSecondary
                        )
                    }
                }
            }

            // Linked Video
            if (post.linkedVideo != null) {
                Spacer(modifier = Modifier.height(10.dp))
                if (!post.extractedVideoUrl.isNullOrBlank()) {
                    Row(
                        modifier = Modifier
                            .clip(RoundedCornerShape(10.dp))
                            .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.14f))
                            .clickable { YouTubeDeepLinkManager.openInternal(post.extractedVideoUrl) }
                            .padding(horizontal = 8.dp, vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Link,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(14.dp)
                        )
                        Spacer(modifier = Modifier.width(5.dp))
                        Text(
                            text = post.extractedVideoUrl,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.primary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    Spacer(modifier = Modifier.height(8.dp))
                }
                GlassCompactVideoRow(
                    video = post.linkedVideo,
                    onClick = { onOpenLinkedVideo(post.linkedVideo) }
                )
            }

            Spacer(modifier = Modifier.height(10.dp))
            HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.2f))
            Spacer(modifier = Modifier.height(4.dp))

            // Post action bar: Like, Dislike, Comment, Share
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Row(
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .clip(RoundedCornerShape(10.dp))
                            .clickable {
                                isLiked = !isLiked
                                if (isLiked) isDisliked = false
                            }
                            .padding(horizontal = 8.dp, vertical = 6.dp)
                            .testTag("post_like_${post.id}"),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = if (isLiked) Icons.Filled.ThumbUp else Icons.Outlined.ThumbUp,
                            contentDescription = "Bəyən",
                            tint = if (isLiked) MaterialTheme.colorScheme.primary else glass.textSecondary,
                            modifier = Modifier.size(18.dp)
                        )
                        if (displayedLikeCount.isNotBlank()) {
                            Spacer(modifier = Modifier.width(5.dp))
                            Text(
                                text = displayedLikeCount,
                                style = MaterialTheme.typography.labelMedium,
                                color = if (isLiked) MaterialTheme.colorScheme.primary else glass.textSecondary
                            )
                        }
                    }

                    Row(
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .clip(RoundedCornerShape(10.dp))
                            .clickable {
                                isDisliked = !isDisliked
                                if (isDisliked) isLiked = false
                            }
                            .padding(horizontal = 8.dp, vertical = 6.dp)
                            .testTag("post_dislike_${post.id}"),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = if (isDisliked) Icons.Filled.ThumbDown else Icons.Outlined.ThumbDown,
                            contentDescription = "Bəyənmə",
                            tint = if (isDisliked) MaterialTheme.colorScheme.primary else glass.textSecondary,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }

                Row(verticalAlignment = Alignment.CenterVertically) {
                    Row(
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .clip(RoundedCornerShape(10.dp))
                            .clickable { onOpenComments(post) }
                            .padding(horizontal = 8.dp, vertical = 6.dp)
                            .testTag("post_comments_${post.id}"),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            painter = painterResource(id = R.drawable.ic_comment_custom),
                            contentDescription = "Şərhlər",
                            tint = glass.textSecondary,
                            modifier = Modifier.size(18.dp)
                        )
                        if (post.commentCountText.isNotBlank()) {
                            Spacer(modifier = Modifier.width(5.dp))
                            Text(
                                text = post.commentCountText,
                                style = MaterialTheme.typography.labelMedium,
                                color = glass.textSecondary
                            )
                        }
                    }

                    Row(
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .clip(RoundedCornerShape(10.dp))
                            .clickable {
                                val postShareUrl = "https://www.youtube.com/post/${post.id}"
                                val shareIntent = Intent(Intent.ACTION_SEND).apply {
                                    type = "text/plain"
                                    putExtra(Intent.EXTRA_TEXT, "$postShareUrl\n${post.text.take(140)}")
                                }
                                runCatching {
                                    context.startActivity(Intent.createChooser(shareIntent, "Postu paylaş"))
                                }
                            }
                            .padding(horizontal = 8.dp, vertical = 6.dp)
                            .testTag("post_share_${post.id}"),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            painter = painterResource(id = R.drawable.ic_share_curved),
                            contentDescription = "Paylaş",
                            tint = glass.textSecondary,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PostCommentsBottomSheet(
    post: CommunityPostModel,
    comments: List<CommentModel>,
    isLoading: Boolean,
    onDismiss: () -> Unit
) {
    val glass = LocalLiquidGlassColors.current
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = glass.glassSurfaceElevated
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 260.dp, max = 560.dp)
                .padding(horizontal = 16.dp, vertical = 8.dp)
        ) {
            Text(
                text = "Şərhlər",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                color = glass.textPrimary
            )
            Spacer(modifier = Modifier.height(10.dp))
            HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.25f))
            Spacer(modifier = Modifier.height(10.dp))

            when {
                isLoading -> {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(200.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        CupertinoActivityIndicator(size = 30.dp)
                    }
                }
                comments.isEmpty() -> {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(180.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = "Bu post üçün açıq şərh tapılmadı.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = glass.textSecondary
                        )
                    }
                }
                else -> {
                    LazyColumn(
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                        contentPadding = PaddingValues(bottom = 24.dp)
                    ) {
                        items(comments, key = { "pc_${it.id}" }) { c ->
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.Top
                            ) {
                                AsyncImage(
                                    model = c.authorAvatarUrl,
                                    contentDescription = c.authorName,
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier
                                        .size(32.dp)
                                        .clip(CircleShape)
                                        .background(MaterialTheme.colorScheme.surfaceVariant)
                                )
                                Spacer(modifier = Modifier.width(10.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Text(
                                            text = c.authorName,
                                            style = MaterialTheme.typography.labelMedium,
                                            fontWeight = FontWeight.SemiBold,
                                            color = glass.textPrimary
                                        )
                                        if (c.isVerified) {
                                            Spacer(modifier = Modifier.width(4.dp))
                                            Icon(
                                                imageVector = Icons.Filled.CheckCircle,
                                                contentDescription = null,
                                                tint = MaterialTheme.colorScheme.secondary,
                                                modifier = Modifier.size(12.dp)
                                            )
                                        }
                                        if (c.dateText.isNotBlank()) {
                                            Spacer(modifier = Modifier.width(6.dp))
                                            Text(
                                                text = c.dateText,
                                                style = MaterialTheme.typography.labelSmall,
                                                color = glass.textSecondary
                                            )
                                        }
                                    }
                                    Spacer(modifier = Modifier.height(2.dp))
                                    Text(
                                        text = c.text,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = glass.textPrimary
                                    )
                                    if (c.likeCountText.isNotBlank()) {
                                        Spacer(modifier = Modifier.height(4.dp))
                                        Text(
                                            text = "👍 ${c.likeCountText}",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = glass.textSecondary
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
}

@Composable
fun ChannelEmptyStateCard(
    message: String,
    modifier: Modifier = Modifier
) {
    val glass = LocalLiquidGlassColors.current
    LiquidGlassCard(
        shape = RoundedCornerShape(20.dp),
        contentPadding = PaddingValues(18.dp),
        modifier = modifier.fillMaxWidth()
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Icon(
                imageVector = Icons.Outlined.Info,
                contentDescription = null,
                tint = glass.textSecondary
            )
            Text(
                text = message,
                style = MaterialTheme.typography.bodyMedium,
                color = glass.textSecondary
            )
        }
    }
}
