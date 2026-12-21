package com.example.orbitpad.ui.editor.annotation

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import android.net.Uri
import android.os.SystemClock
import android.text.Layout
import android.text.StaticLayout
import android.text.TextPaint
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.toArgb
import androidx.core.graphics.createBitmap
import androidx.ink.strokes.Stroke
import androidx.lifecycle.viewModelScope
import com.example.orbitpad.di.AppContainer
import com.example.orbitpad.domain.content.AnnotationCodec
import com.example.orbitpad.domain.content.AnnotationDoc
import com.example.orbitpad.domain.content.AnnotationLayers
import com.example.orbitpad.domain.content.AnnotationSource
import com.example.orbitpad.domain.content.CommentData
import com.example.orbitpad.domain.content.DrawingDoc
import com.example.orbitpad.domain.content.InkStrokeData
import com.example.orbitpad.domain.content.NoteFont
import com.example.orbitpad.domain.content.PageLayerData
import com.example.orbitpad.ui.editor.EditorSnapshot
import com.example.orbitpad.ui.editor.NoteEditorViewModel
import com.example.orbitpad.ui.ink.InkCodec
import com.example.orbitpad.ui.ink.InkEraser
import com.example.orbitpad.ui.ink.InkPalette
import com.example.orbitpad.ui.ink.InkThumbnails
import com.example.orbitpad.ui.ink.InkTools
import com.example.orbitpad.ui.ink.LiveEraserStroke
import com.example.orbitpad.ui.ink.SnapshotHistory
import com.example.orbitpad.ui.ink.isEraser
import com.example.orbitpad.ui.export.ExportBlock
import com.example.orbitpad.ui.export.ExportDoc
import com.example.orbitpad.ui.export.NoteExporter
import com.example.orbitpad.ui.navigation.EditorKey
import com.example.orbitpad.ui.theme.NebulaPastel
import com.example.orbitpad.ui.theme.Slate
import com.example.orbitpad.ui.theme.StarWhite
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.io.File
import java.util.IdentityHashMap

/** Ink and sticky notes for one page (immutable, so history snapshots are cheap). */
data class PageState(
    val strokes: List<Stroke> = emptyList(),
    val comments: List<CommentData> = emptyList(),
)

enum class AnnotationMode { SCROLL, DRAW, NOTE }

/** How a sticky note looks. */
data class NoteStyle(
    val colorArgb: Long? = null,
    val textColorArgb: Long? = null,
    val font: NoteFont = NoteFont.SANS,
) {
    val paper: Color get() = colorArgb?.let { Color(it.toInt()) } ?: NebulaPastel.Peach.color

    /** Unless a text color was picked, whichever of dark or light reads best on [paper]. */
    val ink: Color
        get() = textColorArgb?.let { Color(it.toInt()) } ?: if (paper.luminance() > 0.25f) Slate else StarWhite
}

val CommentData.style: NoteStyle get() = NoteStyle(colorArgb, textColorArgb, font)

private fun CommentData.withStyle(style: NoteStyle) =
    copy(colorArgb = style.colorArgb, textColorArgb = style.textColorArgb, font = style.font)

/**
 * PDF & Photo Annotation: an imported document rendered as pages, with per-page ink and
 * pinned sticky notes, undo/redo, and export to a flattened PDF.
 */
class AnnotationEditorViewModel(c: AppContainer, key: EditorKey) : NoteEditorViewModel(c, key) {

    /** Markup red by default: it reads on white paper and on photos alike. */
    val tools = InkTools(initialColor = InkPalette.swatches.first { it.name == "Stardust rose" }.color).apply {
        girth = 2f
    }

    var mode by mutableStateOf(AnnotationMode.SCROLL)
        private set

    /** The toolbox belongs to notes rather than ink. Scroll keeps whichever was used last. */
    var noteTools by mutableStateOf(false)
        private set

    /** The sticky note the toolbox is styling; null = it sets the look of new notes. */
    var selectedNoteId by mutableStateOf<String?>(null)

    private var newNoteStyle by mutableStateOf(NoteStyle())

    val selectedNote: CommentData?
        get() = selectedNoteId?.let { id -> pages.firstNotNullOfOrNull { p -> p.comments.firstOrNull { it.id == id } } }

    /** What the note toolbox shows and edits. */
    val activeNoteStyle: NoteStyle get() = selectedNote?.style ?: newNoteStyle

