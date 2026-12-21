package com.example.orbitpad.ui.sidebar

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.waitForUpOrCancellation
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.orbitpad.ui.components.OrbitGlyph
import com.example.orbitpad.ui.components.OrbitIcon
import com.example.orbitpad.ui.components.OrbitSurfaces
import com.example.orbitpad.ui.theme.OrbitPadTheme
import kotlinx.coroutines.delay

/** Buttons on the Classic controller, with the symbol echoed on its little screen. */
internal enum class ClassicButton(val symbol: String, val label: String) {
    UP("↑", "Up"),
    DOWN("↓", "Down"),
    LEFT("←", "Left"),
    RIGHT("→", "Right"),
    SELECT("SEL", "Select"),
    START("STA", "Start"),
    B("B", "B"),
    A("A", "A"),
}

/**
 * Watches presses for ↑ ↑ ↓ ↓ ← → ← → B A. Only the most recent presses count, so a wrong press
 * never "breaks" a code already in progress further back (e.g. ↑ ↑ ↑ ↓ ↓ … still works).
 */
internal class KonamiCodeDetector {
    private val recent = ArrayDeque<ClassicButton>()

    /** Records a press; true exactly when it completes the code. */
    fun press(button: ClassicButton): Boolean {
        recent.addLast(button)
        while (recent.size > CODE.size) recent.removeFirst()
        val matched = recent.toList() == CODE
        if (matched) recent.clear()
        return matched
    }

    companion object {
        val CODE = listOf(
            ClassicButton.UP, ClassicButton.UP,
            ClassicButton.DOWN, ClassicButton.DOWN,
            ClassicButton.LEFT, ClassicButton.RIGHT,
            ClassicButton.LEFT, ClassicButton.RIGHT,
            ClassicButton.B, ClassicButton.A,
        )
    }
}

/**
 * The Field Guide's hidden "Classic" toy: a retro rectangular gamepad with pressable buttons.
 * Entering the Konami code celebrates with confetti, then calls [onSecretCode] (which unlocks
 * Astronaut Gold). It celebrates every time, even if gold was [alreadyUnlocked], just for fun.
 */
@Composable
internal fun ClassicControllerDialog(
    onDismiss: () -> Unit,
    onSecretCode: () -> Unit,
    alreadyUnlocked: Boolean = false,
) {
    val detector = remember { KonamiCodeDetector() }
    val inputs = remember { mutableStateListOf<ClassicButton>() }
    var solved by remember { mutableStateOf(false) }
    // Captured on open so the message doesn't flip when the unlock lands mid-celebration.
    val repeatVisit = remember { alreadyUnlocked }
    val haptics = LocalHapticFeedback.current
    val currentOnSecretCode by rememberUpdatedState(onSecretCode)

    LaunchedEffect(solved) {
        if (solved) {
            delay(ConfettiMillis + 150L)
            currentOnSecretCode()
        }
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        Surface(
            shape = OrbitSurfaces.DialogShape,
            color = OrbitSurfaces.dialogColor(),
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
            modifier = Modifier.fillMaxWidth(0.94f),
        ) {
            Box {
                Column(Modifier.padding(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 20.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            "Classic",
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.SemiBold,
                            modifier = Modifier
                                .weight(1f)
                                .padding(start = 6.dp),
                        )
                        IconButton(onClick = onDismiss) {
                            OrbitIcon(OrbitGlyph.Close, contentDescription = "Close", size = 20.dp)
                        }
                    }
                    Spacer(Modifier.height(6.dp))
                    InputScreen(inputs = inputs, solved = solved, repeatVisit = repeatVisit)
                    Spacer(Modifier.height(14.dp))
                    ClassicController(
                        onPress = { button ->
                            if (solved) return@ClassicController
                            haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            inputs.add(button)
                            while (inputs.size > KonamiCodeDetector.CODE.size) inputs.removeAt(0)
                            if (detector.press(button)) {
                                haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                                solved = true
                            }
                        },
                    )
                }
                // Drawn over everything; it never takes touches.
                if (solved) ConfettiBurst(Modifier.matchParentSize())
            }
        }
    }
}

