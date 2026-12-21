package com.example.orbitpad

import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import androidx.compose.runtime.snapshots.ObserverHandle
import androidx.compose.runtime.snapshots.Snapshot
import org.junit.Before
import android.util.Log
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.font.FontWeight
import androidx.lifecycle.viewModelScope
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.example.orbitpad.domain.content.NoteContentCodec
import com.example.orbitpad.domain.model.NoteTemplate
import com.example.orbitpad.ui.editor.standard.ChecklistEditorBlock
import com.example.orbitpad.ui.editor.standard.StandardEditorViewModel
import com.example.orbitpad.ui.editor.standard.TextEditorBlock
import com.example.orbitpad.ui.navigation.EditorKey
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withContext
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test
import org.junit.runner.RunWith
import kotlin.random.Random

/**
 * Drives the real Standard Note editor (ViewModel + encrypted DB) through thousands of random
 * edits, checking structural invariants after every step and save/reload fidelity at the end.
 * Notes it creates are purged afterwards. Run with `am instrument` (not connectedAndroidTest,
 * which uninstalls the app and wipes local notes).
 */
@RunWith(AndroidJUnit4::class)
class StandardEditorStressTest {

    private val app = InstrumentationRegistry.getInstrumentation().targetContext.applicationContext as OrbitPadApp
    private val c = app.container
    private val created = mutableListOf<Long>()
    private val vms = mutableListOf<StandardEditorViewModel>()

    private var writeObserver: ObserverHandle? = null

    /**
     * Mirrors Compose's GlobalSnapshotManager, which only starts once a Compose UI exists: without
     * it, snapshotFlow-based autosave and undo history never see edits made outside a composition.
     */
    @Before
    fun startSnapshotNotifications() {
        val main = Handler(Looper.getMainLooper())
        var scheduled = false
        writeObserver = Snapshot.registerGlobalWriteObserver {
            if (!scheduled) {
                scheduled = true
                main.post {
                    scheduled = false
                    Snapshot.sendApplyNotifications()
                }
            }
        }
    }

    @After
    fun cleanUp() = runBlocking {
        writeObserver?.dispose()
        withContext(Dispatchers.Main) { vms.forEach { it.viewModelScope.cancel() } }
        if (created.isNotEmpty()) {
            c.notes.softDelete(created)
            c.notes.purgeDeleted(created)
        }
    }

    private suspend fun newNoteVm(): StandardEditorViewModel {
        val profileId = c.profiles.observeProfiles().first().first().id
        val id = c.notes.createNote(profileId, NoteTemplate.STANDARD, title = "stress")
        created += id
        return openVm(id)
    }

    private suspend fun openVm(id: Long): StandardEditorViewModel = withContext(Dispatchers.Main) {
        val vm = StandardEditorViewModel(c, EditorKey(id, NoteTemplate.STANDARD.name))
        vms += vm
        val start = SystemClock.uptimeMillis()
        while (!vm.loaded) {
            delay(10)
            if (SystemClock.uptimeMillis() - start > 10_000) fail("editor never loaded")
        }
        vm
    }

    private fun checkInvariants(vm: StandardEditorViewModel, step: Int, op: String) {
        val b = vm.blocks
        val where = "step $step after $op: ${b.map { it::class.simpleName }}"
        assertTrue("empty block list $where", b.isNotEmpty())
        assertTrue("must start with text $where", b.first() is TextEditorBlock)
        assertTrue("must end with text $where", b.last() is TextEditorBlock)
        for (i in 1 until b.size) {
            assertTrue("adjacent text blocks $where", !(b[i - 1] is TextEditorBlock && b[i] is TextEditorBlock))
        }
        assertEquals("duplicate ids $where", b.size, b.map { it.id }.toSet().size)
        b.filterIsInstance<ChecklistEditorBlock>().forEach {
            assertTrue("empty checklist $where", it.rows.isNotEmpty())
        }
    }

