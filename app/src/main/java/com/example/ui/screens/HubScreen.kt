package com.example.ui.screens

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectVerticalDragGestures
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
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.QueueMusic
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.DragIndicator
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Group
import androidx.compose.material.icons.rounded.Image
import androidx.compose.material.icons.rounded.Mail
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.PersonSearch
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.SwitchAccount
import androidx.compose.material.icons.rounded.UploadFile
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.OutlinedButton
import androidx.compose.ui.text.font.FontWeight
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.R
import com.example.data.model.CollabInviteItem
import com.example.data.model.CollabRole
import com.example.data.model.CollabScopeType
import com.example.data.model.PresetGenres
import com.example.data.model.ProjectFolder
import com.example.data.model.ProjectType
import com.example.data.model.PublicProfile
import com.example.data.model.RequestStatus
import com.example.data.model.SortMode
import com.example.data.model.TrackItem
import com.example.ui.components.AbsoluteZeroWordmark
import com.example.ui.components.AccentFilledButton
import com.example.ui.components.AccentGradientIcon
import com.example.ui.components.AccentGradientText
import com.example.ui.components.ArtistAvatar
import com.example.ui.components.BubblyIconButton
import com.example.ui.components.CollabRolePill
import com.example.ui.components.ConfirmDeleteDialog
import com.example.ui.components.CoverArtBox
import com.example.ui.components.CoverArtDialog
import com.example.ui.components.CropCoverDialog
import com.example.ui.components.FolderDetailsDialog
import com.example.ui.components.ImeClosingBackHandler
import com.example.ui.components.NotificationBellButton
import com.example.ui.components.ProjectCardCreatorDialog
import com.example.export.ExportShareHelper
import com.example.ui.components.SearchAndSortBar
import com.example.ui.components.SetlistBuilderSheet
import com.example.ui.components.StatusPickerDialog
import com.example.ui.components.StatusPill
import com.example.ui.components.formatTimestampDate
import com.example.ui.theme.LocalStudioTheme
import com.example.ui.viewmodel.CollabSnapshot
import com.example.ui.viewmodel.CollabViewModel
import com.example.ui.viewmodel.SocialSnapshot
import com.example.ui.viewmodel.SocialViewModel
import com.example.ui.viewmodel.StudioSnapshot
import com.example.ui.viewmodel.StudioViewModel
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

private sealed class HubSharedEntry {
    abstract val key: String
    abstract val title: String
    abstract val genreText: String
    abstract val statusText: String
    abstract val statusRank: Int
    abstract val createdMs: Long
    abstract val modifiedMs: Long

    data class InviteEntry(val invite: CollabInviteItem) : HubSharedEntry() {
        override val key: String = "invite_${invite.id}"
        override val title: String = invite.projectTitle.ifBlank { "Collaboration Invite" }
        override val genreText: String = invite.role
        override val statusText: String = "Invited"
        override val statusRank: Int = 5
        override val createdMs: Long = invite.createdAt?.toDate()?.time ?: 0L
        override val modifiedMs: Long = (invite.updatedAt ?: invite.createdAt)?.toDate()?.time ?: 0L
    }

    data class FolderEntry(val folder: ProjectFolder) : HubSharedEntry() {
        override val key: String = "folder_${folder.userId}_${folder.id}"
        override val title: String = folder.name
        override val genreText: String = folder.genre
        override val statusText: String = folder.status
        override val statusRank: Int = folder.trackStatus().rank
        override val createdMs: Long = folder.createdAt?.toDate()?.time ?: 0L
        override val modifiedMs: Long = (folder.updatedAt ?: folder.createdAt)?.toDate()?.time ?: 0L
    }

    data class TrackEntry(val track: TrackItem) : HubSharedEntry() {
        override val key: String = "track_${track.userId}_${track.id}"
        override val title: String = track.name
        override val genreText: String = track.genre
        override val statusText: String = track.status
        override val statusRank: Int = track.trackStatus().rank
        override val createdMs: Long = track.createdAt?.toDate()?.time ?: 0L
        override val modifiedMs: Long = (track.updatedAt ?: track.createdAt)?.toDate()?.time ?: 0L
    }

    data class CollabProjectEntry(val project: com.example.data.model.CollabProjectItem) : HubSharedEntry() {
        override val key: String = "collab_${project.id}"
        override val title: String = project.title.ifBlank {
            if (project.scopeType == CollabScopeType.FOLDER) "Shared Folder" else "Shared Song"
        }
        override val genreText: String = ""
        override val statusText: String = "Shared"
        override val statusRank: Int = 3
        override val createdMs: Long = project.createdAt?.toDate()?.time ?: 0L
        override val modifiedMs: Long = (project.updatedAt ?: project.createdAt)?.toDate()?.time ?: 0L
    }
}

private fun sortHubSharedBucket(
    entries: List<HubSharedEntry>,
    mode: SortMode
): List<HubSharedEntry> = when (mode) {
    SortMode.CREATED -> entries.sortedByDescending { it.createdMs }
    SortMode.ALPHA -> entries.sortedBy { it.title.lowercase() }
    SortMode.STATUS -> entries.sortedWith(
        compareByDescending<HubSharedEntry> { it.statusRank }.thenBy { it.title.lowercase() }
    )
    SortMode.CUSTOM, SortMode.MODIFIED -> entries.sortedByDescending { it.modifiedMs }
}

