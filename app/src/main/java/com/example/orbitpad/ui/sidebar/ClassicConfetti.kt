package com.example.orbitpad.ui.sidebar

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.translate
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin
import kotlin.random.Random

/** How long one confetti burst plays. */
internal const val ConfettiMillis = 1800

/** Air drag per second: higher = pieces lose their launch speed sooner. */
private const val Drag = 2.8f

/** Gentle falling speed (dp/s) that paper settles into, like real confetti. */
private const val FallSpeed = 150f

private val ConfettiColors = listOf(
    Color(0xFFFFD36A), // gold
    Color(0xFFF2B53A), // deep gold
    Color(0xFFE5404D), // controller red
    Color(0xFF6C8CFF), // orbit blue
    Color(0xFF7ED957), // lime
    Color(0xFFFF6FB5), // pink
    Color(0xFFFFFFFF),
)

private class ConfettiPiece(
    val angle: Float,
    /** Launch speed in dp per second. */
    val speed: Float,
    val color: Color,
    val isStar: Boolean,
    val width: Float,
    val height: Float,
    /** Full turns per second, signed. */
    val spin: Float,
    /** Side-to-side flutter phase. */
    val phase: Float,
)

/**
 * A single burst of confetti and little stars fired up from the top-middle of [modifier]'s
 * bounds, falling back down and fading out. Purely decorative: it doesn't take touches.
 */
@Composable
internal fun ConfettiBurst(modifier: Modifier = Modifier, pieceCount: Int = 80) {
    val pieces = remember {
        val random = Random(System.nanoTime())
        List(pieceCount) {
            // Mostly upward, fanned out to both sides (screen y points down, so up is negative).
            val spread = (random.nextFloat() - 0.5f) * 2.6f
            ConfettiPiece(
                angle = (-PI / 2 + spread).toFloat(),
                speed = 180f + random.nextFloat() * 360f,
                color = ConfettiColors[random.nextInt(ConfettiColors.size)],
                isStar = random.nextFloat() < 0.28f,
                width = 5f + random.nextFloat() * 4f,
                height = 8f + random.nextFloat() * 6f,
                spin = (random.nextFloat() - 0.5f) * 4f,
                phase = random.nextFloat() * (2 * PI).toFloat(),
            )
        }
    }
    val progress = remember { Animatable(0f) }
    LaunchedEffect(Unit) {
        progress.animateTo(1f, tween(ConfettiMillis, easing = LinearEasing))
    }

    Canvas(modifier) {
        val p = progress.value
        if (p >= 1f) return@Canvas
        val seconds = p * ConfettiMillis / 1000f
        val dp = density
        val origin = Offset(size.width / 2f, size.height * 0.45f)
        // Hold full color, then fade over the last stretch.
        val alpha = if (p < 0.65f) 1f else (1f - (p - 0.65f) / 0.35f).coerceIn(0f, 1f)
        // Launch speed decays with drag while the pieces settle into a slow fall.
        val launched = (1f - kotlin.math.exp(-Drag * seconds)) / Drag
        val fall = FallSpeed * dp

        pieces.forEach { piece ->
            val vx = cos(piece.angle) * piece.speed * dp
            val vy = sin(piece.angle) * piece.speed * dp
            val flutter = sin(seconds * 9f + piece.phase) * 10f * dp
            val x = origin.x + vx * launched + flutter
            val y = origin.y + (vy - fall) * launched + fall * seconds
            val degrees = piece.spin * 360f * seconds
            translate(x, y) {
                rotate(degrees, pivot = Offset.Zero) {
                    if (piece.isStar) {
                        drawStar(radius = piece.height * 0.75f * dp, color = piece.color, alpha = alpha)
                    } else {
                        val w = piece.width * dp
                        val h = piece.height * dp
                        // Squash the width over time so paper seems to tumble.
                        val tumble = 0.35f + 0.65f * kotlin.math.abs(cos(seconds * 7f + piece.phase))
                        drawRect(
                            color = piece.color,
                            topLeft = Offset(-w * tumble / 2f, -h / 2f),
                            size = Size(w * tumble, h),
                            alpha = alpha,
                        )
                    }
                }
            }
        }
    }
}

private fun DrawScope.drawStar(radius: Float, color: Color, alpha: Float) {
    val inner = radius * 0.45f
    val path = Path()
    for (i in 0 until 10) {
        val r = if (i % 2 == 0) radius else inner
        val a = -PI / 2 + i * PI / 5
        val px = (cos(a) * r).toFloat()
        val py = (sin(a) * r).toFloat()
        if (i == 0) path.moveTo(px, py) else path.lineTo(px, py)
    }
    path.close()
    drawPath(path, color = color, alpha = alpha)
}
