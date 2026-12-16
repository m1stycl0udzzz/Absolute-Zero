package com.example.data.repository

import android.content.Context
import com.example.R
import com.example.data.firebase.OperationType
import com.example.data.firebase.handleFirestoreError
import com.example.data.local.GuestStudioStore
import com.example.data.local.ImportedStudioPayload
import com.example.data.local.LocalMediaStore
import com.example.data.model.AvailabilityStatus
import com.example.data.model.BannerModes
import com.example.data.model.LyricVaultItem
import com.example.data.model.ProfileValidation
import com.example.data.model.ProjectFolder
import com.example.data.model.ProjectType
import com.example.data.model.PublicSpotlightFolder
import com.example.data.model.PublicSpotlightTrack
import com.example.data.model.ReleaseTrackEntry
import com.example.data.model.SetlistItem
import com.example.data.model.SongReference
import com.example.data.model.SortMode
import com.example.data.model.TRASH_RETENTION_MS
import com.example.data.model.TrackItem
import com.example.data.model.TrackStatus
import com.example.data.model.UserSettings
import com.example.data.model.VersionHistoryEntry
import com.example.data.model.VersionTrackSnapshot
import com.example.data.model.VoiceMemoItem
import com.example.data.model.folderCollabId
import com.example.data.model.trackCollabId
import com.google.firebase.Firebase
import com.google.firebase.Timestamp
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.FirebaseUser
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
import org.json.JSONArray
import org.json.JSONObject
import java.util.Date

