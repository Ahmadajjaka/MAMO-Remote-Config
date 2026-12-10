package com.example.ui.theme

import androidx.compose.ui.graphics.Color

// Ramadan luxury palette: emerald, champagne gold and warm ivory.
val MamoNavy = Color(0xFF075B46)
val MamoNavyLight = Color(0xFF0B765A)
val MamoSlate = Color(0xFF315D50)
val MamoGold = Color(0xFFD6AD57)
val MamoSurfaceLight = Color(0xFFF6F3EB)
val MamoCardLight = Color(0xFFFFFEFA)
val MamoSurfaceVariantLight = Color(0xFFECE8DC)
val MamoOutlineLight = Color(0xFFD8D1C2)
val MamoTextPrimaryLight = Color(0xFF172923)
val MamoTextSecondaryLight = Color(0xFF66766E)

val MamoNavyBright = Color(0xFF72D2AE)
val MamoSlateBright = Color(0xFFB8D7C8)
val MamoGoldBright = Color(0xFFE7C77F)
val MamoBackgroundDark = Color(0xFF0B1713)
val MamoCardDark = Color(0xFF12231C)
val MamoSurfaceVariantDark = Color(0xFF1B3329)
val MamoOutlineDark = Color(0xFF315044)
val MamoTextPrimaryDark = Color(0xFFF4F1E8)
val MamoTextSecondaryDark = Color(0xFFB0C1B7)

val ProfitEmerald = Color(0xFF16845B)
val ProfitEmeraldContainer = Color(0xFFDDF4E8)
val DebtCrimson = Color(0xFFB83B45)
val DebtCrimsonContainer = Color(0xFFFBE8E9)
val WarningAmber = Color(0xFF9A681A)
val WarningAmberContainer = Color(0xFFF7EED9)

val RamadanPrimary = Color(0xFF075B46)
val RamadanSecondary = Color(0xFF123B35)
val EidPrimary = Color(0xFF1A2D6B)
val EidSecondary = Color(0xFFE0A938)

fun parseHexColorOrNull(hex: String?): Color? {
  if (hex.isNullOrBlank()) return null
  val clean = hex.trim().removePrefix("#")
  return runCatching {
    val parsed = clean.toLong(16)
    when (clean.length) {
      6 -> Color(0xFF000000L or parsed)
      8 -> Color(parsed)
      else -> null
    }
  }.getOrNull()
}
