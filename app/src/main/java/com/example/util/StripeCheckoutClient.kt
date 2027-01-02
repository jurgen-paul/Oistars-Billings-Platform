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

data class BackendHealth(
    val origin: String,
    val ok: Boolean,
    val checkoutConfigured: Boolean,
    val payoutConfigured: Boolean,
    val adminKeyConfigured: Boolean,
    val webhookConfigured: Boolean,
    val balancesConfigured: Boolean
)

/**
 * Client-side helper for launching the hosted Stripe Embedded Checkout Form
 * served by `server/server.js`. Supports a runtime CHECKOUT_BACKEND_URL override
 * (falling back to BuildConfig.CHECKOUT_BACKEND_URL from .env / Secrets panel).
 * Secret keys remain strictly server-side.
 */
object StripeCheckoutClient {

    private val httpClient: OkHttpClient by lazy {
        OkHttpClient.Builder()
            .connectTimeout(15, TimeUnit.SECONDS)
            .readTimeout(20, TimeUnit.SECONDS)
            .build()
    }

    private val PLACEHOLDER_HOSTS = setOf("your-backend-domain", "example.com")
    private val LOCAL_HTTP_HOSTS = setOf("localhost", "127.0.0.1", "10.0.2.2")

    fun normalizeOrigin(rawUrl: String): String? {
        val raw = rawUrl.trim().trimEnd('/')
        if (raw.isEmpty()) return null
        val uri = runCatching { Uri.parse(raw) }.getOrNull() ?: return null
        val scheme = uri.scheme?.lowercase()
        val host = uri.host?.lowercase().orEmpty()
        if (host.isBlank() || host in PLACEHOLDER_HOSTS) return null
        val allowedScheme = when (scheme) {
            "https" -> true
            "http" -> host in LOCAL_HTTP_HOSTS
            else -> false
        }
        if (!allowedScheme) return null
        return raw
            .removeSuffix("/api/create-checkout-session")
            .removeSuffix("/create-checkout-session")
            .trimEnd('/')
            .takeIf { it.isNotEmpty() }
    }

    private fun rawConfiguredUrl(): String {
        val runtimeOverride = BackendAuth.currentBackendUrl.trim()
        return if (runtimeOverride.isNotEmpty()) runtimeOverride else BuildConfig.CHECKOUT_BACKEND_URL.trim()
    }

    internal fun resolveBackendOrigin(): String? = normalizeOrigin(rawConfiguredUrl())

    fun currentDisplayUrl(): String = resolveBackendOrigin() ?: rawConfiguredUrl()

    fun isConfigured(): Boolean = resolveBackendOrigin() != null

    /**
     * Checks `GET /api/health` on either a candidate URL or the currently configured backend.
     * Never sends ADMIN_API_KEY or any secret credentials.
     */
    suspend fun checkHealth(candidateUrl: String? = null): Result<BackendHealth> =
        withContext(Dispatchers.IO) {
            runCatching {
                val target = candidateUrl?.trim().takeUnless { it.isNullOrEmpty() } ?: rawConfiguredUrl()
                val origin = normalizeOrigin(target)
                    ?: error("Enter a valid https:// URL (or http://10.0.2.2:8000 / http://localhost:8000 for local dev).")
                val request = Request.Builder()
                    .url("$origin/api/health")
                    .get()
                    .build()
                httpClient.newCall(request).execute().use { response ->
                    val bodyText = response.body?.string().orEmpty()
                    if (!response.isSuccessful) {
                        error("Health check failed (HTTP ${response.code}).")
                    }
                    val json = JSONObject(bodyText)
                    BackendHealth(
                        origin = origin,
                        ok = json.optBoolean("ok", false),
                        checkoutConfigured = json.optBoolean("checkoutConfigured", false),
                        payoutConfigured = json.optBoolean("payoutConfigured", false),
                        adminKeyConfigured = json.optBoolean("adminKeyConfigured", false),
                        webhookConfigured = json.optBoolean("webhookConfigured", false),
                        balancesConfigured = json.optBoolean("balancesConfigured", false)
                    )
                }
            }
        }

    data class CheckoutResult(val paid: Boolean, val sessionId: String?)

    data class PaymentLinkResult(
        val paid: Boolean,
        val url: String?,
        val sessionId: String?
    )

    /**
     * Registers the invoice on the backend (authenticated) and returns either the already-paid
     * confirmation or a tokenized shareable payment URL suitable for QR codes and messaging.
     * The returned URL contains only a random opaque token—never secrets or PII.
     */
    suspend fun createPaymentLink(invoice: Invoice, currency: String): Result<PaymentLinkResult> =
        withContext(Dispatchers.IO) {
            runCatching {
                val origin = resolveBackendOrigin()
                    ?: error("CHECKOUT_BACKEND_URL is not configured.")
                val dueMinor = if (invoice.isRecurring) {
                    invoice.totalAmountMinor
                } else {
                    (invoice.totalAmountMinor - invoice.amountPaidMinor).coerceAtLeast(0L)
                }
                val interval: Any = if (!invoice.isRecurring) {
                    JSONObject.NULL
                } else {
                    BillingIntervals.toStripeInterval(invoice.recurringInterval)
                        ?: error("Unsupported recurring interval for Stripe Checkout: ${invoice.recurringInterval}")
                }
                val payload = JSONObject()
                    .put("invoiceId", invoice.id.toString())
                    .put("invoiceNumber", invoice.invoiceNumber)
                    .put("amountMinor", dueMinor)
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
                    if (!response.isSuccessful) {
                        error(json.optString("error", "Request failed (${response.code})."))
                    }
                    if (json.optBoolean("paid", false)) {
                        PaymentLinkResult(
                            paid = true,
                            url = null,
                            sessionId = json.optString("sessionId").takeIf { it.isNotBlank() }
                        )
                    } else {
                        val token = json.getString("token")
                        val uri = Uri.parse("$origin/checkout.html").buildUpon()
                            .appendQueryParameter("token", token)
                            .build()
                        PaymentLinkResult(
                            paid = false,
                            url = uri.toString(),
                            sessionId = null
                        )
                    }
                }
            }
        }

    /**
     * Registers the invoice on the backend (authenticated). If it is already paid, reports that;
     * otherwise opens the payment page. The page URL holds only a random token.
     */
    suspend fun launchCheckout(context: Context, invoice: Invoice, currency: String): Result<CheckoutResult> {
        return createPaymentLink(invoice, currency).mapCatching { link ->
            if (link.paid) {
                CheckoutResult(true, link.sessionId)
            } else {
                val url = link.url ?: error("Payment link URL was empty.")
                try {
                    context.startActivity(
                        Intent(Intent.ACTION_VIEW, Uri.parse(url))
                            .addCategory(Intent.CATEGORY_BROWSABLE)
                    )
                } catch (e: ActivityNotFoundException) {
                    throw IllegalStateException("No browser available to open Stripe Checkout.", e)
                }
                CheckoutResult(false, null)
            }
        }
    }

    /**
     * Opens a previously generated payment link URL in the device browser.
     */
    fun openCheckoutUrl(context: Context, url: String): Result<Unit> = runCatching {
        context.startActivity(
            Intent(Intent.ACTION_VIEW, Uri.parse(url))
                .addCategory(Intent.CATEGORY_BROWSABLE)
        )
    }.recoverCatching { e ->
        if (e is ActivityNotFoundException) {
            throw IllegalStateException("No browser available to open Stripe Checkout.", e)
        } else {
            throw e
        }
    }
}
