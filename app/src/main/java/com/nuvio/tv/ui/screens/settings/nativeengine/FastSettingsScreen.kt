@file:OptIn(androidx.tv.material3.ExperimentalTvMaterial3Api::class)

package com.nuvio.tv.ui.screens.settings.nativeengine

import android.view.ViewGroup
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusDirection
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.nuvio.tv.BuildConfig
import com.nuvio.tv.LocalOpenSidebar
import com.nuvio.tv.LocalSidebarExpanded
import com.nuvio.tv.R
import com.nuvio.tv.core.build.AppFeaturePolicy
import com.nuvio.tv.domain.model.ExperienceMode
import com.nuvio.tv.domain.model.SettingsUiStyle
import com.nuvio.tv.ui.leanback.pool.LeanbackPoolManager
import com.nuvio.tv.ui.screens.party.PartyViewModel
import com.nuvio.tv.ui.screens.settings.AdvancedSettingsContent
import com.nuvio.tv.ui.screens.settings.DebugSettingsContent
import com.nuvio.tv.ui.screens.settings.EssentialPlaybackSettingsContent
import com.nuvio.tv.ui.screens.settings.ExperienceModeSettingsViewModel
import com.nuvio.tv.ui.screens.settings.ProfileSettingsViewModel
import com.nuvio.tv.ui.screens.settings.SettingsCategory
import com.nuvio.tv.ui.screens.settings.SettingsDetailHeader
import com.nuvio.tv.ui.screens.settings.SettingsGroupCard
import com.nuvio.tv.ui.screens.settings.SettingsWorkspaceSurface
import com.nuvio.tv.ui.screens.settings.TrackingSettingsContent
import com.nuvio.tv.ui.screens.settings.startsNewGroup
import com.nuvio.tv.ui.screens.settings.visibleSettingsCategories
import com.nuvio.tv.ui.screens.settings.fork.ExtensionsSettingsContent
import com.nuvio.tv.ui.theme.NuvioTheme
import com.nuvio.tv.ui.util.isRtlLayout
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicReference

private sealed interface FastExperienceLoadState {
    data object Loading : FastExperienceLoadState
    data class Loaded(val mode: ExperienceMode?) : FastExperienceLoadState
}

/**
 * Level-3 Native Leanback Settings Engine host supporting all 3 UI styles
 * (`CLASSIC`, `ZEN`, `HORIZON`) at 60fps:
 * - Native Leanback Rail (`VerticalGridView`) / Top Bar (`HorizontalGridView`) with 180ms hold debounce.
 * - Zero `AnimatedContent` double-screen composition and zero Compose focus retry loops.
 * - Direct View-to-View focus handoff for native detail categories and seamless handoff for
 *   specialized Compose sub-screens (which also run on upgraded zero-recomposition `drawBehind` rows).
 */
