package com.example.ui.auth

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AlternateEmail
import androidx.compose.material.icons.rounded.Email
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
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
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.ui.components.AbsoluteZeroWordmark
import com.example.ui.components.AccentFilledButton
import com.example.ui.components.FxCanvas
import com.example.ui.components.ImeClosingBackHandler
import com.example.ui.theme.LocalStudioTheme
import kotlinx.coroutines.launch

@Composable
fun AuthScreen(
    onSignIn: suspend (usernameOrEmail: String, password: String) -> Result<String>,
    onCreateAccount: suspend (email: String, username: String, displayName: String, password: String, confirmPassword: String) -> Result<String>,
    onContinueAsGuest: suspend () -> Result<String> = { Result.success("") }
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
    var showGuestConfirm by remember { mutableStateOf(false) }

    if (showGuestConfirm) {
        val imeGuard = com.example.ui.components.rememberWindowImeGuard()
        androidx.compose.material3.AlertDialog(
            onDismissRequest = { if (!isBusy) showGuestConfirm = false },
            properties = androidx.compose.ui.window.DialogProperties(
                dismissOnBackPress = !imeGuard.shouldBlockBackDismiss && !isBusy
            ),
            shape = RoundedCornerShape(26.dp),
            containerColor = studioTheme.cardColor,
            title = {
                com.example.ui.components.WindowImeGuardEffect(imeGuard)
                Text("Continue as Guest?", style = MaterialTheme.typography.titleLarge)
            },
            text = {
                Text(
                    text = "Guest Mode stores your folders, tracks, lyrics, and voice memos on this device only. Messaging, adding friends, and collaborating are disabled. Uninstalling or clearing app data will delete your local projects unless you export a backup first.",
                    style = MaterialTheme.typography.bodyMedium
                )
            },
            confirmButton = {
                AccentFilledButton(
                    enabled = !isBusy,
                    onClick = {
                        if (isBusy) return@AccentFilledButton
                        showGuestConfirm = false
                        errorMessage = null
                        isBusy = true
                        scope.launch {
                            val res = onContinueAsGuest()
                            isBusy = false
                            res.onFailure { err ->
                                errorMessage = err.localizedMessage ?: "Could not start guest mode."
                            }
                        }
                    },
                    modifier = Modifier.testTag("auth_guest_confirm_button")
                ) {
                    Text("Continue as Guest")
                }
            },
            dismissButton = {
                androidx.compose.material3.TextButton(
                    enabled = !isBusy,
                    onClick = { showGuestConfirm = false }
                ) {
                    Text(stringResource(R.string.cancel))
                }
            }
        )
    }

    ImeClosingBackHandler()

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
    ) {
        FxCanvas(modifier = Modifier.fillMaxSize())

        Column(
            modifier = Modifier
                .fillMaxSize()
                .windowInsetsPadding(WindowInsets.safeDrawing)
                .imePadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 24.dp, vertical = 24.dp)
                .widthIn(max = 500.dp)
                .align(Alignment.Center),
            verticalArrangement = Arrangement.Center,
            horizontalAlignment = Alignment.Start
        ) {
            AbsoluteZeroWordmark(showKelvinBadge = true)
            Spacer(modifier = Modifier.height(10.dp))
            Text(
                text = stringResource(R.string.auth_subtitle),
                style = MaterialTheme.typography.bodyLarge,
                color = studioTheme.mutedColor
            )
            Spacer(modifier = Modifier.height(20.dp))

            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(28.dp),
                colors = CardDefaults.cardColors(containerColor = studioTheme.cardColor),
                border = BorderStroke(1.dp, studioTheme.softCardBorder)
            ) {
                Column(
                    modifier = Modifier.padding(22.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    // Mode switcher: Sign In vs Create Account
                    Surface(
                        shape = RoundedCornerShape(999.dp),
                        color = studioTheme.bgColor,
                        border = BorderStroke(1.dp, studioTheme.softCardBorder),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(4.dp),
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
                                    color = if (selected) Color.Transparent else studioTheme.bgColor,
                                    modifier = Modifier
                                        .weight(1f)
                                        .clip(RoundedCornerShape(999.dp))
                                        .testTag(if (createTab) "auth_mode_create" else "auth_mode_signin")
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .then(
                                                if (selected) Modifier.background(studioTheme.accentBrush)
                                                else Modifier
                                            )
                                            .padding(vertical = 10.dp),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Text(
                                            text = label,
                                            style = MaterialTheme.typography.labelLarge.copy(
                                                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium
                                            ),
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
                            supportingText = { Text("Type your email address") },
                            leadingIcon = {
                                Icon(imageVector = Icons.Rounded.Email, contentDescription = null)
                            },
                            singleLine = true,
                            shape = RoundedCornerShape(16.dp),
                            keyboardOptions = KeyboardOptions(
                                keyboardType = KeyboardType.Email,
                                imeAction = ImeAction.Next
                            ),
                            colors = fieldColors,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("auth_email_input")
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
                            supportingText = { Text("3–20 lowercase letters, numbers, or _") },
                            leadingIcon = {
                                Icon(imageVector = Icons.Rounded.AlternateEmail, contentDescription = null)
                            },
                            singleLine = true,
                            shape = RoundedCornerShape(16.dp),
                            keyboardOptions = KeyboardOptions(
                                keyboardType = KeyboardType.Ascii,
                                imeAction = ImeAction.Next
                            ),
                            colors = fieldColors,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("auth_username_input")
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
                            leadingIcon = {
                                Icon(imageVector = Icons.Rounded.Person, contentDescription = null)
                            },
                            singleLine = true,
                            shape = RoundedCornerShape(16.dp),
                            keyboardOptions = KeyboardOptions(
                                capitalization = KeyboardCapitalization.Words,
                                imeAction = ImeAction.Next
                            ),
                            colors = fieldColors,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("auth_display_name_input")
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
                            leadingIcon = {
                                Icon(imageVector = Icons.Rounded.Person, contentDescription = null)
                            },
                            singleLine = true,
                            shape = RoundedCornerShape(16.dp),
                            keyboardOptions = KeyboardOptions(
                                keyboardType = KeyboardType.Email,
                                imeAction = ImeAction.Next
                            ),
                            colors = fieldColors,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("auth_username_input")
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
                        supportingText = if (isCreateMode) {
                            { Text("Minimum 6 characters") }
                        } else null,
                        leadingIcon = {
                            Icon(imageVector = Icons.Rounded.Lock, contentDescription = null)
                        },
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
                        shape = RoundedCornerShape(16.dp),
                        keyboardOptions = KeyboardOptions(
                            keyboardType = KeyboardType.Password,
                            imeAction = if (isCreateMode) ImeAction.Next else ImeAction.Done
                        ),
                        colors = fieldColors,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("auth_password_input")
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
                            leadingIcon = {
                                Icon(imageVector = Icons.Rounded.Lock, contentDescription = null)
                            },
                            visualTransformation = if (showPassword) VisualTransformation.None else PasswordVisualTransformation(),
                            singleLine = true,
                            shape = RoundedCornerShape(16.dp),
                            keyboardOptions = KeyboardOptions(
                                keyboardType = KeyboardType.Password,
                                imeAction = ImeAction.Done
                            ),
                            colors = fieldColors,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("auth_confirm_password_input")
                        )
                    }

                    errorMessage?.let { err ->
                        Text(
                            text = err,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.error,
                            modifier = Modifier.testTag("auth_error_text")
                        )
                    }

                    AccentFilledButton(
                        onClick = {
                            if (isBusy) return@AccentFilledButton
                            errorMessage = null
                            isBusy = true
                            scope.launch {
                                val res = if (isCreateMode) {
                                    onCreateAccount(
                                        emailInput,
                                        usernameInput,
                                        displayNameInput,
                                        passwordInput,
                                        confirmPasswordInput
                                    )
                                } else {
                                    onSignIn(usernameInput, passwordInput)
                                }
                                isBusy = false
                                res.onFailure { err ->
                                    errorMessage = err.localizedMessage
                                        ?: if (isCreateMode) "Account creation failed." else "Sign in failed."
                                }
                            }
                        },
                        enabled = !isBusy,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(52.dp)
                            .testTag("auth_submit_button")
                    ) {
                        if (isBusy) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(20.dp),
                                color = studioTheme.onAccent,
                                strokeWidth = 2.dp
                            )
                        } else {
                            Text(
                                text = stringResource(if (isCreateMode) R.string.auth_create_account else R.string.auth_sign_in),
                                style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold)
                            )
                        }
                    }

                    androidx.compose.material3.OutlinedButton(
                        enabled = !isBusy,
                        onClick = { showGuestConfirm = true },
                        shape = RoundedCornerShape(999.dp),
                        border = BorderStroke(1.dp, studioTheme.softCardBorder),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                            .testTag("auth_guest_button")
                    ) {
                        Text(
                            text = "Continue as Guest",
                            style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Medium)
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(14.dp))
            Text(
                text = stringResource(R.string.auth_cloud_note),
                style = MaterialTheme.typography.bodyMedium,
                color = studioTheme.mutedColor
            )
        }
    }
}
