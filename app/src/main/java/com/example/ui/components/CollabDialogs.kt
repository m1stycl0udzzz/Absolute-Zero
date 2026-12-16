package com.example.ui.components

import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ExitToApp
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.rounded.ArrowDropDown
import androidx.compose.material.icons.rounded.Block
import androidx.compose.material.icons.rounded.ChatBubbleOutline
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Group
import androidx.compose.material.icons.rounded.PersonAdd
import androidx.compose.material.icons.rounded.PersonRemove
import androidx.compose.material.icons.rounded.PushPin
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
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
import androidx.compose.runtime.LaunchedEffect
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.TextFieldValue
import com.example.data.model.CollabInviteItem
import com.example.data.model.CollabPresenceItem
import com.example.data.model.CollabProjectItem
import com.example.data.model.CollabRole
import com.example.data.model.CollabScopeType
import com.example.data.model.MentionParser
import com.example.data.model.PublicProfile
import com.example.data.model.UserSettings
import com.example.data.model.normalizeBlacklistUsername
import com.example.ui.theme.LocalStudioTheme
import com.example.ui.viewmodel.CollabViewModel
import com.example.ui.viewmodel.SocialSnapshot
import kotlinx.coroutines.launch

@Composable
fun CollabRolePill(
    role: CollabRole,
    modifier: Modifier = Modifier
) {
    Surface(
        shape = RoundedCornerShape(999.dp),
        color = role.badgeColor.copy(alpha = 0.16f),
        border = BorderStroke(1.dp, role.badgeColor.copy(alpha = 0.6f)),
        modifier = modifier
    ) {
        Text(
            text = role.label,
            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
            color = role.badgeColor,
            maxLines = 1,
            modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp)
        )
    }
}