    fun selectMode(next: AnnotationMode) {
        mode = next
        when (next) {
            AnnotationMode.DRAW -> noteTools = false
            AnnotationMode.NOTE -> noteTools = true
            AnnotationMode.SCROLL -> Unit
        }
    }

    var doc by mutableStateOf(AnnotationDoc())
        private set
    var source by mutableStateOf<PageSource?>(null)
        private set
    var pages by mutableStateOf<List<PageState>>(emptyList())
        private set

    var activePageEraser by mutableStateOf<Pair<Int, LiveEraserStroke>?>(null)
        private set

    val history = SnapshotHistory<List<PageState>>(emptyList())

    var importing by mutableStateOf(false)
        private set
    var importError by mutableStateOf<String?>(null)
        private set
    var showRemoveDialog by mutableStateOf(false)

    val hasAnnotations: Boolean
        get() = pages.any { p -> p.strokes.any { !it.isEraser } || p.comments.isNotEmpty() }

    override val autosaveDebounceMs: Long get() = 1500L

    private var revision by mutableLongStateOf(0L)
    private var writtenRevision = 0L
    private var writtenThumbRevision = 0L
    private val encodedStrokeCache = IdentityHashMap<Stroke, InkStrokeData>()
    private val eraser = InkEraser()
    private var activeEraserPage: Int? = null
    private var workingPagesDuringErase: List<PageState>? = null

    // ── Load ─────────────────────────────────────────────────────────────────

    override suspend fun loadContent(raw: String) {
        val stored = AnnotationCodec.decodeDoc(raw)
        doc = stored
        revision = stored.revision
        writtenRevision = stored.revision
        writtenThumbRevision = stored.revision
        val file = stored.sourceFile?.let { c.noteMedia.fileFor(noteId, it) }
        if (file != null && file.exists()) {
            source = PageSource.open(file, isPdf = stored.source == AnnotationSource.PDF)
        }
        val layers = c.noteFiles.read(noteId, AnnotationDoc.LAYERS_FILE)
            ?.let { bytes -> withContext(Dispatchers.Default) { AnnotationCodec.decodeLayers(bytes) } }
            ?: AnnotationLayers()
        pages = withContext(Dispatchers.Default) {
            stored.pages.indices.map { i ->
                val layer = layers.pages.getOrNull(i) ?: PageLayerData()
                PageState(layer.strokes.mapNotNull(InkCodec::fromData), layer.comments)
            }
        }
        synchronized(encodedStrokeCache) { encodedStrokeCache.clear() }
        history.reset(pages)
    }

    suspend fun renderPage(index: Int, widthPx: Int): Bitmap? = source?.render(index, widthPx)

    suspend fun renderPageRegion(index: Int, pageWidthPx: Int, left: Int, top: Int, width: Int, height: Int): Bitmap? =
        source?.renderRegion(index, pageWidthPx, left, top, width, height)

    // ── Import & removal ─────────────────────────────────────────────────────

    fun import(uri: Uri, kind: AnnotationSource) = viewModelScope.launch {
        importing = true
        importError = null
        val name = if (kind == AnnotationSource.PDF) AnnotationDoc.PDF_FILE else AnnotationDoc.IMAGE_FILE
        val path = c.noteMedia.importFile(noteId, uri, name)
        val opened = path?.let { PageSource.open(File(it), isPdf = kind == AnnotationSource.PDF) }
        if (opened == null) {
            path?.let { File(it).delete() }
            importError = if (kind == AnnotationSource.PDF) {
                "That PDF couldn't be opened. Password-protected PDFs aren't supported."
            } else {
                "That image couldn't be opened."
            }
            importing = false
            return@launch
        }
        val oldSourceFile = doc.sourceFile
        source?.close()
        source = opened
        if (oldSourceFile != null && oldSourceFile != name) {
            withContext(Dispatchers.IO) { c.noteMedia.fileFor(noteId, oldSourceFile).delete() }
        }
        doc = doc.copy(source = kind, sourceFile = name, pages = opened.pages)
        pages = opened.pages.map { PageState() }
        history.reset(pages)
        revision++
        importing = false
    }

