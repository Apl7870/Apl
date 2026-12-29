package com.example.ui.screens

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.AdminPanelSettings
import androidx.compose.material.icons.outlined.Backup
import androidx.compose.material.icons.outlined.Calculate
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.Download
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.Key
import androidx.compose.material.icons.outlined.Link
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.Logout
import androidx.compose.material.icons.outlined.PersonAdd
import androidx.compose.material.icons.outlined.Restore
import androidx.compose.material.icons.outlined.Science
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.SwapHoriz
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.cloud.SupabaseStatusState
import com.example.cloud.SupabaseSyncManager
import com.example.data.AccountEntity
import com.example.data.AccountRole
import com.example.data.LabPermission
import com.example.data.LabSettingsEntity
import com.example.data.PortalRoute
import com.example.data.ReportTemplate
import com.example.data.SavedSessionEntity
import com.example.data.TestCatalogEntity
import com.example.ui.components.AlertPill
import com.example.ui.components.InfoBanner
import com.example.ui.components.NeutralPill
import com.example.ui.components.SectionHeader
import com.example.ui.components.SuccessPill
import com.example.ui.theme.LabMonoTextStyle
import kotlinx.coroutines.launch

@Composable
fun ToolsAdminHubScreen(
    activeSection: String,
    onSectionChange: (String) -> Unit,
    activeAccount: AccountEntity,
    allAccounts: List<AccountEntity>,
    savedAdminSessions: List<Pair<SavedSessionEntity, AccountEntity>>,
    catalog: List<TestCatalogEntity>,
    labSettings: LabSettingsEntity,
    darkModeEnabled: Boolean,
    onToggleDarkMode: (Boolean) -> Unit,
    onSaveTest: (TestCatalogEntity) -> Unit,
    onDeleteTest: (TestCatalogEntity) -> Unit,
    onSaveLabSettings: (LabSettingsEntity) -> Unit,
    onAddAccount: (String, String, String, AccountRole, String, String, String, Set<LabPermission>, String, String, (Result<AccountEntity>) -> Unit) -> Unit,
    onUpdateProfile: (AccountEntity, String, String, String, String) -> Unit,
    onUpdateStaffPermissions: (AccountEntity, Set<LabPermission>) -> Unit,
    onSetAccountActive: (AccountEntity, Boolean) -> Unit,
    onDeleteAccount: (AccountEntity) -> Unit,
    onChangePassword: (AccountEntity, String, String, (Result<AccountEntity>) -> Unit) -> Unit,
    onAdminResetPassword: (AccountEntity, String, (Result<Unit>) -> Unit) -> Unit,
    onRevokeSessions: (Long) -> Unit,
    onSwitchSavedSession: (String) -> Unit,
    onChangeMasterPassword: (String, String, (Result<Unit>) -> Unit) -> Unit,
    onLockApp: () -> Unit,
    onLogout: (Boolean) -> Unit,
    onExportBackupJson: suspend () -> String,
    onExportPatientsCsv: suspend () -> String,
    onRestoreBackupJson: (String, (Result<String>) -> Unit) -> Unit,
    onNotify: (String) -> Unit,
    onError: (String) -> Unit,
    supabaseStatus: SupabaseStatusState = SupabaseStatusState(isConfigured = SupabaseSyncManager.isConfigured()),
    onTestSupabase: () -> Unit = {},
    onSyncToSupabaseNow: () -> Unit = {},
    onRestoreFromSupabase: () -> Unit = {},
) {
    val isAdmin = activeAccount.roleEnum.isAdminLike
    val canEditRates = activeAccount.hasPermission(LabPermission.TEST_RATE_MANAGEMENT)

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        item {
            SectionHeader(
                title = "Tools & Administration",
                subtitle = "${activeAccount.fullName} • ${activeAccount.roleEnum.label}",
            )
            Spacer(modifier = Modifier.height(10.dp))
            Row(
                modifier = Modifier.horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                FilterChip(
                    selected = activeSection == "CALCULATORS",
                    onClick = { onSectionChange("CALCULATORS") },
                    label = { Text("Calculators") },
                    leadingIcon = { Icon(Icons.Outlined.Calculate, contentDescription = null, modifier = Modifier.size(16.dp)) },
                )
                if (canEditRates) {
                    FilterChip(
                        selected = activeSection == "CATALOG",
                        onClick = { onSectionChange("CATALOG") },
                        label = { Text("Test Rates") },
                        leadingIcon = { Icon(Icons.Outlined.Science, contentDescription = null, modifier = Modifier.size(16.dp)) },
                    )
                }
                FilterChip(
                    selected = activeSection == "ACCOUNTS",
                    onClick = { onSectionChange("ACCOUNTS") },
                    label = { Text(if (isAdmin) "Accounts & Staff" else "My Account") },
                    leadingIcon = { Icon(Icons.Outlined.AdminPanelSettings, contentDescription = null, modifier = Modifier.size(16.dp)) },
                )
                if (isAdmin) {
                    FilterChip(
                        selected = activeSection == "SETTINGS",
                        onClick = { onSectionChange("SETTINGS") },
                        label = { Text("Lab Settings") },
                        leadingIcon = { Icon(Icons.Outlined.Settings, contentDescription = null, modifier = Modifier.size(16.dp)) },
                    )
                }
                FilterChip(
                    selected = activeSection == "BACKUP",
                    onClick = { onSectionChange("BACKUP") },
                    label = { Text("Backup & Links") },
                    leadingIcon = { Icon(Icons.Outlined.Backup, contentDescription = null, modifier = Modifier.size(16.dp)) },
                )
            }
        }

        when (activeSection) {
            "CALCULATORS" -> item { CalculatorsSection() }
            "CATALOG" -> item {
                if (canEditRates) {
                    TestCatalogSection(catalog = catalog, onSave = onSaveTest, onDelete = onDeleteTest)
                } else {
                    InfoBanner("Test rate management requires Administrator or Test Rate Management permission.")
                }
            }
            "ACCOUNTS" -> item {
                AccountsManagementSection(
                    activeAccount = activeAccount,
                    allAccounts = allAccounts,
                    savedAdminSessions = savedAdminSessions,
                    isAdmin = isAdmin,
                    onAddAccount = onAddAccount,
                    onUpdateProfile = onUpdateProfile,
                    onUpdateStaffPermissions = onUpdateStaffPermissions,
                    onSetAccountActive = onSetAccountActive,
                    onDeleteAccount = onDeleteAccount,
                    onChangePassword = onChangePassword,
                    onAdminResetPassword = onAdminResetPassword,
                    onRevokeSessions = onRevokeSessions,
                    onSwitchSavedSession = onSwitchSavedSession,
                    onLogout = onLogout,
                    onNotify = onNotify,
                    onError = onError,
                )
            }
            "SETTINGS" -> item {
                if (isAdmin) {
                    LabSettingsSection(
                        settings = labSettings,
                        darkModeEnabled = darkModeEnabled,
                        onToggleDarkMode = onToggleDarkMode,
                        onSaveSettings = onSaveLabSettings,
                        onChangeMasterPassword = onChangeMasterPassword,
                        onLockApp = onLockApp,
                        onNotify = onNotify,
                        onError = onError,
                    )
                } else {
                    InfoBanner("Laboratory settings are restricted to Administrator accounts.")
                }
            }
            "BACKUP" -> item {
                BackupAndLinksSection(
                    isAdmin = isAdmin,
                    supabaseStatus = supabaseStatus,
                    onTestSupabase = onTestSupabase,
                    onSyncToSupabaseNow = onSyncToSupabaseNow,
                    onRestoreFromSupabase = onRestoreFromSupabase,
                    onExportBackupJson = onExportBackupJson,
                    onExportPatientsCsv = onExportPatientsCsv,
                    onRestoreBackupJson = onRestoreBackupJson,
                    onNotify = onNotify,
                    onError = onError,
                )
            }
            else -> item { CalculatorsSection() }
        }
        item { Spacer(modifier = Modifier.height(16.dp)) }
    }
}

