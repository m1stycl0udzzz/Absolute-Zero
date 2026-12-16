package com.example.ui.screens

import android.graphics.Bitmap
import android.widget.Toast
import androidx.activity.compose.BackHandler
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
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Mail
import androidx.compose.material.icons.rounded.PersonSearch
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.R
import com.example.data.model.ChatMessageItem
import com.example.data.model.CollabInviteItem
import com.example.data.model.CollabScopeType
import com.example.data.model.ConversationItem
import com.example.data.model.FriendRequestItem
import com.example.data.model.PublicProfile
import com.example.data.model.RequestStatus
import com.example.data.model.UserSettings
import com.example.ui.components.AccentFilledButton
import com.example.ui.components.AccentGradientIcon
import com.example.ui.components.AccentGradientText
import com.example.ui.components.ArtistAvatar
import com.example.ui.components.AttachImageIconButton
import com.example.ui.components.AttachmentImageCard
import com.example.ui.components.AttachmentImagePreviewRow
import com.example.ui.components.BubblyIconButton
import com.example.ui.components.CollabRolePill
import com.example.ui.components.FullScreenImageDialog
import com.example.ui.components.SegmentedRow
import com.example.ui.components.encodeImageAttachmentData
import com.example.ui.components.formatTimestampDate
import com.example.ui.theme.LocalStudioTheme
import com.example.ui.viewmodel.CollabSnapshot
import com.example.ui.viewmodel.CollabViewModel
import com.example.ui.viewmodel.SocialSnapshot
import com.example.ui.viewmodel.SocialViewModel
import kotlinx.coroutines.launch

import androidx.compose.material.icons.rounded.Group
import androidx.compose.material.icons.rounded.GroupAdd
import androidx.compose.material.icons.rounded.PushPin
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.TextFieldValue
import com.example.data.model.DELETED_ACCOUNT_NAME
import com.example.data.model.MAX_GROUP_PARTICIPANTS
import com.example.data.model.MentionAlertItem
import com.example.data.model.MentionParser
import com.example.data.model.MentionSourceType
import com.example.ui.components.ChatMessageOverflowButton
import com.example.ui.components.ConfirmActionDialog
import com.example.ui.components.CreateGroupChatDialog
import com.example.ui.components.EditMessageDialog
import com.example.ui.components.GroupChatAvatar
import com.example.ui.components.GroupMembersDialog
import com.example.ui.components.ImeClosingBackHandler
import com.example.ui.components.MentionSuggestionStrip
import com.example.ui.components.MentionText
import com.example.ui.components.NotificationBellButton
import com.example.ui.components.NotificationsBottomSheet
import com.example.ui.components.PinnedMessageUiItem
import com.example.ui.components.PinnedMessagesHeaderButton
import com.example.ui.components.PinnedMessagesSheet
import com.example.ui.components.formatTimestampDate
import com.example.ui.components.rememberMentionSuggestions

