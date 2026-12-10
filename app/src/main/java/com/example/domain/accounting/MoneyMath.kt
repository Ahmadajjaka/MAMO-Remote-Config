package com.example.domain.accounting

import java.math.BigDecimal
import java.math.RoundingMode
import java.text.DecimalFormat
import java.text.DecimalFormatSymbols
import java.util.Locale

enum class CurrencyCode(val symbolAr: String, val code: String) {
  SYP("ل.س", "SYP"),
  USD("$", "USD"),
}

/**
 * Exact monetary and quantity math using Long minor units (1 unit = 100 minor units)
 * and milli-quantities (1.000 unit = 1000L) backed by BigDecimal.
 * Never uses Float or Double.
 */
object MoneyMath {
  private val hundred = BigDecimal(100)
  private val thousand = BigDecimal(1000)

  fun parseAmountToMinor(input: String): Long? {
    val normalized = input.trim().replace(",", "").replace("٫", ".")
    if (normalized.isEmpty()) return null
    return runCatching {
      val bd = BigDecimal(normalized)
      if (bd < BigDecimal.ZERO) return null
      bd.multiply(hundred).setScale(0, RoundingMode.HALF_UP).longValueExact()
    }.getOrNull()
  }

  fun parseSignedAmountToMinor(input: String): Long? {
    val normalized = input.trim().replace(",", "").replace("٫", ".")
    if (normalized.isEmpty()) return null
    return runCatching {
      BigDecimal(normalized).multiply(hundred).setScale(0, RoundingMode.HALF_UP).longValueExact()
    }.getOrNull()
  }

  fun parseQuantityToMilli(input: String): Long? {
    val normalized = input.trim().replace(",", "").replace("٫", ".")
    if (normalized.isEmpty()) return null
    return runCatching {
      val bd = BigDecimal(normalized)
      if (bd <= BigDecimal.ZERO) return null
      bd.multiply(thousand).setScale(0, RoundingMode.HALF_UP).longValueExact()
    }.getOrNull()
  }

  fun parseNonNegativeQuantityToMilli(input: String): Long? {
    val normalized = input.trim().replace(",", "").replace("٫", ".")
    if (normalized.isEmpty()) return null
    return runCatching {
      val bd = BigDecimal(normalized)
      if (bd < BigDecimal.ZERO) return null
      bd.multiply(thousand).setScale(0, RoundingMode.HALF_UP).longValueExact()
    }.getOrNull()
  }

  /**
   * Converts minor units (SYP or USD) to base SYP minor units using exchangeRateScaled100
   * (where 1 USD = exchangeRateScaled100 / 100 SYP; e.g. 14,500 SYP => 1_450_000L).
   */
  fun toBaseSypMinor(amountMinor: Long, currency: String, exchangeRateScaled100: Long): Long {
    if (currency == CurrencyCode.SYP.code) return amountMinor
    if (exchangeRateScaled100 <= 0L) return amountMinor
    return BigDecimal(amountMinor)
      .multiply(BigDecimal(exchangeRateScaled100))
      .divide(hundred, 0, RoundingMode.HALF_UP)
      .longValueExact()
  }

  fun sypMinorToUsdMinor(sypMinor: Long, exchangeRateScaled100: Long): Long {
    if (exchangeRateScaled100 <= 0L) return 0L
    return BigDecimal(sypMinor)
      .multiply(hundred)
      .divide(BigDecimal(exchangeRateScaled100), 0, RoundingMode.HALF_UP)
      .longValueExact()
  }

  /**
   * Calculates line subtotal in minor units for quantityMilli * unitPriceMinor.
   */
  fun calculateLineSubtotalMinor(quantityMilli: Long, unitPriceMinor: Long): Long {
    return BigDecimal(quantityMilli)
      .multiply(BigDecimal(unitPriceMinor))
      .divide(thousand, 0, RoundingMode.HALF_UP)
      .longValueExact()
  }

