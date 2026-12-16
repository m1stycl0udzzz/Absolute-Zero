package com.example.ui.screens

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
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.AlternateEmail
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Email
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.Language
import androidx.compose.material.icons.rounded.LocationOn
import androidx.compose.material.icons.rounded.Mail
import androidx.compose.material.icons.rounded.PersonSearch
import androidx.compose.material.icons.rounded.PushPin
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.SwitchAccount
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import android.graphics.BitmapFactory
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.material.icons.rounded.Album
import androidx.compose.material.icons.rounded.Audiotrack
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.PictureAsPdf
import androidx.compose.material.icons.rounded.UploadFile
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.IconButton
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.window.DialogProperties
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.R
import com.example.data.local.LocalMediaStore
import com.example.data.model.AvailabilityStatus
import com.example.data.model.PublicProfile
import com.example.data.model.PublicSpotlightFolder
import com.example.data.model.PublicSpotlightTrack
import com.example.data.model.ReleaseTrackEntry
import com.example.data.model.RequestStatus
import com.example.data.model.VoiceMemoItem
import com.example.export.ExportShareHelper
import com.example.export.PdfExportEngine
import com.example.ui.components.AccentFilledButton
import com.example.ui.components.AccentGradientIcon
import com.example.ui.components.AccentGradientText
import com.example.ui.components.ArtistAvatar
import com.example.ui.components.AudioPreviewBar
import com.example.ui.components.AvailabilityStatusPill
import com.example.ui.components.BubblyIconButton
import com.example.ui.components.ConfirmDeleteDialog
import com.example.ui.components.CoverArtBox
import com.example.ui.components.CustomStatusBadge
import com.example.ui.components.CustomStatusDialog
import com.example.ui.components.EditFullProfileSheet
import com.example.ui.components.FollowListSheet
import com.example.ui.components.ImeClosingBackHandler
import com.example.ui.components.PdfExportScope
import com.example.ui.components.PdfPreviewSheet
import com.example.ui.components.ProfileBannerBox
import com.example.ui.components.ReadOnlyLyricsSheet
import com.example.ui.components.StatusIconWell
import com.example.ui.components.StatusPill
import com.example.ui.components.WindowImeGuardEffect
import com.example.ui.components.rememberIsImeVisible
import com.example.ui.components.rememberWindowImeGuard
import com.example.ui.theme.LocalStudioTheme
import com.example.ui.theme.ProvideProfileTheme
import com.example.ui.viewmodel.CollabSnapshot
import com.example.ui.viewmodel.SocialSnapshot
import com.example.ui.viewmodel.SocialViewModel
import com.example.ui.viewmodel.StudioSnapshot
import com.example.ui.viewmodel.StudioViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ProfileScreen(
    snapshot: StudioSnapshot,
    viewModel: StudioViewModel,
    friendsCount: Int = 0,
    unreadInboxCount: Int = 0,
    accountCount: Int = 1,
    collabSnapshot: CollabSnapshot = CollabSnapshot(),
    socialSnapshot: SocialSnapshot = SocialSnapshot(),
    socialViewModel: SocialViewModel? = null,
    onBackToHub: () -> Unit,
    onOpenTrack: (String) -> Unit,
    onOpenFolder: (String) -> Unit = {},
    onOpenStudioTrack: (ownerId: String, trackId: String) -> Unit = { _, _ -> },
    onOpenFolderScreen: (ownerId: String, folderId: String) -> Unit = { _, _ -> },
    onOpenAccountSwitcher: () -> Unit = {},
    onOpenSearchArtists: () -> Unit = {},
    onOpenInbox: () -> Unit = {},
    onOpenSettings: () -> Unit
) {
    val settings = snapshot.settings
    ProvideProfileTheme(
        themeMode = settings.profileThemeMode,
        accentA = settings.profileThemeAColor(),
        accentB = settings.profileThemeBColor(),
        angleDeg = settings.profileThemeAngleDeg.toInt()
    ) {
    val studioTheme = LocalStudioTheme.current
    val clipboard = LocalClipboardManager.current

    var showEditSheet by remember { mutableStateOf(false) }
    var showAvailabilityDialog by remember { mutableStateOf(false) }
    var showCustomStatusDialog by remember { mutableStateOf(false) }
    var copiedPressKit by remember { mutableStateOf(false) }
    var showFollowListSheet by remember { mutableStateOf<Pair<String, Boolean>?>(null) }
    var inspectedFollowArtist by remember { mutableStateOf<PublicProfile?>(null) }
    var messageTargetArtist by remember { mutableStateOf<PublicProfile?>(null) }
    var showEpkPdfSheet by remember { mutableStateOf(false) }
    var ownSpotlightTrack by remember(settings.userId, settings.pinnedTrackId) {
        mutableStateOf<PublicSpotlightTrack?>(null)
    }
    var spotlightAudioRefreshTick by remember { mutableStateOf(0) }
    var spotlightAudioMenuOpen by remember { mutableStateOf(false) }
    var showSpotlightMemoPicker by remember { mutableStateOf(false) }

    val context = LocalContext.current
    val actionBusy = socialViewModel?.actionBusy?.collectAsStateWithLifecycle()?.value ?: false

    val spotlightAudioPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            viewModel.updateSpotlightAudioFromUri(uri) { ok ->
                if (ok) spotlightAudioRefreshTick++
            }
        }
    }

    LaunchedEffect(settings.userId, settings.pinnedTrackId, spotlightAudioRefreshTick, socialViewModel) {
        ownSpotlightTrack = if (settings.pinnedTrackId.isNotBlank() && socialViewModel != null) {
            socialViewModel.loadSpotlightTrack(settings.userId)
        } else null
    }

    ImeClosingBackHandler()

    LaunchedEffect(copiedPressKit) {
        if (copiedPressKit) {
            delay(1600)
            copiedPressKit = false
        }
    }

    if (showEditSheet) {
        EditFullProfileSheet(
            settings = settings,
            tracks = snapshot.tracks,
            folders = snapshot.folders,
            viewModel = viewModel,
            onDismiss = { showEditSheet = false }
        )
    }

    if (showCustomStatusDialog) {
        CustomStatusDialog(
            initialText = settings.activeCustomStatus(),
            initialExpiresAtMs = settings.customStatusExpiresAtMs,
            onSave = { text, expiresAtMs ->
                viewModel.updateCustomStatus(text, expiresAtMs) { ok ->
                    if (ok) showCustomStatusDialog = false
                }
            },
            onClear = {
                viewModel.updateCustomStatus("", 0L) { ok ->
                    if (ok) showCustomStatusDialog = false
                }
            },
            onDismiss = { showCustomStatusDialog = false }
        )
    }

    if (showAvailabilityDialog) {
        val availImeGuard = rememberWindowImeGuard()
        AlertDialog(
            onDismissRequest = { showAvailabilityDialog = false },
            properties = DialogProperties(dismissOnBackPress = !availImeGuard.shouldBlockBackDismiss),
            shape = RoundedCornerShape(26.dp),
            containerColor = studioTheme.cardColor,
            title = {
                WindowImeGuardEffect(availImeGuard)
                Text("Studio Availability", style = MaterialTheme.typography.titleLarge)
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    AvailabilityStatus.entries.forEach { st ->
                        val selected = st == settings.availability()
                        Surface(
                            onClick = {
                                viewModel.updateAvailabilityStatus(st)
                                showAvailabilityDialog = false
                            },
                            shape = RoundedCornerShape(16.dp),
                            color = if (selected) st.color.copy(alpha = 0.14f) else studioTheme.bgColor,
                            border = BorderStroke(
                                1.dp,
                                if (selected) st.color else studioTheme.borderColor
                            ),
                            modifier = Modifier
                                .fillMaxWidth()
                                .minimumInteractiveComponentSize()
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 14.dp, vertical = 12.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                StatusIconWell(
                                    icon = st.icon,
                                    color = st.color,
                                    size = 30.dp,
                                    filled = selected
                                )
                                Text(
                                    text = st.label,
                                    style = MaterialTheme.typography.bodyLarge,
                                    fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
                                    modifier = Modifier.weight(1f)
                                )
                                if (selected) {
                                    Icon(
                                        imageVector = Icons.Rounded.Check,
                                        contentDescription = "Selected",
                                        tint = st.color,
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                            }
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showAvailabilityDialog = false }) {
                    Text(stringResource(R.string.cancel))
                }
            }
        )
    }

    val avatarFile = viewModel.getAvatarFile(settings.avatarFileName)
    val bannerFile = viewModel.getBannerFile(settings.bannerFileName)
    val rolesList = settings.roleList()
    val finishedTracks = remember(snapshot.tracks) { snapshot.tracks.count { it.status == "Finished" } }
    val totalWords = remember(snapshot.tracks) { snapshot.totalLyricWords() }
    val pinnedTrack = remember(snapshot.tracks, settings.pinnedTrackId) {
        snapshot.tracks.firstOrNull { it.id == settings.pinnedTrackId }
    }
    val pinnedFolder = remember(snapshot.folders, pinnedTrack) {
        pinnedTrack?.let { t -> snapshot.folders.firstOrNull { it.id == t.folderId } }
    }
    val pinnedSpotlightFolder = remember(snapshot.folders, settings.pinnedFolderId) {
        snapshot.folders.firstOrNull { it.id == settings.pinnedFolderId }
    }
    val myPublicProfile = remember(settings, pinnedTrack, pinnedSpotlightFolder) {
        val visibleEmail = settings.email
            .trim()
            .takeIf { it.isNotBlank() && !it.endsWith("@users.absolutezero.app", ignoreCase = true) }
            .orEmpty()
        PublicProfile(
            userId = settings.userId,
            displayName = settings.displayName,
            username = settings.username,
            bio = settings.bio,
            roles = settings.roles,
            location = settings.location,
            availabilityStatus = settings.availabilityStatus,
            dawSetup = settings.dawSetup,
            socialHandle = settings.socialHandle,
            websiteUrl = settings.websiteUrl,
            showEmailOnProfile = settings.showEmailOnProfile && visibleEmail.isNotBlank(),
            publicEmail = if (settings.showEmailOnProfile) visibleEmail else "",
            avatarData = settings.avatarData,
            bannerMode = settings.bannerMode,
            bannerData = settings.bannerData,
            bannerAH = settings.bannerAH,
            bannerAS = settings.bannerAS,
            bannerAL = settings.bannerAL,
            bannerBH = settings.bannerBH,
            bannerBS = settings.bannerBS,
            bannerBL = settings.bannerBL,
            pinnedTrackId = settings.pinnedTrackId,
            pinnedTrackTitle = pinnedTrack?.name.orEmpty(),
            pinnedFolderId = settings.pinnedFolderId,
            pinnedFolderName = pinnedSpotlightFolder?.name.orEmpty(),
            profileThemeMode = settings.profileThemeMode,
            profileThemeAH = settings.profileThemeAH,
            profileThemeAS = settings.profileThemeAS,
            profileThemeAL = settings.profileThemeAL,
            profileThemeBH = settings.profileThemeBH,
            profileThemeBS = settings.profileThemeBS,
            profileThemeBL = settings.profileThemeBL,
            profileThemeAngleDeg = settings.profileThemeAngleDeg,
            customStatusText = settings.customStatusText,
            customStatusExpiresAtMs = settings.customStatusExpiresAtMs
        )
    }

    val myFollowersList = remember(socialSnapshot.follows, settings.userId) {
        socialSnapshot.followersOf(settings.userId)
    }
    val myFollowingList = remember(socialSnapshot.follows, settings.userId) {
        socialSnapshot.followingOf(settings.userId)
    }
    val myFollowerCount = myFollowersList.size
    val myFollowingCount = myFollowingList.size

    showFollowListSheet?.let { (sheetTitle, isFollowers) ->
        FollowListSheet(
            title = sheetTitle,
            items = if (isFollowers) myFollowersList else myFollowingList,
            isFollowersList = isFollowers,
            myUid = settings.userId,
            mySettings = settings,
            socialSnapshot = socialSnapshot,
            socialViewModel = socialViewModel,
            onInspectArtist = { profile ->
                showFollowListSheet = null
                if (profile.userId != settings.userId) {
                    inspectedFollowArtist = profile
                }
            },
            onDismiss = { showFollowListSheet = null }
        )
    }

    inspectedFollowArtist?.let { rawArtist ->
        val artist = socialSnapshot.profilesByUid[rawArtist.userId] ?: rawArtist
        ArtistProfileBottomSheet(
            artist = artist,
            myUid = settings.userId,
            socialSnapshot = socialSnapshot,
            socialViewModel = socialViewModel,
            collabSnapshot = collabSnapshot,
            mySettings = settings,
            actionBusy = actionBusy,
            loadSpotlightTrack = { uid -> socialViewModel?.loadSpotlightTrack(uid) },
            loadSpotlightFolder = { uid -> socialViewModel?.loadSpotlightFolder(uid) },
            onOpenStudioTrack = onOpenStudioTrack,
            onOpenFolderScreen = onOpenFolderScreen,
            onSendFriendRequest = { socialViewModel?.sendFriendRequest(settings, artist) },
            onAcceptFriendRequest = { reqId -> socialViewModel?.respondToFriendRequest(reqId, true) },
            onDeclineFriendRequest = { reqId -> socialViewModel?.respondToFriendRequest(reqId, false) },
            onRemoveOrCancelFriend = { reqId, wasAccepted ->
                socialViewModel?.removeFriendOrCancelRequest(reqId, wasAccepted)
            },
            onOpenMessageComposer = {
                inspectedFollowArtist = null
                val existingConv = socialSnapshot.findDirectConversation(artist.userId)
                if (existingConv != null) {
                    onOpenInbox()
                } else {
                    messageTargetArtist = artist
                }
            },
            onDismiss = { inspectedFollowArtist = null }
        )
    }

    messageTargetArtist?.let { target ->
        MessageComposerDialog(
            target = target,
            isFriend = socialSnapshot.isAcceptedFriend(target.userId),
            busy = actionBusy,
            onSend = { text ->
                socialViewModel?.sendMessageRequestOrStartChat(
                    mySettings = settings,
                    target = target,
                    messageText = text
                ) {
                    messageTargetArtist = null
                    onOpenInbox()
                }
            },
            onDismiss = { messageTargetArtist = null }
        )
    }

    if (showSpotlightMemoPicker && pinnedTrack != null) {
        var spotlightMemos by remember(pinnedTrack.id, snapshot.memos) {
            mutableStateOf(snapshot.memos)
        }
        var loadingSpotlightMemos by remember(pinnedTrack.id) { mutableStateOf(true) }
        LaunchedEffect(showSpotlightMemoPicker, pinnedTrack.id, snapshot.tracks) {
            loadingSpotlightMemos = true
            val allLoaded = viewModel.loadCandidateMemosForPreview(snapshot.tracks.map { it.id })
            val matching = allLoaded.filter { it.trackId == pinnedTrack.id }
            val others = allLoaded.filter { it.trackId != pinnedTrack.id }
            spotlightMemos = matching + others
            loadingSpotlightMemos = false
        }
        val memoPickerImeGuard = rememberWindowImeGuard()
        AlertDialog(
            onDismissRequest = { showSpotlightMemoPicker = false },
            properties = DialogProperties(dismissOnBackPress = !memoPickerImeGuard.shouldBlockBackDismiss),
            shape = RoundedCornerShape(24.dp),
            containerColor = studioTheme.cardColor,
            title = {
                WindowImeGuardEffect(memoPickerImeGuard)
                Text("Attach Voice Memo to Spotlight", style = MaterialTheme.typography.titleLarge)
            },
            text = {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    if (loadingSpotlightMemos && spotlightMemos.isEmpty()) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 12.dp),
                            horizontalArrangement = Arrangement.Center,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            CircularProgressIndicator(
                                color = studioTheme.primaryColor,
                                modifier = Modifier.size(20.dp),
                                strokeWidth = 2.dp
                            )
                            Spacer(modifier = Modifier.width(10.dp))
                            Text("Loading voice memos…", style = MaterialTheme.typography.bodySmall)
                        }
                    } else if (spotlightMemos.isEmpty()) {
                        Text(
                            text = "No voice memos saved yet. Record a memo in Studio or import an audio file instead.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = studioTheme.mutedColor
                        )
                    } else {
                        spotlightMemos.take(25).forEach { memo ->
                            val memoTrackName = snapshot.tracks.firstOrNull { it.id == memo.trackId }?.name.orEmpty()
                            val secs = (memo.durationMs / 1000L).coerceAtLeast(0L)
                            val durLabel = "%d:%02d".format(secs / 60L, secs % 60L)
                            Surface(
                                onClick = {
                                    showSpotlightMemoPicker = false
                                    viewModel.updateSpotlightAudioFromMemo(memo) { ok ->
                                        if (ok) spotlightAudioRefreshTick++
                                    }
                                },
                                shape = RoundedCornerShape(14.dp),
                                color = if (memo.trackId == pinnedTrack.id) studioTheme.softTintColor.copy(alpha = 0.5f) else studioTheme.bgColor,
                                border = BorderStroke(1.dp, studioTheme.softCardBorder),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .minimumInteractiveComponentSize()
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    AccentGradientIcon(Icons.Rounded.Audiotrack, contentDescription = null, modifier = Modifier.size(18.dp))
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = memo.name.ifBlank { "Voice Memo" },
                                            style = MaterialTheme.typography.bodyMedium,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        val sub = listOfNotNull(
                                            memoTrackName.takeIf { it.isNotBlank() },
                                            memo.structureLabel.takeIf { it.isNotBlank() },
                                            durLabel
                                        ).joinToString(" · ")
                                        Text(
                                            text = sub,
                                            style = MaterialTheme.typography.labelSmall,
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
            },
            confirmButton = {
                TextButton(onClick = { showSpotlightMemoPicker = false }) {
                    Text(stringResource(R.string.cancel))
                }
            }
        )
    }

    if (showEpkPdfSheet) {
        val safeHandle = ExportShareHelper.sanitizeFileName(
            settings.username.ifBlank { settings.effectiveTitle() },
            "artist"
        )
        PdfPreviewSheet(
            title = "${settings.effectiveTitle()} · EPK",
            subtitle = "Electronic Press Kit PDF",
            suggestedFileName = "${safeHandle}_EPK.pdf",
            exportScope = PdfExportScope.ARTIST_EPK,
            onGeneratePdf = { exportOptions, outFile ->
                val spotlightFolderObj = pinnedSpotlightFolder?.let { folder ->
                    PublicSpotlightFolder(
                        id = settings.userId,
                        userId = settings.userId,
                        folderId = folder.id,
                        type = folder.type,
                        name = folder.name,
                        genre = folder.genre,
                        mood = folder.mood,
                        status = folder.status,
                        notes = folder.notes,
                        tracks = snapshot.tracksInFolder(folder.id).map { tr ->
                            ReleaseTrackEntry(
                                trackId = tr.id,
                                folderId = tr.folderId,
                                name = tr.name,
                                genre = tr.genre,
                                bpm = tr.bpm,
                                mood = tr.mood,
                                status = tr.status,
                                lyrics = tr.lyrics,
                                orderIndex = tr.orderIndex
                            )
                        }
                    )
                }
                val spotlightTrackObj = ownSpotlightTrack ?: pinnedTrack?.let { tr ->
                    PublicSpotlightTrack(
                        id = settings.userId,
                        userId = settings.userId,
                        trackId = tr.id,
                        folderId = tr.folderId,
                        folderName = pinnedFolder?.name.orEmpty(),
                        name = tr.name,
                        genre = tr.genre,
                        bpm = tr.bpm,
                        mood = tr.mood,
                        status = tr.status,
                        lyrics = tr.lyrics
                    )
                }
                val avatarBmp = withContext(Dispatchers.IO) {
                    val fileBmp = avatarFile?.takeIf { it.exists() }?.let { f ->
                        runCatching { BitmapFactory.decodeFile(f.absolutePath) }.getOrNull()
                    }
                    fileBmp ?: LocalMediaStore.decodeBase64Bytes(settings.avatarData)?.let { bytes ->
                        runCatching { BitmapFactory.decodeByteArray(bytes, 0, bytes.size) }.getOrNull()
                    }
                }
                PdfExportEngine.generateArtistEpkPdf(
                    context = context,
                    profile = myPublicProfile,
                    spotlightTrack = spotlightTrackObj,
                    spotlightFolder = spotlightFolderObj,
                    followerCount = myFollowerCount,
                    followingCount = myFollowingCount,
                    avatarBitmap = avatarBmp,
                    options = exportOptions,
                    outFile = outFile
                )
            },
            onDismiss = { showEpkPdfSheet = false }
        )
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .windowInsetsPadding(WindowInsets.safeDrawing),
        contentAlignment = Alignment.TopCenter
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 720.dp)
                .verticalScroll(rememberScrollState())
                .padding(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 72.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            // Top bar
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
                        .testTag("profile_back_button")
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
                    AccentFilledButton(
                        onClick = { showEditSheet = true },
                        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 10.dp),
                        modifier = Modifier.testTag("edit_full_profile_button")
                    ) {
                        Icon(Icons.Rounded.Edit, contentDescription = null, modifier = Modifier.size(15.dp))
                        Spacer(modifier = Modifier.width(5.dp))
                        Text(stringResource(R.string.edit_profile), style = MaterialTheme.typography.labelLarge)
                    }
                    BubblyIconButton(
                        icon = Icons.Rounded.SwitchAccount,
                        contentDescription = stringResource(R.string.switch_account),
                        onClick = onOpenAccountSwitcher,
                        badgeCount = 0,
                        highlighted = false,
                        testTagName = "profile_switch_account_button"
                    )
                    BubblyIconButton(
                        icon = Icons.Rounded.Settings,
                        contentDescription = stringResource(R.string.settings_title),
                        onClick = onOpenSettings
                    )
                }
            }

            // Hero Artist Card with Banner + Avatar + Identity + Roles + Bio + Location
            Card(
                shape = RoundedCornerShape(26.dp),
                colors = CardDefaults.cardColors(containerColor = studioTheme.cardColor),
                border = BorderStroke(1.dp, studioTheme.softCardBorder),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.fillMaxWidth()) {
                    Box(
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        ProfileBannerBox(
                            settings = settings,
                            bannerFile = bannerFile,
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(bottom = 38.dp)
                                .aspectRatio(2.5f)
                                .clickable { showEditSheet = true }
                        )

                        ArtistAvatar(
                            avatarFile = avatarFile,
                            displayName = settings.effectiveTitle(),
                            size = 86.dp,
                            avatarData = settings.avatarData,
                            statusDotColor = settings.availability().color,
                            statusIcon = settings.availability().icon,
                            onClick = { showEditSheet = true },
                            modifier = Modifier
                                .align(Alignment.BottomStart)
                                .padding(start = 16.dp)
                        )

                        // Quick availability toggle pill
                        AvailabilityStatusPill(
                            status = settings.availability(),
                            onClick = { showAvailabilityDialog = true },
                            modifier = Modifier
                                .align(Alignment.BottomEnd)
                                .padding(end = 14.dp, bottom = 6.dp)
                                .testTag("availability_pill")
                        )
                    }

                    Column(
                        modifier = Modifier.padding(horizontal = 18.dp, vertical = 14.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Text(
                                text = settings.effectiveTitle(),
                                style = MaterialTheme.typography.headlineMedium
                            )
                            if (settings.username.isNotBlank()) {
                                AccentGradientText(
                                    text = "@${settings.username}",
                                    style = MaterialTheme.typography.bodyMedium,
                                    fontWeight = FontWeight.Medium
                                )
                            }
                        }

                        Row(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Surface(
                                onClick = { showFollowListSheet = "Followers" to true },
                                shape = RoundedCornerShape(999.dp),
                                color = studioTheme.bgColor,
                                border = BorderStroke(1.dp, studioTheme.softCardBorder),
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .testTag("profile_followers_pill")
                            ) {
                                Text(
                                    text = "$myFollowerCount Follower${if (myFollowerCount == 1) "" else "s"}",
                                    style = MaterialTheme.typography.labelMedium,
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp)
                                )
                            }
                            Surface(
                                onClick = { showFollowListSheet = "Following" to false },
                                shape = RoundedCornerShape(999.dp),
                                color = studioTheme.bgColor,
                                border = BorderStroke(1.dp, studioTheme.softCardBorder),
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .testTag("profile_following_pill")
                            ) {
                                Text(
                                    text = "$myFollowingCount Following",
                                    style = MaterialTheme.typography.labelMedium,
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp)
                                )
                            }
                        }

                        val activeStatus = settings.activeCustomStatus()
                        if (activeStatus.isNotBlank()) {
                            CustomStatusBadge(
                                statusText = activeStatus,
                                expiresAtMs = settings.customStatusExpiresAtMs,
                                onClick = { showCustomStatusDialog = true },
                                onClear = { viewModel.updateCustomStatus("", 0L) },
                                modifier = Modifier.testTag("profile_custom_status_badge")
                            )
                        } else {
                            Surface(
                                onClick = { showCustomStatusDialog = true },
                                shape = RoundedCornerShape(14.dp),
                                color = studioTheme.bgColor,
                                border = BorderStroke(1.dp, studioTheme.softCardBorder),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("set_custom_status_button")
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 9.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    AccentGradientIcon(
                                        imageVector = Icons.Rounded.Edit,
                                        contentDescription = null,
                                        modifier = Modifier.size(15.dp)
                                    )
                                    Text(
                                        text = "Set a status · What's going on?",
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = studioTheme.mutedColor
                                    )
                                }
                            }
                        }

                        if (rolesList.isNotEmpty()) {
                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                rolesList.forEach { role ->
                                    Surface(
                                        shape = RoundedCornerShape(999.dp),
                                        color = studioTheme.softTintColor,
                                        border = BorderStroke(1.dp, studioTheme.primaryColor.copy(alpha = 0.25f))
                                    ) {
                                        Text(
                                            text = role,
                                            style = MaterialTheme.typography.labelMedium,
                                            color = MaterialTheme.colorScheme.onSurface,
                                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 5.dp)
                                        )
                                    }
                                }
                            }
                        }

                        if (settings.bio.isNotBlank()) {
                            Text(
                                text = settings.bio,
                                style = MaterialTheme.typography.bodyLarge
                            )
                        } else {
                            Text(
                                text = "Add a bio, roles, location, or custom animated GIF/color-wheel banner in Edit Profile.",
                                style = MaterialTheme.typography.bodyMedium,
                                color = studioTheme.mutedColor
                            )
                        }

                        if (settings.showEmailOnProfile &&
                            settings.email.isNotBlank() &&
                            !settings.email.endsWith("@users.absolutezero.app", ignoreCase = true)
                        ) {
                            ProfileMetaRow(icon = Icons.Rounded.Email, text = settings.email)
                        }
                        if (settings.location.isNotBlank()) {
                            ProfileMetaRow(icon = Icons.Rounded.LocationOn, text = settings.location)
                        }
                        if (settings.dawSetup.isNotBlank()) {
                            ProfileMetaRow(icon = Icons.Rounded.GraphicEq, text = settings.dawSetup)
                        }
                        if (settings.socialHandle.isNotBlank()) {
                            ProfileMetaRow(icon = Icons.Rounded.AlternateEmail, text = settings.socialHandle)
                        }
                        if (settings.websiteUrl.isNotBlank()) {
                            ProfileMetaRow(icon = Icons.Rounded.Language, text = settings.websiteUrl)
                        }
                    }
                }
            }

            // Quick Social Shortcuts
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedButton(
                    onClick = onOpenSearchArtists,
                    shape = RoundedCornerShape(999.dp),
                    border = BorderStroke(1.dp, studioTheme.softCardBorder),
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(Icons.Rounded.PersonSearch, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Find Artists", maxLines = 1)
                }
                OutlinedButton(
                    onClick = onOpenInbox,
                    shape = RoundedCornerShape(999.dp),
                    border = BorderStroke(1.dp, studioTheme.softCardBorder),
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(Icons.Rounded.Mail, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = if (unreadInboxCount > 0) "Inbox ($unreadInboxCount)" else "Inbox",
                        maxLines = 1
                    )
                }
            }

            // Pinned Spotlight Track
            if (pinnedTrack != null) {
                Card(
                    onClick = { onOpenTrack(pinnedTrack.id) },
                    shape = RoundedCornerShape(24.dp),
                    colors = CardDefaults.cardColors(containerColor = studioTheme.cardColor),
                    border = BorderStroke(1.dp, studioTheme.primaryColor.copy(alpha = 0.5f)),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("pinned_track_card")
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            AccentGradientIcon(
                                imageVector = Icons.Rounded.PushPin,
                                contentDescription = null,
                                modifier = Modifier.size(16.dp)
                            )
                            AccentGradientText(
                                text = "Pinned Spotlight Track",
                                style = MaterialTheme.typography.labelLarge
                            )
                        }
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            val coverFile = viewModel.getCoverFile(pinnedTrack.coverFileName)
                                ?: if (pinnedTrack.coverFileName.isBlank() && pinnedTrack.coverData.isBlank()) {
                                    pinnedFolder?.let { viewModel.getCoverFile(it.coverFileName) }
                                } else {
                                    null
                                }
                            val coverData = pinnedTrack.coverData.ifBlank {
                                if (pinnedTrack.coverFileName.isBlank()) pinnedFolder?.coverData.orEmpty() else ""
                            }
                            CoverArtBox(
                                coverFile = coverFile,
                                coverData = coverData,
                                size = 56.dp,
                                cornerRadius = 3.5.dp
                            )
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = pinnedTrack.name,
                                    style = MaterialTheme.typography.titleMedium,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                val meta = listOfNotNull(
                                    pinnedFolder?.name,
                                    pinnedTrack.genre.takeIf { it.isNotBlank() },
                                    pinnedTrack.bpm.takeIf { it > 0L }?.let { "$it BPM" }
                                ).joinToString(" · ")
                                if (meta.isNotBlank()) {
                                    Text(
                                        text = meta,
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = studioTheme.mutedColor,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                            StatusPill(
                                status = pinnedTrack.trackStatus(),
                                onClick = { onOpenTrack(pinnedTrack.id) }
                            )
                        }

                        val activeSpotlightAudio = ownSpotlightTrack?.takeIf { it.hasAudioPreview() }
                        if (activeSpotlightAudio != null) {
                            AudioPreviewBar(
                                playbackKey = "profile_spotlight_${pinnedTrack.id}",
                                base64Audio = activeSpotlightAudio.audioPreviewData,
                                title = activeSpotlightAudio.audioPreviewFileName.ifBlank { pinnedTrack.name },
                                declaredDurationMs = activeSpotlightAudio.audioPreviewDurationMs,
                                trailingAction = {
                                    IconButton(
                                        onClick = {
                                            viewModel.clearSpotlightAudio { ok ->
                                                if (ok) spotlightAudioRefreshTick++
                                            }
                                        },
                                        modifier = Modifier
                                            .minimumInteractiveComponentSize()
                                            .testTag("clear_spotlight_audio_button")
                                    ) {
                                        Icon(
                                            imageVector = Icons.Rounded.Close,
                                            contentDescription = "Remove spotlight audio",
                                            tint = studioTheme.mutedColor
                                        )
                                    }
                                }
                            )
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Box {
                                OutlinedButton(
                                    onClick = { spotlightAudioMenuOpen = true },
                                    shape = RoundedCornerShape(999.dp),
                                    border = BorderStroke(1.dp, studioTheme.softCardBorder),
                                    contentPadding = PaddingValues(horizontal = 14.dp, vertical = 6.dp),
                                    modifier = Modifier
                                        .minimumInteractiveComponentSize()
                                        .testTag("attach_spotlight_audio_button")
                                ) {
                                    AccentGradientIcon(
                                        imageVector = Icons.Rounded.Audiotrack,
                                        contentDescription = null,
                                        modifier = Modifier.size(15.dp)
                                    )
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text(
                                        text = if (activeSpotlightAudio != null) "Replace Audio" else "Attach Audio Preview",
                                        style = MaterialTheme.typography.labelMedium
                                    )
                                }
                                DropdownMenu(
                                    expanded = spotlightAudioMenuOpen,
                                    onDismissRequest = { spotlightAudioMenuOpen = false }
                                ) {
                                    DropdownMenuItem(
                                        text = { Text("Pick from Voice Memos") },
                                        leadingIcon = { Icon(Icons.Rounded.Audiotrack, contentDescription = null) },
                                        onClick = {
                                            spotlightAudioMenuOpen = false
                                            showSpotlightMemoPicker = true
                                        }
                                    )
                                    DropdownMenuItem(
                                        text = { Text("Import Audio File") },
                                        leadingIcon = { Icon(Icons.Rounded.UploadFile, contentDescription = null) },
                                        onClick = {
                                            spotlightAudioMenuOpen = false
                                            spotlightAudioPicker.launch(arrayOf("audio/*"))
                                        }
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // Pinned Spotlight Folder
            if (pinnedSpotlightFolder != null) {
                val folderTrackCount = remember(snapshot.tracks, pinnedSpotlightFolder.id) {
                    snapshot.tracksInFolder(pinnedSpotlightFolder.id).size
                }
                Card(
                    onClick = { onOpenFolder(pinnedSpotlightFolder.id) },
                    shape = RoundedCornerShape(24.dp),
                    colors = CardDefaults.cardColors(containerColor = studioTheme.cardColor),
                    border = BorderStroke(1.dp, studioTheme.primaryColor.copy(alpha = 0.5f)),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("pinned_folder_card")
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            AccentGradientIcon(
                                imageVector = Icons.Rounded.Album,
                                contentDescription = null,
                                modifier = Modifier.size(16.dp)
                            )
                            AccentGradientText(
                                text = "Pinned Spotlight Folder",
                                style = MaterialTheme.typography.labelLarge
                            )
                        }
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            CoverArtBox(
                                coverFile = viewModel.getCoverFile(pinnedSpotlightFolder.coverFileName),
                                coverData = pinnedSpotlightFolder.coverData,
                                size = 56.dp,
                                cornerRadius = 3.5.dp
                            )
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = pinnedSpotlightFolder.name,
                                    style = MaterialTheme.typography.titleMedium,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                val meta = listOfNotNull(
                                    pinnedSpotlightFolder.projectType().singularLabel,
                                    "$folderTrackCount track${if (folderTrackCount == 1) "" else "s"}",
                                    pinnedSpotlightFolder.genre.takeIf { it.isNotBlank() }
                                ).joinToString(" · ")
                                Text(
                                    text = meta,
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = studioTheme.mutedColor,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            StatusPill(
                                status = pinnedSpotlightFolder.trackStatus(),
                                onClick = { onOpenFolder(pinnedSpotlightFolder.id) }
                            )
                        }
                    }
                }
            }

            // Studio Catalog Stats & Copy Press Kit
            Card(
                shape = RoundedCornerShape(24.dp),
                colors = CardDefaults.cardColors(containerColor = studioTheme.cardColor),
                border = BorderStroke(1.dp, studioTheme.softCardBorder),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Text(
                        text = "Studio Catalog",
                        style = MaterialTheme.typography.titleMedium
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        StatTile(label = "Projects", value = snapshot.folders.size.toString(), modifier = Modifier.weight(1f))
                        StatTile(label = "Tracks", value = snapshot.tracks.size.toString(), modifier = Modifier.weight(1f))
                        StatTile(label = "Finished", value = finishedTracks.toString(), modifier = Modifier.weight(1f))
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        StatTile(label = "Friends", value = friendsCount.toString(), modifier = Modifier.weight(1f))
                        StatTile(label = "Memos", value = snapshot.memos.size.toString(), modifier = Modifier.weight(1f))
                        StatTile(label = "Words", value = totalWords.toString(), modifier = Modifier.weight(1f))
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OutlinedButton(
                            onClick = {
                                val epk = buildString {
                                    appendLine(settings.effectiveTitle())
                                    if (settings.username.isNotBlank()) appendLine("@${settings.username}")
                                    if (rolesList.isNotEmpty()) appendLine("Roles: ${rolesList.joinToString(", ")}")
                                    if (settings.location.isNotBlank()) appendLine("Location: ${settings.location}")
                                    if (settings.showEmailOnProfile &&
                                        settings.email.isNotBlank() &&
                                        !settings.email.endsWith("@users.absolutezero.app", ignoreCase = true)
                                    ) appendLine("Contact: ${settings.email}")
                                    appendLine("Status: ${settings.availability().label}")
                                    if (settings.dawSetup.isNotBlank()) appendLine("Studio Rig: ${settings.dawSetup}")
                                    if (settings.socialHandle.isNotBlank()) appendLine("Social: ${settings.socialHandle}")
                                    if (settings.websiteUrl.isNotBlank()) appendLine("Web: ${settings.websiteUrl}")
                                    if (settings.bio.isNotBlank()) {
                                        appendLine()
                                        appendLine(settings.bio)
                                    }
                                    appendLine()
                                    append("Catalog: ${snapshot.folders.size} projects, ${snapshot.tracks.size} tracks ($finishedTracks finished)")
                                }
                                clipboard.setText(AnnotatedString(epk))
                                copiedPressKit = true
                            },
                            shape = RoundedCornerShape(999.dp),
                            modifier = Modifier
                                .weight(1f)
                                .minimumInteractiveComponentSize()
                                .testTag("copy_press_kit_button")
                        ) {
                            Icon(Icons.Rounded.ContentCopy, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(if (copiedPressKit) "Copied!" else "Copy Press Kit", maxLines = 1)
                        }
                        AccentFilledButton(
                            onClick = { showEpkPdfSheet = true },
                            modifier = Modifier
                                .weight(1f)
                                .minimumInteractiveComponentSize()
                                .testTag("profile_export_epk_pdf_button")
                        ) {
                            Icon(Icons.Rounded.PictureAsPdf, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Export EPK PDF", maxLines = 1)
                        }
                    }
                }
            }
        }
    }
    }
}

@Composable
private fun ProfileMetaRow(
    icon: ImageVector,
    text: String
) {
    val studioTheme = LocalStudioTheme.current
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        AccentGradientIcon(
            imageVector = icon,
            contentDescription = null,
            modifier = Modifier.size(16.dp)
        )
        Text(
            text = text,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurface
        )
    }
}

@Composable
private fun StatTile(
    label: String,
    value: String,
    modifier: Modifier = Modifier
) {
    val studioTheme = LocalStudioTheme.current
    Surface(
        shape = RoundedCornerShape(18.dp),
        color = studioTheme.bgColor,
        border = BorderStroke(1.dp, studioTheme.softCardBorder),
        modifier = modifier
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            AccentGradientText(
                text = value,
                style = MaterialTheme.typography.titleLarge
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium,
                color = studioTheme.mutedColor
            )
        }
    }
}
