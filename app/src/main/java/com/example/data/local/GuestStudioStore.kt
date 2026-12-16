package com.example.data.local

import android.content.Context
import com.example.data.model.LyricVaultItem
import com.example.data.model.ProjectFolder
import com.example.data.model.SetlistItem
import com.example.data.model.SetlistTrackEntry
import com.example.data.model.SongReference
import com.example.data.model.TrackItem
import com.example.data.model.UserSettings
import com.example.data.model.VersionHistoryEntry
import com.example.data.model.VersionTrackSnapshot
import com.example.data.model.VoiceMemoItem
import com.google.firebase.Timestamp
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.map
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.util.Date
import java.util.UUID

class GuestStudioStore(context: Context) {
    private val stateFile = File(File(context.applicationContext.filesDir, "guest_studio").apply { mkdirs() }, "state.json")

    data class Snapshot(
        val settings: UserSettings = defaultGuestSettings(),
        val folders: List<ProjectFolder> = emptyList(),
        val tracks: List<TrackItem> = emptyList(),
        val memos: List<VoiceMemoItem> = emptyList(),
        val versions: List<VersionHistoryEntry> = emptyList(),
        val vaultItems: List<LyricVaultItem> = emptyList(),
        val setlists: List<SetlistItem> = emptyList()
    )

    private val _state = MutableStateFlow(loadFromDisk())
    val state: Flow<Snapshot> = _state.asStateFlow()

    val settingsFlow: Flow<UserSettings> = _state.map { it.settings }
    val foldersFlow: Flow<List<ProjectFolder>> = _state.map { it.folders }
    val tracksFlow: Flow<List<TrackItem>> = _state.map { it.tracks }
    val memosFlow: Flow<List<VoiceMemoItem>> = _state.map { it.memos }
    val vaultItemsFlow: Flow<List<LyricVaultItem>> = _state.map { it.vaultItems }
    val setlistsFlow: Flow<List<SetlistItem>> = _state.map { it.setlists }

    fun observeVersions(folderId: String, trackId: String?): Flow<List<VersionHistoryEntry>> =
        _state.map { snap ->
            snap.versions.filter { v ->
                if (trackId.isNullOrBlank()) v.scopeType == "folder" && v.folderId == folderId
                else v.scopeType == "track" && v.trackId == trackId
            }.sortedByDescending { it.createdAt?.toDate()?.time ?: 0L }
        }

    fun currentSnapshot(): Snapshot = _state.value

    @Synchronized
    fun update(transform: (Snapshot) -> Snapshot) {
        val next = transform(_state.value)
        _state.value = next
        saveToDisk(next)
    }

    @Synchronized
    fun newId(prefix: String): String = "${prefix}_${UUID.randomUUID().toString().replace("-", "").take(16)}"

    private fun nowTs(): Timestamp = Timestamp(Date())

    fun saveSettings(settings: UserSettings) {
        update { s ->
            s.copy(
                settings = settings.copy(
                    userId = GUEST_UID,
                    profileSetupDone = true,
                    updatedAt = nowTs()
                )
            )
        }
    }

    fun saveFolder(folder: ProjectFolder): String {
        val id = folder.id.ifBlank { newId("gf") }
        val now = nowTs()
        val existing = _state.value.folders.firstOrNull { it.id == id }
        val resolved = folder.copy(
            id = id,
            userId = GUEST_UID,
            createdAt = existing?.createdAt ?: now,
            updatedAt = now
        )
        update { s ->
            val filtered = s.folders.filterNot { it.id == id }
            s.copy(folders = filtered + resolved)
        }
        return id
    }

    fun trashFolder(folderId: String, nowMs: Long = System.currentTimeMillis()) {
        update { s ->
            s.copy(
                folders = s.folders.map { f ->
                    if (f.id == folderId) f.copy(trashed = true, trashedAtMs = nowMs, updatedAt = nowTs()) else f
                },
                tracks = s.tracks.map { t ->
                    if (t.folderId == folderId && !t.trashed) t.copy(trashed = true, trashedAtMs = nowMs, updatedAt = nowTs()) else t
                }
            )
        }
    }

