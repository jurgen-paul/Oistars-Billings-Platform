package com.example.data.repository

import androidx.room.withTransaction
import com.example.data.local.*
import com.example.data.model.*
import com.example.util.BackupSnapshot
import com.example.util.BillingIntervals
import com.example.util.InvoiceCalculator
import com.example.util.LineCalculationInput
import com.example.util.Money
import com.example.util.RestoreSummary
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import java.util.UUID

sealed interface PaymentRecordResult {
    data class Recorded(val newStatus: String, val amountPaidMinor: Long) : PaymentRecordResult
    data object DuplicateIgnored : PaymentRecordResult
    data object InvalidAmount : PaymentRecordResult
    data object InvoiceNotFound : PaymentRecordResult
    data class ExceedsBalance(val remainingMinor: Long) : PaymentRecordResult
}

class BillingRepository(
    private val database: AppDatabase? = null,
    private val clientDao: ClientDao,
    private val productDao: ProductDao,
    private val invoiceDao: InvoiceDao,
    private val invoiceItemDao: InvoiceItemDao,
    private val paymentDao: PaymentDao,
    private val billingRuleDao: BillingRuleDao
) {
    val allClients: Flow<List<Client>> = clientDao.getAllClients()
    val allProducts: Flow<List<ProductService>> = productDao.getAllProducts()
    val allInvoices: Flow<List<Invoice>> = invoiceDao.getAllInvoices()
    val allPayments: Flow<List<PaymentTransaction>> = paymentDao.getAllPayments()
    val allRules: Flow<List<AutomatedBillingRule>> = billingRuleDao.getAllRules()

    private suspend fun <T> inTransaction(block: suspend () -> T): T {
        return if (database != null) database.withTransaction { block() } else block()
    }

    fun getInvoiceItems(invoiceId: Long): Flow<List<InvoiceItem>> =
        invoiceItemDao.getItemsForInvoice(invoiceId)

    /**
     * Atomically creates the client (when `client.id == 0L`), invoice, and line items.
     * Prevents orphaned `clientId = 0L` records when adding a customer inline.
     */
    suspend fun createInvoiceForClient(
        client: Client,
        dueDateDays: Int,
        lineInputs: List<LineCalculationInput>,
        discountAmountMinor: Long = 0L,
        isRecurring: Boolean,
        recurringInterval: String,
        notes: String,
        nowMillis: Long = System.currentTimeMillis()
    ): Invoice = inTransaction {
        val persistedClientId = if (client.id == 0L) {
            clientDao.insertClient(client)
        } else {
            client.id
        }
        val currency = Money.normalizeCurrency(client.currency)
        val calculated = InvoiceCalculator.calculateInvoice(lineInputs, discountAmountMinor)
        val invNumber = generateUniqueInvoiceNumber("INV", nowMillis)

        val invoice = Invoice(
            invoiceNumber = invNumber,
            clientId = persistedClientId,
            clientName = client.companyName.ifBlank { client.name },
            clientEmail = client.email,
            currency = currency,
            issueDate = nowMillis,
            dueDate = nowMillis + (dueDateDays.toLong() * 24L * 60L * 60L * 1000L),
            status = "Sent",
            subtotalMinor = calculated.subtotalMinor,
            taxAmountMinor = calculated.taxAmountMinor,
            discountAmountMinor = calculated.discountAmountMinor,
            totalAmountMinor = calculated.totalAmountMinor,
            amountPaidMinor = 0L,
            isRecurring = isRecurring,
            recurringInterval = if (isRecurring) recurringInterval else "None",
            notes = notes,
            updatedAt = nowMillis
        )

        val lineItems = calculated.lines.map { line ->
            InvoiceItem(
                invoiceId = 0L,
                itemTitle = line.title,
                quantityMilli = line.quantityMilli,
                unitPriceMinor = line.unitPriceMinor,
                taxRateBps = line.taxRateBps,
                totalPriceMinor = line.totalPriceMinor
            )
        }

        val invoiceId = createInvoiceWithItemsInternal(invoice, lineItems)
        invoice.copy(id = invoiceId)
    }

    suspend fun createInvoiceWithItems(invoice: Invoice, items: List<InvoiceItem>): Long =
        inTransaction { createInvoiceWithItemsInternal(invoice, items) }

    private suspend fun createInvoiceWithItemsInternal(invoice: Invoice, items: List<InvoiceItem>): Long {
        val invoiceId = invoiceDao.insertInvoice(invoice)
        val itemsWithId = items.map { it.copy(invoiceId = invoiceId) }
        invoiceItemDao.insertItems(itemsWithId)
        return invoiceId
    }

    suspend fun updateInvoiceStatus(invoiceId: Long, newStatus: String, amountPaidMinor: Long) {
        invoiceDao.updateInvoiceStatus(invoiceId, newStatus, amountPaidMinor)
    }

    /**
     * Atomically validates, deduplicates by transactionRef, inserts the payment,
     * and updates invoice paid amount and status.
     */
    suspend fun recordPayment(payment: PaymentTransaction): PaymentRecordResult =
        inTransaction { recordPaymentInternal(payment) }

    private suspend fun recordPaymentInternal(payment: PaymentTransaction): PaymentRecordResult {
        if (payment.amountMinor <= 0L) return PaymentRecordResult.InvalidAmount
        val ref = payment.transactionRef.trim()
        if (ref.isEmpty()) return PaymentRecordResult.InvalidAmount

        // Idempotency guard against duplicate webhook / retry submissions
        if (paymentDao.findByTransactionRef(ref) != null) {
            return PaymentRecordResult.DuplicateIgnored
        }

        val invoice = invoiceDao.getInvoiceById(payment.invoiceId)
            ?: return PaymentRecordResult.InvoiceNotFound

        if (payment.status == "Succeeded") {
            val remaining = (invoice.totalAmountMinor - invoice.amountPaidMinor).coerceAtLeast(0L)
            if (payment.amountMinor > remaining) {
                return PaymentRecordResult.ExceedsBalance(remaining)
            }
            paymentDao.insertPayment(payment.copy(transactionRef = ref, currency = invoice.currency))
            val updatedAmountPaid = invoice.amountPaidMinor + payment.amountMinor
            val newStatus = if (updatedAmountPaid >= invoice.totalAmountMinor) "Paid" else "Processing"
            invoiceDao.updateInvoiceStatus(invoice.id, newStatus, updatedAmountPaid)
            return PaymentRecordResult.Recorded(newStatus, updatedAmountPaid)
        }

        paymentDao.insertPayment(payment.copy(transactionRef = ref, currency = invoice.currency))
        return PaymentRecordResult.Recorded(invoice.status, invoice.amountPaidMinor)
    }

    suspend fun addClient(client: Client): Long = clientDao.insertClient(client)

    suspend fun updateClient(client: Client) = clientDao.updateClient(client)

    suspend fun deleteClient(client: Client) = clientDao.deleteClient(client)

    suspend fun addProduct(product: ProductService): Long = productDao.insertProduct(product)

    suspend fun addBillingRule(rule: AutomatedBillingRule): Long = billingRuleDao.insertRule(rule)

    suspend fun updateBillingRule(rule: AutomatedBillingRule) = billingRuleDao.updateRule(rule)

    suspend fun deleteBillingRule(rule: AutomatedBillingRule) = billingRuleDao.deleteRule(rule)

    /**
     * Automated Invoice Generation Engine.
     * Always creates auto-generated invoices with `amountPaidMinor = 0L`, then
     * calls `recordPaymentInternal()` for auto-charge rules so paid totals are never double-counted.
     */
    suspend fun triggerAutomatedInvoiceGeneration(now: Long = System.currentTimeMillis()): Int =
        inTransaction {
            val rules = allRules.first()
            var generatedCount = 0

            for (rule in rules) {
                if (!rule.isActive) continue

                val client = clientDao.getClientById(rule.clientId)
                val currency = Money.normalizeCurrency(rule.currency.ifBlank { client?.currency })
                val invNum = generateUniqueInvoiceNumber("INV-AUTO", now)
                val calculated = InvoiceCalculator.calculateInvoice(
                    listOf(
                        LineCalculationInput(
                            title = rule.serviceTitle,
                            unitPriceMinor = rule.amountMinor,
                            quantityMilli = 1000L,
                            taxRateBps = rule.taxRateBps
                        )
                    )
                )
                val line = calculated.lines.first()

                val invoice = Invoice(
                    invoiceNumber = invNum,
                    clientId = rule.clientId,
                    clientName = rule.clientName,
                    clientEmail = client?.email ?: "billing@${rule.clientName.lowercase().replace(" ", "")}.com",
                    currency = currency,
                    issueDate = now,
                    dueDate = now + (14L * 24L * 60L * 60L * 1000L), // 14 days net
                    status = "Sent",
                    subtotalMinor = calculated.subtotalMinor,
                    taxAmountMinor = calculated.taxAmountMinor,
                    discountAmountMinor = 0L,
                    totalAmountMinor = calculated.totalAmountMinor,
                    amountPaidMinor = 0L,
                    isRecurring = true,
                    recurringInterval = rule.frequency,
                    notes = "Auto-generated by Oistars Rule: ${rule.ruleName}",
                    updatedAt = now
                )

                val lineItem = InvoiceItem(
                    invoiceId = 0L,
                    itemTitle = line.title,
                    quantityMilli = line.quantityMilli,
                    unitPriceMinor = line.unitPriceMinor,
                    taxRateBps = line.taxRateBps,
                    totalPriceMinor = line.totalPriceMinor
                )

                val invId = createInvoiceWithItemsInternal(invoice, listOf(lineItem))

                if (rule.autoCharge && calculated.totalAmountMinor > 0L) {
                    val payment = PaymentTransaction(
                        transactionRef = "AUTODBT-${UUID.randomUUID().toString().replace("-", "").take(10).uppercase()}",
                        invoiceId = invId,
                        invoiceNumber = invNum,
                        clientName = rule.clientName,
                        currency = currency,
                        amountMinor = calculated.totalAmountMinor,
                        paymentMethod = "Auto-Debit Gateway",
                        status = "Succeeded",
                        timestamp = now,
                        gatewayLog = "Automated recurring charge authorized by bank gateway"
                    )
                    recordPaymentInternal(payment)
                }

                val intervalMs = BillingIntervals.intervalMillis(rule.frequency)
                billingRuleDao.updateRule(
                    rule.copy(
                        nextRunDate = now + intervalMs,
                        lastGeneratedInvoiceNum = invNum
                    )
                )

                generatedCount++
            }
            generatedCount
        }

    private suspend fun generateUniqueInvoiceNumber(prefix: String, issueDateMillis: Long): String {
        repeat(5) {
            val candidate = InvoiceCalculator.generateInvoiceNumber(prefix, issueDateMillis)
            if (invoiceDao.getInvoiceByNumber(candidate) == null) return candidate
        }
        return "$prefix-${UUID.randomUUID().toString().replace("-", "").take(12).uppercase()}"
    }

    /**
     * One-time sample data seeding. Guarded by the caller's persisted DataStore flag
     * so intentionally deleted records are never re-populated.
     */
    suspend fun seedInitialDataIfEmpty(): Boolean = inTransaction {
        if (allClients.first().isNotEmpty()) return@inTransaction false

        val c1Id = clientDao.insertClient(Client(name = "Sarah Jenkins", companyName = "Apex Digital Media", email = "sarah@apexdigital.co", phone = "+1 (555) 019-2831", address = "742 Evergreen Terrace, San Francisco, CA", currency = "USD"))
        val c2Id = clientDao.insertClient(Client(name = "Marcus Vance", companyName = "Vance & Logistics LLC", email = "marcus@vance-logistics.com", phone = "+1 (555) 432-8810", address = "100 Industrial Parkway, Austin, TX", currency = "USD"))
        val c3Id = clientDao.insertClient(Client(name = "Elena Rostova", companyName = "Lumina Design Studio", email = "elena@luminadesign.io", phone = "+1 (555) 881-9022", address = "500 Tech Highway, Seattle, WA", currency = "EUR"))
        val c4Id = clientDao.insertClient(Client(name = "David Chen", companyName = "Nexus Cloud Solutions", email = "d.chen@nexuscloud.tech", phone = "+1 (555) 902-1144", address = "12 Harbor Plaza, New York, NY", currency = "USD"))

        productDao.insertProduct(ProductService(title = "Monthly Managed Cloud Hosting", description = "AWS infrastructure management & SLA uptime monitoring", unitPriceMinor = 125000L, currency = "USD", unitType = "Month", defaultTaxRateBps = 1000))
        productDao.insertProduct(ProductService(title = "UI/UX Product Design Services", description = "Interactive prototyping, design system maintenance", unitPriceMinor = 12000L, currency = "EUR", unitType = "Hour", defaultTaxRateBps = 1000))
        productDao.insertProduct(ProductService(title = "Enterprise Security Audit", description = "Penetration testing and compliance certification", unitPriceMinor = 350000L, currency = "USD", unitType = "Fixed", defaultTaxRateBps = 1000))
        productDao.insertProduct(ProductService(title = "Automated Data Backup Retainer", description = "Off-site encrypted backup & quarterly recovery drills", unitPriceMinor = 45000L, currency = "USD", unitType = "Month", defaultTaxRateBps = 1000))

        val now = System.currentTimeMillis()
        val day = 24L * 60L * 60L * 1000L

        val inv1Num = "INV-2026-001"
        val inv1Id = createInvoiceWithItemsInternal(
            Invoice(
                invoiceNumber = inv1Num,
                clientId = c1Id,
                clientName = "Apex Digital Media",
                clientEmail = "sarah@apexdigital.co",
                currency = "USD",
                issueDate = now - (15 * day),
                dueDate = now - (1 * day),
                status = "Paid",
                subtotalMinor = 250000L,
                taxAmountMinor = 25000L,
                totalAmountMinor = 275000L,
                amountPaidMinor = 275000L,
                isRecurring = true,
                recurringInterval = "Monthly",
                notes = "Thank you for partnering with Oistars Billing!"
            ),
            listOf(InvoiceItem(invoiceId = 0, itemTitle = "Monthly Managed Cloud Hosting", quantityMilli = 2000L, unitPriceMinor = 125000L, taxRateBps = 1000, totalPriceMinor = 275000L))
        )
        paymentDao.insertPayment(
            PaymentTransaction(
                transactionRef = "TXN-772910",
                invoiceId = inv1Id,
                invoiceNumber = inv1Num,
                clientName = "Apex Digital Media",
                currency = "USD",
                amountMinor = 275000L,
                paymentMethod = "Credit Card (Stripe)",
                status = "Succeeded",
                timestamp = now - (2 * day),
                gatewayLog = "Payment cleared via Stripe Gateway ref #ch_3M881x"
            )
        )

        val inv2Num = "INV-2026-002"
        createInvoiceWithItemsInternal(
            Invoice(
                invoiceNumber = inv2Num,
                clientId = c2Id,
                clientName = "Vance & Logistics LLC",
                clientEmail = "marcus@vance-logistics.com",
                currency = "USD",
                issueDate = now - (5 * day),
                dueDate = now + (9 * day),
                status = "Sent",
                subtotalMinor = 350000L,
                taxAmountMinor = 35000L,
                totalAmountMinor = 385000L,
                amountPaidMinor = 0L,
                isRecurring = false,
                notes = "Net 14 payment terms apply."
            ),
            listOf(InvoiceItem(invoiceId = 0, itemTitle = "Enterprise Security Audit", quantityMilli = 1000L, unitPriceMinor = 350000L, taxRateBps = 1000, totalPriceMinor = 385000L))
        )

        val inv3Num = "INV-2026-003"
        createInvoiceWithItemsInternal(
            Invoice(
                invoiceNumber = inv3Num,
                clientId = c3Id,
                clientName = "Lumina Design Studio",
                clientEmail = "elena@luminadesign.io",
                currency = "EUR",
                issueDate = now - (20 * day),
                dueDate = now - (6 * day),
                status = "Overdue",
                subtotalMinor = 180000L,
                taxAmountMinor = 18000L,
                totalAmountMinor = 198000L,
                amountPaidMinor = 0L,
                isRecurring = true,
                recurringInterval = "Monthly",
                notes = "Overdue notice sent on day +3."
            ),
            listOf(InvoiceItem(invoiceId = 0, itemTitle = "UI/UX Product Design Services", quantityMilli = 15000L, unitPriceMinor = 12000L, taxRateBps = 1000, totalPriceMinor = 198000L))
        )

        val inv4Num = "INV-2026-004"
        val inv4Id = createInvoiceWithItemsInternal(
            Invoice(
                invoiceNumber = inv4Num,
                clientId = c4Id,
                clientName = "Nexus Cloud Solutions",
                clientEmail = "d.chen@nexuscloud.tech",
                currency = "USD",
                issueDate = now - (1 * day),
                dueDate = now + (13 * day),
                status = "Paid",
                subtotalMinor = 45000L,
                taxAmountMinor = 4500L,
                totalAmountMinor = 49500L,
                amountPaidMinor = 49500L,
                isRecurring = true,
                recurringInterval = "Monthly",
                notes = "Automated recurring charge."
            ),
            listOf(InvoiceItem(invoiceId = 0, itemTitle = "Automated Data Backup Retainer", quantityMilli = 1000L, unitPriceMinor = 45000L, taxRateBps = 1000, totalPriceMinor = 49500L))
        )
        paymentDao.insertPayment(
            PaymentTransaction(
                transactionRef = "AUTODBT-991823",
                invoiceId = inv4Id,
                invoiceNumber = inv4Num,
                clientName = "Nexus Cloud Solutions",
                currency = "USD",
                amountMinor = 49500L,
                paymentMethod = "Auto-Debit Gateway",
                status = "Succeeded",
                timestamp = now - (12L * 60L * 60L * 1000L),
                gatewayLog = "ACH Direct Debit processed successfully"
            )
        )

        billingRuleDao.insertRule(
            AutomatedBillingRule(
                ruleName = "Apex Cloud Hosting Retainer",
                clientId = c1Id,
                clientName = "Apex Digital Media",
                serviceTitle = "Monthly Managed Cloud Hosting",
                currency = "USD",
                amountMinor = 125000L,
                taxRateBps = 1000,
                frequency = "Monthly",
                nextRunDate = now + (15 * day),
                isActive = true,
                autoCharge = true,
                lastGeneratedInvoiceNum = inv1Num
            )
        )
        billingRuleDao.insertRule(
            AutomatedBillingRule(
                ruleName = "Lumina UI/UX Monthly Pass",
                clientId = c3Id,
                clientName = "Lumina Design Studio",
                serviceTitle = "UI/UX Product Design Services (15 hrs)",
                currency = "EUR",
                amountMinor = 180000L,
                taxRateBps = 1000,
                frequency = "Monthly",
                nextRunDate = now + (10 * day),
                isActive = true,
                autoCharge = false,
                lastGeneratedInvoiceNum = inv3Num
            )
        )
        billingRuleDao.insertRule(
            AutomatedBillingRule(
                ruleName = "Nexus Backup Auto-Charge",
                clientId = c4Id,
                clientName = "Nexus Cloud Solutions",
                serviceTitle = "Automated Data Backup Retainer",
                currency = "USD",
                amountMinor = 45000L,
                taxRateBps = 1000,
                frequency = "Monthly",
                nextRunDate = now + (29 * day),
                isActive = true,
                autoCharge = true,
                lastGeneratedInvoiceNum = inv4Num
            )
        )
        true
    }

    /**
     * Reads a consistent snapshot of all Room billing tables inside a single transaction.
     */
    suspend fun exportBackupSnapshot(): BackupSnapshot = inTransaction {
        BackupSnapshot(
            clients = allClients.first(),
            products = allProducts.first(),
            invoices = allInvoices.first(),
            invoiceItems = invoiceItemDao.getAllItems(),
            payments = allPayments.first(),
            rules = allRules.first()
        )
    }

    /**
     * Merge-safe, atomic restore from a validated [BackupSnapshot].
     * Remaps foreign keys (clientId, invoiceId) and skips duplicate invoice numbers,
     * payment transaction refs, products, and rules so unique indexes are never violated.
     */
    suspend fun restoreBackupSnapshot(snapshot: BackupSnapshot): RestoreSummary = inTransaction {
        var clientsAdded = 0
        var productsAdded = 0
        var invoicesAdded = 0
        var itemsAdded = 0
        var paymentsAdded = 0
        var rulesAdded = 0
        var skippedDuplicates = 0

        // 1. Clients: match by lowercase email + name
        val existingClients = allClients.first().toMutableList()
        val clientIdMap = mutableMapOf<Long, Long>()
        snapshot.clients.forEach { backupClient ->
            val match = existingClients.firstOrNull { existing ->
                existing.name.equals(backupClient.name, ignoreCase = true) &&
                    existing.email.equals(backupClient.email, ignoreCase = true)
            }
            if (match != null) {
                if (backupClient.id > 0L) clientIdMap[backupClient.id] = match.id
                skippedDuplicates++
            } else {
                val insertedId = clientDao.insertClient(backupClient.copy(id = 0L))
                existingClients.add(backupClient.copy(id = insertedId))
                if (backupClient.id > 0L) clientIdMap[backupClient.id] = insertedId
                clientsAdded++
            }
        }

        // 2. Products: match by lowercase title + currency + unitPriceMinor
        val existingProducts = allProducts.first()
        val productKeys = existingProducts.map {
            "${it.title.lowercase()}|${Money.normalizeCurrency(it.currency)}|${it.unitPriceMinor}"
        }.toMutableSet()
        snapshot.products.forEach { backupProduct ->
            val key = "${backupProduct.title.lowercase()}|${Money.normalizeCurrency(backupProduct.currency)}|${backupProduct.unitPriceMinor}"
            if (!productKeys.add(key)) {
                skippedDuplicates++
            } else {
                productDao.insertProduct(backupProduct.copy(id = 0L))
                productsAdded++
            }
        }

        // 3. Invoices & line items: deduplicate by unique invoiceNumber
        val invoiceIdMap = mutableMapOf<Long, Long>()
        val itemsByBackupInvoiceId = snapshot.invoiceItems.groupBy { it.invoiceId }
        snapshot.invoices.forEach { backupInv ->
            val existing = invoiceDao.getInvoiceByNumber(backupInv.invoiceNumber)
            if (existing != null) {
                if (backupInv.id > 0L) invoiceIdMap[backupInv.id] = existing.id
                skippedDuplicates++
            } else {
                val mappedClientId = backupInv.clientId?.let { clientIdMap[it] }
                val newInvId = invoiceDao.insertInvoice(
                    backupInv.copy(id = 0L, clientId = mappedClientId)
                )
                if (backupInv.id > 0L) invoiceIdMap[backupInv.id] = newInvId
                invoicesAdded++

                val mappedItems = itemsByBackupInvoiceId[backupInv.id].orEmpty().map { item ->
                    item.copy(id = 0L, invoiceId = newInvId)
                }
                if (mappedItems.isNotEmpty()) {
                    invoiceItemDao.insertItems(mappedItems)
                    itemsAdded += mappedItems.size
                }
            }
        }

        // 4. Payments: deduplicate by unique transactionRef and link to mapped invoiceId
        snapshot.payments.forEach { backupPay ->
            if (paymentDao.findByTransactionRef(backupPay.transactionRef) != null) {
                skippedDuplicates++
            } else {
                val mappedInvoiceId = invoiceIdMap[backupPay.invoiceId]
                    ?: invoiceDao.getInvoiceByNumber(backupPay.invoiceNumber)?.id
                if (mappedInvoiceId != null) {
                    paymentDao.insertPayment(
                        backupPay.copy(id = 0L, invoiceId = mappedInvoiceId)
                    )
                    paymentsAdded++
                } else {
                    skippedDuplicates++
                }
            }
        }

        // 5. Automated rules: link to mapped clientId and skip exact duplicates
        val existingRuleKeys = allRules.first().map {
            "${it.ruleName.lowercase()}|${it.clientId}|${it.frequency}|${it.amountMinor}"
        }.toMutableSet()
        snapshot.rules.forEach { backupRule ->
            val mappedClientId = clientIdMap[backupRule.clientId]
            if (mappedClientId == null) {
                skippedDuplicates++
            } else {
                val key = "${backupRule.ruleName.lowercase()}|$mappedClientId|${backupRule.frequency}|${backupRule.amountMinor}"
                if (!existingRuleKeys.add(key)) {
                    skippedDuplicates++
                } else {
                    billingRuleDao.insertRule(
                        backupRule.copy(id = 0L, clientId = mappedClientId)
                    )
                    rulesAdded++
                }
            }
        }

        RestoreSummary(
            clientsAdded = clientsAdded,
            productsAdded = productsAdded,
            invoicesAdded = invoicesAdded,
            itemsAdded = itemsAdded,
            paymentsAdded = paymentsAdded,
            rulesAdded = rulesAdded,
            skippedDuplicates = skippedDuplicates
        )
    }
}
