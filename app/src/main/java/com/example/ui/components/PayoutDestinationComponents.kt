package com.example.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.ui.theme.*
import com.example.util.PayoutStatus
import com.example.util.RecentPayoutItem
import java.text.SimpleDateFormat
import java.util.*

@Composable
fun PayoutHeroStatusCard(
    payoutStatus: PayoutStatus?,
    companyName: String,
    isLoading: Boolean,
    modifier: Modifier = Modifier
) {
    val statusTextRes: Int
    val statusAccent: Color
    when {
        payoutStatus?.payoutsEnabled == true -> {
            statusTextRes = R.string.payout_status_active
            statusAccent = OistarsGreenSuccess
        }
        payoutStatus?.detailsSubmitted == true -> {
            statusTextRes = R.string.payout_status_pending
            statusAccent = OistarsOrangePending
        }
        payoutStatus?.configured == true -> {
            statusTextRes = R.string.payout_status_incomplete
            statusAccent = OistarsOrangePending
        }
        else -> {
            statusTextRes = R.string.payout_status_not_configured
            statusAccent = MaterialTheme.colorScheme.secondary
        }
    }

    val heroBrush = Brush.linearGradient(
        colors = listOf(
            MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.85f),
            MaterialTheme.colorScheme.surface
        )
    )

    Card(
        shape = RoundedCornerShape(22.dp),
        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
        modifier = modifier
            .fillMaxWidth()
            .testTag("payout_hero_status_card")
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .background(heroBrush)
                .padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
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
                            .size(46.dp)
                            .clip(RoundedCornerShape(14.dp))
                            .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.14f)),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Default.AccountBalance,
                            contentDescription = stringResource(R.string.payout_screen_title),
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(24.dp)
                        )
                    }
                    Spacer(modifier = Modifier.width(12.dp))
                    Column {
                        Text(
                            text = companyName,
                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.ExtraBold),
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = stringResource(R.string.payout_screen_subtitle),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.7f)
                        )
                    }
                }

                Surface(
                    color = statusAccent.copy(alpha = 0.15f),
                    shape = RoundedCornerShape(999.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(7.dp)
                                .clip(CircleShape)
                                .background(statusAccent)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = stringResource(statusTextRes),
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontWeight = FontWeight.Bold,
                                fontSize = 11.sp
                            ),
                            color = statusAccent
                        )
                    }
                }
            }

            if (isLoading && payoutStatus == null) {
                LinearProgressIndicator(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(999.dp))
                )
            }

            val dest = payoutStatus?.destination
            if (dest != null) {
                Surface(
                    color = MaterialTheme.colorScheme.surface.copy(alpha = 0.92f),
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(
                                imageVector = if (dest.type == "card") Icons.Default.CreditCard else Icons.Default.AccountBalanceWallet,
                                contentDescription = dest.label,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(22.dp)
                            )
                            Spacer(modifier = Modifier.width(10.dp))
                            Column {
                                Text(
                                    text = buildString {
                                        append(dest.label)
                                        if (!dest.last4.isNullOrBlank()) {
                                            append(" •••• ${dest.last4}")
                                        }
                                    },
                                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold)
                                )
                                val meta = buildList {
                                    add(dest.currency)
                                    dest.country?.let { add(it) }
                                    payoutStatus.payoutSchedule?.let {
                                        val delay = it.delayDays?.let { d -> " (${d}d)" }.orEmpty()
                                        add("${it.interval.replaceFirstChar { c -> c.uppercase() }}$delay")
                                    }
                                }.joinToString(" • ")
                                Text(
                                    text = meta,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = SleekMutedText
                                )
                            }
                        }

                        if (dest.isIban) {
                            Surface(
                                color = MaterialTheme.colorScheme.primary.copy(alpha = 0.14f),
                                shape = RoundedCornerShape(8.dp)
                            ) {
                                Text(
                                    text = "IBAN",
                                    style = MaterialTheme.typography.labelSmall.copy(
                                        fontWeight = FontWeight.ExtraBold,
                                        letterSpacing = 0.6.sp
                                    ),
                                    color = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                )
                            }
                        }
                    }
                }
            } else {
                Text(
                    text = payoutStatus?.note
                        ?: "Link an IBAN bank account or complete Stripe onboarding to receive invoice payouts automatically.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.78f)
                )
            }

            val metaParts = buildList {
                payoutStatus?.ownerEmail?.takeIf { it.isNotBlank() }?.let { add("Owner: $it") }
                payoutStatus?.accountId?.takeIf { it.isNotBlank() }?.let { add("ID: $it") }
            }
            if (metaParts.isNotEmpty()) {
                Text(
                    text = metaParts.joinToString(" • "),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.65f)
                )
            }
        }
    }
}

