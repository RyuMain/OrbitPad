package com.example.orbitpad.ui.editor.links

import android.content.ActivityNotFoundException
import android.content.Intent
import android.widget.Toast
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.input.TransformedText
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.DialogProperties
import androidx.core.net.toUri
import com.example.orbitpad.domain.content.LinkMarkup
import com.example.orbitpad.domain.content.TextEdit
import com.example.orbitpad.domain.content.TextLink
import com.example.orbitpad.ui.components.OrbitDialogTitle
import com.example.orbitpad.ui.components.OrbitGlyph
import com.example.orbitpad.ui.components.OrbitIcon
import com.example.orbitpad.ui.components.OrbitMotion
import com.example.orbitpad.ui.components.OrbitSurfaces
import com.example.orbitpad.ui.security.rememberLockManager

// ── State ────────────────────────────────────────────────────────────────────

/**
 * Editable text with links laid over it. The field edits the visible text only; links are
 * tracked as ranges and written back as inline `[label](url)` markup (see [LinkMarkup]).
 */
@Stable
class LinkableTextState(raw: String = "") {
    var value by mutableStateOf(TextFieldValue(""))
        private set
    var links by mutableStateOf<List<TextLink>>(emptyList())
        private set

    /** The stored form (visible text + link markup). */
    var raw by mutableStateOf("")
        private set

    var focused by mutableStateOf(false)
        internal set
    var readOnly by mutableStateOf(false)
        internal set

    /** Called with the new stored form whenever the text or its links change. */
    internal var onRawChange: (String) -> Unit = {}

    init {
        load(raw)
    }

    /** Replaces the content (keeps the cursor where it was when possible). */
    fun load(newRaw: String) {
        val decoded = LinkMarkup.decode(newRaw)
        val len = decoded.text.length
        val sel = value.selection
        value = TextFieldValue(decoded.text, TextRange(sel.start.coerceIn(0, len), sel.end.coerceIn(0, len)))
        links = decoded.links
        raw = newRaw
    }

    fun onValueChange(new: TextFieldValue) {
        val old = value
        if (new.text == old.text) {
            value = new
            return
        }
        val edit = LinkMarkup.diff(old.text, new.text)
        val shifted = LinkMarkup.shift(links, edit)
        commit(new, LinkMarkup.autoLink(new.text, shifted, edit))
    }

    /** Links an address typed just before the cursor (when focus moves on, e.g. after Enter). */
    fun autoLinkAtCursor() {
        if (readOnly) return
        val next = LinkMarkup.autoLinkBefore(value.text, links, value.selection.max)
        if (next != links) commit(value, next)
    }

    val selectedText: String
        get() {
            val sel = value.selection
            return if (sel.collapsed) "" else value.text.substring(sel.min, sel.max)
        }

    /** The link the cursor (or selection) sits in, if any. */
    fun linkAtCursor(): TextLink? {
        val sel = value.selection
        return links.firstOrNull { sel.min >= it.start && sel.max <= it.end }
    }

    /** Links the selection when [text] matches it; otherwise inserts [text] as a new link at the cursor. */
    fun insertLink(text: String, url: String) {
        val sel = value.selection
        val current = value.text
        val start = sel.min.coerceIn(0, current.length)
        val end = sel.max.coerceIn(start, current.length)
        if (start != end && current.substring(start, end) == text) {
            commit(value, LinkMarkup.without(links, start, end) + TextLink(start, end, url))
            return
        }
        replaceRange(start, end, text, url)
    }

    /** Changes the text and address of the link under the cursor. */
    fun updateLinkAtCursor(text: String, url: String) {
        val link = linkAtCursor() ?: return
        replaceRange(link.start, link.end, text, url)
    }

    fun removeLinkAtCursor() {
        val link = linkAtCursor() ?: return
        commit(value, links - link)
    }

