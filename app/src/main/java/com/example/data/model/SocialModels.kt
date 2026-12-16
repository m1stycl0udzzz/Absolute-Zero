package com.example.data.model

import androidx.annotation.Keep
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.PropertyName
import com.google.firebase.firestore.ServerTimestamp

fun pairDocumentId(uidA: String, uidB: String): String =
    listOf(uidA.trim(), uidB.trim()).sorted().joinToString("_")

fun followDocumentId(followerUid: String, targetUid: String): String =
    "${followerUid.trim()}_${targetUid.trim()}"

fun blockDocumentId(blockerUid: String, blockedUid: String): String =
    "${blockerUid.trim()}_${blockedUid.trim()}"

@Keep
@IgnoreExtraProperties
data class UserBlockItem(
    @DocumentId val id: String = "",
    val blockerUid: String = "",
    val blockedUid: String = "",
    val participantUids: List<String> = emptyList(),
    val blockedUsername: String = "",
    val blockedDisplayName: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null
) {
    fun effectiveTargetTitle(): String =
        blockedDisplayName.ifBlank { blockedUsername.ifBlank { "Artist" } }
}

@Keep
@IgnoreExtraProperties
data class ArtistFollowItem(
    @DocumentId val id: String = "",
    val followerUid: String = "",
    val targetUid: String = "",
    val followerUsername: String = "",
    val followerDisplayName: String = "",
    val targetUsername: String = "",
    val targetDisplayName: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null
)

enum class RequestStatus(val key: String, val label: String) {
    PENDING("pending", "Pending"),
    ACCEPTED("accepted", "Accepted"),
    DECLINED("declined", "Declined"),
    REVOKED("revoked", "Revoked");

    companion object {
        fun fromKey(raw: String): RequestStatus =
            entries.firstOrNull { it.key == raw } ?: PENDING
    }
}

