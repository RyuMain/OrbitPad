package com.example.orbitpad.domain.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class HomeWallpaperTest {

    @Test
    fun `preset lookup resolves all built-in cosmic wallpapers`() {
        HomeWallpaperPreset.entries.forEach { preset ->
            assertEquals(preset, HomeWallpaperPreset.fromStorage(preset.key))
            assertFalse(HomeWallpaperPreset.isCustomPhoto(preset.key))
            assertEquals(preset.label, HomeWallpaperPreset.describe(preset.key))
        }
    }

    @Test
    fun `custom photo paths and null are distinguished from presets`() {
        assertNull(HomeWallpaperPreset.fromStorage(null))
        assertFalse(HomeWallpaperPreset.isCustomPhoto(null))
        assertEquals("Orbital starfield (Default)", HomeWallpaperPreset.describe(null))

        val path = "/data/user/0/com.example.orbitpad/files/home_wallpapers/abc.img"
        assertNull(HomeWallpaperPreset.fromStorage(path))
        assertTrue(HomeWallpaperPreset.isCustomPhoto(path))
        assertEquals("Custom photo active", HomeWallpaperPreset.describe(path))
    }
}
