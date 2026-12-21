package com.example.orbitpad.domain.content

import java.util.Locale

/**
 * Normalizes note tags to lowercase, comma-safe slugs so they're easy to search and persist.
 * Tags are stored as a comma-separated value in Room; the allowed character set excludes commas.
 */
object NoteTags {
    const val MAX_TAGS = 12
    const val MAX_LENGTH = 24

    fun normalize(raw: String): String = raw
        .trim()
        .removePrefix("#")
        .lowercase(Locale.ROOT)
        .filter { it.isLetterOrDigit() || it == '_' || it == '-' }
        .take(MAX_LENGTH)

    fun normalizeAll(tags: Iterable<String>): List<String> = tags
        .asSequence()
        .map(::normalize)
        .filter(String::isNotBlank)
        .distinct()
        .take(MAX_TAGS)
        .toList()

    fun parseInput(input: String): List<String> =
        normalizeAll(input.split(Regex("[,\\s]+")))

    fun encode(tags: Iterable<String>): String =
        normalizeAll(tags).joinToString(",")

    fun decode(encoded: String): List<String> =
        normalizeAll(encoded.split(','))
}
