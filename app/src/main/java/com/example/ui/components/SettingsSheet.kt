package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.SwitchAccount
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.ModalBottomSheetProperties
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.DialogProperties
import com.example.R
import com.example.data.local.SavedAccountSession
import com.example.data.model.AvailabilityStatus
import com.example.data.model.UserBlockItem
import com.example.data.model.UserSettings
import com.example.ui.theme.LocalStudioTheme
import java.io.File
import kotlin.math.roundToInt

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsSheet(
    settings: UserSettings,
    avatarFile: File?,
    accounts: List<SavedAccountSession> = emptyList(),
    blockedUsers: List<UserBlockItem> = emptyList(),
    isGuest: Boolean = false,
    resolveAvatarFile: (String) -> File? = { null },
    onSettingsChange: (UserSettings) -> Unit,
    onFlushSettings: () -> Unit = {},
    onOpenProfile: () -> Unit,
    onOpenAccountSwitcher: () -> Unit = {},
    onQuickSwitchAccount: (String) -> Unit = {},
    onUnblockUser: (String) -> Unit = {},
    onSignInFromGuest: () -> Unit = {},
    onSignOut: () -> Unit,
    onDeleteAccount: (String, (Boolean, String?) -> Unit) -> Unit = { _, cb -> cb(false, null) },
    onBuildBackupJson: () -> String?,
    onRestoreBackupJson: (String, (Boolean, String?) -> Unit) -> Unit,
    onDismiss: () -> Unit
) {
    val studioTheme = LocalStudioTheme.current
    val clipboard = LocalClipboardManager.current

    var draft by remember(settings.userId) { mutableStateOf(settings) }
    var activeStop by remember(settings.userId) { mutableStateOf("a") }
    var copiedLabel by remember { mutableStateOf("Copy Backup") }
    var showRestoreDialog by remember { mutableStateOf(false) }
    var showBlockedUsersDialog by remember { mutableStateOf(false) }
    var showDeleteAccountDialog by remember { mutableStateOf(false) }
    var deletePassword by remember { mutableStateOf("") }
    var deletingAccount by remember { mutableStateOf(false) }
    var deleteAccountError by remember { mutableStateOf<String?>(null) }

    DisposableEffect(settings.userId) {
        onDispose {
            onFlushSettings()
        }
    }

    if (showRestoreDialog) {
        RestoreBackupDialog(
            onRestore = { raw, cb ->
                onRestoreBackupJson(raw) { ok, err ->
                    if (ok) {
                        showRestoreDialog = false
                        onDismiss()
                    }
                    cb(ok, err)
                }
            },
            onDismiss = { showRestoreDialog = false }
        )
    }

    if (showBlockedUsersDialog) {
        val blockedImeGuard = rememberWindowImeGuard()
        AlertDialog(
            onDismissRequest = { showBlockedUsersDialog = false },
            properties = DialogProperties(dismissOnBackPress = !blockedImeGuard.shouldBlockBackDismiss),
            shape = RoundedCornerShape(26.dp),
            containerColor = studioTheme.cardColor,
            title = {
                WindowImeGuardEffect(blockedImeGuard)
                Text("Blocked Users (${blockedUsers.size})", style = MaterialTheme.typography.titleLarge)
            },
            text = {
                if (blockedUsers.isEmpty()) {
                    Text(
                        text = "You haven't blocked anyone.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = studioTheme.mutedColor
                    )
                } else {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        blockedUsers.forEach { blk ->
                            Surface(
                                shape = RoundedCornerShape(14.dp),
                                color = studioTheme.bgColor,
                                border = BorderStroke(1.dp, studioTheme.softCardBorder),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 12.dp, vertical = 10.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = blk.effectiveTargetTitle(),
                                            style = MaterialTheme.typography.bodyMedium,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        if (blk.blockedUsername.isNotBlank()) {
                                            Text(
                                                text = "@${blk.blockedUsername}",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = studioTheme.mutedColor
                                            )
                                        }
                                    }
                                    TextButton(
                                        onClick = { onUnblockUser(blk.blockedUid) },
                                        modifier = Modifier.testTag("unblock_user_${blk.blockedUid}")
                                    ) {
                                        Text("Unblock")
                                    }
                                }
                            }
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showBlockedUsersDialog = false }) {
                    Text(stringResource(R.string.done))
                }
            }
        )
    }

    if (showDeleteAccountDialog) {
        val deleteImeGuard = rememberWindowImeGuard()
        AlertDialog(
            onDismissRequest = { if (!deletingAccount) showDeleteAccountDialog = false },
            properties = DialogProperties(dismissOnBackPress = !deleteImeGuard.shouldBlockBackDismiss && !deletingAccount),
            shape = RoundedCornerShape(26.dp),
            containerColor = studioTheme.cardColor,
            title = {
                WindowImeGuardEffect(deleteImeGuard)
                Text("Delete Your Account?", style = MaterialTheme.typography.titleLarge)
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        text = "This permanently deletes your studio folders, tracks, voice memos, profile, and account.",
                        style = MaterialTheme.typography.bodyMedium
                    )
                    OutlinedTextField(
                        value = deletePassword,
                        onValueChange = {
                            if (it.length <= 128) {
                                deletePassword = it
                                deleteAccountError = null
                            }
                        },
                        label = { Text("Enter password to confirm") },
                        singleLine = true,
                        visualTransformation = androidx.compose.ui.text.input.PasswordVisualTransformation(),
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("delete_account_password_input")
                    )
                    deleteAccountError?.let { err ->
                        Text(
                            text = err,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.error
                        )
                    }
                }
            },
            confirmButton = {
                Button(
                    enabled = !deletingAccount && deletePassword.isNotBlank(),
                    shape = RoundedCornerShape(999.dp),
                    onClick = {
                        deletingAccount = true
                        deleteAccountError = null
                        onDeleteAccount(deletePassword) { ok, err ->
                            deletingAccount = false
                            if (ok) {
                                showDeleteAccountDialog = false
                                deletePassword = ""
                                onDismiss()
                            } else {
                                deleteAccountError = err ?: "Could not delete account."
                            }
                        }
                    },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.error,
                        contentColor = MaterialTheme.colorScheme.onError
                    )
                ) {
                    Text(if (deletingAccount) "Deleting…" else "Delete Permanently")
                }
            },
            dismissButton = {
                TextButton(
                    enabled = !deletingAccount,
                    onClick = {
                        deletePassword = ""
                        showDeleteAccountDialog = false
                    }
                ) {
                    Text(stringResource(R.string.cancel))
                }
            }
        )
    }

    val sheetImeGuard = rememberWindowImeGuard()

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        properties = ModalBottomSheetProperties(shouldDismissOnBackPress = !sheetImeGuard.shouldBlockBackDismiss),
        shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
        containerColor = studioTheme.cardColor
    ) {
        WindowImeGuardEffect(sheetImeGuard)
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
                text = stringResource(R.string.settings_title),
                style = MaterialTheme.typography.titleLarge
            )

            // Account & Artist Profile card
            Surface(
                shape = RoundedCornerShape(22.dp),
                color = studioTheme.bgColor,
                border = BorderStroke(1.dp, studioTheme.softCardBorder),
                modifier = Modifier.fillMaxWidth()
            ) {
                if (isGuest) {
                    Column(
                        modifier = Modifier.padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Text(
                            text = "Guest Mode (Local-only)",
                            style = MaterialTheme.typography.titleMedium
                        )
                        Text(
                            text = "Your folders, songs, and memos are saved only on this device. Social features are disabled, and uninstalling the app deletes local data unless you export a backup.",
                            style = MaterialTheme.typography.bodySmall,
                            color = studioTheme.mutedColor
                        )
                        AccentFilledButton(
                            onClick = {
                                onDismiss()
                                onSignInFromGuest()
                            },
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("settings_guest_signin_button")
                        ) {
                            Text("Sign Up / Sign In")
                        }
                    }
                } else {
                    Column(
                        modifier = Modifier.padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            val avail = settings.availability()
                            ArtistAvatar(
                                avatarFile = avatarFile,
                                displayName = settings.effectiveTitle(),
                                size = 48.dp,
                                avatarData = settings.avatarData,
                                statusDotColor = avail.color,
                                statusIcon = avail.icon
                            )
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = settings.effectiveTitle(),
                                    style = MaterialTheme.typography.titleMedium,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                val externalEmail = settings.email
                                    .takeIf { it.isNotBlank() && !it.endsWith("@users.absolutezero.app") }
                                    .orEmpty()
                                val handleLine = buildString {
                                    if (settings.username.isNotBlank()) append("@${settings.username}")
                                    if (externalEmail.isNotBlank()) {
                                        if (isNotEmpty()) append(" · ")
                                        append(externalEmail)
                                    }
                                }.ifBlank { "Email & Password account" }
                                Text(
                                    text = handleLine,
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = studioTheme.mutedColor,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    Icon(
                                        imageVector = avail.icon,
                                        contentDescription = null,
                                        tint = avail.color,
                                        modifier = Modifier.size(14.dp)
                                    )
                                    Text(
                                        text = avail.label,
                                        style = MaterialTheme.typography.labelMedium,
                                        color = avail.color
                                    )
                                }
                            }
                        }

                        val otherAccounts = remember(accounts, settings.userId) {
                            accounts.filter { it.uid != settings.userId }
                        }
                        if (otherAccounts.isNotEmpty()) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                otherAccounts.forEach { acc ->
                                    Surface(
                                        onClick = {
                                            onDismiss()
                                            onQuickSwitchAccount(acc.uid)
                                        },
                                        shape = RoundedCornerShape(999.dp),
                                        color = studioTheme.cardColor,
                                        border = BorderStroke(1.dp, studioTheme.softCardBorder)
                                    ) {
                                        Row(
                                            modifier = Modifier.padding(start = 5.dp, end = 12.dp, top = 4.dp, bottom = 4.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                                        ) {
                                            ArtistAvatar(
                                                avatarFile = resolveAvatarFile(acc.avatarFileName),
                                                displayName = acc.effectiveTitle(),
                                                size = 24.dp,
                                                avatarData = acc.avatarData,
                                                statusDotColor = AvailabilityStatus.fromKey(acc.availabilityKey).color
                                            )
                                            Text(
                                                text = if (acc.username.isNotBlank()) "@${acc.username}" else acc.effectiveTitle(),
                                                style = MaterialTheme.typography.labelMedium,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        }
                                    }
                                }
                            }
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            AccentFilledButton(
                                onClick = {
                                    onDismiss()
                                    onOpenProfile()
                                },
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("open_profile_button")
                            ) {
                                Text(stringResource(R.string.profile_title), maxLines = 1, overflow = TextOverflow.Ellipsis)
                            }
                            OutlinedButton(
                                onClick = {
                                    onDismiss()
                                    onOpenAccountSwitcher()
                                },
                                shape = RoundedCornerShape(999.dp),
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("settings_switch_account_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.SwitchAccount,
                                    contentDescription = null,
                                    modifier = Modifier.size(16.dp)
                                )
                                Text(
                                    text = if (accounts.size > 1) " (${accounts.size})" else " Switch",
                                    maxLines = 1
                                )
                            }
                        }

                        OutlinedButton(
                            onClick = {
                                onDismiss()
                                onSignOut()
                            },
                            shape = RoundedCornerShape(999.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("sign_out_button")
                        ) {
                            Text(stringResource(R.string.sign_out))
                        }
                    }
                }
            }

            // Appearance
            SettingLabel("Appearance")
            SegmentedRow(
                options = listOf("light" to "Light", "dark" to "Dark", "auto" to "System"),
                selectedKey = draft.theme,
                onSelect = { key ->
                    draft = draft.copy(theme = key)
                    onSettingsChange(draft)
                    onFlushSettings()
                }
            )

            // Floating bubbles & shapes
            SettingLabel("Background Shapes")
            SegmentedRow(
                options = listOf("on" to "On", "off" to "Off"),
                selectedKey = if (draft.fxEnabled) "on" else "off",
                onSelect = { key ->
                    draft = draft.copy(fxEnabled = key == "on")
                    onSettingsChange(draft)
                    onFlushSettings()
                }
            )

            if (draft.fxEnabled) {
                val speedNow = draft.clampedFxSpeed()
                val speedLabel = String.format(java.util.Locale.US, "%.2fx", speedNow)
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    SettingLabel("Shape Fall Speed")
                    AccentGradientText(
                        text = speedLabel,
                        style = MaterialTheme.typography.labelLarge
                    )
                }
                Slider(
                    value = speedNow,
                    onValueChange = { raw ->
                        val stepped = ((raw * 20f).roundToInt() / 20f).coerceIn(0.25f, 3.0f)
                        draft = draft.copy(fxSpeed = stepped.toDouble())
                        onSettingsChange(draft)
                    },
                    onValueChangeFinished = { onFlushSettings() },
                    valueRange = 0.25f..3.0f,
                    colors = SliderDefaults.colors(
                        thumbColor = studioTheme.primaryColor,
                        activeTrackColor = studioTheme.primaryColor
                    ),
                    modifier = Modifier.testTag("fx_speed_slider")
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    listOf(
                        0.25f to "0.25x",
                        0.5f to "0.5x",
                        1.0f to "1x",
                        2.0f to "2x"
                    ).forEach { (preset, label) ->
                        val active = kotlin.math.abs(speedNow - preset) < 0.06f
                        Surface(
                            onClick = {
                                draft = draft.copy(fxSpeed = preset.toDouble())
                                onSettingsChange(draft)
                                onFlushSettings()
                            },
                            shape = RoundedCornerShape(999.dp),
                            color = if (active) studioTheme.softTintColor else studioTheme.bgColor,
                            border = BorderStroke(
                                1.dp,
                                if (active) studioTheme.primaryColor else studioTheme.softCardBorder
                            ),
                            modifier = Modifier
                                .weight(1f)
                                .minimumInteractiveComponentSize()
                                .testTag("fx_speed_preset_$label")
                        ) {
                            Box(
                                modifier = Modifier.padding(vertical = 8.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                AccentGradientText(
                                    text = label,
                                    style = MaterialTheme.typography.labelMedium.copy(color = studioTheme.mutedColor),
                                    useAccent = active
                                )
                            }
                        }
                    }
                }
            }

            // Mini album cover badge in Track Studio
            SettingLabel("Studio Mini Album Cover")
            SegmentedRow(
                options = listOf("show" to "Show", "hide" to "Hide"),
                selectedKey = if (draft.hideStudioMiniCover) "hide" else "show",
                onSelect = { key ->
                    draft = draft.copy(hideStudioMiniCover = key == "hide")
                    onSettingsChange(draft)
                    onFlushSettings()
                },
                modifier = Modifier.testTag("settings_mini_cover_segmented")
            )

            // Accent mode
            SettingLabel("Accent Color")
            SegmentedRow(
                options = listOf("solid" to "Solid", "grad" to "Gradient"),
                selectedKey = draft.accentMode,
                onSelect = { key ->
                    if (key == "solid") activeStop = "a"
                    draft = draft.copy(accentMode = key)
                    onSettingsChange(draft)
                    onFlushSettings()
                }
            )

            val selectedHsl = if (activeStop == "b" && draft.accentMode == "grad") {
                draft.accentBColor()
            } else {
                draft.accentAColor()
            }

            HslColorWheel(
                hue = selectedHsl.h,
                saturation = selectedHsl.s,
                lightness = selectedHsl.l,
                onHueSatChange = { h, s ->
                    draft = if (activeStop == "b" && draft.accentMode == "grad") {
                        draft.copy(accentBH = h.toLong(), accentBS = s.toLong())
                    } else {
                        draft.copy(accentAH = h.toLong(), accentAS = s.toLong())
                    }
                    onSettingsChange(draft)
                },
                modifier = Modifier.align(Alignment.CenterHorizontally)
            )

            if (draft.accentMode == "grad") {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(16.dp, Alignment.CenterHorizontally)
                ) {
                    val colorA = draft.accentAColor().toComposeColor()
                    val colorB = draft.accentBColor().toComposeColor()
                    Box(
                        modifier = Modifier
                            .size(40.dp)
                            .scale(if (activeStop == "a") 1.15f else 1f)
                            .clip(CircleShape)
                            .background(colorA)
                            .border(
                                width = 2.dp,
                                color = if (activeStop == "a") MaterialTheme.colorScheme.onSurface else studioTheme.borderColor,
                                shape = CircleShape
                            )
                            .clickable { activeStop = "a" }
                    )
                    Box(
                        modifier = Modifier
                            .size(40.dp)
                            .scale(if (activeStop == "b") 1.15f else 1f)
                            .clip(CircleShape)
                            .background(colorB)
                            .border(
                                width = 2.dp,
                                color = if (activeStop == "b") MaterialTheme.colorScheme.onSurface else studioTheme.borderColor,
                                shape = CircleShape
                            )
                            .clickable { activeStop = "b" }
                    )
                }
            }

            Slider(
                value = selectedHsl.l.toFloat(),
                onValueChange = { lVal ->
                    val clamped = lVal.roundToInt().coerceIn(0, 100).toLong()
                    draft = if (activeStop == "b" && draft.accentMode == "grad") {
                        draft.copy(accentBL = clamped)
                    } else {
                        draft.copy(accentAL = clamped)
                    }
                    onSettingsChange(draft)
                },
                valueRange = 0f..100f,
                colors = SliderDefaults.colors(
                    thumbColor = studioTheme.primaryColor,
                    activeTrackColor = studioTheme.primaryColor
                )
            )

            HexColorInputRow(
                hue = selectedHsl.h,
                saturation = selectedHsl.s,
                lightness = selectedHsl.l,
                minLightness = 0,
                maxLightness = 100,
                label = if (draft.accentMode == "grad") {
                    "Hex Color (${if (activeStop == "b") "Stop B" else "Stop A"})"
                } else {
                    "Hex Color"
                },
                testTagName = "accent_hex_input",
                onColorParsed = { h, s, l ->
                    draft = if (activeStop == "b" && draft.accentMode == "grad") {
                        draft.copy(accentBH = h.toLong(), accentBS = s.toLong(), accentBL = l.toLong())
                    } else {
                        draft.copy(accentAH = h.toLong(), accentAS = s.toLong(), accentAL = l.toLong())
                    }
                    onSettingsChange(draft)
                }
            )

            if (draft.accentMode == "grad") {
                SettingLabel("Gradient Direction (${draft.accentAngleDeg}°)")
                Slider(
                    value = draft.accentAngleDeg.toFloat(),
                    onValueChange = { deg ->
                        val clamped = deg.roundToInt().coerceIn(0, 360).toLong()
                        draft = draft.copy(accentAngleDeg = clamped)
                        onSettingsChange(draft)
                    },
                    onValueChangeFinished = { onFlushSettings() },
                    valueRange = 0f..360f,
                    colors = SliderDefaults.colors(
                        thumbColor = studioTheme.primaryColor,
                        activeTrackColor = studioTheme.primaryColor
                    ),
                    modifier = Modifier.testTag("accent_angle_slider")
                )
            }

            // Preview pill
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(999.dp))
                    .background(studioTheme.accentBrush)
                    .padding(vertical = 12.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = "Preview",
                    style = MaterialTheme.typography.labelLarge,
                    color = studioTheme.onAccent
                )
            }

            // Backup
            SettingLabel("Backup")
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedButton(
                    onClick = {
                        val json = onBuildBackupJson()
                        if (json != null) {
                            clipboard.setText(AnnotatedString(json))
                            copiedLabel = "Copied"
                        }
                    },
                    shape = RoundedCornerShape(999.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Text(copiedLabel)
                }
                OutlinedButton(
                    onClick = { showRestoreDialog = true },
                    shape = RoundedCornerShape(999.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Text(stringResource(R.string.backup_restore))
                }
            }

            if (!isGuest) {
                SettingLabel("Privacy & Safety")
                OutlinedButton(
                    onClick = { showBlockedUsersDialog = true },
                    shape = RoundedCornerShape(999.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("settings_blocked_users_button")
                ) {
                    Text(
                        if (blockedUsers.isEmpty()) "Blocked Users"
                        else "Blocked Users (${blockedUsers.size})"
                    )
                }

                // Danger Zone
                SettingLabel("Account Removal")
                OutlinedButton(
                    onClick = {
                        deleteAccountError = null
                        showDeleteAccountDialog = true
                    },
                    shape = RoundedCornerShape(999.dp),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.error.copy(alpha = 0.55f)),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("delete_account_button")
                ) {
                    Text(
                        text = "Delete Account",
                        color = MaterialTheme.colorScheme.error
                    )
                }
            }

            AccentFilledButton(
                onClick = onDismiss,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 6.dp)
            ) {
                Text(stringResource(R.string.done))
            }
        }
    }
}

