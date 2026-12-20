package com.example.ui.screens.detail

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.ClickableText
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import com.example.ui.icons.outlined.CalendarToday
import com.example.ui.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.Email
import androidx.compose.material.icons.outlined.Info
import com.example.ui.icons.outlined.Language
import com.example.ui.icons.outlined.MusicNote
import com.example.ui.icons.outlined.People
import androidx.compose.material.icons.outlined.PlayArrow
import com.example.ui.icons.outlined.Public
import com.example.ui.icons.outlined.TrendingUp
import com.example.ui.icons.outlined.VideoLibrary
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.model.ChannelExternalLink
import com.example.data.model.ChannelLinkPlatform
import com.example.data.model.ChannelProfileData
import com.example.data.model.DescriptionParser
import com.example.data.model.DescriptionToken
import com.example.ui.components.LiquidGlassBackdrop
import com.example.ui.components.LiquidGlassCard
import com.example.ui.components.LiquidGlassIconButton
import com.example.ui.theme.LocalLiquidGlassColors

@Composable
fun ChannelAboutFullScreen(
    profile: ChannelProfileData,
    onBack: () -> Unit,
    onOpenUrl: (String) -> Unit
) {
    val glass = LocalLiquidGlassColors.current
    val context = LocalContext.current
    val linkBlue = if (glass.isDark) Color(0xFF3EA6FF) else Color(0xFF065FD4)

    BackHandler { onBack() }

    LiquidGlassBackdrop(modifier = Modifier.fillMaxSize()) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding()
                .testTag("channel_about_screen")
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                LiquidGlassIconButton(
                    onClick = onBack,
                    modifier = Modifier.testTag("about_back_button")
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
                        text = profile.name,
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold,
                        color = glass.textPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = "Haqqında",
                        style = MaterialTheme.typography.bodySmall,
                        color = glass.textSecondary
                    )
                }
                LiquidGlassIconButton(
                    onClick = {
                        val shareIntent = Intent(Intent.ACTION_SEND).apply {
                            type = "text/plain"
                            putExtra(Intent.EXTRA_TEXT, profile.canonicalUrl)
                        }
                        runCatching {
                            context.startActivity(Intent.createChooser(shareIntent, "Kanalı paylaş"))
                        }
                    }
                ) {
                    Icon(
                        painter = painterResource(id = R.drawable.ic_share_curved),
                        contentDescription = "Paylaş",
                        tint = glass.textPrimary,
                        modifier = Modifier.size(21.dp)
                    )
                }
            }

            LazyColumn(
                modifier = Modifier
                    .fillMaxSize()
                    .widthIn(max = 680.dp)
                    .align(Alignment.CenterHorizontally),
                contentPadding = PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                // 1. Təsvir
                item {
                    LiquidGlassCard(
                        shape = RoundedCornerShape(22.dp),
                        contentPadding = PaddingValues(16.dp),
                        modifier = Modifier.testTag("about_description_card")
                    ) {
                        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            Text(
                                text = "Təsvir",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold,
                                color = glass.textPrimary
                            )
                            if (profile.description.isBlank()) {
                                Text(
                                    text = "Bu kanal üçün təsvir əlavə edilməyib.",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = glass.textSecondary
                                )
                            } else {
                                LinkedBioText(
                                    text = profile.description,
                                    textColor = glass.textPrimary,
                                    linkColor = linkBlue,
                                    onOpenUrl = onOpenUrl
                                )
                            }
                        }
                    }
                }

                // 2. Linklər
                if (profile.links.isNotEmpty()) {
                    item {
                        LiquidGlassCard(
                            shape = RoundedCornerShape(22.dp),
                            contentPadding = PaddingValues(16.dp),
                            modifier = Modifier.testTag("about_links_card")
                        ) {
                            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                                Text(
                                    text = "Linklər",
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.Bold,
                                    color = glass.textPrimary
                                )
                                profile.links.forEachIndexed { idx, link ->
                                    if (idx > 0) {
                                        HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.4f))
                                    }
                                    ChannelExternalLinkRow(
                                        link = link,
                                        linkBlue = linkBlue,
                                        onClick = { onOpenUrl(link.url) }
                                    )
                                }
                            }
                        }
                    }
                }

                // 3. Ətraflı məlumat
                item {
                    LiquidGlassCard(
                        shape = RoundedCornerShape(22.dp),
                        contentPadding = PaddingValues(16.dp),
                        modifier = Modifier.testTag("about_details_card")
                    ) {
                        Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
                            Text(
                                text = "Ətraflı məlumat",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold,
                                color = glass.textPrimary
                            )

                            // Rəsmi YouTube ünvanı
                            if (profile.canonicalUrl.isNotBlank()) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(12.dp))
                                        .clickable { onOpenUrl(profile.canonicalUrl) }
                                        .padding(vertical = 4.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Icon(
                                        imageVector = Icons.Outlined.Public,
                                        contentDescription = "Rəsmi YouTube ünvanı",
                                        tint = glass.textSecondary,
                                        modifier = Modifier.size(20.dp)
                                    )
                                    Spacer(modifier = Modifier.width(12.dp))
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = "Rəsmi YouTube ünvanı",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = glass.textSecondary
                                        )
                                        Text(
                                            text = profile.canonicalUrl,
                                            style = MaterialTheme.typography.bodyMedium,
                                            color = linkBlue,
                                            maxLines = 2,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                    IconButton(
                                        onClick = {
                                            val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                                            cm.setPrimaryClip(ClipData.newPlainText("YouTube URL", profile.canonicalUrl))
                                            Toast.makeText(context, "Ünvan kopyalandı", Toast.LENGTH_SHORT).show()
                                        }
                                    ) {
                                        Icon(
                                            imageVector = Icons.Outlined.ContentCopy,
                                            contentDescription = "Ünvanı kopyala",
                                            tint = glass.textSecondary,
                                            modifier = Modifier.size(18.dp)
                                        )
                                    }
                                }
                            }

                            // Ölkə
                            if (profile.country.isNotBlank()) {
                                AboutInfoRow(
                                    icon = Icons.Outlined.Language,
                                    label = "Ölkə",
                                    value = profile.country
                                )
                            }

                            // Qoşulma tarixi
                            if (profile.joinedDateText.isNotBlank()) {
                                AboutInfoRow(
                                    icon = Icons.Outlined.CalendarToday,
                                    label = "Qoşulma tarixi",
                                    value = profile.joinedDateText
                                )
                            }

                            // Ümumi kanal baxışları
                            val viewsDisplay = profile.totalViewCountText.ifBlank {
                                if (profile.totalViewCount >= 0L) {
                                    "${DescriptionParser.formatExactNumber(profile.totalViewCount)} baxış"
                                } else ""
                            }
                            if (viewsDisplay.isNotBlank()) {
                                AboutInfoRow(
                                    icon = Icons.Outlined.TrendingUp,
                                    label = "Ümumi kanal baxışları",
                                    value = viewsDisplay
                                )
                            }

                            // Abunəçi sayı
                            if (profile.subscriberCount >= 0L) {
                                AboutInfoRow(
                                    icon = Icons.Outlined.People,
                                    label = "İzləyicilər",
                                    value = "${DescriptionParser.formatExactNumber(profile.subscriberCount)} izləyici"
                                )
                            }

                            // Video sayı
                            if (profile.videoCount >= 0L) {
                                AboutInfoRow(
                                    icon = Icons.Outlined.VideoLibrary,
                                    label = "Videolar",
                                    value = "${DescriptionParser.formatExactNumber(profile.videoCount)} video"
                                )
                            }

                            if (profile.canonicalUrl.isBlank() &&
                                profile.country.isBlank() &&
                                profile.joinedDateText.isBlank() &&
                                viewsDisplay.isBlank()
                            ) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Icon(
                                        imageVector = Icons.Outlined.Info,
                                        contentDescription = null,
                                        tint = glass.textSecondary,
                                        modifier = Modifier.size(18.dp)
                                    )
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Text(
                                        text = "Əlavə kanal məlumatı təqdim edilməyib.",
                                        style = MaterialTheme.typography.bodyMedium,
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

@Composable
private fun AboutInfoRow(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    label: String,
    value: String
) {
    val glass = LocalLiquidGlassColors.current
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(
            imageVector = icon,
            contentDescription = label,
            tint = glass.textSecondary,
            modifier = Modifier.size(20.dp)
        )
        Spacer(modifier = Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = glass.textSecondary
            )
            Text(
                text = value,
                style = MaterialTheme.typography.bodyMedium,
                color = glass.textPrimary,
                fontWeight = FontWeight.Medium
            )
        }
    }
}

