package com.ranarth.miruproxy.ui

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.ExperimentalTextApi
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.googlefonts.Font
import androidx.compose.ui.text.googlefonts.GoogleFont
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ranarth.miruproxy.R

// "Pastel Magical Library" design system (miruproxy_design_system.md).
val SuccessColor = Color(0xFF4EA87E)
val SuccessContainer = Color(0xFFDFF6EA)
val OnSuccessContainer = Color(0xFF003824)
val FailedColor = Color(0xFFD96B78)
val WarningColor = Color(0xFFE09158)
val WarningContainer = Color(0xFFFFEDE4)
val OnWarningContainer = Color(0xFF713703)
val InfoColor = Color(0xFF9A86C7)

/** Fallback is informational rather than an error, so it uses the spec info lavender. */
val FallbackColor = InfoColor
val TimeoutColor = WarningColor

data class TerminalColors(val background: Color, val text: Color, val accent: Color)

fun terminalColors(dark: Boolean) = if (dark) {
    TerminalColors(Color(0xFF161021), Color(0xFFE9DDFF), Color(0xFFB9A5E8))
} else {
    TerminalColors(Color(0xFFF3ECFF), Color(0xFF352A51), Color(0xFF9A86C7))
}

private val Light = lightColorScheme(
    primary = Color(0xFFB9A5E8), onPrimary = Color(0xFF210E49),
    primaryContainer = Color(0xFFE9DDFF), onPrimaryContainer = Color(0xFF210E49),
    inversePrimary = Color(0xFFB9A5E8),
    secondary = Color(0xFFD6C5F3), onSecondary = Color(0xFF211538),
    secondaryContainer = Color(0xFFEBDDFF), onSecondaryContainer = Color(0xFF211538),
    tertiary = Color(0xFFF5D8E8), onTertiary = Color(0xFF271622),
    tertiaryContainer = Color(0xFFF5D8E8), onTertiaryContainer = Color(0xFF271622),
    background = Color(0xFFF8F5FF), onBackground = Color(0xFF42365E),
    surface = Color(0xFFF8F5FF), onSurface = Color(0xFF42365E),
    surfaceVariant = Color(0xFFF6EDFF), onSurfaceVariant = Color(0xFF645882),
    surfaceTint = Color(0xFFB9A5E8),
    inverseSurface = Color(0xFF241C35), inverseOnSurface = Color(0xFFEFE9FC),
    error = Color(0xFFD96B78), onError = Color(0xFF40000F),
    errorContainer = Color(0xFFFFECED), onErrorContainer = Color(0xFF802635),
    outline = Color(0xFF9588AC), outlineVariant = Color(0xFFE7E0EC),
    scrim = Color(0xFF42365E),
    surfaceBright = Color(0xFFFFFFFF), surfaceDim = Color(0xFFE9DDFF),
    surfaceContainerLowest = Color(0xFFFFFFFF),
    surfaceContainerLow = Color(0xFFFFFFFF),
    surfaceContainer = Color(0xFFF6EDFF),
    surfaceContainerHigh = Color(0xFFE9DDFF),
    surfaceContainerHighest = Color(0xFFE9DDFF),
)

private val Dark = darkColorScheme(
    primary = Color(0xFFB9A5E8), onPrimary = Color(0xFF210E49),
    primaryContainer = Color(0xFF4E3D77), onPrimaryContainer = Color(0xFFE9DDFF),
    inversePrimary = Color(0xFF9A86C7),
    secondary = Color(0xFFD6C5F3), onSecondary = Color(0xFF211538),
    secondaryContainer = Color(0xFF362A4E), onSecondaryContainer = Color(0xFFEBDDFF),
    tertiary = Color(0xFFDBBFCE), onTertiary = Color(0xFF271622),
    tertiaryContainer = Color(0xFF43303E), onTertiaryContainer = Color(0xFFF5D8E8),
    background = Color(0xFF1A1426), onBackground = Color(0xFFEFE9FC),
    surface = Color(0xFF1A1426), onSurface = Color(0xFFEFE9FC),
    surfaceVariant = Color(0xFF2D2442), onSurfaceVariant = Color(0xFFC4B8DB),
    surfaceTint = Color(0xFFB9A5E8),
    inverseSurface = Color(0xFFEFE9FC), inverseOnSurface = Color(0xFF42365E),
    error = Color(0xFFD96B78), onError = Color(0xFF40000F),
    errorContainer = Color(0xFFFFECED), onErrorContainer = Color(0xFF802635),
    outline = Color(0xFF8C7FA8), outlineVariant = Color(0xFF3D3354),
    scrim = Color(0xFF000000),
    surfaceBright = Color(0xFF382E52), surfaceDim = Color(0xFF1A1426),
    surfaceContainerLowest = Color(0xFF241C35),
    surfaceContainerLow = Color(0xFF241C35),
    surfaceContainer = Color(0xFF2D2442),
    surfaceContainerHigh = Color(0xFF382E52),
    surfaceContainerHighest = Color(0xFF382E52),
)