@Composable
fun PayoutNoticeCard(
    title: String,
    message: String,
    icon: ImageVector,
    containerColor: Color,
    contentColor: Color,
    actionLabel: String? = null,
    onAction: (() -> Unit)? = null,
    actionTestTag: String? = null,
    modifier: Modifier = Modifier
) {
    Card(
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = containerColor),
        modifier = modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalAlignment = Alignment.Top
        ) {
            Icon(
                imageVector = icon,
                contentDescription = title,
                tint = contentColor,
                modifier = Modifier
                    .padding(top = 2.dp)
                    .size(20.dp)
            )
            Spacer(modifier = Modifier.width(10.dp))
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                    color = contentColor
                )
                Text(
                    text = message,
                    style = MaterialTheme.typography.bodySmall,
                    color = contentColor.copy(alpha = 0.9f)
                )
                if (actionLabel != null && onAction != null) {
                    TextButton(
                        onClick = onAction,
                        contentPadding = PaddingValues(horizontal = 0.dp, vertical = 4.dp),
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .then(if (actionTestTag != null) Modifier.testTag(actionTestTag) else Modifier)
                    ) {
                        Text(
                            text = actionLabel,
                            fontWeight = FontWeight.Bold,
                            color = contentColor
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun IbanLinkSection(
    accountHolderName: String,
    onAccountHolderNameChange: (String) -> Unit,
    ibanDisplay: String,
    normalizedIban: String,
    isIbanValid: Boolean,
    onIbanChange: (String) -> Unit,
    onClearIban: () -> Unit,
    selectedCurrency: String,
    currencies: List<String>,
    onCurrencySelect: (String) -> Unit,
    accountHolderType: String,
    onHolderTypeSelect: (String) -> Unit,
    isAccountConfigured: Boolean,
    isLoading: Boolean,
    onLinkIban: () -> Unit,
    onStartOnboardingPrompt: () -> Unit
) {
    Card(
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("iban_link_section_card")
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            AnimatedVisibility(visible = !isAccountConfigured) {
                PayoutNoticeCard(
                    title = stringResource(R.string.payout_onboarding_required_title),
                    message = stringResource(R.string.payout_onboarding_required_body),
                    icon = Icons.Default.Info,
                    containerColor = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.65f),
                    contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
                    actionLabel = stringResource(R.string.payout_start_onboarding_button),
                    onAction = onStartOnboardingPrompt,
                    actionTestTag = "iban_onboarding_shortcut_button"
                )
            }

            OutlinedTextField(
                value = accountHolderName,
                onValueChange = onAccountHolderNameChange,
                label = { Text(stringResource(R.string.payout_holder_name_label)) },
                placeholder = { Text(stringResource(R.string.payout_holder_name_placeholder)) },
                singleLine = true,
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("payout_screen_holder_name_input")
            )

            OutlinedTextField(
                value = ibanDisplay,
                onValueChange = onIbanChange,
                label = { Text(stringResource(R.string.payout_iban_label)) },
                placeholder = { Text(stringResource(R.string.payout_iban_placeholder)) },
                singleLine = true,
                isError = normalizedIban.length >= 15 && !isIbanValid,
                trailingIcon = {
                    if (ibanDisplay.isNotEmpty()) {
                        IconButton(
                            onClick = onClearIban,
                            modifier = Modifier.testTag("payout_clear_iban_button")
                        ) {
                            Icon(
                                imageVector = Icons.Default.Clear,
                                contentDescription = stringResource(R.string.payout_clear_iban_description),
                                modifier = Modifier.size(20.dp)
                            )
                        }
                    } else if (isIbanValid) {
                        Icon(
                            imageVector = Icons.Default.CheckCircle,
                            contentDescription = "Valid IBAN",
                            tint = OistarsGreenSuccess,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                },
                supportingText = {
                    when {
                        normalizedIban.isEmpty() -> Text(stringResource(R.string.payout_iban_hint))
                        isIbanValid -> Text(
                            text = "Valid IBAN • ${normalizedIban.take(2)} • $selectedCurrency",
                            color = OistarsGreenSuccess,
                            fontWeight = FontWeight.SemiBold
                        )
                        normalizedIban.length >= 15 -> Text(stringResource(R.string.payout_iban_invalid))
                        else -> Text("Keep typing (${normalizedIban.length} characters)")
                    }
                },
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("payout_screen_iban_input")
            )

            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = stringResource(R.string.payout_currency_label),
                    style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold)
                )
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    currencies.forEach { curr ->
                        FilterChip(
                            selected = selectedCurrency == curr,
                            onClick = { onCurrencySelect(curr) },
                            label = { Text(curr, fontWeight = FontWeight.SemiBold) },
                            modifier = Modifier
                                .heightIn(min = 48.dp)
                                .testTag("payout_screen_currency_$curr")
                        )
                    }
                }
            }

            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = stringResource(R.string.payout_holder_type_label),
                    style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold)
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    FilterChip(
                        selected = accountHolderType == "company",
                        onClick = { onHolderTypeSelect("company") },
                        label = { Text(stringResource(R.string.payout_holder_company)) },
                        leadingIcon = if (accountHolderType == "company") {
                            { Icon(Icons.Default.Business, contentDescription = null, modifier = Modifier.size(18.dp)) }
                        } else null,
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .testTag("payout_screen_holder_company")
                    )
                    FilterChip(
                        selected = accountHolderType == "individual",
                        onClick = { onHolderTypeSelect("individual") },
                        label = { Text(stringResource(R.string.payout_holder_individual)) },
                        leadingIcon = if (accountHolderType == "individual") {
                            { Icon(Icons.Default.Person, contentDescription = null, modifier = Modifier.size(18.dp)) }
                        } else null,
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .testTag("payout_screen_holder_individual")
                    )
                }
            }

            Button(
                onClick = onLinkIban,
                enabled = !isLoading && isIbanValid && accountHolderName.isNotBlank(),
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 52.dp)
                    .testTag("payout_screen_link_iban_button")
            ) {
                if (isLoading) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(20.dp),
                        color = MaterialTheme.colorScheme.onPrimary,
                        strokeWidth = 2.dp
                    )
                } else {
                    Icon(
                        imageVector = Icons.Default.AccountBalance,
                        contentDescription = stringResource(R.string.payout_link_iban_button),
                        modifier = Modifier.size(20.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = stringResource(R.string.payout_link_iban_button),
                        fontWeight = FontWeight.Bold
                    )
                }
            }
        }
    }
}

