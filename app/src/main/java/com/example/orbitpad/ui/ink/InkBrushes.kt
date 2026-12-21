package com.example.orbitpad.ui.ink

import android.graphics.Bitmap
import androidx.core.graphics.createBitmap
import androidx.ink.brush.BrushBehavior
import androidx.ink.brush.BrushCoat
import androidx.ink.brush.BrushFamily
import androidx.ink.brush.BrushPaint
import androidx.ink.brush.BrushTip
import androidx.ink.brush.SelfOverlap
import androidx.ink.brush.StockBrushes
import androidx.ink.brush.TextureBitmapStore
import androidx.ink.brush.behavior.DampingNode
import androidx.ink.brush.behavior.NoiseNode
import androidx.ink.brush.behavior.OutOfRange
import androidx.ink.brush.behavior.PolarTargetNode
import androidx.ink.brush.behavior.ProgressDomain
import androidx.ink.brush.behavior.SourceNode
import androidx.ink.brush.behavior.TargetNode
import com.example.orbitpad.domain.content.InkKind
import kotlin.math.PI
import kotlin.random.Random

/** How each brush kind is presented and scaled in the tools. */
val InkKind.label: String
    get() = when (this) {
        InkKind.PEN -> "Pen"
        InkKind.PENCIL -> "Pencil"
        InkKind.PAINT -> "Paint"
        InkKind.SPRAY -> "Spray"
        InkKind.MARKER -> "Marker"
        InkKind.HIGHLIGHTER -> "Highlight"
        InkKind.CALLIGRAPHY -> "Nib"
        InkKind.ERASER -> "Eraser"
        InkKind.SOLID -> "Solid"
    }

/** Brush size = slider value × this, so every kind feels right on the same 1–24 slider. */
val InkKind.sizeScale: Float
    get() = when (this) {
        InkKind.PEN, InkKind.PENCIL, InkKind.MARKER, InkKind.ERASER, InkKind.SOLID -> 1f
        InkKind.HIGHLIGHTER -> 3f
        InkKind.PAINT -> 2.2f
        InkKind.CALLIGRAPHY -> 2.5f
        InkKind.SPRAY -> 5f
    }

/** Order the brushes appear in the tools. */
val InkKindOrder = listOf(
    InkKind.PEN, InkKind.PENCIL, InkKind.PAINT, InkKind.SPRAY,
    InkKind.MARKER, InkKind.HIGHLIGHTER, InkKind.CALLIGRAPHY,
)

fun InkKind.family(): BrushFamily = when (this) {
    InkKind.PEN -> StockBrushes.pressurePen()
    InkKind.MARKER -> StockBrushes.marker()
    InkKind.HIGHLIGHTER -> StockBrushes.highlighter()
    InkKind.PENCIL -> InkBrushes.pencil
    InkKind.PAINT -> InkBrushes.paint
    InkKind.SPRAY -> InkBrushes.spray
    InkKind.CALLIGRAPHY -> InkBrushes.calligraphy
    InkKind.ERASER -> InkBrushes.eraser
    InkKind.SOLID -> InkBrushes.solid
}

fun BrushFamily.inkKind(): InkKind = when {
    this === InkBrushes.eraser || this == InkBrushes.eraser -> InkKind.ERASER
    this === InkBrushes.solid || this == InkBrushes.solid -> InkKind.SOLID
    this === InkBrushes.pencil || this == InkBrushes.pencil -> InkKind.PENCIL
    this === InkBrushes.paint || this == InkBrushes.paint -> InkKind.PAINT
    this === InkBrushes.spray || this == InkBrushes.spray -> InkKind.SPRAY
    this === InkBrushes.calligraphy || this == InkBrushes.calligraphy -> InkKind.CALLIGRAPHY
    this == StockBrushes.marker() -> InkKind.MARKER
    this == StockBrushes.highlighter() -> InkKind.HIGHLIGHTER
    else -> InkKind.PEN
}

/**
 * OrbitPad's custom brush families (Jetpack Ink 1.1 custom brush API). Each is created once and
 * reused: [inkKind] maps a stroke back to its kind by comparing families.
 *
 * Pressure and tilt behaviors only kick in with a stylus; with a finger they're simply skipped.
 */
