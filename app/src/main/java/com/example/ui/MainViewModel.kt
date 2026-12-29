package com.example.ui

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.ArpanLabApplication
import com.example.data.AccountEntity
import com.example.data.AccountRole
import com.example.data.BillingRecordEntity
import com.example.data.LabPermission
import com.example.data.LabReportEntity
import com.example.data.LabSettingsEntity
import com.example.data.PatientEntity
import com.example.data.PortalRoute
import com.example.data.ReportStatus
import com.example.data.SavedSessionEntity
import com.example.data.TestCatalogEntity
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

enum class WorkspaceTab(val label: String) {
    DASHBOARD("Dashboard"),
    PATIENTS("Patients"),
    REPORTS("Reports"),
    BILLING("Billing"),
    HUB("Tools & Admin"),
}

data class AuthUiState(
    val isInitialized: Boolean = false,
    val isMasterUnlocked: Boolean = false,
    val hasAnyAdminAccount: Boolean = false,
    val activeAccount: AccountEntity? = null,
    val activeSessionToken: String? = null,
    val requestedPortal: PortalRoute = PortalRoute.MAIN_LOGIN,
    val darkModeEnabled: Boolean = false,
    val errorMessage: String? = null,
    val statusMessage: String? = null,
    val isBusy: Boolean = false,
)

class MainViewModel(application: Application) : AndroidViewModel(application) {
    private val repo = (application as ArpanLabApplication).container.repository
    private val secPrefs = repo.securityPrefs

    private val _authState = MutableStateFlow(AuthUiState())
    val authState: StateFlow<AuthUiState> = _authState.asStateFlow()

    private val _currentTab = MutableStateFlow(WorkspaceTab.DASHBOARD)
    val currentTab: StateFlow<WorkspaceTab> = _currentTab.asStateFlow()

    private val _selectedReportForPreview = MutableStateFlow<LabReportEntity?>(null)
    val selectedReportForPreview: StateFlow<LabReportEntity?> = _selectedReportForPreview.asStateFlow()

