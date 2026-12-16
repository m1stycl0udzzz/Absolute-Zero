package com.example.data.model

import androidx.annotation.Keep
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Bedtime
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.EditNote
import androidx.compose.material.icons.rounded.EventBusy
import androidx.compose.material.icons.rounded.GroupAdd
import androidx.compose.material.icons.rounded.Headphones
import androidx.compose.material.icons.rounded.Lightbulb
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import com.example.ui.theme.HslColor
import com.example.ui.theme.StatusFinishedColor
import com.example.ui.theme.StatusIdeaColor
import com.example.ui.theme.StatusMixingColor
import com.example.ui.theme.StatusRecordingColor
import com.example.ui.theme.StatusWritingColor
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.PropertyName
import com.google.firebase.firestore.ServerTimestamp

enum class ProjectType(
    val key: String,
    val pluralLabel: String,
    val singularLabel: String,
    val hint: String
) {
    ALBUM("album", "Albums", "Album", "9+ songs"),
    EP("ep", "EPs", "EP", "3–7 songs"),
    SINGLE("single", "Singles", "Single", "1–2 songs");

    fun isTrackCountValid(count: Int): Boolean = when (this) {
        ALBUM -> count >= 9
        EP -> count in 3..7
        SINGLE -> count in 1..2
    }

    fun suggestedNextType(trackCount: Int): ProjectType? = when (this) {
        SINGLE -> when {
            trackCount > 7 -> ALBUM
            trackCount > 2 -> EP
            else -> null
        }
        EP -> if (trackCount > 7) ALBUM else null
        ALBUM -> null
    }

    companion object {
        fun fromKey(raw: String): ProjectType =
            entries.firstOrNull { it.key == raw } ?: ALBUM
    }
}

enum class TrackStatus(
    val label: String,
    val color: Color,
    val rank: Int,
    val icon: ImageVector
) {
    IDEA("Idea", StatusIdeaColor, 0, Icons.Rounded.Lightbulb),
    WRITING("Writing", StatusWritingColor, 1, Icons.Rounded.EditNote),
    RECORDING("Recording", StatusRecordingColor, 2, Icons.Rounded.Mic),
    MIXING("Mixing", StatusMixingColor, 3, Icons.Rounded.Tune),
    FINISHED("Finished", StatusFinishedColor, 4, Icons.Rounded.CheckCircle);

    companion object {
        fun fromLabel(raw: String): TrackStatus =
            entries.firstOrNull { it.label == raw } ?: IDEA
    }
}

enum class SortMode(val key: String, val label: String) {
    MODIFIED("modified", "Date modified"),
    CREATED("created", "Date created"),
    ALPHA("alpha", "Alphabetical"),
    STATUS("status", "Status"),
    CUSTOM("custom", "Custom order");

    companion object {
        fun fromKey(raw: String): SortMode =
            entries.firstOrNull { it.key == raw } ?: MODIFIED
    }
}

enum class AvailabilityStatus(
    val key: String,
    val label: String,
    val color: Color,
    val icon: ImageVector
) {
    OPEN("open", "Open to Collab", StatusFinishedColor, Icons.Rounded.GroupAdd),
    STUDIO("studio", "In the Studio", StatusRecordingColor, Icons.Rounded.Headphones),
    WRITING("writing", "Writing Mode", StatusWritingColor, Icons.Rounded.EditNote),
    MIXING("mixing", "Mixing & Mastering", StatusMixingColor, Icons.Rounded.Tune),
    BUSY("busy", "On Tour / Busy", Color(0xFFF59E0B), Icons.Rounded.EventBusy),
    OFFLINE("offline", "Offline", StatusIdeaColor, Icons.Rounded.Bedtime);

    companion object {
        fun fromKey(raw: String): AvailabilityStatus =
            entries.firstOrNull { it.key == raw } ?: OPEN
    }
}

object BannerModes {
    const val SOLID = "solid"
    const val GRADIENT = "grad"
    const val MEDIA = "media"
}

