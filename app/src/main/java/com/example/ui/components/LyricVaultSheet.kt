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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.PlaylistAdd
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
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
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.DialogProperties
import com.example.data.model.LyricAnalyzer
import com.example.data.model.LyricVaultItem
import com.example.ui.theme.LocalStudioTheme

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun LyricVaultSheet(
    trackId: String,
    trackName: String,
    currentLyrics: String,
    vaultItems: List<LyricVaultItem>,
    canInsertIntoSong: Boolean,
    onSaveIdea: (sectionLabel: String, text: String, tags: String, existingId: String) -> Unit,
    onDeleteIdea: (String) -> Unit,
    onInsertIdeaIntoSong: (sectionLabel: String, lineText: String) -> Unit,
    onDismiss: () -> Unit
) {
    val studioTheme = LocalStudioTheme.current
    val clipboard = LocalClipboardManager.current
    val sheetImeGuard = rememberWindowImeGuard()

    val songSectionChoices = remember(currentLyrics) {
        LyricAnalyzer.resolveOrderedSections(currentLyrics)
            .map { it.displayLabel.trim() }
            .filter { it.isNotEmpty() && !it.equals("Intro / Unlabeled", ignoreCase = true) }
            .distinctBy { it.lowercase() }
    }

    // null = All, "" = General, non-empty = ordered section label
    var activeFilter by remember { mutableStateOf<String?>(null) }
    var editingItem by remember { mutableStateOf<LyricVaultItem?>(null) }
    var showCreateDialog by remember { mutableStateOf(false) }
    var pendingDelete by remember { mutableStateOf<LyricVaultItem?>(null) }

    val availableCategories = remember(songSectionChoices, vaultItems) {
        val fromItems = vaultItems
            .map { it.sectionLabel.trim() }
            .filter { it.isNotEmpty() }
        (songSectionChoices + fromItems).distinctBy { it.lowercase() }
    }

    val visibleItems = remember(vaultItems, activeFilter) {
        when (activeFilter) {
            null -> vaultItems
            "" -> vaultItems.filter { it.sectionLabel.isBlank() }
            else -> vaultItems.filter { it.sectionLabel.equals(activeFilter, ignoreCase = true) }
        }
    }

    if (showCreateDialog || editingItem != null) {
        LyricVaultIdeaEditorDialog(
            initialItem = editingItem,
            defaultCategory = editingItem?.sectionLabel
                ?: activeFilter?.takeIf { it != null }
                ?: songSectionChoices.firstOrNull().orEmpty(),
            sectionChoices = availableCategories,
            onSave = { sectionLabel, text, tags ->
                onSaveIdea(sectionLabel, text, tags, editingItem?.id.orEmpty())
                showCreateDialog = false
                editingItem = null
            },
            onDismiss = {
                showCreateDialog = false
                editingItem = null
            }
        )
    }

    pendingDelete?.let { target ->
        ConfirmDeleteDialog(
            title = "Delete Line Idea?",
            message = "Remove this saved idea from your Lyric Vault?",
            onConfirm = {
                onDeleteIdea(target.id)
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
                .testTag("lyric_vault_sheet"),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                AccentGradientIcon(
                    imageVector = Icons.Rounded.AutoAwesome,
                    contentDescription = null,
                    modifier = Modifier.size(22.dp)
                )
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Lyric Idea Vault",
                        style = MaterialTheme.typography.titleLarge
                    )
                    Text(
                        text = if (trackName.isNotBlank()) "Categorized for $trackName sections" else "Save & sort line ideas by section",
                        style = MaterialTheme.typography.labelMedium,
                        color = studioTheme.mutedColor,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                AccentFilledButton(
                    onClick = { showCreateDialog = true },
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .testTag("vault_add_idea_button")
                ) {
                    Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("Add Idea")
                }
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                VaultCategoryChip(
                    label = "All (${vaultItems.size})",
                    selected = activeFilter == null,
                    onClick = { activeFilter = null }
                )
                val generalCount = vaultItems.count { it.sectionLabel.isBlank() }
                VaultCategoryChip(
                    label = if (generalCount > 0) "General ($generalCount)" else "General",
                    selected = activeFilter == "",
                    onClick = { activeFilter = if (activeFilter == "") null else "" }
                )
                availableCategories.forEach { cat ->
                    val count = vaultItems.count { it.sectionLabel.equals(cat, ignoreCase = true) }
                    VaultCategoryChip(
                        label = if (count > 0) "$cat ($count)" else cat,
                        selected = activeFilter?.equals(cat, ignoreCase = true) == true,
                        onClick = {
                            activeFilter = if (activeFilter?.equals(cat, ignoreCase = true) == true) null else cat
                        }
                    )
                }
            }

            if (songSectionChoices.isEmpty()) {
                Text(
                    text = "Tip: Add [Verse], [Chorus], or duplicate sections in your song to organize vault ideas by each exact section.",
                    style = MaterialTheme.typography.bodySmall,
                    color = studioTheme.mutedColor
                )
            }

            if (visibleItems.isEmpty()) {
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
                            text = if (vaultItems.isEmpty()) "Your Lyric Idea Vault is empty" else "No ideas in this category yet",
                            style = MaterialTheme.typography.titleSmall
                        )
                        Text(
                            text = "Capture stray punchlines, melodies, or hooks and drop them straight into any section.",
                            style = MaterialTheme.typography.bodySmall,
                            color = studioTheme.mutedColor
                        )
                    }
                }
            } else {
                LazyColumn(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 120.dp, max = 380.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    items(visibleItems, key = { it.id }) { item ->
                        val isThisTrack = item.trackId == trackId
                        Surface(
                            shape = RoundedCornerShape(18.dp),
                            color = studioTheme.bgColor,
                            border = BorderStroke(
                                1.dp,
                                if (isThisTrack) studioTheme.primaryColor.copy(alpha = 0.35f) else studioTheme.softCardBorder
                            ),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("vault_item_${item.id}")
                        ) {
                            Column(
                                modifier = Modifier.padding(12.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                                        modifier = Modifier.weight(1f)
                                    ) {
                                        Surface(
                                            shape = RoundedCornerShape(999.dp),
                                            color = studioTheme.softTintColor
                                        ) {
                                            AccentGradientText(
                                                text = item.categoryLabel(),
                                                style = MaterialTheme.typography.labelSmall,
                                                fontWeight = FontWeight.SemiBold,
                                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                                            )
                                        }
                                        if (item.tags.isNotBlank()) {
                                            Text(
                                                text = item.tags,
                                                style = MaterialTheme.typography.labelSmall,
                                                color = studioTheme.mutedColor,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        }
                                    }
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        IconButton(
                                            onClick = { editingItem = item },
                                            modifier = Modifier.minimumInteractiveComponentSize()
                                        ) {
                                            Icon(
                                                imageVector = Icons.Rounded.Edit,
                                                contentDescription = "Edit idea",
                                                tint = studioTheme.mutedColor,
                                                modifier = Modifier.size(18.dp)
                                            )
                                        }
                                        IconButton(
                                            onClick = { pendingDelete = item },
                                            modifier = Modifier.minimumInteractiveComponentSize()
                                        ) {
                                            Icon(
                                                imageVector = Icons.Rounded.DeleteOutline,
                                                contentDescription = "Delete idea",
                                                tint = studioTheme.mutedColor,
                                                modifier = Modifier.size(18.dp)
                                            )
                                        }
                                    }
                                }

                                Text(
                                    text = item.text,
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurface
                                )

                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    OutlinedButton(
                                        onClick = { clipboard.setText(AnnotatedString(item.text)) },
                                        shape = RoundedCornerShape(999.dp),
                                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                                        modifier = Modifier.minimumInteractiveComponentSize()
                                    ) {
                                        Icon(Icons.Rounded.ContentCopy, contentDescription = null, modifier = Modifier.size(14.dp))
                                        Spacer(modifier = Modifier.width(4.dp))
                                        Text("Copy", style = MaterialTheme.typography.labelMedium)
                                    }
                                    if (canInsertIntoSong) {
                                        AccentFilledButton(
                                            onClick = {
                                                onInsertIdeaIntoSong(item.sectionLabel, item.text)
                                            },
                                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                                            modifier = Modifier
                                                .minimumInteractiveComponentSize()
                                                .testTag("vault_insert_${item.id}")
                                        ) {
                                            Icon(
                                                imageVector = Icons.AutoMirrored.Rounded.PlaylistAdd,
                                                contentDescription = null,
                                                modifier = Modifier.size(16.dp)
                                            )
                                            Spacer(modifier = Modifier.width(4.dp))
                                            Text(
                                                text = if (item.sectionLabel.isNotBlank()) "Insert to ${item.sectionLabel}" else "Insert Line",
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
}

@Composable
private fun VaultCategoryChip(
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
private fun LyricVaultIdeaEditorDialog(
    initialItem: LyricVaultItem?,
    defaultCategory: String,
    sectionChoices: List<String>,
    onSave: (sectionLabel: String, text: String, tags: String) -> Unit,
    onDismiss: () -> Unit
) {
    val studioTheme = LocalStudioTheme.current
    val imeGuard = rememberWindowImeGuard()
    var textInput by remember(initialItem?.id) { mutableStateOf(initialItem?.text.orEmpty()) }
    var tagsInput by remember(initialItem?.id) { mutableStateOf(initialItem?.tags.orEmpty()) }
    var selectedSection by remember(initialItem?.id, defaultCategory) {
        mutableStateOf(initialItem?.sectionLabel ?: defaultCategory)
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(dismissOnBackPress = !imeGuard.shouldBlockBackDismiss),
        shape = RoundedCornerShape(26.dp),
        containerColor = studioTheme.cardColor,
        title = {
            WindowImeGuardEffect(imeGuard)
            Text(
                text = if (initialItem == null) "Save to Lyric Vault" else "Edit Vault Idea",
                style = MaterialTheme.typography.titleLarge
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    value = textInput,
                    onValueChange = { if (it.length <= 2000) textInput = it },
                    label = { Text("Lyric lines or hook idea") },
                    placeholder = { Text("Write a punchline, hook, or melody note…") },
                    minLines = 3,
                    maxLines = 7,
                    shape = RoundedCornerShape(16.dp),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedContainerColor = studioTheme.bgColor,
                        unfocusedContainerColor = studioTheme.bgColor,
                        focusedBorderColor = studioTheme.primaryColor,
                        unfocusedBorderColor = studioTheme.softCardBorder
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("vault_idea_text_input")
                )

                OutlinedTextField(
                    value = tagsInput,
                    onValueChange = { if (it.length <= 80) tagsInput = it },
                    label = { Text("Mood or vibe tag (optional)") },
                    placeholder = { Text("e.g., midnight, synth hook") },
                    singleLine = true,
                    shape = RoundedCornerShape(16.dp),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedContainerColor = studioTheme.bgColor,
                        unfocusedContainerColor = studioTheme.bgColor,
                        focusedBorderColor = studioTheme.primaryColor,
                        unfocusedBorderColor = studioTheme.softCardBorder
                    ),
                    modifier = Modifier.fillMaxWidth()
                )

                Text(
                    text = "Song section category",
                    style = MaterialTheme.typography.labelLarge,
                    color = studioTheme.mutedColor
                )

                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    VaultCategoryChip(
                        label = "General",
                        selected = selectedSection.isBlank(),
                        onClick = { selectedSection = "" }
                    )
                    sectionChoices.forEach { sec ->
                        VaultCategoryChip(
                            label = sec,
                            selected = selectedSection.equals(sec, ignoreCase = true),
                            onClick = { selectedSection = sec }
                        )
                    }
                }
            }
        },
        confirmButton = {
            AccentFilledButton(
                enabled = textInput.trim().isNotEmpty(),
                onClick = {
                    onSave(selectedSection.trim(), textInput.trim(), tagsInput.trim())
                },
                modifier = Modifier.testTag("vault_idea_save_button")
            ) {
                Text("Save Idea")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancel")
            }
        }
    )
}