@Composable
fun RecentPayoutsSection(
    payouts: List<RecentPayoutItem>,
    dateFormat: SimpleDateFormat
) {
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text(
            text = stringResource(R.string.payout_recent_title),
            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold)
        )

        if (payouts.isEmpty()) {
            Card(
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(
                    containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f)
                ),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(16.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(
                        modifier = Modifier
                            .size(40.dp)
                            .clip(CircleShape)
                            .background(MaterialTheme.colorScheme.surface),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Default.ReceiptLong,
                            contentDescription = null,
                            tint = SleekMutedText,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                    Spacer(modifier = Modifier.width(12.dp))
                    Text(
                        text = stringResource(R.string.payout_recent_empty),
                        style = MaterialTheme.typography.bodySmall,
                        color = SleekMutedText
                    )
                }
            }
        } else {
            payouts.forEach { item ->
                val payoutColor = when (item.status.lowercase()) {
                    "paid" -> OistarsGreenSuccess
                    "failed", "canceled" -> OistarsRedOverdue
                    else -> OistarsOrangePending
                }
                Card(
                    shape = RoundedCornerShape(14.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(14.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column {
                            Text(
                                text = "${item.currency} ${String.format(Locale.US, "%.2f", item.amount)}",
                                style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Bold)
                            )
                            Text(
                                text = item.arrivalDate?.let { "Est. ${dateFormat.format(Date(it))}" } ?: item.id,
                                style = MaterialTheme.typography.labelSmall,
                                color = SleekMutedText
                            )
                        }
                        Surface(
                            color = payoutColor.copy(alpha = 0.14f),
                            shape = RoundedCornerShape(999.dp)
                        ) {
                            Text(
                                text = item.status.uppercase(),
                                style = MaterialTheme.typography.labelSmall.copy(
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 11.sp
                                ),
                                color = payoutColor,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                            )
                        }
                    }
                }
            }
        }
    }
}
