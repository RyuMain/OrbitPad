package com.example.orbitpad.domain.content

/**
 * Turns pasted password lists into Airlock entries, and entries back into readable text.
 *
 * Understands, without the user choosing a format:
 *  - CSV exports (Chrome, Firefox, Bitwarden, 1Password, LastPass, Apple Passwords, …) detected by their header row.
 *  - Keyed records: "Username: …", "Password: …", "Notes: …" in any order, with or without a title line.
 *  - Positional records separated by blank lines: title / username / password / notes, one per line.
 *  - One account per line: "PayPal | me@example.com | hunter2" (tab, |, ;, comma, " - ", ": " or spaced columns).
 *
 * Nothing is dropped: anything that can't be placed lands in that entry's notes.
 */
object AirlockImport {

    private enum class Field { LABEL, USERNAME, SECRET, NOTES, URL }

    /** [primary] keys start a new entry when that field is already filled; secondary ones spill into notes. */
    private data class KeyInfo(val field: Field, val primary: Boolean)

    private val KEYS: Map<String, KeyInfo> = buildMap {
        fun put(field: Field, primary: Boolean, vararg names: String) = names.forEach { put(it, KeyInfo(field, primary)) }
        put(Field.LABEL, true, "name", "title", "site", "service", "label", "entry")
        put(Field.LABEL, false, "account", "app", "account name")
        put(Field.USERNAME, true, "username", "user", "user name", "user id", "userid", "login", "login name", "login username")
        put(Field.USERNAME, false, "email", "e mail", "email address", "mail")
        put(Field.SECRET, true, "password", "pass", "pw", "pwd", "passwd", "passphrase", "login password")
        put(Field.SECRET, false, "pin", "passcode", "secret", "code", "key")
        put(Field.NOTES, false, "notes", "note", "comment", "comments", "memo", "extra", "hint")
        put(Field.URL, false, "url", "website", "web", "link", "uri", "login uri")
    }

    private val KEY_LINE = Regex("""^\s*(\p{L}[\p{L}\p{N} _./()-]{0,30}?)\s*[:=]\s*(.*)$""")

    private data class KeyLine(val rawKey: String, val value: String, val info: KeyInfo?)

    private fun normalizeKey(key: String): String =
        key.trim().lowercase().replace('_', ' ').replace('-', ' ').replace(Regex("\\s+"), " ")

    /** "Key: value" lines (null for anything else, including URLs like "https://…"). */
    private fun keyLine(line: String): KeyLine? {
        val m = KEY_LINE.matchEntire(line) ?: return null
        val value = m.groupValues[2]
        if (value.startsWith("//")) return null
        val key = m.groupValues[1].trim()
        return KeyLine(key, value.trim(), KEYS[normalizeKey(key)])
    }

    // ── Parsing ──────────────────────────────────────────────────────────────

    /** U+FEFF, which spreadsheet apps put at the start of CSV exports. */
    private const val BYTE_ORDER_MARK = 0xFEFF.toChar()

    fun parse(raw: String): List<AirlockEntry> {
        val text = raw.trimStart(BYTE_ORDER_MARK).replace("\r\n", "\n").replace('\r', '\n')
        if (text.isBlank()) return emptyList()
        parseCsv(text)?.let { return it }
        return groupAccounts(splitBlocks(text).flatMap(::parseBlock).filterNot { it.isBlank() })
    }

    /** Separates a box's name from a sub-account's in text: "Google › Work". */
    private const val ACCOUNT_MARK = " ›"
    private const val UNTITLED = "Untitled"

    private fun nameInText(entry: AirlockEntry) = entry.label.trim().ifBlank { UNTITLED }

    /** Moves records titled "Google › Work" into the Google box as sub-accounts, creating it if needed. */
    private fun groupAccounts(parsed: List<AirlockEntry>): List<AirlockEntry> {
        val out = mutableListOf<AirlockEntry>()
        for (e in parsed) {
            val label = e.label.trim()
            // The box just above wins, so boxes sharing a name keep their own accounts.
            val previous = out.lastOrNull()?.let(::nameInText)
            val parent = when {
                previous != null && (label.startsWith("$previous$ACCOUNT_MARK ") || label == previous + ACCOUNT_MARK) -> previous
                "$ACCOUNT_MARK " in label -> label.substringBefore("$ACCOUNT_MARK ").trim()
                label.endsWith(ACCOUNT_MARK) -> label.removeSuffix(ACCOUNT_MARK).trim()
                else -> ""
            }
            if (parent.isEmpty()) {
                out += e
                continue
            }
            val account = AirlockAccount(
                label = label.removePrefix(parent).trim().removePrefix(ACCOUNT_MARK.trim()).trim(),
                username = e.username,
                secret = e.secret,
                notes = e.notes,
            )
            val index = out.indexOfLast { nameInText(it) == parent }
            if (index >= 0) {
                out[index] = out[index].copy(accounts = out[index].accounts + account)
            } else {
                out += AirlockEntry(label = if (parent == UNTITLED) "" else parent, accounts = listOf(account))
            }
        }
        return out
    }

