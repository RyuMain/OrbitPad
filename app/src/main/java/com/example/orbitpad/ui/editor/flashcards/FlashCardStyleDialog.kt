package com.example.orbitpad.ui.editor.flashcards

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.orbitpad.domain.content.FlashCardStyle
import com.example.orbitpad.domain.content.FlashTextSize
import com.example.orbitpad.domain.content.NoteFont
import com.example.orbitpad.ui.components.OrbitDialogTitle
import com.example.orbitpad.ui.components.OrbitGlyph
import com.example.orbitpad.ui.components.OrbitIcon
import com.example.orbitpad.ui.components.OrbitSurfaces
import com.example.orbitpad.ui.editor.airlock.AirlockColorWheelPanel
import com.example.orbitpad.ui.editor.TitleTextColors
import com.example.orbitpad.ui.editor.airlock.CardQuickColors
import com.example.orbitpad.ui.editor.airlock.EntryThemePickerGrid
import com.example.orbitpad.ui.editor.airlock.NameStyleToggle
import com.example.orbitpad.ui.editor.airlock.SegmentedTabRow
import com.example.orbitpad.ui.editor.standard.family
import com.example.orbitpad.ui.security.rememberLockManager

private enum class StyleTab(val label: String) { TEXT("Text"), BACKGROUND("Background") }

/**
 * Customizes one card, with a live preview on top: its **text** (font, weight, size, color) and
 * its **background** (a color, one of the app themes, or a photo). Changes apply immediately.
 */