    fun restoreFolder(folderId: String) {
        update { s ->
            val targetFolder = s.folders.firstOrNull { it.id == folderId }
            val folderTrashTime = targetFolder?.trashedAtMs ?: 0L
            s.copy(
                folders = s.folders.map { f ->
                    if (f.id == folderId) f.copy(trashed = false, trashedAtMs = 0L, updatedAt = nowTs()) else f
                },
                tracks = s.tracks.map { t ->
                    val shouldRestoreTrack = t.folderId == folderId && t.trashed &&
                        (folderTrashTime <= 0L || kotlin.math.abs(t.trashedAtMs - folderTrashTime) <= 5_000L)
                    if (shouldRestoreTrack) t.copy(trashed = false, trashedAtMs = 0L, updatedAt = nowTs()) else t
                }
            )
        }
    }

    fun deleteFolder(folderId: String) {
        update { s ->
            val removedTrackIds = s.tracks.filter { it.folderId == folderId }.map { it.id }.toSet()
            s.copy(
                folders = s.folders.filterNot { it.id == folderId },
                tracks = s.tracks.filterNot { it.folderId == folderId },
                memos = s.memos.filterNot { it.trackId in removedTrackIds },
                versions = s.versions.filterNot { it.folderId == folderId }
            )
        }
    }

    fun saveTrack(track: TrackItem): String {
        val id = track.id.ifBlank { newId("gt") }
        val now = nowTs()
        val existing = _state.value.tracks.firstOrNull { it.id == id }
        val resolved = track.copy(
            id = id,
            userId = GUEST_UID,
            createdAt = existing?.createdAt ?: now,
            updatedAt = now
        )
        update { s ->
            val filtered = s.tracks.filterNot { it.id == id }
            val updatedFolders = s.folders.map { f ->
                if (f.id == resolved.folderId) f.copy(updatedAt = now) else f
            }
            s.copy(tracks = filtered + resolved, folders = updatedFolders)
        }
        return id
    }

    fun trashTrack(trackId: String, nowMs: Long = System.currentTimeMillis()) {
        update { s ->
            s.copy(
                tracks = s.tracks.map { t ->
                    if (t.id == trackId) t.copy(trashed = true, trashedAtMs = nowMs, updatedAt = nowTs()) else t
                }
            )
        }
    }

    fun restoreTrack(trackId: String) {
        update { s ->
            val track = s.tracks.firstOrNull { it.id == trackId }
            s.copy(
                folders = s.folders.map { f ->
                    if (track != null && f.id == track.folderId && f.trashed) {
                        f.copy(trashed = false, trashedAtMs = 0L, updatedAt = nowTs())
                    } else f
                },
                tracks = s.tracks.map { t ->
                    if (t.id == trackId) t.copy(trashed = false, trashedAtMs = 0L, updatedAt = nowTs()) else t
                }
            )
        }
    }

    fun deleteTrack(trackId: String) {
        update { s ->
            s.copy(
                tracks = s.tracks.filterNot { it.id == trackId },
                memos = s.memos.filterNot { it.trackId == trackId },
                versions = s.versions.filterNot { it.scopeType == "track" && it.trackId == trackId }
            )
        }
    }

    fun emptyTrash() {
        update { s ->
            val trashedFolderIds = s.folders.filter { it.trashed }.map { it.id }.toSet()
            val removedTrackIds = s.tracks.filter { it.trashed || it.folderId in trashedFolderIds }.map { it.id }.toSet()
            s.copy(
                folders = s.folders.filterNot { it.trashed },
                tracks = s.tracks.filterNot { it.trashed || it.folderId in trashedFolderIds },
                memos = s.memos.filterNot { it.trackId in removedTrackIds },
                versions = s.versions.filterNot { it.folderId in trashedFolderIds || it.trackId in removedTrackIds }
            )
        }
    }

