package com.example.orbitpad.domain.content

import kotlinx.serialization.Serializable
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale

@Serializable
data class FlightBlock(
    val id: String = newId(),
    val hour: Int = 9,
    val minute: Int = 0,
    val text: String = "",
    val done: Boolean = false,
)

/** Day Planner ("Flight Log") note: date, top priorities, time-blocked schedule, and debrief notes. */
@Serializable
data class FlightLogDoc(
    val version: Int = 1,
    /** ISO-8601 date (YYYY-MM-DD); blank defaults to today when opened. */
    val date: String = "",
    val priorities: List<CheckItem> = List(DEFAULT_PRIORITIES) { CheckItem() },
    val schedule: List<FlightBlock> = defaultSchedule(),
    val endOfDayNotes: String = "",
) {
    companion object {
        const val DEFAULT_PRIORITIES = 3
        const val START_HOUR = 8
        const val END_HOUR = 20

        fun defaultSchedule(): List<FlightBlock> =
            (START_HOUR..END_HOUR).map { h -> FlightBlock(hour = h, minute = 0) }
    }
}

object FlightLogCodec {
    fun decode(raw: String): FlightLogDoc =
        if (raw.isBlank()) FlightLogDoc()
        else runCatching { NoteContentCodec.json.decodeFromString<FlightLogDoc>(raw) }.getOrElse { FlightLogDoc() }

    fun encode(doc: FlightLogDoc): String = NoteContentCodec.json.encodeToString(doc)
}

object FlightLogFormat {
    fun parseDateOrToday(raw: String, today: LocalDate = LocalDate.now()): LocalDate =
        if (raw.isBlank()) today else runCatching { LocalDate.parse(raw) }.getOrElse { today }

    /** On-screen label: "Today · Mon, Dec 14". Relative, so never store or send it anywhere. */
    fun formatDate(date: LocalDate, today: LocalDate = LocalDate.now()): String {
        val formatted = formatDateAbsolute(date, today)
        return when (date) {
            today -> "Today · $formatted"
            today.plusDays(1) -> "Tomorrow · $formatted"
            today.minusDays(1) -> "Yesterday · $formatted"
            else -> formatted
        }
    }

    /** "Mon, Dec 14" (plus the year when it isn't this year): for exports and calendar events. */
    fun formatDateAbsolute(date: LocalDate, today: LocalDate = LocalDate.now()): String {
        val pattern = if (date.year == today.year) "EEE, MMM d" else "EEE, MMM d, yyyy"
        return date.format(DateTimeFormatter.ofPattern(pattern, Locale.getDefault()))
    }

    fun formatTime(hour: Int, minute: Int, use24Hour: Boolean = true): String {
        val h = hour.coerceIn(0, 23)
        val m = minute.coerceIn(0, 59)
        if (use24Hour) {
            return String.format(Locale.US, "%02d:%02d", h, m)
        }
        val period = if (h < 12) "AM" else "PM"
        val h12 = when (val mod = h % 12) {
            0 -> 12
            else -> mod
        }
        return String.format(Locale.US, "%d:%02d %s", h12, m, period)
    }
}
