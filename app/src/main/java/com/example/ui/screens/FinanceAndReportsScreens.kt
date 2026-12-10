package com.example.ui.screens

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
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AccountBalanceWallet
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Archive
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.ExposedDropdownMenuDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.MenuAnchorType
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.PrimaryTabRow
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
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
import com.example.data.repository.UserSession
import com.example.domain.accounting.MoneyMath
import com.example.ui.components.CurrencyToggleRow
import com.example.ui.theme.DebtCrimson
import com.example.ui.theme.ProfitEmerald
import com.example.ui.viewmodel.FinanceAndAdminViewModel
import com.example.ui.viewmodel.ReportPeriod
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private val expenseCategories = listOf(
  "SALARIES" to "رواتب",
  "RENT" to "إيجار",
  "ELECTRICITY" to "كهرباء",
  "TRANSPORT" to "نقل",
  "MAINTENANCE" to "صيانة",
  "MISC" to "مصاريف متنوعة",
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun FinanceScreen(
  session: UserSession,
  viewModel: FinanceAndAdminViewModel,
  appSettings: AppSettings?,
  snackbarHostState: SnackbarHostState,
) {
  val scope = rememberCoroutineScope()
  val expenses by viewModel.expenses.collectAsStateWithLifecycle()
  val withdrawals by viewModel.ownerWithdrawals.collectAsStateWithLifecycle()
  val cashTxs by viewModel.cashTransactions.collectAsStateWithLifecycle()
  val cashBalance by viewModel.cashBalance.collectAsStateWithLifecycle()
  val rate = appSettings?.exchangeRateScaled100 ?: 1_500_000L

  var selectedTab by remember { mutableIntStateOf(0) } // 0=Cash Drawer, 1=Expenses, 2=Owner Withdrawals
  var showAddExpense by remember { mutableStateOf(false) }
  var showAddWithdrawal by remember { mutableStateOf(false) }
  var showCashAdjust by remember { mutableStateOf(false) }

  if (showAddExpense) {
    AddExpenseDialog(
      exchangeRateScaled100 = rate,
      onDismiss = { showAddExpense = false },
      onSubmit = { cat, title, currency, amountMinor, notes ->
        viewModel.recordExpense(cat, title, currency, rate, amountMinor, notes) { res ->
          scope.launch {
            res.onSuccess {
              showAddExpense = false
              snackbarHostState.showSnackbar("تم تسجيل المصروف التشغيلي وتحديث الصندوق")
            }.onFailure { snackbarHostState.showSnackbar(it.message ?: "فشل تسجيل المصروف") }
          }
        }
      },
    )
  }

  if (showAddWithdrawal) {
    AddWithdrawalDialog(
      defaultOwner = appSettings?.managerName ?: "أحمد نوار المامو",
      exchangeRateScaled100 = rate,
      onDismiss = { showAddWithdrawal = false },
      onSubmit = { owner, currency, amountMinor, reason ->
        viewModel.recordWithdrawal(owner, currency, rate, amountMinor, reason) { res ->
          scope.launch {
            res.onSuccess {
              showAddWithdrawal = false
              snackbarHostState.showSnackbar("تم تسجيل سحب المالك بصورة منفصلة عن المصروفات")
            }.onFailure { snackbarHostState.showSnackbar(it.message ?: "فشل تسجيل السحب") }
          }
        }
      },
    )
  }

  if (showCashAdjust) {
    CashAdjustmentDialog(
      exchangeRateScaled100 = rate,
      onDismiss = { showCashAdjust = false },
      onSubmit = { direction, currency, amountMinor, reason ->
        viewModel.recordCashAdjustment(direction, currency, rate, amountMinor, reason) { res ->
          scope.launch {
            res.onSuccess {
              showCashAdjust = false
              snackbarHostState.showSnackbar("تم توثيق تسوية الصندوق بنجاح")
            }.onFailure { snackbarHostState.showSnackbar(it.message ?: "فشل التسوية") }
          }
        }
      },
    )
  }

  Scaffold(
    floatingActionButton = {
      when {
        selectedTab == 0 && session.permissions.canAdjustCash -> {
          FloatingActionButton(onClick = { showCashAdjust = true }, modifier = Modifier.testTag("cash_adjust_fab")) {
            Icon(Icons.Default.AccountBalanceWallet, contentDescription = "تسوية صندوق موثقة")
          }
        }
        selectedTab == 1 && session.permissions.canManageExpenses -> {
          FloatingActionButton(onClick = { showAddExpense = true }, modifier = Modifier.testTag("add_expense_fab")) {
            Icon(Icons.Default.Add, contentDescription = "إضافة مصروف")
          }
        }
        selectedTab == 2 && session.permissions.canManageWithdrawals -> {
          FloatingActionButton(onClick = { showAddWithdrawal = true }, modifier = Modifier.testTag("add_withdrawal_fab")) {
            Icon(Icons.Default.Add, contentDescription = "إضافة سحب مالك")
          }
        }
      }
    },
  ) { innerPadding ->
    Box(modifier = Modifier.fillMaxSize().padding(innerPadding), contentAlignment = Alignment.TopCenter) {
      Column(modifier = Modifier.widthIn(max = 1000.dp).fillMaxSize()) {
        // Cash Drawer Summary Strip
        Card(
          modifier = Modifier.fillMaxWidth().padding(14.dp),
          shape = MaterialTheme.shapes.large,
          colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f)),
        ) {
          Row(
            modifier = Modifier.fillMaxWidth().padding(16.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
          ) {
            Column {
              Text("رصيد الصندوق النقدي الحالي", style = MaterialTheme.typography.labelLarge)
              Text(MoneyMath.formatMoney(cashBalance), style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary)
            }
            Text("المعادل: ${MoneyMath.formatMoney(MoneyMath.sypMinorToUsdMinor(cashBalance, rate), "USD")}", style = MaterialTheme.typography.bodyMedium)
          }
        }

        PrimaryTabRow(selectedTabIndex = selectedTab) {
          Tab(selected = selectedTab == 0, onClick = { selectedTab = 0 }, text = { Text("حركة الصندوق") })
          Tab(selected = selectedTab == 1, onClick = { selectedTab = 1 }, text = { Text("المصروفات (${expenses.size})") })
          Tab(selected = selectedTab == 2, onClick = { selectedTab = 2 }, text = { Text("سحوبات المالك (${withdrawals.size})") })
        }

        val sdf = remember { SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.US) }
        LazyColumn(
          modifier = Modifier.fillMaxSize().padding(14.dp),
          verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
          when (selectedTab) {
            0 -> {
              items(cashTxs, key = { it.id }) { tx ->
                Card(
                  shape = MaterialTheme.shapes.medium,
                  colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                  border = androidx.compose.foundation.BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.35f)),
                ) {
                  Row(modifier = Modifier.fillMaxWidth().padding(12.dp), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Column(modifier = Modifier.weight(1f)) {
                      Text(tx.description, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold)
                      Text("${sdf.format(Date(tx.createdAt))} | الرصيد بعد: ${MoneyMath.formatMoney(tx.balanceAfterSypMinor)}", style = MaterialTheme.typography.labelSmall)
                    }
                    Text(
                      (if (tx.direction == "IN") "+ " else "- ") + MoneyMath.formatMoney(tx.amountMinor, tx.currency),
                      style = MaterialTheme.typography.labelLarge,
                      color = if (tx.direction == "IN") ProfitEmerald else DebtCrimson,
                    )
                  }
                }
              }
            }
            1 -> {
              items(expenses, key = { it.id }) { exp ->
                val catLabel = expenseCategories.firstOrNull { it.first == exp.category }?.second ?: exp.category
                Card(
                  shape = MaterialTheme.shapes.medium,
                  colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                  border = androidx.compose.foundation.BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.35f)),
                ) {
                  Row(modifier = Modifier.fillMaxWidth().padding(12.dp), horizontalArrangement = Arrangement.SpaceBetween) {
                    Column(modifier = Modifier.weight(1f)) {
                      Text("${exp.title} ($catLabel)", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                      Text(sdf.format(Date(exp.expenseDate)) + if (exp.notes.isNotBlank()) " — ${exp.notes}" else "", style = MaterialTheme.typography.bodySmall)
                    }
                    Text(MoneyMath.formatMoney(exp.amountMinor, exp.currency), style = MaterialTheme.typography.labelLarge, color = DebtCrimson)
                  }
                }
              }
            }
            2 -> {
              item {
                Text(
                  "ملاحظة محاسبية: سحوبات صاحب المتجر تُخصم من الصندوق وحقوق الملكية ولا تُخصم من صافي الربح التشغيلي.",
                  style = MaterialTheme.typography.bodySmall,
                  color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
              }
              items(withdrawals, key = { it.id }) { w ->
                Card(
                  shape = MaterialTheme.shapes.medium,
                  colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                  border = androidx.compose.foundation.BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.35f)),
                ) {
                  Row(modifier = Modifier.fillMaxWidth().padding(12.dp), horizontalArrangement = Arrangement.SpaceBetween) {
                    Column(modifier = Modifier.weight(1f)) {
                      Text("${w.ownerName}: ${w.reason}", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                      Text(sdf.format(Date(w.withdrawalDate)), style = MaterialTheme.typography.bodySmall)
                    }
                    Text(MoneyMath.formatMoney(w.amountMinor, w.currency), style = MaterialTheme.typography.labelLarge, color = DebtCrimson)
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

@Composable
fun ReportsScreen(
  viewModel: FinanceAndAdminViewModel,
  snackbarHostState: SnackbarHostState,
) {
  val scope = rememberCoroutineScope()
  val reportState by viewModel.reportState.collectAsStateWithLifecycle()
  val archives by viewModel.monthlyArchives.collectAsStateWithLifecycle()
  val s = reportState.currentSummary

  Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
    LazyColumn(
      modifier = Modifier.widthIn(max = 1000.dp).fillMaxSize().padding(14.dp),
      verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
      item {
        Text("التقارير المالية الذكية", style = MaterialTheme.typography.headlineSmall)
      }

      item {
        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
          items(ReportPeriod.entries) { period ->
            FilterChip(
              selected = reportState.period == period,
              onClick = { viewModel.refreshReports(period) },
              label = { Text(period.labelAr) },
            )
          }
          item {
            OutlinedButton(onClick = {
              viewModel.archiveCurrentMonth { res ->
                scope.launch {
                  res.onSuccess { snackbarHostState.showSnackbar("تمت أرشفة تقرير الشهر الحالي بنجاح") }
                    .onFailure { snackbarHostState.showSnackbar(it.message ?: "تعذر الأرشفة") }
                }
              }
            }) {
              Icon(Icons.Default.Archive, contentDescription = null)
              Text(" أرشفة الشهر")
            }
          }
        }
      }

      // Income Statement Card (Accounting Profit)
      item {
        ReportSectionCard(title = "قائمة الدخل والأرباح (${reportState.period.labelAr})") {
          ReportLine("إجمالي المبيعات (${s.salesInvoiceCount} فاتورة)", MoneyMath.formatMoney(s.totalSalesSypMinor))
          ReportLine("مرتجعات المبيعات", MoneyMath.formatMoney(s.salesReturnsSypMinor))
          ReportLine("صافي المبيعات", MoneyMath.formatMoney(s.netSalesSypMinor), bold = true)
          ReportLine("تكلفة البضاعة المباعة (COGS - متوسط مرجح)", MoneyMath.formatMoney(s.totalCogsSypMinor))
          ReportLine("إجمالي الربح (Gross Profit)", MoneyMath.formatMoney(s.grossProfitSypMinor), bold = true, positive = s.grossProfitSypMinor >= 0L)
          ReportLine("المصروفات التشغيلية", MoneyMath.formatMoney(s.operatingExpensesSypMinor))
          ReportLine("صافي الربح المحاسبي (Net Profit)", MoneyMath.formatMoney(s.netProfitSypMinor), bold = true, positive = s.netProfitSypMinor >= 0L)
        }
      }

      // Cash Flow & Purchases & Owner Withdrawals (strictly separated)
      item {
        ReportSectionCard(title = "التدفق النقدي والمشتريات والذمم (منفصلة عن الربح)") {
          ReportLine("صافي المشتريات (${s.purchaseInvoiceCount} فاتورة)", MoneyMath.formatMoney(s.netPurchasesSypMinor))
          ReportLine("سحوبات صاحب المتجر (تُخصم من الملكية لا من الربح)", MoneyMath.formatMoney(s.ownerWithdrawalsSypMinor))
          ReportLine("إجمالي المقبوضات النقدية", MoneyMath.formatMoney(s.cashInSypMinor), positive = true)
          ReportLine("إجمالي المدفوعات النقدية", MoneyMath.formatMoney(s.cashOutSypMinor))
          ReportLine("صافي التدفق النقدي للفترة", MoneyMath.formatMoney(s.netCashFlowSypMinor), bold = true)
          ReportLine("رصيد الصندوق الختامي", MoneyMath.formatMoney(s.closingCashSypMinor), bold = true)
          ReportLine("تقييم المخزون الحالي بالتكلفة المرجحة", MoneyMath.formatMoney(s.inventoryValuationSypMinor))
          ReportLine("ذمم العملاء المدينة", MoneyMath.formatMoney(s.customerReceivablesSypMinor))
          ReportLine("ديون الموردين الدائنة", MoneyMath.formatMoney(s.supplierPayablesSypMinor))
        }
      }

      // Month-over-month comparison
      item {
        val cur = reportState.currentMonthSummary
        val prev = reportState.previousMonthSummary
        ReportSectionCard(title = "مقارنة الشهر الحالي بالشهر السابق") {
          ReportLine("مبيعات الشهر الحالي vs السابق", "${MoneyMath.formatMoney(cur.netSalesSypMinor)}  |  ${MoneyMath.formatMoney(prev.netSalesSypMinor)}")
          ReportLine("صافي ربح الحالي vs السابق", "${MoneyMath.formatMoney(cur.netProfitSypMinor)}  |  ${MoneyMath.formatMoney(prev.netProfitSypMinor)}")
          ReportLine("مصروفات الحالي vs السابق", "${MoneyMath.formatMoney(cur.operatingExpensesSypMinor)}  |  ${MoneyMath.formatMoney(prev.operatingExpensesSypMinor)}")
        }
      }

      // Monthly Archives
      item {
        ReportSectionCard(title = "أرشيف التقارير الشهرية (${archives.size})") {
          if (archives.isEmpty()) {
            Text("لا توجد تقارير مؤرشفة بعد. اضغط \"أرشفة الشهر\" لحفظ نسخة شهرية.", style = MaterialTheme.typography.bodySmall)
          } else {
            archives.forEach { arch ->
              ReportLine(
                "شهر ${arch.yearMonth}",
                "مبيعات: ${MoneyMath.formatMoney(arch.totalSalesSypMinor)} | صافي ربح: ${MoneyMath.formatMoney(arch.netProfitSypMinor)}",
              )
            }
          }
        }
      }

      item { Spacer(Modifier.height(16.dp)) }
    }
  }
}

@Composable
private fun ReportSectionCard(title: String, content: @Composable () -> Unit) {
  Card(
    shape = MaterialTheme.shapes.large,
    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
    border = androidx.compose.foundation.BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.35f)),
  ) {
    Column(modifier = Modifier.fillMaxWidth().padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
      Text(title, style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.primary)
      content()
    }
  }
}

@Composable
private fun ReportLine(label: String, value: String, bold: Boolean = false, positive: Boolean? = null) {
  Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
    Text(label, style = MaterialTheme.typography.bodyMedium, fontWeight = if (bold) FontWeight.Bold else FontWeight.Normal, modifier = Modifier.weight(1f))
    Text(
      value,
      style = MaterialTheme.typography.bodyMedium,
      fontWeight = if (bold) FontWeight.Bold else FontWeight.SemiBold,
      color = when (positive) {
        true -> ProfitEmerald
        false -> DebtCrimson
        null -> MaterialTheme.colorScheme.onSurface
      },
    )
  }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun AddExpenseDialog(
  exchangeRateScaled100: Long,
  onDismiss: () -> Unit,
  onSubmit: (category: String, title: String, currency: String, amountMinor: Long, notes: String) -> Unit,
) {
  var category by remember { mutableStateOf("MISC") }
  var expanded by remember { mutableStateOf(false) }
  var title by remember { mutableStateOf("") }
  var currency by remember { mutableStateOf("SYP") }
  var amountStr by remember { mutableStateOf("") }
  var notes by remember { mutableStateOf("") }

  AlertDialog(
    onDismissRequest = onDismiss,
    title = { Text("تسجيل مصروف تشغيلي") },
    text = {
      Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        ExposedDropdownMenuBox(expanded = expanded, onExpandedChange = { expanded = it }) {
          val label = expenseCategories.firstOrNull { it.first == category }?.second ?: "متنوع"
          OutlinedTextField(
            value = label,
            onValueChange = {},
            readOnly = true,
            label = { Text("بند المصروف") },
            trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = expanded) },
            modifier = Modifier.menuAnchor(MenuAnchorType.PrimaryNotEditable).fillMaxWidth(),
          )
          ExposedDropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
            expenseCategories.forEach { (code, lbl) ->
              DropdownMenuItem(text = { Text(lbl) }, onClick = { category = code; expanded = false })
            }
          }
        }
        OutlinedTextField(value = title, onValueChange = { title = it }, label = { Text("البيان *") }, singleLine = true, modifier = Modifier.testTag("expense_title_input"))
        CurrencyToggleRow(selectedCurrency = currency, onSelectCurrency = { currency = it }, exchangeRateScaled100 = exchangeRateScaled100)
        OutlinedTextField(value = amountStr, onValueChange = { amountStr = it }, label = { Text("المبلغ ($currency) *") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal), singleLine = true, modifier = Modifier.testTag("expense_amount_input"))
        OutlinedTextField(value = notes, onValueChange = { notes = it }, label = { Text("ملاحظات") }, singleLine = true)
      }
    },
    confirmButton = {
      Button(
        onClick = {
          val amt = MoneyMath.parseAmountToMinor(amountStr) ?: 0L
          if (title.isNotBlank() && amt > 0L) onSubmit(category, title, currency, amt, notes)
        },
        modifier = Modifier.testTag("expense_save_btn"),
      ) { Text("حفظ") }
    },
    dismissButton = { TextButton(onClick = onDismiss) { Text("إلغاء") } },
  )
}