    fun purgeExpiredTrash(nowMs: Long = System.currentTimeMillis()) {
        update { s ->
            val expiredFolderIds = s.folders.filter { it.isTrashExpired(nowMs) }.map { it.id }.toSet()
            val expiredTrackIds = s.tracks
                .filter { it.isTrashExpired(nowMs) || it.folderId in expiredFolderIds }
                .map { it.id }
                .toSet()
            if (expiredFolderIds.isEmpty() && expiredTrackIds.isEmpty()) return@update s
            s.copy(
                folders = s.folders.filterNot { it.id in expiredFolderIds },
                tracks = s.tracks.filterNot { it.id in expiredTrackIds },
                memos = s.memos.filterNot { it.trackId in expiredTrackIds },
                versions = s.versions.filterNot { it.folderId in expiredFolderIds || it.trackId in expiredTrackIds }
            )
        }
    }

    fun saveMemo(memo: VoiceMemoItem): String {
        val id = memo.id.ifBlank { newId("gm") }
        val now = nowTs()
        val existing = _state.value.memos.firstOrNull { it.id == id }
        val resolved = memo.copy(
            id = id,
            userId = GUEST_UID,
            authorId = GUEST_UID,
            authorDisplayName = _state.value.settings.effectiveTitle(),
            createdAt = existing?.createdAt ?: now,
            updatedAt = now
        )
        update { s ->
            s.copy(memos = s.memos.filterNot { it.id == id } + resolved)
        }
        return id
    }

    fun deleteMemo(memoId: String) {
        update { s -> s.copy(memos = s.memos.filterNot { it.id == memoId }) }
    }

    fun saveVersion(entry: VersionHistoryEntry): String {
        val id = entry.id.ifBlank { newId("gv") }
        val resolved = entry.copy(
            id = id,
            ownerId = GUEST_UID,
            authorId = GUEST_UID,
            createdAt = entry.createdAt ?: nowTs()
        )
        update { s -> s.copy(versions = listOf(resolved) + s.versions.filterNot { it.id == id }) }
        return id
    }

    fun deleteVersion(versionId: String) {
        update { s -> s.copy(versions = s.versions.filterNot { it.id == versionId }) }
    }

    fun saveVaultItem(item: LyricVaultItem): String {
        val id = item.id.ifBlank { newId("gvi") }
        val now = nowTs()
        val existing = _state.value.vaultItems.firstOrNull { it.id == id }
        val resolved = item.copy(
            id = id,
            userId = GUEST_UID,
            createdAt = existing?.createdAt ?: now,
            updatedAt = now
        )
        update { s -> s.copy(vaultItems = listOf(resolved) + s.vaultItems.filterNot { it.id == id }) }
        return id
    }

    fun deleteVaultItem(itemId: String) {
        update { s -> s.copy(vaultItems = s.vaultItems.filterNot { it.id == itemId }) }
    }

    fun saveSetlist(item: SetlistItem): String {
        val id = item.id.ifBlank { newId("gsl") }
        val now = nowTs()
        val existing = _state.value.setlists.firstOrNull { it.id == id }
        val resolved = item.copy(
            id = id,
            userId = GUEST_UID,
            createdAt = existing?.createdAt ?: now,
            updatedAt = now
        )
        update { s -> s.copy(setlists = listOf(resolved) + s.setlists.filterNot { it.id == id }) }
        return id
    }

    fun deleteSetlist(setlistId: String) {
        update { s -> s.copy(setlists = s.setlists.filterNot { it.id == setlistId }) }
    }

