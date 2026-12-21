package com.example.orbitpad.ui.editor

import android.net.Uri
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.orbitpad.di.AppContainer
import com.example.orbitpad.domain.content.ResolvedTitleStyle
import com.example.orbitpad.domain.content.TitleStyle
import com.example.orbitpad.domain.content.TitleStyleCodec
import com.example.orbitpad.domain.model.HomeWallpaperPreset
import com.example.orbitpad.domain.model.Note
import com.example.orbitpad.ui.export.ExportBlock
import com.example.orbitpad.ui.export.ExportDoc
import com.example.orbitpad.ui.export.ExportFormat
import com.example.orbitpad.ui.navigation.EditorKey
import androidx.compose.ui.text.AnnotatedString
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.withLock
import kotlin.time.Duration.Companion.milliseconds

/** What an editor hands back for saving. */
data class EditorSnapshot(
    /** Template JSON document. */
    val content: String,
    /** Plain-text projection for snippets/search/export. */
    val body: String,
    /** Absolute paths of media files the content references (kept by garbage collection). */
    val media: Set<String> = emptySet(),
    /** Writes side files (e.g. encrypted ink) before the database row is updated. */
    val writeAttachments: (suspend () -> Unit)? = null,
    /**
     * True when the note has no content at all. Defaults to "no searchable text and no media";
     * editors whose content isn't fully reflected in [body] (e.g. Airlock secrets) override it.
     */
    val isEmpty: Boolean = body.isBlank() && media.isEmpty(),
    /** Forces [writeAttachments] and DB timestamp refresh even when JSON [content] is unchanged. */
    val needsAttachmentFlush: Boolean = false,
)

/** Implemented by editors that expose Undo/Redo in the top bar. */
interface HistoryEditor {
    val canUndo: Boolean
    val canRedo: Boolean
    fun undo()
    fun redo()
}

/**
 * Shared editor plumbing: loads the note, autosaves shortly after edits stop, saves once more
 * when the editor closes, and discards a brand-new note that was left completely empty.
 * Subclasses own their template's live state and convert it to/from JSON.
 */
