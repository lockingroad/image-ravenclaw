package com.example.shared.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

@Immutable
data class StudioExtendedColors(
  val canvasBg: Color = Color(0xFFF6F7F9),
  val panelBg: Color = Color(0xFFFFFFFF),
  val cardBg: Color = Color(0xFFFFFFFF),
  val cardElevatedBg: Color = Color(0xFFEEF1F5),
  val hairline: Color = Color(0xFFE3E7EE),
  val mintAccent: Color = Color(0xFF2563EB),
  val indigoAccent: Color = Color(0xFF0F766E),
  val textPrimary: Color = Color(0xFF181C24),
  val textSecondary: Color = Color(0xFF64748B),
  val warning: Color = Color(0xFFB45309),
  val checkerDark: Color = Color(0xFFE8ECF2),
  val checkerLight: Color = Color(0xFFF8FAFC),
) {
  val primaryAccent: Color get() = mintAccent
  val secondaryAccent: Color get() = indigoAccent
}

val LocalStudioColors = staticCompositionLocalOf { StudioExtendedColors() }
val LocalMonoFontFamily = staticCompositionLocalOf<FontFamily> { FontFamily.Monospace }

private val StudioLightColorScheme =
  lightColorScheme(
    primary = Color(0xFF2563EB),
    onPrimary = Color(0xFFFFFFFF),
    primaryContainer = Color(0xFFDBEAFE),
    onPrimaryContainer = Color(0xFF1E3A8A),
    secondary = Color(0xFF0F766E),
    onSecondary = Color(0xFFFFFFFF),
    secondaryContainer = Color(0xFFCCFBF1),
    onSecondaryContainer = Color(0xFF134E4A),
    tertiary = Color(0xFF475569),
    onTertiary = Color(0xFFFFFFFF),
    background = Color(0xFFF6F7F9),
    onBackground = Color(0xFF181C24),
    surface = Color(0xFFFFFFFF),
    onSurface = Color(0xFF181C24),
    surfaceVariant = Color(0xFFEEF1F5),
    onSurfaceVariant = Color(0xFF64748B),
    outline = Color(0xFFE3E7EE),
    outlineVariant = Color(0xFFEDF0F5),
    error = Color(0xFFDC2626),
    onError = Color(0xFFFFFFFF),
  )

private val StudioShapes =
  Shapes(
    small = RoundedCornerShape(10.dp),
    medium = RoundedCornerShape(14.dp),
    large = RoundedCornerShape(18.dp),
  )

@Composable
fun CutoutStudioTheme(
  displayFontFamily: FontFamily = FontFamily.SansSerif,
  bodyFontFamily: FontFamily = FontFamily.SansSerif,
  monoFontFamily: FontFamily = FontFamily.Monospace,
  content: @Composable () -> Unit,
) {
  val typography =
    Typography(
      headlineMedium =
        TextStyle(
          fontFamily = displayFontFamily,
          fontWeight = FontWeight.SemiBold,
          fontSize = 22.sp,
          lineHeight = 28.sp,
          letterSpacing = (-0.2).sp,
        ),
      titleLarge =
        TextStyle(
          fontFamily = displayFontFamily,
          fontWeight = FontWeight.SemiBold,
          fontSize = 18.sp,
          lineHeight = 24.sp,
        ),
      titleMedium =
        TextStyle(
          fontFamily = displayFontFamily,
          fontWeight = FontWeight.Medium,
          fontSize = 15.sp,
          lineHeight = 21.sp,
        ),
      bodyLarge =
        TextStyle(
          fontFamily = bodyFontFamily,
          fontWeight = FontWeight.Normal,
          fontSize = 15.sp,
          lineHeight = 22.sp,
        ),
      bodyMedium =
        TextStyle(
          fontFamily = bodyFontFamily,
          fontWeight = FontWeight.Normal,
          fontSize = 13.sp,
          lineHeight = 19.sp,
        ),
      labelLarge =
        TextStyle(
          fontFamily = displayFontFamily,
          fontWeight = FontWeight.Medium,
          fontSize = 13.sp,
          lineHeight = 18.sp,
        ),
      labelSmall =
        TextStyle(
          fontFamily = bodyFontFamily,
          fontWeight = FontWeight.Medium,
          fontSize = 11.sp,
          lineHeight = 14.sp,
        ),
    )

  CompositionLocalProvider(
    LocalStudioColors provides StudioExtendedColors(),
    LocalMonoFontFamily provides monoFontFamily,
  ) {
    MaterialTheme(
      colorScheme = StudioLightColorScheme,
      typography = typography,
      shapes = StudioShapes,
      content = content,
    )
  }
}