    private fun saveToDisk(snap: Snapshot) {
        runCatching {
            val root = JSONObject().apply {
                put("settings", JSONObject().apply {
                    put("displayName", snap.settings.displayName)
                    put("theme", snap.settings.theme)
                    put("fxEnabled", snap.settings.fxEnabled)
                    put("fxSpeed", snap.settings.clampedFxSpeed().toDouble())
                    put("accentMode", snap.settings.accentMode)
                    put("accentAH", snap.settings.accentAH)
                    put("accentAS", snap.settings.accentAS)
                    put("accentAL", snap.settings.accentAL)
                    put("accentBH", snap.settings.accentBH)
                    put("accentBS", snap.settings.accentBS)
                    put("accentBL", snap.settings.accentBL)
                    put("accentAngleDeg", snap.settings.accentAngleDeg)
                    put("hideStudioMiniCover", snap.settings.hideStudioMiniCover)
                    put("hubSort", snap.settings.hubSort)
                    put("folderSort", snap.settings.folderSort)
                    put("profileUiTheme", snap.settings.profileUiTheme)
                    put("profileThemeMode", snap.settings.profileThemeMode)
                    put("profileThemeAH", snap.settings.profileThemeAH)
                    put("profileThemeAS", snap.settings.profileThemeAS)
                    put("profileThemeAL", snap.settings.profileThemeAL)
                    put("profileThemeBH", snap.settings.profileThemeBH)
                    put("profileThemeBS", snap.settings.profileThemeBS)
                    put("profileThemeBL", snap.settings.profileThemeBL)
                    put("profileThemeAngleDeg", snap.settings.profileThemeAngleDeg)
                    put("displayNameFont", snap.settings.displayNameFont)
                    put("displayNameColorMode", snap.settings.displayNameColorMode)
                    put("displayNameColorAH", snap.settings.displayNameColorAH)
                    put("displayNameColorAS", snap.settings.displayNameColorAS)
                    put("displayNameColorAL", snap.settings.displayNameColorAL)
                    put("displayNameColorBH", snap.settings.displayNameColorBH)
                    put("displayNameColorBS", snap.settings.displayNameColorBS)
                    put("displayNameColorBL", snap.settings.displayNameColorBL)
                    put("customStatusText", snap.settings.customStatusText)
                    put("customStatusEmoji", snap.settings.customStatusEmoji)
                    put("customStatusExpiresAtMs", snap.settings.customStatusExpiresAtMs)
                })
                put("folders", JSONArray().apply {
                    snap.folders.forEach { f ->
                        put(JSONObject().apply {
                            put("id", f.id)
                            put("type", f.type)
                            put("name", f.name)
                            put("genre", f.genre)
                            put("mood", f.mood)
                            put("targetDate", f.targetDate)
                            put("notes", f.notes)
                            put("status", f.status)
                            put("coverFileName", f.coverFileName)
                            put("coverData", f.coverData)
                            put("orderIndex", f.orderIndex)
                            put("trashed", f.trashed)
                            put("trashedAtMs", f.trashedAtMs)
                            put("createdAtMs", f.createdAt?.toDate()?.time ?: 0L)
                            put("updatedAtMs", f.updatedAt?.toDate()?.time ?: 0L)
                        })
                    }
                })
                put("tracks", JSONArray().apply {
                    snap.tracks.forEach { t ->
                        put(JSONObject().apply {
                            put("id", t.id)
                            put("folderId", t.folderId)
                            put("name", t.name)
                            put("genre", t.genre)
                            put("bpm", t.bpm)
                            put("mood", t.mood)
                            put("status", t.status)
                            put("lyrics", t.lyrics)
                            put("altLyrics", t.altLyrics)
                            put("notes", t.notes)
                            put("coverFileName", t.coverFileName)
                            put("coverData", t.coverData)
                            put("orderIndex", t.orderIndex)
                            put("trashed", t.trashed)
                            put("trashedAtMs", t.trashedAtMs)
                            put("createdAtMs", t.createdAt?.toDate()?.time ?: 0L)
                            put("updatedAtMs", t.updatedAt?.toDate()?.time ?: 0L)
                            put("references", JSONArray().apply {
                                t.references.forEach { r -> put(JSONObject(r.toMap())) }
                            })
                        })
                    }
                })
                put("memos", JSONArray().apply {
                    snap.memos.forEach { m ->
                        put(JSONObject().apply {
                            put("id", m.id)
                            put("trackId", m.trackId)
                            put("folderId", m.folderId)
                            put("name", m.name)
                            put("structureLabel", m.structureLabel)
                            put("durationMs", m.durationMs)
                            put("audioFileName", m.audioFileName)
                            put("audioData", m.audioData)
                            put("createdAtMs", m.createdAt?.toDate()?.time ?: 0L)
                            put("updatedAtMs", m.updatedAt?.toDate()?.time ?: 0L)
                        })
                    }
                })
                put("versions", JSONArray().apply {
                    snap.versions.forEach { v ->
                        put(JSONObject().apply {
                            put("id", v.id)
                            put("scopeType", v.scopeType)
                            put("folderId", v.folderId)
                            put("trackId", v.trackId)
                            put("label", v.label)
                            put("saveKind", v.saveKind)
                            put("authorDisplayName", v.authorDisplayName)
                            put("folderType", v.folderType)
                            put("folderName", v.folderName)
                            put("folderGenre", v.folderGenre)
                            put("folderMood", v.folderMood)
                            put("folderTargetDate", v.folderTargetDate)
                            put("folderNotes", v.folderNotes)
                            put("folderStatus", v.folderStatus)
                            put("folderCoverFileName", v.folderCoverFileName)
                            put("folderCoverData", v.folderCoverData)
                            put("trackName", v.trackName)
                            put("trackGenre", v.trackGenre)
                            put("trackBpm", v.trackBpm)
                            put("trackMood", v.trackMood)
                            put("trackStatus", v.trackStatus)
                            put("trackLyrics", v.trackLyrics)
                            put("trackNotes", v.trackNotes)
                            put("trackCoverFileName", v.trackCoverFileName)
                            put("trackCoverData", v.trackCoverData)
                            put("createdAtMs", v.createdAt?.toDate()?.time ?: 0L)
                            put("tracks", JSONArray().apply {
                                v.tracks.forEach { st -> put(JSONObject(st.toMap())) }
                            })
                        })
                    }
                })
                put("vaultItems", JSONArray().apply {
                    snap.vaultItems.forEach { item ->
                        put(JSONObject().apply {
                            put("id", item.id)
                            put("trackId", item.trackId)
                            put("sectionLabel", item.sectionLabel)
                            put("text", item.text)
                            put("tags", item.tags)
                            put("createdAtMs", item.createdAt?.toDate()?.time ?: 0L)
                            put("updatedAtMs", item.updatedAt?.toDate()?.time ?: 0L)
                        })
                    }
                })
                put("setlists", JSONArray().apply {
                    snap.setlists.forEach { sl ->
                        put(JSONObject().apply {
                            put("id", sl.id)
                            put("title", sl.title)
                            put("venueOrDate", sl.venueOrDate)
                            put("notes", sl.notes)
                            put("sortMode", sl.sortMode)
                            put("createdAtMs", sl.createdAt?.toDate()?.time ?: 0L)
                            put("updatedAtMs", sl.updatedAt?.toDate()?.time ?: 0L)
                            put("tracks", JSONArray().apply {
                                sl.tracks.forEach { t -> put(JSONObject(t.toMap())) }
                            })
                        })
                    }
                })
            }
            stateFile.parentFile?.mkdirs()
            stateFile.writeText(root.toString())
        }
    }

