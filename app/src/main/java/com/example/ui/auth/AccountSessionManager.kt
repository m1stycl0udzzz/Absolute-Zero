package com.example.ui.auth

import android.content.Context
import android.util.Log
import com.example.R
import com.example.data.local.GuestStudioStore
import com.example.data.local.LocalMediaStore
import com.example.data.local.SavedAccountSession
import com.example.data.model.AvailabilityStatus
import com.example.data.model.ProfileValidation
import com.example.data.model.UserSettings
import com.example.data.repository.CollabRepository
import com.example.data.repository.SocialRepository
import com.example.data.repository.StudioRepository
import com.google.firebase.FirebaseApp
import com.google.firebase.auth.EmailAuthProvider
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.FirebaseAuthInvalidCredentialsException
import com.google.firebase.auth.FirebaseAuthInvalidUserException
import com.google.firebase.auth.FirebaseAuthRecentLoginRequiredException
import com.google.firebase.auth.FirebaseAuthUserCollisionException
import com.google.firebase.auth.FirebaseAuthWeakPasswordException
import com.google.firebase.auth.FirebaseUser
import com.google.firebase.auth.UserProfileChangeRequest
import com.google.firebase.firestore.FirebaseFirestore
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext

private const val MULTI_AUTH_TAG = "Auth"
private const val SLOT_PREFIX = "studio_slot_"

data class AccountSessionState(
    val isInitializing: Boolean = true,
    val activeAccount: SavedAccountSession? = null,
    val accounts: List<SavedAccountSession> = emptyList(),
    val signOutEpoch: Int = 0
)

