package com.example.export

import com.example.data.model.ProjectFolder
import com.example.data.model.ProjectType
import com.example.data.model.SongReference
import com.example.data.model.TrackItem
import com.example.data.model.TrackStatus
import com.example.data.model.VersionHistoryEntry
import com.example.data.model.VersionTrackSnapshot
import com.example.data.model.VoiceMemoItem
import org.json.JSONArray
import org.json.JSONObject
import java.util.UUID

sealed interface PortableImportPayload {
    data class VersionBackup(
        val entry: VersionHistoryEntry,
        val folderNameHint: String
    ) : PortableImportPayload

    data class FolderBundle(
        val folder: ProjectFolder,
        val tracks: List<TrackItem>,
        val memos: List<VoiceMemoItem>
    ) : PortableImportPayload
}

object PortableExportHelper {
    const val KIND_VERSION = "az_version_v1"
    const val KIND_FOLDER = "az_folder_v1"

    fun encodeVersionEntryJson(
        entry: VersionHistoryEntry,
        folderNameHint: String = ""
    ): String = JSONObject().apply {
        put("kind", KIND_VERSION)
        put("formatVersion", 1)
        put("exportedAtMs", System.currentTimeMillis())
        put("folderNameHint", folderNameHint.ifBlank { entry.folderName }.take(80))
        put("version", encodeVersionObject(entry))
    }.toString(2)

    fun encodeFolderBundleJson(
        folder: ProjectFolder,
        tracks: List<TrackItem>,
        memos: List<VoiceMemoItem>
    ): String {
        val trackIds = tracks.map { it.id }.toSet()
        val scopedMemos = memos.filter { it.folderId == folder.id || it.trackId in trackIds }
        return JSONObject().apply {
            put("kind", KIND_FOLDER)
            put("formatVersion", 1)
            put("exportedAtMs", System.currentTimeMillis())
            put("folder", encodeFolderObject(folder))
            put("tracks", JSONArray().apply {
                tracks.sortedBy { it.orderIndex }.forEach { put(encodeTrackObject(it)) }
            })
            put("memos", JSONArray().apply {
                scopedMemos.forEach { put(encodeMemoObject(it)) }
            })
        }.toString(2)
    }

    fun decodePortableImportJson(rawJson: String): Result<PortableImportPayload> = runCatching {
        val trimmed = rawJson.trim()
        require(trimmed.isNotEmpty()) { "Selected file is empty." }
        val root = JSONObject(trimmed)
        when (val kind = root.optString("kind", "").trim()) {
            KIND_VERSION -> {
                val vObj = root.optJSONObject("version")
                    ?: throw IllegalArgumentException("Missing version payload.")
                val entry = decodeVersionObject(vObj)
                val hint = root.optString("folderNameHint", "").trim().ifBlank { entry.folderName }
                PortableImportPayload.VersionBackup(entry = entry, folderNameHint = hint)
            }
            KIND_FOLDER -> {
                val fObj = root.optJSONObject("folder")
                    ?: throw IllegalArgumentException("Missing folder payload.")
                val folder = decodeFolderObject(fObj)
                val trackArray = root.optJSONArray("tracks") ?: JSONArray()
                val tracks = buildList {
                    for (i in 0 until trackArray.length()) {
                        val tObj = trackArray.optJSONObject(i) ?: continue
                        add(decodeTrackObject(tObj, fallbackFolderId = folder.id, defaultOrder = i.toLong()))
                    }
                }
                val memoArray = root.optJSONArray("memos") ?: JSONArray()
                val memos = buildList {
                    for (i in 0 until memoArray.length()) {
                        val mObj = memoArray.optJSONObject(i) ?: continue
                        add(decodeMemoObject(mObj, fallbackFolderId = folder.id))
                    }
                }
                PortableImportPayload.FolderBundle(folder = folder, tracks = tracks, memos = memos)
            }
            else -> throw IllegalArgumentException(
                if (kind.isBlank()) "Unrecognized backup file format."
                else "Unsupported backup format: $kind"
            )
        }
    }

    private fun encodeVersionObject(entry: VersionHistoryEntry): JSONObject = JSONObject().apply {
        put("id", entry.id)
        put("scopeType", entry.scopeType)
        put("folderId", entry.folderId)
        put("trackId", entry.trackId)
        put("label", entry.label)
        put("saveKind", entry.saveKind)
        put("authorUsername", entry.authorUsername)
        put("authorDisplayName", entry.authorDisplayName)
        put("folderType", entry.folderType)
        put("folderName", entry.folderName)
        put("folderGenre", entry.folderGenre)
        put("folderMood", entry.folderMood)
        put("folderTargetDate", entry.folderTargetDate)
        put("folderNotes", entry.folderNotes)
        put("folderStatus", entry.folderStatus)
        put("folderCoverFileName", entry.folderCoverFileName)
        put("folderCoverData", entry.folderCoverData)
        put("trackName", entry.trackName)
        put("trackGenre", entry.trackGenre)
        put("trackBpm", entry.trackBpm)
        put("trackMood", entry.trackMood)
        put("trackStatus", entry.trackStatus)
        put("trackLyrics", entry.trackLyrics)
        put("trackNotes", entry.trackNotes)
        put("trackCoverFileName", entry.trackCoverFileName)
        put("trackCoverData", entry.trackCoverData)
        put("tracks", JSONArray().apply {
            entry.tracks.forEach { t ->
                put(JSONObject().apply {
                    put("trackId", t.trackId)
                    put("name", t.name)
                    put("genre", t.genre)
                    put("bpm", t.bpm)
                    put("mood", t.mood)
                    put("status", t.status)
                    put("lyrics", t.lyrics)
                    put("notes", t.notes)
                    put("coverFileName", t.coverFileName)
                    put("coverData", t.coverData)
                    put("orderIndex", t.orderIndex)
                })
            }
        })
    }

