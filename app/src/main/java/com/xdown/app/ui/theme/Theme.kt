package com.xdown.app.ui.theme

import android.graphics.Typeface
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

// Палитра «редакционная медиа-мастерская»
val SignalOrange = Color(0xFFBC3511)
val Paper = Color(0xFFF5F1E8)
val Graphite = Color(0xFF0E0E10)
val Ink = Color(0xFF16161A)
val MediaOverlay = Graphite.copy(alpha = .84f)
val OnMediaOverlay = Paper
val LocalAppTheme = staticCompositionLocalOf { AppTheme.DARK }

private val LightColors = lightColorScheme(
    primary = SignalOrange,
    onPrimary = Color.White,
    primaryContainer = Color(0xFFFFE0D6),
    onPrimaryContainer = Color(0xFF5A1500),
    secondary = Color(0xFF514B43),
    onSecondary = Color.White,
    secondaryContainer = Color(0xFFE9E2D6),
    onSecondaryContainer = Ink,
    background = Paper,
    onBackground = Ink,
    surface = Color(0xFFFBF8F1),
    onSurface = Ink,
    surfaceVariant = Color(0xFFEEE8DC),
    onSurfaceVariant = Color(0xFF615E57),
    outline = Color(0xFF8B8275),
    outlineVariant = Color(0xFFE0D9CC),
    error = Color(0xFFBF2A16),
    onError = Color.White,
    errorContainer = Color(0xFFFFDAD3),
    onErrorContainer = Color(0xFF410E00),
    surfaceContainerLowest = Color(0xFFFFFFFF),
    surfaceContainerLow = Color(0xFFF8F4EC),
    surfaceContainer = Color(0xFFF0EBE0),
    surfaceContainerHigh = Color(0xFFEAE4D8),
    surfaceContainerHighest = Color(0xFFE4DED1),
    inverseSurface = Ink,
    inverseOnSurface = Paper,
    scrim = Color(0xFF000000),
)

private val DarkColors = darkColorScheme(
    primary = Color(0xFFFF7952),
    surfaceTint = Color(0xFFFF7952),
    onPrimary = Graphite,
    primaryContainer = Color(0xFF60301F),
    onPrimaryContainer = Color(0xFFFFDFD2),
    secondary = Color(0xFFD4CDBF),
    onSecondary = Graphite,
    secondaryContainer = Color(0xFF353330),
    onSecondaryContainer = Paper,
    background = Graphite,
    onBackground = Paper,
    surface = Color(0xFF1B1B1E),
    onSurface = Paper,
    surfaceVariant = Color(0xFF313136),
    onSurfaceVariant = Color(0xFFC0BBB2),
    outline = Color(0xFF908B82),
    outlineVariant = Color(0xFF404044),
    error = Color(0xFFFF9489),
    onError = Color(0xFF3A0900),
    errorContainer = Color(0xFF5C1A0E),
    onErrorContainer = Color(0xFFFFDAD3),
    surfaceContainerLowest = Color(0xFF0A0A0C),
    surfaceContainerLow = Color(0xFF121214),
    surfaceContainer = Color(0xFF252528),
    surfaceContainerHigh = Color(0xFF2B2B2F),
    surfaceContainerHighest = Color(0xFF36363B),
    inverseSurface = Paper,
    inverseOnSurface = Ink,
    scrim = Color(0xFF000000),
)

/** Дисплейный шрифт — системный sans-serif-condensed жирный. */
val CondensedDisplay = FontFamily(Typeface.create("sans-serif-condensed", Typeface.BOLD))
val EditorialSans = FontFamily.SansSerif
val EditorialMono = FontFamily.Monospace

private val XDownTypography = Typography(
    displayLarge = TextStyle(
        fontFamily = CondensedDisplay, fontWeight = FontWeight.Bold,
        fontSize = 54.sp, lineHeight = 56.sp, letterSpacing = (-0.5).sp,
    ),
    displayMedium = TextStyle(
        fontFamily = CondensedDisplay, fontWeight = FontWeight.Bold,
        fontSize = 44.sp, lineHeight = 46.sp, letterSpacing = (-0.4).sp,
    ),
    displaySmall = TextStyle(
        fontFamily = CondensedDisplay, fontWeight = FontWeight.Bold,
        fontSize = 36.sp, lineHeight = 40.sp, letterSpacing = (-0.2).sp,
    ),
    headlineLarge = TextStyle(
        fontFamily = CondensedDisplay, fontWeight = FontWeight.Bold,
        fontSize = 34.sp, lineHeight = 38.sp,
    ),
    headlineMedium = TextStyle(
        fontFamily = CondensedDisplay, fontWeight = FontWeight.Bold,
        fontSize = 28.sp, lineHeight = 32.sp,
    ),
    headlineSmall = TextStyle(
        fontFamily = CondensedDisplay, fontWeight = FontWeight.Bold,
        fontSize = 23.sp, lineHeight = 28.sp,
    ),
    titleLarge = TextStyle(
        fontFamily = CondensedDisplay, fontWeight = FontWeight.Bold,
        fontSize = 20.sp, lineHeight = 25.sp,
    ),
    titleMedium = TextStyle(
        fontFamily = EditorialSans, fontWeight = FontWeight.SemiBold,
        fontSize = 16.sp, lineHeight = 22.sp,
    ),
    titleSmall = TextStyle(
        fontFamily = EditorialSans, fontWeight = FontWeight.SemiBold,
        fontSize = 14.sp, lineHeight = 19.sp,
    ),
    bodyLarge = TextStyle(
        fontFamily = EditorialSans, fontWeight = FontWeight.Normal,
        fontSize = 16.sp, lineHeight = 24.sp,
    ),
    bodyMedium = TextStyle(
        fontFamily = EditorialSans, fontWeight = FontWeight.Normal,
        fontSize = 14.sp, lineHeight = 20.sp,
    ),
    bodySmall = TextStyle(
        fontFamily = EditorialSans, fontWeight = FontWeight.Normal,
        fontSize = 12.sp, lineHeight = 17.sp,
    ),
    labelLarge = TextStyle(
        fontFamily = EditorialSans, fontWeight = FontWeight.SemiBold,
        fontSize = 15.sp, lineHeight = 20.sp,
    ),
    labelMedium = TextStyle(
        fontFamily = EditorialSans, fontWeight = FontWeight.Medium,
        fontSize = 12.sp, lineHeight = 16.sp,
    ),
    labelSmall = TextStyle(
        fontFamily = EditorialSans, fontWeight = FontWeight.Medium,
        fontSize = 12.sp, lineHeight = 16.sp,
    ),
)

private val XDownShapes = Shapes(
    extraSmall = RoundedCornerShape(8.dp),
    small = RoundedCornerShape(12.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(20.dp),
    extraLarge = RoundedCornerShape(28.dp),
)

@Composable
fun XDownTheme(
    theme: AppTheme = AppTheme.DARK,
    content: @Composable () -> Unit,
) {
    CompositionLocalProvider(LocalAppTheme provides theme) {
        MaterialTheme(
            colorScheme = if (theme == AppTheme.DARK) DarkColors else LightColors,
            typography = XDownTypography,
            shapes = XDownShapes,
            content = content,
        )
    }
}
