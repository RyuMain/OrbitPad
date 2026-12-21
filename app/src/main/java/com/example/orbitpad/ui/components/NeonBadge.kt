package com.example.orbitpad.ui.components

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import android.graphics.BlurMaskFilter
import androidx.compose.runtime.remember
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.orbitpad.ui.theme.OrbitPadTheme
import com.example.orbitpad.ui.theme.ProGold
import com.example.orbitpad.ui.theme.ProGoldDeep

/**
 * The secret Astronaut title as a glowing gold neon sign: a bright tube outline with a soft
 * halo and glowing letters.
 *
 * @param animate breathe the glow slowly. Pass false when the badge isn't on screen (e.g. the
 * sidebar is closed) so it doesn't keep producing frames.
 */
@Composable
fun NeonAstronautBadge(
    modifier: Modifier = Modifier,
    animate: Boolean = true,
    label: String = "ASTRONAUT",
) {
    val dark = OrbitSurfaces.isDark()
    // Pale ProGold turns olive when spread thin over near-black; a saturated amber reads as light.
    val glow = if (dark) NeonAmber else ProGold
    // Reused every frame by the blurred halo (BlurMaskFilter works on all supported API levels).
    val haloPaint = remember {
        android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply {
            style = android.graphics.Paint.Style.STROKE
        }
    }
    // Neon tubes look white-hot in the middle; on light backgrounds that would vanish, so the
    // letters stay deep gold there and the glow does the work.
    val core = if (dark) Color(0xFFFFF3D6) else ProGoldDeep

    val pulse = if (animate) {
        val transition = rememberInfiniteTransition(label = "neonPulse")
        val value by transition.animateFloat(
            // Starts at full glow, matching the resting badge, so switching on doesn't jump.
            initialValue = 1f,
            targetValue = 0.72f,
            animationSpec = infiniteRepeatable(tween(1800, easing = FastOutSlowInEasing), RepeatMode.Reverse),
            label = "neonGlow",
        )
        value
    } else {
        1f
    }

    Text(
        text = label,
        color = core,
        style = MaterialTheme.typography.labelSmall.copy(
            fontSize = 10.sp,
            fontWeight = FontWeight.SemiBold,
            letterSpacing = 1.4.sp,
            shadow = Shadow(color = glow.copy(alpha = pulse), blurRadius = 18f * pulse),
        ),
        modifier = modifier
            .drawBehind {
                val radius = size.height / 2f
                // Halo: the tube outline drawn thick and blurred, i.e. light bleeding off the glass.
                haloPaint.color = glow.copy(alpha = (if (dark) 0.9f else 0.55f) * pulse).toArgb()
                haloPaint.strokeWidth = 3.dp.toPx()
                haloPaint.maskFilter = BlurMaskFilter(6.dp.toPx() * (0.7f + 0.3f * pulse), BlurMaskFilter.Blur.NORMAL)
                drawIntoCanvas { canvas ->
                    canvas.nativeCanvas.drawRoundRect(0f, 0f, size.width, size.height, radius, radius, haloPaint)
                }
                // Light mode keeps a faint glass fill so the sign reads on pale backgrounds;
                // in the dark the tube sits on black, like a real sign.
                if (!dark) drawRoundRect(glow.copy(alpha = 0.10f + 0.06f * pulse), cornerRadius = CornerRadius(radius))
                drawRoundRect(
                    color = (if (dark) Color(0xFFFFE7AE) else glow).copy(alpha = 0.95f * pulse),
                    cornerRadius = CornerRadius(radius),
                    style = Stroke(width = 1.5.dp.toPx()),
                )
            }
            .padding(horizontal = 9.dp, vertical = 3.dp),
    )
}

/** Saturated amber for the dark-mode glow. */
private val NeonAmber = Color(0xFFFFB547)

@Preview(name = "Neon badge · dark", backgroundColor = 0xFF0F121B, showBackground = true)
@Composable
private fun NeonAstronautBadgeDarkPreview() {
    OrbitPadTheme(darkTheme = true) {
        NeonAstronautBadge(Modifier.padding(16.dp), animate = false)
    }
}

@Preview(name = "Neon badge · light", backgroundColor = 0xFFF0F1F4, showBackground = true)
@Composable
private fun NeonAstronautBadgeLightPreview() {
    OrbitPadTheme(darkTheme = false) {
        NeonAstronautBadge(Modifier.padding(16.dp), animate = false)
    }
}
