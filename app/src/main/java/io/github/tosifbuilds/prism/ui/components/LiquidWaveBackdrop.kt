package io.github.tosifbuilds.prism.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import io.github.tosifbuilds.prism.ui.theme.LocalPrismGlass
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

@Composable
fun LiquidWaveBackdrop(
    primaryColor: Color,
    secondaryColor: Color,
    isAccelerated: Boolean,
    modifier: Modifier = Modifier
) {
    val glass = LocalPrismGlass.current

    val animatedPrimary by animateColorAsState(
        targetValue = primaryColor,
        animationSpec = tween(durationMillis = 850),
        label = "wavePrimary"
    )
    val animatedSecondary by animateColorAsState(
        targetValue = secondaryColor,
        animationSpec = tween(durationMillis = 850),
        label = "waveSecondary"
    )
    val animatedCanvas by animateColorAsState(
        targetValue = glass.canvas,
        animationSpec = tween(durationMillis = 500),
        label = "waveCanvas"
    )

    val speedMultiplier by animateFloatAsState(
        targetValue = if (isAccelerated) 2.75f else 1.0f,
        animationSpec = tween(durationMillis = 700),
        label = "waveSpeed"
    )
    val amplitudeBoost by animateFloatAsState(
        targetValue = if (isAccelerated) 1.32f else 1.0f,
        animationSpec = tween(durationMillis = 700),
        label = "waveAmp"
    )

    // Continuous harmonic breathing via rememberInfiniteTransition
    val infiniteTransition = rememberInfiniteTransition(label = "liquidWaveTransition")
    val harmonicBreath by infiniteTransition.animateFloat(
        initialValue = 0f,
        targetValue = (2.0 * PI).toFloat(),
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 7200, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "harmonicBreath"
    )
    val ambientDrift by infiniteTransition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 9600, easing = LinearEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "ambientDrift"
    )

    // Frame-accurate phase accumulator for 60fps speed transitions with zero phase snap
    var continuousPhase by remember { mutableFloatStateOf(0f) }
    LaunchedEffect(Unit) {
        var lastFrameNanos = 0L
        while (true) {
            withFrameNanos { frameTimeNanos ->
                if (lastFrameNanos != 0L) {
                    val dtSeconds = ((frameTimeNanos - lastFrameNanos) / 1_000_000_000f).coerceIn(0f, 0.05f)
                    continuousPhase = (continuousPhase + dtSeconds * 1.15f * speedMultiplier) % (200f * PI.toFloat())
                }
                lastFrameNanos = frameTimeNanos
            }
        }
    }

    val wavePath1 = remember { Path() }
    val crestPath1 = remember { Path() }
    val wavePath2 = remember { Path() }
    val crestPath2 = remember { Path() }
    val wavePath3 = remember { Path() }

    Canvas(modifier = modifier.fillMaxSize()) {
        drawRect(color = animatedCanvas)

        val w = size.width
        val h = size.height
        if (w <= 0f || h <= 0f) return@Canvas

        val glowAlpha = if (glass.isDark) 0.22f else 0.16f

        // Ambient upper-right and mid-left liquid aura
        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(
                    animatedPrimary.copy(alpha = glowAlpha),
                    Color.Transparent
                ),
                center = Offset(w * (0.82f - 0.12f * ambientDrift), h * 0.16f),
                radius = w * 0.78f
            ),
            radius = w * 0.78f,
            center = Offset(w * (0.82f - 0.12f * ambientDrift), h * 0.16f)
        )

        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(
                    animatedSecondary.copy(alpha = glowAlpha * 0.9f),
                    Color.Transparent
                ),
                center = Offset(w * (0.16f + 0.14f * ambientDrift), h * 0.48f),
                radius = w * 0.72f
            ),
            radius = w * 0.72f,
            center = Offset(w * (0.16f + 0.14f * ambientDrift), h * 0.48f)
        )

        val fillAlpha1 = if (glass.isDark) 0.22f else 0.17f
        val fillAlpha2 = if (glass.isDark) 0.18f else 0.14f
        val fillAlpha3 = if (glass.isDark) 0.26f else 0.19f
        val crestAlpha = if (glass.isDark) 0.36f else 0.28f

        // Layer 1: Deep back organic sine-cosine wave
        buildOrganicWave(
            fillPath = wavePath1,
            crestPath = crestPath1,
            width = w,
            height = h,
            baseY = h * 0.56f,
            amp1 = h * 0.032f * amplitudeBoost,
            amp2 = h * 0.016f * amplitudeBoost,
            freq1 = 1.35f,
            freq2 = 2.6f,
            phase1 = continuousPhase + harmonicBreath * 0.25f,
            phase2 = -continuousPhase * 0.7f
        )
        drawPath(
            path = wavePath1,
            brush = Brush.verticalGradient(
                colors = listOf(
                    animatedPrimary.copy(alpha = fillAlpha1),
                    animatedSecondary.copy(alpha = fillAlpha1 * 0.35f),
                    Color.Transparent
                ),
                startY = h * 0.46f,
                endY = h
            )
        )
        drawPath(
            path = crestPath1,
            brush = Brush.horizontalGradient(
                colors = listOf(
                    animatedPrimary.copy(alpha = crestAlpha * 0.5f),
                    animatedSecondary.copy(alpha = crestAlpha),
                    animatedPrimary.copy(alpha = crestAlpha * 0.5f)
                )
            ),
            style = Stroke(width = 2.2f)
        )

        // Layer 2: Mid counter-flowing harmonic wave
        buildOrganicWave(
            fillPath = wavePath2,
            crestPath = crestPath2,
            width = w,
            height = h,
            baseY = h * 0.70f,
            amp1 = h * 0.028f * amplitudeBoost,
            amp2 = h * 0.018f * amplitudeBoost,
            freq1 = 1.75f,
            freq2 = 3.1f,
            phase1 = -continuousPhase * 1.15f + 1.4f,
            phase2 = continuousPhase * 0.85f + harmonicBreath * 0.3f
        )
        drawPath(
            path = wavePath2,
            brush = Brush.verticalGradient(
                colors = listOf(
                    animatedSecondary.copy(alpha = fillAlpha2),
                    animatedPrimary.copy(alpha = fillAlpha2 * 0.4f),
                    Color.Transparent
                ),
                startY = h * 0.62f,
                endY = h
            )
        )
        drawPath(
            path = crestPath2,
            brush = Brush.horizontalGradient(
                colors = listOf(
                    animatedSecondary.copy(alpha = crestAlpha * 0.4f),
                    animatedPrimary.copy(alpha = crestAlpha * 0.9f),
                    animatedSecondary.copy(alpha = crestAlpha * 0.4f)
                )
            ),
            style = Stroke(width = 1.8f)
        )

        // Layer 3: Foreground soft silk wave
        buildOrganicWave(
            fillPath = wavePath3,
            crestPath = null,
            width = w,
            height = h,
            baseY = h * 0.83f,
            amp1 = h * 0.024f * amplitudeBoost,
            amp2 = h * 0.012f * amplitudeBoost,
            freq1 = 1.2f,
            freq2 = 2.2f,
            phase1 = continuousPhase * 1.35f + 2.8f,
            phase2 = -continuousPhase * 0.95f
        )
        drawPath(
            path = wavePath3,
            brush = Brush.verticalGradient(
                colors = listOf(
                    animatedPrimary.copy(alpha = fillAlpha3),
                    animatedSecondary.copy(alpha = fillAlpha3 * 0.5f),
                    animatedCanvas.copy(alpha = 0.2f)
                ),
                startY = h * 0.76f,
                endY = h
            )
        )
    }
}

private fun buildOrganicWave(
    fillPath: Path,
    crestPath: Path?,
    width: Float,
    height: Float,
    baseY: Float,
    amp1: Float,
    amp2: Float,
    freq1: Float,
    freq2: Float,
    phase1: Float,
    phase2: Float
) {
    fillPath.reset()
    crestPath?.reset()

    val steps = 48
    val twoPi = (2.0 * PI).toFloat()

    for (step in 0..steps) {
        val fraction = step.toFloat() / steps.toFloat()
        val x = fraction * width
        val y = baseY +
            amp1 * sin(fraction * twoPi * freq1 + phase1) +
            amp2 * cos(fraction * twoPi * freq2 + phase2)

        if (step == 0) {
            fillPath.moveTo(x, y)
            crestPath?.moveTo(x, y)
        } else {
            fillPath.lineTo(x, y)
            crestPath?.lineTo(x, y)
        }
    }

    fillPath.lineTo(width, height)
    fillPath.lineTo(0f, height)
    fillPath.close()
}