@Composable
fun FastSettingsScreen(
    @Suppress("UNUSED_PARAMETER") showBuiltInHeader: Boolean = true,
    onNavigateToAddons: () -> Unit = {},
    onNavigateToPlugins: () -> Unit = {},
    onNavigateToCatalogOrder: () -> Unit = {},
    onNavigateToCollections: () -> Unit = {},
    onNavigateToAuthQrSignIn: () -> Unit = {},
    onNavigateToManageProfiles: () -> Unit = {},
    onNavigateToSupportersContributors: () -> Unit = {},
    onNavigateToLicensesAttributions: () -> Unit = {},
    onNavigateToWatchParty: () -> Unit = {},
    profileViewModel: ProfileSettingsViewModel = hiltViewModel(),
    experienceModeViewModel: ExperienceModeSettingsViewModel = hiltViewModel(),
    partyViewModel: PartyViewModel = hiltViewModel()
) {
    val isPrimaryProfileActive by profileViewModel.isPrimaryProfileActive.collectAsStateWithLifecycle()
    val isAddonManagementReadOnly by profileViewModel.isAddonManagementReadOnly.collectAsStateWithLifecycle()
    val isWatchPartyAvailable by partyViewModel.party.available.collectAsStateWithLifecycle()
    val experienceState by remember(experienceModeViewModel) {
        experienceModeViewModel.mode.map<ExperienceMode?, FastExperienceLoadState> {
            FastExperienceLoadState.Loaded(it)
        }
    }.collectAsStateWithLifecycle(initialValue = FastExperienceLoadState.Loading)

    if (experienceState !is FastExperienceLoadState.Loaded) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(NuvioTheme.colors.Background)
        )
        return
    }
    val isEssentialMode = (experienceState as FastExperienceLoadState.Loaded).mode == ExperienceMode.ESSENTIAL
    val visibleCategories = remember(isPrimaryProfileActive, isEssentialMode, isWatchPartyAvailable) {
        visibleSettingsCategories(
            isPrimaryProfile = isPrimaryProfileActive,
            isEssentialMode = isEssentialMode,
            isDebugBuild = BuildConfig.IS_DEBUG_BUILD,
            isWatchPartyAvailable = isWatchPartyAvailable
        )
    }

    val railEntries = visibleCategories.mapIndexed { idx, category ->
        FastSettingsRailEntry(
            category = category,
            title = settingsCategoryLabel(category),
            icon = categoryIconKind(category),
            startsNewGroup = visibleCategories.startsNewGroup(idx)
        )
    }

    val theme = rememberFastSettingsThemeStyle()
    val isHorizon = theme.uiStyle == SettingsUiStyle.HORIZON
    val isRtl = isRtlLayout()
    val openSidebar = LocalOpenSidebar.current
    val latestOpenSidebar = rememberUpdatedState(openSidebar)
    val isSidebarExpanded = LocalSidebarExpanded.current
    val focusManager = LocalFocusManager.current
    val coroutineScope = rememberCoroutineScope()

    var selectedCategory by rememberSaveable {
        mutableStateOf(visibleCategories.firstOrNull() ?: SettingsCategory.APPEARANCE)
    }
    if (selectedCategory !in visibleCategories && visibleCategories.isNotEmpty()) {
        selectedCategory = visibleCategories.first()
    }

    var integrationSection by rememberSaveable { mutableStateOf(FastIntegrationSubSection.HUB) }
    var detailHasFocus by remember { mutableStateOf(false) }

    val sharedSettingsPool = remember { LeanbackPoolManager.createSettingsPool() }
    val detailFocusControllers = remember {
        SettingsCategory.entries.associateWith { FastSettingsDetailFocusController() }
    }
    val composeDetailFocusRequester = remember { FocusRequester() }
    val railVerticalRef = remember { AtomicReference<FastSettingsRailGridView?>(null) }
    val railTopBarRef = remember { AtomicReference<FastSettingsTopBarGridView?>(null) }
    var pendingRailSelectJob by remember { mutableStateOf<Job?>(null) }

    fun focusRail(category: SettingsCategory = selectedCategory): Boolean {
        detailHasFocus = false
        return if (isHorizon) {
            railTopBarRef.get()?.focusCategory(category) == true
        } else {
            railVerticalRef.get()?.focusCategory(category) == true
        }
    }

    fun usesNativeDetailGrid(category: SettingsCategory): Boolean = when (category) {
        SettingsCategory.PROFILES,
        SettingsCategory.WATCH_PARTY,
        SettingsCategory.APPEARANCE,
        SettingsCategory.LAYOUT,
        SettingsCategory.CONTENT_DISCOVERY,
        SettingsCategory.ABOUT,
        SettingsCategory.EXPERIENCE -> true
        SettingsCategory.PLAYBACK -> !isEssentialMode
        SettingsCategory.ADVANCED -> isEssentialMode
        SettingsCategory.INTEGRATION -> integrationSection == FastIntegrationSubSection.HUB
        SettingsCategory.ACCOUNT,
        SettingsCategory.EXTENSIONS,
        SettingsCategory.TRACKING,
        SettingsCategory.DEBUG -> false
    }

    fun focusDetail(category: SettingsCategory = selectedCategory): Boolean {
        pendingRailSelectJob?.cancel()
        if (selectedCategory != category) {
            selectedCategory = category
        }
        if (usesNativeDetailGrid(category)) {
            val controller = detailFocusControllers[category]
            if (controller?.focusSavedOrFirst() == true) {
                detailHasFocus = true
                return true
            }
        }
        val moved = runCatching {
            composeDetailFocusRequester.requestFocus()
            true
        }.getOrDefault(false)
        if (moved) {
            detailHasFocus = true
            return true
        }
        val dir = when {
            isHorizon -> FocusDirection.Down
            isRtl -> FocusDirection.Left
            else -> FocusDirection.Right
        }
        val fallbackMoved = focusManager.moveFocus(dir)
        if (fallbackMoved) detailHasFocus = true
        return fallbackMoved
    }

    val railAdapter = remember {
        FastSettingsRailAdapter(
            isHorizontalBar = isHorizon,
            theme = theme,
            onCategoryFocused = { category, immediate ->
                pendingRailSelectJob?.cancel()
                if (category == selectedCategory) return@FastSettingsRailAdapter
                if (immediate) {
                    if (category != SettingsCategory.INTEGRATION) {
                        integrationSection = FastIntegrationSubSection.HUB
                    }
                    selectedCategory = category
                } else {
                    pendingRailSelectJob = coroutineScope.launch {
                        delay(SETTINGS_RAIL_HOLD_SELECT_DEBOUNCE_MS)
                        if (category != SettingsCategory.INTEGRATION) {
                            integrationSection = FastIntegrationSubSection.HUB
                        }
                        selectedCategory = category
                    }
                }
            },
            onCategoryClicked = { category ->
                pendingRailSelectJob?.cancel()
                if (category == SettingsCategory.INTEGRATION && selectedCategory == category) {
                    integrationSection = FastIntegrationSubSection.HUB
                }
                selectedCategory = category
                focusDetail(category)
            }
        )
    }

    // Initial focus onto active Rail item when entering Settings.
    LaunchedEffect(isHorizon) {
        delay(32)
        if (!isSidebarExpanded && !detailHasFocus) {
            focusRail(selectedCategory)
        }
    }

    // Restore focus to Rail when App Sidebar closes.
    val wasSidebarExpanded = remember { AtomicBoolean(false) }
    LaunchedEffect(isSidebarExpanded) {
        if (wasSidebarExpanded.getAndSet(isSidebarExpanded) && !isSidebarExpanded) {
            focusRail(selectedCategory)
        }
    }

    // Pressing Back inside Detail Pane returns focus cleanly to Rail (or Hub if inside Integration sub-section).
    BackHandler(enabled = detailHasFocus) {
        if (selectedCategory == SettingsCategory.INTEGRATION && integrationSection != FastIntegrationSubSection.HUB) {
            integrationSection = FastIntegrationSubSection.HUB
        } else {
            focusRail(selectedCategory)
        }
    }

    DisposableEffect(Unit) {
        onDispose {
            pendingRailSelectJob?.cancel()
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(NuvioTheme.colors.Background)
            .padding(
                horizontal = if (isHorizon) NuvioTheme.spacing.xxl else NuvioTheme.spacing.xl,
                vertical = if (isHorizon) NuvioTheme.spacing.lg else NuvioTheme.spacing.md
            )
    ) {
        SettingsWorkspaceSurface(modifier = Modifier.fillMaxSize()) {
            if (isHorizon) {
                Column(
                    modifier = Modifier.fillMaxSize(),
                    verticalArrangement = Arrangement.spacedBy(NuvioTheme.spacing.md)
                ) {
                    AndroidView(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(54.dp)
                            .graphicsLayer { clip = false },
                        factory = { ctx ->
                            FastSettingsTopBarGridView(ctx).apply {
                                layoutParams = ViewGroup.LayoutParams(
                                    ViewGroup.LayoutParams.MATCH_PARENT,
                                    ctx.dpToPx(54f)
                                )
                                railAdapter.setHoldingProvider { isHoldingHorizontalKey }
                                onNavigateToDetail = { focusDetail(selectedCategory) }
                                onNavigateToSidebar = {
                                    latestOpenSidebar.value?.let { open ->
                                        open()
                                        true
                                    } ?: false
                                }
                                railAdapter.submit(railEntries, selectedCategory, theme, horizontalBar = true)
                                adapter = railAdapter
                                railTopBarRef.set(this)
                            }
                        },
                        update = { bar ->
                            railTopBarRef.set(bar)
                            railAdapter.setHoldingProvider { bar.isHoldingHorizontalKey }
                            railAdapter.submit(railEntries, selectedCategory, theme, horizontalBar = true)
                            if (bar.adapter !== railAdapter) bar.adapter = railAdapter
                        },
                        onRelease = { bar ->
                            if (railTopBarRef.get() === bar) railTopBarRef.set(null)
                            bar.adapter = null
                        }
                    )

                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxWidth()
                            .onFocusChanged { detailHasFocus = it.hasFocus }
                            .onKeyEvent { event ->
                                if (event.type == KeyEventType.KeyDown &&
                                    event.key == Key.DirectionUp &&
                                    !usesNativeDetailGrid(selectedCategory)
                                ) {
                                    val movedUp = focusManager.moveFocus(FocusDirection.Up)
                                    if (!movedUp) {
                                        focusRail(selectedCategory)
                                        true
                                    } else {
                                        false
                                    }
                                } else {
                                    false
                                }
                            }
                    ) {
                        Box(
                            modifier = Modifier
                                .align(Alignment.TopCenter)
                                .fillMaxHeight()
                                .widthIn(max = 880.dp)
                                .fillMaxWidth()
                        ) {
                            FastSettingsDetailRouter(
                                selectedCategory = selectedCategory,
                                isEssentialMode = isEssentialMode,
                                isAddonManagementReadOnly = isAddonManagementReadOnly,
                                sharedPool = sharedSettingsPool,
                                focusController = detailFocusControllers.getValue(selectedCategory),
                                composeFocusRequester = composeDetailFocusRequester,
                                experienceModeViewModel = experienceModeViewModel,
                                integrationSection = integrationSection,
                                onSelectIntegrationSection = { integrationSection = it },
                                onNavigateToRail = { focusRail(selectedCategory) },
                                onNavigateToManageProfiles = onNavigateToManageProfiles,
                                onNavigateToAddons = onNavigateToAddons,
                                onNavigateToPlugins = onNavigateToPlugins,
                                onNavigateToCatalogOrder = onNavigateToCatalogOrder,
                                onNavigateToCollections = onNavigateToCollections,
                                onNavigateToAuthQrSignIn = onNavigateToAuthQrSignIn,
                                onNavigateToSupportersContributors = onNavigateToSupportersContributors,
                                onNavigateToLicensesAttributions = onNavigateToLicensesAttributions,
                                onNavigateToWatchParty = onNavigateToWatchParty
                            )
                        }
                    }
                }
            } else {
                Row(
                    modifier = Modifier.fillMaxSize(),
                    horizontalArrangement = Arrangement.spacedBy(NuvioTheme.spacing.lg)
                ) {
                    AndroidView(
                        modifier = Modifier
                            .width(240.dp)
                            .fillMaxHeight()
                            .graphicsLayer { clip = false },
                        factory = { ctx ->
                            FastSettingsRailGridView(ctx).apply {
                                layoutParams = ViewGroup.LayoutParams(
                                    ctx.dpToPx(240f),
                                    ViewGroup.LayoutParams.MATCH_PARENT
                                )
                                railAdapter.setHoldingProvider { isHoldingVerticalKey }
                                onNavigateToDetail = { focusDetail(selectedCategory) }
                                onNavigateToSidebar = {
                                    latestOpenSidebar.value?.let { open ->
                                        open()
                                        true
                                    } ?: false
                                }
                                railAdapter.submit(railEntries, selectedCategory, theme, horizontalBar = false)
                                adapter = railAdapter
                                railVerticalRef.set(this)
                            }
                        },
                        update = { rail ->
                            railVerticalRef.set(rail)
                            railAdapter.setHoldingProvider { rail.isHoldingVerticalKey }
                            railAdapter.submit(railEntries, selectedCategory, theme, horizontalBar = false)
                            if (rail.adapter !== railAdapter) rail.adapter = railAdapter
                        },
                        onRelease = { rail ->
                            if (railVerticalRef.get() === rail) railVerticalRef.set(null)
                            rail.adapter = null
                        }
                    )

                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxHeight()
                            .onFocusChanged { detailHasFocus = it.hasFocus }
                            .onKeyEvent { event ->
                                val toRailKey = if (isRtl) Key.DirectionRight else Key.DirectionLeft
                                if (event.type == KeyEventType.KeyDown &&
                                    event.key == toRailKey &&
                                    !usesNativeDetailGrid(selectedCategory)
                                ) {
                                    val moved = focusManager.moveFocus(if (isRtl) FocusDirection.Right else FocusDirection.Left)
                                    if (!moved) {
                                        focusRail(selectedCategory)
                                    }
                                    true
                                } else {
                                    false
                                }
                            }
                    ) {
                        FastSettingsDetailRouter(
                            selectedCategory = selectedCategory,
                            isEssentialMode = isEssentialMode,
                            isAddonManagementReadOnly = isAddonManagementReadOnly,
                            sharedPool = sharedSettingsPool,
                            focusController = detailFocusControllers.getValue(selectedCategory),
                            composeFocusRequester = composeDetailFocusRequester,
                            experienceModeViewModel = experienceModeViewModel,
                            integrationSection = integrationSection,
                            onSelectIntegrationSection = { integrationSection = it },
                            onNavigateToRail = { focusRail(selectedCategory) },
                            onNavigateToManageProfiles = onNavigateToManageProfiles,
                            onNavigateToAddons = onNavigateToAddons,
                            onNavigateToPlugins = onNavigateToPlugins,
                            onNavigateToCatalogOrder = onNavigateToCatalogOrder,
                            onNavigateToCollections = onNavigateToCollections,
                            onNavigateToAuthQrSignIn = onNavigateToAuthQrSignIn,
                            onNavigateToSupportersContributors = onNavigateToSupportersContributors,
                            onNavigateToLicensesAttributions = onNavigateToLicensesAttributions,
                            onNavigateToWatchParty = onNavigateToWatchParty
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun FastSettingsDetailRouter(
    selectedCategory: SettingsCategory,
    isEssentialMode: Boolean,
    isAddonManagementReadOnly: Boolean,
    sharedPool: androidx.recyclerview.widget.RecyclerView.RecycledViewPool,
    focusController: FastSettingsDetailFocusController,
    composeFocusRequester: FocusRequester,
    experienceModeViewModel: ExperienceModeSettingsViewModel,
    integrationSection: FastIntegrationSubSection,
    onSelectIntegrationSection: (FastIntegrationSubSection) -> Unit,
    onNavigateToRail: () -> Boolean,
    onNavigateToManageProfiles: () -> Unit,
    onNavigateToAddons: () -> Unit,
    onNavigateToPlugins: () -> Unit,
    onNavigateToCatalogOrder: () -> Unit,
    onNavigateToCollections: () -> Unit,
    onNavigateToAuthQrSignIn: () -> Unit,
    onNavigateToSupportersContributors: () -> Unit,
    onNavigateToLicensesAttributions: () -> Unit,
    onNavigateToWatchParty: () -> Unit
) {
    when (selectedCategory) {
        SettingsCategory.PROFILES -> FastSettingsProfilesNativeContent(
            onManageProfiles = onNavigateToManageProfiles,
            sharedPool = sharedPool,
            focusController = focusController,
            onNavigateToRail = onNavigateToRail
        )
        SettingsCategory.WATCH_PARTY -> FastSettingsWatchPartyNativeContent(
            onOpen = onNavigateToWatchParty,
            sharedPool = sharedPool,
            focusController = focusController,
            onNavigateToRail = onNavigateToRail
        )
        SettingsCategory.EXPERIENCE -> FastSettingsEssentialAdvancedNativeContent(
            experienceModeViewModel = experienceModeViewModel,
            sharedPool = sharedPool,
            focusController = focusController,
            onNavigateToRail = onNavigateToRail
        )
        SettingsCategory.APPEARANCE -> FastSettingsAppearanceNativeContent(
            sharedPool = sharedPool,
            focusController = focusController,
            onNavigateToRail = onNavigateToRail
        )
        SettingsCategory.LAYOUT -> FastSettingsLayoutNativeContent(
            essentialMode = isEssentialMode,
            sharedPool = sharedPool,
            focusController = focusController,
            onNavigateToRail = onNavigateToRail
        )
        SettingsCategory.PLAYBACK -> if (isEssentialMode) {
            EssentialPlaybackSettingsContent(initialFocusRequester = composeFocusRequester)
        } else {
            FastSettingsPlaybackNativeContent(
                sharedPool = sharedPool,
                focusController = focusController,
                onNavigateToRail = onNavigateToRail
            )
        }
        SettingsCategory.CONTENT_DISCOVERY -> FastSettingsContentDiscoveryNativeContent(
            onNavigateToAddons = onNavigateToAddons,
            onNavigateToPlugins = onNavigateToPlugins,
            onNavigateToCatalogOrder = onNavigateToCatalogOrder,
            onNavigateToCollections = onNavigateToCollections,
            showPlugins = AppFeaturePolicy.pluginsEnabled && !isEssentialMode,
            showCatalogOrder = !isAddonManagementReadOnly && !isEssentialMode,
            showCollections = !isEssentialMode,
            sharedPool = sharedPool,
            focusController = focusController,
            onNavigateToRail = onNavigateToRail
        )
        SettingsCategory.INTEGRATION -> FastSettingsIntegrationNativeContent(
            selectedSection = integrationSection,
            onSelectSection = onSelectIntegrationSection,
            sharedPool = sharedPool,
            focusController = focusController,
            onNavigateToRail = onNavigateToRail
        )
        SettingsCategory.ABOUT -> FastSettingsAboutNativeContent(
            onNavigateToSupportersContributors = onNavigateToSupportersContributors,
            onNavigateToLicensesAttributions = onNavigateToLicensesAttributions,
            sharedPool = sharedPool,
            focusController = focusController,
            onNavigateToRail = onNavigateToRail
        )
        SettingsCategory.ADVANCED -> if (isEssentialMode) {
            FastSettingsEssentialAdvancedNativeContent(
                experienceModeViewModel = experienceModeViewModel,
                sharedPool = sharedPool,
                focusController = focusController,
                onNavigateToRail = onNavigateToRail
            )
        } else {
            AdvancedSettingsContent(
                initialFocusRequester = composeFocusRequester,
                experienceModeViewModel = experienceModeViewModel
            )
        }
        SettingsCategory.EXTENSIONS -> ExtensionsSettingsContent(
            initialFocusRequester = composeFocusRequester,
            autoFocusEnabled = false,
            onNavigateToAddons = onNavigateToAddons
        )
        SettingsCategory.TRACKING -> TrackingSettingsContent(
            initialFocusRequester = composeFocusRequester
        )
        SettingsCategory.ACCOUNT -> FastAccountInlineHost(
            onNavigateToAuthQrSignIn = onNavigateToAuthQrSignIn,
            initialFocusRequester = composeFocusRequester
        )
        SettingsCategory.DEBUG -> DebugSettingsContent()
    }
}

@Composable
private fun FastAccountInlineHost(
    onNavigateToAuthQrSignIn: () -> Unit,
    initialFocusRequester: FocusRequester
) {
    val accountViewModel: com.nuvio.tv.ui.screens.account.AccountViewModel = hiltViewModel()
    val accountUiState by accountViewModel.uiState.collectAsStateWithLifecycle()

    Column(
        modifier = Modifier.fillMaxSize(),
        verticalArrangement = Arrangement.spacedBy(NuvioTheme.spacing.md)
    ) {
        SettingsDetailHeader(
            title = stringResource(R.string.settings_account),
            subtitle = stringResource(R.string.settings_account_section_subtitle)
        )
        SettingsGroupCard(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f)
        ) {
            com.nuvio.tv.ui.screens.account.AccountSettingsContent(
                uiState = accountUiState,
                viewModel = accountViewModel,
                onNavigateToAuthQrSignIn = onNavigateToAuthQrSignIn,
                initialFocusRequester = initialFocusRequester
            )
        }
    }
}

@Composable
private fun settingsCategoryLabel(category: SettingsCategory): String = when (category) {
    SettingsCategory.ACCOUNT -> stringResource(R.string.settings_account)
    SettingsCategory.PROFILES -> stringResource(R.string.settings_profiles)
    SettingsCategory.WATCH_PARTY -> stringResource(R.string.party_title)
    SettingsCategory.APPEARANCE -> stringResource(R.string.appearance_title)
    SettingsCategory.LAYOUT -> stringResource(R.string.settings_layout)
    SettingsCategory.CONTENT_DISCOVERY -> stringResource(R.string.settings_content_discovery)
    SettingsCategory.PLAYBACK -> stringResource(R.string.settings_playback)
    SettingsCategory.INTEGRATION -> stringResource(R.string.settings_integration)
    SettingsCategory.EXTENSIONS -> stringResource(R.string.settings_extensions)
    SettingsCategory.TRACKING -> stringResource(R.string.settings_tracking_title)
    SettingsCategory.ADVANCED -> stringResource(R.string.settings_advanced)
    SettingsCategory.ABOUT -> stringResource(R.string.about_title)
    SettingsCategory.DEBUG -> stringResource(R.string.settings_debug)
    SettingsCategory.EXPERIENCE -> stringResource(R.string.settings_experience)
}
