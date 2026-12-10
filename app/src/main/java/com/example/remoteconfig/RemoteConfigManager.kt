package com.example.remoteconfig

import android.content.Context
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.NetworkType
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.example.BuildConfig
import com.example.MamoApplication
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import java.util.concurrent.TimeUnit

class RemoteConfigManager(
  private val context: Context,
  private val repository: RemoteConfigRepository,
  private val getConfiguredUrl: suspend () -> String,
) {
  private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
  private val _state = MutableStateFlow(RemoteConfigState(configuredUrl = BuildConfig.REMOTE_CONFIG_URL))
  val state: StateFlow<RemoteConfigState> = _state.asStateFlow()

  fun initializeAsync() {
    scope.launch {
      val url = getConfiguredUrl().ifBlank { BuildConfig.REMOTE_CONFIG_URL }
      // 1. Load local config immediately without blocking UI
      _state.value = repository.loadInitialLocalState(url)
      // 2. Schedule periodic WorkManager sync (Android minimum interval: 15 minutes)
      RemoteConfigWorker.schedulePeriodic(context)
      // 3. Perform silent background check
      checkNow(forceDownload = false)
    }
  }

  suspend fun checkNow(forceDownload: Boolean = false): RemoteConfigState {
    val url = getConfiguredUrl().ifBlank { BuildConfig.REMOTE_CONFIG_URL }
    _state.value = _state.value.copy(
      connectionState = RemoteSyncConnectionState.CHECKING,
      configuredUrl = url,
    )
    val result = repository.syncRemoteConfig(url, forceDownload)
    _state.value = result
    return result
  }

  suspend fun applyLocalCachedConfig(): RemoteConfigState {
    val url = getConfiguredUrl().ifBlank { BuildConfig.REMOTE_CONFIG_URL }
    val localState = repository.loadInitialLocalState(url)
    _state.value = localState
    return localState
  }

  suspend fun rollbackPrevious(): RemoteConfigState {
    val url = getConfiguredUrl().ifBlank { BuildConfig.REMOTE_CONFIG_URL }
    val restored = repository.rollbackToPreviousConfig(url)
    _state.value = restored
    return restored
  }
}

class RemoteConfigWorker(
  appContext: Context,
  params: WorkerParameters,
) : CoroutineWorker(appContext, params) {

  override suspend fun doWork(): Result {
    val app = applicationContext as? MamoApplication ?: return Result.success()
    val state = app.remoteConfigManager.checkNow(forceDownload = false)
    return if (state.connectionState == RemoteSyncConnectionState.ERROR_RETAINED_LOCAL) {
      Result.retry()
    } else {
      Result.success()
    }
  }

  companion object {
    private const val WORK_NAME = "mamo_remote_config_15m_sync"

    fun schedulePeriodic(context: Context) {
      val constraints = Constraints.Builder()
        .setRequiredNetworkType(NetworkType.CONNECTED)
                .build()

      val request = PeriodicWorkRequestBuilder<RemoteConfigWorker>(15, TimeUnit.MINUTES)
        .setConstraints(constraints)
        .build()

      WorkManager.getInstance(context).enqueueUniquePeriodicWork(
        WORK_NAME,
        ExistingPeriodicWorkPolicy.UPDATE,
        request,
      )
    }
  }
}
