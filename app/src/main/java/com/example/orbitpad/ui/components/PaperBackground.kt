package com.example.orbitpad.ui.components

import android.os.Build
import android.view.RoundedCorner
import android.view.View
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInWindow
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.orbitpad.domain.content.DrawingPaperStyle
import com.example.orbitpad.ui.theme.OrbitTheme

/**
 * Live layout metrics (in pixels relative to [PaperBackground]) used to lock college-ruled
 * horizontal lines directly to the typed text baseline.
 */
@Immutable
data class RuledPaperGuide(
    val baselineY: Float = Float.NaN,
    val lineSpacing: Float = Float.NaN,
    val titleBottomY: Float = Float.NaN,
    val topBarBottomY: Float = Float.NaN,
    val extendAboveTitle: Boolean = false,
)

/**
 * Radii (px) of the physical display corners that this backdrop actually reaches. A corner is 0
 * when the device reports square corners, is below Android 12, or the backdrop doesn't touch that
 * screen corner (e.g. the small preview tile in the sidebar).
 */
@Immutable
data class ScreenCornerRadii(
    val topLeft: Float = 0f,
    val topRight: Float = 0f,
    val bottomRight: Float = 0f,
    val bottomLeft: Float = 0f,
) {
    companion object {
        val None = ScreenCornerRadii()

        /** Reads the display's rounded corners for the corners [coords] sits flush against. */
        fun measure(view: View, coords: LayoutCoordinates): ScreenCornerRadii {
            if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) return None
            val insets = view.rootWindowInsets ?: return None
            val root = view.rootView
            val pos = coords.positionInWindow()
            val slop = 1.5f
            val atLeft = pos.x <= slop
            val atTop = pos.y <= slop
            val atRight = pos.x + coords.size.width >= root.width - slop
            val atBottom = pos.y + coords.size.height >= root.height - slop
            fun r(position: Int, touches: Boolean): Float =
                if (touches) insets.getRoundedCorner(position)?.radius?.toFloat() ?: 0f else 0f
            return ScreenCornerRadii(
                topLeft = r(RoundedCorner.POSITION_TOP_LEFT, atLeft && atTop),
                topRight = r(RoundedCorner.POSITION_TOP_RIGHT, atRight && atTop),
                bottomRight = r(RoundedCorner.POSITION_BOTTOM_RIGHT, atRight && atBottom),
                bottomLeft = r(RoundedCorner.POSITION_BOTTOM_LEFT, atLeft && atBottom),
            )
        }
    }
}

/**
 * Rounded rect for a paper sheet at [left],[top] of [size] inside a canvas of [canvas] size. Each
 * corner follows the screen's own curve (concentric: screen radius minus the gap to the screen
 * edge), so the sheet's border stays visible instead of being cut off by rounded display corners.
 */
private fun paperSheetRect(
    left: Float,
    top: Float,
    size: Size,
    canvas: Size,
    minCorner: Float,
    screen: ScreenCornerRadii,
): RoundRect {
    val right = left + size.width
    val bottom = top + size.height
    val gapRight = canvas.width - right
    val gapBottom = canvas.height - bottom
    fun corner(screenRadius: Float, gapX: Float, gapY: Float): CornerRadius {
        val r = if (screenRadius > 0f) maxOf(minCorner, screenRadius - maxOf(gapX, gapY)) else minCorner
        return CornerRadius(r)
    }
    return RoundRect(
        left = left,
        top = top,
        right = right,
        bottom = bottom,
        topLeftCornerRadius = corner(screen.topLeft, left, top),
        topRightCornerRadius = corner(screen.topRight, gapRight, top),
        bottomRightCornerRadius = corner(screen.bottomRight, gapRight, gapBottom),
        bottomLeftCornerRadius = corner(screen.bottomLeft, left, gapBottom),
    )
}

private fun DrawScope.drawSheet(rect: RoundRect, color: Color, stroke: Stroke? = null) {
    val path = Path().apply { addRoundRect(rect) }
    if (stroke == null) drawPath(path, color) else drawPath(path, color, style = stroke)
}

/**
 * Full-screen physical-paper backdrop with stepped stacked-page edges framing the perimeter
 * of the screen, keeping the entire central surface a distraction-free solid color.
 *
 * When [ruled] is true, adds college-ruled horizontal lines and a left margin rule clipped to
 * the sheet interior. [ruledGuideProvider] supplies live text baseline & scroll coordinates
 * so lines align underneath typed text as it scrolls.
 */
