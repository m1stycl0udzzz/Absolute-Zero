package com.example.ui.viewmodel

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.local.GuestStudioStore
import com.example.data.local.ImportedStudioPayload
import com.example.data.local.LocalMediaStore
import com.example.data.local.PortableBackupCodec
import com.example.data.model.AvailabilityStatus
import com.example.data.model.BannerModes
import com.example.data.model.LyricAnalyzer
import com.example.data.model.LyricVaultItem
import com.example.data.model.ProjectFolder
import com.example.data.model.ProjectType
import com.example.data.model.SetlistItem
import com.example.data.model.SongReference
import com.example.data.model.SortMode
import com.example.data.model.TrackItem
import com.example.data.model.TrackStatus
import com.example.data.model.UiState
import com.example.data.model.UserSettings
import com.example.data.model.VersionHistoryEntry
import com.example.data.model.VoiceMemoItem
import com.example.data.repository.StudioRepository
import com.google.firebase.Timestamp
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

data class StudioSnapshot(
    val settings: UserSettings,
    val folders: List<ProjectFolder>,
    val tracks: List<TrackItem>,
    val memos: List<VoiceMemoItem>
) {
    fun tracksInFolder(folderId: String): List<TrackItem> =
        tracks.filter { it.folderId == folderId }

    fun memosForTrack(trackId: String): List<VoiceMemoItem> =
        memos.filter { it.trackId == trackId }
            .sortedBy { it.createdAt ?: Timestamp(0, 0) }

    fun totalLyricWords(): Int =
        tracks.sumOf { LyricAnalyzer.analyze(it.lyrics, 0).wordCount }

    fun allKnownGenres(presetGenres: List<String>): List<String> {
        val set = LinkedHashSet<String>(presetGenres)
        folders.forEach { f ->
            f.genre.split(",").map { it.trim() }.filter { it.isNotEmpty() }.forEach { set.add(it) }
        }
        tracks.forEach { t ->
            t.genre.split(",").map { it.trim() }.filter { it.isNotEmpty() }.forEach { set.add(it) }
        }
        return set.toList()
    }
}

