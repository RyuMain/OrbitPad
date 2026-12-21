package com.example.orbitpad.ui.overview

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.orbitpad.di.AppContainer
import com.example.orbitpad.domain.content.NoteTags
import com.example.orbitpad.domain.model.Note
import com.example.orbitpad.domain.model.NoteTemplate
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

sealed interface OverviewEvent {
    /** A note was created from the template picker; the UI opens its editor. */
    data class NoteCreated(val noteId: Long, val template: NoteTemplate) : OverviewEvent
    /** Notes were soft-deleted; the UI offers Undo, then calls [OverviewViewModel.finalizeDelete]. */
    data class NotesDeleted(val ids: List<Long>) : OverviewEvent
}

class OverviewViewModel(private val c: AppContainer) : ViewModel() {

    private val _query = MutableStateFlow("")
    val query: StateFlow<String> = _query.asStateFlow()

    private val _events = Channel<OverviewEvent>(Channel.BUFFERED)
    val events: Flow<OverviewEvent> = _events.receiveAsFlow()

    /** Notes of the active profile, filtered by the search query. `null` while loading. */
    @OptIn(ExperimentalCoroutinesApi::class)
    val notes: StateFlow<List<Note>?> = c.settings.activeProfileId
        .filterNotNull()
        .flatMapLatest { c.notes.observeNotes(it) }
        .combine(_query.map { it.trim() }.distinctUntilChanged()) { notes, q ->
            if (q.isEmpty()) notes else notes.filter { it.matches(q) }
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    private val _selected = MutableStateFlow<Set<Long>>(emptySet())

    /**
     * Selected note ids, limited to notes currently visible. Search can hide a selected note,
     * and a hidden note must never be deleted by "Delete selected". Empty = not in select mode.
     */
    val selection: StateFlow<Set<Long>> = combine(_selected, notes) { selected, visible ->
        if (visible == null) emptySet() else selected intersect visible.mapTo(HashSet()) { it.id }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptySet())

    init {
        // Erase anything left soft-deleted if the app closed during an undo window.
        viewModelScope.launch { c.notes.purgeAllDeleted() }
        // Switching profiles exits select mode.
        viewModelScope.launch { c.settings.activeProfileId.collect { _selected.value = emptySet() } }
    }

    fun setQuery(query: String) {
        _query.value = query
    }

    fun toggleSelection(noteId: Long) {
        _selected.value = selection.value.let { if (noteId in it) it - noteId else it + noteId }
    }

    fun selectAll() {
        _selected.value = notes.value.orEmpty().mapTo(HashSet()) { it.id }
    }

    fun clearSelection() {
        _selected.value = emptySet()
    }

    /** Sealed notes are guarded by an unlock prompt in the UI before this is called. */
    fun deleteNote(noteId: Long) = softDelete(listOf(noteId))

    fun deleteSelected() {
        val ids = selection.value.toList()
        _selected.value = emptySet()
        softDelete(ids)
    }

    fun undoDelete(ids: List<Long>) = viewModelScope.launch { c.notes.restore(ids) }

    /** Called once the Undo window closes: the notes are erased for good. */
    fun finalizeDelete(ids: List<Long>) = viewModelScope.launch { c.notes.purgeDeleted(ids) }

    private fun softDelete(ids: List<Long>) {
        if (ids.isEmpty()) return
        viewModelScope.launch {
            c.notes.softDelete(ids)
            _events.send(OverviewEvent.NotesDeleted(ids))
        }
    }

    fun createNote(template: NoteTemplate) = viewModelScope.launch {
        val profileId = c.settings.activeProfileId.first() ?: return@launch
        val id = c.createNote(profileId, template)
        _events.send(OverviewEvent.NoteCreated(id, template))
    }

    fun setColor(noteId: Long, colorKey: String?) = viewModelScope.launch { c.notes.setColor(noteId, colorKey) }

    fun toggleFavorite(note: Note) = viewModelScope.launch { c.notes.setFavorite(note.id, !note.isFavorite) }

    fun setLocked(noteId: Long, locked: Boolean) = viewModelScope.launch { c.notes.setLocked(noteId, locked) }

    /** Hidden (locked / Airlock) notes match on title and template, so search can't leak secret bodies. */
    private fun Note.matches(q: String): Boolean {
        val words = q.trim().lowercase().split(Regex("\\s+")).filter { it.isNotEmpty() }
        if (words.isEmpty()) return true
        val tKeywords = template.searchableKeywords()
        return words.all { word ->
            val explicitTag = word.startsWith("#")
            val needle = if (explicitTag) NoteTags.normalize(word) else word
            if (needle.isBlank()) {
                !explicitTag
            } else if (explicitTag) {
                !isContentHidden && tags.any { it == needle }
            } else {
                title.lowercase().contains(needle) ||
                    tKeywords.contains(needle) ||
                    (!isContentHidden && (body.lowercase().contains(needle) || tags.any { it.contains(needle) }))
            }
        }
    }

    private fun NoteTemplate.searchableKeywords(): String = when (this) {
        NoteTemplate.STANDARD -> "standard note text ${name.lowercase()} ${displayName.lowercase()}"
        // "shopping"/"grocery" kept so the old name still finds these notes.
        NoteTemplate.CHECKLIST -> "checklist check list todo to-do packing shopping grocery ${name.lowercase()} ${displayName.lowercase()}"
        NoteTemplate.DRAWING -> "freehand drawing ink sketch canvas draw ${name.lowercase()} ${displayName.lowercase()}"
        NoteTemplate.AIRLOCK -> "airlock vault password passwords secret ${name.lowercase()} ${displayName.lowercase()}"
        NoteTemplate.FLIGHT_LOG -> "flight log journal logbook day planner daily agenda schedule calendar tasks todo ${name.lowercase()} ${displayName.lowercase()}"
        NoteTemplate.ANNOTATION -> "pdf photo annotation annotate document picture image ${name.lowercase()} ${displayName.lowercase()}"
        NoteTemplate.CODE -> "code snippet script programming developer ${name.lowercase()} ${displayName.lowercase()}"
        NoteTemplate.FLASH_CARDS -> "flash cards flashcards deck study quiz memorize vocabulary ${name.lowercase()} ${displayName.lowercase()}"
    }
}
