package com.example.remoteconfig

import android.content.Context
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.first
import java.io.File

private val Context.remoteConfigDataStore by preferencesDataStore(name = "mamo_remote_config_meta")

class LocalConfigStorage(private val context: Context) {
  private val rootDir = File(context.filesDir, "remote_config").apply { mkdirs() }
  private val activeConfigFile = File(rootDir, "config_active.json")
  private val previousConfigFile = File(rootDir, "config_previous.json")
  private val assetIndexFile = File(rootDir, "asset_index.json")

  companion object {
    private val KEY_ETAG = stringPreferencesKey("etag")
    private val KEY_LAST_CHECK = longPreferencesKey("last_check_at")
    private val KEY_LAST_SUCCESS = longPreferencesKey("last_success_at")
    private val KEY_LAST_ERROR = stringPreferencesKey("last_error")
  }

  fun loadActiveConfig(): RemoteStoreConfig {
    if (!activeConfigFile.exists()) return RemoteStoreConfig()
    return runCatching {
      RemoteConfigValidator.json.decodeFromString<RemoteStoreConfig>(activeConfigFile.readText(Charsets.UTF_8))
    }.getOrElse {
      loadPreviousConfig() ?: RemoteStoreConfig()
    }
  }

  fun loadPreviousConfig(): RemoteStoreConfig? {
    if (!previousConfigFile.exists()) return null
    return runCatching {
      RemoteConfigValidator.json.decodeFromString<RemoteStoreConfig>(previousConfigFile.readText(Charsets.UTF_8))
    }.getOrNull()
  }

  fun hasPreviousConfig(): Boolean = previousConfigFile.exists()

  fun saveConfigAtomically(config: RemoteStoreConfig, rawJson: String) {
    if (activeConfigFile.exists()) {
      activeConfigFile.copyTo(previousConfigFile, overwrite = true)
    }
    val tempFile = File(rootDir, "config_active.tmp")
    tempFile.writeText(rawJson, Charsets.UTF_8)
    if (!tempFile.renameTo(activeConfigFile)) {
      activeConfigFile.writeText(rawJson, Charsets.UTF_8)
      tempFile.delete()
    }
  }

  fun rollbackToPrevious(): RemoteStoreConfig? {
    val prev = loadPreviousConfig() ?: return null
    previousConfigFile.copyTo(activeConfigFile, overwrite = true)
    return prev
  }

  fun loadAssetMap(): Map<String, String> {
    if (!assetIndexFile.exists()) return emptyMap()
    return runCatching {
      RemoteConfigValidator.json.decodeFromString<Map<String, String>>(assetIndexFile.readText(Charsets.UTF_8))
    }.getOrElse { emptyMap() }.filterValues { File(it).exists() }
  }

  fun saveAssetMap(map: Map<String, String>) {
    val encoded = RemoteConfigValidator.json.encodeToString(map)
    assetIndexFile.writeText(encoded, Charsets.UTF_8)
  }

  suspend fun getMetadata(): Triple<String?, Long, Long> {
    val prefs = context.remoteConfigDataStore.data.first()
    return Triple(prefs[KEY_ETAG], prefs[KEY_LAST_CHECK] ?: 0L, prefs[KEY_LAST_SUCCESS] ?: 0L)
  }

  suspend fun getLastError(): String? {
    return context.remoteConfigDataStore.data.first()[KEY_LAST_ERROR]
  }

  suspend fun updateMetadata(
    etag: String? = null,
    lastCheckAt: Long? = null,
    lastSuccessAt: Long? = null,
    lastError: String? = null,
  ) {
    context.remoteConfigDataStore.edit { prefs ->
      if (etag != null) prefs[KEY_ETAG] = etag
      if (lastCheckAt != null) prefs[KEY_LAST_CHECK] = lastCheckAt
      if (lastSuccessAt != null) prefs[KEY_LAST_SUCCESS] = lastSuccessAt
      if (lastError != null) prefs[KEY_LAST_ERROR] = lastError else prefs.remove(KEY_LAST_ERROR)
    }
  }
}
