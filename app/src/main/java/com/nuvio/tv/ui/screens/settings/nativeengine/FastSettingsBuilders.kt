@file:OptIn(androidx.tv.material3.ExperimentalTvMaterial3Api::class)

package com.nuvio.tv.ui.screens.settings.nativeengine

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.content.Intent
import android.net.Uri
import android.os.Process
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.recyclerview.widget.RecyclerView
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.Text
import com.nuvio.tv.BuildConfig
import com.nuvio.tv.LocaleCache
import com.nuvio.tv.R
import com.nuvio.tv.core.build.AppFeaturePolicy
import com.nuvio.tv.core.party.formatPartyCode
import com.nuvio.tv.core.torrent.TorrentCacheClearResult
import com.nuvio.tv.core.torrent.TorrentSettingsData
import com.nuvio.tv.core.torrent.TorrentState
import com.nuvio.tv.data.local.InternalPlayerEngine
import com.nuvio.tv.data.local.PlayerPreference
import com.nuvio.tv.data.local.PlayerSettings
import com.nuvio.tv.domain.model.AppIconOption
import com.nuvio.tv.domain.model.AppTheme
import com.nuvio.tv.domain.model.ExperienceMode
import com.nuvio.tv.domain.model.HomeImdbRatingsVisibility
import com.nuvio.tv.domain.model.HomeLayout
import com.nuvio.tv.domain.model.SettingsUiStyle
import com.nuvio.tv.ui.components.MemberBrandWordmark
import com.nuvio.tv.ui.screens.addon.QrCodeOverlay
import com.nuvio.tv.ui.screens.party.PartyViewModel
import com.nuvio.tv.ui.screens.party.displayTitle
import com.nuvio.tv.ui.screens.settings.AmbientModeSettingsCard
import com.nuvio.tv.ui.screens.settings.AnimeSkipSettingsContent
import com.nuvio.tv.ui.screens.settings.AppIconChangeConfirmationDialog
import com.nuvio.tv.ui.screens.settings.AppIconPickerDialog
import com.nuvio.tv.ui.screens.settings.CustomThemeDialog
import com.nuvio.tv.ui.screens.settings.DebridSettingsContent
import com.nuvio.tv.ui.screens.settings.ExperienceModeConfirmationDialog
import com.nuvio.tv.ui.screens.settings.ExperienceModeSettingsViewModel
import com.nuvio.tv.ui.screens.settings.LayoutCardDepthSection
import com.nuvio.tv.ui.screens.settings.LayoutContinueWatchingSection
import com.nuvio.tv.ui.screens.settings.LayoutCustomPosterSection
import com.nuvio.tv.ui.screens.settings.LayoutDetailPageSection
import com.nuvio.tv.ui.screens.settings.LayoutFocusedPosterSection
import com.nuvio.tv.ui.screens.settings.LayoutHomeLayoutSection
import com.nuvio.tv.ui.screens.settings.LayoutPosterCardSection
import com.nuvio.tv.ui.screens.settings.LayoutSection
import com.nuvio.tv.ui.screens.settings.LayoutSettingsEvent
import com.nuvio.tv.ui.screens.settings.LayoutSettingsViewModel
import com.nuvio.tv.ui.screens.settings.LayoutSidebarSection
import com.nuvio.tv.ui.screens.settings.LayoutStreamsSection
import com.nuvio.tv.ui.screens.settings.MDBListSettingsContent
import com.nuvio.tv.ui.screens.settings.MediaServerSettingsContent
import com.nuvio.tv.ui.screens.settings.MediaServersSettingsContent
import com.nuvio.tv.ui.screens.settings.P2pSettingsUi
import com.nuvio.tv.ui.screens.settings.PlaybackAudioSection
import com.nuvio.tv.ui.screens.settings.PlaybackBufferNetworkSection
import com.nuvio.tv.ui.screens.settings.PlaybackDialog
import com.nuvio.tv.ui.screens.settings.PlaybackMemoryUsageCard
import com.nuvio.tv.ui.screens.settings.PlaybackP2pSection
import com.nuvio.tv.ui.screens.settings.PlaybackPlayerInterfaceSection
import com.nuvio.tv.ui.screens.settings.PlaybackSection
import com.nuvio.tv.ui.screens.settings.PlaybackSettingsDialogs
import com.nuvio.tv.ui.screens.settings.PlaybackSettingsUpdate
import com.nuvio.tv.ui.screens.settings.PlaybackSettingsViewModel
import com.nuvio.tv.ui.screens.settings.PlaybackSkipSegmentsSection
import com.nuvio.tv.ui.screens.settings.PlaybackStreamSelectionSection
import com.nuvio.tv.ui.screens.settings.PlaybackSubtitlesSection
import com.nuvio.tv.ui.screens.settings.PlaybackUpNextSection
import com.nuvio.tv.ui.screens.settings.PlaybackVideoSection
import com.nuvio.tv.ui.screens.settings.SettingsPickerOption
import com.nuvio.tv.ui.screens.settings.SettingsSingleChoiceDialog
import com.nuvio.tv.ui.screens.settings.ThemeSettingsEvent
import com.nuvio.tv.ui.screens.settings.ThemeSettingsViewModel
import com.nuvio.tv.ui.screens.settings.TmdbSettingsContent
import com.nuvio.tv.ui.screens.settings.UpdateChannelSettings
import com.nuvio.tv.ui.screens.settings.UsenetSettingsContent
import com.nuvio.tv.ui.screens.settings.focusedPosterHasOptions
import com.nuvio.tv.ui.screens.settings.localizedName
import com.nuvio.tv.ui.screens.settings.settingsGroupShape
import com.nuvio.tv.ui.screens.settings.torrentCacheSummary
import com.nuvio.tv.ui.screens.settings.visibleLayoutSections
import com.nuvio.tv.ui.screens.settings.visiblePlaybackSections
import com.nuvio.tv.ui.theme.NuvioTheme
import com.nuvio.tv.ui.theme.ThemeColors
import com.nuvio.tv.ui.theme.getFontFamily
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.util.Locale

internal enum class FastIntegrationSubSection {
    HUB, DEBRID, USENET, TMDB, MDBLIST, ANIMESKIP
}

@Composable
internal fun FastSettingsProfilesNativeContent(
    onManageProfiles: () -> Unit,
    sharedPool: RecyclerView.RecycledViewPool,
    focusController: FastSettingsDetailFocusController,
    onNavigateToRail: () -> Boolean
) {
    val rows = listOf(
        FastSettingsRowItem.Action(
            id = "profiles_manage",
            title = stringResource(R.string.profile_manage_button),
            icon = FastSettingsIconKind.PEOPLE,
            onClick = onManageProfiles
        )
    )
    FastSettingsNativeDetailPane(
        title = stringResource(R.string.profile_title),
        subtitle = stringResource(R.string.profile_subtitle),
        items = rows,
        sharedPool = sharedPool,
        focusController = focusController,
        onNavigateToRail = onNavigateToRail
    )
}

