package com.example.orbitpad.domain.content

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

class FlightLogContentTest {

    @Test
    fun `flight log doc round-trips through JSON`() {
        val doc = FlightLogDoc(
            date = "2026-12-05",
            priorities = listOf(
                CheckItem(id = "p1", text = "Ship Flight Log", checked = true),
                CheckItem(id = "p2", text = "Review telemetry", checked = false),
            ),
            schedule = listOf(
                FlightBlock(id = "b1", hour = 9, minute = 30, text = "Standup", done = true),
                FlightBlock(id = "b2", hour = 14, minute = 0, text = "Deep work", done = false),
            ),
            endOfDayNotes = "Smooth launch.",
        )

        val decoded = FlightLogCodec.decode(FlightLogCodec.encode(doc))
        assertEquals(doc, decoded)
    }

    @Test
    fun `blank or corrupt flight log falls back to defaults`() {
        val fromBlank = FlightLogCodec.decode("")
        assertEquals(FlightLogDoc.DEFAULT_PRIORITIES, fromBlank.priorities.size)
        assertEquals((8..20).toList(), fromBlank.schedule.map { it.hour })

        val fromCorrupt = FlightLogCodec.decode("{invalid json")
        assertEquals(FlightLogDoc.DEFAULT_PRIORITIES, fromCorrupt.priorities.size)
        assertTrue(fromCorrupt.endOfDayNotes.isEmpty())
    }

    @Test
    fun `unknown fields in flight log JSON are ignored`() {
        val raw = """{"version":4,"date":"2026-12-05","weather":"clear","endOfDayNotes":"Done"}"""
        val decoded = FlightLogCodec.decode(raw)
        assertEquals("2026-12-05", decoded.date)
        assertEquals("Done", decoded.endOfDayNotes)
    }

    @Test
    fun `date parsing falls back to today on blank or invalid input`() {
        val today = LocalDate.of(2026, 12, 5)
        assertEquals(today, FlightLogFormat.parseDateOrToday("", today))
        assertEquals(today, FlightLogFormat.parseDateOrToday("not-a-date", today))
        assertEquals(LocalDate.of(2026, 12, 10), FlightLogFormat.parseDateOrToday("2026-12-10", today))
    }

    @Test
    fun `date formatting labels today, tomorrow, yesterday, and other dates`() {
        val today = LocalDate.of(2026, 12, 5)
        assertTrue(FlightLogFormat.formatDate(today, today).startsWith("Today · "))
        assertTrue(FlightLogFormat.formatDate(today.plusDays(1), today).startsWith("Tomorrow · "))
        assertTrue(FlightLogFormat.formatDate(today.minusDays(1), today).startsWith("Yesterday · "))
        assertTrue(FlightLogFormat.formatDate(LocalDate.of(2027, 1, 15), today).contains("2027"))
    }

    @Test
    fun `time formatting supports 24-hour and 12-hour clocks`() {
        assertEquals("00:05", FlightLogFormat.formatTime(0, 5, use24Hour = true))
        assertEquals("09:00", FlightLogFormat.formatTime(9, 0, use24Hour = true))
        assertEquals("20:30", FlightLogFormat.formatTime(20, 30, use24Hour = true))

        assertEquals("12:05 AM", FlightLogFormat.formatTime(0, 5, use24Hour = false))
        assertEquals("9:00 AM", FlightLogFormat.formatTime(9, 0, use24Hour = false))
        assertEquals("12:00 PM", FlightLogFormat.formatTime(12, 0, use24Hour = false))
        assertEquals("8:30 PM", FlightLogFormat.formatTime(20, 30, use24Hour = false))
    }
}
