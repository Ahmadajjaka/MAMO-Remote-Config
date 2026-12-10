package com.example.data.local.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import com.example.data.local.entity.CashTransaction
import com.example.data.local.entity.DebtPayment
import com.example.data.local.entity.Expense
import com.example.data.local.entity.MonthlyReportArchive
import com.example.data.local.entity.OwnerWithdrawal
import kotlinx.coroutines.flow.Flow

@Dao
interface FinanceDao {
  // Debt Payments
  @Insert
  suspend fun insertDebtPayment(payment: DebtPayment): Long

  @Query("SELECT * FROM debt_payments WHERE customerId = :customerId ORDER BY paidAt DESC")
  fun observeCustomerPayments(customerId: Long): Flow<List<DebtPayment>>

  @Query("SELECT * FROM debt_payments WHERE supplierId = :supplierId ORDER BY paidAt DESC")
  fun observeSupplierPayments(supplierId: Long): Flow<List<DebtPayment>>

  // Expenses
  @Insert
  suspend fun insertExpense(expense: Expense): Long

  @Query("SELECT * FROM expenses ORDER BY expenseDate DESC")
  fun observeExpenses(): Flow<List<Expense>>

  @Query("SELECT * FROM expenses WHERE expenseDate >= :fromTime AND expenseDate <= :toTime ORDER BY expenseDate DESC")
  suspend fun getExpensesInRange(fromTime: Long, toTime: Long): List<Expense>

  @Query("SELECT COALESCE(SUM(baseAmountSypMinor), 0) FROM expenses WHERE expenseDate >= :fromTime AND expenseDate <= :toTime")
  fun observeExpensesTotalInRange(fromTime: Long, toTime: Long): Flow<Long>

  // Owner Withdrawals
  @Insert
  suspend fun insertOwnerWithdrawal(withdrawal: OwnerWithdrawal): Long

  @Query("SELECT * FROM owner_withdrawals ORDER BY withdrawalDate DESC")
  fun observeOwnerWithdrawals(): Flow<List<OwnerWithdrawal>>

  @Query("SELECT * FROM owner_withdrawals WHERE withdrawalDate >= :fromTime AND withdrawalDate <= :toTime ORDER BY withdrawalDate DESC")
  suspend fun getWithdrawalsInRange(fromTime: Long, toTime: Long): List<OwnerWithdrawal>

  // Cash Transactions
  @Insert
  suspend fun insertCashTransaction(transaction: CashTransaction): Long

  @Query("SELECT * FROM cash_transactions ORDER BY createdAt DESC, id DESC LIMIT 250")
  fun observeCashTransactions(): Flow<List<CashTransaction>>

  @Query("SELECT * FROM cash_transactions ORDER BY createdAt DESC, id DESC LIMIT 1")
  suspend fun getLatestCashTransaction(): CashTransaction?

  @Query("SELECT balanceAfterSypMinor FROM cash_transactions ORDER BY createdAt DESC, id DESC LIMIT 1")
  fun observeLatestCashBalance(): Flow<Long?>

  @Query("SELECT * FROM cash_transactions WHERE createdAt >= :fromTime AND createdAt <= :toTime ORDER BY createdAt DESC, id DESC")
  suspend fun getCashTransactionsInRange(fromTime: Long, toTime: Long): List<CashTransaction>

  // Monthly Report Archive
  @Insert(onConflict = OnConflictStrategy.REPLACE)
  suspend fun insertOrUpdateMonthlyArchive(archive: MonthlyReportArchive): Long

  @Query("SELECT * FROM monthly_report_archives ORDER BY yearMonth DESC")
  fun observeMonthlyArchives(): Flow<List<MonthlyReportArchive>>

  @Query("SELECT * FROM monthly_report_archives WHERE yearMonth = :yearMonth LIMIT 1")
  suspend fun getMonthlyArchive(yearMonth: String): MonthlyReportArchive?
}
