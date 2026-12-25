@file:OptIn(androidx.tv.material3.ExperimentalTvMaterial3Api::class)

package com.nuvio.tv.ui.screens.settings.fork

import android.os.Build
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.annotation.OptIn
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CloudDownload
import androidx.compose.material.icons.filled.Dns
import androidx.compose.material.icons.filled.LiveTv
import androidx.compose.material.icons.filled.Movie
import androidx.compose.material.icons.filled.RecordVoiceOver
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Speed
import androidx.compose.material.icons.filled.SurroundSound
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.media3.common.util.UnstableApi
import com.nuvio.tv.R
import com.nuvio.tv.core.build.AppFeaturePolicy
import com.nuvio.tv.data.local.PlayerPreference
import com.nuvio.tv.data.local.PlayerSettings
import com.nuvio.tv.data.local.custom.CustomUiPreferences
import com.nuvio.tv.data.local.custom.SurroundForkSettings
import com.nuvio.tv.data.local.custom.TtsSettings
import com.nuvio.tv.domain.model.AmbientDisplayMode
import com.nuvio.tv.domain.model.PosterBorderStyle
import com.nuvio.tv.ui.screens.detail.requestFocusAfterFrames
import com.nuvio.tv.ui.screens.settings.DnsSettingsGroup
import com.nuvio.tv.ui.screens.settings.LiveTvSettingsContent
import com.nuvio.tv.ui.screens.settings.PlaybackTtsSection
import com.nuvio.tv.ui.screens.settings.SearchSettingsContent
import com.nuvio.tv.ui.screens.settings.SettingsActionRow
import com.nuvio.tv.ui.screens.settings.SettingsDetailHeader
import com.nuvio.tv.ui.screens.settings.SettingsGroupCard
import com.nuvio.tv.ui.screens.settings.SettingsNote
import com.nuvio.tv.ui.screens.settings.SettingsPickerOption
import com.nuvio.tv.ui.screens.settings.SettingsSectionLabel
import com.nuvio.tv.ui.screens.settings.SettingsSingleChoiceDialog
import com.nuvio.tv.ui.screens.settings.SettingsToggleRow
import com.nuvio.tv.ui.screens.settings.SettingsVerticalScrollIndicators
import com.nuvio.tv.ui.screens.settings.StartupTabRow
import com.nuvio.tv.ui.screens.settings.SurroundForkDialog
import com.nuvio.tv.ui.screens.settings.SurroundForkSettingsDialogs
import com.nuvio.tv.ui.screens.settings.SurroundForkSettingsRows
import com.nuvio.tv.ui.screens.settings.TorrServerSettingsContent
import com.nuvio.tv.ui.screens.settings.TtsSettingsDialogs
import com.nuvio.tv.ui.screens.settings.usesExoPlayerEngine
import com.nuvio.tv.ui.theme.NuvioTheme
import kotlinx.coroutines.launch

internal enum class ExtensionsSection {
    Hub,
    LiveTv,
    TorrServer,
    Tts,
    Surround,
    SearchSources,
    Dns,
    AmbientTrailer,
    FastUiTweaks
}

/**
 * Unified Extensions hub (Decision 3B) hosting all NuvioTV-Fast custom settings in one isolated
 * tab so upstream Appearance, Layout, Playback, Content Discovery, and Advanced screens remain 0-diff.
 */