    private fun splitBlocks(text: String): List<List<String>> {
        val blocks = mutableListOf<List<String>>()
        var current = mutableListOf<String>()
        for (line in text.split('\n')) {
            if (line.isBlank()) {
                if (current.isNotEmpty()) blocks += current
                current = mutableListOf()
            } else {
                current += line
            }
        }
        if (current.isNotEmpty()) blocks += current
        return blocks
    }

    private data class SectionResult(
        val label: String = "",
        val subtitle: String = "",
        val username: String = "",
        val secret: String = "",
        val notes: String = "",
    )

    private fun parseSection(lines: List<String>): SectionResult {
        if (lines.isEmpty()) return SectionResult()
        val trimmed = lines.map { it.trim() }.filter { it.isNotEmpty() }
        if (trimmed.isEmpty()) return SectionResult()

        val firstKeyIdx = trimmed.indexOfFirst { keyLine(it)?.info != null }
        val nonKeyedPrefix = if (firstKeyIdx >= 0) trimmed.take(firstKeyIdx) else trimmed
        val keyedLines = if (firstKeyIdx >= 0) trimmed.drop(firstKeyIdx) else emptyList()

        var label = ""
        var subtitle = ""
        if (nonKeyedPrefix.size >= 2) {
            label = nonKeyedPrefix[0]
            subtitle = nonKeyedPrefix[1]
        } else if (nonKeyedPrefix.size == 1) {
            label = nonKeyedPrefix[0]
        }

        var username = ""
        var secret = ""
        val notes = mutableListOf<String>()

        if (keyedLines.isNotEmpty()) {
            parseKeyedBlock(keyedLines).firstOrNull()?.let { entry ->
                username = entry.username
                secret = entry.secret
                if (entry.notes.isNotBlank()) notes += entry.notes
                if (entry.label.isNotBlank() && label.isBlank()) label = entry.label
            }
        } else if (nonKeyedPrefix.size > 2) {
            val posLines = nonKeyedPrefix.drop(if (subtitle.isNotEmpty()) 2 else 1)
            val pos = positional(posLines)
            if (label.isBlank()) label = pos.label
            username = pos.username
            secret = pos.secret
            if (pos.notes.isNotBlank()) notes += pos.notes
        } else if (nonKeyedPrefix.size == 2 && firstKeyIdx < 0) {
            val pos = positional(nonKeyedPrefix)
            label = pos.label
            username = pos.username
            secret = pos.secret
        }

        return SectionResult(
            label = label,
            subtitle = subtitle,
            username = username,
            secret = secret,
            notes = notes.joinToString("\n").trim(),
        )
    }

    private fun parseBlock(lines: List<String>): List<AirlockEntry> {
        val hasPipeSeparators = lines.any { it.trim() == "|" }
        if (hasPipeSeparators) {
            val subBlocks = mutableListOf<List<String>>()
            var current = mutableListOf<String>()
            for (line in lines) {
                if (line.trim() == "|") {
                    if (current.isNotEmpty()) subBlocks += current
                    current = mutableListOf()
                } else {
                    current += line
                }
            }
            if (current.isNotEmpty()) subBlocks += current
            if (subBlocks.isEmpty()) return emptyList()

            val mainSec = parseSection(subBlocks[0])
            val siteTitle = mainSec.label.ifBlank { UNTITLED }

            val subAccounts = subBlocks.drop(1).map { sub ->
                val sec = parseSection(sub)
                AirlockAccount(
                    label = sec.label.ifBlank { sec.subtitle },
                    username = sec.username,
                    secret = sec.secret,
                    notes = sec.notes,
                )
            }.filterNot { it.isBlank() }

            return listOf(
                AirlockEntry(
                    label = siteTitle,
                    username = mainSec.username,
                    secret = mainSec.secret,
                    notes = mainSec.notes,
                    accounts = subAccounts,
                )
            )
        }

        if (lines.any { keyLine(it)?.info != null }) return parseKeyedBlock(lines)
        if (lines.size == 1) return listOf(fromFields(splitFields(lines[0])))
        val delimited = lines.count { splitFields(it).size >= 2 }
        if (delimited * 2 >= lines.size || lines.size > 4) return lines.map { fromFields(splitFields(it)) }
        return listOf(positional(lines.map { it.trim() }))
    }

