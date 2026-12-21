package com.example.orbitpad.domain.content

import org.junit.Assert.assertEquals
import org.junit.Test

class CodeFormatterTest {

    @Test
    fun `html formatter expands nested tags and keeps short inline elements on one line`() {
        val messy = "<div   class=\"card\" id=\"hero\"><h1>OrbitPad</h1><p>Status: <span>Ready</span></p><br><img src=\"ship.png\" alt=\"Ship\"/></div>"
        val expected = """
            <div class="card" id="hero">
              <h1>OrbitPad</h1>
              <p>Status: <span>Ready</span></p>
              <br>
              <img src="ship.png" alt="Ship" />
            </div>
        """.trimIndent()

        assertEquals(expected, CodeFormatter.format(messy, CodeLanguage.HTML))
    }

    @Test
    fun `html formatter wraps long attribute lists and formats embedded script`() {
        val messy = "<button class=\"primary-launch-action\" id=\"launch-orbit-button\" data-mission=\"apollo-11\" disabled>Launch</button><script>function go(x){if(x>=1){return x;}}</script>"
        val expected = """
            <button
              class="primary-launch-action"
              id="launch-orbit-button"
              data-mission="apollo-11"
              disabled
            >
              Launch
            </button>
            <script>
              function go(x) {
                if (x >= 1) {
                  return x;
                }
              }
            </script>
        """.trimIndent()

        assertEquals(expected, CodeFormatter.format(messy, CodeLanguage.HTML))
    }

    @Test
    fun `html formatter preserves preformatted whitespace verbatim`() {
        val messy = "<div><pre>  a   b\n    c</pre></div>"
        val expected = """
            <div>
              <pre>  a   b
                c</pre>
            </div>
        """.trimIndent()

        assertEquals(expected, CodeFormatter.format(messy, CodeLanguage.HTML))
    }

    @Test
    fun `javascript formatter splits statements, indents braces, and preserves strings and regex`() {
        val messy = "function greet(name,tag){if(name){const re=/\\s+/g;const msg=\"a;b{c}\";return `${'$'}{name}:${'$'}{tag}`;}}"
        val expected = """
            function greet(name, tag) {
              if (name) {
                const re = /\s+/g;
                const msg = "a;b{c}";
                return `${'$'}{name}:${'$'}{tag}`;
              }
            }
        """.trimIndent()

        assertEquals(expected, CodeFormatter.format(messy, CodeLanguage.JAVASCRIPT))
    }

    @Test
    fun `typescript formatter spaces types and object literals and normalizes arrow spacing`() {
        val messy = "const pair=(a:number,b:number)=>({a,b});\ninterface Craft{\nid:number;\n}"
        val expected = """
            const pair = (a: number, b: number) => ({ a, b });
            interface Craft {
              id: number;
            }
        """.trimIndent()

        assertEquals(expected, CodeFormatter.format(messy, CodeLanguage.TYPESCRIPT))
    }

    @Test
    fun `python formatter normalizes tabs, trailing spaces, commas, and inline comments`() {
        val messy = "def orbit(a,b):   \n\tx = a + b# sum\n\n\n\n\treturn x  "
        val expected = """
            def orbit(a, b):
                x = a + b  # sum


                return x
        """.trimIndent()

        assertEquals(expected, CodeFormatter.format(messy, CodeLanguage.PYTHON))
    }

    @Test
    fun `kotlin formatter indents 4 spaces, normalizes arrows, and preserves division`() {
        val messy = "fun ratio(x: Int): Int{if(x>0){val r=x/2;return r;}}"
        val expected = """
            fun ratio(x: Int): Int {
                if (x > 0) {
                    val r = x / 2;
                    return r;
                }
            }
        """.trimIndent()

        assertEquals(expected, CodeFormatter.format(messy, CodeLanguage.KOTLIN))
    }

