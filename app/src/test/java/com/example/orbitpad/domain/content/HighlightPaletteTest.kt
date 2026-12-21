package com.example.orbitpad.domain.content

import org.junit.Assert.assertEquals
import org.junit.Test

class HighlightPaletteTest {

    @Test
    fun upgradesLegacyPastelHighlightsInHtml() {
        val old = """<p>Hi <span style="background: rgba(246, 210, 188, 0.55);">there</span></p>"""
        val upgraded = HighlightPalette.upgradeHtml(old)
        assertEquals("""<p>Hi <span style="background: rgba(255, 199, 44, 0.48);">there</span></p>""", upgraded)
    }

    @Test
    fun leavesOtherColoursAlone() {
        val html = """<span style="background: rgba(10, 20, 30, 0.55); color: rgba(246, 210, 188, 1.0);">x</span>"""
        assertEquals(html, HighlightPalette.upgradeHtml(html))
    }

    @Test
    fun upgradesLegacyTitleHighlightArgb() {
        val legacyPeach = (0x8C shl 24 or 0xF6D2BC).toLong()
        assertEquals(HighlightPalette.inks.first().argb.toLong(), HighlightPalette.upgradeArgb(legacyPeach))
        val custom = 0xFF123456.toInt().toLong()
        assertEquals(custom, HighlightPalette.upgradeArgb(custom))
    }

    @Test
    fun resolvedTitleStyleUsesNewInk() {
        val legacyMint = (0x8C shl 24 or 0xC2E8D8).toLong()
        val resolved = TitleStyle(highlightArgb = legacyMint).resolveWith(TitleStyle.Empty)
        val mint = HighlightPalette.inks.first { it.label == "Lunar mint" }
        assertEquals(mint.argb.toLong(), resolved.highlightArgb)
    }
}
