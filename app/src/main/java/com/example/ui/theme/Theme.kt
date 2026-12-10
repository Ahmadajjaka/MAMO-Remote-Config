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
  val themeMode: String = "default", // default, ramadan, eid, custom
  val primaryHex: String? = null,
  val secondaryHex: String? = null,
  val accentHex: String? = null,
)

private val MamoShapes = Shapes(
  extraSmall = RoundedCornerShape(6.dp),
  small = RoundedCornerShape(10.dp),
  medium = RoundedCornerShape(14.dp),
  large = RoundedCornerShape(18.dp),
  extraLarge = RoundedCornerShape(24.dp),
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

  val resolvedLightPrimary = when (remoteTheme.themeMode.lowercase()) {
    "ramadan" -> customPrimary ?: RamadanPrimary
    "eid" -> customPrimary ?: EidPrimary
    "custom" -> customPrimary ?: MamoNavy
    else -> customPrimary ?: MamoNavy
  }

  val resolvedLightSecondary = when (remoteTheme.themeMode.lowercase()) {
    "ramadan" -> customSecondary ?: RamadanSecondary
    "eid" -> customSecondary ?: EidSecondary
    else -> customSecondary ?: MamoSlate
  }

  val resolvedAccent = customAccent ?: when (remoteTheme.themeMode.lowercase()) {
    "ramadan" -> RamadanSecondary
    "eid" -> EidSecondary
    else -> MamoGold
  }

  val colorScheme = if (darkTheme) {
    darkColorScheme(
      primary = if (remoteTheme.themeMode == "ramadan") Color(0xFF4CC39B) else MamoNavyBright,
      onPrimary = MamoBackgroundDark,
      primaryContainer = resolvedLightPrimary,
      onPrimaryContainer = Color.White,
      secondary = MamoSlateBright,
      onSecondary = MamoBackgroundDark,
      secondaryContainer = Color(0xFF213654),
      onSecondaryContainer = MamoTextPrimaryDark,
      tertiary = MamoGoldBright,
      onTertiary = MamoBackgroundDark,
      background = MamoBackgroundDark,
      onBackground = MamoTextPrimaryDark,
      surface = MamoCardDark,
      onSurface = MamoTextPrimaryDark,
      surfaceVariant = MamoSurfaceVariantDark,
      onSurfaceVariant = MamoTextSecondaryDark,
      outline = MamoOutlineDark,
      error = Color(0xFFF87171),
      onError = MamoBackgroundDark,
      errorContainer = Color(0xFF4C1D1D),
      onErrorContainer = Color(0xFFFECACA),
    )
  } else {
    lightColorScheme(
      primary = resolvedLightPrimary,
      onPrimary = Color.White,
      primaryContainer = Color(0xFFDCE7F5),
      onPrimaryContainer = resolvedLightPrimary,
      secondary = resolvedLightSecondary,
      onSecondary = Color.White,
      secondaryContainer = Color(0xFFE3ECF5),
      onSecondaryContainer = MamoNavy,
      tertiary = resolvedAccent,
      onTertiary = Color.White,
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
      colorScheme = colorScheme,
      typography = MamoTypography,
      shapes = MamoShapes,
      content = content,
    )
  }
}
