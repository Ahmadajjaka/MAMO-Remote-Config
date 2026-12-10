package com.example.ui.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.data.local.entity.AppSettings
import com.example.data.local.entity.CashTransaction
import com.example.data.local.entity.Product
import com.example.data.local.entity.User
import com.example.data.repository.AuthRepository
import com.example.data.repository.DailyChartPoint
import com.example.data.repository.FinancialReportSummary
import com.example.data.repository.LoginResult
import com.example.data.repository.StoreAccountingRepository
import com.example.data.repository.UserSession
import com.example.remoteconfig.RemoteConfigManager
import com.example.remoteconfig.RemoteConfigState
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.util.Calendar

enum class ChartPeriod(val labelAr: String, val days: Int) {
  DAILY("يومي (7 أيام)", 7),
  WEEKLY("أسبوعي (30 يوماً)", 30),
  MONTHLY("شهري (90 يوماً)", 90),
}

data class DashboardUiState(
  val todaySummary: FinancialReportSummary = FinancialReportSummary(),
  val activeProductCount: Int = 0,
  val lowStockCount: Int = 0,
  val lowStockProducts: List<Product> = emptyList(),
  val recentCashTransactions: List<CashTransaction> = emptyList(),
  val chartPeriod: ChartPeriod = ChartPeriod.DAILY,
  val chartPoints: List<DailyChartPoint> = emptyList(),
)

