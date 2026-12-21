package com.example.orbitpad.ui.editor

import android.graphics.Typeface
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.orbitpad.domain.content.HighlightPalette
import com.example.orbitpad.domain.content.NoteFont
import com.example.orbitpad.domain.content.ResolvedTitleStyle
import com.example.orbitpad.domain.content.TextColorPalette
import com.example.orbitpad.domain.content.TitleStyle
import com.example.orbitpad.ui.components.OrbitGlyph
import com.example.orbitpad.ui.components.OrbitIcon
import com.example.orbitpad.ui.components.OrbitSurfaces
import com.example.orbitpad.ui.ink.ColorWheel
import com.example.orbitpad.ui.ink.GradientSlider
import kotlin.math.abs

/** App-wide default title style supplied from `AppUiState.defaultTitleStyle`. */
val LocalDefaultTitleStyle = staticCompositionLocalOf { TitleStyle.Empty }

/** Text colours shared by every template's text colour picker (see [TextColorPalette]). */
val TitleTextColors = TextColorPalette.swatches.map { it.label to Color(it.argb) }

/** Highlighter inks shared by every template's highlight picker (see [HighlightPalette]). */
val TitleHighlightColors = HighlightPalette.inks.map { it.label to Color(it.argb) }

fun NoteFont.titleFontFamily(): FontFamily = when (this) {
    NoteFont.SANS -> FontFamily.SansSerif
    NoteFont.SERIF -> FontFamily.Serif
    NoteFont.MONO -> FontFamily.Monospace
    NoteFont.SCRIPT -> FontFamily.Cursive
    NoteFont.ELEGANT_LIGHT -> FontFamily(Typeface.create("sans-serif-light", Typeface.NORMAL))
    NoteFont.EXECUTIVE_MEDIUM -> FontFamily(Typeface.create("sans-serif-medium", Typeface.NORMAL))
    NoteFont.ACADEMIC_SERIF -> FontFamily.Serif
    NoteFont.SLAB_SERIF -> FontFamily(Typeface.create("sans-serif-slab", Typeface.NORMAL))
    NoteFont.CONDENSED -> FontFamily(Typeface.create("sans-serif-condensed", Typeface.NORMAL))
    NoteFont.CONDENSED_LIGHT -> FontFamily(Typeface.create("sans-serif-condensed-light", Typeface.NORMAL))
    NoteFont.CASUAL -> FontFamily(Typeface.create("casual", Typeface.NORMAL))
    NoteFont.ROUNDED -> FontFamily(Typeface.create("sans-serif-rounded", Typeface.NORMAL))
    NoteFont.SMALL_CAPS -> FontFamily(Typeface.create("sans-serif-smallcaps", Typeface.NORMAL))
    NoteFont.HEADLINE_BLACK -> FontFamily(Typeface.create("sans-serif-black", Typeface.BOLD))
    NoteFont.SERIF_MONO -> FontFamily(Typeface.create("serif-monospace", Typeface.NORMAL))
    NoteFont.VINTAGE_TYPEWRITER -> FontFamily.Monospace
    NoteFont.GOTHIC_CALLIGRAPHY -> FontFamily.Cursive
    NoteFont.MINIMALIST_THIN -> FontFamily(Typeface.create("sans-serif-thin", Typeface.NORMAL))
    NoteFont.SUBHEAD_SEMI -> FontFamily(Typeface.create("sans-serif-medium", Typeface.BOLD))
    NoteFont.JOURNAL_CURSIVE -> FontFamily(Typeface.create("cursive", Typeface.ITALIC))
    NoteFont.FORMAL_CORPORATE -> FontFamily(Typeface.create("sans-serif-black", Typeface.BOLD))
}

fun TextStyle.withResolvedTitleStyle(
    resolved: ResolvedTitleStyle,
    defaultColor: Color,
    defaultFontWeight: FontWeight? = fontWeight,
): TextStyle = copy(
    fontFamily = resolved.font.titleFontFamily(),
    fontWeight = if (resolved.bold) FontWeight.Bold else defaultFontWeight,
    textDecoration = if (resolved.underline) TextDecoration.Underline else null,
    color = resolved.textColorArgb?.let(::Color) ?: defaultColor,
    background = resolved.highlightArgb?.let(::Color) ?: Color.Unspecified,
)

/**
 * Dialog for customizing note title styling — used both per-note (across all templates)
 * and globally from Sidebar Customization.
 */