enum class StatusDurationUnit(
    val key: String,
    val singularLabel: String,
    val pluralLabel: String,
    val millisPerUnit: Long,
    val maxAmount: Long
) {
    HOURS("hours", "Hour", "Hours", 3_600_000L, 1000L),
    DAYS("days", "Day", "Days", 86_400_000L, 365L),
    WEEKS("weeks", "Week", "Weeks", 7L * 86_400_000L, 104L),
    PERMANENT("permanent", "Permanently", "Permanently", 0L, 0L);

    fun computeExpiresAtMs(amount: Long, nowMs: Long = System.currentTimeMillis()): Long {
        if (this == PERMANENT) return 0L
        val safe = amount.coerceIn(1L, maxAmount)
        return nowMs + safe * millisPerUnit
    }
}

fun formatRemainingStatusTime(expiresAtMs: Long, nowMs: Long = System.currentTimeMillis()): String {
    if (expiresAtMs <= 0L) return "Permanent"
    val rem = (expiresAtMs - nowMs).coerceAtLeast(0L)
    val weekMs = 7L * 86_400_000L
    val dayMs = 86_400_000L
    val hourMs = 3_600_000L
    val minMs = 60_000L
    return when {
        rem >= weekMs -> "${(rem / weekMs).coerceAtLeast(1L)}w left"
        rem >= dayMs -> "${(rem / dayMs).coerceAtLeast(1L)}d left"
        rem >= hourMs -> "${(rem / hourMs).coerceAtLeast(1L)}h left"
        else -> "${(rem / minMs).coerceAtLeast(1L)}m left"
    }
}

object ProfileValidation {
    private val emailRegex = Regex("^[^\\s@]+@[^\\s@]+\\.[^\\s@]+$")
    private val usernameRegex = Regex("^[a-z0-9_]{3,20}$")

    fun normalizeEmail(raw: String): String = raw.trim().lowercase()

    fun normalizeUsername(raw: String): String = raw.trim().lowercase()

    fun validateEmail(raw: String): String? {
        val normalized = normalizeEmail(raw)
        return when {
            normalized.isEmpty() -> null
            normalized.length > 120 -> "Email must be 120 characters or fewer."
            !emailRegex.matches(normalized) -> "Please enter a valid email address."
            else -> null
        }
    }

    fun validateRequiredEmail(raw: String): String? {
        val normalized = normalizeEmail(raw)
        return when {
            normalized.isEmpty() -> "Please enter your email address."
            normalized.length > 120 -> "Email must be 120 characters or fewer."
            !emailRegex.matches(normalized) -> "Please enter a valid email address."
            else -> null
        }
    }

    fun validateUsername(raw: String): String? {
        val normalized = normalizeUsername(raw)
        return when {
            normalized.isEmpty() -> "Please choose a username."
            !usernameRegex.matches(normalized) -> "Username must be 3–20 chars: a–z, 0–9, or _."
            else -> null
        }
    }

    fun validateDisplayName(raw: String): String? {
        val trimmed = raw.trim()
        return when {
            trimmed.isEmpty() -> "Please enter a display name."
            trimmed.length > 40 -> "Display name must be 40 characters or fewer."
            else -> null
        }
    }

    fun syntheticAuthEmail(username: String): String =
        "${normalizeUsername(username)}@users.absolutezero.app"

    fun validatePassword(raw: String): String? = when {
        raw.isEmpty() -> "Please enter a password."
        raw.length < 6 -> "Password must be at least 6 characters."
        raw.length > 128 -> "Password must be 128 characters or fewer."
        else -> null
    }

    fun validateConfirmPassword(password: String, confirm: String): String? = when {
        confirm.isEmpty() -> "Please confirm your password."
        password != confirm -> "Passwords do not match."
        else -> null
    }
}

