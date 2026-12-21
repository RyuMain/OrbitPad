package com.example.orbitpad.ui.components

import android.provider.Settings
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameMillis
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.example.orbitpad.domain.model.HomeWallpaperPreset
import com.example.orbitpad.ui.theme.OrbitTheme
import com.example.orbitpad.ui.theme.StarWhite
import kotlin.math.PI
import kotlin.math.sin
import kotlin.random.Random

@Immutable
private data class Twinkle(val x: Float, val y: Float, val radiusDp: Float, val alpha: Float, val speed: Int, val phase: Float)

/** Brighter "flare" stars: fixed spots so the sky has a consistent shape. */
private val FlarePoints = listOf(
    Offset(0.14f, 0.30f),
    Offset(0.80f, 0.12f),
    Offset(0.66f, 0.47f),
    Offset(0.28f, 0.76f),
    Offset(0.88f, 0.84f),
)

/** Seconds per sky cycle; every rhythm is a whole number of cycles so the loop has no seam. */
private const val CYCLE_S = 14f

/** Lower-right haze on the default themes: a soft rose-red, deeper in light mode so it still shows. */
private val NebulaRedDark = Color(0xFFE5677A)
private val NebulaRedLight = Color(0xFFD14B5E)

private const val TWO_PI = (2.0 * PI).toFloat()

/**
 * Home-screen-only sky effects laid over the backdrop: a softly breathing glow, twinkling stars,
 * a few flare stars with a halo and four-point sparkle, and an occasional shooting star.
 *
 * Cheap on purpose: one Canvas, time advanced at ~30 fps via the frame clock (so it stops when
 * the app is in the background), and time is only read while drawing, so nothing recomposes.
 * Holds still when the system's animations are turned off. Skipped over custom photo wallpapers.
 */