@Composable
fun TitleStyleDialog(
    dialogTitle: String,
    style: TitleStyle,
    globalDefault: TitleStyle = TitleStyle.Empty,
    sampleTitle: String = "",
    onSampleTitleChange: ((String) -> Unit)? = null,
    isGlobal: Boolean = false,
    onChange: (TitleStyle) -> Unit,
    onDismiss: () -> Unit,
) {
    val resolved = if (isGlobal) style.asGlobalDefault() else style.resolveWith(globalDefault)
    val baseColor = MaterialTheme.colorScheme.onSurface
    var colorTab by rememberSaveable { mutableIntStateOf(0) }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = OrbitSurfaces.dialogColor(),
        title = { Text(dialogTitle) },
        text = {
            Column(
                verticalArrangement = Arrangement.spacedBy(12.dp),
                modifier = Modifier.verticalScroll(rememberScrollState()),
            ) {
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    val previewStyle = MaterialTheme.typography.headlineSmall.withResolvedTitleStyle(
                        resolved = resolved,
                        defaultColor = LocalContentColor.current,
                    )
                    if (onSampleTitleChange != null) {
                        BasicTextField(
                            value = sampleTitle,
                            onValueChange = { onSampleTitleChange(it.replace("\n", "")) },
                            singleLine = false,
                            maxLines = 3,
                            textStyle = previewStyle,
                            cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
                            keyboardOptions = KeyboardOptions(
                                capitalization = KeyboardCapitalization.Sentences,
                                imeAction = ImeAction.Done,
                            ),
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 14.dp, vertical = 12.dp),
                            decorationBox = { inner ->
                                Box {
                                    if (sampleTitle.isEmpty()) {
                                        Text(
                                            text = "Title",
                                            style = previewStyle.copy(
                                                color = LocalContentColor.current.copy(alpha = 0.35f),
                                                background = Color.Unspecified,
                                            ),
                                        )
                                    }
                                    inner()
                                }
                            },
                        )
                    } else {
                        Text(
                            text = sampleTitle.ifBlank { "Mission Briefing" },
                            style = previewStyle,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                        )
                    }
                }

                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        "Style",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        StyleToggleChip(
                            label = "Bold",
                            glyph = "B",
                            selected = resolved.bold,
                            style = TextStyle(fontWeight = FontWeight.Bold),
                            onClick = {
                                val next = !resolved.bold
                                onChange(
                                    if (isGlobal) style.copy(bold = if (next) true else null)
                                    else style.copy(bold = next),
                                )
                            },
                        )
                        StyleToggleChip(
                            label = "Underline",
                            glyph = "U",
                            selected = resolved.underline,
                            style = TextStyle(textDecoration = TextDecoration.Underline),
                            onClick = {
                                val next = !resolved.underline
                                onChange(
                                    if (isGlobal) style.copy(underline = if (next) true else null)
                                    else style.copy(underline = next),
                                )
                            },
                        )
                    }
                }

                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        "Font",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.horizontalScroll(rememberScrollState()),
                    ) {
                        NoteFont.entries.forEach { font ->
                            val selected = resolved.font == font
                            Surface(
                                onClick = {
                                    onChange(
                                        if (isGlobal && font == NoteFont.SANS) style.copy(font = null)
                                        else style.copy(font = font),
                                    )
                                },
                                shape = RoundedCornerShape(12.dp),
                                color = if (selected) {
                                    MaterialTheme.colorScheme.primaryContainer
                                } else {
                                    MaterialTheme.colorScheme.surfaceContainerLow
                                },
                                border = BorderStroke(
                                    width = if (selected) 1.5.dp else 1.dp,
                                    color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant,
                                ),
                            ) {
                                Text(
                                    text = font.label,
                                    style = MaterialTheme.typography.labelLarge.copy(fontFamily = font.titleFontFamily()),
                                    color = if (selected) MaterialTheme.colorScheme.onPrimaryContainer else baseColor,
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                                )
                            }
                        }
                    }
                }

                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        ColorTargetTab(
                            label = "Text color",
                            colorArgb = resolved.textColorArgb,
                            selected = colorTab == 0,
                            onClick = { colorTab = 0 },
                            modifier = Modifier.weight(1f),
                        )
                        ColorTargetTab(
                            label = "Highlight",
                            colorArgb = resolved.highlightArgb,
                            selected = colorTab == 1,
                            onClick = { colorTab = 1 },
                            modifier = Modifier.weight(1f),
                        )
                    }

                    key(colorTab) {
                        val isHighlight = colorTab == 1
                        TitleColorWheelPanel(
                            selectedArgb = if (isHighlight) resolved.highlightArgb else resolved.textColorArgb,
                            presets = if (isHighlight) TitleHighlightColors else TitleTextColors,
                            isHighlight = isHighlight,
                            onPick = { color ->
                                val nextArgb = when {
                                    color != null -> color.toArgb().toLong()
                                    isGlobal -> null
                                    else -> TitleStyle.EXPLICIT_NONE_COLOR
                                }
                                onChange(
                                    if (isHighlight) style.copy(highlightArgb = nextArgb)
                                    else style.copy(textColorArgb = nextArgb),
                                )
                            },
                        )
                    }
                }
            }
        },
        dismissButton = if (!style.isEmpty) {
            {
                TextButton(onClick = { onChange(TitleStyle.Empty) }) {
                    Text(if (isGlobal) "Reset" else "Use global")
                }
            }
        } else null,
        confirmButton = {
            TextButton(onClick = onDismiss) { Text("Done") }
        },
    )
}

