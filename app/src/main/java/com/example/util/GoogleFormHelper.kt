package com.example.util

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.net.Uri

/**
 * Validates and safely launches or shares owner-configured Google Form links.
 * Restricts targets strictly to HTTPS Google Forms hosts.
 */
object GoogleFormHelper {

    fun isValidGoogleFormUrl(rawUrl: String): Boolean {
        val trimmed = rawUrl.trim()
        if (trimmed.isEmpty()) return false
        val uri = runCatching { Uri.parse(trimmed) }.getOrNull() ?: return false
        if (uri.scheme?.lowercase() != "https") return false
        val host = uri.host?.lowercase().orEmpty()
        val path = uri.path.orEmpty()
        return (host == "forms.gle" && path.length > 1) ||
            (host == "docs.google.com" && path.startsWith("/forms/"))
    }

    fun openForm(context: Context, rawUrl: String): Result<Unit> {
        val trimmed = rawUrl.trim()
        if (!isValidGoogleFormUrl(trimmed)) {
            return Result.failure(
                IllegalArgumentException("Enter a valid https://docs.google.com/forms/... or https://forms.gle/... link.")
            )
        }
        val intent = Intent(Intent.ACTION_VIEW, Uri.parse(trimmed)).apply {
            addCategory(Intent.CATEGORY_BROWSABLE)
        }
        return try {
            context.startActivity(intent)
            Result.success(Unit)
        } catch (e: ActivityNotFoundException) {
            Result.failure(IllegalStateException("No browser available to open Google Form.", e))
        }
    }

    fun shareFormLink(context: Context, rawUrl: String, companyName: String): Result<Unit> {
        val trimmed = rawUrl.trim()
        if (!isValidGoogleFormUrl(trimmed)) {
            return Result.failure(
                IllegalArgumentException("Save a valid Google Form link before sharing.")
            )
        }
        val label = companyName.ifBlank { "OISTARS" }
        val shareIntent = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_SUBJECT, "$label — Contact Client Services")
            putExtra(Intent.EXTRA_TEXT, "Contact $label client services via our Google Form:\n$trimmed")
        }
        return try {
            context.startActivity(Intent.createChooser(shareIntent, "Share Contact Client Services Form"))
            Result.success(Unit)
        } catch (e: ActivityNotFoundException) {
            Result.failure(IllegalStateException("No app available to share this link.", e))
        }
    }
}
