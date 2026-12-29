package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.PictureAsPdf
import androidx.compose.material.icons.outlined.Print
import androidx.compose.material.icons.outlined.Send
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.data.AccountEntity
import com.example.data.LabPermission
import com.example.data.LabReportEntity
import com.example.data.LabSettingsEntity
import com.example.data.ReportResultItem
import com.example.data.ReportStatus
import com.example.data.ReportTemplate
import com.example.data.ResultFlag
import com.example.ui.components.ArpanLabLogoImage
import com.example.ui.theme.LabCrimson
import com.example.ui.theme.LabMonoTextStyle
import com.example.ui.theme.LabNavy
import com.example.ui.theme.LabTeal
import com.example.util.ReportPdfAndPrint
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ReportPreviewScreen(
    report: LabReportEntity,
    settings: LabSettingsEntity,
    activeAccount: AccountEntity,
    onBack: () -> Unit,
    onUpdateStatus: (LabReportEntity, ReportStatus) -> Unit,
    onNotify: (String) -> Unit,
) {
    BackHandler(onBack = onBack)

    var previewTemplate by remember(report.id, report.templateName) { mutableStateOf(report.templateEnum) }
    val effectiveReport = remember(report, previewTemplate) {
        report.copy(templateName = previewTemplate.name)
    }
    val results = remember(report.resultsJson) { ReportResultItem.listFromJson(report.resultsJson) }
    val grouped = remember(results) { results.groupBy { it.department.ifBlank { "General" } } }
    val canPrint = activeAccount.hasPermission(LabPermission.REPORT_PRINTING)
    val canDeliver = activeAccount.hasPermission(LabPermission.REPORT_DELIVERY)
    val dateFmt = SimpleDateFormat("dd MMM yyyy, hh:mm a", Locale.US)

    val context = LocalContext.current
    val savePdfLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("application/pdf")
    ) { uri ->
        if (uri != null) {
            val doc = ReportPdfAndPrint.buildReportPdfDocument(context, effectiveReport, settings)
            context.contentResolver.openOutputStream(uri)?.use { ReportPdfAndPrint.writeDocumentToStream(doc, it) }
            onNotify("Saved ${report.reportNumber}.pdf successfully.")
        }
    }

    Scaffold(
        modifier = Modifier.safeDrawingPadding(),
        topBar = {
            TopAppBar(
                title = { Text("Report Preview • ${report.reportNumber}") },
                navigationIcon = {
                    IconButton(onClick = onBack, modifier = Modifier.testTag("preview_back_btn")) {
                        Icon(Icons.AutoMirrored.Outlined.ArrowBack, contentDescription = "Back to reports")
                    }
                },
                actions = {
                    if (canPrint) {
                        IconButton(
                            onClick = { ReportPdfAndPrint.shareReportPdf(context, effectiveReport, settings) },
                            modifier = Modifier.testTag("preview_share_pdf_btn"),
                        ) {
                            Icon(Icons.Outlined.Share, contentDescription = "Share PDF")
                        }
                        IconButton(
                            onClick = { ReportPdfAndPrint.printReport(context, effectiveReport, settings) },
                            modifier = Modifier.testTag("preview_print_btn"),
                        ) {
                            Icon(Icons.Outlined.Print, contentDescription = "Print report")
                        }
                    }
                }
            )
        },
        bottomBar = {
            if (canPrint || canDeliver) {
                Surface(tonalElevation = 3.dp, shadowElevation = 4.dp) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 10.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        if (canPrint) {
                            OutlinedButton(
                                onClick = { savePdfLauncher.launch("${report.reportNumber}.pdf") },
                                modifier = Modifier.weight(1f).testTag("preview_save_pdf_btn"),
                            ) {
                                Icon(Icons.Outlined.PictureAsPdf, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("Save PDF", maxLines = 1)
                            }
                        }
                        if (canDeliver && report.statusEnum == ReportStatus.DRAFT) {
                            Button(
                                onClick = { onUpdateStatus(effectiveReport, ReportStatus.VERIFIED) },
                                modifier = Modifier.weight(1f).testTag("preview_verify_btn"),
                            ) {
                                Icon(Icons.Outlined.CheckCircle, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("Verify", maxLines = 1)
                            }
                        } else if (canDeliver && report.statusEnum == ReportStatus.VERIFIED) {
                            Button(
                                onClick = { onUpdateStatus(effectiveReport, ReportStatus.DELIVERED) },
                                modifier = Modifier.weight(1f).testTag("preview_deliver_btn"),
                            ) {
                                Icon(Icons.Outlined.Send, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("Deliver", maxLines = 1)
                            }
                        }
                    }
                }
            }
        }
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            // Live Template Switcher
            Row(
                modifier = Modifier.horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                ReportTemplate.entries.forEach { tpl ->
                    FilterChip(
                        selected = previewTemplate == tpl,
                        onClick = { previewTemplate = tpl },
                        label = { Text(tpl.displayName) },
                    )
                }
            }

            // Paper Sheet Card (always crisp white for authentic printed report preview)
            Card(
                colors = CardDefaults.cardColors(containerColor = Color.White),
                border = BorderStroke(1.dp, Color(0xFFCBD5E1)),
                shape = RoundedCornerShape(8.dp),
                elevation = CardDefaults.cardElevation(defaultElevation = 3.dp),
            ) {
                Column(modifier = Modifier.fillMaxWidth()) {
                    // Letterhead
                    if (previewTemplate == ReportTemplate.MODERN_TEAL) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .background(Brush.horizontalGradient(listOf(LabNavy, LabTeal)))
                                .padding(16.dp),
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                ArpanLabLogoImage(size = 50.dp)
                                Spacer(modifier = Modifier.width(12.dp))
                                Column {
                                    Text(settings.labName.uppercase(), style = MaterialTheme.typography.titleLarge, color = Color.White, fontWeight = FontWeight.Bold)
                                    Text(settings.tagline, style = MaterialTheme.typography.bodySmall, color = Color(0xFFE0F2FE))
                                    Text("${settings.address} • Ph: ${settings.phone}", style = MaterialTheme.typography.labelSmall, color = Color(0xFFCCFBF1))
                                }
                            }
                        }
                    } else {
                        Column(modifier = Modifier.padding(16.dp)) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                ArpanLabLogoImage(size = 48.dp)
                                Spacer(modifier = Modifier.width(12.dp))
                                Column {
                                    Text(settings.labName.uppercase(), style = MaterialTheme.typography.titleLarge, color = LabNavy, fontWeight = FontWeight.Bold)
                                    Text(settings.tagline, style = MaterialTheme.typography.bodySmall, color = LabTeal, fontWeight = FontWeight.SemiBold)
                                    Text("${settings.address} • Ph: ${settings.phone} • Reg: ${settings.regNumber}", style = MaterialTheme.typography.labelSmall, color = Color(0xFF475569))
                                }
                            }
                            Spacer(modifier = Modifier.height(10.dp))
                            HorizontalDivider(thickness = 2.dp, color = LabNavy)
                            Spacer(modifier = Modifier.height(2.dp))
                            HorizontalDivider(thickness = 1.dp, color = LabTeal)
                        }
                    }

                    // Patient Meta Box
                    Surface(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 10.dp),
                        color = Color(0xFFF8FAFC),
                        border = BorderStroke(1.dp, Color(0xFFE2E8F0)),
                        shape = RoundedCornerShape(6.dp),
                    ) {
                        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                Text("Patient: ${report.patientNameSnapshot}", style = MaterialTheme.typography.bodyMedium, color = Color(0xFF0F172A), fontWeight = FontWeight.Bold)
                                Text(report.reportNumber, style = LabMonoTextStyle, color = LabNavy, fontWeight = FontWeight.Bold)
                            }
                            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                Text("ID: ${report.patientCodeSnapshot} • ${report.patientAgeGenderSnapshot}", style = MaterialTheme.typography.bodySmall, color = Color(0xFF334155))
                                Text("Ref: ${report.referredBySnapshot}", style = MaterialTheme.typography.bodySmall, color = Color(0xFF334155))
                            }
                            Text("Date: ${dateFmt.format(Date(report.createdAt))} • Status: ${report.statusEnum.displayName}", style = MaterialTheme.typography.labelSmall, color = Color(0xFF64748B))
                        }
                    }

                    // Department Tables
                    val rowVPadding = if (previewTemplate == ReportTemplate.COMPACT_SINGLE) 4.dp else 8.dp
                    grouped.forEach { (dept, items) ->
                        Column(modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp)) {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .background(
                                        if (previewTemplate == ReportTemplate.MODERN_TEAL) LabTeal else Color(0xFFEFF6FA),
                                        RoundedCornerShape(4.dp),
                                    )
                                    .padding(horizontal = 10.dp, vertical = 5.dp),
                            ) {
                                Text(
                                    text = dept.uppercase(),
                                    style = MaterialTheme.typography.labelLarge,
                                    color = if (previewTemplate == ReportTemplate.MODERN_TEAL) Color.White else LabNavy,
                                    fontWeight = FontWeight.Bold,
                                )
                            }
                            // Table Header
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .background(LabNavy)
                                    .padding(horizontal = 8.dp, vertical = 5.dp),
                            ) {
                                Text("TEST", style = MaterialTheme.typography.labelSmall, color = Color.White, fontWeight = FontWeight.Bold, modifier = Modifier.weight(2.0f))
                                Text("RESULT", style = MaterialTheme.typography.labelSmall, color = Color.White, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1.1f))
                                Text("REF RANGE", style = MaterialTheme.typography.labelSmall, color = Color.White, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1.3f))
                            }
                            items.forEachIndexed { idx, item ->
                                val isAbnormal = item.flag == ResultFlag.HIGH || item.flag == ResultFlag.LOW || item.flag == ResultFlag.CRITICAL
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .background(if (idx % 2 == 1) Color(0xFFF8FAFC) else Color.White)
                                        .padding(horizontal = 8.dp, vertical = rowVPadding),
                                ) {
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Text(
                                            text = item.testName,
                                            style = MaterialTheme.typography.bodySmall,
                                            color = Color(0xFF0F172A),
                                            modifier = Modifier.weight(2.0f),
                                        )
                                        Text(
                                            text = buildString {
                                                append(item.value.ifBlank { "—" })
                                                if (item.unit.isNotBlank()) append(" ${item.unit}")
                                                if (isAbnormal) append(" [${item.flag.badge}]")
                                            },
                                            style = LabMonoTextStyle.copy(
                                                fontWeight = if (isAbnormal) FontWeight.Bold else FontWeight.Normal,
                                                color = if (isAbnormal) LabCrimson else Color(0xFF0F172A),
                                            ),
                                            modifier = Modifier.weight(1.1f),
                                        )
                                        Text(
                                            text = item.refRange,
                                            style = LabMonoTextStyle.copy(color = Color(0xFF475569)),
                                            modifier = Modifier.weight(1.3f),
                                        )
                                    }
                                    if (previewTemplate == ReportTemplate.DETAILED_MULTIPAGE && item.method.isNotBlank()) {
                                        Text(
                                            text = "Method: ${item.method}",
                                            style = MaterialTheme.typography.labelSmall,
                                            fontStyle = FontStyle.Italic,
                                            color = Color(0xFF64748B),
                                        )
                                    }
                                }
                                HorizontalDivider(color = Color(0xFFE2E8F0))
                            }
                        }
                    }

                    // Remarks
                    if (report.technicianNotes.isNotBlank() || report.pathologistNotes.isNotBlank()) {
                        Surface(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp, vertical = 8.dp),
                            color = Color(0xFFF8FAFC),
                            border = BorderStroke(1.dp, Color(0xFFE2E8F0)),
                            shape = RoundedCornerShape(6.dp),
                        ) {
                            Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                                Text("CLINICAL REMARKS", style = MaterialTheme.typography.labelSmall, color = LabNavy, fontWeight = FontWeight.Bold)
                                if (report.technicianNotes.isNotBlank()) Text("Tech: ${report.technicianNotes}", style = MaterialTheme.typography.bodySmall, color = Color(0xFF334155))
                                if (report.pathologistNotes.isNotBlank()) Text("Pathologist: ${report.pathologistNotes}", style = MaterialTheme.typography.bodySmall, color = Color(0xFF334155))
                            }
                        }
                    }

                    // Signature Block
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 18.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Column {
                            Text(settings.labTechnicianName, style = MaterialTheme.typography.bodySmall, color = LabNavy, fontWeight = FontWeight.Bold)
                            Text("Checked By", style = MaterialTheme.typography.labelSmall, color = Color(0xFF64748B))
                        }
                        Column(horizontalAlignment = Alignment.End) {
                            Text(report.verifiedByName.ifBlank { settings.pathologistName }, style = MaterialTheme.typography.bodySmall, color = LabNavy, fontWeight = FontWeight.Bold)
                            Text(settings.pathologistQual, style = MaterialTheme.typography.labelSmall, color = Color(0xFF64748B))
                        }
                    }

                    // Footer
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(Color(0xFFF1F5F9))
                            .padding(horizontal = 16.dp, vertical = 8.dp),
                    ) {
                        Text(settings.footerNote, style = MaterialTheme.typography.labelSmall, color = Color(0xFF475569))
                    }
                }
            }
        }
    }
}
