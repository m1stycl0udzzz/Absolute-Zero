package com.example.ui.components

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.aspectRatio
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
import androidx.compose.material.icons.rounded.ArrowDropDown
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.ChatBubbleOutline
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Image
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.VerifiedUser
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.ModalBottomSheetProperties
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import com.example.data.model.StatusDurationUnit
import com.example.data.model.formatRemainingStatusTime
import com.example.ui.theme.DisplayNameFontOptions
import com.example.ui.theme.HslColor
import com.example.ui.theme.angledLinearGradientBrush
import com.example.ui.theme.computeContrastingOnColor
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.model.AvailabilityStatus
import com.example.data.model.BannerModes
import com.example.data.model.PresetRoles
import com.example.data.model.ProfileValidation
import com.example.data.model.ProjectFolder
import com.example.data.model.TrackItem
import com.example.data.model.UserSettings
import com.example.ui.theme.LocalStudioTheme
import com.example.ui.viewmodel.StudioViewModel
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

@Composable
private fun StudioAccountBadge(
    username: String,
    email: String,
    modifier: Modifier = Modifier
) {
    val studioTheme = LocalStudioTheme.current
    val externalEmail = email.takeIf { it.isNotBlank() && !it.endsWith("@users.absolutezero.app") }.orEmpty()
    val badgeLabel = when {
        username.isNotBlank() && externalEmail.isNotBlank() -> "@$username · $externalEmail"
        username.isNotBlank() -> "Studio Account · @$username"
        externalEmail.isNotBlank() -> "Studio Account · $externalEmail"
        else -> "Email & Password Account"
    }
    Surface(
        shape = RoundedCornerShape(999.dp),
        color = studioTheme.softTintColor,
        border = BorderStroke(1.dp, studioTheme.primaryColor.copy(alpha = 0.35f)),
        modifier = modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            AccentGradientIcon(
                imageVector = Icons.Rounded.VerifiedUser,
                contentDescription = null,
                modifier = Modifier.size(18.dp)
            )
            Text(
                text = badgeLabel,
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
fun ProfileSetupScreen(
    settings: UserSettings,
    viewModel: StudioViewModel,
    accountCount: Int = 1,
    onOpenAccountSwitcher: () -> Unit = {},
    onSignOut: () -> Unit
) {
    val studioTheme = LocalStudioTheme.current
    var username by remember { mutableStateOf(settings.username) }
    var displayName by remember { mutableStateOf(settings.displayName) }
    var location by remember { mutableStateOf(settings.location) }
    var roles by remember { mutableStateOf(settings.roles) }
    var bio by remember { mutableStateOf(settings.bio) }
    var errorMsg by remember { mutableStateOf<String?>(null) }
    var busy by remember { mutableStateOf(false) }

    ImeClosingBackHandler()

    Box(
        modifier = Modifier
            .fillMaxSize()
            .windowInsetsPadding(WindowInsets.safeDrawing)
            .imePadding()
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 24.dp)
                .widthIn(max = 540.dp)
                .align(Alignment.Center),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                AbsoluteZeroWordmark(showKelvinBadge = true)
                Row(
                    horizontalArrangement = Arrangement.spacedBy(2.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    TextButton(onClick = onOpenAccountSwitcher) {
                        Text(if (accountCount > 1) "Accounts ($accountCount)" else "Switch")
                    }
                    TextButton(onClick = onSignOut) {
                        Text(stringResource(R.string.sign_out))
                    }
                }
            }

            Text(
                text = "Set up your artist profile",
                style = MaterialTheme.typography.headlineMedium
            )
            Text(
                text = "Pick a unique @username so other artists can search for you, send friend requests, and message you.",
                style = MaterialTheme.typography.bodyMedium,
                color = studioTheme.mutedColor
            )

            Card(
                shape = RoundedCornerShape(26.dp),
                colors = CardDefaults.cardColors(containerColor = studioTheme.cardColor),
                border = BorderStroke(1.dp, studioTheme.softCardBorder),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(18.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    StudioAccountBadge(username = settings.username, email = settings.email)

                    val fieldColors = OutlinedTextFieldDefaults.colors(
                        focusedContainerColor = studioTheme.bgColor,
                        unfocusedContainerColor = studioTheme.bgColor,
                        focusedBorderColor = studioTheme.primaryColor,
                        unfocusedBorderColor = studioTheme.borderColor
                    )

                    OutlinedTextField(
                        value = username,
                        onValueChange = {
                            if (it.length <= 20) {
                                username = it
                                errorMsg = null
                            }
                        },
                        label = { Text("Username") },
                        prefix = { Text("@") },
                        supportingText = { Text("3–20 lowercase letters, numbers, or _") },
                        singleLine = true,
                        shape = RoundedCornerShape(16.dp),
                        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Next),
                        colors = fieldColors,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("setup_username_input")
                    )

                    OutlinedTextField(
                        value = displayName,
                        onValueChange = {
                            if (it.length <= 40) {
                                displayName = it
                                errorMsg = null
                            }
                        },
                        label = { Text("Display name") },
                        singleLine = true,
                        shape = RoundedCornerShape(16.dp),
                        keyboardOptions = KeyboardOptions(
                            capitalization = KeyboardCapitalization.Words,
                            imeAction = ImeAction.Next
                        ),
                        colors = fieldColors,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("setup_display_name_input")
                    )

                    OutlinedTextField(
                        value = location,
                        onValueChange = { if (it.length <= 80) location = it },
                        label = { Text("Location (optional)") },
                        placeholder = { Text("City, Country") },
                        singleLine = true,
                        shape = RoundedCornerShape(16.dp),
                        colors = fieldColors,
                        modifier = Modifier.fillMaxWidth()
                    )

                    Text(
                        text = "Role(s) (optional)",
                        style = MaterialTheme.typography.labelMedium,
                        color = studioTheme.mutedColor
                    )
                    GenreTagEditor(
                        genreCsv = roles,
                        suggestions = PresetRoles,
                        onGenreChange = { roles = it.take(200) },
                        placeholderEmpty = "Songwriter, Producer, Vocalist…",
                        placeholderMore = "Add another role",
                        addContentDescription = "Add role"
                    )

                    OutlinedTextField(
                        value = bio,
                        onValueChange = { if (it.length <= 300) bio = it },
                        label = { Text("Bio (optional)") },
                        minLines = 2,
                        maxLines = 4,
                        shape = RoundedCornerShape(16.dp),
                        colors = fieldColors,
                        modifier = Modifier.fillMaxWidth()
                    )

                    errorMsg?.let { err ->
                        Text(
                            text = err,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.error
                        )
                    }

                    AccentFilledButton(
                        onClick = {
                            if (busy) return@AccentFilledButton
                            val validationError = ProfileValidation.validateUsername(username)
                                ?: ProfileValidation.validateDisplayName(displayName)
                            if (validationError != null) {
                                errorMsg = validationError
                                return@AccentFilledButton
                            }
                            busy = true
                            viewModel.saveProfile(
                                username = username,
                                displayName = displayName,
                                bio = bio,
                                roles = roles,
                                location = location,
                                avatarFileName = settings.avatarFileName,
                                bannerMode = settings.bannerMode,
                                bannerFileName = settings.bannerFileName,
                                bannerAH = settings.bannerAH,
                                bannerAS = settings.bannerAS,
                                bannerAL = settings.bannerAL,
                                bannerBH = settings.bannerBH,
                                bannerBS = settings.bannerBS,
                                bannerBL = settings.bannerBL,
                                availabilityStatus = settings.availabilityStatus,
                                dawSetup = settings.dawSetup,
                                socialHandle = settings.socialHandle,
                                websiteUrl = settings.websiteUrl,
                                pinnedTrackId = settings.pinnedTrackId,
                                pinnedFolderId = settings.pinnedFolderId,
                                showEmailOnProfile = settings.showEmailOnProfile
                            ) { ok, err ->
                                busy = false
                                if (!ok) errorMsg = err
                            }
                        },
                        enabled = !busy,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(52.dp)
                            .testTag("complete_profile_setup_button")
                    ) {
                        if (busy) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(20.dp),
                                color = studioTheme.onAccent,
                                strokeWidth = 2.dp
                            )
                        } else {
                            Text("Enter studio", fontWeight = FontWeight.SemiBold)
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun EditFullProfileSheet(
    settings: UserSettings,
    tracks: List<TrackItem>,
    folders: List<ProjectFolder> = emptyList(),
    viewModel: StudioViewModel,
    onDismiss: () -> Unit
) {
    val studioTheme = LocalStudioTheme.current
    val scope = rememberCoroutineScope()
    val imeGuard = rememberWindowImeGuard()

    var username by remember(settings.userId) { mutableStateOf(settings.username) }
    var displayName by remember(settings.userId) { mutableStateOf(settings.displayName) }
    var bio by remember(settings.userId) { mutableStateOf(settings.bio) }
    var roles by remember(settings.userId) { mutableStateOf(settings.roles) }
    var location by remember(settings.userId) { mutableStateOf(settings.location) }
    var avatarFileName by remember(settings.userId) { mutableStateOf(settings.avatarFileName) }
    var avatarDataState by remember(settings.userId) { mutableStateOf(settings.avatarData) }

    var bannerMode by remember(settings.userId) { mutableStateOf(settings.bannerMode) }
    var bannerFileName by remember(settings.userId) { mutableStateOf(settings.bannerFileName) }
    var bannerDataState by remember(settings.userId) { mutableStateOf(settings.bannerData) }
    var bannerAH by remember(settings.userId) { mutableLongStateOf(settings.bannerAH) }
    var bannerAS by remember(settings.userId) { mutableLongStateOf(settings.bannerAS) }
    var bannerAL by remember(settings.userId) { mutableLongStateOf(settings.bannerAL) }
    var bannerBH by remember(settings.userId) { mutableLongStateOf(settings.bannerBH) }
    var bannerBS by remember(settings.userId) { mutableLongStateOf(settings.bannerBS) }
    var bannerBL by remember(settings.userId) { mutableLongStateOf(settings.bannerBL) }
    var activeBannerStop by remember(settings.userId) { mutableStateOf("a") }

    var profileUiTheme by remember(settings.userId) { mutableStateOf(settings.profileUiTheme) }
    var profileThemeMode by remember(settings.userId) { mutableStateOf(settings.profileThemeMode) }
    var profileThemeAH by remember(settings.userId) { mutableLongStateOf(settings.profileThemeAH) }
    var profileThemeAS by remember(settings.userId) { mutableLongStateOf(settings.profileThemeAS) }
    var profileThemeAL by remember(settings.userId) { mutableLongStateOf(settings.profileThemeAL) }
    var profileThemeBH by remember(settings.userId) { mutableLongStateOf(settings.profileThemeBH) }
    var profileThemeBS by remember(settings.userId) { mutableLongStateOf(settings.profileThemeBS) }
    var profileThemeBL by remember(settings.userId) { mutableLongStateOf(settings.profileThemeBL) }
    var profileThemeAngleDeg by remember(settings.userId) { mutableLongStateOf(settings.profileThemeAngleDeg) }
    var activeThemeStop by remember(settings.userId) { mutableStateOf("a") }

    var displayNameFont by remember(settings.userId) { mutableStateOf(settings.displayNameFont.ifBlank { "default" }) }
    var displayNameColorMode by remember(settings.userId) { mutableStateOf(settings.displayNameColorMode) }
    var displayNameColorAH by remember(settings.userId) { mutableLongStateOf(settings.displayNameColorAH) }
    var displayNameColorAS by remember(settings.userId) { mutableLongStateOf(settings.displayNameColorAS) }
    var displayNameColorAL by remember(settings.userId) { mutableLongStateOf(settings.displayNameColorAL) }
    var displayNameColorBH by remember(settings.userId) { mutableLongStateOf(settings.displayNameColorBH) }
    var displayNameColorBS by remember(settings.userId) { mutableLongStateOf(settings.displayNameColorBS) }
    var displayNameColorBL by remember(settings.userId) { mutableLongStateOf(settings.displayNameColorBL) }
    var activeNameColorStop by remember(settings.userId) { mutableStateOf("a") }

    var availabilityKey by remember(settings.userId) { mutableStateOf(settings.availabilityStatus) }
    var dawSetup by remember(settings.userId) { mutableStateOf(settings.dawSetup) }
    var socialHandle by remember(settings.userId) { mutableStateOf(settings.socialHandle) }
    var websiteUrl by remember(settings.userId) { mutableStateOf(settings.websiteUrl) }
    var showEmailOnProfile by remember(settings.userId) { mutableStateOf(settings.showEmailOnProfile) }
    var pinnedTrackId by remember(settings.userId) { mutableStateOf(settings.pinnedTrackId) }
    var showTrackMenu by remember { mutableStateOf(false) }
    var pinnedFolderId by remember(settings.userId) { mutableStateOf(settings.pinnedFolderId) }
    var showFolderMenu by remember { mutableStateOf(false) }

    var pendingAvatarCropUri by remember { mutableStateOf<Uri?>(null) }
    var pendingBannerCropUri by remember { mutableStateOf<Uri?>(null) }
    var mediaBusy by remember { mutableStateOf(false) }
    var saveBusy by remember { mutableStateOf(false) }
    var errorMsg by remember { mutableStateOf<String?>(null) }

    val avatarPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        if (viewModel.isGifUri(uri)) {
            mediaBusy = true
            scope.launch {
                runCatching { viewModel.saveAvatarGif(uri) }
                    .onSuccess {
                        avatarFileName = it
                        avatarDataState = ""
                    }
                    .onFailure { errorMsg = it.localizedMessage ?: "Could not load GIF avatar." }
                mediaBusy = false
            }
        } else {
            pendingAvatarCropUri = uri
        }
    }

    val bannerPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        if (viewModel.isGifUri(uri)) {
            mediaBusy = true
            scope.launch {
                runCatching { viewModel.saveBannerGif(uri) }
                    .onSuccess {
                        bannerFileName = it
                        bannerDataState = ""
                        bannerMode = BannerModes.MEDIA
                    }
                    .onFailure { errorMsg = it.localizedMessage ?: "Could not load GIF banner." }
                mediaBusy = false
            }
        } else {
            pendingBannerCropUri = uri
        }
    }

    pendingAvatarCropUri?.let { uri ->
        CropCoverDialog(
            imageUri = uri,
            aspectRatio = 1f,
            isCircular = true,
            title = "Crop profile picture",
            onCropped = { bitmap ->
                pendingAvatarCropUri = null
                mediaBusy = true
                scope.launch {
                    runCatching { viewModel.saveAvatarBitmap(bitmap) }
                        .onSuccess {
                            avatarFileName = it
                            avatarDataState = ""
                        }
                        .onFailure { errorMsg = it.localizedMessage ?: "Could not save avatar." }
                    mediaBusy = false
                }
            },
            onDismiss = { pendingAvatarCropUri = null }
        )
    }

    pendingBannerCropUri?.let { uri ->
        CropCoverDialog(
            imageUri = uri,
            aspectRatio = 2.5f,
            title = "Crop banner",
            onCropped = { bitmap ->
                pendingBannerCropUri = null
                mediaBusy = true
                scope.launch {
                    runCatching { viewModel.saveBannerBitmap(bitmap) }
                        .onSuccess {
                            bannerFileName = it
                            bannerDataState = ""
                            bannerMode = BannerModes.MEDIA
                        }
                        .onFailure { errorMsg = it.localizedMessage ?: "Could not save banner." }
                    mediaBusy = false
                }
            },
            onDismiss = { pendingBannerCropUri = null }
        )
    }

    val previewSettings = remember(
        settings.userId,
        avatarFileName,
        avatarDataState,
        bannerMode,
        bannerFileName,
        bannerDataState,
        bannerAH,
        bannerAS,
        bannerAL,
        bannerBH,
        bannerBS,
        bannerBL,
        availabilityKey,
        displayName,
        username
    ) {
        settings.copy(
            displayName = displayName,
            username = username,
            avatarFileName = avatarFileName,
            avatarData = avatarDataState,
            bannerMode = bannerMode,
            bannerFileName = bannerFileName,
            bannerData = bannerDataState,
            bannerAH = bannerAH,
            bannerAS = bannerAS,
            bannerAL = bannerAL,
            bannerBH = bannerBH,
            bannerBS = bannerBS,
            bannerBL = bannerBL,
            availabilityStatus = availabilityKey,
            showEmailOnProfile = showEmailOnProfile
        )
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        properties = ModalBottomSheetProperties(shouldDismissOnBackPress = !imeGuard.shouldBlockBackDismiss),
        shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
        containerColor = studioTheme.cardColor
    ) {
        WindowImeGuardEffect(imeGuard)
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .imePadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
                .padding(bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text(
                text = stringResource(R.string.edit_profile),
                style = MaterialTheme.typography.titleLarge
            )

            StudioAccountBadge(username = settings.username, email = settings.email)

            // Live Banner + Avatar preview
            Box(
                modifier = Modifier.fillMaxWidth()
            ) {
                ProfileBannerBox(
                    settings = previewSettings,
                    bannerFile = viewModel.getBannerFile(bannerFileName),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(bottom = 34.dp)
                        .aspectRatio(2.5f)
                        .clip(RoundedCornerShape(22.dp))
                        .border(1.dp, studioTheme.softCardBorder, RoundedCornerShape(22.dp))
                )
                ArtistAvatar(
                    avatarFile = viewModel.getAvatarFile(avatarFileName),
                    displayName = previewSettings.effectiveTitle(),
                    size = 76.dp,
                    avatarData = previewSettings.avatarData,
                    statusDotColor = AvailabilityStatus.fromKey(availabilityKey).color,
                    statusIcon = AvailabilityStatus.fromKey(availabilityKey).icon,
                    modifier = Modifier
                        .align(Alignment.BottomStart)
                        .padding(start = 14.dp)
                )
            }

            // Profile picture controls (GIF or cropped image)
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                OutlinedButton(
                    onClick = {
                        avatarPicker.launch(
                            PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                        )
                    },
                    enabled = !mediaBusy,
                    shape = RoundedCornerShape(999.dp),
                    modifier = Modifier
                        .weight(1f)
                        .testTag("pick_avatar_button")
                ) {
                    Icon(Icons.Rounded.Image, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Avatar (Image / GIF)")
                }
                if (avatarFileName.isNotBlank() || avatarDataState.isNotBlank()) {
                    TextButton(onClick = {
                        avatarFileName = ""
                        avatarDataState = ""
                    }) {
                        Text(stringResource(R.string.remove_image))
                    }
                }
            }

            // Banner Mode & Color Wheel / Media picker
            Text(
                text = "Banner style",
                style = MaterialTheme.typography.labelMedium,
                color = studioTheme.mutedColor
            )
            SegmentedRow(
                options = listOf(
                    BannerModes.SOLID to "Solid",
                    BannerModes.GRADIENT to "Gradient",
                    BannerModes.MEDIA to "Image / GIF"
                ),
                selectedKey = bannerMode,
                onSelect = { mode ->
                    if (mode == BannerModes.SOLID) activeBannerStop = "a"
                    bannerMode = mode
                }
            )

            if (bannerMode == BannerModes.MEDIA) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    OutlinedButton(
                        onClick = {
                            bannerPicker.launch(
                                PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                            )
                        },
                        enabled = !mediaBusy,
                        shape = RoundedCornerShape(999.dp),
                        modifier = Modifier
                            .weight(1f)
                            .testTag("pick_banner_button")
                    ) {
                        Icon(Icons.Rounded.Image, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(if (bannerFileName.isBlank() && bannerDataState.isBlank()) "Upload Banner (Image / GIF)" else "Change Banner")
                    }
                    if (bannerFileName.isNotBlank() || bannerDataState.isNotBlank()) {
                        TextButton(onClick = {
                            bannerFileName = ""
                            bannerDataState = ""
                            bannerMode = BannerModes.GRADIENT
                        }) {
                            Text(stringResource(R.string.remove_image))
                        }
                    }
                }
            } else {
                val activeH = if (activeBannerStop == "b" && bannerMode == BannerModes.GRADIENT) bannerBH else bannerAH
                val activeS = if (activeBannerStop == "b" && bannerMode == BannerModes.GRADIENT) bannerBS else bannerAS
                val activeL = if (activeBannerStop == "b" && bannerMode == BannerModes.GRADIENT) bannerBL else bannerAL

                HslColorWheel(
                    hue = activeH.toInt(),
                    saturation = activeS.toInt(),
                    lightness = activeL.toInt(),
                    wheelSize = 170.dp,
                    onHueSatChange = { h, s ->
                        if (activeBannerStop == "b" && bannerMode == BannerModes.GRADIENT) {
                            bannerBH = h.toLong()
                            bannerBS = s.toLong()
                        } else {
                            bannerAH = h.toLong()
                            bannerAS = s.toLong()
                        }
                    },
                    modifier = Modifier.align(Alignment.CenterHorizontally)
                )

                if (bannerMode == BannerModes.GRADIENT) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(16.dp, Alignment.CenterHorizontally)
                    ) {
                        val colorA = previewSettings.bannerAColor().toComposeColor()
                        val colorB = previewSettings.bannerBColor().toComposeColor()
                        Box(
                            modifier = Modifier
                                .size(38.dp)
                                .scale(if (activeBannerStop == "a") 1.15f else 1f)
                                .clip(CircleShape)
                                .background(colorA)
                                .border(
                                    width = 2.dp,
                                    color = if (activeBannerStop == "a") MaterialTheme.colorScheme.onSurface else studioTheme.borderColor,
                                    shape = CircleShape
                                )
                                .clickable { activeBannerStop = "a" }
                        )
                        Box(
                            modifier = Modifier
                                .size(38.dp)
                                .scale(if (activeBannerStop == "b") 1.15f else 1f)
                                .clip(CircleShape)
                                .background(colorB)
                                .border(
                                    width = 2.dp,
                                    color = if (activeBannerStop == "b") MaterialTheme.colorScheme.onSurface else studioTheme.borderColor,
                                    shape = CircleShape
                                )
                                .clickable { activeBannerStop = "b" }
                        )
                    }
                }

                Slider(
                    value = activeL.toFloat(),
                    onValueChange = { lVal ->
                        val clamped = lVal.roundToInt().coerceIn(0, 100).toLong()
                        if (activeBannerStop == "b" && bannerMode == BannerModes.GRADIENT) {
                            bannerBL = clamped
                        } else {
                            bannerAL = clamped
                        }
                    },
                    valueRange = 0f..100f,
                    colors = SliderDefaults.colors(
                        thumbColor = studioTheme.primaryColor,
                        activeTrackColor = studioTheme.primaryColor
                    )
                )

                HexColorInputRow(
                    hue = activeH.toInt(),
                    saturation = activeS.toInt(),
                    lightness = activeL.toInt(),
                    minLightness = 0,
                    maxLightness = 100,
                    label = if (bannerMode == BannerModes.GRADIENT) {
                        "Banner hex (${if (activeBannerStop == "b") "Stop B" else "Stop A"})"
                    } else {
                        "Banner hex"
                    },
                    testTagName = "banner_hex_input",
                    onColorParsed = { h, s, l ->
                        if (activeBannerStop == "b" && bannerMode == BannerModes.GRADIENT) {
                            bannerBH = h.toLong()
                            bannerBS = s.toLong()
                            bannerBL = l.toLong()
                        } else {
                            bannerAH = h.toLong()
                            bannerAS = s.toLong()
                            bannerAL = l.toLong()
                        }
                    }
                )
            }

            // Profile UI Theme (Discord-style Light / Dark UI + optional surface tint)
            Text(
                text = "Profile UI appearance",
                style = MaterialTheme.typography.labelMedium,
                color = studioTheme.mutedColor
            )
            SegmentedRow(
                options = listOf(
                    "match" to "Match App",
                    "dark" to "Dark UI",
                    "light" to "Light UI"
                ),
                selectedKey = if (profileUiTheme == "dark" || profileUiTheme == "light") profileUiTheme else "match",
                onSelect = { mode ->
                    profileUiTheme = if (mode == "match") "" else mode
                },
                modifier = Modifier.testTag("profile_ui_theme_segmented")
            )

            Text(
                text = "Profile surface tint (optional)",
                style = MaterialTheme.typography.labelMedium,
                color = studioTheme.mutedColor
            )
            SegmentedRow(
                options = listOf(
                    "default" to "Clean",
                    "solid" to "Solid",
                    "grad" to "Gradient"
                ),
                selectedKey = if (profileThemeMode == "solid" || profileThemeMode == "grad") profileThemeMode else "default",
                onSelect = { mode ->
                    if (mode == "solid") activeThemeStop = "a"
                    profileThemeMode = if (mode == "default") "" else mode
                },
                modifier = Modifier.testTag("profile_theme_mode_segmented")
            )

            if (profileThemeMode == "solid" || profileThemeMode == "grad") {
                val pThemeA = HslColor(profileThemeAH.toInt(), profileThemeAS.toInt(), profileThemeAL.toInt())
                val pThemeB = HslColor(profileThemeBH.toInt(), profileThemeBS.toInt(), profileThemeBL.toInt())
                val activeTH = if (activeThemeStop == "b" && profileThemeMode == "grad") profileThemeBH else profileThemeAH
                val activeTS = if (activeThemeStop == "b" && profileThemeMode == "grad") profileThemeBS else profileThemeAS
                val activeTL = if (activeThemeStop == "b" && profileThemeMode == "grad") profileThemeBL else profileThemeAL

                HslColorWheel(
                    hue = activeTH.toInt(),
                    saturation = activeTS.toInt(),
                    lightness = activeTL.toInt(),
                    wheelSize = 170.dp,
                    onHueSatChange = { h, s ->
                        if (activeThemeStop == "b" && profileThemeMode == "grad") {
                            profileThemeBH = h.toLong()
                            profileThemeBS = s.toLong()
                        } else {
                            profileThemeAH = h.toLong()
                            profileThemeAS = s.toLong()
                        }
                    },
                    modifier = Modifier.align(Alignment.CenterHorizontally)
                )

                if (profileThemeMode == "grad") {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(16.dp, Alignment.CenterHorizontally)
                    ) {
                        val colorA = pThemeA.toComposeColor()
                        val colorB = pThemeB.toComposeColor()
                        Box(
                            modifier = Modifier
                                .size(38.dp)
                                .scale(if (activeThemeStop == "a") 1.15f else 1f)
                                .clip(CircleShape)
                                .background(colorA)
                                .border(
                                    width = 2.dp,
                                    color = if (activeThemeStop == "a") MaterialTheme.colorScheme.onSurface else studioTheme.borderColor,
                                    shape = CircleShape
                                )
                                .clickable { activeThemeStop = "a" }
                        )
                        Box(
                            modifier = Modifier
                                .size(38.dp)
                                .scale(if (activeThemeStop == "b") 1.15f else 1f)
                                .clip(CircleShape)
                                .background(colorB)
                                .border(
                                    width = 2.dp,
                                    color = if (activeThemeStop == "b") MaterialTheme.colorScheme.onSurface else studioTheme.borderColor,
                                    shape = CircleShape
                                )
                                .clickable { activeThemeStop = "b" }
                        )
                    }
                }

                Slider(
                    value = activeTL.toFloat(),
                    onValueChange = { lVal ->
                        val clamped = lVal.roundToInt().coerceIn(0, 100).toLong()
                        if (activeThemeStop == "b" && profileThemeMode == "grad") {
                            profileThemeBL = clamped
                        } else {
                            profileThemeAL = clamped
                        }
                    },
                    valueRange = 0f..100f,
                    colors = SliderDefaults.colors(
                        thumbColor = pThemeA.toComposeColor(),
                        activeTrackColor = pThemeA.toComposeColor()
                    )
                )

                HexColorInputRow(
                    hue = activeTH.toInt(),
                    saturation = activeTS.toInt(),
                    lightness = activeTL.toInt(),
                    minLightness = 0,
                    maxLightness = 100,
                    label = if (profileThemeMode == "grad") {
                        "Tint hex (${if (activeThemeStop == "b") "Stop B" else "Stop A"})"
                    } else {
                        "Tint hex"
                    },
                    testTagName = "profile_theme_hex_input",
                    onColorParsed = { h, s, l ->
                        if (activeThemeStop == "b" && profileThemeMode == "grad") {
                            profileThemeBH = h.toLong()
                            profileThemeBS = s.toLong()
                            profileThemeBL = l.toLong()
                        } else {
                            profileThemeAH = h.toLong()
                            profileThemeAS = s.toLong()
                            profileThemeAL = l.toLong()
                        }
                    }
                )

                if (profileThemeMode == "grad") {
                    Text(
                        text = "Gradient direction (${profileThemeAngleDeg}°)",
                        style = MaterialTheme.typography.labelMedium,
                        color = studioTheme.mutedColor
                    )
                    Slider(
                        value = profileThemeAngleDeg.toFloat(),
                        onValueChange = { deg ->
                            profileThemeAngleDeg = deg.roundToInt().coerceIn(0, 360).toLong()
                        },
                        valueRange = 0f..360f,
                        colors = SliderDefaults.colors(
                            thumbColor = pThemeA.toComposeColor(),
                            activeTrackColor = pThemeA.toComposeColor()
                        ),
                        modifier = Modifier.testTag("profile_theme_angle_slider")
                    )
                }

                val previewBrush = if (profileThemeMode == "grad") {
                    angledLinearGradientBrush(
                        listOf(pThemeA.toComposeColor(), pThemeB.toComposeColor()),
                        profileThemeAngleDeg.toInt()
                    )
                } else {
                    val col = pThemeA.toComposeColor()
                    Brush.linearGradient(listOf(col, col))
                }
                val previewOnAccent = if (profileThemeMode == "grad") {
                    computeContrastingOnColor(pThemeA.toComposeColor(), pThemeB.toComposeColor())
                } else {
                    computeContrastingOnColor(pThemeA.toComposeColor())
                }
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(999.dp))
                        .background(previewBrush)
                        .padding(vertical = 10.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = "Profile Surface Tint",
                        style = MaterialTheme.typography.labelLarge,
                        color = previewOnAccent
                    )
                }
            }

            // Identity fields (no manual email typing)
            OutlinedTextField(
                value = displayName,
                onValueChange = {
                    if (it.length <= 40) {
                        displayName = it
                        errorMsg = null
                    }
                },
                label = { Text("Display name") },
                singleLine = true,
                shape = RoundedCornerShape(16.dp),
                keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Words),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("profile_display_name_input")
            )

            // Display Name Font & Color (Solid / Gradient)
            Text(
                text = "Display name font",
                style = MaterialTheme.typography.labelMedium,
                color = studioTheme.mutedColor
            )
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                DisplayNameFontOptions.forEach { option ->
                    val selected = displayNameFont == option.key
                    Surface(
                        onClick = { displayNameFont = option.key },
                        shape = RoundedCornerShape(999.dp),
                        color = if (selected) studioTheme.softTintColor else studioTheme.bgColor,
                        border = BorderStroke(
                            1.dp,
                            if (selected) studioTheme.primaryColor else studioTheme.softCardBorder
                        ),
                        modifier = Modifier.testTag("display_name_font_${option.key}")
                    ) {
                        Text(
                            text = option.label,
                            style = MaterialTheme.typography.labelLarge.copy(fontFamily = option.fontFamily),
                            color = if (selected) studioTheme.primaryColor else MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp)
                        )
                    }
                }
            }

            Text(
                text = "Display name color",
                style = MaterialTheme.typography.labelMedium,
                color = studioTheme.mutedColor
            )
            SegmentedRow(
                options = listOf(
                    "default" to "Auto Contrast",
                    "solid" to "Solid",
                    "grad" to "Gradient"
                ),
                selectedKey = if (displayNameColorMode == "solid" || displayNameColorMode == "grad") displayNameColorMode else "default",
                onSelect = { mode ->
                    if (mode == "solid") activeNameColorStop = "a"
                    displayNameColorMode = if (mode == "default") "" else mode
                },
                modifier = Modifier.testTag("display_name_color_mode_segmented")
            )

            val nameColA = HslColor(displayNameColorAH.toInt(), displayNameColorAS.toInt(), displayNameColorAL.toInt())
            val nameColB = HslColor(displayNameColorBH.toInt(), displayNameColorBS.toInt(), displayNameColorBL.toInt())

            if (displayNameColorMode == "solid" || displayNameColorMode == "grad") {
                val activeNH = if (activeNameColorStop == "b" && displayNameColorMode == "grad") displayNameColorBH else displayNameColorAH
                val activeNS = if (activeNameColorStop == "b" && displayNameColorMode == "grad") displayNameColorBS else displayNameColorAS
                val activeNL = if (activeNameColorStop == "b" && displayNameColorMode == "grad") displayNameColorBL else displayNameColorAL

                HslColorWheel(
                    hue = activeNH.toInt(),
                    saturation = activeNS.toInt(),
                    lightness = activeNL.toInt(),
                    wheelSize = 160.dp,
                    onHueSatChange = { h, s ->
                        if (activeNameColorStop == "b" && displayNameColorMode == "grad") {
                            displayNameColorBH = h.toLong()
                            displayNameColorBS = s.toLong()
                        } else {
                            displayNameColorAH = h.toLong()
                            displayNameColorAS = s.toLong()
                        }
                    },
                    modifier = Modifier.align(Alignment.CenterHorizontally)
                )

                if (displayNameColorMode == "grad") {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(16.dp, Alignment.CenterHorizontally)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(38.dp)
                                .scale(if (activeNameColorStop == "a") 1.15f else 1f)
                                .clip(CircleShape)
                                .background(nameColA.toComposeColor())
                                .border(
                                    width = 2.dp,
                                    color = if (activeNameColorStop == "a") MaterialTheme.colorScheme.onSurface else studioTheme.borderColor,
                                    shape = CircleShape
                                )
                                .clickable { activeNameColorStop = "a" }
                        )
                        Box(
                            modifier = Modifier
                                .size(38.dp)
                                .scale(if (activeNameColorStop == "b") 1.15f else 1f)
                                .clip(CircleShape)
                                .background(nameColB.toComposeColor())
                                .border(
                                    width = 2.dp,
                                    color = if (activeNameColorStop == "b") MaterialTheme.colorScheme.onSurface else studioTheme.borderColor,
                                    shape = CircleShape
                                )
                                .clickable { activeNameColorStop = "b" }
                        )
                    }
                }

                Slider(
                    value = activeNL.toFloat(),
                    onValueChange = { lVal ->
                        val clamped = lVal.roundToInt().coerceIn(0, 100).toLong()
                        if (activeNameColorStop == "b" && displayNameColorMode == "grad") {
                            displayNameColorBL = clamped
                        } else {
                            displayNameColorAL = clamped
                        }
                    },
                    valueRange = 0f..100f,
                    colors = SliderDefaults.colors(
                        thumbColor = nameColA.toComposeColor(),
                        activeTrackColor = nameColA.toComposeColor()
                    )
                )

                HexColorInputRow(
                    hue = activeNH.toInt(),
                    saturation = activeNS.toInt(),
                    lightness = activeNL.toInt(),
                    minLightness = 0,
                    maxLightness = 100,
                    label = if (displayNameColorMode == "grad") {
                        "Name hex (${if (activeNameColorStop == "b") "Stop B" else "Stop A"})"
                    } else {
                        "Name hex"
                    },
                    testTagName = "display_name_hex_input",
                    onColorParsed = { h, s, l ->
                        if (activeNameColorStop == "b" && displayNameColorMode == "grad") {
                            displayNameColorBH = h.toLong()
                            displayNameColorBS = s.toLong()
                            displayNameColorBL = l.toLong()
                        } else {
                            displayNameColorAH = h.toLong()
                            displayNameColorAS = s.toLong()
                            displayNameColorAL = l.toLong()
                        }
                    }
                )
            }

            Surface(
                shape = RoundedCornerShape(16.dp),
                color = studioTheme.bgColor,
                border = BorderStroke(1.dp, studioTheme.softCardBorder),
                modifier = Modifier.fillMaxWidth()
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp, vertical = 10.dp),
                    contentAlignment = Alignment.CenterStart
                ) {
                    StyledDisplayNameText(
                        displayName = displayName.ifBlank { username.ifBlank { "Artist Name" } },
                        fontKey = displayNameFont,
                        colorMode = displayNameColorMode,
                        colorA = nameColA,
                        colorB = nameColB,
                        style = MaterialTheme.typography.titleLarge
                    )
                }
            }

            OutlinedTextField(
                value = username,
                onValueChange = {
                    if (it.length <= 20) {
                        username = it
                        errorMsg = null
                    }
                },
                label = { Text("Username") },
                prefix = { Text("@") },
                singleLine = true,
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("profile_username_input")
            )

            OutlinedTextField(
                value = location,
                onValueChange = { if (it.length <= 80) location = it },
                label = { Text("Location") },
                placeholder = { Text("City, Country") },
                singleLine = true,
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("profile_location_input")
            )

            OutlinedTextField(
                value = bio,
                onValueChange = { if (it.length <= 300) bio = it },
                label = { Text("Bio (${bio.length}/300)") },
                placeholder = { Text("Tell collaborators about your sound and influences") },
                minLines = 3,
                maxLines = 5,
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("profile_bio_input")
            )

            Text(
                text = "Role(s)",
                style = MaterialTheme.typography.labelMedium,
                color = studioTheme.mutedColor
            )
            GenreTagEditor(
                genreCsv = roles,
                suggestions = PresetRoles,
                onGenreChange = { roles = it.take(200) },
                placeholderEmpty = "Songwriter, Producer, Vocalist…",
                placeholderMore = "Add another role",
                addContentDescription = "Add role"
            )

            // Extra features section
            Text(
                text = "Studio availability",
                style = MaterialTheme.typography.labelMedium,
                color = studioTheme.mutedColor
            )
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                AvailabilityStatus.entries.forEach { st ->
                    val selected = st.key == availabilityKey
                    Surface(
                        onClick = { availabilityKey = st.key },
                        shape = RoundedCornerShape(999.dp),
                        color = if (selected) st.color.copy(alpha = 0.14f) else studioTheme.bgColor,
                        border = BorderStroke(
                            1.dp,
                            if (selected) st.color else studioTheme.borderColor
                        )
                    ) {
                        Row(
                            modifier = Modifier.padding(start = 6.dp, end = 12.dp, top = 5.dp, bottom = 5.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            StatusIconWell(
                                icon = st.icon,
                                color = st.color,
                                size = 18.dp,
                                filled = selected
                            )
                            Text(
                                text = st.label,
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal
                            )
                        }
                    }
                }
            }

            OutlinedTextField(
                value = dawSetup,
                onValueChange = { if (it.length <= 100) dawSetup = it },
                label = { Text("DAW & Studio Gear (optional)") },
                placeholder = { Text("e.g. Ableton Live 12 · Fender Strat · SM7B") },
                singleLine = true,
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier.fillMaxWidth()
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedTextField(
                    value = socialHandle,
                    onValueChange = { if (it.length <= 80) socialHandle = it },
                    label = { Text("Social handle") },
                    placeholder = { Text("@artist") },
                    singleLine = true,
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier.weight(1f)
                )
                OutlinedTextField(
                    value = websiteUrl,
                    onValueChange = { if (it.length <= 160) websiteUrl = it },
                    label = { Text("Website / Link") },
                    placeholder = { Text("https://...") },
                    singleLine = true,
                    shape = RoundedCornerShape(16.dp),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri),
                    modifier = Modifier.weight(1f)
                )
            }

            Surface(
                onClick = { showEmailOnProfile = !showEmailOnProfile },
                shape = RoundedCornerShape(16.dp),
                color = studioTheme.bgColor,
                border = BorderStroke(1.dp, studioTheme.softCardBorder),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .padding(end = 12.dp)
                    ) {
                        Text(
                            text = "Hide email on public profile",
                            style = MaterialTheme.typography.bodyLarge,
                            fontWeight = FontWeight.Medium
                        )
                        Text(
                            text = if (showEmailOnProfile) {
                                "Your account email is shown on your public profile and Press Kit."
                            } else {
                                "Your email stays hidden from your public profile and Press Kit."
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = studioTheme.mutedColor
                        )
                    }
                    Switch(
                        checked = !showEmailOnProfile,
                        onCheckedChange = { hideEmail -> showEmailOnProfile = !hideEmail },
                        colors = SwitchDefaults.colors(
                            checkedThumbColor = studioTheme.onAccent,
                            checkedTrackColor = studioTheme.primaryColor
                        ),
                        modifier = Modifier.testTag("hide_email_toggle")
                    )
                }
            }

            if (tracks.isNotEmpty()) {
                Text(
                    text = "Pinned Spotlight Track",
                    style = MaterialTheme.typography.labelMedium,
                    color = studioTheme.mutedColor
                )
                val pinnedTrack = tracks.firstOrNull { it.id == pinnedTrackId }
                Box {
                    Surface(
                        onClick = { showTrackMenu = true },
                        shape = RoundedCornerShape(999.dp),
                        color = studioTheme.bgColor,
                        border = BorderStroke(1.dp, studioTheme.borderColor),
                        modifier = Modifier
                            .fillMaxWidth()
                            .minimumInteractiveComponentSize()
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 14.dp, vertical = 12.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = pinnedTrack?.name ?: "None selected",
                                style = MaterialTheme.typography.bodyLarge,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f)
                            )
                            Icon(Icons.Rounded.ArrowDropDown, contentDescription = "Pick pinned track")
                        }
                    }
                    DropdownMenu(
                        expanded = showTrackMenu,
                        onDismissRequest = { showTrackMenu = false }
                    ) {
                        DropdownMenuItem(
                            text = { Text("None") },
                            trailingIcon = {
                                if (pinnedTrackId.isBlank()) Icon(Icons.Rounded.Check, contentDescription = null)
                            },
                            onClick = {
                                pinnedTrackId = ""
                                showTrackMenu = false
                            }
                        )
                        tracks.forEach { t ->
                            DropdownMenuItem(
                                text = { Text(t.name) },
                                trailingIcon = {
                                    if (t.id == pinnedTrackId) Icon(Icons.Rounded.Check, contentDescription = null)
                                },
                                onClick = {
                                    pinnedTrackId = t.id
                                    showTrackMenu = false
                                }
                            )
                        }
                    }
                }
            }

            if (folders.isNotEmpty()) {
                Text(
                    text = "Pinned Spotlight Folder",
                    style = MaterialTheme.typography.labelMedium,
                    color = studioTheme.mutedColor
                )
                val pinnedFolder = folders.firstOrNull { it.id == pinnedFolderId }
                Box {
                    Surface(
                        onClick = { showFolderMenu = true },
                        shape = RoundedCornerShape(999.dp),
                        color = studioTheme.bgColor,
                        border = BorderStroke(1.dp, studioTheme.borderColor),
                        modifier = Modifier
                            .fillMaxWidth()
                            .minimumInteractiveComponentSize()
                            .testTag("pinned_folder_picker")
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 14.dp, vertical = 12.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = pinnedFolder?.name ?: "None selected",
                                style = MaterialTheme.typography.bodyLarge,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f)
                            )
                            Icon(Icons.Rounded.ArrowDropDown, contentDescription = "Pick pinned folder")
                        }
                    }
                    DropdownMenu(
                        expanded = showFolderMenu,
                        onDismissRequest = { showFolderMenu = false }
                    ) {
                        DropdownMenuItem(
                            text = { Text("None") },
                            trailingIcon = {
                                if (pinnedFolderId.isBlank()) Icon(Icons.Rounded.Check, contentDescription = null)
                            },
                            onClick = {
                                pinnedFolderId = ""
                                showFolderMenu = false
                            }
                        )
                        folders.forEach { folder ->
                            DropdownMenuItem(
                                text = { Text(folder.name) },
                                trailingIcon = {
                                    if (folder.id == pinnedFolderId) Icon(Icons.Rounded.Check, contentDescription = null)
                                },
                                onClick = {
                                    pinnedFolderId = folder.id
                                    showFolderMenu = false
                                }
                            )
                        }
                    }
                }
            }

            errorMsg?.let { err ->
                Text(
                    text = err,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.error
                )
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 4.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedButton(
                    onClick = onDismiss,
                    shape = RoundedCornerShape(999.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Text(stringResource(R.string.cancel))
                }
                AccentFilledButton(
                    enabled = !saveBusy && !mediaBusy,
                    onClick = {
                        val validationError = ProfileValidation.validateUsername(username)
                            ?: ProfileValidation.validateDisplayName(displayName)
                        if (validationError != null) {
                            errorMsg = validationError
                            return@AccentFilledButton
                        }
                        saveBusy = true
                        viewModel.saveProfile(
                            username = username,
                            displayName = displayName,
                            bio = bio,
                            roles = roles,
                            location = location,
                            avatarFileName = avatarFileName,
                            bannerMode = bannerMode,
                            bannerFileName = bannerFileName,
                            bannerAH = bannerAH,
                            bannerAS = bannerAS,
                            bannerAL = bannerAL,
                            bannerBH = bannerBH,
                            bannerBS = bannerBS,
                            bannerBL = bannerBL,
                            availabilityStatus = availabilityKey,
                            dawSetup = dawSetup,
                            socialHandle = socialHandle,
                            websiteUrl = websiteUrl,
                            pinnedTrackId = pinnedTrackId,
                            pinnedFolderId = pinnedFolderId,
                            showEmailOnProfile = showEmailOnProfile,
                            profileUiTheme = profileUiTheme,
                            profileThemeMode = profileThemeMode,
                            profileThemeAH = profileThemeAH,
                            profileThemeAS = profileThemeAS,
                            profileThemeAL = profileThemeAL,
                            profileThemeBH = profileThemeBH,
                            profileThemeBS = profileThemeBS,
                            profileThemeBL = profileThemeBL,
                            profileThemeAngleDeg = profileThemeAngleDeg,
                            displayNameFont = displayNameFont,
                            displayNameColorMode = displayNameColorMode,
                            displayNameColorAH = displayNameColorAH,
                            displayNameColorAS = displayNameColorAS,
                            displayNameColorAL = displayNameColorAL,
                            displayNameColorBH = displayNameColorBH,
                            displayNameColorBS = displayNameColorBS,
                            displayNameColorBL = displayNameColorBL
                        ) { ok, err ->
                            saveBusy = false
                            if (ok) onDismiss() else errorMsg = err
                        }
                    },
                    modifier = Modifier
                        .weight(1f)
                        .testTag("save_profile_button")
                ) {
                    Text(if (saveBusy) "Saving…" else stringResource(R.string.save))
                }
            }
        }
    }
}

