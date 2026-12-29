package com.example.cloud

import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import com.example.BuildConfig
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.OutputStreamWriter
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.security.MessageDigest
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone

data class SupabaseSyncSummary(
    val patientsCount: Int = 0,
    val reportsCount: Int = 0,
    val doctorsCount: Int = 0,
    val billsCount: Int = 0,
    val snapshotSaved: Boolean = false,
    val syncedAtEpochMs: Long = System.currentTimeMillis(),
)

data class SupabaseStatusState(
    val isConfigured: Boolean = false,
    val isSyncing: Boolean = false,
    val lastSyncedAtMs: Long = 0L,
    val lastSummary: SupabaseSyncSummary? = null,
    val lastError: String? = null,
    val statusText: String = "Checking configuration…",
)

/**
 * Offline-safe Supabase PostgREST sync engine.
 * Reads SUPABASE_URL and SUPABASE_PUBLISHABLE_KEY strictly from BuildConfig
 * (injected from .env / AI Studio Secrets panel — never hardcoded in source).
 */
object SupabaseSyncManager {

    private val rawUrl: String
        get() = BuildConfig.SUPABASE_URL.trim().trimEnd('/')

    private val rawKey: String
        get() = BuildConfig.SUPABASE_PUBLISHABLE_KEY.trim()

    fun isConfigured(): Boolean {
        val urlOk = rawUrl.startsWith("https://") &&
            !rawUrl.contains("YOUR_PROJECT_ID", ignoreCase = true) &&
            rawUrl.contains(".supabase.co")
        val keyOk = rawKey.isNotBlank() &&
            !rawKey.contains("YOUR_SUPABASE_PUBLISHABLE_KEY", ignoreCase = true)
        return urlOk && keyOk
    }

