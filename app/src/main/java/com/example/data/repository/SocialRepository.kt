package com.example.data.repository

import com.example.data.firebase.OperationType
import com.example.data.firebase.handleFirestoreError
import com.example.data.local.GuestStudioStore
import com.example.data.model.ArtistFollowItem
import com.example.data.model.ChatMessageItem
import com.example.data.model.ConversationItem
import com.example.data.model.FriendRequestItem
import com.example.data.model.MAX_GROUP_FRIENDS
import com.example.data.model.MAX_GROUP_PARTICIPANTS
import com.example.data.model.MentionAlertItem
import com.example.data.model.MentionParser
import com.example.data.model.MentionSourceType
import com.example.data.model.PublicProfile
import com.example.data.model.PublicSpotlightFolder
import com.example.data.model.PublicSpotlightTrack
import com.example.data.model.RequestStatus
import com.example.data.model.UserBlockItem
import com.example.data.model.UserSettings
import com.example.data.model.blockDocumentId
import com.example.data.model.followDocumentId
import com.example.data.model.pairDocumentId
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.snapshots
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await

class SocialRepository(
    private val db: FirebaseFirestore,
    private val auth: FirebaseAuth = Firebase.auth
) {
    private fun requireUserId(expectedUserId: String): String {
        val uid = auth.currentUser?.uid
            ?: throw IllegalStateException("User must be signed in.")
        check(uid == expectedUserId) { "Signed-in user mismatch." }
        return uid
    }

    private fun publicProfilesCol() = db.collection("publicProfiles")
    private fun friendRequestsCol() = db.collection("friendRequests")
    private fun conversationsCol() = db.collection("conversations")
    private fun mentionAlertsCol() = db.collection("mentionAlerts")
    private fun followsCol() = db.collection("follows")
    private fun blocksCol() = db.collection("blocks")

    fun observeBlocks(userId: String): Flow<List<UserBlockItem>> {
        if (userId == GuestStudioStore.GUEST_UID) return flowOf(emptyList())
        val path = "blocks"
        return blocksCol()
            .whereArrayContains("participantUids", userId)
            .snapshots()
            .map { snapshot ->
                snapshot.toObjects(UserBlockItem::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
            }
            .catch { error ->
                val firestoreError = unwrapFirestoreException(error)
                if (firestoreError == null && error is CancellationException) throw error
                if (auth.currentUser?.uid == userId) {
                    handleFirestoreError(firestoreError ?: error, OperationType.LIST, path)
                }
                emit(emptyList())
            }
    }

    private suspend fun isPairBlocked(uidA: String, uidB: String): Boolean {
        if (uidA.isBlank() || uidB.isBlank() || uidA == uidB) return false
        val snap = runCatching {
            blocksCol().whereArrayContains("participantUids", uidA).get().await()
        }.getOrNull() ?: return false
        return snap.documents.any { doc ->
            val participants = (doc.get("participantUids") as? List<*>)
                ?.mapNotNull { it?.toString() }
                .orEmpty()
            uidB in participants
        }
    }

    suspend fun blockUser(
        mySettings: UserSettings,
        target: PublicProfile
    ): Result<Unit> {
        val docId = blockDocumentId(mySettings.userId, target.userId)
        val docRef = blocksCol().document(docId)
        return try {
            val uid = requireUserId(mySettings.userId)
            require(target.userId.isNotBlank() && target.userId != uid) { "Invalid user." }
            docRef.set(
                mapOf(
                    "blockerUid" to uid,
                    "blockedUid" to target.userId,
                    "participantUids" to listOf(uid, target.userId).sorted(),
                    "blockedUsername" to target.username.trim().lowercase().take(20),
                    "blockedDisplayName" to target.effectiveTitle().take(40),
                    "createdAt" to FieldValue.serverTimestamp()
                )
            ).await()
            val followRef = followsCol().document(followDocumentId(uid, target.userId))
            runCatching {
                if (followRef.get().await().exists()) followRef.delete().await()
            }
            val friendRef = friendRequestsCol().document(pairDocumentId(uid, target.userId))
            runCatching {
                if (friendRef.get().await().exists()) friendRef.delete().await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, docRef.path)
            Result.failure(e)
        }
    }

    suspend fun unblockUser(
        currentUserId: String,
        targetUid: String
    ): Result<Unit> {
        val docRef = blocksCol().document(blockDocumentId(currentUserId, targetUid))
        return try {
            requireUserId(currentUserId)
            if (runCatching { docRef.get().await().exists() }.getOrDefault(false)) {
                docRef.delete().await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, docRef.path)
            Result.failure(e)
        }
    }

    fun observeDiscoverableProfiles(userId: String): Flow<Map<String, PublicProfile>> {
        if (userId == GuestStudioStore.GUEST_UID) return flowOf(emptyMap())
        val path = "publicProfiles"
        return publicProfilesCol()
            .whereEqualTo("discoverable", true)
            .limit(250)
            .snapshots()
            .map { snapshot ->
                snapshot.toObjects(PublicProfile::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                    .associateBy { it.userId }
            }
            .catch { error ->
                val firestoreError = unwrapFirestoreException(error)
                if (firestoreError == null && error is CancellationException) throw error
                if (auth.currentUser?.uid == userId) {
                    handleFirestoreError(firestoreError ?: error, OperationType.LIST, path)
                }
                emit(emptyMap())
            }
    }

    fun observeFollows(userId: String): Flow<List<ArtistFollowItem>> {
        if (userId == GuestStudioStore.GUEST_UID) return flowOf(emptyList())
        val path = "follows"
        return followsCol()
            .snapshots()
            .map { snapshot ->
                snapshot.toObjects(ArtistFollowItem::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
            }
            .catch { error ->
                val firestoreError = unwrapFirestoreException(error)
                if (firestoreError == null && error is CancellationException) throw error
                if (auth.currentUser?.uid == userId) {
                    handleFirestoreError(firestoreError ?: error, OperationType.LIST, path)
                }
                emit(emptyList())
            }
    }

    suspend fun followArtist(
        mySettings: UserSettings,
        target: PublicProfile
    ): Result<Unit> {
        val docId = followDocumentId(mySettings.userId, target.userId)
        val docRef = followsCol().document(docId)
        return try {
            val uid = requireUserId(mySettings.userId)
            require(target.userId.isNotBlank() && target.userId != uid) { "Invalid artist." }
            require(!isPairBlocked(uid, target.userId)) {
                "You cannot follow this artist because one of you has blocked the other."
            }
            val existing = runCatching { docRef.get().await() }.getOrNull()
            if (existing?.exists() == true) return Result.success(Unit)
            docRef.set(
                mapOf(
                    "followerUid" to uid,
                    "targetUid" to target.userId,
                    "followerUsername" to mySettings.username.trim().lowercase().take(20),
                    "followerDisplayName" to mySettings.effectiveTitle().take(40),
                    "targetUsername" to target.username.trim().lowercase().take(20),
                    "targetDisplayName" to target.effectiveTitle().take(40),
                    "createdAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, docRef.path)
            Result.failure(e)
        }
    }

    suspend fun unfollowArtist(
        currentUserId: String,
        targetUid: String
    ): Result<Unit> {
        val docRef = followsCol().document(followDocumentId(currentUserId, targetUid))
        return try {
            requireUserId(currentUserId)
            if (runCatching { docRef.get().await().exists() }.getOrDefault(false)) {
                docRef.delete().await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, docRef.path)
            Result.failure(e)
        }
    }

    fun observeFriendRequests(userId: String): Flow<List<FriendRequestItem>> {
        if (userId == GuestStudioStore.GUEST_UID) return flowOf(emptyList())
        val path = "friendRequests"
        return friendRequestsCol()
            .whereArrayContains("participantUids", userId)
            .snapshots()
            .map { snapshot ->
                snapshot.toObjects(FriendRequestItem::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
            }
            .catch { error ->
                val firestoreError = unwrapFirestoreException(error)
                if (firestoreError == null && error is CancellationException) throw error
                if (auth.currentUser?.uid == userId) {
                    handleFirestoreError(firestoreError ?: error, OperationType.LIST, path)
                }
                throw error
            }
    }

    fun observeConversations(userId: String): Flow<List<ConversationItem>> {
        if (userId == GuestStudioStore.GUEST_UID) return flowOf(emptyList())
        val path = "conversations"
        return conversationsCol()
            .whereArrayContains("participantUids", userId)
            .snapshots()
            .map { snapshot ->
                snapshot.toObjects(ConversationItem::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
            }
            .catch { error ->
                val firestoreError = unwrapFirestoreException(error)
                if (firestoreError == null && error is CancellationException) throw error
                if (auth.currentUser?.uid == userId) {
                    handleFirestoreError(firestoreError ?: error, OperationType.LIST, path)
                }
                throw error
            }
    }

    fun observeMessages(convId: String, userId: String): Flow<List<ChatMessageItem>> {
        if (userId == GuestStudioStore.GUEST_UID || convId.isBlank()) return flowOf(emptyList())
        val path = "conversations/$convId/messages"
        return conversationsCol().document(convId)
            .collection("messages")
            .whereArrayContains("participantUids", userId)
            .snapshots()
            .map { snapshot ->
                snapshot.toObjects(ChatMessageItem::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                    .sortedBy { it.createdAt?.toDate()?.time ?: Long.MAX_VALUE }
            }
            .catch { error ->
                val firestoreError = unwrapFirestoreException(error)
                if (firestoreError == null && error is CancellationException) throw error
                if (auth.currentUser?.uid == userId) {
                    handleFirestoreError(firestoreError ?: error, OperationType.LIST, path)
                }
                throw error
            }
    }

    fun observeMentionAlerts(userId: String): Flow<List<MentionAlertItem>> {
        if (userId == GuestStudioStore.GUEST_UID) return flowOf(emptyList())
        val path = "mentionAlerts"
        return mentionAlertsCol()
            .whereEqualTo("recipientUid", userId)
            .snapshots()
            .map { snapshot ->
                snapshot.toObjects(MentionAlertItem::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                    .sortedByDescending { it.createdAt?.toDate()?.time ?: 0L }
            }
            .catch { error ->
                val firestoreError = unwrapFirestoreException(error)
                if (firestoreError == null && error is CancellationException) throw error
                if (auth.currentUser?.uid == userId) {
                    handleFirestoreError(firestoreError ?: error, OperationType.LIST, path)
                }
                emit(emptyList())
            }
    }

    suspend fun markMentionAlertRead(alertId: String, currentUserId: String): Result<Unit> {
        val docRef = mentionAlertsCol().document(alertId)
        return try {
            requireUserId(currentUserId)
            docRef.update(mapOf("read" to true)).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, docRef.path)
            Result.failure(e)
        }
    }

    suspend fun markAllMentionAlertsRead(alertIds: List<String>, currentUserId: String): Result<Unit> {
        if (alertIds.isEmpty()) return Result.success(Unit)
        return try {
            requireUserId(currentUserId)
            alertIds.distinct().chunked(400).forEach { chunk ->
                val batch = db.batch()
                chunk.forEach { id ->
                    batch.update(mentionAlertsCol().document(id), mapOf("read" to true))
                }
                batch.commit().await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, "mentionAlerts")
            Result.failure(e)
        }
    }

    suspend fun dismissMentionAlert(alertId: String, currentUserId: String): Result<Unit> {
        val docRef = mentionAlertsCol().document(alertId)
        return try {
            requireUserId(currentUserId)
            docRef.delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, docRef.path)
            Result.failure(e)
        }
    }

    suspend fun clearAllMentionAlerts(alertIds: List<String>, currentUserId: String): Result<Unit> {
        if (alertIds.isEmpty()) return Result.success(Unit)
        return try {
            requireUserId(currentUserId)
            alertIds.distinct().chunked(400).forEach { chunk ->
                val batch = db.batch()
                chunk.forEach { id -> batch.delete(mentionAlertsCol().document(id)) }
                batch.commit().await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, "mentionAlerts")
            Result.failure(e)
        }
    }

    suspend fun searchArtists(query: String, currentUserId: String): Result<List<PublicProfile>> {
        return try {
            requireUserId(currentUserId)
            val cleaned = query.trim().removePrefix("@").lowercase()
            if (!EXACT_USERNAME_REGEX.matches(cleaned)) {
                return Result.success(emptyList())
            }
            val exactSnap = publicProfilesCol()
                .whereEqualTo("username", cleaned)
                .limit(5)
                .get()
                .await()
            val matches = exactSnap
                .toObjects(PublicProfile::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                .filter { it.userId != currentUserId && it.username.equals(cleaned, ignoreCase = true) }
            Result.success(matches)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.LIST, "publicProfiles")
            Result.failure(e)
        }
    }

    suspend fun getPublicProfile(targetUserId: String, currentUserId: String): Result<PublicProfile?> {
        val docRef = publicProfilesCol().document(targetUserId)
        return try {
            requireUserId(currentUserId)
            val snap = docRef.get().await()
            if (!snap.exists()) Result.success(null)
            else Result.success(snap.toObject(PublicProfile::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE))
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.GET, docRef.path)
            Result.failure(e)
        }
    }

    suspend fun getSpotlightTrack(
        targetUserId: String,
        currentUserId: String
    ): Result<PublicSpotlightTrack?> {
        val docRef = publicProfilesCol().document(targetUserId).collection("spotlights").document("track")
        return try {
            requireUserId(currentUserId)
            val snap = docRef.get().await()
            if (!snap.exists()) Result.success(null)
            else Result.success(snap.toObject(PublicSpotlightTrack::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE))
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.GET, docRef.path)
            Result.failure(e)
        }
    }

    suspend fun getSpotlightFolder(
        targetUserId: String,
        currentUserId: String
    ): Result<PublicSpotlightFolder?> {
        val docRef = publicProfilesCol().document(targetUserId).collection("spotlights").document("folder")
        return try {
            requireUserId(currentUserId)
            val snap = docRef.get().await()
            if (!snap.exists()) Result.success(null)
            else Result.success(snap.toObject(PublicSpotlightFolder::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE))
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.GET, docRef.path)
            Result.failure(e)
        }
    }

    suspend fun sendFriendRequest(
        mySettings: UserSettings,
        target: PublicProfile
    ): Result<Unit> {
        val reqId = pairDocumentId(mySettings.userId, target.userId)
        val docRef = friendRequestsCol().document(reqId)
        return try {
            val uid = requireUserId(mySettings.userId)
            require(target.userId.isNotBlank() && target.userId != uid) { "Invalid artist." }
            require(!isPairBlocked(uid, target.userId)) {
                "You cannot send a friend request because one of you has blocked the other."
            }
            val existingSnap = docRef.get().await()
            if (existingSnap.exists()) {
                val existingStatus = existingSnap.getString("status").orEmpty()
                if (existingStatus == RequestStatus.DECLINED.key) {
                    docRef.delete().await()
                } else {
                    return Result.success(Unit)
                }
            }
            val payload = mapOf(
                "fromUserId" to uid,
                "toUserId" to target.userId,
                "participantUids" to listOf(uid, target.userId).sorted(),
                "fromUsername" to mySettings.username.trim().lowercase().take(20),
                "fromDisplayName" to mySettings.effectiveTitle().take(40),
                "toUsername" to target.username.trim().lowercase().take(20),
                "toDisplayName" to target.effectiveTitle().take(40),
                "status" to RequestStatus.PENDING.key,
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            docRef.set(payload).await()
            dispatchMentionAlerts(
                db = db,
                auth = auth,
                senderUid = uid,
                senderUsername = mySettings.username.trim().lowercase().take(20),
                senderDisplayName = mySettings.effectiveTitle().take(40),
                recipientUids = listOf(target.userId),
                sourceType = MentionSourceType.FRIEND_REQUEST,
                sourceId = reqId,
                sourceTitle = "Friend Request",
                previewText = "${mySettings.effectiveTitle()} sent you a friend request"
            )
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, docRef.path)
            Result.failure(e)
        }
    }

    suspend fun respondToFriendRequest(
        requestId: String,
        accept: Boolean,
        currentUserId: String
    ): Result<Unit> {
        val docRef = friendRequestsCol().document(requestId)
        return try {
            val uid = requireUserId(currentUserId)
            val snap = if (accept) runCatching { docRef.get().await() }.getOrNull() else null
            val newStatus = if (accept) RequestStatus.ACCEPTED.key else RequestStatus.DECLINED.key
            docRef.update(
                mapOf(
                    "status" to newStatus,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            if (accept && snap != null && snap.exists()) {
                val fromUid = snap.getString("fromUserId").orEmpty()
                val myUsername = snap.getString("toUsername").orEmpty()
                val myDisplay = snap.getString("toDisplayName").orEmpty().ifBlank { myUsername }.ifBlank { "Artist" }
                if (fromUid.isNotBlank() && fromUid != uid) {
                    dispatchMentionAlerts(
                        db = db,
                        auth = auth,
                        senderUid = uid,
                        senderUsername = myUsername,
                        senderDisplayName = myDisplay,
                        recipientUids = listOf(fromUid),
                        sourceType = MentionSourceType.FRIEND_ACCEPTED,
                        sourceId = requestId,
                        sourceTitle = "New Friend",
                        previewText = "$myDisplay accepted your friend request"
                    )
                }
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, docRef.path)
            Result.failure(e)
        }
    }

    suspend fun deleteFriendRequest(requestId: String, currentUserId: String): Result<Unit> {
        val docRef = friendRequestsCol().document(requestId)
        return try {
            requireUserId(currentUserId)
            docRef.delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, docRef.path)
            Result.failure(e)
        }
    }

    suspend fun sendMessageRequestOrStartChat(
        mySettings: UserSettings,
        target: PublicProfile,
        messageText: String,
        isAcceptedFriend: Boolean,
        imageData: String = "",
        profilesByUid: Map<String, PublicProfile> = emptyMap()
    ): Result<String> {
        val convId = pairDocumentId(mySettings.userId, target.userId)
        val convRef = conversationsCol().document(convId)
        return try {
            val uid = requireUserId(mySettings.userId)
            require(target.userId.isNotBlank() && target.userId != uid) { "Invalid recipient." }
            require(!isPairBlocked(uid, target.userId)) {
                "You cannot message this user because one of you has blocked the other."
            }
            val cleanText = messageText.trim().take(1000)
            val cleanImage = imageData.trim().take(240000)
            require(cleanText.isNotEmpty() || cleanImage.isNotEmpty()) { "Please enter a message." }
            val previewText = cleanText.ifBlank { "Photo" }.take(500)

            val participants = listOf(uid, target.userId).sorted()
            val existingConvSnap = convRef.get().await()

            if (existingConvSnap.exists()) {
                val status = existingConvSnap.getString("requestStatus") ?: RequestStatus.PENDING.key
                if (status == RequestStatus.DECLINED.key) {
                    convRef.delete().await()
                } else {
                    val existingConv = existingConvSnap.toObject(ConversationItem::class.java)
                        ?: throw IllegalStateException("Conversation could not be read.")
                    sendChatMessage(
                        conversation = existingConv,
                        messageText = cleanText,
                        currentUserId = uid,
                        imageData = cleanImage,
                        senderName = mySettings.effectiveTitle(),
                        senderUsername = mySettings.username,
                        profilesByUid = profilesByUid + (target.userId to target)
                    ).getOrThrow()
                    return Result.success(convId)
                }
            }

            val initialStatus = if (isAcceptedFriend) RequestStatus.ACCEPTED.key else RequestStatus.PENDING.key
            val msgRef = convRef.collection("messages").document()
            val mentionedUsernames = filterAllowedMentionUsernames(
                text = cleanText,
                allowedUsernames = setOf(target.username)
            )
            val myName = mySettings.effectiveTitle().take(40)
            val myUsername = mySettings.username.trim().lowercase().take(20)
            val msgPayload = mutableMapOf<String, Any>(
                "conversationId" to convId,
                "senderId" to uid,
                "participantUids" to participants,
                "text" to cleanText,
                "senderName" to myName,
                "senderUsername" to myUsername,
                "mentionedUsernames" to mentionedUsernames,
                "createdAt" to FieldValue.serverTimestamp()
            )
            if (cleanImage.isNotEmpty()) {
                msgPayload["imageData"] = cleanImage
            }
            val batch = db.batch()
            batch.set(
                convRef,
                mapOf(
                    "participantUids" to participants,
                    "requesterId" to uid,
                    "recipientId" to target.userId,
                    "requesterName" to myName,
                    "requesterUsername" to myUsername,
                    "recipientName" to target.effectiveTitle().take(40),
                    "recipientUsername" to target.username.trim().lowercase().take(20),
                    "requestStatus" to initialStatus,
                    "lastMessageText" to previewText,
                    "lastSenderId" to uid,
                    "unreadByUid" to target.userId,
                    "isGroup" to false,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )
            batch.set(msgRef, msgPayload)
            batch.commit().await()

            val lookup = profilesByUid + (target.userId to target)
            val recipientUids = resolveSocialMentionUids(
                text = cleanText,
                senderUid = uid,
                profilesByUid = lookup,
                allowedUids = participants.toSet()
            )
            if (recipientUids.isNotEmpty()) {
                dispatchMentionAlerts(
                    db = db,
                    auth = auth,
                    senderUid = uid,
                    senderUsername = myUsername,
                    senderDisplayName = myName,
                    recipientUids = recipientUids,
                    sourceType = MentionSourceType.DM,
                    sourceId = convId,
                    sourceTitle = myName,
                    previewText = cleanText
                )
            }

            Result.success(convId)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, convRef.path)
            Result.failure(e)
        }
    }

    suspend fun createGroupChat(
        mySettings: UserSettings,
        groupName: String,
        selectedFriends: List<PublicProfile>,
        initialMessage: String,
        groupIconData: String = ""
    ): Result<String> {
        val convId = "grp_${mySettings.userId}_${System.currentTimeMillis()}"
        val convRef = conversationsCol().document(convId)
        return try {
            val uid = requireUserId(mySettings.userId)
            val friends = selectedFriends
                .filter { it.userId.isNotBlank() && it.userId != uid }
                .distinctBy { it.userId }
            require(friends.isNotEmpty()) { "Select at least 1 friend." }
            require(friends.size <= MAX_GROUP_FRIENDS) {
                "Group chats support up to $MAX_GROUP_PARTICIPANTS people including you."
            }
            val cleanGroupName = groupName.trim().take(60)
            val cleanInitial = initialMessage.trim().take(1000)
                .ifBlank { "Started a group chat" }
            val myName = mySettings.effectiveTitle().take(40)
            val myUsername = mySettings.username.trim().lowercase().take(20)
            val participantUids = (listOf(uid) + friends.map { it.userId }).distinct()
            val unreadByUids = participantUids.filter { it != uid }

            val participantNames = LinkedHashMap<String, String>().apply {
                put(uid, myName)
                friends.forEach { put(it.userId, it.effectiveTitle().take(40)) }
            }
            val participantUsernames = LinkedHashMap<String, String>().apply {
                put(uid, myUsername)
                friends.forEach { put(it.userId, it.username.trim().lowercase().take(20)) }
            }
            val mentionedUsernames = filterAllowedMentionUsernames(
                text = cleanInitial,
                allowedUsernames = friends.map { it.username }.toSet()
            )
            val msgRef = convRef.collection("messages").document()
            val batch = db.batch()
            batch.set(
                convRef,
                mapOf(
                    "participantUids" to participantUids,
                    "requesterId" to uid,
                    "recipientId" to "",
                    "requesterName" to myName,
                    "requesterUsername" to myUsername,
                    "recipientName" to "",
                    "recipientUsername" to "",
                    "requestStatus" to RequestStatus.ACCEPTED.key,
                    "lastMessageText" to cleanInitial.take(500),
                    "lastSenderId" to uid,
                    "unreadByUid" to "",
                    "isGroup" to true,
                    "groupName" to cleanGroupName,
                    "groupIconData" to groupIconData.take(240000),
                    "adminUid" to uid,
                    "unreadByUids" to unreadByUids,
                    "participantNames" to participantNames,
                    "participantUsernames" to participantUsernames,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )
            batch.set(
                msgRef,
                mapOf(
                    "conversationId" to convId,
                    "senderId" to uid,
                    "participantUids" to participantUids,
                    "text" to cleanInitial,
                    "senderName" to myName,
                    "senderUsername" to myUsername,
                    "mentionedUsernames" to mentionedUsernames,
                    "createdAt" to FieldValue.serverTimestamp()
                )
            )
            batch.commit().await()

            val friendsByUid = friends.associateBy { it.userId }
            val mentionedRecipientUids = resolveSocialMentionUids(
                text = cleanInitial,
                senderUid = uid,
                profilesByUid = friendsByUid,
                allowedUids = participantUids.toSet()
            )
            if (mentionedRecipientUids.isNotEmpty()) {
                val resolvedTitle = cleanGroupName.ifBlank {
                    friends.take(3).joinToString(", ") { it.effectiveTitle() }
                }
                dispatchMentionAlerts(
                    db = db,
                    auth = auth,
                    senderUid = uid,
                    senderUsername = myUsername,
                    senderDisplayName = myName,
                    recipientUids = mentionedRecipientUids,
                    sourceType = MentionSourceType.GROUP_CHAT,
                    sourceId = convId,
                    sourceTitle = resolvedTitle,
                    previewText = cleanInitial
                )
            }

            Result.success(convId)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, convRef.path)
            Result.failure(e)
        }
    }

    suspend fun addFriendsToGroupChat(
        conversation: ConversationItem,
        friendsToAdd: List<PublicProfile>,
        currentUserId: String
    ): Result<Unit> {
        val convRef = conversationsCol().document(conversation.id)
        return try {
            val uid = requireUserId(currentUserId)
            require(conversation.isGroupThread() && conversation.adminUid == uid) {
                "Only the group creator can add friends."
            }
            val addable = friendsToAdd.filter {
                it.userId.isNotBlank() && it.userId !in conversation.participantUids
            }.distinctBy { it.userId }
            if (addable.isEmpty()) return Result.success(Unit)
            val updatedUids = (conversation.participantUids + addable.map { it.userId }).distinct()
            require(updatedUids.size <= MAX_GROUP_PARTICIPANTS) {
                "Group chats are capped at $MAX_GROUP_PARTICIPANTS people total."
            }
            val updatedNames = conversation.participantNames.toMutableMap().apply {
                addable.forEach { put(it.userId, it.effectiveTitle().take(40)) }
            }
            val updatedUsernames = conversation.participantUsernames.toMutableMap().apply {
                addable.forEach { put(it.userId, it.username.trim().lowercase().take(20)) }
            }
            convRef.update(
                mapOf(
                    "participantUids" to updatedUids,
                    "participantNames" to updatedNames,
                    "participantUsernames" to updatedUsernames,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, convRef.path)
            Result.failure(e)
        }
    }

    suspend fun removeMemberFromGroupChat(
        conversation: ConversationItem,
        targetUid: String,
        currentUserId: String
    ): Result<Unit> {
        val convRef = conversationsCol().document(conversation.id)
        return try {
            val uid = requireUserId(currentUserId)
            require(conversation.isGroupThread() && conversation.adminUid == uid) {
                "Only the group creator can remove members."
            }
            require(targetUid != uid) { "Use Delete Group instead." }
            val updatedUids = conversation.participantUids.filter { it != targetUid }
            val updatedNames = conversation.participantNames.toMutableMap().apply { remove(targetUid) }
            val updatedUsernames = conversation.participantUsernames.toMutableMap().apply { remove(targetUid) }
            val updatedUnread = conversation.unreadByUids.filter { it != targetUid }
            val updates = mutableMapOf<String, Any>(
                "participantUids" to updatedUids,
                "participantNames" to updatedNames,
                "participantUsernames" to updatedUsernames,
                "unreadByUids" to updatedUnread,
                "updatedAt" to FieldValue.serverTimestamp()
            )
            if (conversation.unreadByUid == targetUid) {
                updates["unreadByUid"] = ""
            }
            convRef.update(updates).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, convRef.path)
            Result.failure(e)
        }
    }

    suspend fun renameGroupChat(
        conversation: ConversationItem,
        newName: String,
        currentUserId: String
    ): Result<Unit> {
        val convRef = conversationsCol().document(conversation.id)
        return try {
            val uid = requireUserId(currentUserId)
            require(conversation.isGroupThread() && conversation.adminUid == uid) {
                "Only the group creator can rename the group."
            }
            convRef.update(
                mapOf(
                    "groupName" to newName.trim().take(60),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, convRef.path)
            Result.failure(e)
        }
    }

    suspend fun updateGroupIcon(
        conversation: ConversationItem,
        groupIconData: String,
        currentUserId: String
    ): Result<Unit> {
        val convRef = conversationsCol().document(conversation.id)
        return try {
            val uid = requireUserId(currentUserId)
            require(conversation.isGroupThread() && conversation.adminUid == uid) {
                "Only the group creator can update the group icon."
            }
            convRef.update(
                mapOf(
                    "groupIconData" to groupIconData.take(240000),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, convRef.path)
            Result.failure(e)
        }
    }

    suspend fun togglePinConversationMessage(
        conversation: ConversationItem,
        message: ChatMessageItem?,
        currentUserId: String,
        actorName: String = ""
    ): Result<Boolean> {
        val convRef = conversationsCol().document(conversation.id)
        return try {
            val uid = requireUserId(currentUserId)
            require(uid in conversation.participantUids) { "Only conversation participants can pin messages." }
            if (!conversation.isGroupThread()) {
                require(conversation.status() == RequestStatus.ACCEPTED) {
                    "Accept the message request before pinning messages."
                }
            }
            if (message == null) {
                if (conversation.pinnedMessageId.isNotBlank()) {
                    convRef.update(
                        mapOf(
                            "pinnedMessageId" to "",
                            "pinnedMessageText" to "",
                            "pinnedMessageSender" to "",
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                    ).await()
                }
                return Result.success(false)
            }
            val msgRef = convRef.collection("messages").document(message.id)
            val currentlyPinned = message.isEffectivelyPinned(conversation.pinnedMessageId)
            val nextPinned = !currentlyPinned
            if (nextPinned) {
                val allSnap = convRef.collection("messages")
                    .whereArrayContains("participantUids", uid)
                    .get()
                    .await()
                val pinnedCount = allSnap.documents.count { doc ->
                    doc.getBoolean("pinned") == true ||
                        (conversation.pinnedMessageId.isNotBlank() && doc.id == conversation.pinnedMessageId)
                }
                require(pinnedCount < com.example.data.model.MAX_PINNED_MESSAGES) {
                    "You can pin up to ${com.example.data.model.MAX_PINNED_MESSAGES} messages in a chat."
                }
            }
            val cleanActor = actorName.trim()
                .ifBlank { conversation.memberDisplayName(uid) }
                .take(40)
            val batch = db.batch()
            batch.update(
                msgRef,
                mapOf(
                    "pinned" to nextPinned,
                    "pinnedByUid" to if (nextPinned) uid else "",
                    "pinnedByName" to if (nextPinned) cleanActor else "",
                    "pinnedAtMs" to if (nextPinned) System.currentTimeMillis() else 0L
                )
            )
            if (!nextPinned && conversation.pinnedMessageId == message.id) {
                batch.update(
                    convRef,
                    mapOf(
                        "pinnedMessageId" to "",
                        "pinnedMessageText" to "",
                        "pinnedMessageSender" to "",
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
            }
            batch.commit().await()
            Result.success(nextPinned)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, convRef.path)
            Result.failure(e)
        }
    }

    suspend fun editChatMessage(
        conversation: ConversationItem,
        message: ChatMessageItem,
        newText: String,
        currentUserId: String,
        isLatestMessage: Boolean = false
    ): Result<Unit> {
        val convRef = conversationsCol().document(conversation.id)
        val msgRef = convRef.collection("messages").document(message.id)
        return try {
            val uid = requireUserId(currentUserId)
            require(message.senderId == uid) { "You can only edit your own messages." }
            val cleanText = newText.trim().take(1000)
            require(cleanText.isNotEmpty() || message.imageData.isNotBlank()) { "Message cannot be empty." }
            val allowedMentionHandles = conversation.participantUids
                .asSequence()
                .filter { it != uid }
                .map { conversation.memberUsername(it) }
                .filter { it.isNotBlank() }
                .toSet()
            val mentionedUsernames = filterAllowedMentionUsernames(
                text = cleanText,
                allowedUsernames = allowedMentionHandles
            )
            val batch = db.batch()
            batch.update(
                msgRef,
                mapOf(
                    "text" to cleanText,
                    "edited" to true,
                    "editedAtMs" to System.currentTimeMillis(),
                    "mentionedUsernames" to mentionedUsernames
                )
            )
            val prevSummary = message.text.ifBlank { if (message.imageData.isNotBlank()) "Photo" else "" }.take(500)
            if (isLatestMessage || (conversation.lastSenderId == uid && conversation.lastMessageText == prevSummary)) {
                batch.update(
                    convRef,
                    mapOf(
                        "lastMessageText" to cleanText.ifBlank { "Photo" }.take(500),
                        "lastSenderId" to uid,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
            }
            batch.commit().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, msgRef.path)
            Result.failure(e)
        }
    }

    suspend fun deleteChatMessage(
        conversation: ConversationItem,
        message: ChatMessageItem,
        currentUserId: String,
        previousLatestMessage: ChatMessageItem? = null,
        isLatestMessage: Boolean = false
    ): Result<Unit> {
        val convRef = conversationsCol().document(conversation.id)
        val msgRef = convRef.collection("messages").document(message.id)
        return try {
            val uid = requireUserId(currentUserId)
            require(message.senderId == uid) { "You can only delete your own messages." }
            val batch = db.batch()
            batch.delete(msgRef)
            val convUpdates = mutableMapOf<String, Any>()
            val deletedSummary = message.text.ifBlank { if (message.imageData.isNotBlank()) "Photo" else "" }.take(500)
            if (isLatestMessage || (conversation.lastSenderId == uid && conversation.lastMessageText == deletedSummary)) {
                val fallbackText = when {
                    previousLatestMessage == null -> "Message deleted"
                    previousLatestMessage.text.isNotBlank() -> previousLatestMessage.text.trim().take(500)
                    previousLatestMessage.imageData.isNotBlank() -> "Photo"
                    else -> "Message deleted"
                }
                val fallbackSender = previousLatestMessage?.senderId?.takeIf { it in conversation.participantUids }
                    ?: conversation.lastSenderId.takeIf { it in conversation.participantUids }
                    ?: uid
                convUpdates["lastMessageText"] = fallbackText
                convUpdates["lastSenderId"] = fallbackSender
            }
            if (conversation.pinnedMessageId == message.id) {
                convUpdates["pinnedMessageId"] = ""
                convUpdates["pinnedMessageText"] = ""
                convUpdates["pinnedMessageSender"] = ""
            }
            if (convUpdates.isNotEmpty()) {
                convUpdates["updatedAt"] = FieldValue.serverTimestamp()
                batch.update(convRef, convUpdates)
            }
            batch.commit().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, msgRef.path)
            Result.failure(e)
        }
    }

    suspend fun leaveGroupChat(
        conversation: ConversationItem,
        currentUserId: String
    ): Result<Unit> {
        if (conversation.adminUid == currentUserId) {
            return closeConversation(conversation.id, currentUserId)
        }
        val convRef = conversationsCol().document(conversation.id)
        return try {
            val uid = requireUserId(currentUserId)
            val updatedUids = conversation.participantUids.filter { it != uid }
            val updatedUnread = conversation.unreadByUids.filter { it != uid }
            val updates = mutableMapOf<String, Any>(
                "participantUids" to updatedUids,
                "unreadByUids" to updatedUnread,
                "updatedAt" to FieldValue.serverTimestamp()
            )
            if (conversation.unreadByUid == uid) {
                updates["unreadByUid"] = ""
            }
            convRef.update(updates).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, convRef.path)
            Result.failure(e)
        }
    }

    suspend fun respondToMessageRequest(
        convId: String,
        accept: Boolean,
        currentUserId: String
    ): Result<Unit> {
        val convRef = conversationsCol().document(convId)
        return try {
            requireUserId(currentUserId)
            val newStatus = if (accept) RequestStatus.ACCEPTED.key else RequestStatus.DECLINED.key
            convRef.update(
                mapOf(
                    "requestStatus" to newStatus,
                    "unreadByUid" to "",
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, convRef.path)
            Result.failure(e)
        }
    }

    suspend fun sendChatMessage(
        conversation: ConversationItem,
        messageText: String,
        currentUserId: String,
        imageData: String = "",
        senderName: String = "",
        senderUsername: String = "",
        profilesByUid: Map<String, PublicProfile> = emptyMap()
    ): Result<Unit> {
        val convRef = conversationsCol().document(conversation.id)
        return try {
            val uid = requireUserId(currentUserId)
            val cleanText = messageText.trim().take(1000)
            val cleanImage = imageData.trim().take(240000)
            require(cleanText.isNotEmpty() || cleanImage.isNotEmpty()) { "Message cannot be empty." }
            val previewText = cleanText.ifBlank { "Photo" }.take(500)
            val isGroup = conversation.isGroupThread()
            val otherUid = conversation.otherUserId(uid)
            if (!isGroup && otherUid.isNotBlank()) {
                require(!isPairBlocked(uid, otherUid)) {
                    "You cannot send messages because one of you has blocked the other."
                }
            }
            val cleanSenderName = senderName.trim()
                .ifBlank { conversation.memberDisplayName(uid, profilesByUid) }
                .take(40)
            val cleanSenderUsername = senderUsername.trim().lowercase()
                .ifBlank { conversation.memberUsername(uid, profilesByUid).trim().lowercase() }
                .take(20)
            val allowedMentionHandles = conversation.participantUids
                .asSequence()
                .filter { it != uid }
                .map { conversation.memberUsername(it, profilesByUid) }
                .filter { it.isNotBlank() }
                .toSet()
            val mentionedUsernames = filterAllowedMentionUsernames(
                text = cleanText,
                allowedUsernames = allowedMentionHandles
            )

            val msgRef = convRef.collection("messages").document()
            val msgPayload = mutableMapOf<String, Any>(
                "conversationId" to conversation.id,
                "senderId" to uid,
                "participantUids" to conversation.participantUids,
                "text" to cleanText,
                "senderName" to cleanSenderName,
                "senderUsername" to cleanSenderUsername,
                "mentionedUsernames" to mentionedUsernames,
                "createdAt" to FieldValue.serverTimestamp()
            )
            if (cleanImage.isNotEmpty()) {
                msgPayload["imageData"] = cleanImage
            }
            val batch = db.batch()
            if (isGroup) {
                val unreadOthers = conversation.participantUids.filter { it != uid }
                batch.update(
                    convRef,
                    mapOf(
                        "lastMessageText" to previewText,
                        "lastSenderId" to uid,
                        "unreadByUid" to "",
                        "unreadByUids" to unreadOthers,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
            } else {
                batch.update(
                    convRef,
                    mapOf(
                        "lastMessageText" to previewText,
                        "lastSenderId" to uid,
                        "unreadByUid" to otherUid,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
            }
            batch.set(msgRef, msgPayload)
            batch.commit().await()

            val participantProfiles = buildMap<String, PublicProfile> {
                putAll(profilesByUid)
                conversation.participantUids.forEach { pUid ->
                    if (!containsKey(pUid)) {
                        val uname = conversation.memberUsername(pUid)
                        val dname = conversation.memberDisplayName(pUid)
                        if (uname.isNotBlank()) {
                            put(
                                pUid,
                                PublicProfile(
                                    userId = pUid,
                                    username = uname,
                                    displayName = dname
                                )
                            )
                        }
                    }
                }
            }
            val recipientUids = resolveSocialMentionUids(
                text = cleanText,
                senderUid = uid,
                profilesByUid = participantProfiles,
                allowedUids = conversation.participantUids.toSet()
            )
            if (recipientUids.isNotEmpty()) {
                val sourceTitle = if (isGroup) {
                    conversation.titleForUser(uid, participantProfiles)
                } else {
                    cleanSenderName
                }
                dispatchMentionAlerts(
                    db = db,
                    auth = auth,
                    senderUid = uid,
                    senderUsername = cleanSenderUsername,
                    senderDisplayName = cleanSenderName,
                    recipientUids = recipientUids,
                    sourceType = if (isGroup) MentionSourceType.GROUP_CHAT else MentionSourceType.DM,
                    sourceId = conversation.id,
                    sourceTitle = sourceTitle,
                    previewText = cleanText
                )
            }

            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, convRef.path)
            Result.failure(e)
        }
    }

    suspend fun markConversationRead(
        conversation: ConversationItem,
        currentUserId: String
    ): Result<Unit> {
        if (!conversation.isUnreadFor(currentUserId)) return Result.success(Unit)
        val convRef = conversationsCol().document(conversation.id)
        return try {
            val uid = requireUserId(currentUserId)
            if (conversation.isGroupThread()) {
                val updates = mutableMapOf<String, Any>(
                    "unreadByUids" to conversation.unreadByUids.filter { it != uid },
                    "updatedAt" to FieldValue.serverTimestamp()
                )
                if (conversation.unreadByUid == uid) {
                    updates["unreadByUid"] = ""
                }
                convRef.update(updates).await()
            } else {
                convRef.update(
                    mapOf(
                        "unreadByUid" to "",
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, convRef.path)
            Result.failure(e)
        }
    }

    suspend fun closeConversation(
        convId: String,
        currentUserId: String
    ): Result<Unit> {
        val convRef = conversationsCol().document(convId)
        return try {
            val uid = requireUserId(currentUserId)
            val msgsSnap = runCatching {
                convRef.collection("messages")
                    .whereArrayContains("participantUids", uid)
                    .get()
                    .await()
            }.getOrNull()
            val msgs = msgsSnap?.documents.orEmpty()
            val batch = db.batch()
            batch.delete(convRef)
            msgs.take(400).forEach { batch.delete(it.reference) }
            batch.commit().await()
            if (msgs.size > 400) {
                msgs.drop(400).chunked(400).forEach { chunk ->
                    val extra = db.batch()
                    chunk.forEach { extra.delete(it.reference) }
                    extra.commit().await()
                }
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, convRef.path)
            Result.failure(e)
        }
    }

    suspend fun cleanupAccountSocialData(userId: String): Result<Unit> {
        return try {
            val uid = requireUserId(userId)

            // 1. Mark active DMs with other users as "Account Deleted" & leave/clean up group chats
            val convSnap = runCatching {
                conversationsCol().whereArrayContains("participantUids", uid).get().await()
            }.getOrNull()
            convSnap?.documents?.forEach { doc ->
                val isGroup = doc.getBoolean("isGroup") == true
                if (isGroup) {
                    val adminUid = doc.getString("adminUid").orEmpty()
                    if (adminUid == uid) {
                        runCatching { closeConversation(doc.id, uid) }
                    } else {
                        val participants = (doc.get("participantUids") as? List<*>)
                            ?.mapNotNull { it as? String }
                            ?.filter { it != uid }
                            .orEmpty()
                        val unreadList = (doc.get("unreadByUids") as? List<*>)
                            ?.mapNotNull { it as? String }
                            ?.filter { it != uid }
                            .orEmpty()
                        val updates = mutableMapOf<String, Any>(
                            "participantUids" to participants,
                            "unreadByUids" to unreadList,
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                        if (doc.getString("unreadByUid") == uid) {
                            updates["unreadByUid"] = ""
                        }
                        runCatching { doc.reference.update(updates).await() }
                    }
                } else {
                    val requesterId = doc.getString("requesterId").orEmpty()
                    val recipientId = doc.getString("recipientId").orEmpty()
                    runCatching {
                        when (uid) {
                            requesterId -> doc.reference.update(
                                mapOf(
                                    "requesterName" to com.example.data.model.DELETED_ACCOUNT_NAME,
                                    "requesterUsername" to "",
                                    "updatedAt" to FieldValue.serverTimestamp()
                                )
                            ).await()
                            recipientId -> doc.reference.update(
                                mapOf(
                                    "recipientName" to com.example.data.model.DELETED_ACCOUNT_NAME,
                                    "recipientUsername" to "",
                                    "updatedAt" to FieldValue.serverTimestamp()
                                )
                            ).await()
                        }
                    }
                }
            }

            // 1b. Delete mentionAlerts belonging to this recipient
            val alertsSnap = runCatching {
                mentionAlertsCol().whereEqualTo("recipientUid", uid).get().await()
            }.getOrNull()
            alertsSnap?.documents?.chunked(400)?.forEach { chunk ->
                val batch = db.batch()
                chunk.forEach { batch.delete(it.reference) }
                batch.commit().await()
            }

            // 2. Delete friend requests/links involving this user
            val reqSnap = runCatching {
                friendRequestsCol().whereArrayContains("participantUids", uid).get().await()
            }.getOrNull()
            reqSnap?.documents?.chunked(400)?.forEach { chunk ->
                val batch = db.batch()
                chunk.forEach { batch.delete(it.reference) }
                batch.commit().await()
            }

            // 3. Delete spotlights and public profile
            val pubRef = publicProfilesCol().document(uid)
            val trackSpotRef = pubRef.collection("spotlights").document("track")
            val folderSpotRef = pubRef.collection("spotlights").document("folder")
            if (trackSpotRef.get().await().exists()) {
                trackSpotRef.delete().await()
            }
            if (folderSpotRef.get().await().exists()) {
                folderSpotRef.delete().await()
            }
            if (pubRef.get().await().exists()) {
                pubRef.delete().await()
            }

            // 4. Clean up outgoing follow links created by this user
            val followsSnap = runCatching {
                followsCol().whereEqualTo("followerUid", uid).get().await()
            }.getOrNull()
            followsSnap?.documents?.chunked(400)?.forEach { chunk ->
                val batch = db.batch()
                chunk.forEach { batch.delete(it.reference) }
                batch.commit().await()
            }

            // 5. Clean up any account appeals submitted by this user
            val appealsSnap = db.collection("appeals").whereEqualTo("userId", uid).get().await()
            appealsSnap.documents.chunked(400).forEach { chunk ->
                val batch = db.batch()
                chunk.forEach { batch.delete(it.reference) }
                batch.commit().await()
            }

            // 6. Clean up blocks created by this user
            val blocksSnap = runCatching {
                blocksCol().whereEqualTo("blockerUid", uid).get().await()
            }.getOrNull()
            blocksSnap?.documents?.chunked(400)?.forEach { chunk ->
                val batch = db.batch()
                chunk.forEach { batch.delete(it.reference) }
                batch.commit().await()
            }

            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, "publicProfiles/$userId")
            Result.failure(e)
        }
    }

    private suspend fun resolveSocialMentionUids(
        text: String,
        senderUid: String,
        profilesByUid: Map<String, PublicProfile>,
        allowedUids: Set<String>? = null
    ): List<String> {
        val handles = MentionParser.extractMentionedUsernames(text)
        if (handles.isEmpty()) return emptyList()
        val resolved = MentionParser.resolveMentionRecipients(
            text = text,
            profilesByUid = profilesByUid,
            senderUid = senderUid,
            allowedUids = allowedUids
        ).map { it.userId }.toMutableSet()

        val cachedHandles = profilesByUid.values
            .asSequence()
            .filter { allowedUids == null || it.userId in allowedUids }
            .map { it.username.trim().lowercase() }
            .filter { it.isNotBlank() }
            .toSet()
        for (handle in handles) {
            if (handle in cachedHandles) continue
            val hit = runCatching {
                publicProfilesCol()
                    .whereEqualTo("username", handle)
                    .limit(1)
                    .get()
                    .await()
                    .toObjects(PublicProfile::class.java)
                    .firstOrNull()
            }.getOrNull()
            if (hit != null &&
                hit.userId.isNotBlank() &&
                hit.userId != senderUid &&
                (allowedUids == null || hit.userId in allowedUids)
            ) {
                resolved.add(hit.userId)
            }
        }
        return resolved.toList()
    }

    private fun filterAllowedMentionUsernames(
        text: String,
        allowedUsernames: Set<String>
    ): List<String> {
        if (allowedUsernames.isEmpty()) return emptyList()
        val normalized = allowedUsernames
            .asSequence()
            .map { it.trim().removePrefix("@").lowercase() }
            .filter { it.isNotBlank() }
            .toSet()
        if (normalized.isEmpty()) return emptyList()
        return MentionParser.extractMentionedUsernames(text).filter { it in normalized }
    }

    private fun unwrapFirestoreException(error: Throwable): FirebaseFirestoreException? =
        generateSequence(error) { it.cause }
            .filterIsInstance<FirebaseFirestoreException>()
            .firstOrNull()

    companion object {
        val EXACT_USERNAME_REGEX = Regex("^[a-z0-9_]{3,20}$")

        suspend fun dispatchMentionAlerts(
            db: FirebaseFirestore,
            auth: FirebaseAuth,
            senderUid: String,
            senderUsername: String,
            senderDisplayName: String,
            recipientUids: List<String>,
            sourceType: MentionSourceType,
            sourceId: String,
            secondaryId: String = "",
            tertiaryId: String = "",
            sourceTitle: String = "",
            previewText: String
        ) {
            if (auth.currentUser?.uid != senderUid) return
            val validSourceId = sourceId.trim().take(128)
            if (validSourceId.isBlank()) return
            val targets = recipientUids.asSequence()
                .map { it.trim() }
                .filter { it.isNotBlank() && it != senderUid }
                .distinct()
                .take(10)
                .toList()
            if (targets.isEmpty()) return

            val cleanUsername = senderUsername.trim().lowercase().take(20)
            val cleanDisplayName = senderDisplayName.trim()
                .ifBlank { cleanUsername }
                .ifBlank { "Artist" }
                .take(40)
            val cleanSecondary = secondaryId.trim().take(128)
            val cleanTertiary = tertiaryId.trim().take(128)
            val cleanTitle = sourceTitle.trim().take(120)
            val cleanPreview = previewText.trim()
                .ifBlank { "Mentioned you" }
                .take(300)

            val alertsCol = db.collection("mentionAlerts")
            for (recipientUid in targets) {
                runCatching {
                    alertsCol.document().set(
                        mapOf(
                            "recipientUid" to recipientUid,
                            "senderUid" to senderUid,
                            "senderUsername" to cleanUsername,
                            "senderDisplayName" to cleanDisplayName,
                            "sourceType" to sourceType.key,
                            "sourceId" to validSourceId,
                            "secondaryId" to cleanSecondary,
                            "tertiaryId" to cleanTertiary,
                            "sourceTitle" to cleanTitle,
                            "previewText" to cleanPreview,
                            "read" to false,
                            "createdAt" to FieldValue.serverTimestamp()
                        )
                    ).await()
                }
            }
        }
    }
}