    /** Removes the imported PDF or photo (plus its ink & sticky notes) so the user can pick another. */
    fun clearSource() {
        val oldSourceFile = doc.sourceFile
        source?.close()
        source = null
        mode = AnnotationMode.SCROLL
        noteTools = false
        selectedNoteId = null
        importError = null
        showRemoveDialog = false
        val nextRev = revision + 1
        doc = AnnotationDoc(revision = nextRev)
        pages = emptyList()
        synchronized(encodedStrokeCache) { encodedStrokeCache.clear() }
        history.reset(emptyList())
        revision = nextRev
        writtenThumbRevision = nextRev
        viewModelScope.launch(Dispatchers.IO) {
            oldSourceFile?.let { c.noteMedia.fileFor(noteId, it).delete() }
            c.noteFiles.delete(noteId, AnnotationDoc.LAYERS_FILE)
            c.noteFiles.delete(noteId, DrawingDoc.THUMB_DARK)
            c.noteFiles.delete(noteId, DrawingDoc.THUMB_LIGHT)
        }
    }

    // ── Editing ──────────────────────────────────────────────────────────────

    fun onStrokesFinished(page: Int, finished: List<Stroke>) =
        commit(pages.update(page) { it.copy(strokes = it.strokes + finished) })

    fun startErase() {
        eraser.cancel()
        activeEraserPage = null
        activePageEraser = null
        workingPagesDuringErase = pages
    }

    fun erase(page: Int, x: Float, y: Float, sizePx: Float) {
        val working = workingPagesDuringErase ?: pages
        if (activeEraserPage != page) {
            activeEraserPage?.let { prevPage ->
                val cur = working.getOrNull(prevPage)
                if (cur != null) {
                    val after = eraser.finish(cur.strokes)
                    if (after !== cur.strokes) {
                        val updated = working.update(prevPage) { it.copy(strokes = after) }
                        workingPagesDuringErase = updated
                        pages = updated
                    }
                }
            }
            activeEraserPage = page
            eraser.start(size = sizePx, hardness = tools.eraserHardness, opacity = tools.eraserOpacity)
        }
        val live = eraser.addPoint(x, y)
        activePageEraser = if (live != null) page to live else null
    }

    fun cancelErase() {
        eraser.cancel()
        activeEraserPage = null
        activePageEraser = null
        workingPagesDuringErase = null
        pages = history.current
    }

    fun endErase() {
        val page = activeEraserPage
        val working = workingPagesDuringErase ?: pages
        val finalPages = if (page != null) {
            val cur = working.getOrNull(page)
            if (cur != null) {
                val after = eraser.finish(cur.strokes)
                if (after !== cur.strokes) working.update(page) { it.copy(strokes = after) } else working
            } else {
                working
            }
        } else {
            working
        }
        eraser.cancel()
        activeEraserPage = null
        activePageEraser = null
        workingPagesDuringErase = null
        if (finalPages !== history.current) commit(finalPages)
    }

    fun addComment(page: Int, x: Float, y: Float, text: String) {
        if (text.isBlank()) return
        val note = CommentData(x = x, y = y, text = text.trim()).withStyle(newNoteStyle)
        commit(pages.update(page) { it.copy(comments = it.comments + note) })
        selectedNoteId = note.id
    }

    /** Puts a note at a new spot, possibly on another page. */
    fun moveComment(id: String, toPage: Int, x: Float, y: Float) {
        val moved = pages.firstNotNullOfOrNull { p -> p.comments.firstOrNull { it.id == id } }?.copy(x = x, y = y) ?: return
        commit(
            pages.mapIndexed { i, p ->
                val here = p.comments.any { it.id == id }
                when {
                    here && i == toPage -> p.copy(comments = p.comments.map { if (it.id == id) moved else it })
                    here -> p.copy(comments = p.comments.filterNot { it.id == id })
                    i == toPage -> p.copy(comments = p.comments + moved)
                    else -> p
                }
            },
        )
    }

    /**
     * Restyles the selected note, and new notes from here on. Rapid changes sharing [gesture]
     * (dragging across the color wheel) count as one undo step.
     */
    fun applyNoteStyle(style: NoteStyle, gesture: String? = null) {
        newNoteStyle = style
        val id = selectedNote?.id ?: return
        commit(
            pages.map { p ->
                if (p.comments.none { it.id == id }) p
                else p.copy(comments = p.comments.map { if (it.id == id) it.withStyle(style) else it })
            },
            coalesceKey = gesture?.let { "$it:$id" },
        )
    }

    fun updateComment(page: Int, id: String, text: String) {
        if (text.isBlank()) return deleteComment(page, id)
        commit(pages.update(page) { p -> p.copy(comments = p.comments.map { if (it.id == id) it.copy(text = text.trim()) else it }) })
    }

