package com.example.orbitpad.ui.sidebar

import android.graphics.BlurMaskFilter
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.draw.scale
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.orbitpad.data.storage.CapsuleExportSummary
import com.example.orbitpad.data.storage.CapsuleRestoreSummary
import com.example.orbitpad.domain.content.TitleStyle
import com.example.orbitpad.domain.model.HomeWallpaperPreset
import com.example.orbitpad.domain.model.Profile
import com.example.orbitpad.ui.AppUiState
import com.example.orbitpad.ui.components.OrbitGlyph
import com.example.orbitpad.ui.components.NeonAstronautBadge
import com.example.orbitpad.ui.components.OrbitIcon
import com.example.orbitpad.ui.components.OrbitIconTile
import com.example.orbitpad.ui.components.OrbitLogo
import com.example.orbitpad.ui.components.OrbitMotion
import com.example.orbitpad.ui.components.ProfileAvatar
import com.example.orbitpad.ui.security.VaultSettingsDialog
import com.example.orbitpad.ui.security.rememberLockManager
import com.example.orbitpad.ui.theme.OrbitGoldGradients
import com.example.orbitpad.ui.theme.OrbitTheme

/** Shape shared by sidebar pill buttons, the search pill, and the profile switcher. */
private val ButtonShape = RoundedCornerShape(16.dp)
private val SwitcherShape = RoundedCornerShape(18.dp)

/** How far open the sidebar is, 0..1. Read it only while drawing (it changes every frame). */
internal val LocalSidebarOpenFraction = staticCompositionLocalOf<() -> Float> { { 1f } }

/**
 * Rows trail the sidebar slightly as it slides, lower rows a touch more, and land exactly with it.
 * Driven by the drawer's position rather than a timer, so it follows the finger, reverses
 * cleanly and never hides anything.
 */
@Composable
private fun Modifier.sidebarParallax(index: Int): Modifier {
    val openFraction = LocalSidebarOpenFraction.current
    return graphicsLayer {
        translationX = -(1f - openFraction()) * (index + 1).coerceAtMost(5) * 10.dp.toPx()
    }
}

@Composable
private fun isDarkScheme() = MaterialTheme.colorScheme.background.luminance() < 0.5f

internal data class SidebarButtonPalette(
    val container: Color,
    val borderColors: List<Color>,
    val glowColor: Color,
)

internal fun sidebarButtonColors(
    scheme: ColorScheme,
    gold: OrbitGoldGradients?,
    isDark: Boolean,
    interactive: Boolean,
): SidebarButtonPalette = when {
    (isDark && (gold != null)) -> SidebarButtonPalette(
        container = lerp(scheme.surfaceContainerHighest, scheme.primaryContainer, 0.22f)
            .copy(alpha = if (interactive) 0.90f else 0.78f),
        borderColors = if (interactive) {
            listOf(
                scheme.primary.copy(alpha = 0.52f),
                Color(0xFFFFE7AE).copy(alpha = 0.24f),
                gold.cardBorderColors.last().copy(alpha = 0.34f),
            )
        } else {
            listOf(scheme.outlineVariant.copy(alpha = 0.52f), scheme.outlineVariant.copy(alpha = 0.26f))
        },
        glowColor = if (interactive) scheme.primary.copy(alpha = 0.22f) else Color.Transparent,
    )
    isDark -> SidebarButtonPalette(
        container = lerp(scheme.surfaceContainerHighest, scheme.primaryContainer, 0.28f)
            .copy(alpha = if (interactive) 0.90f else 0.78f),
        borderColors = if (interactive) {
            listOf(
                scheme.primary.copy(alpha = 0.46f),
                Color.White.copy(alpha = 0.16f),
                scheme.primary.copy(alpha = 0.26f),
            )
        } else {
            listOf(scheme.outlineVariant.copy(alpha = 0.50f), scheme.outlineVariant.copy(alpha = 0.25f))
        },
        glowColor = if (interactive) scheme.primary.copy(alpha = 0.22f) else Color.Transparent,
    )
    gold != null -> SidebarButtonPalette(
        container = scheme.surfaceContainerLowest.copy(alpha = if (interactive) 0.96f else 0.84f),
        borderColors = if (interactive) {
            listOf(
                gold.cardBorderColors.first().copy(alpha = 0.68f),
                scheme.primary.copy(alpha = 0.26f),
                gold.cardBorderColors.last().copy(alpha = 0.45f),
            )
        } else {
            listOf(scheme.outlineVariant.copy(alpha = 0.55f), scheme.outlineVariant.copy(alpha = 0.35f))
        },
        glowColor = if (interactive) Color(0xFFD49B2A).copy(alpha = 0.18f) else Color.Transparent,
    )
    else -> SidebarButtonPalette(
        container = Color.White.copy(alpha = if (interactive) 0.96f else 0.84f),
        borderColors = if (interactive) {
            listOf(
                scheme.primary.copy(alpha = 0.38f),
                scheme.outlineVariant.copy(alpha = 0.72f),
                scheme.primary.copy(alpha = 0.28f),
            )
        } else {
            listOf(scheme.outlineVariant.copy(alpha = 0.55f), scheme.outlineVariant.copy(alpha = 0.35f))
        },
        glowColor = if (interactive) scheme.primary.copy(alpha = 0.16f) else Color.Transparent,
    )
}

