package com.example.ui.components

import android.graphics.Bitmap
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.QueueMusic
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.ArrowDownward
import androidx.compose.material.icons.rounded.ArrowUpward
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Description
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.FolderZip
import androidx.compose.material.icons.rounded.Image
import androidx.compose.material.icons.rounded.IosShare
import androidx.compose.material.icons.rounded.PictureAsPdf
import androidx.compose.material.icons.rounded.RadioButtonUnchecked
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.ModalBottomSheetProperties
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.DialogProperties
import com.example.data.model.ProjectFolder
import com.example.data.model.SetlistItem
import com.example.data.model.SetlistTrackEntry
import com.example.data.model.SortMode
import com.example.data.model.TrackItem
import com.example.data.model.TrackStatus
import com.example.export.ExportShareHelper
import com.example.export.PdfExportEngine
import com.example.export.ZipBundlePackager
import com.example.ui.theme.LocalStudioTheme
import com.example.ui.viewmodel.StudioViewModel
import kotlinx.coroutines.launch
import java.io.File

private fun resolveSetlistTrackCover(
    track: TrackItem?,
    fallbackFolderId: String,
    foldersById: Map<String, ProjectFolder>
): Pair<String, String> {
    val parent = foldersById[track?.folderId?.ifBlank { fallbackFolderId } ?: fallbackFolderId]
    val fileName = track?.coverFileName?.takeIf { it.isNotBlank() } ?: parent?.coverFileName.orEmpty()
    val data = when {
        track != null && track.coverData.isNotBlank() -> track.coverData
        track != null && track.coverFileName.isNotBlank() -> ""
        else -> parent?.coverData.orEmpty()
    }
    return fileName to data
}

