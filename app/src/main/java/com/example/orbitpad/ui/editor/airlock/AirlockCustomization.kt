package com.example.orbitpad.ui.editor.airlock

import android.content.res.Configuration
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.ui.draw.rotate
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.DialogProperties
import com.example.orbitpad.domain.content.AirlockEntry
import com.example.orbitpad.ui.editor.TitleTextColors
import com.example.orbitpad.domain.content.AirlockEntryTheme
import com.example.orbitpad.domain.model.HomeWallpaperPreset
import com.example.orbitpad.ui.components.OrbitDialogTitle
import com.example.orbitpad.ui.components.OrbitGlyph
import com.example.orbitpad.ui.components.OrbitIcon
import com.example.orbitpad.ui.components.OrbitSurfaces
import com.example.orbitpad.ui.components.PresetHomeWallpaper
import com.example.orbitpad.ui.ink.ColorWheel
import com.example.orbitpad.ui.ink.GradientSlider
import com.example.orbitpad.ui.theme.AstroDarkMuted
import com.example.orbitpad.ui.theme.AstroDarkSurfaceHighest
import com.example.orbitpad.ui.theme.AstroDarkText
import com.example.orbitpad.ui.theme.AstroGoldPrimary
import com.example.orbitpad.ui.theme.AstroLightGoldPrimary
import com.example.orbitpad.ui.theme.AstroLightMuted
import com.example.orbitpad.ui.theme.AstroLightSurfaceHigh
import com.example.orbitpad.ui.theme.AstroLightText
import com.example.orbitpad.ui.theme.CelestialBlue
import com.example.orbitpad.ui.theme.CelestialMint
import com.example.orbitpad.ui.theme.DeepSpace
import com.example.orbitpad.ui.theme.LunarGreyHigh
import com.example.orbitpad.ui.theme.LunarWhite
import com.example.orbitpad.ui.theme.NebulaPastel
import com.example.orbitpad.ui.theme.OrbitCharcoal
import com.example.orbitpad.ui.theme.OrbitOutlineVariant
import com.example.orbitpad.ui.theme.OrbitPadTheme
import com.example.orbitpad.ui.theme.OrbitSurfaceHighest
import com.example.orbitpad.ui.theme.ProGold
import com.example.orbitpad.ui.theme.Slate
import com.example.orbitpad.ui.theme.SlateMuted
import com.example.orbitpad.ui.theme.StarMuted
import com.example.orbitpad.ui.theme.StarWhite
import com.example.orbitpad.ui.theme.TelemetryBlue
import com.example.orbitpad.ui.theme.TelemetryOutlineVariant
import com.example.orbitpad.ui.theme.orbitExtendedColors
import com.example.orbitpad.ui.theme.orbitGoldGradients
import com.example.orbitpad.ui.theme.readableContentColor
import com.example.orbitpad.ui.theme.vivid
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin
import kotlin.random.Random

internal val SecureDialogProperties = DialogProperties()

/** Curated geometric icons for Airlock entry circle badges. */
enum class AirlockBadgeIcon(val key: String, val label: String, val glyph: OrbitGlyph) {
    LOCK("lock", "Lock", OrbitGlyph.Lock),
    KEY("key", "Key", OrbitGlyph.Key),
    SHIELD("shield", "Shield", OrbitGlyph.Shield),
    GLOBE("globe", "Web", OrbitGlyph.Globe),
    MAIL("mail", "Email", OrbitGlyph.Mail),
    CARD("card", "Card", OrbitGlyph.Card),
    WIFI("wifi", "Wi-Fi", OrbitGlyph.Wifi),
    USER("user", "Account", OrbitGlyph.User),
    PHONE("phone", "Phone", OrbitGlyph.Phone),
    CLOUD("cloud", "Cloud", OrbitGlyph.Cloud),
    TERMINAL("terminal", "Server", OrbitGlyph.Terminal),
    CODE("code", "Code", OrbitGlyph.Code),
    STAR("star", "Star", OrbitGlyph.Star),
    HEART("heart", "Personal", OrbitGlyph.Heart),
    FINGERPRINT("fingerprint", "Bio", OrbitGlyph.Fingerprint),
    SATELLITE("satellite", "Orbit", OrbitGlyph.Satellite),
    HOME("home", "Home", OrbitGlyph.Home),
    CALENDAR("calendar", "Date", OrbitGlyph.Calendar),
    DOC("doc", "Doc", OrbitGlyph.Doc),
    CLOCK("clock", "Timer", OrbitGlyph.Clock),
    ;

    companion object {
        fun fromKey(key: String?): AirlockBadgeIcon? = entries.firstOrNull { it.key == key }
    }
}

@Immutable
internal data class EntryCardVisualTokens(
    val baseColor: Color,
    val onCard: Color,
    val onCardMuted: Color,
    val accent: Color,
    val chipBg: Color,
    val divider: Color,
    val normalBorder: Brush,
    val expandedBorder: Brush,
    val matchedBorder: Brush,
    val currentMatchBorder: Brush,
    val searchHighlight: Color,
    val customTheme: AirlockEntryTheme?,
)