@Keep
@IgnoreExtraProperties
data class UserSettings(
    val userId: String = "",
    val email: String = "",
    val username: String = "",
    val displayName: String = "",
    val profileSetupDone: Boolean = false,
    val bio: String = "",
    val roles: String = "",
    val location: String = "",
    val avatarFileName: String = "",
    val avatarData: String = "",
    val bannerMode: String = BannerModes.GRADIENT,
    val bannerFileName: String = "",
    val bannerData: String = "",
    val bannerAH: Long = 222L,
    val bannerAS: Long = 88L,
    val bannerAL: Long = 38L,
    val bannerBH: Long = 198L,
    val bannerBS: Long = 94L,
    val bannerBL: Long = 64L,
    val availabilityStatus: String = AvailabilityStatus.OPEN.key,
    val dawSetup: String = "",
    val socialHandle: String = "",
    val websiteUrl: String = "",
    val showEmailOnProfile: Boolean = false,
    val pinnedTrackId: String = "",
    val pinnedFolderId: String = "",
    val theme: String = "dark",
    val fxEnabled: Boolean = true,
    val fxSpeed: Double = 0.25,
    val accentMode: String = "grad",
    val accentAH: Long = 222L,
    val accentAS: Long = 88L,
    val accentAL: Long = 38L,
    val accentBH: Long = 198L,
    val accentBS: Long = 94L,
    val accentBL: Long = 64L,
    val accentAngleDeg: Long = 135L,
    val profileUiTheme: String = "", // "" = match app, "dark" = Dark UI, "light" = Light UI
    val profileThemeMode: String = "",
    val profileThemeAH: Long = 222L,
    val profileThemeAS: Long = 88L,
    val profileThemeAL: Long = 38L,
    val profileThemeBH: Long = 198L,
    val profileThemeBS: Long = 94L,
    val profileThemeBL: Long = 64L,
    val profileThemeAngleDeg: Long = 135L,
    val displayNameFont: String = "default",
    val displayNameColorMode: String = "", // "" = auto contrast, "solid", "grad"
    val displayNameColorAH: Long = 222L,
    val displayNameColorAS: Long = 88L,
    val displayNameColorAL: Long = 60L,
    val displayNameColorBH: Long = 198L,
    val displayNameColorBS: Long = 94L,
    val displayNameColorBL: Long = 70L,
    val customStatusText: String = "",
    val customStatusEmoji: String = "",
    val customStatusExpiresAtMs: Long = 0L,
    val hideStudioMiniCover: Boolean = false,
    val hubSort: String = "modified",
    val folderSort: String = "modified",
    val role: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    fun accentAColor(): HslColor = HslColor(accentAH.toInt(), accentAS.toInt(), accentAL.toInt())
    fun accentBColor(): HslColor = HslColor(accentBH.toInt(), accentBS.toInt(), accentBL.toInt())
    fun profileThemeAColor(): HslColor = HslColor(profileThemeAH.toInt(), profileThemeAS.toInt(), profileThemeAL.toInt())
    fun profileThemeBColor(): HslColor = HslColor(profileThemeBH.toInt(), profileThemeBS.toInt(), profileThemeBL.toInt())
    fun hasCustomProfileTheme(): Boolean =
        profileUiTheme == "dark" || profileUiTheme == "light" || profileThemeMode == "solid" || profileThemeMode == "grad"
    fun displayNameAColor(): HslColor = HslColor(displayNameColorAH.toInt(), displayNameColorAS.toInt(), displayNameColorAL.toInt())
    fun displayNameBColor(): HslColor = HslColor(displayNameColorBH.toInt(), displayNameColorBS.toInt(), displayNameColorBL.toInt())
    fun hasCustomDisplayNameColor(): Boolean = displayNameColorMode == "solid" || displayNameColorMode == "grad"
    fun bannerAColor(): HslColor = HslColor(bannerAH.toInt(), bannerAS.toInt(), bannerAL.toInt())
    fun bannerBColor(): HslColor = HslColor(bannerBH.toInt(), bannerBS.toInt(), bannerBL.toInt())
    fun availability(): AvailabilityStatus = AvailabilityStatus.fromKey(availabilityStatus)
    fun clampedFxSpeed(): Float = fxSpeed.toFloat().let { if (it.isNaN() || it <= 0f) 0.25f else it.coerceIn(0.25f, 3.0f) }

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

    fun effectiveTitle(): String =
        displayName.ifBlank { username.ifBlank { "Artist" } }
}

