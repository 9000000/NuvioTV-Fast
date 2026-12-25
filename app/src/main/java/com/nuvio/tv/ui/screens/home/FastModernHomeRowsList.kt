package com.nuvio.tv.ui.screens.home

import android.os.SystemClock
import android.view.ViewGroup
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.leanback.widget.HorizontalGridView
import androidx.tv.material3.ExperimentalTvMaterial3Api
import androidx.tv.material3.MaterialTheme
import coil3.imageLoader
import com.nuvio.tv.LocalOpenSidebar
import com.nuvio.tv.LocalRequestUpdateBannerFocus
import com.nuvio.tv.LocalSidebarExpanded
import com.nuvio.tv.core.image.HomeImageLoadingProfile
import com.nuvio.tv.core.image.HomePosterPriority
import com.nuvio.tv.core.image.HomePosterScroll
import com.nuvio.tv.core.image.HomePosterViewport
import com.nuvio.tv.core.image.HomeStartCalm
import com.nuvio.tv.domain.model.ContinueWatchingCardStyle
import com.nuvio.tv.domain.model.FocusedPosterTrailerPlaybackTarget
import com.nuvio.tv.domain.model.MetaPreview
import com.nuvio.tv.domain.model.catalogRowLegacyKey
import com.nuvio.tv.domain.model.isPlaceholder
import com.nuvio.tv.ui.leanback.core.LeanbackArtworkLoader
import com.nuvio.tv.ui.leanback.core.LeanbackCardExpandSpec
import com.nuvio.tv.ui.leanback.core.rememberLeanbackExpandedTrailerHost
import com.nuvio.tv.ui.leanback.core.rememberLeanbackThemeStyle
import com.nuvio.tv.ui.leanback.pool.LeanbackPoolManager
import com.nuvio.tv.ui.theme.NuvioTheme
import com.nuvio.tv.ui.util.StableList
import com.nuvio.tv.ui.util.StableMap
import com.nuvio.tv.ui.util.StableRef
import com.nuvio.tv.ui.util.recompositionHighlighter
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.filter
import java.util.concurrent.atomic.AtomicReference

private data class ModernLazyWindowSnapshot(
    val firstVisible: Int,
    val lastVisible: Int,
    val rowCount: Int,
    val isHoldScrolling: Boolean
)

private data class VerticalPrefetchSnapshot(
    val lastVisibleRowIndex: Int,
    val signature: String,
    val isScrolling: Boolean
)

/**
 * Single native `AndroidView` host for Modern Home rows.
 *
 * Replaces the previous Compose `LazyColumn` + per-row `AndroidView` + `VerticalRingOverlayHost`
 * bridge with one [ModernHomeVerticalGridView] + [ModernHomeRowsAdapter], recycling both row
 * shells (`rowPool`) and poster cards (`sharedCardPool`) at 60fps.
 */
