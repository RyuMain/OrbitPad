package com.example.orbitpad.ui.sidebar

import android.net.Uri
import android.provider.OpenableColumns
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.draw.scale
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import com.example.orbitpad.data.storage.CapsuleExportSummary
import com.example.orbitpad.data.storage.CapsuleRestoreSummary
import com.example.orbitpad.domain.content.DrawingPaperStyle
import com.example.orbitpad.domain.model.HomeWallpaperPreset
import com.example.orbitpad.ui.components.OrbitGlyph
import com.example.orbitpad.ui.components.OrbitIcon
import com.example.orbitpad.ui.components.OrbitDialogTitle
import com.example.orbitpad.ui.components.OrbitMotion
import com.example.orbitpad.ui.components.OrbitSurfaces
import androidx.compose.animation.animateColorAsState
import com.example.orbitpad.ui.components.OrbitalBackground
import com.example.orbitpad.ui.components.PaperBackground
import com.example.orbitpad.ui.components.PresetHomeWallpaper
import com.example.orbitpad.ui.components.presetWallpaperIsLight
import com.example.orbitpad.ui.components.SolarSystemAvatar
import com.example.orbitpad.ui.security.rememberLockManager
import com.example.orbitpad.ui.theme.orbitExtendedColors
import com.example.orbitpad.ui.theme.orbitGoldGradients
import kotlinx.coroutines.launch
import java.time.LocalDate

@Composable
internal fun CreateProfileDialog(
    onCreate: (name: String, avatar: Uri?) -> Unit,
    onDismiss: () -> Unit,
) {
    var name by rememberSaveable { mutableStateOf("") }
    var avatar by rememberSaveable { mutableStateOf<Uri?>(null) }
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) avatar = uri
    }
    val pickPhoto = { picker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = OrbitSurfaces.dialogColor(),
        title = { OrbitDialogTitle("New profile", glyph = OrbitGlyph.Plus, subtitle = "A separate space with its own notes") },
        text = {
            Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.fillMaxWidth()) {
                Box(
                    Modifier
                        .size(84.dp)
                        .clickable(onClickLabel = "Choose photo", onClick = pickPhoto),
                ) {
                    Box(
                        Modifier
                            .size(80.dp)
                            .align(Alignment.Center)
                            .clip(CircleShape)
                            .background(MaterialTheme.colorScheme.surfaceContainerHighest)
                            .border(1.dp, MaterialTheme.colorScheme.outline, CircleShape),
                    ) {
                        if (avatar != null) {
                            AsyncImage(
                                model = avatar,
                                contentDescription = "Selected photo",
                                contentScale = ContentScale.Crop,
                                modifier = Modifier.fillMaxSize(),
                            )
                        } else {
                            SolarSystemAvatar(Modifier.fillMaxSize())
                        }
                    }
                    Surface(
                        shape = CircleShape,
                        color = MaterialTheme.colorScheme.surfaceContainerHigh,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                        shadowElevation = 2.dp,
                        modifier = Modifier
                            .size(24.dp)
                            .align(Alignment.BottomEnd),
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            OrbitIcon(
                                glyph = OrbitGlyph.Edit,
                                contentDescription = null,
                                size = 13.dp,
                                tint = MaterialTheme.colorScheme.primary,
                            )
                        }
                    }
                }
                TextButton(onClick = pickPhoto) {
                    Text(if (avatar == null) "Choose photo" else "Change photo", style = MaterialTheme.typography.labelMedium)
                }
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it.take(32) },
                    label = { Text("Profile name") },
                    singleLine = true,
                    shape = RoundedCornerShape(14.dp),
                    keyboardOptions = KeyboardOptions(
                        capitalization = KeyboardCapitalization.Words,
                        imeAction = ImeAction.Done,
                    ),
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        },
        confirmButton = {
            Button(onClick = { onCreate(name, avatar) }, enabled = name.isNotBlank(), shape = RoundedCornerShape(14.dp)) {
                Text("Create")
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    )
}

