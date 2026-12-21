package com.example.orbitpad.ui.security

import androidx.activity.compose.LocalActivity
import androidx.biometric.BiometricManager
import androidx.biometric.BiometricManager.Authenticators.BIOMETRIC_WEAK
import androidx.biometric.BiometricPrompt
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
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.core.content.ContextCompat
import androidx.fragment.app.FragmentActivity
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.orbitpad.OrbitPadApp
import com.example.orbitpad.core.security.LockManager
import com.example.orbitpad.core.security.PinResult
import com.example.orbitpad.ui.components.OrbitGlyph
import com.example.orbitpad.ui.components.OrbitIcon
import com.example.orbitpad.ui.components.OrbitDialogTitle
import com.example.orbitpad.ui.components.OrbitIconTile
import com.example.orbitpad.ui.components.OrbitMotion
import com.example.orbitpad.ui.components.OrbitOptionRow
import com.example.orbitpad.ui.components.OrbitSurfaces
import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.Switch
import androidx.compose.ui.draw.scale
import com.example.orbitpad.ui.editor.ScreenBackground
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.time.Duration.Companion.seconds

const val PIN_LENGTH = 4

@Composable
fun rememberLockManager(): LockManager {
    val context = LocalContext.current
    return remember { (context.applicationContext as OrbitPadApp).container.locks }
}

fun biometricsAvailable(context: android.content.Context): Boolean =
    BiometricManager.from(context).canAuthenticate(BIOMETRIC_WEAK) == BiometricManager.BIOMETRIC_SUCCESS

/** Shows the system fingerprint/face prompt. [onFallback] runs when the user picks "Use PIN". */
fun FragmentActivity.promptBiometric(title: String, onSuccess: () -> Unit, onFallback: () -> Unit = {}) {
    val prompt = BiometricPrompt(
        this,
        ContextCompat.getMainExecutor(this),
        object : BiometricPrompt.AuthenticationCallback() {
            override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult) = onSuccess()
            override fun onAuthenticationError(errorCode: Int, errString: CharSequence) = onFallback()
        },
    )
    prompt.authenticate(
        BiometricPrompt.PromptInfo.Builder()
            .setTitle(title)
            .setSubtitle("OrbitPad")
            .setNegativeButtonText("Use PIN")
            .setAllowedAuthenticators(BIOMETRIC_WEAK)
            .build(),
    )
}

// ── PIN pad ──────────────────────────────────────────────────────────────────

@Composable
fun PinPad(
    entered: String,
    onDigit: (Char) -> Unit,
    onBackspace: () -> Unit,
    enabled: Boolean = true,
    onBiometric: (() -> Unit)? = null,
) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Row(
            horizontalArrangement = Arrangement.spacedBy(18.dp),
            modifier = Modifier.semantics { contentDescription = "${entered.length} of $PIN_LENGTH digits entered" },
        ) {
            repeat(PIN_LENGTH) { i ->
                val filled = i < entered.length
                Box(
                    Modifier
                        .size(14.dp)
                        .clip(CircleShape)
                        .background(if (filled) MaterialTheme.colorScheme.primary else Color.Transparent)
                        .border(1.5.dp, MaterialTheme.colorScheme.primary.copy(alpha = if (filled) 1f else 0.5f), CircleShape),
                )
            }
        }
        Spacer(Modifier.height(28.dp))
        val rows = listOf("123", "456", "789")
        rows.forEach { row ->
            Row(horizontalArrangement = Arrangement.spacedBy(20.dp)) {
                row.forEach { digit -> PadKey(digit.toString(), enabled) { onDigit(digit) } }
            }
            Spacer(Modifier.height(14.dp))
        }
        Row(horizontalArrangement = Arrangement.spacedBy(20.dp), verticalAlignment = Alignment.CenterVertically) {
            if (onBiometric != null) {
                PadIcon(OrbitGlyph.Fingerprint, "Use fingerprint or face", enabled, onBiometric)
            } else {
                Spacer(Modifier.size(72.dp))
            }
            PadKey("0", enabled) { onDigit('0') }
            PadIcon(OrbitGlyph.Backspace, "Delete digit", enabled, onBackspace)
        }
    }
}

