package com.example.util

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.net.Uri
import com.example.BuildConfig
import com.example.data.model.Invoice
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONObject
import java.util.concurrent.TimeUnit

/**
 * Client-side helper for launching the hosted Stripe Embedded Checkout Form
 * served by `server/server.js`. Only public config (backend URL and publishable
 * key) is ever read on Android; secret keys remain strictly server-side.
 */
object StripeCheckoutClient {

    private val httpClient: OkHttpClient by lazy {
        OkHttpClient.Builder()
            .connectTimeout(15, TimeUnit.SECONDS)
            .readTimeout(20, TimeUnit.SECONDS)
            .build()
    }

    private val PLACEHOLDER_HOSTS = setOf("your-backend-domain", "example.com")

    private fun validatedRawUrl(): String? {
        val raw = BuildConfig.CHECKOUT_BACKEND_URL.trim().trimEnd('/')
        if (raw.isEmpty()) return null
        val uri = runCatching { Uri.parse(raw) }.getOrNull() ?: return null
        val scheme = uri.scheme?.lowercase()
        val host = uri.host?.lowercase().orEmpty()
        if (scheme != "http" && scheme != "https") return null
        if (host.isBlank() || host in PLACEHOLDER_HOSTS) return null
        return raw
    }

    internal fun resolveBackendOrigin(): String? {
        val raw = validatedRawUrl() ?: return null
        return raw
            .removeSuffix("/api/create-checkout-session")
            .removeSuffix("/create-checkout-session")
            .trimEnd('/')
            .takeIf { it.isNotEmpty() }
    }

    fun isConfigured(): Boolean = resolveBackendOrigin() != null

    data class CheckoutResult(val paid: Boolean, val sessionId: String?)

    /**
     * Registers the invoice on the backend (authenticated). If it is already paid, reports that;
     * otherwise opens the payment page. The page URL holds only a random token.
     */
    suspend fun launchCheckout(context: Context, invoice: Invoice, currency: String): Result<CheckoutResult> {
        val registered = withContext(Dispatchers.IO) {
            runCatching {
                val origin = resolveBackendOrigin()
                    ?: error("CHECKOUT_BACKEND_URL is not configured.")
                val due = if (invoice.isRecurring) invoice.totalAmount else invoice.totalAmount - invoice.amountPaid
                val interval: Any = if (!invoice.isRecurring) JSONObject.NULL else when (invoice.recurringInterval) {
                    "Bi-weekly" -> "biweekly"
                    "Monthly" -> "monthly"
                    "Quarterly" -> "quarterly"
                    "Annual" -> "annual"
                    else -> error("Unknown recurring interval: ${invoice.recurringInterval}")
                }
                val payload = JSONObject()
                    .put("invoiceId", invoice.id.toString())
                    .put("invoiceNumber", invoice.invoiceNumber)
                    .put("amountMinor", Math.round(due * 100))
                    .put("currency", currency)
                    .put("interval", interval)
                    .toString()
                val request = Request.Builder()
                    .url("$origin/api/invoices")
                    .header("Authorization", "Bearer ${BackendAuth.current}")
                    .post(payload.toRequestBody("application/json; charset=utf-8".toMediaType()))
                    .build()
                httpClient.newCall(request).execute().use { response ->
                    val bodyText = response.body?.string().orEmpty()
                    val json = runCatching { JSONObject(bodyText) }.getOrElse { JSONObject() }
                    if (!response.isSuccessful) error(json.optString("error", "Request failed (${response.code})."))
                    origin to json
                }
            }
        }
        return registered.mapCatching { (origin, json) ->
            if (json.getBoolean("paid")) {
                CheckoutResult(true, json.optString("sessionId"))
            } else {
                val uri = Uri.parse("$origin/checkout.html").buildUpon()
                    .appendQueryParameter("token", json.getString("token"))
                    .build()
                try {
                    context.startActivity(Intent(Intent.ACTION_VIEW, uri).addCategory(Intent.CATEGORY_BROWSABLE))
                } catch (e: ActivityNotFoundException) {
                    throw IllegalStateException("No browser available to open Stripe Checkout.", e)
                }
                CheckoutResult(false, null)
            }
        }
    }
}
