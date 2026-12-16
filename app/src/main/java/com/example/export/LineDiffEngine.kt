package com.example.export

import com.example.data.model.ProjectFolder
import com.example.data.model.ProjectType
import com.example.data.model.TrackItem
import com.example.data.model.VersionHistoryEntry

enum class DiffKind {
    CONTEXT,
    ADDED,
    REMOVED
}

data class DiffLine(
    val kind: DiffKind,
    val oldLineNumber: Int?,
    val newLineNumber: Int?,
    val text: String
)

data class MetadataDiffField(
    val label: String,
    val beforeValue: String,
    val afterValue: String
)

data class TrackDiffSection(
    val trackTitle: String,
    val subtitle: String,
    val metadataChanges: List<MetadataDiffField>,
    val lyricDiff: List<DiffLine>,
    val notesDiff: List<DiffLine>,
    val addedLinesCount: Int,
    val removedLinesCount: Int
)

data class VersionDiffSummary(
    val compareLabel: String,
    val metadataChanges: List<MetadataDiffField>,
    val sections: List<TrackDiffSection>,
    val totalAddedLines: Int,
    val totalRemovedLines: Int
) {
    fun hasAnyChanges(): Boolean =
        metadataChanges.isNotEmpty() || sections.any {
            it.metadataChanges.isNotEmpty() || it.addedLinesCount > 0 || it.removedLinesCount > 0
        }
}

object LineDiffEngine {

    /**
     * Computes a line-by-line diff from [oldText] (older/baseline) to [newText] (newer/target).
     */
    fun diffLines(oldText: String, newText: String): List<DiffLine> {
        val a = if (oldText.isEmpty()) emptyList() else oldText.replace("\r\n", "\n").split("\n")
        val b = if (newText.isEmpty()) emptyList() else newText.replace("\r\n", "\n").split("\n")
        val n = a.size
        val m = b.size
        if (n == 0 && m == 0) return emptyList()
        if (n == 0) {
            return b.mapIndexed { idx, line -> DiffLine(DiffKind.ADDED, null, idx + 1, line) }
        }
        if (m == 0) {
            return a.mapIndexed { idx, line -> DiffLine(DiffKind.REMOVED, idx + 1, null, line) }
        }

        // Fast trim of common prefix & suffix for efficiency
        var prefix = 0
        while (prefix < n && prefix < m && a[prefix] == b[prefix]) {
            prefix++
        }
        var suffix = 0
        while (suffix < (n - prefix) && suffix < (m - prefix) &&
            a[n - 1 - suffix] == b[m - 1 - suffix]
        ) {
            suffix++
        }

        val midA = a.subList(prefix, n - suffix)
        val midB = b.subList(prefix, m - suffix)
        val midResult = computeLcsDiff(midA, midB, prefix + 1, prefix + 1)

        val result = ArrayList<DiffLine>(n + m)
        for (i in 0 until prefix) {
            result.add(DiffLine(DiffKind.CONTEXT, i + 1, i + 1, a[i]))
        }
        result.addAll(midResult)
        for (s in 0 until suffix) {
            val oldIdx = n - suffix + s
            val newIdx = m - suffix + s
            result.add(DiffLine(DiffKind.CONTEXT, oldIdx + 1, newIdx + 1, a[oldIdx]))
        }
        return result
    }