@OptIn(UnstableApi::class)
@Composable
internal fun ExtensionsSettingsContent(
    initialFocusRequester: FocusRequester?,
    autoFocusEnabled: Boolean,
    onNavigateToAddons: () -> Unit
) {
    var selectedSection by remember { mutableStateOf(ExtensionsSection.Hub) }
    var hubReturnSection by remember { mutableStateOf(ExtensionsSection.FastUiTweaks) }

    val hubFocusRequester = remember { FocusRequester() }
    val hubListState = rememberLazyListState()
    val subFocusRequesters = remember {
        ExtensionsSection.entries.associateWith { FocusRequester() }
    }

    BackHandler(enabled = selectedSection != ExtensionsSection.Hub) {
        selectedSection = ExtensionsSection.Hub
    }

    val openSection: (ExtensionsSection) -> Unit = { section ->
        if (section != ExtensionsSection.Hub) {
            hubReturnSection = section
        }
        selectedSection = section
    }

    LaunchedEffect(selectedSection, autoFocusEnabled) {
        if (!autoFocusEnabled) return@LaunchedEffect
        val target = if (selectedSection == ExtensionsSection.Hub) {
            subFocusRequesters[hubReturnSection] ?: initialFocusRequester ?: hubFocusRequester
        } else {
            subFocusRequesters[selectedSection] ?: hubFocusRequester
        }
        target.requestFocusAfterFrames()
    }

    when (selectedSection) {
        ExtensionsSection.Hub -> ExtensionsHubPane(
            listState = hubListState,
            hubReturnSection = hubReturnSection,
            initialFocusRequester = initialFocusRequester,
            subFocusRequesters = subFocusRequesters,
            onSelectSection = openSection
        )
        ExtensionsSection.LiveTv -> LiveTvSettingsContent(
            initialFocusRequester = subFocusRequesters[ExtensionsSection.LiveTv]
        )
        ExtensionsSection.TorrServer -> TorrServerSettingsContent(
            initialFocusRequester = subFocusRequesters[ExtensionsSection.TorrServer]
        )
        ExtensionsSection.Tts -> PlaybackTtsPane(
            initialFocusRequester = subFocusRequesters[ExtensionsSection.Tts]
        )
        ExtensionsSection.Surround -> PlaybackSurroundForkPane(
            initialFocusRequester = subFocusRequesters[ExtensionsSection.Surround]
        )
        ExtensionsSection.SearchSources -> SearchSettingsContent(
            initialFocusRequester = subFocusRequesters[ExtensionsSection.SearchSources],
            onNavigateToAddons = onNavigateToAddons
        )
        ExtensionsSection.Dns -> DnsSettingsPane(
            initialFocusRequester = subFocusRequesters[ExtensionsSection.Dns]
        )
        ExtensionsSection.AmbientTrailer -> AmbientTrailerSettingsPane(
            initialFocusRequester = subFocusRequesters[ExtensionsSection.AmbientTrailer]
        )
        ExtensionsSection.FastUiTweaks -> FastUiTweaksPane(
            initialFocusRequester = subFocusRequesters[ExtensionsSection.FastUiTweaks]
        )
    }
}

