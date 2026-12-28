package com.nuvio.tv.ui.screens.home

import android.view.ViewGroup
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.tv.material3.ExperimentalTvMaterial3Api
import androidx.tv.material3.MaterialTheme
import coil3.imageLoader
import com.nuvio.tv.LocalContentFocusRequester
import com.nuvio.tv.LocalOpenSidebar
import com.nuvio.tv.LocalRequestUpdateBannerFocus
import com.nuvio.tv.LocalSidebarExpanded
import com.nuvio.tv.R
import com.nuvio.tv.core.image.HomeImageLoadingProfile
import com.nuvio.tv.core.image.HomePosterPriority
import com.nuvio.tv.core.image.HomePosterScroll
import com.nuvio.tv.core.image.HomePosterViewport
import com.nuvio.tv.core.image.HomeStartCalm
import com.nuvio.tv.core.poster.withHomeLandscapePosters
import com.nuvio.tv.domain.model.CollectionFolder
import com.nuvio.tv.domain.model.ContinueWatchingCardStyle
import com.nuvio.tv.domain.model.MetaPreview
import com.nuvio.tv.domain.model.PosterShape
import com.nuvio.tv.domain.model.isPlaceholder
import com.nuvio.tv.domain.model.legacyKey
import com.nuvio.tv.domain.model.stableKey
import com.nuvio.tv.ui.components.ContinueWatchingOptionsDialog
import com.nuvio.tv.ui.components.HeroCarousel
import com.nuvio.tv.ui.components.HeroCarouselBackdrop
import com.nuvio.tv.ui.components.LoadingIndicator
import com.nuvio.tv.ui.components.LocalLandscapePosterMode
import com.nuvio.tv.ui.components.LocalStartupSplashEnabled
import com.nuvio.tv.ui.components.PosterCardStyle
import com.nuvio.tv.ui.components.continueWatchingImageModel
import com.nuvio.tv.ui.components.continueWatchingUsesEpisodeThumbnails
import com.nuvio.tv.ui.leanback.core.LeanbackArtworkLoader
import com.nuvio.tv.ui.leanback.core.LeanbackCardExpandSpec
import com.nuvio.tv.ui.leanback.core.rememberLeanbackExpandedTrailerHost
import com.nuvio.tv.ui.leanback.core.rememberLeanbackThemeStyle
import com.nuvio.tv.ui.leanback.pool.LeanbackPoolManager
import com.nuvio.tv.ui.theme.NuvioTheme
import com.nuvio.tv.ui.util.asStable
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.filter
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicReference

private class FocusSnapshot(
    var rowIndex: Int,
    var itemIndex: Int,
    var rowKey: String? = null
)

private data class ClassicVisibilityWindow(
    val firstVisible: Int,
    val lastVisible: Int,
    val rowsOffset: Int,
    val rowCount: Int
)

private data class ClassicVerticalPrefetchSnapshot(
    val lastVisible: Int,
    val signature: String,
    val isScrolling: Boolean
)

private const val CLASSIC_CATALOG_POSTER_SCALE = 1.35f
private const val CLASSIC_SECONDARY_ROW_POSTER_SCALE = 1.2f
private val CLASSIC_ROW_HEADER_FOCUS_INSET = 85.dp
private val CLASSIC_IMMERSIVE_FADE_DISTANCE = 180.dp

