package com.example.orbitpad.ui.sidebar

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.orbitpad.ui.components.OrbitGlyph
import com.example.orbitpad.ui.components.OrbitIcon
import com.example.orbitpad.ui.components.OrbitIconTile
import com.example.orbitpad.ui.components.OrbitLogo
import com.example.orbitpad.ui.components.OrbitMotion
import com.example.orbitpad.ui.components.OrbitSearchField
import com.example.orbitpad.ui.components.OrbitSurfaces
import com.example.orbitpad.ui.theme.readableContentColor

internal data class FaqEntry(
    val id: String,
    val question: String,
    val answer: String,
    val keywords: List<String> = emptyList(),
    /** Short, scannable tips shown as a bulleted list under the answer. */
    val tips: List<String> = emptyList(),
)

internal data class FaqSection(
    val id: String,
    val title: String,
    val chipLabel: String,
    val glyph: OrbitGlyph,
    /** Section color for its icon tile, bullets and the open topic's edge. Readable in both themes. */
    val accent: Color,
    val items: List<FaqEntry>,
)

/**
 * Ordered so topics progress naturally:
 * Getting started & notes → Editors & tools → Appearance & profiles → Security & Airlock
 * → Backups & moving phones.
 */
internal val FieldGuideSections: List<FaqSection> = listOf(
    FaqSection(
        id = "getting_started",
        title = "Getting started & notes",
        chipLabel = "Notes",
        glyph = OrbitGlyph.Doc,
        accent = Color(0xFF4A90E2),
        items = listOf(
            FaqEntry(
                id = "templates-overview",
                question = "What can I create in OrbitPad?",
                answer = "Tap + on the Home screen and pick one of 8 templates. Every one is free, " +
                    "works offline, and can be locked, shared, and given its own look.",
                tips = listOf(
                    "Standard Note: rich text, checklists, images, links, and paper styles",
                    "Checklist: sectioned lists with sub-items and reusable list templates",
                    "Freehand Drawing: a zoomable canvas for your finger or a stylus",
                    "Airlock: a PIN-sealed vault for passwords and logins",
                    "Flight Log: a day planner with priorities, time blocks, and notes",
                    "PDF & Photo Annotation: draw on documents and pin sticky notes",
                    "Code Snippet: a syntax-highlighted code editor with smart formatting",
                    "Flash Cards: build a styled deck, then study it full screen",
                ),
                keywords = listOf("template", "checklist", "shopping list", "to-do", "standard", "drawing", "airlock", "flight log", "annotation", "code", "flash cards", "study"),
            ),
            FaqEntry(
                id = "search-tint-pin",
                question = "How do I search, tint, or pin a note?",
                answer = "Tap the search icon at the top right of Home to filter notes as you type. " +
                    "Long-press any note card to tint it with a Nebula pastel or pin it to the top.",
                keywords = listOf("pastel", "color", "card", "favorite", "satellite", "filter", "find"),
            ),
            FaqEntry(
                id = "viewer-mode",
                question = "What is Viewer mode?",
                answer = "Tap the page icon in a note's top bar for a clean, read-only view with every " +
                    "editing tool tucked away, so nothing changes by accident. Tap the pencil icon to " +
                    "go back to editing.",
                tips = listOf(
                    "Checklist items can still be checked off",
                    "Links stay tappable",
                    "Copying, sharing, zooming, and scrolling still work",
                ),
                keywords = listOf("read only", "reading", "view", "lock editing", "pencil"),
            ),
            FaqEntry(
                id = "delete-undo",
                question = "How do I delete or restore notes?",
                answer = "Long-press a note card and tap Delete. To remove several at once, long-press a " +
                    "card, tap Select, tap the other notes you want, then tap the trash icon at the top. " +
                    "Tap Undo on the message at the bottom right away to bring them back. Once it " +
                    "disappears, the notes are erased for good.",
                keywords = listOf("trash", "multi-select", "remove", "recover"),
            ),
            FaqEntry(
                id = "share-export-calendar",
                question = "How do I share, export, or add a note to my calendar?",
                answer = "Open a note's sidebar and tap Share & export. Depending on the template you " +
                    "can send a PDF, a tall PNG image, plain text (.txt), Markdown (.md), a code file, " +
                    "or an OrbitPad note for another OrbitPad user. Tap Send to calendar to start an " +
                    "event filled in from your note.",
                keywords = listOf("pdf", "png", "image", "markdown", "txt", "export", "calendar", "event"),
            ),
            FaqEntry(
                id = "replay-guided-tour",
                question = "How do I replay the tour?",
                answer = "Open the Overview sidebar on the Home screen and tap Take the tour in the Help " +
                    "section. It opens a sample Standard Note and walks through the Toolbox, title " +
                    "styling, note sidebar, Viewer mode, Undo/Redo, and Home card actions, then lets " +
                    "you keep or delete the sample note.",
                keywords = listOf("tour", "guided tour", "walkthrough", "onboarding", "tutorial", "replay", "welcome"),
            ),
        ),
    ),
    FaqSection(
        id = "editors_tools",
        title = "Editors & tools",
        chipLabel = "Editors",
        glyph = OrbitGlyph.Tools,
        accent = Color(0xFF8E7CFF),
        items = listOf(
            FaqEntry(
                id = "standard-toolbox",
                question = "Where are the formatting tools in a Standard Note?",
                answer = "Tap Toolbox at the bottom right. Swipe along the bar, or tap the arrow at its " +
                    "end, to see every tool. Tap ✕ to tuck it away; Undo and Redo stay in the top bar.",
                tips = listOf(
                    "Bold, italic, underline, and strikethrough",
                    "Text color and a highlighter, each with nine colors",
                    "Bulleted, numbered, and checklist items",
                    "Fonts, alignment, and page style",
                    "Insert images, links, dividers, and page breaks",
                ),
                keywords = listOf("bold", "italic", "underline", "checklist", "bullet", "font", "alignment", "link", "image", "undo", "redo", "highlight"),
            ),
            FaqEntry(
                id = "paper-and-wallpapers",
                question = "How do I change a note's paper style or background?",
                answer = "In a Standard Note's Toolbox, tap Page style to choose Default, Solid paper, or " +
                    "College ruled. Ruled lines follow your font so typed text sits right on them, and " +
                    "the paper's corners follow your phone's rounded screen. For a space scene or your " +
                    "own photo behind a note, open its sidebar and tap Add wallpaper.",
                keywords = listOf("college ruled", "ruled", "lined", "solid paper", "wallpaper", "photo", "background"),
            ),
            FaqEntry(
                id = "checklists-templates",
                question = "How do checklists and list templates work?",
                answer = "A Checklist note groups items into sections, each with its own progress count " +
                    "and a progress bar for the whole list.",
                tips = listOf(
                    "Long items wrap onto new lines instead of scrolling sideways",
                    "Tap Sub-item on a focused item to nest steps under it",
                    "Tap the arrow on a focused item to move it to another section",
                    "Clear done removes every checked item at once",
                    "Save a list as a template from the sidebar and reuse it any time",
                ),
                keywords = listOf("checklist", "sections", "sub-item", "grocery", "packing", "list templates", "clear done", "progress"),
            ),
            FaqEntry(
                id = "drawing-brushes-eraser",
                question = "How do brushes, zoom, and the eraser work in Freehand Drawing?",
                answer = "Tap Toolbox in the top bar to pick a pen, marker, or highlighter, then choose a " +
                    "color or open the color wheel and set size and opacity. Pinch with two fingers to " +
                    "zoom and pan, and tap the zoom pill to jump back to 100%. The eraser has its own " +
                    "Size, Hardness (crisp to soft), and Opacity, with a live preview.",
                keywords = listOf("stylus", "pen", "marker", "highlighter", "color wheel", "pinch", "zoom", "pan", "eraser", "hardness", "opacity", "size"),
            ),
            FaqEntry(
                id = "drawing-fill-shapes",
                question = "How do I fill in shapes or add a premade shape?",
                answer = "Open Toolbox in Freehand Drawing and pick Fill (the paint bucket) or Shapes. Both " +
                    "use the color and opacity you've picked, and Undo takes them back in one step.",
                tips = listOf(
                    "Fill: tap inside any closed outline to pour in color. Tap a filled area again to recolor it",
                    "If the paint spills everywhere, the outline has a gap. Undo, close it up, and tap again",
                    "Shapes: choose a line, arrow, square, circle, triangle, diamond, pentagon, hexagon, star, or heart",
                    "Drag on the canvas to size a shape, or just tap to drop one in. Use its outline box to move or resize it before tapping Place (or tapping outside)",
                    "Switch between Outline and Filled, and set color or line size, even while the shape's outline box is open",
                    "Fills and shapes are regular ink, so the eraser works on them too",
                ),
                keywords = listOf("fill", "paint bucket", "bucket", "color in", "shape", "shapes", "star", "square", "circle", "triangle", "heart", "arrow", "line", "hexagon", "pentagon", "diamond"),
            ),
            FaqEntry(
                id = "drawing-canvas-paper",
                question = "How do I switch canvas paper colors in Freehand Drawing?",
                answer = "Open the drawing's sidebar and tap Canvas paper to choose Normal theme (follows " +
                    "Deep Orbit or Daylight Telemetry), White paper, or pure Black paper for that " +
                    "drawing alone.",
                keywords = listOf("white paper", "black paper", "oled", "canvas", "background"),
            ),
            FaqEntry(
                id = "annotation-pdf-photo",
                question = "How do I mark up a PDF or photo?",
                answer = "Create a PDF & Photo Annotation note and import a PDF or image. Use the switch " +
                    "at the bottom to change what your finger does.",
                tips = listOf(
                    "Scroll: pinch-zoom and pan through pages (the zoom level shows at the top)",
                    "Draw: sketch, highlight, or erase with the Toolbox",
                    "Note: tap anywhere to pin a sticky note, and drag it to move it",
                    "Export your marked-up pages from Share & export → PDF",
                ),
                keywords = listOf("pdf", "photo", "markup", "annotate", "import", "export", "sticky note", "scroll", "draw"),
            ),
            FaqEntry(
                id = "code-snippet-editor",
                question = "What can the Code Snippet editor do?",
                answer = "Pick a language (HTML, CSS, JavaScript, TypeScript, Python, Kotlin, JSON, or " +
                    "SQL) for offline syntax highlighting, line numbers, and autocomplete. It also " +
                    "tidies your code as you type:",
                tips = listOf(
                    "New lines are auto-indented, and closing }, ), and ] snap back into place",
                    "Brackets, quotes, and HTML tags close themselves",
                    "Select code and type ( [ { or a quote to wrap it",
                    "Pasted code is re-indented to fit where you paste it",
                    "Backspace in indentation removes a whole indent level",
                    "Enter after /** builds a doc comment",
                    "Indent guides and the matching bracket at your cursor are highlighted",
                ),
                keywords = listOf("code", "syntax", "autocomplete", "snippets", "line numbers", "word wrap", "comment", "tab", "paste", "indent", "brackets"),
            ),
            FaqEntry(
                id = "code-format",
                question = "What does Format do in a Code Snippet?",
                answer = "Format lays out the whole snippet in one tap: indentation, line breaks, and " +
                    "spacing (so a+b becomes a + b and name:string becomes name: string). Strings, " +
                    "comments, and generics are left exactly as written, and Python follows PEP 8 " +
                    "blank-line rules. Use the dock below the editor for Tab, comments, and Snippets, " +
                    "and Code options for font size, indent width, word wrap, and line numbers.",
                keywords = listOf("format", "prettify", "spacing", "pep 8", "beautify", "code options", "indent width"),
            ),
            FaqEntry(
                id = "flash-cards",
                question = "How do Flash Cards work?",
                answer = "Add cards with a question on the front and the answer on the back, then tap " +
                    "Study to go full screen. Tap a card to flip it and use the arrows to move through " +
                    "the deck.",
                tips = listOf(
                    "Tap Style (or long-press a card) for its text color, font, size, and background",
                    "Backgrounds can be a color, an app theme, or your own photo",
                    "Match previous copies the last card's style; the ••• menu can apply it to all",
                    "Study from this card starts the deck wherever you like",
                ),
                keywords = listOf("flash cards", "study", "deck", "flip", "quiz", "memorize", "cards"),
            ),
            FaqEntry(
                id = "flight-log-planner",
                question = "How does Flight Log work?",
                answer = "Flight Log plans one day. Tap the date pill to pick a day, then fill in three " +
                    "parts: Priorities, Schedule, and Notes. The header shows how much is done.",
                tips = listOf(
                    "Tap Add time block to schedule something; a slot can only hold one block",
                    "Tap a block's time to change it, send it to your calendar, or remove it",
                    "On today's log, an accent bar marks the block happening now",
                ),
                keywords = listOf("planner", "schedule", "time blocks", "priorities", "calendar", "day", "notes"),
            ),
        ),
    ),
    FaqSection(
        id = "appearance_profiles",
        title = "Appearance & profiles",
        chipLabel = "Appearance",
        glyph = OrbitGlyph.Sun,
        accent = Color(0xFFD9A93B),
        items = listOf(
            FaqEntry(
                id = "themes-home-backgrounds",
                question = "How do I change the theme and background?",
                answer = "Open the Overview sidebar to switch between Deep Orbit (dark) and Daylight " +
                    "Telemetry (light), or to choose a Home background: the starry default, a Nebula, " +
                    "Aurora, or Corona space scene, or your own photo.",
                keywords = listOf("dark theme", "light theme", "deep orbit", "daylight", "nebula", "aurora", "corona", "wallpaper"),
            ),
            FaqEntry(
                id = "colors-titles",
                question = "Which colors can I use for text, highlights, and titles?",
                answer = "The same nine colors appear everywhere (Solar yellow through Meteor lime), " +
                    "tuned to stay readable in light and dark themes. You'll find them in text color, " +
                    "highlighter, note titles, sticky notes, flash cards, Airlock names, and drawing pens. " +
                    "Open a note's sidebar to style its title's font, color, bold, underline, and " +
                    "highlight, or pick any custom color on the color wheel.",
                keywords = listOf("color", "highlighter", "title style", "font", "palette", "color wheel"),
            ),
            FaqEntry(
                id = "profiles-workspaces",
                question = "How do profiles work?",
                answer = "Each profile is a separate workspace with its own notes. Tap the profile header " +
                    "in the sidebar to switch, rename, or add profiles, and tap the avatar to set a photo.",
                keywords = listOf("workspace", "avatar", "switch", "rename", "account"),
            ),
        ),
    ),
    FaqSection(
        id = "security_airlock",
        title = "Security & Airlock",
        chipLabel = "Security",
        glyph = OrbitGlyph.Shield,
        accent = Color(0xFFE0609E),
        items = listOf(
            FaqEntry(
                id = "lock-note-pin",
                question = "How do I lock a note?",
                answer = "Open the note's sidebar and turn on Lock this note. The first time, you'll " +
                    "create a 4-digit Vault PIN and can turn on fingerprint or face unlock. Locked notes " +
                    "relock whenever you leave them or switch away from OrbitPad.",
                keywords = listOf("pin", "fingerprint", "face", "biometric", "vault", "lock"),
            ),
            FaqEntry(
                id = "airlock-passwords",
                question = "How does Airlock keep my passwords?",
                answer = "Airlock notes stay sealed behind your Vault PIN or biometrics, block screenshots " +
                    "and recent-apps previews, and clear copied usernames and passwords from your " +
                    "clipboard after 45 seconds.",
                tips = listOf(
                    "Boxes hold a main login plus extra accounts (Add account)",
                    "User and Pass chips copy in one tap; the eye shows or hides passwords",
                    "Star an entry as extra important, and use Sort to bring stars first",
                    "Tap the pencil to customize an entry's badge, name, and card look",
                    "Import list brings in a CSV or text export from another app",
                    "Prefer free-form? Switch to Text and back any time",
                ),
                keywords = listOf("password", "csv", "clipboard", "screenshot", "boxes", "accounts", "import", "star", "sort"),
            ),
            FaqEntry(
                id = "locked-visibility",
                question = "What do locked and Airlock notes hide?",
                answer = "Their contents and previews never appear on the Home grid, and search only " +
                    "matches their titles.",
                keywords = listOf("preview", "grid", "search", "hidden", "sealed"),
            ),
            FaqEntry(
                id = "offline-storage",
                question = "Where are my notes stored? Is anything uploaded?",
                answer = "Everything stays offline on this phone. Notes live in an encrypted SQLCipher " +
                    "database whose key is protected by the Android Keystore, with drawings and media " +
                    "in encrypted local files. Nothing is synced or sent to a server.",
                keywords = listOf("sqlcipher", "keystore", "cloud", "offline", "privacy", "encryption"),
            ),
            FaqEntry(
                id = "forgot-pin",
                question = "What if I forget my Vault PIN?",
                answer = "A forgotten PIN can't be recovered, because it's never stored in readable form " +
                    "and nothing leaves your phone, so locked notes stay sealed. You can change your " +
                    "PIN any time from sidebar → Vault & PIN while you still know it.",
                keywords = listOf("reset", "forgot", "recover", "change pin"),
            ),
        ),
    ),
    FaqSection(
        id = "backups_moving",
        title = "Backups & moving phones",
        chipLabel = "Backups",
        glyph = OrbitGlyph.Backup,
        accent = Color(0xFF2FB38A),
        items = listOf(
            FaqEntry(
                id = "orbit-capsule-transfer",
                question = "How do I back up or move my notes to a new phone?",
                answer = "Open Transfer & backup in the sidebar and choose Save backup to create an " +
                    "encrypted Orbit Capsule (.orbit) file protected by a passphrase you choose. Move " +
                    "that file to your new phone (Quick Share, USB, or cloud storage) and open Transfer " +
                    "& backup → Restore. Profiles, notes, drawings, photos, wallpapers, and settings " +
                    "all come along.",
                keywords = listOf("capsule", ".orbit", "restore", "export", "transfer", "passphrase", "new phone"),
            ),
            FaqEntry(
                id = "android-backup-keystore",
                question = "Why doesn't Android Backup move my notes automatically?",
                answer = "OrbitPad's database key is tied to this phone's hardware-backed Android " +
                    "Keystore, so standard phone-to-phone backups can't decrypt it on a new device. " +
                    "Always save an Orbit Capsule before switching phones.",
                keywords = listOf("smart switch", "cloud backup", "keystore", "new device"),
            ),
        ),
    ),
)

