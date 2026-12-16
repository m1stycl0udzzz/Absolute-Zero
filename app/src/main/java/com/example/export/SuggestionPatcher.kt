package com.example.export

import com.example.data.model.CollabSuggestionItem
import com.example.data.model.CommentTargetType
import com.example.data.model.LyricAnalyzer

object SuggestionPatcher {

    /**
     * Safely applies a proposed [suggestion] onto the current live [currentLyrics] text.
     * Supports full-track replacement, structure-block replacement, and 1-indexed line range
     * replacement (with lightweight fallback search if surrounding lines shifted slightly).
     */
    fun applySuggestion(
        currentLyrics: String,
        suggestion: CollabSuggestionItem
    ): Result<String> = runCatching {
        val proposed = suggestion.proposedText.trimEnd()
        require(proposed.isNotBlank()) { "Suggested lyrics cannot be empty." }

        when (suggestion.targetType) {
            CommentTargetType.TRACK -> {
                proposed.take(30000)
            }

            CommentTargetType.STRUCTURE -> {
                val blocks = LyricAnalyzer.parseStructures(currentLyrics).toMutableList()
                require(blocks.isNotEmpty()) { "This song has no structured sections to patch." }

                val targetIdx = resolveTargetBlockIndex(blocks.map { it.label }, suggestion)
                require(targetIdx in blocks.indices) {
                    "Could not find section “${suggestion.structureLabel.ifBlank { "Structure" }}” in current lyrics."
                }

                val oldBlock = blocks[targetIdx]
                val proposedTrimmed = proposed.trim()
                val headerRegex = Regex("^\\[([^\\]]+)\\]\\s*(?:\\n([\\s\\S]*))?$")
                val match = headerRegex.matchEntire(proposedTrimmed)
                val updatedBlock = if (match != null) {
                    oldBlock.copy(
                        label = match.groupValues[1].trim().ifEmpty { oldBlock.label },
                        body = match.groupValues[2].trim('\n')
                    )
                } else {
                    oldBlock.copy(body = proposedTrimmed.trim('\n'))
                }
                blocks[targetIdx] = updatedBlock
                LyricAnalyzer.serializeStructures(blocks).take(30000)
            }

            else -> {
                val lines = currentLyrics.split("\n").toMutableList()
                val rawStart = suggestion.lineStart.toInt()
                val rawEnd = suggestion.lineEnd.toInt().coerceAtLeast(rawStart)
                val zeroStart = (rawStart - 1).coerceAtLeast(0)
                val zeroEnd = (rawEnd - 1).coerceAtLeast(zeroStart)

                val proposedLines = proposed.lines()

                // Verify direct index match first, or fall back to quoted text search
                val resolvedRange: IntRange = if (zeroStart in lines.indices && zeroEnd in lines.indices) {
                    val directSlice = lines.subList(zeroStart, zeroEnd + 1)
                        .joinToString(" / ")
                        .trim()
                    val quotedNorm = normalizeSnippet(suggestion.quotedText)
                    if (quotedNorm.isEmpty() || normalizeSnippet(directSlice) == quotedNorm) {
                        zeroStart..zeroEnd
                    } else {
                        findClosestMatchingRange(lines, suggestion.quotedText, zeroStart, (zeroEnd - zeroStart + 1))
                            ?: (zeroStart..zeroEnd)
                    }
                } else if (suggestion.quotedText.isNotBlank()) {
                    findClosestMatchingRange(lines, suggestion.quotedText, 0, (rawEnd - rawStart + 1).coerceAtLeast(1))
                        ?: throw IllegalStateException("Target lines ($rawStart–$rawEnd) no longer match the current lyrics.")
                } else {
                    throw IllegalStateException("Target lines ($rawStart–$rawEnd) are out of range.")
                }

                val prefix = lines.subList(0, resolvedRange.first)
                val suffix = if (resolvedRange.last + 1 < lines.size) {
                    lines.subList(resolvedRange.last + 1, lines.size)
                } else {
                    emptyList()
                }
                (prefix + proposedLines + suffix).joinToString("\n").take(30000)
            }
        }
    }

    private fun resolveTargetBlockIndex(
        labels: List<String?>,
        suggestion: CollabSuggestionItem
    ): Int {
        val rawIdx = suggestion.structureIndex.toInt()
        val targetLabel = suggestion.structureLabel.trim()
        if (rawIdx in labels.indices) {
            val idxLabel = labels[rawIdx]?.trim().orEmpty()
            if (targetLabel.isEmpty() || idxLabel.equals(targetLabel, ignoreCase = true)) {
                return rawIdx
            }
        }
        if (targetLabel.isNotEmpty()) {
            val byName = labels.indexOfFirst { it?.trim().equals(targetLabel, ignoreCase = true) }
            if (byName >= 0) return byName
        }
        return if (rawIdx in labels.indices) rawIdx else -1
    }

    private fun findClosestMatchingRange(
        lines: List<String>,
        quotedText: String,
        hintStart: Int,
        spanCount: Int
    ): IntRange? {
        val targetNorm = normalizeSnippet(quotedText)
        if (targetNorm.isEmpty() || lines.isEmpty()) return null
        val windowSize = spanCount.coerceIn(1, lines.size)
        var bestRange: IntRange? = null
        var bestDistance = Int.MAX_VALUE
        for (i in 0..(lines.size - windowSize)) {
            val candidate = normalizeSnippet(lines.subList(i, i + windowSize).joinToString(" / "))
            if (candidate == targetNorm) {
                val dist = kotlin.math.abs(i - hintStart)
                if (dist < bestDistance) {
                    bestDistance = dist
                    bestRange = i until (i + windowSize)
                }
            }
        }
        if (bestRange != null) return bestRange

        // Single-line fuzzy fallback on first line of quote
        val firstLineNorm = normalizeSnippet(quotedText.split(" / ").firstOrNull().orEmpty())
        if (firstLineNorm.isNotEmpty()) {
            for (i in lines.indices) {
                if (normalizeSnippet(lines[i]) == firstLineNorm) {
                    val endIdx = (i + windowSize - 1).coerceAtMost(lines.lastIndex)
                    return i..endIdx
                }
            }
        }
        return null
    }

    private fun normalizeSnippet(raw: String): String =
        raw.trim().replace(Regex("\\s+"), " ").lowercase()
}
