package com.example.orbitpad.ui.editor.airlock

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.statusBars
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathFillType
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.unit.dp
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.ui.tooling.preview.Preview
import com.example.orbitpad.ui.components.OrbitalBackground
import com.example.orbitpad.ui.theme.OrbitPadTheme

/** How far the window's glass sits in from each screen edge (the hull drawn around it). */
object AirlockFrame {
    val Side = 10.dp
    val TopExtra = 4.dp
    val BottomExtra = 8.dp
    val CornerRadius = 30.dp

    /** Padding that keeps the editor inside the glass. Status/nav bar insets are handled by the Scaffold. */
    val ContentPadding = PaddingValues(start = Side, end = Side, top = TopExtra + 2.dp, bottom = BottomExtra)
}

/**
 * The curved glass pane (soft inner shadow + diagonal glare streaks) rendered behind the Airlock
 * editor content so text sits inside the spaceship rather than behind the viewport glass.
 */
@Composable
fun AirlockWindowGlass(modifier: Modifier = Modifier) {
    val scheme = MaterialTheme.colorScheme
    val dark = scheme.background.luminance() < 0.5f
    val statusTop = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
    val navBottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()

    val shade = if (dark) Color.Black else Color(0xFF1B2333)
    val shadeAlpha = if (dark) 0.05f else 0.014f
    val glare = Color.White.copy(alpha = if (dark) 0.045f else 0.14f)

    Canvas(modifier.fillMaxSize()) {
        val side = AirlockFrame.Side.toPx()
        val top = statusTop.toPx() + AirlockFrame.TopExtra.toPx()
        val bottom = navBottom.toPx() + AirlockFrame.BottomExtra.toPx()
        val radius = AirlockFrame.CornerRadius.toPx()
        val window = RoundRect(
            rect = Rect(side, top, size.width - side, size.height - bottom),
            cornerRadius = CornerRadius(radius),
        )
        val windowPath = Path().apply { addRoundRect(window) }

        clipPath(windowPath) {
            for (i in 1..12) {
                drawRoundRect(
                    color = shade.copy(alpha = shadeAlpha),
                    topLeft = Offset(window.left, window.top),
                    size = Size(window.width, window.height),
                    cornerRadius = CornerRadius(radius),
                    style = Stroke(width = (i * 2.5f).dp.toPx()),
                )
            }
            drawGlare(window, glare)
        }
    }
}

/**
 * The outer airlock hull frame and bolted metal rim drawn around the viewport edges. Draw-only;
 * never takes touches.
 */
@Composable
fun AirlockWindowFrame(modifier: Modifier = Modifier) {
    val scheme = MaterialTheme.colorScheme
    val dark = scheme.background.luminance() < 0.5f
    val statusTop = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
    val navBottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()

    val hullTop = if (dark) Color(0xFF222A3D) else Color(0xFFE3E7EF)
    val hullBottom = if (dark) Color(0xFF111623) else Color(0xFFCCD2DE)
    val rimLight = if (dark) scheme.primary.copy(alpha = 0.8f) else Color(0xFF8C97AE)
    val rimDark = if (dark) Color(0xFF171E2E) else Color(0xFFAAB2C3)
    val bolt = if (dark) Color(0xFF47526A) else Color(0xFFF6F8FB)
    val boltShadow = if (dark) Color(0xFF0A0D14) else Color(0xFF98A2B5)

    Canvas(modifier.fillMaxSize()) {
        val side = AirlockFrame.Side.toPx()
        val top = statusTop.toPx() + AirlockFrame.TopExtra.toPx()
        val bottom = navBottom.toPx() + AirlockFrame.BottomExtra.toPx()
        val radius = AirlockFrame.CornerRadius.toPx()
        val window = RoundRect(
            rect = Rect(side, top, size.width - side, size.height - bottom),
            cornerRadius = CornerRadius(radius),
        )

        // Hull: everything outside the window.
        val hull = Path().apply {
            fillType = PathFillType.EvenOdd
            addRect(Rect(Offset.Zero, size))
            addRoundRect(window)
        }
        drawPath(hull, Brush.verticalGradient(listOf(hullTop, hullBottom)))

        // Gasket and metal rim.
        drawRoundRect(
            color = rimDark,
            topLeft = Offset(window.left - 2.dp.toPx(), window.top - 2.dp.toPx()),
            size = Size(window.width + 4.dp.toPx(), window.height + 4.dp.toPx()),
            cornerRadius = CornerRadius(radius + 2.dp.toPx()),
            style = Stroke(width = 1.5.dp.toPx()),
        )
        drawRoundRect(
            brush = Brush.linearGradient(
                listOf(rimLight, rimLight.copy(alpha = 0.3f), rimLight.copy(alpha = 0.65f)),
                start = Offset(window.left, window.top),
                end = Offset(window.right, window.bottom),
            ),
            topLeft = Offset(window.left, window.top),
            size = Size(window.width, window.height),
            cornerRadius = CornerRadius(radius),
            style = Stroke(width = 2.dp.toPx()),
        )

        // Bolts down both sides of the hull.
        val boltRadius = 2.2.dp.toPx()
        val step = 64.dp.toPx()
        var y = window.top + radius + step / 2
        while (y < window.bottom - radius) {
            drawBolt(Offset(side / 2, y), boltRadius, bolt, boltShadow)
            drawBolt(Offset(size.width - side / 2, y), boltRadius, bolt, boltShadow)
            y += step
        }
        // And along the bottom band, if it's tall enough to hold them.
        if (bottom >= 14.dp.toPx()) {
            val by = size.height - bottom / 2
            var x = window.left + radius + step / 2
            while (x < window.right - radius) {
                drawBolt(Offset(x, by), boltRadius, bolt, boltShadow)
                x += step * 1.5f
            }
        }
    }
}

