package com.example.orbitpad.ui.overview

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import android.graphics.BitmapFactory
import androidx.compose.foundation.Image
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.LocalContext
import coil3.compose.AsyncImage
import com.example.orbitpad.OrbitPadApp
import com.example.orbitpad.domain.content.CodeCodec
import com.example.orbitpad.domain.content.DrawingDoc
import com.example.orbitpad.domain.model.HomeWallpaperPreset
import com.example.orbitpad.domain.model.NoteTemplate
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import com.example.orbitpad.domain.model.Note
import com.example.orbitpad.ui.components.OrbitGlyph
import com.example.orbitpad.ui.components.OrbitIcon
import com.example.orbitpad.ui.components.OrbitMotion
import com.example.orbitpad.ui.components.OrbitSurfaces
import com.example.orbitpad.ui.components.PresetDarkVeil
import com.example.orbitpad.ui.components.PresetHomeWallpaper
import com.example.orbitpad.ui.components.presetWallpaperIsLight
import androidx.compose.runtime.LaunchedEffect
import com.example.orbitpad.ui.editor.LocalDefaultTitleStyle
import com.example.orbitpad.ui.editor.withResolvedTitleStyle
import com.example.orbitpad.ui.theme.DeepSpace
import com.example.orbitpad.ui.theme.NebulaPastel
import com.example.orbitpad.ui.theme.OrbitTheme
import com.example.orbitpad.ui.theme.readableContentColor
import java.io.File

private val CardShape = RoundedCornerShape(20.dp)
private val ThumbHeight = 170.dp

private sealed interface Thumb {
    data object Loading : Thumb
    data object Missing : Thumb
    class Ready(val image: ImageBitmap) : Thumb
}

/**
 * Overview grid card. Tap opens the note; long-press opens the compact menu (Nebula Pastel
 * palette, pin, select, delete). In select mode, tap and long-press both toggle selection.
 * Hidden notes (locked/Airlock) never render their body.
 */
@Composable
fun NoteCard(
    note: Note,
    selectionMode: Boolean,
    selected: Boolean,
    onClick: () -> Unit,
    onToggleSelected: () -> Unit,
    onColorPicked: (String?) -> Unit,
    onToggleFavorite: () -> Unit,
    onTagClick: (String) -> Unit,
    onToggleLock: () -> Unit,
    onDelete: () -> Unit,
    modifier: Modifier = Modifier,
) {
    var paletteOpen by remember { mutableStateOf(false) }
    val haptics = LocalHapticFeedback.current

    val pastel = NebulaPastel.fromKey(note.colorKey)
    val presetWallpaper = HomeWallpaperPreset.fromStorage(note.wallpaperPath)
    val hasWallpaper = note.wallpaperPath != null
    val cardGold = if (pastel == null && !hasWallpaper) OrbitTheme.goldGradients else null
    val background = pastel?.color ?: OrbitTheme.colors.cardDefault
    val contentColor = when {
        hasWallpaper -> MaterialTheme.colorScheme.onBackground
        pastel != null -> readableContentColor(background)
        else -> MaterialTheme.colorScheme.onSurface
    }

    Box(modifier) {
        Surface(
            shape = CardShape,
            color = if (cardGold != null) Color.Transparent else background,
            contentColor = contentColor,
            border = when {
                selected -> BorderStroke(2.dp, MaterialTheme.colorScheme.primary)
                cardGold != null -> BorderStroke(1.dp, Brush.linearGradient(cardGold.cardBorderColors))
                pastel == null -> BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                else -> null
            },
            modifier = Modifier
                .fillMaxWidth()
                .clip(CardShape)
                .semantics { if (selectionMode) this.selected = selected }
                .combinedClickable(
                    onClickLabel = if (selectionMode) (if (selected) "Deselect" else "Select") else "Open",
                    onClick = if (selectionMode) onToggleSelected else onClick,
                    onLongClickLabel = if (selectionMode) null else "Note options",
                    onLongClick = {
                        haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                        if (selectionMode) onToggleSelected() else paletteOpen = true
                    },
                ),
        ) {
            Box(
                modifier = if (cardGold != null) {
                    Modifier.background(Brush.linearGradient(cardGold.cardColors))
                } else {
                    Modifier
                },
            ) {
                if (hasWallpaper) {
                    if (presetWallpaper != null) {
                        val light = presetWallpaperIsLight()
                        PresetHomeWallpaper(
                            preset = presetWallpaper,
                            modifier = Modifier.matchParentSize(),
                            light = light,
                        )
                        if (!light) {
                            Box(
                                Modifier
                                    .matchParentSize()
                                    .background(PresetDarkVeil),
                            )
                        }
                    } else {
                        AsyncImage(
                            model = File(note.wallpaperPath),
                            contentDescription = null,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.matchParentSize(),
                        )
                        Box(Modifier.matchParentSize().background(OrbitTheme.colors.wallpaperScrim))
                    }
                }
                CardBody(note, onTagClick.takeUnless { selectionMode })
            }
        }

        if (selected) {
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(10.dp)
                    .size(22.dp)
                    .background(MaterialTheme.colorScheme.primary, CircleShape),
            ) {
                OrbitIcon(OrbitGlyph.Check, contentDescription = null, size = 14.dp, tint = MaterialTheme.colorScheme.onPrimary)
            }
        }

        DropdownMenu(
            expanded = paletteOpen,
            onDismissRequest = { paletteOpen = false },
            shape = RoundedCornerShape(18.dp),
            containerColor = OrbitSurfaces.dialogColor(),
            border = OrbitSurfaces.panelBorder(),
        ) {
            PastelPalette(
                selectedKey = note.colorKey,
                onPick = {
                    onColorPicked(it)
                    paletteOpen = false
                },
            )
            HorizontalDivider(Modifier.padding(vertical = 4.dp), color = MaterialTheme.colorScheme.outlineVariant)
            DropdownMenuItem(
                text = { Text(if (note.isFavorite) "Unpin from top" else "Pin to top") },
                leadingIcon = { OrbitIcon(OrbitGlyph.Satellite, contentDescription = null, size = 18.dp) },
                onClick = {
                    onToggleFavorite()
                    paletteOpen = false
                },
            )
            if (note.template != NoteTemplate.AIRLOCK) {
                DropdownMenuItem(
                    text = { Text(if (note.isLocked) "Unlock note" else "Lock note") },
                    leadingIcon = { OrbitIcon(OrbitGlyph.Lock, contentDescription = null, size = 18.dp) },
                    onClick = {
                        paletteOpen = false
                        onToggleLock()
                    },
                )
            }
            DropdownMenuItem(
                text = { Text("Select") },
                leadingIcon = { OrbitIcon(OrbitGlyph.Check, contentDescription = null, size = 18.dp) },
                onClick = {
                    paletteOpen = false
                    onToggleSelected()
                },
            )
            DropdownMenuItem(
                text = { Text("Delete", color = MaterialTheme.colorScheme.error) },
                leadingIcon = {
                    OrbitIcon(OrbitGlyph.Trash, contentDescription = null, size = 18.dp, tint = MaterialTheme.colorScheme.error)
                },
                onClick = {
                    paletteOpen = false
                    onDelete()
                },
            )
        }
    }
}

