package com.example.orbitpad.domain.content

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class TitleStyleTest {

    @Test
    fun `empty style encodes to null and decodes from null or blank or invalid json`() {
        assertTrue(TitleStyle.Empty.isEmpty)
        assertNull(TitleStyleCodec.encode(TitleStyle.Empty))
        assertEquals(TitleStyle.Empty, TitleStyleCodec.decode(null))
        assertEquals(TitleStyle.Empty, TitleStyleCodec.decode("   "))
        assertEquals(TitleStyle.Empty, TitleStyleCodec.decode("{not-valid-json"))
    }

    @Test
    fun `encode and decode round trip preserves all properties`() {
        val style = TitleStyle(
            bold = true,
            underline = false,
            font = NoteFont.SERIF,
            textColorArgb = 0xFF8E7CFFL,
            highlightArgb = TitleStyle.EXPLICIT_NONE_COLOR,
        )
        val encoded = TitleStyleCodec.encode(style)
        assertEquals(style, TitleStyleCodec.decode(encoded))
    }

    @Test
    fun `resolveWith inherits global defaults and honors explicit overrides`() {
        val global = TitleStyle(
            bold = true,
            underline = true,
            font = NoteFont.SCRIPT,
            textColorArgb = 0xFF8E7CFFL,
            highlightArgb = 0x55FFF078L,
        )

        // Fully inheriting note gets all global defaults
        val inherited = TitleStyle.Empty.resolveWith(global)
        assertTrue(inherited.bold)
        assertTrue(inherited.underline)
        assertEquals(NoteFont.SCRIPT, inherited.font)
        assertEquals(0xFF8E7CFFL, inherited.textColorArgb)
        assertEquals(0x55FFF078L, inherited.highlightArgb)

        // Note explicitly turning off bold, clearing highlight, and switching font/textColor
        val overridden = TitleStyle(
            bold = false,
            font = NoteFont.MONO,
            textColorArgb = 0xFF2FB38AL,
            highlightArgb = TitleStyle.EXPLICIT_NONE_COLOR,
        ).resolveWith(global)
        assertFalse(overridden.bold)
        assertTrue(overridden.underline) // inherited from global
        assertEquals(NoteFont.MONO, overridden.font)
        assertEquals(0xFF2FB38AL, overridden.textColorArgb)
        assertNull(overridden.highlightArgb) // EXPLICIT_NONE_COLOR clears global highlight
    }

    @Test
    fun `asGlobalDefault ignores EXPLICIT_NONE_COLOR and formats summary`() {
        val global = TitleStyle(
            bold = true,
            font = NoteFont.SERIF,
            textColorArgb = TitleStyle.EXPLICIT_NONE_COLOR,
        )
        val resolved = global.asGlobalDefault()
        assertTrue(resolved.bold)
        assertFalse(resolved.underline)
        assertEquals(NoteFont.SERIF, resolved.font)
        assertNull(resolved.textColorArgb)
        assertNull(resolved.highlightArgb)
        assertEquals("Bold · Serif", resolved.summary())
        assertEquals("Default", TitleStyle.Empty.asGlobalDefault().summary())
    }
}
