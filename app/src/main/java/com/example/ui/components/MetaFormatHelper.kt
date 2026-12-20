package com.example.ui.components

import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.sp

/**
 * Appends a subtle, smaller bullet separator (" • ") for metadata rows.
 */
fun AnnotatedString.Builder.appendSmallMetaDot() {
    append(" ")
    withStyle(SpanStyle(fontSize = 7.sp)) {
        append("•")
    }
    append(" ")
}

fun joinWithSmallDots(parts: List<String>): AnnotatedString = buildAnnotatedString {
    val clean = parts.filter { it.isNotBlank() }
    clean.forEachIndexed { idx, part ->
        if (idx > 0) appendSmallMetaDot()
        append(part)
    }
}
