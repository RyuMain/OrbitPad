package com.example.orbitpad

import android.graphics.Paint
import android.graphics.pdf.PdfDocument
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
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.pinch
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
import org.junit.Assert.fail
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File
import kotlin.time.Duration.Companion.milliseconds

/** Saves before/after-settle screenshots of a deep zoom into small PDF text, for a visual check. */
@RunWith(AndroidJUnit4::class)
class AnnotationPdfZoomTest {

    @get:Rule
    val composeRule = createComposeRule()

    private val app = InstrumentationRegistry.getInstrumentation().targetContext.applicationContext as OrbitPadApp
    private val c = app.container
    private var noteId = 0L
    private lateinit var vm: AnnotationEditorViewModel
    private var writeObserver: ObserverHandle? = null
    private val pdfFile = File(app.cacheDir, "annotation-zoom-test.pdf")

    @Before
    fun openPdfNote() = runBlocking {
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
        val pdf = PdfDocument()
        val page = pdf.startPage(PdfDocument.PageInfo.Builder(612, 792, 1).create())
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply { textSize = 6f }
        for (row in 0 until 120) for (col in 0 until 4) {
            page.canvas.drawText("Tiny line $row: quick brown fox", 10f + col * 150f, 12f + row * 6.4f, paint)
        }
        pdf.finishPage(page)
        pdfFile.outputStream().use { pdf.writeTo(it) }
        pdf.close()
        val profileId = c.profiles.observeProfiles().first().first().id
        noteId = c.notes.createNote(profileId, NoteTemplate.ANNOTATION, title = "annotation-zoom-test")
        vm = withContext(Dispatchers.Main) {
            AnnotationEditorViewModel(c, EditorKey(noteId, NoteTemplate.ANNOTATION.name, isNew = true))
        }
        val deadline = SystemClock.uptimeMillis() + 5_000L
        while (!vm.loaded) {
            delay(25.milliseconds)
            if (SystemClock.uptimeMillis() > deadline) fail("vm never loaded")
        }
        withContext(Dispatchers.Main) { vm.import(Uri.fromFile(pdfFile), AnnotationSource.PDF) }.join()
    }

    @After
    fun cleanUp() = runBlocking {
        writeObserver?.dispose()
        withContext(Dispatchers.Main) { vm.viewModelScope.cancel() }
        c.notes.softDelete(listOf(noteId))
        c.notes.purgeDeleted(listOf(noteId))
        pdfFile.delete()
        Unit
    }

    private fun save(name: String) {
        composeRule.waitForIdle()
        val shot = InstrumentationRegistry.getInstrumentation().uiAutomation.takeScreenshot()
        File(app.getExternalFilesDir(null), name).outputStream().use { shot.compress(android.graphics.Bitmap.CompressFormat.PNG, 100, it) }
    }

    @Test
    fun regionRenderDrawsThePage() = runBlocking {
        val region = vm.renderPageRegion(0, 5000, 100, 100, 400, 300)
        org.junit.Assert.assertNotNull(region)
        var dark = 0
        for (y in 0 until 300 step 3) for (x in 0 until 400 step 3) if (android.graphics.Color.red(region!!.getPixel(x, y)) < 128) dark++
        org.junit.Assert.assertTrue("dark=$dark", dark > 50)
    }

    @Test
    fun deepZoomSharpensAfterSettling() {
        composeRule.setContent { OrbitPadTheme(darkTheme = true) { AnnotationEditor(vm, PaddingValues()) } }
        composeRule.waitForIdle()
        SystemClock.sleep(800)
        repeat(3) {
            composeRule.onRoot().performTouchInput {
                pinch(
                    center + Offset(-20f, 0f), center + Offset(-300f, 0f),
                    center + Offset(20f, 0f), center + Offset(300f, 0f),
                    300,
                )
            }
            composeRule.waitForIdle()
        }
        composeRule.onNodeWithText("500%", substring = true).assertExists()
        save("zoom-soft.png")
        // The test clock is virtual: step past the settle delay, then let the render finish.
        composeRule.mainClock.advanceTimeBy(400)
        SystemClock.sleep(1000)
        composeRule.mainClock.advanceTimeBy(100)
        save("zoom-sharp.png")
    }
}
