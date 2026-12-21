package com.example.orbitpad.domain.content

import kotlinx.serialization.Serializable

@Serializable
enum class CodeLanguage(
    val displayName: String,
    val shortLabel: String,
    val extension: String,
    val subtitle: String,
    val fenceName: String,
    val indentUnit: String,
    val accentHex: Long,
    val commentPrefix: String?,
    val commentSuffix: String = "",
    val quickTokens: List<String>,
) {
    HTML(
        displayName = "HTML",
        shortLabel = "HTML",
        extension = "html",
        subtitle = "Markup, tags & attributes",
        fenceName = "html",
        indentUnit = "  ",
        accentHex = 0xFFE07A3F,
        commentPrefix = "<!-- ",
        commentSuffix = " -->",
        quickTokens = listOf("<", ">", "/>", "=", "\"\"", "/"),
    ),
    CSS(
        displayName = "CSS",
        shortLabel = "CSS",
        extension = "css",
        subtitle = "Selectors, flex, grid & tokens",
        fenceName = "css",
        indentUnit = "  ",
        accentHex = 0xFF38BDF8,
        commentPrefix = "/* ",
        commentSuffix = " */",
        quickTokens = listOf("{}", ":", ";", "#", "--", "()"),
    ),
    JAVASCRIPT(
        displayName = "JavaScript",
        shortLabel = "JS",
        extension = "js",
        subtitle = "ES6+, functions & DOM",
        fenceName = "javascript",
        indentUnit = "  ",
        accentHex = 0xFFD9A93B,
        commentPrefix = "//",
        quickTokens = listOf("{}", "()", "[]", "=>", ";", "."),
    ),
    TYPESCRIPT(
        displayName = "TypeScript",
        shortLabel = "TS",
        extension = "ts",
        subtitle = "Typed JS, interfaces & generics",
        fenceName = "typescript",
        indentUnit = "  ",
        accentHex = 0xFF3E7BFA,
        commentPrefix = "//",
        quickTokens = listOf("{}", "()", ":", "=>", "<>", ";"),
    ),
    PYTHON(
        displayName = "Python",
        shortLabel = "PY",
        extension = "py",
        subtitle = "Indented scripts & functions",
        fenceName = "python",
        indentUnit = "    ",
        accentHex = 0xFF4A90E2,
        commentPrefix = "#",
        quickTokens = listOf(":", "()", "[]", "#", "_", "\"\""),
    ),
    KOTLIN(
        displayName = "Kotlin",
        shortLabel = "KT",
        extension = "kt",
        subtitle = "Data classes, coroutines & DSL",
        fenceName = "kotlin",
        indentUnit = "    ",
        accentHex = 0xFF9C7CF4,
        commentPrefix = "//",
        quickTokens = listOf("{}", "()", "->", "?:", "::", "\"\""),
    ),
    JSON(
        displayName = "JSON",
        shortLabel = "JSON",
        extension = "json",
        subtitle = "Structured payloads & config",
        fenceName = "json",
        indentUnit = "  ",
        accentHex = 0xFF2FB38A,
        commentPrefix = null,
        quickTokens = listOf("{}", "[]", "\"\"", ":", ",", "true"),
    ),
    SQL(
        displayName = "SQL",
        shortLabel = "SQL",
        extension = "sql",
        subtitle = "Queries, joins & schemas",
        fenceName = "sql",
        indentUnit = "  ",
        accentHex = 0xFFE0567A,
        commentPrefix = "--",
        quickTokens = listOf("()", "''", "*", "=", ",", ";"),
    ),
    ;

    fun resolvedIndentUnit(tabSizeOverride: Int?): String = when (tabSizeOverride) {
        2 -> "  "
        4 -> "    "
        else -> indentUnit
    }

    fun resolvedTabSize(tabSizeOverride: Int?): Int =
        tabSizeOverride?.takeIf { it == 2 || it == 4 } ?: indentUnit.length
}

/** Code Snippet note: chosen language, editor options, and raw source code stored in the encrypted database. */
@Serializable
data class CodeDoc(
    val version: Int = 1,
    val language: CodeLanguage? = null,
    val code: String = "",
    val wordWrap: Boolean = false,
    val showLineNumbers: Boolean = true,
    val fontSizeSp: Int = 14,
    val tabSize: Int? = null,
    val autoClosePairs: Boolean = true,
)

