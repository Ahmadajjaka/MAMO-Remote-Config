package com.example.data.repository

import androidx.room.withTransaction
import com.example.data.local.MamoDatabase
import com.example.data.local.entity.AppSettings
import com.example.data.local.entity.AuditLog
import com.example.data.local.entity.CashTransaction
import com.example.data.local.entity.Category
import com.example.data.local.entity.Customer
import com.example.data.local.entity.DebtPayment
import com.example.data.local.entity.Expense
import com.example.data.local.entity.MonthlyReportArchive
import com.example.data.local.entity.Notification
import com.example.data.local.entity.OwnerWithdrawal
import com.example.data.local.entity.Product
import com.example.data.local.entity.ProductPriceHistory
import com.example.data.local.entity.PurchaseInvoice
import com.example.data.local.entity.PurchaseInvoiceItem
import com.example.data.local.entity.SalesInvoice
import com.example.data.local.entity.SalesInvoiceItem
import com.example.data.local.entity.StockMovement
import com.example.data.local.entity.Stocktake
import com.example.data.local.entity.Supplier
import com.example.domain.accounting.MoneyMath
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import java.math.BigDecimal
import java.math.RoundingMode
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

class StoreAccountingRepository(private val db: MamoDatabase) {
  private val catalogDao = db.catalogDao()
  private val invoiceDao = db.invoiceDao()
  private val financeDao = db.financeDao()
  private val systemDao = db.systemDao()

  // Reactive streams
  val categories: Flow<List<Category>> = catalogDao.observeCategories()
  val products: Flow<List<Product>> = catalogDao.observeActiveProducts()
  val lowStockProducts: Flow<List<Product>> = catalogDao.observeLowStockProducts()
  val activeProductCount: Flow<Int> = catalogDao.observeActiveProductCount()
  val lowStockCount: Flow<Int> = catalogDao.observeLowStockCount()
  val recentStockMovements: Flow<List<StockMovement>> = catalogDao.observeRecentStockMovements()
  val stocktakes: Flow<List<Stocktake>> = catalogDao.observeStocktakes()

  val customers: Flow<List<Customer>> = invoiceDao.observeCustomers()
  val suppliers: Flow<List<Supplier>> = invoiceDao.observeSuppliers()
  val totalCustomerReceivables: Flow<Long> = invoiceDao.observeTotalCustomerReceivables()
  val totalSupplierPayables: Flow<Long> = invoiceDao.observeTotalSupplierPayables()

  val salesInvoices: Flow<List<SalesInvoice>> = invoiceDao.observeSalesInvoices()
  val purchaseInvoices: Flow<List<PurchaseInvoice>> = invoiceDao.observePurchaseInvoices()

  val expenses: Flow<List<Expense>> = financeDao.observeExpenses()
  val ownerWithdrawals: Flow<List<OwnerWithdrawal>> = financeDao.observeOwnerWithdrawals()
  val cashTransactions: Flow<List<CashTransaction>> = financeDao.observeCashTransactions()
  val cashBalance: Flow<Long> = financeDao.observeLatestCashBalance().map { it ?: 0L }
  val monthlyArchives: Flow<List<MonthlyReportArchive>> = financeDao.observeMonthlyArchives()

  val notifications: Flow<List<Notification>> = systemDao.observeNotifications()
  val unreadNotificationCount: Flow<Int> = systemDao.observeUnreadNotificationCount()
  val auditLogs: Flow<List<AuditLog>> = systemDao.observeAuditLogs()
  val appSettings: Flow<AppSettings?> = systemDao.observeAppSettings()

  fun searchProducts(query: String): Flow<List<Product>> = catalogDao.searchProducts(query.trim())
  fun observePriceHistory(productId: Long): Flow<List<ProductPriceHistory>> = catalogDao.observePriceHistory(productId)
  fun observeStockMovementsForProduct(productId: Long): Flow<List<StockMovement>> = catalogDao.observeStockMovementsForProduct(productId)
  fun observeSalesForCustomer(customerId: Long): Flow<List<SalesInvoice>> = invoiceDao.observeSalesForCustomer(customerId)
  fun observeCustomerPayments(customerId: Long): Flow<List<DebtPayment>> = financeDao.observeCustomerPayments(customerId)
  fun observePurchasesForSupplier(supplierId: Long): Flow<List<PurchaseInvoice>> = invoiceDao.observePurchasesForSupplier(supplierId)
  fun observeSupplierPayments(supplierId: Long): Flow<List<DebtPayment>> = financeDao.observeSupplierPayments(supplierId)
  suspend fun getSalesInvoiceItems(invoiceId: Long): List<SalesInvoiceItem> = invoiceDao.getSalesInvoiceItems(invoiceId)
  suspend fun getPurchaseInvoiceItems(invoiceId: Long): List<PurchaseInvoiceItem> = invoiceDao.getPurchaseInvoiceItems(invoiceId)
  suspend fun getProductByBarcode(barcode: String): Product? = catalogDao.getProductByBarcode(barcode.trim())

  // Categories
  suspend fun createCategory(actor: UserSession, name: String, description: String): Result<Long> = runCatching {
    require(actor.permissions.canManageProducts) { "ليست لديك صلاحية إدارة التصنيفات" }
    require(name.isNotBlank()) { "اسم الفئة مطلوب" }
    db.withTransaction {
      val id = catalogDao.insertCategory(Category(name = name.trim(), description = description.trim(), isDefault = false, sortOrder = 50))
      systemDao.insertAuditLog(AuditLog(userId = actor.user.id, userName = actor.user.fullName, action = "CREATE_CATEGORY", entityType = "Category", entityId = id, summary = "إضافة فئة جديدة: ${name.trim()}"))
      id
    }
  }

  // Products
  suspend fun saveProduct(actor: UserSession, product: Product, priceChangeReason: String = "تحديث المنتج"): Result<Long> = runCatching {
    require(actor.permissions.canManageProducts) { "ليست لديك صلاحية إدارة المنتجات" }
    require(product.name.isNotBlank()) { "اسم المنتج مطلوب" }
    require(product.sku.isNotBlank()) { "الرمز الداخلي SKU مطلوب" }
    val normalizedBarcode = product.barcode?.trim()?.takeIf { it.isNotEmpty() }

    db.withTransaction {
      val now = System.currentTimeMillis()
      if (product.id == 0L) {
        val initialWac = if (product.weightedAvgCostSypMinor > 0L) product.weightedAvgCostSypMinor else product.buyPriceMinor
        val toInsert = product.copy(
          name = product.name.trim(),
          sku = product.sku.trim(),
          barcode = normalizedBarcode,
          weightedAvgCostSypMinor = initialWac,
          createdAt = now,
          updatedAt = now,
        )
        val newId = catalogDao.insertProduct(toInsert)
        if (toInsert.quantityMilli > 0L) {
          catalogDao.insertStockMovement(
            StockMovement(
              productId = newId,
              movementType = "INITIAL",
              referenceType = "Product",
              referenceId = newId,
              quantityDeltaMilli = toInsert.quantityMilli,
              quantityBeforeMilli = 0L,
              quantityAfterMilli = toInsert.quantityMilli,
              unitCostSypMinor = initialWac,
              userId = actor.user.id,
              notes = "رصيد افتتاحي للمنتج",
            )
          )
        }
        systemDao.insertAuditLog(AuditLog(userId = actor.user.id, userName = actor.user.fullName, action = "CREATE_PRODUCT", entityType = "Product", entityId = newId, summary = "إضافة منتج: ${toInsert.name} (${toInsert.sku})"))
        evaluateProductStockAlert(toInsert.copy(id = newId))
        newId
      } else {
        val existing = catalogDao.getProductById(product.id) ?: error("المنتج غير موجود")
        val pricesChanged = existing.buyPriceMinor != product.buyPriceMinor || existing.sellPriceMinor != product.sellPriceMinor
        if (pricesChanged) {
          require(actor.permissions.canManagePrices) { "ليست لديك صلاحية تعديل الأسعار" }
          catalogDao.insertPriceHistory(
            ProductPriceHistory(
              productId = existing.id,
              oldBuyPriceMinor = existing.buyPriceMinor,
              newBuyPriceMinor = product.buyPriceMinor,
              oldSellPriceMinor = existing.sellPriceMinor,
              newSellPriceMinor = product.sellPriceMinor,
              changedByUserId = actor.user.id,
              reason = priceChangeReason,
              changedAt = now,
            )
          )
        }
        val updated = existing.copy(
          name = product.name.trim(),
          sku = product.sku.trim(),
          barcode = normalizedBarcode,
          categoryId = product.categoryId,
          unit = product.unit.trim().ifEmpty { "قطعة" },
          buyPriceMinor = product.buyPriceMinor,
          sellPriceMinor = product.sellPriceMinor,
          alertThresholdMilli = product.alertThresholdMilli,
          notes = product.notes.trim(),
          updatedAt = now,
        )
        catalogDao.updateProduct(updated)
        systemDao.insertAuditLog(
          AuditLog(
            userId = actor.user.id,
            userName = actor.user.fullName,
            action = "UPDATE_PRODUCT",
            entityType = "Product",
            entityId = updated.id,
            summary = "تعديل بيانات المنتج: ${updated.name}",
            oldValueJson = """{"buy":${existing.buyPriceMinor},"sell":${existing.sellPriceMinor}}""",
            newValueJson = """{"buy":${updated.buyPriceMinor},"sell":${updated.sellPriceMinor}}""",
          )
        )
        evaluateProductStockAlert(updated)
        updated.id
      }
    }
  }

