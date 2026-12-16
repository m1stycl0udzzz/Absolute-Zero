package com.example.data.repository

import com.example.data.firebase.OperationType
import com.example.data.firebase.handleFirestoreError
import com.example.data.local.GuestStudioStore
import com.example.data.model.CollabActivityItem
import com.example.data.model.CollabChatMessageItem
import com.example.data.model.CollabCommentItem
import com.example.data.model.CollabInviteItem
import com.example.data.model.CollabPresenceItem
import com.example.data.model.CollabProjectItem
import com.example.data.model.CollabRole
import com.example.data.model.CollabScopeType
import com.example.data.model.CollabSuggestionItem
import com.example.data.model.CommentTargetType
import com.example.data.model.MentionParser
import com.example.data.model.MentionSourceType
import com.example.data.model.ProjectFolder
import com.example.data.model.PublicProfile
import com.example.data.model.RequestStatus
import com.example.data.model.SuggestionStatus
import com.example.data.model.TrackItem
import com.example.data.model.UserSettings
import com.example.data.model.collabInviteDocId
import com.example.data.model.folderCollabId
import com.example.data.model.normalizeBlacklistUsername
import com.example.data.model.trackCollabId
import com.example.export.SuggestionPatcher
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.firebase.firestore.DocumentReference
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.WriteBatch
import com.google.firebase.firestore.snapshots
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await

