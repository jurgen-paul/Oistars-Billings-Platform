package com.example.util

import java.math.BigDecimal
import java.math.RoundingMode
import java.text.NumberFormat
import java.util.Currency
import java.util.Locale

/**
 * Exact minor-unit money utilities (e.g. cents for EUR/USD, whole yen for JPY).
 * All arithmetic uses integer minor units and BigDecimal HALF_UP parsing/rounding.
 */
object Money {
    val SUPPORTED_CURRENCIES = listOf(
        "EUR", "USD", "GBP", "CHF", "SEK", "NOK", "DKK", "PLN", "CAD", "AUD", "JPY", "INR"
    )

    private val ZERO_DECIMAL_CURRENCIES = setOf(
        "BIF", "CLP", "DJF", "GNF", "ISK", "JPY", "KMF", "KRW",
        "MGA", "PYG", "RWF", "UGX", "VND", "VUV", "XAF", "XOF", "XPF"
    )

    fun normalizeCurrency(raw: String?): String {
        val cleaned = raw?.trim()?.uppercase(Locale.US).orEmpty()
        return if (cleaned.length == 3 && cleaned.all { it in 'A'..'Z' }) cleaned else "USD"
    }

    fun fractionDigits(currency: String): Int {
        val code = normalizeCurrency(currency)
        if (code in ZERO_DECIMAL_CURRENCIES) return 0
        return runCatching {
            Currency.getInstance(code).defaultFractionDigits.takeIf { it >= 0 } ?: 2
        }.getOrDefault(2)
    }

    fun parseMajorToMinor(raw: String, currency: String): Long? {
        val cleaned = raw.trim().replace(",", ".")
        if (cleaned.isEmpty()) return null
        val bd = cleaned.toBigDecimalOrNull() ?: return null
        if (bd < BigDecimal.ZERO) return null
        return majorToMinor(bd, currency)
    }

    fun majorToMinor(amount: BigDecimal, currency: String): Long {
        val digits = fractionDigits(currency)
        return amount.movePointRight(digits)
            .setScale(0, RoundingMode.HALF_UP)
            .longValueExact()
    }

    fun minorToMajor(amountMinor: Long, currency: String): BigDecimal {
        val digits = fractionDigits(currency)
        return BigDecimal.valueOf(amountMinor, digits)
    }

    fun format(amountMinor: Long, currency: String, locale: Locale = Locale.US): String {
        val code = normalizeCurrency(currency)
        val digits = fractionDigits(code)
        val value = minorToMajor(amountMinor, code)
        return runCatching {
            val nf = NumberFormat.getCurrencyInstance(locale)
            nf.currency = Currency.getInstance(code)
            nf.minimumFractionDigits = digits
            nf.maximumFractionDigits = digits
            nf.format(value)
        }.getOrElse {
            "$code ${value.setScale(digits, RoundingMode.HALF_UP).toPlainString()}"
        }
    }

    fun formatSigned(amountMinor: Long, currency: String, locale: Locale = Locale.US): String {
        return if (amountMinor > 0L) "+${format(amountMinor, currency, locale)}" else format(amountMinor, currency, locale)
    }

    fun formatPlainMajor(amountMinor: Long, currency: String): String {
        val digits = fractionDigits(currency)
        return minorToMajor(amountMinor, currency).setScale(digits, RoundingMode.HALF_UP).toPlainString()
    }

    fun formatQuantity(quantityMilli: Long): String {
        val bd = BigDecimal.valueOf(quantityMilli, 3).stripTrailingZeros()
        return bd.toPlainString()
    }

    fun parseQuantityToMilli(raw: String): Long? {
        val cleaned = raw.trim().replace(",", ".")
        if (cleaned.isEmpty()) return null
        val bd = cleaned.toBigDecimalOrNull() ?: return null
        if (bd <= BigDecimal.ZERO) return null
        return bd.movePointRight(3)
            .setScale(0, RoundingMode.HALF_UP)
            .longValueExact()
            .takeIf { it > 0L }
    }

    /**
     * Parses a percentage string like "10" or "21.5" into basis points (1000 or 2150).
     * Accepts 0.00% .. 100.00%.
     */
    fun parseTaxRateToBps(raw: String): Int? {
        val cleaned = raw.trim().replace(",", ".")
        if (cleaned.isEmpty()) return null
        val bd = cleaned.toBigDecimalOrNull() ?: return null
        if (bd < BigDecimal.ZERO || bd > BigDecimal.valueOf(100)) return null
        return bd.movePointRight(2)
            .setScale(0, RoundingMode.HALF_UP)
            .intValueExact()
    }

    fun formatTaxRateBps(bps: Int): String {
        val bd = BigDecimal.valueOf(bps.toLong(), 2).stripTrailingZeros()
        return bd.toPlainString()
    }
}
