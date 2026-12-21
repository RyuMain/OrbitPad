package com.example.orbitpad.ui.editor

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.orbitpad.domain.content.ChecklistTemplate
import com.example.orbitpad.ui.components.OrbitDialogTitle
import com.example.orbitpad.ui.components.OrbitGlyph
import com.example.orbitpad.ui.components.OrbitIcon
import com.example.orbitpad.ui.components.OrbitSurfaces

/**
 * Sidebar dialog inside Checklist notes for saving the user's current sectioned list as a
 * reusable template and calling saved templates back on the fly (either appending to the active
 * list or replacing it).
 */
@Composable
fun ChecklistTemplatesDialog(
    vm: ChecklistEditorViewModel,
    onApplied: (message: String) -> Unit,
    onDismiss: () -> Unit,
) {
    val templates by vm.savedTemplates.collectAsStateWithLifecycle()
    var templateName by rememberSaveable(vm.noteId) { mutableStateOf(vm.title.trim()) }
    var savedBanner by remember { mutableStateOf<String?>(null) }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = OrbitSurfaces.dialogColor(),
        title = {
            OrbitDialogTitle(
                title = "List templates",
                glyph = OrbitGlyph.ListCheck,
                subtitle = "Save this list or insert a saved one anytime",
            )
        },
        text = {
            Column(
                verticalArrangement = Arrangement.spacedBy(12.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 460.dp)
                    .verticalScroll(rememberScrollState()),
            ) {
                // Save current list as template
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = OrbitSurfaces.insetColor(),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.padding(12.dp),
                    ) {
                        Text(
                            text = "SAVE CURRENT LIST",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.primary,
                        )
                        OutlinedTextField(
                            value = templateName,
                            onValueChange = {
                                templateName = it.take(48)
                                savedBanner = null
                            },
                            label = { Text("Template name") },
                            placeholder = { Text("e.g. Weekend Trip, Morning Routine") },
                            singleLine = true,
                            shape = RoundedCornerShape(12.dp),
                            keyboardOptions = KeyboardOptions(
                                capitalization = KeyboardCapitalization.Words,
                                imeAction = ImeAction.Done,
                            ),
                            modifier = Modifier.fillMaxWidth(),
                        )
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Text(
                                text = if (vm.hasContent) {
                                    "${vm.totalItemCount} items saved unchecked"
                                } else {
                                    "Add items first to save"
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.weight(1f),
                            )
                            Button(
                                onClick = {
                                    val clean = templateName.trim()
                                    if (vm.saveCurrentAsTemplate(clean)) {
                                        savedBanner = "Saved \"$clean\""
                                    }
                                },
                                enabled = templateName.isNotBlank() && vm.hasContent,
                                shape = OrbitSurfaces.ButtonShape,
                                contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp),
                            ) {
                                Text("Save")
                            }
                        }
                        if (savedBanner != null) {
                            Text(
                                text = savedBanner!!,
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.primary,
                            )
                        }
                    }
                }

                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f))

                Text(
                    text = "SAVED TEMPLATES (${templates.size})",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )

                if (templates.isEmpty()) {
                    Text(
                        text = "No saved templates yet. Save a packing list, routine, or grocery run above to call it back on the fly.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                } else {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        templates.forEach { template ->
                            SavedTemplateCard(
                                template = template,
                                hasExistingContent = vm.hasContent,
                                onAdd = {
                                    vm.applyTemplate(template, replaceExisting = false)
                                    onApplied("Added \"${template.name}\"")
                                },
                                onReplace = {
                                    vm.applyTemplate(template, replaceExisting = true)
                                    onApplied("Loaded \"${template.name}\"")
                                },
                                onDelete = { vm.deleteTemplate(template.id) },
                            )
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text("Done") }
        },
    )
}

@Composable
private fun SavedTemplateCard(
    template: ChecklistTemplate,
    hasExistingContent: Boolean,
    onAdd: () -> Unit,
    onReplace: () -> Unit,
    onDelete: () -> Unit,
) {
    val preview = remember(template) { templatePreview(template) }
    val secCount = template.sectionCount
    val itemCount = template.itemCount

    Surface(
        shape = RoundedCornerShape(16.dp),
        color = OrbitSurfaces.insetColor(),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(
            verticalArrangement = Arrangement.spacedBy(6.dp),
            modifier = Modifier.padding(12.dp),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(Modifier.weight(1f)) {
                    Text(
                        text = template.name,
                        style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.SemiBold),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        text = buildString {
                            if (secCount > 0) {
                                append("$secCount ${if (secCount == 1) "section" else "sections"} · ")
                            }
                            append("$itemCount ${if (itemCount == 1) "item" else "items"}")
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                IconButton(onClick = onDelete, modifier = Modifier.size(32.dp)) {
                    OrbitIcon(
                        glyph = OrbitGlyph.Trash,
                        contentDescription = "Delete ${template.name}",
                        size = 16.dp,
                        tint = MaterialTheme.colorScheme.error,
                    )
                }
            }

            if (preview.isNotEmpty()) {
                Text(
                    text = preview,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.85f),
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }

            Spacer(Modifier.height(2.dp))
            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.fillMaxWidth(),
            ) {
                if (hasExistingContent) {
                    OutlinedButton(
                        onClick = onReplace,
                        shape = OrbitSurfaces.ButtonShape,
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                        modifier = Modifier.weight(1f),
                    ) {
                        Text("Replace", maxLines = 1)
                    }
                    Button(
                        onClick = onAdd,
                        shape = OrbitSurfaces.ButtonShape,
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                        modifier = Modifier.weight(1f),
                    ) {
                        Text("Add to list", maxLines = 1)
                    }
                } else {
                    Button(
                        onClick = onReplace,
                        shape = OrbitSurfaces.ButtonShape,
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Text("Load template", maxLines = 1)
                    }
                }
            }
        }
    }
}

private fun templatePreview(template: ChecklistTemplate): String {
    val sectionTitles = template.sections.mapNotNull { it.title.trim().takeIf(String::isNotEmpty) }
    val itemNames = template.sections.flatMap { it.items }.mapNotNull { it.text.trim().takeIf(String::isNotEmpty) }
    return when {
        sectionTitles.size > 1 -> sectionTitles.joinToString(" · ")
        itemNames.isNotEmpty() -> itemNames.take(6).joinToString(", ")
        sectionTitles.isNotEmpty() -> sectionTitles.joinToString(" · ")
        else -> ""
    }
}
