package com.example.backup

import android.content.Context
import android.net.Uri
import android.util.Base64
import com.example.data.local.MamoDatabase
import com.example.remoteconfig.RemoteConfigValidator
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import java.io.File
import java.security.SecureRandom
import javax.crypto.Cipher
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.PBEKeySpec
import javax.crypto.spec.SecretKeySpec

@Serializable
data class BackupEnvelope(
  val magic: String = "MAMO_BKP_V1",
  val encrypted: Boolean,
  val createdAt: Long,
  val sha256Hex: String,
  val saltBase64: String = "",
  val ivBase64: String = "",
  val payloadBase64: String,
)

class EncryptedBackupManager(
  private val context: Context,
  private val databaseProvider: () -> MamoDatabase,
  private val onDatabaseRestored: () -> Unit,
) {
  companion object {
    private const val SQLITE_HEADER = "SQLite format 3\u0000"
    private const val PBKDF2_ITERATIONS = 100_000
  }

  suspend fun exportBackupToUri(uri: Uri, passphrase: String?): Result<Long> = withContext(Dispatchers.IO) {
    runCatching {
      val db = databaseProvider()
      // Checkpoint WAL so the main SQLite file contains all committed transactions
      db.openHelper.writableDatabase.query("PRAGMA wal_checkpoint(FULL)").use { it.moveToFirst() }
      val dbFile = context.getDatabasePath(MamoDatabase.DB_NAME)
      require(dbFile.exists()) { "ملف قاعدة البيانات غير موجود" }

      val rawDbBytes = dbFile.readBytes()
      require(rawDbBytes.size > 100 && rawDbBytes.copyOfRange(0, 16).toString(Charsets.US_ASCII) == SQLITE_HEADER) {
        "بنية قاعدة البيانات غير صالحة للتصدير"
      }
      val sha256 = RemoteConfigValidator.sha256Hex(rawDbBytes)

      val envelope = if (!passphrase.isNullOrBlank()) {
        val salt = ByteArray(16).also { SecureRandom().nextBytes(it) }
        val iv = ByteArray(12).also { SecureRandom().nextBytes(it) }
        val key = deriveKey(passphrase, salt)
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.ENCRYPT_MODE, key, GCMParameterSpec(128, iv))
        val cipherBytes = cipher.doFinal(rawDbBytes)
        BackupEnvelope(
          encrypted = true,
          createdAt = System.currentTimeMillis(),
          sha256Hex = sha256,
          saltBase64 = Base64.encodeToString(salt, Base64.NO_WRAP),
          ivBase64 = Base64.encodeToString(iv, Base64.NO_WRAP),
          payloadBase64 = Base64.encodeToString(cipherBytes, Base64.NO_WRAP),
        )
      } else {
        BackupEnvelope(
          encrypted = false,
          createdAt = System.currentTimeMillis(),
          sha256Hex = sha256,
          payloadBase64 = Base64.encodeToString(rawDbBytes, Base64.NO_WRAP),
        )
      }

      val encoded = RemoteConfigValidator.json.encodeToString(envelope).toByteArray(Charsets.UTF_8)
      context.contentResolver.openOutputStream(uri)?.use { out ->
        out.write(encoded)
        out.flush()
      } ?: error("تعذر فتح مسار الحفظ المختار")

      encoded.size.toLong()
    }
  }

  suspend fun restoreBackupFromUri(uri: Uri, passphrase: String?): Result<Unit> = withContext(Dispatchers.IO) {
    runCatching {
      val jsonBytes = context.contentResolver.openInputStream(uri)?.use { it.readBytes() }
        ?: error("تعذر قراءة ملف النسخة الاحتياطية")
      val envelope = RemoteConfigValidator.json.decodeFromString<BackupEnvelope>(jsonBytes.toString(Charsets.UTF_8))
      require(envelope.magic == "MAMO_BKP_V1") { "صيغة ملف النسخة الاحتياطية غير مدعومة" }

      val rawDbBytes = if (envelope.encrypted) {
        require(!passphrase.isNullOrBlank()) { "هذه النسخة مشفرة — يرجى إدخال كلمة مرور فك التشفير" }
        val salt = Base64.decode(envelope.saltBase64, Base64.NO_WRAP)
        val iv = Base64.decode(envelope.ivBase64, Base64.NO_WRAP)
        val cipherBytes = Base64.decode(envelope.payloadBase64, Base64.NO_WRAP)
        val key = deriveKey(passphrase, salt)
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.DECRYPT_MODE, key, GCMParameterSpec(128, iv))
        runCatching { cipher.doFinal(cipherBytes) }.getOrElse {
          error("كلمة مرور التشفير غير صحيحة أو الملف تالف")
        }
      } else {
        Base64.decode(envelope.payloadBase64, Base64.NO_WRAP)
      }

      // Verify SQLite header & SHA-256 integrity BEFORE touching the live database
      require(rawDbBytes.size > 100 && rawDbBytes.copyOfRange(0, 16).toString(Charsets.US_ASCII) == SQLITE_HEADER) {
        "فشل التحقق من سلامة قاعدة البيانات المستعادة"
      }
      val actualSha = RemoteConfigValidator.sha256Hex(rawDbBytes)
      require(actualSha.equals(envelope.sha256Hex, ignoreCase = true)) {
        "فشل التحقق من البصمة الرقمية SHA-256 — الملف معدل أو تالف"
      }

      val db = databaseProvider()
      val dbFile = context.getDatabasePath(MamoDatabase.DB_NAME)
      val walFile = File("${dbFile.absolutePath}-wal")
      val shmFile = File("${dbFile.absolutePath}-shm")

      db.close()
      if (walFile.exists()) walFile.delete()
      if (shmFile.exists()) shmFile.delete()

      val tempFile = File(dbFile.parentFile, "${MamoDatabase.DB_NAME}.restore.tmp")
      tempFile.writeBytes(rawDbBytes)
      if (!tempFile.renameTo(dbFile)) {
        dbFile.writeBytes(rawDbBytes)
        tempFile.delete()
      }
      onDatabaseRestored()
    }
  }

  private fun deriveKey(passphrase: String, salt: ByteArray): SecretKeySpec {
    val spec = PBEKeySpec(passphrase.toCharArray(), salt, PBKDF2_ITERATIONS, 256)
    return try {
      val factory = SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256")
      val keyBytes = factory.generateSecret(spec).encoded
      SecretKeySpec(keyBytes, "AES")
    } finally {
      spec.clearPassword()
    }
  }
}
