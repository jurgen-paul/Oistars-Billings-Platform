package com.example.ui.components

import androidx.compose.foundation.layout.*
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
import com.example.util.Money

@Composable
fun CreateProductDialog(
    defaultCurrency: String = "USD",
    onDismiss: () -> Unit,
    onAddProduct: (title: String, description: String, unitPriceMinor: Long, currency: String, unitType: String, taxRateBps: Int) -> Unit
) {
    var title by remember { mutableStateOf("") }
    var description by remember { mutableStateOf("") }
    var priceStr by remember { mutableStateOf("") }
    var unitType by remember { mutableStateOf("Month") }
    var taxRateStr by remember { mutableStateOf("10") }

    val parsedPriceMinor = Money.parseMajorToMinor(priceStr, defaultCurrency)
    val parsedTaxBps = Money.parseTaxRateToBps(taxRateStr)
    val isValid = title.isNotBlank() && (parsedPriceMinor != null && parsedPriceMinor > 0L) && parsedTaxBps != null

    Dialog(onDismissRequest = onDismiss) {
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp)
                .testTag("create_product_dialog"),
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
                        text = "Add Product / Service",
                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold)
                    )
                    IconButton(onClick = onDismiss) {
                        Icon(imageVector = Icons.Default.Close, contentDescription = "Close")
                    }
                }

                Spacer(modifier = Modifier.height(12.dp))

                OutlinedTextField(
                    value = title,
                    onValueChange = { title = it },
                    label = { Text("Title / Service Name") },
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("product_title_input"),
                    singleLine = true
                )

                Spacer(modifier = Modifier.height(8.dp))

                OutlinedTextField(
                    value = description,
                    onValueChange = { description = it },
                    label = { Text("Description") },
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("product_description_input")
                )

                Spacer(modifier = Modifier.height(8.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedTextField(
                        value = priceStr,
                        onValueChange = { priceStr = it },
                        label = { Text("Unit Price ($defaultCurrency)") },
                        isError = priceStr.isNotEmpty() && (parsedPriceMinor == null || parsedPriceMinor <= 0L),
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        modifier = Modifier
                            .weight(1f)
                            .testTag("product_price_input"),
                        singleLine = true
                    )

                    OutlinedTextField(
                        value = taxRateStr,
                        onValueChange = { taxRateStr = it },
                        label = { Text("Tax Rate (%)") },
                        isError = taxRateStr.isNotEmpty() && parsedTaxBps == null,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        modifier = Modifier
                            .weight(1f)
                            .testTag("product_tax_input"),
                        singleLine = true
                    )
                }

                Spacer(modifier = Modifier.height(10.dp))

                Text("Billing Unit Type", style = MaterialTheme.typography.labelMedium)
                Row(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    modifier = Modifier.padding(top = 4.dp)
                ) {
                    listOf("Month", "Hour", "Unit", "Fixed").forEach { u ->
                        FilterChip(
                            selected = unitType == u,
                            onClick = { unitType = u },
                            label = { Text(u) }
                        )
                    }
                }

                Spacer(modifier = Modifier.height(16.dp))

                Button(
                    onClick = {
                        val priceMinor = parsedPriceMinor ?: return@Button
                        val taxBps = parsedTaxBps ?: return@Button
                        onAddProduct(title, description, priceMinor, defaultCurrency, unitType, taxBps)
                        onDismiss()
                    },
                    enabled = isValid,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                        .testTag("submit_product_button"),
                    shape = RoundedCornerShape(12.dp)
                ) {
                    Text("Add to Catalog", fontWeight = FontWeight.Bold)
                }
            }
        }
    }
}
