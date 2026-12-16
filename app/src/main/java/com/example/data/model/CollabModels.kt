package com.example.data.model

import androidx.annotation.Keep
import androidx.compose.ui.graphics.Color
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.ServerTimestamp

enum class CollabRole(
    val key: String,
    val label: String,
    val description: String,
    val rank: Int,
    val badgeColor: Color
) {
    VIEWER(
        key = "viewer",
        label = "Viewer",
        description = "Read-only access: can read lyrics and talk in Team Chat only.",
        rank = 0,
        badgeColor = Color(0xFF94A3B8)
    ),
    COMMENTER(
        key = "commenter",
        label = "Commenter",
        description = "Can read lyrics, leave comments, propose edit suggestions, and talk in Team Chat.",
        rank = 1,
        badgeColor = Color(0xFF06B6D4)
    ),
    WRITER(
        key = "writer",
        label = "Writer",
        description = "Can comment, suggest, and write lyrics & notes, but cannot change tempo, genre, cover, or settings.",
        rank = 2,
        badgeColor = Color(0xFF10B981)
    ),
    ADMIN(
        key = "admin",
        label = "Admin",
        description = "Co-producer access: edit tracks, covers, and Version History; invite & moderate Viewers, Commenters, and Writers (cannot manage Admins or delete folders/songs).",
        rank = 3,
        badgeColor = Color(0xFF8B5CF6)
    ),
    HOST(
        key = "host",
        label = "Host",
        description = "Project creator with full ownership, Admin management, delete access, Version History, and moderation control.",
        rank = 4,
        badgeColor = Color(0xFFF59E0B)
    );

    val canSendTeamChat: Boolean
        get() = true

    val canComment: Boolean
        get() = this != VIEWER

    val canUseSuggestions: Boolean
        get() = this != VIEWER

    val canPinTeamMessages: Boolean
        get() = this == WRITER || this == ADMIN || this == HOST

    val canWriteLyricsAndNotes: Boolean
        get() = this == WRITER || this == ADMIN || this == HOST

    val canEditMetadataAndCover: Boolean
        get() = this == ADMIN || this == HOST

    val canManageTeam: Boolean
        get() = this == ADMIN || this == HOST

    val canManageAdmins: Boolean
        get() = this == HOST

    val canDeleteProjectResources: Boolean
        get() = this == HOST

    val canManageVersionHistory: Boolean
        get() = this == ADMIN || this == HOST

    fun canManageTarget(targetRole: CollabRole?): Boolean = when (this) {
        HOST -> targetRole != HOST
        ADMIN -> targetRole != HOST && targetRole != ADMIN
        else -> false
    }

    companion object {
        val invitableRoles: List<CollabRole> = listOf(VIEWER, COMMENTER, WRITER, ADMIN)

        fun invitableRolesFor(actorRole: CollabRole?): List<CollabRole> = when (actorRole) {
            HOST -> listOf(VIEWER, COMMENTER, WRITER, ADMIN)
            ADMIN -> listOf(VIEWER, COMMENTER, WRITER)
            else -> emptyList()
        }

        fun fromKey(raw: String?): CollabRole? =
            entries.firstOrNull { it.key == raw?.trim()?.lowercase() }

        fun higherOf(a: CollabRole?, b: CollabRole?): CollabRole? {
            if (a == null) return b
            if (b == null) return a
            return if (a.rank >= b.rank) a else b
        }
    }
}

object CollabScopeType {
    const val FOLDER = "folder"
    const val TRACK = "track"
}

object CommentTargetType {
    const val FOLDER = "folder"
    const val TRACK = "track"
    const val STRUCTURE = "structure"
    const val LINES = "lines"
}

fun folderCollabId(ownerId: String, folderId: String): String =
    "folder_${ownerId.trim()}_${folderId.trim()}"

fun trackCollabId(ownerId: String, trackId: String): String =
    "track_${ownerId.trim()}_${trackId.trim()}"