    private class Draft {
        var label = ""
        var labelFromUrl = false
        var username = ""
        var secret = ""
        val notes = mutableListOf<String>()
        var lastField: Field? = null
        /** A key with an empty value ("Password:") whose value is on the next line. */
        var pending: Field? = null

        fun hasAny() = label.isNotBlank() || username.isNotBlank() || secret.isNotBlank() || notes.isNotEmpty()
        fun hasCredentials() = username.isNotBlank() || secret.isNotBlank()
        fun isFilled(field: Field) = when (field) {
            Field.LABEL -> label.isNotBlank() && !labelFromUrl
            Field.USERNAME -> username.isNotBlank()
            Field.SECRET -> secret.isNotBlank()
            Field.NOTES, Field.URL -> false
        }

        fun build() = AirlockEntry(
            label = label.trim(),
            username = username.trim(),
            secret = secret.trim(),
            notes = notes.joinToString("\n").trim(),
        )
    }

    private fun parseKeyedBlock(lines: List<String>): List<AirlockEntry> {
        val out = mutableListOf<AirlockEntry>()
        var d = Draft()
        fun flush() {
            if (d.hasAny()) out += d.build()
            d = Draft()
        }

        lines.forEachIndexed { index, line ->
            val text = line.trim()
            // Indented lines after "Notes:" continue the note, whatever they look like.
            if (d.lastField == Field.NOTES && line.first().isWhitespace()) {
                d.notes += text
                return@forEachIndexed
            }
            d.pending?.let { field ->
                d.pending = null
                if (keyLine(line)?.info == null) {
                    assign(d, field, text)
                    d.lastField = field
                    return@forEachIndexed
                }
            }

            val kv = keyLine(line)
            when {
                kv?.info != null -> {
                    val (field, primary) = kv.info
                    if (primary && d.isFilled(field)) flush()
                    if (kv.value.isEmpty() && field != Field.NOTES) {
                        d.pending = field
                    } else if (field == Field.URL) {
                        d.notes += "URL: ${kv.value}"
                        if (d.label.isBlank()) {
                            d.label = hostOf(kv.value)
                            d.labelFromUrl = true
                        }
                    } else if (d.isFilled(field) || (field == Field.LABEL && d.label.isNotBlank() && !d.labelFromUrl)) {
                        d.notes += "${kv.rawKey}: ${kv.value}"
                    } else {
                        assign(d, field, kv.value)
                    }
                    d.lastField = field
                }
                kv != null -> {
                    // A key we don't know ("Security question: …") is kept as-is in the notes.
                    d.notes += text
                    d.lastField = null
                }
                d.lastField == Field.NOTES && !startsNewEntry(d, lines.getOrNull(index + 1)) -> d.notes += text
                !d.hasAny() || (d.labelFromUrl && !d.hasCredentials()) -> {
                    d.label = text
                    d.labelFromUrl = false
                    d.lastField = Field.LABEL
                }
                d.hasCredentials() || d.lastField == Field.NOTES -> {
                    flush()
                    d.label = text
                    d.lastField = Field.LABEL
                }
                d.label.isBlank() -> {
                    d.label = text
                    d.lastField = Field.LABEL
                }
                else -> {
                    d.username = text
                    d.lastField = Field.USERNAME
                }
            }
        }
        flush()
        return out
    }

    /** After a note, a plain line is a new title if the next line repeats a field the entry already has. */
    private fun startsNewEntry(d: Draft, next: String?): Boolean {
        val info = next?.let(::keyLine)?.info ?: return false
        return info.primary && d.isFilled(info.field)
    }

    private fun assign(d: Draft, field: Field, value: String) {
        when (field) {
            Field.LABEL -> {
                d.label = value
                d.labelFromUrl = false
            }
            Field.USERNAME -> d.username = value
            Field.SECRET -> d.secret = value
            Field.NOTES -> if (value.isNotBlank()) d.notes += value
            Field.URL -> {
                d.notes += "URL: $value"
                if (d.label.isBlank()) {
                    d.label = hostOf(value)
                    d.labelFromUrl = true
                }
            }
        }
    }

    private val SEPARATORS = listOf("\t", "|", ";", ",", " — ", " – ", " - ", ": ")

