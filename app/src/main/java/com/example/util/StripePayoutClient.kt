package com.example.util

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.net.Uri
import com.example.BuildConfig
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONObject
import java.util.concurrent.TimeUnit

data class PayoutDestinationInfo(
    val type: String, // "bank_account" or "card"
    val label: String,
    val last4: String?,
    val currency: String,
    val defaultForCurrency: Boolean,
    val country: String? = null,
    val isIban: Boolean = false
)

data class PayoutScheduleInfo(
    val interval: String,
    val delayDays: Int?
)

data class RecentPayoutItem(
    val id: String,
    val amountMinor: Long,
    val currency: String,
    val status: String,
    val arrivalDate: Long?
)

data class PayoutStatus(
    val configured: Boolean = false,
    val accountId: String? = null,
    val payoutsEnabled: Boolean = false,
    val chargesEnabled: Boolean = false,
    val detailsSubmitted: Boolean = false,
    val requirementsDue: List<String> = emptyList(),
    val destination: PayoutDestinationInfo? = null,
    val payoutSchedule: PayoutScheduleInfo? = null,
    val recentPayouts: List<RecentPayoutItem> = emptyList(),
    val ownerEmail: String? = null,
    val companyName: String? = null,
    val note: String? = null
)

/**
 * Client helper for managing the business's Stripe Connect Express payout destination
 * via the hosted backend (`server/server.js`). Raw bank account and routing details are
 * never collected, transmitted, or stored by the Android app.
 */
object StripePayoutClient {

    private val httpClient: OkHttpClient by lazy {
        OkHttpClient.Builder()
            .connectTimeout(15, TimeUnit.SECONDS)
            .readTimeout(25, TimeUnit.SECONDS)
            .addInterceptor { chain ->
                val request = chain.request()
                if (request.header("Authorization") != null) {
                    chain.proceed(request)
                } else {
                    chain.proceed(
                        request.newBuilder()
                            .header("Authorization", "Bearer ${BackendAuth.current}")
                            .build()
                    )
                }
            }
            .build()
    }

    private fun normalizedBackendUrl(): String? = StripeCheckoutClient.resolveBackendOrigin()

    fun isConfigured(): Boolean = normalizedBackendUrl() != null

    suspend fun fetchPayoutStatus(): Result<PayoutStatus> = withContext(Dispatchers.IO) {
        val baseUrl = normalizedBackendUrl()
            ?: return@withContext Result.failure(
                IllegalStateException(
                    "CHECKOUT_BACKEND_URL is not configured. Tap the key icon to set your backend URL (see server/DEPLOY.md)."
                )
            )

        val request = Request.Builder()
            .url("$baseUrl/api/payout/status")
            .get()
            .build()

        runCatching {
            httpClient.newCall(request).execute().use { response ->
                val bodyText = response.body?.string().orEmpty()
                if (!response.isSuccessful) {
                    val serverError = parseServerError(bodyText)
                    throw IllegalStateException(
                        serverError.ifBlank { "Unable to load payout status (${response.code})." }
                    )
                }
                parsePayoutStatus(JSONObject(bodyText))
            }
        }
    }

    suspend fun createOnboardingLink(
        country: String,
        email: String?
    ): Result<String> = withContext(Dispatchers.IO) {
        val baseUrl = normalizedBackendUrl()
            ?: return@withContext Result.failure(
                IllegalStateException(
                    "CHECKOUT_BACKEND_URL is not configured. Tap the key icon to set your backend URL (see server/DEPLOY.md)."
                )
            )

        val payload = JSONObject().apply {
            put("country", country.trim().uppercase())
            val trimmedEmail = email?.trim().orEmpty()
            if (trimmedEmail.isNotEmpty()) {
                put("email", trimmedEmail)
            }
        }.toString()

        val request = Request.Builder()
            .url("$baseUrl/api/payout/onboarding-link")
            .post(payload.toRequestBody("application/json; charset=utf-8".toMediaType()))
            .build()

        runCatching {
            httpClient.newCall(request).execute().use { response ->
                val bodyText = response.body?.string().orEmpty()
                if (!response.isSuccessful) {
                    val serverError = parseServerError(bodyText)
                    throw IllegalStateException(
                        serverError.ifBlank { "Unable to start payout setup (${response.code})." }
                    )
                }
                val url = JSONObject(bodyText).optString("url")
                validateStripeHostedUrl(url)
            }
        }
    }

