package com.example.orbitpad.ui.editor.standard

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.VerticalDivider
import androidx.compose.runtime.Composable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import com.example.orbitpad.domain.content.NoteAlignment
import com.example.orbitpad.domain.content.NoteFont
import com.example.orbitpad.domain.content.StandardBackground
import com.example.orbitpad.ui.components.OrbitDialogTitle
import com.example.orbitpad.ui.components.OrbitGlyph
import com.example.orbitpad.ui.components.OrbitIcon
import com.example.orbitpad.ui.components.OrbitMotion
import com.example.orbitpad.ui.components.OrbitSurfaces
import androidx.compose.animation.scaleIn
import androidx.compose.ui.graphics.TransformOrigin
import com.example.orbitpad.ui.components.OrbitLogo
import com.example.orbitpad.ui.editor.TitleColorWheelPanel
import com.example.orbitpad.ui.editor.TitleHighlightColors
import com.example.orbitpad.ui.editor.TitleTextColors
import com.example.orbitpad.domain.content.LinkMarkup
import com.example.orbitpad.ui.editor.links.LinkDialog
import com.example.orbitpad.ui.editor.links.LinkDialogRequest
import com.example.orbitpad.ui.editor.links.LinkableTextState
import com.example.orbitpad.ui.editor.links.LocalLinkFields
import com.example.orbitpad.ui.security.rememberLockManager
import com.example.orbitpad.ui.tour.TourTargetId
import com.example.orbitpad.ui.tour.tourTarget
import kotlinx.coroutines.launch

/** Text colors legible on both Deep Orbit and Daylight Telemetry. */
private val TextColors = TitleTextColors

private val HighlightColors = TitleHighlightColors

/**
 * Collapsed to a small "Toolbox" pill by default (out of the way); expands into a single
 * scrollable row docked above the keyboard with a pinned close button on the right.
 */
@Composable
fun EditorToolsBar(
    vm: StandardEditorViewModel,
    expanded: Boolean,
    onExpandedChange: (Boolean) -> Unit,
    onToolUsed: () -> Unit = {},
) {
    AnimatedContent(
        targetState = expanded,
        transitionSpec = {
            (fadeIn(OrbitMotion.enter(durationMillis = 200)) + scaleIn(OrbitMotion.enter(), initialScale = 0.96f, transformOrigin = TransformOrigin(1f, 1f))) togetherWith
                fadeOut(OrbitMotion.exit(durationMillis = 120))
        },
        label = "toolsBar",
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 10.dp),
    ) { open ->
        if (open) {
            ExpandedTools(vm, onCollapse = { onExpandedChange(false) }, onToolUsed = onToolUsed)
        } else {
            Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.CenterEnd) {
                Surface(
                    onClick = { onExpandedChange(true) },
                    shape = RoundedCornerShape(50),
                    color = OrbitSurfaces.panelColor(),
                    border = OrbitSurfaces.panelBorder(),
                    shadowElevation = OrbitSurfaces.panelShadow(),
                    modifier = Modifier.tourTarget(TourTargetId.TOOLBOX_PILL),
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.padding(horizontal = 18.dp, vertical = 12.dp),
                    ) {
                        OrbitIcon(OrbitGlyph.Tools, contentDescription = null, size = 18.dp, tint = MaterialTheme.colorScheme.primary)
                        Spacer(Modifier.width(10.dp))
                        Text("Toolbox", style = MaterialTheme.typography.labelLarge)
                    }
                }
            }
        }
    }
}