    /** Splits one line into columns using the first separator it contains. */
    internal fun splitFields(line: String): List<String> {
        val t = line.trim()
        if (t.isEmpty()) return emptyList()
        // Several separators can appear (a password may contain ";" or ","): prefer the one that gives
        // exactly name / user / password, then more columns, then two.
        val candidates = SEPARATORS
            .filter { t.contains(it) }
            .map { sep -> t.split(sep).map { it.trim() } }
            .filter { parts -> parts.count { it.isNotEmpty() } >= 2 }
        val best = candidates.firstOrNull { it.size == 3 }
            ?: candidates.firstOrNull { it.size > 3 }
            ?: candidates.firstOrNull()
        if (best != null) return best
        val spaced = t.split(Regex("\\s{2,}"))
        if (spaced.size >= 2) return spaced
        // "PayPal me@example.com hunter2": exactly three words reads as title, username, password.
        val words = t.split(' ').filter { it.isNotEmpty() }
        if (words.size == 3) return words
        return listOf(t)
    }

    private fun fromFields(fields: List<String>): AirlockEntry {
        val f = fields.map { it.trim() }
        var label = ""
        var username = ""
        var secret = ""
        val notes = mutableListOf<String>()
        when (f.size) {
            0 -> Unit
            1 -> label = f[0]
            2 -> when {
                '@' in f[0] -> { username = f[0]; secret = f[1] }
                '@' in f[1] -> { label = f[0]; username = f[1] }
                else -> { label = f[0]; secret = f[1] }
            }
            else -> {
                label = f[0]; username = f[1]; secret = f[2]
                f.drop(3).filter { it.isNotEmpty() }.takeIf { it.isNotEmpty() }?.let { notes += it.joinToString(" · ") }
            }
        }
        if ("://" in label) {
            notes.add(0, "URL: $label")
            label = hostOf(label)
        }
        return AirlockEntry(label = label, username = username, secret = secret, notes = notes.joinToString("\n"))
    }

    /** 2–4 lines with no keys: title, then username (or password), password, notes. */
    private fun positional(lines: List<String>): AirlockEntry = when (lines.size) {
        2 -> if ('@' in lines[1]) AirlockEntry(label = lines[0], username = lines[1])
        else AirlockEntry(label = lines[0], secret = lines[1])
        3 -> AirlockEntry(label = lines[0], username = lines[1], secret = lines[2])
        else -> AirlockEntry(label = lines[0], username = lines[1], secret = lines[2], notes = lines.drop(3).joinToString("\n"))
    }

    internal fun hostOf(url: String): String {
        val noScheme = url.trim().substringAfter("://")
        val host = noScheme.substringBefore('/').substringBefore('?').substringBefore('#').substringAfter('@')
        return host.removePrefix("www.").ifBlank { url.trim() }
    }

    // ── CSV exports ──────────────────────────────────────────────────────────

    private val CSV_LABEL = setOf("name", "title", "account", "service")
    private val CSV_URL = setOf("url", "login uri", "website", "uri", "web site")
    private val CSV_USER = setOf("username", "login username", "login", "user", "email", "user name")
    private val CSV_SECRET = setOf("password", "login password", "pass")
    private val CSV_NOTES = setOf("notes", "note", "extra", "comments")
    private val CSV_OTP = setOf("totp", "otpauth", "login totp", "otp")
    private val CSV_IGNORED = setOf(
        "guid", "timecreated", "timelastused", "timepasswordchanged", "httprealm", "formactionorigin",
        "favorite", "fav", "reprompt", "type", "archived",
    )

    private fun parseCsv(text: String): List<AirlockEntry>? {
        val firstLine = text.lineSequence().firstOrNull { it.isNotBlank() } ?: return null
        val delimiter = listOf(',', '\t', ';').maxBy { c -> firstLine.count { it == c } }
        if (firstLine.none { it == delimiter }) return null
        val header = splitCsvRows(firstLine, delimiter).firstOrNull()?.map(::normalizeKey) ?: return null
        val known = header.count { it in CSV_LABEL || it in CSV_URL || it in CSV_USER || it in CSV_SECRET || it in CSV_NOTES }
        if (header.none { it in CSV_SECRET } || known < 2) return null

        val rows = splitCsvRows(text, delimiter).drop(1)
        val rawHeader = splitCsvRows(firstLine, delimiter).first().map { it.trim() }
        fun col(names: Set<String>) = header.indexOfFirst { it in names }
        val labelCol = col(CSV_LABEL)
        val urlCol = col(CSV_URL)
        val userCol = col(CSV_USER)
        val secretCol = col(CSV_SECRET)
        val notesCol = col(CSV_NOTES)
        val used = setOf(labelCol, urlCol, userCol, secretCol, notesCol)

        return rows.mapNotNull { row ->
            fun cell(i: Int) = if (i in row.indices) row[i].trim() else ""
            val url = cell(urlCol)
            val notes = buildList {
                if (url.isNotEmpty()) add("URL: $url")
                cell(notesCol).takeIf { it.isNotEmpty() }?.let(::add)
                header.forEachIndexed { i, h ->
                    if (i in used || h in CSV_IGNORED || h.startsWith("time")) return@forEachIndexed
                    val v = cell(i)
                    if (v.isEmpty()) return@forEachIndexed
                    add(if (h in CSV_OTP) "TOTP: $v" else "${rawHeader.getOrElse(i) { h }}: $v")
                }
            }
            AirlockEntry(
                label = cell(labelCol).ifEmpty { if (url.isNotEmpty()) hostOf(url) else "" },
                username = cell(userCol),
                secret = cell(secretCol),
                notes = notes.joinToString("\n"),
            ).takeUnless { it.isBlank() }
        }
    }

