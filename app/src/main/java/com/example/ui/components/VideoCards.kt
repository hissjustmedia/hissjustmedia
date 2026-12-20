package com.example.ui.components

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.graphics.drawable.BitmapDrawable
import android.widget.Toast
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.ui.res.painterResource
import com.example.R
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.InlineTextContent
import androidx.compose.foundation.text.appendInlineContent
import androidx.compose.material.icons.Icons
import com.example.ui.icons.automirrored.filled.PlaylistPlay
import androidx.compose.material.icons.filled.CheckCircle
import com.example.ui.icons.filled.FiberManualRecord
import com.example.ui.icons.filled.Link
import com.example.ui.icons.filled.MoreHoriz
import androidx.compose.material.icons.filled.MoreVert
import com.example.ui.icons.filled.MusicNote
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.outlined.AccountCircle
import com.example.ui.icons.outlined.ContentCopy
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.Placeholder
import androidx.compose.ui.text.PlaceholderVerticalAlign
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import coil.request.ImageRequest
import com.example.data.model.ChannelItemModel
import com.example.data.model.CommunityPostModel
import com.example.data.model.PlaylistItemModel
import com.example.data.model.VideoItem
import com.example.ui.theme.LiveRed
import com.example.ui.theme.LocalAppStrings
import com.example.ui.theme.LocalLiquidGlassColors
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@Composable
fun ChannelBadgeIcon(
    isOfficialArtistChannel: Boolean,
    isVerified: Boolean = false,
    size: Dp = 14.dp,
    forceDarkBackground: Boolean = false,
    modifier: Modifier = Modifier
) {
    val useDarkBadge = forceDarkBackground || LocalLiquidGlassColors.current.isDark
    if (isOfficialArtistChannel) {
        Spacer(modifier = Modifier.width(4.dp))
        Image(
            painter = painterResource(
                id = if (useDarkBadge) R.drawable.ic_oac_badge_dark else R.drawable.ic_oac_badge_light
            ),
            contentDescription = "Official Artist Channel",
            contentScale = ContentScale.Fit,
            modifier = modifier
                .size(size)
                .testTag("oac_verified_badge")
        )
    } else if (isVerified) {
        Spacer(modifier = Modifier.width(4.dp))
        Image(
            painter = painterResource(
                id = if (useDarkBadge) R.drawable.ic_official_channel_verified_dark
                else R.drawable.ic_official_channel_verified_light
            ),
            contentDescription = "Rəsmi kanal",
            contentScale = ContentScale.Fit,
            modifier = modifier
                .size(size)
                .testTag("official_channel_verified_badge")
        )
    }
}

@Composable
fun VideoPreviewMoreMenuButton(
    video: VideoItem,
    onPlay: () -> Unit,
    modifier: Modifier = Modifier,
    onChannelClick: (() -> Unit)? = null,
    iconTint: Color = LocalLiquidGlassColors.current.textSecondary,
    iconSize: Dp = 18.dp,
    buttonSize: Dp = 32.dp,
    buttonTestTag: String = "video_more_${video.id}"
) {
    val strings = LocalAppStrings.current
    val context = LocalContext.current
    var showMenu by remember { mutableStateOf(false) }

    val videoShareUrl = remember(video.id, video.url) {
        video.url.takeIf { it.isNotBlank() } ?: "https://www.youtube.com/watch?v=${video.id}"
    }

    Box(modifier = modifier) {
        Box(
            modifier = Modifier
                .size(buttonSize)
                .minimumInteractiveComponentSize()
                .clip(CircleShape)
                .clickable { showMenu = true }
                .testTag(buttonTestTag),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = Icons.Filled.MoreVert,
                contentDescription = strings.moreOptions,
                tint = iconTint,
                modifier = Modifier.size(iconSize)
            )
        }

        DropdownMenu(
            expanded = showMenu,
            onDismissRequest = { showMenu = false }
        ) {
            DropdownMenuItem(
                text = { Text("Oxut") },
                leadingIcon = {
                    Icon(Icons.Filled.PlayArrow, contentDescription = null)
                },
                onClick = {
                    showMenu = false
                    onPlay()
                }
            )
            if (onChannelClick != null && video.channelUrl.isNotBlank()) {
                DropdownMenuItem(
                    text = { Text("Kanalı aç") },
                    leadingIcon = {
                        Icon(Icons.Outlined.AccountCircle, contentDescription = null)
                    },
                    onClick = {
                        showMenu = false
                        onChannelClick()
                    }
                )
            }
            DropdownMenuItem(
                text = { Text(strings.share) },
                leadingIcon = {
                    Icon(Icons.Filled.Share, contentDescription = null)
                },
                onClick = {
                    showMenu = false
                    val sendIntent = Intent(Intent.ACTION_SEND).apply {
                        type = "text/plain"
                        putExtra(Intent.EXTRA_TEXT, "${video.title}\n$videoShareUrl")
                    }
                    context.startActivity(Intent.createChooser(sendIntent, strings.share))
                }
            )
            DropdownMenuItem(
                text = { Text("Linki kopyala") },
                leadingIcon = {
                    Icon(Icons.Outlined.ContentCopy, contentDescription = null)
                },
                onClick = {
                    showMenu = false
                    val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                    cm?.setPrimaryClip(ClipData.newPlainText("video_url", videoShareUrl))
                    Toast.makeText(context, "Link kopyalandı", Toast.LENGTH_SHORT).show()
                }
            )
        }
    }
}

