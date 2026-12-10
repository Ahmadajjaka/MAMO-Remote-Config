package com.example.data.local.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import com.example.data.local.entity.AppSettings
import com.example.data.local.entity.AuditLog
import com.example.data.local.entity.Notification
import com.example.data.local.entity.User
import com.example.data.local.entity.UserPermission
import kotlinx.coroutines.flow.Flow

@Dao
interface SystemDao {
  // Users & Permissions
  @Query("SELECT * FROM users ORDER BY role ASC, fullName ASC")
  fun observeUsers(): Flow<List<User>>

  @Query("SELECT * FROM users WHERE isActive = 1 ORDER BY role ASC, fullName ASC")
  fun observeActiveUsers(): Flow<List<User>>

  @Query("SELECT COUNT(*) FROM users")
  suspend fun countUsers(): Int

  @Query("SELECT * FROM users WHERE id = :id LIMIT 1")
  suspend fun getUserById(id: Long): User?

  @Query("SELECT * FROM users WHERE username = :username LIMIT 1")
  suspend fun getUserByUsername(username: String): User?

  @Insert(onConflict = OnConflictStrategy.ABORT)
  suspend fun insertUser(user: User): Long

  @Update
  suspend fun updateUser(user: User)

  @Insert(onConflict = OnConflictStrategy.REPLACE)
  suspend fun upsertPermission(permission: UserPermission)

  @Query("SELECT * FROM user_permissions WHERE userId = :userId LIMIT 1")
  suspend fun getPermissionsForUser(userId: Long): UserPermission?

  @Query("SELECT * FROM user_permissions WHERE userId = :userId LIMIT 1")
  fun observePermissionsForUser(userId: Long): Flow<UserPermission?>

  @Query("SELECT * FROM user_permissions")
  fun observeAllPermissions(): Flow<List<UserPermission>>

  // Notifications
  @Insert
  suspend fun insertNotification(notification: Notification): Long

  @Query("SELECT * FROM notifications ORDER BY createdAt DESC LIMIT 100")
  fun observeNotifications(): Flow<List<Notification>>

  @Query("SELECT COUNT(*) FROM notifications WHERE isRead = 0")
  fun observeUnreadNotificationCount(): Flow<Int>

  @Query("UPDATE notifications SET isRead = 1 WHERE id = :id")
  suspend fun markNotificationRead(id: Long)

  @Query("UPDATE notifications SET isRead = 1")
  suspend fun markAllNotificationsRead()

  @Query("SELECT COUNT(*) FROM notifications WHERE type = :type AND referenceId = :referenceId AND isRead = 0 AND createdAt >= :sinceTime")
  suspend fun countRecentUnreadAlert(type: String, referenceId: Long, sinceTime: Long): Int

  // Audit Log
  @Insert
  suspend fun insertAuditLog(log: AuditLog): Long

  @Query("SELECT * FROM audit_logs ORDER BY createdAt DESC LIMIT 200")
  fun observeAuditLogs(): Flow<List<AuditLog>>

  // App Settings
  @Insert(onConflict = OnConflictStrategy.REPLACE)
  suspend fun upsertAppSettings(settings: AppSettings)

  @Query("SELECT * FROM app_settings WHERE id = 1 LIMIT 1")
  fun observeAppSettings(): Flow<AppSettings?>

  @Query("SELECT * FROM app_settings WHERE id = 1 LIMIT 1")
  suspend fun getAppSettingsOnce(): AppSettings?
}
