package com.example.data.local

import com.example.data.model.ProjectFolder
import com.example.data.model.SongReference
import com.example.data.model.TrackItem
import com.example.data.model.TrackStatus
import com.example.data.model.VersionHistoryEntry
import com.example.data.model.VersionTrackSnapshot
import com.example.data.model.VoiceMemoItem
import org.json.JSONArray
import org.json.JSONObject

sealed interface ImportedStudioPayload {
    data class FolderBundle(
        val folder: ProjectFolder,
        val tracks: List<TrackItem>,
        val memos: List<VoiceMemoItem>
    ) : ImportedStudioPayload

    data class VersionSnapshotBundle(
        val entry: VersionHistoryEntry
    ) : ImportedStudioPayload
}

object PortableBackupCodec {
    private const val FORMAT_FOLDER_EXPORT = "absolute_zero_folder_export"
    private const val FORMAT_VERSION_EXPORT = "absolute_zero_version_snapshot_export"

    fun encodeFolderExportJson(
        folder: ProjectFolder,
        tracks: List<TrackItem>,
        memos: List<VoiceMemoItem>,
        resolvedCoverData: String = folder.coverData,
        trackCoverDataById: Map<String, String> = emptyMap(),
        memoAudioDataById: Map<String, String> = emptyMap()
    ): String {
        val root = JSONObject().apply {
            put("format", FORMAT_FOLDER_EXPORT)
            put("version", 1)
            put("exportedAtMs", System.currentTimeMillis())
            put("folder", JSONObject().apply {
                put("id", folder.id)
                put("type", folder.type)
                put("name", folder.name)
                put("genre", folder.genre)
                put("mood", folder.mood)
                put("targetDate", folder.targetDate)
                put("notes", folder.notes)
                put("status", folder.status)
                put("coverData", resolvedCoverData)
                put("orderIndex", folder.orderIndex)
            })
            val tracksArr = JSONArray()
            tracks.sortedBy { it.orderIndex }.forEach { t ->
                tracksArr.put(JSONObject().apply {
                    put("id", t.id)
                    put("name", t.name)
                    put("genre", t.genre)
                    put("bpm", t.bpm)
                    put("mood", t.mood)
                    put("status", t.status)
                    put("lyrics", t.lyrics)
                    put("altLyrics", t.altLyrics)
                    put("notes", t.notes)
                    put("coverData", trackCoverDataById[t.id] ?: t.coverData)
                    put("orderIndex", t.orderIndex)
                    val refsArr = JSONArray()
                    t.references.forEach { ref ->
                        refsArr.put(JSONObject().apply {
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
                    put("references", refsArr)
                })
            }
            put("tracks", tracksArr)
            val memosArr = JSONArray()
            memos.forEach { m ->
                memosArr.put(JSONObject().apply {
                    put("id", m.id)
                    put("trackId", m.trackId)
                    put("name", m.name)
                    put("structureLabel", m.structureLabel)
                    put("durationMs", m.durationMs)
                    put("audioFileName", m.audioFileName)
                    put("audioData", memoAudioDataById[m.id] ?: m.audioData)
                })
            }
            put("memos", memosArr)
        }
        return root.toString(2)
    }

    fun encodeVersionSnapshotExportJson(
        entry: VersionHistoryEntry,
        resolvedFolderCoverData: String = entry.folderCoverData,
        resolvedTrackCoverData: String = entry.trackCoverData
    ): String {
        val root = JSONObject().apply {
            put("format", FORMAT_VERSION_EXPORT)
            put("version", 1)
            put("exportedAtMs", System.currentTimeMillis())
            put("entry", JSONObject().apply {
                put("id", entry.id)
                put("scopeType", entry.scopeType)
                put("folderId", entry.folderId)
                put("trackId", entry.trackId)
                put("label", entry.label)
                put("saveKind", entry.saveKind)
                put("authorDisplayName", entry.authorDisplayName)
                put("authorUsername", entry.authorUsername)
                put("folderType", entry.folderType)
                put("folderName", entry.folderName)
                put("folderGenre", entry.folderGenre)
                put("folderMood", entry.folderMood)
                put("folderTargetDate", entry.folderTargetDate)
                put("folderNotes", entry.folderNotes)
                put("folderStatus", entry.folderStatus)
                put("folderCoverData", resolvedFolderCoverData)
                put("trackName", entry.trackName)
                put("trackGenre", entry.trackGenre)
                put("trackBpm", entry.trackBpm)
                put("trackMood", entry.trackMood)
                put("trackStatus", entry.trackStatus)
                put("trackLyrics", entry.trackLyrics)
                put("trackNotes", entry.trackNotes)
                put("trackCoverData", resolvedTrackCoverData)
                val tracksArr = JSONArray()
                entry.tracks.forEach { s ->
                    tracksArr.put(JSONObject().apply {
                        put("trackId", s.trackId)
                        put("name", s.name)
                        put("genre", s.genre)
                        put("bpm", s.bpm)
                        put("mood", s.mood)
                        put("status", s.status)
                        put("lyrics", s.lyrics)
                        put("notes", s.notes)
                        put("coverData", s.coverData)
                        put("orderIndex", s.orderIndex)
                    })
                }
                put("tracks", tracksArr)
            })
        }
        return root.toString(2)
    }

    fun decodeImportedJson(rawJson: String): Result<ImportedStudioPayload> = runCatching {
        val root = JSONObject(rawJson.trim())
        when (root.optString("format", "")) {
            FORMAT_FOLDER_EXPORT -> {
                val fObj = root.getJSONObject("folder")
                val folder = ProjectFolder(
                    id = fObj.optString("id", ""),
                    type = fObj.optString("type", "album"),
                    name = fObj.optString("name", "Imported Folder").ifBlank { "Imported Folder" },
                    genre = fObj.optString("genre", ""),
                    mood = fObj.optString("mood", ""),
                    targetDate = fObj.optString("targetDate", ""),
                    notes = fObj.optString("notes", ""),
                    status = TrackStatus.fromLabel(fObj.optString("status", TrackStatus.IDEA.label)).label,
                    coverData = fObj.optString("coverData", ""),
                    orderIndex = fObj.optLong("orderIndex", 0L)
                )
                val tracksArr = root.optJSONArray("tracks") ?: JSONArray()
                val tracks = buildList {
                    for (i in 0 until tracksArr.length()) {
                        val tObj = tracksArr.optJSONObject(i) ?: continue
                        val refsArr = tObj.optJSONArray("references") ?: JSONArray()
                        val refs = buildList {
                            for (r in 0 until refsArr.length()) {
                                val rObj = refsArr.optJSONObject(r) ?: continue
                                add(
                                    SongReference(
                                        id = rObj.optString("id", ""),
                                        title = rObj.optString("title", ""),
                                        artist = rObj.optString("artist", ""),
                                        albumName = rObj.optString("albumName", ""),
                                        albumKey = rObj.optString("albumKey", ""),
                                        coverUrl = rObj.optString("coverUrl", ""),
                                        spotifyUrl = rObj.optString("spotifyUrl", ""),
                                        spotifyTrackId = rObj.optString("spotifyTrackId", ""),
                                        isAlbumVersion = rObj.optBoolean("isAlbumVersion", false)
                                    )
                                )
                            }
                        }
                        add(
                            TrackItem(
                                id = tObj.optString("id", ""),
                                name = tObj.optString("name", "Imported Track").ifBlank { "Imported Track" },
                                genre = tObj.optString("genre", ""),
                                bpm = tObj.optLong("bpm", 0L),
                                mood = tObj.optString("mood", ""),
                                status = TrackStatus.fromLabel(tObj.optString("status", TrackStatus.IDEA.label)).label,
                                lyrics = tObj.optString("lyrics", ""),
                                altLyrics = tObj.optString("altLyrics", ""),
                                notes = tObj.optString("notes", ""),
                                coverData = tObj.optString("coverData", ""),
                                orderIndex = tObj.optLong("orderIndex", i.toLong()),
                                references = refs
                            )
                        )
                    }
                }
                val memosArr = root.optJSONArray("memos") ?: JSONArray()
                val memos = buildList {
                    for (i in 0 until memosArr.length()) {
                        val mObj = memosArr.optJSONObject(i) ?: continue
                        add(
                            VoiceMemoItem(
                                id = mObj.optString("id", ""),
                                trackId = mObj.optString("trackId", ""),
                                name = mObj.optString("name", "Imported Memo").ifBlank { "Imported Memo" },
                                structureLabel = mObj.optString("structureLabel", ""),
                                durationMs = mObj.optLong("durationMs", 0L),
                                audioFileName = mObj.optString("audioFileName", ""),
                                audioData = mObj.optString("audioData", "")
                            )
                        )
                    }
                }
                ImportedStudioPayload.FolderBundle(folder = folder, tracks = tracks, memos = memos)
            }

            FORMAT_VERSION_EXPORT -> {
                val eObj = root.getJSONObject("entry")
                val tracksArr = eObj.optJSONArray("tracks") ?: JSONArray()
                val snapshots = buildList {
                    for (i in 0 until tracksArr.length()) {
                        val sObj = tracksArr.optJSONObject(i) ?: continue
                        add(
                            VersionTrackSnapshot(
                                trackId = sObj.optString("trackId", ""),
                                name = sObj.optString("name", "Untitled"),
                                genre = sObj.optString("genre", ""),
                                bpm = sObj.optLong("bpm", 0L),
                                mood = sObj.optString("mood", ""),
                                status = sObj.optString("status", TrackStatus.IDEA.label),
                                lyrics = sObj.optString("lyrics", ""),
                                notes = sObj.optString("notes", ""),
                                coverData = sObj.optString("coverData", ""),
                                orderIndex = sObj.optLong("orderIndex", i.toLong())
                            )
                        )
                    }
                }
                ImportedStudioPayload.VersionSnapshotBundle(
                    entry = VersionHistoryEntry(
                        id = eObj.optString("id", ""),
                        scopeType = eObj.optString("scopeType", "track"),
                        folderId = eObj.optString("folderId", ""),
                        trackId = eObj.optString("trackId", ""),
                        label = eObj.optString("label", "Imported Snapshot"),
                        saveKind = eObj.optString("saveKind", "manual"),
                        authorDisplayName = eObj.optString("authorDisplayName", "Imported"),
                        authorUsername = eObj.optString("authorUsername", ""),
                        folderType = eObj.optString("folderType", "album"),
                        folderName = eObj.optString("folderName", ""),
                        folderGenre = eObj.optString("folderGenre", ""),
                        folderMood = eObj.optString("folderMood", ""),
                        folderTargetDate = eObj.optString("folderTargetDate", ""),
                        folderNotes = eObj.optString("folderNotes", ""),
                        folderStatus = eObj.optString("folderStatus", TrackStatus.IDEA.label),
                        folderCoverData = eObj.optString("folderCoverData", ""),
                        trackName = eObj.optString("trackName", ""),
                        trackGenre = eObj.optString("trackGenre", ""),
                        trackBpm = eObj.optLong("trackBpm", 0L),
                        trackMood = eObj.optString("trackMood", ""),
                        trackStatus = eObj.optString("trackStatus", TrackStatus.IDEA.label),
                        trackLyrics = eObj.optString("trackLyrics", ""),
                        trackNotes = eObj.optString("trackNotes", ""),
                        trackCoverData = eObj.optString("trackCoverData", ""),
                        tracks = snapshots
                    )
                )
            }

            else -> throw IllegalArgumentException("Unrecognized Absolute Zero export file.")
        }
    }
}
