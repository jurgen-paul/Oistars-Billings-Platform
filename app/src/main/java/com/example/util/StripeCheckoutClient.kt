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

    private fun resolveCheckoutSessionEndpoint(): String? {
        val raw = validatedRawUrl() ?: return null
        return if (
            raw.endsWith("/create-checkout-session") ||
            raw.endsWith("/api/create-checkout-session")
        ) {
            raw
        } else {
            "$raw/api/create-checkout-session"
        }
    }

    fun isConfigured(): Boolean = resolveBackendOrigin() != null

    fun buildCheckoutPageUrl(invoice: Invoice): Uri? {
        val origin = resolveBackendOrigin() ?: return null
        val mode = if (invoice.isRecurring) "subscription" else "payment"
        return Uri.parse("$origin/checkout.html")
            .buildUpon()
            .appendQueryParameter("mode", mode)
            .appendQueryParameter("invoice_id", invoice.id.toString())
            .appendQueryParameter("invoice_number", invoice.invoiceNumber)
            .build()
    }

    /**
     * Opens the embedded Stripe Checkout Form page (Dahlia SDK) in the user's browser.
     * The page itself calls POST /api/create-checkout-session and mounts the Stripe iframe.
     */
    fun openEmbeddedCheckout(context: Context, invoice: Invoice): Result<Uri> {
        val checkoutUri = buildCheckoutPageUrl(invoice)
            ?: return Result.failure(
                IllegalStateException(
                    "CHECKOUT_BACKEND_URL is not configured. See STRIPE_INTEGRATION_TODO.md."
                )
            )

        val intent = Intent(Intent.ACTION_VIEW, checkoutUri).apply {
            addCategory(Intent.CATEGORY_BROWSABLE)
        }
        return try {
            context.startActivity(intent)
            Result.success(checkoutUri)
        } catch (e: ActivityNotFoundException) {
            Result.failure(IllegalStateException("No browser available to open Stripe Checkout.", e))
        }
    }

    /**
     * Launches Stripe Checkout from an unpaid invoice:
     * - If the backend returns `{ "url": "https://checkout.stripe.com/..." }` (e.g. FastAPI `backend/main.py`),
     *   opens that hosted Stripe Checkout URL directly after validating the scheme and host.
     * - If the backend returns `{ "client_secret": "..." }` (e.g. Node.js `server/server.js`),
     *   opens the hosted embedded Checkout form page (`checkout.html`).
     */
    suspend fun launchCheckout(context: Context, invoice: Invoice): Result<Uri> {
        val targetResult = resolveCheckoutLaunchTarget(invoice)
        return targetResult.mapCatching { targetUri ->
            val intent = Intent(Intent.ACTION_VIEW, targetUri).apply {
                addCategory(Intent.CATEGORY_BROWSABLE)
            }
            try {
                context.startActivity(intent)
                targetUri
            } catch (e: ActivityNotFoundException) {
                throw IllegalStateException("No browser available to open Stripe Checkout.", e)
            }
        }
    }

    private suspend fun resolveCheckoutLaunchTarget(invoice: Invoice): Result<Uri> =
        withContext(Dispatchers.IO) {
            val endpointUrl = resolveCheckoutSessionEndpoint()
                ?: return@withContext Result.failure(
                    IllegalStateException(
                        "CHECKOUT_BACKEND_URL is not configured. See STRIPE_INTEGRATION_TODO.md."
                    )
                )

            val mode = if (invoice.isRecurring) "subscription" else "payment"
            val payload = JSONObject()
                .put("mode", mode)
                .put("invoiceId", invoice.id.toString())
                .put("invoiceNumber", invoice.invoiceNumber)
                .toString()

            val request = Request.Builder()
                .url(endpointUrl)
                .post(payload.toRequestBody("application/json; charset=utf-8".toMediaType()))
                .build()

            runCatching {
                httpClient.newCall(request).execute().use { response ->
                    val bodyText = response.body?.string().orEmpty()
                    if (!response.isSuccessful) {
                        val serverError = runCatching {
                            val obj = JSONObject(bodyText)
                            obj.optString("error").ifBlank { obj.optString("detail") }
                        }.getOrNull().orEmpty()
                        throw IllegalStateException(
                            serverError.ifBlank { "Checkout session request failed (${response.code})." }
                        )
                    }
                    val json = JSONObject(bodyText)
                    val hostedUrl = json.optString("url")
                    if (hostedUrl.isNotBlank() && hostedUrl != "null") {
                        validateStripeCheckoutUrl(hostedUrl)
                    } else if (json.optString("client_secret").isNotBlank()) {
                        buildCheckoutPageUrl(invoice)
                            ?: throw IllegalStateException("CHECKOUT_BACKEND_URL is not configured.")
                    } else {
                        throw IllegalStateException(
                            "Server response did not include url or client_secret."
                        )
                    }
                }
            }
        }

    private fun validateStripeCheckoutUrl(rawUrl: String): Uri {
        val uri = Uri.parse(rawUrl.trim())
        val scheme = uri.scheme?.lowercase()
        val host = uri.host?.lowercase().orEmpty()
        val isStripeHost = host == "stripe.com" || host.endsWith(".stripe.com")
        if (scheme != "https" || !isStripeHost) {
            throw IllegalStateException("Server returned an unexpected Stripe Checkout URL.")
        }
        return uri
    }

    /**
     * Calls POST /create-checkout-session (or /api/create-checkout-session) and returns the
     * Checkout Session client_secret for embedded form integrations.
     */
    suspend fun createCheckoutSession(
        mode: String,
        invoiceId: Long,
        invoiceNumber: String
    ): Result<String> = withContext(Dispatchers.IO) {
        val endpointUrl = resolveCheckoutSessionEndpoint()
            ?: return@withContext Result.failure(
                IllegalStateException(
                    "CHECKOUT_BACKEND_URL is not configured. See STRIPE_INTEGRATION_TODO.md."
                )
            )

        val safeMode = if (mode == "payment") "payment" else "subscription"
        val payload = JSONObject()
            .put("mode", safeMode)
            .put("invoiceId", invoiceId.toString())
            .put("invoiceNumber", invoiceNumber)
            .toString()

        val request = Request.Builder()
            .url(endpointUrl)
            .post(payload.toRequestBody("application/json; charset=utf-8".toMediaType()))
            .build()

        runCatching {
            httpClient.newCall(request).execute().use { response ->
                val bodyText = response.body?.string().orEmpty()
                if (!response.isSuccessful) {
                    val serverError = runCatching {
                        val obj = JSONObject(bodyText)
                        obj.optString("error").ifBlank { obj.optString("detail") }
                    }.getOrNull().orEmpty()
                    throw IllegalStateException(
                        serverError.ifBlank { "Checkout session request failed (${response.code})." }
                    )
                }
                val clientSecret = JSONObject(bodyText).optString("client_secret")
                if (clientSecret.isBlank()) {
                    throw IllegalStateException("Server response did not include client_secret.")
                }
                clientSecret
            }
        }
    }
}
