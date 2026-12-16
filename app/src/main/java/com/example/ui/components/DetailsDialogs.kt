package com.example.ui.components

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ArrowDropDown
import androidx.compose.material.icons.rounded.CalendarMonth
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.DialogProperties
import com.example.R
import com.example.data.model.ProjectFolder
import com.example.data.model.ProjectType
import com.example.data.model.TrackItem
import com.example.ui.theme.LocalStudioTheme
import kotlinx.coroutines.launch
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun FolderDetailsDialog(
    projectType: ProjectType,
    existingFolder: ProjectFolder?,
    genreSuggestions: List<String>,
    resolveCoverFile: (String) -> File?,
    onSaveCroppedCover: suspend (android.graphics.Bitmap) -> String,
    onConfirm: (name: String, genre: String, mood: String, targetDate: String, notes: String, coverFileName: String) -> Unit,
    onDismiss: () -> Unit
) {
    val studioTheme = LocalStudioTheme.current
    val scope = rememberCoroutineScope()

    var name by remember { mutableStateOf(existingFolder?.name ?: "") }
    var genre by remember { mutableStateOf(existingFolder?.genre ?: "") }
    var mood by remember { mutableStateOf(existingFolder?.mood ?: "") }
    var targetDate by remember { mutableStateOf(existingFolder?.targetDate ?: "") }
    var notes by remember { mutableStateOf(existingFolder?.notes ?: "") }
    var coverFileName by remember { mutableStateOf(existingFolder?.coverFileName ?: "") }
    var coverData by remember { mutableStateOf(existingFolder?.coverData ?: "") }
    var pendingCropUri by remember { mutableStateOf<Uri?>(null) }
    var coverSaving by remember { mutableStateOf(false) }
    var showDatePicker by remember { mutableStateOf(false) }

    val photoPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) pendingCropUri = uri
    }

    pendingCropUri?.let { uri ->
        CropCoverDialog(
            imageUri = uri,
            onCropped = { bitmap ->
                pendingCropUri = null
                coverSaving = true
                scope.launch {
                    runCatching { onSaveCroppedCover(bitmap) }
                        .onSuccess { saved ->
                            coverFileName = saved
                            coverData = ""
                        }
                    coverSaving = false
                }
            },
            onDismiss = { pendingCropUri = null }
        )
    }

    val dateImeGuard = rememberWindowImeGuard()

    if (showDatePicker) {
        val pickerState = rememberDatePickerState()
        DatePickerDialog(
            onDismissRequest = { showDatePicker = false },
            properties = DialogProperties(dismissOnBackPress = !dateImeGuard.shouldBlockBackDismiss),
            confirmButton = {
                WindowImeGuardEffect(dateImeGuard)
                TextButton(
                    onClick = {
                        pickerState.selectedDateMillis?.let { millis ->
                            val sdf = SimpleDateFormat("yyyy-MM-dd", Locale.US).apply {
                                timeZone = TimeZone.getTimeZone("UTC")
                            }
                            targetDate = sdf.format(Date(millis))
                        }
                        showDatePicker = false
                    }
                ) {
                    Text(stringResource(R.string.save))
                }
            },
            dismissButton = {
                TextButton(onClick = { showDatePicker = false }) {
                    Text(stringResource(R.string.cancel))
                }
            }
        ) {
            DatePicker(state = pickerState)
        }
    }

    val isNew = existingFolder == null
    val folderImeGuard = rememberWindowImeGuard()
    AlertDialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(dismissOnBackPress = !folderImeGuard.shouldBlockBackDismiss),
        shape = RoundedCornerShape(26.dp),
        containerColor = studioTheme.cardColor,
        title = {
            WindowImeGuardEffect(folderImeGuard)
            Text(
                text = if (isNew) "New ${projectType.singularLabel}" else "Details",
                style = MaterialTheme.typography.titleLarge
            )
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    CoverArtBox(
                        coverFile = resolveCoverFile(coverFileName),
                        coverData = coverData,
                        size = 68.dp,
                        cornerRadius = 3.5.dp,
                        onClick = {
                            photoPickerLauncher.launch(
                                PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                            )
                        }
                    )
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Cover Art (Optional)",
                            style = MaterialTheme.typography.bodyMedium,
                            color = studioTheme.mutedColor
                        )
                        if (coverFileName.isNotBlank() || coverData.isNotBlank()) {
                            TextButton(onClick = {
                                coverFileName = ""
                                coverData = ""
                            }) {
                                Text(stringResource(R.string.remove_image))
                            }
                        }
                    }
                }

                OutlinedTextField(
                    value = name,
                    onValueChange = { if (it.length <= 80) name = it },
                    label = { Text("Name") },
                    singleLine = true,
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier.fillMaxWidth()
                )

                Text(
                    text = "Genre(s)",
                    style = MaterialTheme.typography.labelMedium,
                    color = studioTheme.mutedColor
                )
                GenreTagEditor(
                    genreCsv = genre,
                    suggestions = genreSuggestions,
                    onGenreChange = { genre = it.take(200) }
                )

                OutlinedTextField(
                    value = mood,
                    onValueChange = { if (it.length <= 120) mood = it },
                    label = { Text("Mood or Theme") },
                    singleLine = true,
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier.fillMaxWidth()
                )

                OutlinedTextField(
                    value = targetDate,
                    onValueChange = { if (it.length <= 40) targetDate = it },
                    label = { Text("Target Release") },
                    placeholder = { Text("YYYY-MM-DD") },
                    singleLine = true,
                    shape = RoundedCornerShape(16.dp),
                    trailingIcon = {
                        IconButton(onClick = { showDatePicker = true }) {
                            Icon(
                                imageVector = Icons.Rounded.CalendarMonth,
                                contentDescription = "Pick target release date"
                            )
                        }
                    },
                    modifier = Modifier.fillMaxWidth()
                )

                OutlinedTextField(
                    value = notes,
                    onValueChange = { if (it.length <= 2000) notes = it },
                    label = { Text("Description") },
                    minLines = 2,
                    maxLines = 4,
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            AccentFilledButton(
                enabled = !coverSaving,
                onClick = {
                    val finalName = name.trim().ifEmpty { "Untitled ${projectType.singularLabel}" }
                    onConfirm(finalName, genre, mood, targetDate, notes, coverFileName)
                }
            ) {
                Text(if (isNew) "Create ${projectType.singularLabel}" else stringResource(R.string.save))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.cancel))
            }
        }
    )
}

