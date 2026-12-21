package com.example.orbitpad.domain.content

/** A link over the visible characters [start, end). */
data class TextLink(val start: Int, val end: Int, val url: String)

/** Visible text plus the links laid over it. */
data class LinkedText(val text: String, val links: List<TextLink> = emptyList())

/**
 * One contiguous edit: [removed] characters at [start] were replaced by [inserted] characters.
 * Derived by comparing the text before and after a change.
 */
data class TextEdit(val start: Int, val removed: Int, val inserted: Int) {
    val insertedEnd: Int get() = start + inserted
}

/**
 * Links inside plain-text note fields (checklist rows, Flight Log entries, Airlock notes).
 *
 * Those fields are stored as plain strings, so a link is written inline as Markdown,
 * `[label](https://example.com)`. Text without links is stored exactly as typed, which keeps old
 * notes and older app versions working. Only web, email and phone links are recognized, so a
 * note can't carry other schemes (javascript:, intent:, file:, …).
 */
object LinkMarkup {

    // ── Storage format ───────────────────────────────────────────────────────

    fun decode(raw: String): LinkedText {
        if ('[' !in raw) return LinkedText(raw)
        val out = StringBuilder(raw.length)
        val links = mutableListOf<TextLink>()
        var i = 0
        while (i < raw.length) {
            val c = raw[i]
            if (c == '\\' && i + 1 < raw.length && (raw[i + 1] == '[' || raw[i + 1] == ']')) {
                out.append(raw[i + 1])
                i += 2
                continue
            }
            if (c == '[') {
                val parsed = parseLinkAt(raw, i)
                if (parsed != null) {
                    val start = out.length
                    out.append(parsed.label)
                    links += TextLink(start, out.length, parsed.url)
                    i = parsed.next
                    continue
                }
            }
            out.append(c)
            i++
        }
        return LinkedText(out.toString(), links)
    }

    fun encode(text: String, links: List<TextLink>): String {
        val valid = links
            .filter { it.start in 0 until it.end && it.end <= text.length && isSafeUrl(it.url) }
            .sortedBy { it.start }
        if (valid.isEmpty() && '[' !in text && ']' !in text) return text
        val sb = StringBuilder(text.length + valid.size * 24)
        var pos = 0
        valid.forEach { link ->
            if (link.start < pos) return@forEach // overlapping: keep the earlier link
            appendPlain(sb, text, pos, link.start, linksFollow = true)
            sb.append('[')
            text.substring(link.start, link.end).forEach { ch ->
                if (ch == '[' || ch == ']') sb.append('\\')
                sb.append(ch)
            }
            sb.append("](").append(link.url.replace(")", "%29").replace(" ", "%20")).append(')')
            pos = link.end
        }
        appendPlain(sb, text, pos, text.length, linksFollow = false)
        return sb.toString()
    }

    /** Visible text only (snippets, search body, word counts). */
    fun plain(raw: String): String = if ('[' !in raw) raw else decode(raw).text

    /** Visible text with each link's address after it, e.g. "Docs (https://example.com)", for exports. */
    fun readable(raw: String): String {
        if ('[' !in raw) return raw
        val decoded = decode(raw)
        if (decoded.links.isEmpty()) return decoded.text
        val sb = StringBuilder()
        var pos = 0
        decoded.links.sortedBy { it.start }.forEach { link ->
            if (link.start < pos) return@forEach
            val label = decoded.text.substring(link.start, link.end)
            sb.append(decoded.text, pos, link.end)
            if (normalizeUrl(label) != link.url && label != link.url) sb.append(" (").append(link.url).append(')')
            pos = link.end
        }
        sb.append(decoded.text, pos, decoded.text.length)
        return sb.toString()
    }

    private class ParsedLink(val label: String, val url: String, val next: Int)

    private fun parseLinkAt(raw: String, open: Int): ParsedLink? {
        val label = StringBuilder()
        var j = open + 1
        while (j < raw.length) {
            val ch = raw[j]
            when {
                ch == '\\' && j + 1 < raw.length && (raw[j + 1] == '[' || raw[j + 1] == ']') -> {
                    label.append(raw[j + 1])
                    j += 2
                }
                ch == ']' -> break
                ch == '[' || ch == '\n' -> return null
                else -> {
                    label.append(ch)
                    j++
                }
            }
        }
        if (j >= raw.length || label.isEmpty()) return null
        if (j + 1 >= raw.length || raw[j + 1] != '(') return null
        val urlStart = j + 2
        var k = urlStart
        while (k < raw.length && raw[k] != ')') {
            if (raw[k].isWhitespace()) return null
            k++
        }
        if (k >= raw.length) return null
        val url = raw.substring(urlStart, k)
        if (!isSafeUrl(url)) return null
        return ParsedLink(label.toString(), url, k + 1)
    }

