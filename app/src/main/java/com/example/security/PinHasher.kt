package com.example.security

import java.security.MessageDigest
import java.security.SecureRandom
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.PBEKeySpec

object PinHasher {
  private const val ITERATIONS = 120_000
  private const val KEY_LENGTH_BITS = 256
  private const val SALT_BYTES = 16

  fun isValidPinFormat(pin: String): Boolean {
    return pin.length in 4..6 && pin.all { it.isDigit() }
  }

  fun generateSalt(): String {
    val salt = ByteArray(SALT_BYTES)
    SecureRandom().nextBytes(salt)
    return toHex(salt)
  }

  fun hashPin(pin: String, saltHex: String): String {
    val salt = fromHex(saltHex)
    val spec = PBEKeySpec(pin.toCharArray(), salt, ITERATIONS, KEY_LENGTH_BITS)
    return try {
      val factory = SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256")
      val derived = factory.generateSecret(spec).encoded
      toHex(derived)
    } finally {
      spec.clearPassword()
    }
  }

  fun verifyPin(pin: String, saltHex: String, expectedHashHex: String): Boolean {
    if (!isValidPinFormat(pin)) return false
    val candidate = fromHex(hashPin(pin, saltHex))
    val expected = fromHex(expectedHashHex)
    return MessageDigest.isEqual(candidate, expected)
  }

  private fun toHex(bytes: ByteArray): String = bytes.joinToString("") { "%02x".format(it) }

  private fun fromHex(hex: String): ByteArray {
    val clean = hex.trim()
    val out = ByteArray(clean.length / 2)
    for (i in out.indices) {
      out[i] = clean.substring(i * 2, i * 2 + 2).toInt(16).toByte()
    }
    return out
  }
}