    private fun replaceRange(start: Int, end: Int, text: String, url: String) {
        val current = value.text
        val newText = current.substring(0, start) + text + current.substring(end)
        val edit = TextEdit(start, end - start, text.length)
        val shifted = LinkMarkup.without(LinkMarkup.shift(links, edit), start, start + text.length)
        val linked = (shifted + TextLink(start, start + text.length, url)).sortedBy { it.start }
        commit(TextFieldValue(newText, TextRange(start + text.length)), linked)
    }

    private fun commit(newValue: TextFieldValue, newLinks: List<TextLink>) {
        value = newValue
        links = newLinks
        val encoded = LinkMarkup.encode(newValue.text, newLinks)
        if (encoded != raw) {
            raw = encoded
            onRawChange(encoded)
        }
    }
}

/** Tracks the link-capable field the user is in, so an editor's "Insert" tool knows where to act. */
@Stable
class LinkFieldController {
    var active by mutableStateOf<LinkableTextState?>(null)
        internal set

    /** The active field while it has keyboard focus. */
    val focusedField: LinkableTextState? get() = active?.takeIf { it.focused }

    fun register(state: LinkableTextState) {
        active = state
    }

    fun unregister(state: LinkableTextState) {
        if (active === state) active = null
    }
}

val LocalLinkFields = staticCompositionLocalOf<LinkFieldController?> { null }

// ── Rendering ────────────────────────────────────────────────────────────────

/** Colors and underlines link ranges without moving any characters. */
class LinkVisualTransformation(
    private val links: List<TextLink>,
    private val color: Color,
    private val baseDecoration: TextDecoration?,
    private val inner: VisualTransformation = VisualTransformation.None,
) : VisualTransformation {
    override fun filter(text: AnnotatedString): TransformedText {
        val base = inner.filter(text)
        if (links.isEmpty()) return base
        val decoration = if (baseDecoration?.contains(TextDecoration.LineThrough) == true) {
            TextDecoration.combine(listOf(TextDecoration.Underline, TextDecoration.LineThrough))
        } else {
            TextDecoration.Underline
        }
        val style = SpanStyle(color = color, textDecoration = decoration)
        val styled = AnnotatedString.Builder(base.text).apply {
            links.forEach { link ->
                if (link.end <= base.text.length) addStyle(style, link.start, link.end)
            }
        }.toAnnotatedString()
        return TransformedText(styled, base.offsetMapping)
    }

    override fun equals(other: Any?): Boolean =
        other is LinkVisualTransformation && other.links == links && other.color == color &&
            other.baseDecoration == baseDecoration && other.inner == inner

    override fun hashCode(): Int = listOf(links, color, baseDecoration, inner).hashCode()
}

/**
 * Plain-text field that supports links: shows `[label](url)` markup in [value] as tappable link
 * text, links typed or pasted web addresses automatically, and registers with [LocalLinkFields] so
 * the editor's Insert tool and link bubble can act on it.
 */
@Composable
fun LinkTextField(
    value: String,
    onValueChange: (String) -> Unit,
    modifier: Modifier = Modifier,
    textStyle: TextStyle = TextStyle.Default,
    readOnly: Boolean = false,
    singleLine: Boolean = false,
    maxLines: Int = if (singleLine) 1 else Int.MAX_VALUE,
    keyboardOptions: KeyboardOptions = KeyboardOptions.Default,
    keyboardActions: KeyboardActions = KeyboardActions.Default,
    cursorBrush: Brush = SolidColor(Color.Black),
    linkColor: Color = MaterialTheme.colorScheme.primary,
    onTextLayout: (TextLayoutResult) -> Unit = {},
    decorationBox: @Composable (innerTextField: @Composable () -> Unit) -> Unit = { it() },
) {
    val state = remember { LinkableTextState(value) }
    // The model changed underneath (undo, Enter stripping a line break, a new row): follow it.
    if (value != state.raw) state.load(value)
    val latestOnChange by rememberUpdatedState(onValueChange)
    SideEffect { state.onRawChange = { latestOnChange(it) } }
    val transformation = remember(state.links, linkColor, textStyle.textDecoration) {
        LinkVisualTransformation(state.links, linkColor, textStyle.textDecoration)
    }
    BasicTextField(
        value = state.value,
        onValueChange = state::onValueChange,
        modifier = modifier.linkField(state, readOnly),
        readOnly = readOnly,
        textStyle = textStyle,
        keyboardOptions = keyboardOptions,
        keyboardActions = keyboardActions,
        singleLine = singleLine,
        maxLines = maxLines,
        visualTransformation = transformation,
        onTextLayout = onTextLayout,
        cursorBrush = cursorBrush,
        decorationBox = decorationBox,
    )
}

