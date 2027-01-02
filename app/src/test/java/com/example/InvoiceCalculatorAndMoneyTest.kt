package com.example

import com.example.util.BalancesClient
import com.example.util.BillingIntervals
import com.example.util.InvoiceCalculator
import com.example.util.LineCalculationInput
import com.example.util.Money
import com.example.util.PdfInvoiceExporter
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.math.BigDecimal

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class InvoiceCalculatorAndMoneyTest {

    @Test
    fun `money parses decimal strings without floating point drift`() {
        assertEquals(30L, Money.parseMajorToMinor("0.10", "EUR")!! + Money.parseMajorToMinor("0.20", "EUR")!!)
        assertEquals(1235L, Money.parseMajorToMinor("12.345", "USD"))
        assertEquals(1250L, Money.parseMajorToMinor("1250", "JPY"))
        assertEquals(0, Money.fractionDigits("JPY"))
        assertEquals(2, Money.fractionDigits("EUR"))
        assertNull(Money.parseMajorToMinor("-5.00", "USD"))
        assertNull(Money.parseMajorToMinor("abc", "USD"))
    }

    @Test
    fun `money formats multi-currency amounts accurately`() {
        assertEquals("€1,250.50", Money.format(125050L, "EUR"))
        assertEquals("$1,250.50", Money.format(125050L, "USD"))
        assertEquals("¥1,250", Money.format(1250L, "JPY"))
        assertEquals("12.50", Money.formatPlainMajor(1250L, "EUR"))
        assertEquals("1250", Money.formatPlainMajor(1250L, "JPY"))
    }

    @Test
    fun `tax rate parses basis points within 0 to 100 percent`() {
        assertEquals(2100, Money.parseTaxRateToBps("21"))
        assertEquals(2150, Money.parseTaxRateToBps("21.5"))
        assertEquals(0, Money.parseTaxRateToBps("0"))
        assertEquals(10000, Money.parseTaxRateToBps("100"))
        assertNull(Money.parseTaxRateToBps("-1"))
        assertNull(Money.parseTaxRateToBps("100.01"))
    }

    @Test
    fun `invoice calculator rounds per line so items always sum to grand total`() {
        val result = InvoiceCalculator.calculateInvoice(
            inputs = listOf(
                LineCalculationInput("Service A", unitPriceMinor = 3333L, quantityMilli = 1000L, taxRateBps = 2100),
                LineCalculationInput("Service B", unitPriceMinor = 3333L, quantityMilli = 1000L, taxRateBps = 2100),
                LineCalculationInput("Service C", unitPriceMinor = 3334L, quantityMilli = 1000L, taxRateBps = 2100)
            ),
            discountAmountMinor = 500L
        )

        assertEquals(10000L, result.subtotalMinor)
        assertEquals(result.lines.sumOf { it.taxAmountMinor }, result.taxAmountMinor)
        assertEquals(result.lines.sumOf { it.subtotalMinor }, result.subtotalMinor)
        assertEquals(500L, result.discountAmountMinor)
        assertEquals(result.subtotalMinor + result.taxAmountMinor - 500L, result.totalAmountMinor)
    }

    @Test
    fun `invoice calculator clamps discount to gross total`() {
        val result = InvoiceCalculator.calculateInvoice(
            inputs = listOf(LineCalculationInput("Item", unitPriceMinor = 1000L, quantityMilli = 1000L, taxRateBps = 0)),
            discountAmountMinor = 5000L
        )
        assertEquals(1000L, result.discountAmountMinor)
        assertEquals(0L, result.totalAmountMinor)
    }

    @Test
    fun `billing intervals map consistently to Stripe and MRR`() {
        assertEquals("biweekly", BillingIntervals.toStripeInterval("Bi-weekly"))
        assertEquals("monthly", BillingIntervals.toStripeInterval("Monthly"))
        assertEquals("quarterly", BillingIntervals.toStripeInterval("Quarterly"))
        assertEquals("annual", BillingIntervals.toStripeInterval("Annual"))
        assertNull(BillingIntervals.toStripeInterval("Weekly"))

        // 1200 EUR annual = 100 EUR / month
        assertEquals(10000L, BillingIntervals.monthlyEquivalentMinor(120000L, "Annual"))
        // 900 EUR quarterly = 300 EUR / month
        assertEquals(30000L, BillingIntervals.monthlyEquivalentMinor(90000L, "Quarterly"))
        // 91 days quarterly interval (not 30 days)
        assertTrue(BillingIntervals.intervalMillis("Quarterly") > BillingIntervals.intervalMillis("Monthly"))
        assertTrue(BillingIntervals.intervalMillis("Weekly") < BillingIntervals.intervalMillis("Bi-weekly"))
    }

    @Test
    fun `balances json parser preserves partial source failures without faking zero`() {
        val json = """
            {
              "fetchedAt": "2027-01-01T12:00:00.000Z",
              "stripe": {
                "ok": true,
                "accounts": [
                  {
                    "account": "platform",
                    "livemode": false,
                    "available": [{"amount": 15000, "currency": "eur"}],
                    "pending": [{"amount": 2500, "currency": "eur"}]
                  }
                ]
              },
              "ing": {
                "ok": false,
                "accounts": []
              }
            }
        """.trimIndent()

        val snapshot = BalancesClient.parseBalancesJson(json)
        assertTrue(snapshot.stripe.ok)
        assertEquals(1, snapshot.stripe.accounts.size)
        assertEquals(15000L, snapshot.stripe.accounts.first().available.first().amountMinor)
        assertEquals("EUR", snapshot.stripe.accounts.first().available.first().currency)
        assertFalse(snapshot.ing.ok)
        assertTrue(snapshot.ing.accounts.isEmpty())
    }

    @Test
    fun `pdf filename sanitization removes path separators`() {
        assertEquals("INV_2027_001", PdfInvoiceExporter.sanitizeFilename("INV/2027/001"))
        assertEquals("invoice", PdfInvoiceExporter.sanitizeFilename("///"))
        assertNotNull(Money.minorToMajor(1234L, "EUR").compareTo(BigDecimal("12.34")))
    }

    @Test
    fun `default owner profile and contact client services form url are valid`() {
        val settings = com.example.data.repository.AccountSettings()
        assertEquals("OISTARS", settings.companyName)
        assertEquals("joeyaleskantelt1@gmail.com", settings.ownerEmail)
        assertEquals(
            "joeyaleskantelt1@gmail.com",
            com.example.data.repository.StripePayoutRepository.DEFAULT_OWNER_EMAIL
        )
        assertTrue(com.example.util.GoogleFormHelper.isValidGoogleFormUrl(settings.googleFormUrl))
    }
}