@Composable
internal fun rememberEntryCardVisualTokens(
    cardColorArgb: Long?,
    cardThemeKey: String?,
): EntryCardVisualTokens {
    val scheme = MaterialTheme.colorScheme
    val theme = AirlockEntryTheme.fromKey(cardThemeKey)
    return remember(cardColorArgb, theme, scheme) {
        when {
            theme != null -> when (theme) {
                AirlockEntryTheme.DEEP_ORBIT -> EntryCardVisualTokens(
                    baseColor = OrbitCharcoal,
                    onCard = StarWhite,
                    onCardMuted = StarMuted,
                    accent = CelestialBlue,
                    chipBg = OrbitSurfaceHighest,
                    divider = OrbitOutlineVariant.copy(alpha = 0.7f),
                    normalBorder = Brush.linearGradient(listOf(OrbitOutlineVariant, OrbitOutlineVariant)),
                    expandedBorder = Brush.linearGradient(listOf(CelestialBlue.copy(alpha = 0.5f), CelestialBlue.copy(alpha = 0.3f))),
                    matchedBorder = Brush.linearGradient(listOf(CelestialBlue.copy(alpha = 0.65f), CelestialBlue.copy(alpha = 0.65f))),
                    currentMatchBorder = Brush.linearGradient(listOf(CelestialBlue, CelestialBlue)),
                    searchHighlight = CelestialBlue.copy(alpha = 0.30f),
                    customTheme = theme,
                )
                AirlockEntryTheme.DAYLIGHT -> EntryCardVisualTokens(
                    baseColor = LunarWhite,
                    onCard = Slate,
                    onCardMuted = SlateMuted,
                    accent = TelemetryBlue,
                    chipBg = LunarGreyHigh,
                    divider = TelemetryOutlineVariant.copy(alpha = 0.7f),
                    normalBorder = Brush.linearGradient(listOf(TelemetryOutlineVariant, TelemetryOutlineVariant)),
                    expandedBorder = Brush.linearGradient(listOf(TelemetryBlue.copy(alpha = 0.45f), TelemetryBlue.copy(alpha = 0.3f))),
                    matchedBorder = Brush.linearGradient(listOf(TelemetryBlue.copy(alpha = 0.65f), TelemetryBlue.copy(alpha = 0.65f))),
                    currentMatchBorder = Brush.linearGradient(listOf(TelemetryBlue, TelemetryBlue)),
                    searchHighlight = TelemetryBlue.copy(alpha = 0.24f),
                    customTheme = theme,
                )
                AirlockEntryTheme.ASTRONAUT_DARK -> {
                    val gold = orbitGoldGradients(darkTheme = true, astronautTheme = true)!!
                    EntryCardVisualTokens(
                        baseColor = Color.Transparent,
                        onCard = AstroDarkText,
                        onCardMuted = AstroDarkMuted,
                        accent = AstroGoldPrimary,
                        chipBg = AstroDarkSurfaceHighest,
                        divider = AstroGoldPrimary.copy(alpha = 0.22f),
                        normalBorder = Brush.linearGradient(gold.cardBorderColors),
                        expandedBorder = Brush.linearGradient(listOf(AstroGoldPrimary.copy(alpha = 0.65f), gold.cardBorderColors.last())),
                        matchedBorder = Brush.linearGradient(listOf(AstroGoldPrimary.copy(alpha = 0.8f), AstroGoldPrimary.copy(alpha = 0.5f))),
                        currentMatchBorder = Brush.linearGradient(listOf(AstroGoldPrimary, AstroGoldPrimary)),
                        searchHighlight = AstroGoldPrimary.copy(alpha = 0.28f),
                        customTheme = theme,
                    )
                }
                AirlockEntryTheme.ASTRONAUT_LIGHT -> {
                    val gold = orbitGoldGradients(darkTheme = false, astronautTheme = true)!!
                    EntryCardVisualTokens(
                        baseColor = Color.Transparent,
                        onCard = AstroLightText,
                        onCardMuted = AstroLightMuted,
                        accent = AstroLightGoldPrimary,
                        chipBg = AstroLightSurfaceHigh,
                        divider = AstroLightGoldPrimary.copy(alpha = 0.20f),
                        normalBorder = Brush.linearGradient(gold.cardBorderColors),
                        expandedBorder = Brush.linearGradient(listOf(AstroLightGoldPrimary.copy(alpha = 0.55f), gold.cardBorderColors.last())),
                        matchedBorder = Brush.linearGradient(listOf(AstroLightGoldPrimary.copy(alpha = 0.75f), AstroLightGoldPrimary.copy(alpha = 0.45f))),
                        currentMatchBorder = Brush.linearGradient(listOf(AstroLightGoldPrimary, AstroLightGoldPrimary)),
                        searchHighlight = AstroLightGoldPrimary.copy(alpha = 0.24f),
                        customTheme = theme,
                    )
                }
                AirlockEntryTheme.NEBULA -> cosmicTokens(theme, CelestialBlue)
                AirlockEntryTheme.AURORA -> cosmicTokens(theme, CelestialMint)
                AirlockEntryTheme.CORONA -> cosmicTokens(theme, ProGold)
            }
            cardColorArgb != null -> {
                val bg = Color(cardColorArgb.toInt())
                val fg = readableContentColor(bg)
                val isLight = bg.luminance() > 0.4f
                EntryCardVisualTokens(
                    baseColor = bg,
                    onCard = fg,
                    onCardMuted = fg.copy(alpha = 0.72f),
                    accent = fg,
                    chipBg = fg.copy(alpha = if (isLight) 0.11f else 0.16f),
                    divider = fg.copy(alpha = 0.20f),
                    normalBorder = Brush.linearGradient(listOf(fg.copy(alpha = 0.20f), fg.copy(alpha = 0.20f))),
                    expandedBorder = Brush.linearGradient(listOf(fg.copy(alpha = 0.48f), fg.copy(alpha = 0.48f))),
                    matchedBorder = Brush.linearGradient(listOf(fg.copy(alpha = 0.72f), fg.copy(alpha = 0.72f))),
                    currentMatchBorder = Brush.linearGradient(listOf(fg, fg)),
                    searchHighlight = if (isLight) Color.Black.copy(alpha = 0.15f) else Color.White.copy(alpha = 0.24f),
                    customTheme = null,
                )
            }
            else -> {
                // Already the vivid editor accent (see VividEditorTheme).
                val primary = scheme.primary
                val outline = scheme.outlineVariant
                EntryCardVisualTokens(
                    baseColor = scheme.surfaceContainerLow,
                    onCard = scheme.onSurface,
                    onCardMuted = scheme.onSurfaceVariant,
                    accent = primary,
                    // Accent-tinted chips read as tappable and give the card some colour.
                    chipBg = primary.copy(alpha = 0.18f),
                    divider = outline.copy(alpha = 0.55f),
                    normalBorder = Brush.linearGradient(listOf(outline, outline)),
                    expandedBorder = Brush.linearGradient(listOf(primary.copy(alpha = 0.7f), primary.copy(alpha = 0.3f))),
                    matchedBorder = Brush.linearGradient(listOf(primary.copy(alpha = 0.6f), primary.copy(alpha = 0.6f))),
                    currentMatchBorder = Brush.linearGradient(listOf(primary, primary)),
                    searchHighlight = primary.copy(alpha = 0.28f),
                    customTheme = null,
                )
            }
        }
    }
}