object InkBrushes {

    /** Soft/hard circular eraser stroke family (rendered with PorterDuff.Mode.DST_OUT). */
    val eraser: BrushFamily by lazy {
        BrushFamily(
            tip = BrushTip(scaleX = 1f, scaleY = 1f, cornerRounding = 1f),
            paint = BrushPaint(selfOverlap = SelfOverlap.DISCARD),
            developerComment = "OrbitPad eraser",
        )
    }

    /**
     * Exact uniform round line for paint-bucket fills and premade shapes. Passthrough input (no
     * spring smoothing) keeps corners sharp and fill edges where they were computed; DISCARD
     * keeps a translucent fill even where its zig-zag path overlaps itself.
     */
    val solid: BrushFamily by lazy {
        BrushFamily(
            tip = BrushTip(scaleX = 1f, scaleY = 1f, cornerRounding = 1f),
            paint = BrushPaint(selfOverlap = SelfOverlap.DISCARD),
            inputModel = BrushFamily.InputModel.PASSTHROUGH_MODEL,
            developerComment = "OrbitPad solid fill and shapes",
        )
    }

    /** Graphite on paper: grainy texture, lighter when pressed softly or moved fast. */
    val pencil: BrushFamily by lazy {
        BrushFamily(
            tip = BrushTip(
                scaleX = 1f,
                scaleY = 1f,
                cornerRounding = 1f,
                behaviors = listOf(
                    smoothed(SourceNode.Source.NORMALIZED_PRESSURE, 0f, 1f, TargetNode.Target.OPACITY_MULTIPLIER, 0.4f, 1f, 0.08f),
                    smoothed(SourceNode.Source.NORMALIZED_PRESSURE, 0f, 1f, TargetNode.Target.SIZE_MULTIPLIER, 0.8f, 1.15f, 0.1f),
                    smoothed(SourceNode.Source.TILT_IN_RADIANS, 0f, (PI / 2).toFloat(), TargetNode.Target.WIDTH_MULTIPLIER, 1f, 2.2f, 0.1f),
                    smoothed(
                        SourceNode.Source.SPEED_IN_MULTIPLES_OF_BRUSH_SIZE_PER_SECOND, 0f, 60f,
                        TargetNode.Target.OPACITY_MULTIPLIER, 1f, 0.7f, 0.15f,
                    ),
                    noise(TargetNode.Target.POSITION_OFFSET_LATERAL_IN_MULTIPLES_OF_BRUSH_SIZE, -0.05f, 0.05f, 0.25f, seed = 11),
                ),
            ),
            paint = BrushPaint(
                textureLayers = listOf(
                    BrushPaint.TilingTexture(
                        clientTextureId = InkTextures.PENCIL_GRAIN,
                        sizeX = 64f,
                        sizeY = 64f,
                        sizeUnit = BrushPaint.TextureLayer.SizeUnit.STROKE_COORDINATES,
                        blendMode = BrushPaint.TextureLayer.BlendMode.MODULATE,
                    ),
                ),
                colorFunctions = listOf(BrushPaint.ColorFunction.OpacityMultiplier(0.9f)),
                selfOverlap = SelfOverlap.ANY,
            ),
            developerComment = "OrbitPad pencil",
        )
    }

