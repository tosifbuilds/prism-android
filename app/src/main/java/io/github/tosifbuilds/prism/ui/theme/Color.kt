package io.github.tosifbuilds.prism.ui.theme

import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color

// Canvas tokens
val DeepObsidianCanvas = Color(0xFF090C12)
val CleanDaylightCanvas = Color(0xFFEEF2F9)

// Default Prism accents
val ElectricIndigo = Color(0xFF3B4BFF)
val ElectricCyan = Color(0xFF00D4FF)
val MintSignal = Color(0xFF10E89B)

// Dark mode text & glass
val DarkTextPrimary = Color(0xFFF3F6FC)
val DarkTextSecondary = Color(0xFF94A3B8)

// Daylight mode text & glass
val LightTextPrimary = Color(0xFF0F172A)
val LightTextSecondary = Color(0xFF526075)

@Immutable
data class PrismGlassPalette(
    val isDark: Boolean,
    val canvas: Color,
    val cardFillTop: Color,
    val cardFillBottom: Color,
    val innerFill: Color,
    val specularTopEdge: Color,
    val specularBottomEdge: Color,
    val subtleDivider: Color,
    val textPrimary: Color,
    val textSecondary: Color
)

val DarkGlassPalette = PrismGlassPalette(
    isDark = true,
    canvas = DeepObsidianCanvas,
    cardFillTop = Color(0xFF171F2E).copy(alpha = 0.76f),
    cardFillBottom = Color(0xFF101520).copy(alpha = 0.70f),
    innerFill = Color(0xFF1D2638).copy(alpha = 0.66f),
    specularTopEdge = Color.White.copy(alpha = 0.24f),
    specularBottomEdge = Color.White.copy(alpha = 0.05f),
    subtleDivider = Color.White.copy(alpha = 0.09f),
    textPrimary = DarkTextPrimary,
    textSecondary = DarkTextSecondary
)

val LightGlassPalette = PrismGlassPalette(
    isDark = false,
    canvas = CleanDaylightCanvas,
    cardFillTop = Color(0xFFFFFFFF).copy(alpha = 0.84f),
    cardFillBottom = Color(0xFFF6F9FF).copy(alpha = 0.74f),
    innerFill = Color(0xFFE9EFFA).copy(alpha = 0.72f),
    specularTopEdge = Color.White.copy(alpha = 0.98f),
    specularBottomEdge = Color(0xFF94A3B8).copy(alpha = 0.28f),
    subtleDivider = Color(0xFF0F172A).copy(alpha = 0.08f),
    textPrimary = LightTextPrimary,
    textSecondary = LightTextSecondary
)

val LocalPrismGlass = staticCompositionLocalOf { DarkGlassPalette }