@Composable
private fun ExpandedTools(vm: StandardEditorViewModel, onCollapse: () -> Unit, onToolUsed: () -> Unit) {
    var showLinkDialog by rememberSaveable { mutableStateOf(false) }
    var linkPrefill by rememberSaveable { mutableStateOf("") }
    // Inside a checklist the link goes into the focused row (plain text) rather than a rich-text block.
    val linkFields = LocalLinkFields.current
    var linkTarget by remember { mutableStateOf<LinkableTextState?>(null) }
    val bodyOnlyEnabled = !vm.titleFocused
    val richSpanEnabled = !vm.titleFocused && !vm.inChecklist
    val titleOrSpanEnabled = vm.titleFocused || !vm.inChecklist
    val locks = rememberLockManager()
    val imagePicker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) vm.insertImage(uri)
    }
    val scrollState = rememberScrollState()
    val scope = rememberCoroutineScope()
    val panelColor = OrbitSurfaces.panelColor()
    val hasOverflow by remember { derivedStateOf { scrollState.maxValue > 0 } }
    val canScrollForward by remember { derivedStateOf { scrollState.canScrollForward } }
    val canScrollBackward by remember { derivedStateOf { scrollState.canScrollBackward } }

    Surface(
        shape = RoundedCornerShape(24.dp),
        color = panelColor,
        border = OrbitSurfaces.panelBorder(),
        shadowElevation = OrbitSurfaces.panelShadow(),
        modifier = Modifier
            .fillMaxWidth()
            // Any touch on the toolbox means it's in use: keep it open while the user types.
            .pointerInput(Unit) {
                awaitEachGesture {
                    awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
                    onToolUsed()
                }
            },
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 8.dp, vertical = 6.dp),
        ) {
            Box(Modifier.weight(1f)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(scrollState),
                ) {
                    if (vm.titleFocused) {
                        Surface(
                            shape = RoundedCornerShape(8.dp),
                            color = MaterialTheme.colorScheme.primary.copy(alpha = 0.16f),
                            modifier = Modifier.padding(start = 6.dp, end = 4.dp),
                        ) {
                            Text(
                                "TITLE",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                            )
                        }
                    }
                    // Text style
                    ToolButton("Bold", selected = vm.activeBold, enabled = titleOrSpanEnabled, onClick = vm::toggleBold) {
                        Text("B", fontWeight = FontWeight.Bold, style = MaterialTheme.typography.titleMedium)
                    }
                    ToolButton("Italic", selected = vm.isItalic && richSpanEnabled, enabled = richSpanEnabled, onClick = vm::toggleItalic) {
                        Text(
                            "I",
                            fontStyle = FontStyle.Italic,
                            fontFamily = FontFamily.Serif,
                            style = MaterialTheme.typography.titleMedium,
                        )
                    }
                    ToolButton("Underline", selected = vm.activeUnderline, enabled = titleOrSpanEnabled, onClick = vm::toggleUnderline) {
                        Text("U", textDecoration = TextDecoration.Underline, style = MaterialTheme.typography.titleMedium)
                    }
                    ToolButton(
                        "Strikethrough",
                        selected = vm.isStrikethrough && richSpanEnabled,
                        enabled = richSpanEnabled,
                        onClick = vm::toggleStrikethrough,
                    ) {
                        Text("S", textDecoration = TextDecoration.LineThrough, style = MaterialTheme.typography.titleMedium)
                    }
                    GroupGap()

                    // Lists
                    ToolButton("Bulleted list", selected = vm.isBulletList && bodyOnlyEnabled, enabled = bodyOnlyEnabled, onClick = vm::toggleBulletList) {
                        OrbitIcon(OrbitGlyph.ListBullet, contentDescription = null)
                    }
                    ToolButton("Numbered list", selected = vm.isNumberedList && bodyOnlyEnabled, enabled = bodyOnlyEnabled, onClick = vm::toggleNumberedList) {
                        OrbitIcon(OrbitGlyph.ListNumber, contentDescription = null)
                    }
                    ToolButton("Checklist", onClick = vm::insertChecklist) {
                        OrbitIcon(OrbitGlyph.ListCheck, contentDescription = null)
                    }
                    GroupGap()

                    // Color
                    ColorTool(
                        label = "Text color",
                        colors = TextColors,
                        current = vm.activeTextColor,
                        enabled = titleOrSpanEnabled,
                        useColorWheel = vm.titleFocused,
                        isHighlight = false,
                        onPick = vm::setTextColor,
                    ) { color ->
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Text("A", style = MaterialTheme.typography.titleMedium)
                            Box(
                                Modifier
                                    .width(16.dp)
                                    .height(3.dp)
                                    .background(if (color == Color.Unspecified) LocalContentColor.current else color, RoundedCornerShape(2.dp)),
                            )
                        }
                    }
                    ColorTool(
                        label = "Highlight",
                        colors = HighlightColors,
                        current = vm.activeHighlight,
                        enabled = titleOrSpanEnabled,
                        useColorWheel = vm.titleFocused,
                        isHighlight = true,
                        onPick = vm::setHighlight,
                    ) { color ->
                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier
                                .size(26.dp)
                                .clip(RoundedCornerShape(6.dp))
                                .background(if (color == Color.Unspecified) HighlightColors.first().second else color),
                        ) {
                            // Inks are translucent, so the normal text colour reads through them just like in the note.
                            Text("H", style = MaterialTheme.typography.labelLarge, color = LocalContentColor.current)
                        }
                    }
                    GroupGap()

                    // Page
                    FontTool(vm)
                    AlignmentTool(vm)
                    BackgroundTool(vm)
                    GroupGap()
                    InsertTool(
                        linkEnabled = bodyOnlyEnabled,
                        onImage = {
                            locks.allowExternalActivity()
                            imagePicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                        },
                        onLink = {
                            linkTarget = if (vm.inChecklist) linkFields?.active else null
                            linkPrefill = linkTarget?.selectedText ?: vm.selectedBodyText
                            showLinkDialog = true
                        },
                        onDivider = vm::insertDivider,
                        onPageBreak = vm::insertPageBreak,
                    )
                }

                val startFadeAlpha by animateFloatAsState(if (canScrollBackward) 1f else 0f, label = "startFade")
                val endFadeAlpha by animateFloatAsState(if (canScrollForward) 1f else 0f, label = "endFade")

                if (startFadeAlpha > 0f) {
                    Box(
                        Modifier
                            .align(Alignment.CenterStart)
                            .width(14.dp)
                            .height(44.dp)
                            .background(Brush.horizontalGradient(listOf(panelColor.copy(alpha = startFadeAlpha), Color.Transparent))),
                    )
                }

                if (endFadeAlpha > 0f) {
                    Box(
                        Modifier
                            .align(Alignment.CenterEnd)
                            .width(18.dp)
                            .height(44.dp)
                            .background(Brush.horizontalGradient(listOf(Color.Transparent, panelColor.copy(alpha = endFadeAlpha)))),
                    )
                }
            }

            if (hasOverflow) {
                val indicatorBg = if (canScrollForward) {
                    MaterialTheme.colorScheme.primary.copy(alpha = 0.14f)
                } else {
                    MaterialTheme.colorScheme.surfaceContainerHighest.copy(alpha = 0.65f)
                }
                val indicatorTint = if (canScrollForward) {
                    MaterialTheme.colorScheme.primary
                } else {
                    MaterialTheme.colorScheme.onSurfaceVariant
                }
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .padding(start = 2.dp)
                        .width(26.dp)
                        .height(36.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .background(indicatorBg)
                        .clickable(role = Role.Button) {
                            scope.launch {
                                val target = if (canScrollForward) {
                                    scrollState.maxValue
                                } else {
                                    0
                                }
                                scrollState.animateScrollTo(target)
                            }
                        }
                        .semantics {
                            contentDescription = if (canScrollForward) "More tools to the right" else "Scroll tools left"
                        },
                ) {
                    OrbitIcon(
                        glyph = if (canScrollForward) OrbitGlyph.Forward else OrbitGlyph.Back,
                        contentDescription = null,
                        tint = indicatorTint,
                        size = 15.dp,
                    )
                }
            }

            VerticalDivider(
                modifier = Modifier
                    .height(26.dp)
                    .padding(horizontal = 4.dp),
                color = MaterialTheme.colorScheme.outlineVariant,
            )
            ToolButton("Close toolbox", onClick = onCollapse) {
                OrbitIcon(OrbitGlyph.Close, contentDescription = null, size = 18.dp)
            }
        }
    }

    if (showLinkDialog) {
        LinkDialog(
            request = LinkDialogRequest(linkPrefill),
            onConfirm = { text, url ->
                val target = linkTarget
                if (target != null) target.insertLink(text, url) else vm.insertLink(text, url)
                showLinkDialog = false
            },
            onDismiss = { showLinkDialog = false },
        )
    }
}

