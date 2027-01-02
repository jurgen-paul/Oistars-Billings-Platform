package com.example.util

import com.example.data.model.AutomatedBillingRule
import com.example.data.model.Client
import com.example.data.model.Invoice
import com.example.data.model.InvoiceItem
import com.example.data.model.PaymentTransaction
import com.example.data.model.ProductService
import org.json.JSONArray
import org.json.JSONObject
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone

/**
 * Full billing record snapshot for local JSON backup & restore.
 * Never contains backend API keys, secrets, or raw bank/IBAN numbers.
 */
data class BackupSnapshot(
    val schemaVersion: Int = BackupExporter.SCHEMA_VERSION,
    val exportedAtMillis: Long = System.currentTimeMillis(),
    val clients: List<Client> = emptyList(),
    val products: List<ProductService> = emptyList(),
    val invoices: List<Invoice> = emptyList(),
    val invoiceItems: List<InvoiceItem> = emptyList(),
    val payments: List<PaymentTransaction> = emptyList(),
    val rules: List<AutomatedBillingRule> = emptyList()
)

data class RestoreSummary(
    val clientsAdded: Int,
    val productsAdded: Int,
    val invoicesAdded: Int,
    val itemsAdded: Int,
    val paymentsAdded: Int,
    val rulesAdded: Int,
    val skippedDuplicates: Int
)

/**
 * Serializes and validates local billing backups (schema v2 JSON) and RFC-4180 CSV invoice ledgers.
 */
object BackupExporter {

    const val SCHEMA_VERSION = 2
    private const val BACKUP_FORMAT_ID = "oistars_billing_backup"

    fun exportJson(snapshot: BackupSnapshot): String {
        val root = JSONObject()
            .put("format", BACKUP_FORMAT_ID)
            .put("schemaVersion", snapshot.schemaVersion)
            .put("exportedAtMillis", snapshot.exportedAtMillis)

        root.put("clients", JSONArray().apply {
            snapshot.clients.forEach { c ->
                put(
                    JSONObject()
                        .put("id", c.id)
                        .put("name", c.name)
                        .put("companyName", c.companyName)
                        .put("email", c.email)
                        .put("phone", c.phone)
                        .put("address", c.address)
                        .put("currency", Money.normalizeCurrency(c.currency))
                        .put("createdAt", c.createdAt)
                )
            }
        })

        root.put("products", JSONArray().apply {
            snapshot.products.forEach { p ->
                put(
                    JSONObject()
                        .put("id", p.id)
                        .put("title", p.title)
                        .put("description", p.description)
                        .put("unitPriceMinor", p.unitPriceMinor)
                        .put("currency", Money.normalizeCurrency(p.currency))
                        .put("unitType", p.unitType)
                        .put("defaultTaxRateBps", p.defaultTaxRateBps)
                )
            }
        })

        root.put("invoices", JSONArray().apply {
            snapshot.invoices.forEach { inv ->
                put(
                    JSONObject()
                        .put("id", inv.id)
                        .put("invoiceNumber", inv.invoiceNumber)
                        .put("clientId", inv.clientId ?: JSONObject.NULL)
                        .put("clientName", inv.clientName)
                        .put("clientEmail", inv.clientEmail)
                        .put("currency", Money.normalizeCurrency(inv.currency))
                        .put("issueDate", inv.issueDate)
                        .put("dueDate", inv.dueDate)
                        .put("status", inv.status)
                        .put("subtotalMinor", inv.subtotalMinor)
                        .put("taxAmountMinor", inv.taxAmountMinor)
                        .put("discountAmountMinor", inv.discountAmountMinor)
                        .put("totalAmountMinor", inv.totalAmountMinor)
                        .put("amountPaidMinor", inv.amountPaidMinor)
                        .put("isRecurring", inv.isRecurring)
                        .put("recurringInterval", inv.recurringInterval)
                        .put("notes", inv.notes)
                        .put("updatedAt", inv.updatedAt)
                )
            }
        })

        root.put("invoiceItems", JSONArray().apply {
            snapshot.invoiceItems.forEach { item ->
                put(
                    JSONObject()
                        .put("id", item.id)
                        .put("invoiceId", item.invoiceId)
                        .put("itemTitle", item.itemTitle)
                        .put("quantityMilli", item.quantityMilli)
                        .put("unitPriceMinor", item.unitPriceMinor)
                        .put("taxRateBps", item.taxRateBps)
                        .put("totalPriceMinor", item.totalPriceMinor)
                )
            }
        })

        root.put("payments", JSONArray().apply {
            snapshot.payments.forEach { pay ->
                put(
                    JSONObject()
                        .put("id", pay.id)
                        .put("transactionRef", pay.transactionRef)
                        .put("invoiceId", pay.invoiceId)
                        .put("invoiceNumber", pay.invoiceNumber)
                        .put("clientName", pay.clientName)
                        .put("currency", Money.normalizeCurrency(pay.currency))
                        .put("amountMinor", pay.amountMinor)
                        .put("paymentMethod", pay.paymentMethod)
                        .put("status", pay.status)
                        .put("timestamp", pay.timestamp)
                        .put("gatewayLog", pay.gatewayLog)
                )
            }
        })

        root.put("rules", JSONArray().apply {
            snapshot.rules.forEach { rule ->
                put(
                    JSONObject()
                        .put("id", rule.id)
                        .put("ruleName", rule.ruleName)
                        .put("clientId", rule.clientId)
                        .put("clientName", rule.clientName)
                        .put("serviceTitle", rule.serviceTitle)
                        .put("currency", Money.normalizeCurrency(rule.currency))
                        .put("amountMinor", rule.amountMinor)
                        .put("taxRateBps", rule.taxRateBps)
                        .put("frequency", rule.frequency)
                        .put("nextRunDate", rule.nextRunDate)
                        .put("isActive", rule.isActive)
                        .put("autoCharge", rule.autoCharge)
                        .put("lastGeneratedInvoiceNum", rule.lastGeneratedInvoiceNum ?: JSONObject.NULL)
                )
            }
        })

        return root.toString(2)
    }

