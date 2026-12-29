package com.example.data

import androidx.room.Dao
import androidx.room.Delete
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

@Dao
interface ArpanLabDao {
    // Accounts
    @Query("SELECT * FROM accounts ORDER BY role ASC, fullName ASC")
    fun observeAllAccounts(): Flow<List<AccountEntity>>

    @Query("SELECT * FROM accounts")
    suspend fun getAllAccountsOnce(): List<AccountEntity>

    @Query("SELECT COUNT(*) FROM accounts WHERE role IN ('OWNER_ADMIN', 'ADMIN')")
    suspend fun countAdminAccounts(): Int

    @Query("SELECT * FROM accounts WHERE LOWER(username) = LOWER(:username) LIMIT 1")
    suspend fun findAccountByUsername(username: String): AccountEntity?

    @Query("SELECT * FROM accounts WHERE id = :id LIMIT 1")
    suspend fun findAccountById(id: Long): AccountEntity?

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insertAccount(account: AccountEntity): Long

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAccount(account: AccountEntity): Long

    @Update
    suspend fun updateAccount(account: AccountEntity)

    @Delete
    suspend fun deleteAccount(account: AccountEntity)

    // Saved Sessions
    @Query("SELECT * FROM saved_sessions WHERE expiresAt > :nowMs ORDER BY lastUsedAt DESC")
    fun observeValidSessions(nowMs: Long): Flow<List<SavedSessionEntity>>

    @Query("SELECT * FROM saved_sessions WHERE sessionToken = :token LIMIT 1")
    suspend fun findSession(token: String): SavedSessionEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertSession(session: SavedSessionEntity)

    @Query("DELETE FROM saved_sessions WHERE sessionToken = :token")
    suspend fun deleteSession(token: String)

    @Query("DELETE FROM saved_sessions WHERE accountId = :accountId")
    suspend fun deleteSessionsForAccount(accountId: Long)

    @Query("DELETE FROM saved_sessions WHERE expiresAt <= :nowMs")
    suspend fun deleteExpiredSessions(nowMs: Long)

    @Query("DELETE FROM saved_sessions")
    suspend fun clearAllSessions()

    // Patients
    @Query("SELECT * FROM patients ORDER BY createdAt DESC")
    fun observeAllPatients(): Flow<List<PatientEntity>>

    @Query("SELECT * FROM patients ORDER BY createdAt DESC")
    suspend fun getAllPatientsOnce(): List<PatientEntity>

    @Query("SELECT * FROM patients WHERE id = :id LIMIT 1")
    suspend fun findPatientById(id: Long): PatientEntity?

    @Query("SELECT COUNT(*) FROM patients")
    suspend fun countPatients(): Int

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertPatient(patient: PatientEntity): Long

    @Delete
    suspend fun deletePatient(patient: PatientEntity)

    @Query("DELETE FROM patients")
    suspend fun clearPatients()

    // Test Catalog
    @Query("SELECT * FROM test_catalog ORDER BY department ASC, testName ASC")
    fun observeTestCatalog(): Flow<List<TestCatalogEntity>>

    @Query("SELECT * FROM test_catalog ORDER BY department ASC, testName ASC")
    suspend fun getAllTestsOnce(): List<TestCatalogEntity>

    @Query("SELECT COUNT(*) FROM test_catalog")
    suspend fun countTests(): Int

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertTest(test: TestCatalogEntity): Long

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAllTests(tests: List<TestCatalogEntity>)

    @Delete
    suspend fun deleteTest(test: TestCatalogEntity)

    @Query("DELETE FROM test_catalog")
    suspend fun clearTests()

    // Lab Reports
    @Query("SELECT * FROM lab_reports ORDER BY createdAt DESC")
    fun observeAllReports(): Flow<List<LabReportEntity>>

    @Query("SELECT * FROM lab_reports ORDER BY createdAt DESC")
    suspend fun getAllReportsOnce(): List<LabReportEntity>

    @Query("SELECT * FROM lab_reports WHERE id = :id LIMIT 1")
    suspend fun findReportById(id: Long): LabReportEntity?

    @Query("SELECT * FROM lab_reports WHERE patientId = :patientId ORDER BY createdAt DESC")
    fun observeReportsForPatient(patientId: Long): Flow<List<LabReportEntity>>

    @Query("SELECT COUNT(*) FROM lab_reports")
    suspend fun countReports(): Int

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertReport(report: LabReportEntity): Long

    @Delete
    suspend fun deleteReport(report: LabReportEntity)

    @Query("DELETE FROM lab_reports")
    suspend fun clearReports()

    // Billing Records
    @Query("SELECT * FROM billing_records ORDER BY createdAt DESC")
    fun observeAllBills(): Flow<List<BillingRecordEntity>>

    @Query("SELECT * FROM billing_records ORDER BY createdAt DESC")
    suspend fun getAllBillsOnce(): List<BillingRecordEntity>

    @Query("SELECT COUNT(*) FROM billing_records")
    suspend fun countBills(): Int

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertBill(bill: BillingRecordEntity): Long

    @Delete
    suspend fun deleteBill(bill: BillingRecordEntity)

    @Query("DELETE FROM billing_records")
    suspend fun clearBills()

    // Lab Settings (Singleton row id = 1)
    @Query("SELECT * FROM lab_settings WHERE id = 1 LIMIT 1")
    fun observeLabSettings(): Flow<LabSettingsEntity?>

    @Query("SELECT * FROM lab_settings WHERE id = 1 LIMIT 1")
    suspend fun getLabSettingsOnce(): LabSettingsEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertLabSettings(settings: LabSettingsEntity)
}
