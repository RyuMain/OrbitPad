package com.example.orbitpad.ui.tour

import androidx.compose.ui.geometry.Rect
import com.example.orbitpad.domain.content.ChecklistBlock
import com.example.orbitpad.domain.content.ChecklistTemplate
import com.example.orbitpad.domain.content.NoteContentCodec
import com.example.orbitpad.domain.content.TextBlock
import com.example.orbitpad.domain.content.TitleStyle
import com.example.orbitpad.domain.repository.SettingsRepository
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class GuidedTourTest {

    @Test
    fun `tour progresses through stops in exact order`() = runBlocking {
        val settings = FakeSettingsRepository()
        val machine = GuidedTourStateMachine(settings)

        assertEquals(GuidedTourPhase.Inactive, machine.phase.value)
        machine.start(sampleNoteId = 42L)

        val visited = mutableListOf<TourStop>()
        visited += (machine.phase.value as GuidedTourPhase.Active).stop
        while (true) {
            val current = (machine.phase.value as GuidedTourPhase.Active).stop
            if (current == TourStop.ENDING) break
            machine.next()
            visited += (machine.phase.value as GuidedTourPhase.Active).stop
        }

        assertEquals(
            listOf(
                TourStop.TOOLBOX,
                TourStop.TITLE_PENCIL,
                TourStop.SIDEBAR_MENU,
                TourStop.VIEWER_MODE,
                TourStop.UNDO_REDO,
                TourStop.HOME_OVERVIEW,
                TourStop.ENDING,
            ),
            visited,
        )

        assertEquals(TourScreen.EDITOR, TourStop.TOOLBOX.screen)
        assertEquals(TourScreen.EDITOR, TourStop.UNDO_REDO.screen)
        assertEquals(TourScreen.HOME, TourStop.HOME_OVERVIEW.screen)
        assertEquals(TourScreen.HOME, TourStop.ENDING.screen)
        assertTrue(TourStop.TOOLBOX.requiresToolboxCollapsed)
        assertTrue(TourStop.TOOLBOX.requiresEditingMode)
        assertTrue(TourStop.TITLE_PENCIL.requiresEditingMode)
        assertTrue(TourStop.VIEWER_MODE.requiresEditingMode)
        assertTrue(TourStop.UNDO_REDO.requiresEditingMode)
    }

    @Test
    fun `back moves one step back and leaves via the ending card on the first step`() = runBlocking {
        val machine = GuidedTourStateMachine()
        machine.start(sampleNoteId = 10L)

        assertEquals(TourStop.TITLE_PENCIL, machine.next())
        assertEquals(TourStop.SIDEBAR_MENU, machine.next())
        assertEquals(TourStop.TITLE_PENCIL, machine.back())
        assertEquals(TourStop.TOOLBOX, machine.back())

        // Back on the first step opens the ending card, so the sample note choice is still offered.
        assertEquals(TourStop.ENDING, machine.back())
        assertEquals(TourStop.ENDING, (machine.phase.value as GuidedTourPhase.Active).stop)
        // ...and Back from there returns to where the user was.
        assertEquals(TourStop.TOOLBOX, machine.back())
    }

    @Test
    fun `skip jumps to the ending card and back returns to the skipped step`() = runBlocking {
        val machine = GuidedTourStateMachine()
        machine.start(sampleNoteId = 7L)
        machine.next()
        machine.next()

        assertEquals(TourStop.ENDING, machine.skipToEnding())
        val active = machine.phase.value as GuidedTourPhase.Active
        assertEquals(TourStop.ENDING, active.stop)
        assertEquals(TourStop.SIDEBAR_MENU, active.skippedFrom)
        assertTrue(machine.isActive)

        assertEquals(TourStop.SIDEBAR_MENU, machine.back())

        // Reaching the ending normally: Back goes to the previous stop as usual.
        repeat(4) { machine.next() }
        assertEquals(TourStop.ENDING, (machine.phase.value as GuidedTourPhase.Active).stop)
        assertEquals(TourStop.HOME_OVERVIEW, machine.back())
    }

    @Test
    fun `skipTour ends immediately for a missing sample note`() = runBlocking {
        val machine = GuidedTourStateMachine()
        machine.start(sampleNoteId = 7L)
        machine.skipTour()
        assertEquals(GuidedTourPhase.Inactive, machine.phase.value)
        assertFalse(machine.isActive)
    }

    @Test
    fun `small targets get a circle that stays inside the screen`() {
        val bounds = Rect(16f, 80f, 1064f, 2200f)
        // Icon button tucked into the top-left corner.
        val corner = spotlightRect(Rect(10f, 70f, 136f, 196f), bounds, padPx = 21f, smallTargetPx = 160f, smallPadPx = 10f)
        assertEquals(corner.width, corner.height, 0.01f)
        assertTrue(corner.left >= 10f - 0.01f) // never smaller than the target itself
        assertEquals(Rect(10f, 70f, 136f, 196f).center, corner.center)

        // Wide target running off the right edge: cropped inside the bounds.
        val wide = spotlightRect(Rect(780f, 70f, 1080f, 196f), bounds, padPx = 21f, smallTargetPx = 160f, smallPadPx = 10f)
        assertTrue(wide.right <= bounds.right + 0.01f)
        assertTrue(wide.top >= bounds.top - 0.01f)
    }

    @Test
    fun `complete returns sample note id only when deleting`() = runBlocking {
        val machine = GuidedTourStateMachine()

        machine.start(sampleNoteId = 99L)
        assertNull(machine.complete(keepSampleNote = true))
        assertEquals(GuidedTourPhase.Inactive, machine.phase.value)

        machine.start(sampleNoteId = 101L)
        assertEquals(101L, machine.complete(keepSampleNote = false))
        assertEquals(GuidedTourPhase.Inactive, machine.phase.value)
    }

    @Test
    fun `first-launch flag persists on skipOffer and on start`() = runBlocking {
        val skipSettings = FakeSettingsRepository()
        assertFalse(skipSettings.guidedTourOffered.first())
        val skipMachine = GuidedTourStateMachine(skipSettings)
        skipMachine.skipOffer()
        assertTrue(skipSettings.guidedTourOffered.first())
        assertFalse(skipMachine.isActive)

        val startSettings = FakeSettingsRepository()
        assertFalse(startSettings.guidedTourOffered.first())
        val startMachine = GuidedTourStateMachine(startSettings)
        startMachine.start(sampleNoteId = 1L)
        assertTrue(startSettings.guidedTourOffered.first())
        assertTrue(startMachine.isActive)
    }

    @Test
    fun `sample note has heading, paragraph, and 2-item checklist`() {
        assertEquals("Welcome to OrbitPad", GuidedTourSampleNote.TITLE)
        val doc = NoteContentCodec.decodeStandard(GuidedTourSampleNote.buildContentJson())
        val textBlock = doc.blocks.first() as TextBlock
        assertTrue(textBlock.html.contains("<h2>"))
        assertTrue(textBlock.html.contains("<p>"))
        val checklistBlock = doc.blocks.filterIsInstance<ChecklistBlock>().single()
        assertEquals(2, checklistBlock.items.size)
        assertTrue(checklistBlock.items.all { it.text.isNotBlank() && !it.checked })
        assertTrue(GuidedTourSampleNote.buildBody().startsWith("Ready for launch!"))
    }

    @Test
    fun `caption placement avoids spotlight target bounds`() {
        val cardH = 300f
        val gap = 24f

        // Bottom target (Toolbox pill): caption should sit above it.
        val bottomTarget = Rect(600f, 1900f, 1000f, 2040f)
        val topAboveBottom = computeCaptionTopPx(
            containerHeightPx = 2200f,
            safeTopPx = 100f,
            safeBottomPx = 2100f,
            cardHeightPx = cardH,
            gapPx = gap,
            targetRects = listOf(bottomTarget),
        )
        assertTrue(topAboveBottom + cardH <= bottomTarget.top - gap + 1f)

        // Top target (top bar button): caption should sit below it.
        val topTarget = Rect(40f, 110f, 160f, 210f)
        val topBelowTop = computeCaptionTopPx(
            containerHeightPx = 2200f,
            safeTopPx = 100f,
            safeBottomPx = 2100f,
            cardHeightPx = cardH,
            gapPx = gap,
            targetRects = listOf(topTarget),
        )
        assertTrue(topBelowTop >= topTarget.bottom + gap - 1f)

        // Dual Home targets (card near top + FAB near bottom): caption sits cleanly between them.
        val sampleCard = Rect(40f, 260f, 520f, 760f)
        val fab = Rect(880f, 1880f, 1040f, 2040f)
        val betweenTop = computeCaptionTopPx(
            containerHeightPx = 2200f,
            safeTopPx = 100f,
            safeBottomPx = 2100f,
            cardHeightPx = cardH,
            gapPx = gap,
            targetRects = listOf(fab, sampleCard),
        )
        assertTrue(betweenTop >= sampleCard.bottom + gap - 1f)
        assertTrue(betweenTop + cardH <= fab.top - gap + 1f)
    }

    private class FakeSettingsRepository : SettingsRepository {
        private val _guidedTourOffered = MutableStateFlow(false)
        override val darkTheme: Flow<Boolean> = MutableStateFlow(true)
        override val astronautThemeEnabled: Flow<Boolean> = MutableStateFlow(false)
        override val activeProfileId: Flow<Long?> = MutableStateFlow(1L)
        override val goldUnlocked: Flow<Boolean> = MutableStateFlow(false)
        override val homeWallpaperPath: Flow<String?> = MutableStateFlow(null)
        override val defaultTitleStyle: Flow<TitleStyle> = MutableStateFlow(TitleStyle.Empty)
        override val checklistTemplates: Flow<List<ChecklistTemplate>> = MutableStateFlow(emptyList())
        override val airlockSkipBoxesPrompt: Flow<Boolean> = MutableStateFlow(false)
        override val guidedTourOffered: Flow<Boolean> = _guidedTourOffered
        override val biometricEnabled: Flow<Boolean> = MutableStateFlow(false)

        override suspend fun setDarkTheme(dark: Boolean) = Unit
        override suspend fun setAstronautThemeEnabled(enabled: Boolean) = Unit
        override suspend fun setActiveProfile(profileId: Long) = Unit
        override suspend fun setGoldUnlocked(unlocked: Boolean) = Unit
        override suspend fun setHomeWallpaperPath(path: String?) = Unit
        override suspend fun setDefaultTitleStyle(style: TitleStyle) = Unit
        override suspend fun setChecklistTemplates(templates: List<ChecklistTemplate>) = Unit
        override suspend fun setAirlockSkipBoxesPrompt(skip: Boolean) = Unit
        override suspend fun setGuidedTourOffered(offered: Boolean) {
            _guidedTourOffered.value = offered
        }
        override suspend fun setBiometricEnabled(enabled: Boolean) = Unit
        override suspend fun pinThrottle(): Pair<Int, Long> = 0 to 0L
        override suspend fun setPinThrottle(failures: Int, lockedUntil: Long) = Unit
    }
}