@Composable
private fun CardBody(note: Note, onTagClick: ((String) -> Unit)?) {
    val faint = LocalContentColor.current.copy(alpha = 0.62f)
    val resolvedTitle = note.titleStyle.resolveWith(LocalDefaultTitleStyle.current)
    Column(Modifier.padding(16.dp)) {
        Row(verticalAlignment = Alignment.Top) {
            Text(
                text = note.title.ifBlank { "Untitled" },
                style = MaterialTheme.typography.titleMedium.withResolvedTitleStyle(
                    resolved = resolvedTitle,
                    defaultColor = LocalContentColor.current,
                ),
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
            if (note.isFavorite) {
                Spacer(Modifier.width(6.dp))
                OrbitIcon(OrbitGlyph.Satellite, contentDescription = "Pinned", size = 16.dp, filled = true)
            }
            if (note.isContentHidden) {
                Spacer(Modifier.width(6.dp))
                OrbitIcon(OrbitGlyph.Shield, contentDescription = "Locked", size = 16.dp)
            }
        }

        Spacer(Modifier.height(8.dp))
        when {
            note.isContentHidden -> Text(
                if (note.template == NoteTemplate.AIRLOCK) "Sealed in the airlock" else "Locked — tap to unlock",
                style = MaterialTheme.typography.bodySmall,
                color = faint,
            )
            note.template == NoteTemplate.DRAWING -> InkPreview(note, emptyLabel = "Blank canvas")
            note.template == NoteTemplate.ANNOTATION -> InkPreview(note, emptyLabel = "No document yet")
            note.body.isNotBlank() && note.template == NoteTemplate.CODE -> Surface(
                shape = RoundedCornerShape(10.dp),
                color = LocalContentColor.current.copy(alpha = 0.06f),
                border = BorderStroke(1.dp, LocalContentColor.current.copy(alpha = 0.12f)),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Text(
                    text = remember(note.body) { previewOf(note.body) },
                    style = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace),
                    color = LocalContentColor.current.copy(alpha = 0.86f),
                    maxLines = 6,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                )
            }
            note.body.isNotBlank() -> Text(
                text = remember(note.body) { previewOf(note.body) },
                style = MaterialTheme.typography.bodyMedium,
                color = LocalContentColor.current.copy(alpha = 0.82f),
                maxLines = 6,
                overflow = TextOverflow.Ellipsis,
            )
            else -> Text("Empty orbit", style = MaterialTheme.typography.bodySmall, color = faint)
        }

        Spacer(Modifier.height(12.dp))
        if (note.template == NoteTemplate.CODE) {
            val lang = remember(note.content) { CodeCodec.decode(note.content).language }
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                if (lang != null) {
                    Box(
                        Modifier
                            .size(6.dp)
                            .clip(CircleShape)
                            .background(Color(lang.accentHex)),
                    )
                }
                Text(
                    text = if (lang != null) "${lang.displayName.uppercase()} · CODE" else note.template.displayName.uppercase(),
                    style = MaterialTheme.typography.labelSmall,
                    color = faint,
                )
            }
        } else {
            Text(note.template.displayName.uppercase(), style = MaterialTheme.typography.labelSmall, color = faint)
        }

        if (!note.isContentHidden && note.tags.isNotEmpty()) {
            Spacer(Modifier.height(10.dp))
            Row(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                note.tags.take(3).forEach { tag ->
                    Text(
                        text = "#$tag",
                        style = MaterialTheme.typography.labelSmall,
                        color = LocalContentColor.current,
                        maxLines = 1,
                        modifier = Modifier
                            .clip(CircleShape)
                            .background(LocalContentColor.current.copy(alpha = 0.10f))
                            .then(
                                if (onTagClick != null) {
                                    Modifier.clickable(role = Role.Button, onClickLabel = "Find notes tagged $tag") {
                                        onTagClick(tag)
                                    }
                                } else {
                                    Modifier
                                },
                            )
                            .padding(horizontal = 9.dp, vertical = 5.dp),
                    )
                }
                if (note.tags.size > 3) {
                    Text(
                        text = "+${note.tags.size - 3}",
                        style = MaterialTheme.typography.labelSmall,
                        color = faint,
                    )
                }
            }
        }
    }
}