object CodeCodec {
    fun decode(raw: String): CodeDoc =
        if (raw.isBlank()) CodeDoc()
        else runCatching { NoteContentCodec.json.decodeFromString<CodeDoc>(raw) }.getOrElse { CodeDoc() }

    fun encode(doc: CodeDoc): String = NoteContentCodec.json.encodeToString(doc)
}

object CodeIndent {
    private val htmlVoidTags = setOf(
        "area", "base", "br", "col", "embed", "hr", "img", "input",
        "link", "meta", "param", "source", "track", "wbr",
    )
    private val openTagRegex = Regex("<([A-Za-z][A-Za-z0-9-]*)\\b[^>]*>$")
    private val pythonBlockEnder = Regex("""^(return|pass|break|continue|raise)\b.*""")

    /**
     * Returns the indentation string to insert right after a newly typed `\n` at [newCursor - 1],
     * or `null` if no indentation should be added.
     */
    fun newlineIndent(
        oldText: String,
        oldSelectionStart: Int,
        newText: String,
        newCursor: Int,
        language: CodeLanguage,
        indentUnit: String = language.indentUnit,
    ): String? {
        if (newText.length != oldText.length + 1) return null
        if (newCursor <= 0 || newCursor > newText.length) return null
        if (newText[newCursor - 1] != '\n') return null
        if (oldSelectionStart != newCursor - 1) return null

        val prevLineStart = if (newCursor == 1) 0 else oldText.lastIndexOf('\n', startIndex = newCursor - 2) + 1
        val prevLine = oldText.substring(prevLineStart, newCursor - 1)
        val baseIndent = prevLine.takeWhile { it == ' ' || it == '\t' }
        val trimmed = prevLine.trimEnd()

        val increase = when (language) {
            CodeLanguage.PYTHON -> trimmed.endsWith(":")
            CodeLanguage.JAVASCRIPT, CodeLanguage.TYPESCRIPT, CodeLanguage.KOTLIN, CodeLanguage.CSS ->
                trimmed.endsWith("{") || trimmed.endsWith("(") || trimmed.endsWith("[")
            CodeLanguage.JSON -> trimmed.endsWith("{") || trimmed.endsWith("[")
            CodeLanguage.SQL -> trimmed.endsWith("(")
            CodeLanguage.HTML -> opensHtmlBlock(trimmed)
        }

        // Python: a line that ends its block (`return`, `pass`, `break`, `continue`, `raise`)
        // sends the next line back out one level.
        val decrease = !increase && language == CodeLanguage.PYTHON &&
            pythonBlockEnder.matches(trimmed.trimStart()) && baseIndent.isNotEmpty()

        val totalIndent = when {
            increase -> baseIndent + indentUnit
            decrease -> when {
                baseIndent.endsWith(indentUnit) -> baseIndent.dropLast(indentUnit.length)
                baseIndent.endsWith("\t") -> baseIndent.dropLast(1)
                else -> baseIndent.dropLast(minOf(indentUnit.length, baseIndent.length))
            }
            else -> baseIndent
        }
        // An explicit empty string (not null) when dedenting to column 0, so the caller doesn't
        // fall back to copying the previous line's indent.
        return if (decrease) totalIndent else totalIndent.ifEmpty { null }
    }

    /**
     * When a single newline is typed at [newCursor - 1], preserves the previous line's leading
     * whitespace and adds [indentUnit] when the line opens a block.
     * Returns `null` if no extra indentation is needed.
     */
    fun autoIndentOnNewline(
        oldText: String,
        oldSelectionStart: Int,
        newText: String,
        newCursor: Int,
        language: CodeLanguage,
        indentUnit: String = language.indentUnit,
    ): Pair<String, Int>? {
        val totalIndent = newlineIndent(oldText, oldSelectionStart, newText, newCursor, language, indentUnit) ?: return null
        val updated = buildString(newText.length + totalIndent.length) {
            append(newText, 0, newCursor)
            append(totalIndent)
            append(newText, newCursor, newText.length)
        }
        return updated to (newCursor + totalIndent.length)
    }