@Composable
fun InboxScreen(
    mySettings: UserSettings,
    socialViewModel: SocialViewModel,
    collabSnapshot: CollabSnapshot = CollabSnapshot(),
    collabViewModel: CollabViewModel? = null,
    initialConvId: String? = null,
    initialTab: String? = null,
    onOpenStudioTrack: (ownerId: String, trackId: String) -> Unit = { _, _ -> },
    onOpenFolderScreen: (ownerId: String, folderId: String) -> Unit = { _, _ -> },
    encodeGroupIconBitmap: (suspend (Bitmap) -> String)? = null,
    onBackToHub: () -> Unit,
    onOpenSearchArtists: () -> Unit
) {
    val myUid = mySettings.userId
    val socialSnapshot by socialViewModel.socialState.collectAsStateWithLifecycle()
    val actionBusy by socialViewModel.actionBusy.collectAsStateWithLifecycle()
    val draftChatTarget by socialViewModel.draftChatTarget.collectAsStateWithLifecycle()

    var selectedTab by remember(initialTab) {
        mutableStateOf(
            initialTab?.takeIf { it in setOf("requests", "messages", "friends") } ?: "requests"
        )
    }
    var activeConvId by remember(initialConvId) { mutableStateOf(initialConvId) }
    var showNotificationsSheet by remember { mutableStateOf(false) }
    var inspectedArtist by remember { mutableStateOf<PublicProfile?>(null) }
    var messageTargetArtist by remember { mutableStateOf<PublicProfile?>(null) }
    var pendingCloseConv by remember { mutableStateOf<ConversationItem?>(null) }
    var pendingRemoveFriend by remember { mutableStateOf<Pair<FriendRequestItem, String>?>(null) }
    var pendingCancelRequest by remember { mutableStateOf<Pair<FriendRequestItem, String>?>(null) }
    var showCreateGroupDialog by remember { mutableStateOf(false) }
    var activeGroupMembersConvId by remember { mutableStateOf<String?>(null) }

    val activeConversation = remember(socialSnapshot.conversations, activeConvId) {
        activeConvId?.let { id -> socialSnapshot.conversations.firstOrNull { it.id == id } }
    }
    val groupMembersConversation = remember(socialSnapshot.conversations, activeGroupMembersConvId) {
        activeGroupMembersConvId?.let { id -> socialSnapshot.conversations.firstOrNull { it.id == id } }
    }

    LaunchedEffect(draftChatTarget) {
        val target = draftChatTarget ?: return@LaunchedEffect
        val existing = socialSnapshot.findDirectConversation(target.userId)
        if (existing != null) {
            selectedTab = "messages"
            activeConvId = existing.id
        } else {
            messageTargetArtist = target
        }
        socialViewModel.clearDraftChatTarget()
    }

    inspectedArtist?.let { rawArtist ->
        val artist = socialSnapshot.profilesByUid[rawArtist.userId] ?: rawArtist
        ArtistProfileBottomSheet(
            artist = artist,
            myUid = myUid,
            socialSnapshot = socialSnapshot,
            socialViewModel = socialViewModel,
            collabSnapshot = collabSnapshot,
            mySettings = mySettings,
            actionBusy = actionBusy,
            loadSpotlightTrack = socialViewModel::loadSpotlightTrack,
            loadSpotlightFolder = socialViewModel::loadSpotlightFolder,
            onOpenStudioTrack = onOpenStudioTrack,
            onOpenFolderScreen = onOpenFolderScreen,
            onSendFriendRequest = { socialViewModel.sendFriendRequest(mySettings, artist) },
            onAcceptFriendRequest = { reqId -> socialViewModel.respondToFriendRequest(reqId, true) },
            onDeclineFriendRequest = { reqId -> socialViewModel.respondToFriendRequest(reqId, false) },
            onRemoveOrCancelFriend = { reqId, wasAccepted ->
                socialViewModel.removeFriendOrCancelRequest(reqId, wasAccepted)
            },
            onOpenMessageComposer = {
                inspectedArtist = null
                val existingConv = socialSnapshot.findDirectConversation(artist.userId)
                if (existingConv != null) {
                    activeConvId = existingConv.id
                } else {
                    messageTargetArtist = artist
                }
            },
            onDismiss = { inspectedArtist = null }
        )
    }

    messageTargetArtist?.let { target ->
        val isFriend = socialSnapshot.isAcceptedFriend(target.userId)
        MessageComposerDialog(
            target = target,
            isFriend = isFriend,
            busy = actionBusy,
            onSend = { text ->
                socialViewModel.sendMessageRequestOrStartChat(
                    mySettings = mySettings,
                    target = target,
                    messageText = text
                ) { convId ->
                    messageTargetArtist = null
                    activeConvId = convId
                }
            },
            onDismiss = { messageTargetArtist = null }
        )
    }

    pendingCloseConv?.let { targetConv ->
        val isGroup = targetConv.isGroupThread()
        val isAdmin = targetConv.adminUid == myUid
        val title = when {
            isGroup && isAdmin -> "Delete Group Chat?"
            isGroup -> "Leave Group Chat?"
            else -> "Close Direct Message?"
        }
        val msg = when {
            isGroup && isAdmin -> "This removes “${targetConv.titleForUser(myUid, socialSnapshot.profilesByUid)}” for all members."
            isGroup -> "You will leave “${targetConv.titleForUser(myUid, socialSnapshot.profilesByUid)}”."
            else -> "This removes the conversation with ${targetConv.otherDisplayName(myUid).ifBlank { "this user" }} from your Inbox."
        }
        val confirmLabel = when {
            isGroup && isAdmin -> "Delete Group"
            isGroup -> "Leave Group"
            else -> "Close DM"
        }
        ConfirmActionDialog(
            title = title,
            message = msg,
            confirmLabel = confirmLabel,
            isDestructive = true,
            onConfirm = {
                val id = targetConv.id
                pendingCloseConv = null
                activeGroupMembersConvId = null
                if (isGroup) {
                    socialViewModel.leaveGroupChat(targetConv) {
                        if (activeConvId == id) activeConvId = null
                    }
                } else {
                    socialViewModel.closeConversation(id) {
                        if (activeConvId == id) activeConvId = null
                    }
                }
            },
            onDismiss = { pendingCloseConv = null }
        )
    }

    pendingRemoveFriend?.let { (friend, friendTitle) ->
        ConfirmActionDialog(
            title = "Remove $friendTitle?",
            message = "They will be removed from your friends list. You can send a friend request again later.",
            confirmLabel = "Remove",
            isDestructive = true,
            onConfirm = {
                pendingRemoveFriend = null
                socialViewModel.removeFriendOrCancelRequest(friend.id, wasAccepted = true)
            },
            onDismiss = { pendingRemoveFriend = null }
        )
    }

    pendingCancelRequest?.let { (req, targetTitle) ->
        ConfirmActionDialog(
            title = "Cancel Friend Request?",
            message = "Your pending friend request to $targetTitle will be withdrawn.",
            confirmLabel = "Cancel Request",
            isDestructive = true,
            onConfirm = {
                pendingCancelRequest = null
                socialViewModel.removeFriendOrCancelRequest(req.id, wasAccepted = false)
            },
            onDismiss = { pendingCancelRequest = null }
        )
    }

    val acceptedFriends = remember(socialSnapshot, myUid) { socialSnapshot.acceptedFriends(myUid) }

    if (showCreateGroupDialog) {
        CreateGroupChatDialog(
            myUid = myUid,
            acceptedFriends = acceptedFriends,
            socialSnapshot = socialSnapshot,
            busy = actionBusy,
            encodeGroupIconBitmap = encodeGroupIconBitmap,
            onCreate = { groupName, selectedFriends, initialMsg, groupIconData ->
                socialViewModel.createGroupChat(
                    mySettings = mySettings,
                    groupName = groupName,
                    selectedFriends = selectedFriends,
                    initialMessage = initialMsg,
                    groupIconData = groupIconData
                ) { convId ->
                    showCreateGroupDialog = false
                    selectedTab = "messages"
                    activeConvId = convId
                }
            },
            onDismiss = { showCreateGroupDialog = false }
        )
    }

    groupMembersConversation?.let { grpConv ->
        GroupMembersDialog(
            myUid = myUid,
            conversation = grpConv,
            acceptedFriends = acceptedFriends,
            socialSnapshot = socialSnapshot,
            busy = actionBusy,
            encodeGroupIconBitmap = encodeGroupIconBitmap,
            onUpdateGroupIcon = { iconData -> socialViewModel.updateGroupIcon(grpConv, iconData) },
            onRenameGroup = { newName -> socialViewModel.renameGroupChat(grpConv, newName) },
            onAddFriends = { friendsToAdd -> socialViewModel.addFriendsToGroupChat(grpConv, friendsToAdd) },
            onRemoveMember = { uid -> socialViewModel.removeMemberFromGroupChat(grpConv, uid) },
            onLeaveGroup = { pendingCloseConv = grpConv },
            onInspectProfile = { profile ->
                activeGroupMembersConvId = null
                inspectedArtist = profile
            },
            onDismiss = { activeGroupMembersConvId = null }
        )
    }

    if (activeConversation != null) {
        BackHandler { activeConvId = null }
        ImeClosingBackHandler()
        ChatThreadView(
            myUid = myUid,
            mySettings = mySettings,
            conversation = activeConversation,
            socialSnapshot = socialSnapshot,
            socialViewModel = socialViewModel,
            onInspectProfile = { inspectedArtist = it },
            onOpenGroupMembers = { activeGroupMembersConvId = activeConversation.id },
            onCloseDm = { pendingCloseConv = activeConversation },
            onBack = { activeConvId = null }
        )
        return
    }

    ImeClosingBackHandler()

    val studioTheme = LocalStudioTheme.current
    val incomingCollabInvites = remember(collabSnapshot, myUid) { collabSnapshot.pendingIncomingInvites(myUid) }
    val incomingFriends = remember(socialSnapshot, myUid) { socialSnapshot.incomingFriendRequests(myUid) }
    val outgoingFriends = remember(socialSnapshot, myUid) { socialSnapshot.outgoingFriendRequests(myUid) }
    val incomingMsgRequests = remember(socialSnapshot, myUid) { socialSnapshot.incomingMessageRequests(myUid) }
    val activeConversations = remember(socialSnapshot, myUid) { socialSnapshot.activeAndOutgoingConversations(myUid) }
    val mentionAlerts = remember(socialSnapshot.mentionAlerts) { socialSnapshot.mentionAlerts }
    val unreadMentions = remember(mentionAlerts) { mentionAlerts.count { !it.read } }
    val requestsTotal = incomingCollabInvites.size + incomingFriends.size + incomingMsgRequests.size

    fun openNotificationAlert(alert: MentionAlertItem) {
        when (alert.type()) {
            MentionSourceType.DM,
            MentionSourceType.GROUP_CHAT -> {
                selectedTab = "messages"
                activeConvId = alert.sourceId
            }
            MentionSourceType.FRIEND_REQUEST,
            MentionSourceType.COLLAB_INVITE -> {
                selectedTab = "requests"
                activeConvId = null
            }
            MentionSourceType.FRIEND_ACCEPTED -> {
                selectedTab = "friends"
                activeConvId = null
            }
            MentionSourceType.COLLAB_COMMENT,
            MentionSourceType.COLLAB_CHAT,
            MentionSourceType.COLLAB_ACCEPTED -> {
                val proj = collabSnapshot.collabProjects.firstOrNull { it.id == alert.sourceId }
                val ownerToOpen = proj?.ownerId?.ifBlank { alert.secondaryId } ?: alert.secondaryId
                if (proj?.scopeType == CollabScopeType.TRACK ||
                    (proj == null && alert.sourceId.contains("_trk_"))
                ) {
                    val trackToOpen = proj?.trackId?.ifBlank { alert.tertiaryId } ?: alert.tertiaryId
                    if (ownerToOpen.isNotBlank() && trackToOpen.isNotBlank()) {
                        onOpenStudioTrack(ownerToOpen, trackToOpen)
                    }
                } else {
                    val folderToOpen = proj?.folderId?.ifBlank { alert.tertiaryId } ?: alert.tertiaryId
                    if (ownerToOpen.isNotBlank() && folderToOpen.isNotBlank()) {
                        onOpenFolderScreen(ownerToOpen, folderToOpen)
                    } else if (ownerToOpen.isNotBlank() && alert.tertiaryId.isNotBlank()) {
                        onOpenStudioTrack(ownerToOpen, alert.tertiaryId)
                    }
                }
            }
        }
    }

    if (showNotificationsSheet) {
        NotificationsBottomSheet(
            alerts = mentionAlerts,
            onMarkRead = { socialViewModel.markMentionAlertRead(it) },
            onMarkAllRead = { socialViewModel.markAllMentionAlertsRead() },
            onDelete = { socialViewModel.dismissMentionAlert(it) },
            onClearAll = { socialViewModel.clearAllMentionAlerts() },
            onOpenAlert = { openNotificationAlert(it) },
            onDismiss = { showNotificationsSheet = false }
        )
    }

    val scope = rememberCoroutineScope()

    Box(
        modifier = Modifier
            .fillMaxSize()
            .windowInsetsPadding(WindowInsets.safeDrawing),
        contentAlignment = Alignment.TopCenter
    ) {
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 720.dp),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 72.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item(key = "topbar") {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Surface(
                        onClick = onBackToHub,
                        shape = RoundedCornerShape(999.dp),
                        color = studioTheme.cardColor,
                        border = BorderStroke(1.dp, studioTheme.softCardBorder),
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("inbox_back_button")
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            AccentGradientIcon(
                                imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp)
                            )
                            AccentGradientText(
                                text = stringResource(R.string.hub_label),
                                style = MaterialTheme.typography.labelLarge
                            )
                        }
                    }

                    Row(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        NotificationBellButton(
                            unreadCount = unreadMentions,
                            onClick = { showNotificationsSheet = true },
                            testTag = "inbox_notifications_bell_button"
                        )
                        BubblyIconButton(
                            icon = Icons.Rounded.GroupAdd,
                            contentDescription = "New Friend Group Chat",
                            onClick = { showCreateGroupDialog = true },
                            highlighted = true,
                            testTagName = "inbox_topbar_new_group_button"
                        )
                        BubblyIconButton(
                            icon = Icons.Rounded.PersonSearch,
                            contentDescription = stringResource(R.string.search_artists_title),
                            onClick = onOpenSearchArtists,
                            testTagName = "inbox_to_search_button"
                        )
                    }
                }
            }

            item(key = "header") {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        text = stringResource(R.string.inbox_title),
                        style = MaterialTheme.typography.headlineMedium
                    )
                    SegmentedRow(
                        options = listOf(
                            "requests" to if (requestsTotal > 0) "Requests ($requestsTotal)" else "Requests",
                            "messages" to "Messages (${activeConversations.size})",
                            "friends" to "Friends (${acceptedFriends.size})"
                        ),
                        selectedKey = selectedTab,
                        onSelect = { selectedTab = it },
                        modifier = Modifier.testTag("inbox_tabs")
                    )
                }
            }

            when (selectedTab) {
                "requests" -> {
                    if (incomingCollabInvites.isEmpty() && incomingFriends.isEmpty() && incomingMsgRequests.isEmpty() && outgoingFriends.isEmpty()) {
                        item(key = "empty_requests") {
                            EmptyInboxCard(
                                title = "No pending requests",
                                subtitle = "Collab invites, friend requests, and message requests appear here. Tap the bell above for all notifications.",
                                onFindArtists = onOpenSearchArtists
                            )
                        }
                    } else {

                        if (incomingCollabInvites.isNotEmpty()) {
                            item(key = "hdr_collab_invites") {
                                SectionLabel("Collaboration Invites (${incomingCollabInvites.size})")
                            }
                            items(incomingCollabInvites, key = { "ci_${it.id}" }) { invite ->
                                val inviter = socialSnapshot.resolveProfile(
                                    invite.fromUserId,
                                    invite.fromDisplayName,
                                    invite.fromUsername
                                )
                                IncomingCollabInviteCard(
                                    invite = invite,
                                    inviterName = inviter.effectiveTitle(),
                                    inviterUsername = inviter.username,
                                    avatarData = inviter.avatarData,
                                    onInspectProfile = { inspectedArtist = inviter },
                                    onAccept = { collabViewModel?.respondToInvite(invite, accept = true) },
                                    onDecline = { collabViewModel?.respondToInvite(invite, accept = false) }
                                )
                            }
                        }

                        if (incomingFriends.isNotEmpty()) {
                            item(key = "hdr_friend_reqs") {
                                SectionLabel("Friend Requests (${incomingFriends.size})")
                            }
                            items(incomingFriends, key = { "fr_${it.id}" }) { req ->
                                val otherProfile = socialSnapshot.resolveProfile(
                                    req.otherUserId(myUid),
                                    req.otherDisplayName(myUid),
                                    req.otherUsername(myUid)
                                )
                                IncomingFriendRequestCard(
                                    name = otherProfile.effectiveTitle(),
                                    handle = otherProfile.username,
                                    avatarData = otherProfile.avatarData,
                                    onInspectProfile = { inspectedArtist = otherProfile },
                                    onAccept = { socialViewModel.respondToFriendRequest(req.id, true) },
                                    onDecline = { socialViewModel.respondToFriendRequest(req.id, false) }
                                )
                            }
                        }

                        if (incomingMsgRequests.isNotEmpty()) {
                            item(key = "hdr_msg_reqs") {
                                SectionLabel("Message Requests (${incomingMsgRequests.size})")
                            }
                            items(incomingMsgRequests, key = { "mr_${it.id}" }) { conv ->
                                val otherProfile = socialSnapshot.resolveProfile(
                                    conv.otherUserId(myUid),
                                    conv.otherDisplayName(myUid),
                                    conv.otherUsername(myUid)
                                )
                                IncomingMessageRequestCard(
                                    conv = conv,
                                    name = otherProfile.effectiveTitle(),
                                    handle = otherProfile.username,
                                    avatarData = otherProfile.avatarData,
                                    onInspectProfile = { inspectedArtist = otherProfile },
                                    onOpen = { activeConvId = conv.id },
                                    onAccept = {
                                        socialViewModel.respondToMessageRequest(conv.id, true)
                                        activeConvId = conv.id
                                    },
                                    onDecline = { socialViewModel.respondToMessageRequest(conv.id, false) }
                                )
                            }
                        }

                        if (outgoingFriends.isNotEmpty()) {
                            item(key = "hdr_outgoing_reqs") {
                                SectionLabel("Sent Friend Requests (${outgoingFriends.size})")
                            }
                            items(outgoingFriends, key = { "out_${it.id}" }) { req ->
                                val otherProfile = socialSnapshot.resolveProfile(
                                    req.otherUserId(myUid),
                                    req.otherDisplayName(myUid),
                                    req.otherUsername(myUid)
                                )
                                OutgoingFriendRequestCard(
                                    name = otherProfile.effectiveTitle(),
                                    handle = otherProfile.username,
                                    avatarData = otherProfile.avatarData,
                                    onInspectProfile = {
                                        if (otherProfile.displayName != DELETED_ACCOUNT_NAME && otherProfile.userId.isNotBlank()) {
                                            inspectedArtist = otherProfile
                                        }
                                    },
                                    onCancel = {
                                        pendingCancelRequest = req to otherProfile.effectiveTitle()
                                    }
                                )
                            }
                        }
                    }
                }

                "messages" -> {
                    item(key = "messages_group_action") {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            SectionLabel("Direct & Group Chats")
                            AccentFilledButton(
                                onClick = { showCreateGroupDialog = true },
                                contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp),
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .testTag("new_group_chat_button")
                            ) {
                                Icon(Icons.Rounded.GroupAdd, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("New Group", style = MaterialTheme.typography.labelLarge)
                            }
                        }
                    }
                    if (activeConversations.isEmpty()) {
                        item(key = "empty_messages") {
                            EmptyInboxCard(
                                title = "No conversations yet",
                                subtitle = "Start a friend group chat (up to 10 people) or search for an artist by @username.",
                                onFindArtists = onOpenSearchArtists
                            )
                        }
                    } else {
                        items(activeConversations, key = { "conv_${it.id}" }) { conv ->
                            if (conv.isGroupThread()) {
                                val groupTitle = conv.titleForUser(myUid, socialSnapshot.profilesByUid)
                                ConversationRowCard(
                                    conv = conv,
                                    myUid = myUid,
                                    name = groupTitle,
                                    handle = "${conv.participantUids.size}/$MAX_GROUP_PARTICIPANTS members",
                                    avatarData = conv.groupIconData,
                                    isGroup = true,
                                    onInspectProfile = { activeGroupMembersConvId = conv.id },
                                    onCloseDm = { pendingCloseConv = conv },
                                    onClick = { activeConvId = conv.id }
                                )
                            } else {
                                val otherProfile = socialSnapshot.resolveProfile(
                                    conv.otherUserId(myUid),
                                    conv.otherDisplayName(myUid),
                                    conv.otherUsername(myUid)
                                )
                                val isDeleted = otherProfile.displayName == DELETED_ACCOUNT_NAME ||
                                    otherProfile.userId.isBlank()
                                ConversationRowCard(
                                    conv = conv,
                                    myUid = myUid,
                                    name = otherProfile.effectiveTitle(),
                                    handle = otherProfile.username,
                                    avatarData = otherProfile.avatarData,
                                    isGroup = false,
                                    onInspectProfile = {
                                        if (!isDeleted) inspectedArtist = otherProfile
                                    },
                                    onCloseDm = { pendingCloseConv = conv },
                                    onClick = { activeConvId = conv.id }
                                )
                            }
                        }
                    }
                }

                "friends" -> {
                    item(key = "friends_group_header") {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            SectionLabel("Friends (${acceptedFriends.size})")
                            AccentFilledButton(
                                onClick = { showCreateGroupDialog = true },
                                contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp),
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .testTag("friends_new_group_chat_button")
                            ) {
                                Icon(Icons.Rounded.GroupAdd, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("Group Chat (max 10)", style = MaterialTheme.typography.labelLarge)
                            }
                        }
                    }
                    if (acceptedFriends.isEmpty()) {
                        item(key = "empty_friends") {
                            EmptyInboxCard(
                                title = "No friends added yet",
                                subtitle = "Find collaborators by @username and send a friend request.",
                                onFindArtists = onOpenSearchArtists
                            )
                        }
                    } else {
                        items(acceptedFriends, key = { "friend_${it.id}" }) { friend ->
                            val otherUid = friend.otherUserId(myUid)
                            val otherProfile = socialSnapshot.resolveProfile(
                                otherUid,
                                friend.otherDisplayName(myUid),
                                friend.otherUsername(myUid)
                            )
                            val isDeleted = otherProfile.displayName == DELETED_ACCOUNT_NAME ||
                                otherProfile.userId.isBlank()
                            FriendRowCard(
                                name = otherProfile.effectiveTitle(),
                                handle = otherProfile.username,
                                avatarData = otherProfile.avatarData,
                                isDeletedAccount = isDeleted,
                                onInspectProfile = {
                                    if (!isDeleted) inspectedArtist = otherProfile
                                },
                                onMessage = {
                                    val existing = socialSnapshot.findDirectConversation(otherUid)
                                    if (existing != null) {
                                        activeConvId = existing.id
                                    } else {
                                        scope.launch {
                                            val targetProfile = socialViewModel.loadPublicProfile(otherUid)
                                                ?: otherProfile
                                            messageTargetArtist = targetProfile
                                        }
                                    }
                                },
                                onUnfriend = {
                                    pendingRemoveFriend = friend to otherProfile.effectiveTitle()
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
private fun SectionLabel(text: String) {
    val studioTheme = LocalStudioTheme.current
    Text(
        text = text,
        style = MaterialTheme.typography.titleMedium,
        color = studioTheme.mutedColor,
        modifier = Modifier.padding(top = 4.dp)
    )
}

@Composable
private fun EmptyInboxCard(
    title: String,
    subtitle: String,
    onFindArtists: () -> Unit
) {
    val studioTheme = LocalStudioTheme.current
    Surface(
        shape = RoundedCornerShape(24.dp),
        color = studioTheme.cardColor.copy(alpha = 0.8f),
        border = BorderStroke(1.dp, studioTheme.softCardBorder),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Text(title, style = MaterialTheme.typography.titleMedium)
            Text(subtitle, style = MaterialTheme.typography.bodyMedium, color = studioTheme.mutedColor)
            AccentFilledButton(onClick = onFindArtists) {
                Icon(Icons.Rounded.PersonSearch, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(modifier = Modifier.width(6.dp))
                Text("Find Artists")
            }
        }
    }
}

@Composable
private fun IncomingCollabInviteCard(
    invite: CollabInviteItem,
    inviterName: String,
    inviterUsername: String,
    avatarData: String = "",
    onInspectProfile: () -> Unit = {},
    onAccept: () -> Unit,
    onDecline: () -> Unit
) {
    val studioTheme = LocalStudioTheme.current
    val role = invite.collabRole()
    val scopeLabel = if (invite.scopeType == CollabScopeType.FOLDER) "Folder" else "Track"

    Surface(
        shape = RoundedCornerShape(22.dp),
        color = studioTheme.cardColor,
        border = BorderStroke(1.dp, role.badgeColor.copy(alpha = 0.55f)),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("collab_invite_card_${invite.id}")
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                ArtistAvatar(
                    avatarFile = null,
                    displayName = inviterName,
                    size = 46.dp,
                    avatarData = avatarData,
                    onClick = onInspectProfile
                )
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = invite.projectTitle.ifBlank { "Untitled $scopeLabel" },
                        style = MaterialTheme.typography.titleMedium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = "$scopeLabel invite from ${inviterName}${if (inviterUsername.isNotBlank()) " (@$inviterUsername)" else ""}",
                        style = MaterialTheme.typography.bodyMedium,
                        color = studioTheme.mutedColor,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                CollabRolePill(role = role)
            }
            Text(
                text = role.description,
                style = MaterialTheme.typography.labelMedium,
                color = studioTheme.mutedColor
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedButton(
                    onClick = onDecline,
                    shape = RoundedCornerShape(999.dp),
                    modifier = Modifier
                        .weight(1f)
                        .testTag("decline_collab_invite_${invite.id}")
                ) {
                    Icon(Icons.Rounded.Close, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("Decline")
                }
                AccentFilledButton(
                    onClick = onAccept,
                    modifier = Modifier
                        .weight(1f)
                        .testTag("accept_collab_invite_${invite.id}")
                ) {
                    Icon(Icons.Rounded.Check, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("Join")
                }
            }
        }
    }
}

@Composable
private fun IncomingFriendRequestCard(
    name: String,
    handle: String,
    avatarData: String = "",
    onInspectProfile: () -> Unit = {},
    onAccept: () -> Unit,
    onDecline: () -> Unit
) {
    val studioTheme = LocalStudioTheme.current

    Surface(
        shape = RoundedCornerShape(22.dp),
        color = studioTheme.cardColor,
        border = BorderStroke(1.dp, studioTheme.softCardBorder),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                ArtistAvatar(
                    avatarFile = null,
                    displayName = name,
                    size = 46.dp,
                    avatarData = avatarData,
                    onClick = onInspectProfile
                )
                Column(modifier = Modifier.weight(1f)) {
                    Text(name, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    if (handle.isNotBlank()) {
                        Text("@$handle wants to be friends", style = MaterialTheme.typography.bodyMedium, color = studioTheme.mutedColor)
                    }
                }
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedButton(
                    onClick = onDecline,
                    shape = RoundedCornerShape(999.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(Icons.Rounded.Close, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("Decline")
                }
                AccentFilledButton(
                    onClick = onAccept,
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(Icons.Rounded.Check, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("Accept")
                }
            }
        }
    }
}

@Composable
private fun OutgoingFriendRequestCard(
    name: String,
    handle: String,
    avatarData: String = "",
    onInspectProfile: () -> Unit = {},
    onCancel: () -> Unit
) {
    val studioTheme = LocalStudioTheme.current

    Surface(
        shape = RoundedCornerShape(22.dp),
        color = studioTheme.cardColor,
        border = BorderStroke(1.dp, studioTheme.softCardBorder),
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier.padding(14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            ArtistAvatar(
                avatarFile = null,
                displayName = name,
                size = 44.dp,
                avatarData = avatarData,
                onClick = onInspectProfile
            )
            Column(modifier = Modifier.weight(1f)) {
                Text(name, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(
                    text = if (handle.isNotBlank()) "@$handle · Pending" else "Pending",
                    style = MaterialTheme.typography.bodyMedium,
                    color = studioTheme.mutedColor
                )
            }
            OutlinedButton(
                onClick = onCancel,
                shape = RoundedCornerShape(999.dp)
            ) {
                Text("Cancel")
            }
        }
    }
}

@Composable
private fun IncomingMessageRequestCard(
    conv: ConversationItem,
    name: String,
    handle: String,
    avatarData: String = "",
    onInspectProfile: () -> Unit = {},
    onOpen: () -> Unit,
    onAccept: () -> Unit,
    onDecline: () -> Unit
) {
    val studioTheme = LocalStudioTheme.current

    Surface(
        onClick = onOpen,
        shape = RoundedCornerShape(22.dp),
        color = studioTheme.cardColor,
        border = BorderStroke(1.dp, studioTheme.primaryColor.copy(alpha = 0.4f)),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                ArtistAvatar(
                    avatarFile = null,
                    displayName = name,
                    size = 46.dp,
                    avatarData = avatarData,
                    onClick = onInspectProfile
                )
                Column(modifier = Modifier.weight(1f)) {
                    Text(name, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    if (handle.isNotBlank()) {
                        AccentGradientText("@$handle sent a message request", style = MaterialTheme.typography.labelMedium)
                    }
                }
            }
            if (conv.lastMessageText.isNotBlank()) {
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = studioTheme.bgColor,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = "“${conv.lastMessageText}”",
                        style = MaterialTheme.typography.bodyMedium,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.padding(12.dp)
                    )
                }
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedButton(
                    onClick = onDecline,
                    shape = RoundedCornerShape(999.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Text("Decline")
                }
                AccentFilledButton(
                    onClick = onAccept,
                    modifier = Modifier.weight(1f)
                ) {
                    Text("Accept & Reply")
                }
            }
        }
    }
}

@Composable
private fun ConversationRowCard(
    conv: ConversationItem,
    myUid: String,
    name: String,
    handle: String,
    avatarData: String = "",
    isGroup: Boolean = false,
    onInspectProfile: () -> Unit = {},
    onCloseDm: () -> Unit = {},
    onClick: () -> Unit
) {
    val studioTheme = LocalStudioTheme.current
    val isUnread = conv.isUnreadFor(myUid)
    val isPending = conv.status() == RequestStatus.PENDING

    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(22.dp),
        color = studioTheme.cardColor,
        border = BorderStroke(
            1.dp,
            if (isUnread) studioTheme.primaryColor.copy(alpha = 0.6f) else studioTheme.softCardBorder
        ),
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            if (isGroup) {
                GroupChatAvatar(
                    groupIconData = avatarData,
                    groupName = name,
                    size = 48.dp,
                    onClick = onInspectProfile
                )
            } else {
                ArtistAvatar(
                    avatarFile = null,
                    displayName = name,
                    size = 48.dp,
                    avatarData = avatarData,
                    onClick = onInspectProfile
                )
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
                        text = name,
                        style = MaterialTheme.typography.titleMedium.copy(
                            fontWeight = if (isUnread) FontWeight.Bold else FontWeight.SemiBold
                        ),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false)
                    )
                    if (handle.isNotBlank()) {
                        if (isGroup) {
                            Text(
                                text = handle,
                                style = MaterialTheme.typography.labelMedium,
                                color = studioTheme.mutedColor,
                                maxLines = 1
                            )
                        } else {
                            AccentGradientText(
                                text = "@$handle",
                                style = MaterialTheme.typography.labelMedium,
                                maxLines = 1
                            )
                        }
                    }
                }
                Text(
                    text = if (isPending) "Request pending · ${conv.lastMessageText}" else conv.lastMessageText,
                    style = MaterialTheme.typography.bodyMedium,
                    color = if (isUnread) MaterialTheme.colorScheme.onSurface else studioTheme.mutedColor,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Column(
                horizontalAlignment = Alignment.End,
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text(
                        text = formatTimestampDate(conv.updatedAt ?: conv.createdAt),
                        style = MaterialTheme.typography.labelSmall,
                        color = studioTheme.mutedColor
                    )
                    if (isUnread) {
                        Box(
                            modifier = Modifier
                                .size(9.dp)
                                .clip(CircleShape)
                                .background(studioTheme.accentBrush)
                        )
                    }
                }
                IconButton(
                    onClick = onCloseDm,
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .testTag("close_dm_${conv.id}")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Close,
                        contentDescription = when {
                            !isGroup -> "Close DM"
                            conv.adminUid == myUid -> "Delete Group"
                            else -> "Leave Group"
                        },
                        tint = studioTheme.mutedColor,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }
        }
    }
}

@Composable
private fun FriendRowCard(
    name: String,
    handle: String,
    avatarData: String = "",
    isDeletedAccount: Boolean = false,
    onInspectProfile: () -> Unit = {},
    onMessage: () -> Unit,
    onUnfriend: () -> Unit
) {
    val studioTheme = LocalStudioTheme.current

    Surface(
        shape = RoundedCornerShape(22.dp),
        color = studioTheme.cardColor,
        border = BorderStroke(1.dp, studioTheme.softCardBorder),
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            ArtistAvatar(
                avatarFile = null,
                displayName = name,
                size = 46.dp,
                avatarData = avatarData,
                onClick = if (isDeletedAccount) null else onInspectProfile
            )
            Column(modifier = Modifier.weight(1f)) {
                Text(name, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                if (handle.isNotBlank() && !isDeletedAccount) {
                    AccentGradientText("@$handle", style = MaterialTheme.typography.bodyMedium)
                }
            }
            if (!isDeletedAccount) {
                AccentFilledButton(
                    onClick = onMessage,
                    contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp)
                ) {
                    Icon(Icons.Rounded.Mail, contentDescription = null, modifier = Modifier.size(15.dp))
                    Spacer(modifier = Modifier.width(5.dp))
                    Text("Chat")
                }
            }
            OutlinedButton(
                onClick = onUnfriend,
                shape = RoundedCornerShape(999.dp),
                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp)
            ) {
                Text("Remove")
            }
        }
    }
}