    /** Escapes only brackets that would otherwise be read back as link syntax or an escape. */
    private fun appendPlain(sb: StringBuilder, text: String, from: Int, to: Int, linksFollow: Boolean) {
        for (k in from until to) {
            val ch = text[k]
            val afterBackslash = k > from && text[k - 1] == '\\'
            val escape = when (ch) {
                '[' -> afterBackslash || linksFollow || text.indexOf("](", k).let { it in k until to }
                ']' -> afterBackslash
                else -> false
            }
            if (escape) sb.append('\\')
            sb.append(ch)
        }
    }

    // ── Addresses ────────────────────────────────────────────────────────────

    fun isSafeUrl(url: String): Boolean {
        val lower = url.lowercase()
        return when {
            lower.startsWith("https://") || lower.startsWith("http://") -> url.length > lower.indexOf("//") + 2
            lower.startsWith("mailto:") || lower.startsWith("tel:") -> url.length > lower.indexOf(':') + 1
            else -> false
        } && url.none { it.isWhitespace() }
    }

    /** What the user typed in an address box, as a safe link (or null if it isn't one). */
    fun normalizeUrl(raw: String): String? {
        val value = raw.trim()
        if (value.isEmpty() || value.any { it.isWhitespace() }) return null
        val lower = value.lowercase()
        return when {
            lower.startsWith("https://") || lower.startsWith("http://") -> value.takeIf(::isSafeUrl)
            lower.startsWith("mailto:") || lower.startsWith("tel:") -> value.takeIf(::isSafeUrl)
            ':' in value.substringBefore('/') && !PORT.matches(value.substringBefore('/')) -> null // other scheme
            '.' in value -> "https://$value"
            else -> null
        }
    }

    private val PORT = Regex("^[A-Za-z0-9.-]+:\\d{1,5}$")

    private val SCHEME_URL = Regex(
        "^https?://[\\p{L}\\p{N}-]+(?:\\.[\\p{L}\\p{N}-]+)*(?::\\d{1,5})?(?:[/?#]\\S*)?$",
        RegexOption.IGNORE_CASE,
    )
    private val DOMAIN_URL = Regex(
        "^((?:[\\p{L}\\p{N}](?:[\\p{L}\\p{N}-]*[\\p{L}\\p{N}])?\\.)+)([a-z]{2,24})(?::\\d{1,5})?(?:[/?#]\\S*)?$",
        RegexOption.IGNORE_CASE,
    )

    /** Top-level domains that make a bare "name.tld" read as an address (not "e.g." or "notes.txt"). */
    private val KNOWN_TLDS = setOf(
        "com", "org", "net", "edu", "gov", "mil", "int", "info", "biz", "io", "co", "ai", "app", "dev",
        "me", "tv", "gg", "ly", "so", "to", "fm", "xyz", "site", "online", "store", "shop", "tech", "blog",
        "news", "page", "cloud", "design", "art", "music", "live", "world", "space", "today", "website",
        "us", "uk", "ca", "au", "nz", "ie", "de", "fr", "es", "it", "nl", "be", "ch", "at", "se", "no",
        "fi", "dk", "pl", "pt", "cz", "gr", "ru", "ua", "jp", "cn", "kr", "in", "sg", "hk", "tw", "br",
        "mx", "ar", "cl", "za", "eu", "asia",
    )

    /** The link address for [token] when it reads as a web address, otherwise null. */
    fun urlFor(token: String): String? {
        if (token.length < 4 || '@' in token) return null
        val lower = token.lowercase()
        if (lower.startsWith("http://") || lower.startsWith("https://")) {
            return token.takeIf { SCHEME_URL.matches(it) }
        }
        val match = DOMAIN_URL.matchEntire(token) ?: return null
        val tld = match.groupValues[2].lowercase()
        val isWww = lower.startsWith("www.")
        if (!isWww && tld !in KNOWN_TLDS) return null
        return "https://$token"
    }

    // ── Editing ──────────────────────────────────────────────────────────────

