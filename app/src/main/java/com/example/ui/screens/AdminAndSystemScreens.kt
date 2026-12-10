package com.example.ui.screens

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.material.icons.filled.CloudSync
import androidx.compose.material.icons.filled.DoneAll
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Restore
import androidx.compose.material.icons.filled.Save
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.local.entity.AppSettings
import com.example.data.local.entity.User
import com.example.data.local.entity.UserPermission
import com.example.data.repository.UserSession
import com.example.domain.accounting.MoneyMath
import com.example.remoteconfig.RemoteConfigState
import com.example.remoteconfig.RemoteSyncConnectionState
import com.example.ui.theme.DebtCrimson
import com.example.ui.theme.ProfitEmerald
import com.example.ui.viewmodel.CatalogAndTradingViewModel
import com.example.ui.viewmodel.FinanceAndAdminViewModel
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun NotificationsScreen(
  viewModel: CatalogAndTradingViewModel,
) {
  val notifications by viewModel.notifications.collectAsStateWithLifecycle()
  val sdf = remember { SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.US) }

  Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
    LazyColumn(
      modifier = Modifier.widthIn(max = 900.dp).fillMaxSize().padding(14.dp),
      verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
      item {
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
          Text("الإشعارات المحلية", style = MaterialTheme.typography.headlineSmall)
          Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedButton(onClick = { viewModel.rescanNotifications() }) { Text("فحص الآن") }
            OutlinedButton(onClick = { viewModel.markAllNotificationsRead() }) {
              Icon(Icons.Default.DoneAll, contentDescription = null)
              Text(" قراءة الكل")
            }
          }
        }
      }
      if (notifications.isEmpty()) {
        item {
          Text("لا توجد إشعارات أو تنبيهات حالياً.", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
      } else {
        items(notifications, key = { it.id }) { n ->
          Card(
            onClick = { viewModel.markNotificationRead(n.id) },
            colors = CardDefaults.cardColors(
              containerColor = if (n.isRead) MaterialTheme.colorScheme.surface else MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.35f),
            ),
            border = androidx.compose.foundation.BorderStroke(
              1.dp,
              if (n.severity == "CRITICAL") DebtCrimson.copy(alpha = 0.6f) else MaterialTheme.colorScheme.outline.copy(alpha = 0.35f),
            ),
          ) {
            Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
              Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Text(n.title, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                Text(sdf.format(Date(n.createdAt)), style = MaterialTheme.typography.labelSmall)
              }
              Text(n.message, style = MaterialTheme.typography.bodyMedium)
            }
          }
        }
      }
    }
  }
}

