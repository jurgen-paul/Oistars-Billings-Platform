package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Key
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.ui.screens.book.UnifiedPayoutPage
import com.example.ui.theme.EasyPayoutForest
import com.example.ui.theme.EasyPayoutIvory
import com.example.ui.theme.EasyPayoutMint
import com.example.ui.theme.EasyPayoutOnForest
import com.example.ui.theme.OistarsOrangePending
import com.example.util.PayoutStatus

/**
 * Dedicated standalone Easy Payouts destination screen styled in deep forest green (#123B34)
 * and warm ivory (#F5F5EF), matching the Easy Payouts app identity.
 * Handles direct IBAN linking, owner defaults, status monitoring, and deep-link entry.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun StandalonePayoutScreen(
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
    onNavigateBack: () -> Unit,
    onOpenApiKeyDialog: () -> Unit,
    onRefresh: () -> Unit,
    onClearFeedback: () -> Unit,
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
    BackHandler(onBack = onNavigateBack)

    val isLightSurface = MaterialTheme.colorScheme.background.luminance() > 0.5f
    val canvasColor = if (isLightSurface) EasyPayoutIvory else MaterialTheme.colorScheme.background

    Scaffold(
        modifier = modifier
            .fillMaxSize()
            .testTag("standalone_payout_screen"),
        containerColor = canvasColor,
        topBar = {
            TopAppBar(
                navigationIcon = {
                    IconButton(
                        onClick = onNavigateBack,
                        modifier = Modifier.testTag("standalone_payout_back_button")
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = "Back to dashboard",
                            tint = EasyPayoutOnForest
                        )
                    }
                },
                title = {
                    Column {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Text(
                                text = "Easy Payouts",
                                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.ExtraBold),
                                color = EasyPayoutOnForest
                            )
                            Surface(
                                color = EasyPayoutMint.copy(alpha = 0.2f),
                                shape = RoundedCornerShape(999.dp)
                            ) {
                                Text(
                                    text = "IBAN",
                                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                    color = EasyPayoutMint,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                                )
                            }
                        }
                        Text(
                            text = "$defaultCompanyName • $defaultOwnerEmail",
                            style = MaterialTheme.typography.labelSmall,
                            color = EasyPayoutOnForest.copy(alpha = 0.78f)
                        )
                    }
                },
                actions = {
                    IconButton(
                        onClick = onOpenApiKeyDialog,
                        modifier = Modifier.testTag("standalone_payout_key_button")
                    ) {
                        Icon(
                            imageVector = Icons.Default.Key,
                            contentDescription = "Configure server admin API key",
                            tint = if (hasSavedBackendKey) EasyPayoutMint else OistarsOrangePending
                        )
                    }
                    IconButton(
                        onClick = onRefresh,
                        enabled = !isLoading && isBackendConfigured && hasSavedBackendKey,
                        modifier = Modifier.testTag("standalone_payout_refresh_button")
                    ) {
                        Icon(
                            imageVector = Icons.Default.Refresh,
                            contentDescription = "Refresh payout status",
                            tint = if (!isLoading && isBackendConfigured && hasSavedBackendKey) {
                                EasyPayoutOnForest
                            } else {
                                EasyPayoutOnForest.copy(alpha = 0.45f)
                            }
                        )
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = EasyPayoutForest
                )
            )
        }
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(canvasColor)
                .padding(innerPadding)
                .windowInsetsPadding(WindowInsets.navigationBars),
            contentAlignment = Alignment.TopCenter
        ) {
            UnifiedPayoutPage(
                defaultCompanyName = defaultCompanyName,
                defaultOwnerEmail = defaultOwnerEmail,
                payoutStatus = payoutStatus,
                isLoading = isLoading,
                errorMessage = errorMessage,
                successMessage = successMessage,
                isBackendConfigured = isBackendConfigured,
                hasSavedBackendKey = hasSavedBackendKey,
                supportedCountries = supportedCountries,
                supportedCurrencies = supportedCurrencies,
                normalizeIban = normalizeIban,
                formatIbanDisplay = formatIbanDisplay,
                isValidIban = isValidIban,
                defaultCurrencyForIban = defaultCurrencyForIban,
                allowedCurrenciesForIban = allowedCurrenciesForIban,
                onRefresh = onRefresh,
                onClearFeedback = onClearFeedback,
                onOpenApiKeyDialog = onOpenApiKeyDialog,
                onStartOnboarding = onStartOnboarding,
                onOpenDashboard = onOpenDashboard,
                onLinkIbanWithAdminKey = onLinkIbanWithAdminKey,
                onLinkIbanWithSavedKey = onLinkIbanWithSavedKey,
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 600.dp)
            )
        }
    }
}
