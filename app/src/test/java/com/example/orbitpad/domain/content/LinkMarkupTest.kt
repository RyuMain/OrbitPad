package com.example.orbitpad.domain.content

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class LinkMarkupTest {

    private fun roundTrip(text: String, links: List<TextLink>) {
        val decoded = LinkMarkup.decode(LinkMarkup.encode(text, links))
        assertEquals(text, decoded.text)
        assertEquals(links, decoded.links)
    }

    @Test
    fun plainTextIsStoredUnchanged() {
        assertEquals("Buy milk (2%)", LinkMarkup.encode("Buy milk (2%)", emptyList()))
        assertEquals("[ ] todo", LinkMarkup.encode("[ ] todo", emptyList()))
        assertEquals("Buy milk", LinkMarkup.decode("Buy milk").text)
    }

    @Test
    fun linksRoundTrip() {
        roundTrip("Read the docs today", listOf(TextLink(9, 13, "https://example.com/docs")))
        roundTrip("a [b] c", listOf(TextLink(2, 5, "https://x.io")))
        roundTrip("[x](https://a.com) literal", listOf(TextLink(19, 26, "https://b.com")))
        roundTrip("path\\[odd]", emptyList())
    }

    @Test
    fun closingParenInAddressIsEscaped() {
        val raw = LinkMarkup.encode("wiki", listOf(TextLink(0, 4, "https://en.wikipedia.org/wiki/Foo_(bar)")))
        assertEquals("[wiki](https://en.wikipedia.org/wiki/Foo_(bar%29)", raw)
        assertEquals("wiki", LinkMarkup.decode(raw).text)
    }

    @Test
    fun decodeReadsMarkdownLinks() {
        val decoded = LinkMarkup.decode("See [Docs](https://example.com) now")
        assertEquals("See Docs now", decoded.text)
        assertEquals(listOf(TextLink(4, 8, "https://example.com")), decoded.links)
    }

    @Test
    fun unsafeSchemesAreNotLinks() {
        val raw = "[click](javascript:alert(1))"
        assertTrue(LinkMarkup.decode(raw).links.isEmpty())
    }

    @Test
    fun readableShowsAddress() {
        assertEquals("Docs (https://example.com)", LinkMarkup.readable("[Docs](https://example.com)"))
        assertEquals("example.com", LinkMarkup.readable("[example.com](https://example.com)"))
    }

    @Test
    fun recognizesAddresses() {
        assertEquals("https://example.com", LinkMarkup.urlFor("example.com"))
        assertEquals("https://www.orbit.space/a?b=1", LinkMarkup.urlFor("www.orbit.space/a?b=1"))
        assertEquals("http://localhost:8080/x", LinkMarkup.urlFor("http://localhost:8080/x"))
        assertNull(LinkMarkup.urlFor("e.g."))
        assertNull(LinkMarkup.urlFor("notes.txt"))
        assertNull(LinkMarkup.urlFor("3.14"))
        assertNull(LinkMarkup.urlFor("me@example.com"))
    }

    @Test
    fun typingSpaceAfterAddressLinksIt() {
        val old = "visit example.com"
        val new = "visit example.com "
        val edit = LinkMarkup.diff(old, new)
        assertEquals(listOf(TextLink(6, 17, "https://example.com")), LinkMarkup.autoLink(new, emptyList(), edit))
    }

    @Test
    fun trailingPunctuationIsNotPartOfTheLink() {
        val new = "Go to example.com. "
        val edit = LinkMarkup.diff("Go to example.com.", new)
        assertEquals(listOf(TextLink(6, 17, "https://example.com")), LinkMarkup.autoLink(new, emptyList(), edit))
    }

    @Test
    fun pastedAddressesAreLinked() {
        val new = "a https://x.com/p b.org"
        val edit = LinkMarkup.diff("", new)
        assertEquals(
            listOf(TextLink(2, 17, "https://x.com/p"), TextLink(18, 23, "https://b.org")),
            LinkMarkup.autoLink(new, emptyList(), edit),
        )
    }

    @Test
    fun typingAfterLinkStaysOutside() {
        val links = listOf(TextLink(0, 4, "https://a.com"))
        assertEquals(links, LinkMarkup.shift(links, LinkMarkup.diff("Docs", "Docsx")))
    }

    @Test
    fun typingInsideLinkExtendsIt() {
        val links = listOf(TextLink(0, 4, "https://a.com"))
        assertEquals(listOf(TextLink(0, 5, "https://a.com")), LinkMarkup.shift(links, LinkMarkup.diff("Docs", "Doxcs")))
    }

    @Test
    fun deletingLinkTextShrinksOrRemovesIt() {
        val links = listOf(TextLink(2, 6, "https://a.com"))
        assertEquals(listOf(TextLink(2, 4, "https://a.com")), LinkMarkup.shift(links, LinkMarkup.diff("a Docs b", "a Do b")))
        assertTrue(LinkMarkup.shift(links, LinkMarkup.diff("a Docs b", "a  b")).isEmpty())
    }
}
