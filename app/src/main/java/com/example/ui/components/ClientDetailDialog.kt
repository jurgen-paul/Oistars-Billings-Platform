package com.example.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ReceiptLong
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.data.model.Client
import com.example.data.model.Invoice
import com.example.data.model.PaymentTransaction
import com.example.ui.theme.*
import com.example.util.Money
import java.text.SimpleDateFormat
import java.util.*

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ClientDetailDialog(
    client: Client,
    invoices: List<Invoice>,
    payments: List<PaymentTransaction>,
    onDismiss: () -> Unit,
    onUpdateClient: (Client) -> Unit,
    onDeleteClient: (Client) -> Unit,
    onSelectInvoice: (Invoice) -> Unit
) {
    var selectedTab by remember { mutableIntStateOf(0) } // 0 = Invoices, 1 = Payments, 2 = Edit Profile
    var showDeleteConfirm by remember { mutableStateOf(false) }

    // Edit Client State
    var editName by remember { mutableStateOf(client.name) }
    var editCompany by remember { mutableStateOf(client.companyName) }
    var editEmail by remember { mutableStateOf(client.email) }
    var editPhone by remember { mutableStateOf(client.phone) }
    var editAddress by remember { mutableStateOf(client.address) }
    var editCurrency by remember { mutableStateOf(client.currency) }

    // Filtered data for this client
    val clientInvoices = remember(invoices, client) {
        invoices.filter {
            it.clientId == client.id ||
                    (client.companyName.isNotBlank() && it.clientName.contains(client.companyName, ignoreCase = true)) ||
                    it.clientName.contains(client.name, ignoreCase = true)
        }
    }

    val clientPayments = remember(payments, clientInvoices, client) {
        val invoiceIds = clientInvoices.map { it.id }.toSet()
        val invoiceNums = clientInvoices.map { it.invoiceNumber }.toSet()
        payments.filter { p ->
            p.invoiceId in invoiceIds ||
                    p.invoiceNumber in invoiceNums ||
                    p.clientName.contains(client.name, ignoreCase = true) ||
                    (client.companyName.isNotBlank() && p.clientName.contains(client.companyName, ignoreCase = true))
        }
    }

    // Financial Metrics
    val clientCurrency = Money.normalizeCurrency(client.currency)
    val totalBilledMinor = clientInvoices.sumOf { it.totalAmountMinor }
    val totalPaidMinor = clientInvoices.sumOf { it.amountPaidMinor }
    val outstandingMinor = (totalBilledMinor - totalPaidMinor).coerceAtLeast(0L)

    val dateFormat = remember { SimpleDateFormat("MMM dd, yyyy • HH:mm", Locale.getDefault()) }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            modifier = Modifier
                .fillMaxWidth(0.95f)
                .fillMaxHeight(0.92f)
                .testTag("client_detail_dialog"),
            shape = RoundedCornerShape(28.dp),
            color = MaterialTheme.colorScheme.background,
            tonalElevation = 6.dp
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(20.dp)
            ) {
                // --- TOP BAR ---
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(
                            modifier = Modifier
                                .size(42.dp)
                                .clip(CircleShape)
                                .background(MaterialTheme.colorScheme.primaryContainer),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = client.name.take(1).uppercase(Locale.getDefault()),
                                style = MaterialTheme.typography.titleMedium.copy(
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.primary
                                )
                            )
                        }
                        Spacer(modifier = Modifier.width(12.dp))
                        Column {
                            Text(
                                text = client.companyName.ifBlank { client.name },
                                style = MaterialTheme.typography.titleMedium.copy(
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 18.sp
                                )
                            )
                            Text(
                                text = "Contact: ${client.name} • ${client.email}",
                                style = MaterialTheme.typography.labelMedium,
                                color = SleekMutedText
                            )
                        }
                    }

                    Row {
                        IconButton(
                            onClick = { showDeleteConfirm = true },
                            modifier = Modifier.testTag("delete_client_icon")
                        ) {
                            Icon(
                                imageVector = Icons.Default.Delete,
                                contentDescription = "Delete Client",
                                tint = MaterialTheme.colorScheme.error
                            )
                        }
                        IconButton(
                            onClick = onDismiss,
                            modifier = Modifier.testTag("close_client_detail_dialog")
                        ) {
                            Icon(imageVector = Icons.Default.Close, contentDescription = "Close")
                        }
                    }
                }

                HorizontalDivider(modifier = Modifier.padding(vertical = 12.dp), color = SleekBorderLight)

                // --- FINANCIAL SUMMARY BANNER ---
                Card(
                    shape = RoundedCornerShape(20.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(16.dp),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column {
                            Text("Total Billed", style = MaterialTheme.typography.labelSmall, color = SleekOnSageContainer.copy(alpha = 0.7f))
                            Text(
                                Money.format(totalBilledMinor, clientCurrency),
                                style = MaterialTheme.typography.titleLarge.copy(
                                    fontWeight = FontWeight.Bold,
                                    color = SleekOnSageContainer,
                                    fontFeatureSettings = "tnum"
                                )
                            )
                        }

                        Column {
                            Text("Total Paid", style = MaterialTheme.typography.labelSmall, color = SleekOnSageContainer.copy(alpha = 0.7f))
                            Text(
                                Money.format(totalPaidMinor, clientCurrency),
                                style = MaterialTheme.typography.titleLarge.copy(
                                    fontWeight = FontWeight.Bold,
                                    color = SleekForestGreen,
                                    fontFeatureSettings = "tnum"
                                )
                            )
                        }

                        Column {
                            Text("Outstanding", style = MaterialTheme.typography.labelSmall, color = SleekOnSageContainer.copy(alpha = 0.7f))
                            Text(
                                Money.format(outstandingMinor, clientCurrency),
                                style = MaterialTheme.typography.titleLarge.copy(
                                    fontWeight = FontWeight.Bold,
                                    color = if (outstandingMinor > 0L) SleekAlertRed else SleekOnSageContainer,
                                    fontFeatureSettings = "tnum"
                                )
                            )
                        }
                    }
                }

                Spacer(modifier = Modifier.height(12.dp))

                // --- TABS (Invoices, Payment History, Edit Profile) ---
                TabRow(
                    selectedTabIndex = selectedTab,
                    containerColor = MaterialTheme.colorScheme.surface,
                    contentColor = MaterialTheme.colorScheme.primary
                ) {
                    Tab(
                        selected = selectedTab == 0,
                        onClick = { selectedTab = 0 },
                        text = { Text("Invoices (${clientInvoices.size})", fontWeight = FontWeight.Bold) },
                        icon = { Icon(Icons.AutoMirrored.Filled.ReceiptLong, contentDescription = "Invoices") },
                        modifier = Modifier.testTag("client_tab_invoices")
                    )
                    Tab(
                        selected = selectedTab == 1,
                        onClick = { selectedTab = 1 },
                        text = { Text("Payments (${clientPayments.size})", fontWeight = FontWeight.Bold) },
                        icon = { Icon(Icons.Default.Payments, contentDescription = "Payments") },
                        modifier = Modifier.testTag("client_tab_payments")
                    )
                    Tab(
                        selected = selectedTab == 2,
                        onClick = { selectedTab = 2 },
                        text = { Text("Edit Details", fontWeight = FontWeight.Bold) },
                        icon = { Icon(Icons.Default.Edit, contentDescription = "Edit Profile") },
                        modifier = Modifier.testTag("client_tab_edit")
                    )
                }

                Spacer(modifier = Modifier.height(12.dp))

                // --- CONTENT PER TAB ---
                Box(modifier = Modifier.weight(1f)) {
                    when (selectedTab) {
                        0 -> {
                            // Invoices List
                            if (clientInvoices.isEmpty()) {
                                Box(
                                    modifier = Modifier.fillMaxSize(),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text(
                                        "No invoices found for this client.",
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = SleekMutedText
                                    )
                                }
                            } else {
                                LazyColumn(
                                    verticalArrangement = Arrangement.spacedBy(10.dp),
                                    contentPadding = PaddingValues(bottom = 16.dp)
                                ) {
                                    items(clientInvoices) { inv ->
                                        Card(
                                            onClick = { onSelectInvoice(inv) },
                                            shape = RoundedCornerShape(16.dp),
                                            colors = CardDefaults.cardColors(containerColor = SleekSurfaceContainer),
                                            elevation = CardDefaults.cardElevation(defaultElevation = 0.dp),
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .border(1.dp, SleekBorderLight, RoundedCornerShape(16.dp))
                                                .testTag("client_invoice_item_${inv.id}")
                                        ) {
                                            Row(
                                                modifier = Modifier
                                                    .padding(14.dp)
                                                    .fillMaxWidth(),
                                                horizontalArrangement = Arrangement.SpaceBetween,
                                                verticalAlignment = Alignment.CenterVertically
                                            ) {
                                                Column(modifier = Modifier.weight(1f)) {
                                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                                        Text(
                                                            text = inv.invoiceNumber,
                                                            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold)
                                                        )
                                                        Spacer(modifier = Modifier.width(8.dp))
                                                        StatusChip(status = inv.status)
                                                    }
                                                    Spacer(modifier = Modifier.height(4.dp))
                                                    Text(
                                                        text = "Due: ${SimpleDateFormat("MMM dd, yyyy", Locale.getDefault()).format(Date(inv.dueDate))}",
                                                        style = MaterialTheme.typography.bodySmall,
                                                        color = SleekMutedText
                                                    )
                                                }

                                                Column(horizontalAlignment = Alignment.End) {
                                                    Text(
                                                        text = Money.format(inv.totalAmountMinor, inv.currency),
                                                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold, fontFeatureSettings = "tnum"),
                                                        color = SleekForestGreen
                                                    )
                                                    Text(
                                                        text = "Paid: ${Money.format(inv.amountPaidMinor, inv.currency)}",
                                                        style = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = "tnum"),
                                                        color = SleekMutedText
                                                    )
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }

                        1 -> {
                            // Payment Transactions History
                            if (clientPayments.isEmpty()) {
                                Box(
                                    modifier = Modifier.fillMaxSize(),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text(
                                        "No payment transactions recorded yet.",
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = SleekMutedText
                                    )
                                }
                            } else {
                                LazyColumn(
                                    verticalArrangement = Arrangement.spacedBy(10.dp),
                                    contentPadding = PaddingValues(bottom = 16.dp)
                                ) {
                                    items(clientPayments) { txn ->
                                        Card(
                                            shape = RoundedCornerShape(16.dp),
                                            colors = CardDefaults.cardColors(containerColor = SleekSurfaceContainer),
                                            elevation = CardDefaults.cardElevation(defaultElevation = 0.dp),
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .border(1.dp, SleekBorderLight, RoundedCornerShape(16.dp))
                                                .testTag("client_payment_item_${txn.id}")
                                        ) {
                                            Column(modifier = Modifier.padding(14.dp)) {
                                                Row(
                                                    modifier = Modifier.fillMaxWidth(),
                                                    horizontalArrangement = Arrangement.SpaceBetween,
                                                    verticalAlignment = Alignment.CenterVertically
                                                ) {
                                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                                        Icon(
                                                            imageVector = Icons.Default.CheckCircle,
                                                            contentDescription = null,
                                                            tint = SleekForestGreen,
                                                            modifier = Modifier.size(18.dp)
                                                        )
                                                        Spacer(modifier = Modifier.width(6.dp))
                                                        Text(
                                                            text = txn.transactionRef,
                                                            style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold)
                                                        )
                                                    }

                                                    Text(
                                                        text = Money.formatSigned(txn.amountMinor, txn.currency),
                                                        style = MaterialTheme.typography.titleMedium.copy(
                                                            fontWeight = FontWeight.Bold,
                                                            color = SleekForestGreen,
                                                            fontFeatureSettings = "tnum"
                                                        )
                                                    )
                                                }

                                                Spacer(modifier = Modifier.height(4.dp))

                                                Row(
                                                    modifier = Modifier.fillMaxWidth(),
                                                    horizontalArrangement = Arrangement.SpaceBetween
                                                ) {
                                                    Text(
                                                        text = "Invoice: ${txn.invoiceNumber} • ${txn.paymentMethod}",
                                                        style = MaterialTheme.typography.bodySmall,
                                                        color = SleekMutedText
                                                    )
                                                    Text(
                                                        text = dateFormat.format(Date(txn.timestamp)),
                                                        style = MaterialTheme.typography.labelSmall,
                                                        color = SleekMutedText
                                                    )
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }

                        2 -> {
                            // Edit Client Details Form
                            LazyColumn(
                                verticalArrangement = Arrangement.spacedBy(12.dp),
                                contentPadding = PaddingValues(bottom = 16.dp)
                            ) {
                                item {
                                    OutlinedTextField(
                                        value = editName,
                                        onValueChange = { editName = it },
                                        label = { Text("Contact Name *") },
                                        singleLine = true,
                                        shape = RoundedCornerShape(12.dp),
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .testTag("edit_client_name_input")
                                    )
                                }

                                item {
                                    OutlinedTextField(
                                        value = editCompany,
                                        onValueChange = { editCompany = it },
                                        label = { Text("Company Name") },
                                        singleLine = true,
                                        shape = RoundedCornerShape(12.dp),
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .testTag("edit_client_company_input")
                                    )
                                }

                                item {
                                    OutlinedTextField(
                                        value = editEmail,
                                        onValueChange = { editEmail = it },
                                        label = { Text("Billing Email *") },
                                        singleLine = true,
                                        shape = RoundedCornerShape(12.dp),
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .testTag("edit_client_email_input")
                                    )
                                }

                                item {
                                    OutlinedTextField(
                                        value = editPhone,
                                        onValueChange = { editPhone = it },
                                        label = { Text("Phone Number") },
                                        singleLine = true,
                                        shape = RoundedCornerShape(12.dp),
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .testTag("edit_client_phone_input")
                                    )
                                }

                                item {
                                    OutlinedTextField(
                                        value = editAddress,
                                        onValueChange = { editAddress = it },
                                        label = { Text("Billing Address") },
                                        shape = RoundedCornerShape(12.dp),
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .testTag("edit_client_address_input")
                                    )
                                }

                                item {
                                    OutlinedTextField(
                                        value = editCurrency,
                                        onValueChange = { editCurrency = it },
                                        label = { Text("Preferred Currency (e.g. USD, EUR, GBP)") },
                                        singleLine = true,
                                        shape = RoundedCornerShape(12.dp),
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .testTag("edit_client_currency_input")
                                    )
                                }

                                item {
                                    Spacer(modifier = Modifier.height(8.dp))
                                    Button(
                                        onClick = {
                                            val updated = client.copy(
                                                name = editName.trim(),
                                                companyName = editCompany.trim(),
                                                email = editEmail.trim(),
                                                phone = editPhone.trim(),
                                                address = editAddress.trim(),
                                                currency = editCurrency.trim().ifBlank { "USD" }
                                            )
                                            onUpdateClient(updated)
                                            selectedTab = 0
                                        },
                                        enabled = editName.isNotBlank() && editEmail.isNotBlank(),
                                        shape = RoundedCornerShape(14.dp),
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .height(50.dp)
                                            .testTag("save_client_changes_button")
                                    ) {
                                        Icon(imageVector = Icons.Default.Save, contentDescription = null)
                                        Spacer(modifier = Modifier.width(6.dp))
                                        Text("Save Changes", fontWeight = FontWeight.Bold)
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    // Delete Confirmation Dialog
    if (showDeleteConfirm) {
        AlertDialog(
            onDismissRequest = { showDeleteConfirm = false },
            title = { Text("Delete Client?") },
            text = { Text("Are you sure you want to remove ${client.name}? This will remove client details.") },
            confirmButton = {
                TextButton(
                    onClick = {
                        showDeleteConfirm = false
                        onDeleteClient(client)
                        onDismiss()
                    }
                ) {
                    Text("Delete", color = MaterialTheme.colorScheme.error, fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { showDeleteConfirm = false }) {
                    Text("Cancel")
                }
            }
        )
    }
}
