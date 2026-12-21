package com.example.orbitpad.ui.sidebar

import com.example.orbitpad.ui.sidebar.ClassicButton.A
import com.example.orbitpad.ui.sidebar.ClassicButton.B
import com.example.orbitpad.ui.sidebar.ClassicButton.DOWN
import com.example.orbitpad.ui.sidebar.ClassicButton.LEFT
import com.example.orbitpad.ui.sidebar.ClassicButton.RIGHT
import com.example.orbitpad.ui.sidebar.ClassicButton.START
import com.example.orbitpad.ui.sidebar.ClassicButton.UP
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class KonamiCodeDetectorTest {

    private fun KonamiCodeDetector.pressAll(vararg buttons: ClassicButton): List<Boolean> = buttons.map { press(it) }

    @Test
    fun `the exact code unlocks on the final A`() {
        val results = KonamiCodeDetector().pressAll(UP, UP, DOWN, DOWN, LEFT, RIGHT, LEFT, RIGHT, B, A)
        assertEquals(List(9) { false } + true, results)
    }

    @Test
    fun `extra presses before the code don't break it`() {
        val results = KonamiCodeDetector().pressAll(START, UP, UP, UP, DOWN, DOWN, LEFT, RIGHT, LEFT, RIGHT, B, A)
        assertTrue(results.last())
        assertEquals(1, results.count { it })
    }

    @Test
    fun `a wrong press inside the code doesn't unlock`() {
        val results = KonamiCodeDetector().pressAll(UP, UP, DOWN, DOWN, LEFT, RIGHT, LEFT, LEFT, B, A)
        assertFalse(results.any { it })
    }

    @Test
    fun `the code can be entered again after a success`() {
        val detector = KonamiCodeDetector()
        assertTrue(detector.pressAll(*KonamiCodeDetector.CODE.toTypedArray()).last())
        assertTrue(detector.pressAll(*KonamiCodeDetector.CODE.toTypedArray()).last())
    }
}