/**
 * Connects a text field showing [state] to the editor's [LocalLinkFields]: focus makes it the
 * Insert tool's target, and leaving it links an address typed last.
 */
@Composable
fun Modifier.linkField(state: LinkableTextState, readOnly: Boolean): Modifier {
    val controller = LocalLinkFields.current
    SideEffect { if (state.readOnly != readOnly) state.readOnly = readOnly }
    DisposableEffect(state, controller) {
        onDispose {
            state.focused = false
            controller?.unregister(state)
        }
    }
    return onFocusChanged { focus ->
        val wasFocused = state.focused
        state.focused = focus.isFocused
        if (focus.isFocused) {
            controller?.register(state)
        } else if (wasFocused) {
            state.autoLinkAtCursor()
        }
    }
}

// ── Opening ──────────────────────────────────────────────────────────────────

/** Opens a link in the browser, mail or phone app (without the app lock kicking in on return). */
@Composable
fun rememberLinkOpener(): (String) -> Unit {
    val context = LocalContext.current
    val locks = rememberLockManager()
    return remember(context, locks) {
        { url ->
            if (LinkMarkup.isSafeUrl(url)) {
                locks.allowExternalActivity()
                try {
                    context.startActivity(Intent(Intent.ACTION_VIEW, url.toUri()).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                } catch (_: ActivityNotFoundException) {
                    Toast.makeText(context, "No app can open this link.", Toast.LENGTH_SHORT).show()
                }
            }
        }
    }
}

// ── Toolbar pieces ───────────────────────────────────────────────────────────

/** What the link dialog is doing: adding a link, or editing the one under the cursor. */
data class LinkDialogRequest(
    val initialText: String,
    val initialUrl: String = "",
    val editing: Boolean = false,
    /** Rich text can only change a link's address in place, not its text. */
    val textEditable: Boolean = true,
)

/** Only web, email and phone links are accepted, so a note can't smuggle in other schemes. */
@Composable
fun LinkDialog(
    request: LinkDialogRequest,
    onConfirm: (text: String, url: String) -> Unit,
    onDismiss: () -> Unit,
    properties: DialogProperties = DialogProperties(),
) {
    var text by rememberSaveable { mutableStateOf(request.initialText) }
    var url by rememberSaveable { mutableStateOf(request.initialUrl) }
    val normalized = LinkMarkup.normalizeUrl(url)

    AlertDialog(
        onDismissRequest = onDismiss,
        properties = properties,
        containerColor = OrbitSurfaces.dialogColor(),
        title = {
            OrbitDialogTitle(
                when {
                    request.editing -> "Edit link"
                    request.initialText.isNotEmpty() -> "Link selected text"
                    else -> "Insert link"
                },
                OrbitGlyph.Link,
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                OutlinedTextField(
                    value = text,
                    onValueChange = { text = it.replace("\n", " ") },
                    label = { Text("Text to show") },
                    singleLine = true,
                    enabled = request.textEditable,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth(),
                )
                OutlinedTextField(
                    value = url,
                    onValueChange = { url = it.trim() },
                    label = { Text("Address") },
                    placeholder = { Text("example.com") },
                    singleLine = true,
                    isError = url.isNotEmpty() && normalized == null,
                    supportingText = if (url.isNotEmpty() && normalized == null) {
                        { Text("Use a web address, email (mailto:) or phone (tel:) link") }
                    } else null,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri, imeAction = ImeAction.Done),
                    keyboardActions = KeyboardActions(onDone = { normalized?.let { onConfirm(text.ifBlank { url }, it) } }),
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        },
        confirmButton = {
            Button(
                onClick = { normalized?.let { onConfirm(text.ifBlank { url }, it) } },
                enabled = normalized != null,
                shape = RoundedCornerShape(14.dp),
            ) { Text(if (request.editing) "Save" else "Insert") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    )
}

/** The "Insert" toolbar tool: a menu of things to insert (currently a link). */
@Composable
fun InsertToolButton(
    enabled: Boolean,
    onLink: () -> Unit,
    modifier: Modifier = Modifier,
    contentColor: Color = MaterialTheme.colorScheme.primary,
) {
    var open by remember { mutableStateOf(false) }
    Box(modifier) {
        TextButton(onClick = { open = true }, enabled = enabled) {
            OrbitIcon(OrbitGlyph.Plus, contentDescription = null, size = 16.dp, tint = if (enabled) contentColor else contentColor.copy(alpha = 0.38f))
            Spacer(Modifier.width(6.dp))
            Text("Insert", style = MaterialTheme.typography.labelLarge, color = if (enabled) contentColor else contentColor.copy(alpha = 0.38f))
        }
        DropdownMenu(
            expanded = open,
            onDismissRequest = { open = false },
            shape = RoundedCornerShape(18.dp),
            containerColor = OrbitSurfaces.dialogColor(),
        ) {
            DropdownMenuItem(
                text = { Text("Link") },
                leadingIcon = { OrbitIcon(OrbitGlyph.Link, contentDescription = null, size = 20.dp) },
                onClick = {
                    open = false
                    onLink()
                },
            )
        }
    }
}

/** Google Docs-style bubble for the link under the cursor: its address, Open, Edit and Remove. */
@Composable
fun LinkBubble(
    url: String,
    onOpen: () -> Unit,
    onEdit: (() -> Unit)?,
    onRemove: (() -> Unit)?,
    modifier: Modifier = Modifier,
) {
    Surface(
        shape = RoundedCornerShape(50),
        color = OrbitSurfaces.panelColor(),
        border = OrbitSurfaces.panelBorder(),
        shadowElevation = OrbitSurfaces.panelShadow(),
        modifier = modifier,
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.padding(start = 14.dp, end = 4.dp),
        ) {
            OrbitIcon(OrbitGlyph.Link, contentDescription = null, size = 16.dp, tint = MaterialTheme.colorScheme.primary)
            Text(
                displayUrl(url),
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.primary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier
                    .padding(start = 8.dp)
                    .widthIn(max = 180.dp)
                    .clip(RoundedCornerShape(6.dp))
                    .clickable(role = Role.Button, onClickLabel = "Open link", onClick = onOpen),
            )
            TextButton(onClick = onOpen) { Text("Open", style = MaterialTheme.typography.labelLarge) }
            if (onEdit != null) {
                IconButton(onClick = onEdit, modifier = Modifier.size(40.dp)) {
                    OrbitIcon(OrbitGlyph.Edit, contentDescription = "Edit link", size = 17.dp)
                }
            }
            if (onRemove != null) {
                IconButton(onClick = onRemove, modifier = Modifier.size(40.dp)) {
                    OrbitIcon(OrbitGlyph.Close, contentDescription = "Remove link", size = 16.dp)
                }
            }
        }
    }
}

private fun displayUrl(url: String): String =
    url.removePrefix("https://").removePrefix("http://").removePrefix("mailto:").removePrefix("tel:").removeSuffix("/")

/**
 * Docked above the keyboard in plain-text editors (Checklist, Flight Log, Airlock): the Insert
 * tool while typing, plus the bubble for a link under the cursor. Hidden when no linkable field
 * has focus.
 */
@Composable
fun LinkToolsDock(
    controller: LinkFieldController,
    isViewerMode: Boolean,
    modifier: Modifier = Modifier,
    showInsert: Boolean = true,
    dialogProperties: DialogProperties = DialogProperties(),
) {
    val openLink = rememberLinkOpener()
    var dialog by remember { mutableStateOf<Pair<LinkableTextState, LinkDialogRequest>?>(null) }
    val field = controller.focusedField
    val canEdit = field != null && !field.readOnly && !isViewerMode
    val link = field?.linkAtCursor()

    AnimatedVisibility(
        visible = field != null && (link != null || (showInsert && canEdit)),
        enter = fadeIn(OrbitMotion.enter(durationMillis = 160)) + slideInVertically(OrbitMotion.enter()) { it / 3 },
        exit = fadeOut(OrbitMotion.exit(durationMillis = 120)) + slideOutVertically(OrbitMotion.exit()) { it / 3 },
        modifier = modifier,
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End),
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 8.dp),
        ) {
            if (field != null && link != null) {
                LinkBubble(
                    url = link.url,
                    onOpen = { openLink(link.url) },
                    onEdit = if (canEdit) {
                        {
                            val text = field.value.text.substring(link.start, link.end)
                            dialog = field to LinkDialogRequest(text, link.url, editing = true)
                        }
                    } else null,
                    onRemove = if (canEdit) field::removeLinkAtCursor else null,
                    modifier = Modifier.weight(1f, fill = false),
                )
            }
            if (field != null && showInsert && canEdit) {
                Surface(
                    shape = RoundedCornerShape(50),
                    color = OrbitSurfaces.panelColor(),
                    border = OrbitSurfaces.panelBorder(),
                    shadowElevation = OrbitSurfaces.panelShadow(),
                ) {
                    InsertToolButton(
                        enabled = true,
                        onLink = { dialog = field to LinkDialogRequest(field.selectedText) },
                        modifier = Modifier.padding(horizontal = 2.dp),
                    )
                }
            }
        }
    }

    dialog?.let { (target, request) ->
        LinkDialog(
            request = request,
            properties = dialogProperties,
            onConfirm = { text, url ->
                if (request.editing) target.updateLinkAtCursor(text, url) else target.insertLink(text, url)
                dialog = null
            },
            onDismiss = { dialog = null },
        )
    }
}

