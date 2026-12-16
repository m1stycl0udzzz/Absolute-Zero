package com.example.data.model

data class MentionMatch(
    val range: IntRange,
    val normalizedUsername: String,
    val rawHandle: String
)

object MentionParser {
    private val mentionRegex = Regex("(?<![a-zA-Z0-9._])@([a-zA-Z0-9_]{3,20})(?![a-zA-Z0-9_])")

    fun findMentionMatches(text: String): List<MentionMatch> {
        if (!text.contains('@')) return emptyList()
        return mentionRegex.findAll(text).map { match ->
            val username = match.groupValues[1].trim().lowercase()
            MentionMatch(
                range = match.range,
                normalizedUsername = username,
                rawHandle = match.value
            )
        }.toList()
    }

    fun extractMentionedUsernames(text: String): List<String> {
        if (text.isBlank()) return emptyList()
        return findMentionMatches(text)
            .map { it.normalizedUsername }
            .distinct()
            .take(10)
    }

    fun detectActiveMentionQuery(text: String, cursorPosition: Int): String? {
        return MentionHelper.resolveMentionQueryAtCursor(text, cursorPosition)?.second
    }

    fun insertMention(
        text: String,
        cursorPosition: Int,
        username: String
    ): Pair<String, Int> {
        val active = MentionHelper.resolveMentionQueryAtCursor(text, cursorPosition)
        if (active != null) {
            return MentionHelper.applyMentionReplacement(text, active.first, username)
        }
        val clean = username.trim().removePrefix("@").lowercase()
        val safeCursor = cursorPosition.coerceIn(0, text.length)
        val insertion = "@$clean "
        val updated = buildString {
            append(text.substring(0, safeCursor))
            append(insertion)
            append(text.substring(safeCursor))
        }
        return updated to (safeCursor + insertion.length).coerceAtMost(updated.length)
    }

    fun suggestArtistsForQuery(
        query: String,
        candidates: Collection<PublicProfile>,
        excludeUid: String,
        maxResults: Int = 8
    ): List<PublicProfile> {
        val q = query.trim().removePrefix("@").lowercase()
        val eligible = candidates
            .asSequence()
            .filter { profile ->
                profile.userId.isNotBlank() &&
                    profile.userId != excludeUid &&
                    profile.username.isNotBlank() &&
                    profile.displayName != DELETED_ACCOUNT_NAME
            }
            .distinctBy { it.userId }

        if (q.isEmpty()) {
            return eligible
                .sortedBy { it.effectiveTitle().lowercase() }
                .take(maxResults)
                .toList()
        }

        return eligible
            .mapNotNull { profile ->
                val handle = profile.username.trim().lowercase()
                val title = profile.effectiveTitle().trim().lowercase()
                val rank = when {
                    handle == q -> 0
                    handle.startsWith(q) -> 1
                    title.startsWith(q) -> 2
                    handle.contains(q) -> 3
                    title.contains(q) -> 4
                    else -> return@mapNotNull null
                }
                profile to rank
            }
            .sortedWith(compareBy<Pair<PublicProfile, Int>> { it.second }.thenBy { it.first.username.lowercase() })
            .map { it.first }
            .take(maxResults)
            .toList()
    }

    fun resolveMentionRecipients(
        text: String,
        profilesByUid: Map<String, PublicProfile>,
        senderUid: String,
        allowedUids: Collection<String>? = null
    ): List<PublicProfile> {
        val orderedHandles = extractMentionedUsernames(text)
        if (orderedHandles.isEmpty()) return emptyList()
        val allowedSet = allowedUids?.toSet()
        val byHandle = LinkedHashMap<String, PublicProfile>()
        for (profile in profilesByUid.values) {
            if (profile.userId.isBlank() || profile.userId == senderUid) continue
            if (allowedSet != null && profile.userId !in allowedSet) continue
            val handle = profile.username.trim().lowercase()
            if (handle.isNotBlank() && handle !in byHandle) {
                byHandle[handle] = profile
            }
        }
        return orderedHandles.mapNotNull { byHandle[it] }.distinctBy { it.userId }
    }
}