  /**
   * Calculates COGS in base SYP minor units for quantityMilli * wacSypMinor.
   */
  fun calculateCogsSypMinor(quantityMilli: Long, weightedAvgCostSypMinor: Long): Long {
    return BigDecimal(quantityMilli)
      .multiply(BigDecimal(weightedAvgCostSypMinor))
      .divide(thousand, 0, RoundingMode.HALF_UP)
      .longValueExact()
  }

  /**
   * Moving Weighted Average Cost:
   * NewWAC = (OldQty * OldWAC + PurchaseQty * PurchaseUnitCost) / (OldQty + PurchaseQty)
   * Using exact minor SYP totals before division.
   */
  fun calculateMovingWeightedAverageCost(
    currentQtyMilli: Long,
    currentWacSypMinor: Long,
    purchasedQtyMilli: Long,
    purchaseNetTotalSypMinor: Long,
  ): Long {
    if (purchasedQtyMilli <= 0L) return currentWacSypMinor
    val effectiveOldQty = currentQtyMilli.coerceAtLeast(0L)
    val oldInventoryValueSypMinor = BigDecimal(effectiveOldQty)
      .multiply(BigDecimal(currentWacSypMinor.coerceAtLeast(0L)))
      .divide(thousand, 0, RoundingMode.HALF_UP)
    val totalValueSypMinor = oldInventoryValueSypMinor.add(BigDecimal(purchaseNetTotalSypMinor.coerceAtLeast(0L)))
    val totalQtyMilli = effectiveOldQty + purchasedQtyMilli
    if (totalQtyMilli <= 0L) return 0L
    return totalValueSypMinor
      .multiply(thousand)
      .divide(BigDecimal(totalQtyMilli), 0, RoundingMode.HALF_UP)
      .longValueExact()
  }

  /**
   * Reverses a purchase return out of weighted average cost cleanly.
   */
  fun reverseWeightedAverageCostOnPurchaseReturn(
    currentQtyMilli: Long,
    currentWacSypMinor: Long,
    returnedQtyMilli: Long,
    returnedNetTotalSypMinor: Long,
  ): Long {
    val remainingQty = currentQtyMilli - returnedQtyMilli
    if (remainingQty <= 0L) return currentWacSypMinor
    val currentValue = BigDecimal(currentQtyMilli)
      .multiply(BigDecimal(currentWacSypMinor))
      .divide(thousand, 0, RoundingMode.HALF_UP)
    val remainingValue = currentValue.subtract(BigDecimal(returnedNetTotalSypMinor))
    if (remainingValue <= BigDecimal.ZERO) return currentWacSypMinor
    return remainingValue
      .multiply(thousand)
      .divide(BigDecimal(remainingQty), 0, RoundingMode.HALF_UP)
      .longValueExact()
  }

  fun formatMoney(minorUnits: Long, currency: String = CurrencyCode.SYP.code): String {
    val bd = BigDecimal(minorUnits).divide(hundred, 2, RoundingMode.HALF_UP)
    val symbols = DecimalFormatSymbols(Locale.US)
    val pattern = if (currency == CurrencyCode.SYP.code && bd.remainder(BigDecimal.ONE).compareTo(BigDecimal.ZERO) == 0) {
      "#,##0"
    } else {
      "#,##0.00"
    }
    val formatted = DecimalFormat(pattern, symbols).format(bd)
    val suffix = if (currency == CurrencyCode.USD.code) "$" else "ل.س"
    return "$formatted $suffix"
  }

  fun formatPlainAmount(minorUnits: Long): String {
    val bd = BigDecimal(minorUnits).divide(hundred, 2, RoundingMode.HALF_UP).stripTrailingZeros()
    return if (bd.scale() <= 0) bd.setScale(0, RoundingMode.UNNECESSARY).toPlainString() else bd.toPlainString()
  }

  fun formatQuantity(quantityMilli: Long): String {
    val bd = BigDecimal(quantityMilli).divide(thousand, 3, RoundingMode.HALF_UP).stripTrailingZeros()
    return if (bd.scale() <= 0) bd.setScale(0, RoundingMode.UNNECESSARY).toPlainString() else bd.toPlainString()
  }
}
