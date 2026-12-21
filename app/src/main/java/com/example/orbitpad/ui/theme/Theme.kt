package com.example.orbitpad.ui.theme

import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color

/** "Deep Orbit" — the default dark scheme. */
private val DeepOrbitScheme = darkColorScheme(
    primary = CelestialBlue,
    onPrimary = OnCelestial,
    primaryContainer = CelestialBlueContainer,
    onPrimaryContainer = StarWhite,
    secondary = CelestialLavender,
    onSecondary = OnCelestial,
    tertiary = CelestialMint,
    onTertiary = OnCelestial,
    background = DeepSpace,
    onBackground = StarWhite,
    surface = OrbitCharcoal,
    onSurface = StarWhite,
    surfaceVariant = OrbitSurfaceHigh,
    onSurfaceVariant = StarMuted,
    surfaceContainerLowest = DeepSpace,
    surfaceContainerLow = OrbitSurfaceLow,
    surfaceContainer = OrbitCharcoal,
    surfaceContainerHigh = OrbitSurfaceHigh,
    surfaceContainerHighest = OrbitSurfaceHighest,
    outline = OrbitOutline,
    outlineVariant = OrbitOutlineVariant,
    error = SoftCoral,
    onError = OnCelestial,
    inverseSurface = StarWhite,
    inverseOnSurface = DeepSpace,
    inversePrimary = TelemetryBlue,
    scrim = Color.Black,
)

/** "Daylight Telemetry" — high-contrast lunar-white light scheme. */
private val DaylightTelemetryScheme = lightColorScheme(
    primary = TelemetryBlue,
    onPrimary = LunarWhite,
    primaryContainer = TelemetryBlueContainer,
    onPrimaryContainer = TelemetryBlueDeep,
    secondary = TelemetryViolet,
    onSecondary = LunarWhite,
    tertiary = TelemetryTeal,
    onTertiary = LunarWhite,
    background = Alabaster,
    onBackground = Slate,
    surface = LunarWhite,
    onSurface = Slate,
    surfaceVariant = LunarGrey,
    onSurfaceVariant = SlateMuted,
    surfaceContainerLowest = LunarWhite,
    // Editor cards and the drawer: a near-white step above the background, so they read as
    // surfaces rather than holes in it.
    surfaceContainerLow = Color(0xFFF8F9FB),
    // Inset groups inside white dialogs.
    surfaceContainer = Color(0xFFF2F3F7),
    surfaceContainerHigh = LunarGrey,
    surfaceContainerHighest = LunarGreyHigh,
    outline = TelemetryOutline,
    outlineVariant = TelemetryOutlineVariant,
    error = TelemetryRed,
    onError = LunarWhite,
    inverseSurface = Slate,
    inverseOnSurface = Alabaster,
    inversePrimary = CelestialBlue,
    scrim = Color.Black,
)

/** "Solar Obsidian" — Astronaut Gold dark scheme with warm obsidian & metallic gold tokens. */
private val DarkAstronautScheme = darkColorScheme(
    primary = AstroGoldPrimary,
    onPrimary = AstroOnGoldDark,
    primaryContainer = AstroGoldContainer,
    onPrimaryContainer = AstroGoldOnContainer,
    secondary = AstroGoldSecondary,
    onSecondary = AstroOnGoldDark,
    tertiary = AstroGoldTertiary,
    onTertiary = AstroOnGoldDark,
    background = AstroDarkSpace,
    onBackground = AstroDarkText,
    surface = AstroDarkCharcoal,
    onSurface = AstroDarkText,
    surfaceVariant = AstroDarkSurfaceHigh,
    onSurfaceVariant = AstroDarkMuted,
    surfaceContainerLowest = AstroDarkSpace,
    surfaceContainerLow = AstroDarkSurfaceLow,
    surfaceContainer = AstroDarkCharcoal,
    surfaceContainerHigh = AstroDarkSurfaceHigh,
    surfaceContainerHighest = AstroDarkSurfaceHighest,
    outline = AstroDarkOutline,
    outlineVariant = AstroDarkOutlineVariant,
    error = SoftCoral,
    onError = AstroOnGoldDark,
    inverseSurface = AstroDarkText,
    inverseOnSurface = AstroDarkSpace,
    inversePrimary = AstroLightGoldPrimary,
    scrim = Color.Black,
)

