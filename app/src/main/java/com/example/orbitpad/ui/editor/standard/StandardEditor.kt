package com.example.orbitpad.ui.editor.standard

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInWindow
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.style.LineHeightStyle
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil3.compose.AsyncImage
import com.example.orbitpad.domain.content.NoteAlignment
import com.example.orbitpad.domain.content.NoteFont
import com.example.orbitpad.domain.content.StandardBackground
import com.example.orbitpad.ui.components.OrbitGlyph
import com.example.orbitpad.ui.components.OrbitIcon
import com.example.orbitpad.ui.editor.ChecklistRow
import com.example.orbitpad.ui.editor.NoteTitleField
import com.example.orbitpad.domain.content.LinkMarkup
import com.example.orbitpad.ui.components.OrbitMotion
import com.example.orbitpad.ui.editor.links.LinkBubble
import com.example.orbitpad.ui.editor.links.LinkDialog
import com.example.orbitpad.ui.editor.links.LinkDialogRequest
import com.example.orbitpad.ui.editor.links.LinkFieldController
import com.example.orbitpad.ui.editor.links.LinkableTextState
import com.example.orbitpad.ui.editor.links.LocalLinkFields
import com.example.orbitpad.ui.editor.links.rememberLinkOpener
import com.example.orbitpad.ui.tour.LocalActiveTourStop
import com.mohamedrejeb.richeditor.annotation.ExperimentalRichTextApi
import com.mohamedrejeb.richeditor.model.RichSpanStyle
import com.mohamedrejeb.richeditor.ui.BasicRichTextEditor
import kotlinx.coroutines.flow.drop
import java.io.File

/** Window-relative layout metrics observed by college-ruled PaperBackground to align lines. */
@Stable
class RuledPaperWindowState {
    var topBarBottomInWindow by mutableFloatStateOf(Float.NaN)
    var titleBottomInWindow by mutableFloatStateOf(Float.NaN)
    var bodyFallbackTopInWindow by mutableFloatStateOf(Float.NaN)
    var textBaselineInWindow by mutableFloatStateOf(Float.NaN)
    var lineSpacingPx by mutableFloatStateOf(Float.NaN)
    var extendAboveTitle by mutableStateOf(false)
}

/** Bullet/number indent for rich-text lists (library default is 38). */
private const val LIST_INDENT = 24

private data class BlockLineMetrics(
    val topInWindow: Float = Float.NaN,
    val firstBaseline: Float = Float.NaN,
    val lineStep: Float = Float.NaN,
)

fun NoteFont.family(): FontFamily = when (this) {
    NoteFont.SANS -> FontFamily.SansSerif
    NoteFont.SERIF -> FontFamily.Serif
    NoteFont.MONO -> FontFamily.Monospace
    NoteFont.SCRIPT -> FontFamily.Cursive
    NoteFont.ELEGANT_LIGHT -> FontFamily(android.graphics.Typeface.create("sans-serif-light", android.graphics.Typeface.NORMAL))
    NoteFont.EXECUTIVE_MEDIUM -> FontFamily(android.graphics.Typeface.create("sans-serif-medium", android.graphics.Typeface.NORMAL))
    NoteFont.ACADEMIC_SERIF -> FontFamily.Serif
    NoteFont.SLAB_SERIF -> FontFamily(android.graphics.Typeface.create("sans-serif-slab", android.graphics.Typeface.NORMAL))
    NoteFont.CONDENSED -> FontFamily(android.graphics.Typeface.create("sans-serif-condensed", android.graphics.Typeface.NORMAL))
    NoteFont.CONDENSED_LIGHT -> FontFamily(android.graphics.Typeface.create("sans-serif-condensed-light", android.graphics.Typeface.NORMAL))
    NoteFont.CASUAL -> FontFamily(android.graphics.Typeface.create("casual", android.graphics.Typeface.NORMAL))
    NoteFont.ROUNDED -> FontFamily(android.graphics.Typeface.create("sans-serif-rounded", android.graphics.Typeface.NORMAL))
    NoteFont.SMALL_CAPS -> FontFamily(android.graphics.Typeface.create("sans-serif-smallcaps", android.graphics.Typeface.NORMAL))
    NoteFont.HEADLINE_BLACK -> FontFamily(android.graphics.Typeface.create("sans-serif-black", android.graphics.Typeface.BOLD))
    NoteFont.SERIF_MONO -> FontFamily(android.graphics.Typeface.create("serif-monospace", android.graphics.Typeface.NORMAL))
    NoteFont.VINTAGE_TYPEWRITER -> FontFamily.Monospace
    NoteFont.GOTHIC_CALLIGRAPHY -> FontFamily.Cursive
    NoteFont.MINIMALIST_THIN -> FontFamily(android.graphics.Typeface.create("sans-serif-thin", android.graphics.Typeface.NORMAL))
    NoteFont.SUBHEAD_SEMI -> FontFamily(android.graphics.Typeface.create("sans-serif-medium", android.graphics.Typeface.BOLD))
    NoteFont.JOURNAL_CURSIVE -> FontFamily(android.graphics.Typeface.create("cursive", android.graphics.Typeface.ITALIC))
    NoteFont.FORMAL_CORPORATE -> FontFamily(android.graphics.Typeface.create("sans-serif-black", android.graphics.Typeface.BOLD))
}