/** Thin separator between tool groups (style · lists · color · page · insert). */
@Composable
private fun GroupGap() {
    Box(
        Modifier
            .padding(horizontal = 8.dp)
            .width(1.dp)
            .height(22.dp)
            .background(MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.7f)),
    )
}

@Composable
private fun ToolButton(
    label: String,
    selected: Boolean = false,
    enabled: Boolean = true,
    onClick: () -> Unit,
    content: @Composable () -> Unit,
) {
    val selectedBg by animateColorAsState(
        if (selected) MaterialTheme.colorScheme.primary.copy(alpha = 0.22f) else Color.Transparent,
        animationSpec = OrbitMotion.standard(),
        label = "toolSelected",
    )
    val tint = if (selected) MaterialTheme.colorScheme.primary else LocalContentColor.current
    Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier
            .size(44.dp)
            .clip(RoundedCornerShape(14.dp))
            .background(selectedBg)
            .selectable(selected = selected, enabled = enabled, role = Role.Button, onClick = onClick)
            .alpha(if (enabled) 1f else 0.32f)
            .semantics(mergeDescendants = true) {
                contentDescription = label
                this.selected = selected
            },
    ) {
        CompositionLocalProvider(LocalContentColor provides tint) { content() }
    }
}

@Composable
private fun ColorTool(
    label: String,
    colors: List<Pair<String, Color>>,
    current: Color,
    enabled: Boolean,
    useColorWheel: Boolean,
    isHighlight: Boolean,
    onPick: (Color?) -> Unit,
    icon: @Composable (Color) -> Unit,
) {
    var open by rememberSaveable { mutableStateOf(false) }
    Box {
        ToolButton(label, enabled = enabled, onClick = { open = true }) { icon(current) }
        DropdownMenu(
            expanded = open,
            onDismissRequest = { open = false },
            shape = RoundedCornerShape(18.dp),
            containerColor = OrbitSurfaces.dialogColor(),
        ) {
            if (useColorWheel) {
                Column(
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier
                        .width(292.dp)
                        .padding(horizontal = 14.dp, vertical = 6.dp),
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Text(
                            if (isHighlight) "Title highlight" else "Title text color",
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                        TextButton(onClick = { open = false }) {
                            Text("Done")
                        }
                    }
                    TitleColorWheelPanel(
                        selectedArgb = if (current == Color.Unspecified) null else current.toArgb().toLong(),
                        presets = colors,
                        isHighlight = isHighlight,
                        onPick = onPick,
                    )
                }
            } else {
                Text(
                    label,
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp),
                )
                // Wraps so the nine highlighter inks fit on narrow phones.
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                ) {
                    Swatch(null, "None", selected = current == Color.Unspecified) { onPick(null); open = false }
                    colors.forEach { (name, color) ->
                        Swatch(color, name, selected = current == color) { onPick(color); open = false }
                    }
                }
            }
        }
    }
}

