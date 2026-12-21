package com.example.orbitpad

import android.graphics.Bitmap
import android.net.Uri
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.runtime.snapshots.ObserverHandle
import androidx.compose.runtime.snapshots.Snapshot
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipe
import androidx.lifecycle.viewModelScope
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.example.orbitpad.domain.content.AnnotationSource
import com.example.orbitpad.domain.content.CommentData
import com.example.orbitpad.domain.content.NoteFont
import com.example.orbitpad.domain.model.NoteTemplate
import com.example.orbitpad.ui.editor.annotation.AnnotationEditor
import com.example.orbitpad.ui.editor.annotation.AnnotationEditorViewModel
import com.example.orbitpad.ui.navigation.EditorKey
import com.example.orbitpad.ui.theme.OrbitPadTheme
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withContext
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File
import kotlin.time.Duration.Companion.milliseconds

/** Dragging sticky notes and the note toolbox, on a throwaway photo note. */
@RunWith(AndroidJUnit4::class)
class AnnotationNotesTest {

    @get:Rule
    val composeRule = createComposeRule()

    private val app = InstrumentationRegistry.getInstrumentation().targetContext.applicationContext as OrbitPadApp
    private val c = app.container
    private var noteId = 0L
    private lateinit var vm: AnnotationEditorViewModel
    private var writeObserver: ObserverHandle? = null
    private val photo = File(app.cacheDir, "annotation-notes-test.png")

    @Before
    fun openPhotoNote() = runBlocking {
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
        val bitmap = Bitmap.createBitmap(800, 1000, Bitmap.Config.ARGB_8888)
        photo.outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
        val profileId = c.profiles.observeProfiles().first().first().id
        noteId = c.notes.createNote(profileId, NoteTemplate.ANNOTATION, title = "annotation-notes-test")
        vm = withContext(Dispatchers.Main) {
            AnnotationEditorViewModel(c, EditorKey(noteId, NoteTemplate.ANNOTATION.name, isNew = true))
        }
        val deadline = SystemClock.uptimeMillis() + 5_000L
        while (!vm.loaded) {
            delay(25.milliseconds)
            if (SystemClock.uptimeMillis() > deadline) fail("vm never loaded")
        }
        withContext(Dispatchers.Main) { vm.import(Uri.fromFile(photo), AnnotationSource.IMAGE) }.join()
        assertNotNull(vm.importError, vm.source)
        withContext(Dispatchers.Main) {
            vm.addComment(0, 100f, 100f, "Drag me")
            vm.selectedNoteId = null
        }
    }

    @After
    fun cleanUp() = runBlocking {
        writeObserver?.dispose()
        withContext(Dispatchers.Main) { vm.viewModelScope.cancel() }
        c.notes.softDelete(listOf(noteId))
        c.notes.purgeDeleted(listOf(noteId))
        photo.delete()
        Unit
    }

    private fun show() = composeRule.setContent {
        OrbitPadTheme(darkTheme = true) { AnnotationEditor(vm, PaddingValues()) }
    }

    private fun note(): CommentData = composeRule.runOnIdle { vm.pages[0].comments.single() }

    @Test
    fun noteModeDragsANoteRightAwayAndUndoPutsItBack() {
        show()
        composeRule.onNodeWithText("Note").performClick()
        composeRule.onNodeWithText("Drag me").performTouchInput { swipe(center, center + Offset(200f, 300f), 400) }

        val moved = note()
        assertTrue("x ${moved.x}", moved.x > 180f)
        assertTrue("y ${moved.y}", moved.y > 220f)
        composeRule.onAllNodesWithText("Edit note").assertCountEquals(0)

        composeRule.runOnIdle { vm.undo() }
        assertEquals(100f, note().x, 0.01f)
        assertEquals(100f, note().y, 0.01f)
    }

    @Test
    fun notesCannotBeDraggedOffThePage() {
        show()
        composeRule.onNodeWithText("Note").performClick()
        composeRule.onNodeWithText("Drag me").performTouchInput { swipe(center, center + Offset(-600f, -600f), 400) }
        assertEquals(0f, note().x, 0.01f)
        assertEquals(0f, note().y, 0.01f)
    }

    @Test
    fun scrollModeNeedsAHoldBeforeDragging() {
        show()
        composeRule.onNodeWithText("Drag me").performTouchInput { swipe(center, center + Offset(200f, 300f), 400) }
        assertEquals(100f, note().x, 0.01f)

        composeRule.onNodeWithText("Drag me").performTouchInput {
            down(center)
            advanceEventTime(900)
            repeat(10) { moveBy(Offset(20f, 30f)) }
            up()
        }
        assertTrue(note().x > 180f)
        composeRule.onAllNodesWithText("Edit note").assertCountEquals(0)
    }

    @Test
    fun tapStillOpensTheNoteForEditing() {
        show()
        composeRule.onNodeWithText("Drag me").performClick()
        composeRule.onNodeWithText("Edit note").assertIsDisplayed()
    }

    @Test
    fun toolboxFollowsDrawAndNoteAndStylesTheTappedNote() {
        show()
        composeRule.onNodeWithText("Draw").performClick()
        composeRule.onNodeWithContentDescription("Show drawing toolbox").performClick()
        composeRule.onNodeWithText("Brushes").assertIsDisplayed()

        composeRule.onNodeWithText("Note").performClick()
        composeRule.onAllNodesWithText("Brushes").assertCountEquals(0)
        composeRule.onNodeWithText("Note color").assertIsDisplayed()

        // Nothing selected: only new notes change.
        composeRule.onNodeWithText("Serif").performClick()
        assertEquals(NoteFont.SANS, note().font)
        assertEquals(NoteFont.SERIF, composeRule.runOnIdle { vm.activeNoteStyle.font })

        // Tapping a note with the toolbox open selects it instead of opening the editor.
        composeRule.onNodeWithText("Drag me").performClick()
        composeRule.onAllNodesWithText("Edit note").assertCountEquals(0)
        composeRule.onNodeWithText("Mono").performClick()
        assertEquals(NoteFont.MONO, note().font)
        assertNull(note().colorArgb)
        // A drag across the wheel recolors the note live, and is a single undo.
        composeRule.onNodeWithContentDescription("Color wheel").performTouchInput {
            swipe(center, center + Offset(width * 0.3f, 0f), 300)
        }
        assertNotNull(note().colorArgb)
        composeRule.runOnIdle { vm.undo() }
        assertNull(note().colorArgb)
        assertEquals(NoteFont.MONO, note().font)

        composeRule.onNodeWithText("Draw").performClick()
        composeRule.onNodeWithText("Brushes").assertIsDisplayed()
        composeRule.onAllNodesWithText("Note color").assertCountEquals(0)
    }
}
