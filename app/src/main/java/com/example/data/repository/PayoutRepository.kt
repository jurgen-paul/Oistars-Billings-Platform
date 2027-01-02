package com.example.data.repository

import android.content.Context
import com.example.util.BackendAuth
import com.example.util.PayoutDestinationInfo
import com.example.util.PayoutStatus
import com.example.util.StripePayoutClient

/**
 * Result wrapper distinguishing invalid/missing backend admin keys from other payout errors.
 */
sealed class PayoutResult<out T> {
    data class Success<T>(val data: T) : PayoutResult<T>()
    data class Failure(
        val message: String,
        val isAuthError: Boolean = false
    ) : PayoutResult<Nothing>()
}

/**
 * Repository contract for configuring and managing the owner's Stripe Connect Express
 * payout destination (including direct IBAN attachment and hosted onboarding).
 * Raw IBAN numbers are never persisted on device.
 */
interface PayoutRepository {
    fun isBackendConfigured(): Boolean
    fun hasBackendKey(): Boolean
    fun saveBackendKey(key: String)
    fun clearCachedBackendKey()

    fun normalizeIban(raw: String): String
    fun formatIbanDisplay(raw: String): String
    fun isValidIban(raw: String): Boolean
    fun defaultCurrencyForIban(raw: String): String
    fun allowedCurrenciesForIban(raw: String): List<String>
    fun supportedPayoutCountries(): List<String>
    fun supportedIbanCurrencies(): List<String>

    suspend fun fetchPayoutStatus(): PayoutResult<PayoutStatus>
    suspend fun linkIbanDestination(
        iban: String,
        accountHolderName: String,
        currency: String,
        accountHolderType: String,
        ownerEmail: String? = null
    ): PayoutResult<PayoutDestinationInfo>

    /**
     * Validates an owner-supplied ADMIN_API_KEY (32+ chars) and IBAN, calls the backend
     * with that exact key, and persists the key locally (excluded from backups/APK) only
     * after the request succeeds. Raw IBAN numbers are never stored or logged.
     */
    suspend fun configureAndLinkIbanWithAdminKey(
        adminApiKey: String,
        iban: String,
        accountHolderName: String,
        currency: String,
        accountHolderType: String,
        ownerEmail: String? = null
    ): PayoutResult<PayoutDestinationInfo>

    suspend fun createOnboardingLink(country: String, email: String?): PayoutResult<String>
    suspend fun createDashboardLink(): PayoutResult<String>
    fun openStripeHostedUrl(context: Context, url: String): PayoutResult<Unit>
}

class StripePayoutRepository(context: Context) : PayoutRepository {

    private val appContext: Context = context.applicationContext

    override fun isBackendConfigured(): Boolean = StripePayoutClient.isConfigured()

    override fun hasBackendKey(): Boolean = BackendAuth.current.isNotBlank()

    override fun saveBackendKey(key: String) {
        val trimmed = key.trim()
        BackendAuth.save(appContext, trimmed)
        BackendAuth.current = trimmed
    }

    override fun clearCachedBackendKey() {
        BackendAuth.current = ""
    }

    override fun normalizeIban(raw: String): String = StripePayoutClient.normalizeIban(raw)

    override fun formatIbanDisplay(raw: String): String =
        normalizeIban(raw).chunked(4).joinToString(" ")

    override fun isValidIban(raw: String): Boolean = StripePayoutClient.isValidIban(raw)

    override fun defaultCurrencyForIban(raw: String): String =
        StripePayoutClient.defaultCurrencyForIban(raw)

    override fun allowedCurrenciesForIban(raw: String): List<String> =
        StripePayoutClient.allowedCurrenciesForIban(raw)

    override fun supportedPayoutCountries(): List<String> = SUPPORTED_PAYOUT_COUNTRIES

    override fun supportedIbanCurrencies(): List<String> = SUPPORTED_IBAN_CURRENCIES

    override suspend fun fetchPayoutStatus(): PayoutResult<PayoutStatus> =
        StripePayoutClient.fetchPayoutStatus().toPayoutResult("Unable to load payout status.")

    override suspend fun linkIbanDestination(
        iban: String,
        accountHolderName: String,
        currency: String,
        accountHolderType: String,
        ownerEmail: String?
    ): PayoutResult<PayoutDestinationInfo> {
        val cleanName = accountHolderName.trim()
        if (cleanName.isEmpty()) {
            return PayoutResult.Failure("Account holder name is required.")
        }
        val normalizedIban = normalizeIban(iban)
        if (!isValidIban(normalizedIban)) {
            return PayoutResult.Failure("Please enter a valid IBAN (MOD-97 checksum failed).")
        }
        val allowedCurrencies = allowedCurrenciesForIban(normalizedIban)
        val safeCurrency = currency.trim().uppercase().takeIf { it in allowedCurrencies }
            ?: defaultCurrencyForIban(normalizedIban)
        val safeHolderType = if (accountHolderType.trim().lowercase() == "individual") {
            "individual"
        } else {
            "company"
        }
        val safeEmail = ownerEmail?.trim()?.takeIf { it.isNotEmpty() } ?: DEFAULT_OWNER_EMAIL
        return StripePayoutClient.attachIbanDestination(
            iban = normalizedIban,
            accountHolderName = cleanName,
            currency = safeCurrency,
            accountHolderType = safeHolderType,
            ownerEmail = safeEmail
        ).toPayoutResult("Unable to link IBAN destination.")
    }

