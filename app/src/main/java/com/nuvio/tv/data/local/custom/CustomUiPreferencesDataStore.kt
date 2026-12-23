package com.nuvio.tv.data.local.custom

import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.stringPreferencesKey
import com.nuvio.tv.core.config.ForkDefaults
import com.nuvio.tv.core.profile.ProfileManager
import com.nuvio.tv.data.local.ProfileDataStoreFactory
import com.nuvio.tv.domain.model.AmbientDisplayMode
import com.nuvio.tv.domain.model.PosterBorderStyle
import com.nuvio.tv.domain.model.StartupTab
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onStart
import java.io.IOException
import java.util.concurrent.ConcurrentHashMap
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Isolated profile-scoped store for all custom UI/UX preferences across Layout, Theme,
 * Ambient Trailer, and Stream Search so upstream DataStores remain 0-diff and custom keys
 * never leak into Supabase cloud sync.
 */
data class CustomUiPreferences(
    val startupTab: StartupTab = StartupTab.HOME,
    val modernSingleRowEnabled: Boolean = false,
    val gpuOffscreenCompositingEnabled: Boolean = false,
    val animationsEnabled: Boolean = true,
    val posterBorderStyle: PosterBorderStyle = PosterBorderStyle.Default,
    val ambientDisplayMode: AmbientDisplayMode = ForkDefaults.AMBIENT_DISPLAY_MODE,
    val ambientTrailerAudioEnabled: Boolean = ForkDefaults.AMBIENT_TRAILER_AUDIO_ENABLED,
    val showStreamSearch: Boolean = ForkDefaults.SHOW_STREAM_SEARCH
)

