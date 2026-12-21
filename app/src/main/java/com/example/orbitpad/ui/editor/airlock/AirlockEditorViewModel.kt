package com.example.orbitpad.ui.editor.airlock

import android.content.ClipData
import android.content.ClipDescription
import android.content.ClipboardManager
import android.content.Context
import android.os.Build
import android.os.PersistableBundle
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.input.TextFieldValue
import androidx.lifecycle.viewModelScope
import com.example.orbitpad.di.AppContainer
import com.example.orbitpad.domain.content.AirlockAccount
import com.example.orbitpad.domain.content.AirlockCodec
import com.example.orbitpad.domain.content.AirlockDoc
import com.example.orbitpad.domain.content.AirlockEntry
import com.example.orbitpad.domain.content.AirlockImport
import com.example.orbitpad.domain.content.AirlockMode
import com.example.orbitpad.domain.content.LinkMarkup
import com.example.orbitpad.ui.editor.EditorSnapshot
import com.example.orbitpad.ui.editor.NoteEditorViewModel
import com.example.orbitpad.ui.editor.links.LinkableTextState
import com.example.orbitpad.ui.export.ExportBlock
import com.example.orbitpad.ui.export.ExportDoc
import com.example.orbitpad.ui.navigation.EditorKey
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlin.time.Duration.Companion.seconds

enum class AirlockSortOrder(val label: String) {
    IMPORTANT_FIRST("Extra Important first"),
    NAME_AZ("Name (A to Z)"),
    NAME_ZA("Name (Z to A)"),
    NEWEST("Date Added (Newest)"),
    OLDEST("Date Added (Oldest)"),
    MOST_ACCOUNTS("Sub-Accounts (Most first)"),
}

/** One login inside a box's account list. */
class AirlockAccountState(account: AirlockAccount) {
    val id = account.id
    var label by mutableStateOf(account.label)
    var username by mutableStateOf(account.username)
    var secret by mutableStateOf(account.secret)
    var notes by mutableStateOf(account.notes)
    var revealed by mutableStateOf(false)

    fun toAccount() = AirlockAccount(id = id, label = label, username = username, secret = secret, notes = notes)

    fun isBlank() = toAccount().isBlank()

    fun matches(query: String): Boolean {
        val words = query.trim().lowercase().split(Regex("\\s+")).filter { it.isNotEmpty() }
        return words.isEmpty() || words.all { word ->
            label.lowercase().contains(word) ||
                username.lowercase().contains(word) ||
                secret.lowercase().contains(word) ||
                notes.lowercase().contains(word)
        }
    }
}

class AirlockEntryState(entry: AirlockEntry) {
    val id = entry.id
    var label by mutableStateOf(entry.label)
    var username by mutableStateOf(entry.username)
    var secret by mutableStateOf(entry.secret)
    var notes by mutableStateOf(entry.notes)
    var badgeColorArgb by mutableStateOf(entry.badgeColorArgb)
    var badgeIconKey by mutableStateOf(entry.badgeIconKey)
    var cardColorArgb by mutableStateOf(entry.cardColorArgb)
    var cardThemeKey by mutableStateOf(entry.cardThemeKey)
    var nameColorArgb by mutableStateOf(entry.nameColorArgb)
    var nameBold by mutableStateOf(entry.nameBold)
    var nameItalic by mutableStateOf(entry.nameItalic)
    var isImportant by mutableStateOf(entry.isImportant)
    val createdAt = entry.createdAt
    var revealed by mutableStateOf(false)

    val accounts = mutableStateListOf<AirlockAccountState>().apply {
        addAll(entry.accounts.map(::AirlockAccountState))
    }

    var mainEntryExpanded by mutableStateOf(true)

    fun toggleMainEntry() {
        mainEntryExpanded = !mainEntryExpanded
    }

    /** The one account open for editing inside this box. */
    var expandedAccountId by mutableStateOf<String?>(null)
        private set