@Composable
internal fun Modifier.sidebarButtonSurface(
    cornerRadius: Float = 16f,
    interactive: Boolean = true,
    focused: Boolean = false,
): Modifier {
    val scheme = MaterialTheme.colorScheme
    val gold = OrbitTheme.goldGradients
    val dark = isDarkScheme()
    val (container, borderColors, glowColor) = remember(scheme, gold, dark, interactive) {
        sidebarButtonColors(scheme = scheme, gold = gold, isDark = dark, interactive = interactive)
    }
    val glowRadiusPx = with(LocalDensity.current) { (if (focused) 7.dp else 5.dp).toPx() }
    val glowPaint = remember(glowRadiusPx) {
        android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply {
            style = android.graphics.Paint.Style.STROKE
            maskFilter = BlurMaskFilter(glowRadiusPx, BlurMaskFilter.Blur.NORMAL)
        }
    }
    return this.drawBehind {
        val radius = cornerRadius.dp.toPx()
        val glow = if (focused) {
            glowColor.copy(alpha = (glowColor.alpha * 1.6f).coerceAtMost(0.45f))
        } else {
            glowColor
        }
        if (glow.alpha > 0f) {
            glowPaint.color = glow.toArgb()
            glowPaint.strokeWidth = (if (focused) 2.5.dp else 1.8.dp).toPx()
            drawIntoCanvas { canvas ->
                canvas.nativeCanvas.drawRoundRect(0f, 0f, size.width, size.height, radius, radius, glowPaint)
            }
        }
        drawRoundRect(
            color = container,
            cornerRadius = CornerRadius(radius),
        )
        val activeBorders = if (focused) {
            listOf(scheme.primary.copy(alpha = 0.72f), borderColors.last())
        } else {
            borderColors
        }
        drawRoundRect(
            brush = Brush.linearGradient(activeBorders),
            cornerRadius = CornerRadius(radius),
            style = Stroke(width = (if (focused) 1.25.dp else 1.dp).toPx()),
        )
    }
}

/**
 * Sidebar shown from the Overview and every editor.
 * On the Overview, shows search, customization, security, and help.
 * Inside an editor ([noteControls] != null), shows only Home and the note-scoped controls
 * provided via [noteControls].
 */
