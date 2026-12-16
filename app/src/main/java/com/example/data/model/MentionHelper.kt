package com.example.data.model

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.withStyle

object MentionHelper {
    private val mentionRegex = Regex("(^|\\s)@([a-zA-Z0-9_]{3,20})(?=\\b|\\s|$|[^a-zA-Z0-9_])")
    private val inlineMentionRegex = Regex("@([a-zA-Z0-9_]{3,20})")

    fun extractMentionedUsernames(text: String): List<String> {
        if (text.isBlank()) return emptyList()
        return inlineMentionRegex.findAll(text)
            .map { it.groupValues[1].trim().lowercase() }
            .filter { it.length in 3..20 }
            .distinct()
            .take(10)
            .toList()
    }

    /**
     * If the cursor is currently inside or immediately after an `@prefix` token,
     * returns the IntRange covering `@prefix` and the typed prefix (without `@`).
     */
    fun resolveMentionQueryAtCursor(text: String, cursorOffset: Int): Pair<IntRange, String>? {
        val safeCursor = cursorOffset.coerceIn(0, text.length)
        if (safeCursor == 0) return null
        var start = safeCursor
        while (start > 0) {
            val ch = text[start - 1]
            if (ch == '@') {
                val beforeAt = if (start >= 2) text[start - 2] else ' '
                if (start == 1 || beforeAt.isWhitespace() || beforeAt == '(' || beforeAt == '[' || beforeAt == '"') {
                    val query = text.substring(start, safeCursor)
                    if (query.all { it.isLetterOrDigit() || it == '_' } && query.length <= 20) {
                        return (start - 1 until safeCursor) to query.lowercase()
                    }
                }
                return null
            }
            if (!ch.isLetterOrDigit() && ch != '_') {
                return null
            }
            start--
        }
        return null
    }

    fun applyMentionReplacement(
        text: String,
        tokenRange: IntRange,
        username: String
    ): Pair<String, Int> {
        val clean = username.trim().removePrefix("@").lowercase()
        val safeStart = tokenRange.first.coerceIn(0, text.length)
        val safeEnd = (tokenRange.last + 1).coerceIn(safeStart, text.length)
        val replacement = "@$clean "
        val updated = buildString {
            append(text.substring(0, safeStart))
            append(replacement)
            append(text.substring(safeEnd))
        }
        val nextCursor = (safeStart + replacement.length).coerceAtMost(updated.length)
        return updated to nextCursor
    }

    fun buildMentionAnnotatedString(
        text: String,
        mentionColor: Color,
        selfUsername: String = "",
        selfHighlightBg: Color = mentionColor.copy(alpha = 0.16f)
    ): AnnotatedString {
        if (!text.contains('@')) return AnnotatedString(text)
        val selfLower = selfUsername.trim().removePrefix("@").lowercase()
        return buildAnnotatedString {
            var lastIndex = 0
            inlineMentionRegex.findAll(text).forEach { match ->
                val range = match.range
                if (range.first > lastIndex) {
                    append(text.substring(lastIndex, range.first))
                }
                val handle = match.groupValues[1].lowercase()
                val isSelf = selfLower.isNotEmpty() && handle == selfLower
                withStyle(
                    SpanStyle(
                        color = mentionColor,
                        fontWeight = FontWeight.Bold,
                        background = if (isSelf) selfHighlightBg else Color.Transparent
                    )
                ) {
                    append(match.value)
                }
                lastIndex = range.last + 1
            }
            if (lastIndex < text.length) {
                append(text.substring(lastIndex))
            }
        }
    }
}