@Composable
internal fun FastSettingsWatchPartyNativeContent(
    onOpen: () -> Unit,
    sharedPool: RecyclerView.RecycledViewPool,
    focusController: FastSettingsDetailFocusController,
    onNavigateToRail: () -> Boolean,
    viewModel: PartyViewModel = hiltViewModel()
) {
    val state by viewModel.party.state.collectAsStateWithLifecycle()
    val canUse by viewModel.party.canUse.collectAsStateWithLifecycle()
    val party = state.party

    val rows = if (party != null) {
        listOf(
            FastSettingsRowItem.Action(
                id = "watch_party_active",
                title = party.media.displayTitle(),
                subtitle = stringResource(R.string.party_seats, party.members.size, party.maxMembers),
                value = formatPartyCode(party.code),
                icon = FastSettingsIconKind.GROUPS,
                onClick = onOpen
            )
        )
    } else {
        listOf(
            FastSettingsRowItem.Action(
                id = "watch_party_join",
                title = stringResource(R.string.party_join_title),
                subtitle = stringResource(if (canUse) R.string.party_join_description else R.string.party_sign_in_required),
                icon = FastSettingsIconKind.GROUPS,
                onClick = onOpen
            )
        )
    }

    FastSettingsNativeDetailPane(
        title = stringResource(R.string.party_title),
        subtitle = stringResource(R.string.party_settings_description),
        items = rows,
        sharedPool = sharedPool,
        focusController = focusController,
        onNavigateToRail = onNavigateToRail
    )
}

@Composable
internal fun FastSettingsEssentialAdvancedNativeContent(
    experienceModeViewModel: ExperienceModeSettingsViewModel,
    sharedPool: RecyclerView.RecycledViewPool,
    focusController: FastSettingsDetailFocusController,
    onNavigateToRail: () -> Boolean
) {
    var showConfirmation by remember { mutableStateOf(false) }
    val rows = listOf(
        FastSettingsRowItem.Action(
            id = "essential_switch_advanced",
            title = stringResource(R.string.experience_mode_switch_to_advanced),
            subtitle = stringResource(R.string.experience_mode_switch_to_advanced_subtitle),
            value = stringResource(R.string.experience_mode_essential),
            icon = FastSettingsIconKind.BUILD,
            onClick = { showConfirmation = true }
        )
    )
    FastSettingsNativeDetailPane(
        title = stringResource(R.string.settings_advanced),
        subtitle = stringResource(R.string.experience_mode_switch_to_advanced_header_subtitle),
        items = rows,
        sharedPool = sharedPool,
        focusController = focusController,
        onNavigateToRail = onNavigateToRail
    )
    if (showConfirmation) {
        ExperienceModeConfirmationDialog(
            targetMode = ExperienceMode.ADVANCED,
            onConfirm = {
                experienceModeViewModel.setMode(ExperienceMode.ADVANCED)
                showConfirmation = false
            },
            onDismiss = {
                showConfirmation = false
                focusController.focusSavedOrFirst("essential_switch_advanced")
            }
        )
    }
}

@Composable
internal fun FastSettingsAboutNativeContent(
    onNavigateToSupportersContributors: () -> Unit,
    onNavigateToLicensesAttributions: () -> Unit,
    sharedPool: RecyclerView.RecycledViewPool,
    focusController: FastSettingsDetailFocusController,
    onNavigateToRail: () -> Boolean
) {
    val context = LocalContext.current
    val madeWithLove = stringResource(R.string.about_made_with_love)
    val versionText = stringResource(R.string.about_version, BuildConfig.VERSION_NAME)
    val logoCd = stringResource(R.string.cd_nuvio_logo)

    val rows = buildList {
        add(
            FastSettingsRowItem.ComposeSlot(
                id = "about_brand_header",
                contentKey = versionText,
                content = {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 10.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        MemberBrandWordmark(height = 40.dp, contentDescription = logoCd)
                        Text(
                            text = madeWithLove,
                            style = MaterialTheme.typography.labelSmall,
                            color = NuvioTheme.colors.TextSecondary,
                            textAlign = TextAlign.Center
                        )
                        Text(
                            text = versionText,
                            style = MaterialTheme.typography.labelSmall,
                            color = NuvioTheme.colors.TextSecondary,
                            textAlign = TextAlign.Center
                        )
                    }
                }
            )
        )
        if (AppFeaturePolicy.inAppUpdatesEnabled) {
            add(
                FastSettingsRowItem.ComposeSlot(
                    id = "about_update_channel",
                    contentKey = "update_channel",
                    content = { UpdateChannelSettings(initialFocusRequester = null) }
                )
            )
        }
        add(
            FastSettingsRowItem.Action(
                id = "about_privacy_policy",
                title = stringResource(R.string.about_privacy_policy),
                subtitle = stringResource(R.string.about_privacy_policy_subtitle),
                trailingKind = FastSettingsTrailingKind.EXTERNAL,
                onClick = {
                    val intent = Intent(Intent.ACTION_VIEW, Uri.parse("https://nuvio.tv/privacy-policy"))
                    context.startActivity(intent)
                }
            )
        )
        if (AppFeaturePolicy.supportNuvioEnabled) {
            add(
                FastSettingsRowItem.Action(
                    id = "about_supporters",
                    title = stringResource(R.string.support_nuvio_name),
                    subtitle = stringResource(R.string.about_supporters_contributors_subtitle),
                    onClick = onNavigateToSupportersContributors
                )
            )
        }
        add(
            FastSettingsRowItem.Action(
                id = "about_licenses",
                title = stringResource(R.string.about_licenses_attributions),
                subtitle = stringResource(R.string.about_licenses_attributions_subtitle),
                onClick = onNavigateToLicensesAttributions
            )
        )
    }

    FastSettingsNativeDetailPane(
        title = stringResource(R.string.about_title),
        subtitle = stringResource(R.string.about_subtitle),
        items = rows,
        sharedPool = sharedPool,
        focusController = focusController,
        onNavigateToRail = onNavigateToRail
    )
}