/**
 * Decrypts and shows the note's ink thumbnail. The variant (light or dark ink) follows the
 * card's text color, so it stays legible on pastel tints too.
 */
@Composable
private fun InkPreview(note: Note, emptyLabel: String) {
    val container = (LocalContext.current.applicationContext as OrbitPadApp).container
    val lightInk = LocalContentColor.current.luminance() > 0.5f
    val name = if (lightInk) DrawingDoc.THUMB_DARK else DrawingDoc.THUMB_LIGHT
    // Kept across edits (keyed by note, not updatedAt) so a refreshed thumbnail swaps in place
    // instead of blinking through the loading state.
    var thumb by remember(note.id, name) { mutableStateOf<Thumb>(Thumb.Loading) }
    LaunchedEffect(note.id, note.updatedAt, name) {
        val loaded = withContext(Dispatchers.IO) {
            container.noteFiles.read(note.id, name)
                ?.let { BitmapFactory.decodeByteArray(it, 0, it.size) }
                ?.asImageBitmap()
        }
        thumb = if (loaded == null) Thumb.Missing else Thumb.Ready(loaded)
    }
    // A fixed preview height means cards don't grow (and reshuffle the grid) as thumbnails
    // finish decoding.
    val previewModifier = Modifier
        .fillMaxWidth()
        .height(ThumbHeight)
    when (val t = thumb) {
        Thumb.Loading -> Spacer(previewModifier)
        Thumb.Missing -> Text(emptyLabel, style = MaterialTheme.typography.bodySmall, color = LocalContentColor.current.copy(alpha = 0.62f))
        is Thumb.Ready -> Image(
            bitmap = t.image,
            contentDescription = "Drawing preview",
            contentScale = ContentScale.Fit,
            modifier = previewModifier,
        )
    }
}

@Composable
private fun PastelPalette(selectedKey: String?, onPick: (String?) -> Unit) {
    Column(Modifier.padding(horizontal = 16.dp, vertical = 8.dp)) {
        Text(
            "Nebula tint",
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Spacer(Modifier.height(10.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Swatch(OrbitTheme.colors.cardDefault, selectedKey == null, "Default") { onPick(null) }
            NebulaPastel.entries.forEach { pastel ->
                Swatch(pastel.color, selectedKey == pastel.key, pastel.label) { onPick(pastel.key) }
            }
        }
    }
}

@Composable
private fun Swatch(color: Color, isSelected: Boolean, label: String, onClick: () -> Unit) {
    val swatchScale by animateFloatAsState(
        targetValue = if (isSelected) 1.12f else 1f,
        animationSpec = OrbitMotion.pop(),
        label = "swatchPop",
    )
    Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier
            .size(30.dp)
            .graphicsLayer {
                scaleX = swatchScale
                scaleY = swatchScale
            }
            .clip(CircleShape)
            .background(color)
            .border(
                width = if (isSelected) 2.dp else 1.dp,
                color = if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline,
                shape = CircleShape,
            )
            .selectable(selected = isSelected, role = Role.RadioButton, onClick = onClick),
    ) {
        OrbitIcon(
            glyph = OrbitGlyph.Check,
            contentDescription = label,
            size = 16.dp,
            tint = if (isSelected) readableContentColor(color) else Color.Transparent,
        )
    }
}

/** Six card lines never need more than this; laying out a whole long note per card was wasted work. */
private const val PREVIEW_CHARS = 700

/** The start of [body] for a card preview, cut without splitting an emoji's surrogate pair. */
internal fun previewOf(body: String): String {
    if (body.length <= PREVIEW_CHARS) return body
    val end = if (body[PREVIEW_CHARS - 1].isHighSurrogate()) PREVIEW_CHARS - 1 else PREVIEW_CHARS
    return body.substring(0, end)
}