@Keep
@IgnoreExtraProperties
data class SongReference(
    val id: String = "",
    val title: String = "",
    val artist: String = "",
    val albumName: String = "",
    val albumKey: String = "",
    val coverUrl: String = "",
    val spotifyUrl: String = "",
    val spotifyTrackId: String = "",
    @get:PropertyName("isAlbumVersion")
    @field:PropertyName("isAlbumVersion")
    val isAlbumVersion: Boolean = false
) {
    fun displaySubtitle(): String = listOfNotNull(
        artist.takeIf { it.isNotBlank() },
        albumName.takeIf { it.isNotBlank() }
    ).joinToString(" · ")

    fun normalizedAlbumName(): String = normalizeAlbumTitle(albumName)

    fun primaryArtist(): String = extractPrimaryArtist(artist)

    fun artistTokens(): Set<String> = extractArtistTokens(artist)

    fun groupKey(): String {
        val normAlbum = normalizedAlbumName()
        val normPrimary = normalizeToken(primaryArtist())
        if (normAlbum.isNotBlank()) {
            return if (normPrimary.isNotBlank()) "${normPrimary}__${normAlbum}" else normAlbum
        }
        return albumKey.ifBlank {
            val normTitle = normalizeToken(title)
            "${normPrimary}__${normTitle}"
        }
    }

    fun toMap(): Map<String, Any> = mapOf(
        "id" to id.take(128),
        "title" to title.trim().take(160),
        "artist" to artist.trim().take(120),
        "albumName" to albumName.trim().take(160),
        "albumKey" to groupKey().take(160),
        "coverUrl" to coverUrl.trim().take(400),
        "spotifyUrl" to spotifyUrl.trim().take(300),
        "spotifyTrackId" to spotifyTrackId.trim().take(80),
        "isAlbumVersion" to isAlbumVersion
    )

    companion object {
        const val MAX_SONG_REFERENCES = 60

        private val TITLE_DEDUPE_SUFFIX_REGEX = Regex(
            """(\s*[\(\[]\s*(?:explicit|clean|remaster(?:ed)?(?:\s+\d{4})?|\d{4}\s+remaster(?:ed)?|radio\s+edit|album\s+version|single\s+version|feat\.?|ft\.?|featuring)[^\)\]]*[\)\]]|\s*-\s*(?:explicit|clean|remaster(?:ed)?(?:\s+\d{4})?|\d{4}\s+remaster(?:ed)?|radio\s+edit|album\s+version|single\s+version).*)$""",
            RegexOption.IGNORE_CASE
        )

        private val EDITION_SUFFIX_REGEX = Regex(
            """(\s*[\(\[]\s*(?:super\s+deluxe|deluxe|expanded|complete|collector'?s?|platinum|gold|explicit|clean|standard|special|bonus\s+track|anniversary|remaster|re-?issue|legacy|tour|target|apple\s+music|spotify|international|extended|instrumental|acoustic|disc\s+\d+|cd\s+\d+|side\s+[a-z0-9]|edition|version|feat\.?|ft\.?|featuring)[^\)\]]*[\)\]]|\s*-\s*(?:super\s+deluxe|deluxe|expanded|complete|collector'?s?|platinum|explicit|clean|special|bonus\s+track|anniversary|remaster|extended|disc\s+\d+|cd\s+\d+|ep|single).*)$""",
            RegexOption.IGNORE_CASE
        )

        private val ARTIST_SPLIT_REGEX = Regex(
            """\s*(?:,|;|&|\bfeat\.?\b|\bft\.?\b|\bfeaturing\b|\bwith\b|\bprod\.?\s+by\b|\s+x\s+|\s+×\s+|\s+/\s+)\s*""",
            RegexOption.IGNORE_CASE
        )

        fun normalizeToken(raw: String): String = raw.trim().lowercase()
            .replace("’", "'")
            .replace("'", "")
            .replace(Regex("""[^\p{L}\p{N}\s]"""), " ")
            .replace(Regex("""\s+"""), "_")
            .trim('_')

        fun normalizeAlbumTitle(raw: String): String {
            var current = raw.trim()
            if (current.isBlank()) return ""
            repeat(3) {
                val stripped = current.replace(EDITION_SUFFIX_REGEX, "").trim()
                if (stripped == current || stripped.isBlank()) return@repeat
                current = stripped
            }
            return normalizeToken(current)
        }

        fun extractPrimaryArtist(raw: String): String {
            val cleaned = raw.trim()
                .replace(Regex("""\s*[\(\[]\s*(?:feat\.?|ft\.?|featuring)\s+[^\)\]]*[\)\]]""", RegexOption.IGNORE_CASE), "")
                .trim()
            return ARTIST_SPLIT_REGEX.split(cleaned)
                .map { it.trim() }
                .firstOrNull { it.isNotBlank() }
                ?: cleaned
        }

        fun extractArtistTokens(raw: String): Set<String> {
            val cleaned = raw.trim()
                .replace(Regex("""[\(\)\[\]]"""), ",")
            return ARTIST_SPLIT_REGEX.split(cleaned)
                .map { normalizeToken(it) }
                .filter { it.isNotBlank() }
                .toSet()
        }

        private val GENERIC_ALBUM_TITLES = setOf(
            "greatest_hits", "best_of", "the_best_of", "unplugged", "live",
            "demos", "singles", "ep", "mixtape", "vol_1", "vol_2", "vol_3",
            "volume_1", "volume_2", "untitled", "anthology", "collection", "essentials"
        )

        /**
         * Groups tracks belonging to the same album even when individual tracks credit
         * featured artists, swapped collaborator ordering, producer/soundtrack credits,
         * or deluxe/edition suffixes.
         */
        fun groupReferencesByAlbum(references: List<SongReference>): List<List<SongReference>> {
            val buckets = mutableListOf<MutableList<SongReference>>()
            val bucketAlbums = mutableListOf<String>()
            val bucketCovers = mutableListOf<String>()
            val bucketArtists = mutableListOf<MutableSet<String>>()
            val fallbackKeys = mutableMapOf<String, Int>()

            for (ref in references) {
                val normAlbum = ref.normalizedAlbumName()
                val normCover = ref.coverUrl.trim().substringBefore("?").lowercase()
                val tokens = ref.artistTokens()
                val matchIdx = if (normAlbum.isNotBlank()) {
                    val isGeneric = normAlbum in GENERIC_ALBUM_TITLES
                    buckets.indices.firstOrNull { i ->
                        bucketAlbums[i] == normAlbum && (
                            !isGeneric ||
                                (normCover.isNotBlank() && bucketCovers[i] == normCover) ||
                                tokens.isEmpty() ||
                                bucketArtists[i].isEmpty() ||
                                tokens.any { it in bucketArtists[i] }
                            )
                    }
                } else {
                    (if (normCover.isNotBlank()) buckets.indices.firstOrNull { bucketCovers[it] == normCover } else null)
                        ?: fallbackKeys[ref.groupKey()]
                }
                if (matchIdx != null) {
                    buckets[matchIdx].add(ref)
                    bucketArtists[matchIdx].addAll(tokens)
                    if (bucketCovers[matchIdx].isBlank() && normCover.isNotBlank()) {
                        bucketCovers[matchIdx] = normCover
                    }
                } else {
                    val idx = buckets.size
                    buckets.add(mutableListOf(ref))
                    bucketAlbums.add(normAlbum)
                    bucketCovers.add(normCover)
                    bucketArtists.add(tokens.toMutableSet())
                    if (normAlbum.isBlank()) {
                        fallbackKeys[ref.groupKey()] = idx
                    }
                }
            }
            return buckets
        }

        fun normalizedTrackTitleForDedupe(raw: String): String {
            var current = raw.trim()
            if (current.isBlank()) return ""
            repeat(2) {
                val stripped = current.replace(TITLE_DEDUPE_SUFFIX_REGEX, "").trim()
                if (stripped == current || stripped.isBlank()) return@repeat
                current = stripped
            }
            return normalizeToken(current).ifBlank { normalizeToken(raw) }
        }

        /**
         * Returns unique song references preserving first-seen order. Deduplicates entries that
         * share a Spotify track ID, canonical URL, or normalized title + primary artist (even when
         * separate studio tracks stored distinct local UUIDs), merging richer metadata if missing.
         */
        fun deduplicateReferences(
            references: Iterable<SongReference>,
            limit: Int = Int.MAX_VALUE
        ): List<SongReference> {
            val result = mutableListOf<SongReference>()
            val indexByKey = mutableMapOf<String, Int>()
            for (ref in references) {
                val keys = buildList {
                    val sid = ref.spotifyTrackId.trim().lowercase()
                    if (sid.isNotBlank()) add("sid:$sid")
                    val url = ref.spotifyUrl.trim().substringBefore("?").trimEnd('/').lowercase()
                    if (url.isNotBlank()) add("url:$url")
                    val normTitle = normalizedTrackTitleForDedupe(ref.title)
                    val normArtist = normalizeToken(ref.primaryArtist())
                        .ifBlank { normalizeToken(ref.artist) }
                    if (normTitle.isNotBlank() && normArtist.isNotBlank()) {
                        add("ta:${normTitle}__${normArtist}")
                    } else if (normTitle.isNotBlank()) {
                        add("t:$normTitle")
                    }
                    if (isEmpty()) {
                        val rawId = ref.id.trim().lowercase()
                        if (rawId.isNotBlank()) add("id:$rawId")
                    }
                }
                if (keys.isEmpty()) continue
                val existingIdx = keys.firstNotNullOfOrNull { indexByKey[it] }
                if (existingIdx != null) {
                    val cur = result[existingIdx]
                    result[existingIdx] = cur.copy(
                        albumName = cur.albumName.ifBlank { ref.albumName },
                        albumKey = cur.albumKey.ifBlank { ref.albumKey },
                        coverUrl = cur.coverUrl.ifBlank { ref.coverUrl },
                        spotifyUrl = cur.spotifyUrl.ifBlank { ref.spotifyUrl },
                        spotifyTrackId = cur.spotifyTrackId.ifBlank { ref.spotifyTrackId },
                        isAlbumVersion = cur.isAlbumVersion || ref.isAlbumVersion
                    )
                    keys.forEach { indexByKey.putIfAbsent(it, existingIdx) }
                } else {
                    if (result.size >= limit) break
                    val idx = result.size
                    result.add(ref)
                    keys.forEach { indexByKey[it] = idx }
                }
            }
            return result
        }

        fun pickGroupArtistLabel(items: List<SongReference>): String {
            if (items.isEmpty()) return ""
            val primaryCounts = linkedMapOf<String, Int>()
            val displayByNorm = linkedMapOf<String, String>()
            items.forEach { ref ->
                val rawPrimary = ref.primaryArtist().trim()
                val norm = normalizeToken(rawPrimary)
                if (norm.isNotBlank()) {
                    primaryCounts[norm] = (primaryCounts[norm] ?: 0) + 1
                    displayByNorm.putIfAbsent(norm, rawPrimary)
                }
            }
            val topNorm = primaryCounts.maxByOrNull { it.value }?.key
            return if (topNorm != null) {
                displayByNorm[topNorm].orEmpty()
            } else {
                items.minByOrNull { it.artist.length }?.artist.orEmpty()
            }
        }
    }
}

