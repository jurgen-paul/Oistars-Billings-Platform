package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.repository.StripePayoutRepository
import com.example.ui.components.PayoutNoticeCard
import com.example.ui.theme.OistarsGreenSuccess
import com.example.ui.theme.OistarsOrangePending
import com.example.ui.theme.SleekMutedText
import com.example.util.PayoutDestinationInfo

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun StripeIbanSetupScreen(
    companyName: String,
    existingDestination: PayoutDestinationInfo?,
    isBackendConfigured: Boolean,
    hasSavedBackendKey: Boolean,
    isLoading: Boolean,
    errorMessage: String?,
    successMessage: String?,
    supportedCurrencies: List<String>,
    normalizeIban: (String) -> String,
    formatIbanDisplay: (String) -> String,
    isValidIban: (String) -> Boolean,
    defaultCurrencyForIban: (String) -> String,
    onNavigateBack: () -> Unit,
    onClearFeedback: () -> Unit,
    onSubmitWithAdminKey: (
        adminApiKey: String,
        iban: String,
        accountHolderName: String,
        currency: String,
        accountHolderType: String,
        onSuccess: () -> Unit
    ) -> Unit,
    onSubmitWithSavedKey: (
        iban: String,
        accountHolderName: String,
        currency: String,
        accountHolderType: String,
        onSuccess: () -> Unit
    ) -> Unit,
    modifier: Modifier = Modifier
) {
    BackHandler(onBack = onNavigateBack)

    var adminKeyInput by remember { mutableStateOf("") }
    var showKeyText by remember { mutableStateOf(false) }
    var accountHolderName by remember(companyName) {
        mutableStateOf(companyName.ifBlank { StripePayoutRepository.DEFAULT_COMPANY_NAME })
    }
    var ibanInput by remember { mutableStateOf("") }
    var selectedCurrency by remember { mutableStateOf("EUR") }
    var accountHolderType by remember { mutableStateOf("company") }

    val trimmedKey = remember(adminKeyInput) { adminKeyInput.trim() }
    val hasValidNewKey = trimmedKey.length >= StripePayoutRepository.MIN_ADMIN_KEY_LENGTH
    val isKeyReady = hasValidNewKey || (trimmedKey.isEmpty() && hasSavedBackendKey)

    val normalizedIban = remember(ibanInput) { normalizeIban(ibanInput) }
    val displayIban = remember(ibanInput) { formatIbanDisplay(ibanInput) }
    val ibanValid = remember(normalizedIban) {
        normalizedIban.isNotEmpty() && isValidIban(normalizedIban)
    }

    val heroBrush = Brush.linearGradient(
        colors = listOf(
            MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.9f),
            MaterialTheme.colorScheme.surface
        )
    )

    Scaffold(
        modifier = modifier
            .fillMaxSize()
            .testTag("stripe_iban_setup_screen"),
        topBar = {
            TopAppBar(
                navigationIcon = {
                    IconButton(
                        onClick = onNavigateBack,
                        modifier = Modifier.testTag("iban_setup_back_button")
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = stringResource(R.string.payout_back_description)
                        )
                    }
                },
                title = {
                    Column {
                        Text(
                            text = stringResource(R.string.iban_setup_title),
                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.ExtraBold)
                        )
                        Text(
                            text = stringResource(R.string.iban_setup_subtitle),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.65f)
                        )
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.surface
                )
            )
        }
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
            contentAlignment = Alignment.TopCenter
        ) {
            LazyColumn(
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 600.dp)
                    .padding(horizontal = 16.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp),
                contentPadding = PaddingValues(
                    top = 12.dp,
                    bottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding() + 28.dp
                )
            ) {
                // Hero Card
                item {
                    Card(
                        shape = RoundedCornerShape(22.dp),
                        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .background(heroBrush)
                                .padding(20.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Box(
                                    modifier = Modifier
                                        .size(44.dp)
                                        .clip(RoundedCornerShape(14.dp))
                                        .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.14f)),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.VerifiedUser,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.size(22.dp)
                                    )
                                }
                                Spacer(modifier = Modifier.width(12.dp))
                                Column {
                                    Text(
                                        text = stringResource(R.string.iban_setup_hero_title),
                                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.ExtraBold)
                                    )
                                    if (existingDestination != null) {
                                        val suffix = existingDestination.last4?.let { " •••• $it" }.orEmpty()
                                        Text(
                                            text = "Current: ${existingDestination.label}$suffix (${existingDestination.currency})",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = OistarsGreenSuccess,
                                            fontWeight = FontWeight.SemiBold
                                        )
                                    }
                                }
                            }
                            Text(
                                text = stringResource(R.string.iban_setup_hero_body),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.78f)
                            )
                        }
                    }
                }

                // Backend URL unconfigured banner
                if (!isBackendConfigured) {
                    item {
                        PayoutNoticeCard(
                            title = stringResource(R.string.payout_backend_unconfigured_title),
                            message = stringResource(R.string.payout_backend_unconfigured_body),
                            icon = Icons.Default.CloudOff,
                            containerColor = MaterialTheme.colorScheme.errorContainer,
                            contentColor = MaterialTheme.colorScheme.onErrorContainer
                        )
                    }
                }

                // Error feedback banner
                item {
                    AnimatedVisibility(
                        visible = !errorMessage.isNullOrBlank(),
                        enter = fadeIn(),
                        exit = fadeOut()
                    ) {
                        PayoutNoticeCard(
                            title = "Could Not Link IBAN",
                            message = errorMessage.orEmpty(),
                            icon = Icons.Default.ErrorOutline,
                            containerColor = MaterialTheme.colorScheme.errorContainer,
                            contentColor = MaterialTheme.colorScheme.onErrorContainer,
                            actionLabel = "Dismiss",
                            onAction = onClearFeedback,
                            actionTestTag = "iban_setup_dismiss_error_button"
                        )
                    }
                }

                // Success feedback banner
                item {
                    AnimatedVisibility(
                        visible = !successMessage.isNullOrBlank(),
                        enter = fadeIn(),
                        exit = fadeOut()
                    ) {
                        PayoutNoticeCard(
                            title = "IBAN Linked Successfully",
                            message = successMessage.orEmpty(),
                            icon = Icons.Default.CheckCircle,
                            containerColor = OistarsGreenSuccess.copy(alpha = 0.14f),
                            contentColor = OistarsGreenSuccess,
                            actionLabel = "Done",
                            onAction = {
                                onClearFeedback()
                                onNavigateBack()
                            },
                            actionTestTag = "iban_setup_done_button"
                        )
                    }
                }

                // Step 1: Server Admin API Key
                item {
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
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = stringResource(R.string.iban_setup_step_auth),
                                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold)
                                )
                                if (hasValidNewKey || (trimmedKey.isEmpty() && hasSavedBackendKey)) {
                                    Icon(
                                        imageVector = Icons.Default.CheckCircle,
                                        contentDescription = "Key ready",
                                        tint = OistarsGreenSuccess,
                                        modifier = Modifier.size(18.dp)
                                    )
                                } else {
                                    Icon(
                                        imageVector = Icons.Default.Key,
                                        contentDescription = "Key required",
                                        tint = OistarsOrangePending,
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                            }

                            OutlinedTextField(
                                value = adminKeyInput,
                                onValueChange = { adminKeyInput = it },
                                label = { Text(stringResource(R.string.iban_setup_key_label)) },
                                singleLine = true,
                                visualTransformation = if (showKeyText) {
                                    VisualTransformation.None
                                } else {
                                    PasswordVisualTransformation()
                                },
                                trailingIcon = {
                                    IconButton(
                                        onClick = { showKeyText = !showKeyText },
                                        modifier = Modifier.testTag("iban_setup_toggle_key_visibility")
                                    ) {
                                        Icon(
                                            imageVector = if (showKeyText) Icons.Default.VisibilityOff else Icons.Default.Visibility,
                                            contentDescription = stringResource(R.string.iban_setup_show_key_description),
                                            modifier = Modifier.size(20.dp)
                                        )
                                    }
                                },
                                isError = trimmedKey.isNotEmpty() && !hasValidNewKey,
                                supportingText = {
                                    when {
                                        trimmedKey.isEmpty() && hasSavedBackendKey -> Text(
                                            text = stringResource(R.string.iban_setup_key_saved_hint),
                                            color = OistarsGreenSuccess
                                        )
                                        trimmedKey.isEmpty() -> Text(stringResource(R.string.iban_setup_key_hint))
                                        hasValidNewKey -> Text(
                                            text = "Key length valid (${trimmedKey.length} characters)",
                                            color = OistarsGreenSuccess,
                                            fontWeight = FontWeight.SemiBold
                                        )
                                        else -> Text(
                                            text = "${trimmedKey.length} / ${StripePayoutRepository.MIN_ADMIN_KEY_LENGTH} characters required"
                                        )
                                    }
                                },
                                shape = RoundedCornerShape(14.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("iban_setup_admin_key_input")
                            )
                        }
                    }
                }

                // Step 2: IBAN Details
                item {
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
                                text = stringResource(R.string.iban_setup_step_bank),
                                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold)
                            )

                            OutlinedTextField(
                                value = accountHolderName,
                                onValueChange = { accountHolderName = it },
                                label = { Text(stringResource(R.string.payout_holder_name_label)) },
                                placeholder = { Text(stringResource(R.string.payout_holder_name_placeholder)) },
                                singleLine = true,
                                shape = RoundedCornerShape(14.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("iban_setup_holder_name_input")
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
                                label = { Text(stringResource(R.string.payout_iban_label)) },
                                placeholder = { Text(stringResource(R.string.payout_iban_placeholder)) },
                                singleLine = true,
                                isError = normalizedIban.length >= 15 && !ibanValid,
                                trailingIcon = {
                                    if (displayIban.isNotEmpty()) {
                                        IconButton(
                                            onClick = { ibanInput = "" },
                                            modifier = Modifier.testTag("iban_setup_clear_iban_button")
                                        ) {
                                            Icon(
                                                imageVector = Icons.Default.Clear,
                                                contentDescription = stringResource(R.string.payout_clear_iban_description),
                                                modifier = Modifier.size(20.dp)
                                            )
                                        }
                                    } else if (ibanValid) {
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
                                        ibanValid -> Text(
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
                                    .testTag("iban_setup_iban_input")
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
                                    supportedCurrencies.forEach { curr ->
                                        FilterChip(
                                            selected = selectedCurrency == curr,
                                            onClick = { selectedCurrency = curr },
                                            label = { Text(curr, fontWeight = FontWeight.SemiBold) },
                                            modifier = Modifier
                                                .heightIn(min = 48.dp)
                                                .testTag("iban_setup_currency_$curr")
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
                                        onClick = { accountHolderType = "company" },
                                        label = { Text(stringResource(R.string.payout_holder_company)) },
                                        modifier = Modifier
                                            .heightIn(min = 48.dp)
                                            .testTag("iban_setup_holder_company")
                                    )
                                    FilterChip(
                                        selected = accountHolderType == "individual",
                                        onClick = { accountHolderType = "individual" },
                                        label = { Text(stringResource(R.string.payout_holder_individual)) },
                                        modifier = Modifier
                                            .heightIn(min = 48.dp)
                                            .testTag("iban_setup_holder_individual")
                                    )
                                }
                            }
                        }
                    }
                }

                // Submit button
                item {
                    Button(
                        onClick = {
                            val clearSecrets = {
                                // Clear both secrets from UI memory right after server confirmation.
                                adminKeyInput = ""
                                ibanInput = ""
                            }
                            if (hasValidNewKey) {
                                onSubmitWithAdminKey(
                                    trimmedKey,
                                    normalizedIban,
                                    accountHolderName.trim().ifBlank { StripePayoutRepository.DEFAULT_COMPANY_NAME },
                                    selectedCurrency,
                                    accountHolderType,
                                    clearSecrets
                                )
                            } else {
                                onSubmitWithSavedKey(
                                    normalizedIban,
                                    accountHolderName.trim().ifBlank { StripePayoutRepository.DEFAULT_COMPANY_NAME },
                                    selectedCurrency,
                                    accountHolderType,
                                    clearSecrets
                                )
                            }
                        },
                        enabled = isBackendConfigured && !isLoading && isKeyReady && ibanValid && accountHolderName.isNotBlank(),
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 52.dp)
                            .testTag("iban_setup_submit_button")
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
                                contentDescription = null,
                                modifier = Modifier.size(20.dp)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = stringResource(R.string.iban_setup_submit_button),
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                }

                // Security Footer
                item {
                    Row(
                        verticalAlignment = Alignment.Top,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 4.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.Lock,
                            contentDescription = "Security note",
                            tint = SleekMutedText,
                            modifier = Modifier
                                .padding(top = 2.dp)
                                .size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = stringResource(R.string.payout_security_note),
                            style = MaterialTheme.typography.bodySmall,
                            color = SleekMutedText
                        )
                    }
                }
            }
        }
    }
}
