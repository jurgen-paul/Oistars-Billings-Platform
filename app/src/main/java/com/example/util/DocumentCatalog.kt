package com.example.util

import android.content.Context

data class BundledDocument(
    val id: String,
    val title: String,
    val subtitle: String,
    val assetFileName: String,
    val category: String
)

/**
 * Loads real bundled documentation, legal policies, and user manuals offline
 * from app/src/main/assets/docs/.
 */
object DocumentCatalog {

    val items: List<BundledDocument> = listOf(
        BundledDocument(
            id = "user_manual",
            title = "User Manual",
            subtitle = "Getting started, invoices, Stripe payouts & auto-billing",
            assetFileName = "USER_MANUAL.md",
            category = "Guide"
        ),
        BundledDocument(
            id = "privacy_policy",
            title = "Privacy Policy",
            subtitle = "How billing records, IBANs, and client info are protected",
            assetFileName = "PRIVACY_POLICY.md",
            category = "Legal"
        ),
        BundledDocument(
            id = "data_user_agreement",
            title = "Data & User Agreement",
            subtitle = "Terms of use, data ownership, and service responsibilities",
            assetFileName = "DATA_USER_AGREEMENT.md",
            category = "Legal"
        ),
        BundledDocument(
            id = "security_policy",
            title = "Security Policy",
            subtitle = "Vulnerability reporting, key isolation, and webhook controls",
            assetFileName = "SECURITY.md",
            category = "Security"
        ),
        BundledDocument(
            id = "proguard_r8",
            title = "ProGuard & R8 Guide",
            subtitle = "Release shrinking, obfuscation, and keep rules documentation",
            assetFileName = "PROGUARD_R8.md",
            category = "Technical"
        ),
        BundledDocument(
            id = "ssf_badges",
            title = "OpenSSF Compliance",
            subtitle = "Scorecard badges, supply-chain hardening & verification docs",
            assetFileName = "SSF_BADGES.md",
            category = "Security"
        )
    )

    fun readDocumentText(context: Context, doc: BundledDocument): Result<String> = runCatching {
        context.assets.open("docs/${doc.assetFileName}").bufferedReader().use { it.readText() }
    }
}
