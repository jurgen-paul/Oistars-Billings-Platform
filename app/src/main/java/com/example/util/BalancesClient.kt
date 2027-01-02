package com.example.util

import com.example.data.repository.StripePayoutRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONArray
import org.json.JSONObject
import java.util.concurrent.TimeUnit

data class CurrencyBalance(
    val amountMinor: Long,
    val currency: String
)

data class StripeAccountBalance(
    val account: String,
    val livemode: Boolean,
    val available: List<CurrencyBalance>,
    val pending: List<CurrencyBalance>
)

data class IngAccountBalance(
    val name: String?,
    val ibanLast4: String,
    val currency: String,
    val currentMinor: Long?,
    val availableMinor: Long?
)

data class BalanceSourceResult<T>(
    val ok: Boolean,
    val accounts: List<T>
)

data class BalancesSnapshot(
    val fetchedAt: String,
    val stripe: BalanceSourceResult<StripeAccountBalance>,
    val ing: BalanceSourceResult<IngAccountBalance>
)

/**
 * Authenticated client for `GET /api/balances` on `server/server.js`.
 * Never masks a failed source as zero balances.
 */
object BalancesClient {

    private val httpClient: OkHttpClient by lazy {
        OkHttpClient.Builder()
            .connectTimeout(15, TimeUnit.SECONDS)
            .readTimeout(25, TimeUnit.SECONDS)
            .build()
    }

    fun isConfigured(): Boolean = StripeCheckoutClient.resolveBackendOrigin() != null

    suspend fun fetchBalances(apiKey: String = BackendAuth.current): Result<BalancesSnapshot> =
        withContext(Dispatchers.IO) {
            runCatching {
                val origin = StripeCheckoutClient.resolveBackendOrigin()
                    ?: error("CHECKOUT_BACKEND_URL is not configured.")
                if (apiKey.isBlank()) {
                    error(StripePayoutRepository.INVALID_API_KEY_MESSAGE)
                }
                val request = Request.Builder()
                    .url("$origin/api/balances")
                    .header("Authorization", "Bearer $apiKey")
                    .get()
                    .build()
                httpClient.newCall(request).execute().use { response ->
                    val bodyText = response.body?.string().orEmpty()
                    if (response.code == 401) {
                        error(StripePayoutRepository.INVALID_API_KEY_MESSAGE)
                    }
                    if (!response.isSuccessful) {
                        val msg = runCatching { JSONObject(bodyText).optString("error") }
                            .getOrNull()
                            ?.takeIf { it.isNotBlank() }
                            ?: "Balance request failed (${response.code})."
                        error(msg)
                    }
                    parseBalancesJson(bodyText)
                }
            }
        }

    internal fun parseBalancesJson(rawJson: String): BalancesSnapshot {
        val root = JSONObject(rawJson)
        val fetchedAt = root.optString("fetchedAt", "")

        val stripeObj = root.optJSONObject("stripe")
        val stripeOk = stripeObj?.optBoolean("ok", false) ?: false
        val stripeArr = stripeObj?.optJSONArray("accounts") ?: JSONArray()
        val stripeAccounts = buildList {
            for (i in 0 until stripeArr.length()) {
                val acc = stripeArr.optJSONObject(i) ?: continue
                add(
                    StripeAccountBalance(
                        account = acc.optString("account", "platform"),
                        livemode = acc.optBoolean("livemode", false),
                        available = parseCurrencyList(acc.optJSONArray("available")),
                        pending = parseCurrencyList(acc.optJSONArray("pending"))
                    )
                )
            }
        }

        val ingObj = root.optJSONObject("ing")
        val ingOk = ingObj?.optBoolean("ok", false) ?: false
        val ingArr = ingObj?.optJSONArray("accounts") ?: JSONArray()
        val ingAccounts = buildList {
            for (i in 0 until ingArr.length()) {
                val acc = ingArr.optJSONObject(i) ?: continue
                val current = if (acc.has("current") && !acc.isNull("current")) acc.optLong("current") else null
                val available = if (acc.has("available") && !acc.isNull("available")) acc.optLong("available") else null
                add(
                    IngAccountBalance(
                        name = acc.optString("name").takeIf { it.isNotBlank() && it != "null" },
                        ibanLast4 = acc.optString("ibanLast4", ""),
                        currency = Money.normalizeCurrency(acc.optString("currency", "EUR")),
                        currentMinor = current,
                        availableMinor = available
                    )
                )
            }
        }

        return BalancesSnapshot(
            fetchedAt = fetchedAt,
            stripe = BalanceSourceResult(ok = stripeOk, accounts = stripeAccounts),
            ing = BalanceSourceResult(ok = ingOk, accounts = ingAccounts)
        )
    }

    private fun parseCurrencyList(array: JSONArray?): List<CurrencyBalance> {
        if (array == null) return emptyList()
        return buildList {
            for (i in 0 until array.length()) {
                val item = array.optJSONObject(i) ?: continue
                add(
                    CurrencyBalance(
                        amountMinor = item.optLong("amount", 0L),
                        currency = Money.normalizeCurrency(item.optString("currency", "EUR"))
                    )
                )
            }
        }
    }
}
