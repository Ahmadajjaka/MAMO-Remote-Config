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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.Payments
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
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
import com.example.data.local.entity.Customer
import com.example.data.local.entity.Supplier
import com.example.domain.accounting.MoneyMath
import com.example.ui.components.CurrencyToggleRow
import com.example.ui.theme.DebtCrimson
import com.example.ui.theme.ProfitEmerald
import com.example.ui.viewmodel.CatalogAndTradingViewModel
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PartiesScreen(
  viewModel: CatalogAndTradingViewModel,
  appSettings: AppSettings?,
  snackbarHostState: SnackbarHostState,
) {
  val scope = rememberCoroutineScope()
  val customers by viewModel.customers.collectAsStateWithLifecycle()
  val suppliers by viewModel.suppliers.collectAsStateWithLifecycle()
  val rate = appSettings?.exchangeRateScaled100 ?: 1_500_000L

  var selectedTab by remember { mutableIntStateOf(0) }
  var showAddParty by remember { mutableStateOf(false) }
  var paymentCustomer by remember { mutableStateOf<Customer?>(null) }
  var paymentSupplier by remember { mutableStateOf<Supplier?>(null) }
  var statementCustomer by remember { mutableStateOf<Customer?>(null) }
  var statementSupplier by remember { mutableStateOf<Supplier?>(null) }

  if (showAddParty) {
    AddPartyDialog(
      isCustomer = selectedTab == 0,
      onDismiss = { showAddParty = false },
      onSave = { name, phone, address, notes ->
        if (selectedTab == 0) {
          viewModel.saveCustomer(Customer(name = name, phone = phone, address = address, notes = notes)) { res ->
            scope.launch {
              res.onSuccess { showAddParty = false; snackbarHostState.showSnackbar("تمت إضافة العميل $name") }
                .onFailure { snackbarHostState.showSnackbar(it.message ?: "خطأ") }
            }
          }
        } else {
          viewModel.saveSupplier(Supplier(name = name, phone = phone, address = address, notes = notes)) { res ->
            scope.launch {
              res.onSuccess { showAddParty = false; snackbarHostState.showSnackbar("تمت إضافة المورد $name") }
                .onFailure { snackbarHostState.showSnackbar(it.message ?: "خطأ") }
            }
          }
        }
      },
    )
  }

  paymentCustomer?.let { c ->
    RecordDebtPaymentDialog(
      partyTitle = "قبض دفعة من العميل: ${c.name}",
      currentBalanceSyp = c.balanceSypMinor,
      exchangeRateScaled100 = rate,
      onDismiss = { paymentCustomer = null },
      onSubmit = { currency, amountMinor, notes ->
        viewModel.recordCustomerPayment(c.id, currency, rate, amountMinor, notes) { res ->
          scope.launch {
            res.onSuccess {
              paymentCustomer = null
              snackbarHostState.showSnackbar("تم تسجيل الدفعة وتحديث كشف حساب العميل والصندوق")
            }.onFailure { snackbarHostState.showSnackbar(it.message ?: "تعذر تسجيل الدفعة") }
          }
        }
      },
    )
  }

  paymentSupplier?.let { s ->
    RecordDebtPaymentDialog(
      partyTitle = "سداد دفعة للمورد: ${s.name}",
      currentBalanceSyp = s.balanceSypMinor,
      exchangeRateScaled100 = rate,
      onDismiss = { paymentSupplier = null },
      onSubmit = { currency, amountMinor, notes ->
        viewModel.recordSupplierPayment(s.id, currency, rate, amountMinor, notes) { res ->
          scope.launch {
            res.onSuccess {
              paymentSupplier = null
              snackbarHostState.showSnackbar("تم سداد الدفعة للمورد وتحديث الصندوق")
            }.onFailure { snackbarHostState.showSnackbar(it.message ?: "تعذر تسجيل الدفعة") }
          }
        }
      },
    )
  }

  statementCustomer?.let { c ->
    CustomerStatementDialog(customer = c, viewModel = viewModel, onDismiss = { statementCustomer = null })
  }

  statementSupplier?.let { s ->
    SupplierStatementDialog(supplier = s, viewModel = viewModel, onDismiss = { statementSupplier = null })
  }

  Scaffold(
    floatingActionButton = {
      FloatingActionButton(
        onClick = { showAddParty = true },
        modifier = Modifier.testTag("add_party_fab"),
      ) {
        Icon(Icons.Default.Add, contentDescription = "إضافة طرف")
      }
    },
  ) { innerPadding ->
    Box(modifier = Modifier.fillMaxSize().padding(innerPadding), contentAlignment = Alignment.TopCenter) {
      Column(modifier = Modifier.widthIn(max = 1000.dp).fillMaxSize()) {
        PrimaryTabRow(selectedTabIndex = selectedTab) {
          Tab(selected = selectedTab == 0, onClick = { selectedTab = 0 }, text = { Text("العملاء (${customers.size})") })
          Tab(selected = selectedTab == 1, onClick = { selectedTab = 1 }, text = { Text("الموردون (${suppliers.size})") })
        }

        LazyColumn(
          modifier = Modifier.fillMaxSize().padding(14.dp),
          verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
          if (selectedTab == 0) {
            items(customers, key = { it.id }) { c ->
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
                    Text(c.name, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                    if (c.phone.isNotBlank() || c.address.isNotBlank()) {
                      Text("${c.phone} ${c.address}".trim(), style = MaterialTheme.typography.bodySmall)
                    }
                    Text(
                      "الرصيد المستحق: ${MoneyMath.formatMoney(c.balanceSypMinor)}",
                      style = MaterialTheme.typography.labelLarge,
                      color = if (c.balanceSypMinor > 0L) DebtCrimson else ProfitEmerald,
                    )
                  }
                  Row {
                    IconButton(onClick = { statementCustomer = c }) {
                      Icon(Icons.Default.Description, contentDescription = "كشف حساب")
                    }
                    IconButton(onClick = { paymentCustomer = c }, modifier = Modifier.testTag("pay_customer_${c.id}")) {
                      Icon(Icons.Default.Payments, contentDescription = "تسجيل دفعة", tint = MaterialTheme.colorScheme.primary)
                    }
                  }
                }
              }
            }
          } else {
            items(suppliers, key = { it.id }) { s ->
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
                    Text(s.name, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                    if (s.phone.isNotBlank() || s.address.isNotBlank()) {
                      Text("${s.phone} ${s.address}".trim(), style = MaterialTheme.typography.bodySmall)
                    }
                    Text(
                      "الرصيد المستحق للمورد: ${MoneyMath.formatMoney(s.balanceSypMinor)}",
                      style = MaterialTheme.typography.labelLarge,
                      color = if (s.balanceSypMinor > 0L) DebtCrimson else ProfitEmerald,
                    )
                  }
                  Row {
                    IconButton(onClick = { statementSupplier = s }) {
                      Icon(Icons.Default.Description, contentDescription = "كشف حساب المورد")
                    }
                    IconButton(onClick = { paymentSupplier = s }, modifier = Modifier.testTag("pay_supplier_${s.id}")) {
                      Icon(Icons.Default.Payments, contentDescription = "سداد دفعة للمورد", tint = MaterialTheme.colorScheme.primary)
                    }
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
private fun AddPartyDialog(
  isCustomer: Boolean,
  onDismiss: () -> Unit,
  onSave: (String, String, String, String) -> Unit,
) {
  var name by remember { mutableStateOf("") }
  var phone by remember { mutableStateOf("") }
  var address by remember { mutableStateOf("") }
  var notes by remember { mutableStateOf("") }
  AlertDialog(
    onDismissRequest = onDismiss,
    title = { Text(if (isCustomer) "إضافة عميل جديد" else "إضافة مورد جديد") },
    text = {
      Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        OutlinedTextField(value = name, onValueChange = { name = it }, label = { Text("الاسم *") }, singleLine = true, modifier = Modifier.testTag("party_name_input"))
        OutlinedTextField(value = phone, onValueChange = { phone = it }, label = { Text("الهاتف") }, singleLine = true)
        OutlinedTextField(value = address, onValueChange = { address = it }, label = { Text("العنوان") }, singleLine = true)
        OutlinedTextField(value = notes, onValueChange = { notes = it }, label = { Text("ملاحظات") }, singleLine = true)
      }
    },
    confirmButton = { Button(onClick = { onSave(name, phone, address, notes) }, enabled = name.isNotBlank(), modifier = Modifier.testTag("party_save_btn")) { Text("حفظ") } },
    dismissButton = { TextButton(onClick = onDismiss) { Text("إلغاء") } },
  )
}

@Composable
private fun RecordDebtPaymentDialog(
  partyTitle: String,
  currentBalanceSyp: Long,
  exchangeRateScaled100: Long,
  onDismiss: () -> Unit,
  onSubmit: (currency: String, amountMinor: Long, notes: String) -> Unit,
) {
  var currency by remember { mutableStateOf("SYP") }
  var amountStr by remember { mutableStateOf(if (currentBalanceSyp > 0L) MoneyMath.formatPlainAmount(currentBalanceSyp) else "") }
  var notes by remember { mutableStateOf("") }

  AlertDialog(
    onDismissRequest = onDismiss,
    title = { Text(partyTitle) },
    text = {
      Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text("الرصيد الحالي: ${MoneyMath.formatMoney(currentBalanceSyp)}", style = MaterialTheme.typography.bodyMedium)
        CurrencyToggleRow(
          selectedCurrency = currency,
          onSelectCurrency = { currency = it },
          exchangeRateScaled100 = exchangeRateScaled100,
        )
        OutlinedTextField(
          value = amountStr,
          onValueChange = { amountStr = it },
          label = { Text("مبلغ الدفعة ($currency)") },
          keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
          singleLine = true,
          modifier = Modifier.testTag("debt_payment_amount"),
        )
        OutlinedTextField(value = notes, onValueChange = { notes = it }, label = { Text("ملاحظات") }, singleLine = true)
      }
    },
    confirmButton = {
      Button(
        onClick = {
          val amt = MoneyMath.parseAmountToMinor(amountStr) ?: 0L
          if (amt > 0L) onSubmit(currency, amt, notes)
        },
        modifier = Modifier.testTag("debt_payment_confirm"),
      ) { Text("تأكيد الدفعة") }
    },
    dismissButton = { TextButton(onClick = onDismiss) { Text("إلغاء") } },
  )
}

@Composable
private fun CustomerStatementDialog(
  customer: Customer,
  viewModel: CatalogAndTradingViewModel,
  onDismiss: () -> Unit,
) {
  val sales by viewModel.observeSalesForCustomer(customer.id).collectAsStateWithLifecycle(emptyList())
  val payments by viewModel.observeCustomerPayments(customer.id).collectAsStateWithLifecycle(emptyList())
  val sdf = remember { SimpleDateFormat("yyyy-MM-dd", Locale.US) }

  AlertDialog(
    onDismissRequest = onDismiss,
    title = { Text("كشف حساب العميل: ${customer.name}") },
    text = {
      Column(modifier = Modifier.height(350.dp).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text("الرصيد الحالي: ${MoneyMath.formatMoney(customer.balanceSypMinor)}", style = MaterialTheme.typography.titleSmall, color = DebtCrimson)
        Text("فواتير المبيعات (${sales.size}):", style = MaterialTheme.typography.labelLarge)
        sales.forEach { inv ->
          Text("${sdf.format(Date(inv.createdAt))} | ${inv.invoiceNumber} | إجمالي: ${MoneyMath.formatMoney(inv.totalMinor, inv.currency)} | متبقي: ${MoneyMath.formatMoney(inv.remainingMinor, inv.currency)}", style = MaterialTheme.typography.bodySmall)
        }
        Spacer(Modifier.height(6.dp))
        Text("الدفعات المسجلة (${payments.size}):", style = MaterialTheme.typography.labelLarge)
        payments.forEach { p ->
          Text("${sdf.format(Date(p.paidAt))} | دفعة: ${MoneyMath.formatMoney(p.amountMinor, p.currency)} (${p.notes})", style = MaterialTheme.typography.bodySmall, color = ProfitEmerald)
        }
      }
    },
    confirmButton = { OutlinedButton(onClick = onDismiss) { Text("إغلاق") } },
  )
}

@Composable
private fun SupplierStatementDialog(
  supplier: Supplier,
  viewModel: CatalogAndTradingViewModel,
  onDismiss: () -> Unit,
) {
  val purchases by viewModel.observePurchasesForSupplier(supplier.id).collectAsStateWithLifecycle(emptyList())
  val payments by viewModel.observeSupplierPayments(supplier.id).collectAsStateWithLifecycle(emptyList())
  val sdf = remember { SimpleDateFormat("yyyy-MM-dd", Locale.US) }

  AlertDialog(
    onDismissRequest = onDismiss,
    title = { Text("كشف حساب المورد: ${supplier.name}") },
    text = {
      Column(modifier = Modifier.height(350.dp).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text("الرصيد المستحق للمورد: ${MoneyMath.formatMoney(supplier.balanceSypMinor)}", style = MaterialTheme.typography.titleSmall, color = DebtCrimson)
        Text("فواتير المشتريات (${purchases.size}):", style = MaterialTheme.typography.labelLarge)
        purchases.forEach { inv ->
          Text("${sdf.format(Date(inv.createdAt))} | ${inv.invoiceNumber} | إجمالي: ${MoneyMath.formatMoney(inv.totalMinor, inv.currency)} | متبقي: ${MoneyMath.formatMoney(inv.remainingMinor, inv.currency)}", style = MaterialTheme.typography.bodySmall)
        }
        Spacer(Modifier.height(6.dp))
        Text("الدفعات المسددة (${payments.size}):", style = MaterialTheme.typography.labelLarge)
        payments.forEach { p ->
          Text("${sdf.format(Date(p.paidAt))} | دفعة: ${MoneyMath.formatMoney(p.amountMinor, p.currency)} (${p.notes})", style = MaterialTheme.typography.bodySmall, color = ProfitEmerald)
        }
      }
    },
    confirmButton = { OutlinedButton(onClick = onDismiss) { Text("إغلاق") } },
  )
}