    /** Inserts [indentUnit] at the cursor, or indents every selected line when spanning newlines. */
    fun insertTab(
        text: String,
        selStart: Int,
        selEnd: Int,
        indentUnit: String,
    ): Pair<String, Pair<Int, Int>> {
        val start = minOf(selStart, selEnd).coerceIn(0, text.length)
        val end = maxOf(selStart, selEnd).coerceIn(0, text.length)
        if (start == end || '\n' !in text.substring(start, end)) {
            val updated = text.substring(0, start) + indentUnit + text.substring(end)
            val cursor = start + indentUnit.length
            return updated to (cursor to cursor)
        }

        val firstLineStart = if (start == 0) 0 else text.lastIndexOf('\n', startIndex = start - 1) + 1
        val blockEnd = if (end > start && text[end - 1] == '\n') end - 1 else end
        val lines = text.substring(firstLineStart, blockEnd).split('\n')
        val indented = lines.joinToString("\n") { indentUnit + it }
        val updated = text.substring(0, firstLineStart) + indented + text.substring(blockEnd)
        val newStart = start + indentUnit.length
        val newEnd = end + indentUnit.length * lines.size
        return updated to (newStart to newEnd)
    }

    /** Removes one level of leading indentation from the active or selected lines. */
    fun outdentLines(
        text: String,
        selStart: Int,
        selEnd: Int,
        indentUnit: String,
    ): Pair<String, Pair<Int, Int>> {
        val start = minOf(selStart, selEnd).coerceIn(0, text.length)
        val end = maxOf(selStart, selEnd).coerceIn(0, text.length)
        val firstLineStart = if (start == 0) 0 else text.lastIndexOf('\n', startIndex = start - 1) + 1
        val effectiveEnd = if (end > start && text[end - 1] == '\n') end - 1 else end
        val lineEnd = text.indexOf('\n', startIndex = effectiveEnd).let { if (it == -1) text.length else it }

        val segment = text.substring(firstLineStart, lineEnd)
        val lines = segment.split('\n')
        var firstRemoved = 0
        var totalRemoved = 0

        val outdented = lines.mapIndexed { index, line ->
            val removed = when {
                line.startsWith(indentUnit) -> indentUnit.length
                line.startsWith("\t") -> 1
                else -> line.takeWhile { it == ' ' }.length.coerceAtMost(indentUnit.length)
            }
            if (index == 0) firstRemoved = removed
            totalRemoved += removed
            line.drop(removed)
        }.joinToString("\n")

        if (totalRemoved == 0) return text to (selStart to selEnd)
        val updated = text.substring(0, firstLineStart) + outdented + text.substring(lineEnd)
        val newStart = (start - firstRemoved).coerceAtLeast(firstLineStart)
        val newEnd = (end - totalRemoved).coerceAtLeast(newStart)
        return updated to (newStart to newEnd)
    }

    private fun opensHtmlBlock(trimmedLine: String): Boolean {
        if (!trimmedLine.endsWith(">") || trimmedLine.endsWith("/>")) return false
        val match = openTagRegex.find(trimmedLine) ?: return false
        val tagName = match.groupValues[1].lowercase()
        if (tagName in htmlVoidTags) return false
        // Don't indent if the same tag was already opened and closed on this line (e.g. <h1>Hi</h1>).
        val closeTag = "</$tagName>"
        return !trimmedLine.lowercase().contains(closeTag)
    }
}

object CodeLineActions {

    /** 1-based (line, column) for [cursor] within [text]. */
    fun cursorLineAndColumn(text: CharSequence, cursor: Int): Pair<Int, Int> {
        val safeCursor = cursor.coerceIn(0, text.length)
        var line = 1
        var lastLineBreak = -1
        for (i in 0 until safeCursor) {
            if (text[i] == '\n') {
                line++
                lastLineBreak = i
            }
        }
        val col = safeCursor - lastLineBreak
        return line to col
    }

