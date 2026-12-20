package com.example.ui.components

import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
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
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import com.example.ui.icons.automirrored.filled.Reply
import androidx.compose.material.icons.automirrored.filled.Send
import com.example.ui.icons.automirrored.outlined.Comment
import androidx.compose.material.icons.filled.CheckCircle
import com.example.ui.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.Close
import com.example.ui.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.MoreVert
import com.example.ui.icons.filled.PushPin
import androidx.compose.material.icons.outlined.Info
import com.example.ui.icons.outlined.Schedule
import androidx.compose.material.icons.outlined.ThumbUp
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.LinkAnnotation
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextLinkStyles
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.example.R
import com.example.data.model.AzFormatters
import com.example.data.model.CommentFilter
import com.example.data.model.CommentModel
import com.example.data.model.CommentTextParser
import com.example.data.model.CommentTextSegment
import com.example.data.model.CommentTopicModel
import com.example.data.model.CommentsUiState
import com.example.link.YouTubeDeepLinkManager
import com.example.link.YouTubeLinkParser
import com.example.ui.theme.CrimsonCoral
import com.example.ui.theme.LocalLiquidGlassColors

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CommentsBottomSheet(
    commentsState: CommentsUiState,
    totalCountHint: Long = -1L,
    onSelectFilter: (CommentFilter) -> Unit,
    onOpenTopic: (CommentTopicModel) -> Unit,
    onCloseTopic: () -> Unit,
    onLoadMore: () -> Unit,
    onRetry: () -> Unit,
    onToggleReplies: (CommentModel) -> Unit,
    onLoadMoreReplies: (CommentModel) -> Unit,
    onSeekTimestampMs: (Long) -> Unit,
    onOpenChannel: (String) -> Unit = {},
    onDismiss: () -> Unit,
    isSignedIn: Boolean = false,
    onSubmitComment: (String) -> Unit = {},
    onStartReply: (CommentModel) -> Unit = {},
    onCancelReply: () -> Unit = {},
    onDeleteComment: (CommentModel, String?) -> Unit = { _, _ -> },
    onClearActionFeedback: () -> Unit = {}
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surface
    ) {
        CommentsSheetContent(
            commentsState = commentsState,
            totalCountHint = totalCountHint,
            onSelectFilter = onSelectFilter,
            onOpenTopic = onOpenTopic,
            onCloseTopic = onCloseTopic,
            onLoadMore = onLoadMore,
            onRetry = onRetry,
            onToggleReplies = onToggleReplies,
            onLoadMoreReplies = onLoadMoreReplies,
            onSeekTimestampMs = onSeekTimestampMs,
            onOpenChannel = onOpenChannel,
            onDismiss = onDismiss,
            isSignedIn = isSignedIn,
            onSubmitComment = onSubmitComment,
            onStartReply = onStartReply,
            onCancelReply = onCancelReply,
            onDeleteComment = onDeleteComment,
            onClearActionFeedback = onClearActionFeedback
        )
    }
}

