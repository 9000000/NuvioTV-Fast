package com.nuvio.tv.ui.dpad.theme

import android.content.Context
import com.nuvio.tv.data.local.LayoutPreferenceDataStore
import com.nuvio.tv.data.local.ThemeDataStore
import com.nuvio.tv.data.local.custom.CustomUiPreferencesDataStore
import com.nuvio.tv.data.repository.MemberAccessRepository
import com.nuvio.tv.domain.model.AppFont
import com.nuvio.tv.domain.model.AppTheme
import com.nuvio.tv.domain.model.CardDepthStyle
import com.nuvio.tv.domain.model.CustomThemeColors
import com.nuvio.tv.domain.model.MemberAccess
import com.nuvio.tv.domain.model.PosterBorderStyle
import com.nuvio.tv.domain.model.SettingsUiStyle
import com.nuvio.tv.domain.model.ThemeSelection
import com.nuvio.tv.domain.model.resolveAppTheme
import com.nuvio.tv.domain.model.resolveCustomThemeColors
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.stateIn
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Application-scoped reactive controller publishing [NuvioNativeThemeTokens] to all native
 * Fragments, Views, Sidebar, Dialogs, and DpadRecyclerView adapters without Jetpack Compose.
 */
@Singleton
class NativeThemeController @Inject constructor(
    @ApplicationContext private val context: Context,
    themeDataStore: ThemeDataStore,
    layoutPreferenceDataStore: LayoutPreferenceDataStore,
    customUiPreferencesDataStore: CustomUiPreferencesDataStore,
    memberAccessRepository: MemberAccessRepository
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    private data class CoreThemeInputs(
        val selection: ThemeSelection,
        val font: AppFont,
        val amoledMode: Boolean,
        val amoledSurfacesMode: Boolean,
        val settingsUiStyle: SettingsUiStyle
    )

    private data class VisualInputs(
        val posterBorderStyle: PosterBorderStyle,
        val cardDepthStyle: CardDepthStyle,
        val animationsEnabled: Boolean,
        val memberAccess: MemberAccess
    )

    private val coreInputs: Flow<CoreThemeInputs> = combine(
        themeDataStore.themeSelection,
        themeDataStore.selectedFont,
        themeDataStore.amoledMode,
        themeDataStore.amoledSurfacesMode,
        themeDataStore.settingsUiStyle
    ) { selection, font, amoled, amoledSurfaces, settingsStyle ->
        CoreThemeInputs(selection, font, amoled, amoledSurfaces, settingsStyle)
    }

    private val visualInputs: Flow<VisualInputs> = combine(
        customUiPreferencesDataStore.posterBorderStyle,
        layoutPreferenceDataStore.cardDepthStyle,
        customUiPreferencesDataStore.animationsEnabled,
        memberAccessRepository.access
    ) { borderStyle, depthStyle, animEnabled, access ->
        VisualInputs(borderStyle, depthStyle, animEnabled, access)
    }

    val tokens: StateFlow<NuvioNativeThemeTokens> = combine(coreInputs, visualInputs) { core, visual ->
        val resolvedTheme: AppTheme = resolveAppTheme(core.selection.theme, visual.memberAccess.entitlements)
        val resolvedCustom: CustomThemeColors = resolveCustomThemeColors(core.selection.customColors, visual.memberAccess.tier)
        NuvioNativeThemeTokens.create(
            context = context,
            appTheme = resolvedTheme,
            customThemeColors = resolvedCustom,
            appFont = core.font,
            amoledMode = core.amoledMode,
            amoledSurfacesMode = core.amoledSurfacesMode,
            settingsUiStyle = core.settingsUiStyle,
            posterBorderStyle = visual.posterBorderStyle,
            cardDepthStyle = visual.cardDepthStyle,
            animationsEnabled = visual.animationsEnabled
        )
    }
        .distinctUntilChanged()
        .stateIn(
            scope = scope,
            started = SharingStarted.Eagerly,
            initialValue = NuvioNativeThemeTokens.create(context, AppTheme.WHITE)
        )
}
