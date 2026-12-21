package com.example.orbitpad.ui.ink

import android.graphics.Matrix
import androidx.compose.foundation.Canvas
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import androidx.core.graphics.withSave
import androidx.ink.brush.InputToolType
import androidx.ink.rendering.android.canvas.CanvasStrokeRenderer
import androidx.ink.strokes.MutableStrokeInputBatch
import androidx.ink.strokes.Stroke
import com.example.orbitpad.domain.content.InkKind
import kotlin.math.PI
import kotlin.math.sin

private const val PREVIEW_W = 100f
private const val PREVIEW_H = 40f

/** A sample squiggle drawn with the real brush, so each tool shows what it actually does. */
@Composable
fun BrushPreview(kind: InkKind, color: Color, opacity: Float, modifier: Modifier = Modifier) {
    val renderer = remember { CanvasStrokeRenderer.create(InkTextures) }
    val stroke = remember(kind, color, opacity) { previewStroke(kind, color, opacity) }
    Canvas(modifier) {
        val scale = minOf(size.width / PREVIEW_W, size.height / PREVIEW_H)
        val transform = Matrix().apply {
            setScale(scale, scale)
            postTranslate((size.width - PREVIEW_W * scale) / 2f, (size.height - PREVIEW_H * scale) / 2f)
        }
        drawIntoCanvas { canvas ->
            canvas.nativeCanvas.withSave { renderer.draw(this, stroke, transform) }
        }
    }
}

/** An S-curve with a pressure swell (light → firm → light), like a quick stylus flick. */
private fun previewStroke(kind: InkKind, color: Color, opacity: Float): Stroke {
    val steps = 40
    val inputs = MutableStrokeInputBatch()
    for (i in 0..steps) {
        val t = i / steps.toFloat()
        inputs.add(
            type = InputToolType.STYLUS,
            x = 12f + 76f * t,
            y = PREVIEW_H / 2f + 9f * sin(t * 2f * PI.toFloat()),
            elapsedTimeMillis = i * 12L,
            strokeUnitLengthCm = 0.05f,
            pressure = 0.3f + 0.7f * sin(t * PI.toFloat()),
        )
    }
    val base = when (kind) {
        InkKind.SPRAY -> 4f
        InkKind.HIGHLIGHTER -> 3f
        InkKind.PAINT -> 4.5f
        else -> 4.5f
    }
    return Stroke(InkTools.brushFor(kind, color, basePx = base, opacity = opacity.coerceAtLeast(0.35f)), inputs)
}