@Composable
fun CommentsSheetContent(
    commentsState: CommentsUiState,
    totalCountHint: Long = -1L,
    onSelectFilter: (CommentFilter) -> Unit,
    onOpenTopic: (CommentTopicModel) -> Unit,
    onCloseTopic: () -> Unit,
    onLoadMore: () -> Unit,
    onRetry: () -> Unit,
    onToggleReplies: (CommentModel) -> Unit,
    onLoadMoreReplies: (CommentModel) -> Unit,
    onSeekTimestampMs: (Long) -> Unit,
    onOpenChannel: (String) -> Unit = {},
    onDismiss: () -> Unit,
    isSignedIn: Boolean = false,
    onSubmitComment: (String) -> Unit = {},
    onStartReply: (CommentModel) -> Unit = {},
    onCancelReply: () -> Unit = {},
    onDeleteComment: (CommentModel, String?) -> Unit = { _, _ -> },
    onClearActionFeedback: () -> Unit = {}
) {
    val glass = LocalLiquidGlassColors.current
    val context = LocalContext.current
    var showInfoDialog by remember { mutableStateOf(false) }
    var draftText by remember(commentsState.videoId) { mutableStateOf("") }
    var commentPendingDelete by remember { mutableStateOf<Pair<CommentModel, String?>?>(null) }

    LaunchedEffect(commentsState.commentActionMessage, commentsState.commentActionError) {
        val successMsg = commentsState.commentActionMessage
        val errMsg = commentsState.commentActionError
        if (!successMsg.isNullOrBlank()) {
            if (successMsg == "Şərh göndərildi" || successMsg == "Cavab göndərildi") {
                draftText = ""
            }
            Toast.makeText(context, successMsg, Toast.LENGTH_SHORT).show()
            onClearActionFeedback()
        } else if (!errMsg.isNullOrBlank()) {
            Toast.makeText(context, errMsg, Toast.LENGTH_SHORT).show()
            onClearActionFeedback()
        }
    }

    val inTopicDrilldown = commentsState.selectedFilter == CommentFilter.TOPICS && commentsState.selectedTopic != null
    if (inTopicDrilldown) {
        BackHandler { onCloseTopic() }
    }

    val effectiveTotalCount = commentsState.totalCommentCount.takeIf { it >= 0L }
        ?: totalCountHint.takeIf { it >= 0L }
        ?: -1L

    val timestampBlue = if (glass.isDark) Color(0xFF3EA6FF) else Color(0xFF065FD4)

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .imePadding()
            .navigationBarsPadding()
            .heightIn(min = 340.dp, max = 660.dp)
    ) {
        // Header Bar
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 16.dp, end = 8.dp, top = 2.dp, bottom = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            if (inTopicDrilldown) {
                Row(
                    modifier = Modifier.weight(1f),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    IconButton(
                        onClick = onCloseTopic,
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("comments_topic_back_button")
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = "Mövzulara qayıt",
                            tint = glass.textPrimary
                        )
                    }
                    Spacer(modifier = Modifier.width(4.dp))
                    Column {
                        Text(
                            text = "Mövzular",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            color = glass.textPrimary
                        )
                        Text(
                            text = commentsState.selectedTopic?.title.orEmpty(),
                            style = MaterialTheme.typography.labelMedium,
                            color = glass.textSecondary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            } else {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.weight(1f)
                ) {
                    Text(
                        text = "Şərhlər",
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold,
                        color = glass.textPrimary
                    )
                    if (effectiveTotalCount >= 0L) {
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = AzFormatters.formatCompactCount(effectiveTotalCount),
                            style = MaterialTheme.typography.bodyMedium,
                            color = glass.textSecondary
                        )
                    }
                }
            }

            Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(
                    onClick = { showInfoDialog = true },
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .testTag("comments_info_button")
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Info,
                        contentDescription = "Şərhlər haqqında",
                        tint = glass.textSecondary
                    )
                }
                IconButton(
                    onClick = onDismiss,
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .testTag("comments_close_button")
                ) {
                    Icon(
                        imageVector = Icons.Filled.Close,
                        contentDescription = "Bağla",
                        tint = glass.textPrimary
                    )
                }
            }
        }

        // Filter Chips Row (only shown when not disabled and not inside a specific topic thread)
        if (!commentsState.commentsDisabled && !inTopicDrilldown) {
            val showTopicsChip = commentsState.hasTopicsFilter && commentsState.topics.isNotEmpty()
            val showTimedChip = commentsState.hasTimedFilter && !commentsState.timedContinuation.isNullOrBlank()

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState())
                    .padding(horizontal = 16.dp, vertical = 6.dp)
                    .testTag("comments_filter_row"),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                CommentFilterChip(
                    label = "Yuxarı",
                    selected = commentsState.selectedFilter == CommentFilter.TOP,
                    onClick = { onSelectFilter(CommentFilter.TOP) },
                    modifier = Modifier.testTag("comments_filter_top")
                )

                if (showTopicsChip) {
                    CommentFilterChip(
                        label = "Mövzular",
                        selected = commentsState.selectedFilter == CommentFilter.TOPICS,
                        onClick = { onSelectFilter(CommentFilter.TOPICS) },
                        leadingIcon = {
                            Icon(
                                painter = painterResource(id = R.drawable.ic_comment_topics_sparkle),
                                contentDescription = null,
                                tint = if (commentsState.selectedFilter == CommentFilter.TOPICS) {
                                    MaterialTheme.colorScheme.surface
                                } else {
                                    glass.textPrimary
                                },
                                modifier = Modifier.size(15.dp)
                            )
                        },
                        modifier = Modifier.testTag("comments_filter_topics")
                    )
                }

                if (showTimedChip) {
                    CommentFilterChip(
                        label = "Vaxtlı",
                        selected = commentsState.selectedFilter == CommentFilter.TIMED,
                        onClick = { onSelectFilter(CommentFilter.TIMED) },
                        leadingIcon = {
                            Icon(
                                imageVector = Icons.Outlined.Schedule,
                                contentDescription = null,
                                tint = if (commentsState.selectedFilter == CommentFilter.TIMED) {
                                    MaterialTheme.colorScheme.surface
                                } else {
                                    glass.textPrimary
                                },
                                modifier = Modifier.size(15.dp)
                            )
                        },
                        modifier = Modifier.testTag("comments_filter_timed")
                    )
                }

                CommentFilterChip(
                    label = "Ən son",
                    selected = commentsState.selectedFilter == CommentFilter.NEWEST,
                    onClick = { onSelectFilter(CommentFilter.NEWEST) },
                    modifier = Modifier.testTag("comments_filter_newest")
                )
            }
        }

        HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.45f))

        // Sheet Body
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f, fill = false)
        ) {
            when {
                commentsState.commentsDisabled -> {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(32.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = "Bu video üçün şərhlər deaktiv edilib.",
                            style = MaterialTheme.typography.bodyLarge,
                            color = glass.textSecondary
                        )
                    }
                }

                commentsState.selectedFilter == CommentFilter.TOPICS && commentsState.selectedTopic == null -> {
                    CommentTopicsListView(
                        topics = commentsState.topics,
                        isLoading = commentsState.topicsLoading,
                        onOpenTopic = onOpenTopic,
                        onShowInfo = { showInfoDialog = true }
                    )
                }

                commentsState.activeLoading && commentsState.activeComments.isEmpty() -> {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(44.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        CupertinoActivityIndicator(size = 32.dp)
                    }
                }

                commentsState.activeError != null && commentsState.activeComments.isEmpty() -> {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(24.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Text(
                            text = commentsState.activeError.orEmpty(),
                            style = MaterialTheme.typography.bodyMedium,
                            color = glass.textSecondary
                        )
                        Spacer(modifier = Modifier.height(10.dp))
                        TextButton(onClick = onRetry) {
                            Text("Yenidən cəhd et")
                        }
                    }
                }

                commentsState.activeComments.isEmpty() -> {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(36.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = "Hələ şərh yoxdur.",
                            style = MaterialTheme.typography.bodyLarge,
                            color = glass.textSecondary
                        )
                    }
                }

                else -> {
                    val listState = rememberLazyListState()
                    val shouldLoadMore by remember(commentsState.activeComments.size, commentsState.activeHasMore) {
                        derivedStateOf {
                            val totalItems = listState.layoutInfo.totalItemsCount
                            val lastVisible = listState.layoutInfo.visibleItemsInfo.lastOrNull()?.index ?: 0
                            totalItems > 0 && lastVisible >= totalItems - 3
                        }
                    }

                    LaunchedEffect(shouldLoadMore, commentsState.activeHasMore, commentsState.activeLoading) {
                        if (shouldLoadMore && commentsState.activeHasMore && !commentsState.activeLoading) {
                            onLoadMore()
                        }
                    }

                    LazyColumn(
                        state = listState,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("comments_list"),
                        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
                        verticalArrangement = Arrangement.spacedBy(14.dp)
                    ) {
                        if (inTopicDrilldown) {
                            item(key = "topic_header_banner") {
                                Surface(
                                    shape = RoundedCornerShape(12.dp),
                                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.65f),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Icon(
                                            painter = painterResource(id = R.drawable.ic_comment_topics_sparkle),
                                            contentDescription = null,
                                            tint = glass.textPrimary,
                                            modifier = Modifier.size(16.dp)
                                        )
                                        Spacer(modifier = Modifier.width(8.dp))
                                        Text(
                                            text = commentsState.selectedTopic?.title.orEmpty(),
                                            style = MaterialTheme.typography.titleSmall,
                                            fontWeight = FontWeight.SemiBold,
                                            color = glass.textPrimary
                                        )
                                    }
                                }
                            }
                        }

                        items(commentsState.activeComments, key = { it.id }) { comment ->
                            CommentThreadItem(
                                comment = comment,
                                timestampBlue = timestampBlue,
                                isTimedFilterActive = commentsState.selectedFilter == CommentFilter.TIMED,
                                deletingCommentIds = commentsState.deletingCommentIds,
                                onSeekTimestampMs = onSeekTimestampMs,
                                onToggleReplies = { onToggleReplies(comment) },
                                onLoadMoreReplies = { onLoadMoreReplies(comment) },
                                onStartReply = { onStartReply(comment) },
                                onRequestDelete = { target, parentId -> commentPendingDelete = target to parentId },
                                onOpenChannel = onOpenChannel
                            )
                        }

                        if (commentsState.activeHasMore) {
                            item(key = "comments_load_more_footer") {
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(vertical = 8.dp),
                                    contentAlignment = Alignment.Center
                                ) {
                                    if (commentsState.activeLoading) {
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.Center
                                        ) {
                                            CupertinoActivityIndicator(size = 18.dp)
                                            Spacer(modifier = Modifier.width(8.dp))
                                            Text(
                                                text = "Daha çox şərh yüklənir...",
                                                style = MaterialTheme.typography.bodySmall,
                                                color = glass.textSecondary
                                            )
                                        }
                                    } else {
                                        TextButton(
                                            onClick = onLoadMore,
                                            modifier = Modifier.testTag("comments_load_more_button")
                                        ) {
                                            Text("Daha çox şərh yüklə")
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        // Bottom Sticky Comment / Reply Composer
        if (!commentsState.commentsDisabled) {
            HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.45f))
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(MaterialTheme.colorScheme.surface)
                    .padding(horizontal = 14.dp, vertical = 10.dp)
            ) {
                val replyTarget = commentsState.replyingToComment
                if (replyTarget != null) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(bottom = 6.dp)
                            .clip(RoundedCornerShape(10.dp))
                            .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.65f))
                            .padding(horizontal = 10.dp, vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = "${replyTarget.authorName} adlı istifadəçiyə cavab",
                            style = MaterialTheme.typography.labelMedium,
                            color = glass.textPrimary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f)
                        )
                        IconButton(
                            onClick = onCancelReply,
                            modifier = Modifier.testTag("comment_cancel_reply_button")
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Close,
                                contentDescription = "Cavabı ləğv et",
                                tint = glass.textSecondary,
                                modifier = Modifier.size(16.dp)
                            )
                        }
                    }
                }

                val isSubmitting = commentsState.isPostingComment || commentsState.isPostingReply
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedTextField(
                        value = draftText,
                        onValueChange = { draftText = it },
                        placeholder = {
                            Text(
                                text = when {
                                    !isSignedIn -> "Şərh yazmaq üçün daxil olun..."
                                    replyTarget != null -> "Cavab yazın..."
                                    else -> "Şərh yazın..."
                                },
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        },
                        maxLines = 3,
                        shape = RoundedCornerShape(22.dp),
                        modifier = Modifier
                            .weight(1f)
                            .testTag("comment_compose_input")
                    )
                    IconButton(
                        onClick = {
                            if (draftText.isNotBlank() && !isSubmitting) {
                                onSubmitComment(draftText)
                            }
                        },
                        enabled = draftText.isNotBlank() && !isSubmitting,
                        modifier = Modifier.testTag("comment_send_button")
                    ) {
                        if (isSubmitting) {
                            CupertinoActivityIndicator(size = 20.dp)
                        } else {
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.Send,
                                contentDescription = "Şərhi göndər",
                                tint = if (draftText.isNotBlank()) MaterialTheme.colorScheme.primary else glass.textSecondary
                            )
                        }
                    }
                }
            }
        }
    }

    if (showInfoDialog) {
        AlertDialog(
            onDismissRequest = { showInfoDialog = false },
            title = {
                Text(
                    text = "Şərhlər haqqında",
                    style = MaterialTheme.typography.titleLarge
                )
            },
            text = {
                Text(
                    text = "Yuxarı filtri ən populyar şərhləri, Ən son filtri isə ən yeni şərhləri göstərir. Video üçün YouTube tərəfindən rəsmi olaraq yaradılmış Mövzular və ya Vaxtlı şərhlər mövcud olduqda uyğun filtrlər avtomatik aktivləşir. Şərhlərdəki göy rəngli video vaxtlarına klikləyərək həmin saniyəyə keçid edə bilərsiniz.",
                    style = MaterialTheme.typography.bodyMedium
                )
            },
            confirmButton = {
                TextButton(onClick = { showInfoDialog = false }) {
                    Text("Anladım")
                }
            }
        )
    }

    commentPendingDelete?.let { (target, parentId) ->
        AlertDialog(
            onDismissRequest = { commentPendingDelete = null },
            title = { Text("Şərhi sil") },
            text = { Text("Bu şərhi YouTube hesabınızdan silmək istədiyinizə əminsiniz?") },
            confirmButton = {
                TextButton(
                    onClick = {
                        commentPendingDelete = null
                        onDeleteComment(target, parentId)
                    },
                    modifier = Modifier.testTag("confirm_delete_comment_button")
                ) {
                    Text("Sil", color = MaterialTheme.colorScheme.error)
                }
            },
            dismissButton = {
                TextButton(onClick = { commentPendingDelete = null }) {
                    Text("Ləğv et")
                }
            }
        )
    }
}

