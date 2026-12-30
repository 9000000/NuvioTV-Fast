package com.nuvio.tv.ui.screens.settings.fork

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.nuvio.tv.data.local.AmbientModeDataStore
import com.nuvio.tv.data.local.LayoutPreferenceDataStore
import com.nuvio.tv.data.local.custom.CustomUiPreferences
import com.nuvio.tv.data.local.custom.CustomUiPreferencesDataStore
import com.nuvio.tv.domain.model.AmbientDisplayMode
import com.nuvio.tv.domain.model.PosterBorderStyle
import com.nuvio.tv.domain.model.SidebarGlass
import com.nuvio.tv.domain.model.StartupTab
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import javax.inject.Inject

/**
 * Isolated ViewModel for Fast UI & Tweaks and Ambient Trailer Mode inside the Extensions hub (3B),
 * backed by [CustomUiPreferencesDataStore].
 */
@HiltViewModel
class FastUiTweaksViewModel @Inject constructor(
    private val customUiPreferencesDataStore: CustomUiPreferencesDataStore,
    private val ambientModeDataStore: AmbientModeDataStore,
    private val layoutPreferenceDataStore: LayoutPreferenceDataStore
) : ViewModel() {

    val preferences: Flow<CustomUiPreferences> = customUiPreferencesDataStore.preferences
    val ambientEnabled: Flow<Boolean> = ambientModeDataStore.settings.map { it.enabled }
    val modernSidebarBlurEnabled: Flow<Boolean> =
        layoutPreferenceDataStore.modernSidebarGlass.map { it != SidebarGlass.NONE }

    fun setAnimationsEnabled(enabled: Boolean) {
        viewModelScope.launch { customUiPreferencesDataStore.setAnimationsEnabled(enabled) }
    }

    fun setGpuOffscreenCompositingEnabled(enabled: Boolean) {
        viewModelScope.launch { customUiPreferencesDataStore.setGpuOffscreenCompositingEnabled(enabled) }
    }

    fun setPosterBorderStyle(style: PosterBorderStyle) {
        viewModelScope.launch { customUiPreferencesDataStore.setPosterBorderStyle(style) }
    }

    fun setModernSingleRowEnabled(enabled: Boolean) {
        viewModelScope.launch { customUiPreferencesDataStore.setModernSingleRowEnabled(enabled) }
    }

    fun setStartupTab(tab: StartupTab) {
        viewModelScope.launch { customUiPreferencesDataStore.setStartupTab(tab) }
    }

    fun setShowStreamSearch(enabled: Boolean) {
        viewModelScope.launch { customUiPreferencesDataStore.setShowStreamSearch(enabled) }
    }

    fun setAmbientDisplayMode(mode: AmbientDisplayMode) {
        viewModelScope.launch { customUiPreferencesDataStore.setAmbientDisplayMode(mode) }
    }

    fun setAmbientTrailerAudioEnabled(enabled: Boolean) {
        viewModelScope.launch { customUiPreferencesDataStore.setAmbientTrailerAudioEnabled(enabled) }
    }

    fun setModernSidebarBlurEnabled(enabled: Boolean) {
        viewModelScope.launch {
            layoutPreferenceDataStore.setModernSidebarGlass(
                if (enabled) SidebarGlass.DARK else SidebarGlass.NONE
            )
        }
    }
}
