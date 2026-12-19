package com.novaos.launcher.ui

import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.Typography
import androidx.tv.material3.darkColorScheme
import com.novaos.launcher.R

/** The accent colour. Change it here to recolour focus rings, logo and highlights; also change @color/accent (banner, app icon). */
val Accent = Color(0xFF6E8BFF)

object NovaColors {
    val Background = Color(0xFF0B0E13)
    val Surface = Color(0xFF151A22)
    val SurfaceHigh = Color(0xFF1C2330)
    val Border = Color(0xFF2A313D)
    val Text = Color(0xFFEEF1F6)
    val TextSecondary = Color(0xFFB8C0CC)
    val TextTertiary = Color(0xFF8C95A3)
    /** Light secondary text over the sky in the Main and Saver H mockups. */
    val TextOnSky = Color(0xFFD5DAE2)
    /** Focused or selected row/tile of the mockups: rgba(40,48,64,0.95). */
    val SurfaceFocus = Color(0xF2283040)
    /** Inline validation errors. */
    val Error = Color(0xFFFF8A80)

    /** Main menu tiles, in menu order. */
    val Tiles = listOf(
        Color(0xFF4C6EF5), Color(0xFFE8590C), Color(0xFF12B886), Color(0xFFF59F00),
        Color(0xFF7950F2), Color(0xFF1C7ED6), Color(0xFF5C677D),
    )
}

val Manrope = FontFamily(
    Font(R.font.manrope_600, FontWeight.SemiBold),
    Font(R.font.manrope_700, FontWeight.Bold),
    Font(R.font.manrope_800, FontWeight.ExtraBold),
)

val Inter = FontFamily(
    Font(R.font.inter_400, FontWeight.Normal),
    Font(R.font.inter_500, FontWeight.Medium),
    Font(R.font.inter_600, FontWeight.SemiBold),
)

// Sizes are for the TV canvas of 960x540 dp (1080p at xhdpi).
private val NovaTypography = Typography(
    displayLarge = TextStyle(fontFamily = Manrope, fontWeight = FontWeight.Bold, fontSize = 56.sp, lineHeight = 62.sp),
    displayMedium = TextStyle(fontFamily = Manrope, fontWeight = FontWeight.Bold, fontSize = 40.sp, lineHeight = 46.sp),
    displaySmall = TextStyle(fontFamily = Manrope, fontWeight = FontWeight.Bold, fontSize = 32.sp, lineHeight = 38.sp),
    headlineLarge = TextStyle(fontFamily = Manrope, fontWeight = FontWeight.Bold, fontSize = 28.sp, lineHeight = 34.sp),
    headlineMedium = TextStyle(fontFamily = Manrope, fontWeight = FontWeight.Bold, fontSize = 24.sp, lineHeight = 30.sp),
    headlineSmall = TextStyle(fontFamily = Manrope, fontWeight = FontWeight.SemiBold, fontSize = 20.sp, lineHeight = 26.sp),
    titleLarge = TextStyle(fontFamily = Manrope, fontWeight = FontWeight.Bold, fontSize = 18.sp, lineHeight = 24.sp),
    titleMedium = TextStyle(fontFamily = Manrope, fontWeight = FontWeight.SemiBold, fontSize = 15.sp, lineHeight = 20.sp),
    titleSmall = TextStyle(fontFamily = Manrope, fontWeight = FontWeight.SemiBold, fontSize = 13.sp, lineHeight = 18.sp),
    bodyLarge = TextStyle(fontFamily = Inter, fontWeight = FontWeight.Normal, fontSize = 15.sp, lineHeight = 21.sp),
    bodyMedium = TextStyle(fontFamily = Inter, fontWeight = FontWeight.Normal, fontSize = 13.sp, lineHeight = 18.sp),
    bodySmall = TextStyle(fontFamily = Inter, fontWeight = FontWeight.Normal, fontSize = 11.sp, lineHeight = 15.sp),
    labelLarge = TextStyle(fontFamily = Inter, fontWeight = FontWeight.SemiBold, fontSize = 13.sp, lineHeight = 18.sp),
    labelMedium = TextStyle(fontFamily = Inter, fontWeight = FontWeight.Medium, fontSize = 11.sp, lineHeight = 15.sp),
    labelSmall = TextStyle(fontFamily = Inter, fontWeight = FontWeight.Medium, fontSize = 10.sp, lineHeight = 14.sp),
)

@Composable
fun NovaTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = darkColorScheme(
            primary = Accent,
            onPrimary = NovaColors.Text,
            background = NovaColors.Background,
            onBackground = NovaColors.Text,
            surface = NovaColors.Surface,
            onSurface = NovaColors.Text,
            surfaceVariant = NovaColors.SurfaceHigh,
            onSurfaceVariant = NovaColors.TextSecondary,
            border = NovaColors.Border,
        ),
        typography = NovaTypography,
        content = content,
    )
}
