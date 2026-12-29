package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AccountBalanceWallet
import androidx.compose.material.icons.outlined.Backup
import androidx.compose.material.icons.outlined.Calculate
import androidx.compose.material.icons.outlined.Description
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.OfflinePin
import androidx.compose.material.icons.outlined.PendingActions
import androidx.compose.material.icons.outlined.People
import androidx.compose.material.icons.outlined.PersonAdd
import androidx.compose.material.icons.outlined.PostAdd
import androidx.compose.material.icons.outlined.ReceiptLong
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.AccountEntity
import com.example.data.BillingRecordEntity
import com.example.data.LabPermission
import com.example.data.LabReportEntity
import com.example.data.LabSettingsEntity
import com.example.data.PatientEntity
import com.example.data.ReportStatus
import com.example.ui.WorkspaceTab
import com.example.ui.components.MetricCard
import com.example.ui.components.NeutralPill
import com.example.ui.components.SectionHeader
import com.example.ui.components.SuccessPill
import com.example.ui.components.WarningPill
import com.example.ui.theme.LabAmber
import com.example.ui.theme.LabCrimson
import com.example.ui.theme.LabEmerald
import com.example.ui.theme.LabNavy
import com.example.ui.theme.LabTeal
import com.example.ui.theme.LabTealLight
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun DashboardScreen(
    activeAccount: AccountEntity,
    settings: LabSettingsEntity,
    patients: List<PatientEntity>,
    reports: List<LabReportEntity>,
    bills: List<BillingRecordEntity>,
    onNavigateTab: (WorkspaceTab) -> Unit,
    onOpenReportPreview: (LabReportEntity) -> Unit,
    onOpenToolsSection: (String) -> Unit,
) {
    if (!activeAccount.hasPermission(LabPermission.DASHBOARD_ACCESS)) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(24.dp),
            contentAlignment = Alignment.Center,
        ) {
            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
            ) {
                Column(
                    modifier = Modifier.padding(24.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Icon(Icons.Outlined.Lock, contentDescription = null, tint = LabAmber, modifier = Modifier.size(40.dp))
                    Spacer(modifier = Modifier.height(10.dp))
                    Text("Dashboard Access Restricted", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        "Ask an administrator to enable Dashboard Access permission for your staff account.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
        return
    }

    val pendingReports = reports.count { it.statusEnum != ReportStatus.DELIVERED }
    val collected = bills.sumOf { it.paidAmount }
    val totalDue = bills.sumOf { it.dueAmount }
    val dateFmt = SimpleDateFormat("dd MMM, hh:mm a", Locale.US)

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        // Welcome Clinical Banner
        item {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(Brush.horizontalGradient(listOf(LabNavy, LabTeal)), RoundedCornerShape(18.dp))
                    .padding(18.dp),
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = settings.labName.uppercase(),
                                style = MaterialTheme.typography.labelMedium,
                                color = LabTealLight,
                                fontWeight = FontWeight.Bold,
                            )
                            Text(
                                text = "Welcome, ${activeAccount.fullName}",
                                style = MaterialTheme.typography.titleLarge,
                                color = Color.White,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Text(
                                text = "${activeAccount.roleEnum.label} • @${activeAccount.username}",
                                style = MaterialTheme.typography.bodySmall,
                                color = Color.White.copy(alpha = 0.85f),
                            )
                        }
                        Surface(
                            color = Color.White.copy(alpha = 0.16f),
                            shape = RoundedCornerShape(50),
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Icon(Icons.Outlined.OfflinePin, contentDescription = null, tint = LabTealLight, modifier = Modifier.size(14.dp))
                                Spacer(modifier = Modifier.width(4.dp))
                                Text("Offline DB", style = MaterialTheme.typography.labelMedium, color = Color.White)
                            }
                        }
                    }
                    Text(
                        text = settings.tagline,
                        style = MaterialTheme.typography.bodySmall,
                        color = Color.White.copy(alpha = 0.78f),
                    )
                }
            }
        }

        // KPI Grid
        item {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                    MetricCard(
                        title = "Patients",
                        value = patients.size.toString(),
                        subtitle = "Registered records",
                        icon = Icons.Outlined.People,
                        accentColor = LabNavy,
                        modifier = Modifier.weight(1f),
                    )
                    MetricCard(
                        title = "Lab Reports",
                        value = reports.size.toString(),
                        subtitle = "$pendingReports pending delivery",
                        icon = Icons.Outlined.Description,
                        accentColor = LabTeal,
                        modifier = Modifier.weight(1f),
                    )
                }
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                    MetricCard(
                        title = "Collected",
                        value = "₹${collected.toInt()}",
                        subtitle = "${bills.size} invoices",
                        icon = Icons.Outlined.AccountBalanceWallet,
                        accentColor = LabEmerald,
                        modifier = Modifier.weight(1f),
                    )
                    MetricCard(
                        title = "Balance Due",
                        value = "₹${totalDue.toInt()}",
                        subtitle = if (totalDue > 0.01) "Awaiting payment" else "All clear",
                        icon = Icons.Outlined.PendingActions,
                        accentColor = if (totalDue > 0.01) LabCrimson else LabEmerald,
                        modifier = Modifier.weight(1f),
                    )
                }
            }
        }

        // Quick Actions
        item {
            SectionHeader(title = "Quick Actions", subtitle = "Jump directly into laboratory operations")
            Spacer(modifier = Modifier.height(10.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                QuickActionTile(
                    label = "Patients",
                    icon = Icons.Outlined.PersonAdd,
                    color = LabNavy,
                    onClick = { onNavigateTab(WorkspaceTab.PATIENTS) },
                    modifier = Modifier.weight(1f).testTag("quick_patients_btn"),
                )
                QuickActionTile(
                    label = "New Report",
                    icon = Icons.Outlined.PostAdd,
                    color = LabTeal,
                    onClick = { onNavigateTab(WorkspaceTab.REPORTS) },
                    modifier = Modifier.weight(1f).testTag("quick_reports_btn"),
                )
                QuickActionTile(
                    label = "Billing",
                    icon = Icons.Outlined.ReceiptLong,
                    color = LabEmerald,
                    onClick = { onNavigateTab(WorkspaceTab.BILLING) },
                    modifier = Modifier.weight(1f).testTag("quick_billing_btn"),
                )
            }
            Spacer(modifier = Modifier.height(10.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                QuickActionTile(
                    label = "Calculators",
                    icon = Icons.Outlined.Calculate,
                    color = LabAmber,
                    onClick = {
                        onOpenToolsSection("CALCULATORS")
                        onNavigateTab(WorkspaceTab.HUB)
                    },
                    modifier = Modifier.weight(1f).testTag("quick_calc_btn"),
                )
                QuickActionTile(
                    label = "Backup DB",
                    icon = Icons.Outlined.Backup,
                    color = LabNavy,
                    onClick = {
                        onOpenToolsSection("BACKUP")
                        onNavigateTab(WorkspaceTab.HUB)
                    },
                    modifier = Modifier.weight(1f).testTag("quick_backup_btn"),
                )
            }
        }

        // Recent Reports
        item {
            SectionHeader(title = "Recent Laboratory Reports", subtitle = "${reports.size} total stored locally")
        }
        if (reports.isEmpty()) {
            item {
                Card(
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                ) {
                    Text(
                        text = "No reports generated yet. Register a patient and create your first report to see live activity here.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(18.dp),
                    )
                }
            }
        } else {
            items(reports.take(5), key = { it.id }) { report ->
                Card(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { onOpenReportPreview(report) },
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                ) {
                    Row(
                        modifier = Modifier.padding(14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(report.patientNameSnapshot, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                            Text(
                                "${report.reportNumber} • ${report.departmentSummary} • ${dateFmt.format(Date(report.createdAt))}",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                        Spacer(modifier = Modifier.width(8.dp))
                        when (report.statusEnum) {
                            ReportStatus.DELIVERED -> SuccessPill("Delivered")
                            ReportStatus.VERIFIED -> NeutralPill("Verified")
                            ReportStatus.DRAFT -> WarningPill("Draft")
                        }
                    }
                }
            }
        }
        item { Spacer(modifier = Modifier.height(8.dp)) }
    }
}

@Composable
private fun QuickActionTile(
    label: String,
    icon: ImageVector,
    color: Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Surface(
        modifier = modifier.clickable(onClick = onClick),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        shape = MaterialTheme.shapes.medium,
    ) {
        Column(
            modifier = Modifier.padding(vertical = 14.dp, horizontal = 8.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Box(
                modifier = Modifier
                    .size(40.dp)
                    .background(color.copy(alpha = 0.12f), CircleShape),
                contentAlignment = Alignment.Center,
            ) {
                Icon(icon, contentDescription = null, tint = color, modifier = Modifier.size(22.dp))
            }
            Spacer(modifier = Modifier.height(6.dp))
            Text(label, style = MaterialTheme.typography.labelLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}