private fun formatSetlistPlainText(
    setlist: SetlistItem,
    ordered: List<SetlistTrackEntry>,
    artistHandle: String = ""
): String = buildString {
    appendLine(setlist.title.ifBlank { "Untitled Setlist" })
    val subMeta = listOfNotNull(
        artistHandle.takeIf { it.isNotBlank() }?.let { "@${it.removePrefix("@")}" },
        setlist.venueOrDate.takeIf { it.isNotBlank() }
    ).joinToString(" · ")
    if (subMeta.isNotBlank()) appendLine(subMeta)
    if (setlist.notes.isNotBlank()) {
        appendLine(setlist.notes.trim())
    }
    if (ordered.isNotEmpty()) {
        appendLine()
        ordered.forEachIndexed { idx, entry ->
            val details = listOfNotNull(
                entry.folderName.takeIf { it.isNotBlank() },
                entry.bpm.takeIf { it in 20L..300L }?.let { "$it BPM" },
                entry.genre.takeIf { it.isNotBlank() }
            ).joinToString(" · ")
            val suffix = if (details.isNotBlank()) " ($details)" else ""
            appendLine("${idx + 1}. ${entry.trackName}$suffix")
        }
    }
}.trim()

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SetlistBuilderSheet(
    setlists: List<SetlistItem>,
    allTracks: List<TrackItem>,
    allFolders: List<ProjectFolder>,
    artistHandle: String = "",
    resolveCoverFile: (String) -> File? = { null },
    loadCoverBitmap: (suspend (coverFileName: String, coverData: String) -> Bitmap?)? = null,
    onSaveSetlist: (SetlistItem) -> Unit,
    onDeleteSetlist: (String) -> Unit,
    onOpenTrack: ((trackOwnerId: String, trackId: String) -> Unit)? = null,
    onDismiss: () -> Unit
) {
    val studioTheme = LocalStudioTheme.current
    val clipboard = LocalClipboardManager.current
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val sheetImeGuard = rememberWindowImeGuard()

    val tracksById = remember(allTracks) { allTracks.associateBy { it.id } }
    val foldersById = remember(allFolders) { allFolders.associateBy { it.id } }
    val finishedTracks = remember(allTracks) {
        allTracks.filter { it.trackStatus() == TrackStatus.FINISHED }
    }

    var editingSetlist by remember { mutableStateOf<SetlistItem?>(null) }
    var isCreatingNew by remember { mutableStateOf(false) }
    var pendingDelete by remember { mutableStateOf<SetlistItem?>(null) }
    var expandedSetlistId by remember(setlists) { mutableStateOf(setlists.firstOrNull()?.id.orEmpty()) }
    var exportMenuSetlistId by remember { mutableStateOf<String?>(null) }
    var exportingPdfSetlist by remember { mutableStateOf<SetlistItem?>(null) }
    var exportingCardSetlist by remember { mutableStateOf<SetlistItem?>(null) }
    var pendingZipSetlist by remember { mutableStateOf<SetlistItem?>(null) }
    var pendingTxtSetlist by remember { mutableStateOf<SetlistItem?>(null) }
    var exportingZip by remember { mutableStateOf(false) }

    val primaryArgb = studioTheme.primaryColor.toArgb()
    val secondaryArgb = studioTheme.secondaryColor.toArgb()

    suspend fun loadCoversForEntries(entries: List<SetlistTrackEntry>): Map<String, Bitmap> {
        val loader = loadCoverBitmap ?: return emptyMap()
        val result = LinkedHashMap<String, Bitmap>()
        val cacheBySource = HashMap<Pair<String, String>, Bitmap?>()
        for (entry in entries) {
            val pair = resolveSetlistTrackCover(tracksById[entry.trackId], entry.folderId, foldersById)
            if (pair.first.isBlank() && pair.second.isBlank()) continue
            val bmp = if (cacheBySource.containsKey(pair)) {
                cacheBySource[pair]
            } else {
                loader(pair.first, pair.second).also { cacheBySource[pair] = it }
            }
            if (bmp != null) {
                result[entry.trackId] = bmp
            }
        }
        return result
    }

    val saveZipLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/zip")
    ) { uri ->
        val target = pendingZipSetlist
        pendingZipSetlist = null
        if (uri != null && target != null) {
            val ordered = target.orderedTracks()
            exportingZip = true
            scope.launch {
                val safeName = ExportShareHelper.sanitizeFileName(target.title, "Setlist")
                val tempZip = ExportShareHelper.createTempExportFile(context, "${safeName}_Pack.zip")
                val trackCovers = loadCoversForEntries(ordered)
                val heroCover = ordered.firstNotNullOfOrNull { trackCovers[it.trackId] }
                val zipRes = ZipBundlePackager.exportSetlistPackZip(
                    context = context,
                    setlist = target,
                    orderedEntries = ordered,
                    tracksById = tracksById,
                    foldersById = foldersById,
                    ownerHandle = artistHandle,
                    heroCoverBitmap = heroCover,
                    trackCoversById = trackCovers,
                    accentPrimaryArgb = primaryArgb,
                    accentSecondaryArgb = secondaryArgb,
                    outFile = tempZip
                )
                val finalOk = zipRes.fold(
                    onSuccess = { file ->
                        val copied = ExportShareHelper.copyFileToContentUri(context, file, uri)
                        runCatching { file.delete() }
                        copied
                    },
                    onFailure = { Result.failure(it) }
                )
                exportingZip = false
                Toast.makeText(
                    context,
                    if (finalOk.isSuccess) "Setlist pack exported (.zip)" else (finalOk.exceptionOrNull()?.localizedMessage ?: "Failed to export setlist pack"),
                    Toast.LENGTH_SHORT
                ).show()
            }
        }
    }

    val saveTxtLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("text/plain")
    ) { uri ->
        val target = pendingTxtSetlist
        pendingTxtSetlist = null
        if (uri != null && target != null) {
            scope.launch {
                val text = formatSetlistPlainText(target, target.orderedTracks(), artistHandle)
                val res = runCatching {
                    context.contentResolver.openOutputStream(uri)?.use { out ->
                        out.write(text.toByteArray(Charsets.UTF_8))
                        out.flush()
                    } ?: error("Unable to open file for writing.")
                }
                Toast.makeText(
                    context,
                    if (res.isSuccess) "Setlist saved as text" else (res.exceptionOrNull()?.localizedMessage ?: "Failed to save text file"),
                    Toast.LENGTH_SHORT
                ).show()
            }
        }
    }

    exportingPdfSetlist?.let { target ->
        val ordered = remember(target) { target.orderedTracks() }
        val hasRefs = remember(ordered, tracksById) {
            ordered.any { tracksById[it.trackId]?.references?.isNotEmpty() == true }
        }
        PdfPreviewSheet(
            title = "Export Setlist PDF",
            subtitle = "${target.title.ifBlank { "Untitled Setlist" }} · ${ordered.size} song${if (ordered.size == 1) "" else "s"}",
            suggestedFileName = "${ExportShareHelper.sanitizeFileName(target.title, "Setlist")}_Setlist.pdf",
            exportScope = PdfExportScope.SETLIST,
            hasReferences = hasRefs,
            onGeneratePdf = { exportOptions, outFile ->
                val trackCovers = loadCoversForEntries(ordered)
                val heroCover = ordered.firstNotNullOfOrNull { trackCovers[it.trackId] }
                PdfExportEngine.generateSetlistPdf(
                    context = context,
                    setlist = target,
                    orderedEntries = ordered,
                    tracksById = tracksById,
                    foldersById = foldersById,
                    options = exportOptions,
                    ownerHandle = artistHandle,
                    heroCoverBitmap = heroCover,
                    trackCoversById = trackCovers,
                    accentPrimaryArgb = primaryArgb,
                    accentSecondaryArgb = secondaryArgb,
                    outFile = outFile
                )
            },
            onDismiss = { exportingPdfSetlist = null }
        )
    }

    exportingCardSetlist?.let { target ->
        val ordered = remember(target) { target.orderedTracks() }
        SetlistCardCreatorDialog(
            setlist = target,
            orderedEntries = ordered,
            artistHandle = artistHandle,
            loadTrackCovers = { loadCoversForEntries(ordered) },
            onDismiss = { exportingCardSetlist = null }
        )
    }

    if (isCreatingNew || editingSetlist != null) {
        SetlistEditorDialog(
            initial = editingSetlist,
            finishedTracks = finishedTracks,
            tracksById = tracksById,
            foldersById = foldersById,
            resolveCoverFile = resolveCoverFile,
            onSave = { updated ->
                onSaveSetlist(updated)
                isCreatingNew = false
                editingSetlist = null
            },
            onDismiss = {
                isCreatingNew = false
                editingSetlist = null
            }
        )
    }

    pendingDelete?.let { target ->
        ConfirmDeleteDialog(
            title = "Delete Setlist?",
            message = "Delete “${target.title.ifBlank { "Setlist" }}”? Your songs and folders will stay untouched.",
            onConfirm = {
                onDeleteSetlist(target.id)
                pendingDelete = null
            },
            onDismiss = { pendingDelete = null }
        )
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        properties = ModalBottomSheetProperties(shouldDismissOnBackPress = !sheetImeGuard.shouldBlockBackDismiss),
        shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
        containerColor = studioTheme.cardColor
    ) {
        WindowImeGuardEffect(sheetImeGuard)
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .imePadding()
                .padding(horizontal = 18.dp)
                .padding(bottom = 26.dp)
                .testTag("setlist_builder_sheet"),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                AccentGradientIcon(
                    imageVector = Icons.AutoMirrored.Rounded.QueueMusic,
                    contentDescription = null,
                    modifier = Modifier.size(22.dp)
                )
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Live Setlist Builder",
                        style = MaterialTheme.typography.titleLarge
                    )
                    Text(
                        text = "${finishedTracks.size} finished song${if (finishedTracks.size == 1) "" else "s"} ready for shows",
                        style = MaterialTheme.typography.labelMedium,
                        color = studioTheme.mutedColor
                    )
                }
                AccentFilledButton(
                    onClick = { isCreatingNew = true },
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .testTag("create_setlist_button")
                ) {
                    Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("New Setlist")
                }
            }

            if (setlists.isEmpty()) {
                Surface(
                    shape = RoundedCornerShape(18.dp),
                    color = studioTheme.bgColor,
                    border = BorderStroke(1.dp, studioTheme.softCardBorder),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(20.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Text(
                            text = "No concert or open-mic setlists yet",
                            style = MaterialTheme.typography.titleSmall
                        )
                        Text(
                            text = "Arrange finished tracks across any folder, pick a sort order, and keep an auto-numbered running order for live shows.",
                            style = MaterialTheme.typography.bodySmall,
                            color = studioTheme.mutedColor
                        )
                    }
                }
            } else {
                LazyColumn(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 140.dp, max = 440.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    itemsIndexed(setlists, key = { _, s -> s.id }) { _, setlist ->
                        val ordered = remember(setlist) { setlist.orderedTracks() }
                        val isExpanded = expandedSetlistId == setlist.id || setlists.size == 1
                        Surface(
                            shape = RoundedCornerShape(20.dp),
                            color = studioTheme.bgColor,
                            border = BorderStroke(1.dp, studioTheme.softCardBorder),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("setlist_card_${setlist.id}")
                        ) {
                            Column(
                                modifier = Modifier.padding(14.dp),
                                verticalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clickable {
                                            expandedSetlistId = if (isExpanded) "" else setlist.id
                                        },
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    val leadCover = ordered.firstNotNullOfOrNull { entry ->
                                        val pair = resolveSetlistTrackCover(tracksById[entry.trackId], entry.folderId, foldersById)
                                        pair.takeIf { it.first.isNotBlank() || it.second.isNotBlank() }
                                    }
                                    CoverArtBox(
                                        coverFile = leadCover?.first?.takeIf { it.isNotBlank() }?.let(resolveCoverFile),
                                        coverData = leadCover?.second.orEmpty(),
                                        size = 42.dp,
                                        cornerRadius = 3.5.dp
                                    )
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = setlist.title.ifBlank { "Untitled Setlist" },
                                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        val metaLine = listOfNotNull(
                                            setlist.venueOrDate.takeIf { it.isNotBlank() },
                                            "${ordered.size} track${if (ordered.size == 1) "" else "s"}",
                                            setlist.sortModeEnum().label
                                        ).joinToString(" · ")
                                        Text(
                                            text = metaLine,
                                            style = MaterialTheme.typography.labelSmall,
                                            color = studioTheme.mutedColor,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                    IconButton(
                                        onClick = { editingSetlist = setlist },
                                        modifier = Modifier.minimumInteractiveComponentSize()
                                    ) {
                                        Icon(
                                            imageVector = Icons.Rounded.Edit,
                                            contentDescription = "Edit setlist",
                                            tint = studioTheme.primaryColor,
                                            modifier = Modifier.size(18.dp)
                                        )
                                    }
                                    IconButton(
                                        onClick = { pendingDelete = setlist },
                                        modifier = Modifier.minimumInteractiveComponentSize()
                                    ) {
                                        Icon(
                                            imageVector = Icons.Rounded.DeleteOutline,
                                            contentDescription = "Delete setlist",
                                            tint = studioTheme.mutedColor,
                                            modifier = Modifier.size(18.dp)
                                        )
                                    }
                                }

                                if (isExpanded) {
                                    if (setlist.notes.isNotBlank()) {
                                        Text(
                                            text = setlist.notes,
                                            style = MaterialTheme.typography.bodySmall,
                                            color = studioTheme.mutedColor
                                        )
                                    }
                                    if (ordered.isEmpty()) {
                                        Text(
                                            text = "No songs added to this setlist yet.",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = studioTheme.mutedColor
                                        )
                                    } else {
                                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                            ordered.forEachIndexed { idx, entry ->
                                                val matchedTrack = tracksById[entry.trackId]
                                                val (coverFileName, coverData) = resolveSetlistTrackCover(
                                                    track = matchedTrack,
                                                    fallbackFolderId = entry.folderId,
                                                    foldersById = foldersById
                                                )
                                                Surface(
                                                    onClick = {
                                                        if (matchedTrack != null && onOpenTrack != null) {
                                                            onDismiss()
                                                            onOpenTrack(matchedTrack.userId, matchedTrack.id)
                                                        }
                                                    },
                                                    enabled = matchedTrack != null && onOpenTrack != null,
                                                    shape = RoundedCornerShape(14.dp),
                                                    color = studioTheme.cardColor,
                                                    border = BorderStroke(1.dp, studioTheme.softCardBorder),
                                                    modifier = Modifier.fillMaxWidth()
                                                ) {
                                                    Row(
                                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                                                        verticalAlignment = Alignment.CenterVertically,
                                                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                                                    ) {
                                                        val entryNum = idx + 1
                                                        Surface(
                                                            shape = RoundedCornerShape(999.dp),
                                                            color = studioTheme.softTintColor,
                                                            modifier = Modifier.width(30.dp)
                                                        ) {
                                                            Box(
                                                                modifier = Modifier.padding(vertical = 4.dp),
                                                                contentAlignment = Alignment.Center
                                                            ) {
                                                                AccentGradientText(
                                                                    text = formatVerticalTrackNumber(entryNum, includeDot = false),
                                                                    style = MaterialTheme.typography.labelMedium.copy(
                                                                        fontSize = if (entryNum >= 10) 10.sp else 12.sp,
                                                                        lineHeight = if (entryNum >= 10) 10.sp else 14.sp,
                                                                        platformStyle = androidx.compose.ui.text.PlatformTextStyle(includeFontPadding = false)
                                                                    ),
                                                                    fontWeight = FontWeight.Bold,
                                                                    textAlign = TextAlign.Center
                                                                )
                                                            }
                                                        }
                                                        CoverArtBox(
                                                            coverFile = coverFileName.takeIf { it.isNotBlank() }?.let(resolveCoverFile),
                                                            coverData = coverData,
                                                            size = 38.dp,
                                                            cornerRadius = 3.5.dp
                                                        )
                                                        Column(modifier = Modifier.weight(1f)) {
                                                            Text(
                                                                text = entry.trackName,
                                                                style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold),
                                                                maxLines = 1,
                                                                overflow = TextOverflow.Ellipsis
                                                            )
                                                            val sub = listOfNotNull(
                                                                entry.folderName.takeIf { it.isNotBlank() },
                                                                entry.bpm.takeIf { it > 0L }?.let { "$it BPM" },
                                                                entry.genre.takeIf { it.isNotBlank() }
                                                            ).joinToString(" · ")
                                                            if (sub.isNotBlank()) {
                                                                Text(
                                                                    text = sub,
                                                                    style = MaterialTheme.typography.labelSmall,
                                                                    color = studioTheme.mutedColor,
                                                                    maxLines = 1,
                                                                    overflow = TextOverflow.Ellipsis
                                                                )
                                                            }
                                                        }
                                                    }
                                                }
                                            }
                                        }
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End),
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            OutlinedButton(
                                                onClick = {
                                                    val text = formatSetlistPlainText(setlist, ordered, artistHandle)
                                                    clipboard.setText(AnnotatedString(text))
                                                    Toast.makeText(context, "Setlist copied to clipboard", Toast.LENGTH_SHORT).show()
                                                },
                                                shape = RoundedCornerShape(999.dp),
                                                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                                                modifier = Modifier
                                                    .minimumInteractiveComponentSize()
                                                    .testTag("setlist_copy_text_${setlist.id}")
                                            ) {
                                                Icon(Icons.Rounded.ContentCopy, contentDescription = null, modifier = Modifier.size(14.dp))
                                                Spacer(modifier = Modifier.width(6.dp))
                                                Text("Copy Text", style = MaterialTheme.typography.labelMedium)
                                            }
                                            Box {
                                                AccentFilledButton(
                                                    onClick = { exportMenuSetlistId = setlist.id },
                                                    contentPadding = PaddingValues(horizontal = 13.dp, vertical = 6.dp),
                                                    modifier = Modifier
                                                        .minimumInteractiveComponentSize()
                                                        .testTag("setlist_export_button_${setlist.id}")
                                                ) {
                                                    Icon(Icons.Rounded.IosShare, contentDescription = null, modifier = Modifier.size(15.dp))
                                                    Spacer(modifier = Modifier.width(6.dp))
                                                    Text(
                                                        if (exportingZip) "Exporting…" else "Export",
                                                        style = MaterialTheme.typography.labelMedium
                                                    )
                                                }
                                                DropdownMenu(
                                                    expanded = exportMenuSetlistId == setlist.id,
                                                    onDismissRequest = { exportMenuSetlistId = null }
                                                ) {
                                                    DropdownMenuItem(
                                                        leadingIcon = { Icon(Icons.Rounded.Image, contentDescription = null) },
                                                        text = { Text("Export Setlist Card (.png)") },
                                                        onClick = {
                                                            exportMenuSetlistId = null
                                                            exportingCardSetlist = setlist
                                                        },
                                                        modifier = Modifier.testTag("setlist_export_png_${setlist.id}")
                                                    )
                                                    DropdownMenuItem(
                                                        leadingIcon = { Icon(Icons.Rounded.PictureAsPdf, contentDescription = null) },
                                                        text = { Text("Export PDF Booklet") },
                                                        onClick = {
                                                            exportMenuSetlistId = null
                                                            exportingPdfSetlist = setlist
                                                        },
                                                        modifier = Modifier.testTag("setlist_export_pdf_${setlist.id}")
                                                    )
                                                    DropdownMenuItem(
                                                        leadingIcon = { Icon(Icons.Rounded.FolderZip, contentDescription = null) },
                                                        text = { Text("Export Setlist Pack (.zip)") },
                                                        enabled = !exportingZip,
                                                        onClick = {
                                                            exportMenuSetlistId = null
                                                            pendingZipSetlist = setlist
                                                            val safe = ExportShareHelper.sanitizeFileName(setlist.title, "Setlist")
                                                            saveZipLauncher.launch("${safe}_Pack.zip")
                                                        },
                                                        modifier = Modifier.testTag("setlist_export_zip_${setlist.id}")
                                                    )
                                                    DropdownMenuItem(
                                                        leadingIcon = { Icon(Icons.Rounded.Description, contentDescription = null) },
                                                        text = { Text("Save as Text (.txt)") },
                                                        onClick = {
                                                            exportMenuSetlistId = null
                                                            pendingTxtSetlist = setlist
                                                            val safe = ExportShareHelper.sanitizeFileName(setlist.title, "Setlist")
                                                            saveTxtLauncher.launch("${safe}.txt")
                                                        },
                                                        modifier = Modifier.testTag("setlist_export_txt_${setlist.id}")
                                                    )
                                                    HorizontalDivider()
                                                    DropdownMenuItem(
                                                        leadingIcon = { Icon(Icons.Rounded.Share, contentDescription = null) },
                                                        text = { Text("Share as Text") },
                                                        onClick = {
                                                            exportMenuSetlistId = null
                                                            scope.launch {
                                                                val safe = ExportShareHelper.sanitizeFileName(setlist.title, "Setlist")
                                                                val file = ExportShareHelper.createTempExportFile(context, "${safe}.txt")
                                                                file.writeText(formatSetlistPlainText(setlist, ordered, artistHandle))
                                                                ExportShareHelper.shareFile(
                                                                    context = context,
                                                                    file = file,
                                                                    mimeType = "text/plain",
                                                                    chooserTitle = "Share Setlist",
                                                                    subject = setlist.title.ifBlank { "Setlist" }
                                                                )
                                                            }
                                                        }
                                                    )
                                                    DropdownMenuItem(
                                                        leadingIcon = { Icon(Icons.Rounded.ContentCopy, contentDescription = null) },
                                                        text = { Text("Copy as Text") },
                                                        onClick = {
                                                            exportMenuSetlistId = null
                                                            val text = formatSetlistPlainText(setlist, ordered, artistHandle)
                                                            clipboard.setText(AnnotatedString(text))
                                                            Toast.makeText(context, "Setlist copied to clipboard", Toast.LENGTH_SHORT).show()
                                                        }
                                                    )
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun SetlistEditorDialog(
    initial: SetlistItem?,
    finishedTracks: List<TrackItem>,
    tracksById: Map<String, TrackItem>,
    foldersById: Map<String, ProjectFolder>,
    resolveCoverFile: (String) -> File?,
    onSave: (SetlistItem) -> Unit,
    onDismiss: () -> Unit
) {
    val studioTheme = LocalStudioTheme.current
    val imeGuard = rememberWindowImeGuard()

    var title by remember(initial?.id) { mutableStateOf(initial?.title.orEmpty()) }
    var venueOrDate by remember(initial?.id) { mutableStateOf(initial?.venueOrDate.orEmpty()) }
    var notes by remember(initial?.id) { mutableStateOf(initial?.notes.orEmpty()) }
    var sortMode by remember(initial?.id) {
        mutableStateOf(initial?.sortModeEnum() ?: SortMode.CUSTOM)
    }
    var selectedEntries by remember(initial?.id) {
        mutableStateOf(initial?.orderedTracks().orEmpty())
    }
    var pickerSortMode by remember { mutableStateOf(SortMode.MODIFIED) }

    val selectedIds = remember(selectedEntries) { selectedEntries.map { it.trackId }.toSet() }
    val sortedCandidates = remember(finishedTracks, pickerSortMode) {
        StudioViewModel.sortTracks(finishedTracks, pickerSortMode)
    }
    val orderedPreview = remember(selectedEntries, sortMode) {
        SetlistItem(sortMode = sortMode.key, tracks = selectedEntries).orderedTracks()
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(dismissOnBackPress = !imeGuard.shouldBlockBackDismiss),
        shape = RoundedCornerShape(26.dp),
        containerColor = studioTheme.cardColor,
        title = {
            WindowImeGuardEffect(imeGuard)
            Text(
                text = if (initial == null) "New Live Setlist" else "Edit Setlist",
                style = MaterialTheme.typography.titleLarge
            )
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 460.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedTextField(
                    value = title,
                    onValueChange = { if (it.length <= 80) title = it },
                    label = { Text("Setlist title") },
                    placeholder = { Text("e.g., Friday Open Mic / Club Tour") },
                    singleLine = true,
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("setlist_title_input")
                )

                OutlinedTextField(
                    value = venueOrDate,
                    onValueChange = { if (it.length <= 80) venueOrDate = it },
                    label = { Text("Venue or date (optional)") },
                    singleLine = true,
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier.fillMaxWidth()
                )

                OutlinedTextField(
                    value = notes,
                    onValueChange = { if (it.length <= 400) notes = it },
                    label = { Text("Stage / transition notes (optional)") },
                    minLines = 2,
                    maxLines = 3,
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier.fillMaxWidth()
                )

                Text(
                    text = "Setlist order",
                    style = MaterialTheme.typography.labelLarge,
                    color = studioTheme.mutedColor
                )
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    SortMode.entries.forEach { mode ->
                        val active = sortMode == mode
                        Surface(
                            onClick = { sortMode = mode },
                            shape = RoundedCornerShape(999.dp),
                            color = if (active) studioTheme.softTintColor else studioTheme.bgColor,
                            border = BorderStroke(
                                1.dp,
                                if (active) studioTheme.primaryColor else studioTheme.softCardBorder
                            )
                        ) {
                            AccentGradientText(
                                text = mode.label,
                                useAccent = active,
                                style = MaterialTheme.typography.labelSmall.copy(color = studioTheme.mutedColor),
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                            )
                        }
                    }
                }

                if (orderedPreview.isNotEmpty()) {
                    Text(
                        text = "Running Order (${orderedPreview.size})",
                        style = MaterialTheme.typography.labelLarge
                    )
                    Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
                        orderedPreview.forEachIndexed { idx, entry ->
                            Surface(
                                shape = RoundedCornerShape(14.dp),
                                color = studioTheme.bgColor,
                                border = BorderStroke(1.dp, studioTheme.softCardBorder),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Row(
                                    modifier = Modifier.padding(start = 10.dp, end = 4.dp, top = 4.dp, bottom = 4.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    val orderNum = idx + 1
                                    Box(
                                        modifier = Modifier.width(24.dp),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        AccentGradientText(
                                            text = formatVerticalTrackNumber(orderNum, includeDot = true),
                                            style = MaterialTheme.typography.labelMedium.copy(
                                                fontSize = if (orderNum >= 10) 10.sp else 12.sp,
                                                lineHeight = if (orderNum >= 10) 10.sp else 14.sp,
                                                platformStyle = androidx.compose.ui.text.PlatformTextStyle(includeFontPadding = false)
                                            ),
                                            fontWeight = FontWeight.Bold,
                                            textAlign = TextAlign.Center
                                        )
                                    }
                                    val (entryCoverFile, entryCoverData) = resolveSetlistTrackCover(
                                        track = tracksById[entry.trackId],
                                        fallbackFolderId = entry.folderId,
                                        foldersById = foldersById
                                    )
                                    CoverArtBox(
                                        coverFile = entryCoverFile.takeIf { it.isNotBlank() }?.let(resolveCoverFile),
                                        coverData = entryCoverData,
                                        size = 32.dp,
                                        cornerRadius = 3.5.dp
                                    )
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = entry.trackName,
                                            style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.SemiBold),
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        if (entry.folderName.isNotBlank()) {
                                            Text(
                                                text = entry.folderName,
                                                style = MaterialTheme.typography.labelSmall,
                                                color = studioTheme.mutedColor,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        }
                                    }
                                    if (sortMode == SortMode.CUSTOM) {
                                        if (idx > 0) {
                                            IconButton(
                                                onClick = {
                                                    val list = orderedPreview.toMutableList()
                                                    val item = list.removeAt(idx)
                                                    list.add(idx - 1, item)
                                                    selectedEntries = list.mapIndexed { i, e -> e.copy(orderIndex = i.toLong()) }
                                                },
                                                modifier = Modifier.minimumInteractiveComponentSize()
                                            ) {
                                                Icon(Icons.Rounded.ArrowUpward, contentDescription = "Move up", modifier = Modifier.size(16.dp))
                                            }
                                        }
                                        if (idx < orderedPreview.lastIndex) {
                                            IconButton(
                                                onClick = {
                                                    val list = orderedPreview.toMutableList()
                                                    val item = list.removeAt(idx)
                                                    list.add(idx + 1, item)
                                                    selectedEntries = list.mapIndexed { i, e -> e.copy(orderIndex = i.toLong()) }
                                                },
                                                modifier = Modifier.minimumInteractiveComponentSize()
                                            ) {
                                                Icon(Icons.Rounded.ArrowDownward, contentDescription = "Move down", modifier = Modifier.size(16.dp))
                                            }
                                        }
                                    }
                                    IconButton(
                                        onClick = {
                                            selectedEntries = selectedEntries
                                                .filterNot { it.trackId == entry.trackId }
                                                .mapIndexed { i, e -> e.copy(orderIndex = i.toLong()) }
                                        },
                                        modifier = Modifier.minimumInteractiveComponentSize()
                                    ) {
                                        Icon(Icons.Rounded.Close, contentDescription = "Remove", modifier = Modifier.size(16.dp))
                                    }
                                }
                            }
                        }
                    }
                }

                Text(
                    text = "Finished Songs (${sortedCandidates.size})",
                    style = MaterialTheme.typography.labelLarge
                )
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    SortMode.entries.forEach { mode ->
                        val active = pickerSortMode == mode
                        Surface(
                            onClick = { pickerSortMode = mode },
                            shape = RoundedCornerShape(999.dp),
                            color = if (active) studioTheme.softTintColor else studioTheme.bgColor,
                            border = BorderStroke(
                                1.dp,
                                if (active) studioTheme.primaryColor else studioTheme.softCardBorder
                            )
                        ) {
                            Text(
                                text = mode.label,
                                style = MaterialTheme.typography.labelSmall,
                                color = if (active) studioTheme.primaryColor else studioTheme.mutedColor,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                            )
                        }
                    }
                }

                if (sortedCandidates.isEmpty()) {
                    Text(
                        text = "Mark any song as Finished in your folders to add it to a live setlist.",
                        style = MaterialTheme.typography.bodySmall,
                        color = studioTheme.mutedColor
                    )
                } else {
                    Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
                        sortedCandidates.forEach { track ->
                            val isAdded = track.id in selectedIds
                            val folderName = foldersById[track.folderId]?.name.orEmpty()
                            Surface(
                                onClick = {
                                    selectedEntries = if (isAdded) {
                                        selectedEntries
                                            .filterNot { it.trackId == track.id }
                                            .mapIndexed { i, e -> e.copy(orderIndex = i.toLong()) }
                                    } else {
                                        val next = SetlistTrackEntry(
                                            trackId = track.id,
                                            folderId = track.folderId,
                                            folderName = folderName,
                                            trackName = track.name,
                                            genre = track.genre,
                                            bpm = track.bpm,
                                            status = track.status,
                                            orderIndex = selectedEntries.size.toLong(),
                                            createdAtMs = track.createdAt?.toDate()?.time ?: System.currentTimeMillis(),
                                            updatedAtMs = (track.updatedAt ?: track.createdAt)?.toDate()?.time ?: System.currentTimeMillis()
                                        )
                                        (selectedEntries + next).mapIndexed { i, e -> e.copy(orderIndex = i.toLong()) }
                                    }
                                },
                                shape = RoundedCornerShape(14.dp),
                                color = if (isAdded) studioTheme.softTintColor.copy(alpha = 0.45f) else studioTheme.bgColor,
                                border = BorderStroke(
                                    1.dp,
                                    if (isAdded) studioTheme.primaryColor.copy(alpha = 0.5f) else studioTheme.softCardBorder
                                ),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("setlist_pick_track_${track.id}")
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Icon(
                                        imageVector = if (isAdded) Icons.Rounded.CheckCircle else Icons.Rounded.RadioButtonUnchecked,
                                        contentDescription = null,
                                        tint = if (isAdded) studioTheme.primaryColor else studioTheme.mutedColor,
                                        modifier = Modifier.size(18.dp)
                                    )
                                    val (candCoverFile, candCoverData) = resolveSetlistTrackCover(
                                        track = track,
                                        fallbackFolderId = track.folderId,
                                        foldersById = foldersById
                                    )
                                    CoverArtBox(
                                        coverFile = candCoverFile.takeIf { it.isNotBlank() }?.let(resolveCoverFile),
                                        coverData = candCoverData,
                                        size = 36.dp,
                                        cornerRadius = 3.5.dp
                                    )
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = track.name,
                                            style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.Medium),
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        val sub = listOfNotNull(
                                            folderName.takeIf { it.isNotBlank() },
                                            track.bpm.takeIf { it > 0L }?.let { "$it BPM" }
                                        ).joinToString(" · ")
                                        if (sub.isNotBlank()) {
                                            Text(
                                                text = sub,
                                                style = MaterialTheme.typography.labelSmall,
                                                color = studioTheme.mutedColor,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            AccentFilledButton(
                enabled = title.trim().isNotEmpty(),
                onClick = {
                    val base = initial ?: SetlistItem()
                    onSave(
                        base.copy(
                            title = title.trim(),
                            venueOrDate = venueOrDate.trim(),
                            notes = notes.trim(),
                            sortMode = sortMode.key,
                            tracks = selectedEntries.mapIndexed { idx, entry -> entry.copy(orderIndex = idx.toLong()) }
                        )
                    )
                },
                modifier = Modifier.testTag("setlist_save_button")
            ) {
                Text("Save Setlist")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancel")
            }
        }
    )
}