    /**
     * Toggles line or block comments for the active line or selected lines.
     * Returns `null` if [language] does not support comments (e.g. JSON).
     */
    fun toggleComment(
        text: String,
        selStart: Int,
        selEnd: Int,
        language: CodeLanguage,
    ): Pair<String, Pair<Int, Int>>? {
        val prefix = language.commentPrefix ?: return null
        val suffix = language.commentSuffix
        val start = minOf(selStart, selEnd).coerceIn(0, text.length)
        val end = maxOf(selStart, selEnd).coerceIn(0, text.length)

        val firstLineStart = if (start == 0) 0 else text.lastIndexOf('\n', startIndex = start - 1) + 1
        val effectiveEnd = if (end > start && text[end - 1] == '\n') end - 1 else end
        val lineEnd = text.indexOf('\n', startIndex = effectiveEnd).let { if (it == -1) text.length else it }

        if (suffix.isNotEmpty()) {
            // Wrapped block comment (HTML <!-- ... --> or CSS /* ... */)
            val prefixTrimmed = prefix.trimEnd()
            val suffixTrimmed = suffix.trimStart()
            val targetStart = if (start == end) firstLineStart else start
            val targetEnd = if (start == end) lineEnd else end
            val segment = text.substring(targetStart, targetEnd)
            val indent = if (start == end) segment.takeWhile { it == ' ' || it == '\t' } else ""
            val body = segment.drop(indent.length)
            val trimmed = body.trim()
            val updatedBody = if (trimmed.startsWith(prefixTrimmed) && trimmed.endsWith(suffixTrimmed) && trimmed.length >= prefixTrimmed.length + suffixTrimmed.length) {
                trimmed.removePrefix(prefixTrimmed).removeSuffix(suffixTrimmed).trim()
            } else {
                "$prefix${body.trim()}$suffix"
            }
            val replacement = indent + updatedBody
            val updated = text.substring(0, targetStart) + replacement + text.substring(targetEnd)
            return if (start == end) {
                val cursor = targetStart + replacement.length
                updated to (cursor to cursor)
            } else {
                updated to (targetStart to targetStart + replacement.length)
            }
        }

        val segment = text.substring(firstLineStart, lineEnd)
        val lines = segment.split('\n')
        val nonBlankLines = lines.filter { it.isNotBlank() }
        if (nonBlankLines.isEmpty()) {
            val inserted = "$prefix "
            val updated = text.substring(0, firstLineStart) + inserted + text.substring(lineEnd)
            val cursor = firstLineStart + inserted.length
            return updated to (cursor to cursor)
        }

        val allCommented = nonBlankLines.all { line ->
            line.trimStart().startsWith(prefix)
        }

        var firstDelta = 0
        var totalDelta = 0
        val minIndent = nonBlankLines.minOf { line -> line.takeWhile { it == ' ' || it == '\t' }.length }

        val transformed = lines.mapIndexed { idx, line ->
            if (line.isBlank()) {
                line
            } else if (allCommented) {
                val indentLen = line.takeWhile { it == ' ' || it == '\t' }.length
                val afterIndent = line.substring(indentLen)
                val removeLen = if (afterIndent.startsWith("$prefix ")) prefix.length + 1 else prefix.length
                if (idx == 0) firstDelta = -removeLen
                totalDelta -= removeLen
                line.substring(0, indentLen) + afterIndent.drop(removeLen)
            } else {
                val insertAt = minIndent.coerceAtMost(line.length)
                val token = "$prefix "
                if (idx == 0) firstDelta = token.length
                totalDelta += token.length
                line.substring(0, insertAt) + token + line.substring(insertAt)
            }
        }.joinToString("\n")

        val updated = text.substring(0, firstLineStart) + transformed + text.substring(lineEnd)
        val newStart = (start + firstDelta).coerceIn(firstLineStart, updated.length)
        val newEnd = if (start == end) {
            newStart
        } else {
            (end + totalDelta).coerceIn(newStart, updated.length)
        }
        return updated to (newStart to newEnd)
    }

