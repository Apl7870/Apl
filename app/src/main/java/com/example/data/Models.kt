package com.example.data

import org.json.JSONArray
import org.json.JSONObject

enum class AccountRole(val label: String) {
    OWNER_ADMIN("Owner Admin"),
    ADMIN("Administrator"),
    STAFF("Staff");

    val isAdminLike: Boolean
        get() = this == OWNER_ADMIN || this == ADMIN
}

enum class LabPermission(val label: String, val description: String) {
    PATIENT_REGISTRATION("Patient Registration", "Register new patients and assign lab codes"),
    PATIENT_INFO("Patient Information", "View and update patient demographics"),
    REPORT_GENERATION("Report Generation", "Create new laboratory reports and enter results"),
    REPORT_EDITING("Report Editing", "Modify existing report values and remarks"),
    REPORT_PRINTING("Report Printing & PDF", "Preview, print, and export PDF reports"),
    BILLING("Billing", "Generate invoices and test charges"),
    PAYMENT_MANAGEMENT("Payment Management", "Collect payments, apply discounts, update dues"),
    PATIENT_RECORDS("Patient Records", "Access full historical records and exports"),
    REPORT_DELIVERY("Report Delivery", "Mark reports as verified or delivered"),
    TEST_RATE_MANAGEMENT("Test Rate Management", "Edit catalog rates and reference ranges"),
    DASHBOARD_ACCESS("Dashboard Access", "View lab metrics and daily summaries");

    companion object {
        fun defaultStaffPermissions(): Set<LabPermission> = setOf(
            DASHBOARD_ACCESS,
            PATIENT_REGISTRATION,
            PATIENT_INFO,
            REPORT_GENERATION,
            REPORT_PRINTING,
            BILLING,
        )

        fun serialize(perms: Set<LabPermission>): String =
            perms.joinToString(",") { it.name }

        fun parse(csv: String): Set<LabPermission> {
            if (csv.isBlank()) return emptySet()
            return csv.split(",")
                .mapNotNull { token -> entries.find { it.name == token.trim() } }
                .toSet()
        }
    }
}

enum class PortalRoute(val routePath: String, val uriString: String, val label: String) {
    MAIN_LOGIN("/login", "arpanlab://login", "Main Login"),
    ADMIN_LOGIN("/admin/login", "arpanlab://admin/login", "Admin Login"),
    ADMIN_WORKSPACE("/admin/workspace", "arpanlab://admin/workspace", "Admin Workspace"),
    STAFF_LOGIN("/staff/login", "arpanlab://staff/login", "Staff Login"),
    STAFF_WORKSPACE("/staff/workspace", "arpanlab://staff/workspace", "Staff Workspace"),
}

enum class ReportTemplate(val displayName: String, val subtitle: String) {
    CLASSIC_CLINICAL("Classic Clinical", "Structured bordered clinical letterhead & clean tabular grid"),
    MODERN_TEAL("Modern Teal Header", "Full-bleed navy-to-teal banner with department badges"),
    COMPACT_SINGLE("Compact Single-Page", "Tight spacing optimized for single-sheet thermal/A4 output"),
    DETAILED_MULTIPAGE("Detailed Multi-Page", "Includes method notes, clinical remarks & expanded spacing"),
}

enum class ReportStatus(val displayName: String) {
    DRAFT("Draft"),
    VERIFIED("Verified"),
    DELIVERED("Delivered"),
}

enum class PaymentStatus(val displayName: String) {
    PAID("Paid"),
    PARTIAL("Partial"),
    DUE("Due"),
}

enum class ResultFlag(val badge: String) {
    NORMAL("N"),
    LOW("L"),
    HIGH("H"),
    CRITICAL("CRIT"),
    TEXT(""),
}

