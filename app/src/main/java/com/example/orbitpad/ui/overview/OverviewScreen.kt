package com.example.orbitpad.ui.overview

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.staggeredgrid.LazyVerticalStaggeredGrid
import androidx.compose.foundation.lazy.staggeredgrid.StaggeredGridCells
import androidx.compose.foundation.lazy.staggeredgrid.StaggeredGridItemSpan
import androidx.compose.foundation.lazy.staggeredgrid.items
import androidx.compose.foundation.lazy.staggeredgrid.rememberLazyStaggeredGridState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.FloatingActionButtonDefaults
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.example.orbitpad.domain.model.Note
import com.example.orbitpad.ui.components.OrbitGlyph
import com.example.orbitpad.ui.components.OrbitIcon
import com.example.orbitpad.ui.components.OrbitLogo
import com.example.orbitpad.ui.components.OrbitMotion
import com.example.orbitpad.ui.components.OrbitSearchField
import com.example.orbitpad.ui.theme.OrbitTheme
import com.example.orbitpad.ui.tour.TourInviteCard
import com.example.orbitpad.ui.tour.TourTargetId
import com.example.orbitpad.ui.tour.tourTarget
import kotlinx.coroutines.launch

@Composable
fun OverviewScreen(
    notes: List<Note>?,
    query: String,
    onQueryChange: (String) -> Unit,
    onTagClick: (String) -> Unit,
    onOpenDrawer: () -> Unit,
    onCreateNote: () -> Unit,
    onOpenNote: (Note) -> Unit,
    onColorPicked: (noteId: Long, colorKey: String?) -> Unit,
    onToggleFavorite: (Note) -> Unit,
    onToggleLock: (Note) -> Unit,
    selection: Set<Long>,
    onToggleSelected: (Long) -> Unit,
    onSelectAll: () -> Unit,
    onClearSelection: () -> Unit,
    onDeleteNote: (Long) -> Unit,
    onDeleteSelected: () -> Unit,
    snackbarHostState: SnackbarHostState,
    modifier: Modifier = Modifier,
    showTourInvite: Boolean = false,
    onStartTour: () -> Unit = {},
    onSkipTourInvite: () -> Unit = {},
    tourSampleNoteId: Long? = null,
    tourHighlightSampleCard: Boolean = false,
) {
    var searchOpen by rememberSaveable { mutableStateOf(query.isNotEmpty()) }
    val selectionMode = selection.isNotEmpty()
    val scope = rememberCoroutineScope()
    val fabRotation = remember { Animatable(0f) }
    val fabScale = remember { Animatable(1f) }
    val gridState = rememberLazyStaggeredGridState()

    val highlightNoteId = remember(notes, tourSampleNoteId, tourHighlightSampleCard) {
        if (!tourHighlightSampleCard || notes.isNullOrEmpty()) null
        else tourSampleNoteId?.takeIf { id -> notes.any { it.id == id } } ?: notes.first().id
    }

    LaunchedEffect(tourHighlightSampleCard, highlightNoteId, notes) {
        if (tourHighlightSampleCard && highlightNoteId != null && !notes.isNullOrEmpty()) {
            val noteIndex = notes.indexOfFirst { it.id == highlightNoteId }
            if (noteIndex >= 0) {
                val inviteOffset = if (showTourInvite && !selectionMode) 1 else 0
                gridState.scrollToItem(noteIndex + inviteOffset)
            }
        }
    }

    BackHandler(enabled = selectionMode, onBack = onClearSelection)

    Scaffold(
        modifier = modifier,
        containerColor = Color.Transparent,
        contentColor = MaterialTheme.colorScheme.onBackground,
        snackbarHost = { SnackbarHost(snackbarHostState) },
        topBar = {
            if (selectionMode) {
                SelectionHeader(
                    count = selection.size,
                    allSelected = notes != null && selection.size == notes.size,
                    onClose = onClearSelection,
                    onSelectAll = onSelectAll,
                    onDelete = onDeleteSelected,
                )
            } else {
                OverviewHeader(
                    searchOpen = searchOpen || query.isNotEmpty(),
                    query = query,
                    onQueryChange = onQueryChange,
                    onToggleSearch = {
                        if (searchOpen || query.isNotEmpty()) onQueryChange("")
                        searchOpen = !(searchOpen || query.isNotEmpty())
                    },
                    onOpenDrawer = onOpenDrawer,
                )
            }
        },
        floatingActionButton = {
            if (!selectionMode) {
                val gold = OrbitTheme.goldGradients
                FloatingActionButton(
                    onClick = {
                        scope.launch {
                            launch {
                                fabScale.snapTo(0.9f)
                                fabScale.animateTo(1f, OrbitMotion.pop())
                            }
                            fabRotation.animateTo(fabRotation.targetValue + 90f, OrbitMotion.standard(durationMillis = 260))
                        }
                        onCreateNote()
                    },
                    shape = CircleShape,
                    containerColor = if (gold != null) Color.Transparent else MaterialTheme.colorScheme.primaryContainer,
                    contentColor = gold?.accentContentColor ?: MaterialTheme.colorScheme.onPrimaryContainer,
                    elevation = FloatingActionButtonDefaults.elevation(0.dp, 0.dp, 0.dp, 0.dp),
                    modifier = Modifier
                        .tourTarget(TourTargetId.HOME_NEW_NOTE_FAB)
                        .graphicsLayer {
                            scaleX = fabScale.value
                            scaleY = fabScale.value
                        }
                        .then(
                            if (gold != null) {
                                Modifier
                                    .clip(CircleShape)
                                    .background(Brush.linearGradient(gold.accentFillColors))
                                    .border(1.dp, Brush.linearGradient(gold.accentBorderColors), CircleShape)
                            } else {
                                Modifier
                            },
                        ),
                ) {
                    OrbitIcon(
                        OrbitGlyph.Plus,
                        contentDescription = "New note",
                        modifier = Modifier.graphicsLayer { rotationZ = fabRotation.value },
                    )
                }
            }
        },
    ) { padding ->
        when {
            notes == null -> Unit // Loading: draw nothing rather than flash the empty state.
            notes.isEmpty() -> Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(padding),
            ) {
                AnimatedVisibility(
                    visible = showTourInvite && !selectionMode,
                    enter = expandVertically(OrbitMotion.enter()) + fadeIn(OrbitMotion.enter(durationMillis = 200)),
                    exit = shrinkVertically(OrbitMotion.exit(durationMillis = 180)) + fadeOut(OrbitMotion.exit()),
                ) {
                    TourInviteCard(
                        onStartTour = onStartTour,
                        onSkip = onSkipTourInvite,
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                    )
                }
                EmptyState(isSearching = query.isNotBlank(), modifier = Modifier.weight(1f))
            }
            else -> LazyVerticalStaggeredGrid(
                state = gridState,
                // Two columns on phones; more on tablets/foldables.
                columns = StaggeredGridCells.Adaptive(minSize = 160.dp),
                contentPadding = PaddingValues(
                    start = 16.dp,
                    end = 16.dp,
                    top = padding.calculateTopPadding() + 4.dp,
                    bottom = padding.calculateBottomPadding() + 96.dp,
                ),
                verticalItemSpacing = 12.dp,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                modifier = Modifier.fillMaxSize(),
            ) {
                if (showTourInvite && !selectionMode) {
                    item(key = "tour_invite_card", span = StaggeredGridItemSpan.FullLine) {
                        TourInviteCard(
                            onStartTour = onStartTour,
                            onSkip = onSkipTourInvite,
                            modifier = Modifier.animateItem(),
                        )
                    }
                }
                items(notes, key = { it.id }) { note ->
                    NoteCard(
                        note = note,
                        selectionMode = selectionMode,
                        selected = note.id in selection,
                        onClick = { onOpenNote(note) },
                        onToggleSelected = { onToggleSelected(note.id) },
                        onColorPicked = { onColorPicked(note.id, it) },
                        onToggleFavorite = { onToggleFavorite(note) },
                        onTagClick = onTagClick,
                        onToggleLock = { onToggleLock(note) },
                        onDelete = { onDeleteNote(note.id) },
                        modifier = Modifier
                            .animateItem()
                            .tourTarget(
                                id = TourTargetId.HOME_SAMPLE_NOTE_CARD,
                                enabled = note.id == highlightNoteId,
                            ),
                    )
                }
            }
        }
    }
}