    private fun textBlocks(vm: StandardEditorViewModel) = vm.blocks.filterIsInstance<TextEditorBlock>()

    /** A random caret position that never splits a surrogate pair (a real cursor can't). */
    private fun Random.caret(text: String, from: Int = 0): Int {
        var i = nextInt(from, text.length + 1)
        if (i in 1 until text.length && text[i].isLowSurrogate() && text[i - 1].isHighSurrogate()) i--
        return i.coerceAtLeast(from)
    }

    @Test
    fun randomEditsKeepStructureAndSurviveReload() = runBlocking {
        val vm = newNoteVm()
        val rnd = Random(42)
        val words = listOf("orbit", "lunar", "comet", "nebula", "🚀", "naïve", "日本語", "", "\n", "a\nb")
        val ops = mutableMapOf<String, Int>()
        withContext(Dispatchers.Main) {
            repeat(STEPS) { step ->
                val op = when (rnd.nextInt(100)) {
                    in 0..34 -> "type"
                    in 35..44 -> "bold"
                    in 45..52 -> "checklist"
                    in 53..57 -> "divider"
                    in 58..60 -> "pagebreak"
                    in 61..68 -> "checkEnter"
                    in 69..73 -> "checkBackspace"
                    in 74..79 -> "remove"
                    in 80..87 -> "undo"
                    in 88..92 -> "redo"
                    in 93..96 -> "focus"
                    else -> "delete"
                }
                ops[op] = (ops[op] ?: 0) + 1
                try {
                    when (op) {
                        "type" -> {
                            val block = textBlocks(vm).random(rnd)
                            vm.activeTextBlockId = block.id
                            block.state.selection = TextRange(rnd.caret(block.state.annotatedString.text))
                            block.state.addTextAfterSelection(words.random(rnd) + " ")
                        }
                        "bold" -> {
                            val block = textBlocks(vm).random(rnd)
                            vm.activeTextBlockId = block.id
                            val text = block.state.annotatedString.text
                            val a = rnd.caret(text)
                            block.state.selection = TextRange(a, rnd.caret(text, a))
                            block.state.toggleSpanStyle(SpanStyle(fontWeight = FontWeight.Bold))
                        }
                        "checklist" -> {
                            val block = textBlocks(vm).random(rnd)
                            vm.activeTextBlockId = block.id
                            block.state.selection = TextRange(rnd.caret(block.state.annotatedString.text))
                            vm.insertChecklist()
                        }
                        "divider", "pagebreak" -> {
                            val block = textBlocks(vm).random(rnd)
                            vm.activeTextBlockId = block.id
                            block.state.selection = TextRange(rnd.caret(block.state.annotatedString.text))
                            if (op == "divider") vm.insertDivider() else vm.insertPageBreak()
                        }
                        "checkEnter" -> vm.blocks.filterIsInstance<ChecklistEditorBlock>().randomOrNull(rnd)?.let { cl ->
                            val row = cl.rows.random(rnd)
                            if (rnd.nextBoolean()) row.text = words.random(rnd)
                            vm.onChecklistEnter(cl.id, row.id)
                        }
                        "checkBackspace" -> vm.blocks.filterIsInstance<ChecklistEditorBlock>().randomOrNull(rnd)?.let { cl ->
                            val row = cl.rows.random(rnd)
                            row.text = ""
                            vm.onChecklistBackspaceWhenEmpty(cl.id, row.id)
                        }
                        "remove" -> vm.blocks.filter { it !is TextEditorBlock }.randomOrNull(rnd)?.let { vm.removeBlock(it.id) }
                        "undo" -> vm.undo()
                        "redo" -> vm.redo()
                        "focus" -> vm.focusEnd()
                        "delete" -> {
                            val block = textBlocks(vm).random(rnd)
                            val text = block.state.annotatedString.text
                            if (text.isNotEmpty()) {
                                val a = rnd.caret(text)
                                val b = rnd.caret(text, a)
                                if (b > a) block.state.removeTextRange(TextRange(a, b))
                            }
                        }
                    }
                } catch (t: Throwable) {
                    throw AssertionError("crash at step $step during $op: ${t.message}", t)
                }
                checkInvariants(vm, step, op)
                // Let the debounced history/autosave collectors run now and then.
                if (step % 25 == 0) delay(rnd.nextLong(0, 700))
            }
        }
        Log.i(TAG, "ops: $ops, final blocks=${vm.blocks.size}, chars=${vm.plainText().length}")

        // Save/reload fidelity: wait for autosave, reopen from the DB, compare.
        delay(1_500)
        val expectedText = withContext(Dispatchers.Main) { vm.plainText() }
        val expectedKinds = withContext(Dispatchers.Main) { vm.blocks.map { it::class.simpleName } }
        val reopened = openVm(created.last())
        withContext(Dispatchers.Main) {
            assertEquals("plain text after reload", expectedText, reopened.plainText())
            assertEquals("block kinds after reload", expectedKinds, reopened.blocks.map { it::class.simpleName })
        }
    }

