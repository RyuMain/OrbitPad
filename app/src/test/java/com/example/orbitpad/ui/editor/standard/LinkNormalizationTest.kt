package com.example.orbitpad.ui.editor.standard

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class LinkNormalizationTest {

    @Test
    fun `bare domains get https`() {
        assertEquals("https://example.com", normalizeLink("example.com"))
        assertEquals("https://example.com/a?b=1", normalizeLink(" example.com/a?b=1 "))
    }

    @Test
    fun `web, mail and phone links are kept as-is`() {
        assertEquals("http://example.com", normalizeLink("http://example.com"))
        assertEquals("mailto:me@example.com", normalizeLink("mailto:me@example.com"))
        assertEquals("tel:+15551234", normalizeLink("tel:+15551234"))
    }

    @Test
    fun `dangerous or malformed links are rejected`() {
        assertNull(normalizeLink("javascript:alert(1)"))
        assertNull(normalizeLink("intent://scan#Intent;end"))
        assertNull(normalizeLink("file:///sdcard/x"))
        assertNull(normalizeLink("not a link"))
        assertNull(normalizeLink(""))
    }
}
