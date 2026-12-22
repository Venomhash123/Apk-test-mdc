package com.example.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp

@Immutable
data class ColHeaderTone(
    val bg: Color,
    val text: Color
)

@Immutable
data class ToolkitExtraColors(
    val topBarBg: Color,
    val gridBorder: Color,
    val headerBg: Color,
    val rowAlt: Color,
    val errorRowBg: Color,
    val errorCbBg: Color,
    val errorAccent: Color,
    val validBadgeBg: Color,
    val validBadgeText: Color,
    val jackBusBadgeBg: Color,
    val jackBusBadgeText: Color,
    val frozenColBg: Color,
    val activeNavAccent: Color,
    val excelBtnBg: Color,
    val excelBtnBorder: Color,
    val excelBtnText: Color,
    val colCb: ColHeaderTone,
    val colSe: ColHeaderTone,
    val colFlag: ColHeaderTone,
    val colTak: ColHeaderTone,
    val colType: ColHeaderTone,
    val colSide: ColHeaderTone,
    val colJackBus: ColHeaderTone,
    val colCheck: ColHeaderTone,
    val colActions: ColHeaderTone,
    val isDark: Boolean
)

@Immutable
data class ToolkitScale(
    val screenScale: Float = 1f,
    val appZoom: Float = 1f,
    val sheetZoom: Float = 1f
) {
    /** Effective scale for chrome (top bar, bottom bar, cards, buttons). */
    val app: Float get() = (screenScale * appZoom).coerceIn(0.65f, 1.9f)

    /** Effective scale for spreadsheet tables (headers, rows, columns, cells). */
    val sheet: Float get() = (screenScale * sheetZoom).coerceIn(0.65f, 1.9f)
}

val LocalToolkitScale = staticCompositionLocalOf { ToolkitScale() }

private val DarkExtraColors = ToolkitExtraColors(
    topBarBg = DarkTopBarBg,
    gridBorder = DarkBorder,
    headerBg = DarkHeaderBg,
    rowAlt = DarkRowAlt,
    errorRowBg = Color(0xFF361722),
    errorCbBg = Color(0xFF541D25),
    errorAccent = Color(0xFFFB7185),
    validBadgeBg = Color(0xFF0B2F2A),
    validBadgeText = Color(0xFF6EE7B7),
    jackBusBadgeBg = Color(0xFF3D2C12),
    jackBusBadgeText = Color(0xFFFCD34D),
    frozenColBg = Color(0xFF111A2E),
    activeNavAccent = Color(0xFF60A5FA),
    excelBtnBg = Color(0xFF0D2824),
    excelBtnBorder = Color(0xFF1D6F5A),
    excelBtnText = Color(0xFF6EE7B7),
    colCb = ColHeaderTone(Color(0xFF1E293B), Color(0xFFF1F5F9)),
    colSe = ColHeaderTone(Color(0xFF10324A), Color(0xFF7DD3FC)),
    colFlag = ColHeaderTone(Color(0xFF3D2C12), Color(0xFFFCD34D)),
    colTak = ColHeaderTone(Color(0xFF0F3835), Color(0xFF5EEAD4)),
    colType = ColHeaderTone(Color(0xFF421726), Color(0xFFFDA4AF)),
    colSide = ColHeaderTone(Color(0xFF281E4A), Color(0xFFC4B5FD)),
    colJackBus = ColHeaderTone(Color(0xFF2E2414), Color(0xFFFDE68A)),
    colCheck = ColHeaderTone(Color(0xFF162B3D), Color(0xFF93C5FD)),
    colActions = ColHeaderTone(Color(0xFF1E293B), Color(0xFFCBD5E1)),
    isDark = true
)

