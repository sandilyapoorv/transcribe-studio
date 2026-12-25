package com.transcribestudio.app.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp

/**
 * Exact palette sampled from the user's reference visual:
 * - Acid Lime: #D8F06F
 * - Abyssal Pine Black: #001713
 */
object StudioColors {
    val PineBlack = Color(0xFF001713)
    val PineSurface = Color(0xFF05211C)
    val PineSurfaceElevated = Color(0xFF0A2C25)
    val PineSurfaceHover = Color(0xFF103930)
    val PineBorder = Color(0xFF194037)
    val PineBorderStrong = Color(0xFF28594D)
    val PineGrid = Color(0xFF082620)

    val AcidLime = Color(0xFFD8F06F)
    val AcidLimeDim = Color(0xFFBBD356)
    val AcidLimeSoft = Color(0xFF1D2E18)

    val InkOnLime = Color(0xFF001713)
    val TextPrimary = Color(0xFFF3F8E7)
    val TextSecondary = Color(0xFF9EB5AB)
    val TextMuted = Color(0xFF6B867B)

    val Danger = Color(0xFFFF6B57)
    val DangerContainer = Color(0xFF331412)
}

private val StudioColorScheme = darkColorScheme(
    primary = StudioColors.AcidLime,
    onPrimary = StudioColors.InkOnLime,
    primaryContainer = StudioColors.AcidLimeSoft,
    onPrimaryContainer = StudioColors.AcidLime,
    secondary = StudioColors.AcidLimeDim,
    onSecondary = StudioColors.InkOnLime,
    secondaryContainer = StudioColors.PineSurfaceElevated,
    onSecondaryContainer = StudioColors.AcidLime,
    tertiary = StudioColors.AcidLime,
    onTertiary = StudioColors.InkOnLime,
    background = StudioColors.PineBlack,
    onBackground = StudioColors.TextPrimary,
    surface = StudioColors.PineSurface,
    onSurface = StudioColors.TextPrimary,
    surfaceVariant = StudioColors.PineSurfaceElevated,
    onSurfaceVariant = StudioColors.TextSecondary,
    error = StudioColors.Danger,
    onError = StudioColors.PineBlack,
    errorContainer = StudioColors.DangerContainer,
    onErrorContainer = StudioColors.Danger,
    outline = StudioColors.PineBorderStrong,
    outlineVariant = StudioColors.PineBorder,
)

private val StudioTypography = Typography(
    displaySmall = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Black,
        fontSize = 34.sp,
        lineHeight = 36.sp,
        letterSpacing = (-0.8).sp,
    ),
    headlineSmall = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.ExtraBold,
        fontSize = 22.sp,
        lineHeight = 26.sp,
        letterSpacing = (-0.3).sp,
    ),
    titleLarge = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Black,
        fontSize = 20.sp,
        lineHeight = 24.sp,
        letterSpacing = 0.6.sp,
    ),
    titleMedium = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Bold,
        fontSize = 16.sp,
        lineHeight = 22.sp,
        letterSpacing = 0.1.sp,
    ),
    titleSmall = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Bold,
        fontSize = 14.sp,
        lineHeight = 18.sp,
        letterSpacing = 0.4.sp,
    ),
    bodyMedium = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Normal,
        fontSize = 14.sp,
        lineHeight = 21.sp,
    ),
    bodySmall = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Normal,
        fontSize = 12.sp,
        lineHeight = 17.sp,
    ),
    labelLarge = TextStyle(
        fontFamily = FontFamily.Monospace,
        fontWeight = FontWeight.Bold,
        fontSize = 12.sp,
        letterSpacing = 0.8.sp,
    ),
    labelMedium = TextStyle(
        fontFamily = FontFamily.Monospace,
        fontWeight = FontWeight.Bold,
        fontSize = 11.sp,
        letterSpacing = 0.9.sp,
    ),
    labelSmall = TextStyle(
        fontFamily = FontFamily.Monospace,
        fontWeight = FontWeight.Medium,
        fontSize = 10.sp,
        letterSpacing = 0.7.sp,
    ),
)

@Composable
fun TranscribeStudioTheme(
    content: @Composable () -> Unit,
) {
    MaterialTheme(
        colorScheme = StudioColorScheme,
        typography = StudioTypography,
        content = content,
    )
}
