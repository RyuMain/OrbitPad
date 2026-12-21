package com.example.orbitpad.ui.editor.drawing

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.ink.strokes.Stroke
import com.example.orbitpad.di.AppContainer
import com.example.orbitpad.domain.content.DrawingDoc
import com.example.orbitpad.domain.content.DrawingPaperStyle
import com.example.orbitpad.domain.content.InkContentCodec
import com.example.orbitpad.domain.content.InkStrokeData
import com.example.orbitpad.ui.editor.EditorSnapshot
import com.example.orbitpad.ui.editor.HistoryEditor
import com.example.orbitpad.ui.editor.NoteEditorViewModel
import com.example.orbitpad.ui.ink.InkCodec
import com.example.orbitpad.ui.ink.InkEraser
import com.example.orbitpad.ui.ink.InkThumbnails
import com.example.orbitpad.ui.ink.InkTools
import com.example.orbitpad.ui.ink.LiveEraserStroke
import com.example.orbitpad.ui.ink.SnapshotHistory
import com.example.orbitpad.ui.ink.isEraser
import com.example.orbitpad.ui.export.ExportBlock
import com.example.orbitpad.ui.export.ExportDoc
import com.example.orbitpad.ui.export.ExportFormat
import com.example.orbitpad.ui.navigation.EditorKey
import com.example.orbitpad.ui.theme.Slate
import com.example.orbitpad.ui.theme.StarWhite
import java.util.IdentityHashMap
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.IntSize
import androidx.lifecycle.viewModelScope
import com.example.orbitpad.ui.ink.ActiveShape
import com.example.orbitpad.ui.ink.InkFill
import com.example.orbitpad.ui.ink.InkRecents

/**
 * Freehand Drawing: an in-memory list of immutable Ink strokes with undo/redo. Strokes are
 * persisted as an encrypted file plus encrypted card thumbnails (one per theme).
 */
class DrawingEditorViewModel(c: AppContainer, key: EditorKey) : NoteEditorViewModel(c, key), HistoryEditor {

    val tools = InkTools()

    var strokes by mutableStateOf<List<Stroke>>(emptyList())
        private set

    /** Shape currently placed on the canvas in its move/resize box, not yet baked into [strokes]. */
    var activeShape by mutableStateOf<ActiveShape?>(null)
        private set

    var activeEraser by mutableStateOf<LiveEraserStroke?>(null)
        private set

    var paperStyle by mutableStateOf(DrawingPaperStyle.THEME)
        private set

    val history = SnapshotHistory<List<Stroke>>(emptyList())

    override val canUndo: Boolean get() = activeShape != null || history.canUndo
    override val canRedo: Boolean get() = activeShape == null && history.canRedo

    override val autosaveDebounceMs: Long get() = 1500L

    /** Bumped on every committed edit; drives autosave. */
    private var revision by mutableLongStateOf(0L)
    private var writtenRevision = 0L
    private var writtenThumbRevision = 0L
    private val encodedStrokeCache = IdentityHashMap<Stroke, InkStrokeData>()
    private val eraser = InkEraser()
    private var shapeThemeInk: Color = StarWhite
    private var shapeDensity: Float = 1f
    private var shapeZoom: Float = 1f

    override suspend fun loadContent(raw: String) {
        val doc = InkContentCodec.decodeDrawing(raw)
        revision = doc.revision
        writtenRevision = doc.revision
        writtenThumbRevision = doc.revision
        paperStyle = doc.paperStyle
        val loaded = c.noteFiles.read(noteId, DrawingDoc.STROKES_FILE)
            ?.let { bytes -> withContext(Dispatchers.Default) { InkCodec.decodeLayer(bytes) } }
            ?: emptyList()
        strokes = loaded
        activeShape = null
        activeEraser = null
        synchronized(encodedStrokeCache) { encodedStrokeCache.clear() }
        history.reset(loaded)
    }

    // ── Editing ──────────────────────────────────────────────────────────────

    fun syncShapeRenderEnv(themeInk: Color, density: Float, zoom: Float) {
        shapeThemeInk = themeInk
        shapeDensity = density.coerceAtLeast(0.5f)
        shapeZoom = zoom.coerceAtLeast(0.01f)
    }

