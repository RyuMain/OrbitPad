package com.example.orbitpad.ui.editor.flashcards

import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.orbitpad.ui.components.OrbitGlyph
import com.example.orbitpad.ui.components.OrbitIcon
import com.example.orbitpad.ui.components.OrbitSurfaces
import com.example.orbitpad.ui.editor.NoteTitleField
import com.example.orbitpad.ui.editor.standard.family
import kotlinx.coroutines.launch

/** LazyColumn index of the first card (the title comes first). */
private const val CARD_ITEM_OFFSET = 1

/**
 * Flash Cards editor: one cell per card, laid out like Airlock boxes. Tap a cell to write its
 * front and back; style it (words, color, app theme or photo); copy the previous card's look;
 * then Study to flip through the deck in full screen.
 */
@Composable
fun FlashCardEditor(
    vm: FlashCardEditorViewModel,
    contentPadding: PaddingValues,
    snackbar: SnackbarHostState,
    isAstronaut: Boolean = false,
    isViewerMode: Boolean = false,
) {
    val scope = rememberCoroutineScope()
    val listState = rememberLazyListState()
    var styleCardId by rememberSaveable { mutableStateOf<String?>(null) }

    val addCard: (Boolean) -> Unit = { sameStyle ->
        val id = vm.addCard(sameStyle)
        val index = vm.cards.indexOfFirst { it.id == id }
        if (index >= 0) scope.launch { listState.animateScrollToItem(index + CARD_ITEM_OFFSET) }
    }
    val delete: (String) -> Unit = { id ->
        vm.removeCard(id)?.let { (index, removed) ->
            if (!removed.isBlank() || removed.style.photoPath != null) scope.launch {
                val result = snackbar.showSnackbar("Card deleted", actionLabel = "Undo", duration = SnackbarDuration.Long)
                if (result == SnackbarResult.ActionPerformed) vm.restoreCard(index, removed)
            }
        }
    }

    Column(
        Modifier
            .fillMaxSize()
            .padding(contentPadding)
            .consumeWindowInsets(contentPadding)
            .imePadding(),
    ) {
        LazyColumn(
            state = listState,
            verticalArrangement = Arrangement.spacedBy(14.dp),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 120.dp),
            modifier = Modifier.fillMaxSize(),
        ) {
            item(key = "header") {
                Column {
                    NoteTitleField(
                        value = vm.title,
                        onValueChange = vm::updateTitle,
                        titleStyle = vm.titleStyle,
                        onTitleStyleChange = vm::updateTitleStyle,
                        readOnly = isViewerMode,
                        modifier = Modifier.padding(start = 4.dp, end = 4.dp, top = 6.dp, bottom = 8.dp),
                    )
                    DeckToolbar(
                        cardCount = vm.cards.count { !it.isBlank() },
                        canStudy = vm.studyCards.isNotEmpty(),
                        isViewerMode = isViewerMode,
                        onStudy = { vm.startStudy() },
                        onAdd = addCard,
                    )
                }
            }
            itemsIndexed(vm.cards, key = { _, card -> card.id }) { index, card ->
                CardCell(
                    card = card,
                    index = index,
                    count = vm.cards.size,
                    expanded = vm.expandedId == card.id,
                    isAstronaut = isAstronaut,
                    isViewerMode = isViewerMode,
                    pendingFocusId = vm.pendingFocusId,
                    onConsumeFocus = vm::consumeFocus,
                    onToggle = { vm.toggleExpanded(card.id) },
                    onStyle = { styleCardId = card.id },
                    onMatchPrevious = { vm.matchPreviousStyle(card.id) },
                    onApplyToAll = { vm.applyStyleToAll(card.id) },
                    onMove = { delta -> vm.moveCard(card.id, delta) },
                    onDelete = { delete(card.id) },
                    onStudyFromHere = { vm.startStudy(card.id) },
                    modifier = Modifier.animateItem(),
                )
            }
            if (!isViewerMode) {
                item(key = "add") {
                    AddCardRow(
                        canCopyStyle = vm.cards.isNotEmpty(),
                        onAdd = addCard,
                        modifier = Modifier.padding(top = 8.dp),
                    )
                }
            }
        }
    }

    styleCardId?.let { id ->
        val index = vm.cards.indexOfFirst { it.id == id }
        if (index < 0 || isViewerMode) {
            styleCardId = null
        } else {
            FlashCardStyleDialog(
                card = vm.cards[index],
                cardNumber = index + 1,
                cardCount = vm.cards.size,
                isAstronaut = isAstronaut,
                onStyle = { vm.updateStyle(id, it) },
                onPickPhoto = { vm.setPhoto(id, it) },
                onApplyToAll = {
                    vm.applyStyleToAll(id)
                    scope.launch { snackbar.showSnackbar("Style applied to all ${vm.cards.size} cards.") }
                },
                    onDismiss = { styleCardId = null },
            )
        }
    }
}

