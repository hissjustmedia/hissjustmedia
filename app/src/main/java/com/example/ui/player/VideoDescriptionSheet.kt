package com.example.ui.player

import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import com.example.ui.icons.automirrored.outlined.Comment
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import com.example.ui.icons.outlined.CalendarToday
import androidx.compose.material.icons.outlined.Info
import com.example.ui.icons.outlined.Schedule
import com.example.ui.icons.outlined.ThumbDown
import androidx.compose.material.icons.outlined.ThumbUp
import com.example.ui.icons.outlined.VideoLibrary
import com.example.ui.icons.outlined.Visibility
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.LinkAnnotation
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextLinkStyles
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.example.data.model.AzFormatters
import com.example.data.model.DescriptionParser
import com.example.data.model.DescriptionToken
import com.example.data.model.FeaturedHashtagItem
import com.example.data.model.StreamPlaybackData
import com.example.data.model.TrendingBadgeInfo
import com.example.data.model.TrendingCategory
import com.example.data.model.TrendingRankHelper
import com.example.data.model.VideoItem
import com.example.link.YouTubeDeepLinkManager
import com.example.link.YouTubeLinkParser
import com.example.ui.components.ChannelBadgeIcon
import com.example.ui.components.LiquidGlassButton
import com.example.ui.theme.LocalAppStrings
import com.example.ui.theme.LocalLiquidGlassColors
import kotlinx.coroutines.delay