private fun cosmicTokens(theme: AirlockEntryTheme, accent: Color): EntryCardVisualTokens {
    val borderTint = Color.White.copy(alpha = 0.22f)
    return EntryCardVisualTokens(
        baseColor = DeepSpace,
        onCard = StarWhite,
        onCardMuted = StarWhite.copy(alpha = 0.76f),
        accent = accent,
        chipBg = Color.White.copy(alpha = 0.16f),
        divider = Color.White.copy(alpha = 0.20f),
        normalBorder = Brush.linearGradient(listOf(borderTint, borderTint)),
        expandedBorder = Brush.linearGradient(listOf(accent.copy(alpha = 0.65f), borderTint)),
        matchedBorder = Brush.linearGradient(listOf(accent.copy(alpha = 0.8f), accent.copy(alpha = 0.55f))),
        currentMatchBorder = Brush.linearGradient(listOf(accent, accent)),
        searchHighlight = accent.copy(alpha = 0.32f),
        customTheme = theme,
    )
}

@Composable
internal fun BoxScope.EntryCardThemeBackdrop(theme: AirlockEntryTheme?) {
    when (theme) {
        null -> Unit
        AirlockEntryTheme.DEEP_ORBIT -> CardOrbitalDecor(darkTheme = true, astronautTheme = false)
        AirlockEntryTheme.DAYLIGHT -> CardOrbitalDecor(darkTheme = false, astronautTheme = false)
        AirlockEntryTheme.ASTRONAUT_DARK -> CardOrbitalDecor(darkTheme = true, astronautTheme = true)
        AirlockEntryTheme.ASTRONAUT_LIGHT -> CardOrbitalDecor(darkTheme = false, astronautTheme = true)
        AirlockEntryTheme.NEBULA -> CosmicCardBackdrop(HomeWallpaperPreset.NEBULA)
        AirlockEntryTheme.AURORA -> CosmicCardBackdrop(HomeWallpaperPreset.AURORA)
        AirlockEntryTheme.CORONA -> CosmicCardBackdrop(HomeWallpaperPreset.CORONA)
    }
}

@Composable
private fun BoxScope.CosmicCardBackdrop(preset: HomeWallpaperPreset) {
    // Cosmic entry cards always use light-on-dark tokens, so keep the dark art in both themes.
    PresetHomeWallpaper(preset = preset, modifier = Modifier.matchParentSize(), light = false)
    Box(
        Modifier
            .matchParentSize()
            .background(DeepSpace.copy(alpha = 0.24f)),
    )
}

