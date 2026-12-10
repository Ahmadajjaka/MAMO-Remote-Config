package com.example

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AccountBalanceWallet
import androidx.compose.material.icons.filled.Dashboard
import androidx.compose.material.icons.filled.Groups
import androidx.compose.material.icons.filled.Inventory2
import androidx.compose.material.icons.filled.PointOfSale
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.NavigationRailItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavDestination.Companion.hasRoute
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.example.ui.navigation.AppRoute
import com.example.ui.screens.AuditLogsScreen
import com.example.ui.screens.BackupScreen
import com.example.ui.screens.DashboardScreen
import com.example.ui.screens.FinanceScreen
import com.example.ui.screens.InitialAdminSetupScreen
import com.example.ui.screens.InventoryScreen
import com.example.ui.screens.NotificationsScreen
import com.example.ui.screens.PartiesScreen
import com.example.ui.screens.PinLoginScreen
import com.example.ui.screens.PosSaleScreen
import com.example.ui.screens.PurchasesScreen
import com.example.ui.screens.RemoteUpdatesScreen
import com.example.ui.screens.ReportsScreen
import com.example.ui.screens.SettingsScreen
import com.example.ui.screens.UsersAdminScreen
import com.example.ui.theme.MamoStoreTheme
import com.example.ui.theme.RemoteThemeOverride
import com.example.ui.viewmodel.CatalogAndTradingViewModel
import com.example.ui.viewmodel.FinanceAndAdminViewModel
import com.example.ui.viewmodel.MainViewModel
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

private data class TopNavItem(
  val label: String,
  val icon: ImageVector,
  val route: AppRoute,
)

class MainActivity : ComponentActivity() {
  override fun onCreate(savedInstanceState: Bundle?) {
    super.onCreate(savedInstanceState)
    enableEdgeToEdge()
    val app = application as MamoApplication

    // Refresh remote settings every minute while the app is visible.
    lifecycleScope.launch {
      repeatOnLifecycle(Lifecycle.State.STARTED) {
        while (true) {
          delay(60_000L)
          runCatching { app.remoteConfigManager.checkNow(forceDownload = false) }
        }
      }
    }

    setContent {
      val mainVm: MainViewModel = viewModel(
        factory = MainViewModel.Factory(app.authRepository, app.accountingRepository, app.remoteConfigManager)
      )
      val catalogVm: CatalogAndTradingViewModel = viewModel(
        factory = CatalogAndTradingViewModel.Factory(app.authRepository, app.accountingRepository)
      )
      val financeVm: FinanceAndAdminViewModel = viewModel(
        factory = FinanceAndAdminViewModel.Factory(app.authRepository, app.accountingRepository, app.backupManager)
      )

      val appSettings by mainVm.appSettings.collectAsStateWithLifecycle()
      val remoteConfigState by mainVm.remoteConfigState.collectAsStateWithLifecycle()
      val isSetupRequired by mainVm.isInitialSetupRequired.collectAsStateWithLifecycle()
      val session by mainVm.session.collectAsStateWithLifecycle()
      val activeUsers by mainVm.activeUsers.collectAsStateWithLifecycle()
      val authError by mainVm.authMessage.collectAsStateWithLifecycle()

      val darkTheme = when (appSettings?.darkModePreference) {
        "LIGHT" -> false
        "DARK" -> true
        else -> isSystemInDarkTheme()
      }

      val remoteTheme = RemoteThemeOverride(
        themeMode = remoteConfigState.activeConfig.theme.mode,
        primaryHex = remoteConfigState.activeConfig.theme.primaryHex,
        secondaryHex = remoteConfigState.activeConfig.theme.secondaryHex,
        accentHex = remoteConfigState.activeConfig.theme.accentHex,
      )

      MamoStoreTheme(darkTheme = darkTheme, remoteTheme = remoteTheme) {
        when {
          isSetupRequired == null -> {
            BoxWithConstraints(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
              CircularProgressIndicator()
            }
          }
          isSetupRequired == true -> {
            InitialAdminSetupScreen(
              authError = authError,
              onCompleteSetup = mainVm::completeFirstSetup,
            )
          }
          session == null -> {
            PinLoginScreen(
              users = activeUsers,
              remoteConfigState = remoteConfigState,
              authError = authError,
              onLogin = mainVm::login,
            )
          }
          else -> {
            MamoAuthenticatedShell(
              mainVm = mainVm,
              catalogVm = catalogVm,
              financeVm = financeVm,
            )
          }
        }
      }
    }
  }
}

