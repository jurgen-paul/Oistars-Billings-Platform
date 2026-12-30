package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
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
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.repository.StripePayoutRepository
import com.example.ui.components.IbanLinkSection
import com.example.ui.components.PayoutHeroStatusCard
import com.example.ui.components.PayoutNoticeCard
import com.example.ui.components.RecentPayoutsSection
import com.example.ui.theme.OistarsGreenSuccess
import com.example.ui.theme.OistarsOrangePending
import com.example.ui.theme.SleekMutedText
import com.example.util.PayoutStatus
import java.text.SimpleDateFormat
import java.util.*

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PayoutDestinationScreen(
    payoutStatus: PayoutStatus?,
    isLoading: Boolean,
    errorMessage: String?,
    successMessage: String?,
    isBackendConfigured: Boolean,
    hasBackendKey: Boolean,
    supportedCountries: List<String>,
    supportedCurrencies: List<String>,
    normalizeIban: (String) -> String,
    formatIbanDisplay: (String) -> String,
    isValidIban: (String) -> Boolean,
    defaultCurrencyForIban: (String) -> String,
    onNavigateBack: () -> Unit,
    onRefresh: () -> Unit,
    onOpenApiKeyDialog: () -> Unit,
    onOpenQuickIbanSetup: () -> Unit = {},
    onClearSuccess: () -> Unit,
    onStartOnboarding: (country: String, email: String?) -> Unit,
    onOpenDashboard: () -> Unit,
    onLinkIban: (
        iban: String,
        accountHolderName: String,
        currency: String,
        accountHolderType: String,
        onSuccess: () -> Unit
    ) -> Unit,
    modifier: Modifier = Modifier
) {
    BackHandler(onBack = onNavigateBack)

    var selectedTab by remember { mutableIntStateOf(0) } // 0 = IBAN Bank, 1 = Stripe Hosted
    var selectedCountry by remember { mutableStateOf("DE") }
    var contactEmail by remember(payoutStatus?.ownerEmail) {
        mutableStateOf(payoutStatus?.ownerEmail.orEmpty())
    }
    var accountHolderName by remember(payoutStatus?.companyName) {
        mutableStateOf(payoutStatus?.companyName ?: StripePayoutRepository.DEFAULT_COMPANY_NAME)
    }
    var ibanInput by remember { mutableStateOf("") }
    var selectedCurrency by remember { mutableStateOf("EUR") }
    var accountHolderType by remember { mutableStateOf("company") }

    val companyName = payoutStatus?.companyName ?: StripePayoutRepository.DEFAULT_COMPANY_NAME
    val normalizedIban = remember(ibanInput) { normalizeIban(ibanInput) }
    val displayIban = remember(ibanInput) { formatIbanDisplay(ibanInput) }
    val ibanValid = remember(normalizedIban) {
        normalizedIban.isNotEmpty() && isValidIban(normalizedIban)
    }
    val dateFormat = remember { SimpleDateFormat("MMM dd, yyyy", Locale.getDefault()) }

    LaunchedEffect(hasBackendKey, isBackendConfigured) {
        if (isBackendConfigured && hasBackendKey) {
            onRefresh()
        }
    }

    Scaffold(
        modifier = modifier
            .fillMaxSize()
            .testTag("payout_destination_screen"),
        topBar = {
            TopAppBar(
                navigationIcon = {
                    IconButton(
                        onClick = onNavigateBack,
                        modifier = Modifier.testTag("payout_back_button")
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
                            text = stringResource(R.string.payout_screen_title),
                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.ExtraBold)
                        )
                        Text(
                            text = stringResource(R.string.payout_screen_subtitle),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.65f)
                        )
                    }
                },
                actions = {
                    IconButton(
                        onClick = onOpenApiKeyDialog,
                        modifier = Modifier.testTag("payout_api_key_button")
                    ) {
                        Icon(
                            imageVector = Icons.Default.Key,
                            contentDescription = stringResource(R.string.payout_api_key_description),
                            tint = if (hasBackendKey) MaterialTheme.colorScheme.primary else OistarsOrangePending
                        )
                    }
                    IconButton(
                        onClick = onRefresh,
                        enabled = !isLoading && isBackendConfigured && hasBackendKey,
                        modifier = Modifier.testTag("payout_screen_refresh_button")
                    ) {
                        Icon(
                            imageVector = Icons.Default.Refresh,
                            contentDescription = stringResource(R.string.payout_refresh_description)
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
                // Backend URL missing warning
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
                } else if (!hasBackendKey) {
                    item {
                        PayoutNoticeCard(
                            title = stringResource(R.string.payout_key_missing_title),
                            message = stringResource(R.string.payout_key_missing_body),
                            icon = Icons.Default.Key,
                            containerColor = OistarsOrangePending.copy(alpha = 0.12f),
                            contentColor = OistarsOrangePending,
                            actionLabel = stringResource(R.string.iban_setup_open_full_button),
                            onAction = onOpenQuickIbanSetup,
                            actionTestTag = "payout_enter_key_button"
                        )
                    }
                }

                // Error banner
                item {
                    AnimatedVisibility(
                        visible = !errorMessage.isNullOrBlank(),
                        enter = fadeIn(),
                        exit = fadeOut()
                    ) {
                        PayoutNoticeCard(
                            title = "Action Needed",
                            message = errorMessage.orEmpty(),
                            icon = Icons.Default.ErrorOutline,
                            containerColor = MaterialTheme.colorScheme.errorContainer,
                            contentColor = MaterialTheme.colorScheme.onErrorContainer
                        )
                    }
                }

                // Success banner
                item {
                    AnimatedVisibility(
                        visible = !successMessage.isNullOrBlank(),
                        enter = fadeIn(),
                        exit = fadeOut()
                    ) {
                        PayoutNoticeCard(
                            title = "IBAN Linked",
                            message = successMessage.orEmpty(),
                            icon = Icons.Default.CheckCircle,
                            containerColor = OistarsGreenSuccess.copy(alpha = 0.14f),
                            contentColor = OistarsGreenSuccess,
                            actionLabel = "Dismiss",
                            onAction = onClearSuccess,
                            actionTestTag = "payout_dismiss_success_button"
                        )
                    }
                }

                // Hero Status Card
                item {
                    PayoutHeroStatusCard(
                        payoutStatus = payoutStatus,
                        companyName = companyName,
                        isLoading = isLoading
                    )
                }

                // Pending Stripe verification requirements
                if (!payoutStatus?.requirementsDue.isNullOrEmpty()) {
                    item {
                        PayoutNoticeCard(
                            title = "Stripe needs ${payoutStatus?.requirementsDue?.size ?: 0} verification item(s)",
                            message = stringResource(R.string.payout_requirements_body),
                            icon = Icons.Default.WarningAmber,
                            containerColor = OistarsOrangePending.copy(alpha = 0.1f),
                            contentColor = OistarsOrangePending,
                            actionLabel = stringResource(R.string.payout_resume_onboarding_button),
                            onAction = {
                                onStartOnboarding(
                                    selectedCountry,
                                    contactEmail.trim().takeIf { it.isNotEmpty() }
                                )
                            },
                            actionTestTag = "payout_complete_verification_button"
                        )
                    }
                }

                // Segmented Method Switcher
                item {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = stringResource(R.string.payout_method_title),
                                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold)
                            )
                            TextButton(
                                onClick = onOpenQuickIbanSetup,
                                modifier = Modifier
                                    .heightIn(min = 48.dp)
                                    .testTag("open_quick_iban_setup_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Key,
                                    contentDescription = null,
                                    modifier = Modifier.size(16.dp)
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(
                                    text = stringResource(R.string.iban_setup_open_full_button),
                                    fontWeight = FontWeight.SemiBold
                                )
                            }
                        }
                        SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                            SegmentedButton(
                                selected = selectedTab == 0,
                                onClick = { selectedTab = 0 },
                                shape = SegmentedButtonDefaults.itemShape(index = 0, count = 2),
                                modifier = Modifier
                                    .heightIn(min = 48.dp)
                                    .testTag("payout_tab_iban")
                            ) {
                                Text(stringResource(R.string.payout_method_iban), fontWeight = FontWeight.SemiBold)
                            }
                            SegmentedButton(
                                selected = selectedTab == 1,
                                onClick = { selectedTab = 1 },
                                shape = SegmentedButtonDefaults.itemShape(index = 1, count = 2),
                                modifier = Modifier
                                    .heightIn(min = 48.dp)
                                    .testTag("payout_tab_hosted")
                            ) {
                                Text(stringResource(R.string.payout_method_hosted), fontWeight = FontWeight.SemiBold)
                            }
                        }
                    }
                }

                // IBAN Bank Form or Stripe Hosted Onboarding Form
                item {
                    if (selectedTab == 0) {
                        IbanLinkSection(
                            accountHolderName = accountHolderName,
                            onAccountHolderNameChange = { accountHolderName = it },
                            ibanDisplay = displayIban,
                            normalizedIban = normalizedIban,
                            isIbanValid = ibanValid,
                            onIbanChange = { raw ->
                                val cleaned = raw.uppercase().filter { it.isLetterOrDigit() }
                                ibanInput = cleaned.take(34)
                                if (cleaned.length >= 2) {
                                    selectedCurrency = defaultCurrencyForIban(cleaned)
                                    val prefix = cleaned.take(2)
                                    if (prefix in supportedCountries) {
                                        selectedCountry = prefix
                                    }
                                }
                            },
                            onClearIban = { ibanInput = "" },
                            selectedCurrency = selectedCurrency,
                            currencies = supportedCurrencies,
                            onCurrencySelect = { selectedCurrency = it },
                            accountHolderType = accountHolderType,
                            onHolderTypeSelect = { accountHolderType = it },
                            isAccountConfigured = payoutStatus?.configured == true,
                            isLoading = isLoading,
                            onLinkIban = {
                                if (!hasBackendKey) {
                                    onOpenApiKeyDialog()
                                } else {
                                    onLinkIban(
                                        normalizedIban,
                                        accountHolderName.trim().ifBlank { StripePayoutRepository.DEFAULT_COMPANY_NAME },
                                        selectedCurrency,
                                        accountHolderType
                                    ) {
                                        // Wipe full IBAN from memory right after Stripe confirms linking.
                                        ibanInput = ""
                                    }
                                }
                            },
                            onStartOnboardingPrompt = { selectedTab = 1 }
                        )
                    } else {
                        Card(
                            shape = RoundedCornerShape(20.dp),
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                            elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("payout_hosted_section_card")
                        ) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(18.dp),
                                verticalArrangement = Arrangement.spacedBy(14.dp)
                            ) {
                                Text(
                                    text = stringResource(R.string.payout_hosted_description),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.78f)
                                )

                                if (payoutStatus?.configured != true) {
                                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                        Text(
                                            text = stringResource(R.string.payout_business_country_label),
                                            style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold)
                                        )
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
                                                    modifier = Modifier
                                                        .heightIn(min = 48.dp)
                                                        .testTag("payout_screen_country_$code")
                                                )
                                            }
                                        }
                                    }

                                    OutlinedTextField(
                                        value = contactEmail,
                                        onValueChange = { contactEmail = it },
                                        label = { Text(stringResource(R.string.payout_owner_email_label)) },
                                        placeholder = { Text(stringResource(R.string.payout_owner_email_placeholder)) },
                                        singleLine = true,
                                        shape = RoundedCornerShape(14.dp),
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .testTag("payout_screen_email_input")
                                    )
                                }

                                Button(
                                    onClick = {
                                        if (!hasBackendKey) {
                                            onOpenApiKeyDialog()
                                        } else {
                                            onStartOnboarding(
                                                selectedCountry,
                                                contactEmail.trim().takeIf { it.isNotEmpty() }
                                            )
                                        }
                                    },
                                    enabled = !isLoading && isBackendConfigured,
                                    shape = RoundedCornerShape(14.dp),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .heightIn(min = 52.dp)
                                        .testTag("payout_screen_onboarding_button")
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
                                            contentDescription = null,
                                            modifier = Modifier.size(20.dp)
                                        )
                                        Spacer(modifier = Modifier.width(8.dp))
                                        Text(
                                            text = when {
                                                payoutStatus?.payoutsEnabled == true -> stringResource(R.string.payout_update_onboarding_button)
                                                payoutStatus?.configured == true -> stringResource(R.string.payout_resume_onboarding_button)
                                                else -> stringResource(R.string.payout_start_onboarding_button)
                                            },
                                            fontWeight = FontWeight.Bold
                                        )
                                    }
                                }

                                if (payoutStatus?.detailsSubmitted == true) {
                                    OutlinedButton(
                                        onClick = onOpenDashboard,
                                        enabled = !isLoading,
                                        shape = RoundedCornerShape(14.dp),
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .heightIn(min = 48.dp)
                                            .testTag("payout_screen_manage_stripe_button")
                                    ) {
                                        Text(
                                            text = stringResource(R.string.payout_manage_stripe_button),
                                            fontWeight = FontWeight.SemiBold
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                // Recent Payouts Section
                item {
                    RecentPayoutsSection(
                        payouts = payoutStatus?.recentPayouts.orEmpty(),
                        dateFormat = dateFormat
                    )
                }

                // Security Footer
                item {
                    Row(
                        verticalAlignment = Alignment.Top,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 4.dp, vertical = 4.dp)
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
