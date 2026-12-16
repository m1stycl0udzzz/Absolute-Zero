package com.example

import android.content.Context
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.printToString
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import androidx.test.core.app.ApplicationProvider
import com.example.data.local.GuestStudioStore
import com.example.data.local.LocalMediaStore
import com.example.data.model.ProjectFolder
import com.example.data.model.ProjectType
import com.example.data.model.SongReference
import com.example.data.model.TrackItem
import com.example.data.model.UserSettings
import com.example.data.repository.StudioRepository
import com.example.ui.screens.FolderScreen
import com.example.ui.screens.StudioScreen
import com.example.ui.theme.AbsoluteZeroTheme
import com.example.ui.viewmodel.StudioSnapshot
import com.example.ui.viewmodel.StudioViewModel
import com.google.firebase.FirebaseApp
import com.google.firebase.FirebaseOptions
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FirebaseFirestore
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class StudioTrackOpenCrashTest {

    @get:Rule
    val composeRule = createComposeRule()

    private lateinit var context: Context
    private lateinit var firebaseApp: FirebaseApp
    private lateinit var guestStore: GuestStudioStore
    private lateinit var localMediaStore: LocalMediaStore
    private lateinit var viewModel: StudioViewModel

    @Before
    fun setup() {
        context = ApplicationProvider.getApplicationContext()
        firebaseApp = FirebaseApp.getApps(context).firstOrNull() ?: FirebaseApp.initializeApp(
            context,
            FirebaseOptions.Builder()
                .setApplicationId("1:1234567890:android:abcdef123456")
                .setApiKey("AIzaSyFakeKeyForUnitTest1234567890")
                .setProjectId("test-project-id")
                .build()
        )
        val db = FirebaseFirestore.getInstance(firebaseApp)
        val auth = FirebaseAuth.getInstance(firebaseApp)
        guestStore = GuestStudioStore(context)
        localMediaStore = LocalMediaStore(context)
        val repo = StudioRepository(db = db, auth = auth, guestStore = guestStore)
        viewModel = StudioViewModel(
            repository = repo,
            localMediaStore = localMediaStore,
            currentUserId = GuestStudioStore.GUEST_UID
        )
    }

    @Test
    fun clickingTrackInFolderScreen_opensStudioScreenWithoutCrash() {
        val folder = ProjectFolder(
            id = "fld_test_1",
            userId = GuestStudioStore.GUEST_UID,
            name = "Midnight Album",
            type = ProjectType.ALBUM.name
        )
        val track = TrackItem(
            id = "trk_test_1",
            userId = GuestStudioStore.GUEST_UID,
            folderId = folder.id,
            name = "Neon Skyline",
            bpm = 124L,
            lyrics = "[Verse 1]\nWalking under neon lights\nCounting shadows in the night\n\n[Chorus]\nStay awake till dawn breaks through",
            notes = "Keep chorus harmonies wide",
            references = listOf(
                SongReference(
                    id = "ref_1",
                    spotifyTrackId = "sp_1",
                    spotifyUrl = "https://open.spotify.com/track/sp_1",
                    title = "Midnight City",
                    artist = "M83",
                    albumName = "Hurry Up, We're Dreaming"
                )
            )
        )
        val snapshot = StudioSnapshot(
            settings = UserSettings(
                userId = GuestStudioStore.GUEST_UID,
                displayName = "Guest Artist",
                username = "guest_artist",
                profileSetupDone = true
            ),
            folders = listOf(folder),
            tracks = listOf(track),
            memos = emptyList()
        )

        composeRule.setContent {
            AbsoluteZeroTheme {
                val navController = rememberNavController()
                NavHost(
                    navController = navController,
                    startDestination = StudioRoutes.FOLDER
                ) {
                    composable(
                        route = StudioRoutes.FOLDER,
                        arguments = listOf(
                            navArgument("ownerId") { type = NavType.StringType; defaultValue = GuestStudioStore.GUEST_UID },
                            navArgument("folderId") { type = NavType.StringType; defaultValue = folder.id }
                        )
                    ) { backStackEntry ->
                        val fOwner = backStackEntry.arguments?.getString("ownerId").orEmpty().ifBlank { GuestStudioStore.GUEST_UID }
                        val fId = backStackEntry.arguments?.getString("folderId").orEmpty().ifBlank { folder.id }
                        FolderScreen(
                            folderId = fId,
                            ownerId = fOwner,
                            snapshot = snapshot,
                            viewModel = viewModel,
                            onBackToHub = {},
                            onOpenTrack = { trackOwnerId, trackId ->
                                navController.navigate(StudioRoutes.studioRoute(trackId, trackOwnerId))
                            },
                            onOpenSettings = {}
                        )
                    }
                    composable(
                        route = StudioRoutes.STUDIO,
                        arguments = listOf(
                            navArgument("ownerId") { type = NavType.StringType },
                            navArgument("trackId") { type = NavType.StringType }
                        )
                    ) { backStackEntry ->
                        val tOwner = backStackEntry.arguments?.getString("ownerId").orEmpty()
                        val tId = backStackEntry.arguments?.getString("trackId").orEmpty()
                        StudioScreen(
                            trackId = tId,
                            ownerId = tOwner,
                            snapshot = snapshot,
                            viewModel = viewModel,
                            onBackToFolder = { navController.popBackStack() },
                            onOpenSettings = {}
                        )
                    }
                }
            }
        }

        composeRule.waitForIdle()
        composeRule.onNodeWithTag("track_row_${track.id}").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("track_row_${track.id}").performClick()
        composeRule.waitForIdle()

        println("DIAG_TREE_AFTER_CLICK:\n" + composeRule.onRoot().printToString())
        composeRule.onNodeWithTag("studio_title_input").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("studio_lyrics_input").performScrollTo().assertIsDisplayed()
    }

    @Test
    fun clickingLegacyTrackWithBlankUserId_opensStudioScreenWithoutCrash() {
        val folder = ProjectFolder(
            id = "fld_legacy_1",
            userId = "",
            name = "Legacy Folder",
            type = ProjectType.EP.name
        )
        val track = TrackItem(
            id = "trk_legacy_1",
            userId = "",
            folderId = folder.id,
            name = "Old Demo",
            lyrics = "First line here"
        )
        val snapshot = StudioSnapshot(
            settings = UserSettings(
                userId = GuestStudioStore.GUEST_UID,
                displayName = "Guest Artist",
                username = "guest_artist",
                profileSetupDone = true
            ),
            folders = listOf(folder),
            tracks = listOf(track),
            memos = emptyList()
        )

        composeRule.setContent {
            AbsoluteZeroTheme {
                val navController = rememberNavController()
                NavHost(
                    navController = navController,
                    startDestination = StudioRoutes.FOLDER
                ) {
                    composable(
                        route = StudioRoutes.FOLDER,
                        arguments = listOf(
                            navArgument("ownerId") { type = NavType.StringType; defaultValue = GuestStudioStore.GUEST_UID },
                            navArgument("folderId") { type = NavType.StringType; defaultValue = folder.id }
                        )
                    ) {
                        FolderScreen(
                            folderId = folder.id,
                            ownerId = GuestStudioStore.GUEST_UID,
                            snapshot = snapshot,
                            viewModel = viewModel,
                            onBackToHub = {},
                            onOpenTrack = { trackOwnerId, trackId ->
                                navController.navigate(StudioRoutes.studioRoute(trackId, trackOwnerId))
                            },
                            onOpenSettings = {}
                        )
                    }
                    composable(
                        route = StudioRoutes.STUDIO,
                        arguments = listOf(
                            navArgument("ownerId") { type = NavType.StringType },
                            navArgument("trackId") { type = NavType.StringType }
                        )
                    ) { backStackEntry ->
                        val tOwner = backStackEntry.arguments?.getString("ownerId").orEmpty()
                        val tId = backStackEntry.arguments?.getString("trackId").orEmpty()
                        StudioScreen(
                            trackId = tId,
                            ownerId = tOwner,
                            snapshot = snapshot,
                            viewModel = viewModel,
                            onBackToFolder = { navController.popBackStack() },
                            onOpenSettings = {}
                        )
                    }
                }
            }
        }

        composeRule.waitForIdle()
        composeRule.onNodeWithTag("track_row_${track.id}").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("track_row_${track.id}").performClick()
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("studio_title_input").performScrollTo().assertIsDisplayed()
    }

    @Test
    fun studioScreen_switchTabsAndStructureView_doesNotCrash() {
        val folder = ProjectFolder(
            id = "fld_tab_1",
            userId = GuestStudioStore.GUEST_UID,
            name = "Tab Folder",
            type = ProjectType.ALBUM.name
        )
        val track = TrackItem(
            id = "trk_tab_1",
            userId = GuestStudioStore.GUEST_UID,
            folderId = folder.id,
            name = "Tabbed Song",
            bpm = 110L,
            lyrics = "[Verse 1]\nLine one\nLine two\n\n[Chorus]\nChorus line",
            notes = "Draft notes"
        )
        val snapshot = StudioSnapshot(
            settings = UserSettings(
                userId = GuestStudioStore.GUEST_UID,
                displayName = "Guest Artist",
                username = "guest_artist",
                profileSetupDone = true
            ),
            folders = listOf(folder),
            tracks = listOf(track),
            memos = emptyList()
        )

        composeRule.setContent {
            AbsoluteZeroTheme {
                StudioScreen(
                    trackId = track.id,
                    ownerId = GuestStudioStore.GUEST_UID,
                    snapshot = snapshot,
                    viewModel = viewModel,
                    onBackToFolder = {},
                    onOpenSettings = {}
                )
            }
        }

        composeRule.waitForIdle()
        composeRule.onNodeWithText("By Structure").performScrollTo().performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithText("Notes").performScrollTo().performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("studio_notes_input").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithText("Tools").performScrollTo().performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithText("Songwriting Tools").performScrollTo().assertIsDisplayed()
    }

    @Test
    fun appContentGuestFlow_openExistingTrackFromFolder_opensStudio() = kotlinx.coroutines.test.runTest {
        val folderId = guestStore.saveFolder(
            ProjectFolder(
                name = "My Guest EP",
                type = ProjectType.EP.name
            )
        )
        val trackId = guestStore.saveTrack(
            TrackItem(
                folderId = folderId,
                name = "Opening Night",
                lyrics = "Verse line 1"
            )
        )
        guestStore.saveSettings(
            UserSettings(
                userId = GuestStudioStore.GUEST_UID,
                profileSetupDone = true,
                displayName = "Guest",
                username = "guest_user",
                fxEnabled = false
            )
        )
        localMediaStore.saveThemePrefs(
            UserSettings(
                userId = GuestStudioStore.GUEST_UID,
                fxEnabled = false
            )
        )

        composeRule.setContent {
            AppContent()
        }

        composeRule.waitForIdle()
        composeRule.onNodeWithTag("auth_guest_button").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("auth_guest_confirm_button").performClick()
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("folder_row_$folderId").performScrollTo().performClick()
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("track_row_$trackId").performScrollTo().performClick()
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("studio_title_input").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("studio_lyrics_input").performScrollTo().assertIsDisplayed()
    }
}
