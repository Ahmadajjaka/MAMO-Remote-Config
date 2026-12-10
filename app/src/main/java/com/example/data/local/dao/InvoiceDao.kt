package com.example.data.local.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import com.example.data.local.entity.Customer
import com.example.data.local.entity.PurchaseInvoice
import com.example.data.local.entity.PurchaseInvoiceItem
import com.example.data.local.entity.SalesInvoice
import com.example.data.local.entity.SalesInvoiceItem
import com.example.data.local.entity.Supplier
import kotlinx.coroutines.flow.Flow

@Dao
interface InvoiceDao {
  // Customers
  @Query("SELECT * FROM customers WHERE isActive = 1 ORDER BY name ASC")
  fun observeCustomers(): Flow<List<Customer>>

  @Query("SELECT * FROM customers WHERE id = :id LIMIT 1")
  suspend fun getCustomerById(id: Long): Customer?

  @Query("SELECT COALESCE(SUM(CASE WHEN balanceSypMinor > 0 THEN balanceSypMinor ELSE 0 END), 0) FROM customers WHERE isActive = 1")
  fun observeTotalCustomerReceivables(): Flow<Long>

  @Query("SELECT * FROM customers WHERE isActive = 1 AND balanceSypMinor > 0 ORDER BY balanceSypMinor DESC")
  suspend fun getCustomersWithDebtOnce(): List<Customer>

  @Insert(onConflict = OnConflictStrategy.ABORT)
  suspend fun insertCustomer(customer: Customer): Long

  @Update
  suspend fun updateCustomer(customer: Customer)

  // Suppliers
  @Query("SELECT * FROM suppliers WHERE isActive = 1 ORDER BY name ASC")
  fun observeSuppliers(): Flow<List<Supplier>>

  @Query("SELECT * FROM suppliers WHERE id = :id LIMIT 1")
  suspend fun getSupplierById(id: Long): Supplier?

  @Query("SELECT COALESCE(SUM(CASE WHEN balanceSypMinor > 0 THEN balanceSypMinor ELSE 0 END), 0) FROM suppliers WHERE isActive = 1")
  fun observeTotalSupplierPayables(): Flow<Long>

  @Insert(onConflict = OnConflictStrategy.ABORT)
  suspend fun insertSupplier(supplier: Supplier): Long

  @Update
  suspend fun updateSupplier(supplier: Supplier)

  // Sales Invoices
  @Query("SELECT * FROM sales_invoices ORDER BY createdAt DESC")
  fun observeSalesInvoices(): Flow<List<SalesInvoice>>

  @Query("SELECT * FROM sales_invoices WHERE customerId = :customerId ORDER BY createdAt DESC")
  fun observeSalesForCustomer(customerId: Long): Flow<List<SalesInvoice>>

  @Query("SELECT * FROM sales_invoices WHERE id = :id LIMIT 1")
  suspend fun getSalesInvoiceById(id: Long): SalesInvoice?

  @Query("SELECT * FROM sales_invoice_items WHERE invoiceId = :invoiceId")
  suspend fun getSalesInvoiceItems(invoiceId: Long): List<SalesInvoiceItem>

  @Query("SELECT * FROM sales_invoice_items WHERE invoiceId = :invoiceId")
  fun observeSalesInvoiceItems(invoiceId: Long): Flow<List<SalesInvoiceItem>>

  @Insert
  suspend fun insertSalesInvoice(invoice: SalesInvoice): Long

  @Update
  suspend fun updateSalesInvoice(invoice: SalesInvoice)

  @Insert
  suspend fun insertSalesInvoiceItems(items: List<SalesInvoiceItem>)

  @Query("DELETE FROM sales_invoice_items WHERE invoiceId = :invoiceId")
  suspend fun deleteSalesInvoiceItems(invoiceId: Long)

  @Query(
    """
    SELECT * FROM sales_invoices
    WHERE status = 'COMPLETED' AND createdAt >= :fromTime AND createdAt <= :toTime
    ORDER BY createdAt DESC
    """
  )
  suspend fun getCompletedSalesInRange(fromTime: Long, toTime: Long): List<SalesInvoice>

  @Query(
    """
    SELECT * FROM sales_invoices
    WHERE status = 'COMPLETED' AND createdAt >= :fromTime AND createdAt <= :toTime
    ORDER BY createdAt DESC
    """
  )
  fun observeCompletedSalesInRange(fromTime: Long, toTime: Long): Flow<List<SalesInvoice>>

  // Purchase Invoices
  @Query("SELECT * FROM purchase_invoices ORDER BY createdAt DESC")
  fun observePurchaseInvoices(): Flow<List<PurchaseInvoice>>

  @Query("SELECT * FROM purchase_invoices WHERE supplierId = :supplierId ORDER BY createdAt DESC")
  fun observePurchasesForSupplier(supplierId: Long): Flow<List<PurchaseInvoice>>

  @Query("SELECT * FROM purchase_invoices WHERE id = :id LIMIT 1")
  suspend fun getPurchaseInvoiceById(id: Long): PurchaseInvoice?

  @Query("SELECT * FROM purchase_invoice_items WHERE invoiceId = :invoiceId")
  suspend fun getPurchaseInvoiceItems(invoiceId: Long): List<PurchaseInvoiceItem>

  @Query("SELECT * FROM purchase_invoice_items WHERE invoiceId = :invoiceId")
  fun observePurchaseInvoiceItems(invoiceId: Long): Flow<List<PurchaseInvoiceItem>>

  @Insert
  suspend fun insertPurchaseInvoice(invoice: PurchaseInvoice): Long

  @Update
  suspend fun updatePurchaseInvoice(invoice: PurchaseInvoice)

  @Insert
  suspend fun insertPurchaseInvoiceItems(items: List<PurchaseInvoiceItem>)

  @Query(
    """
    SELECT * FROM purchase_invoices
    WHERE status = 'COMPLETED' AND createdAt >= :fromTime AND createdAt <= :toTime
    ORDER BY createdAt DESC
    """
  )
  suspend fun getCompletedPurchasesInRange(fromTime: Long, toTime: Long): List<PurchaseInvoice>

  @Query(
    """
    SELECT * FROM purchase_invoices
    WHERE status = 'COMPLETED' AND createdAt >= :fromTime AND createdAt <= :toTime
    ORDER BY createdAt DESC
    """
  )
  fun observeCompletedPurchasesInRange(fromTime: Long, toTime: Long): Flow<List<PurchaseInvoice>>

  @Query(
    """
    SELECT * FROM purchase_invoices
    WHERE status = 'COMPLETED' AND isReturn = 0 AND remainingMinor > 0 AND dueDate IS NOT NULL AND dueDate <= :nowMillis
    ORDER BY dueDate ASC
    """
  )
  suspend fun getOverdueSupplierInvoices(nowMillis: Long): List<PurchaseInvoice>
}
