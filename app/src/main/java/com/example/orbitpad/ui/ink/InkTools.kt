package com.example.orbitpad.ui.ink

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.ink.brush.Brush
import androidx.ink.brush.compose.composeColor
import androidx.ink.brush.compose.copyWithComposeColor
import androidx.ink.brush.compose.createWithComposeColor
import androidx.ink.strokes.Stroke
import com.example.orbitpad.domain.content.InkKind
import com.example.orbitpad.domain.content.TextColorPalette
import com.example.orbitpad.ui.theme.Slate
import com.example.orbitpad.ui.theme.StarWhite
import kotlin.math.min

/** A preset color. [color] null = "Ink": adapts to the theme (star-white on dark, slate on light). */
data class InkSwatch(val name: String, val color: Color?)

object InkPalette {
    /** Theme-adaptive "Ink" first, then the app-wide text colours (see [TextColorPalette]). */
    val swatches = listOf(InkSwatch("Ink", null)) +
        TextColorPalette.swatches.map { InkSwatch(it.label, Color(it.argb)) }

    /** The two concrete colors "Ink" is stored as; either one re-renders in the current theme's ink. */
    private val adaptiveRgb = setOf(rgb(StarWhite), rgb(Slate))

    fun isAdaptive(color: Color) = rgb(color) in adaptiveRgb

    private fun rgb(color: Color) = Color(color.red, color.green, color.blue, 1f)
}

/** Colors used recently across all canvases this session (newest first). */
object InkRecents {
    private const val MAX = 8
    val colors = mutableStateListOf<Color>()

    fun remember(color: Color) {
        val opaque = color.copy(alpha = 1f)
        if (colors.firstOrNull()?.toArgb() == opaque.toArgb()) return
        colors.removeAll { it.toArgb() == opaque.toArgb() }
        colors.add(0, opaque)
        while (colors.size > MAX) colors.removeAt(colors.lastIndex)
    }
}

/** Live tool settings shared by the Drawing and Annotation editors. */
class InkTools(initialColor: Color? = null) {
    var kind by mutableStateOf(InkKind.PEN)
    var eraser by mutableStateOf(false)

    /** Paint bucket: taps fill the enclosed area (Freehand Drawing only). */
    var fill by mutableStateOf(false)
        private set

    /** Premade shape being placed by dragging, or null (Freehand Drawing only). */
    var shape by mutableStateOf<InkShape?>(null)
        private set

    /** The shape the Shapes tool opens on: the last one picked. */
    var lastShape by mutableStateOf(InkShape.STAR)
        private set

    /** Closed shapes are placed filled in (outline plus fill) rather than as an outline. */
    var shapeFilled by mutableStateOf(false)

    /** True while the pen draws freehand (not erasing, filling or placing a shape). */
    val freehand: Boolean get() = !eraser && !fill && shape == null

    fun selectEraser() {
        fill = false
        shape = null
        eraser = true
    }

    fun selectFill() {
        eraser = false
        shape = null
        fill = true
    }

    fun selectShape(value: InkShape = lastShape) {
        eraser = false
        fill = false
        lastShape = value
        shape = value
    }

    /** Stroke thickness in dp (scaled per brush by [sizeScale]). */
    var girth by mutableFloatStateOf(3f)
    var opacity by mutableFloatStateOf(1f)

    /** Independent manual eraser parameters (diameter in dp, hardness 0..1, opacity 0.1..1). */
    var eraserSize by mutableFloatStateOf(DEFAULT_ERASER_SIZE)
    var eraserHardness by mutableFloatStateOf(DEFAULT_ERASER_HARDNESS)
    var eraserOpacity by mutableFloatStateOf(1f)

    // Color, kept as HSV so the wheel keeps its hue even at zero brightness or saturation.
    /** True = theme-adaptive "Ink" rather than a picked color. */
    var adaptive by mutableStateOf(true)
        private set
    var hue by mutableFloatStateOf(0f)
        private set
    var saturation by mutableFloatStateOf(0f)
        private set
    var brightness by mutableFloatStateOf(1f)
        private set

    init {
        setColor(initialColor)
    }

    /** The picked color, or null for adaptive "Ink". */
    val color: Color? get() = if (adaptive) null else Color.hsv(hue, saturation, brightness)

    fun displayColor(themeInk: Color): Color = color ?: themeInk

    fun setColor(value: Color?) {
        eraser = false
        if (value == null) {
            adaptive = true
            return
        }
        val hsv = FloatArray(3)
        android.graphics.Color.colorToHSV(value.toArgb(), hsv)
        adaptive = false
        // Greys have no hue; keep the wheel where it was.
        if (hsv[1] > 0.001f && hsv[2] > 0.001f) hue = hsv[0]
        saturation = hsv[1]
        brightness = hsv[2]
    }

    fun setHueSaturation(h: Float, s: Float) {
        eraser = false
        if (adaptive) brightness = brightness.coerceAtLeast(0.6f)
        adaptive = false
        hue = ((h % 360f) + 360f) % 360f
        saturation = s.coerceIn(0f, 1f)
    }

    fun updateBrightness(v: Float) {
        eraser = false
        adaptive = false
        brightness = v.coerceIn(0f, 1f)
    }