    @Test
    fun undoRedoWalksBackToTheStartAndForwardToTheEnd() = runBlocking {
        val vm = newNoteVm()
        val states = mutableListOf<String>()
        withContext(Dispatchers.Main) {
            states += vm.plainText()
            repeat(12) { i ->
                val block = textBlocks(vm).last()
                vm.activeTextBlockId = block.id
                block.state.selection = TextRange(block.state.annotatedString.text.length)
                block.state.addTextAfterSelection("line$i ")
                if (i % 4 == 3) vm.insertChecklist()
                delay(700) // past the 500 ms history debounce
                states += vm.plainText()
            }
            repeat(12) { vm.undo() }
            assertEquals("undo to start", states.first(), vm.plainText())
            assertTrue(!vm.canUndo)
            repeat(12) { vm.redo() }
            assertEquals("redo to end", states.last(), vm.plainText())
            assertTrue(!vm.canRedo)
        }
    }

    @Test
    fun largeNoteStaysResponsive() = runBlocking {
        val vm = newNoteVm()
        val paragraph = "The quick brown fox jumps over the lazy dog near the lunar base. ".repeat(6)
        withContext(Dispatchers.Main) {
            val block = textBlocks(vm).first()
            vm.activeTextBlockId = block.id
            val t0 = SystemClock.uptimeMillis()
            repeat(LARGE_PARAGRAPHS) {
                block.state.selection = TextRange(block.state.annotatedString.text.length)
                block.state.addTextAfterSelection(paragraph + "\n")
                delay(8) // yield like real typing so the history collector can run
            }
            val typeMs = SystemClock.uptimeMillis() - t0
            // Sprinkle structure through the note.
            repeat(20) { i ->
                val tb = textBlocks(vm).last()
                vm.activeTextBlockId = tb.id
                tb.state.selection = TextRange(tb.state.annotatedString.text.length * (i % 3) / 3)
                if (i % 2 == 0) vm.insertChecklist() else vm.insertDivider()
            }
            val chars = vm.plainText().length

            // Cost of the hot paths that run on the main thread while editing.
            val tPlain = timeMs { repeat(20) { vm.plainText() } } / 20.0
            val tExport = timeMs { repeat(5) { vm.exportDoc() } } / 5.0
            val tHtml = timeMs { repeat(5) { textBlocks(vm).forEach { it.state.toHtml() } } } / 5.0
            val encoded = NoteContentCodec.encodeStandard(
                com.example.orbitpad.domain.content.StandardDoc(
                    blocks = textBlocks(vm).map { com.example.orbitpad.domain.content.TextBlock(it.id, it.state.toHtml()) },
                ),
            )
            val tDecode = timeMs { repeat(3) { NoteContentCodec.decodeStandard(encoded).blocks.forEach { b -> (b as? com.example.orbitpad.domain.content.TextBlock)?.let { com.mohamedrejeb.richeditor.model.RichTextState().setHtml(it.html) } } } } / 3.0
            val blocksBeforeUndo = vm.blocks.size
            val tUndo = timeMs { vm.undo() }
            assertTrue(
                "one undo after a long burst wiped the note (${vm.plainText().length} chars left)",
                vm.plainText().length > chars / 2,
            )
            Log.i(
                TAG,
                "blocks before undo=$blocksBeforeUndo after=${vm.blocks.size}",
            )
            Log.i(
                TAG,
                "large note: chars=$chars blocks=${vm.blocks.size} typing=${typeMs}ms " +
                    "plainText=${"%.1f".format(tPlain)}ms toHtml(all)=${"%.1f".format(tHtml)}ms export=${"%.1f".format(tExport)}ms " +
                    "decode+setHtml=${"%.1f".format(tDecode)}ms undo=${tUndo}ms json=${encoded.length / 1024}KB",
            )
            assertTrue("toHtml for all blocks took ${tHtml}ms", tHtml < 250)
        }
        delay(1_500)
        val reopened = openVm(created.last())
        withContext(Dispatchers.Main) {
            assertEquals(vm.plainText(), reopened.plainText())
        }
    }