internal fun filterFieldGuideSections(
    selectedSectionId: String?,
    query: String,
    sections: List<FaqSection> = FieldGuideSections,
): List<FaqSection> {
    val trimmed = query.trim().lowercase()
    val scoped = if (selectedSectionId == null) sections else sections.filter { it.id == selectedSectionId }
    if (trimmed.isEmpty()) return scoped
    val tokens = trimmed.split(Regex("\\s+")).filter { it.isNotEmpty() }
    return scoped.mapNotNull { section ->
        val sectionMatch = tokens.all { token ->
            section.title.lowercase().contains(token) || section.chipLabel.lowercase().contains(token)
        }
        val filteredItems = if (sectionMatch) {
            section.items
        } else {
            section.items.filter { item ->
                val haystack = buildString {
                    append(item.question.lowercase())
                    append(' ')
                    append(item.answer.lowercase())
                    item.tips.forEach { append(' ').append(it.lowercase()) }
                    if (item.keywords.isNotEmpty()) {
                        append(' ')
                        append(item.keywords.joinToString(" ").lowercase())
                    }
                }
                tokens.all { token -> haystack.contains(token) }
            }
        }
        if (filteredItems.isEmpty()) null else section.copy(items = filteredItems)
    }
}

@Composable
internal fun HelpGuideDialog(
    onDismiss: () -> Unit,
    onSecretCode: () -> Unit = {},
    goldUnlocked: Boolean = false,
) {
    val totalTopics = remember { FieldGuideSections.sumOf { it.items.size } }
    var showClassic by rememberSaveable { mutableStateOf(false) }
    var query by rememberSaveable { mutableStateOf("") }
    var selectedSectionId by rememberSaveable { mutableStateOf<String?>(null) }
    var expandedId by rememberSaveable { mutableStateOf<String?>(null) }

    val filteredSections = remember(selectedSectionId, query) {
        filterFieldGuideSections(selectedSectionId = selectedSectionId, query = query)
    }
    val visibleTopics = remember(filteredSections) { filteredSections.sumOf { it.items.size } }
    val browsingAll = query.isBlank() && selectedSectionId == null

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        Surface(
            shape = OrbitSurfaces.DialogShape,
            color = OrbitSurfaces.dialogColor(),
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
            modifier = Modifier
                .fillMaxWidth(0.94f)
                .fillMaxHeight(0.9f),
        ) {
            Column(Modifier.fillMaxSize()) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = 22.dp, end = 10.dp, top = 18.dp, bottom = 8.dp),
                ) {
                    Text(
                        "Field Guide",
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.weight(1f),
                    )
                    IconButton(onClick = onDismiss) {
                        OrbitIcon(OrbitGlyph.Close, contentDescription = "Close Field Guide", size = 20.dp)
                    }
                }

                OrbitSearchField(
                    value = query,
                    onValueChange = { query = it },
                    placeholder = "Search topics (e.g. eraser, format, PIN)",
                    modifier = Modifier.padding(horizontal = 16.dp),
                )

                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState())
                        .padding(horizontal = 16.dp, vertical = 12.dp),
                ) {
                    SectionFilterChip(
                        label = "All",
                        accent = MaterialTheme.colorScheme.primary,
                        selected = selectedSectionId == null,
                        onClick = { selectedSectionId = null },
                    )
                    FieldGuideSections.forEach { section ->
                        SectionFilterChip(
                            label = section.chipLabel,
                            accent = section.accent,
                            selected = selectedSectionId == section.id,
                            onClick = {
                                selectedSectionId = if (selectedSectionId == section.id) null else section.id
                            },
                        )
                    }
                }

                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f))

                if (filteredSections.isEmpty()) {
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxWidth()
                            .padding(24.dp),
                    ) {
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            OrbitIconTile(size = 44.dp) {
                                OrbitIcon(
                                    OrbitGlyph.Search,
                                    contentDescription = null,
                                    size = 20.dp,
                                    tint = MaterialTheme.colorScheme.primary,
                                )
                            }
                            Text(
                                "No matching topics",
                                style = MaterialTheme.typography.titleMedium,
                                color = MaterialTheme.colorScheme.onSurface,
                            )
                            Text(
                                "Try another keyword or clear your filters.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                textAlign = TextAlign.Center,
                            )
                            OutlinedButton(
                                onClick = {
                                    query = ""
                                    selectedSectionId = null
                                },
                                shape = OrbitSurfaces.ButtonShape,
                            ) {
                                Text("Show all topics")
                            }
                        }
                    }
                } else {
                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .verticalScroll(rememberScrollState())
                            .padding(horizontal = 16.dp)
                            .padding(top = 14.dp, bottom = 16.dp),
                    ) {
                        if (browsingAll) GuideWelcomeCard()
                        filteredSections.forEach { section ->
                            FieldGuideSectionHeader(section = section)
                            Surface(
                                shape = RoundedCornerShape(20.dp),
                                color = OrbitSurfaces.insetColor(),
                                border = BorderStroke(
                                    width = 1.dp,
                                    color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f),
                                ),
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                Column(Modifier.padding(vertical = 4.dp)) {
                                    section.items.forEachIndexed { index, faq ->
                                        if (index > 0) {
                                            HorizontalDivider(
                                                modifier = Modifier.padding(horizontal = 16.dp),
                                                color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f),
                                            )
                                        }
                                        FaqItem(
                                            entry = faq,
                                            accent = section.accent,
                                            expanded = expandedId == faq.id,
                                            onToggle = {
                                                expandedId = if (expandedId == faq.id) null else faq.id
                                            },
                                        )
                                    }
                                }
                            }
                        }
                        // Unassuming on purpose: the very last thing at the bottom of the guide.
                        Spacer(Modifier.height(28.dp))
                        OutlinedButton(
                            onClick = { showClassic = true },
                            shape = OrbitSurfaces.ButtonShape,
                            modifier = Modifier.align(Alignment.CenterHorizontally),
                        ) {
                            Text("Classic", style = MaterialTheme.typography.labelLarge)
                        }
                    }
                }

                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f))
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 20.dp, vertical = 12.dp),
                ) {
                    Text(
                        text = if (visibleTopics == totalTopics) {
                            "$totalTopics topics · Works offline"
                        } else {
                            "Showing $visibleTopics of $totalTopics topics"
                        },
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Button(onClick = onDismiss, shape = OrbitSurfaces.ButtonShape) {
                        Text("Got it", style = MaterialTheme.typography.labelLarge)
                    }
                }
            }
        }
    }

    if (showClassic) {
        ClassicControllerDialog(
            alreadyUnlocked = goldUnlocked,
            onDismiss = { showClassic = false },
            onSecretCode = {
                showClassic = false
                onSecretCode()
            },
        )
    }
}