@Composable
fun GlassVideoCard(
    video: VideoItem,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    badgeLabel: String? = null,
    rankNumber: Int? = null,
    showMusicNoteOnDuration: Boolean = false,
    inlineChannelMeta: Boolean = true,
    onChannelClick: (() -> Unit)? = null
) {
    val glass = LocalLiquidGlassColors.current
    val strings = LocalAppStrings.current
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val cacheKey = video.id.ifBlank { video.thumbnailUrl }
    val initialRatio = remember(cacheKey, video.aspectRatio, video.isTopicMusic) {
        video.aspectRatio?.takeIf { it > 0f }
            ?: if (video.isTopicMusic) 1f
            else ThumbnailAspectRatioCache.get(cacheKey)
            ?: (16f / 9f)
    }
    var mediaAspectRatio by remember(cacheKey) { mutableFloatStateOf(initialRatio) }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .testTag("video_card_${video.id}")
    ) {
        BoxWithConstraints(
            modifier = Modifier
                .fillMaxWidth()
                .background(Color.Black)
        ) {
                val safeAspect = mediaAspectRatio.coerceIn(0.5f, 2.4f)
                val maxPreviewHeight = 430.dp
                val fitsWidth = (maxWidth / safeAspect) <= maxPreviewHeight

                Box(
                    modifier = if (fitsWidth) {
                        Modifier
                            .fillMaxWidth()
                            .aspectRatio(safeAspect)
                    } else {
                        Modifier
                            .fillMaxWidth()
                            .height(maxPreviewHeight)
                    },
                    contentAlignment = Alignment.Center
                ) {
                    val needsSoftwareScan = remember(cacheKey, video.aspectRatio, video.isTopicMusic) {
                        video.aspectRatio == null && !video.isTopicMusic && ThumbnailAspectRatioCache.get(cacheKey) == null
                    }
                    val imageRequest = remember(video.thumbnailUrl, needsSoftwareScan) {
                        ImageRequest.Builder(context)
                            .data(video.thumbnailUrl)
                            .allowHardware(!needsSoftwareScan)
                            .crossfade(120)
                            .build()
                    }
                    AsyncImage(
                        model = imageRequest,
                        contentDescription = video.title,
                        contentScale = ContentScale.Crop,
                        onSuccess = { success ->
                            val bmp = (success.result.drawable as? BitmapDrawable)?.bitmap
                            if (bmp != null && video.aspectRatio == null) {
                                val cached = ThumbnailAspectRatioCache.get(cacheKey)
                                if (cached != null) {
                                    mediaAspectRatio = cached
                                } else {
                                    scope.launch {
                                        val detected = withContext(Dispatchers.Default) {
                                            ThumbnailAspectRatioCache.detectFromBitmap(
                                                bitmap = bmp,
                                                isTopicHint = video.isTopicMusic
                                            )
                                        }
                                        ThumbnailAspectRatioCache.put(cacheKey, detected)
                                        mediaAspectRatio = detected
                                    }
                                }
                            }
                        },
                        modifier = if (fitsWidth) {
                            Modifier.fillMaxSize()
                        } else {
                            Modifier
                                .fillMaxHeight()
                                .aspectRatio(safeAspect)
                        }
                    )

                    // Top-left category / rank badge (shown only if explicitly provided)
                    if (rankNumber != null) {
                        Box(
                            modifier = Modifier
                                .align(Alignment.TopStart)
                                .padding(8.dp)
                                .clip(RoundedCornerShape(4.dp))
                                .background(MaterialTheme.colorScheme.primary)
                                .padding(horizontal = 8.dp, vertical = 3.dp)
                        ) {
                            Text(
                                text = "#$rankNumber",
                                style = MaterialTheme.typography.labelLarge,
                                color = MaterialTheme.colorScheme.onPrimary,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    } else if (!badgeLabel.isNullOrBlank()) {
                        Box(
                            modifier = Modifier
                                .align(Alignment.TopStart)
                                .padding(8.dp)
                                .clip(RoundedCornerShape(4.dp))
                                .background(Color.Black.copy(alpha = 0.78f))
                                .padding(horizontal = 8.dp, vertical = 3.dp)
                        ) {
                            Text(
                                text = badgeLabel,
                                style = MaterialTheme.typography.labelSmall,
                                color = Color.White
                            )
                        }
                    }

                    // Bottom-right duration or LIVE pill
                    if (video.durationText.isNotBlank() || video.isLive) {
                        Row(
                            modifier = Modifier
                                .align(Alignment.BottomEnd)
                                .padding(8.dp)
                                .clip(RoundedCornerShape(4.dp))
                                .background(
                                    if (video.isLive) LiveRed
                                    else Color.Black.copy(alpha = 0.8f)
                                )
                                .padding(horizontal = 6.dp, vertical = 2.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            if (video.isLive) {
                                Icon(
                                    imageVector = Icons.Filled.FiberManualRecord,
                                    contentDescription = null,
                                    tint = Color.White,
                                    modifier = Modifier.size(8.dp)
                                )
                                Spacer(modifier = Modifier.width(4.dp))
                            } else if (showMusicNoteOnDuration && video.isMusicVideo && video.durationText.isNotBlank()) {
                                Icon(
                                    imageVector = Icons.Filled.MusicNote,
                                    contentDescription = null,
                                    tint = Color.White,
                                    modifier = Modifier.size(12.dp)
                                )
                                Spacer(modifier = Modifier.width(3.dp))
                            }
                            Text(
                                text = if (video.isLive) strings.liveBadge else video.durationText,
                                style = MaterialTheme.typography.labelMedium,
                                color = Color.White,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(10.dp))

            val hasClickableChannel = onChannelClick != null && video.channelUrl.isNotBlank()
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 12.dp, end = 4.dp, bottom = 10.dp),
                verticalAlignment = Alignment.Top
            ) {
                val avatarModifier = Modifier
                    .size(36.dp)
                    .clip(CircleShape)
                    .then(
                        if (hasClickableChannel) {
                            Modifier.clickable { onChannelClick?.invoke() }
                        } else Modifier
                    )

                if (video.channelAvatarUrl.isNotBlank()) {
                    AsyncImage(
                        model = video.channelAvatarUrl,
                        contentDescription = video.channelName,
                        contentScale = ContentScale.Crop,
                        modifier = avatarModifier.background(MaterialTheme.colorScheme.surfaceVariant)
                    )
                } else {
                    Box(
                        modifier = avatarModifier.background(MaterialTheme.colorScheme.primaryContainer),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = video.channelName.firstOrNull()?.uppercase() ?: "Y",
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onPrimaryContainer
                        )
                    }
                }

                Spacer(modifier = Modifier.width(12.dp))

                Column(modifier = Modifier.weight(1f)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.Top
                    ) {
                        Text(
                            text = video.title,
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Medium,
                            color = glass.textPrimary,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f)
                        )
                        Spacer(modifier = Modifier.width(2.dp))
                        VideoPreviewMoreMenuButton(
                            video = video,
                            onPlay = onClick,
                            onChannelClick = onChannelClick,
                            iconTint = glass.textPrimary.copy(alpha = 0.85f),
                            iconSize = 18.dp,
                            buttonSize = 30.dp,
                            buttonTestTag = "video_more_${video.id}"
                        )
                    }
                    if (inlineChannelMeta) {
                        val badgeInlineId = "channel_badge_inline"
                        val hasBadge = video.isOfficialArtistChannel || video.isVerified
                        val inlineMetaText = remember(
                            video.channelName,
                            hasBadge,
                            video.viewCountText,
                            video.uploadDateText
                        ) {
                            buildAnnotatedString {
                                var hasContent = false
                                if (video.channelName.isNotBlank()) {
                                    append(video.channelName)
                                    if (hasBadge) {
                                        appendInlineContent(badgeInlineId, "[badge]")
                                    }
                                    hasContent = true
                                }
                                val viewsText = video.viewCountText.takeIf { it.isNotBlank() }
                                if (viewsText != null) {
                                    if (hasContent) appendSmallMetaDot()
                                    append(viewsText)
                                    hasContent = true
                                }
                                val dateText = video.uploadDateText.takeIf { it.isNotBlank() }
                                if (dateText != null) {
                                    if (hasContent) appendSmallMetaDot()
                                    append(dateText)
                                }
                            }
                        }
                        val inlineContent = remember(
                            video.isOfficialArtistChannel,
                            video.isVerified,
                            glass.isDark
                        ) {
                            if (video.isOfficialArtistChannel || video.isVerified) {
                                mapOf(
                                    badgeInlineId to InlineTextContent(
                                        placeholder = Placeholder(
                                            width = 18.sp,
                                            height = 14.sp,
                                            placeholderVerticalAlign = PlaceholderVerticalAlign.Center
                                        )
                                    ) {
                                        Box(
                                            modifier = Modifier.fillMaxSize(),
                                            contentAlignment = Alignment.Center
                                        ) {
                                            ChannelBadgeIcon(
                                                isOfficialArtistChannel = video.isOfficialArtistChannel,
                                                isVerified = video.isVerified,
                                                size = 13.dp
                                            )
                                        }
                                    }
                                )
                            } else emptyMap()
                        }
                        if (inlineMetaText.text.isNotBlank()) {
                            Spacer(modifier = Modifier.height(3.dp))
                            Text(
                                text = inlineMetaText,
                                inlineContent = inlineContent,
                                style = MaterialTheme.typography.bodySmall,
                                color = glass.textSecondary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .then(
                                        if (hasClickableChannel) {
                                            Modifier.clickable { onChannelClick?.invoke() }
                                        } else Modifier
                                    )
                                    .testTag("video_channel_name_${video.id}")
                            )
                        }
                    } else {
                        if (video.channelName.isNotBlank()) {
                            Spacer(modifier = Modifier.height(3.dp))
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier
                                    .then(
                                        if (hasClickableChannel) {
                                            Modifier.clickable { onChannelClick?.invoke() }
                                        } else Modifier
                                    )
                                    .testTag("video_channel_name_${video.id}")
                            ) {
                                Text(
                                    text = video.channelName,
                                    style = MaterialTheme.typography.labelLarge,
                                    fontWeight = FontWeight.Medium,
                                    color = glass.textPrimary.copy(alpha = 0.88f),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f, fill = false)
                                )
                                ChannelBadgeIcon(
                                    isOfficialArtistChannel = video.isOfficialArtistChannel,
                                    isVerified = video.isVerified,
                                    size = 14.dp
                                )
                            }
                        }
                        val tailMeta = joinWithSmallDots(
                            listOfNotNull(
                                video.viewCountText.takeIf { it.isNotBlank() },
                                video.uploadDateText.takeIf { it.isNotBlank() }
                            )
                        )
                        if (tailMeta.text.isNotBlank()) {
                            Spacer(modifier = Modifier.height(1.dp))
                            Text(
                                text = tailMeta,
                                style = MaterialTheme.typography.bodySmall,
                                color = glass.textSecondary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
        }
    }
}

@Composable
fun GlassCompactVideoRow(
    video: VideoItem,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    rankNumber: Int? = null,
    onChannelClick: (() -> Unit)? = null
) {
    val glass = LocalLiquidGlassColors.current
    val strings = LocalAppStrings.current
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val cacheKey = video.id.ifBlank { video.thumbnailUrl }
    val initialRatio = remember(cacheKey, video.aspectRatio, video.isTopicMusic) {
        video.aspectRatio?.takeIf { it > 0f }
            ?: if (video.isTopicMusic) 1f
            else ThumbnailAspectRatioCache.get(cacheKey)
            ?: (16f / 9f)
    }
    var mediaAspectRatio by remember(cacheKey) { mutableFloatStateOf(initialRatio) }
    val safeCompactAspect = mediaAspectRatio.coerceIn(0.75f, 2.2f)

    Row(
        modifier = modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(vertical = 4.dp)
            .testTag("compact_video_${video.id}"),
        verticalAlignment = Alignment.CenterVertically
    ) {
            if (rankNumber != null) {
                Text(
                    text = "$rankNumber",
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.primary,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.width(28.dp)
                )
            }
            Box(
                modifier = Modifier
                    .height(82.dp)
                    .aspectRatio(safeCompactAspect)
                    .clip(RoundedCornerShape(12.dp))
                    .background(MaterialTheme.colorScheme.surfaceVariant)
            ) {
                val needsSoftwareScan = remember(cacheKey, video.aspectRatio, video.isTopicMusic) {
                    video.aspectRatio == null && !video.isTopicMusic && ThumbnailAspectRatioCache.get(cacheKey) == null
                }
                val imageRequest = remember(video.thumbnailUrl, needsSoftwareScan) {
                    ImageRequest.Builder(context)
                        .data(video.thumbnailUrl)
                        .allowHardware(!needsSoftwareScan)
                        .crossfade(120)
                        .build()
                }
                AsyncImage(
                    model = imageRequest,
                    contentDescription = video.title,
                    contentScale = ContentScale.Crop,
                    onSuccess = { success ->
                        val bmp = (success.result.drawable as? BitmapDrawable)?.bitmap
                        if (bmp != null && video.aspectRatio == null) {
                            val cached = ThumbnailAspectRatioCache.get(cacheKey)
                            if (cached != null) {
                                mediaAspectRatio = cached
                            } else {
                                scope.launch {
                                    val detected = withContext(Dispatchers.Default) {
                                        ThumbnailAspectRatioCache.detectFromBitmap(
                                            bitmap = bmp,
                                            isTopicHint = video.isTopicMusic
                                        )
                                    }
                                    ThumbnailAspectRatioCache.put(cacheKey, detected)
                                    mediaAspectRatio = detected
                                }
                            }
                        }
                    },
                    modifier = Modifier.fillMaxSize()
                )
                if (video.durationText.isNotBlank()) {
                    Box(
                        modifier = Modifier
                            .align(Alignment.BottomEnd)
                            .padding(5.dp)
                            .clip(RoundedCornerShape(6.dp))
                            .background(if (video.isLive) LiveRed else Color.Black.copy(alpha = 0.72f))
                            .padding(horizontal = 5.dp, vertical = 2.dp)
                    ) {
                        Text(
                            text = if (video.isLive) strings.liveBadge else video.durationText,
                            style = MaterialTheme.typography.labelSmall,
                            color = Color.White
                        )
                    }
                }
            }
            Spacer(modifier = Modifier.width(10.dp))
            Column(modifier = Modifier.weight(1f)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.Top
                ) {
                    Text(
                        text = video.title,
                        style = MaterialTheme.typography.titleSmall,
                        color = glass.textPrimary,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                    Spacer(modifier = Modifier.width(2.dp))
                    VideoPreviewMoreMenuButton(
                        video = video,
                        onPlay = onClick,
                        onChannelClick = onChannelClick,
                        iconTint = glass.textSecondary,
                        iconSize = 18.dp,
                        buttonSize = 28.dp,
                        buttonTestTag = "compact_video_more_${video.id}"
                    )
                }
                if (video.channelName.isNotBlank()) {
                    Spacer(modifier = Modifier.height(3.dp))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            text = video.channelName,
                            style = MaterialTheme.typography.labelMedium,
                            color = glass.textPrimary.copy(alpha = 0.85f),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f, fill = false)
                        )
                        ChannelBadgeIcon(
                            isOfficialArtistChannel = video.isOfficialArtistChannel,
                            isVerified = video.isVerified,
                            size = 13.dp
                        )
                    }
                }
                val compactMeta = joinWithSmallDots(
                    listOfNotNull(
                        video.viewCountText.takeIf { it.isNotBlank() },
                        video.uploadDateText.takeIf { it.isNotBlank() }
                    )
                )
                if (compactMeta.text.isNotBlank()) {
                    Text(
                        text = compactMeta,
                        style = MaterialTheme.typography.bodySmall,
                        color = glass.textSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
        }
    }
}

@Composable
fun GlassMusicTrackCard(
    video: VideoItem,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    onChannelClick: (() -> Unit)? = null
) {
    val glass = LocalLiquidGlassColors.current
    val strings = LocalAppStrings.current
    Column(
        modifier = modifier
            .width(176.dp)
            .clickable(onClick = onClick)
            .testTag("music_card_${video.id}")
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(1f)
                .clip(RoundedCornerShape(10.dp))
                .background(MaterialTheme.colorScheme.surfaceVariant)
        ) {
            AsyncImage(
                model = video.thumbnailUrl,
                contentDescription = video.title,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize()
            )
            if (video.isTopicMusic) {
                Box(
                    modifier = Modifier
                        .align(Alignment.TopStart)
                        .padding(6.dp)
                        .clip(RoundedCornerShape(4.dp))
                        .background(Color.Black.copy(alpha = 0.78f))
                        .padding(horizontal = 6.dp, vertical = 2.dp)
                ) {
                    Text(
                        text = "Topic",
                        style = MaterialTheme.typography.labelSmall,
                        color = Color.White,
                        fontWeight = FontWeight.SemiBold
                    )
                }
            }
            if (video.durationText.isNotBlank()) {
                Box(
                    modifier = Modifier
                        .align(Alignment.BottomStart)
                        .padding(6.dp)
                        .clip(RoundedCornerShape(4.dp))
                        .background(Color.Black.copy(alpha = 0.8f))
                        .padding(horizontal = 6.dp, vertical = 2.dp)
                ) {
                    Text(
                        text = video.durationText,
                        style = MaterialTheme.typography.labelSmall,
                        color = Color.White,
                        fontWeight = FontWeight.Medium
                    )
                }
            }
            Box(
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .padding(6.dp)
                    .size(32.dp)
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.primary),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Filled.PlayArrow,
                    contentDescription = strings.play,
                    tint = Color.White,
                    modifier = Modifier.size(18.dp)
                )
            }
        }
            Spacer(modifier = Modifier.height(8.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.Top
            ) {
                Text(
                    text = video.title,
                    style = MaterialTheme.typography.titleSmall,
                    color = glass.textPrimary,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
                Spacer(modifier = Modifier.width(2.dp))
                VideoPreviewMoreMenuButton(
                    video = video,
                    onPlay = onClick,
                    onChannelClick = onChannelClick,
                    iconTint = glass.textSecondary,
                    iconSize = 17.dp,
                    buttonSize = 28.dp,
                    buttonTestTag = "music_card_more_${video.id}"
                )
            }
            Spacer(modifier = Modifier.height(2.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    imageVector = Icons.Filled.MusicNote,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.secondary,
                    modifier = Modifier.size(12.dp)
                )
                Spacer(modifier = Modifier.width(3.dp))
                Text(
                    text = video.channelName,
                    style = MaterialTheme.typography.bodySmall,
                    color = glass.textSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false)
                )
                ChannelBadgeIcon(
                    isOfficialArtistChannel = video.isOfficialArtistChannel && !video.isTopicMusic,
                    isVerified = video.isVerified,
                    size = 12.dp
                )
            }
            if (video.albumName.isNotBlank()) {
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = video.albumName,
                    style = MaterialTheme.typography.labelSmall,
                    color = glass.textSecondary.copy(alpha = 0.8f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
    }
}

@Composable
fun GlassMusicSongRow(
    video: VideoItem,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    onChannelClick: (() -> Unit)? = null
) {
    val glass = LocalLiquidGlassColors.current
    Row(
        modifier = modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(vertical = 6.dp)
            .testTag("music_song_row_${video.id}"),
        verticalAlignment = Alignment.CenterVertically
    ) {
            Box(
                modifier = Modifier
                    .size(58.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(MaterialTheme.colorScheme.surfaceVariant)
            ) {
                AsyncImage(
                    model = video.thumbnailUrl,
                    contentDescription = video.title,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize()
                )
            }
            Spacer(modifier = Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = video.title,
                        style = MaterialTheme.typography.titleSmall,
                        color = glass.textPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                    Spacer(modifier = Modifier.width(2.dp))
                    VideoPreviewMoreMenuButton(
                        video = video,
                        onPlay = onClick,
                        onChannelClick = onChannelClick,
                        iconTint = glass.textSecondary,
                        iconSize = 18.dp,
                        buttonSize = 28.dp,
                        buttonTestTag = "music_song_more_${video.id}"
                    )
                }
                Spacer(modifier = Modifier.height(2.dp))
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
                        isOfficialArtistChannel = video.isOfficialArtistChannel && !video.isTopicMusic,
                        isVerified = video.isVerified,
                        size = 13.dp
                    )
                }
                if (video.albumName.isNotBlank()) {
                    Text(
                        text = video.albumName,
                        style = MaterialTheme.typography.labelSmall,
                        color = glass.textSecondary.copy(alpha = 0.8f),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
            if (video.durationText.isNotBlank()) {
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = video.durationText,
                    style = MaterialTheme.typography.labelMedium,
                    color = glass.textSecondary,
                    fontWeight = FontWeight.Medium
                )
        }
    }
}

@Composable
fun GlassPlaylistCard(
    playlist: PlaylistItemModel,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val glass = LocalLiquidGlassColors.current
    val strings = LocalAppStrings.current
    Row(
        modifier = modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(vertical = 6.dp)
            .testTag("playlist_card_${playlist.id}"),
        verticalAlignment = Alignment.CenterVertically
    ) {
            Box(
                modifier = Modifier
                    .width(142.dp)
                    .aspectRatio(16f / 9f)
                    .clip(RoundedCornerShape(14.dp))
                    .background(MaterialTheme.colorScheme.surfaceVariant)
            ) {
                AsyncImage(
                    model = playlist.thumbnailUrl,
                    contentDescription = playlist.title,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize()
                )
                Row(
                    modifier = Modifier
                        .align(Alignment.BottomEnd)
                        .padding(6.dp)
                        .clip(RoundedCornerShape(8.dp))
                        .background(
                            if (playlist.isMix) MaterialTheme.colorScheme.primary.copy(alpha = 0.86f)
                            else Color.Black.copy(alpha = 0.72f)
                        )
                        .padding(horizontal = 7.dp, vertical = 3.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = if (playlist.isMix) Icons.Filled.MusicNote else Icons.AutoMirrored.Filled.PlaylistPlay,
                        contentDescription = null,
                        tint = Color.White,
                        modifier = Modifier.size(14.dp)
                    )
                    Spacer(modifier = Modifier.width(3.dp))
                    when {
                        playlist.isMix && playlist.streamCount > 0 -> {
                            Text(
                                text = joinWithSmallDots(listOf(strings.mixBadge, playlist.streamCount.toString())),
                                style = MaterialTheme.typography.labelSmall,
                                color = Color.White,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                        playlist.isMix -> {
                            Text(
                                text = strings.mixBadge,
                                style = MaterialTheme.typography.labelSmall,
                                color = Color.White,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                        playlist.streamCount > 0 -> {
                            Text(
                                text = "${playlist.streamCount} ${strings.videosSuffix}",
                                style = MaterialTheme.typography.labelSmall,
                                color = Color.White,
                                fontWeight = FontWeight.Normal
                            )
                        }
                        else -> {
                            Text(
                                text = strings.playlistBadge,
                                style = MaterialTheme.typography.labelSmall,
                                color = Color.White,
                                fontWeight = FontWeight.Normal
                            )
                        }
                    }
                }
            }
            Spacer(modifier = Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = playlist.title,
                    style = MaterialTheme.typography.titleMedium,
                    color = glass.textPrimary,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(modifier = Modifier.height(4.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = playlist.uploaderName.ifBlank {
                            if (playlist.isMix) strings.tracksMixHint else "YouTube ${strings.playlistBadge}"
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = glass.textSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false)
                    )
                    ChannelBadgeIcon(
                        isOfficialArtistChannel = playlist.isOfficialArtistChannel,
                        isVerified = playlist.isVerified,
                        size = 13.dp
                    )
                }
        }
    }
}

@Composable
fun GlassChannelCard(
    channel: ChannelItemModel,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val glass = LocalLiquidGlassColors.current
    Row(
        modifier = modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(vertical = 8.dp)
            .testTag("channel_card_${channel.name}"),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
            if (channel.avatarUrl.isNotBlank()) {
                AsyncImage(
                    model = channel.avatarUrl,
                    contentDescription = channel.name,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier
                        .size(54.dp)
                        .clip(CircleShape)
                        .background(MaterialTheme.colorScheme.surfaceVariant)
                )
            } else {
                Box(
                    modifier = Modifier
                        .size(54.dp)
                        .clip(CircleShape)
                        .background(MaterialTheme.colorScheme.primaryContainer),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = channel.name.firstOrNull()?.uppercase() ?: "Y",
                        style = MaterialTheme.typography.titleLarge,
                        color = MaterialTheme.colorScheme.onPrimaryContainer
                    )
                }
            }
            Column(modifier = Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = channel.name.ifBlank { channel.handle.ifBlank { "YouTube Kanalı" } },
                        style = MaterialTheme.typography.titleMedium,
                        color = glass.textPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false)
                    )
                    ChannelBadgeIcon(
                        isOfficialArtistChannel = channel.isOfficialArtistChannel,
                        isVerified = channel.isVerified,
                        size = 15.dp
                    )
                }
                val channelMeta = joinWithSmallDots(
                    listOfNotNull(
                        channel.handle.takeIf { it.isNotBlank() },
                        channel.subscriberCountText.takeIf { it.isNotBlank() }
                    )
                )
                if (channelMeta.text.isNotBlank()) {
                    Text(
                        text = channelMeta,
                        style = MaterialTheme.typography.bodySmall,
                        color = glass.textSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                if (channel.description.isNotBlank()) {
                    Text(
                        text = channel.description,
                        style = MaterialTheme.typography.bodySmall,
                        color = glass.textSecondary.copy(alpha = 0.8f),
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                }
        }
    }
}

@Composable
fun GlassCommunityPostCard(
    post: CommunityPostModel,
    onOpenLinkedVideo: (VideoItem) -> Unit,
    onOpenChannel: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val glass = LocalLiquidGlassColors.current
    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(vertical = 10.dp)
            .testTag("community_post_${post.id}")
    ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable(enabled = post.channelUrl.isNotBlank()) {
                        onOpenChannel(post.channelUrl)
                    },
                verticalAlignment = Alignment.CenterVertically
            ) {
                AsyncImage(
                    model = post.authorAvatarUrl,
                    contentDescription = post.authorName,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier
                        .size(38.dp)
                        .clip(CircleShape)
                        .background(MaterialTheme.colorScheme.surfaceVariant)
                )
                Spacer(modifier = Modifier.width(10.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            text = post.authorName.ifBlank { "YouTube Kanalı" },
                            style = MaterialTheme.typography.titleSmall,
                            color = glass.textPrimary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f, fill = false)
                        )
                        ChannelBadgeIcon(
                            isOfficialArtistChannel = post.isOfficialArtistChannel,
                            isVerified = post.isAuthorVerified,
                            size = 13.dp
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
                    color = glass.textPrimary,
                    maxLines = 6,
                    overflow = TextOverflow.Ellipsis
                )
            }

            if (post.linkedVideo != null) {
                Spacer(modifier = Modifier.height(10.dp))
                if (!post.extractedVideoUrl.isNullOrBlank()) {
                    Row(
                        modifier = Modifier
                            .clip(RoundedCornerShape(10.dp))
                            .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.14f))
                            .clickable {
                                com.example.link.YouTubeDeepLinkManager.openInternal(post.extractedVideoUrl)
                            }
                            .padding(horizontal = 8.dp, vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Link,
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
    }
}

@Composable
fun GlassHomeShortsShelf(
    shorts: List<VideoItem>,
    onOpenShort: (VideoItem) -> Unit,
    modifier: Modifier = Modifier
) {
    val displayed = shorts.take(2)
    if (displayed.isEmpty()) return
    val glass = LocalLiquidGlassColors.current
    val strings = LocalAppStrings.current

    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(vertical = 4.dp)
            .testTag("home_shorts_shelf")
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.padding(horizontal = 2.dp, vertical = 6.dp)
        ) {
            Image(
                painter = painterResource(R.drawable.ic_shorts_orange),
                contentDescription = strings.shortsTitle,
                modifier = Modifier.size(24.dp)
            )
            Spacer(modifier = Modifier.width(8.dp))
            Text(
                text = strings.shortsTitle,
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold,
                color = glass.textPrimary
            )
        }

        Spacer(modifier = Modifier.height(6.dp))

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            displayed.forEach { shortVideo ->
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .aspectRatio(9f / 16f)
                        .clip(RoundedCornerShape(12.dp))
                        .background(Color.Black)
                        .clickable { onOpenShort(shortVideo) }
                        .testTag("home_short_card_${shortVideo.id}")
                ) {
                    AsyncImage(
                        model = shortVideo.thumbnailUrl,
                        contentDescription = shortVideo.title,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize()
                    )

                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(
                                Brush.verticalGradient(
                                    0.45f to Color.Transparent,
                                    0.78f to Color.Black.copy(alpha = 0.48f),
                                    1.0f to Color.Black.copy(alpha = 0.88f)
                                )
                            )
                    )



                    Text(
                        text = shortVideo.title,
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.SemiBold,
                        color = Color.White,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier
                            .align(Alignment.BottomStart)
                            .padding(horizontal = 10.dp, vertical = 10.dp)
                    )
                }
            }
            if (displayed.size == 1) {
                Spacer(modifier = Modifier.weight(1f))
            }
        }
    }
}

