package com.example

import android.os.Bundle
import android.os.SystemClock
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.DialogProperties
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.example.data.local.GuestStudioStore
import com.example.data.local.LocalMediaStore
import com.example.data.local.LocalThemePrefs
import com.example.data.local.SavedAccountSession
import com.example.data.model.CollabScopeType
import com.example.data.model.MentionAlertItem
import com.example.data.model.MentionSourceType
import com.example.data.model.UiState
import com.example.data.repository.CollabRepository
import com.example.data.repository.SocialRepository
import com.example.data.repository.StudioRepository
import com.example.ui.auth.AccountSessionManager
import com.example.ui.auth.AccountSessionState
import com.example.ui.auth.AuthScreen
import com.example.ui.components.AccountSwitcherSheet
import com.example.ui.components.FxCanvas
import com.example.ui.components.ImeClosingBackHandler
import com.example.ui.components.NotificationsBottomSheet
import com.example.ui.components.ProfileSetupScreen
import com.example.ui.components.SettingsSheet
import com.example.ui.components.rememberIsImeVisible
import com.example.ui.screens.FolderScreen
import com.example.ui.screens.HubScreen
import com.example.ui.screens.InboxScreen
import com.example.ui.screens.ProfileScreen
import com.example.ui.screens.SearchArtistsScreen
import com.example.ui.screens.StudioScreen
import com.example.ui.theme.AbsoluteZeroTheme
import com.example.ui.theme.LocalStudioTheme
import com.example.ui.viewmodel.CollabViewModel
import com.example.ui.viewmodel.SocialViewModel
import com.example.ui.viewmodel.StudioSnapshot
import com.example.ui.viewmodel.StudioViewModel
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FirebaseFirestore
import kotlinx.coroutines.launch

object StudioRoutes {
    const val HUB = "hub"
    const val PROFILE = "profile"
    const val SEARCH = "search_artists"
    const val INBOX = "inbox?convId={convId}&tab={tab}"
    const val FOLDER = "folder/{ownerId}/{folderId}"
    const val STUDIO = "studio/{ownerId}/{trackId}"

    fun inboxRoute(convId: String? = null, tab: String? = null): String {
        val params = buildList {
            if (!convId.isNullOrBlank()) add("convId=$convId")
            if (!tab.isNullOrBlank()) add("tab=$tab")
        }
        return if (params.isEmpty()) "inbox" else "inbox?${params.joinToString("&")}"
    }

    fun folderRoute(folderId: String, ownerId: String) = "folder/$ownerId/$folderId"
    fun studioRoute(trackId: String, ownerId: String) = "studio/$ownerId/$trackId"
}

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        androidx.core.view.ViewCompat.setOnApplyWindowInsetsListener(window.decorView) { _, insets ->
            val imeOpen = insets.isVisible(androidx.core.view.WindowInsetsCompat.Type.ime())
            com.example.ui.components.AppImeGuardTracker.reportImeVisible(imeOpen)
            insets
        }
        setContent {
            AppContent()
        }
    }

    override fun dispatchKeyEvent(event: android.view.KeyEvent): Boolean {
        val imeOpen = androidx.core.view.ViewCompat.getRootWindowInsets(window.decorView)
            ?.isVisible(androidx.core.view.WindowInsetsCompat.Type.ime()) == true
        if (imeOpen) {
            com.example.ui.components.AppImeGuardTracker.reportImeVisible(true)
        }
        if (event.keyCode == android.view.KeyEvent.KEYCODE_BACK &&
            com.example.ui.components.AppImeGuardTracker.isWithinCooldown()
        ) {
            if (event.action == android.view.KeyEvent.ACTION_UP) {
                val imm = getSystemService(android.view.inputmethod.InputMethodManager::class.java)
                imm?.hideSoftInputFromWindow(window.decorView.windowToken, 0)
            }
            return true
        }
        if (event.keyCode == android.view.KeyEvent.KEYCODE_DPAD_UP ||
            event.keyCode == android.view.KeyEvent.KEYCODE_DPAD_DOWN ||
            event.keyCode == android.view.KeyEvent.KEYCODE_DPAD_LEFT ||
            event.keyCode == android.view.KeyEvent.KEYCODE_DPAD_RIGHT
        ) {
            // Let focused Compose text fields or scrollable containers handle arrow keys,
            // and never allow unhandled arrow keys to fall through to back/modal dismissal.
            super.dispatchKeyEvent(event)
            return true
        }
        return super.dispatchKeyEvent(event)
    }
}