@Composable
fun CustomStatusBadge(
    statusText: String,
    emoji: String = "",
    expiresAtMs: Long = 0L,
    onClick: (() -> Unit)? = null,
    onClear: (() -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    val studioTheme = LocalStudioTheme.current
    val trimmedEmoji = emoji.trim()
    Surface(
        onClick = onClick ?: {},
        enabled = onClick != null,
        shape = RoundedCornerShape(16.dp),
        color = studioTheme.softTintColor,
        border = BorderStroke(1.dp, studioTheme.primaryColor.copy(alpha = 0.28f)),
        modifier = modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 9.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            if (trimmedEmoji.isNotEmpty()) {
                Text(
                    text = trimmedEmoji,
                    style = MaterialTheme.typography.titleMedium,
                    modifier = Modifier.testTag("custom_status_emoji_left")
                )
            } else {
                AccentGradientIcon(
                    imageVector = Icons.Rounded.ChatBubbleOutline,
                    contentDescription = null,
                    modifier = Modifier.size(16.dp)
                )
            }
            Text(
                text = statusText,
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.Medium,
                color = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.weight(1f)
            )
            if (onClear != null) {
                IconButton(
                    onClick = onClear,
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .testTag("clear_custom_status_button")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Close,
                        contentDescription = "Clear status",
                        tint = studioTheme.mutedColor,
                        modifier = Modifier.size(16.dp)
                    )
                }
            } else if (onClick != null) {
                Icon(
                    imageVector = Icons.Rounded.Edit,
                    contentDescription = "Edit status",
                    tint = studioTheme.primaryColor,
                    modifier = Modifier.size(16.dp)
                )
            }
        }
    }
}

