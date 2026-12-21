package com.example.orbitpad.domain.content

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class AirlockImportTest {

    private fun List<AirlockEntry>.triples() = map { Triple(it.label, it.username, it.secret) }

    @Test
    fun `keyed records with title lines and blank-line gaps`() {
        val text = """
            PayPal
            Username: me@example.com
            Password: hunter2

            Amazon
            Email: shop@example.com
            Pass: s3cret
            Notes: prime account
        """.trimIndent()
        val entries = AirlockImport.parse(text)
        assertEquals(
            listOf(Triple("PayPal", "me@example.com", "hunter2"), Triple("Amazon", "shop@example.com", "s3cret")),
            entries.triples(),
        )
        assertEquals("prime account", entries[1].notes)
    }

    @Test
    fun `keyed records without blank lines still split per account`() {
        val text = "Netflix\nuser: a@b.com\npw: one\nSpotify\nuser: c@d.com\npw: two"
        assertEquals(
            listOf(Triple("Netflix", "a@b.com", "one"), Triple("Spotify", "c@d.com", "two")),
            AirlockImport.parse(text).triples(),
        )
    }

    @Test
    fun `unknown keys and extra secrets are kept in notes`() {
        val entry = AirlockImport.parse("Bank\nUsername: jo\nPassword: pw1\nPIN: 4321\nSecurity question: first pet").single()
        assertEquals(Triple("Bank", "jo", "pw1"), Triple(entry.label, entry.username, entry.secret))
        assertTrue("PIN: 4321" in entry.notes)
        assertTrue("Security question: first pet" in entry.notes)
    }

    @Test
    fun `value on the line after an empty key`() {
        val entry = AirlockImport.parse("Wifi\nPassword:\nlong wifi pass").single()
        assertEquals("long wifi pass", entry.secret)
    }

    @Test
    fun `one account per line with various separators`() {
        val text = """
            PayPal | me@example.com | hunter2
            Amazon	shop@example.com	s3cret
            Steam, gamer, pw;pw
            Bank - jo - 1234
        """.trimIndent()
        assertEquals(
            listOf(
                Triple("PayPal", "me@example.com", "hunter2"),
                Triple("Amazon", "shop@example.com", "s3cret"),
                Triple("Steam", "gamer", "pw;pw"),
                Triple("Bank", "jo", "1234"),
            ),
            AirlockImport.parse(text).triples(),
        )
    }

    @Test
    fun `positional blocks of title, user, password`() {
        val text = "Bank of America\njo@example.com\nhunter 2\n\nGym\n4455"
        assertEquals(
            listOf(Triple("Bank of America", "jo@example.com", "hunter 2"), Triple("Gym", "", "4455")),
            AirlockImport.parse(text).triples(),
        )
    }

    @Test
    fun `chrome csv export`() {
        val csv = "name,url,username,password,note\n" +
            "paypal.com,https://www.paypal.com/signin,me@example.com,\"pa,ss\"\"word\",\n" +
            ",https://accounts.google.com/,me@gmail.com,g00gle,\"line one\nline two\"\n"
        val entries = AirlockImport.parse(csv)
        assertEquals(
            listOf(
                Triple("paypal.com", "me@example.com", "pa,ss\"word"),
                Triple("accounts.google.com", "me@gmail.com", "g00gle"),
            ),
            entries.triples(),
        )
        assertTrue("URL: https://www.paypal.com/signin" in entries[0].notes)
        assertTrue("line one\nline two" in entries[1].notes)
    }

    @Test
    fun `bitwarden csv keeps totp and drops noise columns`() {
        val csv = "folder,favorite,type,name,notes,fields,reprompt,login_uri,login_username,login_password,login_totp\n" +
            "Work,1,login,Slack,,,0,https://slack.com,me@work.com,sl4ck,otpauth://x\n"
        val entry = AirlockImport.parse("﻿" + csv).single()
        assertEquals(Triple("Slack", "me@work.com", "sl4ck"), Triple(entry.label, entry.username, entry.secret))
        assertTrue("TOTP: otpauth://x" in entry.notes)
        assertTrue("folder: Work" in entry.notes)
        assertTrue("favorite" !in entry.notes && "reprompt" !in entry.notes)
    }

    @Test
    fun `header-less comma list is not mistaken for csv`() {
        val entries = AirlockImport.parse("Netflix,me,password\nHulu,you,pass2")
        assertEquals(listOf(Triple("Netflix", "me", "password"), Triple("Hulu", "you", "pass2")), entries.triples())
    }

    @Test
    fun `format then parse round-trips`() {
        val original = listOf(
            AirlockEntry(label = "PayPal", username = "me@example.com", secret = "hunter2", notes = "2FA on\nPIN: 9999"),
            AirlockEntry(label = "Work: Gmail", username = "jo", secret = "pw"),
            AirlockEntry(label = "", username = "anon", secret = "x"),
        )
        val parsed = AirlockImport.parse(AirlockImport.format(original))
        assertEquals(original.map { it.copy(id = "") }, parsed.map { it.copy(id = "") })
    }

    @Test
    fun `secret ranges cover only password values`() {
        val text = "PayPal\nPassword: hunter2\nUsername: me"
        val ranges = AirlockImport.secretValueRanges(text)
        assertEquals(listOf("hunter2"), ranges.map { text.substring(it.first, it.last + 1) })
    }

    @Test
    fun `user multi account sample with pipe separators and site title`() {
        val sample = """
            Google
            Main Account
            email: example.ex.com
            pass: example
            |
            Second Account
            email: example.ex.com
            pass: example
            |
            Third Account
            email: example.ex.com
            pass: example

            Facebook
            Main Account
            email: example.ex.com
            pass: example
            |
            Second Account
            email: example.ex.com
            pass: example
            |
            Third Account
            email: example.ex.com
            pass: example
        """.trimIndent()

        val entries = AirlockImport.parse(sample)
        assertEquals(2, entries.size)

        val google = entries[0]
        assertEquals("Google", google.label)
        assertEquals("example.ex.com", google.username)
        assertEquals("example", google.secret)
        assertEquals(2, google.accounts.size)
        assertEquals("Second Account", google.accounts[0].label)
        assertEquals("example.ex.com", google.accounts[0].username)
        assertEquals("example", google.accounts[0].secret)
        assertEquals("Third Account", google.accounts[1].label)

        val facebook = entries[1]
        assertEquals("Facebook", facebook.label)
        assertEquals("example.ex.com", facebook.username)
        assertEquals("example", facebook.secret)
        assertEquals(2, facebook.accounts.size)
        assertEquals("Second Account", facebook.accounts[0].label)
        assertEquals("Third Account", facebook.accounts[1].label)
    }

    @Test
    fun `pipe sections written as plain lines are read as name, username, password`() {
        // A section after "|" with exactly three plain lines used to crash the app.
        val sample = """
            Google
            Main Account
            me@gmail.com
            hunter2
            |
            Work
            work@company.com
            s3cret
            |
            Old
            oldpass
        """.trimIndent()

        val google = AirlockImport.parse(sample).single()
        assertEquals("Google", google.label)
        assertEquals("me@gmail.com", google.username)
        assertEquals("hunter2", google.secret)
        assertEquals("Main Account", google.notes)
        assertEquals(
            listOf(Triple("Work", "work@company.com", "s3cret"), Triple("Old", "", "oldpass")),
            google.accounts.map { Triple(it.label, it.username, it.secret) },
        )
    }

    @Test
    fun `a section title kept above keyed lines is not lost`() {
        val sample = """
            Google
            Main Account
            email: me@gmail.com
            pass: hunter2
            |
            Work
            email: work@company.com
            pass: s3cret
        """.trimIndent()

        val google = AirlockImport.parse(sample).single()
        assertEquals("Main Account", google.notes)
        assertEquals("Work", google.accounts.single().label)
    }

    @Test
    fun `no pasted layout crashes the parser`() {
        val pieces = listOf(
            "", " ", "|", " | ", "PayPal", "Google › Work", "Google ›", "Username: me@example.com",
            "Password: hunter2", "Password:", "Notes:", "  indented note", "PIN: 1234", "URL: https://x.com",
            "me@example.com", "hunter2", "Amazon | me@x.com | pw", "name,url,username,password",
            "\"unterminated", "x: y", ":", "Password=abc", "[link](https://x.com)", "p@ss[w]o(r)d\\",
            "﻿name,password", "a  b  c", "one two three", "éè 😀",
        )
        val random = kotlin.random.Random(7)
        repeat(20_000) {
            val text = List(random.nextInt(1, 14)) { pieces[random.nextInt(pieces.size)] }.joinToString("\n")
            val parsed = AirlockImport.parse(text)
            // Text mode round trip: Boxes -> Text -> Boxes.
            val roundTrip = AirlockImport.parse(AirlockImport.format(parsed))
            // parse() swallows crashes as a safety net; the parser itself must never need it.
            assertTrue("Parser failed on:\n$text", (parsed + roundTrip).none { it.label == AirlockImport.UNPARSED_LABEL })
        }
    }
}
