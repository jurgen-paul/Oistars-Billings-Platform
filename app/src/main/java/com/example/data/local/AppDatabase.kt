package com.example.data.local

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import com.example.data.model.*

@Database(
    entities = [
        Client::class,
        ProductService::class,
        Invoice::class,
        InvoiceItem::class,
        PaymentTransaction::class,
        AutomatedBillingRule::class
    ],
    version = 2,
    exportSchema = true
)
abstract class AppDatabase : RoomDatabase() {
    abstract fun clientDao(): ClientDao
    abstract fun productDao(): ProductDao
    abstract fun invoiceDao(): InvoiceDao
    abstract fun invoiceItemDao(): InvoiceItemDao
    abstract fun paymentDao(): PaymentDao
    abstract fun billingRuleDao(): BillingRuleDao

    companion object {
        @Volatile
        private var INSTANCE: AppDatabase? = null

        /**
         * Explicit v1 -> v2 migration:
         * - Converts floating-point money columns to integer minor units (×100).
         * - Converts quantity to milli-units (×1000) and tax rates to basis points (×100).
         * - Adds per-record currency (inherited from client where available, fallback 'USD').
         * - Deduplicates any legacy colliding invoiceNumber / transactionRef values.
         * - Adds foreign keys, indexes, and unique constraints without wiping user data.
         */
        val MIGRATION_1_2: Migration = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("PRAGMA foreign_keys = OFF")

                // 1. Products & services
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `products_services_new` (
                        `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        `title` TEXT NOT NULL,
                        `description` TEXT NOT NULL,
                        `unitPriceMinor` INTEGER NOT NULL,
                        `currency` TEXT NOT NULL,
                        `unitType` TEXT NOT NULL,
                        `defaultTaxRateBps` INTEGER NOT NULL
                    )
                    """.trimIndent()
                )
                db.execSQL(
                    """
                    INSERT INTO `products_services_new` (`id`, `title`, `description`, `unitPriceMinor`, `currency`, `unitType`, `defaultTaxRateBps`)
                    SELECT `id`, `title`, `description`,
                           CAST(ROUND(`unitPrice` * 100.0) AS INTEGER),
                           'USD',
                           `unitType`,
                           CAST(ROUND(`defaultTaxRate` * 100.0) AS INTEGER)
                    FROM `products_services`
                    """.trimIndent()
                )
                db.execSQL("DROP TABLE `products_services`")
                db.execSQL("ALTER TABLE `products_services_new` RENAME TO `products_services`")

                // 2. Invoices (map orphaned clientId values to NULL so FK SET_NULL constraint is valid)
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `invoices_new` (
                        `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        `invoiceNumber` TEXT NOT NULL,
                        `clientId` INTEGER,
                        `clientName` TEXT NOT NULL,
                        `clientEmail` TEXT NOT NULL,
                        `currency` TEXT NOT NULL,
                        `issueDate` INTEGER NOT NULL,
                        `dueDate` INTEGER NOT NULL,
                        `status` TEXT NOT NULL,
                        `subtotalMinor` INTEGER NOT NULL,
                        `taxAmountMinor` INTEGER NOT NULL,
                        `discountAmountMinor` INTEGER NOT NULL,
                        `totalAmountMinor` INTEGER NOT NULL,
                        `amountPaidMinor` INTEGER NOT NULL,
                        `isRecurring` INTEGER NOT NULL,
                        `recurringInterval` TEXT NOT NULL,
                        `notes` TEXT NOT NULL,
                        `updatedAt` INTEGER NOT NULL,
                        FOREIGN KEY(`clientId`) REFERENCES `clients`(`id`) ON UPDATE NO ACTION ON DELETE SET NULL
                    )
                    """.trimIndent()
                )
                db.execSQL(
                    """
                    INSERT INTO `invoices_new` (
                        `id`, `invoiceNumber`, `clientId`, `clientName`, `clientEmail`, `currency`,
                        `issueDate`, `dueDate`, `status`, `subtotalMinor`, `taxAmountMinor`,
                        `discountAmountMinor`, `totalAmountMinor`, `amountPaidMinor`,
                        `isRecurring`, `recurringInterval`, `notes`, `updatedAt`
                    )
                    SELECT i.`id`,
                           CASE
                               WHEN EXISTS (SELECT 1 FROM `invoices` i2 WHERE i2.`invoiceNumber` = i.`invoiceNumber` AND i2.`id` < i.`id`)
                               THEN i.`invoiceNumber` || '-' || i.`id`
                               ELSE i.`invoiceNumber`
                           END,
                           c.`id`,
                           i.`clientName`,
                           i.`clientEmail`,
                           COALESCE(NULLIF(UPPER(TRIM(c.`currency`)), ''), 'USD'),
                           i.`issueDate`,
                           i.`dueDate`,
                           i.`status`,
                           CAST(ROUND(i.`subtotal` * 100.0) AS INTEGER),
                           CAST(ROUND(i.`taxAmount` * 100.0) AS INTEGER),
                           CAST(ROUND(i.`discountAmount` * 100.0) AS INTEGER),
                           CAST(ROUND(i.`totalAmount` * 100.0) AS INTEGER),
                           CAST(ROUND(i.`amountPaid` * 100.0) AS INTEGER),
                           i.`isRecurring`,
                           i.`recurringInterval`,
                           i.`notes`,
                           i.`updatedAt`
                    FROM `invoices` i
                    LEFT JOIN `clients` c ON c.`id` = i.`clientId`
                    """.trimIndent()
                )
                db.execSQL("DROP TABLE `invoices`")
                db.execSQL("ALTER TABLE `invoices_new` RENAME TO `invoices`")
                db.execSQL("CREATE UNIQUE INDEX IF NOT EXISTS `index_invoices_invoiceNumber` ON `invoices` (`invoiceNumber`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_invoices_clientId` ON `invoices` (`clientId`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_invoices_status` ON `invoices` (`status`)")

                // 3. Invoice items (drop any truly orphaned items whose invoice no longer exists)
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `invoice_items_new` (
                        `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        `invoiceId` INTEGER NOT NULL,
                        `itemTitle` TEXT NOT NULL,
                        `quantityMilli` INTEGER NOT NULL,
                        `unitPriceMinor` INTEGER NOT NULL,
                        `taxRateBps` INTEGER NOT NULL,
                        `totalPriceMinor` INTEGER NOT NULL,
                        FOREIGN KEY(`invoiceId`) REFERENCES `invoices`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE
                    )
                    """.trimIndent()
                )
                db.execSQL(
                    """
                    INSERT INTO `invoice_items_new` (`id`, `invoiceId`, `itemTitle`, `quantityMilli`, `unitPriceMinor`, `taxRateBps`, `totalPriceMinor`)
                    SELECT it.`id`, it.`invoiceId`, it.`itemTitle`,
                           CAST(ROUND(it.`quantity` * 1000.0) AS INTEGER),
                           CAST(ROUND(it.`unitPrice` * 100.0) AS INTEGER),
                           CAST(ROUND(it.`taxRate` * 100.0) AS INTEGER),
                           CAST(ROUND(it.`totalPrice` * 100.0) AS INTEGER)
                    FROM `invoice_items` it
                    INNER JOIN `invoices` inv ON inv.`id` = it.`invoiceId`
                    """.trimIndent()
                )
                db.execSQL("DROP TABLE `invoice_items`")
                db.execSQL("ALTER TABLE `invoice_items_new` RENAME TO `invoice_items`")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_invoice_items_invoiceId` ON `invoice_items` (`invoiceId`)")

                // 4. Payment transactions
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `payment_transactions_new` (
                        `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        `transactionRef` TEXT NOT NULL,
                        `invoiceId` INTEGER NOT NULL,
                        `invoiceNumber` TEXT NOT NULL,
                        `clientName` TEXT NOT NULL,
                        `currency` TEXT NOT NULL,
                        `amountMinor` INTEGER NOT NULL,
                        `paymentMethod` TEXT NOT NULL,
                        `status` TEXT NOT NULL,
                        `timestamp` INTEGER NOT NULL,
                        `gatewayLog` TEXT NOT NULL,
                        FOREIGN KEY(`invoiceId`) REFERENCES `invoices`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE
                    )
                    """.trimIndent()
                )
                db.execSQL(
                    """
                    INSERT INTO `payment_transactions_new` (
                        `id`, `transactionRef`, `invoiceId`, `invoiceNumber`, `clientName`,
                        `currency`, `amountMinor`, `paymentMethod`, `status`, `timestamp`, `gatewayLog`
                    )
                    SELECT p.`id`,
                           CASE
                               WHEN EXISTS (SELECT 1 FROM `payment_transactions` p2 WHERE p2.`transactionRef` = p.`transactionRef` AND p2.`id` < p.`id`)
                               THEN p.`transactionRef` || '-' || p.`id`
                               ELSE p.`transactionRef`
                           END,
                           p.`invoiceId`,
                           p.`invoiceNumber`,
                           p.`clientName`,
                           inv.`currency`,
                           CAST(ROUND(p.`amount` * 100.0) AS INTEGER),
                           p.`paymentMethod`,
                           p.`status`,
                           p.`timestamp`,
                           p.`gatewayLog`
                    FROM `payment_transactions` p
                    INNER JOIN `invoices` inv ON inv.`id` = p.`invoiceId`
                    """.trimIndent()
                )
                db.execSQL("DROP TABLE `payment_transactions`")
                db.execSQL("ALTER TABLE `payment_transactions_new` RENAME TO `payment_transactions`")
                db.execSQL("CREATE UNIQUE INDEX IF NOT EXISTS `index_payment_transactions_transactionRef` ON `payment_transactions` (`transactionRef`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_payment_transactions_invoiceId` ON `payment_transactions` (`invoiceId`)")

                // 5. Automated billing rules
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `automated_rules_new` (
                        `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        `ruleName` TEXT NOT NULL,
                        `clientId` INTEGER NOT NULL,
                        `clientName` TEXT NOT NULL,
                        `serviceTitle` TEXT NOT NULL,
                        `currency` TEXT NOT NULL,
                        `amountMinor` INTEGER NOT NULL,
                        `taxRateBps` INTEGER NOT NULL,
                        `frequency` TEXT NOT NULL,
                        `nextRunDate` INTEGER NOT NULL,
                        `isActive` INTEGER NOT NULL,
                        `autoCharge` INTEGER NOT NULL,
                        `lastGeneratedInvoiceNum` TEXT,
                        FOREIGN KEY(`clientId`) REFERENCES `clients`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE
                    )
                    """.trimIndent()
                )
                db.execSQL(
                    """
                    INSERT INTO `automated_rules_new` (
                        `id`, `ruleName`, `clientId`, `clientName`, `serviceTitle`,
                        `currency`, `amountMinor`, `taxRateBps`, `frequency`,
                        `nextRunDate`, `isActive`, `autoCharge`, `lastGeneratedInvoiceNum`
                    )
                    SELECT r.`id`, r.`ruleName`, r.`clientId`, r.`clientName`, r.`serviceTitle`,
                           COALESCE(NULLIF(UPPER(TRIM(c.`currency`)), ''), 'USD'),
                           CAST(ROUND(r.`amount` * 100.0) AS INTEGER),
                           1000,
                           r.`frequency`,
                           r.`nextRunDate`,
                           r.`isActive`,
                           r.`autoCharge`,
                           r.`lastGeneratedInvoiceNum`
                    FROM `automated_rules` r
                    INNER JOIN `clients` c ON c.`id` = r.`clientId`
                    """.trimIndent()
                )
                db.execSQL("DROP TABLE `automated_rules`")
                db.execSQL("ALTER TABLE `automated_rules_new` RENAME TO `automated_rules`")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_automated_rules_clientId` ON `automated_rules` (`clientId`)")

                db.execSQL("PRAGMA foreign_keys = ON")
            }
        }

        private val FOREIGN_KEY_CALLBACK = object : Callback() {
            override fun onOpen(db: SupportSQLiteDatabase) {
                super.onOpen(db)
                db.execSQL("PRAGMA foreign_keys = ON")
            }
        }

        fun getDatabase(context: Context): AppDatabase {
            return INSTANCE ?: synchronized(this) {
                val instance = Room.databaseBuilder(
                    context.applicationContext,
                    AppDatabase::class.java,
                    "oistars_billing_database"
                )
                    .addMigrations(MIGRATION_1_2)
                    .addCallback(FOREIGN_KEY_CALLBACK)
                    .build()
                INSTANCE = instance
                instance
            }
        }
    }
}
