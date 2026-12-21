package com.example.orbitpad.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/**
 * Shared surface styling, so dialogs, floating panels and menus look the same everywhere.
 *
 * In Deep Orbit they lift slightly off the dark background. In Daylight they're clean white
 * with a visible hairline edge and a soft shadow, so they don't melt into the light grey
 * background.
 */
object OrbitSurfaces {
    val DialogShape = RoundedCornerShape(28.dp)
    val PanelShape = RoundedCornerShape(22.dp)
    val ButtonShape = RoundedCornerShape(14.dp)

    @Composable
    @ReadOnlyComposable
    fun isDark(): Boolean = MaterialTheme.colorScheme.background.luminance() < 0.5f

    /** Container for AlertDialogs and full-screen dialog cards. */
    @Composable
    @ReadOnlyComposable
    fun dialogColor(): Color =
        if (isDark()) MaterialTheme.colorScheme.surfaceContainerHigh else MaterialTheme.colorScheme.surfaceContainerLowest

    /** Floating toolbars, pills and tool panels drawn over note content. */
    @Composable
    @ReadOnlyComposable
    fun panelColor(): Color =
        if (isDark()) MaterialTheme.colorScheme.surfaceContainerHigh else MaterialTheme.colorScheme.surfaceContainerLowest

    @Composable
    @ReadOnlyComposable
    fun panelBorder(): BorderStroke = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)

    /** Daylight panels need a little shadow to separate from white paper; dark ones don't. */
    @Composable
    @ReadOnlyComposable
    fun panelShadow(): Dp = if (isDark()) 0.dp else 3.dp

    /** Grouped rows inside a dialog: a soft inset card. */
    @Composable
    @ReadOnlyComposable
    fun insetColor(): Color =
        if (isDark()) MaterialTheme.colorScheme.surfaceContainerHighest.copy(alpha = 0.55f)
        else MaterialTheme.colorScheme.surfaceContainer
}

/** Rounded tinted square holding an icon, used by sidebar rows and dialog titles. */
@Composable
fun OrbitIconTile(
    modifier: Modifier = Modifier,
    size: Dp = 34.dp,
    tint: Color = MaterialTheme.colorScheme.primary,
    content: @Composable () -> Unit,
) {
    Box(
        contentAlignment = Alignment.Center,
        modifier = modifier
            .size(size)
            .clip(RoundedCornerShape(size * 0.32f))
            .background(tint.copy(alpha = 0.12f)),
    ) { content() }
}

/** Dialog title with an icon tile and an optional one-line subtitle. */
@Composable
fun OrbitDialogTitle(
    title: String,
    glyph: OrbitGlyph? = null,
    subtitle: String? = null,
    tint: Color = MaterialTheme.colorScheme.primary,
) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
        if (glyph != null) {
            OrbitIconTile(size = 40.dp, tint = tint) {
                OrbitIcon(glyph, contentDescription = null, size = 20.dp, tint = tint)
            }
        }
        Column(Modifier.weight(1f, fill = false)) {
            Text(title, style = MaterialTheme.typography.titleLarge.copy(letterSpacing = MaterialTheme.typography.titleMedium.letterSpacing))
            if (subtitle != null) {
                Text(
                    subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

/** Tappable choice row (export formats, actions) with an icon tile. */
@Composable
fun OrbitOptionRow(
    glyph: OrbitGlyph,
    title: String,
    onClick: () -> Unit,
    subtitle: String? = null,
    tint: Color = MaterialTheme.colorScheme.primary,
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(14.dp),
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 56.dp)
            .clip(RoundedCornerShape(16.dp))
            .clickable(role = Role.Button, onClick = onClick)
            .padding(horizontal = 10.dp, vertical = 8.dp),
    ) {
        OrbitIconTile(tint = tint) { OrbitIcon(glyph, contentDescription = null, size = 18.dp, tint = tint) }
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.bodyLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
            if (subtitle != null) {
                Text(
                    subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}