    private fun computeLcsDiff(
        a: List<String>,
        b: List<String>,
        oldStartNum: Int,
        newStartNum: Int
    ): List<DiffLine> {
        val n = a.size
        val m = b.size
        if (n == 0 && m == 0) return emptyList()
        // Guard against huge quadratic DP on abnormally long pastes (> 1200 changed lines)
        if (n.toLong() * m.toLong() > 1_200_000L) {
            val out = ArrayList<DiffLine>(n + m)
            a.forEachIndexed { idx, line -> out.add(DiffLine(DiffKind.REMOVED, oldStartNum + idx, null, line)) }
            b.forEachIndexed { idx, line -> out.add(DiffLine(DiffKind.ADDED, null, newStartNum + idx, line)) }
            return out
        }

        val dp = Array(n + 1) { IntArray(m + 1) }
        for (i in n - 1 downTo 0) {
            for (j in m - 1 downTo 0) {
                dp[i][j] = if (a[i] == b[j]) {
                    1 + dp[i + 1][j + 1]
                } else {
                    maxOf(dp[i + 1][j], dp[i][j + 1])
                }
            }
        }

        val out = ArrayList<DiffLine>(n + m)
        var i = 0
        var j = 0
        while (i < n && j < m) {
            when {
                a[i] == b[j] -> {
                    out.add(DiffLine(DiffKind.CONTEXT, oldStartNum + i, newStartNum + j, a[i]))
                    i++
                    j++
                }
                dp[i + 1][j] >= dp[i][j + 1] -> {
                    out.add(DiffLine(DiffKind.REMOVED, oldStartNum + i, null, a[i]))
                    i++
                }
                else -> {
                    out.add(DiffLine(DiffKind.ADDED, null, newStartNum + j, b[j]))
                    j++
                }
            }
        }
        while (i < n) {
            out.add(DiffLine(DiffKind.REMOVED, oldStartNum + i, null, a[i]))
            i++
        }
        while (j < m) {
            out.add(DiffLine(DiffKind.ADDED, null, newStartNum + j, b[j]))
            j++
        }
        return out
    }

    /**
     * Compares an older [snapshot] (Before) against the live [currentTrack] (Current).
     */
    fun compareTrackSnapshotToLive(
        snapshot: VersionHistoryEntry,
        currentTrack: TrackItem
    ): VersionDiffSummary {
        val meta = buildTrackMetaDiff(
            beforeName = snapshot.trackName,
            afterName = currentTrack.name,
            beforeGenre = snapshot.trackGenre,
            afterGenre = currentTrack.genre,
            beforeBpm = snapshot.trackBpm,
            afterBpm = currentTrack.bpm,
            beforeMood = snapshot.trackMood,
            afterMood = currentTrack.mood,
            beforeStatus = snapshot.trackStatus,
            afterStatus = currentTrack.trackStatus().label
        )
        val lyricDiff = diffLines(snapshot.trackLyrics, currentTrack.lyrics)
        val notesDiff = diffLines(snapshot.trackNotes, currentTrack.notes)
        val added = lyricDiff.count { it.kind == DiffKind.ADDED } + notesDiff.count { it.kind == DiffKind.ADDED }
        val removed = lyricDiff.count { it.kind == DiffKind.REMOVED } + notesDiff.count { it.kind == DiffKind.REMOVED }
        val section = TrackDiffSection(
            trackTitle = currentTrack.name.ifBlank { snapshot.trackName.ifBlank { "Track" } },
            subtitle = "Snapshot -> Live Studio",
            metadataChanges = meta,
            lyricDiff = lyricDiff,
            notesDiff = notesDiff,
            addedLinesCount = added,
            removedLinesCount = removed
        )
        return VersionDiffSummary(
            compareLabel = "${snapshot.summaryTitle()} -> Live Track",
            metadataChanges = meta,
            sections = listOf(section),
            totalAddedLines = added,
            totalRemovedLines = removed
        )
    }

    /**
     * Compares two track snapshots ([olderSnapshot] -> [newerSnapshot]).
     */
    fun compareTwoTrackSnapshots(
        olderSnapshot: VersionHistoryEntry,
        newerSnapshot: VersionHistoryEntry
    ): VersionDiffSummary {
        val meta = buildTrackMetaDiff(
            beforeName = olderSnapshot.trackName,
            afterName = newerSnapshot.trackName,
            beforeGenre = olderSnapshot.trackGenre,
            afterGenre = newerSnapshot.trackGenre,
            beforeBpm = olderSnapshot.trackBpm,
            afterBpm = newerSnapshot.trackBpm,
            beforeMood = olderSnapshot.trackMood,
            afterMood = newerSnapshot.trackMood,
            beforeStatus = olderSnapshot.trackStatus,
            afterStatus = newerSnapshot.trackStatus
        )
        val lyricDiff = diffLines(olderSnapshot.trackLyrics, newerSnapshot.trackLyrics)
        val notesDiff = diffLines(olderSnapshot.trackNotes, newerSnapshot.trackNotes)
        val added = lyricDiff.count { it.kind == DiffKind.ADDED } + notesDiff.count { it.kind == DiffKind.ADDED }
        val removed = lyricDiff.count { it.kind == DiffKind.REMOVED } + notesDiff.count { it.kind == DiffKind.REMOVED }
        val section = TrackDiffSection(
            trackTitle = newerSnapshot.trackName.ifBlank { olderSnapshot.trackName.ifBlank { "Track" } },
            subtitle = "${olderSnapshot.summaryTitle()} -> ${newerSnapshot.summaryTitle()}",
            metadataChanges = meta,
            lyricDiff = lyricDiff,
            notesDiff = notesDiff,
            addedLinesCount = added,
            removedLinesCount = removed
        )
        return VersionDiffSummary(
            compareLabel = "${olderSnapshot.summaryTitle()} -> ${newerSnapshot.summaryTitle()}",
            metadataChanges = meta,
            sections = listOf(section),
            totalAddedLines = added,
            totalRemovedLines = removed
        )
    }

