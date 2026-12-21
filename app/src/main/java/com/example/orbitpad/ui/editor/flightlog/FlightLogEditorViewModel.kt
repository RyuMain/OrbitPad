package com.example.orbitpad.ui.editor.flightlog

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.withStyle
import com.example.orbitpad.di.AppContainer
import com.example.orbitpad.domain.content.CheckItem
import com.example.orbitpad.domain.content.FlightBlock
import com.example.orbitpad.domain.content.FlightLogCodec
import com.example.orbitpad.domain.content.FlightLogDoc
import com.example.orbitpad.domain.content.FlightLogFormat
import com.example.orbitpad.domain.content.LinkMarkup
import com.example.orbitpad.domain.content.checklistLines
import com.example.orbitpad.domain.content.newId
import com.example.orbitpad.ui.editor.CheckRowState
import com.example.orbitpad.ui.editor.EditorSnapshot
import com.example.orbitpad.ui.editor.NoteEditorViewModel
import com.example.orbitpad.ui.export.ExportBlock
import com.example.orbitpad.ui.export.ExportDoc
import com.example.orbitpad.ui.navigation.EditorKey
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.time.ZoneOffset

class FlightBlockState(block: FlightBlock) {
    val id: String = block.id
    var hour by mutableIntStateOf(block.hour.coerceIn(0, 23))
    var minute by mutableIntStateOf(block.minute.coerceIn(0, 59))
    var text by mutableStateOf(block.text)
    var done by mutableStateOf(block.done)

    fun toBlock() = FlightBlock(id = id, hour = hour, minute = minute, text = text, done = done)
}

/** Day Planner ("Flight Log"): date, top priorities, time-blocked schedule, and debrief notes. */
class FlightLogEditorViewModel(c: AppContainer, key: EditorKey) : NoteEditorViewModel(c, key) {

    private val clock24: () -> Boolean = { c.is24HourClock }

    var date: LocalDate by mutableStateOf(LocalDate.now())
        private set

    val priorities = mutableStateListOf<CheckRowState>()
    val schedule = mutableStateListOf<FlightBlockState>()

    var endOfDayNotes by mutableStateOf("")

    /** ID of a priority row, schedule block, or [FOCUS_END_OF_DAY] that should take focus next. */
    var pendingFocusId by mutableStateOf<String?>(null)
        private set

    override suspend fun loadContent(raw: String) {
        val doc = FlightLogCodec.decode(raw)
        date = FlightLogFormat.parseDateOrToday(doc.date)
        priorities.clear()
        priorities.addAll(doc.priorities.map(CheckRowState::from))
        if (priorities.isEmpty()) priorities.add(CheckRowState())

        schedule.clear()
        val blocks = doc.schedule.ifEmpty { FlightLogDoc.defaultSchedule() }
        schedule.addAll(blocks.sortedBy { it.hour * 60 + it.minute }.map(::FlightBlockState))

        endOfDayNotes = doc.endOfDayNotes
        if (key.isNew) pendingFocusId = priorities.first().id
    }

    override fun snapshot(): EditorSnapshot {
        val doc = FlightLogDoc(
            date = date.toString(),
            priorities = priorities.map { it.toItem() },
            schedule = schedule.map { it.toBlock() },
            endOfDayNotes = endOfDayNotes,
        )
        return EditorSnapshot(
            content = FlightLogCodec.encode(doc),
            body = buildSummaryBody(),
        )
    }

    override fun changeFingerprint(): Any = listOf(
        date,
        priorities.map { it.text to it.checked },
        schedule.map { listOf(it.hour, it.minute, it.text, it.done) },
        endOfDayNotes,
    )

    override fun plainText(): String = buildSummaryBody()

    override fun exportDoc(): ExportDoc {
        val blocks = buildList {
            // Absolute date: an export read next week must not still say "Today".
            add(ExportBlock.Field("Date", FlightLogFormat.formatDateAbsolute(date)))

            val filledPriorities = priorities.map { it.toItem() }.filter { it.text.isNotBlank() }
            if (filledPriorities.isNotEmpty()) {
                add(headingBlock("Top Priorities", "## Top Priorities"))
                add(ExportBlock.Checklist(filledPriorities))
            }

            val filledSchedule = schedule
                .filter { it.text.isNotBlank() }
                .map { b ->
                    val time = FlightLogFormat.formatTime(b.hour, b.minute, use24Hour = clock24())
                    CheckItem(id = b.id, text = "$time — ${b.text.trim()}", checked = b.done)
                }
            if (filledSchedule.isNotEmpty()) {
                add(headingBlock("Schedule", "## Schedule"))
                add(ExportBlock.Checklist(filledSchedule))
            }

            if (endOfDayNotes.isNotBlank()) {
                add(headingBlock("End-of-Day Notes", "## End-of-Day Notes"))
                add(
                    ExportBlock.Text(
                        styled = buildAnnotatedString { append(LinkMarkup.readable(endOfDayNotes).trim()) },
                        markdown = endOfDayNotes.trim(),
                    ),
                )
            }
        }
        return ExportDoc(title = title.ifBlank { FlightLogFormat.formatDateAbsolute(date) }, blocks = blocks)
    }

    fun updateDateFromUtcMillis(utcMillis: Long) {
        date = Instant.ofEpochMilli(utcMillis).atZone(ZoneOffset.UTC).toLocalDate()
    }

