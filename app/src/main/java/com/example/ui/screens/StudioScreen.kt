package com.example.ui.screens

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.Redo
import androidx.compose.material.icons.automirrored.rounded.Undo
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.BookmarkBorder
import androidx.compose.material.icons.rounded.ChatBubbleOutline
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.Description
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.EditNote
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.FiberManualRecord
import androidx.compose.material.icons.rounded.FormatQuote
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.Group
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Image
import androidx.compose.material.icons.rounded.LibraryMusic
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PictureAsPdf
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.RateReview
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material.icons.rounded.SwapHoriz
import androidx.compose.material.icons.rounded.Timeline
import androidx.compose.material.icons.rounded.UploadFile
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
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
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.R
import com.example.audio.MetronomeEngine
import com.example.audio.VoiceMemoAudioController
import com.example.data.dictionary.RhymeService
import com.example.data.model.CollabRole
import com.example.data.model.CollabScopeType
import com.example.data.model.CollabSelectionHelper
import com.example.data.model.CommentTargetType
import com.example.data.model.DefaultLyricSections
import com.example.data.model.VersionHistoryEntry
import com.example.data.model.folderCollabId
import com.example.data.model.trackCollabId
import androidx.compose.material.icons.rounded.Check
import com.example.data.model.AltTakesStructureSwapper
import com.example.data.model.LineSelectionInfo
import com.example.data.model.LyricAnalyzer
import com.example.data.model.LyricStructureBlock
import com.example.data.model.PresetGenres
import com.example.data.model.PublicProfile
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.graphics.toArgb
import com.example.data.model.PublicReleaseItem
import com.example.data.model.RequestStatus
import com.example.data.model.SongReference
import com.example.data.model.VoiceMemoItem
import com.example.export.ExportShareHelper
import com.example.export.LineDiffEngine
import com.example.export.PdfExportEngine
import com.example.ui.components.AccentFilledButton
import com.example.ui.components.AccentGradientIcon
import com.example.ui.components.AccentGradientText
import com.example.ui.components.AnnotatedLyricsEditor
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
import com.example.ui.components.CustomStructureDialog
import com.example.ui.components.GenreTagEditor
import com.example.ui.components.ImeClosingBackHandler
import com.example.ui.components.ImportSpotifyMemoDialog
import com.example.ui.components.LyricPosterCreatorDialog
import com.example.ui.components.LyricVaultSheet
import com.example.ui.components.PdfExportScope
import com.example.ui.components.PdfPreviewSheet
import com.example.ui.components.PendingVoiceMemoDraft
import com.example.ui.components.ProposeEditDialog
import com.example.ui.components.RhymeAndSchemeCard
import com.example.ui.components.SaveOrEditVoiceMemoDialog
import com.example.ui.components.SegmentedRow
import com.example.ui.components.AddSpotifyReferenceDialog
import com.example.ui.components.SongReferencesStudioCard
import com.example.ui.components.SongwritingToolsPanel
import com.example.ui.components.StatusPickerDialog
import com.example.ui.components.StatusPill
import com.example.ui.components.StructureOptionsBar
import com.example.ui.components.StructuredLyricsSectionList
import com.example.ui.components.SuggestionTargetDraft
import com.example.ui.components.TextUndoRedoController
import com.example.ui.components.VersionHistorySheet
import com.example.ui.components.VoiceMemoEditorDialog
import com.example.ui.components.VoiceMemosCard
import java.io.File
import com.example.ui.components.WindowImeGuardEffect
import com.example.ui.components.rememberIsImeVisible
import com.example.ui.components.rememberWindowImeGuard
import com.example.ui.theme.LocalStudioTheme
import com.example.ui.viewmodel.CollabSnapshot
import com.example.ui.viewmodel.CollabViewModel
import com.example.ui.viewmodel.ShowcaseViewModel
import com.example.ui.viewmodel.SocialSnapshot
import com.example.ui.viewmodel.SocialViewModel
import com.example.ui.viewmodel.StudioSnapshot
import com.example.ui.viewmodel.StudioViewModel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

private data class StudioVersionSignature(
    val title: String,
    val genre: String,
    val bpmText: String,
    val mood: String,
    val lyrics: String,
    val notes: String,
    val status: String,
    val coverFileName: String
)

