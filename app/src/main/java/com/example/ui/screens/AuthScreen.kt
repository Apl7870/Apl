package com.example.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AdminPanelSettings
import androidx.compose.material.icons.outlined.Badge
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Key
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.Person
import androidx.compose.material.icons.outlined.PersonAdd
import androidx.compose.material.icons.outlined.SwapHoriz
import androidx.compose.material.icons.outlined.Visibility
import androidx.compose.material.icons.outlined.VisibilityOff
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import com.example.data.AccountEntity
import com.example.data.PortalRoute
import com.example.data.SavedSessionEntity
import com.example.ui.AuthUiState
import com.example.ui.components.ArpanLabLogoImage
import com.example.ui.components.InfoBanner
import com.example.ui.components.NeutralPill
import com.example.ui.theme.LabNavy
import com.example.ui.theme.LabTeal

@Composable
fun AuthScreen(
    labName: String,
    authState: AuthUiState,
    savedAdminSessions: List<Pair<SavedSessionEntity, AccountEntity>>,
    onPortalChanged: (PortalRoute) -> Unit,
    onCreateOwner: (username: String, password: String, fullName: String, email: String, phone: String, question: String, answer: String) -> Unit,
    onLogin: (username: String, password: String, adminOnly: Boolean) -> Unit,
    onSwitchSavedSession: (String) -> Unit,
    onRemoveSavedSession: (String) -> Unit,
    onRecoverPassword: (username: String, masterPw: String, answer: String, newPw: String, onDone: (Result<Unit>) -> Unit) -> Unit,
    onLockApp: () -> Unit,
) {
    val isFirstSetup = !authState.hasAnyAdminAccount
    var showCreateExtraAdmin by rememberSaveable { mutableStateOf(false) }
    var showRecoveryDialog by rememberSaveable { mutableStateOf(false) }
    var recoveryMessage by remember { mutableStateOf<String?>(null) }

    val activePortal = authState.requestedPortal
    val adminOnlyMode = activePortal == PortalRoute.ADMIN_LOGIN || activePortal == PortalRoute.ADMIN_WORKSPACE

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .safeDrawingPadding()
            .imePadding()
            .verticalScroll(rememberScrollState()),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        // Clinical Header Band
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .background(Brush.horizontalGradient(listOf(LabNavy, LabTeal)))
                .padding(horizontal = 20.dp, vertical = 22.dp),
            contentAlignment = Alignment.Center,
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 560.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                    ArpanLabLogoImage(size = 52.dp)
                    Spacer(modifier = Modifier.width(12.dp))
                    Column {
                        Text(
                            text = labName.uppercase(),
                            style = MaterialTheme.typography.titleLarge,
                            color = Color.White,
                            fontWeight = FontWeight.Bold,
                        )
                        Text(
                            text = if (isFirstSetup) "Initial Owner Setup" else "Authenticated Entry • ${activePortal.routePath}",
                            style = MaterialTheme.typography.bodySmall,
                            color = Color.White.copy(alpha = 0.85f),
                        )
                    }
                }
                IconButton(
                    onClick = onLockApp,
                    modifier = Modifier.testTag("auth_lock_app_button"),
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Lock,
                        contentDescription = "Lock application",
                        tint = Color.White,
                    )
                }
            }
        }

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .widthIn(max = 560.dp)
                .padding(horizontal = 20.dp, vertical = 20.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            if (!isFirstSetup) {
                // Direct-access entry point selector
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    FilterChip(
                        selected = activePortal == PortalRoute.MAIN_LOGIN,
                        onClick = { onPortalChanged(PortalRoute.MAIN_LOGIN) },
                        label = { Text("Main Login", maxLines = 1) },
                        modifier = Modifier.testTag("portal_main_chip"),
                    )
                    FilterChip(
                        selected = adminOnlyMode,
                        onClick = { onPortalChanged(PortalRoute.ADMIN_LOGIN) },
                        label = { Text("Admin Portal", maxLines = 1) },
                        leadingIcon = { Icon(Icons.Outlined.AdminPanelSettings, contentDescription = null, modifier = Modifier.size(16.dp)) },
                        modifier = Modifier.testTag("portal_admin_chip"),
                    )
                    FilterChip(
                        selected = activePortal == PortalRoute.STAFF_LOGIN || activePortal == PortalRoute.STAFF_WORKSPACE,
                        onClick = { onPortalChanged(PortalRoute.STAFF_LOGIN) },
                        label = { Text("Staff Portal", maxLines = 1) },
                        leadingIcon = { Icon(Icons.Outlined.Badge, contentDescription = null, modifier = Modifier.size(16.dp)) },
                        modifier = Modifier.testTag("portal_staff_chip"),
                    )
                }
            }

            if (!recoveryMessage.isNullOrBlank()) {
                InfoBanner(text = recoveryMessage!!)
            }

            if (isFirstSetup || showCreateExtraAdmin) {
                CreateAdminSetupCard(
                    isOwnerSetup = isFirstSetup,
                    isBusy = authState.isBusy,
                    errorMessage = authState.errorMessage,
                    onSubmit = { user, pw, name, email, phone, q, a ->
                        onCreateOwner(user, pw, name, email, phone, q, a)
                        showCreateExtraAdmin = false
                    },
                    onCancel = if (!isFirstSetup) ({ showCreateExtraAdmin = false }) else null,
                )
            } else {
                // Saved Admin Switcher (one-click switch between authenticated admin sessions)
                if (savedAdminSessions.isNotEmpty() && activePortal != PortalRoute.STAFF_LOGIN) {
                    Card(
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                        shape = MaterialTheme.shapes.large,
                    ) {
                        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(Icons.Outlined.SwapHoriz, contentDescription = null, tint = MaterialTheme.colorScheme.secondary)
                                Spacer(modifier = Modifier.width(8.dp))
                                Text(
                                    text = "Saved Administrator Sessions",
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.Bold,
                                )
                            }
                            savedAdminSessions.forEach { (session, account) ->
                                Surface(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clickable { onSwitchSavedSession(session.sessionToken) }
                                        .testTag("saved_admin_${account.username}"),
                                    shape = MaterialTheme.shapes.medium,
                                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
                                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                    ) {
                                        Box(
                                            modifier = Modifier
                                                .size(38.dp)
                                                .background(MaterialTheme.colorScheme.primary, CircleShape),
                                            contentAlignment = Alignment.Center,
                                        ) {
                                            Text(
                                                text = account.fullName.take(1).uppercase(),
                                                color = Color.White,
                                                fontWeight = FontWeight.Bold,
                                            )
                                        }
                                        Spacer(modifier = Modifier.width(12.dp))
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(account.fullName, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                                            Text("@${account.username} • ${account.roleEnum.label}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                        }
                                        IconButton(onClick = { onRemoveSavedSession(session.sessionToken) }) {
                                            Icon(Icons.Outlined.Close, contentDescription = "Remove saved session", modifier = Modifier.size(18.dp))
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                // Main Login Card
                LoginFormCard(
                    title = when {
                        adminOnlyMode -> "Administrator Login"
                        activePortal == PortalRoute.STAFF_LOGIN || activePortal == PortalRoute.STAFF_WORKSPACE -> "Staff Login"
                        else -> "Sign In to Workspace"
                    },
                    subtitle = when {
                        adminOnlyMode -> "Restricted entry for verified Owner & Administrator accounts."
                        activePortal == PortalRoute.STAFF_LOGIN || activePortal == PortalRoute.STAFF_WORKSPACE -> "Sign in with your assigned staff credentials."
                        else -> "Enter your laboratory username and password."
                    },
                    isBusy = authState.isBusy,
                    errorMessage = authState.errorMessage,
                    onSubmit = { user, pw -> onLogin(user, pw, adminOnlyMode) },
                    onForgotPassword = { showRecoveryDialog = true },
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    OutlinedButton(
                        onClick = { showCreateExtraAdmin = true },
                        modifier = Modifier
                            .weight(1f)
                            .testTag("open_add_admin_btn"),
                    ) {
                        Icon(Icons.Outlined.PersonAdd, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("New Admin", maxLines = 1)
                    }
                    OutlinedButton(
                        onClick = onLockApp,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("lock_app_secondary_btn"),
                    ) {
                        Icon(Icons.Outlined.Lock, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Lock App", maxLines = 1)
                    }
                }
            }
        }
    }

    if (showRecoveryDialog) {
        PasswordRecoveryDialog(
            onDismiss = { showRecoveryDialog = false },
            onRecover = { user, masterPw, answer, newPw ->
                onRecoverPassword(user, masterPw, answer, newPw) { result ->
                    result.fold(
                        onSuccess = {
                            recoveryMessage = "Password reset successfully for @$user. You can now sign in."
                            showRecoveryDialog = false
                        },
                        onFailure = { e ->
                            recoveryMessage = e.message ?: "Password recovery failed."
                        }
                    )
                }
            },
        )
    }
}

@Composable
private fun LoginFormCard(
    title: String,
    subtitle: String,
    isBusy: Boolean,
    errorMessage: String?,
    onSubmit: (String, String) -> Unit,
    onForgotPassword: () -> Unit,
) {
    var username by rememberSaveable { mutableStateOf("") }
    var password by rememberSaveable { mutableStateOf("") }
    var showPassword by rememberSaveable { mutableStateOf(false) }

    Card(
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        shape = RoundedCornerShape(18.dp),
    ) {
        Column(modifier = Modifier.padding(22.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Text(title, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                NeutralPill("Offline Auth")
            }
            Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)

            OutlinedTextField(
                value = username,
                onValueChange = { username = it },
                label = { Text("Username") },
                leadingIcon = { Icon(Icons.Outlined.Person, contentDescription = null) },
                singleLine = true,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("login_username_input"),
            )
            OutlinedTextField(
                value = password,
                onValueChange = { password = it },
                label = { Text("Password") },
                leadingIcon = { Icon(Icons.Outlined.Key, contentDescription = null) },
                trailingIcon = {
                    IconButton(onClick = { showPassword = !showPassword }) {
                        Icon(
                            if (showPassword) Icons.Outlined.VisibilityOff else Icons.Outlined.Visibility,
                            contentDescription = if (showPassword) "Hide password" else "Show password",
                        )
                    }
                },
                visualTransformation = if (showPassword) VisualTransformation.None else PasswordVisualTransformation(),
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                singleLine = true,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("login_password_input"),
            )

            AnimatedVisibility(visible = !errorMessage.isNullOrBlank()) {
                Text(
                    text = errorMessage.orEmpty(),
                    color = MaterialTheme.colorScheme.error,
                    style = MaterialTheme.typography.bodySmall,
                    modifier = Modifier.testTag("login_error_text"),
                )
            }

            Button(
                onClick = { onSubmit(username, password) },
                enabled = username.isNotBlank() && password.isNotBlank() && !isBusy,
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(50.dp)
                    .testTag("login_submit_button"),
            ) {
                if (isBusy) {
                    CircularProgressIndicator(modifier = Modifier.size(18.dp), color = Color.White, strokeWidth = 2.dp)
                    Spacer(modifier = Modifier.width(8.dp))
                }
                Text("Sign In")
            }

            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                TextButton(
                    onClick = onForgotPassword,
                    modifier = Modifier.testTag("forgot_password_btn"),
                ) {
                    Text("Forgot Password / Recover")
                }
            }
        }
    }
}

@Composable
private fun CreateAdminSetupCard(
    isOwnerSetup: Boolean,
    isBusy: Boolean,
    errorMessage: String?,
    onSubmit: (username: String, password: String, fullName: String, email: String, phone: String, question: String, answer: String) -> Unit,
    onCancel: (() -> Unit)?,
) {
    var fullName by rememberSaveable { mutableStateOf("") }
    var username by rememberSaveable { mutableStateOf("") }
    var password by rememberSaveable { mutableStateOf("") }
    var email by rememberSaveable { mutableStateOf("") }
    var phone by rememberSaveable { mutableStateOf("") }
    var question by rememberSaveable { mutableStateOf("Favorite laboratory instrument?") }
    var answer by rememberSaveable { mutableStateOf("") }
    var showPassword by rememberSaveable { mutableStateOf(false) }

    Card(
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        shape = RoundedCornerShape(18.dp),
    ) {
        Column(modifier = Modifier.padding(22.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text(
                text = if (isOwnerSetup) "Create Main Owner Administrator" else "Create Additional Administrator",
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold,
            )
            Text(
                text = if (isOwnerSetup) {
                    "Master lock verified. Set up your primary administrator account to begin using ARPAN PATHO LAB."
                } else {
                    "Each administrator receives an isolated profile, password hash, and independent session."
                },
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )

            OutlinedTextField(
                value = fullName,
                onValueChange = { fullName = it },
                label = { Text("Full Name *") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth().testTag("setup_fullname_input"),
            )
            OutlinedTextField(
                value = username,
                onValueChange = { username = it },
                label = { Text("Username (min 3 chars) *") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth().testTag("setup_username_input"),
            )
            OutlinedTextField(
                value = password,
                onValueChange = { password = it },
                label = { Text("Password (min 6 chars) *") },
                trailingIcon = {
                    IconButton(onClick = { showPassword = !showPassword }) {
                        Icon(if (showPassword) Icons.Outlined.VisibilityOff else Icons.Outlined.Visibility, contentDescription = "Toggle password")
                    }
                },
                visualTransformation = if (showPassword) VisualTransformation.None else PasswordVisualTransformation(),
                singleLine = true,
                modifier = Modifier.fillMaxWidth().testTag("setup_password_input"),
            )
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                OutlinedTextField(
                    value = phone,
                    onValueChange = { phone = it },
                    label = { Text("Phone") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                    modifier = Modifier.weight(1f),
                )
                OutlinedTextField(
                    value = email,
                    onValueChange = { email = it },
                    label = { Text("Email") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email),
                    modifier = Modifier.weight(1f),
                )
            }
            OutlinedTextField(
                value = question,
                onValueChange = { question = it },
                label = { Text("Recovery Question") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
            )
            OutlinedTextField(
                value = answer,
                onValueChange = { answer = it },
                label = { Text("Recovery Answer (optional)") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
            )

            AnimatedVisibility(visible = !errorMessage.isNullOrBlank()) {
                Text(errorMessage.orEmpty(), color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
            }

            Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                if (onCancel != null) {
                    OutlinedButton(onClick = onCancel, modifier = Modifier.weight(1f).height(50.dp)) {
                        Text("Cancel")
                    }
                }
                Button(
                    onClick = { onSubmit(username, password, fullName, email, phone, question, answer) },
                    enabled = fullName.isNotBlank() && username.length >= 3 && password.length >= 6 && !isBusy,
                    modifier = Modifier.weight(1f).height(50.dp).testTag("setup_create_button"),
                ) {
                    Text(if (isOwnerSetup) "Create Owner Account" else "Create Admin")
                }
            }
        }
    }
}

@Composable
private fun PasswordRecoveryDialog(
    onDismiss: () -> Unit,
    onRecover: (username: String, masterPw: String, answer: String, newPw: String) -> Unit,
) {
    var username by remember { mutableStateOf("") }
    var useMaster by remember { mutableStateOf(true) }
    var verifier by remember { mutableStateOf("") }
    var newPw by remember { mutableStateOf("") }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Account Recovery") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    "Verify identity using either the Owner Master Password or the account's recovery answer.",
                    style = MaterialTheme.typography.bodySmall,
                )
                OutlinedTextField(
                    value = username,
                    onValueChange = { username = it },
                    label = { Text("Username") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(selected = useMaster, onClick = { useMaster = true }, label = { Text("Master Password") })
                    FilterChip(selected = !useMaster, onClick = { useMaster = false }, label = { Text("Security Answer") })
                }
                OutlinedTextField(
                    value = verifier,
                    onValueChange = { verifier = it },
                    label = { Text(if (useMaster) "Master Password" else "Recovery Answer") },
                    visualTransformation = if (useMaster) PasswordVisualTransformation() else VisualTransformation.None,
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                OutlinedTextField(
                    value = newPw,
                    onValueChange = { newPw = it },
                    label = { Text("New Password (min 6 chars)") },
                    visualTransformation = PasswordVisualTransformation(),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    onRecover(
                        username,
                        if (useMaster) verifier else "",
                        if (!useMaster) verifier else "",
                        newPw,
                    )
                },
                enabled = username.isNotBlank() && verifier.isNotBlank() && newPw.length >= 6,
            ) {
                Text("Reset Password")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        },
    )
}
