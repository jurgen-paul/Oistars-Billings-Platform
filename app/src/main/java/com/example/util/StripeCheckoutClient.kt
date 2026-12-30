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

    private fun normalizedBackendUrl(): String? {
        val raw = BuildConfig.CHECKOUT_BACKEND_URL.trim().trimEnd('/')
        if (raw.isEmpty()) return null
        val uri = runCatching { Uri.parse(raw) }.getOrNull() ?: return null
        val scheme = uri.scheme?.lowercase()
        if (scheme != "http" && scheme != "https") return null
        if (uri.host.isNullOrBlank()) return null
        return raw
    }

    fun isConfigured(): Boolean = normalizedBackendUrl() != null

    fun buildCheckoutPageUrl(invoice: Invoice): Uri? {
        val baseUrl = normalizedBackendUrl() ?: return null
        val mode = if (invoice.isRecurring) "subscription" else "payment"
        return Uri.parse("$baseUrl/checkout.html")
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
     * Calls POST /api/create-checkout-session and returns the Checkout Session client_secret.
     */
    suspend fun createCheckoutSession(
        mode: String,
        invoiceId: Long,
        invoiceNumber: String
    ): Result<String> = withContext(Dispatchers.IO) {
        val baseUrl = normalizedBackendUrl()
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
            .url("$baseUrl/api/create-checkout-session")
            .post(payload.toRequestBody("application/json; charset=utf-8".toMediaType()))
            .build()

        runCatching {
            httpClient.newCall(request).execute().use { response ->
                val bodyText = response.body?.string().orEmpty()
                if (!response.isSuccessful) {
                    val serverError = runCatching {
                        JSONObject(bodyText).optString("error")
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
