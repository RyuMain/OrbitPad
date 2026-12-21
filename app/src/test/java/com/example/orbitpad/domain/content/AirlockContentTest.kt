package com.example.orbitpad.domain.content

import com.example.orbitpad.ui.editor.airlock.AirlockBadgeIcon
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class AirlockContentTest {

    @Test
    fun `legacy airlock doc without customization fields decodes with null defaults`() {
        val legacyJson = """
            {
              "version": 2,
              "mode": "BOXES",
              "entries": [
                {
                  "id": "e1",
                  "label": "PayPal",
                  "username": "me@example.com",
                  "secret": "hunter2",
                  "notes": ""
                }
              ],
              "text": ""
            }
        """.trimIndent()

        val decoded = AirlockCodec.decode(legacyJson)
        val entry = decoded.entries.single()
        assertEquals("PayPal", entry.label)
        assertNull(entry.badgeColorArgb)
        assertNull(entry.badgeIconKey)
        assertNull(entry.cardColorArgb)
        assertNull(entry.cardThemeKey)
        assertNull(entry.nameColorArgb)
        assertTrue(entry.nameBold)
        assertFalse(entry.nameItalic)
        assertFalse(entry.hasCustomStyle())
        assertTrue(entry.accounts.isEmpty())
    }

    private fun account(label: String, user: String = "", pass: String = "", notes: String = "") =
        AirlockAccount(label = label, username = user, secret = pass, notes = notes)

    /** Everything except ids, which text can't carry. */
    private fun List<AirlockEntry>.contents() = map { e ->
        listOf(e.label, e.username, e.secret, e.notes) to e.accounts.map { listOf(it.label, it.username, it.secret, it.notes) }
    }

    @Test
    fun `accounts round-trip through saved content and keep a box from being blank`() {
        val entry = AirlockEntry(accounts = listOf(account("Work", "me@work.com", "pw")))
        assertFalse(entry.isBlank())
        assertTrue(AirlockEntry(accounts = listOf(account(""))).isBlank())
        val doc = AirlockDoc(entries = listOf(entry))
        assertEquals(doc, AirlockCodec.decode(AirlockCodec.encode(doc)))
    }

    @Test
    fun `accounts survive switching to text and back`() {
        val entries = listOf(
            AirlockEntry(
                label = "Google", username = "main@gmail.com", secret = "a;b,c", notes = "one\ntwo",
                accounts = listOf(
                    account("Work", "me@work.com", "p: w", "line one\nline two"),
                    account("Old personal one"),
                    account("", "noname@gmail.com", "x"),
                    account("Kid › School", "kid@gmail.com", "y"),
                ),
            ),
            // Same name, and no login of its own.
            AirlockEntry(label = "Google", accounts = listOf(account("Side", "side@gmail.com", "z"))),
            AirlockEntry(label = "My three words", accounts = listOf(account("Only", pass = "q"))),
            AirlockEntry(accounts = listOf(account("Lost", "lost@x.com", "w"))),
            AirlockEntry(label = "PayPal", username = "u@x.com", secret = "hunter2"),
        )
        assertEquals(entries.contents(), AirlockImport.parse(AirlockImport.format(entries)).contents())
    }

    @Test
    fun `both gold themes are hidden until unlocked and fall back to default`() {
        assertEquals(
            listOf(AirlockEntryTheme.ASTRONAUT_DARK, AirlockEntryTheme.ASTRONAUT_LIGHT),
            AirlockEntryTheme.entries.filter { it.astronautOnly },
        )
        assertNull(AirlockEntryTheme.displayKey(AirlockEntryTheme.ASTRONAUT_LIGHT.key, isAstronaut = false))
        val obsidian = AirlockEntryTheme.ASTRONAUT_DARK.key
        assertNull(AirlockEntryTheme.displayKey(obsidian, isAstronaut = false))
        assertEquals(obsidian, AirlockEntryTheme.displayKey(obsidian, isAstronaut = true))
        assertEquals(AirlockEntryTheme.NEBULA.key, AirlockEntryTheme.displayKey(AirlockEntryTheme.NEBULA.key, isAstronaut = false))
        assertNull(AirlockEntryTheme.displayKey(null, isAstronaut = false))
    }

    @Test
    fun `entry name style round-trips and counts as custom styling`() {
        val styled = AirlockEntry(label = "Bank", nameColorArgb = 0xFFE5A93B, nameBold = false, nameItalic = true)
        assertTrue(styled.hasCustomStyle())
        assertTrue(AirlockEntry(label = "x", nameItalic = true).hasCustomStyle())
        assertTrue(AirlockEntry(label = "x", nameBold = false).hasCustomStyle())

        val decoded = AirlockCodec.decode(AirlockCodec.encode(AirlockDoc(entries = listOf(styled)))).entries.single()
        assertEquals(0xFFE5A93B, decoded.nameColorArgb)
        assertFalse(decoded.nameBold)
        assertTrue(decoded.nameItalic)
    }

    @Test
    fun `airlock doc round-trips badge and card appearance customization`() {
        val doc = AirlockDoc(
            mode = AirlockMode.BOXES,
            entries = listOf(
                AirlockEntry(
                    id = "a1",
                    label = "GitHub",
                    username = "alex@orbit.dev",
                    secret = "s3cr3t",
                    badgeColorArgb = 0xFF4E7DFFL,
                    badgeIconKey = AirlockBadgeIcon.CODE.key,
                    cardColorArgb = 0xFFCFC3F2L,
                ),
                AirlockEntry(
                    id = "a2",
                    label = "Orbital Bank",
                    username = "alex@orbitpad.app",
                    secret = "pin1234",
                    badgeColorArgb = -1726917L, // signed Int.toLong() from Color.toArgb()
                    badgeIconKey = AirlockBadgeIcon.CARD.key,
                    cardThemeKey = AirlockEntryTheme.NEBULA.key,
                ),
            ),
        )

        val decoded = AirlockCodec.decode(AirlockCodec.encode(doc))
        assertEquals(doc, decoded)
        assertTrue(decoded.entries[0].hasCustomStyle())
        assertTrue(decoded.entries[1].hasCustomStyle())
        assertEquals(AirlockEntryTheme.NEBULA, AirlockEntryTheme.fromKey(decoded.entries[1].cardThemeKey))
        assertEquals(AirlockBadgeIcon.CODE, AirlockBadgeIcon.fromKey(decoded.entries[0].badgeIconKey))
    }

    @Test
    fun `all built-in app themes and badge icons resolve by stable keys`() {
        AirlockEntryTheme.entries.forEach { theme ->
            assertEquals(theme, AirlockEntryTheme.fromKey(theme.key))
        }
        assertNull(AirlockEntryTheme.fromKey("unknown_theme"))
        assertNull(AirlockEntryTheme.fromKey(null))

        AirlockBadgeIcon.entries.forEach { icon ->
            assertEquals(icon, AirlockBadgeIcon.fromKey(icon.key))
        }
        assertNull(AirlockBadgeIcon.fromKey("unknown_icon"))
        assertNull(AirlockBadgeIcon.fromKey(null))
    }

    @Test
    fun `airlock entries bulk deletion preserves order when restored`() {
        val entries = mutableListOf(
            AirlockEntry(id = "e1", label = "PayPal"),
            AirlockEntry(id = "e2", label = "GitHub"),
            AirlockEntry(id = "e3", label = "Google"),
        )
        val selected = setOf("e1", "e3")
        val removed = mutableListOf<Pair<Int, AirlockEntry>>()
        for (i in entries.indices.reversed()) {
            if (entries[i].id in selected) {
                removed.add(i to entries.removeAt(i))
            }
        }
        val restoredList = removed.reversed()
        assertEquals(1, entries.size)
        assertEquals("GitHub", entries[0].label)
        assertEquals(2, restoredList.size)
        restoredList.forEach { (index, entry) ->
            entries.add(index.coerceIn(0, entries.size), entry)
        }
        assertEquals(3, entries.size)
        assertEquals("PayPal", entries[0].label)
        assertEquals("GitHub", entries[1].label)
        assertEquals("Google", entries[2].label)
    }

    @Test
    fun `isImportant field round-trips and marks entry custom`() {
        val entry = AirlockEntry(id = "e1", label = "Mastercard", isImportant = true)
        assertTrue(entry.isImportant)
        assertTrue(entry.hasCustomStyle())
        val doc = AirlockDoc(entries = listOf(entry))
        val decoded = AirlockCodec.decode(AirlockCodec.encode(doc))
        assertTrue(decoded.entries.single().isImportant)
    }

    @Test
    fun `airlock entry manual reordering moves items correctly`() {
        val entries = mutableListOf("PayPal", "GitHub", "Google")
        val item = entries.removeAt(0)
        entries.add(2, item)
        assertEquals(listOf("GitHub", "Google", "PayPal"), entries)
    }
}
