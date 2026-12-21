package com.example.orbitpad.ui.tour

import com.example.orbitpad.domain.content.CheckItem
import com.example.orbitpad.domain.content.ChecklistBlock
import com.example.orbitpad.domain.content.NoteContentCodec
import com.example.orbitpad.domain.content.StandardDoc
import com.example.orbitpad.domain.content.TextBlock
import com.example.orbitpad.domain.repository.SettingsRepository
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

enum class TourScreen {
    EDITOR,
    HOME,
}

enum class TourTargetId {
    TOOLBOX_PILL,
    TITLE_PENCIL,
    EDITOR_SIDEBAR_MENU,
    VIEWER_MODE_ICON,
    UNDO_REDO,
    HOME_NEW_NOTE_FAB,
    HOME_SAMPLE_NOTE_CARD,
}

enum class TourStop(
    val screen: TourScreen,
    val targetIds: List<TourTargetId>,
    val title: String,
    val caption: String,
    val requiresEditingMode: Boolean = false,
    val requiresToolboxCollapsed: Boolean = false,
) {
    TOOLBOX(
        screen = TourScreen.EDITOR,
        targetIds = listOf(TourTargetId.TOOLBOX_PILL),
        title = "Toolbox",
        caption = "Formatting, text color, highlighter, lists, fonts, page style, and Insert.",
        requiresEditingMode = true,
        requiresToolboxCollapsed = true,
    ),
    TITLE_PENCIL(
        screen = TourScreen.EDITOR,
        targetIds = listOf(TourTargetId.TITLE_PENCIL),
        title = "Title styling",
        caption = "Style your title with custom fonts, colors, and highlights.",
        requiresEditingMode = true,
    ),
    SIDEBAR_MENU(
        screen = TourScreen.EDITOR,
        targetIds = listOf(TourTargetId.EDITOR_SIDEBAR_MENU),
        title = "Note sidebar",
        caption = "Open \u2630 for note options like lock, wallpaper, Share & export, and Send to calendar. These options change per template.",
        requiresEditingMode = false,
    ),
    VIEWER_MODE(
        screen = TourScreen.EDITOR,
        targetIds = listOf(TourTargetId.VIEWER_MODE_ICON),
        title = "Viewer mode",
        caption = "Tap the page icon for a read-only view with editing tools hidden. Tap the pencil to edit again.",
        requiresEditingMode = true,
    ),
    UNDO_REDO(
        screen = TourScreen.EDITOR,
        targetIds = listOf(TourTargetId.UNDO_REDO),
        title = "Undo & Redo",
        caption = "Step backward or forward through recent edits any time.",
        requiresEditingMode = true,
    ),
    HOME_OVERVIEW(
        screen = TourScreen.HOME,
        targetIds = listOf(TourTargetId.HOME_NEW_NOTE_FAB, TourTargetId.HOME_SAMPLE_NOTE_CARD),
        title = "Home & templates",
        caption = "Tap + to pick from 8 templates. Long-press any note card to tint, pin, or select it.",
        requiresEditingMode = false,
    ),
    ENDING(
        screen = TourScreen.HOME,
        targetIds = emptyList(),
        title = "You're all set",
        caption = "The Field Guide in the sidebar answers everything else—templates, tools, security, and backups.",
        requiresEditingMode = false,
    );

    val isFirstSpotlight: Boolean get() = this == TOOLBOX
    val isEnding: Boolean get() = this == ENDING

    /** 1-based index for the 6 spotlight stops (TOOLBOX..HOME_OVERVIEW), or null for ENDING. */
    val spotlightStepNumber: Int? get() = if (isEnding) null else ordinal + 1

    companion object {
        const val TOTAL_SPOTLIGHT_STOPS: Int = 6
    }
}

sealed interface GuidedTourPhase {
    data object Inactive : GuidedTourPhase
    data class Active(
        val sampleNoteId: Long,
        val stop: TourStop,
        /** Where Back returns to from the ending card when the user skipped ahead to it. */
        val skippedFrom: TourStop? = null,
    ) : GuidedTourPhase
}

