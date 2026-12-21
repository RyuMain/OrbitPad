package com.example.orbitpad.domain.content

import kotlinx.serialization.Serializable

/**
 * Brush kinds offered by the ink tools (mapped to Jetpack Ink brush families in the UI layer).
 * Stored by name, so new kinds can be appended; never rename existing ones.
 *
 * [SOLID] is not a pickable brush: it's the exact, uniform round line used by the paint bucket
 * fill and by premade shapes (no smoothing, so corners and edges land exactly where placed).
 */
@Serializable
enum class InkKind { PEN, MARKER, HIGHLIGHTER, PENCIL, PAINT, SPRAY, CALLIGRAPHY, ERASER, SOLID }

/**
 * One serialized stroke. [inputs] is the Base64 of Jetpack Ink's binary StrokeInputBatch, so
 * strokes stay fully editable (erasable, re-colorable, resolution independent).
 */
@Serializable
data class InkStrokeData(
    val inputs: String,
    val kind: InkKind,
    /** ARGB color (for ERASER, red encodes hardness and alpha encodes opacity). */
    val color: Long,
    val size: Float,
    val epsilon: Float,
    /** Edge hardness in 0f..1f (used by ERASER strokes; 1f = crisp edge, 0f = soft feather). */
    val hardness: Float = 1f,
)

/** Payload of an encrypted ink file (one canvas or one annotated page). */
@Serializable
data class InkLayerData(
    val version: Int = 1,
    val strokes: List<InkStrokeData> = emptyList(),
)

/** Canvas paper background styles specific to Freehand Drawing notes. */
@Serializable
enum class DrawingPaperStyle(val label: String) {
    THEME("Normal theme"),
    WHITE("White paper"),
    BLACK("Black paper"),
}

/**
 * What a Freehand Drawing note stores in the database. The strokes themselves live in an
 * encrypted file in the note's folder ([DrawingDoc.STROKES_FILE]); [revision] changes on
 * every edit so the save pipeline can tell when to rewrite it.
 */
@Serializable
data class DrawingDoc(
    val version: Int = 1,
    val revision: Long = 0,
    val strokeCount: Int = 0,
    val paperStyle: DrawingPaperStyle = DrawingPaperStyle.THEME,
) {
    companion object {
        const val STROKES_FILE = "drawing.ink"
        const val THUMB_DARK = "thumb-dark.png.enc"
        const val THUMB_LIGHT = "thumb-light.png.enc"
    }
}

object InkContentCodec {
    fun decodeDrawing(raw: String): DrawingDoc =
        if (raw.isBlank()) DrawingDoc()
        else runCatching { NoteContentCodec.json.decodeFromString<DrawingDoc>(raw) }.getOrElse { DrawingDoc() }

    fun encodeDrawing(doc: DrawingDoc): String = NoteContentCodec.json.encodeToString(doc)

    fun encodeLayer(layer: InkLayerData): ByteArray = NoteContentCodec.json.encodeToString(layer).toByteArray()

    fun decodeLayer(bytes: ByteArray): InkLayerData =
        runCatching { NoteContentCodec.json.decodeFromString<InkLayerData>(bytes.decodeToString()) }.getOrElse { InkLayerData() }
}