    private fun loadFromDisk(): Snapshot {
        if (!stateFile.exists()) return Snapshot()
        return runCatching {
            val root = JSONObject(stateFile.readText())
            val sObj = root.optJSONObject("settings")
            val settings = if (sObj != null) {
                defaultGuestSettings().copy(
                    displayName = sObj.optString("displayName", "Guest Artist").ifBlank { "Guest Artist" },
                    theme = sObj.optString("theme", "dark"),
                    fxEnabled = sObj.optBoolean("fxEnabled", true),
                    fxSpeed = sObj.optDouble("fxSpeed", 0.25).let { if (it.isNaN() || it <= 0.0) 0.25 else it.coerceIn(0.25, 3.0) },
                    accentMode = sObj.optString("accentMode", "grad"),
                    accentAH = sObj.optLong("accentAH", 222L),
                    accentAS = sObj.optLong("accentAS", 88L),
                    accentAL = sObj.optLong("accentAL", 38L),
                    accentBH = sObj.optLong("accentBH", 198L),
                    accentBS = sObj.optLong("accentBS", 94L),
                    accentBL = sObj.optLong("accentBL", 64L),
                    accentAngleDeg = sObj.optLong("accentAngleDeg", 135L),
                    hideStudioMiniCover = sObj.optBoolean("hideStudioMiniCover", false),
                    hubSort = sObj.optString("hubSort", "modified"),
                    folderSort = sObj.optString("folderSort", "modified"),
                    profileUiTheme = sObj.optString("profileUiTheme", ""),
                    profileThemeMode = sObj.optString("profileThemeMode", ""),
                    profileThemeAH = sObj.optLong("profileThemeAH", 222L),
                    profileThemeAS = sObj.optLong("profileThemeAS", 88L),
                    profileThemeAL = sObj.optLong("profileThemeAL", 38L),
                    profileThemeBH = sObj.optLong("profileThemeBH", 198L),
                    profileThemeBS = sObj.optLong("profileThemeBS", 94L),
                    profileThemeBL = sObj.optLong("profileThemeBL", 64L),
                    profileThemeAngleDeg = sObj.optLong("profileThemeAngleDeg", 135L),
                    displayNameFont = sObj.optString("displayNameFont", "default").ifBlank { "default" },
                    displayNameColorMode = sObj.optString("displayNameColorMode", ""),
                    displayNameColorAH = sObj.optLong("displayNameColorAH", 222L),
                    displayNameColorAS = sObj.optLong("displayNameColorAS", 88L),
                    displayNameColorAL = sObj.optLong("displayNameColorAL", 60L),
                    displayNameColorBH = sObj.optLong("displayNameColorBH", 198L),
                    displayNameColorBS = sObj.optLong("displayNameColorBS", 94L),
                    displayNameColorBL = sObj.optLong("displayNameColorBL", 70L),
                    customStatusText = sObj.optString("customStatusText", ""),
                    customStatusEmoji = sObj.optString("customStatusEmoji", ""),
                    customStatusExpiresAtMs = sObj.optLong("customStatusExpiresAtMs", 0L)
                )
            } else defaultGuestSettings()

            val foldersArr = root.optJSONArray("folders") ?: JSONArray()
            val folders = buildList {
                for (i in 0 until foldersArr.length()) {
                    val f = foldersArr.optJSONObject(i) ?: continue
                    add(
                        ProjectFolder(
                            id = f.optString("id"),
                            userId = GUEST_UID,
                            type = f.optString("type", "album"),
                            name = f.optString("name"),
                            genre = f.optString("genre"),
                            mood = f.optString("mood"),
                            targetDate = f.optString("targetDate"),
                            notes = f.optString("notes"),
                            status = f.optString("status", "Idea"),
                            coverFileName = f.optString("coverFileName"),
                            coverData = f.optString("coverData"),
                            orderIndex = f.optLong("orderIndex"),
                            trashed = f.optBoolean("trashed", false),
                            trashedAtMs = f.optLong("trashedAtMs", 0L),
                            createdAt = tsFromMs(f.optLong("createdAtMs")),
                            updatedAt = tsFromMs(f.optLong("updatedAtMs"))
                        )
                    )
                }
            }
            val tracksArr = root.optJSONArray("tracks") ?: JSONArray()
            val tracks = buildList {
                for (i in 0 until tracksArr.length()) {
                    val t = tracksArr.optJSONObject(i) ?: continue
                    val refsArr = t.optJSONArray("references") ?: JSONArray()
                    val refs = buildList {
                        for (r in 0 until refsArr.length()) {
                            val ro = refsArr.optJSONObject(r) ?: continue
                            add(
                                SongReference(
                                    id = ro.optString("id"),
                                    title = ro.optString("title"),
                                    artist = ro.optString("artist"),
                                    albumName = ro.optString("albumName"),
                                    albumKey = ro.optString("albumKey"),
                                    coverUrl = ro.optString("coverUrl"),
                                    spotifyUrl = ro.optString("spotifyUrl"),
                                    spotifyTrackId = ro.optString("spotifyTrackId"),
                                    isAlbumVersion = ro.optBoolean("isAlbumVersion")
                                )
                            )
                        }
                    }
                    add(
                        TrackItem(
                            id = t.optString("id"),
                            userId = GUEST_UID,
                            folderId = t.optString("folderId"),
                            name = t.optString("name"),
                            genre = t.optString("genre"),
                            bpm = t.optLong("bpm"),
                            mood = t.optString("mood"),
                            status = t.optString("status", "Idea"),
                            lyrics = t.optString("lyrics"),
                            altLyrics = t.optString("altLyrics"),
                            notes = t.optString("notes"),
                            coverFileName = t.optString("coverFileName"),
                            coverData = t.optString("coverData"),
                            orderIndex = t.optLong("orderIndex"),
                            references = refs,
                            trashed = t.optBoolean("trashed", false),
                            trashedAtMs = t.optLong("trashedAtMs", 0L),
                            createdAt = tsFromMs(t.optLong("createdAtMs")),
                            updatedAt = tsFromMs(t.optLong("updatedAtMs"))
                        )
                    )
                }
            }
            val memosArr = root.optJSONArray("memos") ?: JSONArray()
            val memos = buildList {
                for (i in 0 until memosArr.length()) {
                    val m = memosArr.optJSONObject(i) ?: continue
                    add(
                        VoiceMemoItem(
                            id = m.optString("id"),
                            userId = GUEST_UID,
                            trackId = m.optString("trackId"),
                            folderId = m.optString("folderId"),
                            name = m.optString("name"),
                            structureLabel = m.optString("structureLabel"),
                            authorId = GUEST_UID,
                            authorDisplayName = settings.effectiveTitle(),
                            durationMs = m.optLong("durationMs"),
                            audioFileName = m.optString("audioFileName"),
                            audioData = m.optString("audioData"),
                            createdAt = tsFromMs(m.optLong("createdAtMs")),
                            updatedAt = tsFromMs(m.optLong("updatedAtMs"))
                        )
                    )
                }
            }
            val versArr = root.optJSONArray("versions") ?: JSONArray()
            val versions = buildList {
                for (i in 0 until versArr.length()) {
                    val v = versArr.optJSONObject(i) ?: continue
                    val stArr = v.optJSONArray("tracks") ?: JSONArray()
                    val snaps = buildList {
                        for (j in 0 until stArr.length()) {
                            val st = stArr.optJSONObject(j) ?: continue
                            add(
                                VersionTrackSnapshot(
                                    trackId = st.optString("trackId"),
                                    name = st.optString("name"),
                                    genre = st.optString("genre"),
                                    bpm = st.optLong("bpm"),
                                    mood = st.optString("mood"),
                                    status = st.optString("status", "Idea"),
                                    lyrics = st.optString("lyrics"),
                                    notes = st.optString("notes"),
                                    coverData = st.optString("coverData"),
                                    orderIndex = st.optLong("orderIndex")
                                )
                            )
                        }
                    }
                    add(
                        VersionHistoryEntry(
                            id = v.optString("id"),
                            scopeType = v.optString("scopeType", "track"),
                            ownerId = GUEST_UID,
                            folderId = v.optString("folderId"),
                            trackId = v.optString("trackId"),
                            label = v.optString("label"),
                            saveKind = v.optString("saveKind", "manual"),
                            authorId = GUEST_UID,
                            authorDisplayName = v.optString("authorDisplayName", "Guest Artist"),
                            folderType = v.optString("folderType", "album"),
                            folderName = v.optString("folderName"),
                            folderGenre = v.optString("folderGenre"),
                            folderMood = v.optString("folderMood"),
                            folderTargetDate = v.optString("folderTargetDate"),
                            folderNotes = v.optString("folderNotes"),
                            folderStatus = v.optString("folderStatus", "Idea"),
                            folderCoverFileName = v.optString("folderCoverFileName"),
                            folderCoverData = v.optString("folderCoverData"),
                            trackName = v.optString("trackName"),
                            trackGenre = v.optString("trackGenre"),
                            trackBpm = v.optLong("trackBpm"),
                            trackMood = v.optString("trackMood"),
                            trackStatus = v.optString("trackStatus", "Idea"),
                            trackLyrics = v.optString("trackLyrics"),
                            trackNotes = v.optString("trackNotes"),
                            trackCoverFileName = v.optString("trackCoverFileName"),
                            trackCoverData = v.optString("trackCoverData"),
                            tracks = snaps,
                            createdAt = tsFromMs(v.optLong("createdAtMs"))
                        )
                    )
                }
            }
            val vaultArr = root.optJSONArray("vaultItems") ?: JSONArray()
            val vaultItems = buildList {
                for (i in 0 until vaultArr.length()) {
                    val vi = vaultArr.optJSONObject(i) ?: continue
                    add(
                        LyricVaultItem(
                            id = vi.optString("id"),
                            userId = GUEST_UID,
                            trackId = vi.optString("trackId"),
                            sectionLabel = vi.optString("sectionLabel"),
                            text = vi.optString("text"),
                            tags = vi.optString("tags"),
                            createdAt = tsFromMs(vi.optLong("createdAtMs")),
                            updatedAt = tsFromMs(vi.optLong("updatedAtMs"))
                        )
                    )
                }
            }
            val setlistsArr = root.optJSONArray("setlists") ?: JSONArray()
            val setlists = buildList {
                for (i in 0 until setlistsArr.length()) {
                    val sl = setlistsArr.optJSONObject(i) ?: continue
                    val slTracksArr = sl.optJSONArray("tracks") ?: JSONArray()
                    val slTracks = buildList {
                        for (j in 0 until slTracksArr.length()) {
                            val st = slTracksArr.optJSONObject(j) ?: continue
                            add(
                                SetlistTrackEntry(
                                    trackId = st.optString("trackId"),
                                    folderId = st.optString("folderId"),
                                    folderName = st.optString("folderName"),
                                    trackName = st.optString("trackName"),
                                    genre = st.optString("genre"),
                                    bpm = st.optLong("bpm"),
                                    status = st.optString("status", "Finished"),
                                    orderIndex = st.optLong("orderIndex"),
                                    createdAtMs = st.optLong("createdAtMs"),
                                    updatedAtMs = st.optLong("updatedAtMs")
                                )
                            )
                        }
                    }
                    add(
                        SetlistItem(
                            id = sl.optString("id"),
                            userId = GUEST_UID,
                            title = sl.optString("title"),
                            venueOrDate = sl.optString("venueOrDate"),
                            notes = sl.optString("notes"),
                            sortMode = sl.optString("sortMode", "custom"),
                            tracks = slTracks,
                            createdAt = tsFromMs(sl.optLong("createdAtMs")),
                            updatedAt = tsFromMs(sl.optLong("updatedAtMs"))
                        )
                    )
                }
            }
            Snapshot(settings, folders, tracks, memos, versions, vaultItems, setlists)
        }.getOrDefault(Snapshot())
    }

    private fun tsFromMs(ms: Long): Timestamp? = if (ms > 0L) Timestamp(Date(ms)) else null

    companion object {
        const val GUEST_UID = "guest_local"

        fun defaultGuestSettings() = UserSettings(
            userId = GUEST_UID,
            displayName = "Guest Artist",
            profileSetupDone = true
        )
    }
}
