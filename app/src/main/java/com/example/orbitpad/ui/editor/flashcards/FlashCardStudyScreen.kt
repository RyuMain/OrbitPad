package com.example.orbitpad.ui.editor.flashcards

import android.annotation.SuppressLint
import android.content.pm.ActivityInfo
import androidx.activity.compose.BackHandler
import androidx.activity.compose.LocalActivity
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.unit.dp
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import com.example.orbitpad.ui.components.OrbitGlyph
import com.example.orbitpad.ui.components.OrbitIcon
import com.example.orbitpad.ui.components.OrbitMotion
import com.example.orbitpad.ui.theme.DeepSpace
import com.example.orbitpad.ui.theme.StarWhite
import kotlinx.coroutines.launch

/**
 * Study mode: each card blown up to fill the screen, locked to portrait. Arrows on both sides
 * (or a swipe) move through the deck, tapping a card flips it to its back, and the button at the
 * top right returns to the editor.
 */
@SuppressLint("SourceLockedOrientationActivity")
@Composable
fun FlashCardStudyScreen(
    vm: FlashCardEditorViewModel,
    isAstronaut: Boolean,
    onExit: () -> Unit,
) {
    val activity = LocalActivity.current
    val view = LocalView.current

    // Portrait while studying, with the system bars tucked away; both restored on the way out.
    DisposableEffect(activity) {
        activity?.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_PORTRAIT
        val insets = activity?.window?.let { WindowCompat.getInsetsController(it, view) }
        insets?.systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        insets?.hide(WindowInsetsCompat.Type.systemBars())
        onDispose {
            insets?.show(WindowInsetsCompat.Type.systemBars())
            // Entering from landscape recreates the activity to turn it portrait; that recreation
            // must keep the lock. Only a real exit hands rotation back to the device. (Nothing else
            // in the app locks orientation, so "unspecified" is the editor's normal state.)
            if (activity?.isChangingConfigurations != true) {
                activity?.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
            }
        }
    }
    BackHandler(onBack = onExit)

    // The deck is fixed for the session, so pages don't shift if cards change underneath.
    val deck = remember { vm.studyCards.map { it.toCard() } }
    if (deck.isEmpty()) {
        LaunchedEffect(Unit) { onExit() }
        return
    }
    val pager = rememberPagerState(initialPage = vm.studyStartIndex.coerceIn(0, deck.lastIndex)) { deck.size }
    val scope = rememberCoroutineScope()
    val goTo: (Int) -> Unit = { page ->
        scope.launch { pager.animateScrollToPage(page.coerceIn(0, deck.lastIndex), animationSpec = tween(280)) }
    }

    Box(
        Modifier
            .fillMaxSize()
            .background(DeepSpace),
    ) {
        Column(Modifier.fillMaxSize()) {
            StudyTopBar(
                position = pager.currentPage + 1,
                total = deck.size,
                onBack = onExit,
            )
            Box(
                Modifier
                    .weight(1f)
                    .fillMaxWidth(),
            ) {
                HorizontalPager(
                    state = pager,
                    beyondViewportPageCount = 1,
                    key = { deck[it].id },
                    modifier = Modifier.fillMaxSize(),
                ) { page ->
                    StudyCard(
                        card = deck[page],
                        isAstronaut = isAstronaut,
                        // Leaving a card turns it back to its front.
                        isCurrent = pager.currentPage == page,
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(horizontal = 18.dp, vertical = 8.dp),
                    )
                }
                SideArrow(
                    glyph = OrbitGlyph.Back,
                    description = "Previous card",
                    enabled = pager.currentPage > 0,
                    onClick = { goTo(pager.currentPage - 1) },
                    modifier = Modifier
                        .align(Alignment.CenterStart)
                        .padding(start = 4.dp),
                )
                SideArrow(
                    glyph = OrbitGlyph.Forward,
                    description = "Next card",
                    enabled = pager.currentPage < deck.lastIndex,
                    onClick = { goTo(pager.currentPage + 1) },
                    modifier = Modifier
                        .align(Alignment.CenterEnd)
                        .padding(end = 4.dp),
                )
            }
            val current = deck[pager.currentPage]
            Text(
                if (current.back.isNotBlank()) "Tap the card to flip it" else " ",
                style = MaterialTheme.typography.labelMedium,
                color = StarWhite.copy(alpha = 0.6f),
                modifier = Modifier
                    .align(Alignment.CenterHorizontally)
                    .navigationBarsPadding()
                    .padding(top = 6.dp, bottom = 14.dp),
            )
        }
    }
}

