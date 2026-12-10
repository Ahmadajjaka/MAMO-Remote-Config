package com.example.data.local.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import com.example.data.local.entity.Category
import com.example.data.local.entity.Product
import com.example.data.local.entity.ProductPriceHistory
import com.example.data.local.entity.StockMovement
import com.example.data.local.entity.Stocktake
import kotlinx.coroutines.flow.Flow

@Dao
interface CatalogDao {
  @Query("SELECT * FROM categories ORDER BY sortOrder ASC, name ASC")
  fun observeCategories(): Flow<List<Category>>

  @Query("SELECT * FROM categories ORDER BY sortOrder ASC, name ASC")
  suspend fun getCategoriesOnce(): List<Category>

  @Query("SELECT * FROM categories WHERE name = :name LIMIT 1")
  suspend fun getCategoryByName(name: String): Category?

  @Insert(onConflict = OnConflictStrategy.ABORT)
  suspend fun insertCategory(category: Category): Long

  @Update
  suspend fun updateCategory(category: Category)

  @Query("SELECT COUNT(*) FROM products WHERE categoryId = :categoryId AND isActive = 1")
  suspend fun countProductsInCategory(categoryId: Long): Int

  @Query("DELETE FROM categories WHERE id = :categoryId")
  suspend fun deleteCategoryById(categoryId: Long)

  @Query("SELECT * FROM products WHERE isActive = 1 ORDER BY name ASC")
  fun observeActiveProducts(): Flow<List<Product>>

  @Query("SELECT * FROM products ORDER BY name ASC")
  suspend fun getAllProductsOnce(): List<Product>

  @Query(
    """
    SELECT * FROM products
    WHERE isActive = 1 AND (
      name LIKE '%' || :query || '%' OR
      sku LIKE '%' || :query || '%' OR
      barcode LIKE '%' || :query || '%'
    )
    ORDER BY name ASC
    LIMIT 40
    """
  )
  fun searchProducts(query: String): Flow<List<Product>>

  @Query("SELECT * FROM products WHERE isActive = 1 AND quantityMilli <= alertThresholdMilli ORDER BY quantityMilli ASC")
  fun observeLowStockProducts(): Flow<List<Product>>

  @Query("SELECT * FROM products WHERE isActive = 1 AND quantityMilli <= alertThresholdMilli ORDER BY quantityMilli ASC")
  suspend fun getLowStockProductsOnce(): List<Product>

  @Query("SELECT COUNT(*) FROM products WHERE isActive = 1")
  fun observeActiveProductCount(): Flow<Int>

  @Query("SELECT COUNT(*) FROM products WHERE isActive = 1 AND quantityMilli <= alertThresholdMilli")
  fun observeLowStockCount(): Flow<Int>

  @Query("SELECT * FROM products WHERE id = :id LIMIT 1")
  suspend fun getProductById(id: Long): Product?

  @Query("SELECT * FROM products WHERE barcode = :barcode AND isActive = 1 LIMIT 1")
  suspend fun getProductByBarcode(barcode: String): Product?

  @Query("SELECT * FROM products WHERE sku = :sku LIMIT 1")
  suspend fun getProductBySku(sku: String): Product?

  @Insert(onConflict = OnConflictStrategy.ABORT)
  suspend fun insertProduct(product: Product): Long

  @Update
  suspend fun updateProduct(product: Product)

  @Query("UPDATE products SET isActive = 0, updatedAt = :updatedAt WHERE id = :productId")
  suspend fun softDeleteProduct(productId: Long, updatedAt: Long)

  @Insert
  suspend fun insertPriceHistory(history: ProductPriceHistory): Long

  @Query("SELECT * FROM product_price_history WHERE productId = :productId ORDER BY changedAt DESC")
  fun observePriceHistory(productId: Long): Flow<List<ProductPriceHistory>>

  @Insert
  suspend fun insertStockMovement(movement: StockMovement): Long

  @Query("SELECT * FROM stock_movements WHERE productId = :productId ORDER BY createdAt DESC LIMIT 100")
  fun observeStockMovementsForProduct(productId: Long): Flow<List<StockMovement>>

  @Query("SELECT * FROM stock_movements ORDER BY createdAt DESC LIMIT 100")
  fun observeRecentStockMovements(): Flow<List<StockMovement>>

  @Insert
  suspend fun insertStocktake(stocktake: Stocktake): Long

  @Query("SELECT * FROM stocktakes ORDER BY createdAt DESC")
  fun observeStocktakes(): Flow<List<Stocktake>>
}
