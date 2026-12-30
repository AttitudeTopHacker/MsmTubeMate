package com.msmmovin.tubemate.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp

object GlassPalette {
    val DeepMidnight = Color(0xFF090D16)
    val SlateMidnight = Color(0xFF111827)
    val IndigoMidnight = Color(0xFF1E1B4B)
    val ModalSurface = Color(0xFF131A2B)

    val ElectricCyan = Color(0xFF00F5D4)
    val AzureBlue = Color(0xFF3A86FF)
    val NeonViolet = Color(0xFF7B2CBF)
    val CoralAccent = Color(0xFFFF3B5C)
    val EmeraldSuccess = Color(0xFF22C55E)
    val AmberWarning = Color(0xFFF59E0B)

    val TextPrimary = Color(0xFFF8FAFC)
    val TextSecondary = Color(0xFF94A3B8)
    val TextMuted = Color(0xFF64748B)

    val GlassFill = Color.White.copy(alpha = 0.08f)
    val GlassFillStrong = Color.White.copy(alpha = 0.13f)
    val GlassBorderStart = Color.White.copy(alpha = 0.24f)
    val GlassBorderEnd = Color.White.copy(alpha = 0.05f)
}

private val MsmColorScheme = darkColorScheme(
    primary = GlassPalette.ElectricCyan,
    onPrimary = GlassPalette.DeepMidnight,
    secondary = GlassPalette.AzureBlue,
    onSecondary = Color.White,
    tertiary = GlassPalette.NeonViolet,
    background = GlassPalette.DeepMidnight,
    onBackground = GlassPalette.TextPrimary,
    surface = GlassPalette.ModalSurface,
    onSurface = GlassPalette.TextPrimary,
    surfaceVariant = Color(0xFF1B2438),
    onSurfaceVariant = GlassPalette.TextSecondary,
    error = GlassPalette.CoralAccent,
    onError = Color.White
)

private val MsmTypography = Typography(
    headlineLarge = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Bold,
        fontSize = 26.sp,
        letterSpacing = (-0.4).sp,
        color = GlassPalette.TextPrimary
    ),
    headlineMedium = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.SemiBold,
        fontSize = 20.sp,
        letterSpacing = (-0.2).sp,
        color = GlassPalette.TextPrimary
    ),
    titleMedium = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.SemiBold,
        fontSize = 16.sp,
        color = GlassPalette.TextPrimary
    ),
    bodyLarge = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Normal,
        fontSize = 15.sp,
        color = GlassPalette.TextPrimary
    ),
    bodyMedium = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Normal,
        fontSize = 13.sp,
        color = GlassPalette.TextSecondary
    ),
    labelMedium = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.SemiBold,
        fontSize = 12.sp,
        letterSpacing = 0.2.sp,
        color = GlassPalette.TextPrimary
    )
)

@Composable
fun MsmTubeMateTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = MsmColorScheme,
        typography = MsmTypography,
        content = content
    )
}
