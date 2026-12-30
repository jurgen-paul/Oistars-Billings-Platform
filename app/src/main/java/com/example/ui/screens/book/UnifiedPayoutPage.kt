package com.example.ui.screens.book

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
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
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import com.example.data.repository.StripePayoutRepository
import com.example.ui.components.PayoutHeroStatusCard
import com.example.ui.components.PayoutNoticeCard
import com.example.ui.components.RecentPayoutsSection
import com.example.ui.theme.OistarsGreenSuccess
import com.example.ui.theme.OistarsOrangePending
import com.example.ui.theme.SleekMutedText
import com.example.util.PayoutStatus
import java.text.SimpleDateFormat
import java.util.*

/**
 * Book Chapter 1: Unified Payout Destination page combining Stripe Connect Express status,
 * optional inline ADMIN_API_KEY entry, direct IBAN linking, and Stripe-hosted onboarding.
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
    onRefresh: () -> Unit,
    onClearFeedback: () -> Unit,
    onStartOnboarding: (country: String, email: String?) -> Unit,
    onOpenDashboard: () -> Unit,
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
    var selectedMode by remember { mutableIntStateOf(0) } // 0 = IBAN + Key, 1 = Stripe Hosted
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
    var selectedCountry by remember { mutableStateOf("DE") }
    var contactEmail by remember(payoutStatus?.ownerEmail, defaultOwnerEmail) {
        mutableStateOf(payoutStatus?.ownerEmail ?: defaultOwnerEmail)
    }

    val companyName = payoutStatus?.companyName
        ?: defaultCompanyName.ifBlank { StripePayoutRepository.DEFAULT_COMPANY_NAME }
    val trimmedKey = remember(adminKeyInput) { adminKeyInput.trim() }
    val hasValidNewKey = trimmedKey.length >= StripePayoutRepository.MIN_ADMIN_KEY_LENGTH
    val isKeyReady = hasValidNewKey || (trimmedKey.isEmpty() && hasSavedBackendKey)

    val normalizedIban = remember(ibanInput) { normalizeIban(ibanInput) }
    val displayIban = remember(ibanInput) { formatIbanDisplay(ibanInput) }
    val ibanValid = remember(normalizedIban) {
        normalizedIban.isNotEmpty() && isValidIban(normalizedIban)
    }
    val dateFormat = remember { SimpleDateFormat("MMM dd, yyyy", Locale.getDefault()) }

    LaunchedEffect(hasSavedBackendKey, isBackendConfigured) {
        if (isBackendConfigured && hasSavedBackendKey) {
            onRefresh()
        }
    }

    LazyColumn(
        modifier = modifier
            .fillMaxSize()
            .padding(horizontal = 16.dp)
            .testTag("book_page_payout"),
        verticalArrangement = Arrangement.spacedBy(14.dp),
        contentPadding = PaddingValues(top = 12.dp, bottom = 24.dp)
    ) {
        if (!isBackendConfigured) {
            item {
                PayoutNoticeCard(
                    title = "Backend URL Not Configured",
                    message = "Set CHECKOUT_BACKEND_URL in the Secrets panel to connect your Node.js Stripe server.",
                    icon = Icons.Default.CloudOff,
                    containerColor = MaterialTheme.colorScheme.errorContainer,
                    contentColor = MaterialTheme.colorScheme.onErrorContainer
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
                    title = "Payout Updated",
                    message = successMessage.orEmpty(),
                    icon = Icons.Default.CheckCircle,
                    containerColor = OistarsGreenSuccess.copy(alpha = 0.14f),
                    contentColor = OistarsGreenSuccess,
                    actionLabel = "Dismiss",
                    onAction = onClearFeedback
                )
            }
        }

        item {
            PayoutHeroStatusCard(
                payoutStatus = payoutStatus,
                companyName = companyName,
                isLoading = isLoading
            )
        }

        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Setup Method",
                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold)
                )
                TextButton(
                    onClick = onRefresh,
                    enabled = !isLoading && isBackendConfigured && hasSavedBackendKey,
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .testTag("book_payout_refresh_button")
                ) {
                    Icon(Icons.Default.Refresh, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Refresh")
                }
            }
            SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                SegmentedButton(
                    selected = selectedMode == 0,
                    onClick = { selectedMode = 0 },
                    shape = SegmentedButtonDefaults.itemShape(index = 0, count = 2),
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .testTag("book_payout_tab_iban")
                ) {
                    Text("IBAN + Key", fontWeight = FontWeight.SemiBold)
                }
                SegmentedButton(
                    selected = selectedMode == 1,
                    onClick = { selectedMode = 1 },
                    shape = SegmentedButtonDefaults.itemShape(index = 1, count = 2),
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .testTag("book_payout_tab_hosted")
                ) {
                    Text("Stripe Hosted", fontWeight = FontWeight.SemiBold)
                }
            }
        }

        item {
            if (selectedMode == 0) {
                Card(
                    shape = RoundedCornerShape(20.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(18.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        if (payoutStatus?.configured != true) {
                            PayoutNoticeCard(
                                title = "Express Account Needed First",
                                message = "Start Stripe Hosted onboarding once so Stripe creates your account ID, then link your IBAN here.",
                                icon = Icons.Default.Info,
                                containerColor = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.65f),
                                contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
                                actionLabel = "Open Hosted Setup",
                                onAction = { selectedMode = 1 }
                            )
                        }

                        // Admin API Key input right inside the unified page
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
                                        color = OistarsGreenSuccess
                                    )
                                    trimmedKey.isEmpty() -> Text("32+ character key from server/.env (not saved in APK).")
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
                                    val prefix = cleaned.take(2)
                                    if (prefix in supportedCountries) selectedCountry = prefix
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
                            supportedCurrencies.forEach { curr ->
                                FilterChip(
                                    selected = selectedCurrency == curr,
                                    onClick = { selectedCurrency = curr },
                                    label = { Text(curr, fontWeight = FontWeight.SemiBold) },
                                    modifier = Modifier.heightIn(min = 48.dp)
                                )
                            }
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
                            enabled = isBackendConfigured && !isLoading && isKeyReady && ibanValid && accountHolderName.isNotBlank(),
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 52.dp)
                                .testTag("book_payout_link_button")
                        ) {
                            if (isLoading) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(20.dp),
                                    color = MaterialTheme.colorScheme.onPrimary,
                                    strokeWidth = 2.dp
                                )
                            } else {
                                Icon(Icons.Default.AccountBalance, contentDescription = null, modifier = Modifier.size(20.dp))
                                Spacer(modifier = Modifier.width(8.dp))
                                Text(
                                    if (hasValidNewKey) "Verify Key & Link IBAN" else "Link IBAN Destination",
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }
                    }
                }
            } else {
                Card(
                    shape = RoundedCornerShape(20.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(18.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Text(
                            text = "Complete identity verification and add your payout bank or IBAN directly on Stripe's hosted page.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.78f)
                        )

                        if (payoutStatus?.configured != true) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                supportedCountries.forEach { code ->
                                    FilterChip(
                                        selected = selectedCountry == code,
                                        onClick = { selectedCountry = code },
                                        label = { Text(code, fontWeight = FontWeight.SemiBold) },
                                        modifier = Modifier.heightIn(min = 48.dp)
                                    )
                                }
                            }
                            OutlinedTextField(
                                value = contactEmail,
                                onValueChange = { contactEmail = it },
                                label = { Text("Account Email (optional)") },
                                singleLine = true,
                                shape = RoundedCornerShape(14.dp),
                                modifier = Modifier.fillMaxWidth()
                            )
                        }

                        if (!hasSavedBackendKey) {
                            PayoutNoticeCard(
                                title = "Admin API Key Required",
                                message = "Switch to the IBAN + Key tab to enter your ADMIN_API_KEY first, then start hosted onboarding.",
                                icon = Icons.Default.Key,
                                containerColor = OistarsOrangePending.copy(alpha = 0.1f),
                                contentColor = OistarsOrangePending
                            )
                        }

                        Button(
                            onClick = {
                                onStartOnboarding(
                                    selectedCountry,
                                    contactEmail.trim().takeIf { it.isNotEmpty() }
                                )
                            },
                            enabled = isBackendConfigured && hasSavedBackendKey && !isLoading,
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 52.dp)
                                .testTag("book_payout_onboarding_button")
                        ) {
                            Icon(Icons.Default.OpenInBrowser, contentDescription = null, modifier = Modifier.size(20.dp))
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

                        if (payoutStatus?.detailsSubmitted == true) {
                            OutlinedButton(
                                onClick = onOpenDashboard,
                                enabled = !isLoading,
                                shape = RoundedCornerShape(14.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(min = 48.dp)
                            ) {
                                Text("Manage in Stripe", fontWeight = FontWeight.SemiBold)
                            }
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
                Icon(Icons.Default.Lock, contentDescription = null, tint = SleekMutedText, modifier = Modifier.size(16.dp).padding(top = 2.dp))
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = "Full IBANs are sent directly to Stripe via your server and never saved locally or in backups.",
                    style = MaterialTheme.typography.bodySmall,
                    color = SleekMutedText
                )
            }
        }
    }
}
