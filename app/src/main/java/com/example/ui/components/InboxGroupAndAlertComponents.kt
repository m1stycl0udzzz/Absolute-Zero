package com.example.ui.components

import android.graphics.Bitmap
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AddAPhoto
import androidx.compose.material.icons.rounded.AlternateEmail
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Group
import androidx.compose.material.icons.rounded.GroupAdd
import androidx.compose.material.icons.rounded.PersonRemove
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Checkbox
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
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
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.DialogProperties
import com.example.R
import com.example.data.model.ConversationItem
import com.example.data.model.DELETED_ACCOUNT_NAME
import com.example.data.model.FriendRequestItem
import com.example.data.model.MAX_GROUP_FRIENDS
import com.example.data.model.MAX_GROUP_PARTICIPANTS
import com.example.data.model.MentionAlertItem
import com.example.data.model.MentionParser
import com.example.data.model.MentionSourceType
import com.example.data.model.PublicProfile
import com.example.ui.theme.LocalStudioTheme
import com.example.ui.viewmodel.SocialSnapshot
import kotlinx.coroutines.launch

@Composable
fun GroupChatAvatar(
    groupIconData: String,
    groupName: String,
    size: Dp,
    onClick: (() -> Unit)? = null
) {
    val studioTheme = LocalStudioTheme.current
    if (groupIconData.isNotBlank()) {
        ArtistAvatar(
            avatarFile = null,
            displayName = groupName.ifBlank { "Group" },
            size = size,
            avatarData = groupIconData,
            onClick = onClick
        )
    } else if (onClick != null) {
        Surface(
            onClick = onClick,
            shape = CircleShape,
            color = studioTheme.softTintColor,
            border = BorderStroke(1.dp, studioTheme.primaryColor.copy(alpha = 0.4f)),
            modifier = Modifier.size(size)
        ) {
            Box(contentAlignment = Alignment.Center) {
                AccentGradientIcon(
                    imageVector = Icons.Rounded.Group,
                    contentDescription = "Group chat icon",
                    modifier = Modifier.size(size * 0.48f)
                )
            }
        }
    } else {
        Surface(
            shape = CircleShape,
            color = studioTheme.softTintColor,
            border = BorderStroke(1.dp, studioTheme.primaryColor.copy(alpha = 0.4f)),
            modifier = Modifier.size(size)
        ) {
            Box(contentAlignment = Alignment.Center) {
                AccentGradientIcon(
                    imageVector = Icons.Rounded.Group,
                    contentDescription = "Group chat icon",
                    modifier = Modifier.size(size * 0.48f)
                )
            }
        }
    }
}

