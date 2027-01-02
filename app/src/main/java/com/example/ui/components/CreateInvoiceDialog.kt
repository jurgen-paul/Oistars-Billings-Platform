package com.example.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ReceiptLong
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.data.model.Client
import com.example.data.model.ProductService
import com.example.util.BillingIntervals
import com.example.util.CalculatedLine
import com.example.util.InvoiceCalculator
import com.example.util.LineCalculationInput
import com.example.util.Money
import java.util.UUID

private class EditableLineItem(
    val key: String = UUID.randomUUID().toString(),
    initialProduct: ProductService? = null,
    currency: String = "USD",
    initialTitle: String = initialProduct?.title ?: "",
    initialUnitPrice: String = initialProduct?.let { Money.formatPlainMajor(it.unitPriceMinor, currency) } ?: "100.00",
    initialQty: String = "1",
    initialTaxRate: String = initialProduct?.let { Money.formatTaxRateBps(it.defaultTaxRateBps) } ?: "10"
) {
    var title by mutableStateOf(initialTitle)
    var unitPriceStr by mutableStateOf(initialUnitPrice)
    var quantityStr by mutableStateOf(initialQty)
    var taxRateStr by mutableStateOf(initialTaxRate)

    fun unitPriceMinor(currency: String): Long? = Money.parseMajorToMinor(unitPriceStr, currency)
    val quantityMilli: Long? get() = Money.parseQuantityToMilli(quantityStr)
    val taxRateBps: Int? get() = Money.parseTaxRateToBps(taxRateStr)

    val isTitleValid: Boolean get() = title.isNotBlank()
    fun isUnitPriceValid(currency: String): Boolean = (unitPriceMinor(currency) ?: 0L) > 0L
    val isQuantityValid: Boolean get() = quantityMilli != null
    val isTaxRateValid: Boolean get() = taxRateBps != null

    fun isValid(currency: String): Boolean =
        isTitleValid && isUnitPriceValid(currency) && isQuantityValid && isTaxRateValid

    fun toInputOrNull(currency: String): LineCalculationInput? {
        val priceMinor = unitPriceMinor(currency)?.takeIf { it > 0L } ?: return null
        val qty = quantityMilli ?: return null
        val taxBps = taxRateBps ?: return null
        if (title.isBlank()) return null
        return LineCalculationInput(
            title = title.trim(),
            unitPriceMinor = priceMinor,
            quantityMilli = qty,
            taxRateBps = taxBps
        )
    }

    fun calculate(currency: String): CalculatedLine? {
        val input = toInputOrNull(currency) ?: return null
        return InvoiceCalculator.calculateLine(input)
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CreateInvoiceDialog(
    clients: List<Client>,
    products: List<ProductService>,
    defaultCurrency: String = "USD",
    onDismiss: () -> Unit,
    onCreateInvoice: (
        client: Client,
        dueDateDays: Int,
        lineInputs: List<LineCalculationInput>,
        discountAmountMinor: Long,
        isRecurring: Boolean,
        recurringInterval: String,
        notes: String
    ) -> Unit
) {
    var isNewCustomerMode by remember { mutableStateOf(clients.isEmpty()) }

    var selectedClient by remember { mutableStateOf(clients.firstOrNull()) }
    var clientDropdownExpanded by remember { mutableStateOf(false) }

    var newCustomerName by remember { mutableStateOf("") }
    var newCustomerCompany by remember { mutableStateOf("") }
    var newCustomerEmail by remember { mutableStateOf("") }
    var newCustomerPhone by remember { mutableStateOf("") }
    var newCustomerAddress by remember { mutableStateOf("") }
    var newCustomerCurrency by remember { mutableStateOf(Money.normalizeCurrency(defaultCurrency)) }

    val activeCurrency = if (isNewCustomerMode) {
        Money.normalizeCurrency(newCustomerCurrency)
    } else {
        Money.normalizeCurrency(selectedClient?.currency ?: defaultCurrency)
    }

    val emailPattern = remember { Regex("^[A-Za-z0-9._%+-]+@[A-Za-z0-9.-]+\\.[A-Za-z]{2,24}$") }
    val isNewCustomerNameValid = newCustomerName.trim().length >= 2
    val isNewCustomerEmailValid = emailPattern.matches(newCustomerEmail.trim())

    var dueDateDaysStr by remember { mutableStateOf("14") }
    val dueDateDays = dueDateDaysStr.toIntOrNull() ?: -1
    val isDueDateValid = dueDateDays in 1..365

    var discountStr by remember { mutableStateOf("") }
    val parsedDiscountMinor = if (discountStr.isBlank()) 0L else Money.parseMajorToMinor(discountStr, activeCurrency)
    val isDiscountValid = parsedDiscountMinor != null

    var notes by remember { mutableStateOf("") }
    var isRecurring by remember { mutableStateOf(false) }
    var recurringInterval by remember { mutableStateOf("Monthly") }

    val lineItems = remember {
        mutableStateListOf<EditableLineItem>().apply {
            val firstProduct = products.firstOrNull()
            if (firstProduct != null) {
                add(EditableLineItem(initialProduct = firstProduct, currency = activeCurrency))
            } else {
                add(
                    EditableLineItem(
                        currency = activeCurrency,
                        initialTitle = "Consulting Service",
                        initialUnitPrice = Money.formatPlainMajor(15000L, activeCurrency)
                    )
                )
            }
        }
    }

    val validLineInputs = lineItems.mapNotNull { it.toInputOrNull(activeCurrency) }
    val areLineItemsValid = lineItems.isNotEmpty() && validLineInputs.size == lineItems.size
    val summary = InvoiceCalculator.calculateInvoice(
        inputs = validLineInputs,
        discountAmountMinor = parsedDiscountMinor ?: 0L
    )

    val isCustomerValid = if (isNewCustomerMode) {
        isNewCustomerNameValid && isNewCustomerEmailValid
    } else {
        selectedClient != null
    }

    val isFormValid = isCustomerValid && isDueDateValid && isDiscountValid && areLineItemsValid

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
                                imageVector = Icons.AutoMirrored.Filled.ReceiptLong,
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
                                ),
                                color = MaterialTheme.colorScheme.onBackground
                            )
                            Text(
                                text = "Currency: $activeCurrency • Exact minor-unit totals",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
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
                    color = MaterialTheme.colorScheme.outlineVariant
                )

                LazyColumn(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(16.dp)
                ) {
                    // --- SECTION 1: CUSTOMER SELECTION ---
                    item {
                        Card(
                            shape = RoundedCornerShape(20.dp),
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
                            elevation = CardDefaults.cardElevation(defaultElevation = 0.dp),
                            modifier = Modifier.border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(20.dp))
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
                                    ExposedDropdownMenuBox(
                                        expanded = clientDropdownExpanded,
                                        onExpandedChange = { clientDropdownExpanded = !clientDropdownExpanded }
                                    ) {
                                        OutlinedTextField(
                                            value = selectedClient?.let {
                                                "${it.name} (${it.companyName.ifBlank { "Individual" }}) • ${it.currency}"
                                            } ?: "Select Client",
                                            onValueChange = {},
                                            readOnly = true,
                                            label = { Text("Select Client") },
                                            trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = clientDropdownExpanded) },
                                            isError = selectedClient == null,
                                            modifier = Modifier
                                                .menuAnchor(MenuAnchorType.PrimaryNotEditable)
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
                                                    text = { Text("${client.name} — ${client.companyName} (${client.currency})") },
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
                                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email),
                                        isError = newCustomerEmail.isNotEmpty() && !isNewCustomerEmailValid,
                                        supportingText = {
                                            if (newCustomerEmail.isNotEmpty() && !isNewCustomerEmailValid) {
                                                Text("Enter a valid email address.", color = MaterialTheme.colorScheme.error)
                                            }
                                        },
                                        singleLine = true,
                                        shape = RoundedCornerShape(12.dp),
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .testTag("new_customer_email_input")
                                    )

                                    Spacer(modifier = Modifier.height(6.dp))

                                    OutlinedTextField(
                                        value = newCustomerPhone,
                                        onValueChange = { newCustomerPhone = it },
                                        label = { Text("Phone Number (Optional)") },
                                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                                        singleLine = true,
                                        shape = RoundedCornerShape(12.dp),
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .testTag("new_customer_phone_input")
                                    )

                                    Spacer(modifier = Modifier.height(6.dp))

                                    OutlinedTextField(
                                        value = newCustomerAddress,
                                        onValueChange = { newCustomerAddress = it },
                                        label = { Text("Billing Address (Optional)") },
                                        shape = RoundedCornerShape(12.dp),
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .testTag("new_customer_address_input")
                                    )

                                    Spacer(modifier = Modifier.height(8.dp))

                                    Text("Client Currency", style = MaterialTheme.typography.labelSmall)
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .horizontalScroll(rememberScrollState())
                                            .padding(top = 4.dp),
                                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        Money.SUPPORTED_CURRENCIES.forEach { code ->
                                            FilterChip(
                                                selected = newCustomerCurrency == code,
                                                onClick = { newCustomerCurrency = code },
                                                label = { Text(code) }
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }

                    // --- SECTION 2: PAYMENT TERMS & DISCOUNT ---
                    item {
                        Card(
                            shape = RoundedCornerShape(20.dp),
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                            elevation = CardDefaults.cardElevation(defaultElevation = 0.dp),
                            modifier = Modifier.border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(20.dp))
                        ) {
                            Column(modifier = Modifier.padding(16.dp)) {
                                Text(
                                    text = "2. Payment Terms & Discount",
                                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold)
                                )

                                Spacer(modifier = Modifier.height(10.dp))

                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    OutlinedTextField(
                                        value = dueDateDaysStr,
                                        onValueChange = { dueDateDaysStr = it },
                                        label = { Text("Due Days *") },
                                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                        isError = !isDueDateValid,
                                        supportingText = {
                                            if (!isDueDateValid) {
                                                Text("1–365 days", color = MaterialTheme.colorScheme.error)
                                            } else {
                                                Text("Due in $dueDateDays days")
                                            }
                                        },
                                        singleLine = true,
                                        shape = RoundedCornerShape(12.dp),
                                        modifier = Modifier
                                            .weight(1f)
                                            .testTag("due_date_days_input")
                                    )

                                    OutlinedTextField(
                                        value = discountStr,
                                        onValueChange = { discountStr = it },
                                        label = { Text("Discount ($activeCurrency)") },
                                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                                        isError = !isDiscountValid,
                                        supportingText = {
                                            if (!isDiscountValid) {
                                                Text("Invalid amount", color = MaterialTheme.colorScheme.error)
                                            } else {
                                                Text("Optional")
                                            }
                                        },
                                        singleLine = true,
                                        shape = RoundedCornerShape(12.dp),
                                        modifier = Modifier
                                            .weight(1f)
                                            .testTag("invoice_discount_input")
                                    )
                                }
                            }
                        }
                    }

                    // --- SECTION 3: LINE ITEMS ---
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
                                    val first = products.firstOrNull()
                                    if (first != null) {
                                        lineItems.add(EditableLineItem(initialProduct = first, currency = activeCurrency))
                                    } else {
                                        lineItems.add(
                                            EditableLineItem(
                                                currency = activeCurrency,
                                                initialTitle = "Custom Item",
                                                initialUnitPrice = Money.formatPlainMajor(5000L, activeCurrency)
                                            )
                                        )
                                    }
                                },
                                shape = RoundedCornerShape(12.dp),
                                colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.primaryContainer),
                                modifier = Modifier
                                    .heightIn(min = 48.dp)
                                    .testTag("add_line_item_button")
                            ) {
                                Icon(imageVector = Icons.Default.Add, contentDescription = "Add", tint = MaterialTheme.colorScheme.primary)
                                Spacer(modifier = Modifier.width(4.dp))
                                Text("Add Item", color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.Bold)
                            }
                        }
                    }

                    itemsIndexed(items = lineItems, key = { _, item -> item.key }) { index, item ->
                        val calculated = item.calculate(activeCurrency)
                        Card(
                            shape = RoundedCornerShape(16.dp),
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
                            elevation = CardDefaults.cardElevation(defaultElevation = 0.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .border(
                                    1.dp,
                                    if (!item.isValid(activeCurrency)) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.outlineVariant,
                                    RoundedCornerShape(16.dp)
                                )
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
                                            modifier = Modifier.testTag("remove_line_item_$index")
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

                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    OutlinedTextField(
                                        value = item.unitPriceStr,
                                        onValueChange = { item.unitPriceStr = it },
                                        label = { Text("Price ($activeCurrency) *") },
                                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                                        isError = !item.isUnitPriceValid(activeCurrency),
                                        singleLine = true,
                                        shape = RoundedCornerShape(10.dp),
                                        modifier = Modifier
                                            .weight(1.1f)
                                            .testTag("item_price_input_$index")
                                    )

                                    OutlinedTextField(
                                        value = item.quantityStr,
                                        onValueChange = { item.quantityStr = it },
                                        label = { Text("Qty *") },
                                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                                        isError = !item.isQuantityValid,
                                        singleLine = true,
                                        shape = RoundedCornerShape(10.dp),
                                        modifier = Modifier
                                            .weight(0.75f)
                                            .testTag("item_qty_input_$index")
                                    )

                                    OutlinedTextField(
                                        value = item.taxRateStr,
                                        onValueChange = { item.taxRateStr = it },
                                        label = { Text("Tax % *") },
                                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                                        isError = !item.isTaxRateValid,
                                        singleLine = true,
                                        shape = RoundedCornerShape(10.dp),
                                        modifier = Modifier
                                            .weight(0.75f)
                                            .testTag("item_tax_input_$index")
                                    )
                                }

                                if (calculated == null) {
                                    Text(
                                        text = "Enter a title, positive price/quantity, and tax rate between 0% and 100%.",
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
                                            text = "Item Total: ${Money.format(calculated.totalPriceMinor, activeCurrency)}",
                                            style = MaterialTheme.typography.bodySmall.copy(
                                                fontWeight = FontWeight.Bold,
                                                fontFeatureSettings = "tnum"
                                            ),
                                            color = MaterialTheme.colorScheme.primary
                                        )
                                    }
                                }
                            }
                        }
                    }

                    // --- SECTION 4: LIVE CALCULATED SUMMARY ---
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
                                        color = MaterialTheme.colorScheme.onPrimaryContainer
                                    )
                                )

                                Spacer(modifier = Modifier.height(8.dp))

                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Text("Subtotal:", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.8f))
                                    Text(Money.format(summary.subtotalMinor, activeCurrency), style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Bold, fontFeatureSettings = "tnum"), color = MaterialTheme.colorScheme.onPrimaryContainer)
                                }

                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Text("Estimated Tax:", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.8f))
                                    Text(Money.format(summary.taxAmountMinor, activeCurrency), style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Bold, fontFeatureSettings = "tnum"), color = MaterialTheme.colorScheme.onPrimaryContainer)
                                }

                                if (summary.discountAmountMinor > 0L) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween
                                    ) {
                                        Text("Discount:", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.8f))
                                        Text("-${Money.format(summary.discountAmountMinor, activeCurrency)}", style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Bold, fontFeatureSettings = "tnum"), color = MaterialTheme.colorScheme.primary)
                                    }
                                }

                                HorizontalDivider(
                                    modifier = Modifier.padding(vertical = 8.dp),
                                    color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.25f)
                                )

                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        "Total Payable:",
                                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                                        color = MaterialTheme.colorScheme.onPrimaryContainer
                                    )
                                    Text(
                                        Money.format(summary.totalAmountMinor, activeCurrency),
                                        style = MaterialTheme.typography.titleLarge.copy(
                                            fontWeight = FontWeight.ExtraBold,
                                            fontSize = 20.sp,
                                            fontFeatureSettings = "tnum"
                                        ),
                                        color = MaterialTheme.colorScheme.primary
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
                            modifier = Modifier.border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(20.dp))
                        ) {
                            Column(modifier = Modifier.padding(16.dp)) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text("Automated Recurring Schedule", style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold))
                                        Text("Auto-generate next invoice on recurring cadence", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                    }
                                    Switch(
                                        checked = isRecurring,
                                        onCheckedChange = { isRecurring = it },
                                        modifier = Modifier.testTag("recurring_switch")
                                    )
                                }

                                AnimatedVisibility(visible = isRecurring) {
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .horizontalScroll(rememberScrollState())
                                            .padding(top = 10.dp),
                                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        BillingIntervals.CHECKOUT_SUPPORTED.forEach { interval ->
                                            FilterChip(
                                                selected = recurringInterval == interval,
                                                onClick = { recurringInterval = interval },
                                                label = { Text(interval) }
                                            )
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
                                address = newCustomerAddress.trim(),
                                currency = activeCurrency
                            )
                        } else {
                            selectedClient ?: return@Button
                        }

                        onCreateInvoice(
                            targetClient,
                            dueDateDays,
                            validLineInputs,
                            summary.discountAmountMinor,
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
                        text = "Generate & Issue (${Money.format(summary.totalAmountMinor, activeCurrency)})",
                        fontWeight = FontWeight.Bold,
                        fontSize = 15.sp
                    )
                }
            }
        }
    }
}