/** Replaces the normal header while notes are selected. */
@Composable
private fun SelectionHeader(
    count: Int,
    allSelected: Boolean,
    onClose: () -> Unit,
    onSelectAll: () -> Unit,
    onDelete: () -> Unit,
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .statusBarsPadding()
            .padding(horizontal = 8.dp)
            .fillMaxWidth()
            .height(56.dp),
    ) {
        IconButton(onClick = onClose) {
            OrbitIcon(OrbitGlyph.Close, contentDescription = "Cancel selection")
        }
        Spacer(Modifier.width(4.dp))
        Text(
            text = if (count == 1) "1 selected" else "$count selected",
            style = MaterialTheme.typography.titleMedium,
            modifier = Modifier
                .weight(1f)
                .semantics { liveRegion = LiveRegionMode.Polite },
        )
        if (!allSelected) {
            TextButton(onClick = onSelectAll) { Text("Select all") }
        }
        IconButton(onClick = onDelete) {
            OrbitIcon(
                OrbitGlyph.Trash,
                contentDescription = if (count == 1) "Delete 1 note" else "Delete $count notes",
                tint = MaterialTheme.colorScheme.error,
            )
        }
    }
}

@Composable
private fun OverviewHeader(
    searchOpen: Boolean,
    query: String,
    onQueryChange: (String) -> Unit,
    onToggleSearch: () -> Unit,
    onOpenDrawer: () -> Unit,
) {
    Column(
        Modifier
            .statusBarsPadding()
            .padding(horizontal = 8.dp),
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier
                .fillMaxWidth()
                .height(56.dp),
        ) {
            IconButton(onClick = onOpenDrawer) {
                OrbitIcon(OrbitGlyph.Menu, contentDescription = "Open sidebar")
            }
            Spacer(Modifier.width(4.dp))
            OrbitLogo(size = 26.dp)
            Spacer(Modifier.width(10.dp))
            Text("OrbitPad", style = MaterialTheme.typography.titleLarge)
            Spacer(Modifier.weight(1f))
            val searchIconRotation by animateFloatAsState(
                targetValue = if (searchOpen) 90f else 0f,
                animationSpec = OrbitMotion.standard(durationMillis = 220),
                label = "searchIconSpin",
            )
            IconButton(onClick = onToggleSearch) {
                OrbitIcon(
                    glyph = if (searchOpen) OrbitGlyph.Close else OrbitGlyph.Search,
                    contentDescription = if (searchOpen) "Close search" else "Search notes",
                    modifier = Modifier.graphicsLayer { rotationZ = searchIconRotation },
                )
            }
        }
        AnimatedVisibility(
            visible = searchOpen,
            enter = expandVertically(OrbitMotion.enter()) + fadeIn(OrbitMotion.enter(durationMillis = 200)),
            exit = shrinkVertically(OrbitMotion.exit(durationMillis = 180)) + fadeOut(OrbitMotion.exit()),
        ) {
            OrbitSearchField(
                value = query,
                onValueChange = onQueryChange,
                placeholder = "Search notes",
                requestFocusOnShow = query.isEmpty(),
                modifier = Modifier.padding(start = 8.dp, end = 8.dp, bottom = 8.dp),
            )
        }
    }
}

@Composable
private fun EmptyState(isSearching: Boolean, modifier: Modifier = Modifier) {
    Box(modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier.padding(horizontal = 48.dp),
        ) {
            OrbitLogo(
                size = 72.dp,
                planetColor = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.6f),
                ringColor = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.6f),
            )
            Spacer(Modifier.height(20.dp))
            Text(
                text = if (isSearching) "No signals match your search" else "Nothing in orbit yet",
                style = MaterialTheme.typography.titleMedium,
                textAlign = TextAlign.Center,
            )
            Spacer(Modifier.height(6.dp))
            Text(
                text = if (isSearching) "Try a different word." else "Tap + to launch your first note.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
            )
        }
    }
}
