package com.example.orbitpad.ui.editor.annotation

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.example.orbitpad.domain.content.CommentData
import com.example.orbitpad.domain.content.NoteFont
import com.example.orbitpad.ui.components.OrbitGlyph
import com.example.orbitpad.ui.components.OrbitIcon
import com.example.orbitpad.ui.components.OrbitSurfaces
import com.example.orbitpad.ui.editor.TitleColorWheelPanel
import com.example.orbitpad.ui.editor.TitleTextColors
import com.example.orbitpad.ui.editor.titleFontFamily
import com.example.orbitpad.ui.ink.TabToggle
import com.example.orbitpad.ui.ink.ToolboxButton
import com.example.orbitpad.ui.ink.enabledTint
import com.example.orbitpad.ui.theme.NebulaPastel
import com.example.orbitpad.ui.theme.OrbitPadTheme

private val NotePaperColors = NebulaPastel.entries.map { it.label to it.color }

/** "Toolbox" pill while notes are the active tool; its swatch is a tiny sticky note. */
@Composable
internal fun NoteToolboxButton(
    style: NoteStyle,
    expanded: Boolean,
    onClick: () -> Unit,
    shadowElevation: Dp,
    contentPadding: PaddingValues,
) {
    val shape = RoundedCornerShape(4.dp)
    ToolboxButton(
        expanded = expanded,
        description = if (expanded) "Hide note toolbox" else "Show note toolbox",
        onClick = onClick,
        shadowElevation = shadowElevation,
        contentPadding = contentPadding,
    ) {
        Box(
            Modifier
                .size(14.dp)
                .clip(shape)
                .background(style.paper)
                .border(1.dp, MaterialTheme.colorScheme.outline, shape),
        )
        Spacer(Modifier.width(7.dp))
    }
}

/** Sticky note toolbox: font, note color and text color, for [selected] or for new notes. */
@Composable
internal fun NoteToolsPanel(
    style: NoteStyle,
    selected: CommentData?,
    onStyle: (style: NoteStyle, gesture: String?) -> Unit,
    onEdit: (CommentData) -> Unit,
    onDelete: (CommentData) -> Unit,
    onClose: () -> Unit,
    canUndo: Boolean,
    canRedo: Boolean,
    onUndo: () -> Unit,
    onRedo: () -> Unit,
    footer: @Composable () -> Unit,
) {
    var colorTab by rememberSaveable { mutableIntStateOf(0) }

    Surface(
        shape = OrbitSurfaces.PanelShape,
        color = OrbitSurfaces.panelColor(),
        border = OrbitSurfaces.panelBorder(),
        shadowElevation = 6.dp,
        modifier = Modifier
            .widthIn(max = 340.dp)
            .pointerInput(Unit) {},
    ) {
        Column(
            Modifier
                .verticalScroll(rememberScrollState())
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                // A small live copy of the note, so the style shows even if the panel covers the real one.
                Box(Modifier.weight(1f)) {
                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = style.paper,
                        contentColor = style.ink,
                        shadowElevation = 2.dp,
                    ) {
                        Text(
                            selected?.text ?: "New notes",
                            style = MaterialTheme.typography.labelMedium.copy(fontFamily = style.font.titleFontFamily()),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                        )
                    }
                }
                IconButton(onClick = onClose) {
                    OrbitIcon(OrbitGlyph.Close, contentDescription = "Close toolbox", size = 18.dp)
                }
            }
            Text(
                if (selected != null) "Changing this note." else "Changing new notes. Tap a note to change just that one.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )

            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier
                    .horizontalScroll(rememberScrollState())
                    .selectableGroup(),
            ) {
                NoteFont.entries.forEach { font ->
                    FontChip(font, selected = style.font == font) { onStyle(style.copy(font = font), null) }
                }
            }

            TabToggle(selected = colorTab, labels = listOf("Note color", "Text color"), onSelect = { colorTab = it })
            key(colorTab, selected?.id) {
                if (colorTab == 0) {
                    TitleColorWheelPanel(
                        selectedArgb = style.paper.toArgb().toLong(),
                        presets = NotePaperColors,
                        isHighlight = false,
                        noneLabel = "Default",
                        onPick = { onStyle(style.copy(colorArgb = it?.toArgb()?.toLong()), "paper") },
                    )
                } else {
                    TitleColorWheelPanel(
                        selectedArgb = style.textColorArgb,
                        presets = TitleTextColors,
                        isHighlight = false,
                        noneLabel = "Auto",
                        noneCaption = "Matches the note",
                        onPick = { onStyle(style.copy(textColorArgb = it?.toArgb()?.toLong()), "ink") },
                    )
                }
            }

            Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = onUndo, enabled = canUndo) {
                    OrbitIcon(OrbitGlyph.Undo, contentDescription = "Undo", tint = enabledTint(canUndo))
                }
                IconButton(onClick = onRedo, enabled = canRedo) {
                    OrbitIcon(OrbitGlyph.Redo, contentDescription = "Redo", tint = enabledTint(canRedo))
                }
                Spacer(Modifier.weight(1f))
                if (selected != null) {
                    TextButton(onClick = { onEdit(selected) }) { Text("Edit text") }
                    IconButton(onClick = { onDelete(selected) }) {
                        OrbitIcon(OrbitGlyph.Trash, contentDescription = "Delete note", tint = MaterialTheme.colorScheme.error)
                    }
                }
            }

            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            footer()
        }
    }
}

@Preview(name = "Note toolbox")
@Composable
private fun PreviewNoteToolsPanel() {
    OrbitPadTheme(darkTheme = true) {
        NoteToolsPanel(
            style = NoteStyle(colorArgb = 0xFF2E6FD9, font = NoteFont.SERIF),
            selected = CommentData(x = 0f, y = 0f, text = "Check this figure"),
            onStyle = { _, _ -> },
            onEdit = {},
            onDelete = {},
            onClose = {},
            canUndo = true,
            canRedo = false,
            onUndo = {},
            onRedo = {},
            footer = { Text("Remove PDF", color = MaterialTheme.colorScheme.error) },
        )
    }
}

@Composable
private fun FontChip(font: NoteFont, selected: Boolean, onClick: () -> Unit) {
    val shape = RoundedCornerShape(12.dp)
    val scheme = MaterialTheme.colorScheme
    Surface(
        shape = shape,
        color = if (selected) scheme.primary.copy(alpha = 0.16f) else Color.Transparent,
        border = BorderStroke(1.dp, if (selected) scheme.primary else scheme.outlineVariant),
        modifier = Modifier
            .clip(shape)
            .selectable(selected = selected, role = Role.RadioButton, onClick = onClick),
    ) {
        Text(
            font.label,
            style = MaterialTheme.typography.labelLarge.copy(fontFamily = font.titleFontFamily()),
            color = if (selected) scheme.primary else scheme.onSurface,
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
        )
    }
}
