package com.example.ui.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.model.ArtistFollowItem
import com.example.data.model.ChatMessageItem
import com.example.data.model.ConversationItem
import com.example.data.model.FriendRequestItem
import com.example.data.model.MentionAlertItem
import com.example.data.model.PublicProfile
import com.example.data.model.PublicSpotlightFolder
import com.example.data.model.PublicSpotlightTrack
import com.example.data.model.RequestStatus
import com.example.data.model.UiState
import com.example.data.model.UserBlockItem
import com.example.data.model.UserSettings
import com.example.data.model.pairDocumentId
import com.example.data.repository.SocialRepository
import com.google.firebase.Timestamp
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onStart
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

data class SocialSnapshot(
    val friendRequests: List<FriendRequestItem> = emptyList(),
    val conversations: List<ConversationItem> = emptyList(),
    val profilesByUid: Map<String, PublicProfile> = emptyMap(),
    val follows: List<ArtistFollowItem> = emptyList(),
    val mentionAlerts: List<MentionAlertItem> = emptyList(),
    val blocks: List<UserBlockItem> = emptyList()
) {
    fun blockedUidSet(myUid: String = ""): Set<String> =
        blocks.flatMap { it.participantUids }
            .filter { myUid.isBlank() || it != myUid }
            .toSet()

    fun blockedByMeUidSet(myUid: String): Set<String> =
        blocks.asSequence().filter { it.blockerUid == myUid }.map { it.blockedUid }.toSet()

    fun myBlockedUsers(myUid: String): List<UserBlockItem> =
        blocks.filter { it.blockerUid == myUid }
            .sortedBy { it.effectiveTargetTitle().lowercase() }

    fun isBlockedByMe(myUid: String, otherUid: String): Boolean =
        myUid.isNotBlank() && otherUid.isNotBlank() &&
            blocks.any { it.blockerUid == myUid && it.blockedUid == otherUid }

    fun isBlockedPair(otherUid: String): Boolean =
        otherUid.isNotBlank() && blocks.any { otherUid in it.participantUids }

    fun isFollowing(myUid: String, targetUid: String): Boolean =
        myUid.isNotBlank() && targetUid.isNotBlank() && !isBlockedPair(targetUid) &&
            follows.any { it.followerUid == myUid && it.targetUid == targetUid }

    fun followedUids(myUid: String): Set<String> =
        follows.asSequence()
            .filter { it.followerUid == myUid && !isBlockedPair(it.targetUid) }
            .map { it.targetUid }
            .toSet()

    fun followersOf(targetUid: String): List<ArtistFollowItem> =
        follows.filter { it.targetUid == targetUid && !isBlockedPair(it.followerUid) }
            .sortedBy { it.followerDisplayName.ifBlank { it.followerUsername }.lowercase() }

    fun followingOf(followerUid: String): List<ArtistFollowItem> =
        follows.filter { it.followerUid == followerUid && !isBlockedPair(it.targetUid) }
            .sortedBy { it.targetDisplayName.ifBlank { it.targetUsername }.lowercase() }

    fun followerCount(targetUid: String): Int =
        follows.count { it.targetUid == targetUid && !isBlockedPair(it.followerUid) }

    fun followingCount(followerUid: String): Int =
        follows.count { it.followerUid == followerUid && !isBlockedPair(it.targetUid) }
    fun resolveProfile(
        uid: String,
        fallbackDisplayName: String = "",
        fallbackUsername: String = ""
    ): PublicProfile =
        profilesByUid[uid] ?: PublicProfile(
            userId = uid,
            username = fallbackUsername,
            displayName = fallbackDisplayName.ifBlank { fallbackUsername.ifBlank { "Artist" } }
        )
    fun incomingFriendRequests(myUid: String): List<FriendRequestItem> =
        friendRequests.filter {
            it.toUserId == myUid &&
                it.requestStatus() == RequestStatus.PENDING &&
                !isBlockedPair(it.fromUserId)
        }.sortedByDescending { it.updatedAt ?: it.createdAt ?: Timestamp(0, 0) }

    fun outgoingFriendRequests(myUid: String): List<FriendRequestItem> =
        friendRequests.filter {
            it.fromUserId == myUid &&
                it.requestStatus() == RequestStatus.PENDING &&
                !isBlockedPair(it.toUserId)
        }.sortedByDescending { it.updatedAt ?: it.createdAt ?: Timestamp(0, 0) }

    fun acceptedFriends(myUid: String): List<FriendRequestItem> =
        friendRequests.filter {
            it.requestStatus() == RequestStatus.ACCEPTED &&
                (it.fromUserId == myUid || it.toUserId == myUid) &&
                !isBlockedPair(it.otherUserId(myUid))
        }.sortedBy { it.otherDisplayName(myUid).lowercase() }

    fun friendRelationWith(otherUid: String): FriendRequestItem? =
        friendRequests.firstOrNull { otherUid in it.participantUids }

    fun isAcceptedFriend(otherUid: String): Boolean =
        !isBlockedPair(otherUid) && friendRelationWith(otherUid)?.requestStatus() == RequestStatus.ACCEPTED

    fun incomingMessageRequests(myUid: String): List<ConversationItem> =
        conversations.filter {
            !it.isGroupThread() &&
                it.recipientId == myUid &&
                it.status() == RequestStatus.PENDING &&
                !isBlockedPair(it.requesterId)
        }.sortedByDescending { it.updatedAt ?: it.createdAt ?: Timestamp(0, 0) }

    fun activeAndOutgoingConversations(myUid: String): List<ConversationItem> =
        conversations.filter { conv ->
            val st = conv.status()
            val directBlocked = !conv.isGroupThread() && isBlockedPair(conv.otherUserId(myUid))
            !directBlocked && (
                st == RequestStatus.ACCEPTED ||
                    (!conv.isGroupThread() && st == RequestStatus.PENDING && conv.requesterId == myUid)
                )
        }.sortedByDescending { it.updatedAt ?: it.createdAt ?: Timestamp(0, 0) }

    fun findDirectConversation(otherUid: String): ConversationItem? =
        conversations.firstOrNull {
            !it.isGroupThread() && otherUid in it.participantUids && it.status() != RequestStatus.DECLINED
        }

    fun unreadMentionCount(): Int =
        mentionAlerts.count { !it.read && !isBlockedPair(it.senderUid) }

    fun unreadBadgeCount(myUid: String): Int {
        val pendingFriends = incomingFriendRequests(myUid).size
        val pendingMsgRequests = incomingMessageRequests(myUid).size
        val unreadAccepted = conversations.count { conv ->
            conv.status() == RequestStatus.ACCEPTED &&
                conv.isUnreadFor(myUid) &&
                (conv.isGroupThread() || !isBlockedPair(conv.otherUserId(myUid)))
        }
        return pendingFriends + pendingMsgRequests + unreadAccepted + unreadMentionCount()
    }
}

