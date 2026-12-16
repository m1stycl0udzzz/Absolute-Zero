package com.example.ui.screens

import android.content.Intent
import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.ChatBubbleOutline
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.FolderZip
import androidx.compose.material.icons.rounded.Group
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Image
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.PictureAsPdf
import androidx.compose.material.icons.rounded.RateReview
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.Timeline
import androidx.compose.material.icons.rounded.Upgrade
import androidx.compose.material.icons.rounded.UploadFile
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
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
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.R
import com.example.data.model.CollabPresenceItem
import com.example.data.model.CollabRole
import com.example.data.model.CollabScopeType
import com.example.data.model.CommentTargetType
import com.example.data.model.PresetGenres
import com.example.data.model.ProjectFolder
import com.example.data.model.ProjectType
import com.example.data.model.PublicProfile
import com.example.data.model.RequestStatus
import com.example.data.model.SortMode
import com.example.data.model.TrackItem
import com.example.data.model.VersionHistoryEntry
import com.example.data.model.folderCollabId
import androidx.compose.ui.graphics.toArgb
import com.example.export.ExportShareHelper
import com.example.export.LineDiffEngine
import com.example.export.PdfExportEngine
import com.example.ui.components.AccentFilledButton
import com.example.ui.components.AccentGradientIcon
import com.example.ui.components.AccentGradientText
import com.example.ui.components.BubblyIconButton
import com.example.ui.components.CollabActivitySheet
import com.example.ui.components.CollabCommentsSheet
import com.example.ui.components.CollabRolePill
import com.example.ui.components.CollabSuggestionsSheet
import com.example.ui.components.CollabTeamBannerStrip
import com.example.ui.components.CollabTeamSheet
import com.example.ui.components.CommentTargetDraft
import com.example.ui.components.ConfirmDeleteDialog
import com.example.ui.components.CoverArtBox
import com.example.ui.components.CoverArtDialog
import com.example.ui.components.CropCoverDialog
import com.example.ui.components.FolderDetailsDialog
import com.example.ui.components.ImeClosingBackHandler
import com.example.ui.components.PdfExportScope
import com.example.ui.components.PdfPreviewSheet
import com.example.ui.components.ProjectCardCreatorDialog
import com.example.ui.components.ProposeFolderSuggestionDialog
import com.example.ui.components.SearchAndSortBar
import com.example.ui.components.StatusPickerDialog
import com.example.ui.components.StatusPill
import com.example.ui.components.TrackDetailsDialog
import com.example.ui.components.VersionHistorySheet
import com.example.ui.components.formatTimestampDate
import com.example.ui.theme.LocalStudioTheme
import com.example.ui.viewmodel.CollabSnapshot
import com.example.ui.viewmodel.CollabViewModel
import com.example.ui.viewmodel.SocialSnapshot
import com.example.ui.viewmodel.SocialViewModel
import com.example.ui.viewmodel.StudioSnapshot
import com.example.ui.viewmodel.StudioViewModel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

private data class FolderVersionSignature(
    val type: String,
    val name: String,
    val genre: String,
    val mood: String,
    val targetDate: String,
    val notes: String,
    val status: String,
    val coverFileName: String,
    val tracks: List<String>
)

