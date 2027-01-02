package com.example

import com.example.data.model.Invoice
import com.example.util.PontoClient
import com.example.util.PontoTransaction
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class PontoClientTest {

    @Test
    fun isValidUuid_validatesPontoIdentifiers() {
        assertTrue(PontoClient.isValidUuid("9f32b6f0-1c4a-4e2b-9a8d-7c6e5f4a3b2c"))
        assertFalse(PontoClient.isValidUuid("../accounts"))
        assertFalse(PontoClient.isValidUuid("not-a-uuid"))
        assertFalse(PontoClient.isValidUuid(""))
    }

    @Test
    fun parseAccountsJson_preservesMinorUnitsAndMaskedIban() {
        val raw = """
            {
              "accounts": [
                {
                  "id": "9f32b6f0-1c4a-4e2b-9a8d-7c6e5f4a3b2c",
                  "name": "ING Zakelijk",
                  "holderName": "OISTARS",
                  "product": "OranjePakket Zakelijk",
                  "subtype": "checking",
                  "ibanLast4": "1234",
                  "referenceType": "IBAN",
                  "currency": "eur",
                  "currentMinor": 254321,
                  "availableMinor": 240000,
                  "synchronizedAt": "2027-01-02T10:15:00.000Z",
                  "authorizationExpiresAt": null,
                  "deprecated": false
                }
              ]
            }
        """.trimIndent()

        val accounts = PontoClient.parseAccountsJson(raw)
        assertEquals(1, accounts.size)
        val acc = accounts.first()
        assertEquals("9f32b6f0-1c4a-4e2b-9a8d-7c6e5f4a3b2c", acc.id)
        assertEquals("1234", acc.ibanLast4)
        assertEquals("EUR", acc.currency)
        assertEquals(254321L, acc.currentMinor)
        assertEquals(240000L, acc.availableMinor)
        assertNull(acc.authorizationExpiresAt)
        assertFalse(acc.deprecated)
    }

    @Test
    fun parseTransactionsJson_preservesSignedAmountsAndCursor() {
        val raw = """
            {
              "accountId": "9f32b6f0-1c4a-4e2b-9a8d-7c6e5f4a3b2c",
              "transactions": [
                {
                  "id": "11111111-2222-3333-4444-555555555555",
                  "amountMinor": 125050,
                  "currency": "eur",
                  "description": "Payment INV-2027-001",
                  "remittanceInformation": "INV-2027-001 Acme BV",
                  "counterpartName": "Acme BV",
                  "counterpartIbanLast4": "9876",
                  "executionDate": "2027-01-02T09:00:00.000Z",
                  "feeMinor": null
                },
                {
                  "id": "aaaaaaaa-bbbb-cccc-dddd-eeeeeeeeeeee",
                  "amountMinor": -4299,
                  "currency": "EUR",
                  "description": "Cloud hosting",
                  "counterpartName": "CloudCo",
                  "counterpartIbanLast4": "4321",
                  "executionDate": "2027-01-01T14:30:00.000Z",
                  "feeMinor": -15
                }
              ],
              "nextCursor": "cursor_abc_123",
              "hasMore": true
            }
        """.trimIndent()

        val page = PontoClient.parseTransactionsJson(raw)
        assertEquals(2, page.transactions.size)
        assertTrue(page.hasMore)
        assertEquals("cursor_abc_123", page.nextCursor)
        assertEquals(125050L, page.transactions[0].amountMinor)
        assertEquals("9876", page.transactions[0].counterpartIbanLast4)
        assertNull(page.transactions[0].feeMinor)
        assertEquals(-4299L, page.transactions[1].amountMinor)
        assertEquals(-15L, page.transactions[1].feeMinor)
    }

    @Test
    fun findMatchingInvoice_matchesExactIncomingInvoicePaymentOnly() {
        val openInvoice = Invoice(
            id = 10L,
            invoiceNumber = "INV-2027-001",
            clientId = 1L,
            clientName = "Acme BV",
            clientEmail = "billing@acme.example",
            issueDate = 1000L,
            dueDate = 2000L,
            currency = "EUR",
            subtotalMinor = 125050L,
            taxAmountMinor = 0L,
            discountAmountMinor = 0L,
            totalAmountMinor = 125050L,
            amountPaidMinor = 0L,
            status = "Sent"
        )
        val paidInvoice = openInvoice.copy(id = 11L, invoiceNumber = "INV-2027-002", status = "Paid")

        val matchingTx = PontoTransaction(
            id = "tx-1",
            amountMinor = 125050L,
            currency = "EUR",
            description = null,
            remittanceInformation = "Transfer for INV-2027-001 thank you",
            remittanceInformationType = "unstructured",
            counterpartName = "Acme BV",
            counterpartIbanLast4 = "9876",
            executionDate = "2027-01-02T09:00:00Z",
            valueDate = null,
            purposeCode = null,
            bankTransactionCode = null,
            feeMinor = null,
            internalReference = null
        )

        val match = PontoClient.findMatchingInvoice(matchingTx, listOf(openInvoice, paidInvoice))
        assertNotNull(match)
        assertEquals("INV-2027-001", match?.invoiceNumber)

        // Reject outgoing debit
        assertNull(PontoClient.findMatchingInvoice(matchingTx.copy(amountMinor = -125050L), listOf(openInvoice)))
        // Reject currency mismatch
        assertNull(PontoClient.findMatchingInvoice(matchingTx.copy(currency = "USD"), listOf(openInvoice)))
        // Reject amount mismatch
        assertNull(PontoClient.findMatchingInvoice(matchingTx.copy(amountMinor = 125049L), listOf(openInvoice)))
        // Reject already-paid invoice
        assertNull(
            PontoClient.findMatchingInvoice(
                matchingTx.copy(remittanceInformation = "INV-2027-002"),
                listOf(openInvoice, paidInvoice)
            )
        )
        // Reject substring collision like INV-2027-0010
        assertNull(
            PontoClient.findMatchingInvoice(
                matchingTx.copy(remittanceInformation = "Payment INV-2027-0010"),
                listOf(openInvoice)
            )
        )
    }

    @Test
    fun parseSyncJson_readsStatusAndErrors() {
        val raw = """
            {
              "synchronization": {
                "id": "22222222-3333-4444-5555-666666666666",
                "status": "error",
                "resourceType": "account",
                "resourceId": "9f32b6f0-1c4a-4e2b-9a8d-7c6e5f4a3b2c",
                "subtype": "accountTransactions",
                "createdAt": "2027-01-02T10:00:00Z",
                "updatedAt": "2027-01-02T10:00:05Z",
                "errors": [
                  { "code": "consentExpired", "detail": "Reconnect your bank account." }
                ]
              }
            }
        """.trimIndent()

        val sync = PontoClient.parseSyncJson(raw)
        assertEquals("error", sync.status)
        assertEquals("accountTransactions", sync.subtype)
        assertEquals(1, sync.errors.size)
        assertEquals("consentExpired", sync.errors.first().code)
    }
}
