package com.example.util

import android.content.Context

/**
 * Runtime backend configuration typed by the business owner.
 * Stored privately on-device (excluded from backups, never compiled into the APK).
 */
object BackendAuth {
    private const val PREFS_NAME = "backend_auth"
    private const val KEY_API_KEY = "api_key"
    private const val KEY_BACKEND_URL = "checkout_backend_url"

    private fun prefs(context: Context) =
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    fun key(context: Context): String? = prefs(context).getString(KEY_API_KEY, null)

    fun save(context: Context, key: String) {
        prefs(context).edit().putString(KEY_API_KEY, key.trim()).apply()
    }

    fun backendUrl(context: Context): String? = prefs(context).getString(KEY_BACKEND_URL, null)

    fun saveBackendUrl(context: Context, url: String) {
        val trimmed = url.trim().trimEnd('/')
        val editor = prefs(context).edit()
        if (trimmed.isEmpty()) {
            editor.remove(KEY_BACKEND_URL)
        } else {
            editor.putString(KEY_BACKEND_URL, trimmed)
        }
        editor.apply()
    }

    @Volatile var current: String = ""
    @Volatile var currentBackendUrl: String = ""
}
