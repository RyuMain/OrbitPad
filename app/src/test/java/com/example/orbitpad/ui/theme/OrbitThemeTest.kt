package com.example.orbitpad.ui.theme

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import com.example.orbitpad.ui.AppUiState
import com.example.orbitpad.ui.sidebar.frostedDrawerColors
import com.example.orbitpad.ui.sidebar.sidebarButtonColors
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.max
import kotlin.math.min

class OrbitThemeTest {

    private fun contrastRatio(a: Color, b: Color): Float {
        val la = a.luminance()
        val lb = b.luminance()
        val lighter = max(la, lb)
        val darker = min(la, lb)
        return (lighter + 0.05f) / (darker + 0.05f)
    }

    @Test
    fun `non-astronaut tiers do not activate gold gradients`() {
        assertNull(orbitGoldGradients(darkTheme = true, astronautTheme = false))
        assertNull(orbitGoldGradients(darkTheme = false, astronautTheme = false))
    }

    @Test
    fun `astronaut theme active state requires both the secret unlock and opt-in toggle`() {
        assertFalse(AppUiState(goldUnlocked = false, astronautThemeEnabled = false).isAstronautThemeActive)
        assertFalse(AppUiState(goldUnlocked = false, astronautThemeEnabled = true).isAstronautThemeActive)
        assertFalse(AppUiState(goldUnlocked = true, astronautThemeEnabled = false).isAstronautThemeActive)
        assertTrue(AppUiState(goldUnlocked = true, astronautThemeEnabled = true).isAstronautThemeActive)
    }

    @Test
    fun `astronaut tier provides distinct dark and light golden gradients`() {
        val darkGold = orbitGoldGradients(darkTheme = true, astronautTheme = true)
        val lightGold = orbitGoldGradients(darkTheme = false, astronautTheme = true)

        assertNotNull(darkGold)
        assertNotNull(lightGold)
        assertNotEquals(darkGold!!.skyColors, lightGold!!.skyColors)
        assertNotEquals(darkGold.cardColors, lightGold.cardColors)
        assertTrue(darkGold.skyColors.size >= 3)
        assertTrue(lightGold.skyColors.size >= 3)
        assertTrue(darkGold.accentFillColors.size >= 3)
        assertTrue(lightGold.accentFillColors.size >= 3)
    }

    @Test
    fun `dark and light polarity detection remains accurate for astronaut schemes`() {
        val darkScheme = orbitColorScheme(darkTheme = true, astronautTheme = true)
        val lightScheme = orbitColorScheme(darkTheme = false, astronautTheme = true)
        val darkExtended = orbitExtendedColors(darkTheme = true, astronautTheme = true)
        val lightExtended = orbitExtendedColors(darkTheme = false, astronautTheme = true)

        assertTrue(darkScheme.background.luminance() < 0.5f)
        assertTrue(lightScheme.background.luminance() >= 0.5f)
        assertNull(darkExtended.sun)
        assertNotNull(lightExtended.sun)
        assertEquals(AstroGoldPrimary, darkExtended.proAccent)
        assertEquals(AstroLightGoldPrimary, lightExtended.proAccent)
    }

    @Test
    fun `astronaut dark and light schemes meet AA text and accent contrast`() {
        for (dark in listOf(true, false)) {
            val scheme = orbitColorScheme(darkTheme = dark, astronautTheme = true)
            val gold = orbitGoldGradients(darkTheme = dark, astronautTheme = true)!!

            assertTrue(
                "onBackground contrast too low for dark=$dark",
                contrastRatio(scheme.onBackground, scheme.background) >= 4.5f,
            )
            assertTrue(
                "onSurface contrast too low for dark=$dark",
                contrastRatio(scheme.onSurface, scheme.surface) >= 4.5f,
            )
            assertTrue(
                "onSurfaceVariant contrast too low for dark=$dark",
                contrastRatio(scheme.onSurfaceVariant, scheme.surface) >= 4.5f,
            )
            assertTrue(
                "onPrimary contrast too low for dark=$dark",
                contrastRatio(scheme.onPrimary, scheme.primary) >= 4.5f,
            )
            assertTrue(
                "onPrimaryContainer contrast too low for dark=$dark",
                contrastRatio(scheme.onPrimaryContainer, scheme.primaryContainer) >= 4.5f,
            )
            gold.accentFillColors.forEach { stop ->
                assertTrue(
                    "FAB icon contrast too low on stop $stop for dark=$dark",
                    contrastRatio(gold.accentContentColor, stop) >= 4.5f,
                )
            }
        }
    }

