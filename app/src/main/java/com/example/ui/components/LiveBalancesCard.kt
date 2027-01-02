package com.example.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AccountBalance
import androidx.compose.material.icons.filled.CreditCard
import androidx.compose.material.icons.filled.Key
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.ui.theme.OistarsGreenSuccess
import com.example.ui.theme.OistarsOrangePending
import com.example.util.BalancesSnapshot
import com.example.util.CurrencyBalance
import com.example.util.IngAccountBalance
import com.example.util.Money
import com.example.util.StripeAccountBalance
import java.text.SimpleDateFormat
import java.util.Locale
import java.util.TimeZone

/**
 * Dedicated Dashboard card displaying live read-only balances from `GET /api/balances`
 * (Stripe platform + payout accounts, and ING bank accounts via Ponto).
 */
@Composable
fun LiveBalancesCard(
    snapshot: BalancesSnapshot?,
    isLoading: Boolean,
    errorMessage: String?,
    isBackendConfigured: Boolean,
    hasBackendKey: Boolean,
    onRefresh: () -> Unit,
    onConfigureKey: () -> Unit,
    onOpenPontoBanking: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    Card(
        modifier = modifier
            .fillMaxWidth()
            .testTag("live_balances_card"),
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // Header row with refresh button (48.dp touch target)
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
                            .size(38.dp)
                            .clip(RoundedCornerShape(10.dp))
                            .background(MaterialTheme.colorScheme.primaryContainer),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Default.AccountBalance,
                            contentDescription = "Live Balances",
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                    Spacer(modifier = Modifier.width(10.dp))
                    Column {
                        Text(
                            text = "Live Balances",
                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        val subtitle = when {
                            isLoading -> "Refreshing Stripe & ING…"
                            snapshot != null && snapshot.fetchedAt.isNotBlank() ->
                                "Updated ${formatIsoTime(snapshot.fetchedAt)}"
                            !isBackendConfigured -> "Backend URL not configured"
                            !hasBackendKey -> "Admin API key required"
                            else -> "Stripe & ING via Ponto"
                        }
                        Text(
                            text = subtitle,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }

                IconButton(
                    onClick = if (!hasBackendKey && isBackendConfigured) onConfigureKey else onRefresh,
                    enabled = !isLoading && isBackendConfigured,
                    modifier = Modifier.testTag("refresh_balances_button")
                ) {
                    if (isLoading) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(20.dp),
                            strokeWidth = 2.dp
                        )
                    } else {
                        Icon(
                            imageVector = if (!hasBackendKey && isBackendConfigured) Icons.Default.Key else Icons.Default.Refresh,
                            contentDescription = if (!hasBackendKey && isBackendConfigured) "Enter backend API key" else "Refresh live balances",
                            tint = MaterialTheme.colorScheme.primary
                        )
                    }
                }
            }

            if (isLoading && snapshot != null) {
                LinearProgressIndicator(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(4.dp))
                )
            }

            when {
                !isBackendConfigured -> {
                    Text(
                        text = "Configure CHECKOUT_BACKEND_URL in the Secrets panel to load live Stripe and ING balances.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }

                !hasBackendKey -> {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f))
                            .padding(12.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "Enter your ADMIN_API_KEY to fetch live balances.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.weight(1f)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        FilledTonalButton(
                            onClick = onConfigureKey,
                            modifier = Modifier
                                .heightIn(min = 48.dp)
                                .testTag("balances_enter_key_button")
                        ) {
                            Text("Enter Key", fontWeight = FontWeight.Bold)
                        }
                    }
                }

                snapshot == null && errorMessage != null -> {
                    SourceErrorBanner(message = errorMessage)
                }

                snapshot != null -> {
                    if (errorMessage != null) {
                        SourceErrorBanner(message = errorMessage)
                    }

                    // Stripe Section
                    BalanceSourceSection(
                        title = "Stripe",
                        ok = snapshot.stripe.ok,
                        icon = Icons.Default.CreditCard,
                        content = {
                            if (snapshot.stripe.accounts.isEmpty()) {
                                Text(
                                    text = "No Stripe accounts returned.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            } else {
                                snapshot.stripe.accounts.forEach { acc ->
                                    StripeAccountRow(acc)
                                }
                            }
                        }
                    )

                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f))

                    // ING (Ponto) Section
                    BalanceSourceSection(
                        title = "ING (Ponto)",
                        ok = snapshot.ing.ok,
                        icon = Icons.Default.AccountBalance,
                        content = {
                            if (snapshot.ing.accounts.isEmpty()) {
                                Text(
                                    text = "No ING accounts linked in Ponto.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            } else {
                                snapshot.ing.accounts.forEach { acc ->
                                    IngAccountRow(acc)
                                }
                            }
                        }
                    )
                }

                else -> {
                    Text(
                        text = "Tap refresh to load live Stripe and ING balances.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            if (isBackendConfigured && hasBackendKey) {
                FilledTonalButton(
                    onClick = onOpenPontoBanking,
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .testTag("open_ponto_banking_button"),
                    shape = RoundedCornerShape(12.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.AccountBalance,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("Open Ponto Bank Feed & Sync", fontWeight = FontWeight.Bold)
                }
            }
        }
    }
}

