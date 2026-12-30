package com.example.ui.components

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.ui.theme.OistarsGreenSuccess
import com.example.ui.theme.OistarsOrangePending
import com.example.ui.theme.OistarsRedOverdue
import com.example.ui.theme.SleekMutedText
import com.example.util.PayoutStatus
import com.example.util.StripePayoutClient
import java.text.SimpleDateFormat
import java.util.*

private val PAYOUT_COUNTRIES = listOf("DE", "FR", "NL", "IE", "ES", "IT", "BE", "AT", "GB", "CH", "US", "CA", "AU")
private val IBAN_CURRENCIES = listOf("EUR", "GBP", "CHF", "SEK", "NOK", "DKK", "PLN")
private const val DEFAULT_OWNER_EMAIL = "joeyaleskantelt1@gmail.com"
private const val DEFAULT_COMPANY_NAME = "OISTARS"

@Composable
fun PayoutDestinationDialog(
    payoutStatus: PayoutStatus?,
    isLoading: Boolean,
    errorMessage: String?,
    onDismiss: () -> Unit,
    onRefresh: () -> Unit,
    onStartOnboarding: (country: String, email: String?) -> Unit,
    onOpenDashboard: () -> Unit,
    onLinkIban: (
        iban: String,
        accountHolderName: String,
        currency: String,
        accountHolderType: String,
        onSuccess: () -> Unit
    ) -> Unit = { _, _, _, _, _ -> }
) {
    var selectedCountry by remember { mutableStateOf("DE") }
    var useIbanForm by remember { mutableStateOf(true) }
    var contactEmail by remember(payoutStatus?.ownerEmail) {
        mutableStateOf(payoutStatus?.ownerEmail ?: DEFAULT_OWNER_EMAIL)
    }
    var accountHolderName by remember(payoutStatus?.companyName) {
        mutableStateOf(payoutStatus?.companyName ?: DEFAULT_COMPANY_NAME)
    }
    var ibanInput by remember { mutableStateOf("") }
    var selectedCurrency by remember { mutableStateOf("EUR") }
    var accountHolderType by remember { mutableStateOf("company") }

    val companyName = payoutStatus?.companyName ?: DEFAULT_COMPANY_NAME
    val normalizedIban = remember(ibanInput) { StripePayoutClient.normalizeIban(ibanInput) }
    val isIbanValid = remember(normalizedIban) {
        normalizedIban.isNotEmpty() && StripePayoutClient.isValidIban(normalizedIban)
    }
    val dateFormat = remember { SimpleDateFormat("MMM dd, yyyy", Locale.getDefault()) }

    LaunchedEffect(Unit) {
        onRefresh()
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            modifier = Modifier
                .fillMaxWidth(0.92f)
                .fillMaxHeight(0.84f)
                .testTag("payout_destination_dialog"),
            shape = RoundedCornerShape(24.dp),
            color = MaterialTheme.colorScheme.surface,
            tonalElevation = 6.dp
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
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(
                            imageVector = Icons.Default.AccountBalance,
                            contentDescription = "Payout Destination",
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(28.dp)
                        )
                        Spacer(modifier = Modifier.width(10.dp))
                        Column {
                            Text(
                                text = "Payout Destination",
                                style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold)
                            )
                            Text(
                                text = "$companyName • Stripe Connect Express",
                                style = MaterialTheme.typography.bodySmall,
                                color = SleekMutedText
                            )
                        }
                    }

                    IconButton(
                        onClick = onDismiss,
                        modifier = Modifier.testTag("close_payout_dialog_button")
                    ) {
                        Icon(imageVector = Icons.Default.Close, contentDescription = "Close")
                    }
                }

                HorizontalDivider(modifier = Modifier.padding(vertical = 12.dp))

                LazyColumn(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    // Error / Configuration banner
                    if (!errorMessage.isNullOrBlank()) {
                        item {
                            Card(
                                colors = CardDefaults.cardColors(
                                    containerColor = MaterialTheme.colorScheme.errorContainer
                                ),
                                shape = RoundedCornerShape(14.dp)
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(14.dp),
                                    verticalAlignment = Alignment.Top
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.Info,
                                        contentDescription = "Status notice",
                                        tint = MaterialTheme.colorScheme.onErrorContainer,
                                        modifier = Modifier.size(20.dp)
                                    )
                                    Spacer(modifier = Modifier.width(10.dp))
                                    Text(
                                        text = errorMessage,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onErrorContainer
                                    )
                                }
                            }
                        }
                    }

                    // Current status summary
                    item {
                        val statusTitle: String
                        val statusColor = when {
                            payoutStatus?.payoutsEnabled == true -> {
                                statusTitle = "Payouts Active"
                                OistarsGreenSuccess
                            }
                            payoutStatus?.detailsSubmitted == true -> {
                                statusTitle = "Verification Pending"
                                OistarsOrangePending
                            }
                            payoutStatus?.configured == true -> {
                                statusTitle = "Onboarding Incomplete"
                                OistarsOrangePending
                            }
                            else -> {
                                statusTitle = "Not Configured"
                                SleekMutedText
                            }
                        }

                        Card(
                            shape = RoundedCornerShape(16.dp),
                            colors = CardDefaults.cardColors(
                                containerColor = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.35f)
                            )
                        ) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(16.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = "Status",
                                        style = MaterialTheme.typography.labelMedium,
                                        color = SleekMutedText
                                    )
                                    Surface(
                                        color = statusColor.copy(alpha = 0.14f),
                                        shape = RoundedCornerShape(999.dp)
                                    ) {
                                        Text(
                                            text = statusTitle,
                                            style = MaterialTheme.typography.labelMedium.copy(
                                                fontWeight = FontWeight.Bold
                                            ),
                                            color = statusColor,
                                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                                        )
                                    }
                                }

                                val destination = payoutStatus?.destination
                                if (destination != null) {
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Icon(
                                            imageVector = if (destination.type == "card") {
                                                Icons.Default.CreditCard
                                            } else {
                                                Icons.Default.AccountBalance
                                            },
                                            contentDescription = "Linked destination",
                                            tint = MaterialTheme.colorScheme.primary,
                                            modifier = Modifier.size(20.dp)
                                        )
                                        Spacer(modifier = Modifier.width(8.dp))
                                        Column {
                                            Row(verticalAlignment = Alignment.CenterVertically) {
                                                Text(
                                                    text = buildString {
                                                        append(destination.label)
                                                        if (!destination.last4.isNullOrBlank()) {
                                                            append(" •••• ${destination.last4}")
                                                        }
                                                        append(" (${destination.currency})")
                                                    },
                                                    style = MaterialTheme.typography.titleMedium.copy(
                                                        fontWeight = FontWeight.Bold
                                                    )
                                                )
                                                if (destination.isIban) {
                                                    Spacer(modifier = Modifier.width(6.dp))
                                                    Surface(
                                                        color = MaterialTheme.colorScheme.primary.copy(alpha = 0.14f),
                                                        shape = RoundedCornerShape(6.dp)
                                                    ) {
                                                        Text(
                                                            text = "IBAN",
                                                            style = MaterialTheme.typography.labelSmall.copy(
                                                                fontWeight = FontWeight.Bold,
                                                                fontSize = 10.sp
                                                            ),
                                                            color = MaterialTheme.colorScheme.primary,
                                                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                                        )
                                                    }
                                                }
                                            }
                                            if (!destination.country.isNullOrBlank()) {
                                                Text(
                                                    text = "Country: ${destination.country}",
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = SleekMutedText
                                                )
                                            }
                                        }
                                    }
                                } else {
                                    Text(
                                        text = payoutStatus?.note
                                            ?: "Connect a bank account or debit card securely through Stripe to receive payouts.",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.78f)
                                    )
                                }

                                payoutStatus?.payoutSchedule?.let { schedule ->
                                    val delayText = schedule.delayDays?.let { " • ${it}d rolling" }.orEmpty()
                                    Text(
                                        text = "Schedule: ${schedule.interval.replaceFirstChar { it.uppercase() }}$delayText",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = SleekMutedText
                                    )
                                }

                                Text(
                                    text = "Owner: ${payoutStatus?.ownerEmail ?: DEFAULT_OWNER_EMAIL}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.78f)
                                )

                                if (payoutStatus?.accountId != null) {
                                    Text(
                                        text = "Account ID: ${payoutStatus.accountId}",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = SleekMutedText
                                    )
                                }
                            }
                        }
                    }

                    // Payout method selector: IBAN Bank vs Stripe Hosted Onboarding
                    item {
                        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            Text(
                                text = "Payout Method",
                                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold)
                            )
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                FilterChip(
                                    selected = useIbanForm,
                                    onClick = { useIbanForm = true },
                                    label = { Text("IBAN Bank", fontWeight = FontWeight.SemiBold) },
                                    leadingIcon = if (useIbanForm) {
                                        { Icon(Icons.Default.AccountBalance, contentDescription = null, modifier = Modifier.size(16.dp)) }
                                    } else null,
                                    modifier = Modifier.testTag("payout_method_iban_chip")
                                )
                                FilterChip(
                                    selected = !useIbanForm,
                                    onClick = { useIbanForm = false },
                                    label = { Text("Stripe Hosted", fontWeight = FontWeight.SemiBold) },
                                    modifier = Modifier.testTag("payout_method_hosted_chip")
                                )
                            }
                        }
                    }

                    // IBAN entry form
                    if (useIbanForm) {
                        item {
                            Card(
                                shape = RoundedCornerShape(16.dp),
                                colors = CardDefaults.cardColors(
                                    containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f)
                                )
                            ) {
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(14.dp),
                                    verticalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    OutlinedTextField(
                                        value = accountHolderName,
                                        onValueChange = { accountHolderName = it },
                                        label = { Text("Account Holder Name") },
                                        singleLine = true,
                                        shape = RoundedCornerShape(12.dp),
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .testTag("iban_holder_name_input")
                                    )

                                    OutlinedTextField(
                                        value = ibanInput,
                                        onValueChange = { raw ->
                                            val cleaned = raw.uppercase().filter { it.isLetterOrDigit() || it == ' ' }
                                            ibanInput = cleaned
                                            val compact = StripePayoutClient.normalizeIban(cleaned)
                                            if (compact.length >= 2) {
                                                selectedCurrency = StripePayoutClient.defaultCurrencyForIban(compact)
                                                val prefix = compact.take(2)
                                                if (prefix in PAYOUT_COUNTRIES) {
                                                    selectedCountry = prefix
                                                }
                                            }
                                        },
                                        label = { Text("IBAN") },
                                        placeholder = { Text("DE89 3704 0044 0532 0130 00") },
                                        singleLine = true,
                                        isError = normalizedIban.length >= 15 && !isIbanValid,
                                        supportingText = {
                                            when {
                                                normalizedIban.isEmpty() -> Text("Enter your bank IBAN (spaces allowed)")
                                                isIbanValid -> Text(
                                                    "Valid IBAN • ${normalizedIban.take(2)} • $selectedCurrency",
                                                    color = OistarsGreenSuccess,
                                                    fontWeight = FontWeight.SemiBold
                                                )
                                                normalizedIban.length >= 15 -> Text("Invalid IBAN checksum (MOD-97 check failed)")
                                                else -> Text("Keep typing (${normalizedIban.length} chars)")
                                            }
                                        },
                                        shape = RoundedCornerShape(12.dp),
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .testTag("iban_number_input")
                                    )

                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .horizontalScroll(rememberScrollState()),
                                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        IBAN_CURRENCIES.forEach { curr ->
                                            FilterChip(
                                                selected = selectedCurrency == curr,
                                                onClick = { selectedCurrency = curr },
                                                label = { Text(curr, fontWeight = FontWeight.SemiBold) },
                                                modifier = Modifier.testTag("iban_currency_$curr")
                                            )
                                        }
                                    }

                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        FilterChip(
                                            selected = accountHolderType == "company",
                                            onClick = { accountHolderType = "company" },
                                            label = { Text("Company") },
                                            modifier = Modifier.testTag("iban_holder_company_chip")
                                        )
                                        FilterChip(
                                            selected = accountHolderType == "individual",
                                            onClick = { accountHolderType = "individual" },
                                            label = { Text("Individual") },
                                            modifier = Modifier.testTag("iban_holder_individual_chip")
                                        )
                                    }

                                    Button(
                                        onClick = {
                                            onLinkIban(
                                                normalizedIban,
                                                accountHolderName.trim().ifBlank { DEFAULT_COMPANY_NAME },
                                                selectedCurrency,
                                                accountHolderType
                                            ) {
                                                // Clear full IBAN from memory immediately after successful submission.
                                                ibanInput = ""
                                            }
                                        },
                                        enabled = !isLoading && isIbanValid && accountHolderName.isNotBlank(),
                                        shape = RoundedCornerShape(12.dp),
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .height(50.dp)
                                            .testTag("link_iban_button")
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
                                                contentDescription = "Link IBAN"
                                            )
                                            Spacer(modifier = Modifier.width(8.dp))
                                            Text("Link IBAN Destination", fontWeight = FontWeight.Bold)
                                        }
                                    }
                                }
                            }
                        }
                    }

                    // Initial country & email inputs when no connected account exists yet
                    if (payoutStatus?.configured != true) {
                        item {
                            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                Text(
                                    text = "Business Country",
                                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold)
                                )
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .horizontalScroll(rememberScrollState()),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    PAYOUT_COUNTRIES.forEach { code ->
                                        FilterChip(
                                            selected = selectedCountry == code,
                                            onClick = { selectedCountry = code },
                                            label = { Text(code, fontWeight = FontWeight.SemiBold) },
                                            modifier = Modifier.testTag("payout_country_$code")
                                        )
                                    }
                                }

                                OutlinedTextField(
                                    value = contactEmail,
                                    onValueChange = { contactEmail = it },
                                    label = { Text("Account Email (optional)") },
                                    placeholder = { Text("billing@yourbusiness.com") },
                                    singleLine = true,
                                    shape = RoundedCornerShape(12.dp),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .testTag("payout_email_input")
                                )
                            }
                        }
                    }

                    // Pending verification requirements
                    if (!payoutStatus?.requirementsDue.isNullOrEmpty()) {
                        item {
                            Card(
                                shape = RoundedCornerShape(14.dp),
                                colors = CardDefaults.cardColors(
                                    containerColor = OistarsOrangePending.copy(alpha = 0.08f)
                                )
                            ) {
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(14.dp),
                                    verticalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    Text(
                                        text = "Stripe still needs ${payoutStatus?.requirementsDue?.size ?: 0} item(s)",
                                        style = MaterialTheme.typography.titleSmall.copy(
                                            fontWeight = FontWeight.Bold,
                                            color = OistarsOrangePending
                                        )
                                    )
                                    Text(
                                        text = "Tap Setup / Resume Payout Destination to complete verification on Stripe.",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.78f)
                                    )
                                }
                            }
                        }
                    }

                    // Recent payouts list
                    if (!payoutStatus?.recentPayouts.isNullOrEmpty()) {
                        item {
                            Text(
                                text = "Recent Payouts",
                                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold)
                            )
                        }
                        items(payoutStatus?.recentPayouts.orEmpty()) { item ->
                            Card(
                                shape = RoundedCornerShape(12.dp),
                                colors = CardDefaults.cardColors(
                                    containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f)
                                )
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(12.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column {
                                        Text(
                                            text = "${item.currency} ${String.format(Locale.US, "%.2f", item.amount)}",
                                            style = MaterialTheme.typography.bodyMedium.copy(
                                                fontWeight = FontWeight.Bold
                                            )
                                        )
                                        val arrival = item.arrivalDate?.let {
                                            "Est. ${dateFormat.format(Date(it))}"
                                        } ?: item.id
                                        Text(
                                            text = arrival,
                                            style = MaterialTheme.typography.labelSmall,
                                            color = SleekMutedText
                                        )
                                    }
                                    val payoutColor = when (item.status.lowercase()) {
                                        "paid" -> OistarsGreenSuccess
                                        "failed", "canceled" -> OistarsRedOverdue
                                        else -> OistarsOrangePending
                                    }
                                    Text(
                                        text = item.status.uppercase(),
                                        style = MaterialTheme.typography.labelSmall.copy(
                                            fontWeight = FontWeight.Bold,
                                            fontSize = 11.sp
                                        ),
                                        color = payoutColor
                                    )
                                }
                            }
                        }
                    }

                    // Security notice
                    item {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.padding(top = 4.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.Lock,
                                contentDescription = "Secured by Stripe",
                                tint = SleekMutedText,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = "Full IBAN numbers are forwarded straight to Stripe via your backend and are never saved in this app or device storage.",
                                style = MaterialTheme.typography.bodySmall,
                                color = SleekMutedText
                            )
                        }
                    }
                }

                Spacer(modifier = Modifier.height(12.dp))

                // Action buttons
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(
                        onClick = {
                            onStartOnboarding(
                                selectedCountry,
                                contactEmail.trim().takeIf { it.isNotEmpty() }
                            )
                        },
                        enabled = !isLoading,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(50.dp)
                            .testTag("setup_payout_destination_button")
                    ) {
                        if (isLoading) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(20.dp),
                                color = MaterialTheme.colorScheme.onPrimary,
                                strokeWidth = 2.dp
                            )
                        } else {
                            Icon(
                                imageVector = Icons.Default.OpenInBrowser,
                                contentDescription = "Open Stripe Onboarding"
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = when {
                                    payoutStatus?.payoutsEnabled == true -> "Update Payout Details"
                                    payoutStatus?.configured == true -> "Resume Payout Setup"
                                    else -> "Setup Payout Destination"
                                },
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        if (payoutStatus?.detailsSubmitted == true) {
                            OutlinedButton(
                                onClick = onOpenDashboard,
                                enabled = !isLoading,
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier
                                    .weight(1f)
                                    .height(48.dp)
                                    .testTag("manage_payout_stripe_button")
                            ) {
                                Text("Manage in Stripe", fontWeight = FontWeight.SemiBold)
                            }
                        }

                        OutlinedButton(
                            onClick = onRefresh,
                            enabled = !isLoading,
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                                .testTag("refresh_payout_status_button")
                        ) {
                            Icon(
                                imageVector = Icons.Default.Refresh,
                                contentDescription = "Refresh status",
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Refresh", fontWeight = FontWeight.SemiBold)
                        }
                    }
                }
            }
        }
    }
}