@Composable
fun FolderScreen(
    folderId: String,
    ownerId: String = "",
    snapshot: StudioSnapshot,
    viewModel: StudioViewModel,
    collabSnapshot: CollabSnapshot = CollabSnapshot(),
    collabViewModel: CollabViewModel? = null,
    socialViewModel: SocialViewModel? = null,
    socialSnapshot: SocialSnapshot = SocialSnapshot(),
    onOpenFolderScreen: (ownerId: String, folderId: String) -> Unit = { _, _ -> },
    onBackToHub: () -> Unit,
    onOpenTrack: (String, String) -> Unit,
    onOpenInbox: (String?) -> Unit = {},
    onOpenSettings: () -> Unit
) {
    val myUid = snapshot.settings.userId
    val resolvedOwnerId = ownerId.ifBlank { myUid }
    val isOwnFolder = resolvedOwnerId == myUid
    val studioTheme = LocalStudioTheme.current

    var fallbackFolder by remember(resolvedOwnerId, folderId) { mutableStateOf<ProjectFolder?>(null) }
    var fallbackTracks by remember(resolvedOwnerId, folderId) { mutableStateOf<List<TrackItem>>(emptyList()) }
    var fallbackDone by remember(resolvedOwnerId, folderId) { mutableStateOf(isOwnFolder) }

    val liveFolder = if (isOwnFolder) {
        snapshot.folders.firstOrNull { it.id == folderId }
    } else {
        collabSnapshot.sharedFolders.firstOrNull { it.userId == resolvedOwnerId && it.id == folderId }
    }

    LaunchedEffect(resolvedOwnerId, folderId, isOwnFolder, liveFolder == null) {
        if (!isOwnFolder && liveFolder == null && collabViewModel != null) {
            fallbackDone = false
            val (fetchedFolder, fetchedTracks) = collabViewModel.fetchSharedFolderFallback(resolvedOwnerId, folderId)
            fallbackFolder = fetchedFolder
            fallbackTracks = fetchedTracks
            fallbackDone = true
        } else if (isOwnFolder || liveFolder != null) {
            fallbackDone = true
        }
    }

    val folder = liveFolder ?: if (!isOwnFolder) fallbackFolder else null

    if (folder == null) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .windowInsetsPadding(WindowInsets.safeDrawing),
            contentAlignment = Alignment.Center
        ) {
            if (!isOwnFolder && (!collabSnapshot.isLoaded || !fallbackDone)) {
                androidx.compose.material3.CircularProgressIndicator(color = studioTheme.primaryColor)
            } else {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text("Project not found", style = MaterialTheme.typography.titleMedium)
                    Spacer(modifier = Modifier.height(8.dp))
                    TextButton(onClick = onBackToHub) {
                        Text("Back to Hub")
                    }
                }
            }
        }
        return
    }

    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val type = folder.projectType()

    val myRole = collabViewModel?.let { collabSnapshot.effectiveRoleForFolder(folder, it.currentUserId) }
        ?: CollabRole.HOST
    val canEditMeta = myRole.canEditMetadataAndCover
    val canWrite = myRole.canWriteLyricsAndNotes
    val canFeedback = myRole.canComment || myRole.canUseSuggestions
    val canManageVersions = myRole.canManageVersionHistory

    val liveSharedTracks = remember(isOwnFolder, snapshot.tracks, collabSnapshot.sharedTracks, folder.id, folder.userId) {
        if (isOwnFolder) snapshot.tracksInFolder(folder.id)
        else collabSnapshot.tracksInSharedFolder(folder.userId, folder.id)
    }
    val folderTracksPool = if (!isOwnFolder && liveSharedTracks.isEmpty() && fallbackTracks.isNotEmpty()) {
        fallbackTracks
    } else {
        liveSharedTracks
    }

    var searchQuery by remember { mutableStateOf("") }
    var showNewTrackDialog by remember { mutableStateOf(false) }
    var editingTrack by remember { mutableStateOf<TrackItem?>(null) }
    var statusTrack by remember { mutableStateOf<TrackItem?>(null) }
    var coverTargetFolder by remember { mutableStateOf(false) }
    var coverTargetTrack by remember { mutableStateOf<TrackItem?>(null) }
    var pendingFolderCropUri by remember { mutableStateOf<Uri?>(null) }
    var pendingTrackCropTarget by remember { mutableStateOf<Pair<TrackItem, Uri>?>(null) }
    var deletingTrack by remember { mutableStateOf<TrackItem?>(null) }
    var showVersionHistory by remember { mutableStateOf(false) }
    var dismissedUpgrade by remember(folder.id, folder.type) { mutableStateOf(false) }

    // Collaboration modals & live state
    var showTeamSheetTab by remember { mutableStateOf<String?>(null) }
    var showFolderComments by remember { mutableStateOf(false) }
    var activeTrackCommentTarget by remember { mutableStateOf<TrackItem?>(null) }
    var showSuggestionsSheet by remember { mutableStateOf(false) }
    var showProposeFolderSuggestion by remember { mutableStateOf(false) }
    var showActivitySheet by remember { mutableStateOf(false) }
    var showBookletPdfSheet by remember { mutableStateOf(false) }
    var showProjectCardSheet by remember { mutableStateOf(false) }
    var showFolderExportMenu by remember { mutableStateOf(false) }
    var showFolderOverflowMenu by remember { mutableStateOf(false) }
    var showTopFeedbackMenu by remember { mutableStateOf(false) }
    var showHeroFeedbackMenu by remember { mutableStateOf(false) }
    var editingCurrentFolder by remember { mutableStateOf(false) }
    var pendingExportVersionEntry by remember { mutableStateOf<VersionHistoryEntry?>(null) }
    var exportingZip by remember { mutableStateOf(false) }
    var inspectedMember by remember { mutableStateOf<PublicProfile?>(null) }
    var messageTargetArtist by remember { mutableStateOf<PublicProfile?>(null) }

    val sortMode = SortMode.fromKey(snapshot.settings.folderSort)
    val genreSuggestions = remember(snapshot.folders, snapshot.tracks) {
        snapshot.allKnownGenres(PresetGenres)
    }

    val rawTracks = StudioViewModel.sortTracks(folderTracksPool, sortMode)
    val filteredTracks = if (searchQuery.isBlank()) {
        rawTracks
    } else {
        val q = searchQuery.trim()
        rawTracks.filter { t ->
            t.name.contains(q, ignoreCase = true) ||
                t.genre.contains(q, ignoreCase = true) ||
                t.status.contains(q, ignoreCase = true) ||
                t.mood.contains(q, ignoreCase = true)
        }
    }

    val totalTracks = rawTracks.size
    val finishedTracks = rawTracks.count { it.status == "Finished" }

    val folderVersions by remember(folder.userId, folder.id, canManageVersions) {
        if (canManageVersions) viewModel.observeFolderVersions(folder.userId, folder.id)
        else flowOf(emptyList())
    }.collectAsStateWithLifecycle(initialValue = emptyList())

    val fCollabId = folderCollabId(folder.userId, folder.id)
    val folderCollab = collabViewModel?.syntheticFolderCollab(
        folder = folder,
        ownerProfile = socialSnapshot.profilesByUid[folder.userId],
        trackIdsInFolder = rawTracks.map { it.id }
    )
    val allFolderScopeComments by remember(folder.userId, folder.id, collabViewModel) {
        collabViewModel?.observeCommentsForFolderScope(folder.userId, folder.id)
            ?: flowOf(emptyList())
    }.collectAsStateWithLifecycle(initialValue = emptyList())
    val folderTrackIds = remember(folderTracksPool) {
        folderTracksPool.map { it.id }.sorted()
    }
    val allFolderSuggestions by remember(folder.userId, folder.id, folderTrackIds, collabViewModel) {
        collabViewModel?.observeSuggestionsForFolderScope(folder.userId, folder.id, folderTrackIds)
            ?: flowOf(emptyList())
    }.collectAsStateWithLifecycle(initialValue = emptyList())
    val folderActivities by remember(folder.userId, folder.id, collabViewModel) {
        collabViewModel?.observeActivityForFolderScope(folder.userId, folder.id)
            ?: flowOf(emptyList())
    }.collectAsStateWithLifecycle(initialValue = emptyList())
    val openFolderSuggestionCount = remember(allFolderSuggestions) {
        allFolderSuggestions.count { it.isOpen() }
    }
    val wholeFolderComments = remember(allFolderScopeComments) {
        allFolderScopeComments.filter { it.targetType == CommentTargetType.FOLDER }
    }
    val wholeFolderCommentsCount = wholeFolderComments.size
    val trackCommentCounts = remember(allFolderScopeComments) {
        allFolderScopeComments.filter { it.trackId.isNotBlank() }
            .groupingBy { it.trackId }
            .eachCount()
    }
    val folderPresence by remember(folder.userId, folder.id, folderTrackIds, collabViewModel) {
        collabViewModel?.observePresenceForFolderScope(folder.userId, folder.id, folderTrackIds)
            ?: flowOf(emptyList())
    }.collectAsStateWithLifecycle(initialValue = emptyList())
    val activeOtherPresence = remember(folderPresence, myUid) {
        folderPresence.filter { it.isActive() && it.userId != myUid }
            .distinctBy { it.userId }
    }
    val isActiveFolderCollab = collabViewModel != null && folderCollab?.isActiveCollaboration() == true
    LaunchedEffect(isActiveFolderCollab, fCollabId, snapshot.settings.userId, snapshot.settings.displayName, snapshot.settings.username) {
        if (isActiveFolderCollab && collabViewModel != null) {
            while (true) {
                collabViewModel.publishPresence(
                    collabId = fCollabId,
                    mySettings = snapshot.settings,
                    scopeType = CollabScopeType.FOLDER
                )
                delay(20_000L)
            }
        }
    }
    DisposableEffect(isActiveFolderCollab, fCollabId) {
        onDispose {
            if (isActiveFolderCollab) {
                collabViewModel?.clearPresence(fCollabId)
            }
        }
    }

    val exportFolderJsonLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/json")
    ) { destUri ->
        if (destUri != null) {
            scope.launch {
                val payload = viewModel.buildFolderExportJson(folder, rawTracks)
                if (payload.isNullOrBlank()) {
                    viewModel.showToast("Could not build folder backup.")
                } else {
                    val res = runCatching {
                        context.contentResolver.openOutputStream(destUri)?.use { out ->
                            out.write(payload.toByteArray(Charsets.UTF_8))
                            out.flush()
                        } ?: error("Unable to open destination file.")
                    }
                    viewModel.showToast(
                        if (res.isSuccess) "Exported folder backup (.json)"
                        else (res.exceptionOrNull()?.localizedMessage ?: "Failed to save folder backup.")
                    )
                }
            }
        }
    }

    val exportVersionJsonLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/json")
    ) { destUri ->
        val entry = pendingExportVersionEntry
        pendingExportVersionEntry = null
        if (destUri != null && entry != null) {
            scope.launch {
                val payload = viewModel.buildVersionExportJson(entry)
                val res = runCatching {
                    context.contentResolver.openOutputStream(destUri)?.use { out ->
                        out.write(payload.toByteArray(Charsets.UTF_8))
                        out.flush()
                    } ?: error("Unable to open destination file.")
                }
                viewModel.showToast(
                    if (res.isSuccess) "Exported version “${entry.summaryTitle()}”"
                    else (res.exceptionOrNull()?.localizedMessage ?: "Failed to save version backup.")
                )
            }
        }
    }

    val importBackupJsonLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { srcUri ->
        if (srcUri != null) {
            scope.launch {
                val raw = runCatching {
                    context.contentResolver.openInputStream(srcUri)?.use { input ->
                        input.bufferedReader(Charsets.UTF_8).readText()
                    }
                }.getOrNull()
                if (raw.isNullOrBlank()) {
                    viewModel.showToast("Could not read selected backup file.")
                } else {
                    viewModel.importJsonPayload(rawJson = raw, targetFolderId = folder.id)
                }
            }
        }
    }

    val saveZipLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/zip")
    ) { destUri ->
        if (destUri != null && !exportingZip) {
            exportingZip = true
            viewModel.showToast("Packaging project bundle…")
            val primaryArgb = studioTheme.primaryColor.toArgb()
            val secondaryArgb = studioTheme.secondaryColor.toArgb()
            val ownerHandle = socialSnapshot.profilesByUid[folder.userId]?.username?.takeIf { it.isNotBlank() }
                ?: snapshot.settings.username
            scope.launch {
                val safeZipName = "${ExportShareHelper.sanitizeFileName(folder.name, "Project")}_Pack.zip"
                val tempZip = ExportShareHelper.createTempExportFile(context, safeZipName)
                val memosByTrack = rawTracks.associate { tr ->
                    tr.id to snapshot.memosForTrack(tr.id)
                }
                val zipRes = viewModel.exportProjectPackZip(
                    context = context,
                    folder = folder,
                    tracks = rawTracks,
                    memosByTrackId = memosByTrack,
                    ownerHandle = ownerHandle,
                    accentPrimaryArgb = primaryArgb,
                    accentSecondaryArgb = secondaryArgb,
                    outFile = tempZip
                )
                zipRes.onSuccess { zFile ->
                    val copyRes = ExportShareHelper.copyFileToContentUri(context, zFile, destUri)
                    viewModel.showToast(
                        if (copyRes.isSuccess) "Saved $safeZipName"
                        else (copyRes.exceptionOrNull()?.localizedMessage ?: "Failed to save ZIP")
                    )
                }.onFailure { err ->
                    viewModel.showToast(err.localizedMessage ?: "Failed to package project ZIP")
                }
                exportingZip = false
            }
        }
    }

    // Writer / editable folder notes sync
    var folderNotesDraft by remember(folder.id) { mutableStateOf(folder.notes) }
    var hasPendingNotesSave by remember(folder.id) { mutableStateOf(false) }
    var folderDirtyInSession by remember(folder.id) { mutableStateOf(false) }
    var openedTrackInSession by remember(folder.id) { mutableStateOf(false) }
    var baselineSignature by remember(folder.id) { mutableStateOf<FolderVersionSignature?>(null) }
    var autoSavedOnExit by remember(folder.id) { mutableStateOf(false) }
    val isHydrated = isOwnFolder || (collabSnapshot.isLoaded && fallbackDone)

    val currentSignature = remember(folder, rawTracks, folderNotesDraft) {
        FolderVersionSignature(
            type = folder.type,
            name = folder.name,
            genre = folder.genre,
            mood = folder.mood,
            targetDate = folder.targetDate,
            notes = folderNotesDraft,
            status = folder.status,
            coverFileName = folder.coverFileName,
            tracks = rawTracks.map {
                "${it.id}:${it.orderIndex}:${it.name}:${it.status}:${it.bpm}:${it.genre}:${it.mood}:${it.lyrics.hashCode()}:${it.notes.hashCode()}"
            }
        )
    }

    LaunchedEffect(folder.id, isHydrated, currentSignature, folderDirtyInSession, openedTrackInSession) {
        if (isHydrated && (baselineSignature == null || (!folderDirtyInSession && !openedTrackInSession))) {
            baselineSignature = currentSignature
        }
    }

    LaunchedEffect(folder.notes) {
        if (!hasPendingNotesSave) {
            folderNotesDraft = folder.notes
        }
    }
    LaunchedEffect(hasPendingNotesSave, folderNotesDraft) {
        if (hasPendingNotesSave && canWrite) {
            delay(500)
            viewModel.saveWriterFolderNotes(folder.userId, folder.id, folderNotesDraft)
            hasPendingNotesSave = false
        }
    }

    fun closeFolderWithAutoSave() {
        if (hasPendingNotesSave && canWrite) {
            viewModel.saveWriterFolderNotes(folder.userId, folder.id, folderNotesDraft)
            hasPendingNotesSave = false
        }
        val signatureChanged = baselineSignature != null && baselineSignature != currentSignature
        val changed = (folderDirtyInSession || openedTrackInSession) && signatureChanged
        if (canManageVersions && !autoSavedOnExit && changed) {
            autoSavedOnExit = true
            val snapshotFolder = if (canWrite && folderNotesDraft != folder.notes) {
                folder.copy(notes = folderNotesDraft)
            } else {
                folder
            }
            viewModel.saveFolderVersionSnapshot(
                ownerId = folder.userId,
                folder = snapshotFolder,
                tracks = rawTracks,
                mySettings = snapshot.settings,
                saveKind = "auto",
                silent = true
            )
        }
        onBackToHub()
    }

    BackHandler { closeFolderWithAutoSave() }
    ImeClosingBackHandler()

    // Member profile inspection sheet
    inspectedMember?.let { rawArtist ->
        val artist = socialSnapshot.profilesByUid[rawArtist.userId] ?: rawArtist
        val actionBusy = socialViewModel?.actionBusy?.collectAsStateWithLifecycle()?.value ?: false
        ArtistProfileBottomSheet(
            artist = artist,
            myUid = myUid,
            socialSnapshot = socialSnapshot,
            socialViewModel = socialViewModel,
            collabSnapshot = collabSnapshot,
            mySettings = snapshot.settings,
            actionBusy = actionBusy,
            loadSpotlightTrack = { uid -> socialViewModel?.loadSpotlightTrack(uid) },
            loadSpotlightFolder = { uid -> socialViewModel?.loadSpotlightFolder(uid) },
            onOpenStudioTrack = onOpenTrack,
            onOpenFolderScreen = onOpenFolderScreen,
            onSendFriendRequest = { socialViewModel?.sendFriendRequest(snapshot.settings, artist) },
            onAcceptFriendRequest = { reqId -> socialViewModel?.respondToFriendRequest(reqId, true) },
            onDeclineFriendRequest = { reqId -> socialViewModel?.respondToFriendRequest(reqId, false) },
            onRemoveOrCancelFriend = { reqId, wasAccepted ->
                socialViewModel?.removeFriendOrCancelRequest(reqId, wasAccepted)
            },
            onOpenMessageComposer = {
                inspectedMember = null
                val existingConv = socialSnapshot.findDirectConversation(artist.userId)
                if (existingConv != null) {
                    onOpenInbox(existingConv.id)
                } else {
                    messageTargetArtist = artist
                }
            },
            onDismiss = { inspectedMember = null }
        )
    }

    messageTargetArtist?.let { target ->
        val actionBusy = socialViewModel?.actionBusy?.collectAsStateWithLifecycle()?.value ?: false
        val isFriend = socialSnapshot.isAcceptedFriend(target.userId)
        MessageComposerDialog(
            target = target,
            isFriend = isFriend,
            busy = actionBusy,
            onSend = { text ->
                socialViewModel?.sendMessageRequestOrStartChat(
                    mySettings = snapshot.settings,
                    target = target,
                    messageText = text
                ) { convId ->
                    messageTargetArtist = null
                    onOpenInbox(convId)
                }
            },
            onDismiss = { messageTargetArtist = null }
        )
    }

    if (showVersionHistory && canManageVersions) {
        VersionHistorySheet(
            targetTitle = folder.name,
            scopeType = "folder",
            versions = folderVersions,
            onCompareToLive = { entry ->
                LineDiffEngine.compareFolderSnapshotToLive(entry, folder, rawTracks)
            },
            onCreateManualSave = { label ->
                val snapshotFolder = if (canWrite && folderNotesDraft != folder.notes) {
                    folder.copy(notes = folderNotesDraft)
                } else {
                    folder
                }
                viewModel.saveFolderVersionSnapshot(
                    ownerId = folder.userId,
                    folder = snapshotFolder,
                    tracks = rawTracks,
                    mySettings = snapshot.settings,
                    label = label,
                    saveKind = "manual"
                )
                collabViewModel?.logActivity(
                    collab = folderCollab,
                    actionType = "version_saved",
                    summary = "Saved project snapshot${if (label.isNotBlank()) " “$label”" else ""}",
                    detail = folder.name,
                    mySettings = snapshot.settings,
                    myRole = myRole
                )
            },
            onRevert = { entry ->
                viewModel.revertToFolderVersion(
                    ownerId = folder.userId,
                    currentFolder = folder,
                    currentTracks = rawTracks,
                    entry = entry,
                    mySettings = snapshot.settings
                ) { ok ->
                    if (ok) {
                        folderDirtyInSession = false
                        openedTrackInSession = false
                        baselineSignature = null
                        showVersionHistory = false
                        collabViewModel?.logActivity(
                            collab = folderCollab,
                            actionType = "version_reverted",
                            summary = "Reverted project to “${entry.summaryTitle()}”",
                            mySettings = snapshot.settings,
                            myRole = myRole
                        )
                    }
                }
            },
            onDelete = { entry ->
                viewModel.deleteVersionSnapshot(folder.userId, entry)
            },
            onExportEntry = { entry ->
                pendingExportVersionEntry = entry
                val safe = ExportShareHelper.sanitizeFileName("${folder.name}_${entry.summaryTitle()}", "folder_version")
                exportVersionJsonLauncher.launch("${safe}.azversion.json")
            },
            onImportBackupClick = {
                importBackupJsonLauncher.launch(arrayOf("application/json", "*/*"))
            },
            onDismiss = { showVersionHistory = false }
        )
    }

    if (editingCurrentFolder && canEditMeta) {
        FolderDetailsDialog(
            projectType = folder.projectType(),
            existingFolder = folder,
            genreSuggestions = genreSuggestions,
            resolveCoverFile = { if (isOwnFolder) viewModel.getCoverFile(it) else null },
            onSaveCroppedCover = viewModel::saveCroppedCoverBitmap,
            onConfirm = { name, genre, mood, targetDate, notes, coverFileName ->
                viewModel.updateFolder(
                    folderId = folder.id,
                    name = name,
                    genre = genre,
                    mood = mood,
                    targetDate = targetDate,
                    notes = notes,
                    coverFileName = coverFileName,
                    ownerId = folder.userId.ifBlank { viewModel.currentUserId },
                    existingCoverFileName = folder.coverFileName,
                    existingCoverData = folder.coverData
                )
                folderDirtyInSession = true
                editingCurrentFolder = false
            },
            onDismiss = { editingCurrentFolder = false }
        )
    }

    if (showSuggestionsSheet && collabViewModel != null && myRole.canUseSuggestions) {
        val actionBusy by collabViewModel.actionBusy.collectAsStateWithLifecycle()
        val trackTitlesById = remember(rawTracks) {
            rawTracks.associate { it.id to it.name.ifBlank { "Untitled" } }
        }
        CollabSuggestionsSheet(
            titleLabel = "Folder: ${folder.name}",
            trackId = "",
            suggestions = allFolderSuggestions,
            myUid = myUid,
            myRole = myRole,
            socialSnapshot = socialSnapshot,
            busy = actionBusy,
            trackTitlesById = trackTitlesById,
            onProposeNew = if (myRole.canUseSuggestions && folderCollab != null) {
                {
                    showSuggestionsSheet = false
                    showProposeFolderSuggestion = true
                }
            } else null,
            onOpenTrack = { tid ->
                showSuggestionsSheet = false
                openedTrackInSession = true
                onOpenTrack(folder.userId, tid)
            },
            onAcceptSuggestion = { suggestion ->
                val targetTrack = rawTracks.firstOrNull { it.id == suggestion.trackId }
                collabViewModel.acceptSuggestion(
                    suggestion = suggestion,
                    trackOwnerId = folder.userId,
                    mySettings = snapshot.settings,
                    myRole = myRole,
                    onBeforeApply = {
                        if (suggestion.isFolderSuggestion()) {
                            viewModel.saveFolderVersionSnapshot(
                                ownerId = folder.userId,
                                folder = folder,
                                tracks = rawTracks,
                                mySettings = snapshot.settings,
                                label = "Before @${suggestion.authorUsername.ifBlank { "collab" }}'s folder edit",
                                saveKind = "auto",
                                silent = true
                            )
                        } else if (targetTrack != null) {
                            viewModel.saveTrackVersionSnapshot(
                                ownerId = folder.userId,
                                track = targetTrack,
                                mySettings = snapshot.settings,
                                label = "Before @${suggestion.authorUsername.ifBlank { "collab" }}'s edit",
                                saveKind = "auto",
                                silent = true
                            )
                        }
                    }
                )
            },
            onDismissSuggestion = { suggestion ->
                collabViewModel.dismissSuggestion(suggestion, snapshot.settings, myRole)
            },
            onDeleteSuggestion = { suggestion ->
                collabViewModel.deleteSuggestion(suggestion.collabId, suggestion.id)
            },
            onInspectAuthor = { inspectedMember = it },
            onDismiss = { showSuggestionsSheet = false }
        )
    }

    if (showProposeFolderSuggestion && collabViewModel != null && folderCollab != null && myRole.canUseSuggestions) {
        ProposeFolderSuggestionDialog(
            folder = folder,
            tracks = rawTracks,
            resolveFolderCoverFile = { if (isOwnFolder) viewModel.getCoverFile(folder.coverFileName) else null },
            encodeCoverBitmap = viewModel::encodeGroupIconBitmapData,
            encodeCurrentCoverFile = {
                folder.coverData.ifBlank { viewModel.encodeCoverFileToData(folder.coverFileName) }
            },
            onSubmit = { field, tid, quoted, proposed, currentCoverData, proposedCoverData, note, imageData ->
                collabViewModel.addSuggestion(
                    collab = folderCollab,
                    targetType = CommentTargetType.FOLDER,
                    folderId = folder.id,
                    trackId = tid,
                    quotedText = quoted,
                    proposedText = proposed,
                    note = note,
                    mySettings = snapshot.settings,
                    myRole = myRole,
                    suggestionField = field,
                    currentCoverData = currentCoverData,
                    proposedCoverData = proposedCoverData,
                    imageData = imageData
                ) {
                    showProposeFolderSuggestion = false
                    showSuggestionsSheet = true
                }
            },
            onDismiss = { showProposeFolderSuggestion = false }
        )
    }

    if (showActivitySheet && collabViewModel != null && canWrite) {
        CollabActivitySheet(
            titleLabel = folder.name,
            activities = folderActivities,
            socialSnapshot = socialSnapshot,
            onInspectActor = { inspectedMember = it },
            onDismiss = { showActivitySheet = false }
        )
    }

    if (showBookletPdfSheet && canWrite) {
        val ownerHandle = socialSnapshot.profilesByUid[folder.userId]?.username?.takeIf { it.isNotBlank() }
            ?: snapshot.settings.username
        val primaryArgb = studioTheme.primaryColor.toArgb()
        val secondaryArgb = studioTheme.secondaryColor.toArgb()
        PdfPreviewSheet(
            title = "Export Project Booklet",
            subtitle = "${folder.name} · ${rawTracks.size} tracks",
            suggestedFileName = "${ExportShareHelper.sanitizeFileName(folder.name, "Project")}_Booklet.pdf",
            exportScope = PdfExportScope.FOLDER_BOOKLET,
            hasReferences = rawTracks.any { it.references.isNotEmpty() },
            onGeneratePdf = { exportOptions, outFile ->
                val folderBmp = viewModel.decodeCoverBitmapForExport(folder.coverFileName, folder.coverData)
                val trackCovers = mutableMapOf<String, android.graphics.Bitmap>()
                rawTracks.forEach { t ->
                    if (t.coverFileName.isNotBlank() || t.coverData.isNotBlank()) {
                        viewModel.decodeCoverBitmapForExport(t.coverFileName, t.coverData)?.let { b ->
                            trackCovers[t.id] = b
                        }
                    }
                }
                PdfExportEngine.generateFolderBookletPdf(
                    context = context,
                    folder = folder,
                    tracks = rawTracks,
                    options = exportOptions,
                    ownerHandle = ownerHandle,
                    folderCoverBitmap = folderBmp,
                    trackCoversById = trackCovers,
                    accentPrimaryArgb = primaryArgb,
                    accentSecondaryArgb = secondaryArgb,
                    outFile = outFile
                )
            },
            onDismiss = { showBookletPdfSheet = false }
        )
    }

    if (showProjectCardSheet && canWrite) {
        val ownerHandle = socialSnapshot.profilesByUid[folder.userId]?.username?.takeIf { it.isNotBlank() }
            ?: snapshot.settings.username
        ProjectCardCreatorDialog(
            folder = folder,
            tracks = rawTracks,
            artistHandle = ownerHandle,
            loadCoverBitmap = {
                viewModel.decodeCoverBitmapForExport(folder.coverFileName, folder.coverData)
            },
            loadTrackCovers = {
                val trackCovers = mutableMapOf<String, android.graphics.Bitmap>()
                rawTracks.forEach { t ->
                    if (t.coverFileName.isNotBlank() || t.coverData.isNotBlank()) {
                        viewModel.decodeCoverBitmapForExport(t.coverFileName, t.coverData)?.let { b ->
                            trackCovers[t.id] = b
                        }
                    }
                }
                trackCovers
            },
            onDismiss = { showProjectCardSheet = false }
        )
    }

    // Team & Chat sheet
    if (showTeamSheetTab != null && collabViewModel != null && folderCollab != null) {
        CollabTeamSheet(
            collab = folderCollab,
            myUid = myUid,
            mySettings = snapshot.settings,
            myRole = myRole,
            pendingInvites = collabSnapshot.pendingOutgoingInvitesFor(folderCollab.id),
            socialSnapshot = socialSnapshot,
            collabViewModel = collabViewModel,
            presenceItems = folderPresence,
            initialTab = showTeamSheetTab ?: "team",
            onInspectMember = { inspectedMember = it },
            onLeftCollab = onBackToHub,
            onDismiss = { showTeamSheetTab = null }
        )
    }

    // Folder Comments sheet
    if (showFolderComments && collabViewModel != null && folderCollab != null && myRole.canComment) {
        CollabCommentsSheet(
            targetDraft = CommentTargetDraft(
                targetType = CommentTargetType.FOLDER,
                titleLabel = "Folder: ${folder.name}",
                folderId = folder.id
            ),
            comments = wholeFolderComments,
            myUid = myUid,
            myRole = myRole,
            socialSnapshot = socialSnapshot,
            allowedMemberUids = folderCollab.memberUids.toSet(),
            onPostComment = { text, imageData ->
                collabViewModel.addComment(
                    collab = folderCollab,
                    targetType = CommentTargetType.FOLDER,
                    folderId = folder.id,
                    trackId = "",
                    text = text,
                    imageData = imageData,
                    mySettings = snapshot.settings,
                    myRole = myRole,
                    profilesByUid = socialSnapshot.profilesByUid
                )
            },
            onToggleResolve = { c ->
                collabViewModel.toggleResolveComment(c.collabId, c.id, !c.resolved)
            },
            onDeleteComment = { c ->
                collabViewModel.deleteComment(c.collabId, c.id)
            },
            onInspectAuthor = { inspectedMember = it },
            onDismiss = { showFolderComments = false }
        )
    }

    // Track Comments sheet triggered directly from folder tracklist row
    activeTrackCommentTarget?.let { targetTrack ->
        if (collabViewModel != null && myRole.canComment) {
            val trackRole = collabSnapshot.effectiveRoleForTrack(targetTrack, folder, myUid)
                ?: myRole
            val targetCollab = collabSnapshot.primaryCollabForTrack(targetTrack, folder, myUid)
                ?: collabViewModel.syntheticTrackCollab(
                    track = targetTrack,
                    ownerProfile = socialSnapshot.profilesByUid[targetTrack.userId]
                )
            val commentsForThisTrack = remember(allFolderScopeComments, targetTrack.id) {
                allFolderScopeComments.filter { it.trackId == targetTrack.id }
            }
            CollabCommentsSheet(
                targetDraft = CommentTargetDraft(
                    targetType = CommentTargetType.TRACK,
                    titleLabel = "Song: ${targetTrack.name}",
                    folderId = folder.id,
                    trackId = targetTrack.id
                ),
                comments = commentsForThisTrack,
                myUid = myUid,
                myRole = trackRole,
                socialSnapshot = socialSnapshot,
                allowedMemberUids = (targetCollab.memberUids + folderCollab?.memberUids.orEmpty()).toSet(),
                onPostComment = { text, imageData ->
                    collabViewModel.addComment(
                        collab = targetCollab,
                        targetType = CommentTargetType.TRACK,
                        folderId = folder.id,
                        trackId = targetTrack.id,
                        text = text,
                        imageData = imageData,
                        mySettings = snapshot.settings,
                        myRole = trackRole,
                        profilesByUid = socialSnapshot.profilesByUid
                    )
                },
                onToggleResolve = { c ->
                    collabViewModel.toggleResolveComment(c.collabId, c.id, !c.resolved)
                },
                onDeleteComment = { c ->
                    collabViewModel.deleteComment(c.collabId, c.id)
                },
                onInspectAuthor = { inspectedMember = it },
                onDismiss = { activeTrackCommentTarget = null }
            )
        }
    }

    // Standard Folder/Track management dialogs (Host & Admin only)
    if (showNewTrackDialog && canEditMeta) {
        val targetFolders = if (isOwnFolder) snapshot.folders else listOf(folder)
        TrackDetailsDialog(
            parentFolder = folder,
            allFolders = targetFolders,
            existingTrack = null,
            genreSuggestions = genreSuggestions,
            resolveCoverFile = { if (isOwnFolder) viewModel.getCoverFile(it) else null },
            onSaveCroppedCover = viewModel::saveCroppedCoverBitmap,
            onConfirm = { _, name, genre, bpm, mood, coverFileName ->
                showNewTrackDialog = false
                folderDirtyInSession = true
                openedTrackInSession = true
                viewModel.createTrackAndOpen(
                    folderId = folder.id,
                    name = name,
                    genre = genre,
                    bpm = bpm,
                    mood = mood,
                    coverFileName = if (isOwnFolder) coverFileName else "",
                    ownerId = folder.userId,
                    existingFolderTracks = rawTracks
                ) { newTrackId ->
                    onOpenTrack(folder.userId, newTrackId)
                }
            },
            onDismiss = { showNewTrackDialog = false }
        )
    }

    editingTrack?.let { track ->
        if (canEditMeta) {
            val targetFolders = if (isOwnFolder) snapshot.folders else listOf(folder)
            TrackDetailsDialog(
                parentFolder = folder,
                allFolders = targetFolders,
                existingTrack = track,
                genreSuggestions = genreSuggestions,
                resolveCoverFile = { if (isOwnFolder) viewModel.getCoverFile(it) else null },
                onSaveCroppedCover = viewModel::saveCroppedCoverBitmap,
                onDuplicate = {
                    folderDirtyInSession = true
                    viewModel.duplicateTrack(track)
                    editingTrack = null
                },
                onConfirm = { targetFolderId, name, genre, bpm, mood, coverFileName ->
                    val effectiveTarget = if (isOwnFolder) targetFolderId else folder.id
                    folderDirtyInSession = true
                    viewModel.updateTrackDetails(track, effectiveTarget, name, genre, bpm, mood, coverFileName)
                    editingTrack = null
                },
                onDismiss = { editingTrack = null }
            )
        }
    }

    statusTrack?.let { track ->
        if (canEditMeta) {
            StatusPickerDialog(
                currentStatus = track.trackStatus(),
                onSelect = { newStatus ->
                    folderDirtyInSession = true
                    viewModel.updateTrackStatus(track.id, newStatus, ownerId = track.userId)
                    statusTrack = null
                },
                onDismiss = { statusTrack = null }
            )
        }
    }

    if (coverTargetFolder && canEditMeta) {
        CoverArtDialog(
            isTrack = false,
            hasCustomCover = folder.coverFileName.isNotBlank() || folder.coverData.isNotBlank(),
            onUploadPickedUri = { uri ->
                coverTargetFolder = false
                pendingFolderCropUri = uri
            },
            onRemoveCover = {
                folderDirtyInSession = true
                viewModel.updateFolderCover(folder, "", ownerId = folder.userId)
                coverTargetFolder = false
            },
            onDismiss = { coverTargetFolder = false }
        )
    }

    pendingFolderCropUri?.let { uri ->
        CropCoverDialog(
            imageUri = uri,
            onCropped = { bitmap ->
                pendingFolderCropUri = null
                scope.launch {
                    val fileName = viewModel.saveCroppedCoverBitmap(bitmap)
                    folderDirtyInSession = true
                    viewModel.updateFolderCover(folder, fileName, ownerId = folder.userId)
                }
            },
            onDismiss = { pendingFolderCropUri = null }
        )
    }

    coverTargetTrack?.let { track ->
        if (canEditMeta) {
            CoverArtDialog(
                isTrack = true,
                hasCustomCover = track.coverFileName.isNotBlank() || track.coverData.isNotBlank(),
                onUploadPickedUri = { uri ->
                    coverTargetTrack = null
                    pendingTrackCropTarget = track to uri
                },
                onRemoveCover = {
                    folderDirtyInSession = true
                    viewModel.updateTrackCover(track, "")
                    coverTargetTrack = null
                },
                onDismiss = { coverTargetTrack = null }
            )
        }
    }

    pendingTrackCropTarget?.let { (track, uri) ->
        CropCoverDialog(
            imageUri = uri,
            onCropped = { bitmap ->
                pendingTrackCropTarget = null
                scope.launch {
                    val fileName = viewModel.saveCroppedCoverBitmap(bitmap)
                    folderDirtyInSession = true
                    viewModel.updateTrackCover(track, fileName)
                }
            },
            onDismiss = { pendingTrackCropTarget = null }
        )
    }

    deletingTrack?.let { track ->
        if (canEditMeta) {
            ConfirmDeleteDialog(
                title = "Delete “${track.name}”?",
                message = "This track and its lyrics will be deleted.",
                onConfirm = {
                    folderDirtyInSession = true
                    viewModel.deleteTrack(track)
                    deletingTrack = null
                },
                onDismiss = { deletingTrack = null }
            )
        }
    }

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
                        onClick = { closeFolderWithAutoSave() },
                        shape = RoundedCornerShape(999.dp),
                        color = studioTheme.cardColor,
                        border = BorderStroke(1.dp, studioTheme.softCardBorder),
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("back_to_hub_button")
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
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        if (collabViewModel != null) {
                            if (canFeedback) {
                                val combinedFeedbackCount = wholeFolderCommentsCount +
                                    if (myRole.canUseSuggestions) openFolderSuggestionCount else 0
                                Box {
                                    BubblyIconButton(
                                        icon = Icons.Rounded.ChatBubbleOutline,
                                        contentDescription = "Comments and suggestions",
                                        onClick = {
                                            if (myRole.canUseSuggestions) {
                                                showTopFeedbackMenu = true
                                            } else {
                                                showFolderComments = true
                                            }
                                        },
                                        badgeCount = combinedFeedbackCount,
                                        highlighted = combinedFeedbackCount > 0,
                                        testTagName = "folder_comment_button"
                                    )
                                    DropdownMenu(
                                        expanded = showTopFeedbackMenu,
                                        onDismissRequest = { showTopFeedbackMenu = false }
                                    ) {
                                        if (myRole.canComment) {
                                            DropdownMenuItem(
                                                leadingIcon = { Icon(Icons.Rounded.ChatBubbleOutline, contentDescription = null) },
                                                text = {
                                                    Text(
                                                        if (wholeFolderCommentsCount > 0) "Folder Comments ($wholeFolderCommentsCount)"
                                                        else "Folder Comments"
                                                    )
                                                },
                                                onClick = {
                                                    showTopFeedbackMenu = false
                                                    showFolderComments = true
                                                }
                                            )
                                        }
                                        DropdownMenuItem(
                                            leadingIcon = { Icon(Icons.Rounded.RateReview, contentDescription = null) },
                                            text = {
                                                Text(
                                                    if (openFolderSuggestionCount > 0) "Folder Suggestions ($openFolderSuggestionCount)"
                                                    else "Folder Suggestions"
                                                )
                                            },
                                            onClick = {
                                                showTopFeedbackMenu = false
                                                showSuggestionsSheet = true
                                            },
                                            modifier = Modifier.testTag("folder_suggestions_button")
                                        )
                                    }
                                }
                            }
                            val teamCount = (folderCollab?.memberUids?.distinct()?.size ?: 1).let {
                                if (it > 1) it else 0
                            }
                            BubblyIconButton(
                                icon = Icons.Rounded.Group,
                                contentDescription = "Collaboration team & chat",
                                onClick = {
                                    showTeamSheetTab = if (myRole.canManageTeam && teamCount == 0) "manage" else "team"
                                },
                                badgeCount = activeOtherPresence.size,
                                highlighted = activeOtherPresence.isNotEmpty(),
                                testTagName = "folder_team_button"
                            )
                        }
                        if (canWrite) {
                            Box {
                                BubblyIconButton(
                                    icon = Icons.Rounded.MoreVert,
                                    contentDescription = "Folder actions and tools",
                                    onClick = { showFolderOverflowMenu = true },
                                    testTagName = "folder_more_menu_button"
                                )
                                DropdownMenu(
                                    expanded = showFolderOverflowMenu,
                                    onDismissRequest = { showFolderOverflowMenu = false }
                                ) {
                                    if (canEditMeta) {
                                        DropdownMenuItem(
                                            leadingIcon = { Icon(Icons.Rounded.Edit, contentDescription = null) },
                                            text = { Text("Edit Project Details") },
                                            onClick = {
                                                showFolderOverflowMenu = false
                                                editingCurrentFolder = true
                                            },
                                            modifier = Modifier.testTag("folder_edit_details_menu_item")
                                        )
                                    }
                                    if (canManageVersions) {
                                        DropdownMenuItem(
                                            leadingIcon = { Icon(Icons.Rounded.History, contentDescription = null) },
                                            text = { Text("Version History") },
                                            onClick = {
                                                showFolderOverflowMenu = false
                                                showVersionHistory = true
                                            },
                                            modifier = Modifier.testTag("folder_version_history_button")
                                        )
                                    }
                                    DropdownMenuItem(
                                        leadingIcon = { Icon(Icons.Rounded.Download, contentDescription = null) },
                                        text = { Text("Export Folder (.json)") },
                                        onClick = {
                                            showFolderOverflowMenu = false
                                            val safe = ExportShareHelper.sanitizeFileName(folder.name, "Folder")
                                            exportFolderJsonLauncher.launch("${safe}_backup.azfolder.json")
                                        },
                                        modifier = Modifier.testTag("folder_export_json_menu_item")
                                    )
                                    DropdownMenuItem(
                                        leadingIcon = { Icon(Icons.Rounded.UploadFile, contentDescription = null) },
                                        text = { Text("Import Backup (.json)") },
                                        onClick = {
                                            showFolderOverflowMenu = false
                                            importBackupJsonLauncher.launch(arrayOf("application/json", "*/*"))
                                        },
                                        modifier = Modifier.testTag("folder_import_json_menu_item")
                                    )
                                    if (collabViewModel != null) {
                                        DropdownMenuItem(
                                            leadingIcon = { Icon(Icons.Rounded.Timeline, contentDescription = null) },
                                            text = { Text("Activity Feed") },
                                            onClick = {
                                                showFolderOverflowMenu = false
                                                showActivitySheet = true
                                            }
                                        )
                                    }
                                    HorizontalDivider()
                                    DropdownMenuItem(
                                        leadingIcon = { Icon(Icons.Rounded.Settings, contentDescription = null) },
                                        text = { Text(stringResource(R.string.settings_title)) },
                                        onClick = {
                                            showFolderOverflowMenu = false
                                            onOpenSettings()
                                        }
                                    )
                                }
                            }
                        } else {
                            BubblyIconButton(
                                icon = Icons.Rounded.Settings,
                                contentDescription = stringResource(R.string.settings_title),
                                onClick = onOpenSettings,
                                testTagName = "folder_settings_button"
                            )
                        }
                    }
                }
            }

            // Hero Project Card
            item(key = "header") {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Surface(
                        shape = RoundedCornerShape(24.dp),
                        color = studioTheme.cardColor,
                        border = BorderStroke(1.dp, studioTheme.softCardBorder),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(14.dp)
                            ) {
                                CoverArtBox(
                                    coverFile = if (isOwnFolder) viewModel.getCoverFile(folder.coverFileName) else null,
                                    coverData = folder.coverData,
                                    size = 72.dp,
                                    cornerRadius = 3.5.dp,
                                    onClick = { if (canEditMeta) coverTargetFolder = true }
                                )
                                Column(
                                    modifier = Modifier.weight(1f),
                                    verticalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        Text(
                                            text = folder.name,
                                            style = MaterialTheme.typography.headlineMedium,
                                            maxLines = 2,
                                            overflow = TextOverflow.Ellipsis,
                                            modifier = Modifier.weight(1f, fill = false)
                                        )
                                        if (!isOwnFolder) {
                                            CollabRolePill(role = myRole)
                                        }
                                    }
                                    val needsWarn = totalTracks > 0 && !type.isTrackCountValid(totalTracks)
                                    val tail = if (needsWarn) "needs ${type.hint}" else type.hint
                                    Text(
                                        text = "${type.singularLabel} · $totalTracks track${if (totalTracks == 1) "" else "s"} · $tail",
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = if (needsWarn) studioTheme.warningColor else studioTheme.mutedColor
                                    )
                                }
                            }

                            if (totalTracks > 0) {
                                val ratio = (finishedTracks.toFloat() / totalTracks.toFloat()).coerceIn(0f, 1f)
                                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                    Box(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .height(8.dp)
                                            .clip(RoundedCornerShape(999.dp))
                                            .background(studioTheme.borderColor)
                                    ) {
                                        Box(
                                            modifier = Modifier
                                                .fillMaxWidth(ratio)
                                                .fillMaxHeight()
                                                .clip(RoundedCornerShape(999.dp))
                                                .background(studioTheme.accentBrush)
                                        )
                                    }
                                    Text(
                                        text = "$finishedTracks of $totalTracks finished",
                                        style = MaterialTheme.typography.labelMedium,
                                        color = studioTheme.mutedColor
                                    )
                                }
                            }

                            if ((collabViewModel != null && canFeedback) || canWrite) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                if (collabViewModel != null && canFeedback) {
                                    val combinedCount = wholeFolderCommentsCount +
                                        if (myRole.canUseSuggestions) openFolderSuggestionCount else 0
                                    Box(modifier = Modifier.weight(1f)) {
                                        OutlinedButton(
                                            onClick = {
                                                if (myRole.canUseSuggestions) {
                                                    showHeroFeedbackMenu = true
                                                } else {
                                                    showFolderComments = true
                                                }
                                            },
                                            shape = RoundedCornerShape(999.dp),
                                            border = BorderStroke(
                                                1.dp,
                                                if (combinedCount > 0) studioTheme.primaryColor else studioTheme.softCardBorder
                                            ),
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .minimumInteractiveComponentSize()
                                                .testTag("folder_hero_comment_button")
                                        ) {
                                            AccentGradientIcon(
                                                imageVector = Icons.Rounded.ChatBubbleOutline,
                                                contentDescription = null,
                                                modifier = Modifier.size(16.dp)
                                            )
                                            Spacer(modifier = Modifier.width(6.dp))
                                            val label = when {
                                                myRole.canUseSuggestions && combinedCount > 0 -> "Feedback ($combinedCount)"
                                                myRole.canUseSuggestions -> "Comment / Suggest"
                                                wholeFolderCommentsCount > 0 -> "Comments ($wholeFolderCommentsCount)"
                                                else -> "Folder Comments"
                                            }
                                            Text(
                                                text = label,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        }
                                        DropdownMenu(
                                            expanded = showHeroFeedbackMenu,
                                            onDismissRequest = { showHeroFeedbackMenu = false }
                                        ) {
                                            if (myRole.canComment) {
                                                DropdownMenuItem(
                                                    leadingIcon = { Icon(Icons.Rounded.ChatBubbleOutline, contentDescription = null) },
                                                    text = {
                                                        Text(
                                                            if (wholeFolderCommentsCount > 0) "Folder Comments ($wholeFolderCommentsCount)"
                                                            else "Folder Comments"
                                                        )
                                                    },
                                                    onClick = {
                                                        showHeroFeedbackMenu = false
                                                        showFolderComments = true
                                                    }
                                                )
                                            }
                                            DropdownMenuItem(
                                                leadingIcon = { Icon(Icons.Rounded.RateReview, contentDescription = null) },
                                                text = {
                                                    Text(
                                                        if (openFolderSuggestionCount > 0) "Folder Suggestions ($openFolderSuggestionCount)"
                                                        else "Folder Suggestions"
                                                    )
                                                },
                                                onClick = {
                                                    showHeroFeedbackMenu = false
                                                    showSuggestionsSheet = true
                                                }
                                            )
                                        }
                                    }
                                }
                                if (canWrite) {
                                Box(modifier = Modifier.weight(1f)) {
                                    OutlinedButton(
                                        onClick = { showFolderExportMenu = true },
                                        shape = RoundedCornerShape(999.dp),
                                        border = BorderStroke(1.dp, studioTheme.softCardBorder),
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .minimumInteractiveComponentSize()
                                            .testTag("folder_share_tracklist_button")
                                    ) {
                                        AccentGradientIcon(
                                            imageVector = Icons.Rounded.Share,
                                            contentDescription = null,
                                            modifier = Modifier.size(16.dp)
                                        )
                                        Spacer(modifier = Modifier.width(6.dp))
                                        Text("Export & Tools", maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    }
                                    DropdownMenu(
                                        expanded = showFolderExportMenu,
                                        onDismissRequest = { showFolderExportMenu = false }
                                    ) {
                                        if (canEditMeta) {
                                            DropdownMenuItem(
                                                leadingIcon = { Icon(Icons.Rounded.Edit, contentDescription = null) },
                                                text = { Text("Edit Project Details") },
                                                onClick = {
                                                    showFolderExportMenu = false
                                                    editingCurrentFolder = true
                                                }
                                            )
                                            HorizontalDivider()
                                        }
                                        DropdownMenuItem(
                                            leadingIcon = { Icon(Icons.Rounded.Image, contentDescription = null) },
                                            text = { Text("Export Project Card (.png)") },
                                            onClick = {
                                                showFolderExportMenu = false
                                                showProjectCardSheet = true
                                            }
                                        )
                                        DropdownMenuItem(
                                            leadingIcon = { Icon(Icons.Rounded.PictureAsPdf, contentDescription = null) },
                                            text = { Text("Export PDF Booklet") },
                                            onClick = {
                                                showFolderExportMenu = false
                                                showBookletPdfSheet = true
                                            }
                                        )
                                        DropdownMenuItem(
                                            leadingIcon = { Icon(Icons.Rounded.FolderZip, contentDescription = null) },
                                            text = { Text("Export Project Pack (.zip)") },
                                            enabled = !exportingZip,
                                            onClick = {
                                                showFolderExportMenu = false
                                                val safeName = "${ExportShareHelper.sanitizeFileName(folder.name, "Project")}_Pack.zip"
                                                saveZipLauncher.launch(safeName)
                                            }
                                        )
                                        DropdownMenuItem(
                                            leadingIcon = { Icon(Icons.Rounded.Download, contentDescription = null) },
                                            text = { Text("Export Folder Backup (.json)") },
                                            onClick = {
                                                showFolderExportMenu = false
                                                val safe = ExportShareHelper.sanitizeFileName(folder.name, "Folder")
                                                exportFolderJsonLauncher.launch("${safe}_backup.azfolder.json")
                                            }
                                        )
                                        DropdownMenuItem(
                                            leadingIcon = { Icon(Icons.Rounded.UploadFile, contentDescription = null) },
                                            text = { Text("Import Backup (.json)") },
                                            onClick = {
                                                showFolderExportMenu = false
                                                importBackupJsonLauncher.launch(arrayOf("application/json", "*/*"))
                                            }
                                        )
                                        if (collabViewModel != null) {
                                            DropdownMenuItem(
                                                leadingIcon = { Icon(Icons.Rounded.Timeline, contentDescription = null) },
                                                text = { Text("Activity Feed") },
                                                onClick = {
                                                    showFolderExportMenu = false
                                                    showActivitySheet = true
                                                }
                                            )
                                        }
                                        HorizontalDivider()
                                        DropdownMenuItem(
                                            leadingIcon = { Icon(Icons.Rounded.Share, contentDescription = null) },
                                            text = { Text("Share Tracklist Text") },
                                            onClick = {
                                                showFolderExportMenu = false
                                                val shareBody = buildString {
                                                    appendLine("${folder.name} (${type.singularLabel})")
                                                    if (folder.genre.isNotBlank()) appendLine("Genre: ${folder.genre}")
                                                    if (folder.mood.isNotBlank()) appendLine("Mood: ${folder.mood}")
                                                    if (folder.notes.isNotBlank()) {
                                                        appendLine()
                                                        appendLine(folder.notes)
                                                    }
                                                    if (rawTracks.isNotEmpty()) {
                                                        appendLine()
                                                        appendLine("Tracklist (${rawTracks.size}):")
                                                        rawTracks.forEachIndexed { i, t ->
                                                            val bpm = if (t.bpm > 0L) " · ${t.bpm} BPM" else ""
                                                            appendLine("${i + 1}. ${t.name} (${t.status}$bpm)")
                                                        }
                                                    }
                                                }.trim()
                                                val sendIntent = Intent(Intent.ACTION_SEND).apply {
                                                    this.type = "text/plain"
                                                    putExtra(Intent.EXTRA_SUBJECT, folder.name)
                                                    putExtra(Intent.EXTRA_TEXT, shareBody)
                                                }
                                                context.startActivity(Intent.createChooser(sendIntent, "Share tracklist"))
                                            }
                                        )
                                    }
                                }
                                }
                            }
                            }
                        }
                    }

                    if (folderCollab != null && folderCollab.isActiveCollaboration()) {
                        CollabTeamBannerStrip(
                            collab = folderCollab,
                            myUid = myUid,
                            myRole = myRole,
                            socialSnapshot = socialSnapshot,
                            presenceItems = folderPresence,
                            onOpenTeam = { showTeamSheetTab = "team" },
                            onOpenChat = { showTeamSheetTab = "chat" }
                        )
                    }

                    val suggestedUpgrade = if (canEditMeta) type.suggestedNextType(totalTracks) else null
                    if (suggestedUpgrade != null && !dismissedUpgrade) {
                        Surface(
                            shape = RoundedCornerShape(20.dp),
                            color = studioTheme.softTintColor,
                            border = BorderStroke(1.dp, studioTheme.primaryColor.copy(alpha = 0.48f)),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("folder_upgrade_suggestion_card")
                        ) {
                            Column(
                                modifier = Modifier.padding(14.dp),
                                verticalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    AccentGradientIcon(
                                        imageVector = Icons.Rounded.Upgrade,
                                        contentDescription = null,
                                        modifier = Modifier.size(20.dp)
                                    )
                                    Text(
                                        text = "Upgrade to ${suggestedUpgrade.singularLabel}?",
                                        style = MaterialTheme.typography.titleMedium,
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                }
                                Text(
                                    text = "This ${type.singularLabel} has $totalTracks tracks (above ${type.hint}). Convert it to an ${suggestedUpgrade.singularLabel} folder, or decline to keep adding tracks here as a ${type.singularLabel}.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = studioTheme.mutedColor
                                )
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    OutlinedButton(
                                        onClick = { dismissedUpgrade = true },
                                        shape = RoundedCornerShape(999.dp),
                                        modifier = Modifier
                                            .weight(1f)
                                            .minimumInteractiveComponentSize()
                                            .testTag("decline_folder_upgrade_button")
                                    ) {
                                        Text("Decline")
                                    }
                                    AccentFilledButton(
                                        onClick = {
                                            viewModel.upgradeFolderType(
                                                folderId = folder.id,
                                                newType = suggestedUpgrade,
                                                ownerId = folder.userId
                                            ) { ok ->
                                                if (ok) folderDirtyInSession = true
                                            }
                                        },
                                        modifier = Modifier
                                            .weight(1f)
                                            .minimumInteractiveComponentSize()
                                            .testTag("accept_folder_upgrade_button")
                                    ) {
                                        Text("Make ${suggestedUpgrade.singularLabel}")
                                    }
                                }
                            }
                        }
                    }

                    if (!isOwnFolder) {
                        Surface(
                            shape = RoundedCornerShape(16.dp),
                            color = myRole.badgeColor.copy(alpha = 0.12f),
                            border = BorderStroke(1.dp, myRole.badgeColor.copy(alpha = 0.4f)),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                text = when (myRole) {
                                    CollabRole.VIEWER -> "Viewer mode: Read-only access. You can read track lyrics and talk in Team Chat."
                                    CollabRole.COMMENTER -> "Commenter mode: You can read lyrics, leave comments & folder/song suggestions, and talk in Team Chat."
                                    CollabRole.WRITER -> "Writer mode: You can edit folder notes and track lyrics/notes, plus comment and chat. Cover, genre, and track order are locked."
                                    else -> "Admin mode: You have full editing, Version History, invite, and moderation permissions on this folder."
                                },
                                style = MaterialTheme.typography.bodySmall,
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 9.dp)
                            )
                        }
                    }

                    // Folder notes (shown when non-empty or editable)
                    if (folder.notes.isNotBlank() || canWrite) {
                        OutlinedTextField(
                            value = folderNotesDraft,
                            onValueChange = { next ->
                                if (canWrite && next.length <= 2000) {
                                    folderNotesDraft = next
                                    hasPendingNotesSave = true
                                    folderDirtyInSession = true
                                }
                            },
                            readOnly = !canWrite,
                            label = { Text("Folder Notes") },
                            placeholder = { Text("Shared project direction, tracklist ideas…") },
                            minLines = 2,
                            maxLines = 4,
                            shape = RoundedCornerShape(18.dp),
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedContainerColor = studioTheme.cardColor,
                                unfocusedContainerColor = studioTheme.cardColor,
                                focusedBorderColor = studioTheme.primaryColor,
                                unfocusedBorderColor = studioTheme.softCardBorder
                            ),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("folder_notes_input")
                        )
                    }

                    SearchAndSortBar(
                        searchQuery = searchQuery,
                        onSearchChange = { searchQuery = it },
                        currentSort = sortMode,
                        onSortSelected = { viewModel.updateFolderSort(it) }
                    )

                    val tracklistCanDrag = canEditMeta && sortMode == SortMode.CUSTOM && searchQuery.isBlank() && filteredTracks.size > 1
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = 4.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Tracks (${filteredTracks.size})",
                                style = MaterialTheme.typography.titleLarge
                            )
                            Text(
                                text = if (tracklistCanDrag) "Hold and drag any track to reorder"
                                else "Tap any track to open the studio",
                                style = MaterialTheme.typography.bodyMedium,
                                color = studioTheme.mutedColor
                            )
                        }
                        if (canEditMeta) {
                            AccentFilledButton(
                                onClick = { showNewTrackDialog = true },
                                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 10.dp),
                                modifier = Modifier.testTag("new_track_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Add,
                                    contentDescription = null,
                                    modifier = Modifier.size(16.dp)
                                )
                                Spacer(modifier = Modifier.width(4.dp))
                                Text(stringResource(R.string.new_track))
                            }
                        }
                    }
                }
            }

            if (filteredTracks.isEmpty()) {
                item(key = "empty_tracks") {
                    Surface(
                        shape = RoundedCornerShape(22.dp),
                        color = studioTheme.cardColor.copy(alpha = 0.7f),
                        border = BorderStroke(1.dp, studioTheme.softCardBorder),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Box(
                            modifier = Modifier.padding(18.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = if (searchQuery.isBlank()) {
                                    if (canEditMeta) "No tracks yet. Tap + New track to open the studio."
                                    else "No tracks in this project yet."
                                } else {
                                    "No matching tracks."
                                },
                                style = MaterialTheme.typography.bodyMedium,
                                color = studioTheme.mutedColor
                            )
                        }
                    }
                }
            } else {
                itemsIndexed(
                    items = filteredTracks,
                    key = { _, t -> t.id }
                ) { index, track ->
                    val effectiveCover = if (isOwnFolder) {
                        viewModel.getCoverFile(track.coverFileName)
                            ?: if (track.coverFileName.isBlank() && track.coverData.isBlank()) {
                                viewModel.getCoverFile(folder.coverFileName)
                            } else {
                                null
                            }
                    } else null
                    val effectiveCoverData = track.coverData.ifBlank {
                        if (track.coverFileName.isBlank()) folder.coverData else ""
                    }
                    DraggableTrackRow(
                        track = track,
                        index = index,
                        totalCount = filteredTracks.size,
                        coverFile = effectiveCover,
                        coverData = effectiveCoverData,
                        canDrag = canEditMeta && sortMode == SortMode.CUSTOM && searchQuery.isBlank() && filteredTracks.size > 1,
                        canEditMeta = canEditMeta,
                        commentCount = trackCommentCounts[track.id] ?: 0,
                        activeViewerCount = activeOtherPresence.count {
                            it.scopeType == CollabScopeType.TRACK && it.trackId == track.id
                        },
                        onOpen = {
                            openedTrackInSession = true
                            onOpenTrack(folder.userId, track.id)
                        },
                        onCommentClick = if (collabViewModel != null && myRole.canComment) {
                            { activeTrackCommentTarget = track }
                        } else null,
                        onCoverClick = { if (canEditMeta) coverTargetTrack = track },
                        onStatusClick = { if (canEditMeta) statusTrack = track },
                        onEditClick = { editingTrack = track },
                        onDeleteClick = { deletingTrack = track },
                        onMoveTo = { targetIndex ->
                            if (canEditMeta && targetIndex != index && targetIndex in filteredTracks.indices) {
                                folderDirtyInSession = true
                                val mutable = rawTracks.toMutableList()
                                val item = mutable.removeAt(index)
                                mutable.add(targetIndex, item)
                                viewModel.reorderTracks(mutable.map { it.id }, ownerId = folder.userId)
                            }
                        }
                    )
                }
            }
        }
    }
}

