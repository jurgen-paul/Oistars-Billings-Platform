package com.example.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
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
import com.example.data.model.ProductService
import com.example.ui.theme.*

private class EditableLineItem(
    initialProduct: ProductService? = null,
    initialTitle: String = initialProduct?.title ?: "",
    initialUnitPrice: String = (initialProduct?.unitPrice ?: 100.0).toString(),
    initialQty: String = "1.0",
    initialTaxRate: String = (initialProduct?.defaultTaxRate ?: 10.0).toString()
) {
    var title by mutableStateOf(initialTitle)
    var unitPriceStr by mutableStateOf(initialUnitPrice)
    var quantityStr by mutableStateOf(initialQty)
    var taxRateStr by mutableStateOf(initialTaxRate)

    val unitPrice: Double get() = unitPriceStr.toDoubleOrNull() ?: -1.0
    val quantity: Double get() = quantityStr.toDoubleOrNull() ?: -1.0
    val taxRate: Double get() = taxRateStr.toDoubleOrNull() ?: -1.0

    val isTitleValid: Boolean get() = title.isNotBlank()
    val isUnitPriceValid: Boolean get() = unitPrice > 0
    val isQuantityValid: Boolean get() = quantity > 0
    val isTaxRateValid: Boolean get() = taxRate >= 0

    val isValid: Boolean get() = isTitleValid && isUnitPriceValid && isQuantityValid && isTaxRateValid

    val subtotal: Double get() = if (isValid) unitPrice * quantity else 0.0
    val taxAmount: Double get() = if (isValid) subtotal * (taxRate / 100.0) else 0.0
    val total: Double get() = subtotal + taxAmount
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CreateInvoiceDialog(
    clients: List<Client>,
    products: List<ProductService>,
    onDismiss: () -> Unit,
    onCreateInvoice: (
        client: Client,
        dueDateDays: Int,
        items: List<Pair<ProductService, Double>>,
        isRecurring: Boolean,
        recurringInterval: String,
        notes: String
    ) -> Unit
) {
    // Mode toggle: Select Existing Client vs Create New Customer Inline
    var isNewCustomerMode by remember { mutableStateOf(clients.isEmpty()) }

    // Selected existing client state
    var selectedClient by remember { mutableStateOf(clients.firstOrNull()) }
    var clientDropdownExpanded by remember { mutableStateOf(false) }

    // New customer form state & validation
    var newCustomerName by remember { mutableStateOf("") }
    var newCustomerCompany by remember { mutableStateOf("") }
    var newCustomerEmail by remember { mutableStateOf("") }
    var newCustomerPhone by remember { mutableStateOf("") }
    var newCustomerAddress by remember { mutableStateOf("") }

    val emailPattern = remember { Regex("^[A-Za-z0-9._%+-]+@[A-Za-z0-9.-]+\\.[A-Za-z]{2,6}\$") }
    val isNewCustomerNameValid = newCustomerName.trim().length >= 2
    val isNewCustomerEmailValid = emailPattern.matches(newCustomerEmail.trim())

    // Due date days validation
    var dueDateDaysStr by remember { mutableStateOf("14") }
    val dueDateDays = dueDateDaysStr.toIntOrNull() ?: -1
    val isDueDateValid = dueDateDays > 0 && dueDateDays <= 365

    var notes by remember { mutableStateOf("") }
    var isRecurring by remember { mutableStateOf(false) }
    var recurringInterval by remember { mutableStateOf("Monthly") }

    // Line items list with input validation per row
    val lineItems = remember {
        mutableStateListOf<EditableLineItem>().apply {
            if (products.isNotEmpty()) {
                add(EditableLineItem(products.first()))
            } else {
                add(EditableLineItem(initialTitle = "Consulting Service", initialUnitPrice = "150.0"))
            }
        }
    }

    // Totals calculations
    val grandSubtotal = lineItems.sumOf { it.subtotal }
    val grandTax = lineItems.sumOf { it.taxAmount }
    val grandTotal = grandSubtotal + grandTax

    // Overall Form Validation Check
    val isCustomerValid = if (isNewCustomerMode) {
        isNewCustomerNameValid && isNewCustomerEmailValid
    } else {
        selectedClient != null
    }

    val areLineItemsValid = lineItems.isNotEmpty() && lineItems.all { it.isValid }
    val isFormValid = isCustomerValid && isDueDateValid && areLineItemsValid

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            modifier = Modifier
                .fillMaxWidth(0.95f)
                .fillMaxHeight(0.93f)
                .testTag("create_invoice_dialog"),
            shape = RoundedCornerShape(28.dp),
            color = MaterialTheme.colorScheme.background,
            tonalElevation = 4.dp
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(20.dp)
            ) {
                // Header
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(
                            modifier = Modifier
                                .size(36.dp)
                                .clip(RoundedCornerShape(10.dp))
                                .background(MaterialTheme.colorScheme.primaryContainer),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Default.ReceiptLong,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary
                            )
                        }
                        Spacer(modifier = Modifier.width(10.dp))
                        Column {
                            Text(
                                text = "Create New Invoice",
                                style = MaterialTheme.typography.titleMedium.copy(
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 18.sp
                                )
                            )
                            Text(
                                text = "Sleek Billings & Input Validation",
                                style = MaterialTheme.typography.labelSmall,
                                color = SleekMutedText
                            )
                        }
                    }

                    IconButton(
                        onClick = onDismiss,
                        modifier = Modifier.testTag("close_create_invoice_dialog")
                    ) {
                        Icon(imageVector = Icons.Default.Close, contentDescription = "Close")
                    }
                }

                HorizontalDivider(
                    modifier = Modifier.padding(vertical = 12.dp),
                    color = SleekBorderLight
                )

                LazyColumn(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(16.dp)
                ) {
                    // --- SECTION 1: CUSTOMER SELECTION & VALIDATION ---
                    item {
                        Card(
                            shape = RoundedCornerShape(20.dp),
                            colors = CardDefaults.cardColors(containerColor = SleekSurfaceContainer),
                            elevation = CardDefaults.cardElevation(defaultElevation = 0.dp),
                            modifier = Modifier.border(1.dp, SleekBorderLight, RoundedCornerShape(20.dp))
                        ) {
                            Column(modifier = Modifier.padding(16.dp)) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = "1. Customer Information",
                                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold)
                                    )

                                    FilterChip(
                                        selected = isNewCustomerMode,
                                        onClick = { isNewCustomerMode = !isNewCustomerMode },
                                        label = {
                                            Text(
                                                if (isNewCustomerMode) "New Customer" else "Select Existing",
                                                style = MaterialTheme.typography.labelSmall
                                            )
                                        },
                                        leadingIcon = {
                                            Icon(
                                                imageVector = if (isNewCustomerMode) Icons.Default.PersonAdd else Icons.Default.People,
                                                contentDescription = null,
                                                modifier = Modifier.size(16.dp)
                                            )
                                        }
                                    )
                                }

                                Spacer(modifier = Modifier.height(10.dp))

                                if (!isNewCustomerMode) {
                                    // Existing Client Dropdown
                                    ExposedDropdownMenuBox(
                                        expanded = clientDropdownExpanded,
                                        onExpandedChange = { clientDropdownExpanded = !clientDropdownExpanded }
                                    ) {
                                        OutlinedTextField(
                                            value = selectedClient?.let { "${it.name} (${it.companyName.ifBlank { "Individual" }})" }
                                                ?: "Select Client",
                                            onValueChange = {},
                                            readOnly = true,
                                            label = { Text("Select Client") },
                                            trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = clientDropdownExpanded) },
                                            isError = selectedClient == null,
                                            modifier = Modifier
                                                .menuAnchor()
                                                .fillMaxWidth()
                                                .testTag("client_dropdown"),
                                            shape = RoundedCornerShape(14.dp)
                                        )

                                        ExposedDropdownMenu(
                                            expanded = clientDropdownExpanded,
                                            onDismissRequest = { clientDropdownExpanded = false }
                                        ) {
                                            clients.forEach { client ->
                                                DropdownMenuItem(
                                                    text = { Text("${client.name} — ${client.companyName}") },
                                                    onClick = {
                                                        selectedClient = client
                                                        clientDropdownExpanded = false
                                                    }
                                                )
                                            }
                                        }
                                    }

                                    if (selectedClient == null) {
                                        Text(
                                            text = "Please select a client or toggle to create a new customer.",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.error,
                                            modifier = Modifier.padding(start = 4.dp, top = 4.dp)
                                        )
                                    }
                                } else {
                                    // New Customer Direct Input Fields with Validation
                                    OutlinedTextField(
                                        value = newCustomerName,
                                        onValueChange = { newCustomerName = it },
                                        label = { Text("Contact Name *") },
                                        isError = newCustomerName.isNotEmpty() && !isNewCustomerNameValid,
                                        supportingText = {
                                            if (newCustomerName.isNotEmpty() && !isNewCustomerNameValid) {
                                                Text("Contact name must be at least 2 characters.", color = MaterialTheme.colorScheme.error)
                                            }
                                        },
                                        singleLine = true,
                                        shape = RoundedCornerShape(12.dp),
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .testTag("new_customer_name_input")
                                    )

                                    Spacer(modifier = Modifier.height(6.dp))

                                    OutlinedTextField(
                                        value = newCustomerCompany,
                                        onValueChange = { newCustomerCompany = it },
                                        label = { Text("Company Name (Optional)") },
                                        singleLine = true,
                                        shape = RoundedCornerShape(12.dp),
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .testTag("new_customer_company_input")
                                    )

                                    Spacer(modifier = Modifier.height(6.dp))

                                    OutlinedTextField(
                                        value = newCustomerEmail,
                                        onValueChange = { newCustomerEmail = it },
                                        label = { Text("Billing Email *") },
                                        isError = newCustomerEmail.isNotEmpty() && !isNewCustomerEmailValid,
                                        supportingText = {
                                            if (newCustomerEmail.isNotEmpty() && !isNewCustomerEmailValid) {
                                                Text("Enter a valid email address (e.g. client@company.com).", color = MaterialTheme.colorScheme.error)
                                            }
                                        },
                                        singleLine = true,
                                        shape = RoundedCornerShape(12.dp),
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .testTag("new_customer_email_input")
                                    )
                                }
                            }
                        }
                    }

                    // --- SECTION 2: PAYMENT TERMS & DUE DATE VALIDATION ---
                    item {
                        Card(
                            shape = RoundedCornerShape(20.dp),
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                            elevation = CardDefaults.cardElevation(defaultElevation = 0.dp),
                            modifier = Modifier.border(1.dp, SleekBorderLight, RoundedCornerShape(20.dp))
                        ) {
                            Column(modifier = Modifier.padding(16.dp)) {
                                Text(
                                    text = "2. Payment Terms",
                                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold)
                                )

                                Spacer(modifier = Modifier.height(10.dp))

                                OutlinedTextField(
                                    value = dueDateDaysStr,
                                    onValueChange = { dueDateDaysStr = it },
                                    label = { Text("Payment Terms (Days) *") },
                                    isError = !isDueDateValid,
                                    supportingText = {
                                        if (!isDueDateValid) {
                                            Text("Days must be a positive integer (1 to 365).", color = MaterialTheme.colorScheme.error)
                                        } else {
                                            Text("Invoice due date will be set ${dueDateDays} days from today.")
                                        }
                                    },
                                    singleLine = true,
                                    shape = RoundedCornerShape(12.dp),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .testTag("due_date_days_input")
                                )
                            }
                        }
                    }

                    // --- SECTION 3: LINE ITEMS & AMOUNT VALIDATION ---
                    item {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "3. Invoice Line Items",
                                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold)
                            )

                            Button(
                                onClick = {
                                    if (products.isNotEmpty()) {
                                        lineItems.add(EditableLineItem(products.first()))
                                    } else {
                                        lineItems.add(EditableLineItem(initialTitle = "Custom Item", initialUnitPrice = "50.0"))
                                    }
                                },
                                shape = RoundedCornerShape(12.dp),
                                colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.primaryContainer),
                                modifier = Modifier.testTag("add_line_item_button")
                            ) {
                                Icon(imageVector = Icons.Default.Add, contentDescription = "Add", tint = MaterialTheme.colorScheme.primary)
                                Spacer(modifier = Modifier.width(4.dp))
                                Text("Add Item", color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.Bold)
                            }
                        }
                    }

                    itemsIndexed(lineItems) { index, item ->
                        Card(
                            shape = RoundedCornerShape(16.dp),
                            colors = CardDefaults.cardColors(containerColor = SleekSurfaceContainer),
                            elevation = CardDefaults.cardElevation(defaultElevation = 0.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .border(1.dp, if (!item.isValid) SleekAlertRed else SleekBorderLight, RoundedCornerShape(16.dp))
                        ) {
                            Column(modifier = Modifier.padding(14.dp)) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = "Item #${index + 1}",
                                        style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                                        color = MaterialTheme.colorScheme.primary
                                    )

                                    if (lineItems.size > 1) {
                                        IconButton(
                                            onClick = { lineItems.removeAt(index) },
                                            modifier = Modifier.size(28.dp)
                                        ) {
                                            Icon(
                                                imageVector = Icons.Default.Delete,
                                                contentDescription = "Remove Item",
                                                tint = MaterialTheme.colorScheme.error
                                            )
                                        }
                                    }
                                }

                                Spacer(modifier = Modifier.height(6.dp))

                                // Item Title Input
                                OutlinedTextField(
                                    value = item.title,
                                    onValueChange = { item.title = it },
                                    label = { Text("Service / Product Title *") },
                                    isError = !item.isTitleValid,
                                    singleLine = true,
                                    shape = RoundedCornerShape(10.dp),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .testTag("item_title_input_$index")
                                )

                                Spacer(modifier = Modifier.height(8.dp))

                                // Unit Price, Quantity & Tax Inputs with Amount Validation
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    OutlinedTextField(
                                        value = item.unitPriceStr,
                                        onValueChange = { item.unitPriceStr = it },
                                        label = { Text("Price ($) *") },
                                        isError = !item.isUnitPriceValid,
                                        singleLine = true,
                                        shape = RoundedCornerShape(10.dp),
                                        modifier = Modifier
                                            .weight(1f)
                                            .testTag("item_price_input_$index")
                                    )

                                    OutlinedTextField(
                                        value = item.quantityStr,
                                        onValueChange = { item.quantityStr = it },
                                        label = { Text("Qty *") },
                                        isError = !item.isQuantityValid,
                                        singleLine = true,
                                        shape = RoundedCornerShape(10.dp),
                                        modifier = Modifier
                                            .weight(0.8f)
                                            .testTag("item_qty_input_$index")
                                    )

                                    OutlinedTextField(
                                        value = item.taxRateStr,
                                        onValueChange = { item.taxRateStr = it },
                                        label = { Text("Tax (%) *") },
                                        isError = !item.isTaxRateValid,
                                        singleLine = true,
                                        shape = RoundedCornerShape(10.dp),
                                        modifier = Modifier
                                            .weight(0.8f)
                                            .testTag("item_tax_input_$index")
                                    )
                                }

                                if (!item.isValid) {
                                    Text(
                                        text = "Please enter valid title, positive unit price, and positive quantity.",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.error,
                                        modifier = Modifier.padding(top = 4.dp)
                                    )
                                } else {
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(top = 8.dp),
                                        horizontalArrangement = Arrangement.End
                                    ) {
                                        Text(
                                            text = "Item Total: $${String.format("%.2f", item.total)}",
                                            style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.Bold),
                                            color = SleekForestGreen
                                        )
                                    }
                                }
                            }
                        }
                    }

                    // --- SECTION 4: LIVE CALCULATED BILLING SUMMARY ---
                    item {
                        Card(
                            shape = RoundedCornerShape(20.dp),
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(modifier = Modifier.padding(16.dp)) {
                                Text(
                                    text = "Live Billing Summary",
                                    style = MaterialTheme.typography.titleSmall.copy(
                                        fontWeight = FontWeight.Bold,
                                        color = SleekOnSageContainer
                                    )
                                )

                                Spacer(modifier = Modifier.height(8.dp))

                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Text("Subtotal:", style = MaterialTheme.typography.bodyMedium, color = SleekOnSageContainer.copy(alpha = 0.8f))
                                    Text("$${String.format("%.2f", grandSubtotal)}", style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Bold), color = SleekOnSageContainer)
                                }

                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Text("Estimated Tax:", style = MaterialTheme.typography.bodyMedium, color = SleekOnSageContainer.copy(alpha = 0.8f))
                                    Text("$${String.format("%.2f", grandTax)}", style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Bold), color = SleekOnSageContainer)
                                }

                                HorizontalDivider(
                                    modifier = Modifier.padding(vertical = 8.dp),
                                    color = SleekForestGreen.copy(alpha = 0.3f)
                                )

                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        "Total Amount Payable:",
                                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                                        color = SleekOnSageContainer
                                    )
                                    Text(
                                        "$${String.format("%.2f", grandTotal)}",
                                        style = MaterialTheme.typography.titleLarge.copy(
                                            fontWeight = FontWeight.ExtraBold,
                                            fontSize = 20.sp,
                                            color = SleekForestGreen
                                        )
                                    )
                                }
                            }
                        }
                    }

                    // --- SECTION 5: RECURRING SCHEDULE & NOTES ---
                    item {
                        Card(
                            shape = RoundedCornerShape(20.dp),
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                            elevation = CardDefaults.cardElevation(defaultElevation = 0.dp),
                            modifier = Modifier.border(1.dp, SleekBorderLight, RoundedCornerShape(20.dp))
                        ) {
                            Column(modifier = Modifier.padding(16.dp)) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text("Automated Recurring Schedule", style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold))
                                        Text("Auto-generate next invoice on recurring cadence", style = MaterialTheme.typography.labelSmall, color = SleekMutedText)
                                    }
                                    Switch(
                                        checked = isRecurring,
                                        onCheckedChange = { isRecurring = it },
                                        modifier = Modifier.testTag("recurring_switch")
                                    )
                                }

                                AnimatedVisibility(visible = isRecurring) {
                                    Column(modifier = Modifier.padding(top = 10.dp)) {
                                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                            listOf("Weekly", "Bi-weekly", "Monthly", "Annual").forEach { interval ->
                                                FilterChip(
                                                    selected = recurringInterval == interval,
                                                    onClick = { recurringInterval = interval },
                                                    label = { Text(interval) }
                                                )
                                            }
                                        }
                                    }
                                }

                                Spacer(modifier = Modifier.height(12.dp))

                                OutlinedTextField(
                                    value = notes,
                                    onValueChange = { notes = it },
                                    label = { Text("Invoice Notes / Terms") },
                                    placeholder = { Text("Thank you for your business! Payment due within terms.") },
                                    shape = RoundedCornerShape(12.dp),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .testTag("invoice_notes_input")
                                )
                            }
                        }
                    }
                }

                Spacer(modifier = Modifier.height(12.dp))

                // Validation status feedback banner if invalid
                if (!isFormValid) {
                    Surface(
                        color = MaterialTheme.colorScheme.errorContainer,
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(bottom = 8.dp)
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                imageVector = Icons.Default.Info,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onErrorContainer,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = "Please fix input errors above to generate invoice.",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onErrorContainer
                            )
                        }
                    }
                }

                // Submit Action Button
                Button(
                    onClick = {
                        if (!isFormValid) return@Button

                        val targetClient = if (isNewCustomerMode) {
                            Client(
                                id = 0L,
                                name = newCustomerName.trim(),
                                companyName = newCustomerCompany.trim(),
                                email = newCustomerEmail.trim(),
                                phone = newCustomerPhone.trim(),
                                address = newCustomerAddress.trim()
                            )
                        } else {
                            selectedClient ?: return@Button
                        }

                        val mappedItems = lineItems.map { item ->
                            ProductService(
                                id = 0L,
                                title = item.title.trim(),
                                description = "",
                                unitPrice = item.unitPrice,
                                unitType = "Item",
                                defaultTaxRate = item.taxRate
                            ) to item.quantity
                        }

                        onCreateInvoice(
                            targetClient,
                            dueDateDays,
                            mappedItems,
                            isRecurring,
                            recurringInterval,
                            notes
                        )
                        onDismiss()
                    },
                    enabled = isFormValid,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(52.dp)
                        .testTag("submit_create_invoice_button"),
                    shape = RoundedCornerShape(16.dp)
                ) {
                    Icon(imageVector = Icons.Default.Check, contentDescription = null)
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = "Generate & Issue Invoice ($${String.format("%.2f", grandTotal)})",
                        fontWeight = FontWeight.Bold,
                        fontSize = 15.sp
                    )
                }
            }
        }
    }
}