    suspend fun createDashboardLink(): Result<String> = withContext(Dispatchers.IO) {
        val baseUrl = normalizedBackendUrl()
            ?: return@withContext Result.failure(
                IllegalStateException(
                    "CHECKOUT_BACKEND_URL is not configured. Tap the key icon to set your backend URL (see server/DEPLOY.md)."
                )
            )

        val request = Request.Builder()
            .url("$baseUrl/api/payout/dashboard-link")
            .post("{}".toRequestBody("application/json; charset=utf-8".toMediaType()))
            .build()

        runCatching {
            httpClient.newCall(request).execute().use { response ->
                val bodyText = response.body?.string().orEmpty()
                if (!response.isSuccessful) {
                    val serverError = parseServerError(bodyText)
                    throw IllegalStateException(
                        serverError.ifBlank { "Unable to open Stripe payout dashboard (${response.code})." }
                    )
                }
                val url = JSONObject(bodyText).optString("url")
                validateStripeHostedUrl(url)
            }
        }
    }

    private val IBAN_REGEX = Regex("^[A-Z]{2}[0-9]{2}[A-Z0-9]{11,30}$")

    private val IBAN_COUNTRY_CURRENCIES = mapOf(
        "DE" to "EUR", "FR" to "EUR", "NL" to "EUR", "IE" to "EUR",
        "ES" to "EUR", "IT" to "EUR", "BE" to "EUR", "AT" to "EUR",
        "PT" to "EUR", "FI" to "EUR", "LU" to "EUR", "GR" to "EUR",
        "CY" to "EUR", "EE" to "EUR", "LT" to "EUR", "LV" to "EUR",
        "MT" to "EUR", "SI" to "EUR", "SK" to "EUR",
        "GB" to "GBP", "CH" to "CHF", "SE" to "SEK", "NO" to "NOK",
        "DK" to "DKK", "PL" to "PLN"
    )

    fun normalizeIban(raw: String): String =
        raw.filter { !it.isWhitespace() }.uppercase()

    fun isValidIban(raw: String): Boolean {
        val iban = normalizeIban(raw)
        if (!IBAN_REGEX.matches(iban)) return false
        val rearranged = iban.substring(4) + iban.substring(0, 4)
        var remainder = 0
        for (ch in rearranged) {
            when {
                ch in '0'..'9' -> remainder = (remainder * 10 + (ch - '0')) % 97
                ch in 'A'..'Z' -> {
                    val value = (ch - 'A') + 10
                    remainder = (remainder * 10 + (value / 10)) % 97
                    remainder = (remainder * 10 + (value % 10)) % 97
                }
                else -> return false
            }
        }
        return remainder == 1
    }

    fun defaultCurrencyForIban(raw: String): String {
        val country = normalizeIban(raw).take(2)
        return IBAN_COUNTRY_CURRENCIES[country] ?: "EUR"
    }

    fun allowedCurrenciesForIban(raw: String): List<String> {
        val country = normalizeIban(raw).take(2)
        val defaultCurrency = IBAN_COUNTRY_CURRENCIES[country] ?: return IBAN_COUNTRY_CURRENCIES.values.distinct()
        return if (defaultCurrency == "EUR") listOf("EUR") else listOf(defaultCurrency, "EUR")
    }

    fun isSupportedIbanCountry(raw: String): Boolean {
        val country = normalizeIban(raw).take(2)
        return country.length == 2 && IBAN_COUNTRY_CURRENCIES.containsKey(country)
    }

    suspend fun attachIbanDestination(
        iban: String,
        accountHolderName: String,
        currency: String,
        accountHolderType: String,
        ownerEmail: String? = null,
        adminApiKeyOverride: String? = null
    ): Result<PayoutDestinationInfo> = withContext(Dispatchers.IO) {
        val baseUrl = normalizedBackendUrl()
            ?: return@withContext Result.failure(
                IllegalStateException(
                    "CHECKOUT_BACKEND_URL is not configured. Tap the key icon to set your backend URL (see server/DEPLOY.md)."
                )
            )

        val normalizedIban = normalizeIban(iban)
        if (!isValidIban(normalizedIban)) {
            return@withContext Result.failure(
                IllegalArgumentException("Please enter a valid IBAN.")
            )
        }
        val country = normalizedIban.take(2)
        val allowedCurrencies = allowedCurrenciesForIban(normalizedIban)
        val safeCurrency = currency.trim().uppercase()
        if (safeCurrency !in allowedCurrencies) {
            return@withContext Result.failure(
                IllegalArgumentException(
                    "Currency $safeCurrency does not match $country IBANs (use ${allowedCurrencies.joinToString(" or ")})."
                )
            )
        }

        val payload = JSONObject().apply {
            put("iban", normalizedIban)
            put("accountHolderName", accountHolderName.trim())
            put("currency", safeCurrency)
            put("accountHolderType", accountHolderType.trim().lowercase())
            val trimmedEmail = ownerEmail?.trim().orEmpty()
            if (trimmedEmail.isNotEmpty()) {
                put("email", trimmedEmail)
            }
        }.toString()

        val requestBuilder = Request.Builder()
            .url("$baseUrl/api/payout/iban")
            .post(payload.toRequestBody("application/json; charset=utf-8".toMediaType()))
        val overrideKey = adminApiKeyOverride?.trim().orEmpty()
        if (overrideKey.isNotEmpty()) {
            requestBuilder.header("Authorization", "Bearer $overrideKey")
        }
        val request = requestBuilder.build()

        runCatching {
            httpClient.newCall(request).execute().use { response ->
                val bodyText = response.body?.string().orEmpty()
                if (!response.isSuccessful) {
                    val serverError = parseServerError(bodyText)
                    throw IllegalStateException(
                        serverError.ifBlank { "Unable to link IBAN destination (${response.code})." }
                    )
                }
                val destJson = JSONObject(bodyText).getJSONObject("destination")
                parseDestination(destJson)
            }
        }
    }