@Composable
fun HubScreen(
    snapshot: StudioSnapshot,
    viewModel: StudioViewModel,
    collabSnapshot: CollabSnapshot = CollabSnapshot(),
    collabViewModel: CollabViewModel? = null,
    socialSnapshot: SocialSnapshot = SocialSnapshot(),
    socialViewModel: SocialViewModel? = null,
    unreadInboxCount: Int = 0,
    unreadNotificationsCount: Int = 0,
    accountCount: Int = 1,
    onOpenFolder: (String) -> Unit,
    onOpenSharedFolder: (String, String) -> Unit = { _, _ -> },
    onOpenSharedTrack: (String, String) -> Unit = { _, _ -> },
    onOpenNotifications: () -> Unit = {},
    onOpenProfile: () -> Unit,
    onOpenAccountSwitcher: () -> Unit = {},
    onOpenSearchArtists: () -> Unit,
    onOpenInbox: (String?) -> Unit,
    onOpenSettings: () -> Unit,
    onSignInFromGuest: () -> Unit = {}
) {
    val studioTheme = LocalStudioTheme.current
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val isGuest = viewModel.isGuest
    val setlists by viewModel.setlists.collectAsStateWithLifecycle()

    var searchQuery by remember { mutableStateOf("") }
    var newFolderType by remember { mutableStateOf<ProjectType?>(null) }
    var editingFolder by remember { mutableStateOf<ProjectFolder?>(null) }
    var statusFolder by remember { mutableStateOf<ProjectFolder?>(null) }
    var coverFolder by remember { mutableStateOf<ProjectFolder?>(null) }
    var pendingCropTarget by remember { mutableStateOf<Pair<ProjectFolder, Uri>?>(null) }
    var deletingFolder by remember { mutableStateOf<ProjectFolder?>(null) }
    var exportingCardFolder by remember { mutableStateOf<ProjectFolder?>(null) }
    var pendingExportJsonFolder by remember { mutableStateOf<ProjectFolder?>(null) }
    var showSetlistBuilder by remember { mutableStateOf(false) }
    var showHubOverflowMenu by remember { mutableStateOf(false) }
    var inspectedArtist by remember { mutableStateOf<PublicProfile?>(null) }
    var messageTargetArtist by remember { mutableStateOf<PublicProfile?>(null) }

    val exportFolderJsonLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/json")
    ) { destUri ->
        val targetFolder = pendingExportJsonFolder
        pendingExportJsonFolder = null
        if (destUri != null && targetFolder != null) {
            scope.launch {
                val payload = viewModel.buildFolderExportJson(targetFolder)
                if (payload.isNullOrBlank()) {
                    viewModel.showToast("Could not build folder backup.")
                } else {
                    val result = runCatching {
                        context.contentResolver.openOutputStream(destUri)?.use { out ->
                            out.write(payload.toByteArray(Charsets.UTF_8))
                            out.flush()
                        } ?: error("Unable to open destination file.")
                    }
                    viewModel.showToast(
                        if (result.isSuccess) "Exported backup for “${targetFolder.name}”"
                        else (result.exceptionOrNull()?.localizedMessage ?: "Failed to save backup file.")
                    )
                }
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
                    viewModel.importJsonPayload(rawJson = raw)
                }
            }
        }
    }

    val sortMode = SortMode.fromKey(snapshot.settings.hubSort)
    val genreSuggestions = remember(snapshot.folders, snapshot.tracks) {
        snapshot.allKnownGenres(PresetGenres)
    }

    val finishedCount = remember(snapshot.tracks) {
        snapshot.tracks.count { it.status == "Finished" }
    }

    ImeClosingBackHandler()

    inspectedArtist?.let { rawArtist ->
        val artist = socialSnapshot.profilesByUid[rawArtist.userId] ?: rawArtist
        val actionBusy = socialViewModel?.actionBusy?.collectAsStateWithLifecycle()?.value ?: false
        ArtistProfileBottomSheet(
            artist = artist,
            myUid = viewModel.currentUserId,
            socialSnapshot = socialSnapshot,
            socialViewModel = socialViewModel,
            collabSnapshot = collabSnapshot,
            mySettings = snapshot.settings,
            actionBusy = actionBusy,
            loadSpotlightTrack = { uid -> socialViewModel?.loadSpotlightTrack(uid) },
            loadSpotlightFolder = { uid -> socialViewModel?.loadSpotlightFolder(uid) },
            onOpenStudioTrack = onOpenSharedTrack,
            onOpenFolderScreen = onOpenSharedFolder,
            onSendFriendRequest = { socialViewModel?.sendFriendRequest(snapshot.settings, artist) },
            onAcceptFriendRequest = { reqId -> socialViewModel?.respondToFriendRequest(reqId, true) },
            onDeclineFriendRequest = { reqId -> socialViewModel?.respondToFriendRequest(reqId, false) },
            onRemoveOrCancelFriend = { reqId, wasAccepted ->
                socialViewModel?.removeFriendOrCancelRequest(reqId, wasAccepted)
            },
            onOpenMessageComposer = {
                inspectedArtist = null
                val existingConv = socialSnapshot.findDirectConversation(artist.userId)
                if (existingConv != null) {
                    onOpenInbox(existingConv.id)
                } else {
                    messageTargetArtist = artist
                }
            },
            onDismiss = { inspectedArtist = null }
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

    // Dialogs
    newFolderType?.let { type ->
        FolderDetailsDialog(
            projectType = type,
            existingFolder = null,
            genreSuggestions = genreSuggestions,
            resolveCoverFile = viewModel::getCoverFile,
            onSaveCroppedCover = viewModel::saveCroppedCoverBitmap,
            onConfirm = { name, genre, mood, targetDate, notes, coverFileName ->
                viewModel.createFolder(type, name, genre, mood, targetDate, notes, coverFileName)
                newFolderType = null
            },
            onDismiss = { newFolderType = null }
        )
    }

    editingFolder?.let { folder ->
        FolderDetailsDialog(
            projectType = folder.projectType(),
            existingFolder = folder,
            genreSuggestions = genreSuggestions,
            resolveCoverFile = viewModel::getCoverFile,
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
                editingFolder = null
            },
            onDismiss = { editingFolder = null }
        )
    }

    statusFolder?.let { folder ->
        StatusPickerDialog(
            currentStatus = folder.trackStatus(),
            onSelect = { newStatus ->
                viewModel.updateFolderStatus(folder.id, newStatus)
                statusFolder = null
            },
            onDismiss = { statusFolder = null }
        )
    }

    coverFolder?.let { folder ->
        CoverArtDialog(
            isTrack = false,
            hasCustomCover = folder.coverFileName.isNotBlank() || folder.coverData.isNotBlank(),
            onUploadPickedUri = { uri ->
                coverFolder = null
                pendingCropTarget = folder to uri
            },
            onRemoveCover = {
                viewModel.updateFolderCover(folder, "")
                coverFolder = null
            },
            onDismiss = { coverFolder = null }
        )
    }

    pendingCropTarget?.let { (folder, uri) ->
        CropCoverDialog(
            imageUri = uri,
            onCropped = { bitmap ->
                pendingCropTarget = null
                scope.launch {
                    val fileName = viewModel.saveCroppedCoverBitmap(bitmap)
                    viewModel.updateFolderCover(folder, fileName)
                }
            },
            onDismiss = { pendingCropTarget = null }
        )
    }

    deletingFolder?.let { folder ->
        ConfirmDeleteDialog(
            title = "Delete “${folder.name}”?",
            message = "This also deletes every track inside it.",
            onConfirm = {
                viewModel.deleteFolder(folder)
                deletingFolder = null
            },
            onDismiss = { deletingFolder = null }
        )
    }

    exportingCardFolder?.let { folder ->
        val folderSort = SortMode.fromKey(snapshot.settings.folderSort)
        val folderTracks = remember(snapshot.tracks, folder.id, folderSort) {
            StudioViewModel.sortTracks(snapshot.tracksInFolder(folder.id), folderSort)
        }
        ProjectCardCreatorDialog(
            folder = folder,
            tracks = folderTracks,
            artistHandle = snapshot.settings.username,
            loadCoverBitmap = {
                viewModel.decodeCoverBitmapForExport(folder.coverFileName, folder.coverData)
            },
            onDismiss = { exportingCardFolder = null }
        )
    }

    if (showSetlistBuilder) {
        SetlistBuilderSheet(
            setlists = setlists,
            allTracks = snapshot.tracks,
            allFolders = snapshot.folders,
            artistHandle = snapshot.settings.username,
            resolveCoverFile = viewModel::getCoverFile,
            loadCoverBitmap = viewModel::decodeCoverBitmapForExport,
            onSaveSetlist = { viewModel.saveSetlist(it) },
            onDeleteSetlist = { viewModel.deleteSetlist(it) },
            onOpenTrack = { trackOwnerId, trackId ->
                showSetlistBuilder = false
                onOpenSharedTrack(trackOwnerId, trackId)
            },
            onDismiss = { showSetlistBuilder = false }
        )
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
            // Cleaner Top Bar: Profile pill + key actions + overflow menu
            item(key = "topbar") {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Surface(
                        onClick = if (isGuest) onOpenSettings else onOpenProfile,
                        shape = RoundedCornerShape(999.dp),
                        color = studioTheme.cardColor,
                        border = BorderStroke(1.dp, studioTheme.softCardBorder),
                        modifier = Modifier
                            .weight(1f, fill = false)
                            .minimumInteractiveComponentSize()
                            .testTag("hub_profile_button")
                    ) {
                        Row(
                            modifier = Modifier.padding(start = 5.dp, end = 14.dp, top = 5.dp, bottom = 5.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            ArtistAvatar(
                                avatarFile = viewModel.getAvatarFile(snapshot.settings.avatarFileName),
                                displayName = if (isGuest) "Guest" else snapshot.settings.effectiveTitle(),
                                size = 34.dp,
                                avatarData = snapshot.settings.avatarData,
                                statusDotColor = if (isGuest) studioTheme.warningColor else snapshot.settings.availability().color,
                                statusIcon = if (isGuest) null else snapshot.settings.availability().icon,
                                onClick = if (isGuest) onOpenSettings else onOpenProfile
                            )
                            Text(
                                text = if (isGuest) "Guest · Local" else snapshot.settings.effectiveTitle(),
                                style = MaterialTheme.typography.labelLarge,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }

                    Spacer(modifier = Modifier.width(6.dp))

                    Row(
                        horizontalArrangement = Arrangement.spacedBy(2.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        if (!isGuest) {
                            BubblyIconButton(
                                icon = Icons.Rounded.Mail,
                                contentDescription = stringResource(R.string.inbox_title),
                                onClick = { onOpenInbox(null) },
                                badgeCount = unreadInboxCount,
                                highlighted = unreadInboxCount > 0,
                                testTagName = "hub_inbox_button"
                            )
                            NotificationBellButton(
                                unreadCount = unreadNotificationsCount,
                                onClick = onOpenNotifications,
                                testTag = "hub_notifications_bell_button"
                            )
                        } else {
                            BubblyIconButton(
                                icon = Icons.AutoMirrored.Rounded.QueueMusic,
                                contentDescription = "Live Setlists",
                                onClick = { showSetlistBuilder = true },
                                testTagName = "hub_setlists_button"
                            )
                        }
                        BubblyIconButton(
                            icon = Icons.Rounded.Settings,
                            contentDescription = stringResource(R.string.settings_title),
                            onClick = onOpenSettings,
                            testTagName = "settings_button"
                        )
                        Box {
                            BubblyIconButton(
                                icon = Icons.Rounded.MoreVert,
                                contentDescription = "More hub actions",
                                onClick = { showHubOverflowMenu = true },
                                testTagName = "hub_more_menu_button"
                            )
                            DropdownMenu(
                                expanded = showHubOverflowMenu,
                                onDismissRequest = { showHubOverflowMenu = false }
                            ) {
                                DropdownMenuItem(
                                    leadingIcon = { Icon(Icons.AutoMirrored.Rounded.QueueMusic, contentDescription = null) },
                                    text = { Text("Live Setlists") },
                                    onClick = {
                                        showHubOverflowMenu = false
                                        showSetlistBuilder = true
                                    },
                                    modifier = Modifier.testTag("hub_menu_setlists")
                                )
                                DropdownMenuItem(
                                    leadingIcon = { Icon(Icons.Rounded.UploadFile, contentDescription = null) },
                                    text = { Text("Import Backup (.json)") },
                                    onClick = {
                                        showHubOverflowMenu = false
                                        importBackupJsonLauncher.launch(arrayOf("application/json", "*/*"))
                                    },
                                    modifier = Modifier.testTag("hub_menu_import_backup")
                                )
                                HorizontalDivider()
                                if (!isGuest) {
                                    DropdownMenuItem(
                                        leadingIcon = { Icon(Icons.Rounded.PersonSearch, contentDescription = null) },
                                        text = { Text(stringResource(R.string.search_artists_title)) },
                                        onClick = {
                                            showHubOverflowMenu = false
                                            onOpenSearchArtists()
                                        },
                                        modifier = Modifier.testTag("hub_search_artists_button")
                                    )
                                    DropdownMenuItem(
                                        leadingIcon = { Icon(Icons.Rounded.SwitchAccount, contentDescription = null) },
                                        text = { Text(stringResource(R.string.switch_account)) },
                                        onClick = {
                                            showHubOverflowMenu = false
                                            onOpenAccountSwitcher()
                                        },
                                        modifier = Modifier.testTag("hub_switch_account_button")
                                    )
                                } else {
                                    DropdownMenuItem(
                                        leadingIcon = { Icon(Icons.Rounded.SwitchAccount, contentDescription = null) },
                                        text = { Text("Sign Up / Sign In") },
                                        onClick = {
                                            showHubOverflowMenu = false
                                            onSignInFromGuest()
                                        },
                                        modifier = Modifier.testTag("hub_menu_guest_signin")
                                    )
                                }
                            }
                        }
                    }
                }
            }

            if (isGuest) {
                item(key = "guest_mode_banner") {
                    Surface(
                        shape = RoundedCornerShape(22.dp),
                        color = studioTheme.cardColor,
                        border = BorderStroke(1.dp, studioTheme.warningColor.copy(alpha = 0.5f)),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("hub_guest_banner")
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 14.dp, vertical = 12.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.WarningAmber,
                                    contentDescription = "Guest mode notice",
                                    tint = studioTheme.warningColor,
                                    modifier = Modifier.size(20.dp)
                                )
                                Text(
                                    text = "Guest Mode (Local Storage Only)",
                                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold)
                                )
                            }
                            Text(
                                text = "Messaging, friends, and collaboration are disabled. Uninstalling the app deletes your projects unless you export a backup.",
                                style = MaterialTheme.typography.bodySmall,
                                color = studioTheme.mutedColor
                            )
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                OutlinedButton(
                                    onClick = { importBackupJsonLauncher.launch(arrayOf("application/json", "*/*")) },
                                    shape = RoundedCornerShape(999.dp),
                                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                                    modifier = Modifier
                                        .weight(1f)
                                        .minimumInteractiveComponentSize()
                                        .testTag("hub_guest_import_button")
                                ) {
                                    Icon(Icons.Rounded.UploadFile, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text("Import Backup", maxLines = 1, overflow = TextOverflow.Ellipsis)
                                }
                                AccentFilledButton(
                                    onClick = onSignInFromGuest,
                                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                                    modifier = Modifier
                                        .weight(1f)
                                        .minimumInteractiveComponentSize()
                                        .testTag("hub_guest_signin_button")
                                ) {
                                    Text("Sign Up / Sign In", maxLines = 1, overflow = TextOverflow.Ellipsis)
                                }
                            }
                        }
                    }
                }
            }

            // Header
            item(key = "header") {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    AbsoluteZeroWordmark(showKelvinBadge = true)
                    val greetingName = snapshot.settings.effectiveTitle()
                    Text(
                        text = "Hi, $greetingName · ${snapshot.folders.size} projects · ${snapshot.tracks.size} tracks · $finishedCount finished",
                        style = MaterialTheme.typography.bodyMedium,
                        color = studioTheme.mutedColor
                    )
                    Spacer(modifier = Modifier.height(6.dp))
                    SearchAndSortBar(
                        searchQuery = searchQuery,
                        onSearchChange = { searchQuery = it },
                        currentSort = sortMode,
                        onSortSelected = { viewModel.updateHubSort(it) }
                    )
                }
            }

            // Shared With Me section categorized into Pending Invites, Albums, EPs, Singles, and Tracks
            if (!isGuest) {
            val pendingInvites = collabSnapshot.pendingIncomingInvites(viewModel.currentUserId)
            val sharedFolders = collabSnapshot.sharedFoldersForUser(viewModel.currentUserId)
            val sharedStandaloneTracks = collabSnapshot.sharedStandaloneTracks(viewModel.currentUserId)
            val unresolvedFolders = collabSnapshot.unresolvedSharedFolderProjects(viewModel.currentUserId)
            val unresolvedTracks = collabSnapshot.unresolvedSharedTrackProjects(viewModel.currentUserId)

            val filterSharedFn: (HubSharedEntry) -> Boolean = { entry ->
                if (searchQuery.isBlank()) true
                else {
                    val q = searchQuery.trim()
                    entry.title.contains(q, ignoreCase = true) ||
                        entry.genreText.contains(q, ignoreCase = true) ||
                        entry.statusText.contains(q, ignoreCase = true)
                }
            }

            val inviteEntries = sortHubSharedBucket(
                pendingInvites.map { HubSharedEntry.InviteEntry(it) }.filter(filterSharedFn),
                sortMode
            )
            val albumEntries = sortHubSharedBucket(
                (sharedFolders.filter { it.type.equals("album", true) }.map { HubSharedEntry.FolderEntry(it) } +
                    unresolvedFolders.map { HubSharedEntry.CollabProjectEntry(it) })
                    .filter(filterSharedFn),
                sortMode
            )
            val epEntries = sortHubSharedBucket(
                sharedFolders.filter { it.type.equals("ep", true) }
                    .map { HubSharedEntry.FolderEntry(it) }
                    .filter(filterSharedFn),
                sortMode
            )
            val singleEntries = sortHubSharedBucket(
                sharedFolders.filter { it.type.equals("single", true) }
                    .map { HubSharedEntry.FolderEntry(it) }
                    .filter(filterSharedFn),
                sortMode
            )
            val trackEntries = sortHubSharedBucket(
                (sharedStandaloneTracks.map { HubSharedEntry.TrackEntry(it) } +
                    unresolvedTracks.map { HubSharedEntry.CollabProjectEntry(it) })
                    .filter(filterSharedFn),
                sortMode
            )

            val totalSharedRawCount = pendingInvites.size + sharedFolders.size + sharedStandaloneTracks.size + unresolvedFolders.size + unresolvedTracks.size
            val totalFilteredSharedCount = inviteEntries.size + albumEntries.size + epEntries.size + singleEntries.size + trackEntries.size

            item(key = "sec_header_shared") {
                Spacer(modifier = Modifier.height(6.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    AccentGradientIcon(
                        imageVector = Icons.Rounded.Group,
                        contentDescription = null,
                        modifier = Modifier.size(20.dp)
                    )
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Shared With Me",
                            style = MaterialTheme.typography.titleLarge,
                            modifier = Modifier.testTag("shared_with_me_title")
                        )
                        val countLabel = "$totalSharedRawCount shared · Albums, EPs, Singles & Tracks"
                        Text(
                            text = if (totalSharedRawCount == 0) "Albums, EPs, Singles, and Tracks you're invited to" else countLabel,
                            style = MaterialTheme.typography.bodyMedium,
                            color = studioTheme.mutedColor
                        )
                    }
                }
            }

            if (totalFilteredSharedCount == 0) {
                item(key = "empty_shared_with_me") {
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
                            if (!collabSnapshot.isLoaded) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    androidx.compose.material3.CircularProgressIndicator(
                                        modifier = Modifier.size(18.dp),
                                        strokeWidth = 2.dp,
                                        color = studioTheme.primaryColor
                                    )
                                    Text(
                                        text = "Syncing shared projects…",
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = studioTheme.mutedColor
                                    )
                                }
                            } else {
                                Text(
                                    text = if (searchQuery.isBlank()) {
                                        "Albums, EPs, Singles, and Tracks you are invited to will show up here."
                                    } else {
                                        "No matching items shared with you."
                                    },
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = studioTheme.mutedColor
                                )
                            }
                        }
                    }
                }
            } else {
                val sharedBuckets = listOf(
                    Triple("Pending Invites", "shared_cat_invites", inviteEntries),
                    Triple("Albums", "shared_cat_album", albumEntries),
                    Triple("EPs", "shared_cat_ep", epEntries),
                    Triple("Singles", "shared_cat_single", singleEntries),
                    Triple("Tracks", "shared_cat_tracks", trackEntries)
                )
                sharedBuckets.forEach { (catTitle, catTag, catEntries) ->
                    if (catEntries.isNotEmpty()) {
                        item(key = "shared_subheader_$catTag") {
                            SharedCategorySubheader(
                                title = catTitle,
                                count = catEntries.size,
                                testTagName = catTag
                            )
                        }
                        itemsIndexed(
                            items = catEntries,
                            key = { _, entry -> entry.key }
                        ) { _, entry ->
                            when (entry) {
                                is HubSharedEntry.InviteEntry -> {
                                    val invite = entry.invite
                                    val hostProfile = socialSnapshot.resolveProfile(
                                        invite.fromUserId,
                                        invite.fromDisplayName,
                                        invite.fromUsername
                                    )
                                    SharedInviteRow(
                                        invite = invite,
                                        hostProfile = hostProfile,
                                        onInspectHost = { inspectedArtist = hostProfile },
                                        onAccept = { collabViewModel?.respondToInvite(invite, accept = true) },
                                        onDecline = { collabViewModel?.respondToInvite(invite, accept = false) }
                                    )
                                }
                                is HubSharedEntry.FolderEntry -> {
                                    val folder = entry.folder
                                    val fCollab = collabSnapshot.folderCollab(folder.userId, folder.id)
                                    val hostProfile = socialSnapshot.resolveProfile(
                                        folder.userId,
                                        fCollab?.ownerName.orEmpty(),
                                        fCollab?.ownerUsername.orEmpty()
                                    )
                                    val role = collabSnapshot.effectiveRoleForFolder(folder, viewModel.currentUserId)
                                        ?: CollabRole.COMMENTER
                                    val sharedTrackCount = collabSnapshot.tracksInSharedFolder(folder.userId, folder.id).size
                                    SharedFolderRow(
                                        folder = folder,
                                        hostProfile = hostProfile,
                                        role = role,
                                        trackCount = sharedTrackCount,
                                        onInspectHost = { inspectedArtist = hostProfile },
                                        onClick = { onOpenSharedFolder(folder.userId, folder.id) }
                                    )
                                }
                                is HubSharedEntry.TrackEntry -> {
                                    val track = entry.track
                                    val tCollab = collabSnapshot.trackCollab(track.userId, track.id)
                                    val hostProfile = socialSnapshot.resolveProfile(
                                        track.userId,
                                        tCollab?.ownerName.orEmpty(),
                                        tCollab?.ownerUsername.orEmpty()
                                    )
                                    val role = collabSnapshot.effectiveRoleForTrack(track, null, viewModel.currentUserId)
                                        ?: CollabRole.COMMENTER
                                    SharedTrackRow(
                                        track = track,
                                        hostProfile = hostProfile,
                                        role = role,
                                        onInspectHost = { inspectedArtist = hostProfile },
                                        onClick = { onOpenSharedTrack(track.userId, track.id) }
                                    )
                                }
                                is HubSharedEntry.CollabProjectEntry -> {
                                    val proj = entry.project
                                    val hostProfile = socialSnapshot.resolveProfile(
                                        proj.ownerId,
                                        proj.ownerName,
                                        proj.ownerUsername
                                    )
                                    val role = proj.roleFor(viewModel.currentUserId) ?: CollabRole.COMMENTER
                                    val isFolder = proj.scopeType == CollabScopeType.FOLDER
                                    val hostLabel = hostProfile.effectiveTitle() +
                                        if (hostProfile.username.isNotBlank()) " (@${hostProfile.username})" else ""
                                    Surface(
                                        onClick = {
                                            if (isFolder) onOpenSharedFolder(proj.ownerId, proj.folderId)
                                            else onOpenSharedTrack(proj.ownerId, proj.trackId)
                                        },
                                        shape = RoundedCornerShape(22.dp),
                                        color = studioTheme.cardColor,
                                        border = BorderStroke(1.dp, role.badgeColor.copy(alpha = 0.45f)),
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .testTag("shared_collab_row_${proj.id}")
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
                                                displayName = hostProfile.effectiveTitle(),
                                                size = 44.dp,
                                                avatarData = hostProfile.avatarData,
                                                onClick = { inspectedArtist = hostProfile }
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
                                                        text = entry.title,
                                                        style = MaterialTheme.typography.titleMedium,
                                                        maxLines = 1,
                                                        overflow = TextOverflow.Ellipsis,
                                                        modifier = Modifier.weight(1f, fill = false)
                                                    )
                                                    CollabRolePill(role = role)
                                                }
                                                Text(
                                                    text = if (isFolder) "$hostLabel · Shared folder (${proj.trackIds.size} tracks)" else "$hostLabel · Shared track",
                                                    style = MaterialTheme.typography.bodySmall,
                                                    color = studioTheme.mutedColor,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis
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
            } // end !isGuest Shared With Me

            // Project Type Sections
            ProjectType.entries.forEach { projectType ->
                val rawList = StudioViewModel.sortFolders(
                    snapshot.folders.filter { it.type == projectType.key },
                    sortMode
                )
                val filtered = if (searchQuery.isBlank()) {
                    rawList
                } else {
                    val q = searchQuery.trim()
                    rawList.filter { f ->
                        f.name.contains(q, ignoreCase = true) ||
                            f.genre.contains(q, ignoreCase = true) ||
                            f.status.contains(q, ignoreCase = true) ||
                            f.mood.contains(q, ignoreCase = true)
                    }
                }

                item(key = "sec_header_${projectType.key}") {
                    Spacer(modifier = Modifier.height(6.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = projectType.pluralLabel,
                                style = MaterialTheme.typography.titleLarge
                            )
                            Text(
                                text = projectType.hint,
                                style = MaterialTheme.typography.bodyMedium,
                                color = studioTheme.mutedColor
                            )
                        }
                        AccentFilledButton(
                            onClick = { newFolderType = projectType },
                            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 10.dp),
                            modifier = Modifier.testTag("new_${projectType.key}_button")
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Add,
                                contentDescription = null,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(modifier = Modifier.width(4.dp))
                            Text(
                                text = projectType.singularLabel,
                                style = MaterialTheme.typography.labelLarge
                            )
                        }
                    }
                }

                if (filtered.isEmpty()) {
                    item(key = "empty_${projectType.key}") {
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
                                        "No ${projectType.pluralLabel.lowercase()} yet. Tap + ${projectType.singularLabel} to start one."
                                    } else {
                                        "No matching ${projectType.pluralLabel.lowercase()}."
                                    },
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = studioTheme.mutedColor
                                )
                            }
                        }
                    }
                } else {
                    itemsIndexed(
                        items = filtered,
                        key = { _, f -> f.id }
                    ) { index, folder ->
                        val trackCount = snapshot.tracksInFolder(folder.id).size
                        DraggableFolderRow(
                            folder = folder,
                            index = index,
                            totalCount = filtered.size,
                            trackCount = trackCount,
                            coverFile = viewModel.getCoverFile(folder.coverFileName),
                            canDrag = sortMode == SortMode.CUSTOM && searchQuery.isBlank() && filtered.size > 1,
                            onOpen = { onOpenFolder(folder.id) },
                            onCoverClick = { coverFolder = folder },
                            onStatusClick = { statusFolder = folder },
                            onEditClick = { editingFolder = folder },
                            onExportCardClick = { exportingCardFolder = folder },
                            onExportJsonClick = {
                                pendingExportJsonFolder = folder
                                val safe = ExportShareHelper.sanitizeFileName(folder.name, "Folder")
                                exportFolderJsonLauncher.launch("${safe}_backup.azfolder.json")
                            },
                            onDeleteClick = { deletingFolder = folder },
                            onMoveTo = { targetIndex ->
                                if (targetIndex != index && targetIndex in filtered.indices) {
                                    val mutable = rawList.toMutableList()
                                    val item = mutable.removeAt(index)
                                    mutable.add(targetIndex, item)
                                    viewModel.reorderFolders(mutable.map { it.id })
                                }
                            }
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun DraggableFolderRow(
    folder: ProjectFolder,
    index: Int,
    totalCount: Int,
    trackCount: Int,
    coverFile: java.io.File?,
    canDrag: Boolean,
    onOpen: () -> Unit,
    onCoverClick: () -> Unit,
    onStatusClick: () -> Unit,
    onEditClick: () -> Unit,
    onExportCardClick: () -> Unit,
    onExportJsonClick: () -> Unit,
    onDeleteClick: () -> Unit,
    onMoveTo: (Int) -> Unit
) {
    val studioTheme = LocalStudioTheme.current
    val type = folder.projectType()

    var dragOffsetY by remember { mutableFloatStateOf(0f) }
    var isDragging by remember { mutableStateOf(false) }
    var rowHeightPx by remember { mutableIntStateOf(160) }
    var menuExpanded by remember { mutableStateOf(false) }

    Surface(
        shape = RoundedCornerShape(22.dp),
        color = studioTheme.cardColor,
        border = BorderStroke(
            width = 1.dp,
            color = if (isDragging) studioTheme.primaryColor else studioTheme.softCardBorder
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
            .testTag("folder_row_${folder.id}")
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clickable(onClick = onOpen)
                .padding(start = if (canDrag) 4.dp else 14.dp, end = 8.dp, top = 8.dp, bottom = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            if (canDrag) {
                Box(
                    modifier = Modifier
                        .size(width = 34.dp, height = 56.dp)
                        .pointerInput(folder.id, index, totalCount) {
                            detectVerticalDragGestures(
                                onDragStart = {
                                    isDragging = true
                                    dragOffsetY = 0f
                                },
                                onVerticalDrag = { change, dragAmount ->
                                    change.consume()
                                    dragOffsetY += dragAmount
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
                        },
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Rounded.DragIndicator,
                        contentDescription = "Drag to reorder",
                        tint = studioTheme.mutedColor,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }

            CoverArtBox(
                coverFile = coverFile,
                coverData = folder.coverData,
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
                        text = folder.name,
                        style = MaterialTheme.typography.titleMedium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                    Box {
                        IconButton(
                            onClick = { menuExpanded = true },
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .testTag("folder_menu_${folder.id}")
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.MoreVert,
                                contentDescription = "Project options",
                                tint = studioTheme.mutedColor,
                                modifier = Modifier.size(19.dp)
                            )
                        }
                        DropdownMenu(
                            expanded = menuExpanded,
                            onDismissRequest = { menuExpanded = false }
                        ) {
                            DropdownMenuItem(
                                leadingIcon = { Icon(Icons.Rounded.Image, contentDescription = null) },
                                text = { Text("Export Card (.png)") },
                                onClick = {
                                    menuExpanded = false
                                    onExportCardClick()
                                }
                            )
                            DropdownMenuItem(
                                leadingIcon = { Icon(Icons.Rounded.Download, contentDescription = null) },
                                text = { Text("Export Folder (.json)") },
                                onClick = {
                                    menuExpanded = false
                                    onExportJsonClick()
                                },
                                modifier = Modifier.testTag("folder_export_json_${folder.id}")
                            )
                            DropdownMenuItem(
                                leadingIcon = { Icon(Icons.Rounded.Edit, contentDescription = null) },
                                text = { Text("Edit Details") },
                                onClick = {
                                    menuExpanded = false
                                    onEditClick()
                                }
                            )
                            HorizontalDivider()
                            DropdownMenuItem(
                                leadingIcon = { Icon(Icons.Rounded.Close, contentDescription = null) },
                                text = { Text("Delete Project") },
                                onClick = {
                                    menuExpanded = false
                                    onDeleteClick()
                                }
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
                        status = folder.trackStatus(),
                        onClick = onStatusClick
                    )
                    if (folder.collaboratorUids.isNotEmpty()) {
                        Surface(
                            shape = RoundedCornerShape(999.dp),
                            color = studioTheme.softTintColor
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(3.dp)
                            ) {
                                AccentGradientIcon(
                                    imageVector = Icons.Rounded.Group,
                                    contentDescription = "Collaborators",
                                    modifier = Modifier.size(12.dp)
                                )
                                AccentGradientText(
                                    text = "${folder.collaboratorUids.size + 1}",
                                    style = MaterialTheme.typography.labelSmall
                                )
                            }
                        }
                    }
                    val genrePart = if (folder.genre.isNotBlank()) "${folder.genre} · " else ""
                    val countPart = "$trackCount track${if (trackCount == 1) "" else "s"}"
                    val needsWarning = trackCount > 0 && !type.isTrackCountValid(trackCount)
                    val tailPart = if (needsWarning) {
                        "needs ${type.hint}"
                    } else {
                        "Edited ${formatTimestampDate(folder.updatedAt ?: folder.createdAt)}"
                    }
                    Text(
                        text = "$genrePart$countPart · $tailPart",
                        style = MaterialTheme.typography.bodyMedium,
                        color = if (needsWarning) studioTheme.warningColor else studioTheme.mutedColor,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                }
            }
        }
    }
}

@Composable
private fun SharedInviteRow(
    invite: CollabInviteItem,
    hostProfile: PublicProfile,
    onInspectHost: () -> Unit,
    onAccept: () -> Unit,
    onDecline: () -> Unit
) {
    val studioTheme = LocalStudioTheme.current
    val role = invite.collabRole()
    val scopeLabel = if (invite.scopeType == CollabScopeType.FOLDER) "Folder" else "Track"
    val hostLabel = hostProfile.effectiveTitle() +
        if (hostProfile.username.isNotBlank()) " (@${hostProfile.username})" else ""

    Surface(
        shape = RoundedCornerShape(22.dp),
        color = studioTheme.cardColor,
        border = BorderStroke(1.dp, role.badgeColor.copy(alpha = 0.55f)),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("shared_invite_row_${invite.id}")
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                ArtistAvatar(
                    avatarFile = null,
                    displayName = hostProfile.effectiveTitle(),
                    size = 44.dp,
                    avatarData = hostProfile.avatarData,
                    statusDotColor = hostProfile.availability().color,
                    statusIcon = hostProfile.availability().icon,
                    onClick = onInspectHost
                )
                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text(
                            text = invite.projectTitle.ifBlank { "Untitled $scopeLabel" },
                            style = MaterialTheme.typography.titleMedium,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f, fill = false)
                        )
                        CollabRolePill(role = role)
                    }
                    Text(
                        text = "$scopeLabel invite from $hostLabel",
                        style = MaterialTheme.typography.bodySmall,
                        color = studioTheme.mutedColor,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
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
                    modifier = Modifier
                        .weight(1f)
                        .testTag("shared_decline_invite_${invite.id}")
                ) {
                    Text("Decline")
                }
                AccentFilledButton(
                    onClick = onAccept,
                    modifier = Modifier
                        .weight(1f)
                        .testTag("shared_accept_invite_${invite.id}")
                ) {
                    Text("Join $scopeLabel")
                }
            }
        }
    }
}

@Composable
private fun SharedFolderRow(
    folder: ProjectFolder,
    hostProfile: PublicProfile,
    role: CollabRole,
    trackCount: Int,
    onInspectHost: () -> Unit,
    onClick: () -> Unit
) {
    val studioTheme = LocalStudioTheme.current
    val hostLabel = hostProfile.effectiveTitle() +
        if (hostProfile.username.isNotBlank()) " (@${hostProfile.username})" else ""
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(22.dp),
        color = studioTheme.cardColor,
        border = BorderStroke(1.dp, role.badgeColor.copy(alpha = 0.45f)),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("shared_folder_row_${folder.id}")
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            CoverArtBox(
                coverFile = null,
                coverData = folder.coverData,
                size = 50.dp,
                cornerRadius = 3.5.dp,
                onClick = onClick
            )
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(5.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        text = folder.name,
                        style = MaterialTheme.typography.titleMedium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false)
                    )
                    CollabRolePill(role = role)
                }
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    ArtistAvatar(
                        avatarFile = null,
                        displayName = hostProfile.effectiveTitle(),
                        size = 24.dp,
                        avatarData = hostProfile.avatarData,
                        onClick = onInspectHost
                    )
                    StatusPill(status = folder.trackStatus(), onClick = onClick)
                    Text(
                        text = "$hostLabel · ${folder.projectType().singularLabel} · $trackCount track${if (trackCount == 1) "" else "s"}",
                        style = MaterialTheme.typography.bodySmall,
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

@Composable
private fun SharedTrackRow(
    track: TrackItem,
    hostProfile: PublicProfile,
    role: CollabRole,
    onInspectHost: () -> Unit,
    onClick: () -> Unit
) {
    val studioTheme = LocalStudioTheme.current
    val hostLabel = hostProfile.effectiveTitle() +
        if (hostProfile.username.isNotBlank()) " (@${hostProfile.username})" else ""
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(22.dp),
        color = studioTheme.cardColor,
        border = BorderStroke(1.dp, role.badgeColor.copy(alpha = 0.45f)),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("shared_track_row_${track.id}")
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            CoverArtBox(
                coverFile = null,
                coverData = track.coverData,
                size = 50.dp,
                cornerRadius = 3.5.dp,
                onClick = onClick
            )
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(5.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        text = track.name,
                        style = MaterialTheme.typography.titleMedium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false)
                    )
                    CollabRolePill(role = role)
                }
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    ArtistAvatar(
                        avatarFile = null,
                        displayName = hostProfile.effectiveTitle(),
                        size = 24.dp,
                        avatarData = hostProfile.avatarData,
                        onClick = onInspectHost
                    )
                    StatusPill(status = track.trackStatus(), onClick = onClick)
                    val bpmPart = if (track.bpm > 0L) " · ${track.bpm} BPM" else ""
                    Text(
                        text = "$hostLabel$bpmPart",
                        style = MaterialTheme.typography.bodySmall,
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

@Composable
private fun SharedCategorySubheader(
    title: String,
    count: Int,
    testTagName: String
) {
    val studioTheme = LocalStudioTheme.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 4.dp)
            .testTag(testTagName),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        AccentGradientText(
            text = title,
            style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold)
        )
        Surface(
            shape = RoundedCornerShape(999.dp),
            color = studioTheme.softTintColor
        ) {
            AccentGradientText(
                text = count.toString(),
                style = MaterialTheme.typography.labelSmall,
                modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
            )
        }
    }
}
