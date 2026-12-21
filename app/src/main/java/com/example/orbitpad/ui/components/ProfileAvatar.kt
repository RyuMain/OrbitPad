package com.example.orbitpad.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import com.example.orbitpad.ui.theme.OrbitTheme
import java.io.File
import kotlin.math.cos
import kotlin.math.sin

/** Circular profile avatar: the user's photo if set, otherwise the Solar System mark. */
@Composable
fun ProfileAvatar(
    avatarPath: String?,
    modifier: Modifier = Modifier,
    size: Dp = 48.dp,
) {
    Box(
        modifier
            .size(size)
            .clip(CircleShape)
            .background(MaterialTheme.colorScheme.surfaceContainerHigh)
            .border(1.dp, MaterialTheme.colorScheme.outline, CircleShape),
    ) {
        if (avatarPath != null) {
            AsyncImage(
                model = File(avatarPath),
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize(),
            )
        } else {
            SolarSystemAvatar(Modifier.fillMaxSize())
        }
    }
}

/** Minimalist geometric solar system: a sun and two planets on hairline orbits. */
@Composable
fun SolarSystemAvatar(modifier: Modifier = Modifier) {
    val sun = OrbitTheme.colors.proAccent
    val line = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.45f)
    val inner = MaterialTheme.colorScheme.tertiary
    val outer = MaterialTheme.colorScheme.primary

    Canvas(modifier) {
        val w = size.minDimension
        val c = center
        val stroke = Stroke(width = w * 0.022f)
        val innerR = w * 0.22f
        val outerR = w * 0.36f

        drawCircle(line, radius = innerR, center = c, style = stroke)
        drawCircle(line, radius = outerR, center = c, style = stroke)
        drawCircle(sun, radius = w * 0.09f, center = c)

        fun onOrbit(radius: Float, degrees: Double) = Offset(
            c.x + radius * cos(Math.toRadians(degrees)).toFloat(),
            c.y + radius * sin(Math.toRadians(degrees)).toFloat(),
        )
        drawCircle(inner, radius = w * 0.045f, center = onOrbit(innerR, -40.0))
        drawCircle(outer, radius = w * 0.06f, center = onOrbit(outerR, 140.0))
    }
}
