package com.example.remoteconfig

import android.content.Context
import com.example.BuildConfig
import okhttp3.Cache
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.util.concurrent.TimeUnit

class RemoteConfigRepository(
  private val context: Context,
  private val localStorage: LocalConfigStorage,
  private val httpClient: OkHttpClient = createDefaultHttpClient(context),
  private val assetManager: RemoteAssetManager = RemoteAssetManager(context, httpClient, localStorage),
) {
  companion object {
    fun createDefaultHttpClient(context: Context): OkHttpClient {
      val cacheDir = File(context.cacheDir, "remote_http_cache")
      return OkHttpClient.Builder()
        .cache(Cache(cacheDir, 10L * 1024L * 1024L))
        .connectTimeout(12, TimeUnit.SECONDS)
        .readTimeout(18, TimeUnit.SECONDS)
        .followRedirects(false) // Security: do not follow cross-domain redirects blindly
        .build()
    }
  }

  suspend fun loadInitialLocalState(configuredUrl: String): RemoteConfigState {
    val active = localStorage.loadActiveConfig()
    val (etag, lastCheck, lastSuccess) = localStorage.getMetadata()
    val lastErr = localStorage.getLastError()
    val paths = localStorage.loadAssetMap()
    return RemoteConfigState(
      activeConfig = active,
      hasPreviousBackupConfig = localStorage.hasPreviousConfig(),
      connectionState = RemoteSyncConnectionState.IDLE_OFFLINE,
      configuredUrl = configuredUrl,
      etag = etag,
      lastCheckAt = lastCheck,
      lastSuccessAt = lastSuccess,
      lastError = lastErr,
      localAssetPaths = paths,
    )
  }

  suspend fun syncRemoteConfig(configuredUrl: String, forceDownload: Boolean = false): RemoteConfigState {
    val now = System.currentTimeMillis()
    val currentLocal = localStorage.loadActiveConfig()
    val (savedEtag, _, lastSuccess) = localStorage.getMetadata()
    val existingPaths = localStorage.loadAssetMap()

    val validatedUri = when (val urlCheck = RemoteConfigValidator.validateConfigUrl(configuredUrl)) {
      is ValidationResult.Valid -> urlCheck.value
      is ValidationResult.Invalid -> {
        localStorage.updateMetadata(lastCheckAt = now, lastError = urlCheck.reason)
        return RemoteConfigState(
          activeConfig = currentLocal,
          hasPreviousBackupConfig = localStorage.hasPreviousConfig(),
          connectionState = RemoteSyncConnectionState.ERROR_RETAINED_LOCAL,
          configuredUrl = configuredUrl,
          etag = savedEtag,
          lastCheckAt = now,
          lastSuccessAt = lastSuccess,
          lastError = urlCheck.reason,
          localAssetPaths = existingPaths,
        )
      }
    }

    return runCatching {
      val reqBuilder = Request.Builder().url(validatedUri.toString()).get()
      if (!forceDownload && !savedEtag.isNullOrBlank()) {
        reqBuilder.header("If-None-Match", savedEtag)
      }
      httpClient.newCall(reqBuilder.build()).execute().use { response ->
        if (response.code == 304) {
          val assetReport = assetManager.syncAssetsForConfig(currentLocal, validatedUri)
          localStorage.updateMetadata(lastCheckAt = now, lastSuccessAt = now, lastError = null)
          return@use RemoteConfigState(
            activeConfig = currentLocal,
            hasPreviousBackupConfig = localStorage.hasPreviousConfig(),
            connectionState = RemoteSyncConnectionState.UP_TO_DATE,
            configuredUrl = configuredUrl,
            etag = savedEtag,
            lastCheckAt = now,
            lastSuccessAt = now,
            lastError = null,
            assetStatuses = assetReport.statuses,
            localAssetPaths = assetReport.localPaths,
          )
        }

        if (!response.isSuccessful) {
          error("تعذر جلب الإعدادات (HTTP ${response.code})")
        }

        val rawBytes = response.body?.bytes() ?: error("استجابة خالية من الخادم")
        val parsed = when (val v = RemoteConfigValidator.parseAndValidateConfig(rawBytes, BuildConfig.VERSION_CODE, validatedUri)) {
          is ValidationResult.Invalid -> error(v.reason)
          is ValidationResult.Valid -> v.value
        }

        val newEtag = response.header("ETag") ?: savedEtag
        val assetReport = assetManager.syncAssetsForConfig(parsed, validatedUri)

        val shouldApply = forceDownload || parsed.configVersion >= currentLocal.configVersion
        if (shouldApply) {
          localStorage.saveConfigAtomically(parsed, rawBytes.toString(Charsets.UTF_8))
        }
        localStorage.updateMetadata(etag = newEtag, lastCheckAt = now, lastSuccessAt = now, lastError = null)

        val finalConfig = if (shouldApply) parsed else currentLocal
        val stateEnum = if (parsed.configVersion > currentLocal.configVersion || forceDownload) {
          RemoteSyncConnectionState.UPDATED
        } else {
          RemoteSyncConnectionState.UP_TO_DATE
        }

        RemoteConfigState(
          activeConfig = finalConfig,
          hasPreviousBackupConfig = localStorage.hasPreviousConfig(),
          connectionState = stateEnum,
          configuredUrl = configuredUrl,
          etag = newEtag,
          lastCheckAt = now,
          lastSuccessAt = now,
          lastError = null,
          assetStatuses = assetReport.statuses,
          localAssetPaths = assetReport.localPaths,
        )
      }
    }.getOrElse { err ->
      val msg = err.message ?: "لا يوجد اتصال بالإنترنت — تم الإبقاء على الإعدادات المحلية"
      localStorage.updateMetadata(lastCheckAt = now, lastError = msg)
      RemoteConfigState(
        activeConfig = currentLocal,
        hasPreviousBackupConfig = localStorage.hasPreviousConfig(),
        connectionState = RemoteSyncConnectionState.ERROR_RETAINED_LOCAL,
        configuredUrl = configuredUrl,
        etag = savedEtag,
        lastCheckAt = now,
        lastSuccessAt = lastSuccess,
        lastError = msg,
        localAssetPaths = existingPaths,
      )
    }
  }

  suspend fun rollbackToPreviousConfig(configuredUrl: String): RemoteConfigState {
    val restored = localStorage.rollbackToPrevious() ?: localStorage.loadActiveConfig()
    val (etag, lastCheck, lastSuccess) = localStorage.getMetadata()
    return RemoteConfigState(
      activeConfig = restored,
      hasPreviousBackupConfig = localStorage.hasPreviousConfig(),
      connectionState = RemoteSyncConnectionState.IDLE_OFFLINE,
      configuredUrl = configuredUrl,
      etag = etag,
      lastCheckAt = lastCheck,
      lastSuccessAt = lastSuccess,
      localAssetPaths = localStorage.loadAssetMap(),
    )
  }
}
