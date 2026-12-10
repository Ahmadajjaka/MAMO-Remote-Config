package com.example

import android.app.Application
import com.example.backup.EncryptedBackupManager
import com.example.data.local.MamoDatabase
import com.example.data.repository.AuthRepository
import com.example.data.repository.StoreAccountingRepository
import com.example.remoteconfig.LocalConfigStorage
import com.example.remoteconfig.RemoteConfigManager
import com.example.remoteconfig.RemoteConfigRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

class MamoApplication : Application() {
  private val appScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

  @Volatile
  private var _database: MamoDatabase? = null

  val database: MamoDatabase
    get() = _database ?: synchronized(this) {
      _database ?: MamoDatabase.build(this).also { _database = it }
    }

  val authRepository: AuthRepository by lazy { AuthRepository(database) }
  val accountingRepository: StoreAccountingRepository by lazy { StoreAccountingRepository(database) }

  val remoteConfigManager: RemoteConfigManager by lazy {
    val storage = LocalConfigStorage(this)
    val repo = RemoteConfigRepository(this, storage)
    RemoteConfigManager(this, repo) {
      database.systemDao().getAppSettingsOnce()?.remoteConfigUrl?.ifBlank { BuildConfig.REMOTE_CONFIG_URL }
        ?: BuildConfig.REMOTE_CONFIG_URL
    }
  }

  val backupManager: EncryptedBackupManager by lazy {
    EncryptedBackupManager(
      context = this,
      databaseProvider = { database },
      onDatabaseRestored = {
        _database = null
      },
    )
  }

  override fun onCreate() {
    super.onCreate()
    // Non-blocking immediate local remote-config hydration + background check
    remoteConfigManager.initializeAsync()
    // Offline local alerts scan
    appScope.launch {
      runCatching { accountingRepository.runLocalNotificationScan() }
    }
  }
}
