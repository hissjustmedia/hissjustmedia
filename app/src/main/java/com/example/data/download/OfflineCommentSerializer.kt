package com.example.data.download

import com.example.data.model.CommentModel
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

@Serializable
private data class OfflineCommentDto(
    val id: String,
    val authorName: String,
    val authorAvatarUrl: String = "",
    val text: String,
    val dateText: String = "",
    val likeCountText: String = "",
    val replyCount: Int = 0,
    val isHearted: Boolean = false,
    val isPinned: Boolean = false,
    val isVerified: Boolean = false,
    val isEdited: Boolean = false,
    val authorChannelUrl: String = "",
    val isTimedComment: Boolean = false,
    val timedTimestampSeconds: Long? = null,
    val timedTimestampText: String = "",
    val replies: List<OfflineCommentDto> = emptyList()
)

object OfflineCommentSerializer {

    private val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = false
    }

    fun serialize(comments: List<CommentModel>, maxCount: Int = 50): String {
        if (comments.isEmpty()) return ""
        val trimmed = comments.take(maxCount).map { it.toDto(includeReplies = true) }
        return runCatching { json.encodeToString(trimmed) }.getOrDefault("")
    }

    fun deserialize(rawJson: String): List<CommentModel> {
        if (rawJson.isBlank()) return emptyList()
        return runCatching {
            json.decodeFromString<List<OfflineCommentDto>>(rawJson).map { it.toModel() }
        }.getOrDefault(emptyList())
    }

    private fun CommentModel.toDto(includeReplies: Boolean): OfflineCommentDto {
        return OfflineCommentDto(
            id = id,
            authorName = authorName,
            authorAvatarUrl = authorAvatarUrl,
            text = text,
            dateText = dateText,
            likeCountText = likeCountText,
            replyCount = replyCount,
            isHearted = isHearted,
            isPinned = isPinned,
            isVerified = isVerified,
            isEdited = isEdited,
            authorChannelUrl = authorChannelUrl,
            isTimedComment = isTimedComment,
            timedTimestampSeconds = timedTimestampSeconds,
            timedTimestampText = timedTimestampText,
            replies = if (includeReplies) replies.take(15).map { it.toDto(includeReplies = false) } else emptyList()
        )
    }

    private fun OfflineCommentDto.toModel(): CommentModel {
        return CommentModel(
            id = id,
            authorName = authorName,
            authorAvatarUrl = authorAvatarUrl,
            text = text,
            dateText = dateText,
            likeCountText = likeCountText,
            replyCount = replyCount,
            isHearted = isHearted,
            isPinned = isPinned,
            isVerified = isVerified,
            isEdited = isEdited,
            authorChannelUrl = authorChannelUrl,
            isTimedComment = isTimedComment,
            timedTimestampSeconds = timedTimestampSeconds,
            timedTimestampText = timedTimestampText,
            replies = replies.map { it.toModel() }
        )
    }
}
