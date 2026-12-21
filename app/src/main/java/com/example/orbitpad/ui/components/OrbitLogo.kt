package com.example.orbitpad.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/**
 * The OrbitPad emblem: a hairline planet with a tilted orbital ring and a single satellite.
 * The back half of the ring is drawn faintly so the ring reads as passing behind the planet.
 */
@Composable
fun OrbitLogo(
    modifier: Modifier = Modifier,
    size: Dp = 28.dp,
    planetColor: Color = MaterialTheme.colorScheme.primary,
    ringColor: Color = MaterialTheme.colorScheme.onBackground,
) {
    Canvas(modifier.size(size)) {
        val w = this.size.minDimension
        val c = center
        val stroke = w * 0.05f
        val ringSize = Size(w * 0.94f, w * 0.34f)
        val ringTopLeft = Offset(c.x - ringSize.width / 2, c.y - ringSize.height / 2)

        rotate(-22f, c) {
            // Back half of the ring (behind the planet).
            drawArc(
                color = ringColor.copy(alpha = 0.35f),
                startAngle = 180f, sweepAngle = 180f, useCenter = false,
                topLeft = ringTopLeft, size = ringSize,
                style = Stroke(stroke * 0.7f, cap = StrokeCap.Round),
            )
        }
        drawCircle(color = planetColor, radius = w * 0.21f, center = c, style = Stroke(stroke))
        rotate(-22f, c) {
            // Front half of the ring (in front of the planet).
            drawArc(
                color = ringColor.copy(alpha = 0.9f),
                startAngle = 0f, sweepAngle = 180f, useCenter = false,
                topLeft = ringTopLeft, size = ringSize,
                style = Stroke(stroke * 0.7f, cap = StrokeCap.Round),
            )
        }
        drawCircle(color = planetColor, radius = stroke * 1.1f, center = Offset(c.x + w * 0.36f, c.y - w * 0.32f))
    }
}