fun NoteAlignment.textAlign(): TextAlign = when (this) {
    NoteAlignment.LEFT -> TextAlign.Left
    NoteAlignment.RIGHT -> TextAlign.Right
    NoteAlignment.CENTER, NoteAlignment.MIDDLE -> TextAlign.Center
}

@Composable
fun StandardEditor(
    vm: StandardEditorViewModel,
    contentPadding: PaddingValues,
    modifier: Modifier = Modifier,
    ruledState: RuledPaperWindowState? = null,
    isViewerMode: Boolean = false,
) {
    var toolsOpen by rememberSaveable { mutableStateOf(false) }
    // Once a tool has been used the toolbox stays open while typing (e.g. Bold on, type, Bold off);
    // an untouched toolbox still tucks itself away as soon as writing resumes.
    var toolsInUse by rememberSaveable { mutableStateOf(false) }
    val activeTourStop = LocalActiveTourStop.current
    LaunchedEffect(activeTourStop) {
        if (activeTourStop?.requiresToolboxCollapsed == true) {
            toolsOpen = false
            toolsInUse = false
        }
    }
    LaunchedEffect(vm) {
        snapshotFlow { vm.title to vm.plainText() }
            .drop(1)
            .collect { if (!toolsInUse) toolsOpen = false }
    }
    val textAlign = vm.alignment.textAlign()
    val isRuled = vm.background == StandardBackground.COLLEGE_RULED
    val baseBodyStyle = MaterialTheme.typography.bodyLarge.copy(
        color = LocalContentColor.current,
        fontFamily = vm.font.family(),
        textAlign = textAlign,
    )
    // On ruled paper every line, wrapped or after Enter, must be exactly one rule tall. Compose's
    // default trims the line-height padding above each paragraph's first line and below its last,
    // so each Enter would pull the next paragraph ~a quarter line up off the rules.
    val bodyStyle = if (isRuled) {
        baseBodyStyle.copy(
            lineHeightStyle = LineHeightStyle(
                alignment = LineHeightStyle.Alignment.Proportional,
                trim = LineHeightStyle.Trim.None,
            ),
        )
    } else {
        baseBodyStyle
    }
    val density = LocalDensity.current
    val defaultLineHeightPx = with(density) { bodyStyle.lineHeight.toPx() }
    val blockMetrics = remember { mutableStateMapOf<String, BlockLineMetrics>() }

    fun syncRuledMetrics() {
        val target = ruledState ?: return
        target.extendAboveTitle = vm.alignment == NoteAlignment.MIDDLE
        val refId = vm.activeTextBlockId?.takeIf { it in blockMetrics }
            ?: vm.blocks.firstOrNull { it is TextEditorBlock && it.id in blockMetrics }?.id
        val metrics = refId?.let(blockMetrics::get)
        if (metrics != null && !metrics.topInWindow.isNaN() && !metrics.firstBaseline.isNaN()) {
            target.textBaselineInWindow = metrics.topInWindow + metrics.firstBaseline
            target.lineSpacingPx = metrics.lineStep.takeIf { !it.isNaN() && it > 0f } ?: defaultLineHeightPx
        } else if (!target.bodyFallbackTopInWindow.isNaN()) {
            target.textBaselineInWindow = target.bodyFallbackTopInWindow + with(density) { 18.5.sp.toPx() }
            target.lineSpacingPx = defaultLineHeightPx
        }
    }

    SideEffect {
        if (isRuled) syncRuledMetrics()
    }

    val linkFields = remember { LinkFieldController() }
    CompositionLocalProvider(LocalLinkFields provides linkFields) {
        Column(
            modifier
                .fillMaxSize()
                .padding(contentPadding)
                .consumeWindowInsets(contentPadding)
                .imePadding(),
        ) {
            BoxWithConstraints(
                Modifier
                    .weight(1f)
                    .onGloballyPositioned { coords ->
                        ruledState?.topBarBottomInWindow = coords.positionInWindow().y
                    },
            ) {
                val viewport = maxHeight
                Column(
                    verticalArrangement = if (vm.alignment == NoteAlignment.MIDDLE) Arrangement.Center else Arrangement.Top,
                    modifier = Modifier
                        .fillMaxWidth()
                        .verticalScroll(rememberScrollState())
                        .heightIn(min = viewport)
                        .padding(
                            start = if (isRuled) 58.dp else 24.dp,
                            end = 24.dp,
                            top = 8.dp,
                            bottom = 8.dp,
                        ),
                ) {
                    NoteTitleField(
                        value = vm.title,
                        onValueChange = vm::updateTitle,
                        titleStyle = vm.titleStyle,
                        onTitleStyleChange = vm::updateTitleStyle,
                        onFocusChange = { if (it) vm.onTitleFocused() },
                        textAlign = textAlign,
                        onDone = vm::focusEnd,
                        readOnly = isViewerMode,
                        modifier = Modifier.onGloballyPositioned { coords ->
                            ruledState?.titleBottomInWindow = coords.positionInWindow().y + coords.size.height
                        },
                    )
                    // Ruled paper keeps its measured gap so text stays on the lines.
                    Spacer(Modifier.height(if (isRuled) 12.dp else 16.dp))

                    Column(
                        Modifier
                            .fillMaxWidth()
                            .onGloballyPositioned { coords ->
                                ruledState?.bodyFallbackTopInWindow = coords.positionInWindow().y
                                if (isRuled) syncRuledMetrics()
                            },
                    ) {
                        var page = 1
                        vm.blocks.forEach { block ->
                        key(block.id) {
                            when (block) {
                                is TextEditorBlock -> TextBlockEditor(
                                    vm = vm,
                                    block = block,
                                    style = bodyStyle,
                                    isRuled = isRuled,
                                    defaultLineHeightPx = defaultLineHeightPx,
                                    onMetricsChanged = { metrics ->
                                        blockMetrics[block.id] = metrics
                                        if (isRuled) syncRuledMetrics()
                                    },
                                    isViewerMode = isViewerMode,
                                )
                                is ChecklistEditorBlock -> ChecklistBlockEditor(vm, block, bodyStyle, isRuled, isViewerMode)
                                is DividerEditorBlock -> RemovableBlock(vm, block.id, "divider", isViewerMode) {
                                    HorizontalDivider(
                                        Modifier.padding(vertical = if (isRuled) 11.5.dp else 14.dp),
                                        color = MaterialTheme.colorScheme.outline,
                                    )
                                }
                                is ImageEditorBlock -> RemovableBlock(vm, block.id, "image", isViewerMode) {
                                    AsyncImage(
                                        model = File(block.path),
                                        contentDescription = "Inserted image",
                                        contentScale = ContentScale.FillWidth,
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(vertical = 10.dp)
                                            .clip(RoundedCornerShape(18.dp)),
                                    )
                                }
                                is PageBreakEditorBlock -> {
                                    page++
                                    val number = page
                                    RemovableBlock(vm, block.id, "page break", isViewerMode) { PageMarker(number) }
                                }
                            }
                        }
                        }
                    }

                    // Tapping the empty space below the note places the cursor at the end (editing only).
                    Box(
                        Modifier
                            .fillMaxWidth()
                            .height(160.dp)
                            .clickable(
                                enabled = !isViewerMode,
                                interactionSource = remember { MutableInteractionSource() },
                                indication = null,
                                onClick = vm::focusEnd,
                            ),
                    )
                }
            }

            StandardLinkBubble(vm, linkFields, isViewerMode)
            if (!isViewerMode) {
                EditorToolsBar(
                    vm = vm,
                    expanded = toolsOpen,
                    onExpandedChange = {
                        toolsOpen = it
                        if (!it) toolsInUse = false
                    },
                    onToolUsed = { toolsInUse = true },
                )
            }
        }
    }
}

