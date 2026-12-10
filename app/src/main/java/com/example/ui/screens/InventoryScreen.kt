package com.example.ui.screens

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Category
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Inventory
import androidx.compose.material.icons.filled.QrCodeScanner
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Upload
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.ExposedDropdownMenuDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.MenuAnchorType
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.local.entity.Category
import com.example.data.local.entity.Product
import com.example.data.repository.StocktakeLineInput
import com.example.data.repository.UserSession
import com.example.domain.accounting.MoneyMath
import com.example.ui.components.BarcodeScannerDialog
import com.example.ui.theme.DebtCrimson
import com.example.ui.theme.ProfitEmerald
import com.example.ui.viewmodel.CatalogAndTradingViewModel
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun InventoryScreen(
  session: UserSession,
  viewModel: CatalogAndTradingViewModel,
  snackbarHostState: SnackbarHostState,
) {
  val context = LocalContext.current
  val scope = rememberCoroutineScope()
  val categories by viewModel.categories.collectAsStateWithLifecycle()
  val products by viewModel.products.collectAsStateWithLifecycle()

  var query by remember { mutableStateOf("") }
  var selectedCategoryId by remember { mutableStateOf<Long?>(null) }
  var editingProduct by remember { mutableStateOf<Product?>(null) }
  var showAddCategory by remember { mutableStateOf(false) }
  var showStocktake by remember { mutableStateOf(false) }
  var showBulkEdit by remember { mutableStateOf(false) }
  var selectedForBulk by remember { mutableStateOf<Set<Long>>(emptySet()) }
  var historyProduct by remember { mutableStateOf<Product?>(null) }

  val filtered = remember(products, query, selectedCategoryId) {
    products.filter { p ->
      val matchCat = selectedCategoryId == null || p.categoryId == selectedCategoryId
      val q = query.trim()
      val matchQ = q.isEmpty() || p.name.contains(q, true) || p.sku.contains(q, true) || (p.barcode?.contains(q, true) == true)
      matchCat && matchQ
    }
  }

  val exportCsvLauncher = rememberLauncherForActivityResult(
    ActivityResultContracts.CreateDocument("text/csv"),
  ) { uri ->
    if (uri != null) {
      scope.launch {
        runCatching {
          val csv = viewModel.exportCsv()
          context.contentResolver.openOutputStream(uri)?.use { it.write(csv.toByteArray(Charsets.UTF_8)) }
        }.onSuccess {
          snackbarHostState.showSnackbar("تم تصدير ملف المنتجات CSV بنجاح")
        }.onFailure {
          snackbarHostState.showSnackbar("فشل تصدير CSV: ${it.message}")
        }
      }
    }
  }

  val importCsvLauncher = rememberLauncherForActivityResult(
    ActivityResultContracts.OpenDocument(),
  ) { uri ->
    if (uri != null) {
      scope.launch {
        val text = context.contentResolver.openInputStream(uri)?.use { it.readBytes().toString(Charsets.UTF_8) }.orEmpty()
        viewModel.importCsv(text) { res ->
          scope.launch {
            res.onSuccess { r ->
              snackbarHostState.showSnackbar("تم الاستيراد: جديد ${r.importedCount}، محدث ${r.updatedCount}، متخطى ${r.skippedCount}")
            }.onFailure {
              snackbarHostState.showSnackbar(it.message ?: "فشل استيراد CSV")
            }
          }
        }
      }
    }
  }

  editingProduct?.let { prod ->
    ProductEditorDialog(
      initial = prod,
      categories = categories,
      canEditPrices = session.permissions.canManagePrices || prod.id == 0L,
      onDismiss = { editingProduct = null },
      onSave = { updated, reason ->
        viewModel.saveProduct(updated, reason) { res ->
          scope.launch {
            res.onSuccess {
              editingProduct = null
              snackbarHostState.showSnackbar("تم حفظ المنتج بنجاح")
            }.onFailure {
              snackbarHostState.showSnackbar(it.message ?: "تعذر حفظ المنتج")
            }
          }
        }
      },
    )
  }

  if (showAddCategory) {
    AddCategoryDialog(
      onDismiss = { showAddCategory = false },
      onSave = { name, desc ->
        viewModel.createCategory(name, desc) { res ->
          scope.launch {
            res.onSuccess {
              showAddCategory = false
              snackbarHostState.showSnackbar("تمت إضافة الفئة $name")
            }.onFailure { snackbarHostState.showSnackbar(it.message ?: "فشل إضافة الفئة") }
          }
        }
      },
    )
  }

  if (showBulkEdit) {
    BulkEditDialog(
      selectedCount = selectedForBulk.size,
      categories = categories,
      onDismiss = { showBulkEdit = false },
      onApply = { pct, catId ->
        viewModel.bulkAdjustProducts(selectedForBulk, pct, catId) { res ->
          scope.launch {
            res.onSuccess { count ->
              showBulkEdit = false
              selectedForBulk = emptySet()
              snackbarHostState.showSnackbar("تم تعديل $count منتج بنجاح")
            }.onFailure { snackbarHostState.showSnackbar(it.message ?: "فشل التعديل المتعدد") }
          }
        }
      },
    )
  }

  if (showStocktake) {
    StocktakeDialog(
      products = products,
      onDismiss = { showStocktake = false },
      onSubmit = { title, lines, notes ->
        viewModel.performStocktake(title, lines, notes) { res ->
          scope.launch {
            res.onSuccess {
              showStocktake = false
              snackbarHostState.showSnackbar("تم اعتماد الجرد وتحديث كميات المخزون")
            }.onFailure { snackbarHostState.showSnackbar(it.message ?: "فشل حفظ الجرد") }
          }
        }
      },
    )
  }

  historyProduct?.let { prod ->
    ProductHistoryDialog(
      product = prod,
      viewModel = viewModel,
      onDismiss = { historyProduct = null },
    )
  }

  Scaffold(
    floatingActionButton = {
      if (session.permissions.canManageProducts) {
        FloatingActionButton(
          onClick = {
            val defaultCat = categories.firstOrNull()?.id ?: 1L
            editingProduct = Product(name = "", sku = "", categoryId = defaultCat)
          },
          modifier = Modifier.testTag("add_product_fab"),
        ) {
          Icon(Icons.Default.Add, contentDescription = "إضافة منتج")
        }
      }
    },
  ) { innerPadding ->
    Box(
      modifier = Modifier.fillMaxSize().padding(innerPadding),
      contentAlignment = Alignment.TopCenter,
    ) {
      Column(
        modifier = Modifier.widthIn(max = 1000.dp).fillMaxSize().padding(horizontal = 14.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
      ) {
        Spacer(Modifier.height(4.dp))
        OutlinedTextField(
          value = query,
          onValueChange = { query = it },
          label = { Text("بحث بالاسم أو SKU أو الباركود") },
          leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
          singleLine = true,
          modifier = Modifier.fillMaxWidth().testTag("inventory_search"),
        )

        // Category filter chips
        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
          item {
            FilterChip(
              selected = selectedCategoryId == null,
              onClick = { selectedCategoryId = null },
              label = { Text("الكل (${products.size})") },
            )
          }
          items(categories, key = { it.id }) { cat ->
            FilterChip(
              selected = selectedCategoryId == cat.id,
              onClick = { selectedCategoryId = cat.id },
              label = { Text(cat.name) },
            )
          }
        }

        // Toolbar actions
        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
          if (session.permissions.canManageProducts) {
            item {
              AssistChip(
                onClick = { showAddCategory = true },
                label = { Text("فئة جديدة") },
                leadingIcon = { Icon(Icons.Default.Category, contentDescription = null) },
              )
            }
            item {
              AssistChip(
                onClick = { showStocktake = true },
                label = { Text("جرد المخزون") },
                leadingIcon = { Icon(Icons.Default.Inventory, contentDescription = null) },
              )
            }
            item {
              AssistChip(
                onClick = { exportCsvLauncher.launch("mamo_products.csv") },
                label = { Text("تصدير CSV") },
                leadingIcon = { Icon(Icons.Default.Download, contentDescription = null) },
              )
            }
            item {
              AssistChip(
                onClick = { importCsvLauncher.launch(arrayOf("text/*", "application/csv")) },
                label = { Text("استيراد CSV") },
                leadingIcon = { Icon(Icons.Default.Upload, contentDescription = null) },
              )
            }
          }
          if (selectedForBulk.isNotEmpty() && session.permissions.canManagePrices) {
            item {
              Button(onClick = { showBulkEdit = true }) {
                Text("تعديل متعدد (${selectedForBulk.size})")
              }
            }
          }
        }

        LazyColumn(
          modifier = Modifier.fillMaxSize(),
          verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
          items(filtered, key = { it.id }) { prod ->
            val catName = categories.firstOrNull { it.id == prod.categoryId }?.name ?: "عام"
            val isLow = prod.quantityMilli <= prod.alertThresholdMilli
            val isChecked = prod.id in selectedForBulk
            Card(
              shape = MaterialTheme.shapes.medium,
              colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
              border = androidx.compose.foundation.BorderStroke(
                1.dp,
                if (isLow) DebtCrimson.copy(alpha = 0.6f) else MaterialTheme.colorScheme.outline.copy(alpha = 0.35f),
              ),
            ) {
              Row(
                modifier = Modifier.fillMaxWidth().padding(12.dp),
                verticalAlignment = Alignment.CenterVertically,
              ) {
                if (session.permissions.canManagePrices) {
                  Checkbox(
                    checked = isChecked,
                    onCheckedChange = { checked ->
                      selectedForBulk = if (checked) selectedForBulk + prod.id else selectedForBulk - prod.id
                    },
                  )
                }
                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                  Row(horizontalArrangement = Arrangement.SpaceBetween, modifier = Modifier.fillMaxWidth()) {
                    Text(prod.name, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                    Text(
                      "${MoneyMath.formatQuantity(prod.quantityMilli)} ${prod.unit}",
                      style = MaterialTheme.typography.labelLarge,
                      color = if (isLow) DebtCrimson else ProfitEmerald,
                    )
                  }
                  Text("SKU: ${prod.sku} | الفئة: $catName" + (prod.barcode?.let { " | باركود: $it" } ?: ""), style = MaterialTheme.typography.bodySmall)
                  Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text("بيع: ${MoneyMath.formatMoney(prod.sellPriceMinor)}", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary)
                    Text("متوسط تكلفة: ${MoneyMath.formatMoney(prod.weightedAvgCostSypMinor)}", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                  }
                }
                IconButton(onClick = { historyProduct = prod }) {
                  Icon(Icons.Default.History, contentDescription = "سجل الأسعار والحركة")
                }
                if (session.permissions.canManageProducts) {
                  IconButton(onClick = { editingProduct = prod }) {
                    Icon(Icons.Default.Edit, contentDescription = "تعديل المنتج")
                  }
                }
              }
            }
          }
          item { Spacer(Modifier.height(72.dp)) }
        }
      }
    }
  }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ProductEditorDialog(
  initial: Product,
  categories: List<Category>,
  canEditPrices: Boolean,
  onDismiss: () -> Unit,
  onSave: (Product, String) -> Unit,
) {
  var name by remember { mutableStateOf(initial.name) }
  var sku by remember { mutableStateOf(initial.sku) }
  var barcode by remember { mutableStateOf(initial.barcode.orEmpty()) }
  var unit by remember { mutableStateOf(initial.unit) }
  var categoryId by remember { mutableStateOf(initial.categoryId) }
  var buyPrice by remember { mutableStateOf(MoneyMath.formatPlainAmount(initial.buyPriceMinor)) }
  var sellPrice by remember { mutableStateOf(MoneyMath.formatPlainAmount(initial.sellPriceMinor)) }
  var qty by remember { mutableStateOf(MoneyMath.formatQuantity(initial.quantityMilli)) }
  var alertQty by remember { mutableStateOf(MoneyMath.formatQuantity(initial.alertThresholdMilli)) }
  var notes by remember { mutableStateOf(initial.notes) }
  var priceReason by remember { mutableStateOf("تحديث سعر") }
  var catMenuExpanded by remember { mutableStateOf(false) }
  var showScanner by remember { mutableStateOf(false) }

  if (showScanner) {
    BarcodeScannerDialog(
      onBarcodeDetected = { code -> barcode = code; showScanner = false },
      onDismiss = { showScanner = false },
    )
  }

  AlertDialog(
    onDismissRequest = onDismiss,
    title = { Text(if (initial.id == 0L) "إضافة منتج جديد" else "تعديل بيانات المنتج") },
    text = {
      Column(
        modifier = Modifier.verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(8.dp),
      ) {
        OutlinedTextField(value = name, onValueChange = { name = it }, label = { Text("اسم المنتج *") }, singleLine = true, modifier = Modifier.testTag("product_name_input"))
        OutlinedTextField(value = sku, onValueChange = { sku = it }, label = { Text("الرمز الداخلي SKU *") }, singleLine = true, modifier = Modifier.testTag("product_sku_input"))
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
          OutlinedTextField(value = barcode, onValueChange = { barcode = it }, label = { Text("باركود (اختياري)") }, singleLine = true, modifier = Modifier.weight(1f))
          IconButton(onClick = { showScanner = true }) {
            Icon(Icons.Default.QrCodeScanner, contentDescription = "مسح")
          }
        }
        ExposedDropdownMenuBox(expanded = catMenuExpanded, onExpandedChange = { catMenuExpanded = it }) {
          val catName = categories.firstOrNull { it.id == categoryId }?.name ?: "اختر الفئة"
          OutlinedTextField(
            value = catName,
            onValueChange = {},
            readOnly = true,
            label = { Text("الفئة") },
            trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = catMenuExpanded) },
            modifier = Modifier.menuAnchor(MenuAnchorType.PrimaryNotEditable).fillMaxWidth(),
          )
          ExposedDropdownMenu(expanded = catMenuExpanded, onDismissRequest = { catMenuExpanded = false }) {
            categories.forEach { cat ->
              DropdownMenuItem(text = { Text(cat.name) }, onClick = { categoryId = cat.id; catMenuExpanded = false })
            }
          }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
          OutlinedTextField(value = unit, onValueChange = { unit = it }, label = { Text("الوحدة") }, singleLine = true, modifier = Modifier.weight(1f))
          OutlinedTextField(value = alertQty, onValueChange = { alertQty = it }, label = { Text("حد التنبيه") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal), singleLine = true, modifier = Modifier.weight(1f))
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
          OutlinedTextField(value = buyPrice, onValueChange = { buyPrice = it }, enabled = canEditPrices, label = { Text("سعر الشراء (ل.س)") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal), singleLine = true, modifier = Modifier.weight(1f).testTag("product_buy_input"))
          OutlinedTextField(value = sellPrice, onValueChange = { sellPrice = it }, enabled = canEditPrices, label = { Text("سعر البيع (ل.س)") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal), singleLine = true, modifier = Modifier.weight(1f).testTag("product_sell_input"))
        }
        if (initial.id == 0L) {
          OutlinedTextField(value = qty, onValueChange = { qty = it }, label = { Text("الكمية الابتدائية") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal), singleLine = true, modifier = Modifier.testTag("product_qty_input"))
        } else if (canEditPrices) {
          OutlinedTextField(value = priceReason, onValueChange = { priceReason = it }, label = { Text("سبب تغيير السعر (للسجل)") }, singleLine = true)
        }
        OutlinedTextField(value = notes, onValueChange = { notes = it }, label = { Text("ملاحظات") }, singleLine = true)
      }
    },
    confirmButton = {
      Button(
        onClick = {
          val buyMinor = MoneyMath.parseAmountToMinor(buyPrice) ?: 0L
          val sellMinor = MoneyMath.parseAmountToMinor(sellPrice) ?: 0L
          val qtyMilli = if (initial.id == 0L) (MoneyMath.parseNonNegativeQuantityToMilli(qty) ?: 0L) else initial.quantityMilli
          val alertMilli = MoneyMath.parseNonNegativeQuantityToMilli(alertQty) ?: 5_000L
          onSave(
            initial.copy(
              name = name,
              sku = sku,
              barcode = barcode.ifBlank { null },
              categoryId = categoryId,
              unit = unit.ifBlank { "قطعة" },
              buyPriceMinor = buyMinor,
              sellPriceMinor = sellMinor,
              quantityMilli = qtyMilli,
              alertThresholdMilli = alertMilli,
              notes = notes,
            ),
            priceReason,
          )
        },
        enabled = name.isNotBlank() && sku.isNotBlank(),
        modifier = Modifier.testTag("product_save_btn"),
      ) { Text("حفظ") }
    },
    dismissButton = { TextButton(onClick = onDismiss) { Text("إلغاء") } },
  )
}