@Composable
internal fun FastSettingsContentDiscoveryNativeContent(
    onNavigateToAddons: () -> Unit,
    onNavigateToPlugins: () -> Unit,
    onNavigateToCatalogOrder: () -> Unit,
    onNavigateToCollections: () -> Unit,
    showPlugins: Boolean,
    showCatalogOrder: Boolean,
    showCollections: Boolean,
    sharedPool: RecyclerView.RecycledViewPool,
    focusController: FastSettingsDetailFocusController,
    onNavigateToRail: () -> Boolean
) {
    var serverPage by rememberSaveable { mutableStateOf<String?>(null) }
    val subFocusRequester = remember { FocusRequester() }

    BackHandler(enabled = serverPage != null) {
        serverPage = if (serverPage == "servers") null else "servers"
    }

    LaunchedEffect(serverPage) {
        if (serverPage != null) {
            runCatching { subFocusRequester.requestFocus() }
        } else {
            focusController.focusSavedOrFirst("cd_servers")
        }
    }

    when (val page = serverPage) {
        null -> {
            val rows = buildList {
                add(
                    FastSettingsRowItem.SectionHeader(
                        id = "cd_header_sources",
                        title = stringResource(R.string.settings_content_discovery_section_sources)
                    )
                )
                add(
                    FastSettingsRowItem.Action(
                        id = "cd_addons",
                        title = stringResource(R.string.addon_title),
                        subtitle = stringResource(R.string.settings_content_discovery_addons_list_subtitle),
                        icon = FastSettingsIconKind.EXTENSION,
                        onClick = onNavigateToAddons
                    )
                )
                add(
                    FastSettingsRowItem.Action(
                        id = "cd_servers",
                        title = stringResource(R.string.settings_media_servers),
                        subtitle = stringResource(R.string.settings_media_servers_subtitle),
                        icon = FastSettingsIconKind.DNS,
                        onClick = { serverPage = "servers" }
                    )
                )
                if (showPlugins) {
                    add(
                        FastSettingsRowItem.Action(
                            id = "cd_plugins",
                            title = stringResource(R.string.plugin_title),
                            subtitle = stringResource(R.string.settings_content_discovery_plugins_subtitle),
                            icon = FastSettingsIconKind.POWER,
                            onClick = onNavigateToPlugins
                        )
                    )
                }
                if (showCatalogOrder || showCollections) {
                    add(
                        FastSettingsRowItem.SectionHeader(
                            id = "cd_header_home",
                            title = stringResource(R.string.settings_content_discovery_section_home)
                        )
                    )
                    if (showCatalogOrder) {
                        add(
                            FastSettingsRowItem.Action(
                                id = "cd_catalog_order",
                                title = stringResource(R.string.addon_reorder_title),
                                subtitle = stringResource(R.string.addon_reorder_subtitle),
                                icon = FastSettingsIconKind.REORDER,
                                onClick = onNavigateToCatalogOrder
                            )
                        )
                    }
                    if (showCollections) {
                        add(
                            FastSettingsRowItem.Action(
                                id = "cd_collections",
                                title = stringResource(R.string.collections_card_title),
                                subtitle = stringResource(R.string.collections_card_subtitle),
                                icon = FastSettingsIconKind.FOLDER,
                                onClick = onNavigateToCollections
                            )
                        )
                    }
                }
            }
            FastSettingsNativeDetailPane(
                title = stringResource(R.string.settings_content_discovery),
                subtitle = stringResource(R.string.settings_content_discovery_subtitle),
                items = rows,
                sharedPool = sharedPool,
                focusController = focusController,
                onNavigateToRail = onNavigateToRail
            )
        }
        "servers" -> MediaServersSettingsContent(
            initialFocusRequester = subFocusRequester,
            onOpenServer = { serverPage = it }
        )
        else -> MediaServerSettingsContent(
            connectionId = page,
            initialFocusRequester = subFocusRequester,
            onOpenServer = { serverPage = it },
            onBack = { serverPage = "servers" }
        )
    }
}

@Composable
internal fun FastSettingsIntegrationNativeContent(
    selectedSection: FastIntegrationSubSection,
    onSelectSection: (FastIntegrationSubSection) -> Unit,
    sharedPool: RecyclerView.RecycledViewPool,
    focusController: FastSettingsDetailFocusController,
    onNavigateToRail: () -> Boolean
) {
    val subFocusRequester = remember { FocusRequester() }
    var lastOpenedRowId by rememberSaveable { mutableStateOf("int_debrid") }

    BackHandler(enabled = selectedSection != FastIntegrationSubSection.HUB) {
        onSelectSection(FastIntegrationSubSection.HUB)
    }

    LaunchedEffect(selectedSection) {
        if (selectedSection != FastIntegrationSubSection.HUB) {
            runCatching { subFocusRequester.requestFocus() }
        } else {
            focusController.focusSavedOrFirst(lastOpenedRowId)
        }
    }

    when (selectedSection) {
        FastIntegrationSubSection.HUB -> {
            val rows = listOf(
                FastSettingsRowItem.Action(
                    id = "int_debrid",
                    title = stringResource(R.string.debrid_title),
                    subtitle = stringResource(R.string.settings_debrid_subtitle),
                    icon = FastSettingsIconKind.CLOUD_DOWNLOAD,
                    onClick = {
                        lastOpenedRowId = "int_debrid"
                        onSelectSection(FastIntegrationSubSection.DEBRID)
                    }
                ),
                FastSettingsRowItem.Action(
                    id = "int_usenet",
                    title = stringResource(R.string.usenet_title),
                    subtitle = stringResource(R.string.settings_usenet_subtitle),
                    icon = FastSettingsIconKind.DNS,
                    onClick = {
                        lastOpenedRowId = "int_usenet"
                        onSelectSection(FastIntegrationSubSection.USENET)
                    }
                ),
                FastSettingsRowItem.Action(
                    id = "int_tmdb",
                    title = "TMDB",
                    subtitle = stringResource(R.string.settings_tmdb_subtitle),
                    icon = FastSettingsIconKind.INFO,
                    onClick = {
                        lastOpenedRowId = "int_tmdb"
                        onSelectSection(FastIntegrationSubSection.TMDB)
                    }
                ),
                FastSettingsRowItem.Action(
                    id = "int_mdblist",
                    title = stringResource(R.string.mdblist_title),
                    subtitle = stringResource(R.string.settings_mdblist_subtitle),
                    icon = FastSettingsIconKind.LIST,
                    onClick = {
                        lastOpenedRowId = "int_mdblist"
                        onSelectSection(FastIntegrationSubSection.MDBLIST)
                    }
                ),
                FastSettingsRowItem.Action(
                    id = "int_animeskip",
                    title = "Anime-Skip",
                    subtitle = stringResource(R.string.settings_animeskip_subtitle),
                    icon = FastSettingsIconKind.FAST_FORWARD,
                    onClick = {
                        lastOpenedRowId = "int_animeskip"
                        onSelectSection(FastIntegrationSubSection.ANIMESKIP)
                    }
                )
            )
            FastSettingsNativeDetailPane(
                title = stringResource(R.string.settings_integrations_section),
                subtitle = stringResource(R.string.settings_integrations_section_subtitle),
                items = rows,
                sharedPool = sharedPool,
                focusController = focusController,
                onNavigateToRail = onNavigateToRail
            )
        }
        FastIntegrationSubSection.DEBRID -> DebridSettingsContent(initialFocusRequester = subFocusRequester)
        FastIntegrationSubSection.USENET -> UsenetSettingsContent(initialFocusRequester = subFocusRequester)
        FastIntegrationSubSection.TMDB -> TmdbSettingsContent(initialFocusRequester = subFocusRequester)
        FastIntegrationSubSection.MDBLIST -> MDBListSettingsContent(initialFocusRequester = subFocusRequester)
        FastIntegrationSubSection.ANIMESKIP -> AnimeSkipSettingsContent(initialFocusRequester = subFocusRequester)
    }
}