@Composable
private fun ChatThreadView(
    myUid: String,
    mySettings: UserSettings,
    conversation: ConversationItem,
    socialSnapshot: SocialSnapshot,
    socialViewModel: SocialViewModel,
    onInspectProfile: (PublicProfile) -> Unit = {},
    onOpenGroupMembers: () -> Unit = {},
    onCloseDm: () -> Unit = {},
    onBack: () -> Unit
) {
    val studioTheme = LocalStudioTheme.current
    val context = LocalContext.current
    val messages by socialViewModel.observeMessages(conversation.id)
        .collectAsStateWithLifecycle(initialValue = emptyList())
    val listState = rememberLazyListState()
    val coroutineScope = rememberCoroutineScope()
    var draft by remember(conversation.id) { mutableStateOf(TextFieldValue("")) }
    var pendingImageData by remember(conversation.id) { mutableStateOf("") }
    var encodingImage by remember(conversation.id) { mutableStateOf(false) }
    var fullscreenImageData by remember { mutableStateOf<String?>(null) }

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

    LaunchedEffect(conversation.id, conversation.unreadByUid, conversation.unreadByUids) {
        if (conversation.isUnreadFor(myUid)) {
            socialViewModel.markConversationRead(conversation)
        }
    }

    LaunchedEffect(messages.size) {
        if (messages.isNotEmpty()) {
            listState.animateScrollToItem(messages.lastIndex)
        }
    }

    val isGroup = conversation.isGroupThread()
    val otherProfile = socialSnapshot.resolveProfile(
        conversation.otherUserId(myUid),
        conversation.otherDisplayName(myUid),
        conversation.otherUsername(myUid)
    )
    val otherName = if (isGroup) {
        conversation.titleForUser(myUid, socialSnapshot.profilesByUid)
    } else {
        otherProfile.effectiveTitle()
    }
    val otherHandle = if (isGroup) "" else otherProfile.username
    val isPendingIncoming = !isGroup && conversation.status() == RequestStatus.PENDING && conversation.recipientId == myUid
    val isPendingOutgoing = !isGroup && conversation.status() == RequestStatus.PENDING && conversation.requesterId == myUid
    val canPin = isGroup || conversation.status() == RequestStatus.ACCEPTED
    var showPinnedSheet by remember(conversation.id) { mutableStateOf(false) }
    var editingMessage by remember { mutableStateOf<ChatMessageItem?>(null) }
    var deletingMessage by remember { mutableStateOf<ChatMessageItem?>(null) }
    val pinnedMessages = remember(messages, conversation.pinnedMessageId) {
        messages
            .filter { it.isEffectivelyPinned(conversation.pinnedMessageId) }
            .sortedByDescending { it.pinnedAtMs }
    }

    if (showPinnedSheet) {
        PinnedMessagesSheet(
            pinnedItems = pinnedMessages.map { msg ->
                val senderProfile = socialSnapshot.profilesByUid[msg.senderId]
                PinnedMessageUiItem(
                    id = msg.id,
                    senderName = senderProfile?.effectiveTitle()
                        ?: msg.senderName.ifBlank { conversation.memberDisplayName(msg.senderId) },
                    text = msg.text.ifBlank { if (msg.imageData.isNotBlank()) "Photo" else "" },
                    edited = msg.edited,
                    pinnedByName = msg.pinnedByName,
                    timestampLabel = msg.createdAt?.let { formatTimestampDate(it) }.orEmpty()
                )
            },
            canUnpin = canPin,
            onJumpToMessage = { targetId ->
                val idx = messages.indexOfFirst { it.id == targetId }
                if (idx >= 0) {
                    coroutineScope.launch { listState.animateScrollToItem(idx) }
                }
            },
            onUnpin = { targetId ->
                val target = messages.firstOrNull { it.id == targetId }
                socialViewModel.togglePinConversationMessage(
                    conversation = conversation,
                    message = target,
                    actorName = mySettings.effectiveTitle()
                )
            },
            onDismiss = { showPinnedSheet = false }
        )
    }

    editingMessage?.let { target ->
        EditMessageDialog(
            initialText = target.text,
            allowEmpty = target.imageData.isNotBlank(),
            onSave = { updated ->
                socialViewModel.editChatMessage(
                    conversation = conversation,
                    message = target,
                    newText = updated,
                    isLatestMessage = messages.lastOrNull()?.id == target.id
                ) {
                    editingMessage = null
                }
            },
            onDismiss = { editingMessage = null }
        )
    }

    deletingMessage?.let { target ->
        ConfirmActionDialog(
            title = "Delete message?",
            message = "This removes the message from this conversation.",
            confirmLabel = "Delete",
            isDestructive = true,
            onConfirm = {
                val wasLatest = messages.lastOrNull()?.id == target.id
                val prevLatest = messages.filterNot { it.id == target.id }.lastOrNull()
                deletingMessage = null
                socialViewModel.deleteChatMessage(
                    conversation = conversation,
                    message = target,
                    previousLatestMessage = prevLatest,
                    isLatestMessage = wasLatest
                )
            },
            onDismiss = { deletingMessage = null }
        )
    }

    val chatParticipantProfiles = remember(isGroup, conversation, socialSnapshot.profilesByUid, otherProfile, myUid) {
        val rawUids = if (isGroup) {
            conversation.participantUids
        } else {
            val dmOtherUid = conversation.otherUserId(myUid).ifBlank { otherProfile.userId }
            listOf(myUid, dmOtherUid).filter { it.isNotBlank() }.distinct()
        }
        rawUids.mapNotNull { uid ->
            val resolved = socialSnapshot.profilesByUid[uid]
            when {
                resolved != null && resolved.username.isNotBlank() -> resolved
                !isGroup && uid == otherProfile.userId && otherProfile.username.isNotBlank() -> otherProfile
                else -> {
                    val uname = conversation.memberUsername(uid, socialSnapshot.profilesByUid)
                    if (uname.isNotBlank()) {
                        PublicProfile(
                            userId = uid,
                            username = uname,
                            displayName = conversation.memberDisplayName(uid, socialSnapshot.profilesByUid)
                        )
                    } else null
                }
            }
        }.distinctBy { it.userId }
    }
    val mentionCandidates = remember(chatParticipantProfiles, myUid) {
        chatParticipantProfiles.filter { it.userId.isNotBlank() && it.userId != myUid }
    }
    val mentionSuggestions = rememberMentionSuggestions(
        draft = draft,
        candidates = mentionCandidates,
        excludeUid = myUid
    )
    val profilesByUsername = remember(chatParticipantProfiles) {
        chatParticipantProfiles
            .filter { it.username.isNotBlank() }
            .associateBy { it.username.trim().lowercase() }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .windowInsetsPadding(WindowInsets.safeDrawing)
            .imePadding(),
        contentAlignment = Alignment.TopCenter
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 720.dp)
                .padding(horizontal = 16.dp, vertical = 8.dp)
        ) {
            // Header
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Surface(
                    onClick = onBack,
                    shape = RoundedCornerShape(999.dp),
                    color = studioTheme.cardColor,
                    border = BorderStroke(1.dp, studioTheme.softCardBorder),
                    modifier = Modifier.minimumInteractiveComponentSize()
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        AccentGradientIcon(
                            imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                            contentDescription = "Back to Inbox",
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
                if (isGroup) {
                    GroupChatAvatar(
                        groupIconData = conversation.groupIconData,
                        groupName = otherName,
                        size = 40.dp,
                        onClick = onOpenGroupMembers
                    )
                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .clickable(onClick = onOpenGroupMembers)
                    ) {
                        Text(otherName, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text(
                            text = "${conversation.participantUids.size}/$MAX_GROUP_PARTICIPANTS members",
                            style = MaterialTheme.typography.labelMedium,
                            color = studioTheme.mutedColor
                        )
                    }
                    if (canPin || pinnedMessages.isNotEmpty()) {
                        PinnedMessagesHeaderButton(
                            count = pinnedMessages.size,
                            onClick = { showPinnedSheet = true },
                            testTag = "chat_pinned_messages_button"
                        )
                    }
                    OutlinedButton(
                        onClick = onOpenGroupMembers,
                        shape = RoundedCornerShape(999.dp),
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("chat_group_members_button")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Group,
                            contentDescription = "Group members",
                            modifier = Modifier.size(15.dp)
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(
                            "${conversation.participantUids.size}/$MAX_GROUP_PARTICIPANTS",
                            style = MaterialTheme.typography.labelMedium
                        )
                    }
                } else {
                    val isDeletedOther = otherProfile.displayName == DELETED_ACCOUNT_NAME ||
                        otherProfile.userId.isBlank()
                    ArtistAvatar(
                        avatarFile = null,
                        displayName = otherName,
                        size = 40.dp,
                        avatarData = otherProfile.avatarData,
                        onClick = if (isDeletedOther) null else ({ onInspectProfile(otherProfile) })
                    )
                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .then(
                                if (isDeletedOther) Modifier
                                else Modifier.clickable { onInspectProfile(otherProfile) }
                            )
                    ) {
                        Text(otherName, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        if (otherHandle.isNotBlank() && !isDeletedOther) {
                            AccentGradientText("@$otherHandle", style = MaterialTheme.typography.labelMedium)
                        }
                    }
                    if (canPin || pinnedMessages.isNotEmpty()) {
                        PinnedMessagesHeaderButton(
                            count = pinnedMessages.size,
                            onClick = { showPinnedSheet = true },
                            testTag = "chat_pinned_messages_button"
                        )
                    }
                    BubblyIconButton(
                        icon = Icons.Rounded.Close,
                        contentDescription = "Close DM",
                        onClick = onCloseDm,
                        testTagName = "chat_close_dm_button"
                    )
                }
            }

            if (isPendingIncoming) {
                Spacer(modifier = Modifier.height(10.dp))
                Surface(
                    shape = RoundedCornerShape(20.dp),
                    color = studioTheme.softTintColor,
                    border = BorderStroke(1.dp, studioTheme.primaryColor.copy(alpha = 0.4f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            text = "$otherName sent you a message request. Accept to reply?",
                            style = MaterialTheme.typography.bodyMedium
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedButton(
                                onClick = {
                                    socialViewModel.respondToMessageRequest(conversation.id, false)
                                    onBack()
                                },
                                shape = RoundedCornerShape(999.dp),
                                modifier = Modifier.weight(1f)
                            ) {
                                Text("Decline")
                            }
                            AccentFilledButton(
                                onClick = { socialViewModel.respondToMessageRequest(conversation.id, true) },
                                modifier = Modifier.weight(1f)
                            ) {
                                Text("Accept")
                            }
                        }
                    }
                }
            } else if (isPendingOutgoing) {
                Spacer(modifier = Modifier.height(8.dp))
                Surface(
                    shape = RoundedCornerShape(999.dp),
                    color = studioTheme.cardColor,
                    border = BorderStroke(1.dp, studioTheme.softCardBorder),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = "Waiting for $otherName to accept your message request",
                        style = MaterialTheme.typography.labelMedium,
                        color = studioTheme.mutedColor,
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp)
                    )
                }
            }

            // Messages list
            LazyColumn(
                state = listState,
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth(),
                contentPadding = PaddingValues(vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                items(messages, key = { it.id }) { msg ->
                    val senderProfile = socialSnapshot.profilesByUid[msg.senderId]
                        ?: PublicProfile(
                            userId = msg.senderId,
                            username = msg.senderUsername.ifBlank { conversation.memberUsername(msg.senderId) },
                            displayName = msg.senderName.ifBlank { conversation.memberDisplayName(msg.senderId) }
                        )
                    ChatBubbleRow(
                        msg = msg,
                        isMine = msg.senderId == myUid,
                        isGroupChat = isGroup,
                        isPinned = msg.isEffectivelyPinned(conversation.pinnedMessageId),
                        senderLabel = senderProfile.effectiveTitle(),
                        senderHandle = senderProfile.username,
                        profilesByUsername = profilesByUsername,
                        onInspectSender = {
                            if (senderProfile.userId.isNotBlank() && senderProfile.userId != myUid) {
                                onInspectProfile(senderProfile)
                            }
                        },
                        onMentionClick = { mentioned -> onInspectProfile(mentioned) },
                        onOpenImage = { img -> fullscreenImageData = img },
                        onTogglePin = if (canPin) {
                            {
                                socialViewModel.togglePinConversationMessage(
                                    conversation = conversation,
                                    message = msg,
                                    actorName = mySettings.effectiveTitle()
                                )
                            }
                        } else null,
                        onEdit = { editingMessage = msg },
                        onDelete = { deletingMessage = msg }
                    )
                }
            }

            // Composer
            if (!isPendingIncoming) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(bottom = 8.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    val isMentionQueryActive = MentionParser.detectActiveMentionQuery(
                        draft.text,
                        draft.selection.start
                    ) != null
                    MentionSuggestionStrip(
                        suggestions = mentionSuggestions,
                        headerLabel = if (isGroup) "Mention a member" else "Mention in this chat",
                        isMentionActive = isMentionQueryActive,
                        emptyHint = if (isGroup) {
                            "Only members of this group can be mentioned"
                        } else {
                            "You can only mention the person in this chat"
                        },
                        onSelect = { chosen ->
                            val (updated, cursor) = MentionParser.insertMention(
                                text = draft.text,
                                cursorPosition = draft.selection.start,
                                username = chosen.username
                            )
                            val capped = updated.take(1000)
                            draft = TextFieldValue(
                                text = capped,
                                selection = TextRange(cursor.coerceAtMost(capped.length))
                            )
                        }
                    )
                    AttachmentImagePreviewRow(
                        imageData = pendingImageData,
                        encoding = encodingImage,
                        onRemove = { pendingImageData = "" },
                        testTagPrefix = "chat_message_image"
                    )
                    val canSend = !encodingImage && (draft.text.trim().isNotEmpty() || pendingImageData.isNotBlank())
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
                            contentDescription = "Attach image to message",
                            testTag = "chat_attach_image_button"
                        )
                        OutlinedTextField(
                            value = draft,
                            onValueChange = { if (it.text.length <= 1000) draft = it },
                            placeholder = { Text("Write a message… Type @ to mention") },
                            maxLines = 4,
                            shape = RoundedCornerShape(999.dp),
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedContainerColor = studioTheme.cardColor,
                                unfocusedContainerColor = studioTheme.cardColor,
                                focusedBorderColor = studioTheme.primaryColor,
                                unfocusedBorderColor = studioTheme.softCardBorder
                            ),
                            modifier = Modifier
                                .weight(1f)
                                .testTag("chat_message_input")
                        )
                        Surface(
                            enabled = canSend,
                            onClick = {
                                val clean = draft.text.trim()
                                val img = pendingImageData
                                if (!encodingImage && (clean.isNotEmpty() || img.isNotBlank())) {
                                    socialViewModel.sendChatMessage(
                                        conversation = conversation,
                                        text = clean,
                                        mySettings = mySettings,
                                        imageData = img
                                    ) {
                                        draft = TextFieldValue("")
                                        pendingImageData = ""
                                    }
                                }
                            },
                            shape = CircleShape,
                            color = if (canSend) Color.Transparent else studioTheme.borderColor,
                            modifier = Modifier
                                .size(48.dp)
                                .clip(CircleShape)
                                .then(
                                    if (canSend) Modifier.background(studioTheme.accentBrush)
                                    else Modifier
                                )
                                .minimumInteractiveComponentSize()
                                .testTag("chat_send_button")
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    imageVector = Icons.AutoMirrored.Rounded.Send,
                                    contentDescription = "Send message",
                                    tint = if (canSend) studioTheme.onAccent else studioTheme.mutedColor,
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ChatBubbleRow(
    msg: ChatMessageItem,
    isMine: Boolean,
    isGroupChat: Boolean = false,
    isPinned: Boolean = false,
    senderLabel: String = "",
    senderHandle: String = "",
    profilesByUsername: Map<String, PublicProfile> = emptyMap(),
    onInspectSender: () -> Unit = {},
    onMentionClick: (PublicProfile) -> Unit = {},
    onOpenImage: (String) -> Unit = {},
    onTogglePin: (() -> Unit)? = null,
    onEdit: () -> Unit = {},
    onDelete: () -> Unit = {}
) {
    val studioTheme = LocalStudioTheme.current
    Column(
        modifier = Modifier.fillMaxWidth(),
        horizontalAlignment = if (isMine) Alignment.End else Alignment.Start
    ) {
        if (!isMine && isGroupChat && senderLabel.isNotBlank()) {
            val attribution = if (senderHandle.isNotBlank()) "$senderLabel (@$senderHandle)" else senderLabel
            Text(
                text = attribution,
                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                color = studioTheme.mutedColor,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier
                    .padding(start = 6.dp, bottom = 2.dp)
                    .clickable(onClick = onInspectSender)
            )
        }
        if (isPinned) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(3.dp),
                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
            ) {
                Icon(
                    imageVector = Icons.Rounded.PushPin,
                    contentDescription = null,
                    tint = studioTheme.primaryColor,
                    modifier = Modifier.size(11.dp)
                )
                Text(
                    text = "Pinned",
                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                    color = studioTheme.primaryColor
                )
            }
        }
        val bubbleShape = if (isMine) {
            RoundedCornerShape(topStart = 20.dp, topEnd = 20.dp, bottomStart = 20.dp, bottomEnd = 6.dp)
        } else {
            RoundedCornerShape(topStart = 20.dp, topEnd = 20.dp, bottomStart = 6.dp, bottomEnd = 20.dp)
        }
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            if (isMine) {
                ChatMessageOverflowButton(
                    isMine = true,
                    canPin = onTogglePin != null,
                    isPinned = isPinned,
                    testTag = "chat_msg_menu_${msg.id}",
                    onTogglePin = { onTogglePin?.invoke() },
                    onEdit = onEdit,
                    onDelete = onDelete
                )
            }
            val hasImage = msg.imageData.isNotBlank()
            val hasText = msg.text.isNotBlank()
            Box(
                modifier = Modifier
                    .widthIn(max = 264.dp)
                    .clip(bubbleShape)
                    .then(
                        if (isMine) {
                            Modifier.background(studioTheme.accentBrush)
                        } else {
                            Modifier.background(studioTheme.cardColor)
                        }
                    )
                    .padding(
                        horizontal = if (hasImage && !hasText) 6.dp else if (hasImage) 8.dp else 14.dp,
                        vertical = if (hasImage && !hasText) 6.dp else if (hasImage) 8.dp else 10.dp
                    )
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    if (hasImage) {
                        AttachmentImageCard(
                            imageData = msg.imageData,
                            contentDescription = "Message photo",
                            onClick = { onOpenImage(msg.imageData) },
                            maxWidth = 236.dp,
                            cornerRadius = 14.dp,
                            borderColor = if (isMine) studioTheme.onAccent.copy(alpha = 0.2f) else null
                        )
                    }
                    if (hasText) {
                        MentionText(
                            text = msg.text,
                            profilesByUsername = profilesByUsername,
                            onMentionClick = onMentionClick,
                            style = MaterialTheme.typography.bodyLarge,
                            color = if (isMine) studioTheme.onAccent else MaterialTheme.colorScheme.onSurface,
                            mentionColor = if (isMine) studioTheme.onAccent else studioTheme.primaryColor,
                            highlightUnresolved = false,
                            modifier = if (hasImage) Modifier.padding(horizontal = 4.dp) else Modifier
                        )
                    }
                }
            }
            if (!isMine) {
                ChatMessageOverflowButton(
                    isMine = false,
                    canPin = onTogglePin != null,
                    isPinned = isPinned,
                    testTag = "chat_msg_menu_${msg.id}",
                    onTogglePin = { onTogglePin?.invoke() },
                    onEdit = onEdit,
                    onDelete = onDelete
                )
            }
        }
        if (msg.edited) {
            Text(
                text = "(edited)",
                style = MaterialTheme.typography.labelSmall,
                color = studioTheme.mutedColor,
                modifier = Modifier.padding(horizontal = 6.dp, vertical = 1.dp)
            )
        }
    }
}