/** Open / Edit / Remove for the link under the cursor (rich text, or a checklist row in the note). */
@Composable
private fun StandardLinkBubble(vm: StandardEditorViewModel, linkFields: LinkFieldController, isViewerMode: Boolean) {
    val openLink = rememberLinkOpener()
    // The request plus the checklist field it edits (null = the rich-text link), captured on open
    // because focus can move while the dialog is up.
    var dialog by remember { mutableStateOf<Pair<LinkDialogRequest, LinkableTextState?>?>(null) }
    val richUrl = vm.activeLinkUrl
    val field = linkFields.focusedField
    val fieldLink = if (richUrl == null) field?.linkAtCursor() else null
    val canEdit = !isViewerMode && field?.readOnly != true

    AnimatedVisibility(
        visible = richUrl != null || fieldLink != null,
        enter = fadeIn(OrbitMotion.enter(durationMillis = 160)),
        exit = fadeOut(OrbitMotion.exit(durationMillis = 120)),
    ) {
        Box(
            contentAlignment = Alignment.CenterEnd,
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 12.dp, end = 12.dp, top = 6.dp),
        ) {
            when {
                richUrl != null -> LinkBubble(
                    url = richUrl,
                    onOpen = { openLink(richUrl) },
                    onEdit = if (!isViewerMode) {
                        { dialog = LinkDialogRequest(vm.activeLinkText, richUrl, editing = true, textEditable = false) to null }
                    } else null,
                    onRemove = if (!isViewerMode) vm::removeActiveLink else null,
                )
                field != null && fieldLink != null -> LinkBubble(
                    url = fieldLink.url,
                    onOpen = { openLink(fieldLink.url) },
                    onEdit = if (canEdit) {
                        {
                            val text = field.value.text.substring(fieldLink.start, fieldLink.end)
                            dialog = LinkDialogRequest(text, fieldLink.url, editing = true) to field
                        }
                    } else null,
                    onRemove = if (canEdit) field::removeLinkAtCursor else null,
                )
            }
        }
    }

    dialog?.let { (request, target) ->
        LinkDialog(
            request = request,
            onConfirm = { text, url ->
                if (target == null) vm.updateActiveLink(url) else target.updateLinkAtCursor(text, url)
                dialog = null
            },
            onDismiss = { dialog = null },
        )
    }
}

