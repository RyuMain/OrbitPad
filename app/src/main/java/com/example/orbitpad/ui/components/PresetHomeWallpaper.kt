package com.example.orbitpad.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Card
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.example.orbitpad.domain.model.HomeWallpaperPreset
import com.example.orbitpad.ui.theme.DeepSpace
import com.example.orbitpad.ui.theme.OrbitPadTheme
import kotlin.random.Random

private data class CosmicPalette(
    val base: Color,
    val primaryGlow: Color,
    val secondaryGlow: Color,
    val accentGlow: Color,
    /** Alpha at the core / mid-stop of the two large glows. */
    val glowCore: Float,
    val glowMid: Float,
    /** Alpha at the core of the small accent glow. */
    val accentCore: Float,
    val star: Color,
    val secondaryCore: Float = glowCore,
    val secondaryMid: Float = glowMid,
    /** When set, the base is a diagonal gradient from [base] (top-start) to this (bottom-end). */
    val baseEnd: Color? = null,
    /** Multiplier applied to every star's alpha. */
    val starAlpha: Float = 1f,
)

private fun HomeWallpaperPreset.darkPalette(): CosmicPalette = when (this) {
    // Violet-indigo & cyan-teal cosmic nebula (matching the sample aesthetic).
    HomeWallpaperPreset.NEBULA -> CosmicPalette(
        base = Color(0xFF10142C),
        primaryGlow = Color(0xFF7B4BE6),
        secondaryGlow = Color(0xFF4788B8),
        accentGlow = Color(0xFF3FA69A),
        glowCore = 0.82f, glowMid = 0.30f, accentCore = 0.40f,
        star = Color.White,
        secondaryCore = 0.84f, secondaryMid = 0.29f,
    )
    // Emerald-mint aurora wave over deep arctic space & cobalt bloom.
    HomeWallpaperPreset.AURORA -> CosmicPalette(
        base = Color(0xFF0A1420),
        primaryGlow = Color(0xFF28B899),
        secondaryGlow = Color(0xFF3E6FE0),
        accentGlow = Color(0xFF7D66E8),
        glowCore = 0.82f, glowMid = 0.30f, accentCore = 0.40f,
        star = Color.White,
        secondaryCore = 0.84f, secondaryMid = 0.29f,
    )
    // Warm amber-coral solar horizon blending into deep stardust plum.
    HomeWallpaperPreset.CORONA -> CosmicPalette(
        base = Color(0xFF160E20),
        primaryGlow = Color(0xFFD97248),
        secondaryGlow = Color(0xFF9F4BB8),
        accentGlow = Color(0xFFE0A952),
        glowCore = 0.82f, glowMid = 0.30f, accentCore = 0.40f,
        star = Color.White,
        secondaryCore = 0.84f, secondaryMid = 0.29f,
    )
}

/**
 * Daylight variants: a saturated two-tone sky with strong glows, so the presets stay vivid in
 * light mode. Avoid near-white bases or faint glows here: they read as frosted glass.
 */
private fun HomeWallpaperPreset.lightPalette(): CosmicPalette = when (this) {
    HomeWallpaperPreset.NEBULA -> CosmicPalette(
        base = Color(0xFFC4AEF7),
        baseEnd = Color(0xFF9CC4F5),
        primaryGlow = Color(0xFF7B3CF2),
        secondaryGlow = Color(0xFF2A7EE6),
        accentGlow = Color(0xFF12B5A2),
        glowCore = 0.74f, glowMid = 0.34f, accentCore = 0.38f,
        star = Color.White,
        starAlpha = 1.2f,
    )
    HomeWallpaperPreset.AURORA -> CosmicPalette(
        base = Color(0xFF94EBCF),
        baseEnd = Color(0xFF9DB8F7),
        primaryGlow = Color(0xFF0FC495),
        secondaryGlow = Color(0xFF356AF0),
        // Cyan, not violet: violet over the mint base turns muddy grey.
        accentGlow = Color(0xFF1CB6EC),
        glowCore = 0.70f, glowMid = 0.32f, accentCore = 0.50f,
        star = Color.White,
        starAlpha = 1.2f,
    )
    HomeWallpaperPreset.CORONA -> CosmicPalette(
        base = Color(0xFFFFC8A6),
        baseEnd = Color(0xFFE3B4F0),
        primaryGlow = Color(0xFFFF6326),
        secondaryGlow = Color(0xFFB040D8),
        accentGlow = Color(0xFFFFB013),
        glowCore = 0.68f, glowMid = 0.30f, accentCore = 0.60f,
        star = Color.White,
        starAlpha = 1.2f,
    )
}

/**
 * Dark-mode veil laid over a preset wallpaper (full-screen backdrop and note cards) to keep text
 * readable. Light mode draws its own daylight palette and needs no veil.
 */