@Composable
fun SidebarContent(
    state: AppUiState,
    /** The sidebar is open or heading there. */
    isOpen: Boolean,
    /** Any part of the sidebar is on screen, including mid-slide. */
    isVisible: Boolean,
    /** null hides the search row (e.g. inside an editor). */
    searchQuery: String?,
    onSearchChange: (String) -> Unit,
    onHome: () -> Unit,
    onSwitchProfile: (Long) -> Unit,
    onCreateProfile: (name: String, avatar: Uri?) -> Unit,
    onRenameProfile: (profileId: Long, name: String) -> Unit,
    onChangeAvatar: (profileId: Long, Uri) -> Unit,
    onSelectHomePreset: (HomeWallpaperPreset?) -> Unit,
    onChangeHomeWallpaper: (Uri) -> Unit,
    onDefaultTitleStyleChange: (TitleStyle) -> Unit,
    onExportBackup: suspend (Uri, String) -> Result<CapsuleExportSummary>,
    onRestoreBackup: suspend (Uri, String) -> Result<CapsuleRestoreSummary>,
    onMessage: (String) -> Unit,
    onDarkThemeChange: (Boolean) -> Unit,
    onAstronautThemeChange: (Boolean) -> Unit,
    onDebugAstronautChange: (Boolean) -> Unit,
    onUnlockGold: () -> Unit,
    modifier: Modifier = Modifier,
    searchPlaceholder: String = "Search notes",
    onDebugAllowLockedScreenshotsChange: (Boolean) -> Unit = {},
    onStartTour: (() -> Unit)? = null,
    noteControls: (@Composable (sidebarVisible: Boolean) -> Unit)? = null,
) {
    var switcherOpen by rememberSaveable { mutableStateOf(false) }
    var showCreateProfile by rememberSaveable { mutableStateOf(false) }
    var renameProfileId by rememberSaveable { mutableStateOf<Long?>(null) }
    var showHomeBackground by rememberSaveable { mutableStateOf(false) }
    var showHelp by rememberSaveable { mutableStateOf(false) }
    var showVault by rememberSaveable { mutableStateOf(false) }
    var showTransferBackup by rememberSaveable { mutableStateOf(false) }
    val locks = rememberLockManager()

    // A closed sidebar shouldn't reopen with the profile list still expanded.
    LaunchedEffect(isOpen) { if (!isOpen) switcherOpen = false }

    val avatarPicker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        val profile = state.activeProfile
        if (uri != null && profile != null) onChangeAvatar(profile.id, uri)
    }
    val homeWallpaperPicker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) onChangeHomeWallpaper(uri)
    }

    Column(
        modifier
            .fillMaxHeight()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 14.dp)
            .padding(top = 18.dp, bottom = 12.dp)
            .navigationBarsPadding(),
    ) {
        ProfileHeader(
            profile = state.activeProfile,
            isAstronaut = state.goldUnlocked,
            sidebarVisible = isVisible,
            expanded = switcherOpen,
            onToggle = { switcherOpen = !switcherOpen },
            onAvatarClick = {
                locks.allowExternalActivity()
                avatarPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
            },
        )
        AnimatedVisibility(
            visible = switcherOpen,
            enter = expandVertically(OrbitMotion.enter()) + fadeIn(OrbitMotion.enter(durationMillis = 200)),
            exit = shrinkVertically(OrbitMotion.exit(durationMillis = 180)) + fadeOut(OrbitMotion.exit()),
        ) {
            ProfileSwitcher(
                profiles = state.profiles,
                activeId = state.activeProfile?.id,
                onSwitch = {
                    onSwitchProfile(it)
                    switcherOpen = false
                },
                onRename = { renameProfileId = it.id },
                onAdd = { showCreateProfile = true },
            )
        }

        if (searchQuery != null) {
            Spacer(Modifier.height(14.dp))
            SidebarSearch(
                query = searchQuery,
                onQueryChange = onSearchChange,
                placeholder = searchPlaceholder,
                isDrawerOpen = isOpen,
                modifier = Modifier.sidebarParallax(index = 0),
            )
        }

        if (noteControls != null) {
            SidebarGroup(label = null, entranceIndex = 0) {
                SidebarRow(
                    title = "Home",
                    subtitle = "Back to all notes",
                    onClick = onHome,
                    leading = {
                        OrbitLogo(
                            size = 20.dp,
                            planetColor = MaterialTheme.colorScheme.primary,
                            ringColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.7f),
                        )
                    },
                )
            }
            noteControls(isVisible)
        }

        if (noteControls == null) {
            SidebarGroup(label = "Customization", entranceIndex = 1) {
                SwitchRow(
                    glyph = if (state.darkTheme) OrbitGlyph.Moon else OrbitGlyph.Sun,
                    title = if (state.darkTheme) "Deep Orbit" else "Daylight Telemetry",
                    subtitle = if (state.darkTheme) "Dark theme" else "Light theme",
                    checked = state.darkTheme,
                    onCheckedChange = onDarkThemeChange,
                )
                val bgSummary = HomeWallpaperPreset.describe(state.homeWallpaperPath)
                SidebarRow(
                    glyph = OrbitGlyph.Image,
                    title = "Home background",
                    subtitle = if (state.isAstronautThemeActive) "Astronaut Gold · $bgSummary" else bgSummary,
                    onClick = { showHomeBackground = true },
                )
            }

            SidebarGroup(label = "Security", entranceIndex = 2) {
                SidebarRow(
                    glyph = OrbitGlyph.Shield,
                    title = "Vault & PIN",
                    subtitle = "PIN, fingerprint & face unlock",
                    onClick = { showVault = true },
                )
                SidebarRow(
                    glyph = OrbitGlyph.Backup,
                    title = "Transfer & backup",
                    subtitle = "Encrypted .orbit backups",
                    onClick = { showTransferBackup = true },
                )
            }

            SidebarGroup(label = "Help", entranceIndex = 3) {
                SidebarRow(
                    glyph = OrbitGlyph.Help,
                    title = "Field Guide",
                    subtitle = "Templates, tools, privacy & backups",
                    onClick = { showHelp = true },
                )
                if (onStartTour != null) {
                    SidebarRow(
                        glyph = OrbitGlyph.Satellite,
                        title = "Take the tour",
                        subtitle = "1-minute guided walkthrough",
                        onClick = onStartTour,
                    )
                }
            }

            if (state.debugToggleAvailable) {
                SidebarGroup(label = "Debug", entranceIndex = 4) {
                    SwitchRow(
                        glyph = OrbitGlyph.Tools,
                        title = "Astronaut Gold unlocked",
                        subtitle = "Same flag as the secret code · Debug only",
                        checked = state.goldUnlocked,
                        onCheckedChange = onDebugAstronautChange,
                    )
                    SwitchRow(
                        glyph = OrbitGlyph.Eye,
                        title = "Allow locked screenshots",
                        subtitle = "Bypass FLAG_SECURE · Debug only",
                        checked = state.debugAllowLockedScreenshots,
                        onCheckedChange = onDebugAllowLockedScreenshotsChange,
                    )
                }
            }
        }
    }

    if (showCreateProfile) {
        CreateProfileDialog(
            onCreate = { name, avatar ->
                onCreateProfile(name, avatar)
                showCreateProfile = false
                switcherOpen = false
            },
            onDismiss = { showCreateProfile = false },
        )
    }
    renameProfileId?.let { id ->
        state.profiles.firstOrNull { it.id == id }?.let { target ->
            RenameProfileDialog(
                initialName = target.name,
                onSave = { updated ->
                    onRenameProfile(id, updated)
                    renameProfileId = null
                },
                onDismiss = { renameProfileId = null },
            )
        }
    }
    if (showHomeBackground) {
        HomeBackgroundDialog(
            currentValue = state.homeWallpaperPath,
            isAstronaut = state.goldUnlocked,
            astronautThemeEnabled = state.astronautThemeEnabled,
            onToggleAstronautTheme = onAstronautThemeChange,
            onSelectPreset = { preset ->
                onSelectHomePreset(preset)
                showHomeBackground = false
            },
            onPickCustomPhoto = {
                showHomeBackground = false
                locks.allowExternalActivity()
                homeWallpaperPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
            },
            onDismiss = { showHomeBackground = false },
        )
    }
    if (showTransferBackup) {
        TransferBackupDialog(
            onExportBackup = onExportBackup,
            onRestoreBackup = onRestoreBackup,
            onCompleteMessage = onMessage,
            onDismiss = { showTransferBackup = false },
        )
    }
    if (showHelp) {
        HelpGuideDialog(
            goldUnlocked = state.goldUnlocked,
            onDismiss = { showHelp = false },
            onSecretCode = {
                showHelp = false
                onUnlockGold()
            },
        )
    }
    if (showVault) VaultSettingsDialog(onDismiss = { showVault = false })
}

