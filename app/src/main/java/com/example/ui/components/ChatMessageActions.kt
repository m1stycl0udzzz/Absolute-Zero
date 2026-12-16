package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.PushPin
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.DialogProperties
import com.example.data.model.MAX_PINNED_MESSAGES
import com.example.ui.theme.LocalStudioTheme

data class PinnedMessageUiItem(
    val id: String,
    val senderName: String,
    val text: String,
    val imageData: String = "",
    val edited: Boolean = false,
    val pinnedByName: String = "",
    val timestampLabel: String = ""
)

@Composable
fun PinnedMessagesHeaderButton(
    count: Int,
    onClick: () -> Unit,
    testTag: String = "pinned_messages_button",
    modifier: Modifier = Modifier
) {
    val studioTheme = LocalStudioTheme.current
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(999.dp),
        color = if (count > 0) studioTheme.softTintColor else studioTheme.cardColor,
        border = BorderStroke(
            1.dp,
            if (count > 0) studioTheme.primaryColor.copy(alpha = 0.55f) else studioTheme.softCardBorder
        ),
        modifier = modifier
            .minimumInteractiveComponentSize()
            .testTag(testTag)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            AccentGradientIcon(
                imageVector = Icons.Rounded.PushPin,
                contentDescription = if (count > 0) "View $count pinned messages" else "View pinned messages",
                useAccent = count > 0,
                fallbackTint = studioTheme.mutedColor,
                modifier = Modifier.size(16.dp)
            )
            if (count > 0) {
                AccentGradientText(
                    text = "$count",
                    style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold)
                )
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PinnedMessagesSheet(
    pinnedItems: List<PinnedMessageUiItem>,
    canUnpin: Boolean,
    onJumpToMessage: (String) -> Unit,
    onUnpin: (String) -> Unit,
    onDismiss: () -> Unit
) {
    val studioTheme = LocalStudioTheme.current
    val sheetImeGuard = rememberWindowImeGuard()
    var inspectingItem by remember { mutableStateOf<PinnedMessageUiItem?>(null) }

    inspectingItem?.let { detail ->
        val detailGuard = rememberWindowImeGuard()
        AlertDialog(
            onDismissRequest = { inspectingItem = null },
            properties = DialogProperties(dismissOnBackPress = !detailGuard.shouldBlockBackDismiss),
            shape = RoundedCornerShape(26.dp),
            containerColor = studioTheme.cardColor,
            title = {
                WindowImeGuardEffect(detailGuard)
                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        AccentGradientText(
                            text = detail.senderName.ifBlank { "Member" },
                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold)
                        )
                        if (detail.edited) {
                            Text(
                                text = "(edited)",
                                style = MaterialTheme.typography.labelSmall,
                                color = studioTheme.mutedColor
                            )
                        }
                    }
                    if (detail.timestampLabel.isNotBlank()) {
                        Text(
                            text = detail.timestampLabel,
                            style = MaterialTheme.typography.labelSmall,
                            color = studioTheme.mutedColor
                        )
                    }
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
                    if (detail.imageData.isNotBlank()) {
                        Base64MediaImage(
                            base64Data = detail.imageData,
                            contentDescription = "Pinned message image",
                            contentScale = ContentScale.FillWidth,
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(max = 260.dp)
                                .clip(RoundedCornerShape(14.dp))
                        )
                    }
                    if (detail.text.isNotBlank()) {
                        Text(
                            text = detail.text,
                            style = MaterialTheme.typography.bodyLarge
                        )
                    } else if (detail.imageData.isNotBlank()) {
                        Text(
                            text = "Photo attachment",
                            style = MaterialTheme.typography.bodyMedium,
                            color = studioTheme.mutedColor
                        )
                    }
                    if (detail.pinnedByName.isNotBlank()) {
                        Text(
                            text = "Pinned by ${detail.pinnedByName}",
                            style = MaterialTheme.typography.labelSmall,
                            color = studioTheme.mutedColor
                        )
                    }
                }
            },
            confirmButton = {
                AccentFilledButton(
                    onClick = {
                        inspectingItem = null
                        onJumpToMessage(detail.id)
                        onDismiss()
                    },
                    modifier = Modifier.testTag("pinned_detail_jump_button")
                ) {
                    Text("Jump to message")
                }
            },
            dismissButton = {
                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    if (canUnpin) {
                        TextButton(
                            onClick = {
                                inspectingItem = null
                                onUnpin(detail.id)
                            }
                        ) {
                            Text("Unpin", color = MaterialTheme.colorScheme.error)
                        }
                    }
                    TextButton(onClick = { inspectingItem = null }) {
                        Text("Close")
                    }
                }
            }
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
                .padding(horizontal = 18.dp)
                .padding(bottom = 24.dp)
                .testTag("pinned_messages_sheet"),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                AccentGradientIcon(
                    imageVector = Icons.Rounded.PushPin,
                    contentDescription = null,
                    modifier = Modifier.size(20.dp)
                )
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Pinned Messages",
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.SemiBold
                    )
                    Text(
                        text = "${pinnedItems.size} / $MAX_PINNED_MESSAGES pinned",
                        style = MaterialTheme.typography.labelMedium,
                        color = studioTheme.mutedColor
                    )
                }
            }

            HorizontalDivider(color = studioTheme.softCardBorder)

            if (pinnedItems.isEmpty()) {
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
                            imageVector = Icons.Rounded.PushPin,
                            contentDescription = null,
                            tint = studioTheme.mutedColor,
                            modifier = Modifier.size(24.dp)
                        )
                        Text("No pinned messages", style = MaterialTheme.typography.titleSmall)
                        Text(
                            text = "Use the menu on any message to pin up to $MAX_PINNED_MESSAGES important messages here.",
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
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    items(pinnedItems, key = { it.id }) { item ->
                        Surface(
                            onClick = { inspectingItem = item },
                            shape = RoundedCornerShape(16.dp),
                            color = studioTheme.bgColor,
                            border = BorderStroke(1.dp, studioTheme.softCardBorder),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("pinned_sheet_item_${item.id}")
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(start = 14.dp, end = 4.dp, top = 10.dp, bottom = 10.dp),
                                verticalAlignment = Alignment.Top,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Column(
                                    modifier = Modifier.weight(1f),
                                    verticalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        AccentGradientText(
                                            text = item.senderName.ifBlank { "Member" },
                                            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                            modifier = Modifier.weight(1f, fill = false)
                                        )
                                        if (item.edited) {
                                            Text(
                                                text = "(edited)",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = studioTheme.mutedColor
                                            )
                                        }
                                        if (item.timestampLabel.isNotBlank()) {
                                            Text(
                                                text = item.timestampLabel,
                                                style = MaterialTheme.typography.labelSmall,
                                                color = studioTheme.mutedColor
                                            )
                                        }
                                    }
                                    if (item.imageData.isNotBlank()) {
                                        Base64MediaImage(
                                            base64Data = item.imageData,
                                            contentDescription = "Pinned image attachment",
                                            contentScale = ContentScale.Crop,
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .height(120.dp)
                                                .clip(RoundedCornerShape(12.dp))
                                        )
                                    }
                                    if (item.text.isNotBlank()) {
                                        Text(
                                            text = item.text,
                                            style = MaterialTheme.typography.bodyMedium,
                                            maxLines = 4,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    } else if (item.imageData.isNotBlank()) {
                                        Text(
                                            text = "Photo attachment",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = studioTheme.mutedColor
                                        )
                                    }
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.SpaceBetween
                                    ) {
                                        Text(
                                            text = if (item.pinnedByName.isNotBlank()) {
                                                "Pinned by ${item.pinnedByName} · Tap for details"
                                            } else {
                                                "Tap for full details"
                                            },
                                            style = MaterialTheme.typography.labelSmall,
                                            color = studioTheme.mutedColor,
                                            modifier = Modifier.weight(1f)
                                        )
                                        TextButton(
                                            onClick = {
                                                onJumpToMessage(item.id)
                                                onDismiss()
                                            },
                                            modifier = Modifier.testTag("pinned_jump_item_${item.id}")
                                        ) {
                                            Text("Jump")
                                        }
                                    }
                                }
                                if (canUnpin) {
                                    IconButton(
                                        onClick = { onUnpin(item.id) },
                                        modifier = Modifier
                                            .minimumInteractiveComponentSize()
                                            .testTag("unpin_sheet_item_${item.id}")
                                    ) {
                                        Icon(
                                            imageVector = Icons.Rounded.Close,
                                            contentDescription = "Unpin message",
                                            tint = studioTheme.mutedColor,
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
    }
}

@Composable
fun ChatMessageOverflowButton(
    isMine: Boolean,
    canPin: Boolean,
    canDelete: Boolean = isMine,
    isPinned: Boolean,
    testTag: String,
    onTogglePin: () -> Unit,
    onEdit: () -> Unit,
    onDelete: () -> Unit,
    modifier: Modifier = Modifier
) {
    if (!canPin && !isMine && !canDelete) return
    val studioTheme = LocalStudioTheme.current
    var expanded by remember { mutableStateOf(false) }

    Box(modifier = modifier) {
        IconButton(
            onClick = { expanded = true },
            modifier = Modifier
                .minimumInteractiveComponentSize()
                .testTag(testTag)
        ) {
            Icon(
                imageVector = Icons.Rounded.MoreVert,
                contentDescription = "Message options",
                tint = if (isPinned) studioTheme.primaryColor else studioTheme.mutedColor.copy(alpha = 0.65f),
                modifier = Modifier.size(17.dp)
            )
        }
        DropdownMenu(
            expanded = expanded,
            onDismissRequest = { expanded = false }
        ) {
            if (canPin) {
                DropdownMenuItem(
                    leadingIcon = { Icon(Icons.Rounded.PushPin, contentDescription = null, modifier = Modifier.size(18.dp)) },
                    text = { Text(if (isPinned) "Unpin" else "Pin message") },
                    onClick = {
                        expanded = false
                        onTogglePin()
                    }
                )
            }
            if (isMine) {
                DropdownMenuItem(
                    leadingIcon = { Icon(Icons.Rounded.Edit, contentDescription = null, modifier = Modifier.size(18.dp)) },
                    text = { Text("Edit") },
                    onClick = {
                        expanded = false
                        onEdit()
                    }
                )
            }
            if (canDelete) {
                DropdownMenuItem(
                    leadingIcon = {
                        Icon(
                            imageVector = Icons.Rounded.DeleteOutline,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.error,
                            modifier = Modifier.size(18.dp)
                        )
                    },
                    text = { Text("Delete", color = MaterialTheme.colorScheme.error) },
                    onClick = {
                        expanded = false
                        onDelete()
                    }
                )
            }
        }
    }
}

@Composable
fun EditMessageDialog(
    initialText: String,
    maxLength: Int = 1000,
    allowEmpty: Boolean = false,
    onSave: (String) -> Unit,
    onDismiss: () -> Unit
) {
    val studioTheme = LocalStudioTheme.current
    val imeGuard = rememberWindowImeGuard()
    var draft by remember(initialText) { mutableStateOf(initialText) }
    val trimmed = draft.trim()
    val canSave = (allowEmpty || trimmed.isNotEmpty()) && trimmed != initialText.trim()

    AlertDialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(dismissOnBackPress = !imeGuard.shouldBlockBackDismiss),
        shape = RoundedCornerShape(26.dp),
        containerColor = studioTheme.cardColor,
        title = {
            WindowImeGuardEffect(imeGuard)
            Row(verticalAlignment = Alignment.CenterVertically) {
                AccentGradientIcon(
                    imageVector = Icons.Rounded.Edit,
                    contentDescription = null,
                    modifier = Modifier.size(20.dp)
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text("Edit Message", style = MaterialTheme.typography.titleLarge)
            }
        },
        text = {
            OutlinedTextField(
                value = draft,
                onValueChange = { if (it.length <= maxLength) draft = it },
                placeholder = { Text("Update your message…") },
                minLines = 2,
                maxLines = 6,
                shape = RoundedCornerShape(16.dp),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedContainerColor = studioTheme.bgColor,
                    unfocusedContainerColor = studioTheme.bgColor,
                    focusedBorderColor = studioTheme.primaryColor,
                    unfocusedBorderColor = studioTheme.softCardBorder
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("edit_message_input")
            )
        },
        confirmButton = {
            AccentFilledButton(
                enabled = canSave,
                onClick = { onSave(trimmed) },
                modifier = Modifier.testTag("save_edited_message_button")
            ) {
                Text("Save")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancel")
            }
        }
    )
}