/** "Sunlit Champagne" — Astronaut Gold light scheme with warm ivory & burnished antique gold. */
private val LightAstronautScheme = lightColorScheme(
    primary = AstroLightGoldPrimary,
    onPrimary = LunarWhite,
    primaryContainer = AstroLightGoldContainer,
    onPrimaryContainer = AstroLightGoldOnContainer,
    secondary = AstroLightSecondary,
    onSecondary = LunarWhite,
    tertiary = AstroLightTertiary,
    onTertiary = LunarWhite,
    background = AstroLightAlabaster,
    onBackground = AstroLightText,
    surface = AstroLightSurfaceLowest,
    onSurface = AstroLightText,
    surfaceVariant = AstroLightSurfaceHigh,
    onSurfaceVariant = AstroLightMuted,
    surfaceContainerLowest = AstroLightSurfaceLowest,
    surfaceContainerLow = AstroLightSurfaceLow,
    surfaceContainer = AstroLightSurface,
    surfaceContainerHigh = AstroLightSurfaceHigh,
    surfaceContainerHighest = AstroLightSurfaceHighest,
    outline = AstroLightOutline,
    outlineVariant = AstroLightOutlineVariant,
    error = TelemetryRed,
    onError = LunarWhite,
    inverseSurface = AstroLightText,
    inverseOnSurface = AstroLightAlabaster,
    inversePrimary = AstroGoldPrimary,
    scrim = Color.Black,
)

/** Brand colors that Material's color scheme has no slot for. */
@Immutable
data class OrbitExtendedColors(
    /** Hairline orbital rings drawn behind content. */
    val orbitLine: Color,
    /** Starfield micro-dots. */
    val starDot: Color,
    /** "Astronaut Pro" badge accent. */
    val proAccent: Color,
    /** Scrim laid over custom note wallpapers so text stays legible. */
    val wallpaperScrim: Color,
    /** Default (untinted) note card background. */
    val cardDefault: Color,
    /** Corner sun drawn behind content; null = no sun (Deep Orbit). */
    val sun: Color?,
    /** Solid paper sheet fill used by the Drawing canvas and Paper note modes. */
    val paperSheet: Color,
    /** Outer desk gutter framing the edges of the paper sheet. */
    val paperDesk: Color,
    /** Crisp edge stroke of the top paper sheet. */
    val paperEdge: Color,
    /** Stacked page edge strokes behind the top sheet. */
    val paperEdgeSecondary: Color,
    /** Horizontal college-ruled line color. */
    val paperRuleLine: Color,
    /** Vertical left margin rule line color. */
    val paperMarginLine: Color,
    /** Subtle top-to-bottom drawer gradient stops for the sidebar. */
    val drawerColors: List<Color>,
)

/**
 * Multi-stop golden gradient palette active only with the (secret-unlocked) Astronaut Gold theme,
 * tuned independently for dark mode ("Solar Obsidian") and light mode ("Sunlit Champagne").
 */
@Immutable
data class OrbitGoldGradients(
    /** Full-screen backdrop linear gradient stops (top-start to bottom-end). */
    val skyColors: List<Color>,
    /** Upper-right atmospheric solar glow behind orbital rings. */
    val skyGlowPrimary: Color,
    /** Soft lower-left counter-glow balancing the backdrop. */
    val skyGlowSecondary: Color,
    /** Subtle diagonal sheen for untinted overview cards. */
    val cardColors: List<Color>,
    /** Subtle gilded hairline border for cards & sidebar groups. */
    val cardBorderColors: List<Color>,
    /** Metallic gold gradient for primary action accents (FAB, badges). */
    val accentFillColors: List<Color>,
    /** High-contrast foreground tint drawn atop [accentFillColors]. */
    val accentContentColor: Color,
    /** Specular rim highlight around [accentFillColors]. */
    val accentBorderColors: List<Color>,
    /** Soft gold plaque gradient for gold buttons & pills. */
    val pillFillColors: List<Color>,
    /** Gilded hairline stroke for [pillFillColors]. */
    val pillBorderColors: List<Color>,
    /** Subtle top-to-bottom drawer gradient. */
    val drawerColors: List<Color>,
)