/**
 * Hue/saturation wheel + brightness slider + quick presets shared between [TitleStyleDialog]
 * and the Standard Note Toolbox when editing the title.
 */
@Composable
fun TitleColorWheelPanel(
    selectedArgb: Long?,
    presets: List<Pair<String, Color>>,
    isHighlight: Boolean,
    onPick: (Color?) -> Unit,
    modifier: Modifier = Modifier,
    /** Button that clears the pick, and the caption shown while nothing is picked. */
    noneLabel: String = "None",
    noneCaption: String = if (isHighlight) "No highlight" else "Follows theme",
) {
    var hue by remember { mutableFloatStateOf(250f) }
    var saturation by remember { mutableFloatStateOf(0.55f) }
    var brightness by remember { mutableFloatStateOf(1f) }

    LaunchedEffect(selectedArgb) {
        if (selectedArgb == null) return@LaunchedEffect
        val currentEmitted = wheelColor(hue, saturation, brightness, isHighlight)
        if (!sameColor(currentEmitted, Color(selectedArgb.toInt()))) {
            val hsv = FloatArray(3)
            android.graphics.Color.colorToHSV(selectedArgb.toInt(), hsv)
            if (hsv[1] > 0.001f && hsv[2] > 0.001f) hue = hsv[0]
            if (hsv[2] > 0.001f) saturation = hsv[1]
            brightness = hsv[2]
        }
    }

    val activeColor = selectedArgb?.let { Color(it.toInt()) }
    val thumbColor = activeColor?.copy(alpha = 1f) ?: MaterialTheme.colorScheme.onSurface

    Column(
        verticalArrangement = Arrangement.spacedBy(10.dp),
        modifier = modifier.fillMaxWidth(),
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.fillMaxWidth(),
        ) {
            ColorWheel(
                hue = hue,
                saturation = if (selectedArgb == null) 0f else saturation,
                brightness = if (selectedArgb == null) 1f else brightness,
                onChange = { h, s ->
                    hue = ((h % 360f) + 360f) % 360f
                    saturation = s.coerceIn(0f, 1f)
                    onPick(wheelColor(hue, saturation, brightness, isHighlight))
                },
                modifier = Modifier.size(138.dp),
            )
            Spacer(Modifier.width(14.dp))
            Column(
                verticalArrangement = Arrangement.spacedBy(6.dp),
                modifier = Modifier.weight(1f),
            ) {
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .size(44.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(activeColor ?: Color.Transparent)
                        .border(1.dp, MaterialTheme.colorScheme.outline, RoundedCornerShape(12.dp)),
                ) {
                    if (activeColor == null) {
                        OrbitIcon(OrbitGlyph.Close, contentDescription = null, size = 18.dp)
                    }
                }
                Text(
                    if (selectedArgb == null) "Default"
                    else "#%06X".format(selectedArgb.toInt() and 0xFFFFFF),
                    style = MaterialTheme.typography.labelLarge,
                )
                Text(
                    when {
                        selectedArgb == null -> noneCaption
                        isHighlight -> "Highlight tint"
                        else -> "Picked color"
                    },
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Surface(
                    onClick = { onPick(null) },
                    shape = RoundedCornerShape(50),
                    color = if (selectedArgb == null) {
                        MaterialTheme.colorScheme.primaryContainer
                    } else {
                        MaterialTheme.colorScheme.surfaceContainerLow
                    },
                    border = BorderStroke(
                        width = 1.dp,
                        color = if (selectedArgb == null) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant,
                    ),
                ) {
                    Text(
                        noneLabel,
                        style = MaterialTheme.typography.labelMedium,
                        color = if (selectedArgb == null) {
                            MaterialTheme.colorScheme.onPrimaryContainer
                        } else {
                            MaterialTheme.colorScheme.onSurface
                        },
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 5.dp),
                    )
                }
            }
        }

        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(
                "Brightness",
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            GradientSlider(
                value = if (selectedArgb == null) 1f else brightness,
                colors = listOf(
                    Color.Black,
                    Color.hsv(hue, if (selectedArgb == null) 0f else saturation, 1f),
                ),
                thumbColor = thumbColor,
                label = "Brightness",
                onChange = { next ->
                    brightness = next.coerceIn(0f, 1f)
                    onPick(wheelColor(hue, saturation, brightness, isHighlight))
                },
            )
        }

        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(
                "Presets",
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Row(
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier.horizontalScroll(rememberScrollState()),
            ) {
                presets.forEach { entry ->
                    val name = entry.first
                    val color = entry.second
                    val selected = activeColor != null && sameColor(activeColor, color)
                    TitleSwatch(
                        color = color,
                        name = name,
                        selected = selected,
                        onClick = {
                            val hsv = FloatArray(3)
                            android.graphics.Color.colorToHSV(color.toArgb(), hsv)
                            if (hsv[1] > 0.001f && hsv[2] > 0.001f) hue = hsv[0]
                            if (hsv[2] > 0.001f) saturation = hsv[1]
                            brightness = hsv[2]
                            onPick(color)
                        },
                    )
                }
            }
        }
    }
}