  suspend fun bulkAdjustProductPrices(
    actor: UserSession,
    productIds: Set<Long>,
    percentageDelta: Int, // e.g., +10 or -5
    newCategoryId: Long?,
  ): Result<Int> = runCatching {
    require(actor.permissions.canManageProducts && actor.permissions.canManagePrices) { "ليست لديك صلاحية التعديل المتعدد للأسعار" }
    require(productIds.isNotEmpty()) { "اختر منتجاً واحداً على الأقل" }
    db.withTransaction {
      var updatedCount = 0
      val now = System.currentTimeMillis()
      for (id in productIds) {
        val existing = catalogDao.getProductById(id) ?: continue
        val newSell = if (percentageDelta != 0) {
          BigDecimal(existing.sellPriceMinor)
            .multiply(BigDecimal(100 + percentageDelta))
            .divide(BigDecimal(100), 0, RoundingMode.HALF_UP)
            .longValueExact()
            .coerceAtLeast(0L)
        } else existing.sellPriceMinor

        if (newSell != existing.sellPriceMinor) {
          catalogDao.insertPriceHistory(
            ProductPriceHistory(
              productId = existing.id,
              oldBuyPriceMinor = existing.buyPriceMinor,
              newBuyPriceMinor = existing.buyPriceMinor,
              oldSellPriceMinor = existing.sellPriceMinor,
              newSellPriceMinor = newSell,
              changedByUserId = actor.user.id,
              reason = "تعديل جماعي للأسعار ($percentageDelta%)",
              changedAt = now,
            )
          )
        }
        catalogDao.updateProduct(
          existing.copy(
            sellPriceMinor = newSell,
            categoryId = newCategoryId ?: existing.categoryId,
            updatedAt = now,
          )
        )
        updatedCount++
      }
      systemDao.insertAuditLog(AuditLog(userId = actor.user.id, userName = actor.user.fullName, action = "BULK_PRODUCT_EDIT", entityType = "Product", summary = "تعديل متعدد لعدد $updatedCount منتج (نسبة $percentageDelta%)"))
      updatedCount
    }
  }

  // Atomic Sales Invoice Transaction
  suspend fun createSalesInvoice(
    actor: UserSession,
    customerId: Long?,
    currency: String,
    exchangeRateScaled100: Long,
    lines: List<InvoiceLineDraft>,
    invoiceDiscountMinor: Long,
    paidMinor: Long,
    notes: String,
  ): Result<Long> = runCatching {
    require(actor.permissions.canCreateSale) { "ليست لديك صلاحية إنشاء فواتير المبيعات" }
    require(lines.isNotEmpty()) { "أضف منتجاً واحداً على الأقل للفاتورة" }
    require(exchangeRateScaled100 > 0L) { "سعر الصرف غير صالح" }

    db.withTransaction {
      val now = System.currentTimeMillis()
      var subtotalMinor = 0L
      var totalCogsSypMinor = 0L
      val preparedItems = mutableListOf<SalesInvoiceItem>()

      for (line in lines) {
        val product = catalogDao.getProductById(line.productId) ?: error("المنتج غير موجود")
        require(line.quantityMilli > 0L) { "الكمية يجب أن تكون أكبر من صفر للمنتج ${product.name}" }
        require(product.quantityMilli >= line.quantityMilli) {
          "الكمية المتوفرة غير كافية للمنتج ${product.name} (المتوفر: ${MoneyMath.formatQuantity(product.quantityMilli)})"
        }
        val rawLineTotal = MoneyMath.calculateLineSubtotalMinor(line.quantityMilli, line.unitPriceMinor)
        val lineTotal = (rawLineTotal - line.lineDiscountMinor).coerceAtLeast(0L)
        subtotalMinor += lineTotal

        val lineCogsSyp = MoneyMath.calculateCogsSypMinor(line.quantityMilli, product.weightedAvgCostSypMinor)
        totalCogsSypMinor += lineCogsSyp

        val newQty = product.quantityMilli - line.quantityMilli
        catalogDao.updateProduct(product.copy(quantityMilli = newQty, updatedAt = now))
        preparedItems += SalesInvoiceItem(
          invoiceId = 0L,
          productId = product.id,
          productNameSnapshot = product.name,
          skuSnapshot = product.sku,
          unitSnapshot = product.unit,
          quantityMilli = line.quantityMilli,
          unitPriceMinor = line.unitPriceMinor,
          lineDiscountMinor = line.lineDiscountMinor,
          lineTotalMinor = lineTotal,
          unitCostSypMinor = product.weightedAvgCostSypMinor,
          lineCostSypMinor = lineCogsSyp,
        )
      }

      val totalMinor = (subtotalMinor - invoiceDiscountMinor).coerceAtLeast(0L)
      val clampedPaid = paidMinor.coerceIn(0L, totalMinor)
      val remainingMinor = totalMinor - clampedPaid
      if (remainingMinor > 0L && customerId == null) {
        error("يجب اختيار عميل عند وجود مبلغ متبقي آجل")
      }

      val baseTotalSyp = MoneyMath.toBaseSypMinor(totalMinor, currency, exchangeRateScaled100)
      val basePaidSyp = MoneyMath.toBaseSypMinor(clampedPaid, currency, exchangeRateScaled100)
      val baseRemainingSyp = baseTotalSyp - basePaidSyp
      val paymentType = when {
        remainingMinor == 0L -> "CASH"
        clampedPaid == 0L -> "CREDIT"
        else -> "PARTIAL"
      }

      val invoiceNumber = generateInvoiceNumber("INV-S")
      val invoice = SalesInvoice(
        invoiceNumber = invoiceNumber,
        customerId = customerId,
        userId = actor.user.id,
        currency = currency,
        exchangeRateScaled100 = exchangeRateScaled100,
        subtotalMinor = subtotalMinor,
        discountMinor = invoiceDiscountMinor,
        totalMinor = totalMinor,
        paidMinor = clampedPaid,
        remainingMinor = remainingMinor,
        baseTotalSypMinor = baseTotalSyp,
        basePaidSypMinor = basePaidSyp,
        baseCogsSypMinor = totalCogsSypMinor,
        paymentType = paymentType,
        status = "COMPLETED",
        isReturn = false,
        notes = notes.trim(),
        createdAt = now,
        updatedAt = now,
      )

      val invoiceId = invoiceDao.insertSalesInvoice(invoice)
      invoiceDao.insertSalesInvoiceItems(preparedItems.map { it.copy(invoiceId = invoiceId) })

      for (item in preparedItems) {
        val updatedProd = catalogDao.getProductById(item.productId)!!
        val beforeQty = updatedProd.quantityMilli + item.quantityMilli
        catalogDao.insertStockMovement(
          StockMovement(
            productId = item.productId,
            movementType = "SALE",
            referenceType = "SalesInvoice",
            referenceId = invoiceId,
            quantityDeltaMilli = -item.quantityMilli,
            quantityBeforeMilli = beforeQty,
            quantityAfterMilli = updatedProd.quantityMilli,
            unitCostSypMinor = item.unitCostSypMinor,
            userId = actor.user.id,
            notes = "بيع فاتورة $invoiceNumber",
            createdAt = now,
          )
        )
        evaluateProductStockAlert(updatedProd)
      }

      if (customerId != null && baseRemainingSyp > 0L) {
        val customer = invoiceDao.getCustomerById(customerId) ?: error("العميل غير موجود")
        invoiceDao.updateCustomer(customer.copy(balanceSypMinor = customer.balanceSypMinor + baseRemainingSyp))
      }

      if (basePaidSyp > 0L) {
        appendCashTransaction(
          direction = "IN",
          type = "SALE_RECEIPT",
          referenceType = "SalesInvoice",
          referenceId = invoiceId,
          currency = currency,
          exchangeRateScaled100 = exchangeRateScaled100,
          amountMinor = clampedPaid,
          baseAmountSypMinor = basePaidSyp,
          userId = actor.user.id,
          description = "مقبوض فاتورة مبيع $invoiceNumber",
          createdAt = now,
        )
      }

      systemDao.insertAuditLog(
        AuditLog(
          userId = actor.user.id,
          userName = actor.user.fullName,
          action = "CREATE_SALES_INVOICE",
          entityType = "SalesInvoice",
          entityId = invoiceId,
          summary = "إنشاء فاتورة مبيع $invoiceNumber بقيمة ${MoneyMath.formatMoney(totalMinor, currency)}",
        )
      )
      invoiceId
    }
  }