@OptIn(ExperimentalTvMaterial3Api::class)
@Composable
fun ClassicHomeContent(
    uiState: HomeUiState,
    posterCardStyle: PosterCardStyle,
    focusState: HomeScreenFocusState,
    trailerPreviewUrls: Map<String, String>,
    trailerPreviewAudioUrls: Map<String, String>,
    onNavigateToDetail: (String, String, String) -> Unit,
    onContinueWatchingClick: (ContinueWatchingItem) -> Unit,
    onContinueWatchingDetails: (ContinueWatchingItem) -> Unit,
    onContinueWatchingStartFromBeginning: (ContinueWatchingItem) -> Unit = {},
    onContinueWatchingPlayManually: (ContinueWatchingItem) -> Unit = {},
    showContinueWatchingManualPlayOption: Boolean = false,
    onNavigateToCatalogSeeAll: (String, String, String) -> Unit,
    onNavigateToFolderDetail: (String, String) -> Unit = { _, _ -> },
    onRemoveContinueWatching: (String, Int?, Int?, Boolean) -> Unit,
    onMarkContinueWatchingWatched: (ContinueWatchingItem) -> Unit = {},
    isCatalogItemWatched: (MetaPreview) -> Boolean = { false },
    onCatalogItemLongPress: (MetaPreview, String) -> Unit = { _, _ -> },
    onRequestTrailerPreview: (MetaPreview) -> Unit,
    onItemFocus: (MetaPreview) -> Unit = {},
    catalogSeeAllLabel: String? = null,
    onSaveFocusState: (Int, Int, String?, Map<String, String>, Map<String, Int>, Map<String, String>, Int, Int) -> Unit,
    onFocusedRowKeyChanged: (String?) -> Unit = {},
    scrollToTopTrigger: Int = 0,
    onRequestLazyCatalogLoad: (String) -> Unit = {}
) {
    val density = LocalDensity.current
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val animationsEnabled = NuvioTheme.animationsEnabled
    val themeStyle = rememberLeanbackThemeStyle(borderWidthDp = 2.0f)
    val loadingProfile = remember(context) { HomeImageLoadingProfile.forContext(context) }

    val classicCatalogPosterCardStyle = remember(posterCardStyle) {
        posterCardStyle.copy(
            width = posterCardStyle.width * CLASSIC_CATALOG_POSTER_SCALE,
            height = posterCardStyle.height * CLASSIC_CATALOG_POSTER_SCALE
        )
    }
    val classicSecondaryPosterCardStyle = remember(posterCardStyle) {
        posterCardStyle.copy(
            width = posterCardStyle.width * CLASSIC_SECONDARY_ROW_POSTER_SCALE,
            height = posterCardStyle.height * CLASSIC_SECONDARY_ROW_POSTER_SCALE
        )
    }
    val classicLandscapeCatalogWidth = classicCatalogPosterCardStyle.height
    val classicLandscapeCatalogHeight = classicLandscapeCatalogWidth / (16f / 9f)
    val globalLandscape = LocalLandscapePosterMode.current
    val classicContinueWatchingCardWidth = remember(
        classicCatalogPosterCardStyle,
        classicSecondaryPosterCardStyle,
        uiState.continueWatchingCardStyle,
        globalLandscape
    ) {
        when (uiState.continueWatchingCardStyle) {
            ContinueWatchingCardStyle.POSTER -> if (globalLandscape) classicLandscapeCatalogWidth else classicCatalogPosterCardStyle.width
            ContinueWatchingCardStyle.WIDE -> if (globalLandscape) classicLandscapeCatalogWidth else classicSecondaryPosterCardStyle.width * 2.5f
            ContinueWatchingCardStyle.CARD -> if (globalLandscape) classicLandscapeCatalogWidth else classicSecondaryPosterCardStyle.width * (16f / 9f)
        }
    }
    val classicContinueWatchingImageHeight = remember(
        classicCatalogPosterCardStyle,
        classicSecondaryPosterCardStyle,
        uiState.continueWatchingCardStyle,
        globalLandscape
    ) {
        when (uiState.continueWatchingCardStyle) {
            ContinueWatchingCardStyle.POSTER -> if (globalLandscape) classicLandscapeCatalogHeight else classicCatalogPosterCardStyle.height
            ContinueWatchingCardStyle.WIDE -> if (globalLandscape) classicLandscapeCatalogHeight else classicSecondaryPosterCardStyle.width * 2.5f * 0.4f
            ContinueWatchingCardStyle.CARD -> if (globalLandscape) classicLandscapeCatalogHeight else classicSecondaryPosterCardStyle.width
        }
    }

    val verticalScrollState = rememberHomeVerticalScrollState(
        initialFirstVisibleRowIndex = focusState.verticalScrollIndex,
        initialFirstVisibleRowOffsetPx = focusState.verticalScrollOffset
    )
    val isVerticalScrollingState = remember(verticalScrollState) {
        derivedStateOf { verticalScrollState.isScrollInProgress }
    }

    val currentFocusSnapshot = remember {
        FocusSnapshot(
            rowIndex = focusState.focusedRowIndex,
            itemIndex = focusState.focusedItemIndex,
            rowKey = focusState.focusedRowKey
        )
    }
    val rowFocusedItemIndex = remember {
        mutableMapOf<String, Int>().apply {
            putAll(focusState.catalogRowScrollStates)
        }
    }
    val activeRowKeyState = remember { mutableStateOf(focusState.focusedRowKey) }
    val contentHasFocus = remember { mutableStateOf(false) }
    val optionsItem = remember { mutableStateOf<ContinueWatchingItem?>(null) }

    val heroVisible = uiState.heroSectionEnabled && uiState.heroItems.isNotEmpty()
    val heroExpected = uiState.heroSectionEnabled
    val heroResolved = !heroExpected || heroVisible
    val shouldRequestInitialFocus = remember(focusState) {
        !focusState.hasSavedFocus &&
            focusState.verticalScrollIndex == 0 &&
            focusState.verticalScrollOffset == 0
    }
    var heroDeferTimedOut by remember { mutableStateOf(false) }
    LaunchedEffect(shouldRequestInitialFocus, heroExpected) {
        if (!shouldRequestInitialFocus || !heroExpected) return@LaunchedEffect
        delay(2000)
        heroDeferTimedOut = true
    }
    val deferContentFocus = shouldRequestInitialFocus && !heroResolved && !heroDeferTimedOut

    val visibleHomeRows = remember(uiState.homeRows, uiState.catalogRows) {
        if (uiState.homeRows.isNotEmpty()) {
            uiState.homeRows
        } else {
            uiState.catalogRows.filter { it.items.isNotEmpty() }.map { HomeRow.Catalog(it) }
        }
    }

    val isFastScrollingState = remember { mutableStateOf(false) }
    val isHorizontalHoldScrolling = remember { mutableStateOf(false) }
    val stableTrailerPreviewUrls = remember { mutableStateOf(trailerPreviewUrls) }.apply { value = trailerPreviewUrls }
    val stableTrailerPreviewAudioUrls = remember { mutableStateOf(trailerPreviewAudioUrls) }.apply { value = trailerPreviewAudioUrls }
    var focusedArtwork by remember { mutableStateOf<ClassicFocusArtwork?>(null) }
    val savedHeroIndex = rememberSaveable { mutableIntStateOf(0) }
    var activeHeroItem by remember(uiState.heroItems.firstOrNull()?.id) {
        mutableStateOf(uiState.heroItems.getOrNull(savedHeroIndex.intValue) ?: uiState.heroItems.firstOrNull())
    }
    val heroFocusRequester = remember { FocusRequester() }
    val contentFocusRequester = LocalContentFocusRequester.current
    val isSidebarExpanded = LocalSidebarExpanded.current
    val isSidebarExpandedState = rememberUpdatedState(isSidebarExpanded)
    val openSidebar = LocalOpenSidebar.current
    val latestOpenSidebar = rememberUpdatedState(openSidebar)
    val requestUpdateBannerFocus = LocalRequestUpdateBannerFocus.current
    val latestRequestUpdateBannerFocus = rememberUpdatedState(requestUpdateBannerFocus)
    val latestOnItemFocus by rememberUpdatedState(onItemFocus)
    val latestOnRequestTrailerPreview by rememberUpdatedState(onRequestTrailerPreview)
    val latestOnNavigateToDetail = rememberUpdatedState(onNavigateToDetail)
    val latestOnContinueWatchingClick = rememberUpdatedState(onContinueWatchingClick)
    val latestOnNavigateToCatalogSeeAll = rememberUpdatedState(onNavigateToCatalogSeeAll)
    val latestOnNavigateToFolderDetail = rememberUpdatedState(onNavigateToFolderDetail)
    val latestOnCatalogItemLongPress = rememberUpdatedState(onCatalogItemLongPress)
    val latestOnFocusedRowKeyChanged = rememberUpdatedState(onFocusedRowKeyChanged)
    val latestIsCatalogItemWatched = rememberUpdatedState(isCatalogItemWatched)

    var focusedCatalogItem by remember { mutableStateOf<MetaPreview?>(null) }
    var focusedExpandRowKey by remember { mutableStateOf<String?>(null) }
    var focusedExpandItemKey by remember { mutableStateOf<String?>(null) }
    var focusedExpandItemId by remember { mutableStateOf<String?>(null) }
    var expandInteractionNonce by remember { mutableIntStateOf(0) }
    val playTrailerInExpandedCard = uiState.focusedPosterBackdropExpandEnabled && uiState.focusedPosterBackdropTrailerEnabled
    val expandedTrailerHost = if (playTrailerInExpandedCard) rememberLeanbackExpandedTrailerHost() else null
    val expandedRowKeyState = remember { mutableStateOf<String?>(null) }
    val expandedItemKeyState = remember { mutableStateOf<String?>(null) }

    LaunchedEffect(uiState.focusedPosterBackdropTrailerEnabled) {
        if (!uiState.focusedPosterBackdropTrailerEnabled) return@LaunchedEffect
        snapshotFlow { focusedCatalogItem to isHorizontalHoldScrolling.value }.collectLatest { (item, holdingHorizontal) ->
            if (item == null || holdingHorizontal) return@collectLatest
            if (stableTrailerPreviewUrls.value.containsKey(item.id)) return@collectLatest
            delay(150)
            if (isHorizontalHoldScrolling.value || focusedCatalogItem?.id != item.id) return@collectLatest
            latestOnRequestTrailerPreview(item)
        }
    }

    LaunchedEffect(
        focusedExpandRowKey,
        focusedExpandItemKey,
        expandInteractionNonce,
        uiState.focusedPosterBackdropExpandEnabled,
        uiState.focusedPosterBackdropExpandDelaySeconds,
        verticalScrollState.isScrollInProgress,
        isHorizontalHoldScrolling.value,
        isSidebarExpanded
    ) {
        expandedRowKeyState.value = null
        expandedItemKeyState.value = null
        if (!uiState.focusedPosterBackdropExpandEnabled) return@LaunchedEffect
        if (isSidebarExpanded || verticalScrollState.isScrollInProgress || isHorizontalHoldScrolling.value) return@LaunchedEffect
        val rowKey = focusedExpandRowKey ?: return@LaunchedEffect
        val itemKey = focusedExpandItemKey ?: return@LaunchedEffect
        val delayMs = LeanbackCardExpandSpec.computeBackdropExpandDelayMs(
            uiState.focusedPosterBackdropExpandDelaySeconds,
            LeanbackCardExpandSpec.MIN_CLASSIC_EXPAND_DELAY_MS
        )
        delay(delayMs)
        if (!lifecycleOwner.lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED)) return@LaunchedEffect
        if (!isSidebarExpandedState.value &&
            !verticalScrollState.isScrollInProgress &&
            !isHorizontalHoldScrolling.value &&
            focusedExpandRowKey == rowKey &&
            focusedExpandItemKey == itemKey
        ) {
            expandedRowKeyState.value = rowKey
            expandedItemKeyState.value = itemKey
        }
    }

    val handleMetaFocus: (MetaPreview) -> Unit = remember(
        uiState.classicFocusGradientEnabled,
        uiState.focusedPosterBackdropExpandEnabled,
        uiState.focusedPosterBackdropTrailerEnabled,
        globalLandscape
    ) {
        { item ->
            if (uiState.classicFocusGradientEnabled) {
                focusedArtwork = item.toClassicFocusArtwork(
                    useBackdrop = uiState.focusedPosterBackdropExpandEnabled,
                    useLandscape = globalLandscape
                )
            }
            if (uiState.focusedPosterBackdropTrailerEnabled) {
                focusedCatalogItem = item
            }
            latestOnItemFocus(item)
        }
    }

    val handleHeroFocus: (MetaPreview) -> Unit = remember(uiState.classicFocusGradientEnabled) {
        { item ->
            currentFocusSnapshot.rowIndex = -2
            currentFocusSnapshot.itemIndex = 0
            currentFocusSnapshot.rowKey = CLASSIC_HERO_ROW_KEY
            activeRowKeyState.value = CLASSIC_HERO_ROW_KEY
            focusedExpandRowKey = null
            focusedExpandItemKey = null
            focusedExpandItemId = null
            if (uiState.classicFocusGradientEnabled) {
                focusedArtwork = null
            }
            latestOnItemFocus(item)
        }
    }

    LaunchedEffect(uiState.classicFocusGradientEnabled) {
        if (!uiState.classicFocusGradientEnabled) {
            focusedArtwork = null
        }
    }

    if (deferContentFocus) {
        if (!LocalStartupSplashEnabled.current) {
            Box(
                modifier = Modifier.fillMaxSize(),
                contentAlignment = Alignment.Center
            ) {
                LoadingIndicator()
            }
        }
        return
    }

    val verticalPrefetchImageLoader = context.imageLoader
    val prefetchedClassicVerticalKeys = remember { LinkedHashSet<String>(PREFETCH_DEDUP_MAX_SIZE) }
    val imageViewport = remember {
        HomeStartCalm.begin()
        HomePosterViewport()
    }

    val classicCatalogPortraitWidthPx = with(density) { classicCatalogPosterCardStyle.width.roundToPx() }.coerceAtLeast(1)
    val classicCatalogPortraitHeightPx = with(density) { classicCatalogPosterCardStyle.height.roundToPx() }.coerceAtLeast(1)
    val classicCatalogLandscapeWidthPx = with(density) { 260.dp.roundToPx() }.coerceAtLeast(1)
    val classicCatalogLandscapeHeightPx = with(density) { 146.dp.roundToPx() }.coerceAtLeast(1)
    val classicSecondaryWidthPx = with(density) { classicSecondaryPosterCardStyle.width.roundToPx() }.coerceAtLeast(1)
    val classicSecondaryHeightPx = with(density) { classicSecondaryPosterCardStyle.height.roundToPx() }.coerceAtLeast(1)
    val classicCwWidthPx = with(density) { classicContinueWatchingCardWidth.roundToPx() }.coerceAtLeast(1)
    val classicCwHeightPx = with(density) { classicContinueWatchingImageHeight.roundToPx() }.coerceAtLeast(1)
    val cornerRadiusPx = with(density) { posterCardStyle.cornerRadius.toPx() }
    val startPaddingPx = with(density) { NuvioTheme.spacing.xxxl.roundToPx() }
    val headerBottomPaddingPx = with(density) { NuvioTheme.spacing.md.roundToPx() }
    val itemSpacingPx = with(density) { NuvioTheme.spacing.lg.roundToPx() }
    val rowSpacingPx = with(density) { NuvioTheme.spacing.xxl.roundToPx() }
    val topPaddingPx = if (heroVisible) 0 else with(density) { NuvioTheme.spacing.xl.roundToPx() }
    val bottomPaddingPx = with(density) { NuvioTheme.spacing.xl.roundToPx() }
    val alignmentOffsetPx = with(density) { CLASSIC_ROW_HEADER_FOCUS_INSET.roundToPx() }
    val verticalCardPaddingPx = with(density) { 10.dp.roundToPx() }
    val labelHeightPx = with(density) { (36f * density.fontScale.coerceIn(1f, 1.4f)).dp.roundToPx() }

    val cwSectionTitle = stringResource(R.string.continue_watching)
    val upcomingSectionTitle = stringResource(R.string.upcoming_section_title)
    val defaultSeeAllLabel = catalogSeeAllLabel ?: stringResource(R.string.action_see_all)

    val resolvedCwItems = remember(
        uiState.continueWatchingItems,
        uiState.catalogRows,
        uiState.customPosterUrlPattern,
        uiState.customPosterEnabledScreens
    ) {
        uiState.continueWatchingItems.withHomeLandscapePosters(
            catalogRows = uiState.catalogRows,
            customPosterPattern = uiState.customPosterUrlPattern,
            enabledScreens = uiState.customPosterEnabledScreens
        )
    }
    val resolvedUpcomingItems = remember(
        uiState.upcomingItems,
        uiState.catalogRows,
        uiState.customPosterUrlPattern,
        uiState.customPosterEnabledScreens
    ) {
        uiState.upcomingItems.withHomeLandscapePosters(
            catalogRows = uiState.catalogRows,
            customPosterPattern = uiState.customPosterUrlPattern,
            enabledScreens = uiState.customPosterEnabledScreens
        )
    }

    // Track watched mask during composition so catalog rows update badges automatically.
    val watchedHash = remember(visibleHomeRows, isCatalogItemWatched) {
        var h = 1
        for (i in visibleHomeRows.indices) {
            val row = visibleHomeRows[i]
            if (row is HomeRow.Catalog) {
                for (item in row.row.items) {
                    h = 31 * h + if (isCatalogItemWatched(item)) 1231 else 1237
                }
            }
        }
        h
    }

    val classicRows = remember(
        heroVisible,
        uiState.heroItems,
        uiState.continueWatchingEnabled,
        resolvedCwItems,
        resolvedUpcomingItems,
        visibleHomeRows,
        globalLandscape,
        uiState.posterLabelsEnabled,
        uiState.homeImdbRatingsVisibility.showRatings,
        uiState.catalogAddonNameEnabled,
        uiState.catalogTypeSuffixEnabled,
        uiState.focusedPosterBackdropExpandEnabled,
        uiState.continueWatchingCardStyle,
        uiState.alwaysShowLandscapeClearlogo,
        watchedHash,
        classicCatalogPortraitWidthPx,
        classicCatalogPortraitHeightPx,
        classicCatalogLandscapeWidthPx,
        classicCatalogLandscapeHeightPx,
        classicSecondaryWidthPx,
        classicSecondaryHeightPx,
        classicCwWidthPx,
        classicCwHeightPx,
        cornerRadiusPx
    ) {
        val result = ArrayList<ClassicHomeListRow>(visibleHomeRows.size + 3)
        if (heroVisible) {
            result.add(ClassicHomeListRow.HeroRow(items = uiState.heroItems))
        }
        if (uiState.continueWatchingEnabled && resolvedCwItems.isNotEmpty()) {
            result.add(
                ClassicHomeListRow.NativeCardsRow(
                    rowKey = CLASSIC_CONTINUE_WATCHING_ROW_KEY,
                    kind = ClassicRowKind.CONTINUE_WATCHING,
                    homeRowIndex = -1,
                    title = cwSectionTitle,
                    items = mapContinueWatchingToLeanbackCards(
                        items = resolvedCwItems,
                        cardStyle = uiState.continueWatchingCardStyle,
                        globalLandscape = globalLandscape,
                        alwaysShowLandscapeClearlogo = uiState.alwaysShowLandscapeClearlogo,
                        context = context
                    ),
                    cardWidthPx = classicCwWidthPx,
                    cardHeightPx = classicCwHeightPx,
                    cornerRadiusPx = cornerRadiusPx,
                    showLabels = uiState.posterLabelsEnabled,
                    expandEnabled = false
                )
            )
        }
        if (uiState.continueWatchingEnabled && resolvedUpcomingItems.isNotEmpty()) {
            result.add(
                ClassicHomeListRow.NativeCardsRow(
                    rowKey = CLASSIC_UPCOMING_ROW_KEY,
                    kind = ClassicRowKind.UPCOMING,
                    homeRowIndex = -1,
                    title = upcomingSectionTitle,
                    items = mapContinueWatchingToLeanbackCards(
                        items = resolvedUpcomingItems,
                        cardStyle = uiState.continueWatchingCardStyle,
                        globalLandscape = globalLandscape,
                        alwaysShowLandscapeClearlogo = uiState.alwaysShowLandscapeClearlogo,
                        context = context
                    ),
                    cardWidthPx = classicCwWidthPx,
                    cardHeightPx = classicCwHeightPx,
                    cornerRadiusPx = cornerRadiusPx,
                    showLabels = uiState.posterLabelsEnabled,
                    expandEnabled = false
                )
            )
        }
        visibleHomeRows.forEachIndexed { index, homeRow ->
            when (homeRow) {
                is HomeRow.Catalog -> {
                    val catalogRow = homeRow.row
                    if (catalogRow.items.isNotEmpty()) {
                        val isLandscape = globalLandscape ||
                            catalogRow.items.firstOrNull()?.posterShape == PosterShape.LANDSCAPE
                        val showSeeAll = catalogRow.hasMore || catalogRow.items.size >= 15
                        val (title, subtitle) = formatClassicCatalogHeader(
                            catalogRow = catalogRow,
                            showAddonName = uiState.catalogAddonNameEnabled,
                            showCatalogTypeSuffix = uiState.catalogTypeSuffixEnabled,
                            context = context
                        )
                        result.add(
                            ClassicHomeListRow.NativeCardsRow(
                                rowKey = catalogRow.stableKey(),
                                kind = ClassicRowKind.CATALOG,
                                homeRowIndex = index,
                                title = title,
                                subtitle = subtitle,
                                items = mapCatalogRowToLeanbackCards(
                                    catalogRow = catalogRow,
                                    isLandscape = isLandscape,
                                    showSeeAll = showSeeAll,
                                    seeAllLabel = defaultSeeAllLabel,
                                    showImdbRatings = uiState.homeImdbRatingsVisibility.showRatings,
                                    isItemWatched = { latestIsCatalogItemWatched.value(it) },
                                    expandEnabled = uiState.focusedPosterBackdropExpandEnabled,
                                    context = context
                                ),
                                cardWidthPx = if (isLandscape) classicCatalogLandscapeWidthPx else classicCatalogPortraitWidthPx,
                                cardHeightPx = if (isLandscape) classicCatalogLandscapeHeightPx else classicCatalogPortraitHeightPx,
                                cornerRadiusPx = cornerRadiusPx,
                                showLabels = uiState.posterLabelsEnabled,
                                expandEnabled = uiState.focusedPosterBackdropExpandEnabled,
                                catalogRow = catalogRow
                            )
                        )
                    }
                }
                is HomeRow.CollectionRow -> {
                    val collection = homeRow.collection
                    if (collection.folders.isNotEmpty()) {
                        val firstLandscape = collection.folders.firstOrNull()?.tileShape == PosterShape.LANDSCAPE
                        result.add(
                            ClassicHomeListRow.NativeCardsRow(
                                rowKey = "collection_${collection.id}",
                                kind = ClassicRowKind.COLLECTION,
                                homeRowIndex = index,
                                title = collection.title,
                                items = mapCollectionRowToLeanbackCards(collection),
                                cardWidthPx = if (firstLandscape) classicCatalogLandscapeWidthPx else classicSecondaryWidthPx,
                                cardHeightPx = if (firstLandscape) classicCatalogLandscapeHeightPx else classicSecondaryHeightPx,
                                cornerRadiusPx = cornerRadiusPx,
                                showLabels = uiState.posterLabelsEnabled,
                                expandEnabled = false,
                                collection = collection
                            )
                        )
                    }
                }
                is HomeRow.PlaceholderCatalog -> Unit
            }
        }
        result
    }

    val latestUiState = rememberUpdatedState(uiState)
    val latestVisibleHomeRows = rememberUpdatedState(visibleHomeRows)
    val latestOnRequestLazyCatalogLoad = rememberUpdatedState(onRequestLazyCatalogLoad)
    val heroOffset = if (heroVisible) 1 else 0
    val cwOffset = if (uiState.continueWatchingEnabled && resolvedCwItems.isNotEmpty()) 1 else 0
    val upcomingOffset = if (uiState.continueWatchingEnabled && resolvedUpcomingItems.isNotEmpty()) 1 else 0
    val latestRowsOffset = rememberUpdatedState(heroOffset + cwOffset + upcomingOffset)

    val rowPool = remember { LeanbackPoolManager.createHomeRowPool(maxClassicRows = 6, maxClassicHero = 1) }
    val sharedCardPool = remember { LeanbackPoolManager.createSharedPool() }
    val verticalGridRef = remember { AtomicReference<ClassicHomeVerticalGridView?>(null) }

    val visualConfig = ClassicRowVisualConfig(
        themeStyle = themeStyle,
        titleColor = NuvioTheme.colors.TextPrimary.toArgb(),
        subtitleColor = NuvioTheme.colors.TextTertiary.toArgb(),
        titleTextSizeSp = MaterialTheme.typography.headlineMedium.fontSize.value.takeIf { it > 0f } ?: 22f,
        subtitleTextSizeSp = MaterialTheme.typography.labelMedium.fontSize.value.takeIf { it > 0f } ?: 12f,
        startPaddingPx = startPaddingPx,
        headerBottomPaddingPx = headerBottomPaddingPx,
        spacingPx = itemSpacingPx,
        verticalPaddingPx = verticalCardPaddingPx,
        labelHeightPx = labelHeightPx,
        animationsEnabled = animationsEnabled,
        alwaysShowLandscapeClearlogo = uiState.alwaysShowLandscapeClearlogo,
        playTrailerInExpandedCard = playTrailerInExpandedCard,
        trailerMuted = uiState.focusedPosterBackdropTrailerMuted
    )

    val rowsAdapter = remember(sharedCardPool, imageViewport) {
        ClassicHomeRowsAdapter(
            sharedCardPool = sharedCardPool,
            focusedItemByRow = rowFocusedItemIndex,
            imageViewport = imageViewport,
            visualConfig = visualConfig,
            heroContent = {
                val liveUi = latestUiState.value
                HeroCarousel(
                    items = liveUi.heroItems.asStable(),
                    focusRequester = heroFocusRequester,
                    showImdbRatings = liveUi.homeImdbRatingsVisibility.showRatings,
                    mdbListShowOnHero = liveUi.mdbListShowOnHero,
                    mdbListRatingOrder = liveUi.mdbListRatingOrder,
                    descriptionAutoScrollEnabled = liveUi.heroDescriptionAutoScrollEnabled,
                    onActiveItemChanged = { item ->
                        activeHeroItem = item
                        val idx = liveUi.heroItems.indexOfFirst { it.id == item.id }
                        if (idx >= 0) savedHeroIndex.intValue = idx
                    },
                    showBackdrop = false,
                    onItemFocus = handleHeroFocus,
                    initialActiveIndex = savedHeroIndex.intValue,
                    onItemClick = { item ->
                        latestOnNavigateToDetail.value(item.id, item.apiType, "")
                    }
                )
            }
        )
    }

    rowsAdapter.isSidebarExpandedProvider = { isSidebarExpandedState.value }
    rowsAdapter.expandedTrailerHost = expandedTrailerHost
    rowsAdapter.onNavigateDown = { verticalGridRef.get()?.stepRow(1) == true }
    rowsAdapter.onNavigateUp = { verticalGridRef.get()?.stepRow(-1) == true }
    rowsAdapter.onVerticalHoldScroll = { sign -> verticalGridRef.get()?.onVerticalHoldRepeat(sign) == true }
    rowsAdapter.onVerticalHoldRelease = { verticalGridRef.get()?.endVerticalHoldScroll() }
    rowsAdapter.onNavigateLeftOnFirstItem = {
        latestOpenSidebar.value?.let { open ->
            open()
            true
        } ?: false
    }
    rowsAdapter.onNavigateBackToFirst = { rowKey, grid ->
        val pos = grid.selectedPosition
        if (pos > 0) {
            rowFocusedItemIndex[rowKey] = 0
            currentFocusSnapshot.itemIndex = 0
            grid.setSelectedPosition(0)
            grid.findViewHolderForAdapterPosition(0)?.itemView?.requestFocus()
            true
        } else {
            false
        }
    }
    rowsAdapter.onBackdropInteraction = { expandInteractionNonce++ }
    rowsAdapter.onHorizontalHoldChanged = { holding ->
        if (isHorizontalHoldScrolling.value != holding) {
            isHorizontalHoldScrolling.value = holding
        }
    }
    rowsAdapter.onExpandedTrailerEnded = {
        expandedRowKeyState.value = null
        expandedItemKeyState.value = null
    }
    rowsAdapter.onItemFocused = { row, itemIndex, cardItem ->
        currentFocusSnapshot.rowIndex = row.homeRowIndex
        currentFocusSnapshot.itemIndex = itemIndex
        currentFocusSnapshot.rowKey = row.key
        activeRowKeyState.value = row.key
        rowFocusedItemIndex[row.key] = itemIndex
        when (row.kind) {
            ClassicRowKind.CONTINUE_WATCHING, ClassicRowKind.UPCOMING -> {
                latestOnFocusedRowKeyChanged.value(null)
                focusedExpandRowKey = null
                focusedExpandItemKey = null
                focusedExpandItemId = null
                val cwItem = cardItem.payload as? ContinueWatchingItem
                if (uiState.classicFocusGradientEnabled && cwItem != null) {
                    focusedArtwork = cwItem.toClassicFocusArtwork(
                        cardStyle = uiState.continueWatchingCardStyle,
                        useEpisodeThumbnails = uiState.useEpisodeThumbnailsInCw
                    )
                }
            }
            ClassicRowKind.CATALOG -> {
                latestOnFocusedRowKeyChanged.value(row.key)
                val meta = cardItem.payload as? MetaPreview
                if (meta != null && !meta.id.startsWith("__placeholder_")) {
                    handleMetaFocus(meta)
                    if (row.expandEnabled) {
                        focusedExpandRowKey = row.key
                        focusedExpandItemKey = cardItem.key
                        focusedExpandItemId = meta.id
                    } else {
                        focusedExpandRowKey = null
                        focusedExpandItemKey = null
                        focusedExpandItemId = null
                    }
                } else {
                    focusedExpandRowKey = null
                    focusedExpandItemKey = null
                    focusedExpandItemId = null
                }
            }
            ClassicRowKind.COLLECTION -> {
                latestOnFocusedRowKeyChanged.value(null)
                focusedExpandRowKey = null
                focusedExpandItemKey = null
                focusedExpandItemId = null
                val folder = cardItem.payload as? CollectionFolder
                if (uiState.classicFocusGradientEnabled && folder != null) {
                    focusedArtwork = folder.toClassicFocusArtwork(uiState.focusedPosterBackdropExpandEnabled)
                }
            }
        }
    }
    rowsAdapter.onItemClick = { row, cardItem ->
        when (row.kind) {
            ClassicRowKind.CONTINUE_WATCHING, ClassicRowKind.UPCOMING -> {
                (cardItem.payload as? ContinueWatchingItem)?.let { latestOnContinueWatchingClick.value(it) }
            }
            ClassicRowKind.CATALOG -> {
                if (cardItem.payload == "SEE_ALL") {
                    row.catalogRow?.let { cr ->
                        latestOnNavigateToCatalogSeeAll.value(cr.catalogId, cr.addonId, cr.apiType)
                    }
                } else {
                    val meta = cardItem.payload as? MetaPreview
                    val addonBaseUrl = row.catalogRow?.addonBaseUrl.orEmpty()
                    if (meta != null && !meta.id.startsWith("__placeholder_")) {
                        latestOnNavigateToDetail.value(meta.id, meta.apiType, addonBaseUrl)
                    }
                }
            }
            ClassicRowKind.COLLECTION -> {
                val folder = cardItem.payload as? CollectionFolder
                val collectionId = row.collection?.id
                if (folder != null && collectionId != null) {
                    latestOnNavigateToFolderDetail.value(collectionId, folder.id)
                }
            }
        }
    }
    rowsAdapter.onItemLongClick = { row, cardItem ->
        when (row.kind) {
            ClassicRowKind.CONTINUE_WATCHING, ClassicRowKind.UPCOMING -> {
                (cardItem.payload as? ContinueWatchingItem)?.let { optionsItem.value = it }
            }
            ClassicRowKind.CATALOG -> {
                val meta = cardItem.payload as? MetaPreview
                val addonBaseUrl = row.catalogRow?.addonBaseUrl.orEmpty()
                if (meta != null && !meta.id.startsWith("__placeholder_")) {
                    latestOnCatalogItemLongPress.value(meta, addonBaseUrl)
                }
            }
            ClassicRowKind.COLLECTION -> Unit
        }
    }

    // Observe expanded card + trailer state for Classic catalog rows.
    LaunchedEffect(rowsAdapter, playTrailerInExpandedCard) {
        snapshotFlow {
            val rk = expandedRowKeyState.value
            val ik = expandedItemKeyState.value
            val itemId = focusedExpandItemId
            val tUrl = if (rk != null && ik != null && playTrailerInExpandedCard && itemId != null) {
                stableTrailerPreviewUrls.value[itemId]
            } else null
            val tAudio = if (rk != null && ik != null && playTrailerInExpandedCard && itemId != null) {
                stableTrailerPreviewAudioUrls.value[itemId]
            } else null
            arrayOf(rk, ik, tUrl, tAudio)
        }.collect { tuple ->
            rowsAdapter.updateExpandedState(
                rowKey = tuple[0],
                itemKey = tuple[1],
                trailerUrl = tuple[2],
                trailerAudioUrl = tuple[3]
            )
        }
    }

    // Scroll to top when triggered from sidebar Home button.
    LaunchedEffect(scrollToTopTrigger) {
        if (scrollToTopTrigger > 0) {
            verticalScrollState.scrollToRow(0, 0, smooth = false)
            if (heroVisible) {
                verticalGridRef.get()?.focusRowByKey(CLASSIC_HERO_ROW_KEY, -1, smoothScroll = false)
            }
        }
    }

    // Initial / restored focus placement.
    var initialFocusHandled by remember { mutableStateOf(false) }
    LaunchedEffect(classicRows.isNotEmpty(), focusState.hasSavedFocus, heroVisible) {
        if (initialFocusHandled || classicRows.isEmpty()) return@LaunchedEffect
        val targetRowKey = when {
            focusState.hasSavedFocus && !focusState.focusedRowKey.isNullOrBlank() -> focusState.focusedRowKey
            heroVisible -> CLASSIC_HERO_ROW_KEY
            else -> classicRows.firstOrNull()?.key
        } ?: return@LaunchedEffect
        val targetCardIdx = if (focusState.hasSavedFocus) focusState.focusedItemIndex else 0
        repeat(4) { withFrameNanos { } }
        val focused = verticalGridRef.get()?.focusRowByKey(
            rowKey = targetRowKey,
            cardIndex = if (targetRowKey == CLASSIC_HERO_ROW_KEY) -1 else targetCardIdx,
            smoothScroll = false
        ) == true
        if (focused) {
            activeRowKeyState.value = targetRowKey
            initialFocusHandled = true
        }
    }

    // Restore focus cleanly when Sidebar closes.
    val wasSidebarExpanded = remember { AtomicBoolean(false) }
    LaunchedEffect(isSidebarExpanded) {
        if (wasSidebarExpanded.getAndSet(isSidebarExpanded) && !isSidebarExpanded) {
            verticalGridRef.get()?.restoreFocusToActiveRow()
        }
    }

    // Sync HomePosterViewport with native vertical scroll state.
    LaunchedEffect(verticalScrollState, imageViewport) {
        snapshotFlow {
            Triple(
                verticalScrollState.firstVisibleRowIndex,
                verticalScrollState.lastVisibleRowIndex,
                verticalScrollState.isScrollInProgress
            )
        }.collect { (firstIdx, lastIdx, scrolling) ->
            imageViewport.firstRow = firstIdx
            imageViewport.lastRow = lastIdx
            imageViewport.scrolling = scrolling
        }
    }

    // Lazy catalog loading when rows approach viewport.
    LaunchedEffect(verticalScrollState, loadingProfile) {
        snapshotFlow {
            ClassicVisibilityWindow(
                firstVisible = verticalScrollState.firstVisibleRowIndex,
                lastVisible = verticalScrollState.lastVisibleRowIndex,
                rowsOffset = latestRowsOffset.value,
                rowCount = latestVisibleHomeRows.value.size
            )
        }
            .distinctUntilChanged()
            .filter { it.lastVisible >= 0 }
            .collectThrottledLeadingTrailing(
                leadingIntervalMs = 80L,
                trailingDelayMs = 100L
            ) { (firstVisible, lastVisible, _, _) ->
                val rows = latestVisibleHomeRows.value
                val rowsOffset = latestRowsOffset.value
                val window = computeLazyCatalogPrefetchWindow(
                    firstVisible = firstVisible,
                    lastVisible = lastVisible,
                    aheadCount = loadingProfile.lazyPrefetchAheadClassic,
                    totalCount = rowsOffset + rows.size
                )
                for (idx in window) {
                    val rowIdx = idx - rowsOffset
                    val row = rows.getOrNull(rowIdx) ?: continue
                    when (row) {
                        is HomeRow.Catalog -> {
                            val firstItem = row.row.items.firstOrNull()
                            val isPlaceholderRow = firstItem?.id?.startsWith("__placeholder_") == true ||
                                firstItem?.poster.isPlaceholder()
                            if (row.row.isLoading && isPlaceholderRow) {
                                latestOnRequestLazyCatalogLoad.value(row.row.legacyKey())
                            }
                        }
                        is HomeRow.PlaceholderCatalog -> {
                            latestOnRequestLazyCatalogLoad.value(row.catalogKey)
                        }
                        is HomeRow.CollectionRow -> Unit
                    }
                }
            }
    }

    val isConstrainedDevice = remember { com.nuvio.tv.core.device.DeviceMemoryTier.isConstrained }

    // Staggered card-only pool pre-warm (max 1 card/frame after HomeStartCalm) so the first
    // horizontal hold on Classic Home hits warm ViewHolders with zero inflation stutter.
    LaunchedEffect(rowsAdapter, sharedCardPool, imageViewport, isConstrainedDevice, globalLandscape) {
        HomeStartCalm.awaitEnd { imageViewport.visibleRequests.get() > 0 }
        delay(250L)
        val targetCards = if (isConstrainedDevice) 6 else 10
        var attempts = 0
        val maxAttempts = targetCards * 4
        while (attempts < maxAttempts) {
            attempts++
            withFrameNanos { }
            val grid = verticalGridRef.get()
            if (grid == null || !grid.isAttachedToWindow) {
                delay(120L)
                continue
            }
            if (verticalScrollState.isScrollInProgress ||
                verticalScrollState.isHoldScrolling ||
                grid.isHoldingVerticalKey ||
                isHorizontalHoldScrolling.value ||
                imageViewport.horizontalScrolling
            ) {
                delay(160L)
                continue
            }
            if (!rowsAdapter.prewarmNextCardHolder(targetCards = targetCards, useLandscape = globalLandscape)) break
        }
    }

    // Vertical image prefetch (gated by HomeStartCalm and hold scrolling).
    LaunchedEffect(
        verticalPrefetchImageLoader,
        verticalScrollState,
        loadingProfile,
        globalLandscape,
        classicCatalogPortraitWidthPx,
        classicCatalogPortraitHeightPx,
        classicCatalogLandscapeWidthPx,
        classicCatalogLandscapeHeightPx,
        classicSecondaryWidthPx,
        classicSecondaryHeightPx
    ) {
        fun computeClassicVerticalWindow(
            lastVisible: Int,
            rowsOffset: Int,
            totalRows: Int
        ): IntRange {
            val aheadRows = loadingProfile.verticalPrefetchRows
            if (lastVisible < 0 || totalRows <= 0 || aheadRows <= 0) return IntRange.EMPTY
            val lastVisibleRowIndex = lastVisible - rowsOffset
            return if (lastVisibleRowIndex < 0) {
                0..minOf(aheadRows - 1, totalRows - 1)
            } else {
                computeVerticalImagePrefetchWindow(
                    lastVisibleRowIndex = lastVisibleRowIndex,
                    aheadRows = aheadRows,
                    totalRows = totalRows
                )
            }
        }

        snapshotFlow {
            val lastVisible = verticalScrollState.lastVisibleRowIndex
            val rows = latestVisibleHomeRows.value
            val rowsOffset = latestRowsOffset.value
            val lastVisibleRowIndex = lastVisible - rowsOffset
            val window = computeClassicVerticalWindow(lastVisible, rowsOffset, rows.size)
            val signature = encodeVerticalPrefetchWindowSignature(
                anchorRowIndex = lastVisibleRowIndex,
                window = window,
                rowKey = { idx ->
                    when (val row = rows[idx]) {
                        is HomeRow.Catalog -> row.row.stableKey()
                        is HomeRow.CollectionRow -> "collection_${row.collection.id}"
                        is HomeRow.PlaceholderCatalog -> row.stableCatalogKey
                    }
                },
                isLoading = { idx ->
                    when (val row = rows[idx]) {
                        is HomeRow.Catalog -> row.row.isLoading
                        is HomeRow.CollectionRow -> false
                        is HomeRow.PlaceholderCatalog -> true
                    }
                },
                firstRealUrl = { idx ->
                    when (val row = rows[idx]) {
                        is HomeRow.Catalog -> {
                            val isLandscape = globalLandscape ||
                                row.row.items.firstOrNull()?.posterShape == PosterShape.LANDSCAPE
                            row.row.items.firstNotNullOfOrNull { item ->
                                if (item.id.startsWith("__placeholder_")) null
                                else item.classicRowImageUrl(isLandscape)?.takeIf { !it.isBlank() && !it.isPlaceholder() }
                            }
                        }
                        is HomeRow.CollectionRow -> {
                            row.collection.folders.firstNotNullOfOrNull { folder ->
                                folder.coverImageUrl?.takeIf { !it.isBlank() && !it.isPlaceholder() }
                            }
                        }
                        is HomeRow.PlaceholderCatalog -> null
                    }
                },
                itemCount = { idx ->
                    when (val row = rows[idx]) {
                        is HomeRow.Catalog -> row.row.items.size
                        is HomeRow.CollectionRow -> row.collection.folders.size
                        is HomeRow.PlaceholderCatalog -> 0
                    }
                },
                focusedIndex = { key -> rowFocusedItemIndex[key] ?: 0 }
            )
            ClassicVerticalPrefetchSnapshot(
                lastVisible = lastVisible,
                signature = signature,
                isScrolling = verticalScrollState.isScrollInProgress
            )
        }
            .distinctUntilChanged { old, new -> old.signature == new.signature }
            .filter { it.lastVisible >= 0 }
            .collectThrottledLeadingTrailing(
                leadingIntervalMs = 60L,
                trailingDelayMs = 60L,
                shouldBypassThrottle = { !it.isScrolling }
            ) { snapshot ->
                HomeStartCalm.awaitEnd { imageViewport.visibleRequests.get() > 0 }
                if (verticalGridRef.get()?.isHoldingVerticalKey == true ||
                    LeanbackArtworkLoader.isHoldScrolling ||
                    isHorizontalHoldScrolling.value ||
                    imageViewport.horizontalScrolling
                ) {
                    return@collectThrottledLeadingTrailing
                }
                val rows = latestVisibleHomeRows.value
                val rowsOffset = latestRowsOffset.value
                val window = computeClassicVerticalWindow(snapshot.lastVisible, rowsOffset, rows.size)
                for (rowIdx in window) {
                    when (val homeRow = rows[rowIdx]) {
                        is HomeRow.Catalog -> {
                            val catalogRow = homeRow.row
                            val items = catalogRow.items
                            if (items.isEmpty()) continue
                            val isLandscape = globalLandscape ||
                                items.firstOrNull()?.posterShape == PosterShape.LANDSCAPE
                            val firstItem = items.firstOrNull()
                            val firstUrl = firstItem?.classicRowImageUrl(isLandscape)
                            if (firstItem?.id?.startsWith("__placeholder_") == true || firstUrl.isPlaceholder()) continue
                            val wPx = if (isLandscape) classicCatalogLandscapeWidthPx else classicCatalogPortraitWidthPx
                            val hPx = if (isLandscape) classicCatalogLandscapeHeightPx else classicCatalogPortraitHeightPx
                            val rowKey = catalogRow.stableKey()
                            val cardIndices = computeRowCardPrefetchIndices(
                                focusedIndex = rowFocusedItemIndex[rowKey] ?: 0,
                                itemCount = items.size,
                                prefetchCount = loadingProfile.verticalPrefetchItems
                            )
                            for (itemIdx in cardIndices) {
                                val item = items[itemIdx]
                                if (item.id.startsWith("__placeholder_")) continue
                                val imageUrl = item.classicRowImageUrl(isLandscape)?.trim()
                                if (imageUrl.isNullOrEmpty() || imageUrl.isPlaceholder()) continue
                                LeanbackArtworkLoader.prefetch(
                                    context = context,
                                    imageLoader = verticalPrefetchImageLoader,
                                    imageUrl = imageUrl,
                                    fallbackUrl = item.rawPosterUrl,
                                    widthPx = wPx,
                                    heightPx = hPx,
                                    prefetchedKeysTracker = prefetchedClassicVerticalKeys,
                                    priority = HomePosterPriority(viewport = imageViewport, row = rowIdx + rowsOffset, prefetch = true)
                                )
                            }
                        }
                        is HomeRow.CollectionRow -> {
                            val collection = homeRow.collection
                            val folders = collection.folders
                            if (folders.isEmpty()) continue
                            val collectionKey = "collection_${collection.id}"
                            val cardIndices = computeRowCardPrefetchIndices(
                                focusedIndex = rowFocusedItemIndex[collectionKey] ?: 0,
                                itemCount = folders.size,
                                prefetchCount = loadingProfile.verticalPrefetchItems
                            )
                            for (itemIdx in cardIndices) {
                                val folder = folders[itemIdx]
                                val imageUrl = folder.coverImageUrl?.trim()
                                if (imageUrl.isNullOrEmpty() || imageUrl.isPlaceholder()) continue
                                LeanbackArtworkLoader.prefetch(
                                    context = context,
                                    imageLoader = verticalPrefetchImageLoader,
                                    imageUrl = imageUrl,
                                    widthPx = classicSecondaryWidthPx,
                                    heightPx = classicSecondaryHeightPx,
                                    isCollectionCover = true,
                                    prefetchedKeysTracker = prefetchedClassicVerticalKeys,
                                    priority = HomePosterPriority(viewport = imageViewport, row = rowIdx + rowsOffset, prefetch = true)
                                )
                            }
                        }
                        is HomeRow.PlaceholderCatalog -> Unit
                    }
                }
            }
    }

    val latestVerticalScrollState by rememberUpdatedState(verticalScrollState)
    DisposableEffect(Unit) {
        onDispose {
            verticalScrollState.detachHandlers()
            LeanbackArtworkLoader.isHoldScrolling = false
            HomePosterScroll.reportStopped()
            onSaveFocusState(
                latestVerticalScrollState.firstVisibleRowIndex,
                latestVerticalScrollState.firstVisibleRowOffsetPx,
                currentFocusSnapshot.rowKey,
                emptyMap(),
                focusState.catalogRowScrollStates + rowFocusedItemIndex.toMap(),
                focusState.catalogRowScrollAnchors,
                currentFocusSnapshot.rowIndex,
                currentFocusSnapshot.itemIndex
            )
        }
    }

    val immersiveFadeDistancePx = remember(density) {
        with(density) { CLASSIC_IMMERSIVE_FADE_DISTANCE.toPx() }
    }
    val immersiveBackdropAlpha = remember(verticalScrollState, immersiveFadeDistancePx) {
        derivedStateOf {
            computeClassicImmersiveBackdropAlpha(
                firstVisibleRowIndex = verticalScrollState.firstVisibleRowIndex,
                firstVisibleRowOffsetPx = verticalScrollState.firstVisibleRowOffsetPx,
                fadeDistancePx = immersiveFadeDistancePx
            )
        }
    }
    val immersiveBackdropVisible = remember(immersiveBackdropAlpha) {
        derivedStateOf { immersiveBackdropAlpha.value > 0f }
    }
    val catalogFocusBackdropVisible = remember(heroVisible, immersiveBackdropAlpha) {
        derivedStateOf { !heroVisible || immersiveBackdropAlpha.value < 0.99f }
    }
    val backgroundColor = NuvioTheme.colors.Background

    CompositionLocalProvider(
        LocalFastScrollActive provides isFastScrollingState,
        LocalVerticalRowsScrolling provides isVerticalScrollingState
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(backgroundColor)
        ) {
            if (heroVisible) {
                ClassicImmersiveHeroBackdrop(
                    activeHeroItemProvider = { activeHeroItem },
                    immersiveBackdropVisible = immersiveBackdropVisible
                )
            }
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .drawBehind {
                        val coverAlpha = 1f - immersiveBackdropAlpha.value
                        if (coverAlpha > 0f && coverAlpha < 1f) {
                            drawRect(color = backgroundColor, alpha = coverAlpha)
                        }
                    }
            )
            ClassicFocusGradientBackdrop(
                artworkProvider = { focusedArtwork },
                enabled = uiState.classicFocusGradientEnabled,
                visibleProvider = { catalogFocusBackdropVisible.value },
                updatesPausedProvider = { isFastScrollingState.value || isHorizontalHoldScrolling.value },
                debounceMs = 1_000L,
                modifier = Modifier.fillMaxSize()
            )

            AndroidView(
                modifier = Modifier
                    .fillMaxSize()
                    .onFocusChanged { contentHasFocus.value = it.hasFocus }
                    .focusRequester(contentFocusRequester)
                    .graphicsLayer { clip = false },
                factory = { ctx ->
                    ClassicHomeVerticalGridView(ctx).apply {
                        layoutParams = ViewGroup.LayoutParams(
                            ViewGroup.LayoutParams.MATCH_PARENT,
                            ViewGroup.LayoutParams.MATCH_PARENT
                        )
                        setRecycledViewPool(rowPool)
                        setVerticalSpacing(rowSpacingPx)
                        configuredRowSpacingPx = rowSpacingPx
                        setPaddingRelative(0, topPaddingPx, 0, bottomPaddingPx)
                        configuredTopPaddingPx = topPaddingPx
                        configuredBottomPaddingPx = bottomPaddingPx
                        windowAlignmentOffset = alignmentOffsetPx
                        configuredAlignmentOffsetPx = alignmentOffsetPx
                        this.animationsEnabled = animationsEnabled
                        this.isSidebarExpandedProvider = { isSidebarExpandedState.value }
                        this.activeRowKeyProvider = { activeRowKeyState.value }
                        this.onNavigateUpOnFirstRow = { latestRequestUpdateBannerFocus.value?.invoke() == true }
                        this.onFastScrollingChanged = { scrolling -> isFastScrollingState.value = scrolling }
                        this.onRequestHeroFocus = {
                            runCatching {
                                heroFocusRequester.requestFocus()
                                true
                            }.getOrDefault(false)
                        }
                        this.onActiveRowSelected = { rowKey, _ ->
                            activeRowKeyState.value = rowKey
                        }
                        this.onVisibleRangeChanged = { firstIdx, lastIdx, firstOffsetPx, visible ->
                            verticalScrollState.updateVisibleRange(firstIdx, lastIdx, firstOffsetPx, visible)
                        }
                        this.onScrollStateChangedCallback = { scrolling, holding ->
                            verticalScrollState.updateScrolling(scrolling, holding)
                        }
                        rowsAdapter.submitRows(classicRows)
                        this.adapter = rowsAdapter
                        verticalGridRef.set(this)
                        verticalScrollState.attachHandlers(
                            onScrollToRow = { idx, offsetPx, smooth ->
                                scrollToRowIndex(idx, offsetPx, smooth)
                            },
                            onRestoreFocus = { restoreFocusToActiveRow() }
                        )
                        if (verticalScrollState.firstVisibleRowIndex > 0) {
                            scrollToRowIndex(
                                index = verticalScrollState.firstVisibleRowIndex,
                                offsetPx = verticalScrollState.firstVisibleRowOffsetPx,
                                smooth = false
                            )
                        }
                    }
                },
                update = { grid ->
                    verticalGridRef.set(grid)
                    grid.animationsEnabled = animationsEnabled
                    if (grid.configuredRowSpacingPx != rowSpacingPx) {
                        grid.setVerticalSpacing(rowSpacingPx)
                        grid.configuredRowSpacingPx = rowSpacingPx
                    }
                    if (grid.configuredTopPaddingPx != topPaddingPx ||
                        grid.configuredBottomPaddingPx != bottomPaddingPx
                    ) {
                        grid.setPaddingRelative(0, topPaddingPx, 0, bottomPaddingPx)
                        grid.configuredTopPaddingPx = topPaddingPx
                        grid.configuredBottomPaddingPx = bottomPaddingPx
                    }
                    if (grid.configuredAlignmentOffsetPx != alignmentOffsetPx) {
                        grid.windowAlignmentOffset = alignmentOffsetPx
                        grid.configuredAlignmentOffsetPx = alignmentOffsetPx
                    }
                    rowsAdapter.updateVisualConfig(visualConfig)
                    rowsAdapter.submitRows(classicRows)
                    if (grid.adapter !== rowsAdapter) {
                        grid.adapter = rowsAdapter
                    }
                },
                onRelease = { grid ->
                    if (verticalGridRef.get() === grid) {
                        verticalGridRef.set(null)
                    }
                    verticalScrollState.detachHandlers()
                    grid.adapter = null
                }
            )
        }
    }

    val selectedOptionsItem = optionsItem.value
    if (selectedOptionsItem != null) {
        ContinueWatchingOptionsDialog(
            item = selectedOptionsItem,
            onDismiss = { optionsItem.value = null },
            onRemove = {
                onRemoveContinueWatching(
                    selectedOptionsItem.contentId(),
                    selectedOptionsItem.season(),
                    selectedOptionsItem.episode(),
                    selectedOptionsItem is ContinueWatchingItem.NextUp
                )
                optionsItem.value = null
            },
            onDetails = {
                onContinueWatchingDetails(selectedOptionsItem)
                optionsItem.value = null
            },
            onStartFromBeginning = {
                onContinueWatchingStartFromBeginning(selectedOptionsItem)
                optionsItem.value = null
            },
            showPlayManually = showContinueWatchingManualPlayOption,
            onPlayManually = {
                onContinueWatchingPlayManually(selectedOptionsItem)
                optionsItem.value = null
            },
            onMarkWatched = {
                onMarkContinueWatchingWatched(selectedOptionsItem)
                optionsItem.value = null
            }
        )
    }
}

