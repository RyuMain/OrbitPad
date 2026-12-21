package com.example.orbitpad.data.repository

import android.content.Context
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.orbitpad.domain.content.ChecklistTemplate
import com.example.orbitpad.domain.content.ChecklistTemplateCodec
import com.example.orbitpad.domain.content.TitleStyle
import com.example.orbitpad.domain.content.TitleStyleCodec
import com.example.orbitpad.domain.repository.SettingsRepository
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map

private val Context.settingsStore by preferencesDataStore(name = "orbit_settings")

/** Non-sensitive UI preferences only (including the secret gold unlock). Notes never go here. */
class DataStoreSettingsRepository(context: Context) : SettingsRepository {

    private val store = context.applicationContext.settingsStore

    override val darkTheme: Flow<Boolean> =
        store.data.map { it[DARK_THEME] ?: true }.distinctUntilChanged()

    override val astronautThemeEnabled: Flow<Boolean> =
        store.data.map { it[ASTRONAUT_THEME] ?: false }.distinctUntilChanged()

    override val activeProfileId: Flow<Long?> =
        store.data.map { it[ACTIVE_PROFILE] }.distinctUntilChanged()

    override val goldUnlocked: Flow<Boolean> =
        store.data.map { it[GOLD_UNLOCKED] ?: false }.distinctUntilChanged()

    override val homeWallpaperPath: Flow<String?> =
        store.data.map { it[HOME_WALLPAPER] }.distinctUntilChanged()

    override val defaultTitleStyle: Flow<TitleStyle> =
        store.data.map { TitleStyleCodec.decode(it[DEFAULT_TITLE_STYLE]) }.distinctUntilChanged()

    override val checklistTemplates: Flow<List<ChecklistTemplate>> =
        store.data.map { ChecklistTemplateCodec.decodeList(it[CHECKLIST_TEMPLATES]) }.distinctUntilChanged()

    override val airlockSkipBoxesPrompt: Flow<Boolean> =
        store.data.map { it[AIRLOCK_SKIP_BOXES_PROMPT] ?: false }.distinctUntilChanged()

    override val guidedTourOffered: Flow<Boolean> =
        store.data.map { it[GUIDED_TOUR_OFFERED] ?: false }.distinctUntilChanged()

    override val biometricEnabled: Flow<Boolean> =
        store.data.map { it[BIOMETRIC] ?: false }.distinctUntilChanged()

    override suspend fun setBiometricEnabled(enabled: Boolean) {
        store.edit { it[BIOMETRIC] = enabled }
    }

    override suspend fun pinThrottle(): Pair<Int, Long> {
        val prefs = store.data.first()
        return (prefs[PIN_FAILURES] ?: 0) to (prefs[PIN_LOCKED_UNTIL] ?: 0L)
    }

    override suspend fun setPinThrottle(failures: Int, lockedUntil: Long) {
        store.edit {
            it[PIN_FAILURES] = failures
            it[PIN_LOCKED_UNTIL] = lockedUntil
        }
    }

    override suspend fun setDarkTheme(dark: Boolean) {
        store.edit { it[DARK_THEME] = dark }
    }

    override suspend fun setAstronautThemeEnabled(enabled: Boolean) {
        store.edit { it[ASTRONAUT_THEME] = enabled }
    }

    override suspend fun setActiveProfile(profileId: Long) {
        store.edit { it[ACTIVE_PROFILE] = profileId }
    }

    override suspend fun setGoldUnlocked(unlocked: Boolean) {
        store.edit { it[GOLD_UNLOCKED] = unlocked }
    }

    override suspend fun setHomeWallpaperPath(path: String?) {
        store.edit {
            if (path == null) it.remove(HOME_WALLPAPER) else it[HOME_WALLPAPER] = path
        }
    }

    override suspend fun setDefaultTitleStyle(style: TitleStyle) {
        val encoded = TitleStyleCodec.encode(style)
        store.edit {
            if (encoded == null) it.remove(DEFAULT_TITLE_STYLE) else it[DEFAULT_TITLE_STYLE] = encoded
        }
    }

    override suspend fun setChecklistTemplates(templates: List<ChecklistTemplate>) {
        store.edit {
            if (templates.isEmpty()) {
                it.remove(CHECKLIST_TEMPLATES)
            } else {
                it[CHECKLIST_TEMPLATES] = ChecklistTemplateCodec.encodeList(templates)
            }
        }
    }

    override suspend fun setAirlockSkipBoxesPrompt(skip: Boolean) {
        store.edit { it[AIRLOCK_SKIP_BOXES_PROMPT] = skip }
    }

    override suspend fun setGuidedTourOffered(offered: Boolean) {
        store.edit { it[GUIDED_TOUR_OFFERED] = offered }
    }

    private companion object {
        val DARK_THEME = booleanPreferencesKey("dark_theme")
        val ASTRONAUT_THEME = booleanPreferencesKey("astronaut_theme_enabled")
        val ACTIVE_PROFILE = longPreferencesKey("active_profile_id")
        // Never rename: the unlock must survive app updates.
        val GOLD_UNLOCKED = booleanPreferencesKey("gold_theme_unlocked")
        val HOME_WALLPAPER = stringPreferencesKey("home_wallpaper_path")
        val DEFAULT_TITLE_STYLE = stringPreferencesKey("default_title_style")
        // Original key name, kept so saved templates survive the Shopping List -> Checklist rename.
        val CHECKLIST_TEMPLATES = stringPreferencesKey("shopping_list_templates")
        val AIRLOCK_SKIP_BOXES_PROMPT = booleanPreferencesKey("airlock_skip_boxes_prompt")
        val GUIDED_TOUR_OFFERED = booleanPreferencesKey("guided_tour_offered")
        val BIOMETRIC = booleanPreferencesKey("biometric_unlock")
        val PIN_FAILURES = intPreferencesKey("pin_failures")
        val PIN_LOCKED_UNTIL = longPreferencesKey("pin_locked_until")
    }
}