    /** Account whose name field should take focus next (new accounts). */
    var pendingAccountFocusId by mutableStateOf<String?>(null)
        private set

    fun addAccount() {
        val account = AirlockAccountState(AirlockAccount())
        collapseAccounts()
        accounts.add(account)
        expandedAccountId = account.id
        pendingAccountFocusId = account.id
    }

    fun toggleAccount(accountId: String) {
        val opening = expandedAccountId != accountId
        collapseAccounts()
        if (opening) expandedAccountId = accountId
    }

    /** Closes any open account and hides every revealed account password again. */
    fun collapseAccounts() {
        accounts.forEach { it.revealed = false }
        expandedAccountId = null
        pendingAccountFocusId = null
    }

    fun consumeAccountFocus() {
        pendingAccountFocusId = null
    }

    fun toEntry() = AirlockEntry(
        id = id,
        label = label,
        username = username,
        secret = secret,
        notes = notes,
        badgeColorArgb = badgeColorArgb,
        badgeIconKey = badgeIconKey,
        cardColorArgb = cardColorArgb,
        cardThemeKey = cardThemeKey,
        nameColorArgb = nameColorArgb,
        nameBold = nameBold,
        nameItalic = nameItalic,
        accounts = accounts.map { it.toAccount() },
        isImportant = isImportant,
        createdAt = createdAt,
    )

    fun isBlank() = toEntry().isBlank()

    fun hasCustomStyle() = toEntry().hasCustomStyle()

    /** Search looks at names, usernames and notes; never at the passwords themselves. */
    fun matches(query: String): Boolean {
        val words = query.trim().lowercase().split(Regex("\\s+")).filter { it.isNotEmpty() }
        return words.isEmpty() || words.all { word ->
            label.lowercase().contains(word) ||
                username.lowercase().contains(word) ||
                secret.lowercase().contains(word) ||
                notes.lowercase().contains(word) ||
                accounts.any { it.matches(word) }
        }
    }
}

/** Password vault: compact labelled boxes, or one free-form text page. Searchable in both modes. */
class AirlockEditorViewModel(c: AppContainer, key: EditorKey) : NoteEditorViewModel(c, key) {

    var mode by mutableStateOf(AirlockMode.BOXES)
        private set

    /** Box mode data. */
    val entries = mutableStateListOf<AirlockEntryState>()

    /** Text mode data: the visible text plus any links in it (stored as `[label](url)`). */
    val textState = LinkableTextState()

    val textValue: TextFieldValue get() = textState.value

    /** Masks every secret unless that entry is individually revealed. */
    var maskSecrets by mutableStateOf(true)

    /** The one box that's open for editing; every other box stays a compact row. */
    var expandedId by mutableStateOf<String?>(null)
        private set

    /** Entry whose name field should take focus next (new entries). */
    var pendingFocusId by mutableStateOf<String?>(null)
        private set

    val skipBoxesPrompt: StateFlow<Boolean> = c.settings.airlockSkipBoxesPrompt
        .stateIn(viewModelScope, SharingStarted.Eagerly, false)

    fun setSkipBoxesPrompt(skip: Boolean) {
        viewModelScope.launch { c.settings.setAirlockSkipBoxesPrompt(skip) }
    }

    // ── Search ───────────────────────────────────────────────────────────────

    var query by mutableStateOf("")
        private set
    var matchIndex by mutableIntStateOf(0)
        private set

    /** Bumped whenever the UI should scroll to the current match (even if it's the same one). */
    var scrollRequest by mutableIntStateOf(0)
        private set

    /** Indices into [entries] that match [query]. */
    val boxMatches: List<Int> by derivedStateOf {
        val q = query.trim()
        if (q.isEmpty() || mode != AirlockMode.BOXES) emptyList() else entries.indices.filter { entries[it].matches(q) }
    }