    /** RFC 4180-style reader: quoted fields may contain the delimiter, doubled quotes and newlines. */
    private fun splitCsvRows(text: String, delimiter: Char): List<List<String>> {
        val rows = mutableListOf<List<String>>()
        var row = mutableListOf<String>()
        val field = StringBuilder()
        var quoted = false
        var i = 0
        fun endRow() {
            row += field.toString()
            field.clear()
            if (row.any { it.isNotBlank() }) rows += row
            row = mutableListOf()
        }
        while (i < text.length) {
            val ch = text[i]
            if (quoted) {
                if (ch == '"') {
                    if (i + 1 < text.length && text[i + 1] == '"') {
                        field.append('"')
                        i++
                    } else {
                        quoted = false
                    }
                } else {
                    field.append(ch)
                }
            } else when (ch) {
                '"' -> quoted = true
                delimiter -> {
                    row += field.toString()
                    field.clear()
                }
                '\n' -> endRow()
                else -> field.append(ch)
            }
            i++
        }
        endRow()
        return rows
    }

    // ── Formatting & masking ─────────────────────────────────────────────────

    /** Readable text that [parse] turns back into the same entries. */
    fun format(entries: List<AirlockEntry>): String =
        entries.filterNot { it.isBlank() }.flatMap { e ->
            buildList {
                if (!e.copy(accounts = emptyList()).isBlank()) {
                    add(formatRecord(e.label, e.username, e.secret, e.notes, keyedTitle = e.accounts.isNotEmpty()))
                }
                e.accounts.filterNot { it.isBlank() }.forEach { a ->
                    val title = "${nameInText(e)}$ACCOUNT_MARK ${a.label.trim()}"
                    add(formatRecord(title, a.username, a.secret, a.notes, keyedTitle = true))
                }
            }
        }.joinToString("\n\n")

    /** [keyedTitle] writes a lone title as "Name: …" so its words can't be read back as columns. */
    private fun formatRecord(
        label: String,
        username: String,
        secret: String,
        notes: String,
        keyedTitle: Boolean,
    ): String = buildList {
        val titleOnly = username.isBlank() && secret.isBlank() && notes.isBlank()
        if (label.isNotBlank()) {
            add(if (keyLine(label) != null || (keyedTitle && titleOnly)) "Name: ${label.trim()}" else label.trim())
        }
        if (username.isNotBlank()) add("Username: ${username.trim()}")
        if (secret.isNotBlank()) add("Password: ${secret.trim()}")
        val noteLines = notes.trim().lines().filter { it.isNotBlank() }
        if (noteLines.isNotEmpty()) {
            add("Notes: ${noteLines.first().trim()}")
            noteLines.drop(1).forEach { add("  ${it.trim()}") }
        }
    }.joinToString("\n")

    /** Character ranges holding password values ("Password: …", "PIN: …") so text mode can mask them. */
    fun secretValueRanges(text: String): List<IntRange> {
        val ranges = mutableListOf<IntRange>()
        var lineStart = 0
        while (lineStart <= text.length) {
            val end = text.indexOf('\n', lineStart).let { if (it == -1) text.length else it }
            val line = text.substring(lineStart, end)
            val kv = keyLine(line)
            if (kv?.info?.field == Field.SECRET && kv.value.isNotEmpty()) {
                val valueStart = line.lastIndexOf(kv.value)
                if (valueStart >= 0) ranges += (lineStart + valueStart) until (lineStart + valueStart + kv.value.length)
            }
            lineStart = end + 1
        }
        return ranges
    }
}
