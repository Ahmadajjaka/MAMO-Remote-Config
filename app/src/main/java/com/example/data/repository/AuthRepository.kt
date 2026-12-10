package com.example.data.repository

import androidx.room.withTransaction
import com.example.data.local.MamoDatabase
import com.example.data.local.entity.AppSettings
import com.example.data.local.entity.AuditLog
import com.example.data.local.entity.CashTransaction
import com.example.data.local.entity.User
import com.example.data.local.entity.UserPermission
import com.example.security.PinHasher
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

data class UserSession(
  val user: User,
  val permissions: UserPermission,
) {
  val isAdmin: Boolean get() = user.role == "ADMIN"
}

sealed interface LoginResult {
  data class Success(val session: UserSession) : LoginResult
  data class InvalidPin(val remainingAttempts: Int) : LoginResult
  data class Locked(val remainingSeconds: Long) : LoginResult
  data class Error(val message: String) : LoginResult
}

class AuthRepository(private val db: MamoDatabase) {
  private val systemDao = db.systemDao()
  private val financeDao = db.financeDao()

  private val _currentSession = MutableStateFlow<UserSession?>(null)
  val currentSession: StateFlow<UserSession?> = _currentSession.asStateFlow()

  val activeUsers: Flow<List<User>> = systemDao.observeActiveUsers()
  val allUsers: Flow<List<User>> = systemDao.observeUsers()
  val allPermissions: Flow<List<UserPermission>> = systemDao.observeAllPermissions()
  val appSettings: Flow<AppSettings?> = systemDao.observeAppSettings()

  suspend fun hasCompletedInitialSetup(): Boolean {
    val settings = systemDao.getAppSettingsOnce()
    val userCount = systemDao.countUsers()
    return (settings?.isFirstSetupComplete == true) && userCount > 0
  }

  /**
   * First-install setup for أحمد نوار المامو (ADMIN). No hardcoded PIN anywhere.
   */
  suspend fun completeInitialAdminSetup(
    adminFullName: String,
    adminPin: String,
    exchangeRateScaled100: Long,
    openingCashSypMinor: Long,
    remoteConfigUrl: String,
  ): Result<UserSession> = runCatching {
    require(PinHasher.isValidPinFormat(adminPin)) { "يجب أن يتكون رمز PIN من 4 إلى 6 أرقام" }
    require(adminFullName.isNotBlank()) { "اسم المدير مطلوب" }
    require(exchangeRateScaled100 > 0L) { "سعر الصرف يجب أن يكون أكبر من صفر" }

    db.withTransaction {
      val existingCount = systemDao.countUsers()
      if (existingCount > 0) {
        error("تم إعداد حساب المدير مسبقاً")
      }
      val salt = PinHasher.generateSalt()
      val hash = PinHasher.hashPin(adminPin, salt)
      val adminUser = User(
        username = "ahmad_mamo",
        fullName = adminFullName.trim(),
        role = "ADMIN",
        pinHash = hash,
        pinSalt = salt,
        isActive = true,
      )
      val userId = systemDao.insertUser(adminUser)
      val adminPermissions = fullAdminPermissions(userId)
      systemDao.upsertPermission(adminPermissions)

      val existingSettings = systemDao.getAppSettingsOnce() ?: AppSettings()
      systemDao.upsertAppSettings(
        existingSettings.copy(
          managerName = adminFullName.trim(),
          exchangeRateScaled100 = exchangeRateScaled100,
          isFirstSetupComplete = true,
          remoteConfigUrl = remoteConfigUrl.ifBlank { existingSettings.remoteConfigUrl },
        )
      )

      if (openingCashSypMinor > 0L) {
        financeDao.insertCashTransaction(
          CashTransaction(
            direction = "IN",
            type = "OPENING_BALANCE",
            referenceType = "INITIAL_SETUP",
            referenceId = userId,
            currency = "SYP",
            exchangeRateScaled100 = exchangeRateScaled100,
            amountMinor = openingCashSypMinor,
            baseAmountSypMinor = openingCashSypMinor,
            balanceAfterSypMinor = openingCashSypMinor,
            userId = userId,
            description = "الرصيد الافتتاحي لصندوق متجر خردوات المامو",
          )
        )
      }

      systemDao.insertAuditLog(
        AuditLog(
          userId = userId,
          userName = adminFullName.trim(),
          action = "INITIAL_ADMIN_SETUP",
          entityType = "User",
          entityId = userId,
          summary = "إنشاء حساب المدير الأساسي وتهيئة النظام لأول مرة",
        )
      )

      val session = UserSession(adminUser.copy(id = userId), adminPermissions)
      _currentSession.value = session
      session
    }
  }