    private fun decodeVersionObject(obj: JSONObject): VersionHistoryEntry {
        val rawScope = obj.optString("scopeType", "track")
        val scope = if (rawScope == "folder") "folder" else "track"
        val tracksArr = obj.optJSONArray("tracks") ?: JSONArray()
        val snapshots = buildList {
            for (i in 0 until tracksArr.length()) {
                val t = tracksArr.optJSONObject(i) ?: continue
                add(
                    VersionTrackSnapshot(
                        trackId = t.optString("trackId", "").take(128),
                        name = t.optString("name", "Untitled").ifBlank { "Untitled" }.take(80),
                        genre = t.optString("genre", "").take(200),
                        bpm = t.optLong("bpm", 0L).takeIf { it in 20L..300L } ?: 0L,
                        mood = t.optString("mood", "").take(120),
                        status = TrackStatus.fromLabel(t.optString("status", TrackStatus.IDEA.label)).label,
                        lyrics = t.optString("lyrics", "").take(30000),
                        notes = t.optString("notes", "").take(5000),
                        coverFileName = t.optString("coverFileName", "").take(200),
                        coverData = t.optString("coverData", "").take(240000),
                        orderIndex = t.optLong("orderIndex", i.toLong()).coerceIn(0L, 100000L)
                    )
                )
            }
        }
        return VersionHistoryEntry(
            id = obj.optString("id", UUID.randomUUID().toString()).ifBlank { UUID.randomUUID().toString() },
            scopeType = scope,
            folderId = obj.optString("folderId", "").take(128),
            trackId = obj.optString("trackId", "").take(128),
            label = obj.optString("label", "").take(60),
            saveKind = if (obj.optString("saveKind", "manual") == "auto") "auto" else "manual",
            authorUsername = obj.optString("authorUsername", "").take(20),
            authorDisplayName = obj.optString("authorDisplayName", "").take(40),
            folderType = ProjectType.fromKey(obj.optString("folderType", "album")).key,
            folderName = obj.optString("folderName", "").take(80),
            folderGenre = obj.optString("folderGenre", "").take(200),
            folderMood = obj.optString("folderMood", "").take(120),
            folderTargetDate = obj.optString("folderTargetDate", "").take(40),
            folderNotes = obj.optString("folderNotes", "").take(5000),
            folderStatus = TrackStatus.fromLabel(obj.optString("folderStatus", TrackStatus.IDEA.label)).label,
            folderCoverFileName = obj.optString("folderCoverFileName", "").take(200),
            folderCoverData = obj.optString("folderCoverData", "").take(240000),
            trackName = obj.optString("trackName", "").take(80),
            trackGenre = obj.optString("trackGenre", "").take(200),
            trackBpm = obj.optLong("trackBpm", 0L).takeIf { it in 20L..300L } ?: 0L,
            trackMood = obj.optString("trackMood", "").take(120),
            trackStatus = TrackStatus.fromLabel(obj.optString("trackStatus", TrackStatus.IDEA.label)).label,
            trackLyrics = obj.optString("trackLyrics", "").take(30000),
            trackNotes = obj.optString("trackNotes", "").take(5000),
            trackCoverFileName = obj.optString("trackCoverFileName", "").take(200),
            trackCoverData = obj.optString("trackCoverData", "").take(240000),
            tracks = snapshots
        )
    }

    private fun encodeFolderObject(folder: ProjectFolder): JSONObject = JSONObject().apply {
        put("id", folder.id)
        put("type", folder.type)
        put("name", folder.name)
        put("genre", folder.genre)
        put("mood", folder.mood)
        put("targetDate", folder.targetDate)
        put("notes", folder.notes)
        put("status", folder.status)
        put("coverFileName", folder.coverFileName)
        put("coverData", folder.coverData)
        put("orderIndex", folder.orderIndex)
    }