// Downloadable Google Fonts (via Google Play services) instead of bundled TTFs:
// text falls back to the system font until the download finishes, and on
// devices without Play services.
@OptIn(ExperimentalTextApi::class)
private val FontProvider = GoogleFont.Provider(
    providerAuthority = "com.google.android.gms.fonts",
    providerPackage = "com.google.android.gms",
    certificates = R.array.com_google_android_gms_fonts_certs,
)

@OptIn(ExperimentalTextApi::class)
private fun googleFontFamily(name: String, vararg weights: FontWeight) = FontFamily(
    weights.map { weight -> Font(googleFont = GoogleFont(name), fontProvider = FontProvider, weight = weight) },
)

val HeadlineFont = googleFontFamily("Mulish", FontWeight.SemiBold, FontWeight.Bold)

val BodyFont = googleFontFamily("Commissioner", FontWeight.Normal, FontWeight.Medium, FontWeight.SemiBold)

/** API keys, endpoint URLs, model ids, and the Logs terminal. */
val MonoFont = googleFontFamily("Source Code Pro", FontWeight.Normal, FontWeight.Medium)

private val MiruTypography = Typography(
    displayLarge = TextStyle(fontFamily = HeadlineFont, fontWeight = FontWeight.Bold, fontSize = 28.sp, lineHeight = 34.sp, letterSpacing = -0.3.sp),
    displayMedium = TextStyle(fontFamily = HeadlineFont, fontWeight = FontWeight.Bold, fontSize = 28.sp, lineHeight = 34.sp, letterSpacing = -0.3.sp),
    displaySmall = TextStyle(fontFamily = HeadlineFont, fontWeight = FontWeight.Bold, fontSize = 22.sp, lineHeight = 28.sp, letterSpacing = -0.2.sp),
    headlineLarge = TextStyle(fontFamily = HeadlineFont, fontWeight = FontWeight.Bold, fontSize = 28.sp, lineHeight = 34.sp, letterSpacing = -0.3.sp),
    headlineMedium = TextStyle(fontFamily = HeadlineFont, fontWeight = FontWeight.Bold, fontSize = 22.sp, lineHeight = 28.sp, letterSpacing = -0.2.sp),
    headlineSmall = TextStyle(fontFamily = HeadlineFont, fontWeight = FontWeight.Bold, fontSize = 18.sp, lineHeight = 24.sp),
    titleLarge = TextStyle(fontFamily = HeadlineFont, fontWeight = FontWeight.Bold, fontSize = 20.sp, lineHeight = 26.sp),
    titleMedium = TextStyle(fontFamily = HeadlineFont, fontWeight = FontWeight.SemiBold, fontSize = 16.sp, lineHeight = 22.sp),
    titleSmall = TextStyle(fontFamily = HeadlineFont, fontWeight = FontWeight.SemiBold, fontSize = 14.sp, lineHeight = 20.sp),
    bodyLarge = TextStyle(fontFamily = BodyFont, fontWeight = FontWeight.Normal, fontSize = 16.sp, lineHeight = 24.sp),
    bodyMedium = TextStyle(fontFamily = BodyFont, fontWeight = FontWeight.Normal, fontSize = 14.sp, lineHeight = 20.sp),
    bodySmall = TextStyle(fontFamily = BodyFont, fontWeight = FontWeight.Normal, fontSize = 12.sp, lineHeight = 16.sp, letterSpacing = 0.1.sp),
    labelLarge = TextStyle(fontFamily = BodyFont, fontWeight = FontWeight.SemiBold, fontSize = 14.sp, lineHeight = 20.sp, letterSpacing = 0.1.sp),
    labelMedium = TextStyle(fontFamily = BodyFont, fontWeight = FontWeight.SemiBold, fontSize = 12.sp, lineHeight = 16.sp, letterSpacing = 0.2.sp),
    labelSmall = TextStyle(fontFamily = BodyFont, fontWeight = FontWeight.Medium, fontSize = 12.sp, lineHeight = 14.sp, letterSpacing = 0.2.sp),
)

@Composable
fun MiruTheme(dark: Boolean, content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = if (dark) Dark else Light,
        typography = MiruTypography,
        shapes = Shapes(
            extraSmall = RoundedCornerShape(8.dp),
            small = RoundedCornerShape(12.dp),
            medium = RoundedCornerShape(20.dp),
            large = RoundedCornerShape(24.dp),
            extraLarge = RoundedCornerShape(24.dp),
        ),
        content = content,
    )
}