@Composable
private fun ClassicImmersiveHeroBackdrop(
    activeHeroItemProvider: () -> MetaPreview?,
    immersiveBackdropVisible: androidx.compose.runtime.State<Boolean>
) {
    val item = activeHeroItemProvider() ?: return
    Box(
        modifier = Modifier
            .fillMaxSize()
            .drawWithContent {
                if (immersiveBackdropVisible.value) {
                    drawContent()
                }
            }
    ) {
        HeroCarouselBackdrop(
            item = item,
            fullPage = true,
            modifier = Modifier.fillMaxSize()
        )
    }
}

internal fun MetaPreview.toClassicFocusArtwork(useBackdrop: Boolean, useLandscape: Boolean = false): ClassicFocusArtwork {
    return ClassicFocusArtwork(
        imageUrl = if (useLandscape) {
            landscapePoster ?: background ?: poster
        } else if (useBackdrop) {
            background ?: landscapePoster ?: poster
        } else {
            poster ?: landscapePoster ?: background
        },
        seed = "$id|$name|$apiType",
        fallbackImageUrl = poster
    )
}

private fun ContinueWatchingItem.toClassicFocusArtwork(
    cardStyle: ContinueWatchingCardStyle,
    useEpisodeThumbnails: Boolean
): ClassicFocusArtwork {
    val cardImageUrl = continueWatchingImageModel(
        item = this,
        useEpisodeThumbnails = continueWatchingUsesEpisodeThumbnails(cardStyle, useEpisodeThumbnails),
        preferPosterArtwork = cardStyle != ContinueWatchingCardStyle.CARD
    )
    return when (this) {
        is ContinueWatchingItem.InProgress -> ClassicFocusArtwork(
            imageUrl = cardImageUrl,
            seed = "${progress.contentId}|${progress.name}|${progress.contentType}",
            fallbackImageUrl = originalPoster ?: progress.backdrop ?: progress.poster
        )
        is ContinueWatchingItem.NextUp -> ClassicFocusArtwork(
            imageUrl = cardImageUrl,
            seed = "${info.contentId}|${info.name}|${info.contentType}",
            fallbackImageUrl = originalPoster ?: info.backdrop ?: info.poster
        )
    }
}

private fun CollectionFolder.toClassicFocusArtwork(useBackdrop: Boolean): ClassicFocusArtwork {
    return ClassicFocusArtwork(
        imageUrl = if (useBackdrop) {
            heroBackdropUrl ?: coverImageUrl
        } else {
            coverImageUrl ?: heroBackdropUrl
        },
        seed = "$id|$title",
        fallbackImageUrl = coverImageUrl
    )
}

private fun MetaPreview.classicRowImageUrl(isLandscape: Boolean): String? =
    if (isLandscape) (landscapePoster ?: backdropUrl ?: poster) else (poster ?: backdropUrl)

@Composable
internal fun HomeIsolatedReadScope(content: @Composable () -> Unit) {
    content()
}
