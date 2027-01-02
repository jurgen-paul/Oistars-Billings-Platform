package com.example.util

import com.example.data.model.Invoice
import com.example.data.repository.StripePayoutRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.net.URLEncoder
import java.util.concurrent.TimeUnit

data class PontoStatus(
    val configured: Boolean,
    val ok: Boolean,
    val accountCount: Int,
    val lastSynchronizedAt: String?,
    val error: String?
)

data class PontoAccount(
    val id: String,
    val name: String?,
    val holderName: String?,
    val product: String?,
    val subtype: String?,
    val ibanLast4: String,
    val referenceType: String,
    val currency: String,
    val currentMinor: Long?,
    val availableMinor: Long?,
    val synchronizedAt: String?,
    val authorizationExpiresAt: String?,
    val deprecated: Boolean
)

data class PontoTransaction(
    val id: String,
    val amountMinor: Long,
    val currency: String,
    val description: String?,
    val remittanceInformation: String?,
    val remittanceInformationType: String?,
    val counterpartName: String?,
    val counterpartIbanLast4: String,
    val executionDate: String?,
    val valueDate: String?,
    val purposeCode: String?,
    val bankTransactionCode: String?,
    val feeMinor: Long?,
    val internalReference: String?
)

data class PontoTransactionsPage(
    val accountId: String,
    val transactions: List<PontoTransaction>,
    val nextCursor: String?,
    val hasMore: Boolean
)

data class PontoSyncError(
    val code: String,
    val detail: String?
)

data class PontoSyncResult(
    val id: String,
    val status: String,
    val resourceType: String,
    val resourceId: String,
    val subtype: String,
    val createdAt: String?,
    val updatedAt: String?,
    val errors: List<PontoSyncError>
)

/**
 * Authenticated client for Ponto Connect routes on `server/server.js`:
 * - GET  /api/ponto/status
 * - GET  /api/ponto/accounts
 * - GET  /api/ponto/accounts/:accountId/transactions
 * - POST /api/ponto/accounts/:accountId/sync
 * - GET  /api/ponto/synchronizations/:syncId
 *
 * Ponto client credentials stay strictly server-side; IBANs are masked to last 4 digits.
 */
object PontoClient {

    const val SUBTYPE_DETAILS = "accountDetails"
    const val SUBTYPE_TRANSACTIONS = "accountTransactions"
    const val PAYMENT_REF_PREFIX = "PONTO-"

    private val JSON_MEDIA_TYPE = "application/json; charset=utf-8".toMediaType()
    private val UUID_REGEX = Regex("^[0-9a-fA-F]{8}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{12}$")

    private val httpClient: OkHttpClient by lazy {
        OkHttpClient.Builder()
            .connectTimeout(15, TimeUnit.SECONDS)
            .readTimeout(25, TimeUnit.SECONDS)
            .build()
    }

    fun isConfigured(): Boolean = StripeCheckoutClient.resolveBackendOrigin() != null

    fun isValidUuid(raw: String): Boolean = UUID_REGEX.matches(raw.trim())

    fun paymentReferenceFor(tx: PontoTransaction): String = "$PAYMENT_REF_PREFIX${tx.id}"

    /**
     * Pure matching helper to suggest reconciling an incoming bank credit against an unpaid invoice.
     * Requires:
     * - Positive (incoming) amount
     * - Exact integer minor-unit match to remaining invoice balance
     * - Matching normalized currency
     * - Invoice number explicitly referenced in remittance info, description, or internal reference
     */
    fun findMatchingInvoice(
        transaction: PontoTransaction,
        invoices: List<Invoice>
    ): Invoice? {
        if (transaction.amountMinor <= 0L) return null
        val txCurrency = Money.normalizeCurrency(transaction.currency)
        val haystack = listOfNotNull(
            transaction.remittanceInformation,
            transaction.description,
            transaction.internalReference
        ).joinToString(" ").uppercase()
        if (haystack.isBlank()) return null

        return invoices.firstOrNull { invoice ->
            if (invoice.status.equals("Paid", ignoreCase = true) ||
                invoice.status.equals("Void", ignoreCase = true)
            ) {
                return@firstOrNull false
            }
            val invoiceNumber = invoice.invoiceNumber.trim().uppercase()
            if (invoiceNumber.length < 3) return@firstOrNull false

            val remainingMinor = (invoice.totalAmountMinor - invoice.amountPaidMinor).coerceAtLeast(0L)
            if (remainingMinor != transaction.amountMinor) return@firstOrNull false
            if (Money.normalizeCurrency(invoice.currency) != txCurrency) return@firstOrNull false

            val escaped = Regex.escape(invoiceNumber)
            Regex("(^|[^A-Z0-9])$escaped([^A-Z0-9]|$)").containsMatchIn(haystack)
        }
    }