@Composable
internal fun RenameProfileDialog(
    initialName: String,
    onSave: (String) -> Unit,
    onDismiss: () -> Unit,
) {
    var name by rememberSaveable(initialName) { mutableStateOf(initialName) }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = OrbitSurfaces.dialogColor(),
        title = { OrbitDialogTitle("Edit profile name", glyph = OrbitGlyph.Edit) },
        text = {
            OutlinedTextField(
                value = name,
                onValueChange = { name = it.take(32) },
                label = { Text("Profile name") },
                singleLine = true,
                shape = RoundedCornerShape(14.dp),
                keyboardOptions = KeyboardOptions(
                    capitalization = KeyboardCapitalization.Words,
                    imeAction = ImeAction.Done,
                ),
                modifier = Modifier.fillMaxWidth(),
            )
        },
        confirmButton = {
            Button(
                onClick = { onSave(name) },
                enabled = name.isNotBlank(),
                shape = RoundedCornerShape(14.dp),
            ) {
                Text("Save")
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    )
}

@Composable
internal fun TransferBackupDialog(
    onExportBackup: suspend (Uri, String) -> Result<CapsuleExportSummary>,
    onRestoreBackup: suspend (Uri, String) -> Result<CapsuleRestoreSummary>,
    onCompleteMessage: (String) -> Unit,
    onDismiss: () -> Unit,
) {
    val context = LocalContext.current
    val locks = rememberLockManager()
    val scope = rememberCoroutineScope()

    var mode by rememberSaveable { mutableIntStateOf(0) } // 0 = Save backup, 1 = Restore
    var passphrase by remember { mutableStateOf("") }
    var confirmPassphrase by remember { mutableStateOf("") }
    var showPassphrase by rememberSaveable { mutableStateOf(false) }
    var selectedRestoreUri by remember { mutableStateOf<Uri?>(null) }
    var selectedRestoreName by remember { mutableStateOf<String?>(null) }
    var busy by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }

    val saveLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("application/octet-stream"),
    ) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        busy = true
        error = null
        scope.launch {
            onExportBackup(uri, passphrase)
                .onSuccess { summary ->
                    busy = false
                    val kb = ((summary.byteSize + 1023) / 1024).coerceAtLeast(1)
                    onCompleteMessage(
                        "Saved backup: ${summary.profileCount} ${if (summary.profileCount == 1) "profile" else "profiles"}, " +
                            "${summary.noteCount} ${if (summary.noteCount == 1) "note" else "notes"} ($kb KB)",
                    )
                    onDismiss()
                }
                .onFailure { t ->
                    busy = false
                    error = t.message ?: "Couldn't save the backup file."
                }
        }
    }

    val openLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            selectedRestoreUri = uri
            selectedRestoreName = queryDisplayName(context, uri) ?: "Selected backup"
            error = null
        }
    }

    AlertDialog(
        onDismissRequest = { if (!busy) onDismiss() },
        containerColor = OrbitSurfaces.dialogColor(),
        title = { OrbitDialogTitle("Transfer & backup", glyph = OrbitGlyph.Backup, subtitle = "Encrypted .orbit capsule") },
        text = {
            Column(
                verticalArrangement = Arrangement.spacedBy(12.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
            ) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(16.dp))
                        .background(OrbitSurfaces.insetColor())
                        .padding(4.dp),
                ) {
                    ModePill(
                        label = "Save backup",
                        selected = mode == 0,
                        onClick = {
                            if (!busy) {
                                mode = 0
                                error = null
                            }
                        },
                        modifier = Modifier.weight(1f),
                    )
                    ModePill(
                        label = "Restore",
                        selected = mode == 1,
                        onClick = {
                            if (!busy) {
                                mode = 1
                                error = null
                            }
                        },
                        modifier = Modifier.weight(1f),
                    )
                }

                if (mode == 0) {
                    Text(
                        "Packages all profiles, notes, drawings, photos and home backgrounds into an encrypted .orbit file you can keep safely or move to another device. Choose a passphrase of at least 6 characters.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    PassphraseField(
                        value = passphrase,
                        onValueChange = { passphrase = it; error = null },
                        label = "Passphrase",
                        visible = showPassphrase,
                        onToggleVisible = { showPassphrase = !showPassphrase },
                        imeAction = ImeAction.Next,
                    )
                    PassphraseField(
                        value = confirmPassphrase,
                        onValueChange = { confirmPassphrase = it; error = null },
                        label = "Confirm passphrase",
                        visible = showPassphrase,
                        onToggleVisible = { showPassphrase = !showPassphrase },
                        imeAction = ImeAction.Done,
                    )
                    if (confirmPassphrase.isNotEmpty() && passphrase != confirmPassphrase) {
                        Text(
                            "Passphrases don't match.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.error,
                        )
                    }
                } else {
                    Text(
                        "Choose an encrypted .orbit backup file and enter its passphrase. Restoring replaces the current profiles and notes on this phone.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    OutlinedButton(
                        onClick = {
                            locks.allowExternalActivity()
                            openLauncher.launch(arrayOf("*/*"))
                        },
                        enabled = !busy,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        OrbitIcon(OrbitGlyph.Doc, contentDescription = null, size = 18.dp)
                        Spacer(Modifier.width(10.dp))
                        Text(selectedRestoreName ?: "Choose .orbit backup file")
                    }
                    PassphraseField(
                        value = passphrase,
                        onValueChange = { passphrase = it; error = null },
                        label = "Backup passphrase",
                        visible = showPassphrase,
                        onToggleVisible = { showPassphrase = !showPassphrase },
                        imeAction = ImeAction.Done,
                    )
                }

                if (busy) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        CircularProgressIndicator(modifier = Modifier.size(20.dp), strokeWidth = 2.dp)
                        Text(
                            if (mode == 0) "Encrypting Orbit Capsule…" else "Decrypting & restoring…",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }

                error?.let {
                    Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
                }
            }
        },
        confirmButton = {
            if (mode == 0) {
                val canSave = !busy && passphrase.length >= 6 && passphrase == confirmPassphrase
                Button(
                    onClick = {
                        locks.allowExternalActivity()
                        val stamp = LocalDate.now().toString()
                        saveLauncher.launch("orbitpad-backup-$stamp.orbit")
                    },
                    enabled = canSave,
                    shape = RoundedCornerShape(14.dp),
                ) {
                    Text("Save .orbit file")
                }
            } else {
                val canRestore = !busy && selectedRestoreUri != null && passphrase.isNotEmpty()
                Button(
                    onClick = {
                        val uri = selectedRestoreUri ?: return@Button
                        busy = true
                        error = null
                        scope.launch {
                            onRestoreBackup(uri, passphrase)
                                .onSuccess { summary ->
                                    busy = false
                                    onCompleteMessage(
                                        "Restored ${summary.profileCount} ${if (summary.profileCount == 1) "profile" else "profiles"} " +
                                            "and ${summary.noteCount} ${if (summary.noteCount == 1) "note" else "notes"}",
                                    )
                                    onDismiss()
                                }
                                .onFailure { t ->
                                    busy = false
                                    error = t.message ?: "Couldn't restore that backup."
                                }
                        }
                    },
                    enabled = canRestore,
                    shape = RoundedCornerShape(14.dp),
                ) {
                    Text("Restore backup")
                }
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss, enabled = !busy) { Text("Cancel") }
        },
    )
}

