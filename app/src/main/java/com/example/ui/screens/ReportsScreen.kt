package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.Description
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.Visibility
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.ExposedDropdownMenuDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.MenuAnchorType
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.AccountEntity
import com.example.data.LabPermission
import com.example.data.LabReportEntity
import com.example.data.LabSettingsEntity
import com.example.data.PatientEntity
import com.example.data.ReportResultItem
import com.example.data.ReportStatus
import com.example.data.ReportTemplate
import com.example.data.ResultFlag
import com.example.data.TestCatalogEntity
import com.example.data.evaluateResultFlag
import com.example.ui.components.AlertPill
import com.example.ui.components.EmptyStatePanel
import com.example.ui.components.NeutralPill
import com.example.ui.components.SectionHeader
import com.example.ui.components.SuccessPill
import com.example.ui.components.WarningPill
import com.example.ui.theme.LabMonoTextStyle
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun ReportsScreen(
    activeAccount: AccountEntity,
    settings: LabSettingsEntity,
    patients: List<PatientEntity>,
    catalog: List<TestCatalogEntity>,
    reports: List<LabReportEntity>,
    onSaveReport: (LabReportEntity, Boolean) -> Unit,
    onDeleteReport: (LabReportEntity) -> Unit,
    onOpenPreview: (LabReportEntity) -> Unit,
) {
    val canGenerate = activeAccount.hasPermission(LabPermission.REPORT_GENERATION)
    val canEdit = activeAccount.hasPermission(LabPermission.REPORT_EDITING)
    val canPrint = activeAccount.hasPermission(LabPermission.REPORT_PRINTING)

    var statusFilter by remember { mutableStateOf<ReportStatus?>(null) }
    var editingReport by remember { mutableStateOf<LabReportEntity?>(null) }
    var showEditor by remember { mutableStateOf(false) }

    val filtered = remember(reports, statusFilter) {
        if (statusFilter == null) reports else reports.filter { it.statusEnum == statusFilter }
    }
    val dateFmt = SimpleDateFormat("dd MMM yyyy, hh:mm a", Locale.US)

    Scaffold(
        floatingActionButton = {
            if (canGenerate && patients.isNotEmpty()) {
                FloatingActionButton(
                    onClick = {
                        editingReport = null
                        showEditor = true
                    },
                    modifier = Modifier.testTag("add_report_fab"),
                ) {
                    Icon(Icons.Outlined.Add, contentDescription = "Create lab report")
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
                title = "Laboratory Reports",
                subtitle = "${reports.size} saved • 4 clinical templates",
            )
            Spacer(modifier = Modifier.height(10.dp))

            Row(
                modifier = Modifier.horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                FilterChip(selected = statusFilter == null, onClick = { statusFilter = null }, label = { Text("All (${reports.size})") })
                ReportStatus.entries.forEach { st ->
                    val count = reports.count { it.statusEnum == st }
                    FilterChip(
                        selected = statusFilter == st,
                        onClick = { statusFilter = if (statusFilter == st) null else st },
                        label = { Text("${st.displayName} ($count)") },
                    )
                }
            }
            Spacer(modifier = Modifier.height(10.dp))

            if (!canGenerate && !canEdit && !canPrint) {
                EmptyStatePanel(
                    icon = Icons.Outlined.Description,
                    title = "Report Access Restricted",
                    description = "Ask an administrator to grant Report Generation, Editing, or Printing permission.",
                )
            } else if (filtered.isEmpty()) {
                EmptyStatePanel(
                    icon = Icons.Outlined.Description,
                    title = if (reports.isEmpty()) "No Laboratory Reports Yet" else "No Reports in Filter",
                    description = if (patients.isEmpty()) {
                        "Register a patient first, then create structured pathology reports with auto-flagged abnormal ranges."
                    } else {
                        "Tap the + button to generate a report using templates and your reference catalog."
                    },
                    actionLabel = if (patients.isNotEmpty() && canGenerate) "Generate First Report" else null,
                    onAction = if (patients.isNotEmpty() && canGenerate) {
                        {
                            editingReport = null
                            showEditor = true
                        }
                    } else null,
                )
            } else {
                LazyColumn(
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                    contentPadding = PaddingValues(bottom = 84.dp),
                ) {
                    items(filtered, key = { it.id }) { report ->
                        val itemsList = remember(report.resultsJson) { ReportResultItem.listFromJson(report.resultsJson) }
                        val abnormalCount = itemsList.count {
                            it.flag == ResultFlag.HIGH || it.flag == ResultFlag.LOW || it.flag == ResultFlag.CRITICAL
                        }
                        Card(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { onOpenPreview(report) },
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                            shape = MaterialTheme.shapes.large,
                        ) {
                            Column(modifier = Modifier.padding(14.dp)) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(report.patientNameSnapshot, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                                        Text(
                                            "${report.reportNumber} • ${report.patientAgeGenderSnapshot}",
                                            style = LabMonoTextStyle,
                                            color = MaterialTheme.colorScheme.primary,
                                        )
                                    }
                                    when (report.statusEnum) {
                                        ReportStatus.DELIVERED -> SuccessPill("Delivered")
                                        ReportStatus.VERIFIED -> NeutralPill("Verified")
                                        ReportStatus.DRAFT -> WarningPill("Draft")
                                    }
                                }
                                Spacer(modifier = Modifier.height(6.dp))
                                Text(
                                    "${report.departmentSummary} • ${itemsList.size} parameters • ${report.templateEnum.displayName}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                Text(
                                    dateFmt.format(Date(report.createdAt)),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                                Spacer(modifier = Modifier.height(6.dp))
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    if (abnormalCount > 0) {
                                        AlertPill("$abnormalCount flagged")
                                    } else {
                                        SuccessPill("All normal / text")
                                    }
                                    Row {
                                        IconButton(onClick = { onOpenPreview(report) }) {
                                            Icon(Icons.Outlined.Visibility, contentDescription = "Preview report", modifier = Modifier.size(20.dp))
                                        }
                                        if (canEdit) {
                                            IconButton(onClick = {
                                                editingReport = report
                                                showEditor = true
                                            }) {
                                                Icon(Icons.Outlined.Edit, contentDescription = "Edit report", modifier = Modifier.size(20.dp))
                                            }
                                        }
                                        if (activeAccount.roleEnum.isAdminLike) {
                                            IconButton(onClick = { onDeleteReport(report) }) {
                                                Icon(Icons.Outlined.Delete, contentDescription = "Delete report", tint = MaterialTheme.colorScheme.error, modifier = Modifier.size(20.dp))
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

    if (showEditor) {
        ReportEditorDialog(
            initial = editingReport,
            settings = settings,
            patients = patients,
            catalog = catalog,
            onDismiss = { showEditor = false },
            onSave = { report, previewAfter ->
                onSaveReport(report, previewAfter)
                showEditor = false
            },
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ReportEditorDialog(
    initial: LabReportEntity?,
    settings: LabSettingsEntity,
    patients: List<PatientEntity>,
    catalog: List<TestCatalogEntity>,
    onDismiss: () -> Unit,
    onSave: (LabReportEntity, Boolean) -> Unit,
) {
    val initialPatient = remember(initial, patients) {
        patients.find { it.id == initial?.patientId } ?: patients.firstOrNull()
    }
    var selectedPatient by remember { mutableStateOf(initialPatient) }
    var patientExpanded by remember { mutableStateOf(false) }

    var template by remember {
        mutableStateOf(
            initial?.templateEnum
                ?: ReportTemplate.entries.find { it.name == settings.defaultTemplate }
                ?: ReportTemplate.CLASSIC_CLINICAL
        )
    }
    var techNotes by remember { mutableStateOf(initial?.technicianNotes ?: "") }
    var pathNotes by remember { mutableStateOf(initial?.pathologistNotes ?: "") }

    val resultRows = remember {
        mutableStateListOf<ReportResultItem>().apply {
            if (initial != null) addAll(ReportResultItem.listFromJson(initial.resultsJson))
        }
    }
    var showCatalogPicker by remember { mutableStateOf(false) }
    var customDept by remember { mutableStateOf("General") }
    var customName by remember { mutableStateOf("") }
    var customUnit by remember { mutableStateOf("") }
    var customRef by remember { mutableStateOf("") }
    var showCustomAdd by remember { mutableStateOf(false) }

    val departments = remember(catalog) { catalog.map { it.department }.distinct() }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (initial == null) "Generate Lab Report" else "Edit ${initial.reportNumber}") },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                ExposedDropdownMenuBox(expanded = patientExpanded, onExpandedChange = { patientExpanded = it }) {
                    OutlinedTextField(
                        value = selectedPatient?.let { "${it.fullName} (${it.age}${it.ageUnit}/${it.gender.take(1)})" } ?: "Select Patient",
                        onValueChange = {},
                        readOnly = true,
                        label = { Text("Patient *") },
                        trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(patientExpanded) },
                        modifier = Modifier.fillMaxWidth().menuAnchor(MenuAnchorType.PrimaryNotEditable),
                    )
                    ExposedDropdownMenu(expanded = patientExpanded, onDismissRequest = { patientExpanded = false }) {
                        patients.forEach { p ->
                            DropdownMenuItem(
                                text = { Text("${p.fullName} (${p.patientCode})") },
                                onClick = {
                                    selectedPatient = p
                                    patientExpanded = false
                                }
                            )
                        }
                    }
                }

                Text("Report Template", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold)
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    ReportTemplate.entries.forEach { tpl ->
                        FilterChip(
                            selected = template == tpl,
                            onClick = { template = tpl },
                            label = { Text(tpl.displayName, maxLines = 1) },
                        )
                    }
                }

                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(onClick = { showCatalogPicker = !showCatalogPicker }, modifier = Modifier.weight(1f)) {
                        Text(if (showCatalogPicker) "Hide Tests" else "Add From Catalog")
                    }
                    OutlinedButton(onClick = { showCustomAdd = !showCustomAdd }, modifier = Modifier.weight(1f)) {
                        Text("Custom Test")
                    }
                }

                if (showCatalogPicker) {
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text("Quick-add department panel:", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold)
                        Row(
                            modifier = Modifier.horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            departments.forEach { dept ->
                                FilterChip(
                                    selected = false,
                                    onClick = {
                                        val p = selectedPatient ?: return@FilterChip
                                        catalog.filter { it.department == dept }.forEach { t ->
                                            if (resultRows.none { it.testName == t.testName }) {
                                                resultRows.add(
                                                    ReportResultItem(
                                                        testId = t.id,
                                                        department = t.department,
                                                        testName = t.testName,
                                                        value = "",
                                                        unit = t.unit,
                                                        refRange = t.refRangeFor(p.gender, p.age, p.ageUnit),
                                                        method = t.method,
                                                    )
                                                )
                                            }
                                        }
                                    },
                                    label = { Text("+ $dept") },
                                )
                            }
                        }
                        catalog.forEach { t ->
                            val included = resultRows.any { it.testName == t.testName }
                            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                                Checkbox(
                                    checked = included,
                                    onCheckedChange = { checked ->
                                        val p = selectedPatient
                                        if (checked && !included && p != null) {
                                            resultRows.add(
                                                ReportResultItem(
                                                    testId = t.id,
                                                    department = t.department,
                                                    testName = t.testName,
                                                    value = "",
                                                    unit = t.unit,
                                                    refRange = t.refRangeFor(p.gender, p.age, p.ageUnit),
                                                    method = t.method,
                                                )
                                            )
                                        } else if (!checked) {
                                            resultRows.removeAll { it.testName == t.testName }
                                        }
                                    }
                                )
                                Text("${t.testName} (${t.department})", style = MaterialTheme.typography.bodySmall, modifier = Modifier.weight(1f))
                            }
                        }
                    }
                }

                if (showCustomAdd) {
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        OutlinedTextField(value = customDept, onValueChange = { customDept = it }, label = { Text("Department") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                        OutlinedTextField(value = customName, onValueChange = { customName = it }, label = { Text("Test Name") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            OutlinedTextField(value = customUnit, onValueChange = { customUnit = it }, label = { Text("Unit") }, singleLine = true, modifier = Modifier.weight(1f))
                            OutlinedTextField(value = customRef, onValueChange = { customRef = it }, label = { Text("Ref Range") }, singleLine = true, modifier = Modifier.weight(1f))
                        }
                        Button(
                            onClick = {
                                resultRows.add(
                                    ReportResultItem(
                                        department = customDept.ifBlank { "General" },
                                        testName = customName.trim(),
                                        value = "",
                                        unit = customUnit.trim(),
                                        refRange = customRef.trim(),
                                    )
                                )
                                customName = ""
                                customUnit = ""
                                customRef = ""
                                showCustomAdd = false
                            },
                            enabled = customName.isNotBlank(),
                        ) { Text("Add Parameter") }
                    }
                }

                HorizontalDivider()
                Text("Result Entries (${resultRows.size})", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold)
                resultRows.forEachIndexed { idx, row ->
                    val autoFlag = if (settings.autoFlagAbnormal) evaluateResultFlag(row.value, row.refRange) else ResultFlag.TEXT
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween, modifier = Modifier.fillMaxWidth()) {
                            Text("${row.testName} (${row.refRange} ${row.unit})", style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
                            if (autoFlag == ResultFlag.HIGH || autoFlag == ResultFlag.LOW || autoFlag == ResultFlag.CRITICAL) {
                                AlertPill(autoFlag.badge)
                            } else if (autoFlag == ResultFlag.NORMAL) {
                                SuccessPill("N")
                            }
                            IconButton(onClick = { resultRows.removeAt(idx) }) {
                                Icon(Icons.Outlined.Delete, contentDescription = "Remove test", modifier = Modifier.size(18.dp))
                            }
                        }
                        OutlinedTextField(
                            value = row.value,
                            onValueChange = { newVal ->
                                val f = if (settings.autoFlagAbnormal) evaluateResultFlag(newVal, row.refRange) else ResultFlag.TEXT
                                resultRows[idx] = row.copy(value = newVal, flag = f)
                            },
                            placeholder = { Text("Enter result value") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }
                }

                OutlinedTextField(
                    value = techNotes,
                    onValueChange = { techNotes = it },
                    label = { Text("Technician Notes") },
                    maxLines = 2,
                    modifier = Modifier.fillMaxWidth(),
                )
                OutlinedTextField(
                    value = pathNotes,
                    onValueChange = { pathNotes = it },
                    label = { Text("Pathologist Clinical Remarks") },
                    maxLines = 2,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        },
        confirmButton = {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                TextButton(
                    onClick = {
                        val p = selectedPatient ?: return@TextButton
                        val depts = resultRows.map { it.department }.distinct().joinToString(", ").ifBlank { "General" }
                        onSave(
                            (initial ?: LabReportEntity(
                                reportNumber = "",
                                patientId = p.id,
                                patientNameSnapshot = p.fullName,
                                patientCodeSnapshot = p.patientCode,
                                patientAgeGenderSnapshot = "${p.age} ${p.ageUnit} / ${p.gender}",
                                referredBySnapshot = p.referredBy,
                                departmentSummary = depts,
                                resultsJson = ReportResultItem.listToJson(resultRows),
                            )).copy(
                                patientId = p.id,
                                patientNameSnapshot = p.fullName,
                                patientCodeSnapshot = p.patientCode,
                                patientAgeGenderSnapshot = "${p.age} ${p.ageUnit} / ${p.gender}",
                                referredBySnapshot = p.referredBy,
                                templateName = template.name,
                                departmentSummary = depts,
                                resultsJson = ReportResultItem.listToJson(resultRows),
                                technicianNotes = techNotes.trim(),
                                pathologistNotes = pathNotes.trim(),
                            ),
                            false,
                        )
                    },
                    enabled = selectedPatient != null && resultRows.isNotEmpty(),
                ) { Text("Save") }
                Button(
                    onClick = {
                        val p = selectedPatient ?: return@Button
                        val depts = resultRows.map { it.department }.distinct().joinToString(", ").ifBlank { "General" }
                        onSave(
                            (initial ?: LabReportEntity(
                                reportNumber = "",
                                patientId = p.id,
                                patientNameSnapshot = p.fullName,
                                patientCodeSnapshot = p.patientCode,
                                patientAgeGenderSnapshot = "${p.age} ${p.ageUnit} / ${p.gender}",
                                referredBySnapshot = p.referredBy,
                                departmentSummary = depts,
                                resultsJson = ReportResultItem.listToJson(resultRows),
                            )).copy(
                                patientId = p.id,
                                patientNameSnapshot = p.fullName,
                                patientCodeSnapshot = p.patientCode,
                                patientAgeGenderSnapshot = "${p.age} ${p.ageUnit} / ${p.gender}",
                                referredBySnapshot = p.referredBy,
                                templateName = template.name,
                                departmentSummary = depts,
                                resultsJson = ReportResultItem.listToJson(resultRows),
                                technicianNotes = techNotes.trim(),
                                pathologistNotes = pathNotes.trim(),
                            ),
                            true,
                        )
                    },
                    enabled = selectedPatient != null && resultRows.isNotEmpty(),
                    modifier = Modifier.testTag("report_save_preview_btn"),
                ) { Text("Save & Preview") }
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        },
    )
}
