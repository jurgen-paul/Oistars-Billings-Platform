package com.example.data.model

import androidx.room.Entity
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
    val unitPrice: Double,
    val unitType: String = "Unit", // e.g., "Hour", "Month", "Fixed", "Unit"
    val defaultTaxRate: Double = 10.0
)

@Entity(tableName = "invoices")
data class Invoice(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val invoiceNumber: String, // e.g. INV-2026-001
    val clientId: Long,
    val clientName: String,
    val clientEmail: String,
    val issueDate: Long = System.currentTimeMillis(),
    val dueDate: Long,
    val status: String, // "Draft", "Sent", "Paid", "Overdue", "Processing", "Cancelled"
    val subtotal: Double,
    val taxAmount: Double,
    val discountAmount: Double = 0.0,
    val totalAmount: Double,
    val amountPaid: Double = 0.0,
    val isRecurring: Boolean = false,
    val recurringInterval: String = "None", // "None", "Monthly", "Bi-weekly", "Annual"
    val notes: String = "",
    val updatedAt: Long = System.currentTimeMillis()
)

@Entity(tableName = "invoice_items")
data class InvoiceItem(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val invoiceId: Long,
    val itemTitle: String,
    val quantity: Double,
    val unitPrice: Double,
    val taxRate: Double = 0.0,
    val totalPrice: Double
)

@Entity(tableName = "payment_transactions")
data class PaymentTransaction(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val transactionRef: String,
    val invoiceId: Long,
    val invoiceNumber: String,
    val clientName: String,
    val amount: Double,
    val paymentMethod: String, // "Credit Card", "Bank Transfer", "Auto-Debit", "Stripe Direct"
    val status: String, // "Succeeded", "Processing", "Failed"
    val timestamp: Long = System.currentTimeMillis(),
    val gatewayLog: String = "Transaction processed successfully"
)

@Entity(tableName = "automated_rules")
data class AutomatedBillingRule(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val ruleName: String,
    val clientId: Long,
    val clientName: String,
    val serviceTitle: String,
    val amount: Double,
    val frequency: String, // "Monthly", "Quarterly", "Annual"
    val nextRunDate: Long,
    val isActive: Boolean = true,
    val autoCharge: Boolean = true,
    val lastGeneratedInvoiceNum: String? = null
)