@Composable
private fun AddCategoryDialog(onDismiss: () -> Unit, onSave: (String, String) -> Unit) {
  var name by remember { mutableStateOf("") }
  var desc by remember { mutableStateOf("") }
  AlertDialog(
    onDismissRequest = onDismiss,
    title = { Text("إضافة فئة منتجات جديدة") },
    text = {
      Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        OutlinedTextField(value = name, onValueChange = { name = it }, label = { Text("اسم الفئة *") }, singleLine = true)
        OutlinedTextField(value = desc, onValueChange = { desc = it }, label = { Text("الوصف") }, singleLine = true)
      }
    },
    confirmButton = { Button(onClick = { onSave(name, desc) }, enabled = name.isNotBlank()) { Text("حفظ") } },
    dismissButton = { TextButton(onClick = onDismiss) { Text("إلغاء") } },
  )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun BulkEditDialog(
  selectedCount: Int,
  categories: List<Category>,
  onDismiss: () -> Unit,
  onApply: (percentageDelta: Int, newCategoryId: Long?) -> Unit,
) {
  var pctInput by remember { mutableStateOf("0") }
  var selectedCatId by remember { mutableStateOf<Long?>(null) }
  var expanded by remember { mutableStateOf(false) }

  AlertDialog(
    onDismissRequest = onDismiss,
    title = { Text("تعديل متعدد ($selectedCount منتج)") },
    text = {
      Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        OutlinedTextField(
          value = pctInput,
          onValueChange = { pctInput = it },
          label = { Text("نسبة تعديل سعر البيع % (مثال: 10 أو -5)") },
          keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
          singleLine = true,
        )
        ExposedDropdownMenuBox(expanded = expanded, onExpandedChange = { expanded = it }) {
          val label = categories.firstOrNull { it.id == selectedCatId }?.name ?: "الإبقاء على الفئة الحالية"
          OutlinedTextField(
            value = label,
            onValueChange = {},
            readOnly = true,
            label = { Text("تغيير الفئة (اختياري)") },
            trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = expanded) },
            modifier = Modifier.menuAnchor(MenuAnchorType.PrimaryNotEditable).fillMaxWidth(),
          )
          ExposedDropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
            DropdownMenuItem(text = { Text("الإبقاء على الفئة الحالية") }, onClick = { selectedCatId = null; expanded = false })
            categories.forEach { c ->
              DropdownMenuItem(text = { Text(c.name) }, onClick = { selectedCatId = c.id; expanded = false })
            }
          }
        }
      }
    },
    confirmButton = {
      Button(onClick = { onApply(pctInput.toIntOrNull() ?: 0, selectedCatId) }) { Text("تطبيق التعديل") }
    },
    dismissButton = { TextButton(onClick = onDismiss) { Text("إلغاء") } },
  )
}