@Keep
@IgnoreExtraProperties
data class PublicProfile(
    @DocumentId val id: String = "",
    val userId: String = "",
    val username: String = "",
    val displayName: String = "",
    val bio: String = "",
    val roles: String = "",
    val location: String = "",
    val availabilityStatus: String = AvailabilityStatus.OPEN.key,
    val dawSetup: String = "",
    val socialHandle: String = "",
    val websiteUrl: String = "",
    val showEmailOnProfile: Boolean = false,
    val publicEmail: String = "",
    val avatarData: String = "",
    val bannerMode: String = BannerModes.GRADIENT,
    val bannerData: String = "",
    val bannerAH: Long = 195L,
    val bannerAS: Long = 85L,
    val bannerAL: Long = 42L,
    val bannerBH: Long = 275L,
    val bannerBS: Long = 80L,
    val bannerBL: Long = 58L,
    val discoverable: Boolean = true,
    val pinnedTrackId: String = "",
    val pinnedTrackTitle: String = "",
    val pinnedFolderId: String = "",
    val pinnedFolderName: String = "",
    val profileUiTheme: String = "",
    val profileThemeMode: String = "",
    val profileThemeAH: Long = 222L,
    val profileThemeAS: Long = 88L,
    val profileThemeAL: Long = 38L,
    val profileThemeBH: Long = 198L,
    val profileThemeBS: Long = 94L,
    val profileThemeBL: Long = 64L,
    val profileThemeAngleDeg: Long = 135L,
    val displayNameFont: String = "default",
    val displayNameColorMode: String = "",
    val displayNameColorAH: Long = 222L,
    val displayNameColorAS: Long = 88L,
    val displayNameColorAL: Long = 60L,
    val displayNameColorBH: Long = 198L,
    val displayNameColorBS: Long = 94L,
    val displayNameColorBL: Long = 70L,
    val customStatusText: String = "",
    val customStatusEmoji: String = "",
    val customStatusExpiresAtMs: Long = 0L,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    fun effectiveTitle(): String =
        displayName.ifBlank { username.ifBlank { "Artist" } }

    fun availability(): AvailabilityStatus = AvailabilityStatus.fromKey(availabilityStatus)

    fun hasCustomProfileTheme(): Boolean =
        profileUiTheme == "dark" || profileUiTheme == "light" || profileThemeMode == "solid" || profileThemeMode == "grad"

    fun hasCustomDisplayNameColor(): Boolean = displayNameColorMode == "solid" || displayNameColorMode == "grad"

    fun activeCustomStatus(nowMs: Long = System.currentTimeMillis()): String =
        customStatusText.trim()
            .takeIf { it.isNotEmpty() && (customStatusExpiresAtMs <= 0L || nowMs < customStatusExpiresAtMs) }
            .orEmpty()

    fun activeCustomStatusEmoji(nowMs: Long = System.currentTimeMillis()): String {
        val expired = customStatusExpiresAtMs > 0L && nowMs >= customStatusExpiresAtMs
        if (expired) return ""
        return customStatusEmoji.trim()
    }

    fun hasActiveCustomStatus(nowMs: Long = System.currentTimeMillis()): Boolean =
        activeCustomStatus(nowMs).isNotEmpty() || activeCustomStatusEmoji(nowMs).isNotEmpty()

    fun roleList(): List<String> =
        roles.split(",").map { it.trim() }.filter { it.isNotEmpty() }

    fun toBannerSettings(): UserSettings = UserSettings(
        userId = userId,
        username = username,
        displayName = displayName,
        avatarData = avatarData,
        bannerMode = if (bannerMode == BannerModes.MEDIA && bannerData.isBlank()) BannerModes.GRADIENT else bannerMode,
        bannerData = bannerData,
        bannerAH = bannerAH,
        bannerAS = bannerAS,
        bannerAL = bannerAL,
        bannerBH = bannerBH,
        bannerBS = bannerBS,
        bannerBL = bannerBL,
        availabilityStatus = availabilityStatus,
        profileUiTheme = profileUiTheme,
        profileThemeMode = profileThemeMode,
        profileThemeAH = profileThemeAH,
        profileThemeAS = profileThemeAS,
        profileThemeAL = profileThemeAL,
        profileThemeBH = profileThemeBH,
        profileThemeBS = profileThemeBS,
        profileThemeBL = profileThemeBL,
        profileThemeAngleDeg = profileThemeAngleDeg,
        displayNameFont = displayNameFont,
        displayNameColorMode = displayNameColorMode,
        displayNameColorAH = displayNameColorAH,
        displayNameColorAS = displayNameColorAS,
        displayNameColorAL = displayNameColorAL,
        displayNameColorBH = displayNameColorBH,
        displayNameColorBS = displayNameColorBS,
        displayNameColorBL = displayNameColorBL,
        customStatusText = customStatusText,
        customStatusEmoji = customStatusEmoji,
        customStatusExpiresAtMs = customStatusExpiresAtMs
    )
}

@Keep
@IgnoreExtraProperties
data class FriendRequestItem(
    @DocumentId val id: String = "",
    val fromUserId: String = "",
    val toUserId: String = "",
    val participantUids: List<String> = emptyList(),
    val fromUsername: String = "",
    val fromDisplayName: String = "",
    val toUsername: String = "",
    val toDisplayName: String = "",
    val status: String = RequestStatus.PENDING.key,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    fun requestStatus(): RequestStatus = RequestStatus.fromKey(status)

    fun otherUserId(myUid: String): String =
        if (fromUserId == myUid) toUserId else fromUserId

    fun otherDisplayName(myUid: String): String =
        if (fromUserId == myUid) toDisplayName.ifBlank { toUsername.ifBlank { "Artist" } }
        else fromDisplayName.ifBlank { fromUsername.ifBlank { "Artist" } }

    fun otherUsername(myUid: String): String =
        if (fromUserId == myUid) toUsername else fromUsername
}

const val MAX_GROUP_PARTICIPANTS = 10
const val MAX_GROUP_FRIENDS = MAX_GROUP_PARTICIPANTS - 1