@Composable
fun GlassSearchShortsShelfSection(
    shorts: List<VideoItem>,
    onOpenShort: (VideoItem) -> Unit,
    onOpenChannel: ((String) -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    val displayed = shorts.take(4)
    if (displayed.isEmpty()) return
    val glass = LocalLiquidGlassColors.current
    val strings = LocalAppStrings.current

    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(vertical = 4.dp)
            .testTag("search_shorts_shelf"),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.padding(horizontal = 2.dp, vertical = 2.dp)
        ) {
            Image(
                painter = painterResource(R.drawable.ic_shorts_orange),
                contentDescription = strings.shortsTitle,
                modifier = Modifier.size(22.dp)
            )
            Spacer(modifier = Modifier.width(8.dp))
            Text(
                text = strings.shortsTitle,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                color = glass.textPrimary
            )
        }

        displayed.chunked(2).forEach { rowItems ->
            GlassShortsTwoColumnRow(
                rowItems = rowItems,
                onOpenShort = onOpenShort,
                onOpenChannel = onOpenChannel
            )
        }
    }
}

@Composable
fun GlassShortsTwoColumnRow(
    rowItems: List<VideoItem>,
    onOpenShort: (VideoItem) -> Unit,
    onOpenChannel: ((String) -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        rowItems.take(2).forEach { shortVideo ->
            GlassSearchShortCard(
                video = shortVideo,
                onClick = { onOpenShort(shortVideo) },
                onOpenChannel = onOpenChannel,
                modifier = Modifier.weight(1f)
            )
        }
        if (rowItems.size == 1) {
            Spacer(modifier = Modifier.weight(1f))
        }
    }
}