@Singleton
@OptIn(ExperimentalCoroutinesApi::class)
class CustomUiPreferencesDataStore @Inject constructor(
    private val factory: ProfileDataStoreFactory,
    private val profileManager: ProfileManager
) {
    companion object {
        const val FEATURE = "custom_ui_prefs"
        private val migratedFlagKey = booleanPreferencesKey("migrated_from_upstream_stores_v1")

        val startupTabKey = stringPreferencesKey("startup_tab")
        val modernSingleRowEnabledKey = booleanPreferencesKey("modern_single_row_enabled")
        val gpuOffscreenCompositingEnabledKey = booleanPreferencesKey("gpu_offscreen_compositing_enabled")
        val animationsEnabledKey = booleanPreferencesKey("animations_enabled")
        val posterBorderStyleKey = stringPreferencesKey("poster_border_style")
        val ambientDisplayModeKey = stringPreferencesKey("ambient_display_mode")
        val ambientTrailerAudioEnabledKey = booleanPreferencesKey("ambient_trailer_audio_enabled")
        val showStreamSearchKey = booleanPreferencesKey("show_stream_search")
    }

    private val migratedProfiles = ConcurrentHashMap.newKeySet<Int>()

    private fun store(profileId: Int = profileManager.activeProfileId.value) =
        factory.get(profileId, FEATURE)

    private suspend fun migrateLegacyIfNeeded(profileId: Int) {
        if (!migratedProfiles.add(profileId)) return
        runCatching {
            val targetStore = factory.get(profileId, FEATURE)
            if (targetStore.data.first()[migratedFlagKey] == true) return

            val layoutStore = factory.get(profileId, "layout_settings")
            val themeStore = factory.get(profileId, "theme_settings")
            val ambientStore = factory.get(profileId, "ambient_mode_settings")
            val badgeStore = factory.get(profileId, "stream_badge_settings")

            val layoutPrefs = layoutStore.data.first()
            val themePrefs = themeStore.data.first()
            val ambientPrefs = ambientStore.data.first()
            val badgePrefs = badgeStore.data.first()

            targetStore.edit { dst ->
                layoutPrefs[startupTabKey]?.let { dst[startupTabKey] = it }
                layoutPrefs[modernSingleRowEnabledKey]?.let { dst[modernSingleRowEnabledKey] = it }
                layoutPrefs[gpuOffscreenCompositingEnabledKey]?.let { dst[gpuOffscreenCompositingEnabledKey] = it }
                themePrefs[animationsEnabledKey]?.let { dst[animationsEnabledKey] = it }
                themePrefs[posterBorderStyleKey]?.let { dst[posterBorderStyleKey] = it }
                ambientPrefs[ambientDisplayModeKey]?.let { dst[ambientDisplayModeKey] = it }
                ambientPrefs[ambientTrailerAudioEnabledKey]?.let { dst[ambientTrailerAudioEnabledKey] = it }
                badgePrefs[showStreamSearchKey]?.let { dst[showStreamSearchKey] = it }
                dst[migratedFlagKey] = true
            }

            if (startupTabKey in layoutPrefs || modernSingleRowEnabledKey in layoutPrefs || gpuOffscreenCompositingEnabledKey in layoutPrefs) {
                layoutStore.edit {
                    it.remove(startupTabKey)
                    it.remove(modernSingleRowEnabledKey)
                    it.remove(gpuOffscreenCompositingEnabledKey)
                }
            }
            if (animationsEnabledKey in themePrefs || posterBorderStyleKey in themePrefs) {
                themeStore.edit {
                    it.remove(animationsEnabledKey)
                    it.remove(posterBorderStyleKey)
                }
            }
            if (ambientDisplayModeKey in ambientPrefs || ambientTrailerAudioEnabledKey in ambientPrefs) {
                ambientStore.edit {
                    it.remove(ambientDisplayModeKey)
                    it.remove(ambientTrailerAudioEnabledKey)
                }
            }
            if (showStreamSearchKey in badgePrefs) {
                badgeStore.edit { it.remove(showStreamSearchKey) }
            }
        }
    }

    val preferences: Flow<CustomUiPreferences> = profileManager.activeProfileId.flatMapLatest { pid ->
        factory.get(pid, FEATURE).data
            .onStart { migrateLegacyIfNeeded(pid) }
            .catch { e ->
                if (e is IOException) emit(emptyPreferences()) else throw e
            }
            .map(::mapPreferences)
    }.distinctUntilChanged()

    val startupTab: Flow<StartupTab> = preferences.map { it.startupTab }.distinctUntilChanged()
    val modernSingleRowEnabled: Flow<Boolean> = preferences.map { it.modernSingleRowEnabled }.distinctUntilChanged()
    val gpuOffscreenCompositingEnabled: Flow<Boolean> = preferences.map { it.gpuOffscreenCompositingEnabled }.distinctUntilChanged()
    val animationsEnabled: Flow<Boolean> = preferences.map { it.animationsEnabled }.distinctUntilChanged()
    val posterBorderStyle: Flow<PosterBorderStyle> = preferences.map { it.posterBorderStyle }.distinctUntilChanged()
    val ambientDisplayMode: Flow<AmbientDisplayMode> = preferences.map { it.ambientDisplayMode }.distinctUntilChanged()
    val ambientTrailerAudioEnabled: Flow<Boolean> = preferences.map { it.ambientTrailerAudioEnabled }.distinctUntilChanged()
    val showStreamSearch: Flow<Boolean> = preferences.map { it.showStreamSearch }.distinctUntilChanged()

    private fun mapPreferences(prefs: Preferences): CustomUiPreferences = CustomUiPreferences(
        startupTab = prefs[startupTabKey]?.let {
            runCatching { StartupTab.valueOf(it) }.getOrDefault(StartupTab.HOME)
        } ?: StartupTab.HOME,
        modernSingleRowEnabled = prefs[modernSingleRowEnabledKey] ?: false,
        gpuOffscreenCompositingEnabled = prefs[gpuOffscreenCompositingEnabledKey] ?: false,
        animationsEnabled = prefs[animationsEnabledKey] ?: true,
        posterBorderStyle = prefs[posterBorderStyleKey]?.let {
            runCatching { PosterBorderStyle.valueOf(it) }.getOrDefault(PosterBorderStyle.Default)
        } ?: PosterBorderStyle.Default,
        ambientDisplayMode = prefs[ambientDisplayModeKey]?.let {
            runCatching { AmbientDisplayMode.valueOf(it) }.getOrDefault(ForkDefaults.AMBIENT_DISPLAY_MODE)
        } ?: ForkDefaults.AMBIENT_DISPLAY_MODE,
        ambientTrailerAudioEnabled = prefs[ambientTrailerAudioEnabledKey] ?: ForkDefaults.AMBIENT_TRAILER_AUDIO_ENABLED,
        showStreamSearch = prefs[showStreamSearchKey] ?: ForkDefaults.SHOW_STREAM_SEARCH
    )

    suspend fun setStartupTab(tab: StartupTab) {
        store().edit { it[startupTabKey] = tab.name }
    }

    suspend fun setModernSingleRowEnabled(enabled: Boolean) {
        store().edit { it[modernSingleRowEnabledKey] = enabled }
    }

    suspend fun setGpuOffscreenCompositingEnabled(enabled: Boolean) {
        store().edit { it[gpuOffscreenCompositingEnabledKey] = enabled }
    }

    suspend fun setAnimationsEnabled(enabled: Boolean) {
        store().edit { it[animationsEnabledKey] = enabled }
    }

    suspend fun setPosterBorderStyle(style: PosterBorderStyle) {
        store().edit { it[posterBorderStyleKey] = style.name }
    }

    suspend fun setAmbientDisplayMode(mode: AmbientDisplayMode) {
        store().edit { it[ambientDisplayModeKey] = mode.name }
    }

    suspend fun setAmbientTrailerAudioEnabled(enabled: Boolean) {
        store().edit { it[ambientTrailerAudioEnabledKey] = enabled }
    }

    suspend fun setShowStreamSearch(enabled: Boolean) {
        store().edit { it[showStreamSearchKey] = enabled }
    }
}