@Composable
private fun CommentFilterChip(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    leadingIcon: (@Composable () -> Unit)? = null
) {
    val glass = LocalLiquidGlassColors.current
    val containerColor = if (selected) {
        MaterialTheme.colorScheme.onSurface
    } else {
        MaterialTheme.colorScheme.surfaceVariant
    }
    val contentColor = if (selected) {
        MaterialTheme.colorScheme.surface
    } else {
        glass.textPrimary
    }

    Surface(
        shape = RoundedCornerShape(10.dp),
        color = containerColor,
        modifier = modifier
            .clip(RoundedCornerShape(10.dp))
            .clickable(onClick = onClick)
            .heightIn(min = 36.dp)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            if (leadingIcon != null) {
                leadingIcon()
                Spacer(modifier = Modifier.width(6.dp))
            }
            Text(
                text = label,
                style = MaterialTheme.typography.labelLarge,
                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                color = contentColor
            )
        }
    }
}

@Composable
private fun CommentTopicsListView(
    topics: List<CommentTopicModel>,
    isLoading: Boolean,
    onOpenTopic: (CommentTopicModel) -> Unit,
    onShowInfo: () -> Unit
) {
    val glass = LocalLiquidGlassColors.current
    if (isLoading && topics.isEmpty()) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .padding(44.dp),
            contentAlignment = Alignment.Center
        ) {
            CupertinoActivityIndicator(size = 32.dp)
        }
        return
    }

    LazyColumn(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("comments_topics_list"),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        item(key = "topics_ai_disclaimer") {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 4.dp)
                    .testTag("comments_topics_disclaimer"),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = "Sİ tərəfindən ümumiləşdirilib • Keyfiyyət və dəqiqlik fərqli ola bilər",
                    style = MaterialTheme.typography.bodySmall,
                    color = glass.textSecondary,
                    modifier = Modifier.weight(1f)
                )
                IconButton(
                    onClick = onShowInfo,
                    modifier = Modifier.size(32.dp)
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Info,
                        contentDescription = "Mövzular haqqında",
                        tint = glass.textSecondary,
                        modifier = Modifier.size(16.dp)
                    )
                }
            }
        }

        items(topics, key = { it.id }) { topic ->
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(14.dp))
                    .clickable { onOpenTopic(topic) }
                    .testTag("comment_topic_card_${topic.id}")
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = topic.title,
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = glass.textPrimary
                        )
                        if (topic.summarySnippet.isNotBlank()) {
                            Spacer(modifier = Modifier.height(6.dp))
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                if (topic.sampleAuthorAvatarUrl.isNotBlank()) {
                                    AsyncImage(
                                        model = topic.sampleAuthorAvatarUrl,
                                        contentDescription = topic.sampleAuthorName.ifBlank { null },
                                        contentScale = ContentScale.Crop,
                                        modifier = Modifier
                                            .size(20.dp)
                                            .clip(CircleShape)
                                            .background(MaterialTheme.colorScheme.surfaceVariant)
                                    )
                                    Spacer(modifier = Modifier.width(8.dp))
                                }
                                Text(
                                    text = topic.summarySnippet,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = glass.textSecondary,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }
                    Spacer(modifier = Modifier.width(8.dp))
                    Icon(
                        imageVector = Icons.Filled.ChevronRight,
                        contentDescription = null,
                        tint = glass.textSecondary
                    )
                }
            }
        }
    }
}

