package com.example.orbitpad.ui.editor.flashcards

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.border
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.draw.clip
import coil3.compose.AsyncImage
import com.example.orbitpad.domain.content.AirlockEntryTheme
import com.example.orbitpad.domain.content.FlashCardStyle
import com.example.orbitpad.domain.content.FlashTextSize
import com.example.orbitpad.ui.editor.airlock.EntryCardThemeBackdrop
import com.example.orbitpad.ui.editor.airlock.EntryCardVisualTokens
import com.example.orbitpad.ui.editor.airlock.rememberEntryCardVisualTokens
import com.example.orbitpad.ui.editor.standard.family
import java.io.File

/** Colors a card's content uses: the Airlock card tokens, adjusted for photo backgrounds. */
internal data class FlashCardColors(
    val tokens: EntryCardVisualTokens,
    val hasPhoto: Boolean,
    val text: Color,
    val muted: Color,
    val accent: Color,
)

@Composable
internal fun rememberFlashCardColors(style: FlashCardStyle, isAstronaut: Boolean): FlashCardColors {
    val tokens = rememberEntryCardVisualTokens(
        cardColorArgb = style.backgroundArgb.takeIf { style.photoPath == null },
        cardThemeKey = AirlockEntryTheme.displayKey(style.themeKey, isAstronaut).takeIf { style.photoPath == null },
    )
    val hasPhoto = style.photoPath != null
    val defaultText = if (hasPhoto) Color.White else tokens.onCard
    val text = style.textColorArgb?.let { Color(it.toInt()) } ?: defaultText
    return FlashCardColors(
        tokens = tokens,
        hasPhoto = hasPhoto,
        text = text,
        muted = if (hasPhoto) Color.White.copy(alpha = 0.78f) else tokens.onCardMuted,
        accent = if (hasPhoto) Color.White else tokens.accent,
    )
}

/** Draws a card's background: its photo (dimmed for legible words), app theme, or color. */
@Composable
internal fun BoxScope.FlashCardBackground(style: FlashCardStyle, colors: FlashCardColors) {
    Box(
        Modifier
            .matchParentSize()
            .background(colors.tokens.baseColor),
    )
    val photo = style.photoPath
    if (photo != null) {
        AsyncImage(
            model = File(photo),
            contentDescription = null,
            contentScale = ContentScale.Crop,
            modifier = Modifier.matchParentSize(),
        )
        Box(
            Modifier
                .matchParentSize()
                .background(Color.Black.copy(alpha = 0.38f)),
        )
    } else {
        EntryCardThemeBackdrop(colors.tokens.customTheme)
    }
}

internal fun FlashTextSize.maxSp(large: Boolean): TextUnit = when (this) {
    FlashTextSize.SMALL -> if (large) 28.sp else 18.sp
    FlashTextSize.MEDIUM -> if (large) 40.sp else 24.sp
    FlashTextSize.LARGE -> if (large) 56.sp else 32.sp
}

/**
 * One face of a card, words centered and shrunk to fit. [large] is the full-screen study size;
 * otherwise it's the preview size used in the style dialog.
 */
@Composable
internal fun FlashCardFace(
    style: FlashCardStyle,
    text: String,
    placeholder: String,
    isAstronaut: Boolean,
    modifier: Modifier = Modifier,
    large: Boolean = false,
    sideLabel: String? = null,
    shape: Shape = RoundedCornerShape(if (large) 28.dp else 18.dp),
    contentPadding: Dp = if (large) 32.dp else 18.dp,
) {
    val colors = rememberFlashCardColors(style, isAstronaut)
    Box(
        contentAlignment = Alignment.Center,
        modifier = modifier
            .clip(shape)
            .border(BorderStroke(1.dp, colors.tokens.normalBorder), shape),
    ) {
        FlashCardBackground(style, colors)
        if (sideLabel != null) {
            Text(
                sideLabel,
                style = MaterialTheme.typography.labelMedium,
                color = colors.muted,
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .padding(horizontal = contentPadding * 0.6f, vertical = contentPadding * 0.5f),
            )
        }
        val isEmpty = text.isBlank()
        val maxSize = style.textSize.maxSp(large)
        BasicText(
            text = text.ifBlank { placeholder },
            style = MaterialTheme.typography.headlineSmall.copy(
                color = if (isEmpty) colors.muted.copy(alpha = 0.6f) else colors.text,
                fontFamily = style.font.family(),
                fontWeight = if (style.bold) FontWeight.SemiBold else FontWeight.Normal,
                fontStyle = if (style.italic) FontStyle.Italic else FontStyle.Normal,
                textAlign = TextAlign.Center,
                // Relative, so lines stay evenly spaced at whatever size auto-sizing picks.
                lineHeight = 1.2.em,
            ),
            autoSize = TextAutoSize.StepBased(minFontSize = 12.sp, maxFontSize = maxSize, stepSize = 1.sp),
            modifier = Modifier
                .fillMaxWidth()
                .padding(contentPadding),
        )
    }
}
