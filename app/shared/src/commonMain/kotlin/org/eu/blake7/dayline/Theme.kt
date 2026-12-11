package org.eu.blake7.dayline

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.MaterialExpressiveTheme
import androidx.compose.material3.MotionScheme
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
import org.eu.blake7.dayline.core.model.ThemeMode

/**
 * Editorial Material: platform serif for display and headlines, the system sans
 * for everything else, sharp corners, hairline rules. Colours follow the
 * wallpaper when the user leaves dynamic colour on; the fallback below is the
 * house palette (paper, ink, deep green, amber) for when they turn it off.
 */

private val LightColors = lightColorScheme(
    primary = Color(0xFF1F5C45),
    onPrimary = Color(0xFFFFFFFF),
    primaryContainer = Color(0xFFDCEEE3),
    onPrimaryContainer = Color(0xFF0C2E21),
    secondary = Color(0xFF5F6B64),
    onSecondary = Color(0xFFFFFFFF),
    secondaryContainer = Color(0xFFE7EDE9),
    onSecondaryContainer = Color(0xFF1E2A24),
    tertiary = Color(0xFF8A5A00),
    onTertiary = Color(0xFFFFFFFF),
    tertiaryContainer = Color(0xFFFBEED3),
    onTertiaryContainer = Color(0xFF3F2A00),
    background = Color(0xFFFAF7F0),
    onBackground = Color(0xFF1E1B16),
    surface = Color(0xFFFAF7F0),
    onSurface = Color(0xFF1E1B16),
    surfaceVariant = Color(0xFFEFE9DB),
    onSurfaceVariant = Color(0xFF5F594D),
    surfaceContainerLowest = Color(0xFFFFFFFF),
    surfaceContainerLow = Color(0xFFFDFBF7),
    surfaceContainer = Color(0xFFF4EFE6),
    surfaceContainerHigh = Color(0xFFEDE6D8),
    surfaceContainerHighest = Color(0xFFE6DDCC),
    outline = Color(0xFF8A8171),
    outlineVariant = Color(0xFFDDD3BF),
    error = Color(0xFFB42318),
    onError = Color(0xFFFFFFFF),
    errorContainer = Color(0xFFFADBD7),
    onErrorContainer = Color(0xFF5A0E08),
)

private val DarkColors = darkColorScheme(
    primary = Color(0xFF8FD0B2),
    onPrimary = Color(0xFF06301F),
    primaryContainer = Color(0xFF1E4A38),
    onPrimaryContainer = Color(0xFFCDEEDD),
    secondary = Color(0xFFB9C4BC),
    onSecondary = Color(0xFF1E2A24),
    secondaryContainer = Color(0xFF2E3A34),
    onSecondaryContainer = Color(0xFFDDE8DF),
    tertiary = Color(0xFFEFBE6B),
    onTertiary = Color(0xFF3A2700),
    tertiaryContainer = Color(0xFF57411A),
    onTertiaryContainer = Color(0xFFFFE9BE),
    background = Color(0xFF14120E),
    onBackground = Color(0xFFF0EBE0),
    surface = Color(0xFF14120E),
    onSurface = Color(0xFFF0EBE0),
    surfaceVariant = Color(0xFF2A2721),
    onSurfaceVariant = Color(0xFFB0A696),
    surfaceContainerLowest = Color(0xFF100F0C),
    surfaceContainerLow = Color(0xFF1E1C17),
    surfaceContainer = Color(0xFF23211C),
    surfaceContainerHigh = Color(0xFF29261F),
    surfaceContainerHighest = Color(0xFF302C25),
    outline = Color(0xFF7A7264),
    outlineVariant = Color(0xFF38342B),
    error = Color(0xFFF1AFA6),
    onError = Color(0xFF5A0E08),
    errorContainer = Color(0xFF8C2B1E),
    onErrorContainer = Color(0xFFFADBD7),
)

/** Serif carries every headline; letter-spaced semibold labels act as section markers. */
private val EditorialTypography = Typography(
    displayLarge = TextStyle(
        fontFamily = FontFamily.Serif,
        fontWeight = FontWeight.Bold,
        fontSize = 44.sp,
        lineHeight = 48.sp,
        letterSpacing = (-0.5).sp,
    ),
    headlineMedium = TextStyle(
        fontFamily = FontFamily.Serif,
        fontWeight = FontWeight.SemiBold,
        fontSize = 28.sp,
        lineHeight = 32.sp,
    ),
    headlineSmall = TextStyle(
        fontFamily = FontFamily.Serif,
        fontWeight = FontWeight.SemiBold,
        fontSize = 24.sp,
        lineHeight = 28.sp,
    ),
    titleLarge = TextStyle(
        fontFamily = FontFamily.Serif,
        fontWeight = FontWeight.SemiBold,
        fontSize = 20.sp,
        lineHeight = 24.sp,
    ),
    labelLarge = TextStyle(
        fontWeight = FontWeight.SemiBold,
        fontSize = 14.sp,
        lineHeight = 20.sp,
        letterSpacing = 1.sp,
    ),
)

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun DaylineTheme(
    themeMode: ThemeMode = ThemeMode.SYSTEM,
    useDynamicColor: Boolean = true,
    content: @Composable () -> Unit,
) {
    val darkTheme = when (themeMode) {
        ThemeMode.SYSTEM -> isSystemInDarkTheme()
        ThemeMode.LIGHT -> false
        ThemeMode.DARK -> true
    }
    val scheme: ColorScheme = (if (useDynamicColor) dynamicColorScheme(darkTheme) else null)
        ?: if (darkTheme) DarkColors else LightColors
    MaterialExpressiveTheme(
        colorScheme = scheme,
        typography = EditorialTypography,
        motionScheme = MotionScheme.expressive(),
        // Sharper than stock M3: print-like, not pill-like.
        shapes = Shapes(
            extraSmall = RoundedCornerShape(4.dp),
            small = RoundedCornerShape(8.dp),
            medium = RoundedCornerShape(12.dp),
            large = RoundedCornerShape(16.dp),
            extraLarge = RoundedCornerShape(20.dp),
        ),
        content = content,
    )
}

/** Wallpaper-based Material You palette on Android 12+; null elsewhere. */
@Composable
expect fun dynamicColorScheme(darkTheme: Boolean): ColorScheme?