private val LightExtraColors = ToolkitExtraColors(
    topBarBg = LightTopBarBg,
    gridBorder = LightBorder,
    headerBg = LightHeaderBg,
    rowAlt = LightRowAlt,
    errorRowBg = Color(0xFFFEE2E2),
    errorCbBg = Color(0xFFFECACA),
    errorAccent = Color(0xFFDC2626),
    validBadgeBg = Color(0xFFD1FAE5),
    validBadgeText = Color(0xFF065F46),
    jackBusBadgeBg = Color(0xFFFEF3C7),
    jackBusBadgeText = Color(0xFF92400E),
    frozenColBg = Color(0xFFF8FAFC),
    activeNavAccent = Color(0xFF1447E6),
    excelBtnBg = Color(0xFFECFDF5),
    excelBtnBorder = Color(0xFF059669),
    excelBtnText = Color(0xFF065F46),
    colCb = ColHeaderTone(Color(0xFFE2E8F0), Color(0xFF0F172A)),
    colSe = ColHeaderTone(Color(0xFFE0F2FE), Color(0xFF0369A1)),
    colFlag = ColHeaderTone(Color(0xFFFEF3C7), Color(0xFF92400E)),
    colTak = ColHeaderTone(Color(0xFFCCFBF1), Color(0xFF0F766E)),
    colType = ColHeaderTone(Color(0xFFFFE4E6), Color(0xFF9F1239)),
    colSide = ColHeaderTone(Color(0xFFEDE9FE), Color(0xFF5B21B6)),
    colJackBus = ColHeaderTone(Color(0xFFFEF9C3), Color(0xFF854D0E)),
    colCheck = ColHeaderTone(Color(0xFFDBEAFE), Color(0xFF1E40AF)),
    colActions = ColHeaderTone(Color(0xFFE2E8F0), Color(0xFF334155)),
    isDark = false
)

val LocalToolkitColors = staticCompositionLocalOf { DarkExtraColors }

private val DarkColorScheme = darkColorScheme(
    primary = DarkPrimary,
    onPrimary = DarkOnPrimary,
    primaryContainer = DarkPrimaryContainer,
    onPrimaryContainer = DarkOnPrimaryContainer,
    secondary = DarkSecondary,
    onSecondary = DarkOnSecondary,
    secondaryContainer = DarkSecondaryContainer,
    onSecondaryContainer = DarkOnSecondaryContainer,
    tertiary = DarkTertiary,
    onTertiary = DarkOnTertiary,
    tertiaryContainer = DarkTertiaryContainer,
    onTertiaryContainer = DarkOnTertiaryContainer,
    error = DarkError,
    onError = DarkOnError,
    errorContainer = DarkErrorContainer,
    onErrorContainer = DarkOnErrorContainer,
    background = DarkBackground,
    onBackground = DarkOnBackground,
    surface = DarkSurface,
    onSurface = DarkOnSurface,
    surfaceVariant = DarkSurfaceVariant,
    onSurfaceVariant = DarkOnSurfaceVariant,
    outline = DarkBorder,
    surfaceContainerHigh = DarkSurfaceContainerHigh
)

private val LightColorScheme = lightColorScheme(
    primary = LightPrimary,
    onPrimary = LightOnPrimary,
    primaryContainer = LightPrimaryContainer,
    onPrimaryContainer = LightOnPrimaryContainer,
    secondary = LightSecondary,
    onSecondary = LightOnSecondary,
    secondaryContainer = LightSecondaryContainer,
    onSecondaryContainer = LightOnSecondaryContainer,
    tertiary = LightTertiary,
    onTertiary = LightOnTertiary,
    tertiaryContainer = LightTertiaryContainer,
    onTertiaryContainer = LightOnTertiaryContainer,
    error = LightError,
    onError = LightOnError,
    errorContainer = LightErrorContainer,
    onErrorContainer = LightOnErrorContainer,
    background = LightBackground,
    onBackground = LightOnBackground,
    surface = LightSurface,
    onSurface = LightOnSurface,
    surfaceVariant = LightSurfaceVariant,
    onSurfaceVariant = LightOnSurfaceVariant,
    outline = LightBorder,
    surfaceContainerHigh = LightSurfaceContainerHigh
)

private val ToolkitShapes = Shapes(
    extraSmall = RoundedCornerShape(4.dp),
    small = RoundedCornerShape(6.dp),
    medium = RoundedCornerShape(8.dp),
    large = RoundedCornerShape(10.dp),
    extraLarge = RoundedCornerShape(14.dp)
)

@Composable
fun ToolkitTheme(
    darkTheme: Boolean = true,
    content: @Composable () -> Unit
) {
    val colorScheme = if (darkTheme) DarkColorScheme else LightColorScheme
    val extraColors = if (darkTheme) DarkExtraColors else LightExtraColors
    val currentDensity = LocalDensity.current
    // Phase 6: Ignore system font scaling so dense substation tables match the 360dp web app layout
    val fixedFontDensity = Density(density = currentDensity.density, fontScale = 1f)

    CompositionLocalProvider(
        LocalDensity provides fixedFontDensity,
        LocalToolkitColors provides extraColors
    ) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = AppTypography,
            shapes = ToolkitShapes,
            content = content
        )
    }
}
