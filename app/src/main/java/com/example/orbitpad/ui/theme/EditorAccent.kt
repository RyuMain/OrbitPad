package com.example.orbitpad.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.toArgb
import kotlin.math.roundToInt

/**
 * The editors' accent: the theme primary with extra saturation so buttons, chips and checkmarks
 * pop against the notes. Light themes keep it deep enough to stay readable as text on near-white
 * surfaces (all four themes stay at WCAG AA, 4.5:1 or better).
 */
fun vividAccent(primary: Color, dark: Boolean): Color {
    if (dark) return primary.vivid(saturationBoost = 1.35f, minSaturation = 0.55f)
    // Cool hues (the blue themes) can be brightened and stay readable on white; warm golds can't.
    val hue = FloatArray(3).also { android.graphics.Color.colorToHSV(primary.toArgb(), it) }[0]
    val cool = hue in 180f..300f
    return primary.vivid(
        saturationBoost = 1.2f,
        minSaturation = 0.7f,
        minValue = if (cool) 0.82f else 0.62f,
        maxValue = if (cool) 0.88f else 0.7f,
    )
}

/** Boosts saturation and clamps brightness in HSV; greys and near-greys are left alone. */
fun Color.vivid(
    saturationBoost: Float,
    minSaturation: Float = 0f,
    minValue: Float = 0f,
    maxValue: Float = 1f,
): Color {
    val hsv = FloatArray(3)
    android.graphics.Color.colorToHSV(toArgb(), hsv)
    if (hsv[1] < 0.15f) return this
    hsv[1] = (hsv[1] * saturationBoost).coerceIn(minSaturation, 1f)
    hsv[2] = hsv[2].coerceIn(minValue, maxValue)
    return Color(android.graphics.Color.HSVToColor((alpha * 255f).roundToInt(), hsv))
}

/**
 * Wraps every note editor so the whole template (buttons, checkboxes, chips, cursors, dialogs)
 * shares the vivid accent. Only `primary` / `onPrimary` change; surfaces and backgrounds stay put.
 */
@Composable
fun VividEditorTheme(content: @Composable () -> Unit) {
    val scheme = MaterialTheme.colorScheme
    val vivid = remember(scheme) {
        val accent = vividAccent(scheme.primary, dark = scheme.background.luminance() < 0.5f)
        scheme.copy(primary = accent, onPrimary = readableContentColor(accent))
    }
    MaterialTheme(colorScheme = vivid, typography = MaterialTheme.typography, shapes = MaterialTheme.shapes, content = content)
}