@Composable
private fun Swatch(color: Color?, name: String, selected: Boolean, onClick: () -> Unit) {
    Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier
            .size(30.dp)
            .clip(CircleShape)
            .background(color ?: Color.Transparent)
            .border(
                width = if (selected) 2.dp else 1.dp,
                color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline,
                shape = CircleShape,
            )
            .selectable(selected = selected, role = Role.RadioButton, onClick = onClick)
            .semantics { contentDescription = name },
    ) {
        if (color == null) OrbitIcon(OrbitGlyph.Close, contentDescription = null, size = 14.dp)
    }
}

@Composable
private fun AlignmentTool(vm: StandardEditorViewModel) {
    var open by rememberSaveable { mutableStateOf(false) }
    val options = listOf(
        Triple(NoteAlignment.LEFT, OrbitGlyph.AlignLeft, "Left to right"),
        Triple(NoteAlignment.RIGHT, OrbitGlyph.AlignRight, "Right to left"),
        Triple(NoteAlignment.CENTER, OrbitGlyph.AlignCenter, "Middle out"),
        Triple(NoteAlignment.MIDDLE, OrbitGlyph.AlignMiddle, "Perfectly in the middle"),
    )
    val currentGlyph = options.first { it.first == vm.alignment }.second
    Box {
        ToolButton("Alignment", onClick = { open = true }) { OrbitIcon(currentGlyph, contentDescription = null) }
        DropdownMenu(
            expanded = open,
            onDismissRequest = { open = false },
            shape = RoundedCornerShape(18.dp),
            containerColor = OrbitSurfaces.dialogColor(),
        ) {
            options.forEach { (value, glyph, label) ->
                DropdownMenuItem(
                    text = { Text(label) },
                    leadingIcon = { OrbitIcon(glyph, contentDescription = null, size = 20.dp) },
                    trailingIcon = if (vm.alignment == value) {
                        { OrbitIcon(OrbitGlyph.Check, contentDescription = "Selected", size = 18.dp, tint = MaterialTheme.colorScheme.primary) }
                    } else null,
                    onClick = {
                        vm.changeAlignment(value)
                        open = false
                    },
                )
            }
        }
    }
}