@Composable
fun CollabTeamBannerStrip(
    collab: CollabProjectItem,
    myUid: String = "",
    myRole: CollabRole,
    socialSnapshot: SocialSnapshot,
    presenceItems: List<CollabPresenceItem> = emptyList(),
    currentTrackId: String = "",
    onOpenTeam: () -> Unit,
    onOpenChat: () -> Unit,
    modifier: Modifier = Modifier
) {
    val studioTheme = LocalStudioTheme.current
    val memberCount = collab.memberUids.distinct().size
    val hostProfile = socialSnapshot.resolveProfile(collab.ownerId, collab.ownerName, collab.ownerUsername)
    val liveOthers = remember(presenceItems, myUid) {
        presenceItems
            .filter { it.isActive() && (myUid.isBlank() || it.userId != myUid) }
            .sortedByDescending { it.scopeType == CollabScopeType.TRACK }
            .distinctBy { it.userId }
    }

    Surface(
        shape = RoundedCornerShape(20.dp),
        color = studioTheme.cardColor,
        border = BorderStroke(
            1.dp,
            if (liveOthers.isNotEmpty()) Color(0xFF22C55E).copy(alpha = 0.5f)
            else studioTheme.primaryColor.copy(alpha = 0.35f)
        ),
        modifier = modifier
            .fillMaxWidth()
            .testTag("collab_team_banner")
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Surface(
                onClick = onOpenTeam,
                shape = CircleShape,
                color = studioTheme.softTintColor,
                modifier = Modifier.size(40.dp)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    AccentGradientIcon(
                        imageVector = Icons.Rounded.Group,
                        contentDescription = "Team list",
                        modifier = Modifier.size(20.dp)
                    )
                }
            }
            Column(
                modifier = Modifier
                    .weight(1f)
                    .clickable(onClick = onOpenTeam),
                verticalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text(
                        text = "$memberCount on team",
                        style = MaterialTheme.typography.labelLarge,
                        maxLines = 1
                    )
                    CollabRolePill(role = myRole)
                    if (liveOthers.isNotEmpty()) {
                        Surface(
                            shape = RoundedCornerShape(999.dp),
                            color = Color(0xFF22C55E).copy(alpha = 0.16f),
                            border = BorderStroke(1.dp, Color(0xFF22C55E).copy(alpha = 0.55f)),
                            modifier = Modifier.testTag("collab_live_count_pill")
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(6.dp)
                                        .clip(CircleShape)
                                        .background(Color(0xFF22C55E))
                                )
                                Text(
                                    text = "${liveOthers.size} live",
                                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                                    color = Color(0xFF16A34A),
                                    maxLines = 1
                                )
                            }
                        }
                    }
                }
                val subtitleText = if (liveOthers.isNotEmpty()) {
                    val first = liveOthers.first()
                    val firstHandle = if (first.username.isNotBlank()) "@${first.username}" else first.effectiveTitle()
                    val where = if (currentTrackId.isNotBlank() && first.scopeType == CollabScopeType.TRACK && first.trackId == currentTrackId) {
                        "in this track"
                    } else {
                        first.statusSummary().replaceFirstChar { it.lowercase() }
                    }
                    if (liveOthers.size == 1) "Live: $firstHandle $where"
                    else "Live: $firstHandle +${liveOthers.size - 1} active"
                } else {
                    "Host: ${hostProfile.effectiveTitle()}${if (hostProfile.username.isNotBlank()) " (@${hostProfile.username})" else ""}"
                }
                Text(
                    text = subtitleText,
                    style = MaterialTheme.typography.labelSmall,
                    color = if (liveOthers.isNotEmpty()) Color(0xFF16A34A) else studioTheme.mutedColor,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            OutlinedButton(
                onClick = onOpenTeam,
                shape = RoundedCornerShape(999.dp),
                border = BorderStroke(1.dp, studioTheme.softCardBorder),
                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                modifier = Modifier
                    .minimumInteractiveComponentSize()
                    .testTag("collab_open_team_button")
            ) {
                Text("Team", style = MaterialTheme.typography.labelMedium)
            }
            AccentFilledButton(
                onClick = onOpenChat,
                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                modifier = Modifier
                    .minimumInteractiveComponentSize()
                    .testTag("collab_open_chat_button")
            ) {
                Icon(Icons.Rounded.ChatBubbleOutline, contentDescription = null, modifier = Modifier.size(15.dp))
                Spacer(modifier = Modifier.width(4.dp))
                Text("Chat", style = MaterialTheme.typography.labelMedium)
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CollabTeamSheet(
    collab: CollabProjectItem,
    myUid: String,
    mySettings: UserSettings,
    myRole: CollabRole,
    pendingInvites: List<CollabInviteItem>,
    socialSnapshot: SocialSnapshot,
    collabViewModel: CollabViewModel,
    presenceItems: List<CollabPresenceItem> = emptyList(),
    currentTrackId: String = "",
    initialTab: String = "team",
    onInspectMember: (PublicProfile) -> Unit,
    onLeftCollab: () -> Unit = {},
    onDismiss: () -> Unit
) {
    val studioTheme = LocalStudioTheme.current
    val actionBusy by collabViewModel.actionBusy.collectAsStateWithLifecycle()
    val messages by collabViewModel.observeTeamMessages(collab.id)
        .collectAsStateWithLifecycle(initialValue = emptyList())

    var selectedTab by remember(collab.id, initialTab) { mutableStateOf(initialTab) }
    val memberCount = collab.memberUids.distinct().size

    val tabOptions = buildList {
        add("team" to "Team ($memberCount)")
        add("chat" to "Team Chat")
        if (myRole.canManageTeam) {
            add("manage" to "Invite & Ban")
        }
    }

    val imeGuard = rememberWindowImeGuard()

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
                .padding(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = collab.title.ifBlank { "Collaboration" },
                        style = MaterialTheme.typography.titleLarge,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = if (collab.scopeType == "folder") "Folder team & live chat" else "Track team & live chat",
                        style = MaterialTheme.typography.bodyMedium,
                        color = studioTheme.mutedColor
                    )
                }
                CollabRolePill(role = myRole)
            }

            SegmentedRow(
                options = tabOptions,
                selectedKey = if (tabOptions.any { it.first == selectedTab }) selectedTab else "team",
                onSelect = { selectedTab = it },
                modifier = Modifier.testTag("collab_sheet_tabs")
            )

            when (selectedTab) {
                "chat" -> {
                    CollabTeamChatPane(
                        collab = collab,
                        myUid = myUid,
                        mySettings = mySettings,
                        myRole = myRole,
                        messages = messages,
                        socialSnapshot = socialSnapshot,
                        onSend = { text, imageData, onSent ->
                            collabViewModel.sendTeamMessage(
                                collab = collab,
                                text = text,
                                mySettings = mySettings,
                                myRole = myRole,
                                imageData = imageData,
                                profilesByUid = socialSnapshot.profilesByUid,
                                onSent = onSent
                            )
                        },
                        onTogglePin = if (myRole.canPinTeamMessages) { msg ->
                            collabViewModel.togglePinTeamMessage(
                                collab = collab,
                                message = msg,
                                myRole = myRole,
                                actorName = mySettings.effectiveTitle()
                            )
                        } else null,
                        onEdit = { msg, newText, onDone ->
                            collabViewModel.editTeamMessage(collab, msg, newText, onDone)
                        },
                        onDelete = { msg ->
                            collabViewModel.deleteTeamMessage(collab, msg)
                        },
                        onInspectMember = onInspectMember
                    )
                }

                "manage" -> {
                    CollabManagePane(
                        collab = collab,
                        myUid = myUid,
                        mySettings = mySettings,
                        pendingInvites = pendingInvites,
                        socialSnapshot = socialSnapshot,
                        actionBusy = actionBusy,
                        collabViewModel = collabViewModel,
                        onInspectMember = onInspectMember
                    )
                }

                else -> {
                    CollabTeamListPane(
                        collab = collab,
                        myUid = myUid,
                        myRole = myRole,
                        socialSnapshot = socialSnapshot,
                        collabViewModel = collabViewModel,
                        presenceItems = presenceItems,
                        currentTrackId = currentTrackId,
                        onInspectMember = onInspectMember,
                        onLeftCollab = {
                            onDismiss()
                            onLeftCollab()
                        }
                    )
                }
            }
        }
    }
}