@Composable
internal fun FlashCardStyleDialog(
    card: FlashCardState,
    cardNumber: Int,
    cardCount: Int,
    isAstronaut: Boolean,
    onStyle: (FlashCardStyle) -> Unit,
    onPickPhoto: (android.net.Uri) -> Unit,
    onApplyToAll: () -> Unit,
    onDismiss: () -> Unit,
) {
    val style = card.style
    var tab by rememberSaveable { mutableIntStateOf(0) }
    var backgroundTab by rememberSaveable {
        mutableIntStateOf(
            when {
                style.photoPath != null -> 2
                style.themeKey != null -> 1
                else -> 0
            },
        )
    }
    val locks = rememberLockManager()
    val photoPicker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) onPickPhoto(uri)
    }

    val tabHasCustom = when (StyleTab.entries[tab]) {
        StyleTab.TEXT -> style.textColorArgb != null || style.font != NoteFont.SANS || !style.bold || style.italic ||
            style.textSize != FlashTextSize.MEDIUM
        StyleTab.BACKGROUND -> style.backgroundArgb != null || style.themeKey != null || style.photoPath != null
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = OrbitSurfaces.dialogColor(),
        title = {
            OrbitDialogTitle(
                title = "Card style",
                glyph = OrbitGlyph.FlashCards,
                subtitle = "Card $cardNumber of $cardCount",
            )
        },
        text = {
            Column(
                verticalArrangement = Arrangement.spacedBy(12.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
            ) {
                FlashCardFace(
                    style = style,
                    text = card.front,
                    placeholder = "Front of the card",
                    isAstronaut = isAstronaut,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(150.dp),
                )

                SegmentedTabRow(
                    labels = StyleTab.entries.map { it.label },
                    selectedIndex = tab,
                    onSelect = { tab = it },
                )

                when (StyleTab.entries[tab]) {
                    StyleTab.TEXT -> {
                        FontPicker(selected = style.font, onSelect = { onStyle(style.copy(font = it)) })
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                            NameStyleToggle(
                                label = "Bold",
                                selected = style.bold,
                                fontWeight = FontWeight.Bold,
                                onClick = { onStyle(style.copy(bold = !style.bold)) },
                                modifier = Modifier.weight(1f),
                            )
                            NameStyleToggle(
                                label = "Italic",
                                selected = style.italic,
                                fontStyle = FontStyle.Italic,
                                onClick = { onStyle(style.copy(italic = !style.italic)) },
                                modifier = Modifier.weight(1f),
                            )
                        }
                        SegmentedTabRow(
                            labels = FlashTextSize.entries.map { it.label },
                            selectedIndex = style.textSize.ordinal,
                            onSelect = { onStyle(style.copy(textSize = FlashTextSize.entries[it])) },
                        )
                        AirlockColorWheelPanel(
                            selectedArgb = style.textColorArgb,
                            presets = TitleTextColors,
                            defaultSubtitle = "Card text color",
                            onPick = { color -> onStyle(style.copy(textColorArgb = color?.toArgb()?.toLong())) },
                        )
                    }
                    StyleTab.BACKGROUND -> {
                        SegmentedTabRow(
                            labels = listOf("Color", "App themes", "Photo"),
                            selectedIndex = backgroundTab,
                            onSelect = { backgroundTab = it },
                        )
                        when (backgroundTab) {
                            0 -> AirlockColorWheelPanel(
                                selectedArgb = style.backgroundArgb.takeIf { style.photoPath == null && style.themeKey == null },
                                presets = CardQuickColors,
                                defaultSubtitle = "Default card",
                                onPick = { color ->
                                    onStyle(style.copy(backgroundArgb = color?.toArgb()?.toLong(), themeKey = null, photoPath = null))
                                },
                            )
                            1 -> EntryThemePickerGrid(
                                selectedThemeKey = style.themeKey.takeIf { style.photoPath == null },
                                hasSolidColor = style.backgroundArgb != null || style.photoPath != null,
                                isAstronaut = isAstronaut,
                                onSelectTheme = { theme ->
                                    onStyle(style.copy(themeKey = theme?.key, backgroundArgb = null, photoPath = null))
                                },
                            )
                            else -> Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                Text(
                                    "Your photo fills the card, dimmed a little so the words stay readable.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                                    OutlinedButton(
                                        onClick = {
                                            locks.allowExternalActivity()
                                            photoPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                                        },
                                        shape = RoundedCornerShape(14.dp),
                                        modifier = Modifier.weight(1f),
                                    ) {
                                        OrbitIcon(OrbitGlyph.Image, contentDescription = null, size = 18.dp)
                                        Spacer(Modifier.width(8.dp))
                                        Text(if (style.photoPath == null) "Choose photo" else "Change photo")
                                    }
                                    if (style.photoPath != null) {
                                        TextButton(onClick = { onStyle(style.copy(photoPath = null)) }) {
                                            Text("Remove", color = MaterialTheme.colorScheme.error)
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                if (cardCount > 1) {
                    TextButton(onClick = onApplyToAll, modifier = Modifier.align(Alignment.CenterHorizontally)) {
                        OrbitIcon(OrbitGlyph.Copy, contentDescription = null, size = 16.dp)
                        Spacer(Modifier.width(8.dp))
                        Text("Use this style on all $cardCount cards")
                    }
                }
            }
        },
        dismissButton = if (tabHasCustom) {
            {
                TextButton(onClick = {
                    when (StyleTab.entries[tab]) {
                        StyleTab.TEXT -> onStyle(
                            style.copy(
                                textColorArgb = null,
                                font = NoteFont.SANS,
                                bold = true,
                                italic = false,
                                textSize = FlashTextSize.MEDIUM,
                            ),
                        )
                        StyleTab.BACKGROUND -> onStyle(style.copy(backgroundArgb = null, themeKey = null, photoPath = null))
                    }
                }) { Text("Reset ${StyleTab.entries[tab].label.lowercase()}") }
            }
        } else null,
        confirmButton = { TextButton(onClick = onDismiss) { Text("Done") } },
    )
}

/** Fonts as a scrolling row of chips, each written in its own font. */
@Composable
private fun FontPicker(selected: NoteFont, onSelect: (NoteFont) -> Unit) {
    val listState = rememberLazyListState(initialFirstVisibleItemIndex = selected.ordinal.coerceAtLeast(0))
    LazyRow(
        state = listState,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        modifier = Modifier.fillMaxWidth(),
    ) {
        items(NoteFont.entries) { font ->
            val active = font == selected
            Surface(
                onClick = { onSelect(font) },
                shape = RoundedCornerShape(12.dp),
                color = if (active) MaterialTheme.colorScheme.primaryContainer else OrbitSurfaces.insetColor(),
                border = BorderStroke(
                    1.dp,
                    if (active) MaterialTheme.colorScheme.primary.copy(alpha = 0.6f) else MaterialTheme.colorScheme.outlineVariant,
                ),
            ) {
                Text(
                    font.label,
                    style = MaterialTheme.typography.bodyMedium.copy(fontFamily = font.family()),
                    color = if (active) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 9.dp),
                )
            }
        }
    }
}
