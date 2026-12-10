package com.example.ui.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.data.local.entity.Category
import com.example.data.local.entity.Customer
import com.example.data.local.entity.Notification
import com.example.data.local.entity.Product
import com.example.data.local.entity.ProductPriceHistory
import com.example.data.local.entity.PurchaseInvoice
import com.example.data.local.entity.PurchaseInvoiceItem
import com.example.data.local.entity.SalesInvoice
import com.example.data.local.entity.SalesInvoiceItem
import com.example.data.local.entity.StockMovement
import com.example.data.local.entity.Stocktake
import com.example.data.local.entity.Supplier
import com.example.data.repository.AuthRepository
import com.example.data.repository.CsvImportResult
import com.example.data.repository.InvoiceLineDraft
import com.example.data.repository.StocktakeLineInput
import com.example.data.repository.StoreAccountingRepository
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

@OptIn(ExperimentalCoroutinesApi::class)
class CatalogAndTradingViewModel(
  private val authRepository: AuthRepository,
  private val repo: StoreAccountingRepository,
) : ViewModel() {

  val categories: StateFlow<List<Category>> = repo.categories
    .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())
  val products: StateFlow<List<Product>> = repo.products
    .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())
  val lowStockProducts: StateFlow<List<Product>> = repo.lowStockProducts
    .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())
  val stocktakes: StateFlow<List<Stocktake>> = repo.stocktakes
    .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())
  val recentStockMovements: StateFlow<List<StockMovement>> = repo.recentStockMovements
    .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

  val customers: StateFlow<List<Customer>> = repo.customers
    .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())
  val suppliers: StateFlow<List<Supplier>> = repo.suppliers
    .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())
  val salesInvoices: StateFlow<List<SalesInvoice>> = repo.salesInvoices
    .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())
  val purchaseInvoices: StateFlow<List<PurchaseInvoice>> = repo.purchaseInvoices
    .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())
  val notifications: StateFlow<List<Notification>> = repo.notifications
    .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

  private val _searchQuery = MutableStateFlow("")
  val searchQuery: StateFlow<String> = _searchQuery.asStateFlow()

  val searchSuggestions: StateFlow<List<Product>> = _searchQuery
    .flatMapLatest { q ->
      if (q.isBlank()) repo.products else repo.searchProducts(q)
    }
    .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

  fun updateSearchQuery(query: String) {
    _searchQuery.value = query
  }

  fun observePriceHistory(productId: Long): Flow<List<ProductPriceHistory>> =
    repo.observePriceHistory(productId)

  fun observeStockMovements(productId: Long): Flow<List<StockMovement>> =
    repo.observeStockMovementsForProduct(productId)

  fun observeSalesForCustomer(customerId: Long) = repo.observeSalesForCustomer(customerId)
  fun observeCustomerPayments(customerId: Long) = repo.observeCustomerPayments(customerId)
  fun observePurchasesForSupplier(supplierId: Long) = repo.observePurchasesForSupplier(supplierId)
  fun observeSupplierPayments(supplierId: Long) = repo.observeSupplierPayments(supplierId)

  suspend fun findByBarcode(code: String): Product? = repo.getProductByBarcode(code)
  suspend fun getSalesInvoiceItems(invoiceId: Long): List<SalesInvoiceItem> = repo.getSalesInvoiceItems(invoiceId)
  suspend fun getPurchaseInvoiceItems(invoiceId: Long): List<PurchaseInvoiceItem> = repo.getPurchaseInvoiceItems(invoiceId)
  suspend fun exportCsv(): String = repo.exportProductsToCsv()

  fun createCategory(name: String, desc: String, onDone: (Result<Long>) -> Unit) {
    val actor = authRepository.currentSession.value ?: return
    viewModelScope.launch { onDone(repo.createCategory(actor, name, desc)) }
  }

  fun saveProduct(product: Product, reason: String = "تحديث البطاقة", onDone: (Result<Long>) -> Unit) {
    val actor = authRepository.currentSession.value ?: return
    viewModelScope.launch { onDone(repo.saveProduct(actor, product, reason)) }
  }

  fun bulkAdjustProducts(ids: Set<Long>, pctDelta: Int, catId: Long?, onDone: (Result<Int>) -> Unit) {
    val actor = authRepository.currentSession.value ?: return
    viewModelScope.launch { onDone(repo.bulkAdjustProductPrices(actor, ids, pctDelta, catId)) }
  }

  fun importCsv(csvText: String, onDone: (Result<CsvImportResult>) -> Unit) {
    val actor = authRepository.currentSession.value ?: return
    viewModelScope.launch { onDone(repo.importProductsFromCsv(actor, csvText)) }
  }

  fun performStocktake(title: String, lines: List<StocktakeLineInput>, notes: String, onDone: (Result<Long>) -> Unit) {
    val actor = authRepository.currentSession.value ?: return
    viewModelScope.launch { onDone(repo.performStocktake(actor, title, lines, notes)) }
  }

  fun createSalesInvoice(
    customerId: Long?,
    currency: String,
    exchangeRateScaled100: Long,
    lines: List<InvoiceLineDraft>,
    discountMinor: Long,
    paidMinor: Long,
    notes: String,
    onDone: (Result<Long>) -> Unit,
  ) {
    val actor = authRepository.currentSession.value ?: return
    viewModelScope.launch {
      onDone(repo.createSalesInvoice(actor, customerId, currency, exchangeRateScaled100, lines, discountMinor, paidMinor, notes))
    }
  }

  fun returnSalesInvoice(invoiceId: Long, reason: String, onDone: (Result<Long>) -> Unit) {
    val actor = authRepository.currentSession.value ?: return
    viewModelScope.launch { onDone(repo.returnSalesInvoice(actor, invoiceId, reason)) }
  }

  fun createPurchaseInvoice(
    supplierId: Long?,
    currency: String,
    exchangeRateScaled100: Long,
    lines: List<InvoiceLineDraft>,
    discountMinor: Long,
    additionalCostMinor: Long,
    paidMinor: Long,
    dueDate: Long?,
    notes: String,
    onDone: (Result<Long>) -> Unit,
  ) {
    val actor = authRepository.currentSession.value ?: return
    viewModelScope.launch {
      onDone(
        repo.createPurchaseInvoice(
          actor, supplierId, currency, exchangeRateScaled100, lines, discountMinor, additionalCostMinor, paidMinor, dueDate, notes
        )
      )
    }
  }

  fun returnPurchaseInvoice(invoiceId: Long, reason: String, onDone: (Result<Long>) -> Unit) {
    val actor = authRepository.currentSession.value ?: return
    viewModelScope.launch { onDone(repo.returnPurchaseInvoice(actor, invoiceId, reason)) }
  }

  fun saveCustomer(customer: Customer, onDone: (Result<Long>) -> Unit) {
    val actor = authRepository.currentSession.value ?: return
    viewModelScope.launch { onDone(repo.saveCustomer(actor, customer)) }
  }

  fun saveSupplier(supplier: Supplier, onDone: (Result<Long>) -> Unit) {
    val actor = authRepository.currentSession.value ?: return
    viewModelScope.launch { onDone(repo.saveSupplier(actor, supplier)) }
  }

  fun recordCustomerPayment(customerId: Long, currency: String, rate: Long, amountMinor: Long, notes: String, onDone: (Result<Long>) -> Unit) {
    val actor = authRepository.currentSession.value ?: return
    viewModelScope.launch { onDone(repo.recordCustomerDebtPayment(actor, customerId, currency, rate, amountMinor, notes)) }
  }

  fun recordSupplierPayment(supplierId: Long, currency: String, rate: Long, amountMinor: Long, notes: String, onDone: (Result<Long>) -> Unit) {
    val actor = authRepository.currentSession.value ?: return
    viewModelScope.launch { onDone(repo.recordSupplierDebtPayment(actor, supplierId, currency, rate, amountMinor, notes)) }
  }

  fun markNotificationRead(id: Long) {
    viewModelScope.launch { repo.markNotificationRead(id) }
  }

  fun markAllNotificationsRead() {
    viewModelScope.launch { repo.markAllNotificationsRead() }
  }

  fun rescanNotifications() {
    viewModelScope.launch { repo.runLocalNotificationScan() }
  }

  class Factory(
    private val authRepository: AuthRepository,
    private val repo: StoreAccountingRepository,
  ) : ViewModelProvider.Factory {
    @Suppress("UNCHECKED_CAST")
    override fun <T : ViewModel> create(modelClass: Class<T>): T {
      return CatalogAndTradingViewModel(authRepository, repo) as T
    }
  }
}
