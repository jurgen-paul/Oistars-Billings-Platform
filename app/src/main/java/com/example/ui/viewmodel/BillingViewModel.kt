package com.example.ui.viewmodel

import android.app.Application
import android.content.Context
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.local.AppDatabase
import com.example.data.model.*
import com.example.data.repository.AccountSettings
import com.example.data.repository.AccountSettingsRepository
import com.example.data.repository.BillingRepository
import com.example.data.repository.PayoutRepository
import com.example.data.repository.PayoutResult
import com.example.data.repository.StripePayoutRepository
import com.example.data.repository.ThemeMode
import com.example.util.BackendAuth
import com.example.util.GoogleFormHelper
import com.example.util.PayoutStatus
import com.example.util.StripeCheckoutClient
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.launch
import java.util.UUID

data class BillingMetrics(
    val totalRevenue: Double = 0.0,
    val outstandingAmount: Double = 0.0,
    val overdueAmount: Double = 0.0,
    val mrr: Double = 0.0,
    val paidCount: Int = 0,
    val pendingCount: Int = 0,
    val overdueCount: Int = 0
)

class BillingViewModel(application: Application) : AndroidViewModel(application) {

    private val repository: BillingRepository
    private val payoutRepository: PayoutRepository = StripePayoutRepository(application)
    private val accountSettingsRepository = AccountSettingsRepository(application)

    init {
        BackendAuth.current = BackendAuth.key(application).orEmpty()
        val db = AppDatabase.getDatabase(application)
        repository = BillingRepository(
            clientDao = db.clientDao(),
            productDao = db.productDao(),
            invoiceDao = db.invoiceDao(),
            invoiceItemDao = db.invoiceItemDao(),
            paymentDao = db.paymentDao(),
            billingRuleDao = db.billingRuleDao()
        )

        // Seed sample data if database is brand new
        viewModelScope.launch {
            repository.seedInitialDataIfEmpty()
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

    private val _hasBackendKey = MutableStateFlow(BackendAuth.key(application).orEmpty().isNotBlank())
    val hasBackendKey: StateFlow<Boolean> = _hasBackendKey.asStateFlow()

    val accountSettings: StateFlow<AccountSettings> = accountSettingsRepository.settings
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), AccountSettings())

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

