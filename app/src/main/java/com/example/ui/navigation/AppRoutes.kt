package com.example.ui.navigation

import kotlinx.serialization.Serializable

@Serializable
sealed interface AppRoute {
  @Serializable data object Dashboard : AppRoute
  @Serializable data object PosSale : AppRoute
  @Serializable data object Inventory : AppRoute
  @Serializable data object Purchases : AppRoute
  @Serializable data object Parties : AppRoute
  @Serializable data object Finance : AppRoute
  @Serializable data object Reports : AppRoute
  @Serializable data object Notifications : AppRoute
  @Serializable data object Settings : AppRoute
  @Serializable data object RemoteUpdates : AppRoute
  @Serializable data object Backup : AppRoute
  @Serializable data object UsersAdmin : AppRoute
  @Serializable data object AuditLogs : AppRoute
}