@Composable
fun RemoteUpdatesScreen(
  state: RemoteConfigState,
  onManualCheck: (force: Boolean) -> Unit,
  onApplyLocal: () -> Unit,
  onRollbackPrevious: () -> Unit,
) {
  val sdf = remember { SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.US) }
  val statusLabel = when (state.connectionState) {
    RemoteSyncConnectionState.IDLE_OFFLINE -> "يعمل محلياً (غير متصل)"
    RemoteSyncConnectionState.CHECKING -> "جارٍ فحص التحديثات من GitHub Pages..."
    RemoteSyncConnectionState.UP_TO_DATE -> "محدّث — لا توجد تغييرات جديدة"
    RemoteSyncConnectionState.UPDATED -> "تم تنزيل وتطبيق تحديث جديد"
    RemoteSyncConnectionState.ERROR_RETAINED_LOCAL -> "تعذر الاتصال — تم الإبقاء على النسخة المحلية الآمنة"
  }

  Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
    LazyColumn(
      modifier = Modifier.widthIn(max = 900.dp).fillMaxSize().padding(14.dp),
      verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
      item {
        Text("إدارة تحديثات متجر المامو", style = MaterialTheme.typography.headlineSmall)
      }

      item {
        Card(
          shape = MaterialTheme.shapes.large,
          colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
          border = androidx.compose.foundation.BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.35f)),
        ) {
          Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
              Icon(Icons.Default.CloudSync, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
              Text(statusLabel, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
            }
            Text("رقم إصدار الإعدادات (config_version): ${state.activeConfig.configVersion}", style = MaterialTheme.typography.bodyMedium)
            Text("الثيم النشط: ${state.activeConfig.theme.mode}", style = MaterialTheme.typography.bodyMedium)
            Text("الرابط المعتمد: ${state.configuredUrl}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Text("آخر فحص: ${if (state.lastCheckAt > 0L) sdf.format(Date(state.lastCheckAt)) else "لم يتم بعد"}", style = MaterialTheme.typography.bodySmall)
            Text("آخر تحديث ناجح: ${if (state.lastSuccessAt > 0L) sdf.format(Date(state.lastSuccessAt)) else "الإعدادات المدمجة"}", style = MaterialTheme.typography.bodySmall)
            if (!state.lastError.isNullOrBlank()) {
              Text("ملاحظة الشبكة: ${state.lastError}", style = MaterialTheme.typography.bodySmall, color = DebtCrimson)
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
              Button(onClick = { onManualCheck(false) }, modifier = Modifier.testTag("remote_manual_check_btn")) {
                Text("فحص يدوي الآن")
              }
              OutlinedButton(onClick = onApplyLocal) {
                Text("تطبيق الإعدادات المحلية")
              }
            }
            if (state.hasPreviousBackupConfig) {
              OutlinedButton(onClick = onRollbackPrevious) {
                Text("استرجاع النسخة السابقة")
              }
            }
          }
        }
      }

      item {
        Card(
          shape = MaterialTheme.shapes.medium,
          colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
          border = androidx.compose.foundation.BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.35f)),
        ) {
          Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text("حالة تنزيل الصور والأصول", style = MaterialTheme.typography.titleSmall)
            if (state.assetStatuses.isEmpty() && state.localAssetPaths.isEmpty()) {
              Text("لا توجد صور بعيدة محملة حالياً (يتم استخدام الأصول المدمجة).", style = MaterialTheme.typography.bodySmall)
            } else {
              state.assetStatuses.values.forEach { info ->
                Text("• ${info.key}: ${info.status}", style = MaterialTheme.typography.bodySmall)
              }
              state.localAssetPaths.forEach { (k, path) ->
                if (!state.assetStatuses.containsKey(k)) {
                  Text("• $k: مخزن محلياً ($path)", style = MaterialTheme.typography.bodySmall)
                }
              }
            }
          }
        }
      }

      item {
        Card(
          shape = MaterialTheme.shapes.medium,
          colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
          border = androidx.compose.foundation.BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.35f)),
        ) {
          Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text("تفاصيل التغييرات (Changelog)", style = MaterialTheme.typography.titleSmall)
            if (state.activeConfig.changelog.isEmpty()) {
              Text("الإصدار المدمج الافتراضي — جاهز للعمل دون إنترنت.", style = MaterialTheme.typography.bodySmall)
            } else {
              state.activeConfig.changelog.forEach { line ->
                Text("• $line", style = MaterialTheme.typography.bodySmall)
              }
            }
          }
        }
      }
    }
  }
}

