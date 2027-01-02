package com.example.ui.components

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import com.example.data.model.Client
import com.example.util.BillingIntervals
import com.example.util.Money

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CreateRuleDialog(
    clients: List<Client>,
    onDismiss: () -> Unit,
    onAddRule: (client: Client, serviceTitle: String, amountMinor: Long, taxRateBps: Int, frequency: String, autoCharge: Boolean) -> Unit
) {
    var selectedClient by remember { mutableStateOf(clients.firstOrNull()) }
    var serviceTitle by remember { mutableStateOf("") }
    var amountStr by remember { mutableStateOf("") }
    var taxRateStr by remember { mutableStateOf("10") }
    var frequency by remember { mutableStateOf("Monthly") }
    var autoCharge by remember { mutableStateOf(true) }
    var clientDropdownExpanded by remember { mutableStateOf(false) }

    val currency = Money.normalizeCurrency(selectedClient?.currency)
    val parsedAmountMinor = Money.parseMajorToMinor(amountStr, currency)
    val parsedTaxBps = Money.parseTaxRateToBps(taxRateStr)
    val isValid = selectedClient != null &&
        serviceTitle.isNotBlank() &&
        parsedAmountMinor != null && parsedAmountMinor > 0L &&
        parsedTaxBps != null

    Dialog(onDismissRequest = onDismiss) {
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp)
                .testTag("create_rule_dialog"),
            shape = RoundedCornerShape(20.dp),
            color = MaterialTheme.colorScheme.surface,
            tonalElevation = 6.dp
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(20.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Create Automated Billing Rule",
                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold)
                    )
                    IconButton(onClick = onDismiss) {
                        Icon(imageVector = Icons.Default.Close, contentDescription = "Close")
                    }
                }

                Spacer(modifier = Modifier.height(12.dp))

                ExposedDropdownMenuBox(
                    expanded = clientDropdownExpanded,
                    onExpandedChange = { clientDropdownExpanded = !clientDropdownExpanded }
                ) {
                    OutlinedTextField(
                        value = selectedClient?.let { "${it.name} (${it.companyName})" } ?: "Select Client",
                        onValueChange = {},
                        readOnly = true,
                        label = { Text("Select Client") },
                        trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = clientDropdownExpanded) },
                        modifier = Modifier
                            .menuAnchor(MenuAnchorType.PrimaryNotEditable)
                            .fillMaxWidth()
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

                Spacer(modifier = Modifier.height(8.dp))

                OutlinedTextField(
                    value = serviceTitle,
                    onValueChange = { serviceTitle = it },
                    label = { Text("Service / Subscription Title") },
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("rule_service_input"),
                    singleLine = true
                )

                Spacer(modifier = Modifier.height(8.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedTextField(
                        value = amountStr,
                        onValueChange = { amountStr = it },
                        label = { Text("Amount ($currency)") },
                        isError = amountStr.isNotEmpty() && (parsedAmountMinor == null || parsedAmountMinor <= 0L),
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        modifier = Modifier
                            .weight(1.2f)
                            .testTag("rule_amount_input"),
                        singleLine = true
                    )

                    OutlinedTextField(
                        value = taxRateStr,
                        onValueChange = { taxRateStr = it },
                        label = { Text("Tax (%)") },
                        isError = taxRateStr.isNotEmpty() && parsedTaxBps == null,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        modifier = Modifier
                            .weight(0.8f)
                            .testTag("rule_tax_input"),
                        singleLine = true
                    )
                }

                Spacer(modifier = Modifier.height(10.dp))

                Text("Billing Frequency", style = MaterialTheme.typography.labelMedium)
                Row(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState())
                        .padding(top = 4.dp)
                ) {
                    BillingIntervals.CHECKOUT_SUPPORTED.forEach { freq ->
                        FilterChip(
                            selected = frequency == freq,
                            onClick = { frequency = freq },
                            label = { Text(freq) }
                        )
                    }
                }

                Spacer(modifier = Modifier.height(8.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Automated Direct Debit", style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold))
                        Text("Auto-charge payment method on issue date", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f))
                    }
                    Switch(checked = autoCharge, onCheckedChange = { autoCharge = it })
                }

                Spacer(modifier = Modifier.height(16.dp))

                Button(
                    onClick = {
                        val client = selectedClient ?: return@Button
                        val amtMinor = parsedAmountMinor ?: return@Button
                        val taxBps = parsedTaxBps ?: return@Button
                        onAddRule(client, serviceTitle, amtMinor, taxBps, frequency, autoCharge)
                        onDismiss()
                    },
                    enabled = isValid,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                        .testTag("submit_rule_button"),
                    shape = RoundedCornerShape(12.dp)
                ) {
                    Text("Save Rule & Schedule", fontWeight = FontWeight.Bold)
                }
            }
        }
    }
}
