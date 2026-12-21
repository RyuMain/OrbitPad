package com.example.orbitpad

import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshots.ObserverHandle
import androidx.compose.runtime.snapshots.Snapshot
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.longClick
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewModelScope
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.example.orbitpad.domain.content.AirlockEntry
import com.example.orbitpad.domain.content.AirlockEntryTheme
import com.example.orbitpad.domain.model.NoteTemplate
import com.example.orbitpad.ui.editor.airlock.AirlockBadgeIcon
import com.example.orbitpad.ui.editor.airlock.AirlockEditorViewModel
import com.example.orbitpad.ui.editor.airlock.AirlockEntryState
import com.example.orbitpad.ui.editor.airlock.AirlockEntryStudioDialog
import com.example.orbitpad.ui.editor.airlock.EntryBox
import com.example.orbitpad.ui.editor.airlock.EntryStudioTab
import androidx.compose.runtime.Composable
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.isFocused
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isDialog
import androidx.compose.ui.test.onAllNodesWithText
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import com.example.orbitpad.ui.navigation.EditorKey
import com.example.orbitpad.ui.theme.OrbitPadTheme
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withContext
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.fail
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import kotlin.time.Duration.Companion.milliseconds

@RunWith(AndroidJUnit4::class)
class AirlockCustomizationTest {

    @get:Rule
    val composeRule = createComposeRule()

    private val app = InstrumentationRegistry.getInstrumentation().targetContext.applicationContext as OrbitPadApp
    private val c = app.container
    private val created = mutableListOf<Long>()
    private val vms = mutableListOf<AirlockEditorViewModel>()
    private var writeObserver: ObserverHandle? = null

    @Before
    fun startSnapshotNotifications() {
        val main = Handler(Looper.getMainLooper())
        var scheduled = false
        writeObserver = Snapshot.registerGlobalWriteObserver {
            if (!scheduled) {
                scheduled = true
                main.post {
                    scheduled = false
                    Snapshot.sendApplyNotifications()
                }
            }
        }
    }

    @After
    fun cleanUp() = runBlocking {
        writeObserver?.dispose()
        withContext(Dispatchers.Main) {
            vms.forEach { it.viewModelScope.cancel() }
            vms.clear()
        }
        if (created.isNotEmpty()) {
            c.notes.softDelete(created)
            c.notes.purgeDeleted(created)
            created.clear()
        }
    }

