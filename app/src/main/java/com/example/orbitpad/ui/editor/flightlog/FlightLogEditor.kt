package com.example.orbitpad.ui.editor.flightlog

import android.text.format.DateFormat
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TimePicker
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.LifecycleResumeEffect
import com.example.orbitpad.OrbitPadApp
import com.example.orbitpad.domain.content.FlightLogFormat
import com.example.orbitpad.domain.content.LinkMarkup
import com.example.orbitpad.ui.components.OrbitCheckbox
import com.example.orbitpad.ui.components.OrbitDialogTitle
import com.example.orbitpad.ui.components.OrbitGlyph
import com.example.orbitpad.ui.components.OrbitIcon
import com.example.orbitpad.ui.components.OrbitSurfaces
import com.example.orbitpad.ui.editor.ChecklistRow
import com.example.orbitpad.ui.editor.NoteTitleField
import com.example.orbitpad.ui.editor.links.LinkDockHost
import com.example.orbitpad.ui.editor.links.LinkTextField
import com.example.orbitpad.ui.export.sendToCalendar
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.time.Duration.Companion.milliseconds
import java.time.LocalDateTime

private val CardShape = RoundedCornerShape(20.dp)

/** Height of one schedule/priority line: the 48dp checkbox box, centred on the first text line. */
private val RowLineHeight = 48.dp

/**
 * Day Planner ("Flight Log"): date, top priorities, a time-blocked schedule and end-of-day notes.
 *
 * Kept deliberately plain: three soft cards, sentence-case headers with a small count, and the
 * current time block marked with an accent bar when the planner is for today. Viewer mode shows
 * only what's filled in (checkboxes stay tickable).
 */
