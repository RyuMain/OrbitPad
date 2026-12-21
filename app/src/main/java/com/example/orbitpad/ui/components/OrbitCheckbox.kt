package com.example.orbitpad.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp

/** Thin-line checkbox in OrbitPad's style, with a full 48dp touch target. */
@Composable
fun OrbitCheckbox(
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
    topAligned: Boolean = false,
) {
    val fill by animateColorAsState(if (checked) MaterialTheme.colorScheme.primary else Color.Transparent, label = "checkFill")
    val border = if (checked) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.75f)
    val shape = RoundedCornerShape(6.dp)

    Box(
        contentAlignment = if (topAligned) Alignment.TopCenter else Alignment.Center,
        modifier = modifier
            .size(48.dp)
            .toggleable(value = checked, role = Role.Checkbox, onValueChange = onCheckedChange),
    ) {
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .padding(top = if (topAligned) 2.dp else 0.dp)
                .size(20.dp)
                .clip(shape)
                .background(fill)
                .border(1.5.dp, border, shape),
        ) {
            if (checked) {
                OrbitIcon(OrbitGlyph.Check, contentDescription = null, size = 16.dp, tint = MaterialTheme.colorScheme.onPrimary)
            }
        }
    }
}