    override suspend fun configureAndLinkIbanWithAdminKey(
        adminApiKey: String,
        iban: String,
        accountHolderName: String,
        currency: String,
        accountHolderType: String,
        ownerEmail: String?
    ): PayoutResult<PayoutDestinationInfo> {
        val trimmedKey = adminApiKey.trim()
        if (trimmedKey.length < MIN_ADMIN_KEY_LENGTH) {
            return PayoutResult.Failure(
                message = "ADMIN_API_KEY must be at least $MIN_ADMIN_KEY_LENGTH characters.",
                isAuthError = true
            )
        }
        val cleanName = accountHolderName.trim()
        if (cleanName.isEmpty()) {
            return PayoutResult.Failure("Account holder name is required.")
        }
        val normalizedIban = normalizeIban(iban)
        if (!isValidIban(normalizedIban)) {
            return PayoutResult.Failure("Please enter a valid IBAN (MOD-97 checksum failed).")
        }
        val allowedCurrencies = allowedCurrenciesForIban(normalizedIban)
        val safeCurrency = currency.trim().uppercase().takeIf { it in allowedCurrencies }
            ?: defaultCurrencyForIban(normalizedIban)
        val safeHolderType = if (accountHolderType.trim().lowercase() == "individual") {
            "individual"
        } else {
            "company"
        }
        val safeEmail = ownerEmail?.trim()?.takeIf { it.isNotEmpty() } ?: DEFAULT_OWNER_EMAIL
        val result = StripePayoutClient.attachIbanDestination(
            iban = normalizedIban,
            accountHolderName = cleanName,
            currency = safeCurrency,
            accountHolderType = safeHolderType,
            ownerEmail = safeEmail,
            adminApiKeyOverride = trimmedKey
        ).toPayoutResult(
            fallbackMessage = "Unable to link IBAN destination.",
            clearKeyOnAuthError = false
        )
        if (result is PayoutResult.Success) {
            saveBackendKey(trimmedKey)
        }
        return result
    }

    override suspend fun createOnboardingLink(country: String, email: String?): PayoutResult<String> {
        val safeCountry = country.trim().uppercase().takeIf { it in SUPPORTED_PAYOUT_COUNTRIES } ?: "DE"
        val cleanEmail = email?.trim()?.takeIf { it.isNotEmpty() }
        return StripePayoutClient.createOnboardingLink(
            country = safeCountry,
            email = cleanEmail
        ).toPayoutResult("Unable to start Stripe payout onboarding.")
    }

    override suspend fun createDashboardLink(): PayoutResult<String> =
        StripePayoutClient.createDashboardLink()
            .toPayoutResult("Unable to open Stripe payout dashboard.")

    override fun openStripeHostedUrl(context: Context, url: String): PayoutResult<Unit> =
        StripePayoutClient.openStripeHostedUrl(context, url)
            .toPayoutResult("Unable to open Stripe.")

    private fun <T> Result<T>.toPayoutResult(
        fallbackMessage: String,
        clearKeyOnAuthError: Boolean = true
    ): PayoutResult<T> =
        fold(
            onSuccess = { PayoutResult.Success(it) },
            onFailure = { error ->
                val msg = error.message?.takeIf { it.isNotBlank() } ?: fallbackMessage
                val isAuth = msg == INVALID_API_KEY_MESSAGE
                if (isAuth && clearKeyOnAuthError) {
                    BackendAuth.current = ""
                }
                PayoutResult.Failure(message = msg, isAuthError = isAuth)
            }
        )

    companion object {
        const val MIN_ADMIN_KEY_LENGTH = 32
        const val INVALID_API_KEY_MESSAGE = "Invalid backend API key."
        const val DEFAULT_COMPANY_NAME = "OISTARS"
        const val DEFAULT_OWNER_EMAIL = "joeyaleskantelt1@gmail.com"

        val SUPPORTED_PAYOUT_COUNTRIES = listOf(
            "DE", "FR", "NL", "IE", "ES", "IT", "BE", "AT", "GB", "CH", "SE", "NO", "DK", "PL", "US", "CA", "AU"
        )
        val SUPPORTED_IBAN_CURRENCIES = listOf("EUR", "GBP", "CHF", "SEK", "NOK", "DKK", "PLN")
    }
}
