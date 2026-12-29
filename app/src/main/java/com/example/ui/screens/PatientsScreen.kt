package com.example.ui.screens

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.Download
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.History
import androidx.compose.material.icons.outlined.People
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.example.data.AccountEntity
import com.example.data.BillingRecordEntity
import com.example.data.LabPermission
import com.example.data.LabReportEntity
import com.example.data.PatientEntity
import com.example.ui.components.EmptyStatePanel
import com.example.ui.components.NeutralPill
import com.example.ui.components.SectionHeader
import com.example.ui.theme.LabMonoTextStyle
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun PatientsScreen(
    activeAccount: AccountEntity,
    patients: List<PatientEntity>,
    reports: List<LabReportEntity>,
    bills: List<BillingRecordEntity>,
    onSavePatient: (PatientEntity) -> Unit,
    onDeletePatient: (PatientEntity) -> Unit,
    onExportCsv: suspend () -> String,
    onNotify: (String) -> Unit,
) {
    val canRegister = activeAccount.hasPermission(LabPermission.PATIENT_REGISTRATION)
    val canViewInfo = activeAccount.hasPermission(LabPermission.PATIENT_INFO) || activeAccount.hasPermission(LabPermission.PATIENT_RECORDS)
    val canExport = activeAccount.hasPermission(LabPermission.PATIENT_RECORDS)

    var query by remember { mutableStateOf("") }
    var editingPatient by remember { mutableStateOf<PatientEntity?>(null) }
    var showFormDialog by remember { mutableStateOf(false) }
    var historyPatient by remember { mutableStateOf<PatientEntity?>(null) }
    var confirmDelete by remember { mutableStateOf<PatientEntity?>(null) }

    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val csvLauncher = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("text/csv")) { uri ->
        if (uri != null) {
            scope.launch {
                val csv = onExportCsv()
                context.contentResolver.openOutputStream(uri)?.use { it.write(csv.toByteArray(Charsets.UTF_8)) }
                onNotify("Patient records exported to CSV.")
            }
        }
    }

    val filtered = remember(patients, query) {
        if (query.isBlank()) patients
        else patients.filter {
            it.fullName.contains(query, true) ||
                it.patientCode.contains(query, true) ||
                it.phone.contains(query, true) ||
                it.referredBy.contains(query, true)
        }
    }
    val dateFmt = SimpleDateFormat("dd MMM yyyy", Locale.US)

    Scaffold(
        floatingActionButton = {
            if (canRegister) {
                FloatingActionButton(
                    onClick = {
                        editingPatient = null
                        showFormDialog = true
                    },
                    modifier = Modifier.testTag("add_patient_fab"),
                ) {
                    Icon(Icons.Outlined.Add, contentDescription = "Register patient")
                }
            }
        }
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .padding(horizontal = 16.dp),
        ) {
            Spacer(modifier = Modifier.height(12.dp))
            SectionHeader(
                title = "Patients",
                subtitle = "${patients.size} registered offline",
                trailing = if (canExport && patients.isNotEmpty()) {
                    {
                        IconButton(
                            onClick = { csvLauncher.launch("arpan_patients_${System.currentTimeMillis()}.csv") },
                            modifier = Modifier.testTag("export_patients_csv_btn"),
                        ) {
                            Icon(Icons.Outlined.Download, contentDescription = "Export patients CSV")
                        }
                    }
                } else null,
            )
            Spacer(modifier = Modifier.height(10.dp))

            OutlinedTextField(
                value = query,
                onValueChange = { query = it },
                placeholder = { Text("Search name, patient ID, phone, doctor…") },
                leadingIcon = { Icon(Icons.Outlined.Search, contentDescription = null) },
                singleLine = true,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("patients_search_input"),
            )
            Spacer(modifier = Modifier.height(12.dp))

            if (!canViewInfo && !canRegister) {
                EmptyStatePanel(
                    icon = Icons.Outlined.People,
                    title = "Patient Access Restricted",
                    description = "Contact an administrator to grant Patient Information or Registration permission.",
                )
            } else if (filtered.isEmpty()) {
                EmptyStatePanel(
                    icon = Icons.Outlined.People,
                    title = if (patients.isEmpty()) "No Patients Registered" else "No Matches Found",
                    description = if (patients.isEmpty()) {
                        "Register your first patient to begin generating laboratory reports and invoices."
                    } else {
                        "Try adjusting your search query."
                    },
                    actionLabel = if (patients.isEmpty() && canRegister) "Register First Patient" else null,
                    onAction = if (patients.isEmpty() && canRegister) {
                        {
                            editingPatient = null
                            showFormDialog = true
                        }
                    } else null,
                )
            } else {
                LazyColumn(
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                    contentPadding = PaddingValues(bottom = 84.dp),
                ) {
                    items(filtered, key = { it.id }) { p ->
                        val rCount = reports.count { it.patientId == p.id }
                        Card(
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                            shape = MaterialTheme.shapes.large,
                        ) {
                            Column(modifier = Modifier.padding(14.dp)) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    modifier = Modifier.fillMaxWidth(),
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(p.fullName, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                                        Text(
                                            text = p.patientCode,
                                            style = LabMonoTextStyle,
                                            color = MaterialTheme.colorScheme.primary,
                                        )
                                    }
                                    NeutralPill("${p.age} ${p.ageUnit} • ${p.gender}")
                                }
                                Spacer(modifier = Modifier.height(6.dp))
                                Text(
                                    "Ph: ${p.phone.ifBlank { "—" }} • Ref: ${p.referredBy} • Reg: ${dateFmt.format(Date(p.createdAt))}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                                Spacer(modifier = Modifier.height(6.dp))
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Text(
                                        "$rCount report(s) linked",
                                        style = MaterialTheme.typography.labelMedium,
                                        color = MaterialTheme.colorScheme.secondary,
                                        fontWeight = FontWeight.SemiBold,
                                    )
                                    Row {
                                        IconButton(onClick = { historyPatient = p }) {
                                            Icon(Icons.Outlined.History, contentDescription = "View patient history", modifier = Modifier.size(20.dp))
                                        }
                                        if (canRegister || activeAccount.hasPermission(LabPermission.PATIENT_INFO)) {
                                            IconButton(onClick = {
                                                editingPatient = p
                                                showFormDialog = true
                                            }) {
                                                Icon(Icons.Outlined.Edit, contentDescription = "Edit patient", modifier = Modifier.size(20.dp))
                                            }
                                        }
                                        if (activeAccount.roleEnum.isAdminLike) {
                                            IconButton(onClick = { confirmDelete = p }) {
                                                Icon(Icons.Outlined.Delete, contentDescription = "Delete patient", tint = MaterialTheme.colorScheme.error, modifier = Modifier.size(20.dp))
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    if (showFormDialog) {
        PatientFormDialog(
            initial = editingPatient,
            onDismiss = { showFormDialog = false },
            onSave = {
                onSavePatient(it)
                showFormDialog = false
            },
        )
    }

    historyPatient?.let { p ->
        val pReports = reports.filter { it.patientId == p.id }
        val pBills = bills.filter { it.patientId == p.id }
        AlertDialog(
            onDismissRequest = { historyPatient = null },
            title = { Text("${p.fullName} — History") },
            text = {
                Column(
                    modifier = Modifier.verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Text("ID: ${p.patientCode} • ${p.age} ${p.ageUnit}, ${p.gender}", style = MaterialTheme.typography.bodySmall)
                    if (p.address.isNotBlank()) Text("Address: ${p.address}", style = MaterialTheme.typography.bodySmall)
                    Spacer(modifier = Modifier.height(6.dp))
                    Text("Lab Reports (${pReports.size})", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                    if (pReports.isEmpty()) Text("No reports yet.", style = MaterialTheme.typography.bodySmall)
                    pReports.forEach {
                        Text("• ${it.reportNumber}: ${it.departmentSummary} [${it.statusEnum.displayName}]", style = MaterialTheme.typography.bodySmall)
                    }
                    Spacer(modifier = Modifier.height(6.dp))
                    Text("Invoices (${pBills.size})", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                    if (pBills.isEmpty()) Text("No invoices yet.", style = MaterialTheme.typography.bodySmall)
                    pBills.forEach {
                        Text("• ${it.invoiceNumber}: ₹${it.netTotal.toInt()} (Paid ₹${it.paidAmount.toInt()}, Due ₹${it.dueAmount.toInt()})", style = MaterialTheme.typography.bodySmall)
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { historyPatient = null }) { Text("Close") }
            },
        )
    }

    confirmDelete?.let { p ->
        AlertDialog(
            onDismissRequest = { confirmDelete = null },
            title = { Text("Delete Patient?") },
            text = { Text("Remove ${p.fullName} (${p.patientCode}) from the local database?") },
            confirmButton = {
                Button(onClick = {
                    onDeletePatient(p)
                    confirmDelete = null
                }) { Text("Delete") }
            },
            dismissButton = {
                TextButton(onClick = { confirmDelete = null }) { Text("Cancel") }
            },
        )
    }
}

@Composable
private fun PatientFormDialog(
    initial: PatientEntity?,
    onDismiss: () -> Unit,
    onSave: (PatientEntity) -> Unit,
) {
    var fullName by remember { mutableStateOf(initial?.fullName ?: "") }
    var ageText by remember { mutableStateOf(initial?.age?.toString() ?: "") }
    var ageUnit by remember { mutableStateOf(initial?.ageUnit ?: "Yrs") }
    var gender by remember { mutableStateOf(initial?.gender ?: "Male") }
    var phone by remember { mutableStateOf(initial?.phone ?: "") }
    var address by remember { mutableStateOf(initial?.address ?: "") }
    var referredBy by remember { mutableStateOf(initial?.referredBy ?: "Self") }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (initial == null) "Register Patient" else "Edit Patient") },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                OutlinedTextField(
                    value = fullName,
                    onValueChange = { fullName = it },
                    label = { Text("Full Name *") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("patient_name_input"),
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                    OutlinedTextField(
                        value = ageText,
                        onValueChange = { ageText = it.filter(Char::isDigit) },
                        label = { Text("Age *") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        singleLine = true,
                        modifier = Modifier.weight(1f).testTag("patient_age_input"),
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(4.dp), verticalAlignment = Alignment.CenterVertically) {
                        listOf("Yrs", "Mos", "Days").forEach { unit ->
                            FilterChip(selected = ageUnit == unit, onClick = { ageUnit = unit }, label = { Text(unit) })
                        }
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf("Male", "Female", "Other").forEach { g ->
                        FilterChip(selected = gender == g, onClick = { gender = g }, label = { Text(g) })
                    }
                }
                OutlinedTextField(
                    value = phone,
                    onValueChange = { phone = it },
                    label = { Text("Phone") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                OutlinedTextField(
                    value = referredBy,
                    onValueChange = { referredBy = it },
                    label = { Text("Referred By (Doctor / Clinic)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                OutlinedTextField(
                    value = address,
                    onValueChange = { address = it },
                    label = { Text("Address") },
                    maxLines = 2,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val age = ageText.toIntOrNull() ?: 0
                    onSave(
                        (initial ?: PatientEntity(patientCode = "", fullName = fullName.trim(), age = age)).copy(
                            fullName = fullName.trim(),
                            age = age,
                            ageUnit = ageUnit,
                            gender = gender,
                            phone = phone.trim(),
                            address = address.trim(),
                            referredBy = referredBy.trim().ifBlank { "Self" },
                        )
                    )
                },
                enabled = fullName.isNotBlank() && (ageText.toIntOrNull() ?: 0) >= 0,
                modifier = Modifier.testTag("patient_save_btn"),
            ) { Text("Save") }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        },
    )
}