@Composable
private fun StudyTopBar(position: Int, total: Int, onBack: () -> Unit) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .fillMaxWidth()
            .statusBarsPadding()
            .padding(start = 20.dp, end = 12.dp, top = 8.dp, bottom = 6.dp)
            .height(48.dp),
    ) {
        Text(
            "$position / $total",
            style = MaterialTheme.typography.titleMedium,
            color = StarWhite,
            modifier = Modifier.weight(1f),
        )
        Surface(
            onClick = onBack,
            shape = RoundedCornerShape(50),
            color = Color.White.copy(alpha = 0.14f),
            contentColor = StarWhite,
            modifier = Modifier.semantics { contentDescription = "Back to editor" },
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                modifier = Modifier.padding(start = 12.dp, end = 16.dp, top = 9.dp, bottom = 9.dp),
            ) {
                OrbitIcon(OrbitGlyph.Back, contentDescription = null, size = 18.dp)
                Text("Back", style = MaterialTheme.typography.labelLarge)
            }
        }
    }
}

@Composable
private fun SideArrow(
    glyph: OrbitGlyph,
    description: String,
    enabled: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Box(
        contentAlignment = Alignment.Center,
        modifier = modifier
            .size(48.dp)
            .alpha(if (enabled) 1f else 0.3f)
            .clip(CircleShape)
            .background(Color.Black.copy(alpha = 0.45f))
            .clickable(enabled = enabled, role = Role.Button, onClickLabel = description, onClick = onClick)
            .semantics { contentDescription = description },
    ) {
        OrbitIcon(glyph, contentDescription = null, size = 22.dp, tint = StarWhite)
    }
}

/** A card that flips (quick, no bounce) between front and back when tapped. */
@Composable
private fun StudyCard(
    card: com.example.orbitpad.domain.content.FlashCard,
    isAstronaut: Boolean,
    isCurrent: Boolean,
    modifier: Modifier = Modifier,
) {
    var flipped by rememberSaveable(card.id) { mutableStateOf(false) }
    LaunchedEffect(isCurrent) { if (!isCurrent) flipped = false }
    val canFlip = card.back.isNotBlank()
    val rotation by animateFloatAsState(
        targetValue = if (flipped) 180f else 0f,
        animationSpec = OrbitMotion.standard(durationMillis = 320),
        label = "cardFlip",
    )
    val density = LocalDensity.current
    val showingBack = rotation > 90f

    Box(
        modifier = modifier
            .graphicsLayer {
                rotationY = rotation
                cameraDistance = 14f * density.density * 8f
            }
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                enabled = canFlip,
                role = Role.Button,
                onClickLabel = if (flipped) "Show front" else "Show back",
            ) { flipped = !flipped }
            .semantics { stateDescription = if (showingBack) "Back" else "Front" },
    ) {
        FlashCardFace(
            style = card.style,
            text = if (showingBack) card.back else card.front,
            placeholder = if (showingBack) "" else "Empty card",
            isAstronaut = isAstronaut,
            large = true,
            sideLabel = if (canFlip) (if (showingBack) "BACK" else "FRONT") else null,
            modifier = Modifier
                .fillMaxSize()
                // The back is drawn mirrored by the flip; turn it around so it reads normally.
                .graphicsLayer { if (showingBack) rotationY = 180f },
        )
    }
}