@Composable
fun TrackDetailsDialog(
    parentFolder: ProjectFolder,
    allFolders: List<ProjectFolder>,
    existingTrack: TrackItem?,
    genreSuggestions: List<String>,
    resolveCoverFile: (String) -> File?,
    onSaveCroppedCover: suspend (android.graphics.Bitmap) -> String,
    onDuplicate: (() -> Unit)? = null,
    onConfirm: (targetFolderId: String, name: String, genre: String, bpm: Long, mood: String, coverFileName: String) -> Unit,
    onDismiss: () -> Unit
) {
    val studioTheme = LocalStudioTheme.current
    val scope = rememberCoroutineScope()
    val isNew = existingTrack == null

    var name by remember { mutableStateOf(existingTrack?.name ?: "") }
    var genre by remember { mutableStateOf(existingTrack?.genre ?: parentFolder.genre) }
    var bpmText by remember { mutableStateOf(existingTrack?.bpm?.takeIf { it > 0L }?.toString() ?: "") }
    var mood by remember { mutableStateOf(existingTrack?.mood ?: "") }
    var coverFileName by remember { mutableStateOf(existingTrack?.coverFileName ?: "") }
    var coverData by remember { mutableStateOf(existingTrack?.coverData ?: "") }
    var targetFolderId by remember { mutableStateOf(existingTrack?.folderId ?: parentFolder.id) }
    var folderMenuExpanded by remember { mutableStateOf(false) }
    var pendingCropUri by remember { mutableStateOf<Uri?>(null) }
    var coverSaving by remember { mutableStateOf(false) }

    val photoPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) pendingCropUri = uri
    }

    pendingCropUri?.let { uri ->
        CropCoverDialog(
            imageUri = uri,
            onCropped = { bitmap ->
                pendingCropUri = null
                coverSaving = true
                scope.launch {
                    runCatching { onSaveCroppedCover(bitmap) }
                        .onSuccess { saved ->
                            coverFileName = saved
                            coverData = ""
                        }
                    coverSaving = false
                }
            },
            onDismiss = { pendingCropUri = null }
        )
    }

    val effectiveCover = resolveCoverFile(coverFileName)
        ?: if (coverFileName.isBlank() && coverData.isBlank()) resolveCoverFile(parentFolder.coverFileName) else null
    val effectiveCoverData = coverData.ifBlank {
        if (coverFileName.isBlank()) parentFolder.coverData else ""
    }

    val trackImeGuard = rememberWindowImeGuard()

    AlertDialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(dismissOnBackPress = !trackImeGuard.shouldBlockBackDismiss),
        shape = RoundedCornerShape(26.dp),
        containerColor = studioTheme.cardColor,
        title = {
            WindowImeGuardEffect(trackImeGuard)
            Text(
                text = if (isNew) "New Track" else "Details",
                style = MaterialTheme.typography.titleLarge
            )
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    CoverArtBox(
                        coverFile = effectiveCover,
                        coverData = effectiveCoverData,
                        size = 68.dp,
                        cornerRadius = 3.5.dp,
                        onClick = {
                            photoPickerLauncher.launch(
                                PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                            )
                        }
                    )
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Cover art, optional. Leave empty to use the folder cover.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = studioTheme.mutedColor
                        )
                        if (coverFileName.isNotBlank() || coverData.isNotBlank()) {
                            TextButton(onClick = {
                                coverFileName = ""
                                coverData = ""
                            }) {
                                Text(stringResource(R.string.remove_image))
                            }
                        }
                    }
                }

                OutlinedTextField(
                    value = name,
                    onValueChange = { if (it.length <= 80) name = it },
                    label = { Text("Title") },
                    singleLine = true,
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier.fillMaxWidth()
                )

                Text(
                    text = "Genre(s)",
                    style = MaterialTheme.typography.labelMedium,
                    color = studioTheme.mutedColor
                )
                GenreTagEditor(
                    genreCsv = genre,
                    suggestions = genreSuggestions,
                    onGenreChange = { genre = it.take(200) }
                )

                OutlinedTextField(
                    value = bpmText,
                    onValueChange = { raw ->
                        if (raw.all { it.isDigit() } && raw.length <= 3) bpmText = raw
                    },
                    label = { Text("Tempo (BPM)") },
                    placeholder = { Text("20–300") },
                    singleLine = true,
                    shape = RoundedCornerShape(16.dp),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    modifier = Modifier.fillMaxWidth()
                )

                OutlinedTextField(
                    value = mood,
                    onValueChange = { if (it.length <= 120) mood = it },
                    label = { Text("Mood or Vibe") },
                    singleLine = true,
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier.fillMaxWidth()
                )

                if (!isNew && allFolders.size > 1) {
                    Text(
                        text = "Folder",
                        style = MaterialTheme.typography.labelMedium,
                        color = studioTheme.mutedColor
                    )
                    val selectedFolder = allFolders.firstOrNull { it.id == targetFolderId } ?: parentFolder
                    Box {
                        Surface(
                            onClick = { folderMenuExpanded = true },
                            shape = RoundedCornerShape(999.dp),
                            color = studioTheme.bgColor,
                            border = BorderStroke(1.dp, studioTheme.borderColor),
                            modifier = Modifier
                                .fillMaxWidth()
                                .minimumInteractiveComponentSize()
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 14.dp, vertical = 12.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(selectedFolder.name, style = MaterialTheme.typography.bodyLarge)
                                Icon(Icons.Rounded.ArrowDropDown, contentDescription = "Select folder")
                            }
                        }
                        DropdownMenu(
                            expanded = folderMenuExpanded,
                            onDismissRequest = { folderMenuExpanded = false }
                        ) {
                            allFolders.forEach { folder ->
                                DropdownMenuItem(
                                    text = { Text(folder.name) },
                                    trailingIcon = {
                                        if (folder.id == targetFolderId) {
                                            Icon(Icons.Rounded.Check, contentDescription = null)
                                        }
                                    },
                                    onClick = {
                                        targetFolderId = folder.id
                                        folderMenuExpanded = false
                                    }
                                )
                            }
                        }
                    }
                }

                if (!isNew && onDuplicate != null) {
                    Spacer(modifier = Modifier.height(2.dp))
                    OutlinedButton(
                        onClick = onDuplicate,
                        shape = RoundedCornerShape(999.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(stringResource(R.string.duplicate))
                    }
                }
            }
        },
        confirmButton = {
            AccentFilledButton(
                enabled = !coverSaving,
                onClick = {
                    val finalName = name.trim().ifEmpty { "Untitled" }
                    val parsedBpm = bpmText.toLongOrNull()?.let { if (it in 20L..300L) it else 0L } ?: 0L
                    onConfirm(targetFolderId, finalName, genre, parsedBpm, mood, coverFileName)
                }
            ) {
                Text(if (isNew) "Create & Open Studio" else stringResource(R.string.save))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.cancel))
            }
        }
    )
}

