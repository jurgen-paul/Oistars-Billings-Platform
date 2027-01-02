package com.example.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.model.Client
import com.example.data.model.Invoice
import com.example.data.model.PaymentTransaction
import com.example.data.model.ProductService
import com.example.ui.components.ClientDetailDialog
import com.example.ui.theme.*
import com.example.util.Money
import java.util.Locale

@Composable
fun ClientsScreen(
    clients: List<Client>,
    products: List<ProductService>,
    allInvoices: List<Invoice> = emptyList(),
    allPayments: List<PaymentTransaction> = emptyList(),
    onOpenAddClient: () -> Unit,
    onOpenAddProduct: () -> Unit,
    onUpdateClient: (Client) -> Unit = {},
    onDeleteClient: (Client) -> Unit = {},
    onSelectInvoice: (Invoice) -> Unit = {},
    modifier: Modifier = Modifier
) {
    var selectedTab by remember { mutableStateOf(0) } // 0 = Clients, 1 = Services Catalog
    var clientSearchQuery by remember { mutableStateOf("") }

    // Client selected for detail dialog
    var selectedClientForDetail by remember { mutableStateOf<Client?>(null) }

    val filteredClients = remember(clients, clientSearchQuery) {
        if (clientSearchQuery.isBlank()) clients
        else clients.filter {
            it.name.contains(clientSearchQuery, ignoreCase = true) ||
                    it.companyName.contains(clientSearchQuery, ignoreCase = true) ||
                    it.email.contains(clientSearchQuery, ignoreCase = true) ||
                    it.phone.contains(clientSearchQuery, ignoreCase = true)
        }
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .padding(horizontal = 16.dp)
            .testTag("clients_screen")
    ) {
        Spacer(modifier = Modifier.height(16.dp))

        // Tab Selector
        TabRow(
            selectedTabIndex = selectedTab,
            containerColor = SleekSurfaceContainer,
            contentColor = MaterialTheme.colorScheme.primary,
            modifier = Modifier.clip(RoundedCornerShape(14.dp))
        ) {
            Tab(
                selected = selectedTab == 0,
                onClick = { selectedTab = 0 },
                text = { Text("Clients (${clients.size})", fontWeight = FontWeight.Bold) },
                icon = { Icon(imageVector = Icons.Default.Business, contentDescription = "Clients") },
                modifier = Modifier.testTag("tab_clients")
            )
            Tab(
                selected = selectedTab == 1,
                onClick = { selectedTab = 1 },
                text = { Text("Services (${products.size})", fontWeight = FontWeight.Bold) },
                icon = { Icon(imageVector = Icons.Default.Inventory, contentDescription = "Services") },
                modifier = Modifier.testTag("tab_products")
            )
        }

        Spacer(modifier = Modifier.height(14.dp))

        if (selectedTab == 0) {
            // --- TAB 0: CLIENT MANAGEMENT ---
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column {
                    Text(
                        text = "Client Directory",
                        style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.ExtraBold)
                    )
                    Text(
                        text = "Track billed totals, details & payments",
                        style = MaterialTheme.typography.labelMedium,
                        color = SleekMutedText
                    )
                }

                Button(
                    onClick = onOpenAddClient,
                    modifier = Modifier.testTag("add_client_button"),
                    shape = RoundedCornerShape(12.dp)
                ) {
                    Icon(imageVector = Icons.Default.Add, contentDescription = "Add Client")
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("Add Client", fontWeight = FontWeight.Bold)
                }
            }

            Spacer(modifier = Modifier.height(12.dp))

            // Search input field
            OutlinedTextField(
                value = clientSearchQuery,
                onValueChange = { clientSearchQuery = it },
                placeholder = { Text("Search clients by name, company, email...") },
                leadingIcon = { Icon(Icons.Default.Search, contentDescription = "Search") },
                trailingIcon = {
                    if (clientSearchQuery.isNotEmpty()) {
                        IconButton(onClick = { clientSearchQuery = "" }) {
                            Icon(Icons.Default.Clear, contentDescription = "Clear")
                        }
                    }
                },
                singleLine = true,
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("client_search_input")
            )

            Spacer(modifier = Modifier.height(12.dp))

            if (filteredClients.isEmpty()) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(32.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Icon(
                            imageVector = Icons.Default.People,
                            contentDescription = null,
                            tint = SleekMutedText,
                            modifier = Modifier.size(48.dp)
                        )
                        Spacer(modifier = Modifier.height(8.dp))
                        Text(
                            text = if (clientSearchQuery.isBlank()) "No clients saved yet." else "No clients match '$clientSearchQuery'.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = SleekMutedText
                        )
                    }
                }
            } else {
                LazyColumn(
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                    contentPadding = PaddingValues(bottom = 24.dp)
                ) {
                    items(filteredClients) { client ->
                        // Calculate client specific metrics for summary card
                        val cInvoices = allInvoices.filter {
                            it.clientId == client.id ||
                                    (client.companyName.isNotBlank() && it.clientName.equals(client.companyName, ignoreCase = true)) ||
                                    it.clientName.equals(client.name, ignoreCase = true)
                        }
                        val totalBilledMinor = cInvoices.sumOf { it.totalAmountMinor }
                        val totalPaidMinor = cInvoices.sumOf { it.amountPaidMinor }
                        val outstandingMinor = (totalBilledMinor - totalPaidMinor).coerceAtLeast(0L)
                        val clientCurrency = Money.normalizeCurrency(client.currency)

                        Card(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { selectedClientForDetail = client }
                                .testTag("client_item_${client.id}"),
                            shape = RoundedCornerShape(20.dp),
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                            elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
                            border = androidx.compose.foundation.BorderStroke(1.dp, SleekBorderLight)
                        ) {
                            Column(modifier = Modifier.padding(16.dp)) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        modifier = Modifier.weight(1f)
                                    ) {
                                        Box(
                                            modifier = Modifier
                                                .size(40.dp)
                                                .clip(CircleShape)
                                                .background(MaterialTheme.colorScheme.primaryContainer),
                                            contentAlignment = Alignment.Center
                                        ) {
                                            Text(
                                                text = (client.companyName.ifBlank { client.name }).take(1).uppercase(),
                                                style = MaterialTheme.typography.titleMedium.copy(
                                                    fontWeight = FontWeight.ExtraBold,
                                                    color = MaterialTheme.colorScheme.primary
                                                )
                                            )
                                        }
                                        Spacer(modifier = Modifier.width(12.dp))
                                        Column {
                                            Text(
                                                text = client.companyName.ifBlank { client.name },
                                                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold)
                                            )
                                            if (client.companyName.isNotBlank() && client.name.isNotBlank()) {
                                                Text(
                                                    text = "Contact: ${client.name}",
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = SleekMutedText
                                                )
                                            }
                                        }
                                    }

                                    Icon(
                                        imageVector = Icons.Default.ChevronRight,
                                        contentDescription = "View Details",
                                        tint = SleekMutedText
                                    )
                                }

                                Spacer(modifier = Modifier.height(10.dp))

                                // Contact Info Badges
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                                ) {
                                    Text(
                                        text = "✉ ${client.email}",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = SleekMutedText
                                    )
                                    if (client.phone.isNotBlank()) {
                                        Text(
                                            text = "📞 ${client.phone}",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = SleekMutedText
                                        )
                                    }
                                }

                                Spacer(modifier = Modifier.height(12.dp))

                                // Metrics Summary Row
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(12.dp))
                                        .background(SleekSurfaceContainer)
                                        .padding(vertical = 8.dp, horizontal = 12.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column {
                                        Text("Total Billed", style = MaterialTheme.typography.labelSmall, color = SleekMutedText)
                                        Text(
                                            text = Money.format(totalBilledMinor, clientCurrency),
                                            style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold, color = SleekForestGreen, fontFeatureSettings = "tnum")
                                        )
                                    }

                                    Column {
                                        Text("Collected", style = MaterialTheme.typography.labelSmall, color = SleekMutedText)
                                        Text(
                                            text = Money.format(totalPaidMinor, clientCurrency),
                                            style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold, color = OistarsGreenSuccess, fontFeatureSettings = "tnum")
                                        )
                                    }

                                    Column(horizontalAlignment = Alignment.End) {
                                        Text("Outstanding", style = MaterialTheme.typography.labelSmall, color = SleekMutedText)
                                        Text(
                                            text = Money.format(outstandingMinor, clientCurrency),
                                            style = MaterialTheme.typography.labelLarge.copy(
                                                fontWeight = FontWeight.Bold,
                                                color = if (outstandingMinor > 0L) OistarsRedOverdue else SleekForestGreen,
                                                fontFeatureSettings = "tnum"
                                            )
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        } else {
            // --- TAB 1: SERVICES CATALOG ---
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column {
                    Text("Products & Services", style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.ExtraBold))
                    Text("Catalog of items available for invoicing", style = MaterialTheme.typography.labelMedium, color = SleekMutedText)
                }

                Button(
                    onClick = onOpenAddProduct,
                    modifier = Modifier.testTag("add_product_button"),
                    shape = RoundedCornerShape(12.dp)
                ) {
                    Icon(imageVector = Icons.Default.Add, contentDescription = "Add Item")
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("Add Item", fontWeight = FontWeight.Bold)
                }
            }

            Spacer(modifier = Modifier.height(14.dp))

            LazyColumn(
                verticalArrangement = Arrangement.spacedBy(10.dp),
                contentPadding = PaddingValues(bottom = 24.dp)
            ) {
                items(products) { prod ->
                    Card(
                        shape = RoundedCornerShape(16.dp),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                        border = androidx.compose.foundation.BorderStroke(1.dp, SleekBorderLight)
                    ) {
                        Row(
                            modifier = Modifier
                                .padding(16.dp)
                                .fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = prod.title,
                                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold)
                                )
                                Spacer(modifier = Modifier.height(2.dp))
                                Text(
                                    text = prod.description.ifBlank { "Standard billing catalog item" },
                                    style = MaterialTheme.typography.bodySmall,
                                    color = SleekMutedText
                                )
                            }

                            Column(horizontalAlignment = Alignment.End) {
                                Text(
                                    text = Money.format(prod.unitPriceMinor, prod.currency),
                                    style = MaterialTheme.typography.titleMedium.copy(
                                        fontWeight = FontWeight.ExtraBold,
                                        color = SleekForestGreen,
                                        fontFeatureSettings = "tnum"
                                    )
                                )
                                Text(
                                    text = "per ${prod.unitType} (+${Money.formatTaxRateBps(prod.defaultTaxRateBps)}% tax)",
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

    // Client Detail Dialog overlay
    selectedClientForDetail?.let { targetClient ->
        ClientDetailDialog(
            client = targetClient,
            invoices = allInvoices,
            payments = allPayments,
            onDismiss = { selectedClientForDetail = null },
            onUpdateClient = { updated ->
                onUpdateClient(updated)
                selectedClientForDetail = updated
            },
            onDeleteClient = { deleted ->
                onDeleteClient(deleted)
                selectedClientForDetail = null
            },
            onSelectInvoice = onSelectInvoice
        )
    }
}