val PresetDarkVeil = DeepSpace.copy(alpha = 0.10f)

/** True when the active theme is light, so presets should render their daylight variant. */
@Composable
@ReadOnlyComposable
fun presetWallpaperIsLight(): Boolean = MaterialTheme.colorScheme.background.luminance() > 0.5f

private data class StarPoint(val nx: Float, val ny: Float, val alpha: Float)

/**
 * Smooth multi-lobe cosmic nebula gradient backdrop for built-in Home Screen wallpapers.
 *
 * @param light render the daylight variant. Defaults to following the current theme; pass
 *   `false` where content on top is always light-on-dark (e.g. Airlock cosmic entry cards).
 */
@Composable
fun PresetHomeWallpaper(
    preset: HomeWallpaperPreset,
    modifier: Modifier = Modifier,
    light: Boolean = presetWallpaperIsLight(),
) {
    val palette = remember(preset, light) { if (light) preset.lightPalette() else preset.darkPalette() }
    val stars = remember(preset, light) {
        val random = Random(preset.ordinal * 31 + 19)
        List(36) {
            StarPoint(
                random.nextFloat(),
                random.nextFloat(),
                ((0.2f + random.nextFloat() * 0.45f) * palette.starAlpha).coerceAtMost(1f),
            )
        }
    }

    // Glows are drawn far past the edges; clip so they never bleed onto neighbours.
    Canvas(modifier.fillMaxSize().clipToBounds()) {
        val baseEnd = palette.baseEnd
        if (baseEnd == null) {
            drawRect(palette.base)
        } else {
            drawRect(
                Brush.linearGradient(
                    colors = listOf(palette.base, baseEnd),
                    start = Offset.Zero,
                    end = Offset(size.width, size.height),
                ),
            )
        }

        val span = size.maxDimension.coerceAtLeast(1f)
        val c1 = Offset(size.width * 0.28f, size.height * 0.34f)
        val r1 = span * 0.62f
        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(
                    palette.primaryGlow.copy(alpha = palette.glowCore),
                    palette.primaryGlow.copy(alpha = palette.glowMid),
                    // Fade to the glow's own hue: Color.Transparent is transparent *black*, which
                    // greys out the falloff on light skies.
                    palette.primaryGlow.copy(alpha = 0f),
                ),
                center = c1,
                radius = r1,
            ),
            radius = r1,
            center = c1,
        )

        val c2 = Offset(size.width * 0.76f, size.height * 0.70f)
        val r2 = span * 0.60f
        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(
                    palette.secondaryGlow.copy(alpha = palette.secondaryCore),
                    palette.secondaryGlow.copy(alpha = palette.secondaryMid),
                    palette.secondaryGlow.copy(alpha = 0f),
                ),
                center = c2,
                radius = r2,
            ),
            radius = r2,
            center = c2,
        )

        val c3 = Offset(size.width * 0.65f, size.height * 0.22f)
        val r3 = span * 0.44f
        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(
                    palette.accentGlow.copy(alpha = palette.accentCore),
                    palette.accentGlow.copy(alpha = 0f),
                ),
                center = c3,
                radius = r3,
            ),
            radius = r3,
            center = c3,
        )

        stars.forEach { star ->
            drawCircle(
                color = palette.star,
                radius = 0.8.dp.toPx(),
                center = Offset(star.nx * size.width, star.ny * size.height),
                alpha = star.alpha,
            )
        }
    }
}

@Preview(widthDp = 600, heightDp = 420)
@Composable
private fun PresetHomeWallpaperLightPreview() = PresetHomeWallpaperPreviewRow(darkTheme = false)

@Preview(widthDp = 600, heightDp = 420)
@Composable
private fun PresetHomeWallpaperDarkPreview() = PresetHomeWallpaperPreviewRow(darkTheme = true)

@Composable
private fun PresetHomeWallpaperPreviewRow(darkTheme: Boolean) {
    OrbitPadTheme(darkTheme = darkTheme) {
        Row {
            HomeWallpaperPreset.entries.forEach { preset ->
                Box(
                    Modifier
                        .weight(1f)
                        .fillMaxSize(),
                ) {
                    PresetHomeWallpaper(preset)
                    if (darkTheme) Box(Modifier.fillMaxSize().background(PresetDarkVeil))
                    Column(
                        Modifier.padding(12.dp),
                    ) {
                        Text(
                            "OrbitPad",
                            style = MaterialTheme.typography.titleLarge,
                            color = MaterialTheme.colorScheme.onBackground,
                        )
                        Card(Modifier.padding(top = 12.dp)) {
                            Text(
                                preset.label,
                                Modifier.padding(12.dp),
                            )
                        }
                    }
                }
            }
        }
    }
}