private val DeepOrbitExtended = OrbitExtendedColors(
    orbitLine = StarWhite.copy(alpha = 0.07f),
    starDot = StarWhite.copy(alpha = 0.35f),
    proAccent = ProGold,
    wallpaperScrim = DeepSpace.copy(alpha = 0.62f),
    cardDefault = OrbitCharcoal,
    sun = null,
    paperSheet = Color(0xFF141925),
    paperDesk = Color(0xFF0A0D14),
    paperEdge = Color(0xFF4C597C),
    paperEdgeSecondary = Color(0xFF36415D),
    paperRuleLine = Color(0xFF6B93E8).copy(alpha = 0.22f),
    paperMarginLine = Color(0xFFE06C75).copy(alpha = 0.38f),
    drawerColors = listOf(Color(0xFF151B2C), Color(0xFF101420), Color(0xFF0C0F17)),
)

private val DaylightExtended = OrbitExtendedColors(
    orbitLine = Slate.copy(alpha = 0.08f),
    starDot = Slate.copy(alpha = 0.16f),
    proAccent = ProGoldDeep,
    wallpaperScrim = Alabaster.copy(alpha = 0.7f),
    cardDefault = LunarWhite,
    sun = Color(0xFFF2B95C),
    paperSheet = Color(0xFFFAF7EE),
    paperDesk = Color(0xFFE7E3D8),
    paperEdge = Color(0xFFC9C2B2),
    paperEdgeSecondary = Color(0xFFDAD4C5),
    paperRuleLine = Color(0xFF4A86C8).copy(alpha = 0.30f),
    paperMarginLine = Color(0xFFD95353).copy(alpha = 0.44f),
    drawerColors = listOf(Color(0xFFF4F6FB), Color(0xFFEFF1F6), Color(0xFFE9ECF4)),
)

private val DarkAstronautExtended = OrbitExtendedColors(
    orbitLine = AstroGoldPrimary.copy(alpha = 0.13f),
    starDot = Color(0xFFFFE4A3).copy(alpha = 0.42f),
    proAccent = AstroGoldPrimary,
    wallpaperScrim = AstroDarkSpace.copy(alpha = 0.62f),
    cardDefault = AstroDarkCharcoal,
    sun = null,
    paperSheet = Color(0xFF151410),
    paperDesk = Color(0xFF0B0A07),
    paperEdge = Color(0xFF6A593A),
    paperEdgeSecondary = Color(0xFF4A3E28),
    paperRuleLine = Color(0xFF6B93E8).copy(alpha = 0.22f),
    paperMarginLine = Color(0xFFE06C75).copy(alpha = 0.38f),
    drawerColors = listOf(Color(0xFF120E08), Color(0xFF1A140A)),
)

private val LightAstronautExtended = OrbitExtendedColors(
    orbitLine = AstroLightGoldPrimary.copy(alpha = 0.13f),
    starDot = AstroLightGoldPrimary.copy(alpha = 0.22f),
    proAccent = AstroLightGoldPrimary,
    wallpaperScrim = AstroLightAlabaster.copy(alpha = 0.72f),
    cardDefault = AstroLightSurfaceLowest,
    sun = Color(0xFFE9AE38),
    paperSheet = Color(0xFFFAF7EE),
    paperDesk = Color(0xFFE9E0CC),
    paperEdge = Color(0xFFC8B999),
    paperEdgeSecondary = Color(0xFFDDD1B8),
    paperRuleLine = Color(0xFF4A86C8).copy(alpha = 0.30f),
    paperMarginLine = Color(0xFFD95353).copy(alpha = 0.44f),
    drawerColors = listOf(Color(0xFFFCF8EE), Color(0xFFF2E7CF)),
)

private val DarkAstronautGradients = OrbitGoldGradients(
    skyColors = listOf(Color(0xFF0B0905), Color(0xFF151008), Color(0xFF1E160B)),
    skyGlowPrimary = Color(0xFFE5A93B).copy(alpha = 0.17f),
    skyGlowSecondary = Color(0xFFB57C1E).copy(alpha = 0.09f),
    cardColors = listOf(Color(0xFF1E180E), Color(0xFF130F09)),
    cardBorderColors = listOf(AstroGoldPrimary.copy(alpha = 0.34f), Color(0xFF7D5D24).copy(alpha = 0.16f)),
    accentFillColors = listOf(Color(0xFFFFE194), Color(0xFFE5A736), Color(0xFFB87918)),
    accentContentColor = Color(0xFF1C1304),
    accentBorderColors = listOf(Color(0xFFFFF2C9).copy(alpha = 0.55f), Color(0xFF9C6612).copy(alpha = 0.45f)),
    pillFillColors = listOf(AstroGoldPrimary.copy(alpha = 0.18f), Color(0xFFB87918).copy(alpha = 0.10f)),
    pillBorderColors = listOf(AstroGoldPrimary.copy(alpha = 0.48f), Color(0xFF9E6E1E).copy(alpha = 0.24f)),
    drawerColors = listOf(Color(0xFF120E08), Color(0xFF1A140A)),
)