/** A little LCD-style strip that echoes the last few presses. */
@Composable
private fun InputScreen(inputs: List<ClassicButton>, solved: Boolean, repeatVisit: Boolean) {
    val lcd = Color(0xFF9BBC0F)
    val ink = Color(0xFF0F380F)
    val gold = Color(0xFFFFD36A)
    val background by animateColorAsState(
        targetValue = if (solved) Color(0xFF2A2110) else Color(0xFF8BAC0F),
        label = "classicScreen",
    )
    Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier
            .fillMaxWidth()
            .height(44.dp)
            .clip(RoundedCornerShape(10.dp))
            .background(Brush.verticalGradient(listOf(lcd, background)))
            .border(2.dp, Color(0xFF3A3A3A), RoundedCornerShape(10.dp))
            .padding(horizontal = 12.dp),
    ) {
        Text(
            text = when {
                solved && repeatVisit -> "★ WELCOME BACK ★"
                solved -> "★ SECRET UNLOCKED ★"
                inputs.isEmpty() -> "PRESS ANY BUTTON"
                else -> inputs.joinToString(" ") { it.symbol }
            },
            fontFamily = FontFamily.Monospace,
            fontWeight = FontWeight.Bold,
            fontSize = 15.sp,
            letterSpacing = 1.sp,
            color = if (solved) gold else ink,
            maxLines = 1,
            textAlign = TextAlign.Center,
        )
    }
}

// Controller palette: fixed, so it looks like the real thing in both app themes.
private val ShellLight = Color(0xFFD9D7D2)
private val ShellDark = Color(0xFFB9B6B0)
private val ShellEdge = Color(0xFF8E8B85)
private val Faceplate = Color(0xFF1C1C1E)
private val PanelGray = Color(0xFFB4B1AB)
private val PanelStripe = Color(0xFF8F8C86)
private val RubberBlack = Color(0xFF151515)
private val DPadRim = Color(0xFF3A3A3D)
private val RubberPressed = Color(0xFF2E2E2E)
private val ButtonRed = Color(0xFFC8202F)
private val ButtonRedPressed = Color(0xFF8E1520)
private val LabelRed = Color(0xFFD8323F)

/** The rectangular retro controller. Everything is laid out in units of 1% of its width. */
@Composable
internal fun ClassicController(onPress: (ClassicButton) -> Unit, modifier: Modifier = Modifier) {
    BoxWithConstraints(modifier.fillMaxWidth()) {
        val u = maxWidth / 100f
        val height = u * 44f
        val density = LocalDensity.current
        fun Dp.asSp() = with(density) { this@asSp.toSp() }

        // Shell
        Box(
            Modifier
                .fillMaxWidth()
                .height(height)
                .clip(RoundedCornerShape(u * 3f))
                .background(Brush.verticalGradient(listOf(ShellLight, ShellDark)))
                .border(1.dp, ShellEdge, RoundedCornerShape(u * 3f)),
        ) {
            // Black faceplate
            Box(
                Modifier
                    .padding(u * 3.5f)
                    .fillMaxSize()
                    .clip(RoundedCornerShape(u * 1.6f))
                    .background(Faceplate),
            ) {
                // D-pad (left)
                DPad(
                    armLength = u * 9f,
                    armWidth = u * 8.5f,
                    onPress = onPress,
                    modifier = Modifier
                        .align(Alignment.CenterStart)
                        .offset(x = u * 3.5f, y = u * 2f),
                )

                // Center: stripes, then SELECT / START on a gray panel
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    modifier = Modifier
                        .align(Alignment.Center)
                        .offset(x = -u * 1.5f)
                        .width(u * 22f),
                ) {
                    repeat(3) {
                        Box(
                            Modifier
                                .fillMaxWidth()
                                .padding(vertical = u * 0.9f)
                                .height(u * 1.6f)
                                .clip(RoundedCornerShape(u * 0.8f))
                                .background(PanelStripe),
                        )
                    }
                    Spacer(Modifier.height(u * 1.5f))
                    Box(
                        Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(u * 1.6f))
                            .background(PanelGray)
                            .padding(vertical = u * 2f),
                    ) {
                        Row(
                            horizontalArrangement = Arrangement.SpaceEvenly,
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            PillButton(ClassicButton.SELECT, u, onPress, (u * 2.4f).asSp())
                            PillButton(ClassicButton.START, u, onPress, (u * 2.4f).asSp())
                        }
                    }
                }

                // B and A (right)
                Row(
                    horizontalArrangement = Arrangement.spacedBy(u * 2.5f),
                    modifier = Modifier
                        .align(Alignment.CenterEnd)
                        .offset(x = -u * 3f, y = u * 3f),
                ) {
                    RoundButton(ClassicButton.B, u, onPress, (u * 4f).asSp())
                    RoundButton(ClassicButton.A, u, onPress, (u * 4f).asSp())
                }
            }
        }
    }
}