@Composable
fun FlightLogEditor(
    vm: FlightLogEditorViewModel,
    contentPadding: PaddingValues,
    snackbar: SnackbarHostState,
    isViewerMode: Boolean = false,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val locks = remember { (context.applicationContext as OrbitPadApp).container.locks }
    val scope = rememberCoroutineScope()

    // 12/24h and "now" are re-read whenever the screen resumes (e.g. back from Settings), and
    // "now" ticks once a minute on the minute so the current-block marker and "Today" stay true.
    var use24Hour by remember { mutableStateOf(DateFormat.is24HourFormat(context)) }
    var now by remember { mutableStateOf(LocalDateTime.now()) }
    LifecycleResumeEffect(Unit) {
        use24Hour = DateFormat.is24HourFormat(context)
        now = LocalDateTime.now()
        onPauseOrDispose { }
    }
    LaunchedEffect(Unit) {
        while (true) {
            delay((60_000L - System.currentTimeMillis() % 60_000L).milliseconds)
            now = LocalDateTime.now()
        }
    }

    val requesters = remember { HashMap<String, FocusRequester>() }
    val endOfDayRequester = remember { FocusRequester() }

    var showDatePicker by rememberSaveable { mutableStateOf(false) }
    var showAddBlock by rememberSaveable { mutableStateOf(false) }
    var editingBlockId by rememberSaveable { mutableStateOf<String?>(null) }

    LaunchedEffect(vm.pendingFocusId) {
        val target = vm.pendingFocusId ?: return@LaunchedEffect
        if (target == FlightLogEditorViewModel.FOCUS_END_OF_DAY) {
            endOfDayRequester.requestFocus()
            vm.consumeFocus()
        } else {
            requesters[target]?.let {
                it.requestFocus()
                vm.consumeFocus()
            }
        }
    }

    // Derived so counts only recompose the screen when a number changes, never per keystroke.
    val priorityCount by remember { derivedStateOf { doneCount(vm.priorities.map { it.text to it.checked }) } }
    val scheduleCount by remember { derivedStateOf { doneCount(vm.schedule.map { it.text to it.done }) } }
    val progress by remember {
        derivedStateOf {
            val p = priorityCount
            val s = scheduleCount
            val total = (p?.second ?: 0) + (s?.second ?: 0)
            if (total == 0) null else "${(p?.first ?: 0) + (s?.first ?: 0)} of $total done"
        }
    }

    fun formatTime(hour: Int, minute: Int) = FlightLogFormat.formatTime(hour, minute, use24Hour = use24Hour)

    fun launchCalendar(eventTitle: String, description: String, startMillis: Long) {
        locks.allowExternalActivity()
        if (!sendToCalendar(context, eventTitle, description, startMillis)) {
            scope.launch { snackbar.showSnackbar("No calendar app found.") }
        }
    }

    val today = now.toLocalDate()
    // The block whose slot we're in right now: the last one that has already started today.
    val nowBlockId = if (vm.date == today) {
        val minuteOfDay = now.hour * 60 + now.minute
        vm.schedule.lastOrNull { it.hour * 60 + it.minute <= minuteOfDay }?.id
    } else {
        null
    }

    // Viewer mode reads like a finished plan: only rows that say something.
    val shownPriorities = if (isViewerMode) vm.priorities.filter { it.text.isNotBlank() } else vm.priorities
    val shownSchedule = if (isViewerMode) vm.schedule.filter { it.text.isNotBlank() } else vm.schedule
    val showNotes = !isViewerMode || vm.endOfDayNotes.isNotBlank()

    LinkDockHost(
        isViewerMode = isViewerMode,
        modifier = modifier
            .fillMaxSize()
            .padding(contentPadding)
            .consumeWindowInsets(contentPadding)
            .imePadding(),
    ) {
        Column(
            Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 8.dp),
        ) {
            NoteTitleField(
                value = vm.title,
                onValueChange = vm::updateTitle,
                titleStyle = vm.titleStyle,
                onTitleStyleChange = vm::updateTitleStyle,
                onDone = { vm.priorities.firstOrNull()?.let { requesters[it.id]?.requestFocus() } },
                readOnly = isViewerMode,
            )

            Spacer(Modifier.height(10.dp))
            DateRow(
                dateLabel = FlightLogFormat.formatDate(vm.date, today),
                progress = progress,
                onPickDate = { showDatePicker = true },
                enabled = !isViewerMode,
            )

            if (shownPriorities.isNotEmpty()) {
                SectionHeader(title = "Priorities", trailing = priorityCount?.let { "${it.first}/${it.second}" })
                PlannerCard {
                    shownPriorities.forEachIndexed { index, row ->
                        key(row.id) {
                            val requester = remember { FocusRequester() }
                            DisposableEffect(row.id) {
                                requesters[row.id] = requester
                                onDispose { requesters.remove(row.id) }
                            }
                            if (index > 0) RowDivider(start = RowLineHeight)
                            ChecklistRow(
                                row = row,
                                focusRequester = requester,
                                onEnter = { vm.onPriorityEnter(row.id) },
                                onBackspaceWhenEmpty = { vm.onPriorityBackspaceWhenEmpty(row.id) },
                                placeholder = if (index == 0 && !isViewerMode) "What matters most today?" else null,
                                isViewerMode = isViewerMode,
                            )
                        }
                    }
                    if (!isViewerMode) {
                        RowDivider()
                        CardFooterAction(label = "Add priority", onClick = vm::addPriority)
                    }
                }
            }

            if (shownSchedule.isNotEmpty()) {
                SectionHeader(title = "Schedule", trailing = scheduleCount?.let { "${it.first}/${it.second}" })
                PlannerCard {
                    shownSchedule.forEachIndexed { index, block ->
                        key(block.id) {
                            val requester = remember { FocusRequester() }
                            DisposableEffect(block.id) {
                                requesters[block.id] = requester
                                onDispose { requesters.remove(block.id) }
                            }
                            if (index > 0) RowDivider(start = timeColumnWidth(use24Hour))
                            ScheduleRow(
                                block = block,
                                timeLabel = formatTime(block.hour, block.minute),
                                timeColumnWidth = timeColumnWidth(use24Hour),
                                isNow = block.id == nowBlockId,
                                focusRequester = requester,
                                placeholder = if (index == 0 && !isViewerMode) "Plan a time block" else null,
                                onTimeClick = { editingBlockId = block.id },
                                onEnter = { vm.onBlockEnter(block.id) },
                                isViewerMode = isViewerMode,
                            )
                        }
                    }
                    if (!isViewerMode) {
                        RowDivider()
                        CardFooterAction(label = "Add time block", onClick = { showAddBlock = true })
                    }
                }
            }

            if (showNotes) {
                SectionHeader(title = "Notes")
                PlannerCard {
                    val contentColor = LocalContentColor.current
                    val notesStyle = MaterialTheme.typography.bodyLarge.copy(color = contentColor)
                    LinkTextField(
                        value = vm.endOfDayNotes,
                        onValueChange = { vm.endOfDayNotes = it },
                        readOnly = isViewerMode,
                        textStyle = notesStyle,
                        cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
                        keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
                        modifier = Modifier
                            .fillMaxWidth()
                            .focusRequester(endOfDayRequester)
                            .padding(horizontal = 16.dp, vertical = 14.dp),
                        decorationBox = { inner ->
                            Box(Modifier.fillMaxWidth()) {
                                if (vm.endOfDayNotes.isEmpty() && !isViewerMode) {
                                    Text(
                                        "Wins, reflections, carry-overs…",
                                        style = notesStyle.copy(color = contentColor.copy(alpha = 0.38f)),
                                    )
                                }
                                inner()
                            }
                        },
                    )
                }
            }

            if (isViewerMode && shownPriorities.isEmpty() && shownSchedule.isEmpty() && !showNotes) {
                Text(
                    "Nothing planned for this day yet.",
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(top = 28.dp, start = 4.dp),
                )
            }

            Spacer(Modifier.height(120.dp))
        }
    }

    if (showDatePicker && !isViewerMode) {
        FlightDatePickerDialog(
            initialUtcMillis = vm.dateUtcMillis(),
            onPick = { utcMillis ->
                vm.updateDateFromUtcMillis(utcMillis)
                showDatePicker = false
            },
            onDismiss = { showDatePicker = false },
        )
    }

    if (showAddBlock && !isViewerMode) {
        val suggested = remember { vm.nextSuggestedBlockTime() }
        AddBlockDialog(
            initialHour = suggested.first,
            initialMinute = suggested.second,
            isTaken = { h, m -> vm.isTimeTaken(h, m) },
            formatTime = ::formatTime,
            onConfirm = { h, m ->
                // addBlock jumps to the existing block when the slot is already used.
                vm.addBlock(h, m)
                showAddBlock = false
            },
            onDismiss = { showAddBlock = false },
        )
    }

    editingBlockId?.let { id ->
        val block = vm.schedule.firstOrNull { it.id == id }
        if (block == null || isViewerMode) {
            editingBlockId = null
        } else {
            EditBlockDialog(
                block = block,
                isTaken = { h, m -> vm.isTimeTaken(h, m, exceptId = id) },
                formatTime = ::formatTime,
                canRemove = vm.schedule.size > 1,
                onSave = { h, m ->
                    if (vm.updateBlockTime(id, h, m)) editingBlockId = null
                },
                onSendToCalendar = { h, m ->
                    // Moves the block too when that slot is free; a taken slot leaves it put.
                    vm.updateBlockTime(id, h, m)
                    editingBlockId = null
                    val blockText = LinkMarkup.readable(block.text).trim()
                    val eventTitle = blockText.ifBlank { vm.calendarTitle() }
                    val description = if (blockText.isNotBlank()) vm.title.trim() else ""
                    launchCalendar(eventTitle, description, vm.calendarStartMillis(h, m))
                },
                onRemove = {
                    vm.removeBlock(id)
                    editingBlockId = null
                },
                onDismiss = { editingBlockId = null },
            )
        }
    }
}

