package com.example.data.repository

data class InvoiceLineDraft(
  val productId: Long,
  val quantityMilli: Long,
  val unitPriceMinor: Long,
  val lineDiscountMinor: Long = 0L,
)

data class FinancialReportSummary(
  val totalSalesSypMinor: Long = 0L,
  val salesReturnsSypMinor: Long = 0L,
  val netSalesSypMinor: Long = 0L,
  val totalPurchasesSypMinor: Long = 0L,
  val purchaseReturnsSypMinor: Long = 0L,
  val netPurchasesSypMinor: Long = 0L,
  val totalCogsSypMinor: Long = 0L,
  val grossProfitSypMinor: Long = 0L,
  val operatingExpensesSypMinor: Long = 0L,
  val netProfitSypMinor: Long = 0L,
  val ownerWithdrawalsSypMinor: Long = 0L,
  val cashInSypMinor: Long = 0L,
  val cashOutSypMinor: Long = 0L,
  val netCashFlowSypMinor: Long = 0L,
  val closingCashSypMinor: Long = 0L,
  val inventoryValuationSypMinor: Long = 0L,
  val customerReceivablesSypMinor: Long = 0L,
  val supplierPayablesSypMinor: Long = 0L,
  val salesInvoiceCount: Int = 0,
  val purchaseInvoiceCount: Int = 0,
)

data class DailyChartPoint(
  val label: String,
  val salesSypMinor: Long,
  val purchasesSypMinor: Long,
  val profitSypMinor: Long,
)

data class CsvImportResult(
  val importedCount: Int,
  val updatedCount: Int,
  val skippedCount: Int,
)

data class StocktakeLineInput(
  val productId: Long,
  val countedQtyMilli: Long,
)
