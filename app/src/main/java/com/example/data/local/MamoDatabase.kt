package com.example.data.local

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import com.example.BuildConfig
import com.example.data.local.dao.CatalogDao
import com.example.data.local.dao.FinanceDao
import com.example.data.local.dao.InvoiceDao
import com.example.data.local.dao.SystemDao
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
import com.example.data.local.entity.User
import com.example.data.local.entity.UserPermission

@Database(
  entities = [
    Category::class,
    Product::class,
    ProductPriceHistory::class,
    Stocktake::class,
    StockMovement::class,
    Customer::class,
    Supplier::class,
    SalesInvoice::class,
    SalesInvoiceItem::class,
    PurchaseInvoice::class,
    PurchaseInvoiceItem::class,
    DebtPayment::class,
    Expense::class,
    OwnerWithdrawal::class,
    CashTransaction::class,
    MonthlyReportArchive::class,
    User::class,
    UserPermission::class,
    Notification::class,
    AuditLog::class,
    AppSettings::class,
  ],
  version = 1,
  exportSchema = true,
)
abstract class MamoDatabase : RoomDatabase() {
  abstract fun catalogDao(): CatalogDao
  abstract fun invoiceDao(): InvoiceDao
  abstract fun financeDao(): FinanceDao
  abstract fun systemDao(): SystemDao

  companion object {
    const val DB_NAME = "mamo_hardware_accounting.db"

    /**
     * Explicit migrations registry to guarantee zero data loss across future app upgrades.
     * Never use fallbackToDestructiveMigration().
     */
    val ALL_MIGRATIONS: Array<Migration> = emptyArray()

    fun build(context: Context): MamoDatabase {
      return Room.databaseBuilder(
        context.applicationContext,
        MamoDatabase::class.java,
        DB_NAME,
      )
        .addMigrations(*ALL_MIGRATIONS)
        .addCallback(SeedCallback())
        .build()
    }

    fun buildInMemory(context: Context): MamoDatabase {
      return Room.inMemoryDatabaseBuilder(
        context.applicationContext,
        MamoDatabase::class.java,
      )
        .allowMainThreadQueries()
        .addCallback(SeedCallback())
        .build()
    }
  }

  private class SeedCallback : Callback() {
    override fun onOpen(db: SupportSQLiteDatabase) {
      super.onOpen(db)
      db.execSQL("PRAGMA foreign_keys = ON;")
    }

    override fun onCreate(db: SupportSQLiteDatabase) {
      super.onCreate(db)
      val now = System.currentTimeMillis()
      // Seed the 4 initial hardware store categories (zero mock accounting data)
      val initialCategories = listOf(
        Triple("أدوات صحية", "تمديدات المياه، خلاطات، أنابيب ومستلزمات السباكة", 1),
        Triple("مواد بناء", "إسمنت، دهانات، لواصق ومواد الإنشاء والترميم", 2),
        Triple("أدوات كهربائية", "كابلات، قواطع، مفاتيح، إنارة ومعدات كهربائية", 3),
        Triple("خردوات صغيرة", "براغي، مسامير، مفصلات، أقفال وعدد يدوية", 4),
      )
      for ((name, desc, order) in initialCategories) {
        db.execSQL(
          "INSERT OR IGNORE INTO categories (name, description, isDefault, sortOrder, createdAt) VALUES (?, ?, 1, ?, ?)",
          arrayOf<Any>(name, desc, order, now),
        )
      }
      // Seed default AppSettings (isFirstSetupComplete = 0 so admin sets up their own PIN)
      db.execSQL(
        """
        INSERT OR IGNORE INTO app_settings
        (id, storeName, managerName, defaultCurrency, exchangeRateScaled100, isFirstSetupComplete, darkModePreference, remoteConfigUrl, lastAccountingDayClosedAt, lowStockDefaultThresholdMilli)
        VALUES (1, 'متجر خردوات المامو', 'أحمد نوار المامو', 'SYP', 1500000, 0, 'SYSTEM', ?, 0, 5000)
        """.trimIndent(),
        arrayOf(BuildConfig.REMOTE_CONFIG_URL),
      )
    }
  }
}