/**
 * Pure state machine driving the first-run / replayable guided tour.
 * Coordinates step order, Back/Next/Skip transitions, and persisting the offered flag.
 */
class GuidedTourStateMachine(
    private val settings: SettingsRepository? = null,
) {
    private val _phase = MutableStateFlow<GuidedTourPhase>(GuidedTourPhase.Inactive)
    val phase: StateFlow<GuidedTourPhase> = _phase.asStateFlow()

    val isActive: Boolean get() = _phase.value is GuidedTourPhase.Active

    suspend fun skipOffer() {
        settings?.setGuidedTourOffered(true)
    }

    suspend fun start(sampleNoteId: Long) {
        settings?.setGuidedTourOffered(true)
        _phase.value = GuidedTourPhase.Active(sampleNoteId = sampleNoteId, stop = TourStop.TOOLBOX)
    }

    fun next(): TourStop? {
        val current = _phase.value as? GuidedTourPhase.Active ?: return null
        val stops = TourStop.entries
        val nextIndex = current.stop.ordinal + 1
        if (nextIndex >= stops.size) return current.stop
        val nextStop = stops[nextIndex]
        _phase.value = current.copy(stop = nextStop)
        return nextStop
    }

    /**
     * Moves back one step. Leaving from the first step goes to the ending card (so the user still
     * chooses whether to keep the sample note), and Back on an ending reached by skipping returns
     * to the step the user skipped from.
     */
    fun back(): TourStop? {
        val current = _phase.value as? GuidedTourPhase.Active ?: return null
        if (current.stop.isEnding && current.skippedFrom != null) {
            _phase.value = current.copy(stop = current.skippedFrom, skippedFrom = null)
            return current.skippedFrom
        }
        val prevIndex = current.stop.ordinal - 1
        if (prevIndex < 0) return skipToEnding()
        val prevStop = TourStop.entries[prevIndex]
        _phase.value = current.copy(stop = prevStop)
        return prevStop
    }

    /** "Skip tour": jump to the ending card, which asks whether to keep the sample note. */
    fun skipToEnding(): TourStop? {
        val current = _phase.value as? GuidedTourPhase.Active ?: return null
        if (current.stop.isEnding) return current.stop
        _phase.value = current.copy(stop = TourStop.ENDING, skippedFrom = current.stop)
        return TourStop.ENDING
    }

    /** Ends the tour immediately (e.g. the sample note was deleted elsewhere). */
    fun skipTour() {
        _phase.value = GuidedTourPhase.Inactive
    }

    /** Completes the tour and returns the sample note ID if the user chose to delete it. */
    fun complete(keepSampleNote: Boolean): Long? {
        val current = _phase.value as? GuidedTourPhase.Active
        _phase.value = GuidedTourPhase.Inactive
        return if (!keepSampleNote) current?.sampleNoteId else null
    }
}

object GuidedTourSampleNote {
    const val TITLE = "Welcome to OrbitPad"

    fun buildDoc(): StandardDoc = StandardDoc(
        blocks = listOf(
            TextBlock(
                html = "<h2>Ready for launch!</h2><p>Your notes, drawings, and checklists stay offline and encrypted on your device. Try formatting this text or styling the title above.</p>",
            ),
            ChecklistBlock(
                items = listOf(
                    CheckItem(text = "Explore the Toolbox for colors, fonts, and lists", checked = false),
                    CheckItem(text = "Try Viewer mode for distraction-free reading", checked = false),
                ),
            ),
            TextBlock(html = ""),
        ),
    )

    fun buildContentJson(): String = NoteContentCodec.encodeStandard(buildDoc())

    // The Home card preview joins lines with spaces, so the heading carries its own punctuation
    // ("Ready for launch! Your notes…"); the editor rebuilds this text from the blocks anyway.
    fun buildBody(): String = listOf(
        "Ready for launch!",
        "Your notes, drawings, and checklists stay offline and encrypted on your device. Try formatting this text or styling the title above.",
        "\u2610 Explore the Toolbox for colors, fonts, and lists",
        "\u2610 Try Viewer mode for distraction-free reading",
    ).joinToString("\n")
}