@Composable
private fun AddWithdrawalDialog(
  defaultOwner: String,
  exchangeRateScaled100: Long,
  onDismiss: () -> Unit,
  onSubmit: (ownerName: String, currency: String, amountMinor: Long, reason: String) -> Unit,
) {
  var owner by remember { mutableStateOf(defaultOwner) }
  var currency by remember { mutableStateOf("SYP") }
  var amountStr by remember { mutableStateOf("") }
  var reason by remember { mutableStateOf("") }

  AlertDialog(
    onDismissRequest = onDismiss,
    title = { Text("تسجيل سحب صاحب المتجر") },
    text = {
      Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        OutlinedTextField(value = owner, onValueChange = { owner = it }, label = { Text("اسم المالك") }, singleLine = true)
        CurrencyToggleRow(selectedCurrency = currency, onSelectCurrency = { currency = it }, exchangeRateScaled100 = exchangeRateScaled100)
        OutlinedTextField(value = amountStr, onValueChange = { amountStr = it }, label = { Text("المبلغ ($currency) *") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal), singleLine = true)
        OutlinedTextField(value = reason, onValueChange = { reason = it }, label = { Text("سبب السحب *") }, singleLine = true)
      }
    },
    confirmButton = {
      Button(onClick = {
        val amt = MoneyMath.parseAmountToMinor(amountStr) ?: 0L
        if (amt > 0L && reason.isNotBlank()) onSubmit(owner, currency, amt, reason)
      }) { Text("حفظ السحب") }
    },
    dismissButton = { TextButton(onClick = onDismiss) { Text("إلغاء") } },
  )
}

