package com.example.orbitpad.ui.ink

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.drag
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.setProgress
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.unit.dp
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.roundToInt
import kotlin.math.sin

/**
 * Hue/saturation wheel: angle = hue, distance from centre = saturation. Brightness is shown
 * (darkening the wheel) but set with a separate slider. Drag or tap anywhere on it.
 */
@Composable
fun ColorWheel(
    hue: Float,
    saturation: Float,
    brightness: Float,
    onChange: (hue: Float, saturation: Float) -> Unit,
    modifier: Modifier = Modifier,
) {
    val currentOnChange by rememberUpdatedState(onChange)
    val hues = remember { (0..6).map { Color.hsv((it * 60f) % 360f, 1f, 1f) } }

    Canvas(
        modifier
            .aspectRatio(1f)
            .semantics {
                contentDescription = "Color wheel"
                stateDescription = "Hue ${hue.roundToInt()} degrees, saturation ${(saturation * 100).roundToInt()} percent"
            }
            .pointerInput(Unit) {
                fun pick(position: Offset) {
                    val radius = size.width.coerceAtMost(size.height) / 2f
                    val dx = position.x - size.width / 2f
                    val dy = position.y - size.height / 2f
                    val angle = Math.toDegrees(atan2(dy, dx).toDouble()).toFloat()
                    currentOnChange((angle + 360f) % 360f, (hypot(dx, dy) / radius).coerceIn(0f, 1f))
                }
                awaitEachGesture {
                    val down = awaitFirstDown()
                    pick(down.position)
                    down.consume()
                    drag(down.id) { change ->
                        pick(change.position)
                        change.consume()
                    }
                }
            },
    ) {
        val radius = size.minDimension / 2f
        drawCircle(Brush.sweepGradient(hues, center), radius, center)
        drawCircle(Brush.radialGradient(listOf(Color.White, Color.White.copy(alpha = 0f)), center, radius), radius, center)
        if (brightness < 1f) drawCircle(Color.Black.copy(alpha = 1f - brightness), radius, center)
        drawCircle(Color.White.copy(alpha = 0.25f), radius, center, style = Stroke(1.dp.toPx()))

        val angle = Math.toRadians(hue.toDouble())
        val distance = saturation * radius
        val thumb = Offset(center.x + (cos(angle) * distance).toFloat(), center.y + (sin(angle) * distance).toFloat())
        drawThumb(thumb, Color.hsv(hue, saturation, brightness))
    }
}

/** A horizontal slider whose track is a color gradient (used for brightness). */
@Composable
fun GradientSlider(
    value: Float,
    colors: List<Color>,
    thumbColor: Color,
    label: String,
    onChange: (Float) -> Unit,
    modifier: Modifier = Modifier,
) {
    val currentOnChange by rememberUpdatedState(onChange)
    Canvas(
        modifier
            .fillMaxWidth()
            .height(30.dp)
            .semantics {
                contentDescription = label
                progressBarRangeInfo = ProgressBarRangeInfo(value, 0f..1f)
                setProgress { target ->
                    currentOnChange(target.coerceIn(0f, 1f))
                    true
                }
            }
            .pointerInput(Unit) {
                fun pick(x: Float) {
                    val inset = size.height / 2f
                    currentOnChange(((x - inset) / (size.width - inset * 2)).coerceIn(0f, 1f))
                }
                awaitEachGesture {
                    val down = awaitFirstDown()
                    pick(down.position.x)
                    down.consume()
                    drag(down.id) { change ->
                        pick(change.position.x)
                        change.consume()
                    }
                }
            },
    ) {
        val inset = size.height / 2f
        val trackHeight = 14.dp.toPx()
        val top = (size.height - trackHeight) / 2f
        drawRoundRect(
            brush = Brush.horizontalGradient(colors, startX = inset, endX = size.width - inset),
            topLeft = Offset(0f, top),
            size = Size(size.width, trackHeight),
            cornerRadius = CornerRadius(trackHeight / 2f),
        )
        drawRoundRect(
            color = Color.White.copy(alpha = 0.25f),
            topLeft = Offset(0f, top),
            size = Size(size.width, trackHeight),
            cornerRadius = CornerRadius(trackHeight / 2f),
            style = Stroke(1.dp.toPx()),
        )
        drawThumb(Offset(inset + value.coerceIn(0f, 1f) * (size.width - inset * 2), size.height / 2f), thumbColor)
    }
}

private fun DrawScope.drawThumb(at: Offset, fill: Color) {
    val r = 10.dp.toPx()
    drawCircle(Color.Black.copy(alpha = 0.35f), r + 1.5.dp.toPx(), at)
    drawCircle(Color.White, r, at)
    drawCircle(fill, r - 3.dp.toPx(), at)
}