    /** Duplicates the current line below (when collapsed) or the selected lines/text. */
    fun duplicateLineOrSelection(
        text: String,
        selStart: Int,
        selEnd: Int,
    ): Pair<String, Pair<Int, Int>> {
        val start = minOf(selStart, selEnd).coerceIn(0, text.length)
        val end = maxOf(selStart, selEnd).coerceIn(0, text.length)

        val firstLineStart = if (start == 0) 0 else text.lastIndexOf('\n', startIndex = start - 1) + 1
        val effectiveEnd = if (end > start && text[end - 1] == '\n') end - 1 else end
        val lineEnd = text.indexOf('\n', startIndex = effectiveEnd).let { if (it == -1) text.length else it }

        val block = text.substring(firstLineStart, lineEnd)
        val insertion = "\n$block"
        val updated = text.substring(0, lineEnd) + insertion + text.substring(lineEnd)
        val shift = block.length + 1
        val newStart = (start + shift).coerceIn(0, updated.length)
        val newEnd = (end + shift).coerceIn(newStart, updated.length)
        return updated to (newStart to newEnd)
    }
}

data class CodeSnippet(
    val title: String,
    val description: String,
    val body: String,
)

object CodeSnippets {

    fun starterTemplate(language: CodeLanguage): String = when (language) {
        CodeLanguage.HTML -> """
            <!DOCTYPE html>
            <html lang="en">
              <head>
                <meta charset="UTF-8" />
                <title>OrbitPad</title>
              </head>
              <body>
                <main class="card">
                  <h1>Hello Orbit</h1>
                </main>
              </body>
            </html>
        """.trimIndent()
        CodeLanguage.CSS -> """
            .card {
              display: flex;
              flex-direction: column;
              gap: 12px;
              padding: 16px;
              border-radius: 16px;
            }
        """.trimIndent()
        CodeLanguage.JAVASCRIPT -> """
            export function launchOrbit(target = "Moon") {
              const timestamp = new Date().toISOString();
              return { target, timestamp, ready: true };
            }
        """.trimIndent()
        CodeLanguage.TYPESCRIPT -> """
            interface Telemetry {
              altitudeKm: number;
              status: "nominal" | "hold";
            }

            export function readTelemetry(sample: Telemetry): string {
              return `${'$'}{sample.status.toUpperCase()} @ ${'$'}{sample.altitudeKm} km`;
            }
        """.trimIndent()
        CodeLanguage.PYTHON -> """
            def launch_orbit(target: str = "Moon") -> dict[str, object]:
                return {
                    "target": target,
                    "ready": True,
                }
        """.trimIndent()
        CodeLanguage.KOTLIN -> """
            data class Mission(val name: String, val altitudeKm: Int)

            fun describe(mission: Mission): String =
                "${'$'}{mission.name} cruising at ${'$'}{mission.altitudeKm} km"
        """.trimIndent()
        CodeLanguage.JSON -> """
            {
              "name": "orbitpad-telemetry",
              "version": 1,
              "active": true,
              "tags": ["offline", "orbital"]
            }
        """.trimIndent()
        CodeLanguage.SQL -> """
            SELECT id, title, updated_at
            FROM notes
            WHERE template = 'CODE'
            ORDER BY updated_at DESC
            LIMIT 20;
        """.trimIndent()
    }

