package com.example.remoteconfig

import com.example.BuildConfig
import kotlinx.serialization.json.Json
import java.net.URI
import java.security.MessageDigest

sealed interface ValidationResult<out T> {
  data class Valid<T>(val value: T) : ValidationResult<T>
  data class Invalid(val reason: String) : ValidationResult<Nothing>
}

object RemoteConfigValidator {
  const val MAX_CONFIG_BYTES = 512 * 1024 // 512 KB
  const val MAX_IMAGE_BYTES = 4 * 1024 * 1024 // 4 MB

  private val forbiddenExtensions = listOf(".dex", ".jar", ".apk", ".so", ".js", ".mjs", ".html", ".htm", ".sh", ".bat")
  private val allowedThemes = setOf("default", "ramadan", "eid", "custom")
  private val hexColorRegex = Regex("^#([0-9a-fA-F]{6}|[0-9a-fA-F]{8})$")

  val json = Json {
    ignoreUnknownKeys = true
    isLenient = false
    coerceInputValues = true
  }

  fun validateConfigUrl(urlString: String, extraAllowedHost: String? = null): ValidationResult<URI> {
    val trimmed = urlString.trim()
    if (trimmed.isEmpty()) return ValidationResult.Invalid("رابط الإعدادات فارغ")
    val uri = runCatching { URI(trimmed) }.getOrNull()
      ?: return ValidationResult.Invalid("صيغة الرابط غير صالحة")
    if (!uri.scheme.equals("https", ignoreCase = true)) {
      return ValidationResult.Invalid("يجب استخدام HTTPS فقط للاتصال بالخادم البعيد")
    }
    val host = uri.host?.lowercase() ?: return ValidationResult.Invalid("اسم النطاق مفقود")
    if (!isTrustedHost(host, extraAllowedHost)) {
      return ValidationResult.Invalid("نطاق غير موثوق: $host — يُسمح فقط بنطاقات GitHub Pages المعتمدة")
    }
    val pathLower = uri.path?.lowercase().orEmpty()
    if (forbiddenExtensions.any { pathLower.endsWith(it) }) {
      return ValidationResult.Invalid("نوع الملف مرفوض أمنياً")
    }
    return ValidationResult.Valid(uri)
  }

  fun validateAssetUrl(assetUrl: String, configBaseUri: URI): ValidationResult<URI> {
    val trimmed = assetUrl.trim()
    if (trimmed.isEmpty()) return ValidationResult.Invalid("رابط الأصل فارغ")
    val resolved = runCatching {
      if (trimmed.startsWith("https://", ignoreCase = true)) URI(trimmed)
      else if (trimmed.startsWith("http://", ignoreCase = true)) return ValidationResult.Invalid("الروابط غير المشفرة HTTP مرفوضة")
      else configBaseUri.resolve(trimmed.trimStart('/'))
    }.getOrNull() ?: return ValidationResult.Invalid("تعذر تحليل رابط الأصل")

    if (!resolved.scheme.equals("https", ignoreCase = true)) {
      return ValidationResult.Invalid("يجب أن يكون رابط الصورة HTTPS")
    }
    val host = resolved.host?.lowercase() ?: return ValidationResult.Invalid("نطاق الصورة مفقود")
    if (!isTrustedHost(host, configBaseUri.host)) {
      return ValidationResult.Invalid("تم رفض رابط صورة من نطاق غير موثوق: $host")
    }
    val pathLower = resolved.path?.lowercase().orEmpty()
    if (forbiddenExtensions.any { pathLower.endsWith(it) }) {
      return ValidationResult.Invalid("امتداد الملف محظور: $pathLower")
    }
    val allowedImageExt = pathLower.endsWith(".png") || pathLower.endsWith(".jpg") || pathLower.endsWith(".jpeg") || pathLower.endsWith(".webp")
    if (!allowedImageExt) {
      return ValidationResult.Invalid("يُسمح فقط بملفات الصور PNG/JPG/WEBP")
    }
    return ValidationResult.Valid(resolved)
  }