@Composable
private fun PadKey(label: String, enabled: Boolean, onClick: () -> Unit) {
    val dark = OrbitSurfaces.isDark()
    Surface(
        onClick = onClick,
        enabled = enabled,
        shape = CircleShape,
        // Daylight keys are white with an edge, so they read on both the grey lock screen and white dialogs.
        color = if (dark) MaterialTheme.colorScheme.surfaceContainerHigh else MaterialTheme.colorScheme.surfaceContainerLowest,
        border = if (dark) null else BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = Modifier.size(72.dp),
    ) {
        Box(contentAlignment = Alignment.Center) {
            Text(label, style = MaterialTheme.typography.headlineSmall)
        }
    }
}

@Composable
private fun PadIcon(glyph: OrbitGlyph, description: String, enabled: Boolean, onClick: () -> Unit) {
    Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier
            .size(72.dp)
            .clip(CircleShape)
            .clickable(enabled = enabled, role = Role.Button, onClickLabel = description, onClick = onClick),
    ) {
        OrbitIcon(glyph, contentDescription = description, size = 28.dp)
    }
}

// ── Unlock ───────────────────────────────────────────────────────────────────

/** PIN pad (+ biometric shortcut) that calls [onUnlocked] once the vault PIN is verified. */
@Composable
fun UnlockPanel(
    title: String,
    onUnlocked: () -> Unit,
    autoPromptBiometric: Boolean = true,
) {
    val locks = rememberLockManager()
    val context = LocalContext.current
    val activity = LocalActivity.current as? FragmentActivity
    val scope = rememberCoroutineScope()
    val biometricEnabled by locks.biometricEnabled.collectAsStateWithLifecycle(initialValue = false)
    val canBiometric = biometricEnabled && activity != null && biometricsAvailable(context)

    var entered by remember { mutableStateOf("") }
    var message by remember { mutableStateOf<String?>(null) }
    var lockedUntil by remember { mutableLongStateOf(0L) }
    var lockoutLoaded by remember { mutableStateOf(false) }
    var now by remember { mutableLongStateOf(System.currentTimeMillis()) }

    val launchBiometric = {
        activity?.promptBiometric(title = title, onSuccess = onUnlocked)
        Unit
    }

    LaunchedEffect(Unit) {
        lockedUntil = locks.lockedOutUntil()
        lockoutLoaded = true
    }
    LaunchedEffect(canBiometric, lockoutLoaded, lockedUntil) {
        if (canBiometric && autoPromptBiometric && lockoutLoaded && lockedUntil <= System.currentTimeMillis()) {
            launchBiometric()
        }
    }
    LaunchedEffect(lockedUntil) {
        while (lockedUntil > System.currentTimeMillis()) {
            now = System.currentTimeMillis()
            delay(1.seconds)
        }
        now = System.currentTimeMillis()
    }
    val lockedOut = lockedUntil > now

    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text(
            text = when {
                lockedOut -> "Too many attempts. Try again in ${((lockedUntil - now) / 1000) + 1}s"
                message != null -> message!!
                else -> "Enter your vault PIN"
            },
            style = MaterialTheme.typography.bodyMedium,
            color = if (lockedOut || message != null) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
            modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
        )
        Spacer(Modifier.height(24.dp))
        PinPad(
            entered = entered,
            enabled = !lockedOut,
            onBiometric = if (canBiometric && !lockedOut) launchBiometric else null,
            onBackspace = { entered = entered.dropLast(1) },
            onDigit = { d ->
                if (entered.length < PIN_LENGTH) entered += d
                if (entered.length == PIN_LENGTH) {
                    val pin = entered
                    scope.launch {
                        when (val result = locks.checkPin(pin)) {
                            PinResult.Success -> onUnlocked()
                            is PinResult.Wrong -> message = "Wrong PIN. ${result.attemptsBeforeLockout} tries before a short lockout."
                            is PinResult.LockedOut -> lockedUntil = result.untilMillis
                        }
                        entered = ""
                    }
                }
            },
        )
    }
}

// ── First-time setup ─────────────────────────────────────────────────────────