    private fun decodeFolderObject(obj: JSONObject): ProjectFolder = ProjectFolder(
        id = obj.optString("id", UUID.randomUUID().toString()).ifBlank { UUID.randomUUID().toString() },
        type = ProjectType.fromKey(obj.optString("type", "album")).key,
        name = obj.optString("name", "Imported Project").ifBlank { "Imported Project" }.take(80),
        genre = obj.optString("genre", "").take(200),
        mood = obj.optString("mood", "").take(120),
        targetDate = obj.optString("targetDate", "").take(40),
        notes = obj.optString("notes", "").take(5000),
        status = TrackStatus.fromLabel(obj.optString("status", TrackStatus.IDEA.label)).label,
        coverFileName = obj.optString("coverFileName", "").take(200),
        coverData = obj.optString("coverData", "").take(240000),
        orderIndex = obj.optLong("orderIndex", 0L).coerceIn(0L, 100000L)
    )

    private fun encodeTrackObject(track: TrackItem): JSONObject = JSONObject().apply {
        put("id", track.id)
        put("folderId", track.folderId)
        put("name", track.name)
        put("genre", track.genre)
        put("bpm", track.bpm)
        put("mood", track.mood)
        put("status", track.status)
        put("lyrics", track.lyrics)
        put("altLyrics", track.altLyrics)
        put("notes", track.notes)
        put("coverFileName", track.coverFileName)
        put("coverData", track.coverData)
        put("orderIndex", track.orderIndex)
        put("references", JSONArray().apply {
            track.references.forEach { ref ->
                put(JSONObject().apply {
                    put("id", ref.id)
                    put("title", ref.title)
                    put("artist", ref.artist)
                    put("albumName", ref.albumName)
                    put("albumKey", ref.albumKey)
                    put("coverUrl", ref.coverUrl)
                    put("spotifyUrl", ref.spotifyUrl)
                    put("spotifyTrackId", ref.spotifyTrackId)
                    put("isAlbumVersion", ref.isAlbumVersion)
                })
            }
        })
    }

    private fun decodeTrackObject(
        obj: JSONObject,
        fallbackFolderId: String,
        defaultOrder: Long
    ): TrackItem {
        val refsArr = obj.optJSONArray("references") ?: JSONArray()
        val refs = buildList {
            for (i in 0 until refsArr.length()) {
                val r = refsArr.optJSONObject(i) ?: continue
                val title = r.optString("title", "").trim()
                if (title.isNotBlank()) {
                    add(
                        SongReference(
                            id = r.optString("id", UUID.randomUUID().toString()).take(128),
                            title = title.take(160),
                            artist = r.optString("artist", "").take(120),
                            albumName = r.optString("albumName", "").take(160),
                            albumKey = r.optString("albumKey", "").take(160),
                            coverUrl = r.optString("coverUrl", "").take(400),
                            spotifyUrl = r.optString("spotifyUrl", "").take(300),
                            spotifyTrackId = r.optString("spotifyTrackId", "").take(80),
                            isAlbumVersion = r.optBoolean("isAlbumVersion", false)
                        )
                    )
                }
            }
        }.take(SongReference.MAX_SONG_REFERENCES)
        return TrackItem(
            id = obj.optString("id", UUID.randomUUID().toString()).ifBlank { UUID.randomUUID().toString() },
            folderId = obj.optString("folderId", fallbackFolderId).ifBlank { fallbackFolderId },
            name = obj.optString("name", "Untitled").ifBlank { "Untitled" }.take(80),
            genre = obj.optString("genre", "").take(200),
            bpm = obj.optLong("bpm", 0L).takeIf { it in 20L..300L } ?: 0L,
            mood = obj.optString("mood", "").take(120),
            status = TrackStatus.fromLabel(obj.optString("status", TrackStatus.IDEA.label)).label,
            lyrics = obj.optString("lyrics", "").take(30000),
            altLyrics = obj.optString("altLyrics", "").take(15000),
            notes = obj.optString("notes", "").take(5000),
            coverFileName = obj.optString("coverFileName", "").take(200),
            coverData = obj.optString("coverData", "").take(240000),
            orderIndex = obj.optLong("orderIndex", defaultOrder).coerceIn(0L, 100000L),
            references = refs
        )
    }

    private fun encodeMemoObject(memo: VoiceMemoItem): JSONObject = JSONObject().apply {
        put("id", memo.id)
        put("trackId", memo.trackId)
        put("folderId", memo.folderId)
        put("name", memo.name)
        put("structureLabel", memo.structureLabel)
        put("durationMs", memo.durationMs)
        put("audioFileName", memo.audioFileName)
        put("audioData", memo.audioData)
    }

    private fun decodeMemoObject(obj: JSONObject, fallbackFolderId: String): VoiceMemoItem = VoiceMemoItem(
        id = obj.optString("id", UUID.randomUUID().toString()).ifBlank { UUID.randomUUID().toString() },
        trackId = obj.optString("trackId", "").take(128),
        folderId = obj.optString("folderId", fallbackFolderId).ifBlank { fallbackFolderId },
        name = obj.optString("name", "Voice Memo").ifBlank { "Voice Memo" }.take(80),
        structureLabel = obj.optString("structureLabel", "").take(40),
        durationMs = obj.optLong("durationMs", 0L).coerceIn(0L, 600_000L),
        audioFileName = obj.optString("audioFileName", "").take(200),
        audioData = obj.optString("audioData", "").take(700_000)
    )
}
