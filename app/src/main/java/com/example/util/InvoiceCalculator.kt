package com.example.util

import java.math.BigDecimal
import java.math.RoundingMode
import java.util.Calendar
import java.util.Locale
import java.util.UUID

/**
 * Single source of truth for recurring intervals across UI, engine, metrics, and Stripe Checkout.
 */
object BillingIntervals {
    val CHECKOUT_SUPPORTED = listOf("Bi-weekly", "Monthly", "Quarterly", "Annual")

    private const val DAY_MS = 24L * 60L * 60L * 1000L

    fun intervalMillis(frequency: String): Long = when (frequency) {
        "Weekly" -> 7L * DAY_MS
        "Bi-weekly" -> 14L * DAY_MS
        "Monthly" -> 30L * DAY_MS
        "Quarterly" -> 91L * DAY_MS
        "Annual" -> 365L * DAY_MS
        else -> 30L * DAY_MS
    }

    fun toStripeInterval(frequency: String): String? = when (frequency) {
        "Bi-weekly" -> "biweekly"
        "Monthly" -> "monthly"
        "Quarterly" -> "quarterly"
        "Annual" -> "annual"
        else -> null
    }

    /** Exact monthly equivalent in minor units using BigDecimal (52/12, 26/12, 1, 1/3, 1/12). */
    fun monthlyEquivalentMinor(amountMinor: Long, frequency: String): Long {
        val amount = BigDecimal.valueOf(amountMinor)
        val result = when (frequency) {
            "Weekly" -> amount.multiply(BigDecimal.valueOf(52)).divide(BigDecimal.valueOf(12), 0, RoundingMode.HALF_UP)
            "Bi-weekly" -> amount.multiply(BigDecimal.valueOf(26)).divide(BigDecimal.valueOf(12), 0, RoundingMode.HALF_UP)
            "Monthly" -> amount
            "Quarterly" -> amount.divide(BigDecimal.valueOf(3), 0, RoundingMode.HALF_UP)
            "Annual" -> amount.divide(BigDecimal.valueOf(12), 0, RoundingMode.HALF_UP)
            else -> amount
        }
        return result.longValueExact()
    }
}

data class LineCalculationInput(
    val title: String,
    val unitPriceMinor: Long,
    val quantityMilli: Long,
    val taxRateBps: Int
)

data class CalculatedLine(
    val title: String,
    val unitPriceMinor: Long,
    val quantityMilli: Long,
    val taxRateBps: Int,
    val subtotalMinor: Long,
    val taxAmountMinor: Long,
    val totalPriceMinor: Long
)

data class CalculatedInvoice(
    val lines: List<CalculatedLine>,
    val subtotalMinor: Long,
    val taxAmountMinor: Long,
    val discountAmountMinor: Long,
    val totalAmountMinor: Long
)

/**
 * Single deterministic invoice calculator shared by CreateInvoiceDialog,
 * BillingViewModel, and BillingRepository. All rounding occurs per line in
 * minor units with HALF_UP so displayed line items always sum to the grand total.
 */
object InvoiceCalculator {

    private val THOUSAND = BigDecimal.valueOf(1000L)
    private val TEN_THOUSAND = BigDecimal.valueOf(10000L)

    fun calculateLine(input: LineCalculationInput): CalculatedLine {
        require(input.unitPriceMinor >= 0L) { "Unit price cannot be negative" }
        require(input.quantityMilli > 0L) { "Quantity must be positive" }
        require(input.taxRateBps in 0..10000) { "Tax rate must be between 0% and 100%" }

        val lineSubtotal = BigDecimal.valueOf(input.unitPriceMinor)
            .multiply(BigDecimal.valueOf(input.quantityMilli))
            .divide(THOUSAND, 0, RoundingMode.HALF_UP)
            .longValueExact()

        val lineTax = BigDecimal.valueOf(lineSubtotal)
            .multiply(BigDecimal.valueOf(input.taxRateBps.toLong()))
            .divide(TEN_THOUSAND, 0, RoundingMode.HALF_UP)
            .longValueExact()

        return CalculatedLine(
            title = input.title.trim(),
            unitPriceMinor = input.unitPriceMinor,
            quantityMilli = input.quantityMilli,
            taxRateBps = input.taxRateBps,
            subtotalMinor = lineSubtotal,
            taxAmountMinor = lineTax,
            totalPriceMinor = lineSubtotal + lineTax
        )
    }

    fun calculateInvoice(
        inputs: List<LineCalculationInput>,
        discountAmountMinor: Long = 0L
    ): CalculatedInvoice {
        val lines = inputs.map { calculateLine(it) }
        val subtotal = lines.sumOf { it.subtotalMinor }
        val tax = lines.sumOf { it.taxAmountMinor }
        val gross = subtotal + tax
        val clampedDiscount = discountAmountMinor.coerceIn(0L, gross)
        return CalculatedInvoice(
            lines = lines,
            subtotalMinor = subtotal,
            taxAmountMinor = tax,
            discountAmountMinor = clampedDiscount,
            totalAmountMinor = gross - clampedDiscount
        )
    }

    fun generateInvoiceNumber(prefix: String, issueDateMillis: Long = System.currentTimeMillis()): String {
        val year = Calendar.getInstance().apply { timeInMillis = issueDateMillis }.get(Calendar.YEAR)
        val suffix = UUID.randomUUID().toString().replace("-", "").take(6).uppercase(Locale.US)
        return "$prefix-$year-$suffix"
    }
}