class StudioViewModel(
    private val repository: StudioRepository,
    private val localMediaStore: LocalMediaStore,
    val currentUserId: String
) : ViewModel() {

    val isGuest: Boolean
        get() = currentUserId == GuestStudioStore.GUEST_UID

    private val _toastMessage = MutableStateFlow<String?>(null)
    val toastMessage = _toastMessage.asStateFlow()

    private val _pendingSettings = MutableStateFlow<UserSettings?>(null)
    private val _initError = MutableStateFlow<String?>(null)
    private var settingsSaveJob: Job? = null

    private val settingsTripleFlow = combine(
        repository.observeSettings(currentUserId),
        _pendingSettings,
        _initError
    ) { firestoreSettings, pendingSettings, initError ->
        Triple(pendingSettings ?: firestoreSettings, firestoreSettings != null && pendingSettings == null, initError)
    }

    val studioState: StateFlow<UiState<StudioSnapshot>> = combine(
        settingsTripleFlow,
        repository.observeFolders(currentUserId),
        repository.observeTracks(currentUserId),
        repository.observeMemos(currentUserId)
    ) { (resolvedSettings, shouldPersistPrefs, initError), folders, tracks, memos ->
        if (resolvedSettings == null) {
            Pair<UiState<StudioSnapshot>, UserSettings?>(
                if (initError != null) UiState.Error(initError) else UiState.Loading,
                null
            )
        } else {
            val snap = StudioSnapshot(
                settings = resolvedSettings,
                folders = folders,
                tracks = tracks,
                memos = memos
            )
            Pair<UiState<StudioSnapshot>, UserSettings?>(
                UiState.Success(snap),
                if (shouldPersistPrefs) resolvedSettings else null
            )
        }
    }
        .onEach { (state, prefsToSave) ->
            if (prefsToSave != null) {
                localMediaStore.saveThemePrefs(prefsToSave)
                if (!localMediaStore.hasMigratedFxV2Once(currentUserId)) {
                    localMediaStore.markFxV2Migrated(currentUserId)
                    if (!prefsToSave.fxEnabled) {
                        updateSettings(prefsToSave.copy(fxEnabled = true))
                        flushSettings()
                    }
                }
            }
            val snap = (state as? UiState.Success)?.data
            if (snap != null) {
                viewModelScope.launch {
                    localMediaStore.hydrateSnapshotMedia(
                        settings = snap.settings,
                        folders = snap.folders,
                        tracks = snap.tracks
                    )
                }
            }
        }
        .map { (state, _) -> state }
        .catch { error ->
            val firestoreError = generateSequence(error) { it.cause }
                .filterIsInstance<FirebaseFirestoreException>()
                .firstOrNull()
            if (firestoreError == null && error is CancellationException) throw error
            val rootError = firestoreError ?: error
            emit(UiState.Error(rootError.localizedMessage ?: "Failed to load studio data"))
        }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000L),
            initialValue = UiState.Loading
        )

    val vaultItems: StateFlow<List<LyricVaultItem>> = repository.observeVaultItems(currentUserId)
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000L),
            initialValue = emptyList()
        )

    val setlists: StateFlow<List<SetlistItem>> = repository.observeSetlists(currentUserId)
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000L),
            initialValue = emptyList()
        )

    val customStructures: StateFlow<List<String>> = localMediaStore.customStructures
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000L),
            initialValue = emptyList()
        )

    val sharedSortMode: StateFlow<SortMode> = localMediaStore.sharedSortForUid(currentUserId)
        .map { SortMode.fromKey(it) }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000L),
            initialValue = SortMode.MODIFIED
        )

    val sharedOrderKeys: StateFlow<List<String>> = localMediaStore.sharedOrderForUid(currentUserId)
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000L),
            initialValue = emptyList()
        )

    fun updateSharedSort(mode: SortMode) {
        viewModelScope.launch {
            localMediaStore.saveSharedSort(currentUserId, mode.key)
        }
    }

    fun saveSharedOrder(orderedKeys: List<String>) {
        viewModelScope.launch {
            localMediaStore.saveSharedSort(currentUserId, SortMode.CUSTOM.key)
            localMediaStore.saveSharedOrder(currentUserId, orderedKeys)
        }
    }

    init {
        viewModelScope.launch {
            ensureUserDocumentInitialized()
        }
    }

    fun retryInit() {
        viewModelScope.launch {
            _initError.value = null
            ensureUserDocumentInitialized()
        }
    }

    private suspend fun ensureUserDocumentInitialized() {
        val res = repository.ensureSettingsDocument(currentUserId)
        if (res.isFailure) {
            _initError.value = res.exceptionOrNull()?.localizedMessage
                ?: "Could not create or load your user account in Firebase."
        } else {
            _initError.value = null
        }
    }

    override fun onCleared() {
        val pending = _pendingSettings.value
        if (pending != null) {
            settingsSaveJob?.cancel()
            CoroutineScope(Dispatchers.IO + NonCancellable).launch {
                localMediaStore.saveThemePrefs(pending)
                repository.updateSettings(currentUserId, pending)
            }
        }
        super.onCleared()
    }

    fun addCustomStructure(name: String) {
        val cleaned = name.trim().replace("[", "").replace("]", "").take(32)
        if (cleaned.isEmpty()) return
        viewModelScope.launch {
            val added = localMediaStore.addCustomStructure(cleaned)
            if (added) {
                _toastMessage.value = "Added \"$cleaned\" to structure options"
            }
        }
    }

    fun removeCustomStructure(name: String) {
        viewModelScope.launch {
            localMediaStore.removeCustomStructure(name)
        }
    }

    fun clearToast() {
        _toastMessage.value = null
    }

    fun showToast(message: String) {
        _toastMessage.value = message
    }

    fun isGifUri(uri: Uri): Boolean = localMediaStore.isGifUri(uri)

    fun getCoverFile(fileName: String): File? = localMediaStore.getCoverFile(fileName)

    fun getAvatarFile(fileName: String): File? = localMediaStore.getAvatarFile(fileName)

    fun getBannerFile(fileName: String): File? = localMediaStore.getBannerFile(fileName)

    fun getMemoFile(fileName: String): File? = localMediaStore.getMemoFile(fileName)

    fun createMemoOutputFile(): Pair<String, File> = localMediaStore.createMemoOutputFile()

    fun discardMemoTempFile(fileName: String) {
        localMediaStore.deleteMemoFile(fileName)
    }

    suspend fun resolvePlayableMemoFile(memo: VoiceMemoItem): File? =
        localMediaStore.resolvePlayableMemoFile(memo.id, memo.audioFileName, memo.audioData)

    suspend fun decodeCoverBitmapForExport(coverFileName: String, coverData: String): Bitmap? =
        withContext(Dispatchers.IO) {
            val file = if (coverFileName.isNotBlank()) localMediaStore.getCoverFile(coverFileName) else null
            if (file != null && file.exists()) {
                runCatching { BitmapFactory.decodeFile(file.absolutePath) }.getOrNull()
                    ?.let { return@withContext it }
            }
            val bytes = LocalMediaStore.decodeBase64Bytes(coverData) ?: return@withContext null
            runCatching { BitmapFactory.decodeByteArray(bytes, 0, bytes.size) }.getOrNull()
        }

    suspend fun exportProjectPackZip(
        context: android.content.Context,
        folder: ProjectFolder,
        tracks: List<TrackItem>,
        memosByTrackId: Map<String, List<VoiceMemoItem>>,
        ownerHandle: String,
        accentPrimaryArgb: Int,
        accentSecondaryArgb: Int,
        outFile: File
    ): Result<File> {
        val folderCover = decodeCoverBitmapForExport(folder.coverFileName, folder.coverData)
        val trackCovers = mutableMapOf<String, Bitmap>()
        tracks.forEach { t ->
            if (t.coverFileName.isNotBlank() || t.coverData.isNotBlank()) {
                decodeCoverBitmapForExport(t.coverFileName, t.coverData)?.let { bmp ->
                    trackCovers[t.id] = bmp
                }
            }
        }
        return com.example.export.ZipBundlePackager.exportProjectPackZip(
            context = context,
            folder = folder,
            tracks = tracks,
            memosByTrackId = memosByTrackId,
            localMediaStore = localMediaStore,
            ownerHandle = ownerHandle,
            folderCoverBitmap = folderCover,
            trackCoversById = trackCovers,
            accentPrimaryArgb = accentPrimaryArgb,
            accentSecondaryArgb = accentSecondaryArgb,
            outFile = outFile
        )
    }

    fun exportMemoAsMp3(memo: VoiceMemoItem, destUri: Uri) {
        viewModelScope.launch {
            _toastMessage.value = "Exporting MP3..."
            val playable = localMediaStore.resolvePlayableMemoFile(memo.id, memo.audioFileName, memo.audioData)
            if (playable == null) {
                _toastMessage.value = "Voice memo audio could not be loaded."
                return@launch
            }
            val res = localMediaStore.exportMemoFileToMp3(playable, destUri)
            if (res.isSuccess) {
                _toastMessage.value = "Saved ${memo.name}.mp3"
            } else {
                _toastMessage.value = res.exceptionOrNull()?.localizedMessage ?: "Failed to export MP3"
            }
        }
    }

    fun importMp3Audio(
        uri: Uri,
        onReady: (fileName: String, durationMs: Long) -> Unit
    ) {
        viewModelScope.launch {
            _toastMessage.value = "Importing audio..."
            val res = localMediaStore.importAudioUriToMemo(uri)
            if (res.isSuccess) {
                val imported = res.getOrThrow()
                onReady(imported.fileName, imported.durationMs)
            } else {
                _toastMessage.value = res.exceptionOrNull()?.localizedMessage ?: "Could not import MP3 file"
            }
        }
    }

    suspend fun importAudioUrlToMemo(urlStr: String): Result<com.example.audio.ImportedMemoAudio> =
        localMediaStore.importAudioUrlToMemo(urlStr)

    fun observeTrackMemos(ownerId: String, trackId: String): Flow<List<VoiceMemoItem>> {
        val resolvedOwner = ownerId.ifBlank { currentUserId }
        val trackFlow = repository.observeTrackMemos(resolvedOwner, trackId)
        val legacyFlow: Flow<List<VoiceMemoItem>> = if (resolvedOwner == currentUserId) {
            studioState.map { state ->
                (state as? UiState.Success)?.data?.memosForTrack(trackId).orEmpty()
            }
        } else {
            flowOf(emptyList())
        }
        return combine(trackFlow, legacyFlow) { sharedMemos, legacyMemos ->
            (sharedMemos + legacyMemos)
                .distinctBy { it.id }
                .sortedBy { it.createdAt ?: Timestamp(0, 0) }
        }
    }

    suspend fun saveCroppedCoverBitmap(bitmap: Bitmap): String =
        localMediaStore.saveCroppedCover(bitmap)

    suspend fun encodeCoverFileToData(fileName: String): String =
        if (fileName.isBlank()) "" else localMediaStore.encodeCoverThumbnailData(fileName)

    suspend fun encodeGroupIconBitmapData(bitmap: Bitmap): String =
        localMediaStore.encodeGroupIconBitmapToData(bitmap)

    suspend fun saveAvatarGif(uri: Uri): String =
        localMediaStore.saveAvatarGif(uri)

    suspend fun saveAvatarBitmap(bitmap: Bitmap): String =
        localMediaStore.saveAvatarBitmap(bitmap)

    suspend fun saveBannerGif(uri: Uri): String =
        localMediaStore.saveBannerGif(uri)

    suspend fun saveBannerBitmap(bitmap: Bitmap): String =
        localMediaStore.saveBannerBitmap(bitmap)

    fun saveProfile(
        username: String,
        displayName: String,
        bio: String,
        roles: String,
        location: String,
        avatarFileName: String,
        bannerMode: String,
        bannerFileName: String,
        bannerAH: Long,
        bannerAS: Long,
        bannerAL: Long,
        bannerBH: Long,
        bannerBS: Long,
        bannerBL: Long,
        availabilityStatus: String,
        dawSetup: String,
        socialHandle: String,
        websiteUrl: String,
        pinnedTrackId: String,
        pinnedFolderId: String = "",
        showEmailOnProfile: Boolean? = null,
        profileThemeMode: String? = null,
        profileThemeAH: Long? = null,
        profileThemeAS: Long? = null,
        profileThemeAL: Long? = null,
        profileThemeBH: Long? = null,
        profileThemeBS: Long? = null,
        profileThemeBL: Long? = null,
        profileThemeAngleDeg: Long? = null,
        onDone: (Boolean, String?) -> Unit
    ) {
        if (isGuest) {
            onDone(false, "Guest mode is local-only. Sign in to create a public artist profile.")
            return
        }
        val snap = (studioState.value as? UiState.Success)?.data
        val currentSettings = snap?.settings
        val effectiveShowEmail = showEmailOnProfile ?: currentSettings?.showEmailOnProfile ?: false
        val oldAvatar = currentSettings?.avatarFileName.orEmpty()
        val oldBanner = currentSettings?.bannerFileName.orEmpty()
        val resolvedPinnedTrack = snap?.tracks?.firstOrNull { it.id == pinnedTrackId }
        val resolvedPinnedFolder = snap?.folders?.firstOrNull { it.id == pinnedFolderId }
        val resolvedTrackFolderName = resolvedPinnedTrack?.let { t ->
            snap.folders.firstOrNull { it.id == t.folderId }?.name.orEmpty()
        }.orEmpty()
        val resolvedFolderTracks = resolvedPinnedFolder?.let { f ->
            snap.tracks.filter { it.folderId == f.id }.sortedBy { it.orderIndex }
        }.orEmpty()

        viewModelScope.launch {
            val avatarData = if (avatarFileName.isBlank()) {
                ""
            } else {
                localMediaStore.encodeAvatarThumbnailData(avatarFileName).ifBlank {
                    if (avatarFileName == oldAvatar) currentSettings?.avatarData.orEmpty() else ""
                }
            }
            if (avatarFileName.isNotBlank() && avatarData.isBlank() && avatarFileName != oldAvatar) {
                onDone(false, "Could not prepare profile picture for cloud save. Please pick it again.")
                return@launch
            }
            val bannerData = when {
                bannerMode != BannerModes.MEDIA || bannerFileName.isBlank() -> ""
                else -> localMediaStore.encodeBannerThumbnailData(bannerFileName).ifBlank {
                    if (bannerFileName == oldBanner) currentSettings?.bannerData.orEmpty() else ""
                }
            }
            if (bannerMode == BannerModes.MEDIA && bannerFileName.isNotBlank() && bannerData.isBlank() && bannerFileName != oldBanner) {
                onDone(false, "Could not prepare banner image for cloud save. Please pick it again.")
                return@launch
            }
            val res = repository.saveUserProfile(
                userId = currentUserId,
                usernameRaw = username,
                displayNameRaw = displayName,
                bioRaw = bio,
                rolesRaw = roles,
                locationRaw = location,
                avatarFileName = avatarFileName,
                avatarData = avatarData,
                bannerMode = bannerMode,
                bannerFileName = bannerFileName,
                bannerData = bannerData,
                bannerAH = bannerAH,
                bannerAS = bannerAS,
                bannerAL = bannerAL,
                bannerBH = bannerBH,
                bannerBS = bannerBS,
                bannerBL = bannerBL,
                availabilityStatus = availabilityStatus,
                dawSetupRaw = dawSetup,
                socialHandleRaw = socialHandle,
                websiteUrlRaw = websiteUrl,
                pinnedTrackId = pinnedTrackId,
                pinnedFolderId = pinnedFolderId,
                pinnedTrackTitle = resolvedPinnedTrack?.name.orEmpty(),
                pinnedFolderName = resolvedPinnedFolder?.name.orEmpty(),
                showEmailOnProfile = effectiveShowEmail,
                profileThemeMode = profileThemeMode ?: currentSettings?.profileThemeMode,
                profileThemeAH = profileThemeAH ?: currentSettings?.profileThemeAH,
                profileThemeAS = profileThemeAS ?: currentSettings?.profileThemeAS,
                profileThemeAL = profileThemeAL ?: currentSettings?.profileThemeAL,
                profileThemeBH = profileThemeBH ?: currentSettings?.profileThemeBH,
                profileThemeBS = profileThemeBS ?: currentSettings?.profileThemeBS,
                profileThemeBL = profileThemeBL ?: currentSettings?.profileThemeBL,
                profileThemeAngleDeg = profileThemeAngleDeg ?: currentSettings?.profileThemeAngleDeg
            )
            if (res.isSuccess) {
                settingsSaveJob?.cancel()
                _pendingSettings.value = null
                repository.syncPinnedSpotlights(
                    userId = currentUserId,
                    track = resolvedPinnedTrack,
                    trackFolderName = resolvedTrackFolderName,
                    folder = resolvedPinnedFolder,
                    folderTracks = resolvedFolderTracks
                )
                if (oldAvatar.isNotBlank() && oldAvatar != avatarFileName) {
                    localMediaStore.deleteAvatarFile(oldAvatar)
                }
                if (oldBanner.isNotBlank() && oldBanner != bannerFileName) {
                    localMediaStore.deleteBannerFile(oldBanner)
                }
                onDone(true, null)
                _toastMessage.value = "Profile saved"
            } else {
                onDone(false, res.exceptionOrNull()?.localizedMessage ?: "Could not save profile")
            }
        }
    }

    private fun resyncPinnedSpotlightsForOwner(
        ownerId: String,
        overrideTrack: TrackItem? = null,
        removedTrackId: String? = null,
        overrideFolder: ProjectFolder? = null,
        removedFolderId: String? = null,
        orderedTrackIds: List<String>? = null
    ) {
        if (isGuest || ownerId != currentUserId) return
        val snap = (studioState.value as? UiState.Success)?.data ?: return
        val settings = snap.settings
        if (!settings.profileSetupDone || settings.username.isBlank()) return
        val pinnedTid = settings.pinnedTrackId
        val pinnedFid = settings.pinnedFolderId
        if (pinnedTid.isBlank() && pinnedFid.isBlank()) return

        val baseTracks = snap.tracks.mapNotNull { t ->
            when {
                removedTrackId != null && t.id == removedTrackId -> null
                overrideTrack != null && t.id == overrideTrack.id -> overrideTrack
                else -> t
            }
        }
        val tracksList = if (overrideTrack != null && baseTracks.none { it.id == overrideTrack.id }) {
            baseTracks + overrideTrack
        } else if (orderedTrackIds != null) {
            val rankMap = orderedTrackIds.withIndex().associate { it.value to it.index.toLong() }
            baseTracks.map { t ->
                val newOrder = rankMap[t.id]
                if (newOrder != null) t.copy(orderIndex = newOrder) else t
            }
        } else {
            baseTracks
        }
        val foldersList = snap.folders.mapNotNull { f ->
            when {
                removedFolderId != null && f.id == removedFolderId -> null
                overrideFolder != null && f.id == overrideFolder.id -> overrideFolder
                else -> f
            }
        }
        val trackObj = tracksList.firstOrNull { it.id == pinnedTid }
        val folderObj = foldersList.firstOrNull { it.id == pinnedFid }
        val trackFolderName = trackObj?.let { tr -> foldersList.firstOrNull { it.id == tr.folderId }?.name.orEmpty() }.orEmpty()
        val folderTracks = folderObj?.let { fl -> tracksList.filter { it.folderId == fl.id }.sortedBy { it.orderIndex } }.orEmpty()
        viewModelScope.launch {
            repository.syncPinnedSpotlights(
                userId = currentUserId,
                track = trackObj,
                trackFolderName = trackFolderName,
                folder = folderObj,
                folderTracks = folderTracks
            )
        }
    }

    fun updateAvailabilityStatus(status: AvailabilityStatus) {
        if (isGuest) return
        viewModelScope.launch {
            val res = repository.updateAvailabilityStatus(currentUserId, status)
            if (res.isFailure) {
                _toastMessage.value = res.exceptionOrNull()?.localizedMessage ?: "Could not update status"
            }
        }
    }

    fun updateSpotlightAudioFromMemo(
        memo: VoiceMemoItem,
        onDone: (Boolean) -> Unit = {}
    ) {
        if (isGuest) {
            onDone(false)
            return
        }
        viewModelScope.launch {
            _toastMessage.value = "Preparing spotlight preview..."
            val prepared = localMediaStore.prepareAudioPreviewFromMemo(memo)
            if (prepared.isFailure) {
                _toastMessage.value = prepared.exceptionOrNull()?.localizedMessage ?: "Could not use memo as spotlight preview"
                onDone(false)
                return@launch
            }
            val payload = prepared.getOrThrow()
            val res = repository.updateSpotlightTrackAudioPreview(
                userId = currentUserId,
                audioData = payload.data,
                fileName = memo.name.ifBlank { payload.fileName },
                durationMs = payload.durationMs
            )
            if (res.isSuccess) {
                _toastMessage.value = "Spotlight audio updated"
                onDone(true)
            } else {
                _toastMessage.value = res.exceptionOrNull()?.localizedMessage ?: "Failed to update spotlight audio"
                onDone(false)
            }
        }
    }

    fun updateSpotlightAudioFromUri(
        uri: Uri,
        onDone: (Boolean) -> Unit = {}
    ) {
        if (isGuest) {
            onDone(false)
            return
        }
        viewModelScope.launch {
            _toastMessage.value = "Importing spotlight audio..."
            val prepared = localMediaStore.prepareAudioPreviewFromUri(uri)
            if (prepared.isFailure) {
                _toastMessage.value = prepared.exceptionOrNull()?.localizedMessage ?: "Could not import spotlight audio"
                onDone(false)
                return@launch
            }
            val payload = prepared.getOrThrow()
            val res = repository.updateSpotlightTrackAudioPreview(
                userId = currentUserId,
                audioData = payload.data,
                fileName = payload.fileName,
                durationMs = payload.durationMs
            )
            if (res.isSuccess) {
                _toastMessage.value = "Spotlight audio updated"
                onDone(true)
            } else {
                _toastMessage.value = res.exceptionOrNull()?.localizedMessage ?: "Failed to update spotlight audio"
                onDone(false)
            }
        }
    }

    fun clearSpotlightAudio(onDone: (Boolean) -> Unit = {}) {
        if (isGuest) {
            onDone(false)
            return
        }
        viewModelScope.launch {
            val res = repository.updateSpotlightTrackAudioPreview(currentUserId, "", "", 0L)
            if (res.isSuccess) {
                _toastMessage.value = "Spotlight audio removed"
                onDone(true)
            } else {
                _toastMessage.value = res.exceptionOrNull()?.localizedMessage ?: "Failed to remove spotlight audio"
                onDone(false)
            }
        }
    }

    suspend fun loadCandidateMemosForPreview(trackIds: List<String> = emptyList()): List<VoiceMemoItem> {
        val snap = (studioState.value as? UiState.Success)?.data
        val resolvedTrackIds = if (trackIds.isNotEmpty()) {
            trackIds.filter { it.isNotBlank() }.distinct()
        } else {
            snap?.tracks?.map { it.id }?.filter { it.isNotBlank() }.orEmpty()
        }
        val fetched = repository.fetchMemosForTrackIds(currentUserId, resolvedTrackIds)
        val fallback = snap?.memos.orEmpty()
        return (fetched + fallback)
            .distinctBy { it.id.ifBlank { "${it.trackId}_${it.name}_${it.durationMs}_${it.audioFileName}" } }
    }

    fun prepareReleaseAudioFromMemo(
        memo: VoiceMemoItem,
        onReady: (data: String, fileName: String, durationMs: Long) -> Unit
    ) {
        viewModelScope.launch {
            _toastMessage.value = "Preparing voice memo preview..."
            val prepared = localMediaStore.prepareAudioPreviewFromMemo(memo)
            if (prepared.isSuccess) {
                val payload = prepared.getOrThrow()
                onReady(payload.data, memo.name.ifBlank { payload.fileName }, payload.durationMs)
                _toastMessage.value = "Voice memo preview attached"
            } else {
                _toastMessage.value = prepared.exceptionOrNull()?.localizedMessage ?: "Could not attach voice memo"
            }
        }
    }

    fun prepareReleaseAudioFromUri(
        uri: Uri,
        onReady: (data: String, fileName: String, durationMs: Long) -> Unit
    ) {
        viewModelScope.launch {
            _toastMessage.value = "Preparing audio preview..."
            val prepared = localMediaStore.prepareAudioPreviewFromUri(uri)
            if (prepared.isSuccess) {
                val payload = prepared.getOrThrow()
                onReady(payload.data, payload.fileName, payload.durationMs)
                _toastMessage.value = "Audio preview attached"
            } else {
                _toastMessage.value = prepared.exceptionOrNull()?.localizedMessage ?: "Could not import audio preview"
            }
        }
    }

    fun updateCustomStatus(
        statusText: String,
        expiresAtMs: Long,
        onDone: (Boolean) -> Unit = {}
    ) {
        if (isGuest) {
            onDone(false)
            return
        }
        viewModelScope.launch {
            val res = repository.updateCustomStatus(currentUserId, statusText, expiresAtMs)
            if (res.isSuccess) {
                _toastMessage.value = if (statusText.isBlank()) "Status cleared" else "Status updated"
                onDone(true)
            } else {
                _toastMessage.value = res.exceptionOrNull()?.localizedMessage ?: "Could not update status"
                onDone(false)
            }
        }
    }

    fun setHideStudioMiniCover(hide: Boolean) {
        val current = (studioState.value as? UiState.Success)?.data?.settings ?: UserSettings(userId = currentUserId)
        updateSettings(current.copy(hideStudioMiniCover = hide), immediatePersist = true)
    }

    fun updateSettings(newSettings: UserSettings, immediatePersist: Boolean = false) {
        val withOwner = if (newSettings.userId.isBlank()) newSettings.copy(userId = currentUserId) else newSettings
        _pendingSettings.value = withOwner
        viewModelScope.launch {
            withContext(NonCancellable) {
                localMediaStore.saveThemePrefs(withOwner)
            }
        }
        settingsSaveJob?.cancel()
        settingsSaveJob = viewModelScope.launch {
            if (!immediatePersist) {
                delay(240L)
            }
            val res = withContext(NonCancellable) {
                repository.updateSettings(currentUserId, withOwner)
            }
            if (_pendingSettings.value == withOwner) {
                _pendingSettings.value = null
            }
            if (res.isFailure) {
                _toastMessage.value = res.exceptionOrNull()?.localizedMessage ?: "Failed to save settings"
            }
        }
    }

    fun flushSettings() {
        val pending = _pendingSettings.value ?: return
        settingsSaveJob?.cancel()
        settingsSaveJob = viewModelScope.launch {
            withContext(NonCancellable) {
                localMediaStore.saveThemePrefs(pending)
                val res = repository.updateSettings(currentUserId, pending)
                if (_pendingSettings.value == pending) {
                    _pendingSettings.value = null
                }
                if (res.isFailure) {
                    _toastMessage.value = res.exceptionOrNull()?.localizedMessage ?: "Failed to save settings"
                }
            }
        }
    }

    fun updateHubSort(sortMode: SortMode) {
        val current = (studioState.value as? UiState.Success)?.data?.settings ?: UserSettings(userId = currentUserId)
        updateSettings(current.copy(hubSort = sortMode.key), immediatePersist = true)
    }

    fun updateFolderSort(sortMode: SortMode) {
        val current = (studioState.value as? UiState.Success)?.data?.settings ?: UserSettings(userId = currentUserId)
        updateSettings(current.copy(folderSort = sortMode.key), immediatePersist = true)
    }

    fun createFolder(
        type: ProjectType,
        name: String,
        genre: String,
        mood: String,
        targetDate: String,
        notes: String,
        coverFileName: String
    ) {
        val currentFolders = (studioState.value as? UiState.Success)?.data?.folders.orEmpty()
        val nextOrder = (currentFolders.filter { it.type == type.key }.maxOfOrNull { it.orderIndex } ?: -1L) + 1L
        viewModelScope.launch {
            val coverData = if (coverFileName.isBlank()) {
                ""
            } else {
                localMediaStore.encodeCoverThumbnailData(coverFileName)
            }
            if (!isGuest && coverFileName.isNotBlank() && coverData.isBlank()) {
                _toastMessage.value = "Could not prepare cover image for cloud save"
                return@launch
            }
            val res = repository.createFolder(
                userId = currentUserId,
                type = type,
                name = name,
                genre = genre,
                mood = mood,
                targetDate = targetDate,
                notes = notes,
                coverFileName = coverFileName,
                coverData = coverData,
                orderIndex = nextOrder
            )
            if (res.isFailure) {
                _toastMessage.value = res.exceptionOrNull()?.localizedMessage ?: "Failed to create project"
            }
        }
    }

    fun updateFolder(
        folderId: String,
        name: String,
        genre: String,
        mood: String,
        targetDate: String,
        notes: String,
        coverFileName: String,
        ownerId: String = currentUserId,
        existingCoverFileName: String = "",
        existingCoverData: String = ""
    ) {
        val snapFolder = (studioState.value as? UiState.Success)?.data?.folders?.firstOrNull { it.id == folderId }
        val priorFileName = existingCoverFileName.ifBlank { snapFolder?.coverFileName.orEmpty() }
        val priorData = existingCoverData.ifBlank { snapFolder?.coverData.orEmpty() }
        viewModelScope.launch {
            val coverData = if (coverFileName.isBlank()) {
                ""
            } else {
                localMediaStore.encodeCoverThumbnailData(coverFileName).ifBlank {
                    if (coverFileName == priorFileName) priorData else ""
                }
            }
            if (!isGuest && coverFileName.isNotBlank() && coverData.isBlank()) {
                _toastMessage.value = "Could not prepare cover image for cloud save"
                return@launch
            }
            val res = repository.updateFolder(
                ownerId = ownerId,
                folderId = folderId,
                name = name,
                genre = genre,
                mood = mood,
                targetDate = targetDate,
                notes = notes,
                coverFileName = coverFileName,
                coverData = coverData
            )
            if (res.isSuccess && snapFolder != null) {
                resyncPinnedSpotlightsForOwner(
                    ownerId = ownerId,
                    overrideFolder = snapFolder.copy(
                        name = name,
                        genre = genre,
                        mood = mood,
                        targetDate = targetDate,
                        notes = notes,
                        coverFileName = coverFileName,
                        coverData = coverData
                    )
                )
            } else if (res.isFailure) {
                _toastMessage.value = res.exceptionOrNull()?.localizedMessage ?: "Failed to update project"
            }
        }
    }

    fun saveWriterFolderNotes(
        ownerId: String,
        folderId: String,
        notes: String
    ) {
        viewModelScope.launch {
            val res = repository.updateFolderNotesAsWriter(ownerId, folderId, notes)
            if (res.isFailure) {
                _toastMessage.value = res.exceptionOrNull()?.localizedMessage ?: "Failed to save notes"
            }
        }
    }

    fun updateFolderCover(
        folder: ProjectFolder,
        newCoverFileName: String,
        ownerId: String = folder.userId.ifBlank { currentUserId }
    ) {
        val oldFile = folder.coverFileName
        viewModelScope.launch {
            val coverData = if (newCoverFileName.isBlank()) {
                ""
            } else {
                localMediaStore.encodeCoverThumbnailData(newCoverFileName).ifBlank {
                    if (newCoverFileName == oldFile) folder.coverData else ""
                }
            }
            if (!isGuest && newCoverFileName.isNotBlank() && coverData.isBlank()) {
                _toastMessage.value = "Could not prepare cover image for cloud save"
                return@launch
            }
            val res = repository.updateFolderCover(ownerId, folder.id, newCoverFileName, coverData)
            if (res.isSuccess) {
                if (ownerId == currentUserId && oldFile.isNotBlank() && oldFile != newCoverFileName) {
                    localMediaStore.deleteCoverFile(oldFile)
                }
                resyncPinnedSpotlightsForOwner(
                    ownerId = ownerId,
                    overrideFolder = folder.copy(coverFileName = newCoverFileName, coverData = coverData)
                )
            } else {
                _toastMessage.value = res.exceptionOrNull()?.localizedMessage ?: "Failed to update cover"
            }
        }
    }

    fun updateFolderStatus(
        folderId: String,
        status: TrackStatus,
        ownerId: String = currentUserId
    ) {
        val snapFolder = (studioState.value as? UiState.Success)?.data?.folders?.firstOrNull { it.id == folderId }
        viewModelScope.launch {
            val res = repository.updateFolderStatus(ownerId, folderId, status)
            if (res.isSuccess && snapFolder != null) {
                resyncPinnedSpotlightsForOwner(ownerId = ownerId, overrideFolder = snapFolder.copy(status = status.label))
            } else if (res.isFailure) {
                _toastMessage.value = res.exceptionOrNull()?.localizedMessage ?: "Failed to update status"
            }
        }
    }

    fun upgradeFolderType(
        folderId: String,
        newType: ProjectType,
        ownerId: String = currentUserId,
        onDone: (Boolean) -> Unit = {}
    ) {
        val snapFolder = (studioState.value as? UiState.Success)?.data?.folders?.firstOrNull { it.id == folderId }
        viewModelScope.launch {
            val res = repository.upgradeFolderType(ownerId, folderId, newType)
            if (res.isSuccess) {
                if (snapFolder != null) {
                    resyncPinnedSpotlightsForOwner(ownerId = ownerId, overrideFolder = snapFolder.copy(type = newType.key))
                }
                _toastMessage.value = "Converted folder to ${newType.singularLabel}"
                onDone(true)
            } else {
                _toastMessage.value = res.exceptionOrNull()?.localizedMessage ?: "Failed to change folder type"
                onDone(false)
            }
        }
    }

    fun reorderFolders(orderedIds: List<String>) {
        viewModelScope.launch {
            updateHubSort(SortMode.CUSTOM)
            val res = repository.reorderFolders(currentUserId, orderedIds)
            if (res.isFailure) {
                _toastMessage.value = res.exceptionOrNull()?.localizedMessage ?: "Failed to reorder projects"
            }
        }
    }

    fun deleteFolder(folder: ProjectFolder) {
        val snap = (studioState.value as? UiState.Success)?.data ?: return
        val childTracks = snap.tracks.filter { it.folderId == folder.id }
        val childTrackIds = childTracks.map { it.id }.toSet()
        val childMemos = snap.memos.filter { it.trackId in childTrackIds }
        viewModelScope.launch {
            val res = repository.deleteFolderCascade(currentUserId, folder.id)
            if (res.isSuccess) {
                if (folder.coverFileName.isNotBlank()) localMediaStore.deleteCoverFile(folder.coverFileName)
                childTracks.forEach { if (it.coverFileName.isNotBlank()) localMediaStore.deleteCoverFile(it.coverFileName) }
                childMemos.forEach { localMediaStore.deleteMemoFile(it.audioFileName) }
                resyncPinnedSpotlightsForOwner(ownerId = currentUserId, removedFolderId = folder.id)
            } else {
                _toastMessage.value = res.exceptionOrNull()?.localizedMessage ?: "Failed to delete project"
            }
        }
    }

    fun createTrackAndOpen(
        folderId: String,
        name: String,
        genre: String,
        bpm: Long,
        mood: String,
        coverFileName: String,
        ownerId: String = currentUserId,
        existingFolderTracks: List<TrackItem>? = null,
        onCreated: (String) -> Unit
    ) {
        val tracksPool = existingFolderTracks
            ?: (studioState.value as? UiState.Success)?.data?.tracks.orEmpty().filter { it.folderId == folderId }
        val nextOrder = (tracksPool.maxOfOrNull { it.orderIndex } ?: -1L) + 1L
        viewModelScope.launch {
            val coverData = if (coverFileName.isBlank()) {
                ""
            } else {
                localMediaStore.encodeCoverThumbnailData(coverFileName)
            }
            if (!isGuest && coverFileName.isNotBlank() && coverData.isBlank()) {
                _toastMessage.value = "Could not prepare cover image for cloud save"
                return@launch
            }
            val res = repository.createTrack(
                ownerId = ownerId,
                folderId = folderId,
                name = name,
                genre = genre,
                bpm = bpm,
                mood = mood,
                coverFileName = coverFileName,
                coverData = coverData,
                orderIndex = nextOrder
            )
            res.onSuccess { id ->
                resyncPinnedSpotlightsForOwner(
                    ownerId = ownerId,
                    overrideTrack = TrackItem(
                        id = id,
                        userId = ownerId,
                        folderId = folderId,
                        name = name,
                        genre = genre,
                        bpm = bpm,
                        mood = mood,
                        coverFileName = coverFileName,
                        coverData = coverData,
                        orderIndex = nextOrder
                    )
                )
                onCreated(id)
            }
                .onFailure { e -> _toastMessage.value = e.localizedMessage ?: "Failed to create track" }
        }
    }

    fun updateTrackDetails(
        track: TrackItem,
        targetFolderId: String,
        name: String,
        genre: String,
        bpm: Long,
        mood: String,
        coverFileName: String
    ) {
        val ownerId = track.userId.ifBlank { currentUserId }
        val currentTracks = (studioState.value as? UiState.Success)?.data?.tracks.orEmpty()
        val newOrder = if (targetFolderId != track.folderId && ownerId == currentUserId) {
            (currentTracks.filter { it.folderId == targetFolderId }.maxOfOrNull { it.orderIndex } ?: -1L) + 1L
        } else {
            track.orderIndex
        }
        viewModelScope.launch {
            val coverData = if (coverFileName.isBlank()) {
                ""
            } else {
                localMediaStore.encodeCoverThumbnailData(coverFileName).ifBlank {
                    if (coverFileName == track.coverFileName) track.coverData else ""
                }
            }
            if (!isGuest && coverFileName.isNotBlank() && coverData.isBlank()) {
                _toastMessage.value = "Could not prepare cover image for cloud save"
                return@launch
            }
            val res = repository.updateTrackDetails(
                ownerId = ownerId,
                trackId = track.id,
                targetFolderId = targetFolderId,
                name = name,
                genre = genre,
                bpm = bpm,
                mood = mood,
                coverFileName = coverFileName,
                coverData = coverData,
                orderIndex = newOrder
            )
            if (res.isSuccess) {
                resyncPinnedSpotlightsForOwner(
                    ownerId = ownerId,
                    overrideTrack = track.copy(
                        folderId = targetFolderId,
                        name = name,
                        genre = genre,
                        bpm = bpm,
                        mood = mood,
                        coverFileName = coverFileName,
                        coverData = coverData,
                        orderIndex = newOrder
                    )
                )
            } else {
                _toastMessage.value = res.exceptionOrNull()?.localizedMessage ?: "Failed to update track"
            }
        }
    }

    fun saveStudioContent(
        trackId: String,
        folderId: String,
        name: String,
        genre: String,
        bpm: Long,
        mood: String,
        lyrics: String,
        notes: String,
        ownerId: String = currentUserId
    ) {
        val snapTrack = (studioState.value as? UiState.Success)?.data?.tracks?.firstOrNull { it.id == trackId }
        viewModelScope.launch {
            val res = repository.updateTrackStudioContent(
                ownerId = ownerId,
                trackId = trackId,
                folderId = folderId,
                name = name,
                genre = genre,
                bpm = bpm,
                mood = mood,
                lyrics = lyrics,
                notes = notes
            )
            if (res.isSuccess && snapTrack != null) {
                resyncPinnedSpotlightsForOwner(
                    ownerId = ownerId,
                    overrideTrack = snapTrack.copy(
                        name = name,
                        genre = genre,
                        bpm = bpm,
                        mood = mood,
                        lyrics = lyrics,
                        notes = notes
                    )
                )
            } else if (res.isFailure) {
                _toastMessage.value = res.exceptionOrNull()?.localizedMessage ?: "Failed to save lyrics"
            }
        }
    }

    fun saveWriterTrackContent(
        ownerId: String,
        trackId: String,
        lyrics: String,
        notes: String
    ) {
        viewModelScope.launch {
            val res = repository.updateTrackWritingAsWriter(
                ownerId = ownerId,
                trackId = trackId,
                lyrics = lyrics,
                notes = notes
            )
            if (res.isFailure) {
                _toastMessage.value = res.exceptionOrNull()?.localizedMessage ?: "Failed to save lyrics"
            }
        }
    }

    fun saveTrackAltLyrics(
        ownerId: String,
        trackId: String,
        altLyrics: String
    ) {
        viewModelScope.launch {
            val res = repository.updateTrackAltLyrics(
                ownerId = ownerId.ifBlank { currentUserId },
                trackId = trackId,
                altLyrics = altLyrics
            )
            if (res.isFailure) {
                _toastMessage.value = res.exceptionOrNull()?.localizedMessage ?: "Failed to save alt takes"
            }
        }
    }

    fun saveTrackReferences(
        ownerId: String,
        trackId: String,
        references: List<SongReference>,
        toastText: String? = null,
        onDone: (Boolean) -> Unit = {}
    ) {
        viewModelScope.launch {
            val res = repository.updateTrackReferences(
                ownerId = ownerId.ifBlank { currentUserId },
                trackId = trackId,
                references = references
            )
            if (res.isSuccess) {
                if (!toastText.isNullOrBlank()) _toastMessage.value = toastText
                onDone(true)
            } else {
                _toastMessage.value = res.exceptionOrNull()?.localizedMessage ?: "Failed to save references"
                onDone(false)
            }
        }
    }

    fun updateTrackSectionAttributions(
        ownerId: String,
        trackId: String,
        attributions: Map<String, String>
    ) {
        viewModelScope.launch {
            val res = repository.updateTrackSectionAttributions(
                ownerId = ownerId.ifBlank { currentUserId },
                trackId = trackId,
                attributions = attributions
            )
            if (res.isFailure) {
                _toastMessage.value = res.exceptionOrNull()?.localizedMessage ?: "Failed to save section attribution"
            }
        }
    }

    fun updateTrackCover(track: TrackItem, newCoverFileName: String) {
        val ownerId = track.userId.ifBlank { currentUserId }
        val oldFile = track.coverFileName
        viewModelScope.launch {
            val coverData = if (newCoverFileName.isBlank()) {
                ""
            } else {
                localMediaStore.encodeCoverThumbnailData(newCoverFileName).ifBlank {
                    if (newCoverFileName == oldFile) track.coverData else ""
                }
            }
            if (!isGuest && newCoverFileName.isNotBlank() && coverData.isBlank()) {
                _toastMessage.value = "Could not prepare cover image for cloud save"
                return@launch
            }
            val res = repository.updateTrackCover(ownerId, track.id, newCoverFileName, coverData)
            if (res.isSuccess) {
                if (ownerId == currentUserId && oldFile.isNotBlank() && oldFile != newCoverFileName) {
                    localMediaStore.deleteCoverFile(oldFile)
                }
                resyncPinnedSpotlightsForOwner(
                    ownerId = ownerId,
                    overrideTrack = track.copy(coverFileName = newCoverFileName, coverData = coverData)
                )
            } else {
                _toastMessage.value = res.exceptionOrNull()?.localizedMessage ?: "Failed to update cover"
            }
        }
    }

    fun updateTrackStatus(
        trackId: String,
        status: TrackStatus,
        ownerId: String = currentUserId
    ) {
        val snapTrack = (studioState.value as? UiState.Success)?.data?.tracks?.firstOrNull { it.id == trackId }
        viewModelScope.launch {
            val res = repository.updateTrackStatus(ownerId, trackId, status)
            if (res.isSuccess && snapTrack != null) {
                resyncPinnedSpotlightsForOwner(ownerId = ownerId, overrideTrack = snapTrack.copy(status = status.label))
            } else if (res.isFailure) {
                _toastMessage.value = res.exceptionOrNull()?.localizedMessage ?: "Failed to update status"
            }
        }
    }

    fun duplicateTrack(source: TrackItem) {
        val ownerId = source.userId.ifBlank { currentUserId }
        val currentTracks = (studioState.value as? UiState.Success)?.data?.tracks.orEmpty()
        val nextOrder = (currentTracks.filter { it.folderId == source.folderId }.maxOfOrNull { it.orderIndex } ?: -1L) + 1L
        viewModelScope.launch {
            val res = repository.createTrack(
                ownerId = ownerId,
                folderId = source.folderId,
                name = "${source.name} copy".take(80),
                genre = source.genre,
                bpm = source.bpm,
                mood = source.mood,
                coverFileName = "",
                coverData = source.coverData,
                orderIndex = nextOrder,
                lyrics = source.lyrics,
                notes = source.notes,
                status = source.trackStatus()
            )
            res.onSuccess { newId ->
                resyncPinnedSpotlightsForOwner(
                    ownerId = ownerId,
                    overrideTrack = source.copy(
                        id = newId,
                        name = "${source.name} copy".take(80),
                        coverFileName = "",
                        orderIndex = nextOrder
                    )
                )
                _toastMessage.value = "Track duplicated"
            }.onFailure { e ->
                _toastMessage.value = e.localizedMessage ?: "Failed to duplicate track"
            }
        }
    }

    fun reorderTracks(orderedIds: List<String>, ownerId: String = currentUserId) {
        viewModelScope.launch {
            updateFolderSort(SortMode.CUSTOM)
            val res = repository.reorderTracks(ownerId, orderedIds)
            if (res.isSuccess) {
                resyncPinnedSpotlightsForOwner(ownerId = ownerId, orderedTrackIds = orderedIds)
            } else {
                _toastMessage.value = res.exceptionOrNull()?.localizedMessage ?: "Failed to reorder tracks"
            }
        }
    }

    fun deleteTrack(track: TrackItem) {
        val ownerId = track.userId.ifBlank { currentUserId }
        val snap = (studioState.value as? UiState.Success)?.data ?: return
        val childMemos = if (ownerId == currentUserId) snap.memos.filter { it.trackId == track.id } else emptyList()
        viewModelScope.launch {
            val res = repository.deleteTrackCascade(ownerId, track.id, track.folderId)
            if (res.isSuccess) {
                if (ownerId == currentUserId) {
                    if (track.coverFileName.isNotBlank()) localMediaStore.deleteCoverFile(track.coverFileName)
                    childMemos.forEach { localMediaStore.deleteMemoFile(it.audioFileName) }
                }
                resyncPinnedSpotlightsForOwner(ownerId = ownerId, removedTrackId = track.id)
            } else {
                _toastMessage.value = res.exceptionOrNull()?.localizedMessage ?: "Failed to delete track"
            }
        }
    }

    fun addTrackMemo(
        ownerId: String,
        trackId: String,
        folderId: String,
        name: String,
        structureLabel: String,
        durationMs: Long,
        audioFileName: String,
        mySettings: UserSettings
    ) {
        val resolvedOwner = ownerId.ifBlank { currentUserId }
        viewModelScope.launch {
            val encodedAudio = localMediaStore.encodeMemoFileToData(audioFileName)
            if (!isGuest && encodedAudio.isBlank()) {
                localMediaStore.deleteMemoFile(audioFileName)
                _toastMessage.value = "Voice memo is too long to sync (max 2.5 minutes)."
                return@launch
            }
            val res = repository.createTrackMemo(
                ownerId = resolvedOwner,
                trackId = trackId,
                folderId = folderId,
                name = name,
                structureLabel = structureLabel,
                authorUsername = mySettings.username,
                authorDisplayName = mySettings.effectiveTitle(),
                durationMs = durationMs,
                audioFileName = audioFileName,
                audioData = encodedAudio
            )
            if (res.isFailure) {
                localMediaStore.deleteMemoFile(audioFileName)
                _toastMessage.value = res.exceptionOrNull()?.localizedMessage ?: "Failed to save voice memo"
            } else {
                _toastMessage.value = "Voice memo saved"
            }
        }
    }

    fun updateTrackMemo(
        ownerId: String,
        trackId: String,
        memo: VoiceMemoItem,
        newName: String,
        newStructureLabel: String
    ) {
        val resolvedOwner = ownerId.ifBlank { currentUserId }
        viewModelScope.launch {
            val res = if (memo.authorId.isBlank() && resolvedOwner == currentUserId) {
                repository.renameMemo(currentUserId, memo.id, newName, newStructureLabel)
            } else {
                repository.updateTrackMemo(resolvedOwner, trackId, memo.id, newName, newStructureLabel)
            }
            if (res.isFailure) {
                _toastMessage.value = res.exceptionOrNull()?.localizedMessage ?: "Failed to update memo"
            }
        }
    }

    fun deleteTrackMemo(ownerId: String, trackId: String, memo: VoiceMemoItem) {
        val resolvedOwner = ownerId.ifBlank { currentUserId }
        viewModelScope.launch {
            val res = if (memo.authorId.isBlank() && resolvedOwner == currentUserId) {
                repository.deleteMemo(currentUserId, memo.id)
            } else {
                repository.deleteTrackMemo(resolvedOwner, trackId, memo.id)
            }
            if (res.isSuccess) {
                localMediaStore.deleteMemoFile(memo.audioFileName)
            } else {
                _toastMessage.value = res.exceptionOrNull()?.localizedMessage ?: "Failed to delete memo"
            }
        }
    }

    fun saveEditedVoiceMemo(
        ownerId: String,
        trackId: String,
        folderId: String,
        originalMemo: VoiceMemoItem,
        renderedFileName: String,
        renderedDurationMs: Long,
        newName: String,
        newStructureLabel: String,
        overwriteExisting: Boolean,
        mySettings: UserSettings,
        onDone: (Boolean) -> Unit = {}
    ) {
        val resolvedOwner = ownerId.ifBlank { currentUserId }
        viewModelScope.launch {
            val encodedAudio = localMediaStore.encodeMemoFileToData(renderedFileName)
            if (!isGuest && encodedAudio.isBlank()) {
                localMediaStore.deleteMemoFile(renderedFileName)
                _toastMessage.value = "Edited voice memo exceeds cloud sync limit (max ~2.5 min)."
                onDone(false)
                return@launch
            }
            if (overwriteExisting) {
                val res = repository.overwriteVoiceMemoAudio(
                    ownerId = resolvedOwner,
                    trackId = trackId,
                    memo = originalMemo,
                    newName = newName,
                    newStructureLabel = newStructureLabel,
                    newDurationMs = renderedDurationMs,
                    newAudioFileName = renderedFileName,
                    newAudioData = encodedAudio
                )
                if (res.isSuccess) {
                    if (originalMemo.audioFileName.isNotBlank() && originalMemo.audioFileName != renderedFileName) {
                        localMediaStore.deleteMemoFile(originalMemo.audioFileName)
                    }
                    _toastMessage.value = "Voice memo updated"
                    onDone(true)
                } else {
                    localMediaStore.deleteMemoFile(renderedFileName)
                    _toastMessage.value = res.exceptionOrNull()?.localizedMessage ?: "Failed to update voice memo"
                    onDone(false)
                }
            } else {
                val res = repository.createTrackMemo(
                    ownerId = resolvedOwner,
                    trackId = trackId,
                    folderId = folderId,
                    name = newName,
                    structureLabel = newStructureLabel,
                    authorUsername = mySettings.username,
                    authorDisplayName = mySettings.effectiveTitle(),
                    durationMs = renderedDurationMs,
                    audioFileName = renderedFileName,
                    audioData = encodedAudio
                )
                if (res.isSuccess) {
                    _toastMessage.value = "Saved new edited voice memo"
                    onDone(true)
                } else {
                    localMediaStore.deleteMemoFile(renderedFileName)
                    _toastMessage.value = res.exceptionOrNull()?.localizedMessage ?: "Failed to save voice memo"
                    onDone(false)
                }
            }
        }
    }

    fun addMemo(trackId: String, name: String, durationMs: Long, audioFileName: String) {
        viewModelScope.launch {
            val res = repository.createMemo(currentUserId, trackId, name, durationMs, audioFileName)
            if (res.isFailure) {
                localMediaStore.deleteMemoFile(audioFileName)
                _toastMessage.value = res.exceptionOrNull()?.localizedMessage ?: "Failed to save voice memo"
            }
        }
    }

    fun renameMemo(memoId: String, newName: String) {
        viewModelScope.launch {
            val res = repository.renameMemo(currentUserId, memoId, newName)
            if (res.isFailure) {
                _toastMessage.value = res.exceptionOrNull()?.localizedMessage ?: "Failed to rename memo"
            }
        }
    }

    fun deleteMemo(memo: VoiceMemoItem) {
        viewModelScope.launch {
            val res = repository.deleteMemo(currentUserId, memo.id)
            if (res.isSuccess) {
                localMediaStore.deleteMemoFile(memo.audioFileName)
            } else {
                _toastMessage.value = res.exceptionOrNull()?.localizedMessage ?: "Failed to delete memo"
            }
        }
    }

    fun observeFolderVersions(ownerId: String, folderId: String): Flow<List<VersionHistoryEntry>> =
        repository.observeFolderVersions(ownerId.ifBlank { currentUserId }, folderId)

    fun observeTrackVersions(ownerId: String, trackId: String): Flow<List<VersionHistoryEntry>> =
        repository.observeTrackVersions(ownerId.ifBlank { currentUserId }, trackId)

    fun saveFolderVersionSnapshot(
        ownerId: String,
        folder: ProjectFolder,
        tracks: List<TrackItem>,
        mySettings: UserSettings,
        label: String = "",
        saveKind: String = "manual",
        silent: Boolean = false,
        onDone: (Boolean) -> Unit = {}
    ) {
        val resolvedOwner = ownerId.ifBlank { currentUserId }
        CoroutineScope(Dispatchers.IO + NonCancellable).launch {
            val res = repository.createFolderVersionSnapshot(
                ownerId = resolvedOwner,
                folder = folder,
                tracks = tracks,
                mySettings = mySettings,
                label = label,
                saveKind = saveKind
            )
            withContext(Dispatchers.Main) {
                if (res.isSuccess) {
                    if (!silent) _toastMessage.value = "Project snapshot saved"
                    onDone(true)
                } else {
                    if (!silent) _toastMessage.value = res.exceptionOrNull()?.localizedMessage ?: "Could not save snapshot"
                    onDone(false)
                }
            }
        }
    }

    fun saveTrackVersionSnapshot(
        ownerId: String,
        track: TrackItem,
        mySettings: UserSettings,
        label: String = "",
        saveKind: String = "manual",
        silent: Boolean = false,
        onDone: (Boolean) -> Unit = {}
    ) {
        val resolvedOwner = ownerId.ifBlank { currentUserId }
        CoroutineScope(Dispatchers.IO + NonCancellable).launch {
            val res = repository.createTrackVersionSnapshot(
                ownerId = resolvedOwner,
                track = track,
                mySettings = mySettings,
                label = label,
                saveKind = saveKind
            )
            withContext(Dispatchers.Main) {
                if (res.isSuccess) {
                    if (!silent) _toastMessage.value = "Track snapshot saved"
                    onDone(true)
                } else {
                    if (!silent) _toastMessage.value = res.exceptionOrNull()?.localizedMessage ?: "Could not save snapshot"
                    onDone(false)
                }
            }
        }
    }

    fun revertToFolderVersion(
        ownerId: String,
        currentFolder: ProjectFolder,
        currentTracks: List<TrackItem>,
        entry: VersionHistoryEntry,
        mySettings: UserSettings,
        onDone: (Boolean) -> Unit = {}
    ) {
        val resolvedOwner = ownerId.ifBlank { currentUserId }
        viewModelScope.launch {
            // Auto-save current state right before reverting so work is never lost
            repository.createFolderVersionSnapshot(
                ownerId = resolvedOwner,
                folder = currentFolder,
                tracks = currentTracks,
                mySettings = mySettings,
                label = "Before revert",
                saveKind = "auto"
            )
            val res = repository.revertToFolderVersion(resolvedOwner, currentFolder, currentTracks, entry)
            if (res.isSuccess) {
                _toastMessage.value = "Reverted project to “${entry.summaryTitle()}”"
                onDone(true)
            } else {
                _toastMessage.value = res.exceptionOrNull()?.localizedMessage ?: "Failed to revert project"
                onDone(false)
            }
        }
    }

    fun revertToTrackVersion(
        ownerId: String,
        currentTrack: TrackItem,
        entry: VersionHistoryEntry,
        mySettings: UserSettings,
        onDone: (Boolean) -> Unit = {}
    ) {
        val resolvedOwner = ownerId.ifBlank { currentUserId }
        viewModelScope.launch {
            repository.createTrackVersionSnapshot(
                ownerId = resolvedOwner,
                track = currentTrack,
                mySettings = mySettings,
                label = "Before revert",
                saveKind = "auto"
            )
            val res = repository.revertToTrackVersion(resolvedOwner, currentTrack, entry)
            if (res.isSuccess) {
                resyncPinnedSpotlightsForOwner(
                    ownerId = resolvedOwner,
                    overrideTrack = currentTrack.copy(
                        name = entry.trackName.ifBlank { currentTrack.name },
                        genre = entry.trackGenre,
                        bpm = entry.trackBpm,
                        mood = entry.trackMood,
                        status = entry.trackStatus.ifBlank { currentTrack.status },
                        lyrics = entry.trackLyrics,
                        notes = entry.trackNotes,
                        coverFileName = entry.trackCoverFileName,
                        coverData = entry.trackCoverData
                    )
                )
                _toastMessage.value = "Reverted track to “${entry.summaryTitle()}”"
                onDone(true)
            } else {
                _toastMessage.value = res.exceptionOrNull()?.localizedMessage ?: "Failed to revert track"
                onDone(false)
            }
        }
    }

    fun deleteVersionSnapshot(
        ownerId: String,
        entry: VersionHistoryEntry
    ) {
        val resolvedOwner = ownerId.ifBlank { currentUserId }
        viewModelScope.launch {
            val res = repository.deleteVersionSnapshot(resolvedOwner, entry)
            if (res.isSuccess) {
                _toastMessage.value = "Version save deleted"
            } else {
                _toastMessage.value = res.exceptionOrNull()?.localizedMessage ?: "Failed to delete snapshot"
            }
        }
    }

    fun saveVaultItem(
        trackId: String,
        sectionLabel: String,
        text: String,
        tags: String = "",
        existingId: String = "",
        onDone: (Boolean) -> Unit = {}
    ) {
        viewModelScope.launch {
            val res = repository.saveVaultItem(
                userId = currentUserId,
                trackId = trackId,
                sectionLabel = sectionLabel,
                text = text,
                tags = tags,
                existingId = existingId
            )
            if (res.isSuccess) {
                _toastMessage.value = if (existingId.isBlank()) "Saved to Lyric Vault" else "Lyric Vault idea updated"
                onDone(true)
            } else {
                _toastMessage.value = res.exceptionOrNull()?.localizedMessage ?: "Could not save idea"
                onDone(false)
            }
        }
    }

    fun deleteVaultItem(itemId: String) {
        viewModelScope.launch {
            val res = repository.deleteVaultItem(currentUserId, itemId)
            if (res.isSuccess) {
                _toastMessage.value = "Idea removed"
            } else {
                _toastMessage.value = res.exceptionOrNull()?.localizedMessage ?: "Could not remove idea"
            }
        }
    }

    fun saveSetlist(
        setlist: SetlistItem,
        onDone: (Boolean, String?) -> Unit = { _, _ -> }
    ) {
        viewModelScope.launch {
            val res = repository.saveSetlist(currentUserId, setlist)
            res.onSuccess { id ->
                _toastMessage.value = if (setlist.id.isBlank()) "Setlist created" else "Setlist saved"
                onDone(true, id)
            }.onFailure { err ->
                _toastMessage.value = err.localizedMessage ?: "Could not save setlist"
                onDone(false, null)
            }
        }
    }

    fun deleteSetlist(setlistId: String) {
        viewModelScope.launch {
            val res = repository.deleteSetlist(currentUserId, setlistId)
            if (res.isSuccess) {
                _toastMessage.value = "Setlist deleted"
            } else {
                _toastMessage.value = res.exceptionOrNull()?.localizedMessage ?: "Could not delete setlist"
            }
        }
    }

    suspend fun buildFolderExportJson(
        folder: ProjectFolder,
        overrideTracks: List<TrackItem>? = null
    ): String? {
        val snap = (studioState.value as? UiState.Success)?.data
        val tracks = (overrideTracks ?: snap?.tracksInFolder(folder.id)).orEmpty()
        val memos = loadCandidateMemosForPreview(tracks.map { it.id })
            .filter { m -> tracks.any { it.id == m.trackId } }
        val resolvedFolderCover = folder.coverData.ifBlank { encodeCoverFileToData(folder.coverFileName) }
        val trackCovers = mutableMapOf<String, String>()
        tracks.forEach { t ->
            val data = t.coverData.ifBlank { encodeCoverFileToData(t.coverFileName) }
            if (data.isNotBlank()) trackCovers[t.id] = data
        }
        val memoAudios = mutableMapOf<String, String>()
        memos.forEach { m ->
            val data = m.audioData.ifBlank { localMediaStore.encodeMemoFileToData(m.audioFileName) }
            if (data.isNotBlank()) memoAudios[m.id] = data
        }
        return PortableBackupCodec.encodeFolderExportJson(
            folder = folder,
            tracks = tracks,
            memos = memos,
            resolvedCoverData = resolvedFolderCover,
            trackCoverDataById = trackCovers,
            memoAudioDataById = memoAudios
        )
    }

    suspend fun buildVersionExportJson(entry: VersionHistoryEntry): String {
        val folderCover = entry.folderCoverData.ifBlank { encodeCoverFileToData(entry.folderCoverFileName) }
        val trackCover = entry.trackCoverData.ifBlank { encodeCoverFileToData(entry.trackCoverFileName) }
        return PortableBackupCodec.encodeVersionSnapshotExportJson(
            entry = entry,
            resolvedFolderCoverData = folderCover,
            resolvedTrackCoverData = trackCover
        )
    }

    fun importJsonPayload(
        rawJson: String,
        targetFolderId: String = "",
        targetTrackId: String = "",
        onDone: (Boolean, String) -> Unit = { _, _ -> }
    ) {
        val mySettings = (studioState.value as? UiState.Success)?.data?.settings
            ?: UserSettings(userId = currentUserId)
        viewModelScope.launch {
            val decoded = PortableBackupCodec.decodeImportedJson(rawJson)
            if (decoded.isFailure) {
                val msg = decoded.exceptionOrNull()?.localizedMessage ?: "Invalid Absolute Zero export file."
                _toastMessage.value = msg
                onDone(false, msg)
                return@launch
            }
            when (val payload = decoded.getOrThrow()) {
                is ImportedStudioPayload.FolderBundle -> {
                    val res = repository.importFolderBundle(currentUserId, payload, localMediaStore)
                    if (res.isSuccess) {
                        val msg = "Imported folder “${payload.folder.name}” (${payload.tracks.size} tracks)"
                        _toastMessage.value = msg
                        onDone(true, msg)
                    } else {
                        val msg = res.exceptionOrNull()?.localizedMessage ?: "Could not import folder"
                        _toastMessage.value = msg
                        onDone(false, msg)
                    }
                }
                is ImportedStudioPayload.VersionSnapshotBundle -> {
                    val res = repository.importVersionSnapshot(
                        ownerId = currentUserId,
                        entry = payload.entry,
                        targetFolderId = targetFolderId,
                        targetTrackId = targetTrackId,
                        mySettings = mySettings
                    )
                    if (res.isSuccess) {
                        val msg = "Imported version “${payload.entry.summaryTitle()}”"
                        _toastMessage.value = msg
                        onDone(true, msg)
                    } else {
                        val msg = res.exceptionOrNull()?.localizedMessage ?: "Could not import version snapshot"
                        _toastMessage.value = msg
                        onDone(false, msg)
                    }
                }
            }
        }
    }

    fun buildBackupJson(): String? {
        val snap = (studioState.value as? UiState.Success)?.data ?: return null
        return repository.exportBackupJson(snap.folders, snap.tracks, snap.settings)
    }

    fun restoreBackup(rawJson: String, onDone: (Boolean, String?) -> Unit) {
        val snap = (studioState.value as? UiState.Success)?.data
        if (snap == null) {
            onDone(false, "Studio is still loading.")
            return
        }
        viewModelScope.launch {
            val res = repository.restoreBackupJson(
                userId = currentUserId,
                rawJson = rawJson
            )
            if (res.isSuccess) {
                snap.folders.forEach { if (it.coverFileName.isNotBlank()) localMediaStore.deleteCoverFile(it.coverFileName) }
                snap.tracks.forEach { if (it.coverFileName.isNotBlank()) localMediaStore.deleteCoverFile(it.coverFileName) }
                snap.memos.forEach { localMediaStore.deleteMemoFile(it.audioFileName) }
                onDone(true, null)
                _toastMessage.value = "Backup restored"
            } else {
                onDone(false, "That isn’t a valid backup.")
            }
        }
    }

    suspend fun deleteOwnAccountCascade(
        socialRepo: com.example.data.repository.SocialRepository,
        showcaseRepo: com.example.data.repository.ShowcaseRepository,
        collabRepo: com.example.data.repository.CollabRepository
    ): Result<Unit> {
        val snap = (studioState.value as? UiState.Success)?.data
        return try {
            showcaseRepo.deleteAllReleasesForOwner(currentUserId).getOrThrow()
            collabRepo.cleanupUserCollabData(currentUserId).getOrThrow()
            socialRepo.cleanupAccountSocialData(currentUserId).getOrThrow()
            repository.deleteUserStudioCascade(
                userId = currentUserId,
                knownUsername = snap?.settings?.username.orEmpty()
            ).getOrThrow()
            snap?.folders?.forEach { if (it.coverFileName.isNotBlank()) localMediaStore.deleteCoverFile(it.coverFileName) }
            snap?.tracks?.forEach { if (it.coverFileName.isNotBlank()) localMediaStore.deleteCoverFile(it.coverFileName) }
            snap?.memos?.forEach { localMediaStore.deleteMemoFile(it.audioFileName) }
            snap?.settings?.let {
                if (it.avatarFileName.isNotBlank()) localMediaStore.deleteAvatarFile(it.avatarFileName)
                if (it.bannerFileName.isNotBlank()) localMediaStore.deleteBannerFile(it.bannerFileName)
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    companion object {
        fun sortFolders(list: List<ProjectFolder>, mode: SortMode): List<ProjectFolder> = when (mode) {
            SortMode.CREATED -> list.sortedByDescending { it.createdAt ?: Timestamp(0, 0) }
            SortMode.ALPHA -> list.sortedBy { it.name.lowercase() }
            SortMode.STATUS -> list.sortedByDescending { it.trackStatus().rank }
            SortMode.CUSTOM -> list.sortedBy { it.orderIndex }
            SortMode.MODIFIED -> list.sortedByDescending { it.updatedAt ?: it.createdAt ?: Timestamp(0, 0) }
        }

        fun sortTracks(list: List<TrackItem>, mode: SortMode): List<TrackItem> = when (mode) {
            SortMode.CREATED -> list.sortedByDescending { it.createdAt ?: Timestamp(0, 0) }
            SortMode.ALPHA -> list.sortedBy { it.name.lowercase() }
            SortMode.STATUS -> list.sortedByDescending { it.trackStatus().rank }
            SortMode.CUSTOM -> list.sortedBy { it.orderIndex }
            SortMode.MODIFIED -> list.sortedByDescending { it.updatedAt ?: it.createdAt ?: Timestamp(0, 0) }
        }
    }
}