@Composable
private fun BalanceSourceSection(
    title: String,
    ok: Boolean,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    content: @Composable ColumnScope.() -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    imageVector = icon,
                    contentDescription = title,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(16.dp)
                )
                Spacer(modifier = Modifier.width(6.dp))
                Text(
                    text = title,
                    style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                    color = MaterialTheme.colorScheme.onSurface
                )
            }

            Surface(
                color = (if (ok) OistarsGreenSuccess else OistarsOrangePending).copy(alpha = 0.14f),
                shape = RoundedCornerShape(6.dp)
            ) {
                Text(
                    text = if (ok) "OK" else "UNAVAILABLE",
                    style = MaterialTheme.typography.labelSmall.copy(
                        fontWeight = FontWeight.Bold,
                        fontSize = 10.sp
                    ),
                    color = if (ok) OistarsGreenSuccess else OistarsOrangePending,
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                )
            }
        }

        if (ok) {
            content()
        } else {
            Text(
                text = "Balance unavailable — could not sync $title right now.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
private fun StripeAccountRow(account: StripeAccountBalance) {
    val label = if (account.account == "payout") "Payout Account" else "Platform Account"
    val modeLabel = if (account.livemode) "LIVE" else "TEST"
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(10.dp))
            .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f))
            .padding(10.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.SemiBold),
                color = MaterialTheme.colorScheme.onSurface
            )
            Text(
                text = modeLabel,
                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold, fontSize = 10.sp),
                color = if (account.livemode) OistarsGreenSuccess else OistarsOrangePending
            )
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                text = "Available",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Text(
                text = formatCurrencyBalanceList(account.available),
                style = MaterialTheme.typography.bodyMedium.copy(
                    fontWeight = FontWeight.Bold,
                    fontFeatureSettings = "tnum"
                ),
                color = MaterialTheme.colorScheme.onSurface
            )
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                text = "Pending",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Text(
                text = formatCurrencyBalanceList(account.pending),
                style = MaterialTheme.typography.bodySmall.copy(
                    fontWeight = FontWeight.Medium,
                    fontFeatureSettings = "tnum"
                ),
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
private fun IngAccountRow(account: IngAccountBalance) {
    val label = buildString {
        append(account.name ?: "ING Account")
        if (account.ibanLast4.isNotBlank()) append(" •••• ${account.ibanLast4}")
    }
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(10.dp))
            .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f))
            .padding(10.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.SemiBold),
            color = MaterialTheme.colorScheme.onSurface,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                text = "Available",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Text(
                text = account.availableMinor?.let { Money.format(it, account.currency) } ?: "—",
                style = MaterialTheme.typography.bodyMedium.copy(
                    fontWeight = FontWeight.Bold,
                    fontFeatureSettings = "tnum"
                ),
                color = MaterialTheme.colorScheme.onSurface
            )
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                text = "Current",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Text(
                text = account.currentMinor?.let { Money.format(it, account.currency) } ?: "—",
                style = MaterialTheme.typography.bodySmall.copy(
                    fontWeight = FontWeight.Medium,
                    fontFeatureSettings = "tnum"
                ),
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
private fun SourceErrorBanner(message: String) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(10.dp))
            .background(MaterialTheme.colorScheme.errorContainer)
            .padding(10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(
            imageVector = Icons.Default.Warning,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onErrorContainer,
            modifier = Modifier.size(16.dp)
        )
        Spacer(modifier = Modifier.width(8.dp))
        Text(
            text = message,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onErrorContainer
        )
    }
}

private fun formatCurrencyBalanceList(balances: List<CurrencyBalance>): String {
    if (balances.isEmpty()) return "—"
    return balances.joinToString("  •  ") { Money.format(it.amountMinor, it.currency) }
}

private fun formatIsoTime(iso: String): String {
    return runCatching {
        val parser = SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss", Locale.US).apply {
            timeZone = TimeZone.getTimeZone("UTC")
        }
        val date = parser.parse(iso.take(19)) ?: return iso
        SimpleDateFormat("HH:mm", Locale.getDefault()).format(date)
    }.getOrDefault(iso)
}