/**
 * A labelled section of the sidebar. Each row inside renders as an elevated frosted button
 * with a subtle glowing border so controls stand out cleanly against the translucent drawer.
 */
@Composable
fun SidebarGroup(
    label: String?,
    entranceIndex: Int,
    content: @Composable ColumnScope.() -> Unit,
) {
    Column(
        Modifier
            .padding(top = if (label != null) 18.dp else 12.dp)
            .sidebarParallax(entranceIndex),
    ) {
        if (label != null) {
            Text(
                text = label.uppercase(),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.85f),
                modifier = Modifier.padding(start = 6.dp, bottom = 8.dp),
            )
        }
        Column(
            verticalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier.fillMaxWidth(),
            content = content,
        )
    }
}

/** Rounded tinted square that holds a row's icon, so every row lines up on the same column. */
@Composable
private fun IconTile(content: @Composable () -> Unit) {
    OrbitIconTile(content = content)
}

private val RowTitleStyle @Composable get() = MaterialTheme.typography.bodyLarge.copy(fontSize = 15.sp, lineHeight = 20.sp)

@Composable
private fun RowText(title: String, subtitle: String?, modifier: Modifier = Modifier) {
    Column(modifier) {
        Text(title, style = RowTitleStyle, maxLines = 1, overflow = TextOverflow.Ellipsis)
        if (subtitle != null) {
            Text(
                subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
internal fun SwitchRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    glyph: OrbitGlyph? = null,
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(14.dp),
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 52.dp)
            .sidebarButtonSurface(interactive = true)
            .clip(ButtonShape)
            .clickable(role = Role.Switch) { onCheckedChange(!checked) }
            .padding(start = 12.dp, end = 6.dp, top = 6.dp, bottom = 6.dp),
    ) {
        if (glyph != null) {
            IconTile {
                OrbitIcon(glyph, contentDescription = null, size = 18.dp, tint = MaterialTheme.colorScheme.primary)
            }
        }
        RowText(title, subtitle, Modifier.weight(1f))
        // Material's switch is sized for full-width settings screens; slightly smaller fits the drawer.
        Switch(checked = checked, onCheckedChange = null, modifier = Modifier.scale(0.82f))
    }
}

@Composable
internal fun SidebarRow(
    glyph: OrbitGlyph,
    title: String,
    subtitle: String?,
    onClick: () -> Unit,
    tint: Color? = null,
) {
    SidebarRow(title = title, subtitle = subtitle, onClick = onClick) {
        OrbitIcon(glyph, contentDescription = null, size = 18.dp, tint = tint ?: MaterialTheme.colorScheme.primary)
    }
}

@Composable
internal fun SidebarRow(
    title: String,
    subtitle: String?,
    onClick: (() -> Unit)?,
    leading: @Composable () -> Unit,
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(14.dp),
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 52.dp)
            .sidebarButtonSurface(interactive = onClick != null)
            .clip(ButtonShape)
            .then(if (onClick != null) Modifier.clickable(role = Role.Button, onClick = onClick) else Modifier)
            .padding(horizontal = 12.dp, vertical = 8.dp),
    ) {
        IconTile(leading)
        RowText(title, subtitle, Modifier.weight(1f))
    }
}