@Composable
private fun DraggableTrackRow(
    track: TrackItem,
    index: Int,
    totalCount: Int,
    coverFile: java.io.File?,
    coverData: String,
    canDrag: Boolean,
    canEditMeta: Boolean,
    commentCount: Int = 0,
    activeViewerCount: Int = 0,
    onOpen: () -> Unit,
    onCommentClick: (() -> Unit)? = null,
    onCoverClick: () -> Unit,
    onStatusClick: () -> Unit,
    onEditClick: () -> Unit,
    onDeleteClick: () -> Unit,
    onMoveTo: (Int) -> Unit
) {
    val studioTheme = LocalStudioTheme.current
    var dragOffsetY by remember { mutableFloatStateOf(0f) }
    var isDragging by remember { mutableStateOf(false) }
    var rowHeightPx by remember { mutableIntStateOf(160) }

    Surface(
        shape = RoundedCornerShape(22.dp),
        color = studioTheme.cardColor,
        border = BorderStroke(
            1.dp,
            if (isDragging) studioTheme.primaryColor else studioTheme.softCardBorder
        ),
        shadowElevation = if (isDragging) 10.dp else 0.dp,
        modifier = Modifier
            .fillMaxWidth()
            .zIndex(if (isDragging) 1f else 0f)
            .offset { IntOffset(0, dragOffsetY.roundToInt()) }
            .onSizeChanged { if (it.height > 0) rowHeightPx = it.height }
            .graphicsLayer {
                if (isDragging) {
                    scaleX = 1.01f
                    scaleY = 1.01f
                }
            }
            .then(
                if (canDrag) {
                    Modifier.pointerInput(track.id, index, totalCount) {
                        detectDragGesturesAfterLongPress(
                            onDragStart = {
                                isDragging = true
                                dragOffsetY = 0f
                            },
                            onDrag = { change, dragAmount ->
                                change.consume()
                                dragOffsetY += dragAmount.y
                            },
                            onDragEnd = {
                                val steps = (dragOffsetY / (rowHeightPx + 12f)).roundToInt()
                                val target = (index + steps).coerceIn(0, totalCount - 1)
                                isDragging = false
                                dragOffsetY = 0f
                                onMoveTo(target)
                            },
                            onDragCancel = {
                                isDragging = false
                                dragOffsetY = 0f
                            }
                        )
                    }
                } else Modifier
            )
            .testTag("track_row_${track.id}")
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clickable(onClick = onOpen)
                .padding(start = 12.dp, end = 8.dp, top = 8.dp, bottom = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .width(24.dp)
                    .padding(end = 6.dp)
                    .testTag("track_number_${index + 1}"),
                contentAlignment = Alignment.Center
            ) {
                val trackNum = index + 1
                Text(
                    text = com.example.ui.components.formatVerticalTrackNumber(trackNum, includeDot = true),
                    style = MaterialTheme.typography.titleSmall.copy(
                        fontWeight = FontWeight.SemiBold,
                        fontSize = if (trackNum >= 10) 11.sp else 13.sp,
                        lineHeight = if (trackNum >= 10) 11.sp else 16.sp,
                        platformStyle = androidx.compose.ui.text.PlatformTextStyle(includeFontPadding = false)
                    ),
                    color = studioTheme.mutedColor,
                    textAlign = TextAlign.Center
                )
            }

            CoverArtBox(
                coverFile = coverFile,
                coverData = coverData,
                size = 54.dp,
                cornerRadius = 3.5.dp,
                onClick = onCoverClick
            )

            Spacer(modifier = Modifier.width(12.dp))

            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = track.name,
                        style = MaterialTheme.typography.titleMedium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                    if (activeViewerCount > 0) {
                        Surface(
                            shape = RoundedCornerShape(999.dp),
                            color = Color(0xFF22C55E).copy(alpha = 0.16f),
                            border = BorderStroke(1.dp, Color(0xFF22C55E).copy(alpha = 0.55f)),
                            modifier = Modifier
                                .padding(end = 4.dp)
                                .testTag("track_live_presence_${track.id}")
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp),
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
                                    text = "$activeViewerCount live",
                                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                                    color = Color(0xFF16A34A)
                                )
                            }
                        }
                    }
                    if (onCommentClick != null) {
                        Surface(
                            onClick = onCommentClick,
                            shape = RoundedCornerShape(999.dp),
                            color = if (commentCount > 0) studioTheme.softTintColor else studioTheme.bgColor,
                            border = BorderStroke(
                                1.dp,
                                if (commentCount > 0) studioTheme.primaryColor.copy(alpha = 0.45f) else studioTheme.softCardBorder
                            ),
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .testTag("track_comment_button_${track.id}")
                        ) {
                            Row(
                                modifier = Modifier.padding(
                                    horizontal = if (commentCount > 0) 9.dp else 8.dp,
                                    vertical = 6.dp
                                ),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                if (commentCount > 0) {
                                    AccentGradientIcon(
                                        imageVector = Icons.Rounded.ChatBubbleOutline,
                                        contentDescription = "Comment on ${track.name}",
                                        modifier = Modifier.size(16.dp)
                                    )
                                    AccentGradientText(
                                        text = commentCount.toString(),
                                        style = MaterialTheme.typography.labelSmall
                                    )
                                } else {
                                    Icon(
                                        imageVector = Icons.Rounded.ChatBubbleOutline,
                                        contentDescription = "Comment on ${track.name}",
                                        tint = studioTheme.mutedColor,
                                        modifier = Modifier.size(16.dp)
                                    )
                                }
                            }
                        }
                    }
                    if (canEditMeta) {
                        IconButton(
                            onClick = onEditClick,
                            modifier = Modifier.minimumInteractiveComponentSize()
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Edit,
                                contentDescription = "Edit track details",
                                tint = studioTheme.mutedColor,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                        IconButton(
                            onClick = onDeleteClick,
                            modifier = Modifier.minimumInteractiveComponentSize()
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Close,
                                contentDescription = "Delete track",
                                tint = studioTheme.mutedColor,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    StatusPill(
                        status = track.trackStatus(),
                        onClick = onStatusClick
                    )
                    val genrePart = if (track.genre.isNotBlank()) "${track.genre} · " else ""
                    val bpmPart = if (track.bpm > 0L) "${track.bpm} BPM · " else ""
                    val datePart = "Edited ${formatTimestampDate(track.updatedAt ?: track.createdAt)}"
                    Text(
                        text = "$genrePart$bpmPart$datePart",
                        style = MaterialTheme.typography.bodyMedium,
                        color = studioTheme.mutedColor,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                }
            }
        }
    }
}
