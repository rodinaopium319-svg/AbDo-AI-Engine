package com.example.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp

private val LightColorScheme = lightColorScheme(
    primary = IosBlue,
    onPrimary = PureWhite,
    primaryContainer = IosBlueSoft,
    onPrimaryContainer = IosBlueDeep,
    secondary = IosIndigo,
    onSecondary = PureWhite,
    secondaryContainer = IosIndigoSoft,
    onSecondaryContainer = IosIndigo,
    tertiary = IosGreen,
    onTertiary = PureWhite,
    tertiaryContainer = IosGreenSoft,
    onTertiaryContainer = Color(0xFF146C2E),
    background = PureWhite,
    onBackground = InkPrimary,
    surface = PureWhite,
    onSurface = InkPrimary,
    surfaceVariant = CardGray,
    onSurfaceVariant = InkSecondary,
    surfaceContainerLowest = PureWhite,
    surfaceContainerLow = SoftGrayBackground,
    surfaceContainer = CardGray,
    surfaceContainerHigh = Color(0xFFEBEEF5),
    surfaceContainerHighest = Color(0xFFE3E7F0),
    outline = SubtleBorder,
    outlineVariant = Color(0xFFECEEF2),
    error = IosRed,
    onError = PureWhite,
    errorContainer = IosRedSoft,
    onErrorContainer = Color(0xFF9E1C14)
)

private val DarkColorScheme = darkColorScheme(
    primary = IosBlueDark,
    onPrimary = PureWhite,
    primaryContainer = Color(0xFF003B80),
    onPrimaryContainer = Color(0xFFD6E8FF),
    secondary = Color(0xFF7B79F2),
    onSecondary = PureWhite,
    secondaryContainer = Color(0xFF28275E),
    onSecondaryContainer = Color(0xFFE0DFFF),
    tertiary = Color(0xFF30D158),
    onTertiary = Color(0xFF003912),
    background = DarkBackground,
    onBackground = DarkTextPrimary,
    surface = DarkSurface,
    onSurface = DarkTextPrimary,
    surfaceVariant = DarkCard,
    onSurfaceVariant = DarkTextSecondary,
    surfaceContainerLowest = DarkBackground,
    surfaceContainerLow = DarkSurface,
    surfaceContainer = DarkCard,
    outline = DarkBorder,
    error = Color(0xFFFF453A),
    onError = PureWhite
)

private val AppShapes = Shapes(
    extraSmall = RoundedCornerShape(8.dp),
    small = RoundedCornerShape(12.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(22.dp),
    extraLarge = RoundedCornerShape(28.dp)
)

@Composable
fun AbDoAiTheme(
    darkTheme: Boolean = false,
    content: @Composable () -> Unit
) {
    val colorScheme = if (darkTheme && isSystemInDarkTheme()) DarkColorScheme else LightColorScheme
    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = AppTypography,
            shapes = AppShapes,
            content = content
        )
    }
}
