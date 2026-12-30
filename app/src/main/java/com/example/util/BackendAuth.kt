package com.example.util

import android.content.Context

/** Backend API key typed by the business owner. Never compiled into the APK, never backed up. */
object BackendAuth {
    private fun prefs(context: Context) =
        context.applicationContext.getSharedPreferences("backend_auth", Context.MODE_PRIVATE)

    fun key(context: Context): String? = prefs(context).getString("api_key", null)

    fun save(context: Context, key: String) {
        prefs(context).edit().putString("api_key", key.trim()).apply()
    }

    @Volatile var current: String = ""
}