@Composable
fun VideoDescriptionSheet(
    video: VideoItem,
    stream: StreamPlaybackData?,
    isLiked: Boolean,
    isDislikedLocally: Boolean,
    isSubscribed: Boolean,
    commentsDisabled: Boolean,
    loadedCommentsCount: Int,
    shareCount: Long = 0L,
    countryCode: String = "AZ",
    trendingBadge: TrendingBadgeInfo? = null,
    globalMusicRank: Int? = null,
    onClose: () -> Unit,
    onToggleSubscribe: () -> Unit,
    onOpenChannelVideos: (String) -> Unit,
    onOpenChannelAbout: (String) -> Unit,
    onSearchHashtag: (String) -> Unit,
    onOpenTrendingCategory: (TrendingCategory) -> Unit = {},
    onOpenGlobalMusicChart: () -> Unit = {},
    onSeekTimestampMs: (Long) -> Unit,
    onShareVideo: () -> Unit = {},
    openInstanceKey: Int = 0,
    modifier: Modifier = Modifier
) {
    val glass = LocalLiquidGlassColors.current
    val context = LocalContext.current

    // 1-second UI tick using cached metadata (zero network calls)
    var cachedSecondTick by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(Unit) {
        while (true) {
            val pubMs = stream?.publishedTimestampMs?.takeIf { it > 0L }
                ?: video.publishedTimestampMs.takeIf { it > 0L }
                ?: -1L
            val ageMs = if (pubMs > 0L) System.currentTimeMillis() - pubMs else Long.MAX_VALUE
            val intervalMs = if (ageMs in 0..120_000L) 1000L else 60_000L
            delay(intervalMs)
            cachedSecondTick = System.currentTimeMillis()
        }
    }
    val zoneId = remember(countryCode) {
        DescriptionParser.zoneIdForCountry(countryCode)
    }

    val title = stream?.title?.ifBlank { video.title } ?: video.title
    val rawDescription = stream?.description?.ifBlank { video.fullDescription.ifBlank { video.shortDescription } }
        ?: video.fullDescription.ifBlank { video.shortDescription }
    val cleanDescription = remember(rawDescription) {
        DescriptionParser.cleanDescriptionHtml(rawDescription)
    }
    val featuredHashtags = remember(cleanDescription, stream?.featuredHashtags) {
        (stream?.featuredHashtags.orEmpty() + DescriptionParser.extractFeaturedHashtags(cleanDescription, maxCount = 3))
            .filterNot { TrendingRankHelper.isGlobalChartHashtag(it) }
            .distinctBy { it.lowercase() }
            .take(3)
    }

    val effectiveViewCount = stream?.viewCount?.takeIf { it >= 0L }
        ?: video.viewCount.takeIf { it >= 0L }
        ?: -1L
    val effectiveLikes = stream?.likeCount?.takeIf { it >= 0L }
        ?: video.likeCount.takeIf { it >= 0L }
        ?: -1L
    val effectiveDislikes = stream?.dislikeCount?.takeIf { it >= 0L }
        ?: video.dislikeCount.takeIf { it >= 0L }
        ?: -1L
    val effectiveComments = stream?.commentCount?.takeIf { it >= 0L }
        ?: video.commentCount.takeIf { it >= 0L }
        ?: -1L

    val publishedTimestampMs = stream?.publishedTimestampMs?.takeIf { it > 0L }
        ?: video.publishedTimestampMs.takeIf { it > 0L }
        ?: -1L
    val hasExactPublishTime = (stream?.hasExactPublishTime == true && (stream.publishedTimestampMs > 0L)) ||
        (video.hasExactPublishTime && video.publishedTimestampMs > 0L)
    val fallbackDateText = stream?.uploadDateText?.ifBlank { video.uploadDateText }
        ?: video.uploadDateText
    val isLive = stream?.isLive ?: video.isLive

    val channelName = stream?.channelName?.ifBlank { video.channelName } ?: video.channelName
    val channelAvatar = stream?.channelAvatarUrl?.ifBlank { video.channelAvatarUrl } ?: video.channelAvatarUrl
    val channelUrl = stream?.channelUrl?.ifBlank { video.channelUrl } ?: video.channelUrl
    val subscriberCount = stream?.subscriberCount ?: -1L
    val isVerified = stream?.isChannelVerified ?: video.isVerified
    val isOfficialArtist = stream?.isOfficialArtistChannel ?: video.isOfficialArtistChannel

    val sheetBackground = if (glass.isDark) Color(0xFF0F131D) else Color(0xFFF6F8FC)
    val cardSurface = if (glass.isDark) Color(0xFF1A2030) else Color(0xFFFFFFFF)
    val cardBorder = if (glass.isDark) Color(0x24FFFFFF) else Color(0x1A0F172A)
    val linkBlue = if (glass.isDark) Color(0xFF3EA6FF) else Color(0xFF065FD4)

    var dragAccumulated by remember { mutableFloatStateOf(0f) }

    Surface(
        modifier = modifier
            .fillMaxSize()
            .testTag("video_description_sheet"),
        color = sheetBackground
    ) {
        Column(modifier = Modifier.fillMaxSize()) {
            // Sheet Top Drag Handle & Header Bar
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .pointerInput(Unit) {
                        detectVerticalDragGestures(
                            onDragStart = { dragAccumulated = 0f },
                            onDragEnd = {
                                if (dragAccumulated > 90f) {
                                    onClose()
                                }
                                dragAccumulated = 0f
                            },
                            onDragCancel = { dragAccumulated = 0f }
                        ) { _, dragAmount ->
                            if (dragAmount > 0f) {
                                dragAccumulated += dragAmount
                            }
                        }
                    }
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 8.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Box(
                        modifier = Modifier
                            .width(38.dp)
                            .height(4.dp)
                            .clip(RoundedCornerShape(50))
                            .background(glass.textSecondary.copy(alpha = 0.4f))
                    )
                }

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = 16.dp, end = 6.dp, top = 4.dp, bottom = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = "Təsvir",
                        style = TextStyle(
                            fontFamily = FontFamily.SansSerif,
                            fontWeight = FontWeight.Bold,
                            fontSize = 20.sp,
                            lineHeight = 26.sp
                        ),
                        color = glass.textPrimary
                    )
                    IconButton(
                        onClick = onClose,
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("description_close_button")
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Close,
                            contentDescription = "Təsviri bağla",
                            tint = glass.textPrimary
                        )
                    }
                }
            }

            HorizontalDivider(color = cardBorder)

            // Scrollable Content
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 16.dp, vertical = 14.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                // Video Title
                Text(
                    text = title,
                    style = TextStyle(
                        fontFamily = FontFamily.SansSerif,
                        fontWeight = FontWeight.Bold,
                        fontSize = 18.sp,
                        lineHeight = 24.sp
                    ),
                    color = glass.textPrimary
                )

                // 1. Video statistikası (Bəyənmələr, Baxış sayı, Tarix)
                val (dateTop, dateBottom) = remember(publishedTimestampMs, fallbackDateText, zoneId, cachedSecondTick) {
                    DescriptionParser.formatYouTubeStatDateParts(publishedTimestampMs, fallbackDateText, zoneId)
                }
                val displayLikesCompact = remember(effectiveLikes, isLiked) {
                    when {
                        effectiveLikes >= 0L -> AzFormatters.formatCompactCount(effectiveLikes + if (isLiked) 1L else 0L)
                        isLiked -> "1"
                        else -> "—"
                    }
                }
                val displayViewsDots = remember(effectiveViewCount) {
                    DescriptionParser.formatExactNumberDots(effectiveViewCount)
                }
                val statRollKey = remember(video.id, openInstanceKey) { "${video.id}_$openInstanceKey" }
                val likesStatFontSize = when {
                    displayLikesCompact.length >= 9 -> 15.sp
                    displayLikesCompact.length >= 7 -> 17.sp
                    else -> 19.sp
                }
                val viewsStatFontSize = when {
                    displayViewsDots.length >= 14 -> 14.sp
                    displayViewsDots.length >= 12 -> 16.sp
                    displayViewsDots.length >= 10 -> 18.sp
                    else -> 19.sp
                }
                val statNumberBaseStyle = TextStyle(
                    fontFamily = FontFamily.SansSerif,
                    fontWeight = FontWeight.ExtraBold,
                    fontFeatureSettings = "tnum"
                )

                Column(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("description_stats_row"),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        // Box 1: Likes with Bold Sans rolling digit animation
                        StatRoundedBox(
                            modifier = Modifier
                                .weight(0.95f)
                                .testTag("description_stat_likes"),
                            containerColor = cardSurface,
                            borderColor = cardBorder,
                            label = "Bəyənmələr",
                            secondaryTextColor = glass.textSecondary
                        ) {
                            RollingStatDigitsText(
                                animationKey = statRollKey,
                                targetText = displayLikesCompact,
                                textStyle = statNumberBaseStyle.copy(
                                    fontSize = likesStatFontSize,
                                    lineHeight = 23.sp
                                ),
                                textColor = glass.textPrimary,
                                digitTagPrefix = "likes_digit"
                            )
                        }

                        // Box 2: Views with Bold Sans rolling digit animation
                        StatRoundedBox(
                            modifier = Modifier
                                .weight(1.24f)
                                .testTag("description_stat_views"),
                            containerColor = cardSurface,
                            borderColor = cardBorder,
                            label = if (isLive) "İzləyici" else "Baxış sayı",
                            secondaryTextColor = glass.textSecondary
                        ) {
                            RollingStatDigitsText(
                                animationKey = statRollKey,
                                targetText = displayViewsDots,
                                textStyle = statNumberBaseStyle.copy(
                                    fontSize = viewsStatFontSize,
                                    lineHeight = 23.sp
                                ),
                                textColor = glass.textPrimary,
                                digitTagPrefix = "views_digit"
                            )
                        }

                        // Box 3: Upload Date (Year on top, day + lowercase short month below)
                        StatRoundedBox(
                            modifier = Modifier
                                .weight(0.95f)
                                .testTag("description_stat_date"),
                            containerColor = cardSurface,
                            borderColor = cardBorder,
                            label = dateBottom,
                            secondaryTextColor = glass.textSecondary
                        ) {
                            Text(
                                text = dateTop,
                                style = statNumberBaseStyle.copy(
                                    fontSize = 19.sp,
                                    lineHeight = 23.sp
                                ),
                                color = glass.textPrimary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                textAlign = TextAlign.Center
                            )
                        }
                    }

                    // 2. Önə çıxan həştəqlər (Trending badge + global rank + description/superTitle hashtags)
                    FeaturedHashtagsRow(
                        trendingBadge = trendingBadge,
                        descriptionHashtags = featuredHashtags,
                        globalMusicRank = globalMusicRank,
                        innertubeTrendingLabel = stream?.innertubeTrendingLabel,
                        onOpenTrendingCategory = onOpenTrendingCategory,
                        onOpenGlobalMusicChart = onOpenGlobalMusicChart,
                        onSearchHashtag = onSearchHashtag,
                        modifier = Modifier.testTag("description_featured_hashtags")
                    )

                    val hasFeaturedPills = trendingBadge != null ||
                        featuredHashtags.isNotEmpty() ||
                        !stream?.innertubeTrendingLabel.isNullOrBlank()
                    if (!hasFeaturedPills && cleanDescription.isNotBlank()) {
                        Spacer(modifier = Modifier.height(6.dp))
                    }

                    // 3. Video təsviri (Only shown when description exists; blue clickable links & hashtags)
                    if (cleanDescription.isNotBlank()) {
                    val tokens = remember(cleanDescription) {
                        DescriptionParser.tokenizeDescription(cleanDescription)
                    }
                    val annotatedDesc = remember(tokens, linkBlue) {
                        buildAnnotatedString {
                            tokens.forEachIndexed { idx, token ->
                                when (token) {
                                    is DescriptionToken.Text -> append(token.value)
                                    is DescriptionToken.Link -> {
                                        pushLink(
                                            LinkAnnotation.Clickable(
                                                tag = "url_$idx",
                                                styles = TextLinkStyles(
                                                    style = SpanStyle(
                                                        color = linkBlue,
                                                        fontWeight = FontWeight.Medium
                                                    )
                                                ),
                                                linkInteractionListener = {
                                                    if (YouTubeLinkParser.isYouTubeUrl(token.url)) {
                                                        YouTubeDeepLinkManager.openInternal(token.url)
                                                    } else {
                                                        runCatching {
                                                            val intent = Intent(
                                                                Intent.ACTION_VIEW,
                                                                Uri.parse(token.url)
                                                            ).apply {
                                                                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                                                            }
                                                            context.startActivity(intent)
                                                        }.onFailure {
                                                            Toast.makeText(
                                                                context,
                                                                "Link açıla bilmədi",
                                                                Toast.LENGTH_SHORT
                                                            ).show()
                                                        }
                                                    }
                                                }
                                            )
                                        )
                                        append(token.displayText)
                                        pop()
                                    }
                                    is DescriptionToken.Hashtag -> {
                                        pushLink(
                                            LinkAnnotation.Clickable(
                                                tag = "tag_$idx",
                                                styles = TextLinkStyles(
                                                    style = SpanStyle(
                                                        color = linkBlue,
                                                        fontWeight = FontWeight.Medium
                                                    )
                                                ),
                                                linkInteractionListener = {
                                                    onSearchHashtag(token.tag)
                                                }
                                            )
                                        )
                                        append(token.tag)
                                        pop()
                                    }
                                    is DescriptionToken.Timestamp -> {
                                        pushLink(
                                            LinkAnnotation.Clickable(
                                                tag = "ts_$idx",
                                                styles = TextLinkStyles(
                                                    style = SpanStyle(
                                                        color = linkBlue,
                                                        fontWeight = FontWeight.SemiBold
                                                    )
                                                ),
                                                linkInteractionListener = {
                                                    onSeekTimestampMs(token.seconds * 1000L)
                                                }
                                            )
                                        )
                                        append(token.displayText)
                                        pop()
                                    }
                                }
                            }
                        }
                    }

                    var isDescriptionExpanded by remember(video.id, cleanDescription, openInstanceKey) {
                        mutableStateOf(false)
                    }
                    var hasMoreThanSevenLines by remember(video.id, cleanDescription, openInstanceKey) {
                        mutableStateOf(cleanDescription.lines().size > 7)
                    }

                    DisposableEffect(video.id, openInstanceKey) {
                        onDispose {
                            isDescriptionExpanded = false
                        }
                    }

                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(16.dp))
                            .background(cardSurface)
                            .border(1.dp, cardBorder, RoundedCornerShape(16.dp))
                            .padding(14.dp)
                            .testTag("description_body_box")
                    ) {
                        SelectionContainer {
                            Text(
                                text = annotatedDesc,
                                style = MaterialTheme.typography.bodyMedium.copy(
                                    lineHeight = 21.sp,
                                    color = glass.textPrimary
                                ),
                                maxLines = if (isDescriptionExpanded) Int.MAX_VALUE else 7,
                                overflow = TextOverflow.Clip,
                                onTextLayout = { layoutResult ->
                                    if (!isDescriptionExpanded &&
                                        (layoutResult.hasVisualOverflow || layoutResult.lineCount > 7)
                                    ) {
                                        hasMoreThanSevenLines = true
                                    }
                                },
                                modifier = Modifier.testTag("description_selectable_text")
                            )
                        }

                        if (!isDescriptionExpanded && hasMoreThanSevenLines) {
                            Row(
                                modifier = Modifier
                                    .align(Alignment.BottomEnd)
                                    .background(
                                        Brush.horizontalGradient(
                                            0.0f to Color.Transparent,
                                            0.32f to cardSurface.copy(alpha = 0.94f),
                                            1.0f to cardSurface
                                        )
                                    )
                                    .padding(start = 28.dp, top = 2.dp, bottom = 0.dp)
                                    .clickable { isDescriptionExpanded = true }
                                    .testTag("description_expand_more_button"),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = "daha çox",
                                    style = MaterialTheme.typography.bodyMedium,
                                    fontWeight = FontWeight.Bold,
                                    color = glass.textPrimary
                                )
                            }
                        }
                    }
                }
                }

                // 4. Kanal məlumatları
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(18.dp))
                        .background(cardSurface)
                        .border(1.dp, cardBorder, RoundedCornerShape(18.dp))
                        .padding(14.dp)
                        .testTag("description_channel_section"),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        if (channelAvatar.isNotBlank()) {
                            AsyncImage(
                                model = channelAvatar,
                                contentDescription = channelName,
                                contentScale = ContentScale.Crop,
                                modifier = Modifier
                                    .size(46.dp)
                                    .clip(CircleShape)
                                    .background(MaterialTheme.colorScheme.surfaceVariant)
                                    .clickable(enabled = channelUrl.isNotBlank()) {
                                        onOpenChannelVideos(channelUrl)
                                    }
                            )
                        } else {
                            Box(
                                modifier = Modifier
                                    .size(46.dp)
                                    .clip(CircleShape)
                                    .background(MaterialTheme.colorScheme.primaryContainer)
                                    .clickable(enabled = channelUrl.isNotBlank()) {
                                        onOpenChannelVideos(channelUrl)
                                    },
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = channelName.take(1).uppercase(),
                                    style = MaterialTheme.typography.titleMedium,
                                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }

                        Spacer(modifier = Modifier.width(12.dp))

                        Column(
                            modifier = Modifier
                                .weight(1f)
                                .clickable(enabled = channelUrl.isNotBlank()) {
                                    onOpenChannelVideos(channelUrl)
                                }
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text(
                                    text = channelName.ifBlank { "YouTube Kanalı" },
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.Bold,
                                    color = glass.textPrimary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f, fill = false)
                                )
                                ChannelBadgeIcon(
                                    isOfficialArtistChannel = isOfficialArtist,
                                    isVerified = isVerified,
                                    size = 15.dp
                                )
                            }
                            val subsText = if (subscriberCount >= 0L) {
                                AzFormatters.formatSubscribers(subscriberCount)
                            } else {
                                "Abunəçi sayı gizlidir"
                            }
                            Text(
                                text = subsText,
                                style = MaterialTheme.typography.bodySmall,
                                color = glass.textSecondary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }

                        Spacer(modifier = Modifier.width(8.dp))

                        LiquidGlassButton(
                            onClick = onToggleSubscribe,
                            isAccent = !isSubscribed,
                            shape = RoundedCornerShape(50),
                            contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp),
                            modifier = Modifier.testTag("description_subscribe_button")
                        ) {
                            Text(
                                text = if (isSubscribed) "Abunəsən" else "Abunə ol",
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.SemiBold,
                                color = if (isSubscribed) glass.textPrimary else Color.White
                            )
                        }
                    }

                    // Videolar düyməsi (profil şəklinin altında) & Haqqında düyməsi (profil məlumatlarının aşağısında)
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        ChannelActionPillButton(
                            icon = Icons.Outlined.VideoLibrary,
                            label = "Videolar",
                            enabled = channelUrl.isNotBlank(),
                            textColor = glass.textPrimary,
                            borderColor = cardBorder,
                            bgColor = if (glass.isDark) Color(0x18FFFFFF) else Color(0x0D0F172A),
                            onClick = { onOpenChannelVideos(channelUrl) },
                            modifier = Modifier
                                .weight(1f)
                                .testTag("description_channel_videos_button")
                        )

                        ChannelActionPillButton(
                            icon = Icons.Outlined.Info,
                            label = "Haqqında",
                            enabled = channelUrl.isNotBlank(),
                            textColor = glass.textPrimary,
                            borderColor = cardBorder,
                            bgColor = if (glass.isDark) Color(0x18FFFFFF) else Color(0x0D0F172A),
                            onClick = { onOpenChannelAbout(channelUrl) },
                            modifier = Modifier
                                .weight(1f)
                                .testTag("description_channel_about_button")
                        )
                    }
                }

                // 5. Video detalları (1. Tarix, 2. Saat, 3. Baxış sayı, 4. Bəyənmələr, 5. Bəyənməmələr, 6. Şərhlər, 7. Paylaşımlar)
                val exactDateText = remember(publishedTimestampMs, fallbackDateText, zoneId, cachedSecondTick) {
                    DescriptionParser.formatFullDateAz(publishedTimestampMs, fallbackDateText, zoneId)
                }
                val exactTimeText = remember(publishedTimestampMs, hasExactPublishTime, zoneId, cachedSecondTick) {
                    DescriptionParser.formatExactTime(publishedTimestampMs, hasExactPublishTime, zoneId)
                }
                val exactViewsText = remember(effectiveViewCount, cachedSecondTick) {
                    DescriptionParser.formatExactNumberDots(effectiveViewCount)
                }
                val exactLikesText = remember(effectiveLikes, isLiked, cachedSecondTick) {
                    when {
                        effectiveLikes >= 0L -> DescriptionParser.formatExactNumberDots(effectiveLikes + if (isLiked) 1L else 0L)
                        isLiked -> "1"
                        else -> "—"
                    }
                }
                val exactDislikesText = remember(effectiveDislikes, isDislikedLocally, cachedSecondTick) {
                    when {
                        effectiveDislikes >= 0L -> DescriptionParser.formatExactNumberDots(
                            effectiveDislikes + if (isDislikedLocally) 1L else 0L
                        )
                        isDislikedLocally -> "1"
                        else -> "—"
                    }
                }
                val exactCommentsText = remember(effectiveComments, commentsDisabled, loadedCommentsCount, cachedSecondTick) {
                    when {
                        commentsDisabled -> "Deaktiv edilib"
                        effectiveComments >= 0L -> DescriptionParser.formatExactNumberDots(effectiveComments)
                        loadedCommentsCount > 0 -> "$loadedCommentsCount+"
                        else -> "—"
                    }
                }

                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(18.dp))
                        .background(cardSurface)
                        .border(1.dp, cardBorder, RoundedCornerShape(18.dp))
                        .padding(14.dp)
                        .testTag("description_video_details_section"),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text(
                        text = "Video detalları",
                        style = TextStyle(
                            fontFamily = FontFamily.SansSerif,
                            fontWeight = FontWeight.Bold,
                            fontSize = 16.sp,
                            lineHeight = 22.sp
                        ),
                        color = glass.textPrimary
                    )

                    HorizontalDivider(color = cardBorder)

                    VideoDetailRow(
                        icon = Icons.Outlined.CalendarToday,
                        label = "Tarix",
                        value = exactDateText,
                        primaryColor = glass.textPrimary,
                        secondaryColor = glass.textSecondary,
                        modifier = Modifier.testTag("description_detail_date")
                    )
                    VideoDetailRow(
                        icon = Icons.Outlined.Schedule,
                        label = "Saat",
                        value = exactTimeText,
                        primaryColor = glass.textPrimary,
                        secondaryColor = glass.textSecondary,
                        modifier = Modifier.testTag("description_detail_time")
                    )
                    VideoDetailRow(
                        icon = Icons.Outlined.Visibility,
                        label = "Baxış sayı",
                        value = exactViewsText,
                        primaryColor = glass.textPrimary,
                        secondaryColor = glass.textSecondary,
                        modifier = Modifier.testTag("description_detail_views")
                    )
                    VideoDetailRow(
                        icon = Icons.Outlined.ThumbUp,
                        label = "Bəyənmələr",
                        value = exactLikesText,
                        primaryColor = glass.textPrimary,
                        secondaryColor = glass.textSecondary,
                        modifier = Modifier.testTag("description_detail_likes")
                    )
                    VideoDetailRow(
                        icon = Icons.Outlined.ThumbDown,
                        label = "Bəyənməmələr",
                        value = exactDislikesText,
                        primaryColor = glass.textPrimary,
                        secondaryColor = glass.textSecondary,
                        modifier = Modifier.testTag("description_detail_dislikes")
                    )
                    VideoDetailRow(
                        painter = painterResource(id = com.example.R.drawable.ic_comment_custom),
                        label = "Şərhlər",
                        value = exactCommentsText,
                        primaryColor = glass.textPrimary,
                        secondaryColor = glass.textSecondary,
                        modifier = Modifier.testTag("description_detail_comments")
                    )
                    // YouTube Data API v3 & InnerTube do not expose public video share counts,
                    // so we intentionally omit showing any fabricated or local-tap share number.
                    val effectiveGlobalChartRank = remember(
                        globalMusicRank,
                        stream?.featuredHashtags,
                        stream?.innertubeTrendingLabel
                    ) {
                        globalMusicRank?.takeIf { it in 1..100 }
                            ?: stream?.featuredHashtags
                                ?.firstNotNullOfOrNull { TrendingRankHelper.extractChartRankFromText(it) }
                            ?: TrendingRankHelper.extractChartRankFromText(stream?.innertubeTrendingLabel)
                    }
                    if (effectiveGlobalChartRank != null) {
                        val chartBlue = if (glass.isDark) Color(0xFF64B5F6) else Color(0xFF065FD4)
                        VideoDetailRow(
                            painter = painterResource(id = com.example.R.drawable.ic_global_music_chart),
                            label = "Diaqramlar",
                            value = "#$effectiveGlobalChartRank",
                            primaryColor = glass.textPrimary,
                            secondaryColor = glass.textSecondary,
                            valueColor = chartBlue,
                            valueFontWeight = FontWeight.Bold,
                            modifier = Modifier
                                .clip(RoundedCornerShape(8.dp))
                                .clickable(onClick = onOpenGlobalMusicChart)
                                .testTag("description_detail_charts")
                        )
                    }
                }

                Spacer(modifier = Modifier.height(12.dp))
            }
        }
    }
}

