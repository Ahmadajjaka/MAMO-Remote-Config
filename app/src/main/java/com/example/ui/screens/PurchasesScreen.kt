package com.example.ui.screens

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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.AssignmentReturn
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.PersonAdd
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.ExposedDropdownMenuDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.MenuAnchorType
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.PrimaryTabRow
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.local.entity.AppSettings
import com.example.data.local.entity.Product
import com.example.data.local.entity.PurchaseInvoice
import com.example.data.local.entity.Supplier
import com.example.data.repository.InvoiceLineDraft
import com.example.data.repository.UserSession
import com.example.domain.accounting.MoneyMath
import com.example.ui.components.ConfirmActionDialog
import com.example.ui.components.CurrencyToggleRow
import com.example.ui.theme.DebtCrimson
import com.example.ui.theme.ProfitEmerald
import com.example.ui.viewmodel.CatalogAndTradingViewModel
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private data class PurchaseCartLine(
  val product: Product,
  val quantityStr: String,
  val unitCostMinor: Long,
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PurchasesScreen(
  session: UserSession,
  viewModel: CatalogAndTradingViewModel,
  appSettings: AppSettings?,
  snackbarHostState: SnackbarHostState,
) {
  val scope = rememberCoroutineScope()
  val products by viewModel.products.collectAsStateWithLifecycle()
  val suppliers by viewModel.suppliers.collectAsStateWithLifecycle()
  val purchases by viewModel.purchaseInvoices.collectAsStateWithLifecycle()

  val rate = appSettings?.exchangeRateScaled100 ?: 1_500_000L
  var selectedTab by remember { mutableIntStateOf(0) }
  var currency by remember { mutableStateOf("SYP") }
  var searchQuery by remember { mutableStateOf("") }
  val cartLines = remember { mutableStateListOf<PurchaseCartLine>() }
  var selectedSupplier by remember { mutableStateOf<Supplier?>(null) }
  var supplierMenuExpanded by remember { mutableStateOf(false) }
  var discountInput by remember { mutableStateOf("0") }
  var additionalCostInput by remember { mutableStateOf("0") }
  var paidInput by remember { mutableStateOf("") }
  var isPaidFull by remember { mutableStateOf(true) }
  var dueDaysInput by remember { mutableStateOf("30") }
  var notes by remember { mutableStateOf("") }

  var showAddSupplier by remember { mutableStateOf(false) }
  var returnTarget by remember { mutableStateOf<PurchaseInvoice?>(null) }

  val suggestions = remember(products, searchQuery) {
    val q = searchQuery.trim()
    if (q.isEmpty()) emptyList()
    else products.filter { it.name.contains(q, true) || it.sku.contains(q, true) || (it.barcode?.contains(q, true) == true) }.take(6)
  }

  if (showAddSupplier) {
    QuickAddSupplierDialog(
      onDismiss = { showAddSupplier = false },
      onSave = { name, phone, address ->
        viewModel.saveSupplier(Supplier(name = name, phone = phone, address = address)) { res ->
          scope.launch {
            res.onSuccess {
              showAddSupplier = false
              snackbarHostState.showSnackbar("تمت إضافة المورد $name")
            }.onFailure { snackbarHostState.showSnackbar(it.message ?: "تعذر حفظ المورد") }
          }
        }
      },
    )
  }

  returnTarget?.let { inv ->
    ConfirmActionDialog(
      title = "مرتجع مشتريات ${inv.invoiceNumber}",
      message = "سيتم خصم الكميات من المخزون وعكس المتوسط المرجح للتكلفة وذمة المورد. هل تريد المتابعة؟",
      confirmLabel = "اعتماد المرتجع",
      onConfirm = {
        returnTarget = null
        viewModel.returnPurchaseInvoice(inv.id, "مرتجع مشتريات") { res ->
          scope.launch {
            res.onSuccess { snackbarHostState.showSnackbar("تم تسجيل مرتجع المشتريات بنجاح") }
              .onFailure { snackbarHostState.showSnackbar(it.message ?: "تعذر تسجيل المرتجع") }
          }
        }
      },
      onDismiss = { returnTarget = null },
    )
  }

  Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
    Column(modifier = Modifier.widthIn(max = 1000.dp).fillMaxSize()) {
      PrimaryTabRow(selectedTabIndex = selectedTab) {
        Tab(selected = selectedTab == 0, onClick = { selectedTab = 0 }, text = { Text("فاتورة شراء جديدة") })
        Tab(selected = selectedTab == 1, onClick = { selectedTab = 1 }, text = { Text("سجل المشتريات (${purchases.size})") })
      }

      if (selectedTab == 0) {
        val subtotalMinor = cartLines.sumOf { line ->
          val q = MoneyMath.parseQuantityToMilli(line.quantityStr) ?: 0L
          MoneyMath.calculateLineSubtotalMinor(q, line.unitCostMinor)
        }
        val discMinor = MoneyMath.parseAmountToMinor(discountInput) ?: 0L
        val addCostMinor = MoneyMath.parseAmountToMinor(additionalCostInput) ?: 0L
        val totalMinor = (subtotalMinor - discMinor).coerceAtLeast(0L) + addCostMinor
        val paidMinor = if (isPaidFull) totalMinor else (MoneyMath.parseAmountToMinor(paidInput) ?: 0L).coerceIn(0L, totalMinor)
        val remainingMinor = (totalMinor - paidMinor).coerceAtLeast(0L)

        LazyColumn(
          modifier = Modifier.fillMaxSize().padding(14.dp),
          verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
          item {
            CurrencyToggleRow(
              selectedCurrency = currency,
              onSelectCurrency = { newCur ->
                if (newCur != currency) {
                  currency = newCur
                  for (i in cartLines.indices) {
                    val p = cartLines[i].product
                    val converted = if (newCur == "SYP") p.buyPriceMinor else MoneyMath.sypMinorToUsdMinor(p.buyPriceMinor, rate)
                    cartLines[i] = cartLines[i].copy(unitCostMinor = converted)
                  }
                }
              },
              exchangeRateScaled100 = rate,
            )
          }

          item {
            OutlinedTextField(
              value = searchQuery,
              onValueChange = { searchQuery = it },
              label = { Text("ابحث عن منتج لإضافته لفاتورة الشراء") },
              leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
              singleLine = true,
              modifier = Modifier.fillMaxWidth().testTag("purchase_product_search"),
            )
          }

          items(suggestions, key = { it.id }) { prod ->
            Card(
              modifier = Modifier.fillMaxWidth().clickable {
                val unitCost = if (currency == "SYP") prod.buyPriceMinor else MoneyMath.sypMinorToUsdMinor(prod.buyPriceMinor, rate)
                val idx = cartLines.indexOfFirst { it.product.id == prod.id }
                if (idx >= 0) {
                  val curQ = MoneyMath.parseQuantityToMilli(cartLines[idx].quantityStr) ?: 1000L
                  cartLines[idx] = cartLines[idx].copy(quantityStr = MoneyMath.formatQuantity(curQ + 1000L))
                } else {
                  cartLines += PurchaseCartLine(prod, "1", unitCost)
                }
                searchQuery = ""
              },
              colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f)),
            ) {
              Row(modifier = Modifier.padding(10.dp).fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Text("${prod.name} (${prod.sku})", style = MaterialTheme.typography.titleSmall)
                Icon(Icons.Default.Add, contentDescription = "إضافة")
              }
            }
          }

          items(cartLines, key = { it.product.id }) { line ->
            val idx = cartLines.indexOfFirst { it.product.id == line.product.id }
            Card(
              shape = MaterialTheme.shapes.medium,
              colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
              border = androidx.compose.foundation.BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.35f)),
            ) {
              Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                  Text(line.product.name, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                  IconButton(onClick = { if (idx >= 0) cartLines.removeAt(idx) }) {
                    Icon(Icons.Default.Delete, contentDescription = "حذف", tint = DebtCrimson)
                  }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                  OutlinedTextField(
                    value = line.quantityStr,
                    onValueChange = { v -> if (idx >= 0) cartLines[idx] = line.copy(quantityStr = v) },
                    label = { Text("الكمية المشتراة") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    singleLine = true,
                    modifier = Modifier.weight(1f),
                  )
                  OutlinedTextField(
                    value = MoneyMath.formatPlainAmount(line.unitCostMinor),
                    onValueChange = { v ->
                      val p = MoneyMath.parseAmountToMinor(v)
                      if (p != null && idx >= 0) cartLines[idx] = line.copy(unitCostMinor = p)
                    },
                    label = { Text("سعر الشراء ($currency)") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    singleLine = true,
                    modifier = Modifier.weight(1f),
                  )
                }
              }
            }
          }

          item {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
              ExposedDropdownMenuBox(
                expanded = supplierMenuExpanded,
                onExpandedChange = { supplierMenuExpanded = it },
                modifier = Modifier.weight(1f),
              ) {
                OutlinedTextField(
                  value = selectedSupplier?.name ?: "مورد نقدي مباشر",
                  onValueChange = {},
                  readOnly = true,
                  label = { Text("المورد") },
                  trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = supplierMenuExpanded) },
                  modifier = Modifier.menuAnchor(MenuAnchorType.PrimaryNotEditable).fillMaxWidth(),
                )
                ExposedDropdownMenu(expanded = supplierMenuExpanded, onDismissRequest = { supplierMenuExpanded = false }) {
                  DropdownMenuItem(text = { Text("مورد نقدي مباشر") }, onClick = { selectedSupplier = null; supplierMenuExpanded = false })
                  suppliers.forEach { s ->
                    DropdownMenuItem(text = { Text("${s.name} (${MoneyMath.formatMoney(s.balanceSypMinor)})") }, onClick = { selectedSupplier = s; supplierMenuExpanded = false })
                  }
                }
              }
              IconButton(onClick = { showAddSupplier = true }) {
                Icon(Icons.Default.PersonAdd, contentDescription = "إضافة مورد")
              }
            }
          }

          item {
            Card(
              shape = MaterialTheme.shapes.large,
              colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
              border = androidx.compose.foundation.BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.35f)),
            ) {
              Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                  OutlinedTextField(
                    value = discountInput,
                    onValueChange = { discountInput = it },
                    label = { Text("الخصم ($currency)") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    singleLine = true,
                    modifier = Modifier.weight(1f),
                  )
                  OutlinedTextField(
                    value = additionalCostInput,
                    onValueChange = { additionalCostInput = it },
                    label = { Text("مصاريف نقل/شحن ($currency)") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    singleLine = true,
                    modifier = Modifier.weight(1f),
                  )
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                  OutlinedTextField(
                    value = if (isPaidFull) MoneyMath.formatPlainAmount(totalMinor) else paidInput,
                    onValueChange = { isPaidFull = false; paidInput = it },
                    label = { Text("المدفوع ($currency)") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    singleLine = true,
                    modifier = Modifier.weight(1f),
                  )
                  OutlinedTextField(
                    value = dueDaysInput,
                    onValueChange = { dueDaysInput = it },
                    label = { Text("أجل الاستحقاق (أيام)") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    singleLine = true,
                    modifier = Modifier.weight(1f),
                  )
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                  OutlinedButton(onClick = { isPaidFull = true }) { Text("مدفوع بالكامل") }
                  OutlinedButton(onClick = { isPaidFull = false; paidInput = "0" }) { Text("آجل بالكامل") }
                }
                OutlinedTextField(value = notes, onValueChange = { notes = it }, label = { Text("ملاحظات") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                  Text("التكلفة الفعلية الإجمالية:", style = MaterialTheme.typography.titleMedium)
                  Text(MoneyMath.formatMoney(totalMinor, currency), style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary)
                }
                Text("المتبقي للمورد: ${MoneyMath.formatMoney(remainingMinor, currency)}", style = MaterialTheme.typography.bodyMedium, color = if (remainingMinor > 0L) DebtCrimson else ProfitEmerald)
                Button(
                  onClick = {
                    val drafts = cartLines.mapNotNull { l ->
                      val q = MoneyMath.parseQuantityToMilli(l.quantityStr) ?: return@mapNotNull null
                      InvoiceLineDraft(l.product.id, q, l.unitCostMinor)
                    }
                    val dueDays = dueDaysInput.toLongOrNull() ?: 30L
                    val dueMillis = if (remainingMinor > 0L) System.currentTimeMillis() + dueDays * 24 * 60 * 60 * 1000L else null
                    viewModel.createPurchaseInvoice(
                      supplierId = selectedSupplier?.id,
                      currency = currency,
                      exchangeRateScaled100 = rate,
                      lines = drafts,
                      discountMinor = discMinor,
                      additionalCostMinor = addCostMinor,
                      paidMinor = paidMinor,
                      dueDate = dueMillis,
                      notes = notes,
                    ) { res ->
                      scope.launch {
                        res.onSuccess {
                          cartLines.clear()
                          discountInput = "0"
                          additionalCostInput = "0"
                          paidInput = ""
                          isPaidFull = true
                          notes = ""
                          snackbarHostState.showSnackbar("تم حفظ فاتورة الشراء وتحديث المتوسط المرجح للتكلفة والمخزون")
                        }.onFailure { snackbarHostState.showSnackbar(it.message ?: "تعذر حفظ فاتورة الشراء") }
                      }
                    }
                  },
                  enabled = cartLines.isNotEmpty() && session.permissions.canCreatePurchase,
                  modifier = Modifier.fillMaxWidth().height(50.dp).testTag("purchase_save_btn"),
                ) {
                  Text("اعتماد فاتورة الشراء")
                }
              }
            }
          }
          item { Spacer(Modifier.height(16.dp)) }
        }
      } else {
        val sdf = remember { SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.US) }
        LazyColumn(
          modifier = Modifier.fillMaxSize().padding(14.dp),
          verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
          items(purchases, key = { it.id }) { inv ->
            val supName = suppliers.firstOrNull { it.id == inv.supplierId }?.name
            Card(
              shape = MaterialTheme.shapes.medium,
              colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
              border = androidx.compose.foundation.BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.35f)),
            ) {
              Row(
                modifier = Modifier.fillMaxWidth().padding(14.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
              ) {
                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                  Text(inv.invoiceNumber, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                  Text("المورد: ${supName ?: "شراء نقدي"} | ${sdf.format(Date(inv.createdAt))}", style = MaterialTheme.typography.bodySmall)
                  Text("الإجمالي: ${MoneyMath.formatMoney(inv.totalMinor, inv.currency)} | متبقي: ${MoneyMath.formatMoney(inv.remainingMinor, inv.currency)}", style = MaterialTheme.typography.bodyMedium)
                }
                if (inv.status == "COMPLETED" && !inv.isReturn && session.permissions.canEditCancelSale) {
                  IconButton(onClick = { returnTarget = inv }) {
                    Icon(Icons.AutoMirrored.Filled.AssignmentReturn, contentDescription = "مرتجع شراء", tint = DebtCrimson)
                  }
                }
              }
            }
          }
        }
      }
    }
  }
}

@Composable
private fun QuickAddSupplierDialog(
  onDismiss: () -> Unit,
  onSave: (String, String, String) -> Unit,
) {
  var name by remember { mutableStateOf("") }
  var phone by remember { mutableStateOf("") }
  var address by remember { mutableStateOf("") }
  AlertDialog(
    onDismissRequest = onDismiss,
    title = { Text("إضافة مورد جديد") },
    text = {
      Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        OutlinedTextField(value = name, onValueChange = { name = it }, label = { Text("اسم المورد *") }, singleLine = true)
        OutlinedTextField(value = phone, onValueChange = { phone = it }, label = { Text("الهاتف") }, singleLine = true)
        OutlinedTextField(value = address, onValueChange = { address = it }, label = { Text("العنوان") }, singleLine = true)
      }
    },
    confirmButton = { Button(onClick = { onSave(name, phone, address) }, enabled = name.isNotBlank()) { Text("حفظ") } },
    dismissButton = { TextButton(onClick = onDismiss) { Text("إلغاء") } },
  )
}