@Composable
fun BackupScreen(
  viewModel: FinanceAndAdminViewModel,
  snackbarHostState: SnackbarHostState,
) {
  val scope = rememberCoroutineScope()
  var passphrase by remember { mutableStateOf("") }
  var useEncryption by remember { mutableStateOf(true) }

  val exportLauncher = rememberLauncherForActivityResult(
    ActivityResultContracts.CreateDocument("application/octet-stream"),
  ) { uri ->
    if (uri != null) {
      viewModel.exportBackup(uri, if (useEncryption) passphrase else null) { res ->
        scope.launch {
          res.onSuccess { bytes ->
            snackbarHostState.showSnackbar("تم حفظ النسخة الاحتياطية محلياً (${bytes / 1024} كيلوبايت)")
          }.onFailure {
            snackbarHostState.showSnackbar(it.message ?: "فشل التصدير")
          }
        }
      }
    }
  }

  val restoreLauncher = rememberLauncherForActivityResult(
    ActivityResultContracts.OpenDocument(),
  ) { uri ->
    if (uri != null) {
      viewModel.restoreBackup(uri, if (useEncryption) passphrase else null) { res ->
        scope.launch {
          res.onSuccess {
            snackbarHostState.showSnackbar("تمت استعادة النسخة الاحتياطية والتحقق من سلامتها بنجاح")
          }.onFailure {
            snackbarHostState.showSnackbar(it.message ?: "فشلت الاستعادة")
          }
        }
      }
    }
  }

  Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
    Column(
      modifier = Modifier.widthIn(max = 700.dp).fillMaxSize().padding(16.dp).verticalScroll(rememberScrollState()),
      verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
      Text("النسخ الاحتياطي المحلي المشفر", style = MaterialTheme.typography.headlineSmall)
      Card(
        shape = MaterialTheme.shapes.large,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = androidx.compose.foundation.BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.35f)),
      ) {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
          Text(
            "يتم حفظ واستعادة قاعدة البيانات المحاسبية بالكامل عبر محدد ملفات أندرويد (SAF) دون رفع أي بيانات محاسبية إلى GitHub أو الإنترنت.",
            style = MaterialTheme.typography.bodyMedium,
          )
          Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
            Text("تشفير النسخة الاحتياطية (AES-256-GCM)", style = MaterialTheme.typography.titleSmall)
            Switch(checked = useEncryption, onCheckedChange = { useEncryption = it })
          }
          if (useEncryption) {
            OutlinedTextField(
              value = passphrase,
              onValueChange = { passphrase = it },
              label = { Text("كلمة مرور التشفير / فك التشفير") },
              leadingIcon = { Icon(Icons.Default.Lock, contentDescription = null) },
              visualTransformation = PasswordVisualTransformation(),
              singleLine = true,
              modifier = Modifier.fillMaxWidth(),
            )
          }
          Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Button(
              onClick = { exportLauncher.launch("mamo_accounting_backup.mamobkp") },
              enabled = !useEncryption || passphrase.length >= 4,
              modifier = Modifier.weight(1f).testTag("export_backup_btn"),
            ) {
              Icon(Icons.Default.Save, contentDescription = null)
              Text(" تصدير نسخة")
            }
            OutlinedButton(
              onClick = { restoreLauncher.launch(arrayOf("*/*")) },
              enabled = !useEncryption || passphrase.length >= 4,
              modifier = Modifier.weight(1f).testTag("restore_backup_btn"),
            ) {
              Icon(Icons.Default.Restore, contentDescription = null)
              Text(" استعادة نسخة")
            }
          }
        }
      }
    }
  }
}

@Composable
fun SettingsScreen(
  appSettings: AppSettings?,
  onSaveSettings: (exchangeRateScaled100: Long, darkMode: String, remoteUrl: String) -> Unit,
) {
  var rateInput by remember(appSettings) {
    mutableStateOf(MoneyMath.formatPlainAmount(appSettings?.exchangeRateScaled100 ?: 1_500_000L))
  }
  var darkMode by remember(appSettings) { mutableStateOf(appSettings?.darkModePreference ?: "SYSTEM") }
  var remoteUrl by remember(appSettings) { mutableStateOf(appSettings?.remoteConfigUrl.orEmpty()) }

  Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
    Column(
      modifier = Modifier.widthIn(max = 700.dp).fillMaxSize().padding(16.dp).verticalScroll(rememberScrollState()),
      verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
      Text("إعدادات الإدارة", style = MaterialTheme.typography.headlineSmall)
      Card(
        shape = MaterialTheme.shapes.large,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = androidx.compose.foundation.BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.35f)),
      ) {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
          OutlinedTextField(
            value = rateInput,
            onValueChange = { rateInput = it },
            label = { Text("سعر صرف الدولار (ل.س لكل 1$)") },
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
            singleLine = true,
            modifier = Modifier.fillMaxWidth().testTag("settings_exchange_rate"),
          )
          Text("مظهر التطبيق", style = MaterialTheme.typography.titleSmall)
          Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            listOf("SYSTEM" to "تلقائي", "LIGHT" to "نهاري", "DARK" to "ليلي").forEach { (code, lbl) ->
              FilterChip(selected = darkMode == code, onClick = { darkMode = code }, label = { Text(lbl) })
            }
          }
          OutlinedTextField(
            value = remoteUrl,
            onValueChange = { remoteUrl = it },
            label = { Text("رابط GitHub Pages config.json (HTTPS فقط)") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth().testTag("settings_remote_url"),
          )
          Button(
            onClick = {
              val scaled = MoneyMath.parseAmountToMinor(rateInput) ?: 1_500_000L
              onSaveSettings(scaled, darkMode, remoteUrl)
            },
            modifier = Modifier.fillMaxWidth().testTag("settings_save_btn"),
          ) { Text("حفظ الإعدادات") }
        }
      }
    }
  }
}