    @Test
    fun `all theme modes define subtle drawer gradient matching dark or light polarity`() {
        for (dark in listOf(true, false)) {
            for (astronaut in listOf(false, true)) {
                val extended = orbitExtendedColors(darkTheme = dark, astronautTheme = astronaut)
                val scheme = orbitColorScheme(darkTheme = dark, astronautTheme = astronaut)
                assertTrue(extended.drawerColors.size >= 2)
                assertTrue(extended.drawerColors.distinct().size >= 2)
                extended.drawerColors.forEach { stop ->
                    if (dark) {
                        assertTrue("Dark drawer stop $stop too bright", stop.luminance() < 0.1f)
                    } else {
                        assertTrue("Light drawer stop $stop too dark", stop.luminance() > 0.7f)
                    }
                    assertTrue(
                        "Text contrast against drawer stop too low (dark=$dark, astronaut=$astronaut)",
                        contrastRatio(scheme.onBackground, stop) >= 4.5f,
                    )
                }
            }
        }
    }

    @Test
    fun `frosted drawer stops preserve gradient colors with subtle transparency`() {
        val base = orbitExtendedColors(darkTheme = true, astronautTheme = false).drawerColors
        val blurredDark = frostedDrawerColors(base, isDark = true, blurSupported = true)
        val blurredLight = frostedDrawerColors(base, isDark = false, blurSupported = true)
        val fallback = frostedDrawerColors(base, isDark = true, blurSupported = false)

        assertEquals(base.size, blurredDark.size)
        blurredDark.zip(base).forEach { [frosted, original] ->
            assertEquals(original.red, frosted.red, 0.001f)
            assertEquals(original.green, frosted.green, 0.001f)
            assertEquals(original.blue, frosted.blue, 0.001f)
            assertTrue(frosted.alpha in 0.70f..0.88f)
        }
        blurredLight.forEach { lightStop ->
            assertTrue(lightStop.alpha in 0.50f..0.68f)
            assertTrue(lightStop.alpha < blurredDark.first().alpha)
        }
        fallback.forEach { assertTrue(it.alpha > 0.90f) }
    }

    @Test
    fun `sidebar buttons define distinct contrast and subtle glowing borders in all themes`() {
        for (dark in listOf(true, false)) {
            for (astronaut in listOf(false, true)) {
                val scheme = orbitColorScheme(darkTheme = dark, astronautTheme = astronaut)
                val gold = orbitGoldGradients(darkTheme = dark, astronautTheme = astronaut)
                val extended = orbitExtendedColors(darkTheme = dark, astronautTheme = astronaut)

                val button = sidebarButtonColors(
                    scheme = scheme,
                    gold = gold,
                    isDark = dark,
                    interactive = true,
                )
                assertTrue(button.borderColors.size >= 2)
                assertTrue("Interactive button must have subtle glow (dark=$dark, astro=$astronaut)", button.glowColor.alpha in 0.10f..0.30f)
                assertTrue(button.container.alpha >= 0.88f)
                assertTrue(
                    "Button text contrast too low (dark=$dark, astro=$astronaut)",
                    contrastRatio(scheme.onSurface, button.container.copy(alpha = 1f)) >= 4.5f,
                )
                if (dark) {
                    assertTrue(
                        "Dark button container should lift above drawer backdrop",
                        button.container.luminance() > extended.drawerColors.last().luminance(),
                    )
                }

                val staticRow = sidebarButtonColors(
                    scheme = scheme,
                    gold = gold,
                    isDark = dark,
                    interactive = false,
                )
                assertEquals(0f, staticRow.glowColor.alpha, 0.001f)
                assertTrue(staticRow.container.alpha < button.container.alpha)
            }
        }
    }
}
