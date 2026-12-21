package com.example.orbitpad.ui.editor

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.VerticalDivider
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.TextFieldValue
import kotlinx.coroutines.launch
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import com.example.orbitpad.domain.content.DrawingPaperStyle
import com.example.orbitpad.domain.content.TitleStyle
import com.example.orbitpad.domain.model.HomeWallpaperPreset
import com.example.orbitpad.domain.model.NoteTemplate
import com.example.orbitpad.ui.components.OrbitCheckbox
import com.example.orbitpad.ui.components.OrbitGlyph
import com.example.orbitpad.ui.components.OrbitIcon
import com.example.orbitpad.ui.components.OrbitalBackground
import com.example.orbitpad.ui.components.PaperBackground
import com.example.orbitpad.ui.components.PresetDarkVeil
import com.example.orbitpad.ui.components.PresetHomeWallpaper
import com.example.orbitpad.ui.components.presetWallpaperIsLight
import com.example.orbitpad.ui.components.RuledPaperGuide
import com.example.orbitpad.ui.editor.links.LinkTextField
import com.example.orbitpad.ui.theme.OrbitTheme
import com.example.orbitpad.ui.tour.TourTargetId
import com.example.orbitpad.ui.tour.tourTarget
import java.io.File

/** Backdrop styles supported across OrbitPad screens and editors. */
sealed interface ScreenBackdrop {
    data object Orbital : ScreenBackdrop
    data class PresetWallpaper(val preset: HomeWallpaperPreset) : ScreenBackdrop
    data class Wallpaper(val path: String) : ScreenBackdrop
    data class SolidPaper(val paperStyle: DrawingPaperStyle = DrawingPaperStyle.THEME) : ScreenBackdrop
    data class CollegeRuledPaper(val ruledGuideProvider: (() -> RuledPaperGuide)? = null) : ScreenBackdrop
}

/** Full-screen backdrop: wallpaper, built-in cosmic preset, physical paper sheet, or orbital starfield. */
@Composable
fun ScreenBackground(wallpaperPath: String? = null) {
    val preset = HomeWallpaperPreset.fromStorage(wallpaperPath)
    val backdrop = when {
        preset != null -> ScreenBackdrop.PresetWallpaper(preset)
        wallpaperPath != null -> ScreenBackdrop.Wallpaper(wallpaperPath)
        else -> ScreenBackdrop.Orbital
    }
    ScreenBackground(backdrop = backdrop)
}

@Composable
fun ScreenBackground(backdrop: ScreenBackdrop) {
    Box(
        Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background),
    ) {
        when (backdrop) {
            ScreenBackdrop.Orbital -> OrbitalBackground()
            is ScreenBackdrop.PresetWallpaper -> {
                // Light mode draws the preset's own daylight palette; no white veil on top.
                val light = presetWallpaperIsLight()
                PresetHomeWallpaper(backdrop.preset, light = light)
                if (!light) {
                    Box(
                        Modifier
                            .fillMaxSize()
                            .background(PresetDarkVeil),
                    )
                }
            }
            is ScreenBackdrop.Wallpaper -> {
                AsyncImage(
                    model = File(backdrop.path),
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize(),
                )
                Box(
                    Modifier
                        .fillMaxSize()
                        .background(OrbitTheme.colors.wallpaperScrim),
                )
            }
            is ScreenBackdrop.SolidPaper -> PaperBackground(ruled = false, paperStyle = backdrop.paperStyle)
            is ScreenBackdrop.CollegeRuledPaper -> PaperBackground(
                ruled = true,
                ruledGuideProvider = backdrop.ruledGuideProvider,
            )
        }
    }
}

/** The names new notes start with ("Standard Note", "Checklist", …). */
private val DefaultNoteTitles: Set<String> = NoteTemplate.entries.map { it.defaultTitle }.toSet()

internal fun isDefaultNoteTitle(title: String): Boolean = title.trim() in DefaultNoteTitles

/** A title field's text (with cursor/selection) and its change and focus handlers. */
private class TitleFieldState(
    val value: TextFieldValue,
    val onValueChange: (TextFieldValue) -> Unit,
    val onFocusChanged: (Boolean) -> Unit,
)