    /**
     * Compares a folder snapshot [snapshot] against live [currentFolder] + [currentTracks].
     */
    fun compareFolderSnapshotToLive(
        snapshot: VersionHistoryEntry,
        currentFolder: ProjectFolder,
        currentTracks: List<TrackItem>
    ): VersionDiffSummary {
        val folderMeta = mutableListOf<MetadataDiffField>()
        if (snapshot.folderName != currentFolder.name) {
            folderMeta.add(MetadataDiffField("Folder Name", snapshot.folderName.ifBlank { "Untitled" }, currentFolder.name.ifBlank { "Untitled" }))
        }
        val oldType = ProjectType.fromKey(snapshot.folderType).singularLabel
        val newType = currentFolder.projectType().singularLabel
        if (oldType != newType) {
            folderMeta.add(MetadataDiffField("Project Type", oldType, newType))
        }
        if (snapshot.folderGenre != currentFolder.genre) {
            folderMeta.add(MetadataDiffField("Genre", snapshot.folderGenre.ifBlank { "None" }, currentFolder.genre.ifBlank { "None" }))
        }
        if (snapshot.folderMood != currentFolder.mood) {
            folderMeta.add(MetadataDiffField("Mood", snapshot.folderMood.ifBlank { "None" }, currentFolder.mood.ifBlank { "None" }))
        }
        if (snapshot.folderStatus != currentFolder.trackStatus().label) {
            folderMeta.add(MetadataDiffField("Status", snapshot.folderStatus, currentFolder.trackStatus().label))
        }
        if (snapshot.folderTargetDate != currentFolder.targetDate) {
            folderMeta.add(MetadataDiffField("Target Date", snapshot.folderTargetDate.ifBlank { "None" }, currentFolder.targetDate.ifBlank { "None" }))
        }

        val oldOrder = snapshot.tracks.sortedBy { it.orderIndex }.joinToString(", ") { it.name.ifBlank { "Untitled" } }
        val newOrder = currentTracks.sortedBy { it.orderIndex }.joinToString(", ") { it.name.ifBlank { "Untitled" } }
        if (oldOrder != newOrder) {
            folderMeta.add(
                MetadataDiffField(
                    "Tracklist (${snapshot.tracks.size} -> ${currentTracks.size})",
                    oldOrder.ifBlank { "Empty" },
                    newOrder.ifBlank { "Empty" }
                )
            )
        }
        if (snapshot.folderNotes != currentFolder.notes) {
            folderMeta.add(
                MetadataDiffField(
                    "Project Notes",
                    snapshot.folderNotes.ifBlank { "Empty" }.take(80),
                    currentFolder.notes.ifBlank { "Empty" }.take(80)
                )
            )
        }

        val snapById = snapshot.tracks.associateBy { it.trackId }
        val liveById = currentTracks.associateBy { it.id }
        val allIds = (snapshot.tracks.map { it.trackId } + currentTracks.sortedBy { it.orderIndex }.map { it.id }).distinct()

        val sections = allIds.mapNotNull { tid ->
            val oldT = snapById[tid]
            val newT = liveById[tid]
            when {
                oldT != null && newT != null -> {
                    val tMeta = buildTrackMetaDiff(
                        oldT.name, newT.name,
                        oldT.genre, newT.genre,
                        oldT.bpm, newT.bpm,
                        oldT.mood, newT.mood,
                        oldT.status, newT.trackStatus().label
                    )
                    val lDiff = diffLines(oldT.lyrics, newT.lyrics)
                    val nDiff = diffLines(oldT.notes, newT.notes)
                    val added = lDiff.count { it.kind == DiffKind.ADDED } + nDiff.count { it.kind == DiffKind.ADDED }
                    val removed = lDiff.count { it.kind == DiffKind.REMOVED } + nDiff.count { it.kind == DiffKind.REMOVED }
                    if (tMeta.isEmpty() && added == 0 && removed == 0) null else {
                        TrackDiffSection(
                            trackTitle = newT.name.ifBlank { oldT.name },
                            subtitle = "Modified track",
                            metadataChanges = tMeta,
                            lyricDiff = lDiff,
                            notesDiff = nDiff,
                            addedLinesCount = added,
                            removedLinesCount = removed
                        )
                    }
                }
                oldT == null && newT != null -> {
                    val lDiff = diffLines("", newT.lyrics)
                    val added = lDiff.count { it.kind == DiffKind.ADDED }.coerceAtLeast(1)
                    TrackDiffSection(
                        trackTitle = newT.name.ifBlank { "Untitled" },
                        subtitle = "Added since snapshot",
                        metadataChanges = listOf(MetadataDiffField("Track", "Not in snapshot", "Present in live folder")),
                        lyricDiff = lDiff,
                        notesDiff = emptyList(),
                        addedLinesCount = added,
                        removedLinesCount = 0
                    )
                }
                oldT != null && newT == null -> {
                    val lDiff = diffLines(oldT.lyrics, "")
                    val removed = lDiff.count { it.kind == DiffKind.REMOVED }.coerceAtLeast(1)
                    TrackDiffSection(
                        trackTitle = oldT.name.ifBlank { "Untitled" },
                        subtitle = "Removed since snapshot",
                        metadataChanges = listOf(MetadataDiffField("Track", "Present in snapshot", "Removed from live folder")),
                        lyricDiff = lDiff,
                        notesDiff = emptyList(),
                        addedLinesCount = 0,
                        removedLinesCount = removed
                    )
                }
                else -> null
            }
        }

        return VersionDiffSummary(
            compareLabel = "${snapshot.summaryTitle()} -> Live Project",
            metadataChanges = folderMeta,
            sections = sections,
            totalAddedLines = sections.sumOf { it.addedLinesCount },
            totalRemovedLines = sections.sumOf { it.removedLinesCount }
        )
    }