/** Welcome banner at the top of the full guide: logo, one-line pitch, and quick facts. */
@Composable
private fun GuideWelcomeCard() {
    val primary = MaterialTheme.colorScheme.primary
    val shape = RoundedCornerShape(22.dp)
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(shape)
            .background(
                Brush.linearGradient(
                    listOf(primary.copy(alpha = 0.20f), primary.copy(alpha = 0.05f)),
                ),
            )
            .border(1.dp, primary.copy(alpha = 0.30f), shape)
            .padding(18.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .size(52.dp)
                    .clip(RoundedCornerShape(16.dp))
                    .background(MaterialTheme.colorScheme.surface.copy(alpha = 0.6f)),
            ) {
                OrbitLogo(size = 36.dp)
            }
            Spacer(Modifier.width(14.dp))
            Column(Modifier.weight(1f)) {
                Text(
                    "Welcome aboard",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                )
                Text(
                    "Quick answers for every template and tool. Tap a topic to open it.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        Spacer(Modifier.height(14.dp))
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            GuideFact(OrbitGlyph.Doc, "8 templates")
            GuideFact(OrbitGlyph.Shield, "100% offline")
            GuideFact(OrbitGlyph.Satellite, "Every feature free")
        }
    }
}

@Composable
private fun GuideFact(glyph: OrbitGlyph, label: String) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .clip(RoundedCornerShape(50))
            .background(MaterialTheme.colorScheme.surface.copy(alpha = 0.55f))
            .padding(horizontal = 12.dp, vertical = 7.dp),
    ) {
        OrbitIcon(glyph, contentDescription = null, size = 13.dp, tint = MaterialTheme.colorScheme.primary)
        Spacer(Modifier.width(6.dp))
        Text(label, style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.SemiBold)
    }
}

