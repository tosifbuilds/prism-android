package io.github.tosifbuilds.prism.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

private val PrismDarkColorScheme = darkColorScheme(
    primary = ElectricIndigo,
    onPrimary = Color.White,
    primaryContainer = Color(0xFF1E2666),
    onPrimaryContainer = Color(0xFFDCE1FF),
    secondary = ElectricCyan,
    onSecondary = DeepObsidian,
    secondaryContainer = Color(0xFF003642),
    onSecondaryContainer = Color(0xFFB8F2FF),
    tertiary = MintSignal,
    onTertiary = DeepObsidian,
    tertiaryContainer = Color(0xFF083828),
    onTertiaryContainer = Color(0xFF9BF7D0),
    background = DeepObsidian,
    onBackground = TextPrimaryDark,
    surface = SlateSurface,
    onSurface = TextPrimaryDark,
    surfaceVariant = SlateSurfaceElevated,
    onSurfaceVariant = TextSecondaryDark,
    outline = SlateOutline
)

private val PrismLightColorScheme = lightColorScheme(
    primary = ElectricIndigo,
    onPrimary = Color.White,
    primaryContainer = Color(0xFFE1E5FF),
    onPrimaryContainer = Color(0xFF0F1866),
    secondary = Color(0xFF007EA0),
    onSecondary = Color.White,
    secondaryContainer = Color(0xFFD6F5FF),
    onSecondaryContainer = Color(0xFF002633),
    tertiary = Color(0xFF058A5B),
    onTertiary = Color.White,
    tertiaryContainer = Color(0xFFD1FAEA),
    onTertiaryContainer = Color(0xFF002E1D),
    background = LightSurface,
    onBackground = TextPrimaryLight,
    surface = LightCardSurface,
    onSurface = TextPrimaryLight,
    surfaceVariant = Color(0xFFECEFF6),
    onSurfaceVariant = TextSecondaryLight,
    outline = LightOutline
)

@Composable
fun PrismTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit
) {
    val colorScheme = if (darkTheme) PrismDarkColorScheme else PrismLightColorScheme

    MaterialTheme(
        colorScheme = colorScheme,
        typography = PrismTypography,
        content = content
    )
}