@Composable
fun CoverArtDialog(
    isTrack: Boolean,
    hasCustomCover: Boolean,
    onUploadPickedUri: (Uri) -> Unit,
    onRemoveCover: () -> Unit,
    onDismiss: () -> Unit,
    showMiniCoverToggle: Boolean = false,
    hideMiniCover: Boolean = false,
    onToggleHideMiniCover: ((Boolean) -> Unit)? = null
) {
    val studioTheme = LocalStudioTheme.current
    val photoPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            onUploadPickedUri(uri)
        }
    }

    val coverImeGuard = rememberWindowImeGuard()

    AlertDialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(dismissOnBackPress = !coverImeGuard.shouldBlockBackDismiss),
        shape = RoundedCornerShape(26.dp),
        containerColor = studioTheme.cardColor,
        title = {
            WindowImeGuardEffect(coverImeGuard)
            Text(stringResource(R.string.cover_art_title), style = MaterialTheme.typography.titleLarge)
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(
                    text = if (isTrack) {
                        "Tracks without their own cover use the cover of the folder they are in."
                    } else {
                        "Every track in this folder without its own cover will use this one."
                    },
                    style = MaterialTheme.typography.bodyMedium
                )
                if (isTrack && showMiniCoverToggle && onToggleHideMiniCover != null) {
                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = studioTheme.bgColor,
                        border = BorderStroke(1.dp, studioTheme.softCardBorder),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 12.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "Hide mini album cover",
                                    style = MaterialTheme.typography.titleSmall
                                )
                                Text(
                                    text = "Hide the square folder badge shown on the studio cover.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = studioTheme.mutedColor
                                )
                            }
                            Switch(
                                checked = hideMiniCover,
                                onCheckedChange = onToggleHideMiniCover,
                                modifier = Modifier.testTag("hide_mini_cover_dialog_switch")
                            )
                        }
                    }
                }
            }
        },
        confirmButton = {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                if (hasCustomCover) {
                    OutlinedButton(
                        onClick = onRemoveCover,
                        shape = RoundedCornerShape(999.dp)
                    ) {
                        Text(stringResource(R.string.remove_image))
                    }
                }
                AccentFilledButton(
                    onClick = {
                        photoPickerLauncher.launch(
                            PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                        )
                    }
                ) {
                    Text(stringResource(R.string.upload_image))
                }
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.cancel))
            }
        }
    )
}