@Composable
private fun CommentThreadItem(
    comment: CommentModel,
    timestampBlue: Color,
    isTimedFilterActive: Boolean,
    deletingCommentIds: Set<String>,
    onSeekTimestampMs: (Long) -> Unit,
    onToggleReplies: () -> Unit,
    onLoadMoreReplies: () -> Unit,
    onStartReply: () -> Unit,
    onRequestDelete: (CommentModel, String?) -> Unit,
    onOpenChannel: (String) -> Unit
) {
    val glass = LocalLiquidGlassColors.current
    val isTimed = comment.isTimedComment || (isTimedFilterActive && comment.timedTimestampSeconds != null)

    Column(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .then(
                    if (isTimed) {
                        Modifier
                            .clip(RoundedCornerShape(12.dp))
                            .background(timestampBlue.copy(alpha = 0.08f))
                            .border(1.dp, timestampBlue.copy(alpha = 0.25f), RoundedCornerShape(12.dp))
                            .padding(10.dp)
                    } else {
                        Modifier
                    }
                ),
            verticalAlignment = Alignment.Top
        ) {
            if (isTimed) {
                Box(
                    modifier = Modifier
                        .width(3.dp)
                        .height(36.dp)
                        .clip(RoundedCornerShape(2.dp))
                        .background(timestampBlue)
                )
                Spacer(modifier = Modifier.width(8.dp))
            }

            CommentRowBody(
                comment = comment,
                isReply = false,
                isTimedBadgeVisible = isTimed,
                isDeleting = deletingCommentIds.contains(comment.id),
                timestampBlue = timestampBlue,
                onSeekTimestampMs = onSeekTimestampMs,
                onOpenChannel = onOpenChannel,
                onToggleReplies = onToggleReplies,
                onStartReply = onStartReply,
                onRequestDelete = { onRequestDelete(comment, null) }
            )
        }

        // Replies Expansion Thread
        AnimatedVisibility(visible = comment.areRepliesExpanded) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 42.dp, top = 10.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                comment.replies.forEach { reply ->
                    Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.Top) {
                        CommentRowBody(
                            comment = reply,
                            isReply = true,
                            isTimedBadgeVisible = reply.isTimedComment,
                            isDeleting = deletingCommentIds.contains(reply.id),
                            timestampBlue = timestampBlue,
                            onSeekTimestampMs = onSeekTimestampMs,
                            onOpenChannel = onOpenChannel,
                            onToggleReplies = {},
                            onStartReply = onStartReply,
                            onRequestDelete = { onRequestDelete(reply, comment.id) }
                        )
                    }
                }

                if (comment.isLoadingReplies) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.padding(vertical = 4.dp)
                    ) {
                        CupertinoActivityIndicator(size = 16.dp)
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = "Cavablar yüklənir...",
                            style = MaterialTheme.typography.bodySmall,
                            color = glass.textSecondary
                        )
                    }
                } else if (comment.repliesError != null) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            text = comment.repliesError,
                            style = MaterialTheme.typography.bodySmall,
                            color = glass.textSecondary,
                            modifier = Modifier.weight(1f)
                        )
                        TextButton(onClick = onLoadMoreReplies) {
                            Text("Yenidən cəhd et", color = timestampBlue)
                        }
                    }
                } else if (!comment.repliesContinuation.isNullOrBlank() || !comment.repliesNextPageToken.isNullOrBlank()) {
                    Text(
                        text = "Daha çox cavab",
                        style = MaterialTheme.typography.labelLarge,
                        color = timestampBlue,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier
                            .clip(RoundedCornerShape(8.dp))
                            .clickable(onClick = onLoadMoreReplies)
                            .padding(horizontal = 6.dp, vertical = 4.dp)
                            .testTag("comment_more_replies_${comment.id}")
                    )
                }
            }
        }
    }
}

