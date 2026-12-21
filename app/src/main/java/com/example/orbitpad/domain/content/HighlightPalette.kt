package com.example.orbitpad.domain.content

/**
 * Highlighter inks for body text and titles.
 *
 * Saturated hues at a fixed translucency, like a real highlighter: over dark themes they mix
 * into a deep tint that keeps star-white text readable, and over light themes they become a
 * clear, bright wash behind dark text. The older pastel highlights (light pastels at 55%) mixed
 * into a pale grey on dark themes that swallowed white text; [upgradeArgb] and [upgradeHtml]
 * convert those on load, so existing notes pick up the new inks without a migration.
 */
object HighlightPalette {
    /** 0.48 alpha. 122/255 round-trips exactly through the rich editor's `rgba(.., 0.48)` HTML. */
    const val ALPHA_FLOAT = 0.48f
    private const val ALPHA = 0x7A

    /** Alpha of the old pastel highlights (0.55), as written by both the HTML and title paths. */
    private const val LEGACY_ALPHA = 0x8C

    /** [legacyRgb] is the old pastel this ink replaces, if any. */
    data class Ink(val label: String, val rgb: Int, internal val legacyRgb: Int? = null) {
        val argb: Int get() = (ALPHA shl 24) or rgb
    }

    /** Ordered around the colour wheel, with yellow (the classic highlighter) first. */
    val inks: List<Ink> = listOf(
        Ink("Solar yellow", 0xFFC72C, legacyRgb = 0xF6D2BC),
        Ink("Comet orange", 0xFF8A2E),
        Ink("Mars red", 0xFF4B4B),
        Ink("Stardust rose", 0xFF5A93, legacyRgb = 0xF0C6D3),
        Ink("Nebula violet", 0x9B7BFF, legacyRgb = 0xCFC3F2),
        Ink("Cosmic sky", 0x3AA8FF, legacyRgb = 0xBED8F2),
        Ink("Aurora aqua", 0x1FD3E0),
        Ink("Lunar mint", 0x22D39B, legacyRgb = 0xC2E8D8),
        Ink("Meteor lime", 0x9EE03A),
    )

    private val byLegacyRgb = inks.filter { it.legacyRgb != null }.associateBy { it.legacyRgb!! }

    /** Maps an old pastel highlight to its new ink; any other colour is returned unchanged. */
    fun upgradeArgb(argb: Int): Int {
        if ((argb ushr 24) != LEGACY_ALPHA) return argb
        return byLegacyRgb[argb and 0xFFFFFF]?.argb ?: argb
    }

    fun upgradeArgb(argb: Long): Long = upgradeArgb(argb.toInt()).toLong()

    private val legacyCss = Regex("""rgba\(\s*(\d{1,3}),\s*(\d{1,3}),\s*(\d{1,3}),\s*0?\.55\s*\)""")

    /** Rewrites old pastel `rgba(r, g, b, 0.55)` highlight colours in stored rich-text HTML. */
    fun upgradeHtml(html: String): String {
        if (!html.contains("0.55")) return html
        return legacyCss.replace(html) { match ->
            val (r, g, b) = match.destructured
            val rgb = (r.toInt() shl 16) or (g.toInt() shl 8) or b.toInt()
            val ink = byLegacyRgb[rgb] ?: return@replace match.value
            "rgba(${ink.rgb shr 16 and 0xFF}, ${ink.rgb shr 8 and 0xFF}, ${ink.rgb and 0xFF}, $ALPHA_FLOAT)"
        }
    }
}