@Composable
fun HomeSkyFlare(wallpaperPath: String?, modifier: Modifier = Modifier) {
    val preset = HomeWallpaperPreset.fromStorage(wallpaperPath) != null
    if (wallpaperPath != null && !preset) return // a user's own photo stays untouched

    val dark = OrbitSurfaces.isDark()
    val astronaut = OrbitTheme.isAstronaut
    val scheme = MaterialTheme.colorScheme
    val starColor = when {
        preset -> Color.White
        dark && astronaut -> Color(0xFFFFE4A3)
        dark -> StarWhite
        else -> scheme.primary
    }
    val hazeA = if (preset) Color.White else scheme.primary
    val hazeB = when {
        preset -> Color.White
        astronaut -> scheme.secondary
        // A faint red nebula (the theme's tertiary mint/teal read as a green cast here).
        dark -> NebulaRedDark
        else -> NebulaRedLight
    }
    val hazeAlphaA = if (preset) (if (dark) 0.06f else 0.12f) else (if (dark) 0.16f else 0.10f)
    // The red haze on the default themes is kept to the faintest hint.
    val hazeAlphaB = if (preset) (if (dark) 0.05f else 0.08f) else (if (dark) 0.05f else 0.035f)
    // Coloured sparkles on a pale Daylight sky read stronger than white ones on black; ease off.
    val strength = if (!dark && !preset) 0.75f else 1f

    val twinkles = remember {
        val random = Random(42)
        List(26) {
            Twinkle(
                x = random.nextFloat(),
                y = random.nextFloat(),
                radiusDp = 0.8f + random.nextFloat() * 1.0f,
                alpha = 0.35f + random.nextFloat() * 0.55f,
                speed = 1 + random.nextInt(3),
                phase = random.nextFloat() * TWO_PI,
            )
        }
    }

    val context = LocalContext.current
    val animate = remember {
        Settings.Global.getFloat(context.contentResolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f) > 0f
    }
    var seconds by remember { mutableFloatStateOf(3f) }
    if (animate) {
        LaunchedEffect(Unit) {
            var start = -1L
            var last = 0L
            while (true) {
                withFrameMillis { ms ->
                    if (start < 0) start = ms
                    if (ms - last >= 33) {
                        last = ms
                        seconds = 3f + (ms - start) / 1000f
                    }
                }
            }
        }
    }

    Canvas(modifier.fillMaxSize().clipToBounds()) {
        val t = seconds
        val cycle = (t / CYCLE_S)
        val phase = cycle - cycle.toInt() // 0..1 within the current cycle
        val span = size.maxDimension

        // 1. Breathing glow: two soft pools of light.
        val breathe = 0.85f + 0.15f * sin(TWO_PI * phase)
        drawGlow(hazeA, hazeAlphaA * breathe, Offset(size.width * 0.22f, size.height * 0.18f), span * 0.55f)
        drawGlow(hazeB, hazeAlphaB * (1.85f - breathe), Offset(size.width * 0.85f, size.height * 0.62f), span * 0.50f)

        // 2. Twinkling stars, each on its own whole-cycle rhythm.
        twinkles.forEach { s ->
            val wave = (sin(TWO_PI * s.speed * phase + s.phase) + 1f) / 2f
            drawCircle(
                color = starColor,
                radius = s.radiusDp.dp.toPx(),
                center = Offset(s.x * size.width, s.y * size.height),
                alpha = (s.alpha * (0.3f + 0.7f * wave) * strength).coerceIn(0f, 1f),
            )
        }

        // 3. Flare stars: halo + four-point sparkle, slowly pulsing out of step with each other.
        FlarePoints.forEachIndexed { i, p ->
            val pulse = (sin(TWO_PI * phase * 2f + i * 1.3f) + 1f) / 2f
            drawFlare(
                color = starColor,
                center = Offset(p.x * size.width, p.y * size.height),
                intensity = (0.45f + 0.55f * pulse) * strength,
                reach = (7f + 5f * pulse).dp.toPx(),
            )
        }

        // 4. Shooting star: the first ~1.1 s of each cycle, on a path that changes every cycle.
        val streakSeconds = phase * CYCLE_S
        if (streakSeconds < 1.1f) {
            val path = Random(cycle.toInt())
            val startX = size.width * (0.15f + path.nextFloat() * 0.55f)
            val startY = size.height * (0.05f + path.nextFloat() * 0.30f)
            val progress = streakSeconds / 1.1f
            val travel = span * 0.32f
            val head = Offset(startX + travel * progress, startY + travel * 0.45f * progress)
            val tail = Offset(head.x - travel * 0.28f, head.y - travel * 0.28f * 0.45f)
            val fade = sin(PI.toFloat() * progress) // in, then out
            drawLine(
                brush = Brush.linearGradient(
                    colors = listOf(starColor.copy(alpha = 0f), starColor.copy(alpha = 0.75f * fade * strength)),
                    start = tail,
                    end = head,
                ),
                start = tail,
                end = head,
                strokeWidth = 1.6.dp.toPx(),
                cap = StrokeCap.Round,
            )
            drawCircle(starColor, radius = 1.6.dp.toPx(), center = head, alpha = 0.9f * fade * strength)
        }
    }
}

private fun DrawScope.drawGlow(color: Color, alpha: Float, center: Offset, radius: Float) {
    drawCircle(
        brush = Brush.radialGradient(
            colors = listOf(color.copy(alpha = alpha), color.copy(alpha = 0f)),
            center = center,
            radius = radius,
        ),
        radius = radius,
        center = center,
    )
}

private fun DrawScope.drawFlare(color: Color, center: Offset, intensity: Float, reach: Float) {
    val halo = reach * 1.4f
    drawCircle(
        brush = Brush.radialGradient(
            colors = listOf(color.copy(alpha = 0.32f * intensity), color.copy(alpha = 0f)),
            center = center,
            radius = halo,
        ),
        radius = halo,
        center = center,
    )
    // Four arms that taper from bright at the core to nothing at the tip, like starlight.
    val thin = 1.2.dp.toPx()
    val bright = color.copy(alpha = (0.85f * intensity).coerceIn(0f, 1f))
    val clear = color.copy(alpha = 0f)
    listOf(Offset(reach, 0f), Offset(-reach, 0f), Offset(0f, reach), Offset(0f, -reach)).forEach { d ->
        val tip = center + d
        drawLine(
            brush = Brush.linearGradient(listOf(bright, clear), start = center, end = tip),
            start = center,
            end = tip,
            strokeWidth = thin,
            cap = StrokeCap.Round,
        )
    }
    drawCircle(color, radius = 1.8.dp.toPx(), center = center, alpha = (0.95f * intensity).coerceIn(0f, 1f))
}