fun collabInviteDocId(collabId: String, toUserId: String): String =
    "${collabId.trim()}_${toUserId.trim()}"

fun normalizeBlacklistUsername(raw: String): String =
    raw.trim().removePrefix("@").lowercase()

data class LineSelectionInfo(
    val lineStart: Int,
    val lineEnd: Int,
    val quotedText: String,
    val structureLabel: String = "",
    val structureIndex: Int = -1
)

object CollabSelectionHelper {
    fun extractLineSelection(
        fullText: String,
        selectionStart: Int,
        selectionEnd: Int,
        explicitStructureLabel: String = "",
        explicitStructureIndex: Int = -1
    ): LineSelectionInfo? {
        if (fullText.isEmpty()) return null
        val start = minOf(selectionStart, selectionEnd).coerceIn(0, fullText.length)
        val end = maxOf(selectionStart, selectionEnd).coerceIn(0, fullText.length)
        if (start >= end) return null
        val rawSelected = fullText.substring(start, end).trim()
        if (rawSelected.isEmpty()) return null

        val prefixBeforeStart = fullText.substring(0, start)
        val lineStart = prefixBeforeStart.count { it == '\n' } + 1

        val endAnchor = (end - 1).coerceAtLeast(start)
        val prefixBeforeEnd = fullText.substring(0, endAnchor)
        val lineEnd = (prefixBeforeEnd.count { it == '\n' } + 1).coerceAtLeast(lineStart)

        var detectedLabel = explicitStructureLabel
        var detectedIdx = explicitStructureIndex
        if (detectedLabel.isEmpty()) {
            val sections = LyricAnalyzer.analyze(fullText, start).sections
            val enclosing = sections.lastOrNull { it.charOffset <= start }
            if (enclosing != null) {
                detectedLabel = enclosing.label
                detectedIdx = sections.indexOf(enclosing)
            }
        }

        return LineSelectionInfo(
            lineStart = lineStart,
            lineEnd = lineEnd,
            quotedText = rawSelected.replace("\n", " / ").take(280),
            structureLabel = detectedLabel.take(40),
            structureIndex = detectedIdx
        )
    }
}

@Keep
@IgnoreExtraProperties
data class CollabProjectItem(
    @DocumentId val id: String = "",
    val ownerId: String = "",
    val scopeType: String = CollabScopeType.FOLDER,
    val folderId: String = "",
    val trackId: String = "",
    val trackIds: List<String> = emptyList(),
    val title: String = "",
    val ownerName: String = "",
    val ownerUsername: String = "",
    val memberUids: List<String> = emptyList(),
    val roleMap: Map<String, String> = emptyMap(),
    val bannedUids: List<String> = emptyList(),
    val blacklistedUsernames: List<String> = emptyList(),
    val pinnedMessageId: String = "",
    val pinnedMessageText: String = "",
    val pinnedMessageSender: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    fun roleFor(userId: String): CollabRole? {
        if (userId.isBlank()) return null
        if (userId == ownerId) return CollabRole.HOST
        if (userId !in memberUids) return null
        return CollabRole.fromKey(roleMap[userId])
    }

    fun isActiveCollaboration(): Boolean =
        memberUids.any { it != ownerId } || bannedUids.isNotEmpty() || blacklistedUsernames.isNotEmpty()

    fun nonOwnerMembers(): List<Pair<String, CollabRole>> =
        memberUids.filter { it != ownerId }
            .mapNotNull { uid -> CollabRole.fromKey(roleMap[uid])?.let { uid to it } }
}

