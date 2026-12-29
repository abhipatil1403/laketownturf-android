package com.example.laketownturf.theme

import androidx.compose.ui.graphics.Color
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.dp

private val LTTDarkColorScheme = darkColorScheme(
    surfaceTint = Color.Transparent,
    primary = PrimaryGreen,
    onPrimary = TextOnPrimary,
    primaryContainer = GreenSurface,
    onPrimaryContainer = TextPrimary,
    secondary = AmberCTA,
    onSecondary = DarkNavyVariant,
    secondaryContainer = AmberDark,
    onSecondaryContainer = AmberLight,
    tertiary = PrimaryGreen,
    onTertiary = TextOnPrimary,
    error = DangerRed,
    onError = DangerSurface,
    errorContainer = DangerSurface,
    onErrorContainer = DangerRed,
    surfaceContainerLowest = DarkNavy,
    surfaceContainerLow = DarkNavySurface,
    surfaceContainer = DarkNavySurface,
    surfaceContainerHigh = CardBackgroundDark,
    surfaceContainerHighest = CardBackgroundDark,
    background = DarkNavy,
    onBackground = TextPrimary,
    surface = DarkNavySurface,
    onSurface = TextPrimary,
    surfaceVariant = CardBackgroundDark,
    onSurfaceVariant = TextSecondary,
    outline = Color(0xFF70737D),
    outlineVariant = Divider,
)

private val LTTLightColorScheme = lightColorScheme(
    primary = DarkGreen,
    onPrimary = Color.White,
    primaryContainer = GreenTint,
    onPrimaryContainer = DarkGreen,
    secondary = AmberDark,
    onSecondary = Color.White,
    secondaryContainer = AmberLight,
    onSecondaryContainer = AmberDark,
    tertiary = DarkGreen,
    onTertiary = Color.White,
    error = DangerRedDark,
    onError = Color.White,
    errorContainer = DangerRedDark.copy(alpha = 0.1f),
    onErrorContainer = DangerRedDark,
    surfaceContainerLowest = LightBackground,
    surfaceContainerLow = LightSurface,
    surfaceContainer = LightSurface,
    surfaceContainerHigh = LightVariant,
    surfaceContainerHighest = LightVariant,
    background = LightBackground,
    onBackground = TextPrimaryLight,
    surface = LightSurface,
    onSurface = TextPrimaryLight,
    surfaceVariant = CardBackgroundLight,
    onSurfaceVariant = TextSecondaryLight,
    outline = CardBorderLight,
    outlineVariant = CardBorderLight,
)

private val LTTShapes = Shapes(
    small = RoundedCornerShape(10.dp),
    medium = RoundedCornerShape(14.dp),
    large = RoundedCornerShape(18.dp),
    extraLarge = RoundedCornerShape(24.dp),
)

@Composable
fun LakeTownTurfTheme(
    isDarkTheme: Boolean = false,
    content: @Composable () -> Unit,
) {
    val colorScheme = if (isDarkTheme) LTTDarkColorScheme else LTTLightColorScheme

    MaterialTheme(
        colorScheme = colorScheme,
        typography = LTTTypography,
        shapes = LTTShapes,
        content = content,
    )
}