@Composable
private fun ProfileHeader(
    profile: Profile?,
    isAstronaut: Boolean,
    sidebarVisible: Boolean,
    expanded: Boolean,
    onToggle: () -> Unit,
    onAvatarClick: () -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    val gold = OrbitTheme.goldGradients
    val dark = isDarkScheme()
    val expandedColor = remember(scheme, gold, dark) {
        sidebarButtonColors(scheme = scheme, gold = gold, isDark = dark, interactive = true).container
    }
    val background by animateColorAsState(
        targetValue = if (expanded) expandedColor else Color.Transparent,
        animationSpec = OrbitMotion.standard(),
        label = "profileHeaderBg",
    )
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .fillMaxWidth()
            .clip(ButtonShape)
            .background(background)
            .clickable(onClickLabel = if (expanded) "Hide profiles" else "Switch profile", onClick = onToggle)
            .padding(horizontal = 8.dp, vertical = 8.dp),
    ) {
        Box(
            modifier = Modifier
                .size(52.dp)
                .clickable(
                    role = Role.Button,
                    onClickLabel = "Change profile photo",
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClick = onAvatarClick,
                ),
        ) {
            ProfileAvatar(
                avatarPath = profile?.avatarPath,
                size = 48.dp,
                modifier = Modifier.align(Alignment.Center),
            )
            Surface(
                shape = CircleShape,
                color = MaterialTheme.colorScheme.surfaceContainerHigh,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                modifier = Modifier
                    .size(19.dp)
                    .align(Alignment.BottomEnd),
            ) {
                Box(contentAlignment = Alignment.Center) {
                    OrbitIcon(
                        glyph = OrbitGlyph.Edit,
                        contentDescription = "Edit profile photo",
                        size = 10.dp,
                        tint = MaterialTheme.colorScheme.primary,
                    )
                }
            }
        }
        Spacer(Modifier.width(14.dp))
        Column(Modifier.weight(1f)) {
            Text(
                profile?.name.orEmpty(),
                style = MaterialTheme.typography.titleMedium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            if (isAstronaut) {
                Spacer(Modifier.height(4.dp))
                // The secret Astronaut title glows like a gold neon sign (padding leaves room for the halo).
                NeonAstronautBadge(
                    animate = sidebarVisible,
                    modifier = Modifier.padding(start = 4.dp, top = 3.dp, bottom = 2.dp),
                )
            }
        }
        val chevronRotation by animateFloatAsState(
            targetValue = if (expanded) 180f else 0f,
            animationSpec = OrbitMotion.standard(durationMillis = 240),
            label = "profileChevron",
        )
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier.size(36.dp),
        ) {
            OrbitIcon(
                glyph = OrbitGlyph.Chevron,
                contentDescription = null,
                size = 20.dp,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.rotate(chevronRotation),
            )
        }
    }
}

