package com.example.orbitpad.ui.ink

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue

/**
 * Linear undo/redo over immutable snapshots (up to [maxSize] steps).
 * Ink strokes are immutable, so a snapshot is just a list reference; nothing is copied.
 */
class SnapshotHistory<T>(initial: T, private val maxSize: Int = 60) {
    private val entries = mutableListOf(initial)
    private var index = 0

    var canUndo by mutableStateOf(false)
        private set
    var canRedo by mutableStateOf(false)
        private set

    var size by mutableIntStateOf(1)
        private set
    var currentIndex by mutableIntStateOf(0)
        private set

    val current: T get() = entries[index]

    fun reset(value: T) {
        entries.clear()
        entries += value
        index = 0
        refresh()
    }

    fun push(value: T) {
        while (entries.lastIndex > index) entries.removeAt(entries.lastIndex)
        entries += value
        while (entries.size > maxSize) entries.removeAt(0)
        index = entries.lastIndex
        refresh()
    }

    /** Updates the latest step in place, so a continuous change (a color drag) is one undo. */
    fun replaceCurrent(value: T) {
        entries[index] = value
    }

    fun jumpTo(targetIndex: Int): T? {
        if (entries.isEmpty()) return null
        index = targetIndex.coerceIn(0, entries.lastIndex)
        refresh()
        return entries[index]
    }

    fun undo(): T? {
        if (index == 0) return null
        index--
        refresh()
        return entries[index]
    }

    fun redo(): T? {
        if (index >= entries.lastIndex) return null
        index++
        refresh()
        return entries[index]
    }

    private fun refresh() {
        size = entries.size
        currentIndex = index
        canUndo = index > 0
        canRedo = index < entries.lastIndex
    }
}