@Composable
fun GlassSearchShortCard(
    video: VideoItem,
    onClick: () -> Unit,
    onOpenChannel: ((String) -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    val glass = LocalLiquidGlassColors.current
    val strings = LocalAppStrings.current
    val context = LocalContext.current
    var showMenu by remember { mutableStateOf(false) }

    val metaLine = remember(video.viewCountText, video.uploadDateText) {
        joinWithSmallDots(
            listOfNotNull(
                video.viewCountText.takeIf { it.isNotBlank() },
                video.uploadDateText.takeIf { it.isNotBlank() }
            )
        )
    }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .clickable { onClick() }
            .testTag("search_short_card_${video.id}")
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(9f / 16f)
                .clip(RoundedCornerShape(12.dp))
                .background(Color.Black)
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
                            0.46f to Color.Transparent,
                            0.76f to Color.Black.copy(alpha = 0.50f),
                            1.0f to Color.Black.copy(alpha = 0.90f)
                        )
                    )
            )

            Box(
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(4.dp)
            ) {
                Box(
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .clip(CircleShape)
                        .clickable { showMenu = true }
                        .testTag("short_grid_more_${video.id}"),
                    contentAlignment = Alignment.Center
                ) {
                    Box(
                        modifier = Modifier
                            .size(28.dp)
                            .clip(CircleShape)
                            .background(Color.Black.copy(alpha = 0.35f)),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Filled.MoreHoriz,
                            contentDescription = strings.moreOptions,
                            tint = Color.White,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }

                DropdownMenu(
                    expanded = showMenu,
                    onDismissRequest = { showMenu = false }
                ) {
                    DropdownMenuItem(
                        text = { Text("Shorts pleyerində aç") },
                        onClick = {
                            showMenu = false
                            onClick()
                        }
                    )
                    if (video.channelUrl.isNotBlank() && onOpenChannel != null) {
                        DropdownMenuItem(
                            text = { Text("Kanalı aç") },
                            onClick = {
                                showMenu = false
                                onOpenChannel(video.channelUrl)
                            }
                        )
                    }
                    DropdownMenuItem(
                        text = { Text(strings.share) },
                        onClick = {
                            showMenu = false
                            val shortUrl = if (video.url.contains("/shorts/", ignoreCase = true)) {
                                video.url
                            } else {
                                "https://www.youtube.com/shorts/${video.id}"
                            }
                            val send = Intent(Intent.ACTION_SEND).apply {
                                type = "text/plain"
                                putExtra(Intent.EXTRA_TEXT, "${video.title}\n$shortUrl")
                            }
                            context.startActivity(Intent.createChooser(send, strings.share))
                        }
                    )
                }
            }

            Text(
                text = video.title,
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.SemiBold,
                color = Color.White,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier
                    .align(Alignment.BottomStart)
                    .padding(horizontal = 10.dp, vertical = 10.dp)
            )
        }

        Spacer(modifier = Modifier.height(8.dp))

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .then(
                    if (video.channelUrl.isNotBlank() && onOpenChannel != null) {
                        Modifier.clickable { onOpenChannel(video.channelUrl) }
                    } else {
                        Modifier
                    }
                ),
            verticalAlignment = Alignment.CenterVertically
        ) {
            if (video.channelAvatarUrl.isNotBlank()) {
                AsyncImage(
                    model = video.channelAvatarUrl,
                    contentDescription = video.channelName,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier
                        .size(26.dp)
                        .clip(CircleShape)
                        .background(MaterialTheme.colorScheme.surfaceVariant)
                )
            } else {
                Box(
                    modifier = Modifier
                        .size(26.dp)
                        .clip(CircleShape)
                        .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.22f)),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = video.channelName.firstOrNull()?.uppercase() ?: "Y",
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.primary
                    )
                }
            }
            Spacer(modifier = Modifier.width(8.dp))
            Column(modifier = Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = video.channelName.ifBlank { "YouTube Shorts" },
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.Medium,
                        color = glass.textPrimary,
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
                if (metaLine.isNotBlank()) {
                    Text(
                        text = metaLine,
                        style = MaterialTheme.typography.labelSmall,
                        color = glass.textSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
    }
}



