package com.example.orbitpad.ui.editor.standard

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.orbitpad.domain.content.NoteAlignment
import com.example.orbitpad.domain.content.NoteFont
import com.example.orbitpad.domain.content.StandardBackground
import com.example.orbitpad.domain.content.TitleStyle
import com.example.orbitpad.ui.components.OrbitDialogTitle
import com.example.orbitpad.ui.components.OrbitGlyph
import com.example.orbitpad.ui.components.OrbitIcon
import com.example.orbitpad.ui.components.OrbitSurfaces

data class DocumentFormatPreset(
    val id: String,
    val name: String,
    val subtitle: String,
    val description: String,
    val font: NoteFont,
    val alignment: NoteAlignment,
    val background: StandardBackground,
    val titleStyle: TitleStyle,
)

val BuiltInDocumentPresets = listOf(
    DocumentFormatPreset(
        id = "mla",
        name = "MLA Format",
        subtitle = "Academic Humanities & Literature",
        description = "Academic Serif font, left-aligned, standard academic styling for essays, papers, and literature.",
        font = NoteFont.ACADEMIC_SERIF,
        alignment = NoteAlignment.LEFT,
        background = StandardBackground.DEFAULT,
        titleStyle = TitleStyle(font = NoteFont.ACADEMIC_SERIF, bold = true),
    ),
    DocumentFormatPreset(
        id = "apa",
        name = "APA Format",
        subtitle = "Scientific & Social Sciences",
        description = "Clean Orbit Sans font, left-aligned, structured for scientific reports and research papers.",
        font = NoteFont.SANS,
        alignment = NoteAlignment.LEFT,
        background = StandardBackground.DEFAULT,
        titleStyle = TitleStyle(font = NoteFont.SANS, bold = true),
    ),
    DocumentFormatPreset(
        id = "chicago",
        name = "Chicago / Turabian",
        subtitle = "History, Arts & Humanities",
        description = "Classic Serif font, formal underlined title, traditional academic publishing style.",
        font = NoteFont.SERIF,
        alignment = NoteAlignment.LEFT,
        background = StandardBackground.DEFAULT,
        titleStyle = TitleStyle(font = NoteFont.SERIF, bold = true, underline = true),
    ),
    DocumentFormatPreset(
        id = "executive",
        name = "Executive Memo",
        subtitle = "Corporate & Business Management",
        description = "Executive Medium font, bold corporate title, clean business briefing style.",
        font = NoteFont.EXECUTIVE_MEDIUM,
        alignment = NoteAlignment.LEFT,
        background = StandardBackground.DEFAULT,
        titleStyle = TitleStyle(font = NoteFont.FORMAL_CORPORATE, bold = true, textColorArgb = 0xFF4A90E2L),
    ),
    DocumentFormatPreset(
        id = "study_outline",
        name = "Study & Lecture Outline",
        subtitle = "Students & Exam Revision",
        description = "College-ruled background with Orbit Sans font, violet title for neat course notes and study guides.",
        font = NoteFont.SANS,
        alignment = NoteAlignment.LEFT,
        background = StandardBackground.COLLEGE_RULED,
        titleStyle = TitleStyle(font = NoteFont.ROUNDED, bold = true, textColorArgb = 0xFF8E7CFFL),
    ),
    DocumentFormatPreset(
        id = "technical",
        name = "Technical Report",
        subtitle = "STEM, Software & Engineering",
        description = "Monospace code font, tech teal title accent, structured for engineering and code documentation.",
        font = NoteFont.SERIF_MONO,
        alignment = NoteAlignment.LEFT,
        background = StandardBackground.DEFAULT,
        titleStyle = TitleStyle(font = NoteFont.MONO, bold = true, textColorArgb = 0xFF2FB38AL),
    ),
    DocumentFormatPreset(
        id = "legal",
        name = "Legal Brief",
        subtitle = "Formal Law & Administration",
        description = "Slab Serif font, bold underlined header, formal presentation for legal & administrative notes.",
        font = NoteFont.SLAB_SERIF,
        alignment = NoteAlignment.LEFT,
        background = StandardBackground.DEFAULT,
        titleStyle = TitleStyle(font = NoteFont.SLAB_SERIF, bold = true, underline = true),
    ),
    DocumentFormatPreset(
        id = "editorial",
        name = "Editorial Journal",
        subtitle = "Articles, Essays & Creative Writing",
        description = "Editorial Light font, elegant headline accent, clean magazine article layout.",
        font = NoteFont.CONDENSED_LIGHT,
        alignment = NoteAlignment.LEFT,
        background = StandardBackground.DEFAULT,
        titleStyle = TitleStyle(font = NoteFont.CONDENSED, bold = true, textColorArgb = 0xFFE07A3FL),
    ),
)

@Composable
fun DocumentFormattingDialog(
    vm: StandardEditorViewModel,
    onDismiss: () -> Unit,
) {
    var selectedPreset by remember { mutableStateOf(BuiltInDocumentPresets[0]) }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = OrbitSurfaces.dialogColor(),
        title = {
            OrbitDialogTitle(
                title = "Document formatting",
                glyph = OrbitGlyph.Doc,
                subtitle = "Student & professional document presets",
            )
        },
        text = {
            Column(
                verticalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 440.dp)
                    .verticalScroll(rememberScrollState()),
            ) {
                BuiltInDocumentPresets.forEach { preset ->
                    val isSelected = selectedPreset.id == preset.id
                    Surface(
                        onClick = { selectedPreset = preset },
                        shape = RoundedCornerShape(14.dp),
                        color = if (isSelected) {
                            MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.6f)
                        } else {
                            OrbitSurfaces.insetColor()
                        },
                        border = BorderStroke(
                            width = if (isSelected) 1.5.dp else 1.dp,
                            color = if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant,
                        ),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Column(
                            verticalArrangement = Arrangement.spacedBy(4.dp),
                            modifier = Modifier.padding(12.dp),
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween,
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                Text(
                                    text = preset.name,
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.Bold,
                                    color = if (isSelected) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurface,
                                )
                                Text(
                                    text = preset.font.label,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.primary,
                                )
                            }
                            Text(
                                text = preset.subtitle,
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            Text(
                                text = preset.description,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.8f),
                            )
                        }
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    vm.applyDocumentPreset(
                        font = selectedPreset.font,
                        alignment = selectedPreset.alignment,
                        background = selectedPreset.background,
                        titleStyle = selectedPreset.titleStyle,
                    )
                    onDismiss()
                },
                shape = RoundedCornerShape(12.dp),
            ) {
                OrbitIcon(OrbitGlyph.Check, contentDescription = null, size = 16.dp)
                Text("  Apply to note")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancel")
            }
        },
    )
}