@Composable
fun MentionAlertCard(
    alert: MentionAlertItem,
    onOpen: () -> Unit,
    onDismiss: () -> Unit
) {
    val studioTheme = LocalStudioTheme.current
    val sourceType = alert.type()
    val badgeText = sourceType.badgeLabel

    Surface(
        onClick = onOpen,
        shape = RoundedCornerShape(20.dp),
        color = studioTheme.cardColor,
        border = BorderStroke(
            1.dp,
            if (!alert.read) studioTheme.primaryColor.copy(alpha = 0.65f) else studioTheme.softCardBorder
        ),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("mention_alert_card_${alert.id}")
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Surface(
                shape = CircleShape,
                color = studioTheme.softTintColor,
                modifier = Modifier.size(38.dp)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    AccentGradientIcon(
                        imageVector = Icons.Rounded.AlternateEmail,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(3.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text(
                        text = alert.senderLabel(),
                        style = MaterialTheme.typography.titleSmall.copy(
                            fontWeight = if (!alert.read) FontWeight.Bold else FontWeight.SemiBold
                        ),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false)
                    )
                    Surface(
                        shape = RoundedCornerShape(999.dp),
                        color = studioTheme.softTintColor
                    ) {
                        Text(
                            text = badgeText,
                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                            color = studioTheme.primaryColor,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                        )
                    }
                    if (!alert.read) {
                        Box(
                            modifier = Modifier
                                .size(8.dp)
                                .clip(CircleShape)
                                .background(studioTheme.accentBrush)
                        )
                    }
                }
                if (alert.sourceTitle.isNotBlank()) {
                    Text(
                        text = alert.sourceTitle,
                        style = MaterialTheme.typography.labelMedium,
                        color = studioTheme.mutedColor,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Text(
                    text = alert.previewText,
                    style = MaterialTheme.typography.bodySmall,
                    color = if (!alert.read) MaterialTheme.colorScheme.onSurface else studioTheme.mutedColor,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }
            IconButton(
                onClick = onDismiss,
                modifier = Modifier
                    .minimumInteractiveComponentSize()
                    .testTag("dismiss_mention_alert_${alert.id}")
            ) {
                Icon(
                    imageVector = Icons.Rounded.Close,
                    contentDescription = "Dismiss alert",
                    tint = studioTheme.mutedColor,
                    modifier = Modifier.size(18.dp)
                )
            }
        }
    }
}

@Composable
fun CreateGroupChatDialog(
    myUid: String,
    acceptedFriends: List<FriendRequestItem>,
    socialSnapshot: SocialSnapshot,
    busy: Boolean,
    encodeGroupIconBitmap: (suspend (Bitmap) -> String)? = null,
    onCreate: (groupName: String, selectedFriends: List<PublicProfile>, initialMessage: String, groupIconData: String) -> Unit,
    onDismiss: () -> Unit
) {
    val studioTheme = LocalStudioTheme.current
    val imeGuard = rememberWindowImeGuard()
    val scope = rememberCoroutineScope()
    var groupName by remember { mutableStateOf("") }
    var groupIconData by remember { mutableStateOf("") }
    var pendingIconCropUri by remember { mutableStateOf<Uri?>(null) }
    var encodingIcon by remember { mutableStateOf(false) }
    var initialMessage by remember { mutableStateOf(TextFieldValue("")) }
    val selectedUids = remember { mutableStateListOf<String>() }

    val iconPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) pendingIconCropUri = uri
    }

    pendingIconCropUri?.let { cropUri ->
        if (encodeGroupIconBitmap != null) {
            CropCoverDialog(
                imageUri = cropUri,
                aspectRatio = 1f,
                isCircular = true,
                title = "Crop group icon",
                onCropped = { bitmap ->
                    pendingIconCropUri = null
                    scope.launch {
                        encodingIcon = true
                        groupIconData = runCatching { encodeGroupIconBitmap(bitmap) }.getOrDefault("")
                        encodingIcon = false
                    }
                },
                onDismiss = { pendingIconCropUri = null }
            )
        }
    }

    val friendProfiles = remember(acceptedFriends, socialSnapshot.profilesByUid, myUid) {
        acceptedFriends.mapNotNull { fr ->
            val otherUid = fr.otherUserId(myUid)
            val resolved = socialSnapshot.resolveProfile(
                otherUid,
                fr.otherDisplayName(myUid),
                fr.otherUsername(myUid)
            )
            if (resolved.userId.isBlank() || resolved.displayName == DELETED_ACCOUNT_NAME) null
            else resolved
        }
    }
    val selectedProfiles = remember(selectedUids.toList(), friendProfiles) {
        friendProfiles.filter { it.userId in selectedUids }
    }
    val mentionSuggestions = rememberMentionSuggestions(
        draft = initialMessage,
        candidates = selectedProfiles,
        excludeUid = myUid
    )

    AlertDialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(dismissOnBackPress = !imeGuard.shouldBlockBackDismiss),
        shape = RoundedCornerShape(26.dp),
        containerColor = studioTheme.cardColor,
        title = {
            WindowImeGuardEffect(imeGuard)
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text("New Friend Group Chat", style = MaterialTheme.typography.titleLarge)
                Text(
                    text = "${selectedUids.size} / $MAX_GROUP_FRIENDS friends · ${selectedUids.size + 1} / $MAX_GROUP_PARTICIPANTS total",
                    style = MaterialTheme.typography.labelMedium,
                    color = studioTheme.primaryColor
                )
            }
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                if (encodeGroupIconBitmap != null) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        GroupChatAvatar(
                            groupIconData = groupIconData,
                            groupName = groupName,
                            size = 54.dp,
                            onClick = {
                                if (!encodingIcon) {
                                    iconPickerLauncher.launch(
                                        PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                                    )
                                }
                            }
                        )
                        OutlinedButton(
                            onClick = {
                                iconPickerLauncher.launch(
                                    PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                                )
                            },
                            enabled = !busy && !encodingIcon,
                            shape = RoundedCornerShape(999.dp),
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .testTag("create_group_pick_icon_button")
                        ) {
                            Icon(Icons.Rounded.AddAPhoto, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = when {
                                    encodingIcon -> "Saving…"
                                    groupIconData.isNotBlank() -> "Change Icon"
                                    else -> "Group Icon"
                                },
                                style = MaterialTheme.typography.labelMedium
                            )
                        }
                        if (groupIconData.isNotBlank() && !encodingIcon) {
                            TextButton(
                                onClick = { groupIconData = "" },
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .testTag("create_group_remove_icon_button")
                            ) {
                                Text("Remove", style = MaterialTheme.typography.labelMedium)
                            }
                        }
                    }
                }
                OutlinedTextField(
                    value = groupName,
                    onValueChange = { if (it.length <= 60) groupName = it },
                    label = { Text("Group Name (optional)") },
                    placeholder = { Text("e.g. Late Night Hook Writers") },
                    singleLine = true,
                    shape = RoundedCornerShape(16.dp),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = studioTheme.primaryColor,
                        unfocusedBorderColor = studioTheme.softCardBorder
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("group_name_input")
                )

                Text(
                    text = "Select Accepted Friends",
                    style = MaterialTheme.typography.labelLarge,
                    color = studioTheme.mutedColor
                )

                if (friendProfiles.isEmpty()) {
                    Text(
                        text = "Add friends first before creating a group chat.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = studioTheme.mutedColor
                    )
                } else {
                    LazyColumn(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(max = 210.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        items(friendProfiles, key = { it.userId }) { friend ->
                            val isSelected = friend.userId in selectedUids
                            val canToggle = isSelected || selectedUids.size < MAX_GROUP_FRIENDS
                            Surface(
                                shape = RoundedCornerShape(16.dp),
                                color = if (isSelected) studioTheme.softTintColor else studioTheme.bgColor,
                                border = BorderStroke(
                                    1.dp,
                                    if (isSelected) studioTheme.primaryColor.copy(alpha = 0.5f)
                                    else studioTheme.softCardBorder
                                ),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable(enabled = canToggle) {
                                        if (isSelected) selectedUids.remove(friend.userId)
                                        else if (selectedUids.size < MAX_GROUP_FRIENDS) selectedUids.add(friend.userId)
                                    }
                                    .testTag("group_friend_pick_${friend.userId}")
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    ArtistAvatar(
                                        avatarFile = null,
                                        displayName = friend.effectiveTitle(),
                                        size = 34.dp,
                                        avatarData = friend.avatarData
                                    )
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = friend.effectiveTitle(),
                                            style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold),
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        if (friend.username.isNotBlank()) {
                                            Text(
                                                text = "@${friend.username}",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = studioTheme.mutedColor
                                            )
                                        }
                                    }
                                    Checkbox(
                                        checked = isSelected,
                                        enabled = canToggle,
                                        onCheckedChange = { checked ->
                                            if (checked && selectedUids.size < MAX_GROUP_FRIENDS && friend.userId !in selectedUids) {
                                                selectedUids.add(friend.userId)
                                            } else if (!checked) {
                                                selectedUids.remove(friend.userId)
                                            }
                                        }
                                    )
                                }
                            }
                        }
                    }
                }

                MentionSuggestionStrip(
                    suggestions = mentionSuggestions,
                    onSelect = { profile ->
                        val (newText, newCursor) = MentionParser.insertMention(
                            text = initialMessage.text,
                            cursorPosition = initialMessage.selection.start,
                            username = profile.username
                        )
                        initialMessage = TextFieldValue(
                            text = newText.take(1000),
                            selection = TextRange(newCursor.coerceAtMost(1000))
                        )
                    }
                )

                OutlinedTextField(
                    value = initialMessage,
                    onValueChange = { if (it.text.length <= 1000) initialMessage = it },
                    label = { Text("First message (supports @username)") },
                    placeholder = { Text("Say hello or @mention someone…") },
                    maxLines = 3,
                    shape = RoundedCornerShape(16.dp),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = studioTheme.primaryColor,
                        unfocusedBorderColor = studioTheme.softCardBorder
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("group_initial_message_input")
                )
            }
        },
        confirmButton = {
            AccentFilledButton(
                enabled = !busy && !encodingIcon && selectedProfiles.isNotEmpty(),
                onClick = {
                    onCreate(
                        groupName.trim(),
                        selectedProfiles,
                        initialMessage.text.trim(),
                        groupIconData
                    )
                },
                modifier = Modifier.testTag("create_group_confirm_button")
            ) {
                Icon(Icons.Rounded.GroupAdd, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(modifier = Modifier.width(6.dp))
                Text(if (busy) "Creating…" else "Create Group")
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
fun GroupMembersDialog(
    myUid: String,
    conversation: ConversationItem,
    acceptedFriends: List<FriendRequestItem>,
    socialSnapshot: SocialSnapshot,
    busy: Boolean,
    encodeGroupIconBitmap: (suspend (Bitmap) -> String)? = null,
    onUpdateGroupIcon: ((String) -> Unit)? = null,
    onRenameGroup: (String) -> Unit,
    onAddFriends: (List<PublicProfile>) -> Unit,
    onRemoveMember: (String) -> Unit,
    onLeaveGroup: () -> Unit,
    onInspectProfile: (PublicProfile) -> Unit,
    onDismiss: () -> Unit
) {
    val studioTheme = LocalStudioTheme.current
    val imeGuard = rememberWindowImeGuard()
    val scope = rememberCoroutineScope()
    val isAdmin = conversation.adminUid == myUid
    var pendingIconCropUri by remember { mutableStateOf<Uri?>(null) }
    var encodingIcon by remember { mutableStateOf(false) }
    var groupNameDraft by remember(conversation.id, conversation.groupName) {
        mutableStateOf(conversation.groupName)
    }

    val iconPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) pendingIconCropUri = uri
    }

    pendingIconCropUri?.let { cropUri ->
        if (encodeGroupIconBitmap != null && onUpdateGroupIcon != null) {
            CropCoverDialog(
                imageUri = cropUri,
                aspectRatio = 1f,
                isCircular = true,
                title = "Crop group icon",
                onCropped = { bitmap ->
                    pendingIconCropUri = null
                    scope.launch {
                        encodingIcon = true
                        val encoded = runCatching { encodeGroupIconBitmap(bitmap) }.getOrNull()
                        encodingIcon = false
                        if (!encoded.isNullOrBlank()) {
                            onUpdateGroupIcon(encoded)
                        }
                    }
                },
                onDismiss = { pendingIconCropUri = null }
            )
        }
    }
    val remainingSlots = (MAX_GROUP_PARTICIPANTS - conversation.participantUids.size).coerceAtLeast(0)

    val addableFriends = remember(acceptedFriends, conversation.participantUids, socialSnapshot.profilesByUid, myUid) {
        acceptedFriends.mapNotNull { fr ->
            val otherUid = fr.otherUserId(myUid)
            if (otherUid in conversation.participantUids) null
            else {
                val resolved = socialSnapshot.resolveProfile(
                    otherUid,
                    fr.otherDisplayName(myUid),
                    fr.otherUsername(myUid)
                )
                if (resolved.userId.isBlank() || resolved.displayName == DELETED_ACCOUNT_NAME) null else resolved
            }
        }
    }
    val pendingAddUids = remember(conversation.participantUids) { mutableStateListOf<String>() }

    AlertDialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(dismissOnBackPress = !imeGuard.shouldBlockBackDismiss),
        shape = RoundedCornerShape(26.dp),
        containerColor = studioTheme.cardColor,
        title = {
            WindowImeGuardEffect(imeGuard)
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                GroupChatAvatar(
                    groupIconData = conversation.groupIconData,
                    groupName = conversation.groupName,
                    size = 34.dp
                )
                Text(
                    text = "Members (${conversation.participantUids.size} / $MAX_GROUP_PARTICIPANTS)",
                    style = MaterialTheme.typography.titleLarge
                )
            }
        },
        text = {
            LazyColumn(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 360.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                if (isAdmin && encodeGroupIconBitmap != null && onUpdateGroupIcon != null) {
                    item(key = "edit_group_icon") {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            GroupChatAvatar(
                                groupIconData = conversation.groupIconData,
                                groupName = conversation.groupName,
                                size = 48.dp,
                                onClick = {
                                    if (!busy && !encodingIcon) {
                                        iconPickerLauncher.launch(
                                            PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                                        )
                                    }
                                }
                            )
                            OutlinedButton(
                                onClick = {
                                    iconPickerLauncher.launch(
                                        PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                                    )
                                },
                                enabled = !busy && !encodingIcon,
                                shape = RoundedCornerShape(999.dp),
                                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .testTag("group_change_icon_button")
                            ) {
                                Icon(Icons.Rounded.AddAPhoto, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(
                                    text = when {
                                        encodingIcon -> "Saving…"
                                        conversation.groupIconData.isNotBlank() -> "Change Icon"
                                        else -> "Set Icon"
                                    },
                                    style = MaterialTheme.typography.labelMedium
                                )
                            }
                            if (conversation.groupIconData.isNotBlank() && !encodingIcon) {
                                TextButton(
                                    onClick = { onUpdateGroupIcon("") },
                                    enabled = !busy,
                                    modifier = Modifier
                                        .minimumInteractiveComponentSize()
                                        .testTag("group_remove_icon_button")
                                ) {
                                    Text("Remove", style = MaterialTheme.typography.labelMedium)
                                }
                            }
                        }
                    }
                }
                if (isAdmin) {
                    item(key = "rename_group") {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            OutlinedTextField(
                                value = groupNameDraft,
                                onValueChange = { if (it.length <= 60) groupNameDraft = it },
                                label = { Text("Group Name") },
                                singleLine = true,
                                shape = RoundedCornerShape(14.dp),
                                modifier = Modifier.weight(1f)
                            )
                            AccentFilledButton(
                                enabled = !busy && groupNameDraft.trim() != conversation.groupName.trim(),
                                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp),
                                onClick = { onRenameGroup(groupNameDraft.trim()) }
                            ) {
                                Text("Save")
                            }
                        }
                    }
                }

                item(key = "hdr_current_members") {
                    Text(
                        text = "Current Members",
                        style = MaterialTheme.typography.labelLarge,
                        color = studioTheme.mutedColor
                    )
                }

                items(conversation.participantUids, key = { "gm_$it" }) { memberUid ->
                    val resolved = socialSnapshot.resolveProfile(
                        uid = memberUid,
                        fallbackDisplayName = conversation.memberDisplayName(memberUid, socialSnapshot.profilesByUid),
                        fallbackUsername = conversation.memberUsername(memberUid, socialSnapshot.profilesByUid)
                    )
                    Surface(
                        onClick = { if (memberUid != myUid) onInspectProfile(resolved) },
                        shape = RoundedCornerShape(16.dp),
                        color = studioTheme.bgColor,
                        border = BorderStroke(1.dp, studioTheme.softCardBorder),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            ArtistAvatar(
                                avatarFile = null,
                                displayName = resolved.effectiveTitle(),
                                size = 34.dp,
                                avatarData = resolved.avatarData
                            )
                            Column(modifier = Modifier.weight(1f)) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Text(
                                        text = if (memberUid == myUid) "${resolved.effectiveTitle()} (You)" else resolved.effectiveTitle(),
                                        style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold),
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.weight(1f, fill = false)
                                    )
                                    if (memberUid == conversation.adminUid) {
                                        Surface(
                                            shape = RoundedCornerShape(999.dp),
                                            color = studioTheme.softTintColor
                                        ) {
                                            Text(
                                                text = "Creator",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = studioTheme.primaryColor,
                                                modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp)
                                            )
                                        }
                                    }
                                }
                                if (resolved.username.isNotBlank()) {
                                    Text(
                                        text = "@${resolved.username}",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = studioTheme.mutedColor
                                    )
                                }
                            }
                            if (isAdmin && memberUid != myUid) {
                                IconButton(
                                    onClick = { onRemoveMember(memberUid) },
                                    enabled = !busy,
                                    modifier = Modifier.minimumInteractiveComponentSize()
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.PersonRemove,
                                        contentDescription = "Remove ${resolved.effectiveTitle()}",
                                        tint = MaterialTheme.colorScheme.error,
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                            }
                        }
                    }
                }

                if (isAdmin && remainingSlots > 0 && addableFriends.isNotEmpty()) {
                    item(key = "hdr_add_friends") {
                        Text(
                            text = "Add Friends ($remainingSlots spot${if (remainingSlots == 1) "" else "s"} left)",
                            style = MaterialTheme.typography.labelLarge,
                            color = studioTheme.primaryColor,
                            modifier = Modifier.padding(top = 4.dp)
                        )
                    }
                    items(addableFriends, key = { "addf_${it.userId}" }) { friend ->
                        val checked = friend.userId in pendingAddUids
                        val canCheck = checked || pendingAddUids.size < remainingSlots
                        Surface(
                            onClick = {
                                if (checked) pendingAddUids.remove(friend.userId)
                                else if (pendingAddUids.size < remainingSlots) pendingAddUids.add(friend.userId)
                            },
                            shape = RoundedCornerShape(14.dp),
                            color = if (checked) studioTheme.softTintColor else studioTheme.bgColor,
                            border = BorderStroke(1.dp, studioTheme.softCardBorder),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Text(
                                    text = "${friend.effectiveTitle()} (@${friend.username})",
                                    style = MaterialTheme.typography.bodySmall,
                                    modifier = Modifier.weight(1f),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Checkbox(
                                    checked = checked,
                                    enabled = canCheck,
                                    onCheckedChange = { isChecked ->
                                        if (isChecked && pendingAddUids.size < remainingSlots && friend.userId !in pendingAddUids) {
                                            pendingAddUids.add(friend.userId)
                                        } else if (!isChecked) {
                                            pendingAddUids.remove(friend.userId)
                                        }
                                    }
                                )
                            }
                        }
                    }
                    if (pendingAddUids.isNotEmpty()) {
                        item(key = "btn_add_selected_friends") {
                            AccentFilledButton(
                                enabled = !busy,
                                onClick = {
                                    val chosen = addableFriends.filter { it.userId in pendingAddUids }
                                    onAddFriends(chosen)
                                    pendingAddUids.clear()
                                },
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Icon(Icons.Rounded.GroupAdd, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("Add ${pendingAddUids.size} Friend${if (pendingAddUids.size == 1) "" else "s"}")
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            OutlinedButton(
                onClick = onLeaveGroup,
                enabled = !busy,
                shape = RoundedCornerShape(999.dp)
            ) {
                Text(
                    text = if (isAdmin) "Delete Group" else "Leave Group",
                    color = MaterialTheme.colorScheme.error
                )
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Done")
            }
        }
    )
}