@OptIn(ExperimentalRichTextApi::class)
@Composable
private fun TextBlockEditor(
    vm: StandardEditorViewModel,
    block: TextEditorBlock,
    style: androidx.compose.ui.text.TextStyle,
    isRuled: Boolean,
    defaultLineHeightPx: Float,
    onMetricsChanged: (BlockLineMetrics) -> Unit,
    isViewerMode: Boolean,
) {
    val requester = remember { FocusRequester() }
    val isOnlyEmptyBlock = vm.blocks.size == 1 && block.state.annotatedString.text.isEmpty()
    // Theme the library defaults: pure-blue links are unreadable on Deep Orbit, and the stock
    // 38sp list indent pushes bullets far from the text margin on a phone.
    val linkColor = MaterialTheme.colorScheme.primary
    // Setters re-layout the text, so only assign on change (otherwise every recomposition loops).
    SideEffect {
        if (block.state.config.linkColor != linkColor) block.state.config.linkColor = linkColor
        if (block.state.config.listIndent != LIST_INDENT) block.state.config.listIndent = LIST_INDENT
    }
    val density = LocalDensity.current
    var topInWindow by remember { mutableFloatStateOf(Float.NaN) }
    var firstBaseline by remember { mutableFloatStateOf(Float.NaN) }
    var lineStep by remember { mutableFloatStateOf(Float.NaN) }
    var lineCount by remember { mutableIntStateOf(1) }
    val effectiveStepPx = lineStep.takeIf { !it.isNaN() && it > 0f } ?: defaultLineHeightPx
    val ruledMinHeight = with(density) { (lineCount * effectiveStepPx).toDp() }
    val layoutHolder = remember { arrayOfNulls<TextLayoutResult>(1) }
    val openLink = rememberLinkOpener()

    // Typed or pasted web addresses become links once the word is finished (space, Enter, paste).
    LaunchedEffect(block.state, isViewerMode) {
        if (isViewerMode) return@LaunchedEffect
        var previous = block.state.annotatedString.text
        snapshotFlow { block.state.annotatedString.text }.collect { text ->
            val edit = LinkMarkup.diff(previous, text)
            previous = text
            val found = LinkMarkup.autoLink(text, emptyList(), edit)
            found.forEach { candidate ->
                val state = block.state
                if (candidate.end > state.annotatedString.text.length) return@forEach
                val alreadyLinked = state.getRichSpanStyle(TextRange(candidate.start, candidate.start + 1)) is RichSpanStyle.Link ||
                    state.getRichSpanStyle(TextRange(candidate.end - 1, candidate.end)) is RichSpanStyle.Link
                if (!alreadyLinked) {
                    val link = RichSpanStyle.Link(candidate.url)
                    state.addLinkToTextRange(candidate.url, TextRange(candidate.start, candidate.end))
                    // The library leaves the link style pending for the next typed character; clear it
                    // so typing after the address isn't linked too.
                    if (state.selection.collapsed) state.removeRichSpan(link)
                }
            }
        }
    }

    Box(
        Modifier
            .fillMaxWidth()
            .padding(vertical = if (isRuled) 0.dp else 4.dp)
            .heightIn(min = if (isRuled) ruledMinHeight else 0.dp),
    ) {
        if (isOnlyEmptyBlock) {
            Text(
                "Start writing…",
                style = style.copy(color = LocalContentColor.current.copy(alpha = 0.35f)),
                modifier = Modifier.fillMaxWidth(),
            )
        }
        BasicRichTextEditor(
            state = block.state,
            // Read-only rather than disabled: a disabled editor fades every coloured span (links,
            // text colours, highlights), which made links look dead in viewer mode.
            readOnly = isViewerMode,
            textStyle = style,
            cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
            onTextLayout = { layout ->
                layoutHolder[0] = layout
                if (layout.lineCount >= 1) {
                    lineCount = layout.lineCount
                    firstBaseline = layout.getLineBaseline(0)
                    lineStep = if (layout.lineCount >= 2) {
                        (layout.getLineBaseline(1) - firstBaseline).takeIf { it > 0f } ?: Float.NaN
                    } else {
                        Float.NaN
                    }
                    onMetricsChanged(BlockLineMetrics(topInWindow, firstBaseline, lineStep))
                }
            },
            modifier = Modifier
                .fillMaxWidth()
                .onGloballyPositioned { coords ->
                    topInWindow = coords.positionInWindow().y
                    onMetricsChanged(BlockLineMetrics(topInWindow, firstBaseline, lineStep))
                }
                .focusRequester(requester)
                .onFocusChanged {
                    if (it.isFocused) vm.onTextBlockFocused(block.id) else vm.onTextBlockBlurred(block.id)
                }
                .then(
                    // Viewer mode: the text isn't editable, so a tap on a link opens it. Watched on
                    // the Initial pass because the read-only text field's own tap handling would
                    // otherwise consume the tap first; drags (scrolling) and long presses (text
                    // selection) are ignored.
                    if (isViewerMode) {
                        Modifier.pointerInput(block.state) {
                            awaitEachGesture {
                                val down = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
                                var moved = false
                                while (true) {
                                    val event = awaitPointerEvent(PointerEventPass.Initial)
                                    if (event.changes.size > 1) moved = true
                                    val change = event.changes.firstOrNull { it.id == down.id } ?: break
                                    if ((change.position - down.position).getDistance() > viewConfiguration.touchSlop) moved = true
                                    if (!change.pressed) {
                                        val quick = change.uptimeMillis - down.uptimeMillis < viewConfiguration.longPressTimeoutMillis
                                        if (!moved && quick) {
                                            val position = change.position
                                            val layout = layoutHolder[0] ?: break
                                            val offset = layout.getOffsetForPosition(position)
                                            val length = block.state.annotatedString.text.length
                                            listOf(offset, offset - 1)
                                                .filter { it in 0 until length && layout.getBoundingBox(it).contains(position) }
                                                .firstNotNullOfOrNull { index ->
                                                    block.state.getRichSpanStyle(TextRange(index, index + 1)) as? RichSpanStyle.Link
                                                }
                                                ?.let { openLink(it.url) }
                                        }
                                        break
                                    }
                                }
                            }
                        }
                    } else {
                        Modifier
                    },
                ),
        )
    }
    LaunchedEffect(vm.pendingFocus) {
        val target = vm.pendingFocus
        if (target != null && target.blockId == block.id && target.rowId == null) {
            requester.requestFocus()
            vm.consumeFocus()
        }
    }
}