@Composable
private fun StocktakeDialog(
  products: List<Product>,
  onDismiss: () -> Unit,
  onSubmit: (String, List<StocktakeLineInput>, String) -> Unit,
) {
  var title by remember { mutableStateOf("جرد دوري") }
  var notes by remember { mutableStateOf("") }
  val countedMap = remember { mutableStateMapOf<Long, String>() }

  AlertDialog(
    onDismissRequest = onDismiss,
    title = { Text("جرد المخزون") },
    text = {
      Column(
        modifier = Modifier.height(360.dp).verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(8.dp),
      ) {
        OutlinedTextField(value = title, onValueChange = { title = it }, label = { Text("عنوان الجرد") }, singleLine = true)
        OutlinedTextField(value = notes, onValueChange = { notes = it }, label = { Text("ملاحظات") }, singleLine = true)
        products.take(30).forEach { prod ->
          val currentVal = countedMap[prod.id] ?: MoneyMath.formatQuantity(prod.quantityMilli)
          Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Column(modifier = Modifier.weight(1f)) {
              Text(prod.name, style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.Bold)
              Text("النظام: ${MoneyMath.formatQuantity(prod.quantityMilli)}", style = MaterialTheme.typography.labelSmall)
            }
            OutlinedTextField(
              value = currentVal,
              onValueChange = { countedMap[prod.id] = it },
              label = { Text("الفعلي") },
              keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
              singleLine = true,
              modifier = Modifier.weight(0.7f),
            )
          }
        }
      }
    },
    confirmButton = {
      Button(onClick = {
        val inputs = countedMap.mapNotNull { (pid, qtyStr) ->
          val m = MoneyMath.parseNonNegativeQuantityToMilli(qtyStr) ?: return@mapNotNull null
          StocktakeLineInput(pid, m)
        }
        onSubmit(title, inputs, notes)
      }) { Text("اعتماد الجرد") }
    },
    dismissButton = { TextButton(onClick = onDismiss) { Text("إلغاء") } },
  )
}

