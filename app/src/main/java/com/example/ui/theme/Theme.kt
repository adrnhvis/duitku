package com.example.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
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
data class SemanticColors(
    val success: Color,
    val successContainer: Color,
    val successBorder: Color,
    val onSuccessContainer: Color,
    val successBadge: Color,
    val danger: Color,
    val dangerContainer: Color,
    val dangerBorder: Color,
    val onDangerContainer: Color,
    val dangerBadge: Color,
    val warning: Color,
    val warningContainer: Color,
    val warningBorder: Color,
    val onWarningContainer: Color,
    val cardBorder: Color,
    val mutedText: Color
)

private val LightSemanticColors = SemanticColors(
    success = SuccessGreen,
    successContainer = SuccessGreenBg,
    successBorder = SuccessGreenBorder,
    onSuccessContainer = SuccessGreenText,
    successBadge = SuccessGreenBadgeBg,
    danger = DangerRed,
    dangerContainer = DangerRedBg,
    dangerBorder = DangerRedBorder,
    onDangerContainer = DangerRedText,
    dangerBadge = DangerRedBadgeBg,
    warning = WarningAmber,
    warningContainer = WarningAmberBg,
    warningBorder = WarningAmberBorder,
    onWarningContainer = WarningAmberText,
    cardBorder = SlateBorder,
    mutedText = SlateMuted
)

private val DarkSemanticColors = SemanticColors(
    success = Color(0xFF4ADE80),
    successContainer = Color(0xFF0E291A),
    successBorder = Color(0xFF166534),
    onSuccessContainer = Color(0xFFBBF7D0),
    successBadge = Color(0xFF14532D),
    danger = Color(0xFFF87171),
    dangerContainer = Color(0xFF2B1215),
    dangerBorder = Color(0xFF7F1D1D),
    onDangerContainer = Color(0xFFFECACA),
    dangerBadge = Color(0xFF7F1D1D),
    warning = Color(0xFFFBBF24),
    warningContainer = Color(0xFF291D0B),
    warningBorder = Color(0xFF78350F),
    onWarningContainer = Color(0xFFFDE68A),
    cardBorder = DarkBorder,
    mutedText = DarkMuted
)

val LocalSemanticColors = staticCompositionLocalOf { LightSemanticColors }

private val LightColorScheme = lightColorScheme(
    primary = TealPrimary,
    onPrimary = Color.White,
    primaryContainer = TealPrimaryLight,
    onPrimaryContainer = TealOnPrimaryContainer,
    secondary = SuccessGreen,
    onSecondary = Color.White,
    secondaryContainer = SuccessGreenBg,
    onSecondaryContainer = SuccessGreenText,
    tertiary = WarningAmber,
    onTertiary = Color.White,
    tertiaryContainer = WarningAmberBg,
    onTertiaryContainer = WarningAmberText,
    background = SlateBackground,
    onBackground = SlateText,
    surface = SlateSurface,
    onSurface = SlateText,
    surfaceVariant = SlateSurfaceVariant,
    onSurfaceVariant = SlateMuted,
    outline = SlateBorderStrong,
    outlineVariant = SlateBorder,
    error = DangerRed,
    onError = Color.White,
    errorContainer = DangerRedBg,
    onErrorContainer = DangerRedText
)

private val DarkColorScheme = darkColorScheme(
    primary = TealDarkPrimary,
    onPrimary = TealDarkOnPrimary,
    primaryContainer = TealDarkContainer,
    onPrimaryContainer = TealDarkOnContainer,
    secondary = Color(0xFF4ADE80),
    onSecondary = Color(0xFF052E16),
    secondaryContainer = Color(0xFF14532D),
    onSecondaryContainer = Color(0xFFDCFCE7),
    tertiary = Color(0xFFFBBF24),
    onTertiary = Color(0xFF451A03),
    tertiaryContainer = Color(0xFF78350F),
    onTertiaryContainer = Color(0xFFFEF3C7),
    background = DarkBackground,
    onBackground = DarkText,
    surface = DarkSurface,
    onSurface = DarkText,
    surfaceVariant = DarkSurfaceVariant,
    onSurfaceVariant = DarkMuted,
    outline = DarkBorder,
    outlineVariant = DarkBorder,
    error = Color(0xFFF87171),
    onError = Color(0xFF450A0A),
    errorContainer = Color(0xFF450A0A),
    onErrorContainer = Color(0xFFFECACA)
)

val AppShapes = Shapes(
    small = RoundedCornerShape(10.dp),
    medium = RoundedCornerShape(14.dp),
    large = RoundedCornerShape(18.dp),
    extraLarge = RoundedCornerShape(24.dp)
)

@Composable
fun AturDuitTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit
) {
    val colorScheme = if (darkTheme) DarkColorScheme else LightColorScheme
    val semanticColors = if (darkTheme) DarkSemanticColors else LightSemanticColors

    CompositionLocalProvider(LocalSemanticColors provides semanticColors) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = AppTypography,
            shapes = AppShapes,
            content = content
        )
    }
}