@Composable
fun UsersAdminScreen(
  session: UserSession,
  viewModel: FinanceAndAdminViewModel,
  snackbarHostState: SnackbarHostState,
) {
  val scope = rememberCoroutineScope()
  val users by viewModel.allUsers.collectAsStateWithLifecycle()
  val perms by viewModel.allPermissions.collectAsStateWithLifecycle()
  var showCreateWorker by remember { mutableStateOf(false) }
  var editingPermissionsFor by remember { mutableStateOf<Pair<User, UserPermission>?>(null) }

  if (showCreateWorker) {
    CreateWorkerDialog(
      onDismiss = { showCreateWorker = false },
      onCreate = { username, fullName, pin ->
        viewModel.createWorker(
          username = username,
          fullName = fullName,
          pin = pin,
          permissions = UserPermission(userId = 0L, canCreateSale = true, canManageProducts = true),
        ) { res ->
          scope.launch {
            res.onSuccess {
              showCreateWorker = false
              snackbarHostState.showSnackbar("تم إنشاء حساب الموظف $fullName")
            }.onFailure { snackbarHostState.showSnackbar(it.message ?: "خطأ") }
          }
        }
      },
    )
  }

  editingPermissionsFor?.let { (user, perm) ->
    EditWorkerPermissionsDialog(
      user = user,
      initial = perm,
      onDismiss = { editingPermissionsFor = null },
      onSave = { updatedPerm, isActive ->
        viewModel.updateWorkerPermissions(user.id, updatedPerm, isActive) { res ->
          scope.launch {
            res.onSuccess {
              editingPermissionsFor = null
              snackbarHostState.showSnackbar("تم تحديث صلاحيات ${user.fullName}")
            }.onFailure { snackbarHostState.showSnackbar(it.message ?: "خطأ") }
          }
        }
      },
    )
  }

  Scaffold(
    floatingActionButton = {
      if (session.isAdmin) {
        FloatingActionButton(onClick = { showCreateWorker = true }) {
          Icon(Icons.Default.Add, contentDescription = "إضافة موظف")
        }
      }
    },
  ) { innerPadding ->
    Box(modifier = Modifier.fillMaxSize().padding(innerPadding), contentAlignment = Alignment.TopCenter) {
      LazyColumn(
        modifier = Modifier.widthIn(max = 900.dp).fillMaxSize().padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
      ) {
        item { Text("إدارة المستخدمين والصلاحيات", style = MaterialTheme.typography.headlineSmall) }
        items(users, key = { it.id }) { u ->
          val uPerm = perms.firstOrNull { it.userId == u.id } ?: UserPermission(userId = u.id)
          Card(
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
            border = androidx.compose.foundation.BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.35f)),
          ) {
            Row(modifier = Modifier.fillMaxWidth().padding(14.dp), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
              Column {
                Text(u.fullName, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                Text("${u.username} | ${if (u.role == "ADMIN") "مدير (صلاحية كاملة)" else "موظف"}", style = MaterialTheme.typography.bodySmall)
              }
              if (u.role != "ADMIN") {
                OutlinedButton(onClick = { editingPermissionsFor = u to uPerm }) { Text("تخصيص الصلاحيات") }
              } else {
                Text("مدير النظام", style = MaterialTheme.typography.labelMedium, color = ProfitEmerald)
              }
            }
          }
        }
      }
    }
  }
}