@Composable
private fun BoxScope.CardOrbitalDecor(darkTheme: Boolean, astronautTheme: Boolean) {
    val colors = remember(darkTheme, astronautTheme) { orbitExtendedColors(darkTheme, astronautTheme) }
    val gold = remember(darkTheme, astronautTheme) { orbitGoldGradients(darkTheme, astronautTheme) }
    val stars = remember(darkTheme, astronautTheme) {
        val random = Random(if (darkTheme) 17 else 29)
        List(16) { Triple(random.nextFloat(), random.nextFloat(), 0.35f + random.nextFloat() * 0.5f) }
    }
    Canvas(Modifier.matchParentSize()) {
        if (gold != null) {
            drawRect(
                brush = Brush.linearGradient(
                    colors = gold.cardColors,
                    start = Offset.Zero,
                    end = Offset(size.width, size.height),
                ),
            )
        } else {
            drawRect(if (darkTheme) OrbitCharcoal else LunarWhite)
        }
        stars.forEach { star ->
            drawCircle(
                color = colors.starDot,
                radius = 0.85.dp.toPx(),
                center = Offset(star.first * size.width, star.second * size.height),
                alpha = star.third,
            )
        }
        val pivot = Offset(size.width * 0.96f, -size.height * 0.1f)
        val rx = size.width * 0.55f
        val ry = rx * 0.45f
        rotate(-18f, pivot = pivot) {
            drawOval(
                color = colors.orbitLine.copy(alpha = (colors.orbitLine.alpha * 1.4f).coerceAtMost(0.24f)),
                topLeft = Offset(pivot.x - rx, pivot.y - ry),
                size = Size(rx * 2f, ry * 2f),
                style = Stroke(width = 1.dp.toPx()),
            )
        }
        colors.sun?.let { sun ->
            val sunCenter = Offset(size.width - 8.dp.toPx(), size.height + 6.dp.toPx())
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(sun.copy(alpha = 0.24f), Color.Transparent),
                    center = sunCenter,
                    radius = 52.dp.toPx(),
                ),
                radius = 52.dp.toPx(),
                center = sunCenter,
            )
            val inner = 16.dp.toPx()
            val outer = 22.dp.toPx()
            for (deg in 200..255 step 18) {
                val rad = Math.toRadians(deg.toDouble())
                val dir = Offset(cos(rad).toFloat(), sin(rad).toFloat())
                drawLine(
                    color = sun.copy(alpha = 0.38f),
                    start = sunCenter + dir * inner,
                    end = sunCenter + dir * outer,
                    strokeWidth = 1.2.dp.toPx(),
                    cap = StrokeCap.Round,
                )
            }
        }
    }
}

@Composable
internal fun EntryBadge(
    label: String,
    badgeColorArgb: Long?,
    badgeIconKey: String?,
    accentColor: Color,
    size: Dp = 32.dp,
    onClick: (() -> Unit)? = null,
) {
    val customColor = badgeColorArgb?.let { Color(it.toInt()) }
    val fgColor = if (customColor != null) readableContentColor(customColor) else accentColor
    // Custom badges get a soft top-left sheen so the colour reads as a glossy, vivid chip.
    val background = if (customColor != null) {
        val vivid = customColor.vivid(saturationBoost = 1.12f)
        Brush.linearGradient(listOf(lerp(vivid, Color.White, 0.18f), vivid))
    } else {
        Brush.linearGradient(listOf(accentColor.copy(alpha = 0.30f), accentColor.copy(alpha = 0.16f)))
    }
    val badgeIcon = AirlockBadgeIcon.fromKey(badgeIconKey)
    val letter = label.trim().firstOrNull { it.isLetterOrDigit() }?.uppercaseChar()?.toString() ?: "•"
    val border = if (customColor != null) Color.White.copy(alpha = 0.22f) else accentColor.copy(alpha = 0.35f)

    val clickableModifier = if (onClick != null) {
        Modifier.clickable(
            onClickLabel = "Customize badge color and icon",
            role = Role.Button,
            onClick = onClick,
        )
    } else {
        Modifier
    }

    Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier
            .size(size)
            .clip(CircleShape)
            .background(background)
            .border(1.dp, border, CircleShape)
            .then(clickableModifier),
    ) {
        if (badgeIcon != null) {
            OrbitIcon(
                glyph = badgeIcon.glyph,
                contentDescription = badgeIcon.label,
                size = size * 0.54f,
                tint = fgColor,
            )
        } else {
            Text(
                text = letter,
                style = if (size >= 40.dp) MaterialTheme.typography.titleMedium else MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.SemiBold,
                color = fgColor,
            )
        }
    }
}

internal val BadgeQuickColors: List<Pair<String, Color>> = listOf(
    "Celestial Blue" to Color(0xFF3D6FFF),
    "Nebula Violet" to Color(0xFF8B55F5),
    "Aurora Mint" to Color(0xFF14C08F),
    "Solar Gold" to Color(0xFFF5AD1F),
    "Comet Orange" to Color(0xFFFF7A2E),
    "Coral Red" to Color(0xFFF2475A),
    "Rose Pink" to Color(0xFFF0549F),
    "Sky Cyan" to Color(0xFF14ACE6),
    "Meteor Lime" to Color(0xFF7CC63A),
    "Obsidian" to Color(0xFF232938),
)

internal val CardQuickColors: List<Pair<String, Color>> = listOf(
    NebulaPastel.Lavender.label to NebulaPastel.Lavender.color,
    NebulaPastel.Mint.label to NebulaPastel.Mint.color,
    NebulaPastel.Peach.label to NebulaPastel.Peach.color,
    NebulaPastel.Sky.label to NebulaPastel.Sky.color,
    NebulaPastel.Rose.label to NebulaPastel.Rose.color,
    "Midnight Indigo" to Color(0xFF1F2747),
    "Deep Emerald" to Color(0xFF163830),
    "Crimson Velvet" to Color(0xFF471E2A),
    "Warm Amber" to Color(0xFF4A3316),
)

/** Sections of the combined entry menu. */
internal enum class EntryStudioTab(val label: String) { TITLE("Title"), ICON("Icon"), THEME("Theme") }

/** Name text color: the custom color, else the card's normal (or muted, when unnamed) text color. */
internal fun AirlockEntryState.nameColor(tokens: EntryCardVisualTokens): Color = when {
    label.isBlank() -> tokens.onCardMuted
    nameColorArgb != null -> Color(nameColorArgb!!.toInt())
    else -> tokens.onCard
}

internal val AirlockEntryState.nameWeight: FontWeight get() = if (nameBold) FontWeight.SemiBold else FontWeight.Normal
internal val AirlockEntryState.nameFontStyle: FontStyle get() = if (nameItalic) FontStyle.Italic else FontStyle.Normal