@Composable
private fun ExtensionsHubPane(
    listState: LazyListState,
    hubReturnSection: ExtensionsSection,
    initialFocusRequester: FocusRequester?,
    subFocusRequesters: Map<ExtensionsSection, FocusRequester>,
    onSelectSection: (ExtensionsSection) -> Unit
) {
    val entryFocusModifier: (ExtensionsSection) -> Modifier = { section ->
        val subReq = if (section == hubReturnSection) subFocusRequesters[section] else null
        val initReq = if (section == ExtensionsSection.FastUiTweaks) initialFocusRequester else null
        Modifier
            .then(if (subReq != null) Modifier.focusRequester(subReq) else Modifier)
            .then(if (initReq != null) Modifier.focusRequester(initReq) else Modifier)
    }

    Column(
        modifier = Modifier.fillMaxSize(),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        SettingsDetailHeader(
            title = stringResource(R.string.settings_extensions_header),
            subtitle = stringResource(R.string.settings_extensions_subtitle)
        )

        SettingsGroupCard(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f)
        ) {
            Box(modifier = Modifier.fillMaxSize()) {
                LazyColumn(
                    state = listState,
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(bottom = NuvioTheme.spacing.sm),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    item(key = "ext_sec_ui") {
                        SettingsSectionLabel(text = stringResource(R.string.settings_extensions_section_ui))
                    }
                    item(key = "ext_fast_ui") {
                        SettingsActionRow(
                            title = stringResource(R.string.settings_extensions_fast_ui_title),
                            subtitle = stringResource(R.string.settings_extensions_fast_ui_subtitle),
                            leadingIcon = Icons.Default.Speed,
                            onClick = { onSelectSection(ExtensionsSection.FastUiTweaks) },
                            modifier = entryFocusModifier(ExtensionsSection.FastUiTweaks)
                        )
                    }
                    if (AppFeaturePolicy.inAppTrailerPlaybackEnabled) {
                        item(key = "ext_ambient") {
                            SettingsActionRow(
                                title = stringResource(R.string.settings_extensions_ambient_title),
                                subtitle = stringResource(R.string.settings_extensions_ambient_subtitle),
                                leadingIcon = Icons.Default.Movie,
                                onClick = { onSelectSection(ExtensionsSection.AmbientTrailer) },
                                modifier = entryFocusModifier(ExtensionsSection.AmbientTrailer)
                            )
                        }
                    }

                    item(key = "ext_sec_media") {
                        SettingsSectionLabel(text = stringResource(R.string.settings_extensions_section_media))
                    }
                    item(key = "ext_livetv") {
                        SettingsActionRow(
                            title = stringResource(R.string.settings_livetv_title),
                            subtitle = stringResource(R.string.settings_livetv_subtitle),
                            leadingIcon = Icons.Default.LiveTv,
                            onClick = { onSelectSection(ExtensionsSection.LiveTv) },
                            modifier = entryFocusModifier(ExtensionsSection.LiveTv)
                        )
                    }
                    item(key = "ext_torrserver") {
                        SettingsActionRow(
                            title = stringResource(R.string.settings_torrserver_title),
                            subtitle = stringResource(R.string.settings_torrserver_subtitle),
                            leadingIcon = Icons.Default.CloudDownload,
                            onClick = { onSelectSection(ExtensionsSection.TorrServer) },
                            modifier = entryFocusModifier(ExtensionsSection.TorrServer)
                        )
                    }

                    item(key = "ext_sec_audio") {
                        SettingsSectionLabel(text = stringResource(R.string.settings_extensions_section_audio))
                    }
                    item(key = "ext_tts") {
                        SettingsActionRow(
                            title = stringResource(R.string.tts_settings_header),
                            subtitle = stringResource(R.string.playback_section_tts_desc),
                            leadingIcon = Icons.Default.RecordVoiceOver,
                            onClick = { onSelectSection(ExtensionsSection.Tts) },
                            modifier = entryFocusModifier(ExtensionsSection.Tts)
                        )
                    }
                    item(key = "ext_surround") {
                        SettingsActionRow(
                            title = stringResource(R.string.settings_extensions_surround_title),
                            subtitle = stringResource(R.string.settings_extensions_surround_subtitle),
                            leadingIcon = Icons.Default.SurroundSound,
                            onClick = { onSelectSection(ExtensionsSection.Surround) },
                            modifier = entryFocusModifier(ExtensionsSection.Surround)
                        )
                    }

                    item(key = "ext_sec_network") {
                        SettingsSectionLabel(text = stringResource(R.string.settings_extensions_section_network))
                    }
                    item(key = "ext_search") {
                        SettingsActionRow(
                            title = stringResource(R.string.settings_search_title),
                            subtitle = stringResource(R.string.settings_search_subtitle),
                            leadingIcon = Icons.Default.Search,
                            onClick = { onSelectSection(ExtensionsSection.SearchSources) },
                            modifier = entryFocusModifier(ExtensionsSection.SearchSources)
                        )
                    }
                    item(key = "ext_dns") {
                        SettingsActionRow(
                            title = stringResource(R.string.settings_extensions_dns_title),
                            subtitle = stringResource(R.string.settings_extensions_dns_subtitle),
                            leadingIcon = Icons.Default.Dns,
                            onClick = { onSelectSection(ExtensionsSection.Dns) },
                            modifier = entryFocusModifier(ExtensionsSection.Dns)
                        )
                    }
                }
                SettingsVerticalScrollIndicators(state = listState)
            }
        }
    }
}