@Composable
private fun DeckToolbar(
    cardCount: Int,
    canStudy: Boolean,
    isViewerMode: Boolean,
    onStudy: () -> Unit,
    onAdd: (sameStyle: Boolean) -> Unit,
) {
    var addMenu by remember { mutableStateOf(false) }
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        modifier = Modifier
            .fillMaxWidth()
            .height(56.dp)
            .padding(start = 4.dp),
    ) {
        Text(
            if (cardCount == 1) "1 card" else "$cardCount cards",
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.weight(1f),
        )
        Surface(
            onClick = onStudy,
            enabled = canStudy,
            shape = RoundedCornerShape(50),
            color = MaterialTheme.colorScheme.primary.copy(alpha = if (canStudy) 1f else 0.35f),
            contentColor = MaterialTheme.colorScheme.onPrimary,
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.padding(horizontal = 18.dp, vertical = 10.dp),
            ) {
                OrbitIcon(OrbitGlyph.FlashCards, contentDescription = null, size = 18.dp)
                Spacer(Modifier.width(8.dp))
                Text("Study", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold)
            }
        }
        if (!isViewerMode) {
            Box {
                // Tinted accent circle: secondary to the filled Study button beside it.
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .size(40.dp)
                        .clip(CircleShape)
                        .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.18f))
                        .border(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.45f), CircleShape)
                        .clickable(onClickLabel = "Add card", role = Role.Button) { addMenu = true },
                ) {
                    OrbitIcon(OrbitGlyph.Plus, contentDescription = "Add card", size = 18.dp, tint = MaterialTheme.colorScheme.primary)
                }
                DropdownMenu(
                    expanded = addMenu,
                    onDismissRequest = { addMenu = false },
                    shape = RoundedCornerShape(16.dp),
                    containerColor = OrbitSurfaces.dialogColor(),
                    border = OrbitSurfaces.panelBorder(),
                ) {
                    DropdownMenuItem(
                        text = { Text("Blank card") },
                        leadingIcon = { OrbitIcon(OrbitGlyph.Plus, contentDescription = null, size = 18.dp) },
                        onClick = {
                            addMenu = false
                            onAdd(false)
                        },
                    )
                    DropdownMenuItem(
                        text = { Text("Same style as last card") },
                        leadingIcon = { OrbitIcon(OrbitGlyph.Copy, contentDescription = null, size = 18.dp) },
                        onClick = {
                            addMenu = false
                            onAdd(true)
                        },
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun CardCell(
    card: FlashCardState,
    index: Int,
    count: Int,
    expanded: Boolean,
    isAstronaut: Boolean,
    isViewerMode: Boolean,
    pendingFocusId: String?,
    onConsumeFocus: () -> Unit,
    onToggle: () -> Unit,
    onStyle: () -> Unit,
    onMatchPrevious: () -> Unit,
    onApplyToAll: () -> Unit,
    onMove: (Int) -> Unit,
    onDelete: () -> Unit,
    onStudyFromHere: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val haptics = LocalHapticFeedback.current
    val style = card.style
    val colors = rememberFlashCardColors(style, isAstronaut)
    val border = if (expanded) colors.tokens.expandedBorder else colors.tokens.normalBorder
    val shape = RoundedCornerShape(20.dp)

    Surface(
        shape = shape,
        color = Color.Transparent,
        contentColor = colors.text,
        border = BorderStroke(1.dp, border),
        modifier = modifier.fillMaxWidth(),
    ) {
        Box(Modifier.fillMaxWidth()) {
            FlashCardBackground(style, colors)
            Column(Modifier.animateContentSize()) {
                // Compact row: number, front and back preview. Tap opens; long-press opens Style.
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 64.dp)
                        .combinedClickable(
                            onClickLabel = when {
                                expanded -> "Close card"
                                isViewerMode -> "Open card"
                                else -> "Edit card"
                            },
                            onClick = onToggle,
                            onLongClickLabel = "Style card",
                            onLongClick = if (isViewerMode) null else {
                                {
                                    haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                                    onStyle()
                                }
                            },
                        )
                        .padding(start = 16.dp, end = 8.dp, top = 14.dp, bottom = 14.dp),
                ) {
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier
                            .size(36.dp)
                            .clip(CircleShape)
                            .background(colors.accent.copy(alpha = 0.22f))
                            .border(1.dp, colors.accent.copy(alpha = 0.35f), CircleShape),
                    ) {
                        Text(
                            "${index + 1}",
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.SemiBold,
                            color = colors.accent,
                        )
                    }
                    Column(
                        verticalArrangement = Arrangement.spacedBy(2.dp),
                        modifier = Modifier
                            .weight(1f)
                            .padding(start = 14.dp, end = 6.dp),
                    ) {
                        Text(
                            card.front.trim().ifBlank { "New card" },
                            style = MaterialTheme.typography.titleSmall.copy(fontFamily = style.font.family()),
                            fontWeight = if (style.bold) FontWeight.SemiBold else FontWeight.Normal,
                            fontStyle = if (style.italic) FontStyle.Italic else FontStyle.Normal,
                            color = if (card.front.isBlank()) colors.muted else colors.text,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        if (card.back.isNotBlank()) {
                            Text(
                                card.back.trim(),
                                style = MaterialTheme.typography.bodySmall,
                                color = colors.muted,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                    OrbitIcon(
                        OrbitGlyph.Chevron,
                        contentDescription = null,
                        size = 16.dp,
                        tint = colors.muted,
                        modifier = Modifier
                            .padding(horizontal = 6.dp)
                            .rotate(if (expanded) 180f else 0f),
                    )
                }

                if (expanded) {
                    val frontRequester = remember { FocusRequester() }
                    LaunchedEffect(pendingFocusId) {
                        if (pendingFocusId == card.id) {
                            withFrameNanos { }
                            runCatching { frontRequester.requestFocus() }
                            onConsumeFocus()
                        }
                    }
                    Column(Modifier.padding(start = 16.dp, end = 12.dp, bottom = 12.dp)) {
                        HorizontalDivider(color = colors.tokens.divider, modifier = Modifier.padding(bottom = 6.dp))
                        FaceField(
                            caption = "Front",
                            value = card.front,
                            onValueChange = { card.front = it },
                            placeholder = "Question, word or prompt",
                            colors = colors,
                            readOnly = isViewerMode,
                            focusRequester = frontRequester,
                        )
                        HorizontalDivider(color = colors.tokens.divider, modifier = Modifier.padding(start = 64.dp))
                        FaceField(
                            caption = "Back",
                            value = card.back,
                            onValueChange = { card.back = it },
                            placeholder = "Answer (shown when flipped)",
                            colors = colors,
                            readOnly = isViewerMode,
                        )
                        if (!isViewerMode) {
                            CardActions(
                                index = index,
                                count = count,
                                colors = colors,
                                onStyle = onStyle,
                                onMatchPrevious = onMatchPrevious,
                                onApplyToAll = onApplyToAll,
                                onMove = onMove,
                                onDelete = onDelete,
                                onStudyFromHere = onStudyFromHere,
                                onDone = onToggle,
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun FaceField(
    caption: String,
    value: String,
    onValueChange: (String) -> Unit,
    placeholder: String,
    colors: FlashCardColors,
    readOnly: Boolean,
    focusRequester: FocusRequester? = null,
) {
    Row(
        verticalAlignment = Alignment.Top,
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 52.dp),
    ) {
        Text(
            caption,
            style = MaterialTheme.typography.labelMedium,
            color = colors.muted,
            modifier = Modifier
                .width(64.dp)
                .padding(top = 16.dp),
        )
        BasicTextField(
            value = value,
            onValueChange = onValueChange,
            readOnly = readOnly,
            maxLines = 8,
            textStyle = MaterialTheme.typography.bodyLarge.copy(color = colors.text),
            cursorBrush = SolidColor(colors.accent),
            keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
            modifier = Modifier
                .weight(1f)
                .padding(vertical = 14.dp)
                .then(if (focusRequester != null) Modifier.focusRequester(focusRequester) else Modifier),
            decorationBox = { inner ->
                Box {
                    if (value.isEmpty()) {
                        Text(placeholder, style = MaterialTheme.typography.bodyLarge, color = colors.muted.copy(alpha = 0.7f))
                    }
                    inner()
                }
            },
        )
    }
}

@Composable
private fun CardActions(
    index: Int,
    count: Int,
    colors: FlashCardColors,
    onStyle: () -> Unit,
    onMatchPrevious: () -> Unit,
    onApplyToAll: () -> Unit,
    onMove: (Int) -> Unit,
    onDelete: () -> Unit,
    onStudyFromHere: () -> Unit,
    onDone: () -> Unit,
) {
    var menuOpen by remember { mutableStateOf(false) }
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 12.dp),
    ) {
        CellChip(OrbitGlyph.Edit, "Style", colors, onStyle)
        if (index > 0) CellChip(OrbitGlyph.Copy, "Match previous", colors, onMatchPrevious)
        Spacer(Modifier.weight(1f))
        Box {
            IconButton(onClick = { menuOpen = true }, modifier = Modifier.size(38.dp)) {
                Text("•••", style = MaterialTheme.typography.labelMedium, color = colors.muted)
            }
            DropdownMenu(
                expanded = menuOpen,
                onDismissRequest = { menuOpen = false },
                shape = RoundedCornerShape(16.dp),
                containerColor = OrbitSurfaces.dialogColor(),
                border = OrbitSurfaces.panelBorder(),
            ) {
                DropdownMenuItem(
                    text = { Text("Study from this card") },
                    leadingIcon = { OrbitIcon(OrbitGlyph.FlashCards, contentDescription = null, size = 16.dp) },
                    onClick = {
                        menuOpen = false
                        onStudyFromHere()
                    },
                )
                if (count > 1) {
                    DropdownMenuItem(
                        text = { Text("Use this style on all cards") },
                        leadingIcon = { OrbitIcon(OrbitGlyph.Copy, contentDescription = null, size = 16.dp) },
                        onClick = {
                            menuOpen = false
                            onApplyToAll()
                        },
                    )
                }
                if (index > 0) {
                    DropdownMenuItem(
                        text = { Text("Move up") },
                        leadingIcon = { OrbitIcon(OrbitGlyph.Chevron, contentDescription = null, size = 16.dp, modifier = Modifier.rotate(180f)) },
                        onClick = {
                            menuOpen = false
                            onMove(-1)
                        },
                    )
                }
                if (index < count - 1) {
                    DropdownMenuItem(
                        text = { Text("Move down") },
                        leadingIcon = { OrbitIcon(OrbitGlyph.Chevron, contentDescription = null, size = 16.dp) },
                        onClick = {
                            menuOpen = false
                            onMove(1)
                        },
                    )
                }
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                DropdownMenuItem(
                    text = { Text("Delete card", color = MaterialTheme.colorScheme.error) },
                    leadingIcon = { OrbitIcon(OrbitGlyph.Trash, contentDescription = null, size = 16.dp, tint = MaterialTheme.colorScheme.error) },
                    onClick = {
                        menuOpen = false
                        onDelete()
                    },
                )
            }
        }
        // Filled accent capsule, matching the Airlock's Done.
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .minimumInteractiveComponentSize()
                .clip(RoundedCornerShape(50))
                .background(colors.accent.copy(alpha = 0.18f))
                .clickable(onClickLabel = "Done", role = Role.Button, onClick = onDone)
                .padding(horizontal = 20.dp, vertical = 9.dp),
        ) {
            Text("Done", color = colors.accent, style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold)
        }
    }
}

@Composable
private fun CellChip(glyph: OrbitGlyph, label: String, colors: FlashCardColors, onClick: () -> Unit) {
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(50),
        color = colors.tokens.chipBg.takeIf { !colors.hasPhoto } ?: Color.White.copy(alpha = 0.18f),
        contentColor = colors.text,
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 9.dp),
        ) {
            OrbitIcon(glyph, contentDescription = null, size = 14.dp)
            Spacer(Modifier.width(6.dp))
            Text(label, style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.SemiBold)
        }
    }
}

/** The end of the list: add a blank card, or one that copies the last card's style. */
@Composable
private fun AddCardRow(canCopyStyle: Boolean, onAdd: (sameStyle: Boolean) -> Unit, modifier: Modifier = Modifier) {
    Row(horizontalArrangement = Arrangement.spacedBy(12.dp), modifier = modifier.fillMaxWidth()) {
        AddButton(OrbitGlyph.Plus, "New card", Modifier.weight(1f)) { onAdd(false) }
        if (canCopyStyle) AddButton(OrbitGlyph.Copy, "Same style", Modifier.weight(1f)) { onAdd(true) }
    }
}

@Composable
private fun AddButton(glyph: OrbitGlyph, label: String, modifier: Modifier, onClick: () -> Unit) {
    // Accent-tinted, matching the Airlock's "Add account".
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.primary.copy(alpha = 0.08f),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.32f)),
        modifier = modifier,
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center,
            modifier = Modifier.padding(vertical = 16.dp),
        ) {
            OrbitIcon(glyph, contentDescription = null, size = 16.dp, tint = MaterialTheme.colorScheme.primary)
            Spacer(Modifier.width(8.dp))
            Text(label, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
        }
    }
}
