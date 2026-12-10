package com.example.data.local.entity

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(
  tableName = "categories",
  indices = [Index(value = ["name"], unique = true)],
)
data class Category(
  @PrimaryKey(autoGenerate = true) val id: Long = 0L,
  val name: String,
  val description: String = "",
  val isDefault: Boolean = false,
  val sortOrder: Int = 0,
  val createdAt: Long = System.currentTimeMillis(),
)

@Entity(
  tableName = "products",
  foreignKeys = [
    ForeignKey(
      entity = Category::class,
      parentColumns = ["id"],
      childColumns = ["categoryId"],
      onDelete = ForeignKey.RESTRICT,
    )
  ],
  indices = [
    Index(value = ["sku"], unique = true),
    Index(value = ["barcode"]),
    Index(value = ["categoryId"]),
    Index(value = ["name"]),
  ],
)
data class Product(
  @PrimaryKey(autoGenerate = true) val id: Long = 0L,
  val name: String,
  val sku: String,
  val barcode: String? = null,
  val categoryId: Long,
  val unit: String = "قطعة",
  val buyPriceMinor: Long = 0L,
  val sellPriceMinor: Long = 0L,
  val weightedAvgCostSypMinor: Long = 0L,
  val quantityMilli: Long = 0L,
  val alertThresholdMilli: Long = 5_000L,
  val notes: String = "",
  val createdAt: Long = System.currentTimeMillis(),
  val updatedAt: Long = System.currentTimeMillis(),
  val isActive: Boolean = true,
)

@Entity(
  tableName = "product_price_history",
  foreignKeys = [
    ForeignKey(
      entity = Product::class,
      parentColumns = ["id"],
      childColumns = ["productId"],
      onDelete = ForeignKey.CASCADE,
    )
  ],
  indices = [Index(value = ["productId"]), Index(value = ["changedAt"])],
)
data class ProductPriceHistory(
  @PrimaryKey(autoGenerate = true) val id: Long = 0L,
  val productId: Long,
  val oldBuyPriceMinor: Long,
  val newBuyPriceMinor: Long,
  val oldSellPriceMinor: Long,
  val newSellPriceMinor: Long,
  val changedByUserId: Long,
  val reason: String = "",
  val changedAt: Long = System.currentTimeMillis(),
)

@Entity(
  tableName = "stocktakes",
  indices = [Index(value = ["createdAt"])],
)
data class Stocktake(
  @PrimaryKey(autoGenerate = true) val id: Long = 0L,
  val title: String,
  val userId: Long,
  val notes: String = "",
  val totalVarianceSypMinor: Long = 0L,
  val itemCount: Int = 0,
  val createdAt: Long = System.currentTimeMillis(),
)

@Entity(
  tableName = "stock_movements",
  foreignKeys = [
    ForeignKey(
      entity = Product::class,
      parentColumns = ["id"],
      childColumns = ["productId"],
      onDelete = ForeignKey.CASCADE,
    )
  ],
  indices = [
    Index(value = ["productId"]),
    Index(value = ["createdAt"]),
    Index(value = ["movementType"]),
  ],
)
data class StockMovement(
  @PrimaryKey(autoGenerate = true) val id: Long = 0L,
  val productId: Long,
  val movementType: String, // INITIAL, SALE, SALE_RETURN, PURCHASE, PURCHASE_RETURN, STOCKTAKE_ADJUSTMENT
  val referenceType: String,
  val referenceId: Long? = null,
  val quantityDeltaMilli: Long,
  val quantityBeforeMilli: Long,
  val quantityAfterMilli: Long,
  val unitCostSypMinor: Long,
  val userId: Long,
  val notes: String = "",
  val createdAt: Long = System.currentTimeMillis(),
)
