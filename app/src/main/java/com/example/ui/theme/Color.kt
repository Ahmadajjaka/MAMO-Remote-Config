package com.example.ui.theme

import androidx.compose.ui.graphics.Color

// Executive Navy, White & Slate Palette (Light)
val MamoNavy = Color(0xFF0F294A)
val MamoNavyLight = Color(0xFF214678)
val MamoSlate = Color(0xFF335C81)
val MamoGold = Color(0xFFC28B2A)
val MamoSurfaceLight = Color(0xFFF5F7FA)
val MamoCardLight = Color(0xFFFFFFFF)
val MamoSurfaceVariantLight = Color(0xFFE7ECF3)
val MamoOutlineLight = Color(0xFFCBD5E1)
val MamoTextPrimaryLight = Color(0xFF0F172A)
val MamoTextSecondaryLight = Color(0xFF475569)

// Executive Navy & Charcoal Palette (Dark)
val MamoNavyBright = Color(0xFF5B9BFF)
val MamoSlateBright = Color(0xFF8FB8E8)
val MamoGoldBright = Color(0xFFE5B454)
val MamoBackgroundDark = Color(0xFF0B1220)
val MamoCardDark = Color(0xFF131D31)
val MamoSurfaceVariantDark = Color(0xFF1D2A42)
val MamoOutlineDark = Color(0xFF2D3F5E)
val MamoTextPrimaryDark = Color(0xFFF1F5F9)
val MamoTextSecondaryDark = Color(0xFF94A3B8)

// Semantic Accounting Colors
val ProfitEmerald = Color(0xFF16794C)
val ProfitEmeraldContainer = Color(0xFFDDF5E8)
val DebtCrimson = Color(0xFFB83232)
val DebtCrimsonContainer = Color(0xFFFCE8E8)
val WarningAmber = Color(0xFFB45309)
val WarningAmberContainer = Color(0xFFFEF3C7)

// Seasonal Theme Presets (overridable by MAMO-Remote-Config)
val RamadanPrimary = Color(0xFF0D4A3A)
val RamadanSecondary = Color(0xFFD4AF37)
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
