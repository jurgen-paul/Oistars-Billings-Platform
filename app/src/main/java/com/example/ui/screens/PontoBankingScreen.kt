package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.AccountBalance
import androidx.compose.material.icons.filled.ArrowDownward
import androidx.compose.material.icons.filled.ArrowUpward
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material.icons.filled.Key
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Sync
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.model.Invoice
import com.example.ui.theme.OistarsGreenSuccess
import com.example.ui.theme.OistarsOrangePending
import com.example.ui.theme.OistarsRedOverdue
import com.example.util.Money
import com.example.util.PontoAccount
import com.example.util.PontoClient
import com.example.util.PontoStatus
import com.example.util.PontoTransaction
import java.text.SimpleDateFormat
import java.util.Locale
import java.util.TimeZone

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PontoBankingScreen(
    pontoStatus: PontoStatus?,
    accounts: List<PontoAccount>,
    selectedAccountId: String?,
    transactions: List<PontoTransaction>,
    hasMoreTransactions: Boolean,
    isLoadingAccounts: Boolean,
    isLoadingTransactions: Boolean,
    isSyncing: Boolean,
    errorMessage: String?,
    successMessage: String?,
    isBackendConfigured: Boolean,
    hasBackendKey: Boolean,
    invoices: List<Invoice>,
    reconciledTransactionRefs: Set<String>,
    onNavigateBack: () -> Unit,
    onOpenBackendSettings: () -> Unit,
    onRefresh: () -> Unit,
    onSelectAccount: (String) -> Unit,
    onSyncAccount: () -> Unit,
    onLoadMore: () -> Unit,
    onReconcileTransaction: (PontoTransaction, Invoice) -> Unit,
    onDismissFeedback: () -> Unit
) {
    BackHandler { onNavigateBack() }

    var searchQuery by remember { mutableStateOf("") }
    var directionFilter by remember { mutableStateOf("All") }

    LaunchedEffect(isBackendConfigured, hasBackendKey) {
        if (isBackendConfigured && hasBackendKey && accounts.isEmpty() && !isLoadingAccounts) {
            onRefresh()
        }
    }

    val selectedAccount = remember(accounts, selectedAccountId) {
        accounts.firstOrNull { it.id == selectedAccountId } ?: accounts.firstOrNull()
    }

    val filteredTransactions = remember(transactions, searchQuery, directionFilter) {
        transactions.filter { tx ->
            val matchesDirection = when (directionFilter) {
                "Incoming" -> tx.amountMinor > 0L
                "Outgoing" -> tx.amountMinor < 0L
                else -> true
            }
            val q = searchQuery.trim()
            val matchesQuery = q.isEmpty() ||
                (tx.counterpartName?.contains(q, ignoreCase = true) == true) ||
                (tx.description?.contains(q, ignoreCase = true) == true) ||
                (tx.remittanceInformation?.contains(q, ignoreCase = true) == true) ||
                (tx.internalReference?.contains(q, ignoreCase = true) == true) ||
                tx.counterpartIbanLast4.contains(q, ignoreCase = true)
            matchesDirection && matchesQuery
        }
    }

    Scaffold(
        modifier = Modifier
            .fillMaxSize()
            .testTag("ponto_banking_screen"),
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text(
                            text = "Ponto Banking",
                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.ExtraBold),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = "Live bank accounts & transaction feed",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                },
                navigationIcon = {
                    IconButton(
                        onClick = onNavigateBack,
                        modifier = Modifier.testTag("ponto_back_button")
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = "Back to dashboard"
                        )
                    }
                },
                actions = {
                    IconButton(
                        onClick = onOpenBackendSettings,
                        modifier = Modifier.testTag("ponto_settings_button")
                    ) {
                        Icon(
                            imageVector = Icons.Default.Key,
                            contentDescription = "Configure backend URL and API key",
                            tint = MaterialTheme.colorScheme.primary
                        )
                    }
                    IconButton(
                        onClick = onRefresh,
                        enabled = isBackendConfigured && hasBackendKey && !isLoadingAccounts,
                        modifier = Modifier.testTag("ponto_refresh_button")
                    ) {
                        if (isLoadingAccounts) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(20.dp),
                                strokeWidth = 2.dp
                            )
                        } else {
                            Icon(
                                imageVector = Icons.Default.Refresh,
                                contentDescription = "Refresh Ponto accounts and transactions",
                                tint = MaterialTheme.colorScheme.primary
                            )
                        }
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.surface
                )
            )
        }
    ) { innerPadding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .widthIn(max = 720.dp),
            contentPadding = PaddingValues(
                start = 16.dp,
                end = 16.dp,
                top = 12.dp,
                bottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding() + 24.dp
            ),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // Backend / key missing gate
            if (!isBackendConfigured || !hasBackendKey) {
                item {
                    PontoSetupCard(
                        title = if (!isBackendConfigured) "Backend URL required" else "Admin API key required",
                        body = if (!isBackendConfigured) {
                            "Set CHECKOUT_BACKEND_URL to your Oistars server to connect Ponto bank feeds securely."
                        } else {
                            "Enter your server ADMIN_API_KEY to load Ponto accounts, sync balances, and reconcile incoming invoice payments."
                        },
                        buttonLabel = if (!isBackendConfigured) "Configure Backend" else "Enter API Key",
                        onAction = onOpenBackendSettings
                    )
                }
            } else {
                // Status / feedback banners
                if (errorMessage != null) {
                    item {
                        PontoFeedbackBanner(
                            message = errorMessage,
                            isError = true,
                            onDismiss = onDismissFeedback
                        )
                    }
                }
                if (successMessage != null) {
                    item {
                        PontoFeedbackBanner(
                            message = successMessage,
                            isError = false,
                            onDismiss = onDismissFeedback
                        )
                    }
                }

                // Ponto server status chip when unconfigured
                if (pontoStatus != null && !pontoStatus.configured) {
                    item {
                        PontoSetupCard(
                            title = "Connect Ponto on your server",
                            body = pontoStatus.error
                                ?: "Add PONTO_CLIENT_ID and PONTO_CLIENT_SECRET to server/.env and restart the backend.",
                            buttonLabel = "Retry Check",
                            onAction = onRefresh
                        )
                    }
                }

                // Account selector cards
                if (accounts.isNotEmpty()) {
                    item {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "Linked Bank Accounts (${accounts.size})",
                                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Button(
                                onClick = onSyncAccount,
                                enabled = selectedAccount != null && !isSyncing,
                                modifier = Modifier
                                    .heightIn(min = 48.dp)
                                    .testTag("ponto_sync_button"),
                                shape = RoundedCornerShape(12.dp)
                            ) {
                                if (isSyncing) {
                                    CircularProgressIndicator(
                                        modifier = Modifier.size(16.dp),
                                        strokeWidth = 2.dp,
                                        color = MaterialTheme.colorScheme.onPrimary
                                    )
                                } else {
                                    Icon(
                                        imageVector = Icons.Default.Sync,
                                        contentDescription = null,
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(
                                    text = if (isSyncing) "Syncing…" else "Sync Bank",
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 13.sp
                                )
                            }
                        }
                    }

                    item {
                        LazyRow(
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            items(accounts, key = { it.id }) { account ->
                                PontoAccountCard(
                                    account = account,
                                    selected = account.id == selectedAccount?.id,
                                    onClick = { onSelectAccount(account.id) }
                                )
                            }
                        }
                    }
                } else if (!isLoadingAccounts && errorMessage == null && pontoStatus?.configured != false) {
                    item {
                        Card(
                            shape = RoundedCornerShape(16.dp),
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f))
                        ) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(20.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Default.AccountBalance,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(32.dp)
                                )
                                Text(
                                    text = "No linked bank accounts yet",
                                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold)
                                )
                                Text(
                                    text = "Authorize your ING or EU business account in the Ponto dashboard, then tap Refresh.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }

                // Transactions header, search & direction filters
                if (selectedAccount != null) {
                    item {
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Text(
                                text = "Transactions",
                                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            OutlinedTextField(
                                value = searchQuery,
                                onValueChange = { searchQuery = it },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("ponto_search_input"),
                                placeholder = { Text("Search counterpart, reference, or IBAN last 4") },
                                leadingIcon = {
                                    Icon(
                                        imageVector = Icons.Default.Search,
                                        contentDescription = null
                                    )
                                },
                                trailingIcon = {
                                    if (searchQuery.isNotEmpty()) {
                                        IconButton(onClick = { searchQuery = "" }) {
                                            Icon(
                                                imageVector = Icons.Default.Clear,
                                                contentDescription = "Clear search"
                                            )
                                        }
                                    }
                                },
                                singleLine = true,
                                shape = RoundedCornerShape(12.dp)
                            )
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                listOf("All", "Incoming", "Outgoing").forEach { filter ->
                                    FilterChip(
                                        selected = directionFilter == filter,
                                        onClick = { directionFilter = filter },
                                        label = { Text(filter) },
                                        modifier = Modifier
                                            .heightIn(min = 48.dp)
                                            .testTag("ponto_filter_${filter.lowercase()}")
                                    )
                                }
                            }
                        }
                    }

                    if (isLoadingTransactions && transactions.isEmpty()) {
                        item {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = 32.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                CircularProgressIndicator()
                            }
                        }
                    } else if (filteredTransactions.isEmpty()) {
                        item {
                            Card(
                                shape = RoundedCornerShape(14.dp),
                                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f))
                            ) {
                                Text(
                                    text = if (transactions.isEmpty()) {
                                        "No transactions returned for this account yet. Tap Sync Bank to pull recent activity."
                                    } else {
                                        "No transactions match your current filter."
                                    },
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.padding(16.dp)
                                )
                            }
                        }
                    } else {
                        items(filteredTransactions, key = { it.id }) { tx ->
                            val paymentRef = PontoClient.paymentReferenceFor(tx)
                            val alreadyReconciled = paymentRef in reconciledTransactionRefs
                            val matchedInvoice = if (!alreadyReconciled) {
                                PontoClient.findMatchingInvoice(tx, invoices)
                            } else {
                                null
                            }
                            PontoTransactionRow(
                                tx = tx,
                                alreadyReconciled = alreadyReconciled,
                                matchedInvoice = matchedInvoice,
                                onReconcile = { inv -> onReconcileTransaction(tx, inv) }
                            )
                        }

                        if (hasMoreTransactions) {
                            item {
                                OutlinedButton(
                                    onClick = onLoadMore,
                                    enabled = !isLoadingTransactions,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .heightIn(min = 48.dp)
                                        .testTag("ponto_load_more_button"),
                                    shape = RoundedCornerShape(12.dp)
                                ) {
                                    if (isLoadingTransactions) {
                                        CircularProgressIndicator(
                                            modifier = Modifier.size(18.dp),
                                            strokeWidth = 2.dp
                                        )
                                    } else {
                                        Text("Load More Transactions", fontWeight = FontWeight.Bold)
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

@Composable
private fun PontoAccountCard(
    account: PontoAccount,
    selected: Boolean,
    onClick: () -> Unit
) {
    val borderColor = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant
    val containerColor = if (selected) {
        MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f)
    } else {
        MaterialTheme.colorScheme.surface
    }
    Card(
        modifier = Modifier
            .width(268.dp)
            .clip(RoundedCornerShape(16.dp))
            .clickable(onClick = onClick)
            .testTag("ponto_account_card_${account.ibanLast4}"),
        shape = RoundedCornerShape(16.dp),
        border = BorderStroke(if (selected) 2.dp else 1.dp, borderColor),
        colors = CardDefaults.cardColors(containerColor = containerColor),
        elevation = CardDefaults.cardElevation(defaultElevation = if (selected) 3.dp else 1.dp)
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = account.name ?: account.product ?: "Bank Account",
                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
                Spacer(modifier = Modifier.width(6.dp))
                Surface(
                    color = MaterialTheme.colorScheme.surfaceVariant,
                    shape = RoundedCornerShape(6.dp)
                ) {
                    Text(
                        text = account.currency,
                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                    )
                }
            }

            Text(
                text = buildString {
                    append(account.referenceType)
                    if (account.ibanLast4.isNotBlank()) append(" •••• ${account.ibanLast4}")
                    account.holderName?.let { append(" • $it") }
                },
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )

            Spacer(modifier = Modifier.height(2.dp))

            Text(
                text = account.availableMinor?.let { Money.format(it, account.currency) } ?: "—",
                style = MaterialTheme.typography.titleLarge.copy(
                    fontWeight = FontWeight.ExtraBold,
                    fontFeatureSettings = "tnum"
                ),
                color = MaterialTheme.colorScheme.onSurface
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = "Current: ${account.currentMinor?.let { Money.format(it, account.currency) } ?: "—"}",
                    style = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = "tnum"),
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                account.synchronizedAt?.let { iso ->
                    Text(
                        text = formatPontoDate(iso),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            if (account.deprecated) {
                Text(
                    text = "Consent expired — reconnect in Ponto",
                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                    color = OistarsRedOverdue
                )
            }
        }
    }
}

@Composable
private fun PontoTransactionRow(
    tx: PontoTransaction,
    alreadyReconciled: Boolean,
    matchedInvoice: Invoice?,
    onReconcile: (Invoice) -> Unit
) {
    val isIncoming = tx.amountMinor > 0L
    val accentColor = if (isIncoming) OistarsGreenSuccess else MaterialTheme.colorScheme.onSurface
    val iconTint = if (isIncoming) OistarsGreenSuccess else OistarsOrangePending

    Card(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("ponto_tx_row_${tx.id.take(8)}"),
        shape = RoundedCornerShape(14.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        elevation = CardDefaults.cardElevation(defaultElevation = 1.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier
                        .size(38.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .background(iconTint.copy(alpha = 0.14f)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = if (isIncoming) Icons.Default.ArrowDownward else Icons.Default.ArrowUpward,
                        contentDescription = if (isIncoming) "Incoming payment" else "Outgoing payment",
                        tint = iconTint,
                        modifier = Modifier.size(18.dp)
                    )
                }

                Spacer(modifier = Modifier.width(10.dp))

                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = tx.counterpartName
                            ?: tx.description
                            ?: tx.remittanceInformation
                            ?: "Bank transaction",
                        style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Bold),
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    val metaLine = buildString {
                        tx.executionDate?.let { append(formatPontoDate(it)) }
                        if (tx.counterpartIbanLast4.isNotBlank()) {
                            if (isNotEmpty()) append(" • ")
                            append("•••• ${tx.counterpartIbanLast4}")
                        }
                    }
                    if (metaLine.isNotEmpty()) {
                        Text(
                            text = metaLine,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }

                Spacer(modifier = Modifier.width(8.dp))

                Column(horizontalAlignment = Alignment.End) {
                    Text(
                        text = Money.formatSigned(tx.amountMinor, tx.currency),
                        style = MaterialTheme.typography.bodyMedium.copy(
                            fontWeight = FontWeight.ExtraBold,
                            fontFeatureSettings = "tnum"
                        ),
                        color = accentColor
                    )
                    if (alreadyReconciled) {
                        Text(
                            text = "MATCHED",
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontWeight = FontWeight.Bold,
                                fontSize = 10.sp
                            ),
                            color = OistarsGreenSuccess
                        )
                    }
                }
            }

            val detailText = tx.remittanceInformation ?: tx.description
            if (!detailText.isNullOrBlank() && detailText != tx.counterpartName) {
                Text(
                    text = detailText,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }

            if (matchedInvoice != null) {
                FilledTonalButton(
                    onClick = { onReconcile(matchedInvoice) },
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .testTag("ponto_match_invoice_${matchedInvoice.invoiceNumber}"),
                    shape = RoundedCornerShape(10.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.CheckCircle,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = "Match & Mark Paid: ${matchedInvoice.invoiceNumber}",
                        fontWeight = FontWeight.Bold,
                        fontSize = 13.sp
                    )
                }
            }
        }
    }
}

@Composable
private fun PontoSetupCard(
    title: String,
    body: String,
    buttonLabel: String,
    onAction: () -> Unit
) {
    Card(
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f))
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                color = MaterialTheme.colorScheme.onSurface
            )
            Text(
                text = body,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Button(
                onClick = onAction,
                modifier = Modifier
                    .heightIn(min = 48.dp)
                    .testTag("ponto_configure_backend_button"),
                shape = RoundedCornerShape(12.dp)
            ) {
                Text(buttonLabel, fontWeight = FontWeight.Bold)
            }
        }
    }
}

@Composable
private fun PontoFeedbackBanner(
    message: String,
    isError: Boolean,
    onDismiss: () -> Unit
) {
    val bg = if (isError) MaterialTheme.colorScheme.errorContainer else OistarsGreenSuccess.copy(alpha = 0.14f)
    val fg = if (isError) MaterialTheme.colorScheme.onErrorContainer else OistarsGreenSuccess
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(bg)
            .padding(horizontal = 12.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(
            imageVector = if (isError) Icons.Default.Warning else Icons.Default.CheckCircle,
            contentDescription = null,
            tint = fg,
            modifier = Modifier.size(18.dp)
        )
        Spacer(modifier = Modifier.width(8.dp))
        Text(
            text = message,
            style = MaterialTheme.typography.bodySmall,
            color = fg,
            modifier = Modifier.weight(1f)
        )
        IconButton(onClick = onDismiss) {
            Icon(
                imageVector = Icons.Default.Clear,
                contentDescription = "Dismiss message",
                tint = fg,
                modifier = Modifier.size(18.dp)
            )
        }
    }
}

private fun formatPontoDate(iso: String): String {
    return runCatching {
        val parser = SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss", Locale.US).apply {
            timeZone = TimeZone.getTimeZone("UTC")
        }
        val date = parser.parse(iso.take(19)) ?: return iso.take(10)
        SimpleDateFormat("MMM d, HH:mm", Locale.getDefault()).format(date)
    }.getOrDefault(iso.take(10))
}