@Composable
private fun ProfileSwitcher(
    profiles: List<Profile>,
    activeId: Long?,
    onSwitch: (Long) -> Unit,
    onRename: (Profile) -> Unit,
    onAdd: () -> Unit,
) {
    Column(
        Modifier
            .fillMaxWidth()
            .padding(top = 8.dp)
            .sidebarButtonSurface(cornerRadius = 18f, interactive = true)
            .clip(SwitcherShape)
            .padding(vertical = 4.dp),
    ) {
        profiles.forEach { profile ->
            val active = profile.id == activeId
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 52.dp)
                    .clickable(role = Role.Button, onClickLabel = "Switch to ${profile.name}") { onSwitch(profile.id) }
                    .padding(start = 12.dp, end = 4.dp),
            ) {
                ProfileAvatar(profile.avatarPath, size = 30.dp)
                Spacer(Modifier.width(12.dp))
                Text(
                    profile.name,
                    style = RowTitleStyle,
                    color = if (active) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
                if (active) {
                    OrbitIcon(OrbitGlyph.Check, "Active profile", size = 18.dp, tint = MaterialTheme.colorScheme.primary)
                }
                IconButton(onClick = { onRename(profile) }) {
                    OrbitIcon(
                        glyph = OrbitGlyph.Edit,
                        contentDescription = "Rename ${profile.name}",
                        size = 16.dp,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.25f))
        }
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 52.dp)
                .clickable(role = Role.Button, onClick = onAdd)
                .padding(horizontal = 12.dp),
        ) {
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .size(30.dp)
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.12f)),
            ) {
                OrbitIcon(OrbitGlyph.Plus, contentDescription = null, size = 16.dp, tint = MaterialTheme.colorScheme.primary)
            }
            Spacer(Modifier.width(12.dp))
            Text("New profile", style = RowTitleStyle, modifier = Modifier.weight(1f))
        }
    }
}

