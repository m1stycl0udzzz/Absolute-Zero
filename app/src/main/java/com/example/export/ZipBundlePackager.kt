package com.example.export

import android.content.Context
import android.graphics.Bitmap
import com.example.audio.Mp3AudioConverter
import com.example.data.local.LocalMediaStore
import com.example.data.model.ProjectFolder
import com.example.data.model.SetlistItem
import com.example.data.model.SetlistTrackEntry
import com.example.data.model.TrackItem
import com.example.data.model.VoiceMemoItem
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.BufferedOutputStream
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.util.Locale
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

object ZipBundlePackager {

    suspend fun exportProjectPackZip(
        context: Context,
        folder: ProjectFolder,
        tracks: List<TrackItem>,
        memosByTrackId: Map<String, List<VoiceMemoItem>>,
        localMediaStore: LocalMediaStore,
        ownerHandle: String,
        folderCoverBitmap: Bitmap?,
        trackCoversById: Map<String, Bitmap>,
        accentPrimaryArgb: Int,
        accentSecondaryArgb: Int,
        outFile: File
    ): Result<File> = withContext(Dispatchers.IO) {
        val bookletTemp = ExportShareHelper.createTempExportFile(
            context = context,
            fileName = "${ExportShareHelper.sanitizeFileName(folder.name, "Project")}_Booklet.pdf",
            subdir = "exports"
        )
        try {
            PdfExportEngine.generateFolderBookletPdf(
                context = context,
                folder = folder,
                tracks = tracks,
                options = ExportCustomizationOptions(includeRhymeAndSyllables = false),
                ownerHandle = ownerHandle,
                folderCoverBitmap = folderCoverBitmap,
                trackCoversById = trackCoversById,
                accentPrimaryArgb = accentPrimaryArgb,
                accentSecondaryArgb = accentSecondaryArgb,
                outFile = bookletTemp
            )

            outFile.parentFile?.mkdirs()
            val seenPaths = HashSet<String>()

            ZipOutputStream(BufferedOutputStream(FileOutputStream(outFile))).use { zos ->
                fun writeBytesEntry(path: String, bytes: ByteArray) {
                    val uniquePath = makeUniqueEntryPath(path, seenPaths)
                    zos.putNextEntry(ZipEntry(uniquePath))
                    zos.write(bytes)
                    zos.closeEntry()
                }

                fun writeFileEntry(path: String, file: File) {
                    if (!file.exists()) return
                    val uniquePath = makeUniqueEntryPath(path, seenPaths)
                    zos.putNextEntry(ZipEntry(uniquePath))
                    FileInputStream(file).use { input -> input.copyTo(zos, 16 * 1024) }
                    zos.closeEntry()
                }

                // 1. Folder cover artwork
                folderCoverBitmap?.let { bmp ->
                    val baos = ByteArrayOutputStream()
                    bmp.compress(Bitmap.CompressFormat.JPEG, 92, baos)
                    writeBytesEntry("cover.jpg", baos.toByteArray())
                }

                // 2. Folder PDF Booklet
                if (bookletTemp.exists()) {
                    writeFileEntry(bookletTemp.name, bookletTemp)
                }

                // 3. Project overview & notes
                val infoText = buildString {
                    appendLine("${folder.name.ifBlank { "Untitled Project" }} (${folder.projectType().singularLabel})")
                    if (ownerHandle.isNotBlank()) appendLine("Creator: @${ownerHandle.removePrefix("@")}")
                    appendLine("Status: ${folder.trackStatus().label}")
                    if (folder.genre.isNotBlank()) appendLine("Genre: ${folder.genre}")
                    if (folder.mood.isNotBlank()) appendLine("Mood: ${folder.mood}")
                    if (folder.targetDate.isNotBlank()) appendLine("Target Date: ${folder.targetDate}")
                    if (folder.notes.isNotBlank()) {
                        appendLine()
                        appendLine("Notes:")
                        appendLine(folder.notes)
                    }
                }
                writeBytesEntry("project_notes.txt", infoText.toByteArray(Charsets.UTF_8))

                // 4. Per-track subfolders
                tracks.forEachIndexed { idx, track ->
                    val safeTrack = ExportShareHelper.sanitizeFileName(track.name, "Untitled")
                    val dirPrefix = String.format(Locale.US, "%02d - %s", idx + 1, safeTrack)

                    val lyricDoc = buildString {
                        appendLine(track.name.ifBlank { "Untitled" })
                        val meta = buildList {
                            if (track.bpm in 20L..300L) add("${track.bpm} BPM")
                            if (track.genre.isNotBlank()) add(track.genre)
                            if (track.mood.isNotBlank()) add(track.mood)
                            add(track.trackStatus().label)
                        }
                        appendLine(meta.joinToString(" · "))
                        appendLine("=".repeat(40))
                        appendLine()
                        appendLine(track.lyrics.ifBlank { "(No lyrics yet)" })
                    }
                    writeBytesEntry("$dirPrefix/lyrics.txt", lyricDoc.toByteArray(Charsets.UTF_8))

                    if (track.notes.isNotBlank()) {
                        writeBytesEntry("$dirPrefix/notes.txt", track.notes.toByteArray(Charsets.UTF_8))
                    }
                    trackCoversById[track.id]?.let { tBmp ->
                        val baos = ByteArrayOutputStream()
                        tBmp.compress(Bitmap.CompressFormat.JPEG, 90, baos)
                        writeBytesEntry("$dirPrefix/cover.jpg", baos.toByteArray())
                    }

                    val trackMemos = memosByTrackId[track.id].orEmpty()
                    trackMemos.forEach { memo ->
                        val playable = localMediaStore.resolvePlayableMemoFile(memo.id, memo.audioFileName, memo.audioData)
                        if (playable != null && playable.exists()) {
                            val safeMemo = ExportShareHelper.sanitizeFileName(memo.name, "voice_memo")
                            val mp3Out = ByteArrayOutputStream()
                            val mp3Res = Mp3AudioConverter.exportFileAsMp3(playable, mp3Out)
                            if (mp3Res.isSuccess && mp3Out.size() > 0) {
                                writeBytesEntry("$dirPrefix/$safeMemo.mp3", mp3Out.toByteArray())
                            } else {
                                writeFileEntry("$dirPrefix/$safeMemo.m4a", playable)
                            }
                        }
                    }
                }
            }

            Result.success(outFile)
        } catch (e: Exception) {
            Result.failure(e)
        } finally {
            runCatching { bookletTemp.delete() }
        }
    }