@Composable
internal fun FastSettingsAppearanceNativeContent(
    sharedPool: RecyclerView.RecycledViewPool,
    focusController: FastSettingsDetailFocusController,
    onNavigateToRail: () -> Boolean,
    viewModel: ThemeSettingsViewModel = hiltViewModel()
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val appIconState by viewModel.appIconState.collectAsStateWithLifecycle()
    val context = LocalContext.current

    var showFontDialog by remember { mutableStateOf(false) }
    var showLanguageDialog by remember { mutableStateOf(false) }
    var showAppIconDialog by remember { mutableStateOf(false) }
    var showCustomThemeDialog by remember(uiState.customThemeGradientEnabled) { mutableStateOf(false) }
    var appIconConfirmation by remember { mutableStateOf<AppIconOption?>(null) }
    var pendingLanguageRestart by remember { mutableStateOf(false) }

    val strLanguageSystem = stringResource(R.string.appearance_language_system)
    val supportedLocales = remember(strLanguageSystem) {
        val tags = listOf(
            "en", "ru", "ar", "bg", "bs", "da", "de", "el", "es", "es-419", "hu", "fr", "in", "it",
            "no", "pl", "pt-PT", "pt-BR", "tr", "uk", "cs", "sk", "sl", "sq", "sr-Latn", "sv", "ta", "ro", "ja",
            "nl", "vi", "hi", "lt", "he", "zh-CN", "zh-TW", "bn", "hr"
        )
        listOf(null to strLanguageSystem) + tags.map { tag ->
            val locale = Locale.forLanguageTag(tag)
            tag to locale.getDisplayName(locale).replaceFirstChar { it.uppercase() }
        }.sortedBy { it.second }
    }
    var selectedTag by remember {
        mutableStateOf(
            context.getSharedPreferences("app_locale", Context.MODE_PRIVATE)
                .getString("locale_tag", null)?.takeIf { it.isNotEmpty() }
        )
    }
    val currentLocaleName = supportedLocales.firstOrNull { it.first == selectedTag }?.second ?: strLanguageSystem
    val strRestartHint = stringResource(R.string.appearance_language_restart_hint)

    LaunchedEffect(pendingLanguageRestart, showLanguageDialog) {
        if (pendingLanguageRestart && !showLanguageDialog) {
            delay(150)
            context.findNativeActivity()?.recreate()
                ?: Toast.makeText(context, strRestartHint, Toast.LENGTH_LONG).show()
            pendingLanguageRestart = false
        }
    }

    val themeChips = uiState.availableThemes.map { theme ->
        val palette = ThemeColors.getColorPalette(theme, uiState.customThemeColors)
        FastSettingsChoiceChip(
            id = theme.name,
            label = appThemeLabel(theme),
            swatchColorArgb = palette.secondary.toArgb()
        )
    }
    val styleChips = uiState.availableSettingsUiStyles.map { style ->
        FastSettingsChoiceChip(
            id = style.name,
            label = settingsUiStyleLabel(style)
        )
    }

    val rows = buildList {
        add(
            FastSettingsRowItem.ChoiceStrip(
                id = "appearance_theme_strip",
                title = stringResource(R.string.appearance_color_theme),
                subtitle = stringResource(R.string.appearance_color_theme_subtitle),
                chips = themeChips,
                selectedId = uiState.selectedTheme.name,
                onSelect = { id ->
                    val chosen = uiState.availableThemes.firstOrNull { it.name == id } ?: return@ChoiceStrip
                    if (chosen == AppTheme.CUSTOM) {
                        showCustomThemeDialog = true
                    } else {
                        viewModel.onEvent(ThemeSettingsEvent.SelectTheme(chosen))
                    }
                }
            )
        )
        add(
            FastSettingsRowItem.Toggle(
                id = "appearance_amoled",
                title = stringResource(R.string.appearance_amoled_mode),
                subtitle = stringResource(R.string.appearance_amoled_mode_subtitle),
                checked = uiState.amoledMode,
                onToggle = { viewModel.onEvent(ThemeSettingsEvent.ToggleAmoledMode(!uiState.amoledMode)) }
            )
        )
        if (uiState.amoledMode) {
            add(
                FastSettingsRowItem.Toggle(
                    id = "appearance_amoled_surfaces",
                    title = stringResource(R.string.appearance_amoled_surfaces_mode),
                    subtitle = stringResource(R.string.appearance_amoled_surfaces_mode_subtitle),
                    checked = uiState.amoledSurfacesMode,
                    onToggle = {
                        viewModel.onEvent(ThemeSettingsEvent.ToggleAmoledSurfacesMode(!uiState.amoledSurfacesMode))
                    }
                )
            )
        }
        add(
            FastSettingsRowItem.ChoiceStrip(
                id = "appearance_ui_style_strip",
                title = stringResource(R.string.appearance_settings_style),
                subtitle = stringResource(R.string.appearance_settings_style_subtitle),
                chips = styleChips,
                selectedId = uiState.settingsUiStyle.name,
                onSelect = { id ->
                    val chosen = uiState.availableSettingsUiStyles.firstOrNull { it.name == id } ?: return@ChoiceStrip
                    viewModel.onEvent(ThemeSettingsEvent.SelectSettingsUiStyle(chosen))
                }
            )
        )
        add(
            FastSettingsRowItem.SectionHeader(
                id = "appearance_header_artwork",
                title = stringResource(R.string.appearance_launcher_artwork),
                description = stringResource(R.string.appearance_launcher_artwork_subtitle)
            )
        )
        add(
            FastSettingsRowItem.Action(
                id = "appearance_app_icon",
                title = stringResource(R.string.appearance_app_icon_and_banner),
                subtitle = stringResource(R.string.appearance_app_icon_and_banner_subtitle),
                value = appIconState.selected.localizedName(),
                enabled = appIconState.pending == null,
                onClick = {
                    viewModel.onEvent(ThemeSettingsEvent.DismissAppIconFailure)
                    showAppIconDialog = true
                }
            )
        )
        add(
            FastSettingsRowItem.ComposeSlot(
                id = "appearance_ambient_mode",
                contentKey = "ambient_mode",
                content = { AmbientModeSettingsCard() }
            )
        )
        add(
            FastSettingsRowItem.SectionHeader(
                id = "appearance_header_font_lang",
                title = stringResource(R.string.appearance_font_and_language),
                description = stringResource(R.string.appearance_font_and_language_subtitle)
            )
        )
        add(
            FastSettingsRowItem.Action(
                id = "appearance_font",
                title = stringResource(R.string.appearance_font),
                subtitle = stringResource(R.string.appearance_font_subtitle),
                value = uiState.selectedFont.displayName,
                onClick = { showFontDialog = true }
            )
        )
        add(
            FastSettingsRowItem.Action(
                id = "appearance_language",
                title = stringResource(R.string.appearance_language),
                subtitle = stringResource(R.string.appearance_language_subtitle),
                value = currentLocaleName,
                onClick = { showLanguageDialog = true }
            )
        )
    }

    FastSettingsNativeDetailPane(
        title = stringResource(R.string.appearance_title),
        subtitle = stringResource(R.string.appearance_subtitle),
        items = rows,
        sharedPool = sharedPool,
        focusController = focusController,
        onNavigateToRail = onNavigateToRail
    )

    if (showCustomThemeDialog && AppTheme.CUSTOM in uiState.availableThemes) {
        CustomThemeDialog(
            initialColors = uiState.customThemeColors,
            allowGradient = uiState.customThemeGradientEnabled,
            onSave = { colors ->
                viewModel.onEvent(ThemeSettingsEvent.SaveCustomTheme(colors))
                showCustomThemeDialog = false
                focusController.focusSavedOrFirst("appearance_theme_strip")
            },
            onDismiss = {
                showCustomThemeDialog = false
                focusController.focusSavedOrFirst("appearance_theme_strip")
            }
        )
    }

    if (showFontDialog) {
        SettingsSingleChoiceDialog(
            title = stringResource(R.string.appearance_font_dialog_title),
            options = uiState.availableFonts.map { font ->
                SettingsPickerOption(font, font.displayName, titleFontFamily = getFontFamily(font))
            },
            selectedValue = uiState.selectedFont,
            onOptionSelected = { font ->
                viewModel.onEvent(ThemeSettingsEvent.SelectFont(font))
                showFontDialog = false
                focusController.focusSavedOrFirst("appearance_font")
            },
            onDismiss = {
                showFontDialog = false
                focusController.focusSavedOrFirst("appearance_font")
            },
            width = 400.dp,
            maxHeight = 280.dp
        )
    }

    if (showLanguageDialog) {
        SettingsSingleChoiceDialog(
            title = stringResource(R.string.appearance_language_dialog_title),
            options = supportedLocales.map { (tag, name) -> SettingsPickerOption(tag, name) },
            selectedValue = selectedTag,
            onOptionSelected = { tag ->
                val previousTag = selectedTag
                val newTag = tag ?: ""
                context.getSharedPreferences("app_locale", Context.MODE_PRIVATE)
                    .edit().putString("locale_tag", newTag).apply()
                LocaleCache.localeTag = newTag
                selectedTag = tag
                showLanguageDialog = false
                if (previousTag != tag) {
                    pendingLanguageRestart = true
                } else {
                    focusController.focusSavedOrFirst("appearance_language")
                }
            },
            onDismiss = {
                showLanguageDialog = false
                focusController.focusSavedOrFirst("appearance_language")
            },
            width = 400.dp,
            maxHeight = 320.dp
        )
    }

    if (showAppIconDialog && appIconConfirmation == null) {
        AppIconPickerDialog(
            state = appIconState,
            onSelected = { option ->
                viewModel.onEvent(ThemeSettingsEvent.DismissAppIconFailure)
                if (option != appIconState.selected) {
                    appIconConfirmation = option
                }
            },
            onDismiss = {
                showAppIconDialog = false
                focusController.focusSavedOrFirst("appearance_app_icon")
            }
        )
    }

    appIconConfirmation?.let { option ->
        AppIconChangeConfirmationDialog(
            option = option,
            onConfirm = {
                appIconConfirmation = null
                if (viewModel.selectAppIcon(option)) {
                    context.findNativeActivity()?.finishAffinity()
                    Process.killProcess(Process.myPid())
                }
            },
            onDismiss = {
                appIconConfirmation = null
                focusController.focusSavedOrFirst("appearance_app_icon")
            }
        )
    }
}

