package com.example.orbitpad.ui

import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.orbitpad.BuildConfig
import com.example.orbitpad.data.storage.CapsuleExportSummary
import com.example.orbitpad.data.storage.CapsuleRestoreSummary
import com.example.orbitpad.di.AppContainer
import com.example.orbitpad.domain.content.TitleStyle
import com.example.orbitpad.domain.model.HomeWallpaperPreset
import com.example.orbitpad.domain.model.NoteTemplate
import com.example.orbitpad.domain.model.Profile
import com.example.orbitpad.domain.usecase.CreateProfileUseCase
import com.example.orbitpad.ui.tour.GuidedTourPhase
import com.example.orbitpad.ui.tour.GuidedTourSampleNote
import com.example.orbitpad.ui.tour.GuidedTourStateMachine
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

data class AppUiState(
    val darkTheme: Boolean = true,
    val astronautThemeEnabled: Boolean = false,
    val homeWallpaperPath: String? = null,
    val defaultTitleStyle: TitleStyle = TitleStyle.Empty,
    val profiles: List<Profile> = emptyList(),
    val activeProfile: Profile? = null,
    /**
     * Secret Astronaut Gold unlock (Konami code). App-wide: every profile shows the Astronaut
     * title and can use the gold themes once it's entered on any of them.
     */
    val goldUnlocked: Boolean = false,
    val debugAllowLockedScreenshots: Boolean = BuildConfig.DEBUG && BuildConfig.ENABLE_DEBUG_PRO_TOGGLE,
    val guidedTourOffered: Boolean = true,
    /** False until saved settings arrive; the UI waits so Daylight users don't see a dark flash. */
    val loaded: Boolean = false,
) {
    val debugToggleAvailable: Boolean get() = BuildConfig.DEBUG && BuildConfig.ENABLE_DEBUG_PRO_TOGGLE
    val isAstronautThemeActive: Boolean get() = goldUnlocked && astronautThemeEnabled
}

private data class AppearanceSettings(
    val darkTheme: Boolean,
    val astronautThemeEnabled: Boolean,
    val homeWallpaperPath: String?,
    val defaultTitleStyle: TitleStyle,
)

private data class TourAndDebugSettings(
    val guidedTourOffered: Boolean,
    val debugAllowLockedScreenshots: Boolean,
)

/** App-wide state: theme, profiles and the secret Astronaut unlock. Backs the sidebar. */
class AppViewModel(private val c: AppContainer) : ViewModel() {

    private val debugAllowLockedScreenshots =
        MutableStateFlow(BuildConfig.DEBUG && BuildConfig.ENABLE_DEBUG_PRO_TOGGLE)
    private val localMessages = MutableSharedFlow<String>(extraBufferCapacity = 4)
    private val tourMachine = GuidedTourStateMachine(c.settings)
    private var startingTour = false

    val tourPhase: StateFlow<GuidedTourPhase> = tourMachine.phase

    /** One-shot user messages (status, errors) for a snackbar. */
    val messages: Flow<String> = localMessages

    private val profileState = combine(c.profiles.observeProfiles(), c.settings.activeProfileId) { list, id ->
        list to list.firstOrNull { it.id == id }
    }

    private val appearanceState = combine(
        c.settings.darkTheme,
        c.settings.astronautThemeEnabled,
        c.settings.homeWallpaperPath,
        c.settings.defaultTitleStyle,
        ::AppearanceSettings,
    )

    val uiState: StateFlow<AppUiState> = combine(
        appearanceState,
        profileState,
        c.settings.goldUnlocked,
        combine(
            c.settings.guidedTourOffered,
            debugAllowLockedScreenshots,
            ::TourAndDebugSettings,
        ),
    ) { appearance, (profiles, active), goldUnlocked, misc ->
        val debugBypassEnabled =
            BuildConfig.DEBUG && BuildConfig.ENABLE_DEBUG_PRO_TOGGLE && misc.debugAllowLockedScreenshots
        AppUiState(
            darkTheme = appearance.darkTheme,
            astronautThemeEnabled = appearance.astronautThemeEnabled,
            homeWallpaperPath = appearance.homeWallpaperPath,
            defaultTitleStyle = appearance.defaultTitleStyle,
            profiles = profiles,
            activeProfile = active,
            goldUnlocked = goldUnlocked,
            debugAllowLockedScreenshots = debugBypassEnabled,
            guidedTourOffered = misc.guidedTourOffered,
            loaded = true,
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), AppUiState())

    init {
        // Guarantee there is always a valid active profile (first launch, or the active one vanished).
        viewModelScope.launch {
            combine(c.profiles.observeProfiles(), c.settings.activeProfileId, ::Pair).collect { (list, activeId) ->
                when {
                    list.isEmpty() ->
                        c.settings.setActiveProfile(c.profiles.createProfile(CreateProfileUseCase.DEFAULT_NAME, null))
                    list.none { it.id == activeId } -> c.settings.setActiveProfile(list.first().id)
                }
            }
        }
    }

    fun setDarkTheme(dark: Boolean) = launch { c.settings.setDarkTheme(dark) }

    fun setAstronautThemeEnabled(enabled: Boolean) = launch { c.settings.setAstronautThemeEnabled(enabled) }