@Keep
@IgnoreExtraProperties
data class ConversationItem(
    @DocumentId val id: String = "",
    val participantUids: List<String> = emptyList(),
    val requesterId: String = "",
    val recipientId: String = "",
    val requesterName: String = "",
    val requesterUsername: String = "",
    val recipientName: String = "",
    val recipientUsername: String = "",
    val requestStatus: String = RequestStatus.PENDING.key,
    val lastMessageText: String = "",
    val lastSenderId: String = "",
    val unreadByUid: String = "",
    @get:PropertyName("isGroup")
    @field:PropertyName("isGroup")
    val isGroup: Boolean = false,
    val groupName: String = "",
    val groupIconData: String = "",
    val adminUid: String = "",
    val unreadByUids: List<String> = emptyList(),
    val participantNames: Map<String, String> = emptyMap(),
    val participantUsernames: Map<String, String> = emptyMap(),
    val pinnedMessageId: String = "",
    val pinnedMessageText: String = "",
    val pinnedMessageSender: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    fun status(): RequestStatus = RequestStatus.fromKey(requestStatus)

    fun isGroupThread(): Boolean = isGroup || participantUids.size > 2 || id.startsWith("grp_")

    fun isUnreadFor(myUid: String): Boolean =
        myUid.isNotBlank() && (unreadByUid == myUid || myUid in unreadByUids)

    fun otherUserId(myUid: String): String =
        if (requesterId == myUid) recipientId else requesterId

    fun otherDisplayName(myUid: String): String =
        if (requesterId == myUid) recipientName.ifBlank { recipientUsername.ifBlank { "Artist" } }
        else requesterName.ifBlank { requesterUsername.ifBlank { "Artist" } }

    fun otherUsername(myUid: String): String =
        if (requesterId == myUid) recipientUsername else requesterUsername

    fun memberDisplayName(uid: String, profilesByUid: Map<String, PublicProfile> = emptyMap()): String {
        val profile = profilesByUid[uid]
        if (profile != null) return profile.effectiveTitle()
        val cachedName = participantNames[uid]?.trim().orEmpty()
        if (cachedName.isNotBlank()) return cachedName
        if (uid == requesterId && requesterName.isNotBlank()) return requesterName
        if (uid == recipientId && recipientName.isNotBlank()) return recipientName
        val cachedUser = participantUsernames[uid]?.trim().orEmpty()
        if (cachedUser.isNotBlank()) return "@$cachedUser"
        return "Artist"
    }

    fun memberUsername(uid: String, profilesByUid: Map<String, PublicProfile> = emptyMap()): String {
        val profile = profilesByUid[uid]
        if (profile != null && profile.username.isNotBlank()) return profile.username
        val cachedUser = participantUsernames[uid]?.trim().orEmpty()
        if (cachedUser.isNotBlank()) return cachedUser
        if (uid == requesterId) return requesterUsername
        if (uid == recipientId) return recipientUsername
        return ""
    }

    fun titleForUser(myUid: String, profilesByUid: Map<String, PublicProfile> = emptyMap()): String {
        if (!isGroupThread()) return otherDisplayName(myUid)
        val explicit = groupName.trim()
        if (explicit.isNotBlank()) return explicit
        val others = participantUids.filter { it != myUid }
        if (others.isEmpty()) return "Group Chat"
        val names = others.take(3).map { memberDisplayName(it, profilesByUid) }
        val extra = others.size - names.size
        return if (extra > 0) "${names.joinToString(", ")}, +$extra" else names.joinToString(", ")
    }
}

const val MAX_PINNED_MESSAGES = 100

@Keep
@IgnoreExtraProperties
data class ChatMessageItem(
    @DocumentId val id: String = "",
    val conversationId: String = "",
    val senderId: String = "",
    val participantUids: List<String> = emptyList(),
    val text: String = "",
    val imageData: String = "",
    val senderName: String = "",
    val senderUsername: String = "",
    val mentionedUsernames: List<String> = emptyList(),
    val edited: Boolean = false,
    val editedAtMs: Long = 0L,
    val pinned: Boolean = false,
    val pinnedByUid: String = "",
    val pinnedByName: String = "",
    val pinnedAtMs: Long = 0L,
    @ServerTimestamp val createdAt: Timestamp? = null
) {
    fun isEffectivelyPinned(legacyPinnedId: String = ""): Boolean =
        pinned || (legacyPinnedId.isNotBlank() && legacyPinnedId == id)
}

enum class MentionSourceType(val key: String, val badgeLabel: String) {
    DM("dm", "Direct Message"),
    GROUP_CHAT("group_chat", "Group Chat"),
    COLLAB_COMMENT("collab_comment", "Collab Comment"),
    COLLAB_CHAT("collab_chat", "Team Chat"),
    COLLAB_INVITE("collab_invite", "Collab Invite"),
    COLLAB_ACCEPTED("collab_accepted", "Collab Joined"),
    FRIEND_REQUEST("friend_request", "Friend Request"),
    FRIEND_ACCEPTED("friend_accepted", "Friend Accepted");