data class ReportResultItem(
    val testId: Long = 0L,
    val department: String,
    val testName: String,
    val value: String,
    val unit: String,
    val refRange: String,
    val method: String = "",
    val flag: ResultFlag = ResultFlag.TEXT,
    val note: String = "",
) {
    fun toJson(): JSONObject = JSONObject().apply {
        put("testId", testId)
        put("department", department)
        put("testName", testName)
        put("value", value)
        put("unit", unit)
        put("refRange", refRange)
        put("method", method)
        put("flag", flag.name)
        put("note", note)
    }

    companion object {
        fun listToJson(list: List<ReportResultItem>): String {
            val arr = JSONArray()
            list.forEach { arr.put(it.toJson()) }
            return arr.toString()
        }

        fun listFromJson(raw: String): List<ReportResultItem> {
            if (raw.isBlank()) return emptyList()
            return try {
                val arr = JSONArray(raw)
                buildList {
                    for (i in 0 until arr.length()) {
                        val obj = arr.getJSONObject(i)
                        add(
                            ReportResultItem(
                                testId = obj.optLong("testId", 0L),
                                department = obj.optString("department", "General"),
                                testName = obj.optString("testName", ""),
                                value = obj.optString("value", ""),
                                unit = obj.optString("unit", ""),
                                refRange = obj.optString("refRange", ""),
                                method = obj.optString("method", ""),
                                flag = ResultFlag.entries.find { it.name == obj.optString("flag") } ?: ResultFlag.TEXT,
                                note = obj.optString("note", ""),
                            )
                        )
                    }
                }
            } catch (_: Exception) {
                emptyList()
            }
        }
    }
}

data class BillingLineItem(
    val testName: String,
    val department: String = "",
    val amount: Double,
) {
    fun toJson(): JSONObject = JSONObject().apply {
        put("testName", testName)
        put("department", department)
        put("amount", amount)
    }

    companion object {
        fun listToJson(list: List<BillingLineItem>): String {
            val arr = JSONArray()
            list.forEach { arr.put(it.toJson()) }
            return arr.toString()
        }

        fun listFromJson(raw: String): List<BillingLineItem> {
            if (raw.isBlank()) return emptyList()
            return try {
                val arr = JSONArray(raw)
                buildList {
                    for (i in 0 until arr.length()) {
                        val obj = arr.getJSONObject(i)
                        add(
                            BillingLineItem(
                                testName = obj.optString("testName", ""),
                                department = obj.optString("department", ""),
                                amount = obj.optDouble("amount", 0.0),
                            )
                        )
                    }
                }
            } catch (_: Exception) {
                emptyList()
            }
        }
    }
}

/**
 * Evaluates a numeric result string against a reference range formatted like "12.0 - 16.0" or "< 200" or "> 40".
 */
fun evaluateResultFlag(valueText: String, refRange: String): ResultFlag {
    val value = valueText.trim().toDoubleOrNull() ?: return ResultFlag.TEXT
    val rangeClean = refRange.trim().replace("–", "-").replace("—", "-")
    val dashRegex = Regex("""(-?\d+(?:\.\d+)?)\s*-\s*(-?\d+(?:\.\d+)?)""")
    val dashMatch = dashRegex.find(rangeClean)
    if (dashMatch != null) {
        val low = dashMatch.groupValues[1].toDoubleOrNull() ?: return ResultFlag.TEXT
        val high = dashMatch.groupValues[2].toDoubleOrNull() ?: return ResultFlag.TEXT
        val span = (high - low).coerceAtLeast(0.01)
        return when {
            value < low - span * 0.5 -> ResultFlag.CRITICAL
            value > high + span * 0.5 -> ResultFlag.CRITICAL
            value < low -> ResultFlag.LOW
            value > high -> ResultFlag.HIGH
            else -> ResultFlag.NORMAL
        }
    }
    val ltMatch = Regex("""(?:<=|<|up to)\s*(-?\d+(?:\.\d+)?)""", RegexOption.IGNORE_CASE).find(rangeClean)
    if (ltMatch != null) {
        val limit = ltMatch.groupValues[1].toDoubleOrNull() ?: return ResultFlag.TEXT
        return when {
            value > limit * 1.5 -> ResultFlag.CRITICAL
            value > limit -> ResultFlag.HIGH
            else -> ResultFlag.NORMAL
        }
    }
    val gtMatch = Regex("""(?:>=|>)\s*(-?\d+(?:\.\d+)?)""").find(rangeClean)
    if (gtMatch != null) {
        val limit = gtMatch.groupValues[1].toDoubleOrNull() ?: return ResultFlag.TEXT
        return when {
            value < limit * 0.6 -> ResultFlag.CRITICAL
            value < limit -> ResultFlag.LOW
            else -> ResultFlag.NORMAL
        }
    }
    return ResultFlag.TEXT
}