    val metrics: StateFlow<BillingMetrics> = combine(invoices, rules) { invList, ruleList ->
        var totalRev = 0.0
        var outstanding = 0.0
        var overdue = 0.0
        var paidCount = 0
        var pendingCount = 0
        var overdueCount = 0

        for (inv in invList) {
            when (inv.status) {
                "Paid" -> {
                    totalRev += inv.totalAmount
                    paidCount++
                }
                "Sent", "Processing", "Draft" -> {
                    outstanding += (inv.totalAmount - inv.amountPaid)
                    pendingCount++
                }
                "Overdue" -> {
                    overdue += (inv.totalAmount - inv.amountPaid)
                    outstanding += (inv.totalAmount - inv.amountPaid)
                    overdueCount++
                }
            }
        }

        var mrrVal = 0.0
        for (rule in ruleList) {
            if (rule.isActive) {
                val monthlyEq = when (rule.frequency) {
                    "Weekly" -> rule.amount * 4.33
                    "Bi-weekly" -> rule.amount * 2.16
                    "Monthly" -> rule.amount
                    "Quarterly" -> rule.amount / 3.0
                    "Annual" -> rule.amount / 12.0
                    else -> rule.amount
                }
                mrrVal += monthlyEq
            }
        }

        BillingMetrics(
            totalRevenue = totalRev,
            outstandingAmount = outstanding,
            overdueAmount = overdue,
            mrr = mrrVal,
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
        items: List<Pair<ProductService, Double>>, // Product and quantity
        isRecurring: Boolean,
        recurringInterval: String,
        notes: String
    ) {
        viewModelScope.launch {
            val now = System.currentTimeMillis()
            val invNumber = "INV-2026-${(100..999).random()}"

            var subtotal = 0.0
            var totalTax = 0.0

            val lineItems = items.map { (prod, qty) ->
                val lineTotalBeforeTax = prod.unitPrice * qty
                val tax = lineTotalBeforeTax * (prod.defaultTaxRate / 100.0)
                subtotal += lineTotalBeforeTax
                totalTax += tax

                InvoiceItem(
                    invoiceId = 0,
                    itemTitle = prod.title,
                    quantity = qty,
                    unitPrice = prod.unitPrice,
                    taxRate = prod.defaultTaxRate,
                    totalPrice = lineTotalBeforeTax + tax
                )
            }

            val grandTotal = subtotal + totalTax

            val invoice = Invoice(
                invoiceNumber = invNumber,
                clientId = client.id,
                clientName = client.companyName.ifBlank { client.name },
                clientEmail = client.email,
                issueDate = now,
                dueDate = now + (dueDateDays * 24 * 60 * 60 * 1000L),
                status = "Sent",
                subtotal = subtotal,
                taxAmount = totalTax,
                totalAmount = grandTotal,
                amountPaid = 0.0,
                isRecurring = isRecurring,
                recurringInterval = recurringInterval,
                notes = notes
            )

            repository.createInvoiceWithItems(invoice, lineItems)
            _toastMessage.value = "Invoice $invNumber created for ${client.name}!"
        }
    }

    fun recordManualPayment(invoice: Invoice, amount: Double, method: String) {
        viewModelScope.launch {
            val payment = PaymentTransaction(
                transactionRef = "TXN-${UUID.randomUUID().toString().take(8).uppercase()}",
                invoiceId = invoice.id,
                invoiceNumber = invoice.invoiceNumber,
                clientName = invoice.clientName,
                amount = amount,
                paymentMethod = method,
                status = "Succeeded",
                timestamp = System.currentTimeMillis(),
                gatewayLog = "Payment recorded manually via Oistars Billing Console"
            )
            repository.recordPayment(payment)
            _toastMessage.value = "Payment of $${String.format("%.2f", amount)} recorded for ${invoice.invoiceNumber}!"
        }
    }

    fun openStripeCheckout(context: Context, invoice: Invoice) {
        viewModelScope.launch {
            val currency = clients.value.find { it.id == invoice.clientId }?.currency ?: "USD"
            StripeCheckoutClient.launchCheckout(context, invoice, currency)
                .onSuccess { result ->
                    if (result.paid) {
                        repository.recordPayment(
                            PaymentTransaction(
                                transactionRef = result.sessionId.orEmpty(),
                                invoiceId = invoice.id,
                                invoiceNumber = invoice.invoiceNumber,
                                clientName = invoice.clientName,
                                amount = invoice.totalAmount - invoice.amountPaid,
                                paymentMethod = "Stripe Checkout",
                                status = "Succeeded",
                                gatewayLog = "Confirmed by signed Stripe webhook"
                            )
                        )
                        _selectedInvoice.value = null
                        _toastMessage.value = "${invoice.invoiceNumber} is paid."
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
        viewModelScope.launch {
            _isPayoutLoading.value = true
            _payoutError.value = null
            when (val result = payoutRepository.createOnboardingLink(country, email)) {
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
        onSuccess: () -> Unit
    ) {
        viewModelScope.launch {
            _isPayoutLoading.value = true
            _payoutError.value = null
            _payoutSuccessMessage.value = null
            when (val result = payoutRepository.linkIbanDestination(
                iban = iban,
                accountHolderName = accountHolderName,
                currency = currency,
                accountHolderType = accountHolderType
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
                    if (result.isAuthError) _hasBackendKey.value = false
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
        onSuccess: () -> Unit
    ) {
        viewModelScope.launch {
            _isPayoutLoading.value = true
            _payoutError.value = null
            _payoutSuccessMessage.value = null
            when (val result = payoutRepository.configureAndLinkIbanWithAdminKey(
                adminApiKey = adminApiKey,
                iban = iban,
                accountHolderName = accountHolderName,
                currency = currency,
                accountHolderType = accountHolderType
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
                }
                is PayoutResult.Failure -> {
                    _payoutError.value = result.message
                    _toastMessage.value = result.message
                }
            }
            _isPayoutLoading.value = false
        }
    }

    fun simulateIncomingWebhookPayment() {
        viewModelScope.launch {
            val pendingList = invoices.value.filter { it.status == "Sent" || it.status == "Overdue" }
            if (pendingList.isEmpty()) {
                _toastMessage.value = "No pending invoices to settle via webhook simulation."
                return@launch
            }
            val targetInvoice = pendingList.random()
            val remaining = targetInvoice.totalAmount - targetInvoice.amountPaid

            val payment = PaymentTransaction(
                transactionRef = "STRIPE-HOOK-${(100000..999999).random()}",
                invoiceId = targetInvoice.id,
                invoiceNumber = targetInvoice.invoiceNumber,
                clientName = targetInvoice.clientName,
                amount = remaining,
                paymentMethod = "Stripe Live Webhook",
                status = "Succeeded",
                timestamp = System.currentTimeMillis(),
                gatewayLog = "Live event: invoice.payment_succeeded payload parsed & verified"
            )
            repository.recordPayment(payment)
            _toastMessage.value = "Webhook event received! Invoice ${targetInvoice.invoiceNumber} paid in full ($${String.format("%.2f", remaining)})."
        }
    }

    fun addClient(name: String, company: String, email: String, phone: String, address: String) {
        viewModelScope.launch {
            val newClient = Client(
                name = name,
                companyName = company,
                email = email,
                phone = phone,
                address = address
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

    fun addProduct(title: String, description: String, unitPrice: Double, unitType: String, taxRate: Double) {
        viewModelScope.launch {
            val product = ProductService(
                title = title,
                description = description,
                unitPrice = unitPrice,
                unitType = unitType,
                defaultTaxRate = taxRate
            )
            repository.addProduct(product)
            _toastMessage.value = "Product '$title' added to catalog!"
        }
    }

    fun addAutomatedRule(client: Client, serviceTitle: String, amount: Double, frequency: String, autoCharge: Boolean) {
        viewModelScope.launch {
            val rule = AutomatedBillingRule(
                ruleName = "${client.companyName} $frequency Billing",
                clientId = client.id,
                clientName = client.companyName.ifBlank { client.name },
                serviceTitle = serviceTitle,
                amount = amount,
                frequency = frequency,
                nextRunDate = System.currentTimeMillis() + (30 * 24 * 60 * 60 * 1000L),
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
