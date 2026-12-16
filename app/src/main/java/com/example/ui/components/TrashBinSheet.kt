package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.DeleteForever
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.RestoreFromTrash
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.ModalBottomSheetProperties
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.model.ProjectFolder
import com.example.data.model.TRASH_RETENTION_DAYS
import com.example.data.model.TrackItem
import com.example.ui.theme.LocalStudioTheme
import java.io.File

private sealed interface TrashUiEntry {
    val key: String
    val trashedAtMs: Long

    data class FolderEntry(
        val folder: ProjectFolder,
        val childTrackCount: Int
    ) : TrashUiEntry {
        override val key: String = "folder_${folder.id}"
        override val trashedAtMs: Long = folder.trashedAtMs
    }

    data class TrackEntry(
        val track: TrackItem,
        val folderName: String
    ) : TrashUiEntry {
        override val key: String = "track_${track.id}"
        override val trashedAtMs: Long = track.trashedAtMs
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TrashBinSheet(
    trashedFolders: List<ProjectFolder>,
    trashedTracks: List<TrackItem>,
    allFolders: List<ProjectFolder>,
    resolveCoverFile: (String) -> File?,
    onRestoreFolder: (ProjectFolder) -> Unit,
    onDeleteFolderPermanently: (ProjectFolder) -> Unit,
    onRestoreTrack: (TrackItem) -> Unit,
    onDeleteTrackPermanently: (TrackItem) -> Unit,
    onEmptyTrash: () -> Unit,
    onDismiss: () -> Unit
) {
    val studioTheme = LocalStudioTheme.current
    val imeGuard = rememberWindowImeGuard()
    var confirmEmpty by remember { mutableStateOf(false) }
    var pendingDeleteFolder by remember { mutableStateOf<ProjectFolder?>(null) }
    var pendingDeleteTrack by remember { mutableStateOf<TrackItem?>(null) }

    val foldersById = remember(allFolders) { allFolders.associateBy { it.id } }
    val entries = remember(trashedFolders, trashedTracks, foldersById) {
        val folderEntries = trashedFolders.map { folder ->
            val children = trashedTracks.count { it.folderId == folder.id }
            TrashUiEntry.FolderEntry(folder = folder, childTrackCount = children)
        }
        val trackEntries = trashedTracks.map { track ->
            val fName = foldersById[track.folderId]?.name?.ifBlank { "Untitled Folder" } ?: "Folder"
            TrashUiEntry.TrackEntry(track = track, folderName = fName)
        }
        (folderEntries + trackEntries).sortedByDescending { it.trashedAtMs }
    }

    if (confirmEmpty) {
        ConfirmDeleteDialog(
            title = "Empty Trash?",
            message = "All trashed folders and tracks will be permanently deleted and cannot be recovered.",
            onConfirm = {
                confirmEmpty = false
                onEmptyTrash()
            },
            onDismiss = { confirmEmpty = false }
        )
    }

    pendingDeleteFolder?.let { folder ->
        ConfirmDeleteDialog(
            title = "Delete Folder Forever?",
            message = "\"${folder.name}\" and its tracks will be permanently removed.",
            onConfirm = {
                val target = folder
                pendingDeleteFolder = null
                onDeleteFolderPermanently(target)
            },
            onDismiss = { pendingDeleteFolder = null }
        )
    }

    pendingDeleteTrack?.let { track ->
        ConfirmDeleteDialog(
            title = "Delete Track Forever?",
            message = "\"${track.name}\" and its memos will be permanently removed.",
            onConfirm = {
                val target = track
                pendingDeleteTrack = null
                onDeleteTrackPermanently(target)
            },
            onDismiss = { pendingDeleteTrack = null }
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
                .padding(horizontal = 20.dp)
                .padding(bottom = 24.dp)
                .testTag("trash_bin_sheet"),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    AccentGradientIcon(
                        imageVector = Icons.Rounded.DeleteOutline,
                        contentDescription = null,
                        modifier = Modifier.size(22.dp)
                    )
                    Column {
                        Text(
                            text = "Trash",
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.SemiBold
                        )
                        Text(
                            text = "Deleted projects & songs stay here for $TRASH_RETENTION_DAYS days before permanent removal.",
                            style = MaterialTheme.typography.labelSmall,
                            color = studioTheme.mutedColor
                        )
                    }
                }
                if (entries.isNotEmpty()) {
                    TextButton(
                        onClick = { confirmEmpty = true },
                        colors = ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.error),
                        modifier = Modifier.testTag("empty_trash_button")
                    ) {
                        Text("Empty")
                    }
                }
            }

            HorizontalDivider(color = studioTheme.softCardBorder)

            if (entries.isEmpty()) {
                Surface(
                    shape = RoundedCornerShape(18.dp),
                    color = studioTheme.bgColor,
                    border = BorderStroke(1.dp, studioTheme.softCardBorder),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 28.dp, horizontal = 16.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.DeleteOutline,
                            contentDescription = null,
                            tint = studioTheme.mutedColor,
                            modifier = Modifier.size(26.dp)
                        )
                        Text("Trash is empty", style = MaterialTheme.typography.titleSmall)
                        Text(
                            text = "Anything you delete stays recoverable for $TRASH_RETENTION_DAYS days.",
                            style = MaterialTheme.typography.bodySmall,
                            color = studioTheme.mutedColor
                        )
                    }
                }
            } else {
                LazyColumn(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 120.dp, max = 440.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    items(entries, key = { it.key }) { entry ->
                        when (entry) {
                            is TrashUiEntry.FolderEntry -> {
                                val folder = entry.folder
                                val daysLeft = folder.trashDaysRemaining()
                                Surface(
                                    shape = RoundedCornerShape(18.dp),
                                    color = studioTheme.bgColor,
                                    border = BorderStroke(1.dp, studioTheme.softCardBorder),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .testTag("trash_folder_item_${folder.id}")
                                ) {
                                    Column(
                                        modifier = Modifier.padding(12.dp),
                                        verticalArrangement = Arrangement.spacedBy(10.dp)
                                    ) {
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                                        ) {
                                            CoverArtBox(
                                                coverFile = resolveCoverFile(folder.coverFileName),
                                                coverData = folder.coverData,
                                                size = 44.dp
                                            )
                                            Column(modifier = Modifier.weight(1f)) {
                                                Row(
                                                    verticalAlignment = Alignment.CenterVertically,
                                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                                ) {
                                                    Icon(
                                                        imageVector = Icons.Rounded.Folder,
                                                        contentDescription = null,
                                                        tint = studioTheme.primaryColor,
                                                        modifier = Modifier.size(15.dp)
                                                    )
                                                    Text(
                                                        text = folder.name.ifBlank { "Untitled Folder" },
                                                        style = MaterialTheme.typography.titleMedium,
                                                        maxLines = 1,
                                                        overflow = TextOverflow.Ellipsis
                                                    )
                                                }
                                                Text(
                                                    text = buildString {
                                                        append(folder.projectType().singularLabel)
                                                        if (entry.childTrackCount > 0) {
                                                            append(" · ${entry.childTrackCount} song(s)")
                                                        }
                                                        append(" · $daysLeft day(s) left")
                                                    },
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = studioTheme.mutedColor
                                                )
                                            }
                                        }
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                                        ) {
                                            OutlinedButton(
                                                onClick = { onRestoreFolder(folder) },
                                                shape = RoundedCornerShape(999.dp),
                                                modifier = Modifier
                                                    .weight(1f)
                                                    .testTag("restore_folder_${folder.id}")
                                            ) {
                                                Icon(Icons.Rounded.RestoreFromTrash, contentDescription = null, modifier = Modifier.size(16.dp))
                                                Spacer(modifier = Modifier.width(6.dp))
                                                Text("Restore")
                                            }
                                            OutlinedButton(
                                                onClick = { pendingDeleteFolder = folder },
                                                shape = RoundedCornerShape(999.dp),
                                                colors = ButtonDefaults.outlinedButtonColors(contentColor = MaterialTheme.colorScheme.error),
                                                modifier = Modifier
                                                    .weight(1f)
                                                    .testTag("perm_delete_folder_${folder.id}")
                                            ) {
                                                Icon(Icons.Rounded.DeleteForever, contentDescription = null, modifier = Modifier.size(16.dp))
                                                Spacer(modifier = Modifier.width(6.dp))
                                                Text("Delete")
                                            }
                                        }
                                    }
                                }
                            }

                            is TrashUiEntry.TrackEntry -> {
                                val track = entry.track
                                val daysLeft = track.trashDaysRemaining()
                                Surface(
                                    shape = RoundedCornerShape(18.dp),
                                    color = studioTheme.bgColor,
                                    border = BorderStroke(1.dp, studioTheme.softCardBorder),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .testTag("trash_track_item_${track.id}")
                                ) {
                                    Column(
                                        modifier = Modifier.padding(12.dp),
                                        verticalArrangement = Arrangement.spacedBy(10.dp)
                                    ) {
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                                        ) {
                                            CoverArtBox(
                                                coverFile = resolveCoverFile(track.coverFileName),
                                                coverData = track.coverData,
                                                size = 44.dp
                                            )
                                            Column(modifier = Modifier.weight(1f)) {
                                                Row(
                                                    verticalAlignment = Alignment.CenterVertically,
                                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                                ) {
                                                    Icon(
                                                        imageVector = Icons.Rounded.MusicNote,
                                                        contentDescription = null,
                                                        tint = studioTheme.primaryColor,
                                                        modifier = Modifier.size(15.dp)
                                                    )
                                                    Text(
                                                        text = track.name.ifBlank { "Untitled Song" },
                                                        style = MaterialTheme.typography.titleMedium,
                                                        maxLines = 1,
                                                        overflow = TextOverflow.Ellipsis
                                                    )
                                                }
                                                Text(
                                                    text = "In ${entry.folderName} · $daysLeft day(s) left",
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = studioTheme.mutedColor,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis
                                                )
                                            }
                                        }
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                                        ) {
                                            OutlinedButton(
                                                onClick = { onRestoreTrack(track) },
                                                shape = RoundedCornerShape(999.dp),
                                                modifier = Modifier
                                                    .weight(1f)
                                                    .testTag("restore_track_${track.id}")
                                            ) {
                                                Icon(Icons.Rounded.RestoreFromTrash, contentDescription = null, modifier = Modifier.size(16.dp))
                                                Spacer(modifier = Modifier.width(6.dp))
                                                Text("Restore")
                                            }
                                            OutlinedButton(
                                                onClick = { pendingDeleteTrack = track },
                                                shape = RoundedCornerShape(999.dp),
                                                colors = ButtonDefaults.outlinedButtonColors(contentColor = MaterialTheme.colorScheme.error),
                                                modifier = Modifier
                                                    .weight(1f)
                                                    .testTag("perm_delete_track_${track.id}")
                                            ) {
                                                Icon(Icons.Rounded.DeleteForever, contentDescription = null, modifier = Modifier.size(16.dp))
                                                Spacer(modifier = Modifier.width(6.dp))
                                                Text("Delete")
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