@Composable
private fun ModePill(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    // Segmented control: the selected half becomes a raised chip; colors ease between states.
    val container by animateColorAsState(
        if (selected) OrbitSurfaces.dialogColor() else Color.Transparent,
        OrbitMotion.standard(),
        label = "modePillBg",
    )
    val content by animateColorAsState(
        if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
        OrbitMotion.standard(),
        label = "modePillText",
    )
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(12.dp),
        color = container,
        border = if (selected) BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant) else null,
        shadowElevation = if (selected && !OrbitSurfaces.isDark()) 1.dp else 0.dp,
        modifier = modifier.semantics { this.selected = selected },
    ) {
        Box(contentAlignment = Alignment.Center, modifier = Modifier.padding(vertical = 10.dp)) {
            Text(label, style = MaterialTheme.typography.labelLarge, color = content)
        }
    }
}

@Composable
private fun PassphraseField(
    value: String,
    onValueChange: (String) -> Unit,
    label: String,
    visible: Boolean,
    onToggleVisible: () -> Unit,
    imeAction: ImeAction,
) {
    OutlinedTextField(
        value = value,
        onValueChange = onValueChange,
        label = { Text(label) },
        singleLine = true,
        shape = RoundedCornerShape(14.dp),
        visualTransformation = if (visible) VisualTransformation.None else PasswordVisualTransformation(),
        keyboardOptions = KeyboardOptions(
            keyboardType = KeyboardType.Password,
            autoCorrectEnabled = false,
            imeAction = imeAction,
        ),
        trailingIcon = {
            IconButton(onClick = onToggleVisible) {
                OrbitIcon(
                    glyph = if (visible) OrbitGlyph.EyeOff else OrbitGlyph.Eye,
                    contentDescription = if (visible) "Hide passphrase" else "Show passphrase",
                    size = 18.dp,
                )
            }
        },
        modifier = Modifier.fillMaxWidth(),
    )
}

