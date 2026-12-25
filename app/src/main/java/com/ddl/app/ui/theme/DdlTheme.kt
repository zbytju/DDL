package com.ddl.app.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import com.ddl.app.data.model.StressLevel
import com.ddl.app.data.model.ThemePreference
import com.ddl.app.domain.UrgencyTone

@Immutable
data class DdlExtendedColors(
    val isDark: Boolean,
    val canvasStart: Color,
    val canvasEnd: Color,
    val glassSurface: Color,
    val glassElevated: Color,
    val glassBorderTop: Color,
    val glassBorderBottom: Color,
    val inkPrimary: Color,
    val inkSecondary: Color,
    val inkMuted: Color,
    val calmStart: Color,
    val calmEnd: Color,
    val cautionStart: Color,
    val cautionEnd: Color,
    val criticalStart: Color,
    val criticalEnd: Color,
    val trackSubtle: Color
) {
    fun accentPair(tone: UrgencyTone): Pair<Color, Color> = when (tone) {
        UrgencyTone.CALM -> calmStart to calmEnd
        UrgencyTone.CAUTION -> cautionStart to cautionEnd
        UrgencyTone.CRITICAL -> criticalStart to criticalEnd
    }

    fun accentForStress(level: StressLevel): Pair<Color, Color> = when (level) {
        StressLevel.CALM -> calmStart to calmEnd
        StressLevel.MODERATE -> Color(0xFF0284C7) to Color(0xFF38BDF8)
        StressLevel.HIGH -> cautionStart to cautionEnd
        StressLevel.CRITICAL -> criticalStart to criticalEnd
    }
}

val LocalDdlColors = staticCompositionLocalOf { LightExtendedColors }

private val LightExtendedColors = DdlExtendedColors(
    isDark = false,
    canvasStart = Color(0xFFF6F5F0),
    canvasEnd = Color(0xFFECEFF4),
    glassSurface = Color(0xD6FFFFFF),
    glassElevated = Color(0xEBFFFFFF),
    glassBorderTop = Color(0xF5FFFFFF),
    glassBorderBottom = Color(0x1F0F172A),
    inkPrimary = Color(0xFF10131A),
    inkSecondary = Color(0xFF475569),
    inkMuted = Color(0xFF8391A5),
    calmStart = Color(0xFF0D9488),
    calmEnd = Color(0xFF0EA5E9),
    cautionStart = Color(0xFFD97706),
    cautionEnd = Color(0xFFF59E0B),
    criticalStart = Color(0xFFDC2626),
    criticalEnd = Color(0xFFFB7185),
    trackSubtle = Color(0x140F172A)
)

private val DarkExtendedColors = DdlExtendedColors(
    isDark = true,
    canvasStart = Color(0xFF090C12),
    canvasEnd = Color(0xFF111622),
    glassSurface = Color(0xCC161B26),
    glassElevated = Color(0xE01D2433),
    glassBorderTop = Color(0x30FFFFFF),
    glassBorderBottom = Color(0x0DFFFFFF),
    inkPrimary = Color(0xFFF4F6FA),
    inkSecondary = Color(0xFFA0AEC0),
    inkMuted = Color(0xFF64748B),
    calmStart = Color(0xFF14B8A6),
    calmEnd = Color(0xFF38BDF8),
    cautionStart = Color(0xFFF59E0B),
    cautionEnd = Color(0xFFFBBF24),
    criticalStart = Color(0xFFEF4444),
    criticalEnd = Color(0xFFFB7185),
    trackSubtle = Color(0x1EFFFFFF)
)

private val LightColorScheme = lightColorScheme(
    primary = Color(0xFF0F172A),
    onPrimary = Color(0xFFF8FAFC),
    secondary = Color(0xFF0D9488),
    onSecondary = Color.White,
    tertiary = Color(0xFFD97706),
    background = Color(0xFFF6F5F0),
    onBackground = Color(0xFF10131A),
    surface = Color(0xFFFFFFFF),
    onSurface = Color(0xFF10131A),
    surfaceVariant = Color(0xFFE9EDF3),
    onSurfaceVariant = Color(0xFF475569),
    error = Color(0xFFDC2626)
)

private val DarkColorScheme = darkColorScheme(
    primary = Color(0xFF38BDF8),
    onPrimary = Color(0xFF09101A),
    secondary = Color(0xFF14B8A6),
    onSecondary = Color(0xFF042F2E),
    tertiary = Color(0xFFF59E0B),
    background = Color(0xFF090C12),
    onBackground = Color(0xFFF4F6FA),
    surface = Color(0xFF141923),
    onSurface = Color(0xFFF4F6FA),
    surfaceVariant = Color(0xFF1E2534),
    onSurfaceVariant = Color(0xFFA0AEC0),
    error = Color(0xFFFB7185)
)

val DdlTypography = Typography(
    displayLarge = TextStyle(
        fontFamily = FontFamily.Serif,
        fontWeight = FontWeight.Bold,
        fontSize = 44.sp,
        lineHeight = 48.sp,
        letterSpacing = (-1.2).sp,
        fontFeatureSettings = "tnum"
    ),
    displayMedium = TextStyle(
        fontFamily = FontFamily.Monospace,
        fontWeight = FontWeight.Bold,
        fontSize = 32.sp,
        lineHeight = 36.sp,
        letterSpacing = (-0.8).sp,
        fontFeatureSettings = "tnum"
    ),
    headlineLarge = TextStyle(
        fontFamily = FontFamily.Serif,
        fontWeight = FontWeight.Bold,
        fontSize = 26.sp,
        lineHeight = 32.sp,
        letterSpacing = (-0.4).sp
    ),
    headlineMedium = TextStyle(
        fontFamily = FontFamily.Serif,
        fontWeight = FontWeight.SemiBold,
        fontSize = 20.sp,
        lineHeight = 26.sp
    ),
    titleLarge = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.SemiBold,
        fontSize = 18.sp,
        lineHeight = 24.sp
    ),
    titleMedium = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.SemiBold,
        fontSize = 15.sp,
        lineHeight = 20.sp
    ),
    bodyLarge = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Normal,
        fontSize = 15.sp,
        lineHeight = 22.sp
    ),
    bodyMedium = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Normal,
        fontSize = 13.sp,
        lineHeight = 19.sp
    ),
    labelLarge = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.SemiBold,
        fontSize = 13.sp,
        letterSpacing = 0.2.sp,
        fontFeatureSettings = "tnum"
    ),
    labelSmall = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Medium,
        fontSize = 11.sp,
        letterSpacing = 0.6.sp,
        fontFeatureSettings = "tnum"
    )
)

@Composable
fun DdlTheme(
    themePreference: ThemePreference = ThemePreference.SYSTEM,
    content: @Composable () -> Unit
) {
    val isDark = when (themePreference) {
        ThemePreference.SYSTEM -> isSystemInDarkTheme()
        ThemePreference.LIGHT -> false
        ThemePreference.DARK -> true
    }
    val extended = if (isDark) DarkExtendedColors else LightExtendedColors
    val scheme = if (isDark) DarkColorScheme else LightColorScheme

    CompositionLocalProvider(LocalDdlColors provides extended) {
        MaterialTheme(
            colorScheme = scheme,
            typography = DdlTypography,
            content = content
        )
    }
}
