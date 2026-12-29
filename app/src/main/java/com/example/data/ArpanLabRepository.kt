package com.example.data

import com.example.security.SecurityCrypto
import com.example.security.SecurityPreferences
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import org.json.JSONArray
import org.json.JSONObject
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

class ArpanLabRepository(
    private val dao: ArpanLabDao,
    val securityPrefs: SecurityPreferences,
) {
    val accountsFlow: Flow<List<AccountEntity>> = dao.observeAllAccounts()
    val patientsFlow: Flow<List<PatientEntity>> = dao.observeAllPatients()
    val testCatalogFlow: Flow<List<TestCatalogEntity>> = dao.observeTestCatalog()
    val reportsFlow: Flow<List<LabReportEntity>> = dao.observeAllReports()
    val billsFlow: Flow<List<BillingRecordEntity>> = dao.observeAllBills()
    val labSettingsFlow: Flow<LabSettingsEntity> = dao.observeLabSettings().map { it ?: LabSettingsEntity() }

    fun observeValidSessions(): Flow<List<SavedSessionEntity>> =
        dao.observeValidSessions(System.currentTimeMillis())

    suspend fun ensureSeeded() {
        if (dao.countTests() == 0) {
            dao.insertAllTests(ArpanLabDatabase.defaultTestCatalog)
        }
        if (dao.getLabSettingsOnce() == null) {
            dao.upsertLabSettings(LabSettingsEntity())
        }
        dao.deleteExpiredSessions(System.currentTimeMillis())
    }

    suspend fun hasAnyAdminAccount(): Boolean = dao.countAdminAccounts() > 0

    suspend fun getAccountById(id: Long): AccountEntity? = dao.findAccountById(id)

    suspend fun restoreActiveSession(token: String?): AccountEntity? {
        if (token.isNullOrBlank()) return null
        val now = System.currentTimeMillis()
        dao.deleteExpiredSessions(now)
        val session = dao.findSession(token) ?: return null
        if (session.expiresAt <= now) {
            dao.deleteSession(token)
            return null
        }
        val account = dao.findAccountById(session.accountId) ?: return null
        if (!account.isActive) {
            dao.deleteSession(token)
            return null
        }
        dao.upsertSession(session.copy(lastUsedAt = now))
        return account
    }

    suspend fun createInitialOwnerAdmin(
        username: String,
        password: String,
        fullName: String,
        email: String,
        phone: String,
        recoveryQuestion: String,
        recoveryAnswer: String,
    ): Result<AccountEntity> {
        val cleanUser = username.trim()
        if (cleanUser.length < 3) return Result.failure(IllegalArgumentException("Username must be at least 3 characters."))
        if (password.length < 6) return Result.failure(IllegalArgumentException("Password must be at least 6 characters."))
        if (fullName.trim().isEmpty()) return Result.failure(IllegalArgumentException("Full name is required."))
        if (dao.findAccountByUsername(cleanUser) != null) {
            return Result.failure(IllegalArgumentException("Username already exists."))
        }
        val role = if (dao.countAdminAccounts() == 0) AccountRole.OWNER_ADMIN else AccountRole.ADMIN
        val pw = SecurityCrypto.hashSecret(password)
        val rec = if (recoveryAnswer.isNotBlank()) {
            SecurityCrypto.hashSecret(recoveryAnswer.trim().lowercase(Locale.ROOT))
        } else {
            SecurityCrypto.HashedSecret("", "")
        }
        val entity = AccountEntity(
            username = cleanUser,
            passwordHash = pw.hashHex,
            passwordSalt = pw.saltHex,
            fullName = fullName.trim(),
            role = role.name,
            email = email.trim(),
            phone = phone.trim(),
            designation = if (role == AccountRole.OWNER_ADMIN) "Laboratory Owner / Director" else "Administrator",
            isActive = true,
            permissionsCsv = LabPermission.serialize(LabPermission.entries.toSet()),
            recoveryQuestion = recoveryQuestion.trim().ifBlank { "Favorite laboratory instrument?" },
            recoveryAnswerHash = rec.hashHex,
            recoveryAnswerSalt = rec.saltHex,
            createdAt = System.currentTimeMillis(),
            lastLoginAt = System.currentTimeMillis(),
        )
        val id = dao.insertAccount(entity)
        val created = entity.copy(id = id)
        issueSession(created)
        return Result.success(created)
    }

    suspend fun login(
        username: String,
        password: String,
        requiredAdminPortal: Boolean? = null,
    ): Result<AccountEntity> {
        val account = dao.findAccountByUsername(username.trim())
            ?: return Result.failure(IllegalArgumentException("Invalid username or password."))
        if (!account.isActive) {
            return Result.failure(IllegalStateException("This account is deactivated. Contact the owner administrator."))
        }
        if (requiredAdminPortal == true && !account.roleEnum.isAdminLike) {
            return Result.failure(IllegalStateException("Staff accounts cannot sign in via the Administrator Portal."))
        }
        if (!SecurityCrypto.verifySecret(password, account.passwordHash, account.passwordSalt)) {
            return Result.failure(IllegalArgumentException("Invalid username or password."))
        }
        val updated = account.copy(lastLoginAt = System.currentTimeMillis())
        dao.updateAccount(updated)
        issueSession(updated)
        return Result.success(updated)
    }

    suspend fun issueSession(account: AccountEntity): String {
        val settings = dao.getLabSettingsOnce() ?: LabSettingsEntity()
        val now = System.currentTimeMillis()
        val ttlMs = settings.sessionTimeoutMinutes.coerceIn(15, 10_080) * 60_000L
        val token = SecurityCrypto.generateSessionToken()
        dao.upsertSession(
            SavedSessionEntity(
                sessionToken = token,
                accountId = account.id,
                role = account.role,
                createdAt = now,
                expiresAt = now + ttlMs,
                lastUsedAt = now,
            )
        )
        securityPrefs.setActiveSessionToken(token)
        return token
    }

    suspend fun switchToSavedSession(sessionToken: String): Result<AccountEntity> {
        val now = System.currentTimeMillis()
        val session = dao.findSession(sessionToken)
            ?: return Result.failure(IllegalStateException("Saved session expired or removed."))
        if (session.expiresAt <= now) {
            dao.deleteSession(sessionToken)
            return Result.failure(IllegalStateException("Saved session expired. Please sign in again."))
        }
        val account = dao.findAccountById(session.accountId)
            ?: return Result.failure(IllegalStateException("Account no longer exists."))
        if (!account.isActive) {
            dao.deleteSession(sessionToken)
            return Result.failure(IllegalStateException("This account has been deactivated."))
        }
        dao.upsertSession(session.copy(lastUsedAt = now))
        securityPrefs.setActiveSessionToken(sessionToken)
        return Result.success(account)
    }

    suspend fun removeSavedSession(sessionToken: String) {
        dao.deleteSession(sessionToken)
    }

    suspend fun revokeSessionsForAccount(accountId: Long) {
        dao.deleteSessionsForAccount(accountId)
    }

    suspend fun logoutCurrentSession(currentToken: String?, keepSavedForSwitch: Boolean) {
        if (!keepSavedForSwitch && !currentToken.isNullOrBlank()) {
            dao.deleteSession(currentToken)
        }
        securityPrefs.setActiveSessionToken(null)
    }

    suspend fun addAdminOrStaffAccount(
        username: String,
        password: String,
        fullName: String,
        role: AccountRole,
        email: String,
        phone: String,
        designation: String,
        permissions: Set<LabPermission>,
        recoveryQuestion: String = "Favorite laboratory instrument?",
        recoveryAnswer: String = "",
    ): Result<AccountEntity> {
        val cleanUser = username.trim()
        if (cleanUser.length < 3) return Result.failure(IllegalArgumentException("Username must be at least 3 characters."))
        if (password.length < 6) return Result.failure(IllegalArgumentException("Password must be at least 6 characters."))
        if (fullName.trim().isEmpty()) return Result.failure(IllegalArgumentException("Full name is required."))
        if (dao.findAccountByUsername(cleanUser) != null) {
            return Result.failure(IllegalArgumentException("Username '$cleanUser' is already taken."))
        }
        val pw = SecurityCrypto.hashSecret(password)
        val rec = if (recoveryAnswer.isNotBlank()) {
            SecurityCrypto.hashSecret(recoveryAnswer.trim().lowercase(Locale.ROOT))
        } else {
            SecurityCrypto.HashedSecret("", "")
        }
        val actualRole = if (role == AccountRole.OWNER_ADMIN) AccountRole.ADMIN else role
        val entity = AccountEntity(
            username = cleanUser,
            passwordHash = pw.hashHex,
            passwordSalt = pw.saltHex,
            fullName = fullName.trim(),
            role = actualRole.name,
            email = email.trim(),
            phone = phone.trim(),
            designation = designation.trim().ifBlank { actualRole.label },
            isActive = true,
            permissionsCsv = if (actualRole.isAdminLike) {
                LabPermission.serialize(LabPermission.entries.toSet())
            } else {
                LabPermission.serialize(permissions)
            },
            recoveryQuestion = recoveryQuestion.trim(),
            recoveryAnswerHash = rec.hashHex,
            recoveryAnswerSalt = rec.saltHex,
        )
        val id = dao.insertAccount(entity)
        return Result.success(entity.copy(id = id))
    }

    suspend fun updateAccountProfile(
        account: AccountEntity,
        fullName: String,
        email: String,
        phone: String,
        designation: String,
    ): AccountEntity {
        val updated = account.copy(
            fullName = fullName.trim().ifBlank { account.fullName },
            email = email.trim(),
            phone = phone.trim(),
            designation = designation.trim(),
        )
        dao.updateAccount(updated)
        return updated
    }

    suspend fun updateStaffPermissions(account: AccountEntity, permissions: Set<LabPermission>) {
        if (account.roleEnum == AccountRole.OWNER_ADMIN) return
        dao.updateAccount(account.copy(permissionsCsv = LabPermission.serialize(permissions)))
    }

    suspend fun setAccountActive(account: AccountEntity, active: Boolean) {
        if (account.roleEnum == AccountRole.OWNER_ADMIN) return
        dao.updateAccount(account.copy(isActive = active))
        if (!active) {
            dao.deleteSessionsForAccount(account.id)
        }
    }

    suspend fun deleteAccount(account: AccountEntity): Result<Unit> {
        if (account.roleEnum == AccountRole.OWNER_ADMIN) {
            return Result.failure(IllegalStateException("Owner Administrator account cannot be deleted."))
        }
        dao.deleteSessionsForAccount(account.id)
        dao.deleteAccount(account)
        return Result.success(Unit)
    }

    suspend fun changeAccountPassword(account: AccountEntity, currentPassword: String, newPassword: String): Result<AccountEntity> {
        if (newPassword.length < 6) return Result.failure(IllegalArgumentException("New password must be at least 6 characters."))
        if (!SecurityCrypto.verifySecret(currentPassword, account.passwordHash, account.passwordSalt)) {
            return Result.failure(IllegalArgumentException("Current password is incorrect."))
        }
        val hashed = SecurityCrypto.hashSecret(newPassword)
        val updated = account.copy(passwordHash = hashed.hashHex, passwordSalt = hashed.saltHex)
        dao.updateAccount(updated)
        return Result.success(updated)
    }

    suspend fun adminResetAccountPassword(account: AccountEntity, newPassword: String): Result<Unit> {
        if (newPassword.length < 6) return Result.failure(IllegalArgumentException("Password must be at least 6 characters."))
        val hashed = SecurityCrypto.hashSecret(newPassword)
        dao.updateAccount(account.copy(passwordHash = hashed.hashHex, passwordSalt = hashed.saltHex))
        return Result.success(Unit)
    }

    suspend fun recoverPassword(
        username: String,
        masterPassword: String?,
        recoveryAnswer: String?,
        newPassword: String,
    ): Result<Unit> {
        if (newPassword.length < 6) return Result.failure(IllegalArgumentException("New password must be at least 6 characters."))
        val account = dao.findAccountByUsername(username.trim())
            ?: return Result.failure(IllegalArgumentException("Account not found."))
        val masterOk = !masterPassword.isNullOrBlank() && securityPrefs.verifyMasterOnly(masterPassword)
        val answerOk = !recoveryAnswer.isNullOrBlank() &&
            account.recoveryAnswerHash.isNotBlank() &&
            SecurityCrypto.verifySecret(
                recoveryAnswer.trim().lowercase(Locale.ROOT),
                account.recoveryAnswerHash,
                account.recoveryAnswerSalt,
            )
        if (!masterOk && !answerOk) {
            return Result.failure(IllegalArgumentException("Master password or security answer did not match."))
        }
        val hashed = SecurityCrypto.hashSecret(newPassword)
        dao.updateAccount(account.copy(passwordHash = hashed.hashHex, passwordSalt = hashed.saltHex))
        return Result.success(Unit)
    }

    // Patients
    suspend fun savePatient(patient: PatientEntity): Long {
        val code = if (patient.patientCode.isBlank()) {
            val count = dao.countPatients() + 1
            val year = SimpleDateFormat("yyyy", Locale.US).format(Date())
            "APL-$year-${String.format(Locale.US, "%04d", count)}"
        } else {
            patient.patientCode
        }
        return dao.upsertPatient(patient.copy(patientCode = code))
    }

    suspend fun deletePatient(patient: PatientEntity) = dao.deletePatient(patient)

    // Test Catalog
    suspend fun saveTest(test: TestCatalogEntity): Long = dao.upsertTest(test)
    suspend fun deleteTest(test: TestCatalogEntity) = dao.deleteTest(test)

    // Lab Reports
    suspend fun saveReport(report: LabReportEntity): Long {
        val rptNo = if (report.reportNumber.isBlank()) {
            val count = dao.countReports() + 1
            val year = SimpleDateFormat("yyyy", Locale.US).format(Date())
            "RPT-$year-${String.format(Locale.US, "%04d", count)}"
        } else {
            report.reportNumber
        }
        return dao.upsertReport(
            report.copy(
                reportNumber = rptNo,
                updatedAt = System.currentTimeMillis(),
            )
        )
    }

    suspend fun updateReportStatus(report: LabReportEntity, status: ReportStatus, verifierName: String) {
        val now = System.currentTimeMillis()
        dao.upsertReport(
            report.copy(
                status = status.name,
                verifiedByName = if (status == ReportStatus.VERIFIED || status == ReportStatus.DELIVERED) {
                    verifierName
                } else {
                    report.verifiedByName
                },
                deliveredAt = if (status == ReportStatus.DELIVERED) now else report.deliveredAt,
                updatedAt = now,
            )
        )
    }

    suspend fun deleteReport(report: LabReportEntity) = dao.deleteReport(report)

    // Billing
    suspend fun saveBill(bill: BillingRecordEntity): Long {
        val invNo = if (bill.invoiceNumber.isBlank()) {
            val count = dao.countBills() + 1
            val year = SimpleDateFormat("yyyy", Locale.US).format(Date())
            "INV-$year-${String.format(Locale.US, "%04d", count)}"
        } else {
            bill.invoiceNumber
        }
        val net = (bill.subtotal - bill.discount).coerceAtLeast(0.0)
        val paid = bill.paidAmount.coerceIn(0.0, net)
        val due = (net - paid).coerceAtLeast(0.0)
        val status = when {
            due <= 0.01 -> PaymentStatus.PAID
            paid > 0.0 -> PaymentStatus.PARTIAL
            else -> PaymentStatus.DUE
        }
        return dao.upsertBill(
            bill.copy(
                invoiceNumber = invNo,
                netTotal = net,
                paidAmount = paid,
                dueAmount = due,
                paymentStatus = status.name,
            )
        )
    }

    suspend fun deleteBill(bill: BillingRecordEntity) = dao.deleteBill(bill)

    // Settings
    suspend fun saveLabSettings(settings: LabSettingsEntity) = dao.upsertLabSettings(settings.copy(id = 1))

    // Backup & Restore (Full Offline JSON)
    suspend fun exportFullBackupJson(): String {
        val root = JSONObject()
        root.put("app", "ARPAN PATHO LAB")
        root.put("schemaVersion", 1)
        root.put("exportedAt", System.currentTimeMillis())

        val settings = dao.getLabSettingsOnce() ?: LabSettingsEntity()
        root.put("settings", JSONObject().apply {
            put("labName", settings.labName)
            put("tagline", settings.tagline)
            put("address", settings.address)
            put("phone", settings.phone)
            put("email", settings.email)
            put("regNumber", settings.regNumber)
            put("pathologistName", settings.pathologistName)
            put("pathologistQual", settings.pathologistQual)
            put("labTechnicianName", settings.labTechnicianName)
            put("footerNote", settings.footerNote)
            put("sessionTimeoutMinutes", settings.sessionTimeoutMinutes)
            put("defaultTemplate", settings.defaultTemplate)
            put("autoFlagAbnormal", settings.autoFlagAbnormal)
        })

        val accountsArr = JSONArray()
        dao.getAllAccountsOnce().forEach { a ->
            accountsArr.put(JSONObject().apply {
                put("id", a.id)
                put("username", a.username)
                put("passwordHash", a.passwordHash)
                put("passwordSalt", a.passwordSalt)
                put("fullName", a.fullName)
                put("role", a.role)
                put("email", a.email)
                put("phone", a.phone)
                put("designation", a.designation)
                put("isActive", a.isActive)
                put("permissionsCsv", a.permissionsCsv)
                put("recoveryQuestion", a.recoveryQuestion)
                put("recoveryAnswerHash", a.recoveryAnswerHash)
                put("recoveryAnswerSalt", a.recoveryAnswerSalt)
                put("createdAt", a.createdAt)
                put("lastLoginAt", a.lastLoginAt)
            })
        }
        root.put("accounts", accountsArr)

        val patientsArr = JSONArray()
        dao.getAllPatientsOnce().forEach { p ->
            patientsArr.put(JSONObject().apply {
                put("id", p.id)
                put("patientCode", p.patientCode)
                put("fullName", p.fullName)
                put("age", p.age)
                put("ageUnit", p.ageUnit)
                put("gender", p.gender)
                put("phone", p.phone)
                put("address", p.address)
                put("referredBy", p.referredBy)
                put("sampleCollectedAt", p.sampleCollectedAt)
                put("createdByAccountId", p.createdByAccountId)
                put("createdAt", p.createdAt)
            })
        }
        root.put("patients", patientsArr)

        val testsArr = JSONArray()
        dao.getAllTestsOnce().forEach { t ->
            testsArr.put(JSONObject().apply {
                put("id", t.id)
                put("code", t.code)
                put("department", t.department)
                put("testName", t.testName)
                put("unit", t.unit)
                put("refRangeMale", t.refRangeMale)
                put("refRangeFemale", t.refRangeFemale)
                put("refRangeChild", t.refRangeChild)
                put("method", t.method)
                put("rate", t.rate)
                put("isActive", t.isActive)
            })
        }
        root.put("testCatalog", testsArr)

        val reportsArr = JSONArray()
        dao.getAllReportsOnce().forEach { r ->
            reportsArr.put(JSONObject().apply {
                put("id", r.id)
                put("reportNumber", r.reportNumber)
                put("patientId", r.patientId)
                put("patientNameSnapshot", r.patientNameSnapshot)
                put("patientCodeSnapshot", r.patientCodeSnapshot)
                put("patientAgeGenderSnapshot", r.patientAgeGenderSnapshot)
                put("referredBySnapshot", r.referredBySnapshot)
                put("templateName", r.templateName)
                put("departmentSummary", r.departmentSummary)
                put("resultsJson", r.resultsJson)
                put("technicianNotes", r.technicianNotes)
                put("pathologistNotes", r.pathologistNotes)
                put("status", r.status)
                put("createdByAccountId", r.createdByAccountId)
                put("verifiedByName", r.verifiedByName)
                put("createdAt", r.createdAt)
                put("updatedAt", r.updatedAt)
                put("deliveredAt", r.deliveredAt)
            })
        }
        root.put("reports", reportsArr)

        val billsArr = JSONArray()
        dao.getAllBillsOnce().forEach { b ->
            billsArr.put(JSONObject().apply {
                put("id", b.id)
                put("invoiceNumber", b.invoiceNumber)
                put("patientId", b.patientId)
                put("patientNameSnapshot", b.patientNameSnapshot)
                put("patientCodeSnapshot", b.patientCodeSnapshot)
                put("reportId", b.reportId ?: -1L)
                put("itemsJson", b.itemsJson)
                put("subtotal", b.subtotal)
                put("discount", b.discount)
                put("netTotal", b.netTotal)
                put("paidAmount", b.paidAmount)
                put("dueAmount", b.dueAmount)
                put("paymentMode", b.paymentMode)
                put("paymentStatus", b.paymentStatus)
                put("notes", b.notes)
                put("createdByAccountId", b.createdByAccountId)
                put("createdAt", b.createdAt)
            })
        }
        root.put("bills", billsArr)
        return root.toString(2)
    }

    suspend fun importBackupJson(jsonText: String): Result<String> {
        return try {
            val root = JSONObject(jsonText)
            if (root.optString("app") != "ARPAN PATHO LAB") {
                return Result.failure(IllegalArgumentException("Invalid backup file: not an ARPAN PATHO LAB archive."))
            }
            var counts = mutableListOf<String>()

            root.optJSONObject("settings")?.let { s ->
                dao.upsertLabSettings(
                    LabSettingsEntity(
                        id = 1,
                        labName = s.optString("labName", "ARPAN PATHO LAB"),
                        tagline = s.optString("tagline", ""),
                        address = s.optString("address", ""),
                        phone = s.optString("phone", ""),
                        email = s.optString("email", ""),
                        regNumber = s.optString("regNumber", ""),
                        pathologistName = s.optString("pathologistName", ""),
                        pathologistQual = s.optString("pathologistQual", ""),
                        labTechnicianName = s.optString("labTechnicianName", ""),
                        footerNote = s.optString("footerNote", ""),
                        sessionTimeoutMinutes = s.optInt("sessionTimeoutMinutes", 480),
                        defaultTemplate = s.optString("defaultTemplate", ReportTemplate.CLASSIC_CLINICAL.name),
                        autoFlagAbnormal = s.optBoolean("autoFlagAbnormal", true),
                    )
                )
            }

            root.optJSONArray("accounts")?.let { arr ->
                for (i in 0 until arr.length()) {
                    val o = arr.getJSONObject(i)
                    dao.upsertAccount(
                        AccountEntity(
                            id = o.optLong("id", 0L),
                            username = o.getString("username"),
                            passwordHash = o.getString("passwordHash"),
                            passwordSalt = o.getString("passwordSalt"),
                            fullName = o.optString("fullName", "User"),
                            role = o.optString("role", AccountRole.STAFF.name),
                            email = o.optString("email", ""),
                            phone = o.optString("phone", ""),
                            designation = o.optString("designation", ""),
                            isActive = o.optBoolean("isActive", true),
                            permissionsCsv = o.optString("permissionsCsv", ""),
                            recoveryQuestion = o.optString("recoveryQuestion", ""),
                            recoveryAnswerHash = o.optString("recoveryAnswerHash", ""),
                            recoveryAnswerSalt = o.optString("recoveryAnswerSalt", ""),
                            createdAt = o.optLong("createdAt", System.currentTimeMillis()),
                            lastLoginAt = o.optLong("lastLoginAt", 0L),
                        )
                    )
                }
                counts.add("${arr.length()} accounts")
            }

            root.optJSONArray("patients")?.let { arr ->
                for (i in 0 until arr.length()) {
                    val o = arr.getJSONObject(i)
                    dao.upsertPatient(
                        PatientEntity(
                            id = o.optLong("id", 0L),
                            patientCode = o.getString("patientCode"),
                            fullName = o.optString("fullName", ""),
                            age = o.optInt("age", 0),
                            ageUnit = o.optString("ageUnit", "Yrs"),
                            gender = o.optString("gender", "Male"),
                            phone = o.optString("phone", ""),
                            address = o.optString("address", ""),
                            referredBy = o.optString("referredBy", "Self"),
                            sampleCollectedAt = o.optLong("sampleCollectedAt", System.currentTimeMillis()),
                            createdByAccountId = o.optLong("createdByAccountId", 0L),
                            createdAt = o.optLong("createdAt", System.currentTimeMillis()),
                        )
                    )
                }
                counts.add("${arr.length()} patients")
            }

            root.optJSONArray("testCatalog")?.let { arr ->
                for (i in 0 until arr.length()) {
                    val o = arr.getJSONObject(i)
                    dao.upsertTest(
                        TestCatalogEntity(
                            id = o.optLong("id", 0L),
                            code = o.optString("code", ""),
                            department = o.optString("department", "General"),
                            testName = o.optString("testName", ""),
                            unit = o.optString("unit", ""),
                            refRangeMale = o.optString("refRangeMale", ""),
                            refRangeFemale = o.optString("refRangeFemale", ""),
                            refRangeChild = o.optString("refRangeChild", ""),
                            method = o.optString("method", ""),
                            rate = o.optDouble("rate", 0.0),
                            isActive = o.optBoolean("isActive", true),
                        )
                    )
                }
                counts.add("${arr.length()} tests")
            }

            root.optJSONArray("reports")?.let { arr ->
                for (i in 0 until arr.length()) {
                    val o = arr.getJSONObject(i)
                    dao.upsertReport(
                        LabReportEntity(
                            id = o.optLong("id", 0L),
                            reportNumber = o.getString("reportNumber"),
                            patientId = o.optLong("patientId", 0L),
                            patientNameSnapshot = o.optString("patientNameSnapshot", ""),
                            patientCodeSnapshot = o.optString("patientCodeSnapshot", ""),
                            patientAgeGenderSnapshot = o.optString("patientAgeGenderSnapshot", ""),
                            referredBySnapshot = o.optString("referredBySnapshot", ""),
                            templateName = o.optString("templateName", ReportTemplate.CLASSIC_CLINICAL.name),
                            departmentSummary = o.optString("departmentSummary", ""),
                            resultsJson = o.optString("resultsJson", "[]"),
                            technicianNotes = o.optString("technicianNotes", ""),
                            pathologistNotes = o.optString("pathologistNotes", ""),
                            status = o.optString("status", ReportStatus.DRAFT.name),
                            createdByAccountId = o.optLong("createdByAccountId", 0L),
                            verifiedByName = o.optString("verifiedByName", ""),
                            createdAt = o.optLong("createdAt", System.currentTimeMillis()),
                            updatedAt = o.optLong("updatedAt", System.currentTimeMillis()),
                            deliveredAt = o.optLong("deliveredAt", 0L),
                        )
                    )
                }
                counts.add("${arr.length()} reports")
            }

            root.optJSONArray("bills")?.let { arr ->
                for (i in 0 until arr.length()) {
                    val o = arr.getJSONObject(i)
                    val rid = o.optLong("reportId", -1L)
                    dao.upsertBill(
                        BillingRecordEntity(
                            id = o.optLong("id", 0L),
                            invoiceNumber = o.getString("invoiceNumber"),
                            patientId = o.optLong("patientId", 0L),
                            patientNameSnapshot = o.optString("patientNameSnapshot", ""),
                            patientCodeSnapshot = o.optString("patientCodeSnapshot", ""),
                            reportId = if (rid > 0L) rid else null,
                            itemsJson = o.optString("itemsJson", "[]"),
                            subtotal = o.optDouble("subtotal", 0.0),
                            discount = o.optDouble("discount", 0.0),
                            netTotal = o.optDouble("netTotal", 0.0),
                            paidAmount = o.optDouble("paidAmount", 0.0),
                            dueAmount = o.optDouble("dueAmount", 0.0),
                            paymentMode = o.optString("paymentMode", "Cash"),
                            paymentStatus = o.optString("paymentStatus", PaymentStatus.DUE.name),
                            notes = o.optString("notes", ""),
                            createdByAccountId = o.optLong("createdByAccountId", 0L),
                            createdAt = o.optLong("createdAt", System.currentTimeMillis()),
                        )
                    )
                }
                counts.add("${arr.length()} bills")
            }
            Result.success("Restored: ${counts.joinToString(", ")}.")
        } catch (e: Exception) {
            Result.failure(IllegalArgumentException("Restore failed: ${e.message ?: "Malformed JSON"}"))
        }
    }

    suspend fun exportPatientsCsv(): String {
        val fmt = SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.US)
        val sb = StringBuilder()
        sb.appendLine("Patient Code,Full Name,Age,Unit,Gender,Phone,Address,Referred By,Registered At")
        dao.getAllPatientsOnce().forEach { p ->
            fun esc(s: String) = "\"" + s.replace("\"", "\"\"") + "\""
            sb.appendLine(
                listOf(
                    esc(p.patientCode),
                    esc(p.fullName),
                    p.age.toString(),
                    esc(p.ageUnit),
                    esc(p.gender),
                    esc(p.phone),
                    esc(p.address),
                    esc(p.referredBy),
                    esc(fmt.format(Date(p.createdAt))),
                ).joinToString(",")
            )
        }
        return sb.toString()
    }
}