private fun queryDisplayName(context: android.content.Context, uri: Uri): String? = runCatching {
    context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { cursor ->
        if (cursor.moveToFirst()) cursor.getString(0) else null
    }
}.getOrNull()

@Composable
internal fun HomeBackgroundDialog(
    currentValue: String?,
    isAstronaut: Boolean,
    astronautThemeEnabled: Boolean,
    onToggleAstronautTheme: (Boolean) -> Unit,
    onSelectPreset: (HomeWallpaperPreset?) -> Unit,
    onPickCustomPhoto: () -> Unit,
    onDismiss: () -> Unit,
) {
    val activePreset = HomeWallpaperPreset.fromStorage(currentValue)
    val isCustom = HomeWallpaperPreset.isCustomPhoto(currentValue)
    val isOrbital = currentValue == null

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = OrbitSurfaces.dialogColor(),
        title = { OrbitDialogTitle("Home background", glyph = OrbitGlyph.Image, subtitle = "Only the Home screen changes") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    BackgroundOptionTile(
                        label = "Orbital",
                        isSelected = isOrbital,
                        onClick = { onSelectPreset(null) },
                        modifier = Modifier.weight(1f),
                    ) {
                        Box(
                            Modifier
                                .fillMaxSize()
                                .background(MaterialTheme.colorScheme.background),
                        ) { OrbitalBackground(starCount = 24) }
                    }
                    BackgroundOptionTile(
                        label = HomeWallpaperPreset.NEBULA.label,
                        isSelected = activePreset == HomeWallpaperPreset.NEBULA,
                        onClick = { onSelectPreset(HomeWallpaperPreset.NEBULA) },
                        darkSurface = !presetWallpaperIsLight(),
                        modifier = Modifier.weight(1f),
                    ) { PresetHomeWallpaper(HomeWallpaperPreset.NEBULA) }
                }
                Row(
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    BackgroundOptionTile(
                        label = HomeWallpaperPreset.AURORA.label,
                        isSelected = activePreset == HomeWallpaperPreset.AURORA,
                        onClick = { onSelectPreset(HomeWallpaperPreset.AURORA) },
                        darkSurface = !presetWallpaperIsLight(),
                        modifier = Modifier.weight(1f),
                    ) { PresetHomeWallpaper(HomeWallpaperPreset.AURORA) }
                    BackgroundOptionTile(
                        label = HomeWallpaperPreset.CORONA.label,
                        isSelected = activePreset == HomeWallpaperPreset.CORONA,
                        onClick = { onSelectPreset(HomeWallpaperPreset.CORONA) },
                        darkSurface = !presetWallpaperIsLight(),
                        modifier = Modifier.weight(1f),
                    ) { PresetHomeWallpaper(HomeWallpaperPreset.CORONA) }
                }

                // Secret: Astronaut Gold doesn't appear at all until the Konami code unlocks it.
                if (isAstronaut) {
                    AstronautThemeToggleCard(
                        enabled = astronautThemeEnabled,
                        onToggle = { onToggleAstronautTheme(!astronautThemeEnabled) },
                    )
                }

                Spacer(Modifier.height(2.dp))
                OutlinedButton(
                    onClick = onPickCustomPhoto,
                    shape = RoundedCornerShape(14.dp),
                    border = BorderStroke(
                        width = if (isCustom) 1.5.dp else 1.dp,
                        color = if (isCustom) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline,
                    ),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    OrbitIcon(OrbitGlyph.Image, contentDescription = null, size = 18.dp)
                    Spacer(Modifier.width(10.dp))
                    Text(if (isCustom) "Change custom photo" else "Choose photo from device")
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("Close") } },
    )
}