private fun DrawScope.drawGlare(window: RoundRect, color: Color) {
    val w = window.width
    val streak = Path().apply {
        moveTo(window.left + w * 0.08f, window.top)
        lineTo(window.left + w * 0.30f, window.top)
        lineTo(window.left, window.top + w * 0.55f)
        lineTo(window.left, window.top + w * 0.25f)
        close()
    }
    drawPath(
        streak,
        Brush.linearGradient(
            listOf(Color.Transparent, color, Color.Transparent),
            start = Offset(window.left, window.top + w * 0.4f),
            end = Offset(window.left + w * 0.3f, window.top),
        ),
    )
    val thin = Path().apply {
        moveTo(window.left + w * 0.36f, window.top)
        lineTo(window.left + w * 0.40f, window.top)
        lineTo(window.left, window.top + w * 0.72f)
        lineTo(window.left, window.top + w * 0.64f)
        close()
    }
    drawPath(
        thin,
        Brush.linearGradient(
            listOf(Color.Transparent, color.copy(alpha = color.alpha * 0.55f), Color.Transparent),
            start = Offset(window.left, window.top + w * 0.64f),
            end = Offset(window.left + w * 0.40f, window.top),
        ),
    )
}

@Composable
private fun FramePreviewContent(dark: Boolean) {
    OrbitPadTheme(darkTheme = dark) {
        Box(
            Modifier
                .fillMaxSize()
                .background(MaterialTheme.colorScheme.background),
        ) {
            OrbitalBackground()
            AirlockWindowGlass()
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(AirlockFrame.ContentPadding)
                    .padding(horizontal = 24.dp, vertical = 48.dp),
            ) {
                Text(
                    "Launch Codes",
                    style = MaterialTheme.typography.headlineSmall,
                    color = MaterialTheme.colorScheme.onBackground,
                )
                Spacer(Modifier.height(12.dp))
                Text(
                    "Text sits cleanly inside the airlock, with the window glint behind it.",
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.onBackground,
                )
                Spacer(Modifier.height(16.dp))
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                ) {
                    Text(
                        "Orbital Dock Alpha · ••••••••",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                    )
                }
            }
            AirlockWindowFrame()
        }
    }
}

@Preview(name = "Airlock window · dark", widthDp = 360, heightDp = 760, showSystemUi = true)
@Composable
private fun AirlockWindowFrameDarkPreview() = FramePreviewContent(dark = true)

@Preview(name = "Airlock window · light", widthDp = 360, heightDp = 760, showSystemUi = true)
@Composable
private fun AirlockWindowFrameLightPreview() = FramePreviewContent(dark = false)

private fun DrawScope.drawBolt(center: Offset, radius: Float, color: Color, shadow: Color) {
    drawCircle(shadow, radius = radius, center = center + Offset(0.6f, 0.8f))
    drawCircle(color, radius = radius, center = center)
}