@Composable
private fun ChannelExternalLinkRow(
    link: ChannelExternalLink,
    linkBlue: Color,
    onClick: () -> Unit
) {
    val glass = LocalLiquidGlassColors.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .clickable { onClick() }
            .padding(vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        PlatformLogoBadge(platform = link.platform)
        Spacer(modifier = Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = link.title.ifBlank { link.platform.displayName },
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.SemiBold,
                color = glass.textPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = link.url.removePrefix("https://").removePrefix("http://").removePrefix("mailto:"),
                style = MaterialTheme.typography.bodySmall,
                color = linkBlue,
                textDecoration = TextDecoration.Underline,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
fun PlatformLogoBadge(
    platform: ChannelLinkPlatform,
    modifier: Modifier = Modifier
) {
    when (platform) {
        ChannelLinkPlatform.INSTAGRAM -> {
            Box(
                modifier = modifier
                    .size(34.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .background(
                        Brush.linearGradient(
                            listOf(Color(0xFFF58529), Color(0xFFDD2A7B), Color(0xFF8134AF), Color(0xFF515BD4))
                        )
                    ),
                contentAlignment = Alignment.Center
            ) {
                Canvas(modifier = Modifier.size(20.dp)) {
                    drawRoundRect(
                        color = Color.White,
                        cornerRadius = CornerRadius(5.dp.toPx(), 5.dp.toPx()),
                        style = Stroke(width = 2.dp.toPx())
                    )
                    drawCircle(
                        color = Color.White,
                        radius = size.minDimension * 0.24f,
                        style = Stroke(width = 1.8.dp.toPx())
                    )
                    drawCircle(
                        color = Color.White,
                        radius = 1.3.dp.toPx(),
                        center = Offset(size.width * 0.76f, size.height * 0.24f)
                    )
                }
            }
        }
        ChannelLinkPlatform.FACEBOOK -> {
            Box(
                modifier = modifier
                    .size(34.dp)
                    .clip(CircleShape)
                    .background(Color(0xFF1877F2)),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = "f",
                    color = Color.White,
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.ExtraBold
                )
            }
        }
        ChannelLinkPlatform.TIKTOK -> {
            Box(
                modifier = modifier
                    .size(34.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .background(Color(0xFF0F0F0F)),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Outlined.MusicNote,
                    contentDescription = "TikTok",
                    tint = Color(0xFF25F4EE),
                    modifier = Modifier.size(20.dp)
                )
            }
        }
        ChannelLinkPlatform.SPOTIFY -> {
            Box(
                modifier = modifier
                    .size(34.dp)
                    .clip(CircleShape)
                    .background(Color(0xFF1DB954)),
                contentAlignment = Alignment.Center
            ) {
                Canvas(modifier = Modifier.size(20.dp)) {
                    for (i in 0..2) {
                        val y = size.height * (0.34f + i * 0.17f)
                        val inset = i * 2.dp.toPx()
                        val path = Path().apply {
                            moveTo(inset + 2.dp.toPx(), y)
                            quadraticTo(size.width * 0.5f, y - 3.dp.toPx(), size.width - inset - 2.dp.toPx(), y + 1.dp.toPx())
                        }
                        drawPath(
                            path = path,
                            color = Color.Black,
                            style = Stroke(width = 2.dp.toPx(), cap = StrokeCap.Round)
                        )
                    }
                }
            }
        }
        ChannelLinkPlatform.APPLE_MUSIC -> {
            Box(
                modifier = modifier
                    .size(34.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .background(Brush.linearGradient(listOf(Color(0xFFFA243C), Color(0xFFFC5C7D)))),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Outlined.MusicNote,
                    contentDescription = "Apple Music",
                    tint = Color.White,
                    modifier = Modifier.size(20.dp)
                )
            }
        }
        ChannelLinkPlatform.ITUNES -> {
            Box(
                modifier = modifier
                    .size(34.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .background(Brush.linearGradient(listOf(Color(0xFFEA4CC0), Color(0xFF7B61FF)))),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Outlined.MusicNote,
                    contentDescription = "iTunes",
                    tint = Color.White,
                    modifier = Modifier.size(20.dp)
                )
            }
        }
        ChannelLinkPlatform.SOUNDCLOUD -> {
            Box(
                modifier = modifier
                    .size(34.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .background(Color(0xFFFF5500)),
                contentAlignment = Alignment.Center
            ) {
                Canvas(modifier = Modifier.size(22.dp)) {
                    val bars = listOf(0.35f, 0.55f, 0.8f, 0.65f, 0.9f)
                    val w = size.width / (bars.size * 2f)
                    bars.forEachIndexed { i, h ->
                        val x = w * (i * 2 + 0.5f)
                        val barH = size.height * 0.6f * h
                        drawRoundRect(
                            color = Color.White,
                            topLeft = Offset(x, size.height * 0.8f - barH),
                            size = Size(w, barH),
                            cornerRadius = CornerRadius(2f, 2f)
                        )
                    }
                }
            }
        }
        ChannelLinkPlatform.YOUTUBE -> {
            Box(
                modifier = modifier
                    .size(34.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .background(Color(0xFFFF0000)),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Outlined.PlayArrow,
                    contentDescription = "YouTube",
                    tint = Color.White,
                    modifier = Modifier.size(20.dp)
                )
            }
        }
        ChannelLinkPlatform.TWITTER_X -> {
            Box(
                modifier = modifier
                    .size(34.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .background(Color(0xFF111827)),
                contentAlignment = Alignment.Center
            ) {
                Text("𝕏", color = Color.White, fontWeight = FontWeight.Bold)
            }
        }
        ChannelLinkPlatform.TELEGRAM -> {
            Box(
                modifier = modifier
                    .size(34.dp)
                    .clip(CircleShape)
                    .background(Color(0xFF229ED9)),
                contentAlignment = Alignment.Center
            ) {
                Text("TG", color = Color.White, style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold)
            }
        }
        ChannelLinkPlatform.WHATSAPP -> {
            Box(
                modifier = modifier
                    .size(34.dp)
                    .clip(CircleShape)
                    .background(Color(0xFF25D366)),
                contentAlignment = Alignment.Center
            ) {
                Text("WA", color = Color.White, style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold)
            }
        }
        ChannelLinkPlatform.EMAIL -> {
            Box(
                modifier = modifier
                    .size(34.dp)
                    .clip(CircleShape)
                    .background(Color(0xFF64748B)),
                contentAlignment = Alignment.Center
            ) {
                Icon(Icons.Outlined.Email, contentDescription = "E-poçt", tint = Color.White, modifier = Modifier.size(18.dp))
            }
        }
        else -> {
            Box(
                modifier = modifier
                    .size(34.dp)
                    .clip(CircleShape)
                    .background(Color(0xFF2563EB).copy(alpha = 0.16f)),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Outlined.Public,
                    contentDescription = platform.displayName,
                    tint = Color(0xFF2563EB),
                    modifier = Modifier.size(18.dp)
                )
            }
        }
    }
}

@Suppress("DEPRECATION")
@Composable
private fun LinkedBioText(
    text: String,
    textColor: Color,
    linkColor: Color,
    onOpenUrl: (String) -> Unit
) {
    val tokens = remember(text) { DescriptionParser.tokenizeDescription(text) }
    val annotated = remember(tokens, textColor, linkColor) {
        buildAnnotatedString {
            tokens.forEach { tok ->
                when (tok) {
                    is DescriptionToken.Text -> append(tok.value)
                    is DescriptionToken.Link -> {
                        pushStringAnnotation(tag = "URL", annotation = tok.url)
                        pushStyle(SpanStyle(color = linkColor, textDecoration = TextDecoration.Underline))
                        append(tok.displayText)
                        pop()
                        pop()
                    }
                    is DescriptionToken.Hashtag -> {
                        pushStyle(SpanStyle(color = linkColor, fontWeight = FontWeight.Medium))
                        append(tok.tag)
                        pop()
                    }
                    is DescriptionToken.Timestamp -> append(tok.displayText)
                }
            }
        }
    }
    ClickableText(
        text = annotated,
        style = MaterialTheme.typography.bodyMedium.copy(color = textColor),
        onClick = { offset ->
            annotated.getStringAnnotations(tag = "URL", start = offset, end = offset)
                .firstOrNull()?.let { onOpenUrl(it.item) }
        }
    )
}