/**
 * The one place to customize an Airlock box: its **title** (name + name style), its **icon**
 * (badge color + glyph) and its **theme** (card color or app theme), with a live preview of the
 * card on top. Opened from the pen between Delete and Done, or by long-pressing the box.
 * Every change applies immediately; Reset clears the open tab's styling only.
 */
@Composable
internal fun AirlockEntryStudioDialog(
    entry: AirlockEntryState,
    initialTab: EntryStudioTab,
    onRename: (String) -> Unit,
    onNameStyle: (colorArgb: Long?, bold: Boolean, italic: Boolean) -> Unit,
    onBadge: (colorArgb: Long?, iconKey: String?) -> Unit,
    onAppearance: (cardColorArgb: Long?, cardThemeKey: String?) -> Unit,
    onDismiss: () -> Unit,
    onSelect: () -> Unit = {},
    onToggleImportant: () -> Unit = {},
    onMove: (delta: Int) -> Unit = {},
    isAstronaut: Boolean = false,
) {
    var tab by rememberSaveable { mutableStateOf(initialTab) }
    var badgeSubTab by rememberSaveable { mutableIntStateOf(0) }
    var themeSubTab by rememberSaveable { mutableIntStateOf(if (entry.cardThemeKey != null) 1 else 0) }
    val previewTokens = rememberEntryCardVisualTokens(
        entry.cardColorArgb,
        AirlockEntryTheme.displayKey(entry.cardThemeKey, isAstronaut),
    )

    val tabHasCustom = when (tab) {
        EntryStudioTab.TITLE -> entry.nameColorArgb != null || !entry.nameBold || entry.nameItalic
        EntryStudioTab.ICON -> entry.badgeColorArgb != null || entry.badgeIconKey != null
        EntryStudioTab.THEME -> entry.cardColorArgb != null || entry.cardThemeKey != null
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        properties = SecureDialogProperties,
        containerColor = OrbitSurfaces.dialogColor(),
        title = {
            OrbitDialogTitle(
                title = "Customize entry",
                glyph = OrbitGlyph.Edit,
                subtitle = entry.label.ifBlank { "Untitled entry" },
            )
        },
        text = {
            Column(
                verticalArrangement = Arrangement.spacedBy(12.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
            ) {
                EntryStudioPreview(entry, previewTokens)

                SegmentedTabRow(
                    labels = EntryStudioTab.entries.map { it.label },
                    selectedIndex = tab.ordinal,
                    onSelect = { tab = EntryStudioTab.entries[it] },
                )

                when (tab) {
                    EntryStudioTab.TITLE -> {
                        OutlinedTextField(
                            value = entry.label,
                            onValueChange = onRename,
                            label = { Text("Name") },
                            placeholder = { Text("e.g. PayPal") },
                            singleLine = true,
                            shape = RoundedCornerShape(14.dp),
                            keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Words),
                            modifier = Modifier.fillMaxWidth(),
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                            NameStyleToggle(
                                label = "Bold",
                                selected = entry.nameBold,
                                fontWeight = FontWeight.Bold,
                                onClick = { onNameStyle(entry.nameColorArgb, !entry.nameBold, entry.nameItalic) },
                                modifier = Modifier.weight(1f),
                            )
                            NameStyleToggle(
                                label = "Italic",
                                selected = entry.nameItalic,
                                fontStyle = FontStyle.Italic,
                                onClick = { onNameStyle(entry.nameColorArgb, entry.nameBold, !entry.nameItalic) },
                                modifier = Modifier.weight(1f),
                            )
                            NameStyleToggle(
                                icon = OrbitGlyph.Star,
                                iconTint = if (entry.isImportant) Color(0xFFFFB800) else null,
                                selected = entry.isImportant,
                                onClick = onToggleImportant,
                                modifier = Modifier.weight(1f),
                            )
                        }
                        AirlockColorWheelPanel(
                            selectedArgb = entry.nameColorArgb,
                            presets = TitleTextColors,
                            defaultSubtitle = "Card text color",
                            onPick = { color -> onNameStyle(color?.toArgb()?.toLong(), entry.nameBold, entry.nameItalic) },
                        )
                    }
                    EntryStudioTab.ICON -> {
                        SegmentedTabRow(
                            labels = listOf("Color wheel", "Custom icon"),
                            selectedIndex = badgeSubTab,
                            onSelect = { badgeSubTab = it },
                        )
                        if (badgeSubTab == 0) {
                            AirlockColorWheelPanel(
                                selectedArgb = entry.badgeColorArgb,
                                presets = BadgeQuickColors,
                                defaultSubtitle = "Theme accent",
                                onPick = { color -> onBadge(color?.toArgb()?.toLong(), entry.badgeIconKey) },
                            )
                        } else {
                            BadgeIconPickerGrid(
                                selectedIconKey = entry.badgeIconKey,
                                badgeColorArgb = entry.badgeColorArgb,
                                entryLabel = entry.label,
                                onSelect = { nextKey -> onBadge(entry.badgeColorArgb, nextKey) },
                            )
                        }
                    }
                    EntryStudioTab.THEME -> {
                        SegmentedTabRow(
                            labels = listOf("Entry color", "App themes"),
                            selectedIndex = themeSubTab,
                            onSelect = { themeSubTab = it },
                        )
                        if (themeSubTab == 0) {
                            AirlockColorWheelPanel(
                                selectedArgb = entry.cardColorArgb,
                                presets = CardQuickColors,
                                defaultSubtitle = "Default card",
                                onPick = { color -> onAppearance(color?.toArgb()?.toLong(), null) },
                            )
                        } else {
                            EntryThemePickerGrid(
                                selectedThemeKey = entry.cardThemeKey,
                                hasSolidColor = entry.cardColorArgb != null,
                                isAstronaut = isAstronaut,
                                onSelectTheme = { theme -> onAppearance(null, theme?.key) },
                            )
                        }
                    }
                }

                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                    OutlinedButton(
                        onClick = { onMove(-1) },
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.weight(1f),
                    ) {
                        OrbitIcon(OrbitGlyph.Chevron, contentDescription = "Move up", size = 14.dp, modifier = Modifier.rotate(180f))
                        Text(" Move up")
                    }
                    OutlinedButton(
                        onClick = { onMove(1) },
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.weight(1f),
                    ) {
                        OrbitIcon(OrbitGlyph.Chevron, contentDescription = "Move down", size = 14.dp)
                        Text(" Move down")
                    }
                }
                Surface(
                    onClick = onSelect,
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.6f),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.Center,
                            modifier = Modifier.padding(vertical = 10.dp),
                        ) {
                            OrbitIcon(OrbitGlyph.ListCheck, contentDescription = null, size = 16.dp, tint = MaterialTheme.colorScheme.primary)
                            Spacer(Modifier.width(8.dp))
                            Text(
                                "Select entries",
                                style = MaterialTheme.typography.labelLarge,
                                color = MaterialTheme.colorScheme.primary,
                            )
                        }
                    }
                }
            },
        dismissButton = if (tabHasCustom) {
            {
                TextButton(onClick = {
                    when (tab) {
                        EntryStudioTab.TITLE -> onNameStyle(null, true, false)
                        EntryStudioTab.ICON -> onBadge(null, null)
                        EntryStudioTab.THEME -> onAppearance(null, null)
                    }
                }) { Text("Reset ${tab.label.lowercase()}") }
            }
        } else null,
        confirmButton = {
            TextButton(onClick = onDismiss) { Text("Done") }
        },
    )
}

