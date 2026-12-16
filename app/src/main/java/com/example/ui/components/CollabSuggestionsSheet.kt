package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.material.icons.rounded.AddPhotoAlternate
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.EditNote
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.RateReview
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.DialogProperties
import android.graphics.Bitmap
import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.material.icons.rounded.ArrowForward
import androidx.compose.material.icons.rounded.Image
import androidx.compose.runtime.rememberCoroutineScope
import com.example.data.model.CollabActivityItem
import com.example.data.model.CollabRole
import com.example.data.model.CollabSuggestionItem
import com.example.data.model.CommentTargetType
import com.example.data.model.FolderSuggestionField
import com.example.data.model.ProjectFolder
import com.example.data.model.PublicProfile
import com.example.data.model.SuggestionStatus
import com.example.data.model.TrackItem
import com.example.export.DiffKind
import com.example.export.LineDiffEngine
import com.example.ui.theme.LocalStudioTheme
import com.example.ui.viewmodel.SocialSnapshot
import java.io.File
import kotlinx.coroutines.launch

data class SuggestionTargetDraft(
    val targetType: String,
    val titleLabel: String,
    val folderId: String = "",
    val trackId: String = "",
    val structureLabel: String = "",
    val structureIndex: Int = -1,
    val lineStart: Int = 0,
    val lineEnd: Int = 0,
    val originalText: String = ""
)

