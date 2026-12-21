package com.example.orbitpad.ui.editor

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.example.orbitpad.domain.content.CheckItem
import com.example.orbitpad.domain.content.newId

/** Live, editable checklist row (shared by Checklist notes and Standard Note checklists). */
class CheckRowState(
    val id: String = newId(),
    text: String = "",
    checked: Boolean = false,
    subItems: List<CheckItem> = emptyList(),
) {
    var text by mutableStateOf(text)
    var checked by mutableStateOf(checked)
    var collapsed by mutableStateOf(false)
    val subItems = mutableStateListOf<CheckRowState>().apply {
        addAll(subItems.map { from(it) })
    }

    fun toItem(): CheckItem = CheckItem(
        id = id,
        text = text,
        checked = checked,
        subItems = subItems.map { it.toItem() },
    )

    fun addSubItem(text: String = ""): CheckRowState {
        val child = CheckRowState(text = text)
        subItems.add(child)
        collapsed = false
        return child
    }

    fun removeSubItem(childId: String) {
        subItems.removeAll { it.id == childId }
    }

    companion object {
        fun from(item: CheckItem) = CheckRowState(
            id = item.id,
            text = item.text,
            checked = item.checked,
            subItems = item.subItems,
        )
    }
}

/** Where keyboard focus should go next (consumed by the UI once applied). */
data class FocusTarget(val blockId: String, val rowId: String? = null)