    /**
     * Wet paint: a soft translucent bleed under a canvas-textured body whose edges wander and
     * swell slightly, like a loaded round brush.
     */
    val paint: BrushFamily by lazy {
        val grain = BrushPaint.TilingTexture(
            clientTextureId = InkTextures.PAINT_GRAIN,
            sizeX = 160f,
            sizeY = 160f,
            sizeUnit = BrushPaint.TextureLayer.SizeUnit.STROKE_COORDINATES,
            blendMode = BrushPaint.TextureLayer.BlendMode.MODULATE,
        )
        BrushFamily(
            coats = listOf(
                BrushCoat(
                    tip = BrushTip(
                        scaleX = 1.25f,
                        scaleY = 1.25f,
                        cornerRounding = 1f,
                        behaviors = listOf(
                            smoothed(SourceNode.Source.NORMALIZED_PRESSURE, 0f, 1f, TargetNode.Target.SIZE_MULTIPLIER, 0.7f, 1.2f, 0.12f),
                            noise(TargetNode.Target.POSITION_OFFSET_LATERAL_IN_MULTIPLES_OF_BRUSH_SIZE, -0.08f, 0.08f, 0.6f, seed = 3),
                        ),
                    ),
                    paint = BrushPaint(
                        colorFunctions = listOf(BrushPaint.ColorFunction.OpacityMultiplier(0.25f)),
                        // DISCARD: no bright blobs where the stroke pauses or crosses itself.
                        selfOverlap = SelfOverlap.DISCARD,
                    ),
                ),
                BrushCoat(
                    tip = BrushTip(
                        scaleX = 1f,
                        scaleY = 0.85f,
                        cornerRounding = 0.9f,
                        behaviors = listOf(
                            smoothed(SourceNode.Source.NORMALIZED_PRESSURE, 0f, 1f, TargetNode.Target.SIZE_MULTIPLIER, 0.6f, 1.25f, 0.12f),
                            noise(TargetNode.Target.POSITION_OFFSET_LATERAL_IN_MULTIPLES_OF_BRUSH_SIZE, -0.03f, 0.03f, 0.8f, seed = 5),
                            noise(TargetNode.Target.WIDTH_MULTIPLIER, 0.85f, 1.05f, 1.5f, seed = 9),
                        ),
                    ),
                    paint = BrushPaint(
                        textureLayers = listOf(grain),
                        selfOverlap = SelfOverlap.ANY,
                    ),
                ),
            ),
            developerComment = "OrbitPad paint brush",
        )
    }

    /** Airbrush: tiny dots scattered around the path, denser toward the centre. */
    val spray: BrushFamily by lazy {
        val scatter = BrushBehavior(
            terminalNode = PolarTargetNode(
                target = PolarTargetNode.PolarTarget.POSITION_OFFSET_ABSOLUTE_IN_RADIANS_AND_MULTIPLES_OF_BRUSH_SIZE,
                angleRangeStart = 0f,
                angleRangeEnd = (2 * PI).toFloat(),
                angleInput = NoiseNode(seed = 7, varyOver = ProgressDomain.DISTANCE_IN_MULTIPLES_OF_BRUSH_SIZE, basePeriod = 0.007f),
                magnitudeRangeStart = 0f,
                magnitudeRangeEnd = 0.55f,
                magnitudeInput = NoiseNode(seed = 13, varyOver = ProgressDomain.DISTANCE_IN_MULTIPLES_OF_BRUSH_SIZE, basePeriod = 0.011f),
            ),
        )
        BrushFamily(
            tip = BrushTip(
                scaleX = 0.075f,
                scaleY = 0.075f,
                cornerRounding = 1f,
                particleGapDistanceScale = 0.045f,
                particleGapDurationMillis = 12L,
                behaviors = listOf(
                    scatter,
                    BrushBehavior(
                        terminalNode = TargetNode(
                            target = TargetNode.Target.SIZE_MULTIPLIER,
                            targetModifierRangeStart = 0.5f,
                            targetModifierRangeEnd = 1.5f,
                            input = NoiseNode(seed = 21, varyOver = ProgressDomain.DISTANCE_IN_MULTIPLES_OF_BRUSH_SIZE, basePeriod = 0.019f),
                        ),
                    ),
                    BrushBehavior(
                        terminalNode = TargetNode(
                            target = TargetNode.Target.OPACITY_MULTIPLIER,
                            targetModifierRangeStart = 0.35f,
                            targetModifierRangeEnd = 1f,
                            input = NoiseNode(seed = 29, varyOver = ProgressDomain.DISTANCE_IN_MULTIPLES_OF_BRUSH_SIZE, basePeriod = 0.029f),
                        ),
                    ),
                    smoothed(SourceNode.Source.NORMALIZED_PRESSURE, 0f, 1f, TargetNode.Target.OPACITY_MULTIPLIER, 0.5f, 1f, 0.1f),
                ),
            ),
            paint = BrushPaint(selfOverlap = SelfOverlap.ANY),
            developerComment = "OrbitPad spray",
        )
    }