@Composable
fun ProposeEditDialog(
    targetDraft: SuggestionTargetDraft,
    onSubmit: (proposedText: String, note: String, imageData: String) -> Unit,
    onDismiss: () -> Unit
) {
    val studioTheme = LocalStudioTheme.current
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val imeGuard = rememberWindowImeGuard()
    var proposedText by remember(targetDraft) { mutableStateOf(targetDraft.originalText) }
    var note by remember { mutableStateOf("") }
    var pendingImageData by remember { mutableStateOf("") }
    var encodingImage by remember { mutableStateOf(false) }

    val attachPhotoPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            encodingImage = true
            scope.launch {
                val encoded = encodeImageAttachmentData(context, uri)
                encodingImage = false
                if (encoded != null) {
                    pendingImageData = encoded
                } else {
                    Toast.makeText(context, "Could not prepare selected image", Toast.LENGTH_SHORT).show()
                }
            }
        }
    }

    val changed = proposedText.trim() != targetDraft.originalText.trim()

    AlertDialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(dismissOnBackPress = !imeGuard.shouldBlockBackDismiss),
        shape = RoundedCornerShape(26.dp),
        containerColor = studioTheme.cardColor,
        title = {
            WindowImeGuardEffect(imeGuard)
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text("Propose Lyric Edit", style = MaterialTheme.typography.titleLarge)
                AccentGradientText(
                    text = targetDraft.titleLabel,
                    style = MaterialTheme.typography.labelMedium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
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
                if (targetDraft.originalText.isNotBlank()) {
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = studioTheme.bgColor,
                        border = BorderStroke(1.dp, studioTheme.softCardBorder),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(10.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Text(
                                text = "Current text",
                                style = MaterialTheme.typography.labelSmall,
                                color = studioTheme.mutedColor
                            )
                            Text(
                                text = targetDraft.originalText,
                                style = MaterialTheme.typography.bodySmall.copy(fontStyle = FontStyle.Italic),
                                color = studioTheme.mutedColor,
                                maxLines = 4,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
                OutlinedTextField(
                    value = proposedText,
                    onValueChange = { if (it.length <= 4000) proposedText = it },
                    label = { Text("Suggested rewrite") },
                    placeholder = { Text("Write your proposed edit…") },
                    minLines = 3,
                    maxLines = 7,
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("propose_edit_text_input")
                )
                OutlinedTextField(
                    value = note,
                    onValueChange = { if (it.length <= 500) note = it },
                    label = { Text("Note for owner/team (optional)") },
                    placeholder = { Text("e.g. Tightens meter & internal rhyme") },
                    maxLines = 3,
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("propose_edit_note_input")
                )
                AttachmentImagePreviewRow(
                    imageData = pendingImageData,
                    encoding = encodingImage,
                    onRemove = { pendingImageData = "" },
                    label = "Reference photo attached",
                    testTagPrefix = "propose_edit_image"
                )
                OutlinedButton(
                    enabled = !encodingImage,
                    onClick = {
                        attachPhotoPicker.launch(
                            PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                        )
                    },
                    shape = RoundedCornerShape(999.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .minimumInteractiveComponentSize()
                        .testTag("propose_edit_attach_image_button")
                ) {
                    Icon(Icons.Rounded.AddPhotoAlternate, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(if (pendingImageData.isNotBlank()) "Change Photo" else "Attach Photo (optional)")
                }
            }
        },
        confirmButton = {
            AccentFilledButton(
                enabled = changed && proposedText.isNotBlank() && !encodingImage,
                onClick = { onSubmit(proposedText, note.trim(), pendingImageData) },
                modifier = Modifier.testTag("submit_suggestion_button")
            ) {
                Text("Send Suggestion")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancel")
            }
        }
    )
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun CollabSuggestionsSheet(
    titleLabel: String,
    trackId: String = "",
    suggestions: List<CollabSuggestionItem>,
    myUid: String,
    myRole: CollabRole,
    socialSnapshot: SocialSnapshot,
    busy: Boolean = false,
    trackTitlesById: Map<String, String> = emptyMap(),
    onOpenTrack: ((String) -> Unit)? = null,
    onProposeNew: (() -> Unit)? = null,
    onAcceptSuggestion: (CollabSuggestionItem) -> Unit,
    onDismissSuggestion: (CollabSuggestionItem) -> Unit,
    onDeleteSuggestion: (CollabSuggestionItem) -> Unit,
    onInspectAuthor: (PublicProfile) -> Unit,
    onDismiss: () -> Unit
) {
    val studioTheme = LocalStudioTheme.current
    val imeGuard = rememberWindowImeGuard()
    val isFolderMode = trackId.isBlank()
    var scopeFilter by remember(trackId) { mutableStateOf("all") }
    var statusFilter by remember(trackId) { mutableStateOf("open") } // "open" | "all"
    var trackFilter by remember(trackId) { mutableStateOf("") }
    var pendingDelete by remember { mutableStateOf<CollabSuggestionItem?>(null) }
    var fullscreenImageData by remember { mutableStateOf<String?>(null) }

    fullscreenImageData?.let { img ->
        FullScreenImageDialog(imageData = img, onDismiss = { fullscreenImageData = null })
    }

    pendingDelete?.let { item ->
        ConfirmDeleteDialog(
            title = "Delete Suggestion?",
            message = if (item.isFolderSuggestion()) {
                "This will permanently remove this folder edit suggestion."
            } else {
                "This will permanently remove this lyric edit suggestion."
            },
            onConfirm = {
                pendingDelete = null
                onDeleteSuggestion(item)
            },
            onDismiss = { pendingDelete = null }
        )
    }

    val folderTrackFilterIds = remember(suggestions, trackTitlesById, isFolderMode) {
        if (!isFolderMode) emptyList()
        else {
            val idsWithSuggestions = suggestions.map { it.trackId }.filter { it.isNotBlank() }.toSet()
            val orderedKnown = trackTitlesById.keys.filter { it in idsWithSuggestions }
            val extra = idsWithSuggestions.filter { it !in orderedKnown }
            orderedKnown + extra
        }
    }

    val openCount = remember(suggestions) { suggestions.count { it.isOpen() } }
    val baseFiltered = remember(suggestions, statusFilter, trackFilter) {
        suggestions
            .filter { if (statusFilter == "open") it.isOpen() else true }
            .filter { trackFilter.isBlank() || it.trackId == trackFilter }
    }
    fun matchesScope(item: CollabSuggestionItem, scope: String): Boolean = when (scope) {
        in FolderSuggestionField.all -> item.suggestionField == scope
        "track_lyrics" -> !item.isFolderSuggestion()
        CommentTargetType.FOLDER -> item.isFolderSuggestion() && item.suggestionField !in FolderSuggestionField.all
        CommentTargetType.TRACK -> !item.isFolderSuggestion() && item.targetType == CommentTargetType.TRACK
        CommentTargetType.STRUCTURE -> !item.isFolderSuggestion() && item.targetType == CommentTargetType.STRUCTURE
        CommentTargetType.LINES -> !item.isFolderSuggestion() && item.targetType == CommentTargetType.LINES
        else -> true
    }
    val filtered = remember(baseFiltered, scopeFilter) {
        baseFiltered.filter { matchesScope(it, scopeFilter) }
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
                .padding(bottom = 22.dp)
                .testTag("collab_suggestions_sheet"),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
                    Text(
                        text = if (isFolderMode) "Folder Suggestions" else "Song Edit Suggestions",
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.SemiBold
                    )
                    AccentGradientText(
                        text = titleLabel,
                        style = MaterialTheme.typography.labelLarge,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    if (onProposeNew != null && myRole.canUseSuggestions) {
                        OutlinedButton(
                            onClick = onProposeNew,
                            shape = RoundedCornerShape(999.dp),
                            border = BorderStroke(1.dp, studioTheme.primaryColor.copy(alpha = 0.55f)),
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                            modifier = Modifier.minimumInteractiveComponentSize()
                        ) {
                            AccentGradientIcon(
                                imageVector = Icons.Rounded.EditNote,
                                contentDescription = null,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(modifier = Modifier.width(4.dp))
                            AccentGradientText(
                                text = "Propose",
                                style = MaterialTheme.typography.labelMedium
                            )
                        }
                    }
                    CollabRolePill(role = myRole)
                }
            }

            // Open vs All + Scope filter pills tailored to folder vs song suggestions
            val hasTrackLyricsInFolder = remember(suggestions, isFolderMode) {
                isFolderMode && suggestions.any { !it.isFolderSuggestion() }
            }
            val hasLegacyFolderDetails = remember(suggestions, isFolderMode) {
                isFolderMode && suggestions.any { it.isFolderSuggestion() && it.suggestionField !in FolderSuggestionField.all }
            }
            val hasTrackTitleInTrack = remember(suggestions, isFolderMode) {
                !isFolderMode && suggestions.any { it.suggestionField == FolderSuggestionField.TRACK_TITLE }
            }
            val rawCategories = remember(isFolderMode, hasTrackLyricsInFolder, hasLegacyFolderDetails, hasTrackTitleInTrack) {
                if (isFolderMode) {
                    buildList {
                        add("all" to "All")
                        add(FolderSuggestionField.FOLDER_TITLE to "Project Title")
                        add(FolderSuggestionField.TRACK_TITLE to "Track Titles")
                        add(FolderSuggestionField.FOLDER_COVER to "Cover Art")
                        add(FolderSuggestionField.FOLDER_NOTES to "Description")
                        add(FolderSuggestionField.FOLDER_GENRE to "Genre")
                        add(FolderSuggestionField.FOLDER_MOOD to "Mood")
                        add(FolderSuggestionField.FOLDER_TYPE to "Release Type")
                        if (hasLegacyFolderDetails) {
                            add(CommentTargetType.FOLDER to "Other Details")
                        }
                        if (hasTrackLyricsInFolder) {
                            add("track_lyrics" to "Track Lyrics")
                        }
                    }
                } else {
                    buildList {
                        add("all" to "All")
                        add(CommentTargetType.TRACK to "Full Song")
                        add(CommentTargetType.STRUCTURE to "Structures")
                        add(CommentTargetType.LINES to "Lines")
                        if (hasTrackTitleInTrack) {
                            add(FolderSuggestionField.TRACK_TITLE to "Track Title")
                        }
                    }
                }
            }
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                val openActive = statusFilter == "open"
                Surface(
                    onClick = { statusFilter = if (openActive) "all" else "open" },
                    shape = RoundedCornerShape(999.dp),
                    color = if (openActive) studioTheme.softTintColor else studioTheme.bgColor,
                    border = BorderStroke(
                        1.dp,
                        if (openActive) studioTheme.primaryColor else studioTheme.softCardBorder
                    ),
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .testTag("suggestion_status_toggle")
                ) {
                    AccentGradientText(
                        text = if (openActive) "Open ($openCount)" else "All Statuses (${suggestions.size})",
                        style = MaterialTheme.typography.labelMedium.copy(color = studioTheme.mutedColor),
                        useAccent = openActive,
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp)
                    )
                }
                rawCategories.forEach { (key, baseLabel) ->
                    val active = scopeFilter == key
                    val count = if (key == "all") baseFiltered.size else baseFiltered.count { matchesScope(it, key) }
                    val label = if (key == "all" || count > 0) "$baseLabel ($count)" else baseLabel
                    Surface(
                        onClick = { scopeFilter = key },
                        shape = RoundedCornerShape(999.dp),
                        color = if (active) studioTheme.softTintColor else studioTheme.bgColor,
                        border = BorderStroke(
                            1.dp,
                            if (active) studioTheme.primaryColor else studioTheme.softCardBorder
                        ),
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("suggestion_filter_$key")
                    ) {
                        AccentGradientText(
                            text = label,
                            style = MaterialTheme.typography.labelMedium.copy(color = studioTheme.mutedColor),
                            useAccent = active,
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp)
                        )
                    }
                }
            }

            if (trackId.isBlank() && folderTrackFilterIds.size > 1) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    val allTracksActive = trackFilter.isBlank()
                    Surface(
                        onClick = { trackFilter = "" },
                        shape = RoundedCornerShape(999.dp),
                        color = if (allTracksActive) studioTheme.softTintColor else studioTheme.bgColor,
                        border = BorderStroke(
                            1.dp,
                            if (allTracksActive) studioTheme.primaryColor else studioTheme.softCardBorder
                        ),
                        modifier = Modifier.minimumInteractiveComponentSize()
                    ) {
                        AccentGradientText(
                            text = "All Tracks",
                            style = MaterialTheme.typography.labelMedium.copy(color = studioTheme.mutedColor),
                            useAccent = allTracksActive,
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp)
                        )
                    }
                    folderTrackFilterIds.forEach { tid ->
                        val active = trackFilter == tid
                        val tTitle = trackTitlesById[tid]?.ifBlank { "Untitled" } ?: "Track"
                        val count = suggestions.count { it.trackId == tid }
                        Surface(
                            onClick = { trackFilter = if (active) "" else tid },
                            shape = RoundedCornerShape(999.dp),
                            color = if (active) studioTheme.softTintColor else studioTheme.bgColor,
                            border = BorderStroke(
                                1.dp,
                                if (active) studioTheme.primaryColor else studioTheme.softCardBorder
                            ),
                            modifier = Modifier.minimumInteractiveComponentSize()
                        ) {
                            AccentGradientText(
                                text = "$tTitle ($count)",
                                style = MaterialTheme.typography.labelMedium.copy(color = studioTheme.mutedColor),
                                useAccent = active,
                                maxLines = 1,
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp)
                            )
                        }
                    }
                }
            }

            HorizontalDivider(color = studioTheme.softCardBorder)

            LazyColumn(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 160.dp, max = 420.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                if (filtered.isEmpty()) {
                    item(key = "empty_suggestions") {
                        Surface(
                            shape = RoundedCornerShape(18.dp),
                            color = studioTheme.bgColor,
                            border = BorderStroke(1.dp, studioTheme.softCardBorder),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = 26.dp, horizontal = 16.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                AccentGradientIcon(
                                    imageVector = Icons.Rounded.RateReview,
                                    contentDescription = null,
                                    modifier = Modifier.size(22.dp)
                                )
                                val hasHiddenByFilter = suggestions.isNotEmpty()
                                Text(
                                    text = when {
                                        hasHiddenByFilter -> "No matching suggestions"
                                        isFolderMode -> "No folder suggestions yet"
                                        else -> "No song edit suggestions yet"
                                    },
                                    style = MaterialTheme.typography.titleSmall
                                )
                                Text(
                                    text = when {
                                        hasHiddenByFilter ->
                                            "No suggestions match this status or category filter."
                                        isFolderMode && myRole.canUseSuggestions ->
                                            "Tap Propose to suggest changes to the project title, track titles, cover art, genre, mood, release type, or description."
                                        isFolderMode ->
                                            "No suggestions across this folder yet."
                                        myRole.canUseSuggestions ->
                                            "Highlight lines or tap Propose to suggest a lyric change."
                                        else ->
                                            "Collaborators have not proposed lyric edits yet."
                                    },
                                    style = MaterialTheme.typography.bodySmall,
                                    color = studioTheme.mutedColor
                                )
                            }
                        }
                    }
                } else {
                    items(filtered, key = { it.id }) { suggestion ->
                        val authorProfile = socialSnapshot.resolveProfile(
                            suggestion.authorId,
                            suggestion.authorDisplayName,
                            suggestion.authorUsername
                        )
                        val canReview = myRole.canManageTeam && suggestion.isOpen()
                        val canDelete = myRole.canManageTeam || suggestion.authorId == myUid
                        val statusColor = when (suggestion.status) {
                            SuggestionStatus.ACCEPTED -> Color(0xFF10B981)
                            SuggestionStatus.DISMISSED -> studioTheme.mutedColor
                            else -> studioTheme.primaryColor
                        }
                        val statusLabel = when (suggestion.status) {
                            SuggestionStatus.ACCEPTED -> "Accepted"
                            SuggestionStatus.DISMISSED -> "Dismissed"
                            else -> "Open"
                        }

                        Surface(
                            shape = RoundedCornerShape(18.dp),
                            color = studioTheme.bgColor,
                            border = BorderStroke(1.dp, statusColor.copy(alpha = if (suggestion.isOpen()) 0.55f else 0.28f)),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("suggestion_card_${suggestion.id}")
                        ) {
                            Column(
                                modifier = Modifier.padding(14.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.Top,
                                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    ArtistAvatar(
                                        avatarFile = null,
                                        displayName = authorProfile.effectiveTitle(),
                                        size = 34.dp,
                                        avatarData = authorProfile.avatarData,
                                        statusDotColor = authorProfile.availability().color,
                                        statusIcon = authorProfile.availability().icon,
                                        onClick = { onInspectAuthor(authorProfile) }
                                    )
                                    Column(
                                        modifier = Modifier.weight(1f),
                                        verticalArrangement = Arrangement.spacedBy(4.dp)
                                    ) {
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                                        ) {
                                            Text(
                                                text = authorProfile.effectiveTitle(),
                                                style = MaterialTheme.typography.titleSmall,
                                                fontWeight = FontWeight.SemiBold,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis,
                                                modifier = Modifier
                                                    .weight(1f, fill = false)
                                                    .clickable { onInspectAuthor(authorProfile) }
                                            )
                                            if (authorProfile.username.isNotBlank()) {
                                                Text(
                                                    text = "@${authorProfile.username}",
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = studioTheme.mutedColor,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis
                                                )
                                            }
                                        }
                                        FlowRow(
                                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                                            verticalArrangement = Arrangement.spacedBy(4.dp)
                                        ) {
                                            CollabRolePill(role = suggestion.roleEnum())
                                            if (trackId.isBlank() && suggestion.trackId.isNotBlank()) {
                                                val songTitle = trackTitlesById[suggestion.trackId]?.ifBlank { "Untitled" }
                                                if (!songTitle.isNullOrBlank()) {
                                                    Surface(
                                                        onClick = { onOpenTrack?.invoke(suggestion.trackId) },
                                                        enabled = onOpenTrack != null,
                                                        shape = RoundedCornerShape(999.dp),
                                                        color = studioTheme.cardColor,
                                                        border = BorderStroke(1.dp, studioTheme.softCardBorder)
                                                    ) {
                                                        Row(
                                                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                                                            verticalAlignment = Alignment.CenterVertically,
                                                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                                                        ) {
                                                            AccentGradientIcon(
                                                                imageVector = Icons.Rounded.MusicNote,
                                                                contentDescription = null,
                                                                modifier = Modifier.size(12.dp)
                                                            )
                                                            Text(
                                                                text = songTitle,
                                                                style = MaterialTheme.typography.labelSmall,
                                                                maxLines = 1,
                                                                overflow = TextOverflow.Ellipsis
                                                            )
                                                        }
                                                    }
                                                }
                                            }
                                            Surface(
                                                shape = RoundedCornerShape(999.dp),
                                                color = studioTheme.softTintColor
                                            ) {
                                                AccentGradientText(
                                                    text = suggestion.scopeBadge(),
                                                    style = MaterialTheme.typography.labelSmall,
                                                    maxLines = 1,
                                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                                                )
                                            }
                                            Surface(
                                                shape = RoundedCornerShape(999.dp),
                                                color = statusColor.copy(alpha = 0.14f)
                                            ) {
                                                Text(
                                                    text = statusLabel,
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = statusColor,
                                                    fontWeight = FontWeight.SemiBold,
                                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                                                )
                                            }
                                            if (suggestion.createdAt != null) {
                                                Text(
                                                    text = formatTimestampDate(suggestion.createdAt),
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = studioTheme.mutedColor
                                                )
                                            }
                                        }
                                    }
                                    if (canDelete) {
                                        IconButton(
                                            onClick = { pendingDelete = suggestion },
                                            modifier = Modifier.minimumInteractiveComponentSize()
                                        ) {
                                            Icon(
                                                imageVector = Icons.Rounded.DeleteOutline,
                                                contentDescription = "Delete suggestion",
                                                tint = studioTheme.mutedColor,
                                                modifier = Modifier.size(18.dp)
                                            )
                                        }
                                    }
                                }

                                when {
                                    suggestion.isCoverSuggestion() -> {
                                        Surface(
                                            shape = RoundedCornerShape(12.dp),
                                            color = studioTheme.cardColor,
                                            border = BorderStroke(1.dp, studioTheme.softCardBorder),
                                            modifier = Modifier.fillMaxWidth()
                                        ) {
                                            Row(
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .padding(12.dp),
                                                horizontalArrangement = Arrangement.SpaceEvenly,
                                                verticalAlignment = Alignment.CenterVertically
                                            ) {
                                                Column(
                                                    horizontalAlignment = Alignment.CenterHorizontally,
                                                    verticalArrangement = Arrangement.spacedBy(4.dp)
                                                ) {
                                                    Text(
                                                        text = "Current",
                                                        style = MaterialTheme.typography.labelSmall,
                                                        color = studioTheme.mutedColor
                                                    )
                                                    CoverArtBox(
                                                        coverFile = null,
                                                        coverData = suggestion.currentCoverData,
                                                        size = 84.dp,
                                                        cornerRadius = 3.5.dp
                                                    )
                                                }
                                                AccentGradientIcon(
                                                    imageVector = Icons.Rounded.ArrowForward,
                                                    contentDescription = "Suggested cover change",
                                                    modifier = Modifier.size(20.dp)
                                                )
                                                Column(
                                                    horizontalAlignment = Alignment.CenterHorizontally,
                                                    verticalArrangement = Arrangement.spacedBy(4.dp)
                                                ) {
                                                    Text(
                                                        text = "Proposed",
                                                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                                                        color = Color(0xFF10B981)
                                                    )
                                                    CoverArtBox(
                                                        coverFile = null,
                                                        coverData = suggestion.proposedCoverData,
                                                        size = 84.dp,
                                                        cornerRadius = 3.5.dp
                                                    )
                                                }
                                            }
                                        }
                                    }

                                    suggestion.isFolderSuggestion() -> {
                                        Column(
                                            modifier = Modifier.fillMaxWidth(),
                                            verticalArrangement = Arrangement.spacedBy(6.dp)
                                        ) {
                                            Surface(
                                                shape = RoundedCornerShape(12.dp),
                                                color = Color(0xFFEF4444).copy(alpha = 0.08f),
                                                border = BorderStroke(1.dp, Color(0xFFEF4444).copy(alpha = 0.28f)),
                                                modifier = Modifier.fillMaxWidth()
                                            ) {
                                                Column(
                                                    modifier = Modifier.padding(10.dp),
                                                    verticalArrangement = Arrangement.spacedBy(2.dp)
                                                ) {
                                                    Text(
                                                        text = "Current",
                                                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                                                        color = Color(0xFFEF4444)
                                                    )
                                                    Text(
                                                        text = suggestion.quotedText.ifBlank { "(Empty)" },
                                                        style = MaterialTheme.typography.bodyMedium,
                                                        fontStyle = if (suggestion.quotedText.isBlank()) FontStyle.Italic else FontStyle.Normal
                                                    )
                                                }
                                            }
                                            Surface(
                                                shape = RoundedCornerShape(12.dp),
                                                color = Color(0xFF10B981).copy(alpha = 0.09f),
                                                border = BorderStroke(1.dp, Color(0xFF10B981).copy(alpha = 0.34f)),
                                                modifier = Modifier.fillMaxWidth()
                                            ) {
                                                Column(
                                                    modifier = Modifier.padding(10.dp),
                                                    verticalArrangement = Arrangement.spacedBy(2.dp)
                                                ) {
                                                    Text(
                                                        text = "Suggested",
                                                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                                                        color = Color(0xFF10B981)
                                                    )
                                                    Text(
                                                        text = suggestion.proposedText.ifBlank { "(Clear value)" },
                                                        style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium),
                                                        fontStyle = if (suggestion.proposedText.isBlank()) FontStyle.Italic else FontStyle.Normal
                                                    )
                                                }
                                            }
                                        }
                                    }

                                    else -> {
                                        val diffLines = remember(suggestion.quotedText, suggestion.proposedText) {
                                            LineDiffEngine.diffLines(suggestion.quotedText, suggestion.proposedText)
                                        }
                                        Surface(
                                            shape = RoundedCornerShape(12.dp),
                                            color = studioTheme.cardColor,
                                            border = BorderStroke(1.dp, studioTheme.softCardBorder),
                                            modifier = Modifier.fillMaxWidth()
                                        ) {
                                            Column(
                                                modifier = Modifier.padding(10.dp),
                                                verticalArrangement = Arrangement.spacedBy(3.dp)
                                            ) {
                                                diffLines.take(14).forEach { dl ->
                                                    val rowBg = when (dl.kind) {
                                                        DiffKind.ADDED -> Color(0xFF10B981).copy(alpha = 0.14f)
                                                        DiffKind.REMOVED -> Color(0xFFEF4444).copy(alpha = 0.14f)
                                                        DiffKind.CONTEXT -> Color.Transparent
                                                    }
                                                    val prefix = when (dl.kind) {
                                                        DiffKind.ADDED -> "+ "
                                                        DiffKind.REMOVED -> "- "
                                                        DiffKind.CONTEXT -> "  "
                                                    }
                                                    val txtColor = when (dl.kind) {
                                                        DiffKind.ADDED -> Color(0xFF10B981)
                                                        DiffKind.REMOVED -> Color(0xFFEF4444)
                                                        DiffKind.CONTEXT -> studioTheme.mutedColor
                                                    }
                                                    Text(
                                                        text = "$prefix${dl.text}",
                                                        style = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace),
                                                        color = txtColor,
                                                        modifier = Modifier
                                                            .fillMaxWidth()
                                                            .background(rowBg, RoundedCornerShape(6.dp))
                                                            .padding(horizontal = 6.dp, vertical = 2.dp)
                                                    )
                                                }
                                            }
                                        }
                                    }
                                }

                                if (suggestion.note.isNotBlank()) {
                                    Text(
                                        text = suggestion.note,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = studioTheme.mutedColor
                                    )
                                }

                                if (suggestion.imageData.isNotBlank()) {
                                    AttachmentImageCard(
                                        imageData = suggestion.imageData,
                                        contentDescription = "Suggestion reference photo",
                                        onClick = { fullscreenImageData = suggestion.imageData }
                                    )
                                }

                                if (suggestion.reviewedByName.isNotBlank() && !suggestion.isOpen()) {
                                    Text(
                                        text = "${if (suggestion.status == SuggestionStatus.ACCEPTED) "Applied" else "Dismissed"} by ${suggestion.reviewedByName}",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = studioTheme.mutedColor
                                    )
                                }

                                if (canReview) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End)
                                    ) {
                                        OutlinedButton(
                                            enabled = !busy,
                                            onClick = { onDismissSuggestion(suggestion) },
                                            shape = RoundedCornerShape(999.dp),
                                            border = BorderStroke(1.dp, studioTheme.softCardBorder),
                                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                                            modifier = Modifier
                                                .minimumInteractiveComponentSize()
                                                .testTag("dismiss_suggestion_${suggestion.id}")
                                        ) {
                                            Icon(
                                                imageVector = Icons.Rounded.Close,
                                                contentDescription = null,
                                                modifier = Modifier.size(15.dp)
                                            )
                                            Spacer(modifier = Modifier.width(4.dp))
                                            Text("Dismiss", maxLines = 1)
                                        }
                                        AccentFilledButton(
                                            enabled = !busy,
                                            onClick = { onAcceptSuggestion(suggestion) },
                                            contentPadding = PaddingValues(horizontal = 14.dp, vertical = 6.dp),
                                            modifier = Modifier
                                                .minimumInteractiveComponentSize()
                                                .testTag("accept_suggestion_${suggestion.id}")
                                        ) {
                                            Icon(
                                                imageVector = Icons.Rounded.Check,
                                                contentDescription = null,
                                                modifier = Modifier.size(15.dp)
                                            )
                                            Spacer(modifier = Modifier.width(4.dp))
                                            Text("Accept & Apply", maxLines = 1)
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

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CollabActivitySheet(
    titleLabel: String,
    activities: List<CollabActivityItem>,
    socialSnapshot: SocialSnapshot,
    onInspectActor: (PublicProfile) -> Unit,
    onDismiss: () -> Unit
) {
    val studioTheme = LocalStudioTheme.current
    val sheetImeGuard = rememberWindowImeGuard()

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
                .padding(horizontal = 18.dp)
                .padding(bottom = 24.dp)
                .testTag("collab_activity_sheet"),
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
                        text = "Activity Feed & Changelog",
                        style = MaterialTheme.typography.titleLarge
                    )
                    Text(
                        text = titleLabel,
                        style = MaterialTheme.typography.labelMedium,
                        color = studioTheme.mutedColor,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            HorizontalDivider(color = studioTheme.softCardBorder)

            if (activities.isEmpty()) {
                Surface(
                    shape = RoundedCornerShape(18.dp),
                    color = studioTheme.bgColor,
                    border = BorderStroke(1.dp, studioTheme.softCardBorder),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Box(
                        modifier = Modifier.padding(24.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = "No collaborative activity recorded yet. Invite collaborators, save versions, or resolve feedback to populate the changelog.",
                            style = MaterialTheme.typography.bodySmall,
                            color = studioTheme.mutedColor
                        )
                    }
                }
            } else {
                LazyColumn(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 160.dp, max = 420.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    items(activities, key = { it.id }) { item ->
                        val profile = socialSnapshot.resolveProfile(
                            item.actorId,
                            item.actorDisplayName,
                            item.actorUsername
                        )
                        Surface(
                            shape = RoundedCornerShape(16.dp),
                            color = studioTheme.bgColor,
                            border = BorderStroke(1.dp, studioTheme.softCardBorder),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier.padding(12.dp),
                                verticalAlignment = Alignment.Top,
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                ArtistAvatar(
                                    avatarFile = null,
                                    displayName = profile.effectiveTitle(),
                                    size = 32.dp,
                                    avatarData = profile.avatarData,
                                    statusDotColor = profile.availability().color,
                                    statusIcon = profile.availability().icon,
                                    onClick = { onInspectActor(profile) }
                                )
                                Column(
                                    modifier = Modifier.weight(1f),
                                    verticalArrangement = Arrangement.spacedBy(3.dp)
                                ) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        Text(
                                            text = profile.effectiveTitle(),
                                            style = MaterialTheme.typography.labelLarge,
                                            fontWeight = FontWeight.SemiBold,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                            modifier = Modifier
                                                .weight(1f, fill = false)
                                                .clickable { onInspectActor(profile) }
                                        )
                                        CollabRolePill(role = item.roleEnum())
                                        if (item.createdAt != null) {
                                            Text(
                                                text = formatTimestampDate(item.createdAt),
                                                style = MaterialTheme.typography.labelSmall,
                                                color = studioTheme.mutedColor
                                            )
                                        }
                                    }
                                    Text(
                                        text = item.summary,
                                        style = MaterialTheme.typography.bodyMedium
                                    )
                                    if (item.detail.isNotBlank()) {
                                        Text(
                                            text = item.detail,
                                            style = MaterialTheme.typography.bodySmall,
                                            color = studioTheme.mutedColor,
                                            maxLines = 2,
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
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ProposeFolderSuggestionDialog(
    folder: ProjectFolder,
    tracks: List<TrackItem>,
    resolveFolderCoverFile: () -> File?,
    encodeCoverBitmap: suspend (Bitmap) -> String,
    encodeCurrentCoverFile: suspend () -> String,
    onSubmit: (
        field: String,
        trackId: String,
        quotedText: String,
        proposedText: String,
        currentCoverData: String,
        proposedCoverData: String,
        note: String,
        imageData: String
    ) -> Unit,
    onDismiss: () -> Unit
) {
    val studioTheme = LocalStudioTheme.current
    val context = LocalContext.current
    val imeGuard = rememberWindowImeGuard()
    val scope = rememberCoroutineScope()

    val availableFields = remember(tracks.isNotEmpty()) {
        FolderSuggestionField.all.filter { it != FolderSuggestionField.TRACK_TITLE || tracks.isNotEmpty() }
    }
    var selectedField by remember { mutableStateOf(FolderSuggestionField.FOLDER_TITLE) }
    var selectedTrackId by remember(tracks) { mutableStateOf(tracks.firstOrNull()?.id.orEmpty()) }
    var note by remember { mutableStateOf("") }
    var pendingCropUri by remember { mutableStateOf<Uri?>(null) }
    var proposedCoverData by remember { mutableStateOf("") }
    var encodingCover by remember { mutableStateOf(false) }
    var pendingImageData by remember { mutableStateOf("") }
    var encodingImage by remember { mutableStateOf(false) }

    val selectedTrack = remember(tracks, selectedTrackId) {
        tracks.firstOrNull { it.id == selectedTrackId } ?: tracks.firstOrNull()
    }
    val currentValue = remember(selectedField, folder, selectedTrack) {
        when (selectedField) {
            FolderSuggestionField.FOLDER_TITLE -> folder.name
            FolderSuggestionField.TRACK_TITLE -> selectedTrack?.name.orEmpty()
            FolderSuggestionField.FOLDER_NOTES -> folder.notes
            FolderSuggestionField.FOLDER_GENRE -> folder.genre
            FolderSuggestionField.FOLDER_MOOD -> folder.mood
            FolderSuggestionField.FOLDER_TYPE -> folder.type.lowercase().ifBlank { "album" }
            else -> ""
        }
    }
    var proposedText by remember(selectedField, selectedTrack?.id, currentValue) {
        mutableStateOf(currentValue)
    }

    val photoPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) pendingCropUri = uri
    }

    val attachImagePicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            encodingImage = true
            scope.launch {
                val encoded = encodeImageAttachmentData(context, uri)
                encodingImage = false
                if (encoded != null) {
                    pendingImageData = encoded
                } else {
                    Toast.makeText(context, "Could not prepare selected image", Toast.LENGTH_SHORT).show()
                }
            }
        }
    }

    pendingCropUri?.let { uri ->
        CropCoverDialog(
            imageUri = uri,
            aspectRatio = 1f,
            isCircular = false,
            title = "Crop Suggested Cover",
            onCropped = { bitmap ->
                pendingCropUri = null
                encodingCover = true
                scope.launch {
                    val encoded = runCatching { encodeCoverBitmap(bitmap) }.getOrDefault("")
                    proposedCoverData = encoded
                    encodingCover = false
                }
            },
            onDismiss = { pendingCropUri = null }
        )
    }

    val canSubmit = !encodingImage && when (selectedField) {
        FolderSuggestionField.FOLDER_COVER -> proposedCoverData.isNotBlank() && !encodingCover
        FolderSuggestionField.FOLDER_TITLE,
        FolderSuggestionField.TRACK_TITLE -> proposedText.trim().isNotEmpty() && proposedText.trim() != currentValue.trim()
        else -> proposedText.trim() != currentValue.trim()
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(dismissOnBackPress = !imeGuard.shouldBlockBackDismiss),
        shape = RoundedCornerShape(26.dp),
        containerColor = studioTheme.cardColor,
        title = {
            WindowImeGuardEffect(imeGuard)
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text("Suggest Folder Change", style = MaterialTheme.typography.titleLarge)
                AccentGradientText(
                    text = folder.name,
                    style = MaterialTheme.typography.labelLarge,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text(
                    text = "What would you like to change?",
                    style = MaterialTheme.typography.labelMedium,
                    color = studioTheme.mutedColor
                )
                FlowRow(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    availableFields.forEach { field ->
                        val active = selectedField == field
                        Surface(
                            onClick = { selectedField = field },
                            shape = RoundedCornerShape(999.dp),
                            color = if (active) studioTheme.softTintColor else studioTheme.bgColor,
                            border = BorderStroke(
                                1.dp,
                                if (active) studioTheme.primaryColor else studioTheme.softCardBorder
                            ),
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .testTag("folder_suggest_field_$field")
                        ) {
                            AccentGradientText(
                                text = FolderSuggestionField.labelFor(field),
                                style = MaterialTheme.typography.labelMedium.copy(color = studioTheme.mutedColor),
                                useAccent = active,
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp)
                            )
                        }
                    }
                }

                if (selectedField == FolderSuggestionField.TRACK_TITLE && tracks.isNotEmpty()) {
                    Text(
                        text = "Select track",
                        style = MaterialTheme.typography.labelMedium,
                        color = studioTheme.mutedColor
                    )
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        tracks.forEachIndexed { idx, track ->
                            val active = track.id == selectedTrack?.id
                            Surface(
                                onClick = { selectedTrackId = track.id },
                                shape = RoundedCornerShape(999.dp),
                                color = if (active) studioTheme.softTintColor else studioTheme.bgColor,
                                border = BorderStroke(
                                    1.dp,
                                    if (active) studioTheme.primaryColor else studioTheme.softCardBorder
                                ),
                                modifier = Modifier.minimumInteractiveComponentSize()
                            ) {
                                AccentGradientText(
                                    text = "${idx + 1}. ${track.name.ifBlank { "Untitled" }}",
                                    style = MaterialTheme.typography.labelMedium.copy(color = studioTheme.mutedColor),
                                    useAccent = active,
                                    maxLines = 1,
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp)
                                )
                            }
                        }
                    }
                }

                when (selectedField) {
                    FolderSuggestionField.FOLDER_COVER -> {
                        val currentCoverFile = remember(folder.coverFileName) { resolveFolderCoverFile() }
                        Surface(
                            shape = RoundedCornerShape(16.dp),
                            color = studioTheme.bgColor,
                            border = BorderStroke(1.dp, studioTheme.softCardBorder),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(
                                modifier = Modifier.padding(12.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceEvenly,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(
                                        horizontalAlignment = Alignment.CenterHorizontally,
                                        verticalArrangement = Arrangement.spacedBy(4.dp)
                                    ) {
                                        Text("Current", style = MaterialTheme.typography.labelSmall, color = studioTheme.mutedColor)
                                        CoverArtBox(
                                            coverFile = currentCoverFile,
                                            coverData = folder.coverData,
                                            size = 86.dp,
                                            cornerRadius = 3.5.dp
                                        )
                                    }
                                    AccentGradientIcon(
                                        imageVector = Icons.Rounded.ArrowForward,
                                        contentDescription = null,
                                        modifier = Modifier.size(20.dp)
                                    )
                                    Column(
                                        horizontalAlignment = Alignment.CenterHorizontally,
                                        verticalArrangement = Arrangement.spacedBy(4.dp)
                                    ) {
                                        Text("Proposed", style = MaterialTheme.typography.labelSmall, color = studioTheme.primaryColor)
                                        CoverArtBox(
                                            coverFile = null,
                                            coverData = proposedCoverData,
                                            size = 86.dp,
                                            cornerRadius = 3.5.dp
                                        )
                                    }
                                }
                                OutlinedButton(
                                    enabled = !encodingCover,
                                    onClick = {
                                        photoPicker.launch(
                                            PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                                        )
                                    },
                                    shape = RoundedCornerShape(999.dp),
                                    modifier = Modifier
                                        .minimumInteractiveComponentSize()
                                        .testTag("folder_suggest_pick_cover_button")
                                ) {
                                    Icon(Icons.Rounded.Image, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text(
                                        when {
                                            encodingCover -> "Preparing cover…"
                                            proposedCoverData.isNotBlank() -> "Choose Different Cover"
                                            else -> "Pick New Cover (1:1)"
                                        }
                                    )
                                }
                            }
                        }
                    }

                    FolderSuggestionField.FOLDER_TYPE -> {
                        SegmentedRow(
                            options = listOf("album" to "Album", "ep" to "EP", "single" to "Single"),
                            selectedKey = proposedText.lowercase().ifBlank { "album" },
                            onSelect = { proposedText = it },
                            modifier = Modifier.testTag("folder_suggest_type_selector")
                        )
                    }

                    else -> {
                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = studioTheme.bgColor,
                            border = BorderStroke(1.dp, studioTheme.softCardBorder),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(
                                modifier = Modifier.padding(10.dp),
                                verticalArrangement = Arrangement.spacedBy(2.dp)
                            ) {
                                Text(
                                    text = "Current ${FolderSuggestionField.labelFor(selectedField)}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = studioTheme.mutedColor
                                )
                                Text(
                                    text = currentValue.ifBlank { "(Empty)" },
                                    style = MaterialTheme.typography.bodySmall,
                                    fontStyle = if (currentValue.isBlank()) FontStyle.Italic else FontStyle.Normal
                                )
                            }
                        }
                        val isNotes = selectedField == FolderSuggestionField.FOLDER_NOTES
                        val maxLen = if (isNotes) 2000 else 120
                        OutlinedTextField(
                            value = proposedText,
                            onValueChange = { if (it.length <= maxLen) proposedText = it },
                            label = { Text("Suggested ${FolderSuggestionField.labelFor(selectedField)}") },
                            minLines = if (isNotes) 3 else 1,
                            maxLines = if (isNotes) 6 else 2,
                            shape = RoundedCornerShape(16.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("folder_suggest_value_input")
                        )
                    }
                }

                OutlinedTextField(
                    value = note,
                    onValueChange = { if (it.length <= 400) note = it },
                    label = { Text("Note (optional)") },
                    placeholder = { Text("Explain why this fits the release…") },
                    maxLines = 3,
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("folder_suggest_note_input")
                )
                AttachmentImagePreviewRow(
                    imageData = pendingImageData,
                    encoding = encodingImage,
                    onRemove = { pendingImageData = "" },
                    label = "Reference photo attached",
                    testTagPrefix = "folder_suggest_image"
                )
                OutlinedButton(
                    enabled = !encodingImage,
                    onClick = {
                        attachImagePicker.launch(
                            PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                        )
                    },
                    shape = RoundedCornerShape(999.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .minimumInteractiveComponentSize()
                        .testTag("folder_suggest_attach_image_button")
                ) {
                    Icon(Icons.Rounded.AddPhotoAlternate, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(if (pendingImageData.isNotBlank()) "Change Photo" else "Attach Photo (optional)")
                }
            }
        },
        confirmButton = {
            AccentFilledButton(
                enabled = canSubmit,
                onClick = {
                    val field = selectedField
                    val tid = if (field == FolderSuggestionField.TRACK_TITLE) selectedTrack?.id.orEmpty() else ""
                    val cleanNote = note.trim()
                    val attachedImage = pendingImageData
                    if (field == FolderSuggestionField.FOLDER_COVER) {
                        encodingCover = true
                        scope.launch {
                            val currentData = runCatching { encodeCurrentCoverFile() }.getOrDefault(folder.coverData)
                            encodingCover = false
                            onSubmit(
                                field,
                                "",
                                "Current cover art",
                                "Updated cover art",
                                currentData,
                                proposedCoverData,
                                cleanNote,
                                attachedImage
                            )
                        }
                    } else {
                        onSubmit(
                            field,
                            tid,
                            currentValue.trim(),
                            proposedText.trim(),
                            "",
                            "",
                            cleanNote,
                            attachedImage
                        )
                    }
                },
                modifier = Modifier.testTag("submit_folder_suggestion_button")
            ) {
                Text("Send Suggestion")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancel")
            }
        }
    )
}