@Composable
private fun ProductHistoryDialog(
  product: Product,
  viewModel: CatalogAndTradingViewModel,
  onDismiss: () -> Unit,
) {
  val priceHistory by viewModel.observePriceHistory(product.id).collectAsStateWithLifecycle(emptyList())
  val movements by viewModel.observeStockMovements(product.id).collectAsStateWithLifecycle(emptyList())
  val sdf = remember { SimpleDateFormat("MM/dd HH:mm", Locale.US) }

  AlertDialog(
    onDismissRequest = onDismiss,
    title = { Text("سجل: ${product.name}") },
    text = {
      Column(
        modifier = Modifier.height(340.dp).verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(8.dp),
      ) {
        Text("سجل الأسعار السابقة:", style = MaterialTheme.typography.titleSmall)
        if (priceHistory.isEmpty()) {
          Text("لا توجد تغييرات سعرية مسجلة.", style = MaterialTheme.typography.bodySmall)
        } else {
          priceHistory.forEach { ph ->
            Text(
              "${sdf.format(Date(ph.changedAt))}: بيع ${MoneyMath.formatMoney(ph.oldSellPriceMinor)} -> ${MoneyMath.formatMoney(ph.newSellPriceMinor)} (${ph.reason})",
              style = MaterialTheme.typography.bodySmall,
            )
          }
        }
        Spacer(Modifier.height(6.dp))
        Text("حركة المخزون:", style = MaterialTheme.typography.titleSmall)
        if (movements.isEmpty()) {
          Text("لا توجد حركات مخزنية.", style = MaterialTheme.typography.bodySmall)
        } else {
          movements.forEach { mv ->
            Text(
              "${sdf.format(Date(mv.createdAt))} [${mv.movementType}]: ${MoneyMath.formatQuantity(mv.quantityDeltaMilli)} (الرصيد: ${MoneyMath.formatQuantity(mv.quantityAfterMilli)})",
              style = MaterialTheme.typography.bodySmall,
            )
          }
        }
      }
    },
    confirmButton = { OutlinedButton(onClick = onDismiss) { Text("إغلاق") } },
  )
}