/**
 * Search pill that only becomes editable when tapped. The drawer moves focus into its content
 * when it opens; a live text field there would grab that focus and pop the keyboard every
 * time the sidebar is opened. Both states share one pill so tapping it doesn't jump.
 */
@Composable
private fun SidebarSearch(
    query: String,
    onQueryChange: (String) -> Unit,
    placeholder: String,
    isDrawerOpen: Boolean,
    modifier: Modifier = Modifier,
) {
    var engaged by rememberSaveable { mutableStateOf(false) }
    var focused by remember { mutableStateOf(false) }
    val focusManager = LocalFocusManager.current
    val focusRequester = remember { FocusRequester() }

    LaunchedEffect(isDrawerOpen) {
        if (!isDrawerOpen) {
            focusManager.clearFocus()
            engaged = false
        }
    }
    LaunchedEffect(engaged) { if (engaged) focusRequester.requestFocus() }

    Box(
        contentAlignment = Alignment.CenterStart,
        modifier = modifier
            .fillMaxWidth()
            .height(48.dp)
            .sidebarButtonSurface(cornerRadius = 16f, interactive = true, focused = focused)
            .clip(ButtonShape),
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier
                .fillMaxHeight()
                .clickable(enabled = !engaged, role = Role.Button, onClickLabel = placeholder) { engaged = true }
                .padding(start = 16.dp, end = 4.dp),
        ) {
            OrbitIcon(OrbitGlyph.Search, contentDescription = null, size = 18.dp, tint = MaterialTheme.colorScheme.onSurfaceVariant)
            Spacer(Modifier.width(12.dp))
            Box(Modifier.weight(1f), contentAlignment = Alignment.CenterStart) {
                if (engaged) {
                    BasicTextField(
                        value = query,
                        onValueChange = onQueryChange,
                        singleLine = true,
                        textStyle = MaterialTheme.typography.bodyMedium.copy(color = MaterialTheme.colorScheme.onSurface),
                        cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
                        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                        keyboardActions = KeyboardActions(onSearch = { focusManager.clearFocus() }),
                        modifier = Modifier
                            .fillMaxWidth()
                            .focusRequester(focusRequester)
                            .onFocusChanged { focused = it.isFocused },
                    )
                }
                if (query.isEmpty() || !engaged) {
                    Text(
                        text = query.ifEmpty { placeholder },
                        style = MaterialTheme.typography.bodyMedium,
                        color = if (query.isEmpty()) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
            if (query.isNotEmpty()) {
                IconButton(onClick = { onQueryChange("") }) {
                    OrbitIcon(OrbitGlyph.Close, contentDescription = "Clear search", size = 16.dp)
                }
            } else {
                Spacer(Modifier.width(12.dp))
            }
        }
    }
}
