package com.example.data.local

import androidx.room.*
import com.example.data.model.*
import kotlinx.coroutines.flow.Flow

@Dao
interface ClientDao {
    @Query("SELECT * FROM clients ORDER BY name ASC")
    fun getAllClients(): Flow<List<Client>>

    @Query("SELECT * FROM clients WHERE id = :id")
    suspend fun getClientById(id: Long): Client?

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insertClient(client: Client): Long

    @Update
    suspend fun updateClient(client: Client)

    @Delete
    suspend fun deleteClient(client: Client)
}

@Dao
interface ProductDao {
    @Query("SELECT * FROM products_services ORDER BY title ASC")
    fun getAllProducts(): Flow<List<ProductService>>

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insertProduct(product: ProductService): Long

    @Delete
    suspend fun deleteProduct(product: ProductService)
}

@Dao
interface InvoiceDao {
    @Query("SELECT * FROM invoices ORDER BY issueDate DESC")
    fun getAllInvoices(): Flow<List<Invoice>>

    @Query("SELECT * FROM invoices WHERE id = :id")
    suspend fun getInvoiceById(id: Long): Invoice?

    @Query("SELECT * FROM invoices WHERE invoiceNumber = :invoiceNumber LIMIT 1")
    suspend fun getInvoiceByNumber(invoiceNumber: String): Invoice?

    @Query("SELECT * FROM invoices WHERE clientId = :clientId ORDER BY issueDate DESC")
    fun getInvoicesForClient(clientId: Long): Flow<List<Invoice>>

    @Query("SELECT * FROM invoices WHERE status = :status ORDER BY issueDate DESC")
    fun getInvoicesByStatus(status: String): Flow<List<Invoice>>

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insertInvoice(invoice: Invoice): Long

    @Update
    suspend fun updateInvoice(invoice: Invoice)

    @Query("UPDATE invoices SET status = :status, amountPaidMinor = :amountPaidMinor, updatedAt = :timestamp WHERE id = :id")
    suspend fun updateInvoiceStatus(
        id: Long,
        status: String,
        amountPaidMinor: Long,
        timestamp: Long = System.currentTimeMillis()
    )

    @Delete
    suspend fun deleteInvoice(invoice: Invoice)

    @Query("SELECT COUNT(*) FROM invoices")
    fun getInvoiceCount(): Flow<Int>
}

@Dao
interface InvoiceItemDao {
    @Query("SELECT * FROM invoice_items WHERE invoiceId = :invoiceId")
    fun getItemsForInvoice(invoiceId: Long): Flow<List<InvoiceItem>>

    @Query("SELECT * FROM invoice_items ORDER BY id ASC")
    suspend fun getAllItems(): List<InvoiceItem>

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insertItems(items: List<InvoiceItem>)

    @Query("DELETE FROM invoice_items WHERE invoiceId = :invoiceId")
    suspend fun deleteItemsForInvoice(invoiceId: Long)
}

@Dao
interface PaymentDao {
    @Query("SELECT * FROM payment_transactions ORDER BY timestamp DESC")
    fun getAllPayments(): Flow<List<PaymentTransaction>>

    @Query("SELECT * FROM payment_transactions WHERE invoiceId = :invoiceId ORDER BY timestamp DESC")
    fun getPaymentsForInvoice(invoiceId: Long): Flow<List<PaymentTransaction>>

    @Query("SELECT * FROM payment_transactions WHERE transactionRef = :transactionRef LIMIT 1")
    suspend fun findByTransactionRef(transactionRef: String): PaymentTransaction?

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insertPayment(payment: PaymentTransaction): Long
}

@Dao
interface BillingRuleDao {
    @Query("SELECT * FROM automated_rules ORDER BY nextRunDate ASC")
    fun getAllRules(): Flow<List<AutomatedBillingRule>>

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insertRule(rule: AutomatedBillingRule): Long

    @Update
    suspend fun updateRule(rule: AutomatedBillingRule)

    @Delete
    suspend fun deleteRule(rule: AutomatedBillingRule)
}
