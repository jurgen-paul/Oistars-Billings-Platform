package com.example.data.model

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(tableName = "clients")
data class Client(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    val companyName: String,
    val email: String,
    val phone: String,
    val address: String,
    val currency: String = "USD",
    val createdAt: Long = System.currentTimeMillis()
)

@Entity(tableName = "products_services")
data class ProductService(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val title: String,
    val description: String,
    val unitPriceMinor: Long,
    val currency: String = "USD",
    val unitType: String = "Unit", // e.g., "Hour", "Month", "Fixed", "Unit"
    val defaultTaxRateBps: Int = 1000 // basis points: 1000 = 10.00%
)

@Entity(
    tableName = "invoices",
    foreignKeys = [
        ForeignKey(
            entity = Client::class,
            parentColumns = ["id"],
            childColumns = ["clientId"],
            onDelete = ForeignKey.SET_NULL
        )
    ],
    indices = [
        Index(value = ["invoiceNumber"], unique = true),
        Index(value = ["clientId"]),
        Index(value = ["status"])
    ]
)
data class Invoice(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val invoiceNumber: String, // e.g. INV-2027-A1B2C3
    val clientId: Long?, // nullable so deleting a client preserves invoice records
    val clientName: String,
    val clientEmail: String,
    val currency: String = "USD",
    val issueDate: Long = System.currentTimeMillis(),
    val dueDate: Long,
    val status: String, // "Draft", "Sent", "Paid", "Overdue", "Processing", "Cancelled"
    val subtotalMinor: Long,
    val taxAmountMinor: Long,
    val discountAmountMinor: Long = 0L,
    val totalAmountMinor: Long,
    val amountPaidMinor: Long = 0L,
    val isRecurring: Boolean = false,
    val recurringInterval: String = "None", // "None", "Bi-weekly", "Monthly", "Quarterly", "Annual"
    val notes: String = "",
    val updatedAt: Long = System.currentTimeMillis()
)

@Entity(
    tableName = "invoice_items",
    foreignKeys = [
        ForeignKey(
            entity = Invoice::class,
            parentColumns = ["id"],
            childColumns = ["invoiceId"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [
        Index(value = ["invoiceId"])
    ]
)
data class InvoiceItem(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val invoiceId: Long,
    val itemTitle: String,
    val quantityMilli: Long, // 1000 = 1.000 units
    val unitPriceMinor: Long,
    val taxRateBps: Int = 0, // basis points: 1000 = 10.00%
    val totalPriceMinor: Long
)

@Entity(
    tableName = "payment_transactions",
    foreignKeys = [
        ForeignKey(
            entity = Invoice::class,
            parentColumns = ["id"],
            childColumns = ["invoiceId"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [
        Index(value = ["transactionRef"], unique = true),
        Index(value = ["invoiceId"])
    ]
)
data class PaymentTransaction(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val transactionRef: String,
    val invoiceId: Long,
    val invoiceNumber: String,
    val clientName: String,
    val currency: String = "USD",
    val amountMinor: Long,
    val paymentMethod: String, // "Credit Card", "Bank Transfer", "Auto-Debit Gateway", "Stripe Checkout"
    val status: String, // "Succeeded", "Processing", "Failed"
    val timestamp: Long = System.currentTimeMillis(),
    val gatewayLog: String = "Transaction processed successfully"
)

@Entity(
    tableName = "automated_rules",
    foreignKeys = [
        ForeignKey(
            entity = Client::class,
            parentColumns = ["id"],
            childColumns = ["clientId"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [
        Index(value = ["clientId"])
    ]
)
data class AutomatedBillingRule(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val ruleName: String,
    val clientId: Long,
    val clientName: String,
    val serviceTitle: String,
    val currency: String = "USD",
    val amountMinor: Long,
    val taxRateBps: Int = 1000, // basis points: 1000 = 10.00%
    val frequency: String, // "Bi-weekly", "Monthly", "Quarterly", "Annual"
    val nextRunDate: Long,
    val isActive: Boolean = true,
    val autoCharge: Boolean = true,
    val lastGeneratedInvoiceNum: String? = null
)