@Composable
internal fun FastSettingsPlaybackNativeContent(
    sharedPool: RecyclerView.RecycledViewPool,
    focusController: FastSettingsDetailFocusController,
    onNavigateToRail: () -> Boolean,
    viewModel: PlaybackSettingsViewModel = hiltViewModel()
) {
    val playerSettings by viewModel.playerSettings.collectAsStateWithLifecycle(initialValue = PlayerSettings())
    val transparentLetterbox by viewModel.transparentLetterbox.collectAsStateWithLifecycle(initialValue = false)
    val zeroDoviLevel5 by viewModel.zeroDoviLevel5.collectAsStateWithLifecycle(initialValue = false)
    val releaseDecoderOnBackground by viewModel.releaseDecoderOnBackground.collectAsStateWithLifecycle(initialValue = false)
    val torrentSettings by viewModel.torrentSettingsFlow.collectAsStateWithLifecycle(initialValue = TorrentSettingsData())
    val torrentCacheState by viewModel.torrentCacheState.collectAsStateWithLifecycle()
    val torrentState by viewModel.torrentState.collectAsStateWithLifecycle()
    var torrentCacheClearResult by remember { mutableStateOf<TorrentCacheClearResult?>(null) }
    var torrentCacheClearFailed by remember { mutableStateOf(false) }
    val torrentCacheClearAvailable = torrentState !is TorrentState.Connecting &&
        torrentState !is TorrentState.Streaming &&
        !torrentCacheState.isClearing
    val p2p = P2pSettingsUi(
        enabled = torrentSettings.p2pEnabled,
        hideStats = torrentSettings.hideTorrentStats,
        profile = torrentSettings.torrentProfile,
        cacheSize = torrentSettings.cacheSize,
        cacheSummary = torrentCacheSummary(
            cacheState = torrentCacheState,
            clearAvailable = torrentCacheClearAvailable,
            clearResult = torrentCacheClearResult,
            clearFailed = torrentCacheClearFailed
        ),
        cacheClearEnabled = torrentCacheClearAvailable
    )
    val installedAddonNames by viewModel.installedAddonNames.collectAsStateWithLifecycle(initialValue = emptyList())
    val enabledPluginNames by viewModel.enabledPluginNames.collectAsStateWithLifecycle(initialValue = emptyList())
    val coroutineScope = rememberCoroutineScope()
    var openDialog by remember { mutableStateOf<PlaybackDialog?>(null) }
    var memoryUsageTrigger by remember { mutableIntStateOf(0) }
    var showMemoryUsage by remember { mutableStateOf(false) }
    val onUpdate: PlaybackSettingsUpdate = remember(viewModel, coroutineScope) {
        { block -> coroutineScope.launch { viewModel.block() } }
    }

    LaunchedEffect(memoryUsageTrigger) {
        if (memoryUsageTrigger == 0) return@LaunchedEffect
        showMemoryUsage = true
        delay(2200)
        showMemoryUsage = false
    }

    val sections = visiblePlaybackSections(playerSettings)
    var expandedSections by rememberSaveable { mutableStateOf(emptyList<String>()) }
    val openLabel = stringResource(R.string.layout_open)
    val closedLabel = stringResource(R.string.layout_closed)

    val usesExternalPlayer = playerSettings.playerPreference == PlayerPreference.EXTERNAL
    val blockedBySourceFallback = playerSettings.streamAutoPlayFallbackActive && !playerSettings.autoSwitchInternalPlayerOnError
    val prefLabel = playbackPlayerPrefLabel(playerSettings.playerPreference)
    val engineLabel = playbackInternalEngineLabel(playerSettings.internalPlayerEngine)

    val rows = buildList {
        for (section in sections) {
            val isExpanded = section.name in expandedSections
            val header = FastSettingsRowItem.CollapsibleHeader(
                id = "pb_sec_${section.name}",
                title = stringResource(section.title),
                subtitle = stringResource(section.description),
                value = if (isExpanded) openLabel else closedLabel,
                icon = playbackSectionIcon(section),
                expanded = isExpanded,
                onToggle = {
                    expandedSections = if (isExpanded) {
                        expandedSections - section.name
                    } else {
                        expandedSections + section.name
                    }
                }
            )
            addAll(
                buildFlatCollapsibleSettingsRows(header) {
                    when (section) {
                        PlaybackSection.PLAYER -> buildList {
                            add(
                                FastSettingsRowItem.Action(
                                    id = "pb_default_player",
                                    title = stringResource(R.string.playback_default_player),
                                    value = prefLabel,
                                    indentLevel = 1,
                                    onClick = { openDialog = PlaybackDialog.PLAYER_PREFERENCE }
                                )
                            )
                            add(
                                FastSettingsRowItem.Action(
                                    id = "pb_internal_engine",
                                    title = stringResource(R.string.playback_internal_player_engine),
                                    value = engineLabel,
                                    enabled = !usesExternalPlayer,
                                    indentLevel = 1,
                                    onClick = { openDialog = PlaybackDialog.INTERNAL_ENGINE }
                                )
                            )
                            add(
                                FastSettingsRowItem.Toggle(
                                    id = "pb_auto_switch_engine",
                                    title = stringResource(R.string.playback_auto_switch_internal_player_on_error),
                                    subtitle = stringResource(
                                        if (blockedBySourceFallback) {
                                            R.string.playback_auto_switch_internal_player_blocked_by_fallback
                                        } else {
                                            R.string.playback_auto_switch_internal_player_on_error_sub
                                        }
                                    ),
                                    checked = playerSettings.autoSwitchInternalPlayerOnError,
                                    enabled = !usesExternalPlayer && !blockedBySourceFallback,
                                    indentLevel = 1,
                                    onToggle = {
                                        onUpdate { setAutoSwitchInternalPlayerOnError(!playerSettings.autoSwitchInternalPlayerOnError) }
                                    }
                                )
                            )
                            if (!usesExternalPlayer) {
                                add(
                                    FastSettingsRowItem.Toggle(
                                        id = "pb_release_decoder",
                                        title = stringResource(R.string.playback_release_decoder_on_background),
                                        subtitle = stringResource(R.string.playback_release_decoder_on_background_sub),
                                        checked = releaseDecoderOnBackground,
                                        indentLevel = 1,
                                        onToggle = { onUpdate { setReleaseDecoderOnBackground(!releaseDecoderOnBackground) } }
                                    )
                                )
                            }
                            if (playerSettings.playerPreference != PlayerPreference.INTERNAL) {
                                add(
                                    FastSettingsRowItem.SectionHeader(
                                        id = "pb_ext_hdr",
                                        title = stringResource(R.string.playback_external_player_label)
                                    )
                                )
                                add(
                                    FastSettingsRowItem.Toggle(
                                        id = "pb_ext_subs",
                                        title = stringResource(R.string.playback_external_forward_subtitles),
                                        subtitle = stringResource(R.string.playback_external_forward_subtitles_sub),
                                        checked = playerSettings.externalPlayerForwardSubtitles,
                                        indentLevel = 1,
                                        onToggle = {
                                            onUpdate { setExternalPlayerForwardSubtitles(!playerSettings.externalPlayerForwardSubtitles) }
                                        }
                                    )
                                )
                                add(
                                    FastSettingsRowItem.Toggle(
                                        id = "pb_ext_skip",
                                        title = stringResource(R.string.playback_external_send_skip_segments),
                                        subtitle = stringResource(R.string.playback_external_send_skip_segments_sub),
                                        checked = playerSettings.externalPlayerSendSkipSegments,
                                        indentLevel = 1,
                                        onToggle = {
                                            onUpdate { setExternalPlayerSendSkipSegments(!playerSettings.externalPlayerSendSkipSegments) }
                                        }
                                    )
                                )
                            }
                        }
                        else -> listOf(
                            FastSettingsRowItem.ComposeSlot(
                                id = "pb_slot_${section.name}",
                                contentKey = arrayOf(
                                    section.name,
                                    playerSettings,
                                    p2p,
                                    transparentLetterbox,
                                    zeroDoviLevel5
                                ).contentHashCode(),
                                content = {
                                    Column(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(start = 18.dp, top = 4.dp, bottom = 6.dp),
                                        verticalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        when (section) {
                                            PlaybackSection.STREAM_SELECTION -> PlaybackStreamSelectionSection(playerSettings, onUpdate, { openDialog = it })
                                            PlaybackSection.UP_NEXT -> PlaybackUpNextSection(playerSettings, onUpdate, { openDialog = it })
                                            PlaybackSection.SKIP_SEGMENTS -> PlaybackSkipSegmentsSection(playerSettings, onUpdate)
                                            PlaybackSection.PLAYER_INTERFACE -> PlaybackPlayerInterfaceSection(playerSettings, onUpdate)
                                            PlaybackSection.AUDIO -> PlaybackAudioSection(playerSettings, onUpdate, { openDialog = it })
                                            PlaybackSection.SUBTITLES -> PlaybackSubtitlesSection(playerSettings, onUpdate, { openDialog = it })
                                            PlaybackSection.VIDEO -> PlaybackVideoSection(playerSettings, transparentLetterbox, zeroDoviLevel5, onUpdate, { openDialog = it })
                                            PlaybackSection.BUFFER_NETWORK -> PlaybackBufferNetworkSection(playerSettings, onUpdate, { memoryUsageTrigger++ })
                                            PlaybackSection.P2P -> PlaybackP2pSection(
                                                p2p = p2p,
                                                onUpdate = onUpdate,
                                                onOpenDialog = { openDialog = it },
                                                onClearTorrentCache = {
                                                    torrentCacheClearResult = null
                                                    torrentCacheClearFailed = false
                                                    coroutineScope.launch {
                                                        runCatching { viewModel.clearTorrentCache() }
                                                            .onSuccess { torrentCacheClearResult = it }
                                                            .onFailure { torrentCacheClearFailed = true }
                                                    }
                                                }
                                            )
                                            PlaybackSection.PLAYER -> Unit
                                        }
                                    }
                                }
                            )
                        )
                    }
                }
            )
        }
    }

    FastSettingsNativeDetailPane(
        title = stringResource(R.string.playback_title),
        subtitle = stringResource(R.string.playback_subtitle),
        items = rows,
        sharedPool = sharedPool,
        focusController = focusController,
        onNavigateToRail = onNavigateToRail,
        footerOverlay = {
            AnimatedVisibility(
                visible = showMemoryUsage && (
                    playerSettings.bufferEngineEnabled ||
                        playerSettings.parallelNetworkEnabled ||
                        playerSettings.nuvioPerformanceModeEnabled
                    ),
                enter = fadeIn(),
                exit = fadeOut()
            ) {
                Box(
                    modifier = Modifier.fillMaxSize(),
                    contentAlignment = Alignment.BottomCenter
                ) {
                    PlaybackMemoryUsageCard(settings = playerSettings)
                }
            }
        }
    )

    PlaybackSettingsDialogs(
        dialog = openDialog,
        settings = playerSettings,
        p2p = p2p,
        installedAddonNames = installedAddonNames,
        enabledPluginNames = enabledPluginNames,
        onUpdate = onUpdate,
        onDismiss = {
            openDialog = null
            focusController.focusSavedOrFirst()
        }
    )
}