@Composable
fun NoteBackgroundDialog(
    currentValue: String?,
    onSelectPreset: (HomeWallpaperPreset?) -> Unit,
    onPickCustomPhoto: () -> Unit,
    onDismiss: () -> Unit,
) {
    val activePreset = HomeWallpaperPreset.fromStorage(currentValue)
    val isCustom = HomeWallpaperPreset.isCustomPhoto(currentValue)
    val isOrbital = currentValue == null

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = OrbitSurfaces.dialogColor(),
        title = { OrbitDialogTitle("Note background", glyph = OrbitGlyph.Image, subtitle = "Theme or photo behind this note") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    BackgroundOptionTile(
                        label = "Orbital",
                        isSelected = isOrbital,
                        onClick = { onSelectPreset(null) },
                        modifier = Modifier.weight(1f),
                    ) {
                        Box(
                            Modifier
                                .fillMaxSize()
                                .background(MaterialTheme.colorScheme.background),
                        ) { OrbitalBackground(starCount = 24) }
                    }
                    BackgroundOptionTile(
                        label = HomeWallpaperPreset.NEBULA.label,
                        isSelected = activePreset == HomeWallpaperPreset.NEBULA,
                        onClick = { onSelectPreset(HomeWallpaperPreset.NEBULA) },
                        darkSurface = !presetWallpaperIsLight(),
                        modifier = Modifier.weight(1f),
                    ) { PresetHomeWallpaper(HomeWallpaperPreset.NEBULA) }
                }
                Row(
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    BackgroundOptionTile(
                        label = HomeWallpaperPreset.AURORA.label,
                        isSelected = activePreset == HomeWallpaperPreset.AURORA,
                        onClick = { onSelectPreset(HomeWallpaperPreset.AURORA) },
                        darkSurface = !presetWallpaperIsLight(),
                        modifier = Modifier.weight(1f),
                    ) { PresetHomeWallpaper(HomeWallpaperPreset.AURORA) }
                    BackgroundOptionTile(
                        label = HomeWallpaperPreset.CORONA.label,
                        isSelected = activePreset == HomeWallpaperPreset.CORONA,
                        onClick = { onSelectPreset(HomeWallpaperPreset.CORONA) },
                        darkSurface = !presetWallpaperIsLight(),
                        modifier = Modifier.weight(1f),
                    ) { PresetHomeWallpaper(HomeWallpaperPreset.CORONA) }
                }

                Spacer(Modifier.height(2.dp))
                OutlinedButton(
                    onClick = onPickCustomPhoto,
                    shape = RoundedCornerShape(14.dp),
                    border = BorderStroke(
                        width = if (isCustom) 1.5.dp else 1.dp,
                        color = if (isCustom) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline,
                    ),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    OrbitIcon(OrbitGlyph.Image, contentDescription = null, size = 18.dp)
                    Spacer(Modifier.width(10.dp))
                    Text(if (isCustom) "Change custom photo" else "Choose photo from device")
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("Close") } },
    )
}