/**
 * Fires [onPress] the moment a finger lands (like a real controller), tracks the pressed look,
 * and stays usable with TalkBack.
 */
@Composable
private fun Modifier.controllerPress(
    button: ClassicButton,
    onPress: (ClassicButton) -> Unit,
    onPressedChange: (Boolean) -> Unit,
): Modifier {
    val press by rememberUpdatedState(onPress)
    val pressedChange by rememberUpdatedState(onPressedChange)
    return this
        .semantics {
            role = Role.Button
            contentDescription = button.label
            onClick(label = button.label) {
                press(button)
                true
            }
        }
        .pointerInput(button) {
            awaitEachGesture {
                awaitFirstDown().consume()
                pressedChange(true)
                press(button)
                try {
                    waitForUpOrCancellation()?.consume()
                } finally {
                    pressedChange(false)
                }
            }
        }
}

@Composable
private fun DPad(
    armLength: Dp,
    armWidth: Dp,
    onPress: (ClassicButton) -> Unit,
    modifier: Modifier = Modifier,
) {
    val total = armLength * 2 + armWidth
    Box(modifier.size(total)) {
        // Raised rim so the black cross stands out from the black faceplate
        val rim = 1.5.dp
        Box(
            Modifier
                .align(Alignment.Center)
                .size(armWidth + rim * 2, total + rim * 2)
                .clip(RoundedCornerShape(4.dp))
                .background(DPadRim),
        )
        Box(
            Modifier
                .align(Alignment.Center)
                .size(total + rim * 2, armWidth + rim * 2)
                .clip(RoundedCornerShape(4.dp))
                .background(DPadRim),
        )
        // Center hub, so the cross reads as one piece
        Box(
            Modifier
                .align(Alignment.Center)
                .size(armWidth)
                .background(RubberBlack),
        ) {
            Box(
                Modifier
                    .align(Alignment.Center)
                    .size(armWidth * 0.42f)
                    .clip(CircleShape)
                    .background(Color(0xFF0B0B0B)),
            )
        }
        DPadArm(ClassicButton.UP, onPress, Modifier.align(Alignment.TopCenter).size(armWidth, armLength), "▲")
        DPadArm(ClassicButton.DOWN, onPress, Modifier.align(Alignment.BottomCenter).size(armWidth, armLength), "▼")
        DPadArm(ClassicButton.LEFT, onPress, Modifier.align(Alignment.CenterStart).size(armLength, armWidth), "◀")
        DPadArm(ClassicButton.RIGHT, onPress, Modifier.align(Alignment.CenterEnd).size(armLength, armWidth), "▶")
    }
}