    /** Character ranges in the text page that match [query]. */
    val textMatches: List<IntRange> by derivedStateOf {
        val q = query.trim()
        val text = textValue.text
        if (q.isEmpty() || mode != AirlockMode.TEXT) return@derivedStateOf emptyList()
        buildList {
            var from = 0
            while (size < MAX_TEXT_MATCHES) {
                val at = text.indexOf(q, from, ignoreCase = true)
                if (at < 0) break
                add(at until at + q.length)
                from = at + q.length
            }
        }
    }

    val matchCount: Int get() = if (mode == AirlockMode.BOXES) boxMatches.size else textMatches.size

    fun currentBoxMatch(): Int? = boxMatches.getOrNull(matchIndex)
    fun currentTextMatch(): IntRange? = textMatches.getOrNull(matchIndex)

    fun updateQuery(value: String) {
        query = value
        matchIndex = 0
        scrollRequest++
    }

    fun nextMatch() {
        if (matchCount == 0) return
        matchIndex = (matchIndex + 1) % matchCount
        scrollRequest++
    }

    fun previousMatch() {
        if (matchCount == 0) return
        matchIndex = (matchIndex - 1 + matchCount) % matchCount
        scrollRequest++
    }

    // ── Load / save ──────────────────────────────────────────────────────────

    override suspend fun loadContent(raw: String) {
        val doc = AirlockCodec.decode(raw)
        mode = doc.mode
        entries.clear()
        textState.load("")
        when (doc.mode) {
            AirlockMode.BOXES -> {
                entries.addAll(doc.entries.map(::AirlockEntryState))
                if (entries.isEmpty()) entries.add(AirlockEntryState(AirlockEntry()))
                // A fresh vault opens its first box ready to type into.
                if (key.isNew || entries.singleOrNull()?.isBlank() == true) {
                    expandedId = entries.first().id
                    if (key.isNew) pendingFocusId = entries.first().id
                }
            }
            AirlockMode.TEXT -> textState.load(doc.text)
        }
    }

    override fun snapshot(): EditorSnapshot {
        val doc = when (mode) {
            AirlockMode.BOXES -> AirlockDoc(mode = mode, entries = entries.map { it.toEntry() })
            AirlockMode.TEXT -> AirlockDoc(mode = mode, entries = emptyList(), text = textState.raw)
        }
        return EditorSnapshot(
            content = AirlockCodec.encode(doc),
            // Box labels only: secrets never leave the encrypted content column. Free text can't be
            // split safely, so text mode adds nothing to the searchable body.
            body = if (mode == AirlockMode.BOXES) {
                entries.map { it.label.trim() }.filter { it.isNotEmpty() }.joinToString("\n")
            } else "",
            // A vault with only a password in it is not empty, even though its body (labels) is.
            isEmpty = if (mode == AirlockMode.BOXES) {
                entries.all { it.isBlank() && !it.hasCustomStyle() }
            } else {
                textValue.text.isBlank()
            },
        )
    }

    override fun changeFingerprint(): Any = listOf(
        mode,
        textState.raw,
        entries.map {
            listOf(
                it.label,
                it.username,
                it.secret,
                it.notes,
                it.badgeColorArgb,
                it.badgeIconKey,
                it.cardColorArgb,
                it.cardThemeKey,
                it.nameColorArgb,
                it.nameBold,
                it.nameItalic,
                it.accounts.map { a -> a.toAccount() },
            )
        },
    )

    override fun plainText(): String = when (mode) {
        AirlockMode.BOXES -> entries.joinToString("\n") { e ->
            (listOf("${e.label} ${e.username} ${LinkMarkup.plain(e.notes)}") +
                e.accounts.map { "${it.label} ${it.username} ${LinkMarkup.plain(it.notes)}" }).joinToString("\n")
        }
        AirlockMode.TEXT -> textValue.text
    }