@Composable
fun StudioScreen(
    trackId: String,
    ownerId: String = "",
    snapshot: StudioSnapshot,
    viewModel: StudioViewModel,
    collabSnapshot: CollabSnapshot = CollabSnapshot(),
    collabViewModel: CollabViewModel? = null,
    socialViewModel: SocialViewModel? = null,
    socialSnapshot: SocialSnapshot = SocialSnapshot(),
    showcaseReleases: List<PublicReleaseItem> = emptyList(),
    showcaseViewModel: ShowcaseViewModel? = null,
    onOpenStudioTrack: (ownerId: String, trackId: String) -> Unit = { _, _ -> },
    onOpenFolderScreen: (ownerId: String, folderId: String) -> Unit = { _, _ -> },
    onBackToFolder: (String) -> Unit,
    onOpenInbox: (String?) -> Unit = {},
    onOpenSettings: () -> Unit
) {
    val myUid = snapshot.settings.userId
    val resolvedOwnerId = ownerId.ifBlank { myUid }
    val isOwnTrack = resolvedOwnerId == myUid
    val studioTheme = LocalStudioTheme.current

    var fallbackTrack by remember(resolvedOwnerId, trackId) { mutableStateOf<com.example.data.model.TrackItem?>(null) }
    var fallbackFolder by remember(resolvedOwnerId, trackId) { mutableStateOf<com.example.data.model.ProjectFolder?>(null) }
    var fallbackDone by remember(resolvedOwnerId, trackId) { mutableStateOf(isOwnTrack) }

    val liveTrack = if (isOwnTrack) {
        snapshot.tracks.firstOrNull { it.id == trackId }
    } else {
        collabSnapshot.sharedTracks.firstOrNull { it.id == trackId && it.userId == resolvedOwnerId }
    }

    LaunchedEffect(resolvedOwnerId, trackId, isOwnTrack, liveTrack == null) {
        if (!isOwnTrack && liveTrack == null && collabViewModel != null) {
            fallbackDone = false
            val (fetchedTrack, fetchedFolder) = collabViewModel.fetchSharedTrackFallback(resolvedOwnerId, trackId)
            fallbackTrack = fetchedTrack
            fallbackFolder = fetchedFolder
            fallbackDone = true
        } else if (isOwnTrack || liveTrack != null) {
            fallbackDone = true
        }
    }

    val track = liveTrack ?: if (!isOwnTrack) fallbackTrack else null

    if (track == null) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .windowInsetsPadding(WindowInsets.safeDrawing),
            contentAlignment = Alignment.Center
        ) {
            if (!isOwnTrack && (!collabSnapshot.isLoaded || !fallbackDone)) {
                androidx.compose.material3.CircularProgressIndicator(color = studioTheme.primaryColor)
            } else {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text("Track not found", style = MaterialTheme.typography.titleMedium)
                    Spacer(modifier = Modifier.height(8.dp))
                    TextButton(onClick = { onBackToFolder("") }) {
                        Text("Back")
                    }
                }
            }
        }
        return
    }

    val folder = if (isOwnTrack) {
        snapshot.folders.firstOrNull { it.id == track.folderId }
    } else {
        collabSnapshot.sharedFolders.firstOrNull { it.id == track.folderId && it.userId == track.userId }
            ?: fallbackFolder
    }
    val myRole = collabViewModel?.let { collabSnapshot.effectiveRoleForTrack(track, folder, it.currentUserId) }
        ?: CollabRole.HOST
    val canEditMeta = myRole.canEditMetadataAndCover
    val canWrite = myRole.canWriteLyricsAndNotes
    val canFeedback = myRole.canComment || myRole.canUseSuggestions
    val canManageVersions = myRole.canManageVersionHistory

    val trackVersions by remember(track.userId, track.id, canManageVersions) {
        if (canManageVersions) viewModel.observeTrackVersions(track.userId, track.id)
        else flowOf(emptyList())
    }.collectAsStateWithLifecycle(initialValue = emptyList())

    val memos by remember(track.userId, track.id) {
        viewModel.observeTrackMemos(track.userId, track.id)
    }.collectAsStateWithLifecycle(initialValue = emptyList())
    val context = LocalContext.current
    val clipboard = LocalClipboardManager.current
    val scope = rememberCoroutineScope()
    val scrollState = rememberScrollState()
    val lyricsFocusRequester = remember { FocusRequester() }

    val isImeVisible = rememberIsImeVisible()
    var wasImeVisible by remember(track.id) { mutableStateOf(false) }
    var isTitleFocused by remember(track.id) { mutableStateOf(false) }
    var wasTitleFocused by remember(track.id) { mutableStateOf(false) }
    val lyricsUndoController = remember(track.id) { TextUndoRedoController() }

    // Local editable studio fields (synced with track, debounced save to Firestore)
    var title by remember(track.id) { mutableStateOf(track.name) }
    var genre by remember(track.id) { mutableStateOf(track.genre) }
    var bpmText by remember(track.id) { mutableStateOf(track.bpm.takeIf { it > 0L }?.toString() ?: "") }
    var mood by remember(track.id) { mutableStateOf(track.mood) }
    var lyricsValue by remember(track.id) { mutableStateOf(TextFieldValue(track.lyrics)) }
    var notes by remember(track.id) { mutableStateOf(track.notes) }
    var hasPendingLocalEdits by remember(track.id) { mutableStateOf(false) }
    var userEditedInSession by remember(track.id) { mutableStateOf(false) }

    LaunchedEffect(track.name, track.genre, track.bpm, track.mood, track.lyrics, track.notes) {
        if (!hasPendingLocalEdits) {
            if (!isTitleFocused && !isImeVisible) {
                title = track.name
            }
            genre = track.genre
            bpmText = track.bpm.takeIf { it > 0L }?.toString() ?: ""
            mood = track.mood
            if (lyricsValue.text != track.lyrics) {
                lyricsValue = TextFieldValue(track.lyrics, TextRange(track.lyrics.length))
            }
            notes = track.notes
        }
    }

    LaunchedEffect(isImeVisible) {
        if (wasImeVisible && !isImeVisible && canEditMeta && title.trim().isEmpty()) {
            title = "Untitled"
            hasPendingLocalEdits = true
            if (track.name != "Untitled") {
                userEditedInSession = true
            }
        }
        wasImeVisible = isImeVisible
    }

    LaunchedEffect(isTitleFocused, isImeVisible) {
        if (wasTitleFocused && !isTitleFocused && !isImeVisible && canEditMeta && title.trim().isEmpty()) {
            title = "Untitled"
            hasPendingLocalEdits = true
            if (track.name != "Untitled") {
                userEditedInSession = true
            }
        }
        wasTitleFocused = isTitleFocused
    }

    fun flushSave(forceNormalizeEmptyTitle: Boolean = false) {
        if (!canWrite) {
            hasPendingLocalEdits = false
            return
        }
        if (canEditMeta) {
            val parsedBpm = bpmText.toLongOrNull()?.let { if (it in 20L..300L) it else 0L } ?: 0L
            val effectiveName = if (title.trim().isEmpty() && !forceNormalizeEmptyTitle) {
                track.name.ifBlank { "Untitled" }
            } else {
                title.trim().ifEmpty { "Untitled" }
            }
            viewModel.saveStudioContent(
                trackId = track.id,
                folderId = track.folderId,
                name = effectiveName,
                genre = genre,
                bpm = parsedBpm,
                mood = mood,
                lyrics = lyricsValue.text,
                notes = notes,
                ownerId = track.userId
            )
        } else {
            viewModel.saveWriterTrackContent(
                ownerId = track.userId,
                trackId = track.id,
                lyrics = lyricsValue.text,
                notes = notes
            )
        }
        hasPendingLocalEdits = false
    }

    LaunchedEffect(hasPendingLocalEdits, title, genre, bpmText, mood, lyricsValue.text, notes, isTitleFocused, isImeVisible) {
        if (hasPendingLocalEdits && canWrite) {
            delay(400)
            flushSave(forceNormalizeEmptyTitle = !isTitleFocused && !isImeVisible)
        }
    }

    // Collaboration state
    val trackComments by remember(track.id, track.userId, folder?.id, collabViewModel) {
        collabViewModel?.observeCommentsForTrack(track, folder) ?: flowOf(emptyList())
    }.collectAsStateWithLifecycle(initialValue = emptyList())
    val trackSuggestions by remember(track.id, track.userId, folder?.id, collabViewModel) {
        collabViewModel?.observeSuggestionsForTrack(track, folder) ?: flowOf(emptyList())
    }.collectAsStateWithLifecycle(initialValue = emptyList())
    val trackActivities by remember(track.id, track.userId, folder?.id, collabViewModel) {
        collabViewModel?.observeActivityForTrack(track, folder) ?: flowOf(emptyList())
    }.collectAsStateWithLifecycle(initialValue = emptyList())
    val openSuggestionCount = remember(trackSuggestions) { trackSuggestions.count { it.isOpen() } }
    val trackPresence by remember(track.id, track.userId, folder?.id, collabViewModel) {
        collabViewModel?.observePresenceForTrack(track, folder) ?: flowOf(emptyList())
    }.collectAsStateWithLifecycle(initialValue = emptyList())
    val activePresenceCollabIds = remember(collabSnapshot.collabProjects, track.userId, track.id, track.folderId) {
        val candidates = listOfNotNull(
            trackCollabId(track.userId, track.id),
            track.folderId.takeIf { it.isNotBlank() }?.let { folderCollabId(track.userId, it) }
        )
        candidates.filter { cid ->
            collabSnapshot.collabProjects.any { it.id == cid && it.isActiveCollaboration() }
        }
    }
    LaunchedEffect(
        collabViewModel != null,
        activePresenceCollabIds,
        track.id,
        title,
        snapshot.settings.userId,
        snapshot.settings.displayName,
        snapshot.settings.username
    ) {
        if (collabViewModel != null && activePresenceCollabIds.isNotEmpty()) {
            while (true) {
                val displayTitle = title.trim().ifBlank { track.name }
                activePresenceCollabIds.forEach { cid ->
                    collabViewModel.publishPresence(
                        collabId = cid,
                        mySettings = snapshot.settings,
                        scopeType = CollabScopeType.TRACK,
                        trackId = track.id,
                        trackTitle = displayTitle
                    )
                }
                delay(20_000L)
            }
        }
    }
    DisposableEffect(collabViewModel != null, activePresenceCollabIds) {
        onDispose {
            if (collabViewModel != null) {
                activePresenceCollabIds.forEach { cid ->
                    collabViewModel.clearPresence(cid)
                }
            }
        }
    }

    val vaultItems by viewModel.vaultItems.collectAsStateWithLifecycle()
    val orderedSongSections = remember(lyricsValue.text) {
        LyricAnalyzer.resolveOrderedSections(lyricsValue.text)
    }
    val orderedSectionLabels = remember(orderedSongSections) {
        orderedSongSections
            .map { it.displayLabel.trim() }
            .filter { it.isNotEmpty() && !it.equals("Intro / Unlabeled", ignoreCase = true) }
            .distinctBy { it.lowercase() }
    }

    val activeCollab = remember(collabSnapshot, track, folder, myUid, socialSnapshot.profilesByUid) {
        collabSnapshot.primaryCollabForTrack(track, folder, myUid)
            ?: collabViewModel?.syntheticTrackCollab(track, socialSnapshot.profilesByUid[track.userId])
    }

    var showTeamSheetTab by remember { mutableStateOf<String?>(null) }
    var activeCommentTarget by remember { mutableStateOf<CommentTargetDraft?>(null) }
    var activeSuggestionTarget by remember { mutableStateOf<SuggestionTargetDraft?>(null) }
    var showSuggestionsSheet by remember { mutableStateOf(false) }
    var showActivitySheet by remember { mutableStateOf(false) }
    var showLyricVault by remember { mutableStateOf(false) }
    var showTopFeedbackMenu by remember { mutableStateOf(false) }
    var showSelectionFeedbackMenu by remember { mutableStateOf(false) }
    var pendingExportVersionEntry by remember { mutableStateOf<VersionHistoryEntry?>(null) }
    var showAddReferenceDialog by remember { mutableStateOf(false) }
    var localReferencesOverride by remember(track.id) { mutableStateOf<List<com.example.data.model.SongReference>?>(null) }
    LaunchedEffect(track.references) {
        localReferencesOverride = null
    }
    val activeReferences = localReferencesOverride ?: track.references
    var showPdfExportSheet by remember { mutableStateOf(false) }
    var posterLinesDraft by remember { mutableStateOf<List<String>?>(null) }
    var showShareMenu by remember { mutableStateOf(false) }

    var altLyricsDraft by remember(track.id) { mutableStateOf(track.altLyrics) }
    var showAltTakes by remember(track.id) { mutableStateOf(track.altLyrics.isNotBlank()) }
    var hasPendingAltEdits by remember(track.id) { mutableStateOf(false) }
    LaunchedEffect(track.altLyrics) {
        if (!hasPendingAltEdits && altLyricsDraft != track.altLyrics) {
            altLyricsDraft = track.altLyrics
        }
    }
    LaunchedEffect(hasPendingAltEdits, altLyricsDraft) {
        if (hasPendingAltEdits && canWrite) {
            delay(450)
            viewModel.saveTrackAltLyrics(track.userId, track.id, altLyricsDraft)
            hasPendingAltEdits = false
        }
    }

    var inspectedMember by remember { mutableStateOf<PublicProfile?>(null) }
    var messageTargetArtist by remember { mutableStateOf<PublicProfile?>(null) }
    var showVersionHistory by remember { mutableStateOf(false) }
    var sectionLineSelection by remember(track.id) { mutableStateOf<LineSelectionInfo?>(null) }
    var baselineSignature by remember(track.id) { mutableStateOf<StudioVersionSignature?>(null) }
    var autoSavedOnExit by remember(track.id) { mutableStateOf(false) }

    val normalizedBpmForSig = (bpmText.toLongOrNull()?.let { if (it in 20L..300L) it else 0L } ?: 0L).toString()
    val currentSignature = remember(title, genre, normalizedBpmForSig, mood, lyricsValue.text, notes, track.status, track.coverFileName) {
        StudioVersionSignature(
            title = title.trim().ifEmpty { "Untitled" },
            genre = genre,
            bpmText = normalizedBpmForSig,
            mood = mood,
            lyrics = lyricsValue.text,
            notes = notes,
            status = track.status,
            coverFileName = track.coverFileName
        )
    }

    LaunchedEffect(track.id, currentSignature, userEditedInSession) {
        if (baselineSignature == null || !userEditedInSession) {
            baselineSignature = currentSignature
        }
    }

    // Audio engines
    val metronome = remember(context) { MetronomeEngine(context) }
    val memoAudio = remember(context) { VoiceMemoAudioController(context) }
    val metPlaying by metronome.isPlaying.collectAsStateWithLifecycle()
    val recordingState by memoAudio.recordingState.collectAsStateWithLifecycle()
    val playbackState by memoAudio.playbackState.collectAsStateWithLifecycle()

    var beatFlash by remember { mutableStateOf(false) }
    LaunchedEffect(metronome) {
        metronome.beatPulse.collect {
            beatFlash = true
            delay(130)
            beatFlash = false
        }
    }

    LaunchedEffect(bpmText, metPlaying) {
        if (metPlaying) {
            val parsed = bpmText.toIntOrNull()?.coerceIn(20, 300) ?: 120
            metronome.setBpm(parsed)
        }
    }

    DisposableEffect(track.id) {
        onDispose {
            if (hasPendingLocalEdits && canWrite) {
                flushSave()
            }
            metronome.stop()
            memoAudio.release()
        }
    }

    // Permissions & dialogs
    var showStatusDialog by remember { mutableStateOf(false) }
    var showCoverDialog by remember { mutableStateOf(false) }
    var pendingCropUri by remember { mutableStateOf<Uri?>(null) }
    var pendingMemoDraft by remember { mutableStateOf<PendingVoiceMemoDraft?>(null) }
    var showSpotifyMemoImportDialog by remember { mutableStateOf(false) }
    var editingMemo by remember { mutableStateOf<VoiceMemoItem?>(null) }
    var audioEditingMemo by remember { mutableStateOf<VoiceMemoItem?>(null) }
    var audioEditingFile by remember { mutableStateOf<File?>(null) }
    var deletingMemo by remember { mutableStateOf<VoiceMemoItem?>(null) }
    LaunchedEffect(audioEditingMemo?.id) {
        audioEditingFile = audioEditingMemo?.let { viewModel.resolvePlayableMemoFile(it) }
    }
    var showMicDeniedNotice by remember { mutableStateOf(false) }
    var copyFeedback by remember { mutableStateOf(false) }
    var studioTab by remember(track.id) { mutableStateOf("lyrics") } // "lyrics" | "notes" | "tools"
    var lyricsViewMode by remember(track.id) { mutableStateOf("full") } // "full" | "sections"
    var showCustomStructureDialog by remember { mutableStateOf(false) }
    var showTagsAndMood by remember(track.id) { mutableStateOf(false) }

    val customStructures by viewModel.customStructures.collectAsStateWithLifecycle()
    val allStructures = remember(customStructures) {
        (DefaultLyricSections + customStructures).distinctBy { it.lowercase() }
    }

    val tapTimes = remember { mutableStateListOf<Long>() }

    fun startOrStopRecording() {
        if (!canWrite) return
        if (recordingState.isRecording) {
            val result = memoAudio.stopRecording()
            if (result != null) {
                pendingMemoDraft = PendingVoiceMemoDraft(
                    trackId = track.id,
                    folderId = track.folderId,
                    durationMs = result.durationMs,
                    audioFileName = result.audioFileName
                )
            }
        } else {
            val (fileName, file) = viewModel.createMemoOutputFile()
            val res = memoAudio.startRecording(scope, track.id, fileName, file)
            if (res.isFailure) {
                viewModel.showToast("Could not start microphone recording.")
            }
        }
    }

    var pendingExportMemo by remember { mutableStateOf<VoiceMemoItem?>(null) }

    val micPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) {
            startOrStopRecording()
        } else {
            showMicDeniedNotice = true
        }
    }

    val importMp3Launcher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null && canWrite) {
            viewModel.importMp3Audio(uri) { fileName, durationMs ->
                pendingMemoDraft = PendingVoiceMemoDraft(
                    trackId = track.id,
                    folderId = track.folderId,
                    durationMs = durationMs,
                    audioFileName = fileName
                )
            }
        }
    }

    val exportMp3Launcher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("audio/mpeg")
    ) { destUri ->
        val memo = pendingExportMemo
        pendingExportMemo = null
        if (destUri != null && memo != null) {
            viewModel.exportMemoAsMp3(memo, destUri)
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
                    viewModel.importJsonPayload(
                        rawJson = raw,
                        targetFolderId = track.folderId,
                        targetTrackId = track.id
                    )
                }
            }
        }
    }

    fun exitStudioWithAutoSave(targetFolderId: String? = null) {
        if (canEditMeta && title.trim().isEmpty()) {
            title = "Untitled"
            hasPendingLocalEdits = true
        }
        if (hasPendingLocalEdits && canWrite) {
            flushSave(forceNormalizeEmptyTitle = true)
        }
        val finalBpmText = (bpmText.toLongOrNull()?.let { if (it in 20L..300L) it else 0L } ?: 0L).toString()
        val finalSignature = StudioVersionSignature(
            title = title.trim().ifEmpty { "Untitled" },
            genre = genre,
            bpmText = finalBpmText,
            mood = mood,
            lyrics = lyricsValue.text,
            notes = notes,
            status = track.status,
            coverFileName = track.coverFileName
        )
        val changed = userEditedInSession && baselineSignature != null && baselineSignature != finalSignature
        if (canManageVersions && !autoSavedOnExit && changed) {
            autoSavedOnExit = true
            val parsedBpm = bpmText.toLongOrNull()?.let { if (it in 20L..300L) it else 0L } ?: 0L
            val snapshotTrack = track.copy(
                name = title.trim().ifEmpty { "Untitled" },
                genre = genre,
                bpm = parsedBpm,
                mood = mood,
                lyrics = lyricsValue.text,
                notes = notes
            )
            viewModel.saveTrackVersionSnapshot(
                ownerId = track.userId,
                track = snapshotTrack,
                mySettings = snapshot.settings,
                saveKind = "auto",
                silent = true
            )
        }
        if (targetFolderId != null) {
            onOpenFolderScreen(track.userId, targetFolderId)
        } else {
            onBackToFolder(track.folderId)
        }
    }

    BackHandler { exitStudioWithAutoSave(null) }
    ImeClosingBackHandler()

    inspectedMember?.let { rawArtist ->
        val artist = socialSnapshot.profilesByUid[rawArtist.userId] ?: rawArtist
        val actionBusy = socialViewModel?.actionBusy?.collectAsStateWithLifecycle()?.value ?: false
        ArtistProfileBottomSheet(
            artist = artist,
            myUid = myUid,
            socialSnapshot = socialSnapshot,
            socialViewModel = socialViewModel,
            collabSnapshot = collabSnapshot,
            showcaseReleases = showcaseReleases,
            showcaseViewModel = showcaseViewModel,
            mySettings = snapshot.settings,
            actionBusy = actionBusy,
            loadSpotlightTrack = { uid -> socialViewModel?.loadSpotlightTrack(uid) },
            loadSpotlightFolder = { uid -> socialViewModel?.loadSpotlightFolder(uid) },
            onOpenStudioTrack = onOpenStudioTrack,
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

    val parsedBpmNow = bpmText.toLongOrNull()?.let { if (it in 20L..300L) it else 0L } ?: 0L
    val liveTrackForTools = track.copy(
        name = title.trim().ifEmpty { "Untitled" },
        genre = genre,
        bpm = parsedBpmNow,
        mood = mood,
        lyrics = lyricsValue.text,
        notes = notes
    )

    if (showVersionHistory && canManageVersions) {
        VersionHistorySheet(
            targetTitle = title.ifBlank { track.name },
            scopeType = "track",
            versions = trackVersions,
            onCompareToLive = { entry ->
                LineDiffEngine.compareTrackSnapshotToLive(entry, liveTrackForTools)
            },
            onCompareSnapshots = { older, newer ->
                LineDiffEngine.compareTwoTrackSnapshots(older, newer)
            },
            onCreateManualSave = { label ->
                if (hasPendingLocalEdits && canWrite) flushSave()
                viewModel.saveTrackVersionSnapshot(
                    ownerId = track.userId,
                    track = liveTrackForTools,
                    mySettings = snapshot.settings,
                    label = label,
                    saveKind = "manual"
                )
                collabViewModel?.logActivity(
                    collab = activeCollab,
                    trackId = track.id,
                    actionType = "version_saved",
                    summary = "Saved track snapshot${if (label.isNotBlank()) " “$label”" else ""}",
                    detail = track.name,
                    mySettings = snapshot.settings,
                    myRole = myRole
                )
            },
            onRevert = { entry ->
                viewModel.revertToTrackVersion(
                    ownerId = track.userId,
                    currentTrack = liveTrackForTools,
                    entry = entry,
                    mySettings = snapshot.settings
                ) { ok ->
                    if (ok) {
                        hasPendingLocalEdits = false
                        title = entry.trackName.ifBlank { track.name }
                        genre = entry.trackGenre
                        bpmText = entry.trackBpm.takeIf { it > 0L }?.toString() ?: ""
                        mood = entry.trackMood
                        lyricsValue = TextFieldValue(entry.trackLyrics, TextRange(entry.trackLyrics.length))
                        notes = entry.trackNotes
                        lyricsUndoController.reset()
                        userEditedInSession = false
                        baselineSignature = null
                        showVersionHistory = false
                        collabViewModel?.logActivity(
                            collab = activeCollab,
                            trackId = track.id,
                            actionType = "version_reverted",
                            summary = "Reverted “${track.name}” to “${entry.summaryTitle()}”",
                            mySettings = snapshot.settings,
                            myRole = myRole
                        )
                    }
                }
            },
            onDelete = { entry ->
                viewModel.deleteVersionSnapshot(track.userId, entry)
            },
            onExportEntry = { entry ->
                pendingExportVersionEntry = entry
                val safe = ExportShareHelper.sanitizeFileName("${title.ifBlank { track.name }}_${entry.summaryTitle()}", "track_version")
                exportVersionJsonLauncher.launch("${safe}.azversion.json")
            },
            onImportBackupClick = {
                importBackupJsonLauncher.launch(arrayOf("application/json", "*/*"))
            },
            onDismiss = { showVersionHistory = false }
        )
    }

    if (showLyricVault && canWrite) {
        LyricVaultSheet(
            trackId = track.id,
            trackName = title.ifBlank { track.name },
            currentLyrics = lyricsValue.text,
            vaultItems = vaultItems,
            canInsertIntoSong = canWrite,
            onSaveIdea = { sectionLabel, text, tags, existingId ->
                viewModel.saveVaultItem(
                    trackId = track.id,
                    sectionLabel = sectionLabel,
                    text = text,
                    tags = tags,
                    existingId = existingId
                )
            },
            onDeleteIdea = { itemId ->
                viewModel.deleteVaultItem(itemId)
            },
            onInsertIdeaIntoSong = { sectionLabel, lineText ->
                if (canWrite && lineText.isNotBlank()) {
                    val cleanLine = lineText.trim()
                    val matched = orderedSongSections.firstOrNull {
                        it.displayLabel.equals(sectionLabel.trim(), ignoreCase = true)
                    }
                    val updatedText = if (matched != null && !sectionLabel.equals("General", ignoreCase = true)) {
                        val blocks = LyricAnalyzer.parseStructures(lyricsValue.text).toMutableList()
                        if (matched.blockIndex in blocks.indices) {
                            val currentBlock = blocks[matched.blockIndex]
                            val nextBody = if (currentBlock.body.isBlank()) cleanLine else "${currentBlock.body.trimEnd()}\n$cleanLine"
                            blocks[matched.blockIndex] = currentBlock.copy(body = nextBody)
                            LyricAnalyzer.serializeStructures(blocks)
                        } else {
                            if (lyricsValue.text.isBlank()) cleanLine else "${lyricsValue.text.trimEnd()}\n$cleanLine"
                        }
                    } else {
                        if (lyricsValue.text.isBlank()) cleanLine else "${lyricsValue.text.trimEnd()}\n$cleanLine"
                    }.take(30000)
                    val nextVal = TextFieldValue(updatedText, TextRange(updatedText.length))
                    lyricsUndoController.onUserEdit(lyricsValue, nextVal, forceCheckpoint = true)
                    lyricsValue = nextVal
                    hasPendingLocalEdits = true
                    userEditedInSession = true
                    val targetName = if (matched != null) matched.displayLabel else "end of song"
                    viewModel.showToast("Inserted idea into $targetName")
                }
            },
            onDismiss = { showLyricVault = false }
        )
    }

    audioEditingMemo?.takeIf { canWrite }?.let { targetMemo ->
        VoiceMemoEditorDialog(
            memo = targetMemo,
            sourceFile = audioEditingFile,
            availableSections = orderedSectionLabels,
            memoAudio = memoAudio,
            playbackState = playbackState,
            onCreateTempOutputFile = { viewModel.createMemoOutputFile() },
            onDiscardTempFile = { fileName -> viewModel.discardMemoTempFile(fileName) },
            onConfirmSave = { renderedFileName, renderedDurationMs, newTitle, newStructureLabel, overwriteExisting ->
                viewModel.saveEditedVoiceMemo(
                    ownerId = track.userId,
                    trackId = targetMemo.trackId.ifBlank { track.id },
                    folderId = targetMemo.folderId.ifBlank { track.folderId },
                    originalMemo = targetMemo,
                    renderedFileName = renderedFileName,
                    renderedDurationMs = renderedDurationMs,
                    newName = newTitle,
                    newStructureLabel = newStructureLabel,
                    overwriteExisting = overwriteExisting,
                    mySettings = snapshot.settings
                )
                audioEditingMemo = null
                audioEditingFile = null
            },
            onDismiss = {
                audioEditingMemo = null
                audioEditingFile = null
            }
        )
    }

    activeSuggestionTarget?.let { target ->
        val postingCollab = activeCollab
            ?: collabViewModel?.syntheticTrackCollab(track, socialSnapshot.profilesByUid[track.userId])
        if (collabViewModel != null && postingCollab != null && myRole.canUseSuggestions) {
            ProposeEditDialog(
                targetDraft = target,
                onSubmit = { proposedText, noteText, imageData ->
                    collabViewModel.addSuggestion(
                        collab = postingCollab,
                        targetType = target.targetType,
                        folderId = target.folderId,
                        trackId = target.trackId,
                        structureLabel = target.structureLabel,
                        structureIndex = target.structureIndex,
                        lineStart = target.lineStart,
                        lineEnd = target.lineEnd,
                        quotedText = target.originalText,
                        proposedText = proposedText,
                        note = noteText,
                        mySettings = snapshot.settings,
                        myRole = myRole,
                        imageData = imageData
                    )
                    activeSuggestionTarget = null
                },
                onDismiss = { activeSuggestionTarget = null }
            )
        }
    }

    if (showSuggestionsSheet && collabViewModel != null && myRole.canUseSuggestions) {
        val actionBusy by collabViewModel.actionBusy.collectAsStateWithLifecycle()
        CollabSuggestionsSheet(
            titleLabel = "Song: ${title.ifBlank { track.name }}",
            trackId = track.id,
            suggestions = trackSuggestions,
            myUid = myUid,
            myRole = myRole,
            socialSnapshot = socialSnapshot,
            busy = actionBusy,
            onProposeNew = if (myRole.canUseSuggestions) {
                {
                    showSuggestionsSheet = false
                    activeSuggestionTarget = SuggestionTargetDraft(
                        targetType = CommentTargetType.TRACK,
                        titleLabel = "Full Song: ${title.ifBlank { track.name }}",
                        folderId = track.folderId,
                        trackId = track.id,
                        originalText = lyricsValue.text
                    )
                }
            } else null,
            onAcceptSuggestion = { suggestion ->
                collabViewModel.acceptSuggestion(
                    suggestion = suggestion,
                    trackOwnerId = track.userId,
                    mySettings = snapshot.settings,
                    myRole = myRole,
                    onBeforeApply = {
                        viewModel.saveTrackVersionSnapshot(
                            ownerId = track.userId,
                            track = liveTrackForTools,
                            mySettings = snapshot.settings,
                            label = "Before @${suggestion.authorUsername.ifBlank { "collab" }}'s edit",
                            saveKind = "auto",
                            silent = true
                        )
                    },
                    onApplied = { patched ->
                        val next = TextFieldValue(patched, TextRange(patched.length))
                        lyricsUndoController.onUserEdit(lyricsValue, next, forceCheckpoint = true)
                        lyricsValue = next
                        hasPendingLocalEdits = false
                        userEditedInSession = true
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

    if (showActivitySheet && collabViewModel != null && canWrite) {
        CollabActivitySheet(
            titleLabel = title.ifBlank { track.name },
            activities = trackActivities,
            socialSnapshot = socialSnapshot,
            onInspectActor = { inspectedMember = it },
            onDismiss = { showActivitySheet = false }
        )
    }

    if (showPdfExportSheet && canWrite) {
        val ownerProfile = socialSnapshot.profilesByUid[track.userId]
        val ownerHandle = ownerProfile?.username?.takeIf { it.isNotBlank() }
            ?: snapshot.settings.username.takeIf { track.userId == myUid }
            ?: ""
        val primaryArgb = studioTheme.primaryColor.toArgb()
        val secondaryArgb = studioTheme.secondaryColor.toArgb()
        PdfPreviewSheet(
            title = "Export Lyric Sheet",
            subtitle = title.ifBlank { track.name },
            suggestedFileName = "${ExportShareHelper.sanitizeFileName(title, "Lyrics")}_Sheet.pdf",
            exportScope = PdfExportScope.TRACK,
            hasReferences = track.references.isNotEmpty(),
            onGeneratePdf = { exportOptions, outFile ->
                val coverBmp = viewModel.decodeCoverBitmapForExport(
                    track.coverFileName.ifBlank { folder?.coverFileName.orEmpty() },
                    track.coverData.ifBlank { folder?.coverData.orEmpty() }
                )
                PdfExportEngine.generateTrackPdf(
                    context = context,
                    track = liveTrackForTools,
                    folderName = folder?.name.orEmpty(),
                    options = exportOptions,
                    ownerHandle = ownerHandle,
                    coverBitmap = coverBmp,
                    accentPrimaryArgb = primaryArgb,
                    accentSecondaryArgb = secondaryArgb,
                    outFile = outFile
                )
            },
            onDismiss = { showPdfExportSheet = false }
        )
    }

    posterLinesDraft?.takeIf { canWrite }?.let { lines ->
        val ownerProfile = socialSnapshot.profilesByUid[track.userId]
        val artistHandle = ownerProfile?.username?.takeIf { it.isNotBlank() }
            ?: snapshot.settings.username
        LyricPosterCreatorDialog(
            lines = lines,
            trackTitle = title.ifBlank { track.name },
            artistHandle = artistHandle,
            folderName = folder?.name.orEmpty(),
            loadCoverBitmap = {
                viewModel.decodeCoverBitmapForExport(
                    track.coverFileName.ifBlank { folder?.coverFileName.orEmpty() },
                    track.coverData.ifBlank { folder?.coverData.orEmpty() }
                )
            },
            onDismiss = { posterLinesDraft = null }
        )
    }

    if (showTeamSheetTab != null && collabViewModel != null && activeCollab != null) {
        CollabTeamSheet(
            collab = activeCollab,
            myUid = myUid,
            mySettings = snapshot.settings,
            myRole = myRole,
            pendingInvites = collabSnapshot.pendingOutgoingInvitesFor(activeCollab.id),
            socialSnapshot = socialSnapshot,
            collabViewModel = collabViewModel,
            presenceItems = trackPresence,
            currentTrackId = track.id,
            initialTab = showTeamSheetTab ?: "team",
            onInspectMember = { inspectedMember = it },
            onLeftCollab = { onBackToFolder(track.folderId) },
            onDismiss = { showTeamSheetTab = null }
        )
    }

    activeCommentTarget?.let { target ->
        val postingCollab = activeCollab
            ?: collabViewModel?.syntheticTrackCollab(track, socialSnapshot.profilesByUid[track.userId])
        if (collabViewModel != null && postingCollab != null && myRole.canComment) {
            CollabCommentsSheet(
                targetDraft = target,
                comments = trackComments,
                myUid = myUid,
                myRole = myRole,
                socialSnapshot = socialSnapshot,
                allowedMemberUids = postingCollab.memberUids.toSet(),
                onPostComment = { text, imageData ->
                    collabViewModel.addComment(
                        collab = postingCollab,
                        targetType = target.targetType,
                        folderId = target.folderId,
                        trackId = target.trackId,
                        structureLabel = target.structureLabel,
                        structureIndex = target.structureIndex,
                        lineStart = target.lineStart,
                        lineEnd = target.lineEnd,
                        quotedText = target.quotedText,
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
                onDismiss = { activeCommentTarget = null }
            )
        }
    }

    if (showStatusDialog && canEditMeta) {
        StatusPickerDialog(
            currentStatus = track.trackStatus(),
            onSelect = { status ->
                viewModel.updateTrackStatus(track.id, status, ownerId = track.userId)
                userEditedInSession = true
                showStatusDialog = false
            },
            onDismiss = { showStatusDialog = false }
        )
    }

    if (showAddReferenceDialog && canWrite) {
        AddSpotifyReferenceDialog(
            existingReferences = activeReferences,
            onConfirmAddMultiple = { newRefs ->
                val updated = (activeReferences + newRefs)
                    .distinctBy { it.spotifyTrackId.ifBlank { it.id } }
                    .take(SongReference.MAX_SONG_REFERENCES)
                val addedCount = (updated.size - activeReferences.size).coerceAtLeast(newRefs.size)
                localReferencesOverride = updated
                fallbackTrack = fallbackTrack?.copy(references = updated)
                val toastMsg = if (addedCount == 1 && newRefs.size == 1) {
                    "Added reference: ${newRefs.first().title}"
                } else {
                    "Added $addedCount Spotify reference${if (addedCount == 1) "" else "s"}"
                }
                viewModel.saveTrackReferences(
                    ownerId = track.userId,
                    trackId = track.id,
                    references = updated,
                    toastText = toastMsg
                ) { ok ->
                    if (!ok) {
                        localReferencesOverride = null
                    }
                }
                showAddReferenceDialog = false
            },
            onDismiss = { showAddReferenceDialog = false }
        )
    }

    if (showCoverDialog && canEditMeta) {
        CoverArtDialog(
            isTrack = true,
            hasCustomCover = track.coverFileName.isNotBlank() || track.coverData.isNotBlank(),
            showMiniCoverToggle = folder != null,
            hideMiniCover = snapshot.settings.hideStudioMiniCover,
            onToggleHideMiniCover = { viewModel.setHideStudioMiniCover(it) },
            onUploadPickedUri = { uri ->
                showCoverDialog = false
                pendingCropUri = uri
            },
            onRemoveCover = {
                viewModel.updateTrackCover(track, "")
                userEditedInSession = true
                showCoverDialog = false
            },
            onDismiss = { showCoverDialog = false }
        )
    }

    pendingCropUri?.let { uri ->
        if (canEditMeta) {
            CropCoverDialog(
                imageUri = uri,
                onCropped = { bitmap ->
                    pendingCropUri = null
                    scope.launch {
                        val fileName = viewModel.saveCroppedCoverBitmap(bitmap)
                        viewModel.updateTrackCover(track, fileName)
                        userEditedInSession = true
                    }
                },
                onDismiss = { pendingCropUri = null }
            )
        }
    }

    pendingMemoDraft?.let { draft ->
        SaveOrEditVoiceMemoDialog(
            titleLabel = "Save voice memo",
            initialName = draft.suggestedName.ifBlank { "Memo ${memos.size + 1}" },
            initialStructureLabel = "",
            initialTrackId = draft.trackId,
            durationMs = draft.durationMs,
            previewFile = viewModel.getMemoFile(draft.audioFileName),
            memoAudio = memoAudio,
            playbackState = playbackState,
            availableTracks = listOf(track),
            onConfirm = { memoName, structureLabel, chosenTrackId ->
                viewModel.addTrackMemo(
                    ownerId = track.userId,
                    trackId = chosenTrackId.ifBlank { draft.trackId },
                    folderId = draft.folderId,
                    name = memoName,
                    structureLabel = structureLabel,
                    durationMs = draft.durationMs,
                    audioFileName = draft.audioFileName,
                    mySettings = snapshot.settings
                )
                pendingMemoDraft = null
            },
            onDismiss = {
                viewModel.discardMemoTempFile(draft.audioFileName)
                pendingMemoDraft = null
            }
        )
    }

    if (showSpotifyMemoImportDialog && canWrite) {
        ImportSpotifyMemoDialog(
            onDownloadAudioUrl = { url -> viewModel.importAudioUrlToMemo(url) },
            onImported = { fileName, durationMs, suggestedTitle, albumSummary ->
                showSpotifyMemoImportDialog = false
                if (albumSummary.isNotBlank()) {
                    viewModel.showToast(albumSummary)
                }
                pendingMemoDraft = PendingVoiceMemoDraft(
                    trackId = track.id,
                    folderId = track.folderId,
                    durationMs = durationMs,
                    audioFileName = fileName,
                    suggestedName = suggestedTitle
                )
            },
            onDismiss = { showSpotifyMemoImportDialog = false }
        )
    }

    editingMemo?.let { memo ->
        SaveOrEditVoiceMemoDialog(
            titleLabel = "Edit voice memo",
            initialName = memo.name,
            initialStructureLabel = memo.structureLabel,
            initialTrackId = memo.trackId,
            durationMs = memo.durationMs,
            previewFile = viewModel.getMemoFile(memo.audioFileName),
            memoAudio = memoAudio,
            playbackState = playbackState,
            availableTracks = listOf(track),
            onConfirm = { newName, newStructure, _ ->
                viewModel.updateTrackMemo(
                    ownerId = track.userId,
                    trackId = memo.trackId.ifBlank { track.id },
                    memo = memo,
                    newName = newName,
                    newStructureLabel = newStructure
                )
                editingMemo = null
            },
            onDismiss = { editingMemo = null }
        )
    }

    deletingMemo?.let { memo ->
        ConfirmDeleteDialog(
            title = "Delete memo?",
            message = "This recording will be deleted.",
            onConfirm = {
                if (playbackState.playingMemoId == memo.id) memoAudio.stopPlayback()
                viewModel.deleteTrackMemo(
                    ownerId = track.userId,
                    trackId = memo.trackId.ifBlank { track.id },
                    memo = memo
                )
                deletingMemo = null
            },
            onDismiss = { deletingMemo = null }
        )
    }

    if (showMicDeniedNotice) {
        val micImeGuard = rememberWindowImeGuard()
        AlertDialog(
            onDismissRequest = { showMicDeniedNotice = false },
            properties = DialogProperties(dismissOnBackPress = !micImeGuard.shouldBlockBackDismiss),
            shape = RoundedCornerShape(26.dp),
            containerColor = studioTheme.cardColor,
            title = {
                WindowImeGuardEffect(micImeGuard)
                Text("Microphone unavailable", style = MaterialTheme.typography.titleLarge)
            },
            text = { Text(stringResource(R.string.mic_permission_rationale)) },
            confirmButton = {
                TextButton(onClick = { showMicDeniedNotice = false }) {
                    Text("OK")
                }
            }
        )
    }

    if (showCustomStructureDialog && canWrite) {
        CustomStructureDialog(
            customStructures = customStructures,
            onAddCustom = { kind -> viewModel.addCustomStructure(kind) },
            onRemoveCustom = { kind -> viewModel.removeCustomStructure(kind) },
            onDismiss = { showCustomStructureDialog = false }
        )
    }

    val effectiveCover = if (isOwnTrack) {
        viewModel.getCoverFile(track.coverFileName)
            ?: if (track.coverFileName.isBlank() && track.coverData.isBlank()) {
                folder?.let { viewModel.getCoverFile(it.coverFileName) }
            } else null
    } else null
    val effectiveCoverData = track.coverData.ifBlank {
        if (track.coverFileName.isBlank()) folder?.coverData.orEmpty() else ""
    }
    val genreSuggestions = remember(snapshot.folders, snapshot.tracks) {
        snapshot.allKnownGenres(PresetGenres)
    }
    val rhymeZoneVersion by LyricAnalyzer.rhymeZoneVersion.collectAsStateWithLifecycle()
    LaunchedEffect(lyricsValue.text) {
        delay(350)
        RhymeService.syncLyricsWithRhymeZone(lyricsValue.text)
    }
    val lyricStats = remember(lyricsValue.text, lyricsValue.selection.start, rhymeZoneVersion) {
        LyricAnalyzer.analyze(lyricsValue.text, lyricsValue.selection.start)
    }
    val fullLineSelection = remember(lyricsValue.text, lyricsValue.selection, lyricsViewMode) {
        if (lyricsViewMode == "full") {
            CollabSelectionHelper.extractLineSelection(
                fullText = lyricsValue.text,
                selectionStart = lyricsValue.selection.start,
                selectionEnd = lyricsValue.selection.end
            )
        } else null
    }
    val activeLineSelection = if (lyricsViewMode == "full") fullLineSelection else sectionLineSelection

    val structureCommentCounts = remember(trackComments) {
        trackComments
            .filter { it.targetType == CommentTargetType.STRUCTURE && it.structureIndex >= 0L }
            .groupingBy { it.structureIndex.toInt() }
            .eachCount()
    }
    val structureSuggestionCounts = remember(trackSuggestions) {
        trackSuggestions
            .filter { it.isOpen() && it.targetType == CommentTargetType.STRUCTURE && it.structureIndex >= 0L }
            .groupingBy { it.structureIndex.toInt() }
            .eachCount()
    }
    val contributorOptions = remember(activeCollab, socialSnapshot.profilesByUid, snapshot.settings) {
        buildList {
            add(snapshot.settings.effectiveTitle())
            activeCollab?.memberUids.orEmpty().forEach { uid ->
                socialSnapshot.profilesByUid[uid]?.let { p ->
                    add(if (p.username.isNotBlank()) "@${p.username}" else p.effectiveTitle())
                }
            }
        }.filter { it.isNotBlank() }.distinct()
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
                .verticalScroll(scrollState)
                .padding(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 72.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // Organized Top Bar: Back pill + Status + (optional Comments if collab) + Studio Tools Menu + Settings
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Surface(
                    onClick = { exitStudioWithAutoSave(null) },
                    shape = RoundedCornerShape(999.dp),
                    color = studioTheme.cardColor,
                    border = BorderStroke(1.dp, studioTheme.softCardBorder),
                    modifier = Modifier
                        .weight(1f, fill = false)
                        .minimumInteractiveComponentSize()
                        .testTag("back_to_folder_button")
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
                            text = folder?.name ?: "Back",
                            style = MaterialTheme.typography.labelLarge,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }

                Spacer(modifier = Modifier.width(8.dp))

                Row(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    StatusPill(
                        status = track.trackStatus(),
                        onClick = { if (canEditMeta) showStatusDialog = true }
                    )
                    if (collabViewModel != null && canFeedback && (activeCollab?.isActiveCollaboration() == true || trackComments.isNotEmpty() || openSuggestionCount > 0 || myRole == CollabRole.COMMENTER)) {
                        val combinedFeedbackCount = trackComments.size +
                            if (myRole.canUseSuggestions) openSuggestionCount else 0
                        Box {
                            BubblyIconButton(
                                icon = Icons.Rounded.ChatBubbleOutline,
                                contentDescription = "Comments and suggestions on song",
                                onClick = {
                                    if (myRole.canUseSuggestions) {
                                        showTopFeedbackMenu = true
                                    } else if (myRole.canComment) {
                                        activeCommentTarget = CommentTargetDraft(
                                            targetType = CommentTargetType.TRACK,
                                            titleLabel = "Song: ${track.name}",
                                            folderId = track.folderId,
                                            trackId = track.id
                                        )
                                    }
                                },
                                badgeCount = combinedFeedbackCount,
                                highlighted = combinedFeedbackCount > 0,
                                testTagName = "song_comment_button"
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
                                                if (trackComments.isNotEmpty()) "Song Comments (${trackComments.size})"
                                                else "Song Comments"
                                            )
                                        },
                                        onClick = {
                                            showTopFeedbackMenu = false
                                            activeCommentTarget = CommentTargetDraft(
                                                targetType = CommentTargetType.TRACK,
                                                titleLabel = "Song: ${track.name}",
                                                folderId = track.folderId,
                                                trackId = track.id
                                            )
                                        }
                                    )
                                }
                                if (myRole.canUseSuggestions) {
                                    DropdownMenuItem(
                                        leadingIcon = { Icon(Icons.Rounded.RateReview, contentDescription = null) },
                                        text = {
                                            Text(
                                                if (openSuggestionCount > 0) "Edit Suggestions ($openSuggestionCount)"
                                                else "Edit Suggestions"
                                            )
                                        },
                                        onClick = {
                                            showTopFeedbackMenu = false
                                            showSuggestionsSheet = true
                                        }
                                    )
                                    DropdownMenuItem(
                                        leadingIcon = { Icon(Icons.Rounded.Edit, contentDescription = null) },
                                        text = { Text("Propose Song Edit") },
                                        onClick = {
                                            showTopFeedbackMenu = false
                                            activeSuggestionTarget = SuggestionTargetDraft(
                                                targetType = CommentTargetType.TRACK,
                                                titleLabel = "Full Song: ${title.ifBlank { track.name }}",
                                                folderId = track.folderId,
                                                trackId = track.id,
                                                originalText = lyricsValue.text
                                            )
                                        }
                                    )
                                }
                            }
                        }
                    }
                    if (canWrite || collabViewModel != null) {
                    Box {
                        val actionMenuBadge = 0
                        BubblyIconButton(
                            icon = Icons.Rounded.MoreVert,
                            contentDescription = "Studio actions, team, versions, and export",
                            onClick = { showShareMenu = true },
                            badgeCount = actionMenuBadge,
                            highlighted = false,
                            testTagName = "studio_share_song_button"
                        )
                        DropdownMenu(
                            expanded = showShareMenu,
                            onDismissRequest = { showShareMenu = false }
                        ) {
                            if (collabViewModel != null) {
                                val teamCount = (activeCollab?.memberUids?.distinct()?.size ?: 1).let {
                                    if (it > 1) it else 0
                                }
                                DropdownMenuItem(
                                    leadingIcon = { Icon(Icons.Rounded.Group, contentDescription = null) },
                                    text = { Text(if (teamCount > 1) "Team & Chat ($teamCount)" else "Invite & Collaborators") },
                                    onClick = {
                                        showShareMenu = false
                                        showTeamSheetTab = if (myRole.canManageTeam && teamCount == 0) "manage" else "team"
                                    }
                                )
                                if (myRole.canComment) {
                                    DropdownMenuItem(
                                        leadingIcon = { Icon(Icons.Rounded.ChatBubbleOutline, contentDescription = null) },
                                        text = {
                                            Text(
                                                if (trackComments.isNotEmpty()) "Song Comments (${trackComments.size})"
                                                else "Song Comments"
                                            )
                                        },
                                        onClick = {
                                            showShareMenu = false
                                            activeCommentTarget = CommentTargetDraft(
                                                targetType = CommentTargetType.TRACK,
                                                titleLabel = "Song: ${track.name}",
                                                folderId = track.folderId,
                                                trackId = track.id
                                            )
                                        }
                                    )
                                }
                                if (myRole.canUseSuggestions) {
                                    DropdownMenuItem(
                                        leadingIcon = { Icon(Icons.Rounded.RateReview, contentDescription = null) },
                                        text = {
                                            Text(
                                                if (openSuggestionCount > 0) "Edit Suggestions ($openSuggestionCount)"
                                                else "Edit Suggestions"
                                            )
                                        },
                                        onClick = {
                                            showShareMenu = false
                                            showSuggestionsSheet = true
                                        }
                                    )
                                    DropdownMenuItem(
                                        leadingIcon = { Icon(Icons.Rounded.Edit, contentDescription = null) },
                                        text = { Text("Propose Song Edit") },
                                        onClick = {
                                            showShareMenu = false
                                            activeSuggestionTarget = SuggestionTargetDraft(
                                                targetType = CommentTargetType.TRACK,
                                                titleLabel = "Full Song: ${title.ifBlank { track.name }}",
                                                folderId = track.folderId,
                                                trackId = track.id,
                                                originalText = lyricsValue.text
                                            )
                                        }
                                    )
                                }
                                if (canWrite) {
                                    DropdownMenuItem(
                                        leadingIcon = { Icon(Icons.Rounded.Timeline, contentDescription = null) },
                                        text = { Text("Activity Feed") },
                                        onClick = {
                                            showShareMenu = false
                                            showActivitySheet = true
                                        }
                                    )
                                    HorizontalDivider()
                                }
                            }
                            if (canWrite) {
                                DropdownMenuItem(
                                    leadingIcon = { Icon(Icons.Rounded.BookmarkBorder, contentDescription = null) },
                                    text = {
                                        Text(
                                            if (vaultItems.isNotEmpty()) "Lyric Idea Vault (${vaultItems.size})"
                                            else "Lyric Idea Vault"
                                        )
                                    },
                                    onClick = {
                                        showShareMenu = false
                                        showLyricVault = true
                                    },
                                    modifier = Modifier.testTag("studio_menu_lyric_vault")
                                )
                                if (canManageVersions) {
                                    DropdownMenuItem(
                                        leadingIcon = { Icon(Icons.Rounded.History, contentDescription = null) },
                                        text = { Text("Version History") },
                                        onClick = {
                                            showShareMenu = false
                                            showVersionHistory = true
                                        }
                                    )
                                }
                                DropdownMenuItem(
                                    leadingIcon = { Icon(Icons.Rounded.UploadFile, contentDescription = null) },
                                    text = { Text("Import Backup (.json)") },
                                    onClick = {
                                        showShareMenu = false
                                        importBackupJsonLauncher.launch(arrayOf("application/json", "*/*"))
                                    },
                                    modifier = Modifier.testTag("studio_menu_import_backup")
                                )
                                DropdownMenuItem(
                                    leadingIcon = { Icon(Icons.Rounded.PictureAsPdf, contentDescription = null) },
                                    text = { Text("Export Lyric Sheet (PDF)") },
                                    onClick = {
                                        showShareMenu = false
                                        showPdfExportSheet = true
                                    }
                                )
                                DropdownMenuItem(
                                    leadingIcon = { Icon(Icons.Rounded.Image, contentDescription = null) },
                                    text = { Text("Create Lyric Card") },
                                    onClick = {
                                        showShareMenu = false
                                        val candidate = lyricsValue.text.lines()
                                            .map { it.trim() }
                                            .filter { it.isNotEmpty() && !(it.startsWith("[") && it.endsWith("]")) }
                                            .take(4)
                                        if (candidate.isEmpty()) {
                                            viewModel.showToast("Write some lyrics first to create a Lyric Card.")
                                        } else {
                                            posterLinesDraft = candidate
                                        }
                                    }
                                )
                                HorizontalDivider()
                                DropdownMenuItem(
                                    leadingIcon = { Icon(Icons.Rounded.Share, contentDescription = null) },
                                    text = { Text("Share Plain Text") },
                                    onClick = {
                                        showShareMenu = false
                                        val shareText = buildString {
                                            appendLine(title.ifBlank { "Untitled" })
                                            val meta = buildList {
                                                bpmText.toIntOrNull()?.takeIf { it > 0 }?.let { add("$it BPM") }
                                                if (genre.isNotBlank()) add(genre)
                                                if (mood.isNotBlank()) add(mood)
                                            }.joinToString(" · ")
                                            if (meta.isNotBlank()) appendLine(meta)
                                            if (lyricsValue.text.isNotBlank()) {
                                                appendLine()
                                                appendLine(lyricsValue.text)
                                            }
                                            if (notes.isNotBlank()) {
                                                appendLine()
                                                appendLine("Notes: $notes")
                                            }
                                        }.trim()
                                        val sendIntent = Intent(Intent.ACTION_SEND).apply {
                                            type = "text/plain"
                                            putExtra(Intent.EXTRA_SUBJECT, title.ifBlank { "Song Lyrics" })
                                            putExtra(Intent.EXTRA_TEXT, shareText)
                                        }
                                        context.startActivity(Intent.createChooser(sendIntent, "Share song sheet"))
                                    }
                                )
                            }
                        }
                    }
                    }
                    BubblyIconButton(
                        icon = Icons.Rounded.Settings,
                        contentDescription = stringResource(R.string.settings_title),
                        onClick = onOpenSettings
                    )
                }
            }

            if (activeCollab != null && activeCollab.isActiveCollaboration()) {
                CollabTeamBannerStrip(
                    collab = activeCollab,
                    myUid = myUid,
                    myRole = myRole,
                    socialSnapshot = socialSnapshot,
                    presenceItems = trackPresence,
                    currentTrackId = track.id,
                    onOpenTeam = { showTeamSheetTab = "team" },
                    onOpenChat = { showTeamSheetTab = "chat" }
                )
            }

            if (!isOwnTrack) {
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = myRole.badgeColor.copy(alpha = 0.12f),
                    border = BorderStroke(1.dp, myRole.badgeColor.copy(alpha = 0.4f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 9.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        CollabRolePill(role = myRole)
                        Text(
                            text = when (myRole) {
                                CollabRole.VIEWER -> "Viewer mode: Read-only lyrics and Team Chat only."
                                CollabRole.COMMENTER -> "Commenter mode: Read-only lyrics with Comments, Edit Suggestions, and Team Chat only."
                                CollabRole.WRITER -> "You can write lyrics & notes and comment. Cover, title, genre & tempo are locked."
                                else -> "Full admin collaboration & Version History access enabled."
                            },
                            style = MaterialTheme.typography.bodySmall,
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
            }

            // 1. Track Overview Card (Cover + Title + BPM + Collapsible Genres & Mood)
            Surface(
                shape = RoundedCornerShape(24.dp),
                color = studioTheme.cardColor,
                border = BorderStroke(1.dp, studioTheme.softCardBorder),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(14.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        val parentCoverFile = if (isOwnTrack && folder != null) {
                            viewModel.getCoverFile(folder.coverFileName)
                        } else null
                        val parentCoverData = folder?.coverData.orEmpty()
                        Box(modifier = Modifier.size(72.dp)) {
                            CoverArtBox(
                                coverFile = effectiveCover,
                                coverData = effectiveCoverData,
                                size = 68.dp,
                                cornerRadius = 3.5.dp,
                                onClick = { if (canEditMeta) showCoverDialog = true },
                                modifier = Modifier.align(Alignment.TopStart)
                            )
                            if (folder != null && !snapshot.settings.hideStudioMiniCover) {
                                Surface(
                                    onClick = { exitStudioWithAutoSave(folder.id) },
                                    shape = RoundedCornerShape(4.dp),
                                    color = studioTheme.cardColor,
                                    border = BorderStroke(1.5.dp, studioTheme.cardColor),
                                    modifier = Modifier
                                        .size(26.dp)
                                        .align(Alignment.BottomEnd)
                                        .testTag("studio_parent_folder_badge")
                                ) {
                                    CoverArtBox(
                                        coverFile = parentCoverFile,
                                        coverData = parentCoverData,
                                        size = 26.dp,
                                        cornerRadius = 3.5.dp
                                    )
                                }
                            }
                        }
                        OutlinedTextField(
                            value = title,
                            onValueChange = {
                                if (canEditMeta && it.length <= 80) {
                                    title = it
                                    hasPendingLocalEdits = true
                                    userEditedInSession = true
                                }
                            },
                            readOnly = !canEditMeta,
                            placeholder = { Text("Track title") },
                            singleLine = true,
                            shape = RoundedCornerShape(18.dp),
                            textStyle = MaterialTheme.typography.headlineMedium,
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedContainerColor = studioTheme.softTintColor.copy(alpha = 0.25f),
                                unfocusedContainerColor = studioTheme.softTintColor.copy(alpha = 0.16f),
                                focusedBorderColor = studioTheme.primaryColor,
                                unfocusedBorderColor = studioTheme.softCardBorder
                            ),
                            modifier = Modifier
                                .weight(1f)
                                .onFocusChanged { focusState ->
                                    isTitleFocused = focusState.isFocused
                                }
                                .testTag("studio_title_input")
                        )
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        OutlinedTextField(
                            value = bpmText,
                            onValueChange = { raw ->
                                if (canEditMeta && raw.all { it.isDigit() } && raw.length <= 3) {
                                    bpmText = raw
                                    hasPendingLocalEdits = true
                                    userEditedInSession = true
                                }
                            },
                            readOnly = !canEditMeta,
                            label = { Text("BPM") },
                            placeholder = { Text("120") },
                            singleLine = true,
                            shape = RoundedCornerShape(16.dp),
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedContainerColor = studioTheme.softTintColor.copy(alpha = 0.25f),
                                unfocusedContainerColor = studioTheme.softTintColor.copy(alpha = 0.16f),
                                focusedBorderColor = studioTheme.primaryColor,
                                unfocusedBorderColor = studioTheme.softCardBorder
                            ),
                            modifier = Modifier
                                .width(104.dp)
                                .testTag("studio_bpm_input")
                        )

                        val tagsSummary = buildString {
                            val genresList = genre.split(",").map { it.trim() }.filter { it.isNotEmpty() }
                            if (genresList.isNotEmpty()) {
                                append(genresList.take(2).joinToString(" · "))
                                if (genresList.size > 2) append(" +${genresList.size - 2}")
                            }
                            if (mood.isNotBlank()) {
                                if (isNotEmpty()) append(" • ")
                                append(mood.trim())
                            }
                            if (isEmpty()) append("Add genres & mood")
                        }

                        Surface(
                            onClick = { showTagsAndMood = !showTagsAndMood },
                            shape = RoundedCornerShape(16.dp),
                            color = if (showTagsAndMood) studioTheme.softTintColor else studioTheme.softTintColor.copy(alpha = 0.45f),
                            border = BorderStroke(
                                1.dp,
                                if (showTagsAndMood) studioTheme.primaryColor.copy(alpha = 0.55f) else studioTheme.softCardBorder
                            ),
                            modifier = Modifier
                                .weight(1f)
                                .minimumInteractiveComponentSize()
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 12.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                AccentGradientIcon(
                                    imageVector = Icons.Rounded.MusicNote,
                                    contentDescription = null,
                                    modifier = Modifier.size(18.dp)
                                )
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = "Tags & Mood",
                                        style = MaterialTheme.typography.labelMedium,
                                        fontWeight = FontWeight.SemiBold,
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                    Text(
                                        text = tagsSummary,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = studioTheme.mutedColor,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                                Icon(
                                    imageVector = if (showTagsAndMood) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore,
                                    contentDescription = if (showTagsAndMood) "Collapse tags and mood" else "Expand tags and mood",
                                    tint = studioTheme.mutedColor
                                )
                            }
                        }
                    }

                    if (showTagsAndMood) {
                        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            GenreTagEditor(
                                genreCsv = genre,
                                suggestions = genreSuggestions,
                                readOnly = !canEditMeta,
                                onGenreChange = {
                                    if (canEditMeta) {
                                        genre = it.take(200)
                                        hasPendingLocalEdits = true
                                        userEditedInSession = true
                                    }
                                }
                            )
                            OutlinedTextField(
                                value = mood,
                                onValueChange = {
                                    if (canEditMeta && it.length <= 120) {
                                        mood = it
                                        hasPendingLocalEdits = true
                                        userEditedInSession = true
                                    }
                                },
                                readOnly = !canEditMeta,
                                label = { Text("Mood or vibe") },
                                placeholder = { Text("Dreamy, midnight, anthemic") },
                                singleLine = true,
                                shape = RoundedCornerShape(16.dp),
                                colors = OutlinedTextFieldDefaults.colors(
                                    focusedContainerColor = studioTheme.softTintColor.copy(alpha = 0.25f),
                                    unfocusedContainerColor = studioTheme.softTintColor.copy(alpha = 0.16f),
                                    focusedBorderColor = studioTheme.primaryColor,
                                    unfocusedBorderColor = studioTheme.softCardBorder
                                ),
                                modifier = Modifier.fillMaxWidth()
                            )
                        }
                    }
                }
            }

            LaunchedEffect(canWrite) {
                if (!canWrite && studioTab != "lyrics") {
                    studioTab = "lyrics"
                }
            }

            if (canWrite) {
                SongReferencesStudioCard(
                    references = activeReferences,
                    canEdit = true,
                    onAddClick = { showAddReferenceDialog = true },
                    onRemoveReference = { ref ->
                        val updated = activeReferences.filterNot { it.id == ref.id }
                        localReferencesOverride = updated
                        fallbackTrack = fallbackTrack?.copy(references = updated)
                        viewModel.saveTrackReferences(
                            ownerId = track.userId,
                            trackId = track.id,
                            references = updated,
                            toastText = "Reference removed"
                        ) { ok ->
                            if (!ok) {
                                localReferencesOverride = null
                            }
                        }
                    }
                )

                SegmentedRow(
                    options = listOf(
                        "lyrics" to "Lyrics",
                        "notes" to "Notes",
                        "tools" to "Tools"
                    ),
                    selectedKey = studioTab,
                    onSelect = { studioTab = it },
                    modifier = Modifier.testTag("studio_section_tabs")
                )
            }

            if (studioTab == "lyrics" || !canWrite) {
            // 2. Metronome Card (writers, admins, and host only)
            if (canWrite) {
            Surface(
                shape = RoundedCornerShape(24.dp),
                color = studioTheme.cardColor,
                border = BorderStroke(1.dp, studioTheme.softCardBorder),
                modifier = Modifier.fillMaxWidth()
            ) {
                val displayBpm = bpmText.toIntOrNull()?.takeIf { it in 20..300 } ?: 120
                Column(
                    modifier = Modifier.padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        AccentGradientIcon(
                            imageVector = Icons.Rounded.GraphicEq,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                        Text(
                            text = "Metronome",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.SemiBold,
                            modifier = Modifier.weight(1f)
                        )
                        Surface(
                            shape = RoundedCornerShape(999.dp),
                            color = studioTheme.softTintColor
                        ) {
                            AccentGradientText(
                                text = "$displayBpm BPM",
                                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                            )
                        }
                        Box(
                            modifier = Modifier
                                .padding(start = 2.dp, end = 4.dp)
                                .size(12.dp)
                                .clip(CircleShape)
                                .background(
                                    if (beatFlash) studioTheme.accentBrush
                                    else SolidColor(studioTheme.borderColor)
                                )
                        )
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        AccentFilledButton(
                            onClick = {
                                if (metPlaying) {
                                    metronome.stop()
                                } else {
                                    val currentBpm = bpmText.toIntOrNull()?.takeIf { it in 20..300 } ?: 120
                                    if (canEditMeta && bpmText.toIntOrNull() !in 20..300) {
                                        bpmText = currentBpm.toString()
                                        hasPendingLocalEdits = true
                                        userEditedInSession = true
                                    }
                                    metronome.start(scope, currentBpm)
                                }
                            },
                            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 10.dp),
                            modifier = Modifier
                                .weight(1f)
                                .testTag("metronome_toggle_button")
                        ) {
                            Icon(
                                imageVector = if (metPlaying) Icons.Rounded.Stop else Icons.Rounded.PlayArrow,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(4.dp))
                            Text(
                                text = if (metPlaying) stringResource(R.string.metronome_stop)
                                else stringResource(R.string.metronome_start),
                                maxLines = 1
                            )
                        }

                        if (canEditMeta) {
                            OutlinedButton(
                                onClick = {
                                    val now = System.currentTimeMillis()
                                    if (tapTimes.isNotEmpty() && now - tapTimes.last() > 2000L) {
                                        tapTimes.clear()
                                    }
                                    tapTimes.add(now)
                                    if (tapTimes.size > 6) tapTimes.removeAt(0)
                                    if (tapTimes.size > 1) {
                                        val avgMs = (tapTimes.last() - tapTimes.first()).toDouble() / (tapTimes.size - 1)
                                        if (avgMs > 0) {
                                            val bpm = (60000.0 / avgMs).toInt().coerceIn(20, 300)
                                            bpmText = bpm.toString()
                                            hasPendingLocalEdits = true
                                            userEditedInSession = true
                                        }
                                    }
                                },
                                shape = RoundedCornerShape(999.dp),
                                border = BorderStroke(1.dp, studioTheme.softCardBorder),
                                contentPadding = PaddingValues(horizontal = 14.dp, vertical = 10.dp),
                                modifier = Modifier.weight(1f)
                            ) {
                                Text(stringResource(R.string.tap_tempo), maxLines = 1)
                            }
                        }
                    }

                    if (canEditMeta) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            listOf(-5, -1, 1, 5).forEach { delta ->
                                OutlinedButton(
                                    onClick = {
                                        val base = bpmText.toIntOrNull() ?: 120
                                        val next = (base + delta).coerceIn(20, 300)
                                        bpmText = next.toString()
                                        hasPendingLocalEdits = true
                                        userEditedInSession = true
                                    },
                                    shape = RoundedCornerShape(999.dp),
                                    border = BorderStroke(1.dp, studioTheme.softCardBorder),
                                    contentPadding = PaddingValues(vertical = 8.dp),
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Text(if (delta > 0) "+$delta" else "−${-delta}")
                                }
                            }
                        }
                    }
                }
            }
            }

            // 3. Lyrics Workspace Card
            Surface(
                shape = RoundedCornerShape(24.dp),
                color = studioTheme.cardColor,
                border = BorderStroke(1.dp, studioTheme.softCardBorder),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        AccentGradientIcon(
                            imageVector = Icons.Rounded.EditNote,
                            contentDescription = null,
                            modifier = Modifier.size(20.dp)
                        )
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Lyrics",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 1
                            )
                            Text(
                                text = "${lyricStats.wordCount} words · ${lyricStats.lyricLineCount} lines",
                                style = MaterialTheme.typography.labelSmall,
                                color = studioTheme.mutedColor,
                                maxLines = 1
                            )
                        }
                        if (canWrite) {
                        Surface(
                            onClick = { showLyricVault = true },
                            shape = RoundedCornerShape(999.dp),
                            color = if (vaultItems.isNotEmpty()) studioTheme.softTintColor else studioTheme.bgColor,
                            border = BorderStroke(
                                1.dp,
                                if (vaultItems.isNotEmpty()) studioTheme.primaryColor.copy(alpha = 0.45f) else studioTheme.softCardBorder
                            ),
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .testTag("open_lyric_vault_chip")
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.BookmarkBorder,
                                    contentDescription = null,
                                    tint = if (vaultItems.isNotEmpty()) studioTheme.primaryColor else studioTheme.mutedColor,
                                    modifier = Modifier.size(14.dp)
                                )
                                Text(
                                    text = if (vaultItems.isEmpty()) "Vault" else "Vault (${vaultItems.size})",
                                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                                    color = if (vaultItems.isNotEmpty()) studioTheme.primaryColor else studioTheme.mutedColor,
                                    maxLines = 1
                                )
                            }
                        }
                        Surface(
                            onClick = { showAltTakes = !showAltTakes },
                            shape = RoundedCornerShape(999.dp),
                            color = if (showAltTakes) studioTheme.softTintColor else studioTheme.bgColor,
                            border = BorderStroke(
                                1.dp,
                                if (showAltTakes) studioTheme.primaryColor.copy(alpha = 0.55f) else studioTheme.softCardBorder
                            ),
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .testTag("toggle_alt_takes_chip")
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.SwapHoriz,
                                    contentDescription = null,
                                    tint = if (showAltTakes) studioTheme.primaryColor else studioTheme.mutedColor,
                                    modifier = Modifier.size(14.dp)
                                )
                                Text(
                                    text = if (altLyricsDraft.isBlank()) "Alt Takes"
                                    else "Alt (${altLyricsDraft.lines().count { it.isNotBlank() }})",
                                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                                    color = if (showAltTakes) studioTheme.primaryColor else studioTheme.mutedColor,
                                    maxLines = 1
                                )
                            }
                        }
                        }
                    }

                    SegmentedRow(
                        options = listOf("full" to "Full Lyrics", "sections" to "By Structure"),
                        selectedKey = lyricsViewMode,
                        onSelect = {
                            lyricsViewMode = it
                            sectionLineSelection = null
                        }
                    )

                    if (canWrite) {
                        StructureOptionsBar(
                            allStructures = allStructures,
                            onSelectStructure = { section ->
                                if (lyricsViewMode == "sections") {
                                    val blocks = LyricAnalyzer.parseStructures(lyricsValue.text).toMutableList()
                                    blocks.add(
                                        LyricStructureBlock(
                                            id = "sec_${blocks.size}",
                                            label = section,
                                            body = ""
                                        )
                                    )
                                    val renumbered = LyricAnalyzer.renumberDuplicateStructureLabels(blocks)
                                    val serialized = LyricAnalyzer.serializeStructures(renumbered)
                                    if (serialized.length <= 30000) {
                                        val next = TextFieldValue(serialized, TextRange(serialized.length))
                                        lyricsUndoController.onUserEdit(lyricsValue, next, forceCheckpoint = true)
                                        lyricsValue = next
                                        hasPendingLocalEdits = true
                                        userEditedInSession = true
                                    }
                                } else {
                                    val text = lyricsValue.text
                                    val cursor = lyricsValue.selection.start.coerceIn(0, text.length)
                                    val end = lyricsValue.selection.end.coerceIn(0, text.length)
                                    val prefix = text.substring(0, cursor)
                                    val leadingSeparator = when {
                                        prefix.isEmpty() -> ""
                                        prefix.endsWith("\n\n") -> ""
                                        prefix.endsWith("\n") -> "\n"
                                        else -> "\n\n"
                                    }
                                    val nextLabel = LyricAnalyzer.nextStructureHeaderLabel(text, section)
                                    val insertion = "$leadingSeparator[$nextLabel]\n"
                                    val updated = prefix + insertion + text.substring(end)
                                    if (updated.length <= 30000) {
                                        val newCursor = cursor + insertion.length
                                        val next = TextFieldValue(updated, TextRange(newCursor))
                                        lyricsUndoController.onUserEdit(lyricsValue, next, forceCheckpoint = true)
                                        lyricsValue = next
                                        hasPendingLocalEdits = true
                                        userEditedInSession = true
                                        lyricsFocusRequester.requestFocus()
                                    }
                                }
                            },
                            onOpenCustomDialog = { showCustomStructureDialog = true }
                        )
                    }

                    activeLineSelection?.let { sel ->
                            val rangeLabel = if (sel.lineEnd > sel.lineStart) {
                                "Lines ${sel.lineStart}–${sel.lineEnd}"
                            } else {
                                "Line ${sel.lineStart}"
                            }
                            val rawSelectedLines = remember(sel.quotedText) {
                                sel.quotedText.split(" / ")
                                    .map { it.trim() }
                                    .filter { it.isNotEmpty() && !(it.startsWith("[") && it.endsWith("]")) }
                                    .take(6)
                            }
                            val canShowSelectionBar = (canWrite && rawSelectedLines.isNotEmpty()) ||
                                (collabViewModel != null && canFeedback)
                            if (canShowSelectionBar) {
                            Surface(
                                shape = RoundedCornerShape(18.dp),
                                color = studioTheme.softTintColor,
                                border = BorderStroke(1.dp, studioTheme.primaryColor.copy(alpha = 0.55f)),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 12.dp, vertical = 9.dp),
                                    verticalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        AccentGradientIcon(
                                            imageVector = Icons.Rounded.FormatQuote,
                                            contentDescription = null,
                                            modifier = Modifier.size(18.dp)
                                        )
                                        Text(
                                            text = "$rangeLabel · “${sel.quotedText}”",
                                            style = MaterialTheme.typography.bodySmall,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                            modifier = Modifier.weight(1f)
                                        )
                                    }
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .horizontalScroll(rememberScrollState()),
                                        horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End)
                                    ) {
                                        if (canWrite && rawSelectedLines.isNotEmpty()) {
                                            OutlinedButton(
                                                onClick = { posterLinesDraft = rawSelectedLines },
                                                shape = RoundedCornerShape(999.dp),
                                                border = BorderStroke(1.dp, studioTheme.primaryColor.copy(alpha = 0.45f)),
                                                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                                                modifier = Modifier
                                                    .minimumInteractiveComponentSize()
                                                    .testTag("poster_selected_lines_button")
                                            ) {
                                                Icon(Icons.Rounded.Image, contentDescription = null, modifier = Modifier.size(15.dp))
                                                Spacer(modifier = Modifier.width(5.dp))
                                                Text("Poster", style = MaterialTheme.typography.labelMedium)
                                            }
                                        }
                                        if (collabViewModel != null && (myRole.canComment || myRole.canUseSuggestions)) {
                                            val scopeTitle = if (sel.structureLabel.isNotBlank()) {
                                                "${sel.structureLabel} · $rangeLabel"
                                            } else rangeLabel
                                            val openCommentDraft = {
                                                activeCommentTarget = CommentTargetDraft(
                                                    targetType = CommentTargetType.LINES,
                                                    titleLabel = scopeTitle,
                                                    folderId = track.folderId,
                                                    trackId = track.id,
                                                    structureLabel = sel.structureLabel,
                                                    structureIndex = sel.structureIndex,
                                                    lineStart = sel.lineStart,
                                                    lineEnd = sel.lineEnd,
                                                    quotedText = sel.quotedText
                                                )
                                            }
                                            val openSuggestDraft = {
                                                val multilineOriginal = sel.quotedText.split(" / ").joinToString("\n")
                                                activeSuggestionTarget = SuggestionTargetDraft(
                                                    targetType = CommentTargetType.LINES,
                                                    titleLabel = scopeTitle,
                                                    folderId = track.folderId,
                                                    trackId = track.id,
                                                    structureLabel = sel.structureLabel,
                                                    structureIndex = sel.structureIndex,
                                                    lineStart = sel.lineStart,
                                                    lineEnd = sel.lineEnd,
                                                    originalText = multilineOriginal
                                                )
                                            }
                                            val allowBoth = myRole.canComment && myRole.canUseSuggestions
                                            Box {
                                                AccentFilledButton(
                                                    onClick = {
                                                        when {
                                                            allowBoth -> showSelectionFeedbackMenu = true
                                                            myRole.canComment -> openCommentDraft()
                                                            else -> openSuggestDraft()
                                                        }
                                                    },
                                                    contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp),
                                                    modifier = Modifier
                                                        .minimumInteractiveComponentSize()
                                                        .testTag("comment_suggest_selected_lines_button")
                                                ) {
                                                    Icon(
                                                        imageVector = Icons.Rounded.ChatBubbleOutline,
                                                        contentDescription = null,
                                                        modifier = Modifier.size(15.dp)
                                                    )
                                                    Spacer(modifier = Modifier.width(5.dp))
                                                    Text(
                                                        text = when {
                                                            allowBoth -> "Comment / Suggest"
                                                            myRole.canComment -> "Comment $rangeLabel"
                                                            else -> "Suggest $rangeLabel"
                                                        },
                                                        style = MaterialTheme.typography.labelMedium
                                                    )
                                                }
                                                DropdownMenu(
                                                    expanded = showSelectionFeedbackMenu,
                                                    onDismissRequest = { showSelectionFeedbackMenu = false }
                                                ) {
                                                    DropdownMenuItem(
                                                        leadingIcon = { Icon(Icons.Rounded.ChatBubbleOutline, contentDescription = null) },
                                                        text = { Text("Add Comment ($rangeLabel)") },
                                                        onClick = {
                                                            showSelectionFeedbackMenu = false
                                                            openCommentDraft()
                                                        },
                                                        modifier = Modifier.testTag("comment_selected_lines_button")
                                                    )
                                                    DropdownMenuItem(
                                                        leadingIcon = { Icon(Icons.Rounded.RateReview, contentDescription = null) },
                                                        text = { Text("Propose Edit ($rangeLabel)") },
                                                        onClick = {
                                                            showSelectionFeedbackMenu = false
                                                            openSuggestDraft()
                                                        },
                                                        modifier = Modifier.testTag("suggest_selected_lines_button")
                                                    )
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                            }
                        }

                    if (lyricsViewMode == "full") {
                        if (canWrite) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = "Lyrics editor",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = studioTheme.mutedColor
                                )
                                Row(
                                    horizontalArrangement = Arrangement.spacedBy(2.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    IconButton(
                                        onClick = {
                                            val restored = lyricsUndoController.undo(lyricsValue)
                                            if (restored != null) {
                                                lyricsValue = restored
                                                hasPendingLocalEdits = true
                                                userEditedInSession = true
                                            }
                                        },
                                        enabled = lyricsUndoController.canUndo,
                                        modifier = Modifier
                                            .minimumInteractiveComponentSize()
                                            .testTag("full_lyrics_undo_button")
                                    ) {
                                        Icon(
                                            imageVector = Icons.AutoMirrored.Rounded.Undo,
                                            contentDescription = "Undo lyric edits",
                                            tint = if (lyricsUndoController.canUndo) studioTheme.primaryColor
                                            else studioTheme.mutedColor.copy(alpha = 0.45f),
                                            modifier = Modifier.size(20.dp)
                                        )
                                    }
                                    IconButton(
                                        onClick = {
                                            val restored = lyricsUndoController.redo(lyricsValue)
                                            if (restored != null) {
                                                lyricsValue = restored
                                                hasPendingLocalEdits = true
                                                userEditedInSession = true
                                            }
                                        },
                                        enabled = lyricsUndoController.canRedo,
                                        modifier = Modifier
                                            .minimumInteractiveComponentSize()
                                            .testTag("full_lyrics_redo_button")
                                    ) {
                                        Icon(
                                            imageVector = Icons.AutoMirrored.Rounded.Redo,
                                            contentDescription = "Redo lyric edits",
                                            tint = if (lyricsUndoController.canRedo) studioTheme.primaryColor
                                            else studioTheme.mutedColor.copy(alpha = 0.45f),
                                            modifier = Modifier.size(20.dp)
                                        )
                                    }
                                }
                            }
                        }
                        AnnotatedLyricsEditor(
                            value = lyricsValue,
                            onValueChange = { next ->
                                if (!canWrite) {
                                    lyricsValue = lyricsValue.copy(selection = next.selection)
                                } else if (next.text.length <= 30000) {
                                    lyricsUndoController.onUserEdit(lyricsValue, next)
                                    lyricsValue = next
                                    if (next.text != track.lyrics) {
                                        hasPendingLocalEdits = true
                                        userEditedInSession = true
                                    }
                                }
                            },
                            readOnly = !canWrite,
                            stats = lyricStats,
                            placeholderText = stringResource(R.string.lyrics_placeholder),
                            minHeight = 250.dp,
                            focusRequester = lyricsFocusRequester,
                            testTagName = "studio_lyrics_input"
                        )
                    } else {
                        StructuredLyricsSectionList(
                            lyricsText = lyricsValue.text,
                            allStructures = allStructures,
                            readOnly = !canWrite,
                            structureCommentCounts = if (myRole.canComment) structureCommentCounts else emptyMap(),
                            structureSuggestionCounts = if (myRole.canUseSuggestions) structureSuggestionCounts else emptyMap(),
                            sectionAttributions = track.sectionAttributions,
                            contributorOptions = contributorOptions,
                            onAssignSectionAttribution = if (canWrite) { key, contributorName ->
                                val nextMap = track.sectionAttributions.toMutableMap()
                                if (contributorName.isBlank()) nextMap.remove(key) else nextMap[key] = contributorName
                                viewModel.updateTrackSectionAttributions(track.userId, track.id, nextMap)
                            } else null,
                            onCommentStructure = if (collabViewModel != null && myRole.canComment) { secIdx, secLabel ->
                                activeCommentTarget = CommentTargetDraft(
                                    targetType = CommentTargetType.STRUCTURE,
                                    titleLabel = secLabel,
                                    folderId = track.folderId,
                                    trackId = track.id,
                                    structureLabel = secLabel,
                                    structureIndex = secIdx
                                )
                            } else null,
                            onSuggestStructure = if (collabViewModel != null && myRole.canUseSuggestions) { secIdx, secLabel, secBody ->
                                activeSuggestionTarget = SuggestionTargetDraft(
                                    targetType = CommentTargetType.STRUCTURE,
                                    titleLabel = secLabel,
                                    folderId = track.folderId,
                                    trackId = track.id,
                                    structureLabel = secLabel,
                                    structureIndex = secIdx,
                                    originalText = secBody
                                )
                            } else null,
                            onBodySelectionChanged = { secIdx, secLabel, tfv ->
                                sectionLineSelection = CollabSelectionHelper.extractLineSelection(
                                    fullText = tfv.text,
                                    selectionStart = tfv.selection.start,
                                    selectionEnd = tfv.selection.end,
                                    explicitStructureLabel = secLabel,
                                    explicitStructureIndex = secIdx
                                )
                            },
                            onLyricsUpdated = { updated ->
                                if (canWrite && updated.length <= 30000) {
                                    lyricsValue = TextFieldValue(updated, TextRange(updated.length))
                                    hasPendingLocalEdits = true
                                    userEditedInSession = true
                                }
                            },
                            onAddStructureKind = { kind -> viewModel.addCustomStructure(kind) }
                        )
                    }

                    if (canWrite) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        val sylSuffix = if (lyricStats.currentLineSyllables == 1) "" else "s"
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Line ${lyricStats.currentLineNumber}: ${lyricStats.currentLineSyllables} syllable$sylSuffix",
                                style = MaterialTheme.typography.labelMedium,
                                color = studioTheme.mutedColor
                            )
                            Text(
                                text = "${lyricStats.totalSyllables} total syllables",
                                style = MaterialTheme.typography.labelSmall,
                                color = studioTheme.mutedColor
                            )
                        }
                        Surface(
                            onClick = {
                                clipboard.setText(AnnotatedString("$title\n\n${lyricsValue.text}"))
                                copyFeedback = true
                            },
                            shape = RoundedCornerShape(999.dp),
                            color = studioTheme.softTintColor,
                            border = BorderStroke(1.dp, studioTheme.primaryColor.copy(alpha = 0.35f)),
                            modifier = Modifier.minimumInteractiveComponentSize()
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                AccentGradientIcon(
                                    imageVector = Icons.Rounded.ContentCopy,
                                    contentDescription = null,
                                    modifier = Modifier.size(15.dp)
                                )
                                AccentGradientText(
                                    text = if (copyFeedback) stringResource(R.string.copied_feedback)
                                    else stringResource(R.string.copy_lyrics),
                                    style = MaterialTheme.typography.labelMedium
                                )
                            }
                        }
                    }

                    LaunchedEffect(copyFeedback) {
                        if (copyFeedback) {
                            delay(1400)
                            copyFeedback = false
                        }
                    }

                    // Collapsible Side-by-Side Alt Takes Scratchpad (excluded from main lyric stats)
                    Surface(
                        shape = RoundedCornerShape(20.dp),
                        color = studioTheme.cardColor,
                        border = BorderStroke(
                            1.dp,
                            if (showAltTakes) studioTheme.primaryColor.copy(alpha = 0.4f) else studioTheme.softCardBorder
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("alt_takes_card")
                    ) {
                        Column(
                            modifier = Modifier.padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Surface(
                                    onClick = { showAltTakes = !showAltTakes },
                                    color = Color.Transparent,
                                    modifier = Modifier
                                        .weight(1f)
                                        .minimumInteractiveComponentSize()
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        AccentGradientIcon(
                                            imageVector = Icons.Rounded.AutoAwesome,
                                            contentDescription = null,
                                            modifier = Modifier.size(16.dp)
                                        )
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text("Alt Takes Scratchpad", style = MaterialTheme.typography.titleSmall)
                                            Text(
                                                text = if (altLyricsDraft.isBlank()) "Pick a section below to swap drafts · Excluded from stats"
                                                else "${altLyricsDraft.lines().count { it.isNotBlank() }} draft lines · Excluded from main stats",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = studioTheme.mutedColor
                                            )
                                        }
                                        Icon(
                                            imageVector = if (showAltTakes) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore,
                                            contentDescription = if (showAltTakes) "Collapse Alt Takes" else "Expand Alt Takes",
                                            tint = studioTheme.mutedColor
                                        )
                                    }
                                }
                            }

                            if (showAltTakes) {
                                var selectedAltTargetKey by remember(track.id) {
                                    mutableStateOf(AltTakesStructureSwapper.ENTIRE_SONG_KEY)
                                }
                                var showAltTargetMenu by remember { mutableStateOf(false) }
                                var showPullOverwriteDialog by remember { mutableStateOf(false) }
                                val altSwapTargets = remember(lyricsValue.text) {
                                    AltTakesStructureSwapper.buildTargets(lyricsValue.text)
                                }
                                val selectedAltTarget = remember(altSwapTargets, selectedAltTargetKey) {
                                    altSwapTargets.firstOrNull { it.key == selectedAltTargetKey }
                                        ?: altSwapTargets.first()
                                }
                                val currentTargetBody = remember(lyricsValue.text, selectedAltTarget) {
                                    AltTakesStructureSwapper.extractTargetBody(lyricsValue.text, selectedAltTarget)
                                }
                                val targetLineCount = remember(currentTargetBody) {
                                    currentTargetBody.lines().count { it.isNotBlank() }
                                }

                                if (showPullOverwriteDialog) {
                                    AlertDialog(
                                        onDismissRequest = { showPullOverwriteDialog = false },
                                        containerColor = studioTheme.cardColor,
                                        shape = RoundedCornerShape(24.dp),
                                        title = { Text("Replace Alt Takes?", style = MaterialTheme.typography.titleLarge) },
                                        text = {
                                            Text(
                                                text = "Replace your current Alt Takes draft with the current ${selectedAltTarget.label} lyrics?",
                                                style = MaterialTheme.typography.bodyMedium,
                                                color = studioTheme.mutedColor
                                            )
                                        },
                                        confirmButton = {
                                            AccentFilledButton(
                                                onClick = {
                                                    altLyricsDraft = currentTargetBody.take(12000)
                                                    hasPendingAltEdits = true
                                                    showPullOverwriteDialog = false
                                                    viewModel.showToast("Loaded ${selectedAltTarget.label} into Alt Takes")
                                                }
                                            ) {
                                                Text("Replace")
                                            }
                                        },
                                        dismissButton = {
                                            TextButton(onClick = { showPullOverwriteDialog = false }) {
                                                Text(stringResource(R.string.cancel))
                                            }
                                        }
                                    )
                                }

                                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                    // 1-tap quick structure chips for immediate picking
                                    if (altSwapTargets.size > 1) {
                                        Row(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .horizontalScroll(rememberScrollState()),
                                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                                        ) {
                                            altSwapTargets.forEach { target ->
                                                val isSelected = target.key == selectedAltTarget.key
                                                val chipShape = RoundedCornerShape(999.dp)
                                                Surface(
                                                    onClick = { selectedAltTargetKey = target.key },
                                                    shape = chipShape,
                                                    color = if (isSelected) Color.Transparent else studioTheme.bgColor,
                                                    border = BorderStroke(
                                                        1.dp,
                                                        if (isSelected) studioTheme.primaryColor else studioTheme.softCardBorder
                                                    ),
                                                    modifier = Modifier
                                                        .minimumInteractiveComponentSize()
                                                        .testTag("alt_chip_${target.key}")
                                                ) {
                                                    Box(
                                                        modifier = if (isSelected) {
                                                            Modifier
                                                                .clip(chipShape)
                                                                .background(studioTheme.accentBrush)
                                                        } else Modifier
                                                    ) {
                                                        Text(
                                                            text = target.label,
                                                            style = MaterialTheme.typography.labelMedium,
                                                            color = if (isSelected) studioTheme.onAccent else MaterialTheme.colorScheme.onSurface,
                                                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                                                        )
                                                    }
                                                }
                                            }
                                        }
                                    }

                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        Box(modifier = Modifier.weight(1f)) {
                                            Surface(
                                                onClick = { showAltTargetMenu = true },
                                                shape = RoundedCornerShape(999.dp),
                                                color = studioTheme.bgColor,
                                                border = BorderStroke(1.dp, studioTheme.softCardBorder),
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .minimumInteractiveComponentSize()
                                                    .testTag("alt_swap_target_selector")
                                            ) {
                                                Row(
                                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                                                    verticalAlignment = Alignment.CenterVertically,
                                                    horizontalArrangement = Arrangement.SpaceBetween
                                                ) {
                                                    Row(
                                                        verticalAlignment = Alignment.CenterVertically,
                                                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                                                        modifier = Modifier.weight(1f)
                                                    ) {
                                                        Text(
                                                            text = "Target:",
                                                            style = MaterialTheme.typography.labelSmall,
                                                            color = studioTheme.mutedColor
                                                        )
                                                        Text(
                                                            text = if (targetLineCount > 0) "${selectedAltTarget.label} ($targetLineCount lines)"
                                                            else "${selectedAltTarget.label} (empty)",
                                                            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                                                            color = studioTheme.primaryColor,
                                                            maxLines = 1,
                                                            overflow = TextOverflow.Ellipsis
                                                        )
                                                    }
                                                    Icon(
                                                        imageVector = Icons.Rounded.ExpandMore,
                                                        contentDescription = "Choose swap target structure",
                                                        tint = studioTheme.primaryColor,
                                                        modifier = Modifier.size(18.dp)
                                                    )
                                                }
                                            }
                                            DropdownMenu(
                                                expanded = showAltTargetMenu,
                                                onDismissRequest = { showAltTargetMenu = false }
                                            ) {
                                                altSwapTargets.forEach { target ->
                                                    val isSelected = target.key == selectedAltTarget.key
                                                    DropdownMenuItem(
                                                        text = {
                                                            Text(
                                                                text = target.label,
                                                                fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Normal,
                                                                color = if (isSelected) studioTheme.primaryColor else MaterialTheme.colorScheme.onSurface
                                                            )
                                                        },
                                                        leadingIcon = if (isSelected) {
                                                            {
                                                                Icon(
                                                                    imageVector = Icons.Rounded.Check,
                                                                    contentDescription = null,
                                                                    tint = studioTheme.primaryColor,
                                                                    modifier = Modifier.size(16.dp)
                                                                )
                                                            }
                                                        } else null,
                                                        onClick = {
                                                            selectedAltTargetKey = target.key
                                                            showAltTargetMenu = false
                                                        },
                                                        modifier = Modifier.testTag("alt_swap_target_${target.key}")
                                                    )
                                                }
                                            }
                                        }
                                        if (canWrite) {
                                            OutlinedButton(
                                                enabled = currentTargetBody.isNotBlank(),
                                                onClick = {
                                                    if (altLyricsDraft.isBlank()) {
                                                        altLyricsDraft = currentTargetBody.take(12000)
                                                        hasPendingAltEdits = true
                                                        viewModel.showToast("Loaded ${selectedAltTarget.label} into Alt Takes")
                                                    } else {
                                                        showPullOverwriteDialog = true
                                                    }
                                                },
                                                shape = RoundedCornerShape(999.dp),
                                                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                                                modifier = Modifier
                                                    .minimumInteractiveComponentSize()
                                                    .testTag("pull_alt_target_button")
                                            ) {
                                                Icon(Icons.Rounded.EditNote, contentDescription = null, modifier = Modifier.size(15.dp))
                                                Spacer(modifier = Modifier.width(4.dp))
                                                Text("Pull", style = MaterialTheme.typography.labelMedium)
                                            }
                                        }
                                    }

                                    OutlinedTextField(
                                        value = altLyricsDraft,
                                        onValueChange = { next ->
                                            if (canWrite && next.length <= 12000) {
                                                altLyricsDraft = next
                                                hasPendingAltEdits = true
                                            }
                                        },
                                        readOnly = !canWrite,
                                        placeholder = { Text("Try alternate hooks, punchlines, or second-draft verses without affecting song stats…") },
                                        minLines = 3,
                                        maxLines = 8,
                                        shape = RoundedCornerShape(16.dp),
                                        colors = OutlinedTextFieldDefaults.colors(
                                            focusedContainerColor = studioTheme.bgColor,
                                            unfocusedContainerColor = studioTheme.bgColor,
                                            focusedBorderColor = studioTheme.primaryColor,
                                            unfocusedBorderColor = studioTheme.softCardBorder
                                        ),
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .testTag("alt_takes_input")
                                    )
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        OutlinedButton(
                                            enabled = altLyricsDraft.isNotBlank(),
                                            onClick = {
                                                clipboard.setText(AnnotatedString(altLyricsDraft))
                                                viewModel.showToast("Alt takes copied")
                                            },
                                            shape = RoundedCornerShape(999.dp),
                                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                                            modifier = Modifier.minimumInteractiveComponentSize()
                                        ) {
                                            Icon(Icons.Rounded.ContentCopy, contentDescription = null, modifier = Modifier.size(14.dp))
                                            Spacer(modifier = Modifier.width(5.dp))
                                            Text("Copy", style = MaterialTheme.typography.labelMedium)
                                        }
                                        if (canWrite) {
                                            AccentFilledButton(
                                                enabled = altLyricsDraft.isNotBlank() || currentTargetBody.isNotBlank(),
                                                onClick = {
                                                    val (nextMainText, nextAltText) = AltTakesStructureSwapper.swapAltWithTarget(
                                                        mainLyrics = lyricsValue.text,
                                                        altText = altLyricsDraft,
                                                        target = selectedAltTarget
                                                    )
                                                    val clampedMain = nextMainText.take(30000)
                                                    val clampedAlt = nextAltText.take(12000)
                                                    val nextVal = TextFieldValue(clampedMain, TextRange(clampedMain.length))
                                                    lyricsUndoController.onUserEdit(lyricsValue, nextVal, forceCheckpoint = true)
                                                    lyricsValue = nextVal
                                                    altLyricsDraft = clampedAlt
                                                    hasPendingLocalEdits = true
                                                    hasPendingAltEdits = true
                                                    userEditedInSession = true
                                                    viewModel.showToast("Swapped Alt Takes with ${selectedAltTarget.label}")
                                                },
                                                contentPadding = PaddingValues(horizontal = 14.dp, vertical = 6.dp),
                                                modifier = Modifier
                                                    .minimumInteractiveComponentSize()
                                                    .testTag("swap_alt_takes_button")
                                            ) {
                                                Icon(Icons.Rounded.SwapHoriz, contentDescription = null, modifier = Modifier.size(15.dp))
                                                Spacer(modifier = Modifier.width(5.dp))
                                                Text(
                                                    text = "Swap with ${selectedAltTarget.label}",
                                                    style = MaterialTheme.typography.labelMedium,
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

                    RhymeAndSchemeCard(stats = lyricStats)
                    }

                    val labeledOrderedSections = remember(orderedSongSections) {
                        orderedSongSections.filter {
                            it.displayLabel.isNotBlank() && !it.displayLabel.equals("Intro / Unlabeled", ignoreCase = true)
                        }
                    }
                    if (lyricsViewMode == "full" && labeledOrderedSections.isNotEmpty()) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            labeledOrderedSections.forEach { sec ->
                                val secIdx = sec.blockIndex
                                val secCount = (structureCommentCounts[secIdx] ?: 0) +
                                    if (myRole.canUseSuggestions) (structureSuggestionCounts[secIdx] ?: 0) else 0
                                var chipFeedbackMenuOpen by remember(secIdx, sec.displayLabel) { mutableStateOf(false) }
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    OutlinedButton(
                                        onClick = {
                                            val targetPos = sec.charOffset.coerceIn(0, lyricsValue.text.length)
                                            lyricsValue = lyricsValue.copy(selection = TextRange(targetPos))
                                            lyricsFocusRequester.requestFocus()
                                        },
                                        shape = RoundedCornerShape(999.dp),
                                        border = BorderStroke(1.dp, studioTheme.softCardBorder),
                                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp)
                                    ) {
                                        Text(sec.displayLabel, style = MaterialTheme.typography.labelMedium)
                                    }
                                    if (collabViewModel != null && canFeedback) {
                                        Box {
                                            IconButton(
                                                onClick = {
                                                    if (myRole.canUseSuggestions && myRole.canComment) {
                                                        chipFeedbackMenuOpen = true
                                                    } else if (myRole.canUseSuggestions && !myRole.canComment) {
                                                        activeSuggestionTarget = SuggestionTargetDraft(
                                                            targetType = CommentTargetType.STRUCTURE,
                                                            titleLabel = sec.displayLabel,
                                                            folderId = track.folderId,
                                                            trackId = track.id,
                                                            structureLabel = sec.displayLabel,
                                                            structureIndex = secIdx,
                                                            originalText = sec.body
                                                        )
                                                    } else {
                                                        activeCommentTarget = CommentTargetDraft(
                                                            targetType = CommentTargetType.STRUCTURE,
                                                            titleLabel = sec.displayLabel,
                                                            folderId = track.folderId,
                                                            trackId = track.id,
                                                            structureLabel = sec.displayLabel,
                                                            structureIndex = secIdx
                                                        )
                                                    }
                                                },
                                                modifier = Modifier
                                                    .minimumInteractiveComponentSize()
                                                    .testTag("comment_structure_chip_$secIdx")
                                            ) {
                                                if (secCount > 0) {
                                                    AccentGradientIcon(
                                                        imageVector = Icons.Rounded.ChatBubbleOutline,
                                                        contentDescription = "Comment or suggest on ${sec.displayLabel}",
                                                        modifier = Modifier.size(16.dp)
                                                    )
                                                } else {
                                                    Icon(
                                                        imageVector = Icons.Rounded.ChatBubbleOutline,
                                                        contentDescription = "Comment or suggest on ${sec.displayLabel}",
                                                        tint = studioTheme.mutedColor,
                                                        modifier = Modifier.size(16.dp)
                                                    )
                                                }
                                            }
                                            DropdownMenu(
                                                expanded = chipFeedbackMenuOpen,
                                                onDismissRequest = { chipFeedbackMenuOpen = false }
                                            ) {
                                                DropdownMenuItem(
                                                    leadingIcon = { Icon(Icons.Rounded.ChatBubbleOutline, contentDescription = null) },
                                                    text = { Text("Comment on ${sec.displayLabel}") },
                                                    onClick = {
                                                        chipFeedbackMenuOpen = false
                                                        activeCommentTarget = CommentTargetDraft(
                                                            targetType = CommentTargetType.STRUCTURE,
                                                            titleLabel = sec.displayLabel,
                                                            folderId = track.folderId,
                                                            trackId = track.id,
                                                            structureLabel = sec.displayLabel,
                                                            structureIndex = secIdx
                                                        )
                                                    }
                                                )
                                                DropdownMenuItem(
                                                    leadingIcon = { Icon(Icons.Rounded.RateReview, contentDescription = null) },
                                                    text = { Text("Suggest edit for ${sec.displayLabel}") },
                                                    onClick = {
                                                        chipFeedbackMenuOpen = false
                                                        activeSuggestionTarget = SuggestionTargetDraft(
                                                            targetType = CommentTargetType.STRUCTURE,
                                                            titleLabel = sec.displayLabel,
                                                            folderId = track.folderId,
                                                            trackId = track.id,
                                                            structureLabel = sec.displayLabel,
                                                            structureIndex = secIdx,
                                                            originalText = sec.body
                                                        )
                                                    }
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
            } // end Lyrics tab

            if (canWrite && studioTab == "notes") {
            // 4. Studio Notes Card
            Surface(
                shape = RoundedCornerShape(24.dp),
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
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        AccentGradientIcon(
                            imageVector = Icons.Rounded.Description,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                        Text(
                            text = stringResource(R.string.notes_label),
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                    OutlinedTextField(
                        value = notes,
                        onValueChange = {
                            if (canWrite && it.length <= 5000) {
                                notes = it
                                hasPendingLocalEdits = true
                                userEditedInSession = true
                            }
                        },
                        readOnly = !canWrite,
                        placeholder = { Text(stringResource(R.string.notes_placeholder)) },
                        minLines = 3,
                        shape = RoundedCornerShape(18.dp),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedContainerColor = studioTheme.softTintColor.copy(alpha = 0.25f),
                            unfocusedContainerColor = studioTheme.softTintColor.copy(alpha = 0.14f),
                            focusedBorderColor = studioTheme.primaryColor,
                            unfocusedBorderColor = studioTheme.softCardBorder
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("studio_notes_input")
                    )
                }
            }

            // 5. Collaborative Voice Memos Card (Visible to all collaborators; Host/Admin/Writer can record; Commenters listen-only)
            VoiceMemosCard(
                memos = memos,
                myUid = myUid,
                myRole = myRole,
                recordingState = recordingState,
                playbackState = playbackState,
                memoAudio = memoAudio,
                availableStructures = orderedSectionLabels,
                tracksForContext = listOf(track),
                showTrackBadges = false,
                onStartOrStopRecordClick = {
                    if (recordingState.isRecording) {
                        startOrStopRecording()
                    } else {
                        val hasPerm = ContextCompat.checkSelfPermission(
                            context,
                            Manifest.permission.RECORD_AUDIO
                        ) == PackageManager.PERMISSION_GRANTED
                        if (hasPerm) {
                            startOrStopRecording()
                        } else {
                            micPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
                        }
                    }
                },
                resolvePlayableFile = { memo -> viewModel.resolvePlayableMemoFile(memo) },
                onUnavailableAudio = { viewModel.showToast("Recording audio unavailable on this device.") },
                onEditMemo = { memo -> editingMemo = memo },
                onEditAudioMemo = if (canWrite) { memo -> audioEditingMemo = memo } else null,
                onDeleteMemo = { memo -> deletingMemo = memo },
                onImportMp3Click = if (canWrite) {
                    {
                        importMp3Launcher.launch(arrayOf("audio/mpeg", "audio/mp3", "audio/*"))
                    }
                } else null,
                onImportSpotifyClick = if (canWrite) {
                    { showSpotifyMemoImportDialog = true }
                } else null,
                onDownloadMp3 = { memo ->
                    pendingExportMemo = memo
                    val safeName = memo.name.trim()
                        .replace(Regex("[\\\\/:*?\"<>|]"), "_")
                        .ifBlank { "voice_memo" }
                    exportMp3Launcher.launch("$safeName.mp3")
                }
            )
            } // end Notes tab

            if (canWrite && studioTab == "tools") {
                Surface(
                    shape = RoundedCornerShape(24.dp),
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
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            AccentGradientIcon(
                                imageVector = Icons.Rounded.LibraryMusic,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp)
                            )
                            Text(
                                text = "Songwriting Tools",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                        SongwritingToolsPanel(
                            currentLyrics = lyricsValue.text,
                            canWrite = canWrite,
                            onAppendToLyrics = { word ->
                                if (canWrite) {
                                    val current = lyricsValue.text
                                    val separator = if (current.isEmpty() || current.endsWith(" ") || current.endsWith("\n")) "" else " "
                                    val nextText = (current + separator + word).take(30000)
                                    val next = TextFieldValue(nextText, TextRange(nextText.length))
                                    lyricsUndoController.onUserEdit(lyricsValue, next, forceCheckpoint = true)
                                    lyricsValue = next
                                    hasPendingLocalEdits = true
                                    userEditedInSession = true
                                }
                            }
                        )
                    }
                }
            }
        }
    }
}
