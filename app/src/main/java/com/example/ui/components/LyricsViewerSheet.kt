package com.example.ui.components

import android.content.Intent
import android.graphics.BitmapFactory
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.rounded.Album
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.Image
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.RadioButtonUnchecked
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.ModalBottomSheetProperties
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.dictionary.RhymeService
import com.example.data.local.LocalMediaStore
import com.example.data.model.LyricAnalyzer
import com.example.data.model.ProjectType
import com.example.data.model.ReleaseTrackEntry
import com.example.data.model.TrackItem
import com.example.data.model.TrackStatus
import com.example.ui.theme.LocalStudioTheme
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun ReadOnlyLyricsSheet(
    track: TrackItem,
    ownerDisplayName: String,
    ownerUsername: String,
    ownerAvatarData: String,
    folderName: String = "",
    coverFile: File? = null,
    isCollaborator: Boolean = false,
    onOpenInStudio: (() -> Unit)? = null,
    onInspectOwner: (() -> Unit)? = null,
    onDismiss: () -> Unit
) {
    val studioTheme = LocalStudioTheme.current
    val context = LocalContext.current
    val clipboard = LocalClipboardManager.current
    var copied by remember(track.id) { mutableStateOf(false) }
    val lyricsScrollState = rememberScrollState()
    val rhymeZoneVersion by LyricAnalyzer.rhymeZoneVersion.collectAsStateWithLifecycle()
    LaunchedEffect(track.id, track.lyrics) {
        RhymeService.syncLyricsWithRhymeZone(track.lyrics)
    }
    val stats = remember(track.lyrics, rhymeZoneVersion) { LyricAnalyzer.analyze(track.lyrics, 0) }
    val structures = remember(track.lyrics) { LyricAnalyzer.parseStructures(track.lyrics) }
    val selectableLines = remember(track.lyrics) {
        track.lyrics.lines()
            .map { it.trim() }
            .filter { it.isNotEmpty() && !(it.startsWith("[") && it.endsWith("]")) }
    }
    var posterPickMode by remember(track.id) { mutableStateOf(false) }
    var selectedLineIndices by remember(track.id) { mutableStateOf<List<Int>>(emptyList()) }
    var posterLines by remember(track.id) { mutableStateOf<List<String>?>(null) }
    val imeGuard = rememberWindowImeGuard()

    posterLines?.let { activePosterLines ->
        LyricPosterCreatorDialog(
            lines = activePosterLines,
            trackTitle = track.name.ifBlank { "Untitled" },
            artistHandle = ownerUsername.ifBlank { ownerDisplayName },
            folderName = folderName,
            loadCoverBitmap = {
                withContext(Dispatchers.IO) {
                    if (coverFile != null && coverFile.exists()) {
                        runCatching { BitmapFactory.decodeFile(coverFile.absolutePath) }.getOrNull()?.let { return@withContext it }
                    }
                    val bytes = LocalMediaStore.decodeBase64Bytes(track.coverData) ?: return@withContext null
                    runCatching { BitmapFactory.decodeByteArray(bytes, 0, bytes.size) }.getOrNull()
                }
            },
            onDismiss = { posterLines = null }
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
                .padding(horizontal = 20.dp)
                .padding(bottom = 26.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                CoverArtBox(
                    coverFile = coverFile,
                    coverData = track.coverData,
                    size = 64.dp,
                    cornerRadius = 3.5.dp
                )
                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Surface(
                            shape = RoundedCornerShape(999.dp),
                            color = studioTheme.softTintColor
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                AccentGradientIcon(
                                    imageVector = if (isCollaborator) Icons.Rounded.Edit else Icons.Rounded.Lock,
                                    contentDescription = null,
                                    modifier = Modifier.size(12.dp)
                                )
                                AccentGradientText(
                                    text = if (isCollaborator) "Collaborator access" else "Read-only lyrics",
                                    style = MaterialTheme.typography.labelSmall
                                )
                            }
                        }
                        if (folderName.isNotBlank()) {
                            Surface(
                                shape = RoundedCornerShape(999.dp),
                                color = studioTheme.bgColor,
                                border = BorderStroke(1.dp, studioTheme.softCardBorder)
                            ) {
                                Text(
                                    text = folderName,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = studioTheme.mutedColor,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                                )
                            }
                        }
                    }
                    Text(
                        text = track.name.ifBlank { "Untitled" },
                        style = MaterialTheme.typography.titleLarge,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.testTag("readonly_lyrics_title")
                    )
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        modifier = if (onInspectOwner != null) Modifier.clickable(onClick = onInspectOwner) else Modifier
                    ) {
                        ArtistAvatar(
                            avatarFile = null,
                            displayName = ownerDisplayName.ifBlank { ownerUsername.ifBlank { "Artist" } },
                            size = 22.dp,
                            avatarData = ownerAvatarData,
                            onClick = onInspectOwner
                        )
                        Text(
                            text = buildString {
                                append(ownerDisplayName.ifBlank { "Artist" })
                                if (ownerUsername.isNotBlank()) append(" · @$ownerUsername")
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = studioTheme.mutedColor,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
                IconButton(
                    onClick = onDismiss,
                    modifier = Modifier.minimumInteractiveComponentSize()
                ) {
                    Icon(Icons.Rounded.Close, contentDescription = "Close lyrics viewer")
                }
            }

            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                StatusPill(status = track.trackStatus(), onClick = {})
                if (track.bpm > 0L) {
                    GenreChip(text = "${track.bpm} BPM")
                }
                if (track.mood.isNotBlank()) {
                    GenreChip(text = track.mood)
                }
                track.genreTags().forEach { g ->
                    GenreChip(text = g)
                }
                GenreChip(text = "${stats.wordCount} words · ${stats.lyricLineCount} lines")
            }

            if (isCollaborator && onOpenInStudio != null) {
                AccentFilledButton(
                    onClick = {
                        onDismiss()
                        onOpenInStudio()
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("open_spotlight_in_studio_button")
                ) {
                    Icon(Icons.Rounded.Edit, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Open in Lyrics Studio")
                }
            }



            Surface(
                shape = RoundedCornerShape(22.dp),
                color = studioTheme.bgColor,
                border = BorderStroke(1.dp, studioTheme.softCardBorder),
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 180.dp, max = 420.dp)
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .verticalScroll(lyricsScrollState)
                        .padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    if (track.lyrics.isBlank()) {
                        Text(
                            text = "No lyrics written on this song yet.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = studioTheme.mutedColor
                        )
                    } else if (posterPickMode) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            AccentGradientText(
                                text = "Tap 1–6 lines for your card (${selectedLineIndices.size}/6)",
                                style = MaterialTheme.typography.labelLarge
                            )
                            TextButton(onClick = { posterPickMode = false }) {
                                Text("Done")
                            }
                        }
                        selectableLines.forEachIndexed { idx, lineText ->
                            val selected = idx in selectedLineIndices
                            Surface(
                                onClick = {
                                    selectedLineIndices = when {
                                        selected -> selectedLineIndices - idx
                                        selectedLineIndices.size < 6 -> (selectedLineIndices + idx).sorted()
                                        else -> selectedLineIndices
                                    }
                                },
                                shape = RoundedCornerShape(12.dp),
                                color = if (selected) studioTheme.softTintColor else studioTheme.cardColor,
                                border = BorderStroke(
                                    1.dp,
                                    if (selected) studioTheme.primaryColor else studioTheme.softCardBorder
                                ),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    Icon(
                                        imageVector = if (selected) Icons.Rounded.CheckCircle else Icons.Rounded.RadioButtonUnchecked,
                                        contentDescription = if (selected) "Selected line" else "Select line",
                                        tint = if (selected) studioTheme.primaryColor else studioTheme.mutedColor,
                                        modifier = Modifier.size(18.dp)
                                    )
                                    Text(
                                        text = lineText,
                                        style = MaterialTheme.typography.bodyMedium,
                                        modifier = Modifier.weight(1f)
                                    )
                                }
                            }
                        }
                    } else if (structures.isNotEmpty() && structures.any { !it.label.isNullOrBlank() }) {
                        SelectionContainer {
                            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                                structures.forEach { block ->
                                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                        if (!block.label.isNullOrBlank()) {
                                            Surface(
                                                shape = RoundedCornerShape(999.dp),
                                                color = studioTheme.softTintColor
                                            ) {
                                                AccentGradientText(
                                                    text = block.label,
                                                    style = MaterialTheme.typography.labelMedium,
                                                    fontWeight = FontWeight.SemiBold,
                                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 3.dp)
                                                )
                                            }
                                        }
                                        if (block.body.isNotBlank()) {
                                            Text(
                                                text = block.body.trimEnd(),
                                                style = MaterialTheme.typography.bodyLarge
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    } else {
                        SelectionContainer {
                            Text(
                                text = track.lyrics,
                                style = MaterialTheme.typography.bodyLarge,
                                modifier = Modifier.testTag("readonly_lyrics_body")
                            )
                        }
                    }

                    if (!posterPickMode && track.references.isNotEmpty()) {
                        Spacer(modifier = Modifier.height(6.dp))
                        AccentGradientText(
                            text = "Song References (${track.references.size})",
                            style = MaterialTheme.typography.labelLarge
                        )
                        SongReferencesGroupedList(
                            references = track.references,
                            canRemove = false
                        )
                    }
                }
            }

            if (track.lyrics.isNotBlank()) {
                if (posterPickMode) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OutlinedButton(
                            onClick = { posterPickMode = false },
                            shape = RoundedCornerShape(999.dp),
                            modifier = Modifier.weight(1f)
                        ) {
                            Text("Cancel")
                        }
                        AccentFilledButton(
                            enabled = selectedLineIndices.isNotEmpty(),
                            onClick = {
                                val picked = selectedLineIndices.mapNotNull { selectableLines.getOrNull(it) }
                                if (picked.isNotEmpty()) {
                                    posterPickMode = false
                                    posterLines = picked
                                }
                            },
                            modifier = Modifier
                                .weight(1f)
                                .testTag("readonly_generate_lyric_card_button")
                        ) {
                            Icon(Icons.Rounded.Image, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Create Card")
                        }
                    }
                } else {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OutlinedButton(
                            onClick = {
                                clipboard.setText(AnnotatedString(track.lyrics))
                                copied = true
                            },
                            shape = RoundedCornerShape(999.dp),
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(Icons.Rounded.ContentCopy, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(5.dp))
                            Text(if (copied) "Copied" else "Copy", maxLines = 1)
                        }
                        if (selectableLines.isNotEmpty()) {
                            OutlinedButton(
                                onClick = {
                                    selectedLineIndices = selectableLines.indices.take(4).toList()
                                    posterPickMode = true
                                },
                                shape = RoundedCornerShape(999.dp),
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("readonly_lyric_card_button")
                            ) {
                                Icon(Icons.Rounded.Image, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(5.dp))
                                Text("Card", maxLines = 1)
                            }
                        }
                        OutlinedButton(
                            onClick = {
                                val sendIntent = Intent(Intent.ACTION_SEND).apply {
                                    type = "text/plain"
                                    putExtra(Intent.EXTRA_SUBJECT, track.name.ifBlank { "Lyrics" })
                                    putExtra(
                                        Intent.EXTRA_TEXT,
                                        buildString {
                                            appendLine(track.name.ifBlank { "Untitled" })
                                            if (ownerDisplayName.isNotBlank()) appendLine("By $ownerDisplayName")
                                            appendLine()
                                            append(track.lyrics)
                                        }
                                    )
                                }
                                context.startActivity(Intent.createChooser(sendIntent, "Share lyrics"))
                            },
                            shape = RoundedCornerShape(999.dp),
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(Icons.Rounded.Share, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(5.dp))
                            Text("Share", maxLines = 1)
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun ReadOnlyFolderViewerSheet(
    folderName: String,
    projectType: ProjectType,
    status: TrackStatus,
    genre: String,
    mood: String,
    notes: String,
    coverData: String,
    coverFile: File? = null,
    tracks: List<ReleaseTrackEntry>,
    ownerDisplayName: String,
    ownerUsername: String,
    ownerAvatarData: String,
    subtitleBadge: String = "Pinned folder",
    canOpenFolderInStudio: Boolean = false,
    canOpenTrackInStudio: (String) -> Boolean = { false },
    onOpenFolderInStudio: (() -> Unit)? = null,
    onOpenTrackInStudio: (String) -> Unit = {},
    onViewTrackLyrics: (ReleaseTrackEntry) -> Unit,
    onInspectOwner: (() -> Unit)? = null,
    onDismiss: () -> Unit
) {
    val studioTheme = LocalStudioTheme.current
    val imeGuard = rememberWindowImeGuard()
    val genres = remember(genre) { genre.split(",").map { it.trim() }.filter { it.isNotEmpty() } }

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
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
                .padding(bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                CoverArtBox(
                    coverFile = coverFile,
                    coverData = coverData,
                    size = 72.dp,
                    cornerRadius = 3.5.dp
                )
                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Surface(
                        shape = RoundedCornerShape(999.dp),
                        color = studioTheme.softTintColor
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 9.dp, vertical = 3.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            AccentGradientIcon(
                                imageVector = Icons.Rounded.Album,
                                contentDescription = null,
                                modifier = Modifier.size(13.dp)
                            )
                            AccentGradientText(
                                text = "$subtitleBadge · ${projectType.singularLabel}",
                                style = MaterialTheme.typography.labelSmall
                            )
                        }
                    }
                    Text(
                        text = folderName.ifBlank { "Untitled Project" },
                        style = MaterialTheme.typography.titleLarge,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.testTag("readonly_folder_title")
                    )
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        modifier = if (onInspectOwner != null) Modifier.clickable(onClick = onInspectOwner) else Modifier
                    ) {
                        ArtistAvatar(
                            avatarFile = null,
                            displayName = ownerDisplayName.ifBlank { ownerUsername.ifBlank { "Artist" } },
                            size = 22.dp,
                            avatarData = ownerAvatarData,
                            onClick = onInspectOwner
                        )
                        Text(
                            text = buildString {
                                append(ownerDisplayName.ifBlank { "Artist" })
                                if (ownerUsername.isNotBlank()) append(" · @$ownerUsername")
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = studioTheme.mutedColor,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
                IconButton(
                    onClick = onDismiss,
                    modifier = Modifier.minimumInteractiveComponentSize()
                ) {
                    Icon(Icons.Rounded.Close, contentDescription = "Close folder viewer")
                }
            }

            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                StatusPill(status = status, onClick = {})
                if (mood.isNotBlank()) GenreChip(text = mood)
                genres.forEach { GenreChip(text = it) }
                GenreChip(text = "${tracks.size} track${if (tracks.size == 1) "" else "s"}")
            }

            if (notes.isNotBlank()) {
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = studioTheme.bgColor,
                    border = BorderStroke(1.dp, studioTheme.softCardBorder),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = notes,
                        style = MaterialTheme.typography.bodyMedium,
                        color = studioTheme.mutedColor,
                        modifier = Modifier.padding(12.dp)
                    )
                }
            }

            if (canOpenFolderInStudio && onOpenFolderInStudio != null) {
                AccentFilledButton(
                    onClick = {
                        onDismiss()
                        onOpenFolderInStudio()
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("open_folder_collab_studio_button")
                ) {
                    Icon(Icons.Rounded.FolderOpen, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Open Folder Workspace")
                }
            }

            Text(
                text = "Tracklist (${tracks.size})",
                style = MaterialTheme.typography.titleMedium
            )

            if (tracks.isEmpty()) {
                Surface(
                    shape = RoundedCornerShape(18.dp),
                    color = studioTheme.bgColor,
                    border = BorderStroke(1.dp, studioTheme.softCardBorder),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = "No tracks inside this folder yet.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = studioTheme.mutedColor,
                        modifier = Modifier.padding(16.dp)
                    )
                }
            } else {
                tracks.forEachIndexed { idx, entry ->
                    val canEditTrack = entry.trackId.isNotBlank() && canOpenTrackInStudio(entry.trackId)
                    val entryCoverData = entry.coverData.ifBlank { coverData }
                    val wordCount = remember(entry.lyrics) {
                        LyricAnalyzer.analyze(entry.lyrics, 0).wordCount
                    }
                    Surface(
                        onClick = {
                            if (canEditTrack) {
                                onDismiss()
                                onOpenTrackInStudio(entry.trackId)
                            } else {
                                onViewTrackLyrics(entry)
                            }
                        },
                        shape = RoundedCornerShape(18.dp),
                        color = studioTheme.bgColor,
                        border = BorderStroke(1.dp, studioTheme.softCardBorder),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("readonly_folder_track_${idx}")
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 12.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(26.dp)
                                    .clip(RoundedCornerShape(8.dp))
                                    .background(studioTheme.softTintColor),
                                contentAlignment = Alignment.Center
                            ) {
                                AccentGradientText(
                                    text = "${idx + 1}",
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                            CoverArtBox(
                                coverFile = null,
                                coverData = entryCoverData,
                                size = 44.dp,
                                cornerRadius = 3.5.dp
                            )
                            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                Text(
                                    text = entry.name.ifBlank { "Untitled" },
                                    style = MaterialTheme.typography.titleSmall,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                val sub = buildList {
                                    add(entry.trackStatus().label)
                                    if (entry.bpm > 0L) add("${entry.bpm} BPM")
                                    add(if (wordCount > 0) "$wordCount words" else "No lyrics")
                                }.joinToString(" · ")
                                Text(
                                    text = sub,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = studioTheme.mutedColor,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            Surface(
                                shape = RoundedCornerShape(999.dp),
                                color = studioTheme.softTintColor
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 9.dp, vertical = 5.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    AccentGradientIcon(
                                        imageVector = if (canEditTrack) Icons.AutoMirrored.Rounded.OpenInNew else Icons.Rounded.MusicNote,
                                        contentDescription = null,
                                        modifier = Modifier.size(13.dp)
                                    )
                                    AccentGradientText(
                                        text = if (canEditTrack) "Studio" else "Lyrics",
                                        style = MaterialTheme.typography.labelSmall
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