/**
 * Hosts a plain-text editor's links: provides [LocalLinkFields] to the fields inside [content] and
 * docks [LinkToolsDock] at the bottom (keep [modifier]'s IME padding so it sits above the keyboard).
 */
@Composable
fun LinkDockHost(
    isViewerMode: Boolean,
    modifier: Modifier = Modifier,
    controller: LinkFieldController = remember { LinkFieldController() },
    showInsert: Boolean = true,
    dialogProperties: DialogProperties = DialogProperties(),
    content: @Composable BoxScope.() -> Unit,
) {
    CompositionLocalProvider(LocalLinkFields provides controller) {
        Box(modifier) {
            content()
            LinkToolsDock(
                controller = controller,
                isViewerMode = isViewerMode,
                showInsert = showInsert,
                dialogProperties = dialogProperties,
                modifier = Modifier.align(Alignment.BottomCenter),
            )
        }
    }
}

/** Opens the Insert → Link dialog for whichever linkable field was last focused (used by toolbars). */
@Composable
fun rememberInsertLinkAction(
    controller: LinkFieldController,
    dialogProperties: DialogProperties = DialogProperties(),
    fallback: () -> LinkableTextState? = { null },
): () -> Unit {
    var dialog by remember { mutableStateOf<Pair<LinkableTextState, LinkDialogRequest>?>(null) }
    dialog?.let { (target, request) ->
        LinkDialog(
            request = request,
            properties = dialogProperties,
            onConfirm = { text, url ->
                target.insertLink(text, url)
                dialog = null
            },
            onDismiss = { dialog = null },
        )
    }
    return {
        (controller.active ?: fallback())?.let { field -> dialog = field to LinkDialogRequest(field.selectedText) }
    }
}
