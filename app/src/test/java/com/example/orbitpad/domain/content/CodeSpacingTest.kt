package com.example.orbitpad.domain.content

import org.junit.Assert.assertEquals
import org.junit.Test

/** The Format button's in-line spacing pass ([CodeSpacing]), run through [CodeFormatter.format]. */
class CodeSpacingTest {

    private fun fmt(code: String, lang: CodeLanguage) = CodeFormatter.format(code, lang)

    private fun assertStable(code: String, lang: CodeLanguage) {
        val once = fmt(code, lang)
        assertEquals("Formatting twice should change nothing", once, fmt(once, lang))
    }

    // ── Operators ────────────────────────────────────────────────────────────

    @Test
    fun `binary operators get spaces, unary and increments do not`() {
        assertEquals("val y = -x + a * b - 1", fmt("val y=-x+a*b-1", CodeLanguage.KOTLIN))
        assertEquals("i++;\nj = i-- + 2", fmt("i++;\nj=i--+2", CodeLanguage.JAVASCRIPT))
        assertEquals("const n = 1e-5 * 2", fmt("const n=1e-5*2", CodeLanguage.JAVASCRIPT))
    }

    @Test
    fun `comparisons are spaced but generics are left alone`() {
        assertEquals("if (a < b && c > 2) {\n}", fmt("if(a<b&&c>2){\n}", CodeLanguage.JAVASCRIPT).replace("{\n\n}", "{\n}"))
        assertEquals("val xs: List<String> = listOf<String>()", fmt("val xs:List<String> =listOf<String>()", CodeLanguage.KOTLIN))
        assertEquals("val m: Map<String, List<Int>> = emptyMap()", fmt("val m:Map<String,List<Int>> = emptyMap()", CodeLanguage.KOTLIN))
        assertEquals("function id<T>(x: T): T {\n  return x\n}", fmt("function id<T>(x:T):T{\nreturn x\n}", CodeLanguage.TYPESCRIPT))
    }

    @Test
    fun `jsx tags are not mistaken for comparisons`() {
        val code = "const el = <div className=\"card\">Hi</div>"
        assertEquals(code, fmt(code, CodeLanguage.JAVASCRIPT))
    }

    @Test
    fun `strings, templates, comments and regexes are untouched`() {
        val js = "const s = \"a+b=c\" + `x=\${a+b}` // c=d\nconst r = /a+b=c/g"
        assertEquals(js, fmt(js, CodeLanguage.JAVASCRIPT))
        val py = "x = 'a=b'  # c=d"
        assertEquals(py, fmt(py, CodeLanguage.PYTHON))
    }

    @Test
    fun `kotlin ranges, safe calls, elvis and lambdas`() {
        assertEquals("for (i in 0..<n) println(i?.inc() ?: 0)", fmt("for(i in 0..<n) println(i?.inc()?:0)", CodeLanguage.KOTLIN))
        assertEquals("xs.map { it * 2 }", fmt("xs.map{it*2}", CodeLanguage.KOTLIN))
        assertEquals("val f = { a: Int, b: Int -> a + b }", fmt("val f={a:Int,b:Int->a+b}", CodeLanguage.KOTLIN))
    }

    @Test
    fun `js ternaries, spreads and optional properties`() {
        assertEquals("const v = ok ? a : b", fmt("const v=ok?a:b", CodeLanguage.JAVASCRIPT))
        assertEquals("const all = [...xs, ...ys]", fmt("const all=[...xs,...ys]", CodeLanguage.JAVASCRIPT))
        assertEquals("type P = { name?: string }", fmt("type P={name?:string}", CodeLanguage.TYPESCRIPT))
        assertEquals("const v = a?.b ?? c", fmt("const v=a?.b??c", CodeLanguage.TYPESCRIPT))
    }

    // ── Python ───────────────────────────────────────────────────────────────

    @Test
    fun `python keyword arguments stay tight, annotated defaults are spaced`() {
        assertEquals("print(a, sep=\"\", end=\"\\n\")", fmt("print(a,sep = \"\",end = \"\\n\")", CodeLanguage.PYTHON))
        assertEquals("def f(a: int = 1, b=2):\n    return a", fmt("def f(a:int=1,b = 2):\n    return a", CodeLanguage.PYTHON))
    }

    @Test
    fun `python slices, star args, power and dict literals`() {
        assertEquals("y = xs[1:3]", fmt("y=xs[1:3]", CodeLanguage.PYTHON))
        assertEquals("def f(*args, **kwargs):\n    return 2**8", fmt("def f(*args,**kwargs):\n    return 2**8", CodeLanguage.PYTHON))
        assertEquals("d = {'a': 1, 'b': 2}", fmt("d={'a':1,'b':2}", CodeLanguage.PYTHON))
    }

    @Test
    fun `python compound headers are split onto their own lines`() {
        assertEquals("if x:\n    y = 1", fmt("if x: y=1", CodeLanguage.PYTHON))
        // A lambda's colon is not the header's.
        assertEquals("f = lambda x: x + 1", fmt("f=lambda x:x+1", CodeLanguage.PYTHON))
    }

    @Test
    fun `python gets PEP 8 blank lines around definitions`() {
        val code = "import os\ndef a():\n    pass\ndef b():\n    pass\nclass C:\n    def m(self):\n        pass\n    def n(self):\n        pass\nprint(1)"
        val expected = "import os\n\n\ndef a():\n    pass\n\n\ndef b():\n    pass\n\n\nclass C:\n    def m(self):\n        pass\n\n    def n(self):\n        pass\n\n\nprint(1)"
        assertEquals(expected, fmt(code, CodeLanguage.PYTHON))
    }

    @Test
    fun `python decorators and comments stay attached to their def`() {
        val code = "x = 1\n# Helper\n@cache\ndef f():\n    pass"
        assertEquals("x = 1\n\n\n# Helper\n@cache\ndef f():\n    pass", fmt(code, CodeLanguage.PYTHON))
    }

    // ── SQL & CSS ────────────────────────────────────────────────────────────

    @Test
    fun `sql comparisons are spaced and select star is kept`() {
        val out = fmt("select * from t where a>=1 and b<>'x''y' and c=count(*)", CodeLanguage.SQL)
        assertEquals("SELECT *\nFROM t\nWHERE a >= 1 AND b <> 'x''y' AND c = count(*)", out)
    }

    @Test
    fun `css gets final semicolons and spaced media features`() {
        val out = fmt("@media (min-width:600px){.a{color:red}}", CodeLanguage.CSS)
        assertEquals("@media (min-width: 600px) {\n  .a {\n    color: red;\n  }\n}", out)
    }

    // ── Stability ────────────────────────────────────────────────────────────

    @Test
    fun `formatting is stable across languages`() {
        assertStable("const add=(a,b)=>{return a+b};function go(){for(let i=0;i<3;i++){x+=i}}", CodeLanguage.JAVASCRIPT)
        assertStable("interface U{name:string;age?:number}\nconst u:U={name:'a'}", CodeLanguage.TYPESCRIPT)
        assertStable("fun main(){val x=listOf(1,2)\nif(x.size>1){println(x)}}", CodeLanguage.KOTLIN)
        assertStable("def f(a,b=1):\n  if a>b: return a\n  return b\nclass K: pass", CodeLanguage.PYTHON)
        assertStable("select a,b from t where a=1 order by b", CodeLanguage.SQL)
        assertStable(".a{color:red;margin:0}@media (max-width:1px){.b{x:y}}", CodeLanguage.CSS)
    }
}