@Composable
private fun CommentRowBody(
    comment: CommentModel,
    isReply: Boolean,
    isTimedBadgeVisible: Boolean,
    isDeleting: Boolean,
    timestampBlue: Color,
    onSeekTimestampMs: (Long) -> Unit,
    onOpenChannel: (String) -> Unit,
    onToggleReplies: () -> Unit,
    onStartReply: () -> Unit,
    onRequestDelete: () -> Unit
) {
    val glass = LocalLiquidGlassColors.current
    val context = LocalContext.current
    @Suppress("DEPRECATION")
    val clipboard = LocalClipboardManager.current
    var menuExpanded by remember { mutableStateOf(false) }
    var textExpanded by remember(comment.id) { mutableStateOf(false) }
    var hasOverflow by remember(comment.id) { mutableStateOf(false) }

    val avatarSize = if (isReply) 26.dp else 34.dp

    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.Top
    ) {
        AsyncImage(
            model = comment.authorAvatarUrl,
            contentDescription = comment.authorName.ifBlank { "İstifadəçi" },
            contentScale = ContentScale.Crop,
            modifier = Modifier
                .size(avatarSize)
                .clip(CircleShape)
                .background(MaterialTheme.colorScheme.surfaceVariant)
                .then(
                    if (comment.authorChannelUrl.isNotBlank()) {
                        Modifier.clickable { onOpenChannel(comment.authorChannelUrl) }
                    } else Modifier
                )
        )
        Spacer(modifier = Modifier.width(10.dp))

        Column(modifier = Modifier.weight(1f)) {
            if (isTimedBadgeVisible && comment.timedTimestampSeconds != null) {
                val badgeLabel = comment.timedTimestampText.ifBlank {
                    AzFormatters.formatDuration(comment.timedTimestampSeconds, false).ifBlank { "0:00" }
                }
                Row(
                    modifier = Modifier
                        .padding(bottom = 4.dp)
                        .clip(RoundedCornerShape(8.dp))
                        .background(timestampBlue.copy(alpha = 0.16f))
                        .clickable { onSeekTimestampMs(comment.timedTimestampSeconds * 1000L) }
                        .padding(horizontal = 8.dp, vertical = 3.dp)
                        .testTag("timed_comment_badge_${comment.id}"),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Schedule,
                        contentDescription = "Vaxtlı şərh",
                        tint = timestampBlue,
                        modifier = Modifier.size(13.dp)
                    )
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(
                        text = badgeLabel,
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.Bold,
                        color = timestampBlue
                    )
                }
            }

            if (comment.isPinned) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.padding(bottom = 2.dp)
                ) {
                    Icon(
                        imageVector = Icons.Filled.PushPin,
                        contentDescription = "Sabitlənib",
                        tint = glass.textSecondary,
                        modifier = Modifier.size(12.dp)
                    )
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(
                        text = "Sabitlənib",
                        style = MaterialTheme.typography.labelSmall,
                        color = glass.textSecondary
                    )
                }
            }

            // Author + date + edited line
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.weight(1f)
                ) {
                    Text(
                        text = comment.authorName,
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = glass.textSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.widthIn(max = 180.dp)
                    )
                    if (comment.isVerified) {
                        Spacer(modifier = Modifier.width(4.dp))
                        Icon(
                            imageVector = Icons.Filled.CheckCircle,
                            contentDescription = "Təsdiqlənib",
                            tint = glass.textSecondary,
                            modifier = Modifier.size(12.dp)
                        )
                    }
                    if (comment.dateText.isNotBlank()) {
                        Text(
                            text = buildString {
                                append(" • ")
                                append(comment.dateText)
                                if (comment.isEdited) append(" (redaktə edilib)")
                            },
                            style = MaterialTheme.typography.labelSmall,
                            color = glass.textSecondary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }

                Box {
                    if (isDeleting) {
                        CupertinoActivityIndicator(size = 16.dp)
                    } else {
                        IconButton(
                            onClick = { menuExpanded = true },
                            modifier = Modifier.testTag("comment_menu_button_${comment.id}")
                        ) {
                            Icon(
                                imageVector = Icons.Filled.MoreVert,
                                contentDescription = "Şərh seçimləri",
                                tint = glass.textSecondary,
                                modifier = Modifier.size(16.dp)
                            )
                        }
                        DropdownMenu(
                            expanded = menuExpanded,
                            onDismissRequest = { menuExpanded = false }
                        ) {
                            DropdownMenuItem(
                                text = { Text("Mətni kopyala") },
                                onClick = {
                                    menuExpanded = false
                                    clipboard.setText(AnnotatedString(comment.text))
                                    Toast.makeText(context, "Şərh kopyalandı", Toast.LENGTH_SHORT).show()
                                }
                            )
                            if (comment.isOwnComment) {
                                DropdownMenuItem(
                                    text = { Text("Sil", color = MaterialTheme.colorScheme.error) },
                                    leadingIcon = {
                                        Icon(
                                            imageVector = Icons.Filled.DeleteOutline,
                                            contentDescription = null,
                                            tint = MaterialTheme.colorScheme.error
                                        )
                                    },
                                    onClick = {
                                        menuExpanded = false
                                        onRequestDelete()
                                    },
                                    modifier = Modifier.testTag("comment_delete_option_${comment.id}")
                                )
                            }
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(2.dp))

            // Comment Body with ONLY timestamps in blue & clickable; normal comment text preserves textPrimary
            val segments = remember(comment.text) {
                CommentTextParser.parseCommentText(comment.text)
            }
            val annotatedText = remember(segments, timestampBlue, glass.textPrimary) {
                buildAnnotatedString {
                    segments.forEachIndexed { idx, seg ->
                        when (seg) {
                            is CommentTextSegment.PlainText -> append(seg.text)
                            is CommentTextSegment.Timestamp -> {
                                pushLink(
                                    LinkAnnotation.Clickable(
                                        tag = "comment_ts_$idx",
                                        styles = TextLinkStyles(
                                            style = SpanStyle(
                                                color = timestampBlue,
                                                fontWeight = FontWeight.SemiBold
                                            )
                                        ),
                                        linkInteractionListener = {
                                            onSeekTimestampMs(seg.seconds * 1000L)
                                        }
                                    )
                                )
                                append(seg.displayText)
                                pop()
                            }
                            is CommentTextSegment.Url -> {
                                pushLink(
                                    LinkAnnotation.Clickable(
                                        tag = "comment_url_$idx",
                                        styles = TextLinkStyles(
                                            style = SpanStyle(
                                                color = glass.textPrimary,
                                                fontWeight = FontWeight.Medium
                                            )
                                        ),
                                        linkInteractionListener = {
                                            if (YouTubeLinkParser.isYouTubeUrl(seg.url)) {
                                                YouTubeDeepLinkManager.openInternal(seg.url)
                                            } else {
                                                runCatching {
                                                    val intent = Intent(Intent.ACTION_VIEW, Uri.parse(seg.url)).apply {
                                                        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                                                    }
                                                    context.startActivity(intent)
                                                }
                                            }
                                        }
                                    )
                                )
                                append(seg.displayText)
                                pop()
                            }
                        }
                    }
                }
            }

            Text(
                text = annotatedText,
                style = MaterialTheme.typography.bodyMedium,
                color = glass.textPrimary,
                maxLines = if (textExpanded) Int.MAX_VALUE else 5,
                overflow = TextOverflow.Ellipsis,
                onTextLayout = { layout ->
                    if (!textExpanded && layout.hasVisualOverflow) {
                        hasOverflow = true
                    }
                },
                modifier = Modifier.testTag("comment_body_${comment.id}")
            )

            if (hasOverflow) {
                Text(
                    text = if (textExpanded) "Daha az" else "Daha çox",
                    style = MaterialTheme.typography.labelMedium,
                    color = glass.textSecondary,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier
                        .clickable { textExpanded = !textExpanded }
                        .padding(top = 2.dp)
                )
            }

            Spacer(modifier = Modifier.height(6.dp))

            // Actions Bar (Likes, Creator Heart, Reply count icon)
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        imageVector = Icons.Outlined.ThumbUp,
                        contentDescription = "Bəyənmə",
                        tint = glass.textSecondary,
                        modifier = Modifier.size(15.dp)
                    )
                    if (comment.likeCountText.isNotBlank()) {
                        Spacer(modifier = Modifier.width(5.dp))
                        Text(
                            text = comment.likeCountText,
                            style = MaterialTheme.typography.bodySmall,
                            color = glass.textSecondary
                        )
                    }
                }

                if (!isReply && comment.replyCount > 0) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .clip(RoundedCornerShape(6.dp))
                            .clickable(onClick = onToggleReplies)
                            .padding(horizontal = 4.dp, vertical = 2.dp)
                    ) {
                        Icon(
                            painter = painterResource(id = R.drawable.ic_comment_custom),
                            contentDescription = "Cavablar",
                            tint = glass.textSecondary,
                            modifier = Modifier.size(14.dp)
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(
                            text = comment.replyCount.toString(),
                            style = MaterialTheme.typography.bodySmall,
                            color = glass.textSecondary
                        )
                    }
                }

                if (!isReply && !comment.createReplyParams.isNullOrBlank()) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .clip(RoundedCornerShape(6.dp))
                            .clickable(onClick = onStartReply)
                            .padding(horizontal = 6.dp, vertical = 4.dp)
                            .testTag("comment_reply_button_${comment.id}")
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.Reply,
                            contentDescription = "Cavabla",
                            tint = glass.textSecondary,
                            modifier = Modifier.size(14.dp)
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(
                            text = "Cavabla",
                            style = MaterialTheme.typography.labelMedium,
                            color = glass.textSecondary
                        )
                    }
                }

                if (comment.isHearted) {
                    Icon(
                        imageVector = Icons.Filled.Favorite,
                        contentDescription = "Müəllif bəyənib",
                        tint = CrimsonCoral,
                        modifier = Modifier.size(15.dp)
                    )
                }
            }

            // Expandable Replies CTA (e.g. "12 cavab")
            if (!isReply && (comment.replyCount > 0 || comment.replies.isNotEmpty())) {
                val countLabel = comment.replyCount.coerceAtLeast(comment.replies.size)
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = if (comment.areRepliesExpanded) "Cavabları gizlət" else "$countLabel cavab",
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.SemiBold,
                    color = timestampBlue,
                    modifier = Modifier
                        .clip(RoundedCornerShape(8.dp))
                        .clickable(onClick = onToggleReplies)
                        .padding(horizontal = 6.dp, vertical = 4.dp)
                        .testTag("comment_replies_toggle_${comment.id}")
                )
            }
        }
    }
}