/** Choose a PIN (entered twice), then optionally turn on fingerprint/face unlock. */
@Composable
fun PinSetupPanel(onDone: () -> Unit, heading: String = "Create your vault PIN") {
    val locks = rememberLockManager()
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var first by rememberSaveable { mutableStateOf<String?>(null) }
    var entered by remember { mutableStateOf("") }
    var message by remember { mutableStateOf<String?>(null) }
    var askBiometric by rememberSaveable { mutableStateOf(false) }

    Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.padding(horizontal = 24.dp)) {
        if (askBiometric) {
            OrbitIcon(OrbitGlyph.Fingerprint, contentDescription = null, size = 48.dp, tint = MaterialTheme.colorScheme.primary)
            Spacer(Modifier.height(16.dp))
            Text("Unlock with fingerprint or face too?", style = MaterialTheme.typography.titleMedium, textAlign = TextAlign.Center)
            Spacer(Modifier.height(6.dp))
            Text(
                "Your PIN always works as a backup.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
            )
            Spacer(Modifier.height(24.dp))
            Button(onClick = { scope.launch { locks.setBiometricEnabled(true); onDone() } }, modifier = Modifier.fillMaxWidth()) {
                Text("Use fingerprint or face")
            }
            OutlinedButton(onClick = { scope.launch { locks.setBiometricEnabled(false); onDone() } }, modifier = Modifier.fillMaxWidth()) {
                Text("PIN only")
            }
            return@Column
        }

        Text(if (first == null) heading else "Enter it again to confirm", style = MaterialTheme.typography.titleMedium, textAlign = TextAlign.Center)
        Spacer(Modifier.height(6.dp))
        Text(
            message ?: "4 digits. It locks Airlock and locked notes. There's no way to recover it, so pick one you'll remember.",
            style = MaterialTheme.typography.bodySmall,
            color = if (message != null) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
        )
        Spacer(Modifier.height(24.dp))
        PinPad(
            entered = entered,
            onBackspace = { entered = entered.dropLast(1) },
            onDigit = { d ->
                if (entered.length < PIN_LENGTH) entered += d
                if (entered.length == PIN_LENGTH) {
                    val pin = entered
                    entered = ""
                    when {
                        first == null -> {
                            first = pin
                            message = null
                        }
                        first == pin -> scope.launch {
                            locks.setPin(pin)
                            if (biometricsAvailable(context)) askBiometric = true else onDone()
                        }
                        else -> {
                            first = null
                            message = "Those didn't match. Let's try again."
                        }
                    }
                }
            },
        )
    }
}

// ── Composite screens ────────────────────────────────────────────────────────

/** Full-screen gate shown in place of a locked note's editor. */
@Composable
fun LockGate(title: String, onUnlocked: () -> Unit, onBack: () -> Unit) {
    val locks = rememberLockManager()
    val hasPin by locks.hasPin.collectAsStateWithLifecycle()

    Box(Modifier.fillMaxSize()) {
        ScreenBackground()
        IconButton(onClick = onBack, modifier = Modifier.statusBarsPadding().padding(8.dp)) {
            OrbitIcon(OrbitGlyph.Back, contentDescription = "Back to notes")
        }
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
            modifier = Modifier
                .fillMaxSize()
                .padding(24.dp),
        ) {
            OrbitIcon(OrbitGlyph.Shield, contentDescription = null, size = 44.dp, tint = MaterialTheme.colorScheme.primary)
            Spacer(Modifier.height(10.dp))
            Text(title.ifBlank { "Sealed note" }, style = MaterialTheme.typography.titleLarge, textAlign = TextAlign.Center)
            Spacer(Modifier.height(24.dp))
            if (hasPin) UnlockPanel(title = "Unlock ${title.ifBlank { "note" }}", onUnlocked = onUnlocked)
            else PinSetupPanel(onDone = onUnlocked)
        }
    }
}