const val TRASH_RETENTION_DAYS = 30L
const val TRASH_RETENTION_MS = TRASH_RETENTION_DAYS * 86_400_000L

@Keep
@IgnoreExtraProperties
data class ProjectFolder(
    @DocumentId val id: String = "",
    val userId: String = "",
    val type: String = "album",
    val name: String = "",
    val genre: String = "",
    val mood: String = "",
    val targetDate: String = "",
    val notes: String = "",
    val status: String = "Idea",
    val coverFileName: String = "",
    val coverData: String = "",
    val orderIndex: Long = 0L,
    val collaboratorUids: List<String> = emptyList(),
    val collabRoles: Map<String, String> = emptyMap(),
    val trashed: Boolean = false,
    val trashedAtMs: Long = 0L,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    fun projectType(): ProjectType = ProjectType.fromKey(type)
    fun trackStatus(): TrackStatus = TrackStatus.fromLabel(status)

    fun roleFor(uid: String): CollabRole? {
        if (uid.isBlank()) return null
        if (uid == userId) return CollabRole.HOST
        if (uid !in collaboratorUids) return null
        return CollabRole.fromKey(collabRoles[uid])
    }

    fun isTrashExpired(nowMs: Long = System.currentTimeMillis()): Boolean =
        trashed && trashedAtMs > 0L && (nowMs - trashedAtMs) >= TRASH_RETENTION_MS

    fun trashDaysRemaining(nowMs: Long = System.currentTimeMillis()): Int {
        if (!trashed) return TRASH_RETENTION_DAYS.toInt()
        if (trashedAtMs <= 0L) return TRASH_RETENTION_DAYS.toInt()
        val remainingMs = (TRASH_RETENTION_MS - (nowMs - trashedAtMs)).coerceAtLeast(0L)
        return ((remainingMs + 86_399_999L) / 86_400_000L).toInt().coerceIn(0, TRASH_RETENTION_DAYS.toInt())
    }
}