@Composable
private fun MamoAuthenticatedShell(
  mainVm: MainViewModel,
  catalogVm: CatalogAndTradingViewModel,
  financeVm: FinanceAndAdminViewModel,
) {
  val navController = rememberNavController()
  val snackbarHostState = remember { SnackbarHostState() }
  val scope = rememberCoroutineScope()

  val session = mainVm.session.collectAsStateWithLifecycle().value ?: return
  val dashboardState by mainVm.dashboardState.collectAsStateWithLifecycle()
  val appSettings by mainVm.appSettings.collectAsStateWithLifecycle()
  val remoteConfigState by mainVm.remoteConfigState.collectAsStateWithLifecycle()
  val unreadNotifications by mainVm.unreadNotifications.collectAsStateWithLifecycle()

  val navItems = remember {
    listOf(
      TopNavItem("الرئيسية", Icons.Default.Dashboard, AppRoute.Dashboard),
      TopNavItem("المبيعات", Icons.Default.PointOfSale, AppRoute.PosSale),
      TopNavItem("المخزون", Icons.Default.Inventory2, AppRoute.Inventory),
      TopNavItem("الأطراف", Icons.Default.Groups, AppRoute.Parties),
      TopNavItem("الصندوق", Icons.Default.AccountBalanceWallet, AppRoute.Finance),
    )
  }

  val backStackEntry by navController.currentBackStackEntryAsState()
  val currentDest = backStackEntry?.destination

  fun navigateTop(route: AppRoute) {
    navController.navigate(route) {
      launchSingleTop = true
      restoreState = true
    }
  }

  BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
    val isWideScreen = maxWidth >= 720.dp

    Scaffold(
      containerColor = androidx.compose.material3.MaterialTheme.colorScheme.background,
      snackbarHost = { SnackbarHost(snackbarHostState) },
      contentWindowInsets = WindowInsets(0, 0, 0, 0),
      bottomBar = {
        if (!isWideScreen) {
          NavigationBar(
            containerColor = androidx.compose.material3.MaterialTheme.colorScheme.surface,
            contentColor = androidx.compose.material3.MaterialTheme.colorScheme.onSurface,
            tonalElevation = 3.dp,
          ) {
            navItems.forEach { item ->
              val selected = currentDest?.hasRoute(item.route::class) == true
              NavigationBarItem(
                selected = selected,
                onClick = { navigateTop(item.route) },
                icon = { Icon(item.icon, contentDescription = item.label) },
                label = { Text(item.label) },
                colors = NavigationBarItemDefaults.colors(
                  selectedIconColor = androidx.compose.material3.MaterialTheme.colorScheme.primary,
                  selectedTextColor = androidx.compose.material3.MaterialTheme.colorScheme.primary,
                  indicatorColor = androidx.compose.material3.MaterialTheme.colorScheme.primaryContainer,
                  unselectedIconColor = androidx.compose.material3.MaterialTheme.colorScheme.onSurfaceVariant,
                  unselectedTextColor = androidx.compose.material3.MaterialTheme.colorScheme.onSurfaceVariant,
                ),
              )
            }
          }
        }
      },
    ) { innerPadding ->
      Row(modifier = Modifier.fillMaxSize().padding(innerPadding)) {
        if (isWideScreen) {
          NavigationRail(
            containerColor = androidx.compose.material3.MaterialTheme.colorScheme.surface,
            contentColor = androidx.compose.material3.MaterialTheme.colorScheme.onSurface,
          ) {
            navItems.forEach { item ->
              val selected = currentDest?.hasRoute(item.route::class) == true
              NavigationRailItem(
                selected = selected,
                onClick = { navigateTop(item.route) },
                icon = { Icon(item.icon, contentDescription = item.label) },
                label = { Text(item.label) },
                colors = NavigationRailItemDefaults.colors(
                  selectedIconColor = androidx.compose.material3.MaterialTheme.colorScheme.primary,
                  selectedTextColor = androidx.compose.material3.MaterialTheme.colorScheme.primary,
                  indicatorColor = androidx.compose.material3.MaterialTheme.colorScheme.primaryContainer,
                  unselectedIconColor = androidx.compose.material3.MaterialTheme.colorScheme.onSurfaceVariant,
                  unselectedTextColor = androidx.compose.material3.MaterialTheme.colorScheme.onSurfaceVariant,
                ),
              )
            }
          }
        }

        NavHost(
          navController = navController,
          startDestination = AppRoute.Dashboard,
          modifier = Modifier.weight(1f).fillMaxSize(),
        ) {
          composable<AppRoute.Dashboard> {
            DashboardScreen(
              session = session,
              state = dashboardState,
              appSettings = appSettings,
              remoteConfigState = remoteConfigState,
              unreadNotifications = unreadNotifications,
              onSelectChartPeriod = mainVm::setChartPeriod,
              onNavigate = { route -> navigateTop(route) },
              onCloseAccountingDay = {
                mainVm.closeAccountingDay { res ->
                  scope.launch {
                    res.onSuccess { snackbarHostState.showSnackbar("تم إغلاق اليوم المحاسبي بنجاح") }
                      .onFailure { snackbarHostState.showSnackbar(it.message ?: "خطأ") }
                  }
                }
              },
              onLogout = mainVm::logout,
            )
          }
          composable<AppRoute.PosSale> {
            PosSaleScreen(
              session = session,
              viewModel = catalogVm,
              appSettings = appSettings,
              snackbarHostState = snackbarHostState,
            )
          }
          composable<AppRoute.Inventory> {
            InventoryScreen(
              session = session,
              viewModel = catalogVm,
              snackbarHostState = snackbarHostState,
            )
          }
          composable<AppRoute.Purchases> {
            PurchasesScreen(
              session = session,
              viewModel = catalogVm,
              appSettings = appSettings,
              snackbarHostState = snackbarHostState,
            )
          }
          composable<AppRoute.Parties> {
            PartiesScreen(
              viewModel = catalogVm,
              appSettings = appSettings,
              snackbarHostState = snackbarHostState,
            )
          }
          composable<AppRoute.Finance> {
            FinanceScreen(
              session = session,
              viewModel = financeVm,
              appSettings = appSettings,
              snackbarHostState = snackbarHostState,
            )
          }
          composable<AppRoute.Reports> {
            ReportsScreen(
              viewModel = financeVm,
              snackbarHostState = snackbarHostState,
            )
          }
          composable<AppRoute.Notifications> {
            NotificationsScreen(viewModel = catalogVm)
          }
          composable<AppRoute.Settings> {
            SettingsScreen(
              appSettings = appSettings,
              onSaveSettings = { rate, dark, url ->
                mainVm.updateSettings(rate, dark, url) { res ->
                  scope.launch {
                    res.onSuccess { snackbarHostState.showSnackbar("تم حفظ الإعدادات بنجاح") }
                      .onFailure { snackbarHostState.showSnackbar(it.message ?: "خطأ") }
                  }
                }
              },
            )
          }
          composable<AppRoute.RemoteUpdates> {
            RemoteUpdatesScreen(
              state = remoteConfigState,
              onManualCheck = mainVm::manualRemoteSync,
              onApplyLocal = mainVm::applyLocalCachedRemoteConfig,
              onRollbackPrevious = mainVm::rollbackRemoteConfig,
            )
          }
          composable<AppRoute.Backup> {
            BackupScreen(
              viewModel = financeVm,
              snackbarHostState = snackbarHostState,
            )
          }
          composable<AppRoute.UsersAdmin> {
            UsersAdminScreen(
              session = session,
              viewModel = financeVm,
              snackbarHostState = snackbarHostState,
            )
          }
          composable<AppRoute.AuditLogs> {
            AuditLogsScreen(viewModel = financeVm)
          }
        }
      }
    }
  }
}
