package com.example

import android.content.Intent
import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.MenuBook
import androidx.compose.material.icons.automirrored.filled.ReceiptLong
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.repository.ThemeMode
import com.example.ui.components.*
import com.example.ui.screens.*
import com.example.ui.screens.book.BusinessBookScreen
import com.example.ui.theme.OistarsBillingTheme
import com.example.ui.viewmodel.BillingViewModel
import com.example.util.BackendAuth

class MainActivity : ComponentActivity() {

    private val viewModel: BillingViewModel by viewModels()
    private val deepLinkOpenPayout = mutableStateOf(false)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        handlePayoutDeepLink(intent)

        setContent {
            val settings by viewModel.accountSettings.collectAsStateWithLifecycle()
            val darkTheme = when (settings.themeMode) {
                ThemeMode.SYSTEM -> isSystemInDarkTheme()
                ThemeMode.LIGHT -> false
                ThemeMode.DARK -> true
            }
            OistarsBillingTheme(darkTheme = darkTheme) {
                BillingAppScreen(
                    viewModel = viewModel,
                    openPayoutOnLaunch = deepLinkOpenPayout.value,
                    onConsumePayoutDeepLink = { deepLinkOpenPayout.value = false }
                )
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handlePayoutDeepLink(intent)
    }

    private fun handlePayoutDeepLink(intent: Intent?) {
        val data = intent?.data ?: return
        val scheme = data.scheme?.lowercase()
        val host = data.host?.lowercase()
        if (scheme == "easypayouts" || (scheme == "oistars" && host == "payout")) {
            deepLinkOpenPayout.value = true
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun BillingAppScreen(
    viewModel: BillingViewModel,
    openPayoutOnLaunch: Boolean = false,
    onConsumePayoutDeepLink: () -> Unit = {}
) {
    val context = LocalContext.current

    val metrics by viewModel.metrics.collectAsStateWithLifecycle()
    val invoices by viewModel.invoices.collectAsStateWithLifecycle()
    val filteredInvoices by viewModel.filteredInvoices.collectAsStateWithLifecycle()
    val clients by viewModel.clients.collectAsStateWithLifecycle()
    val products by viewModel.products.collectAsStateWithLifecycle()
    val payments by viewModel.payments.collectAsStateWithLifecycle()
    val rules by viewModel.rules.collectAsStateWithLifecycle()

    val searchQuery by viewModel.searchQuery.collectAsStateWithLifecycle()
    val statusFilter by viewModel.statusFilter.collectAsStateWithLifecycle()
    val isGenerating by viewModel.isGenerating.collectAsStateWithLifecycle()
    val toastMessage by viewModel.toastMessage.collectAsStateWithLifecycle()

    val selectedInvoice by viewModel.selectedInvoice.collectAsStateWithLifecycle()
    val selectedInvoiceItems by viewModel.selectedInvoiceItems.collectAsStateWithLifecycle()
    val payoutStatus by viewModel.payoutStatus.collectAsStateWithLifecycle()
    val isPayoutLoading by viewModel.isPayoutLoading.collectAsStateWithLifecycle()
    val payoutError by viewModel.payoutError.collectAsStateWithLifecycle()
    val payoutSuccessMessage by viewModel.payoutSuccessMessage.collectAsStateWithLifecycle()
    val hasBackendKey by viewModel.hasBackendKey.collectAsStateWithLifecycle()
    val backendUrl by viewModel.backendUrl.collectAsStateWithLifecycle()
    val isBackendConfigured by viewModel.isBackendConfigured.collectAsStateWithLifecycle()
    val accountSettings by viewModel.accountSettings.collectAsStateWithLifecycle()
    val balancesSnapshot by viewModel.balancesSnapshot.collectAsStateWithLifecycle()
    val isBalancesLoading by viewModel.isBalancesLoading.collectAsStateWithLifecycle()
    val balancesError by viewModel.balancesError.collectAsStateWithLifecycle()
    val pontoStatus by viewModel.pontoStatus.collectAsStateWithLifecycle()
    val pontoAccounts by viewModel.pontoAccounts.collectAsStateWithLifecycle()
    val selectedPontoAccountId by viewModel.selectedPontoAccountId.collectAsStateWithLifecycle()
    val pontoTransactions by viewModel.pontoTransactions.collectAsStateWithLifecycle()
    val pontoHasMoreTransactions by viewModel.pontoHasMoreTransactions.collectAsStateWithLifecycle()
    val isPontoLoadingAccounts by viewModel.isPontoLoadingAccounts.collectAsStateWithLifecycle()
    val isPontoLoadingTransactions by viewModel.isPontoLoadingTransactions.collectAsStateWithLifecycle()
    val isPontoSyncing by viewModel.isPontoSyncing.collectAsStateWithLifecycle()
    val pontoError by viewModel.pontoError.collectAsStateWithLifecycle()
    val pontoSuccessMessage by viewModel.pontoSuccessMessage.collectAsStateWithLifecycle()

    var currentTab by remember { mutableIntStateOf(0) }

    // Screen & dialog flags
    var showCreateInvoiceDialog by remember { mutableStateOf(false) }
    var showCreateClientDialog by remember { mutableStateOf(false) }
    var showCreateProductDialog by remember { mutableStateOf(false) }
    var showCreateRuleDialog by remember { mutableStateOf(false) }
    var bookInitialPage by remember { mutableStateOf<Int?>(null) }
    var showPayoutPage by remember { mutableStateOf(openPayoutOnLaunch) }
    var showPontoPage by remember { mutableStateOf(false) }
    var showKeyDialog by remember { mutableStateOf(false) }
    var paymentLinkDialogState by remember { mutableStateOf<Pair<com.example.data.model.Invoice, String>?>(null) }

    val reconciledTransactionRefs = remember(payments) {
        payments.map { it.transactionRef }.toSet()
    }

    LaunchedEffect(openPayoutOnLaunch) {
        if (openPayoutOnLaunch) {
            showPayoutPage = true
            showPontoPage = false
            bookInitialPage = null
            onConsumePayoutDeepLink()
        }
    }

    // Toast triggers
    LaunchedEffect(toastMessage) {
        toastMessage?.let { msg ->
            if (msg == "Invalid backend API key.") {
                showKeyDialog = true
            }
            Toast.makeText(context, msg, Toast.LENGTH_SHORT).show()
            viewModel.clearToast()
        }
    }

    LaunchedEffect(payoutError) {
        if (payoutError == "Invalid backend API key.") {
            showKeyDialog = true
        }
    }

    val snackbarHostState = remember { SnackbarHostState() }

    val openBookPage = bookInitialPage
    if (showPontoPage) {
        PontoBankingScreen(
            pontoStatus = pontoStatus,
            accounts = pontoAccounts,
            selectedAccountId = selectedPontoAccountId,
            transactions = pontoTransactions,
            hasMoreTransactions = pontoHasMoreTransactions,
            isLoadingAccounts = isPontoLoadingAccounts,
            isLoadingTransactions = isPontoLoadingTransactions,
            isSyncing = isPontoSyncing,
            errorMessage = pontoError,
            successMessage = pontoSuccessMessage,
            isBackendConfigured = isBackendConfigured,
            hasBackendKey = hasBackendKey,
            invoices = invoices,
            reconciledTransactionRefs = reconciledTransactionRefs,
            onNavigateBack = { showPontoPage = false },
            onOpenBackendSettings = { showKeyDialog = true },
            onRefresh = { viewModel.loadPontoData() },
            onSelectAccount = { viewModel.selectPontoAccount(it) },
            onSyncAccount = { viewModel.syncSelectedPontoAccount() },
            onLoadMore = { viewModel.loadMorePontoTransactions() },
            onReconcileTransaction = { tx, inv -> viewModel.reconcilePontoTransaction(tx, inv) },
            onDismissFeedback = { viewModel.clearPontoFeedback() }
        )
    } else if (showPayoutPage) {
        StandalonePayoutScreen(
            defaultCompanyName = accountSettings.companyName,
            defaultOwnerEmail = accountSettings.ownerEmail,
            payoutStatus = payoutStatus,
            isLoading = isPayoutLoading,
            errorMessage = payoutError,
            successMessage = payoutSuccessMessage,
            isBackendConfigured = isBackendConfigured,
            hasSavedBackendKey = hasBackendKey,
            supportedCountries = viewModel.supportedPayoutCountries,
            supportedCurrencies = viewModel.supportedIbanCurrencies,
            normalizeIban = viewModel::normalizeIban,
            formatIbanDisplay = viewModel::formatIbanDisplay,
            isValidIban = viewModel::isValidIban,
            defaultCurrencyForIban = viewModel::defaultCurrencyForIban,
            allowedCurrenciesForIban = viewModel::allowedCurrenciesForIban,
            onNavigateBack = { showPayoutPage = false },
            onOpenApiKeyDialog = { showKeyDialog = true },
            onRefresh = { viewModel.refreshPayoutStatus() },
            onClearFeedback = { viewModel.clearPayoutFeedback() },
            onStartOnboarding = { country, email ->
                viewModel.startPayoutOnboarding(context, country, email)
            },
            onOpenDashboard = {
                viewModel.openPayoutDashboard(context)
            },
            onLinkIbanWithAdminKey = { adminKey, iban, holderName, currency, holderType, onSuccess ->
                viewModel.configureAndLinkIbanWithAdminKey(
                    adminApiKey = adminKey,
                    iban = iban,
                    accountHolderName = holderName,
                    currency = currency,
                    accountHolderType = holderType,
                    ownerEmail = accountSettings.ownerEmail,
                    onSuccess = onSuccess
                )
            },
            onLinkIbanWithSavedKey = { iban, holderName, currency, holderType, onSuccess ->
                viewModel.linkIbanPayoutDestination(
                    iban = iban,
                    accountHolderName = holderName,
                    currency = currency,
                    accountHolderType = holderType,
                    ownerEmail = accountSettings.ownerEmail,
                    onSuccess = onSuccess
                )
            }
        )
    } else if (openBookPage != null) {
        BusinessBookScreen(
            initialPage = openBookPage,
            settings = accountSettings,
            invoiceCount = invoices.size,
            payoutStatus = payoutStatus,
            isPayoutLoading = isPayoutLoading,
            payoutError = payoutError,
            payoutSuccessMessage = payoutSuccessMessage,
            isPayoutBackendConfigured = isBackendConfigured,
            hasSavedBackendKey = hasBackendKey,
            supportedCountries = viewModel.supportedPayoutCountries,
            supportedCurrencies = viewModel.supportedIbanCurrencies,
            normalizeIban = viewModel::normalizeIban,
            formatIbanDisplay = viewModel::formatIbanDisplay,
            isValidIban = viewModel::isValidIban,
            defaultCurrencyForIban = viewModel::defaultCurrencyForIban,
            onNavigateBack = { bookInitialPage = null },
            onOpenPayoutPage = {
                bookInitialPage = null
                viewModel.clearPayoutFeedback()
                showPayoutPage = true
            },
            onSaveAccountProfile = { company, owner, email, currency, accepted ->
                viewModel.saveAccountProfile(company, owner, email, currency, accepted)
            },
            onThemeModeChange = { viewModel.updateThemeMode(it) },
            onSaveGoogleFormUrl = { viewModel.saveGoogleFormUrl(it) },
            onOpenGoogleForm = { viewModel.openGoogleForm(context, it) },
            onShareGoogleForm = { viewModel.shareGoogleForm(context, it) },
            onExportJsonBackup = { uri -> viewModel.exportJsonBackupToUri(context, uri) },
            onExportCsvLedger = { uri -> viewModel.exportInvoicesCsvToUri(context, uri) },
            onRestoreJsonBackup = { uri -> viewModel.restoreJsonBackupFromUri(context, uri) }
        )
    } else {
        Scaffold(
        modifier = Modifier.fillMaxSize(),
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text(
                            text = "Oistars Billing",
                            style = MaterialTheme.typography.titleMedium.copy(
                                fontWeight = FontWeight.ExtraBold,
                                fontSize = 18.sp
                            )
                        )
                        Text(
                            text = "Small Business Billings & Real-time Tracking",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f)
                        )
                    }
                },
                actions = {
                    IconButton(
                        onClick = {
                            viewModel.clearPayoutFeedback()
                            showPayoutPage = true
                        },
                        modifier = Modifier.testTag("topbar_payout_button")
                    ) {
                        Icon(
                            imageVector = Icons.Default.AccountBalance,
                            contentDescription = "Open Payouts page",
                            tint = MaterialTheme.colorScheme.primary
                        )
                    }
                    IconButton(
                        onClick = {
                            viewModel.clearPayoutFeedback()
                            bookInitialPage = 0 // Account Settings chapter
                        },
                        modifier = Modifier.testTag("topbar_book_hub_button")
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.MenuBook,
                            contentDescription = "Open Setup Book: Account, Client Services & Docs",
                            tint = MaterialTheme.colorScheme.primary
                        )
                    }
                    IconButton(
                        onClick = { viewModel.triggerAutoBilling() },
                        modifier = Modifier.testTag("topbar_auto_billing_button")
                    ) {
                        Icon(
                            imageVector = Icons.Default.FlashOn,
                            contentDescription = "Run Auto Engine",
                            tint = MaterialTheme.colorScheme.primary
                        )
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.surface
                )
            )
        },
        bottomBar = {
            NavigationBar(
                modifier = Modifier
                    .fillMaxWidth()
                    .windowInsetsPadding(WindowInsets.navigationBars)
                    .testTag("navigation_bar"),
                containerColor = MaterialTheme.colorScheme.surface
            ) {
                NavigationBarItem(
                    selected = currentTab == 0,
                    onClick = { currentTab = 0 },
                    icon = { Icon(imageVector = Icons.Default.Dashboard, contentDescription = "Dashboard") },
                    label = { Text("Dashboard", fontSize = 11.sp) },
                    modifier = Modifier.testTag("nav_tab_dashboard")
                )
                NavigationBarItem(
                    selected = currentTab == 1,
                    onClick = { currentTab = 1 },
                    icon = { Icon(imageVector = Icons.AutoMirrored.Filled.ReceiptLong, contentDescription = "Invoices") },
                    label = { Text("Invoices", fontSize = 11.sp) },
                    modifier = Modifier.testTag("nav_tab_invoices")
                )
                NavigationBarItem(
                    selected = currentTab == 2,
                    onClick = { currentTab = 2 },
                    icon = { Icon(imageVector = Icons.Default.Payments, contentDescription = "Payments") },
                    label = { Text("Payments", fontSize = 11.sp) },
                    modifier = Modifier.testTag("nav_tab_payments")
                )
                NavigationBarItem(
                    selected = currentTab == 3,
                    onClick = { currentTab = 3 },
                    icon = { Icon(imageVector = Icons.Default.People, contentDescription = "Clients") },
                    label = { Text("Clients", fontSize = 11.sp) },
                    modifier = Modifier.testTag("nav_tab_clients")
                )
                NavigationBarItem(
                    selected = currentTab == 4,
                    onClick = { currentTab = 4 },
                    icon = { Icon(imageVector = Icons.Default.Autorenew, contentDescription = "Auto Rules") },
                    label = { Text("Auto-Rules", fontSize = 11.sp) },
                    modifier = Modifier.testTag("nav_tab_rules")
                )
            }
        },
        snackbarHost = { SnackbarHost(snackbarHostState) }
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
        ) {
            when (currentTab) {
                0 -> DashboardScreen(
                    metrics = metrics,
                    recentInvoices = invoices,
                    recentPayments = payments,
                    isGenerating = isGenerating,
                    onOpenCreateInvoice = { showCreateInvoiceDialog = true },
                    onOpenCreateClient = { showCreateClientDialog = true },
                    onTriggerAutoBilling = { viewModel.triggerAutoBilling() },
                    onSimulateWebhook = { viewModel.simulateIncomingWebhookPayment() },
                    onSelectInvoice = { viewModel.selectInvoice(it) },
                    onViewAllInvoices = { currentTab = 1 },
                    payoutStatus = payoutStatus,
                    onOpenPayoutSetup = {
                        viewModel.clearPayoutFeedback()
                        showPayoutPage = true
                    },
                    balancesSnapshot = balancesSnapshot,
                    isBalancesLoading = isBalancesLoading,
                    balancesError = balancesError,
                    isBalancesBackendConfigured = isBackendConfigured,
                    hasBackendKey = hasBackendKey,
                    onRefreshBalances = { viewModel.refreshBalances() },
                    onConfigureBackendKey = { showKeyDialog = true },
                    onOpenPontoBanking = {
                        viewModel.clearPontoFeedback()
                        showPontoPage = true
                    }
                )
                1 -> InvoicesScreen(
                    invoices = filteredInvoices,
                    searchQuery = searchQuery,
                    statusFilter = statusFilter,
                    onSearchChange = { viewModel.setSearchQuery(it) },
                    onFilterChange = { viewModel.setStatusFilter(it) },
                    onSelectInvoice = { viewModel.selectInvoice(it) },
                    onOpenCreateInvoice = { showCreateInvoiceDialog = true }
                )
                2 -> PaymentsFeedScreen(
                    payments = payments,
                    onSimulateWebhook = { viewModel.simulateIncomingWebhookPayment() }
                )
                3 -> ClientsScreen(
                    clients = clients,
                    products = products,
                    allInvoices = invoices,
                    allPayments = payments,
                    onOpenAddClient = { showCreateClientDialog = true },
                    onOpenAddProduct = { showCreateProductDialog = true },
                    onUpdateClient = { viewModel.updateClient(it) },
                    onDeleteClient = { viewModel.deleteClient(it) },
                    onSelectInvoice = { viewModel.selectInvoice(it) }
                )
                4 -> AutoBillingScreen(
                    rules = rules,
                    isGenerating = isGenerating,
                    onTriggerAutoBilling = { viewModel.triggerAutoBilling() },
                    onOpenAddRule = { showCreateRuleDialog = true },
                    onToggleRuleActive = { viewModel.toggleRuleActive(it) },
                    onDeleteRule = { viewModel.deleteRule(it) }
                )
            }
        }
    }
    }

    // Invoice Detail Dialog
    selectedInvoice?.let { inv ->
        InvoiceDetailDialog(
            invoice = inv,
            items = selectedInvoiceItems,
            onDismiss = { viewModel.selectInvoice(null) },
            onRecordPayment = { amountMinor, method ->
                viewModel.recordManualPayment(inv, amountMinor, method)
            },
            onPayWithStripe = {
                if (BackendAuth.current.isBlank()) {
                    showKeyDialog = true
                } else {
                    viewModel.openStripeCheckout(context, inv)
                }
            },
            onShowPaymentLinkQr = {
                if (BackendAuth.current.isBlank()) {
                    showKeyDialog = true
                } else {
                    viewModel.createPaymentLinkForQr(inv) { url ->
                        paymentLinkDialogState = inv to url
                    }
                }
            }
        )
    }

    // Shareable Payment Link & QR Dialog
    paymentLinkDialogState?.let { (inv, url) ->
        PaymentLinkQrDialog(
            invoice = inv,
            paymentUrl = url,
            onDismiss = { paymentLinkDialogState = null }
        )
    }

    // Create Invoice Dialog
    if (showCreateInvoiceDialog) {
        CreateInvoiceDialog(
            clients = clients,
            products = products,
            defaultCurrency = accountSettings.defaultCurrency,
            onDismiss = { showCreateInvoiceDialog = false },
            onCreateInvoice = { client, dueDateDays, lineInputs, discountMinor, isRecurring, recurringInterval, notes ->
                viewModel.createInvoice(client, dueDateDays, lineInputs, discountMinor, isRecurring, recurringInterval, notes)
            }
        )
    }

    // Create Client Dialog
    if (showCreateClientDialog) {
        CreateClientDialog(
            onDismiss = { showCreateClientDialog = false },
            onAddClient = { name, company, email, phone, address ->
                viewModel.addClient(name, company, email, phone, address)
            }
        )
    }

    // Create Product Dialog
    if (showCreateProductDialog) {
        CreateProductDialog(
            defaultCurrency = accountSettings.defaultCurrency,
            onDismiss = { showCreateProductDialog = false },
            onAddProduct = { title, desc, priceMinor, currency, unitType, taxBps ->
                viewModel.addProduct(title, desc, priceMinor, currency, unitType, taxBps)
            }
        )
    }

    // Create Rule Dialog
    if (showCreateRuleDialog) {
        CreateRuleDialog(
            clients = clients,
            onDismiss = { showCreateRuleDialog = false },
            onAddRule = { client, serviceTitle, amountMinor, taxBps, frequency, autoCharge ->
                viewModel.addAutomatedRule(client, serviceTitle, amountMinor, taxBps, frequency, autoCharge)
            }
        )
    }

    // Runtime Checkout Backend URL & ADMIN_API_KEY Dialog
    if (showKeyDialog) {
        BackendKeyDialog(
            initialUrl = backendUrl,
            hasSavedKey = hasBackendKey,
            onTestUrl = { url, onResult ->
                viewModel.testBackendUrl(url, onResult)
            },
            onDismiss = {
                showKeyDialog = false
            },
            onSaveConfig = { url, apiKey ->
                viewModel.saveBackendConfig(url, apiKey)
                showKeyDialog = false
                if (showPayoutPage && viewModel.isPayoutBackendConfigured) {
                    viewModel.refreshPayoutStatus()
                }
                if (showPontoPage && isBackendConfigured && viewModel.hasBackendKey.value) {
                    viewModel.loadPontoData()
                }
            }
        )
    }
}