    fun updateActiveShape(shape: ActiveShape?) {
        activeShape = shape
    }

    fun discardActiveShape() {
        activeShape = null
    }

    /** Bakes [activeShape] into [strokes] as regular ink strokes (one undo step). */
    fun commitActiveShape(
        themeInk: Color = shapeThemeInk,
        density: Float = shapeDensity,
        zoom: Float = shapeZoom,
    ) {
        val active = activeShape ?: return
        syncShapeRenderEnv(themeInk, density, zoom)
        activeShape = null
        val picked = tools.displayColor(shapeThemeInk)
        if (!tools.adaptive) InkRecents.remember(picked)
        val built = buildActiveShapeStrokes(active)
        if (built.isNotEmpty()) commit(strokes + built)
    }

    private fun buildActiveShapeStrokes(active: ActiveShape): List<Stroke> {
        val picked = tools.displayColor(shapeThemeInk)
        val color = picked.copy(alpha = picked.alpha * tools.opacity)
        val lineWidth = tools.girth * shapeDensity
        val cell = 1f / shapeZoom.coerceAtLeast(0.01f)
        return InkFill.shapeStrokes(
            shape = active.shape,
            x1 = active.x1,
            y1 = active.y1,
            x2 = active.x2,
            y2 = active.y2,
            color = color,
            lineWidth = lineWidth,
            filled = tools.shapeFilled,
            cell = cell,
        )
    }

    fun onStrokesFinished(finished: List<Stroke>) {
        if (activeShape != null) commitActiveShape()
        commit(strokes + finished)
    }

    /** Premade shape strokes (outline, plus fill when filled): one undo step. */
    fun addShape(shapeStrokes: List<Stroke>) {
        if (shapeStrokes.isNotEmpty()) commit(strokes + shapeStrokes)
    }

    /** Short status shown over the canvas (e.g. why a bucket tap didn't fill). */
    var canvasNotice by mutableStateOf<String?>(null)
        private set

    private var fillJob: Job? = null
    private var noticeJob: Job? = null

    /**
     * Paint bucket: fills the open area under [tap] (screen px) as the canvas looks right now
     * ([viewSize] px, drawn at `canvas * zoom + pan`). Computed off the main thread; one undo step.
     */
    fun fillAt(tap: Offset, viewSize: IntSize, zoom: Float, pan: Offset, themeInk: Color, color: Color) {
        if (fillJob?.isActive == true || viewSize.width <= 0 || viewSize.height <= 0) return
        if (activeShape != null) commitActiveShape(themeInk = themeInk, zoom = zoom)
        val base = strokes
        fillJob = viewModelScope.launch {
            val result = withContext(Dispatchers.Default) {
                InkFill.fillAt(base, themeInk, viewSize.width, viewSize.height, zoom, pan, tap, color)
            }
            when (result) {
                is InkFill.Result.Filled -> if (result.strokes.isNotEmpty()) commit(strokes + result.strokes)
                InkFill.Result.NothingToFill -> showNotice("Nothing to fill there")
                InkFill.Result.TooComplex -> showNotice("That area is too speckled to fill")
            }
        }
    }

    private fun showNotice(text: String) {
        noticeJob?.cancel()
        canvasNotice = text
        noticeJob = viewModelScope.launch {
            delay(2200)
            canvasNotice = null
        }
    }

    fun startErase(sizePx: Float) {
        if (activeShape != null) commitActiveShape()
        activeEraser = null
        eraser.start(
            size = sizePx,
            hardness = tools.eraserHardness,
            opacity = tools.eraserOpacity,
        )
    }

    /** Live erase while dragging; committed to history once when the drag ends. */
    fun erase(x: Float, y: Float) {
        activeEraser = eraser.addPoint(x, y)
    }

    fun cancelErase() {
        eraser.cancel()
        activeEraser = null
    }

    fun endErase() {
        val next = eraser.finish(strokes)
        activeEraser = null
        if (next !== strokes) commit(next)
    }

    override fun undo() {
        activeEraser = null
        if (activeShape != null) {
            activeShape = null
            return
        }
        history.undo()?.let {
            strokes = it
            revision++
        }
    }