    /** Broad-edged nib held at 40°: thick and thin strokes depending on direction. */
    val calligraphy: BrushFamily by lazy {
        BrushFamily(
            tip = BrushTip(
                scaleX = 0.22f,
                scaleY = 1f,
                cornerRounding = 0.3f,
                rotationDegrees = 40f,
                behaviors = listOf(
                    smoothed(SourceNode.Source.NORMALIZED_PRESSURE, 0f, 1f, TargetNode.Target.SIZE_MULTIPLIER, 0.75f, 1.2f, 0.1f),
                ),
            ),
            paint = BrushPaint(selfOverlap = SelfOverlap.ANY),
            developerComment = "OrbitPad calligraphy nib",
        )
    }

    private fun smoothed(
        source: SourceNode.Source,
        sourceStart: Float,
        sourceEnd: Float,
        target: TargetNode.Target,
        targetStart: Float,
        targetEnd: Float,
        dampingSeconds: Float,
    ) = BrushBehavior(
        terminalNode = TargetNode(
            target = target,
            targetModifierRangeStart = targetStart,
            targetModifierRangeEnd = targetEnd,
            input = DampingNode(
                dampOver = ProgressDomain.TIME_IN_SECONDS,
                strength = dampingSeconds,
                input = SourceNode(source, sourceStart, sourceEnd, OutOfRange.CLAMP),
            ),
        ),
    )

    private fun noise(target: TargetNode.Target, start: Float, end: Float, periodCm: Float, seed: Int) = BrushBehavior(
        terminalNode = TargetNode(
            target = target,
            targetModifierRangeStart = start,
            targetModifierRangeEnd = end,
            input = NoiseNode(seed = seed, varyOver = ProgressDomain.DISTANCE_IN_CENTIMETERS, basePeriod = periodCm),
        ),
    )
}

/**
 * Procedurally generated, seamlessly tiling textures for the pencil and paint brushes, so no
 * image assets are needed. White pixels with varying alpha: MODULATE multiplies them into the ink.
 */
object InkTextures : TextureBitmapStore {
    const val PENCIL_GRAIN = "orbitpad-pencil-grain"
    const val PAINT_GRAIN = "orbitpad-paint-grain"

    private const val GRAIN_SIZE = 128

    private val pencilGrain: Bitmap by lazy { grain(blurRadius = 1, minAlpha = 0.25f, seed = 17) }
    private val paintGrain: Bitmap by lazy { grain(blurRadius = 3, minAlpha = 0.55f, seed = 23) }

    override fun get(clientTextureId: String): Bitmap? = when (clientTextureId) {
        PENCIL_GRAIN -> pencilGrain
        PAINT_GRAIN -> paintGrain
        else -> null
    }

    /** Random noise, box-blurred with wrap-around (so the tile has no seams), mapped to alpha. */
    private fun grain(blurRadius: Int, minAlpha: Float, seed: Int): Bitmap {
        val size = GRAIN_SIZE
        val random = Random(seed)
        var values = FloatArray(size * size) { random.nextFloat() }
        repeat(2) {
            values = blur(values, size, blurRadius, horizontal = true)
            values = blur(values, size, blurRadius, horizontal = false)
        }
        // Stretch the (now narrow) value range back to 0..1 for contrast.
        val lo = values.min()
        val hi = values.max().coerceAtLeast(lo + 1e-4f)
        val pixels = IntArray(size * size) { i ->
            val t = (values[i] - lo) / (hi - lo)
            val alpha = ((minAlpha + (1f - minAlpha) * t) * 255f).toInt().coerceIn(0, 255)
            (alpha shl 24) or 0x00FFFFFF
        }
        return createBitmap(size, size).apply { setPixels(pixels, 0, size, 0, 0, size, size) }
    }

    private fun blur(src: FloatArray, size: Int, radius: Int, horizontal: Boolean): FloatArray {
        if (radius <= 0) return src
        val out = FloatArray(src.size)
        val span = radius * 2 + 1
        for (row in 0 until size) {
            for (col in 0 until size) {
                var sum = 0f
                for (k in -radius..radius) {
                    val idx = if (horizontal) {
                        row * size + Math.floorMod(col + k, size)
                    } else {
                        Math.floorMod(row + k, size) * size + col
                    }
                    sum += src[idx]
                }
                out[row * size + col] = sum / span
            }
        }
        return out
    }
}