@Keep
@IgnoreExtraProperties
data class TrackItem(
    @DocumentId val id: String = "",
    val userId: String = "",
    val folderId: String = "",
    val name: String = "",
    val genre: String = "",
    val bpm: Long = 0L,
    val mood: String = "",
    val status: String = "Idea",
    val lyrics: String = "",
    val altLyrics: String = "",
    val notes: String = "",
    val coverFileName: String = "",
    val coverData: String = "",
    val orderIndex: Long = 0L,
    val collaboratorUids: List<String> = emptyList(),
    val collabRoles: Map<String, String> = emptyMap(),
    val sectionAttributions: Map<String, String> = emptyMap(),
    val references: List<SongReference> = emptyList(),
    val trashed: Boolean = false,
    val trashedAtMs: Long = 0L,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    fun trackStatus(): TrackStatus = TrackStatus.fromLabel(status)

    fun genreTags(): List<String> =
        genre.split(",").map { it.trim() }.filter { it.isNotEmpty() }

    fun roleFor(uid: String): CollabRole? {
        if (uid.isBlank()) return null
        if (uid == userId) return CollabRole.HOST
        if (uid !in collaboratorUids) return null
        return CollabRole.fromKey(collabRoles[uid])
    }

    fun isTrashExpired(nowMs: Long = System.currentTimeMillis()): Boolean =
        trashed && trashedAtMs > 0L && (nowMs - trashedAtMs) >= TRASH_RETENTION_MS

    fun trashDaysRemaining(nowMs: Long = System.currentTimeMillis()): Int {
        if (!trashed) return TRASH_RETENTION_DAYS.toInt()
        if (trashedAtMs <= 0L) return TRASH_RETENTION_DAYS.toInt()
        val remainingMs = (TRASH_RETENTION_MS - (nowMs - trashedAtMs)).coerceAtLeast(0L)
        return ((remainingMs + 86_399_999L) / 86_400_000L).toInt().coerceIn(0, TRASH_RETENTION_DAYS.toInt())
    }
}

