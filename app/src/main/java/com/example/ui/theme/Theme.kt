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
import androidx.compose.ui.unit.dp

@Immutable
data class ToolkitExtraColors(
    val gridBorder: Color,
    val headerBg: Color,
    val rowAlt: Color,
    val errorRowBg: Color,
    val errorAccent: Color,
    val validBadgeBg: Color,
    val validBadgeText: Color,
    val jackBusBadgeBg: Color,
    val jackBusBadgeText: Color,
    val frozenColBg: Color,
    val isDark: Boolean
)

private val DarkExtraColors = ToolkitExtraColors(
    gridBorder = DarkBorder,
    headerBg = DarkHeaderBg,
    rowAlt = DarkRowAlt,
    errorRowBg = Color(0xFF33141A),
    errorAccent = Color(0xFFF43F5E),
    validBadgeBg = Color(0xFF064E3B),
    validBadgeText = Color(0xFF6EE7B7),
    jackBusBadgeBg = Color(0xFF451A03),
    jackBusBadgeText = Color(0xFFFCD34D),
    frozenColBg = Color(0xFF131D30),
    isDark = true
)

private val LightExtraColors = ToolkitExtraColors(
    gridBorder = LightBorder,
    headerBg = LightHeaderBg,
    rowAlt = LightRowAlt,
    errorRowBg = Color(0xFFFEE2E2),
    errorAccent = Color(0xFFDC2626),
    validBadgeBg = Color(0xFFD1FAE5),
    validBadgeText = Color(0xFF065F46),
    jackBusBadgeBg = Color(0xFFFEF3C7),
    jackBusBadgeText = Color(0xFF92400E),
    frozenColBg = Color(0xFFF1F5F9),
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
    small = RoundedCornerShape(8.dp),
    medium = RoundedCornerShape(12.dp),
    large = RoundedCornerShape(16.dp),
    extraLarge = RoundedCornerShape(24.dp)
)

@Composable
fun ToolkitTheme(
    darkTheme: Boolean = true,
    content: @Composable () -> Unit
) {
    val colorScheme = if (darkTheme) DarkColorScheme else LightColorScheme
    val extraColors = if (darkTheme) DarkExtraColors else LightExtraColors

    CompositionLocalProvider(LocalToolkitColors provides extraColors) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = AppTypography,
            shapes = ToolkitShapes,
            content = content
        )
    }
}
