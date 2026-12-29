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
import androidx.compose.material.icons.outlined.Payments
import androidx.compose.material.icons.outlined.PictureAsPdf
import androidx.compose.material.icons.outlined.ReceiptLong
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.example.data.AccountEntity
import com.example.data.BillingLineItem
import com.example.data.BillingRecordEntity
import com.example.data.LabPermission
import com.example.data.LabSettingsEntity
import com.example.data.PatientEntity
import com.example.data.PaymentStatus
import com.example.data.TestCatalogEntity
import com.example.ui.components.AlertPill
import com.example.ui.components.EmptyStatePanel
import com.example.ui.components.SectionHeader
import com.example.ui.components.SuccessPill
import com.example.ui.components.WarningPill
import com.example.ui.theme.LabMonoTextStyle
import com.example.util.ReportPdfAndPrint
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun BillingScreen(
    activeAccount: AccountEntity,
    settings: LabSettingsEntity,
    patients: List<PatientEntity>,
    catalog: List<TestCatalogEntity>,
    bills: List<BillingRecordEntity>,
    onSaveBill: (BillingRecordEntity) -> Unit,
    onDeleteBill: (BillingRecordEntity) -> Unit,
    onNotify: (String) -> Unit,
) {
    val canBill = activeAccount.hasPermission(LabPermission.BILLING)
    val canManagePayments = activeAccount.hasPermission(LabPermission.PAYMENT_MANAGEMENT)

    var showCreateDialog by remember { mutableStateOf(false) }
    var paymentEditBill by remember { mutableStateOf<BillingRecordEntity?>(null) }
    var pdfPendingBill by remember { mutableStateOf<BillingRecordEntity?>(null) }

    val context = LocalContext.current
    val savePdfLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("application/pdf")
    ) { uri ->
        val bill = pdfPendingBill
        if (uri != null && bill != null) {
            val doc = ReportPdfAndPrint.buildInvoicePdfDocument(context, bill, settings)
            context.contentResolver.openOutputStream(uri)?.use { ReportPdfAndPrint.writeDocumentToStream(doc, it) }
            onNotify("Receipt PDF saved for ${bill.invoiceNumber}.")
        }
        pdfPendingBill = null
    }

    val fmt = SimpleDateFormat("dd MMM yyyy", Locale.US)

    Scaffold(
        floatingActionButton = {
            if (canBill && patients.isNotEmpty()) {
                FloatingActionButton(
                    onClick = { showCreateDialog = true },
                    modifier = Modifier.testTag("add_bill_fab"),
                ) {
                    Icon(Icons.Outlined.Add, contentDescription = "Create invoice")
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
                title = "Billing & Payments",
                subtitle = "Collected ₹${bills.sumOf { it.paidAmount }.toInt()} • Due ₹${bills.sumOf { it.dueAmount }.toInt()}",
            )
            Spacer(modifier = Modifier.height(12.dp))

            if (!canBill && !canManagePayments) {
                EmptyStatePanel(
                    icon = Icons.Outlined.ReceiptLong,
                    title = "Billing Access Restricted",
                    description = "Ask an administrator to grant Billing or Payment Management permission.",
                )
            } else if (bills.isEmpty()) {
                EmptyStatePanel(
                    icon = Icons.Outlined.ReceiptLong,
                    title = "No Invoices Created",
                    description = if (patients.isEmpty()) {
                        "Register a patient first to create laboratory invoices and receipts."
                    } else {
                        "Tap the + button to generate a bill with test rates, discounts, and PDF receipts."
                    },
                    actionLabel = if (patients.isNotEmpty() && canBill) "Create First Invoice" else null,
                    onAction = if (patients.isNotEmpty() && canBill) ({ showCreateDialog = true }) else null,
                )
            } else {
                LazyColumn(
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                    contentPadding = PaddingValues(bottom = 84.dp),
                ) {
                    items(bills, key = { it.id }) { bill ->
                        Card(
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
                                        Text(bill.patientNameSnapshot, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                                        Text("${bill.invoiceNumber} • ${fmt.format(Date(bill.createdAt))}", style = LabMonoTextStyle, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                    }
                                    when (bill.paymentStatusEnum) {
                                        PaymentStatus.PAID -> SuccessPill("Paid")
                                        PaymentStatus.PARTIAL -> WarningPill("Partial")
                                        PaymentStatus.DUE -> AlertPill("Due")
                                    }
                                }
                                Spacer(modifier = Modifier.height(8.dp))
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                ) {
                                    Text("Net: ₹${bill.netTotal.toInt()}", style = LabMonoTextStyle, fontWeight = FontWeight.Bold)
                                    Text("Paid: ₹${bill.paidAmount.toInt()}", style = LabMonoTextStyle)
                                    Text(
                                        "Due: ₹${bill.dueAmount.toInt()}",
                                        style = LabMonoTextStyle,
                                        color = if (bill.dueAmount > 0.01) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.secondary,
                                        fontWeight = FontWeight.Bold,
                                    )
                                }
                                Spacer(modifier = Modifier.height(6.dp))
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Text("Mode: ${bill.paymentMode}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                    Row {
                                        if (canManagePayments) {
                                            OutlinedButton(
                                                onClick = { paymentEditBill = bill },
                                                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                                            ) {
                                                Icon(Icons.Outlined.Payments, contentDescription = null, modifier = Modifier.size(16.dp))
                                                Spacer(modifier = Modifier.width(4.dp))
                                                Text("Pay")
                                            }
                                        }
                                        IconButton(onClick = {
                                            pdfPendingBill = bill
                                            savePdfLauncher.launch("${bill.invoiceNumber}.pdf")
                                        }) {
                                            Icon(Icons.Outlined.PictureAsPdf, contentDescription = "Save receipt PDF", modifier = Modifier.size(20.dp))
                                        }
                                        if (activeAccount.roleEnum.isAdminLike) {
                                            IconButton(onClick = { onDeleteBill(bill) }) {
                                                Icon(Icons.Outlined.Delete, contentDescription = "Delete invoice", tint = MaterialTheme.colorScheme.error, modifier = Modifier.size(20.dp))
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

    if (showCreateDialog) {
        CreateBillDialog(
            patients = patients,
            catalog = catalog,
            onDismiss = { showCreateDialog = false },
            onSave = {
                onSaveBill(it)
                showCreateDialog = false
            },
        )
    }

    paymentEditBill?.let { bill ->
        var paidText by remember { mutableStateOf(bill.paidAmount.toInt().toString()) }
        var discountText by remember { mutableStateOf(bill.discount.toInt().toString()) }
        var mode by remember { mutableStateOf(bill.paymentMode) }
        AlertDialog(
            onDismissRequest = { paymentEditBill = null },
            title = { Text("Update Payment • ${bill.invoiceNumber}") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("Subtotal: ₹${bill.subtotal.toInt()}", style = MaterialTheme.typography.titleSmall)
                    OutlinedTextField(
                        value = discountText,
                        onValueChange = { discountText = it.filter { c -> c.isDigit() || c == '.' } },
                        label = { Text("Discount (₹)") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    OutlinedTextField(
                        value = paidText,
                        onValueChange = { paidText = it.filter { c -> c.isDigit() || c == '.' } },
                        label = { Text("Paid Amount (₹)") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        listOf("Cash", "UPI", "Card").forEach { m ->
                            FilterChip(selected = mode == m, onClick = { mode = m }, label = { Text(m) })
                        }
                    }
                }
            },
            confirmButton = {
                Button(onClick = {
                    val disc = discountText.toDoubleOrNull() ?: 0.0
                    val paid = paidText.toDoubleOrNull() ?: 0.0
                    onSaveBill(bill.copy(discount = disc, paidAmount = paid, paymentMode = mode))
                    paymentEditBill = null
                }) { Text("Save Payment") }
            },
            dismissButton = {
                TextButton(onClick = { paymentEditBill = null }) { Text("Cancel") }
            },
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun CreateBillDialog(
    patients: List<PatientEntity>,
    catalog: List<TestCatalogEntity>,
    onDismiss: () -> Unit,
    onSave: (BillingRecordEntity) -> Unit,
) {
    var selectedPatient by remember { mutableStateOf(patients.firstOrNull()) }
    var patientExpanded by remember { mutableStateOf(false) }
    val selectedTests = remember { mutableStateListOf<TestCatalogEntity>() }
    var discountText by remember { mutableStateOf("0") }
    var paidText by remember { mutableStateOf("") }
    var mode by remember { mutableStateOf("Cash") }

    val subtotal = selectedTests.sumOf { it.rate }
    val discount = discountText.toDoubleOrNull() ?: 0.0
    val net = (subtotal - discount).coerceAtLeast(0.0)

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Create Invoice") },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                ExposedDropdownMenuBox(expanded = patientExpanded, onExpandedChange = { patientExpanded = it }) {
                    OutlinedTextField(
                        value = selectedPatient?.let { "${it.fullName} (${it.patientCode})" } ?: "Select Patient",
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
                Text("Select Tests (${selectedTests.size} selected • ₹${subtotal.toInt()})", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                catalog.take(18).forEach { t ->
                    val checked = selectedTests.any { it.id == t.id }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Checkbox(
                            checked = checked,
                            onCheckedChange = { isChecked ->
                                if (isChecked) selectedTests.add(t) else selectedTests.removeAll { it.id == t.id }
                            }
                        )
                        Text(t.testName, style = MaterialTheme.typography.bodySmall, modifier = Modifier.weight(1f))
                        Text("₹${t.rate.toInt()}", style = LabMonoTextStyle)
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = discountText,
                        onValueChange = { discountText = it.filter { c -> c.isDigit() || c == '.' } },
                        label = { Text("Discount ₹") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        singleLine = true,
                        modifier = Modifier.weight(1f),
                    )
                    OutlinedTextField(
                        value = paidText,
                        onValueChange = { paidText = it.filter { c -> c.isDigit() || c == '.' } },
                        label = { Text("Paid ₹ (Net ${net.toInt()})") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        singleLine = true,
                        modifier = Modifier.weight(1f),
                    )
                }
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf("Cash", "UPI", "Card").forEach { m ->
                        FilterChip(selected = mode == m, onClick = { mode = m }, label = { Text(m) })
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val p = selectedPatient ?: return@Button
                    val items = selectedTests.map { BillingLineItem(it.testName, it.department, it.rate) }
                    val paid = paidText.toDoubleOrNull() ?: 0.0
                    onSave(
                        BillingRecordEntity(
                            invoiceNumber = "",
                            patientId = p.id,
                            patientNameSnapshot = p.fullName,
                            patientCodeSnapshot = p.patientCode,
                            itemsJson = BillingLineItem.listToJson(items),
                            subtotal = subtotal,
                            discount = discount,
                            netTotal = net,
                            paidAmount = paid,
                            dueAmount = (net - paid).coerceAtLeast(0.0),
                            paymentMode = mode,
                        )
                    )
                },
                enabled = selectedPatient != null && selectedTests.isNotEmpty(),
            ) { Text("Generate Bill") }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        },
    )
}
