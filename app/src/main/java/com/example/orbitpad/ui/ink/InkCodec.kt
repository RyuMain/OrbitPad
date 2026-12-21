package com.example.orbitpad.ui.ink

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.ink.brush.Brush
import androidx.ink.brush.compose.composeColor
import androidx.ink.brush.compose.createWithComposeColor
import androidx.ink.storage.decode
import androidx.ink.storage.encode
import androidx.ink.strokes.Stroke
import androidx.ink.strokes.StrokeInputBatch
import com.example.orbitpad.domain.content.InkContentCodec
import com.example.orbitpad.domain.content.InkKind
import com.example.orbitpad.domain.content.InkLayerData
import com.example.orbitpad.domain.content.InkStrokeData
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.util.Base64

/** Converts Jetpack Ink strokes to/from OrbitPad's serializable form. */
object InkCodec {

    fun toData(stroke: Stroke): InkStrokeData {
        val bytes = ByteArrayOutputStream().use { out ->
            stroke.inputs.encode(out)
            out.toByteArray()
        }
        val kind = stroke.brush.family.inkKind()
        return InkStrokeData(
            inputs = Base64.getEncoder().encodeToString(bytes),
            kind = kind,
            color = stroke.brush.composeColor.toArgb().toLong(),
            size = stroke.brush.size,
            epsilon = stroke.brush.epsilon,
            hardness = if (kind == InkKind.ERASER) stroke.eraserHardness else 1f,
        )
    }

    fun fromData(data: InkStrokeData): Stroke? = runCatching {
        val inputs = ByteArrayInputStream(Base64.getDecoder().decode(data.inputs)).use { StrokeInputBatch.decode(it) }
        val baseColor = Color(data.color.toInt())
        val color = if (data.kind == InkKind.ERASER) {
            Color(red = data.hardness.coerceIn(0f, 1f), green = 0f, blue = 0f, alpha = baseColor.alpha)
        } else {
            baseColor
        }
        val brush = Brush.createWithComposeColor(
            family = data.kind.family(),
            color = color,
            size = data.size,
            epsilon = data.epsilon.coerceIn(0.01f, data.size),
        )
        Stroke(brush = brush, inputs = inputs)
    }.getOrNull()

    fun encodeLayer(
        strokes: List<Stroke>,
        cache: MutableMap<Stroke, InkStrokeData>? = null,
    ): ByteArray = InkContentCodec.encodeLayer(InkLayerData(strokes = encodeStrokes(strokes, cache)))

    fun encodeStrokes(
        strokes: List<Stroke>,
        cache: MutableMap<Stroke, InkStrokeData>? = null,
    ): List<InkStrokeData> = if (cache == null) {
        strokes.map(::toData)
    } else {
        strokes.map { stroke ->
            synchronized(cache) { cache[stroke] } ?: toData(stroke).also { encoded ->
                synchronized(cache) { cache[stroke] = encoded }
            }
        }
    }

    fun decodeLayer(bytes: ByteArray): List<Stroke> =
        InkContentCodec.decodeLayer(bytes).strokes.mapNotNull(::fromData)
}