    fun parseAndValidateJson(rawJson: String): Result<BackupSnapshot> = runCatching {
        val trimmed = rawJson.trim()
        require(trimmed.startsWith("{")) { "Backup file must be a valid JSON object." }

        val root = JSONObject(trimmed)
        val format = root.optString("format", "")
        require(format == BACKUP_FORMAT_ID) {
            "Unrecognized backup file format. Expected an Oistars Billing JSON backup."
        }
        val schemaVersion = root.optInt("schemaVersion", -1)
        require(schemaVersion == SCHEMA_VERSION) {
            "Unsupported backup schema version ($schemaVersion). Expected version $SCHEMA_VERSION."
        }
        val exportedAt = root.optLong("exportedAtMillis", 0L)

        val clientsArr = root.optJSONArray("clients") ?: error("Missing 'clients' section in backup.")
        val productsArr = root.optJSONArray("products") ?: error("Missing 'products' section in backup.")
        val invoicesArr = root.optJSONArray("invoices") ?: error("Missing 'invoices' section in backup.")
        val itemsArr = root.optJSONArray("invoiceItems") ?: error("Missing 'invoiceItems' section in backup.")
        val paymentsArr = root.optJSONArray("payments") ?: error("Missing 'payments' section in backup.")
        val rulesArr = root.optJSONArray("rules") ?: error("Missing 'rules' section in backup.")

        val clients = buildList {
            for (i in 0 until clientsArr.length()) {
                val obj = clientsArr.getJSONObject(i)
                val name = obj.getString("name").trim()
                require(name.isNotEmpty()) { "Client at index $i has an empty name." }
                add(
                    Client(
                        id = obj.optLong("id", 0L),
                        name = name,
                        companyName = obj.optString("companyName", ""),
                        email = obj.optString("email", ""),
                        phone = obj.optString("phone", ""),
                        address = obj.optString("address", ""),
                        currency = Money.normalizeCurrency(obj.optString("currency", "USD")),
                        createdAt = obj.optLong("createdAt", System.currentTimeMillis())
                    )
                )
            }
        }

        val products = buildList {
            for (i in 0 until productsArr.length()) {
                val obj = productsArr.getJSONObject(i)
                val title = obj.getString("title").trim()
                require(title.isNotEmpty()) { "Product at index $i has an empty title." }
                val priceMinor = obj.getLong("unitPriceMinor")
                require(priceMinor >= 0L) { "Product '$title' has a negative unit price." }
                add(
                    ProductService(
                        id = obj.optLong("id", 0L),
                        title = title,
                        description = obj.optString("description", ""),
                        unitPriceMinor = priceMinor,
                        currency = Money.normalizeCurrency(obj.optString("currency", "USD")),
                        unitType = obj.optString("unitType", "Unit"),
                        defaultTaxRateBps = obj.optInt("defaultTaxRateBps", 1000).coerceIn(0, 10000)
                    )
                )
            }
        }

        val invoices = buildList {
            for (i in 0 until invoicesArr.length()) {
                val obj = invoicesArr.getJSONObject(i)
                val invNumber = obj.getString("invoiceNumber").trim()
                require(invNumber.isNotEmpty()) { "Invoice at index $i has an empty invoiceNumber." }
                val subtotal = obj.getLong("subtotalMinor")
                val tax = obj.getLong("taxAmountMinor")
                val discount = obj.optLong("discountAmountMinor", 0L)
                val total = obj.getLong("totalAmountMinor")
                val paid = obj.optLong("amountPaidMinor", 0L)
                require(subtotal >= 0L && tax >= 0L && discount >= 0L && total >= 0L && paid >= 0L) {
                    "Invoice '$invNumber' contains negative monetary amounts."
                }
                val rawClientId = if (obj.isNull("clientId")) null else obj.optLong("clientId", 0L).takeIf { it > 0L }
                add(
                    Invoice(
                        id = obj.optLong("id", 0L),
                        invoiceNumber = invNumber,
                        clientId = rawClientId,
                        clientName = obj.optString("clientName", ""),
                        clientEmail = obj.optString("clientEmail", ""),
                        currency = Money.normalizeCurrency(obj.optString("currency", "USD")),
                        issueDate = obj.getLong("issueDate"),
                        dueDate = obj.getLong("dueDate"),
                        status = obj.optString("status", "Draft"),
                        subtotalMinor = subtotal,
                        taxAmountMinor = tax,
                        discountAmountMinor = discount,
                        totalAmountMinor = total,
                        amountPaidMinor = paid,
                        isRecurring = obj.optBoolean("isRecurring", false),
                        recurringInterval = obj.optString("recurringInterval", "None"),
                        notes = obj.optString("notes", ""),
                        updatedAt = obj.optLong("updatedAt", System.currentTimeMillis())
                    )
                )
            }
        }

        val invoiceItems = buildList {
            for (i in 0 until itemsArr.length()) {
                val obj = itemsArr.getJSONObject(i)
                val title = obj.getString("itemTitle").trim()
                require(title.isNotEmpty()) { "Invoice item at index $i has an empty title." }
                add(
                    InvoiceItem(
                        id = obj.optLong("id", 0L),
                        invoiceId = obj.getLong("invoiceId"),
                        itemTitle = title,
                        quantityMilli = obj.getLong("quantityMilli"),
                        unitPriceMinor = obj.getLong("unitPriceMinor"),
                        taxRateBps = obj.optInt("taxRateBps", 0).coerceIn(0, 10000),
                        totalPriceMinor = obj.getLong("totalPriceMinor")
                    )
                )
            }
        }

        val payments = buildList {
            for (i in 0 until paymentsArr.length()) {
                val obj = paymentsArr.getJSONObject(i)
                val ref = obj.getString("transactionRef").trim()
                require(ref.isNotEmpty()) { "Payment at index $i has an empty transactionRef." }
                val amountMinor = obj.getLong("amountMinor")
                require(amountMinor > 0L) { "Payment '$ref' must have a positive amount." }
                add(
                    PaymentTransaction(
                        id = obj.optLong("id", 0L),
                        transactionRef = ref,
                        invoiceId = obj.getLong("invoiceId"),
                        invoiceNumber = obj.optString("invoiceNumber", ""),
                        clientName = obj.optString("clientName", ""),
                        currency = Money.normalizeCurrency(obj.optString("currency", "USD")),
                        amountMinor = amountMinor,
                        paymentMethod = obj.optString("paymentMethod", "Bank Transfer"),
                        status = obj.optString("status", "Succeeded"),
                        timestamp = obj.optLong("timestamp", System.currentTimeMillis()),
                        gatewayLog = obj.optString("gatewayLog", "")
                    )
                )
            }
        }

        val rules = buildList {
            for (i in 0 until rulesArr.length()) {
                val obj = rulesArr.getJSONObject(i)
                val ruleName = obj.getString("ruleName").trim()
                require(ruleName.isNotEmpty()) { "Rule at index $i has an empty ruleName." }
                val amountMinor = obj.getLong("amountMinor")
                require(amountMinor >= 0L) { "Rule '$ruleName' has a negative amount." }
                add(
                    AutomatedBillingRule(
                        id = obj.optLong("id", 0L),
                        ruleName = ruleName,
                        clientId = obj.getLong("clientId"),
                        clientName = obj.optString("clientName", ""),
                        serviceTitle = obj.optString("serviceTitle", ""),
                        currency = Money.normalizeCurrency(obj.optString("currency", "USD")),
                        amountMinor = amountMinor,
                        taxRateBps = obj.optInt("taxRateBps", 1000).coerceIn(0, 10000),
                        frequency = obj.optString("frequency", "Monthly"),
                        nextRunDate = obj.optLong("nextRunDate", System.currentTimeMillis()),
                        isActive = obj.optBoolean("isActive", true),
                        autoCharge = obj.optBoolean("autoCharge", false),
                        lastGeneratedInvoiceNum = if (obj.isNull("lastGeneratedInvoiceNum")) {
                            null
                        } else {
                            obj.optString("lastGeneratedInvoiceNum").takeIf { it.isNotBlank() }
                        }
                    )
                )
            }
        }

        BackupSnapshot(
            schemaVersion = schemaVersion,
            exportedAtMillis = exportedAt,
            clients = clients,
            products = products,
            invoices = invoices,
            invoiceItems = invoiceItems,
            payments = payments,
            rules = rules
        )
    }