@Composable
private fun PlaybackTtsPane(
    initialFocusRequester: FocusRequester?,
    viewModel: PlaybackTtsViewModel = hiltViewModel()
) {
    val ttsSettings by viewModel.ttsSettings.collectAsStateWithLifecycle(initialValue = TtsSettings())
    val playerSettings by viewModel.playerSettings.collectAsStateWithLifecycle(initialValue = PlayerSettings())
    val surroundSettings by viewModel.surroundSettings.collectAsStateWithLifecycle(initialValue = SurroundForkSettings())
    val ttsVoices by viewModel.ttsVoices.collectAsStateWithLifecycle(initialValue = emptyList())
    val coroutineScope = rememberCoroutineScope()
    val listState = rememberLazyListState()
    var showVoiceDialog by remember { mutableStateOf(false) }

    val onUpdate: (suspend PlaybackTtsViewModel.() -> Unit) -> Unit = remember(viewModel, coroutineScope) {
        { block -> coroutineScope.launch { viewModel.block() } }
    }

    Column(
        modifier = Modifier.fillMaxSize(),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        SettingsDetailHeader(
            title = stringResource(R.string.tts_settings_header),
            subtitle = stringResource(R.string.playback_section_tts_desc)
        )
        SettingsGroupCard(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f)
        ) {
            Box(modifier = Modifier.fillMaxSize()) {
                LazyColumn(
                    state = listState,
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(bottom = NuvioTheme.spacing.sm),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    item(key = "tts_content") {
                        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            PlaybackTtsSection(
                                ttsSettings = ttsSettings,
                                playerSettings = playerSettings,
                                surroundSettings = surroundSettings,
                                onUpdate = onUpdate,
                                onOpenVoiceDialog = { showVoiceDialog = true },
                                initialFocusRequester = initialFocusRequester
                            )
                        }
                    }
                }
                SettingsVerticalScrollIndicators(state = listState)
            }
        }
    }

    TtsSettingsDialogs(
        showVoiceDialog = showVoiceDialog,
        ttsSettings = ttsSettings,
        onUpdate = onUpdate,
        onDismiss = { showVoiceDialog = false },
        ttsVoices = ttsVoices
    )
}

@OptIn(UnstableApi::class)
@Composable
private fun PlaybackSurroundForkPane(
    initialFocusRequester: FocusRequester?,
    viewModel: PlaybackSurroundForkViewModel = hiltViewModel()
) {
    val surroundSettings by viewModel.surroundSettings.collectAsStateWithLifecycle(initialValue = SurroundForkSettings())
    val playerSettings by viewModel.playerSettings.collectAsStateWithLifecycle(initialValue = PlayerSettings())
    val context = LocalContext.current
    val coroutineScope = rememberCoroutineScope()
    val listState = rememberLazyListState()
    var openDialog by remember { mutableStateOf<SurroundForkDialog?>(null) }

    val onUpdate: (suspend PlaybackSurroundForkViewModel.() -> Unit) -> Unit = remember(viewModel, coroutineScope) {
        { block -> coroutineScope.launch { viewModel.block() } }
    }

    LaunchedEffect(viewModel) {
        viewModel.iecProbeFeedback.collect { feedback ->
            val (messageRes, duration) = when (feedback) {
                IecProbeFeedback.STARTED -> R.string.audio_surround_iec_probe_checking to Toast.LENGTH_SHORT
                IecProbeFeedback.AVAILABLE -> R.string.audio_surround_iec_probe_available to Toast.LENGTH_LONG
                IecProbeFeedback.UNAVAILABLE -> R.string.audio_surround_iec_probe_unavailable to Toast.LENGTH_LONG
            }
            Toast.makeText(context, context.getString(messageRes), duration).show()
        }
    }

    val enabled = playerSettings.playerPreference != PlayerPreference.EXTERNAL && playerSettings.usesExoPlayerEngine

    Column(
        modifier = Modifier.fillMaxSize(),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        SettingsDetailHeader(
            title = stringResource(R.string.settings_extensions_surround_title),
            subtitle = stringResource(R.string.settings_extensions_surround_subtitle)
        )
        SettingsGroupCard(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f)
        ) {
            Box(modifier = Modifier.fillMaxSize()) {
                LazyColumn(
                    state = listState,
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(bottom = NuvioTheme.spacing.sm),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    item(key = "surround_fork_rows") {
                        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            SurroundForkSettingsRows(
                                surroundSettings = surroundSettings,
                                playerSettings = playerSettings,
                                enabled = enabled,
                                onUpdate = onUpdate,
                                onOpenDialog = { openDialog = it },
                                initialFocusRequester = initialFocusRequester
                            )
                        }
                    }
                }
                SettingsVerticalScrollIndicators(state = listState)
            }
        }
    }

    SurroundForkSettingsDialogs(
        dialog = openDialog,
        surroundSettings = surroundSettings,
        onUpdate = onUpdate,
        onDismiss = { openDialog = null }
    )
}

@Composable
private fun DnsSettingsPane(
    initialFocusRequester: FocusRequester?
) {
    Column(
        modifier = Modifier.fillMaxSize(),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        SettingsDetailHeader(
            title = stringResource(R.string.settings_extensions_dns_title),
            subtitle = stringResource(R.string.settings_extensions_dns_subtitle)
        )
        DnsSettingsGroup(
            initialFocusRequester = initialFocusRequester
        )
    }
}