    fun deleteComment(page: Int, id: String) =
        commit(pages.update(page) { p -> p.copy(comments = p.comments.filterNot { it.id == id }) })

    fun undo() {
        lastCoalesceKey = null
        history.undo()?.let {
            pages = it
            revision++
        }
    }

    fun redo() {
        lastCoalesceKey = null
        history.redo()?.let {
            pages = it
            revision++
        }
    }

    fun jumpToHistory(targetIndex: Int) {
        lastCoalesceKey = null
        history.jumpTo(targetIndex)?.let {
            pages = it
            revision++
        }
    }

    /** Clears ink on every page (sticky notes stay). Undoable. */
    fun clearInk() {
        if (pages.any { it.strokes.isNotEmpty() }) commit(pages.map { it.copy(strokes = emptyList()) })
    }

    private var lastCoalesceKey: String? = null
    private var lastCommitAt = 0L

    private fun commit(next: List<PageState>, coalesceKey: String? = null) {
        val now = SystemClock.uptimeMillis()
        val sameGesture = coalesceKey != null && coalesceKey == lastCoalesceKey && now - lastCommitAt < COALESCE_MS
        pages = next
        if (sameGesture) history.replaceCurrent(next) else history.push(next)
        lastCoalesceKey = coalesceKey
        lastCommitAt = now
        revision++
    }

    private inline fun List<PageState>.update(index: Int, transform: (PageState) -> PageState): List<PageState> =
        mapIndexed { i, page -> if (i == index) transform(page) else page }

    // ── Persistence ──────────────────────────────────────────────────────────

    override fun changeFingerprint(): Any = revision

    override fun plainText(): String = pages.flatMap { it.comments }.joinToString("\n") { it.text }

    /** TXT/Markdown carry the sticky notes; PDF uses [exportPdf] (pages flattened with ink). */
    override fun exportDoc() = ExportDoc(
        title = title,
        blocks = pages.flatMapIndexed { i, page -> page.comments.map { ExportBlock.Field("Page ${i + 1}", it.text) } },
    )

    override fun snapshot(): EditorSnapshot = snapshot(forClosing = true)

    override fun snapshot(forClosing: Boolean): EditorSnapshot {
        val currentDoc = doc.copy(revision = revision)
        val currentPages = pages
        val rev = revision
        val media = buildSet {
            currentDoc.sourceFile?.let { add(c.noteMedia.fileFor(noteId, it).absolutePath) }
            if (currentDoc.sourceFile != null) {
                listOf(AnnotationDoc.LAYERS_FILE, DrawingDoc.THUMB_DARK, DrawingDoc.THUMB_LIGHT)
                    .forEach { add(c.noteFiles.file(noteId, it).absolutePath) }
            }
        }
        return EditorSnapshot(
            content = AnnotationCodec.encodeDoc(currentDoc),
            body = plainText(),
            media = media,
            needsAttachmentFlush = forClosing && currentDoc.sourceFile != null && writtenThumbRevision != rev,
            writeAttachments = { writeLayers(currentDoc, currentPages, rev, includeThumbnails = forClosing) },
        )
    }

    private suspend fun writeLayers(
        currentDoc: AnnotationDoc,
        currentPages: List<PageState>,
        rev: Long,
        includeThumbnails: Boolean,
    ) {
        if (currentDoc.sourceFile == null) {
            writtenRevision = rev
            writtenThumbRevision = rev
            return
        }
        val needLayers = rev != writtenRevision
        val needThumbs = includeThumbnails && rev != writtenThumbRevision
        if (!needLayers && !needThumbs) return

        if (needLayers) {
            val layers = withContext(Dispatchers.Default) {
                AnnotationLayers(
                    pages = currentPages.map { p ->
                        PageLayerData(InkCodec.encodeStrokes(p.strokes, encodedStrokeCache), p.comments)
                    },
                )
            }
            c.noteFiles.write(noteId, AnnotationDoc.LAYERS_FILE, AnnotationCodec.encodeLayers(layers))
            writtenRevision = rev
        }
        if (needThumbs) {
            renderThumbnail(currentDoc, currentPages.firstOrNull())?.let { png ->
                // Pages are white paper in both themes, so one image serves both variants.
                c.noteFiles.write(noteId, DrawingDoc.THUMB_DARK, png)
                c.noteFiles.write(noteId, DrawingDoc.THUMB_LIGHT, png)
            }
            writtenThumbRevision = rev
        }
    }