private val QuickStatusEmojis = listOf("🎵", "🎧", "🎤", "🎹", "🔥", "✨", "🌙", "⚡", "💭", "☕", "🚀", "🎸")

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun CustomStatusDialog(
    initialText: String,
    initialEmoji: String = "",
    initialExpiresAtMs: Long,
    onSave: (text: String, emoji: String, expiresAtMs: Long) -> Unit,
    onClear: () -> Unit,
    onDismiss: () -> Unit
) {
    val studioTheme = LocalStudioTheme.current
    val imeGuard = rememberWindowImeGuard()
    var statusText by remember { mutableStateOf(initialText) }
    var statusEmoji by remember { mutableStateOf(initialEmoji) }
    var unit by remember {
        mutableStateOf(
            when {
                (initialText.isNotBlank() || initialEmoji.isNotBlank()) && initialExpiresAtMs == 0L -> StatusDurationUnit.PERMANENT
                else -> StatusDurationUnit.HOURS
            }
        )
    }
    var amountInput by remember {
        mutableStateOf(
            if ((initialText.isNotBlank() || initialEmoji.isNotBlank()) && initialExpiresAtMs > System.currentTimeMillis()) {
                val hrs = ((initialExpiresAtMs - System.currentTimeMillis()) / 3_600_000L).coerceAtLeast(1L)
                hrs.toString()
            } else {
                "24"
            }
        )
    }
    var unitMenuOpen by remember { mutableStateOf(false) }

    val parsedAmount = amountInput.toLongOrNull() ?: 0L
    val isValid = (statusText.trim().isNotEmpty() || statusEmoji.trim().isNotEmpty()) &&
        (unit == StatusDurationUnit.PERMANENT || parsedAmount > 0L)
    val currentRemaining = remember(initialText, initialEmoji, initialExpiresAtMs) {
        if (initialText.isBlank() && initialEmoji.isBlank()) null
        else if (initialExpiresAtMs <= 0L) "Permanent"
        else if (initialExpiresAtMs > System.currentTimeMillis()) formatRemainingStatusTime(initialExpiresAtMs)
        else null
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(dismissOnBackPress = !imeGuard.shouldBlockBackDismiss),
        shape = RoundedCornerShape(26.dp),
        containerColor = studioTheme.cardColor,
        title = {
            WindowImeGuardEffect(imeGuard)
            Text("Custom Status", style = MaterialTheme.typography.titleLarge)
        },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(
                    text = "Share what you're working on right now and how long to display it.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = studioTheme.mutedColor
                )
                if (currentRemaining != null) {
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = studioTheme.softTintColor,
                        border = BorderStroke(1.dp, studioTheme.primaryColor.copy(alpha = 0.28f)),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Schedule,
                                contentDescription = null,
                                tint = studioTheme.primaryColor,
                                modifier = Modifier.size(14.dp)
                            )
                            Text(
                                text = "Current timer: $currentRemaining",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                        }
                    }
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.Top
                ) {
                    OutlinedTextField(
                        value = statusEmoji,
                        onValueChange = { raw ->
                            val clean = raw.trim()
                            statusEmoji = clean.take(4)
                        },
                        label = { Text("Emoji") },
                        placeholder = { Text("🎵") },
                        singleLine = true,
                        shape = RoundedCornerShape(16.dp),
                        modifier = Modifier
                            .width(78.dp)
                            .testTag("custom_status_emoji_input")
                    )
                    OutlinedTextField(
                        value = statusText,
                        onValueChange = { if (it.length <= 120) statusText = it },
                        label = { Text("Status (${statusText.length}/120)") },
                        placeholder = { Text("Writing verse 2, looking for a hook singer…") },
                        minLines = 2,
                        maxLines = 4,
                        shape = RoundedCornerShape(16.dp),
                        modifier = Modifier
                            .weight(1f)
                            .testTag("custom_status_input")
                    )
                }

                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    QuickStatusEmojis.forEach { presetEmoji ->
                        val selected = statusEmoji == presetEmoji
                        Surface(
                            onClick = {
                                statusEmoji = if (selected) "" else presetEmoji
                            },
                            shape = RoundedCornerShape(12.dp),
                            color = if (selected) studioTheme.softTintColor else studioTheme.bgColor,
                            border = BorderStroke(
                                1.dp,
                                if (selected) studioTheme.primaryColor else studioTheme.softCardBorder
                            )
                        ) {
                            Text(
                                text = presetEmoji,
                                style = MaterialTheme.typography.bodyLarge,
                                modifier = Modifier.padding(horizontal = 9.dp, vertical = 5.dp)
                            )
                        }
                    }
                }

                Text(
                    text = "Duration",
                    style = MaterialTheme.typography.labelMedium,
                    color = studioTheme.mutedColor
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    if (unit != StatusDurationUnit.PERMANENT) {
                        OutlinedTextField(
                            value = amountInput,
                            onValueChange = { raw ->
                                val digits = raw.filter { it.isDigit() }.take(4)
                                amountInput = digits
                            },
                            label = { Text("Time") },
                            singleLine = true,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            shape = RoundedCornerShape(16.dp),
                            modifier = Modifier
                                .weight(0.9f)
                                .testTag("custom_status_amount_input")
                        )
                    }
                    Box(modifier = Modifier.weight(1.3f)) {
                        Surface(
                            onClick = { unitMenuOpen = true },
                            shape = RoundedCornerShape(16.dp),
                            color = studioTheme.bgColor,
                            border = BorderStroke(1.dp, studioTheme.borderColor),
                            modifier = Modifier
                                .fillMaxWidth()
                                .minimumInteractiveComponentSize()
                                .testTag("custom_status_unit_picker")
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 14.dp, vertical = 14.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                val label = if (unit == StatusDurationUnit.PERMANENT) {
                                    unit.pluralLabel
                                } else if (parsedAmount == 1L) {
                                    unit.singularLabel
                                } else {
                                    unit.pluralLabel
                                }
                                Text(
                                    text = label,
                                    style = MaterialTheme.typography.bodyLarge,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Icon(Icons.Rounded.ArrowDropDown, contentDescription = "Pick duration unit")
                            }
                        }
                        DropdownMenu(
                            expanded = unitMenuOpen,
                            onDismissRequest = { unitMenuOpen = false }
                        ) {
                            StatusDurationUnit.entries.forEach { option ->
                                DropdownMenuItem(
                                    text = { Text(option.pluralLabel) },
                                    trailingIcon = {
                                        if (option == unit) Icon(Icons.Rounded.Check, contentDescription = null)
                                    },
                                    onClick = {
                                        unit = option
                                        unitMenuOpen = false
                                    }
                                )
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            AccentFilledButton(
                enabled = isValid,
                onClick = {
                    val expiry = unit.computeExpiresAtMs(parsedAmount)
                    onSave(statusText.trim(), statusEmoji.trim(), expiry)
                },
                modifier = Modifier.testTag("save_custom_status_button")
            ) {
                Text("Save Status")
            }
        },
        dismissButton = {
            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                if (initialText.isNotBlank() || initialEmoji.isNotBlank()) {
                    TextButton(
                        onClick = onClear,
                        colors = ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.error)
                    ) {
                        Text("Clear")
                    }
                }
                TextButton(onClick = onDismiss) {
                    Text(stringResource(R.string.cancel))
                }
            }
        }
    )
}
