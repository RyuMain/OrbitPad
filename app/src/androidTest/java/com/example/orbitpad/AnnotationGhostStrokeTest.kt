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
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipe
import androidx.lifecycle.viewModelScope
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.example.orbitpad.domain.content.AnnotationSource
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
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin
import kotlin.time.Duration.Companion.milliseconds

/**
 * Draw an outline, fill it in, erase it all, then pick the pen again: nothing may come back
 * on screen (a "ghost" of the first stroke used to reappear until the next stroke).
 */
@RunWith(AndroidJUnit4::class)
class AnnotationGhostStrokeTest {

    @get:Rule
    val composeRule = createComposeRule()

    private val app = InstrumentationRegistry.getInstrumentation().targetContext.applicationContext as OrbitPadApp
    private val c = app.container
    private var noteId = 0L
    private lateinit var vm: AnnotationEditorViewModel
    private var writeObserver: ObserverHandle? = null
    private val photo = File(app.cacheDir, "annotation-ghost-test.png")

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
        val bitmap = Bitmap.createBitmap(800, 1000, Bitmap.Config.ARGB_8888).apply { eraseColor(android.graphics.Color.WHITE) }
        photo.outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
        val profileId = c.profiles.observeProfiles().first().first().id
        noteId = c.notes.createNote(profileId, NoteTemplate.ANNOTATION, title = "annotation-ghost-test")
        vm = withContext(Dispatchers.Main) {
            AnnotationEditorViewModel(c, EditorKey(noteId, NoteTemplate.ANNOTATION.name, isNew = true))
        }
        val deadline = SystemClock.uptimeMillis() + 5_000L
        while (!vm.loaded) {
            delay(25.milliseconds)
            if (SystemClock.uptimeMillis() > deadline) fail("vm never loaded")
        }
        withContext(Dispatchers.Main) { vm.import(Uri.fromFile(photo), AnnotationSource.IMAGE) }.join()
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

    private fun screen(): Bitmap {
        composeRule.waitForIdle()
        SystemClock.sleep(600)
        return InstrumentationRegistry.getInstrumentation().uiAutomation.takeScreenshot()
    }

    /** Pixels inside [box] that differ noticeably between two screenshots. */
    private fun changed(a: Bitmap, b: Bitmap, box: android.graphics.Rect): Int {
        var n = 0
        for (y in box.top until box.bottom step 2) for (x in box.left until box.right step 2) {
            val p = a.getPixel(x, y)
            val q = b.getPixel(x, y)
            val d = Math.abs(android.graphics.Color.red(p) - android.graphics.Color.red(q)) +
                Math.abs(android.graphics.Color.green(p) - android.graphics.Color.green(q)) +
                Math.abs(android.graphics.Color.blue(p) - android.graphics.Color.blue(q))
            if (d > 60) n++
        }
        return n
    }

    /** Sends a stylus stroke with a palm landing, moving and lifting in the middle of it. */
    private fun penStrokeWithPalm(view: android.view.View, cx: Float, cy: Float) {
        val start = SystemClock.uptimeMillis()
        var t = start
        fun props(id: Int, tool: Int) = android.view.MotionEvent.PointerProperties().apply { this.id = id; toolType = tool }
        fun coords(x: Float, y: Float) = android.view.MotionEvent.PointerCoords().apply { this.x = x; this.y = y; pressure = 0.6f; size = 0.1f }
        val pen = props(0, android.view.MotionEvent.TOOL_TYPE_STYLUS)
        val palm = props(1, android.view.MotionEvent.TOOL_TYPE_FINGER)
        fun send(action: Int, penX: Float, palmY: Float?) {
            t += 16
            val p = if (palmY == null) arrayOf(pen) else arrayOf(pen, palm)
            val c = if (palmY == null) arrayOf(coords(penX, cy)) else arrayOf(coords(penX, cy), coords(cx + 150f, palmY))
            val ev = android.view.MotionEvent.obtain(start, t, action, p.size, p, c, 0, 0, 1f, 1f, 0, 0, android.view.InputDevice.SOURCE_STYLUS or android.view.InputDevice.SOURCE_TOUCHSCREEN, 0)
            InstrumentationRegistry.getInstrumentation().runOnMainSync { view.dispatchTouchEvent(ev) }
            ev.recycle()
        }
        val pointer1 = 1 shl android.view.MotionEvent.ACTION_POINTER_INDEX_SHIFT
        var x = cx - 150f
        send(android.view.MotionEvent.ACTION_DOWN, x, null)
        repeat(6) { x += 10f; send(android.view.MotionEvent.ACTION_MOVE, x, null) }
        send(android.view.MotionEvent.ACTION_POINTER_DOWN or pointer1, x, cy + 250f)
        repeat(10) { i -> x += 10f; send(android.view.MotionEvent.ACTION_MOVE, x, cy + 250f + i * 25f) }
        send(android.view.MotionEvent.ACTION_POINTER_UP or pointer1, x, cy + 500f)
        repeat(6) { x += 10f; send(android.view.MotionEvent.ACTION_MOVE, x, null) }
        send(android.view.MotionEvent.ACTION_UP, x, null)
    }