  suspend fun login(userId: Long, pin: String): LoginResult {
    val user = systemDao.getUserById(userId) ?: return LoginResult.Error("المستخدم غير موجود")
    if (!user.isActive) return LoginResult.Error("هذا الحساب معطّل")

    val now = System.currentTimeMillis()
    if (user.lockedUntil > now) {
      val seconds = ((user.lockedUntil - now) / 1000L).coerceAtLeast(1L)
      return LoginResult.Locked(seconds)
    }

    return if (PinHasher.verifyPin(pin, user.pinSalt, user.pinHash)) {
      val resetUser = user.copy(failedAttempts = 0, lockedUntil = 0L)
      systemDao.updateUser(resetUser)
      val perms = systemDao.getPermissionsForUser(user.id)
        ?: if (user.role == "ADMIN") fullAdminPermissions(user.id) else UserPermission(userId = user.id)
      val session = UserSession(resetUser, perms)
      _currentSession.value = session
      LoginResult.Success(session)
    } else {
      val attempts = user.failedAttempts + 1
      val lockedUntil = if (attempts >= 5) now + 60_000L else 0L
      systemDao.updateUser(user.copy(failedAttempts = if (attempts >= 5) 0 else attempts, lockedUntil = lockedUntil))
      if (lockedUntil > now) {
        LoginResult.Locked(60L)
      } else {
        LoginResult.InvalidPin((5 - attempts).coerceAtLeast(0))
      }
    }
  }

  fun logout() {
    _currentSession.value = null
  }

  suspend fun createWorker(
    actor: UserSession,
    username: String,
    fullName: String,
    pin: String,
    permissions: UserPermission,
  ): Result<Long> = runCatching {
    require(actor.isAdmin && actor.permissions.canManageUsers) { "ليست لديك صلاحية إدارة المستخدمين" }
    require(username.isNotBlank() && fullName.isNotBlank()) { "الاسم واسم المستخدم مطلوبان" }
    require(PinHasher.isValidPinFormat(pin)) { "رمز PIN يجب أن يكون 4 إلى 6 أرقام" }

    db.withTransaction {
      val salt = PinHasher.generateSalt()
      val hash = PinHasher.hashPin(pin, salt)
      // Enforce WORKER cannot become ADMIN or gain admin-exclusive rights silently
      val worker = User(
        username = username.trim(),
        fullName = fullName.trim(),
        role = "WORKER",
        pinHash = hash,
        pinSalt = salt,
        isActive = true,
      )
      val newId = systemDao.insertUser(worker)
      systemDao.upsertPermission(
        permissions.copy(
          userId = newId,
          canManageUsers = false,
          canManageRemoteConfig = false,
          canDeleteSensitive = false,
        )
      )
      systemDao.insertAuditLog(
        AuditLog(
          userId = actor.user.id,
          userName = actor.user.fullName,
          action = "CREATE_WORKER",
          entityType = "User",
          entityId = newId,
          summary = "إنشاء حساب موظف جديد: ${worker.fullName}",
        )
      )
      newId
    }
  }

  suspend fun updateWorkerPermissions(
    actor: UserSession,
    targetUserId: Long,
    permissions: UserPermission,
    isActive: Boolean,
  ): Result<Unit> = runCatching {
    require(actor.isAdmin && actor.permissions.canManageUsers) { "صلاحية المدير مطلوبة" }
    val target = systemDao.getUserById(targetUserId) ?: error("المستخدم غير موجود")
    require(target.role != "ADMIN") { "لا يمكن تقييد صلاحيات حساب المدير" }

    db.withTransaction {
      systemDao.updateUser(target.copy(isActive = isActive))
      systemDao.upsertPermission(
        permissions.copy(
          userId = targetUserId,
          canManageUsers = false,
        )
      )
      systemDao.insertAuditLog(
        AuditLog(
          userId = actor.user.id,
          userName = actor.user.fullName,
          action = "UPDATE_WORKER_PERMISSIONS",
          entityType = "UserPermission",
          entityId = targetUserId,
          summary = "تعديل صلاحيات الموظف: ${target.fullName}",
        )
      )
    }
  }

  suspend fun changePin(
    actor: UserSession,
    targetUserId: Long,
    newPin: String,
  ): Result<Unit> = runCatching {
    require(actor.isAdmin || actor.user.id == targetUserId) { "غير مسموح بتغيير رمز هذا المستخدم" }
    require(PinHasher.isValidPinFormat(newPin)) { "رمز PIN يجب أن يكون 4 إلى 6 أرقام" }
    val target = systemDao.getUserById(targetUserId) ?: error("المستخدم غير موجود")
    val salt = PinHasher.generateSalt()
    val hash = PinHasher.hashPin(newPin, salt)
    db.withTransaction {
      systemDao.updateUser(target.copy(pinSalt = salt, pinHash = hash, failedAttempts = 0, lockedUntil = 0L))
      systemDao.insertAuditLog(
        AuditLog(
          userId = actor.user.id,
          userName = actor.user.fullName,
          action = "CHANGE_PIN",
          entityType = "User",
          entityId = targetUserId,
          summary = "تغيير رمز الدخول PIN للمستخدم ${target.fullName}",
        )
      )
    }
  }

  private fun fullAdminPermissions(userId: Long) = UserPermission(
    userId = userId,
    canManageUsers = true,
    canManageProducts = true,
    canManagePrices = true,
    canCreateSale = true,
    canEditCancelSale = true,
    canCreatePurchase = true,
    canManageExpenses = true,
    canManageWithdrawals = true,
    canAdjustCash = true,
    canViewReports = true,
    canManageBackup = true,
    canManageRemoteConfig = true,
    canDeleteSensitive = true,
  )
}