    fun dateUtcMillis(): Long = date.atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli()

    /** Event title for "Send to calendar", shared by the editor button and the sidebar action. */
    fun calendarTitle(): String = title.trim().ifBlank { "Flight Log · ${FlightLogFormat.formatDateAbsolute(date)}" }

    fun calendarStartMillis(hour: Int, minute: Int): Long =
        date.atTime(LocalTime.of(hour.coerceIn(0, 23), minute.coerceIn(0, 59)))
            .atZone(ZoneId.systemDefault())
            .toInstant()
            .toEpochMilli()

    fun firstScheduledTime(): Pair<Int, Int>? =
        schedule.firstOrNull { it.text.isNotBlank() }?.let { it.hour to it.minute }

    // ── Priorities ───────────────────────────────────────────────────────────

    fun onPriorityEnter(rowId: String) {
        val index = priorities.indexOfFirst { it.id == rowId }.takeIf { it >= 0 } ?: return
        if (index + 1 < priorities.size) {
            pendingFocusId = priorities[index + 1].id
        } else {
            val next = CheckRowState()
            priorities.add(next)
            pendingFocusId = next.id
        }
    }

    fun onPriorityBackspaceWhenEmpty(rowId: String) {
        val index = priorities.indexOfFirst { it.id == rowId }.takeIf { it >= 0 } ?: return
        if (priorities.size > 1) {
            priorities.removeAt(index)
            pendingFocusId = priorities[(index - 1).coerceAtLeast(0)].id
        } else {
            val row = priorities[0]
            row.text = ""
            row.checked = false
            pendingFocusId = row.id
        }
    }

    fun addPriority() {
        val row = CheckRowState()
        priorities.add(row)
        pendingFocusId = row.id
    }

    // ── Schedule ─────────────────────────────────────────────────────────────

    fun onBlockEnter(blockId: String) {
        val index = schedule.indexOfFirst { it.id == blockId }.takeIf { it >= 0 } ?: return
        pendingFocusId = if (index + 1 < schedule.size) schedule[index + 1].id else FOCUS_END_OF_DAY
    }

    fun addBlock(hour: Int, minute: Int) {
        // One block per time slot: jump to the existing block instead of adding a twin.
        schedule.firstOrNull { it.hour == hour && it.minute == minute }?.let {
            pendingFocusId = it.id
            return
        }
        val state = FlightBlockState(FlightBlock(id = newId(), hour = hour, minute = minute))
        schedule.add(state)
        sortSchedule()
        pendingFocusId = state.id
    }

    /** True when another block (not [exceptId]) already starts at this time. */
    fun isTimeTaken(hour: Int, minute: Int, exceptId: String? = null): Boolean =
        schedule.any { it.id != exceptId && it.hour == hour && it.minute == minute }

    /**
     * Moves a block to a new start time. Refused (returns false) when another block already
     * holds that slot, so editing can't create twins the way adding never could.
     */
    fun updateBlockTime(blockId: String, hour: Int, minute: Int): Boolean {
        val block = schedule.firstOrNull { it.id == blockId } ?: return false
        val h = hour.coerceIn(0, 23)
        val m = minute.coerceIn(0, 59)
        if (isTimeTaken(h, m, exceptId = blockId)) return false
        if (block.hour == h && block.minute == m) return true
        block.hour = h
        block.minute = m
        sortSchedule()
        return true
    }

    fun removeBlock(blockId: String) {
        if (schedule.size <= 1) return
        schedule.removeAll { it.id == blockId }
    }

    fun nextSuggestedBlockTime(): Pair<Int, Int> {
        val last = schedule.maxByOrNull { it.hour * 60 + it.minute } ?: return 9 to 0
        return when {
            last.hour < 23 -> (last.hour + 1) to 0
            last.minute < 30 -> 23 to 30
            else -> 23 to 59
        }
    }

    fun consumeFocus() {
        pendingFocusId = null
    }

    // ── Helpers ──────────────────────────────────────────────────────────────

    private fun sortSchedule() {
        val sorted = schedule.sortedBy { it.hour * 60 + it.minute }
        schedule.clear()
        schedule.addAll(sorted)
    }

    private fun buildSummaryBody(): String = buildList {
        val priorityLines = checklistLines(priorities.map { it.toItem() })
        if (priorityLines.isNotEmpty()) addAll(priorityLines)

        val scheduleLines = schedule
            .filter { it.text.isNotBlank() }
            .map { b ->
                val prefix = if (b.done) "☑ " else ""
                "$prefix${FlightLogFormat.formatTime(b.hour, b.minute, use24Hour = clock24())} · ${LinkMarkup.plain(b.text).trim()}"
            }
        if (scheduleLines.isNotEmpty()) addAll(scheduleLines)

        if (endOfDayNotes.isNotBlank()) add(LinkMarkup.plain(endOfDayNotes).trim())
    }.joinToString("\n")

    private fun headingBlock(label: String, markdown: String) = ExportBlock.Text(
        styled = buildAnnotatedString {
            withStyle(SpanStyle(fontWeight = FontWeight.SemiBold)) { append(label) }
        },
        markdown = markdown,
    )

    companion object {
        const val FOCUS_END_OF_DAY = "__end_of_day__"
    }
}