/** Dialog that asks for the PIN/biometrics before a sensitive action (e.g. deleting a locked note). */
@Composable
fun AuthDialog(reason: String, onAuthenticated: () -> Unit, onDismiss: () -> Unit) {
    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Surface(
            shape = OrbitSurfaces.DialogShape,
            color = OrbitSurfaces.dialogColor(),
            modifier = Modifier.padding(20.dp),
        ) {
            Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.padding(24.dp)) {
                OrbitIconTile(size = 44.dp) {
                    OrbitIcon(OrbitGlyph.Shield, contentDescription = null, size = 22.dp, tint = MaterialTheme.colorScheme.primary)
                }
                Spacer(Modifier.height(12.dp))
                Text(reason, style = MaterialTheme.typography.titleMedium, textAlign = TextAlign.Center)
                Spacer(Modifier.height(16.dp))
                UnlockPanel(title = reason, onUnlocked = onAuthenticated)
                Spacer(Modifier.height(8.dp))
                androidx.compose.material3.TextButton(onClick = onDismiss) { Text("Cancel") }
            }
        }
    }
}

/** Vault settings: set or change the PIN and toggle biometrics. */
@Composable
fun VaultSettingsDialog(onDismiss: () -> Unit) {
    val locks = rememberLockManager()
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val hasPin by locks.hasPin.collectAsStateWithLifecycle()
    val biometricEnabled by locks.biometricEnabled.collectAsStateWithLifecycle(initialValue = false)
    // CHOOSE → (VERIFY →) SETUP
    var stage by rememberSaveable { mutableStateOf(if (hasPin) "menu" else "setup") }

    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Surface(
            shape = OrbitSurfaces.DialogShape,
            color = OrbitSurfaces.dialogColor(),
            modifier = Modifier
                .padding(20.dp)
                .animateContentSize(OrbitMotion.standard(240)),
        ) {
            Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.padding(24.dp)) {
                when (stage) {
                    "verify" -> {
                        Text("Confirm your current PIN", style = MaterialTheme.typography.titleMedium)
                        Spacer(Modifier.height(16.dp))
                        UnlockPanel(title = "Change vault PIN", autoPromptBiometric = false, onUnlocked = { stage = "setup" })
                    }
                    "setup" -> PinSetupPanel(
                        heading = if (hasPin) "Choose a new PIN" else "Create your vault PIN",
                        onDone = onDismiss,
                    )
                    else -> Column(Modifier.widthIn(max = 360.dp)) {
                        OrbitDialogTitle("Vault & PIN", glyph = OrbitGlyph.Shield, subtitle = "Guards Airlock and locked notes")
                        Spacer(Modifier.height(20.dp))
                        Surface(
                            shape = RoundedCornerShape(18.dp),
                            color = OrbitSurfaces.insetColor(),
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Column(Modifier.padding(4.dp)) {
                                OrbitOptionRow(
                                    glyph = OrbitGlyph.Lock,
                                    title = "Change PIN",
                                    subtitle = "Confirm your current PIN first",
                                    onClick = { stage = "verify" },
                                )
                                if (biometricsAvailable(context)) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(14.dp),
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clip(RoundedCornerShape(16.dp))
                                            .clickable(role = Role.Switch) {
                                                scope.launch { locks.setBiometricEnabled(!biometricEnabled) }
                                            }
                                            .padding(horizontal = 10.dp, vertical = 8.dp),
                                    ) {
                                        OrbitIconTile {
                                            OrbitIcon(OrbitGlyph.Fingerprint, contentDescription = null, size = 18.dp, tint = MaterialTheme.colorScheme.primary)
                                        }
                                        Column(Modifier.weight(1f)) {
                                            Text("Fingerprint & face", style = MaterialTheme.typography.bodyLarge)
                                            Text(
                                                if (biometricEnabled) "On · PIN still works" else "Off",
                                                style = MaterialTheme.typography.bodySmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            )
                                        }
                                        Switch(checked = biometricEnabled, onCheckedChange = null, modifier = Modifier.scale(0.82f))
                                    }
                                }
                            }
                        }
                        Spacer(Modifier.height(14.dp))
                        Text(
                            "Forgotten PINs can't be recovered: locked notes stay sealed. Everything stays on this device.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(horizontal = 4.dp),
                        )
                        Spacer(Modifier.height(8.dp))
                        androidx.compose.material3.TextButton(
                            onClick = onDismiss,
                            modifier = Modifier.align(Alignment.End),
                        ) { Text("Done") }
                    }
                }
            }
        }
    }
}