private val LightAstronautGradients = OrbitGoldGradients(
    skyColors = listOf(Color(0xFFFFFDF7), Color(0xFFF6EFE0), Color(0xFFEDE0C4)),
    skyGlowPrimary = Color(0xFFE8B446).copy(alpha = 0.16f),
    skyGlowSecondary = Color(0xFFF5D07A).copy(alpha = 0.14f),
    cardColors = listOf(Color(0xFFFFFEFA), Color(0xFFFBF3E1)),
    cardBorderColors = listOf(Color(0xFFD4A84E).copy(alpha = 0.55f), Color(0xFFB68832).copy(alpha = 0.28f)),
    accentFillColors = listOf(Color(0xFFFCE297), Color(0xFFE6AC3E), Color(0xFFC6871E)),
    accentContentColor = Color(0xFF261803),
    accentBorderColors = listOf(Color(0xFFFFF5D4).copy(alpha = 0.85f), Color(0xFF9E6B15).copy(alpha = 0.45f)),
    pillFillColors = listOf(Color(0xFFF3C767).copy(alpha = 0.24f), Color(0xFFC78A22).copy(alpha = 0.11f)),
    pillBorderColors = listOf(Color(0xFF9E6F1A).copy(alpha = 0.50f), Color(0xFFC99838).copy(alpha = 0.30f)),
    drawerColors = listOf(Color(0xFFFCF8EE), Color(0xFFF2E7CF)),
)

val LocalOrbitColors = staticCompositionLocalOf { DeepOrbitExtended }
val LocalOrbitGoldGradients = staticCompositionLocalOf<OrbitGoldGradients?> { null }

/** Access point for OrbitPad brand colors: `OrbitTheme.colors.orbitLine`. */
object OrbitTheme {
    val colors: OrbitExtendedColors
        @Composable @ReadOnlyComposable get() = LocalOrbitColors.current

    /** Non-null when the Astronaut Gold gradient theme is active. */
    val goldGradients: OrbitGoldGradients?
        @Composable @ReadOnlyComposable get() = LocalOrbitGoldGradients.current

    val isAstronaut: Boolean
        @Composable @ReadOnlyComposable get() = LocalOrbitGoldGradients.current != null
}

fun orbitColorScheme(darkTheme: Boolean, astronautTheme: Boolean): ColorScheme = when {
    astronautTheme && darkTheme -> DarkAstronautScheme
    astronautTheme -> LightAstronautScheme
    darkTheme -> DeepOrbitScheme
    else -> DaylightTelemetryScheme
}

fun orbitExtendedColors(darkTheme: Boolean, astronautTheme: Boolean): OrbitExtendedColors = when {
    astronautTheme && darkTheme -> DarkAstronautExtended
    astronautTheme -> LightAstronautExtended
    darkTheme -> DeepOrbitExtended
    else -> DaylightExtended
}

fun orbitGoldGradients(darkTheme: Boolean, astronautTheme: Boolean): OrbitGoldGradients? = when {
    !astronautTheme -> null
    darkTheme -> DarkAstronautGradients
    else -> LightAstronautGradients
}

/**
 * OrbitPad theme. Dark ("Deep Orbit") is the default; the user's choice is persisted in
 * settings and passed in here. With [astronautTheme] (Astronaut Gold) on, it gets the dark/light
 * golden gradient theme. Dynamic color is intentionally disabled to keep the brand.
 */
@Composable
fun OrbitPadTheme(
    darkTheme: Boolean = true,
    astronautTheme: Boolean = false,
    content: @Composable () -> Unit,
) {
    CompositionLocalProvider(
        LocalOrbitColors provides orbitExtendedColors(darkTheme, astronautTheme),
        LocalOrbitGoldGradients provides orbitGoldGradients(darkTheme, astronautTheme),
    ) {
        MaterialTheme(
            colorScheme = orbitColorScheme(darkTheme, astronautTheme),
            typography = Typography,
            content = content,
        )
    }
}