    /**
     * Exports invoices as an RFC-4180 compliant CSV ledger with exact minor-unit columns.
     */
    fun exportInvoicesCsv(invoices: List<Invoice>): String {
        val dateFormat = SimpleDateFormat("yyyy-MM-dd", Locale.US).apply {
            timeZone = TimeZone.getTimeZone("UTC")
        }
        val sb = StringBuilder()
        sb.append(
            listOf(
                "invoice_number",
                "client_name",
                "client_email",
                "status",
                "currency",
                "issue_date_utc",
                "due_date_utc",
                "subtotal_minor",
                "tax_minor",
                "discount_minor",
                "total_minor",
                "paid_minor",
                "balance_due_minor",
                "total_formatted",
                "is_recurring",
                "recurring_interval",
                "notes"
            ).joinToString(",")
        ).append("\r\n")

        invoices.forEach { inv ->
            val currency = Money.normalizeCurrency(inv.currency)
            val balanceDueMinor = (inv.totalAmountMinor - inv.amountPaidMinor).coerceAtLeast(0L)
            val row = listOf(
                inv.invoiceNumber,
                inv.clientName,
                inv.clientEmail,
                inv.status,
                currency,
                dateFormat.format(Date(inv.issueDate)),
                dateFormat.format(Date(inv.dueDate)),
                inv.subtotalMinor.toString(),
                inv.taxAmountMinor.toString(),
                inv.discountAmountMinor.toString(),
                inv.totalAmountMinor.toString(),
                inv.amountPaidMinor.toString(),
                balanceDueMinor.toString(),
                Money.formatPlainMajor(inv.totalAmountMinor, currency),
                inv.isRecurring.toString(),
                inv.recurringInterval,
                inv.notes
            )
            sb.append(row.joinToString(",") { escapeCsvField(it) }).append("\r\n")
        }
        return sb.toString()
    }

    /**
     * RFC-4180 field escaping: quotes fields containing commas, double quotes, CR, or LF,
     * and doubles any embedded quotes.
     */
    fun escapeCsvField(value: String): String {
        val needsQuoting = value.any { it == ',' || it == '"' || it == '\n' || it == '\r' }
        return if (needsQuoting) {
            "\"${value.replace("\"", "\"\"")}\""
        } else {
            value
        }
    }
}