@Composable
private fun ChecklistBlockEditor(
    vm: StandardEditorViewModel,
    block: ChecklistEditorBlock,
    style: androidx.compose.ui.text.TextStyle,
    isRuled: Boolean,
    isViewerMode: Boolean,
) {
    Column(Modifier.padding(vertical = if (isRuled) 0.dp else 4.dp)) {
        block.rows.forEach { row ->
            key(row.id) {
                val requester = remember { FocusRequester() }
                ChecklistRow(
                    row = row,
                    focusRequester = requester,
                    onEnter = { vm.onChecklistEnter(block.id, row.id) },
                    onBackspaceWhenEmpty = { vm.onChecklistBackspaceWhenEmpty(block.id, row.id) },
                    textStyle = style.copy(textAlign = TextAlign.Start),
                    placeholder = "List item",
                    ruledStyle = isRuled,
                    onFocusChange = { if (it) vm.onChecklistRowFocused(block.id, row.id) },
                    modifier = Modifier.heightIn(min = if (isRuled) 48.dp else 44.dp),
                    isViewerMode = isViewerMode,
                )
                LaunchedEffect(vm.pendingFocus) {
                    val target = vm.pendingFocus
                    if (target != null && target.blockId == block.id && target.rowId == row.id) {
                        requester.requestFocus()
                        vm.consumeFocus()
                    }
                }
            }
        }
    }
}