    suspend fun fetchStatus(apiKey: String = BackendAuth.current): Result<PontoStatus> =
        executeAuthenticated(apiKey) { origin ->
            val request = Request.Builder()
                .url("$origin/api/ponto/status")
                .header("Authorization", "Bearer $apiKey")
                .get()
                .build()
            performRequest(request, "Unable to check Ponto status") { body -> parseStatusJson(body) }
        }

    suspend fun fetchAccounts(apiKey: String = BackendAuth.current): Result<List<PontoAccount>> =
        executeAuthenticated(apiKey) { origin ->
            val request = Request.Builder()
                .url("$origin/api/ponto/accounts")
                .header("Authorization", "Bearer $apiKey")
                .get()
                .build()
            performRequest(request, "Unable to load Ponto accounts") { body -> parseAccountsJson(body) }
        }

    suspend fun fetchTransactions(
        accountId: String,
        limit: Int = 50,
        after: String? = null,
        apiKey: String = BackendAuth.current
    ): Result<PontoTransactionsPage> = executeAuthenticated(apiKey) { origin ->
        val cleanId = accountId.trim()
        require(isValidUuid(cleanId)) { "Invalid Ponto account ID." }
        val safeLimit = limit.coerceIn(1, 100)
        val encodedId = URLEncoder.encode(cleanId, "UTF-8")
        val url = buildString {
            append("$origin/api/ponto/accounts/$encodedId/transactions?limit=$safeLimit")
            if (!after.isNullOrBlank()) {
                append("&after=${URLEncoder.encode(after.trim(), "UTF-8")}")
            }
        }
        val request = Request.Builder()
            .url(url)
            .header("Authorization", "Bearer $apiKey")
            .get()
            .build()
        performRequest(request, "Unable to load Ponto transactions") { body -> parseTransactionsJson(body) }
    }

    suspend fun triggerSync(
        accountId: String,
        subtype: String = SUBTYPE_TRANSACTIONS,
        apiKey: String = BackendAuth.current
    ): Result<PontoSyncResult> = executeAuthenticated(apiKey) { origin ->
        val cleanId = accountId.trim()
        require(isValidUuid(cleanId)) { "Invalid Ponto account ID." }
        val safeSubtype = if (subtype == SUBTYPE_DETAILS) SUBTYPE_DETAILS else SUBTYPE_TRANSACTIONS
        val encodedId = URLEncoder.encode(cleanId, "UTF-8")
        val payload = JSONObject().put("subtype", safeSubtype).toString()
        val request = Request.Builder()
            .url("$origin/api/ponto/accounts/$encodedId/sync")
            .header("Authorization", "Bearer $apiKey")
            .post(payload.toRequestBody(JSON_MEDIA_TYPE))
            .build()
        performRequest(request, "Unable to start Ponto sync") { body -> parseSyncJson(body) }
    }

    suspend fun fetchSyncStatus(
        syncId: String,
        apiKey: String = BackendAuth.current
    ): Result<PontoSyncResult> = executeAuthenticated(apiKey) { origin ->
        val cleanId = syncId.trim()
        require(isValidUuid(cleanId)) { "Invalid Ponto synchronization ID." }
        val encodedId = URLEncoder.encode(cleanId, "UTF-8")
        val request = Request.Builder()
            .url("$origin/api/ponto/synchronizations/$encodedId")
            .header("Authorization", "Bearer $apiKey")
            .get()
            .build()
        performRequest(request, "Unable to check Ponto sync status") { body -> parseSyncJson(body) }
    }

    private suspend fun <T> executeAuthenticated(
        apiKey: String,
        block: (origin: String) -> T
    ): Result<T> = withContext(Dispatchers.IO) {
        runCatching {
            val origin = StripeCheckoutClient.resolveBackendOrigin()
                ?: error("CHECKOUT_BACKEND_URL is not configured.")
            if (apiKey.isBlank()) {
                error(StripePayoutRepository.INVALID_API_KEY_MESSAGE)
            }
            block(origin)
        }
    }

    private fun <T> performRequest(
        request: Request,
        fallbackError: String,
        parser: (String) -> T
    ): T {
        httpClient.newCall(request).execute().use { response ->
            val bodyText = response.body?.string().orEmpty()
            if (response.code == 401) {
                error(StripePayoutRepository.INVALID_API_KEY_MESSAGE)
            }
            if (!response.isSuccessful) {
                val msg = runCatching { JSONObject(bodyText).optString("error") }
                    .getOrNull()
                    ?.takeIf { it.isNotBlank() }
                    ?: "$fallbackError (${response.code})."
                error(msg)
            }
            return parser(bodyText)
        }
    }