@Composable
private fun SectionFilterChip(
    label: String,
    accent: Color,
    selected: Boolean,
    onClick: () -> Unit,
) {
    // Selected = filled accent capsule, matching the editors' toggles.
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(50),
        color = if (selected) accent else OrbitSurfaces.insetColor(),
        border = BorderStroke(
            width = 1.dp,
            color = if (selected) accent else MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.7f),
        ),
        modifier = Modifier.semantics { this.selected = selected },
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp),
        ) {
            if (!selected) {
                Box(
                    Modifier
                        .size(7.dp)
                        .clip(CircleShape)
                        .background(accent),
                )
                Spacer(Modifier.width(7.dp))
            }
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium.copy(
                    fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                ),
                color = if (selected) readableContentColor(accent) else MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun FieldGuideSectionHeader(section: FaqSection) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = 4.dp, end = 6.dp, top = 22.dp, bottom = 10.dp),
    ) {
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .size(30.dp)
                .clip(RoundedCornerShape(10.dp))
                .background(section.accent.copy(alpha = 0.18f)),
        ) {
            OrbitIcon(glyph = section.glyph, contentDescription = null, size = 16.dp, tint = section.accent)
        }
        Spacer(Modifier.width(10.dp))
        Text(
            text = section.title.uppercase(),
            style = MaterialTheme.typography.labelMedium,
            fontWeight = FontWeight.SemiBold,
            letterSpacing = 1.1.sp,
            color = MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.weight(1f),
        )
        Text(
            text = section.items.size.toString(),
            style = MaterialTheme.typography.labelSmall,
            fontWeight = FontWeight.SemiBold,
            color = section.accent,
            modifier = Modifier
                .clip(RoundedCornerShape(50))
                .background(section.accent.copy(alpha = 0.14f))
                .padding(horizontal = 9.dp, vertical = 3.dp),
        )
    }
}