/** Non-text block: tap to select, then a small remove button appears. Inert in viewer mode. */
@Composable
private fun RemovableBlock(
    vm: StandardEditorViewModel,
    blockId: String,
    label: String,
    isViewerMode: Boolean,
    content: @Composable () -> Unit,
) {
    val selected = !isViewerMode && vm.selectedBlockId == blockId
    val shape = RoundedCornerShape(18.dp)
    Box(
        Modifier
            .fillMaxWidth()
            .clip(shape)
            .then(if (selected) Modifier.border(1.5.dp, MaterialTheme.colorScheme.primary, shape) else Modifier)
            .clickable(
                enabled = !isViewerMode,
                role = Role.Button,
                onClickLabel = if (selected) "Deselect $label" else "Select $label",
            ) {
                vm.selectedBlockId = if (selected) null else blockId
            },
    ) {
        content()
        if (selected) {
            Surface(
                onClick = { vm.removeBlock(blockId) },
                shape = CircleShape,
                color = MaterialTheme.colorScheme.surfaceContainerHighest,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.error.copy(alpha = 0.6f)),
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(8.dp)
                    .size(32.dp),
            ) {
                Box(contentAlignment = Alignment.Center) {
                    OrbitIcon(OrbitGlyph.Trash, contentDescription = "Remove $label", size = 18.dp, tint = MaterialTheme.colorScheme.error)
                }
            }
        }
    }
}

@Composable
private fun PageMarker(number: Int) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 18.dp),
    ) {
        HorizontalDivider(Modifier.weight(1f), color = MaterialTheme.colorScheme.outlineVariant)
        Text(
            "PAGE $number",
            style = MaterialTheme.typography.labelSmall,
            fontWeight = FontWeight.SemiBold,
            letterSpacing = 1.2.sp,
            color = MaterialTheme.colorScheme.primary,
            modifier = Modifier.padding(horizontal = 14.dp),
        )
        HorizontalDivider(Modifier.weight(1f), color = MaterialTheme.colorScheme.outlineVariant)
    }
}

