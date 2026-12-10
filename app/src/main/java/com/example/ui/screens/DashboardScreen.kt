package com.example.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Logout
import androidx.compose.material.icons.automirrored.filled.ReceiptLong
import androidx.compose.material.icons.automirrored.filled.TrendingUp
import androidx.compose.material.icons.filled.AccountBalanceWallet
import androidx.compose.material.icons.filled.Assessment
import androidx.compose.material.icons.filled.Backup
import androidx.compose.material.icons.filled.CloudSync
import androidx.compose.material.icons.filled.CurrencyExchange
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Inventory2
import androidx.compose.material.icons.filled.ManageAccounts
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.Payments
import androidx.compose.material.icons.filled.PointOfSale
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.ShoppingBag
import androidx.compose.material.icons.filled.WarningAmber
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.example.data.local.entity.AppSettings
import com.example.data.repository.UserSession
import com.example.domain.accounting.MoneyMath
import com.example.remoteconfig.RemoteConfigState
import com.example.ui.components.ConfirmActionDialog
import com.example.ui.components.FinancialBarChart
import com.example.ui.components.KpiMetricCard
import com.example.ui.components.StoreLogoAvatar
import com.example.ui.navigation.AppRoute
import com.example.ui.theme.DebtCrimson
import com.example.ui.theme.ProfitEmerald
import com.example.ui.theme.WarningAmber
import com.example.ui.viewmodel.ChartPeriod
import com.example.ui.viewmodel.DashboardUiState
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun DashboardScreen(
  session: UserSession,
  state: DashboardUiState,
  appSettings: AppSettings?,
  remoteConfigState: RemoteConfigState,
  unreadNotifications: Int,
  onSelectChartPeriod: (ChartPeriod) -> Unit,
  onNavigate: (AppRoute) -> Unit,
  onCloseAccountingDay: () -> Unit,
  onLogout: () -> Unit,
) {
  val cfg = remoteConfigState.activeConfig
  val rate = appSettings?.exchangeRateScaled100 ?: 1_500_000L
  val showUsd = cfg.ui.showUsdEquivalent
  var showCloseDayDialog by remember { mutableStateOf(false) }

  if (showCloseDayDialog) {
    ConfirmActionDialog(
      title = "إغلاق اليوم المحاسبي",
      message = "سيتم تسجيل ملخص مبيعات وأرباح اليوم ورصيد الصندوق في سجل الإشعارات والتدقيق. هل تريد المتابعة؟",
      confirmLabel = "إغلاق اليوم",
      onConfirm = {
        showCloseDayDialog = false
        onCloseAccountingDay()
      },
      onDismiss = { showCloseDayDialog = false },
    )
  }

  Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
    LazyColumn(
      modifier = Modifier
        .widthIn(max = 1100.dp)
        .fillMaxSize()
        .padding(horizontal = 16.dp),
      verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
      item { Spacer(Modifier.height(6.dp)) }

      // Header Banner with remote logo & active user badge
      item {
        Card(
          shape = MaterialTheme.shapes.large,
          colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primary),
        ) {
          Box(
            modifier = Modifier
              .fillMaxWidth()
              .background(
                Brush.horizontalGradient(
                  listOf(
                    MaterialTheme.colorScheme.primary,
                    MaterialTheme.colorScheme.secondary,
                  )
                )
              )
              .padding(16.dp),
          ) {
            Row(
              modifier = Modifier.fillMaxWidth(),
              horizontalArrangement = Arrangement.SpaceBetween,
              verticalAlignment = Alignment.CenterVertically,
            ) {
              Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                StoreLogoAvatar(
                  localLogoPath = remoteConfigState.localAssetPaths["logo"],
                  modifier = Modifier.size(52.dp),
                )
                Column {
                  Text(
                    text = cfg.branding.storeTitle.ifBlank { "متجر خردوات المامو" },
                    style = MaterialTheme.typography.titleLarge,
                    color = Color.White,
                  )
                  Text(
                    text = cfg.branding.managerSubtitle.ifBlank { "إدارة أحمد نوار المامو" },
                    style = MaterialTheme.typography.bodySmall,
                    color = Color.White.copy(alpha = 0.88f),
                  )
                  Text(
                    text = "المستخدم: ${session.user.fullName} (${if (session.isAdmin) "مدير" else "موظف"})",
                    style = MaterialTheme.typography.labelSmall,
                    color = Color.White.copy(alpha = 0.78f),
                  )
                }
              }
              Row {
                IconButton(
                  onClick = { onNavigate(AppRoute.Notifications) },
                  modifier = Modifier.testTag("nav_notifications_btn"),
                ) {
                  BadgedBox(
                    badge = {
                      if (unreadNotifications > 0) {
                        Badge { Text("$unreadNotifications") }
                      }
                    },
                  ) {
                    Icon(Icons.Default.Notifications, contentDescription = "الإشعارات", tint = Color.White)
                  }
                }
                IconButton(
                  onClick = onLogout,
                  modifier = Modifier.testTag("logout_button"),
                ) {
                  Icon(Icons.AutoMirrored.Filled.Logout, contentDescription = "تسجيل خروج", tint = Color.White)
                }
              }
            }
          }
        }
      }

      // Optional Remote Occasion Card (e.g., Ramadan / Eid theme card)
      if (cfg.sections.showOccasionCard && cfg.occasion.enabled) {
        item {
          val occasionImg = remoteConfigState.localAssetPaths["occasion_banner"]?.let(::File)?.takeIf { it.exists() }
          Card(
            shape = MaterialTheme.shapes.medium,
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.tertiary.copy(alpha = 0.14f)),
            border = androidx.compose.foundation.BorderStroke(1.dp, MaterialTheme.colorScheme.tertiary.copy(alpha = 0.5f)),
          ) {
            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
              Row(horizontalArrangement = Arrangement.SpaceBetween, modifier = Modifier.fillMaxWidth()) {
                Text(cfg.occasion.title, style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.primary)
                if (cfg.occasion.badgeText.isNotBlank()) {
                  Surface(shape = RoundedCornerShape(8.dp), color = MaterialTheme.colorScheme.tertiary) {
                    Text(
                      cfg.occasion.badgeText,
                      style = MaterialTheme.typography.labelSmall,
                      color = Color.White,
                      modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                    )
                  }
                }
              }
              Text(cfg.occasion.message, style = MaterialTheme.typography.bodyMedium)
              if (occasionImg != null) {
                AsyncImage(
                  model = occasionImg,
                  contentDescription = cfg.occasion.title,
                  contentScale = ContentScale.Crop,
                  modifier = Modifier.fillMaxWidth().height(120.dp).clip(MaterialTheme.shapes.small),
                )
              }
            }
          }
        }
      }

      // Exchange Rate Widget (controlled by remote section visibility)
      if (cfg.sections.showExchangeRateWidget) {
        item {
          Surface(
            shape = MaterialTheme.shapes.medium,
            color = MaterialTheme.colorScheme.surface,
            tonalElevation = 1.dp,
            border = androidx.compose.foundation.BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.35f)),
          ) {
            Row(
              modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 10.dp),
              horizontalArrangement = Arrangement.SpaceBetween,
              verticalAlignment = Alignment.CenterVertically,
            ) {
              Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Icon(Icons.Default.CurrencyExchange, contentDescription = "سعر الصرف", tint = MaterialTheme.colorScheme.primary)
                Text("سعر الصرف المعتمد: 1 دولار = ${MoneyMath.formatPlainAmount(rate)} ل.س", style = MaterialTheme.typography.titleSmall)
              }
              OutlinedButton(onClick = { showCloseDayDialog = true }, modifier = Modifier.testTag("close_day_button")) {
                Text("إغلاق اليوم")
              }
            }
          }
        }
      }

      // Remote Promo Announcements
      if (cfg.sections.showPromoBanner && cfg.announcements.any { it.active }) {
        items(cfg.announcements.filter { it.active }, key = { it.id }) { ann ->
          val promoFile = remoteConfigState.localAssetPaths["promo_${ann.id}"]?.let(::File)?.takeIf { it.exists() }
          Card(
            shape = MaterialTheme.shapes.medium,
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
            border = androidx.compose.foundation.BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.25f)),
          ) {
            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
              Text(ann.title, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary)
              Text(ann.body, style = MaterialTheme.typography.bodyMedium)
              if (promoFile != null) {
                AsyncImage(
                  model = promoFile,
                  contentDescription = ann.title,
                  contentScale = ContentScale.Crop,
                  modifier = Modifier.fillMaxWidth().height(110.dp).clip(MaterialTheme.shapes.small),
                )
              }
            }
          }
        }
      }

      // Real DB Financial KPI Grid
      item {
        val s = state.todaySummary
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
          Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            KpiMetricCard(
              title = "مبيعات اليوم",
              primaryValue = MoneyMath.formatMoney(s.netSalesSypMinor),
              secondaryValue = if (showUsd) MoneyMath.formatMoney(MoneyMath.sypMinorToUsdMinor(s.netSalesSypMinor, rate), "USD") else null,
              icon = Icons.Default.PointOfSale,
              accentColor = MaterialTheme.colorScheme.primary,
              modifier = Modifier.weight(1f),
            )
            KpiMetricCard(
              title = "مشتريات اليوم",
              primaryValue = MoneyMath.formatMoney(s.netPurchasesSypMinor),
              secondaryValue = if (showUsd) MoneyMath.formatMoney(MoneyMath.sypMinorToUsdMinor(s.netPurchasesSypMinor, rate), "USD") else null,
              icon = Icons.Default.ShoppingBag,
              accentColor = MaterialTheme.colorScheme.secondary,
              modifier = Modifier.weight(1f),
            )
          }
          Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            KpiMetricCard(
              title = "أرباح اليوم (إجمالي)",
              primaryValue = MoneyMath.formatMoney(s.grossProfitSypMinor),
              secondaryValue = "تكلفة مباعة: ${MoneyMath.formatMoney(s.totalCogsSypMinor)}",
              icon = Icons.AutoMirrored.Filled.TrendingUp,
              accentColor = ProfitEmerald,
              modifier = Modifier.weight(1f),
            )
            KpiMetricCard(
              title = "صافي الربح",
              primaryValue = MoneyMath.formatMoney(s.netProfitSypMinor),
              secondaryValue = "مصروفات اليوم: ${MoneyMath.formatMoney(s.operatingExpensesSypMinor)}",
              icon = Icons.Default.Assessment,
              accentColor = if (s.netProfitSypMinor >= 0L) ProfitEmerald else DebtCrimson,
              modifier = Modifier.weight(1f),
            )
          }
          Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            KpiMetricCard(
              title = "الديون المستحقة (عملاء)",
              primaryValue = MoneyMath.formatMoney(s.customerReceivablesSypMinor),
              icon = Icons.AutoMirrored.Filled.ReceiptLong,
              accentColor = WarningAmber,
              modifier = Modifier.weight(1f),
            )
            KpiMetricCard(
              title = "ديون الموردين",
              primaryValue = MoneyMath.formatMoney(s.supplierPayablesSypMinor),
              icon = Icons.Default.Payments,
              accentColor = DebtCrimson,
              modifier = Modifier.weight(1f),
            )
          }
          Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            KpiMetricCard(
              title = "رصيد الصندوق",
              primaryValue = MoneyMath.formatMoney(s.closingCashSypMinor),
              secondaryValue = if (showUsd) MoneyMath.formatMoney(MoneyMath.sypMinorToUsdMinor(s.closingCashSypMinor, rate), "USD") else null,
              icon = Icons.Default.AccountBalanceWallet,
              accentColor = ProfitEmerald,
              modifier = Modifier.weight(1f),
            )
            KpiMetricCard(
              title = "المنتجات / نقص المخزون",
              primaryValue = "${state.activeProductCount} منتج",
              secondaryValue = "منخفض المخزون: ${state.lowStockCount}",
              icon = Icons.Default.Inventory2,
              accentColor = if (state.lowStockCount > 0) DebtCrimson else MaterialTheme.colorScheme.primary,
              modifier = Modifier.weight(1f),
            )
          }
        }
      }

      // Charts (Daily / Weekly / Monthly)
      if (cfg.sections.showDashboardChart) {
        item {
          Card(
            shape = MaterialTheme.shapes.large,
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
            border = androidx.compose.foundation.BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.35f)),
          ) {
            Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
              Text("مؤشر المبيعات والمشتريات والأرباح", style = MaterialTheme.typography.titleMedium)
              Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                ChartPeriod.entries.forEach { period ->
                  FilterChip(
                    selected = state.chartPeriod == period,
                    onClick = { onSelectChartPeriod(period) },
                    label = { Text(period.labelAr) },
                  )
                }
              }
              FinancialBarChart(points = state.chartPoints)
            }
          }
        }
      }

      // Quick Actions & Admin Tools
      if (cfg.sections.showQuickActions) {
        item {
          Card(
            shape = MaterialTheme.shapes.large,
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
            border = androidx.compose.foundation.BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.35f)),
          ) {
            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
              Text("الوصول السريع والإدارة", style = MaterialTheme.typography.titleMedium)
              FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
              ) {
                QuickNavChip("فاتورة بيع", Icons.Default.PointOfSale) { onNavigate(AppRoute.PosSale) }
                if (session.permissions.canCreatePurchase) {
                  QuickNavChip("المشتريات", Icons.Default.ShoppingBag) { onNavigate(AppRoute.Purchases) }
                }
                QuickNavChip("الصندوق والمصاريف", Icons.Default.AccountBalanceWallet) { onNavigate(AppRoute.Finance) }
                if (session.permissions.canViewReports) {
                  QuickNavChip("التقارير المالية", Icons.Default.Assessment) { onNavigate(AppRoute.Reports) }
                }
                if (session.permissions.canManageBackup) {
                  QuickNavChip("النسخ الاحتياطي", Icons.Default.Backup) { onNavigate(AppRoute.Backup) }
                }
                if (session.isAdmin && session.permissions.canManageRemoteConfig) {
                  QuickNavChip("تحديثات متجر المامو", Icons.Default.CloudSync) { onNavigate(AppRoute.RemoteUpdates) }
                }
                if (session.isAdmin && session.permissions.canManageUsers) {
                  QuickNavChip("المستخدمون", Icons.Default.ManageAccounts) { onNavigate(AppRoute.UsersAdmin) }
                }
                if (session.isAdmin) {
                  QuickNavChip("سجل التدقيق", Icons.Default.History) { onNavigate(AppRoute.AuditLogs) }
                  QuickNavChip("الإعدادات", Icons.Default.Settings) { onNavigate(AppRoute.Settings) }
                }
              }
            }
          }
        }
      }

      // Low Stock Strip
      if (cfg.sections.showLowStockStrip && state.lowStockProducts.isNotEmpty()) {
        item {
          Card(
            shape = MaterialTheme.shapes.medium,
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.45f)),
          ) {
            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
              Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Icon(Icons.Default.WarningAmber, contentDescription = "نقص مخزون", tint = DebtCrimson)
                Text("تنبيهات نقص المخزون (${state.lowStockCount})", style = MaterialTheme.typography.titleSmall, color = DebtCrimson)
              }
              state.lowStockProducts.forEach { prod ->
                Row(
                  modifier = Modifier
                    .fillMaxWidth()
                    .clickable { onNavigate(AppRoute.Inventory) }
                    .padding(vertical = 3.dp),
                  horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                  Text("${prod.name} (${prod.sku})", style = MaterialTheme.typography.bodyMedium)
                  Text(
                    "متوفر: ${MoneyMath.formatQuantity(prod.quantityMilli)} ${prod.unit}",
                    style = MaterialTheme.typography.labelMedium,
                    color = DebtCrimson,
                  )
                }
              }
            }
          }
        }
      }

      // Recent Operations
      item {
        Card(
          shape = MaterialTheme.shapes.large,
          colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
          border = androidx.compose.foundation.BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.35f)),
        ) {
          Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text("آخر العمليات المالية", style = MaterialTheme.typography.titleMedium)
            if (state.recentCashTransactions.isEmpty()) {
              Text("لا توجد حركات مالية مسجلة حتى الآن.", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            } else {
              val sdf = remember { SimpleDateFormat("MM/dd HH:mm", Locale.US) }
              state.recentCashTransactions.forEach { tx ->
                Row(
                  modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
                  horizontalArrangement = Arrangement.SpaceBetween,
                  verticalAlignment = Alignment.CenterVertically,
                ) {
                  Column(modifier = Modifier.weight(1f)) {
                    Text(tx.description, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium)
                    Text(sdf.format(Date(tx.createdAt)), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                  }
                  Text(
                    text = (if (tx.direction == "IN") "+ " else "- ") + MoneyMath.formatMoney(tx.amountMinor, tx.currency),
                    style = MaterialTheme.typography.labelLarge,
                    color = if (tx.direction == "IN") ProfitEmerald else DebtCrimson,
                  )
                }
              }
            }
          }
        }
      }

      item { Spacer(Modifier.height(16.dp)) }
    }
  }
}

@Composable
private fun QuickNavChip(label: String, icon: ImageVector, onClick: () -> Unit) {
  AssistChip(
    onClick = onClick,
    label = { Text(label) },
    leadingIcon = { Icon(icon, contentDescription = label, modifier = Modifier.size(18.dp)) },
  )
}
