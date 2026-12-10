package com.example.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp

data class RemoteThemeOverride(
  val themeMode: String = "default",
  val primaryHex: String? = null,
  val secondaryHex: String? = null,
  val accentHex: String? = null,
)

private val MamoShapes = Shapes(
  extraSmall = RoundedCornerShape(10.dp),
  small = RoundedCornerShape(14.dp),
  medium = RoundedCornerShape(18.dp),
  large = RoundedCornerShape(24.dp),
  extraLarge = RoundedCornerShape(30.dp),
)

@Composable
fun MamoStoreTheme(
  darkTheme: Boolean = isSystemInDarkTheme(),
  remoteTheme: RemoteThemeOverride = RemoteThemeOverride(),
  content: @Composable () -> Unit,
) {
  val customPrimary = parseHexColorOrNull(remoteTheme.primaryHex)
  val customSecondary = parseHexColorOrNull(remoteTheme.secondaryHex)
  val customAccent = parseHexColorOrNull(remoteTheme.accentHex)
  val isRamadan = remoteTheme.themeMode.equals("ramadan", ignoreCase = true)
  val isEid = remoteTheme.themeMode.equals("eid", ignoreCase = true)

  val primary = when {
    customPrimary != null -> customPrimary
    isRamadan -> RamadanPrimary
    isEid -> EidPrimary
    else -> MamoNavy
  }
  val secondary = when {
    customSecondary != null -> customSecondary
    isRamadan -> RamadanSecondary
    isEid -> EidSecondary
    else -> MamoSlate
  }
  val accent = customAccent ?: if (isRamadan || isEid) MamoGold else MamoGold

  val scheme = if (darkTheme) {
    darkColorScheme(
      primary = MamoNavyBright,
      onPrimary = MamoBackgroundDark,
      primaryContainer = Color(0xFF194B3A),
      onPrimaryContainer = Color(0xFFE0F4E9),
      secondary = MamoSlateBright,
      onSecondary = MamoBackgroundDark,
      secondaryContainer = MamoSurfaceVariantDark,
      onSecondaryContainer = MamoTextPrimaryDark,
      tertiary = MamoGoldBright,
      onTertiary = Color(0xFF30230A),
      background = MamoBackgroundDark,
      onBackground = MamoTextPrimaryDark,
      surface = MamoCardDark,
      onSurface = MamoTextPrimaryDark,
      surfaceVariant = MamoSurfaceVariantDark,
      onSurfaceVariant = MamoTextSecondaryDark,
      outline = MamoOutlineDark,
      error = Color(0xFFFF8A91),
      onError = Color(0xFF3B090D),
      errorContainer = Color(0xFF5A2027),
      onErrorContainer = Color(0xFFFFDADD),
    )
  } else {
    lightColorScheme(
      primary = primary,
      onPrimary = Color.White,
      primaryContainer = Color(0xFFDCEDE4),
      onPrimaryContainer = Color(0xFF103D30),
      secondary = secondary,
      onSecondary = Color.White,
      secondaryContainer = Color(0xFFE7EDE7),
      onSecondaryContainer = Color(0xFF203B32),
      tertiary = accent,
      onTertiary = Color(0xFF30230A),
      background = MamoSurfaceLight,
      onBackground = MamoTextPrimaryLight,
      surface = MamoCardLight,
      onSurface = MamoTextPrimaryLight,
      surfaceVariant = MamoSurfaceVariantLight,
      onSurfaceVariant = MamoTextSecondaryLight,
      outline = MamoOutlineLight,
      error = DebtCrimson,
      onError = Color.White,
      errorContainer = DebtCrimsonContainer,
      onErrorContainer = DebtCrimson,
    )
  }

  CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
    MaterialTheme(
      colorScheme = scheme,
      typography = MamoTypography,
      shapes = MamoShapes,
      content = content,
    )
  }
}