@Composable
private fun AmbientTrailerSettingsPane(
    initialFocusRequester: FocusRequester?,
    viewModel: FastUiTweaksViewModel = hiltViewModel()
) {
    val prefs by viewModel.preferences.collectAsStateWithLifecycle(initialValue = CustomUiPreferences())
    val ambientEnabled by viewModel.ambientEnabled.collectAsStateWithLifecycle(initialValue = true)
    var showDisplayModeDialog by remember { mutableStateOf(false) }

    val displayModeLabel = when (prefs.ambientDisplayMode) {
        AmbientDisplayMode.BACKDROP -> stringResource(R.string.ambient_mode_display_mode_backdrop)
        AmbientDisplayMode.TRAILER -> stringResource(R.string.ambient_mode_display_mode_trailer)
    }

    Column(
        modifier = Modifier.fillMaxSize(),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        SettingsDetailHeader(
            title = stringResource(R.string.settings_extensions_ambient_title),
            subtitle = stringResource(R.string.settings_extensions_ambient_subtitle)
        )
        SettingsGroupCard(modifier = Modifier.fillMaxWidth()) {
            if (!ambientEnabled) {
                SettingsNote(text = stringResource(R.string.ambient_mode_enabled_subtitle))
            }
            SettingsActionRow(
                title = stringResource(R.string.ambient_mode_display_mode),
                subtitle = stringResource(R.string.ambient_mode_display_mode_subtitle),
                value = displayModeLabel,
                onClick = { showDisplayModeDialog = true },
                modifier = if (initialFocusRequester != null) Modifier.focusRequester(initialFocusRequester) else Modifier
            )
            if (prefs.ambientDisplayMode == AmbientDisplayMode.TRAILER) {
                SettingsToggleRow(
                    title = stringResource(R.string.ambient_mode_trailer_audio),
                    subtitle = stringResource(R.string.ambient_mode_trailer_audio_subtitle),
                    checked = prefs.ambientTrailerAudioEnabled,
                    onToggle = { viewModel.setAmbientTrailerAudioEnabled(!prefs.ambientTrailerAudioEnabled) }
                )
            }
        }
    }

    if (showDisplayModeDialog) {
        SettingsSingleChoiceDialog(
            title = stringResource(R.string.ambient_mode_display_mode),
            subtitle = stringResource(R.string.ambient_mode_display_mode_subtitle),
            options = listOf(
                SettingsPickerOption(
                    value = AmbientDisplayMode.BACKDROP,
                    title = stringResource(R.string.ambient_mode_display_mode_backdrop),
                    description = stringResource(R.string.ambient_mode_display_mode_backdrop_desc)
                ),
                SettingsPickerOption(
                    value = AmbientDisplayMode.TRAILER,
                    title = stringResource(R.string.ambient_mode_display_mode_trailer),
                    description = stringResource(R.string.ambient_mode_display_mode_trailer_desc)
                )
            ),
            selectedValue = prefs.ambientDisplayMode,
            onOptionSelected = { mode ->
                viewModel.setAmbientDisplayMode(mode)
                showDisplayModeDialog = false
            },
            onDismiss = { showDisplayModeDialog = false },
            maxHeight = 320.dp
        )
    }
}