    fun selectKind(value: InkKind) {
        if (value == InkKind.ERASER) {
            selectEraser()
            return
        }
        kind = value
        eraser = false
        fill = false
        shape = null
    }

    private var cachedBrushKey: BrushKey? = null
    private var cachedBrush: Brush? = null

    /**
     * Builds (or returns cached) brush for the next stroke.
     * @param themeInk color "Ink" resolves to right now.
     * @param pxPerDp screen density.
     * @param unitsPerPx stroke-space units per screen pixel (1 for a plain canvas; smaller when
     *        strokes live in page coordinates).
     * @param epsilonScale scales tessellation tolerance (e.g. `1f / zoom`) so curves drawn while
     *        zoomed in remain smooth without changing stroke width.
     */
    fun brush(
        themeInk: Color,
        pxPerDp: Float,
        unitsPerPx: Float = 1f,
        epsilonScale: Float = 1f,
    ): Brush {
        val color = displayColor(themeInk)
        val basePx = girth * pxPerDp * unitsPerPx
        val clampedEpsilonScale = epsilonScale.coerceIn(0.2f, 1f)
        val key = BrushKey(kind, color.toArgb(), basePx, opacity, unitsPerPx, clampedEpsilonScale)
        cachedBrush?.let { if (cachedBrushKey == key) return it }
        return brushFor(kind, color, basePx, opacity, unitsPerPx, clampedEpsilonScale).also {
            cachedBrushKey = key
            cachedBrush = it
        }
    }

    private data class BrushKey(
        val kind: InkKind,
        val colorArgb: Int,
        val basePx: Float,
        val opacity: Float,
        val unitsPerPx: Float,
        val epsilonScale: Float,
    )

    companion object {
        const val HIGHLIGHTER_ALPHA = 0.35f
        const val MIN_GIRTH = 1f
        const val MAX_GIRTH = 24f
        const val MIN_ERASER_SIZE = 2f
        const val MAX_ERASER_SIZE = 72f
        const val DEFAULT_ERASER_SIZE = 16f
        const val DEFAULT_ERASER_HARDNESS = 0.85f
        const val MIN_ERASER_OPACITY = 0.1f

        /** A brush of [kind] at [basePx] (before the kind's own size scale), in [color] and [opacity]. */
        fun brushFor(
            kind: InkKind,
            color: Color,
            basePx: Float,
            opacity: Float,
            unitsPerPx: Float = 1f,
            epsilonScale: Float = 1f,
        ): Brush {
            val alpha = if (kind == InkKind.HIGHLIGHTER) HIGHLIGHTER_ALPHA * opacity else opacity
            val size = (basePx * kind.sizeScale).coerceAtLeast(0.05f)
            return Brush.createWithComposeColor(
                family = kind.family(),
                color = color.copy(alpha = alpha.coerceIn(0.05f, 1f)),
                size = size,
                epsilon = epsilonFor(kind, size, unitsPerPx, epsilonScale),
            )
        }

        /**
         * Encodes an eraser brush in stroke-space pixels: [hardness] lives in the red channel and
         * [opacity] in alpha so `Stroke` remains an immutable, serializable snapshot.
         */
        fun eraserBrushFor(
            sizePx: Float,
            hardness: Float,
            opacity: Float,
            unitsPerPx: Float = 1f,
            epsilonScale: Float = 1f,
        ): Brush {
            val size = sizePx.coerceAtLeast(0.5f)
            val color = Color(
                red = hardness.coerceIn(0f, 1f),
                green = 0f,
                blue = 0f,
                alpha = opacity.coerceIn(0.05f, 1f),
            )
            return Brush.createWithComposeColor(
                family = InkKind.ERASER.family(),
                color = color,
                size = size,
                epsilon = epsilonFor(InkKind.ERASER, size, unitsPerPx, epsilonScale),
            )
        }

        internal fun epsilonFor(
            kind: InkKind,
            size: Float,
            unitsPerPx: Float,
            epsilonScale: Float = 1f,
        ): Float {
            // On a 1:1 screen-pixel canvas (unitsPerPx = 1), 0.5px tolerance is invisible without zooming
            // and avoids 5-10x excess outline tessellation on older GPUs. When zoomed in, scale
            // epsilon down so fine details stay smooth.
            val baseEpsilon = if (kind == InkKind.SPRAY) 1.0f else 0.5f
            val clampedUnits = unitsPerPx.coerceIn(0.01f, 1f)
            val clampedScale = epsilonScale.coerceIn(0.2f, 1f)
            return min(baseEpsilon * clampedUnits * clampedScale, size).coerceAtLeast(0.01f.coerceAtMost(size))
        }
    }
}

val Stroke.isEraser: Boolean
    get() = brush.family.inkKind() == InkKind.ERASER

val Stroke.eraserHardness: Float
    get() = brush.composeColor.red.coerceIn(0f, 1f)

val Stroke.eraserOpacity: Float
    get() = brush.composeColor.alpha.coerceIn(0f, 1f)

/** Re-renders "Ink" strokes in [themeInk] (keeping their alpha); other strokes are untouched. */
fun Stroke.adaptedTo(themeInk: Color): Stroke {
    if (isEraser) return this
    val color = brush.composeColor
    if (!InkPalette.isAdaptive(color)) return this
    return copy(brush = brush.copyWithComposeColor(themeInk.copy(alpha = color.alpha)))
}
