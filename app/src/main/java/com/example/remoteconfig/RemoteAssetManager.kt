package com.example.remoteconfig

import android.content.Context
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.net.URI

class RemoteAssetManager(
  context: Context,
  private val httpClient: OkHttpClient,
  private val localStorage: LocalConfigStorage,
) {
  private val assetsDir = File(context.filesDir, "remote_config/assets").apply { mkdirs() }

  data class AssetSyncReport(
    val statuses: Map<String, AssetDownloadInfo>,
    val localPaths: Map<String, String>,
  )

  fun syncAssetsForConfig(config: RemoteStoreConfig, configBaseUri: URI): AssetSyncReport {
    val existingMap = localStorage.loadAssetMap().toMutableMap()
    val requested = linkedMapOf<String, Pair<String, String?>>()

    config.branding.logoUrl?.let { requested["logo"] = it to config.branding.logoSha256 }
    config.branding.splashUrl?.let { requested["splash"] = it to config.branding.splashSha256 }
    config.branding.backgroundUrl?.let { requested["background"] = it to config.branding.backgroundSha256 }
    config.occasion.bannerUrl?.let { requested["occasion_banner"] = it to config.occasion.bannerSha256 }
    config.announcements.filter { it.active }.forEach { ann ->
      ann.imageUrl?.let { requested["promo_${ann.id}"] = it to ann.imageSha256 }
    }

    val statuses = linkedMapOf<String, AssetDownloadInfo>()
    val updatedPaths = linkedMapOf<String, String>()

    for ((key, urlAndHash) in requested) {
      val (rawUrl, expectedSha) = urlAndHash
      val validatedUri = when (val res = RemoteConfigValidator.validateAssetUrl(rawUrl, configBaseUri)) {
        is ValidationResult.Valid -> res.value
        is ValidationResult.Invalid -> {
          statuses[key] = AssetDownloadInfo(key, rawUrl, existingMap[key], "FAILED: ${res.reason}")
          existingMap[key]?.let { updatedPaths[key] = it }
          continue
        }
      }

      val resolvedUrl = validatedUri.toString()
      val ext = resolvedUrl.substringAfterLast('.', "png").lowercase().take(4)
      val cacheKeyHash = RemoteConfigValidator.sha256Hex(resolvedUrl.toByteArray())
      val targetFile = File(assetsDir, "${key}_${cacheKeyHash.take(12)}.$ext")

      // Skip re-downloading if already cached locally and passes SHA-256 check
      if (targetFile.exists() && targetFile.length() > 12L) {
        val matchesHash = expectedSha.isNullOrBlank() ||
          RemoteConfigValidator.sha256Hex(targetFile.readBytes()).equals(expectedSha.trim(), ignoreCase = true)
        if (matchesHash) {
          updatedPaths[key] = targetFile.absolutePath
          statuses[key] = AssetDownloadInfo(key, resolvedUrl, targetFile.absolutePath, "CACHED")
          continue
        }
      }

      val downloadResult = downloadAndVerify(resolvedUrl, expectedSha, targetFile)
      if (downloadResult.isSuccess) {
        val path = targetFile.absolutePath
        updatedPaths[key] = path
        statuses[key] = AssetDownloadInfo(key, resolvedUrl, path, "DOWNLOADED")
      } else {
        existingMap[key]?.let { updatedPaths[key] = it }
        statuses[key] = AssetDownloadInfo(
          key,
          resolvedUrl,
          existingMap[key],
          "FAILED: ${downloadResult.exceptionOrNull()?.message ?: "خطأ في التنزيل"}",
        )
      }
    }

    localStorage.saveAssetMap(updatedPaths)
    return AssetSyncReport(statuses = statuses, localPaths = updatedPaths)
  }

  private fun downloadAndVerify(url: String, expectedSha: String?, targetFile: File): Result<File> = runCatching {
    val request = Request.Builder().url(url).get().build()
    httpClient.newCall(request).execute().use { response ->
      if (!response.isSuccessful) error("HTTP ${response.code}")
      val bytes = response.body?.bytes() ?: error("استجابة فارغة")
      when (val check = RemoteConfigValidator.validateImageBytes(bytes, expectedSha)) {
        is ValidationResult.Invalid -> error(check.reason)
        is ValidationResult.Valid -> {
          val tmp = File(assetsDir, "${targetFile.name}.tmp")
          tmp.writeBytes(check.value)
          if (!tmp.renameTo(targetFile)) {
            targetFile.writeBytes(check.value)
            tmp.delete()
          }
          targetFile
        }
      }
    }
  }
}
