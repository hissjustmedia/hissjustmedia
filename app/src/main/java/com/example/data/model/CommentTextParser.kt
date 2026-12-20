package com.example.data.model

sealed interface CommentTextSegment {
    data class PlainText(val text: String) : CommentTextSegment
    data class Timestamp(val displayText: String, val seconds: Long) : CommentTextSegment
    data class Url(val displayText: String, val url: String) : CommentTextSegment
}

object CommentTextParser {

    private val URL_REGEX = Regex("""(?:https?://|www\.)[^\s<>()"']+""", RegexOption.IGNORE_CASE)

    // Supports 0:7, 00:26, 1:05, 12:34, 00:02:50, 1:02:03, etc.
    private val COMMENT_TIMESTAMP_REGEX = Regex("""(?<!\d)(?:(\d{1,2}):)?(\d{1,3}):(\d{1,2})(?!\d)""")

    private val ALLOWED_PREV_CHARS = charArrayOf('(', '[', '"', '\'', '-', '•', '/', '~', ',', '—', '–', ' ', '\n', '\t', '\r', ':', '@')
    private val ALLOWED_NEXT_CHARS = charArrayOf(')', ']', '"', '\'', ',', '.', '-', ':', ';', '!', '?', '—', '–', ' ', '\n', '\t', '\r', '/')

    fun parseCommentText(rawText: String): List<CommentTextSegment> {
        if (rawText.isEmpty()) return emptyList()

        data class Span(val start: Int, val endExclusive: Int, val segment: CommentTextSegment, val priority: Int)

        val candidates = mutableListOf<Span>()

        URL_REGEX.findAll(rawText).forEach { match ->
            val trimmed = match.value.trimEnd('.', ',', ')', ']', ';', '!', '?')
            if (trimmed.isNotBlank()) {
                val fullUrl = if (trimmed.startsWith("http://", ignoreCase = true) ||
                    trimmed.startsWith("https://", ignoreCase = true)
                ) {
                    trimmed
                } else {
                    "https://$trimmed"
                }
                candidates.add(
                    Span(
                        start = match.range.first,
                        endExclusive = match.range.first + trimmed.length,
                        segment = CommentTextSegment.Url(displayText = trimmed, url = fullUrl),
                        priority = 0
                    )
                )
            }
        }

        COMMENT_TIMESTAMP_REGEX.findAll(rawText).forEach { match ->
            val start = match.range.first
            val endExclusive = match.range.last + 1

            // Skip matches inside detected URL spans
            val insideUrl = candidates.any { it.priority == 0 && start < it.endExclusive && endExclusive > it.start }
            if (insideUrl) return@forEach

            val prev = if (start > 0) rawText[start - 1] else ' '
            val next = if (endExclusive < rawText.length) rawText[endExclusive] else ' '
            val validBoundary = (start == 0 || prev.isWhitespace() || prev in ALLOWED_PREV_CHARS) &&
                (endExclusive == rawText.length || next.isWhitespace() || next in ALLOWED_NEXT_CHARS)
            if (!validBoundary) return@forEach

            val hoursGroup = match.groupValues[1]
            val middleGroup = match.groupValues[2].toLongOrNull() ?: return@forEach
            val secondsGroup = match.groupValues[3].toLongOrNull() ?: return@forEach

            if (secondsGroup !in 0L..59L) return@forEach

            val totalSeconds = if (hoursGroup.isNotEmpty()) {
                val hours = hoursGroup.toLongOrNull() ?: return@forEach
                if (middleGroup !in 0L..59L) return@forEach
                hours * 3600L + middleGroup * 60L + secondsGroup
            } else {
                middleGroup * 60L + secondsGroup
            }

            candidates.add(
                Span(
                    start = start,
                    endExclusive = endExclusive,
                    segment = CommentTextSegment.Timestamp(
                        displayText = match.value,
                        seconds = totalSeconds
                    ),
                    priority = 1
                )
            )
        }

        val sorted = candidates.sortedWith(compareBy<Span> { it.start }.thenBy { it.priority })
        val result = mutableListOf<CommentTextSegment>()
        var cursor = 0
        for (span in sorted) {
            if (span.start < cursor) continue
            if (span.start > cursor) {
                result.add(CommentTextSegment.PlainText(rawText.substring(cursor, span.start)))
            }
            result.add(span.segment)
            cursor = span.endExclusive
        }
        if (cursor < rawText.length) {
            result.add(CommentTextSegment.PlainText(rawText.substring(cursor)))
        }
        return result
    }

    fun parseTimestampSeconds(timestampText: String): Long? {
        val trimmed = timestampText.trim()
        val match = COMMENT_TIMESTAMP_REGEX.matchEntire(trimmed) ?: return null
        val hoursGroup = match.groupValues[1]
        val middle = match.groupValues[2].toLongOrNull() ?: return null
        val seconds = match.groupValues[3].toLongOrNull() ?: return null
        if (seconds !in 0L..59L) return null
        return if (hoursGroup.isNotEmpty()) {
            val hours = hoursGroup.toLongOrNull() ?: return null
            if (middle !in 0L..59L) return null
            hours * 3600L + middle * 60L + seconds
        } else {
            middle * 60L + seconds
        }
    }
}