@Composable
internal fun FastSettingsLayoutNativeContent(
    essentialMode: Boolean,
    sharedPool: RecyclerView.RecycledViewPool,
    focusController: FastSettingsDetailFocusController,
    onNavigateToRail: () -> Boolean,
    viewModel: LayoutSettingsViewModel = hiltViewModel()
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val streamBadgeUiState by viewModel.streamBadgeUiState.collectAsStateWithLifecycle()
    val customPosterQrState by viewModel.customPosterQrState.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val sections = visibleLayoutSections(
        essentialMode = essentialMode,
        focusedPosterHasOptions = uiState.focusedPosterHasOptions()
    )
    var expandedSections by rememberSaveable(essentialMode) {
        mutableStateOf(if (essentialMode) listOf(LayoutSection.HOME_LAYOUT.name) else emptyList())
    }
    val customPosterQrFocusRequester = remember { FocusRequester() }
    val streamBadgeQrFocusRequester = remember { FocusRequester() }
    val openLabel = stringResource(R.string.layout_open)
    val closedLabel = stringResource(R.string.layout_closed)

    LaunchedEffect(streamBadgeUiState.serverError) {
        val error = streamBadgeUiState.serverError ?: return@LaunchedEffect
        Toast.makeText(context, error, Toast.LENGTH_SHORT).show()
    }

    val onEvent: (LayoutSettingsEvent) -> Unit = viewModel::onEvent
    val rows = buildList {
        for (section in sections) {
            val isExpanded = section.name in expandedSections
            val header = FastSettingsRowItem.CollapsibleHeader(
                id = "ly_sec_${section.name}",
                title = stringResource(section.title),
                subtitle = stringResource(section.description),
                value = if (isExpanded) openLabel else closedLabel,
                icon = layoutSectionIcon(section),
                expanded = isExpanded,
                onToggle = {
                    expandedSections = if (isExpanded) {
                        expandedSections - section.name
                    } else {
                        expandedSections + section.name
                    }
                }
            )
            addAll(
                buildFlatCollapsibleSettingsRows(header) {
                    when (section) {
                        LayoutSection.HOME_CONTENT -> buildList {
                            if (uiState.selectedLayout == HomeLayout.MODERN) {
                                add(
                                    FastSettingsRowItem.Toggle(
                                        id = "ly_modern_labels",
                                        title = stringResource(R.string.layout_poster_labels),
                                        subtitle = stringResource(R.string.layout_modern_poster_labels_sub),
                                        checked = uiState.modernPosterLabelsEnabled,
                                        indentLevel = 1,
                                        onToggle = {
                                            onEvent(LayoutSettingsEvent.SetModernPosterLabelsEnabled(!uiState.modernPosterLabelsEnabled))
                                        }
                                    )
                                )
                            } else {
                                add(
                                    FastSettingsRowItem.Toggle(
                                        id = "ly_poster_labels",
                                        title = stringResource(R.string.layout_poster_labels),
                                        subtitle = stringResource(R.string.layout_poster_labels_sub),
                                        checked = uiState.posterLabelsEnabled,
                                        indentLevel = 1,
                                        onToggle = {
                                            onEvent(LayoutSettingsEvent.SetPosterLabelsEnabled(!uiState.posterLabelsEnabled))
                                        }
                                    )
                                )
                                add(
                                    FastSettingsRowItem.Toggle(
                                        id = "ly_addon_name",
                                        title = stringResource(R.string.layout_addon_name),
                                        subtitle = stringResource(R.string.layout_addon_name_sub),
                                        checked = uiState.catalogAddonNameEnabled,
                                        indentLevel = 1,
                                        onToggle = {
                                            onEvent(LayoutSettingsEvent.SetCatalogAddonNameEnabled(!uiState.catalogAddonNameEnabled))
                                        }
                                    )
                                )
                            }
                            add(
                                FastSettingsRowItem.Toggle(
                                    id = "ly_catalog_type",
                                    title = stringResource(R.string.layout_catalog_type),
                                    subtitle = stringResource(R.string.layout_catalog_type_sub),
                                    checked = uiState.catalogTypeSuffixEnabled,
                                    indentLevel = 1,
                                    onToggle = {
                                        onEvent(LayoutSettingsEvent.SetCatalogTypeSuffixEnabled(!uiState.catalogTypeSuffixEnabled))
                                    }
                                )
                            )
                            add(
                                FastSettingsRowItem.Toggle(
                                    id = "ly_hide_unreleased",
                                    title = stringResource(R.string.layout_hide_unreleased),
                                    subtitle = stringResource(R.string.layout_hide_unreleased_sub),
                                    checked = uiState.hideUnreleasedContent,
                                    indentLevel = 1,
                                    onToggle = {
                                        onEvent(LayoutSettingsEvent.SetHideUnreleasedContent(!uiState.hideUnreleasedContent))
                                    }
                                )
                            )
                            add(
                                FastSettingsRowItem.Toggle(
                                    id = "ly_overall_ratings",
                                    title = stringResource(R.string.layout_overall_ratings),
                                    subtitle = stringResource(
                                        if (uiState.homeImdbRatingsVisibility.showRatings) {
                                            R.string.layout_overall_ratings_sub_on
                                        } else {
                                            R.string.layout_overall_ratings_sub_off
                                        }
                                    ),
                                    checked = uiState.homeImdbRatingsVisibility.showRatings,
                                    indentLevel = 1,
                                    onToggle = {
                                        val vis = if (uiState.homeImdbRatingsVisibility.showRatings) {
                                            HomeImdbRatingsVisibility.HIDE_ALL
                                        } else {
                                            HomeImdbRatingsVisibility.SHOW_ALL
                                        }
                                        onEvent(LayoutSettingsEvent.SetHomeImdbRatingsVisibility(vis))
                                    }
                                )
                            )
                            if (
                                uiState.selectedLayout == HomeLayout.MODERN ||
                                uiState.heroSectionEnabled ||
                                (uiState.selectedLayout == HomeLayout.CLASSIC && uiState.focusedPosterBackdropExpandEnabled)
                            ) {
                                add(
                                    FastSettingsRowItem.Toggle(
                                        id = "ly_hero_desc_scroll",
                                        title = stringResource(R.string.layout_hero_description_auto_scroll),
                                        subtitle = stringResource(R.string.layout_hero_description_auto_scroll_sub),
                                        checked = uiState.heroDescriptionAutoScrollEnabled,
                                        indentLevel = 1,
                                        onToggle = {
                                            onEvent(LayoutSettingsEvent.SetHeroDescriptionAutoScrollEnabled(!uiState.heroDescriptionAutoScrollEnabled))
                                        }
                                    )
                                )
                            }
                        }
                        else -> listOf(
                            FastSettingsRowItem.ComposeSlot(
                                id = "ly_slot_${section.name}",
                                contentKey = arrayOf(section.name, uiState, streamBadgeUiState).contentHashCode(),
                                content = {
                                    Column(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(start = 18.dp, top = 4.dp, bottom = 6.dp),
                                        verticalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        when (section) {
                                            LayoutSection.HOME_LAYOUT -> LayoutHomeLayoutSection(uiState, onEvent)
                                            LayoutSection.SIDEBAR -> LayoutSidebarSection(uiState, onEvent)
                                            LayoutSection.CONTINUE_WATCHING -> LayoutContinueWatchingSection(uiState, onEvent)
                                            LayoutSection.FOCUSED_POSTER -> LayoutFocusedPosterSection(uiState, onEvent)
                                            LayoutSection.POSTER_CARD -> LayoutPosterCardSection(uiState, onEvent)
                                            LayoutSection.CARD_DEPTH -> LayoutCardDepthSection(uiState, onEvent)
                                            LayoutSection.CUSTOM_POSTERS -> LayoutCustomPosterSection(
                                                uiState = uiState,
                                                onEvent = onEvent,
                                                onConfigureViaPhone = viewModel::startCustomPosterQrMode,
                                                focusRequester = customPosterQrFocusRequester
                                            )
                                            LayoutSection.DETAIL_PAGE -> LayoutDetailPageSection(uiState, onEvent)
                                            LayoutSection.STREAMS -> LayoutStreamsSection(
                                                streamBadgeUiState = streamBadgeUiState,
                                                onShowFileSizeBadgesChange = viewModel::setShowFileSizeBadges,
                                                onShowAddonLogoChange = viewModel::setShowAddonLogo,
                                                onBadgePlacementSelected = viewModel::setStreamBadgePlacement,
                                                onConfigureBadges = viewModel::startStreamBadgeQrMode,
                                                onShowInPlayerChange = viewModel::setShowBadgesInPlayer,
                                                onPlayerBadgeSourceSelected = viewModel::setPlayerBadgeSource,
                                                configureBadgesFocusRequester = streamBadgeQrFocusRequester
                                            )
                                            LayoutSection.HOME_CONTENT -> Unit
                                        }
                                    }
                                }
                            )
                        )
                    }
                }
            )
        }
    }

    FastSettingsNativeDetailPane(
        title = stringResource(R.string.layout_title),
        subtitle = stringResource(if (essentialMode) R.string.layout_selection_subtitle else R.string.layout_subtitle),
        items = rows,
        sharedPool = sharedPool,
        focusController = focusController,
        onNavigateToRail = onNavigateToRail,
        footerOverlay = {
            if (streamBadgeUiState.isQrModeActive) {
                QrCodeOverlay(
                    qrBitmap = streamBadgeUiState.qrCodeBitmap,
                    serverUrl = streamBadgeUiState.serverUrl,
                    instruction = stringResource(R.string.stream_badge_qr_instruction),
                    onClose = {
                        viewModel.stopStreamBadgeQrMode()
                        focusController.focusSavedOrFirst()
                    },
                    qrSize = 168.dp,
                    modifier = Modifier.clip(settingsGroupShape())
                )
            }
            if (customPosterQrState.isActive) {
                QrCodeOverlay(
                    qrBitmap = customPosterQrState.qrCodeBitmap,
                    serverUrl = customPosterQrState.serverUrl,
                    instruction = stringResource(R.string.custom_poster_qr_instruction),
                    onClose = {
                        viewModel.stopCustomPosterQrMode()
                        focusController.focusSavedOrFirst()
                    },
                    qrSize = 168.dp,
                    modifier = Modifier.clip(settingsGroupShape())
                )
            }
        }
    )
}