@Composable
fun AppContent() {
    val context = LocalContext.current
    val localStore = remember(context) { LocalMediaStore(context) }
    val localThemePrefs by localStore.themePrefs.collectAsStateWithLifecycle(initialValue = LocalThemePrefs())
    val sessionManager = remember(context) { AccountSessionManager(context, localStore) }
    val sessionState by sessionManager.state.collectAsStateWithLifecycle()
    var pendingAccountToast by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(Unit) {
        sessionManager.initialize()
    }

    val activeAccount = sessionState.activeAccount
    val activeThemePrefsFlow = remember(activeAccount?.uid) {
        activeAccount?.let { localStore.themePrefsForUid(it.uid) } ?: localStore.themePrefs
    }
    val activeThemePrefs by activeThemePrefsFlow.collectAsStateWithLifecycle(initialValue = localThemePrefs)

    if (sessionState.isInitializing) {
        AbsoluteZeroTheme(
            themeMode = activeThemePrefs.themeMode,
            accentMode = activeThemePrefs.accentMode,
            accentA = activeThemePrefs.accentA,
            accentB = activeThemePrefs.accentB,
            accentAngleDeg = activeThemePrefs.accentAngleDeg,
            fxEnabled = activeThemePrefs.fxEnabled,
            fxSpeed = activeThemePrefs.fxSpeed
        ) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(MaterialTheme.colorScheme.background),
                contentAlignment = Alignment.Center
            ) {
                FxCanvas(modifier = Modifier.fillMaxSize())
                CircularProgressIndicator(color = LocalStudioTheme.current.primaryColor)
            }
        }
    } else if (activeAccount == null) {
        AbsoluteZeroTheme(
            themeMode = activeThemePrefs.themeMode,
            accentMode = activeThemePrefs.accentMode,
            accentA = activeThemePrefs.accentA,
            accentB = activeThemePrefs.accentB,
            accentAngleDeg = activeThemePrefs.accentAngleDeg,
            fxEnabled = activeThemePrefs.fxEnabled,
            fxSpeed = activeThemePrefs.fxSpeed
        ) {
            AuthScreen(
                onSignIn = { usernameOrEmail, password ->
                    val res = sessionManager.signInWithUsernamePassword(usernameOrEmail, password)
                    res.onSuccess { msg -> pendingAccountToast = msg }
                    res
                },
                onCreateAccount = { email, username, displayName, password, confirmPassword ->
                    val res = sessionManager.createAccountWithEmailUsernamePassword(
                        emailRaw = email,
                        usernameRaw = username,
                        displayNameRaw = displayName,
                        password = password,
                        confirmPassword = confirmPassword
                    )
                    res.onSuccess { msg -> pendingAccountToast = msg }
                    res
                },
                onContinueAsGuest = {
                    val res = sessionManager.enterGuestMode()
                    res.onSuccess { msg -> pendingAccountToast = msg }
                    res
                }
            )
        }
    } else {
        key(activeAccount.slotName, activeAccount.uid, sessionState.signOutEpoch) {
            AuthenticatedStudioShell(
                activeAccount = activeAccount,
                sessionState = sessionState,
                sessionManager = sessionManager,
                localThemePrefs = activeThemePrefs,
                pendingAccountToast = pendingAccountToast,
                onSetAccountToast = { pendingAccountToast = it }
            )
        }
    }
}

