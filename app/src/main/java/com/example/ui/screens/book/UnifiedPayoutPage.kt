package com.example.ui.screens.book

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.repository.StripePayoutRepository
import com.example.ui.components.PayoutNoticeCard
import com.example.ui.components.RecentPayoutsSection
import com.example.ui.theme.*
import com.example.util.PayoutStatus
import java.text.SimpleDateFormat
import java.util.*

/**
 * Easy Payouts IBAN destination page for Stripe Connect Express.
 * Features the #123B34 forest hero banner, 2-step key + IBAN setup,
 * deep-link status chip, and recent payout feed.
 */
@Composable
fun UnifiedPayoutPage(
    defaultCompanyName: String,
    defaultOwnerEmail: String,
    payoutStatus: PayoutStatus?,
    isLoading: Boolean,
    errorMessage: String?,
    successMessage: String?,
    isBackendConfigured: Boolean,
    hasSavedBackendKey: Boolean,
    supportedCountries: List<String>,
    supportedCurrencies: List<String>,
    normalizeIban: (String) -> String,
    formatIbanDisplay: (String) -> String,
    isValidIban: (String) -> Boolean,
    defaultCurrencyForIban: (String) -> String,
    allowedCurrenciesForIban: (String) -> List<String> = { supportedCurrencies },
    onRefresh: () -> Unit,
    onClearFeedback: () -> Unit,
    onOpenApiKeyDialog: () -> Unit = {},
    onStartOnboarding: (country: String, email: String?) -> Unit = { _, _ -> },
    onOpenDashboard: () -> Unit = {},
    onLinkIbanWithAdminKey: (
        adminApiKey: String,
        iban: String,
        accountHolderName: String,
        currency: String,
        accountHolderType: String,
        onSuccess: () -> Unit
    ) -> Unit,
    onLinkIbanWithSavedKey: (
        iban: String,
        accountHolderName: String,
        currency: String,
        accountHolderType: String,
        onSuccess: () -> Unit
    ) -> Unit,
    modifier: Modifier = Modifier
) {
    var adminKeyInput by remember { mutableStateOf("") }
    var showKeyText by remember { mutableStateOf(false) }
    var accountHolderName by remember(payoutStatus?.companyName, defaultCompanyName) {
        mutableStateOf(
            payoutStatus?.companyName
                ?: defaultCompanyName.ifBlank { StripePayoutRepository.DEFAULT_COMPANY_NAME }
        )
    }
    var ibanInput by remember { mutableStateOf("") }
    var selectedCurrency by remember { mutableStateOf("EUR") }
    var accountHolderType by remember { mutableStateOf("company") }

    val companyName = payoutStatus?.companyName
        ?: defaultCompanyName.ifBlank { StripePayoutRepository.DEFAULT_COMPANY_NAME }
    val ownerEmail = payoutStatus?.ownerEmail?.takeIf { it.isNotBlank() }
        ?: defaultOwnerEmail.ifBlank { StripePayoutRepository.DEFAULT_OWNER_EMAIL }
    val trimmedKey = remember(adminKeyInput) { adminKeyInput.trim() }
    val hasValidNewKey = trimmedKey.length >= StripePayoutRepository.MIN_ADMIN_KEY_LENGTH
    val isKeyReady = hasValidNewKey || (trimmedKey.isEmpty() && hasSavedBackendKey)

    val normalizedIban = remember(ibanInput) { normalizeIban(ibanInput) }
    val displayIban = remember(ibanInput) { formatIbanDisplay(ibanInput) }
    val ibanValid = remember(normalizedIban) {
        normalizedIban.isNotEmpty() && isValidIban(normalizedIban)
    }
    val allowedCurrencies = remember(normalizedIban, supportedCurrencies) {
        if (normalizedIban.length >= 2) allowedCurrenciesForIban(normalizedIban) else supportedCurrencies
    }
    val currencyMatchesIban = selectedCurrency in allowedCurrencies
    val dateFormat = remember { SimpleDateFormat("MMM dd, yyyy", Locale.getDefault()) }

    LaunchedEffect(hasSavedBackendKey, isBackendConfigured) {
        if (isBackendConfigured && hasSavedBackendKey) {
            onRefresh()
        }
    }

    val heroGradient = Brush.linearGradient(
        colors = listOf(EasyPayoutForest, EasyPayoutForestLight)
    )

    LazyColumn(
        modifier = modifier
            .fillMaxSize()
            .padding(horizontal = 16.dp)
            .testTag("book_page_payout"),
        verticalArrangement = Arrangement.spacedBy(14.dp),
        contentPadding = PaddingValues(top = 14.dp, bottom = 28.dp)
    ) {
        if (!isBackendConfigured) {
            item {
                PayoutNoticeCard(
                    title = "Backend URL Not Configured",
                    message = "Set your HTTPS backend URL and API key in the connection dialog to link your IBAN and verify payouts.",
                    icon = Icons.Default.CloudOff,
                    containerColor = MaterialTheme.colorScheme.errorContainer,
                    contentColor = MaterialTheme.colorScheme.onErrorContainer,
                    actionLabel = "Configure",
                    onAction = onOpenApiKeyDialog,
                    actionTestTag = "payout_configure_backend_button"
                )
            }
        }

        item {
            AnimatedVisibility(visible = !errorMessage.isNullOrBlank(), enter = fadeIn(), exit = fadeOut()) {
                PayoutNoticeCard(
                    title = "Action Needed",
                    message = errorMessage.orEmpty(),
                    icon = Icons.Default.ErrorOutline,
                    containerColor = MaterialTheme.colorScheme.errorContainer,
                    contentColor = MaterialTheme.colorScheme.onErrorContainer,
                    actionLabel = "Dismiss",
                    onAction = onClearFeedback
                )
            }
        }

        item {
            AnimatedVisibility(visible = !successMessage.isNullOrBlank(), enter = fadeIn(), exit = fadeOut()) {
                PayoutNoticeCard(
                    title = "Easy Payout Linked",
                    message = successMessage.orEmpty(),
                    icon = Icons.Default.CheckCircle,
                    containerColor = OistarsGreenSuccess.copy(alpha = 0.14f),
                    contentColor = OistarsGreenSuccess,
                    actionLabel = "Dismiss",
                    onAction = onClearFeedback
                )
            }
        }

        // Easy Payouts Forest Hero Card
        item {
            val statusLabel = when {
                payoutStatus?.payoutsEnabled == true -> "PAYOUTS ACTIVE"
                payoutStatus?.detailsSubmitted == true -> "VERIFICATION PENDING"
                payoutStatus?.configured == true -> "ACCOUNT CREATED"
                else -> "READY TO LINK"
            }
            val dest = payoutStatus?.destination

            Card(
                shape = RoundedCornerShape(24.dp),
                elevation = CardDefaults.cardElevation(defaultElevation = 3.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("easy_payout_hero_card")
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(heroGradient)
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
                                    .background(EasyPayoutMint.copy(alpha = 0.18f)),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = Icons.Default.AccountBalance,
                                    contentDescription = "Easy Payouts",
                                    tint = EasyPayoutMint,
                                    modifier = Modifier.size(24.dp)
                                )
                            }
                            Spacer(modifier = Modifier.width(12.dp))
                            Column {
                                Text(
                                    text = "Easy Payouts",
                                    style = MaterialTheme.typography.titleLarge.copy(
                                        fontWeight = FontWeight.ExtraBold,
                                        fontSize = 20.sp
                                    ),
                                    color = EasyPayoutOnForest
                                )
                                Text(
                                    text = "$companyName • $ownerEmail",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = EasyPayoutOnForest.copy(alpha = 0.8f)
                                )
                            }
                        }

                        Surface(
                            color = EasyPayoutMint.copy(alpha = 0.18f),
                            shape = RoundedCornerShape(999.dp)
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(7.dp)
                                        .clip(CircleShape)
                                        .background(
                                            if (payoutStatus?.payoutsEnabled == true) EasyPayoutMint
                                            else OistarsOrangePending
                                        )
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(
                                    text = statusLabel,
                                    style = MaterialTheme.typography.labelSmall.copy(
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 10.sp
                                    ),
                                    color = EasyPayoutOnForest
                                )
                            }
                        }
                    }

                    Surface(
                        color = EasyPayoutOnForest.copy(alpha = 0.1f),
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            if (dest != null) {
                                Text(
                                    text = "Linked IBAN Destination",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = EasyPayoutMint.copy(alpha = 0.85f)
                                )
                                Text(
                                    text = "${dest.label}${dest.last4?.let { " •••• $it" }.orEmpty()} (${dest.currency})",
                                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                                    color = EasyPayoutOnForest
                                )
                            } else {
                                Text(
                                    text = "Direct IBAN Payout Destination",
                                    style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                                    color = EasyPayoutOnForest
                                )
                                Text(
                                    text = "Enter your server admin key and IBAN below to create your Stripe Express account and link payouts in one step.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = EasyPayoutOnForest.copy(alpha = 0.82f)
                                )
                            }
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                imageVector = Icons.Default.Link,
                                contentDescription = "Deep link supported",
                                tint = EasyPayoutMint.copy(alpha = 0.85f),
                                modifier = Modifier.size(15.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = "easypayouts://payout",
                                style = MaterialTheme.typography.labelSmall,
                                color = EasyPayoutMint.copy(alpha = 0.85f)
                            )
                        }
                        if (isLoading) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(16.dp),
                                color = EasyPayoutMint,
                                strokeWidth = 2.dp
                            )
                        } else {
                            TextButton(
                                onClick = onRefresh,
                                enabled = isBackendConfigured && hasSavedBackendKey,
                                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp),
                                modifier = Modifier
                                    .heightIn(min = 48.dp)
                                    .testTag("book_payout_refresh_button")
                            ) {
                                Icon(
                                    Icons.Default.Refresh,
                                    contentDescription = null,
                                    tint = EasyPayoutMint,
                                    modifier = Modifier.size(16.dp)
                                )
                                Spacer(modifier = Modifier.width(4.dp))
                                Text("Refresh", color = EasyPayoutMint, fontWeight = FontWeight.SemiBold)
                            }
                        }
                    }
                }
            }
        }

        // Stripe Verification & Dashboard Card (shown once an Express account exists)
        if (payoutStatus?.configured == true && isBackendConfigured && hasSavedBackendKey) {
            item {
                val requirementsCount = payoutStatus.requirementsDue.size
                val needsVerification = !payoutStatus.payoutsEnabled || requirementsCount > 0
                val ibanCountry = normalizedIban.take(2).takeIf { it.length == 2 && it in supportedCountries }
                    ?: payoutStatus.destination?.country?.uppercase()?.takeIf { it in supportedCountries }
                    ?: "NL"
                PayoutNoticeCard(
                    title = when {
                        requirementsCount > 0 -> "Stripe needs $requirementsCount verification item(s)"
                        !payoutStatus.payoutsEnabled -> "Complete Stripe identity verification"
                        else -> "Payouts verified & active"
                    },
                    message = when {
                        needsVerification ->
                            "Finish verification on Stripe's hosted page so payouts to your IBAN are enabled."
                        else ->
                            "Manage payout schedule, tax details, or bank info anytime in your Stripe Express Dashboard."
                    },
                    icon = if (needsVerification) Icons.Default.WarningAmber else Icons.Default.VerifiedUser,
                    containerColor = if (needsVerification) {
                        OistarsOrangePending.copy(alpha = 0.14f)
                    } else {
                        OistarsGreenSuccess.copy(alpha = 0.12f)
                    },
                    contentColor = if (needsVerification) OistarsOrangePending else OistarsGreenSuccess,
                    actionLabel = if (!payoutStatus.detailsSubmitted || requirementsCount > 0) {
                        "Complete Verification"
                    } else {
                        "Open Stripe Dashboard"
                    },
                    onAction = {
                        if (!payoutStatus.detailsSubmitted || requirementsCount > 0) {
                            onStartOnboarding(ibanCountry, ownerEmail)
                        } else {
                            onOpenDashboard()
                        }
                    },
                    actionTestTag = "payout_verification_action_button"
                )
            }
        }

        // 2-Step Easy Payout Setup Card
        item {
            Card(
                shape = RoundedCornerShape(22.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                border = BorderStroke(1.dp, EasyPayoutBorder),
                elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(18.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    StepHeader(
                        stepNumber = "1",
                        title = "Server Admin API Key",
                        done = isKeyReady
                    )

                    OutlinedTextField(
                        value = adminKeyInput,
                        onValueChange = { adminKeyInput = it },
                        label = { Text("Server ADMIN_API_KEY") },
                        singleLine = true,
                        visualTransformation = if (showKeyText) {
                            VisualTransformation.None
                        } else {
                            PasswordVisualTransformation()
                        },
                        trailingIcon = {
                            IconButton(
                                onClick = { showKeyText = !showKeyText },
                                modifier = Modifier.testTag("book_payout_toggle_key")
                            ) {
                                Icon(
                                    imageVector = if (showKeyText) Icons.Default.VisibilityOff else Icons.Default.Visibility,
                                    contentDescription = "Toggle key visibility",
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                        },
                        isError = trimmedKey.isNotEmpty() && !hasValidNewKey,
                        supportingText = {
                            when {
                                trimmedKey.isEmpty() && hasSavedBackendKey -> Text(
                                    "Saved key active. Leave blank unless replacing it.",
                                    color = OistarsGreenSuccess,
                                    fontWeight = FontWeight.SemiBold
                                )
                                trimmedKey.isEmpty() -> Text("32+ character key from server/.env (never bundled in APK).")
                                hasValidNewKey -> Text(
                                    "Key length valid (${trimmedKey.length} chars)",
                                    color = OistarsGreenSuccess,
                                    fontWeight = FontWeight.SemiBold
                                )
                                else -> Text("${trimmedKey.length} / ${StripePayoutRepository.MIN_ADMIN_KEY_LENGTH} characters")
                            }
                        },
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("book_payout_admin_key_input")
                    )

                    HorizontalDivider(modifier = Modifier.padding(vertical = 2.dp))

                    StepHeader(
                        stepNumber = "2",
                        title = "IBAN Bank Destination",
                        done = ibanValid
                    )

                    OutlinedTextField(
                        value = accountHolderName,
                        onValueChange = { accountHolderName = it },
                        label = { Text("Account Holder Name") },
                        singleLine = true,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("book_payout_holder_name_input")
                    )

                    OutlinedTextField(
                        value = displayIban,
                        onValueChange = { raw ->
                            val cleaned = raw.uppercase().filter { it.isLetterOrDigit() }
                            ibanInput = cleaned.take(34)
                            if (cleaned.length >= 2) {
                                selectedCurrency = defaultCurrencyForIban(cleaned)
                            }
                        },
                        label = { Text("IBAN") },
                        placeholder = { Text("DE89 3704 0044 0532 0130 00") },
                        singleLine = true,
                        isError = normalizedIban.length >= 15 && !ibanValid,
                        trailingIcon = {
                            if (displayIban.isNotEmpty()) {
                                IconButton(onClick = { ibanInput = "" }) {
                                    Icon(Icons.Default.Clear, contentDescription = "Clear IBAN", modifier = Modifier.size(20.dp))
                                }
                            }
                        },
                        supportingText = {
                            when {
                                normalizedIban.isEmpty() -> Text("Spaces allowed — validated with MOD-97.")
                                ibanValid -> Text(
                                    "Valid IBAN • ${normalizedIban.take(2)} • $selectedCurrency",
                                    color = OistarsGreenSuccess,
                                    fontWeight = FontWeight.SemiBold
                                )
                                normalizedIban.length >= 15 -> Text("Invalid IBAN checksum (MOD-97 failed).")
                                else -> Text("${normalizedIban.length} characters entered")
                            }
                        },
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("book_payout_iban_input")
                    )

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        allowedCurrencies.forEach { curr ->
                            FilterChip(
                                selected = selectedCurrency == curr,
                                onClick = { selectedCurrency = curr },
                                label = { Text(curr, fontWeight = FontWeight.SemiBold) },
                                modifier = Modifier.heightIn(min = 48.dp)
                            )
                        }
                    }
                    if (normalizedIban.length >= 2 && allowedCurrencies.size == 1) {
                        Text(
                            text = "${normalizedIban.take(2)} IBANs settle in ${allowedCurrencies.first()}.",
                            style = MaterialTheme.typography.labelSmall,
                            color = SleekMutedText
                        )
                    }

                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        FilterChip(
                            selected = accountHolderType == "company",
                            onClick = { accountHolderType = "company" },
                            label = { Text("Company") },
                            modifier = Modifier.heightIn(min = 48.dp)
                        )
                        FilterChip(
                            selected = accountHolderType == "individual",
                            onClick = { accountHolderType = "individual" },
                            label = { Text("Individual") },
                            modifier = Modifier.heightIn(min = 48.dp)
                        )
                    }

                    Button(
                        onClick = {
                            val clearInputs = {
                                adminKeyInput = ""
                                ibanInput = ""
                            }
                            if (hasValidNewKey) {
                                onLinkIbanWithAdminKey(
                                    trimmedKey,
                                    normalizedIban,
                                    accountHolderName.trim().ifBlank { StripePayoutRepository.DEFAULT_COMPANY_NAME },
                                    selectedCurrency,
                                    accountHolderType,
                                    clearInputs
                                )
                            } else {
                                onLinkIbanWithSavedKey(
                                    normalizedIban,
                                    accountHolderName.trim().ifBlank { StripePayoutRepository.DEFAULT_COMPANY_NAME },
                                    selectedCurrency,
                                    accountHolderType,
                                    clearInputs
                                )
                            }
                        },
                        enabled = isBackendConfigured && !isLoading && isKeyReady && ibanValid && currencyMatchesIban && accountHolderName.isNotBlank(),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = EasyPayoutForest,
                            contentColor = EasyPayoutOnForest
                        ),
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 52.dp)
                            .testTag("book_payout_link_button")
                    ) {
                        if (isLoading) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(20.dp),
                                color = EasyPayoutOnForest,
                                strokeWidth = 2.dp
                            )
                        } else {
                            Icon(Icons.Default.AccountBalance, contentDescription = null, modifier = Modifier.size(20.dp))
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                if (hasValidNewKey) "Verify Key & Link Easy Payout" else "Link Easy Payout IBAN",
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                }
            }
        }

        item {
            RecentPayoutsSection(
                payouts = payoutStatus?.recentPayouts.orEmpty(),
                dateFormat = dateFormat
            )
        }

        item {
            Row(verticalAlignment = Alignment.Top, modifier = Modifier.padding(horizontal = 4.dp)) {
                Icon(
                    Icons.Default.Lock,
                    contentDescription = null,
                    tint = SleekMutedText,
                    modifier = Modifier.size(16.dp).padding(top = 2.dp)
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = "Server-only secrets and full IBAN numbers never enter the APK bundle or device backups. Only non-sensitive public runtime configuration is shipped.",
                    style = MaterialTheme.typography.bodySmall,
                    color = SleekMutedText
                )
            }
        }
    }
}

@Composable
private fun StepHeader(
    stepNumber: String,
    title: String,
    done: Boolean
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Box(
            modifier = Modifier
                .size(26.dp)
                .clip(CircleShape)
                .background(if (done) OistarsGreenSuccess else EasyPayoutForest),
            contentAlignment = Alignment.Center
        ) {
            if (done) {
                Icon(
                    imageVector = Icons.Default.Check,
                    contentDescription = "Step complete",
                    tint = EasyPayoutOnForest,
                    modifier = Modifier.size(15.dp)
                )
            } else {
                Text(
                    text = stepNumber,
                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                    color = EasyPayoutOnForest
                )
            }
        }
        Text(
            text = title,
            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
            color = MaterialTheme.colorScheme.onSurface
        )
    }
}