@Composable
fun DrawingPaperDialog(
    currentStyle: DrawingPaperStyle,
    onSelect: (DrawingPaperStyle) -> Unit,
    onDismiss: () -> Unit,
) {
    val options = listOf(
        Triple(DrawingPaperStyle.THEME, "Normal theme", "Matches Deep Orbit or Daylight"),
        Triple(DrawingPaperStyle.WHITE, "White paper", "Crisp bright sheet in any theme"),
        Triple(DrawingPaperStyle.BLACK, "Black paper", "Completely black #000000 canvas"),
    )
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = OrbitSurfaces.dialogColor(),
        title = { OrbitDialogTitle("Canvas paper", glyph = OrbitGlyph.Paper, subtitle = "Only this drawing changes") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                options.forEach { (style, title, subtitle) ->
                    val isSelected = currentStyle == style
                    Surface(
                        onClick = { onSelect(style) },
                        shape = RoundedCornerShape(16.dp),
                        color = if (isSelected) MaterialTheme.colorScheme.primary.copy(alpha = 0.12f) else OrbitSurfaces.insetColor(),
                        border = BorderStroke(
                            width = if (isSelected) 2.dp else 1.dp,
                            color = if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant,
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .semantics { selected = isSelected },
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                            modifier = Modifier.padding(12.dp),
                        ) {
                            Box(
                                Modifier
                                    .size(44.dp)
                                    .clip(RoundedCornerShape(10.dp))
                                    .border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(10.dp)),
                            ) {
                                PaperBackground(ruled = false, paperStyle = style)
                            }
                            Column(Modifier.weight(1f)) {
                                Text(
                                    text = title,
                                    style = MaterialTheme.typography.titleSmall,
                                    color = MaterialTheme.colorScheme.onSurface,
                                )
                                Text(
                                    text = subtitle,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                            if (isSelected) {
                                Box(
                                    contentAlignment = Alignment.Center,
                                    modifier = Modifier
                                        .size(22.dp)
                                        .background(MaterialTheme.colorScheme.primary, CircleShape),
                                ) {
                                    OrbitIcon(
                                        OrbitGlyph.Check,
                                        contentDescription = "Selected",
                                        size = 12.dp,
                                        tint = MaterialTheme.colorScheme.onPrimary,
                                    )
                                }
                            }
                        }
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("Close") } },
    )
}

@Composable
private fun AstronautThemeToggleCard(
    enabled: Boolean,
    onToggle: () -> Unit,
) {
    val dark = OrbitSurfaces.isDark()
    val gold = remember(dark) { orbitGoldGradients(darkTheme = dark, astronautTheme = true)!! }
    val goldExt = remember(dark) { orbitExtendedColors(darkTheme = dark, astronautTheme = true) }
    val active = enabled

    Surface(
        onClick = onToggle,
        shape = RoundedCornerShape(16.dp),
        color = if (active) Color.Transparent else OrbitSurfaces.insetColor(),
        border = when {
            active -> BorderStroke(1.5.dp, Brush.linearGradient(gold.pillBorderColors))
            else -> BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
        },
        modifier = Modifier.fillMaxWidth(),
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            modifier = Modifier
                .then(
                    if (active) Modifier.background(Brush.linearGradient(gold.pillFillColors))
                    else Modifier
                )
                .padding(horizontal = 12.dp, vertical = 10.dp),
        ) {
            Canvas(
                modifier = Modifier
                    .size(44.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .border(
                        width = 1.dp,
                        brush = Brush.linearGradient(gold.cardBorderColors),
                        shape = RoundedCornerShape(12.dp),
                    ),
            ) {
                drawRect(
                    brush = Brush.linearGradient(
                        colors = gold.skyColors,
                        start = Offset.Zero,
                        end = Offset(size.width, size.height),
                    ),
                )
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(gold.skyGlowPrimary.copy(alpha = 0.65f), Color.Transparent),
                        center = Offset(size.width * 0.85f, size.height * 0.15f),
                        radius = size.maxDimension * 0.85f,
                    ),
                    radius = size.maxDimension * 0.85f,
                    center = Offset(size.width * 0.85f, size.height * 0.15f),
                )
                rotate(degrees = -22f, pivot = Offset(size.width * 0.9f, size.height * 0.1f)) {
                    drawOval(
                        color = goldExt.orbitLine.copy(alpha = 0.55f),
                        topLeft = Offset(size.width * 0.15f, -size.height * 0.2f),
                        size = Size(size.width * 1.4f, size.height * 0.7f),
                        style = Stroke(width = 1.dp.toPx()),
                    )
                }
                drawCircle(goldExt.proAccent, radius = 1.5.dp.toPx(), center = Offset(size.width * 0.28f, size.height * 0.34f))
                drawCircle(goldExt.proAccent.copy(alpha = 0.75f), radius = 1.1.dp.toPx(), center = Offset(size.width * 0.66f, size.height * 0.68f))
            }

            Column(Modifier.weight(1f)) {
                Text(
                    text = "Astronaut Gold",
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = if (enabled) "Golden gradient active" else "Off · Tap to enable",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }

            Switch(
                checked = enabled,
                onCheckedChange = null,
                modifier = Modifier.scale(0.82f),
            )
        }
    }
}

@Composable
private fun BackgroundOptionTile(
    label: String,
    isSelected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    darkSurface: Boolean = false,
    preview: @Composable () -> Unit,
) {
    val shape = RoundedCornerShape(16.dp)
    Surface(
        onClick = onClick,
        shape = shape,
        border = BorderStroke(
            width = if (isSelected) 2.dp else 1.dp,
            color = if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant,
        ),
        modifier = modifier
            .height(92.dp)
            .semantics { selected = isSelected },
    ) {
        Box(Modifier.fillMaxSize()) {
            preview()
            if (isSelected) {
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(8.dp)
                        .size(20.dp)
                        .background(MaterialTheme.colorScheme.primary, CircleShape),
                ) {
                    OrbitIcon(
                        OrbitGlyph.Check,
                        contentDescription = "Selected",
                        size = 12.dp,
                        tint = MaterialTheme.colorScheme.onPrimary,
                    )
                }
            }
            Box(
                modifier = Modifier
                    .align(Alignment.BottomStart)
                    .padding(8.dp)
                    .clip(RoundedCornerShape(8.dp))
                    .background(
                        if (darkSurface) Color.Black.copy(alpha = 0.45f)
                        else MaterialTheme.colorScheme.surface.copy(alpha = 0.82f),
                    )
                    .padding(horizontal = 8.dp, vertical = 3.dp),
            ) {
                Text(
                    text = label,
                    style = MaterialTheme.typography.labelSmall,
                    color = if (darkSurface) Color.White else MaterialTheme.colorScheme.onSurface,
                )
            }
        }
    }
}