    override fun exportDoc() = ExportDoc(
        title = title,
        sensitive = true,
        blocks = when (mode) {
            AirlockMode.TEXT -> listOf(ExportBlock.Text(AnnotatedString(LinkMarkup.readable(textState.raw)), textState.raw))
            AirlockMode.BOXES -> entries.filterNot { it.isBlank() }.flatMap { e ->
                listOf(
                    ExportBlock.Field("Entry", e.label.ifBlank { "Untitled" }),
                    ExportBlock.Field("Username", e.username),
                    ExportBlock.Field("Secret", e.secret),
                    ExportBlock.Field("Notes", e.notes),
                ) + e.accounts.filterNot { it.isBlank() }.flatMap { a ->
                    listOf(
                        ExportBlock.Field("Account", a.label.ifBlank { "Untitled" }),
                        ExportBlock.Field("Username", a.username),
                        ExportBlock.Field("Secret", a.secret),
                        ExportBlock.Field("Notes", a.notes),
                    )
                } + ExportBlock.Divider
            }
        },
    )

    // ── Modes ────────────────────────────────────────────────────────────────

    private data class SavedEntryStyle(
        val badgeColorArgb: Long?,
        val badgeIconKey: String?,
        val cardColorArgb: Long?,
        val cardThemeKey: String?,
        val nameColorArgb: Long?,
        val nameBold: Boolean,
        val nameItalic: Boolean,
    )

    private var preservedStylesByLabel = mapOf<String, SavedEntryStyle>()

    /** Boxes → text never loses anything, so it happens immediately. */
    fun switchToText() {
        if (mode == AirlockMode.TEXT) return
        preservedStylesByLabel = entries
            .filter { it.label.isNotBlank() && it.hasCustomStyle() }
            .associate {
                it.label.trim().lowercase() to SavedEntryStyle(
                    badgeColorArgb = it.badgeColorArgb,
                    badgeIconKey = it.badgeIconKey,
                    cardColorArgb = it.cardColorArgb,
                    cardThemeKey = it.cardThemeKey,
                    nameColorArgb = it.nameColorArgb,
                    nameBold = it.nameBold,
                    nameItalic = it.nameItalic,
                )
            }
        val text = AirlockImport.format(entries.map { it.toEntry() })
        entries.clear()
        expandedId = null
        textState.load(text)
        mode = AirlockMode.TEXT
        updateQuery(query)
    }

    /** What the text page would become as boxes (shown to the user before converting). */
    fun previewBoxes(): List<AirlockEntry> = AirlockImport.parse(LinkMarkup.readable(textState.raw))

    fun switchToBoxes(parsed: List<AirlockEntry>) {
        if (mode == AirlockMode.BOXES) return
        entries.clear()
        val restored = parsed.map { entry ->
            val saved = preservedStylesByLabel[entry.label.trim().lowercase()]
            if (saved != null && !entry.hasCustomStyle()) {
                entry.copy(
                    badgeColorArgb = saved.badgeColorArgb,
                    badgeIconKey = saved.badgeIconKey,
                    cardColorArgb = saved.cardColorArgb,
                    cardThemeKey = saved.cardThemeKey,
                    nameColorArgb = saved.nameColorArgb,
                    nameBold = saved.nameBold,
                    nameItalic = saved.nameItalic,
                )
            } else {
                entry
            }
        }
        entries.addAll(restored.map(::AirlockEntryState))
        if (entries.isEmpty()) {
            val blank = AirlockEntryState(AirlockEntry())
            entries.add(blank)
            expandedId = blank.id
        }
        textState.load("")
        mode = AirlockMode.BOXES
        updateQuery(query)
    }

    fun updateEntryBadge(id: String, colorArgb: Long?, iconKey: String?) {
        val entry = entries.firstOrNull { it.id == id } ?: return
        entry.badgeColorArgb = colorArgb
        entry.badgeIconKey = iconKey
    }

    fun updateEntryCardAppearance(id: String, cardColorArgb: Long?, cardThemeKey: String?) {
        val entry = entries.firstOrNull { it.id == id } ?: return
        entry.cardColorArgb = cardColorArgb
        entry.cardThemeKey = cardThemeKey
    }