@Composable
private fun FastUiTweaksPane(
    initialFocusRequester: FocusRequester?,
    viewModel: FastUiTweaksViewModel = hiltViewModel()
) {
    val prefs by viewModel.preferences.collectAsStateWithLifecycle(initialValue = CustomUiPreferences())
    val sidebarBlurEnabled by viewModel.modernSidebarBlurEnabled.collectAsStateWithLifecycle(initialValue = false)
    val listState = rememberLazyListState()
    var showPosterBorderDialog by remember { mutableStateOf(false) }

    Column(
        modifier = Modifier.fillMaxSize(),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        SettingsDetailHeader(
            title = stringResource(R.string.settings_extensions_fast_ui_title),
            subtitle = stringResource(R.string.settings_extensions_fast_ui_subtitle)
        )
        SettingsGroupCard(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f)
        ) {
            Box(modifier = Modifier.fillMaxSize()) {
                LazyColumn(
                    state = listState,
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(bottom = NuvioTheme.spacing.sm),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    item(key = "fast_ui_animations") {
                        SettingsToggleRow(
                            title = stringResource(R.string.appearance_disable_animations),
                            subtitle = stringResource(R.string.appearance_disable_animations_subtitle),
                            checked = !prefs.animationsEnabled,
                            onToggle = { viewModel.setAnimationsEnabled(!prefs.animationsEnabled) },
                            modifier = if (initialFocusRequester != null) {
                                Modifier.focusRequester(initialFocusRequester)
                            } else {
                                Modifier
                            }
                        )
                    }
                    item(key = "fast_ui_poster_border") {
                        SettingsActionRow(
                            title = stringResource(R.string.appearance_poster_border_row_title),
                            subtitle = stringResource(R.string.appearance_poster_border_row_subtitle),
                            value = prefs.posterBorderStyle.localizedName(),
                            onClick = { showPosterBorderDialog = true }
                        )
                    }
                    item(key = "fast_ui_single_row") {
                        SettingsToggleRow(
                            title = stringResource(R.string.layout_modern_single_row),
                            subtitle = stringResource(R.string.layout_modern_single_row_sub),
                            checked = prefs.modernSingleRowEnabled,
                            onToggle = { viewModel.setModernSingleRowEnabled(!prefs.modernSingleRowEnabled) }
                        )
                    }
                    item(key = "fast_ui_startup_tab") {
                        StartupTabRow(
                            selectedTab = prefs.startupTab,
                            onTabSelected = { tab -> viewModel.setStartupTab(tab) }
                        )
                    }
                    item(key = "fast_ui_stream_search") {
                        SettingsToggleRow(
                            title = stringResource(R.string.settings_stream_search_title),
                            subtitle = stringResource(R.string.settings_stream_search_description),
                            checked = prefs.showStreamSearch,
                            onToggle = { viewModel.setShowStreamSearch(!prefs.showStreamSearch) }
                        )
                    }
                    item(key = "fast_ui_gpu_offscreen") {
                        SettingsToggleRow(
                            title = stringResource(R.string.advanced_gpu_offscreen_compositing),
                            subtitle = stringResource(R.string.advanced_gpu_offscreen_compositing_subtitle),
                            checked = prefs.gpuOffscreenCompositingEnabled,
                            onToggle = { viewModel.setGpuOffscreenCompositingEnabled(!prefs.gpuOffscreenCompositingEnabled) }
                        )
                    }
                    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) {
                        item(key = "fast_ui_legacy_sidebar_blur") {
                            SettingsToggleRow(
                                title = stringResource(R.string.layout_modern_sidebar_blur),
                                subtitle = stringResource(R.string.layout_modern_sidebar_blur_sub),
                                checked = sidebarBlurEnabled,
                                onToggle = { viewModel.setModernSidebarBlurEnabled(!sidebarBlurEnabled) }
                            )
                        }
                    }
                }
                SettingsVerticalScrollIndicators(state = listState)
            }
        }
    }

    if (showPosterBorderDialog) {
        SettingsSingleChoiceDialog(
            title = stringResource(R.string.appearance_poster_border),
            options = PosterBorderStyle.entries.map { style ->
                SettingsPickerOption(style, style.localizedName())
            },
            selectedValue = prefs.posterBorderStyle,
            onOptionSelected = { style ->
                viewModel.setPosterBorderStyle(style)
                showPosterBorderDialog = false
            },
            onDismiss = { showPosterBorderDialog = false },
            width = 380.dp,
            maxHeight = 380.dp
        )
    }
}

@Composable
private fun PosterBorderStyle.localizedName(): String = when (this) {
    PosterBorderStyle.THEME -> stringResource(R.string.poster_border_theme)
    PosterBorderStyle.POSTER_COLOR -> stringResource(R.string.poster_border_poster_color)
    PosterBorderStyle.RAINBOW -> stringResource(R.string.poster_border_rainbow)
    PosterBorderStyle.PRISM -> stringResource(R.string.poster_border_prism)
    PosterBorderStyle.SOLID_WHITE -> stringResource(R.string.poster_border_white)
    PosterBorderStyle.SOLID_RED -> stringResource(R.string.poster_border_red)
    PosterBorderStyle.SOLID_BLUE -> stringResource(R.string.poster_border_blue)
    PosterBorderStyle.SOLID_GOLD -> stringResource(R.string.poster_border_gold)
    PosterBorderStyle.NONE -> stringResource(R.string.poster_border_none)
}