class CollabRepository(
    private val db: FirebaseFirestore,
    private val auth: FirebaseAuth = Firebase.auth
) {
    private fun requireSignedIn(expectedUserId: String): String {
        val uid = auth.currentUser?.uid
            ?: throw IllegalStateException("User must be signed in before accessing collaboration.")
        check(uid == expectedUserId) { "Signed-in user mismatch." }
        return uid
    }

    private fun collabProjectsCol() = db.collection("collabProjects")
    private fun collabInvitesCol() = db.collection("collabInvites")
    private fun folderDoc(ownerId: String, folderId: String) =
        db.collection("users").document(ownerId).collection("folders").document(folderId)

    private fun trackDoc(ownerId: String, trackId: String) =
        db.collection("users").document(ownerId).collection("tracks").document(trackId)

    fun observeCollabProjects(userId: String): Flow<List<CollabProjectItem>> {
        if (userId.isBlank() || userId == GuestStudioStore.GUEST_UID) return flowOf(emptyList())
        return collabProjectsCol()
            .whereArrayContains("memberUids", userId)
            .snapshots()
            .map { snap ->
                snap.toObjects(CollabProjectItem::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
            }
            .catch { error ->
                val firestoreError = unwrapFirestoreException(error)
                if (firestoreError == null && error is CancellationException) throw error
                if (auth.currentUser?.uid == userId) {
                    handleFirestoreError(firestoreError ?: error, OperationType.LIST, "collabProjects")
                }
                emit(emptyList())
            }
    }

    fun observeCollabInvites(userId: String): Flow<List<CollabInviteItem>> {
        if (userId.isBlank() || userId == GuestStudioStore.GUEST_UID) return flowOf(emptyList())
        return collabInvitesCol()
            .whereArrayContains("viewerUids", userId)
            .snapshots()
            .map { snap ->
                snap.toObjects(CollabInviteItem::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
            }
            .catch { error ->
                val firestoreError = unwrapFirestoreException(error)
                if (firestoreError == null && error is CancellationException) throw error
                if (auth.currentUser?.uid == userId) {
                    handleFirestoreError(firestoreError ?: error, OperationType.LIST, "collabInvites")
                }
                emit(emptyList())
            }
    }

    fun observeSharedFolders(
        ownerIds: List<String>,
        currentUserId: String
    ): Flow<List<ProjectFolder>> {
        if (currentUserId == GuestStudioStore.GUEST_UID) return flowOf(emptyList())
        val distinctOwners = ownerIds.filter { it.isNotBlank() && it != currentUserId }.distinct()
        if (distinctOwners.isEmpty()) return flowOf(emptyList())
        val flows = distinctOwners.map { ownerId ->
            db.collection("users").document(ownerId).collection("folders")
                .whereArrayContains("collaboratorUids", currentUserId)
                .snapshots()
                .map { snap ->
                    snap.toObjects(ProjectFolder::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                }
                .catch { error ->
                    val firestoreError = unwrapFirestoreException(error)
                    if (firestoreError == null && error is CancellationException) throw error
                    if (auth.currentUser?.uid == currentUserId) {
                        handleFirestoreError(firestoreError ?: error, OperationType.LIST, "users/$ownerId/folders")
                    }
                    emit(emptyList())
                }
        }
        return combine(flows) { arrays ->
            arrays.flatMap { it }.sortedByDescending { it.updatedAt?.toDate()?.time ?: 0L }
        }
    }

    fun observeSharedTracks(
        ownerIds: List<String>,
        currentUserId: String
    ): Flow<List<TrackItem>> {
        if (currentUserId == GuestStudioStore.GUEST_UID) return flowOf(emptyList())
        val distinctOwners = ownerIds.filter { it.isNotBlank() && it != currentUserId }.distinct()
        if (distinctOwners.isEmpty()) return flowOf(emptyList())
        val flows = distinctOwners.map { ownerId ->
            db.collection("users").document(ownerId).collection("tracks")
                .whereArrayContains("collaboratorUids", currentUserId)
                .snapshots()
                .map { snap ->
                    snap.toObjects(TrackItem::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                }
                .catch { error ->
                    val firestoreError = unwrapFirestoreException(error)
                    if (firestoreError == null && error is CancellationException) throw error
                    if (auth.currentUser?.uid == currentUserId) {
                        handleFirestoreError(firestoreError ?: error, OperationType.LIST, "users/$ownerId/tracks")
                    }
                    emit(emptyList())
                }
        }
        return combine(flows) { arrays ->
            arrays.flatMap { it }.sortedBy { it.orderIndex }
        }
    }

    suspend fun findPublicProfileByUsername(
        rawUsername: String,
        currentUserId: String
    ): Result<PublicProfile> {
        val clean = normalizeBlacklistUsername(rawUsername)
        return try {
            val uid = requireSignedIn(currentUserId)
            require(clean.length in 2..20) { "Enter a valid @username (2–20 characters)." }
            val querySnap = db.collection("publicProfiles")
                .whereEqualTo("username", clean)
                .limit(1)
                .get()
                .await()
            val profile = querySnap.toObjects(PublicProfile::class.java).firstOrNull()
                ?: throw IllegalArgumentException("No artist found with @$clean.")
            require(profile.userId != uid) { "You cannot invite yourself." }
            Result.success(profile)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun fetchSharedFolderBundle(
        ownerId: String,
        folderId: String,
        currentUserId: String
    ): Result<Pair<ProjectFolder?, List<TrackItem>>> {
        return try {
            val uid = requireSignedIn(currentUserId)
            val fSnap = folderDoc(ownerId, folderId).get().await()
            val folder = if (fSnap.exists()) {
                fSnap.toObject(ProjectFolder::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
            } else null

            val queriedTracks = db.collection("users").document(ownerId).collection("tracks")
                .whereArrayContains("collaboratorUids", uid)
                .get()
                .await()
                .toObjects(TrackItem::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                .filter { it.folderId == folderId }

            val fCollabSnap = runCatching { collabProjectsCol().document(folderCollabId(ownerId, folderId)).get().await() }.getOrNull()
            val collabTrackIds = (fCollabSnap?.get("trackIds") as? List<*>)?.mapNotNull { it?.toString() }.orEmpty()
            val missingIds = collabTrackIds.filter { tid -> queriedTracks.none { it.id == tid } }
            val extraTracks = mutableListOf<TrackItem>()
            val folderRole = folder?.roleFor(uid)?.key
            for (tid in missingIds) {
                val tSnap = runCatching { trackDoc(ownerId, tid).get().await() }.getOrNull()
                if (tSnap?.exists() == true) {
                    val t = tSnap.toObject(TrackItem::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                    if (t != null && t.folderId == folderId) {
                        extraTracks.add(t)
                        if (uid !in t.collaboratorUids && !folderRole.isNullOrBlank()) {
                            runCatching {
                                trackDoc(ownerId, tid).update(
                                    mapOf(
                                        "collaboratorUids" to FieldValue.arrayUnion(uid),
                                        "collabRoles.$uid" to folderRole,
                                        "updatedAt" to FieldValue.serverTimestamp()
                                    )
                                ).await()
                            }
                        }
                    }
                }
            }

            val allTracks = (queriedTracks + extraTracks)
                .distinctBy { it.id }
                .sortedBy { it.orderIndex }
            Result.success(folder to allTracks)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun fetchSharedTrackWithFolder(
        ownerId: String,
        trackId: String,
        currentUserId: String
    ): Result<Pair<TrackItem?, ProjectFolder?>> {
        return try {
            val uid = requireSignedIn(currentUserId)
            val tSnap = trackDoc(ownerId, trackId).get().await()
            val track = if (tSnap.exists()) {
                tSnap.toObject(TrackItem::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
            } else null
            val folder = if (track != null && track.folderId.isNotBlank()) {
                runCatching {
                    val fSnap = folderDoc(ownerId, track.folderId).get().await()
                    if (fSnap.exists()) {
                        fSnap.toObject(ProjectFolder::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                    } else null
                }.getOrNull()
            } else null
            if (track != null && folder != null && uid !in track.collaboratorUids) {
                val folderRole = folder.roleFor(uid)?.key
                if (!folderRole.isNullOrBlank()) {
                    runCatching {
                        trackDoc(ownerId, trackId).update(
                            mapOf(
                                "collaboratorUids" to FieldValue.arrayUnion(uid),
                                "collabRoles.$uid" to folderRole,
                                "updatedAt" to FieldValue.serverTimestamp()
                            )
                        ).await()
                    }
                }
            }
            Result.success(track to folder)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    fun observeComments(collabId: String, currentUserId: String): Flow<List<CollabCommentItem>> {
        if (collabId.isBlank() || currentUserId == GuestStudioStore.GUEST_UID) return flowOf(emptyList())
        return collabProjectsCol().document(collabId).collection("comments")
            .whereArrayContains("memberUids", currentUserId)
            .snapshots()
            .map { snap ->
                snap.toObjects(CollabCommentItem::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                    .sortedBy { it.createdAt?.toDate()?.time ?: Long.MAX_VALUE }
            }
            .catch { error ->
                val firestoreError = unwrapFirestoreException(error)
                if (firestoreError == null && error is CancellationException) throw error
                emit(emptyList())
            }
    }

    fun observeTeamMessages(collabId: String, currentUserId: String): Flow<List<CollabChatMessageItem>> {
        if (collabId.isBlank() || currentUserId == GuestStudioStore.GUEST_UID) return flowOf(emptyList())
        return collabProjectsCol().document(collabId).collection("messages")
            .whereArrayContains("memberUids", currentUserId)
            .snapshots()
            .map { snap ->
                snap.toObjects(CollabChatMessageItem::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                    .sortedBy { it.createdAt?.toDate()?.time ?: Long.MAX_VALUE }
            }
            .catch { error ->
                val firestoreError = unwrapFirestoreException(error)
                if (firestoreError == null && error is CancellationException) throw error
                emit(emptyList())
            }
    }

    fun observeSuggestions(collabId: String, currentUserId: String): Flow<List<CollabSuggestionItem>> {
        if (collabId.isBlank() || currentUserId == GuestStudioStore.GUEST_UID) return flowOf(emptyList())
        return collabProjectsCol().document(collabId).collection("suggestions")
            .whereArrayContains("memberUids", currentUserId)
            .snapshots()
            .map { snap ->
                snap.toObjects(CollabSuggestionItem::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                    .sortedWith(
                        compareBy<CollabSuggestionItem> { if (it.isOpen()) 0 else 1 }
                            .thenByDescending { it.createdAt?.toDate()?.time ?: Long.MAX_VALUE }
                    )
            }
            .catch { error ->
                val firestoreError = unwrapFirestoreException(error)
                if (firestoreError == null && error is CancellationException) throw error
                emit(emptyList())
            }
    }

    fun observeActivity(collabId: String, currentUserId: String): Flow<List<CollabActivityItem>> {
        if (collabId.isBlank() || currentUserId == GuestStudioStore.GUEST_UID) return flowOf(emptyList())
        return collabProjectsCol().document(collabId).collection("activity")
            .whereArrayContains("memberUids", currentUserId)
            .snapshots()
            .map { snap ->
                snap.toObjects(CollabActivityItem::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                    .sortedByDescending { it.createdAt?.toDate()?.time ?: Long.MAX_VALUE }
            }
            .catch { error ->
                val firestoreError = unwrapFirestoreException(error)
                if (firestoreError == null && error is CancellationException) throw error
                emit(emptyList())
            }
    }

    fun observePresence(collabId: String, currentUserId: String): Flow<List<CollabPresenceItem>> {
        if (collabId.isBlank() || currentUserId == GuestStudioStore.GUEST_UID) return flowOf(emptyList())
        return collabProjectsCol().document(collabId).collection("presence")
            .snapshots()
            .map { snap ->
                snap.toObjects(CollabPresenceItem::class.java)
                    .filter { it.userId.isNotBlank() }
                    .sortedByDescending { it.lastSeenMs }
            }
            .catch { error ->
                val firestoreError = unwrapFirestoreException(error)
                if (firestoreError == null && error is CancellationException) throw error
                emit(emptyList())
            }
    }

    suspend fun publishPresence(
        collabId: String,
        mySettings: UserSettings,
        scopeType: String,
        trackId: String = "",
        trackTitle: String = ""
    ): Result<Unit> {
        if (collabId.isBlank() || mySettings.userId == GuestStudioStore.GUEST_UID) return Result.success(Unit)
        val uid = auth.currentUser?.uid ?: return Result.success(Unit)
        if (uid != mySettings.userId) return Result.success(Unit)
        val docRef = collabProjectsCol().document(collabId).collection("presence").document(uid)
        val cleanScope = if (scopeType == CollabScopeType.TRACK) CollabScopeType.TRACK else CollabScopeType.FOLDER
        val safeTrackId = if (cleanScope == CollabScopeType.TRACK) trackId.trim().take(128) else ""
        val safeTrackTitle = if (cleanScope == CollabScopeType.TRACK) trackTitle.trim().take(80) else ""
        val payload = mutableMapOf<String, Any>(
            "userId" to uid,
            "displayName" to mySettings.effectiveTitle().take(40),
            "username" to normalizeBlacklistUsername(mySettings.username).take(20),
            "scopeType" to cleanScope,
            "trackId" to safeTrackId,
            "trackTitle" to safeTrackTitle,
            "lastSeenMs" to System.currentTimeMillis()
        )
        if (mySettings.avatarData.isNotBlank() && mySettings.avatarData.length <= 240000) {
            payload["avatarData"] = mySettings.avatarData
        }
        return try {
            docRef.set(payload).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            Result.success(Unit)
        }
    }

    suspend fun clearPresence(collabId: String, currentUserId: String) {
        if (collabId.isBlank() || currentUserId == GuestStudioStore.GUEST_UID) return
        val uid = auth.currentUser?.uid ?: return
        if (uid != currentUserId) return
        runCatching {
            collabProjectsCol().document(collabId).collection("presence").document(uid).delete().await()
        }
    }

    suspend fun inviteFriendToCollab(
        ownerId: String,
        scopeType: String,
        folderId: String,
        trackId: String,
        projectTitle: String,
        ownerName: String,
        ownerUsername: String,
        trackIdsInFolder: List<String>,
        mySettings: UserSettings,
        target: PublicProfile,
        role: CollabRole
    ): Result<Unit> {
        val collabId = if (scopeType == CollabScopeType.FOLDER) {
            folderCollabId(ownerId, folderId)
        } else {
            trackCollabId(ownerId, trackId)
        }
        val projRef = collabProjectsCol().document(collabId)
        val inviteRef = collabInvitesCol().document(collabInviteDocId(collabId, target.userId))
        return try {
            val uid = requireSignedIn(mySettings.userId)
            require(role != CollabRole.HOST) { "Cannot invite as Host." }
            require(target.userId.isNotBlank() && target.userId != ownerId) { "Invalid friend selected." }

            val projSnap = projRef.get().await()
            val existingProj = if (projSnap.exists()) {
                projSnap.toObject(CollabProjectItem::class.java)
            } else null

            val cleanTargetUsername = normalizeBlacklistUsername(target.username)
            if (existingProj != null) {
                require(target.userId !in existingProj.bannedUids &&
                    (cleanTargetUsername.isEmpty() || cleanTargetUsername !in existingProj.blacklistedUsernames)) {
                    "@${target.username.ifBlank { target.displayName }} is banned or blacklisted from this project."
                }
                if (target.userId in existingProj.memberUids) {
                    return updateMemberRole(existingProj, target.userId, role, uid)
                }
            }

            val existingInviteSnap = inviteRef.get().await()
            val safeTitle = projectTitle.trim().ifEmpty { "Untitled" }.take(80)
            val safeOwnerName = ownerName.trim().ifEmpty { ownerUsername.ifBlank { "Host" } }.take(40)
            val safeOwnerHandle = normalizeBlacklistUsername(ownerUsername).take(20)

            val refreshedFolderTrackIds = if (scopeType == CollabScopeType.FOLDER) {
                val queried = runCatching {
                    if (uid == ownerId) {
                        db.collection("users").document(ownerId).collection("tracks")
                            .whereEqualTo("folderId", folderId)
                            .get()
                            .await()
                            .documents
                            .map { it.id }
                    } else {
                        db.collection("users").document(ownerId).collection("tracks")
                            .whereArrayContains("collaboratorUids", uid)
                            .get()
                            .await()
                            .toObjects(TrackItem::class.java)
                            .filter { it.folderId == folderId }
                            .map { it.id }
                    }
                }.getOrNull().orEmpty()
                (queried.ifEmpty { trackIdsInFolder }).filter { it.isNotBlank() }.distinct().take(100)
            } else {
                listOf(trackId).filter { it.isNotBlank() }
            }

            val batch = db.batch()
            if (!projSnap.exists()) {
                val initialMembers = if (uid == ownerId) listOf(ownerId) else listOf(ownerId, uid).distinct()
                val initialRoleMap = if (uid == ownerId) emptyMap() else mapOf(uid to CollabRole.ADMIN.key)
                batch.set(
                    projRef,
                    mapOf(
                        "ownerId" to ownerId,
                        "scopeType" to scopeType,
                        "folderId" to folderId,
                        "trackId" to if (scopeType == CollabScopeType.TRACK) trackId else "",
                        "trackIds" to refreshedFolderTrackIds,
                        "title" to safeTitle,
                        "ownerName" to safeOwnerName,
                        "ownerUsername" to safeOwnerHandle,
                        "memberUids" to initialMembers,
                        "roleMap" to initialRoleMap,
                        "bannedUids" to emptyList<String>(),
                        "blacklistedUsernames" to emptyList<String>(),
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
            } else {
                val updates = mutableMapOf<String, Any>("title" to safeTitle, "updatedAt" to FieldValue.serverTimestamp())
                if (scopeType == CollabScopeType.FOLDER) {
                    updates["trackIds"] = refreshedFolderTrackIds
                }
                batch.update(projRef, updates)
            }

            val viewers = listOf(ownerId, uid, target.userId).distinct()
            if (!existingInviteSnap.exists()) {
                batch.set(
                    inviteRef,
                    mapOf(
                        "collabId" to collabId,
                        "scopeType" to scopeType,
                        "folderId" to folderId,
                        "trackId" to if (scopeType == CollabScopeType.TRACK) trackId else "",
                        "projectTitle" to safeTitle,
                        "ownerId" to ownerId,
                        "ownerName" to safeOwnerName,
                        "ownerUsername" to safeOwnerHandle,
                        "fromUserId" to uid,
                        "fromUsername" to normalizeBlacklistUsername(mySettings.username).take(20),
                        "fromDisplayName" to mySettings.effectiveTitle().take(40),
                        "toUserId" to target.userId,
                        "toUsername" to cleanTargetUsername.take(20),
                        "toDisplayName" to target.effectiveTitle().take(40),
                        "viewerUids" to viewers,
                        "role" to role.key,
                        "status" to RequestStatus.PENDING.key,
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
            } else {
                batch.update(
                    inviteRef,
                    mapOf(
                        "fromUserId" to uid,
                        "fromUsername" to normalizeBlacklistUsername(mySettings.username).take(20),
                        "fromDisplayName" to mySettings.effectiveTitle().take(40),
                        "projectTitle" to safeTitle,
                        "viewerUids" to viewers,
                        "role" to role.key,
                        "status" to RequestStatus.PENDING.key,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
            }

            batch.commit().await()
            SocialRepository.dispatchMentionAlerts(
                db = db,
                auth = auth,
                senderUid = uid,
                senderUsername = normalizeBlacklistUsername(mySettings.username).take(20),
                senderDisplayName = mySettings.effectiveTitle().take(40),
                recipientUids = listOf(target.userId),
                sourceType = MentionSourceType.COLLAB_INVITE,
                sourceId = collabId,
                secondaryId = ownerId,
                tertiaryId = if (scopeType == CollabScopeType.TRACK) trackId else folderId,
                sourceTitle = safeTitle,
                previewText = "Invited you to collaborate as ${role.label}"
            )
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, inviteRef.path)
            Result.failure(e)
        }
    }

    suspend fun respondToCollabInvite(
        invite: CollabInviteItem,
        accept: Boolean,
        currentUserId: String
    ): Result<Unit> {
        val inviteRef = collabInvitesCol().document(invite.id)
        val projRef = collabProjectsCol().document(invite.collabId)
        return try {
            val uid = requireSignedIn(currentUserId)
            if (!accept) {
                inviteRef.update(
                    mapOf(
                        "status" to RequestStatus.DECLINED.key,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
                return Result.success(Unit)
            }

            val projSnap = projRef.get().await()
            val proj = projSnap.toObject(CollabProjectItem::class.java)
                ?: throw IllegalStateException("Project collaboration room was removed.")
            require(uid !in proj.bannedUids &&
                normalizeBlacklistUsername(invite.toUsername) !in proj.blacklistedUsernames) {
                "You cannot join because you were banned or blacklisted from this project."
            }

            val trackIdsToJoin = proj.trackIds.filter { it.isNotBlank() }.distinct()
            val batch = db.batch()
            batch.update(
                inviteRef,
                mapOf(
                    "status" to RequestStatus.ACCEPTED.key,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )
            batch.update(
                projRef,
                mapOf(
                    "memberUids" to FieldValue.arrayUnion(uid),
                    "roleMap.$uid" to invite.role,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )
            if (invite.scopeType == CollabScopeType.FOLDER) {
                batch.update(
                    folderDoc(invite.ownerId, invite.folderId),
                    mapOf(
                        "collaboratorUids" to FieldValue.arrayUnion(uid),
                        "collabRoles.$uid" to invite.role,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
                trackIdsToJoin.forEach { tid ->
                    batch.update(
                        trackDoc(invite.ownerId, tid),
                        mapOf(
                            "collaboratorUids" to FieldValue.arrayUnion(uid),
                            "collabRoles.$uid" to invite.role,
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                    )
                }
            } else {
                batch.update(
                    trackDoc(invite.ownerId, invite.trackId),
                    mapOf(
                        "collaboratorUids" to FieldValue.arrayUnion(uid),
                        "collabRoles.$uid" to invite.role,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
            }

            try {
                batch.commit().await()
            } catch (e: Exception) {
                val fsErr = unwrapFirestoreException(e)
                if (invite.scopeType == CollabScopeType.FOLDER &&
                    fsErr?.code == FirebaseFirestoreException.Code.NOT_FOUND
                ) {
                    // Fallback when a track ID in trackIds was deleted/stale: commit invite + project + folder, then sync surviving tracks.
                    val coreBatch = db.batch()
                    coreBatch.update(
                        inviteRef,
                        mapOf(
                            "status" to RequestStatus.ACCEPTED.key,
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                    )
                    coreBatch.update(
                        projRef,
                        mapOf(
                            "memberUids" to FieldValue.arrayUnion(uid),
                            "roleMap.$uid" to invite.role,
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                    )
                    coreBatch.update(
                        folderDoc(invite.ownerId, invite.folderId),
                        mapOf(
                            "collaboratorUids" to FieldValue.arrayUnion(uid),
                            "collabRoles.$uid" to invite.role,
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                    )
                    coreBatch.commit().await()

                    trackIdsToJoin.forEach { tid ->
                        runCatching {
                            trackDoc(invite.ownerId, tid).update(
                                mapOf(
                                    "collaboratorUids" to FieldValue.arrayUnion(uid),
                                    "collabRoles.$uid" to invite.role,
                                    "updatedAt" to FieldValue.serverTimestamp()
                                )
                            ).await()
                        }
                    }
                } else {
                    throw e
                }
            }

            val updatedProj = proj.copy(memberUids = (proj.memberUids + uid).distinct())
            runCatching { syncExistingDocsMemberUids(updatedProj) }
            val notifyUids = listOf(invite.ownerId, invite.fromUserId)
                .filter { it.isNotBlank() && it != uid }
                .distinct()
            if (notifyUids.isNotEmpty()) {
                val joinerName = invite.toDisplayName.ifBlank { invite.toUsername }.ifBlank { "Collaborator" }
                SocialRepository.dispatchMentionAlerts(
                    db = db,
                    auth = auth,
                    senderUid = uid,
                    senderUsername = normalizeBlacklistUsername(invite.toUsername).take(20),
                    senderDisplayName = joinerName.take(40),
                    recipientUids = notifyUids,
                    sourceType = MentionSourceType.COLLAB_ACCEPTED,
                    sourceId = invite.collabId,
                    secondaryId = invite.ownerId,
                    tertiaryId = invite.trackId.ifBlank { invite.folderId },
                    sourceTitle = invite.projectTitle.ifBlank { proj.title },
                    previewText = "Joined “${invite.projectTitle.ifBlank { proj.title }}” as ${invite.collabRole().label}"
                )
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, inviteRef.path)
            Result.failure(e)
        }
    }

    suspend fun updateMemberRole(
        collab: CollabProjectItem,
        targetUid: String,
        newRole: CollabRole,
        currentUserId: String
    ): Result<Unit> {
        val projRef = collabProjectsCol().document(collab.id)
        return try {
            val uid = requireSignedIn(currentUserId)
            require(targetUid != collab.ownerId) { "Host role cannot be changed." }
            require(newRole != CollabRole.HOST) { "Cannot assign Host role." }
            val liveTrackIds = resolveLiveFolderTrackIds(collab, uid)
            val batch = db.batch()
            batch.update(
                projRef,
                mapOf(
                    "roleMap.$targetUid" to newRole.key,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )
            if (collab.scopeType == CollabScopeType.FOLDER) {
                batch.update(
                    folderDoc(collab.ownerId, collab.folderId),
                    mapOf(
                        "collabRoles.$targetUid" to newRole.key,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
                liveTrackIds.forEach { tid ->
                    batch.update(
                        trackDoc(collab.ownerId, tid),
                        mapOf(
                            "collabRoles.$targetUid" to newRole.key,
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                    )
                }
            } else {
                batch.update(
                    trackDoc(collab.ownerId, collab.trackId),
                    mapOf(
                        "collabRoles.$targetUid" to newRole.key,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
            }
            batch.commit().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, projRef.path)
            Result.failure(e)
        }
    }

    suspend fun kickMember(
        collab: CollabProjectItem,
        targetUid: String,
        currentUserId: String
    ): Result<Unit> = removeOrModerateMember(
        collab = collab,
        targetUid = targetUid,
        banUsername = null,
        alsoBan = false,
        currentUserId = currentUserId
    )

    suspend fun banMember(
        collab: CollabProjectItem,
        targetUid: String,
        targetUsername: String,
        currentUserId: String
    ): Result<Unit> = removeOrModerateMember(
        collab = collab,
        targetUid = targetUid,
        banUsername = targetUsername,
        alsoBan = true,
        currentUserId = currentUserId
    )

    private suspend fun removeOrModerateMember(
        collab: CollabProjectItem,
        targetUid: String,
        banUsername: String?,
        alsoBan: Boolean,
        currentUserId: String
    ): Result<Unit> {
        val projRef = collabProjectsCol().document(collab.id)
        return try {
            requireSignedIn(currentUserId)
            require(targetUid != collab.ownerId) { "Cannot kick or ban the Host." }
            val nextMembers = collab.memberUids.filter { it != targetUid }
            val batch = db.batch()
            val projUpdates = mutableMapOf<String, Any>(
                "memberUids" to nextMembers,
                "roleMap.$targetUid" to FieldValue.delete(),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            if (alsoBan) {
                projUpdates["bannedUids"] = FieldValue.arrayUnion(targetUid)
                val cleanUser = normalizeBlacklistUsername(banUsername.orEmpty())
                if (cleanUser.isNotEmpty()) {
                    projUpdates["blacklistedUsernames"] = FieldValue.arrayUnion(cleanUser)
                }
            }
            batch.update(projRef, projUpdates)
            removeMemberFromTargetResources(batch, collab, targetUid)

            val invRef = collabInvitesCol().document(collabInviteDocId(collab.id, targetUid))
            val invSnap = runCatching { invRef.get().await() }.getOrNull()
            if (invSnap?.exists() == true && invSnap.getString("status") == RequestStatus.PENDING.key) {
                batch.update(
                    invRef,
                    mapOf(
                        "status" to RequestStatus.REVOKED.key,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
            }

            queueMemberUidsSync(batch, collab.id, nextMembers, currentUserId)
            batch.commit().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, projRef.path)
            Result.failure(e)
        }
    }

    suspend fun blacklistUsername(
        collab: CollabProjectItem,
        rawUsername: String,
        profilesByUid: Map<String, PublicProfile>,
        pendingInvites: List<CollabInviteItem>,
        currentUserId: String
    ): Result<Unit> {
        val projRef = collabProjectsCol().document(collab.id)
        return try {
            requireSignedIn(currentUserId)
            val clean = normalizeBlacklistUsername(rawUsername)
            require(clean.length >= 2 && clean.length <= 20) { "Enter a valid @username to blacklist." }
            require(clean != normalizeBlacklistUsername(collab.ownerUsername)) {
                "Cannot blacklist the Host."
            }

            // Look up active member UID(s) or profile matching this username
            var matchedProfile = profilesByUid.values.firstOrNull {
                normalizeBlacklistUsername(it.username) == clean
            }
            if (matchedProfile == null) {
                val querySnap = db.collection("publicProfiles")
                    .whereEqualTo("username", clean)
                    .limit(1)
                    .get()
                    .await()
                matchedProfile = querySnap.toObjects(PublicProfile::class.java).firstOrNull()
            }
            val matchedUid = matchedProfile?.userId?.takeIf { it.isNotBlank() && it != collab.ownerId }
            val isActiveMember = matchedUid != null && matchedUid in collab.memberUids
            val nextMembers = if (isActiveMember) {
                collab.memberUids.filter { it != matchedUid }
            } else collab.memberUids

            val batch = db.batch()
            val projUpdates = mutableMapOf<String, Any>(
                "blacklistedUsernames" to FieldValue.arrayUnion(clean),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            if (matchedUid != null) {
                projUpdates["bannedUids"] = FieldValue.arrayUnion(matchedUid)
                if (isActiveMember) {
                    projUpdates["memberUids"] = nextMembers
                    projUpdates["roleMap.$matchedUid"] = FieldValue.delete()
                    removeMemberFromTargetResources(batch, collab, matchedUid)
                    queueMemberUidsSync(batch, collab.id, nextMembers, currentUserId)
                }
            }
            batch.update(projRef, projUpdates)

            pendingInvites.filter {
                it.collabId == collab.id &&
                    it.inviteStatus() == RequestStatus.PENDING &&
                    normalizeBlacklistUsername(it.toUsername) == clean
            }.forEach { inv ->
                batch.update(
                    collabInvitesCol().document(inv.id),
                    mapOf(
                        "status" to RequestStatus.REVOKED.key,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
            }

            batch.commit().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, projRef.path)
            Result.failure(e)
        }
    }

    suspend fun removeBlacklistEntry(
        collab: CollabProjectItem,
        uidToUnban: String?,
        usernameToRemove: String?,
        currentUserId: String
    ): Result<Unit> {
        val projRef = collabProjectsCol().document(collab.id)
        return try {
            requireSignedIn(currentUserId)
            val updates = mutableMapOf<String, Any>("updatedAt" to FieldValue.serverTimestamp())
            if (!uidToUnban.isNullOrBlank()) {
                updates["bannedUids"] = FieldValue.arrayRemove(uidToUnban)
            }
            val cleanUser = normalizeBlacklistUsername(usernameToRemove.orEmpty())
            if (cleanUser.isNotBlank()) {
                updates["blacklistedUsernames"] = FieldValue.arrayRemove(cleanUser)
            }
            projRef.update(updates).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, projRef.path)
            Result.failure(e)
        }
    }

    suspend fun leaveCollab(
        collab: CollabProjectItem,
        currentUserId: String
    ): Result<Unit> {
        val projRef = collabProjectsCol().document(collab.id)
        return try {
            val uid = requireSignedIn(currentUserId)
            require(uid != collab.ownerId) { "Host cannot leave their own project." }
            val nextMembers = collab.memberUids.filter { it != uid }
            val batch = db.batch()
            batch.update(
                projRef,
                mapOf(
                    "memberUids" to nextMembers,
                    "roleMap.$uid" to FieldValue.delete(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )
            removeMemberFromTargetResources(batch, collab, uid)
            batch.commit().await()
            runCatching {
                projRef.collection("presence").document(uid).delete().await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, projRef.path)
            Result.failure(e)
        }
    }

    suspend fun addComment(
        collab: CollabProjectItem,
        targetType: String,
        folderId: String,
        trackId: String,
        structureLabel: String,
        structureIndex: Int,
        lineStart: Int,
        lineEnd: Int,
        quotedText: String,
        text: String,
        imageData: String = "",
        mySettings: UserSettings,
        myRole: CollabRole,
        profilesByUid: Map<String, PublicProfile> = emptyMap()
    ): Result<Unit> {
        val projRef = collabProjectsCol().document(collab.id)
        val commentRef = projRef.collection("comments").document()
        return try {
            val uid = requireSignedIn(mySettings.userId)
            require(myRole.canComment) { "Viewers have read-only access and cannot post comments." }
            val cleanText = text.trim().take(1000)
            val cleanImage = imageData.trim().take(240000)
            require(cleanText.isNotEmpty() || cleanImage.isNotEmpty()) { "Please write a comment or attach a photo." }

            val projSnap = projRef.get().await()
            val members = if (projSnap.exists()) {
                (projSnap.get("memberUids") as? List<*>)?.mapNotNull { it?.toString() }
                    ?.takeIf { it.isNotEmpty() } ?: listOf(collab.ownerId)
            } else {
                listOf(collab.ownerId)
            }
            val cleanUsername = normalizeBlacklistUsername(mySettings.username).take(20)
            val cleanDisplay = mySettings.effectiveTitle().take(40)
            val batch = db.batch()
            if (!projSnap.exists()) {
                require(uid == collab.ownerId) { "Collaboration room does not exist yet." }
                batch.set(
                    projRef,
                    mapOf(
                        "ownerId" to collab.ownerId,
                        "scopeType" to collab.scopeType,
                        "folderId" to collab.folderId,
                        "trackId" to collab.trackId,
                        "trackIds" to collab.trackIds,
                        "title" to collab.title.ifBlank { "Untitled" }.take(80),
                        "ownerName" to collab.ownerName.ifBlank { mySettings.effectiveTitle() }.take(40),
                        "ownerUsername" to collab.ownerUsername.ifBlank { cleanUsername }.take(20),
                        "memberUids" to listOf(collab.ownerId),
                        "roleMap" to emptyMap<String, String>(),
                        "bannedUids" to emptyList<String>(),
                        "blacklistedUsernames" to emptyList<String>(),
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
            }
            val commentPayload = mutableMapOf<String, Any>(
                "collabId" to collab.id,
                "targetType" to targetType,
                "folderId" to folderId,
                "trackId" to trackId,
                "structureLabel" to structureLabel.take(40),
                "structureIndex" to structureIndex.toLong().coerceIn(-1L, 500L),
                "lineStart" to lineStart.toLong().coerceIn(0L, 10000L),
                "lineEnd" to lineEnd.toLong().coerceIn(0L, 10000L),
                "quotedText" to quotedText.take(300),
                "authorId" to uid,
                "authorUsername" to cleanUsername,
                "authorDisplayName" to cleanDisplay,
                "authorRole" to myRole.key,
                "text" to cleanText,
                "resolved" to false,
                "memberUids" to members,
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            if (cleanImage.isNotEmpty()) {
                commentPayload["imageData"] = cleanImage
            }
            batch.set(commentRef, commentPayload)
            batch.commit().await()

            val mentionedRecipients = resolveCollabMentionRecipientUids(
                text = cleanText,
                senderUid = uid,
                members = members.toSet(),
                profilesByUid = profilesByUid
            )
            if (mentionedRecipients.isNotEmpty()) {
                SocialRepository.dispatchMentionAlerts(
                    db = db,
                    auth = auth,
                    senderUid = uid,
                    senderUsername = cleanUsername,
                    senderDisplayName = cleanDisplay,
                    recipientUids = mentionedRecipients,
                    sourceType = MentionSourceType.COLLAB_COMMENT,
                    sourceId = collab.id,
                    secondaryId = collab.ownerId,
                    tertiaryId = trackId.ifBlank { folderId },
                    sourceTitle = collab.title,
                    previewText = cleanText.ifBlank { "Photo" }
                )
            }

            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, commentRef.path)
            Result.failure(e)
        }
    }

    suspend fun toggleResolveComment(
        collabId: String,
        commentId: String,
        resolved: Boolean,
        currentUserId: String
    ): Result<Unit> {
        val docRef = collabProjectsCol().document(collabId).collection("comments").document(commentId)
        return try {
            requireSignedIn(currentUserId)
            docRef.update(
                mapOf(
                    "resolved" to resolved,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, docRef.path)
            Result.failure(e)
        }
    }

    suspend fun deleteComment(
        collabId: String,
        commentId: String,
        currentUserId: String
    ): Result<Unit> {
        val docRef = collabProjectsCol().document(collabId).collection("comments").document(commentId)
        return try {
            requireSignedIn(currentUserId)
            docRef.delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, docRef.path)
            Result.failure(e)
        }
    }

    suspend fun sendTeamMessage(
        collab: CollabProjectItem,
        text: String,
        mySettings: UserSettings,
        myRole: CollabRole,
        imageData: String = "",
        profilesByUid: Map<String, PublicProfile> = emptyMap()
    ): Result<Unit> {
        val projRef = collabProjectsCol().document(collab.id)
        val msgRef = projRef.collection("messages").document()
        return try {
            val uid = requireSignedIn(mySettings.userId)
            require(myRole.canSendTeamChat) { "You do not have permission to send team messages." }
            val cleanText = text.trim().take(1000)
            val cleanImage = imageData.trim().take(240000)
            require(cleanText.isNotEmpty() || cleanImage.isNotEmpty()) { "Message cannot be empty." }
            val projSnap = projRef.get().await()
            val members = if (projSnap.exists()) {
                (projSnap.get("memberUids") as? List<*>)?.mapNotNull { it?.toString() }
                    ?.takeIf { it.isNotEmpty() } ?: collab.memberUids.ifEmpty { listOf(collab.ownerId) }
            } else {
                listOf(collab.ownerId)
            }
            val cleanUsername = normalizeBlacklistUsername(mySettings.username).take(20)
            val cleanDisplay = mySettings.effectiveTitle().take(40)
            val roleMapRaw = projSnap.get("roleMap") as? Map<*, *>
            val docRoleKey = when {
                uid == collab.ownerId -> CollabRole.HOST.key
                roleMapRaw?.get(uid) is String -> (roleMapRaw[uid] as String).trim().lowercase()
                    .takeIf { CollabRole.fromKey(it) != null } ?: myRole.key
                else -> myRole.key
            }
            val batch = db.batch()
            if (!projSnap.exists()) {
                require(uid == collab.ownerId) { "Collaboration room does not exist yet." }
                batch.set(
                    projRef,
                    mapOf(
                        "ownerId" to collab.ownerId,
                        "scopeType" to collab.scopeType,
                        "folderId" to collab.folderId,
                        "trackId" to collab.trackId,
                        "trackIds" to collab.trackIds,
                        "title" to collab.title.ifBlank { "Untitled" }.take(80),
                        "ownerName" to collab.ownerName.ifBlank { cleanDisplay }.take(40),
                        "ownerUsername" to collab.ownerUsername.ifBlank { cleanUsername }.take(20),
                        "memberUids" to listOf(collab.ownerId),
                        "roleMap" to emptyMap<String, String>(),
                        "bannedUids" to emptyList<String>(),
                        "blacklistedUsernames" to emptyList<String>(),
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
            }
            val msgPayload = mutableMapOf<String, Any>(
                "collabId" to collab.id,
                "senderId" to uid,
                "senderUsername" to cleanUsername,
                "senderDisplayName" to cleanDisplay,
                "senderRole" to docRoleKey,
                "text" to cleanText,
                "memberUids" to members,
                "createdAt" to FieldValue.serverTimestamp()
            )
            if (cleanImage.isNotEmpty()) {
                msgPayload["imageData"] = cleanImage
            }
            batch.set(msgRef, msgPayload)
            batch.commit().await()

            val mentionedRecipients = resolveCollabMentionRecipientUids(
                text = cleanText,
                senderUid = uid,
                members = members.toSet(),
                profilesByUid = profilesByUid
            )
            if (mentionedRecipients.isNotEmpty()) {
                SocialRepository.dispatchMentionAlerts(
                    db = db,
                    auth = auth,
                    senderUid = uid,
                    senderUsername = cleanUsername,
                    senderDisplayName = cleanDisplay,
                    recipientUids = mentionedRecipients,
                    sourceType = MentionSourceType.COLLAB_CHAT,
                    sourceId = collab.id,
                    secondaryId = collab.ownerId,
                    tertiaryId = collab.trackId.ifBlank { collab.folderId },
                    sourceTitle = collab.title,
                    previewText = cleanText.ifBlank { "Photo" }
                )
            }

            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, msgRef.path)
            Result.failure(e)
        }
    }

    suspend fun togglePinTeamMessage(
        collab: CollabProjectItem,
        message: CollabChatMessageItem?,
        myRole: CollabRole,
        currentUserId: String,
        actorName: String = ""
    ): Result<Boolean> {
        val projRef = collabProjectsCol().document(collab.id)
        return try {
            val uid = requireSignedIn(currentUserId)
            require(myRole.canPinTeamMessages) { "Only Writers, Admins, and the Host can pin team chat messages." }
            if (message == null) {
                if (collab.pinnedMessageId.isNotBlank()) {
                    projRef.update(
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
            val msgRef = projRef.collection("messages").document(message.id)
            val currentlyPinned = message.isEffectivelyPinned(collab.pinnedMessageId)
            val nextPinned = !currentlyPinned
            if (nextPinned) {
                val allSnap = projRef.collection("messages")
                    .whereArrayContains("memberUids", uid)
                    .get()
                    .await()
                val pinnedCount = allSnap.documents.count { doc ->
                    doc.getBoolean("pinned") == true ||
                        (collab.pinnedMessageId.isNotBlank() && doc.id == collab.pinnedMessageId)
                }
                require(pinnedCount < com.example.data.model.MAX_PINNED_MESSAGES) {
                    "You can pin up to ${com.example.data.model.MAX_PINNED_MESSAGES} messages in Team Chat."
                }
            }
            val cleanActor = actorName.trim().ifBlank { "Collaborator" }.take(40)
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
            if (!nextPinned && collab.pinnedMessageId == message.id) {
                batch.update(
                    projRef,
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
            handleFirestoreError(e, OperationType.UPDATE, projRef.path)
            Result.failure(e)
        }
    }

    suspend fun editTeamMessage(
        collab: CollabProjectItem,
        message: CollabChatMessageItem,
        newText: String,
        currentUserId: String
    ): Result<Unit> {
        val msgRef = collabProjectsCol().document(collab.id).collection("messages").document(message.id)
        return try {
            val uid = requireSignedIn(currentUserId)
            require(message.senderId == uid) { "You can only edit your own messages." }
            val cleanText = newText.trim().take(1000)
            require(cleanText.isNotEmpty() || message.imageData.isNotBlank()) { "Message cannot be empty." }
            msgRef.update(
                mapOf(
                    "text" to cleanText,
                    "edited" to true,
                    "editedAtMs" to System.currentTimeMillis()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, msgRef.path)
            Result.failure(e)
        }
    }

    suspend fun deleteTeamMessage(
        collab: CollabProjectItem,
        message: CollabChatMessageItem,
        currentUserId: String
    ): Result<Unit> {
        val projRef = collabProjectsCol().document(collab.id)
        val msgRef = projRef.collection("messages").document(message.id)
        return try {
            val uid = requireSignedIn(currentUserId)
            require(message.senderId == uid || collab.ownerId == uid) { "You can only delete your own messages." }
            val batch = db.batch()
            batch.delete(msgRef)
            if (collab.pinnedMessageId == message.id) {
                batch.update(
                    projRef,
                    mapOf(
                        "pinnedMessageId" to "",
                        "pinnedMessageText" to "",
                        "pinnedMessageSender" to "",
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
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

    private suspend fun resolveCollabMentionRecipientUids(
        text: String,
        senderUid: String,
        members: Set<String>,
        profilesByUid: Map<String, PublicProfile>
    ): List<String> {
        val handles = MentionParser.extractMentionedUsernames(text)
        if (handles.isEmpty()) return emptyList()
        val resolved = MentionParser.resolveMentionRecipients(
            text = text,
            profilesByUid = profilesByUid,
            senderUid = senderUid,
            allowedUids = members
        ).map { it.userId }.toMutableSet()

        val cachedHandles = profilesByUid.values
            .filter { it.userId in members }
            .map { it.username.trim().lowercase() }
            .toSet()
        for (handle in handles) {
            if (handle in cachedHandles) continue
            val hit = runCatching {
                db.collection("publicProfiles")
                    .whereEqualTo("username", handle)
                    .limit(1)
                    .get()
                    .await()
                    .toObjects(PublicProfile::class.java)
                    .firstOrNull()
            }.getOrNull()
            if (hit != null && hit.userId.isNotBlank() && hit.userId != senderUid && hit.userId in members) {
                resolved.add(hit.userId)
            }
        }
        return resolved.toList()
    }

    suspend fun addSuggestion(
        collab: CollabProjectItem,
        targetType: String,
        folderId: String,
        trackId: String,
        structureLabel: String,
        structureIndex: Int,
        lineStart: Int,
        lineEnd: Int,
        quotedText: String,
        proposedText: String,
        note: String,
        mySettings: UserSettings,
        myRole: CollabRole,
        suggestionField: String = "",
        currentCoverData: String = "",
        proposedCoverData: String = "",
        imageData: String = ""
    ): Result<Unit> {
        val projRef = collabProjectsCol().document(collab.id)
        val suggestionRef = projRef.collection("suggestions").document()
        val activityRef = projRef.collection("activity").document()
        return try {
            val uid = requireSignedIn(mySettings.userId)
            require(myRole.canUseSuggestions) { "Viewers cannot propose edit suggestions." }
            val isFolderTarget = targetType == CommentTargetType.FOLDER ||
                suggestionField in com.example.data.model.FolderSuggestionField.all
            require(folderId.isNotBlank()) { "Folder ID is required." }
            val safeField = suggestionField.takeIf { it in com.example.data.model.FolderSuggestionField.all }.orEmpty()
            if (isFolderTarget) {
                require(safeField.isNotBlank()) { "Choose a project detail to suggest a change for." }
                if (safeField == com.example.data.model.FolderSuggestionField.TRACK_TITLE) {
                    require(trackId.isNotBlank()) { "Choose a track to rename." }
                }
            } else {
                require(trackId.isNotBlank()) { "Track ID is required." }
            }
            val safeTargetType = if (isFolderTarget) {
                CommentTargetType.FOLDER
            } else {
                targetType.takeIf {
                    it in listOf(CommentTargetType.TRACK, CommentTargetType.STRUCTURE, CommentTargetType.LINES)
                } ?: CommentTargetType.LINES
            }
            val cleanProposedCover = proposedCoverData.take(240000)
            val cleanCurrentCover = currentCoverData.take(240000)
            val cleanAttachmentImage = imageData.trim().take(240000)
            val cleanProposed = proposedText.trimEnd().take(5000)
            if (safeField == com.example.data.model.FolderSuggestionField.FOLDER_COVER) {
                require(cleanProposedCover.isNotBlank()) { "Pick a new cover image to suggest." }
            } else {
                require(cleanProposed.isNotBlank()) {
                    if (isFolderTarget) "Please enter your suggested update."
                    else "Please enter your suggested lyric replacement."
                }
            }
            val cleanQuoted = quotedText.take(2000)
            val cleanNote = note.trim().take(500)

            val projSnap = projRef.get().await()
            val members = if (projSnap.exists()) {
                (projSnap.get("memberUids") as? List<*>)?.mapNotNull { it?.toString() }
                    ?.takeIf { it.isNotEmpty() } ?: listOf(collab.ownerId)
            } else {
                listOf(collab.ownerId)
            }

            val batch = db.batch()
            if (!projSnap.exists()) {
                require(uid == collab.ownerId) { "Collaboration room does not exist yet." }
                batch.set(
                    projRef,
                    mapOf(
                        "ownerId" to collab.ownerId,
                        "scopeType" to collab.scopeType,
                        "folderId" to collab.folderId,
                        "trackId" to collab.trackId,
                        "trackIds" to collab.trackIds,
                        "title" to collab.title.ifBlank { "Untitled" }.take(80),
                        "ownerName" to collab.ownerName.ifBlank { mySettings.effectiveTitle() }.take(40),
                        "ownerUsername" to collab.ownerUsername.ifBlank { normalizeBlacklistUsername(mySettings.username) }.take(20),
                        "memberUids" to listOf(collab.ownerId),
                        "roleMap" to emptyMap<String, String>(),
                        "bannedUids" to emptyList<String>(),
                        "blacklistedUsernames" to emptyList<String>(),
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
            }

            val cleanUser = normalizeBlacklistUsername(mySettings.username).take(20)
            val cleanDisplay = mySettings.effectiveTitle().take(40)
            val suggestionPayload = mutableMapOf<String, Any>(
                "collabId" to collab.id,
                "targetType" to safeTargetType,
                "folderId" to folderId,
                "trackId" to trackId,
                "suggestionField" to safeField,
                "currentCoverData" to cleanCurrentCover,
                "proposedCoverData" to cleanProposedCover,
                "structureLabel" to structureLabel.take(40),
                "structureIndex" to structureIndex.toLong().coerceIn(-1L, 500L),
                "lineStart" to lineStart.toLong().coerceIn(0L, 10000L),
                "lineEnd" to lineEnd.toLong().coerceIn(0L, 10000L),
                "quotedText" to cleanQuoted,
                "proposedText" to if (safeField == com.example.data.model.FolderSuggestionField.FOLDER_COVER && cleanProposed.isBlank()) {
                    "New album cover proposed"
                } else {
                    cleanProposed
                },
                "note" to cleanNote,
                "status" to SuggestionStatus.OPEN,
                "authorId" to uid,
                "authorUsername" to cleanUser,
                "authorDisplayName" to cleanDisplay,
                "authorRole" to myRole.key,
                "reviewedByUid" to "",
                "reviewedByName" to "",
                "memberUids" to members,
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            if (cleanAttachmentImage.isNotEmpty()) {
                suggestionPayload["imageData"] = cleanAttachmentImage
            }
            batch.set(suggestionRef, suggestionPayload)
            val activitySummary = if (isFolderTarget) {
                "$cleanDisplay suggested a ${com.example.data.model.FolderSuggestionField.labelFor(safeField).lowercase()} update"
            } else {
                "$cleanDisplay proposed a lyric edit"
            }
            batch.set(
                activityRef,
                mapOf(
                    "collabId" to collab.id,
                    "trackId" to trackId,
                    "actorId" to uid,
                    "actorUsername" to cleanUser,
                    "actorDisplayName" to cleanDisplay,
                    "actorRole" to myRole.key,
                    "actionType" to "suggestion_posted",
                    "summary" to activitySummary.take(240),
                    "detail" to (cleanProposed.lineSequence().firstOrNull().orEmpty().ifBlank { cleanNote }).take(300),
                    "memberUids" to members,
                    "createdAt" to FieldValue.serverTimestamp()
                )
            )
            batch.commit().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, suggestionRef.path)
            Result.failure(e)
        }
    }

    suspend fun acceptSuggestion(
        collabId: String,
        suggestion: CollabSuggestionItem,
        trackOwnerId: String,
        mySettings: UserSettings,
        myRole: CollabRole
    ): Result<String> {
        val projRef = collabProjectsCol().document(collabId)
        val suggestionRef = projRef.collection("suggestions").document(suggestion.id)
        val activityRef = projRef.collection("activity").document()
        return try {
            val uid = requireSignedIn(mySettings.userId)
            require(myRole.canEditMetadataAndCover) { "Only the Host or Admins can accept suggestions." }

            val projSnap = projRef.get().await()
            val members = (projSnap.get("memberUids") as? List<*>)?.mapNotNull { it?.toString() }
                ?.takeIf { it.isNotEmpty() } ?: suggestion.memberUids.ifEmpty { listOf(trackOwnerId, uid).distinct() }
            val cleanDisplay = mySettings.effectiveTitle().take(40)
            val cleanUser = normalizeBlacklistUsername(mySettings.username).take(20)
            val batch = db.batch()
            val resultText: String

            if (suggestion.isFolderSuggestion()) {
                val fRef = folderDoc(trackOwnerId, suggestion.folderId)
                when (suggestion.suggestionField) {
                    com.example.data.model.FolderSuggestionField.FOLDER_TITLE -> {
                        val nextTitle = suggestion.proposedText.trim().take(80)
                        require(nextTitle.isNotEmpty()) { "Suggested title cannot be empty." }
                        batch.update(fRef, mapOf("name" to nextTitle, "updatedAt" to FieldValue.serverTimestamp()))
                        if (projSnap.exists()) {
                            batch.update(projRef, mapOf("title" to nextTitle, "updatedAt" to FieldValue.serverTimestamp()))
                        }
                        resultText = nextTitle
                    }
                    com.example.data.model.FolderSuggestionField.TRACK_TITLE -> {
                        require(suggestion.trackId.isNotBlank()) { "Target track missing." }
                        val nextTitle = suggestion.proposedText.trim().take(80)
                        require(nextTitle.isNotEmpty()) { "Suggested track title cannot be empty." }
                        val tRef = trackDoc(trackOwnerId, suggestion.trackId)
                        batch.update(tRef, mapOf("name" to nextTitle, "updatedAt" to FieldValue.serverTimestamp()))
                        resultText = nextTitle
                    }
                    com.example.data.model.FolderSuggestionField.FOLDER_COVER -> {
                        val nextCover = suggestion.proposedCoverData.take(240000)
                        require(nextCover.isNotBlank()) { "Suggested cover artwork is missing." }
                        batch.update(
                            fRef,
                            mapOf(
                                "coverData" to nextCover,
                                "coverFileName" to "",
                                "updatedAt" to FieldValue.serverTimestamp()
                            )
                        )
                        resultText = "Cover art updated"
                    }
                    com.example.data.model.FolderSuggestionField.FOLDER_NOTES -> {
                        val nextNotes = suggestion.proposedText.trim().take(2000)
                        batch.update(fRef, mapOf("notes" to nextNotes, "updatedAt" to FieldValue.serverTimestamp()))
                        resultText = nextNotes
                    }
                    com.example.data.model.FolderSuggestionField.FOLDER_GENRE -> {
                        val nextGenre = suggestion.proposedText.trim().take(200)
                        batch.update(fRef, mapOf("genre" to nextGenre, "updatedAt" to FieldValue.serverTimestamp()))
                        resultText = nextGenre
                    }
                    com.example.data.model.FolderSuggestionField.FOLDER_MOOD -> {
                        val nextMood = suggestion.proposedText.trim().take(120)
                        batch.update(fRef, mapOf("mood" to nextMood, "updatedAt" to FieldValue.serverTimestamp()))
                        resultText = nextMood
                    }
                    com.example.data.model.FolderSuggestionField.FOLDER_TYPE -> {
                        val nextType = suggestion.proposedText.trim().lowercase()
                        require(nextType in listOf("album", "ep", "single")) { "Release type must be album, ep, or single." }
                        batch.update(fRef, mapOf("type" to nextType, "updatedAt" to FieldValue.serverTimestamp()))
                        resultText = nextType
                    }
                    else -> throw IllegalArgumentException("Unsupported folder suggestion field.")
                }
            } else {
                val tRef = trackDoc(trackOwnerId, suggestion.trackId)
                val trackSnap = tRef.get().await()
                require(trackSnap.exists()) { "Track could not be found." }
                val liveLyrics = trackSnap.getString("lyrics").orEmpty()
                val patchedLyrics = SuggestionPatcher.applySuggestion(liveLyrics, suggestion).getOrThrow()
                batch.update(
                    tRef,
                    mapOf(
                        "lyrics" to patchedLyrics,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
                resultText = patchedLyrics
            }

            batch.update(
                suggestionRef,
                mapOf(
                    "status" to SuggestionStatus.ACCEPTED,
                    "reviewedByUid" to uid,
                    "reviewedByName" to cleanDisplay,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )
            if (projSnap.exists()) {
                batch.set(
                    activityRef,
                    mapOf(
                        "collabId" to collabId,
                        "trackId" to suggestion.trackId,
                        "actorId" to uid,
                        "actorUsername" to cleanUser,
                        "actorDisplayName" to cleanDisplay,
                        "actorRole" to myRole.key,
                        "actionType" to "suggestion_accepted",
                        "summary" to "$cleanDisplay accepted suggestion (${suggestion.scopeBadge()})".take(240),
                        "detail" to suggestion.proposedText.lineSequence().firstOrNull().orEmpty().take(300),
                        "memberUids" to members,
                        "createdAt" to FieldValue.serverTimestamp()
                    )
                )
            }
            batch.commit().await()
            Result.success(resultText)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, suggestionRef.path)
            Result.failure(e)
        }
    }

    suspend fun dismissSuggestion(
        collabId: String,
        suggestion: CollabSuggestionItem,
        mySettings: UserSettings,
        myRole: CollabRole
    ): Result<Unit> {
        val docRef = collabProjectsCol().document(collabId).collection("suggestions").document(suggestion.id)
        return try {
            val uid = requireSignedIn(mySettings.userId)
            val updates = if (myRole.canEditMetadataAndCover) {
                mapOf(
                    "status" to SuggestionStatus.DISMISSED,
                    "reviewedByUid" to uid,
                    "reviewedByName" to mySettings.effectiveTitle().take(40),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            } else {
                require(uid == suggestion.authorId && suggestion.isOpen()) {
                    "Only the Host, Admins, or the suggestion author can dismiss this edit."
                }
                mapOf(
                    "status" to SuggestionStatus.DISMISSED,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            }
            docRef.update(updates).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, docRef.path)
            Result.failure(e)
        }
    }

    suspend fun deleteSuggestion(
        collabId: String,
        suggestionId: String,
        currentUserId: String
    ): Result<Unit> {
        val docRef = collabProjectsCol().document(collabId).collection("suggestions").document(suggestionId)
        return try {
            requireSignedIn(currentUserId)
            docRef.delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, docRef.path)
            Result.failure(e)
        }
    }

    suspend fun logActivity(
        collab: CollabProjectItem,
        trackId: String = "",
        actionType: String,
        summary: String,
        detail: String = "",
        mySettings: UserSettings,
        myRole: CollabRole
    ): Result<Unit> {
        if (collab.id.isBlank() || !myRole.canComment) return Result.success(Unit)
        val projRef = collabProjectsCol().document(collab.id)
        val actRef = projRef.collection("activity").document()
        return try {
            val uid = requireSignedIn(mySettings.userId)
            val projSnap = projRef.get().await()
            if (!projSnap.exists()) return Result.success(Unit)
            val members = (projSnap.get("memberUids") as? List<*>)?.mapNotNull { it?.toString() }
                ?.takeIf { it.isNotEmpty() } ?: collab.memberUids
            if (uid != collab.ownerId && uid !in members) return Result.success(Unit)

            actRef.set(
                mapOf(
                    "collabId" to collab.id,
                    "trackId" to trackId.trim().take(128),
                    "actorId" to uid,
                    "actorUsername" to normalizeBlacklistUsername(mySettings.username).take(20),
                    "actorDisplayName" to mySettings.effectiveTitle().take(40),
                    "actorRole" to myRole.key,
                    "actionType" to actionType.trim().ifEmpty { "update" }.take(40),
                    "summary" to summary.trim().ifEmpty { "Project updated" }.take(240),
                    "detail" to detail.trim().take(300),
                    "memberUids" to members,
                    "createdAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            // Activity feed logging should never block primary studio operations
            Result.success(Unit)
        }
    }

    private suspend fun resolveLiveFolderTrackIds(
        collab: CollabProjectItem,
        currentUserId: String
    ): List<String> {
        if (collab.scopeType != CollabScopeType.FOLDER) return emptyList()
        val queried = runCatching {
            if (currentUserId == collab.ownerId) {
                db.collection("users").document(collab.ownerId).collection("tracks")
                    .whereEqualTo("folderId", collab.folderId)
                    .get()
                    .await()
                    .documents
                    .map { it.id }
            } else {
                db.collection("users").document(collab.ownerId).collection("tracks")
                    .whereArrayContains("collaboratorUids", currentUserId)
                    .get()
                    .await()
                    .toObjects(TrackItem::class.java)
                    .filter { it.folderId == collab.folderId }
                    .map { it.id }
            }
        }.getOrNull()
        return (queried ?: collab.trackIds).filter { it.isNotBlank() }.distinct().take(100)
    }

    private suspend fun removeMemberFromTargetResources(
        batch: WriteBatch,
        collab: CollabProjectItem,
        targetUid: String
    ) {
        if (collab.scopeType == CollabScopeType.FOLDER) {
            batch.update(
                folderDoc(collab.ownerId, collab.folderId),
                mapOf(
                    "collaboratorUids" to FieldValue.arrayRemove(targetUid),
                    "collabRoles.$targetUid" to FieldValue.delete(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )
            val callerUid = auth.currentUser?.uid ?: targetUid
            val trackIds = resolveLiveFolderTrackIds(collab, callerUid)
            trackIds.forEach { tid ->
                batch.update(
                    trackDoc(collab.ownerId, tid),
                    mapOf(
                        "collaboratorUids" to FieldValue.arrayRemove(targetUid),
                        "collabRoles.$targetUid" to FieldValue.delete(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
            }
        } else {
            batch.update(
                trackDoc(collab.ownerId, collab.trackId),
                mapOf(
                    "collaboratorUids" to FieldValue.arrayRemove(targetUid),
                    "collabRoles.$targetUid" to FieldValue.delete(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )
        }
    }

    private suspend fun queueMemberUidsSync(
        batch: WriteBatch,
        collabId: String,
        targetMembers: List<String>,
        currentUserId: String
    ) {
        val projRef = collabProjectsCol().document(collabId)
        val commentsSnap = runCatching {
            projRef.collection("comments").whereArrayContains("memberUids", currentUserId).get().await()
        }.getOrNull()
        val msgsSnap = runCatching {
            projRef.collection("messages").whereArrayContains("memberUids", currentUserId).get().await()
        }.getOrNull()
        val suggestionsSnap = runCatching {
            projRef.collection("suggestions").whereArrayContains("memberUids", currentUserId).get().await()
        }.getOrNull()
        val activitySnap = runCatching {
            projRef.collection("activity").whereArrayContains("memberUids", currentUserId).get().await()
        }.getOrNull()
        commentsSnap?.documents?.forEach { doc ->
            batch.update(doc.reference, "memberUids", targetMembers)
        }
        msgsSnap?.documents?.forEach { doc ->
            batch.update(doc.reference, "memberUids", targetMembers)
        }
        suggestionsSnap?.documents?.forEach { doc ->
            batch.update(doc.reference, "memberUids", targetMembers)
        }
        activitySnap?.documents?.forEach { doc ->
            batch.update(doc.reference, "memberUids", targetMembers)
        }
    }

    private suspend fun syncExistingDocsMemberUids(collab: CollabProjectItem) {
        val projRef = collabProjectsCol().document(collab.id)
        val commentsSnap = runCatching {
            projRef.collection("comments").whereArrayContains("memberUids", collab.ownerId).get().await()
        }.getOrNull()
        val msgsSnap = runCatching {
            projRef.collection("messages").whereArrayContains("memberUids", collab.ownerId).get().await()
        }.getOrNull()
        val suggestionsSnap = runCatching {
            projRef.collection("suggestions").whereArrayContains("memberUids", collab.ownerId).get().await()
        }.getOrNull()
        val activitySnap = runCatching {
            projRef.collection("activity").whereArrayContains("memberUids", collab.ownerId).get().await()
        }.getOrNull()
        val ops = mutableListOf<DocumentReference>()
        listOfNotNull(commentsSnap, msgsSnap, suggestionsSnap, activitySnap).forEach { snap ->
            snap.documents.forEach { doc ->
                val current = (doc.get("memberUids") as? List<*>)?.mapNotNull { it?.toString() }.orEmpty()
                if (current.toSet() != collab.memberUids.toSet()) ops.add(doc.reference)
            }
        }
        ops.chunked(400).forEach { chunk ->
            val b = db.batch()
            chunk.forEach { ref -> b.update(ref, "memberUids", collab.memberUids) }
            b.commit().await()
        }
    }

    suspend fun cleanupUserCollabData(userId: String): Result<Unit> {
        return try {
            val uid = requireSignedIn(userId)

            // 1. Delete user's collab invites (sent or received)
            val invSnap = runCatching {
                collabInvitesCol().whereArrayContains("viewerUids", uid).get().await()
            }.getOrNull()
            invSnap?.documents?.chunked(400)?.forEach { chunk ->
                val batch = db.batch()
                chunk.forEach { batch.delete(it.reference) }
                batch.commit().await()
            }

            // 2. Clean up collabProjects
            val projSnap = runCatching {
                collabProjectsCol().whereArrayContains("memberUids", uid).get().await()
            }.getOrNull()
            val projects = projSnap?.toObjects(CollabProjectItem::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE).orEmpty()
            projects.forEach { proj ->
                if (proj.ownerId == uid) {
                    val pRef = collabProjectsCol().document(proj.id)
                    val cSnap = runCatching { pRef.collection("comments").whereArrayContains("memberUids", uid).get().await() }.getOrNull()
                    val mSnap = runCatching { pRef.collection("messages").whereArrayContains("memberUids", uid).get().await() }.getOrNull()
                    val sSnap = runCatching { pRef.collection("suggestions").whereArrayContains("memberUids", uid).get().await() }.getOrNull()
                    val aSnap = runCatching { pRef.collection("activity").whereArrayContains("memberUids", uid).get().await() }.getOrNull()
                    val prSnap = runCatching { pRef.collection("presence").get().await() }.getOrNull()
                    val refs = (cSnap?.documents?.map { it.reference }.orEmpty()) +
                        (mSnap?.documents?.map { it.reference }.orEmpty()) +
                        (sSnap?.documents?.map { it.reference }.orEmpty()) +
                        (aSnap?.documents?.map { it.reference }.orEmpty()) +
                        (prSnap?.documents?.map { it.reference }.orEmpty())
                    refs.chunked(400).forEach { chunk ->
                        val b = db.batch()
                        chunk.forEach { b.delete(it) }
                        b.commit().await()
                    }
                    runCatching { pRef.delete().await() }
                } else {
                    runCatching { leaveCollab(proj, uid) }
                }
            }

            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, "collabProjects")
            Result.failure(e)
        }
    }

    private fun unwrapFirestoreException(error: Throwable): FirebaseFirestoreException? =
        generateSequence(error) { it.cause }
            .filterIsInstance<FirebaseFirestoreException>()
            .firstOrNull()
}