    @Test
    fun aRestingPalmNeitherCancelsThePenNorDrawsNorZooms() {
        lateinit var view: android.view.View
        composeRule.setContent {
            view = androidx.compose.ui.platform.LocalView.current
            OrbitPadTheme(darkTheme = true) { AnnotationEditor(vm, PaddingValues()) }
        }
        composeRule.onNodeWithText("Draw").performClick()
        var cx = 0f
        var cy = 0f
        composeRule.onRoot().performTouchInput { cx = centerX; cy = centerY }
        penStrokeWithPalm(view, cx, cy)
        composeRule.waitForIdle()
        SystemClock.sleep(400)
        val strokes = composeRule.runOnIdle { vm.pages[0].strokes }
        assertEquals("one pen stroke, no palm stroke", 1, strokes.size)
        // The pen stroke spans the full drag, so it wasn't cut short by the palm.
        val box = strokes.single().shape.computeBoundingBox()!!
        assertTrue("stroke width ${box.width}", box.width > 100f)
        composeRule.onNodeWithText("100%", substring = true).assertExists()
    }

    @Test
    fun erasedStrokesDoNotReappearWhenThePenComesBack() {
        composeRule.setContent { OrbitPadTheme(darkTheme = true) { AnnotationEditor(vm, PaddingValues()) } }
        composeRule.onNodeWithText("Draw").performClick()
        composeRule.runOnIdle { vm.tools.eraser = false }

        var cx = 0f
        var cy = 0f
        val r = 160f
        composeRule.onRoot().performTouchInput { cx = centerX; cy = centerY }
        val box = android.graphics.Rect((cx - r - 60).toInt(), (cy - r - 60).toInt(), (cx + r + 60).toInt(), (cy + r + 60).toInt())
        val blank = screen()

        // Outline.
        composeRule.onRoot().performTouchInput {
            down(Offset(cx + r, cy))
            for (i in 1..40) {
                val a = 2 * PI * i / 40
                moveTo(Offset(cx + r * cos(a).toFloat(), cy + r * sin(a).toFloat()))
            }
            up()
        }
        composeRule.waitForIdle()
        SystemClock.sleep(400)
        // Fill it in.
        composeRule.onRoot().performTouchInput {
            down(Offset(cx - r * 0.7f, cy - r * 0.6f))
            var y = cy - r * 0.6f
            var left = false
            while (y < cy + r * 0.6f) {
                moveTo(Offset(if (left) cx - r * 0.7f else cx + r * 0.7f, y))
                y += 24f
                left = !left
            }
            up()
        }
        composeRule.waitForIdle()
        SystemClock.sleep(400)
        assertEquals(2, composeRule.runOnIdle { vm.pages[0].strokes.size })
        assertTrue("drawing visible", changed(blank, screen(), box) > 200)

        // Erase everything.
        composeRule.runOnIdle {
            vm.tools.eraserSize = 60f
            vm.tools.eraserHardness = 1f
            vm.tools.eraser = true
        }
        composeRule.onRoot().performTouchInput {
            down(Offset(cx - r - 40, cy - r - 40))
            var y = cy - r - 40
            var left = false
            while (y < cy + r + 40) {
                moveTo(Offset(if (left) cx - r - 40 else cx + r + 40, y))
                y += 12f
                moveTo(Offset(if (left) cx - r - 40 else cx + r + 40, y))
                left = !left
            }
            up()
        }
        composeRule.waitForIdle()
        val erased = changed(blank, screen(), box)

        // Back to the pen.
        composeRule.runOnIdle { vm.tools.eraser = false }
        val afterPen = changed(blank, screen(), box)
        assertTrue("erased leftovers=$erased", erased < 40)
        assertTrue("ghost after pen: $afterPen changed pixels (erased=$erased)", afterPen < 40)

        // The pen still draws after coming back from the eraser...
        val before = composeRule.runOnIdle { vm.pages[0].strokes.size }
        composeRule.onRoot().performTouchInput { swipe(Offset(cx - r, cy), Offset(cx + r, cy), 300) }
        composeRule.waitForIdle()
        SystemClock.sleep(400)
        assertEquals(before + 1, composeRule.runOnIdle { vm.pages[0].strokes.size })

        // ...and Scroll and Note modes never draw, even though the pen layer stays mounted.
        composeRule.onNodeWithText("Scroll").performClick()
        composeRule.onRoot().performTouchInput { swipe(Offset(cx - r, cy + 40), Offset(cx + r, cy + 40), 300) }
        composeRule.onNodeWithText("Note").performClick()
        composeRule.onRoot().performTouchInput { swipe(Offset(cx - r, cy + 80), Offset(cx + r, cy + 80), 300) }
        composeRule.waitForIdle()
        SystemClock.sleep(400)
        assertEquals(before + 1, composeRule.runOnIdle { vm.pages[0].strokes.size })

        // Back in Draw (pen -> scroll -> note -> draw), drawing works again.
        composeRule.onNodeWithText("Draw").performClick()
        composeRule.onRoot().performTouchInput { swipe(Offset(cx - r, cy - 80), Offset(cx + r, cy - 80), 300) }
        composeRule.waitForIdle()
        SystemClock.sleep(400)
        assertEquals(before + 2, composeRule.runOnIdle { vm.pages[0].strokes.size })
    }
}
