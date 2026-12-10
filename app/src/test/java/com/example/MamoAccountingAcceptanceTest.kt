package com.example

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.data.local.MamoDatabase
import com.example.data.local.entity.Customer
import com.example.data.local.entity.Product
import com.example.data.local.entity.Supplier
import com.example.data.local.entity.UserPermission
import com.example.data.repository.AuthRepository
import com.example.data.repository.InvoiceLineDraft
import com.example.data.repository.LoginResult
import com.example.data.repository.StoreAccountingRepository
import com.example.remoteconfig.LocalConfigStorage
import com.example.remoteconfig.RemoteConfigValidator
import com.example.remoteconfig.ValidationResult
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.net.URI

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class MamoAccountingAcceptanceTest {

  private lateinit var context: Context
  private lateinit var db: MamoDatabase
  private lateinit var authRepo: AuthRepository
  private lateinit var repo: StoreAccountingRepository

  @Before
  fun setup() {
    context = ApplicationProvider.getApplicationContext()
    db = MamoDatabase.buildInMemory(context)
    authRepo = AuthRepository(db)
    repo = StoreAccountingRepository(db)
  }

  @After
  fun tearDown() {
    db.close()
  }

  @Test
  fun fullOfflineAccountingCycleAndProfitSeparation() = runTest {
    // 1. First-install setup without hardcoded PIN
    val session = authRepo.completeInitialAdminSetup(
      adminFullName = "أحمد نوار المامو",
      adminPin = "4829",
      exchangeRateScaled100 = 1_500_000L, // 15,000 SYP per USD
      openingCashSypMinor = 10_000_000L, // 100,000 SYP
      remoteConfigUrl = "https://ahmadmamo.github.io/MAMO-Remote-Config/config.json",
    ).getOrThrow()

    assertTrue(session.isAdmin)
    assertTrue(authRepo.login(session.user.id, "4829") is LoginResult.Success)
    assertTrue(authRepo.login(session.user.id, "0000") is LoginResult.InvalidPin)

    // Worker cannot create admin or gain admin-only flags
    val workerId = authRepo.createWorker(
      actor = session,
      username = "worker1",
      fullName = "بائع المتجر",
      pin = "1357",
      permissions = UserPermission(userId = 0L, canCreateSale = true, canManageUsers = true),
    ).getOrThrow()
    val workerPerms = db.systemDao().getPermissionsForUser(workerId)!!
    assertEquals(false, workerPerms.canManageUsers)

    // 2. Create Product (with 10 units @ 1,000 SYP = 100,000 minor)
    val categories = db.catalogDao().getCategoriesOnce()
    assertTrue(categories.size >= 4)
    val productId = repo.saveProduct(
      session,
      Product(
        name = "خلاط مغسلة نحاسي",
        sku = "SAN-101",
        barcode = null,
        categoryId = categories.first().id,
        unit = "قطعة",
        buyPriceMinor = 100_000L, // 1,000 SYP
        sellPriceMinor = 150_000L, // 1,500 SYP
        quantityMilli = 10_000L, // 10 units
        alertThresholdMilli = 3_000L,
      ),
    ).getOrThrow()

    // 3. Purchase 10 more units @ 2,000 SYP -> Moving Weighted Average Cost should become 1,500 SYP
    val supplierId = repo.saveSupplier(session, Supplier(name = "شركة النور التجارية")).getOrThrow()
    repo.createPurchaseInvoice(
      actor = session,
      supplierId = supplierId,
      currency = "SYP",
      exchangeRateScaled100 = 1_500_000L,
      lines = listOf(InvoiceLineDraft(productId, 10_000L, 200_000L)),
      invoiceDiscountMinor = 0L,
      additionalCostMinor = 0L,
      paidMinor = 1_000_000L, // paid 10,000 SYP, remaining 10,000 SYP
      dueDate = null,
      notes = "دفعة شراء ثانية",
    ).getOrThrow()

    val prodAfterPurchase = db.catalogDao().getProductById(productId)!!
    assertEquals(20_000L, prodAfterPurchase.quantityMilli)
    assertEquals(150_000L, prodAfterPurchase.weightedAvgCostSypMinor) // (10*1000 + 10*2000)/20 = 1500 SYP

    // 4. Sell 5 units @ 2,500 SYP on credit to a Customer (paid 2,500 SYP, remaining 10,000 SYP)
    val customerId = repo.saveCustomer(session, Customer(name = "ورشة الأمل")).getOrThrow()
    repo.createSalesInvoice(
      actor = session,
      customerId = customerId,
      currency = "SYP",
      exchangeRateScaled100 = 1_500_000L,
      lines = listOf(InvoiceLineDraft(productId, 5_000L, 250_000L)),
      invoiceDiscountMinor = 0L,
      paidMinor = 250_000L, // 2,500 SYP paid
      notes = "بيع آجل جزئي",
    ).getOrThrow()

    val prodAfterSale = db.catalogDao().getProductById(productId)!!
    assertEquals(15_000L, prodAfterSale.quantityMilli)
    val customerAfterSale = db.invoiceDao().getCustomerById(customerId)!!
    assertEquals(1_000_000L, customerAfterSale.balanceSypMinor) // 10,000 SYP owed

    // 5. Record Customer Debt Payment (4,000 SYP)
    repo.recordCustomerDebtPayment(session, customerId, "SYP", 1_500_000L, 400_000L, "دفعة حساب").getOrThrow()
    assertEquals(600_000L, db.invoiceDao().getCustomerById(customerId)!!.balanceSypMinor)

    // 6. Record Operating Expense (1,000 SYP) & Owner Withdrawal (3,000 SYP)
    repo.recordExpense(session, "ELECTRICITY", "فاتورة كهرباء", "SYP", 1_500_000L, 100_000L, "").getOrThrow()
    repo.recordOwnerWithdrawal(session, "أحمد نوار المامو", "SYP", 1_500_000L, 300_000L, "سحب شخصي").getOrThrow()

    // 7. Verify Financial Report Formulas:
    // Sales = 5 * 2,500 = 12,500 SYP (1,250,000 minor)
    // COGS = 5 * 1,500 = 7,500 SYP (750,000 minor)
    // Gross Profit = 5,000 SYP (500,000 minor)
    // Operating Expenses = 1,000 SYP (100,000 minor)
    // Net Profit = 5,000 - 1,000 = 4,000 SYP (400,000 minor) -> Owner Withdrawal (3,000 SYP) MUST NOT reduce Net Profit!
    // Cash Balance = 100,000 (open) - 10,000 (purchase) + 2,500 (sale) + 4,000 (debt) - 1,000 (exp) - 3,000 (withdrawal) = 92,500 SYP (9,250,000 minor)
    val report = repo.computeFinancialReport(0L, System.currentTimeMillis() + 1000L)
    assertEquals(1_250_000L, report.netSalesSypMinor)
    assertEquals(750_000L, report.totalCogsSypMinor)
    assertEquals(500_000L, report.grossProfitSypMinor)
    assertEquals(100_000L, report.operatingExpensesSypMinor)
    assertEquals(400_000L, report.netProfitSypMinor)
    assertEquals(300_000L, report.ownerWithdrawalsSypMinor)
    assertEquals(9_250_000L, report.closingCashSypMinor)
  }

  @Test
  fun databasePersistsAcrossCloseAndReopen() = runTest {
    val dbFile = context.getDatabasePath("acceptance_persist_test.db")
    dbFile.delete()
    val diskDb1 = Room.databaseBuilder(context, MamoDatabase::class.java, "acceptance_persist_test.db")
      .allowMainThreadQueries()
      .build()
    val auth1 = AuthRepository(diskDb1)
    val repo1 = StoreAccountingRepository(diskDb1)
    val session = auth1.completeInitialAdminSetup("أحمد نوار المامو", "9988", 1_500_000L, 500_000L, "").getOrThrow()
    val catId = diskDb1.catalogDao().insertCategory(com.example.data.local.entity.Category(name = "عدد يدوية"))
    repo1.saveProduct(session, Product(name = "مفتاح إنكليزي", sku = "HW-99", categoryId = catId, sellPriceMinor = 50_000L, quantityMilli = 4_000L)).getOrThrow()
    diskDb1.close()

    // Reopen like device reboot
    val diskDb2 = Room.databaseBuilder(context, MamoDatabase::class.java, "acceptance_persist_test.db")
      .allowMainThreadQueries()
      .build()
    val productsAfterReboot = diskDb2.catalogDao().observeActiveProducts().first()
    assertEquals(1, productsAfterReboot.size)
    assertEquals("مفتاح إنكليزي", productsAfterReboot.first().name)
    diskDb2.close()
    dbFile.delete()
  }

  @Test
  fun remoteConfigSecurityAndRamadanThemePersistence() {
    val trustedUri = URI("https://ahmadmamo.github.io/MAMO-Remote-Config/config.json")

    // Reject HTTP, untrusted domains, and executable extensions
    assertTrue(RemoteConfigValidator.validateConfigUrl("http://ahmadmamo.github.io/config.json") is ValidationResult.Invalid)
    assertTrue(RemoteConfigValidator.validateConfigUrl("https://evil.example.com/config.json") is ValidationResult.Invalid)
    assertTrue(RemoteConfigValidator.validateAssetUrl("https://ahmadmamo.github.io/MAMO-Remote-Config/payload.dex", trustedUri) is ValidationResult.Invalid)
    assertTrue(RemoteConfigValidator.validateAssetUrl("https://ahmadmamo.github.io/MAMO-Remote-Config/script.js", trustedUri) is ValidationResult.Invalid)

    // Accept valid Ramadan theme JSON and verify rollback storage
    val ramadanJson = """
      {
        "config_version": 5,
        "min_app_version_code": 1,
        "theme": {
          "mode": "ramadan",
          "primary_hex": "#0D4A3A",
          "secondary_hex": "#D4AF37",
          "accent_hex": "#D4AF37"
        },
        "occasion": {
          "enabled": true,
          "title": "رمضان كريم",
          "message": "تقبل الله طاعاتكم",
          "badge_text": "ثيم رمضان"
        }
      }
    """.trimIndent()

    val parsed = RemoteConfigValidator.parseAndValidateConfig(ramadanJson.toByteArray(), 1, trustedUri)
    assertTrue(parsed is ValidationResult.Valid)
    val cfg = (parsed as ValidationResult.Valid).value
    assertEquals("ramadan", cfg.theme.mode)
    assertEquals(5, cfg.configVersion)

    val storage = LocalConfigStorage(context)
    storage.saveConfigAtomically(cfg, ramadanJson)
    val reloaded = storage.loadActiveConfig()
    assertEquals("ramadan", reloaded.theme.mode)
    assertNotNull(reloaded.occasion.title)
  }
}
