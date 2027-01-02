package com.example

import android.content.Context
import android.database.sqlite.SQLiteDatabase
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.data.local.AppDatabase
import com.example.data.model.AutomatedBillingRule
import com.example.data.model.Client
import com.example.data.model.PaymentTransaction
import com.example.data.repository.BillingRepository
import com.example.data.repository.PaymentRecordResult
import com.example.util.LineCalculationInput
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class BillingDatabaseAndRepositoryTest {

    private lateinit var context: Context
    private lateinit var db: AppDatabase
    private lateinit var repository: BillingRepository

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        db = Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        repository = BillingRepository(
            database = db,
            clientDao = db.clientDao(),
            productDao = db.productDao(),
            invoiceDao = db.invoiceDao(),
            invoiceItemDao = db.invoiceItemDao(),
            paymentDao = db.paymentDao(),
            billingRuleDao = db.billingRuleDao()
        )
    }

    @After
    fun tearDown() {
        db.close()
    }

    @Test
    fun `auto-charge billing engine does not double count amountPaid and respects custom tax rate`() = runTest {
        val clientId = repository.addClient(
            Client(
                name = "Jan de Vries",
                companyName = "Oistars NL",
                email = "jan@oistars.nl",
                phone = "",
                address = "",
                currency = "EUR"
            )
        )
        val now = 1_767_225_600_000L
        repository.addBillingRule(
            AutomatedBillingRule(
                ruleName = "Quarterly Hosting",
                clientId = clientId,
                clientName = "Oistars NL",
                serviceTitle = "Cloud Hosting",
                currency = "EUR",
                amountMinor = 10000L, // €100.00
                taxRateBps = 2100, // 21% Dutch VAT
                frequency = "Quarterly",
                nextRunDate = now,
                isActive = true,
                autoCharge = true
            )
        )

        val generated = repository.triggerAutomatedInvoiceGeneration(now = now)
        assertEquals(1, generated)

        val invoices = repository.allInvoices.first()
        assertEquals(1, invoices.size)
        val invoice = invoices.first()
        assertEquals("EUR", invoice.currency)
        assertEquals(10000L, invoice.subtotalMinor)
        assertEquals(2100L, invoice.taxAmountMinor)
        assertEquals(12100L, invoice.totalAmountMinor)
        // Regression assertion: previously double-counted as 24200L!
        assertEquals(12100L, invoice.amountPaidMinor)
        assertEquals("Paid", invoice.status)

        val rules = repository.allRules.first()
        val daysUntilNext = (rules.first().nextRunDate - now) / (24L * 60L * 60L * 1000L)
        assertEquals(91L, daysUntilNext)
    }

    @Test
    fun `creating invoice with inline new customer persists client and avoids orphan clientId 0`() = runTest {
        val newClient = Client(
            id = 0L,
            name = "Lisa Bakker",
            companyName = "Bakker Studio",
            email = "lisa@bakker.solutions",
            phone = "+31 6 12345678",
            address = "Amsterdam",
            currency = "EUR"
        )

        val invoice = repository.createInvoiceForClient(
            client = newClient,
            dueDateDays = 14,
            lineInputs = listOf(LineCalculationInput("Design Sprint", 25000L, 2000L, 2100)),
            discountAmountMinor = 1000L,
            isRecurring = false,
            recurringInterval = "None",
            notes = "Thanks!"
        )

        assertNotNull(invoice.clientId)
        assertTrue(invoice.clientId!! > 0L)
        assertEquals("EUR", invoice.currency)
        assertEquals(50000L, invoice.subtotalMinor)
        assertEquals(10500L, invoice.taxAmountMinor)
        assertEquals(1000L, invoice.discountAmountMinor)
        assertEquals(59500L, invoice.totalAmountMinor)

        val persistedClient = db.clientDao().getClientById(invoice.clientId!!)
        assertNotNull(persistedClient)
        assertEquals("lisa@bakker.solutions", persistedClient!!.email)
    }

    @Test
    fun `recordPayment enforces validation, overpayment guard, and idempotency`() = runTest {
        val clientId = repository.addClient(
            Client(name = "Alex", companyName = "Acme", email = "a@acme.com", phone = "", address = "", currency = "USD")
        )
        val invoice = repository.createInvoiceForClient(
            client = Client(id = clientId, name = "Alex", companyName = "Acme", email = "a@acme.com", phone = "", address = "", currency = "USD"),
            dueDateDays = 14,
            lineInputs = listOf(LineCalculationInput("Audit", 10000L, 1000L, 0)),
            isRecurring = false,
            recurringInterval = "None",
            notes = ""
        )

        // Zero / negative rejected
        val invalid = repository.recordPayment(
            PaymentTransaction(transactionRef = "TXN-ZERO", invoiceId = invoice.id, invoiceNumber = invoice.invoiceNumber, clientName = "Acme", amountMinor = 0L, paymentMethod = "Card", status = "Succeeded")
        )
        assertEquals(PaymentRecordResult.InvalidAmount, invalid)

        // Overpayment rejected
        val over = repository.recordPayment(
            PaymentTransaction(transactionRef = "TXN-OVER", invoiceId = invoice.id, invoiceNumber = invoice.invoiceNumber, clientName = "Acme", amountMinor = 15000L, paymentMethod = "Card", status = "Succeeded")
        )
        assertEquals(PaymentRecordResult.ExceedsBalance(10000L), over)

        // Partial payment -> Processing
        val partial = repository.recordPayment(
            PaymentTransaction(transactionRef = "TXN-PART-1", invoiceId = invoice.id, invoiceNumber = invoice.invoiceNumber, clientName = "Acme", amountMinor = 4000L, paymentMethod = "Card", status = "Succeeded")
        )
        assertEquals(PaymentRecordResult.Recorded("Processing", 4000L), partial)

        // Duplicate transactionRef ignored
        val dup = repository.recordPayment(
            PaymentTransaction(transactionRef = "TXN-PART-1", invoiceId = invoice.id, invoiceNumber = invoice.invoiceNumber, clientName = "Acme", amountMinor = 4000L, paymentMethod = "Card", status = "Succeeded")
        )
        assertEquals(PaymentRecordResult.DuplicateIgnored, dup)

        // Remaining payment -> Paid
        val finalPay = repository.recordPayment(
            PaymentTransaction(transactionRef = "TXN-PART-2", invoiceId = invoice.id, invoiceNumber = invoice.invoiceNumber, clientName = "Acme", amountMinor = 6000L, paymentMethod = "Card", status = "Succeeded")
        )
        assertEquals(PaymentRecordResult.Recorded("Paid", 10000L), finalPay)
    }

    @Test
    fun `deleting client preserves invoice history with null clientId`() = runTest {
        val client = Client(name = "Delete Me", companyName = "Temp Co", email = "tmp@co.com", phone = "", address = "", currency = "EUR")
        val clientId = repository.addClient(client)
        val invoice = repository.createInvoiceForClient(
            client = client.copy(id = clientId),
            dueDateDays = 14,
            lineInputs = listOf(LineCalculationInput("Work", 5000L, 1000L, 0)),
            isRecurring = false,
            recurringInterval = "None",
            notes = ""
        )

        repository.deleteClient(client.copy(id = clientId))

        val reloaded = db.invoiceDao().getInvoiceById(invoice.id)
        assertNotNull(reloaded)
        assertNull(reloaded!!.clientId)
    }

    @Test
    fun `migration 1 to 2 converts doubles to minor units and handles orphan clientId and duplicates`() = runTest {
        val dbName = "migration_test_v1_to_v2.db"
        context.deleteDatabase(dbName)
        val dbFile = context.getDatabasePath(dbName)
        dbFile.parentFile?.mkdirs()

        // Create a real v1 database using SQLiteDatabase
        SQLiteDatabase.openOrCreateDatabase(dbFile, null).use { v1 ->
            v1.execSQL("CREATE TABLE `clients` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `name` TEXT NOT NULL, `companyName` TEXT NOT NULL, `email` TEXT NOT NULL, `phone` TEXT NOT NULL, `address` TEXT NOT NULL, `currency` TEXT NOT NULL, `createdAt` INTEGER NOT NULL)")
            v1.execSQL("CREATE TABLE `products_services` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `title` TEXT NOT NULL, `description` TEXT NOT NULL, `unitPrice` REAL NOT NULL, `unitType` TEXT NOT NULL, `defaultTaxRate` REAL NOT NULL)")
            v1.execSQL("CREATE TABLE `invoices` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `invoiceNumber` TEXT NOT NULL, `clientId` INTEGER NOT NULL, `clientName` TEXT NOT NULL, `clientEmail` TEXT NOT NULL, `issueDate` INTEGER NOT NULL, `dueDate` INTEGER NOT NULL, `status` TEXT NOT NULL, `subtotal` REAL NOT NULL, `taxAmount` REAL NOT NULL, `discountAmount` REAL NOT NULL, `totalAmount` REAL NOT NULL, `amountPaid` REAL NOT NULL, `isRecurring` INTEGER NOT NULL, `recurringInterval` TEXT NOT NULL, `notes` TEXT NOT NULL, `updatedAt` INTEGER NOT NULL)")
            v1.execSQL("CREATE TABLE `invoice_items` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `invoiceId` INTEGER NOT NULL, `itemTitle` TEXT NOT NULL, `quantity` REAL NOT NULL, `unitPrice` REAL NOT NULL, `taxRate` REAL NOT NULL, `totalPrice` REAL NOT NULL)")
            v1.execSQL("CREATE TABLE `payment_transactions` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `transactionRef` TEXT NOT NULL, `invoiceId` INTEGER NOT NULL, `invoiceNumber` TEXT NOT NULL, `clientName` TEXT NOT NULL, `amount` REAL NOT NULL, `paymentMethod` TEXT NOT NULL, `status` TEXT NOT NULL, `timestamp` INTEGER NOT NULL, `gatewayLog` TEXT NOT NULL)")
            v1.execSQL("CREATE TABLE `automated_rules` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `ruleName` TEXT NOT NULL, `clientId` INTEGER NOT NULL, `clientName` TEXT NOT NULL, `serviceTitle` TEXT NOT NULL, `amount` REAL NOT NULL, `frequency` TEXT NOT NULL, `nextRunDate` INTEGER NOT NULL, `isActive` INTEGER NOT NULL, `autoCharge` INTEGER NOT NULL, `lastGeneratedInvoiceNum` TEXT)")

            v1.execSQL("INSERT INTO clients VALUES (1, 'Anna', 'EU Studio', 'anna@eu.nl', '', '', 'EUR', 1000)")
            v1.execSQL("INSERT INTO products_services VALUES (1, 'Design', 'Desc', 99.95, 'Hour', 21.0)")
            // Valid invoice + colliding orphan invoice (clientId = 0)
            v1.execSQL("INSERT INTO invoices VALUES (1, 'INV-DUP', 1, 'EU Studio', 'anna@eu.nl', 1000, 2000, 'Sent', 199.90, 41.98, 0.0, 241.88, 100.00, 0, 'None', '', 1000)")
            v1.execSQL("INSERT INTO invoices VALUES (2, 'INV-DUP', 0, 'Ghost', 'g@x.com', 1000, 2000, 'Sent', 10.00, 0.0, 0.0, 10.00, 0.0, 0, 'None', '', 1000)")
            v1.execSQL("INSERT INTO invoice_items VALUES (1, 1, 'Design', 2.0, 99.95, 21.0, 241.88)")
            v1.execSQL("INSERT INTO payment_transactions VALUES (1, 'TXN-1', 1, 'INV-DUP', 'EU Studio', 100.00, 'Card', 'Succeeded', 1500, 'ok')")
            v1.execSQL("INSERT INTO automated_rules VALUES (1, 'Monthly EU', 1, 'EU Studio', 'Retainer', 500.00, 'Monthly', 3000, 1, 1, NULL)")
            v1.version = 1
        }

        val migratedDb = Room.databaseBuilder(context, AppDatabase::class.java, dbName)
            .addMigrations(AppDatabase.MIGRATION_1_2)
            .allowMainThreadQueries()
            .build()

        try {
            val inv1 = migratedDb.invoiceDao().getInvoiceById(1L)!!
            assertEquals("EUR", inv1.currency)
            assertEquals(19990L, inv1.subtotalMinor)
            assertEquals(4198L, inv1.taxAmountMinor)
            assertEquals(24188L, inv1.totalAmountMinor)
            assertEquals(10000L, inv1.amountPaidMinor)

            val inv2 = migratedDb.invoiceDao().getInvoiceById(2L)!!
            assertNull(inv2.clientId) // orphan remapped safely
            assertEquals("INV-DUP-2", inv2.invoiceNumber) // deduplicated cleanly

            val product = migratedDb.productDao().getAllProducts().first().first()
            assertEquals(9995L, product.unitPriceMinor)
            assertEquals(2100, product.defaultTaxRateBps)

            val item = migratedDb.invoiceItemDao().getItemsForInvoice(1L).first().first()
            assertEquals(2000L, item.quantityMilli)
            assertEquals(24188L, item.totalPriceMinor)

            val payment = migratedDb.paymentDao().findByTransactionRef("TXN-1")!!
            assertEquals("EUR", payment.currency)
            assertEquals(10000L, payment.amountMinor)

            val rule = migratedDb.billingRuleDao().getAllRules().first().first()
            assertEquals("EUR", rule.currency)
            assertEquals(50000L, rule.amountMinor)
            assertEquals(1000, rule.taxRateBps)
        } finally {
            migratedDb.close()
            context.deleteDatabase(dbName)
        }
    }
}