    internal fun parseStatusJson(rawJson: String): PontoStatus {
        val root = JSONObject(rawJson)
        return PontoStatus(
            configured = root.optBoolean("configured", false),
            ok = root.optBoolean("ok", false),
            accountCount = root.optInt("accountCount", 0),
            lastSynchronizedAt = root.optNullableString("lastSynchronizedAt"),
            error = root.optNullableString("error")
        )
    }

    internal fun parseAccountsJson(rawJson: String): List<PontoAccount> {
        val root = JSONObject(rawJson)
        val arr = root.optJSONArray("accounts") ?: JSONArray()
        return buildList {
            for (i in 0 until arr.length()) {
                val obj = arr.optJSONObject(i) ?: continue
                val id = obj.optString("id", "").trim()
                if (id.isEmpty()) continue
                add(
                    PontoAccount(
                        id = id,
                        name = obj.optNullableString("name"),
                        holderName = obj.optNullableString("holderName"),
                        product = obj.optNullableString("product"),
                        subtype = obj.optNullableString("subtype"),
                        ibanLast4 = obj.optString("ibanLast4", ""),
                        referenceType = obj.optString("referenceType", "IBAN").ifBlank { "IBAN" },
                        currency = Money.normalizeCurrency(obj.optString("currency", "EUR")),
                        currentMinor = obj.optNullableLong("currentMinor"),
                        availableMinor = obj.optNullableLong("availableMinor"),
                        synchronizedAt = obj.optNullableString("synchronizedAt"),
                        authorizationExpiresAt = obj.optNullableString("authorizationExpiresAt"),
                        deprecated = obj.optBoolean("deprecated", false)
                    )
                )
            }
        }
    }

    internal fun parseTransactionsJson(rawJson: String): PontoTransactionsPage {
        val root = JSONObject(rawJson)
        val accountId = root.optString("accountId", "")
        val arr = root.optJSONArray("transactions") ?: JSONArray()
        val transactions = buildList {
            for (i in 0 until arr.length()) {
                val obj = arr.optJSONObject(i) ?: continue
                val id = obj.optString("id", "").trim()
                if (id.isEmpty()) continue
                add(
                    PontoTransaction(
                        id = id,
                        amountMinor = obj.optLong("amountMinor", 0L),
                        currency = Money.normalizeCurrency(obj.optString("currency", "EUR")),
                        description = obj.optNullableString("description"),
                        remittanceInformation = obj.optNullableString("remittanceInformation"),
                        remittanceInformationType = obj.optNullableString("remittanceInformationType"),
                        counterpartName = obj.optNullableString("counterpartName"),
                        counterpartIbanLast4 = obj.optString("counterpartIbanLast4", ""),
                        executionDate = obj.optNullableString("executionDate"),
                        valueDate = obj.optNullableString("valueDate"),
                        purposeCode = obj.optNullableString("purposeCode"),
                        bankTransactionCode = obj.optNullableString("bankTransactionCode"),
                        feeMinor = obj.optNullableLong("feeMinor"),
                        internalReference = obj.optNullableString("internalReference")
                    )
                )
            }
        }
        val nextCursor = root.optNullableString("nextCursor")
        return PontoTransactionsPage(
            accountId = accountId,
            transactions = transactions,
            nextCursor = nextCursor,
            hasMore = root.optBoolean("hasMore", nextCursor != null)
        )
    }

    internal fun parseSyncJson(rawJson: String): PontoSyncResult {
        val root = JSONObject(rawJson)
        val obj = root.optJSONObject("synchronization") ?: root
        val errorsArr = obj.optJSONArray("errors") ?: JSONArray()
        val errors = buildList {
            for (i in 0 until errorsArr.length()) {
                val e = errorsArr.optJSONObject(i) ?: continue
                add(
                    PontoSyncError(
                        code = e.optString("code", "sync_error"),
                        detail = e.optNullableString("detail")
                    )
                )
            }
        }
        return PontoSyncResult(
            id = obj.optString("id", ""),
            status = obj.optString("status", "pending"),
            resourceType = obj.optString("resourceType", "account"),
            resourceId = obj.optString("resourceId", ""),
            subtype = obj.optString("subtype", SUBTYPE_TRANSACTIONS),
            createdAt = obj.optNullableString("createdAt"),
            updatedAt = obj.optNullableString("updatedAt"),
            errors = errors
        )
    }

    private fun JSONObject.optNullableString(key: String): String? {
        if (!has(key) || isNull(key)) return null
        val value = optString(key, "").trim()
        return value.takeIf { it.isNotEmpty() && !it.equals("null", ignoreCase = true) }
    }

    private fun JSONObject.optNullableLong(key: String): Long? {
        if (!has(key) || isNull(key)) return null
        return optLong(key)
    }
}