    val accounts: StateFlow<List<AccountEntity>> = repo.accountsFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val validSessions: StateFlow<List<SavedSessionEntity>> = repo.observeValidSessions()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val patients: StateFlow<List<PatientEntity>> = repo.patientsFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val testCatalog: StateFlow<List<TestCatalogEntity>> = repo.testCatalogFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val reports: StateFlow<List<LabReportEntity>> = repo.reportsFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val bills: StateFlow<List<BillingRecordEntity>> = repo.billsFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val labSettings: StateFlow<LabSettingsEntity> = repo.labSettingsFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), LabSettingsEntity())

    val savedAdminSessions: StateFlow<List<Pair<SavedSessionEntity, AccountEntity>>> =
        combine(validSessions, accounts) { sessions, accts ->
            val byId = accts.associateBy { it.id }
            sessions.mapNotNull { s ->
                val a = byId[s.accountId]
                if (a != null && a.isActive && a.roleEnum.isAdminLike) s to a else null
            }.distinctBy { it.second.id }
        }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    init {
        viewModelScope.launch {
            repo.ensureSeeded()
            val secState = secPrefs.stateFlow.first()
            val hasAdmin = repo.hasAnyAdminAccount()
            val restoredAccount = if (secState.isMasterUnlocked) {
                repo.restoreActiveSession(secState.activeSessionToken)
            } else {
                null
            }
            val portal = PortalRoute.entries.find { it.name == secState.lastPortalMode } ?: PortalRoute.MAIN_LOGIN
            _authState.value = AuthUiState(
                isInitialized = true,
                isMasterUnlocked = secState.isMasterUnlocked,
                hasAnyAdminAccount = hasAdmin,
                activeAccount = restoredAccount,
                activeSessionToken = if (restoredAccount != null) secState.activeSessionToken else null,
                requestedPortal = portal,
                darkModeEnabled = secState.darkModeEnabled,
            )
            // Keep activeAccount live-updated if edited or deactivated
            repo.accountsFlow.collect { list ->
                val current = _authState.value.activeAccount
                if (current != null) {
                    val fresh = list.find { it.id == current.id }
                    if (fresh == null || !fresh.isActive) {
                        _authState.value = _authState.value.copy(
                            activeAccount = null,
                            activeSessionToken = null,
                            errorMessage = "Active account was deactivated or removed.",
                        )
                    } else if (fresh != current) {
                        _authState.value = _authState.value.copy(activeAccount = fresh)
                    }
                }
                _authState.value = _authState.value.copy(
                    hasAnyAdminAccount = list.any { it.roleEnum.isAdminLike }
                )
            }
        }
    }

    fun handleIncomingDeepLink(portal: PortalRoute) {
        viewModelScope.launch {
            secPrefs.setLastPortalMode(portal.name)
            val current = _authState.value
            // Direct links ALWAYS enforce master lock and role-based auth!
            val active = current.activeAccount
            if (current.isMasterUnlocked && active != null) {
                when (portal) {
                    PortalRoute.ADMIN_WORKSPACE, PortalRoute.ADMIN_LOGIN -> {
                        if (active.roleEnum.isAdminLike) {
                            _currentTab.value = WorkspaceTab.DASHBOARD
                            _authState.value = current.copy(requestedPortal = portal, statusMessage = "Authenticated Admin Workspace")
                        } else {
                            // Staff cannot bypass into admin workspace
                            _authState.value = current.copy(
                                requestedPortal = PortalRoute.ADMIN_LOGIN,
                                errorMessage = "Administrator login required for ${portal.routePath}.",
                            )
                        }
                    }
                    PortalRoute.STAFF_WORKSPACE, PortalRoute.STAFF_LOGIN -> {
                        _currentTab.value = WorkspaceTab.DASHBOARD
                        _authState.value = current.copy(requestedPortal = portal)
                    }
                    PortalRoute.MAIN_LOGIN -> {
                        _authState.value = current.copy(requestedPortal = portal)
                    }
                }
            } else {
                _authState.value = current.copy(requestedPortal = portal)
            }
        }
    }

    fun setPortalRoute(portal: PortalRoute) {
        viewModelScope.launch {
            secPrefs.setLastPortalMode(portal.name)
            _authState.value = _authState.value.copy(requestedPortal = portal, errorMessage = null)
        }
    }

    fun clearMessages() {
        _authState.value = _authState.value.copy(errorMessage = null, statusMessage = null)
    }

    fun postMessage(msg: String) {
        _authState.value = _authState.value.copy(statusMessage = msg, errorMessage = null)
    }

    fun postError(err: String) {
        _authState.value = _authState.value.copy(errorMessage = err, statusMessage = null)
    }

    fun selectTab(tab: WorkspaceTab) {
        _currentTab.value = tab
    }

    fun openReportPreview(report: LabReportEntity?) {
        _selectedReportForPreview.value = report
    }

    fun toggleDarkMode(enabled: Boolean) {
        viewModelScope.launch {
            secPrefs.setDarkMode(enabled)
            _authState.value = _authState.value.copy(darkModeEnabled = enabled)
        }
    }

    fun unlockMaster(password: String) {
        viewModelScope.launch {
            _authState.value = _authState.value.copy(isBusy = true, errorMessage = null)
            val result = secPrefs.verifyAndUnlockMaster(password)
            val hasAdmin = repo.hasAnyAdminAccount()
            _authState.value = if (result.isSuccess) {
                _authState.value.copy(
                    isBusy = false,
                    isMasterUnlocked = true,
                    hasAnyAdminAccount = hasAdmin,
                    errorMessage = null,
                    statusMessage = "Security Gate unlocked.",
                )
            } else {
                _authState.value.copy(
                    isBusy = false,
                    errorMessage = result.exceptionOrNull()?.message ?: "Incorrect master password.",
                )
            }
        }
    }

    fun lockApplication() {
        viewModelScope.launch {
            secPrefs.lockApp()
            _selectedReportForPreview.value = null
            _authState.value = _authState.value.copy(
                isMasterUnlocked = false,
                activeAccount = null,
                activeSessionToken = null,
                statusMessage = "Application locked securely.",
            )
        }
    }

    fun changeMasterPassword(current: String, newPw: String, onDone: (Result<Unit>) -> Unit) {
        viewModelScope.launch {
            val res = secPrefs.changeMasterPassword(current, newPw)
            onDone(res)
        }
    }

    fun createInitialOwnerAdmin(
        username: String,
        password: String,
        fullName: String,
        email: String,
        phone: String,
        recoveryQuestion: String,
        recoveryAnswer: String,
    ) {
        viewModelScope.launch {
            _authState.value = _authState.value.copy(isBusy = true, errorMessage = null)
            val res = repo.createInitialOwnerAdmin(username, password, fullName, email, phone, recoveryQuestion, recoveryAnswer)
            res.fold(
                onSuccess = { account ->
                    val token = secPrefs.stateFlow.first().activeSessionToken
                    _currentTab.value = WorkspaceTab.DASHBOARD
                    _authState.value = _authState.value.copy(
                        isBusy = false,
                        hasAnyAdminAccount = true,
                        activeAccount = account,
                        activeSessionToken = token,
                        statusMessage = "Welcome, ${account.fullName}. Owner account created.",
                    )
                },
                onFailure = { e ->
                    _authState.value = _authState.value.copy(
                        isBusy = false,
                        errorMessage = e.message ?: "Could not create administrator account.",
                    )
                }
            )
        }
    }

    fun login(username: String, password: String, adminOnly: Boolean) {
        viewModelScope.launch {
            _authState.value = _authState.value.copy(isBusy = true, errorMessage = null)
            val res = repo.login(username, password, requiredAdminPortal = if (adminOnly) true else null)
            res.fold(
                onSuccess = { account ->
                    val token = secPrefs.stateFlow.first().activeSessionToken
                    _currentTab.value = if (account.hasPermission(LabPermission.DASHBOARD_ACCESS)) {
                        WorkspaceTab.DASHBOARD
                    } else {
                        WorkspaceTab.PATIENTS
                    }
                    _authState.value = _authState.value.copy(
                        isBusy = false,
                        activeAccount = account,
                        activeSessionToken = token,
                        statusMessage = "Signed in as ${account.fullName} (${account.roleEnum.label}).",
                    )
                },
                onFailure = { e ->
                    _authState.value = _authState.value.copy(
                        isBusy = false,
                        errorMessage = e.message ?: "Login failed.",
                    )
                }
            )
        }
    }

    fun switchToSavedAccount(sessionToken: String) {
        viewModelScope.launch {
            val res = repo.switchToSavedSession(sessionToken)
            res.fold(
                onSuccess = { account ->
                    _selectedReportForPreview.value = null
                    _currentTab.value = WorkspaceTab.DASHBOARD
                    _authState.value = _authState.value.copy(
                        activeAccount = account,
                        activeSessionToken = sessionToken,
                        statusMessage = "Switched to ${account.fullName} (${account.roleEnum.label}).",
                    )
                },
                onFailure = { e ->
                    postError(e.message ?: "Failed to switch account.")
                }
            )
        }
    }

    fun removeSavedSession(sessionToken: String) {
        viewModelScope.launch {
            repo.removeSavedSession(sessionToken)
            postMessage("Saved session removed.")
        }
    }

    fun logout(keepSavedForSwitch: Boolean = false) {
        viewModelScope.launch {
            repo.logoutCurrentSession(_authState.value.activeSessionToken, keepSavedForSwitch)
            _selectedReportForPreview.value = null
            _authState.value = _authState.value.copy(
                activeAccount = null,
                activeSessionToken = null,
                statusMessage = if (keepSavedForSwitch) "Signed out (session saved for quick switch)." else "Logged out.",
            )
        }
    }

    fun recoverPassword(
        username: String,
        masterPassword: String,
        recoveryAnswer: String,
        newPassword: String,
        onDone: (Result<Unit>) -> Unit,
    ) {
        viewModelScope.launch {
            val res = repo.recoverPassword(username, masterPassword, recoveryAnswer, newPassword)
            onDone(res)
        }
    }

    // Account management
    fun addAccount(
        username: String,
        password: String,
        fullName: String,
        role: AccountRole,
        email: String,
        phone: String,
        designation: String,
        permissions: Set<LabPermission>,
        recoveryQuestion: String,
        recoveryAnswer: String,
        onDone: (Result<AccountEntity>) -> Unit,
    ) {
        viewModelScope.launch {
            val res = repo.addAdminOrStaffAccount(
                username, password, fullName, role, email, phone, designation, permissions, recoveryQuestion, recoveryAnswer
            )
            onDone(res)
        }
    }

    fun updateProfile(account: AccountEntity, fullName: String, email: String, phone: String, designation: String) {
        viewModelScope.launch {
            val updated = repo.updateAccountProfile(account, fullName, email, phone, designation)
            if (_authState.value.activeAccount?.id == updated.id) {
                _authState.value = _authState.value.copy(activeAccount = updated)
            }
            postMessage("Profile updated.")
        }
    }

    fun updateStaffPermissions(account: AccountEntity, perms: Set<LabPermission>) {
        viewModelScope.launch {
            repo.updateStaffPermissions(account, perms)
            postMessage("Permissions updated for ${account.fullName}.")
        }
    }

    fun setAccountActive(account: AccountEntity, active: Boolean) {
        viewModelScope.launch {
            repo.setAccountActive(account, active)
            postMessage("${account.fullName} ${if (active) "activated" else "deactivated"}.")
        }
    }

    fun deleteAccount(account: AccountEntity) {
        viewModelScope.launch {
            val res = repo.deleteAccount(account)
            res.fold(
                onSuccess = { postMessage("Account removed.") },
                onFailure = { postError(it.message ?: "Unable to remove account.") }
            )
        }
    }

    fun changePassword(account: AccountEntity, current: String, newPw: String, onDone: (Result<AccountEntity>) -> Unit) {
        viewModelScope.launch {
            val res = repo.changeAccountPassword(account, current, newPw)
            onDone(res)
        }
    }

    fun adminResetPassword(account: AccountEntity, newPw: String, onDone: (Result<Unit>) -> Unit) {
        viewModelScope.launch {
            onDone(repo.adminResetAccountPassword(account, newPw))
        }
    }

    fun revokeUserSessions(accountId: Long) {
        viewModelScope.launch {
            repo.revokeSessionsForAccount(accountId)
            postMessage("Active sessions revoked.")
        }
    }

    // Domain CRUD
    fun savePatient(patient: PatientEntity, onSaved: (Long) -> Unit = {}) {
        viewModelScope.launch {
            val id = repo.savePatient(patient.copy(createdByAccountId = _authState.value.activeAccount?.id ?: 0L))
            postMessage("Patient record saved.")
            onSaved(id)
        }
    }

    fun deletePatient(patient: PatientEntity) {
        viewModelScope.launch {
            repo.deletePatient(patient)
            postMessage("Patient deleted.")
        }
    }

    fun saveTest(test: TestCatalogEntity) {
        viewModelScope.launch {
            repo.saveTest(test)
            postMessage("Test catalog updated.")
        }
    }

    fun deleteTest(test: TestCatalogEntity) {
        viewModelScope.launch {
            repo.deleteTest(test)
            postMessage("Test removed from catalog.")
        }
    }

    fun saveReport(report: LabReportEntity, openPreviewAfter: Boolean = false) {
        viewModelScope.launch {
            val id = repo.saveReport(report.copy(createdByAccountId = _authState.value.activeAccount?.id ?: 0L))
            postMessage("Laboratory report saved.")
            if (openPreviewAfter) {
                val saved = reports.value.find { it.id == id } ?: report.copy(id = id)
                _selectedReportForPreview.value = saved
            }
        }
    }

    fun updateReportStatus(report: LabReportEntity, status: ReportStatus) {
        viewModelScope.launch {
            val verifier = _authState.value.activeAccount?.fullName ?: labSettings.value.pathologistName
            repo.updateReportStatus(report, status, verifier)
            if (_selectedReportForPreview.value?.id == report.id) {
                _selectedReportForPreview.value = report.copy(status = status.name, verifiedByName = verifier)
            }
            postMessage("Report marked ${status.displayName}.")
        }
    }

    fun deleteReport(report: LabReportEntity) {
        viewModelScope.launch {
            repo.deleteReport(report)
            if (_selectedReportForPreview.value?.id == report.id) {
                _selectedReportForPreview.value = null
            }
            postMessage("Report deleted.")
        }
    }

    fun saveBill(bill: BillingRecordEntity) {
        viewModelScope.launch {
            repo.saveBill(bill.copy(createdByAccountId = _authState.value.activeAccount?.id ?: 0L))
            postMessage("Invoice saved.")
        }
    }

    fun deleteBill(bill: BillingRecordEntity) {
        viewModelScope.launch {
            repo.deleteBill(bill)
            postMessage("Invoice deleted.")
        }
    }

    fun saveLabSettings(settings: LabSettingsEntity) {
        viewModelScope.launch {
            repo.saveLabSettings(settings)
            postMessage("Laboratory settings saved.")
        }
    }

    suspend fun exportBackupJson(): String = repo.exportFullBackupJson()
    suspend fun exportPatientsCsv(): String = repo.exportPatientsCsv()
    fun restoreBackupJson(json: String, onDone: (Result<String>) -> Unit) {
        viewModelScope.launch {
            val res = repo.importBackupJson(json)
            onDone(res)
        }
    }
}