class MainViewModel(
  private val authRepository: AuthRepository,
  private val accountingRepository: StoreAccountingRepository,
  private val remoteConfigManager: RemoteConfigManager,
) : ViewModel() {

  val session: StateFlow<UserSession?> = authRepository.currentSession
  val activeUsers: StateFlow<List<User>> = authRepository.activeUsers
    .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())
  val appSettings: StateFlow<AppSettings?> = authRepository.appSettings
    .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), null)
  val remoteConfigState: StateFlow<RemoteConfigState> = remoteConfigManager.state
  val unreadNotifications: StateFlow<Int> = accountingRepository.unreadNotificationCount
    .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), 0)

  private val _isInitialSetupRequired = MutableStateFlow<Boolean?>(null)
  val isInitialSetupRequired: StateFlow<Boolean?> = _isInitialSetupRequired.asStateFlow()

  private val _authMessage = MutableStateFlow<String?>(null)
  val authMessage: StateFlow<String?> = _authMessage.asStateFlow()

  private val _chartPeriod = MutableStateFlow(ChartPeriod.DAILY)
  private val _todaySummary = MutableStateFlow(FinancialReportSummary())
  private val _chartPoints = MutableStateFlow<List<DailyChartPoint>>(emptyList())

  val dashboardState: StateFlow<DashboardUiState> = combine(
    _todaySummary,
    accountingRepository.activeProductCount,
    accountingRepository.lowStockCount,
    accountingRepository.lowStockProducts,
    accountingRepository.cashTransactions,
    _chartPeriod,
    _chartPoints,
  ) { values ->
    @Suppress("UNCHECKED_CAST")
    DashboardUiState(
      todaySummary = values[0] as FinancialReportSummary,
      activeProductCount = values[1] as Int,
      lowStockCount = values[2] as Int,
      lowStockProducts = (values[3] as List<Product>).take(6),
      recentCashTransactions = (values[4] as List<CashTransaction>).take(8),
      chartPeriod = values[5] as ChartPeriod,
      chartPoints = values[6] as List<DailyChartPoint>,
    )
  }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), DashboardUiState())

  init {
    viewModelScope.launch {
      _isInitialSetupRequired.value = !authRepository.hasCompletedInitialSetup()
      refreshDashboardMetrics()
    }
    // Automatically refresh dashboard whenever cash or invoices change
    viewModelScope.launch {
      accountingRepository.cashTransactions.collect { refreshDashboardMetrics() }
    }
    viewModelScope.launch {
      accountingRepository.salesInvoices.collect { refreshDashboardMetrics() }
    }
    viewModelScope.launch {
      accountingRepository.purchaseInvoices.collect { refreshDashboardMetrics() }
    }
  }

  fun clearAuthMessage() {
    _authMessage.value = null
  }

  fun completeFirstSetup(
    adminFullName: String,
    pin: String,
    exchangeRateScaled100: Long,
    openingCashSypMinor: Long,
    remoteConfigUrl: String,
  ) {
    viewModelScope.launch {
      val result = authRepository.completeInitialAdminSetup(
        adminFullName = adminFullName,
        adminPin = pin,
        exchangeRateScaled100 = exchangeRateScaled100,
        openingCashSypMinor = openingCashSypMinor,
        remoteConfigUrl = remoteConfigUrl,
      )
      result.onSuccess {
        _isInitialSetupRequired.value = false
        _authMessage.value = null
        refreshDashboardMetrics()
      }.onFailure {
        _authMessage.value = it.message ?: "تعذر حفظ بيانات المدير"
      }
    }
  }

  fun login(userId: Long, pin: String) {
    viewModelScope.launch {
      when (val res = authRepository.login(userId, pin)) {
        is LoginResult.Success -> _authMessage.value = null
        is LoginResult.InvalidPin -> _authMessage.value = "رمز PIN غير صحيح (المحاولات المتبقية: ${res.remainingAttempts})"
        is LoginResult.Locked -> _authMessage.value = "تم قفل الحساب مؤقتاً. انتظر ${res.remainingSeconds} ثانية"
        is LoginResult.Error -> _authMessage.value = res.message
      }
    }
  }

  fun logout() {
    authRepository.logout()
  }

  fun setChartPeriod(period: ChartPeriod) {
    _chartPeriod.value = period
    viewModelScope.launch {
      _chartPoints.value = accountingRepository.getChartSeries(period.days)
    }
  }

  fun refreshDashboardMetrics() {
    viewModelScope.launch {
      val cal = Calendar.getInstance().apply {
        set(Calendar.HOUR_OF_DAY, 0)
        set(Calendar.MINUTE, 0)
        set(Calendar.SECOND, 0)
        set(Calendar.MILLISECOND, 0)
      }
      val startOfDay = cal.timeInMillis
      val now = System.currentTimeMillis()
      _todaySummary.value = accountingRepository.computeFinancialReport(startOfDay, now)
      _chartPoints.value = accountingRepository.getChartSeries(_chartPeriod.value.days)
    }
  }

  fun closeAccountingDay(onResult: (Result<Unit>) -> Unit) {
    val actor = session.value ?: return
    viewModelScope.launch {
      val res = accountingRepository.closeAccountingDay(actor)
      refreshDashboardMetrics()
      onResult(res)
    }
  }

  fun updateSettings(
    exchangeRateScaled100: Long,
    darkModePreference: String,
    remoteConfigUrl: String,
    onResult: (Result<Unit>) -> Unit,
  ) {
    val actor = session.value ?: return
    viewModelScope.launch {
      val res = accountingRepository.updateSettings(actor, exchangeRateScaled100, darkModePreference, remoteConfigUrl)
      onResult(res)
    }
  }

  fun manualRemoteSync(force: Boolean = false) {
    viewModelScope.launch {
      remoteConfigManager.checkNow(forceDownload = force)
    }
  }

  fun applyLocalCachedRemoteConfig() {
    viewModelScope.launch {
      remoteConfigManager.applyLocalCachedConfig()
    }
  }

  fun rollbackRemoteConfig() {
    viewModelScope.launch {
      remoteConfigManager.rollbackPrevious()
    }
  }

  class Factory(
    private val authRepository: AuthRepository,
    private val accountingRepository: StoreAccountingRepository,
    private val remoteConfigManager: RemoteConfigManager,
  ) : ViewModelProvider.Factory {
    @Suppress("UNCHECKED_CAST")
    override fun <T : ViewModel> create(modelClass: Class<T>): T {
      return MainViewModel(authRepository, accountingRepository, remoteConfigManager) as T
    }
  }
}