  // Sales Return or Cancellation (Atomic)
  suspend fun returnSalesInvoice(actor: UserSession, originalInvoiceId: Long, reason: String): Result<Long> = runCatching {
    require(actor.permissions.canEditCancelSale) { "ليست لديك صلاحية إلغاء أو إرجاع الفواتير" }
    db.withTransaction {
      val orig = invoiceDao.getSalesInvoiceById(originalInvoiceId) ?: error("الفاتورة غير موجودة")
      require(orig.status == "COMPLETED" && !orig.isReturn) { "هذه الفاتورة ملغاة أو مرتجعة مسبقاً" }
      val items = invoiceDao.getSalesInvoiceItems(originalInvoiceId)
      val now = System.currentTimeMillis()
      val returnNumber = generateInvoiceNumber("RET-S")

      for (item in items) {
        val product = catalogDao.getProductById(item.productId) ?: error("المنتج غير موجود")
        val beforeQty = product.quantityMilli
        val afterQty = beforeQty + item.quantityMilli
        catalogDao.updateProduct(product.copy(quantityMilli = afterQty, updatedAt = now))
        catalogDao.insertStockMovement(
          StockMovement(
            productId = item.productId,
            movementType = "SALE_RETURN",
            referenceType = "SalesInvoice",
            referenceId = originalInvoiceId,
            quantityDeltaMilli = item.quantityMilli,
            quantityBeforeMilli = beforeQty,
            quantityAfterMilli = afterQty,
            unitCostSypMinor = item.unitCostSypMinor,
            userId = actor.user.id,
            notes = "مرتجع مبيعات للفاتورة ${orig.invoiceNumber}: $reason",
            createdAt = now,
          )
        )
      }

      invoiceDao.updateSalesInvoice(orig.copy(status = "RETURNED", updatedAt = now))
      val returnInvoice = orig.copy(
        id = 0L,
        invoiceNumber = returnNumber,
        status = "COMPLETED",
        isReturn = true,
        originalInvoiceId = orig.id,
        notes = "مرتجع عن ${orig.invoiceNumber} — $reason",
        createdAt = now,
        updatedAt = now,
      )
      val returnId = invoiceDao.insertSalesInvoice(returnInvoice)
      invoiceDao.insertSalesInvoiceItems(items.map { it.copy(id = 0L, invoiceId = returnId) })

      val baseRemainingSyp = orig.baseTotalSypMinor - orig.basePaidSypMinor
      if (orig.customerId != null && baseRemainingSyp > 0L) {
        val customer = invoiceDao.getCustomerById(orig.customerId)
        if (customer != null) {
          invoiceDao.updateCustomer(customer.copy(balanceSypMinor = customer.balanceSypMinor - baseRemainingSyp))
        }
      }
      if (orig.basePaidSypMinor > 0L) {
        appendCashTransaction(
          direction = "OUT",
          type = "SALE_RETURN_REFUND",
          referenceType = "SalesInvoice",
          referenceId = returnId,
          currency = orig.currency,
          exchangeRateScaled100 = orig.exchangeRateScaled100,
          amountMinor = orig.paidMinor,
          baseAmountSypMinor = orig.basePaidSypMinor,
          userId = actor.user.id,
          description = "رد نقدي لمرتجع مبيعات ${orig.invoiceNumber}",
          createdAt = now,
        )
      }

      systemDao.insertAuditLog(
        AuditLog(
          userId = actor.user.id,
          userName = actor.user.fullName,
          action = "RETURN_SALES_INVOICE",
          entityType = "SalesInvoice",
          entityId = orig.id,
          summary = "تسجيل مرتجع للفاتورة ${orig.invoiceNumber}: $reason",
        )
      )
      returnId
    }
  }

  // Atomic Purchase Invoice with Moving Weighted Average Cost
  suspend fun createPurchaseInvoice(
    actor: UserSession,
    supplierId: Long?,
    currency: String,
    exchangeRateScaled100: Long,
    lines: List<InvoiceLineDraft>,
    invoiceDiscountMinor: Long,
    additionalCostMinor: Long,
    paidMinor: Long,
    dueDate: Long?,
    notes: String,
  ): Result<Long> = runCatching {
    require(actor.permissions.canCreatePurchase) { "ليست لديك صلاحية تسجيل فواتير المشتريات" }
    require(lines.isNotEmpty()) { "أضف منتجاً واحداً على الأقل لفاتورة الشراء" }
    require(exchangeRateScaled100 > 0L) { "سعر الصرف غير صالح" }

    db.withTransaction {
      val now = System.currentTimeMillis()
      val lineSubtotals = lines.map { line ->
        val raw = MoneyMath.calculateLineSubtotalMinor(line.quantityMilli, line.unitPriceMinor)
        (raw - line.lineDiscountMinor).coerceAtLeast(0L)
      }
      val subtotalMinor = lineSubtotals.sum()
      val netMerchandiseMinor = (subtotalMinor - invoiceDiscountMinor).coerceAtLeast(0L)
      val totalMinor = netMerchandiseMinor + additionalCostMinor.coerceAtLeast(0L)
      val clampedPaid = paidMinor.coerceIn(0L, totalMinor)
      val remainingMinor = totalMinor - clampedPaid

      if (remainingMinor > 0L && supplierId == null) {
        error("يجب اختيار مورد عند وجود مبلغ آجل متبقٍ")
      }

      val baseTotalSyp = MoneyMath.toBaseSypMinor(totalMinor, currency, exchangeRateScaled100)
      val basePaidSyp = MoneyMath.toBaseSypMinor(clampedPaid, currency, exchangeRateScaled100)
      val baseRemainingSyp = baseTotalSyp - basePaidSyp

      val invoiceNumber = generateInvoiceNumber("INV-P")
      val purchaseInvoice = PurchaseInvoice(
        invoiceNumber = invoiceNumber,
        supplierId = supplierId,
        userId = actor.user.id,
        currency = currency,
        exchangeRateScaled100 = exchangeRateScaled100,
        subtotalMinor = subtotalMinor,
        discountMinor = invoiceDiscountMinor,
        additionalCostMinor = additionalCostMinor,
        totalMinor = totalMinor,
        paidMinor = clampedPaid,
        remainingMinor = remainingMinor,
        baseTotalSypMinor = baseTotalSyp,
        basePaidSypMinor = basePaidSyp,
        dueDate = dueDate,
        status = "COMPLETED",
        isReturn = false,
        notes = notes.trim(),
        createdAt = now,
        updatedAt = now,
      )
      val invoiceId = invoiceDao.insertPurchaseInvoice(purchaseInvoice)

      val itemsToInsert = mutableListOf<PurchaseInvoiceItem>()
      lines.forEachIndexed { index, line ->
        val product = catalogDao.getProductById(line.productId) ?: error("المنتج غير موجود")
        require(line.quantityMilli > 0L) { "الكمية يجب أن تكون أكبر من صفر" }

        val lineSubtotal = lineSubtotals[index]
        // Allocate invoice discount and additional costs proportionally across lines
        val allocatedNetMinor = if (subtotalMinor > 0L) {
          BigDecimal(lineSubtotal)
            .multiply(BigDecimal(totalMinor))
            .divide(BigDecimal(subtotalMinor), 0, RoundingMode.HALF_UP)
            .longValueExact()
        } else lineSubtotal
        val allocatedNetSypMinor = MoneyMath.toBaseSypMinor(allocatedNetMinor, currency, exchangeRateScaled100)
        val effectiveUnitCostSypMinor = BigDecimal(allocatedNetSypMinor)
          .multiply(BigDecimal(1000))
          .divide(BigDecimal(line.quantityMilli), 0, RoundingMode.HALF_UP)
          .longValueExact()

        val newWacSyp = MoneyMath.calculateMovingWeightedAverageCost(
          currentQtyMilli = product.quantityMilli,
          currentWacSypMinor = product.weightedAvgCostSypMinor,
          purchasedQtyMilli = line.quantityMilli,
          purchaseNetTotalSypMinor = allocatedNetSypMinor,
        )

        val beforeQty = product.quantityMilli
        val afterQty = beforeQty + line.quantityMilli
        val newBuyPriceSyp = MoneyMath.toBaseSypMinor(line.unitPriceMinor, currency, exchangeRateScaled100)

        if (product.buyPriceMinor != newBuyPriceSyp) {
          catalogDao.insertPriceHistory(
            ProductPriceHistory(
              productId = product.id,
              oldBuyPriceMinor = product.buyPriceMinor,
              newBuyPriceMinor = newBuyPriceSyp,
              oldSellPriceMinor = product.sellPriceMinor,
              newSellPriceMinor = product.sellPriceMinor,
              changedByUserId = actor.user.id,
              reason = "تحديث تكلفة الشراء عبر فاتورة $invoiceNumber",
              changedAt = now,
            )
          )
        }

        catalogDao.updateProduct(
          product.copy(
            buyPriceMinor = newBuyPriceSyp,
            weightedAvgCostSypMinor = newWacSyp,
            quantityMilli = afterQty,
            updatedAt = now,
          )
        )

        catalogDao.insertStockMovement(
          StockMovement(
            productId = product.id,
            movementType = "PURCHASE",
            referenceType = "PurchaseInvoice",
            referenceId = invoiceId,
            quantityDeltaMilli = line.quantityMilli,
            quantityBeforeMilli = beforeQty,
            quantityAfterMilli = afterQty,
            unitCostSypMinor = effectiveUnitCostSypMinor,
            userId = actor.user.id,
            notes = "شراء فاتورة $invoiceNumber",
            createdAt = now,
          )
        )

        itemsToInsert += PurchaseInvoiceItem(
          invoiceId = invoiceId,
          productId = product.id,
          productNameSnapshot = product.name,
          skuSnapshot = product.sku,
          quantityMilli = line.quantityMilli,
          unitPriceMinor = line.unitPriceMinor,
          lineDiscountMinor = line.lineDiscountMinor,
          lineTotalMinor = lineSubtotal,
          effectiveUnitCostSypMinor = effectiveUnitCostSypMinor,
        )
      }

      invoiceDao.insertPurchaseInvoiceItems(itemsToInsert)

      if (supplierId != null && baseRemainingSyp > 0L) {
        val supplier = invoiceDao.getSupplierById(supplierId) ?: error("المورد غير موجود")
        invoiceDao.updateSupplier(supplier.copy(balanceSypMinor = supplier.balanceSypMinor + baseRemainingSyp))
      }

      if (basePaidSyp > 0L) {
        appendCashTransaction(
          direction = "OUT",
          type = "PURCHASE_PAYMENT",
          referenceType = "PurchaseInvoice",
          referenceId = invoiceId,
          currency = currency,
          exchangeRateScaled100 = exchangeRateScaled100,
          amountMinor = clampedPaid,
          baseAmountSypMinor = basePaidSyp,
          userId = actor.user.id,
          description = "دفعة نقدية لفاتورة شراء $invoiceNumber",
          createdAt = now,
        )
      }

      systemDao.insertAuditLog(
        AuditLog(
          userId = actor.user.id,
          userName = actor.user.fullName,
          action = "CREATE_PURCHASE_INVOICE",
          entityType = "PurchaseInvoice",
          entityId = invoiceId,
          summary = "تسجيل فاتورة شراء $invoiceNumber بقيمة ${MoneyMath.formatMoney(totalMinor, currency)}",
        )
      )
      invoiceId
    }
  }