@Composable
private fun CollabTeamListPane(
    collab: CollabProjectItem,
    myUid: String,
    myRole: CollabRole,
    socialSnapshot: SocialSnapshot,
    collabViewModel: CollabViewModel,
    presenceItems: List<CollabPresenceItem> = emptyList(),
    currentTrackId: String = "",
    onInspectMember: (PublicProfile) -> Unit,
    onLeftCollab: () -> Unit
) {
    val studioTheme = LocalStudioTheme.current
    var pendingKick by remember { mutableStateOf<Pair<String, String>?>(null) }
    var pendingBan by remember { mutableStateOf<Triple<String, String, String>?>(null) }
    var showLeaveConfirm by remember { mutableStateOf(false) }

    pendingKick?.let { (targetUid, targetLabel) ->
        ConfirmActionDialog(
            title = "Remove Collaborator?",
            message = "Remove $targetLabel from “${collab.title}”? They will immediately lose access.",
            confirmLabel = "Remove",
            onConfirm = {
                pendingKick = null
                collabViewModel.kickMember(collab, targetUid, targetLabel)
            },
            onDismiss = { pendingKick = null }
        )
    }

    pendingBan?.let { (targetUid, targetUsername, targetLabel) ->
        ConfirmActionDialog(
            title = "Ban Collaborator?",
            message = "Ban $targetLabel from “${collab.title}”? They will be removed and prevented from receiving future invites.",
            confirmLabel = "Ban",
            onConfirm = {
                pendingBan = null
                collabViewModel.banMember(collab, targetUid, targetUsername, targetLabel)
            },
            onDismiss = { pendingBan = null }
        )
    }

    if (showLeaveConfirm) {
        ConfirmActionDialog(
            title = "Leave Collaboration?",
            message = "Leave “${collab.title}”? You will lose access unless the owner invites you again.",
            confirmLabel = "Leave",
            onConfirm = {
                showLeaveConfirm = false
                collabViewModel.leaveCollab(collab, onLeftCollab)
            },
            onDismiss = { showLeaveConfirm = false }
        )
    }

    val orderedMembers = remember(collab.memberUids, collab.ownerId) {
        val rest = collab.memberUids.filter { it.isNotBlank() && it != collab.ownerId }.distinct()
        listOf(collab.ownerId) + rest
    }
    val presenceByUid = remember(presenceItems) {
        presenceItems
            .filter { it.isActive() }
            .sortedWith(
                compareByDescending<CollabPresenceItem> { it.scopeType == CollabScopeType.TRACK }
                    .thenByDescending { it.lastSeenMs }
            )
            .associateBy { it.userId }
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(max = 420.dp)
            .verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        orderedMembers.forEach { uid ->
            val memberRole = collab.roleFor(uid) ?: CollabRole.COMMENTER
            val profile = if (uid == collab.ownerId) {
                socialSnapshot.resolveProfile(uid, collab.ownerName, collab.ownerUsername)
            } else {
                socialSnapshot.resolveProfile(uid)
            }
            val isHost = uid == collab.ownerId
            val canModerateThis = myRole.canManageTeam && !isHost && uid != myUid
            var showRoleMenu by remember(uid) { mutableStateOf(false) }

            Surface(
                onClick = { onInspectMember(profile) },
                shape = RoundedCornerShape(18.dp),
                color = studioTheme.bgColor,
                border = BorderStroke(1.dp, studioTheme.softCardBorder),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("team_member_row_$uid")
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    ArtistAvatar(
                        avatarFile = null,
                        displayName = profile.effectiveTitle(),
                        size = 42.dp,
                        avatarData = profile.avatarData,
                        statusDotColor = profile.availability().color,
                        statusIcon = profile.availability().icon,
                        onClick = { onInspectMember(profile) }
                    )
                    Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(
                            text = profile.effectiveTitle() + if (uid == myUid) " (You)" else "",
                            style = MaterialTheme.typography.titleSmall,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        if (profile.username.isNotBlank()) {
                            Text(
                                text = "@${profile.username} · Tap to view profile",
                                style = MaterialTheme.typography.labelSmall,
                                color = studioTheme.mutedColor,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        val activePresence = presenceByUid[uid]
                        val isLive = activePresence != null || uid == myUid
                        val presenceLabel = when {
                            uid == myUid -> if (currentTrackId.isNotBlank()) "In this track" else "Viewing folder"
                            activePresence != null -> {
                                if (currentTrackId.isNotBlank() &&
                                    activePresence.scopeType == CollabScopeType.TRACK &&
                                    activePresence.trackId == currentTrackId
                                ) {
                                    "In this track"
                                } else {
                                    activePresence.statusSummary()
                                }
                            }
                            else -> "Offline"
                        }
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(5.dp),
                            modifier = Modifier.testTag("member_presence_$uid")
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(7.dp)
                                    .clip(CircleShape)
                                    .background(
                                        if (isLive) Color(0xFF22C55E)
                                        else studioTheme.mutedColor.copy(alpha = 0.45f)
                                    )
                            )
                            Text(
                                text = presenceLabel,
                                style = MaterialTheme.typography.labelSmall.copy(
                                    fontWeight = if (isLive) FontWeight.SemiBold else FontWeight.Normal
                                ),
                                color = if (isLive) Color(0xFF16A34A) else studioTheme.mutedColor,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }

                    if (canModerateThis) {
                        Box {
                            Surface(
                                onClick = { showRoleMenu = true },
                                shape = RoundedCornerShape(999.dp),
                                color = memberRole.badgeColor.copy(alpha = 0.16f),
                                border = BorderStroke(1.dp, memberRole.badgeColor.copy(alpha = 0.6f))
                            ) {
                                Row(
                                    modifier = Modifier.padding(start = 9.dp, end = 4.dp, top = 4.dp, bottom = 4.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = memberRole.label,
                                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                                        color = memberRole.badgeColor
                                    )
                                    Icon(
                                        imageVector = Icons.Rounded.ArrowDropDown,
                                        contentDescription = "Change role",
                                        tint = memberRole.badgeColor,
                                        modifier = Modifier.size(16.dp)
                                    )
                                }
                            }
                            DropdownMenu(
                                expanded = showRoleMenu,
                                onDismissRequest = { showRoleMenu = false }
                            ) {
                                CollabRole.invitableRoles.forEach { option ->
                                    DropdownMenuItem(
                                        text = { Text(option.label) },
                                        onClick = {
                                            showRoleMenu = false
                                            collabViewModel.changeMemberRole(collab, uid, option)
                                        }
                                    )
                                }
                            }
                        }

                        IconButton(
                            onClick = {
                                pendingKick = uid to profile.effectiveTitle()
                            },
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .testTag("kick_member_$uid")
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.PersonRemove,
                                contentDescription = "Kick member",
                                tint = studioTheme.warningColor,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                        IconButton(
                            onClick = {
                                pendingBan = Triple(uid, profile.username, profile.effectiveTitle())
                            },
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .testTag("ban_member_$uid")
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Block,
                                contentDescription = "Ban member",
                                tint = MaterialTheme.colorScheme.error,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    } else {
                        CollabRolePill(role = memberRole)
                    }
                }
            }
        }

        if (myUid != collab.ownerId && myUid in collab.memberUids) {
            Spacer(modifier = Modifier.height(4.dp))
            OutlinedButton(
                onClick = { showLeaveConfirm = true },
                shape = RoundedCornerShape(999.dp),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.error.copy(alpha = 0.5f)),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("leave_collab_button")
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Rounded.ExitToApp,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.error,
                    modifier = Modifier.size(16.dp)
                )
                Spacer(modifier = Modifier.width(6.dp))
                Text("Leave Collaboration", color = MaterialTheme.colorScheme.error)
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun CollabManagePane(
    collab: CollabProjectItem,
    myUid: String,
    mySettings: UserSettings,
    pendingInvites: List<CollabInviteItem>,
    socialSnapshot: SocialSnapshot,
    actionBusy: Boolean,
    collabViewModel: CollabViewModel,
    onInspectMember: (PublicProfile) -> Unit
) {
    val studioTheme = LocalStudioTheme.current
    val friends = remember(socialSnapshot, myUid) { socialSnapshot.acceptedFriends(myUid) }
    var chosenRole by remember { mutableStateOf(CollabRole.COMMENTER) }
    var inviteUsernameInput by remember { mutableStateOf("") }
    var blacklistInput by remember { mutableStateOf("") }
    var pendingBlacklistUsername by remember { mutableStateOf<String?>(null) }
    var pendingUnblacklist by remember { mutableStateOf<Pair<String?, String>?>(null) }

    pendingBlacklistUsername?.let { rawHandle ->
        val clean = rawHandle.trim().removePrefix("@")
        ConfirmActionDialog(
            title = "Blacklist @$clean?",
            message = "Blacklist @$clean from “${collab.title}”? Any pending invite or active membership for this account will be revoked.",
            confirmLabel = "Blacklist",
            onConfirm = {
                pendingBlacklistUsername = null
                collabViewModel.blacklistUsername(
                    collab = collab,
                    rawUsername = rawHandle,
                    profilesByUid = socialSnapshot.profilesByUid
                )
                blacklistInput = ""
            },
            onDismiss = { pendingBlacklistUsername = null }
        )
    }

    pendingUnblacklist?.let { (matchingUid, handle) ->
        ConfirmActionDialog(
            title = "Remove @$handle From Blacklist?",
            message = "Allow @$handle to be invited to “${collab.title}” again?",
            confirmLabel = "Remove",
            isDestructive = false,
            onConfirm = {
                pendingUnblacklist = null
                collabViewModel.removeBlacklistEntry(collab, matchingUid, handle)
            },
            onDismiss = { pendingUnblacklist = null }
        )
    }

    val hostProf = remember(socialSnapshot, collab, mySettings) {
        socialSnapshot.resolveProfile(
            collab.ownerId,
            collab.ownerName,
            collab.ownerUsername
        )
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(max = 440.dp)
            .verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Text("Invite Role", style = MaterialTheme.typography.titleSmall)
        Column(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            CollabRole.invitableRoles.chunked(2).forEach { rowRoles ->
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    rowRoles.forEach { role ->
                        val selected = role == chosenRole
                        Surface(
                            onClick = { chosenRole = role },
                            shape = RoundedCornerShape(999.dp),
                            color = if (selected) role.badgeColor.copy(alpha = 0.2f) else studioTheme.bgColor,
                            border = BorderStroke(
                                1.dp,
                                if (selected) role.badgeColor else studioTheme.softCardBorder
                            ),
                            modifier = Modifier
                                .weight(1f)
                                .testTag("invite_role_${role.key}")
                        ) {
                            Box(
                                modifier = Modifier.padding(vertical = 8.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = role.label,
                                    style = MaterialTheme.typography.labelMedium.copy(
                                        fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium
                                    ),
                                    color = if (selected) role.badgeColor else MaterialTheme.colorScheme.onSurface
                                )
                            }
                        }
                    }
                    if (rowRoles.size == 1) {
                        Spacer(modifier = Modifier.weight(1f))
                    }
                }
            }
        }
        Text(
            text = chosenRole.description,
            style = MaterialTheme.typography.bodySmall,
            color = studioTheme.mutedColor
        )

        Text("Invite by @username", style = MaterialTheme.typography.titleSmall)
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            OutlinedTextField(
                value = inviteUsernameInput,
                onValueChange = { if (it.length <= 21) inviteUsernameInput = it },
                placeholder = { Text("@username") },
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
                    .testTag("invite_username_input")
            )
            AccentFilledButton(
                enabled = !actionBusy && inviteUsernameInput.trim().removePrefix("@").length >= 2,
                onClick = {
                    val raw = inviteUsernameInput
                    collabViewModel.inviteByUsername(
                        ownerId = collab.ownerId,
                        scopeType = collab.scopeType,
                        folderId = collab.folderId,
                        trackId = collab.trackId,
                        projectTitle = collab.title,
                        ownerName = hostProf.effectiveTitle().ifBlank { mySettings.effectiveTitle() },
                        ownerUsername = hostProf.username.ifBlank { mySettings.username },
                        trackIdsInFolder = collab.trackIds,
                        mySettings = mySettings,
                        rawUsername = raw,
                        role = chosenRole,
                        onInvited = { inviteUsernameInput = "" }
                    )
                },
                modifier = Modifier
                    .minimumInteractiveComponentSize()
                    .testTag("invite_username_button")
            ) {
                Icon(Icons.Rounded.PersonAdd, contentDescription = null, modifier = Modifier.size(15.dp))
                Spacer(modifier = Modifier.width(4.dp))
                Text("Invite")
            }
        }

        if (pendingInvites.isNotEmpty()) {
            Text("Pending Invites (${pendingInvites.size})", style = MaterialTheme.typography.titleSmall)
            pendingInvites.forEach { inv ->
                val inviteeProfile = socialSnapshot.resolveProfile(
                    inv.toUserId,
                    inv.toDisplayName,
                    inv.toUsername
                )
                Surface(
                    onClick = { onInspectMember(inviteeProfile) },
                    shape = RoundedCornerShape(16.dp),
                    color = studioTheme.bgColor,
                    border = BorderStroke(1.dp, studioTheme.softCardBorder),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        ArtistAvatar(
                            avatarFile = null,
                            displayName = inviteeProfile.effectiveTitle(),
                            size = 34.dp,
                            avatarData = inviteeProfile.avatarData,
                            statusDotColor = inviteeProfile.availability().color,
                            statusIcon = inviteeProfile.availability().icon,
                            onClick = { onInspectMember(inviteeProfile) }
                        )
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = inviteeProfile.effectiveTitle(),
                                style = MaterialTheme.typography.titleSmall,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = buildString {
                                    if (inviteeProfile.username.isNotBlank()) append("@${inviteeProfile.username} · ")
                                    append("Invited as ${inv.collabRole().label}")
                                },
                                style = MaterialTheme.typography.labelSmall,
                                color = studioTheme.mutedColor,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        OutlinedButton(
                            enabled = !actionBusy,
                            onClick = {
                                collabViewModel.inviteFriend(
                                    ownerId = collab.ownerId,
                                    scopeType = collab.scopeType,
                                    folderId = collab.folderId,
                                    trackId = collab.trackId,
                                    projectTitle = collab.title,
                                    ownerName = hostProf.effectiveTitle().ifBlank { mySettings.effectiveTitle() },
                                    ownerUsername = hostProf.username.ifBlank { mySettings.username },
                                    trackIdsInFolder = collab.trackIds,
                                    mySettings = mySettings,
                                    target = inviteeProfile,
                                    role = chosenRole
                                )
                            },
                            shape = RoundedCornerShape(999.dp),
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                            modifier = Modifier.testTag("resend_invite_btn_${inv.toUserId}")
                        ) {
                            Text(
                                text = if (inv.collabRole() == chosenRole) "Resend" else "Set ${chosenRole.label}",
                                style = MaterialTheme.typography.labelSmall
                            )
                        }
                    }
                }
            }
        }

        Text("Invite Friends", style = MaterialTheme.typography.titleSmall)
        if (friends.isEmpty()) {
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = studioTheme.bgColor,
                border = BorderStroke(1.dp, studioTheme.softCardBorder),
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(
                    text = "Invite any artist above by @username, or add friends in Find Artists for quick invites here.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = studioTheme.mutedColor,
                    modifier = Modifier.padding(14.dp)
                )
            }
        } else {
            friends.forEach { friend ->
                val friendUid = friend.otherUserId(myUid)
                val friendProfile = socialSnapshot.resolveProfile(
                    friendUid,
                    friend.otherDisplayName(myUid),
                    friend.otherUsername(myUid)
                )
                val isMember = friendUid in collab.memberUids
                val isBanned = friendUid in collab.bannedUids ||
                    normalizeBlacklistUsername(friendProfile.username) in collab.blacklistedUsernames
                val pendingInv = pendingInvites.firstOrNull { it.toUserId == friendUid }

                Surface(
                    onClick = { onInspectMember(friendProfile) },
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
                        ArtistAvatar(
                            avatarFile = null,
                            displayName = friendProfile.effectiveTitle(),
                            size = 38.dp,
                            avatarData = friendProfile.avatarData,
                            statusDotColor = friendProfile.availability().color,
                            statusIcon = friendProfile.availability().icon,
                            onClick = { onInspectMember(friendProfile) }
                        )
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = friendProfile.effectiveTitle(),
                                style = MaterialTheme.typography.titleSmall,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            if (friendProfile.username.isNotBlank()) {
                                Text(
                                    text = "@${friendProfile.username}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = studioTheme.mutedColor
                                )
                            }
                        }
                        when {
                            isBanned -> Text(
                                text = "Blacklisted",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.error
                            )
                            isMember -> CollabRolePill(role = collab.roleFor(friendUid) ?: CollabRole.COMMENTER)
                            pendingInv != null -> OutlinedButton(
                                enabled = !actionBusy,
                                onClick = {
                                    collabViewModel.inviteFriend(
                                        ownerId = collab.ownerId,
                                        scopeType = collab.scopeType,
                                        folderId = collab.folderId,
                                        trackId = collab.trackId,
                                        projectTitle = collab.title,
                                        ownerName = hostProf.effectiveTitle().ifBlank { mySettings.effectiveTitle() },
                                        ownerUsername = hostProf.username.ifBlank { mySettings.username },
                                        trackIdsInFolder = collab.trackIds,
                                        mySettings = mySettings,
                                        target = friendProfile,
                                        role = chosenRole
                                    )
                                },
                                shape = RoundedCornerShape(999.dp),
                                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                                modifier = Modifier.testTag("invite_friend_btn_$friendUid")
                            ) {
                                Text(
                                    text = if (pendingInv.collabRole() == chosenRole) "Pending · Resend" else "Update (${chosenRole.label})",
                                    style = MaterialTheme.typography.labelSmall
                                )
                            }
                            else -> AccentFilledButton(
                                enabled = !actionBusy,
                                onClick = {
                                    collabViewModel.inviteFriend(
                                        ownerId = collab.ownerId,
                                        scopeType = collab.scopeType,
                                        folderId = collab.folderId,
                                        trackId = collab.trackId,
                                        projectTitle = collab.title,
                                        ownerName = hostProf.effectiveTitle().ifBlank { mySettings.effectiveTitle() },
                                        ownerUsername = hostProf.username.ifBlank { mySettings.username },
                                        trackIdsInFolder = collab.trackIds,
                                        mySettings = mySettings,
                                        target = friendProfile,
                                        role = chosenRole
                                    )
                                },
                                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                                modifier = Modifier.testTag("invite_friend_btn_$friendUid")
                            ) {
                                Icon(Icons.Rounded.PersonAdd, contentDescription = null, modifier = Modifier.size(14.dp))
                                Spacer(modifier = Modifier.width(4.dp))
                                Text("Invite")
                            }
                        }
                    }
                }
            }
        }

        // Blacklist by username
        Text("Blacklist by @username", style = MaterialTheme.typography.titleSmall)
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            OutlinedTextField(
                value = blacklistInput,
                onValueChange = { if (it.length <= 21) blacklistInput = it },
                placeholder = { Text("@username") },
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
                    .testTag("blacklist_username_input")
            )
            Button(
                enabled = !actionBusy && blacklistInput.trim().removePrefix("@").length >= 2,
                onClick = { pendingBlacklistUsername = blacklistInput },
                shape = RoundedCornerShape(999.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = MaterialTheme.colorScheme.error,
                    contentColor = MaterialTheme.colorScheme.onError
                ),
                modifier = Modifier
                    .minimumInteractiveComponentSize()
                    .testTag("blacklist_username_button")
            ) {
                Text("Blacklist")
            }
        }

        if (collab.blacklistedUsernames.isNotEmpty() || collab.bannedUids.isNotEmpty()) {
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                collab.blacklistedUsernames.forEach { handle ->
                    val matchingUid = collab.bannedUids.firstOrNull { uid ->
                        normalizeBlacklistUsername(socialSnapshot.profilesByUid[uid]?.username.orEmpty()) == handle
                    }
                    Surface(
                        shape = RoundedCornerShape(999.dp),
                        color = MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.45f),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.error.copy(alpha = 0.4f))
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.padding(start = 10.dp, end = 6.dp, top = 4.dp, bottom = 4.dp)
                        ) {
                            Text("@$handle", style = MaterialTheme.typography.labelMedium)
                            Spacer(modifier = Modifier.width(4.dp))
                            Icon(
                                imageVector = Icons.Rounded.Close,
                                contentDescription = "Remove @$handle from blacklist",
                                modifier = Modifier
                                    .size(16.dp)
                                    .clip(CircleShape)
                                    .clickable {
                                        pendingUnblacklist = matchingUid to handle
                                    }
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun CollabTeamChatPane(
    collab: CollabProjectItem,
    myUid: String,
    mySettings: UserSettings,
    myRole: CollabRole,
    messages: List<com.example.data.model.CollabChatMessageItem>,
    socialSnapshot: SocialSnapshot,
    onSend: (text: String, imageData: String, onSent: () -> Unit) -> Unit,
    onTogglePin: ((com.example.data.model.CollabChatMessageItem?) -> Unit)? = null,
    onEdit: (com.example.data.model.CollabChatMessageItem, String, () -> Unit) -> Unit = { _, _, _ -> },
    onDelete: (com.example.data.model.CollabChatMessageItem) -> Unit = {},
    onInspectMember: (PublicProfile) -> Unit
) {
    val studioTheme = LocalStudioTheme.current
    val context = LocalContext.current
    val listState = rememberLazyListState()
    val coroutineScope = rememberCoroutineScope()
    var draft by remember(collab.id) { mutableStateOf(TextFieldValue("")) }
    var pendingImageData by remember(collab.id) { mutableStateOf("") }
    var encodingImage by remember(collab.id) { mutableStateOf(false) }
    var fullscreenImageData by remember { mutableStateOf<String?>(null) }
    var showPinnedSheet by remember(collab.id) { mutableStateOf(false) }
    var editingMessage by remember { mutableStateOf<com.example.data.model.CollabChatMessageItem?>(null) }
    var deletingMessage by remember { mutableStateOf<com.example.data.model.CollabChatMessageItem?>(null) }

    val pickImageLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            encodingImage = true
            coroutineScope.launch {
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
    fullscreenImageData?.let { img ->
        FullScreenImageDialog(imageData = img, onDismiss = { fullscreenImageData = null })
    }

    val pinnedMessages = remember(messages, collab.pinnedMessageId) {
        messages
            .filter { it.isEffectivelyPinned(collab.pinnedMessageId) }
            .sortedByDescending { it.pinnedAtMs }
    }

    if (showPinnedSheet) {
        PinnedMessagesSheet(
            pinnedItems = pinnedMessages.map { msg ->
                val senderProfile = socialSnapshot.resolveProfile(
                    msg.senderId,
                    msg.senderDisplayName,
                    msg.senderUsername
                )
                PinnedMessageUiItem(
                    id = msg.id,
                    senderName = senderProfile.effectiveTitle(),
                    text = msg.text.ifBlank { if (msg.imageData.isNotBlank()) "Photo" else "" },
                    edited = msg.edited,
                    pinnedByName = msg.pinnedByName,
                    timestampLabel = msg.createdAt?.let { formatTimestampDate(it) }.orEmpty(),
                    imageData = msg.imageData
                )
            },
            canUnpin = onTogglePin != null,
            onJumpToMessage = { targetId ->
                val idx = messages.indexOfFirst { it.id == targetId }
                if (idx >= 0) {
                    coroutineScope.launch { listState.animateScrollToItem(idx) }
                }
            },
            onUnpin = { targetId ->
                val target = messages.firstOrNull { it.id == targetId }
                onTogglePin?.invoke(target)
            },
            onDismiss = { showPinnedSheet = false }
        )
    }

    editingMessage?.let { target ->
        EditMessageDialog(
            initialText = target.text,
            allowEmpty = target.imageData.isNotBlank(),
            onSave = { updated ->
                onEdit(target, updated) { editingMessage = null }
            },
            onDismiss = { editingMessage = null }
        )
    }

    deletingMessage?.let { target ->
        ConfirmDeleteDialog(
            title = "Delete message?",
            message = "This removes the message for everyone in Team Chat.",
            onConfirm = {
                deletingMessage = null
                onDelete(target)
            },
            onDismiss = { deletingMessage = null }
        )
    }

    val teamProfiles = remember(collab.memberUids, socialSnapshot.profilesByUid) {
        collab.memberUids
            .asSequence()
            .filter { it.isNotBlank() }
            .distinct()
            .mapNotNull { uid -> socialSnapshot.profilesByUid[uid] }
            .filter { it.username.isNotBlank() }
            .toList()
    }
    val profilesByUsername = remember(teamProfiles) {
        teamProfiles.associateBy { it.username.trim().lowercase() }
    }
    val isMentionQueryActive = remember(draft.text, draft.selection) {
        MentionParser.detectActiveMentionQuery(draft.text, draft.selection.start) != null
    }
    val mentionSuggestions = rememberMentionSuggestions(
        draft = draft,
        candidates = teamProfiles,
        excludeUid = myUid
    )

    LaunchedEffect(messages.size) {
        if (messages.isNotEmpty()) {
            listState.animateScrollToItem(messages.lastIndex)
        }
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 260.dp, max = 430.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        if (pinnedMessages.isNotEmpty() || onTogglePin != null) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = if (pinnedMessages.isNotEmpty()) {
                        "${pinnedMessages.size} pinned message${if (pinnedMessages.size == 1) "" else "s"}"
                    } else {
                        "Team Chat"
                    },
                    style = MaterialTheme.typography.labelMedium,
                    color = studioTheme.mutedColor
                )
                PinnedMessagesHeaderButton(
                    count = pinnedMessages.size,
                    onClick = { showPinnedSheet = true },
                    testTag = "team_chat_pinned_button"
                )
            }
        }
        LazyColumn(
            state = listState,
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(8.dp),
            contentPadding = PaddingValues(vertical = 4.dp)
        ) {
            if (messages.isEmpty()) {
                item(key = "empty_chat") {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 28.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = if (collab.isActiveCollaboration()) {
                                "Start discussing lyrics, arrangement, and mix feedback with your team."
                            } else {
                                "Invite a friend to start collaborating in Team Chat."
                            },
                            style = MaterialTheme.typography.bodyMedium,
                            color = studioTheme.mutedColor
                        )
                    }
                }
            } else {
                items(messages, key = { it.id }) { msg ->
                    val isMine = msg.senderId == myUid
                    val senderProfile = socialSnapshot.resolveProfile(
                        msg.senderId,
                        msg.senderDisplayName,
                        msg.senderUsername
                    )
                    val senderRole = collab.roleFor(msg.senderId) ?: msg.roleEnum()

                    Column(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalAlignment = if (isMine) Alignment.End else Alignment.Start
                    ) {
                        if (!isMine) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                modifier = Modifier
                                    .clickable { onInspectMember(senderProfile) }
                                    .padding(bottom = 2.dp)
                            ) {
                                ArtistAvatar(
                                    avatarFile = null,
                                    displayName = senderProfile.effectiveTitle(),
                                    size = 22.dp,
                                    avatarData = senderProfile.avatarData,
                                    onClick = { onInspectMember(senderProfile) }
                                )
                                AccentGradientText(
                                    text = senderProfile.effectiveTitle(),
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.SemiBold
                                )
                                CollabRolePill(role = senderRole)
                            }
                        }
                        val isPinned = msg.isEffectivelyPinned(collab.pinnedMessageId)
                        val canDeleteMsg = isMine || myRole == CollabRole.HOST
                        val bubbleShape = RoundedCornerShape(
                            topStart = 18.dp,
                            topEnd = 18.dp,
                            bottomStart = if (isMine) 18.dp else 4.dp,
                            bottomEnd = if (isMine) 4.dp else 18.dp
                        )
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(2.dp)
                        ) {
                            if (isMine) {
                                ChatMessageOverflowButton(
                                    isMine = true,
                                    canPin = onTogglePin != null,
                                    canDelete = canDeleteMsg,
                                    isPinned = isPinned,
                                    testTag = "team_msg_menu_${msg.id}",
                                    onTogglePin = { onTogglePin?.invoke(msg) },
                                    onEdit = { editingMessage = msg },
                                    onDelete = { deletingMessage = msg }
                                )
                            }
                            Surface(
                                shape = bubbleShape,
                                color = if (isMine) Color.Transparent else studioTheme.bgColor,
                                border = when {
                                    isPinned && !isMine -> BorderStroke(1.2.dp, studioTheme.primaryColor.copy(alpha = 0.7f))
                                    isMine -> null
                                    else -> BorderStroke(1.dp, studioTheme.softCardBorder)
                                },
                                modifier = Modifier.widthIn(max = 260.dp)
                            ) {
                                val hasImage = msg.imageData.isNotBlank()
                                val hasText = msg.text.isNotBlank()
                                Box(
                                    modifier = if (isMine) {
                                        Modifier.background(studioTheme.accentBrush, bubbleShape)
                                    } else {
                                        Modifier
                                    }
                                ) {
                                    Column(
                                        modifier = Modifier.padding(
                                            horizontal = if (hasImage && !hasText) 6.dp else if (hasImage) 8.dp else 12.dp,
                                            vertical = if (hasImage && !hasText) 6.dp else if (hasImage) 8.dp else 9.dp
                                        ),
                                        verticalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        if (hasImage) {
                                            AttachmentImageCard(
                                                imageData = msg.imageData,
                                                contentDescription = "Team chat photo",
                                                onClick = { fullscreenImageData = msg.imageData },
                                                maxWidth = 232.dp,
                                                cornerRadius = 12.dp,
                                                borderColor = if (isMine) studioTheme.onAccent.copy(alpha = 0.2f) else null
                                            )
                                        }
                                        if (hasText) {
                                            MentionText(
                                                text = msg.text,
                                                profilesByUsername = profilesByUsername,
                                                onMentionClick = onInspectMember,
                                                style = MaterialTheme.typography.bodyMedium,
                                                color = if (isMine) studioTheme.onAccent else MaterialTheme.colorScheme.onSurface,
                                                mentionColor = if (isMine) studioTheme.onAccent else studioTheme.primaryColor,
                                                highlightUnresolved = false,
                                                modifier = if (hasImage) Modifier.padding(horizontal = 4.dp) else Modifier
                                            )
                                        }
                                    }
                                }
                            }
                            if (!isMine) {
                                ChatMessageOverflowButton(
                                    isMine = false,
                                    canPin = onTogglePin != null,
                                    canDelete = canDeleteMsg,
                                    isPinned = isPinned,
                                    testTag = "team_msg_menu_${msg.id}",
                                    onTogglePin = { onTogglePin?.invoke(msg) },
                                    onEdit = { editingMessage = msg },
                                    onDelete = { deletingMessage = msg }
                                )
                            }
                        }
                        if (isPinned || msg.edited) {
                            val metaLabel = when {
                                isPinned && msg.edited -> "Pinned · (edited)"
                                isPinned -> "Pinned"
                                else -> "(edited)"
                            }
                            Text(
                                text = metaLabel,
                                style = MaterialTheme.typography.labelSmall,
                                color = if (isPinned) studioTheme.primaryColor else studioTheme.mutedColor,
                                modifier = Modifier.padding(horizontal = 4.dp, vertical = 1.dp)
                            )
                        }
                    }
                }
            }
        }

        if (myRole.canSendTeamChat) {
            MentionSuggestionStrip(
                suggestions = mentionSuggestions,
                headerLabel = "Mention a member",
                isMentionActive = isMentionQueryActive,
                emptyHint = "Only members in this chat can be mentioned",
                onSelect = { profile ->
                    val (newText, newCursor) = MentionParser.insertMention(
                        text = draft.text,
                        cursorPosition = draft.selection.start,
                        username = profile.username
                    )
                    draft = TextFieldValue(
                        text = newText.take(1000),
                        selection = TextRange(newCursor.coerceAtMost(1000))
                    )
                }
            )
            AttachmentImagePreviewRow(
                imageData = pendingImageData,
                encoding = encodingImage,
                onRemove = { pendingImageData = "" },
                testTagPrefix = "team_chat_image"
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                AttachImageIconButton(
                    enabled = !encodingImage,
                    hasImage = pendingImageData.isNotBlank(),
                    onClick = {
                        pickImageLauncher.launch(
                            PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                        )
                    },
                    contentDescription = "Attach image to team chat",
                    testTag = "team_chat_attach_image_button"
                )
                OutlinedTextField(
                    value = draft,
                    onValueChange = { if (it.text.length <= 1000) draft = it },
                    placeholder = { Text("Message team (@username to mention)…") },
                    maxLines = 3,
                    shape = RoundedCornerShape(999.dp),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedContainerColor = studioTheme.bgColor,
                        unfocusedContainerColor = studioTheme.bgColor,
                        focusedBorderColor = studioTheme.primaryColor,
                        unfocusedBorderColor = studioTheme.softCardBorder
                    ),
                    modifier = Modifier
                        .weight(1f)
                        .testTag("team_chat_input")
                )
                val canSend = !encodingImage && (draft.text.trim().isNotEmpty() || pendingImageData.isNotBlank())
                Surface(
                    enabled = canSend,
                    onClick = {
                        val clean = draft.text.trim()
                        val img = pendingImageData
                        if (!encodingImage && (clean.isNotEmpty() || img.isNotBlank())) {
                            onSend(clean, img) {
                                draft = TextFieldValue("")
                                pendingImageData = ""
                            }
                        }
                    },
                    shape = CircleShape,
                    color = Color.Transparent,
                    modifier = Modifier
                        .size(48.dp)
                        .minimumInteractiveComponentSize()
                        .testTag("team_chat_send_button")
                ) {
                    Box(
                        modifier = Modifier.background(
                            brush = if (canSend) studioTheme.accentBrush else SolidColor(studioTheme.borderColor),
                            shape = CircleShape
                        ),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.Send,
                            contentDescription = "Send team message",
                            tint = if (canSend) studioTheme.onAccent else studioTheme.mutedColor,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }
            }
        } else {
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = studioTheme.bgColor,
                border = BorderStroke(1.dp, studioTheme.softCardBorder),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("team_chat_viewer_readonly")
            ) {
                Text(
                    text = "Viewer mode: Team chat is read-only.",
                    style = MaterialTheme.typography.bodySmall,
                    color = studioTheme.mutedColor,
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp)
                )
            }
        }
    }
}