@Composable
fun PaperBackground(
    ruled: Boolean,
    modifier: Modifier = Modifier,
    paperStyle: DrawingPaperStyle = DrawingPaperStyle.THEME,
    ruledGuideProvider: (() -> RuledPaperGuide)? = null,
    /** Previews only: pretend the display has these corners instead of measuring the real one. */
    screenCornersOverride: ScreenCornerRadii? = null,
) {
    val colors = OrbitTheme.colors
    val paperSheet = when (paperStyle) {
        DrawingPaperStyle.THEME -> colors.paperSheet
        DrawingPaperStyle.WHITE -> Color(0xFFFFFFFF)
        DrawingPaperStyle.BLACK -> Color.Black
    }
    val paperDesk = when (paperStyle) {
        DrawingPaperStyle.THEME -> colors.paperDesk
        DrawingPaperStyle.WHITE -> Color(0xFFE7EBF0)
        DrawingPaperStyle.BLACK -> Color.Black
    }
    val paperEdge = when (paperStyle) {
        DrawingPaperStyle.THEME -> colors.paperEdge
        DrawingPaperStyle.WHITE -> Color(0xFFC9D0DA)
        DrawingPaperStyle.BLACK -> Color(0xFF222222)
    }
    val paperEdgeSecondary = when (paperStyle) {
        DrawingPaperStyle.THEME -> colors.paperEdgeSecondary
        DrawingPaperStyle.WHITE -> Color(0xFFD9DFE7)
        DrawingPaperStyle.BLACK -> Color(0xFF141414)
    }

    // Rounded display corners this backdrop reaches, so the sheet can curve with the screen.
    val view = LocalView.current
    var screenCorners by remember { mutableStateOf(ScreenCornerRadii.None) }

    Canvas(
        modifier
            .fillMaxSize()
            .onGloballyPositioned { coords ->
                val measured = ScreenCornerRadii.measure(view, coords)
                if (measured != screenCorners) screenCorners = measured
            },
    ) {
        // Desk gutter around the perimeter of the screen so the edges visibly read as paper.
        val leftPad = 5.dp.toPx()
        val topPad = 5.dp.toPx()
        val rightPad = 9.dp.toPx()
        val bottomPad = 10.dp.toPx()
        val minCorner = 4.dp.toPx()
        val strokeWidth = 1.dp.toPx()

        val sheetWidth = (size.width - leftPad - rightPad).coerceAtLeast(0f)
        val sheetHeight = (size.height - topPad - bottomPad).coerceAtLeast(0f)
        val sheetSize = Size(sheetWidth, sheetHeight)
        val corners = screenCornersOverride ?: screenCorners

        // Outer desk backing.
        drawRect(paperDesk)

        // Two stacked under-sheets peeking along the right and bottom edges.
        val stackOffsets = listOf(4.dp.toPx(), 2.dp.toPx())
        stackOffsets.forEachIndexed { idx, offset ->
            val edgeColor = if (idx == 0) paperEdgeSecondary else paperEdge.copy(alpha = 0.72f)
            val under = paperSheetRect(leftPad + offset, topPad + offset, sheetSize, size, minCorner, corners)
            drawSheet(under, paperSheet.copy(alpha = if (idx == 0) 0.72f else 0.86f))
            drawSheet(under, edgeColor, Stroke(width = strokeWidth))
        }

        // Top paper sheet — pure solid fill with a crisp perimeter border.
        val sheet = paperSheetRect(leftPad, topPad, sheetSize, size, minCorner, corners)
        drawSheet(sheet, paperSheet)

        if (ruled) {
            val sheetLeft = leftPad
            val sheetTop = topPad
            val sheetRight = leftPad + sheetWidth
            val sheetBottom = topPad + sheetHeight

            // Clip to the sheet's own (possibly screen-curved) outline so rules never poke past it.
            clipPath(Path().apply { addRoundRect(sheet) }) {
                val marginX = sheetLeft + 44.dp.toPx()
                val guide = ruledGuideProvider?.invoke()
                val lineSpacing = guide?.lineSpacing?.takeIf { !it.isNaN() && it > 0f } ?: 24.sp.toPx()
                val baselineY = guide?.baselineY?.takeIf { !it.isNaN() }
                    ?: (sheetTop + 148.dp.toPx() + 18.5.sp.toPx())
                // Place each rule 1.5dp below the text baseline so letters sit cleanly on the line
                // while descenders dip slightly below it, matching real college-ruled paper.
                var y = baselineY + 1.5.dp.toPx()
                val ruleStroke = 1.dp.toPx()

                // Vertical left margin rule runs the full height of the sheet.
                drawLine(
                    color = colors.paperMarginLine,
                    start = Offset(marginX, sheetTop),
                    end = Offset(marginX, sheetBottom),
                    strokeWidth = 1.25.dp.toPx(),
                )

                val topBarFloor = guide?.topBarBottomY?.takeIf { !it.isNaN() } ?: (sheetTop + 76.dp.toPx())
                val headerFloor = if (guide?.extendAboveTitle == true) {
                    maxOf(topBarFloor, sheetTop + 140.dp.toPx())
                } else {
                    val titleFloor = guide?.titleBottomY?.takeIf { !it.isNaN() } ?: (sheetTop + 140.dp.toPx())
                    maxOf(topBarFloor, titleFloor)
                }

                while (y - lineSpacing >= headerFloor - 0.5f) y -= lineSpacing
                while (y < headerFloor - 0.5f) y += lineSpacing
                while (y <= sheetBottom) {
                    drawLine(
                        color = colors.paperRuleLine,
                        start = Offset(sheetLeft, y),
                        end = Offset(sheetRight, y),
                        strokeWidth = ruleStroke,
                    )
                    y += lineSpacing
                }
            }
        }

        drawSheet(sheet, paperEdge, Stroke(width = strokeWidth))
    }
}

@androidx.compose.ui.tooling.preview.Preview(widthDp = 420, heightDp = 460)
@Composable
private fun PaperBackgroundRoundedScreenPreview() {
    com.example.orbitpad.ui.theme.OrbitPadTheme(darkTheme = true) {
        androidx.compose.foundation.layout.Row(
            Modifier.padding(10.dp),
            horizontalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(10.dp),
        ) {
            // Simulated rounded phone screens (~48dp display corners), clipped like real glass.
            listOf(true, false).forEach { ruled ->
                androidx.compose.foundation.layout.Box(
                    Modifier
                        .weight(1f)
                        .fillMaxSize()
                        .clip(androidx.compose.foundation.shape.RoundedCornerShape(48.dp)),
                ) {
                    val r = with(androidx.compose.ui.platform.LocalDensity.current) { 48.dp.toPx() }
                    PaperBackground(
                        ruled = ruled,
                        screenCornersOverride = ScreenCornerRadii(r, r, r, r),
                    )
                }
            }
        }
    }
}