    @Test
    fun `json formatter pretty-prints nested payloads and keeps empty containers compact`() {
        val messy = """{"ok":true,"items":[1,2],"empty":{},"nested":{"name":"orbit"}}"""
        val expected = """
            {
              "ok": true,
              "items": [
                1,
                2
              ],
              "empty": {},
              "nested": {
                "name": "orbit"
              }
            }
        """.trimIndent()

        assertEquals(expected, CodeFormatter.format(messy, CodeLanguage.JSON))
    }

    @Test
    fun `css formatter formats rules and properties cleanly`() {
        val messy = ".card{display:flex;gap:12px;}.title{color:#fff;}"
        val expected = """
            .card {
              display: flex;
              gap: 12px;
            }

            .title {
              color: #fff;
            }
        """.trimIndent()

        assertEquals(expected, CodeFormatter.format(messy, CodeLanguage.CSS))
    }

    @Test
    fun `sql formatter uppercases keywords and breaks clauses`() {
        val messy = "select id,name from notes where template='CODE' order by updated_at desc limit 10;"
        val expected = """
            SELECT id, name
            FROM notes
            WHERE template = 'CODE'
            ORDER BY updated_at DESC
            LIMIT 10;
        """.trimIndent()

        assertEquals(expected, CodeFormatter.format(messy, CodeLanguage.SQL))
    }

    @Test
    fun `brace formatter puts a space between a closing brace and else`() {
        val messy = "fun main(){if(x){a()}else{b()}}"
        val expected = """
            fun main() {
                if (x) {
                    a()
                } else {
                    b()
                }
            }
        """.trimIndent()

        assertEquals(expected, CodeFormatter.format(messy, CodeLanguage.KOTLIN))
    }

    @Test
    fun `python formatter re-indents uneven blocks and keeps hanging lines relative`() {
        val messy = "def f(x):\n  if x:\n        return {\n            \"a\": 1,\n        }\n  # done\n  return 2\n"
        val expected = """
            def f(x):
                if x:
                    return {
                        "a": 1,
                    }
                # done
                return 2
        """.trimIndent()

        val once = CodeFormatter.format(messy, CodeLanguage.PYTHON)
        assertEquals(expected, once)
        assertEquals(once, CodeFormatter.format(once, CodeLanguage.PYTHON))
    }

    @Test
    fun `brace formatter indents expression bodies and method chains as continuations`() {
        val kotlin = "fun describe(m: Mission): String =\n\"${'$'}{m.name} km\"\nval xs = items\n.filter { it.ok }\n.map { x ->\nx.name\n}"
        val expected = """
            fun describe(m: Mission): String =
                "${'$'}{m.name} km"
            val xs = items
                .filter { it.ok }
                .map { x ->
                    x.name
                }
        """.trimIndent()

        val once = CodeFormatter.format(kotlin, CodeLanguage.KOTLIN)
        assertEquals(expected, once)
        assertEquals(once, CodeFormatter.format(once, CodeLanguage.KOTLIN))

        val ts = "type Result<T> =\n| { ok: true; value: T }\n| { ok: false; error: string };"
        assertEquals(
            "type Result<T> =\n  | { ok: true; value: T }\n  | { ok: false; error: string };",
            CodeFormatter.format(ts, CodeLanguage.TYPESCRIPT),
        )
    }

    @Test
    fun `built-in snippets are already formatted`() {
        // SQL (clause per line) and JSON (every array expanded, like JSON.stringify(x, null, 2))
        // have stricter layouts than the hand-written snippets, so they're checked elsewhere.
        CodeLanguage.entries.filter { it != CodeLanguage.SQL && it != CodeLanguage.JSON }.forEach { lang ->
            CodeSnippets.forLanguage(lang).forEach { snippet ->
                assertEquals("$lang / ${snippet.title}", snippet.body, CodeFormatter.format(snippet.body, lang))
            }
        }
    }

    @Test
    fun `html formatter honours the chosen indent width`() {
        val expected = "<ul>\n    <li>a</li>\n    <li>b</li>\n</ul>"
        assertEquals(expected, CodeFormatter.format("<ul><li>a</li><li>b</li></ul>", CodeLanguage.HTML, indentUnit = "    "))
    }
}
