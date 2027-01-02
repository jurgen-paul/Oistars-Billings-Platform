package com.example.ui.screens

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.TrendingUp
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.BuildConfig
import com.example.R
import com.example.data.model.Invoice
import com.example.data.model.PaymentTransaction
import com.example.ui.components.InvoiceItemRow
import com.example.ui.components.LiveBalancesCard
import com.example.ui.components.MetricCard
import com.example.ui.theme.*
import com.example.ui.viewmodel.BillingMetrics
import com.example.util.BalancesSnapshot
import com.example.util.Money
import com.example.util.PayoutStatus
import java.text.SimpleDateFormat
import java.util.*

@Composable
fun DashboardScreen(
    metrics: BillingMetrics,
    recentInvoices: List<Invoice>,
    recentPayments: List<PaymentTransaction>,
    isGenerating: Boolean,
    onOpenCreateInvoice: () -> Unit,
    onOpenCreateClient: () -> Unit,
    onTriggerAutoBilling: () -> Unit,
    onSimulateWebhook: () -> Unit,
    onSelectInvoice: (Invoice) -> Unit,
    onViewAllInvoices: () -> Unit,
    payoutStatus: PayoutStatus? = null,
    onOpenPayoutSetup: () -> Unit = {},
    balancesSnapshot: BalancesSnapshot? = null,
    isBalancesLoading: Boolean = false,
    balancesError: String? = null,
    isBalancesBackendConfigured: Boolean = false,
    hasBackendKey: Boolean = false,
    onRefreshBalances: () -> Unit = {},
    onConfigureBackendKey: () -> Unit = {},
    onOpenPontoBanking: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    val dateFormat = SimpleDateFormat("HH:mm:ss", Locale.getDefault())
    val showDebugWebhook = BuildConfig.DEBUG

    LazyColumn(
        modifier = modifier
            .fillMaxSize()
            .padding(horizontal = 16.dp)
            .testTag("dashboard_screen"),
        verticalArrangement = Arrangement.spacedBy(16.dp),
        contentPadding = PaddingValues(top = 16.dp, bottom = 24.dp)
    ) {
        // Hero Banner Card
        item {
            Card(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(170.dp),
                shape = RoundedCornerShape(20.dp),
                elevation = CardDefaults.cardElevation(defaultElevation = 4.dp)
            ) {
                Box(modifier = Modifier.fillMaxSize()) {
                    Image(
                        painter = painterResource(id = R.drawable.img_billing_banner_1786298580408),
                        contentDescription = "Oistars Billing Banner",
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize()
                    )

                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(
                                Brush.horizontalGradient(
                                    colors = listOf(
                                        Color(0xEE0F172A),
                                        Color(0x991E293B),
                                        Color(0x33000000)
                                    )
                                )
                            )
                    )

                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(20.dp),
                        verticalArrangement = Arrangement.Center
                    ) {
                        Surface(
                            color = MaterialTheme.colorScheme.primary,
                            shape = RoundedCornerShape(8.dp)
                        ) {
                            Text(
                                text = "AUTOMATED BILLINGS PLATFORM",
                                style = MaterialTheme.typography.labelSmall.copy(
                                    fontWeight = FontWeight.Bold,
                                    letterSpacing = 1.sp,
                                    fontSize = 10.sp
                                ),
                                color = MaterialTheme.colorScheme.onPrimary,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                            )
                        }

                        Spacer(modifier = Modifier.height(8.dp))

                        Text(
                            text = "Oistars Small Business Billing",
                            style = MaterialTheme.typography.titleLarge.copy(
                                fontWeight = FontWeight.ExtraBold,
                                fontSize = 22.sp
                            ),
                            color = Color.White
                        )

                        Text(
                            text = "Real-time payment tracking & automated invoice generation",
                            style = MaterialTheme.typography.bodySmall,
                            color = Color.White.copy(alpha = 0.8f)
                        )
                    }
                }
            }
        }

        // Live Stripe & ING (Ponto) Balances Card
        item {
            LiveBalancesCard(
                snapshot = balancesSnapshot,
                isLoading = isBalancesLoading,
                errorMessage = balancesError,
                isBackendConfigured = isBalancesBackendConfigured,
                hasBackendKey = hasBackendKey,
                onRefresh = onRefreshBalances,
                onConfigureKey = onConfigureBackendKey,
                onOpenPontoBanking = onOpenPontoBanking
            )
        }

        // Metrics Grid (2x2) — exact minor-unit sums grouped by currency
        item {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    MetricCard(
                        title = "Total Revenue",
                        value = formatMetricTotals(metrics.totalRevenueByCurrency, metrics.displayCurrency),
                        subtitle = "${metrics.paidCount} paid invoices",
                        icon = Icons.AutoMirrored.Filled.TrendingUp,
                        iconTint = OistarsGreenSuccess,
                        iconBgColor = OistarsGreenSuccess.copy(alpha = 0.15f),
                        modifier = Modifier.weight(1f)
                    )

                    MetricCard(
                        title = "Outstanding",
                        value = formatMetricTotals(metrics.outstandingByCurrency, metrics.displayCurrency),
                        subtitle = "${metrics.pendingCount} pending payment",
                        icon = Icons.Default.HourglassTop,
                        iconTint = OistarsBluePrimary,
                        iconBgColor = OistarsBluePrimary.copy(alpha = 0.15f),
                        modifier = Modifier.weight(1f)
                    )
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    MetricCard(
                        title = "Overdue Amount",
                        value = formatMetricTotals(metrics.overdueByCurrency, metrics.displayCurrency),
                        subtitle = "${metrics.overdueCount} overdue notices",
                        icon = Icons.Default.Warning,
                        iconTint = OistarsRedOverdue,
                        iconBgColor = OistarsRedOverdue.copy(alpha = 0.15f),
                        modifier = Modifier.weight(1f)
                    )

                    MetricCard(
                        title = "Monthly MRR",
                        value = formatMetricTotals(metrics.mrrByCurrency, metrics.displayCurrency),
                        subtitle = "Active auto-retainers",
                        icon = Icons.Default.Autorenew,
                        iconTint = OistarsAmberTertiary,
                        iconBgColor = OistarsAmberTertiary.copy(alpha = 0.15f),
                        modifier = Modifier.weight(1f)
                    )
                }
            }
        }

        // Quick Actions Row
        item {
            Card(
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                elevation = CardDefaults.cardElevation(defaultElevation = 2.dp)
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Text(
                        text = "Quick Actions",
                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold)
                    )

                    Spacer(modifier = Modifier.height(12.dp))

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Button(
                            onClick = onOpenCreateInvoice,
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 48.dp)
                                .testTag("quick_new_invoice_button"),
                            shape = RoundedCornerShape(12.dp)
                        ) {
                            Icon(imageVector = Icons.Default.Add, contentDescription = "New")
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("Invoice", fontWeight = FontWeight.Bold, fontSize = 13.sp)
                        }

                        Button(
                            onClick = onTriggerAutoBilling,
                            enabled = !isGenerating,
                            colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.secondary),
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 48.dp)
                                .testTag("quick_auto_billing_button"),
                            shape = RoundedCornerShape(12.dp)
                        ) {
                            if (isGenerating) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(18.dp),
                                    color = MaterialTheme.colorScheme.onSecondary,
                                    strokeWidth = 2.dp
                                )
                            } else {
                                Icon(imageVector = Icons.Default.FlashOn, contentDescription = "Auto")
                                Spacer(modifier = Modifier.width(4.dp))
                                Text("Auto-Run", fontWeight = FontWeight.Bold, fontSize = 13.sp)
                            }
                        }

                        if (showDebugWebhook) {
                            OutlinedButton(
                                onClick = onSimulateWebhook,
                                modifier = Modifier
                                    .weight(1f)
                                    .heightIn(min = 48.dp)
                                    .testTag("quick_webhook_sim_button"),
                                shape = RoundedCornerShape(12.dp)
                            ) {
                                Icon(imageVector = Icons.Default.Sync, contentDescription = "Simulate")
                                Spacer(modifier = Modifier.width(4.dp))
                                Text("Webhook", fontWeight = FontWeight.Bold, fontSize = 13.sp)
                            }
                        }
                    }
                }
            }
        }

        // Payout Destination Card
        item {
            val dest = payoutStatus?.destination
            val badgeText = when {
                payoutStatus?.payoutsEnabled == true -> "ACTIVE"
                payoutStatus?.detailsSubmitted == true -> "PENDING"
                payoutStatus?.configured == true -> "INCOMPLETE"
                else -> "SETUP NEEDED"
            }
            val badgeColor = when {
                payoutStatus?.payoutsEnabled == true -> OistarsGreenSuccess
                payoutStatus?.configured == true -> OistarsOrangePending
                else -> MaterialTheme.colorScheme.onSurfaceVariant
            }
            Card(
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                elevation = CardDefaults.cardElevation(defaultElevation = 2.dp)
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(16.dp),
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
                                .clip(RoundedCornerShape(12.dp))
                                .background(MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.6f)),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Default.AccountBalance,
                                contentDescription = "Payout Destination",
                                tint = MaterialTheme.colorScheme.primary
                            )
                        }
                        Spacer(modifier = Modifier.width(12.dp))
                        Column {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text(
                                    text = "Payout Destination",
                                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold)
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                                Text(
                                    text = badgeText,
                                    style = MaterialTheme.typography.labelSmall.copy(
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 10.sp
                                    ),
                                    color = badgeColor
                                )
                            }
                            Text(
                                text = if (dest != null) {
                                    val kind = if (dest.isIban) "IBAN • " else ""
                                    "$kind${dest.label}${dest.last4?.let { " •••• $it" }.orEmpty()} (${dest.currency})"
                                } else {
                                    "Link an IBAN bank account or card via Stripe"
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }

                    Spacer(modifier = Modifier.width(8.dp))

                    OutlinedButton(
                        onClick = onOpenPayoutSetup,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .testTag("open_payout_setup_button")
                    ) {
                        Text(
                            text = if (payoutStatus?.payoutsEnabled == true) "Manage" else "Setup",
                            fontWeight = FontWeight.Bold,
                            fontSize = 13.sp
                        )
                    }
                }
            }
        }

        // Real-Time Payment Stream Ticker
        item {
            Card(
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f))
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Box(
                                modifier = Modifier
                                    .size(10.dp)
                                    .clip(CircleShape)
                                    .background(OistarsGreenSuccess)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = "Recent Payment Feed",
                                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold)
                            )
                        }
                        Text(
                            text = "GATEWAY",
                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                            color = OistarsGreenSuccess
                        )
                    }

                    Spacer(modifier = Modifier.height(10.dp))

                    if (recentPayments.isEmpty()) {
                        Text(
                            text = if (showDebugWebhook) {
                                "No recent payments captured. Tap 'Webhook' above to simulate a payment in debug mode."
                            } else {
                                "No recent payments captured yet."
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f)
                        )
                    } else {
                        recentPayments.take(3).forEach { pay ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = 4.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = "${pay.clientName} (${pay.invoiceNumber})",
                                        style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.Bold)
                                    )
                                    Text(
                                        text = "${pay.paymentMethod} • ${dateFormat.format(Date(pay.timestamp))}",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f)
                                    )
                                }
                                Text(
                                    text = Money.formatSigned(pay.amountMinor, pay.currency),
                                    style = MaterialTheme.typography.bodyMedium.copy(
                                        fontWeight = FontWeight.Bold,
                                        fontFeatureSettings = "tnum"
                                    ),
                                    color = OistarsGreenSuccess
                                )
                            }
                        }
                    }
                }
            }
        }

        // Recent Invoices Header & List
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Recent Invoices",
                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold)
                )
                TextButton(
                    onClick = onViewAllInvoices,
                    modifier = Modifier.testTag("view_all_invoices_button")
                ) {
                    Text("View All")
                }
            }
        }

        items(recentInvoices.take(4), key = { it.id }) { invoice ->
            InvoiceItemRow(
                invoice = invoice,
                onClick = { onSelectInvoice(invoice) }
            )
        }
    }
}

private fun formatMetricTotals(byCurrency: Map<String, Long>, fallbackCurrency: String): String {
    if (byCurrency.isEmpty()) return Money.format(0L, fallbackCurrency)
    val sorted = byCurrency.entries.sortedByDescending { it.value }
    return sorted.joinToString("\n") { (currency, amountMinor) ->
        Money.format(amountMinor, currency)
    }
}