  // Purchase Return (Atomic)
  suspend fun returnPurchaseInvoice(actor: UserSession, originalInvoiceId: Long, reason: String): Result<Long> = runCatching {
    require(actor.permissions.canCreatePurchase && actor.permissions.canEditCancelSale) { "ليست لديك صلاحية إرجاع المشتريات" }
    db.withTransaction {
      val orig = invoiceDao.getPurchaseInvoiceById(originalInvoiceId) ?: error("فاتورة الشراء غير موجودة")
      require(orig.status == "COMPLETED" && !orig.isReturn) { "هذه الفاتورة مرتجعة أو ملغاة مسبقاً" }
      val items = invoiceDao.getPurchaseInvoiceItems(originalInvoiceId)
      val now = System.currentTimeMillis()
      val returnNumber = generateInvoiceNumber("RET-P")

      for (item in items) {
        val product = catalogDao.getProductById(item.productId) ?: error("المنتج غير موجود")
        require(product.quantityMilli >= item.quantityMilli) {
          "الكمية الحالية في المخزون غير كافية لإرجاع المنتج ${product.name}"
        }
        val returnedNetSyp = MoneyMath.calculateCogsSypMinor(item.quantityMilli, item.effectiveUnitCostSypMinor)
        val reversedWac = MoneyMath.reverseWeightedAverageCostOnPurchaseReturn(
          currentQtyMilli = product.quantityMilli,
          currentWacSypMinor = product.weightedAvgCostSypMinor,
          returnedQtyMilli = item.quantityMilli,
          returnedNetTotalSypMinor = returnedNetSyp,
        )
        val afterQty = product.quantityMilli - item.quantityMilli
        catalogDao.updateProduct(
          product.copy(
            quantityMilli = afterQty,
            weightedAvgCostSypMinor = reversedWac,
            updatedAt = now,
          )
        )
        catalogDao.insertStockMovement(
          StockMovement(
            productId = product.id,
            movementType = "PURCHASE_RETURN",
            referenceType = "PurchaseInvoice",
            referenceId = orig.id,
            quantityDeltaMilli = -item.quantityMilli,
            quantityBeforeMilli = product.quantityMilli,
            quantityAfterMilli = afterQty,
            unitCostSypMinor = item.effectiveUnitCostSypMinor,
            userId = actor.user.id,
            notes = "مرتجع شراء عن ${orig.invoiceNumber}: $reason",
            createdAt = now,
          )
        )
      }

      invoiceDao.updatePurchaseInvoice(orig.copy(status = "RETURNED", updatedAt = now))
      val returnInvoice = orig.copy(
        id = 0L,
        invoiceNumber = returnNumber,
        status = "COMPLETED",
        isReturn = true,
        originalInvoiceId = orig.id,
        notes = "مرتجع عن ${orig.invoiceNumber} — $reason",
        createdAt = now,
        updatedAt = now,
      )
      val returnId = invoiceDao.insertPurchaseInvoice(returnInvoice)
      invoiceDao.insertPurchaseInvoiceItems(items.map { it.copy(id = 0L, invoiceId = returnId) })

      val baseRemainingSyp = orig.baseTotalSypMinor - orig.basePaidSypMinor
      if (orig.supplierId != null && baseRemainingSyp > 0L) {
        val supplier = invoiceDao.getSupplierById(orig.supplierId)
        if (supplier != null) {
          invoiceDao.updateSupplier(supplier.copy(balanceSypMinor = supplier.balanceSypMinor - baseRemainingSyp))
        }
      }
      if (orig.basePaidSypMinor > 0L) {
        appendCashTransaction(
          direction = "IN",
          type = "PURCHASE_RETURN_REFUND",
          referenceType = "PurchaseInvoice",
          referenceId = returnId,
          currency = orig.currency,
          exchangeRateScaled100 = orig.exchangeRateScaled100,
          amountMinor = orig.paidMinor,
          baseAmountSypMinor = orig.basePaidSypMinor,
          userId = actor.user.id,
          description = "استرداد نقدي لمرتجع شراء ${orig.invoiceNumber}",
          createdAt = now,
        )
      }

      systemDao.insertAuditLog(
        AuditLog(
          userId = actor.user.id,
          userName = actor.user.fullName,
          action = "RETURN_PURCHASE_INVOICE",
          entityType = "PurchaseInvoice",
          entityId = orig.id,
          summary = "تسجيل مرتجع شراء ${orig.invoiceNumber}: $reason",
        )
      )
      returnId
    }
  }