@Composable
private fun FontTool(vm: StandardEditorViewModel) {
    var open by rememberSaveable { mutableStateOf(false) }
    val currentFont = vm.activeFont
    Box {
        ToolButton("Font", onClick = { open = true }) {
            Text("Aa", style = MaterialTheme.typography.titleMedium.copy(fontFamily = currentFont.family()))
        }
        DropdownMenu(
            expanded = open,
            onDismissRequest = { open = false },
            shape = RoundedCornerShape(18.dp),
            containerColor = OrbitSurfaces.dialogColor(),
            modifier = Modifier.heightIn(max = 320.dp),
        ) {
            NoteFont.entries.forEach { font ->
                DropdownMenuItem(
                    text = { Text(font.label, style = MaterialTheme.typography.bodyLarge.copy(fontFamily = font.family())) },
                    trailingIcon = if (currentFont == font) {
                        { OrbitIcon(OrbitGlyph.Check, contentDescription = "Selected", size = 18.dp, tint = MaterialTheme.colorScheme.primary) }
                    } else null,
                    onClick = {
                        vm.changeFont(font)
                        open = false
                    },
                )
            }
        }
    }
}

@Composable
private fun BackgroundTool(vm: StandardEditorViewModel) {
    var open by rememberSaveable { mutableStateOf(false) }
    val options = listOf(
        StandardBackground.DEFAULT to "Default",
        StandardBackground.SOLID to "Solid color",
        StandardBackground.COLLEGE_RULED to "College-ruled",
    )
    Box {
        ToolButton("Background", onClick = { open = true }) {
            BackgroundIcon(vm.background, size = 22.dp)
        }
        DropdownMenu(
            expanded = open,
            onDismissRequest = { open = false },
            shape = RoundedCornerShape(18.dp),
            containerColor = OrbitSurfaces.dialogColor(),
        ) {
            Text(
                "Page style",
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp),
            )
            options.forEach { (value, label) ->
                DropdownMenuItem(
                    text = { Text(label) },
                    leadingIcon = { BackgroundIcon(value, size = 20.dp) },
                    trailingIcon = if (vm.background == value) {
                        { OrbitIcon(OrbitGlyph.Check, contentDescription = "Selected", size = 18.dp, tint = MaterialTheme.colorScheme.primary) }
                    } else null,
                    onClick = {
                        vm.changeBackground(value)
                        open = false
                    },
                )
            }
        }
    }
}

@Composable
private fun BackgroundIcon(background: StandardBackground, size: androidx.compose.ui.unit.Dp) {
    when (background) {
        StandardBackground.DEFAULT -> {
            val tint = LocalContentColor.current
            OrbitLogo(size = size, planetColor = tint, ringColor = tint)
        }
        StandardBackground.SOLID -> OrbitIcon(OrbitGlyph.Paper, contentDescription = null, size = size)
        StandardBackground.COLLEGE_RULED -> OrbitIcon(OrbitGlyph.RuledPaper, contentDescription = null, size = size)
    }
}

@Composable
private fun InsertTool(
    linkEnabled: Boolean,
    onImage: () -> Unit,
    onLink: () -> Unit,
    onDivider: () -> Unit,
    onPageBreak: () -> Unit,
) {
    var open by rememberSaveable { mutableStateOf(false) }
    Box {
        ToolButton("Insert", onClick = { open = true }) { OrbitIcon(OrbitGlyph.Plus, contentDescription = null) }
        DropdownMenu(
            expanded = open,
            onDismissRequest = { open = false },
            shape = RoundedCornerShape(18.dp),
            containerColor = OrbitSurfaces.dialogColor(),
        ) {
            listOf(
                Triple("Image", OrbitGlyph.Image, true to onImage),
                Triple("Link", OrbitGlyph.Link, linkEnabled to onLink),
                Triple("Horizontal line", OrbitGlyph.HRule, true to onDivider),
                Triple("Page number", OrbitGlyph.Doc, true to onPageBreak),
            ).forEach { (label, glyph, enabledAction) ->
                val (enabled, action) = enabledAction
                DropdownMenuItem(
                    text = { Text(label) },
                    leadingIcon = { OrbitIcon(glyph, contentDescription = null, size = 20.dp) },
                    enabled = enabled,
                    onClick = {
                        open = false
                        action()
                    },
                )
            }
        }
    }
}

/** Kept for callers and tests; the shared rules live in [LinkMarkup.normalizeUrl]. */
internal fun normalizeLink(raw: String): String? = LinkMarkup.normalizeUrl(raw)