    suspend fun exportSetlistPackZip(
        context: Context,
        setlist: SetlistItem,
        orderedEntries: List<SetlistTrackEntry>,
        tracksById: Map<String, TrackItem>,
        foldersById: Map<String, ProjectFolder>,
        ownerHandle: String,
        heroCoverBitmap: Bitmap?,
        trackCoversById: Map<String, Bitmap>,
        accentPrimaryArgb: Int,
        accentSecondaryArgb: Int,
        outFile: File
    ): Result<File> = withContext(Dispatchers.IO) {
        val safeSetlist = ExportShareHelper.sanitizeFileName(setlist.title, "Setlist")
        val bookletTemp = ExportShareHelper.createTempExportFile(
            context = context,
            fileName = "${safeSetlist}_Booklet.pdf",
            subdir = "exports"
        )
        try {
            PdfExportEngine.generateSetlistPdf(
                context = context,
                setlist = setlist,
                orderedEntries = orderedEntries,
                tracksById = tracksById,
                foldersById = foldersById,
                options = ExportCustomizationOptions(includeRhymeAndSyllables = false),
                ownerHandle = ownerHandle,
                heroCoverBitmap = heroCoverBitmap,
                trackCoversById = trackCoversById,
                accentPrimaryArgb = accentPrimaryArgb,
                accentSecondaryArgb = accentSecondaryArgb,
                outFile = bookletTemp
            )

            outFile.parentFile?.mkdirs()
            val seenPaths = HashSet<String>()

            ZipOutputStream(BufferedOutputStream(FileOutputStream(outFile))).use { zos ->
                fun writeBytesEntry(path: String, bytes: ByteArray) {
                    val uniquePath = makeUniqueEntryPath(path, seenPaths)
                    zos.putNextEntry(ZipEntry(uniquePath))
                    zos.write(bytes)
                    zos.closeEntry()
                }

                fun writeFileEntry(path: String, file: File) {
                    if (!file.exists()) return
                    val uniquePath = makeUniqueEntryPath(path, seenPaths)
                    zos.putNextEntry(ZipEntry(uniquePath))
                    FileInputStream(file).use { input -> input.copyTo(zos, 16 * 1024) }
                    zos.closeEntry()
                }

                heroCoverBitmap?.let { bmp ->
                    val baos = ByteArrayOutputStream()
                    bmp.compress(Bitmap.CompressFormat.JPEG, 92, baos)
                    writeBytesEntry("cover.jpg", baos.toByteArray())
                }

                if (bookletTemp.exists()) {
                    writeFileEntry(bookletTemp.name, bookletTemp)
                }

                val summaryText = buildString {
                    appendLine(setlist.title.ifBlank { "Untitled Setlist" })
                    if (ownerHandle.isNotBlank()) appendLine("Artist: @${ownerHandle.removePrefix("@")}")
                    if (setlist.venueOrDate.isNotBlank()) appendLine("Venue / Date: ${setlist.venueOrDate}")
                    appendLine("Order: ${setlist.sortModeEnum().label}")
                    if (setlist.notes.isNotBlank()) {
                        appendLine()
                        appendLine("Notes:")
                        appendLine(setlist.notes.trim())
                    }
                    appendLine()
                    appendLine("Running Order (${orderedEntries.size}):")
                    orderedEntries.forEachIndexed { idx, entry ->
                        val parts = buildList {
                            if (entry.folderName.isNotBlank()) add(entry.folderName)
                            if (entry.bpm in 20L..300L) add("${entry.bpm} BPM")
                            if (entry.genre.isNotBlank()) add(entry.genre)
                        }
                        val suffix = if (parts.isNotEmpty()) " — ${parts.joinToString(" · ")}" else ""
                        appendLine(String.format(Locale.US, "%02d. %s%s", idx + 1, entry.trackName, suffix))
                    }
                }
                writeBytesEntry("setlist.txt", summaryText.toByteArray(Charsets.UTF_8))

                orderedEntries.forEachIndexed { idx, entry ->
                    val track = tracksById[entry.trackId]
                    val safeTrack = ExportShareHelper.sanitizeFileName(entry.trackName, "Untitled")
                    val dirPrefix = String.format(Locale.US, "%02d - %s", idx + 1, safeTrack)
                    if (track != null) {
                        val lyricDoc = buildString {
                            appendLine(track.name.ifBlank { entry.trackName })
                            val meta = buildList {
                                val folderTitle = foldersById[track.folderId]?.name?.ifBlank { entry.folderName } ?: entry.folderName
                                if (folderTitle.isNotBlank()) add(folderTitle)
                                if (track.bpm in 20L..300L) add("${track.bpm} BPM")
                                if (track.genre.isNotBlank()) add(track.genre)
                                if (track.mood.isNotBlank()) add(track.mood)
                            }
                            if (meta.isNotEmpty()) appendLine(meta.joinToString(" · "))
                            appendLine("=".repeat(40))
                            appendLine()
                            appendLine(track.lyrics.ifBlank { "(No lyrics yet)" })
                        }
                        writeBytesEntry("$dirPrefix/lyrics.txt", lyricDoc.toByteArray(Charsets.UTF_8))
                        if (track.notes.isNotBlank()) {
                            writeBytesEntry("$dirPrefix/notes.txt", track.notes.toByteArray(Charsets.UTF_8))
                        }
                    }
                    trackCoversById[entry.trackId]?.let { bmp ->
                        val baos = ByteArrayOutputStream()
                        bmp.compress(Bitmap.CompressFormat.JPEG, 90, baos)
                        writeBytesEntry("$dirPrefix/cover.jpg", baos.toByteArray())
                    }
                }
            }
            Result.success(outFile)
        } catch (e: Exception) {
            Result.failure(e)
        } finally {
            runCatching { bookletTemp.delete() }
        }
    }

    private fun makeUniqueEntryPath(desired: String, seen: MutableSet<String>): String {
        if (seen.add(desired)) return desired
        val dot = desired.lastIndexOf('.')
        val base = if (dot > 0) desired.substring(0, dot) else desired
        val ext = if (dot > 0) desired.substring(dot) else ""
        var counter = 2
        while (true) {
            val candidate = "${base}_$counter$ext"
            if (seen.add(candidate)) return candidate
            counter++
        }
    }
}