class AccountSessionManager(
    context: Context,
    private val localMediaStore: LocalMediaStore
) {
    private val appContext = context.applicationContext
    private val mutex = Mutex()

    private val _state = MutableStateFlow(AccountSessionState())
    val state = _state.asStateFlow()

    suspend fun initialize() {
        mutex.withLock {
            val savedSessions = localMediaStore.readSavedAccountsOnce()
            val savedActiveUid = localMediaStore.readActiveAccountUidOnce()

            val candidateSlots = LinkedHashSet<String>().apply {
                add(FirebaseApp.DEFAULT_APP_NAME)
                savedSessions.forEach { add(it.slotName) }
                FirebaseApp.getApps(appContext).forEach { add(it.name) }
            }

            val activeByUid = LinkedHashMap<String, SavedAccountSession>()
            for (slotName in candidateSlots) {
                val app = runCatching { getOrInitFirebaseApp(appContext, slotName) }.getOrNull() ?: continue
                val auth = FirebaseAuth.getInstance(app)
                val user = auth.currentUser ?: continue
                try {
                    user.reload().await()
                } catch (e: CancellationException) {
                    throw e
                } catch (_: FirebaseAuthInvalidUserException) {
                    Log.i(MULTI_AUTH_TAG, "Evicting deleted/disabled Firebase Auth session for ${user.uid}")
                    runCatching { auth.signOut() }
                    continue
                } catch (e: Exception) {
                    Log.w(MULTI_AUTH_TAG, "Skipping user reload check for ${user.uid}: ${e.message}")
                }
                val hasPasswordProvider = user.providerData.any { it.providerId == EmailAuthProvider.PROVIDER_ID }
                val isLegacyGoogleOnly = user.providerData.any { it.providerId == "google.com" } && !hasPasswordProvider
                if (isLegacyGoogleOnly) {
                    runCatching { auth.signOut() }
                    continue
                }
                val cached = savedSessions.firstOrNull { it.uid == user.uid }
                val merged = buildSessionFromUser(
                    slotName = slotName,
                    user = user,
                    existing = cached,
                    lastUsedEpochMs = cached?.lastUsedEpochMs ?: System.currentTimeMillis()
                )
                val prev = activeByUid[user.uid]
                if (prev == null) {
                    activeByUid[user.uid] = merged
                } else {
                    val keepPrev = prev.slotName == FirebaseApp.DEFAULT_APP_NAME ||
                        (merged.slotName != FirebaseApp.DEFAULT_APP_NAME && prev.lastUsedEpochMs >= merged.lastUsedEpochMs)
                    if (keepPrev) {
                        runCatching { auth.signOut() }
                    } else {
                        runCatching {
                            val prevApp = getOrInitFirebaseApp(appContext, prev.slotName)
                            FirebaseAuth.getInstance(prevApp).signOut()
                        }
                        activeByUid[user.uid] = merged
                    }
                }
            }

            val cachedGuest = savedSessions.firstOrNull {
                it.isGuest || it.uid == GuestStudioStore.GUEST_UID
            }
            if (cachedGuest != null) {
                activeByUid[GuestStudioStore.GUEST_UID] = cachedGuest.copy(isGuest = true)
            }

            val reconciled = activeByUid.values.sortedByDescending { it.lastUsedEpochMs }
            val rawActive = reconciled.firstOrNull { it.uid == savedActiveUid } ?: reconciled.firstOrNull()
            val active = rawActive?.let {
                if (it.isGuest || it.uid == GuestStudioStore.GUEST_UID) it.copy(isGuest = true)
                else restoreAvailabilityOnSession(it)
            }
            val finalAccounts = if (active != null) {
                reconciled.map { if (it.uid == active.uid) active else it }
            } else {
                reconciled
            }
            localMediaStore.saveAccountSessions(finalAccounts, active?.uid)
            if (active != null && !active.isGuest && active.uid != GuestStudioStore.GUEST_UID) {
                ensureFirestoreUserForSlot(active)
                setFirestoreAvailability(active, AvailabilityStatus.fromKey(active.availabilityKey))
            }
            _state.value = _state.value.copy(
                isInitializing = false,
                activeAccount = active,
                accounts = finalAccounts
            )
        }
    }

    suspend fun enterGuestMode(): Result<String> = try {
        val message = mutex.withLock {
            val current = _state.value
            val previousActive = current.activeAccount
            val baseList = markDepartingOffline(current.accounts, previousActive, GuestStudioStore.GUEST_UID)
            val existingGuest = baseList.firstOrNull { it.isGuest || it.uid == GuestStudioStore.GUEST_UID }
            val guestSession = (existingGuest ?: SavedAccountSession(
                slotName = GUEST_SLOT_NAME,
                uid = GuestStudioStore.GUEST_UID,
                displayName = "Guest Artist",
                isGuest = true
            )).copy(
                isGuest = true,
                availabilityKey = AvailabilityStatus.OPEN.key,
                preferredAvailabilityKey = AvailabilityStatus.OPEN.key,
                lastUsedEpochMs = System.currentTimeMillis()
            )
            val updatedList = SavedAccountSession.upsert(baseList, guestSession)
            localMediaStore.saveAccountSessions(updatedList, guestSession.uid)
            _state.value = current.copy(
                activeAccount = guestSession,
                accounts = updatedList
            )
            "Continuing as Guest (local-only)"
        }
        Result.success(message)
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        Result.failure(e)
    }

    suspend fun signInWithUsernamePassword(
        usernameOrEmailRaw: String,
        password: String
    ): Result<String> {
        val rawInput = usernameOrEmailRaw.trim()
        if (rawInput.isBlank()) {
            return Result.failure(IllegalArgumentException("Please enter your email or username."))
        }
        if (password.isEmpty()) {
            return Result.failure(IllegalArgumentException("Please enter your password."))
        }

        val isEmailInput = rawInput.contains("@") && !(rawInput.startsWith("@") && !rawInput.drop(1).contains("@"))
        val usernameCandidate = rawInput.removePrefix("@").trim()
        val resolvedAuthEmail = if (isEmailInput) {
            val normalizedEmail = ProfileValidation.normalizeEmail(rawInput)
            ProfileValidation.validateRequiredEmail(normalizedEmail)?.let {
                return Result.failure(IllegalArgumentException(it))
            }
            normalizedEmail
        } else {
            ProfileValidation.validateUsername(usernameCandidate)?.let {
                return Result.failure(IllegalArgumentException(it))
            }
            val cleanUsername = ProfileValidation.normalizeUsername(usernameCandidate)
            val databaseId = appContext.getString(R.string.firestore_database_id)
            val lookupDb = FirebaseFirestore.getInstance(FirebaseApp.getInstance(), databaseId)
            val claimSnap = runCatching {
                lookupDb.collection("usernames").document(cleanUsername).get().await()
            }.getOrNull()
            claimSnap?.takeIf { it.exists() }
                ?.getString("authEmail")
                ?.trim()
                ?.lowercase()
                ?.takeIf { it.isNotBlank() }
                ?: ProfileValidation.syntheticAuthEmail(cleanUsername)
        }

        return try {
            val message = mutex.withLock {
                val targetSlot = allocateTargetSlotLocked()
                val targetApp = getOrInitFirebaseApp(appContext, targetSlot)
                val targetAuth = FirebaseAuth.getInstance(targetApp)

                targetAuth.signInWithEmailAndPassword(resolvedAuthEmail, password).await()
                val signedInUser = targetAuth.currentUser
                    ?: throw IllegalStateException("Sign in completed without an active user.")

                val previousActive = _state.value.activeAccount
                val currentAccounts = _state.value.accounts
                val existingOnAnotherSlot = currentAccounts.firstOrNull {
                    it.uid == signedInUser.uid && it.slotName != targetSlot
                }

                val now = System.currentTimeMillis()
                if (existingOnAnotherSlot != null) {
                    runCatching { targetAuth.signOut() }
                    val baseList = markDepartingOffline(currentAccounts, previousActive, signedInUser.uid)
                    val refreshed = restoreAvailabilityOnSession(
                        buildSessionFromUser(
                            slotName = existingOnAnotherSlot.slotName,
                            user = signedInUser,
                            existing = existingOnAnotherSlot,
                            lastUsedEpochMs = now
                        )
                    )
                    val updatedList = SavedAccountSession.upsert(baseList, refreshed)
                    localMediaStore.saveAccountSessions(updatedList, refreshed.uid)
                    ensureFirestoreUserForSlot(refreshed, signedInUser)
                    setFirestoreAvailability(refreshed, AvailabilityStatus.fromKey(refreshed.availabilityKey))
                    _state.value = _state.value.copy(
                        activeAccount = refreshed,
                        accounts = updatedList
                    )
                    "Switched to ${refreshed.effectiveTitle()}"
                } else {
                    val baseList = markDepartingOffline(currentAccounts, previousActive, signedInUser.uid)
                    val previous = baseList.firstOrNull { it.uid == signedInUser.uid }
                    val fallbackUsername = if (!isEmailInput) {
                        ProfileValidation.normalizeUsername(usernameCandidate)
                    } else {
                        previous?.username.orEmpty()
                    }
                    val newSession = restoreAvailabilityOnSession(
                        buildSessionFromUser(
                            slotName = targetSlot,
                            user = signedInUser,
                            existing = previous,
                            fallbackUsername = fallbackUsername,
                            lastUsedEpochMs = now
                        )
                    )
                    val updatedList = SavedAccountSession.upsert(baseList, newSession)
                    localMediaStore.saveAccountSessions(updatedList, newSession.uid)
                    ensureFirestoreUserForSlot(newSession, signedInUser)
                    setFirestoreAvailability(newSession, AvailabilityStatus.fromKey(newSession.availabilityKey))
                    _state.value = _state.value.copy(
                        activeAccount = newSession,
                        accounts = updatedList
                    )
                    if (currentAccounts.isEmpty()) {
                        "Signed in as ${newSession.effectiveTitle()}"
                    } else {
                        "Added & switched to ${newSession.effectiveTitle()}"
                    }
                }
            }
            Result.success(message)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.w(MULTI_AUTH_TAG, "Username sign-in failed: ${e.message}", e)
            Result.failure(IllegalArgumentException(mapAuthFailure(e, isSignUp = false)))
        }
    }

    suspend fun createAccountWithEmailUsernamePassword(
        emailRaw: String,
        usernameRaw: String,
        displayNameRaw: String,
        password: String,
        confirmPassword: String
    ): Result<String> {
        ProfileValidation.validateRequiredEmail(emailRaw)?.let {
            return Result.failure(IllegalArgumentException(it))
        }
        val cleanEmail = ProfileValidation.normalizeEmail(emailRaw).take(120)
        val cleanUsernameInput = usernameRaw.trim().removePrefix("@")
        ProfileValidation.validateUsername(cleanUsernameInput)?.let {
            return Result.failure(IllegalArgumentException(it))
        }
        val cleanUsername = ProfileValidation.normalizeUsername(cleanUsernameInput).take(20)
        ProfileValidation.validateDisplayName(displayNameRaw)?.let {
            return Result.failure(IllegalArgumentException(it))
        }
        val cleanDisplayName = displayNameRaw.trim().take(40)
        ProfileValidation.validatePassword(password)?.let {
            return Result.failure(IllegalArgumentException(it))
        }
        ProfileValidation.validateConfirmPassword(password, confirmPassword)?.let {
            return Result.failure(IllegalArgumentException(it))
        }

        val databaseId = appContext.getString(R.string.firestore_database_id)

        return try {
            val message = mutex.withLock {
                val targetSlot = allocateTargetSlotLocked()
                val targetApp = getOrInitFirebaseApp(appContext, targetSlot)
                val targetAuth = FirebaseAuth.getInstance(targetApp)

                try {
                    targetAuth.createUserWithEmailAndPassword(cleanEmail, password).await()
                } catch (collision: FirebaseAuthUserCollisionException) {
                    val signInOk = runCatching {
                        targetAuth.signInWithEmailAndPassword(cleanEmail, password).await()
                    }.isSuccess
                    val existingUser = if (signInOk) targetAuth.currentUser else null
                    if (existingUser == null) {
                        throw collision
                    }
                    val slotDbCheck = FirebaseFirestore.getInstance(targetApp, databaseId)
                    val userDocExists = runCatching {
                        slotDbCheck.collection("users").document(existingUser.uid).get().await().exists()
                    }.getOrDefault(true)
                    if (userDocExists) {
                        runCatching { targetAuth.signOut() }
                        throw collision
                    }
                    withContext(NonCancellable) {
                        runCatching { CollabRepository(slotDbCheck, targetAuth).cleanupUserCollabData(existingUser.uid) }
                        runCatching { SocialRepository(slotDbCheck, targetAuth).cleanupAccountSocialData(existingUser.uid) }
                        runCatching { StudioRepository(slotDbCheck, targetAuth).deleteUserStudioCascade(existingUser.uid) }
                        existingUser.delete().await()
                        runCatching { targetAuth.signOut() }
                    }
                    targetAuth.createUserWithEmailAndPassword(cleanEmail, password).await()
                }
                val createdUser = targetAuth.currentUser
                    ?: throw IllegalStateException("Account creation completed without a user.")

                runCatching {
                    createdUser.updateProfile(
                        UserProfileChangeRequest.Builder()
                            .setDisplayName(cleanDisplayName)
                            .build()
                    ).await()
                }

                val slotDb = FirebaseFirestore.getInstance(targetApp, databaseId)
                val registrationRes = StudioRepository.registerInitialUsernameAccountForSlot(
                    db = slotDb,
                    user = createdUser,
                    rawEmail = cleanEmail,
                    rawUsername = cleanUsername,
                    rawDisplayName = cleanDisplayName
                )
                if (registrationRes.isFailure) {
                    withContext(NonCancellable) {
                        runCatching { createdUser.delete().await() }
                        runCatching { targetAuth.signOut() }
                    }
                    throw registrationRes.exceptionOrNull()
                        ?: IllegalStateException("Could not initialize artist profile.")
                }

                val previousActive = _state.value.activeAccount
                val currentAccounts = _state.value.accounts
                val baseList = markDepartingOffline(currentAccounts, previousActive, createdUser.uid)
                val newSession = SavedAccountSession(
                    slotName = targetSlot,
                    uid = createdUser.uid,
                    email = cleanEmail,
                    displayName = cleanDisplayName,
                    username = cleanUsername,
                    avatarFileName = "",
                    avatarData = "",
                    availabilityKey = AvailabilityStatus.OPEN.key,
                    preferredAvailabilityKey = AvailabilityStatus.OPEN.key,
                    wasAutoOffline = false,
                    lastUsedEpochMs = System.currentTimeMillis()
                )
                val updatedList = SavedAccountSession.upsert(baseList, newSession)
                localMediaStore.saveAccountSessions(updatedList, newSession.uid)
                _state.value = _state.value.copy(
                    activeAccount = newSession,
                    accounts = updatedList
                )
                if (currentAccounts.isEmpty()) {
                    "Welcome, $cleanDisplayName (@$cleanUsername)"
                } else {
                    "Created & switched to @$cleanUsername"
                }
            }
            Result.success(message)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.w(MULTI_AUTH_TAG, "Account creation failed: ${e.message}", e)
            Result.failure(IllegalArgumentException(mapAuthFailure(e, isSignUp = true)))
        }
    }

    suspend fun switchToAccount(uid: String): Result<String> = mutex.withLock {
        val current = _state.value
        val target = current.accounts.firstOrNull { it.uid == uid }
            ?: return Result.failure(IllegalArgumentException("Account is not logged in."))
        if (current.activeAccount?.uid == uid) {
            return Result.success("Already using ${target.effectiveTitle()}")
        }

        if (target.isGuest || uid == GuestStudioStore.GUEST_UID) {
            val baseList = markDepartingOffline(current.accounts, current.activeAccount, uid)
            val updated = target.copy(
                isGuest = true,
                lastUsedEpochMs = System.currentTimeMillis()
            )
            val updatedList = SavedAccountSession.upsert(baseList, updated)
            localMediaStore.saveAccountSessions(updatedList, updated.uid)
            _state.value = current.copy(
                activeAccount = updated,
                accounts = updatedList
            )
            return Result.success("Switched to ${updated.effectiveTitle()} (Guest)")
        }

        val app = getOrInitFirebaseApp(appContext, target.slotName)
        val auth = FirebaseAuth.getInstance(app)
        val user = auth.currentUser
        if (user == null || user.uid != uid) {
            val cleaned = SavedAccountSession.removeByUid(current.accounts, uid)
            val fallback = if (current.activeAccount?.uid == uid) cleaned.firstOrNull() else current.activeAccount
            localMediaStore.saveAccountSessions(cleaned, fallback?.uid)
            _state.value = current.copy(activeAccount = fallback, accounts = cleaned)
            return Result.failure(IllegalStateException("Session expired. Please sign in again."))
        }

        val baseList = markDepartingOffline(current.accounts, current.activeAccount, uid)
        val updated = restoreAvailabilityOnSession(
            buildSessionFromUser(
                slotName = target.slotName,
                user = user,
                existing = target,
                lastUsedEpochMs = System.currentTimeMillis()
            )
        )
        val updatedList = SavedAccountSession.upsert(baseList, updated)
        localMediaStore.saveAccountSessions(updatedList, updated.uid)
        _state.value = current.copy(
            activeAccount = updated,
            accounts = updatedList
        )
        setFirestoreAvailability(updated, AvailabilityStatus.fromKey(updated.availabilityKey))
        Result.success("Switched to ${updated.effectiveTitle()}")
    }

    suspend fun syncActiveUserProfile(settings: UserSettings) {
        if (settings.userId.isBlank()) return
        mutex.withLock {
            val current = _state.value
            val existing = current.accounts.firstOrNull { it.uid == settings.userId } ?: return
            val isCurrentlyActive = current.activeAccount?.uid == settings.userId
            val incomingAvail = settings.availabilityStatus.ifBlank { existing.availabilityKey }
            val nextPreferred = if (incomingAvail != AvailabilityStatus.OFFLINE.key) {
                incomingAvail
            } else {
                existing.preferredAvailabilityKey.ifBlank { AvailabilityStatus.OPEN.key }
            }
            val updated = existing.copy(
                email = settings.email.ifBlank { existing.email },
                displayName = settings.displayName.ifBlank { existing.displayName },
                username = settings.username.ifBlank { existing.username },
                avatarFileName = settings.avatarFileName,
                avatarData = settings.avatarData,
                availabilityKey = incomingAvail,
                preferredAvailabilityKey = nextPreferred,
                wasAutoOffline = if (isCurrentlyActive && incomingAvail != AvailabilityStatus.OFFLINE.key) false else existing.wasAutoOffline
            )
            if (updated == existing) return
            val updatedList = current.accounts.map { if (it.uid == updated.uid) updated else it }
            val updatedActive = if (current.activeAccount?.uid == updated.uid) updated else current.activeAccount
            localMediaStore.saveAccountSessions(updatedList, updatedActive?.uid)
            _state.value = current.copy(activeAccount = updatedActive, accounts = updatedList)
        }
    }

    suspend fun reauthenticateSlot(uid: String, password: String): Result<Unit> {
        if (password.isEmpty()) {
            return Result.failure(IllegalArgumentException("Enter your password to confirm deletion."))
        }
        val target = _state.value.accounts.firstOrNull { it.uid == uid }
            ?: return Result.failure(IllegalStateException("Account session not found."))
        return try {
            val app = getOrInitFirebaseApp(appContext, target.slotName)
            val user = FirebaseAuth.getInstance(app).currentUser
                ?: return Result.failure(IllegalStateException("No active session found."))
            val authEmail = user.email?.trim()?.lowercase()?.takeIf { it.isNotBlank() }
                ?: target.email.trim().lowercase().takeIf { it.isNotBlank() }
                ?: target.username.takeIf { it.isNotBlank() }?.let { ProfileValidation.syntheticAuthEmail(it) }
                ?: return Result.failure(IllegalStateException("Account email unavailable for re-authentication."))
            user.reauthenticate(EmailAuthProvider.getCredential(authEmail, password)).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            val msg = when (e) {
                is FirebaseAuthInvalidCredentialsException,
                is FirebaseAuthInvalidUserException -> "Incorrect password."
                else -> e.localizedMessage ?: "Could not verify password."
            }
            Result.failure(IllegalArgumentException(msg))
        }
    }

    suspend fun signOutAccount(uid: String): String? = mutex.withLock {
        val current = _state.value
        val target = current.accounts.firstOrNull { it.uid == uid } ?: return null
        val rawRemaining = SavedAccountSession.removeByUid(current.accounts, uid)
        val signingOutActive = current.activeAccount?.uid == uid
        val rawNextActive = if (signingOutActive) rawRemaining.firstOrNull() else current.activeAccount
        val nextActive = if (signingOutActive && rawNextActive != null) {
            restoreAvailabilityOnSession(rawNextActive)
        } else {
            rawNextActive
        }
        val remaining = if (nextActive != null) {
            rawRemaining.map { if (it.uid == nextActive.uid) nextActive else it }
        } else {
            rawRemaining
        }

        _state.value = current.copy(
            activeAccount = nextActive,
            accounts = remaining,
            signOutEpoch = if (signingOutActive) current.signOutEpoch + 1 else current.signOutEpoch
        )

        withContext(NonCancellable) {
            if (!target.isGuest && target.uid != GuestStudioStore.GUEST_UID) {
                setFirestoreAvailability(target, AvailabilityStatus.OFFLINE)
                runCatching {
                    val app = getOrInitFirebaseApp(appContext, target.slotName)
                    FirebaseAuth.getInstance(app).signOut()
                }
            }
            if (signingOutActive && nextActive != null && !nextActive.isGuest && nextActive.uid != GuestStudioStore.GUEST_UID) {
                setFirestoreAvailability(nextActive, AvailabilityStatus.fromKey(nextActive.availabilityKey))
            }
            localMediaStore.saveAccountSessions(remaining, nextActive?.uid)
        }

        return if (target.isGuest || target.uid == GuestStudioStore.GUEST_UID) {
            if (nextActive != null && signingOutActive) {
                "Exited Guest mode · Switched to ${nextActive.effectiveTitle()}"
            } else {
                "Exited Guest mode"
            }
        } else if (nextActive != null && signingOutActive) {
            "Signed out of ${target.effectiveTitle()} · Switched to ${nextActive.effectiveTitle()}"
        } else {
            "Signed out of ${target.effectiveTitle()}"
        }
    }

    suspend fun completeAccountDeletion(uid: String): Result<String> = mutex.withLock {
        val current = _state.value
        val target = current.accounts.firstOrNull { it.uid == uid }
        val rawRemaining = SavedAccountSession.removeByUid(current.accounts, uid)
        val deletingActive = current.activeAccount?.uid == uid
        val rawNextActive = if (deletingActive) rawRemaining.firstOrNull() else current.activeAccount
        val nextActive = if (deletingActive && rawNextActive != null) {
            restoreAvailabilityOnSession(rawNextActive)
        } else {
            rawNextActive
        }
        val remaining = if (nextActive != null) {
            rawRemaining.map { if (it.uid == nextActive.uid) nextActive else it }
        } else {
            rawRemaining
        }

        if (target != null) {
            val app = getOrInitFirebaseApp(appContext, target.slotName)
            val auth = FirebaseAuth.getInstance(app)
            val user = auth.currentUser
            if (user != null && user.uid == uid) {
                try {
                    user.delete().await()
                } catch (e: CancellationException) {
                    throw e
                } catch (_: FirebaseAuthInvalidUserException) {
                    // User was already removed from Firebase Auth
                } catch (e: Exception) {
                    Log.w(MULTI_AUTH_TAG, "Firebase Auth user deletion failed for $uid: ${e.message}", e)
                    val msg = if (e is FirebaseAuthRecentLoginRequiredException) {
                        "Please re-enter your password and try again."
                    } else {
                        e.localizedMessage ?: "Could not delete Firebase login."
                    }
                    return Result.failure(IllegalArgumentException(msg))
                }
            }
            withContext(NonCancellable) {
                runCatching { auth.signOut() }
            }
        }

        withContext(NonCancellable) {
            if (deletingActive && nextActive != null) {
                setFirestoreAvailability(nextActive, AvailabilityStatus.fromKey(nextActive.availabilityKey))
            }
            localMediaStore.saveAccountSessions(remaining, nextActive?.uid)
        }

        _state.value = current.copy(
            activeAccount = nextActive,
            accounts = remaining,
            signOutEpoch = if (deletingActive) current.signOutEpoch + 1 else current.signOutEpoch
        )

        val toast = if (nextActive != null) {
            "Account deleted · Switched to ${nextActive.effectiveTitle()}"
        } else {
            "Account deleted"
        }
        Result.success(toast)
    }

    suspend fun signOutAllAccounts() {
        mutex.withLock {
            val current = _state.value
            val accountsToOffline = current.accounts
            val toSignOutSlots = (current.accounts.map { it.slotName } +
                FirebaseApp.getApps(appContext).map { it.name } +
                FirebaseApp.DEFAULT_APP_NAME).distinct()

            _state.value = current.copy(
                activeAccount = null,
                accounts = emptyList(),
                signOutEpoch = current.signOutEpoch + 1
            )

            withContext(NonCancellable) {
                accountsToOffline.forEach { acc ->
                    setFirestoreAvailability(acc, AvailabilityStatus.OFFLINE)
                }
                toSignOutSlots.forEach { slotName ->
                    runCatching {
                        val app = getOrInitFirebaseApp(appContext, slotName)
                        FirebaseAuth.getInstance(app).signOut()
                    }
                }
                localMediaStore.saveAccountSessions(emptyList(), null)
            }
        }
    }

    private suspend fun markDepartingOffline(
        accounts: List<SavedAccountSession>,
        previousActive: SavedAccountSession?,
        incomingUid: String
    ): List<SavedAccountSession> {
        if (previousActive == null || previousActive.uid == incomingUid) return accounts
        if (previousActive.isGuest || previousActive.uid == GuestStudioStore.GUEST_UID) return accounts
        val pref = if (previousActive.availabilityKey != AvailabilityStatus.OFFLINE.key) {
            previousActive.availabilityKey
        } else {
            previousActive.preferredAvailabilityKey.ifBlank { AvailabilityStatus.OPEN.key }
        }
        val wasActive = previousActive.availabilityKey != AvailabilityStatus.OFFLINE.key
        val offlineSession = previousActive.copy(
            availabilityKey = AvailabilityStatus.OFFLINE.key,
            preferredAvailabilityKey = pref,
            wasAutoOffline = wasActive || previousActive.wasAutoOffline
        )
        setFirestoreAvailability(offlineSession, AvailabilityStatus.OFFLINE)
        return accounts.map { if (it.uid == offlineSession.uid) offlineSession else it }
    }

    private fun restoreAvailabilityOnSession(session: SavedAccountSession): SavedAccountSession {
        val restored = if (session.wasAutoOffline) {
            session.preferredAvailabilityKey.ifBlank { AvailabilityStatus.OPEN.key }
        } else {
            session.availabilityKey.ifBlank { AvailabilityStatus.OPEN.key }
        }
        val pref = if (restored != AvailabilityStatus.OFFLINE.key) {
            restored
        } else {
            session.preferredAvailabilityKey.ifBlank { AvailabilityStatus.OPEN.key }
        }
        return session.copy(
            availabilityKey = restored,
            preferredAvailabilityKey = pref,
            wasAutoOffline = false
        )
    }

    private suspend fun ensureFirestoreUserForSlot(
        session: SavedAccountSession,
        explicitUser: FirebaseUser? = null
    ) {
        if (session.isGuest || session.uid == GuestStudioStore.GUEST_UID) return
        withContext(NonCancellable) {
            runCatching {
                val app = getOrInitFirebaseApp(appContext, session.slotName)
                val auth = FirebaseAuth.getInstance(app)
                val user = explicitUser ?: auth.currentUser
                if (user != null && user.uid == session.uid) {
                    runCatching { user.getIdToken(true).await() }
                    val databaseId = appContext.getString(R.string.firestore_database_id)
                    val db = FirebaseFirestore.getInstance(app, databaseId)
                    StudioRepository.ensureUserRecordForSlot(db, user).getOrThrow()
                }
            }.onFailure { e ->
                Log.w(MULTI_AUTH_TAG, "Failed to ensure Firestore user doc for ${session.uid}: ${e.message}", e)
            }
        }
    }

    private suspend fun setFirestoreAvailability(
        session: SavedAccountSession,
        status: AvailabilityStatus
    ) {
        if (session.isGuest || session.uid == GuestStudioStore.GUEST_UID) return
        withContext(NonCancellable) {
            runCatching {
                val app = getOrInitFirebaseApp(appContext, session.slotName)
                val auth = FirebaseAuth.getInstance(app)
                if (auth.currentUser?.uid == session.uid) {
                    val databaseId = appContext.getString(R.string.firestore_database_id)
                    val db = FirebaseFirestore.getInstance(app, databaseId)
                    StudioRepository.writeAvailabilityStatusForSlot(db, session.uid, status)
                }
            }.onFailure { e ->
                Log.w(MULTI_AUTH_TAG, "Failed to update availability for ${session.uid}: ${e.message}")
            }
        }
    }

    private fun allocateTargetSlotLocked(): String {
        val defaultApp = getOrInitFirebaseApp(appContext, FirebaseApp.DEFAULT_APP_NAME)
        if (FirebaseAuth.getInstance(defaultApp).currentUser == null) {
            return FirebaseApp.DEFAULT_APP_NAME
        }
        val initializedApps = FirebaseApp.getApps(appContext)
        for (index in 1..20) {
            val candidate = "$SLOT_PREFIX$index"
            val existingApp = initializedApps.firstOrNull { it.name == candidate }
            if (existingApp == null || FirebaseAuth.getInstance(existingApp).currentUser == null) {
                return candidate
            }
        }
        return "$SLOT_PREFIX${System.currentTimeMillis()}"
    }

    private fun buildSessionFromUser(
        slotName: String,
        user: FirebaseUser,
        existing: SavedAccountSession?,
        fallbackUsername: String = "",
        lastUsedEpochMs: Long
    ): SavedAccountSession {
        val freshEmail = user.email?.trim()?.lowercase().orEmpty()
        val freshDisplay = user.displayName?.trim().orEmpty()
        val avail = existing?.availabilityKey.orEmpty().ifBlank { AvailabilityStatus.OPEN.key }
        val prefAvail = existing?.preferredAvailabilityKey.orEmpty().ifBlank {
            if (avail != AvailabilityStatus.OFFLINE.key) avail else AvailabilityStatus.OPEN.key
        }
        return SavedAccountSession(
            slotName = slotName,
            uid = user.uid,
            email = freshEmail.ifBlank { existing?.email.orEmpty() },
            displayName = existing?.displayName.orEmpty().ifBlank { freshDisplay },
            username = existing?.username.orEmpty().ifBlank { fallbackUsername },
            avatarFileName = existing?.avatarFileName.orEmpty(),
            avatarData = existing?.avatarData.orEmpty(),
            availabilityKey = avail,
            preferredAvailabilityKey = prefAvail,
            wasAutoOffline = existing?.wasAutoOffline ?: false,
            lastUsedEpochMs = lastUsedEpochMs
        )
    }

    private fun mapAuthFailure(error: Exception, isSignUp: Boolean): String = when (error) {
        is FirebaseAuthUserCollisionException -> "An account with that email or username already exists."
        is FirebaseAuthWeakPasswordException -> "Password must be at least 6 characters."
        is FirebaseAuthInvalidUserException,
        is FirebaseAuthInvalidCredentialsException ->
            if (isSignUp) "Invalid email, username, or password format."
            else "Incorrect email, username, or password."
        else -> {
            val raw = error.localizedMessage.orEmpty()
            if (raw.contains("INVALID_LOGIN_CREDENTIALS", ignoreCase = true) ||
                raw.contains("INVALID_PASSWORD", ignoreCase = true) ||
                raw.contains("EMAIL_NOT_FOUND", ignoreCase = true)
            ) {
                "Incorrect email, username, or password."
            } else {
                raw.ifBlank { if (isSignUp) "Could not create account." else "Could not sign in." }
            }
        }
    }

    companion object {
        const val GUEST_SLOT_NAME = "guest_local"

        fun getOrInitFirebaseApp(context: Context, slotName: String): FirebaseApp {
            val appCtx = context.applicationContext
            val defaultApp = FirebaseApp.getInstance()
            if (slotName == FirebaseApp.DEFAULT_APP_NAME || slotName == GUEST_SLOT_NAME) return defaultApp
            return FirebaseApp.getApps(appCtx).firstOrNull { it.name == slotName }
                ?: FirebaseApp.initializeApp(appCtx, defaultApp.options, slotName)
        }
    }
}