@Composable
private fun CashAdjustmentDialog(
  exchangeRateScaled100: Long,
  onDismiss: () -> Unit,
  onSubmit: (direction: String, currency: String, amountMinor: Long, reason: String) -> Unit,
) {
  var direction by remember { mutableStateOf("IN") }
  var currency by remember { mutableStateOf("SYP") }
  var amountStr by remember { mutableStateOf("") }
  var reason by remember { mutableStateOf("") }

  AlertDialog(
    onDismissRequest = onDismiss,
    title = { Text("تسوية صندوق موثقة") },
    text = {
      Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
          FilterChip(selected = direction == "IN", onClick = { direction = "IN" }, label = { Text("إيداع / زيادة (+)") })
          FilterChip(selected = direction == "OUT", onClick = { direction = "OUT" }, label = { Text("نقص / تسوية (-)") })
        }
        CurrencyToggleRow(selectedCurrency = currency, onSelectCurrency = { currency = it }, exchangeRateScaled100 = exchangeRateScaled100)
        OutlinedTextField(value = amountStr, onValueChange = { amountStr = it }, label = { Text("المبلغ ($currency) *") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal), singleLine = true)
        OutlinedTextField(value = reason, onValueChange = { reason = it }, label = { Text("سبب التسوية الموثق *") }, singleLine = true)
      }
    },
    confirmButton = {
      Button(onClick = {
        val amt = MoneyMath.parseAmountToMinor(amountStr) ?: 0L
        if (amt > 0L && reason.isNotBlank()) onSubmit(direction, currency, amt, reason)
      }) { Text("تسجيل التسوية") }
    },
    dismissButton = { TextButton(onClick = onDismiss) { Text("إلغاء") } },
  )
}