  // Customers & Suppliers
  suspend fun saveCustomer(actor: UserSession, customer: Customer): Result<Long> = runCatching {
    require(customer.name.isNotBlank()) { "اسم العميل مطلوب" }
    db.withTransaction {
      if (customer.id == 0L) {
        val id = invoiceDao.insertCustomer(customer.copy(name = customer.name.trim()))
        systemDao.insertAuditLog(AuditLog(userId = actor.user.id, userName = actor.user.fullName, action = "CREATE_CUSTOMER", entityType = "Customer", entityId = id, summary = "إضافة عميل: ${customer.name.trim()}"))
        id
      } else {
        val existing = invoiceDao.getCustomerById(customer.id) ?: error("العميل غير موجود")
        invoiceDao.updateCustomer(existing.copy(name = customer.name.trim(), phone = customer.phone.trim(), address = customer.address.trim(), notes = customer.notes.trim()))
        existing.id
      }
    }
  }

  suspend fun saveSupplier(actor: UserSession, supplier: Supplier): Result<Long> = runCatching {
    require(supplier.name.isNotBlank()) { "اسم المورد مطلوب" }
    db.withTransaction {
      if (supplier.id == 0L) {
        val id = invoiceDao.insertSupplier(supplier.copy(name = supplier.name.trim()))
        systemDao.insertAuditLog(AuditLog(userId = actor.user.id, userName = actor.user.fullName, action = "CREATE_SUPPLIER", entityType = "Supplier", entityId = id, summary = "إضافة مورد: ${supplier.name.trim()}"))
        id
      } else {
        val existing = invoiceDao.getSupplierById(supplier.id) ?: error("المورد غير موجود")
        invoiceDao.updateSupplier(existing.copy(name = supplier.name.trim(), phone = supplier.phone.trim(), address = supplier.address.trim(), notes = supplier.notes.trim()))
        existing.id
      }
    }
  }

  suspend fun recordCustomerDebtPayment(
    actor: UserSession,
    customerId: Long,
    currency: String,
    exchangeRateScaled100: Long,
    amountMinor: Long,
    notes: String,
  ): Result<Long> = runCatching {
    require(amountMinor > 0L) { "مبلغ الدفعة يجب أن يكون أكبر من صفر" }
    db.withTransaction {
      val customer = invoiceDao.getCustomerById(customerId) ?: error("العميل غير موجود")
      val baseSyp = MoneyMath.toBaseSypMinor(amountMinor, currency, exchangeRateScaled100)
      val now = System.currentTimeMillis()
      val paymentId = financeDao.insertDebtPayment(
        DebtPayment(
          partyType = "CUSTOMER",
          customerId = customerId,
          currency = currency,
          exchangeRateScaled100 = exchangeRateScaled100,
          amountMinor = amountMinor,
          baseAmountSypMinor = baseSyp,
          userId = actor.user.id,
          notes = notes.trim(),
          paidAt = now,
        )
      )
      invoiceDao.updateCustomer(customer.copy(balanceSypMinor = customer.balanceSypMinor - baseSyp))
      appendCashTransaction(
        direction = "IN",
        type = "CUSTOMER_PAYMENT",
        referenceType = "DebtPayment",
        referenceId = paymentId,
        currency = currency,
        exchangeRateScaled100 = exchangeRateScaled100,
        amountMinor = amountMinor,
        baseAmountSypMinor = baseSyp,
        userId = actor.user.id,
        description = "تحصيل دفعة دين من العميل ${customer.name}",
        createdAt = now,
      )
      systemDao.insertAuditLog(AuditLog(userId = actor.user.id, userName = actor.user.fullName, action = "CUSTOMER_PAYMENT", entityType = "DebtPayment", entityId = paymentId, summary = "قبض ${MoneyMath.formatMoney(amountMinor, currency)} من العميل ${customer.name}"))
      paymentId
    }
  }

  suspend fun recordSupplierDebtPayment(
    actor: UserSession,
    supplierId: Long,
    currency: String,
    exchangeRateScaled100: Long,
    amountMinor: Long,
    notes: String,
  ): Result<Long> = runCatching {
    require(amountMinor > 0L) { "مبلغ الدفعة يجب أن يكون أكبر من صفر" }
    db.withTransaction {
      val supplier = invoiceDao.getSupplierById(supplierId) ?: error("المورد غير موجود")
      val baseSyp = MoneyMath.toBaseSypMinor(amountMinor, currency, exchangeRateScaled100)
      val now = System.currentTimeMillis()
      val paymentId = financeDao.insertDebtPayment(
        DebtPayment(
          partyType = "SUPPLIER",
          supplierId = supplierId,
          currency = currency,
          exchangeRateScaled100 = exchangeRateScaled100,
          amountMinor = amountMinor,
          baseAmountSypMinor = baseSyp,
          userId = actor.user.id,
          notes = notes.trim(),
          paidAt = now,
        )
      )
      invoiceDao.updateSupplier(supplier.copy(balanceSypMinor = supplier.balanceSypMinor - baseSyp))
      appendCashTransaction(
        direction = "OUT",
        type = "SUPPLIER_PAYMENT",
        referenceType = "DebtPayment",
        referenceId = paymentId,
        currency = currency,
        exchangeRateScaled100 = exchangeRateScaled100,
        amountMinor = amountMinor,
        baseAmountSypMinor = baseSyp,
        userId = actor.user.id,
        description = "سداد دفعة للمورد ${supplier.name}",
        createdAt = now,
      )
      systemDao.insertAuditLog(AuditLog(userId = actor.user.id, userName = actor.user.fullName, action = "SUPPLIER_PAYMENT", entityType = "DebtPayment", entityId = paymentId, summary = "دفع ${MoneyMath.formatMoney(amountMinor, currency)} للمورد ${supplier.name}"))
      paymentId
    }
  }

  // Expenses & Owner Withdrawals (strictly separated)
  suspend fun recordExpense(
    actor: UserSession,
    category: String,
    title: String,
    currency: String,
    exchangeRateScaled100: Long,
    amountMinor: Long,
    notes: String,
    expenseDate: Long = System.currentTimeMillis(),
  ): Result<Long> = runCatching {
    require(actor.permissions.canManageExpenses) { "ليست لديك صلاحية تسجيل المصروفات" }
    require(title.isNotBlank() && amountMinor > 0L) { "عنوان المصروف والمبلغ مطلوبان" }
    db.withTransaction {
      val baseSyp = MoneyMath.toBaseSypMinor(amountMinor, currency, exchangeRateScaled100)
      val now = System.currentTimeMillis()
      val id = financeDao.insertExpense(
        Expense(
          category = category,
          title = title.trim(),
          currency = currency,
          exchangeRateScaled100 = exchangeRateScaled100,
          amountMinor = amountMinor,
          baseAmountSypMinor = baseSyp,
          userId = actor.user.id,
          notes = notes.trim(),
          expenseDate = expenseDate,
          createdAt = now,
        )
      )
      appendCashTransaction(
        direction = "OUT",
        type = "EXPENSE",
        referenceType = "Expense",
        referenceId = id,
        currency = currency,
        exchangeRateScaled100 = exchangeRateScaled100,
        amountMinor = amountMinor,
        baseAmountSypMinor = baseSyp,
        userId = actor.user.id,
        description = "مصروف تشغيلي: ${title.trim()}",
        createdAt = now,
      )
      systemDao.insertAuditLog(AuditLog(userId = actor.user.id, userName = actor.user.fullName, action = "CREATE_EXPENSE", entityType = "Expense", entityId = id, summary = "تسجيل مصروف ${title.trim()} بقيمة ${MoneyMath.formatMoney(amountMinor, currency)}"))
      id
    }
  }

  suspend fun recordOwnerWithdrawal(
    actor: UserSession,
    ownerName: String,
    currency: String,
    exchangeRateScaled100: Long,
    amountMinor: Long,
    reason: String,
    withdrawalDate: Long = System.currentTimeMillis(),
  ): Result<Long> = runCatching {
    require(actor.permissions.canManageWithdrawals) { "ليست لديك صلاحية تسجيل سحوبات المالك" }
    require(amountMinor > 0L && reason.isNotBlank()) { "المبلغ وسبب السحب مطلوبان" }
    db.withTransaction {
      val baseSyp = MoneyMath.toBaseSypMinor(amountMinor, currency, exchangeRateScaled100)
      val now = System.currentTimeMillis()
      val id = financeDao.insertOwnerWithdrawal(
        OwnerWithdrawal(
          ownerName = ownerName.trim(),
          currency = currency,
          exchangeRateScaled100 = exchangeRateScaled100,
          amountMinor = amountMinor,
          baseAmountSypMinor = baseSyp,
          reason = reason.trim(),
          userId = actor.user.id,
          withdrawalDate = withdrawalDate,
          createdAt = now,
        )
      )
      appendCashTransaction(
        direction = "OUT",
        type = "OWNER_WITHDRAWAL",
        referenceType = "OwnerWithdrawal",
        referenceId = id,
        currency = currency,
        exchangeRateScaled100 = exchangeRateScaled100,
        amountMinor = amountMinor,
        baseAmountSypMinor = baseSyp,
        userId = actor.user.id,
        description = "سحب شخصي للمالك (${ownerName.trim()}): ${reason.trim()}",
        createdAt = now,
      )
      systemDao.insertAuditLog(AuditLog(userId = actor.user.id, userName = actor.user.fullName, action = "OWNER_WITHDRAWAL", entityType = "OwnerWithdrawal", entityId = id, summary = "سحب مالك ${MoneyMath.formatMoney(amountMinor, currency)}: ${reason.trim()}"))
      id
    }
  }

