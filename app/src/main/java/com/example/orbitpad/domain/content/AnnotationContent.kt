package com.example.orbitpad.domain.content

import kotlinx.serialization.Serializable

@Serializable
enum class AnnotationSource { PDF, IMAGE }

/** Page size in page units (PDF points for PDFs, pixels for images). */
@Serializable
data class PageSize(val width: Float, val height: Float)

/** A sticky note pinned to a point on a page (page units). */
@Serializable
data class CommentData(
    val id: String = newId(),
    val x: Float,
    val y: Float,
    val text: String,
    /** Paper color; null = the default sticky note color. */
    val colorArgb: Long? = null,
    /** Text color; null = dark or light, whichever reads best on the paper. */
    val textColorArgb: Long? = null,
    val font: NoteFont = NoteFont.SANS,
)

@Serializable
data class PageLayerData(
    val strokes: List<InkStrokeData> = emptyList(),
    val comments: List<CommentData> = emptyList(),
)

/** Encrypted payload: ink + comments for every page. */
@Serializable
data class AnnotationLayers(
    val version: Int = 1,
    val pages: List<PageLayerData> = emptyList(),
)

/**
 * What a PDF & Photo Annotation note stores in the database. The imported document is kept
 * in the note's folder ([sourceFile]); ink and comments live in an encrypted file.
 */
@Serializable
data class AnnotationDoc(
    val version: Int = 1,
    val revision: Long = 0,
    val source: AnnotationSource? = null,
    val sourceFile: String? = null,
    val pages: List<PageSize> = emptyList(),
) {
    companion object {
        const val LAYERS_FILE = "annotation.ink"
        const val PDF_FILE = "source.pdf"
        const val IMAGE_FILE = "source.img"
    }
}

object AnnotationCodec {
    fun decodeDoc(raw: String): AnnotationDoc =
        if (raw.isBlank()) AnnotationDoc()
        else runCatching { NoteContentCodec.json.decodeFromString<AnnotationDoc>(raw) }.getOrElse { AnnotationDoc() }

    fun encodeDoc(doc: AnnotationDoc): String = NoteContentCodec.json.encodeToString(doc)

    fun encodeLayers(layers: AnnotationLayers): ByteArray = NoteContentCodec.json.encodeToString(layers).toByteArray()

    fun decodeLayers(bytes: ByteArray): AnnotationLayers =
        runCatching { NoteContentCodec.json.decodeFromString<AnnotationLayers>(bytes.decodeToString()) }.getOrElse { AnnotationLayers() }
}