@Keep
@IgnoreExtraProperties
data class VoiceMemoItem(
    @DocumentId val id: String = "",
    val userId: String = "",
    val trackId: String = "",
    val folderId: String = "",
    val name: String = "",
    val structureLabel: String = "", // "" = Entire Song
    val authorId: String = "",
    val authorUsername: String = "",
    val authorDisplayName: String = "",
    val durationMs: Long = 0L,
    val audioFileName: String = "",
    val audioData: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    fun categoryLabel(): String = structureLabel.ifBlank { "Entire Song" }

    fun authorTitle(): String =
        authorDisplayName.ifBlank { authorUsername.ifBlank { "Artist" } }
}

@Keep
@IgnoreExtraProperties
data class VersionTrackSnapshot(
    val trackId: String = "",
    val name: String = "",
    val genre: String = "",
    val bpm: Long = 0L,
    val mood: String = "",
    val status: String = TrackStatus.IDEA.label,
    val lyrics: String = "",
    val notes: String = "",
    val coverFileName: String = "",
    val coverData: String = "",
    val orderIndex: Long = 0L
) {
    fun toMap(): Map<String, Any> = mapOf(
        "trackId" to trackId.take(128),
        "name" to name.trim().ifEmpty { "Untitled" }.take(80),
        "genre" to genre.trim().take(200),
        "bpm" to if (bpm in 20L..300L) bpm else 0L,
        "mood" to mood.trim().take(120),
        "status" to TrackStatus.fromLabel(status).label,
        "lyrics" to lyrics.take(30000),
        "notes" to notes.take(5000),
        "coverFileName" to coverFileName.take(200),
        "coverData" to coverData.take(240000),
        "orderIndex" to orderIndex.coerceIn(0L, 100000L)
    )
}

@Keep
@IgnoreExtraProperties
data class VersionHistoryEntry(
    @DocumentId val id: String = "",
    val scopeType: String = "track", // "folder" | "track"
    val ownerId: String = "",
    val folderId: String = "",
    val trackId: String = "",
    val label: String = "",
    val saveKind: String = "manual", // "auto" | "manual"
    val authorId: String = "",
    val authorUsername: String = "",
    val authorDisplayName: String = "",
    val folderType: String = "album",
    val folderName: String = "",
    val folderGenre: String = "",
    val folderMood: String = "",
    val folderTargetDate: String = "",
    val folderNotes: String = "",
    val folderStatus: String = TrackStatus.IDEA.label,
    val folderCoverFileName: String = "",
    val folderCoverData: String = "",
    val trackName: String = "",
    val trackGenre: String = "",
    val trackBpm: Long = 0L,
    val trackMood: String = "",
    val trackStatus: String = TrackStatus.IDEA.label,
    val trackLyrics: String = "",
    val trackNotes: String = "",
    val trackCoverFileName: String = "",
    val trackCoverData: String = "",
    val tracks: List<VersionTrackSnapshot> = emptyList(),
    @ServerTimestamp val createdAt: Timestamp? = null
) {
    fun isAuto(): Boolean = saveKind == "auto"

    fun authorTitle(): String = authorDisplayName.ifBlank { authorUsername.ifBlank { "Artist" } }

    fun summaryTitle(): String = label.ifBlank {
        if (isAuto()) "Auto-save on close" else "Manual Snapshot"
    }
}

