package com.example.data.local.entity

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(
  tableName = "users",
  indices = [Index(value = ["username"], unique = true)],
)
data class User(
  @PrimaryKey(autoGenerate = true) val id: Long = 0L,
  val username: String,
  val fullName: String,
  val role: String, // ADMIN, WORKER
  val pinHash: String,
  val pinSalt: String,
  val isActive: Boolean = true,
  val failedAttempts: Int = 0,
  val lockedUntil: Long = 0L,
  val createdAt: Long = System.currentTimeMillis(),
)

@Entity(
  tableName = "user_permissions",
  foreignKeys = [
    ForeignKey(
      entity = User::class,
      parentColumns = ["id"],
      childColumns = ["userId"],
      onDelete = ForeignKey.CASCADE,
    )
  ],
)
data class UserPermission(
  @PrimaryKey val userId: Long,
  val canManageUsers: Boolean = false,
  val canManageProducts: Boolean = true,
  val canManagePrices: Boolean = false,
  val canCreateSale: Boolean = true,
  val canEditCancelSale: Boolean = false,
  val canCreatePurchase: Boolean = false,
  val canManageExpenses: Boolean = false,
  val canManageWithdrawals: Boolean = false,
  val canAdjustCash: Boolean = false,
  val canViewReports: Boolean = false,
  val canManageBackup: Boolean = false,
  val canManageRemoteConfig: Boolean = false,
  val canDeleteSensitive: Boolean = false,
)

@Entity(
  tableName = "notifications",
  indices = [Index(value = ["createdAt"]), Index(value = ["isRead"])],
)
data class Notification(
  @PrimaryKey(autoGenerate = true) val id: Long = 0L,
  val type: String, // LOW_STOCK, NEAR_DEPLETION, DUE_DEBT, OVERDUE_PAYMENT, DAY_CLOSE, SYSTEM_ALERT
  val title: String,
  val message: String,
  val referenceType: String? = null,
  val referenceId: Long? = null,
  val severity: String = "WARNING", // INFO, WARNING, CRITICAL
  val isRead: Boolean = false,
  val createdAt: Long = System.currentTimeMillis(),
)

@Entity(
  tableName = "audit_logs",
  indices = [Index(value = ["createdAt"]), Index(value = ["entityType"])],
)
data class AuditLog(
  @PrimaryKey(autoGenerate = true) val id: Long = 0L,
  val userId: Long,
  val userName: String,
  val action: String,
  val entityType: String,
  val entityId: Long? = null,
  val summary: String,
  val oldValueJson: String? = null,
  val newValueJson: String? = null,
  val createdAt: Long = System.currentTimeMillis(),
)

@Entity(tableName = "app_settings")
data class AppSettings(
  @PrimaryKey val id: Int = 1,
  val storeName: String = "متجر خردوات المامو",
  val managerName: String = "أحمد نوار المامو",
  val defaultCurrency: String = "SYP",
  val exchangeRateScaled100: Long = 1_500_000L, // 15,000 SYP per USD
  val isFirstSetupComplete: Boolean = false,
  val darkModePreference: String = "SYSTEM", // SYSTEM, LIGHT, DARK
  val remoteConfigUrl: String = "",
  val lastAccountingDayClosedAt: Long = 0L,
  val lowStockDefaultThresholdMilli: Long = 5_000L,
)
