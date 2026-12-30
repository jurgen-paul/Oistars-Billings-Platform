package com.example

import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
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

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        setContent {
            val settings by viewModel.accountSettings.collectAsStateWithLifecycle()
            val darkTheme = when (settings.themeMode) {
                ThemeMode.SYSTEM -> isSystemInDarkTheme()
                ThemeMode.LIGHT -> false
                ThemeMode.DARK -> true
            }
            OistarsBillingTheme(darkTheme = darkTheme) {
                BillingAppScreen(viewModel = viewModel)
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun BillingAppScreen(viewModel: BillingViewModel) {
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
    val accountSettings by viewModel.accountSettings.collectAsStateWithLifecycle()

    var currentTab by remember { mutableIntStateOf(0) }

    // Screen & dialog flags
    var showCreateInvoiceDialog by remember { mutableStateOf(false) }
    var showCreateClientDialog by remember { mutableStateOf(false) }
    var showCreateProductDialog by remember { mutableStateOf(false) }
    var showCreateRuleDialog by remember { mutableStateOf(false) }
    var bookInitialPage by remember { mutableStateOf<Int?>(null) }
    var showKeyDialog by remember { mutableStateOf(false) }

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
    if (openBookPage != null) {
        BusinessBookScreen(
            initialPage = openBookPage,
            settings = accountSettings,
            invoiceCount = invoices.size,
            payoutStatus = payoutStatus,
            isPayoutLoading = isPayoutLoading,
            payoutError = payoutError,
            payoutSuccessMessage = payoutSuccessMessage,
            isPayoutBackendConfigured = viewModel.isPayoutBackendConfigured,
            hasSavedBackendKey = hasBackendKey,
            supportedCountries = viewModel.supportedPayoutCountries,
            supportedCurrencies = viewModel.supportedIbanCurrencies,
            normalizeIban = viewModel::normalizeIban,
            formatIbanDisplay = viewModel::formatIbanDisplay,
            isValidIban = viewModel::isValidIban,
            defaultCurrencyForIban = viewModel::defaultCurrencyForIban,
            onNavigateBack = { bookInitialPage = null },
            onRefreshPayout = { viewModel.refreshPayoutStatus() },
            onClearPayoutFeedback = { viewModel.clearPayoutFeedback() },
            onStartOnboarding = { country, email ->
                viewModel.startPayoutOnboarding(context, country, email)
            },
            onOpenDashboard = { viewModel.openPayoutDashboard(context) },
            onLinkIbanWithAdminKey = { adminKey, iban, holderName, currency, holderType, onSuccess ->
                viewModel.configureAndLinkIbanWithAdminKey(
                    adminApiKey = adminKey,
                    iban = iban,
                    accountHolderName = holderName,
                    currency = currency,
                    accountHolderType = holderType,
                    onSuccess = onSuccess
                )
            },
            onLinkIbanWithSavedKey = { iban, holderName, currency, holderType, onSuccess ->
                viewModel.linkIbanPayoutDestination(
                    iban = iban,
                    accountHolderName = holderName,
                    currency = currency,
                    accountHolderType = holderType,
                    onSuccess = onSuccess
                )
            },
            onSaveAccountProfile = { company, owner, email, currency, accepted ->
                viewModel.saveAccountProfile(company, owner, email, currency, accepted)
            },
            onThemeModeChange = { viewModel.updateThemeMode(it) },
            onSaveGoogleFormUrl = { viewModel.saveGoogleFormUrl(it) },
            onOpenGoogleForm = { viewModel.openGoogleForm(context, it) },
            onShareGoogleForm = { viewModel.shareGoogleForm(context, it) }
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
                            bookInitialPage = 1 // Account Settings chapter
                        },
                        modifier = Modifier.testTag("topbar_book_hub_button")
                    ) {
                        Icon(
                            imageVector = Icons.Default.MenuBook,
                            contentDescription = "Open Setup Book: Payout, Account, Form & Docs",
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
                    icon = { Icon(imageVector = Icons.Default.ReceiptLong, contentDescription = "Invoices") },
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
                        bookInitialPage = 0 // Payout chapter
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
            onRecordPayment = { amount, method ->
                viewModel.recordManualPayment(inv, amount, method)
            },
            onPayWithStripe = {
                if (BackendAuth.current.isBlank()) {
                    showKeyDialog = true
                } else {
                    viewModel.openStripeCheckout(context, inv)
                }
            }
        )
    }

    // Create Invoice Dialog
    if (showCreateInvoiceDialog) {
        CreateInvoiceDialog(
            clients = clients,
            products = products,
            onDismiss = { showCreateInvoiceDialog = false },
            onCreateInvoice = { client, dueDateDays, items, isRecurring, recurringInterval, notes ->
                viewModel.createInvoice(client, dueDateDays, items, isRecurring, recurringInterval, notes)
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
            onDismiss = { showCreateProductDialog = false },
            onAddProduct = { title, desc, price, unitType, tax ->
                viewModel.addProduct(title, desc, price, unitType, tax)
            }
        )
    }

    // Create Rule Dialog
    if (showCreateRuleDialog) {
        CreateRuleDialog(
            clients = clients,
            onDismiss = { showCreateRuleDialog = false },
            onAddRule = { client, serviceTitle, amount, frequency, autoCharge ->
                viewModel.addAutomatedRule(client, serviceTitle, amount, frequency, autoCharge)
            }
        )
    }

    // Runtime Backend API Key Dialog (ADMIN_API_KEY)
    if (showKeyDialog) {
        BackendKeyDialog(
            onDismiss = {
                showKeyDialog = false
            },
            onSave = {
                viewModel.saveBackendKey(it)
                showKeyDialog = false
                if (bookInitialPage != null && viewModel.isPayoutBackendConfigured) {
                    viewModel.refreshPayoutStatus()
                }
            }
        )
    }
}
