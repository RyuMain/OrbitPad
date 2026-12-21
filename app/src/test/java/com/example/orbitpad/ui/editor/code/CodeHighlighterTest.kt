package com.example.orbitpad.ui.editor.code

import com.example.orbitpad.domain.content.CodeLanguage
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class CodeHighlighterTest {

    @Test
    fun `python tokenizer marks keywords, strings, numbers, decorators and comments`() {
        val code = """
            @cached
            def orbit(n: int) -> str:
                # return label
                count = n + 1
                return f"orb-{count}"
        """.trimIndent()

        val tokens = tokensByType(code, CodeLanguage.PYTHON)
        assertTrue("@cached" in tokens[CodeTokenType.ATTRIBUTE].orEmpty())
        assertTrue("def" in tokens[CodeTokenType.KEYWORD].orEmpty())
        assertTrue("return" in tokens[CodeTokenType.KEYWORD].orEmpty())
        assertTrue("int" in tokens[CodeTokenType.TYPE_OR_TAG].orEmpty())
        assertTrue("# return label" in tokens[CodeTokenType.COMMENT].orEmpty())
        assertTrue("f\"orb-{count}\"" in tokens[CodeTokenType.STRING].orEmpty())
        assertTrue("1" in tokens[CodeTokenType.NUMBER].orEmpty())
    }

    @Test
    fun `typescript tokenizer marks TS keywords, types, comments and strings`() {
        val code = """
            interface Craft { id: number }
            const name: string = "Voyager"; // probe
        """.trimIndent()

        val tokens = tokensByType(code, CodeLanguage.TYPESCRIPT)
        assertTrue("interface" in tokens[CodeTokenType.KEYWORD].orEmpty())
        assertTrue("const" in tokens[CodeTokenType.KEYWORD].orEmpty())
        assertTrue("Craft" in tokens[CodeTokenType.TYPE_OR_TAG].orEmpty())
        assertTrue("number" in tokens[CodeTokenType.TYPE_OR_TAG].orEmpty())
        assertTrue("string" in tokens[CodeTokenType.TYPE_OR_TAG].orEmpty())
        assertTrue("\"Voyager\"" in tokens[CodeTokenType.STRING].orEmpty())
        assertTrue("// probe" in tokens[CodeTokenType.COMMENT].orEmpty())
    }

    @Test
    fun `html tokenizer marks tags, attributes, attribute values and comments`() {
        val code = """<!-- header --><div class="orbit">Hi</div>"""
        val tokens = tokensByType(code, CodeLanguage.HTML)
        assertTrue("<!-- header -->" in tokens[CodeTokenType.COMMENT].orEmpty())
        assertTrue("div" in tokens[CodeTokenType.TYPE_OR_TAG].orEmpty())
        assertTrue("class" in tokens[CodeTokenType.ATTRIBUTE].orEmpty())
        assertTrue("\"orbit\"" in tokens[CodeTokenType.STRING].orEmpty())
    }

    @Test
    fun `html lone less-than does not start a tag`() {
        val code = """<p>if a < b then done</p>"""
        val tokens = tokensByType(code, CodeLanguage.HTML)
        assertTrue(tokens[CodeTokenType.ATTRIBUTE].isNullOrEmpty())
        assertEquals(listOf("p", "p"), tokens[CodeTokenType.TYPE_OR_TAG])
    }

    @Test
    fun `highlight preserves exact input text length`() {
        val sample = "const x = 10; // test\n"
        val highlighted = CodeHighlighter.highlight(sample, CodeLanguage.JAVASCRIPT, CodeSyntaxPalette.Dark)
        assertEquals(sample, highlighted.text)
    }

    @Test
    fun `kotlin, css, json, and sql tokenizers emit expected token types`() {
        val kt = tokensByType("""@Composable fun go(n: Int) = "ok"""", CodeLanguage.KOTLIN)
        assertTrue("@Composable" in kt[CodeTokenType.ATTRIBUTE].orEmpty())
        assertTrue("fun" in kt[CodeTokenType.KEYWORD].orEmpty())
        assertTrue("Int" in kt[CodeTokenType.TYPE_OR_TAG].orEmpty())
        assertTrue("\"ok\"" in kt[CodeTokenType.STRING].orEmpty())

        val css = tokensByType(".card { padding: 16px; color: #fff; }", CodeLanguage.CSS)
        assertTrue(".card" in css[CodeTokenType.TYPE_OR_TAG].orEmpty())
        assertTrue("padding" in css[CodeTokenType.ATTRIBUTE].orEmpty())
        assertTrue("16px" in css[CodeTokenType.NUMBER].orEmpty())
        assertTrue("#fff" in css[CodeTokenType.NUMBER].orEmpty())

        val json = tokensByType("""{"ready": true, "count": 42, "tag": "orbit"}""", CodeLanguage.JSON)
        assertTrue("\"ready\"" in json[CodeTokenType.ATTRIBUTE].orEmpty())
        assertTrue("true" in json[CodeTokenType.KEYWORD].orEmpty())
        assertTrue("42" in json[CodeTokenType.NUMBER].orEmpty())
        assertTrue("\"orbit\"" in json[CodeTokenType.STRING].orEmpty())

        val sql = tokensByType("SELECT id FROM notes WHERE title = 'Hi' -- note", CodeLanguage.SQL)
        assertTrue("SELECT" in sql[CodeTokenType.KEYWORD].orEmpty())
        assertTrue("FROM" in sql[CodeTokenType.KEYWORD].orEmpty())
        assertTrue("'Hi'" in sql[CodeTokenType.STRING].orEmpty())
        assertTrue("-- note" in sql[CodeTokenType.COMMENT].orEmpty())
    }

    private fun tokensByType(code: String, language: CodeLanguage): Map<CodeTokenType, List<String>> =
        CodeHighlighter.tokenize(code, language)
            .groupBy({ it.type }, { code.substring(it.start, it.end) })
}