  // Documented Cash Adjustment (never raw balance edits)
  suspend fun recordCashAdjustment(
    actor: UserSession,
    direction: String, // IN or OUT
    currency: String,
    exchangeRateScaled100: Long,
    amountMinor: Long,
    reason: String,
  ): Result<Long> = runCatching {
    require(actor.permissions.canAdjustCash) { "ليست لديك صلاحية تسوية الصندوق" }
    require(amountMinor > 0L && reason.isNotBlank()) { "المبلغ وسبب التسوية مطلوبان" }
    db.withTransaction {
      val baseSyp = MoneyMath.toBaseSypMinor(amountMinor, currency, exchangeRateScaled100)
      val now = System.currentTimeMillis()
      val txId = appendCashTransaction(
        direction = direction,
        type = "ADJUSTMENT",
        referenceType = "ManualAdjustment",
        referenceId = null,
        currency = currency,
        exchangeRateScaled100 = exchangeRateScaled100,
        amountMinor = amountMinor,
        baseAmountSypMinor = baseSyp,
        userId = actor.user.id,
        description = "تسوية صندوق موثقة: ${reason.trim()}",
        createdAt = now,
      )
      systemDao.insertAuditLog(AuditLog(userId = actor.user.id, userName = actor.user.fullName, action = "CASH_ADJUSTMENT", entityType = "CashTransaction", entityId = txId, summary = "تسوية صندوق ($direction) بقيمة ${MoneyMath.formatMoney(amountMinor, currency)}: ${reason.trim()}"))
      txId
    }
  }

  // Stocktake
  suspend fun performStocktake(
    actor: UserSession,
    title: String,
    lines: List<StocktakeLineInput>,
    notes: String,
  ): Result<Long> = runCatching {
    require(actor.permissions.canManageProducts) { "ليست لديك صلاحية الجرد" }
    require(title.isNotBlank() && lines.isNotEmpty()) { "عنوان الجرد وعناصره مطلوبة" }
    db.withTransaction {
      val now = System.currentTimeMillis()
      var totalVarianceSyp = 0L
      var adjustedItems = 0
      for (line in lines) {
        val product = catalogDao.getProductById(line.productId) ?: continue
        val delta = line.countedQtyMilli - product.quantityMilli
        if (delta != 0L) {
          val varianceSyp = MoneyMath.calculateCogsSypMinor(kotlin.math.abs(delta), product.weightedAvgCostSypMinor) *
            if (delta >= 0L) 1L else -1L
          totalVarianceSyp += varianceSyp
          catalogDao.updateProduct(product.copy(quantityMilli = line.countedQtyMilli, updatedAt = now))
          catalogDao.insertStockMovement(
            StockMovement(
              productId = product.id,
              movementType = "STOCKTAKE_ADJUSTMENT",
              referenceType = "Stocktake",
              referenceId = null,
              quantityDeltaMilli = delta,
              quantityBeforeMilli = product.quantityMilli,
              quantityAfterMilli = line.countedQtyMilli,
              unitCostSypMinor = product.weightedAvgCostSypMinor,
              userId = actor.user.id,
              notes = "جرد: ${title.trim()}",
              createdAt = now,
            )
          )
          evaluateProductStockAlert(product.copy(quantityMilli = line.countedQtyMilli))
          adjustedItems++
        }
      }
      val stocktakeId = catalogDao.insertStocktake(
        Stocktake(
          title = title.trim(),
          userId = actor.user.id,
          notes = notes.trim(),
          totalVarianceSypMinor = totalVarianceSyp,
          itemCount = adjustedItems,
          createdAt = now,
        )
      )
      systemDao.insertAuditLog(AuditLog(userId = actor.user.id, userName = actor.user.fullName, action = "STOCKTAKE", entityType = "Stocktake", entityId = stocktakeId, summary = "تنفيذ جرد '${title.trim()}' ($adjustedItems صنف معدل)"))
      stocktakeId
    }
  }

  // Accounting Report Calculations (strictly separating accounting profit vs cash flow vs owner withdrawals)
  suspend fun computeFinancialReport(fromTime: Long, toTime: Long): FinancialReportSummary {
    val sales = invoiceDao.getCompletedSalesInRange(fromTime, toTime)
    val purchases = invoiceDao.getCompletedPurchasesInRange(fromTime, toTime)
    val expensesList = financeDao.getExpensesInRange(fromTime, toTime)
    val withdrawalsList = financeDao.getWithdrawalsInRange(fromTime, toTime)
    val cashTxs = financeDao.getCashTransactionsInRange(fromTime, toTime)
    val productsList = catalogDao.getAllProductsOnce().filter { it.isActive }
    val customersList = invoiceDao.getCustomersWithDebtOnce()
    val latestCash = financeDao.getLatestCashTransaction()?.balanceAfterSypMinor ?: 0L

    var totalSalesSyp = 0L
    var salesReturnsSyp = 0L
    var totalCogsSyp = 0L
    var salesCount = 0

    for (inv in sales) {
      if (inv.isReturn) {
        salesReturnsSyp += inv.baseTotalSypMinor
        totalCogsSyp -= inv.baseCogsSypMinor
      } else {
        totalSalesSyp += inv.baseTotalSypMinor
        totalCogsSyp += inv.baseCogsSypMinor
        salesCount++
      }
    }

    var totalPurchasesSyp = 0L
    var purchaseReturnsSyp = 0L
    var purchaseCount = 0
    for (pInv in purchases) {
      if (pInv.isReturn) {
        purchaseReturnsSyp += pInv.baseTotalSypMinor
      } else {
        totalPurchasesSyp += pInv.baseTotalSypMinor
        purchaseCount++
      }
    }

    val netSalesSyp = totalSalesSyp - salesReturnsSyp
    val netPurchasesSyp = totalPurchasesSyp - purchaseReturnsSyp
    val grossProfitSyp = netSalesSyp - totalCogsSyp
    val operatingExpensesSyp = expensesList.sumOf { it.baseAmountSypMinor }
    // Net Profit = Gross Profit - Operating Expenses (Owner withdrawals NEVER deducted here!)
    val netProfitSyp = grossProfitSyp - operatingExpensesSyp
    val ownerWithdrawalsSyp = withdrawalsList.sumOf { it.baseAmountSypMinor }

    val cashInSyp = cashTxs.filter { it.direction == "IN" }.sumOf { it.baseAmountSypMinor }
    val cashOutSyp = cashTxs.filter { it.direction == "OUT" }.sumOf { it.baseAmountSypMinor }

    val inventoryValueSyp = productsList.sumOf {
      MoneyMath.calculateCogsSypMinor(it.quantityMilli.coerceAtLeast(0L), it.weightedAvgCostSypMinor)
    }
    val customerReceivablesSyp = customersList.sumOf { it.balanceSypMinor }
    val supplierPayablesSyp = db.openHelper.readableDatabase.query(
      "SELECT COALESCE(SUM(CASE WHEN balanceSypMinor > 0 THEN balanceSypMinor ELSE 0 END), 0) FROM suppliers WHERE isActive = 1"
    ).use { cursor -> if (cursor.moveToFirst()) cursor.getLong(0) else 0L }

    return FinancialReportSummary(
      totalSalesSypMinor = totalSalesSyp,
      salesReturnsSypMinor = salesReturnsSyp,
      netSalesSypMinor = netSalesSyp,
      totalPurchasesSypMinor = totalPurchasesSyp,
      purchaseReturnsSypMinor = purchaseReturnsSyp,
      netPurchasesSypMinor = netPurchasesSyp,
      totalCogsSypMinor = totalCogsSyp,
      grossProfitSypMinor = grossProfitSyp,
      operatingExpensesSypMinor = operatingExpensesSyp,
      netProfitSypMinor = netProfitSyp,
      ownerWithdrawalsSypMinor = ownerWithdrawalsSyp,
      cashInSypMinor = cashInSyp,
      cashOutSypMinor = cashOutSyp,
      netCashFlowSypMinor = cashInSyp - cashOutSyp,
      closingCashSypMinor = latestCash,
      inventoryValuationSypMinor = inventoryValueSyp,
      customerReceivablesSypMinor = customerReceivablesSyp,
      supplierPayablesSypMinor = supplierPayablesSyp,
      salesInvoiceCount = salesCount,
      purchaseInvoiceCount = purchaseCount,
    )
  }

