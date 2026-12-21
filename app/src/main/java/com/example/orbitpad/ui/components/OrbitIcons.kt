package com.example.orbitpad.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.size
import androidx.compose.material3.LocalContentColor
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.PathOperation
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Fill
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/** OrbitPad's thin-line geometric glyph set, drawn on Canvas (no icon font dependency). */
enum class OrbitGlyph {
    Menu, Home, Search, Plus, Minus, Close, Check, Chevron, Satellite, Shield, Lock, Help, Trash, Edit,
    Back, Forward, Undo, Redo, Tools, Image, Link, HRule,
    AlignLeft, AlignCenter, AlignRight, AlignMiddle,
    // Template marks
    Doc, ListCheck, Brush, Clock, PagePen, Code, Paper, RuledPaper, FlashCards,
    // Text lists
    ListBullet, ListNumber,
    // Code editor tools
    Format, Wrap,
    // Security & sharing
    Fingerprint, Backspace, Eye, EyeOff, Copy, Calendar, Share, Backup,
    // Airlock entry badges
    Key, Globe, Mail, Card, Wifi, Star, Heart, User, Cloud, Terminal, Phone,
    // Theme
    Moon, Sun,
}

@Composable
fun OrbitIcon(
    glyph: OrbitGlyph,
    contentDescription: String?,
    modifier: Modifier = Modifier,
    tint: Color = LocalContentColor.current,
    size: Dp = 22.dp,
    filled: Boolean = false,
) {
    val semantics = if (contentDescription != null) {
        Modifier.semantics {
            this.contentDescription = contentDescription
            role = Role.Image
        }
    } else Modifier

    Canvas(modifier.then(semantics).size(size)) {
        val s = this.size.minDimension
        val stroke = Stroke(width = s * 0.075f, cap = StrokeCap.Round, join = StrokeJoin.Round)
        fun p(x: Float, y: Float) = Offset(x * s, y * s)
        fun line(x1: Float, y1: Float, x2: Float, y2: Float) =
            drawLine(tint, p(x1, y1), p(x2, y2), stroke.width, StrokeCap.Round)

        when (glyph) {
            OrbitGlyph.Menu -> {
                line(0.18f, 0.32f, 0.82f, 0.32f)
                line(0.18f, 0.5f, 0.62f, 0.5f)
                line(0.18f, 0.68f, 0.82f, 0.68f)
            }
            OrbitGlyph.Home -> {
                path(stroke, tint) {
                    moveTo(0.15f * s, 0.48f * s)
                    lineTo(0.5f * s, 0.18f * s)
                    lineTo(0.85f * s, 0.48f * s)
                }
                path(stroke, tint) {
                    moveTo(0.25f * s, 0.42f * s)
                    lineTo(0.25f * s, 0.82f * s)
                    lineTo(0.75f * s, 0.82f * s)
                    lineTo(0.75f * s, 0.42f * s)
                }
                path(stroke, tint) {
                    moveTo(0.42f * s, 0.82f * s)
                    lineTo(0.42f * s, 0.58f * s)
                    lineTo(0.58f * s, 0.58f * s)
                    lineTo(0.58f * s, 0.82f * s)
                }
            }
            OrbitGlyph.Search -> {
                drawCircle(tint, radius = s * 0.24f, center = p(0.44f, 0.44f), style = stroke)
                line(0.62f, 0.62f, 0.82f, 0.82f)
            }
            OrbitGlyph.Plus -> {
                line(0.5f, 0.2f, 0.5f, 0.8f)
                line(0.2f, 0.5f, 0.8f, 0.5f)
            }
            OrbitGlyph.Minus -> {
                line(0.2f, 0.5f, 0.8f, 0.5f)
            }
            OrbitGlyph.Close -> {
                line(0.26f, 0.26f, 0.74f, 0.74f)
                line(0.74f, 0.26f, 0.26f, 0.74f)
            }
            OrbitGlyph.Check -> path(stroke, tint) {
                moveTo(0.22f * s, 0.52f * s); lineTo(0.42f * s, 0.72f * s); lineTo(0.78f * s, 0.3f * s)
            }
            OrbitGlyph.Chevron -> path(stroke, tint) {
                moveTo(0.3f * s, 0.4f * s); lineTo(0.5f * s, 0.6f * s); lineTo(0.7f * s, 0.4f * s)
            }
            OrbitGlyph.Satellite -> rotate(-45f) {
                // Body + two solar panels + a short antenna: the "pinned" constellation marker.
                val body = Size(0.2f * s, 0.2f * s)
                val bodyTopLeft = p(0.4f, 0.4f)
                if (filled) drawRect(tint, bodyTopLeft, body)
                drawRect(tint, bodyTopLeft, body, style = stroke)
                val panel = Size(0.2f * s, 0.14f * s)
                drawRect(tint, p(0.1f, 0.43f), panel, style = stroke, alpha = if (filled) 1f else 0.85f)
                drawRect(tint, p(0.7f, 0.43f), panel, style = stroke, alpha = if (filled) 1f else 0.85f)
                line(0.5f, 0.4f, 0.5f, 0.22f)
                drawCircle(tint, radius = s * 0.04f, center = p(0.5f, 0.2f))
            }
            OrbitGlyph.Shield -> {
                path(if (filled) Fill else stroke, tint) {
                    moveTo(0.5f * s, 0.12f * s)
                    lineTo(0.8f * s, 0.25f * s)
                    lineTo(0.8f * s, 0.5f * s)
                    cubicTo(0.8f * s, 0.7f * s, 0.66f * s, 0.82f * s, 0.5f * s, 0.89f * s)
                    cubicTo(0.34f * s, 0.82f * s, 0.2f * s, 0.7f * s, 0.2f * s, 0.5f * s)
                    lineTo(0.2f * s, 0.25f * s)
                    close()
                }
                // Airlock hatch.
                drawCircle(
                    if (filled) Color.Transparent else tint,
                    radius = s * 0.08f, center = p(0.5f, 0.5f), style = stroke,
                )
            }
            OrbitGlyph.Lock -> {
                drawArc(
                    tint, startAngle = 180f, sweepAngle = 180f, useCenter = false,
                    topLeft = p(0.33f, 0.16f), size = Size(0.34f * s, 0.4f * s), style = stroke,
                )
                line(0.33f, 0.36f, 0.33f, 0.44f)
                line(0.67f, 0.36f, 0.67f, 0.44f)
                drawRoundRect(
                    tint, topLeft = p(0.22f, 0.44f), size = Size(0.56f * s, 0.4f * s),
                    cornerRadius = CornerRadius(0.08f * s), style = if (filled) Fill else stroke,
                )
                if (!filled) drawCircle(tint, radius = s * 0.045f, center = p(0.5f, 0.63f))
            }
            OrbitGlyph.Help -> {
                drawCircle(tint, radius = s * 0.38f, center = p(0.5f, 0.5f), style = stroke)
                drawArc(
                    tint, startAngle = 190f, sweepAngle = 250f, useCenter = false,
                    topLeft = p(0.39f, 0.27f), size = Size(0.22f * s, 0.2f * s), style = stroke,
                )
                line(0.5f, 0.47f, 0.5f, 0.56f)
                drawCircle(tint, radius = s * 0.04f, center = p(0.5f, 0.69f))
            }
            OrbitGlyph.Trash -> {
                line(0.18f, 0.28f, 0.82f, 0.28f)
                path(stroke, tint) {
                    moveTo(0.4f * s, 0.28f * s); lineTo(0.4f * s, 0.17f * s)
                    lineTo(0.6f * s, 0.17f * s); lineTo(0.6f * s, 0.28f * s)
                }
                path(stroke, tint) {
                    moveTo(0.27f * s, 0.28f * s); lineTo(0.31f * s, 0.85f * s)
                    lineTo(0.69f * s, 0.85f * s); lineTo(0.73f * s, 0.28f * s)
                }
                line(0.44f, 0.42f, 0.44f, 0.71f)
                line(0.56f, 0.42f, 0.56f, 0.71f)
            }
            OrbitGlyph.Edit -> {
                path(stroke, tint) {
                    moveTo(0.15f * s, 0.85f * s)
                    lineTo(0.22f * s, 0.60f * s)
                    lineTo(0.67f * s, 0.15f * s)
                    lineTo(0.85f * s, 0.33f * s)
                    lineTo(0.40f * s, 0.78f * s)
                    close()
                }
                line(0.56f, 0.26f, 0.74f, 0.44f)
            }
            OrbitGlyph.Back -> {
                line(0.78f, 0.5f, 0.24f, 0.5f)
                path(stroke, tint) { moveTo(0.46f * s, 0.28f * s); lineTo(0.24f * s, 0.5f * s); lineTo(0.46f * s, 0.72f * s) }
            }
            OrbitGlyph.Forward -> {
                line(0.22f, 0.5f, 0.76f, 0.5f)
                path(stroke, tint) { moveTo(0.54f * s, 0.28f * s); lineTo(0.76f * s, 0.5f * s); lineTo(0.54f * s, 0.72f * s) }
            }
            OrbitGlyph.Undo, OrbitGlyph.Redo -> {
                // Mirror horizontally for Redo.
                fun x(v: Float) = if (glyph == OrbitGlyph.Undo) v else 1f - v
                path(stroke, tint) {
                    moveTo(x(0.78f) * s, 0.76f * s)
                    cubicTo(x(0.78f) * s, 0.42f * s, x(0.56f) * s, 0.36f * s, x(0.24f) * s, 0.38f * s)
                }
                path(stroke, tint) {
                    moveTo(x(0.38f) * s, 0.24f * s); lineTo(x(0.24f) * s, 0.38f * s); lineTo(x(0.38f) * s, 0.52f * s)
                }
            }
            OrbitGlyph.Tools -> {
                line(0.16f, 0.32f, 0.84f, 0.32f)
                line(0.16f, 0.68f, 0.84f, 0.68f)
                drawCircle(tint, radius = s * 0.08f, center = p(0.36f, 0.32f))
                drawCircle(tint, radius = s * 0.08f, center = p(0.64f, 0.68f))
            }
            OrbitGlyph.Image -> {
                drawRoundRect(tint, topLeft = p(0.14f, 0.22f), size = Size(0.72f * s, 0.56f * s), cornerRadius = CornerRadius(0.08f * s), style = stroke)
                path(stroke, tint) {
                    moveTo(0.22f * s, 0.7f * s); lineTo(0.42f * s, 0.5f * s); lineTo(0.56f * s, 0.62f * s)
                    lineTo(0.66f * s, 0.54f * s); lineTo(0.78f * s, 0.68f * s)
                }
                drawCircle(tint, radius = s * 0.05f, center = p(0.66f, 0.36f))
            }
            OrbitGlyph.Link -> rotate(-45f) {
                drawRoundRect(tint, topLeft = p(0.1f, 0.4f), size = Size(0.44f * s, 0.2f * s), cornerRadius = CornerRadius(0.1f * s), style = stroke)
                drawRoundRect(tint, topLeft = p(0.46f, 0.4f), size = Size(0.44f * s, 0.2f * s), cornerRadius = CornerRadius(0.1f * s), style = stroke)
            }
            OrbitGlyph.HRule -> {
                line(0.12f, 0.5f, 0.88f, 0.5f)
                line(0.12f, 0.3f, 0.12f, 0.3f)
                drawCircle(tint, radius = s * 0.035f, center = p(0.3f, 0.28f))
                drawCircle(tint, radius = s * 0.035f, center = p(0.5f, 0.28f))
                drawCircle(tint, radius = s * 0.035f, center = p(0.7f, 0.28f))
            }
            OrbitGlyph.AlignLeft, OrbitGlyph.AlignCenter, OrbitGlyph.AlignRight -> {
                listOf(0.26f to 1f, 0.42f to 0.64f, 0.58f to 1f, 0.74f to 0.64f).forEach { (y, frac) ->
                    val width = 0.68f * frac
                    val start = when (glyph) {
                        OrbitGlyph.AlignLeft -> 0.16f
                        OrbitGlyph.AlignRight -> 0.84f - width
                        else -> 0.5f - width / 2
                    }
                    line(start, y, start + width, y)
                }
            }
            OrbitGlyph.AlignMiddle -> {
                line(0.26f, 0.44f, 0.74f, 0.44f)
                line(0.34f, 0.58f, 0.66f, 0.58f)
                path(stroke, tint) { moveTo(0.4f * s, 0.14f * s); lineTo(0.5f * s, 0.26f * s); lineTo(0.6f * s, 0.14f * s) }
                path(stroke, tint) { moveTo(0.4f * s, 0.88f * s); lineTo(0.5f * s, 0.76f * s); lineTo(0.6f * s, 0.88f * s) }
            }
            OrbitGlyph.Doc -> {
                drawRoundRect(tint, topLeft = p(0.24f, 0.14f), size = Size(0.52f * s, 0.72f * s), cornerRadius = CornerRadius(0.06f * s), style = stroke)
                line(0.34f, 0.36f, 0.66f, 0.36f)
                line(0.34f, 0.5f, 0.66f, 0.5f)
                line(0.34f, 0.64f, 0.54f, 0.64f)
            }
            OrbitGlyph.ListCheck -> {
                drawRoundRect(tint, topLeft = p(0.14f, 0.2f), size = Size(0.2f * s, 0.2f * s), cornerRadius = CornerRadius(0.04f * s), style = stroke)
                path(stroke, tint) { moveTo(0.18f * s, 0.3f * s); lineTo(0.23f * s, 0.35f * s); lineTo(0.31f * s, 0.25f * s) }
                line(0.46f, 0.3f, 0.86f, 0.3f)
                drawRoundRect(tint, topLeft = p(0.14f, 0.6f), size = Size(0.2f * s, 0.2f * s), cornerRadius = CornerRadius(0.04f * s), style = stroke)
                line(0.46f, 0.7f, 0.86f, 0.7f)
            }
            OrbitGlyph.ListBullet -> {
                listOf(0.26f, 0.5f, 0.74f).forEach { y ->
                    drawCircle(tint, radius = s * 0.05f, center = p(0.2f, y))
                    line(0.38f, y, 0.86f, y)
                }
            }
            OrbitGlyph.ListNumber -> {
                // "1" and "2" drawn as strokes so the glyph stays font-independent.
                line(0.17f, 0.2f, 0.21f, 0.17f)
                line(0.21f, 0.17f, 0.21f, 0.37f)
                path(stroke, tint) {
                    moveTo(0.15f * s, 0.6f * s)
                    quadraticTo(0.2f * s, 0.53f * s, 0.25f * s, 0.59f * s)
                    lineTo(0.15f * s, 0.8f * s)
                    lineTo(0.27f * s, 0.8f * s)
                }
                line(0.4f, 0.27f, 0.86f, 0.27f)
                line(0.4f, 0.7f, 0.86f, 0.7f)
            }
            OrbitGlyph.Brush -> path(stroke, tint) {
                moveTo(0.12f * s, 0.64f * s)
                cubicTo(0.28f * s, 0.18f * s, 0.42f * s, 0.96f * s, 0.58f * s, 0.54f * s)
                cubicTo(0.68f * s, 0.3f * s, 0.78f * s, 0.4f * s, 0.88f * s, 0.34f * s)
            }
            OrbitGlyph.Clock -> {
                drawCircle(tint, radius = s * 0.36f, center = p(0.5f, 0.5f), style = stroke)
                line(0.5f, 0.5f, 0.5f, 0.3f)
                line(0.5f, 0.5f, 0.64f, 0.58f)
            }
            OrbitGlyph.PagePen -> {
                drawRoundRect(tint, topLeft = p(0.16f, 0.12f), size = Size(0.46f * s, 0.64f * s), cornerRadius = CornerRadius(0.06f * s), style = stroke)
                line(0.26f, 0.32f, 0.5f, 0.32f)
                line(0.26f, 0.46f, 0.44f, 0.46f)
                line(0.52f, 0.86f, 0.86f, 0.52f)
            }
            OrbitGlyph.Code -> {
                path(stroke, tint) { moveTo(0.34f * s, 0.3f * s); lineTo(0.14f * s, 0.5f * s); lineTo(0.34f * s, 0.7f * s) }
                path(stroke, tint) { moveTo(0.66f * s, 0.3f * s); lineTo(0.86f * s, 0.5f * s); lineTo(0.66f * s, 0.7f * s) }
                line(0.56f, 0.22f, 0.44f, 0.78f)
            }
            OrbitGlyph.Paper -> {
                drawRoundRect(tint, topLeft = p(0.2f, 0.14f), size = Size(0.54f * s, 0.68f * s), cornerRadius = CornerRadius(0.06f * s), style = stroke)
                path(stroke, tint) {
                    moveTo(0.32f * s, 0.88f * s); lineTo(0.8f * s, 0.88f * s); lineTo(0.8f * s, 0.28f * s)
                }
            }
            OrbitGlyph.RuledPaper -> {
                drawRoundRect(tint, topLeft = p(0.2f, 0.14f), size = Size(0.6f * s, 0.72f * s), cornerRadius = CornerRadius(0.06f * s), style = stroke)
                line(0.36f, 0.14f, 0.36f, 0.86f)
                line(0.22f, 0.34f, 0.78f, 0.34f)
                line(0.22f, 0.50f, 0.78f, 0.50f)
                line(0.22f, 0.66f, 0.78f, 0.66f)
            }
            OrbitGlyph.Format -> {
                line(0.16f, 0.28f, 0.84f, 0.28f)
                line(0.30f, 0.50f, 0.84f, 0.50f)
                line(0.30f, 0.72f, 0.66f, 0.72f)
                path(stroke, tint) {
                    moveTo(0.16f * s, 0.44f * s)
                    lineTo(0.24f * s, 0.52f * s)
                    lineTo(0.16f * s, 0.60f * s)
                }
            }
            OrbitGlyph.Wrap -> {
                line(0.16f, 0.28f, 0.84f, 0.28f)
                path(stroke, tint) {
                    moveTo(0.16f * s, 0.52f * s)
                    lineTo(0.70f * s, 0.52f * s)
                    cubicTo(0.84f * s, 0.52f * s, 0.84f * s, 0.74f * s, 0.70f * s, 0.74f * s)
                    lineTo(0.46f * s, 0.74f * s)
                }
                path(stroke, tint) {
                    moveTo(0.56f * s, 0.64f * s)
                    lineTo(0.46f * s, 0.74f * s)
                    lineTo(0.56f * s, 0.84f * s)
                }
                line(0.16f, 0.74f, 0.34f, 0.74f)
            }
            OrbitGlyph.Fingerprint -> {
                listOf(0.12f, 0.22f, 0.32f).forEach { r ->
                    drawArc(
                        tint, startAngle = 195f, sweepAngle = 150f, useCenter = false,
                        topLeft = p(0.5f - r, 0.58f - r), size = Size(2 * r * s, 2 * r * s), style = stroke,
                    )
                }
                line(0.5f, 0.5f, 0.5f, 0.82f)
                line(0.32f, 0.62f, 0.32f, 0.8f)
                line(0.68f, 0.62f, 0.68f, 0.76f)
            }
            OrbitGlyph.Backspace -> {
                path(stroke, tint) {
                    moveTo(0.36f * s, 0.26f * s); lineTo(0.86f * s, 0.26f * s); lineTo(0.86f * s, 0.74f * s)
                    lineTo(0.36f * s, 0.74f * s); lineTo(0.12f * s, 0.5f * s); close()
                }
                line(0.5f, 0.4f, 0.7f, 0.6f)
                line(0.7f, 0.4f, 0.5f, 0.6f)
            }
            OrbitGlyph.Eye, OrbitGlyph.EyeOff -> {
                path(stroke, tint) {
                    moveTo(0.1f * s, 0.5f * s)
                    quadraticTo(0.5f * s, 0.1f * s, 0.9f * s, 0.5f * s)
                    quadraticTo(0.5f * s, 0.9f * s, 0.1f * s, 0.5f * s)
                    close()
                }
                drawCircle(tint, radius = s * 0.11f, center = p(0.5f, 0.5f), style = stroke)
                if (glyph == OrbitGlyph.EyeOff) line(0.18f, 0.18f, 0.82f, 0.82f)
            }
            OrbitGlyph.Copy -> {
                drawRoundRect(tint, topLeft = p(0.34f, 0.14f), size = Size(0.5f * s, 0.56f * s), cornerRadius = CornerRadius(0.07f * s), style = stroke)
                path(stroke, tint) {
                    moveTo(0.24f * s, 0.3f * s); lineTo(0.16f * s, 0.3f * s); lineTo(0.16f * s, 0.86f * s)
                    lineTo(0.62f * s, 0.86f * s); lineTo(0.62f * s, 0.78f * s)
                }
            }
            OrbitGlyph.Calendar -> {
                drawRoundRect(tint, topLeft = p(0.16f, 0.22f), size = Size(0.68f * s, 0.62f * s), cornerRadius = CornerRadius(0.08f * s), style = stroke)
                line(0.16f, 0.42f, 0.84f, 0.42f)
                line(0.34f, 0.14f, 0.34f, 0.28f)
                line(0.66f, 0.14f, 0.66f, 0.28f)
                drawCircle(tint, radius = s * 0.04f, center = p(0.38f, 0.6f))
                drawCircle(tint, radius = s * 0.04f, center = p(0.62f, 0.6f))
            }
            OrbitGlyph.Share -> {
                line(0.66f, 0.27f, 0.34f, 0.46f)
                line(0.34f, 0.54f, 0.66f, 0.73f)
                drawCircle(tint, radius = s * 0.09f, center = p(0.72f, 0.24f), style = stroke)
                drawCircle(tint, radius = s * 0.09f, center = p(0.28f, 0.5f), style = stroke)
                drawCircle(tint, radius = s * 0.09f, center = p(0.72f, 0.76f), style = stroke)
            }
            OrbitGlyph.Backup -> {
                // Orbit Capsule: rounded capsule body with a transfer arrow inside.
                drawRoundRect(
                    tint,
                    topLeft = p(0.18f, 0.14f),
                    size = Size(0.64f * s, 0.72f * s),
                    cornerRadius = CornerRadius(0.18f * s),
                    style = stroke,
                )
                line(0.5f, 0.68f, 0.5f, 0.32f)
                path(stroke, tint) {
                    moveTo(0.36f * s, 0.46f * s)
                    lineTo(0.5f * s, 0.32f * s)
                    lineTo(0.64f * s, 0.46f * s)
                }
            }
            OrbitGlyph.Key -> {
                drawCircle(tint, radius = s * 0.16f, center = p(0.32f, 0.5f), style = stroke)
                line(0.48f, 0.5f, 0.86f, 0.5f)
                line(0.70f, 0.5f, 0.70f, 0.66f)
                line(0.84f, 0.5f, 0.84f, 0.69f)
            }
            OrbitGlyph.Globe -> {
                drawCircle(tint, radius = s * 0.36f, center = p(0.5f, 0.5f), style = stroke)
                line(0.14f, 0.5f, 0.86f, 0.5f)
                drawOval(
                    tint,
                    topLeft = p(0.33f, 0.14f),
                    size = Size(0.34f * s, 0.72f * s),
                    style = stroke,
                )
            }
            OrbitGlyph.Mail -> {
                drawRoundRect(
                    tint,
                    topLeft = p(0.14f, 0.24f),
                    size = Size(0.72f * s, 0.52f * s),
                    cornerRadius = CornerRadius(0.08f * s),
                    style = stroke,
                )
                path(stroke, tint) {
                    moveTo(0.17f * s, 0.28f * s)
                    lineTo(0.5f * s, 0.55f * s)
                    lineTo(0.83f * s, 0.28f * s)
                }
            }
            OrbitGlyph.FlashCards -> {
                // A card stacked in front of another, with a line of "text" on the front card.
                path(stroke, tint) {
                    moveTo(0.30f * s, 0.24f * s)
                    lineTo(0.30f * s, 0.18f * s)
                    lineTo(0.86f * s, 0.18f * s)
                    lineTo(0.86f * s, 0.58f * s)
                    lineTo(0.78f * s, 0.58f * s)
                }
                drawRoundRect(
                    tint,
                    topLeft = p(0.14f, 0.32f),
                    size = Size(0.62f * s, 0.48f * s),
                    cornerRadius = CornerRadius(0.07f * s),
                    style = stroke,
                )
                line(0.28f, 0.56f, 0.62f, 0.56f)
            }
            OrbitGlyph.Card -> {
                drawRoundRect(
                    tint,
                    topLeft = p(0.14f, 0.24f),
                    size = Size(0.72f * s, 0.52f * s),
                    cornerRadius = CornerRadius(0.08f * s),
                    style = stroke,
                )
                line(0.14f, 0.42f, 0.86f, 0.42f)
                line(0.26f, 0.60f, 0.44f, 0.60f)
            }
            OrbitGlyph.Wifi -> {
                drawCircle(tint, radius = s * 0.055f, center = p(0.5f, 0.74f))
                drawArc(
                    tint,
                    startAngle = 225f,
                    sweepAngle = 90f,
                    useCenter = false,
                    topLeft = p(0.30f, 0.50f),
                    size = Size(0.40f * s, 0.40f * s),
                    style = stroke,
                )
                drawArc(
                    tint,
                    startAngle = 220f,
                    sweepAngle = 100f,
                    useCenter = false,
                    topLeft = p(0.16f, 0.34f),
                    size = Size(0.68f * s, 0.68f * s),
                    style = stroke,
                )
            }
            OrbitGlyph.Star -> {
                path(if (filled) Fill else stroke, tint) {
                    val outer = 0.37f * s
                    val inner = 0.16f * s
                    val cx = 0.5f * s
                    val cy = 0.52f * s
                    for (i in 0 until 10) {
                        val r = if (i % 2 == 0) outer else inner
                        val angle = (-PI / 2.0) + i * (PI / 5.0)
                        val x = cx + (cos(angle) * r).toFloat()
                        val y = cy + (sin(angle) * r).toFloat()
                        if (i == 0) moveTo(x, y) else lineTo(x, y)
                    }
                    close()
                }
            }
            OrbitGlyph.Heart -> {
                path(if (filled) Fill else stroke, tint) {
                    moveTo(0.5f * s, 0.82f * s)
                    cubicTo(0.14f * s, 0.58f * s, 0.12f * s, 0.26f * s, 0.32f * s, 0.22f * s)
                    cubicTo(0.43f * s, 0.20f * s, 0.49f * s, 0.29f * s, 0.5f * s, 0.35f * s)
                    cubicTo(0.51f * s, 0.29f * s, 0.57f * s, 0.20f * s, 0.68f * s, 0.22f * s)
                    cubicTo(0.88f * s, 0.26f * s, 0.86f * s, 0.58f * s, 0.5f * s, 0.82f * s)
                    close()
                }
            }
            OrbitGlyph.User -> {
                drawCircle(tint, radius = s * 0.15f, center = p(0.5f, 0.34f), style = stroke)
                path(stroke, tint) {
                    moveTo(0.22f * s, 0.82f * s)
                    quadraticTo(0.5f * s, 0.54f * s, 0.78f * s, 0.82f * s)
                }
            }
            OrbitGlyph.Cloud -> {
                path(stroke, tint) {
                    moveTo(0.28f * s, 0.74f * s)
                    lineTo(0.73f * s, 0.74f * s)
                    cubicTo(0.88f * s, 0.74f * s, 0.90f * s, 0.52f * s, 0.74f * s, 0.48f * s)
                    cubicTo(0.72f * s, 0.26f * s, 0.42f * s, 0.22f * s, 0.34f * s, 0.40f * s)
                    cubicTo(0.14f * s, 0.42f * s, 0.12f * s, 0.74f * s, 0.28f * s, 0.74f * s)
                    close()
                }
            }
            OrbitGlyph.Terminal -> {
                drawRoundRect(
                    tint,
                    topLeft = p(0.14f, 0.20f),
                    size = Size(0.72f * s, 0.60f * s),
                    cornerRadius = CornerRadius(0.08f * s),
                    style = stroke,
                )
                path(stroke, tint) {
                    moveTo(0.27f * s, 0.40f * s)
                    lineTo(0.41f * s, 0.50f * s)
                    lineTo(0.27f * s, 0.60f * s)
                }
                line(0.50f, 0.60f, 0.70f, 0.60f)
            }
            OrbitGlyph.Phone -> {
                drawRoundRect(
                    tint,
                    topLeft = p(0.28f, 0.12f),
                    size = Size(0.44f * s, 0.76f * s),
                    cornerRadius = CornerRadius(0.08f * s),
                    style = stroke,
                )
                drawCircle(tint, radius = s * 0.038f, center = p(0.5f, 0.75f))
            }
            OrbitGlyph.Moon -> {
                // Crescent: a disc with an offset disc cut out of it.
                val disc = Path().apply { addOval(Rect(p(0.5f, 0.5f), 0.3f * s)) }
                val bite = Path().apply { addOval(Rect(p(0.68f, 0.36f), 0.25f * s)) }
                drawPath(Path().apply { op(disc, bite, PathOperation.Difference) }, tint, style = stroke)
            }
            OrbitGlyph.Sun -> {
                drawCircle(tint, radius = s * 0.15f, center = p(0.5f, 0.5f), style = stroke)
                for (i in 0 until 8) {
                    val a = i * PI.toFloat() / 4f
                    val dx = cos(a)
                    val dy = sin(a)
                    line(0.5f + dx * 0.27f, 0.5f + dy * 0.27f, 0.5f + dx * 0.37f, 0.5f + dy * 0.37f)
                }
            }
        }
    }
}

private inline fun DrawScope.path(
    style: androidx.compose.ui.graphics.drawscope.DrawStyle,
    color: Color,
    build: Path.() -> Unit,
) = drawPath(Path().apply(build), color, style = style)