    private fun buildTrackMetaDiff(
        beforeName: String,
        afterName: String,
        beforeGenre: String,
        afterGenre: String,
        beforeBpm: Long,
        afterBpm: Long,
        beforeMood: String,
        afterMood: String,
        beforeStatus: String,
        afterStatus: String
    ): List<MetadataDiffField> {
        val list = mutableListOf<MetadataDiffField>()
        if (beforeName != afterName) {
            list.add(MetadataDiffField("Title", beforeName.ifBlank { "Untitled" }, afterName.ifBlank { "Untitled" }))
        }
        if (beforeStatus != afterStatus) {
            list.add(MetadataDiffField("Status", beforeStatus.ifBlank { "Idea" }, afterStatus.ifBlank { "Idea" }))
        }
        if (beforeBpm != afterBpm) {
            list.add(
                MetadataDiffField(
                    "BPM",
                    if (beforeBpm > 0) "$beforeBpm BPM" else "Unset",
                    if (afterBpm > 0) "$afterBpm BPM" else "Unset"
                )
            )
        }
        if (beforeGenre != afterGenre) {
            list.add(MetadataDiffField("Genre", beforeGenre.ifBlank { "None" }, afterGenre.ifBlank { "None" }))
        }
        if (beforeMood != afterMood) {
            list.add(MetadataDiffField("Mood", beforeMood.ifBlank { "None" }, afterMood.ifBlank { "None" }))
        }
        return list
    }
}