    fun setHomeWallpaper(uri: Uri) = launch {
        val old = c.settings.homeWallpaperPath.first()
        val path = c.homeWallpapers.import(uri)
        if (path == null) {
            localMessages.tryEmit("Couldn't import that image.")
            return@launch
        }
        c.settings.setHomeWallpaperPath(path)
        c.homeWallpapers.delete(old)
    }

    fun setHomeWallpaperPreset(preset: HomeWallpaperPreset?) = launch {
        val old = c.settings.homeWallpaperPath.first()
        c.settings.setHomeWallpaperPath(preset?.key)
        c.homeWallpapers.delete(old)
    }

    fun setDefaultTitleStyle(style: TitleStyle) = launch {
        c.settings.setDefaultTitleStyle(style)
    }

    fun switchProfile(profileId: Long) = launch { c.settings.setActiveProfile(profileId) }

    fun createProfile(name: String, avatarUri: Uri?) = launch {
        val avatarPath = avatarUri?.let { c.avatars.import(it) }
        c.settings.setActiveProfile(c.createProfile(name, avatarPath))
    }

    fun renameProfile(profileId: Long, name: String) = launch {
        c.profiles.updateName(profileId, CreateProfileUseCase.normalizeName(name))
    }

    fun changeAvatar(profileId: Long, uri: Uri) = launch {
        val old = c.profiles.getProfile(profileId)?.avatarPath
        val path = c.avatars.import(uri)
        if (path == null) {
            localMessages.tryEmit("Couldn't import that image.")
            return@launch
        }
        c.profiles.updateAvatar(profileId, path)
        c.avatars.delete(old)
    }

    suspend fun exportBackup(uri: Uri, passphrase: String): Result<CapsuleExportSummary> =
        runCatching { c.capsule.exportToUri(uri, passphrase) }

    suspend fun restoreBackup(uri: Uri, passphrase: String): Result<CapsuleRestoreSummary> =
        runCatching { c.capsule.restoreFromUri(uri, passphrase) }

    fun showMessage(message: String) {
        localMessages.tryEmit(message)
    }

    /**
     * Konami code entered on the Classic controller. Unlocks Astronaut Gold for every profile,
     * forever, and switches it on so the reveal is immediate. Re-entering it still celebrates.
     */
    fun unlockGold() = launch {
        if (c.settings.goldUnlocked.first()) {
            localMessages.tryEmit("★ Welcome back, Astronaut! Astronaut Gold is yours for good. ★")
            return@launch
        }
        c.settings.setGoldUnlocked(true)
        c.settings.setAstronautThemeEnabled(true)
        localMessages.tryEmit("★ Secret unlocked: Astronaut Gold. Welcome aboard, Astronaut! ★")
    }

    /** Debug builds only: flip the unlock to test both states. */
    fun setDebugGoldUnlocked(unlocked: Boolean) {
        if (BuildConfig.DEBUG && BuildConfig.ENABLE_DEBUG_PRO_TOGGLE) launch { c.settings.setGoldUnlocked(unlocked) }
    }

    fun setDebugAllowLockedScreenshots(allowed: Boolean) {
        if (BuildConfig.DEBUG && BuildConfig.ENABLE_DEBUG_PRO_TOGGLE) {
            debugAllowLockedScreenshots.value = allowed
        }
    }

    fun dismissGuidedTourOffer() = launch { tourMachine.skipOffer() }

    fun startGuidedTour() {
        if (startingTour || tourMachine.isActive) return
        startingTour = true
        viewModelScope.launch {
            try {
                val profileId = c.settings.activeProfileId.first() ?: run {
                    localMessages.tryEmit("Couldn't start the tour. Pick a profile first.")
                    return@launch
                }
                val noteId = c.notes.createNote(
                    profileId = profileId,
                    template = NoteTemplate.STANDARD,
                    title = GuidedTourSampleNote.TITLE,
                    body = GuidedTourSampleNote.buildBody(),
                )
                c.notes.updateContent(
                    noteId = noteId,
                    title = GuidedTourSampleNote.TITLE,
                    body = GuidedTourSampleNote.buildBody(),
                    content = GuidedTourSampleNote.buildContentJson(),
                )
                tourMachine.start(noteId)
            } finally {
                startingTour = false
            }
        }
    }

    fun tourNext() {
        tourMachine.next()
    }

    fun tourBack() {
        tourMachine.back()
    }

    /** Skip goes to the ending card so the user still decides about the sample note. */
    fun tourSkip() {
        tourMachine.skipToEnding()
    }

    fun tourComplete(keepSampleNote: Boolean) {
        val deleteId = tourMachine.complete(keepSampleNote)
        if (deleteId != null) {
            launch {
                c.notes.softDelete(listOf(deleteId))
                c.notes.purgeDeleted(listOf(deleteId))
            }
        }
    }

    fun cancelTourIfNoteMissing(noteId: Long) {
        val active = tourMachine.phase.value as? GuidedTourPhase.Active ?: return
        if (active.sampleNoteId == noteId) {
            tourMachine.skipTour()
        }
    }

    private fun launch(block: suspend () -> Unit) {
        viewModelScope.launch { block() }
    }
}
