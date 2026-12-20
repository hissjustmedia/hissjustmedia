package com.example.ui.player

import android.widget.Toast
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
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
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.example.R
import com.example.data.model.LiveChatFilter
import com.example.data.model.LiveChatMessage
import com.example.data.model.LiveChatMode
import com.example.data.model.LiveChatUiState
import com.example.ui.components.CupertinoActivityIndicator
import com.example.ui.components.LiquidGlassButton
import com.example.ui.theme.DisplayFontFamily
import com.example.ui.theme.LocalLiquidGlassColors
import kotlinx.coroutines.launch

@Composable
fun LiveChatSheet(
    state: LiveChatUiState,
    isSignedIn: Boolean,
    onSelectFilter: (LiveChatFilter) -> Unit,
    onLoadMoreReplay: () -> Unit,
    onRetry: () -> Unit,
    onSendMessage: (String) -> Unit,
    onClearSendError: () -> Unit,
    onClose: () -> Unit,
    modifier: Modifier = Modifier
) {
    val glass = LocalLiquidGlassColors.current
    val context = LocalContext.current
    val listState = rememberLazyListState()
    val coroutineScope = rememberCoroutineScope()
    var showFilterMenu by remember { mutableStateOf(false) }
    var draftText by remember(state.videoId) { mutableStateOf("") }

    val dividerColor = if (glass.isDark) {
        Color.White.copy(alpha = 0.12f)
    } else {
        Color.Black.copy(alpha = 0.10f)
    }

    val isAtBottom by remember {
        derivedStateOf {
            val total = listState.layoutInfo.totalItemsCount
            if (total == 0) true
            else {
                val lastVisible = listState.layoutInfo.visibleItemsInfo.lastOrNull()?.index ?: 0
                lastVisible >= total - 3
            }
        }
    }

    val shouldLoadMoreReplay by remember(state.isReplay) {
        derivedStateOf {
            if (!state.isReplay) false
            else {
                val total = listState.layoutInfo.totalItemsCount
                val lastVisible = listState.layoutInfo.visibleItemsInfo.lastOrNull()?.index ?: 0
                total > 0 && lastVisible >= total - 5
            }
        }
    }

    LaunchedEffect(shouldLoadMoreReplay) {
        if (shouldLoadMoreReplay && !state.isLoading && !state.isLoadingMore) {
            onLoadMoreReplay()
        }
    }

    // Auto-scroll to latest message while user stays near bottom
    LaunchedEffect(state.messages.size) {
        if (state.messages.isNotEmpty() && isAtBottom) {
            listState.animateScrollToItem(state.messages.lastIndex)
        }
    }

    LaunchedEffect(state.sendSuccessNonce) {
        if (state.sendSuccessNonce > 0L) {
            draftText = ""
        }
    }

    LaunchedEffect(state.sendError) {
        val err = state.sendError
        if (!err.isNullOrBlank()) {
            Toast.makeText(context, err, Toast.LENGTH_SHORT).show()
            onClearSendError()
        }
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.surface)
            .navigationBarsPadding()
            .imePadding()
            .testTag("live_chat_panel")
    ) {
        // Header matching reference video (Title + Filter subtitle, Filter button, Close button)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 16.dp, end = 6.dp, top = 10.dp, bottom = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = state.titleAz,
                    fontFamily = DisplayFontFamily,
                    fontWeight = FontWeight.Bold,
                    fontSize = 18.sp,
                    color = glass.textPrimary,
                    maxLines = 1
                )
                Text(
                    text = state.filter.labelAz,
                    style = MaterialTheme.typography.bodySmall,
                    color = glass.textSecondary,
                    maxLines = 1
                )
            }

            if (state.hasFilterSwitch) {
                Box {
                    IconButton(
                        onClick = { showFilterMenu = true },
                        modifier = Modifier.testTag("live_chat_filter_button")
                    ) {
                        Icon(
                            painter = painterResource(id = R.drawable.ic_chat_filter),
                            contentDescription = "Söhbət filtri",
                            tint = glass.textPrimary,
                            modifier = Modifier.size(21.dp)
                        )
                    }
                    DropdownMenu(
                        expanded = showFilterMenu,
                        onDismissRequest = { showFilterMenu = false }
                    ) {
                        LiveChatFilter.entries.forEach { option ->
                            DropdownMenuItem(
                                text = {
                                    Column {
                                        Text(
                                            text = option.labelAz,
                                            fontWeight = if (state.filter == option) FontWeight.Bold else FontWeight.Normal,
                                            color = glass.textPrimary
                                        )
                                        Text(
                                            text = option.subtitleAz,
                                            style = MaterialTheme.typography.bodySmall,
                                            color = glass.textSecondary
                                        )
                                    }
                                },
                                onClick = {
                                    showFilterMenu = false
                                    onSelectFilter(option)
                                }
                            )
                        }
                    }
                }
            }

            IconButton(
                onClick = onClose,
                modifier = Modifier.testTag("live_chat_close_button")
            ) {
                Icon(
                    imageVector = Icons.Filled.Close,
                    contentDescription = "Bağla",
                    tint = glass.textPrimary,
                    modifier = Modifier.size(22.dp)
                )
            }
        }

        HorizontalDivider(thickness = 0.75.dp, color = dividerColor)

        // Messages area
        Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
            when {
                state.isLoading && state.messages.isEmpty() -> {
                    Box(
                        modifier = Modifier.fillMaxSize(),
                        contentAlignment = Alignment.Center
                    ) {
                        CupertinoActivityIndicator(size = 30.dp)
                    }
                }

                state.errorMessage != null && state.messages.isEmpty() -> {
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(24.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center
                    ) {
                        Text(
                            text = state.errorMessage,
                            style = MaterialTheme.typography.bodyMedium,
                            color = glass.textSecondary
                        )
                        Spacer(modifier = Modifier.height(12.dp))
                        LiquidGlassButton(
                            onClick = onRetry,
                            isAccent = true
                        ) {
                            Text("Yenidən cəhd et", color = Color.White)
                        }
                    }
                }

                state.messages.isEmpty() -> {
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(24.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center
                    ) {
                        Icon(
                            painter = painterResource(id = R.drawable.ic_live_chat),
                            contentDescription = null,
                            tint = glass.textSecondary,
                            modifier = Modifier.size(36.dp)
                        )
                        Spacer(modifier = Modifier.height(10.dp))
                        Text(
                            text = if (state.isReplay) {
                                "Bu hissədə canlı söhbət mesajı yoxdur."
                            } else {
                                "Hələ canlı söhbət mesajı yoxdur."
                            },
                            style = MaterialTheme.typography.bodyMedium,
                            color = glass.textSecondary
                        )
                    }
                }

                else -> {
                    LazyColumn(
                        state = listState,
                        modifier = Modifier.fillMaxSize(),
                        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 10.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        items(
                            items = state.messages,
                            key = { it.id }
                        ) { msg ->
                            LiveChatMessageRow(message = msg)
                        }

                        if (state.isLoadingMore) {
                            item(key = "live_chat_loading_more") {
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(vertical = 8.dp),
                                    contentAlignment = Alignment.Center
                                ) {
                                    CupertinoActivityIndicator(size = 20.dp)
                                }
                            }
                        }
                    }
                }
            }

            // Floating scroll-to-bottom button matching reference video
            androidx.compose.animation.AnimatedVisibility(
                visible = state.messages.isNotEmpty() && !isAtBottom,
                enter = fadeIn() + scaleIn(),
                exit = fadeOut() + scaleOut(),
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .padding(bottom = 12.dp)
            ) {
                Surface(
                    shape = CircleShape,
                    color = MaterialTheme.colorScheme.surface,
                    modifier = Modifier
                        .shadow(4.dp, CircleShape)
                        .border(0.75.dp, dividerColor, CircleShape)
                        .clip(CircleShape)
                        .clickable {
                            coroutineScope.launch {
                                if (state.messages.isNotEmpty()) {
                                    listState.animateScrollToItem(state.messages.lastIndex)
                                }
                            }
                        }
                        .testTag("live_chat_scroll_bottom_button")
                ) {
                    Box(
                        modifier = Modifier.size(48.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Filled.KeyboardArrowDown,
                            contentDescription = "Aşağı düş",
                            tint = glass.textPrimary,
                            modifier = Modifier.size(22.dp)
                        )
                    }
                }
            }
        }

        // Composer only for active live/premiere streams (never fake or shown on ended replays)
        if (state.mode == LiveChatMode.ACTIVE) {
            HorizontalDivider(thickness = 0.75.dp, color = dividerColor)
            if (!isSignedIn) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 12.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = "Mesaj göndərmək üçün Google hesabınızla daxil olun",
                        style = MaterialTheme.typography.bodySmall,
                        color = glass.textSecondary
                    )
                }
            } else if (state.canSendMessages) {
                val inputBg = if (glass.isDark) {
                    Color.White.copy(alpha = 0.08f)
                } else {
                    Color.Black.copy(alpha = 0.05f)
                }
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(22.dp))
                            .background(inputBg)
                            .padding(horizontal = 14.dp, vertical = 10.dp)
                    ) {
                        if (draftText.isEmpty()) {
                            Text(
                                text = "Mesaj yazın...",
                                style = MaterialTheme.typography.bodyMedium,
                                color = glass.textSecondary
                            )
                        }
                        BasicTextField(
                            value = draftText,
                            onValueChange = { if (it.length <= 200) draftText = it },
                            textStyle = TextStyle(
                                color = glass.textPrimary,
                                fontSize = 14.sp
                            ),
                            singleLine = true,
                            cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
                            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send),
                            keyboardActions = KeyboardActions(
                                onSend = {
                                    if (draftText.isNotBlank() && !state.isSending) {
                                        onSendMessage(draftText)
                                    }
                                }
                            ),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("live_chat_input")
                        )
                    }
                    Spacer(modifier = Modifier.width(6.dp))
                    IconButton(
                        onClick = {
                            if (draftText.isNotBlank() && !state.isSending) {
                                onSendMessage(draftText)
                            }
                        },
                        enabled = draftText.isNotBlank() && !state.isSending,
                        modifier = Modifier.testTag("live_chat_send_button")
                    ) {
                        if (state.isSending) {
                            CupertinoActivityIndicator(size = 18.dp)
                        } else {
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.Send,
                                contentDescription = "Göndər",
                                tint = if (draftText.isNotBlank()) MaterialTheme.colorScheme.primary else glass.textSecondary,
                                modifier = Modifier.size(21.dp)
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun LiveChatMessageRow(message: LiveChatMessage) {
    val glass = LocalLiquidGlassColors.current
    val authorColor = when {
        message.isOwner -> Color(0xFFFFB300)
        message.isModerator -> Color(0xFF5E84F1)
        message.isMember -> Color(0xFF2BA640)
        else -> glass.textSecondary
    }

    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.Top
    ) {
        if (message.authorAvatarUrl.isNotBlank()) {
            AsyncImage(
                model = message.authorAvatarUrl,
                contentDescription = message.authorName,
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
                    .background(MaterialTheme.colorScheme.primaryContainer),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = message.authorName.firstOrNull()?.uppercase() ?: "Y",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                    fontWeight = FontWeight.Bold
                )
            }
        }

        Spacer(modifier = Modifier.width(10.dp))

        val primaryColor = MaterialTheme.colorScheme.primary
        val combinedText = remember(message, authorColor, glass.textPrimary, primaryColor) {
            buildAnnotatedString {
                withStyle(
                    SpanStyle(
                        color = authorColor,
                        fontWeight = if (message.isOwner || message.isModerator || message.isMember) {
                            FontWeight.SemiBold
                        } else FontWeight.Medium,
                        fontSize = 13.5.sp
                    )
                ) {
                    append(message.authorName)
                }
                if (message.badgeText.isNotBlank()) {
                    append("  ")
                    withStyle(
                        SpanStyle(
                            color = primaryColor,
                            fontWeight = FontWeight.Bold,
                            fontSize = 12.sp
                        )
                    ) {
                        append(message.badgeText)
                    }
                }
                if (message.text.isNotBlank()) {
                    append("  ")
                    withStyle(
                        SpanStyle(
                            color = glass.textPrimary,
                            fontSize = 13.5.sp
                        )
                    ) {
                        append(message.text)
                    }
                }
            }
        }

        Text(
            text = combinedText,
            lineHeight = 18.sp,
            modifier = Modifier
                .weight(1f)
                .padding(top = 2.dp)
        )
    }
}