@OptIn(ExperimentalTvMaterial3Api::class)
@Composable
internal fun FastModernHomeRowsList(
    isVerticalRowsScrollingState: State<Boolean>,
    carouselRows: StableList<HeroCarouselRow>,
    verticalScrollState: HomeVerticalScrollState,
    focusedItemByRow: StableRef<MutableMap<String, Int>>,
    loadMoreRequestedTotals: StableRef<MutableMap<String, Int>>,
    @Suppress("UNUSED_PARAMETER") focusState: HomeScreenFocusState,
    activeRowKey: State<String?>,
    activeItemIndex: State<Int>,
    isFastScrolling: State<Boolean>,
    onFastScrollingChanged: (Boolean) -> Unit,
    contentFocusRequester: FocusRequester,
    rowsViewportHeight: Dp,
    singleRowMode: Boolean = false,
    catalogBottomPadding: Dp,
    onRowItemFocusedInternal: (String, Int, Boolean) -> Unit,
    onNavigateToDetail: (String, String, String) -> Unit,
    onNavigateToFolderDetail: (String, String) -> Unit,
    onLoadMoreCatalog: (String, String, String) -> Unit,
    onContinueWatchingClick: (ContinueWatchingItem) -> Unit,
    onContinueWatchingOptions: (ContinueWatchingItem) -> Unit,
    onRequestLazyCatalogLoad: (String) -> Unit,
    onBackdropInteraction: () -> Unit,
    onExpandedCatalogFocusKeyChange: (String?) -> Unit,
    isCatalogItemWatched: (MetaPreview) -> Boolean,
    onCatalogItemLongPress: (MetaPreview, String) -> Unit,
    @Suppress("UNUSED_PARAMETER") onItemFocus: (MetaPreview) -> Unit,
    @Suppress("UNUSED_PARAMETER") onPreloadAdjacentItem: (MetaPreview) -> Unit,
    enrichedPreviews: State<StableMap<String, MetaPreview>>,
    @Suppress("UNUSED_PARAMETER") trailerPreviewUrls: StableMap<String, String>,
    @Suppress("UNUSED_PARAMETER") trailerPreviewAudioUrls: StableMap<String, String>,
    useLandscapePosters: Boolean,
    alwaysShowLandscapeClearlogo: Boolean = false,
    showLabels: Boolean,
    posterCardCornerRadius: Dp,
    focusedPosterBackdropTrailerMuted: Boolean,
    effectiveExpandEnabled: Boolean,
    effectiveAutoplayEnabled: Boolean,
    trailerPlaybackTarget: FocusedPosterTrailerPlaybackTarget,
    expandedCatalogFocusKey: State<String?>,
    expandedTrailerPreviewUrl: () -> String?,
    expandedTrailerPreviewAudioUrl: () -> String?,
    portraitCatalogCardWidth: Dp,
    portraitCatalogCardHeight: Dp,
    landscapeCatalogCardWidth: Dp,
    landscapeCatalogCardHeight: Dp,
    continueWatchingCardWidth: Dp,
    continueWatchingCardHeight: Dp,
    blurUnwatchedEpisodes: Boolean,
    @Suppress("UNUSED_PARAMETER") useEpisodeThumbnails: Boolean,
    @Suppress("UNUSED_PARAMETER") continueWatchingCardStyle: ContinueWatchingCardStyle,
    continueWatchingCornerRadius: Dp,
    pendingRowFocusKey: State<String?>,
    pendingRowFocusIndex: State<Int?>,
    pendingRowFocusNonce: State<Int>,
    onPendingRowFocusCleared: () -> Unit,
    onActiveRowKeyChange: (String?) -> Unit,
    onActiveItemIndexChange: (Int) -> Unit,
    lastHeroNavigationAtMs: State<Long>,
    onLastHeroNavigationAtMsChange: (Long) -> Unit,
    onHeroFocusSettleDelayChange: (Long) -> Unit,
    lastFocusedContinueWatchingIndex: State<Int>,
    onLastFocusedContinueWatchingIndexChange: (Int) -> Unit,
    focusedCatalogSelection: State<FocusedCatalogSelection?>,
    onFocusedCatalogSelectionChange: (FocusedCatalogSelection?) -> Unit,
    focusedHeroMediaNonce: State<Int>,
    onFocusedHeroMediaNonceChange: (Int) -> Unit,
    @Suppress("UNUSED_PARAMETER") onExpansionInteractionNonceChange: (Int) -> Unit,
    @Suppress("UNUSED_PARAMETER") blockLeftOnFirstExpandedItem: Boolean = false,
    onUserNavigated: () -> Unit = {},
    imageViewport: HomePosterViewport? = null,
    modifier: Modifier = Modifier
) {
    val animationsEnabled = NuvioTheme.animationsEnabled
    val themeStyle = rememberLeanbackThemeStyle(borderWidthDp = 2.0f)
    val effectiveCardExpandEnabled = effectiveExpandEnabled &&
        !LeanbackCardExpandSpec.shouldSuppressModernCardExpand(
            effectiveAutoplayEnabled = effectiveAutoplayEnabled,
            trailerPlaybackTarget = trailerPlaybackTarget
        )
    val playTrailerInExpandedCard = effectiveAutoplayEnabled &&
        trailerPlaybackTarget == FocusedPosterTrailerPlaybackTarget.EXPANDED_CARD
    val expandedTrailerHost = if (playTrailerInExpandedCard) rememberLeanbackExpandedTrailerHost() else null

    val isSidebarExpanded = LocalSidebarExpanded.current
    val isSidebarExpandedState = rememberUpdatedState(isSidebarExpanded)
    val openSidebar = LocalOpenSidebar.current
    val requestUpdateBannerFocus = LocalRequestUpdateBannerFocus.current
    val latestRequestUpdateBannerFocus = rememberUpdatedState(requestUpdateBannerFocus)
    val latestOpenSidebar = rememberUpdatedState(openSidebar)

    val focusedItemByRowMap = focusedItemByRow.value
    val loadMoreRequestedTotalsMap = loadMoreRequestedTotals.value

    val context = LocalContext.current
    val density = LocalDensity.current
    val loadingProfile = remember(context) { HomeImageLoadingProfile.forContext(context) }
    val verticalPrefetchImageLoader = context.imageLoader
    val prefetchedVerticalItems = remember { LinkedHashSet<String>(PREFETCH_DEDUP_MAX_SIZE) }
    val resolvedViewport = imageViewport ?: remember {
        HomeStartCalm.begin()
        HomePosterViewport()
    }

    val startPaddingPx = with(density) { 52.dp.roundToPx() }
    val spacingPx = with(density) { NuvioTheme.spacing.md.roundToPx() }
    val rowSpacingPx = with(density) { 16.dp.roundToPx() }
    val verticalPaddingPx = with(density) { MODERN_ROW_CARD_VERTICAL_PADDING.roundToPx() }
    val titleBottomPaddingPx = with(density) { MODERN_ROW_TITLE_BOTTOM_SPACING.roundToPx() }
    val labelHeightPx = if (showLabels) {
        with(density) { (26f * density.fontScale.coerceIn(1f, 1.4f)).dp.roundToPx() }
    } else 0
    val rowsViewportHeightPx = with(density) { rowsViewportHeight.roundToPx() }.coerceAtLeast(1)

    val portraitCardWidthPx = with(density) { portraitCatalogCardWidth.roundToPx() }.coerceAtLeast(1)
    val portraitCardHeightPx = with(density) { portraitCatalogCardHeight.roundToPx() }.coerceAtLeast(1)
    val landscapeCardWidthPx = with(density) { landscapeCatalogCardWidth.roundToPx() }.coerceAtLeast(1)
    val landscapeCardHeightPx = with(density) { landscapeCatalogCardHeight.roundToPx() }.coerceAtLeast(1)
    val cwCardWidthPx = with(density) { continueWatchingCardWidth.roundToPx() }.coerceAtLeast(1)
    val cwCardHeightPx = with(density) { continueWatchingCardHeight.roundToPx() }.coerceAtLeast(1)
    val posterCornerRadiusPx = with(density) { posterCardCornerRadius.toPx() }
    val cwCornerRadiusPx = with(density) { continueWatchingCornerRadius.toPx() }
    val titleColorArgb = NuvioTheme.colors.TextPrimary.toArgb()
    val titleTextSizeSp = MaterialTheme.typography.titleMedium.fontSize.value.takeIf { it > 0f } ?: 16f

    val latestCarouselRows = rememberUpdatedState(carouselRows)
    val latestOnActiveRowKeyChange = rememberUpdatedState(onActiveRowKeyChange)
    val latestOnActiveItemIndexChange = rememberUpdatedState(onActiveItemIndexChange)
    val latestOnFastScrollingChanged = rememberUpdatedState(onFastScrollingChanged)
    val latestOnRequestLazyCatalogLoad = rememberUpdatedState(onRequestLazyCatalogLoad)
    val latestOnRowItemFocusedInternal = rememberUpdatedState(onRowItemFocusedInternal)
    val latestOnNavigateToDetail = rememberUpdatedState(onNavigateToDetail)
    val latestOnNavigateToFolderDetail = rememberUpdatedState(onNavigateToFolderDetail)
    val latestOnLoadMoreCatalog = rememberUpdatedState(onLoadMoreCatalog)
    val latestOnContinueWatchingClick = rememberUpdatedState(onContinueWatchingClick)
    val latestOnContinueWatchingOptions = rememberUpdatedState(onContinueWatchingOptions)
    val latestOnCatalogItemLongPress = rememberUpdatedState(onCatalogItemLongPress)
    val latestOnBackdropInteraction = rememberUpdatedState(onBackdropInteraction)
    val latestOnExpandedCatalogFocusKeyChange = rememberUpdatedState(onExpandedCatalogFocusKeyChange)
    val latestIsCatalogItemWatched = rememberUpdatedState(isCatalogItemWatched)
    val latestEnrichedPreviews = rememberUpdatedState(enrichedPreviews)
    val latestExpandedTrailerUrl = rememberUpdatedState(expandedTrailerPreviewUrl)
    val latestExpandedTrailerAudioUrl = rememberUpdatedState(expandedTrailerPreviewAudioUrl)
    val latestOnUserNavigated = rememberUpdatedState(onUserNavigated)

    fun isContinueWatchingRowKey(key: String?): Boolean =
        key == MODERN_CONTINUE_WATCHING_ROW_KEY || key == MODERN_UPCOMING_ROW_KEY

    fun resolveRowDimensionsPx(row: HeroCarouselRow): Triple<Int, Int, Float> {
        if (isContinueWatchingRowKey(row.key)) {
            return Triple(cwCardWidthPx, cwCardHeightPx, cwCornerRadiusPx)
        }
        val metrics = row.effectiveCatalogCardMetrics(
            useLandscapePosters = useLandscapePosters,
            portraitCardWidth = portraitCatalogCardWidth,
            portraitCardHeight = portraitCatalogCardHeight,
            landscapeCardWidth = landscapeCatalogCardWidth,
            landscapeCardHeight = landscapeCatalogCardHeight,
            continueWatchingCardWidth = continueWatchingCardWidth,
            continueWatchingCardHeight = continueWatchingCardHeight
        )
        val wPx = with(density) { metrics.width.roundToPx() }.coerceAtLeast(1)
        val hPx = with(density) { metrics.height.roundToPx() }.coerceAtLeast(1)
        return Triple(wPx, hPx, posterCornerRadiusPx)
    }

    fun rowCardDimensionsByKey(rowKey: String): Triple<Int, Int, Float> {
        if (isContinueWatchingRowKey(rowKey)) {
            return Triple(cwCardWidthPx, cwCardHeightPx, cwCornerRadiusPx)
        }
        val row = latestCarouselRows.value.list.firstOrNull { it.key == rowKey }
        if (row != null) return resolveRowDimensionsPx(row)
        val defaultW = if (useLandscapePosters) landscapeCardWidthPx else portraitCardWidthPx
        val defaultH = if (useLandscapePosters) landscapeCardHeightPx else portraitCardHeightPx
        return Triple(defaultW, defaultH, posterCornerRadiusPx)
    }

    val visualConfig = ModernRowVisualConfig(
        themeStyle = themeStyle,
        titleColor = titleColorArgb,
        titleTextSizeSp = titleTextSizeSp,
        titleBottomPaddingPx = titleBottomPaddingPx,
        startPaddingPx = startPaddingPx,
        spacingPx = spacingPx,
        verticalPaddingPx = verticalPaddingPx,
        labelHeightPx = labelHeightPx,
        showLabels = showLabels,
        animationsEnabled = animationsEnabled,
        useLandscapePosters = useLandscapePosters,
        posterCornerRadiusPx = posterCornerRadiusPx,
        continueWatchingCornerRadiusPx = cwCornerRadiusPx,
        portraitCardWidthPx = portraitCardWidthPx,
        portraitCardHeightPx = portraitCardHeightPx,
        landscapeCardWidthPx = landscapeCardWidthPx,
        landscapeCardHeightPx = landscapeCardHeightPx,
        continueWatchingCardWidthPx = cwCardWidthPx,
        continueWatchingCardHeightPx = cwCardHeightPx,
        singleRowMode = singleRowMode,
        singleRowMinHeightPx = rowsViewportHeightPx,
        blurUnwatchedEpisodes = blurUnwatchedEpisodes,
        backdropExpandEnabled = effectiveCardExpandEnabled,
        alwaysShowLandscapeClearlogo = alwaysShowLandscapeClearlogo,
        playTrailerInExpandedCard = playTrailerInExpandedCard,
        trailerMuted = focusedPosterBackdropTrailerMuted
    )

    // Both row-level and card-level RecycledViewPools isolated for Modern Home.
    val rowPool = remember { LeanbackPoolManager.createHomeRowPool(maxModernRows = 6) }
    val sharedCardPool = remember { LeanbackPoolManager.createModernHomePool(maxPerType = 48) }
    val activeRowGrids = remember { HashMap<String, HorizontalGridView>() }
    val verticalGridRef = remember { AtomicReference<ModernHomeVerticalGridView?>(null) }
    val navTargetRowKey = remember { AtomicReference<String?>(null) }
    val targetRowIndexRef = remember { java.util.concurrent.atomic.AtomicInteger(0) }

    val effectiveActiveRowKey: () -> String? = remember {
        {
            val rows = latestCarouselRows.value.list
            fun validNonEmpty(key: String?): String? =
                key?.takeIf { candidate -> rows.any { it.key == candidate && it.items.list.isNotEmpty() } }

            validNonEmpty(navTargetRowKey.get())
                ?: validNonEmpty(activeRowKey.value)
                ?: findNearestNonEmptyRowIndexByVisibleIndices(
                    rows = rows,
                    preferredIdx = targetRowIndexRef.get(),
                    visibleIndices = verticalScrollState.visibleRowIndices
                ).takeIf { it >= 0 }?.let { rows[it].key }
        }
    }

    fun requestLazyInWindow(firstVisible: Int, lastVisible: Int) {
        val rows = latestCarouselRows.value.list
        val window = computeLazyCatalogPrefetchWindow(
            firstVisible = firstVisible,
            lastVisible = lastVisible,
            aheadCount = loadingProfile.lazyPrefetchAheadModern,
            totalCount = rows.size
        )
        for (idx in window) {
            val row = rows[idx]
            if (row.isLoading && row.items.list.firstOrNull()?.imageUrl.isPlaceholder()) {
                val addonId = row.addonId ?: continue
                val apiType = row.apiType ?: continue
                val catalogId = row.catalogId ?: continue
                latestOnRequestLazyCatalogLoad.value(catalogRowLegacyKey(addonId, apiType, catalogId))
            }
        }
    }

    val rowsAdapter = remember(sharedCardPool, resolvedViewport) {
        ModernHomeRowsAdapter(
            sharedCardPool = sharedCardPool,
            focusedItemByRow = focusedItemByRowMap,
            loadMoreRequestedTotals = loadMoreRequestedTotalsMap,
            activeRowGrids = activeRowGrids,
            imageViewport = resolvedViewport,
            visualConfig = visualConfig,
            resolveRowDimensionsPx = { row -> resolveRowDimensionsPx(row) }
        )
    }

    // Keep adapter callbacks fresh without recreating the adapter or row ViewHolders.
    rowsAdapter.isSidebarExpandedProvider = { isSidebarExpandedState.value }
    rowsAdapter.activeRowKeyProvider = effectiveActiveRowKey
    rowsAdapter.isVerticalHoldingProvider = { verticalGridRef.get()?.isHoldingVerticalKey == true }
    rowsAdapter.isCatalogItemWatchedProvider = { meta -> latestIsCatalogItemWatched.value(meta) }
    rowsAdapter.enrichedPreviewsProvider = { latestEnrichedPreviews.value.value.map }
    rowsAdapter.expandedTrailerHost = expandedTrailerHost
    rowsAdapter.onNavigateDown = { verticalGridRef.get()?.stepRow(1) == true }
    rowsAdapter.onNavigateUp = { verticalGridRef.get()?.stepRow(-1) == true }
    rowsAdapter.onVerticalHoldScroll = { sign -> verticalGridRef.get()?.onVerticalHoldRepeat(sign) == true }
    rowsAdapter.onVerticalHoldRelease = { verticalGridRef.get()?.endVerticalHoldScroll() }
    rowsAdapter.onNavigateLeftOnFirstItem = { rowKey ->
        latestOnUserNavigated.value()
        navTargetRowKey.set(rowKey)
        latestOpenSidebar.value?.let { open ->
            open()
            true
        } ?: false
    }
    rowsAdapter.onNavigateBackToFirst = { rowKey, grid ->
        latestOnUserNavigated.value()
        if (isSidebarExpandedState.value) {
            false
        } else {
            val actualPos = grid.resolveCurrentFocusedPosition()
            if (actualPos > 0) {
                navTargetRowKey.set(rowKey)
                focusedItemByRowMap[rowKey] = 0
                latestOnActiveRowKeyChange.value(rowKey)
                latestOnActiveItemIndexChange.value(0)
                grid.returnToFirstItem()
                true
            } else {
                false
            }
        }
    }
    rowsAdapter.onBackdropInteraction = { latestOnBackdropInteraction.value() }
    rowsAdapter.onExpandedTrailerEnded = { latestOnExpandedCatalogFocusKeyChange.value(null) }
    rowsAdapter.onItemClick = { item ->
        when (val p = item.payload) {
            is ModernPayload.Catalog -> {
                if (!p.itemId.startsWith("__placeholder_")) {
                    latestOnNavigateToDetail.value(p.itemId, p.itemType, p.addonBaseUrl)
                }
            }
            is ModernPayload.CollectionFolder -> {
                latestOnNavigateToFolderDetail.value(p.collectionId, p.folderId)
            }
            is ModernPayload.ContinueWatching -> {
                latestOnContinueWatchingClick.value(p.item)
            }
        }
    }
    rowsAdapter.onItemLongClick = { item ->
        when (val p = item.payload) {
            is ModernPayload.Catalog -> {
                item.metaPreview?.let { latestOnCatalogItemLongPress.value(it, p.addonBaseUrl) }
            }
            is ModernPayload.ContinueWatching -> {
                latestOnContinueWatchingOptions.value(p.item)
            }
            else -> Unit
        }
    }
    rowsAdapter.onLoadMoreCatalog = { catalogId, addonId, apiType ->
        latestOnLoadMoreCatalog.value(catalogId, addonId, apiType)
    }
    rowsAdapter.onRowItemFocused = { rowKey, index, item, isContinueWatchingRow ->
        if (!isSidebarExpandedState.value) {
            val intendedKey = effectiveActiveRowKey()
            if (intendedKey != null && intendedKey != rowKey) {
                verticalGridRef.get()?.restoreFocusToActiveRow()
            } else {
                navTargetRowKey.set(rowKey)
                val now = System.currentTimeMillis()
                val itemChanged = activeItemIndex.value != index
                val rowStateChanged = activeRowKey.value != rowKey
                if (rowStateChanged || itemChanged) {
                    resolvedViewport.lastFocusMoveAtMs = SystemClock.uptimeMillis()
                    val timeSinceLastHeroNav = now - lastHeroNavigationAtMs.value
                    onHeroFocusSettleDelayChange(
                        if (lastHeroNavigationAtMs.value != 0L && timeSinceLastHeroNav in 1 until 130L) 400L else 450L
                    )
                    onLastHeroNavigationAtMsChange(now)
                    latestOnActiveRowKeyChange.value(rowKey)
                    latestOnActiveItemIndexChange.value(index)
                }
                if (focusedItemByRowMap[rowKey] != index) {
                    focusedItemByRowMap[rowKey] = index
                }
                if (isContinueWatchingRow) {
                    if (lastFocusedContinueWatchingIndex.value != index) {
                        onLastFocusedContinueWatchingIndexChange(index)
                    }
                    if (focusedCatalogSelection.value != null) {
                        onFocusedCatalogSelectionChange(null)
                    }
                } else {
                    when (val p = item.payload) {
                        is ModernPayload.Catalog -> {
                            if (!p.itemId.startsWith("__placeholder_")) {
                                val sel = FocusedCatalogSelection(p.focusKey, p)
                                if (focusedCatalogSelection.value != sel) {
                                    onFocusedCatalogSelectionChange(sel)
                                }
                            }
                        }
                        is ModernPayload.CollectionFolder -> {
                            val sel = FocusedCatalogSelection(p.focusKey, p)
                            onFocusedCatalogSelectionChange(sel)
                            onFocusedHeroMediaNonceChange(focusedHeroMediaNonce.value + 1)
                        }
                        is ModernPayload.ContinueWatching -> Unit
                    }
                }
                latestOnRowItemFocusedInternal.value(rowKey, index, isContinueWatchingRow)
            }
        }
    }

    // Read watched badges during composition so Compose notifies us on HomeScreen status updates.
    val watchedMaskHash = remember(carouselRows, isCatalogItemWatched) {
        var h = 1
        val rowsList = carouselRows.list
        for (r in rowsList.indices) {
            val items = rowsList[r].items.list
            for (i in items.indices) {
                val meta = items[i].metaPreview
                val watched = meta != null && isCatalogItemWatched(meta)
                h = 31 * h + if (watched) 1231 else 1237
            }
        }
        h
    }
    LaunchedEffect(watchedMaskHash) {
        rowsAdapter.syncWatchedStatesOnAttached()
    }

    // Observe expanded card + trailer state without recomposing rows.
    LaunchedEffect(rowsAdapter, effectiveCardExpandEnabled, playTrailerInExpandedCard, expandedCatalogFocusKey) {
        snapshotFlow {
            val focusKey = if (effectiveCardExpandEnabled) expandedCatalogFocusKey.value else null
            val trailerUrl = if (focusKey != null && playTrailerInExpandedCard) latestExpandedTrailerUrl.value() else null
            val trailerAudioUrl = if (focusKey != null && playTrailerInExpandedCard) latestExpandedTrailerAudioUrl.value() else null
            Triple(focusKey, trailerUrl, trailerAudioUrl)
        }.collect { (focusKey, trailerUrl, trailerAudioUrl) ->
            rowsAdapter.updateExpandedState(
                focusKey = focusKey,
                trailerUrl = trailerUrl,
                trailerAudioUrl = trailerAudioUrl
            )
        }
    }

    // Synchronize pending focus restoration (cold start, return from Detail, CW removal).
    LaunchedEffect(pendingRowFocusNonce.value) {
        val targetKey = pendingRowFocusKey.value ?: return@LaunchedEffect
        val targetIdx = pendingRowFocusIndex.value ?: 0
        if (verticalGridRef.get()?.isHoldingVerticalKey == true) {
            onPendingRowFocusCleared()
            return@LaunchedEffect
        }
        navTargetRowKey.set(targetKey)
        val rowIdx = latestCarouselRows.value.list.indexOfFirst { it.key == targetKey }
        if (rowIdx >= 0) targetRowIndexRef.set(rowIdx)
        latestOnActiveRowKeyChange.value(targetKey)
        latestOnActiveItemIndexChange.value(targetIdx)
        verticalGridRef.get()?.focusRowByKey(targetKey, targetIdx, smoothScroll = false)
        onPendingRowFocusCleared()
    }

    // Recover focus if the currently active row disappeared or emptied.
    LaunchedEffect(carouselRows) {
        val rows = carouselRows.list
        val validNonEmptyKeys = HashSet<String>(rows.size).apply {
            rows.forEach { if (it.items.list.isNotEmpty()) add(it.key) }
        }
        val currentNav = navTargetRowKey.get()
        if (currentNav != null && currentNav !in validNonEmptyKeys) {
            val nearestIdx = findNearestNonEmptyRowIndexByVisibleIndices(
                rows = rows,
                preferredIdx = targetRowIndexRef.get(),
                visibleIndices = verticalScrollState.visibleRowIndices
            )
            val fallback = rows.getOrNull(nearestIdx)
            if (fallback != null) {
                targetRowIndexRef.set(nearestIdx)
                navTargetRowKey.set(fallback.key)
                val safeCardIdx = (focusedItemByRowMap[fallback.key] ?: 0)
                    .coerceIn(0, (fallback.items.list.size - 1).coerceAtLeast(0))
                latestOnActiveRowKeyChange.value(fallback.key)
                latestOnActiveItemIndexChange.value(safeCardIdx)
                if (!isSidebarExpandedState.value) {
                    verticalGridRef.get()?.focusRowByKey(fallback.key, safeCardIdx, smoothScroll = false)
                }
            } else {
                navTargetRowKey.set(null)
            }
        }
    }

    // Restore focus cleanly into the active native row when the Sidebar closes.
    val wasSidebarExpanded = remember { java.util.concurrent.atomic.AtomicBoolean(false) }
    LaunchedEffect(isSidebarExpanded) {
        if (wasSidebarExpanded.getAndSet(isSidebarExpanded) && !isSidebarExpanded) {
            verticalGridRef.get()?.restoreFocusToActiveRow()
        }
    }

    // Sync active ring visibility when activeRowKey changes.
    LaunchedEffect(activeRowKey.value) {
        val currentKey = activeRowKey.value ?: return@LaunchedEffect
        if (navTargetRowKey.get() == null) {
            navTargetRowKey.set(currentKey)
        }
        val ownerKey = navTargetRowKey.get()
            ?.takeIf { key -> carouselRows.list.any { it.key == key } }
            ?: currentKey
        rowsAdapter.hideNonActiveRings(ownerKey)
    }

    // Sync HomePosterViewport with native vertical scroll state.
    LaunchedEffect(verticalScrollState, resolvedViewport) {
        snapshotFlow {
            Triple(
                verticalScrollState.firstVisibleRowIndex,
                verticalScrollState.lastVisibleRowIndex,
                verticalScrollState.isScrollInProgress
            )
        }.collect { (firstIdx, lastIdx, scrolling) ->
            resolvedViewport.firstRow = firstIdx
            resolvedViewport.lastRow = lastIdx
            resolvedViewport.scrolling = scrolling
        }
    }

    // Lazy catalog prefetch for upcoming placeholder rows (paused during vertical key hold
    // to prevent concurrent catalog JSON decodes + 12 MB GC storms mid-glide).
    LaunchedEffect(verticalScrollState, loadingProfile) {
        snapshotFlow {
            ModernLazyWindowSnapshot(
                firstVisible = verticalScrollState.firstVisibleRowIndex,
                lastVisible = verticalScrollState.lastVisibleRowIndex,
                rowCount = latestCarouselRows.value.list.size,
                isHoldScrolling = verticalScrollState.isHoldScrolling
            )
        }
            .distinctUntilChanged()
            .filter { !it.isHoldScrolling && it.lastVisible >= 0 && it.rowCount > 0 }
            .collectThrottledLeadingTrailing(
                leadingIntervalMs = 80L,
                trailingDelayMs = 100L
            ) { snapshot ->
                if (verticalGridRef.get()?.isHoldingVerticalKey == true) return@collectThrottledLeadingTrailing
                requestLazyInWindow(snapshot.firstVisible, snapshot.lastVisible)
            }
    }

    val isConstrainedDevice = remember { com.nuvio.tv.core.device.DeviceMemoryTier.isConstrained }

    // Idle staggered pool pre-warm (max 1 ViewHolder per frame after HomeStartCalm) so the
    // first ~1s of holding any D-pad direction hits warm rowPool & sharedCardPool entries.
    LaunchedEffect(rowsAdapter, rowPool, resolvedViewport, isConstrainedDevice) {
        HomeStartCalm.awaitEnd { resolvedViewport.visibleRequests.get() > 0 }
        delay(250L)
        val targetRows = 2
        val targetCards = if (isConstrainedDevice) 6 else 10
        var attempts = 0
        val maxAttempts = (targetRows + targetCards) * 4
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
                grid.isHoldingVerticalKey
            ) {
                delay(160L)
                continue
            }
            val moreToWarm = rowsAdapter.prewarmNextPoolItem(
                parent = grid,
                rowPool = rowPool,
                targetRows = targetRows,
                targetCards = targetCards
            )
            if (!moreToWarm) break
        }
    }
    val effectiveVerticalPrefetchRows = if (isConstrainedDevice) {
        minOf(loadingProfile.verticalPrefetchRows, 2)
    } else {
        loadingProfile.verticalPrefetchRows
    }
    val effectiveVerticalPrefetchItems = if (isConstrainedDevice) {
        minOf(loadingProfile.verticalPrefetchItems, 6)
    } else {
        loadingProfile.verticalPrefetchItems
    }

    // Vertical image prefetch for upcoming rows (gated by HomeStartCalm and hold scrolling).
    LaunchedEffect(
        verticalPrefetchImageLoader,
        verticalScrollState,
        loadingProfile,
        cwCardWidthPx,
        cwCardHeightPx,
        portraitCardWidthPx,
        portraitCardHeightPx,
        landscapeCardWidthPx,
        landscapeCardHeightPx
    ) {
        snapshotFlow {
            val lastVisibleRowIndex = verticalScrollState.lastVisibleRowIndex
            val rows = latestCarouselRows.value.list
            val signature = buildVerticalImagePrefetchSignature(
                lastVisibleRowIndex = lastVisibleRowIndex,
                rows = rows,
                aheadRows = effectiveVerticalPrefetchRows,
                focusedIndexProvider = { key -> focusedItemByRowMap[key] ?: 0 }
            )
            VerticalPrefetchSnapshot(
                lastVisibleRowIndex = lastVisibleRowIndex,
                signature = signature,
                isScrolling = verticalScrollState.isScrollInProgress
            )
        }
            .distinctUntilChanged { old, new ->
                old.signature == new.signature && old.isScrolling == new.isScrolling
            }
            .filter { it.lastVisibleRowIndex >= 0 }
            .collectThrottledLeadingTrailing(
                leadingIntervalMs = 60L,
                trailingDelayMs = 60L,
                shouldBypassThrottle = { !it.isScrolling }
            ) { snapshot ->
                HomeStartCalm.awaitEnd { resolvedViewport.visibleRequests.get() > 0 }
                if (verticalGridRef.get()?.isHoldingVerticalKey == true || LeanbackArtworkLoader.isHoldScrolling) {
                    return@collectThrottledLeadingTrailing
                }
                if (isConstrainedDevice && snapshot.isScrolling) return@collectThrottledLeadingTrailing
                val rows = latestCarouselRows.value.list
                val window = computeVerticalImagePrefetchWindow(
                    lastVisibleRowIndex = snapshot.lastVisibleRowIndex,
                    aheadRows = effectiveVerticalPrefetchRows,
                    totalRows = rows.size
                )
                for (rowIdx in window) {
                    val row = rows[rowIdx]
                    val items = row.items.list
                    if (items.isEmpty()) continue
                    val firstUrl = items.firstOrNull()?.let {
                        it.imageUrl ?: it.heroPreview.poster ?: it.heroPreview.backdrop
                    }
                    if (firstUrl.isPlaceholder()) continue
                    val (wPx, hPx, _) = resolveRowDimensionsPx(row)
                    val cardIndices = computeRowCardPrefetchIndices(
                        focusedIndex = focusedItemByRowMap[row.key] ?: 0,
                        itemCount = items.size,
                        prefetchCount = effectiveVerticalPrefetchItems
                    )
                    for (itemIdx in cardIndices) {
                        val item = items[itemIdx]
                        val url = (item.imageUrl ?: item.heroPreview.poster ?: item.heroPreview.backdrop)?.trim()
                        if (url.isNullOrEmpty() || url.isPlaceholder()) continue
                        val cwPayload = item.payload as? ModernPayload.ContinueWatching
                        val dedupKey = "${url}|${wPx}x${hPx}"
                        if (!prefetchedVerticalItems.tryMarkPrefetchedBounded(dedupKey)) continue
                        LeanbackArtworkLoader.prefetch(
                            context = context,
                            imageLoader = verticalPrefetchImageLoader,
                            imageUrl = url,
                            fallbackUrl = cwPayload?.fallbackImageUrl ?: item.metaPreview?.rawPosterUrl,
                            widthPx = wPx,
                            heightPx = hPx,
                            blurred = false,
                            isCollectionCover = item.payload is ModernPayload.CollectionFolder,
                            priority = HomePosterPriority(viewport = resolvedViewport, row = rowIdx, prefetch = true)
                        )
                    }
                }
            }
    }

    FastHomePosterWarmup(
        rowsState = latestCarouselRows,
        viewport = resolvedViewport,
        rowGrids = activeRowGrids,
        focusedItemByRow = focusedItemByRowMap,
        isVerticalScrolling = { verticalScrollState.isScrollInProgress },
        isVerticalGlideActive = { verticalGridRef.get()?.isHoldingVerticalKey == true },
        isConstrainedDevice = isConstrainedDevice,
        rowCardDimensionsPx = ::rowCardDimensionsByKey
    )

    DisposableEffect(Unit) {
        onDispose {
            verticalScrollState.detachHandlers()
            LeanbackArtworkLoader.isHoldScrolling = false
            HomePosterScroll.reportStopped()
            latestOnFastScrollingChanged.value(false)
        }
    }

    CompositionLocalProvider(
        LocalFastScrollActive provides isFastScrolling,
        LocalVerticalRowsScrolling provides isVerticalRowsScrollingState
    ) {
        Box(
            modifier = modifier
                .fillMaxWidth()
                .height(rowsViewportHeight)
                .padding(bottom = catalogBottomPadding)
                .clipToBounds()
                .recompositionHighlighter()
        ) {
            AndroidView(
                modifier = Modifier
                    .fillMaxSize()
                    .focusRequester(contentFocusRequester)
                    .graphicsLayer { clip = false },
                factory = { ctx ->
                    ModernHomeVerticalGridView(ctx).apply {
                        layoutParams = ViewGroup.LayoutParams(
                            ViewGroup.LayoutParams.MATCH_PARENT,
                            ViewGroup.LayoutParams.MATCH_PARENT
                        )
                        setRecycledViewPool(rowPool)
                        setVerticalSpacing(rowSpacingPx)
                        configuredRowSpacingPx = rowSpacingPx
                        setPaddingRelative(0, 0, 0, rowsViewportHeightPx)
                        configuredBottomPaddingPx = rowsViewportHeightPx
                        this.animationsEnabled = animationsEnabled
                        this.isSidebarExpandedProvider = { isSidebarExpandedState.value }
                        this.activeRowKeyProvider = effectiveActiveRowKey
                        this.onUserNavigated = { latestOnUserNavigated.value() }
                        this.onNavigateUpOnFirstRow = { latestRequestUpdateBannerFocus.value?.invoke() == true }
                        this.onFastScrollingChanged = { scrolling -> latestOnFastScrollingChanged.value(scrolling) }
                        this.onRequestLazyForRowIndex = { rowIdx -> requestLazyInWindow(rowIdx, rowIdx) }
                        this.onActiveRowTargetChanged = { rowKey, rowIndex, cardIndex ->
                            navTargetRowKey.set(rowKey)
                            targetRowIndexRef.set(rowIndex)
                            resolvedViewport.lastFocusMoveAtMs = SystemClock.uptimeMillis()
                            latestOnActiveRowKeyChange.value(rowKey)
                            latestOnActiveItemIndexChange.value(cardIndex)
                        }
                        this.onVisibleRangeChanged = { firstIdx, lastIdx, firstOffsetPx, visible ->
                            verticalScrollState.updateVisibleRange(firstIdx, lastIdx, firstOffsetPx, visible)
                        }
                        this.onScrollStateChangedCallback = { scrolling, holding ->
                            verticalScrollState.updateScrolling(scrolling, holding)
                        }
                        rowsAdapter.submitRows(carouselRows.list)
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
                    if (grid.configuredBottomPaddingPx != rowsViewportHeightPx) {
                        grid.setPaddingRelative(0, 0, 0, rowsViewportHeightPx)
                        grid.configuredBottomPaddingPx = rowsViewportHeightPx
                    }
                    rowsAdapter.updateVisualConfig(visualConfig)
                    rowsAdapter.submitRows(carouselRows.list)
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
                    activeRowGrids.clear()
                }
            )
        }
    }
}
