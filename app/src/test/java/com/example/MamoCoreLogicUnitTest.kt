package com.example

import com.example.domain.accounting.MoneyMath
import com.example.remoteconfig.RemoteConfigValidator
import com.example.remoteconfig.ValidationResult
import com.example.security.PinHasher
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.net.URI

class MamoCoreLogicUnitTest {

  @Test
  fun `moving weighted average cost and dual currency exact math`() {
    // 10 units @ 1,000 SYP + 10 units @ 2,000 SYP = 20 units @ 1,500 SYP
    val wac = MoneyMath.calculateMovingWeightedAverageCost(
      currentQtyMilli = 10_000L,
      currentWacSypMinor = 100_000L,
      purchasedQtyMilli = 10_000L,
      purchaseNetTotalSypMinor = 2_000_000L,
    )
    assertEquals(150_000L, wac)

    // COGS for 5 units = 5 * 1,500 SYP = 7,500 SYP (750,000 minor)
    val cogs = MoneyMath.calculateCogsSypMinor(5_000L, wac)
    assertEquals(750_000L, cogs)

    // USD to SYP: $12.50 (1250 cents) @ 15,000 SYP (1,500,000 scaled100) = 187,500 SYP (18,750,000 minor)
    val sypMinor = MoneyMath.toBaseSypMinor(1250L, "USD", 1_500_000L)
    assertEquals(18_750_000L, sypMinor)
  }

  @Test
  fun `pin hashing enforces 4 to 6 digits and verifies salted PBKDF2`() {
    assertFalse(PinHasher.isValidPinFormat("123"))
    assertFalse(PinHasher.isValidPinFormat("1234567"))
    assertFalse(PinHasher.isValidPinFormat("12ab"))
    assertTrue(PinHasher.isValidPinFormat("4829"))
    assertTrue(PinHasher.isValidPinFormat("482910"))

    val salt = PinHasher.generateSalt()
    val hash = PinHasher.hashPin("4829", salt)
    assertTrue(PinHasher.verifyPin("4829", salt, hash))
    assertFalse(PinHasher.verifyPin("9999", salt, hash))
  }

  @Test
  fun `remote config validator enforces security rules and parses ramadan theme`() {
    val trustedUri = URI("https://ahmadmamo.github.io/MAMO-Remote-Config/config.json")
    assertTrue(RemoteConfigValidator.validateConfigUrl("https://ahmadmamo.github.io/MAMO-Remote-Config/config.json") is ValidationResult.Valid)
    assertTrue(RemoteConfigValidator.validateConfigUrl("http://ahmadmamo.github.io/MAMO-Remote-Config/config.json") is ValidationResult.Invalid)
    assertTrue(RemoteConfigValidator.validateConfigUrl("https://untrusted.example.com/config.json") is ValidationResult.Invalid)
    assertTrue(RemoteConfigValidator.validateAssetUrl("https://ahmadmamo.github.io/MAMO-Remote-Config/evil.dex", trustedUri) is ValidationResult.Invalid)
    assertTrue(RemoteConfigValidator.validateAssetUrl("https://ahmadmamo.github.io/MAMO-Remote-Config/app.js", trustedUri) is ValidationResult.Invalid)
    assertTrue(RemoteConfigValidator.validateAssetUrl("https://ahmadmamo.github.io/MAMO-Remote-Config/assets/logo/mamo.png", trustedUri) is ValidationResult.Valid)

    val pngHeader = byteArrayOf(0x89.toByte(), 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A, 0, 0, 0, 0, 1)
    val expectedHash = RemoteConfigValidator.sha256Hex(pngHeader)
    assertTrue(RemoteConfigValidator.validateImageBytes(pngHeader, expectedHash) is ValidationResult.Valid)
    assertTrue(RemoteConfigValidator.validateImageBytes(pngHeader, "deadbeef") is ValidationResult.Invalid)

    val ramadanJson = """
      {
        "config_version": 3,
        "min_app_version_code": 1,
        "theme": { "mode": "ramadan", "primary_hex": "#0D4A3A", "secondary_hex": "#D4AF37", "accent_hex": "#D4AF37" },
        "occasion": { "enabled": true, "title": "رمضان كريم", "message": "كل عام وأنتم بخير", "badge_text": "رمضان" }
      }
    """.trimIndent()
    val parsed = RemoteConfigValidator.parseAndValidateConfig(ramadanJson.toByteArray(), 1, trustedUri)
    assertTrue(parsed is ValidationResult.Valid)
    assertEquals("ramadan", (parsed as ValidationResult.Valid).value.theme.mode)

    val newerVersionJson = """{ "config_version": 4, "min_app_version_code": 99 }"""
    assertTrue(RemoteConfigValidator.parseAndValidateConfig(newerVersionJson.toByteArray(), 1, trustedUri) is ValidationResult.Invalid)
  }
}