@Composable
fun AuditLogsScreen(viewModel: FinanceAndAdminViewModel) {
  val logs by viewModel.auditLogs.collectAsStateWithLifecycle()
  val sdf = remember { SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.US) }

  Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
    LazyColumn(
      modifier = Modifier.widthIn(max = 900.dp).fillMaxSize().padding(14.dp),
      verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
      item { Text("سجل التدقيق والعمليات الحساسة", style = MaterialTheme.typography.headlineSmall) }
      items(logs, key = { it.id }) { log ->
        Card(
          colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
          border = androidx.compose.foundation.BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.35f)),
        ) {
          Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(3.dp)) {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
              Text("${log.action} — ${log.userName}", style = MaterialTheme.typography.labelLarge)
              Text(sdf.format(Date(log.createdAt)), style = MaterialTheme.typography.labelSmall)
            }
            Text(log.summary, style = MaterialTheme.typography.bodySmall)
          }
        }
      }
    }
  }
}

@Composable
private fun CreateWorkerDialog(
  onDismiss: () -> Unit,
  onCreate: (username: String, fullName: String, pin: String) -> Unit,
) {
  var username by remember { mutableStateOf("") }
  var fullName by remember { mutableStateOf("") }
  var pin by remember { mutableStateOf("") }
  AlertDialog(
    onDismissRequest = onDismiss,
    title = { Text("إنشاء حساب موظف (WORKER)") },
    text = {
      Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        OutlinedTextField(value = fullName, onValueChange = { fullName = it }, label = { Text("الاسم الكامل *") }, singleLine = true)
        OutlinedTextField(value = username, onValueChange = { username = it }, label = { Text("اسم المستخدم *") }, singleLine = true)
        OutlinedTextField(
          value = pin,
          onValueChange = { if (it.length <= 6 && it.all(Char::isDigit)) pin = it },
          label = { Text("رمز PIN (4-6 أرقام) *") },
          keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
          visualTransformation = PasswordVisualTransformation(),
          singleLine = true,
        )
      }
    },
    confirmButton = {
      Button(onClick = { onCreate(username, fullName, pin) }, enabled = fullName.isNotBlank() && username.isNotBlank() && pin.length in 4..6) {
        Text("إنشاء")
      }
    },
    dismissButton = { TextButton(onClick = onDismiss) { Text("إلغاء") } },
  )
}

@Composable
private fun EditWorkerPermissionsDialog(
  user: User,
  initial: UserPermission,
  onDismiss: () -> Unit,
  onSave: (UserPermission, Boolean) -> Unit,
) {
  var p by remember { mutableStateOf(initial) }
  var active by remember { mutableStateOf(user.isActive) }
  AlertDialog(
    onDismissRequest = onDismiss,
    title = { Text("صلاحيات: ${user.fullName}") },
    text = {
      Column(modifier = Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        PermToggle("الحساب مفعّل", active) { active = it }
        PermToggle("إنشاء فواتير البيع", p.canCreateSale) { p = p.copy(canCreateSale = it) }
        PermToggle("تعديل / إرجاع الفواتير", p.canEditCancelSale) { p = p.copy(canEditCancelSale = it) }
        PermToggle("إدارة المنتجات والمخزون", p.canManageProducts) { p = p.copy(canManageProducts = it) }
        PermToggle("تعديل الأسعار", p.canManagePrices) { p = p.copy(canManagePrices = it) }
        PermToggle("تسجيل المشتريات", p.canCreatePurchase) { p = p.copy(canCreatePurchase = it) }
        PermToggle("تسجيل المصروفات", p.canManageExpenses) { p = p.copy(canManageExpenses = it) }
        PermToggle("عرض التقارير المالية", p.canViewReports) { p = p.copy(canViewReports = it) }
      }
    },
    confirmButton = { Button(onClick = { onSave(p, active) }) { Text("حفظ") } },
    dismissButton = { TextButton(onClick = onDismiss) { Text("إلغاء") } },
  )
}

@Composable
private fun PermToggle(label: String, checked: Boolean, onCheckedChange: (Boolean) -> Unit) {
  Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
    Text(label, style = MaterialTheme.typography.bodyMedium)
    Switch(checked = checked, onCheckedChange = onCheckedChange)
  }
}