  suspend fun getChartSeries(daysBack: Int): List<DailyChartPoint> {
    val cal = Calendar.getInstance()
    cal.set(Calendar.HOUR_OF_DAY, 0)
    cal.set(Calendar.MINUTE, 0)
    cal.set(Calendar.SECOND, 0)
    cal.set(Calendar.MILLISECOND, 0)
    val sdf = SimpleDateFormat("MM/dd", Locale.US)
    val points = mutableListOf<DailyChartPoint>()
    for (offset in (daysBack - 1) downTo 0) {
      val dayStart = cal.clone() as Calendar
      dayStart.add(Calendar.DAY_OF_YEAR, -offset)
      val dayEnd = dayStart.clone() as Calendar
      dayEnd.add(Calendar.DAY_OF_YEAR, 1)
      dayEnd.add(Calendar.MILLISECOND, -1)
      val summary = computeFinancialReport(dayStart.timeInMillis, dayEnd.timeInMillis)
      points += DailyChartPoint(
        label = sdf.format(Date(dayStart.timeInMillis)),
        salesSypMinor = summary.netSalesSypMinor,
        purchasesSypMinor = summary.netPurchasesSypMinor,
        profitSypMinor = summary.netProfitSypMinor,
      )
    }
    return points
  }

  suspend fun archiveMonthlyReport(actor: UserSession, yearMonth: String, fromTime: Long, toTime: Long): Result<Long> = runCatching {
    require(actor.permissions.canViewReports) { "ليست لديك صلاحية أرشفة التقارير" }
    val summary = computeFinancialReport(fromTime, toTime)
    db.withTransaction {
      val archive = MonthlyReportArchive(
        yearMonth = yearMonth,
        totalSalesSypMinor = summary.netSalesSypMinor,
        totalPurchasesSypMinor = summary.netPurchasesSypMinor,
        totalCogsSypMinor = summary.totalCogsSypMinor,
        grossProfitSypMinor = summary.grossProfitSypMinor,
        operatingExpensesSypMinor = summary.operatingExpensesSypMinor,
        netProfitSypMinor = summary.netProfitSypMinor,
        ownerWithdrawalsSypMinor = summary.ownerWithdrawalsSypMinor,
        cashInSypMinor = summary.cashInSypMinor,
        cashOutSypMinor = summary.cashOutSypMinor,
        closingCashSypMinor = summary.closingCashSypMinor,
        inventoryValuationSypMinor = summary.inventoryValuationSypMinor,
        customerReceivablesSypMinor = summary.customerReceivablesSypMinor,
        supplierPayablesSypMinor = summary.supplierPayablesSypMinor,
        archivedByUserId = actor.user.id,
      )
      val id = financeDao.insertOrUpdateMonthlyArchive(archive)
      systemDao.insertAuditLog(AuditLog(userId = actor.user.id, userName = actor.user.fullName, action = "ARCHIVE_MONTHLY_REPORT", entityType = "MonthlyReportArchive", entityId = id, summary = "أرشفة التقرير المالي لشهر $yearMonth"))
      id
    }
  }

  // CSV Export & Import
  suspend fun exportProductsToCsv(): String {
    val cats = catalogDao.getCategoriesOnce().associateBy { it.id }
    val productsList = catalogDao.getAllProductsOnce().filter { it.isActive }
    val sb = StringBuilder("\uFEFF")
    sb.appendLine("sku,name,barcode,category,unit,buy_price,sell_price,quantity,alert_threshold,notes")
    for (p in productsList) {
      val catName = cats[p.categoryId]?.name ?: "خردوات صغيرة"
      sb.appendLine(
        listOf(
          escapeCsv(p.sku),
          escapeCsv(p.name),
          escapeCsv(p.barcode ?: ""),
          escapeCsv(catName),
          escapeCsv(p.unit),
          MoneyMath.formatPlainAmount(p.buyPriceMinor),
          MoneyMath.formatPlainAmount(p.sellPriceMinor),
          MoneyMath.formatQuantity(p.quantityMilli),
          MoneyMath.formatQuantity(p.alertThresholdMilli),
          escapeCsv(p.notes),
        ).joinToString(",")
      )
    }
    return sb.toString()
  }

  suspend fun importProductsFromCsv(actor: UserSession, csvText: String): Result<CsvImportResult> = runCatching {
    require(actor.permissions.canManageProducts) { "ليست لديك صلاحية استيراد المنتجات" }
    val lines = csvText.removePrefix("\uFEFF").lines().filter { it.isNotBlank() }
    if (lines.isEmpty()) return@runCatching CsvImportResult(0, 0, 0)

    db.withTransaction {
      val startIndex = if (lines.first().lowercase().contains("sku")) 1 else 0
      var imported = 0
      var updated = 0
      var skipped = 0
      val now = System.currentTimeMillis()
      val defaultCat = catalogDao.getCategoriesOnce().firstOrNull()
        ?: Category(id = 1L, name = "خردوات صغيرة", isDefault = true).also { catalogDao.insertCategory(it) }

      for (i in startIndex until lines.size) {
        val cols = parseCsvLine(lines[i])
        if (cols.size < 2) {
          skipped++
          continue
        }
        val sku = cols.getOrNull(0)?.trim().orEmpty()
        val name = cols.getOrNull(1)?.trim().orEmpty()
        if (sku.isEmpty() || name.isEmpty()) {
          skipped++
          continue
        }
        val barcode = cols.getOrNull(2)?.trim()?.takeIf { it.isNotEmpty() }
        val categoryName = cols.getOrNull(3)?.trim().orEmpty()
        val unit = cols.getOrNull(4)?.trim()?.takeIf { it.isNotEmpty() } ?: "قطعة"
        val buyMinor = MoneyMath.parseAmountToMinor(cols.getOrNull(5) ?: "0") ?: 0L
        val sellMinor = MoneyMath.parseAmountToMinor(cols.getOrNull(6) ?: "0") ?: 0L
        val qtyMilli = MoneyMath.parseNonNegativeQuantityToMilli(cols.getOrNull(7) ?: "0") ?: 0L
        val alertMilli = MoneyMath.parseNonNegativeQuantityToMilli(cols.getOrNull(8) ?: "5") ?: 5_000L
        val notes = cols.getOrNull(9)?.trim().orEmpty()

        val catId = if (categoryName.isNotEmpty()) {
          catalogDao.getCategoryByName(categoryName)?.id
            ?: catalogDao.insertCategory(Category(name = categoryName, sortOrder = 50))
        } else defaultCat.id

        val existing = catalogDao.getProductBySku(sku)
        if (existing == null) {
          val id = catalogDao.insertProduct(
            Product(
              name = name,
              sku = sku,
              barcode = barcode,
              categoryId = catId,
              unit = unit,
              buyPriceMinor = buyMinor,
              sellPriceMinor = sellMinor,
              weightedAvgCostSypMinor = buyMinor,
              quantityMilli = qtyMilli,
              alertThresholdMilli = alertMilli,
              notes = notes,
              createdAt = now,
              updatedAt = now,
            )
          )
          if (qtyMilli > 0L) {
            catalogDao.insertStockMovement(
              StockMovement(
                productId = id,
                movementType = "INITIAL",
                referenceType = "CSV_IMPORT",
                referenceId = id,
                quantityDeltaMilli = qtyMilli,
                quantityBeforeMilli = 0L,
                quantityAfterMilli = qtyMilli,
                unitCostSypMinor = buyMinor,
                userId = actor.user.id,
                notes = "استيراد CSV",
                createdAt = now,
              )
            )
          }
          imported++
        } else {
          catalogDao.updateProduct(
            existing.copy(
              name = name,
              barcode = barcode,
              categoryId = catId,
              unit = unit,
              buyPriceMinor = buyMinor,
              sellPriceMinor = sellMinor,
              alertThresholdMilli = alertMilli,
              notes = notes,
              isActive = true,
              updatedAt = now,
            )
          )
          updated++
        }
      }
      systemDao.insertAuditLog(AuditLog(userId = actor.user.id, userName = actor.user.fullName, action = "CSV_IMPORT", entityType = "Product", summary = "استيراد CSV: جديد $imported، محدث $updated، متخطى $skipped"))
      CsvImportResult(imported, updated, skipped)
    }
  }