@Composable
private fun AuthenticatedStudioShell(
    activeAccount: SavedAccountSession,
    sessionState: AccountSessionState,
    sessionManager: AccountSessionManager,
    localThemePrefs: LocalThemePrefs,
    pendingAccountToast: String?,
    onSetAccountToast: (String?) -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val currentUserId = activeAccount.uid
    val slotName = activeAccount.slotName
    val epoch = sessionState.signOutEpoch

    val viewModel: StudioViewModel = viewModel(
        key = "studio_${slotName}_${currentUserId}_$epoch",
        factory = viewModelFactory {
            initializer {
                val app = checkNotNull(this[APPLICATION_KEY]) {
                    "APPLICATION_KEY missing from CreationExtras"
                }
                val slotApp = AccountSessionManager.getOrInitFirebaseApp(app, slotName)
                val databaseId = app.getString(R.string.firestore_database_id)
                val db = FirebaseFirestore.getInstance(slotApp, databaseId)
                val slotAuth = FirebaseAuth.getInstance(slotApp)
                val guestStore = if (activeAccount.isGuest) GuestStudioStore(app) else null
                StudioViewModel(
                    repository = StudioRepository(db, slotAuth, guestStore),
                    localMediaStore = LocalMediaStore(app),
                    currentUserId = currentUserId
                )
            }
        }
    )

    val socialViewModel: SocialViewModel = viewModel(
        key = "social_${slotName}_${currentUserId}_$epoch",
        factory = viewModelFactory {
            initializer {
                val app = checkNotNull(this[APPLICATION_KEY]) {
                    "APPLICATION_KEY missing from CreationExtras"
                }
                val slotApp = AccountSessionManager.getOrInitFirebaseApp(app, slotName)
                val databaseId = app.getString(R.string.firestore_database_id)
                val db = FirebaseFirestore.getInstance(slotApp, databaseId)
                val slotAuth = FirebaseAuth.getInstance(slotApp)
                SocialViewModel(
                    repository = SocialRepository(db, slotAuth),
                    currentUserId = currentUserId
                )
            }
        }
    )

    val collabViewModel: CollabViewModel = viewModel(
        key = "collab_${slotName}_${currentUserId}_$epoch",
        factory = viewModelFactory {
            initializer {
                val app = checkNotNull(this[APPLICATION_KEY]) {
                    "APPLICATION_KEY missing from CreationExtras"
                }
                val slotApp = AccountSessionManager.getOrInitFirebaseApp(app, slotName)
                val databaseId = app.getString(R.string.firestore_database_id)
                val db = FirebaseFirestore.getInstance(slotApp, databaseId)
                val slotAuth = FirebaseAuth.getInstance(slotApp)
                CollabViewModel(
                    repository = CollabRepository(db, slotAuth),
                    currentUserId = currentUserId
                )
            }
        }
    )

    val studioState by viewModel.studioState.collectAsStateWithLifecycle()
    val socialSnapshot by socialViewModel.socialState.collectAsStateWithLifecycle()
    val collabSnapshot by collabViewModel.collabState.collectAsStateWithLifecycle()
    val unreadSocialInboxCount by socialViewModel.unreadInboxCount.collectAsStateWithLifecycle()
    val pendingCollabInviteCount by collabViewModel.pendingInviteCount.collectAsStateWithLifecycle()
    val unreadNotificationsCount = remember(socialSnapshot.mentionAlerts) {
        socialSnapshot.mentionAlerts.count { !it.read }
    }
    val unreadInboxCount = (unreadSocialInboxCount - unreadNotificationsCount).coerceAtLeast(0) + pendingCollabInviteCount
    val toastMessage by viewModel.toastMessage.collectAsStateWithLifecycle()
    val socialToastMessage by socialViewModel.toastMessage.collectAsStateWithLifecycle()
    val collabToastMessage by collabViewModel.toastMessage.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }

    val settings = (studioState as? UiState.Success)?.data?.settings

    LaunchedEffect(settings) {
        if (settings != null && settings.userId == currentUserId) {
            sessionManager.syncActiveUserProfile(settings)
        }
    }

    LaunchedEffect(toastMessage) {
        val msg = toastMessage
        if (msg != null) {
            snackbarHostState.showSnackbar(msg)
            viewModel.clearToast()
        }
    }

    LaunchedEffect(socialToastMessage) {
        val msg = socialToastMessage
        if (msg != null) {
            snackbarHostState.showSnackbar(msg)
            socialViewModel.clearToast()
        }
    }

    LaunchedEffect(collabToastMessage) {
        val msg = collabToastMessage
        if (msg != null) {
            snackbarHostState.showSnackbar(msg)
            collabViewModel.clearToast()
        }
    }

    LaunchedEffect(pendingAccountToast) {
        val msg = pendingAccountToast
        if (msg != null) {
            snackbarHostState.showSnackbar(msg)
            onSetAccountToast(null)
        }
    }

    AbsoluteZeroTheme(
        themeMode = settings?.theme ?: localThemePrefs.themeMode,
        accentMode = settings?.accentMode ?: localThemePrefs.accentMode,
        accentA = settings?.accentAColor() ?: localThemePrefs.accentA,
        accentB = settings?.accentBColor() ?: localThemePrefs.accentB,
        accentAngleDeg = settings?.accentAngleDeg?.toInt() ?: localThemePrefs.accentAngleDeg,
        fxEnabled = settings?.fxEnabled ?: localThemePrefs.fxEnabled,
        fxSpeed = settings?.clampedFxSpeed() ?: localThemePrefs.fxSpeed
    ) {
        val studioTheme = LocalStudioTheme.current
        var showSettings by remember { mutableStateOf(false) }
        var showNotificationsSheet by remember { mutableStateOf(false) }
        var showAccountSwitcher by remember { mutableStateOf(false) }
        val navController = rememberNavController()
        var lastNavTimestampMs by remember { mutableLongStateOf(0L) }

        fun safeNavigate(route: String) {
            val now = SystemClock.elapsedRealtime()
            val currentRoute = navController.currentBackStackEntry?.destination?.route
            if (currentRoute == route && now - lastNavTimestampMs < 200L) return
            if (now - lastNavTimestampMs < 80L) return
            lastNavTimestampMs = now
            navController.navigate(route) {
                launchSingleTop = true
            }
        }

        fun safePopBack() {
            val now = SystemClock.elapsedRealtime()
            if (now - lastNavTimestampMs < 80L) return
            if (navController.previousBackStackEntry == null) return
            lastNavTimestampMs = now
            navController.popBackStack()
        }

        fun switchAccount(targetUid: String) {
            scope.launch {
                val res = sessionManager.switchToAccount(targetUid)
                res.onSuccess { msg -> onSetAccountToast(msg) }
                    .onFailure { err -> onSetAccountToast(err.localizedMessage ?: "Could not switch account") }
            }
        }

        fun signOutAccount(targetUid: String) {
            scope.launch {
                val msg = sessionManager.signOutAccount(targetUid)
                if (msg != null) onSetAccountToast(msg)
            }
        }

        fun performSelfAccountDeletion(
            password: String,
            onDeletedSuccess: () -> Unit = {},
            cb: (Boolean, String?) -> Unit
        ) {
            scope.launch {
                val reauthRes = sessionManager.reauthenticateSlot(currentUserId, password)
                if (reauthRes.isFailure) {
                    cb(
                        false,
                        reauthRes.exceptionOrNull()?.localizedMessage ?: "Incorrect password."
                    )
                    return@launch
                }
                val app = context.applicationContext
                val slotApp = AccountSessionManager.getOrInitFirebaseApp(app, slotName)
                val databaseId = app.getString(R.string.firestore_database_id)
                val db = FirebaseFirestore.getInstance(slotApp, databaseId)
                val slotAuth = FirebaseAuth.getInstance(slotApp)
                val delRes = viewModel.deleteOwnAccountCascade(
                    socialRepo = SocialRepository(db, slotAuth),
                    collabRepo = CollabRepository(db, slotAuth)
                )
                if (delRes.isSuccess) {
                    val authDelRes = sessionManager.completeAccountDeletion(currentUserId)
                    if (authDelRes.isSuccess) {
                        onDeletedSuccess()
                        onSetAccountToast(authDelRes.getOrThrow())
                        cb(true, null)
                    } else {
                        cb(
                            false,
                            authDelRes.exceptionOrNull()?.localizedMessage
                                ?: "Could not remove Firebase login. Please try again."
                        )
                    }
                } else {
                    cb(false, delRes.exceptionOrNull()?.localizedMessage ?: "Could not delete account.")
                }
            }
        }

        if (showAccountSwitcher) {
            AccountSwitcherSheet(
                accounts = sessionState.accounts,
                activeUid = currentUserId,
                resolveAvatarFile = viewModel::getAvatarFile,
                onSwitchAccount = { targetUid -> switchAccount(targetUid) },
                onSignInAccount = { usernameOrEmail, password ->
                    val res = sessionManager.signInWithUsernamePassword(usernameOrEmail, password)
                    res.onSuccess { msg -> onSetAccountToast(msg) }
                    res
                },
                onCreateAccount = { email, username, displayName, password, confirmPassword ->
                    val res = sessionManager.createAccountWithEmailUsernamePassword(
                        emailRaw = email,
                        usernameRaw = username,
                        displayNameRaw = displayName,
                        password = password,
                        confirmPassword = confirmPassword
                    )
                    res.onSuccess { msg -> onSetAccountToast(msg) }
                    res
                },
                onSignOutAccount = { targetUid ->
                    if (targetUid == currentUserId) {
                        showAccountSwitcher = false
                    }
                    signOutAccount(targetUid)
                },
                onSignOutAll = {
                    scope.launch {
                        sessionManager.signOutAllAccounts()
                    }
                },
                onDismiss = { showAccountSwitcher = false }
            )
        }

        if (showSettings && settings != null) {
            SettingsSheet(
                settings = settings,
                isGuest = activeAccount.isGuest,
                onSignInFromGuest = {
                    showSettings = false
                    signOutAccount(currentUserId)
                },
                avatarFile = viewModel.getAvatarFile(settings.avatarFileName),
                accounts = sessionState.accounts,
                resolveAvatarFile = viewModel::getAvatarFile,
                onSettingsChange = { viewModel.updateSettings(it) },
                onFlushSettings = { viewModel.flushSettings() },
                onOpenProfile = {
                    showSettings = false
                    if (navController.currentDestination?.route != StudioRoutes.PROFILE) {
                        safeNavigate(StudioRoutes.PROFILE)
                    }
                },
                onOpenAccountSwitcher = { showAccountSwitcher = true },
                onQuickSwitchAccount = { targetUid -> switchAccount(targetUid) },
                onSignOut = { signOutAccount(currentUserId) },
                onDeleteAccount = { password, cb ->
                    performSelfAccountDeletion(
                        password = password,
                        onDeletedSuccess = { showSettings = false },
                        cb = cb
                    )
                },
                onBuildBackupJson = { viewModel.buildBackupJson() },
                onRestoreBackupJson = { raw, cb -> viewModel.restoreBackup(raw, cb) },
                onDismiss = {
                    viewModel.flushSettings()
                    showSettings = false
                }
            )
        }

        Scaffold(
            snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
            containerColor = MaterialTheme.colorScheme.background,
            contentWindowInsets = WindowInsets(0, 0, 0, 0)
        ) { innerPadding ->
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(MaterialTheme.colorScheme.background)
                    .padding(innerPadding)
            ) {
                FxCanvas(modifier = Modifier.fillMaxSize())

                when (val state = studioState) {
                    is UiState.Loading -> {
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .windowInsetsPadding(WindowInsets.safeDrawing),
                            contentAlignment = Alignment.Center
                        ) {
                            CircularProgressIndicator(color = studioTheme.primaryColor)
                        }
                    }

                    is UiState.Error -> {
                        Column(
                            modifier = Modifier
                                .fillMaxSize()
                                .windowInsetsPadding(WindowInsets.safeDrawing)
                                .padding(24.dp),
                            verticalArrangement = Arrangement.Center,
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Text(
                                text = "Could not load studio",
                                style = MaterialTheme.typography.titleLarge
                            )
                            Spacer(modifier = Modifier.height(8.dp))
                            Text(
                                text = state.message,
                                style = MaterialTheme.typography.bodyMedium,
                                color = studioTheme.mutedColor
                            )
                            Spacer(modifier = Modifier.height(16.dp))
                            androidx.compose.foundation.layout.Row(
                                horizontalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                com.example.ui.components.AccentFilledButton(
                                    onClick = { viewModel.retryInit() }
                                ) {
                                    Text("Retry")
                                }
                                androidx.compose.material3.OutlinedButton(
                                    shape = RoundedCornerShape(999.dp),
                                    onClick = { signOutAccount(currentUserId) }
                                ) {
                                    Text("Sign out")
                                }
                            }
                        }
                    }

                    is UiState.Success<StudioSnapshot> -> {
                        if (!state.data.settings.profileSetupDone) {
                            ProfileSetupScreen(
                                settings = state.data.settings,
                                viewModel = viewModel,
                                accountCount = sessionState.accounts.size,
                                onOpenAccountSwitcher = { showAccountSwitcher = true },
                                onSignOut = { signOutAccount(currentUserId) }
                            )
                        } else {
                            fun openNotificationAlert(alert: MentionAlertItem) {
                                when (alert.type()) {
                                    MentionSourceType.DM,
                                    MentionSourceType.GROUP_CHAT -> {
                                        safeNavigate(StudioRoutes.inboxRoute(convId = alert.sourceId, tab = "messages"))
                                    }
                                    MentionSourceType.FRIEND_REQUEST,
                                    MentionSourceType.COLLAB_INVITE -> {
                                        safeNavigate(StudioRoutes.inboxRoute(tab = "requests"))
                                    }
                                    MentionSourceType.FRIEND_ACCEPTED -> {
                                        safeNavigate(StudioRoutes.inboxRoute(tab = "friends"))
                                    }
                                    MentionSourceType.COLLAB_COMMENT,
                                    MentionSourceType.COLLAB_CHAT,
                                    MentionSourceType.COLLAB_ACCEPTED -> {
                                        val proj = collabSnapshot.collabProjects.firstOrNull { it.id == alert.sourceId }
                                        val ownerToOpen = proj?.ownerId?.ifBlank { alert.secondaryId } ?: alert.secondaryId
                                        if (proj?.scopeType == CollabScopeType.TRACK ||
                                            (proj == null && alert.sourceId.contains("_trk_"))
                                        ) {
                                            val trackToOpen = proj?.trackId?.ifBlank { alert.tertiaryId } ?: alert.tertiaryId
                                            if (ownerToOpen.isNotBlank() && trackToOpen.isNotBlank()) {
                                                safeNavigate(StudioRoutes.studioRoute(trackToOpen, ownerToOpen))
                                            }
                                        } else {
                                            val folderToOpen = proj?.folderId?.ifBlank { alert.tertiaryId } ?: alert.tertiaryId
                                            if (ownerToOpen.isNotBlank() && folderToOpen.isNotBlank()) {
                                                safeNavigate(StudioRoutes.folderRoute(folderToOpen, ownerToOpen))
                                            } else if (ownerToOpen.isNotBlank() && alert.tertiaryId.isNotBlank()) {
                                                safeNavigate(StudioRoutes.studioRoute(alert.tertiaryId, ownerToOpen))
                                            }
                                        }
                                    }
                                }
                            }
                            if (!activeAccount.isGuest && showNotificationsSheet) {
                                NotificationsBottomSheet(
                                    alerts = socialSnapshot.mentionAlerts,
                                    onMarkRead = { socialViewModel.markMentionAlertRead(it) },
                                    onMarkAllRead = { socialViewModel.markAllMentionAlertsRead() },
                                    onDelete = { socialViewModel.dismissMentionAlert(it) },
                                    onClearAll = { socialViewModel.clearAllMentionAlerts() },
                                    onOpenAlert = { openNotificationAlert(it) },
                                    onDismiss = { showNotificationsSheet = false }
                                )
                            }
                            val friendsCount = remember(socialSnapshot, currentUserId) {
                                socialSnapshot.acceptedFriends(currentUserId).size
                            }
                            NavHost(
                                navController = navController,
                                startDestination = StudioRoutes.HUB
                            ) {
                                composable(StudioRoutes.HUB) {
                                    HubScreen(
                                        snapshot = state.data,
                                        viewModel = viewModel,
                                        collabSnapshot = collabSnapshot,
                                        collabViewModel = collabViewModel,
                                        socialSnapshot = socialSnapshot,
                                        socialViewModel = socialViewModel,
                                        unreadInboxCount = unreadInboxCount,
                                        unreadNotificationsCount = unreadNotificationsCount,
                                        accountCount = sessionState.accounts.size,
                                        onOpenFolder = { folderId ->
                                            safeNavigate(StudioRoutes.folderRoute(folderId, currentUserId))
                                        },
                                        onOpenSharedFolder = { folderOwnerId, folderId ->
                                            safeNavigate(StudioRoutes.folderRoute(folderId, folderOwnerId))
                                        },
                                        onOpenSharedTrack = { trackOwnerId, trackId ->
                                            safeNavigate(StudioRoutes.studioRoute(trackId, trackOwnerId))
                                        },
                                        onOpenNotifications = { showNotificationsSheet = true },
                                        onOpenProfile = {
                                            safeNavigate(StudioRoutes.PROFILE)
                                        },
                                        onOpenAccountSwitcher = { showAccountSwitcher = true },
                                        onOpenSearchArtists = {
                                            safeNavigate(StudioRoutes.SEARCH)
                                        },
                                        onOpenInbox = { convId ->
                                            safeNavigate(StudioRoutes.inboxRoute(convId))
                                        },
                                        onOpenSettings = { showSettings = true },
                                        onSignInFromGuest = { signOutAccount(currentUserId) }
                                    )
                                }
                                composable(StudioRoutes.PROFILE) {
                                    if (activeAccount.isGuest) {
                                        GuestFeatureBlockedScreen(
                                            featureLabel = "Artist Profile & Friends",
                                            onSignIn = { signOutAccount(currentUserId) },
                                            onBack = { safePopBack() }
                                        )
                                    } else {
                                        ProfileScreen(
                                            snapshot = state.data,
                                            viewModel = viewModel,
                                            friendsCount = friendsCount,
                                            unreadInboxCount = unreadInboxCount,
                                            accountCount = sessionState.accounts.size,
                                            collabSnapshot = collabSnapshot,
                                            socialSnapshot = socialSnapshot,
                                            socialViewModel = socialViewModel,
                                            onBackToHub = { safePopBack() },
                                            onOpenTrack = { trackId ->
                                                safeNavigate(StudioRoutes.studioRoute(trackId, currentUserId))
                                            },
                                            onOpenFolder = { folderId ->
                                                safeNavigate(StudioRoutes.folderRoute(folderId, currentUserId))
                                            },
                                            onOpenStudioTrack = { trackOwnerId, trackId ->
                                                safeNavigate(StudioRoutes.studioRoute(trackId, trackOwnerId))
                                            },
                                            onOpenFolderScreen = { folderOwnerId, folderId ->
                                                safeNavigate(StudioRoutes.folderRoute(folderId, folderOwnerId))
                                            },
                                            onOpenAccountSwitcher = { showAccountSwitcher = true },
                                            onOpenSearchArtists = {
                                                safeNavigate(StudioRoutes.SEARCH)
                                            },
                                            onOpenInbox = {
                                                safeNavigate(StudioRoutes.inboxRoute())
                                            },
                                            onOpenSettings = { showSettings = true }
                                        )
                                    }
                                }
                                composable(StudioRoutes.SEARCH) {
                                    if (activeAccount.isGuest) {
                                        GuestFeatureBlockedScreen(
                                            featureLabel = "Find Artists",
                                            onSignIn = { signOutAccount(currentUserId) },
                                            onBack = { safePopBack() }
                                        )
                                    } else {
                                        SearchArtistsScreen(
                                            mySettings = state.data.settings,
                                            socialViewModel = socialViewModel,
                                            unreadInboxCount = unreadInboxCount,
                                            collabSnapshot = collabSnapshot,
                                            onOpenStudioTrack = { trackOwnerId, trackId ->
                                                safeNavigate(StudioRoutes.studioRoute(trackId, trackOwnerId))
                                            },
                                            onOpenFolderScreen = { folderOwnerId, folderId ->
                                                safeNavigate(StudioRoutes.folderRoute(folderId, folderOwnerId))
                                            },
                                            onBackToHub = { safePopBack() },
                                            onOpenInbox = { convId ->
                                                safeNavigate(StudioRoutes.inboxRoute(convId))
                                            }
                                        )
                                    }
                                }
                                composable(
                                    route = StudioRoutes.INBOX,
                                    arguments = listOf(
                                        navArgument("convId") {
                                            type = NavType.StringType
                                            nullable = true
                                            defaultValue = null
                                        },
                                        navArgument("tab") {
                                            type = NavType.StringType
                                            nullable = true
                                            defaultValue = null
                                        }
                                    )
                                ) { backStackEntry ->
                                    if (activeAccount.isGuest) {
                                        GuestFeatureBlockedScreen(
                                            featureLabel = "Messages & Group Chats",
                                            onSignIn = { signOutAccount(currentUserId) },
                                            onBack = { safePopBack() }
                                        )
                                    } else {
                                        val convId = backStackEntry.arguments?.getString("convId")
                                        val tabArg = backStackEntry.arguments?.getString("tab")
                                        InboxScreen(
                                            mySettings = state.data.settings,
                                            socialViewModel = socialViewModel,
                                            collabSnapshot = collabSnapshot,
                                            collabViewModel = collabViewModel,
                                            initialConvId = convId,
                                            initialTab = tabArg,
                                            onOpenStudioTrack = { trackOwnerId, trackId ->
                                                safeNavigate(StudioRoutes.studioRoute(trackId, trackOwnerId))
                                            },
                                            onOpenFolderScreen = { folderOwnerId, folderId ->
                                                safeNavigate(StudioRoutes.folderRoute(folderId, folderOwnerId))
                                            },
                                            encodeGroupIconBitmap = viewModel::encodeGroupIconBitmapData,
                                            onBackToHub = { safePopBack() },
                                            onOpenSearchArtists = {
                                                safeNavigate(StudioRoutes.SEARCH)
                                            }
                                        )
                                    }
                                }
                                composable(
                                    route = StudioRoutes.FOLDER,
                                    arguments = listOf(
                                        navArgument("ownerId") { type = NavType.StringType },
                                        navArgument("folderId") { type = NavType.StringType }
                                    )
                                ) { backStackEntry ->
                                    val folderOwnerId = backStackEntry.arguments?.getString("ownerId").orEmpty()
                                    val folderId = backStackEntry.arguments?.getString("folderId").orEmpty()
                                    FolderScreen(
                                        folderId = folderId,
                                        ownerId = folderOwnerId,
                                        snapshot = state.data,
                                        viewModel = viewModel,
                                        collabSnapshot = collabSnapshot,
                                        collabViewModel = if (activeAccount.isGuest) null else collabViewModel,
                                        socialViewModel = if (activeAccount.isGuest) null else socialViewModel,
                                        socialSnapshot = socialSnapshot,
                                        onOpenFolderScreen = { targetOwnerId, targetFolderId ->
                                            safeNavigate(StudioRoutes.folderRoute(targetFolderId, targetOwnerId))
                                        },
                                        onBackToHub = { safePopBack() },
                                        onOpenTrack = { trackOwnerId, trackId ->
                                            safeNavigate(StudioRoutes.studioRoute(trackId, trackOwnerId))
                                        },
                                        onOpenInbox = { convId ->
                                            safeNavigate(StudioRoutes.inboxRoute(convId))
                                        },
                                        onOpenSettings = { showSettings = true }
                                    )
                                }
                                composable(
                                    route = StudioRoutes.STUDIO,
                                    arguments = listOf(
                                        navArgument("ownerId") { type = NavType.StringType },
                                        navArgument("trackId") { type = NavType.StringType }
                                    )
                                ) { backStackEntry ->
                                    val trackOwnerId = backStackEntry.arguments?.getString("ownerId").orEmpty()
                                    val trackId = backStackEntry.arguments?.getString("trackId").orEmpty()
                                    StudioScreen(
                                        trackId = trackId,
                                        ownerId = trackOwnerId,
                                        snapshot = state.data,
                                        viewModel = viewModel,
                                        collabSnapshot = collabSnapshot,
                                        collabViewModel = if (activeAccount.isGuest) null else collabViewModel,
                                        socialViewModel = if (activeAccount.isGuest) null else socialViewModel,
                                        socialSnapshot = socialSnapshot,
                                        onOpenStudioTrack = { targetOwnerId, targetTrackId ->
                                            safeNavigate(StudioRoutes.studioRoute(targetTrackId, targetOwnerId))
                                        },
                                        onOpenFolderScreen = { targetOwnerId, targetFolderId ->
                                            safeNavigate(StudioRoutes.folderRoute(targetFolderId, targetOwnerId))
                                        },
                                        onBackToFolder = { safePopBack() },
                                        onOpenInbox = { convId ->
                                            safeNavigate(StudioRoutes.inboxRoute(convId))
                                        },
                                        onOpenSettings = { showSettings = true }
                                    )
                                }
                            }
                            ImeClosingBackHandler()
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun GuestFeatureBlockedScreen(
    featureLabel: String,
    onSignIn: () -> Unit,
    onBack: () -> Unit
) {
    val studioTheme = LocalStudioTheme.current
    Box(
        modifier = Modifier
            .fillMaxSize()
            .windowInsetsPadding(WindowInsets.safeDrawing)
            .padding(24.dp),
        contentAlignment = Alignment.Center
    ) {
        Card(
            shape = RoundedCornerShape(24.dp),
            colors = CardDefaults.cardColors(containerColor = studioTheme.cardColor),
            border = BorderStroke(1.dp, studioTheme.softCardBorder),
            modifier = Modifier
                .fillMaxWidth()
                .widthIn(max = 480.dp)
                .testTag("guest_feature_blocked_screen")
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(24.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text(
                    text = "$featureLabel Unavailable in Guest Mode",
                    style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                    textAlign = TextAlign.Center
                )
                Text(
                    text = "Guest Mode is local-only. Messaging, adding friends, and collaborating require signing in with an account. Export a JSON backup from Settings before uninstalling to avoid losing local songs.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = studioTheme.mutedColor,
                    textAlign = TextAlign.Center
                )
                Spacer(modifier = Modifier.height(4.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    OutlinedButton(
                        onClick = onBack,
                        shape = RoundedCornerShape(999.dp),
                        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        Text("Back", maxLines = 1)
                    }
                    Button(
                        onClick = onSignIn,
                        shape = RoundedCornerShape(999.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = studioTheme.primaryColor,
                            contentColor = MaterialTheme.colorScheme.onPrimary
                        ),
                        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
                        modifier = Modifier
                            .weight(1f)
                            .testTag("guest_blocked_signin_button")
                    ) {
                        Text("Sign Up / Sign In", maxLines = 1)
                    }
                }
            }
        }
    }
}
