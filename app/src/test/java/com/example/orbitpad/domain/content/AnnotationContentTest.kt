package com.example.orbitpad.domain.content

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class AnnotationContentTest {

    @Test
    fun `encodeDoc and decodeDoc round-trip preserves source and pages`() {
        val original = AnnotationDoc(
            revision = 4,
            source = AnnotationSource.IMAGE,
            sourceFile = AnnotationDoc.IMAGE_FILE,
            pages = listOf(PageSize(1080f, 1920f)),
        )
        val decoded = AnnotationCodec.decodeDoc(AnnotationCodec.encodeDoc(original))
        assertEquals(original, decoded)
    }

    @Test
    fun `sticky note looks round-trip and older notes keep the default look`() {
        val styled = CommentData(x = 1f, y = 2f, text = "hi", colorArgb = -1726917L, textColorArgb = 0xFF112233, font = NoteFont.SCRIPT)
        val layers = AnnotationLayers(pages = listOf(PageLayerData(comments = listOf(styled))))
        assertEquals(layers, AnnotationCodec.decodeLayers(AnnotationCodec.encodeLayers(layers)))

        val legacy = """{"version":1,"pages":[{"strokes":[],"comments":[{"id":"a","x":3.0,"y":4.0,"text":"old"}]}]}"""
        val old = AnnotationCodec.decodeLayers(legacy.toByteArray()).pages.single().comments.single()
        assertEquals(CommentData(id = "a", x = 3f, y = 4f, text = "old"), old)
    }

    @Test
    fun `clearing document resets source, file and pages`() {
        val cleared = AnnotationDoc(revision = 5)
        val decoded = AnnotationCodec.decodeDoc(AnnotationCodec.encodeDoc(cleared))
        assertNull(decoded.source)
        assertNull(decoded.sourceFile)
        assertTrue(decoded.pages.isEmpty())
        assertEquals(5L, decoded.revision)
    }
}