class StudioRepository(
    private val db: FirebaseFirestore,
    private val auth: FirebaseAuth = Firebase.auth,
    private val guestStore: GuestStudioStore? = null
) {
    constructor(context: Context) : this(
        FirebaseFirestore.getInstance(
            context.applicationContext.getString(R.string.firestore_database_id)
        )
    )

    private fun isGuest(userId: String): Boolean =
        guestStore != null && userId == GuestStudioStore.GUEST_UID

    private fun requireSignedIn(): String =
        auth.currentUser?.uid
            ?: throw IllegalStateException("User must be signed in before accessing Firestore.")

    private fun requireSignedInOwner(expectedUserId: String): String {
        val uid = requireSignedIn()
        check(uid == expectedUserId) { "Signed-in user changed; refusing cross-user operation." }
        return uid
    }

    private fun userDoc(userId: String) = db.collection("users").document(userId)
    private fun foldersCol(userId: String) = userDoc(userId).collection("folders")
    private fun folderVersionsCol(ownerId: String, folderId: String) = foldersCol(ownerId).document(folderId).collection("versions")
    private fun tracksCol(userId: String) = userDoc(userId).collection("tracks")
    private fun trackMemosCol(ownerId: String, trackId: String) = tracksCol(ownerId).document(trackId).collection("memos")
    private fun trackVersionsCol(ownerId: String, trackId: String) = tracksCol(ownerId).document(trackId).collection("versions")
    private fun memosCol(userId: String) = userDoc(userId).collection("memos")
    private fun vaultItemsCol(userId: String) = userDoc(userId).collection("vaultItems")
    private fun setlistsCol(userId: String) = userDoc(userId).collection("setlists")
    private fun collabProjectsCol() = db.collection("collabProjects")
    private fun usernamesCol() = db.collection("usernames")

    fun observeSettings(userId: String): Flow<UserSettings?> {
        if (isGuest(userId)) return guestStore!!.settingsFlow
        val path = "users/$userId"
        return userDoc(userId)
            .snapshots()
            .map { snapshot ->
                if (!snapshot.exists()) null
                else snapshot.toObject(UserSettings::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
            }
            .catch { error ->
                val firestoreError = unwrapFirestoreException(error)
                if (firestoreError == null && error is CancellationException) throw error
                if (auth.currentUser?.uid == userId) {
                    handleFirestoreError(firestoreError ?: error, OperationType.GET, path)
                }
                throw error
            }
    }

    fun observeFolders(userId: String): Flow<List<ProjectFolder>> {
        if (isGuest(userId)) return guestStore!!.foldersFlow
        val path = "users/$userId/folders"
        return foldersCol(userId)
            .snapshots()
            .map { snapshot ->
                snapshot.toObjects(ProjectFolder::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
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

    fun observeTracks(userId: String): Flow<List<TrackItem>> {
        if (isGuest(userId)) return guestStore!!.tracksFlow
        val path = "users/$userId/tracks"
        return tracksCol(userId)
            .snapshots()
            .map { snapshot ->
                snapshot.toObjects(TrackItem::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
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

    fun observeMemos(userId: String): Flow<List<VoiceMemoItem>> {
        if (isGuest(userId)) return guestStore!!.memosFlow
        val path = "users/$userId/memos"
        return memosCol(userId)
            .snapshots()
            .map { snapshot ->
                snapshot.toObjects(VoiceMemoItem::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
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

    fun observeTrackMemos(ownerId: String, trackId: String): Flow<List<VoiceMemoItem>> {
        if (ownerId.isBlank() || trackId.isBlank()) return flowOf(emptyList())
        if (isGuest(ownerId)) {
            return guestStore!!.memosFlow.map { list -> list.filter { it.trackId == trackId } }
        }
        val path = "users/$ownerId/tracks/$trackId/memos"
        return trackMemosCol(ownerId, trackId)
            .snapshots()
            .map { snapshot ->
                snapshot.toObjects(VoiceMemoItem::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
            }
            .catch { error ->
                val firestoreError = unwrapFirestoreException(error)
                if (firestoreError == null && error is CancellationException) throw error
                if (auth.currentUser != null) {
                    handleFirestoreError(firestoreError ?: error, OperationType.LIST, path)
                }
                emit(emptyList())
            }
    }

    suspend fun fetchMemosForTrackIds(ownerId: String, trackIds: List<String>): List<VoiceMemoItem> {
        if (ownerId.isBlank()) return emptyList()
        if (isGuest(ownerId)) {
            val ids = trackIds.toSet()
            return guestStore!!.currentSnapshot().memos
                .filter { ids.isEmpty() || it.trackId in ids }
                .sortedByDescending { it.createdAt?.toDate()?.time ?: 0L }
        }
        val combined = mutableListOf<VoiceMemoItem>()
        runCatching {
            val legacySnap = memosCol(ownerId).get().await()
            combined += legacySnap.toObjects(VoiceMemoItem::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
        }
        trackIds.asSequence()
            .map { it.trim() }
            .filter { it.isNotEmpty() }
            .distinct()
            .take(60)
            .forEach { tid ->
                runCatching {
                    val snap = trackMemosCol(ownerId, tid).get().await()
                    combined += snap.toObjects(VoiceMemoItem::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                }
            }
        return combined
            .distinctBy { it.id.ifBlank { "${it.trackId}_${it.name}_${it.durationMs}_${it.audioFileName}" } }
            .sortedByDescending { it.createdAt?.toDate()?.time ?: 0L }
    }

    private fun publicProfilesCol() = db.collection("publicProfiles")

    suspend fun ensureSettingsDocument(userId: String): Result<Unit> {
        if (isGuest(userId)) return Result.success(Unit)
        val docRef = userDoc(userId)
        return try {
            requireSignedInOwner(userId)
            val currentUser = auth.currentUser
                ?: throw IllegalStateException("User must be signed in before accessing Firestore.")
            ensureUserRecordForSlot(db, currentUser).getOrThrow()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, docRef.path)
            Result.failure(e)
        }
    }

    suspend fun updateSettings(userId: String, settings: UserSettings): Result<Unit> {
        if (isGuest(userId)) {
            guestStore!!.saveSettings(
                settings.copy(
                    theme = settings.theme.takeIf { it in listOf("auto", "light", "dark") } ?: "dark",
                    accentMode = settings.accentMode.takeIf { it in listOf("solid", "grad") } ?: "grad",
                    hubSort = SortMode.fromKey(settings.hubSort).key,
                    folderSort = SortMode.fromKey(settings.folderSort).key
                )
            )
            return Result.success(Unit)
        }
        val docRef = userDoc(userId)
        return try {
            requireSignedInOwner(userId)
            val theme = settings.theme.takeIf { it in listOf("auto", "light", "dark") } ?: "dark"
            val accentMode = settings.accentMode.takeIf { it in listOf("solid", "grad") } ?: "grad"
            val hubSort = SortMode.fromKey(settings.hubSort).key
            val folderSort = SortMode.fromKey(settings.folderSort).key
            val payload = mapOf(
                "theme" to theme,
                "fxEnabled" to settings.fxEnabled,
                "fxSpeed" to settings.clampedFxSpeed().toDouble(),
                "accentMode" to accentMode,
                "accentAH" to settings.accentAH.coerceIn(0L, 360L),
                "accentAS" to settings.accentAS.coerceIn(0L, 100L),
                "accentAL" to settings.accentAL.coerceIn(0L, 100L),
                "accentBH" to settings.accentBH.coerceIn(0L, 360L),
                "accentBS" to settings.accentBS.coerceIn(0L, 100L),
                "accentBL" to settings.accentBL.coerceIn(0L, 100L),
                "accentAngleDeg" to settings.accentAngleDeg.coerceIn(0L, 360L),
                "hideStudioMiniCover" to settings.hideStudioMiniCover,
                "hubSort" to hubSort,
                "folderSort" to folderSort,
                "updatedAt" to FieldValue.serverTimestamp()
            )
            try {
                docRef.update(payload).await()
            } catch (e: FirebaseFirestoreException) {
                if (e.code == FirebaseFirestoreException.Code.NOT_FOUND ||
                    e.code == FirebaseFirestoreException.Code.PERMISSION_DENIED
                ) {
                    ensureSettingsDocument(userId).getOrThrow()
                    docRef.update(payload).await()
                } else {
                    throw e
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

    suspend fun saveUserProfile(
        userId: String,
        usernameRaw: String,
        displayNameRaw: String,
        bioRaw: String,
        rolesRaw: String,
        locationRaw: String,
        avatarFileName: String,
        avatarData: String = "",
        bannerMode: String,
        bannerFileName: String,
        bannerData: String = "",
        bannerAH: Long,
        bannerAS: Long,
        bannerAL: Long,
        bannerBH: Long,
        bannerBS: Long,
        bannerBL: Long,
        availabilityStatus: String,
        dawSetupRaw: String,
        socialHandleRaw: String,
        websiteUrlRaw: String,
        pinnedTrackId: String,
        pinnedFolderId: String = "",
        pinnedTrackTitle: String = "",
        pinnedFolderName: String = "",
        showEmailOnProfile: Boolean = false,
        profileUiTheme: String? = null,
        profileThemeMode: String? = null,
        profileThemeAH: Long? = null,
        profileThemeAS: Long? = null,
        profileThemeAL: Long? = null,
        profileThemeBH: Long? = null,
        profileThemeBS: Long? = null,
        profileThemeBL: Long? = null,
        profileThemeAngleDeg: Long? = null,
        displayNameFont: String? = null,
        displayNameColorMode: String? = null,
        displayNameColorAH: Long? = null,
        displayNameColorAS: Long? = null,
        displayNameColorAL: Long? = null,
        displayNameColorBH: Long? = null,
        displayNameColorBS: Long? = null,
        displayNameColorBL: Long? = null
    ): Result<Unit> {
        if (isGuest(userId)) {
            return Result.failure(IllegalStateException("Public profiles are disabled in Guest mode. Sign up to create a profile."))
        }
        val docRef = userDoc(userId)
        var hadClaimOrProfileConflict = false
        var hadTerminatedConflict = false
        var attemptedUsername = ""
        return try {
            val uid = requireSignedInOwner(userId)
            var currentSnap = docRef.get().await()
            if (!currentSnap.exists() ||
                !currentSnap.contains("createdAt") ||
                currentSnap.getTimestamp("createdAt") == null ||
                !currentSnap.contains("theme") ||
                !currentSnap.contains("hubSort")
            ) {
                ensureSettingsDocument(uid).getOrThrow()
                currentSnap = docRef.get().await()
            }
            val previousUsername = if (currentSnap.exists()) {
                currentSnap.getString("username").orEmpty().trim().lowercase()
            } else {
                ""
            }
            ProfileValidation.validateUsername(usernameRaw)?.let { throw IllegalArgumentException(it) }
            ProfileValidation.validateDisplayName(displayNameRaw)?.let { throw IllegalArgumentException(it) }

            val cleanUsername = ProfileValidation.normalizeUsername(usernameRaw).take(20)
            attemptedUsername = cleanUsername
            val cleanDisplayName = displayNameRaw.trim().take(40)
            val rawCurrentEmail = auth.currentUser?.email.orEmpty().ifBlank {
                currentSnap.getString("email").orEmpty()
            }
            val cleanEmail = ProfileValidation.normalizeEmail(rawCurrentEmail)
                .take(120)
                .takeIf { ProfileValidation.validateEmail(it) == null }
                .orEmpty()

            // Enforce unique username in /usernames directory & /publicProfiles (reclaiming orphaned claims/profiles)
            val usernameClaimRef = usernamesCol().document(cleanUsername)
            val existingClaim = runCatching { usernameClaimRef.get().await() }.getOrNull()
            if (existingClaim != null && existingClaim.exists() && existingClaim.getString("userId") != uid) {
                hadClaimOrProfileConflict = true
                if (existingClaim.getBoolean("terminated") == true) {
                    hadTerminatedConflict = true
                }
            }
            val existingOwnerSnap = publicProfilesCol()
                .whereEqualTo("username", cleanUsername)
                .limit(5)
                .get()
                .await()
            val stalePublicDocs = existingOwnerSnap.documents.filter { it.id != uid }
            if (stalePublicDocs.isNotEmpty()) {
                hadClaimOrProfileConflict = true
            }

            val safeBannerMode = bannerMode.takeIf {
                it in listOf(BannerModes.SOLID, BannerModes.GRADIENT, BannerModes.MEDIA)
            } ?: BannerModes.GRADIENT
            val safeAvailability = AvailabilityStatus.fromKey(availabilityStatus).key
            val safePinned = pinnedTrackId.trim().take(128).takeIf {
                it.isEmpty() || it.matches(Regex("^[a-zA-Z0-9_\\-]+$"))
            } ?: ""
            val safePinnedFolder = pinnedFolderId.trim().take(128).takeIf {
                it.isEmpty() || it.matches(Regex("^[a-zA-Z0-9_\\-]+$"))
            } ?: ""
            val safePinnedTrackTitle = if (safePinned.isEmpty()) "" else pinnedTrackTitle.trim().take(80)
            val safePinnedFolderName = if (safePinnedFolder.isEmpty()) "" else pinnedFolderName.trim().take(80)

            val cleanBio = bioRaw.trim().take(300)
            val cleanRoles = rolesRaw.trim().take(200)
            val cleanLocation = locationRaw.trim().take(80)
            val cleanDaw = dawSetupRaw.trim().take(100)
            val cleanSocial = socialHandleRaw.trim().take(80)
            val cleanWebsite = websiteUrlRaw.trim().take(160)
            val safeBannerAH = bannerAH.coerceIn(0L, 360L)
            val safeBannerAS = bannerAS.coerceIn(0L, 100L)
            val safeBannerAL = bannerAL.coerceIn(0L, 100L)
            val safeBannerBH = bannerBH.coerceIn(0L, 360L)
            val safeBannerBS = bannerBS.coerceIn(0L, 100L)
            val safeBannerBL = bannerBL.coerceIn(0L, 100L)

            val safeAvatarData = avatarData.take(240000)
            val safeBannerData = if (safeBannerMode == BannerModes.MEDIA) bannerData.take(240000) else ""

            val resolvedUiTheme = (profileUiTheme ?: currentSnap.getString("profileUiTheme").orEmpty())
                .takeIf { it in listOf("", "dark", "light") } ?: ""
            val resolvedThemeMode = (profileThemeMode ?: currentSnap.getString("profileThemeMode").orEmpty())
                .takeIf { it in listOf("", "solid", "grad") } ?: ""
            val resolvedThemeAH = (profileThemeAH ?: currentSnap.getLong("profileThemeAH") ?: 222L).coerceIn(0L, 360L)
            val resolvedThemeAS = (profileThemeAS ?: currentSnap.getLong("profileThemeAS") ?: 88L).coerceIn(0L, 100L)
            val resolvedThemeAL = (profileThemeAL ?: currentSnap.getLong("profileThemeAL") ?: 38L).coerceIn(0L, 100L)
            val resolvedThemeBH = (profileThemeBH ?: currentSnap.getLong("profileThemeBH") ?: 198L).coerceIn(0L, 360L)
            val resolvedThemeBS = (profileThemeBS ?: currentSnap.getLong("profileThemeBS") ?: 94L).coerceIn(0L, 100L)
            val resolvedThemeBL = (profileThemeBL ?: currentSnap.getLong("profileThemeBL") ?: 64L).coerceIn(0L, 100L)
            val resolvedThemeAngle = (profileThemeAngleDeg ?: currentSnap.getLong("profileThemeAngleDeg") ?: 135L).coerceIn(0L, 360L)
            val resolvedNameFont = (displayNameFont ?: currentSnap.getString("displayNameFont").orEmpty())
                .trim().lowercase()
                .takeIf { it in VALID_DISPLAY_NAME_FONTS } ?: "default"
            val resolvedNameColorMode = (displayNameColorMode ?: currentSnap.getString("displayNameColorMode").orEmpty())
                .takeIf { it in listOf("", "solid", "grad") } ?: ""
            val resolvedNameColorAH = (displayNameColorAH ?: currentSnap.getLong("displayNameColorAH") ?: 222L).coerceIn(0L, 360L)
            val resolvedNameColorAS = (displayNameColorAS ?: currentSnap.getLong("displayNameColorAS") ?: 88L).coerceIn(0L, 100L)
            val resolvedNameColorAL = (displayNameColorAL ?: currentSnap.getLong("displayNameColorAL") ?: 60L).coerceIn(0L, 100L)
            val resolvedNameColorBH = (displayNameColorBH ?: currentSnap.getLong("displayNameColorBH") ?: 198L).coerceIn(0L, 360L)
            val resolvedNameColorBS = (displayNameColorBS ?: currentSnap.getLong("displayNameColorBS") ?: 94L).coerceIn(0L, 100L)
            val resolvedNameColorBL = (displayNameColorBL ?: currentSnap.getLong("displayNameColorBL") ?: 70L).coerceIn(0L, 100L)
            val existingCustomStatus = currentSnap.getString("customStatusText").orEmpty().trim().take(120)
            val existingCustomEmoji = currentSnap.getString("customStatusEmoji").orEmpty().trim().take(8)
            val existingCustomExpires = (currentSnap.getLong("customStatusExpiresAtMs") ?: 0L).coerceAtLeast(0L)

            val pubRef = publicProfilesCol().document(uid)
            val pubExists = pubRef.get().await().exists()

            val batch = db.batch()
            batch.update(
                docRef,
                mapOf(
                    "email" to cleanEmail,
                    "username" to cleanUsername,
                    "displayName" to cleanDisplayName,
                    "profileSetupDone" to true,
                    "bio" to cleanBio,
                    "roles" to cleanRoles,
                    "location" to cleanLocation,
                    "avatarFileName" to avatarFileName.take(200),
                    "avatarData" to safeAvatarData,
                    "bannerMode" to safeBannerMode,
                    "bannerFileName" to bannerFileName.take(200),
                    "bannerData" to safeBannerData,
                    "bannerAH" to safeBannerAH,
                    "bannerAS" to safeBannerAS,
                    "bannerAL" to safeBannerAL,
                    "bannerBH" to safeBannerBH,
                    "bannerBS" to safeBannerBS,
                    "bannerBL" to safeBannerBL,
                    "availabilityStatus" to safeAvailability,
                    "dawSetup" to cleanDaw,
                    "socialHandle" to cleanSocial,
                    "websiteUrl" to cleanWebsite,
                    "showEmailOnProfile" to showEmailOnProfile,
                    "pinnedTrackId" to safePinned,
                    "pinnedFolderId" to safePinnedFolder,
                    "profileUiTheme" to resolvedUiTheme,
                    "profileThemeMode" to resolvedThemeMode,
                    "profileThemeAH" to resolvedThemeAH,
                    "profileThemeAS" to resolvedThemeAS,
                    "profileThemeAL" to resolvedThemeAL,
                    "profileThemeBH" to resolvedThemeBH,
                    "profileThemeBS" to resolvedThemeBS,
                    "profileThemeBL" to resolvedThemeBL,
                    "profileThemeAngleDeg" to resolvedThemeAngle,
                    "displayNameFont" to resolvedNameFont,
                    "displayNameColorMode" to resolvedNameColorMode,
                    "displayNameColorAH" to resolvedNameColorAH,
                    "displayNameColorAS" to resolvedNameColorAS,
                    "displayNameColorAL" to resolvedNameColorAL,
                    "displayNameColorBH" to resolvedNameColorBH,
                    "displayNameColorBS" to resolvedNameColorBS,
                    "displayNameColorBL" to resolvedNameColorBL,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )
            val pubEmailValue = if (showEmailOnProfile &&
                cleanEmail.isNotBlank() &&
                !cleanEmail.endsWith("@users.absolutezero.app", ignoreCase = true)
            ) cleanEmail else ""
            val pubFields = mutableMapOf<String, Any>(
                "username" to cleanUsername,
                "displayName" to cleanDisplayName,
                "bio" to cleanBio,
                "roles" to cleanRoles,
                "location" to cleanLocation,
                "availabilityStatus" to safeAvailability,
                "dawSetup" to cleanDaw,
                "socialHandle" to cleanSocial,
                "websiteUrl" to cleanWebsite,
                "showEmailOnProfile" to showEmailOnProfile,
                "publicEmail" to pubEmailValue,
                "avatarData" to safeAvatarData,
                "bannerMode" to safeBannerMode,
                "bannerData" to safeBannerData,
                "bannerAH" to safeBannerAH,
                "bannerAS" to safeBannerAS,
                "bannerAL" to safeBannerAL,
                "bannerBH" to safeBannerBH,
                "bannerBS" to safeBannerBS,
                "bannerBL" to safeBannerBL,
                "pinnedTrackId" to safePinned,
                "pinnedTrackTitle" to safePinnedTrackTitle,
                "pinnedFolderId" to safePinnedFolder,
                "pinnedFolderName" to safePinnedFolderName,
                "profileUiTheme" to resolvedUiTheme,
                "profileThemeMode" to resolvedThemeMode,
                "profileThemeAH" to resolvedThemeAH,
                "profileThemeAS" to resolvedThemeAS,
                "profileThemeAL" to resolvedThemeAL,
                "profileThemeBH" to resolvedThemeBH,
                "profileThemeBS" to resolvedThemeBS,
                "profileThemeBL" to resolvedThemeBL,
                "profileThemeAngleDeg" to resolvedThemeAngle,
                "displayNameFont" to resolvedNameFont,
                "displayNameColorMode" to resolvedNameColorMode,
                "displayNameColorAH" to resolvedNameColorAH,
                "displayNameColorAS" to resolvedNameColorAS,
                "displayNameColorAL" to resolvedNameColorAL,
                "displayNameColorBH" to resolvedNameColorBH,
                "displayNameColorBS" to resolvedNameColorBS,
                "displayNameColorBL" to resolvedNameColorBL,
                "discoverable" to true,
                "updatedAt" to FieldValue.serverTimestamp()
            )
            if (pubExists) {
                batch.update(pubRef, pubFields)
            } else {
                pubFields["userId"] = uid
                pubFields["customStatusText"] = existingCustomStatus
                pubFields["customStatusEmoji"] = existingCustomEmoji
                pubFields["customStatusExpiresAtMs"] = existingCustomExpires
                pubFields["createdAt"] = FieldValue.serverTimestamp()
                batch.set(pubRef, pubFields)
            }
            for (stalePub in stalePublicDocs) {
                val staleTrackSpot = stalePub.reference.collection("spotlights").document("track")
                val staleFolderSpot = stalePub.reference.collection("spotlights").document("folder")
                if (runCatching { staleTrackSpot.get().await().exists() }.getOrDefault(false)) {
                    batch.delete(staleTrackSpot)
                }
                if (runCatching { staleFolderSpot.get().await().exists() }.getOrDefault(false)) {
                    batch.delete(staleFolderSpot)
                }
                batch.delete(stalePub.reference)
            }
            val claimEmail = cleanEmail.ifBlank { ProfileValidation.syntheticAuthEmail(cleanUsername) }
            if (existingClaim != null && existingClaim.exists()) {
                if (existingClaim.getString("userId") == uid) {
                    batch.update(
                        usernameClaimRef,
                        mapOf(
                            "authEmail" to claimEmail,
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                    )
                } else {
                    batch.update(
                        usernameClaimRef,
                        mapOf(
                            "userId" to uid,
                            "authEmail" to claimEmail,
                            "terminated" to false,
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                    )
                }
            } else {
                batch.set(
                    usernameClaimRef,
                    mapOf(
                        "userId" to uid,
                        "username" to cleanUsername,
                        "authEmail" to claimEmail,
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
            }
            if (previousUsername.isNotBlank() && previousUsername != cleanUsername) {
                val prevClaimRef = usernamesCol().document(previousUsername)
                val prevClaimSnap = runCatching { prevClaimRef.get().await() }.getOrNull()
                if (prevClaimSnap?.exists() == true && prevClaimSnap.getString("userId") == uid) {
                    batch.delete(prevClaimRef)
                }
            }
            batch.commit().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            val fsCode = unwrapFirestoreException(e)?.code
            if (hadClaimOrProfileConflict &&
                (fsCode == FirebaseFirestoreException.Code.PERMISSION_DENIED || fsCode == FirebaseFirestoreException.Code.ABORTED)
            ) {
                val msg = if (hadTerminatedConflict) {
                    "Username @$attemptedUsername belonged to a terminated account and is permanently unavailable unless released by the app owner."
                } else {
                    "Username @$attemptedUsername is already taken."
                }
                Result.failure(IllegalArgumentException(msg))
            } else {
                handleFirestoreError(e, OperationType.UPDATE, docRef.path)
                Result.failure(e)
            }
        }
    }

    suspend fun syncPinnedSpotlights(
        userId: String,
        track: TrackItem?,
        trackFolderName: String,
        folder: ProjectFolder?,
        folderTracks: List<TrackItem>
    ): Result<Unit> {
        if (isGuest(userId)) return Result.success(Unit)
        val pubRef = publicProfilesCol().document(userId)
        val trackSpotlightRef = pubRef.collection("spotlights").document("track")
        val folderSpotlightRef = pubRef.collection("spotlights").document("folder")
        return try {
            val uid = requireSignedInOwner(userId)
            val batch = db.batch()
            var hasOps = false

            if (track != null && track.id.isNotBlank()) {
                val existingSpotSnap = runCatching { trackSpotlightRef.get().await() }.getOrNull()
                val samePinnedTrack = existingSpotSnap?.exists() == true &&
                    existingSpotSnap.getString("trackId") == track.id
                val existingAudioData = if (samePinnedTrack) {
                    existingSpotSnap?.getString("audioPreviewData").orEmpty().take(700_000)
                } else ""
                val existingAudioFile = if (samePinnedTrack) {
                    existingSpotSnap?.getString("audioPreviewFileName").orEmpty().take(200)
                } else ""
                val existingAudioDuration = if (samePinnedTrack) {
                    (existingSpotSnap?.getLong("audioPreviewDurationMs") ?: 0L).coerceIn(0L, 180_000L)
                } else 0L
                val trackPayload = mapOf(
                    "userId" to uid,
                    "trackId" to track.id,
                    "folderId" to track.folderId,
                    "folderName" to trackFolderName.trim().take(80),
                    "name" to track.name.trim().ifEmpty { "Untitled" }.take(80),
                    "genre" to track.genre.trim().take(200),
                    "bpm" to sanitizeBpm(track.bpm),
                    "mood" to track.mood.trim().take(120),
                    "status" to track.trackStatus().label,
                    "lyrics" to track.lyrics.take(30000),
                    "coverData" to track.coverData.take(240000),
                    "audioPreviewData" to existingAudioData,
                    "audioPreviewFileName" to existingAudioFile,
                    "audioPreviewDurationMs" to existingAudioDuration,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
                batch.set(trackSpotlightRef, trackPayload)
                hasOps = true
            } else {
                if (runCatching { trackSpotlightRef.get().await().exists() }.getOrDefault(false)) {
                    batch.delete(trackSpotlightRef)
                    hasOps = true
                }
            }

            if (folder != null && folder.id.isNotBlank()) {
                val trackMaps = folderTracks
                    .sortedBy { it.orderIndex }
                    .take(50)
                    .map { t ->
                        ReleaseTrackEntry(
                            trackId = t.id,
                            folderId = t.folderId,
                            name = t.name,
                            genre = t.genre,
                            bpm = sanitizeBpm(t.bpm),
                            mood = t.mood,
                            status = t.trackStatus().label,
                            lyrics = t.lyrics,
                            coverData = t.coverData,
                            orderIndex = t.orderIndex
                        ).toMap()
                    }
                val folderPayload = mapOf(
                    "userId" to uid,
                    "folderId" to folder.id,
                    "type" to ProjectType.fromKey(folder.type).key,
                    "name" to folder.name.trim().ifEmpty { "Untitled" }.take(80),
                    "genre" to folder.genre.trim().take(200),
                    "mood" to folder.mood.trim().take(120),
                    "status" to folder.trackStatus().label,
                    "notes" to folder.notes.trim().take(2000),
                    "coverData" to folder.coverData.take(240000),
                    "tracks" to trackMaps,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
                batch.set(folderSpotlightRef, folderPayload)
                hasOps = true
            } else {
                if (runCatching { folderSpotlightRef.get().await().exists() }.getOrDefault(false)) {
                    batch.delete(folderSpotlightRef)
                    hasOps = true
                }
            }

            if (runCatching { pubRef.get().await().exists() }.getOrDefault(false)) {
                batch.update(
                    pubRef,
                    mapOf(
                        "pinnedTrackId" to (track?.id ?: ""),
                        "pinnedTrackTitle" to (track?.name?.trim()?.take(80) ?: ""),
                        "pinnedFolderId" to (folder?.id ?: ""),
                        "pinnedFolderName" to (folder?.name?.trim()?.take(80) ?: ""),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
                hasOps = true
            }

            if (hasOps) {
                batch.commit().await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, pubRef.path)
            Result.failure(e)
        }
    }

    suspend fun updateSpotlightTrackAudioPreview(
        userId: String,
        audioData: String,
        fileName: String,
        durationMs: Long
    ): Result<Unit> {
        if (isGuest(userId)) {
            return Result.failure(IllegalStateException("Spotlight audio is disabled in Guest mode."))
        }
        val trackSpotlightRef = publicProfilesCol().document(userId)
            .collection("spotlights").document("track")
        return try {
            requireSignedInOwner(userId)
            val snap = trackSpotlightRef.get().await()
            if (!snap.exists()) {
                return Result.failure(IllegalStateException("Pin a song to your Spotlight in Edit Profile first."))
            }
            val cleanData = audioData.take(700_000)
            val cleanFile = if (cleanData.isEmpty()) "" else fileName.trim().take(200)
            val cleanDuration = if (cleanData.isEmpty()) 0L else durationMs.coerceIn(0L, 180_000L)
            trackSpotlightRef.update(
                mapOf(
                    "audioPreviewData" to cleanData,
                    "audioPreviewFileName" to cleanFile,
                    "audioPreviewDurationMs" to cleanDuration,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, trackSpotlightRef.path)
            Result.failure(e)
        }
    }



    suspend fun updateAvailabilityStatus(userId: String, status: AvailabilityStatus): Result<Unit> {
        if (isGuest(userId)) {
            return Result.failure(IllegalStateException("Social availability is disabled in Guest mode."))
        }
        val docRef = userDoc(userId)
        return try {
            val uid = requireSignedInOwner(userId)
            writeAvailabilityStatusForSlot(db, uid, status).getOrThrow()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, docRef.path)
            Result.failure(e)
        }
    }

    suspend fun updateCustomStatus(
        userId: String,
        statusText: String,
        statusEmoji: String = "",
        expiresAtMs: Long
    ): Result<Unit> {
        if (isGuest(userId)) {
            val cleanText = statusText.trim().take(120)
            val cleanEmoji = statusEmoji.trim().take(8)
            val safeExpiry = if (cleanText.isEmpty() && cleanEmoji.isEmpty()) 0L else expiresAtMs.coerceAtLeast(0L)
            val cur = guestStore!!.currentSnapshot().settings
            guestStore.saveSettings(
                cur.copy(
                    customStatusText = cleanText,
                    customStatusEmoji = cleanEmoji,
                    customStatusExpiresAtMs = safeExpiry
                )
            )
            return Result.success(Unit)
        }
        val docRef = userDoc(userId)
        return try {
            val uid = requireSignedInOwner(userId)
            val cleanText = statusText.trim().take(120)
            val cleanEmoji = statusEmoji.trim().take(8)
            val safeExpiry = if (cleanText.isEmpty() && cleanEmoji.isEmpty()) 0L else expiresAtMs.coerceAtLeast(0L)
            val pubRef = publicProfilesCol().document(uid)
            suspend fun commitCustomStatus() {
                val pubExists = runCatching { pubRef.get().await().exists() }.getOrDefault(false)
                val batch = db.batch()
                batch.update(
                    docRef,
                    mapOf(
                        "customStatusText" to cleanText,
                        "customStatusEmoji" to cleanEmoji,
                        "customStatusExpiresAtMs" to safeExpiry,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
                if (pubExists) {
                    batch.update(
                        pubRef,
                        mapOf(
                            "customStatusText" to cleanText,
                            "customStatusEmoji" to cleanEmoji,
                            "customStatusExpiresAtMs" to safeExpiry,
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                    )
                }
                batch.commit().await()
            }
            try {
                commitCustomStatus()
            } catch (e: FirebaseFirestoreException) {
                if (e.code == FirebaseFirestoreException.Code.NOT_FOUND ||
                    e.code == FirebaseFirestoreException.Code.PERMISSION_DENIED
                ) {
                    ensureSettingsDocument(uid).getOrThrow()
                    commitCustomStatus()
                } else {
                    throw e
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

    suspend fun createFolder(
        userId: String,
        type: ProjectType,
        name: String,
        genre: String,
        mood: String,
        targetDate: String,
        notes: String,
        coverFileName: String,
        coverData: String = "",
        orderIndex: Long
    ): Result<String> {
        if (isGuest(userId)) {
            val safeName = name.trim().ifEmpty { "Untitled ${type.singularLabel}" }.take(80)
            val id = guestStore!!.saveFolder(
                ProjectFolder(
                    userId = userId,
                    type = type.key,
                    name = safeName,
                    genre = genre.trim().take(200),
                    mood = mood.trim().take(120),
                    targetDate = targetDate.trim().take(40),
                    notes = notes.trim().take(2000),
                    status = TrackStatus.IDEA.label,
                    coverFileName = coverFileName.take(200),
                    coverData = coverData.take(240000),
                    orderIndex = orderIndex.coerceIn(0L, 100000L)
                )
            )
            return Result.success(id)
        }
        val docRef = foldersCol(userId).document()
        return try {
            val uid = requireSignedInOwner(userId)
            val safeName = name.trim().ifEmpty { "Untitled ${type.singularLabel}" }.take(80)
            val payload = mapOf(
                "userId" to uid,
                "type" to type.key,
                "name" to safeName,
                "genre" to genre.trim().take(200),
                "mood" to mood.trim().take(120),
                "targetDate" to targetDate.trim().take(40),
                "notes" to notes.trim().take(2000),
                "status" to TrackStatus.IDEA.label,
                "coverFileName" to coverFileName.take(200),
                "coverData" to coverData.take(240000),
                "orderIndex" to orderIndex.coerceIn(0L, 100000L),
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            docRef.set(payload).await()
            Result.success(docRef.id)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, docRef.path)
            Result.failure(e)
        }
    }

    suspend fun updateFolder(
        ownerId: String,
        folderId: String,
        name: String,
        genre: String,
        mood: String,
        targetDate: String,
        notes: String,
        coverFileName: String,
        coverData: String = ""
    ): Result<Unit> {
        if (isGuest(ownerId)) {
            val existing = guestStore!!.currentSnapshot().folders.firstOrNull { it.id == folderId }
                ?: return Result.failure(IllegalArgumentException("Folder not found."))
            guestStore.saveFolder(
                existing.copy(
                    name = name.trim().ifEmpty { "Untitled" }.take(80),
                    genre = genre.trim().take(200),
                    mood = mood.trim().take(120),
                    targetDate = targetDate.trim().take(40),
                    notes = notes.trim().take(2000),
                    coverFileName = coverFileName.take(200),
                    coverData = coverData.take(240000)
                )
            )
            return Result.success(Unit)
        }
        val docRef = foldersCol(ownerId).document(folderId)
        return try {
            requireSignedIn()
            require(folderId.isNotBlank()) { "Folder ID must not be blank." }
            val safeName = name.trim().ifEmpty { "Untitled" }.take(80)
            docRef.update(
                mapOf(
                    "name" to safeName,
                    "genre" to genre.trim().take(200),
                    "mood" to mood.trim().take(120),
                    "targetDate" to targetDate.trim().take(40),
                    "notes" to notes.trim().take(2000),
                    "coverFileName" to coverFileName.take(200),
                    "coverData" to coverData.take(240000),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            runCatching {
                val collabRef = collabProjectsCol().document(folderCollabId(ownerId, folderId))
                if (collabRef.get().await().exists()) {
                    collabRef.update(
                        mapOf(
                            "title" to safeName,
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                    ).await()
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

    suspend fun updateFolderNotesAsWriter(
        ownerId: String,
        folderId: String,
        notes: String
    ): Result<Unit> {
        if (isGuest(ownerId)) {
            val existing = guestStore!!.currentSnapshot().folders.firstOrNull { it.id == folderId }
                ?: return Result.failure(IllegalArgumentException("Folder not found."))
            guestStore.saveFolder(existing.copy(notes = notes.trim().take(2000)))
            return Result.success(Unit)
        }
        val docRef = foldersCol(ownerId).document(folderId)
        return try {
            requireSignedIn()
            require(folderId.isNotBlank()) { "Folder ID must not be blank." }
            docRef.update(
                mapOf(
                    "notes" to notes.trim().take(2000),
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

    suspend fun updateFolderCover(
        ownerId: String,
        folderId: String,
        coverFileName: String,
        coverData: String = ""
    ): Result<Unit> {
        if (isGuest(ownerId)) {
            val existing = guestStore!!.currentSnapshot().folders.firstOrNull { it.id == folderId }
                ?: return Result.failure(IllegalArgumentException("Folder not found."))
            guestStore.saveFolder(
                existing.copy(
                    coverFileName = coverFileName.take(200),
                    coverData = coverData.take(240000)
                )
            )
            return Result.success(Unit)
        }
        val docRef = foldersCol(ownerId).document(folderId)
        return try {
            requireSignedIn()
            require(folderId.isNotBlank()) { "Folder ID must not be blank." }
            docRef.update(
                mapOf(
                    "coverFileName" to coverFileName.take(200),
                    "coverData" to coverData.take(240000),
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

    suspend fun updateFolderStatus(ownerId: String, folderId: String, status: TrackStatus): Result<Unit> {
        if (isGuest(ownerId)) {
            val existing = guestStore!!.currentSnapshot().folders.firstOrNull { it.id == folderId }
                ?: return Result.failure(IllegalArgumentException("Folder not found."))
            guestStore.saveFolder(existing.copy(status = status.label))
            return Result.success(Unit)
        }
        val docRef = foldersCol(ownerId).document(folderId)
        return try {
            requireSignedIn()
            require(folderId.isNotBlank()) { "Folder ID must not be blank." }
            docRef.update(
                mapOf(
                    "status" to status.label,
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

    suspend fun upgradeFolderType(ownerId: String, folderId: String, newType: ProjectType): Result<Unit> {
        if (isGuest(ownerId)) {
            val existing = guestStore!!.currentSnapshot().folders.firstOrNull { it.id == folderId }
                ?: return Result.failure(IllegalArgumentException("Folder not found."))
            guestStore.saveFolder(existing.copy(type = newType.key))
            return Result.success(Unit)
        }
        val docRef = foldersCol(ownerId).document(folderId)
        return try {
            requireSignedIn()
            require(folderId.isNotBlank()) { "Folder ID must not be blank." }
            docRef.update(
                mapOf(
                    "type" to newType.key,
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

    suspend fun reorderFolders(userId: String, orderedIds: List<String>): Result<Unit> {
        if (isGuest(userId)) {
            val rankMap = orderedIds.withIndex().associate { it.value to it.index.toLong().coerceIn(0L, 100000L) }
            guestStore!!.update { s ->
                s.copy(
                    folders = s.folders.map { f ->
                        val nextIdx = rankMap[f.id]
                        if (nextIdx != null) f.copy(orderIndex = nextIdx) else f
                    }
                )
            }
            return Result.success(Unit)
        }
        return try {
            requireSignedInOwner(userId)
            if (orderedIds.isEmpty()) return Result.success(Unit)
            val batch = db.batch()
            orderedIds.forEachIndexed { idx, id ->
                batch.update(
                    foldersCol(userId).document(id),
                    mapOf(
                        "orderIndex" to idx.toLong().coerceIn(0L, 100000L),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
            }
            batch.commit().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, "users/$userId/folders")
            Result.failure(e)
        }
    }

    suspend fun trashFolder(userId: String, folderId: String): Result<Unit> {
        if (isGuest(userId)) {
            guestStore!!.trashFolder(folderId)
            return Result.success(Unit)
        }
        val folderRef = foldersCol(userId).document(folderId)
        return try {
            requireSignedInOwner(userId)
            val nowMs = System.currentTimeMillis()
            val tracksSnap = tracksCol(userId).whereEqualTo("folderId", folderId).get().await()
            val batch = db.batch()
            batch.update(
                folderRef,
                mapOf(
                    "trashed" to true,
                    "trashedAtMs" to nowMs,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )
            tracksSnap.documents.forEach { tDoc ->
                if (tDoc.getBoolean("trashed") != true) {
                    batch.update(
                        tDoc.reference,
                        mapOf(
                            "trashed" to true,
                            "trashedAtMs" to nowMs,
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                    )
                }
            }
            batch.commit().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, folderRef.path)
            Result.failure(e)
        }
    }

    suspend fun restoreFolder(userId: String, folderId: String): Result<Unit> {
        if (isGuest(userId)) {
            guestStore!!.restoreFolder(folderId)
            return Result.success(Unit)
        }
        val folderRef = foldersCol(userId).document(folderId)
        return try {
            requireSignedInOwner(userId)
            val fSnap = folderRef.get().await()
            val folderTrashTime = fSnap.getLong("trashedAtMs") ?: 0L
            val tracksSnap = tracksCol(userId).whereEqualTo("folderId", folderId).get().await()
            val batch = db.batch()
            batch.update(
                folderRef,
                mapOf(
                    "trashed" to false,
                    "trashedAtMs" to 0L,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )
            tracksSnap.documents.forEach { tDoc ->
                if (tDoc.getBoolean("trashed") == true) {
                    val tTime = tDoc.getLong("trashedAtMs") ?: 0L
                    if (folderTrashTime <= 0L || kotlin.math.abs(tTime - folderTrashTime) <= 5_000L) {
                        batch.update(
                            tDoc.reference,
                            mapOf(
                                "trashed" to false,
                                "trashedAtMs" to 0L,
                                "updatedAt" to FieldValue.serverTimestamp()
                            )
                        )
                    }
                }
            }
            batch.commit().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, folderRef.path)
            Result.failure(e)
        }
    }

    suspend fun deleteFolderCascade(userId: String, folderId: String): Result<Unit> {
        if (isGuest(userId)) {
            guestStore!!.deleteFolder(folderId)
            return Result.success(Unit)
        }
        val folderRef = foldersCol(userId).document(folderId)
        return try {
            requireSignedInOwner(userId)
            val tracksSnap = tracksCol(userId).whereEqualTo("folderId", folderId).get().await()
            val batch = db.batch()
            tracksSnap.documents.forEach { trackDoc ->
                val memosSnap = memosCol(userId).whereEqualTo("trackId", trackDoc.id).get().await()
                memosSnap.documents.forEach { memoDoc ->
                    batch.delete(memoDoc.reference)
                }
                val trackMemosSnap = runCatching { trackMemosCol(userId, trackDoc.id).get().await() }.getOrNull()
                trackMemosSnap?.documents?.forEach { memoDoc ->
                    batch.delete(memoDoc.reference)
                }
                val trackVersSnap = runCatching { trackVersionsCol(userId, trackDoc.id).get().await() }.getOrNull()
                trackVersSnap?.documents?.forEach { verDoc ->
                    batch.delete(verDoc.reference)
                }
                val tCollabRef = collabProjectsCol().document(trackCollabId(userId, trackDoc.id))
                if (runCatching { tCollabRef.get().await().exists() }.getOrDefault(false)) {
                    batch.delete(tCollabRef)
                }
                batch.delete(trackDoc.reference)
            }
            val folderVersSnap = runCatching { folderVersionsCol(userId, folderId).get().await() }.getOrNull()
            folderVersSnap?.documents?.forEach { verDoc ->
                batch.delete(verDoc.reference)
            }
            val fCollabRef = collabProjectsCol().document(folderCollabId(userId, folderId))
            if (runCatching { fCollabRef.get().await().exists() }.getOrDefault(false)) {
                batch.delete(fCollabRef)
            }
            batch.delete(folderRef)
            batch.commit().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, folderRef.path)
            Result.failure(e)
        }
    }

    suspend fun createTrack(
        ownerId: String,
        folderId: String,
        name: String,
        genre: String,
        bpm: Long,
        mood: String,
        coverFileName: String,
        coverData: String = "",
        orderIndex: Long,
        lyrics: String = "",
        notes: String = "",
        status: TrackStatus = TrackStatus.IDEA
    ): Result<String> {
        if (isGuest(ownerId)) {
            require(folderId.isNotBlank()) { "Parent folderId must not be blank." }
            val safeName = name.trim().ifEmpty { "Untitled" }.take(80)
            val id = guestStore!!.saveTrack(
                TrackItem(
                    userId = ownerId,
                    folderId = folderId,
                    name = safeName,
                    genre = genre.trim().take(200),
                    bpm = sanitizeBpm(bpm),
                    mood = mood.trim().take(120),
                    status = status.label,
                    lyrics = lyrics.take(30000),
                    notes = notes.take(5000),
                    coverFileName = coverFileName.take(200),
                    coverData = coverData.take(240000),
                    orderIndex = orderIndex.coerceIn(0L, 100000L)
                )
            )
            return Result.success(id)
        }
        val docRef = tracksCol(ownerId).document()
        return try {
            requireSignedIn()
            require(folderId.isNotBlank()) { "Parent folderId must not be blank." }
            val safeName = name.trim().ifEmpty { "Untitled" }.take(80)
            val folderRef = foldersCol(ownerId).document(folderId)
            val folderSnap = runCatching { folderRef.get().await() }.getOrNull()
            val parentFolder = folderSnap?.toObject(ProjectFolder::class.java)
            val collabUids = parentFolder?.collaboratorUids.orEmpty()
            val collabRoles = parentFolder?.collabRoles.orEmpty()

            val payload = mutableMapOf<String, Any>(
                "userId" to ownerId,
                "folderId" to folderId,
                "name" to safeName,
                "genre" to genre.trim().take(200),
                "bpm" to sanitizeBpm(bpm),
                "mood" to mood.trim().take(120),
                "status" to status.label,
                "lyrics" to lyrics.take(30000),
                "notes" to notes.take(5000),
                "coverFileName" to coverFileName.take(200),
                "coverData" to coverData.take(240000),
                "orderIndex" to orderIndex.coerceIn(0L, 100000L),
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            if (collabUids.isNotEmpty()) {
                payload["collaboratorUids"] = collabUids
                payload["collabRoles"] = collabRoles
            }

            val folderCollabRef = collabProjectsCol().document(folderCollabId(ownerId, folderId))
            val folderCollabExists = runCatching { folderCollabRef.get().await().exists() }.getOrDefault(false)

            val batch = db.batch()
            batch.set(docRef, payload)
            if (folderSnap?.exists() == true) {
                batch.update(folderRef, mapOf("updatedAt" to FieldValue.serverTimestamp()))
            }
            if (folderCollabExists) {
                batch.update(
                    folderCollabRef,
                    mapOf(
                        "trackIds" to FieldValue.arrayUnion(docRef.id),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
            }
            batch.commit().await()
            Result.success(docRef.id)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, docRef.path)
            Result.failure(e)
        }
    }

    suspend fun updateTrackDetails(
        ownerId: String,
        trackId: String,
        targetFolderId: String,
        name: String,
        genre: String,
        bpm: Long,
        mood: String,
        coverFileName: String,
        coverData: String = "",
        orderIndex: Long
    ): Result<Unit> {
        if (isGuest(ownerId)) {
            val existing = guestStore!!.currentSnapshot().tracks.firstOrNull { it.id == trackId }
                ?: return Result.failure(IllegalArgumentException("Track not found."))
            guestStore.saveTrack(
                existing.copy(
                    folderId = targetFolderId,
                    orderIndex = orderIndex.coerceIn(0L, 100000L),
                    name = name.trim().ifEmpty { "Untitled" }.take(80),
                    genre = genre.trim().take(200),
                    bpm = sanitizeBpm(bpm),
                    mood = mood.trim().take(120),
                    coverFileName = coverFileName.take(200),
                    coverData = coverData.take(240000)
                )
            )
            return Result.success(Unit)
        }
        val docRef = tracksCol(ownerId).document(trackId)
        return try {
            requireSignedIn()
            require(trackId.isNotBlank() && targetFolderId.isNotBlank()) {
                "Track and folder IDs must not be blank."
            }
            val existingTrackSnap = runCatching { docRef.get().await() }.getOrNull()
            val oldFolderId = existingTrackSnap?.getString("folderId").orEmpty()
            val movedFolder = oldFolderId.isNotBlank() && oldFolderId != targetFolderId

            val safeName = name.trim().ifEmpty { "Untitled" }.take(80)
            val updates = mutableMapOf<String, Any>(
                "folderId" to targetFolderId,
                "orderIndex" to orderIndex.coerceIn(0L, 100000L),
                "name" to safeName,
                "genre" to genre.trim().take(200),
                "bpm" to sanitizeBpm(bpm),
                "mood" to mood.trim().take(120),
                "coverFileName" to coverFileName.take(200),
                "coverData" to coverData.take(240000),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            if (movedFolder) {
                val targetFolderSnap = runCatching { foldersCol(ownerId).document(targetFolderId).get().await() }.getOrNull()
                val targetFolder = targetFolderSnap?.toObject(ProjectFolder::class.java)
                if (targetFolder != null) {
                    updates["collaboratorUids"] = targetFolder.collaboratorUids
                    updates["collabRoles"] = targetFolder.collabRoles
                }
            }
            docRef.update(updates).await()

            if (movedFolder) {
                runCatching {
                    val oldCollabRef = collabProjectsCol().document(folderCollabId(ownerId, oldFolderId))
                    if (oldCollabRef.get().await().exists()) {
                        oldCollabRef.update(
                            mapOf(
                                "trackIds" to FieldValue.arrayRemove(trackId),
                                "updatedAt" to FieldValue.serverTimestamp()
                            )
                        ).await()
                    }
                }
                runCatching {
                    val newCollabRef = collabProjectsCol().document(folderCollabId(ownerId, targetFolderId))
                    if (newCollabRef.get().await().exists()) {
                        newCollabRef.update(
                            mapOf(
                                "trackIds" to FieldValue.arrayUnion(trackId),
                                "updatedAt" to FieldValue.serverTimestamp()
                            )
                        ).await()
                    }
                }
            }

            runCatching {
                val trackCollabRef = collabProjectsCol().document(trackCollabId(ownerId, trackId))
                if (trackCollabRef.get().await().exists()) {
                    trackCollabRef.update(
                        mapOf(
                            "title" to safeName,
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                    ).await()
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

    suspend fun updateTrackStudioContent(
        ownerId: String,
        trackId: String,
        folderId: String,
        name: String,
        genre: String,
        bpm: Long,
        mood: String,
        lyrics: String,
        notes: String
    ): Result<Unit> {
        if (isGuest(ownerId)) {
            val existing = guestStore!!.currentSnapshot().tracks.firstOrNull { it.id == trackId }
                ?: return Result.failure(IllegalArgumentException("Track not found."))
            guestStore.saveTrack(
                existing.copy(
                    name = name.trim().ifEmpty { "Untitled" }.take(80),
                    genre = genre.trim().take(200),
                    bpm = sanitizeBpm(bpm),
                    mood = mood.trim().take(120),
                    lyrics = lyrics.take(30000),
                    notes = notes.take(5000)
                )
            )
            return Result.success(Unit)
        }
        val docRef = tracksCol(ownerId).document(trackId)
        return try {
            requireSignedIn()
            require(trackId.isNotBlank()) { "Track ID must not be blank." }
            val safeName = name.trim().ifEmpty { "Untitled" }.take(80)
            docRef.update(
                mapOf(
                    "name" to safeName,
                    "genre" to genre.trim().take(200),
                    "bpm" to sanitizeBpm(bpm),
                    "mood" to mood.trim().take(120),
                    "lyrics" to lyrics.take(30000),
                    "notes" to notes.take(5000),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            if (folderId.isNotBlank()) {
                runCatching {
                    foldersCol(ownerId).document(folderId)
                        .update("updatedAt", FieldValue.serverTimestamp())
                        .await()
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

    suspend fun updateTrackWritingAsWriter(
        ownerId: String,
        trackId: String,
        lyrics: String,
        notes: String
    ): Result<Unit> {
        if (isGuest(ownerId)) {
            val existing = guestStore!!.currentSnapshot().tracks.firstOrNull { it.id == trackId }
                ?: return Result.failure(IllegalArgumentException("Track not found."))
            guestStore.saveTrack(existing.copy(lyrics = lyrics.take(30000), notes = notes.take(5000)))
            return Result.success(Unit)
        }
        val docRef = tracksCol(ownerId).document(trackId)
        return try {
            requireSignedIn()
            require(trackId.isNotBlank()) { "Track ID must not be blank." }
            docRef.update(
                mapOf(
                    "lyrics" to lyrics.take(30000),
                    "notes" to notes.take(5000),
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

    suspend fun updateTrackCover(
        ownerId: String,
        trackId: String,
        coverFileName: String,
        coverData: String = ""
    ): Result<Unit> {
        if (isGuest(ownerId)) {
            val existing = guestStore!!.currentSnapshot().tracks.firstOrNull { it.id == trackId }
                ?: return Result.failure(IllegalArgumentException("Track not found."))
            guestStore.saveTrack(existing.copy(coverFileName = coverFileName.take(200), coverData = coverData.take(240000)))
            return Result.success(Unit)
        }
        val docRef = tracksCol(ownerId).document(trackId)
        return try {
            requireSignedIn()
            require(trackId.isNotBlank()) { "Track ID must not be blank." }
            docRef.update(
                mapOf(
                    "coverFileName" to coverFileName.take(200),
                    "coverData" to coverData.take(240000),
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

    suspend fun updateTrackStatus(ownerId: String, trackId: String, status: TrackStatus): Result<Unit> {
        if (isGuest(ownerId)) {
            val existing = guestStore!!.currentSnapshot().tracks.firstOrNull { it.id == trackId }
                ?: return Result.failure(IllegalArgumentException("Track not found."))
            guestStore.saveTrack(existing.copy(status = status.label))
            return Result.success(Unit)
        }
        val docRef = tracksCol(ownerId).document(trackId)
        return try {
            requireSignedIn()
            require(trackId.isNotBlank()) { "Track ID must not be blank." }
            docRef.update(
                mapOf(
                    "status" to status.label,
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

    suspend fun updateTrackAltLyrics(
        ownerId: String,
        trackId: String,
        altLyrics: String
    ): Result<Unit> {
        if (isGuest(ownerId)) {
            val existing = guestStore!!.currentSnapshot().tracks.firstOrNull { it.id == trackId }
                ?: return Result.failure(IllegalArgumentException("Track not found."))
            guestStore.saveTrack(existing.copy(altLyrics = altLyrics.take(30000)))
            return Result.success(Unit)
        }
        val docRef = tracksCol(ownerId).document(trackId)
        return try {
            requireSignedIn()
            require(trackId.isNotBlank()) { "Track ID must not be blank." }
            docRef.update(
                mapOf(
                    "altLyrics" to altLyrics.take(30000),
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

    suspend fun updateTrackReferences(
        ownerId: String,
        trackId: String,
        references: List<SongReference>
    ): Result<Unit> {
        if (isGuest(ownerId)) {
            val existing = guestStore!!.currentSnapshot().tracks.firstOrNull { it.id == trackId }
                ?: return Result.failure(IllegalArgumentException("Track not found."))
            guestStore.saveTrack(existing.copy(references = references.take(SongReference.MAX_SONG_REFERENCES)))
            return Result.success(Unit)
        }
        val docRef = tracksCol(ownerId).document(trackId)
        return try {
            requireSignedIn()
            require(trackId.isNotBlank()) { "Track ID must not be blank." }
            val payloadRefs = references.take(SongReference.MAX_SONG_REFERENCES).map { it.toMap() }
            docRef.update(
                mapOf(
                    "references" to payloadRefs,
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

    suspend fun updateTrackSectionAttributions(
        ownerId: String,
        trackId: String,
        attributions: Map<String, String>
    ): Result<Unit> {
        val cleanMap = attributions.entries
            .take(40)
            .mapNotNull { (k, v) ->
                val key = k.trim().take(60)
                val value = v.trim().take(40)
                if (key.isEmpty() || value.isEmpty()) null else key to value
            }
            .toMap()
        if (isGuest(ownerId)) {
            val existing = guestStore!!.currentSnapshot().tracks.firstOrNull { it.id == trackId }
                ?: return Result.failure(IllegalArgumentException("Track not found."))
            guestStore.saveTrack(existing.copy(sectionAttributions = cleanMap))
            return Result.success(Unit)
        }
        val docRef = tracksCol(ownerId).document(trackId)
        return try {
            requireSignedIn()
            require(trackId.isNotBlank()) { "Track ID must not be blank." }
            docRef.update(
                mapOf(
                    "sectionAttributions" to cleanMap,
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

    suspend fun reorderTracks(ownerId: String, orderedIds: List<String>): Result<Unit> {
        if (isGuest(ownerId)) {
            val rankMap = orderedIds.withIndex().associate { it.value to it.index.toLong().coerceIn(0L, 100000L) }
            guestStore!!.update { s ->
                s.copy(
                    tracks = s.tracks.map { t ->
                        val nextIdx = rankMap[t.id]
                        if (nextIdx != null) t.copy(orderIndex = nextIdx) else t
                    }
                )
            }
            return Result.success(Unit)
        }
        return try {
            requireSignedIn()
            if (orderedIds.isEmpty()) return Result.success(Unit)
            val batch = db.batch()
            orderedIds.forEachIndexed { idx, id ->
                batch.update(
                    tracksCol(ownerId).document(id),
                    mapOf(
                        "orderIndex" to idx.toLong().coerceIn(0L, 100000L),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
            }
            batch.commit().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, "users/$ownerId/tracks")
            Result.failure(e)
        }
    }

    suspend fun trashTrack(ownerId: String, trackId: String): Result<Unit> {
        if (isGuest(ownerId)) {
            guestStore!!.trashTrack(trackId)
            return Result.success(Unit)
        }
        val trackRef = tracksCol(ownerId).document(trackId)
        return try {
            requireSignedInOwner(ownerId)
            trackRef.update(
                mapOf(
                    "trashed" to true,
                    "trashedAtMs" to System.currentTimeMillis(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, trackRef.path)
            Result.failure(e)
        }
    }

    suspend fun restoreTrack(ownerId: String, trackId: String): Result<Unit> {
        if (isGuest(ownerId)) {
            guestStore!!.restoreTrack(trackId)
            return Result.success(Unit)
        }
        val trackRef = tracksCol(ownerId).document(trackId)
        return try {
            requireSignedInOwner(ownerId)
            val tSnap = trackRef.get().await()
            val folderId = tSnap.getString("folderId").orEmpty()
            val batch = db.batch()
            if (folderId.isNotBlank()) {
                val fRef = foldersCol(ownerId).document(folderId)
                val fSnap = runCatching { fRef.get().await() }.getOrNull()
                if (fSnap?.exists() == true && fSnap.getBoolean("trashed") == true) {
                    batch.update(
                        fRef,
                        mapOf(
                            "trashed" to false,
                            "trashedAtMs" to 0L,
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                    )
                }
            }
            batch.update(
                trackRef,
                mapOf(
                    "trashed" to false,
                    "trashedAtMs" to 0L,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )
            batch.commit().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, trackRef.path)
            Result.failure(e)
        }
    }

    suspend fun emptyTrash(
        userId: String,
        trashedFolderIds: List<String>,
        trashedTrackIds: List<String>
    ): Result<Unit> {
        if (isGuest(userId)) {
            guestStore!!.emptyTrash()
            return Result.success(Unit)
        }
        return try {
            requireSignedInOwner(userId)
            val deletedFolderSet = trashedFolderIds.toSet()
            trashedFolderIds.forEach { fid ->
                deleteFolderCascade(userId, fid).getOrThrow()
            }
            val remainingTracksSnap = tracksCol(userId).whereEqualTo("trashed", true).get().await()
            remainingTracksSnap.documents.forEach { tDoc ->
                val fId = tDoc.getString("folderId").orEmpty()
                if (fId !in deletedFolderSet || tDoc.id in trashedTrackIds) {
                    deleteTrackCascade(userId, tDoc.id, fId).getOrThrow()
                }
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun purgeExpiredTrash(
        userId: String,
        folders: List<ProjectFolder>,
        tracks: List<TrackItem>,
        nowMs: Long = System.currentTimeMillis()
    ): Result<Unit> {
        if (isGuest(userId)) {
            guestStore!!.purgeExpiredTrash(nowMs)
            return Result.success(Unit)
        }
        return try {
            requireSignedInOwner(userId)
            val expiredFolders = folders.filter { it.isTrashExpired(nowMs) }
            val expiredFolderIds = expiredFolders.map { it.id }.toSet()
            expiredFolders.forEach { folder ->
                deleteFolderCascade(userId, folder.id)
            }
            tracks.filter { it.isTrashExpired(nowMs) && it.folderId !in expiredFolderIds }
                .forEach { track ->
                    deleteTrackCascade(userId, track.id, track.folderId)
                }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun deleteTrackCascade(ownerId: String, trackId: String, folderId: String): Result<Unit> {
        if (isGuest(ownerId)) {
            guestStore!!.deleteTrack(trackId)
            return Result.success(Unit)
        }
        val trackRef = tracksCol(ownerId).document(trackId)
        return try {
            requireSignedInOwner(ownerId)
            val batch = db.batch()
            val memosSnap = memosCol(ownerId).whereEqualTo("trackId", trackId).get().await()
            memosSnap.documents.forEach { memoDoc ->
                batch.delete(memoDoc.reference)
            }
            val tCollabRef = collabProjectsCol().document(trackCollabId(ownerId, trackId))
            if (runCatching { tCollabRef.get().await().exists() }.getOrDefault(false)) {
                batch.delete(tCollabRef)
            }
            val trackMemosSnap = runCatching { trackMemosCol(ownerId, trackId).get().await() }.getOrNull()
            trackMemosSnap?.documents?.forEach { memoDoc ->
                batch.delete(memoDoc.reference)
            }
            val trackVersSnap = runCatching { trackVersionsCol(ownerId, trackId).get().await() }.getOrNull()
            trackVersSnap?.documents?.forEach { verDoc ->
                batch.delete(verDoc.reference)
            }
            if (folderId.isNotBlank()) {
                val fCollabRef = collabProjectsCol().document(folderCollabId(ownerId, folderId))
                if (runCatching { fCollabRef.get().await().exists() }.getOrDefault(false)) {
                    batch.update(
                        fCollabRef,
                        mapOf(
                            "trackIds" to FieldValue.arrayRemove(trackId),
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                    )
                }
                batch.update(foldersCol(ownerId).document(folderId), "updatedAt", FieldValue.serverTimestamp())
            }
            batch.delete(trackRef)
            batch.commit().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, trackRef.path)
            Result.failure(e)
        }
    }

    suspend fun createMemo(
        userId: String,
        trackId: String,
        name: String,
        durationMs: Long,
        audioFileName: String
    ): Result<String> {
        if (isGuest(userId)) {
            val id = guestStore!!.saveMemo(
                VoiceMemoItem(
                    userId = userId,
                    trackId = trackId,
                    name = name.trim().ifEmpty { "Memo" }.take(80),
                    durationMs = durationMs.coerceIn(0L, 3600000L),
                    audioFileName = audioFileName.take(200)
                )
            )
            return Result.success(id)
        }
        val docRef = memosCol(userId).document()
        return try {
            val uid = requireSignedInOwner(userId)
            require(trackId.isNotBlank() && audioFileName.isNotBlank()) {
                "Track ID and audio file name are required."
            }
            val payload = mapOf(
                "userId" to uid,
                "trackId" to trackId,
                "name" to name.trim().ifEmpty { "Memo" }.take(80),
                "durationMs" to durationMs.coerceIn(0L, 3600000L),
                "audioFileName" to audioFileName.take(200),
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            docRef.set(payload).await()
            Result.success(docRef.id)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, docRef.path)
            Result.failure(e)
        }
    }

    suspend fun renameMemo(
        userId: String,
        memoId: String,
        newName: String,
        newStructureLabel: String? = null
    ): Result<Unit> {
        if (isGuest(userId)) {
            val existing = guestStore!!.currentSnapshot().memos.firstOrNull { it.id == memoId }
                ?: return Result.failure(IllegalArgumentException("Memo not found."))
            guestStore.saveMemo(
                existing.copy(
                    name = newName.trim().ifEmpty { "Memo" }.take(80),
                    structureLabel = newStructureLabel?.trim()?.take(40) ?: existing.structureLabel
                )
            )
            return Result.success(Unit)
        }
        val docRef = memosCol(userId).document(memoId)
        return try {
            requireSignedInOwner(userId)
            require(memoId.isNotBlank()) { "Memo ID must not be blank." }
            val payload = mutableMapOf<String, Any>(
                "name" to newName.trim().ifEmpty { "Memo" }.take(80),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            if (newStructureLabel != null) {
                payload["structureLabel"] = newStructureLabel.trim().take(40)
            }
            docRef.update(payload).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, docRef.path)
            Result.failure(e)
        }
    }

    suspend fun deleteMemo(userId: String, memoId: String): Result<Unit> {
        if (isGuest(userId)) {
            guestStore!!.deleteMemo(memoId)
            return Result.success(Unit)
        }
        val docRef = memosCol(userId).document(memoId)
        return try {
            requireSignedInOwner(userId)
            docRef.delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, docRef.path)
            Result.failure(e)
        }
    }

    suspend fun createTrackMemo(
        ownerId: String,
        trackId: String,
        folderId: String,
        name: String,
        structureLabel: String,
        authorUsername: String,
        authorDisplayName: String,
        durationMs: Long,
        audioFileName: String,
        audioData: String
    ): Result<String> {
        if (isGuest(ownerId)) {
            val id = guestStore!!.saveMemo(
                VoiceMemoItem(
                    userId = ownerId,
                    trackId = trackId,
                    folderId = folderId.trim().take(128),
                    name = name.trim().ifEmpty { "Voice Memo" }.take(80),
                    structureLabel = structureLabel.trim().take(40),
                    durationMs = durationMs.coerceIn(0L, 3600000L),
                    audioFileName = audioFileName.take(200),
                    audioData = audioData.take(700000)
                )
            )
            return Result.success(id)
        }
        val docRef = trackMemosCol(ownerId, trackId).document()
        return try {
            val uid = requireSignedIn()
            require(ownerId.isNotBlank() && trackId.isNotBlank()) { "Owner and track ID are required." }
            require(audioFileName.isNotBlank() && audioData.isNotBlank()) { "Voice memo audio data is required." }
            val safeStructure = structureLabel.trim().take(40)
            val safeUsername = authorUsername.trim().lowercase().take(20)
            val safeDisplay = authorDisplayName.trim().ifEmpty { safeUsername.ifEmpty { "Artist" } }.take(40)
            val payload = mapOf(
                "userId" to ownerId,
                "trackId" to trackId,
                "folderId" to folderId.trim().take(128),
                "name" to name.trim().ifEmpty { "Voice Memo" }.take(80),
                "structureLabel" to safeStructure,
                "authorId" to uid,
                "authorUsername" to safeUsername,
                "authorDisplayName" to safeDisplay,
                "durationMs" to durationMs.coerceIn(0L, 3600000L),
                "audioFileName" to audioFileName.take(200),
                "audioData" to audioData.take(700000),
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            docRef.set(payload).await()
            Result.success(docRef.id)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, docRef.path)
            Result.failure(e)
        }
    }

    suspend fun updateTrackMemo(
        ownerId: String,
        trackId: String,
        memoId: String,
        name: String,
        structureLabel: String
    ): Result<Unit> {
        if (isGuest(ownerId)) {
            val existing = guestStore!!.currentSnapshot().memos.firstOrNull { it.id == memoId }
                ?: return Result.failure(IllegalArgumentException("Memo not found."))
            guestStore.saveMemo(
                existing.copy(
                    name = name.trim().ifEmpty { "Voice Memo" }.take(80),
                    structureLabel = structureLabel.trim().take(40)
                )
            )
            return Result.success(Unit)
        }
        val docRef = trackMemosCol(ownerId, trackId).document(memoId)
        return try {
            requireSignedIn()
            require(memoId.isNotBlank() && trackId.isNotBlank()) { "Track and memo IDs are required." }
            docRef.update(
                mapOf(
                    "name" to name.trim().ifEmpty { "Voice Memo" }.take(80),
                    "structureLabel" to structureLabel.trim().take(40),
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

    suspend fun overwriteVoiceMemoAudio(
        ownerId: String,
        trackId: String,
        memo: VoiceMemoItem,
        newName: String,
        newStructureLabel: String,
        newDurationMs: Long,
        newAudioFileName: String,
        newAudioData: String
    ): Result<Unit> {
        val safeName = newName.trim().ifEmpty { memo.name.ifBlank { "Voice Memo" } }.take(80)
        val safeStructure = newStructureLabel.trim().take(40)
        val safeDuration = newDurationMs.coerceIn(0L, 3600000L)
        val safeFile = newAudioFileName.trim().take(200)
        if (isGuest(ownerId)) {
            val existing = guestStore!!.currentSnapshot().memos.firstOrNull { it.id == memo.id }
                ?: return Result.failure(IllegalArgumentException("Memo not found."))
            guestStore.saveMemo(
                existing.copy(
                    name = safeName,
                    structureLabel = safeStructure,
                    durationMs = safeDuration,
                    audioFileName = safeFile,
                    audioData = newAudioData.take(700000)
                )
            )
            return Result.success(Unit)
        }
        val uid = try {
            requireSignedIn()
        } catch (e: Exception) {
            return Result.failure(e)
        }
        val isLegacySingleMemo = memo.authorId.isBlank() && ownerId == uid
        val docRef = if (isLegacySingleMemo) {
            memosCol(ownerId).document(memo.id)
        } else {
            trackMemosCol(ownerId, trackId).document(memo.id)
        }
        return try {
            require(memo.id.isNotBlank() && trackId.isNotBlank()) { "Track and memo IDs are required." }
            val payload = mutableMapOf<String, Any>(
                "name" to safeName,
                "structureLabel" to safeStructure,
                "durationMs" to safeDuration,
                "audioFileName" to safeFile,
                "updatedAt" to FieldValue.serverTimestamp()
            )
            if (!isLegacySingleMemo) {
                require(newAudioData.isNotBlank()) { "Edited memo audio exceeds cloud size limit." }
                payload["audioData"] = newAudioData.take(700000)
            }
            docRef.update(payload).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, docRef.path)
            Result.failure(e)
        }
    }

    suspend fun deleteTrackMemo(
        ownerId: String,
        trackId: String,
        memoId: String
    ): Result<Unit> {
        if (isGuest(ownerId)) {
            guestStore!!.deleteMemo(memoId)
            return Result.success(Unit)
        }
        val docRef = trackMemosCol(ownerId, trackId).document(memoId)
        return try {
            requireSignedIn()
            require(memoId.isNotBlank() && trackId.isNotBlank()) { "Track and memo IDs are required." }
            docRef.delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, docRef.path)
            Result.failure(e)
        }
    }

    fun observeFolderVersions(ownerId: String, folderId: String): Flow<List<VersionHistoryEntry>> {
        if (ownerId.isBlank() || folderId.isBlank()) return flowOf(emptyList())
        if (isGuest(ownerId)) return guestStore!!.observeVersions(folderId, null)
        return folderVersionsCol(ownerId, folderId)
            .snapshots()
            .map { snap ->
                snap.toObjects(VersionHistoryEntry::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                    .sortedByDescending { it.createdAt?.toDate()?.time ?: 0L }
            }
            .catch { error ->
                val firestoreError = unwrapFirestoreException(error)
                if (firestoreError == null && error is CancellationException) throw error
                emit(emptyList())
            }
    }

    fun observeTrackVersions(ownerId: String, trackId: String): Flow<List<VersionHistoryEntry>> {
        if (ownerId.isBlank() || trackId.isBlank()) return flowOf(emptyList())
        if (isGuest(ownerId)) return guestStore!!.observeVersions("", trackId)
        return trackVersionsCol(ownerId, trackId)
            .snapshots()
            .map { snap ->
                snap.toObjects(VersionHistoryEntry::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                    .sortedByDescending { it.createdAt?.toDate()?.time ?: 0L }
            }
            .catch { error ->
                val firestoreError = unwrapFirestoreException(error)
                if (firestoreError == null && error is CancellationException) throw error
                emit(emptyList())
            }
    }

    suspend fun createFolderVersionSnapshot(
        ownerId: String,
        folder: ProjectFolder,
        tracks: List<TrackItem>,
        mySettings: UserSettings,
        label: String,
        saveKind: String
    ): Result<String> {
        if (isGuest(ownerId)) {
            val safeKind = if (saveKind == "auto") "auto" else "manual"
            val trackSnaps = tracks.sortedBy { it.orderIndex }.take(100).map { t ->
                VersionTrackSnapshot(
                    trackId = t.id,
                    name = t.name,
                    genre = t.genre,
                    bpm = sanitizeBpm(t.bpm),
                    mood = t.mood,
                    status = t.trackStatus().label,
                    lyrics = t.lyrics,
                    notes = t.notes,
                    coverFileName = t.coverFileName,
                    coverData = t.coverData,
                    orderIndex = t.orderIndex
                )
            }
            val safeLabel = label.trim().ifEmpty {
                if (safeKind == "auto") "Auto-save on close" else "Snapshot · ${folder.name}"
            }.take(80)
            val id = guestStore!!.saveVersion(
                VersionHistoryEntry(
                    scopeType = "folder",
                    ownerId = ownerId,
                    folderId = folder.id,
                    label = safeLabel,
                    saveKind = safeKind,
                    authorDisplayName = mySettings.effectiveTitle().take(40),
                    folderType = ProjectType.fromKey(folder.type).key,
                    folderName = folder.name.trim().ifEmpty { "Untitled" }.take(80),
                    folderGenre = folder.genre.trim().take(200),
                    folderMood = folder.mood.trim().take(120),
                    folderTargetDate = folder.targetDate.trim().take(40),
                    folderNotes = folder.notes.trim().take(2000),
                    folderStatus = folder.trackStatus().label,
                    folderCoverFileName = folder.coverFileName.take(200),
                    folderCoverData = folder.coverData.take(240000),
                    tracks = trackSnaps
                )
            )
            return Result.success(id)
        }
        val docRef = folderVersionsCol(ownerId, folder.id).document()
        return try {
            val uid = requireSignedIn()
            val safeKind = if (saveKind == "auto") "auto" else "manual"
            val trackSnaps = tracks
                .sortedBy { it.orderIndex }
                .take(100)
                .map { t ->
                    VersionTrackSnapshot(
                        trackId = t.id,
                        name = t.name,
                        genre = t.genre,
                        bpm = sanitizeBpm(t.bpm),
                        mood = t.mood,
                        status = t.trackStatus().label,
                        lyrics = t.lyrics,
                        notes = t.notes,
                        coverFileName = t.coverFileName,
                        coverData = t.coverData,
                        orderIndex = t.orderIndex
                    ).toMap()
                }
            val safeLabel = label.trim().ifEmpty {
                if (safeKind == "auto") "Auto-save on close" else "Snapshot · ${folder.name}"
            }.take(80)
            val folderTypeKey = ProjectType.fromKey(folder.type).key
            val folderNameSafe = folder.name.trim().ifEmpty { "Untitled" }.take(80)
            val folderGenreSafe = folder.genre.trim().take(200)
            val folderMoodSafe = folder.mood.trim().take(120)
            val folderDateSafe = folder.targetDate.trim().take(40)
            val folderNotesSafe = folder.notes.trim().take(2000)
            val folderStatusSafe = folder.trackStatus().label
            val folderCoverFileSafe = folder.coverFileName.take(200)
            val folderCoverDataSafe = folder.coverData.take(240000)

            if (safeKind == "auto" && label != "Before revert") {
                val latestEntry = runCatching {
                    folderVersionsCol(ownerId, folder.id)
                        .orderBy("createdAt", com.google.firebase.firestore.Query.Direction.DESCENDING)
                        .limit(1)
                        .get()
                        .await()
                        .toObjects(VersionHistoryEntry::class.java)
                        .firstOrNull()
                }.getOrNull()
                if (latestEntry != null) {
                    val sameFolder = latestEntry.folderType == folderTypeKey &&
                        latestEntry.folderName == folderNameSafe &&
                        latestEntry.folderGenre == folderGenreSafe &&
                        latestEntry.folderMood == folderMoodSafe &&
                        latestEntry.folderTargetDate == folderDateSafe &&
                        latestEntry.folderNotes == folderNotesSafe &&
                        latestEntry.folderStatus == folderStatusSafe &&
                        latestEntry.folderCoverFileName == folderCoverFileSafe &&
                        latestEntry.folderCoverData == folderCoverDataSafe
                    val latestTrackSigs = latestEntry.tracks.map {
                        listOf(
                            it.trackId, it.name, it.genre, it.bpm.toString(),
                            it.mood, it.status, it.lyrics, it.notes,
                            it.coverFileName, it.coverData, it.orderIndex.toString()
                        )
                    }
                    val currTrackSigs = tracks.sortedBy { it.orderIndex }.take(100).map {
                        listOf(
                            it.id, it.name, it.genre, sanitizeBpm(it.bpm).toString(),
                            it.mood, it.trackStatus().label, it.lyrics, it.notes,
                            it.coverFileName, it.coverData, it.orderIndex.toString()
                        )
                    }
                    if (sameFolder && latestTrackSigs == currTrackSigs) {
                        return Result.success("")
                    }
                }
            }

            val payload = mapOf(
                "scopeType" to "folder",
                "ownerId" to ownerId,
                "folderId" to folder.id,
                "trackId" to "",
                "label" to safeLabel,
                "saveKind" to safeKind,
                "authorId" to uid,
                "authorUsername" to ProfileValidation.normalizeUsername(mySettings.username).take(20),
                "authorDisplayName" to mySettings.effectiveTitle().take(40),
                "folderType" to folderTypeKey,
                "folderName" to folderNameSafe,
                "folderGenre" to folderGenreSafe,
                "folderMood" to folderMoodSafe,
                "folderTargetDate" to folderDateSafe,
                "folderNotes" to folderNotesSafe,
                "folderStatus" to folderStatusSafe,
                "folderCoverFileName" to folderCoverFileSafe,
                "folderCoverData" to folderCoverDataSafe,
                "trackName" to "",
                "trackGenre" to "",
                "trackBpm" to 0L,
                "trackMood" to "",
                "trackStatus" to "",
                "trackLyrics" to "",
                "trackNotes" to "",
                "trackCoverFileName" to "",
                "trackCoverData" to "",
                "tracks" to trackSnaps,
                "createdAt" to FieldValue.serverTimestamp()
            )
            docRef.set(payload).await()
            if (safeKind == "auto") {
                pruneExcessAutoVersions(folderVersionsCol(ownerId, folder.id), keepCount = 20)
            }
            Result.success(docRef.id)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, docRef.path)
            Result.failure(e)
        }
    }

    suspend fun createTrackVersionSnapshot(
        ownerId: String,
        track: TrackItem,
        mySettings: UserSettings,
        label: String,
        saveKind: String
    ): Result<String> {
        if (isGuest(ownerId)) {
            val safeKind = if (saveKind == "auto") "auto" else "manual"
            val safeLabel = label.trim().ifEmpty {
                if (safeKind == "auto") "Auto-save on close" else "Snapshot · ${track.name}"
            }.take(80)
            val id = guestStore!!.saveVersion(
                VersionHistoryEntry(
                    scopeType = "track",
                    ownerId = ownerId,
                    folderId = track.folderId,
                    trackId = track.id,
                    label = safeLabel,
                    saveKind = safeKind,
                    authorDisplayName = mySettings.effectiveTitle().take(40),
                    trackName = track.name.trim().ifEmpty { "Untitled" }.take(80),
                    trackGenre = track.genre.trim().take(200),
                    trackBpm = sanitizeBpm(track.bpm),
                    trackMood = track.mood.trim().take(120),
                    trackStatus = track.trackStatus().label,
                    trackLyrics = track.lyrics.take(30000),
                    trackNotes = track.notes.take(5000),
                    trackCoverFileName = track.coverFileName.take(200),
                    trackCoverData = track.coverData.take(240000)
                )
            )
            return Result.success(id)
        }
        val docRef = trackVersionsCol(ownerId, track.id).document()
        return try {
            val uid = requireSignedIn()
            val safeKind = if (saveKind == "auto") "auto" else "manual"
            val safeLabel = label.trim().ifEmpty {
                if (safeKind == "auto") "Auto-save on close" else "Snapshot · ${track.name}"
            }.take(80)
            val tNameSafe = track.name.trim().ifEmpty { "Untitled" }.take(80)
            val tGenreSafe = track.genre.trim().take(200)
            val tBpmSafe = sanitizeBpm(track.bpm)
            val tMoodSafe = track.mood.trim().take(120)
            val tStatusSafe = track.trackStatus().label
            val tLyricsSafe = track.lyrics.take(30000)
            val tNotesSafe = track.notes.take(5000)
            val tCoverFileSafe = track.coverFileName.take(200)
            val tCoverDataSafe = track.coverData.take(240000)

            if (safeKind == "auto" && label != "Before revert") {
                val latestEntry = runCatching {
                    trackVersionsCol(ownerId, track.id)
                        .orderBy("createdAt", com.google.firebase.firestore.Query.Direction.DESCENDING)
                        .limit(1)
                        .get()
                        .await()
                        .toObjects(VersionHistoryEntry::class.java)
                        .firstOrNull()
                }.getOrNull()
                if (latestEntry != null &&
                    latestEntry.trackName == tNameSafe &&
                    latestEntry.trackGenre == tGenreSafe &&
                    latestEntry.trackBpm == tBpmSafe &&
                    latestEntry.trackMood == tMoodSafe &&
                    latestEntry.trackStatus == tStatusSafe &&
                    latestEntry.trackLyrics == tLyricsSafe &&
                    latestEntry.trackNotes == tNotesSafe &&
                    latestEntry.trackCoverFileName == tCoverFileSafe &&
                    latestEntry.trackCoverData == tCoverDataSafe
                ) {
                    return Result.success("")
                }
            }

            val payload = mapOf(
                "scopeType" to "track",
                "ownerId" to ownerId,
                "folderId" to track.folderId,
                "trackId" to track.id,
                "label" to safeLabel,
                "saveKind" to safeKind,
                "authorId" to uid,
                "authorUsername" to ProfileValidation.normalizeUsername(mySettings.username).take(20),
                "authorDisplayName" to mySettings.effectiveTitle().take(40),
                "folderType" to "",
                "folderName" to "",
                "folderGenre" to "",
                "folderMood" to "",
                "folderTargetDate" to "",
                "folderNotes" to "",
                "folderStatus" to "",
                "folderCoverFileName" to "",
                "folderCoverData" to "",
                "trackName" to tNameSafe,
                "trackGenre" to tGenreSafe,
                "trackBpm" to tBpmSafe,
                "trackMood" to tMoodSafe,
                "trackStatus" to tStatusSafe,
                "trackLyrics" to tLyricsSafe,
                "trackNotes" to tNotesSafe,
                "trackCoverFileName" to tCoverFileSafe,
                "trackCoverData" to tCoverDataSafe,
                "tracks" to emptyList<Map<String, Any>>(),
                "createdAt" to FieldValue.serverTimestamp()
            )
            docRef.set(payload).await()
            if (safeKind == "auto") {
                pruneExcessAutoVersions(trackVersionsCol(ownerId, track.id), keepCount = 20)
            }
            Result.success(docRef.id)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, docRef.path)
            Result.failure(e)
        }
    }

    private suspend fun pruneExcessAutoVersions(
        col: com.google.firebase.firestore.CollectionReference,
        keepCount: Int
    ) {
        runCatching {
            val snap = col.get().await()
            val autos = snap.toObjects(VersionHistoryEntry::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                .filter { it.saveKind == "auto" }
                .sortedByDescending { it.createdAt?.toDate()?.time ?: Long.MAX_VALUE }
            if (autos.size > keepCount) {
                val toDelete = autos.drop(keepCount)
                toDelete.chunked(400).forEach { chunk ->
                    val batch = db.batch()
                    chunk.forEach { batch.delete(col.document(it.id)) }
                    batch.commit().await()
                }
            }
        }
    }

    suspend fun revertToFolderVersion(
        ownerId: String,
        currentFolder: ProjectFolder,
        currentTracks: List<TrackItem>,
        entry: VersionHistoryEntry
    ): Result<Unit> {
        if (isGuest(ownerId)) {
            require(entry.scopeType == "folder") { "Invalid folder version snapshot." }
            val restoredType = entry.folderType.takeIf { it in listOf("album", "ep", "single") } ?: currentFolder.type
            guestStore!!.saveFolder(
                currentFolder.copy(
                    type = restoredType,
                    name = entry.folderName.trim().ifEmpty { currentFolder.name }.take(80),
                    genre = entry.folderGenre.trim().take(200),
                    mood = entry.folderMood.trim().take(120),
                    targetDate = entry.folderTargetDate.trim().take(40),
                    notes = entry.folderNotes.trim().take(2000),
                    status = TrackStatus.fromLabel(entry.folderStatus).label,
                    coverFileName = entry.folderCoverFileName.take(200),
                    coverData = entry.folderCoverData.take(240000)
                )
            )
            val existingById = currentTracks.associateBy { it.id }
            val snapshotIds = entry.tracks.map { it.trackId }.filter { it.isNotBlank() }.toSet()
            currentTracks.filter { it.id !in snapshotIds }.forEach { guestStore.deleteTrack(it.id) }
            entry.tracks.forEachIndexed { idx, snapTrack ->
                val existing = snapTrack.trackId.takeIf { it.isNotBlank() }?.let { existingById[it] }
                guestStore.saveTrack(
                    (existing ?: TrackItem(userId = ownerId, folderId = currentFolder.id)).copy(
                        folderId = currentFolder.id,
                        name = snapTrack.name.trim().ifEmpty { "Untitled" }.take(80),
                        genre = snapTrack.genre.trim().take(200),
                        bpm = sanitizeBpm(snapTrack.bpm),
                        mood = snapTrack.mood.trim().take(120),
                        status = TrackStatus.fromLabel(snapTrack.status).label,
                        lyrics = snapTrack.lyrics.take(30000),
                        notes = snapTrack.notes.take(5000),
                        coverFileName = snapTrack.coverFileName.take(200),
                        coverData = snapTrack.coverData.take(240000),
                        orderIndex = (snapTrack.orderIndex.takeIf { it >= 0L } ?: idx.toLong()).coerceIn(0L, 100000L)
                    )
                )
            }
            return Result.success(Unit)
        }
        val folderRef = foldersCol(ownerId).document(currentFolder.id)
        return try {
            requireSignedIn()
            require(entry.scopeType == "folder") { "Invalid folder version snapshot." }
            val batch = db.batch()
            val restoredType = entry.folderType.takeIf { it in listOf("album", "ep", "single") } ?: currentFolder.type
            batch.update(
                folderRef,
                mapOf(
                    "type" to restoredType,
                    "name" to entry.folderName.trim().ifEmpty { currentFolder.name }.take(80),
                    "genre" to entry.folderGenre.trim().take(200),
                    "mood" to entry.folderMood.trim().take(120),
                    "targetDate" to entry.folderTargetDate.trim().take(40),
                    "notes" to entry.folderNotes.trim().take(2000),
                    "status" to TrackStatus.fromLabel(entry.folderStatus).label,
                    "coverFileName" to entry.folderCoverFileName.take(200),
                    "coverData" to entry.folderCoverData.take(240000),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )
            val existingById = currentTracks.associateBy { it.id }
            val snapshotIds = entry.tracks.map { it.trackId }.filter { it.isNotBlank() }.toSet()
            val updatedCollabTrackIds = mutableListOf<String>()

            entry.tracks.forEachIndexed { idx, snapTrack ->
                val targetId = snapTrack.trackId.takeIf { it.isNotBlank() && it in existingById }
                if (targetId != null) {
                    updatedCollabTrackIds.add(targetId)
                    batch.update(
                        tracksCol(ownerId).document(targetId),
                        mapOf(
                            "name" to snapTrack.name.trim().ifEmpty { "Untitled" }.take(80),
                            "genre" to snapTrack.genre.trim().take(200),
                            "bpm" to sanitizeBpm(snapTrack.bpm),
                            "mood" to snapTrack.mood.trim().take(120),
                            "status" to TrackStatus.fromLabel(snapTrack.status).label,
                            "lyrics" to snapTrack.lyrics.take(30000),
                            "notes" to snapTrack.notes.take(5000),
                            "coverFileName" to snapTrack.coverFileName.take(200),
                            "coverData" to snapTrack.coverData.take(240000),
                            "orderIndex" to snapTrack.orderIndex.coerceIn(0L, 100000L),
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                    )
                } else {
                    val recreatedRef = tracksCol(ownerId).document()
                    updatedCollabTrackIds.add(recreatedRef.id)
                    val recreatedPayload = mutableMapOf<String, Any>(
                        "userId" to ownerId,
                        "folderId" to currentFolder.id,
                        "name" to snapTrack.name.trim().ifEmpty { "Untitled" }.take(80),
                        "genre" to snapTrack.genre.trim().take(200),
                        "bpm" to sanitizeBpm(snapTrack.bpm),
                        "mood" to snapTrack.mood.trim().take(120),
                        "status" to TrackStatus.fromLabel(snapTrack.status).label,
                        "lyrics" to snapTrack.lyrics.take(30000),
                        "notes" to snapTrack.notes.take(5000),
                        "coverFileName" to snapTrack.coverFileName.take(200),
                        "coverData" to snapTrack.coverData.take(240000),
                        "orderIndex" to (snapTrack.orderIndex.takeIf { it >= 0L } ?: idx.toLong()).coerceIn(0L, 100000L),
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                    if (currentFolder.collaboratorUids.isNotEmpty()) {
                        recreatedPayload["collaboratorUids"] = currentFolder.collaboratorUids
                        recreatedPayload["collabRoles"] = currentFolder.collabRoles
                    }
                    batch.set(recreatedRef, recreatedPayload)
                }
            }

            currentTracks.filter { it.id !in snapshotIds }.forEach { extraTrack ->
                batch.delete(tracksCol(ownerId).document(extraTrack.id))
            }

            val fCollabRef = collabProjectsCol().document(folderCollabId(ownerId, currentFolder.id))
            if (runCatching { fCollabRef.get().await().exists() }.getOrDefault(false)) {
                batch.update(
                    fCollabRef,
                    mapOf(
                        "title" to entry.folderName.trim().ifEmpty { currentFolder.name }.take(80),
                        "trackIds" to updatedCollabTrackIds.distinct().take(100),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
            }
            batch.commit().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, folderRef.path)
            Result.failure(e)
        }
    }

    suspend fun revertToTrackVersion(
        ownerId: String,
        track: TrackItem,
        entry: VersionHistoryEntry
    ): Result<Unit> {
        if (isGuest(ownerId)) {
            require(entry.scopeType == "track") { "Invalid track version snapshot." }
            guestStore!!.saveTrack(
                track.copy(
                    name = entry.trackName.trim().ifEmpty { track.name }.take(80),
                    genre = entry.trackGenre.trim().take(200),
                    bpm = sanitizeBpm(entry.trackBpm),
                    mood = entry.trackMood.trim().take(120),
                    status = TrackStatus.fromLabel(entry.trackStatus).label,
                    lyrics = entry.trackLyrics.take(30000),
                    notes = entry.trackNotes.take(5000),
                    coverFileName = entry.trackCoverFileName.take(200),
                    coverData = entry.trackCoverData.take(240000)
                )
            )
            return Result.success(Unit)
        }
        val docRef = tracksCol(ownerId).document(track.id)
        return try {
            requireSignedIn()
            require(entry.scopeType == "track") { "Invalid track version snapshot." }
            docRef.update(
                mapOf(
                    "name" to entry.trackName.trim().ifEmpty { track.name }.take(80),
                    "genre" to entry.trackGenre.trim().take(200),
                    "bpm" to sanitizeBpm(entry.trackBpm),
                    "mood" to entry.trackMood.trim().take(120),
                    "status" to TrackStatus.fromLabel(entry.trackStatus).label,
                    "lyrics" to entry.trackLyrics.take(30000),
                    "notes" to entry.trackNotes.take(5000),
                    "coverFileName" to entry.trackCoverFileName.take(200),
                    "coverData" to entry.trackCoverData.take(240000),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            if (track.folderId.isNotBlank()) {
                runCatching {
                    foldersCol(ownerId).document(track.folderId)
                        .update("updatedAt", FieldValue.serverTimestamp())
                        .await()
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

    suspend fun deleteVersionSnapshot(
        ownerId: String,
        entry: VersionHistoryEntry
    ): Result<Unit> {
        if (isGuest(ownerId)) {
            guestStore!!.deleteVersion(entry.id)
            return Result.success(Unit)
        }
        val docRef = if (entry.scopeType == "folder") {
            folderVersionsCol(ownerId, entry.folderId).document(entry.id)
        } else {
            trackVersionsCol(ownerId, entry.trackId).document(entry.id)
        }
        return try {
            requireSignedIn()
            docRef.delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, docRef.path)
            Result.failure(e)
        }
    }

    fun exportBackupJson(
        folders: List<ProjectFolder>,
        tracks: List<TrackItem>,
        settings: UserSettings
    ): String {
        val root = JSONObject()
        val fArr = JSONArray()
        folders.forEach { f ->
            fArr.put(
                JSONObject().apply {
                    put("id", f.id)
                    put("type", f.type)
                    put("name", f.name)
                    put("genre", f.genre)
                    put("mood", f.mood)
                    put("date", f.targetDate)
                    put("notes", f.notes)
                    put("status", f.status)
                    put("coverFileName", f.coverFileName)
                    put("coverData", f.coverData)
                    put("order", f.orderIndex)
                }
            )
        }
        val tArr = JSONArray()
        tracks.forEach { t ->
            tArr.put(
                JSONObject().apply {
                    put("id", t.id)
                    put("folderId", t.folderId)
                    put("name", t.name)
                    put("genre", t.genre)
                    put("bpm", if (t.bpm > 0L) t.bpm.toString() else "")
                    put("mood", t.mood)
                    put("status", t.status)
                    put("lyrics", t.lyrics)
                    put("notes", t.notes)
                    put("coverFileName", t.coverFileName)
                    put("coverData", t.coverData)
                    put("order", t.orderIndex)
                }
            )
        }
        val cfgObj = JSONObject().apply {
            put("theme", settings.theme)
            put("fx", if (settings.fxEnabled) "on" else "off")
            put("fxSpeed", settings.clampedFxSpeed().toDouble())
            put("mode", settings.accentMode)
            put("angle", settings.accentAngleDeg)
            put("a", JSONObject().apply {
                put("h", settings.accentAH)
                put("s", settings.accentAS)
                put("l", settings.accentAL)
            })
            put("b", JSONObject().apply {
                put("h", settings.accentBH)
                put("s", settings.accentBS)
                put("l", settings.accentBL)
            })
        }
        val profileObj = JSONObject().apply {
            put("email", settings.email)
            put("username", settings.username)
            put("displayName", settings.displayName)
            put("bio", settings.bio)
            put("roles", settings.roles)
            put("location", settings.location)
            put("avatarFileName", settings.avatarFileName)
            put("avatarData", settings.avatarData)
            put("bannerMode", settings.bannerMode)
            put("bannerFileName", settings.bannerFileName)
            put("bannerData", settings.bannerData)
            put("availabilityStatus", settings.availabilityStatus)
            put("dawSetup", settings.dawSetup)
            put("socialHandle", settings.socialHandle)
            put("websiteUrl", settings.websiteUrl)
        }
        root.put("folders", fArr)
        root.put("tracks", tArr)
        root.put("cfg", cfgObj)
        root.put("profile", profileObj)
        return root.toString(2)
    }

    suspend fun restoreBackupJson(
        userId: String,
        rawJson: String
    ): Result<Unit> {
        if (isGuest(userId)) {
            return runCatching {
                val root = JSONObject(rawJson)
                val fArr = root.getJSONArray("folders")
                val tArr = root.getJSONArray("tracks")
                val folderIdMap = mutableMapOf<String, String>()
                val now = Timestamp(Date())
                val restoredFolders = mutableListOf<ProjectFolder>()
                for (i in 0 until fArr.length()) {
                    val obj = fArr.getJSONObject(i)
                    val oldId = obj.optString("id", "f_$i")
                    val newId = guestStore!!.newId("gf")
                    folderIdMap[oldId] = newId
                    restoredFolders.add(
                        ProjectFolder(
                            id = newId,
                            userId = userId,
                            type = ProjectType.fromKey(obj.optString("type", "album")).key,
                            name = obj.optString("name", "Untitled").trim().ifEmpty { "Untitled" }.take(80),
                            genre = obj.optString("genre", "").take(200),
                            mood = obj.optString("mood", "").take(120),
                            targetDate = obj.optString("date", "").take(40),
                            notes = obj.optString("notes", "").take(2000),
                            status = TrackStatus.fromLabel(obj.optString("status", "Idea")).label,
                            coverFileName = obj.optString("coverFileName", "").take(200),
                            coverData = obj.optString("coverData", "").take(240000),
                            orderIndex = obj.optLong("order", i.toLong()).coerceIn(0L, 100000L),
                            createdAt = now,
                            updatedAt = now
                        )
                    )
                }
                val restoredTracks = mutableListOf<TrackItem>()
                for (i in 0 until tArr.length()) {
                    val obj = tArr.getJSONObject(i)
                    val mappedFolderId = folderIdMap[obj.optString("folderId", "")] ?: continue
                    val rawBpm = obj.opt("bpm")?.toString()?.toLongOrNull() ?: 0L
                    restoredTracks.add(
                        TrackItem(
                            id = guestStore!!.newId("gt"),
                            userId = userId,
                            folderId = mappedFolderId,
                            name = obj.optString("name", "Untitled").trim().ifEmpty { "Untitled" }.take(80),
                            genre = obj.optString("genre", "").take(200),
                            bpm = sanitizeBpm(rawBpm),
                            mood = obj.optString("mood", "").take(120),
                            status = TrackStatus.fromLabel(obj.optString("status", "Idea")).label,
                            lyrics = obj.optString("lyrics", "").take(30000),
                            notes = obj.optString("notes", "").take(5000),
                            coverFileName = obj.optString("coverFileName", "").take(200),
                            coverData = obj.optString("coverData", "").take(240000),
                            orderIndex = obj.optLong("order", i.toLong()).coerceIn(0L, 100000L),
                            createdAt = now,
                            updatedAt = now
                        )
                    )
                }
                val cfg = root.optJSONObject("cfg")
                guestStore!!.update { s ->
                    val nextSettings = if (cfg != null) {
                        val a = cfg.optJSONObject("a")
                        val b = cfg.optJSONObject("b")
                        s.settings.copy(
                            theme = cfg.optString("theme", s.settings.theme).takeIf { it in listOf("auto", "light", "dark") } ?: s.settings.theme,
                            fxEnabled = cfg.optString("fx", "on") != "off",
                            fxSpeed = cfg.optDouble("fxSpeed", s.settings.fxSpeed).let { if (it.isNaN() || it <= 0.0) 0.25 else it.coerceIn(0.25, 3.0) },
                            accentMode = cfg.optString("mode", s.settings.accentMode).takeIf { it in listOf("solid", "grad") } ?: s.settings.accentMode,
                            accentAH = (a?.optLong("h", s.settings.accentAH) ?: s.settings.accentAH).coerceIn(0L, 360L),
                            accentAS = (a?.optLong("s", s.settings.accentAS) ?: s.settings.accentAS).coerceIn(0L, 100L),
                            accentAL = (a?.optLong("l", s.settings.accentAL) ?: s.settings.accentAL).coerceIn(0L, 100L),
                            accentBH = (b?.optLong("h", s.settings.accentBH) ?: s.settings.accentBH).coerceIn(0L, 360L),
                            accentBS = (b?.optLong("s", s.settings.accentBS) ?: s.settings.accentBS).coerceIn(0L, 100L),
                            accentBL = (b?.optLong("l", s.settings.accentBL) ?: s.settings.accentBL).coerceIn(0L, 100L),
                            accentAngleDeg = cfg.optLong("angle", s.settings.accentAngleDeg).coerceIn(0L, 360L),
                            updatedAt = now
                        )
                    } else s.settings
                    s.copy(
                        settings = nextSettings,
                        folders = restoredFolders,
                        tracks = restoredTracks,
                        memos = emptyList(),
                        versions = emptyList()
                    )
                }
            }
        }
        return try {
            val uid = requireSignedInOwner(userId)
            val root = JSONObject(rawJson)
            val fArr = root.getJSONArray("folders")
            val tArr = root.getJSONArray("tracks")

            val existingFolders = foldersCol(uid).get().await()
            val existingTracks = tracksCol(uid).get().await()
            val existingMemos = memosCol(uid).get().await()

            val deleteOps = mutableListOf<com.google.firebase.firestore.DocumentReference>()
            existingMemos.documents.forEach { deleteOps.add(it.reference) }
            existingTracks.documents.forEach { deleteOps.add(it.reference) }
            existingFolders.documents.forEach { deleteOps.add(it.reference) }

            deleteOps.chunked(400).forEach { chunk ->
                val batch = db.batch()
                chunk.forEach { batch.delete(it) }
                batch.commit().await()
            }

            val folderIdMap = mutableMapOf<String, String>()
            val pendingCreates = mutableListOf<Pair<com.google.firebase.firestore.DocumentReference, Map<String, Any>>>()

            for (i in 0 until fArr.length()) {
                val obj = fArr.getJSONObject(i)
                val oldId = obj.optString("id", "f_$i")
                val docRef = foldersCol(uid).document()
                folderIdMap[oldId] = docRef.id
                val type = ProjectType.fromKey(obj.optString("type", "album")).key
                val name = obj.optString("name", "Untitled").trim().ifEmpty { "Untitled" }.take(80)
                val status = TrackStatus.fromLabel(obj.optString("status", "Idea")).label
                val payload = mapOf(
                    "userId" to uid,
                    "type" to type,
                    "name" to name,
                    "genre" to obj.optString("genre", "").take(200),
                    "mood" to obj.optString("mood", "").take(120),
                    "targetDate" to obj.optString("date", "").take(40),
                    "notes" to obj.optString("notes", "").take(2000),
                    "status" to status,
                    "coverFileName" to obj.optString("coverFileName", "").take(200),
                    "coverData" to obj.optString("coverData", "").take(240000),
                    "orderIndex" to obj.optLong("order", i.toLong()).coerceIn(0L, 100000L),
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
                pendingCreates.add(docRef to payload)
            }

            for (i in 0 until tArr.length()) {
                val obj = tArr.getJSONObject(i)
                val mappedFolderId = folderIdMap[obj.optString("folderId", "")] ?: continue
                val docRef = tracksCol(uid).document()
                val rawBpm = obj.opt("bpm")?.toString()?.toLongOrNull() ?: 0L
                val name = obj.optString("name", "Untitled").trim().ifEmpty { "Untitled" }.take(80)
                val status = TrackStatus.fromLabel(obj.optString("status", "Idea")).label
                val payload = mapOf(
                    "userId" to uid,
                    "folderId" to mappedFolderId,
                    "name" to name,
                    "genre" to obj.optString("genre", "").take(200),
                    "bpm" to sanitizeBpm(rawBpm),
                    "mood" to obj.optString("mood", "").take(120),
                    "status" to status,
                    "lyrics" to obj.optString("lyrics", "").take(30000),
                    "notes" to obj.optString("notes", "").take(5000),
                    "coverFileName" to obj.optString("coverFileName", "").take(200),
                    "coverData" to obj.optString("coverData", "").take(240000),
                    "orderIndex" to obj.optLong("order", i.toLong()).coerceIn(0L, 100000L),
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
                pendingCreates.add(docRef to payload)
            }

            pendingCreates.chunked(400).forEach { chunk ->
                val batch = db.batch()
                chunk.forEach { (ref, payload) -> batch.set(ref, payload) }
                batch.commit().await()
            }

            val cfg = root.optJSONObject("cfg")
            val profile = root.optJSONObject("profile")
            val updates = mutableMapOf<String, Any>("updatedAt" to FieldValue.serverTimestamp())
            if (cfg != null) {
                val a = cfg.optJSONObject("a")
                val b = cfg.optJSONObject("b")
                val theme = cfg.optString("theme", "dark").takeIf { it in listOf("auto", "light", "dark") } ?: "dark"
                val accentMode = cfg.optString("mode", "grad").takeIf { it in listOf("solid", "grad") } ?: "grad"
                updates["theme"] = theme
                updates["fxEnabled"] = cfg.optString("fx", "on") != "off"
                updates["fxSpeed"] = cfg.optDouble("fxSpeed", 0.25).let { if (it.isNaN() || it <= 0.0) 0.25 else it.coerceIn(0.25, 3.0) }
                updates["accentMode"] = accentMode
                updates["accentAH"] = (a?.optLong("h", 222L) ?: 222L).coerceIn(0L, 360L)
                updates["accentAS"] = (a?.optLong("s", 88L) ?: 88L).coerceIn(0L, 100L)
                updates["accentAL"] = (a?.optLong("l", 38L) ?: 38L).coerceIn(0L, 100L)
                updates["accentBH"] = (b?.optLong("h", 198L) ?: 198L).coerceIn(0L, 360L)
                updates["accentBS"] = (b?.optLong("s", 94L) ?: 94L).coerceIn(0L, 100L)
                updates["accentBL"] = (b?.optLong("l", 64L) ?: 64L).coerceIn(0L, 100L)
                updates["accentAngleDeg"] = cfg.optLong("angle", 135L).coerceIn(0L, 360L)
            }
            if (profile != null) {
                val pEmail = profile.optString("email", "")
                val pUser = profile.optString("username", "")
                val pDisplay = profile.optString("displayName", "")
                if (ProfileValidation.validateEmail(pEmail) == null) {
                    updates["email"] = ProfileValidation.normalizeEmail(pEmail).take(120)
                }
                if (ProfileValidation.validateUsername(pUser) == null) {
                    updates["username"] = ProfileValidation.normalizeUsername(pUser).take(20)
                }
                if (pDisplay.isNotBlank()) {
                    updates["displayName"] = pDisplay.trim().take(40)
                }
                updates["bio"] = profile.optString("bio", "").take(300)
                updates["roles"] = profile.optString("roles", "").take(200)
                updates["location"] = profile.optString("location", "").take(80)
                val restoredAvatarData = profile.optString("avatarData", "").take(240000)
                val restoredAvatarFile = profile.optString("avatarFileName", "").take(200)
                if (restoredAvatarData.isNotBlank() || restoredAvatarFile.isNotBlank()) {
                    updates["avatarFileName"] = restoredAvatarFile
                    updates["avatarData"] = restoredAvatarData
                }
                val restoredBannerMode = profile.optString("bannerMode", "").takeIf {
                    it in listOf(BannerModes.SOLID, BannerModes.GRADIENT, BannerModes.MEDIA)
                }
                val restoredBannerFile = profile.optString("bannerFileName", "").take(200)
                val restoredBannerData = profile.optString("bannerData", "").take(240000)
                if (restoredBannerMode != null) {
                    updates["bannerMode"] = restoredBannerMode
                    updates["bannerFileName"] = restoredBannerFile
                    updates["bannerData"] = if (restoredBannerMode == BannerModes.MEDIA) restoredBannerData else ""
                }
                updates["availabilityStatus"] = AvailabilityStatus.fromKey(profile.optString("availabilityStatus", "open")).key
                updates["dawSetup"] = profile.optString("dawSetup", "").take(100)
                updates["socialHandle"] = profile.optString("socialHandle", "").take(80)
                updates["websiteUrl"] = profile.optString("websiteUrl", "").take(160)
            }
            if (updates.size > 1) {
                userDoc(uid).update(updates).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, "users/$userId")
            Result.failure(e)
        }
    }

    // --- Portable Folder & Version Snapshot Imports ---

    suspend fun importFolderBundle(
        userId: String,
        bundle: ImportedStudioPayload.FolderBundle,
        localMediaStore: LocalMediaStore
    ): Result<String> {
        val folderName = bundle.folder.name.trim().ifEmpty { "Imported Folder" }.take(80)
        val folderType = ProjectType.fromKey(bundle.folder.type).key
        val folderStatus = TrackStatus.fromLabel(bundle.folder.status).label
        val folderCoverData = bundle.folder.coverData.take(240000)

        if (isGuest(userId)) {
            val newFolderId = guestStore!!.saveFolder(
                ProjectFolder(
                    userId = userId,
                    type = folderType,
                    name = folderName,
                    genre = bundle.folder.genre.trim().take(200),
                    mood = bundle.folder.mood.trim().take(120),
                    targetDate = bundle.folder.targetDate.trim().take(40),
                    notes = bundle.folder.notes.trim().take(2000),
                    status = folderStatus,
                    coverData = folderCoverData,
                    orderIndex = bundle.folder.orderIndex.coerceIn(0L, 100000L)
                )
            )
            val trackIdMap = mutableMapOf<String, String>()
            bundle.tracks.sortedBy { it.orderIndex }.forEachIndexed { idx, srcTrack ->
                val newTrackId = guestStore.saveTrack(
                    TrackItem(
                        userId = userId,
                        folderId = newFolderId,
                        name = srcTrack.name.trim().ifEmpty { "Untitled" }.take(80),
                        genre = srcTrack.genre.trim().take(200),
                        bpm = sanitizeBpm(srcTrack.bpm),
                        mood = srcTrack.mood.trim().take(120),
                        status = srcTrack.trackStatus().label,
                        lyrics = srcTrack.lyrics.take(30000),
                        altLyrics = srcTrack.altLyrics.take(30000),
                        notes = srcTrack.notes.take(5000),
                        coverData = srcTrack.coverData.take(240000),
                        orderIndex = idx.toLong().coerceIn(0L, 100000L),
                        references = srcTrack.references.take(SongReference.MAX_SONG_REFERENCES)
                    )
                )
                if (srcTrack.id.isNotBlank()) trackIdMap[srcTrack.id] = newTrackId
            }
            for (srcMemo in bundle.memos) {
                val mappedTrackId = trackIdMap[srcMemo.trackId] ?: continue
                val fileName = if (srcMemo.audioData.isNotBlank()) {
                    localMediaStore.writeBase64AudioToMemos(srcMemo.audioData, srcMemo.audioFileName)
                } else ""
                guestStore.saveMemo(
                    VoiceMemoItem(
                        userId = userId,
                        trackId = mappedTrackId,
                        folderId = newFolderId,
                        name = srcMemo.name.trim().ifEmpty { "Imported Memo" }.take(80),
                        structureLabel = srcMemo.structureLabel.trim().take(40),
                        durationMs = srcMemo.durationMs.coerceIn(0L, 3600000L),
                        audioFileName = fileName,
                        audioData = srcMemo.audioData.take(700000)
                    )
                )
            }
            return Result.success(newFolderId)
        }

        val folderRef = foldersCol(userId).document()
        return try {
            val uid = requireSignedInOwner(userId)
            val newFolderId = folderRef.id
            val trackIdMap = mutableMapOf<String, String>()
            val creates = mutableListOf<Pair<com.google.firebase.firestore.DocumentReference, Map<String, Any>>>()

            creates.add(
                folderRef to mapOf(
                    "userId" to uid,
                    "type" to folderType,
                    "name" to folderName,
                    "genre" to bundle.folder.genre.trim().take(200),
                    "mood" to bundle.folder.mood.trim().take(120),
                    "targetDate" to bundle.folder.targetDate.trim().take(40),
                    "notes" to bundle.folder.notes.trim().take(2000),
                    "status" to folderStatus,
                    "coverFileName" to "",
                    "coverData" to folderCoverData,
                    "orderIndex" to bundle.folder.orderIndex.coerceIn(0L, 100000L),
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )

            bundle.tracks.sortedBy { it.orderIndex }.take(100).forEachIndexed { idx, srcTrack ->
                val tRef = tracksCol(uid).document()
                if (srcTrack.id.isNotBlank()) trackIdMap[srcTrack.id] = tRef.id
                val payload = mutableMapOf<String, Any>(
                    "userId" to uid,
                    "folderId" to newFolderId,
                    "name" to srcTrack.name.trim().ifEmpty { "Untitled" }.take(80),
                    "genre" to srcTrack.genre.trim().take(200),
                    "bpm" to sanitizeBpm(srcTrack.bpm),
                    "mood" to srcTrack.mood.trim().take(120),
                    "status" to srcTrack.trackStatus().label,
                    "lyrics" to srcTrack.lyrics.take(30000),
                    "notes" to srcTrack.notes.take(5000),
                    "coverFileName" to "",
                    "coverData" to srcTrack.coverData.take(240000),
                    "orderIndex" to idx.toLong().coerceIn(0L, 100000L),
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
                if (srcTrack.altLyrics.isNotBlank()) {
                    payload["altLyrics"] = srcTrack.altLyrics.take(30000)
                }
                if (srcTrack.references.isNotEmpty()) {
                    payload["references"] = srcTrack.references.take(SongReference.MAX_SONG_REFERENCES).map { it.toMap() }
                }
                creates.add(tRef to payload)
            }

            bundle.memos.take(60).forEach { srcMemo ->
                val mappedTrackId = trackIdMap[srcMemo.trackId] ?: return@forEach
                val cleanAudioData = srcMemo.audioData.take(700000)
                if (cleanAudioData.isBlank()) return@forEach
                val fileName = localMediaStore.writeBase64AudioToMemos(cleanAudioData, srcMemo.audioFileName)
                if (fileName.isBlank()) return@forEach
                val mRef = trackMemosCol(uid, mappedTrackId).document()
                creates.add(
                    mRef to mapOf(
                        "userId" to uid,
                        "trackId" to mappedTrackId,
                        "folderId" to newFolderId,
                        "name" to srcMemo.name.trim().ifEmpty { "Imported Memo" }.take(80),
                        "structureLabel" to srcMemo.structureLabel.trim().take(40),
                        "authorId" to uid,
                        "authorUsername" to "",
                        "authorDisplayName" to "Imported",
                        "durationMs" to srcMemo.durationMs.coerceIn(0L, 3600000L),
                        "audioFileName" to fileName.take(200),
                        "audioData" to cleanAudioData,
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
            }

            creates.chunked(400).forEach { chunk ->
                val batch = db.batch()
                chunk.forEach { (ref, payload) -> batch.set(ref, payload) }
                batch.commit().await()
            }
            Result.success(newFolderId)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, folderRef.path)
            Result.failure(e)
        }
    }

    suspend fun importVersionSnapshot(
        ownerId: String,
        entry: VersionHistoryEntry,
        targetFolderId: String = "",
        targetTrackId: String = "",
        mySettings: UserSettings
    ): Result<String> {
        val resolvedFolderId = targetFolderId.ifBlank { entry.folderId }
        val resolvedTrackId = targetTrackId.ifBlank { entry.trackId }

        if (entry.scopeType == "folder" && resolvedFolderId.isBlank()) {
            // Re-materialize as a brand new folder if no target folder was provided
            val newFolderName = entry.folderName.trim().ifEmpty { entry.summaryTitle() }.take(80)
            val newFolderType = ProjectType.fromKey(entry.folderType)
            val createdFolderId = createFolder(
                userId = ownerId,
                type = newFolderType,
                name = newFolderName,
                genre = entry.folderGenre,
                mood = entry.folderMood,
                targetDate = entry.folderTargetDate,
                notes = entry.folderNotes,
                coverFileName = "",
                coverData = entry.folderCoverData,
                orderIndex = 0L
            ).getOrElse { return Result.failure(it) }

            entry.tracks.sortedBy { it.orderIndex }.forEachIndexed { idx, st ->
                createTrack(
                    ownerId = ownerId,
                    folderId = createdFolderId,
                    name = st.name,
                    genre = st.genre,
                    bpm = st.bpm,
                    mood = st.mood,
                    coverFileName = "",
                    coverData = st.coverData,
                    orderIndex = idx.toLong(),
                    lyrics = st.lyrics,
                    notes = st.notes,
                    status = TrackStatus.fromLabel(st.status)
                )
            }
            return Result.success(createdFolderId)
        }

        if (entry.scopeType == "track" && resolvedTrackId.isBlank()) {
            return Result.failure(IllegalArgumentException("Open the target track's Version History to import a track snapshot."))
        }

        if (isGuest(ownerId)) {
            val id = guestStore!!.saveVersion(
                entry.copy(
                    id = "",
                    ownerId = ownerId,
                    folderId = resolvedFolderId,
                    trackId = if (entry.scopeType == "track") resolvedTrackId else "",
                    label = entry.summaryTitle(),
                    saveKind = "manual",
                    authorDisplayName = mySettings.effectiveTitle()
                )
            )
            return Result.success(id)
        }

        val docRef = if (entry.scopeType == "folder") {
            folderVersionsCol(ownerId, resolvedFolderId).document()
        } else {
            trackVersionsCol(ownerId, resolvedTrackId).document()
        }
        return try {
            val uid = requireSignedIn()
            val payload = mapOf(
                "scopeType" to if (entry.scopeType == "folder") "folder" else "track",
                "ownerId" to ownerId,
                "folderId" to resolvedFolderId,
                "trackId" to if (entry.scopeType == "track") resolvedTrackId else "",
                "label" to entry.summaryTitle().take(80),
                "saveKind" to "manual",
                "authorId" to uid,
                "authorUsername" to ProfileValidation.normalizeUsername(mySettings.username).take(20),
                "authorDisplayName" to mySettings.effectiveTitle().take(40),
                "folderType" to entry.folderType.takeIf { it in listOf("album", "ep", "single", "") }.orEmpty(),
                "folderName" to entry.folderName.take(80),
                "folderGenre" to entry.folderGenre.take(200),
                "folderMood" to entry.folderMood.take(120),
                "folderTargetDate" to entry.folderTargetDate.take(40),
                "folderNotes" to entry.folderNotes.take(2000),
                "folderStatus" to entry.folderStatus.take(30),
                "folderCoverFileName" to "",
                "folderCoverData" to entry.folderCoverData.take(240000),
                "trackName" to entry.trackName.take(80),
                "trackGenre" to entry.trackGenre.take(200),
                "trackBpm" to sanitizeBpm(entry.trackBpm),
                "trackMood" to entry.trackMood.take(120),
                "trackStatus" to entry.trackStatus.take(30),
                "trackLyrics" to entry.trackLyrics.take(30000),
                "trackNotes" to entry.trackNotes.take(5000),
                "trackCoverFileName" to "",
                "trackCoverData" to entry.trackCoverData.take(240000),
                "tracks" to entry.tracks.take(100).map { it.toMap() },
                "createdAt" to FieldValue.serverTimestamp()
            )
            docRef.set(payload).await()
            Result.success(docRef.id)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, docRef.path)
            Result.failure(e)
        }
    }

    // --- Lyric Idea Vault ---

    fun observeVaultItems(userId: String): Flow<List<LyricVaultItem>> {
        if (userId.isBlank()) return flowOf(emptyList())
        if (isGuest(userId)) return guestStore!!.vaultItemsFlow
        return vaultItemsCol(userId)
            .snapshots()
            .map { snap ->
                snap.toObjects(LyricVaultItem::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                    .sortedByDescending { it.updatedAt?.toDate()?.time ?: it.createdAt?.toDate()?.time ?: 0L }
            }
            .catch { error ->
                val firestoreError = unwrapFirestoreException(error)
                if (firestoreError == null && error is CancellationException) throw error
                emit(emptyList())
            }
    }

    suspend fun saveVaultItem(
        userId: String,
        trackId: String,
        sectionLabel: String,
        text: String,
        tags: String,
        existingId: String = ""
    ): Result<String> {
        val cleanText = text.trim().take(1000)
        if (cleanText.isBlank()) return Result.failure(IllegalArgumentException("Enter a lyric idea first."))
        val cleanSection = sectionLabel.trim().take(60)
        val cleanTags = tags.trim().take(200)
        val cleanTrackId = trackId.trim().take(128)
        if (isGuest(userId)) {
            val id = guestStore!!.saveVaultItem(
                LyricVaultItem(
                    id = existingId,
                    userId = userId,
                    trackId = cleanTrackId,
                    sectionLabel = cleanSection,
                    text = cleanText,
                    tags = cleanTags
                )
            )
            return Result.success(id)
        }
        val docRef = if (existingId.isNotBlank()) vaultItemsCol(userId).document(existingId) else vaultItemsCol(userId).document()
        return try {
            val uid = requireSignedInOwner(userId)
            if (existingId.isNotBlank()) {
                docRef.update(
                    mapOf(
                        "trackId" to cleanTrackId,
                        "sectionLabel" to cleanSection,
                        "text" to cleanText,
                        "tags" to cleanTags,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            } else {
                docRef.set(
                    mapOf(
                        "userId" to uid,
                        "trackId" to cleanTrackId,
                        "sectionLabel" to cleanSection,
                        "text" to cleanText,
                        "tags" to cleanTags,
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            }
            Result.success(docRef.id)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, docRef.path)
            Result.failure(e)
        }
    }

    suspend fun deleteVaultItem(userId: String, itemId: String): Result<Unit> {
        if (isGuest(userId)) {
            guestStore!!.deleteVaultItem(itemId)
            return Result.success(Unit)
        }
        val docRef = vaultItemsCol(userId).document(itemId)
        return try {
            requireSignedInOwner(userId)
            docRef.delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, docRef.path)
            Result.failure(e)
        }
    }

    // --- Live Setlist Builder ---

    fun observeSetlists(userId: String): Flow<List<SetlistItem>> {
        if (userId.isBlank()) return flowOf(emptyList())
        if (isGuest(userId)) return guestStore!!.setlistsFlow
        return setlistsCol(userId)
            .snapshots()
            .map { snap ->
                snap.toObjects(SetlistItem::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                    .sortedByDescending { it.updatedAt?.toDate()?.time ?: it.createdAt?.toDate()?.time ?: 0L }
            }
            .catch { error ->
                val firestoreError = unwrapFirestoreException(error)
                if (firestoreError == null && error is CancellationException) throw error
                emit(emptyList())
            }
    }

    suspend fun saveSetlist(userId: String, setlist: SetlistItem): Result<String> {
        val cleanTitle = setlist.title.trim().ifEmpty { "Live Setlist" }.take(80)
        val cleanVenue = setlist.venueOrDate.trim().take(120)
        val cleanNotes = setlist.notes.trim().take(1000)
        val safeSort = SortMode.fromKey(setlist.sortMode).key
        val cleanTracks = setlist.tracks.take(100).mapIndexed { idx, t ->
            t.copy(orderIndex = idx.toLong())
        }
        if (isGuest(userId)) {
            val id = guestStore!!.saveSetlist(
                setlist.copy(
                    userId = userId,
                    title = cleanTitle,
                    venueOrDate = cleanVenue,
                    notes = cleanNotes,
                    sortMode = safeSort,
                    tracks = cleanTracks
                )
            )
            return Result.success(id)
        }
        val docRef = if (setlist.id.isNotBlank()) setlistsCol(userId).document(setlist.id) else setlistsCol(userId).document()
        return try {
            val uid = requireSignedInOwner(userId)
            val trackMaps = cleanTracks.map { it.toMap() }
            if (setlist.id.isNotBlank()) {
                docRef.update(
                    mapOf(
                        "title" to cleanTitle,
                        "venueOrDate" to cleanVenue,
                        "notes" to cleanNotes,
                        "sortMode" to safeSort,
                        "tracks" to trackMaps,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            } else {
                docRef.set(
                    mapOf(
                        "userId" to uid,
                        "title" to cleanTitle,
                        "venueOrDate" to cleanVenue,
                        "notes" to cleanNotes,
                        "sortMode" to safeSort,
                        "tracks" to trackMaps,
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            }
            Result.success(docRef.id)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, docRef.path)
            Result.failure(e)
        }
    }

    suspend fun deleteSetlist(userId: String, setlistId: String): Result<Unit> {
        if (isGuest(userId)) {
            guestStore!!.deleteSetlist(setlistId)
            return Result.success(Unit)
        }
        val docRef = setlistsCol(userId).document(setlistId)
        return try {
            requireSignedInOwner(userId)
            docRef.delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, docRef.path)
            Result.failure(e)
        }
    }

    suspend fun deleteUserStudioCascade(
        userId: String,
        knownUsername: String = ""
    ): Result<Unit> {
        if (isGuest(userId)) {
            guestStore!!.update { GuestStudioStore.Snapshot() }
            return Result.success(Unit)
        }
        return try {
            val uid = requireSignedInOwner(userId)
            val refsToDelete = mutableListOf<com.google.firebase.firestore.DocumentReference>()

            val legacyMemosSnap = runCatching { memosCol(uid).get().await() }.getOrNull()
            legacyMemosSnap?.documents?.forEach { refsToDelete.add(it.reference) }

            val tracksSnap = tracksCol(uid).get().await()
            tracksSnap.documents.forEach { trackDoc ->
                val trackMemosSnap = trackMemosCol(uid, trackDoc.id).get().await()
                trackMemosSnap.documents.forEach { refsToDelete.add(it.reference) }
                val trackVersSnap = runCatching { trackVersionsCol(uid, trackDoc.id).get().await() }.getOrNull()
                trackVersSnap?.documents?.forEach { refsToDelete.add(it.reference) }
                refsToDelete.add(trackDoc.reference)
            }

            val foldersSnap = foldersCol(uid).get().await()
            foldersSnap.documents.forEach { folderDoc ->
                val folderVersSnap = runCatching { folderVersionsCol(uid, folderDoc.id).get().await() }.getOrNull()
                folderVersSnap?.documents?.forEach { refsToDelete.add(it.reference) }
                refsToDelete.add(folderDoc.reference)
            }

            val vaultSnap = runCatching { vaultItemsCol(uid).get().await() }.getOrNull()
            vaultSnap?.documents?.forEach { refsToDelete.add(it.reference) }

            val setlistSnap = runCatching { setlistsCol(uid).get().await() }.getOrNull()
            setlistSnap?.documents?.forEach { refsToDelete.add(it.reference) }

            refsToDelete.chunked(400).forEach { chunk ->
                val batch = db.batch()
                chunk.forEach { batch.delete(it) }
                batch.commit().await()
            }

            val uRef = userDoc(uid)
            val uSnap = uRef.get().await()
            val candidateUsernames = linkedSetOf<String>().apply {
                val fromDoc = uSnap.getString("username").orEmpty().trim().lowercase()
                val fromKnown = knownUsername.trim().lowercase()
                if (fromDoc.isNotBlank()) add(fromDoc)
                if (fromKnown.isNotBlank()) add(fromKnown)
            }
            for (uname in candidateUsernames) {
                val claimRef = usernamesCol().document(uname)
                val claimSnap = claimRef.get().await()
                if (claimSnap.exists() && claimSnap.getString("userId") == uid) {
                    claimRef.delete().await()
                }
            }
            if (uSnap.exists()) {
                uRef.delete().await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, "users/$userId")
            Result.failure(e)
        }
    }

    private fun sanitizeBpm(bpm: Long): Long {
        if (bpm <= 0L) return 0L
        return bpm.coerceIn(20L, 300L)
    }

    private fun unwrapFirestoreException(error: Throwable): FirebaseFirestoreException? =
        generateSequence(error) { it.cause }
            .filterIsInstance<FirebaseFirestoreException>()
            .firstOrNull()

    companion object {
        private val VALID_DISPLAY_NAME_FONTS = setOf("default", "outfit", "lora", "mono", "serif", "cursive")

        fun buildInitialUserSettingsPayload(
            uid: String,
            rawEmail: String,
            rawDisplayName: String
        ): Map<String, Any> {
            val cleanEmail = ProfileValidation.normalizeEmail(rawEmail)
                .take(120)
                .takeIf { ProfileValidation.validateEmail(it) == null }
                .orEmpty()
            val cleanDisplayName = rawDisplayName.trim().take(40)
            return mapOf(
                "userId" to uid,
                "email" to cleanEmail,
                "username" to "",
                "displayName" to cleanDisplayName,
                "profileSetupDone" to false,
                "bio" to "",
                "roles" to "",
                "location" to "",
                "avatarFileName" to "",
                "avatarData" to "",
                "bannerMode" to BannerModes.GRADIENT,
                "bannerFileName" to "",
                "bannerData" to "",
                "bannerAH" to 222L,
                "bannerAS" to 88L,
                "bannerAL" to 38L,
                "bannerBH" to 198L,
                "bannerBS" to 94L,
                "bannerBL" to 64L,
                "availabilityStatus" to AvailabilityStatus.OPEN.key,
                "dawSetup" to "",
                "socialHandle" to "",
                "websiteUrl" to "",
                "showEmailOnProfile" to false,
                "pinnedTrackId" to "",
                "pinnedFolderId" to "",
                "theme" to "dark",
                "fxEnabled" to true,
                "fxSpeed" to 0.25,
                "accentMode" to "grad",
                "accentAH" to 222L,
                "accentAS" to 88L,
                "accentAL" to 38L,
                "accentBH" to 198L,
                "accentBS" to 94L,
                "accentBL" to 64L,
                "accentAngleDeg" to 135L,
                "profileUiTheme" to "",
                "profileThemeMode" to "",
                "profileThemeAH" to 222L,
                "profileThemeAS" to 88L,
                "profileThemeAL" to 38L,
                "profileThemeBH" to 198L,
                "profileThemeBS" to 94L,
                "profileThemeBL" to 64L,
                "profileThemeAngleDeg" to 135L,
                "displayNameFont" to "default",
                "displayNameColorMode" to "",
                "displayNameColorAH" to 222L,
                "displayNameColorAS" to 88L,
                "displayNameColorAL" to 60L,
                "displayNameColorBH" to 198L,
                "displayNameColorBS" to 94L,
                "displayNameColorBL" to 70L,
                "customStatusText" to "",
                "customStatusEmoji" to "",
                "customStatusExpiresAtMs" to 0L,
                "hideStudioMiniCover" to false,
                "hubSort" to "modified",
                "folderSort" to "modified",
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            )
        }

        private fun buildPublicProfileCreateMap(uid: String, s: UserSettings): Map<String, Any> {
            val safeBannerMode = s.bannerMode.takeIf {
                it in listOf(BannerModes.SOLID, BannerModes.GRADIENT, BannerModes.MEDIA)
            } ?: BannerModes.GRADIENT
            val cleanEmail = ProfileValidation.normalizeEmail(s.email)
                .take(120)
                .takeIf { ProfileValidation.validateEmail(it) == null }
                .orEmpty()
            val pubEmail = if (s.showEmailOnProfile &&
                cleanEmail.isNotBlank() &&
                !cleanEmail.endsWith("@users.absolutezero.app", ignoreCase = true)
            ) cleanEmail else ""
            val safeProfileUiTheme = s.profileUiTheme.takeIf { it in listOf("", "dark", "light") } ?: ""
            val safeProfileThemeMode = s.profileThemeMode.takeIf { it in listOf("", "solid", "grad") } ?: ""
            val safeDisplayNameFont = s.displayNameFont.trim().lowercase().takeIf { it in VALID_DISPLAY_NAME_FONTS } ?: "default"
            val safeDisplayNameColorMode = s.displayNameColorMode.takeIf { it in listOf("", "solid", "grad") } ?: ""
            return mapOf(
                "userId" to uid,
                "username" to s.username.trim().lowercase().take(20),
                "displayName" to s.displayName.trim().ifEmpty { s.username }.take(40),
                "bio" to s.bio.trim().take(300),
                "roles" to s.roles.trim().take(200),
                "location" to s.location.trim().take(80),
                "availabilityStatus" to AvailabilityStatus.fromKey(s.availabilityStatus).key,
                "dawSetup" to s.dawSetup.trim().take(100),
                "socialHandle" to s.socialHandle.trim().take(80),
                "websiteUrl" to s.websiteUrl.trim().take(160),
                "showEmailOnProfile" to s.showEmailOnProfile,
                "publicEmail" to pubEmail,
                "avatarData" to s.avatarData.take(240000),
                "bannerMode" to safeBannerMode,
                "bannerData" to if (safeBannerMode == BannerModes.MEDIA) s.bannerData.take(240000) else "",
                "bannerAH" to s.bannerAH.coerceIn(0L, 360L),
                "bannerAS" to s.bannerAS.coerceIn(0L, 100L),
                "bannerAL" to s.bannerAL.coerceIn(0L, 100L),
                "bannerBH" to s.bannerBH.coerceIn(0L, 360L),
                "bannerBS" to s.bannerBS.coerceIn(0L, 100L),
                "bannerBL" to s.bannerBL.coerceIn(0L, 100L),
                "pinnedTrackId" to s.pinnedTrackId.trim().take(128),
                "pinnedTrackTitle" to "",
                "pinnedFolderId" to s.pinnedFolderId.trim().take(128),
                "pinnedFolderName" to "",
                "profileUiTheme" to safeProfileUiTheme,
                "profileThemeMode" to safeProfileThemeMode,
                "profileThemeAH" to s.profileThemeAH.coerceIn(0L, 360L),
                "profileThemeAS" to s.profileThemeAS.coerceIn(0L, 100L),
                "profileThemeAL" to s.profileThemeAL.coerceIn(0L, 100L),
                "profileThemeBH" to s.profileThemeBH.coerceIn(0L, 360L),
                "profileThemeBS" to s.profileThemeBS.coerceIn(0L, 100L),
                "profileThemeBL" to s.profileThemeBL.coerceIn(0L, 100L),
                "profileThemeAngleDeg" to s.profileThemeAngleDeg.coerceIn(0L, 360L),
                "displayNameFont" to safeDisplayNameFont,
                "displayNameColorMode" to safeDisplayNameColorMode,
                "displayNameColorAH" to s.displayNameColorAH.coerceIn(0L, 360L),
                "displayNameColorAS" to s.displayNameColorAS.coerceIn(0L, 100L),
                "displayNameColorAL" to s.displayNameColorAL.coerceIn(0L, 100L),
                "displayNameColorBH" to s.displayNameColorBH.coerceIn(0L, 360L),
                "displayNameColorBS" to s.displayNameColorBS.coerceIn(0L, 100L),
                "displayNameColorBL" to s.displayNameColorBL.coerceIn(0L, 100L),
                "customStatusText" to s.customStatusText.trim().take(120),
                "customStatusEmoji" to s.customStatusEmoji.trim().take(8),
                "customStatusExpiresAtMs" to s.customStatusExpiresAtMs.coerceAtLeast(0L),
                "discoverable" to true,
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            )
        }

        suspend fun registerInitialUsernameAccountForSlot(
            db: FirebaseFirestore,
            user: FirebaseUser,
            rawEmail: String = "",
            rawUsername: String,
            rawDisplayName: String
        ): Result<UserSettings> {
            var hadClaimOrProfileConflict = false
            var hadTerminatedConflict = false
            var attemptedUsername = ""
            return try {
                val uid = user.uid
                val cleanUsername = ProfileValidation.normalizeUsername(rawUsername).take(20)
                attemptedUsername = cleanUsername
                val cleanDisplayName = rawDisplayName.trim().ifEmpty { cleanUsername }.take(40)
                val authEmail = ProfileValidation.normalizeEmail(rawEmail.ifBlank { user.email.orEmpty() })
                    .take(120)
                    .also {
                        ProfileValidation.validateRequiredEmail(it)?.let { err ->
                            throw IllegalArgumentException(err)
                        }
                    }

                val claimRef = db.collection("usernames").document(cleanUsername)
                val claimSnap = claimRef.get().await()
                if (claimSnap.exists() && claimSnap.getString("userId") != uid) {
                    hadClaimOrProfileConflict = true
                    if (claimSnap.getBoolean("terminated") == true) {
                        hadTerminatedConflict = true
                    }
                }

                val publicCollisionSnap = db.collection("publicProfiles")
                    .whereEqualTo("username", cleanUsername)
                    .limit(5)
                    .get()
                    .await()
                val stalePublicDocs = publicCollisionSnap.documents.filter { it.id != uid }
                if (stalePublicDocs.isNotEmpty()) {
                    hadClaimOrProfileConflict = true
                }

                val initialPayload = buildInitialUserSettingsPayload(uid, authEmail, cleanDisplayName).toMutableMap().apply {
                    this["username"] = cleanUsername
                    this["displayName"] = cleanDisplayName
                    this["profileSetupDone"] = true
                }
                val initialSettings = UserSettings(
                    userId = uid,
                    email = authEmail,
                    username = cleanUsername,
                    displayName = cleanDisplayName,
                    profileSetupDone = true
                )

                val batch = db.batch()
                for (stalePub in stalePublicDocs) {
                    val staleTrackSpot = stalePub.reference.collection("spotlights").document("track")
                    val staleFolderSpot = stalePub.reference.collection("spotlights").document("folder")
                    if (runCatching { staleTrackSpot.get().await().exists() }.getOrDefault(false)) {
                        batch.delete(staleTrackSpot)
                    }
                    if (runCatching { staleFolderSpot.get().await().exists() }.getOrDefault(false)) {
                        batch.delete(staleFolderSpot)
                    }
                    batch.delete(stalePub.reference)
                }
                batch.set(db.collection("users").document(uid), initialPayload)
                batch.set(db.collection("publicProfiles").document(uid), buildPublicProfileCreateMap(uid, initialSettings))
                if (claimSnap.exists()) {
                    if (claimSnap.getString("userId") == uid) {
                        batch.update(
                            claimRef,
                            mapOf(
                                "authEmail" to authEmail,
                                "updatedAt" to FieldValue.serverTimestamp()
                            )
                        )
                    } else {
                        batch.update(
                            claimRef,
                            mapOf(
                                "userId" to uid,
                                "authEmail" to authEmail,
                                "terminated" to false,
                                "updatedAt" to FieldValue.serverTimestamp()
                            )
                        )
                    }
                } else {
                    batch.set(
                        claimRef,
                        mapOf(
                            "userId" to uid,
                            "username" to cleanUsername,
                            "authEmail" to authEmail,
                            "createdAt" to FieldValue.serverTimestamp(),
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                    )
                }
                batch.commit().await()
                Result.success(initialSettings)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                val fsCode = generateSequence<Throwable>(e) { it.cause }
                    .filterIsInstance<FirebaseFirestoreException>()
                    .firstOrNull()?.code
                if (hadClaimOrProfileConflict &&
                    (fsCode == FirebaseFirestoreException.Code.PERMISSION_DENIED || fsCode == FirebaseFirestoreException.Code.ABORTED)
                ) {
                    val msg = if (hadTerminatedConflict) {
                        "Username @$attemptedUsername belonged to a terminated account and is permanently unavailable unless released by the app owner."
                    } else {
                        "Username @$attemptedUsername is already taken."
                    }
                    Result.failure(IllegalArgumentException(msg))
                } else {
                    Result.failure(e)
                }
            }
        }

        suspend fun ensureUserRecordForSlot(
            db: FirebaseFirestore,
            user: FirebaseUser
        ): Result<Unit> = try {
            val uid = user.uid
            val docRef = db.collection("users").document(uid)
            val authEmail = ProfileValidation.normalizeEmail(user.email.orEmpty())
                .take(120)
                .takeIf { ProfileValidation.validateEmail(it) == null }
                .orEmpty()
            val authDisplayName = user.displayName.orEmpty().trim().take(40)
            val snapshot = docRef.get().await()
            if (!snapshot.exists()) {
                docRef.set(buildInitialUserSettingsPayload(uid, authEmail, authDisplayName)).await()
            } else {
                val defaults = buildInitialUserSettingsPayload(uid, authEmail, authDisplayName)
                val repairs = mutableMapOf<String, Any>()
                val idRegex = Regex("^[a-zA-Z0-9_\\-]+$")

                for ((key, defaultValue) in defaults) {
                    if (key == "role" || key == "createdAt" || key == "updatedAt") continue
                    if (!snapshot.contains(key) || snapshot.get(key) == null) {
                        repairs[key] = defaultValue
                    }
                }

                if (!snapshot.contains("createdAt") || snapshot.getTimestamp("createdAt") == null) {
                    repairs["createdAt"] = FieldValue.serverTimestamp()
                }

                val existingEmail = snapshot.getString("email").orEmpty()
                if (authEmail.isNotBlank() && existingEmail != authEmail) {
                    repairs["email"] = authEmail
                } else if (existingEmail.isNotBlank() && ProfileValidation.validateEmail(existingEmail) != null) {
                    repairs["email"] = ""
                }

                val existingDisplay = snapshot.getString("displayName").orEmpty()
                if (existingDisplay.isBlank() && authDisplayName.isNotBlank()) {
                    repairs["displayName"] = authDisplayName
                } else if (existingDisplay.length > 40) {
                    repairs["displayName"] = existingDisplay.take(40)
                }

                val existingUsername = snapshot.getString("username").orEmpty()
                if (existingUsername.isNotEmpty() && ProfileValidation.validateUsername(existingUsername) != null) {
                    val normU = ProfileValidation.normalizeUsername(existingUsername).take(20)
                    repairs["username"] = if (ProfileValidation.validateUsername(normU) == null) normU else ""
                }

                val curTheme = snapshot.getString("theme").orEmpty()
                if (curTheme !in listOf("auto", "light", "dark")) repairs["theme"] = "dark"
                val curAccentMode = snapshot.getString("accentMode").orEmpty()
                if (curAccentMode !in listOf("solid", "grad")) repairs["accentMode"] = "grad"
                val curBannerMode = snapshot.getString("bannerMode").orEmpty()
                if (curBannerMode !in listOf(BannerModes.SOLID, BannerModes.GRADIENT, BannerModes.MEDIA)) {
                    repairs["bannerMode"] = BannerModes.GRADIENT
                }
                val curAvail = snapshot.getString("availabilityStatus").orEmpty()
                if (AvailabilityStatus.entries.none { it.key == curAvail }) {
                    repairs["availabilityStatus"] = AvailabilityStatus.OPEN.key
                }
                val curHubSort = snapshot.getString("hubSort").orEmpty()
                if (SortMode.entries.none { it.key == curHubSort }) repairs["hubSort"] = SortMode.MODIFIED.key
                val curFolderSort = snapshot.getString("folderSort").orEmpty()
                if (SortMode.entries.none { it.key == curFolderSort }) repairs["folderSort"] = SortMode.MODIFIED.key
                val curProfileUiTheme = snapshot.getString("profileUiTheme")
                if (curProfileUiTheme != null && curProfileUiTheme !in listOf("", "dark", "light")) {
                    repairs["profileUiTheme"] = ""
                }
                val curProfileThemeMode = snapshot.getString("profileThemeMode")
                if (curProfileThemeMode != null && curProfileThemeMode !in listOf("", "solid", "grad")) {
                    repairs["profileThemeMode"] = ""
                }
                val curNameFont = snapshot.getString("displayNameFont")
                if (curNameFont != null && curNameFont.trim().lowercase() !in VALID_DISPLAY_NAME_FONTS) {
                    repairs["displayNameFont"] = "default"
                }
                val curNameColorMode = snapshot.getString("displayNameColorMode")
                if (curNameColorMode != null && curNameColorMode !in listOf("", "solid", "grad")) {
                    repairs["displayNameColorMode"] = ""
                }

                fun clampLongField(field: String, range: LongRange) {
                    val value = snapshot.getLong(field) ?: return
                    val clamped = value.coerceIn(range.first, range.last)
                    if (clamped != value) repairs[field] = clamped
                }
                listOf(
                    "bannerAH", "bannerBH", "accentAH", "accentBH",
                    "profileThemeAH", "profileThemeBH",
                    "displayNameColorAH", "displayNameColorBH",
                    "accentAngleDeg", "profileThemeAngleDeg"
                ).forEach { clampLongField(it, 0L..360L) }
                listOf(
                    "bannerAS", "bannerBS", "accentAS", "accentBS",
                    "profileThemeAS", "profileThemeBS",
                    "displayNameColorAS", "displayNameColorBS"
                ).forEach { clampLongField(it, 0L..100L) }
                listOf(
                    "bannerAL", "bannerBL", "accentAL", "accentBL",
                    "profileThemeAL", "profileThemeBL",
                    "displayNameColorAL", "displayNameColorBL"
                ).forEach { clampLongField(it, 0L..100L) }

                val curPinnedTrack = snapshot.getString("pinnedTrackId").orEmpty()
                if (curPinnedTrack.isNotEmpty() && !idRegex.matches(curPinnedTrack)) repairs["pinnedTrackId"] = ""
                val curPinnedFolder = snapshot.getString("pinnedFolderId").orEmpty()
                if (curPinnedFolder.isNotEmpty() && !idRegex.matches(curPinnedFolder)) repairs["pinnedFolderId"] = ""

                if (repairs.isNotEmpty()) {
                    repairs["updatedAt"] = FieldValue.serverTimestamp()
                    docRef.update(repairs).await()
                }

                val freshSnapshot = if (repairs.isNotEmpty()) {
                    runCatching { docRef.get().await() }.getOrNull() ?: snapshot
                } else {
                    snapshot
                }

                val settingsObj = freshSnapshot.toObject(UserSettings::class.java)
                if (settingsObj != null && settingsObj.profileSetupDone && settingsObj.username.isNotBlank()) {
                    val normalizedU = ProfileValidation.normalizeUsername(settingsObj.username)
                    val claimSnap = if (normalizedU.length >= 3) {
                        runCatching { db.collection("usernames").document(normalizedU).get().await() }.getOrNull()
                    } else null
                    val handleAvailableOrMine = claimSnap == null || !claimSnap.exists() || claimSnap.getString("userId") == uid
                    if (normalizedU.length >= 3 && claimSnap != null && !claimSnap.exists()) {
                        runCatching {
                            db.collection("usernames").document(normalizedU).set(
                                mapOf(
                                    "userId" to uid,
                                    "username" to normalizedU,
                                    "authEmail" to (authEmail.ifBlank { ProfileValidation.syntheticAuthEmail(normalizedU) }),
                                    "createdAt" to FieldValue.serverTimestamp(),
                                    "updatedAt" to FieldValue.serverTimestamp()
                                )
                            ).await()
                        }
                    }
                    val pubRef = db.collection("publicProfiles").document(uid)
                    val pubSnap = pubRef.get().await()
                    if (handleAvailableOrMine && !pubSnap.exists()) {
                        pubRef.set(buildPublicProfileCreateMap(uid, settingsObj)).await()
                    } else if (pubSnap.exists()) {
                        val pubDefaults = buildPublicProfileCreateMap(uid, settingsObj)
                        val pubRepairs = mutableMapOf<String, Any>()
                        for ((key, defaultValue) in pubDefaults) {
                            if (key == "createdAt" || key == "updatedAt") continue
                            if (!pubSnap.contains(key) || pubSnap.get(key) == null) {
                                pubRepairs[key] = defaultValue
                            }
                        }
                        if (!pubSnap.contains("createdAt") || pubSnap.getTimestamp("createdAt") == null) {
                            pubRepairs["createdAt"] = FieldValue.serverTimestamp()
                        }
                        if (pubSnap.getBoolean("discoverable") != true) {
                            pubRepairs["discoverable"] = true
                        }
                        val pubShowEmail = pubSnap.getBoolean("showEmailOnProfile") ?: false
                        val curPubEmail = pubSnap.getString("publicEmail").orEmpty()
                        if (curPubEmail.isNotEmpty() && (!pubShowEmail || ProfileValidation.validateEmail(curPubEmail) != null)) {
                            pubRepairs["publicEmail"] = ""
                        }
                        if (pubSnap.getString("displayName").orEmpty().isBlank()) {
                            pubRepairs["displayName"] = settingsObj.displayName.trim().ifEmpty { normalizedU }.ifEmpty { "Artist" }.take(40)
                        }
                        if (pubRepairs.isNotEmpty()) {
                            pubRepairs["updatedAt"] = FieldValue.serverTimestamp()
                            pubRef.update(pubRepairs).await()
                        }
                    }
                }
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }

        suspend fun writeAvailabilityStatusForSlot(
            db: FirebaseFirestore,
            uid: String,
            status: AvailabilityStatus
        ): Result<Unit> = try {
            val docRef = db.collection("users").document(uid)
            val docExists = docRef.get().await().exists()
            if (!docExists) {
                Result.success(Unit)
            } else {
                val pubRef = db.collection("publicProfiles").document(uid)
                val pubExists = runCatching { pubRef.get().await().exists() }.getOrDefault(false)
                val batch = db.batch()
                batch.update(
                    docRef,
                    mapOf(
                        "availabilityStatus" to status.key,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
                if (pubExists) {
                    batch.update(
                        pubRef,
                        mapOf(
                            "availabilityStatus" to status.key,
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                    )
                }
                batch.commit().await()
                Result.success(Unit)
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }
}