/**
 * Title text for [NoteTitleField] and [CompactTitleField]. Line breaks are stripped, outside
 * changes (undo, the title dialog) show up immediately, and focusing an untouched default name
 * ("Standard Note") selects all of it, so typing replaces it and one backspace clears it,
 * instead of backspacing it letter by letter. Tapping again places a cursor to edit it.
 */
@Composable
private fun rememberTitleFieldState(value: String, onValueChange: (String) -> Unit): TitleFieldState {
    var typed by remember { mutableStateOf(TextFieldValue(value, TextRange(value.length))) }
    val currentValue by rememberUpdatedState(value)
    val currentOnValueChange by rememberUpdatedState(onValueChange)
    val scope = rememberCoroutineScope()
    return TitleFieldState(
        value = if (typed.text == value) typed else TextFieldValue(value, TextRange(value.length)),
        onValueChange = { new ->
            val text = new.text.replace("\n", "")
            typed = if (text == new.text) new else TextFieldValue(text, TextRange(text.length))
            if (text != currentValue) currentOnValueChange(text)
        },
        onFocusChanged = { focused ->
            if (focused && isDefaultNoteTitle(currentValue)) {
                scope.launch {
                    // Next frame: after the tap that focused the field has placed its cursor.
                    withFrameNanos { }
                    val title = currentValue
                    if (isDefaultNoteTitle(title)) typed = TextFieldValue(title, TextRange(0, title.length))
                }
            }
        },
    )
}

/**
 * Large, borderless note title with global + per-note style support and a pen edit button next to
 * the title. [readOnly] (viewer mode) shows the styled title only: no typing, no pen, no dialog.
 * Focusing an untouched default name selects it so typing replaces it.
 */
@Composable
fun NoteTitleField(
    value: String,
    onValueChange: (String) -> Unit,
    modifier: Modifier = Modifier,
    titleStyle: TitleStyle = TitleStyle.Empty,
    onTitleStyleChange: ((TitleStyle) -> Unit)? = null,
    onFocusChange: ((Boolean) -> Unit)? = null,
    textAlign: TextAlign = TextAlign.Start,
    onDone: () -> Unit = {},
    readOnly: Boolean = false,
) {
    val globalDefault = LocalDefaultTitleStyle.current
    val resolved = titleStyle.resolveWith(globalDefault)
    val style = MaterialTheme.typography.headlineSmall
        .withResolvedTitleStyle(resolved = resolved, defaultColor = LocalContentColor.current)
        .copy(textAlign = textAlign)

    var focused by rememberSaveable { mutableStateOf(false) }
    var showStyleDialog by rememberSaveable { mutableStateOf(false) }
    val focusRequester = remember { FocusRequester() }
    val title = rememberTitleFieldState(value, onValueChange)
    val textMeasurer = rememberTextMeasurer()
    val density = LocalDensity.current
    val maxFieldWidth = remember(value, style, density) {
        val sample = value.ifEmpty { "Title" }
        with(density) {
            (textMeasurer.measure(AnnotatedString(sample), style = style, maxLines = 1).size.width.toDp() + 14.dp)
                .coerceAtLeast(48.dp)
        }
    }

    val rowAlignment = when (textAlign) {
        TextAlign.Center -> Alignment.CenterHorizontally
        TextAlign.Right, TextAlign.End -> Alignment.End
        else -> Alignment.Start
    }

    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp, rowAlignment),
        modifier = modifier
            .fillMaxWidth()
            .then(
                if (readOnly) {
                    Modifier
                } else {
                    Modifier.clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                    ) { focusRequester.requestFocus() }
                },
            ),
    ) {
        BasicTextField(
            value = title.value,
            onValueChange = title.onValueChange,
            readOnly = readOnly,
            enabled = !readOnly,
            singleLine = false,
            maxLines = 3,
            textStyle = style,
            cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
            keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences, imeAction = ImeAction.Next),
            keyboardActions = KeyboardActions(onNext = { onDone() }),
            modifier = Modifier
                .weight(1f, fill = false)
                .widthIn(max = maxFieldWidth)
                .focusRequester(focusRequester)
                .onFocusChanged { state ->
                    focused = state.isFocused
                    title.onFocusChanged(state.isFocused)
                    onFocusChange?.invoke(state.isFocused)
                },
            decorationBox = { inner ->
                Box {
                    if (value.isEmpty()) {
                        Text(
                            "Title",
                            style = style.copy(
                                color = LocalContentColor.current.copy(alpha = 0.35f),
                                background = androidx.compose.ui.graphics.Color.Unspecified,
                            ),
                        )
                    }
                    inner()
                }
            },
        )

        if (onTitleStyleChange != null && !readOnly) {
            Surface(
                onClick = { showStyleDialog = true },
                shape = CircleShape,
                color = if (focused) {
                    MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.85f)
                } else {
                    MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.78f)
                },
                border = BorderStroke(
                    width = 1.dp,
                    color = if (focused) {
                        MaterialTheme.colorScheme.primary.copy(alpha = 0.55f)
                    } else {
                        MaterialTheme.colorScheme.outlineVariant
                    },
                ),
                modifier = Modifier
                    .size(30.dp)
                    .tourTarget(TourTargetId.TITLE_PENCIL),
            ) {
                Box(contentAlignment = Alignment.Center) {
                    OrbitIcon(
                        glyph = OrbitGlyph.Edit,
                        contentDescription = "Edit title",
                        size = 14.dp,
                        tint = if (focused) {
                            MaterialTheme.colorScheme.onPrimaryContainer
                        } else {
                            MaterialTheme.colorScheme.onSurfaceVariant
                        },
                    )
                }
            }
        }
    }

    if (showStyleDialog && onTitleStyleChange != null && !readOnly) {
        TitleStyleDialog(
            dialogTitle = "Edit title",
            style = titleStyle,
            globalDefault = globalDefault,
            sampleTitle = value,
            onSampleTitleChange = onValueChange,
            onChange = onTitleStyleChange,
            onDismiss = { showStyleDialog = false },
        )
    }
}