abstract class NoteEditorViewModel(
    protected val c: AppContainer,
    val key: EditorKey,
) : ViewModel() {

    val noteId: Long get() = key.noteId

    var title by mutableStateOf("")
        private set

    var titleStyle by mutableStateOf(TitleStyle.Empty)
        private set

    /** True once content is loaded; the UI renders nothing before that. */
    var loaded by mutableStateOf(false)
        private set

    /** The note no longer exists (e.g. deleted elsewhere); the UI should close. */
    var missing by mutableStateOf(false)
        private set

    /** Whether the note is in read-only viewer mode. */
    var isViewerMode by mutableStateOf(false)
        private set

    fun toggleViewerMode() {
        isViewerMode = !isViewerMode
    }

    fun exitViewerMode() {
        isViewerMode = false
    }

    /** Live note row (favorite, wallpaper, profile...). */
    val note: StateFlow<Note?> = c.notes.observeNote(noteId)
        .stateIn(viewModelScope, SharingStarted.Eagerly, null)

    val defaultTitleStyle: StateFlow<TitleStyle> = c.settings.defaultTitleStyle
        .stateIn(viewModelScope, SharingStarted.Eagerly, TitleStyle.Empty)

    val resolvedTitleStyle: ResolvedTitleStyle
        get() = titleStyle.resolveWith(defaultTitleStyle.value)

    private data class SavedKey(
        val title: String,
        val titleStyle: TitleStyle,
        val content: String,
    )

    private var lastSaved: SavedKey? = null
    private val saveMutex = kotlinx.coroutines.sync.Mutex()
    @Volatile private var closing = false

    /** Restore editor state from the stored JSON. Called once, on the main thread. */
    protected abstract suspend fun loadContent(raw: String)

    /** Build the saveable form of the current state. Reads Compose state; main thread only. */
    protected abstract fun snapshot(): EditorSnapshot

    /** Any value that changes whenever the content changes (read inside snapshotFlow). */
    protected abstract fun changeFingerprint(): Any

    /** Live plain text for word/character counts. */
    abstract fun plainText(): String

    /** Formats this note can be exported to. */
    open val exportFormats: List<ExportFormat> = listOf(ExportFormat.ORBIT_NOTE, ExportFormat.PDF, ExportFormat.TXT, ExportFormat.MARKDOWN)

    /** The note flattened for export (TXT / Markdown / PDF). */
    open fun exportDoc(): ExportDoc = ExportDoc(
        title = title,
        blocks = listOf(ExportBlock.Text(AnnotatedString(plainText()))),
        titleStyle = resolvedTitleStyle,
    )

    fun setTags(tags: List<String>) = viewModelScope.launch {
        c.notes.setTags(noteId, tags)
    }

    fun setLocked(locked: Boolean) = viewModelScope.launch {
        if (locked) c.locks.markUnlocked(noteId) // stays open until you leave it
        c.notes.setLocked(noteId, locked)
    }

    init {
        // Dispatched (not immediate) so subclass properties are initialized before loadContent().
        viewModelScope.launch(Dispatchers.Main) {
            val stored = c.notes.getNote(noteId)
            if (stored == null) {
                missing = true
                return@launch
            }
            title = stored.title
            titleStyle = stored.titleStyle
            loadContent(stored.content)
            lastSaved = SavedKey(stored.title, stored.titleStyle, stored.content)
            loaded = true
            autosave()
        }
    }

    fun updateTitle(value: String) {
        title = value
    }

    fun updateTitleStyle(value: TitleStyle) {
        titleStyle = value
    }

    fun toggleFavorite() {
        val current = note.value ?: return
        viewModelScope.launch { c.notes.setFavorite(noteId, !current.isFavorite) }
    }

    fun setWallpaper(uri: Uri) = viewModelScope.launch {
        val path = c.noteMedia.importImage(noteId, uri) ?: return@launch
        c.notes.setWallpaper(noteId, path)
    }

    fun setWallpaperPreset(preset: HomeWallpaperPreset?) = viewModelScope.launch {
        c.notes.setWallpaper(noteId, preset?.key)
    }

    fun removeWallpaper() = viewModelScope.launch { c.notes.setWallpaper(noteId, null) }

    /** Delay after the last edit before autosaving; ink editors use a longer window to avoid IO while sketching. */
    protected open val autosaveDebounceMs: Long get() = 400L

    /** Variant of [snapshot] that distinguishes active autosave from closing the editor. */
    protected open fun snapshot(forClosing: Boolean): EditorSnapshot = snapshot()

    @OptIn(FlowPreview::class)
    private suspend fun autosave() {
        snapshotFlow { Triple(title, titleStyle, changeFingerprint()) }
            .drop(1)
            .debounce(autosaveDebounceMs.milliseconds)
            .collect { persist(title, titleStyle, snapshot(forClosing = false)) }
    }

    private suspend fun persist(title: String, titleStyle: TitleStyle, snapshot: EditorSnapshot, closingSave: Boolean = false) {
        saveMutex.withLock {
            // A debounce save already queued when the editor closes must not run after the final
            // snapshot has been captured and committed.
            if (closing && !closingSave) return@withLock
            val trimmedTitle = title.trim()
            val key = SavedKey(trimmedTitle, titleStyle, snapshot.content)
            if (!snapshot.needsAttachmentFlush && lastSaved == key) return
            snapshot.writeAttachments?.invoke()
            c.notes.updateContent(noteId, trimmedTitle, snapshot.body, snapshot.content, TitleStyleCodec.encode(titleStyle))
            lastSaved = key
        }
    }

    override fun onCleared() {
        closing = true
        if (!loaded) return
        // viewModelScope is already cancelled here, so finish on the app scope.
        val finalTitle = title
        val finalTitleStyle = titleStyle
        val finalSnapshot = snapshot(forClosing = true)
        val wallpaper = note.value?.wallpaperPath
        val emptyNewNote = key.isNew && finalTitle.isBlank() && finalTitleStyle.isEmpty && finalSnapshot.isEmpty && wallpaper == null

        c.applicationScope.launch {
            if (emptyNewNote) {
                saveMutex.withLock {
                    c.notes.softDelete(listOf(noteId))
                    c.notes.purgeDeleted(listOf(noteId))
                }
            } else {
                persist(finalTitle, finalTitleStyle, finalSnapshot, closingSave = true)
                c.noteMedia.collectGarbage(noteId, finalSnapshot.media + listOfNotNull(wallpaper))
            }
        }
    }
}