    override fun redo() {
        activeEraser = null
        if (activeShape != null) return
        history.redo()?.let {
            strokes = it
            revision++
        }
    }

    fun jumpToHistory(targetIndex: Int) {
        activeEraser = null
        activeShape = null
        history.jumpTo(targetIndex)?.let {
            strokes = it
            revision++
        }
    }

    /**
     * Wipes the canvas (undoable). Not named `clear`: that shadows androidx ViewModel's internal
     * `clear()`, and a `vm::clear` reference then crashes the Kotlin IR backend.
     */
    fun clearCanvas() {
        activeEraser = null
        activeShape = null
        if (strokes.isNotEmpty()) commit(emptyList())
    }

    fun updatePaperStyle(style: DrawingPaperStyle) {
        paperStyle = style
    }

    private fun commit(next: List<Stroke>) {
        strokes = next
        history.push(next)
        revision++
    }

    // ── Persistence ──────────────────────────────────────────────────────────

    override fun changeFingerprint(): Any = revision to paperStyle

    override fun plainText(): String = ""

    /** A drawing has no text, so only PDF makes sense. */
    override val exportFormats = listOf(ExportFormat.ORBIT_NOTE, ExportFormat.PDF)

    override fun exportDoc(): ExportDoc {
        commitActiveShape()
        return ExportDoc(title, listOf(ExportBlock.Ink(strokes)))
    }

    override fun snapshot(): EditorSnapshot = snapshot(forClosing = true)

    override fun snapshot(forClosing: Boolean): EditorSnapshot {
        val pending = if (forClosing) activeShape?.let(::buildActiveShapeStrokes).orEmpty() else emptyList()
        val current = if (pending.isEmpty()) strokes else strokes + pending
        val hasVisibleStrokes = current.any { !it.isEraser }
        val rev = if (pending.isEmpty()) revision else revision + 1
        val style = paperStyle
        val media = if (!hasVisibleStrokes) {
            emptySet()
        } else {
            listOf(DrawingDoc.STROKES_FILE, DrawingDoc.THUMB_DARK, DrawingDoc.THUMB_LIGHT)
                .mapTo(HashSet()) { c.noteFiles.file(noteId, it).absolutePath }
        }
        return EditorSnapshot(
            content = InkContentCodec.encodeDrawing(
                DrawingDoc(
                    revision = rev,
                    strokeCount = current.count { !it.isEraser },
                    paperStyle = style,
                ),
            ),
            body = "",
            media = media,
            isEmpty = !hasVisibleStrokes && style == DrawingPaperStyle.THEME,
            needsAttachmentFlush = forClosing && hasVisibleStrokes && writtenThumbRevision != rev,
            writeAttachments = { writeInk(current, rev, includeThumbnails = forClosing) },
        )
    }

    private suspend fun writeInk(current: List<Stroke>, rev: Long, includeThumbnails: Boolean) {
        val needStrokes = rev != writtenRevision
        val needThumbs = includeThumbnails && current.isNotEmpty() && rev != writtenThumbRevision
        if (!needStrokes && !needThumbs) return

        if (current.isEmpty()) {
            listOf(DrawingDoc.STROKES_FILE, DrawingDoc.THUMB_DARK, DrawingDoc.THUMB_LIGHT).forEach { c.noteFiles.delete(noteId, it) }
            synchronized(encodedStrokeCache) { encodedStrokeCache.clear() }
            writtenRevision = rev
            writtenThumbRevision = rev
            return
        }

        if (needStrokes) {
            val encodedLayer = withContext(Dispatchers.Default) {
                InkCodec.encodeLayer(current, encodedStrokeCache)
            }
            c.noteFiles.write(noteId, DrawingDoc.STROKES_FILE, encodedLayer)
            writtenRevision = rev
        }
        if (needThumbs) {
            val thumbs = withContext(Dispatchers.Default) {
                InkThumbnails.renderPng(current, StarWhite) to InkThumbnails.renderPng(current, Slate)
            }
            thumbs.first?.let { c.noteFiles.write(noteId, DrawingDoc.THUMB_DARK, it) }
            thumbs.second?.let { c.noteFiles.write(noteId, DrawingDoc.THUMB_LIGHT, it) }
            writtenThumbRevision = rev
        }
    }
}
