package com.example.orbitpad.domain.content

import org.junit.Assert.assertEquals
import org.junit.Test

class InkContentTest {

    @Test
    fun `encodeDrawing and decodeDrawing round-trip preserves paperStyle`() {
        DrawingPaperStyle.entries.forEach { style ->
            val original = DrawingDoc(
                version = 1,
                revision = 7L,
                strokeCount = 12,
                paperStyle = style,
            )
            val decoded = InkContentCodec.decodeDrawing(InkContentCodec.encodeDrawing(original))
            assertEquals(original, decoded)
            assertEquals(style, decoded.paperStyle)
        }
    }

    @Test
    fun `legacy drawing json without paperStyle defaults to THEME`() {
        val legacyJson = """{"version":1,"revision":3,"strokeCount":5}"""
        val decoded = InkContentCodec.decodeDrawing(legacyJson)
        assertEquals(3L, decoded.revision)
        assertEquals(5, decoded.strokeCount)
        assertEquals(DrawingPaperStyle.THEME, decoded.paperStyle)
    }

    @Test
    fun `eraser stroke data round-trips hardness and legacy json defaults hardness to 1`() {
        val eraserLayer = InkLayerData(
            strokes = listOf(
                InkStrokeData(
                    inputs = "AQID",
                    kind = InkKind.ERASER,
                    color = 0x80FF0000L,
                    size = 28f,
                    epsilon = 0.5f,
                    hardness = 0.35f,
                ),
            ),
        )
        val decoded = InkContentCodec.decodeLayer(InkContentCodec.encodeLayer(eraserLayer))
        assertEquals(1, decoded.strokes.size)
        assertEquals(InkKind.ERASER, decoded.strokes.first().kind)
        assertEquals(0.35f, decoded.strokes.first().hardness, 0.0001f)
        assertEquals(28f, decoded.strokes.first().size, 0.0001f)

        val legacyLayerJson = """{"version":1,"strokes":[{"inputs":"AQID","kind":"PEN","color":-1,"size":4.0,"epsilon":0.5}]}"""
        val legacyDecoded = InkContentCodec.decodeLayer(legacyLayerJson.toByteArray())
        assertEquals(1, legacyDecoded.strokes.size)
        assertEquals(1f, legacyDecoded.strokes.first().hardness, 0.0001f)
    }
}