    /** The single contiguous change that turns [old] into [new]. */
    fun diff(old: String, new: String): TextEdit {
        val max = minOf(old.length, new.length)
        var prefix = 0
        while (prefix < max && old[prefix] == new[prefix]) prefix++
        var suffix = 0
        while (suffix < max - prefix && old[old.length - 1 - suffix] == new[new.length - 1 - suffix]) suffix++
        return TextEdit(prefix, old.length - prefix - suffix, new.length - prefix - suffix)
    }

    /**
     * Moves [links] through [edit]. Text typed inside a link joins it; text typed at either edge
     * stays outside (so typing after a link doesn't keep extending it). Deleted text shrinks a link,
     * and a link whose text is entirely deleted goes away.
     */
    fun shift(links: List<TextLink>, edit: TextEdit): List<TextLink> {
        if (links.isEmpty()) return links
        val p = edit.start
        val oldEnd = p + edit.removed
        val delta = edit.inserted - edit.removed
        return links.mapNotNull { link ->
            val a = link.start
            val b = link.end
            val moved = when {
                b <= p -> link // before the change (typing right after a link stays outside it)
                a >= oldEnd -> link.copy(start = a + delta, end = b + delta) // after it
                a < p && b > oldEnd -> link.copy(end = b + delta) // change inside the link
                a < p -> link.copy(end = p) // only the link's start survives
                else -> link.copy(start = p + edit.inserted, end = b + delta) // only its end survives
            }
            moved.takeIf { it.end > it.start }
        }
    }

    /** Drops links overlapping [start, end). */
    fun without(links: List<TextLink>, start: Int, end: Int): List<TextLink> =
        links.filter { it.end <= start || it.start >= end }

    /**
     * Links address-like words that [edit] just finished: a word followed by a typed space or line
     * break, or every address in pasted text (Google Docs behaves the same way).
     */
    fun autoLink(text: String, links: List<TextLink>, edit: TextEdit): List<TextLink> {
        if (edit.inserted == 0) return links
        val pasted = edit.inserted > 1
        val insertedEnd = edit.insertedEnd.coerceAtMost(text.length)
        if (!pasted && (insertedEnd == 0 || !text[insertedEnd - 1].isWhitespace())) return links
        var from = edit.start
        while (from > 0 && !text[from - 1].isWhitespace()) from--
        return linkWordsIn(text, links, from, insertedEnd, includeTrailing = pasted)
    }

    /** Links the word right before [cursor] (used when a field loses focus or Enter moves on). */
    fun autoLinkBefore(text: String, links: List<TextLink>, cursor: Int): List<TextLink> {
        val end = cursor.coerceIn(0, text.length)
        if (end < text.length && !text[end].isWhitespace()) return links
        var from = end
        while (from > 0 && !text[from - 1].isWhitespace()) from--
        return linkWordsIn(text, links, from, end, includeTrailing = true)
    }

    /** Address-like words in [from, to) (shared with the rich-text editor). */
    fun findAddresses(text: String, from: Int, to: Int, includeTrailing: Boolean): List<TextLink> {
        val found = mutableListOf<TextLink>()
        var i = from.coerceIn(0, text.length)
        val limit = to.coerceIn(0, text.length)
        while (i < limit) {
            if (text[i].isWhitespace()) {
                i++
                continue
            }
            var end = i
            while (end < text.length && !text[end].isWhitespace()) end++
            val finished = end < text.length || includeTrailing
            if (finished && (end <= limit || includeTrailing)) trimmedAddress(text, i, end)?.let(found::add)
            i = end
        }
        return found
    }

    private fun linkWordsIn(text: String, links: List<TextLink>, from: Int, to: Int, includeTrailing: Boolean): List<TextLink> {
        val found = findAddresses(text, from, to, includeTrailing)
            .filter { candidate -> links.none { it.start < candidate.end && candidate.start < it.end } }
        return if (found.isEmpty()) links else (links + found).sortedBy { it.start }
    }

    private const val LEADING_PUNCTUATION = "([{<\"'“‘"
    private const val TRAILING_PUNCTUATION = ".,;:!?'\"”’>]}"

    private fun trimmedAddress(text: String, start: Int, end: Int): TextLink? {
        var s = start
        var e = end
        while (s < e && text[s] in LEADING_PUNCTUATION) s++
        while (e > s) {
            val last = text[e - 1]
            if (last in TRAILING_PUNCTUATION) {
                e--
            } else if (last == ')' && text.substring(s, e).count { it == '(' } < text.substring(s, e).count { it == ')' }) {
                e--
            } else {
                break
            }
        }
        if (e - s < 4) return null
        val url = urlFor(text.substring(s, e)) ?: return null
        return TextLink(s, e, url)
    }
}