  fun parseAndValidateConfig(
    rawBytes: ByteArray,
    currentAppVersionCode: Int,
    configBaseUri: URI,
  ): ValidationResult<RemoteStoreConfig> {
    if (rawBytes.isEmpty()) return ValidationResult.Invalid("ملف config.json فارغ")
    if (rawBytes.size > MAX_CONFIG_BYTES) return ValidationResult.Invalid("تجاوز حجم config.json الحد الأقصى المسموح (512 كيلوبايت)")

    val text = rawBytes.toString(Charsets.UTF_8)
    val config = runCatching { json.decodeFromString<RemoteStoreConfig>(text) }.getOrElse {
      return ValidationResult.Invalid("بنية ملف JSON غير صالحة: ${it.message}")
    }

    if (config.configVersion < 1) {
      return ValidationResult.Invalid("رقم إصدار الإعدادات config_version غير صالح")
    }
    if (config.minAppVersionCode > currentAppVersionCode) {
      return ValidationResult.Invalid("الإعدادات تتطلب نسخة أحدث من التطبيق (الإصدار المطلوب: ${config.minAppVersionCode})")
    }
    if (config.theme.mode.lowercase() !in allowedThemes) {
      return ValidationResult.Invalid("نمط الثيم غير مدعوم: ${config.theme.mode}")
    }
    listOfNotNull(config.theme.primaryHex, config.theme.secondaryHex, config.theme.accentHex).forEach { hex ->
      if (!hexColorRegex.matches(hex.trim())) {
        return ValidationResult.Invalid("كود اللون غير صالح: $hex")
      }
    }

    // Validate all declared asset URLs up front
    val urlsToCheck = buildList {
      config.branding.logoUrl?.let { add(it) }
      config.branding.splashUrl?.let { add(it) }
      config.branding.backgroundUrl?.let { add(it) }
      config.occasion.bannerUrl?.let { add(it) }
      config.announcements.forEach { ann -> ann.imageUrl?.let { add(it) } }
    }
    for (u in urlsToCheck) {
      val res = validateAssetUrl(u, configBaseUri)
      if (res is ValidationResult.Invalid) return res
    }

    return ValidationResult.Valid(config)
  }

  fun validateImageBytes(bytes: ByteArray, expectedSha256: String? = null): ValidationResult<ByteArray> {
    if (bytes.size < 12) return ValidationResult.Invalid("ملف الصورة تالف أو صغير جداً")
    if (bytes.size > MAX_IMAGE_BYTES) return ValidationResult.Invalid("تجاوز حجم الصورة الحد المسموح (4 ميغابايت)")

    val isPng = bytes[0] == 0x89.toByte() && bytes[1] == 0x50.toByte() && bytes[2] == 0x4E.toByte() && bytes[3] == 0x47.toByte()
    val isJpeg = bytes[0] == 0xFF.toByte() && bytes[1] == 0xD8.toByte() && bytes[2] == 0xFF.toByte()
    val isWebp = bytes[0] == 'R'.code.toByte() && bytes[1] == 'I'.code.toByte() && bytes[2] == 'F'.code.toByte() && bytes[3] == 'F'.code.toByte()
    if (!isPng && !isJpeg && !isWebp) {
      return ValidationResult.Invalid("توقيع الملف لا يطابق صورة PNG أو JPEG أو WEBP")
    }

    if (!expectedSha256.isNullOrBlank()) {
      val actual = sha256Hex(bytes)
      if (!actual.equals(expectedSha256.trim(), ignoreCase = true)) {
        return ValidationResult.Invalid("فشل التحقق من بصمة SHA-256 للصورة")
      }
    }
    return ValidationResult.Valid(bytes)
  }

  fun sha256Hex(bytes: ByteArray): String {
    val digest = MessageDigest.getInstance("SHA-256").digest(bytes)
    return digest.joinToString("") { "%02x".format(it) }
  }

  private fun isTrustedHost(host: String, extraAllowedHost: String?): Boolean {
    val allowedTokens = BuildConfig.ALLOWED_REMOTE_HOSTS.split(",").map { it.trim().lowercase() }.filter { it.isNotEmpty() }
    val matchesConfigured = allowedTokens.any { token ->
      host == token || host.endsWith(".$token")
    }
    val matchesExtra = extraAllowedHost != null && host == extraAllowedHost.lowercase()
    return matchesConfigured || matchesExtra
  }
}