/** Live card preview: exactly how the box will look with the current title, icon and theme. */
@Composable
private fun EntryStudioPreview(entry: AirlockEntryState, tokens: EntryCardVisualTokens) {
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = tokens.baseColor,
        border = BorderStroke(1.dp, tokens.normalBorder),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Box(Modifier.fillMaxWidth()) {
            EntryCardThemeBackdrop(tokens.customTheme)
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 10.dp, vertical = 8.dp),
            ) {
                EntryBadge(
                    label = entry.label,
                    badgeColorArgb = entry.badgeColorArgb,
                    badgeIconKey = entry.badgeIconKey,
                    accentColor = tokens.accent,
                    size = 34.dp,
                )
                Column(
                    Modifier
                        .weight(1f)
                        .padding(horizontal = 10.dp),
                ) {
                    Text(
                        entry.label.ifBlank { "Untitled" },
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = entry.nameWeight,
                        fontStyle = entry.nameFontStyle,
                        color = entry.nameColor(tokens),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        entry.username.ifBlank { "username@orbit.app" },
                        style = MaterialTheme.typography.bodySmall,
                        color = tokens.onCardMuted,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(50))
                        .background(tokens.chipBg)
                        .padding(horizontal = 8.dp, vertical = 4.dp),
                ) {
                    Text("Pass", style = MaterialTheme.typography.labelSmall, color = tokens.onCard)
                }
            }
        }
    }
}