class SocialViewModel(
    private val repository: SocialRepository,
    val currentUserId: String
) : ViewModel() {

    private val _toastMessage = MutableStateFlow<String?>(null)
    val toastMessage = _toastMessage.asStateFlow()

    private val _searchQuery = MutableStateFlow("")
    val searchQuery = _searchQuery.asStateFlow()

    private val _searchState = MutableStateFlow<UiState<List<PublicProfile>>>(UiState.Success(emptyList()))
    val searchState = _searchState.asStateFlow()

    private val _actionBusy = MutableStateFlow(false)
    val actionBusy = _actionBusy.asStateFlow()

    private val _draftChatTarget = MutableStateFlow<PublicProfile?>(null)
    val draftChatTarget = _draftChatTarget.asStateFlow()

    val socialState: StateFlow<SocialSnapshot> = combine(
        combine(
            repository.observeFriendRequests(currentUserId),
            repository.observeConversations(currentUserId),
            repository.observeDiscoverableProfiles(currentUserId)
        ) { reqs, convs, profiles -> Triple(reqs, convs, profiles) },
        combine(
            repository.observeFollows(currentUserId).onStart { emit(emptyList()) },
            repository.observeMentionAlerts(currentUserId).onStart { emit(emptyList()) },
            repository.observeBlocks(currentUserId).onStart { emit(emptyList()) }
        ) { follows, alerts, blocks -> Triple(follows, alerts, blocks) }
    ) { (reqs, convs, profiles), (follows, alerts, blocks) ->
        SocialSnapshot(
            friendRequests = reqs,
            conversations = convs,
            profilesByUid = profiles,
            follows = follows,
            mentionAlerts = alerts,
            blocks = blocks
        )
    }
        .catch { error ->
            if (error is CancellationException) throw error
            emit(SocialSnapshot())
        }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000L),
            initialValue = SocialSnapshot()
        )

    val unreadInboxCount: StateFlow<Int> = socialState
        .map { it.unreadBadgeCount(currentUserId) }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000L),
            initialValue = 0
        )

    fun clearToast() {
        _toastMessage.value = null
    }

    fun observeMessages(convId: String): Flow<List<ChatMessageItem>> =
        repository.observeMessages(convId, currentUserId)
            .catch { error ->
                if (error is CancellationException) throw error
                emit(emptyList())
            }

    fun updateSearchQuery(query: String) {
        _searchQuery.value = query
        searchArtists(query)
    }

    fun searchArtists(query: String = _searchQuery.value) {
        val cleaned = query.trim().removePrefix("@").lowercase()
        if (!SocialRepository.EXACT_USERNAME_REGEX.matches(cleaned)) {
            _searchState.value = UiState.Success(emptyList())
            return
        }
        viewModelScope.launch {
            _searchState.value = UiState.Loading
            val res = repository.searchArtists(query, currentUserId)
            if (_searchQuery.value == query) {
                res.onSuccess { list ->
                    val filtered = list.filterNot { socialState.value.isBlockedPair(it.userId) }
                    _searchState.value = UiState.Success(filtered)
                }.onFailure { err ->
                    _searchState.value = UiState.Error(err.localizedMessage ?: "Could not search artists")
                }
            }
        }
    }

    suspend fun loadPublicProfile(targetUserId: String): PublicProfile? =
        repository.getPublicProfile(targetUserId, currentUserId).getOrNull()

    suspend fun loadSpotlightTrack(targetUserId: String): PublicSpotlightTrack? =
        repository.getSpotlightTrack(targetUserId, currentUserId).getOrNull()

    suspend fun loadSpotlightFolder(targetUserId: String): PublicSpotlightFolder? =
        repository.getSpotlightFolder(targetUserId, currentUserId).getOrNull()

    fun sendFriendRequest(mySettings: UserSettings, target: PublicProfile) {
        if (_actionBusy.value) return
        viewModelScope.launch {
            _actionBusy.value = true
            val res = repository.sendFriendRequest(mySettings, target)
            _actionBusy.value = false
            if (res.isSuccess) {
                _toastMessage.value = "Friend request sent to @${target.username}"
            } else {
                _toastMessage.value = res.exceptionOrNull()?.localizedMessage ?: "Could not send friend request"
            }
        }
    }

    fun respondToFriendRequest(requestId: String, accept: Boolean) {
        viewModelScope.launch {
            val res = repository.respondToFriendRequest(requestId, accept, currentUserId)
            if (res.isSuccess) {
                _toastMessage.value = if (accept) "Friend request accepted" else "Friend request declined"
            } else {
                _toastMessage.value = res.exceptionOrNull()?.localizedMessage ?: "Action failed"
            }
        }
    }

    fun removeFriendOrCancelRequest(requestId: String, wasAccepted: Boolean) {
        viewModelScope.launch {
            val res = repository.deleteFriendRequest(requestId, currentUserId)
            if (res.isSuccess) {
                _toastMessage.value = if (wasAccepted) "Friend removed" else "Friend request cancelled"
            } else {
                _toastMessage.value = res.exceptionOrNull()?.localizedMessage ?: "Action failed"
            }
        }
    }

    fun toggleFollow(mySettings: UserSettings, target: PublicProfile) {
        if (target.userId.isBlank() || target.userId == currentUserId) return
        val currentlyFollowing = socialState.value.isFollowing(currentUserId, target.userId)
        viewModelScope.launch {
            val res = if (currentlyFollowing) {
                repository.unfollowArtist(currentUserId, target.userId)
            } else {
                repository.followArtist(mySettings, target)
            }
            if (res.isSuccess) {
                val handle = target.username.ifBlank { target.displayName }
                _toastMessage.value = if (currentlyFollowing) "Unfollowed @$handle" else "Following @$handle"
            } else {
                _toastMessage.value = res.exceptionOrNull()?.localizedMessage ?: "Could not update follow"
            }
        }
    }

    fun blockUser(
        mySettings: UserSettings,
        target: PublicProfile,
        onDone: (Boolean) -> Unit = {}
    ) {
        if (target.userId.isBlank() || target.userId == currentUserId || _actionBusy.value) {
            onDone(false)
            return
        }
        viewModelScope.launch {
            _actionBusy.value = true
            val res = repository.blockUser(mySettings, target)
            _actionBusy.value = false
            if (res.isSuccess) {
                val handle = target.username.ifBlank { target.displayName }
                _toastMessage.value = "Blocked @$handle"
                onDone(true)
            } else {
                _toastMessage.value = res.exceptionOrNull()?.localizedMessage ?: "Could not block user"
                onDone(false)
            }
        }
    }

    fun unblockUser(
        targetUid: String,
        label: String = "",
        onDone: (Boolean) -> Unit = {}
    ) {
        if (targetUid.isBlank() || targetUid == currentUserId || _actionBusy.value) {
            onDone(false)
            return
        }
        viewModelScope.launch {
            _actionBusy.value = true
            val res = repository.unblockUser(currentUserId, targetUid)
            _actionBusy.value = false
            if (res.isSuccess) {
                _toastMessage.value = if (label.isNotBlank()) "Unblocked @$label" else "User unblocked"
                onDone(true)
            } else {
                _toastMessage.value = res.exceptionOrNull()?.localizedMessage ?: "Could not unblock user"
                onDone(false)
            }
        }
    }

    fun openDirectMessageDraft(target: PublicProfile) {
        _draftChatTarget.value = target
    }

    fun clearDraftChatTarget() {
        _draftChatTarget.value = null
    }

    fun sendMessageRequestOrStartChat(
        mySettings: UserSettings,
        target: PublicProfile,
        messageText: String,
        imageData: String = "",
        onSuccessConvId: (String) -> Unit
    ) {
        if (_actionBusy.value) return
        val isFriend = socialState.value.isAcceptedFriend(target.userId)
        val profiles = socialState.value.profilesByUid
        viewModelScope.launch {
            _actionBusy.value = true
            val res = repository.sendMessageRequestOrStartChat(
                mySettings = mySettings,
                target = target,
                messageText = messageText,
                isAcceptedFriend = isFriend,
                imageData = imageData,
                profilesByUid = profiles
            )
            _actionBusy.value = false
            res.onSuccess { convId ->
                if (_draftChatTarget.value?.userId == target.userId) {
                    _draftChatTarget.value = null
                }
                _toastMessage.value = if (isFriend) "Message sent" else "Message request sent"
                onSuccessConvId(convId)
            }.onFailure { err ->
                _toastMessage.value = err.localizedMessage ?: "Could not send message"
            }
        }
    }

    fun createGroupChat(
        mySettings: UserSettings,
        groupName: String,
        selectedFriends: List<PublicProfile>,
        initialMessage: String,
        groupIconData: String = "",
        onSuccessConvId: (String) -> Unit
    ) {
        if (_actionBusy.value) return
        viewModelScope.launch {
            _actionBusy.value = true
            val res = repository.createGroupChat(
                mySettings = mySettings,
                groupName = groupName,
                selectedFriends = selectedFriends,
                initialMessage = initialMessage,
                groupIconData = groupIconData
            )
            _actionBusy.value = false
            res.onSuccess { convId ->
                _toastMessage.value = "Group chat created"
                onSuccessConvId(convId)
            }.onFailure { err ->
                _toastMessage.value = err.localizedMessage ?: "Could not create group chat"
            }
        }
    }

    fun addFriendsToGroupChat(
        conversation: ConversationItem,
        friendsToAdd: List<PublicProfile>
    ) {
        if (_actionBusy.value) return
        viewModelScope.launch {
            _actionBusy.value = true
            val res = repository.addFriendsToGroupChat(conversation, friendsToAdd, currentUserId)
            _actionBusy.value = false
            if (res.isSuccess) {
                _toastMessage.value = "Added to group"
            } else {
                _toastMessage.value = res.exceptionOrNull()?.localizedMessage ?: "Could not add friends"
            }
        }
    }

    fun removeMemberFromGroupChat(
        conversation: ConversationItem,
        targetUid: String
    ) {
        if (_actionBusy.value) return
        viewModelScope.launch {
            _actionBusy.value = true
            val res = repository.removeMemberFromGroupChat(conversation, targetUid, currentUserId)
            _actionBusy.value = false
            if (res.isSuccess) {
                _toastMessage.value = "Member removed"
            } else {
                _toastMessage.value = res.exceptionOrNull()?.localizedMessage ?: "Could not remove member"
            }
        }
    }

    fun renameGroupChat(
        conversation: ConversationItem,
        newName: String
    ) {
        viewModelScope.launch {
            val res = repository.renameGroupChat(conversation, newName, currentUserId)
            if (res.isSuccess) {
                _toastMessage.value = "Group name updated"
            } else {
                _toastMessage.value = res.exceptionOrNull()?.localizedMessage ?: "Could not rename group"
            }
        }
    }

    fun updateGroupIcon(
        conversation: ConversationItem,
        groupIconData: String
    ) {
        viewModelScope.launch {
            val res = repository.updateGroupIcon(conversation, groupIconData, currentUserId)
            if (res.isSuccess) {
                _toastMessage.value = "Group icon updated"
            } else {
                _toastMessage.value = res.exceptionOrNull()?.localizedMessage ?: "Could not update group icon"
            }
        }
    }

    fun togglePinConversationMessage(
        conversation: ConversationItem,
        message: ChatMessageItem?,
        actorName: String = ""
    ) {
        viewModelScope.launch {
            val res = repository.togglePinConversationMessage(conversation, message, currentUserId, actorName)
            res.onSuccess { pinned ->
                _toastMessage.value = if (pinned) "Message pinned" else "Message unpinned"
            }.onFailure { err ->
                _toastMessage.value = err.localizedMessage ?: "Could not update pin"
            }
        }
    }

    fun editChatMessage(
        conversation: ConversationItem,
        message: ChatMessageItem,
        newText: String,
        isLatestMessage: Boolean = false,
        onDone: () -> Unit = {}
    ) {
        viewModelScope.launch {
            val res = repository.editChatMessage(conversation, message, newText, currentUserId, isLatestMessage)
            if (res.isSuccess) {
                _toastMessage.value = "Message edited"
                onDone()
            } else {
                _toastMessage.value = res.exceptionOrNull()?.localizedMessage ?: "Could not edit message"
            }
        }
    }

    fun deleteChatMessage(
        conversation: ConversationItem,
        message: ChatMessageItem,
        previousLatestMessage: ChatMessageItem? = null,
        isLatestMessage: Boolean = false
    ) {
        viewModelScope.launch {
            val res = repository.deleteChatMessage(conversation, message, currentUserId, previousLatestMessage, isLatestMessage)
            if (res.isSuccess) {
                _toastMessage.value = "Message deleted"
            } else {
                _toastMessage.value = res.exceptionOrNull()?.localizedMessage ?: "Could not delete message"
            }
        }
    }

    fun openOrStartDirectMessage(
        mySettings: UserSettings,
        target: PublicProfile,
        initialMessage: String = "",
        onOpenConv: (String) -> Unit
    ) {
        val existing = socialState.value.findDirectConversation(target.userId)
        if (existing != null) {
            if (initialMessage.isNotBlank()) {
                sendChatMessage(existing, initialMessage, mySettings) {
                    onOpenConv(existing.id)
                }
            } else {
                onOpenConv(existing.id)
            }
        } else {
            if (initialMessage.isNotBlank()) {
                sendMessageRequestOrStartChat(mySettings, target, initialMessage, onSuccessConvId = onOpenConv)
            } else {
                openDirectMessageDraft(target)
                onOpenConv("")
            }
        }
    }

    fun leaveGroupChat(
        conversation: ConversationItem,
        onLeft: () -> Unit = {}
    ) {
        if (_actionBusy.value) return
        viewModelScope.launch {
            _actionBusy.value = true
            val res = repository.leaveGroupChat(conversation, currentUserId)
            _actionBusy.value = false
            if (res.isSuccess) {
                _toastMessage.value = if (conversation.adminUid == currentUserId) "Group deleted" else "Left group chat"
                onLeft()
            } else {
                _toastMessage.value = res.exceptionOrNull()?.localizedMessage ?: "Action failed"
            }
        }
    }

    fun respondToMessageRequest(convId: String, accept: Boolean) {
        viewModelScope.launch {
            val res = repository.respondToMessageRequest(convId, accept, currentUserId)
            if (res.isSuccess) {
                _toastMessage.value = if (accept) "Message request accepted" else "Message request declined"
            } else {
                _toastMessage.value = res.exceptionOrNull()?.localizedMessage ?: "Action failed"
            }
        }
    }

    fun sendChatMessage(
        conversation: ConversationItem,
        text: String,
        mySettings: UserSettings? = null,
        imageData: String = "",
        onSent: () -> Unit = {}
    ) {
        val profiles = socialState.value.profilesByUid
        viewModelScope.launch {
            val res = repository.sendChatMessage(
                conversation = conversation,
                messageText = text,
                currentUserId = currentUserId,
                imageData = imageData,
                senderName = mySettings?.effectiveTitle().orEmpty(),
                senderUsername = mySettings?.username.orEmpty(),
                profilesByUid = profiles
            )
            if (res.isSuccess) {
                onSent()
            } else {
                _toastMessage.value = res.exceptionOrNull()?.localizedMessage ?: "Could not send message"
            }
        }
    }

    fun markConversationRead(conversation: ConversationItem) {
        viewModelScope.launch {
            repository.markConversationRead(conversation, currentUserId)
        }
    }

    fun markMentionAlertRead(alertId: String) {
        viewModelScope.launch {
            repository.markMentionAlertRead(alertId, currentUserId)
        }
    }

    fun markAllMentionAlertsRead() {
        val unreadIds = socialState.value.mentionAlerts.filter { !it.read }.map { it.id }
        if (unreadIds.isEmpty()) return
        viewModelScope.launch {
            val res = repository.markAllMentionAlertsRead(unreadIds, currentUserId)
            if (res.isSuccess) {
                _toastMessage.value = "All alerts marked read"
            }
        }
    }

    fun dismissMentionAlert(alertId: String) {
        viewModelScope.launch {
            repository.dismissMentionAlert(alertId, currentUserId)
        }
    }

    fun clearAllMentionAlerts() {
        val ids = socialState.value.mentionAlerts.map { it.id }
        if (ids.isEmpty()) return
        viewModelScope.launch {
            val res = repository.clearAllMentionAlerts(ids, currentUserId)
            if (res.isSuccess) {
                _toastMessage.value = "Notifications cleared"
            }
        }
    }

    fun closeConversation(convId: String, onDone: () -> Unit = {}) {
        if (_actionBusy.value) return
        viewModelScope.launch {
            _actionBusy.value = true
            val res = repository.closeConversation(convId, currentUserId)
            _actionBusy.value = false
            if (res.isSuccess) {
                _toastMessage.value = "Conversation closed"
                onDone()
            } else {
                _toastMessage.value = res.exceptionOrNull()?.localizedMessage ?: "Could not close conversation"
            }
        }
    }

    fun conversationIdFor(otherUid: String): String = pairDocumentId(currentUserId, otherUid)
}
