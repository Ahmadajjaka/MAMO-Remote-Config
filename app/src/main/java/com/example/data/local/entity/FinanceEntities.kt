package com.example.data.local.entity

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(
  tableName = "debt_payments",
  foreignKeys = [
    ForeignKey(
      entity = Customer::class,
      parentColumns = ["id"],
      childColumns = ["customerId"],
      onDelete = ForeignKey.CASCADE,
    ),
    ForeignKey(
      entity = Supplier::class,
      parentColumns = ["id"],
      childColumns = ["supplierId"],
      onDelete = ForeignKey.CASCADE,
    ),
  ],
  indices = [
    Index(value = ["customerId"]),
    Index(value = ["supplierId"]),
    Index(value = ["paidAt"]),
  ],
)
data class DebtPayment(
  @PrimaryKey(autoGenerate = true) val id: Long = 0L,
  val partyType: String, // CUSTOMER, SUPPLIER
  val customerId: Long? = null,
  val supplierId: Long? = null,
  val invoiceId: Long? = null,
  val currency: String = "SYP",
  val exchangeRateScaled100: Long = 1_500_000L,
  val amountMinor: Long,
  val baseAmountSypMinor: Long,
  val userId: Long,
  val notes: String = "",
  val paidAt: Long = System.currentTimeMillis(),
)

@Entity(
  tableName = "expenses",
  indices = [Index(value = ["expenseDate"]), Index(value = ["category"])],
)
data class Expense(
  @PrimaryKey(autoGenerate = true) val id: Long = 0L,
  val category: String, // SALARIES, RENT, ELECTRICITY, TRANSPORT, MAINTENANCE, MISC
  val title: String,
  val currency: String = "SYP",
  val exchangeRateScaled100: Long = 1_500_000L,
  val amountMinor: Long,
  val baseAmountSypMinor: Long,
  val userId: Long,
  val notes: String = "",
  val expenseDate: Long = System.currentTimeMillis(),
  val createdAt: Long = System.currentTimeMillis(),
)

@Entity(
  tableName = "owner_withdrawals",
  indices = [Index(value = ["withdrawalDate"])],
)
data class OwnerWithdrawal(
  @PrimaryKey(autoGenerate = true) val id: Long = 0L,
  val ownerName: String = "أحمد نوار المامو",
  val currency: String = "SYP",
  val exchangeRateScaled100: Long = 1_500_000L,
  val amountMinor: Long,
  val baseAmountSypMinor: Long,
  val reason: String,
  val userId: Long,
  val withdrawalDate: Long = System.currentTimeMillis(),
  val createdAt: Long = System.currentTimeMillis(),
)

@Entity(
  tableName = "cash_transactions",
  indices = [Index(value = ["createdAt"]), Index(value = ["type"])],
)
data class CashTransaction(
  @PrimaryKey(autoGenerate = true) val id: Long = 0L,
  val direction: String, // IN, OUT
  val type: String, // SALE_RECEIPT, PURCHASE_PAYMENT, CUSTOMER_PAYMENT, SUPPLIER_PAYMENT, EXPENSE, OWNER_WITHDRAWAL, ADJUSTMENT, OPENING_BALANCE, SALE_RETURN_REFUND, PURCHASE_RETURN_REFUND
  val referenceType: String,
  val referenceId: Long? = null,
  val currency: String = "SYP",
  val exchangeRateScaled100: Long = 1_500_000L,
  val amountMinor: Long,
  val baseAmountSypMinor: Long,
  val balanceAfterSypMinor: Long,
  val userId: Long,
  val description: String,
  val createdAt: Long = System.currentTimeMillis(),
)

@Entity(
  tableName = "monthly_report_archives",
  indices = [Index(value = ["yearMonth"], unique = true)],
)
data class MonthlyReportArchive(
  @PrimaryKey(autoGenerate = true) val id: Long = 0L,
  val yearMonth: String, // YYYY-MM
  val totalSalesSypMinor: Long,
  val totalPurchasesSypMinor: Long,
  val totalCogsSypMinor: Long,
  val grossProfitSypMinor: Long,
  val operatingExpensesSypMinor: Long,
  val netProfitSypMinor: Long,
  val ownerWithdrawalsSypMinor: Long,
  val cashInSypMinor: Long,
  val cashOutSypMinor: Long,
  val closingCashSypMinor: Long,
  val inventoryValuationSypMinor: Long,
  val customerReceivablesSypMinor: Long,
  val supplierPayablesSypMinor: Long,
  val archivedAt: Long = System.currentTimeMillis(),
  val archivedByUserId: Long,
)
