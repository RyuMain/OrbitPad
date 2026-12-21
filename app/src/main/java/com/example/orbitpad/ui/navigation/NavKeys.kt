package com.example.orbitpad.ui.navigation

import androidx.navigation3.runtime.NavKey
import kotlinx.serialization.Serializable

@Serializable
data object OverviewKey : NavKey

/**
 * Opens a note's editor. [template] is the NoteTemplate name (known when navigating, so the
 * right editor is picked without a database round-trip). [isNew] marks a note created just now:
 * if it's still empty when the user leaves, it is discarded instead of cluttering the grid.
 */
@Serializable
data class EditorKey(val noteId: Long, val template: String, val isNew: Boolean = false) : NavKey