@Composable
private fun TestCatalogSection(
    catalog: List<TestCatalogEntity>,
    onSave: (TestCatalogEntity) -> Unit,
    onDelete: (TestCatalogEntity) -> Unit,
) {
    var editing by remember { mutableStateOf<TestCatalogEntity?>(null) }
    var showDialog by remember { mutableStateOf(false) }

    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text("${catalog.size} Tests & Reference Ranges", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
            Button(onClick = { editing = null; showDialog = true }) {
                Icon(Icons.Outlined.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.width(4.dp))
                Text("Add Test")
            }
        }
        catalog.forEach { t ->
            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
            ) {
                Row(modifier = Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(t.testName, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                        Text("${t.department} • ${t.unit} • ₹${t.rate.toInt()}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.secondary)
                        Text("M: ${t.refRangeMale} | F: ${t.refRangeFemale} | C: ${t.refRangeChild}", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    IconButton(onClick = { editing = t; showDialog = true }) {
                        Icon(Icons.Outlined.Edit, contentDescription = "Edit test", modifier = Modifier.size(18.dp))
                    }
                    IconButton(onClick = { onDelete(t) }) {
                        Icon(Icons.Outlined.Delete, contentDescription = "Delete test", tint = MaterialTheme.colorScheme.error, modifier = Modifier.size(18.dp))
                    }
                }
            }
        }
    }

    if (showDialog) {
        val init = editing
        var code by remember { mutableStateOf(init?.code ?: "") }
        var dept by remember { mutableStateOf(init?.department ?: "Biochemistry") }
        var name by remember { mutableStateOf(init?.testName ?: "") }
        var unit by remember { mutableStateOf(init?.unit ?: "") }
        var refM by remember { mutableStateOf(init?.refRangeMale ?: "") }
        var refF by remember { mutableStateOf(init?.refRangeFemale ?: "") }
        var refC by remember { mutableStateOf(init?.refRangeChild ?: "") }
        var method by remember { mutableStateOf(init?.method ?: "") }
        var rate by remember { mutableStateOf(init?.rate?.toInt()?.toString() ?: "150") }

        AlertDialog(
            onDismissRequest = { showDialog = false },
            title = { Text(if (init == null) "Add Test to Catalog" else "Edit ${init.testName}") },
            text = {
                Column(modifier = Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(value = name, onValueChange = { name = it }, label = { Text("Test Name *") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(value = code, onValueChange = { code = it }, label = { Text("Code") }, singleLine = true, modifier = Modifier.weight(1f))
                        OutlinedTextField(value = rate, onValueChange = { rate = it.filter(Char::isDigit) }, label = { Text("Rate (₹)") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number), singleLine = true, modifier = Modifier.weight(1f))
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(value = dept, onValueChange = { dept = it }, label = { Text("Department") }, singleLine = true, modifier = Modifier.weight(1f))
                        OutlinedTextField(value = unit, onValueChange = { unit = it }, label = { Text("Unit") }, singleLine = true, modifier = Modifier.weight(1f))
                    }
                    OutlinedTextField(value = refM, onValueChange = { refM = it }, label = { Text("Ref Range (Male)") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(value = refF, onValueChange = { refF = it }, label = { Text("Ref Range (Female)") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(value = refC, onValueChange = { refC = it }, label = { Text("Ref Range (Child)") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(value = method, onValueChange = { method = it }, label = { Text("Method") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        onSave(
                            (init ?: TestCatalogEntity(code = "", department = dept, testName = name, unit = unit, refRangeMale = refM, refRangeFemale = refF, refRangeChild = refC)).copy(
                                code = code.trim(),
                                department = dept.trim().ifBlank { "General" },
                                testName = name.trim(),
                                unit = unit.trim(),
                                refRangeMale = refM.trim(),
                                refRangeFemale = refF.trim(),
                                refRangeChild = refC.trim(),
                                method = method.trim(),
                                rate = rate.toDoubleOrNull() ?: 0.0,
                            )
                        )
                        showDialog = false
                    },
                    enabled = name.isNotBlank(),
                ) { Text("Save") }
            },
            dismissButton = { TextButton(onClick = { showDialog = false }) { Text("Cancel") } },
        )
    }
}

@Composable
private fun AccountsManagementSection(
    activeAccount: AccountEntity,
    allAccounts: List<AccountEntity>,
    savedAdminSessions: List<Pair<SavedSessionEntity, AccountEntity>>,
    isAdmin: Boolean,
    onAddAccount: (String, String, String, AccountRole, String, String, String, Set<LabPermission>, String, String, (Result<AccountEntity>) -> Unit) -> Unit,
    onUpdateProfile: (AccountEntity, String, String, String, String) -> Unit,
    onUpdateStaffPermissions: (AccountEntity, Set<LabPermission>) -> Unit,
    onSetAccountActive: (AccountEntity, Boolean) -> Unit,
    onDeleteAccount: (AccountEntity) -> Unit,
    onChangePassword: (AccountEntity, String, String, (Result<AccountEntity>) -> Unit) -> Unit,
    onAdminResetPassword: (AccountEntity, String, (Result<Unit>) -> Unit) -> Unit,
    onRevokeSessions: (Long) -> Unit,
    onSwitchSavedSession: (String) -> Unit,
    onLogout: (Boolean) -> Unit,
    onNotify: (String) -> Unit,
    onError: (String) -> Unit,
) {
    var showEditSelf by remember { mutableStateOf(false) }
    var showChangePw by remember { mutableStateOf(false) }
    var showAddRoleDialog by remember { mutableStateOf<AccountRole?>(null) }
    var permEditAccount by remember { mutableStateOf<AccountEntity?>(null) }
    var resetPwAccount by remember { mutableStateOf<AccountEntity?>(null) }

    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        // My Active Profile Card
        Card(
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        ) {
            Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Column {
                        Text(activeAccount.fullName, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                        Text("@${activeAccount.username} • ${activeAccount.roleEnum.label}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    SuccessPill("Active")
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(onClick = { showEditSelf = true }, modifier = Modifier.weight(1f)) {
                        Text("Edit Profile", maxLines = 1)
                    }
                    OutlinedButton(onClick = { showChangePw = true }, modifier = Modifier.weight(1f)) {
                        Text("Change PW", maxLines = 1)
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (isAdmin) {
                        OutlinedButton(onClick = { onLogout(true) }, modifier = Modifier.weight(1f)) {
                            Icon(Icons.Outlined.SwapHoriz, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("Switch / Exit", maxLines = 1)
                        }
                    }
                    Button(onClick = { onLogout(false) }, modifier = Modifier.weight(1f)) {
                        Icon(Icons.Outlined.Logout, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("Logout", maxLines = 1)
                    }
                }
            }
        }

        // One-click Admin Account Switcher
        if (isAdmin && savedAdminSessions.size > 1) {
            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
            ) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Switch Administrator Session", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                    savedAdminSessions.filter { it.second.id != activeAccount.id }.forEach { (session, acct) ->
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                            Column {
                                Text(acct.fullName, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold)
                                Text("@${acct.username} • ${acct.roleEnum.label}", style = MaterialTheme.typography.bodySmall)
                            }
                            OutlinedButton(onClick = { onSwitchSavedSession(session.sessionToken) }) { Text("Switch") }
                        }
                    }
                }
            }
        }

        if (isAdmin) {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                Button(
                    onClick = { showAddRoleDialog = AccountRole.ADMIN },
                    modifier = Modifier.weight(1f).testTag("add_admin_account_btn"),
                ) {
                    Icon(Icons.Outlined.PersonAdd, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Add Admin", maxLines = 1)
                }
                Button(
                    onClick = { showAddRoleDialog = AccountRole.STAFF },
                    modifier = Modifier.weight(1f).testTag("add_staff_account_btn"),
                ) {
                    Icon(Icons.Outlined.PersonAdd, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Add Staff", maxLines = 1)
                }
            }

            allAccounts.forEach { acct ->
                Card(
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                ) {
                    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(acct.fullName, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                                Text("@${acct.username} • ${acct.designation.ifBlank { acct.roleEnum.label }}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                            if (acct.isActive) SuccessPill(acct.roleEnum.label) else AlertPill("Inactive")
                        }
                        if (acct.roleEnum == AccountRole.STAFF) {
                            val count = LabPermission.parse(acct.permissionsCsv).size
                            Text("$count of ${LabPermission.entries.size} permissions enabled", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.secondary)
                        }
                        if (acct.roleEnum != AccountRole.OWNER_ADMIN) {
                            Row(
                                modifier = Modifier.horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                if (acct.roleEnum == AccountRole.STAFF) {
                                    OutlinedButton(onClick = { permEditAccount = acct }) { Text("Permissions") }
                                }
                                OutlinedButton(onClick = { resetPwAccount = acct }) { Text("Reset PW") }
                                OutlinedButton(onClick = { onSetAccountActive(acct, !acct.isActive) }) {
                                    Text(if (acct.isActive) "Deactivate" else "Activate")
                                }
                                OutlinedButton(onClick = { onRevokeSessions(acct.id) }) { Text("Revoke Session") }
                                IconButton(onClick = { onDeleteAccount(acct) }) {
                                    Icon(Icons.Outlined.Delete, contentDescription = "Delete account", tint = MaterialTheme.colorScheme.error)
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    if (showEditSelf) {
        var name by remember { mutableStateOf(activeAccount.fullName) }
        var email by remember { mutableStateOf(activeAccount.email) }
        var phone by remember { mutableStateOf(activeAccount.phone) }
        var desig by remember { mutableStateOf(activeAccount.designation) }
        AlertDialog(
            onDismissRequest = { showEditSelf = false },
            title = { Text("Edit Profile") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(value = name, onValueChange = { name = it }, label = { Text("Full Name") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(value = desig, onValueChange = { desig = it }, label = { Text("Designation") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(value = phone, onValueChange = { phone = it }, label = { Text("Phone") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(value = email, onValueChange = { email = it }, label = { Text("Email") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                }
            },
            confirmButton = {
                Button(onClick = {
                    onUpdateProfile(activeAccount, name, email, phone, desig)
                    showEditSelf = false
                }) { Text("Save") }
            },
            dismissButton = { TextButton(onClick = { showEditSelf = false }) { Text("Cancel") } },
        )
    }

    if (showChangePw) {
        var curr by remember { mutableStateOf("") }
        var next by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { showChangePw = false },
            title = { Text("Change Password") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(value = curr, onValueChange = { curr = it }, label = { Text("Current Password") }, visualTransformation = PasswordVisualTransformation(), singleLine = true, modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(value = next, onValueChange = { next = it }, label = { Text("New Password (min 6 chars)") }, visualTransformation = PasswordVisualTransformation(), singleLine = true, modifier = Modifier.fillMaxWidth())
                }
            },
            confirmButton = {
                Button(onClick = {
                    onChangePassword(activeAccount, curr, next) { res ->
                        res.fold(
                            onSuccess = {
                                onNotify("Password updated.")
                                showChangePw = false
                            },
                            onFailure = { onError(it.message ?: "Failed to update password.") }
                        )
                    }
                }, enabled = curr.isNotBlank() && next.length >= 6) { Text("Update") }
            },
            dismissButton = { TextButton(onClick = { showChangePw = false }) { Text("Cancel") } },
        )
    }

    showAddRoleDialog?.let { role ->
        var fullName by remember { mutableStateOf("") }
        var username by remember { mutableStateOf("") }
        var password by remember { mutableStateOf("") }
        var phone by remember { mutableStateOf("") }
        var desig by remember { mutableStateOf(if (role == AccountRole.STAFF) "Lab Technician" else "Administrator") }
        val perms = remember { mutableStateListOf<LabPermission>().apply { addAll(LabPermission.defaultStaffPermissions()) } }

        AlertDialog(
            onDismissRequest = { showAddRoleDialog = null },
            title = { Text("Add ${role.label}") },
            text = {
                Column(modifier = Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(value = fullName, onValueChange = { fullName = it }, label = { Text("Full Name *") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(value = username, onValueChange = { username = it }, label = { Text("Username (min 3) *") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(value = password, onValueChange = { password = it }, label = { Text("Password (min 6) *") }, visualTransformation = PasswordVisualTransformation(), singleLine = true, modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(value = desig, onValueChange = { desig = it }, label = { Text("Designation") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(value = phone, onValueChange = { phone = it }, label = { Text("Phone") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                    if (role == AccountRole.STAFF) {
                        HorizontalDivider()
                        Text("Assigned Permissions", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                        LabPermission.entries.forEach { p ->
                            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                                Checkbox(
                                    checked = perms.contains(p),
                                    onCheckedChange = { c -> if (c) perms.add(p) else perms.remove(p) },
                                )
                                Column {
                                    Text(p.label, style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.SemiBold)
                                    Text(p.description, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                            }
                        }
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        onAddAccount(
                            username, password, fullName, role, "", phone, desig,
                            perms.toSet(), "Favorite instrument?", "",
                        ) { res ->
                            res.fold(
                                onSuccess = {
                                    onNotify("Created ${role.label}: ${it.fullName}")
                                    showAddRoleDialog = null
                                },
                                onFailure = { onError(it.message ?: "Failed to create account.") }
                            )
                        }
                    },
                    enabled = fullName.isNotBlank() && username.length >= 3 && password.length >= 6,
                ) { Text("Create") }
            },
            dismissButton = { TextButton(onClick = { showAddRoleDialog = null }) { Text("Cancel") } },
        )
    }

    permEditAccount?.let { acct ->
        val perms = remember(acct) { mutableStateListOf<LabPermission>().apply { addAll(LabPermission.parse(acct.permissionsCsv)) } }
        AlertDialog(
            onDismissRequest = { permEditAccount = null },
            title = { Text("Permissions • ${acct.fullName}") },
            text = {
                Column(modifier = Modifier.verticalScroll(rememberScrollState())) {
                    LabPermission.entries.forEach { p ->
                        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                            Checkbox(
                                checked = perms.contains(p),
                                onCheckedChange = { c -> if (c) perms.add(p) else perms.remove(p) },
                            )
                            Column {
                                Text(p.label, style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.SemiBold)
                                Text(p.description, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        }
                    }
                }
            },
            confirmButton = {
                Button(onClick = {
                    onUpdateStaffPermissions(acct, perms.toSet())
                    permEditAccount = null
                }) { Text("Save Permissions") }
            },
            dismissButton = { TextButton(onClick = { permEditAccount = null }) { Text("Cancel") } },
        )
    }

    resetPwAccount?.let { acct ->
        var newPw by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { resetPwAccount = null },
            title = { Text("Reset Password • @${acct.username}") },
            text = {
                OutlinedTextField(
                    value = newPw,
                    onValueChange = { newPw = it },
                    label = { Text("New Password (min 6 chars)") },
                    visualTransformation = PasswordVisualTransformation(),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
            },
            confirmButton = {
                Button(onClick = {
                    onAdminResetPassword(acct, newPw) { res ->
                        res.fold(
                            onSuccess = {
                                onNotify("Password reset for @${acct.username}.")
                                resetPwAccount = null
                            },
                            onFailure = { onError(it.message ?: "Reset failed.") }
                        )
                    }
                }, enabled = newPw.length >= 6) { Text("Reset") }
            },
            dismissButton = { TextButton(onClick = { resetPwAccount = null }) { Text("Cancel") } },
        )
    }
}

@Composable
private fun LabSettingsSection(
    settings: LabSettingsEntity,
    darkModeEnabled: Boolean,
    onToggleDarkMode: (Boolean) -> Unit,
    onSaveSettings: (LabSettingsEntity) -> Unit,
    onChangeMasterPassword: (String, String, (Result<Unit>) -> Unit) -> Unit,
    onLockApp: () -> Unit,
    onNotify: (String) -> Unit,
    onError: (String) -> Unit,
) {
    var labName by remember(settings) { mutableStateOf(settings.labName) }
    var tagline by remember(settings) { mutableStateOf(settings.tagline) }
    var address by remember(settings) { mutableStateOf(settings.address) }
    var phone by remember(settings) { mutableStateOf(settings.phone) }
    var regNo by remember(settings) { mutableStateOf(settings.regNumber) }
    var pathName by remember(settings) { mutableStateOf(settings.pathologistName) }
    var pathQual by remember(settings) { mutableStateOf(settings.pathologistQual) }
    var techName by remember(settings) { mutableStateOf(settings.labTechnicianName) }
    var footerNote by remember(settings) { mutableStateOf(settings.footerNote) }
    var defaultTpl by remember(settings) { mutableStateOf(settings.defaultTemplate) }
    var autoFlag by remember(settings) { mutableStateOf(settings.autoFlagAbnormal) }
    var timeoutMin by remember(settings) { mutableStateOf(settings.sessionTimeoutMinutes.toString()) }

    var showMasterPwDialog by remember { mutableStateOf(false) }

    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Card(
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        ) {
            Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text("Laboratory Branding & Letterhead", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                OutlinedTextField(value = labName, onValueChange = { labName = it }, label = { Text("Laboratory Name") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(value = tagline, onValueChange = { tagline = it }, label = { Text("Tagline") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(value = address, onValueChange = { address = it }, label = { Text("Address") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(value = phone, onValueChange = { phone = it }, label = { Text("Phone") }, singleLine = true, modifier = Modifier.weight(1f))
                    OutlinedTextField(value = regNo, onValueChange = { regNo = it }, label = { Text("Reg Number") }, singleLine = true, modifier = Modifier.weight(1f))
                }
                OutlinedTextField(value = pathName, onValueChange = { pathName = it }, label = { Text("Pathologist Name") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(value = pathQual, onValueChange = { pathQual = it }, label = { Text("Pathologist Qualification") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(value = techName, onValueChange = { techName = it }, label = { Text("Lab Technician Label") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(value = footerNote, onValueChange = { footerNote = it }, label = { Text("Report Footer Note") }, maxLines = 2, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(value = timeoutMin, onValueChange = { timeoutMin = it.filter(Char::isDigit) }, label = { Text("Session Timeout (minutes)") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number), singleLine = true, modifier = Modifier.fillMaxWidth())

                Text("Default Report Template", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold)
                Row(modifier = Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    ReportTemplate.entries.forEach { tpl ->
                        FilterChip(selected = defaultTpl == tpl.name, onClick = { defaultTpl = tpl.name }, label = { Text(tpl.displayName) })
                    }
                }
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Text("Auto-flag High/Low/Critical values", style = MaterialTheme.typography.bodyMedium)
                    Switch(checked = autoFlag, onCheckedChange = { autoFlag = it })
                }
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Text("Dark Mode", style = MaterialTheme.typography.bodyMedium)
                    Switch(checked = darkModeEnabled, onCheckedChange = onToggleDarkMode)
                }
                Button(
                    onClick = {
                        onSaveSettings(
                            settings.copy(
                                labName = labName.trim().ifBlank { "ARPAN PATHO LAB" },
                                tagline = tagline.trim(),
                                address = address.trim(),
                                phone = phone.trim(),
                                regNumber = regNo.trim(),
                                pathologistName = pathName.trim(),
                                pathologistQual = pathQual.trim(),
                                labTechnicianName = techName.trim(),
                                footerNote = footerNote.trim(),
                                defaultTemplate = defaultTpl,
                                autoFlagAbnormal = autoFlag,
                                sessionTimeoutMinutes = (timeoutMin.toIntOrNull() ?: 480).coerceIn(15, 10_080),
                            )
                        )
                    },
                    modifier = Modifier.fillMaxWidth(),
                ) { Text("Save Laboratory Settings") }
            }
        }

        Card(
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        ) {
            Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text("Security Gate Controls", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(onClick = { showMasterPwDialog = true }, modifier = Modifier.weight(1f)) {
                        Icon(Icons.Outlined.Key, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Change Master PW", maxLines = 1)
                    }
                    Button(onClick = onLockApp, modifier = Modifier.weight(1f)) {
                        Icon(Icons.Outlined.Lock, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Lock App Now", maxLines = 1)
                    }
                }
            }
        }
    }

    if (showMasterPwDialog) {
        var current by remember { mutableStateOf("") }
        var newPw by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { showMasterPwDialog = false },
            title = { Text("Change Master Password") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(value = current, onValueChange = { current = it }, label = { Text("Current Master Password") }, visualTransformation = PasswordVisualTransformation(), singleLine = true, modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(value = newPw, onValueChange = { newPw = it }, label = { Text("New Master Password (min 6)") }, visualTransformation = PasswordVisualTransformation(), singleLine = true, modifier = Modifier.fillMaxWidth())
                }
            },
            confirmButton = {
                Button(onClick = {
                    onChangeMasterPassword(current, newPw) { res ->
                        res.fold(
                            onSuccess = {
                                onNotify("Master password updated and re-hashed.")
                                showMasterPwDialog = false
                            },
                            onFailure = { onError(it.message ?: "Update failed.") }
                        )
                    }
                }, enabled = current.isNotBlank() && newPw.length >= 6) { Text("Update") }
            },
            dismissButton = { TextButton(onClick = { showMasterPwDialog = false }) { Text("Cancel") } },
        )
    }
}

@Composable
private fun BackupAndLinksSection(
    isAdmin: Boolean,
    supabaseStatus: SupabaseStatusState,
    onTestSupabase: () -> Unit,
    onSyncToSupabaseNow: () -> Unit,
    onRestoreFromSupabase: () -> Unit,
    onExportBackupJson: suspend () -> String,
    onExportPatientsCsv: suspend () -> String,
    onRestoreBackupJson: (String, (Result<String>) -> Unit) -> Unit,
    onNotify: (String) -> Unit,
    onError: (String) -> Unit,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val timeFmt = remember { java.text.SimpleDateFormat("dd MMM, hh:mm a", java.util.Locale.US) }

    val exportJsonLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("application/json")
    ) { uri ->
        if (uri != null) {
            scope.launch {
                val json = onExportBackupJson()
                context.contentResolver.openOutputStream(uri)?.use { it.write(json.toByteArray(Charsets.UTF_8)) }
                onNotify("Full laboratory backup saved.")
            }
        }
    }

    val exportCsvLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("text/csv")
    ) { uri ->
        if (uri != null) {
            scope.launch {
                val csv = onExportPatientsCsv()
                context.contentResolver.openOutputStream(uri)?.use { it.write(csv.toByteArray(Charsets.UTF_8)) }
                onNotify("Patients CSV exported.")
            }
        }
    }

    val restoreJsonLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            scope.launch {
                val text = context.contentResolver.openInputStream(uri)?.bufferedReader()?.use { it.readText() }
                if (text.isNullOrBlank()) {
                    onError("Selected file was empty.")
                } else {
                    onRestoreBackupJson(text) { res ->
                        res.fold(onSuccess = onNotify, onFailure = { onError(it.message ?: "Restore failed.") })
                    }
                }
            }
        }
    }

    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        // Supabase Cloud Database Sync Card
        Card(
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        ) {
            Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text("Supabase Cloud Database", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                    if (supabaseStatus.isConfigured) {
                        SuccessPill(if (supabaseStatus.isSyncing) "Syncing…" else "Configured")
                    } else {
                        AlertPill("Keys Needed")
                    }
                }
                Text(
                    if (supabaseStatus.isConfigured) {
                        "Syncs all patients, referral doctors, complete report history, billing history, and a full workspace snapshot to your Supabase account."
                    } else {
                        "Add SUPABASE_URL and SUPABASE_PUBLISHABLE_KEY in the AI Studio Secrets panel, then rebuild. Offline storage keeps working safely without keys."
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                if (supabaseStatus.lastSyncedAtMs > 0L) {
                    val s = supabaseStatus.lastSummary
                    val summaryLine = if (s != null) {
                        "Last sync: ${timeFmt.format(java.util.Date(supabaseStatus.lastSyncedAtMs))} • ${s.patientsCount} patients, ${s.reportsCount} reports, ${s.doctorsCount} doctors, ${s.billsCount} bills"
                    } else {
                        "Last sync: ${timeFmt.format(java.util.Date(supabaseStatus.lastSyncedAtMs))}"
                    }
                    Text(summaryLine, style = LabMonoTextStyle, color = MaterialTheme.colorScheme.secondary)
                }
                if (!supabaseStatus.lastError.isNullOrBlank()) {
                    Text(supabaseStatus.lastError, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
                } else if (supabaseStatus.statusText.isNotBlank()) {
                    Text(supabaseStatus.statusText, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                    Button(
                        onClick = onSyncToSupabaseNow,
                        enabled = isAdmin && !supabaseStatus.isSyncing,
                        modifier = Modifier.weight(1f).testTag("supabase_sync_now_btn"),
                    ) {
                        Text(if (supabaseStatus.isSyncing) "Syncing…" else "Sync All Now", maxLines = 1)
                    }
                    OutlinedButton(
                        onClick = onTestSupabase,
                        enabled = !supabaseStatus.isSyncing,
                        modifier = Modifier.weight(1f).testTag("supabase_test_btn"),
                    ) {
                        Text("Test Link", maxLines = 1)
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                    OutlinedButton(
                        onClick = onRestoreFromSupabase,
                        enabled = isAdmin && !supabaseStatus.isSyncing,
                        modifier = Modifier.weight(1f).testTag("supabase_restore_btn"),
                    ) {
                        Text("Pull From Cloud", maxLines = 1)
                    }
                    OutlinedButton(
                        onClick = {
                            val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                            cm.setPrimaryClip(ClipData.newPlainText("Supabase SQL Schema", SupabaseSyncManager.SUPABASE_SCHEMA_SQL))
                            onNotify("SQL schema copied — paste into Supabase SQL Editor.")
                        },
                        modifier = Modifier.weight(1f).testTag("supabase_copy_sql_btn"),
                    ) {
                        Icon(Icons.Outlined.ContentCopy, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("Copy SQL", maxLines = 1)
                    }
                }
            }
        }

        InfoBanner(stringResource(R.string.local_storage_notice))

        Card(
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        ) {
            Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text("Offline Database Backup & Restore", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                Button(
                    onClick = { exportJsonLauncher.launch("arpan_patho_lab_backup_${System.currentTimeMillis()}.json") },
                    enabled = isAdmin,
                    modifier = Modifier.fillMaxWidth().testTag("export_backup_btn"),
                ) {
                    Icon(Icons.Outlined.Backup, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("Export Full Database Backup (.json)")
                }
                OutlinedButton(
                    onClick = { restoreJsonLauncher.launch(arrayOf("application/json", "text/plain")) },
                    enabled = isAdmin,
                    modifier = Modifier.fillMaxWidth().testTag("restore_backup_btn"),
                ) {
                    Icon(Icons.Outlined.Restore, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("Import / Restore Backup (.json)")
                }
                OutlinedButton(
                    onClick = { exportCsvLauncher.launch("arpan_patients_${System.currentTimeMillis()}.csv") },
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Icon(Icons.Outlined.Download, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("Download Patient Records (.csv)")
                }
                if (!isAdmin) {
                    Text("Full database export/restore is restricted to Administrator accounts.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }

        Card(
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        ) {
            Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Outlined.Link, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("Direct Workspace Access Links", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                }
                Text(
                    "Deep links always enforce Master Lock and Role-Based Login authentication before opening any workspace.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                PortalRoute.entries.forEach { route ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(route.label, style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.SemiBold)
                            Text(route.uriString, style = LabMonoTextStyle, color = MaterialTheme.colorScheme.primary)
                        }
                        IconButton(onClick = {
                            val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                            cm.setPrimaryClip(ClipData.newPlainText(route.label, route.uriString))
                            onNotify("Copied ${route.uriString}")
                        }) {
                            Icon(Icons.Outlined.ContentCopy, contentDescription = "Copy ${route.label} link", modifier = Modifier.size(18.dp))
                        }
                    }
                }
            }
        }

        Card(
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        ) {
            Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text("Quick Guide • Offline & Access", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                Text("• Offline Operation: All patients, tests, reports, bills, calculators, PDFs, and logins work with zero internet.", style = MaterialTheme.typography.bodySmall)
                Text("• Admin Switching: Authenticated administrators can switch saved sessions in one tap without re-entering passwords.", style = MaterialTheme.typography.bodySmall)
                Text("• Backup Routine: Export a .json backup periodically to transfer records between devices or keep an off-device copy.", style = MaterialTheme.typography.bodySmall)
                Text("• Staff Permissions: Assign any combination of 11 permissions per staff member inside Accounts & Staff.", style = MaterialTheme.typography.bodySmall)
                NeutralPill("Local SQLite • PBKDF2-HMAC-SHA256")
            }
        }
    }
}
