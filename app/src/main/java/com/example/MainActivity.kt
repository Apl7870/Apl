package com.example

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.cloud.SupabaseStatusState
import com.example.cloud.SupabaseSyncManager
import com.example.data.PortalRoute
import com.example.ui.MainViewModel
import com.example.ui.screens.ArpanWebWorkspaceScreen
import com.example.ui.screens.AuthScreen
import com.example.ui.screens.MasterLockScreen
import com.example.ui.screens.ToolsAdminHubScreen
import com.example.ui.theme.ArpanLabTheme
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import org.json.JSONObject
import kotlin.coroutines.resume

class MainActivity : ComponentActivity() {
    private val viewModel: MainViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        parseDeepLink(intent)

        setContent {
            val auth by viewModel.authState.collectAsStateWithLifecycle()
            val settings by viewModel.labSettings.collectAsStateWithLifecycle()
            val accounts by viewModel.accounts.collectAsStateWithLifecycle()
            val savedAdmins by viewModel.savedAdminSessions.collectAsStateWithLifecycle()
            val catalog by viewModel.testCatalog.collectAsStateWithLifecycle()

            var showManageOverlay by rememberSaveable { mutableStateOf(false) }
            var toolsSection by rememberSaveable { mutableStateOf("ACCOUNTS") }
            val snackbarHostState = remember { SnackbarHostState() }

            // Live WebView localStorage backup/restore bridge functions
            var exportWebStorageFn by remember { mutableStateOf<(((String) -> Unit) -> Unit)?>(null) }
            var importWebStorageFn by remember { mutableStateOf<((String, (Int) -> Unit) -> Unit)?>(null) }
            val appScope = rememberCoroutineScope()
            var supabaseStatus by remember {
                mutableStateOf(
                    SupabaseStatusState(
                        isConfigured = SupabaseSyncManager.isConfigured(),
                        statusText = if (SupabaseSyncManager.isConfigured()) {
                            "Ready to sync all patients, reports, referral doctors & bills."
                        } else {
                            "Waiting for SUPABASE_URL & SUPABASE_PUBLISHABLE_KEY in Secrets panel."
                        },
                    )
                )
            }

            fun runCloudSync(manual: Boolean, activeName: String, labName: String) {
                if (!SupabaseSyncManager.isConfigured()) {
                    if (manual) {
                        viewModel.postError("Configure SUPABASE_URL & SUPABASE_PUBLISHABLE_KEY in the AI Studio Secrets panel first.")
                    }
                    return
                }
                if (supabaseStatus.isSyncing) return
                supabaseStatus = supabaseStatus.copy(isSyncing = true, lastError = null, statusText = "Syncing to Supabase…")
                appScope.launch {
                    val webJson = suspendCancellableCoroutine { cont ->
                        val fn = exportWebStorageFn
                        if (fn == null) cont.resume("{}") else fn { data -> if (cont.isActive) cont.resume(data) }
                    }
                    val nativeJson = viewModel.exportBackupJson()
                    val res = SupabaseSyncManager.pushWorkspaceData(
                        context = this@MainActivity,
                        webLocalStorageJson = webJson,
                        activeUserName = activeName,
                        labName = labName,
                        nativeBackupJson = nativeJson,
                    )
                    res.fold(
                        onSuccess = { summary ->
                            supabaseStatus = supabaseStatus.copy(
                                isSyncing = false,
                                lastSyncedAtMs = summary.syncedAtEpochMs,
                                lastSummary = summary,
                                lastError = null,
                                statusText = "Synced ${summary.patientsCount} patients, ${summary.reportsCount} reports, ${summary.doctorsCount} doctors, ${summary.billsCount} bills.",
                            )
                            if (manual) viewModel.postMessage("Synced complete lab data to Supabase!")
                        },
                        onFailure = { e ->
                            supabaseStatus = supabaseStatus.copy(
                                isSyncing = false,
                                lastError = e.message,
                                statusText = "Cloud sync paused — local data is safe.",
                            )
                            if (manual) viewModel.postError(e.message ?: "Supabase sync failed.")
                        },
                    )
                }
            }

            LaunchedEffect(auth.statusMessage, auth.errorMessage) {
                val msg = auth.statusMessage ?: auth.errorMessage
                if (!msg.isNullOrBlank() && auth.activeAccount != null) {
                    snackbarHostState.showSnackbar(msg)
                    viewModel.clearMessages()
                }
            }

            // Close manage overlay automatically if user logs out or locks app
            LaunchedEffect(auth.activeAccount, auth.isMasterUnlocked) {
                if (!auth.isMasterUnlocked || auth.activeAccount == null) {
                    showManageOverlay = false
                }
            }

            ArpanLabTheme(darkTheme = auth.darkModeEnabled) {
                Scaffold(
                    snackbarHost = { SnackbarHost(snackbarHostState) },
                    containerColor = Color.Transparent,
                ) { _ ->
                    when {
                        !auth.isInitialized -> {
                            Box(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .safeDrawingPadding(),
                                contentAlignment = Alignment.Center,
                            ) {
                                CircularProgressIndicator()
                            }
                        }

                        // 1. Always enforce Master Password Security Gate first
                        !auth.isMasterUnlocked -> {
                            MasterLockScreen(
                                labName = settings.labName,
                                isBusy = auth.isBusy,
                                errorMessage = auth.errorMessage,
                                onUnlock = viewModel::unlockMaster,
                            )
                        }

                        // 2. Enforce Account Setup / Admin / Staff Login Portal
                        auth.activeAccount == null -> {
                            AuthScreen(
                                labName = settings.labName,
                                authState = auth,
                                savedAdminSessions = savedAdmins,
                                onPortalChanged = viewModel::setPortalRoute,
                                onCreateOwner = viewModel::createInitialOwnerAdmin,
                                onLogin = viewModel::login,
                                onSwitchSavedSession = viewModel::switchToSavedAccount,
                                onRemoveSavedSession = viewModel::removeSavedSession,
                                onRecoverPassword = viewModel::recoverPassword,
                                onLockApp = viewModel::lockApplication,
                            )
                        }

                        // 3. EXACT Original ARPAN PATHO LAB HTML Workspace + non-destructive Admin/Account Overlay
                        else -> {
                            val activeAcct = auth.activeAccount!!
                            Box(modifier = Modifier.fillMaxSize()) {
                                ArpanWebWorkspaceScreen(
                                    activeAccount = activeAcct,
                                    savedAdmins = savedAdmins.filter { it.second.id != activeAcct.id },
                                    onOpenAdminSheet = {
                                        toolsSection = "ACCOUNTS"
                                        showManageOverlay = true
                                    },
                                    onSwitchAccount = viewModel::switchToSavedAccount,
                                    onLockApp = viewModel::lockApplication,
                                    onLogout = { viewModel.logout(it) },
                                    onNotify = viewModel::postMessage,
                                    onRegisterStorageBridge = { exp, imp ->
                                        exportWebStorageFn = exp
                                        importWebStorageFn = imp
                                    },
                                    onWorkspaceDataChanged = {
                                        runCloudSync(manual = false, activeName = activeAcct.fullName, labName = settings.labName)
                                    },
                                    onOpenCloudSync = {
                                        toolsSection = "BACKUP"
                                        showManageOverlay = true
                                    },
                                    isSupabaseSyncing = supabaseStatus.isSyncing,
                                )

                                AnimatedVisibility(
                                    visible = showManageOverlay,
                                    enter = fadeIn(),
                                    exit = fadeOut(),
                                ) {
                                    BackHandler { showManageOverlay = false }
                                    ManageOverlayScaffold(
                                        title = if (activeAcct.roleEnum.isAdminLike) {
                                            "Accounts, Staff & Backup"
                                        } else {
                                            "My Account & Backup"
                                        },
                                        onClose = { showManageOverlay = false },
                                    ) {
                                        ToolsAdminHubScreen(
                                            activeSection = toolsSection,
                                            onSectionChange = { toolsSection = it },
                                            activeAccount = activeAcct,
                                            allAccounts = accounts,
                                            savedAdminSessions = savedAdmins,
                                            catalog = catalog,
                                            labSettings = settings,
                                            darkModeEnabled = auth.darkModeEnabled,
                                            onToggleDarkMode = viewModel::toggleDarkMode,
                                            onSaveTest = viewModel::saveTest,
                                            onDeleteTest = viewModel::deleteTest,
                                            onSaveLabSettings = viewModel::saveLabSettings,
                                            onAddAccount = viewModel::addAccount,
                                            onUpdateProfile = viewModel::updateProfile,
                                            onUpdateStaffPermissions = viewModel::updateStaffPermissions,
                                            onSetAccountActive = viewModel::setAccountActive,
                                            onDeleteAccount = viewModel::deleteAccount,
                                            onChangePassword = viewModel::changePassword,
                                            onAdminResetPassword = viewModel::adminResetPassword,
                                            onRevokeSessions = viewModel::revokeUserSessions,
                                            onSwitchSavedSession = { token ->
                                                viewModel.switchToSavedAccount(token)
                                                showManageOverlay = false
                                            },
                                            onChangeMasterPassword = viewModel::changeMasterPassword,
                                            onLockApp = {
                                                showManageOverlay = false
                                                viewModel.lockApplication()
                                            },
                                            onLogout = { keepSaved ->
                                                showManageOverlay = false
                                                viewModel.logout(keepSaved)
                                            },
                                            onExportBackupJson = {
                                                val baseJson = viewModel.exportBackupJson()
                                                val webJson = suspendCancellableCoroutine { cont ->
                                                    val fn = exportWebStorageFn
                                                    if (fn == null) {
                                                        cont.resume("{}")
                                                    } else {
                                                        fn { data -> if (cont.isActive) cont.resume(data) }
                                                    }
                                                }
                                                try {
                                                    val obj = JSONObject(baseJson)
                                                    obj.put("webLocalStorage", JSONObject(webJson))
                                                    obj.toString(2)
                                                } catch (_: Exception) {
                                                    baseJson
                                                }
                                            },
                                            onExportPatientsCsv = viewModel::exportPatientsCsv,
                                            onRestoreBackupJson = { json, onDone ->
                                                val webPayload = try {
                                                    JSONObject(json).optJSONObject("webLocalStorage")?.toString()
                                                } catch (_: Exception) {
                                                    null
                                                }
                                                viewModel.restoreBackupJson(json) { res ->
                                                    res.fold(
                                                        onSuccess = { msg ->
                                                            if (!webPayload.isNullOrBlank() && importWebStorageFn != null) {
                                                                importWebStorageFn?.invoke(webPayload) { count ->
                                                                    onDone(Result.success("$msg + $count workspace entries restored."))
                                                                }
                                                            } else {
                                                                onDone(Result.success(msg))
                                                            }
                                                        },
                                                        onFailure = { onDone(Result.failure(it)) },
                                                    )
                                                }
                                            },
                                            onNotify = viewModel::postMessage,
                                            onError = viewModel::postError,
                                            supabaseStatus = supabaseStatus,
                                            onTestSupabase = {
                                                appScope.launch {
                                                    supabaseStatus = supabaseStatus.copy(isSyncing = true, lastError = null)
                                                    SupabaseSyncManager.testConnection().fold(
                                                        onSuccess = { msg ->
                                                            supabaseStatus = supabaseStatus.copy(isSyncing = false, statusText = msg)
                                                            viewModel.postMessage(msg)
                                                        },
                                                        onFailure = { e ->
                                                            supabaseStatus = supabaseStatus.copy(isSyncing = false, lastError = e.message)
                                                            viewModel.postError(e.message ?: "Connection test failed.")
                                                        },
                                                    )
                                                }
                                            },
                                            onSyncToSupabaseNow = {
                                                runCloudSync(manual = true, activeName = activeAcct.fullName, labName = settings.labName)
                                            },
                                            onRestoreFromSupabase = {
                                                appScope.launch {
                                                    supabaseStatus = supabaseStatus.copy(isSyncing = true, lastError = null)
                                                    SupabaseSyncManager.pullLatestSnapshot().fold(
                                                        onSuccess = { payload ->
                                                            val webPayload = payload.optJSONObject("webLocalStorage")?.toString()
                                                            val nativePayload = payload.optJSONObject("nativeDatabase")?.toString()
                                                            if (!nativePayload.isNullOrBlank()) {
                                                                viewModel.restoreBackupJson(nativePayload) { }
                                                            }
                                                            if (!webPayload.isNullOrBlank() && importWebStorageFn != null) {
                                                                importWebStorageFn?.invoke(webPayload) { count ->
                                                                    supabaseStatus = supabaseStatus.copy(
                                                                        isSyncing = false,
                                                                        statusText = "Restored $count workspace entries from Supabase.",
                                                                    )
                                                                    viewModel.postMessage("Restored $count entries from Supabase!")
                                                                    showManageOverlay = false
                                                                }
                                                            } else {
                                                                supabaseStatus = supabaseStatus.copy(isSyncing = false, statusText = "No web workspace data in snapshot.")
                                                            }
                                                        },
                                                        onFailure = { e ->
                                                            supabaseStatus = supabaseStatus.copy(isSyncing = false, lastError = e.message)
                                                            viewModel.postError(e.message ?: "Restore failed.")
                                                        },
                                                    )
                                                }
                                            },
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        parseDeepLink(intent)
    }

    private fun parseDeepLink(intent: Intent?) {
        val uri = intent?.data ?: return
        if (uri.scheme != "arpanlab") return
        val host = uri.host.orEmpty()
        val path = uri.path.orEmpty()
        val portal = when {
            host == "admin" && path.startsWith("/workspace") -> PortalRoute.ADMIN_WORKSPACE
            host == "admin" -> PortalRoute.ADMIN_LOGIN
            host == "staff" && path.startsWith("/workspace") -> PortalRoute.STAFF_WORKSPACE
            host == "staff" -> PortalRoute.STAFF_LOGIN
            else -> PortalRoute.MAIN_LOGIN
        }
        viewModel.handleIncomingDeepLink(portal)
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ManageOverlayScaffold(
    title: String,
    onClose: () -> Unit,
    content: @Composable () -> Unit,
) {
    Surface(
        modifier = Modifier.fillMaxSize(),
        color = MaterialTheme.colorScheme.background,
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .safeDrawingPadding(),
        ) {
            TopAppBar(
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = Color(0xFF0B3B7A),
                    titleContentColor = Color.White,
                    navigationIconContentColor = Color.White,
                ),
                navigationIcon = {
                    IconButton(
                        onClick = onClose,
                        modifier = Modifier.testTag("manage_back_to_workspace_btn"),
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Outlined.ArrowBack,
                            contentDescription = "Back to ARPAN PATHO LAB workspace",
                        )
                    }
                },
                title = {
                    Text(
                        text = title,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                    )
                },
            )
            Box(modifier = Modifier.weight(1f)) {
                content()
            }
        }
    }
}