@Composable
private fun settingsUiStyleLabel(style: SettingsUiStyle): String = when (style) {
    SettingsUiStyle.CLASSIC -> stringResource(R.string.settings_style_classic)
    SettingsUiStyle.ZEN -> stringResource(R.string.settings_style_zen)
    SettingsUiStyle.HORIZON -> stringResource(R.string.settings_style_horizon)
}

@Composable
private fun appThemeLabel(theme: AppTheme): String = when (theme) {
    AppTheme.CUSTOM -> stringResource(R.string.theme_color_custom)
    AppTheme.GOLD -> stringResource(R.string.theme_color_gold)
    AppTheme.JADE -> stringResource(R.string.theme_color_jade)
    AppTheme.ROSE_GOLD -> stringResource(R.string.theme_color_rose_gold)
    AppTheme.ARCTIC_BLUE -> stringResource(R.string.theme_color_arctic_blue)
    AppTheme.GRAPHITE -> stringResource(R.string.theme_color_graphite)
    AppTheme.CRIMSON -> stringResource(R.string.theme_color_crimson)
    AppTheme.OCEAN -> stringResource(R.string.theme_color_ocean)
    AppTheme.VIOLET -> stringResource(R.string.theme_color_violet)
    AppTheme.EMERALD -> stringResource(R.string.theme_color_emerald)
    AppTheme.AMBER -> stringResource(R.string.theme_color_amber)
    AppTheme.ROSE -> stringResource(R.string.theme_color_rose)
    AppTheme.WHITE -> stringResource(R.string.theme_color_white)
}

