package com.example.ui.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.model.CollabActivityItem
import com.example.data.model.CollabChatMessageItem
import com.example.data.model.CollabCommentItem
import com.example.data.model.CollabInviteItem
import com.example.data.model.CollabPresenceItem
import com.example.data.model.CollabProjectItem
import com.example.data.model.CollabRole
import com.example.data.model.CollabScopeType
import com.example.data.model.CollabSuggestionItem
import com.example.data.model.ProjectFolder
import com.example.data.model.PublicProfile
import com.example.data.model.RequestStatus
import com.example.data.model.TrackItem
import com.example.data.model.UserSettings
import com.example.data.model.folderCollabId
import com.example.data.model.trackCollabId
import com.example.data.repository.CollabRepository
import com.google.firebase.Timestamp
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onStart
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

data class CollabSnapshot(
    val collabProjects: List<CollabProjectItem> = emptyList(),
    val collabInvites: List<CollabInviteItem> = emptyList(),
    val sharedFolders: List<ProjectFolder> = emptyList(),
    val sharedTracks: List<TrackItem> = emptyList(),
    val isLoaded: Boolean = false
) {
    fun pendingIncomingInvites(myUid: String): List<CollabInviteItem> =
        collabInvites.filter {
            it.toUserId == myUid && it.inviteStatus() == RequestStatus.PENDING
        }.sortedByDescending { it.updatedAt ?: it.createdAt ?: Timestamp(0, 0) }

    fun pendingOutgoingInvitesFor(collabId: String): List<CollabInviteItem> =
        collabInvites.filter {
            it.collabId == collabId && it.inviteStatus() == RequestStatus.PENDING
        }

    fun sharedFoldersForUser(myUid: String): List<ProjectFolder> =
        sharedFolders.filter { it.userId != myUid }

    fun sharedStandaloneTracks(myUid: String): List<TrackItem> =
        sharedTracks.filter { t ->
            t.userId != myUid && sharedFolders.none { f -> f.id == t.folderId && f.userId == t.userId }
        }

    fun unresolvedSharedFolderProjects(myUid: String): List<CollabProjectItem> =
        collabProjects.filter { proj ->
            proj.ownerId != myUid &&
                proj.scopeType == CollabScopeType.FOLDER &&
                myUid in proj.memberUids &&
                sharedFolders.none { f -> f.userId == proj.ownerId && f.id == proj.folderId }
        }

    fun unresolvedSharedTrackProjects(myUid: String): List<CollabProjectItem> =
        collabProjects.filter { proj ->
            proj.ownerId != myUid &&
                proj.scopeType == CollabScopeType.TRACK &&
                myUid in proj.memberUids &&
                sharedFolders.none { f -> f.userId == proj.ownerId && f.id == proj.folderId } &&
                sharedTracks.none { t -> t.userId == proj.ownerId && t.id == proj.trackId }
        }

    fun tracksInSharedFolder(ownerId: String, folderId: String): List<TrackItem> =
        sharedTracks.filter { it.userId == ownerId && it.folderId == folderId }
            .sortedBy { it.orderIndex }

    fun folderCollab(ownerId: String, folderId: String): CollabProjectItem? =
        collabProjects.firstOrNull { it.id == folderCollabId(ownerId, folderId) }

    fun trackCollab(ownerId: String, trackId: String): CollabProjectItem? =
        collabProjects.firstOrNull { it.id == trackCollabId(ownerId, trackId) }

    fun effectiveRoleForFolder(folder: ProjectFolder, myUid: String): CollabRole? {
        if (folder.userId == myUid) return CollabRole.HOST
        val fromFolder = folder.roleFor(myUid)
        val fromCollab = folderCollab(folder.userId, folder.id)?.roleFor(myUid)
        return CollabRole.higherOf(fromFolder, fromCollab)
    }

    fun effectiveRoleForFolderId(ownerId: String, folderId: String, myUid: String): CollabRole? {
        if (ownerId.isBlank() || folderId.isBlank()) return null
        if (ownerId == myUid) return CollabRole.HOST
        val folder = sharedFolders.firstOrNull { it.userId == ownerId && it.id == folderId }
        val fromFolder = folder?.roleFor(myUid)
        val fromCollab = folderCollab(ownerId, folderId)?.roleFor(myUid)
        return CollabRole.higherOf(fromFolder, fromCollab)
    }

    fun effectiveRoleForTrack(
        track: TrackItem,
        parentFolder: ProjectFolder?,
        myUid: String
    ): CollabRole? {
        if (track.userId == myUid) return CollabRole.HOST
        val folderRole = parentFolder?.let { effectiveRoleForFolder(it, myUid) }
            ?: folderCollab(track.userId, track.folderId)?.roleFor(myUid)
        val trackRole = CollabRole.higherOf(
            track.roleFor(myUid),
            trackCollab(track.userId, track.id)?.roleFor(myUid)
        )
        return CollabRole.higherOf(folderRole, trackRole)
    }

    fun effectiveRoleForTrackId(
        ownerId: String,
        trackId: String,
        folderId: String,
        myUid: String
    ): CollabRole? {
        if (ownerId.isBlank() || trackId.isBlank()) return null
        if (ownerId == myUid) return CollabRole.HOST
        val folderRole = if (folderId.isNotBlank()) effectiveRoleForFolderId(ownerId, folderId, myUid) else null
        val sharedTrack = sharedTracks.firstOrNull { it.userId == ownerId && it.id == trackId }
        val trackRole = CollabRole.higherOf(
            sharedTrack?.roleFor(myUid),
            trackCollab(ownerId, trackId)?.roleFor(myUid)
        )
        return CollabRole.higherOf(folderRole, trackRole)
    }

    fun primaryCollabForTrack(
        track: TrackItem,
        parentFolder: ProjectFolder?,
        myUid: String
    ): CollabProjectItem? {
        val tCollab = trackCollab(track.userId, track.id)
        val fCollab = folderCollab(track.userId, track.folderId)
        val tMember = tCollab?.isActiveCollaboration() == true && myUid in tCollab.memberUids
        val fMember = fCollab?.isActiveCollaboration() == true && myUid in fCollab.memberUids
        return when {
            tMember -> tCollab
            fMember -> fCollab
            tCollab != null -> tCollab
            fCollab != null -> fCollab
            else -> null
        }
    }
}