    fun updateEntryName(id: String, label: String) {
        entries.firstOrNull { it.id == id }?.label = label
    }

    fun updateEntryNameStyle(id: String, colorArgb: Long?, bold: Boolean, italic: Boolean) {
        val entry = entries.firstOrNull { it.id == id } ?: return
        entry.nameColorArgb = colorArgb
        entry.nameBold = bold
        entry.nameItalic = italic
    }

    fun updateText(value: TextFieldValue) {
        textState.onValueChange(value)
    }

    fun toggleImportant(id: String) {
        val entry = entries.firstOrNull { it.id == id } ?: return
        entry.isImportant = !entry.isImportant
    }

    fun sort(order: AirlockSortOrder) {
        val sorted = when (order) {
            AirlockSortOrder.IMPORTANT_FIRST -> entries.sortedWith(
                compareByDescending<AirlockEntryState> { it.isImportant }
                    .thenBy { it.label.isBlank() }
                    .thenBy(String.CASE_INSENSITIVE_ORDER) { it.label.ifBlank { it.username }.trim() },
            )
            AirlockSortOrder.NAME_AZ -> entries.sortedWith(
                compareBy<AirlockEntryState> { it.label.isBlank() }
                    .thenBy(String.CASE_INSENSITIVE_ORDER) { it.label.ifBlank { it.username }.trim() },
            )
            AirlockSortOrder.NAME_ZA -> entries.sortedWith(
                compareBy<AirlockEntryState> { it.label.isBlank() }
                    .thenByDescending(String.CASE_INSENSITIVE_ORDER) { it.label.ifBlank { it.username }.trim() },
            )
            AirlockSortOrder.NEWEST -> entries.sortedByDescending { it.createdAt }
            AirlockSortOrder.OLDEST -> entries.sortedBy { it.createdAt }
            AirlockSortOrder.MOST_ACCOUNTS -> entries.sortedByDescending { it.accounts.size }
        }
        entries.clear()
        entries.addAll(sorted)
        updateQuery(query)
    }

    fun sortByName() {
        sort(AirlockSortOrder.NAME_AZ)
    }

    fun moveEntry(fromIndex: Int, toIndex: Int) {
        if (fromIndex in entries.indices && toIndex in entries.indices && fromIndex != toIndex) {
            val item = entries.removeAt(fromIndex)
            entries.add(toIndex, item)
        }
    }

    fun moveEntryByDelta(id: String, delta: Int) {
        val index = entries.indexOfFirst { it.id == id }
        if (index >= 0) {
            moveEntry(index, (index + delta).coerceIn(0, entries.size - 1))
        }
    }

    // ── Boxes ────────────────────────────────────────────────────────────────

    fun toggleExpanded(id: String) {
        val collapsing = expandedId
        entries.firstOrNull { it.id == collapsing }?.let {
            it.revealed = false
            it.collapseAccounts()
        }
        expandedId = if (collapsing == id) null else id
    }

    /** Adds a new blank box at the top, open and focused, regardless of existing entries. */
    fun addEntry(): String {
        val entry = AirlockEntryState(AirlockEntry())
        entries.add(0, entry)
        expandedId = entry.id
        pendingFocusId = entry.id
        return entry.id
    }

    /** Removes a box and returns what's needed to undo it. */
    fun removeEntry(id: String): Pair<Int, AirlockEntryState>? {
        val index = entries.indexOfFirst { it.id == id }.takeIf { it >= 0 } ?: return null
        val removed = entries.removeAt(index)
        if (expandedId == id) expandedId = null
        if (entries.isEmpty()) entries.add(AirlockEntryState(AirlockEntry()))
        return index to removed
    }

    fun restoreEntry(index: Int, entry: AirlockEntryState) {
        // Drop the placeholder that replaced the last entry, if it's still untouched.
        if (entries.size == 1 && entries.first().isBlank()) entries.clear()
        entries.add(index.coerceIn(0, entries.size), entry)
    }