    /** First page + its ink, small. Uses its own PageSource so it can run after the editor closes. */
    private suspend fun renderThumbnail(currentDoc: AnnotationDoc, page: PageState?): ByteArray? {
        val file = c.noteMedia.fileFor(noteId, currentDoc.sourceFile ?: return null)
        val size = currentDoc.pages.firstOrNull() ?: return null
        val own = PageSource.open(file, isPdf = currentDoc.source == AnnotationSource.PDF) ?: return null
        return try {
            val base = own.render(0, THUMB_WIDTH) ?: return null
            withContext(Dispatchers.Default) {
                val bitmap = base.copy(Bitmap.Config.ARGB_8888, true)
                val canvas = Canvas(bitmap)
                val scale = THUMB_WIDTH / size.width
                val pageStrokes = page?.strokes.orEmpty()
                if (pageStrokes.any { it.isEraser }) {
                    val overlay = createBitmap(bitmap.width, bitmap.height)
                    val overlayCanvas = Canvas(overlay)
                    overlayCanvas.scale(scale, scale)
                    InkThumbnails.drawStrokes(overlayCanvas, pageStrokes, Slate, scale = scale)
                    canvas.drawBitmap(overlay, 0f, 0f, null)
                    overlay.recycle()
                } else {
                    canvas.scale(scale, scale)
                    InkThumbnails.drawStrokes(canvas, pageStrokes, Slate, scale = scale)
                }
                ByteArrayOutputStream().use { out ->
                    bitmap.compress(Bitmap.CompressFormat.PNG, 100, out)
                    bitmap.recycle()
                    out.toByteArray()
                }
            }
        } finally {
            own.close()
        }
    }

    // ── Export ───────────────────────────────────────────────────────────────

    /** Writes a flattened PDF (page + ink + sticky notes) to the cache and returns it. */
    suspend fun exportPdf(cacheDir: File): File? {
        val currentDoc = doc
        val currentPages = pages
        val file = c.noteMedia.fileFor(noteId, currentDoc.sourceFile ?: return null)
        val own = PageSource.open(file, isPdf = currentDoc.source == AnnotationSource.PDF) ?: return null
        val isPdf = currentDoc.source == AnnotationSource.PDF
        return try {
            val pdf = PdfDocument()
            try {
                currentDoc.pages.forEachIndexed { index, size ->
                    // PDFs keep their point size; images are fitted to a US Letter width.
                    val pointScale = if (isPdf) 1f else LETTER_WIDTH_PT / size.width
                    val widthPt = (size.width * pointScale).toInt().coerceAtLeast(1)
                    val heightPt = (size.height * pointScale).toInt().coerceAtLeast(1)
                    // 3 px per point = 216 dpi: crisp text when printed or zoomed in a PDF viewer.
                    val bitmap = own.render(index, (widthPt * 3).coerceAtMost(MAX_EXPORT_PX))
                    withContext(Dispatchers.Default) {
                        val page = pdf.startPage(PdfDocument.PageInfo.Builder(widthPt, heightPt, index + 1).create())
                        val canvas = page.canvas
                        bitmap?.let { canvas.drawBitmap(it, null, RectF(0f, 0f, widthPt.toFloat(), heightPt.toFloat()), Paint(Paint.FILTER_BITMAP_FLAG)) }
                        canvas.save()
                        canvas.scale(pointScale, pointScale)
                        val state = currentPages.getOrNull(index)
                        val pageStrokes = state?.strokes.orEmpty()
                        if (pageStrokes.any { it.isEraser }) {
                            // Match the page raster (≤ MAX_EXPORT_PX wide); never upscale a 4000px
                            // photo page to full size, which would allocate ~48 MB per page.
                            val overlayScale = (MAX_EXPORT_PX.toFloat() / size.width).coerceIn(0.1f, 3f)
                            val overlayW = (size.width * overlayScale).toInt().coerceAtLeast(1)
                            val overlayH = (size.height * overlayScale).toInt().coerceAtLeast(1)
                            val overlay = createBitmap(overlayW, overlayH)
                            val overlayCanvas = Canvas(overlay)
                            overlayCanvas.scale(overlayScale, overlayScale)
                            InkThumbnails.drawStrokes(overlayCanvas, pageStrokes, Slate, scale = overlayScale)
                            canvas.drawBitmap(overlay, null, RectF(0f, 0f, size.width, size.height), Paint(Paint.FILTER_BITMAP_FLAG))
                            overlay.recycle()
                        } else {
                            InkThumbnails.drawStrokes(canvas, pageStrokes, Slate, scale = pointScale)
                        }
                        state?.comments?.forEach { drawComment(canvas, it, size.width, size.height) }
                        canvas.restore()
                        pdf.finishPage(page)
                    }
                }
                withContext(Dispatchers.IO) {
                    val dir = File(cacheDir, "exports").apply { deleteRecursively(); mkdirs() }
                    File(dir, "${NoteExporter.safeName(title.ifBlank { "Annotated" })}.pdf").also { out -> out.outputStream().use { pdf.writeTo(it) } }
                }
            } finally {
                pdf.close()
            }
        } catch (_: Exception) {
            null
        } finally {
            own.close()
        }
    }

