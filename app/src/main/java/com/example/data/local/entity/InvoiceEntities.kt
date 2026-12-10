package com.example.data.local.entity

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(
  tableName = "customers",
  indices = [Index(value = ["name"]), Index(value = ["phone"])],
)
data class Customer(
  @PrimaryKey(autoGenerate = true) val id: Long = 0L,
  val name: String,
  val phone: String = "",
  val address: String = "",
  val balanceSypMinor: Long = 0L, // positive = customer owes store
  val notes: String = "",
  val createdAt: Long = System.currentTimeMillis(),
  val isActive: Boolean = true,
)

@Entity(
  tableName = "suppliers",
  indices = [Index(value = ["name"]), Index(value = ["phone"])],
)
data class Supplier(
  @PrimaryKey(autoGenerate = true) val id: Long = 0L,
  val name: String,
  val phone: String = "",
  val address: String = "",
  val balanceSypMinor: Long = 0L, // positive = store owes supplier
  val notes: String = "",
  val createdAt: Long = System.currentTimeMillis(),
  val isActive: Boolean = true,
)

@Entity(
  tableName = "sales_invoices",
  foreignKeys = [
    ForeignKey(
      entity = Customer::class,
      parentColumns = ["id"],
      childColumns = ["customerId"],
      onDelete = ForeignKey.SET_NULL,
    )
  ],
  indices = [
    Index(value = ["invoiceNumber"], unique = true),
    Index(value = ["customerId"]),
    Index(value = ["createdAt"]),
    Index(value = ["status"]),
  ],
)
data class SalesInvoice(
  @PrimaryKey(autoGenerate = true) val id: Long = 0L,
  val invoiceNumber: String,
  val customerId: Long? = null,
  val userId: Long,
  val currency: String = "SYP",
  val exchangeRateScaled100: Long = 1_500_000L, // 15,000 SYP per USD
  val subtotalMinor: Long,
  val discountMinor: Long = 0L,
  val totalMinor: Long,
  val paidMinor: Long,
  val remainingMinor: Long,
  val baseTotalSypMinor: Long,
  val basePaidSypMinor: Long,
  val baseCogsSypMinor: Long,
  val paymentType: String = "CASH", // CASH, CREDIT, PARTIAL
  val status: String = "COMPLETED", // COMPLETED, CANCELLED, RETURNED
  val isReturn: Boolean = false,
  val originalInvoiceId: Long? = null,
  val notes: String = "",
  val createdAt: Long = System.currentTimeMillis(),
  val updatedAt: Long = System.currentTimeMillis(),
)

@Entity(
  tableName = "sales_invoice_items",
  foreignKeys = [
    ForeignKey(
      entity = SalesInvoice::class,
      parentColumns = ["id"],
      childColumns = ["invoiceId"],
      onDelete = ForeignKey.CASCADE,
    ),
    ForeignKey(
      entity = Product::class,
      parentColumns = ["id"],
      childColumns = ["productId"],
      onDelete = ForeignKey.RESTRICT,
    ),
  ],
  indices = [Index(value = ["invoiceId"]), Index(value = ["productId"])],
)
data class SalesInvoiceItem(
  @PrimaryKey(autoGenerate = true) val id: Long = 0L,
  val invoiceId: Long,
  val productId: Long,
  val productNameSnapshot: String,
  val skuSnapshot: String,
  val unitSnapshot: String,
  val quantityMilli: Long,
  val unitPriceMinor: Long,
  val lineDiscountMinor: Long = 0L,
  val lineTotalMinor: Long,
  val unitCostSypMinor: Long,
  val lineCostSypMinor: Long,
)

@Entity(
  tableName = "purchase_invoices",
  foreignKeys = [
    ForeignKey(
      entity = Supplier::class,
      parentColumns = ["id"],
      childColumns = ["supplierId"],
      onDelete = ForeignKey.SET_NULL,
    )
  ],
  indices = [
    Index(value = ["invoiceNumber"], unique = true),
    Index(value = ["supplierId"]),
    Index(value = ["createdAt"]),
    Index(value = ["status"]),
  ],
)
data class PurchaseInvoice(
  @PrimaryKey(autoGenerate = true) val id: Long = 0L,
  val invoiceNumber: String,
  val supplierId: Long? = null,
  val userId: Long,
  val currency: String = "SYP",
  val exchangeRateScaled100: Long = 1_500_000L,
  val subtotalMinor: Long,
  val discountMinor: Long = 0L,
  val additionalCostMinor: Long = 0L,
  val totalMinor: Long,
  val paidMinor: Long,
  val remainingMinor: Long,
  val baseTotalSypMinor: Long,
  val basePaidSypMinor: Long,
  val dueDate: Long? = null,
  val status: String = "COMPLETED", // COMPLETED, CANCELLED, RETURNED
  val isReturn: Boolean = false,
  val originalInvoiceId: Long? = null,
  val notes: String = "",
  val createdAt: Long = System.currentTimeMillis(),
  val updatedAt: Long = System.currentTimeMillis(),
)

@Entity(
  tableName = "purchase_invoice_items",
  foreignKeys = [
    ForeignKey(
      entity = PurchaseInvoice::class,
      parentColumns = ["id"],
      childColumns = ["invoiceId"],
      onDelete = ForeignKey.CASCADE,
    ),
    ForeignKey(
      entity = Product::class,
      parentColumns = ["id"],
      childColumns = ["productId"],
      onDelete = ForeignKey.RESTRICT,
    ),
  ],
  indices = [Index(value = ["invoiceId"]), Index(value = ["productId"])],
)
data class PurchaseInvoiceItem(
  @PrimaryKey(autoGenerate = true) val id: Long = 0L,
  val invoiceId: Long,
  val productId: Long,
  val productNameSnapshot: String,
  val skuSnapshot: String,
  val quantityMilli: Long,
  val unitPriceMinor: Long,
  val lineDiscountMinor: Long = 0L,
  val lineTotalMinor: Long,
  val effectiveUnitCostSypMinor: Long,
)
