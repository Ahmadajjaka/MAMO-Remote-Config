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
import androidx.compose.material.icons.filled.Print
import androidx.compose.material.icons.filled.QrCodeScanner
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Share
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.local.entity.AppSettings
import com.example.data.local.entity.Customer
import com.example.data.local.entity.Product
import com.example.data.local.entity.SalesInvoice
import com.example.data.repository.InvoiceLineDraft
import com.example.data.repository.UserSession
import com.example.domain.accounting.MoneyMath
import com.example.printing.PdfInvoiceGenerator
import com.example.ui.components.BarcodeScannerDialog
import com.example.ui.components.ConfirmActionDialog
import com.example.ui.components.CurrencyToggleRow
import com.example.ui.theme.DebtCrimson
import com.example.ui.theme.ProfitEmerald
import com.example.ui.viewmodel.CatalogAndTradingViewModel
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private data class PosCartLine(
  val product: Product,
  val quantityStr: String,
  val unitPriceMinor: Long,
  val lineDiscountStr: String = "0",
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PosSaleScreen(
  session: UserSession,
  viewModel: CatalogAndTradingViewModel,
  appSettings: AppSettings?,
  snackbarHostState: SnackbarHostState,
) {
  val context = LocalContext.current
  val scope = rememberCoroutineScope()
  val searchQuery by viewModel.searchQuery.collectAsStateWithLifecycle()
  val suggestions by viewModel.searchSuggestions.collectAsStateWithLifecycle()
  val customers by viewModel.customers.collectAsStateWithLifecycle()
  val invoices by viewModel.salesInvoices.collectAsStateWithLifecycle()

  var selectedTab by remember { mutableIntStateOf(0) }
  val rate = appSettings?.exchangeRateScaled100 ?: 1_500_000L

  var currency by remember { mutableStateOf("SYP") }
  val cartLines = remember { mutableStateListOf<PosCartLine>() }
  var selectedCustomer by remember { mutableStateOf<Customer?>(null) }
  var discountInput by remember { mutableStateOf("0") }
  var paidInput by remember { mutableStateOf("") }
  var isCashFull by remember { mutableStateOf(true) }
  var notes by remember { mutableStateOf("") }

  var showScanner by remember { mutableStateOf(false) }
  var showQuickAddCustomer by remember { mutableStateOf(false) }
  var returnTargetInvoice by remember { mutableStateOf<SalesInvoice?>(null) }
  var customerMenuExpanded by remember { mutableStateOf(false) }

  fun addProductToCart(product: Product) {
    val idx = cartLines.indexOfFirst { it.product.id == product.id }
    val defaultUnitPrice = if (currency == "SYP") {
      product.sellPriceMinor
    } else {
      MoneyMath.sypMinorToUsdMinor(product.sellPriceMinor, rate)
    }
    if (idx >= 0) {
      val currentQty = MoneyMath.parseQuantityToMilli(cartLines[idx].quantityStr) ?: 1000L
      cartLines[idx] = cartLines[idx].copy(quantityStr = MoneyMath.formatQuantity(currentQty + 1000L))
    } else {
      cartLines += PosCartLine(product = product, quantityStr = "1", unitPriceMinor = defaultUnitPrice)
    }
    viewModel.updateSearchQuery("")
  }

  if (showScanner) {
    BarcodeScannerDialog(
      onBarcodeDetected = { code ->
        showScanner = false
        scope.launch {
          val found = viewModel.findByBarcode(code)
          if (found != null) {
            addProductToCart(found)
          } else {
            viewModel.updateSearchQuery(code)
            snackbarHostState.showSnackbar("لم يُعثر على باركود مطابق: $code")
          }
        }
      },
      onDismiss = { showScanner = false },
    )
  }

  if (showQuickAddCustomer) {
    QuickAddCustomerDialog(
      onDismiss = { showQuickAddCustomer = false },
      onSave = { name, phone, address ->
        viewModel.saveCustomer(Customer(name = name, phone = phone, address = address)) { res ->
          res.onSuccess { id ->
            showQuickAddCustomer = false
            scope.launch {
              val created = customers.firstOrNull { it.id == id }
              if (created != null) selectedCustomer = created
              snackbarHostState.showSnackbar("تمت إضافة العميل $name")
            }
          }.onFailure {
            scope.launch { snackbarHostState.showSnackbar(it.message ?: "تعذر حفظ العميل") }
          }
        }
      },
    )
  }

  returnTargetInvoice?.let { inv ->
    ConfirmActionDialog(
      title = "إرجاع / إلغاء الفاتورة ${inv.invoiceNumber}",
      message = "سيتم إعادة الكميات للمخزون وعكس ذمة العميل أو رد النقد للصندوق ضمن عملية موثقة. هل تريد التأكيد؟",
      confirmLabel = "تأكيد الإرجاع",
      onConfirm = {
        returnTargetInvoice = null
        viewModel.returnSalesInvoice(inv.id, "مرتجع مبيعات") { res ->
          scope.launch {
            res.onSuccess { snackbarHostState.showSnackbar("تم تسجيل المرتجع بنجاح") }
              .onFailure { snackbarHostState.showSnackbar(it.message ?: "فشل تنفيذ المرتجع") }
          }
        }
      },
      onDismiss = { returnTargetInvoice = null },
    )
  }

  Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
    Column(modifier = Modifier.widthIn(max = 1000.dp).fillMaxSize()) {
      PrimaryTabRow(selectedTabIndex = selectedTab) {
        Tab(selected = selectedTab == 0, onClick = { selectedTab = 0 }, text = { Text("فاتورة بيع جديدة") })
        Tab(selected = selectedTab == 1, onClick = { selectedTab = 1 }, text = { Text("سجل الفواتير (${invoices.size})") })
      }

      if (selectedTab == 0) {
        val subtotalMinor = cartLines.sumOf { line ->
          val qtyMilli = MoneyMath.parseQuantityToMilli(line.quantityStr) ?: 0L
          val discMinor = MoneyMath.parseAmountToMinor(line.lineDiscountStr) ?: 0L
          (MoneyMath.calculateLineSubtotalMinor(qtyMilli, line.unitPriceMinor) - discMinor).coerceAtLeast(0L)
        }
        val invoiceDiscountMinor = MoneyMath.parseAmountToMinor(discountInput) ?: 0L
        val netTotalMinor = (subtotalMinor - invoiceDiscountMinor).coerceAtLeast(0L)
        val paidMinor = if (isCashFull) netTotalMinor else (MoneyMath.parseAmountToMinor(paidInput) ?: 0L).coerceIn(0L, netTotalMinor)
        val remainingMinor = (netTotalMinor - paidMinor).coerceAtLeast(0L)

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
                    val converted = if (newCur == "SYP") p.sellPriceMinor else MoneyMath.sypMinorToUsdMinor(p.sellPriceMinor, rate)
                    cartLines[i] = cartLines[i].copy(unitPriceMinor = converted)
                  }
                }
              },
              exchangeRateScaled100 = rate,
            )
          }

          // Search + Barcode Scanner
          item {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
              OutlinedTextField(
                value = searchQuery,
                onValueChange = viewModel::updateSearchQuery,
                label = { Text("بحث سريع بالاسم أو SKU أو الباركود") },
                leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
                singleLine = true,
                modifier = Modifier.weight(1f).testTag("pos_product_search"),
              )
              IconButton(
                onClick = { showScanner = true },
                modifier = Modifier.testTag("pos_scan_barcode_btn"),
              ) {
                Icon(Icons.Default.QrCodeScanner, contentDescription = "مسح باركود")
              }
            }
          }

          if (searchQuery.isNotBlank()) {
            items(suggestions.take(6), key = { it.id }) { prod ->
              Card(
                modifier = Modifier
                  .fillMaxWidth()
                  .clickable { addProductToCart(prod) }
                  .testTag("pos_suggest_${prod.id}"),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f)),
              ) {
                Row(
                  modifier = Modifier.padding(10.dp).fillMaxWidth(),
                  horizontalArrangement = Arrangement.SpaceBetween,
                  verticalAlignment = Alignment.CenterVertically,
                ) {
                  Column(modifier = Modifier.weight(1f)) {
                    Text(prod.name, style = MaterialTheme.typography.titleSmall)
                    Text("SKU: ${prod.sku} | متوفر: ${MoneyMath.formatQuantity(prod.quantityMilli)} ${prod.unit}", style = MaterialTheme.typography.bodySmall)
                  }
                  Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    val displayPrice = if (currency == "SYP") prod.sellPriceMinor else MoneyMath.sypMinorToUsdMinor(prod.sellPriceMinor, rate)
                    Text(MoneyMath.formatMoney(displayPrice, currency), style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
                    Icon(Icons.Default.Add, contentDescription = "إضافة")
                  }
                }
              }
            }
          }

          // Cart Lines
          items(cartLines, key = { it.product.id }) { line ->
            val lineIndex = cartLines.indexOfFirst { it.product.id == line.product.id }
            Card(
              shape = MaterialTheme.shapes.medium,
              colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
              border = androidx.compose.foundation.BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.35f)),
            ) {
              Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                  Column(modifier = Modifier.weight(1f)) {
                    Text(line.product.name, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                    Text("متاح: ${MoneyMath.formatQuantity(line.product.quantityMilli)} ${line.product.unit}", style = MaterialTheme.typography.labelSmall)
                  }
                  IconButton(onClick = { if (lineIndex >= 0) cartLines.removeAt(lineIndex) }) {
                    Icon(Icons.Default.Delete, contentDescription = "حذف الصنف", tint = DebtCrimson)
                  }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                  OutlinedTextField(
                    value = line.quantityStr,
                    onValueChange = { v -> if (lineIndex >= 0) cartLines[lineIndex] = line.copy(quantityStr = v) },
                    label = { Text("الكمية") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    singleLine = true,
                    modifier = Modifier.weight(1f),
                  )
                  OutlinedTextField(
                    value = MoneyMath.formatPlainAmount(line.unitPriceMinor),
                    onValueChange = { v ->
                      val parsed = MoneyMath.parseAmountToMinor(v)
                      if (parsed != null && lineIndex >= 0) cartLines[lineIndex] = line.copy(unitPriceMinor = parsed)
                    },
                    label = { Text("السعر ($currency)") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    singleLine = true,
                    modifier = Modifier.weight(1f),
                  )
                }
              }
            }
          }

          // Customer Selection + Quick Add
          item {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
              ExposedDropdownMenuBox(
                expanded = customerMenuExpanded,
                onExpandedChange = { customerMenuExpanded = it },
                modifier = Modifier.weight(1f),
              ) {
                OutlinedTextField(
                  value = selectedCustomer?.name ?: "زبون نقدي عام",
                  onValueChange = {},
                  readOnly = true,
                  label = { Text("العميل") },
                  trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = customerMenuExpanded) },
                  modifier = Modifier.menuAnchor(MenuAnchorType.PrimaryNotEditable).fillMaxWidth(),
                )
                ExposedDropdownMenu(
                  expanded = customerMenuExpanded,
                  onDismissRequest = { customerMenuExpanded = false },
                ) {
                  DropdownMenuItem(
                    text = { Text("زبون نقدي عام") },
                    onClick = { selectedCustomer = null; customerMenuExpanded = false },
                  )
                  customers.forEach { c ->
                    DropdownMenuItem(
                      text = { Text("${c.name} (${MoneyMath.formatMoney(c.balanceSypMinor)})") },
                      onClick = { selectedCustomer = c; customerMenuExpanded = false },
                    )
                  }
                }
              }
              IconButton(
                onClick = { showQuickAddCustomer = true },
                modifier = Modifier.testTag("pos_quick_add_customer_btn"),
              ) {
                Icon(Icons.Default.PersonAdd, contentDescription = "إضافة عميل سريع")
              }
            }
          }

          // Totals, Discount & Payment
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
                    label = { Text("خصم الفاتورة ($currency)") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    singleLine = true,
                    modifier = Modifier.weight(1f),
                  )
                  OutlinedTextField(
                    value = if (isCashFull) MoneyMath.formatPlainAmount(netTotalMinor) else paidInput,
                    onValueChange = {
                      isCashFull = false
                      paidInput = it
                    },
                    label = { Text("المبلغ المدفوع ($currency)") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    singleLine = true,
                    modifier = Modifier.weight(1f),
                  )
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                  OutlinedButton(onClick = { isCashFull = true }) { Text("نقدي كامل") }
                  OutlinedButton(onClick = { isCashFull = false; paidInput = "0" }) { Text("آجل بالكامل") }
                }
                OutlinedTextField(
                  value = notes,
                  onValueChange = { notes = it },
                  label = { Text("ملاحظات الفاتورة") },
                  singleLine = true,
                  modifier = Modifier.fillMaxWidth(),
                )
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                  Text("الإجمالي الصافي:", style = MaterialTheme.typography.titleMedium)
                  Text(MoneyMath.formatMoney(netTotalMinor, currency), style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary)
                }
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                  Text("المتبقي ذمة على العميل:", style = MaterialTheme.typography.bodyMedium)
                  Text(
                    MoneyMath.formatMoney(remainingMinor, currency),
                    style = MaterialTheme.typography.titleSmall,
                    color = if (remainingMinor > 0L) DebtCrimson else ProfitEmerald,
                  )
                }
                Button(
                  onClick = {
                    val drafts = cartLines.mapNotNull { line ->
                      val qty = MoneyMath.parseQuantityToMilli(line.quantityStr) ?: return@mapNotNull null
                      val disc = MoneyMath.parseAmountToMinor(line.lineDiscountStr) ?: 0L
                      InvoiceLineDraft(line.product.id, qty, line.unitPriceMinor, disc)
                    }
                    viewModel.createSalesInvoice(
                      customerId = selectedCustomer?.id,
                      currency = currency,
                      exchangeRateScaled100 = rate,
                      lines = drafts,
                      discountMinor = invoiceDiscountMinor,
                      paidMinor = paidMinor,
                      notes = notes,
                    ) { res ->
                      scope.launch {
                        res.onSuccess {
                          cartLines.clear()
                          discountInput = "0"
                          paidInput = ""
                          isCashFull = true
                          notes = ""
                          snackbarHostState.showSnackbar("تم حفظ فاتورة البيع وتحديث المخزون والصندوق بنجاح")
                        }.onFailure {
                          snackbarHostState.showSnackbar(it.message ?: "تعذر حفظ الفاتورة")
                        }
                      }
                    }
                  },
                  enabled = cartLines.isNotEmpty() && session.permissions.canCreateSale,
                  modifier = Modifier.fillMaxWidth().height(50.dp).testTag("pos_save_invoice_btn"),
                ) {
                  Text("اعتماد وحفظ الفاتورة")
                }
              }
            }
          }
          item { Spacer(Modifier.height(16.dp)) }
        }
      } else {
        // Sales Invoice History
        val sdf = remember { SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.US) }
        LazyColumn(
          modifier = Modifier.fillMaxSize().padding(14.dp),
          verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
          items(invoices, key = { it.id }) { inv ->
            val custName = customers.firstOrNull { it.id == inv.customerId }?.name
            Card(
              shape = MaterialTheme.shapes.medium,
              colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
              border = androidx.compose.foundation.BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.35f)),
            ) {
              Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                  Text(inv.invoiceNumber, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                  Text(
                    text = if (inv.isReturn) "مرتجع" else if (inv.status == "RETURNED") "مرجعة" else inv.paymentType,
                    style = MaterialTheme.typography.labelMedium,
                    color = if (inv.isReturn || inv.status == "RETURNED") DebtCrimson else ProfitEmerald,
                  )
                }
                Text("العميل: ${custName ?: "زبون نقدي"} | ${sdf.format(Date(inv.createdAt))}", style = MaterialTheme.typography.bodySmall)
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                  Text("الإجمالي: ${MoneyMath.formatMoney(inv.totalMinor, inv.currency)}", style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold)
                  Text("المدفوع: ${MoneyMath.formatMoney(inv.paidMinor, inv.currency)}", style = MaterialTheme.typography.bodySmall)
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                  OutlinedButton(onClick = {
                    scope.launch {
                      val items = viewModel.getSalesInvoiceItems(inv.id)
                      val pdf = PdfInvoiceGenerator.generateSalesInvoicePdf(context, inv, items, custName)
                      PdfInvoiceGenerator.printPdf(context, pdf, inv.invoiceNumber)
                    }
                  }) {
                    Icon(Icons.Default.Print, contentDescription = "طباعة")
                    Text(" طباعة PDF")
                  }
                  OutlinedButton(onClick = {
                    scope.launch {
                      val items = viewModel.getSalesInvoiceItems(inv.id)
                      val pdf = PdfInvoiceGenerator.generateSalesInvoicePdf(context, inv, items, custName)
                      PdfInvoiceGenerator.sharePdf(context, pdf, "فاتورة ${inv.invoiceNumber}")
                    }
                  }) {
                    Icon(Icons.Default.Share, contentDescription = "مشاركة")
                    Text(" مشاركة")
                  }
                  if (inv.status == "COMPLETED" && !inv.isReturn && session.permissions.canEditCancelSale) {
                    IconButton(onClick = { returnTargetInvoice = inv }) {
                      Icon(Icons.AutoMirrored.Filled.AssignmentReturn, contentDescription = "مرتجع فاتورة", tint = DebtCrimson)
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
}

@Composable
private fun QuickAddCustomerDialog(
  onDismiss: () -> Unit,
  onSave: (name: String, phone: String, address: String) -> Unit,
) {
  var name by remember { mutableStateOf("") }
  var phone by remember { mutableStateOf("") }
  var address by remember { mutableStateOf("") }
  AlertDialog(
    onDismissRequest = onDismiss,
    title = { Text("إضافة عميل جديد") },
    text = {
      Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        OutlinedTextField(value = name, onValueChange = { name = it }, label = { Text("اسم العميل *") }, singleLine = true)
        OutlinedTextField(value = phone, onValueChange = { phone = it }, label = { Text("رقم الهاتف") }, singleLine = true)
        OutlinedTextField(value = address, onValueChange = { address = it }, label = { Text("العنوان") }, singleLine = true)
      }
    },
    confirmButton = {
      Button(onClick = { onSave(name, phone, address) }, enabled = name.isNotBlank()) { Text("حفظ") }
    },
    dismissButton = { TextButton(onClick = onDismiss) { Text("إلغاء") } },
  )
}