@Composable
private fun FaqItem(entry: FaqEntry, accent: Color, expanded: Boolean, onToggle: () -> Unit) {
    val rotation by animateFloatAsState(if (expanded) 180f else 0f, OrbitMotion.standard(240), label = "faqChevron")
    val openTint by animateColorAsState(
        if (expanded) accent.copy(alpha = 0.08f) else Color.Transparent,
        OrbitMotion.standard(),
        label = "faqTint",
    )
    Column(
        Modifier
            .fillMaxWidth()
            .background(openTint)
            .clickable(role = Role.Button, onClick = onToggle)
            .semantics { stateDescription = if (expanded) "Expanded" else "Collapsed" }
            .padding(vertical = 16.dp, horizontal = 16.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                entry.question,
                style = MaterialTheme.typography.titleSmall.copy(fontSize = 15.sp, lineHeight = 21.sp),
                fontWeight = if (expanded) FontWeight.SemiBold else FontWeight.Medium,
                color = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.weight(1f),
            )
            Spacer(Modifier.width(12.dp))
            OrbitIcon(
                OrbitGlyph.Chevron,
                contentDescription = null,
                size = 20.dp,
                tint = if (expanded) accent else MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.rotate(rotation),
            )
        }
        AnimatedVisibility(
            visible = expanded,
            enter = expandVertically(OrbitMotion.enter()) + fadeIn(OrbitMotion.enter(durationMillis = 220)),
            exit = shrinkVertically(OrbitMotion.exit(durationMillis = 180)) + fadeOut(OrbitMotion.exit()),
        ) {
            Column(Modifier.padding(top = 10.dp, end = 8.dp)) {
                Text(
                    entry.answer,
                    style = MaterialTheme.typography.bodyMedium.copy(lineHeight = 22.sp),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                if (entry.tips.isNotEmpty()) {
                    Spacer(Modifier.height(10.dp))
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        entry.tips.forEach { tip ->
                            Row(verticalAlignment = Alignment.Top) {
                                Box(
                                    Modifier
                                        .padding(top = 8.dp)
                                        .size(6.dp)
                                        .clip(CircleShape)
                                        .background(accent),
                                )
                                Spacer(Modifier.width(10.dp))
                                Text(
                                    tip,
                                    style = MaterialTheme.typography.bodyMedium.copy(lineHeight = 21.sp),
                                    color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.88f),
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}
