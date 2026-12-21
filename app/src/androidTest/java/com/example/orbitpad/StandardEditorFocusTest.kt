package com.example.orbitpad

import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import androidx.compose.runtime.snapshots.ObserverHandle
import androidx.compose.runtime.snapshots.Snapshot
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextRange
import androidx.lifecycle.viewModelScope
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.example.orbitpad.domain.content.NoteAlignment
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
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class StandardEditorFocusTest {

    private val app = InstrumentationRegistry.getInstrumentation().targetContext.applicationContext as OrbitPadApp
    private val c = app.container
    private val created = mutableListOf<Long>()
    private val vms = mutableListOf<StandardEditorViewModel>()
    private var writeObserver: ObserverHandle? = null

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
        val id = c.notes.createNote(profileId, NoteTemplate.STANDARD, title = "focus-test")
        created += id
        return withContext(Dispatchers.Main) {
            val vm = StandardEditorViewModel(c, EditorKey(id, NoteTemplate.STANDARD.name))
            vms += vm
            val start = SystemClock.uptimeMillis()
            while (!vm.loaded) {
                delay(10)
                if (SystemClock.uptimeMillis() - start > 10_000) fail("editor never loaded")
            }
            vm
        }
    }

    @Test
    fun insertingMultipleChecklistsAndDeletingLastKeepsFocusBelowPrecedingLists() = runBlocking {
        val vm = newNoteVm()
        withContext(Dispatchers.Main) {
            val topText = vm.blocks.first() as TextEditorBlock
            vm.onTextBlockFocused(topText.id)
            topText.state.addTextAfterSelection("Hello lunar mission control")

            // Color part of text, highlight another part, and set Middle Out alignment.
            topText.state.selection = TextRange(0, 5)
            vm.setTextColor(Color(0xFF8E7CFF))
            topText.state.selection = TextRange(6, 11)
            vm.setHighlight(Color(0xFF8E7CFF).copy(alpha = 0.4f))
            vm.changeAlignment(NoteAlignment.CENTER)
            topText.state.selection = TextRange(topText.state.annotatedString.text.length)

            // Add checklist 1 and type
            vm.insertChecklist()
            assertTrue(vm.inChecklist)
            val cl1 = vm.blocks[1] as ChecklistEditorBlock
            cl1.rows[0].text = "First task"
            vm.onChecklistRowFocused(cl1.id, cl1.rows[0].id)

            // Add checklist 2 while focused inside checklist 1 -> must appear AFTER checklist 1
            vm.insertChecklist()
            assertEquals(4, vm.blocks.size)
            val cl2 = vm.blocks[2] as ChecklistEditorBlock
            cl2.rows[0].text = "Second task"
            vm.onChecklistRowFocused(cl2.id, cl2.rows[0].id)

            // Add checklist 3 while focused inside checklist 2 -> must appear AFTER checklist 2
            vm.insertChecklist()
            assertEquals(5, vm.blocks.size)
            val cl3 = vm.blocks[3] as ChecklistEditorBlock
            val trailingText = vm.blocks[4] as TextEditorBlock
            vm.onChecklistRowFocused(cl3.id, cl3.rows[0].id)

            // Backspace on empty checklist 3 -> must delete cl3 and focus trailingText below cl2, NOT cl2 or topText
            vm.onChecklistBackspaceWhenEmpty(cl3.id, cl3.rows[0].id)
            assertFalse(vm.inChecklist)
            assertEquals(4, vm.blocks.size)
            assertEquals(cl1.id, vm.blocks[1].id)
            assertEquals(cl2.id, vm.blocks[2].id)
            assertEquals(trailingText.id, vm.activeTextBlockId)
            assertEquals(trailingText.id, vm.pendingFocus?.blockId)
        }
    }

    @Test
    fun switchingChecklistToNumberedListConvertsInPlaceWithoutMutatingTextAbove() = runBlocking {
        val vm = newNoteVm()
        withContext(Dispatchers.Main) {
            val topText = vm.blocks.first() as TextEditorBlock
            vm.onTextBlockFocused(topText.id)
            topText.state.addTextAfterSelection("Colored and highlighted intro")
            // Leave selection mid-paragraph (simulating highlight step before adding checklists)
            topText.state.selection = TextRange(8, 11)
            vm.setHighlight(Color(0xFF4A90E2).copy(alpha = 0.4f))
            vm.changeAlignment(NoteAlignment.CENTER)
            topText.state.selection = TextRange(topText.state.annotatedString.text.length)

            vm.insertChecklist()
            val cl1 = vm.blocks[1] as ChecklistEditorBlock
            cl1.rows[0].text = "Checklist one"
            vm.onChecklistRowFocused(cl1.id, cl1.rows[0].id)

            vm.insertChecklist()
            val cl2 = vm.blocks[2] as ChecklistEditorBlock
            cl2.rows[0].text = "Swap me to numbered"
            vm.onChecklistRowFocused(cl2.id, cl2.rows[0].id)

            // Simulate stale mid-paragraph selection on topText just in case
            topText.state.selection = TextRange(10)

            // Convert checklist 2 to a numbered list
            vm.toggleNumberedList()

            assertFalse(vm.inChecklist)
            assertEquals("Colored and highlighted intro", topText.state.annotatedString.text)
            assertFalse("Top intro paragraph must not become a numbered list", topText.state.isOrderedList)

            // Checklist 1 remains intact; checklist 2 became a numbered list block right below it
            assertEquals(cl1.id, vm.blocks[1].id)
            val converted = vm.blocks[2] as TextEditorBlock
            assertTrue(converted.state.annotatedString.text.contains("Swap me to numbered"))
            assertTrue(converted.state.isOrderedList)
            assertEquals(converted.id, vm.activeTextBlockId)
            assertEquals(converted.id, vm.pendingFocus?.blockId)
        }
    }

    @Test
    fun deletingSandwichedChecklistInsertsNormalTextBlockInItsPlace() = runBlocking {
        val vm = newNoteVm()
        withContext(Dispatchers.Main) {
            val topText = vm.blocks.first() as TextEditorBlock
            vm.onTextBlockFocused(topText.id)
            topText.state.addTextAfterSelection("Header")
            topText.state.selection = TextRange(topText.state.annotatedString.text.length)

            vm.insertChecklist()
            val cl1 = vm.blocks[1] as ChecklistEditorBlock
            cl1.rows[0].text = "One"
            vm.onChecklistRowFocused(cl1.id, cl1.rows[0].id)

            vm.insertChecklist()
            val cl2 = vm.blocks[2] as ChecklistEditorBlock
            cl2.rows[0].text = "Two"
            vm.onChecklistRowFocused(cl2.id, cl2.rows[0].id)

            vm.insertChecklist()
            val cl3 = vm.blocks[3] as ChecklistEditorBlock
            cl3.rows[0].text = "Three"

            // Go back to cl2, clear it, and press backspace on empty row
            cl2.rows[0].text = ""
            vm.onChecklistRowFocused(cl2.id, cl2.rows[0].id)
            vm.onChecklistBackspaceWhenEmpty(cl2.id, cl2.rows[0].id)

            assertFalse(vm.inChecklist)
            assertTrue(vm.blocks[1] is ChecklistEditorBlock)
            assertTrue("Middle slot must become a TextEditorBlock", vm.blocks[2] is TextEditorBlock)
            assertTrue(vm.blocks[3] is ChecklistEditorBlock)
            assertEquals(vm.blocks[2].id, vm.activeTextBlockId)
            assertEquals(vm.blocks[2].id, vm.pendingFocus?.blockId)
        }
    }

    @Test
    fun richSpanToolsInChecklistDoNotMutateTopTextBlock() = runBlocking {
        val vm = newNoteVm()
        withContext(Dispatchers.Main) {
            val topText = vm.blocks.first() as TextEditorBlock
            vm.onTextBlockFocused(topText.id)
            topText.state.addTextAfterSelection("Plain text")
            topText.state.selection = TextRange(0, 5)

            val beforeHtml = topText.state.toHtml()
            topText.state.selection = TextRange(topText.state.annotatedString.text.length)

            vm.insertChecklist()
            val cl1 = vm.blocks[1] as ChecklistEditorBlock
            vm.onChecklistRowFocused(cl1.id, cl1.rows[0].id)
            topText.state.selection = TextRange(0, 5)

            vm.toggleBold()
            vm.toggleItalic()
            vm.toggleUnderline()
            vm.toggleStrikethrough()
            vm.setTextColor(Color.Red)
            vm.setHighlight(Color.Yellow)
            vm.insertLink("Plain", "https://example.com")

            assertEquals(beforeHtml, topText.state.toHtml())
        }
    }
}