    private fun drawComment(canvas: Canvas, comment: CommentData, pageW: Float, pageH: Float) {
        val pad = pageW * 0.012f
        val boxW = pageW * 0.3f
        val textPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = comment.style.ink.toArgb()
            typeface = when (comment.font) {
                NoteFont.SANS -> Typeface.SANS_SERIF
                NoteFont.SERIF -> Typeface.SERIF
                NoteFont.MONO -> Typeface.MONOSPACE
                NoteFont.SCRIPT -> Typeface.create("cursive", Typeface.NORMAL)
                NoteFont.ELEGANT_LIGHT -> Typeface.create("sans-serif-light", Typeface.NORMAL)
                NoteFont.EXECUTIVE_MEDIUM -> Typeface.create("sans-serif-medium", Typeface.NORMAL)
                NoteFont.ACADEMIC_SERIF -> Typeface.SERIF
                NoteFont.SLAB_SERIF -> Typeface.create("sans-serif-slab", Typeface.NORMAL)
                NoteFont.CONDENSED -> Typeface.create("sans-serif-condensed", Typeface.NORMAL)
                NoteFont.CONDENSED_LIGHT -> Typeface.create("sans-serif-condensed-light", Typeface.NORMAL)
                NoteFont.CASUAL -> Typeface.create("casual", Typeface.NORMAL)
                NoteFont.ROUNDED -> Typeface.create("sans-serif-rounded", Typeface.NORMAL)
                NoteFont.SMALL_CAPS -> Typeface.create("sans-serif-smallcaps", Typeface.NORMAL)
                NoteFont.HEADLINE_BLACK -> Typeface.create("sans-serif-black", Typeface.BOLD)
                NoteFont.SERIF_MONO -> Typeface.create("serif-monospace", Typeface.NORMAL)
                NoteFont.VINTAGE_TYPEWRITER -> Typeface.MONOSPACE
                NoteFont.GOTHIC_CALLIGRAPHY -> Typeface.create("cursive", Typeface.NORMAL)
                NoteFont.MINIMALIST_THIN -> Typeface.create("sans-serif-thin", Typeface.NORMAL)
                NoteFont.SUBHEAD_SEMI -> Typeface.create("sans-serif-medium", Typeface.BOLD)
                NoteFont.JOURNAL_CURSIVE -> Typeface.create("cursive", Typeface.ITALIC)
                NoteFont.FORMAL_CORPORATE -> Typeface.create("sans-serif-black", Typeface.BOLD)
            }
            textSize = pageW * 0.022f
        }
        val layout = StaticLayout.Builder.obtain(comment.text, 0, comment.text.length, textPaint, (boxW - pad * 2).toInt().coerceAtLeast(1))
            .setAlignment(Layout.Alignment.ALIGN_NORMAL)
            .build()
        val boxH = layout.height + pad * 2
        val left = comment.x.coerceIn(0f, (pageW - boxW).coerceAtLeast(0f))
        val top = comment.y.coerceIn(0f, (pageH - boxH).coerceAtLeast(0f))
        val boxPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = comment.style.paper.toArgb() }
        canvas.drawRoundRect(RectF(left, top, left + boxW, top + boxH), pad, pad, boxPaint)
        canvas.save()
        canvas.translate(left + pad, top + pad)
        layout.draw(canvas)
        canvas.restore()
    }

    override fun onCleared() {
        super.onCleared()
        source?.close()
    }

    private companion object {
        const val THUMB_WIDTH = 480
        const val COALESCE_MS = 1000L
        const val LETTER_WIDTH_PT = 612f
        const val MAX_EXPORT_PX = 2400
    }
}
