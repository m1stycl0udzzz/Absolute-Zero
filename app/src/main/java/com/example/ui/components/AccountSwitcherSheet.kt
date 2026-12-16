package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Logout
import androidx.compose.material.icons.rounded.AlternateEmail
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Email
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.PersonAdd
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.ModalBottomSheetProperties
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.DialogProperties
import com.example.R
import com.example.data.local.SavedAccountSession
import com.example.data.model.AvailabilityStatus
import com.example.ui.theme.LocalStudioTheme
import kotlinx.coroutines.launch
import java.io.File

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AccountSwitcherSheet(
    accounts: List<SavedAccountSession>,
    activeUid: String?,
    resolveAvatarFile: (String) -> File?,
    onSwitchAccount: (String) -> Unit,
    onSignInAccount: suspend (usernameOrEmail: String, password: String) -> Result<String>,
    onCreateAccount: suspend (email: String, username: String, displayName: String, password: String, confirmPassword: String) -> Result<String>,
    onSignOutAccount: (String) -> Unit,
    onSignOutAll: () -> Unit,
    onDismiss: () -> Unit
) {
    val studioTheme = LocalStudioTheme.current
    var showAddDialog by remember { mutableStateOf(false) }

    if (showAddDialog) {
        AddAccountAuthDialog(
            onSignInAccount = onSignInAccount,
            onCreateAccount = onCreateAccount,
            onAdded = {
                showAddDialog = false
                onDismiss()
            },
            onDismiss = { showAddDialog = false }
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
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
                .padding(bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(
                        text = stringResource(R.string.accounts_title),
                        style = MaterialTheme.typography.titleLarge
                    )
                    Text(
                        text = "${accounts.size} logged in · Tap an account to switch",
                        style = MaterialTheme.typography.bodyMedium,
                        color = studioTheme.mutedColor
                    )
                }
                Surface(
                    shape = RoundedCornerShape(999.dp),
                    color = studioTheme.softTintColor,
                    border = BorderStroke(1.dp, studioTheme.primaryColor.copy(alpha = 0.35f))
                ) {
                    AccentGradientText(
                        text = "${accounts.size} active",
                        style = MaterialTheme.typography.labelMedium,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                    )
                }
            }

            accounts.forEach { account ->
                val isCurrent = account.uid == activeUid
                val availabilityColor = AvailabilityStatus.fromKey(account.availabilityKey).color
                Surface(
                    onClick = {
                        if (!isCurrent) {
                            onSwitchAccount(account.uid)
                            onDismiss()
                        }
                    },
                    shape = RoundedCornerShape(22.dp),
                    color = if (isCurrent) studioTheme.softTintColor else studioTheme.bgColor,
                    border = BorderStroke(
                        width = if (isCurrent) 1.5.dp else 1.dp,
                        color = if (isCurrent) studioTheme.primaryColor else studioTheme.softCardBorder
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("account_row_${account.uid}")
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(start = 12.dp, end = 6.dp, top = 10.dp, bottom = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        ArtistAvatar(
                            avatarFile = resolveAvatarFile(account.avatarFileName),
                            displayName = account.effectiveTitle(),
                            size = 46.dp,
                            avatarData = account.avatarData,
                            statusDotColor = availabilityColor,
                            statusIcon = AvailabilityStatus.fromKey(account.availabilityKey).icon
                        )

                        Column(
                            modifier = Modifier.weight(1f),
                            verticalArrangement = Arrangement.spacedBy(2.dp)
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Text(
                                    text = account.effectiveTitle(),
                                    style = MaterialTheme.typography.titleMedium,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f, fill = false)
                                )
                                if (isCurrent) {
                                    Surface(
                                        shape = RoundedCornerShape(999.dp),
                                        color = Color.Transparent
                                    ) {
                                        Row(
                                            modifier = Modifier
                                                .clip(RoundedCornerShape(999.dp))
                                                .background(studioTheme.accentBrush)
                                                .padding(horizontal = 8.dp, vertical = 2.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                                        ) {
                                            Icon(
                                                imageVector = Icons.Rounded.CheckCircle,
                                                contentDescription = null,
                                                tint = studioTheme.onAccent,
                                                modifier = Modifier.size(12.dp)
                                            )
                                            Text(
                                                text = "Active",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = studioTheme.onAccent,
                                                fontWeight = FontWeight.SemiBold
                                            )
                                        }
                                    }
                                }
                            }

                            val externalEmail = account.email
                                .takeIf { it.isNotBlank() && !it.endsWith("@users.absolutezero.app") }
                                .orEmpty()
                            val subLine = if (account.isGuest || account.uid == com.example.data.local.GuestStudioStore.GUEST_UID) {
                                "Local-only Guest"
                            } else {
                                buildString {
                                    if (account.username.isNotBlank()) {
                                        append("@${account.username}")
                                    }
                                    if (externalEmail.isNotBlank()) {
                                        if (isNotEmpty()) append(" · ")
                                        append(externalEmail)
                                    }
                                }.ifBlank { "Email & Password Account" }
                            }

                            Text(
                                text = subLine,
                                style = MaterialTheme.typography.bodyMedium,
                                color = studioTheme.mutedColor,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }

                        IconButton(
                            onClick = { onSignOutAccount(account.uid) },
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .testTag("logout_account_${account.uid}")
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Rounded.Logout,
                                contentDescription = "Sign out ${account.effectiveTitle()}",
                                tint = studioTheme.mutedColor,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                    }
                }
            }

            AccentFilledButton(
                onClick = { showAddDialog = true },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(50.dp)
                    .testTag("add_account_button")
            ) {
                Icon(
                    imageVector = Icons.Rounded.PersonAdd,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = stringResource(R.string.add_account),
                    style = MaterialTheme.typography.labelLarge
                )
            }

            if (accounts.size > 1) {
                Box(
                    modifier = Modifier.fillMaxWidth(),
                    contentAlignment = Alignment.Center
                ) {
                    TextButton(
                        onClick = {
                            onDismiss()
                            onSignOutAll()
                        },
                        modifier = Modifier.testTag("sign_out_all_button")
                    ) {
                        Text(
                            text = stringResource(R.string.sign_out_all),
                            color = MaterialTheme.colorScheme.error
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun AddAccountAuthDialog(
    onSignInAccount: suspend (usernameOrEmail: String, password: String) -> Result<String>,
    onCreateAccount: suspend (email: String, username: String, displayName: String, password: String, confirmPassword: String) -> Result<String>,
    onAdded: () -> Unit,
    onDismiss: () -> Unit
) {
    val studioTheme = LocalStudioTheme.current
    val scope = rememberCoroutineScope()
    var isCreateMode by remember { mutableStateOf(false) }
    var emailInput by remember { mutableStateOf("") }
    var usernameInput by remember { mutableStateOf("") }
    var displayNameInput by remember { mutableStateOf("") }
    var passwordInput by remember { mutableStateOf("") }
    var confirmPasswordInput by remember { mutableStateOf("") }
    var showPassword by remember { mutableStateOf(false) }
    var isBusy by remember { mutableStateOf(false) }
    var errorMessage by remember { mutableStateOf<String?>(null) }

    val imeGuard = rememberWindowImeGuard()

    AlertDialog(
        onDismissRequest = { if (!isBusy) onDismiss() },
        properties = DialogProperties(dismissOnBackPress = !imeGuard.shouldBlockBackDismiss && !isBusy),
        shape = RoundedCornerShape(26.dp),
        containerColor = studioTheme.cardColor,
        title = {
            WindowImeGuardEffect(imeGuard)
            Text(
                text = if (isCreateMode) "Create New Account" else "Sign In Another Account",
                style = MaterialTheme.typography.titleLarge
            )
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Surface(
                    shape = RoundedCornerShape(999.dp),
                    color = studioTheme.bgColor,
                    border = BorderStroke(1.dp, studioTheme.softCardBorder),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(3.dp),
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        listOf(false to "Sign In", true to "Create Account").forEach { (createTab, label) ->
                            val selected = isCreateMode == createTab
                            Surface(
                                onClick = {
                                    if (!isBusy && isCreateMode != createTab) {
                                        isCreateMode = createTab
                                        errorMessage = null
                                    }
                                },
                                shape = RoundedCornerShape(999.dp),
                                color = Color.Transparent,
                                modifier = Modifier.weight(1f)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(999.dp))
                                        .background(if (selected) studioTheme.accentBrush else SolidColor(studioTheme.bgColor))
                                        .padding(vertical = 8.dp),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text(
                                        text = label,
                                        style = MaterialTheme.typography.labelLarge,
                                        color = if (selected) studioTheme.onAccent else studioTheme.mutedColor
                                    )
                                }
                            }
                        }
                    }
                }

                val fieldColors = OutlinedTextFieldDefaults.colors(
                    focusedContainerColor = studioTheme.bgColor,
                    unfocusedContainerColor = studioTheme.bgColor,
                    focusedBorderColor = studioTheme.primaryColor,
                    unfocusedBorderColor = studioTheme.borderColor
                )

                if (isCreateMode) {
                    OutlinedTextField(
                        value = emailInput,
                        onValueChange = {
                            if (it.length <= 120) {
                                emailInput = it
                                errorMessage = null
                            }
                        },
                        label = { Text("Email") },
                        placeholder = { Text("you@example.com") },
                        leadingIcon = { Icon(Icons.Rounded.Email, contentDescription = null) },
                        singleLine = true,
                        shape = RoundedCornerShape(14.dp),
                        keyboardOptions = KeyboardOptions(
                            keyboardType = KeyboardType.Email,
                            imeAction = ImeAction.Next
                        ),
                        colors = fieldColors,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("dialog_auth_email_input")
                    )

                    OutlinedTextField(
                        value = usernameInput,
                        onValueChange = {
                            if (it.length <= 20) {
                                usernameInput = it
                                errorMessage = null
                            }
                        },
                        label = { Text("Username") },
                        prefix = { Text("@") },
                        leadingIcon = { Icon(Icons.Rounded.AlternateEmail, contentDescription = null) },
                        singleLine = true,
                        shape = RoundedCornerShape(14.dp),
                        keyboardOptions = KeyboardOptions(
                            keyboardType = KeyboardType.Ascii,
                            imeAction = ImeAction.Next
                        ),
                        colors = fieldColors,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("dialog_auth_username_input")
                    )

                    OutlinedTextField(
                        value = displayNameInput,
                        onValueChange = {
                            if (it.length <= 40) {
                                displayNameInput = it
                                errorMessage = null
                            }
                        },
                        label = { Text("Display Name") },
                        placeholder = { Text("Artist or producer name") },
                        leadingIcon = { Icon(Icons.Rounded.Person, contentDescription = null) },
                        singleLine = true,
                        shape = RoundedCornerShape(14.dp),
                        keyboardOptions = KeyboardOptions(
                            capitalization = KeyboardCapitalization.Words,
                            imeAction = ImeAction.Next
                        ),
                        colors = fieldColors,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("dialog_auth_display_name_input")
                    )
                } else {
                    OutlinedTextField(
                        value = usernameInput,
                        onValueChange = {
                            if (it.length <= 120) {
                                usernameInput = it
                                errorMessage = null
                            }
                        },
                        label = { Text("Email or Username") },
                        placeholder = { Text("you@example.com or @username") },
                        leadingIcon = { Icon(Icons.Rounded.Person, contentDescription = null) },
                        singleLine = true,
                        shape = RoundedCornerShape(14.dp),
                        keyboardOptions = KeyboardOptions(
                            keyboardType = KeyboardType.Email,
                            imeAction = ImeAction.Next
                        ),
                        colors = fieldColors,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("dialog_auth_username_input")
                    )
                }

                OutlinedTextField(
                    value = passwordInput,
                    onValueChange = {
                        if (it.length <= 128) {
                            passwordInput = it
                            errorMessage = null
                        }
                    },
                    label = { Text("Password") },
                    leadingIcon = { Icon(Icons.Rounded.Lock, contentDescription = null) },
                    trailingIcon = {
                        IconButton(onClick = { showPassword = !showPassword }) {
                            Icon(
                                imageVector = if (showPassword) Icons.Rounded.VisibilityOff else Icons.Rounded.Visibility,
                                contentDescription = if (showPassword) "Hide password" else "Show password"
                            )
                        }
                    },
                    visualTransformation = if (showPassword) VisualTransformation.None else PasswordVisualTransformation(),
                    singleLine = true,
                    shape = RoundedCornerShape(14.dp),
                    keyboardOptions = KeyboardOptions(
                        keyboardType = KeyboardType.Password,
                        imeAction = if (isCreateMode) ImeAction.Next else ImeAction.Done
                    ),
                    colors = fieldColors,
                    modifier = Modifier.fillMaxWidth()
                )

                if (isCreateMode) {
                    OutlinedTextField(
                        value = confirmPasswordInput,
                        onValueChange = {
                            if (it.length <= 128) {
                                confirmPasswordInput = it
                                errorMessage = null
                            }
                        },
                        label = { Text("Confirm Password") },
                        leadingIcon = { Icon(Icons.Rounded.Lock, contentDescription = null) },
                        visualTransformation = if (showPassword) VisualTransformation.None else PasswordVisualTransformation(),
                        singleLine = true,
                        shape = RoundedCornerShape(14.dp),
                        keyboardOptions = KeyboardOptions(
                            keyboardType = KeyboardType.Password,
                            imeAction = ImeAction.Done
                        ),
                        colors = fieldColors,
                        modifier = Modifier.fillMaxWidth()
                    )
                }

                errorMessage?.let { err ->
                    Text(
                        text = err,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error
                    )
                }
            }
        },
        confirmButton = {
            AccentFilledButton(
                enabled = !isBusy,
                onClick = {
                    if (isBusy) return@AccentFilledButton
                    errorMessage = null
                    isBusy = true
                    scope.launch {
                        val res = if (isCreateMode) {
                            onCreateAccount(emailInput, usernameInput, displayNameInput, passwordInput, confirmPasswordInput)
                        } else {
                            onSignInAccount(usernameInput, passwordInput)
                        }
                        isBusy = false
                        res.onSuccess {
                            onAdded()
                        }.onFailure { err ->
                            errorMessage = err.localizedMessage ?: "Authentication failed."
                        }
                    }
                }
            ) {
                if (isBusy) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(18.dp),
                        color = studioTheme.onAccent,
                        strokeWidth = 2.dp
                    )
                } else {
                    Text(if (isCreateMode) "Create Account" else "Sign In")
                }
            }
        },
        dismissButton = {
            TextButton(
                enabled = !isBusy,
                onClick = onDismiss
            ) {
                Text(stringResource(R.string.cancel))
            }
        }
    )
}