private fun wheelColor(
    hue: Float,
    saturation: Float,
    brightness: Float,
    isHighlight: Boolean,
): Color {
    val base = Color.hsv(hue, saturation, brightness)
    return if (isHighlight) base.copy(alpha = 0.55f) else base
}

private fun sameColor(a: Color, b: Color): Boolean =
    abs(a.red - b.red) < 0.01f &&
        abs(a.green - b.green) < 0.01f &&
        abs(a.blue - b.blue) < 0.01f

@Composable
private fun ColorTargetTab(
    label: String,
    colorArgb: Long?,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(12.dp),
        color = if (selected) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceContainerLow,
        border = BorderStroke(
            width = if (selected) 1.5.dp else 1.dp,
            color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant,
        ),
        modifier = modifier,
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center,
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
        ) {
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .size(14.dp)
                    .clip(CircleShape)
                    .background(colorArgb?.let(::Color) ?: Color.Transparent)
                    .border(1.dp, MaterialTheme.colorScheme.outline, CircleShape),
            ) {
                if (colorArgb == null) {
                    OrbitIcon(OrbitGlyph.Close, contentDescription = null, size = 8.dp)
                }
            }
            Spacer(Modifier.width(7.dp))
            Text(
                text = label,
                style = MaterialTheme.typography.labelLarge,
                color = if (selected) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
            )
        }
    }
}

@Composable
private fun StyleToggleChip(
    label: String,
    glyph: String,
    selected: Boolean,
    style: TextStyle,
    onClick: () -> Unit,
) {
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(12.dp),
        color = if (selected) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceContainerLow,
        border = BorderStroke(
            width = if (selected) 1.5.dp else 1.dp,
            color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant,
        ),
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp),
        ) {
            Text(
                glyph,
                style = MaterialTheme.typography.titleSmall.merge(style),
                color = if (selected) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurface,
            )
            Spacer(Modifier.width(8.dp))
            Text(
                label,
                style = MaterialTheme.typography.labelLarge,
                color = if (selected) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurface,
            )
        }
    }
}

@Composable
private fun TitleSwatch(
    color: Color?,
    name: String,
    selected: Boolean,
    onClick: () -> Unit,
) {
    Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier
            .size(30.dp)
            .clip(CircleShape)
            .background(color ?: Color.Transparent)
            .border(
                width = if (selected) 2.dp else 1.dp,
                color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline,
                shape = CircleShape,
            )
            .selectable(selected = selected, role = Role.RadioButton, onClick = onClick)
            .semantics { contentDescription = name },
    ) {
        if (color == null) OrbitIcon(OrbitGlyph.Close, contentDescription = null, size = 14.dp)
    }
}
