package com.example.orbitpad.ui.components

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.FiniteAnimationSpec
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.time.Duration.Companion.milliseconds

/**
 * Shared motion tokens so the whole app moves at one tempo: quick, decisive, no wobble.
 * Durations follow Material 3's "short/medium" bands.
 */
object OrbitMotion {
    /** Material "emphasized decelerate": fast start, long soft landing. For things entering. */
    val EnterEasing = CubicBezierEasing(0.05f, 0.7f, 0.1f, 1f)

    /** Material "emphasized accelerate": for things leaving. */
    val ExitEasing = CubicBezierEasing(0.3f, 0f, 0.8f, 0.15f)

    /** Material "standard" easing for in-place changes. */
    val StandardEasing = CubicBezierEasing(0.2f, 0f, 0f, 1f)

    const val ShortMillis = 150
    const val MediumMillis = 260

    fun <T> enter(durationMillis: Int = MediumMillis, delayMillis: Int = 0): FiniteAnimationSpec<T> =
        tween(durationMillis, delayMillis, EnterEasing)

    fun <T> exit(durationMillis: Int = ShortMillis): FiniteAnimationSpec<T> =
        tween(durationMillis, easing = ExitEasing)

    fun <T> standard(durationMillis: Int = 200): FiniteAnimationSpec<T> =
        tween(durationMillis, easing = StandardEasing)

    /** Critically damped spring: responsive and interruptible, never overshoots. */
    fun <T> settle(stiffness: Float = Spring.StiffnessMediumLow): FiniteAnimationSpec<T> =
        spring(dampingRatio = Spring.DampingRatioNoBouncy, stiffness = stiffness)

    /** A hint of overshoot for small, playful taps (FAB, toggles). */
    fun <T> pop(): FiniteAnimationSpec<T> =
        spring(dampingRatio = 0.72f, stiffness = Spring.StiffnessMedium)
}

/**
 * Staggered "settle in" for menu rows and tiles when a menu opens: a short fade and a small
 * rise, a few milliseconds apart per [index]. Uses [graphicsLayer] only, so no relayouts.
 * Closing leaves items fully visible so nothing flickers while the menu slides away.
 */
fun Modifier.staggeredEntrance(
    visible: Boolean,
    index: Int = 0,
): Modifier = composed {
    // Starting hidden when already visible avoids a one-frame flash before the effect runs.
    val progress = remember { Animatable(if (visible) 0f else 1f) }
    val rise = with(LocalDensity.current) { 10.dp.toPx() }

    LaunchedEffect(visible) {
        if (visible) {
            progress.snapTo(0f)
            delay((index * 22).coerceAtMost(180).milliseconds)
            launch { progress.animateTo(1f, OrbitMotion.enter(durationMillis = 240)) }
        }
    }

    graphicsLayer {
        val p = progress.value
        alpha = p
        translationY = (1f - p) * rise
    }
}