@Keep
@IgnoreExtraProperties
data class CollabInviteItem(
    @DocumentId val id: String = "",
    val collabId: String = "",
    val scopeType: String = CollabScopeType.FOLDER,
    val folderId: String = "",
    val trackId: String = "",
    val projectTitle: String = "",
    val ownerId: String = "",
    val ownerName: String = "",
    val ownerUsername: String = "",
    val fromUserId: String = "",
    val fromUsername: String = "",
    val fromDisplayName: String = "",
    val toUserId: String = "",
    val toUsername: String = "",
    val toDisplayName: String = "",
    val viewerUids: List<String> = emptyList(),
    val role: String = CollabRole.COMMENTER.key,
    val status: String = RequestStatus.PENDING.key,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    fun collabRole(): CollabRole = CollabRole.fromKey(role) ?: CollabRole.COMMENTER
    fun inviteStatus(): RequestStatus = RequestStatus.fromKey(status)
}

@Keep
@IgnoreExtraProperties
data class CollabCommentItem(
    @DocumentId val id: String = "",
    val collabId: String = "",
    val targetType: String = CommentTargetType.TRACK,
    val folderId: String = "",
    val trackId: String = "",
    val structureLabel: String = "",
    val structureIndex: Long = -1L,
    val lineStart: Long = 0L,
    val lineEnd: Long = 0L,
    val quotedText: String = "",
    val authorId: String = "",
    val authorUsername: String = "",
    val authorDisplayName: String = "",
    val authorRole: String = CollabRole.COMMENTER.key,
    val text: String = "",
    val imageData: String = "",
    val resolved: Boolean = false,
    val memberUids: List<String> = emptyList(),
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    fun roleEnum(): CollabRole = CollabRole.fromKey(authorRole) ?: CollabRole.COMMENTER

    fun scopeBadge(): String = when (targetType) {
        CommentTargetType.FOLDER -> "Folder"
        CommentTargetType.STRUCTURE -> structureLabel.ifBlank { "Structure" }
        CommentTargetType.LINES -> {
            val lineRange = if (lineEnd > lineStart) "Lines $lineStart–$lineEnd" else "Line $lineStart"
            if (structureLabel.isNotBlank()) "$structureLabel · $lineRange" else lineRange
        }
        else -> "Song"
    }
}

@Keep
@IgnoreExtraProperties
data class CollabChatMessageItem(
    @DocumentId val id: String = "",
    val collabId: String = "",
    val senderId: String = "",
    val senderUsername: String = "",
    val senderDisplayName: String = "",
    val senderRole: String = CollabRole.COMMENTER.key,
    val text: String = "",
    val imageData: String = "",
    val memberUids: List<String> = emptyList(),
    val edited: Boolean = false,
    val editedAtMs: Long = 0L,
    val pinned: Boolean = false,
    val pinnedByUid: String = "",
    val pinnedByName: String = "",
    val pinnedAtMs: Long = 0L,
    @ServerTimestamp val createdAt: Timestamp? = null
) {
    fun roleEnum(): CollabRole = CollabRole.fromKey(senderRole) ?: CollabRole.COMMENTER

    fun isEffectivelyPinned(legacyPinnedId: String = ""): Boolean =
        pinned || (legacyPinnedId.isNotBlank() && legacyPinnedId == id)
}

object SuggestionStatus {
    const val OPEN = "open"
    const val ACCEPTED = "accepted"
    const val DISMISSED = "dismissed"
}

object FolderSuggestionField {
    const val FOLDER_TITLE = "folder_title"
    const val TRACK_TITLE = "track_title"
    const val FOLDER_COVER = "folder_cover"
    const val FOLDER_NOTES = "folder_notes"
    const val FOLDER_GENRE = "folder_genre"
    const val FOLDER_MOOD = "folder_mood"
    const val FOLDER_TYPE = "folder_type"

    val all: List<String> = listOf(
        FOLDER_TITLE, TRACK_TITLE, FOLDER_COVER, FOLDER_NOTES, FOLDER_GENRE, FOLDER_MOOD, FOLDER_TYPE
    )