private fun timeColumnWidth(use24Hour: Boolean) = if (use24Hour) 72.dp else 96.dp

/** (done, filled) over rows that have text, or null when nothing is filled in yet. */
private fun doneCount(rows: List<Pair<String, Boolean>>): Pair<Int, Int>? {
    val filled = rows.filter { it.first.isNotBlank() }
    return if (filled.isEmpty()) null else filled.count { it.second } to filled.size
}

@Composable
private fun DateRow(
    dateLabel: String,
    progress: String?,
    onPickDate: () -> Unit,
    enabled: Boolean,
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Surface(
            onClick = onPickDate,
            enabled = enabled,
            shape = RoundedCornerShape(50),
            // Accent-tinted pill, like the Airlock's chips.
            color = MaterialTheme.colorScheme.primary.copy(alpha = 0.14f),
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.40f)),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.padding(horizontal = 14.dp, vertical = 9.dp),
            ) {
                OrbitIcon(OrbitGlyph.Calendar, contentDescription = null, size = 15.dp, tint = MaterialTheme.colorScheme.primary)
                Text(dateLabel, style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold)
            }
        }
        Spacer(Modifier.weight(1f))
        if (progress != null) {
            Text(
                progress,
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun SectionHeader(title: String, trailing: String? = null) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = 6.dp, end = 6.dp, top = 28.dp, bottom = 10.dp),
    ) {
        // Small-caps accent label, matching the Airlock's "ACCOUNTS" heading.
        Text(
            title.uppercase(),
            style = MaterialTheme.typography.labelMedium,
            fontWeight = FontWeight.SemiBold,
            letterSpacing = 1.2.sp,
            color = MaterialTheme.colorScheme.primary,
            modifier = Modifier.weight(1f),
        )
        if (trailing != null) {
            Text(
                trailing,
                style = MaterialTheme.typography.labelMedium.copy(fontFeatureSettings = "tnum"),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun PlannerCard(content: @Composable ColumnScope.() -> Unit) {
    Surface(
        shape = CardShape,
        color = MaterialTheme.colorScheme.surfaceContainerLow.copy(alpha = 0.85f),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(content = content)
    }
}

/** Hairline between rows, inset to start under the row's text rather than its checkbox/time. */
@Composable
private fun RowDivider(start: androidx.compose.ui.unit.Dp = 0.dp) {
    HorizontalDivider(
        color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f),
        modifier = Modifier.padding(start = start),
    )
}

@Composable
private fun CardFooterAction(label: String, onClick: () -> Unit) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .fillMaxWidth()
            .clickable(role = Role.Button, onClickLabel = label, onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 15.dp),
    ) {
        OrbitIcon(OrbitGlyph.Plus, contentDescription = null, size = 16.dp, tint = MaterialTheme.colorScheme.primary)
        Spacer(Modifier.width(12.dp))
        Text(label, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
    }
}

@Composable
private fun ScheduleRow(
    block: FlightBlockState,
    timeLabel: String,
    timeColumnWidth: androidx.compose.ui.unit.Dp,
    isNow: Boolean,
    focusRequester: FocusRequester,
    placeholder: String?,
    onTimeClick: () -> Unit,
    onEnter: () -> Unit,
    isViewerMode: Boolean,
) {
    val contentColor = LocalContentColor.current
    val accent = MaterialTheme.colorScheme.primary
    val hasText = block.text.isNotBlank()
    val timeColor = when {
        block.done -> contentColor.copy(alpha = 0.4f)
        isNow -> accent
        hasText -> contentColor.copy(alpha = 0.85f)
        else -> contentColor.copy(alpha = 0.45f)
    }
    val textStyle = MaterialTheme.typography.bodyLarge.copy(
        color = if (block.done) contentColor.copy(alpha = 0.5f) else contentColor,
        textDecoration = if (block.done) TextDecoration.LineThrough else null,
    )

    // No intrinsic measuring: the time sits in a fixed one-line box at the top, so long text just
    // grows the row downward and each keystroke measures the row once.
    Row(
        verticalAlignment = Alignment.Top,
        modifier = Modifier
            .fillMaxWidth()
            .then(
                if (isNow) {
                    Modifier.drawBehind {
                        val inset = 10.dp.toPx()
                        drawRoundRect(
                            color = accent,
                            // A little in from the card edge so it reads as part of the row.
                            topLeft = Offset(6.dp.toPx(), inset),
                            size = Size(3.dp.toPx(), (size.height - inset * 2).coerceAtLeast(0f)),
                            cornerRadius = CornerRadius(2.dp.toPx()),
                        )
                    }
                } else {
                    Modifier
                },
            ),
    ) {
        Box(
            contentAlignment = Alignment.CenterStart,
            modifier = Modifier
                .width(timeColumnWidth)
                .height(RowLineHeight)
                .clickable(
                    enabled = !isViewerMode,
                    role = Role.Button,
                    onClickLabel = "Edit time $timeLabel",
                    onClick = onTimeClick,
                )
                .padding(start = 16.dp),
        ) {
            Text(
                text = timeLabel,
                style = MaterialTheme.typography.labelLarge.copy(fontFeatureSettings = "tnum"),
                fontWeight = if (isNow) FontWeight.SemiBold else FontWeight.Normal,
                color = timeColor,
                maxLines = 1,
            )
        }
        LinkTextField(
            value = block.text,
            onValueChange = { value ->
                if ('\n' in value) {
                    block.text = value.replace("\n", "")
                    onEnter()
                } else {
                    block.text = value
                }
            },
            // Wraps instead of scrolling sideways; Enter still starts the next block.
            singleLine = false,
            readOnly = isViewerMode,
            textStyle = textStyle,
            cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
            keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences, imeAction = ImeAction.Next),
            keyboardActions = KeyboardActions(onNext = { if (!isViewerMode) onEnter() }),
            modifier = Modifier
                .weight(1f)
                .padding(end = 4.dp)
                .focusRequester(focusRequester)
                .onPreviewKeyEvent { event ->
                    if (!isViewerMode && event.type == KeyEventType.KeyDown && (event.key == Key.Enter || event.key == Key.NumPadEnter)) {
                        onEnter()
                        true
                    } else {
                        false
                    }
                },
            decorationBox = { inner ->
                Box(Modifier.padding(vertical = 12.dp)) {
                    if (block.text.isEmpty() && placeholder != null) {
                        Text(placeholder, style = textStyle.copy(color = contentColor.copy(alpha = 0.35f)))
                    }
                    inner()
                }
            },
        )
        OrbitCheckbox(
            checked = block.done,
            // Ticking a block done stays available in viewer mode.
            onCheckedChange = { block.done = it },
            modifier = Modifier.alpha(if (hasText || block.done) 1f else 0.4f),
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun FlightDatePickerDialog(
    initialUtcMillis: Long,
    onPick: (Long) -> Unit,
    onDismiss: () -> Unit,
) {
    val state = rememberDatePickerState(initialSelectedDateMillis = initialUtcMillis)
    DatePickerDialog(
        onDismissRequest = onDismiss,
        confirmButton = {
            TextButton(
                onClick = { state.selectedDateMillis?.let(onPick) },
                enabled = state.selectedDateMillis != null,
            ) { Text("Done") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    ) {
        DatePicker(state = state)
    }
}

/** New block at a picked time; a slot that's already used turns "Add" into "Go to block". */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun AddBlockDialog(
    initialHour: Int,
    initialMinute: Int,
    isTaken: (hour: Int, minute: Int) -> Boolean,
    formatTime: (hour: Int, minute: Int) -> String,
    onConfirm: (hour: Int, minute: Int) -> Unit,
    onDismiss: () -> Unit,
) {
    val state = rememberTimePickerState(initialHour = initialHour, initialMinute = initialMinute)
    val taken = isTaken(state.hour, state.minute)
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = OrbitSurfaces.dialogColor(),
        title = { OrbitDialogTitle(title = "Add time block", glyph = OrbitGlyph.Calendar) },
        text = {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                TimePicker(state = state)
                TakenHint(visible = taken, label = "${formatTime(state.hour, state.minute)} already has a block.")
            }
        },
        confirmButton = {
            TextButton(onClick = { onConfirm(state.hour, state.minute) }) { Text(if (taken) "Go to block" else "Add") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    )
}

/** Retime, send to calendar or remove one block. Save is disabled on a slot another block uses. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun EditBlockDialog(
    block: FlightBlockState,
    isTaken: (hour: Int, minute: Int) -> Boolean,
    formatTime: (hour: Int, minute: Int) -> String,
    canRemove: Boolean,
    onSave: (hour: Int, minute: Int) -> Unit,
    onSendToCalendar: (hour: Int, minute: Int) -> Unit,
    onRemove: () -> Unit,
    onDismiss: () -> Unit,
) {
    val state = rememberTimePickerState(initialHour = block.hour, initialMinute = block.minute)
    val taken = isTaken(state.hour, state.minute)
    val subtitle = LinkMarkup.readable(block.text).trim().takeIf { it.isNotEmpty() }
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = OrbitSurfaces.dialogColor(),
        title = { OrbitDialogTitle(title = "Time block", glyph = OrbitGlyph.Calendar, subtitle = subtitle) },
        text = {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                TimePicker(state = state)
                TakenHint(visible = taken, label = "${formatTime(state.hour, state.minute)} already has a block.")
                Row(
                    horizontalArrangement = Arrangement.SpaceBetween,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    TextButton(onClick = { onSendToCalendar(state.hour, state.minute) }) {
                        Text("Send to calendar")
                    }
                    if (canRemove) {
                        TextButton(onClick = onRemove) {
                            Text("Remove", color = MaterialTheme.colorScheme.error)
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = { onSave(state.hour, state.minute) }, enabled = !taken) { Text("Save") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    )
}

@Composable
private fun TakenHint(visible: Boolean, label: String) {
    // Always laid out so the dialog doesn't jump as the picker passes over a used slot.
    Text(
        label,
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.error,
        modifier = Modifier
            .padding(top = 4.dp, bottom = 2.dp)
            .alpha(if (visible) 1f else 0f),
    )
}