/**
 * Single-line title for full-screen editors (drawing, annotation), shown in the top bar.
 * [readOnly] (viewer mode) shows the styled title only: no typing, no pen, no dialog.
 * Focusing an untouched default name selects it so typing replaces it, as in [NoteTitleField].
 */
@Composable
fun CompactTitleField(
    value: String,
    onValueChange: (String) -> Unit,
    placeholder: String,
    modifier: Modifier = Modifier,
    titleStyle: TitleStyle = TitleStyle.Empty,
    onTitleStyleChange: ((TitleStyle) -> Unit)? = null,
    readOnly: Boolean = false,
) {
    val globalDefault = LocalDefaultTitleStyle.current
    val resolved = titleStyle.resolveWith(globalDefault)
    val style = MaterialTheme.typography.titleMedium.withResolvedTitleStyle(
        resolved = resolved,
        defaultColor = LocalContentColor.current,
    )
    var showStyleDialog by rememberSaveable { mutableStateOf(false) }
    val title = rememberTitleFieldState(value, onValueChange)
    val textMeasurer = rememberTextMeasurer()
    val density = LocalDensity.current
    val maxFieldWidth = remember(value, placeholder, style, density) {
        val sample = value.ifEmpty { placeholder }
        with(density) {
            (textMeasurer.measure(AnnotatedString(sample), style = style, maxLines = 1).size.width.toDp() + 10.dp)
                .coerceAtLeast(36.dp)
        }
    }

    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        modifier = modifier.fillMaxWidth(),
    ) {
        BasicTextField(
            value = title.value,
            onValueChange = title.onValueChange,
            readOnly = readOnly,
            enabled = !readOnly,
            singleLine = true,
            textStyle = style,
            cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
            keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences, imeAction = ImeAction.Done),
            modifier = Modifier
                .weight(1f, fill = false)
                .widthIn(max = maxFieldWidth)
                .onFocusChanged { title.onFocusChanged(it.isFocused) },
            decorationBox = { inner ->
                Box {
                    if (value.isEmpty()) {
                        Text(
                            placeholder,
                            style = style.copy(
                                color = LocalContentColor.current.copy(alpha = 0.4f),
                                background = androidx.compose.ui.graphics.Color.Unspecified,
                            ),
                        )
                    }
                    inner()
                }
            },
        )
        if (onTitleStyleChange != null && !readOnly) {
            Surface(
                onClick = { showStyleDialog = true },
                shape = CircleShape,
                color = MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.78f),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                modifier = Modifier.size(26.dp),
            ) {
                Box(contentAlignment = Alignment.Center) {
                    OrbitIcon(
                        glyph = OrbitGlyph.Edit,
                        contentDescription = "Edit title",
                        size = 12.dp,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
    }

    if (showStyleDialog && onTitleStyleChange != null && !readOnly) {
        TitleStyleDialog(
            dialogTitle = "Edit title",
            style = titleStyle,
            globalDefault = globalDefault,
            sampleTitle = value,
            onSampleTitleChange = onValueChange,
            onChange = onTitleStyleChange,
            onDismiss = { showStyleDialog = false },
        )
    }
}

/**
 * One checklist row: permanent checkbox + text that wraps onto as many lines as it needs (the row
 * grows downward, checkbox stays beside the first line). Enter/Next creates the next row;
 * Backspace on an empty row removes it. [gridStyle] draws spreadsheet-style cells.
 */
@Composable
fun ChecklistRow(
    row: CheckRowState,
    focusRequester: FocusRequester,
    onEnter: () -> Unit,
    onBackspaceWhenEmpty: () -> Unit,
    modifier: Modifier = Modifier,
    textStyle: TextStyle = MaterialTheme.typography.bodyLarge,
    placeholder: String? = null,
    gridStyle: Boolean = false,
    ruledStyle: Boolean = false,
    isViewerMode: Boolean = false,
    onFocusChange: ((Boolean) -> Unit)? = null,
    trailingContent: (@Composable () -> Unit)? = null,
) {
    val contentColor = LocalContentColor.current
    val style = textStyle.copy(
        color = if (row.checked) contentColor.copy(alpha = 0.5f) else contentColor,
        textDecoration = if (row.checked) TextDecoration.LineThrough else null,
    )

    Row(
        // Top-aligned so a wrapped item keeps its checkbox (48dp box, centred on the first line
        // thanks to the 12dp text padding) and trailing chips beside its first line.
        verticalAlignment = Alignment.Top,
        modifier = modifier
            .fillMaxWidth()
            .height(IntrinsicSize.Min),
    ) {
        OrbitCheckbox(
            checked = row.checked,
            // Checking items off stays available in viewer mode; only the text is locked.
            onCheckedChange = { row.checked = it },
            topAligned = ruledStyle,
        )
        if (gridStyle) {
            VerticalDivider(Modifier.fillMaxHeight(), color = MaterialTheme.colorScheme.outlineVariant)
        }
        LinkTextField(
            value = row.text,
            onValueChange = { value ->
                if ('\n' in value) {
                    row.text = value.replace("\n", "")
                    onEnter()
                } else {
                    row.text = value
                }
            },
            // Wraps instead of scrolling sideways. Line breaks are still never stored: Enter/Next
            // (and any typed newline) starts the next item, handled in onValueChange above.
            singleLine = false,
            readOnly = isViewerMode,
            textStyle = style,
            cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
            keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences, imeAction = ImeAction.Next),
            keyboardActions = KeyboardActions(onNext = { if (!isViewerMode) onEnter() }),
            modifier = Modifier
                .weight(1f)
                .padding(start = if (gridStyle) 14.dp else 6.dp, end = if (trailingContent != null) 6.dp else 12.dp)
                .focusRequester(focusRequester)
                .onFocusChanged { onFocusChange?.invoke(it.isFocused) }
                .onPreviewKeyEvent { event ->
                    // Viewer mode: hardware Enter/Backspace must not add or remove rows.
                    if (isViewerMode || event.type != KeyEventType.KeyDown) return@onPreviewKeyEvent false
                    when {
                        event.key == Key.Backspace && row.text.isBlank() -> {
                            onBackspaceWhenEmpty()
                            true
                        }
                        event.key == Key.Enter || event.key == Key.NumPadEnter -> {
                            onEnter()
                            true
                        }
                        else -> false
                    }
                },
            decorationBox = { inner ->
                Box(
                    Modifier.padding(
                        top = if (ruledStyle) 0.dp else 12.dp,
                        bottom = if (ruledStyle) 24.dp else 12.dp,
                    ),
                ) {
                    if (row.text.isEmpty() && placeholder != null) {
                        Text(placeholder, style = style.copy(color = contentColor.copy(alpha = 0.35f)))
                    }
                    inner()
                }
            },
        )
        if (trailingContent != null) {
            // Keep chips/buttons centred on the first line, matching the checkbox.
            Box(Modifier.heightIn(min = 48.dp), contentAlignment = Alignment.Center) {
                trailingContent()
            }
        } else if (!gridStyle) {
            Box(Modifier.width(0.dp))
        }
    }
}