    fun isMentionCategory(): Boolean = this in setOf(
        DM, GROUP_CHAT, COLLAB_COMMENT, COLLAB_CHAT
    )

    fun isFriendCategory(): Boolean = this == FRIEND_REQUEST || this == FRIEND_ACCEPTED

    fun isCollabCategory(): Boolean = this in setOf(
        COLLAB_COMMENT, COLLAB_CHAT, COLLAB_INVITE, COLLAB_ACCEPTED
    )

    companion object {
        fun fromKey(raw: String): MentionSourceType =
            entries.firstOrNull { it.key == raw } ?: DM
    }
}

@Keep
@IgnoreExtraProperties
data class MentionAlertItem(
    @DocumentId val id: String = "",
    val recipientUid: String = "",
    val senderUid: String = "",
    val senderUsername: String = "",
    val senderDisplayName: String = "",
    val sourceType: String = MentionSourceType.DM.key,
    val sourceId: String = "",
    val secondaryId: String = "",
    val tertiaryId: String = "",
    val sourceTitle: String = "",
    val previewText: String = "",
    val read: Boolean = false,
    @ServerTimestamp val createdAt: Timestamp? = null
) {
    fun type(): MentionSourceType = MentionSourceType.fromKey(sourceType)

    fun senderLabel(): String =
        senderDisplayName.ifBlank { senderUsername.ifBlank { "Artist" } }
}

const val DELETED_ACCOUNT_NAME = "Account Deleted"

@Keep
@IgnoreExtraProperties
data class ReleaseTrackEntry(
    val trackId: String = "",
    val folderId: String = "",
    val name: String = "",
    val genre: String = "",
    val bpm: Long = 0L,
    val mood: String = "",
    val status: String = TrackStatus.IDEA.label,
    val lyrics: String = "",
    val coverData: String = "",
    val orderIndex: Long = 0L
) {
    fun toReadOnlyTrackItem(ownerId: String): TrackItem = TrackItem(
        id = trackId,
        userId = ownerId,
        folderId = folderId,
        name = name.ifBlank { "Untitled Track" },
        genre = genre,
        bpm = bpm,
        mood = mood,
        status = status,
        lyrics = lyrics,
        coverData = coverData,
        orderIndex = orderIndex
    )

    fun toMap(): Map<String, Any> = mapOf(
        "trackId" to trackId,
        "folderId" to folderId,
        "name" to name.trim().ifEmpty { "Untitled" }.take(80),
        "genre" to genre.trim().take(200),
        "bpm" to bpm,
        "mood" to mood.trim().take(120),
        "status" to status,
        "lyrics" to lyrics.take(12000),
        "coverData" to coverData.take(160000),
        "orderIndex" to orderIndex
    )
}

@Keep
@IgnoreExtraProperties
data class PublicSpotlightTrack(
    @DocumentId val id: String = "",
    val userId: String = "",
    val trackId: String = "",
    val folderId: String = "",
    val folderName: String = "",
    val name: String = "",
    val genre: String = "",
    val bpm: Long = 0L,
    val mood: String = "",
    val status: String = TrackStatus.IDEA.label,
    val lyrics: String = "",
    val coverData: String = "",
    val audioPreviewData: String = "",
    val audioPreviewFileName: String = "",
    val audioPreviewDurationMs: Long = 0L,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    fun trackStatus(): TrackStatus = TrackStatus.fromLabel(status)

    fun hasAudioPreview(): Boolean = audioPreviewData.isNotBlank()
}

@Keep
@IgnoreExtraProperties
data class PublicSpotlightFolder(
    @DocumentId val id: String = "",
    val userId: String = "",
    val folderId: String = "",
    val type: String = ProjectType.ALBUM.key,
    val name: String = "",
    val genre: String = "",
    val mood: String = "",
    val status: String = TrackStatus.IDEA.label,
    val notes: String = "",
    val coverData: String = "",
    val tracks: List<ReleaseTrackEntry> = emptyList(),
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    fun projectType(): ProjectType = ProjectType.fromKey(type)

    fun trackStatus(): TrackStatus = TrackStatus.fromLabel(status)
}


