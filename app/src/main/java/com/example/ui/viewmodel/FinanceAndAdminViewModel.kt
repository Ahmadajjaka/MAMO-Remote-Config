package com.example.ui.viewmodel

import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.backup.EncryptedBackupManager
import com.example.data.local.entity.AuditLog
import com.example.data.local.entity.CashTransaction
import com.example.data.local.entity.Expense
import com.example.data.local.entity.MonthlyReportArchive
import com.example.data.local.entity.OwnerWithdrawal
import com.example.data.local.entity.User
import com.example.data.local.entity.UserPermission
import com.example.data.repository.AuthRepository
import com.example.data.repository.FinancialReportSummary
import com.example.data.repository.StoreAccountingRepository
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

enum class ReportPeriod(val labelAr: String) {
  DAILY("يومي"),
  WEEKLY("أسبوعي"),
  MONTHLY("شهري"),
  YEARLY("سنوي"),
}

data class ReportScreenState(
  val period: ReportPeriod = ReportPeriod.MONTHLY,
  val currentSummary: FinancialReportSummary = FinancialReportSummary(),
  val currentMonthSummary: FinancialReportSummary = FinancialReportSummary(),
  val previousMonthSummary: FinancialReportSummary = FinancialReportSummary(),
)

class FinanceAndAdminViewModel(
  private val authRepository: AuthRepository,
  private val repo: StoreAccountingRepository,
  private val backupManager: EncryptedBackupManager,
) : ViewModel() {

  val expenses: StateFlow<List<Expense>> = repo.expenses
    .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())
  val ownerWithdrawals: StateFlow<List<OwnerWithdrawal>> = repo.ownerWithdrawals
    .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())
  val cashTransactions: StateFlow<List<CashTransaction>> = repo.cashTransactions
    .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())
  val cashBalance: StateFlow<Long> = repo.cashBalance
    .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), 0L)
  val monthlyArchives: StateFlow<List<MonthlyReportArchive>> = repo.monthlyArchives
    .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())
  val auditLogs: StateFlow<List<AuditLog>> = repo.auditLogs
    .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

  val allUsers: StateFlow<List<User>> = authRepository.allUsers
    .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())
  val allPermissions: StateFlow<List<UserPermission>> = authRepository.allPermissions
    .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

  private val _reportState = MutableStateFlow(ReportScreenState())
  val reportState: StateFlow<ReportScreenState> = _reportState.asStateFlow()

  init {
    refreshReports(ReportPeriod.MONTHLY)
  }

  fun refreshReports(period: ReportPeriod = _reportState.value.period) {
    viewModelScope.launch {
      val now = System.currentTimeMillis()
      val (from, to) = rangeForPeriod(period, now)
      val periodSummary = repo.computeFinancialReport(from, to)

      val curMonthCal = Calendar.getInstance().apply {
        set(Calendar.DAY_OF_MONTH, 1); set(Calendar.HOUR_OF_DAY, 0); set(Calendar.MINUTE, 0); set(Calendar.SECOND, 0); set(Calendar.MILLISECOND, 0)
      }
      val curMonthSummary = repo.computeFinancialReport(curMonthCal.timeInMillis, now)

      val prevMonthEnd = (curMonthCal.clone() as Calendar).apply { add(Calendar.MILLISECOND, -1) }
      val prevMonthStart = (curMonthCal.clone() as Calendar).apply { add(Calendar.MONTH, -1) }
      val prevMonthSummary = repo.computeFinancialReport(prevMonthStart.timeInMillis, prevMonthEnd.timeInMillis)

      _reportState.value = ReportScreenState(
        period = period,
        currentSummary = periodSummary,
        currentMonthSummary = curMonthSummary,
        previousMonthSummary = prevMonthSummary,
      )
    }
  }

  fun archiveCurrentMonth(onDone: (Result<Long>) -> Unit) {
    val actor = authRepository.currentSession.value ?: return
    viewModelScope.launch {
      val cal = Calendar.getInstance()
      val ym = SimpleDateFormat("yyyy-MM", Locale.US).format(Date(cal.timeInMillis))
      cal.set(Calendar.DAY_OF_MONTH, 1); cal.set(Calendar.HOUR_OF_DAY, 0); cal.set(Calendar.MINUTE, 0); cal.set(Calendar.SECOND, 0); cal.set(Calendar.MILLISECOND, 0)
      val res = repo.archiveMonthlyReport(actor, ym, cal.timeInMillis, System.currentTimeMillis())
      onDone(res)
    }
  }

  fun recordExpense(
    category: String,
    title: String,
    currency: String,
    rateScaled100: Long,
    amountMinor: Long,
    notes: String,
    onDone: (Result<Long>) -> Unit,
  ) {
    val actor = authRepository.currentSession.value ?: return
    viewModelScope.launch {
      onDone(repo.recordExpense(actor, category, title, currency, rateScaled100, amountMinor, notes))
    }
  }

  fun recordWithdrawal(
    ownerName: String,
    currency: String,
    rateScaled100: Long,
    amountMinor: Long,
    reason: String,
    onDone: (Result<Long>) -> Unit,
  ) {
    val actor = authRepository.currentSession.value ?: return
    viewModelScope.launch {
      onDone(repo.recordOwnerWithdrawal(actor, ownerName, currency, rateScaled100, amountMinor, reason))
    }
  }

  fun recordCashAdjustment(
    direction: String,
    currency: String,
    rateScaled100: Long,
    amountMinor: Long,
    reason: String,
    onDone: (Result<Long>) -> Unit,
  ) {
    val actor = authRepository.currentSession.value ?: return
    viewModelScope.launch {
      onDone(repo.recordCashAdjustment(actor, direction, currency, rateScaled100, amountMinor, reason))
    }
  }

  fun createWorker(
    username: String,
    fullName: String,
    pin: String,
    permissions: UserPermission,
    onDone: (Result<Long>) -> Unit,
  ) {
    val actor = authRepository.currentSession.value ?: return
    viewModelScope.launch {
      onDone(authRepository.createWorker(actor, username, fullName, pin, permissions))
    }
  }

  fun updateWorkerPermissions(
    targetUserId: Long,
    permissions: UserPermission,
    isActive: Boolean,
    onDone: (Result<Unit>) -> Unit,
  ) {
    val actor = authRepository.currentSession.value ?: return
    viewModelScope.launch {
      onDone(authRepository.updateWorkerPermissions(actor, targetUserId, permissions, isActive))
    }
  }

  fun changeUserPin(targetUserId: Long, newPin: String, onDone: (Result<Unit>) -> Unit) {
    val actor = authRepository.currentSession.value ?: return
    viewModelScope.launch {
      onDone(authRepository.changePin(actor, targetUserId, newPin))
    }
  }

  fun exportBackup(uri: Uri, passphrase: String?, onDone: (Result<Long>) -> Unit) {
    viewModelScope.launch {
      onDone(backupManager.exportBackupToUri(uri, passphrase))
    }
  }

  fun restoreBackup(uri: Uri, passphrase: String?, onDone: (Result<Unit>) -> Unit) {
    viewModelScope.launch {
      onDone(backupManager.restoreBackupFromUri(uri, passphrase))
    }
  }

  private fun rangeForPeriod(period: ReportPeriod, now: Long): Pair<Long, Long> {
    val cal = Calendar.getInstance().apply {
      timeInMillis = now
      set(Calendar.HOUR_OF_DAY, 0)
      set(Calendar.MINUTE, 0)
      set(Calendar.SECOND, 0)
      set(Calendar.MILLISECOND, 0)
    }
    when (period) {
      ReportPeriod.DAILY -> Unit
      ReportPeriod.WEEKLY -> cal.add(Calendar.DAY_OF_YEAR, -6)
      ReportPeriod.MONTHLY -> cal.set(Calendar.DAY_OF_MONTH, 1)
      ReportPeriod.YEARLY -> cal.set(Calendar.DAY_OF_YEAR, 1)
    }
    return cal.timeInMillis to now
  }

  class Factory(
    private val authRepository: AuthRepository,
    private val repo: StoreAccountingRepository,
    private val backupManager: EncryptedBackupManager,
  ) : ViewModelProvider.Factory {
    @Suppress("UNCHECKED_CAST")
    override fun <T : ViewModel> create(modelClass: Class<T>): T {
      return FinanceAndAdminViewModel(authRepository, repo, backupManager) as T
    }
  }
}