@OptIn(ExperimentalCoroutinesApi::class)
class CollabViewModel(
    private val repository: CollabRepository,
    val currentUserId: String
) : ViewModel() {

    private val _toastMessage = MutableStateFlow<String?>(null)
    val toastMessage = _toastMessage.asStateFlow()

    private val _actionBusy = MutableStateFlow(false)
    val actionBusy = _actionBusy.asStateFlow()

    private val projectsFlow: Flow<List<CollabProjectItem>> =
        repository.observeCollabProjects(currentUserId)
            .catch { error ->
                if (error is CancellationException) throw error
                emit(emptyList())
            }

    private val invitesFlow: Flow<List<CollabInviteItem>> =
        repository.observeCollabInvites(currentUserId)
            .catch { error ->
                if (error is CancellationException) throw error
                emit(emptyList())
            }

    private val ownerIdsFlow: Flow<List<String>> = projectsFlow
        .map { projects ->
            projects.map { it.ownerId }
                .filter { it.isNotBlank() && it != currentUserId }
                .distinct()
                .sorted()
        }
        .distinctUntilChanged()

    private val sharedContentFlow: Flow<Pair<List<ProjectFolder>, List<TrackItem>>> = ownerIdsFlow
        .flatMapLatest { ownerIds ->
            if (ownerIds.isEmpty()) {
                flowOf(emptyList<ProjectFolder>() to emptyList())
            } else {
                combine(
                    repository.observeSharedFolders(ownerIds, currentUserId).onStart { emit(emptyList()) },
                    repository.observeSharedTracks(ownerIds, currentUserId).onStart { emit(emptyList()) }
                ) { folders, tracks -> folders to tracks }
            }
        }

    val collabState: StateFlow<CollabSnapshot> = combine(
        projectsFlow,
        invitesFlow,
        sharedContentFlow
    ) { projs, invs, (folders, tracks) ->
        CollabSnapshot(
            collabProjects = projs,
            collabInvites = invs,
            sharedFolders = folders,
            sharedTracks = tracks,
            isLoaded = true
        )
    }
        .catch { error ->
            if (error is CancellationException) throw error
            emit(CollabSnapshot(isLoaded = true))
        }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000L),
            initialValue = CollabSnapshot()
        )

    val pendingInviteCount: StateFlow<Int> = collabState
        .map { it.pendingIncomingInvites(currentUserId).size }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000L),
            initialValue = 0
        )

    fun clearToast() {
        _toastMessage.value = null
    }

    suspend fun fetchSharedFolderFallback(
        ownerId: String,
        folderId: String
    ): Pair<ProjectFolder?, List<TrackItem>> =
        repository.fetchSharedFolderBundle(ownerId, folderId, currentUserId)
            .getOrDefault(null to emptyList())

    suspend fun fetchSharedTrackFallback(
        ownerId: String,
        trackId: String
    ): Pair<TrackItem?, ProjectFolder?> =
        repository.fetchSharedTrackWithFolder(ownerId, trackId, currentUserId)
            .getOrDefault(null to null)

    fun observeComments(collabId: String): Flow<List<CollabCommentItem>> =
        repository.observeComments(collabId, currentUserId)
            .catch { error ->
                if (error is CancellationException) throw error
                emit(emptyList())
            }

    fun observeCommentsForTrack(
        track: TrackItem,
        parentFolder: ProjectFolder?
    ): Flow<List<CollabCommentItem>> {
        val trackCollabId = trackCollabId(track.userId, track.id)
        val folderCollabId = if (track.folderId.isNotBlank()) folderCollabId(track.userId, track.folderId) else ""
        return collabState
            .map { snap ->
                buildList {
                    if (snap.collabProjects.any { it.id == trackCollabId }) add(trackCollabId)
                    if (folderCollabId.isNotBlank() && snap.collabProjects.any { it.id == folderCollabId }) add(folderCollabId)
                }
            }
            .distinctUntilChanged()
            .flatMapLatest { ids ->
                when (ids.size) {
                    0 -> flowOf(emptyList())
                    1 -> observeComments(ids.first()).map { list ->
                        list.filter { it.trackId == track.id }
                    }
                    else -> combine(ids.map { observeComments(it) }) { arrays ->
                        arrays.flatMap { it }
                            .filter { it.trackId == track.id }
                            .distinctBy { it.id }
                            .sortedBy { it.createdAt?.toDate()?.time ?: Long.MAX_VALUE }
                    }
                }
            }
    }

    fun observeCommentsForFolderScope(
        ownerId: String,
        folderId: String
    ): Flow<List<CollabCommentItem>> {
        if (ownerId.isBlank() || folderId.isBlank()) return flowOf(emptyList())
        val fCollabId = folderCollabId(ownerId, folderId)
        return collabState
            .map { snap ->
                snap.collabProjects
                    .filter { proj ->
                        proj.id == fCollabId ||
                            (proj.scopeType == CollabScopeType.TRACK && proj.ownerId == ownerId && proj.folderId == folderId)
                    }
                    .map { it.id }
                    .distinct()
                    .sorted()
            }
            .distinctUntilChanged()
            .flatMapLatest { ids ->
                when (ids.size) {
                    0 -> flowOf(emptyList())
                    1 -> observeComments(ids.first())
                    else -> combine(ids.map { observeComments(it) }) { arrays ->
                        arrays.flatMap { it }
                            .distinctBy { it.id }
                            .sortedBy { it.createdAt?.toDate()?.time ?: Long.MAX_VALUE }
                    }
                }
            }
    }

    fun observeTeamMessages(collabId: String): Flow<List<CollabChatMessageItem>> =
        repository.observeTeamMessages(collabId, currentUserId)
            .catch { error ->
                if (error is CancellationException) throw error
                emit(emptyList())
            }

    fun observeSuggestions(collabId: String): Flow<List<CollabSuggestionItem>> =
        repository.observeSuggestions(collabId, currentUserId)
            .catch { error ->
                if (error is CancellationException) throw error
                emit(emptyList())
            }

    fun observeSuggestionsForTrack(
        track: TrackItem,
        parentFolder: ProjectFolder?
    ): Flow<List<CollabSuggestionItem>> {
        val trackCollabId = trackCollabId(track.userId, track.id)
        val folderCollabId = if (track.folderId.isNotBlank()) folderCollabId(track.userId, track.folderId) else ""
        return collabState
            .map { snap ->
                buildList {
                    if (snap.collabProjects.any { it.id == trackCollabId }) add(trackCollabId)
                    if (folderCollabId.isNotBlank() && snap.collabProjects.any { it.id == folderCollabId }) add(folderCollabId)
                }
            }
            .distinctUntilChanged()
            .flatMapLatest { ids ->
                when (ids.size) {
                    0 -> flowOf(emptyList())
                    1 -> observeSuggestions(ids.first()).map { list ->
                        list.filter { it.trackId == track.id }
                    }
                    else -> combine(ids.map { observeSuggestions(it) }) { arrays ->
                        arrays.flatMap { it }
                            .filter { it.trackId == track.id }
                            .distinctBy { it.id }
                            .sortedWith(
                                compareBy<CollabSuggestionItem> { if (it.isOpen()) 0 else 1 }
                                    .thenByDescending { it.createdAt?.toDate()?.time ?: Long.MAX_VALUE }
                            )
                    }
                }
            }
    }

    fun observeSuggestionsForFolderScope(
        ownerId: String,
        folderId: String,
        trackIds: List<String> = emptyList()
    ): Flow<List<CollabSuggestionItem>> {
        if (ownerId.isBlank() || folderId.isBlank()) return flowOf(emptyList())
        val fCollabId = folderCollabId(ownerId, folderId)
        val trackIdSet = trackIds.filter { it.isNotBlank() }.toSet()
        val expectedTrackCollabIds = trackIdSet.map { trackCollabId(ownerId, it) }.toSet()
        return collabState
            .map { snap ->
                snap.collabProjects
                    .filter { proj ->
                        proj.id == fCollabId ||
                            proj.id in expectedTrackCollabIds ||
                            (proj.scopeType == CollabScopeType.TRACK &&
                                proj.ownerId == ownerId &&
                                (proj.folderId == folderId || proj.trackId in trackIdSet))
                    }
                    .map { it.id }
                    .distinct()
                    .sorted()
            }
            .distinctUntilChanged()
            .flatMapLatest { ids ->
                when (ids.size) {
                    0 -> flowOf(emptyList())
                    1 -> observeSuggestions(ids.first()).map { list ->
                        list.filter { it.folderId == folderId || it.trackId in trackIdSet }
                    }
                    else -> combine(ids.map { observeSuggestions(it) }) { arrays ->
                        arrays.flatMap { it }
                            .filter { it.folderId == folderId || it.trackId in trackIdSet }
                            .distinctBy { it.id }
                            .sortedWith(
                                compareBy<CollabSuggestionItem> { if (it.isOpen()) 0 else 1 }
                                    .thenByDescending { it.createdAt?.toDate()?.time ?: Long.MAX_VALUE }
                            )
                    }
                }
            }
    }

    fun observeActivity(collabId: String): Flow<List<CollabActivityItem>> =
        repository.observeActivity(collabId, currentUserId)
            .catch { error ->
                if (error is CancellationException) throw error
                emit(emptyList())
            }

    fun observeActivityForTrack(
        track: TrackItem,
        parentFolder: ProjectFolder?
    ): Flow<List<CollabActivityItem>> {
        val trackCollabId = trackCollabId(track.userId, track.id)
        val folderCollabId = if (track.folderId.isNotBlank()) folderCollabId(track.userId, track.folderId) else ""
        return collabState
            .map { snap ->
                buildList {
                    if (snap.collabProjects.any { it.id == trackCollabId }) add(trackCollabId)
                    if (folderCollabId.isNotBlank() && snap.collabProjects.any { it.id == folderCollabId }) add(folderCollabId)
                }
            }
            .distinctUntilChanged()
            .flatMapLatest { ids ->
                when (ids.size) {
                    0 -> flowOf(emptyList())
                    1 -> observeActivity(ids.first()).map { list ->
                        list.filter { it.trackId.isBlank() || it.trackId == track.id }
                    }
                    else -> combine(ids.map { observeActivity(it) }) { arrays ->
                        arrays.flatMap { it }
                            .filter { it.trackId.isBlank() || it.trackId == track.id }
                            .distinctBy { it.id }
                            .sortedByDescending { it.createdAt?.toDate()?.time ?: Long.MAX_VALUE }
                    }
                }
            }
    }

    fun observeActivityForFolderScope(
        ownerId: String,
        folderId: String
    ): Flow<List<CollabActivityItem>> {
        if (ownerId.isBlank() || folderId.isBlank()) return flowOf(emptyList())
        val fCollabId = folderCollabId(ownerId, folderId)
        return collabState
            .map { snap ->
                snap.collabProjects
                    .filter { proj ->
                        proj.id == fCollabId ||
                            (proj.scopeType == CollabScopeType.TRACK && proj.ownerId == ownerId && proj.folderId == folderId)
                    }
                    .map { it.id }
                    .distinct()
                    .sorted()
            }
            .distinctUntilChanged()
            .flatMapLatest { ids ->
                when (ids.size) {
                    0 -> flowOf(emptyList())
                    1 -> observeActivity(ids.first())
                    else -> combine(ids.map { observeActivity(it) }) { arrays ->
                        arrays.flatMap { it }
                            .distinctBy { it.id }
                            .sortedByDescending { it.createdAt?.toDate()?.time ?: Long.MAX_VALUE }
                    }
                }
            }
    }

    fun observePresence(collabId: String): Flow<List<CollabPresenceItem>> =
        repository.observePresence(collabId, currentUserId)
            .catch { error ->
                if (error is CancellationException) throw error
                emit(emptyList())
            }

    fun observePresenceForTrack(
        track: TrackItem,
        parentFolder: ProjectFolder?
    ): Flow<List<CollabPresenceItem>> {
        val trackCollabId = trackCollabId(track.userId, track.id)
        val folderCollabId = if (track.folderId.isNotBlank()) folderCollabId(track.userId, track.folderId) else ""
        return collabState
            .map { snap ->
                buildList {
                    if (snap.collabProjects.any { it.id == trackCollabId }) add(trackCollabId)
                    if (folderCollabId.isNotBlank() && snap.collabProjects.any { it.id == folderCollabId }) add(folderCollabId)
                }
            }
            .distinctUntilChanged()
            .flatMapLatest { ids ->
                when (ids.size) {
                    0 -> flowOf(emptyList())
                    1 -> observePresence(ids.first())
                    else -> combine(ids.map { observePresence(it) }) { arrays ->
                        arrays.flatMap { it }
                            .sortedByDescending { it.lastSeenMs }
                            .distinctBy { it.userId }
                    }
                }
            }
    }

    fun observePresenceForFolderScope(
        ownerId: String,
        folderId: String,
        trackIds: List<String> = emptyList()
    ): Flow<List<CollabPresenceItem>> {
        if (ownerId.isBlank() || folderId.isBlank()) return flowOf(emptyList())
        val fCollabId = folderCollabId(ownerId, folderId)
        val trackIdSet = trackIds.filter { it.isNotBlank() }.toSet()
        val expectedTrackCollabIds = trackIdSet.map { trackCollabId(ownerId, it) }.toSet()
        return collabState
            .map { snap ->
                snap.collabProjects
                    .filter { proj ->
                        proj.id == fCollabId ||
                            proj.id in expectedTrackCollabIds ||
                            (proj.scopeType == CollabScopeType.TRACK &&
                                proj.ownerId == ownerId &&
                                (proj.folderId == folderId || proj.trackId in trackIdSet))
                    }
                    .map { it.id }
                    .distinct()
                    .sorted()
            }
            .distinctUntilChanged()
            .flatMapLatest { ids ->
                when (ids.size) {
                    0 -> flowOf(emptyList())
                    1 -> observePresence(ids.first())
                    else -> combine(ids.map { observePresence(it) }) { arrays ->
                        arrays.flatMap { it }
                            .sortedByDescending { it.lastSeenMs }
                            .distinctBy { it.userId }
                    }
                }
            }
    }

    fun syntheticFolderCollab(
        folder: ProjectFolder,
        ownerProfile: PublicProfile?,
        trackIdsInFolder: List<String>
    ): CollabProjectItem {
        val existing = collabState.value.folderCollab(folder.userId, folder.id)
        if (existing != null) return existing
        return CollabProjectItem(
            id = folderCollabId(folder.userId, folder.id),
            ownerId = folder.userId,
            scopeType = CollabScopeType.FOLDER,
            folderId = folder.id,
            trackId = "",
            trackIds = trackIdsInFolder,
            title = folder.name,
            ownerName = ownerProfile?.effectiveTitle().orEmpty(),
            ownerUsername = ownerProfile?.username.orEmpty(),
            memberUids = (listOf(folder.userId) + folder.collaboratorUids).distinct(),
            roleMap = folder.collabRoles
        )
    }

    fun syntheticTrackCollab(
        track: TrackItem,
        ownerProfile: PublicProfile?
    ): CollabProjectItem {
        val existing = collabState.value.trackCollab(track.userId, track.id)
        if (existing != null) return existing
        return CollabProjectItem(
            id = trackCollabId(track.userId, track.id),
            ownerId = track.userId,
            scopeType = CollabScopeType.TRACK,
            folderId = track.folderId,
            trackId = track.id,
            trackIds = listOf(track.id),
            title = track.name,
            ownerName = ownerProfile?.effectiveTitle().orEmpty(),
            ownerUsername = ownerProfile?.username.orEmpty(),
            memberUids = (listOf(track.userId) + track.collaboratorUids).distinct(),
            roleMap = track.collabRoles
        )
    }

    fun inviteFriend(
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
    ) {
        if (_actionBusy.value) return
        viewModelScope.launch {
            _actionBusy.value = true
            val res = repository.inviteFriendToCollab(
                ownerId = ownerId,
                scopeType = scopeType,
                folderId = folderId,
                trackId = trackId,
                projectTitle = projectTitle,
                ownerName = ownerName,
                ownerUsername = ownerUsername,
                trackIdsInFolder = trackIdsInFolder,
                mySettings = mySettings,
                target = target,
                role = role
            )
            _actionBusy.value = false
            _toastMessage.value = if (res.isSuccess) {
                "Invited @${target.username.ifBlank { target.displayName }} as ${role.label}"
            } else {
                res.exceptionOrNull()?.localizedMessage ?: "Could not send collaboration invite"
            }
        }
    }

    fun inviteByUsername(
        ownerId: String,
        scopeType: String,
        folderId: String,
        trackId: String,
        projectTitle: String,
        ownerName: String,
        ownerUsername: String,
        trackIdsInFolder: List<String>,
        mySettings: UserSettings,
        rawUsername: String,
        role: CollabRole,
        onInvited: () -> Unit = {}
    ) {
        if (_actionBusy.value) return
        viewModelScope.launch {
            _actionBusy.value = true
            val lookupRes = repository.findPublicProfileByUsername(rawUsername, currentUserId)
            val target = lookupRes.getOrNull()
            if (target == null) {
                _actionBusy.value = false
                _toastMessage.value = lookupRes.exceptionOrNull()?.localizedMessage ?: "Artist not found"
                return@launch
            }
            val res = repository.inviteFriendToCollab(
                ownerId = ownerId,
                scopeType = scopeType,
                folderId = folderId,
                trackId = trackId,
                projectTitle = projectTitle,
                ownerName = ownerName,
                ownerUsername = ownerUsername,
                trackIdsInFolder = trackIdsInFolder,
                mySettings = mySettings,
                target = target,
                role = role
            )
            _actionBusy.value = false
            if (res.isSuccess) {
                onInvited()
                _toastMessage.value = "Invited @${target.username.ifBlank { target.displayName }} as ${role.label}"
            } else {
                _toastMessage.value = res.exceptionOrNull()?.localizedMessage ?: "Could not send collaboration invite"
            }
        }
    }

    fun respondToInvite(invite: CollabInviteItem, accept: Boolean) {
        if (_actionBusy.value) return
        viewModelScope.launch {
            _actionBusy.value = true
            val res = repository.respondToCollabInvite(invite, accept, currentUserId)
            _actionBusy.value = false
            _toastMessage.value = if (res.isSuccess) {
                if (accept) "Joined “${invite.projectTitle}” as ${invite.collabRole().label}"
                else "Declined invite to “${invite.projectTitle}”"
            } else {
                res.exceptionOrNull()?.localizedMessage ?: "Could not update invite"
            }
        }
    }

    fun changeMemberRole(collab: CollabProjectItem, targetUid: String, newRole: CollabRole) {
        viewModelScope.launch {
            val res = repository.updateMemberRole(collab, targetUid, newRole, currentUserId)
            _toastMessage.value = if (res.isSuccess) {
                "Updated role to ${newRole.label}"
            } else {
                res.exceptionOrNull()?.localizedMessage ?: "Could not change role"
            }
        }
    }

    fun kickMember(collab: CollabProjectItem, targetUid: String, label: String) {
        viewModelScope.launch {
            val res = repository.kickMember(collab, targetUid, currentUserId)
            _toastMessage.value = if (res.isSuccess) {
                "Removed $label from project"
            } else {
                res.exceptionOrNull()?.localizedMessage ?: "Could not remove collaborator"
            }
        }
    }

    fun banMember(
        collab: CollabProjectItem,
        targetUid: String,
        targetUsername: String,
        label: String
    ) {
        viewModelScope.launch {
            val res = repository.banMember(collab, targetUid, targetUsername, currentUserId)
            _toastMessage.value = if (res.isSuccess) {
                "Banned $label from project"
            } else {
                res.exceptionOrNull()?.localizedMessage ?: "Could not ban collaborator"
            }
        }
    }

    fun blacklistUsername(
        collab: CollabProjectItem,
        rawUsername: String,
        profilesByUid: Map<String, PublicProfile>
    ) {
        if (_actionBusy.value) return
        viewModelScope.launch {
            _actionBusy.value = true
            val res = repository.blacklistUsername(
                collab = collab,
                rawUsername = rawUsername,
                profilesByUid = profilesByUid,
                pendingInvites = collabState.value.collabInvites,
                currentUserId = currentUserId
            )
            _actionBusy.value = false
            _toastMessage.value = if (res.isSuccess) {
                "Blacklisted @${rawUsername.trim().removePrefix("@").lowercase()}"
            } else {
                res.exceptionOrNull()?.localizedMessage ?: "Could not blacklist username"
            }
        }
    }

    fun removeBlacklistEntry(
        collab: CollabProjectItem,
        uidToUnban: String?,
        usernameToRemove: String?
    ) {
        viewModelScope.launch {
            val res = repository.removeBlacklistEntry(collab, uidToUnban, usernameToRemove, currentUserId)
            _toastMessage.value = if (res.isSuccess) {
                "Removed from blacklist"
            } else {
                res.exceptionOrNull()?.localizedMessage ?: "Could not update blacklist"
            }
        }
    }

    fun leaveCollab(collab: CollabProjectItem, onLeft: () -> Unit = {}) {
        viewModelScope.launch {
            val res = repository.leaveCollab(collab, currentUserId)
            if (res.isSuccess) {
                _toastMessage.value = "Left “${collab.title}”"
                onLeft()
            } else {
                _toastMessage.value = res.exceptionOrNull()?.localizedMessage ?: "Could not leave project"
            }
        }
    }

    fun addComment(
        collab: CollabProjectItem,
        targetType: String,
        folderId: String,
        trackId: String,
        structureLabel: String = "",
        structureIndex: Int = -1,
        lineStart: Int = 0,
        lineEnd: Int = 0,
        quotedText: String = "",
        text: String,
        imageData: String = "",
        mySettings: UserSettings,
        myRole: CollabRole,
        profilesByUid: Map<String, PublicProfile> = emptyMap(),
        onPosted: () -> Unit = {}
    ) {
        viewModelScope.launch {
            val res = repository.addComment(
                collab = collab,
                targetType = targetType,
                folderId = folderId,
                trackId = trackId,
                structureLabel = structureLabel,
                structureIndex = structureIndex,
                lineStart = lineStart,
                lineEnd = lineEnd,
                quotedText = quotedText,
                text = text,
                imageData = imageData,
                mySettings = mySettings,
                myRole = myRole,
                profilesByUid = profilesByUid
            )
            if (res.isSuccess) {
                onPosted()
            } else {
                _toastMessage.value = res.exceptionOrNull()?.localizedMessage ?: "Could not post comment"
            }
        }
    }

    fun toggleResolveComment(collabId: String, commentId: String, resolved: Boolean) {
        viewModelScope.launch {
            val res = repository.toggleResolveComment(collabId, commentId, resolved, currentUserId)
            if (res.isFailure) {
                _toastMessage.value = res.exceptionOrNull()?.localizedMessage ?: "Could not update comment"
            }
        }
    }

    fun deleteComment(collabId: String, commentId: String) {
        viewModelScope.launch {
            val res = repository.deleteComment(collabId, commentId, currentUserId)
            if (res.isFailure) {
                _toastMessage.value = res.exceptionOrNull()?.localizedMessage ?: "Could not delete comment"
            }
        }
    }

    fun sendTeamMessage(
        collab: CollabProjectItem,
        text: String,
        mySettings: UserSettings,
        myRole: CollabRole,
        imageData: String = "",
        profilesByUid: Map<String, PublicProfile> = emptyMap(),
        onSent: () -> Unit = {}
    ) {
        viewModelScope.launch {
            val res = repository.sendTeamMessage(collab, text, mySettings, myRole, imageData, profilesByUid)
            if (res.isSuccess) {
                onSent()
            } else {
                _toastMessage.value = res.exceptionOrNull()?.localizedMessage ?: "Could not send message"
            }
        }
    }

    fun togglePinTeamMessage(
        collab: CollabProjectItem,
        message: CollabChatMessageItem?,
        myRole: CollabRole,
        actorName: String = ""
    ) {
        viewModelScope.launch {
            val res = repository.togglePinTeamMessage(collab, message, myRole, currentUserId, actorName)
            res.onSuccess { pinned ->
                _toastMessage.value = if (pinned) "Pinned team message" else "Unpinned team message"
            }.onFailure { err ->
                _toastMessage.value = err.localizedMessage ?: "Could not update pinned message"
            }
        }
    }

    fun editTeamMessage(
        collab: CollabProjectItem,
        message: CollabChatMessageItem,
        newText: String,
        onDone: () -> Unit = {}
    ) {
        viewModelScope.launch {
            val res = repository.editTeamMessage(collab, message, newText, currentUserId)
            if (res.isSuccess) {
                _toastMessage.value = "Message edited"
                onDone()
            } else {
                _toastMessage.value = res.exceptionOrNull()?.localizedMessage ?: "Could not edit message"
            }
        }
    }

    fun deleteTeamMessage(
        collab: CollabProjectItem,
        message: CollabChatMessageItem
    ) {
        viewModelScope.launch {
            val res = repository.deleteTeamMessage(collab, message, currentUserId)
            if (res.isSuccess) {
                _toastMessage.value = "Message deleted"
            } else {
                _toastMessage.value = res.exceptionOrNull()?.localizedMessage ?: "Could not delete message"
            }
        }
    }

    fun publishPresence(
        collabId: String,
        mySettings: UserSettings,
        scopeType: String,
        trackId: String = "",
        trackTitle: String = ""
    ) {
        if (collabId.isBlank()) return
        viewModelScope.launch {
            repository.publishPresence(collabId, mySettings, scopeType, trackId, trackTitle)
        }
    }

    fun clearPresence(collabId: String) {
        if (collabId.isBlank()) return
        viewModelScope.launch {
            repository.clearPresence(collabId, currentUserId)
        }
    }

    fun addSuggestion(
        collab: CollabProjectItem,
        targetType: String,
        folderId: String,
        trackId: String = "",
        structureLabel: String = "",
        structureIndex: Int = -1,
        lineStart: Int = 0,
        lineEnd: Int = 0,
        quotedText: String = "",
        proposedText: String,
        note: String = "",
        mySettings: UserSettings,
        myRole: CollabRole,
        suggestionField: String = "",
        currentCoverData: String = "",
        proposedCoverData: String = "",
        imageData: String = "",
        onPosted: () -> Unit = {}
    ) {
        viewModelScope.launch {
            val res = repository.addSuggestion(
                collab = collab,
                targetType = targetType,
                folderId = folderId,
                trackId = trackId,
                structureLabel = structureLabel,
                structureIndex = structureIndex,
                lineStart = lineStart,
                lineEnd = lineEnd,
                quotedText = quotedText,
                proposedText = proposedText,
                note = note,
                mySettings = mySettings,
                myRole = myRole,
                suggestionField = suggestionField,
                currentCoverData = currentCoverData,
                proposedCoverData = proposedCoverData,
                imageData = imageData
            )
            if (res.isSuccess) {
                _toastMessage.value = if (suggestionField.isNotBlank()) "Folder edit suggestion sent" else "Lyric edit suggestion sent"
                onPosted()
            } else {
                _toastMessage.value = res.exceptionOrNull()?.localizedMessage ?: "Could not post suggestion"
            }
        }
    }

    fun acceptSuggestion(
        suggestion: CollabSuggestionItem,
        trackOwnerId: String,
        mySettings: UserSettings,
        myRole: CollabRole,
        onBeforeApply: (() -> Unit)? = null,
        onApplied: (String) -> Unit = {}
    ) {
        if (_actionBusy.value) return
        viewModelScope.launch {
            _actionBusy.value = true
            onBeforeApply?.invoke()
            val res = repository.acceptSuggestion(
                collabId = suggestion.collabId,
                suggestion = suggestion,
                trackOwnerId = trackOwnerId,
                mySettings = mySettings,
                myRole = myRole
            )
            _actionBusy.value = false
            res.onSuccess { appliedValue ->
                _toastMessage.value = if (suggestion.isFolderSuggestion()) {
                    "${suggestion.scopeBadge()} suggestion applied"
                } else {
                    "Suggestion applied to lyrics"
                }
                onApplied(appliedValue)
            }.onFailure { err ->
                _toastMessage.value = err.localizedMessage ?: "Could not apply suggestion"
            }
        }
    }

    fun dismissSuggestion(
        suggestion: CollabSuggestionItem,
        mySettings: UserSettings,
        myRole: CollabRole
    ) {
        viewModelScope.launch {
            val res = repository.dismissSuggestion(
                collabId = suggestion.collabId,
                suggestion = suggestion,
                mySettings = mySettings,
                myRole = myRole
            )
            if (res.isSuccess) {
                _toastMessage.value = "Suggestion dismissed"
            } else {
                _toastMessage.value = res.exceptionOrNull()?.localizedMessage ?: "Could not dismiss suggestion"
            }
        }
    }

    fun deleteSuggestion(collabId: String, suggestionId: String) {
        viewModelScope.launch {
            val res = repository.deleteSuggestion(collabId, suggestionId, currentUserId)
            if (res.isFailure) {
                _toastMessage.value = res.exceptionOrNull()?.localizedMessage ?: "Could not delete suggestion"
            }
        }
    }

    fun logActivity(
        collab: CollabProjectItem?,
        trackId: String = "",
        actionType: String,
        summary: String,
        detail: String = "",
        mySettings: UserSettings,
        myRole: CollabRole
    ) {
        if (collab == null || collab.id.isBlank()) return
        viewModelScope.launch {
            repository.logActivity(
                collab = collab,
                trackId = trackId,
                actionType = actionType,
                summary = summary,
                detail = detail,
                mySettings = mySettings,
                myRole = myRole
            )
        }
    }
}