@Composable
internal fun NameStyleToggle(
    label: String = "",
    icon: OrbitGlyph? = null,
    iconTint: Color? = null,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    fontWeight: FontWeight? = null,
    fontStyle: FontStyle? = null,
) {
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = if (selected) MaterialTheme.colorScheme.primaryContainer else OrbitSurfaces.insetColor(),
        border = BorderStroke(
            1.dp,
            if (selected) MaterialTheme.colorScheme.primary.copy(alpha = 0.6f) else MaterialTheme.colorScheme.outlineVariant,
        ),
        modifier = modifier
            .clip(RoundedCornerShape(12.dp))
            .toggleable(value = selected, role = Role.Switch, onValueChange = { onClick() }),
    ) {
        Box(contentAlignment = Alignment.Center, modifier = Modifier.padding(vertical = 10.dp)) {
            if (icon != null) {
                OrbitIcon(
                    glyph = icon,
                    contentDescription = label.ifEmpty { "Toggle" },
                    size = 18.dp,
                    tint = iconTint ?: if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                )
            } else {
                Text(
                    label,
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = fontWeight,
                    fontStyle = fontStyle,
                    color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

@Composable
internal fun SegmentedTabRow(
    labels: List<String>,
    selectedIndex: Int,
    onSelect: (Int) -> Unit,
) {
    Row(
        horizontalArrangement = Arrangement.spacedBy(4.dp),
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(OrbitSurfaces.insetColor())
            .padding(4.dp),
    ) {
        labels.forEachIndexed { idx, label ->
            val active = selectedIndex == idx
            Surface(
                onClick = { onSelect(idx) },
                shape = RoundedCornerShape(10.dp),
                color = if (active) OrbitSurfaces.dialogColor() else Color.Transparent,
                border = if (active) BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant) else null,
                modifier = Modifier
                    .weight(1f)
                    .semantics { selected = active },
            ) {
                Box(contentAlignment = Alignment.Center, modifier = Modifier.padding(vertical = 8.dp)) {
                    Text(
                        text = label,
                        style = MaterialTheme.typography.labelLarge,
                        color = if (active) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
    }
}

@Composable
internal fun AirlockColorWheelPanel(
    selectedArgb: Long?,
    presets: List<Pair<String, Color>>,
    defaultSubtitle: String,
    onPick: (Color?) -> Unit,
) {
    var hue by remember { mutableFloatStateOf(225f) }
    var saturation by remember { mutableFloatStateOf(0.65f) }
    var brightness by remember { mutableFloatStateOf(1f) }

    LaunchedEffect(selectedArgb) {
        if (selectedArgb == null) return@LaunchedEffect
        val current = Color.hsv(hue, saturation, brightness)
        if (!approxSameColor(current, Color(selectedArgb.toInt()))) {
            val hsv = FloatArray(3)
            android.graphics.Color.colorToHSV(selectedArgb.toInt(), hsv)
            if (hsv[1] > 0.001f && hsv[2] > 0.001f) hue = hsv[0]
            if (hsv[2] > 0.001f) saturation = hsv[1]
            brightness = hsv[2]
        }
    }

    val activeColor = selectedArgb?.let { Color(it.toInt()) }
    val thumbColor = activeColor ?: MaterialTheme.colorScheme.onSurface

    Column(verticalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
            ColorWheel(
                hue = hue,
                saturation = if (selectedArgb == null) 0f else saturation,
                brightness = if (selectedArgb == null) 1f else brightness,
                onChange = { h, s ->
                    hue = ((h % 360f) + 360f) % 360f
                    saturation = s.coerceIn(0f, 1f)
                    onPick(Color.hsv(hue, saturation, brightness))
                },
                modifier = Modifier.size(134.dp),
            )
            Spacer(Modifier.width(14.dp))
            Column(verticalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.weight(1f)) {
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .size(42.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(activeColor ?: Color.Transparent)
                        .border(1.dp, MaterialTheme.colorScheme.outline, RoundedCornerShape(12.dp)),
                ) {
                    if (activeColor == null) {
                        OrbitIcon(OrbitGlyph.Close, contentDescription = null, size = 18.dp)
                    }
                }
                Text(
                    if (selectedArgb == null) "Default" else "#%06X".format(selectedArgb.toInt() and 0xFFFFFF),
                    style = MaterialTheme.typography.labelLarge,
                )
                Text(
                    if (selectedArgb == null) defaultSubtitle else "Custom color",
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
                        "Default",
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
                    onPick(Color.hsv(hue, saturation, brightness))
                },
            )
        }

        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(
                "Quick colors",
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Row(
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier.horizontalScroll(rememberScrollState()),
            ) {
                presets.forEach { (name, color) ->
                    val isSelected = activeColor != null && approxSameColor(activeColor, color)
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier
                            .size(30.dp)
                            .clip(CircleShape)
                            .background(color)
                            .border(
                                width = if (isSelected) 2.dp else 1.dp,
                                color = if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline,
                                shape = CircleShape,
                            )
                            .selectable(selected = isSelected, role = Role.RadioButton) {
                                val hsv = FloatArray(3)
                                android.graphics.Color.colorToHSV(color.toArgb(), hsv)
                                if (hsv[1] > 0.001f && hsv[2] > 0.001f) hue = hsv[0]
                                if (hsv[2] > 0.001f) saturation = hsv[1]
                                brightness = hsv[2]
                                onPick(color)
                            }
                            .semantics { contentDescription = name },
                    ) {
                        if (isSelected) {
                            OrbitIcon(
                                glyph = OrbitGlyph.Check,
                                contentDescription = null,
                                size = 14.dp,
                                tint = readableContentColor(color),
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun BadgeIconPickerGrid(
    selectedIconKey: String?,
    badgeColorArgb: Long?,
    entryLabel: String,
    onSelect: (String?) -> Unit,
) {
    val letter = entryLabel.trim().firstOrNull { it.isLetterOrDigit() }?.uppercaseChar()?.toString() ?: "•"
    val previewAccent = badgeColorArgb?.let { Color(it.toInt()) } ?: MaterialTheme.colorScheme.primary
    val isDefault = selectedIconKey == null

    Column(verticalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
        Surface(
            onClick = { onSelect(null) },
            shape = RoundedCornerShape(12.dp),
            color = if (isDefault) MaterialTheme.colorScheme.primary.copy(alpha = 0.14f) else OrbitSurfaces.insetColor(),
            border = BorderStroke(
                width = if (isDefault) 1.5.dp else 1.dp,
                color = if (isDefault) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant,
            ),
            modifier = Modifier
                .fillMaxWidth()
                .semantics { selected = isDefault },
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
            ) {
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .size(28.dp)
                        .clip(CircleShape)
                        .background(previewAccent.copy(alpha = 0.18f)),
                ) {
                    Text(letter, style = MaterialTheme.typography.labelLarge, color = previewAccent)
                }
                Text(
                    "Initial letter ($letter)",
                    style = MaterialTheme.typography.labelLarge,
                    modifier = Modifier.weight(1f),
                )
                if (isDefault) {
                    OrbitIcon(
                        OrbitGlyph.Check,
                        contentDescription = "Selected",
                        size = 16.dp,
                        tint = MaterialTheme.colorScheme.primary,
                    )
                }
            }
        }

        AirlockBadgeIcon.entries.chunked(4).forEach { rowItems ->
            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.fillMaxWidth(),
            ) {
                rowItems.forEach { item ->
                    val isSelected = selectedIconKey == item.key
                    Surface(
                        onClick = { onSelect(item.key) },
                        shape = RoundedCornerShape(12.dp),
                        color = if (isSelected) {
                            MaterialTheme.colorScheme.primary.copy(alpha = 0.14f)
                        } else {
                            OrbitSurfaces.insetColor()
                        },
                        border = BorderStroke(
                            width = if (isSelected) 1.5.dp else 1.dp,
                            color = if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant,
                        ),
                        modifier = Modifier
                            .weight(1f)
                            .semantics { selected = isSelected },
                    ) {
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(4.dp),
                            modifier = Modifier.padding(vertical = 8.dp, horizontal = 4.dp),
                        ) {
                            OrbitIcon(
                                glyph = item.glyph,
                                contentDescription = item.label,
                                size = 19.dp,
                                tint = if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
                            )
                            Text(
                                text = item.label,
                                style = MaterialTheme.typography.labelSmall,
                                color = if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                textAlign = TextAlign.Center,
                            )
                        }
                    }
                }
                repeat(4 - rowItems.size) {
                    Spacer(Modifier.weight(1f))
                }
            }
        }
    }
}

@Composable
internal fun EntryThemePickerGrid(
    selectedThemeKey: String?,
    hasSolidColor: Boolean,
    isAstronaut: Boolean,
    onSelectTheme: (AirlockEntryTheme?) -> Unit,
) {
    // Secret: the gold themes aren't listed at all until the Konami code unlocks them.
    val options: List<AirlockEntryTheme?> =
        listOf(null) + AirlockEntryTheme.entries.filter { isAstronaut || !it.astronautOnly }
    Column(verticalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
        options.chunked(2).forEach { pair ->
            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.fillMaxWidth(),
            ) {
                pair.forEach { theme ->
                    val isSelected = if (theme == null) {
                        selectedThemeKey == null && !hasSolidColor
                    } else {
                        selectedThemeKey == theme.key
                    }
                    ThemeOptionTile(
                        theme = theme,
                        selected = isSelected,
                        onClick = { onSelectTheme(theme) },
                        modifier = Modifier.weight(1f),
                    )
                }
                if (pair.size == 1) Spacer(Modifier.weight(1f))
            }
        }
    }
}

@Composable
private fun ThemeOptionTile(
    theme: AirlockEntryTheme?,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val label = theme?.label ?: "Default"
    val subtitle = theme?.subtitle ?: "Follows app theme"
    val tokens = rememberEntryCardVisualTokens(
        cardColorArgb = null,
        cardThemeKey = theme?.key,
    )
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(14.dp),
        color = tokens.baseColor,
        border = BorderStroke(
            width = if (selected) 2.dp else 1.dp,
            color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant,
        ),
        modifier = modifier
            .heightIn(min = 56.dp)
            .semantics { this.selected = selected },
    ) {
        Box(Modifier.fillMaxWidth()) {
            Box(Modifier.matchParentSize()) {
                EntryCardThemeBackdrop(theme)
            }
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 10.dp, vertical = 9.dp),
            ) {
                Column(Modifier.weight(1f)) {
                    Text(
                        text = label,
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.SemiBold,
                        color = tokens.onCard,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        text = subtitle,
                        style = MaterialTheme.typography.labelSmall,
                        color = tokens.onCardMuted,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                if (selected) {
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier
                            .size(18.dp)
                            .clip(CircleShape)
                            .background(MaterialTheme.colorScheme.primary),
                    ) {
                        OrbitIcon(
                            glyph = OrbitGlyph.Check,
                            contentDescription = "Selected",
                            size = 11.dp,
                            tint = MaterialTheme.colorScheme.onPrimary,
                        )
                    }
                }
            }
        }
    }
}

private fun approxSameColor(a: Color, b: Color): Boolean =
    abs(a.red - b.red) < 0.01f &&
        abs(a.green - b.green) < 0.01f &&
        abs(a.blue - b.blue) < 0.01f

// ── Previews ─────────────────────────────────────────────────────────────────

@Preview(name = "Airlock Customize Entry · Dark", uiMode = Configuration.UI_MODE_NIGHT_YES)
@Preview(name = "Airlock Customize Entry · Light", uiMode = Configuration.UI_MODE_NIGHT_NO)
@Composable
private fun PreviewAirlockEntryStudioDialog() {
    val dark = androidx.compose.foundation.isSystemInDarkTheme()
    val sample = remember {
        AirlockEntryState(
            AirlockEntry(
                label = "Orbital Bank",
                username = "alex@orbitpad.app",
                secret = "hunter2",
                badgeColorArgb = 0xFFE5A93B,
                badgeIconKey = AirlockBadgeIcon.CARD.key,
                cardThemeKey = AirlockEntryTheme.NEBULA.key,
                nameColorArgb = 0xFFE5A93B,
            ),
        )
    }
    OrbitPadTheme(darkTheme = dark) {
        Surface(color = MaterialTheme.colorScheme.background) {
            AirlockEntryStudioDialog(
                entry = sample,
                initialTab = EntryStudioTab.TITLE,
                onRename = {},
                onNameStyle = { _, _, _ -> },
                onBadge = { _, _ -> },
                onAppearance = { _, _ -> },
                onDismiss = {},
            )
        }
    }
}