    fun isOnline(context: Context): Boolean {
        val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager ?: return false
        val active = cm.activeNetwork ?: return false
        val caps = cm.getNetworkCapabilities(active) ?: return false
        return caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET) &&
            caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED)
    }

    suspend fun testConnection(): Result<String> = withContext(Dispatchers.IO) {
        if (!isConfigured()) {
            return@withContext Result.failure(
                IllegalStateException("Add SUPABASE_URL and SUPABASE_PUBLISHABLE_KEY in the AI Studio Secrets panel.")
            )
        }
        try {
            val code = httpRequest(
                method = "GET",
                endpoint = "$rawUrl/rest/v1/arpan_workspace_snapshots?select=snapshot_id,updated_at&limit=1",
                jsonBody = null,
            ).first
            when (code) {
                in 200..299 -> Result.success("Connected to Supabase successfully.")
                401, 403 -> Result.failure(IllegalStateException("Authentication/RLS error ($code). Verify key and SQL policies."))
                404 -> Result.failure(IllegalStateException("Tables not found (404). Run the provided SQL schema in Supabase SQL Editor."))
                else -> Result.failure(IllegalStateException("Supabase returned HTTP $code."))
            }
        } catch (e: Exception) {
            Result.failure(IllegalStateException("Network error: ${e.message ?: "Unable to reach Supabase"}"))
        }
    }

    /**
     * Parses all workspace localStorage keys (patients, complete report history, referral doctors,
     * billing history, daily entries, rates, templates) and upserts them into Supabase tables.
     */
    suspend fun pushWorkspaceData(
        context: Context,
        webLocalStorageJson: String,
        activeUserName: String,
        labName: String,
        nativeBackupJson: String?,
    ): Result<SupabaseSyncSummary> = withContext(Dispatchers.IO) {
        if (!isConfigured()) {
            return@withContext Result.failure(
                IllegalStateException("Supabase keys are not configured. Enter SUPABASE_URL & SUPABASE_PUBLISHABLE_KEY in AI Studio Secrets.")
            )
        }
        if (!isOnline(context)) {
            return@withContext Result.failure(
                IllegalStateException("Device is offline. Data remains saved locally and will sync when online.")
            )
        }

        try {
            val storage = if (webLocalStorageJson.isBlank()) JSONObject() else JSONObject(webLocalStorageJson)
            val nowIso = isoNow()

            // 1. Parse Patients (`lab-patients`)
            val patientsArr = parseJsonArraySafe(storage.optString("lab-patients", "[]"))
            val patientRows = JSONArray()
            val doctorSet = linkedMapOf<String, Int>()
            doctorSet["Self"] = 0

            for (i in 0 until patientsArr.length()) {
                val p = patientsArr.optJSONObject(i) ?: continue
                val name = p.optString("pn", p.optString("name", "")).trim()
                val pid = p.optString("pid", p.optString("id", "")).trim()
                val rb = p.optString("rb", p.optString("referredBy", "Self")).trim().ifBlank { "Self" }
                doctorSet[rb] = (doctorSet[rb] ?: 0) + 1
                val pKey = stableKey("pat", "$pid|$name|${p.optString("ph", p.optString("phone", ""))}|$i")
                patientRows.put(JSONObject().apply {
                    put("patient_key", pKey)
                    put("patient_code", pid.ifBlank { "PT-${i + 1}" })
                    put("full_name", name.ifBlank { "Unknown Patient" })
                    put("age", p.optString("ag", p.optString("age", "")))
                    put("gender", p.optString("gd", p.optString("gender", "")))
                    put("phone", p.optString("ph", p.optString("phone", "")))
                    put("referred_by", rb)
                    put("details_json", p)
                    put("updated_at", nowIso)
                })
            }

            // 2. Parse Complete Report History (`lab-hist`)
            val histArr = parseJsonArraySafe(storage.optString("lab-hist", "[]"))
            val reportRows = JSONArray()
            for (i in 0 until histArr.length()) {
                val r = histArr.optJSONObject(i) ?: continue
                val pName = r.optString("pn", r.optString("patientName", "")).trim()
                val pid = r.optString("pid", "").trim()
                val dt = r.optString("dt", r.optString("date", "")).trim()
                val ag = r.optString("ag", "").trim()
                val gd = r.optString("gd", "").trim()
                val rb = r.optString("rb", r.optString("referredBy", "Self")).trim().ifBlank { "Self" }
                doctorSet[rb] = (doctorSet[rb] ?: 0) + 1
                val dept = r.optString("cl", r.optString("department", r.optString("title", "Laboratory Report")))
                val rKey = stableKey("rpt", "${r.optString("id", "")}|$pid|$pName|$dt|$i")
                reportRows.put(JSONObject().apply {
                    put("report_key", rKey)
                    put("patient_name", pName.ifBlank { "Unknown Patient" })
                    put("patient_code", pid)
                    put("age_gender", listOf(ag, gd).filter { it.isNotBlank() }.joinToString(" / "))
                    put("referred_by", rb)
                    put("report_date", dt)
                    put("department_summary", dept)
                    put("complete_report_json", r)
                    put("updated_at", nowIso)
                })
            }

            // 3. Parse Explicit Referral Doctors (`arpan-refby-names`) + discovered doctors
            val refArr = parseJsonArraySafe(storage.optString("arpan-refby-names", "[]"))
            for (i in 0 until refArr.length()) {
                val docName = refArr.optString(i, "").trim()
                if (docName.isNotBlank() && !doctorSet.containsKey(docName)) {
                    doctorSet[docName] = 0
                }
            }
            val doctorRows = JSONArray()
            doctorSet.forEach { (docName, cases) ->
                doctorRows.put(JSONObject().apply {
                    put("doctor_name", docName)
                    put("total_cases", cases)
                    put("details_json", JSONObject().apply {
                        put("name", docName)
                        put("cases", cases)
                        put("source", "ARPAN PATHO LAB")
                    })
                    put("updated_at", nowIso)
                })
            }

            // 4. Parse Billing History (`arpan-billing-history-v166`)
            val billsArr = parseJsonArraySafe(storage.optString("arpan-billing-history-v166", "[]"))
            val billRows = JSONArray()
            for (i in 0 until billsArr.length()) {
                val b = billsArr.optJSONObject(i) ?: continue
                val inv = b.optString("invoice", b.optString("billNo", b.optString("id", "BILL-${i + 1}")))
                val pName = b.optString("patient", b.optString("pn", ""))
                val total = b.optDouble("total", b.optDouble("netTotal", 0.0))
                val paid = b.optDouble("paid", b.optDouble("paidAmount", 0.0))
                val due = b.optDouble("due", (total - paid).coerceAtLeast(0.0))
                val bKey = stableKey("bill", "$inv|$pName|$i")
                billRows.put(JSONObject().apply {
                    put("bill_key", bKey)
                    put("invoice_no", inv)
                    put("patient_name", pName)
                    put("total_amount", if (total.isNaN()) 0.0 else total)
                    put("paid_amount", if (paid.isNaN()) 0.0 else paid)
                    put("due_amount", if (due.isNaN()) 0.0 else due)
                    put("bill_json", b)
                    put("updated_at", nowIso)
                })
            }

            // Upsert tables (ignore empty arrays)
            if (patientRows.length() > 0) {
                upsertRows("arpan_patients", "patient_key", patientRows)
            }
            if (doctorRows.length() > 0) {
                upsertRows("arpan_referral_doctors", "doctor_name", doctorRows)
            }
            if (reportRows.length() > 0) {
                upsertRows("arpan_reports_history", "report_key", reportRows)
            }
            if (billRows.length() > 0) {
                upsertRows("arpan_billing_history", "bill_key", billRows)
            }

            // 5. Always save complete master snapshot (all 179+ keys + optional native backup)
            val fullPayload = JSONObject().apply {
                put("webLocalStorage", storage)
                if (!nativeBackupJson.isNullOrBlank()) {
                    try {
                        put("nativeDatabase", JSONObject(nativeBackupJson))
                    } catch (_: Exception) { }
                }
            }
            val snapArr = JSONArray().put(
                JSONObject().apply {
                    put("snapshot_id", "latest")
                    put("lab_name", labName)
                    put("total_patients", patientRows.length())
                    put("total_reports", reportRows.length())
                    put("total_doctors", doctorRows.length())
                    put("full_storage_json", fullPayload)
                    put("updated_by", activeUserName)
                    put("updated_at", nowIso)
                }
            )
            upsertRows("arpan_workspace_snapshots", "snapshot_id", snapArr)

            Result.success(
                SupabaseSyncSummary(
                    patientsCount = patientRows.length(),
                    reportsCount = reportRows.length(),
                    doctorsCount = doctorRows.length(),
                    billsCount = billRows.length(),
                    snapshotSaved = true,
                    syncedAtEpochMs = System.currentTimeMillis(),
                )
            )
        } catch (e: Exception) {
            Result.failure(IllegalStateException(e.message ?: "Supabase sync failed."))
        }
    }

    /**
     * Downloads the latest complete workspace snapshot from Supabase so all reports, patients,
     * referral doctors, bills, templates, and settings can be restored to any authorized device.
     */
    suspend fun pullLatestSnapshot(): Result<JSONObject> = withContext(Dispatchers.IO) {
        if (!isConfigured()) {
            return@withContext Result.failure(
                IllegalStateException("Supabase keys are not configured in AI Studio Secrets.")
            )
        }
        try {
            val (code, body) = httpRequest(
                method = "GET",
                endpoint = "$rawUrl/rest/v1/arpan_workspace_snapshots?snapshot_id=eq.latest&select=full_storage_json,updated_at,updated_by&limit=1",
                jsonBody = null,
            )
            if (code !in 200..299) {
                return@withContext Result.failure(IllegalStateException("Failed to fetch snapshot (HTTP $code): ${body.take(180)}"))
            }
            val arr = JSONArray(body)
            if (arr.length() == 0) {
                return@withContext Result.failure(IllegalStateException("No cloud backup snapshot found yet. Tap Sync Now first."))
            }
            val payload = arr.getJSONObject(0).optJSONObject("full_storage_json")
                ?: return@withContext Result.failure(IllegalStateException("Snapshot payload is empty."))
            Result.success(payload)
        } catch (e: Exception) {
            Result.failure(IllegalStateException("Restore failed: ${e.message ?: "Unknown error"}"))
        }
    }

    private fun upsertRows(table: String, onConflict: String, rows: JSONArray) {
        val encConflict = URLEncoder.encode(onConflict, "UTF-8")
        val endpoint = "$rawUrl/rest/v1/$table?on_conflict=$encConflict"
        val (code, body) = httpRequest(
            method = "POST",
            endpoint = endpoint,
            jsonBody = rows.toString(),
            prefer = "resolution=merge-duplicates,return=minimal",
        )
        if (code !in 200..299) {
            throw IllegalStateException("Sync to $table failed (HTTP $code): ${body.take(180)}")
        }
    }

    private fun httpRequest(
        method: String,
        endpoint: String,
        jsonBody: String?,
        prefer: String? = null,
    ): Pair<Int, String> {
        val conn = (URL(endpoint).openConnection() as HttpURLConnection).apply {
            requestMethod = method
            connectTimeout = 15_000
            readTimeout = 20_000
            setRequestProperty("apikey", rawKey)
            setRequestProperty("Authorization", "Bearer $rawKey")
            setRequestProperty("Accept", "application/json")
            if (jsonBody != null) {
                setRequestProperty("Content-Type", "application/json; charset=utf-8")
                doOutput = true
            }
            if (!prefer.isNullOrBlank()) {
                setRequestProperty("Prefer", prefer)
            }
        }
        return try {
            if (jsonBody != null) {
                OutputStreamWriter(conn.outputStream, Charsets.UTF_8).use { writer ->
                    writer.write(jsonBody)
                }
            }
            val code = conn.responseCode
            val stream = if (code in 200..299) conn.inputStream else conn.errorStream
            val text = stream?.bufferedReader(Charsets.UTF_8)?.use { it.readText() } ?: ""
            code to text
        } finally {
            conn.disconnect()
        }
    }

    private fun parseJsonArraySafe(raw: String): JSONArray {
        if (raw.isBlank()) return JSONArray()
        return try {
            val trimmed = raw.trim()
            if (trimmed.startsWith("[")) JSONArray(trimmed) else JSONArray()
        } catch (_: Exception) {
            JSONArray()
        }
    }

    private fun stableKey(prefix: String, source: String): String {
        val md = MessageDigest.getInstance("SHA-256")
        val digest = md.digest(source.toByteArray(Charsets.UTF_8))
        val hex = digest.take(10).joinToString("") { String.format("%02x", it) }
        return "${prefix}_$hex"
    }

    private fun isoNow(): String {
        val fmt = SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss.SSS'Z'", Locale.US)
        fmt.timeZone = TimeZone.getTimeZone("UTC")
        return fmt.format(Date())
    }

    /** Ready-to-run SQL schema for Supabase SQL Editor */
    val SUPABASE_SCHEMA_SQL: String = """
        -- ARPAN PATHO LAB — Complete Supabase Schema
        -- Paste and run in Supabase Dashboard → SQL Editor

        CREATE TABLE IF NOT EXISTS public.arpan_patients (
          patient_key TEXT PRIMARY KEY,
          patient_code TEXT,
          full_name TEXT NOT NULL,
          age TEXT,
          gender TEXT,
          phone TEXT,
          referred_by TEXT DEFAULT 'Self',
          details_json JSONB NOT NULL DEFAULT '{}'::jsonb,
          updated_at TIMESTAMPTZ NOT NULL DEFAULT now()
        );

        CREATE TABLE IF NOT EXISTS public.arpan_referral_doctors (
          doctor_name TEXT PRIMARY KEY,
          total_cases INTEGER NOT NULL DEFAULT 0,
          details_json JSONB NOT NULL DEFAULT '{}'::jsonb,
          updated_at TIMESTAMPTZ NOT NULL DEFAULT now()
        );

        CREATE TABLE IF NOT EXISTS public.arpan_reports_history (
          report_key TEXT PRIMARY KEY,
          patient_name TEXT NOT NULL,
          patient_code TEXT,
          age_gender TEXT,
          referred_by TEXT DEFAULT 'Self',
          report_date TEXT,
          department_summary TEXT,
          complete_report_json JSONB NOT NULL DEFAULT '{}'::jsonb,
          updated_at TIMESTAMPTZ NOT NULL DEFAULT now()
        );

        CREATE TABLE IF NOT EXISTS public.arpan_billing_history (
          bill_key TEXT PRIMARY KEY,
          invoice_no TEXT,
          patient_name TEXT,
          total_amount NUMERIC(12,2) NOT NULL DEFAULT 0,
          paid_amount NUMERIC(12,2) NOT NULL DEFAULT 0,
          due_amount NUMERIC(12,2) NOT NULL DEFAULT 0,
          bill_json JSONB NOT NULL DEFAULT '{}'::jsonb,
          updated_at TIMESTAMPTZ NOT NULL DEFAULT now()
        );

        CREATE TABLE IF NOT EXISTS public.arpan_workspace_snapshots (
          snapshot_id TEXT PRIMARY KEY,
          lab_name TEXT,
          total_patients INTEGER NOT NULL DEFAULT 0,
          total_reports INTEGER NOT NULL DEFAULT 0,
          total_doctors INTEGER NOT NULL DEFAULT 0,
          full_storage_json JSONB NOT NULL DEFAULT '{}'::jsonb,
          updated_by TEXT,
          updated_at TIMESTAMPTZ NOT NULL DEFAULT now()
        );

        -- Enable Row Level Security (RLS) on all tables
        ALTER TABLE public.arpan_patients ENABLE ROW LEVEL SECURITY;
        ALTER TABLE public.arpan_referral_doctors ENABLE ROW LEVEL SECURITY;
        ALTER TABLE public.arpan_reports_history ENABLE ROW LEVEL SECURITY;
        ALTER TABLE public.arpan_billing_history ENABLE ROW LEVEL SECURITY;
        ALTER TABLE public.arpan_workspace_snapshots ENABLE ROW LEVEL SECURITY;

        -- Temporary lab sync policies for publishable key access.
        -- For strict multi-clinic production security, replace with authenticated JWT policies.
        DROP POLICY IF EXISTS "arpan_patients_rw" ON public.arpan_patients;
        CREATE POLICY "arpan_patients_rw" ON public.arpan_patients FOR ALL USING (true) WITH CHECK (true);

        DROP POLICY IF EXISTS "arpan_doctors_rw" ON public.arpan_referral_doctors;
        CREATE POLICY "arpan_doctors_rw" ON public.arpan_referral_doctors FOR ALL USING (true) WITH CHECK (true);

        DROP POLICY IF EXISTS "arpan_reports_rw" ON public.arpan_reports_history;
        CREATE POLICY "arpan_reports_rw" ON public.arpan_reports_history FOR ALL USING (true) WITH CHECK (true);

        DROP POLICY IF EXISTS "arpan_billing_rw" ON public.arpan_billing_history;
        CREATE POLICY "arpan_billing_rw" ON public.arpan_billing_history FOR ALL USING (true) WITH CHECK (true);

        DROP POLICY IF EXISTS "arpan_snapshots_rw" ON public.arpan_workspace_snapshots;
        CREATE POLICY "arpan_snapshots_rw" ON public.arpan_workspace_snapshots FOR ALL USING (true) WITH CHECK (true);
    """.trimIndent()
}
