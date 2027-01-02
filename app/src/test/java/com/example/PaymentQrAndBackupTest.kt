package com.example

import android.graphics.Color
import com.example.data.model.AutomatedBillingRule
import com.example.data.model.Client
import com.example.data.model.Invoice
import com.example.data.model.InvoiceItem
import com.example.data.model.PaymentTransaction
import com.example.data.model.ProductService
import com.example.data.repository.StripePayoutRepository
import com.example.util.BackupExporter
import com.example.util.BackupSnapshot
import com.example.util.QrCodeGenerator
import com.example.util.RecentPayoutItem
import com.example.util.StripeCheckoutClient
import com.example.util.StripePayoutClient
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class PaymentQrAndBackupTest {

    @Test
    fun qrCodeGenerator_createsValidScannableBitmap() {
        val url = "https://api.oistars.nl/checkout.html?token=0123456789abcdef0123456789abcdef0123456789abcdef"
        val bitmap = QrCodeGenerator.generateQrBitmap(url, sizePx = 320)

        assertEquals(320, bitmap.width)
        assertEquals(320, bitmap.height)

        var hasBlack = false
        var hasWhite = false
        for (y in 0 until bitmap.height step 4) {
            for (x in 0 until bitmap.width step 4) {
                val px = bitmap.getPixel(x, y)
                if (px == Color.BLACK) hasBlack = true
                if (px == Color.WHITE) hasWhite = true
                if (hasBlack && hasWhite) break
            }
            if (hasBlack && hasWhite) break
        }
        assertTrue("QR bitmap must contain dark modules", hasBlack)
        assertTrue("QR bitmap must contain light background modules", hasWhite)
    }

    @Test(expected = IllegalArgumentException::class)
    fun qrCodeGenerator_rejectsBlankContent() {
        QrCodeGenerator.generateQrBitmap("   ", sizePx = 200)
    }

    @Test
    fun backupExporter_jsonRoundTripPreservesExactMinorUnits() {
        val snapshot = BackupSnapshot(
            schemaVersion = BackupExporter.SCHEMA_VERSION,
            exportedAtMillis = 1_767_312_000_000L,
            clients = listOf(
                Client(
                    id = 11L,
                    name = "Elena Rostova",
                    companyName = "Lumina, \"Design\" Studio",
                    email = "elena@luminadesign.io",
                    phone = "+31 20 555 0100",
                    address = "Amsterdam, NL",
                    currency = "EUR",
                    createdAt = 1_767_000_000_000L
                )
            ),
            products = listOf(
                ProductService(
                    id = 21L,
                    title = "Design Retainer",
                    description = "Monthly UI/UX support",
                    unitPriceMinor = 149950L,
                    currency = "EUR",
                    unitType = "Month",
                    defaultTaxRateBps = 2100
                )
            ),
            invoices = listOf(
                Invoice(
                    id = 31L,
                    invoiceNumber = "INV-2027-TEST01",
                    clientId = 11L,
                    clientName = "Lumina, \"Design\" Studio",
                    clientEmail = "elena@luminadesign.io",
                    currency = "EUR",
                    issueDate = 1_767_100_000_000L,
                    dueDate = 1_768_309_600_000L,
                    status = "Processing",
                    subtotalMinor = 149950L,
                    taxAmountMinor = 31490L,
                    discountAmountMinor = 5000L,
                    totalAmountMinor = 176440L,
                    amountPaidMinor = 50000L,
                    isRecurring = true,
                    recurringInterval = "Monthly",
                    notes = "Line 1\nLine 2, \"quoted\"",
                    updatedAt = 1_767_200_000_000L
                )
            ),
            invoiceItems = listOf(
                InvoiceItem(
                    id = 41L,
                    invoiceId = 31L,
                    itemTitle = "Design Retainer",
                    quantityMilli = 1000L,
                    unitPriceMinor = 149950L,
                    taxRateBps = 2100,
                    totalPriceMinor = 181440L
                )
            ),
            payments = listOf(
                PaymentTransaction(
                    id = 51L,
                    transactionRef = "cs_test_abc123",
                    invoiceId = 31L,
                    invoiceNumber = "INV-2027-TEST01",
                    clientName = "Lumina, \"Design\" Studio",
                    currency = "EUR",
                    amountMinor = 50000L,
                    paymentMethod = "Stripe Checkout",
                    status = "Succeeded",
                    timestamp = 1_767_200_000_000L,
                    gatewayLog = "Confirmed via webhook"
                )
            ),
            rules = listOf(
                AutomatedBillingRule(
                    id = 61L,
                    ruleName = "Lumina Monthly",
                    clientId = 11L,
                    clientName = "Lumina, \"Design\" Studio",
                    serviceTitle = "Design Retainer",
                    currency = "EUR",
                    amountMinor = 149950L,
                    taxRateBps = 2100,
                    frequency = "Monthly",
                    nextRunDate = 1_769_000_000_000L,
                    isActive = true,
                    autoCharge = false,
                    lastGeneratedInvoiceNum = "INV-2027-TEST01"
                )
            )
        )

        val json = BackupExporter.exportJson(snapshot)
        val parsed = BackupExporter.parseAndValidateJson(json)
        assertTrue("Valid JSON backup should parse cleanly: ${parsed.exceptionOrNull()}", parsed.isSuccess)
        val restored = parsed.getOrThrow()

        assertEquals(snapshot.schemaVersion, restored.schemaVersion)
        assertEquals(snapshot.clients, restored.clients)
        assertEquals(snapshot.products, restored.products)
        assertEquals(snapshot.invoices, restored.invoices)
        assertEquals(snapshot.invoiceItems, restored.invoiceItems)
        assertEquals(snapshot.payments, restored.payments)
        assertEquals(snapshot.rules, restored.rules)
    }

    @Test
    fun backupExporter_rejectsMalformedAndUnsupportedJson() {
        assertTrue(BackupExporter.parseAndValidateJson("not json").isFailure)
        assertTrue(BackupExporter.parseAndValidateJson("[]").isFailure)
        assertTrue(BackupExporter.parseAndValidateJson("""{"format":"wrong","schemaVersion":2}""").isFailure)
        assertTrue(
            BackupExporter.parseAndValidateJson(
                """{"format":"oistars_billing_backup","schemaVersion":99,"clients":[],"products":[],"invoices":[],"invoiceItems":[],"payments":[],"rules":[]}"""
            ).isFailure
        )
    }

    @Test
    fun backupExporter_csvEscapesCommasQuotesAndNewlines() {
        val invoice = Invoice(
            id = 1L,
            invoiceNumber = "INV-2027-CSV1",
            clientId = 1L,
            clientName = "Acme, \"North\" B.V.",
            clientEmail = "billing@acme.nl",
            currency = "EUR",
            issueDate = 1_767_225_600_000L, // 2026-01-01 UTC
            dueDate = 1_768_435_200_000L,   // 2026-01-15 UTC
            status = "Sent",
            subtotalMinor = 10000L,
            taxAmountMinor = 2100L,
            discountAmountMinor = 0L,
            totalAmountMinor = 12100L,
            amountPaidMinor = 2100L,
            isRecurring = false,
            recurringInterval = "None",
            notes = "Thank you,\nOistars \"Billing\""
        )

        val csv = BackupExporter.exportInvoicesCsv(listOf(invoice))
        assertTrue(csv.contains("\"Acme, \"\"North\"\" B.V.\""))
        assertTrue(csv.contains("\"Thank you,\nOistars \"\"Billing\"\"\""))
        assertTrue(csv.contains(",12100,2100,10000,121.00,"))
    }

    @Test
    fun normalizeOrigin_enforcesHttpsAndAllowsLocalDev() {
        assertEquals(
            "https://api.oistars.nl",
            StripeCheckoutClient.normalizeOrigin("https://api.oistars.nl/")
        )
        assertEquals(
            "https://api.oistars.nl",
            StripeCheckoutClient.normalizeOrigin("https://api.oistars.nl/api/create-checkout-session")
        )
        assertEquals(
            "http://10.0.2.2:8000",
            StripeCheckoutClient.normalizeOrigin("http://10.0.2.2:8000/")
        )
        assertEquals(
            "http://localhost:8000",
            StripeCheckoutClient.normalizeOrigin("http://localhost:8000")
        )
        assertEquals(
            "http://127.0.0.1:4242",
            StripeCheckoutClient.normalizeOrigin("http://127.0.0.1:4242")
        )

        assertNull(StripeCheckoutClient.normalizeOrigin("http://api.oistars.nl"))
        assertNull(StripeCheckoutClient.normalizeOrigin("https://example.com"))
        assertNull(StripeCheckoutClient.normalizeOrigin("https://your-backend-domain"))
        assertNull(StripeCheckoutClient.normalizeOrigin("ftp://api.oistars.nl"))
        assertNull(StripeCheckoutClient.normalizeOrigin("   "))
        assertNotNull(StripeCheckoutClient.normalizeOrigin("https://billing.example.nl"))
    }

    @Test
    fun payoutIbanHelpers_coverAllEuCountriesAndCurrencyConstraints() {
        val addedEuroCountries = listOf("CY", "EE", "LT", "LV", "MT", "SI", "SK")
        addedEuroCountries.forEach { code ->
            assertTrue("Expected $code to be supported", StripePayoutClient.isSupportedIbanCountry("${code}001234"))
            assertEquals("EUR", StripePayoutClient.defaultCurrencyForIban("${code}001234"))
            assertEquals(listOf("EUR"), StripePayoutClient.allowedCurrenciesForIban("${code}001234"))
        }

        assertEquals(listOf("EUR"), StripePayoutClient.allowedCurrenciesForIban("NL91ABNA0417164300"))
        assertEquals(listOf("GBP", "EUR"), StripePayoutClient.allowedCurrenciesForIban("GB29NWBK60161331926819"))
        assertEquals(listOf("PLN", "EUR"), StripePayoutClient.allowedCurrenciesForIban("PL61109010140000071219812874"))
        assertEquals("joeyaleskantelt1@gmail.com", StripePayoutRepository.DEFAULT_OWNER_EMAIL)

        val payout = RecentPayoutItem(
            id = "po_test_123",
            amountMinor = 123456L,
            currency = "EUR",
            status = "paid",
            arrivalDate = 1_767_312_000_000L
        )
        assertEquals(123456L, payout.amountMinor)
    }
}