@Keep
@IgnoreExtraProperties
data class LyricVaultItem(
    @DocumentId val id: String = "",
    val userId: String = "",
    val trackId: String = "",
    val sectionLabel: String = "", // "" = General Idea
    val text: String = "",
    val tags: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    fun categoryLabel(): String = sectionLabel.ifBlank { "General" }
}

@Keep
@IgnoreExtraProperties
data class SetlistTrackEntry(
    val trackId: String = "",
    val folderId: String = "",
    val folderName: String = "",
    val trackName: String = "",
    val genre: String = "",
    val bpm: Long = 0L,
    val status: String = TrackStatus.FINISHED.label,
    val orderIndex: Long = 0L,
    val createdAtMs: Long = 0L,
    val updatedAtMs: Long = 0L
) {
    fun trackStatus(): TrackStatus = TrackStatus.fromLabel(status)

    fun toMap(): Map<String, Any> = mapOf(
        "trackId" to trackId.take(128),
        "folderId" to folderId.take(128),
        "folderName" to folderName.trim().take(80),
        "trackName" to trackName.trim().ifEmpty { "Untitled" }.take(80),
        "genre" to genre.trim().take(200),
        "bpm" to if (bpm in 20L..300L) bpm else 0L,
        "status" to trackStatus().label,
        "orderIndex" to orderIndex.coerceIn(0L, 10000L),
        "createdAtMs" to createdAtMs.coerceAtLeast(0L),
        "updatedAtMs" to updatedAtMs.coerceAtLeast(0L)
    )
}

@Keep
@IgnoreExtraProperties
data class SetlistItem(
    @DocumentId val id: String = "",
    val userId: String = "",
    val title: String = "",
    val venueOrDate: String = "",
    val notes: String = "",
    val sortMode: String = SortMode.CUSTOM.key,
    val tracks: List<SetlistTrackEntry> = emptyList(),
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    fun sortModeEnum(): SortMode = SortMode.fromKey(sortMode)

    fun orderedTracks(): List<SetlistTrackEntry> = when (sortModeEnum()) {
        SortMode.MODIFIED -> tracks.sortedByDescending { it.updatedAtMs }
        SortMode.CREATED -> tracks.sortedByDescending { it.createdAtMs }
        SortMode.ALPHA -> tracks.sortedBy { it.trackName.lowercase() }
        SortMode.STATUS -> tracks.sortedWith(
            compareByDescending<SetlistTrackEntry> { it.trackStatus().rank }
                .thenBy { it.orderIndex }
        )
        SortMode.CUSTOM -> tracks.sortedBy { it.orderIndex }
    }
}

sealed interface UiState<out T> {
    data object Loading : UiState<Nothing>
    data class Success<T>(val data: T) : UiState<T>
    data class Error(val message: String) : UiState<Nothing>
}

val PresetGenres = listOf(
    "Pop", "Rock", "Hard Rock", "Metal", "Alternative", "Indie",
    "Hip-Hop", "Trap", "Drill", "R&B", "Soul",
    "Electronic", "EDM", "House", "Synthwave", "Lo-fi", "Ambient",
    "Punk", "Folk", "Country", "Blues", "Jazz", "Reggae", "Afrobeats", "K-Pop",
    "Classical", "Soundtrack"
)

val PresetRoles = listOf(
    "Songwriter", "Vocalist", "Producer", "Beatmaker", "Lyricist",
    "Guitarist", "Pianist", "Bassist", "Drummer",
    "Mixing Engineer", "Mastering Engineer", "DJ", "Sound Designer",
    "Multi-Instrumentalist"
)