@Composable
private fun StatRoundedBox(
    label: String,
    containerColor: Color,
    borderColor: Color,
    secondaryTextColor: Color,
    modifier: Modifier = Modifier,
    valueContent: @Composable () -> Unit
) {
    Column(
        modifier = modifier
            .defaultMinSize(minHeight = 68.dp)
            .clip(RoundedCornerShape(12.dp))
            .background(containerColor)
            .border(1.dp, borderColor, RoundedCornerShape(12.dp))
            .padding(horizontal = 6.dp, vertical = 10.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        valueContent()
        Spacer(modifier = Modifier.height(3.dp))
        Text(
            text = label,
            style = TextStyle(
                fontFamily = FontFamily.SansSerif,
                fontWeight = FontWeight.Normal,
                fontSize = 12.sp,
                lineHeight = 16.sp
            ),
            color = secondaryTextColor,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            textAlign = TextAlign.Center
        )
    }
}

/**
 * YouTube-style vertical sliding/rolling digit odometer animation shown whenever
 * the Description sheet opens or a live stat value updates.
 */
@Composable
private fun RollingStatDigitsText(
    animationKey: String,
    targetText: String,
    textStyle: TextStyle,
    textColor: Color,
    digitTagPrefix: String
) {
    val hasDigits = remember(targetText) { targetText.any { it.isDigit() } }
    if (!hasDigits) {
        Text(
            text = targetText,
            style = textStyle,
            color = textColor,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            textAlign = TextAlign.Center
        )
        return
    }

    val totalSteps = 3
    var rollStep by remember(animationKey) { mutableIntStateOf(0) }

    LaunchedEffect(animationKey) {
        rollStep = 0
        delay(30L)
        for (nextStep in 1..totalSteps) {
            rollStep = nextStep
            if (nextStep < totalSteps) {
                delay(85L)
            }
        }
    }

    Row(
        modifier = Modifier
            .clipToBounds()
            .semantics { contentDescription = targetText },
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.Center
    ) {
        targetText.forEachIndexed { index, ch ->
            if (ch.isDigit()) {
                val targetDigit = ch - '0'
                val remaining = (totalSteps - rollStep).coerceAtLeast(0)
                val stepDelta = (1 + (index % 2)) * remaining
                val displayChar = if (remaining == 0) {
                    ch
                } else {
                    ('0'.code + ((targetDigit - stepDelta + 30) % 10)).toChar()
                }
                AnimatedContent(
                    targetState = displayChar,
                    transitionSpec = {
                        (slideInVertically(tween(220)) { h -> h } + fadeIn(tween(140)))
                            .togetherWith(slideOutVertically(tween(220)) { h -> -h } + fadeOut(tween(120)))
                            .using(SizeTransform(clip = true))
                    },
                    modifier = Modifier.clipToBounds(),
                    label = "${digitTagPrefix}_${targetText.length}_$index"
                ) { digit ->
                    Text(
                        text = digit.toString(),
                        style = textStyle,
                        color = textColor,
                        maxLines = 1,
                        softWrap = false
                    )
                }
            } else {
                Text(
                    text = ch.toString(),
                    style = textStyle,
                    color = textColor,
                    maxLines = 1,
                    softWrap = false
                )
            }
        }
    }
}

@Composable
private fun ChannelActionPillButton(
    icon: ImageVector,
    label: String,
    enabled: Boolean,
    textColor: Color,
    borderColor: Color,
    bgColor: Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier
            .minimumInteractiveComponentSize()
            .clip(RoundedCornerShape(12.dp))
            .background(bgColor)
            .border(1.dp, borderColor, RoundedCornerShape(12.dp))
            .clickable(enabled = enabled, onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 10.dp),
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(
            imageVector = icon,
            contentDescription = label,
            tint = if (enabled) textColor else textColor.copy(alpha = 0.45f),
            modifier = Modifier.size(18.dp)
        )
        Spacer(modifier = Modifier.width(6.dp))
        Text(
            text = label,
            style = MaterialTheme.typography.labelLarge,
            fontWeight = FontWeight.SemiBold,
            color = if (enabled) textColor else textColor.copy(alpha = 0.45f),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
private fun VideoDetailRow(
    label: String,
    value: String,
    primaryColor: Color,
    secondaryColor: Color,
    modifier: Modifier = Modifier,
    icon: ImageVector? = null,
    painter: Painter? = null,
    valueColor: Color = primaryColor,
    valueFontWeight: FontWeight = FontWeight.SemiBold
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(vertical = 2.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.weight(1f)
        ) {
            if (painter != null) {
                Icon(
                    painter = painter,
                    contentDescription = label,
                    tint = secondaryColor,
                    modifier = Modifier.size(18.dp)
                )
            } else if (icon != null) {
                Icon(
                    imageVector = icon,
                    contentDescription = label,
                    tint = secondaryColor,
                    modifier = Modifier.size(18.dp)
                )
            }
            Spacer(modifier = Modifier.width(10.dp))
            Text(
                text = label,
                style = MaterialTheme.typography.bodyMedium,
                color = secondaryColor
            )
        }
        Text(
            text = value,
            style = MaterialTheme.typography.bodyMedium,
            fontWeight = valueFontWeight,
            color = valueColor,
            textAlign = TextAlign.End
        )
    }
}

@Composable
fun FeaturedHashtagsRow(
    trendingBadge: TrendingBadgeInfo?,
    descriptionHashtags: List<String>,
    globalMusicRank: Int? = null,
    innertubeTrendingLabel: String? = null,
    onOpenTrendingCategory: (TrendingCategory) -> Unit,
    onOpenGlobalMusicChart: () -> Unit = {},
    onSearchHashtag: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val glass = LocalLiquidGlassColors.current
    val strings = LocalAppStrings.current
    val items = remember(trendingBadge, descriptionHashtags, globalMusicRank, innertubeTrendingLabel, strings.languageCode) {
        TrendingRankHelper.buildFeaturedHashtags(
            trendingBadge = trendingBadge,
            descriptionHashtags = descriptionHashtags,
            globalMusicRank = globalMusicRank,
            innertubeTrendingLabel = innertubeTrendingLabel
        ) { badge ->
            strings.trendingRankHashtag(badge.category, badge.rank)
        }
    }
    if (items.isEmpty()) return

    // Match description card surface/border color on both light and dark themes
    val pillBg = if (glass.isDark) Color(0xFF1A2030) else Color(0xFFFFFFFF)
    val pillBorder = if (glass.isDark) Color(0x24FFFFFF) else Color(0x1A0F172A)
    val pillTextColor = glass.textPrimary
    val pillShape = RoundedCornerShape(50)
    val chartPillBg = if (glass.isDark) Color(0xFF0A2E5C) else Color(0xFFE3F0FF)
    val chartPillBorder = if (glass.isDark) Color(0xFF3EA6FF).copy(alpha = 0.78f) else Color(0xFF1A73E8).copy(alpha = 0.7f)
    val chartAccentBlue = if (glass.isDark) Color(0xFF64B5F6) else Color(0xFF065FD4)

    Row(
        modifier = modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        var ordinaryIdx = 0
        items.forEach { item ->
            when (item) {
                is FeaturedHashtagItem.GlobalMusicChart -> {
                    Box(
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .clip(pillShape)
                            .clickable(onClick = onOpenGlobalMusicChart)
                            .testTag("featured_global_music_chart_pill"),
                        contentAlignment = Alignment.Center
                    ) {
                        Row(
                            modifier = Modifier
                                .clip(pillShape)
                                .background(chartPillBg)
                                .border(1.dp, chartPillBorder, pillShape)
                                .padding(horizontal = 13.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Icon(
                                painter = painterResource(id = com.example.R.drawable.ic_global_music_chart),
                                contentDescription = strings.globalMusicTop100Title,
                                tint = chartAccentBlue,
                                modifier = Modifier.size(16.dp)
                            )
                            Text(
                                text = item.label,
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.Bold,
                                color = chartAccentBlue,
                                maxLines = 1
                            )
                        }
                    }
                }
                is FeaturedHashtagItem.Trending,
                is FeaturedHashtagItem.Ordinary -> {
                    val labelText = when (item) {
                        is FeaturedHashtagItem.Trending -> item.label
                        is FeaturedHashtagItem.Ordinary -> item.hashtag
                        else -> ""
                    }
                    val itemTag = when (item) {
                        is FeaturedHashtagItem.Trending -> "featured_trending_hashtag_pill"
                        else -> "featured_hashtag_pill_${ordinaryIdx++}"
                    }
                    Box(
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .clip(pillShape)
                            .clickable {
                                when (item) {
                                    is FeaturedHashtagItem.Trending -> onOpenTrendingCategory(item.badge.category)
                                    is FeaturedHashtagItem.Ordinary -> onSearchHashtag(item.hashtag)
                                    else -> Unit
                                }
                            }
                            .testTag(itemTag),
                        contentAlignment = Alignment.Center
                    ) {
                        Box(
                            modifier = Modifier
                                .clip(pillShape)
                                .background(pillBg)
                                .border(1.dp, pillBorder, pillShape)
                                .padding(horizontal = 13.dp, vertical = 6.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = labelText,
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.SemiBold,
                                color = pillTextColor,
                                maxLines = 1
                            )
                        }
                    }
                }
            }
        }
    }
}