@Composable
private fun SettingLabel(text: String) {
    val studioTheme = LocalStudioTheme.current
    Text(
        text = text,
        style = MaterialTheme.typography.bodyMedium,
        color = studioTheme.mutedColor
    )
}

@Composable
private fun RestoreBackupDialog(
    onRestore: (String, (Boolean, String?) -> Unit) -> Unit,
    onDismiss: () -> Unit
) {
    val studioTheme = LocalStudioTheme.current
    var rawJson by remember { mutableStateOf("") }
    var errorMsg by remember { mutableStateOf<String?>(null) }
    var busy by remember { mutableStateOf(false) }

    val imeGuard = rememberWindowImeGuard()

    AlertDialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(dismissOnBackPress = !imeGuard.shouldBlockBackDismiss),
        shape = RoundedCornerShape(26.dp),
        containerColor = studioTheme.cardColor,
        title = {
            WindowImeGuardEffect(imeGuard)
            Text("Restore Backup", style = MaterialTheme.typography.titleLarge)
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = "Paste a backup below. This replaces everything currently in your studio.",
                    style = MaterialTheme.typography.bodyMedium
                )
                OutlinedTextField(
                    value = rawJson,
                    onValueChange = {
                        rawJson = it
                        errorMsg = null
                    },
                    placeholder = { Text("Paste backup JSON here") },
                    minLines = 4,
                    maxLines = 8,
                    shape = RoundedCornerShape(18.dp),
                    modifier = Modifier.fillMaxWidth()
                )
                errorMsg?.let {
                    Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodyMedium)
                }
            }
        },
        confirmButton = {
            Button(
                enabled = !busy && rawJson.isNotBlank(),
                shape = RoundedCornerShape(999.dp),
                onClick = {
                    busy = true
                    onRestore(rawJson) { ok, err ->
                        busy = false
                        if (!ok) errorMsg = err ?: "That isn’t a valid backup."
                    }
                },
                colors = ButtonDefaults.buttonColors(
                    containerColor = MaterialTheme.colorScheme.error,
                    contentColor = MaterialTheme.colorScheme.onError
                )
            ) {
                Text(if (busy) "Restoring…" else "Replace everything")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.cancel))
            }
        }
    )
}
