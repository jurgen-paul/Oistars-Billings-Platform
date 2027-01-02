package com.example.ui.viewmodel

import android.app.Application
import android.content.Context
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.BuildConfig
import com.example.data.local.AppDatabase
import com.example.data.model.*
import com.example.data.repository.AccountSettings
import com.example.data.repository.AccountSettingsRepository
import com.example.data.repository.BillingRepository
import com.example.data.repository.PaymentRecordResult
import com.example.data.repository.PayoutRepository
import com.example.data.repository.PayoutResult
import com.example.data.repository.StripePayoutRepository
import com.example.data.repository.ThemeMode
import com.example.util.BackendAuth
import com.example.util.BackendHealth
import com.example.util.BackupExporter
import com.example.util.BalancesClient
import com.example.util.BalancesSnapshot
import com.example.util.BillingIntervals
import com.example.util.GoogleFormHelper
import com.example.util.LineCalculationInput
import com.example.util.Money
import com.example.util.PayoutStatus
import com.example.util.PontoAccount
import com.example.util.PontoClient
import com.example.util.PontoStatus
import com.example.util.PontoTransaction
import com.example.util.StripeCheckoutClient
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.UUID

data class BillingMetrics(
    val totalRevenueByCurrency: Map<String, Long> = emptyMap(),
    val outstandingByCurrency: Map<String, Long> = emptyMap(),
    val overdueByCurrency: Map<String, Long> = emptyMap(),
    val mrrByCurrency: Map<String, Long> = emptyMap(),
    val displayCurrency: String = "USD",
    val paidCount: Int = 0,
    val pendingCount: Int = 0,
    val overdueCount: Int = 0
)

class BillingViewModel(application: Application) : AndroidViewModel(application) {

    private val repository: BillingRepository
    private val payoutRepository: PayoutRepository = StripePayoutRepository(application)
    private val accountSettingsRepository = AccountSettingsRepository(application)

    private val _searchQuery = MutableStateFlow("")
    val searchQuery: StateFlow<String> = _searchQuery.asStateFlow()

    private val _statusFilter = MutableStateFlow("All")
    val statusFilter: StateFlow<String> = _statusFilter.asStateFlow()

    private val _isGenerating = MutableStateFlow(false)
    val isGenerating: StateFlow<Boolean> = _isGenerating.asStateFlow()

    private val _toastMessage = MutableStateFlow<String?>(null)
    val toastMessage: StateFlow<String?> = _toastMessage.asStateFlow()

    private val _selectedInvoice = MutableStateFlow<Invoice?>(null)
    val selectedInvoice: StateFlow<Invoice?> = _selectedInvoice.asStateFlow()

    private val _selectedClientForDetail = MutableStateFlow<Client?>(null)
    val selectedClientForDetail: StateFlow<Client?> = _selectedClientForDetail.asStateFlow()

    private val _payoutStatus = MutableStateFlow<PayoutStatus?>(null)
    val payoutStatus: StateFlow<PayoutStatus?> = _payoutStatus.asStateFlow()

    private val _isPayoutLoading = MutableStateFlow(false)
    val isPayoutLoading: StateFlow<Boolean> = _isPayoutLoading.asStateFlow()

    private val _payoutError = MutableStateFlow<String?>(null)
    val payoutError: StateFlow<String?> = _payoutError.asStateFlow()

    private val _payoutSuccessMessage = MutableStateFlow<String?>(null)
    val payoutSuccessMessage: StateFlow<String?> = _payoutSuccessMessage.asStateFlow()

    private val _balancesSnapshot = MutableStateFlow<BalancesSnapshot?>(null)
    val balancesSnapshot: StateFlow<BalancesSnapshot?> = _balancesSnapshot.asStateFlow()

    private val _isBalancesLoading = MutableStateFlow(false)
    val isBalancesLoading: StateFlow<Boolean> = _isBalancesLoading.asStateFlow()

    private val _balancesError = MutableStateFlow<String?>(null)
    val balancesError: StateFlow<String?> = _balancesError.asStateFlow()

    private val _pontoStatus = MutableStateFlow<PontoStatus?>(null)
    val pontoStatus: StateFlow<PontoStatus?> = _pontoStatus.asStateFlow()

    private val _pontoAccounts = MutableStateFlow<List<PontoAccount>>(emptyList())
    val pontoAccounts: StateFlow<List<PontoAccount>> = _pontoAccounts.asStateFlow()

    private val _selectedPontoAccountId = MutableStateFlow<String?>(null)
    val selectedPontoAccountId: StateFlow<String?> = _selectedPontoAccountId.asStateFlow()

    private val _pontoTransactions = MutableStateFlow<List<PontoTransaction>>(emptyList())
    val pontoTransactions: StateFlow<List<PontoTransaction>> = _pontoTransactions.asStateFlow()