@Composable
private fun playbackPlayerPrefLabel(preference: PlayerPreference): String = when (preference) {
    PlayerPreference.INTERNAL -> stringResource(R.string.playback_player_internal)
    PlayerPreference.EXTERNAL -> stringResource(R.string.playback_player_external)
    PlayerPreference.ASK_EVERY_TIME -> stringResource(R.string.playback_player_ask)
}

@Composable
private fun playbackInternalEngineLabel(engine: InternalPlayerEngine): String = when (engine) {
    InternalPlayerEngine.EXOPLAYER -> stringResource(R.string.playback_engine_exoplayer)
    InternalPlayerEngine.MVP_PLAYER -> stringResource(R.string.playback_engine_mvplayer)
    InternalPlayerEngine.AUTO -> stringResource(R.string.playback_player_auto)
}

private fun playbackSectionIcon(section: PlaybackSection): FastSettingsIconKind = when (section) {
    PlaybackSection.PLAYER -> FastSettingsIconKind.DISPLAY
    PlaybackSection.STREAM_SELECTION -> FastSettingsIconKind.PLAYLIST
    PlaybackSection.UP_NEXT -> FastSettingsIconKind.QUEUE_NEXT
    PlaybackSection.SKIP_SEGMENTS -> FastSettingsIconKind.FAST_FORWARD
    PlaybackSection.PLAYER_INTERFACE -> FastSettingsIconKind.LAYERS
    PlaybackSection.AUDIO -> FastSettingsIconKind.VOLUME
    PlaybackSection.SUBTITLES -> FastSettingsIconKind.SUBTITLES
    PlaybackSection.VIDEO -> FastSettingsIconKind.VIDEO
    PlaybackSection.BUFFER_NETWORK -> FastSettingsIconKind.NETWORK
    PlaybackSection.P2P -> FastSettingsIconKind.HUB
}

private fun layoutSectionIcon(section: LayoutSection): FastSettingsIconKind = when (section) {
    LayoutSection.HOME_LAYOUT -> FastSettingsIconKind.DASHBOARD
    LayoutSection.HOME_CONTENT -> FastSettingsIconKind.AGENDA
    LayoutSection.SIDEBAR -> FastSettingsIconKind.SIDEBAR
    LayoutSection.CONTINUE_WATCHING -> FastSettingsIconKind.HISTORY
    LayoutSection.FOCUSED_POSTER -> FastSettingsIconKind.FOCUS
    LayoutSection.POSTER_CARD -> FastSettingsIconKind.ROUNDED
    LayoutSection.CARD_DEPTH -> FastSettingsIconKind.DEPTH
    LayoutSection.CUSTOM_POSTERS -> FastSettingsIconKind.PHOTO
    LayoutSection.DETAIL_PAGE -> FastSettingsIconKind.DESCRIPTION
    LayoutSection.STREAMS -> FastSettingsIconKind.LIST
}

private tailrec fun Context.findNativeActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findNativeActivity()
    else -> null
}