  // Settings & Accounting Day Close + Local Notifications
  suspend fun updateSettings(actor: UserSession, newExchangeRateScaled100: Long, darkModePreference: String, remoteConfigUrl: String): Result<Unit> = runCatching {
    require(actor.isAdmin) { "إعدادات الإدارة مخصصة للمدير فقط" }
    require(newExchangeRateScaled100 > 0L) { "سعر الصرف غير صالح" }
    db.withTransaction {
      val current = systemDao.getAppSettingsOnce() ?: AppSettings()
      systemDao.upsertAppSettings(
        current.copy(
          exchangeRateScaled100 = newExchangeRateScaled100,
          darkModePreference = darkModePreference,
          remoteConfigUrl = remoteConfigUrl.trim(),
        )
      )
      systemDao.insertAuditLog(AuditLog(userId = actor.user.id, userName = actor.user.fullName, action = "UPDATE_SETTINGS", entityType = "AppSettings", summary = "تحديث الإعدادات العامة وسعر الصرف"))
    }
  }

  suspend fun closeAccountingDay(actor: UserSession): Result<Unit> = runCatching {
    db.withTransaction {
      val now = System.currentTimeMillis()
      val cal = Calendar.getInstance().apply {
        set(Calendar.HOUR_OF_DAY, 0); set(Calendar.MINUTE, 0); set(Calendar.SECOND, 0); set(Calendar.MILLISECOND, 0)
      }
      val summary = computeFinancialReport(cal.timeInMillis, now)
      val settings = systemDao.getAppSettingsOnce() ?: AppSettings()
      systemDao.upsertAppSettings(settings.copy(lastAccountingDayClosedAt = now))
      systemDao.insertNotification(
        Notification(
          type = "DAY_CLOSE",
          title = "إغلاق اليوم المحاسبي",
          message = "مبيعات اليوم: ${MoneyMath.formatMoney(summary.netSalesSypMinor)} | صافي الربح: ${MoneyMath.formatMoney(summary.netProfitSypMinor)} | الصندوق: ${MoneyMath.formatMoney(summary.closingCashSypMinor)}",
          severity = "INFO",
          createdAt = now,
        )
      )
      systemDao.insertAuditLog(AuditLog(userId = actor.user.id, userName = actor.user.fullName, action = "CLOSE_ACCOUNTING_DAY", entityType = "AppSettings", summary = "إغلاق اليوم المحاسبي"))
    }
  }

  suspend fun runLocalNotificationScan() {
    val now = System.currentTimeMillis()
    val twentyFourHoursAgo = now - 24 * 60 * 60 * 1000L

    for (p in catalogDao.getLowStockProductsOnce()) {
      val isNearDepletion = p.quantityMilli <= 0L || (p.alertThresholdMilli > 0L && p.quantityMilli * 4 <= p.alertThresholdMilli)
      val type = if (isNearDepletion) "NEAR_DEPLETION" else "LOW_STOCK"
      if (systemDao.countRecentUnreadAlert(type, p.id, twentyFourHoursAgo) == 0) {
        systemDao.insertNotification(
          Notification(
            type = type,
            title = if (p.quantityMilli <= 0L) "نفاد منتج بالكامل" else if (isNearDepletion) "اقتراب نفاد منتج" else "تنبيه انخفاض المخزون",
            message = "${p.name} (${p.sku}): المتوفر ${MoneyMath.formatQuantity(p.quantityMilli)} ${p.unit}",
            referenceType = "Product",
            referenceId = p.id,
            severity = if (isNearDepletion) "CRITICAL" else "WARNING",
            createdAt = now,
          )
        )
      }
    }

    for (c in invoiceDao.getCustomersWithDebtOnce()) {
      if (systemDao.countRecentUnreadAlert("DUE_DEBT", c.id, twentyFourHoursAgo) == 0) {
        systemDao.insertNotification(
          Notification(
            type = "DUE_DEBT",
            title = "ذمم عميل مستحقة",
            message = "العميل ${c.name} عليه رصيد مستحق بقيمة ${MoneyMath.formatMoney(c.balanceSypMinor)}",
            referenceType = "Customer",
            referenceId = c.id,
            severity = "INFO",
            createdAt = now,
          )
        )
      }
    }

    for (inv in invoiceDao.getOverdueSupplierInvoices(now)) {
      if (systemDao.countRecentUnreadAlert("OVERDUE_PAYMENT", inv.id, twentyFourHoursAgo) == 0) {
        systemDao.insertNotification(
          Notification(
            type = "OVERDUE_PAYMENT",
            title = "تأخر دفعة مورد",
            message = "فاتورة الشراء ${inv.invoiceNumber} متجاوزة لتاريخ الاستحقاق بمبلغ متبقٍ ${MoneyMath.formatMoney(inv.remainingMinor, inv.currency)}",
            referenceType = "PurchaseInvoice",
            referenceId = inv.id,
            severity = "CRITICAL",
            createdAt = now,
          )
        )
      }
    }
  }

  suspend fun markNotificationRead(id: Long) = systemDao.markNotificationRead(id)
  suspend fun markAllNotificationsRead() = systemDao.markAllNotificationsRead()

  private suspend fun evaluateProductStockAlert(product: Product) {
    if (product.quantityMilli > product.alertThresholdMilli) return
    val now = System.currentTimeMillis()
    val isNearDepletion = product.quantityMilli <= 0L || (product.alertThresholdMilli > 0L && product.quantityMilli * 4 <= product.alertThresholdMilli)
    val type = if (isNearDepletion) "NEAR_DEPLETION" else "LOW_STOCK"
    if (systemDao.countRecentUnreadAlert(type, product.id, now - 6 * 60 * 60 * 1000L) == 0) {
      systemDao.insertNotification(
        Notification(
          type = type,
          title = if (product.quantityMilli <= 0L) "نفاد المخزون: ${product.name}" else "انخفاض المخزون: ${product.name}",
          message = "الكمية الحالية: ${MoneyMath.formatQuantity(product.quantityMilli)} ${product.unit} (حد التنبيه: ${MoneyMath.formatQuantity(product.alertThresholdMilli)})",
          referenceType = "Product",
          referenceId = product.id,
          severity = if (isNearDepletion) "CRITICAL" else "WARNING",
          createdAt = now,
        )
      )
    }
  }

  private suspend fun appendCashTransaction(
    direction: String,
    type: String,
    referenceType: String,
    referenceId: Long?,
    currency: String,
    exchangeRateScaled100: Long,
    amountMinor: Long,
    baseAmountSypMinor: Long,
    userId: Long,
    description: String,
    createdAt: Long,
  ): Long {
    val currentBalance = financeDao.getLatestCashTransaction()?.balanceAfterSypMinor ?: 0L
    val nextBalance = if (direction == "IN") currentBalance + baseAmountSypMinor else currentBalance - baseAmountSypMinor
    return financeDao.insertCashTransaction(
      CashTransaction(
        direction = direction,
        type = type,
        referenceType = referenceType,
        referenceId = referenceId,
        currency = currency,
        exchangeRateScaled100 = exchangeRateScaled100,
        amountMinor = amountMinor,
        baseAmountSypMinor = baseAmountSypMinor,
        balanceAfterSypMinor = nextBalance,
        userId = userId,
        description = description,
        createdAt = createdAt,
      )
    )
  }

  private fun generateInvoiceNumber(prefix: String): String {
    val sdf = SimpleDateFormat("yyMMdd-HHmmss", Locale.US)
    val suffix = (System.nanoTime() % 900 + 100)
    return "$prefix-${sdf.format(Date())}-$suffix"
  }

  private fun escapeCsv(value: String): String {
    val needsQuotes = value.contains(',') || value.contains('"') || value.contains('\n')
    return if (needsQuotes) "\"${value.replace("\"", "\"\"")}\"" else value
  }

  private fun parseCsvLine(line: String): List<String> {
    val result = mutableListOf<String>()
    val current = StringBuilder()
    var inQuotes = false
    var i = 0
    while (i < line.length) {
      val ch = line[i]
      if (ch == '"') {
        if (inQuotes && i + 1 < line.length && line[i + 1] == '"') {
          current.append('"')
          i++
        } else {
          inQuotes = !inQuotes
        }
      } else if (ch == ',' && !inQuotes) {
        result += current.toString()
        current.clear()
      } else {
        current.append(ch)
      }
      i++
    }
    result += current.toString()
    return result
  }
}