    private val _pontoNextCursor = MutableStateFlow<String?>(null)
    val pontoHasMoreTransactions: StateFlow<Boolean> = _pontoNextCursor
        .map { !it.isNullOrBlank() }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), false)

    private val _isPontoLoadingAccounts = MutableStateFlow(false)
    val isPontoLoadingAccounts: StateFlow<Boolean> = _isPontoLoadingAccounts.asStateFlow()

    private val _isPontoLoadingTransactions = MutableStateFlow(false)
    val isPontoLoadingTransactions: StateFlow<Boolean> = _isPontoLoadingTransactions.asStateFlow()

    private val _isPontoSyncing = MutableStateFlow(false)
    val isPontoSyncing: StateFlow<Boolean> = _isPontoSyncing.asStateFlow()

    private val _pontoError = MutableStateFlow<String?>(null)
    val pontoError: StateFlow<String?> = _pontoError.asStateFlow()

    private val _pontoSuccessMessage = MutableStateFlow<String?>(null)
    val pontoSuccessMessage: StateFlow<String?> = _pontoSuccessMessage.asStateFlow()

    private val _hasBackendKey = MutableStateFlow(BackendAuth.key(application).orEmpty().isNotBlank())
    val hasBackendKey: StateFlow<Boolean> = _hasBackendKey.asStateFlow()

    private val _backendUrl = MutableStateFlow(
        BackendAuth.backendUrl(application).orEmpty().ifBlank { StripeCheckoutClient.currentDisplayUrl() }
    )
    val backendUrl: StateFlow<String> = _backendUrl.asStateFlow()

    private val _isBackendConfigured = MutableStateFlow(false)
    val isBackendConfigured: StateFlow<Boolean> = _isBackendConfigured.asStateFlow()

    val accountSettings: StateFlow<AccountSettings> = accountSettingsRepository.settings
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), AccountSettings())

    init {
        BackendAuth.current = BackendAuth.key(application).orEmpty()
        BackendAuth.currentBackendUrl = BackendAuth.backendUrl(application).orEmpty()
        _backendUrl.value = StripeCheckoutClient.currentDisplayUrl()
        _isBackendConfigured.value = StripeCheckoutClient.isConfigured()
        val db = AppDatabase.getDatabase(application)
        repository = BillingRepository(
            database = db,
            clientDao = db.clientDao(),
            productDao = db.productDao(),
            invoiceDao = db.invoiceDao(),
            invoiceItemDao = db.invoiceItemDao(),
            paymentDao = db.paymentDao(),
            billingRuleDao = db.billingRuleDao()
        )

        // One-time sample data seed guarded by DataStore flag
        viewModelScope.launch {
            val currentSettings = accountSettingsRepository.settings.first()
            if (!currentSettings.hasSeededSampleData) {
                repository.seedInitialDataIfEmpty()
                accountSettingsRepository.markSampleDataSeeded()
            }
        }

        // Auto-load live balances if configured & key is present
        if (BalancesClient.isConfigured() && BackendAuth.current.isNotBlank()) {
            refreshBalances()
        }
    }

    val clients: StateFlow<List<Client>> = repository.allClients
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val products: StateFlow<List<ProductService>> = repository.allProducts
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val invoices: StateFlow<List<Invoice>> = repository.allInvoices
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val payments: StateFlow<List<PaymentTransaction>> = repository.allPayments
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val rules: StateFlow<List<AutomatedBillingRule>> = repository.allRules
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val isBalancesBackendConfigured: Boolean
        get() = BalancesClient.isConfigured()

    fun refreshBalances() {
        viewModelScope.launch {
            _isBalancesLoading.value = true
            _balancesError.value = null
            BalancesClient.fetchBalances()
                .onSuccess { snapshot ->
                    _balancesSnapshot.value = snapshot
                }
                .onFailure { err ->
                    if (err.message == StripePayoutRepository.INVALID_API_KEY_MESSAGE) {
                        payoutRepository.clearCachedBackendKey()
                        _hasBackendKey.value = false
                    }
                    _balancesError.value = err.message ?: "Unable to fetch live balances."
                }
            _isBalancesLoading.value = false
        }
    }

    fun clearPontoFeedback() {
        _pontoError.value = null
        _pontoSuccessMessage.value = null
    }

    private fun handlePontoFailure(err: Throwable, fallback: String) {
        if (err.message == StripePayoutRepository.INVALID_API_KEY_MESSAGE) {
            payoutRepository.clearCachedBackendKey()
            _hasBackendKey.value = false
        }
        _pontoError.value = err.message ?: fallback
    }

    fun loadPontoData() {
        viewModelScope.launch {
            _isPontoLoadingAccounts.value = true
            _pontoError.value = null
            val statusResult = PontoClient.fetchStatus()
            statusResult
                .onSuccess { status ->
                    _pontoStatus.value = status
                    if (!status.configured) {
                        _pontoAccounts.value = emptyList()
                        _pontoTransactions.value = emptyList()
                        _pontoNextCursor.value = null
                        _isPontoLoadingAccounts.value = false
                        return@launch
                    }
                    if (!status.ok && !status.error.isNullOrBlank()) {
                        _pontoError.value = status.error
                        _isPontoLoadingAccounts.value = false
                        return@launch
                    }
                }
                .onFailure { err ->
                    handlePontoFailure(err, "Unable to check Ponto connection status.")
                    _isPontoLoadingAccounts.value = false
                    return@launch
                }

            PontoClient.fetchAccounts()
                .onSuccess { list ->
                    _pontoAccounts.value = list
                    val targetId = _selectedPontoAccountId.value
                        ?.takeIf { id -> list.any { it.id == id } }
                        ?: list.firstOrNull()?.id
                    _selectedPontoAccountId.value = targetId
                    if (targetId != null) {
                        loadPontoTransactions(targetId, reset = true)
                    } else {
                        _pontoTransactions.value = emptyList()
                        _pontoNextCursor.value = null
                    }
                }
                .onFailure { err ->
                    handlePontoFailure(err, "Unable to load Ponto accounts.")
                }
            _isPontoLoadingAccounts.value = false
        }
    }

    fun selectPontoAccount(accountId: String) {
        if (_selectedPontoAccountId.value == accountId && _pontoTransactions.value.isNotEmpty()) return
        _selectedPontoAccountId.value = accountId
        _pontoError.value = null
        loadPontoTransactions(accountId, reset = true)
    }

    fun loadMorePontoTransactions() {
        val accountId = _selectedPontoAccountId.value ?: return
        val cursor = _pontoNextCursor.value ?: return
        if (_isPontoLoadingTransactions.value) return
        loadPontoTransactions(accountId, reset = false, cursor = cursor)
    }

    private fun loadPontoTransactions(accountId: String, reset: Boolean, cursor: String? = null) {
        viewModelScope.launch {
            _isPontoLoadingTransactions.value = true
            if (reset) {
                _pontoTransactions.value = emptyList()
                _pontoNextCursor.value = null
            }
            PontoClient.fetchTransactions(accountId = accountId, limit = 50, after = cursor)
                .onSuccess { page ->
                    if (_selectedPontoAccountId.value == accountId) {
                        _pontoTransactions.value = if (reset) {
                            page.transactions
                        } else {
                            (_pontoTransactions.value + page.transactions).distinctBy { it.id }
                        }
                        _pontoNextCursor.value = page.nextCursor
                    }
                }
                .onFailure { err ->
                    handlePontoFailure(err, "Unable to load Ponto transactions.")
                }
            _isPontoLoadingTransactions.value = false
        }
    }

    fun syncSelectedPontoAccount() {
        val accountId = _selectedPontoAccountId.value ?: return
        viewModelScope.launch {
            _isPontoSyncing.value = true
            _pontoError.value = null
            _pontoSuccessMessage.value = null
            PontoClient.triggerSync(accountId, PontoClient.SUBTYPE_TRANSACTIONS)
                .onSuccess { initialSync ->
                    var currentSync = initialSync
                    var attempts = 0
                    while (currentSync.status.equals("pending", ignoreCase = true) && attempts < 4 && currentSync.id.isNotBlank()) {
                        delay(1500)
                        attempts++
                        PontoClient.fetchSyncStatus(currentSync.id).onSuccess { updated ->
                            currentSync = updated
                        }
                    }
                    when {
                        currentSync.status.equals("error", ignoreCase = true) -> {
                            val detail = currentSync.errors.firstOrNull()?.detail
                                ?: "Bank synchronization reported an error."
                            _pontoError.value = detail
                        }
                        currentSync.status.equals("success", ignoreCase = true) -> {
                            _pontoSuccessMessage.value = "Bank account synced from Ponto."
                            loadPontoData()
                            refreshBalances()
                        }
                        else -> {
                            _pontoSuccessMessage.value = "Sync started with Ponto (${currentSync.status}). Pull refresh shortly for updates."
                            loadPontoTransactions(accountId, reset = true)
                        }
                    }
                }
                .onFailure { err ->
                    handlePontoFailure(err, "Unable to start Ponto bank sync.")
                }
            _isPontoSyncing.value = false
        }
    }

    fun reconcilePontoTransaction(transaction: PontoTransaction, invoice: Invoice) {
        viewModelScope.launch {
            if (transaction.amountMinor <= 0L) {
                _pontoError.value = "Only incoming transactions can be matched to invoices."
                return@launch
            }
            val ref = PontoClient.paymentReferenceFor(transaction)
            val details = buildString {
                append("Matched via Ponto Connect")
                transaction.counterpartName?.let { append(" • $it") }
                if (transaction.counterpartIbanLast4.isNotBlank()) {
                    append(" (•••• ${transaction.counterpartIbanLast4})")
                }
            }
            val payment = PaymentTransaction(
                transactionRef = ref,
                invoiceId = invoice.id,
                invoiceNumber = invoice.invoiceNumber,
                clientName = invoice.clientName,
                currency = Money.normalizeCurrency(transaction.currency),
                amountMinor = transaction.amountMinor,
                paymentMethod = "Bank Transfer (Ponto)",
                status = "Succeeded",
                timestamp = System.currentTimeMillis(),
                gatewayLog = details
            )
            when (val result = repository.recordPayment(payment)) {
                is PaymentRecordResult.Recorded -> {
                    val msg = "Matched ${Money.format(transaction.amountMinor, transaction.currency)} to ${invoice.invoiceNumber}!"
                    _pontoSuccessMessage.value = msg
                    _toastMessage.value = msg
                }
                PaymentRecordResult.DuplicateIgnored -> {
                    _pontoSuccessMessage.value = "This Ponto transaction is already matched."
                }
                is PaymentRecordResult.ExceedsBalance -> {
                    _pontoError.value = "Transaction exceeds remaining balance (${Money.format(result.remainingMinor, invoice.currency)})."
                }
                PaymentRecordResult.InvalidAmount -> {
                    _pontoError.value = "Transaction amount is invalid."
                }
                PaymentRecordResult.InvoiceNotFound -> {
                    _pontoError.value = "Invoice could not be found."
                }
            }
        }
    }

    fun saveAccountProfile(
        companyName: String,
        ownerName: String,
        ownerEmail: String,
        defaultCurrency: String,
        acceptedTerms: Boolean
    ) {
        viewModelScope.launch {
            accountSettingsRepository.saveProfile(
                companyName = companyName,
                ownerName = ownerName,
                ownerEmail = ownerEmail,
                defaultCurrency = defaultCurrency,
                acceptedTerms = acceptedTerms
            )
            _toastMessage.value = "Account settings saved."
        }
    }

    fun updateThemeMode(mode: ThemeMode) {
        viewModelScope.launch {
            accountSettingsRepository.updateThemeMode(mode)
        }
    }

    fun saveGoogleFormUrl(url: String) {
        viewModelScope.launch {
            val trimmed = url.trim()
            if (trimmed.isNotEmpty() && !GoogleFormHelper.isValidGoogleFormUrl(trimmed)) {
                _toastMessage.value = "Enter a valid https://docs.google.com/forms/... or https://forms.gle/... link."
                return@launch
            }
            accountSettingsRepository.saveGoogleFormUrl(trimmed)
            _toastMessage.value = if (trimmed.isEmpty()) "Google Form link removed." else "Google Form link saved."
        }
    }

    fun openGoogleForm(context: Context, url: String) {
        GoogleFormHelper.openForm(context, url)
            .onFailure { _toastMessage.value = it.message ?: "Unable to open Google Form." }
    }

    fun shareGoogleForm(context: Context, url: String) {
        GoogleFormHelper.shareFormLink(context, url, accountSettings.value.companyName)
            .onFailure { _toastMessage.value = it.message ?: "Unable to share Google Form." }
    }

    val isPayoutBackendConfigured: Boolean
        get() = payoutRepository.isBackendConfigured()

    val supportedPayoutCountries: List<String>
        get() = payoutRepository.supportedPayoutCountries()

    val supportedIbanCurrencies: List<String>
        get() = payoutRepository.supportedIbanCurrencies()

    fun normalizeIban(raw: String): String = payoutRepository.normalizeIban(raw)
    fun formatIbanDisplay(raw: String): String = payoutRepository.formatIbanDisplay(raw)
    fun isValidIban(raw: String): Boolean = payoutRepository.isValidIban(raw)
    fun defaultCurrencyForIban(raw: String): String = payoutRepository.defaultCurrencyForIban(raw)
    fun allowedCurrenciesForIban(raw: String): List<String> = payoutRepository.allowedCurrenciesForIban(raw)

    fun clearPayoutSuccess() {
        _payoutSuccessMessage.value = null
    }

    fun clearPayoutFeedback() {
        _payoutError.value = null
        _payoutSuccessMessage.value = null
    }

    fun selectClientForDetail(client: Client?) {
        _selectedClientForDetail.value = client
    }

    @OptIn(ExperimentalCoroutinesApi::class)
    val selectedInvoiceItems: StateFlow<List<InvoiceItem>> = _selectedInvoice
        .flatMapLatest { inv ->
            if (inv != null) repository.getInvoiceItems(inv.id)
            else flowOf(emptyList())
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val filteredInvoices: StateFlow<List<Invoice>> = combine(
        invoices,
        _searchQuery,
        _statusFilter
    ) { list, query, filter ->
        list.filter { invoice ->
            val matchesSearch = query.isBlank() ||
                invoice.invoiceNumber.contains(query, ignoreCase = true) ||
                invoice.clientName.contains(query, ignoreCase = true) ||
                invoice.clientEmail.contains(query, ignoreCase = true)

            val matchesFilter = when (filter) {
                "All" -> true
                "Draft" -> invoice.status == "Draft"
                "Sent" -> invoice.status == "Sent"
                "Paid" -> invoice.status == "Paid"
                "Overdue" -> invoice.status == "Overdue"
                "Recurring" -> invoice.isRecurring
                else -> true
            }

            matchesSearch && matchesFilter
        }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val metrics: StateFlow<BillingMetrics> = combine(invoices, rules, accountSettings) { invList, ruleList, settings ->
        val totalRev = linkedMapOf<String, Long>()
        val outstanding = linkedMapOf<String, Long>()
        val overdue = linkedMapOf<String, Long>()
        var paidCount = 0
        var pendingCount = 0
        var overdueCount = 0

        for (inv in invList) {
            val code = Money.normalizeCurrency(inv.currency)
            val remaining = (inv.totalAmountMinor - inv.amountPaidMinor).coerceAtLeast(0L)
            when (inv.status) {
                "Paid" -> {
                    totalRev[code] = (totalRev[code] ?: 0L) + inv.totalAmountMinor
                    paidCount++
                }
                "Sent", "Processing", "Draft" -> {
                    if (remaining > 0L) {
                        outstanding[code] = (outstanding[code] ?: 0L) + remaining
                    }
                    pendingCount++
                }
                "Overdue" -> {
                    if (remaining > 0L) {
                        overdue[code] = (overdue[code] ?: 0L) + remaining
                        outstanding[code] = (outstanding[code] ?: 0L) + remaining
                    }
                    overdueCount++
                }
            }
        }

        val mrr = linkedMapOf<String, Long>()
        for (rule in ruleList) {
            if (rule.isActive) {
                val code = Money.normalizeCurrency(rule.currency)
                val monthlyEq = BillingIntervals.monthlyEquivalentMinor(rule.amountMinor, rule.frequency)
                mrr[code] = (mrr[code] ?: 0L) + monthlyEq
            }
        }

        BillingMetrics(
            totalRevenueByCurrency = totalRev,
            outstandingByCurrency = outstanding,
            overdueByCurrency = overdue,
            mrrByCurrency = mrr,
            displayCurrency = Money.normalizeCurrency(settings.defaultCurrency),
            paidCount = paidCount,
            pendingCount = pendingCount,
            overdueCount = overdueCount
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), BillingMetrics())

    fun setSearchQuery(query: String) {
        _searchQuery.value = query
    }

    fun setStatusFilter(filter: String) {
        _statusFilter.value = filter
    }

    fun selectInvoice(invoice: Invoice?) {
        _selectedInvoice.value = invoice
    }

    fun saveBackendKey(key: String) {
        payoutRepository.saveBackendKey(key)
        _hasBackendKey.value = payoutRepository.hasBackendKey()
        if (_payoutError.value == StripePayoutRepository.INVALID_API_KEY_MESSAGE) {
            _payoutError.value = null
        }
        if (_balancesError.value == StripePayoutRepository.INVALID_API_KEY_MESSAGE) {
            _balancesError.value = null
        }
        if (BalancesClient.isConfigured() && _hasBackendKey.value) {
            refreshBalances()
        }
    }

    fun saveBackendConfig(url: String, apiKey: String) {
        val cleanedUrl = url.trim().trimEnd('/')
        BackendAuth.saveBackendUrl(getApplication(), cleanedUrl)
        BackendAuth.currentBackendUrl = cleanedUrl
        _backendUrl.value = StripeCheckoutClient.currentDisplayUrl()
        _isBackendConfigured.value = StripeCheckoutClient.isConfigured()

        val trimmedKey = apiKey.trim()
        if (trimmedKey.length >= StripePayoutRepository.MIN_ADMIN_KEY_LENGTH) {
            payoutRepository.saveBackendKey(trimmedKey)
            _hasBackendKey.value = payoutRepository.hasBackendKey()
        }
        if (_payoutError.value == StripePayoutRepository.INVALID_API_KEY_MESSAGE) {
            _payoutError.value = null
        }
        if (_balancesError.value == StripePayoutRepository.INVALID_API_KEY_MESSAGE) {
            _balancesError.value = null
        }
        _toastMessage.value = if (_isBackendConfigured.value) {
            "Checkout backend URL saved."
        } else {
            "Backend URL cleared or invalid."
        }
        if (_isBackendConfigured.value && _hasBackendKey.value) {
            refreshBalances()
        }
    }

    fun testBackendUrl(url: String, onResult: (Result<BackendHealth>) -> Unit) {
        viewModelScope.launch {
            onResult(StripeCheckoutClient.checkHealth(url))
        }
    }

    fun clearToast() {
        _toastMessage.value = null
    }

    fun triggerAutoBilling() {
        viewModelScope.launch {
            _isGenerating.value = true
            try {
                val count = repository.triggerAutomatedInvoiceGeneration()
                _toastMessage.value = "Automated engine generated $count invoices & processed auto-debits!"
            } catch (e: Exception) {
                _toastMessage.value = "Error triggering auto-billing: ${e.localizedMessage}"
            } finally {
                _isGenerating.value = false
            }
        }
    }

    fun createInvoice(
        client: Client,
        dueDateDays: Int,
        lineInputs: List<LineCalculationInput>,
        discountAmountMinor: Long = 0L,
        isRecurring: Boolean,
        recurringInterval: String,
        notes: String
    ) {
        viewModelScope.launch {
            try {
                val created = repository.createInvoiceForClient(
                    client = client,
                    dueDateDays = dueDateDays,
                    lineInputs = lineInputs,
                    discountAmountMinor = discountAmountMinor,
                    isRecurring = isRecurring,
                    recurringInterval = recurringInterval,
                    notes = notes
                )
                _toastMessage.value = "Invoice ${created.invoiceNumber} created for ${created.clientName}!"
            } catch (e: Exception) {
                _toastMessage.value = "Failed to create invoice: ${e.localizedMessage}"
            }
        }
    }

    fun recordManualPayment(invoice: Invoice, amountMinor: Long, method: String) {
        viewModelScope.launch {
            val payment = PaymentTransaction(
                transactionRef = "TXN-${UUID.randomUUID().toString().replace("-", "").take(10).uppercase()}",
                invoiceId = invoice.id,
                invoiceNumber = invoice.invoiceNumber,
                clientName = invoice.clientName,
                currency = invoice.currency,
                amountMinor = amountMinor,
                paymentMethod = method,
                status = "Succeeded",
                timestamp = System.currentTimeMillis(),
                gatewayLog = "Payment recorded manually via Oistars Billing Console"
            )
            when (val result = repository.recordPayment(payment)) {
                is PaymentRecordResult.Recorded -> {
                    _toastMessage.value = "Payment of ${Money.format(amountMinor, invoice.currency)} recorded for ${invoice.invoiceNumber}!"
                }
                is PaymentRecordResult.ExceedsBalance -> {
                    _toastMessage.value = "Amount exceeds remaining balance (${Money.format(result.remainingMinor, invoice.currency)})."
                }
                PaymentRecordResult.DuplicateIgnored -> {
                    _toastMessage.value = "Duplicate payment reference ignored."
                }
                PaymentRecordResult.InvalidAmount -> {
                    _toastMessage.value = "Enter a valid positive payment amount."
                }
                PaymentRecordResult.InvoiceNotFound -> {
                    _toastMessage.value = "Invoice not found."
                }
            }
        }
    }

    fun openStripeCheckout(context: Context, invoice: Invoice) {
        viewModelScope.launch {
            val currency = Money.normalizeCurrency(invoice.currency)
            StripeCheckoutClient.launchCheckout(context, invoice, currency)
                .onSuccess { result ->
                    if (result.paid) {
                        val sessionRef = result.sessionId?.takeIf { it.isNotBlank() }
                            ?: "STRIPE-${invoice.invoiceNumber}"
                        val remaining = (invoice.totalAmountMinor - invoice.amountPaidMinor).coerceAtLeast(0L)
                        val recordResult = repository.recordPayment(
                            PaymentTransaction(
                                transactionRef = sessionRef,
                                invoiceId = invoice.id,
                                invoiceNumber = invoice.invoiceNumber,
                                clientName = invoice.clientName,
                                currency = currency,
                                amountMinor = remaining,
                                paymentMethod = "Stripe Checkout",
                                status = "Succeeded",
                                gatewayLog = "Confirmed by signed Stripe webhook"
                            )
                        )
                        _selectedInvoice.value = null
                        _toastMessage.value = when (recordResult) {
                            PaymentRecordResult.DuplicateIgnored -> "${invoice.invoiceNumber} was already recorded as paid."
                            else -> "${invoice.invoiceNumber} is paid."
                        }
                    }
                }
                .onFailure {
                    if (it.message == StripePayoutRepository.INVALID_API_KEY_MESSAGE) {
                        payoutRepository.clearCachedBackendKey()
                        _hasBackendKey.value = false
                    }
                    _toastMessage.value = it.message ?: "Unable to launch Stripe Checkout."
                }
        }
    }

    fun createPaymentLinkForQr(invoice: Invoice, onReady: (String) -> Unit) {
        viewModelScope.launch {
            val currency = Money.normalizeCurrency(invoice.currency)
            StripeCheckoutClient.createPaymentLink(invoice, currency)
                .onSuccess { link ->
                    if (link.paid) {
                        val sessionRef = link.sessionId?.takeIf { it.isNotBlank() }
                            ?: "STRIPE-${invoice.invoiceNumber}"
                        val remaining = (invoice.totalAmountMinor - invoice.amountPaidMinor).coerceAtLeast(0L)
                        repository.recordPayment(
                            PaymentTransaction(
                                transactionRef = sessionRef,
                                invoiceId = invoice.id,
                                invoiceNumber = invoice.invoiceNumber,
                                clientName = invoice.clientName,
                                currency = currency,
                                amountMinor = remaining,
                                paymentMethod = "Stripe Checkout",
                                status = "Succeeded",
                                gatewayLog = "Confirmed by signed Stripe webhook"
                            )
                        )
                        _selectedInvoice.value = null
                        _toastMessage.value = "${invoice.invoiceNumber} is already paid."
                    } else {
                        val url = link.url
                        if (url.isNullOrBlank()) {
                            _toastMessage.value = "Unable to generate payment link."
                        } else {
                            onReady(url)
                        }
                    }
                }
                .onFailure {
                    if (it.message == StripePayoutRepository.INVALID_API_KEY_MESSAGE) {
                        payoutRepository.clearCachedBackendKey()
                        _hasBackendKey.value = false
                    }
                    _toastMessage.value = it.message ?: "Unable to create payment link."
                }
        }
    }

    fun exportJsonBackupToUri(context: Context, uri: Uri) {
        viewModelScope.launch {
            runCatching {
                val snapshot = repository.exportBackupSnapshot()
                val json = BackupExporter.exportJson(snapshot)
                withContext(Dispatchers.IO) {
                    context.contentResolver.openOutputStream(uri)?.use { stream ->
                        stream.write(json.toByteArray(Charsets.UTF_8))
                        stream.flush()
                    } ?: error("Unable to open destination file for writing.")
                }
                snapshot
            }.onSuccess { snapshot ->
                _toastMessage.value =
                    "JSON backup saved (${snapshot.invoices.size} invoices, ${snapshot.clients.size} clients)."
            }.onFailure { err ->
                _toastMessage.value = "Backup export failed: ${err.localizedMessage ?: "unknown error"}"
            }
        }
    }

    fun exportInvoicesCsvToUri(context: Context, uri: Uri) {
        viewModelScope.launch {
            runCatching {
                val list = invoices.value
                val csv = BackupExporter.exportInvoicesCsv(list)
                withContext(Dispatchers.IO) {
                    context.contentResolver.openOutputStream(uri)?.use { stream ->
                        stream.write(csv.toByteArray(Charsets.UTF_8))
                        stream.flush()
                    } ?: error("Unable to open CSV file for writing.")
                }
                list.size
            }.onSuccess { count ->
                _toastMessage.value = "CSV ledger exported ($count invoices)."
            }.onFailure { err ->
                _toastMessage.value = "CSV export failed: ${err.localizedMessage ?: "unknown error"}"
            }
        }
    }

    fun restoreJsonBackupFromUri(context: Context, uri: Uri) {
        viewModelScope.launch {
            runCatching {
                val raw = withContext(Dispatchers.IO) {
                    context.contentResolver.openInputStream(uri)?.bufferedReader(Charsets.UTF_8)?.use {
                        it.readText()
                    } ?: error("Unable to open selected backup file.")
                }
                val snapshot = BackupExporter.parseAndValidateJson(raw).getOrThrow()
                repository.restoreBackupSnapshot(snapshot)
            }.onSuccess { summary ->
                val addedTotal = summary.clientsAdded + summary.productsAdded +
                    summary.invoicesAdded + summary.paymentsAdded + summary.rulesAdded
                _toastMessage.value = if (addedTotal == 0 && summary.skippedDuplicates > 0) {
                    "Backup verified — all ${summary.skippedDuplicates} records already exist."
                } else {
                    "Restored ${summary.invoicesAdded} invoices, ${summary.clientsAdded} clients, " +
                        "${summary.paymentsAdded} payments (${summary.skippedDuplicates} skipped)."
                }
            }.onFailure { err ->
                _toastMessage.value = "Restore failed: ${err.message ?: "invalid backup file"}"
            }
        }
    }

    fun refreshPayoutStatus() {
        viewModelScope.launch {
            _isPayoutLoading.value = true
            _payoutError.value = null
            when (val result = payoutRepository.fetchPayoutStatus()) {
                is PayoutResult.Success -> _payoutStatus.value = result.data
                is PayoutResult.Failure -> {
                    if (result.isAuthError) _hasBackendKey.value = false
                    _payoutError.value = result.message
                }
            }
            _isPayoutLoading.value = false
        }
    }

    fun startPayoutOnboarding(context: Context, country: String, email: String?) {
        val safeEmail = email?.trim()?.takeIf { it.isNotEmpty() }
            ?: accountSettings.value.ownerEmail.trim().ifBlank { StripePayoutRepository.DEFAULT_OWNER_EMAIL }
        viewModelScope.launch {
            _isPayoutLoading.value = true
            _payoutError.value = null
            when (val result = payoutRepository.createOnboardingLink(country, safeEmail)) {
                is PayoutResult.Success -> {
                    when (val openResult = payoutRepository.openStripeHostedUrl(context, result.data)) {
                        is PayoutResult.Success -> Unit
                        is PayoutResult.Failure -> {
                            _payoutError.value = openResult.message
                            _toastMessage.value = openResult.message
                        }
                    }
                }
                is PayoutResult.Failure -> {
                    if (result.isAuthError) _hasBackendKey.value = false
                    _payoutError.value = result.message
                    _toastMessage.value = result.message
                }
            }
            _isPayoutLoading.value = false
        }
    }

    fun openPayoutDashboard(context: Context) {
        viewModelScope.launch {
            _isPayoutLoading.value = true
            _payoutError.value = null
            when (val result = payoutRepository.createDashboardLink()) {
                is PayoutResult.Success -> {
                    when (val openResult = payoutRepository.openStripeHostedUrl(context, result.data)) {
                        is PayoutResult.Success -> Unit
                        is PayoutResult.Failure -> {
                            _payoutError.value = openResult.message
                            _toastMessage.value = openResult.message
                        }
                    }
                }
                is PayoutResult.Failure -> {
                    if (result.isAuthError) _hasBackendKey.value = false
                    _payoutError.value = result.message
                    _toastMessage.value = result.message
                }
            }
            _isPayoutLoading.value = false
        }
    }

    fun linkIbanPayoutDestination(
        iban: String,
        accountHolderName: String,
        currency: String,
        accountHolderType: String,
        ownerEmail: String? = null,
        onSuccess: () -> Unit
    ) {
        val safeEmail = ownerEmail?.trim()?.takeIf { it.isNotEmpty() }
            ?: accountSettings.value.ownerEmail.trim().ifBlank { StripePayoutRepository.DEFAULT_OWNER_EMAIL }
        viewModelScope.launch {
            _isPayoutLoading.value = true
            _payoutError.value = null
            _payoutSuccessMessage.value = null
            when (val result = payoutRepository.linkIbanDestination(
                iban = iban,
                accountHolderName = accountHolderName,
                currency = currency,
                accountHolderType = accountHolderType,
                ownerEmail = safeEmail
            )) {
                is PayoutResult.Success -> {
                    val destination = result.data
                    onSuccess()
                    val suffix = destination.last4?.let { " •••• $it" }.orEmpty()
                    val countryPart = destination.country?.let { " ($it)" }.orEmpty()
                    val msg = "Linked ${destination.label}$suffix • ${destination.currency}$countryPart"
                    _payoutSuccessMessage.value = msg
                    _toastMessage.value = msg
                    val updatedStatus = _payoutStatus.value
                    if (updatedStatus != null) {
                        _payoutStatus.value = updatedStatus.copy(destination = destination)
                    }
                    refreshPayoutStatus()
                }
                is PayoutResult.Failure -> {
                    if (result.isAuthError) {
                        _hasBackendKey.value = false
                    } else if (payoutRepository.hasBackendKey()) {
                        refreshPayoutStatus()
                    }
                    _payoutError.value = result.message
                    _toastMessage.value = result.message
                }
            }
            _isPayoutLoading.value = false
        }
    }

    fun configureAndLinkIbanWithAdminKey(
        adminApiKey: String,
        iban: String,
        accountHolderName: String,
        currency: String,
        accountHolderType: String,
        ownerEmail: String? = null,
        onSuccess: () -> Unit
    ) {
        val safeEmail = ownerEmail?.trim()?.takeIf { it.isNotEmpty() }
            ?: accountSettings.value.ownerEmail.trim().ifBlank { StripePayoutRepository.DEFAULT_OWNER_EMAIL }
        viewModelScope.launch {
            _isPayoutLoading.value = true
            _payoutError.value = null
            _payoutSuccessMessage.value = null
            when (val result = payoutRepository.configureAndLinkIbanWithAdminKey(
                adminApiKey = adminApiKey,
                iban = iban,
                accountHolderName = accountHolderName,
                currency = currency,
                accountHolderType = accountHolderType,
                ownerEmail = safeEmail
            )) {
                is PayoutResult.Success -> {
                    val destination = result.data
                    _hasBackendKey.value = payoutRepository.hasBackendKey()
                    onSuccess()
                    val suffix = destination.last4?.let { " •••• $it" }.orEmpty()
                    val countryPart = destination.country?.let { " ($it)" }.orEmpty()
                    val msg = "Verified key and linked ${destination.label}$suffix • ${destination.currency}$countryPart"
                    _payoutSuccessMessage.value = msg
                    _toastMessage.value = msg
                    val updatedStatus = _payoutStatus.value
                    if (updatedStatus != null) {
                        _payoutStatus.value = updatedStatus.copy(destination = destination)
                    }
                    refreshPayoutStatus()
                    if (BalancesClient.isConfigured()) refreshBalances()
                }
                is PayoutResult.Failure -> {
                    if (!result.isAuthError && payoutRepository.hasBackendKey()) {
                        refreshPayoutStatus()
                    }
                    _payoutError.value = result.message
                    _toastMessage.value = result.message
                }
            }
            _isPayoutLoading.value = false
        }
    }

    /**
     * Debug-only helper to simulate a Stripe webhook payment during local development.
     * No-op in release builds and hidden from release UI.
     */
    fun simulateIncomingWebhookPayment() {
        if (!BuildConfig.DEBUG) return
        viewModelScope.launch {
            val pendingList = invoices.value.filter { it.status == "Sent" || it.status == "Overdue" }
            if (pendingList.isEmpty()) {
                _toastMessage.value = "No pending invoices to settle via webhook simulation."
                return@launch
            }
            val targetInvoice = pendingList.random()
            val remaining = (targetInvoice.totalAmountMinor - targetInvoice.amountPaidMinor).coerceAtLeast(0L)
            if (remaining <= 0L) return@launch

            val payment = PaymentTransaction(
                transactionRef = "STRIPE-HOOK-${UUID.randomUUID().toString().replace("-", "").take(8).uppercase()}",
                invoiceId = targetInvoice.id,
                invoiceNumber = targetInvoice.invoiceNumber,
                clientName = targetInvoice.clientName,
                currency = targetInvoice.currency,
                amountMinor = remaining,
                paymentMethod = "Stripe Test Webhook",
                status = "Succeeded",
                timestamp = System.currentTimeMillis(),
                gatewayLog = "Simulated debug event: invoice.payment_succeeded"
            )
            repository.recordPayment(payment)
            _toastMessage.value = "Webhook simulated! ${targetInvoice.invoiceNumber} paid in full (${Money.format(remaining, targetInvoice.currency)})."
        }
    }

    fun addClient(name: String, company: String, email: String, phone: String, address: String) {
        viewModelScope.launch {
            val newClient = Client(
                name = name.trim(),
                companyName = company.trim(),
                email = email.trim(),
                phone = phone.trim(),
                address = address.trim(),
                currency = accountSettings.value.defaultCurrency
            )
            repository.addClient(newClient)
            _toastMessage.value = "Client '$name' added successfully!"
        }
    }

    fun updateClient(client: Client) {
        viewModelScope.launch {
            repository.updateClient(client)
            if (_selectedClientForDetail.value?.id == client.id) {
                _selectedClientForDetail.value = client
            }
            _toastMessage.value = "Client '${client.name}' details updated!"
        }
    }

    fun deleteClient(client: Client) {
        viewModelScope.launch {
            repository.deleteClient(client)
            if (_selectedClientForDetail.value?.id == client.id) {
                _selectedClientForDetail.value = null
            }
            _toastMessage.value = "Client '${client.name}' deleted."
        }
    }

    fun addProduct(
        title: String,
        description: String,
        unitPriceMinor: Long,
        currency: String,
        unitType: String,
        taxRateBps: Int
    ) {
        viewModelScope.launch {
            val product = ProductService(
                title = title.trim(),
                description = description.trim(),
                unitPriceMinor = unitPriceMinor,
                currency = Money.normalizeCurrency(currency),
                unitType = unitType,
                defaultTaxRateBps = taxRateBps
            )
            repository.addProduct(product)
            _toastMessage.value = "Product '$title' added to catalog!"
        }
    }

    fun addAutomatedRule(
        client: Client,
        serviceTitle: String,
        amountMinor: Long,
        taxRateBps: Int,
        frequency: String,
        autoCharge: Boolean
    ) {
        viewModelScope.launch {
            val rule = AutomatedBillingRule(
                ruleName = "${client.companyName.ifBlank { client.name }} $frequency Billing",
                clientId = client.id,
                clientName = client.companyName.ifBlank { client.name },
                serviceTitle = serviceTitle.trim(),
                currency = Money.normalizeCurrency(client.currency),
                amountMinor = amountMinor,
                taxRateBps = taxRateBps,
                frequency = frequency,
                nextRunDate = System.currentTimeMillis() + BillingIntervals.intervalMillis(frequency),
                isActive = true,
                autoCharge = autoCharge
            )
            repository.addBillingRule(rule)
            _toastMessage.value = "Automated rule created for ${client.name}!"
        }
    }

    fun toggleRuleActive(rule: AutomatedBillingRule) {
        viewModelScope.launch {
            repository.updateBillingRule(rule.copy(isActive = !rule.isActive))
            _toastMessage.value = "Rule '${rule.ruleName}' ${if (!rule.isActive) "activated" else "paused"}."
        }
    }

    fun deleteRule(rule: AutomatedBillingRule) {
        viewModelScope.launch {
            repository.deleteBillingRule(rule)
            _toastMessage.value = "Rule deleted."
        }
    }
}