    /** One box wired to the combined Customize entry menu, the same way AirlockEditor does it. */
    @Composable
    private fun BoxWithStudio(
        entry: AirlockEntryState,
        expanded: Boolean,
        isAstronaut: Boolean = true,
    ) {
        var open by remember { mutableStateOf(false) }
        OrbitPadTheme(darkTheme = true) {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(12.dp)) {
                EntryBox(
                    entry = entry,
                    expanded = expanded,
                    matched = false,
                    currentMatch = false,
                    query = "",
                    maskSecrets = true,
                    pendingFocusId = null,
                    onConsumeFocus = {},
                    onToggleExpanded = {},
                    copy = { _, _ -> },
                    onDelete = {},
                    onCustomize = { open = true },
                    isAstronaut = isAstronaut,
                )
            }
            if (open) {
                AirlockEntryStudioDialog(
                    entry = entry,
                    initialTab = EntryStudioTab.TITLE,
                    onRename = { entry.label = it },
                    onNameStyle = { color, bold, italic ->
                        entry.nameColorArgb = color
                        entry.nameBold = bold
                        entry.nameItalic = italic
                    },
                    onBadge = { color, icon ->
                        entry.badgeColorArgb = color
                        entry.badgeIconKey = icon
                    },
                    onAppearance = { color, theme ->
                        entry.cardColorArgb = color
                        entry.cardThemeKey = theme
                    },
                    onDismiss = { open = false },
                    isAstronaut = isAstronaut,
                )
            }
        }
    }

    @Test
    fun accountsCanBeAddedNamedAndCopiedInsideABox() {
        val entry = AirlockEntryState(AirlockEntry(id = "e1", label = "Google"))
        val copied = mutableListOf<Pair<String, String>>()
        composeRule.setContent {
            OrbitPadTheme(darkTheme = true) {
                Column(Modifier.padding(12.dp)) {
                    EntryBox(
                        entry = entry,
                        expanded = true,
                        matched = false,
                        currentMatch = false,
                        query = "",
                        maskSecrets = true,
                        pendingFocusId = null,
                        onConsumeFocus = {},
                        onToggleExpanded = {},
                        copy = { label, value -> copied += label to value },
                        onDelete = {},
                        onCustomize = {},
                    )
                }
            }
        }

        composeRule.onNodeWithText("Add account", substring = true).performClick()
        composeRule.waitForIdle()
        // The new account's name field takes focus, ready to type.
        composeRule.onNode(isFocused()).performTextInput("Work")
        assertEquals("Work", entry.accounts.single().label)
        composeRule.runOnIdle {
            entry.accounts.single().username = "me@work.com"
            entry.accounts.single().secret = "s3cret"
            entry.toggleAccount(entry.accounts.single().id)
        }

        composeRule.onNodeWithText("me@work.com").assertIsDisplayed()
        composeRule.onAllNodesWithText("s3cret").assertCountEquals(0)
        composeRule.onNode(hasText(" User", substring = true) and hasClickAction()).performClick()
        composeRule.onNode(hasText(" Pass", substring = true) and hasClickAction()).performClick()
        assertEquals(listOf("Work username" to "me@work.com", "Work password" to "s3cret"), copied)
    }

    @Test
    fun goldThemesAreHiddenUntilUnlocked() {
        val entry = AirlockEntryState(AirlockEntry(id = "e1", label = "Vault", username = "u", secret = "p"))
        composeRule.setContent { BoxWithStudio(entry, expanded = false, isAstronaut = false) }

        composeRule.onNodeWithText("Vault").performTouchInput { longClick() }
        composeRule.onNodeWithText("Theme").performClick()
        composeRule.onNodeWithText("App themes").performClick()

        // The secret gold themes aren't listed at all, and nothing shows as locked.
        composeRule.onAllNodesWithText(AirlockEntryTheme.ASTRONAUT_DARK.label).assertCountEquals(0)
        composeRule.onAllNodesWithText(AirlockEntryTheme.ASTRONAUT_LIGHT.label).assertCountEquals(0)
        composeRule.onAllNodesWithContentDescription("Locked").assertCountEquals(0)
        assertNull(entry.cardThemeKey)
    }

    @Test
    fun solarObsidianIsSelectableForAstronauts() {
        val entry = AirlockEntryState(AirlockEntry(id = "e1", label = "Vault", username = "u", secret = "p"))
        composeRule.setContent { BoxWithStudio(entry, expanded = false, isAstronaut = true) }

        composeRule.onNodeWithText("Vault").performTouchInput { longClick() }
        composeRule.onNodeWithText("Theme").performClick()
        composeRule.onNodeWithText("App themes").performClick()
        composeRule.onAllNodesWithContentDescription("Locked").assertCountEquals(0)

        composeRule.onNodeWithText(AirlockEntryTheme.ASTRONAUT_DARK.label).performScrollTo().performClick()
        assertEquals(AirlockEntryTheme.ASTRONAUT_DARK.key, entry.cardThemeKey)
    }

    @Test
    fun penBetweenDeleteAndDoneOpensOneMenuForTitleIconAndTheme() {
        val entry = AirlockEntryState(AirlockEntry(id = "e1", label = "GitHub", username = "dev@orbit.app", secret = "abc"))
        composeRule.setContent { BoxWithStudio(entry, expanded = true) }

        // The old badge pen is gone; the only pen is the one between Delete and Done.
        composeRule.onAllNodesWithContentDescription("Edit badge").assertCountEquals(0)
        composeRule.onNodeWithContentDescription("Customize entry").performClick()
        composeRule.onNodeWithText("Customize entry").assertIsDisplayed()

        // Title tab: name style.
        composeRule.onNodeWithText("Bold").performClick()
        composeRule.onNodeWithText("Italic").performClick()
        composeRule.onNodeWithContentDescription("Solar Gold").performScrollTo().performClick()
        assertFalse(entry.nameBold)
        assertTrue(entry.nameItalic)
        assertNotNull(entry.nameColorArgb)

        // Icon tab: badge color + glyph.
        composeRule.onNodeWithText("Icon").performClick()
        composeRule.onNodeWithContentDescription("Aurora Mint").performScrollTo().performClick()
        composeRule.onNodeWithText("Custom icon").performClick()
        composeRule.onNodeWithText("Key").performScrollTo().performClick()
        assertNotNull(entry.badgeColorArgb)
        assertEquals(AirlockBadgeIcon.KEY.key, entry.badgeIconKey)

        // Theme tab: app theme.
        composeRule.onNodeWithText("Theme").performClick()
        composeRule.onNodeWithText("App themes").performClick()
        composeRule.onNodeWithText(AirlockEntryTheme.NEBULA.label).performScrollTo().performClick()
        assertEquals(AirlockEntryTheme.NEBULA.key, entry.cardThemeKey)

        // Reset only clears the open tab.
        composeRule.onNodeWithText("Reset theme").performClick()
        assertNull(entry.cardThemeKey)
        assertNotNull(entry.badgeColorArgb)
        assertTrue(entry.nameItalic)

        // The open box has its own Done too; tap the menu's one.
        composeRule.onNode(hasText("Done") and hasAnyAncestor(isDialog())).performClick()
        composeRule.onAllNodesWithText("Customize entry").assertCountEquals(0)
    }

    @Test
    fun longPressOnClosedBoxOpensTheSameCombinedMenu() {
        val entry = AirlockEntryState(AirlockEntry(id = "e1", label = "Vault", username = "u", secret = "p"))
        composeRule.setContent { BoxWithStudio(entry, expanded = false) }

        composeRule.onNodeWithText("Vault").performTouchInput { longClick() }
        composeRule.onNodeWithText("Customize entry").assertIsDisplayed()

        // All three sections are reachable from the long-press menu.
        composeRule.onNodeWithText("Title").assertIsDisplayed()
        composeRule.onNodeWithText("Icon").assertIsDisplayed()
        composeRule.onNodeWithText("Theme").performClick()

        composeRule.onNodeWithContentDescription("Lunar Mint").performScrollTo().performClick()
        assertNotNull(entry.cardColorArgb)
        assertNull(entry.cardThemeKey)

        composeRule.onNodeWithText("App themes").performClick()
        AirlockEntryTheme.entries.forEach { theme ->
            composeRule.onNodeWithText(theme.label).performScrollTo().assertIsDisplayed()
        }
        composeRule.onNodeWithText(AirlockEntryTheme.NEBULA.label).performScrollTo().performClick()
        assertEquals(AirlockEntryTheme.NEBULA.key, entry.cardThemeKey)
        assertNull(entry.cardColorArgb)

        composeRule.onNodeWithText("Reset theme").performClick()
        assertNull(entry.cardColorArgb)
        assertNull(entry.cardThemeKey)
    }

    @Test
    fun airlockViewModelPersistsAndReloadsEntryCustomizations() = runBlocking {
        val profileId = c.profiles.observeProfiles().first().first().id
        val noteId = c.notes.createNote(profileId, NoteTemplate.AIRLOCK, title = "airlock-custom-test")
        created += noteId

        val vm1 = withContext(Dispatchers.Main) {
            AirlockEditorViewModel(c, EditorKey(noteId, NoteTemplate.AIRLOCK.name, isNew = true)).also { vms += it }
        }
        val loadDeadline = SystemClock.uptimeMillis() + 5_000L
        while (!vm1.loaded) {
            delay(25.milliseconds)
            if (SystemClock.uptimeMillis() > loadDeadline) fail("vm1 never loaded")
        }

        withContext(Dispatchers.Main) {
            vm1.entries[0].label = "PayPal"
            vm1.entries[0].username = "me@orbit.app"
            vm1.entries[0].secret = "s3cret"
            vm1.entries[0].addAccount()
            vm1.entries[0].accounts[0].apply {
                label = "Work"
                username = "me@work.app"
                secret = "w0rk"
            }
            vm1.updateEntryBadge(vm1.entries[0].id, 0xFF4E7DFFL, AirlockBadgeIcon.CARD.key)
            vm1.updateEntryCardAppearance(vm1.entries[0].id, null, AirlockEntryTheme.AURORA.key)
            vm1.updateEntryNameStyle(vm1.entries[0].id, 0xFFE5A93BL, bold = false, italic = true)

            val secondId = vm1.addEntry()
            vm1.entries.first { it.id == secondId }.apply {
                label = "Router"
                secret = "wifi-pass"
            }
            vm1.updateEntryBadge(secondId, 0xFF2CB591L, AirlockBadgeIcon.WIFI.key)
            vm1.updateEntryCardAppearance(secondId, 0xFFC2E8D8L, null)

            // Verify Boxes -> Text -> Boxes session preservation keeps entry styles by label.
            vm1.switchToText()
            vm1.switchToBoxes(vm1.previewBoxes())
        }

        // Wait for autosave (triggered by changeFingerprint including badge/card fields).
        val saveDeadline = SystemClock.uptimeMillis() + 5_000L
        while (true) {
            val stored = c.notes.getNote(noteId)?.content.orEmpty()
            if (AirlockEntryTheme.AURORA.key in stored && AirlockBadgeIcon.WIFI.key in stored) break
            delay(40.milliseconds)
            if (SystemClock.uptimeMillis() > saveDeadline) fail("autosave never persisted customization: $stored")
        }

        val vm2 = withContext(Dispatchers.Main) {
            AirlockEditorViewModel(c, EditorKey(noteId, NoteTemplate.AIRLOCK.name, isNew = false)).also { vms += it }
        }
        val reloadDeadline = SystemClock.uptimeMillis() + 5_000L
        while (!vm2.loaded) {
            delay(25.milliseconds)
            if (SystemClock.uptimeMillis() > reloadDeadline) fail("vm2 never loaded")
        }

        val reloadedRouter = vm2.entries.first { it.label == "Router" }
        assertEquals(0xFF2CB591L, reloadedRouter.badgeColorArgb)
        assertEquals(AirlockBadgeIcon.WIFI.key, reloadedRouter.badgeIconKey)
        assertEquals(0xFFC2E8D8L, reloadedRouter.cardColorArgb)
        assertNull(reloadedRouter.cardThemeKey)

        val reloadedPayPal = vm2.entries.first { it.label == "PayPal" }
        val reloadedAccount = reloadedPayPal.accounts.single()
        assertEquals("Work", reloadedAccount.label)
        assertEquals("me@work.app", reloadedAccount.username)
        assertEquals("w0rk", reloadedAccount.secret)
        assertEquals(0xFF4E7DFFL, reloadedPayPal.badgeColorArgb)
        assertEquals(AirlockBadgeIcon.CARD.key, reloadedPayPal.badgeIconKey)
        assertNull(reloadedPayPal.cardColorArgb)
        assertEquals(AirlockEntryTheme.AURORA.key, reloadedPayPal.cardThemeKey)
        assertEquals(0xFFE5A93BL, reloadedPayPal.nameColorArgb)
        assertFalse(reloadedPayPal.nameBold)
        assertTrue(reloadedPayPal.nameItalic)
        // Unstyled entries keep the default name look.
        assertTrue(reloadedRouter.nameBold)
        assertNull(reloadedRouter.nameColorArgb)
    }
}
