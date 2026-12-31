package io.github.tosifbuilds.prism.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.graphics.Color

@Composable
fun PrismTheme(
    darkTheme: Boolean = true,
    primaryAccent: Color = ElectricIndigo,
    secondaryAccent: Color = ElectricCyan,
    content: @Composable () -> Unit
) {
    val glassPalette = if (darkTheme) DarkGlassPalette else LightGlassPalette

    val colorScheme = if (darkTheme) {
        darkColorScheme(
            primary = primaryAccent,
            onPrimary = Color.White,
            secondary = secondaryAccent,
            onSecondary = DeepObsidianCanvas,
            tertiary = MintSignal,
            background = DeepObsidianCanvas,
            onBackground = DarkTextPrimary,
            surface = Color(0xFF131926),
            onSurface = DarkTextPrimary,
            surfaceVariant = Color(0xFF1B2434),
            onSurfaceVariant = DarkTextSecondary,
            outline = Color(0xFF2D384D)
        )
    } else {
        lightColorScheme(
            primary = primaryAccent,
            onPrimary = Color.White,
            secondary = secondaryAccent,
            onSecondary = Color.White,
            tertiary = Color(0xFF059669),
            background = CleanDaylightCanvas,
            onBackground = LightTextPrimary,
            surface = Color.White,
            onSurface = LightTextPrimary,
            surfaceVariant = Color(0xFFE3EAF6),
            onSurfaceVariant = LightTextSecondary,
            outline = Color(0xFFCBD5E1)
        )
    }

    CompositionLocalProvider(LocalPrismGlass provides glassPalette) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = PrismTypography,
            content = content
        )
    }
}