    // ── Selection & Multi-delete ─────────────────────────────────────────────

    var selection by mutableStateOf<Set<String>>(emptySet())
        private set

    val selectionMode: Boolean get() = selection.isNotEmpty()

    fun toggleSelection(id: String) {
        selection = if (id in selection) selection - id else selection + id
    }

    fun selectAll() {
        if (selection.size == entries.size) {
            clearSelection()
        } else {
            selection = entries.mapTo(HashSet()) { it.id }
        }
    }

    fun clearSelection() {
        selection = emptySet()
    }

    fun removeEntries(ids: Collection<String>): List<Pair<Int, AirlockEntryState>> {
        val targets = ids.toSet()
        val removedList = mutableListOf<Pair<Int, AirlockEntryState>>()
        for (i in entries.indices.reversed()) {
            if (entries[i].id in targets) {
                val item = entries.removeAt(i)
                if (expandedId == item.id) expandedId = null
                removedList.add(i to item)
            }
        }
        if (entries.isEmpty()) entries.add(AirlockEntryState(AirlockEntry()))
        return removedList.reversed()
    }

    fun restoreEntries(removed: List<Pair<Int, AirlockEntryState>>) {
        if (entries.size == 1 && entries.first().isBlank()) entries.clear()
        removed.forEach { (index, entry) ->
            entries.add(index.coerceIn(0, entries.size), entry)
        }
    }

    fun deleteSelected(): List<Pair<Int, AirlockEntryState>> {
        val targets = selection
        clearSelection()
        return removeEntries(targets)
    }

    /** Removes one account from a box and returns what's needed to undo it. */
    fun removeAccount(entryId: String, accountId: String): Pair<Int, AirlockAccountState>? {
        val entry = entries.firstOrNull { it.id == entryId } ?: return null
        val index = entry.accounts.indexOfFirst { it.id == accountId }.takeIf { it >= 0 } ?: return null
        if (entry.expandedAccountId == accountId) entry.collapseAccounts()
        return index to entry.accounts.removeAt(index)
    }

    fun restoreAccount(entryId: String, index: Int, account: AirlockAccountState) {
        val entry = entries.firstOrNull { it.id == entryId } ?: return
        entry.accounts.add(index.coerceIn(0, entry.accounts.size), account)
    }

    /** Appends imported entries; returns the index of the first one. */
    fun importEntries(imported: List<AirlockEntry>): Int {
        // An untouched placeholder box shouldn't sit above a fresh import.
        entries.removeAll { it.isBlank() }
        val first = entries.size
        entries.addAll(imported.map(::AirlockEntryState))
        expandedId = null
        pendingFocusId = null
        if (entries.isEmpty()) entries.add(AirlockEntryState(AirlockEntry()))
        return first
    }

    fun consumeFocus() {
        pendingFocusId = null
    }

    /**
     * Copies a value flagged as sensitive (hidden from the clipboard preview on Android 13+),
     * then clears it after [CLEAR_AFTER] if it's still ours.
     */
    fun copySecure(context: Context, label: String, value: String) {
        if (value.isEmpty()) return
        val clipboard = context.getSystemService(ClipboardManager::class.java) ?: return
        val clip = ClipData.newPlainText(CLIP_LABEL, value).apply {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                description.extras = PersistableBundle().apply { putBoolean(ClipDescription.EXTRA_IS_SENSITIVE, true) }
            }
        }
        clipboard.setPrimaryClip(clip)
        c.applicationScope.launch {
            delay(CLEAR_AFTER)
            // Android only lets the foreground app read the clipboard, so this is best-effort.
            runCatching {
                if (clipboard.primaryClipDescription?.label == CLIP_LABEL) clipboard.clearPrimaryClip()
            }
        }
    }

    companion object {
        private const val CLIP_LABEL = "OrbitPad Airlock"
        private const val MAX_TEXT_MATCHES = 999
        val CLEAR_AFTER = 45.seconds
    }
}
