package com.example.orbitpad.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.unit.dp
import com.example.orbitpad.ui.theme.OrbitTheme
import kotlin.math.cos
import kotlin.math.sin
import kotlin.random.Random

@Immutable
private data class Star(val x: Float, val y: Float, val radiusDp: Float, val alpha: Float)

/**
 * Subtle starfield + hairline orbital arcs. Everything is drawn at very low opacity so it
 * never competes with text. The star layout is seeded, so it's stable across recompositions.
 */
@Composable
fun OrbitalBackground(
    modifier: Modifier = Modifier,
    starCount: Int = 64,
    seed: Int = 7,
) {
    val colors = OrbitTheme.colors
    val gold = OrbitTheme.goldGradients
    val stars = remember(starCount, seed) {
        val random = Random(seed)
        List(starCount) {
            Star(
                x = random.nextFloat(),
                y = random.nextFloat(),
                radiusDp = 0.5f + random.nextFloat() * 0.9f,
                alpha = 0.25f + random.nextFloat() * 0.75f,
            )
        }
    }

    Canvas(modifier.fillMaxSize()) {
        if (gold != null) {
            drawRect(
                brush = Brush.linearGradient(
                    colors = gold.skyColors,
                    start = Offset.Zero,
                    end = Offset(size.width, size.height),
                ),
            )
            val span = size.maxDimension.coerceAtLeast(1f)
            val topGlowCenter = Offset(size.width * 0.92f, size.height * 0.08f)
            val topGlowRadius = span * 0.65f
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(gold.skyGlowPrimary, Color.Transparent),
                    center = topGlowCenter,
                    radius = topGlowRadius,
                ),
                radius = topGlowRadius,
                center = topGlowCenter,
            )
            val bottomGlowCenter = Offset(size.width * 0.14f, size.height * 0.86f)
            val bottomGlowRadius = span * 0.52f
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(gold.skyGlowSecondary, Color.Transparent),
                    center = bottomGlowCenter,
                    radius = bottomGlowRadius,
                ),
                radius = bottomGlowRadius,
                center = bottomGlowCenter,
            )
        }

        stars.forEach { star ->
            drawCircle(
                color = colors.starDot,
                radius = star.radiusDp.dp.toPx(),
                center = Offset(star.x * size.width, star.y * size.height),
                alpha = star.alpha,
            )
        }

        // Two concentric elliptical orbits anchored just off the top-right corner.
        val pivot = Offset(size.width * 1.02f, size.height * -0.04f)
        val stroke = Stroke(width = 1.dp.toPx())
        listOf(0.75f, 1.15f).forEach { factor ->
            val rx = size.width * factor
            val ry = rx * 0.5f
            rotate(degrees = -20f, pivot = pivot) {
                drawOval(
                    color = colors.orbitLine,
                    topLeft = Offset(pivot.x - rx, pivot.y - ry),
                    size = Size(rx * 2, ry * 2),
                    style = stroke,
                )
            }
        }

        colors.sun?.let { drawCornerSun(it) }
    }
}

/**
 * Daylight Telemetry only: a soft sun rising out of the bottom-right corner, with a faint
 * glow, short hairline rays and one orbit ring. Only the top-left quarter is on screen.
 */
private fun DrawScope.drawCornerSun(sun: Color) {
    val c = Offset(size.width + 6.dp.toPx(), size.height + 6.dp.toPx())
    // Sized to stay tucked beneath the corner FAB rather than poking out around it.
    val glowRadius = 110.dp.toPx()
    val discRadius = 34.dp.toPx()

    drawCircle(
        brush = Brush.radialGradient(listOf(sun.copy(alpha = 0.16f), sun.copy(alpha = 0f)), center = c, radius = glowRadius),
        radius = glowRadius,
        center = c,
    )
    drawCircle(
        brush = Brush.radialGradient(listOf(sun.copy(alpha = 0.55f), sun.copy(alpha = 0.38f)), center = c, radius = discRadius),
        radius = discRadius,
        center = c,
    )
    drawCircle(sun.copy(alpha = 0.25f), radius = 56.dp.toPx(), center = c, style = Stroke(1.dp.toPx()))

    val inner = 40.dp.toPx()
    val outer = 49.dp.toPx()
    for (deg in 190..260 step 14) {
        val rad = Math.toRadians(deg.toDouble())
        val dir = Offset(cos(rad).toFloat(), sin(rad).toFloat())
        drawLine(
            color = sun.copy(alpha = 0.4f),
            start = c + dir * inner,
            end = c + dir * outer,
            strokeWidth = 1.5.dp.toPx(),
            cap = StrokeCap.Round,
        )
    }
}
