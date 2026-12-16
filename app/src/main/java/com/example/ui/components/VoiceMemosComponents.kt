package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Album
import androidx.compose.material.icons.rounded.AudioFile
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.FiberManualRecord
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.DialogProperties
import com.example.R
import androidx.compose.foundation.clickable
import androidx.compose.material3.CircularProgressIndicator
import com.example.audio.ImportedMemoAudio
import com.example.audio.PlaybackState
import com.example.audio.RecordingState
import com.example.audio.VoiceMemoAudioController
import com.example.data.dictionary.SongReferenceService
import com.example.data.model.CollabRole
import com.example.data.model.LyricAnalyzer
import com.example.data.model.TrackItem
import com.example.data.model.VoiceMemoItem
import com.example.ui.theme.LocalStudioTheme
import com.example.ui.theme.StatusRecordingColor
import kotlinx.coroutines.launch
import java.io.File

data class PendingVoiceMemoDraft(
    val trackId: String,
    val folderId: String,
    val durationMs: Long,
    val audioFileName: String,
    val suggestedName: String = ""
)

@Composable
fun VoiceMemosCard(
    memos: List<VoiceMemoItem>,
    myUid: String,
    myRole: CollabRole,
    recordingState: RecordingState,
    playbackState: PlaybackState,
    memoAudio: VoiceMemoAudioController,
    availableStructures: List<String>,
    tracksForContext: List<TrackItem> = emptyList(),
    showTrackBadges: Boolean = false,
    onStartOrStopRecordClick: () -> Unit,
    resolvePlayableFile: suspend (VoiceMemoItem) -> File?,
    onUnavailableAudio: () -> Unit,
    onEditMemo: (VoiceMemoItem) -> Unit,
    onEditAudioMemo: ((VoiceMemoItem) -> Unit)? = null,
    onDeleteMemo: (VoiceMemoItem) -> Unit,
    onImportMp3Click: (() -> Unit)? = null,
    onImportSpotifyClick: (() -> Unit)? = null,
    onDownloadMp3: ((VoiceMemoItem) -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    val studioTheme = LocalStudioTheme.current
    val scope = rememberCoroutineScope()
    val canRecord = myRole.canWriteLyricsAndNotes
    val trackLookup = remember(tracksForContext) { tracksForContext.associateBy { it.id } }

    // Filter state: null = All, "" = Entire Song, non-empty = structure label
    var selectedCategory by remember { mutableStateOf<String?>(null) }
    val memoStructures = remember(memos, availableStructures) {
        (availableStructures.map { it.trim() }.filter { it.isNotEmpty() } +
            memos.map { it.structureLabel.trim() }.filter { it.isNotEmpty() })
            .distinctBy { it.lowercase() }
    }
    val filteredMemos = remember(memos, selectedCategory) {
        when (selectedCategory) {
            null -> memos
            "" -> memos.filter { it.structureLabel.isBlank() }
            else -> memos.filter { it.structureLabel.equals(selectedCategory, ignoreCase = true) }
        }
    }
    val groupedMemos = remember(filteredMemos) {
        val entire = filteredMemos.filter { it.structureLabel.isBlank() }
        val byStructure = filteredMemos
            .filter { it.structureLabel.isNotBlank() }
            .groupBy { it.structureLabel.trim() }
        buildList {
            if (entire.isNotEmpty()) {
                add("Entire Song" to entire)
            }
            byStructure.forEach { (label, group) ->
                add(label to group)
            }
        }
    }

    Surface(
        shape = RoundedCornerShape(24.dp),
        color = studioTheme.cardColor,
        border = BorderStroke(1.dp, studioTheme.softCardBorder),
        modifier = modifier
            .fillMaxWidth()
            .testTag("voice_memos_card")
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    AccentGradientIcon(
                        imageVector = Icons.Rounded.Mic,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Text(
                        text = stringResource(R.string.voice_memos_title),
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold
                    )
                    if (memos.isNotEmpty()) {
                        Surface(
                            shape = RoundedCornerShape(999.dp),
                            color = studioTheme.softTintColor
                        ) {
                            AccentGradientText(
                                text = "${memos.size}",
                                style = MaterialTheme.typography.labelSmall,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                            )
                        }
                    }
                }

                if (!canRecord) {
                    Surface(
                        shape = RoundedCornerShape(999.dp),
                        color = studioTheme.softTintColor.copy(alpha = 0.7f),
                        border = BorderStroke(1.dp, studioTheme.softCardBorder),
                        modifier = Modifier.testTag("memo_commenter_readonly_badge")
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Lock,
                                contentDescription = null,
                                tint = studioTheme.mutedColor,
                                modifier = Modifier.size(13.dp)
                            )
                            Text(
                                text = "Listen only",
                                style = MaterialTheme.typography.labelSmall,
                                color = studioTheme.mutedColor
                            )
                        }
                    }
                }
            }

            if (canRecord) {
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Button(
                        onClick = onStartOrStopRecordClick,
                        shape = RoundedCornerShape(999.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = StatusRecordingColor,
                            contentColor = Color.White
                        ),
                        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 10.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .minimumInteractiveComponentSize()
                            .testTag("record_memo_button")
                    ) {
                        Icon(
                            imageVector = if (recordingState.isRecording) Icons.Rounded.Stop
                            else Icons.Rounded.FiberManualRecord,
                            contentDescription = null,
                            modifier = Modifier.size(15.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = if (recordingState.isRecording) {
                                "${stringResource(R.string.stop_recording)} ${formatDurationMs(recordingState.elapsedMs)}"
                            } else {
                                stringResource(R.string.record_memo)
                            },
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    if (!recordingState.isRecording && (onImportMp3Click != null || onImportSpotifyClick != null)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            if (onImportMp3Click != null) {
                                OutlinedButton(
                                    onClick = onImportMp3Click,
                                    shape = RoundedCornerShape(999.dp),
                                    border = BorderStroke(1.dp, studioTheme.primaryColor.copy(alpha = 0.45f)),
                                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp),
                                    modifier = Modifier
                                        .weight(1f)
                                        .minimumInteractiveComponentSize()
                                        .testTag("import_mp3_memo_button")
                                ) {
                                    AccentGradientIcon(
                                        imageVector = Icons.Rounded.AudioFile,
                                        contentDescription = null,
                                        modifier = Modifier.size(16.dp)
                                    )
                                    Spacer(modifier = Modifier.width(6.dp))
                                    AccentGradientText(
                                        text = "Import MP3",
                                        style = MaterialTheme.typography.labelLarge,
                                        maxLines = 1
                                    )
                                }
                            }
                            if (onImportSpotifyClick != null) {
                                OutlinedButton(
                                    onClick = onImportSpotifyClick,
                                    shape = RoundedCornerShape(999.dp),
                                    border = BorderStroke(1.dp, studioTheme.primaryColor.copy(alpha = 0.45f)),
                                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp),
                                    modifier = Modifier
                                        .weight(1f)
                                        .minimumInteractiveComponentSize()
                                        .testTag("import_spotify_memo_button")
                                ) {
                                    AccentGradientIcon(
                                        imageVector = Icons.Rounded.MusicNote,
                                        contentDescription = null,
                                        modifier = Modifier.size(16.dp)
                                    )
                                    Spacer(modifier = Modifier.width(6.dp))
                                    AccentGradientText(
                                        text = "Import Spotify",
                                        style = MaterialTheme.typography.labelLarge,
                                        maxLines = 1
                                    )
                                }
                            }
                        }
                    }
                }
            }

            if (!canRecord) {
                Text(
                    text = if (myRole == CollabRole.VIEWER) {
                        "Viewer access: you can listen to all project voice memos, while writers and admins can record."
                    } else {
                        "Commenter access: you can listen to all project voice memos, while writers and admins can record."
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = studioTheme.mutedColor
                )
            }

            if (memos.isNotEmpty()) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    MemoCategoryFilterChip(
                        label = "All (${memos.size})",
                        selected = selectedCategory == null,
                        onClick = { selectedCategory = null }
                    )
                    val entireCount = memos.count { it.structureLabel.isBlank() }
                    MemoCategoryFilterChip(
                        label = if (entireCount > 0) "Entire Song ($entireCount)" else "Entire Song",
                        selected = selectedCategory == "",
                        onClick = {
                            selectedCategory = if (selectedCategory == "") null else ""
                        }
                    )
                    memoStructures.forEach { sec ->
                        val count = memos.count { it.structureLabel.equals(sec, ignoreCase = true) }
                        if (count > 0) {
                            MemoCategoryFilterChip(
                                label = "$sec ($count)",
                                selected = selectedCategory?.equals(sec, ignoreCase = true) == true,
                                onClick = {
                                    selectedCategory = if (selectedCategory?.equals(sec, ignoreCase = true) == true) null else sec
                                }
                            )
                        }
                    }
                }
            }

            if (filteredMemos.isEmpty()) {
                Surface(
                    shape = RoundedCornerShape(18.dp),
                    color = studioTheme.softTintColor.copy(alpha = 0.35f),
                    border = BorderStroke(1.dp, studioTheme.softCardBorder),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Box(
                        modifier = Modifier.padding(16.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = when {
                                memos.isNotEmpty() -> "No voice memos in this category yet."
                                canRecord -> stringResource(R.string.empty_memos)
                                else -> "No voice memos have been recorded for this project yet."
                            },
                            style = MaterialTheme.typography.bodyMedium,
                            color = studioTheme.mutedColor
                        )
                    }
                }
            } else {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    groupedMemos.forEach { (groupTitle, groupItems) ->
                        if (selectedCategory == null || groupedMemos.size > 1) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(top = 4.dp, bottom = 2.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                AccentGradientIcon(
                                    imageVector = if (groupTitle == "Entire Song") Icons.Rounded.Album else Icons.Rounded.GraphicEq,
                                    contentDescription = null,
                                    modifier = Modifier.size(14.dp)
                                )
                                AccentGradientText(
                                    text = "$groupTitle (${groupItems.size})",
                                    style = MaterialTheme.typography.labelLarge
                                )
                            }
                        }
                        groupItems.forEach { memo ->
                            val isThisPlaying = playbackState.playingMemoId == memo.id && playbackState.isPlaying
                            val isThisActive = playbackState.playingMemoId == memo.id
                            val progress = if (isThisActive && playbackState.durationMs > 0) {
                                (playbackState.positionMs.toFloat() / playbackState.durationMs.toFloat()).coerceIn(0f, 1f)
                            } else 0f
                            val canEditOrDelete = myRole == CollabRole.HOST ||
                                myRole == CollabRole.ADMIN ||
                                (myRole == CollabRole.WRITER && (memo.authorId.isBlank() || memo.authorId == myUid))
                            val trackTitle = if (showTrackBadges) trackLookup[memo.trackId]?.name.orEmpty() else ""

                            Surface(
                                shape = RoundedCornerShape(18.dp),
                                color = studioTheme.softTintColor.copy(alpha = 0.3f),
                                border = BorderStroke(1.dp, studioTheme.softCardBorder),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("memo_row_${memo.id}")
                            ) {
                            Column(modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp)) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    IconButton(
                                        onClick = {
                                            scope.launch {
                                                val audioFile = resolvePlayableFile(memo)
                                                if (audioFile != null) {
                                                    memoAudio.togglePlay(scope, memo.id, audioFile)
                                                } else {
                                                    onUnavailableAudio()
                                                }
                                            }
                                        },
                                        modifier = Modifier.minimumInteractiveComponentSize()
                                    ) {
                                        AccentGradientIcon(
                                            imageVector = if (isThisPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                                            contentDescription = if (isThisPlaying) "Pause memo" else "Play memo"
                                        )
                                    }
                                    Column(
                                        modifier = Modifier.weight(1f),
                                        verticalArrangement = Arrangement.spacedBy(3.dp)
                                    ) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        Text(
                                            text = memo.name,
                                            style = MaterialTheme.typography.titleMedium,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                            modifier = Modifier.weight(1f)
                                        )
                                        Text(
                                            text = formatDurationMs(memo.durationMs),
                                            style = MaterialTheme.typography.labelSmall,
                                            color = studioTheme.mutedColor
                                        )
                                    }
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                                            modifier = Modifier.horizontalScroll(rememberScrollState())
                                        ) {
                                            Surface(
                                                shape = RoundedCornerShape(999.dp),
                                                color = if (memo.structureLabel.isBlank()) {
                                                    studioTheme.softTintColor
                                                } else {
                                                    studioTheme.primaryColor.copy(alpha = 0.14f)
                                                }
                                            ) {
                                                Row(
                                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp),
                                                    verticalAlignment = Alignment.CenterVertically,
                                                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                                                ) {
                                                    AccentGradientIcon(
                                                        imageVector = if (memo.structureLabel.isBlank()) {
                                                            Icons.Rounded.Album
                                                        } else {
                                                            Icons.Rounded.GraphicEq
                                                        },
                                                        contentDescription = null,
                                                        modifier = Modifier.size(11.dp)
                                                    )
                                                    AccentGradientText(
                                                        text = memo.categoryLabel(),
                                                        style = MaterialTheme.typography.labelSmall
                                                    )
                                                }
                                            }
                                            if (trackTitle.isNotBlank()) {
                                                Surface(
                                                    shape = RoundedCornerShape(999.dp),
                                                    color = studioTheme.bgColor,
                                                    border = BorderStroke(1.dp, studioTheme.softCardBorder)
                                                ) {
                                                    Row(
                                                        modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp),
                                                        verticalAlignment = Alignment.CenterVertically,
                                                        horizontalArrangement = Arrangement.spacedBy(3.dp)
                                                    ) {
                                                        Icon(
                                                            imageVector = Icons.Rounded.MusicNote,
                                                            contentDescription = null,
                                                            tint = studioTheme.mutedColor,
                                                            modifier = Modifier.size(11.dp)
                                                        )
                                                        Text(
                                                            text = trackTitle,
                                                            style = MaterialTheme.typography.labelSmall,
                                                            color = studioTheme.mutedColor,
                                                            maxLines = 1,
                                                            overflow = TextOverflow.Ellipsis
                                                        )
                                                    }
                                                }
                                            }
                                            if (memo.authorId.isNotBlank()) {
                                                val authorText = if (memo.authorUsername.isNotBlank()) {
                                                    "@${memo.authorUsername}"
                                                } else {
                                                    memo.authorTitle()
                                                }
                                                Text(
                                                    text = "by $authorText",
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = studioTheme.mutedColor,
                                                    maxLines = 1
                                                )
                                            }
                                        }
                                    }
                                }
                                if (onDownloadMp3 != null || canEditOrDelete) {
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(start = 6.dp),
                                        horizontalArrangement = Arrangement.End,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        if (onDownloadMp3 != null) {
                                            OutlinedButton(
                                                onClick = { onDownloadMp3(memo) },
                                                shape = RoundedCornerShape(999.dp),
                                                border = BorderStroke(1.dp, studioTheme.softCardBorder),
                                                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                                                modifier = Modifier
                                                    .minimumInteractiveComponentSize()
                                                    .testTag("download_mp3_${memo.id}")
                                            ) {
                                                AccentGradientIcon(
                                                    imageVector = Icons.Rounded.Download,
                                                    contentDescription = null,
                                                    modifier = Modifier.size(14.dp)
                                                )
                                                Spacer(modifier = Modifier.width(4.dp))
                                                AccentGradientText(
                                                    text = "Save MP3",
                                                    style = MaterialTheme.typography.labelSmall
                                                )
                                            }
                                        }
                                        if (canEditOrDelete) {
                                            if (onEditAudioMemo != null) {
                                                IconButton(
                                                    onClick = { onEditAudioMemo(memo) },
                                                    modifier = Modifier
                                                        .minimumInteractiveComponentSize()
                                                        .testTag("edit_audio_memo_${memo.id}")
                                                ) {
                                                    Icon(
                                                        imageVector = Icons.Rounded.GraphicEq,
                                                        contentDescription = "Trim or edit memo audio",
                                                        tint = studioTheme.primaryColor,
                                                        modifier = Modifier.size(18.dp)
                                                    )
                                                }
                                            }
                                            IconButton(
                                                onClick = { onEditMemo(memo) },
                                                modifier = Modifier.minimumInteractiveComponentSize()
                                            ) {
                                                Icon(
                                                    imageVector = Icons.Rounded.Edit,
                                                    contentDescription = "Rename or reassign memo",
                                                    tint = studioTheme.mutedColor,
                                                    modifier = Modifier.size(18.dp)
                                                )
                                            }
                                            IconButton(
                                                onClick = { onDeleteMemo(memo) },
                                                modifier = Modifier.minimumInteractiveComponentSize()
                                            ) {
                                                Icon(
                                                    imageVector = Icons.Rounded.Close,
                                                    contentDescription = "Delete memo",
                                                    tint = studioTheme.mutedColor,
                                                    modifier = Modifier.size(18.dp)
                                                )
                                            }
                                        }
                                    }
                                }
                                if (isThisActive) {
                                    LinearProgressIndicator(
                                        progress = { progress },
                                        color = studioTheme.primaryColor,
                                        trackColor = studioTheme.borderColor,
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(horizontal = 8.dp, vertical = 4.dp)
                                            .clip(RoundedCornerShape(999.dp))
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
private fun MemoCategoryFilterChip(
    label: String,
    selected: Boolean,
    onClick: () -> Unit
) {
    val studioTheme = LocalStudioTheme.current
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(999.dp),
        color = Color.Transparent,
        border = BorderStroke(
            1.dp,
            if (selected) studioTheme.primaryColor else studioTheme.softCardBorder
        ),
        modifier = Modifier.minimumInteractiveComponentSize()
    ) {
        Box(
            modifier = Modifier.background(
                brush = if (selected) studioTheme.accentBrush else SolidColor(studioTheme.bgColor),
                shape = RoundedCornerShape(999.dp)
            )
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium,
                color = if (selected) studioTheme.onAccent else MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp)
            )
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SaveOrEditVoiceMemoDialog(
    titleLabel: String,
    initialName: String,
    initialStructureLabel: String,
    initialTrackId: String,
    durationMs: Long,
    previewFile: File?,
    memoAudio: VoiceMemoAudioController,
    playbackState: PlaybackState,
    availableTracks: List<TrackItem>,
    onConfirm: (name: String, structureLabel: String, trackId: String) -> Unit,
    onDismiss: () -> Unit
) {
    val studioTheme = LocalStudioTheme.current
    val scope = rememberCoroutineScope()
    var memoName by remember { mutableStateOf(initialName) }
    var selectedTrackId by remember { mutableStateOf(initialTrackId) }
    var selectedStructure by remember { mutableStateOf(initialStructureLabel) }

    val selectedTrack = availableTracks.firstOrNull { it.id == selectedTrackId } ?: availableTracks.firstOrNull()
    val structureChoices = remember(selectedTrack?.lyrics) {
        selectedTrack?.let {
            LyricAnalyzer.resolveOrderedSections(it.lyrics)
                .map { sec -> sec.displayLabel.trim() }
                .filter { label -> label.isNotEmpty() && !label.equals("Intro / Unlabeled", ignoreCase = true) }
                .distinctBy { label -> label.lowercase() }
        }.orEmpty()
    }
    val effectiveStructure = remember(selectedStructure, structureChoices) {
        structureChoices.firstOrNull { it.equals(selectedStructure.trim(), ignoreCase = true) } ?: ""
    }

    val previewId = remember(previewFile?.name) { "preview_${previewFile?.name ?: "memo"}" }
    val isPreviewPlaying = playbackState.playingMemoId == previewId && playbackState.isPlaying
    val imeGuard = rememberWindowImeGuard()

    AlertDialog(
        onDismissRequest = {
            if (playbackState.playingMemoId == previewId) memoAudio.stopPlayback()
            onDismiss()
        },
        properties = DialogProperties(dismissOnBackPress = !imeGuard.shouldBlockBackDismiss),
        title = {
            WindowImeGuardEffect(imeGuard)
            Text(titleLabel)
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 430.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                if (previewFile != null) {
                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = studioTheme.softTintColor.copy(alpha = 0.4f),
                        border = BorderStroke(1.dp, studioTheme.softCardBorder),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            OutlinedButton(
                                onClick = { memoAudio.togglePlay(scope, previewId, previewFile) },
                                shape = RoundedCornerShape(999.dp),
                                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp)
                            ) {
                                Icon(
                                    imageVector = if (isPreviewPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                                    contentDescription = null,
                                    modifier = Modifier.size(16.dp)
                                )
                                Spacer(modifier = Modifier.width(4.dp))
                                Text(if (isPreviewPlaying) "Pause" else "Preview")
                            }
                            AccentGradientText(
                                text = formatDurationMs(durationMs),
                                style = MaterialTheme.typography.labelLarge
                            )
                        }
                    }
                }

                OutlinedTextField(
                    value = memoName,
                    onValueChange = { if (it.length <= 80) memoName = it },
                    label = { Text("Memo title") },
                    placeholder = { Text("e.g., Chorus Hook Idea") },
                    singleLine = true,
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("memo_name_input")
                )

                if (availableTracks.size > 1) {
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        AccentGradientText(
                            text = "Track",
                            style = MaterialTheme.typography.labelLarge
                        )
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            availableTracks.forEach { t ->
                                val active = t.id == (selectedTrack?.id ?: selectedTrackId)
                                Surface(
                                    onClick = { selectedTrackId = t.id },
                                    shape = RoundedCornerShape(999.dp),
                                    color = Color.Transparent,
                                    border = BorderStroke(
                                        1.dp,
                                        if (active) studioTheme.primaryColor else studioTheme.softCardBorder
                                    )
                                ) {
                                    Box(
                                        modifier = Modifier.background(
                                            brush = if (active) studioTheme.accentBrush else SolidColor(studioTheme.bgColor),
                                            shape = RoundedCornerShape(999.dp)
                                        )
                                    ) {
                                        Text(
                                            text = t.name,
                                            style = MaterialTheme.typography.labelMedium,
                                            color = if (active) studioTheme.onAccent else MaterialTheme.colorScheme.onSurface,
                                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    AccentGradientText(
                        text = "Assign to structure or entire song",
                        style = MaterialTheme.typography.labelLarge
                    )
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        val isEntire = effectiveStructure.isBlank()
                        Surface(
                            onClick = { selectedStructure = "" },
                            shape = RoundedCornerShape(999.dp),
                            color = Color.Transparent,
                            border = BorderStroke(
                                1.dp,
                                if (isEntire) studioTheme.primaryColor else studioTheme.softCardBorder
                            ),
                            modifier = Modifier.testTag("memo_cat_entire_track")
                        ) {
                            Box(
                                modifier = Modifier.background(
                                    brush = if (isEntire) studioTheme.accentBrush else SolidColor(studioTheme.bgColor),
                                    shape = RoundedCornerShape(999.dp)
                                )
                            ) {
                                Text(
                                    text = "Entire Song",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = if (isEntire) studioTheme.onAccent else MaterialTheme.colorScheme.onSurface,
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp)
                                )
                            }
                        }
                        structureChoices.forEach { sec ->
                            val active = effectiveStructure.equals(sec, ignoreCase = true)
                            Surface(
                                onClick = { selectedStructure = sec },
                                shape = RoundedCornerShape(999.dp),
                                color = Color.Transparent,
                                border = BorderStroke(
                                    1.dp,
                                    if (active) studioTheme.primaryColor else studioTheme.softCardBorder
                                ),
                                modifier = Modifier.testTag("memo_cat_$sec")
                            ) {
                                Box(
                                    modifier = Modifier.background(
                                        brush = if (active) studioTheme.accentBrush else SolidColor(studioTheme.bgColor),
                                        shape = RoundedCornerShape(999.dp)
                                    )
                                ) {
                                    Text(
                                        text = sec,
                                        style = MaterialTheme.typography.labelMedium,
                                        color = if (active) studioTheme.onAccent else MaterialTheme.colorScheme.onSurface,
                                        modifier = Modifier.padding(horizontal = 11.dp, vertical = 7.dp)
                                    )
                                }
                            }
                        }
                    }
                    if (structureChoices.isEmpty()) {
                        Text(
                            text = "Add structure tags like [Verse] or [Chorus] in Lyrics to assign this memo to a section.",
                            style = MaterialTheme.typography.bodySmall,
                            color = studioTheme.mutedColor
                        )
                    }
                }
            }
        },
        confirmButton = {
            AccentFilledButton(
                onClick = {
                    if (playbackState.playingMemoId == previewId) memoAudio.stopPlayback()
                    val finalTrackId = selectedTrack?.id ?: selectedTrackId
                    onConfirm(
                        memoName.trim().ifEmpty { "Voice Memo" },
                        effectiveStructure,
                        finalTrackId
                    )
                },
                modifier = Modifier.testTag("memo_dialog_save_button")
            ) {
                Text("Save Memo")
            }
        },
        dismissButton = {
            TextButton(
                onClick = {
                    if (playbackState.playingMemoId == previewId) memoAudio.stopPlayback()
                    onDismiss()
                }
            ) {
                Text(stringResource(R.string.cancel))
            }
        }
    )
}

@Composable
fun ImportSpotifyMemoDialog(
    onDownloadAudioUrl: suspend (String) -> Result<ImportedMemoAudio>,
    onImported: (fileName: String, durationMs: Long, suggestedTitle: String, albumSummary: String) -> Unit,
    onDismiss: () -> Unit
) {
    val studioTheme = LocalStudioTheme.current
    val scope = rememberCoroutineScope()
    var urlInput by remember { mutableStateOf("") }
    var isWorking by remember { mutableStateOf(false) }
    var statusText by remember { mutableStateOf<String?>(null) }
    var errorMessage by remember { mutableStateOf<String?>(null) }
    var resolvedAlbum by remember { mutableStateOf<SongReferenceService.SpotifyAlbumResolution?>(null) }

    suspend fun importTrackLink(trackUrlOrId: String) {
        statusText = "Matching canonical album release..."
        val resolvedResult = SongReferenceService.resolveSpotifyTrackForAudioImport(trackUrlOrId)
        if (resolvedResult.isFailure) {
            errorMessage = resolvedResult.exceptionOrNull()?.localizedMessage
                ?: "Could not resolve Spotify track preview."
            statusText = null
            isWorking = false
            return
        }
        val track = resolvedResult.getOrThrow()
        statusText = "Converting “${track.title}” (${track.albumName})..."
        val dlResult = onDownloadAudioUrl(track.audioPreviewUrl)
        if (dlResult.isFailure) {
            errorMessage = dlResult.exceptionOrNull()?.localizedMessage
                ?: "Could not download audio preview."
            statusText = null
            isWorking = false
            return
        }
        val imported = dlResult.getOrThrow()
        val suggested = buildString {
            append(track.title.trim())
            if (track.artist.isNotBlank()) {
                append(" — ")
                append(track.artist.trim())
            }
        }.take(80)
        val releaseNote = buildString {
            append(if (track.isAlbumVersion) "Album release: " else "Release: ")
            append(track.albumName.ifBlank { track.title })
        }
        isWorking = false
        statusText = null
        onImported(imported.fileName, imported.durationMs, suggested, releaseNote)
    }

    val imeGuard = rememberWindowImeGuard()

    AlertDialog(
        onDismissRequest = { if (!isWorking) onDismiss() },
        properties = DialogProperties(dismissOnBackPress = !imeGuard.shouldBlockBackDismiss),
        containerColor = studioTheme.cardColor,
        titleContentColor = MaterialTheme.colorScheme.onSurface,
        textContentColor = MaterialTheme.colorScheme.onSurface,
        title = {
            WindowImeGuardEffect(imeGuard)
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                AccentGradientIcon(
                    imageVector = Icons.Rounded.MusicNote,
                    contentDescription = null,
                    modifier = Modifier.size(22.dp)
                )
                Text(
                    text = "Import from Spotify",
                    fontWeight = FontWeight.Bold
                )
            }
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(
                    text = "Paste a Spotify song or album URL. Album releases are prioritized over single or compilation duplicates before saving to Voice Memos.",
                    style = MaterialTheme.typography.bodySmall,
                    color = studioTheme.mutedColor
                )

                OutlinedTextField(
                    value = urlInput,
                    onValueChange = {
                        urlInput = it
                        errorMessage = null
                        if (resolvedAlbum != null) resolvedAlbum = null
                    },
                    enabled = !isWorking,
                    label = { Text("Spotify track or album link") },
                    placeholder = { Text("https://open.spotify.com/track/...") },
                    singleLine = true,
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = studioTheme.primaryColor,
                        unfocusedBorderColor = studioTheme.softCardBorder,
                        focusedLabelColor = studioTheme.primaryColor,
                        unfocusedLabelColor = studioTheme.mutedColor,
                        focusedTextColor = MaterialTheme.colorScheme.onSurface,
                        unfocusedTextColor = MaterialTheme.colorScheme.onSurface
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("spotify_memo_url_input")
                )

                if (statusText != null) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(16.dp),
                            strokeWidth = 2.dp,
                            color = studioTheme.primaryColor
                        )
                        Text(
                            text = statusText!!,
                            style = MaterialTheme.typography.labelMedium,
                            color = studioTheme.primaryColor
                        )
                    }
                }

                if (errorMessage != null) {
                    Text(
                        text = errorMessage!!,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error,
                        modifier = Modifier.testTag("spotify_memo_error_text")
                    )
                }

                resolvedAlbum?.let { album ->
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = studioTheme.softTintColor.copy(alpha = 0.55f),
                        border = BorderStroke(1.dp, studioTheme.softCardBorder),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(10.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Album,
                                    contentDescription = null,
                                    tint = studioTheme.primaryColor,
                                    modifier = Modifier.size(16.dp)
                                )
                                Text(
                                    text = "${album.albumName} · ${album.artist}",
                                    style = MaterialTheme.typography.labelLarge,
                                    fontWeight = FontWeight.SemiBold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            Text(
                                text = "Select a track from this album to import its preview as a voice memo:",
                                style = MaterialTheme.typography.labelSmall,
                                color = studioTheme.mutedColor
                            )
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(max = 220.dp)
                                    .verticalScroll(rememberScrollState()),
                                verticalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                album.tracks.forEach { trackOption ->
                                    Surface(
                                        shape = RoundedCornerShape(10.dp),
                                        color = studioTheme.cardColor,
                                        border = BorderStroke(1.dp, studioTheme.softCardBorder),
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .minimumInteractiveComponentSize()
                                            .clickable(enabled = !isWorking) {
                                                errorMessage = null
                                                isWorking = true
                                                scope.launch {
                                                    importTrackLink(trackOption.spotifyUrl)
                                                }
                                            }
                                            .testTag("spotify_album_track_${trackOption.trackNumber}")
                                    ) {
                                        Row(
                                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 10.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                                        ) {
                                            Text(
                                                text = "${trackOption.trackNumber}.",
                                                style = MaterialTheme.typography.labelMedium,
                                                color = studioTheme.mutedColor
                                            )
                                            Column(modifier = Modifier.weight(1f)) {
                                                Text(
                                                    text = trackOption.title,
                                                    style = MaterialTheme.typography.bodySmall,
                                                    fontWeight = FontWeight.Medium,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis
                                                )
                                                if (trackOption.artist.isNotBlank()) {
                                                    Text(
                                                        text = trackOption.artist,
                                                        style = MaterialTheme.typography.labelSmall,
                                                        color = studioTheme.mutedColor,
                                                        maxLines = 1,
                                                        overflow = TextOverflow.Ellipsis
                                                    )
                                                }
                                            }
                                            Icon(
                                                imageVector = Icons.Rounded.Download,
                                                contentDescription = "Import track preview",
                                                tint = studioTheme.primaryColor,
                                                modifier = Modifier.size(18.dp)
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
            if (resolvedAlbum == null) {
                AccentFilledButton(
                    enabled = !isWorking && urlInput.isNotBlank(),
                    onClick = {
                        val trimmed = urlInput.trim()
                        if (trimmed.isEmpty()) return@AccentFilledButton
                        errorMessage = null
                        isWorking = true
                        scope.launch {
                            if (SongReferenceService.looksLikeSpotifyAlbumInput(trimmed)) {
                                statusText = "Loading album tracks..."
                                val albumRes = SongReferenceService.resolveSpotifyAlbum(trimmed)
                                if (albumRes.isFailure) {
                                    errorMessage = albumRes.exceptionOrNull()?.localizedMessage
                                        ?: "Could not load Spotify album."
                                    statusText = null
                                    isWorking = false
                                } else {
                                    resolvedAlbum = albumRes.getOrThrow()
                                    statusText = null
                                    isWorking = false
                                }
                            } else {
                                importTrackLink(trimmed)
                            }
                        }
                    },
                    modifier = Modifier.testTag("spotify_memo_import_confirm")
                ) {
                    Text(if (isWorking) "Importing..." else "Import")
                }
            }
        },
        dismissButton = {
            TextButton(
                enabled = !isWorking,
                onClick = onDismiss
            ) {
                Text(stringResource(R.string.cancel))
            }
        }
    )
}