@Composable
private fun DPadArm(button: ClassicButton, onPress: (ClassicButton) -> Unit, modifier: Modifier, arrow: String) {
    var pressed by remember { mutableStateOf(false) }
    val color by animateColorAsState(if (pressed) RubberPressed else RubberBlack, label = "dpad")
    val corner = RoundedCornerShape(
        topStart = if (button == ClassicButton.UP || button == ClassicButton.LEFT) 3.dp else 0.dp,
        topEnd = if (button == ClassicButton.UP || button == ClassicButton.RIGHT) 3.dp else 0.dp,
        bottomStart = if (button == ClassicButton.DOWN || button == ClassicButton.LEFT) 3.dp else 0.dp,
        bottomEnd = if (button == ClassicButton.DOWN || button == ClassicButton.RIGHT) 3.dp else 0.dp,
    )
    Box(
        contentAlignment = Alignment.Center,
        modifier = modifier
            .clip(corner)
            .background(color)
            .controllerPress(button, onPress) { pressed = it },
    ) {
        Text(arrow, color = Color(0xFF3C3C3C), fontSize = 9.sp)
    }
}

@Composable
private fun PillButton(
    button: ClassicButton,
    u: Dp,
    onPress: (ClassicButton) -> Unit,
    labelSize: androidx.compose.ui.unit.TextUnit,
) {
    var pressed by remember { mutableStateOf(false) }
    val scale by animateFloatAsState(if (pressed) 0.9f else 1f, label = "pillScale")
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text(
            button.label.uppercase(),
            color = LabelRed,
            fontSize = labelSize,
            fontWeight = FontWeight.Bold,
            letterSpacing = 0.5.sp,
        )
        Spacer(Modifier.height(u * 1f))
        // Recessed well, then the rubber pill
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .size(u * 8.5f, u * 4.5f)
                .clip(RoundedCornerShape(50))
                .background(PanelStripe)
                .controllerPress(button, onPress) { pressed = it },
        ) {
            Box(
                Modifier
                    .size(u * 6.8f, u * 2.6f)
                    .scale(scale)
                    .clip(RoundedCornerShape(50))
                    .background(if (pressed) RubberPressed else RubberBlack),
            )
        }
    }
}

@Composable
private fun RoundButton(
    button: ClassicButton,
    u: Dp,
    onPress: (ClassicButton) -> Unit,
    labelSize: androidx.compose.ui.unit.TextUnit,
) {
    var pressed by remember { mutableStateOf(false) }
    val scale by animateFloatAsState(if (pressed) 0.9f else 1f, label = "roundScale")
    Column(horizontalAlignment = Alignment.End) {
        // Light-gray square well around each red button
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .size(u * 13f)
                .clip(RoundedCornerShape(u * 1.6f))
                .background(Brush.verticalGradient(listOf(ShellLight, ShellDark)))
                .controllerPress(button, onPress) { pressed = it },
        ) {
            Box(
                Modifier
                    .size(u * 10.5f)
                    .scale(scale)
                    .clip(CircleShape)
                    .background(
                        Brush.radialGradient(
                            if (pressed) {
                                listOf(ButtonRedPressed, ButtonRedPressed)
                            } else {
                                listOf(Color(0xFFE5404D), ButtonRed)
                            },
                        ),
                    )
                    .border(1.dp, Color(0xFF7A0F18), CircleShape),
            )
        }
        Spacer(Modifier.height(u * 0.8f))
        Text(
            button.label,
            color = LabelRed,
            fontSize = labelSize,
            fontWeight = FontWeight.Bold,
            modifier = Modifier.padding(end = u * 0.5f),
        )
    }
}

@Preview(widthDp = 380, heightDp = 200)
@Composable
private fun ClassicControllerPreview() {
    OrbitPadTheme(darkTheme = true) {
        Box(Modifier.background(Color(0xFF101418)).padding(12.dp)) {
            ClassicController(onPress = {})
        }
    }
}
