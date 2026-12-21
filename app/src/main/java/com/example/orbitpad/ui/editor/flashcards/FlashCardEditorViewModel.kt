package com.example.orbitpad.ui.editor.flashcards

import android.net.Uri
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.viewModelScope
import com.example.orbitpad.di.AppContainer
import com.example.orbitpad.domain.content.FlashCard
import com.example.orbitpad.domain.content.FlashCardCodec
import com.example.orbitpad.domain.content.FlashCardDoc
import com.example.orbitpad.domain.content.FlashCardStyle
import com.example.orbitpad.ui.editor.EditorSnapshot
import com.example.orbitpad.ui.editor.NoteEditorViewModel
import com.example.orbitpad.ui.export.ExportBlock
import com.example.orbitpad.ui.export.ExportDoc
import com.example.orbitpad.ui.navigation.EditorKey
import kotlinx.coroutines.launch

/** Live, editable card. */
class FlashCardState(card: FlashCard) {
    val id = card.id
    var front by mutableStateOf(card.front)
    var back by mutableStateOf(card.back)
    var style by mutableStateOf(card.style)

    fun toCard() = FlashCard(id = id, front = front, back = back, style = style)

    fun isBlank() = front.isBlank() && back.isBlank()
}

/**
 * Flash Cards: a deck of cells edited Airlock-style (one open at a time), each with its own words
 * and look, plus a full-screen study mode that steps through the deck.
 */
class FlashCardEditorViewModel(c: AppContainer, key: EditorKey) : NoteEditorViewModel(c, key) {

    val cards = mutableStateListOf<FlashCardState>()

    /** The one card open for editing; the others stay compact. */
    var expandedId by mutableStateOf<String?>(null)
        private set

    /** Card whose front field should take focus next (new cards). */
    var pendingFocusId by mutableStateOf<String?>(null)
        private set

    /** Full-screen study mode. */
    var studying by mutableStateOf(false)
        private set

    /** Card shown when study mode opens. */
    var studyStartIndex by mutableIntStateOf(0)
        private set

    // ── Load / save ──────────────────────────────────────────────────────────

    override suspend fun loadContent(raw: String) {
        val doc = FlashCardCodec.decode(raw)
        cards.clear()
        cards.addAll(doc.cards.map(::FlashCardState))
        if (cards.isEmpty()) cards.add(FlashCardState(FlashCard()))
        // A fresh deck opens its first card ready to type into.
        if (key.isNew || cards.singleOrNull()?.isBlank() == true) {
            expandedId = cards.first().id
            if (key.isNew) pendingFocusId = cards.first().id
        }
    }

    private fun doc() = FlashCardDoc(cards = cards.map { it.toCard() })

    override fun snapshot(): EditorSnapshot {
        val doc = doc()
        val body = FlashCardCodec.body(doc.cards)
        val media = doc.cards.mapNotNullTo(HashSet()) { it.style.photoPath }
        return EditorSnapshot(
            content = FlashCardCodec.encode(doc),
            body = body,
            media = media,
            isEmpty = body.isBlank() && media.isEmpty() && doc.cards.all { it.style == FlashCardStyle() },
        )
    }

    override fun changeFingerprint(): Any = cards.map { listOf(it.id, it.front, it.back, it.style) }

    override fun plainText(): String = cards
        .filterNot { it.isBlank() }
        .joinToString("\n") { listOf(it.front.trim(), it.back.trim()).filter(String::isNotEmpty).joinToString("\n") }

    override fun exportDoc() = ExportDoc(
        title = title,
        titleStyle = resolvedTitleStyle,
        blocks = cards.filterNot { it.isBlank() }.flatMapIndexed { index, card ->
            listOf(
                ExportBlock.Section("Card ${index + 1}"),
                ExportBlock.Field("Front", card.front.trim()),
                ExportBlock.Field("Back", card.back.trim()),
            )
        },
    )

    // ── Cards ────────────────────────────────────────────────────────────────

    fun toggleExpanded(id: String) {
        expandedId = if (expandedId == id) null else id
    }

    fun collapseAll() {
        expandedId = null
    }

    /**
     * Adds a card at the end, open and focused. With [sameStyle] it starts with the last card's
     * look (colors, theme or photo, and text style), so a deck can be styled once.
     */
    fun addCard(sameStyle: Boolean): String {
        val style = if (sameStyle) cards.lastOrNull()?.style ?: FlashCardStyle() else FlashCardStyle()
        val card = FlashCardState(FlashCard(style = style))
        cards.add(card)
        expandedId = card.id
        pendingFocusId = card.id
        return card.id
    }

    /** Gives a card the look of the card right above it. */
    fun matchPreviousStyle(id: String) {
        val index = cards.indexOfFirst { it.id == id }
        if (index <= 0) return
        cards[index].style = cards[index - 1].style
    }

    /** Gives every card this card's look. */
    fun applyStyleToAll(id: String) {
        val style = cards.firstOrNull { it.id == id }?.style ?: return
        cards.forEach { it.style = style }
    }

    fun updateStyle(id: String, style: FlashCardStyle) {
        cards.firstOrNull { it.id == id }?.style = style
    }

    /** Copies the picked photo into the note and makes it the card's background. */
    fun setPhoto(id: String, uri: Uri) = viewModelScope.launch {
        val path = c.noteMedia.importImage(noteId, uri) ?: return@launch
        val card = cards.firstOrNull { it.id == id } ?: return@launch
        card.style = card.style.copy(photoPath = path, themeKey = null, backgroundArgb = null)
    }

    fun moveCard(id: String, delta: Int) {
        val index = cards.indexOfFirst { it.id == id }.takeIf { it >= 0 } ?: return
        val target = (index + delta).coerceIn(0, cards.lastIndex)
        if (target == index) return
        cards.add(target, cards.removeAt(index))
    }

    /** Removes a card and returns what's needed to undo it. */
    fun removeCard(id: String): Pair<Int, FlashCardState>? {
        val index = cards.indexOfFirst { it.id == id }.takeIf { it >= 0 } ?: return null
        val removed = cards.removeAt(index)
        if (expandedId == id) expandedId = null
        if (cards.isEmpty()) cards.add(FlashCardState(FlashCard()))
        return index to removed
    }

    fun restoreCard(index: Int, card: FlashCardState) {
        // Drop the placeholder that replaced the last card, if it's still untouched.
        if (cards.size == 1 && cards.first().isBlank() && cards.first().style == FlashCardStyle()) cards.clear()
        cards.add(index.coerceIn(0, cards.size), card)
    }

    fun consumeFocus() {
        pendingFocusId = null
    }

    // ── Study ────────────────────────────────────────────────────────────────

    /** Cards worth studying: anything with words or a look of its own. */
    val studyCards: List<FlashCardState>
        get() = cards.filter { !it.isBlank() || it.style.photoPath != null }

    fun startStudy(fromCardId: String? = null) {
        val deck = studyCards
        if (deck.isEmpty()) return
        studyStartIndex = deck.indexOfFirst { it.id == fromCardId }.coerceAtLeast(0)
        studying = true
    }

    fun exitStudy() {
        studying = false
    }
}
