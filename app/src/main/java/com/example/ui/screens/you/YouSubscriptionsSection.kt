package com.example.ui.screens.you

import android.widget.Toast
import androidx.activity.compose.BackHandler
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil.compose.AsyncImage
import com.example.data.local.SubscribedChannelEntity
import com.example.ui.components.LiquidGlassButton
import com.example.ui.components.LiquidGlassCard
import com.example.ui.icons.filled.NotificationsOff
import com.example.ui.icons.filled.Subscriptions
import com.example.ui.icons.outlined.NotificationsNone
import com.example.ui.theme.LocalLiquidGlassColors
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlin.math.abs

private enum class SubscriptionSortOrder(val label: String) {
    RELEVANT("Ən uyğun"),
    ALPHABETICAL("A-Z")
}

private val AvatarPalette = listOf(
    Color(0xFF5B4B9A),
    Color(0xFFB64926),
    Color(0xFF2B6CB0),
    Color(0xFF2F855A),
    Color(0xFF9B2C2C),
    Color(0xFF805AD5),
    Color(0xFF007B83),
    Color(0xFFB7791F)
)

@Composable
fun YouSubscriptionsContent(
    showBackButton: Boolean,
    bottomContentPadding: Dp,
    onBack: () -> Unit,
    onOpenChannel: (String) -> Unit,
    onOpenSearch: () -> Unit,
    onOpenGoogleLogin: (switchAccount: Boolean) -> Unit,
    viewModel: YouViewModel
) {
    val authState by viewModel.authState.collectAsStateWithLifecycle()
    val channels by viewModel.subscriptions.collectAsStateWithLifecycle()
    val isSyncing by viewModel.isSyncingSubscriptions.collectAsStateWithLifecycle()
    val syncError by viewModel.subscriptionsSyncError.collectAsStateWithLifecycle()
    val statusMessage by viewModel.statusMessage.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val glass = LocalLiquidGlassColors.current

    var sortOrder by remember { mutableStateOf(SubscriptionSortOrder.RELEVANT) }
    var showSortMenu by remember { mutableStateOf(false) }
    var pendingUnsubscribe by remember { mutableStateOf<SubscribedChannelEntity?>(null) }
    var visibleCount by remember { mutableIntStateOf(30) }

    val sortedChannels by remember(channels, sortOrder) {
        derivedStateOf {
            when (sortOrder) {
                SubscriptionSortOrder.RELEVANT -> channels
                SubscriptionSortOrder.ALPHABETICAL -> channels.sortedBy { it.channelName.lowercase() }
            }
        }
    }

    val displayedChannels by remember(sortedChannels, visibleCount) {
        derivedStateOf {
            sortedChannels.take(visibleCount.coerceAtLeast(30))
        }
    }

    val listState = rememberLazyListState()

    if (showBackButton) {
        BackHandler { onBack() }
    }

    LaunchedEffect(authState.profile?.userId, authState.isSignedInWithGoogle) {
        if (authState.isSignedInWithGoogle) {
            viewModel.refreshSubscriptionsFromAccount(force = false)
        }
    }

    LaunchedEffect(sortOrder) {
        visibleCount = 30
        if (listState.firstVisibleItemIndex > 0) {
            listState.scrollToItem(0)
        }
    }

    LaunchedEffect(listState, sortedChannels.size) {
        snapshotFlow {
            val total = listState.layoutInfo.totalItemsCount
            val lastVisible = listState.layoutInfo.visibleItemsInfo.lastOrNull()?.index ?: 0
            total to lastVisible
        }
            .map { (total, lastVisible) -> total > 0 && lastVisible >= total - 5 }
            .distinctUntilChanged()
            .collect { nearBottom ->
                if (nearBottom && visibleCount < sortedChannels.size) {
                    visibleCount = (visibleCount + 30).coerceAtMost(sortedChannels.size)
                }
            }
    }

    LaunchedEffect(statusMessage) {
        statusMessage?.let { msg ->
            Toast.makeText(context, msg, Toast.LENGTH_SHORT).show()
            viewModel.clearStatusMessage()
        }
    }

    pendingUnsubscribe?.let { target ->
        AlertDialog(
            onDismissRequest = { pendingUnsubscribe = null },
            title = {
                Text(
                    text = "Abunəlikdən çıxılsın?",
                    fontWeight = FontWeight.Bold
                )
            },
            text = {
                Text(
                    text = "\"${target.channelName}\" kanalının abunəliyi Google/YouTube hesabınızdan ləğv ediləcək."
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        viewModel.unsubscribeChannel(target.channelUrl, target.channelId)
                        pendingUnsubscribe = null
                    },
                    modifier = Modifier.testTag("confirm_unsubscribe_button")
                ) {
                    Text(
                        text = "Abunəlikdən çıx",
                        color = MaterialTheme.colorScheme.error,
                        fontWeight = FontWeight.SemiBold
                    )
                }
            },
            dismissButton = {
                TextButton(
                    onClick = { pendingUnsubscribe = null },
                    modifier = Modifier.testTag("cancel_unsubscribe_button")
                ) {
                    Text("Ləğv et")
                }
            }
        )
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .statusBarsPadding()
            .testTag("subscriptions_screen")
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 760.dp)
                .align(Alignment.TopCenter)
        ) {
            // Top bar
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 8.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                if (showBackButton) {
                    IconButton(
                        onClick = onBack,
                        modifier = Modifier.testTag("subscriptions_back_button")
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = "Geri",
                            tint = glass.textPrimary
                        )
                    }
                } else {
                    Spacer(modifier = Modifier.width(8.dp))
                }

                Text(
                    text = if (showBackButton) "Bütün Abunəliklər" else "Abunəliklər",
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold,
                    color = glass.textPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )

                IconButton(
                    onClick = { viewModel.refreshSubscriptionsFromAccount(force = true) },
                    modifier = Modifier.testTag("subscriptions_refresh_button")
                ) {
                    Icon(
                        imageVector = Icons.Filled.Refresh,
                        contentDescription = "Abunəlikləri yenilə",
                        tint = glass.textPrimary
                    )
                }

                IconButton(
                    onClick = onOpenSearch,
                    modifier = Modifier.testTag("subscriptions_search_button")
                ) {
                    Icon(
                        imageVector = Icons.Filled.Search,
                        contentDescription = "Axtar",
                        tint = glass.textPrimary
                    )
                }
            }

            if (isSyncing) {
                LinearProgressIndicator(
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("subscriptions_sync_progress")
                )
            }

            if (!isSyncing && !syncError.isNullOrBlank()) {
                LiquidGlassCard(
                    shape = RoundedCornerShape(16.dp),
                    contentPadding = PaddingValues(horizontal = 14.dp, vertical = 10.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 6.dp)
                        .testTag("subscriptions_sync_error_banner")
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Text(
                            text = syncError.orEmpty(),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.error,
                            modifier = Modifier.weight(1f)
                        )
                        TextButton(
                            onClick = { viewModel.refreshSubscriptionsFromAccount(force = true) },
                            modifier = Modifier.testTag("subscriptions_retry_button")
                        ) {
                            Text(
                                text = "Yenidən",
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.primary
                            )
                        }
                    }
                }
            }

            // Sort dropdown pill + count badge
            if (channels.isNotEmpty()) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Box {
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = if (glass.isDark) Color.White.copy(alpha = 0.12f) else Color.Black.copy(alpha = 0.06f),
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .clip(RoundedCornerShape(10.dp))
                                .clickable { showSortMenu = true }
                                .testTag("subscriptions_sort_button")
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = sortOrder.label,
                                    style = MaterialTheme.typography.labelLarge,
                                    color = glass.textPrimary,
                                    fontWeight = FontWeight.Medium
                                )
                                Spacer(modifier = Modifier.width(4.dp))
                                Icon(
                                    imageVector = Icons.Filled.ArrowDropDown,
                                    contentDescription = "Sıralamanı dəyiş",
                                    tint = glass.textPrimary,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }

                        DropdownMenu(
                            expanded = showSortMenu,
                            onDismissRequest = { showSortMenu = false }
                        ) {
                            SubscriptionSortOrder.entries.forEach { option ->
                                DropdownMenuItem(
                                    text = {
                                        Text(
                                            text = option.label,
                                            fontWeight = if (option == sortOrder) FontWeight.Bold else FontWeight.Normal
                                        )
                                    },
                                    onClick = {
                                        sortOrder = option
                                        showSortMenu = false
                                    },
                                    modifier = Modifier.testTag("subscriptions_sort_${option.name.lowercase()}")
                                )
                            }
                        }
                    }

                    Text(
                        text = "${channels.size} kanal",
                        style = MaterialTheme.typography.bodySmall,
                        color = glass.textSecondary,
                        modifier = Modifier.testTag("subscriptions_count_label")
                    )
                }
            }

            if (channels.isEmpty()) {
                SubscriptionsEmptyState(
                    isSignedInWithGoogle = authState.isSignedInWithGoogle,
                    isSyncing = isSyncing,
                    onSignIn = { onOpenGoogleLogin(false) },
                    onRefresh = { viewModel.refreshSubscriptionsFromAccount(force = true) },
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(bottom = bottomContentPadding)
                )
            } else {
                LazyColumn(
                    state = listState,
                    modifier = Modifier
                        .fillMaxSize()
                        .testTag("subscriptions_list"),
                    contentPadding = PaddingValues(
                        top = 4.dp,
                        bottom = bottomContentPadding + 16.dp
                    )
                ) {
                    items(
                        items = displayedChannels,
                        key = { it.channelUrl.ifBlank { it.channelId } }
                    ) { channel ->
                        SubscriptionChannelRow(
                            channel = channel,
                            onClick = {
                                val target = channel.channelUrl.ifBlank {
                                    channel.channelId.takeIf { it.isNotBlank() }
                                        ?.let { "https://www.youtube.com/channel/$it" }
                                        .orEmpty()
                                }
                                if (target.isNotBlank()) {
                                    onOpenChannel(target)
                                }
                            },
                            onManageClick = { pendingUnsubscribe = channel }
                        )
                    }

                    if (displayedChannels.size < sortedChannels.size) {
                        item(key = "subscriptions_loading_more") {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = 16.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(24.dp),
                                    strokeWidth = 2.dp,
                                    color = MaterialTheme.colorScheme.primary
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
private fun SubscriptionChannelRow(
    channel: SubscribedChannelEntity,
    onClick: () -> Unit,
    onManageClick: () -> Unit
) {
    val glass = LocalLiquidGlassColors.current
    val avatarColor = remember(channel.channelName, channel.channelId) {
        val seed = (channel.channelId.ifBlank { channel.channelName }).hashCode()
        AvatarPalette[abs(seed) % AvatarPalette.size]
    }
    val pillBg = if (glass.isDark) Color.White.copy(alpha = 0.12f) else Color.Black.copy(alpha = 0.06f)

    Column(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clickable(onClick = onClick)
                .padding(horizontal = 16.dp, vertical = 10.dp)
                .testTag("subscribed_channel_card"),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(46.dp)
                    .clip(CircleShape)
                    .background(avatarColor)
                    .border(0.6.dp, glass.glassBorderBottom.copy(alpha = 0.45f), CircleShape),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = channel.channelName.firstOrNull()?.uppercaseChar()?.toString() ?: "K",
                    color = Color.White,
                    fontSize = 18.sp,
                    fontWeight = FontWeight.SemiBold
                )
                if (channel.avatarUrl.isNotBlank()) {
                    AsyncImage(
                        model = channel.avatarUrl,
                        contentDescription = channel.channelName,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier
                            .fillMaxSize()
                            .clip(CircleShape)
                    )
                }
            }

            Spacer(modifier = Modifier.width(14.dp))

            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = channel.channelName,
                    style = MaterialTheme.typography.bodyLarge,
                    color = glass.textPrimary,
                    fontWeight = FontWeight.Medium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                if (channel.handle.isNotBlank()) {
                    Spacer(modifier = Modifier.height(1.dp))
                    Text(
                        text = channel.handle,
                        style = MaterialTheme.typography.bodySmall,
                        color = glass.textSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            Spacer(modifier = Modifier.width(10.dp))

            Box(
                modifier = Modifier
                    .minimumInteractiveComponentSize()
                    .clip(RoundedCornerShape(50))
                    .background(pillBg)
                    .clickable(onClick = onManageClick)
                    .padding(horizontal = 14.dp, vertical = 9.dp)
                    .testTag("unsubscribe_channel_${channel.channelUrl.hashCode()}"),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Outlined.NotificationsNone,
                    contentDescription = "Abunəliyi idarə et",
                    tint = glass.textPrimary,
                    modifier = Modifier.size(19.dp)
                )
            }
        }

        HorizontalDivider(
            color = glass.glassBorderBottom.copy(alpha = 0.25f),
            thickness = 0.5.dp,
            modifier = Modifier.padding(start = 76.dp, end = 16.dp)
        )
    }
}

@Composable
private fun SubscriptionsEmptyState(
    isSignedInWithGoogle: Boolean,
    isSyncing: Boolean,
    onSignIn: () -> Unit,
    onRefresh: () -> Unit,
    modifier: Modifier = Modifier
) {
    val glass = LocalLiquidGlassColors.current
    Box(
        modifier = modifier.padding(24.dp),
        contentAlignment = Alignment.Center
    ) {
        LiquidGlassCard(
            shape = RoundedCornerShape(24.dp),
            contentPadding = PaddingValues(horizontal = 24.dp, vertical = 28.dp),
            modifier = Modifier
                .fillMaxWidth()
                .widthIn(max = 420.dp)
                .testTag("subscriptions_empty_state")
        ) {
            Column(
                modifier = Modifier.fillMaxWidth(),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Box(
                    modifier = Modifier
                        .size(64.dp)
                        .clip(CircleShape)
                        .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.14f)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = if (isSignedInWithGoogle && !isSyncing) {
                            Icons.Filled.NotificationsOff
                        } else {
                            Icons.Filled.Subscriptions
                        },
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(32.dp)
                    )
                }

                Spacer(modifier = Modifier.height(16.dp))

                Text(
                    text = when {
                        isSyncing -> "Abunəliklər yüklənir..."
                        !isSignedInWithGoogle -> "Abunəliklərinizi görmək üçün daxil olun"
                        else -> "Abunəliyiniz yoxdur"
                    },
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = glass.textPrimary,
                    textAlign = TextAlign.Center
                )

                Spacer(modifier = Modifier.height(8.dp))

                Text(
                    text = when {
                        isSyncing -> "Real Google/YouTube hesabınızdan kanallar gətirilir."
                        !isSignedInWithGoogle -> "Google hesabınızla daxil olduqda abunə olduğunuz bütün kanallar burada göstəriləcək."
                        else -> "YouTube-da kanallara abunə olduqda və ya yenilədikdə bu siyahıda görünəcək."
                    },
                    style = MaterialTheme.typography.bodyMedium,
                    color = glass.textSecondary,
                    textAlign = TextAlign.Center
                )

                if (!isSyncing) {
                    Spacer(modifier = Modifier.height(20.dp))
                    if (!isSignedInWithGoogle) {
                        LiquidGlassButton(
                            onClick = onSignIn,
                            modifier = Modifier.testTag("subscriptions_signin_button")
                        ) {
                            Text(
                                text = "Google hesabı ilə daxil ol",
                                fontWeight = FontWeight.SemiBold,
                                color = Color.White
                            )
                        }
                    } else {
                        LiquidGlassButton(
                            onClick = onRefresh,
                            modifier = Modifier.testTag("subscriptions_empty_refresh_button")
                        ) {
                            Text(
                                text = "Yenilə",
                                fontWeight = FontWeight.SemiBold,
                                color = Color.White
                            )
                        }
                    }
                }
            }
        }
    }
}