    fun forLanguage(language: CodeLanguage): List<CodeSnippet> = when (language) {
        CodeLanguage.HTML -> listOf(
            CodeSnippet("HTML5 Document", "Full page skeleton", starterTemplate(CodeLanguage.HTML)),
            CodeSnippet(
                "Card Section",
                "Semantic section with heading & CTA",
                """
                <section class="card">
                  <h2>Title</h2>
                  <p>Details here.</p>
                  <button type="button">Action</button>
                </section>
                """.trimIndent(),
            ),
            CodeSnippet(
                "Form Field",
                "Label + input pair",
                """
                <label for="field">Label</label>
                <input id="field" type="text" placeholder="Enter value" />
                """.trimIndent(),
            ),
        )
        CodeLanguage.CSS -> listOf(
            CodeSnippet("Flex Card", "Centered column container", starterTemplate(CodeLanguage.CSS)),
            CodeSnippet(
                "Responsive Grid",
                "Auto-fit card columns",
                """
                .grid {
                  display: grid;
                  grid-template-columns: repeat(auto-fit, minmax(220px, 1fr));
                  gap: 16px;
                }
                """.trimIndent(),
            ),
            CodeSnippet(
                "Theme Variables",
                "CSS custom properties",
                """
                :root {
                  --bg: #0b0d13;
                  --fg: #e8eaf2;
                  --accent: #9fb4ff;
                }
                """.trimIndent(),
            ),
        )
        CodeLanguage.JAVASCRIPT -> listOf(
            CodeSnippet("Export Function", "ES module function", starterTemplate(CodeLanguage.JAVASCRIPT)),
            CodeSnippet(
                "Async Fetch",
                "try/catch fetch JSON helper",
                """
                async function fetchJson(url) {
                  try {
                    const res = await fetch(url);
                    return await res.json();
                  } catch (err) {
                    console.error(err);
                    return null;
                  }
                }
                """.trimIndent(),
            ),
            CodeSnippet(
                "Array Pipeline",
                "filter + map transform",
                """
                const active = items
                  .filter((item) => item.enabled)
                  .map((item) => item.name);
                """.trimIndent(),
            ),
        )
        CodeLanguage.TYPESCRIPT -> listOf(
            CodeSnippet("Typed Interface", "Interface + typed helper", starterTemplate(CodeLanguage.TYPESCRIPT)),
            CodeSnippet(
                "Generic Result",
                "Discriminated union type",
                """
                type Result<T> =
                  | { ok: true; value: T }
                  | { ok: false; error: string };
                """.trimIndent(),
            ),
            CodeSnippet(
                "Async Fetch<T>",
                "Typed async helper",
                """
                async function getJson<T>(url: string): Promise<T> {
                  const res = await fetch(url);
                  if (!res.ok) throw new Error(`HTTP ${'$'}{res.status}`);
                  return (await res.json()) as T;
                }
                """.trimIndent(),
            ),
        )
        CodeLanguage.PYTHON -> listOf(
            CodeSnippet("Typed Function", "Function with type hints", starterTemplate(CodeLanguage.PYTHON)),
            CodeSnippet(
                "Dataclass",
                "Clean immutable model",
                """
                from dataclasses import dataclass


                @dataclass(frozen=True)
                class OrbitNote:
                    title: str
                    pinned: bool = False
                """.trimIndent(),
            ),
            CodeSnippet(
                "Main Guard",
                "CLI entrypoint block",
                """
                if __name__ == "__main__":
                    main()
                """.trimIndent(),
            ),
        )
        CodeLanguage.KOTLIN -> listOf(
            CodeSnippet("Data Class + Fun", "Model and formatter", starterTemplate(CodeLanguage.KOTLIN)),
            CodeSnippet(
                "Sealed Result",
                "Exhaustive state hierarchy",
                """
                sealed interface UiState<out T> {
                    data object Loading : UiState<Nothing>
                    data class Ready<T>(val data: T) : UiState<T>
                    data class Error(val message: String) : UiState<Nothing>
                }
                """.trimIndent(),
            ),
            CodeSnippet(
                "Suspend Helper",
                "Coroutine withContext block",
                """
                suspend fun loadData(): List<String> = withContext(Dispatchers.IO) {
                    emptyList()
                }
                """.trimIndent(),
            ),
        )
        CodeLanguage.JSON -> listOf(
            CodeSnippet("Config Object", "Standard JSON object", starterTemplate(CodeLanguage.JSON)),
            CodeSnippet(
                "Item List",
                "Array of structured objects",
                """
                [
                  { "id": 1, "label": "Alpha", "enabled": true },
                  { "id": 2, "label": "Beta", "enabled": false }
                ]
                """.trimIndent(),
            ),
        )
        CodeLanguage.SQL -> listOf(
            CodeSnippet("SELECT Query", "Filter, sort & limit", starterTemplate(CodeLanguage.SQL)),
            CodeSnippet(
                "INNER JOIN",
                "Join two tables with alias",
                """
                SELECT n.id, n.title, p.name AS profile_name
                FROM notes n
                INNER JOIN profiles p ON p.id = n.profile_id
                ORDER BY n.updated_at DESC;
                """.trimIndent(),
            ),
            CodeSnippet(
                "CREATE TABLE",
                "Schema with primary key",
                """
                CREATE TABLE telemetry (
                  id INTEGER PRIMARY KEY,
                  mission TEXT NOT NULL,
                  altitude_km INTEGER DEFAULT 0
                );
                """.trimIndent(),
            ),
        )
    }
}
