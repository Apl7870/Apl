package com.example.data

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(
    tableName = "accounts",
    indices = [Index(value = ["username"], unique = true)]
)
data class AccountEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val username: String,
    val passwordHash: String,
    val passwordSalt: String,
    val fullName: String,
    val role: String, // AccountRole.name
    val email: String = "",
    val phone: String = "",
    val designation: String = "",
    val isActive: Boolean = true,
    val permissionsCsv: String = "",
    val recoveryQuestion: String = "Favorite laboratory instrument?",
    val recoveryAnswerHash: String = "",
    val recoveryAnswerSalt: String = "",
    val createdAt: Long = System.currentTimeMillis(),
    val lastLoginAt: Long = 0L,
) {
    val roleEnum: AccountRole
        get() = AccountRole.entries.find { it.name == role } ?: AccountRole.STAFF

    fun hasPermission(permission: LabPermission): Boolean {
        if (!isActive) return false
        if (roleEnum.isAdminLike) return true
        return LabPermission.parse(permissionsCsv).contains(permission)
    }
}

@Entity(tableName = "saved_sessions")
data class SavedSessionEntity(
    @PrimaryKey val sessionToken: String,
    val accountId: Long,
    val role: String,
    val createdAt: Long,
    val expiresAt: Long,
    val lastUsedAt: Long,
)

@Entity(
    tableName = "patients",
    indices = [Index(value = ["patientCode"], unique = true)]
)
data class PatientEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val patientCode: String,
    val fullName: String,
    val age: Int,
    val ageUnit: String = "Yrs", // Yrs, Mos, Days
    val gender: String = "Male", // Male, Female, Other
    val phone: String = "",
    val address: String = "",
    val referredBy: String = "Self",
    val sampleCollectedAt: Long = System.currentTimeMillis(),
    val createdByAccountId: Long = 0L,
    val createdAt: Long = System.currentTimeMillis(),
)

@Entity(tableName = "test_catalog")
data class TestCatalogEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val code: String,
    val department: String,
    val testName: String,
    val unit: String,
    val refRangeMale: String,
    val refRangeFemale: String,
    val refRangeChild: String,
    val method: String = "",
    val rate: Double = 0.0,
    val isActive: Boolean = true,
) {
    fun refRangeFor(gender: String, age: Int, ageUnit: String): String {
        val isChild = (ageUnit == "Days" || ageUnit == "Mos" || (ageUnit == "Yrs" && age < 13))
        return when {
            isChild && refRangeChild.isNotBlank() -> refRangeChild
            gender.equals("Female", ignoreCase = true) && refRangeFemale.isNotBlank() -> refRangeFemale
            refRangeMale.isNotBlank() -> refRangeMale
            else -> refRangeFemale
        }
    }
}

@Entity(tableName = "lab_reports")
data class LabReportEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val reportNumber: String,
    val patientId: Long,
    val patientNameSnapshot: String,
    val patientCodeSnapshot: String,
    val patientAgeGenderSnapshot: String,
    val referredBySnapshot: String,
    val templateName: String = ReportTemplate.CLASSIC_CLINICAL.name,
    val departmentSummary: String,
    val resultsJson: String,
    val technicianNotes: String = "",
    val pathologistNotes: String = "",
    val status: String = ReportStatus.DRAFT.name,
    val createdByAccountId: Long = 0L,
    val verifiedByName: String = "",
    val createdAt: Long = System.currentTimeMillis(),
    val updatedAt: Long = System.currentTimeMillis(),
    val deliveredAt: Long = 0L,
) {
    val statusEnum: ReportStatus
        get() = ReportStatus.entries.find { it.name == status } ?: ReportStatus.DRAFT

    val templateEnum: ReportTemplate
        get() = ReportTemplate.entries.find { it.name == templateName } ?: ReportTemplate.CLASSIC_CLINICAL
}

@Entity(tableName = "billing_records")
data class BillingRecordEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val invoiceNumber: String,
    val patientId: Long,
    val patientNameSnapshot: String,
    val patientCodeSnapshot: String,
    val reportId: Long? = null,
    val itemsJson: String,
    val subtotal: Double,
    val discount: Double = 0.0,
    val netTotal: Double,
    val paidAmount: Double,
    val dueAmount: Double,
    val paymentMode: String = "Cash",
    val paymentStatus: String = PaymentStatus.DUE.name,
    val notes: String = "",
    val createdByAccountId: Long = 0L,
    val createdAt: Long = System.currentTimeMillis(),
) {
    val paymentStatusEnum: PaymentStatus
        get() = PaymentStatus.entries.find { it.name == paymentStatus } ?: PaymentStatus.DUE
}

@Entity(tableName = "lab_settings")
data class LabSettingsEntity(
    @PrimaryKey val id: Int = 1,
    val labName: String = "ARPAN PATHO LAB",
    val tagline: String = "Precision Diagnostic & Clinical Pathology Centre",
    val address: String = "Main Road, Medical Complex, India",
    val phone: String = "+91 98000 00000",
    val email: String = "reports@arpanpatholab.local",
    val regNumber: String = "APL/REG/2026/001",
    val pathologistName: String = "Dr. Arpan Kumar",
    val pathologistQual: String = "MBBS, MD (Pathology)",
    val labTechnicianName: String = "Senior Lab Technologist",
    val footerNote: String = "All results correlate clinically. Not valid for medico-legal purposes unless signed by a registered pathologist.",
    val sessionTimeoutMinutes: Int = 480,
    val defaultTemplate: String = ReportTemplate.CLASSIC_CLINICAL.name,
    val autoFlagAbnormal: Boolean = true,
)