    @Test
    fun keystrokeCostAtRealisticSizes() = runBlocking<Unit> {
        val vm = newNoteVm()
        val sentence = "Mission notes for the lunar base, with checklists and plans. "
        withContext(Dispatchers.Main) {
            val block = textBlocks(vm).first()
            vm.activeTextBlockId = block.id
            val report = StringBuilder()
            for (target in listOf(1_000, 5_000, 20_000, 60_000)) {
                while (block.state.annotatedString.text.length < target) {
                    block.state.selection = TextRange(block.state.annotatedString.text.length)
                    block.state.addTextAfterSelection(sentence.repeat(20) + "\n")
                }
                // 50 single-character inserts in the middle, like typing mid-document.
                val mid = block.state.annotatedString.text.length / 2
                val ms = timeMs {
                    repeat(50) { i ->
                        block.state.selection = TextRange(mid + i)
                        block.state.addTextAfterSelection("x")
                    }
                }
                report.append("${target / 1000}k=${"%.2f".format(ms / 50.0)}ms ")
            }
            Log.i(TAG, "per keystroke: $report")
        }
    }

    /**
     * Only runs with `-e prepareUiNote true`: leaves one ~25k-character note titled
     * "Stress test (safe to delete)" for measuring real typing frame times in the app UI.
     */
    @Test
    fun prepareLargeNoteForUiTiming() = runBlocking<Unit> {
        if (InstrumentationRegistry.getArguments().getString("prepareUiNote") != "true") return@runBlocking
        val vm = newNoteVm()
        created.remove(vm.noteId) // keep it for the UI pass
        withContext(Dispatchers.Main) {
            vm.updateTitle("Stress test (safe to delete)")
            val para = "Telemetry from the lunar relay arrived on schedule; the crew logged fuel, comms and docking checks. "
            repeat(12) { section ->
                val tb = textBlocks(vm).last()
                vm.activeTextBlockId = tb.id
                tb.state.selection = TextRange(tb.state.annotatedString.text.length)
                tb.state.addTextAfterSelection("Section ${section + 1}\n" + para.repeat(20) + "\n")
                tb.state.selection = TextRange(tb.state.annotatedString.text.length)
                if (section % 3 == 0) vm.insertChecklist() else vm.insertDivider()
                delay(50)
            }
        }
        delay(1_500) // autosave
        Log.i(TAG, "prepared UI note ${vm.noteId}: ${withContext(Dispatchers.Main) { vm.plainText().length }} chars")
    }

    private inline fun timeMs(block: () -> Unit): Long {
        val t = SystemClock.uptimeMillis()
        block()
        return SystemClock.uptimeMillis() - t
    }

    private companion object {
        const val TAG = "OrbitStress"
        const val STEPS = 1500
        const val LARGE_PARAGRAPHS = 400
    }
}
