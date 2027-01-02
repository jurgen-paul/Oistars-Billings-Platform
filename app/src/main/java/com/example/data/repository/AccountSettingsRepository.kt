package com.example.data.repository

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.accountSettingsDataStore: DataStore<Preferences> by preferencesDataStore(
    name = "account_settings"
)

enum class ThemeMode(val label: String) {
    SYSTEM("System"),
    LIGHT("Light"),
    DARK("Dark");

    companion object {
        fun fromName(raw: String?): ThemeMode =
            entries.firstOrNull { it.name.equals(raw, ignoreCase = true) } ?: SYSTEM
    }
}

data class AccountSettings(
    val companyName: String = AccountSettingsRepository.DEFAULT_COMPANY_NAME,
    val ownerName: String = "",
    val ownerEmail: String = AccountSettingsRepository.DEFAULT_OWNER_EMAIL,
    val defaultCurrency: String = "EUR",
    val themeMode: ThemeMode = ThemeMode.SYSTEM,
    val googleFormUrl: String = AccountSettingsRepository.DEFAULT_GOOGLE_FORM_URL,
    val acceptedTerms: Boolean = false,
    val onboardingCompleted: Boolean = false,
    val hasSeededSampleData: Boolean = false
)

/**
 * Local DataStore-backed preferences for new-user account setup, appearance,
 * and the Contact Client Services Google Form link.
 * Sensitive credentials (ADMIN_API_KEY, raw IBANs) are never stored here.
 */
class AccountSettingsRepository(context: Context) {

    private val dataStore = context.applicationContext.accountSettingsDataStore

    private object Keys {
        val COMPANY_NAME = stringPreferencesKey("company_name")
        val OWNER_NAME = stringPreferencesKey("owner_name")
        val OWNER_EMAIL = stringPreferencesKey("owner_email")
        val DEFAULT_CURRENCY = stringPreferencesKey("default_currency")
        val THEME_MODE = stringPreferencesKey("theme_mode")
        val GOOGLE_FORM_URL = stringPreferencesKey("google_form_url")
        val ACCEPTED_TERMS = booleanPreferencesKey("accepted_terms")
        val ONBOARDING_COMPLETED = booleanPreferencesKey("onboarding_completed")
        val HAS_SEEDED_SAMPLE_DATA = booleanPreferencesKey("has_seeded_sample_data")
    }

    val settings: Flow<AccountSettings> = dataStore.data.map { prefs ->
        AccountSettings(
            companyName = prefs[Keys.COMPANY_NAME].orEmpty().ifBlank { DEFAULT_COMPANY_NAME },
            ownerName = prefs[Keys.OWNER_NAME].orEmpty(),
            ownerEmail = prefs[Keys.OWNER_EMAIL].orEmpty().ifBlank { DEFAULT_OWNER_EMAIL },
            defaultCurrency = prefs[Keys.DEFAULT_CURRENCY].orEmpty().ifBlank { "EUR" },
            themeMode = ThemeMode.fromName(prefs[Keys.THEME_MODE]),
            googleFormUrl = prefs[Keys.GOOGLE_FORM_URL].orEmpty().ifBlank { DEFAULT_GOOGLE_FORM_URL },
            acceptedTerms = prefs[Keys.ACCEPTED_TERMS] ?: false,
            onboardingCompleted = prefs[Keys.ONBOARDING_COMPLETED] ?: false,
            hasSeededSampleData = prefs[Keys.HAS_SEEDED_SAMPLE_DATA] ?: false
        )
    }

    suspend fun saveProfile(
        companyName: String,
        ownerName: String,
        ownerEmail: String,
        defaultCurrency: String,
        acceptedTerms: Boolean
    ) {
        dataStore.edit { prefs ->
            prefs[Keys.COMPANY_NAME] = companyName.trim().ifBlank { DEFAULT_COMPANY_NAME }
            prefs[Keys.OWNER_NAME] = ownerName.trim()
            prefs[Keys.OWNER_EMAIL] = ownerEmail.trim().ifBlank { DEFAULT_OWNER_EMAIL }
            prefs[Keys.DEFAULT_CURRENCY] = defaultCurrency.trim().uppercase().ifBlank { "EUR" }
            prefs[Keys.ACCEPTED_TERMS] = acceptedTerms
            prefs[Keys.ONBOARDING_COMPLETED] = acceptedTerms && companyName.isNotBlank()
        }
    }

    suspend fun updateThemeMode(mode: ThemeMode) {
        dataStore.edit { prefs ->
            prefs[Keys.THEME_MODE] = mode.name
        }
    }

    suspend fun saveGoogleFormUrl(url: String) {
        dataStore.edit { prefs ->
            prefs[Keys.GOOGLE_FORM_URL] = url.trim()
        }
    }

    suspend fun markSampleDataSeeded() {
        dataStore.edit { prefs ->
            prefs[Keys.HAS_SEEDED_SAMPLE_DATA] = true
        }
    }

    companion object {
        const val DEFAULT_COMPANY_NAME = "OISTARS"
        const val DEFAULT_OWNER_EMAIL = "joeyaleskantelt1@gmail.com"
        const val DEFAULT_GOOGLE_FORM_URL =
            "https://docs.google.com/forms/d/e/1FAIpQLSdnvstrpUUPVZK2blnYXjPS_HmDaEyDbIyybh1ajy9qStnB1w/viewform?usp=publish-editor"

        val SUPPORTED_CURRENCIES = listOf("USD", "EUR", "GBP", "CHF", "CAD", "AUD", "JPY", "INR")
    }
}