    fun labelFor(field: String): String = when (field) {
        FOLDER_TITLE -> "Project Title"
        TRACK_TITLE -> "Track Title"
        FOLDER_COVER -> "Cover Art"
        FOLDER_NOTES -> "Description / Notes"
        FOLDER_GENRE -> "Genre"
        FOLDER_MOOD -> "Mood"
        FOLDER_TYPE -> "Release Type"
        else -> "Folder Details"
    }
}

@Keep
@IgnoreExtraProperties
data class CollabSuggestionItem(
    @DocumentId val id: String = "",
    val collabId: String = "",
    val targetType: String = CommentTargetType.LINES, // "folder" | "track" | "structure" | "lines"
    val folderId: String = "",
    val trackId: String = "",
    val suggestionField: String = "",
    val currentCoverData: String = "",
    val proposedCoverData: String = "",
    val structureLabel: String = "",
    val structureIndex: Long = -1L,
    val lineStart: Long = 0L,
    val lineEnd: Long = 0L,
    val quotedText: String = "",
    val proposedText: String = "",
    val note: String = "",
    val imageData: String = "",
    val status: String = SuggestionStatus.OPEN,
    val authorId: String = "",
    val authorUsername: String = "",
    val authorDisplayName: String = "",
    val authorRole: String = CollabRole.WRITER.key,
    val reviewedByUid: String = "",
    val reviewedByName: String = "",
    val memberUids: List<String> = emptyList(),
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    fun roleEnum(): CollabRole = CollabRole.fromKey(authorRole) ?: CollabRole.COMMENTER

    fun isOpen(): Boolean = status == SuggestionStatus.OPEN

    fun isFolderSuggestion(): Boolean =
        targetType == CommentTargetType.FOLDER || suggestionField in FolderSuggestionField.all

    fun isCoverSuggestion(): Boolean =
        suggestionField == FolderSuggestionField.FOLDER_COVER

    fun scopeBadge(): String = when {
        isFolderSuggestion() -> FolderSuggestionField.labelFor(suggestionField)
        targetType == CommentTargetType.STRUCTURE -> structureLabel.ifBlank { "Structure" }
        targetType == CommentTargetType.LINES -> {
            val lineRange = if (lineEnd > lineStart) "Lines $lineStart–$lineEnd" else "Line $lineStart"
            if (structureLabel.isNotBlank()) "$structureLabel · $lineRange" else lineRange
        }
        else -> "Song"
    }
}

@Keep
@IgnoreExtraProperties
data class CollabActivityItem(
    @DocumentId val id: String = "",
    val collabId: String = "",
    val trackId: String = "",
    val actorId: String = "",
    val actorUsername: String = "",
    val actorDisplayName: String = "",
    val actorRole: String = CollabRole.HOST.key,
    val actionType: String = "",
    val summary: String = "",
    val detail: String = "",
    val memberUids: List<String> = emptyList(),
    @ServerTimestamp val createdAt: Timestamp? = null
) {
    fun roleEnum(): CollabRole = CollabRole.fromKey(actorRole) ?: CollabRole.HOST

    fun actorTitle(): String =
        actorDisplayName.ifBlank { actorUsername.ifBlank { "Collaborator" } }
}

@Keep
@IgnoreExtraProperties
data class CollabPresenceItem(
    @DocumentId val id: String = "",
    val userId: String = "",
    val displayName: String = "",
    val username: String = "",
    val avatarData: String = "",
    val scopeType: String = CollabScopeType.FOLDER, // "folder" | "track"
    val trackId: String = "",
    val trackTitle: String = "",
    val lastSeenMs: Long = 0L
) {
    fun effectiveTitle(): String =
        displayName.ifBlank { username.ifBlank { "Collaborator" } }

    fun isActive(nowMs: Long = System.currentTimeMillis()): Boolean =
        userId.isNotBlank() && lastSeenMs > 0L && (nowMs - lastSeenMs) <= 65_000L

    fun statusSummary(): String = if (scopeType == CollabScopeType.TRACK && trackTitle.isNotBlank()) {
        "In $trackTitle"
    } else {
        "Viewing folder"
    }
}
