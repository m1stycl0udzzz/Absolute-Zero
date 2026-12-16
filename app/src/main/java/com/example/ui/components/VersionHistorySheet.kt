package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.BookmarkAdd
import androidx.compose.material.icons.rounded.CompareArrows
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Restore
import androidx.compose.material.icons.rounded.UploadFile
import androidx.compose.material3.AlertDialog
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
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.model.ProjectType
import com.example.data.model.VersionHistoryEntry
import com.example.export.DiffKind
import com.example.export.VersionDiffSummary
import com.example.ui.theme.LocalStudioTheme
import java.text.DateFormat

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun VersionHistorySheet(
    targetTitle: String,
    scopeType: String, // "folder" | "track"
    versions: List<VersionHistoryEntry>,
    busy: Boolean = false,
    onCompareToLive: ((VersionHistoryEntry) -> VersionDiffSummary)? = null,
    onCompareSnapshots: ((older: VersionHistoryEntry, newer: VersionHistoryEntry) -> VersionDiffSummary)? = null,
    onCreateManualSave: (label: String) -> Unit,
    onRevert: (VersionHistoryEntry) -> Unit,
    onDelete: (VersionHistoryEntry) -> Unit,
    onExportEntry: ((VersionHistoryEntry) -> Unit)? = null,
    onImportBackupClick: (() -> Unit)? = null,
    onDismiss: () -> Unit
) {
    val studioTheme = LocalStudioTheme.current
    val imeGuard = rememberWindowImeGuard()
    var saveLabel by remember { mutableStateOf("") }
    var pendingRevert by remember { mutableStateOf<VersionHistoryEntry?>(null) }
    var pendingDelete by remember { mutableStateOf<VersionHistoryEntry?>(null) }
    var comparingEntryIndex by remember { mutableStateOf<Int?>(null) }
    var compareAgainstPrevious by remember { mutableStateOf(false) }

    comparingEntryIndex?.let { idx ->
        val entry = versions.getOrNull(idx)
        val previousOlderEntry = versions.getOrNull(idx + 1)
        if (entry != null && (onCompareToLive != null || (onCompareSnapshots != null && previousOlderEntry != null))) {
            val canComparePrevious = onCompareSnapshots != null && previousOlderEntry != null
            val usePrevious = compareAgainstPrevious && canComparePrevious
            val summary = if (usePrevious && previousOlderEntry != null && onCompareSnapshots != null) {
                onCompareSnapshots(previousOlderEntry, entry)
            } else if (onCompareToLive != null) {
                onCompareToLive(entry)
            } else {
                VersionDiffSummary("Comparison", emptyList(), emptyList(), 0, 0)
            }
            VersionDiffViewerDialog(
                entry = entry,
                summary = summary,
                canTogglePrevious = canComparePrevious && onCompareToLive != null,
                comparingPrevious = usePrevious,
                onToggleMode = { compareAgainstPrevious = !compareAgainstPrevious },
                onRevertThis = {
                    comparingEntryIndex = null
                    pendingRevert = entry
                },
                onDismiss = {
                    comparingEntryIndex = null
                    compareAgainstPrevious = false
                }
            )
        }
    }

    pendingRevert?.let { entry ->
        val scopeNoun = if (scopeType == "folder") "project" else "track"
        ConfirmActionDialog(
            title = "Revert to “${entry.summaryTitle()}”?",
            message = "This restores the $scopeNoun to that saved snapshot. Your current state will also be auto-saved in Version History before reverting.",
            confirmLabel = "Revert",
            isDestructive = false,
            onConfirm = {
                pendingRevert = null
                onRevert(entry)
            },
            onDismiss = { pendingRevert = null }
        )
    }

    pendingDelete?.let { entry ->
        ConfirmDeleteDialog(
            title = "Delete Save?",
            message = "Remove “${entry.summaryTitle()}” from Version History? This cannot be undone.",
            onConfirm = {
                pendingDelete = null
                onDelete(entry)
            },
            onDismiss = { pendingDelete = null }
        )
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        properties = ModalBottomSheetProperties(shouldDismissOnBackPress = !imeGuard.shouldBlockBackDismiss),
        shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
        containerColor = studioTheme.cardColor
    ) {
        WindowImeGuardEffect(imeGuard)
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .imePadding()
                .padding(horizontal = 18.dp)
                .padding(bottom = 24.dp)
                .testTag("version_history_sheet"),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                AccentGradientIcon(
                    imageVector = Icons.Rounded.History,
                    contentDescription = null,
                    modifier = Modifier.size(22.dp)
                )
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Version History",
                        style = MaterialTheme.typography.titleLarge
                    )
                    Text(
                        text = targetTitle.ifBlank { if (scopeType == "folder") "Project" else "Track" },
                        style = MaterialTheme.typography.labelMedium,
                        color = studioTheme.mutedColor,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Surface(
                    shape = RoundedCornerShape(999.dp),
                    color = studioTheme.softTintColor
                ) {
                    AccentGradientText(
                        text = "${versions.size}/25 saves",
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(
                    text = "Auto-saves on close, or create your own snapshot anytime.",
                    style = MaterialTheme.typography.bodySmall,
                    color = studioTheme.mutedColor,
                    modifier = Modifier.weight(1f)
                )
                if (onImportBackupClick != null) {
                    OutlinedButton(
                        enabled = !busy,
                        onClick = onImportBackupClick,
                        shape = RoundedCornerShape(999.dp),
                        border = BorderStroke(1.dp, studioTheme.softCardBorder),
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("version_history_import_button")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.UploadFile,
                            contentDescription = null,
                            modifier = Modifier.size(15.dp)
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("Import", style = MaterialTheme.typography.labelMedium)
                    }
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedTextField(
                    value = saveLabel,
                    onValueChange = { if (it.length <= 60) saveLabel = it },
                    placeholder = { Text("Save name (optional)") },
                    singleLine = true,
                    shape = RoundedCornerShape(999.dp),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedContainerColor = studioTheme.bgColor,
                        unfocusedContainerColor = studioTheme.bgColor,
                        focusedBorderColor = studioTheme.primaryColor,
                        unfocusedBorderColor = studioTheme.softCardBorder
                    ),
                    modifier = Modifier
                        .weight(1f)
                        .testTag("version_history_label_input")
                )
                AccentFilledButton(
                    enabled = !busy,
                    onClick = {
                        val label = saveLabel.trim()
                        onCreateManualSave(label)
                        saveLabel = ""
                    },
                    contentPadding = PaddingValues(horizontal = 14.dp, vertical = 12.dp),
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .testTag("version_history_save_button")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.BookmarkAdd,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Save", fontWeight = FontWeight.SemiBold)
                }
            }

            if (versions.isEmpty()) {
                Surface(
                    shape = RoundedCornerShape(18.dp),
                    color = studioTheme.bgColor,
                    border = BorderStroke(1.dp, studioTheme.softCardBorder),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Box(
                        modifier = Modifier.padding(22.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = "No saves yet. Tap Save above or close after making changes to record a version.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = studioTheme.mutedColor
                        )
                    }
                }
            } else {
                LazyColumn(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 140.dp, max = 380.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    items(versions.size, key = { versions[it].id }) { idx ->
                        val entry = versions[idx]
                        val dateText = remember(entry.createdAt) {
                            entry.createdAt?.toDate()?.let {
                                DateFormat.getDateTimeInstance(DateFormat.MEDIUM, DateFormat.SHORT).format(it)
                            } ?: "Just now"
                        }
                        val detailLine = remember(entry) {
                            if (entry.scopeType == "folder") {
                                val fType = ProjectType.fromKey(entry.folderType).singularLabel
                                val count = entry.tracks.size
                                val countLabel = "$count track${if (count == 1) "" else "s"}"
                                listOfNotNull(
                                    entry.folderName.takeIf { it.isNotBlank() },
                                    fType,
                                    countLabel,
                                    entry.folderStatus.takeIf { it.isNotBlank() }
                                ).joinToString(" · ")
                            } else {
                                val words = entry.trackLyrics.trim()
                                    .split(Regex("\\s+"))
                                    .count { it.isNotEmpty() }
                                listOfNotNull(
                                    entry.trackName.takeIf { it.isNotBlank() },
                                    entry.trackStatus.takeIf { it.isNotBlank() },
                                    entry.trackBpm.takeIf { it > 0L }?.let { "$it BPM" },
                                    "$words word${if (words == 1) "" else "s"}"
                                ).joinToString(" · ")
                            }
                        }

                        Surface(
                            shape = RoundedCornerShape(18.dp),
                            color = studioTheme.bgColor,
                            border = BorderStroke(1.dp, studioTheme.softCardBorder),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("version_entry_${entry.id}")
                        ) {
                            Column(
                                modifier = Modifier.padding(12.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Surface(
                                        shape = RoundedCornerShape(999.dp),
                                        color = if (entry.isAuto()) {
                                            studioTheme.softTintColor.copy(alpha = 0.7f)
                                        } else {
                                            studioTheme.primaryColor.copy(alpha = 0.16f)
                                        }
                                    ) {
                                        AccentGradientText(
                                            text = if (entry.isAuto()) "Auto" else "Manual",
                                            style = MaterialTheme.typography.labelSmall.copy(color = studioTheme.mutedColor),
                                            fontWeight = FontWeight.SemiBold,
                                            useAccent = !entry.isAuto(),
                                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                                        )
                                    }
                                    Text(
                                        text = entry.summaryTitle(),
                                        style = MaterialTheme.typography.titleSmall,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.weight(1f)
                                    )
                                    IconButton(
                                        enabled = !busy,
                                        onClick = { pendingDelete = entry },
                                        modifier = Modifier
                                            .minimumInteractiveComponentSize()
                                            .testTag("delete_version_${entry.id}")
                                    ) {
                                        Icon(
                                            imageVector = Icons.Rounded.DeleteOutline,
                                            contentDescription = "Delete save",
                                            tint = studioTheme.mutedColor,
                                            modifier = Modifier.size(18.dp)
                                        )
                                    }
                                }

                                Text(
                                    text = "$dateText · by ${entry.authorTitle()}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = studioTheme.mutedColor,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )

                                if (detailLine.isNotBlank()) {
                                    Text(
                                        text = detailLine,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurface,
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }

                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(6.dp, Alignment.End),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    if (onExportEntry != null) {
                                        IconButton(
                                            enabled = !busy,
                                            onClick = { onExportEntry(entry) },
                                            modifier = Modifier
                                                .minimumInteractiveComponentSize()
                                                .testTag("export_version_${entry.id}")
                                        ) {
                                            Icon(
                                                imageVector = Icons.Rounded.Download,
                                                contentDescription = "Download version file",
                                                tint = studioTheme.primaryColor,
                                                modifier = Modifier.size(18.dp)
                                            )
                                        }
                                    }
                                    if (onCompareToLive != null || (onCompareSnapshots != null && idx + 1 < versions.size)) {
                                        OutlinedButton(
                                            enabled = !busy,
                                            onClick = {
                                                compareAgainstPrevious = false
                                                comparingEntryIndex = idx
                                            },
                                            shape = RoundedCornerShape(999.dp),
                                            border = BorderStroke(1.dp, studioTheme.softCardBorder),
                                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                                            modifier = Modifier
                                                .minimumInteractiveComponentSize()
                                                .testTag("compare_version_${entry.id}")
                                        ) {
                                            Icon(
                                                imageVector = Icons.Rounded.CompareArrows,
                                                contentDescription = null,
                                                modifier = Modifier.size(16.dp)
                                            )
                                            Spacer(modifier = Modifier.width(5.dp))
                                            Text("Compare", style = MaterialTheme.typography.labelMedium)
                                        }
                                    }
                                    OutlinedButton(
                                        enabled = !busy,
                                        onClick = { pendingRevert = entry },
                                        shape = RoundedCornerShape(999.dp),
                                        border = BorderStroke(1.dp, studioTheme.primaryColor.copy(alpha = 0.55f)),
                                        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 6.dp),
                                        modifier = Modifier
                                            .minimumInteractiveComponentSize()
                                            .testTag("revert_version_${entry.id}")
                                    ) {
                                        AccentGradientIcon(
                                            imageVector = Icons.Rounded.Restore,
                                            contentDescription = null,
                                            modifier = Modifier.size(16.dp)
                                        )
                                        Spacer(modifier = Modifier.width(6.dp))
                                        AccentGradientText(
                                            text = "Revert",
                                            style = MaterialTheme.typography.labelMedium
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

@Composable
private fun VersionDiffViewerDialog(
    entry: VersionHistoryEntry,
    summary: VersionDiffSummary,
    canTogglePrevious: Boolean,
    comparingPrevious: Boolean,
    onToggleMode: () -> Unit,
    onRevertThis: () -> Unit,
    onDismiss: () -> Unit
) {
    val studioTheme = LocalStudioTheme.current
    val addColor = Color(0xFF10B981)
    val remColor = Color(0xFFEF4444)

    val imeGuard = rememberWindowImeGuard()
    AlertDialog(
        onDismissRequest = onDismiss,
        properties = androidx.compose.ui.window.DialogProperties(dismissOnBackPress = !imeGuard.shouldBlockBackDismiss),
        shape = RoundedCornerShape(26.dp),
        containerColor = studioTheme.cardColor,
        title = {
            WindowImeGuardEffect(imeGuard)
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text("Version Diff", style = MaterialTheme.typography.titleLarge)
                AccentGradientText(
                    text = summary.compareLabel,
                    style = MaterialTheme.typography.labelMedium,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 420.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        Surface(
                            shape = RoundedCornerShape(999.dp),
                            color = addColor.copy(alpha = 0.14f)
                        ) {
                            Text(
                                text = "+${summary.totalAddedLines}",
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.Bold,
                                color = addColor,
                                modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp)
                            )
                        }
                        Surface(
                            shape = RoundedCornerShape(999.dp),
                            color = remColor.copy(alpha = 0.14f)
                        ) {
                            Text(
                                text = "-${summary.totalRemovedLines}",
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.Bold,
                                color = remColor,
                                modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp)
                            )
                        }
                    }
                    if (canTogglePrevious) {
                        OutlinedButton(
                            onClick = onToggleMode,
                            shape = RoundedCornerShape(999.dp),
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp)
                        ) {
                            Text(
                                text = if (comparingPrevious) "Vs Live" else "Vs Prev Save",
                                style = MaterialTheme.typography.labelSmall
                            )
                        }
                    }
                }

                if (!summary.hasAnyChanges()) {
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = studioTheme.bgColor,
                        border = BorderStroke(1.dp, studioTheme.softCardBorder),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = "No differences found between these two versions.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = studioTheme.mutedColor,
                            modifier = Modifier.padding(14.dp)
                        )
                    }
                } else {
                    if (summary.metadataChanges.isNotEmpty()) {
                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = studioTheme.bgColor,
                            border = BorderStroke(1.dp, studioTheme.softCardBorder),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(
                                modifier = Modifier.padding(10.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Text(
                                    text = "Metadata Changes",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = studioTheme.primaryColor
                                )
                                summary.metadataChanges.forEach { field ->
                                    Text(
                                        text = "${field.label}: ${field.beforeValue}  ->  ${field.afterValue}",
                                        style = MaterialTheme.typography.bodySmall
                                    )
                                }
                            }
                        }
                    }

                    summary.sections.forEach { sec ->
                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = studioTheme.bgColor,
                            border = BorderStroke(1.dp, studioTheme.softCardBorder),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(
                                modifier = Modifier.padding(10.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = sec.trackTitle,
                                        style = MaterialTheme.typography.titleSmall,
                                        modifier = Modifier.weight(1f),
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = "+${sec.addedLinesCount} / -${sec.removedLinesCount}",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = studioTheme.mutedColor
                                    )
                                }
                                sec.metadataChanges.forEach { m ->
                                    Text(
                                        text = "${m.label}: ${m.beforeValue} -> ${m.afterValue}",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = studioTheme.mutedColor
                                    )
                                }
                                val interestingLines = sec.lyricDiff.filter { it.kind != DiffKind.CONTEXT }
                                if (interestingLines.isNotEmpty()) {
                                    HorizontalDivider(color = studioTheme.softCardBorder)
                                    val renderedLines = if (sec.lyricDiff.size <= 35) sec.lyricDiff else interestingLines
                                    renderedLines.take(60).forEach { dl ->
                                        val bg = when (dl.kind) {
                                            DiffKind.ADDED -> addColor.copy(alpha = 0.14f)
                                            DiffKind.REMOVED -> remColor.copy(alpha = 0.14f)
                                            DiffKind.CONTEXT -> Color.Transparent
                                        }
                                        val fg = when (dl.kind) {
                                            DiffKind.ADDED -> addColor
                                            DiffKind.REMOVED -> remColor
                                            DiffKind.CONTEXT -> studioTheme.mutedColor
                                        }
                                        val prefix = when (dl.kind) {
                                            DiffKind.ADDED -> "+ "
                                            DiffKind.REMOVED -> "- "
                                            DiffKind.CONTEXT -> "  "
                                        }
                                        Text(
                                            text = "$prefix${dl.text}",
                                            style = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace),
                                            color = fg,
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .background(bg, RoundedCornerShape(6.dp))
                                                .padding(horizontal = 6.dp, vertical = 2.dp)
                                        )
                                    }
                                }
                                if (sec.notesDiff.any { it.kind != DiffKind.CONTEXT }) {
                                    Text(
                                        text = "Notes updated",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = studioTheme.primaryColor
                                    )
                                }
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            AccentFilledButton(onClick = onRevertThis) {
                Text("Revert to Save")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Close")
            }
        }
    )
}