    private fun parseDestination(it: JSONObject): PayoutDestinationInfo =
        PayoutDestinationInfo(
            type = it.optString("type", "bank_account"),
            label = it.optString("label", "Bank Account"),
            last4 = it.optString("last4").takeIf { v -> v.isNotBlank() && v != "null" },
            currency = it.optString("currency", "USD"),
            defaultForCurrency = it.optBoolean("default_for_currency", true),
            country = it.optString("country").takeIf { v -> v.isNotBlank() && v != "null" },
            isIban = it.optBoolean("is_iban", false)
        )

    fun openStripeHostedUrl(context: Context, urlString: String): Result<Unit> {
        val validated = runCatching { validateStripeHostedUrl(urlString) }
            .getOrElse { return Result.failure(it) }

        val intent = Intent(Intent.ACTION_VIEW, Uri.parse(validated)).apply {
            addCategory(Intent.CATEGORY_BROWSABLE)
        }
        return try {
            context.startActivity(intent)
            Result.success(Unit)
        } catch (e: ActivityNotFoundException) {
            Result.failure(IllegalStateException("No browser available to open Stripe.", e))
        }
    }

    private fun validateStripeHostedUrl(rawUrl: String): String {
        val uri = Uri.parse(rawUrl.trim())
        val scheme = uri.scheme?.lowercase()
        val host = uri.host?.lowercase().orEmpty()
        val isStripeHost = host == "stripe.com" || host.endsWith(".stripe.com")
        if (scheme != "https" || !isStripeHost) {
            throw IllegalStateException("Server returned an unexpected payout onboarding URL.")
        }
        return uri.toString()
    }

    private fun parseServerError(bodyText: String): String {
        return runCatching { JSONObject(bodyText).optString("error") }.getOrNull().orEmpty()
    }

    private fun parsePayoutStatus(json: JSONObject): PayoutStatus {
        val destJson = json.optJSONObject("destination")
        val destination = destJson?.let { parseDestination(it) }

        val scheduleJson = json.optJSONObject("payout_schedule")
        val schedule = scheduleJson?.let {
            PayoutScheduleInfo(
                interval = it.optString("interval", "daily"),
                delayDays = if (it.has("delay_days") && !it.isNull("delay_days")) {
                    it.optInt("delay_days")
                } else null
            )
        }

        val reqArray = json.optJSONArray("requirements_due")
        val requirements = buildList {
            if (reqArray != null) {
                for (i in 0 until reqArray.length()) {
                    val value = reqArray.optString(i)
                    if (value.isNotBlank()) add(value)
                }
            }
        }

        val payoutsArray = json.optJSONArray("recent_payouts")
        val recentPayouts = buildList {
            if (payoutsArray != null) {
                for (i in 0 until payoutsArray.length()) {
                    val p = payoutsArray.optJSONObject(i) ?: continue
                    add(
                        RecentPayoutItem(
                            id = p.optString("id"),
                            amountMinor = if (p.has("amount_minor") && !p.isNull("amount_minor")) {
                                p.optLong("amount_minor", 0L)
                            } else {
                                Math.round(p.optDouble("amount", 0.0) * 100.0)
                            },
                            currency = p.optString("currency", "EUR"),
                            status = p.optString("status", "pending"),
                            arrivalDate = if (p.has("arrival_date") && !p.isNull("arrival_date")) {
                                p.optLong("arrival_date")
                            } else null
                        )
                    )
                }
            }
        }

        return PayoutStatus(
            configured = json.optBoolean("configured", false),
            accountId = json.optString("account_id").takeIf { it.isNotBlank() && it != "null" },
            payoutsEnabled = json.optBoolean("payouts_enabled", false),
            chargesEnabled = json.optBoolean("charges_enabled", false),
            detailsSubmitted = json.optBoolean("details_submitted", false),
            requirementsDue = requirements,
            destination = destination,
            payoutSchedule = schedule,
            recentPayouts = recentPayouts,
            ownerEmail = json.optString("owner_email").takeIf { it.isNotBlank() && it != "null" },
            companyName = json.optString("company_name").takeIf { it.isNotBlank() && it != "null" },
            note = json.optString("note").takeIf { it.isNotBlank() && it != "null" }
        )
    }
}
