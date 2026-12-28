@file:OptIn(
    androidx.compose.foundation.ExperimentalFoundationApi::class,
    androidx.compose.ui.ExperimentalComposeUiApi::class,
    kotlinx.coroutines.FlowPreview::class
)

package com.nuvio.tv.ui.screens.home

import com.nuvio.tv.ui.theme.NuvioTheme

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.offset
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.snapshots.Snapshot
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import com.nuvio.tv.core.player.LocalBackgroundTrailerController
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.platform.LocalView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.metrics.performance.PerformanceMetricsState
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.type
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.tv.material3.MaterialTheme
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import com.nuvio.tv.core.image.HomePosterViewport
import com.nuvio.tv.core.image.HomeStartCalm
import com.nuvio.tv.domain.model.BackgroundMode
import com.nuvio.tv.domain.model.ContinueWatchingCardStyle
import com.nuvio.tv.domain.model.FocusedPosterTrailerPlaybackTarget
import com.nuvio.tv.domain.model.MetaPreview
import com.nuvio.tv.ui.components.LoadingIndicator
import com.nuvio.tv.ui.components.ContinueWatchingOptionsDialog
import com.nuvio.tv.ui.components.artwork.ArtworkBackgroundSpec
import com.nuvio.tv.LocalSidebarExpanded
import com.nuvio.tv.LocalContentFocusRequester
import com.nuvio.tv.ui.util.LocalRecompositionHighlighterEnabled
import com.nuvio.tv.ui.util.StableList
import com.nuvio.tv.ui.util.StableRef
import com.nuvio.tv.ui.util.asStable
import com.nuvio.tv.ui.util.formatHeroRuntime
import com.nuvio.tv.ui.util.recompositionHighlighter
import androidx.compose.ui.platform.LocalDensity
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

// Height of the wide card as a fraction of its width, matching the 2.5:1 shape of the mobile card.
private const val WIDE_CARD_HEIGHT_RATIO = 0.4f

private class ItemIdentitySnapshot(
    var byRow: Map<String, StableList<String>> = emptyMap()
)

internal fun findRelocatedItemIndex(
    previousIdentities: List<String>?,
    currentIdentities: List<String>,
    storedIndex: Int?
): Int? {
    if (storedIndex == null) return null
    val previousIdentity = previousIdentities?.getOrNull(storedIndex) ?: return null
    return currentIdentities.indexOf(previousIdentity).takeIf { it >= 0 }
}

@Composable
fun ModernHomeContent(
    uiState: HomeUiState,
    modernPresentation: ModernHomePresentationState = ModernHomePresentationState(),
    focusState: HomeScreenFocusState,
    // Taken as State: enrichment changes on most focus moves, and taking the values as
    // parameters recomposed all of the home content each time instead of only the hero state.
    enrichingItemId: State<String?>,
    enrichedPreviews: State<Map<String, MetaPreview>>,
    failedEnrichmentIds: State<Set<String>>,
    trailerPreviewUrls: Map<String, String> = emptyMap(),
    trailerPreviewAudioUrls: Map<String, String> = emptyMap(),
    onNavigateToDetail: (String, String, String) -> Unit,
    onContinueWatchingClick: (ContinueWatchingItem) -> Unit,
    onContinueWatchingDetails: (ContinueWatchingItem) -> Unit = { item ->
        onNavigateToDetail(item.contentId(), item.contentType(), "")
    },
    onContinueWatchingStartFromBeginning: (ContinueWatchingItem) -> Unit = {},
    onContinueWatchingPlayManually: (ContinueWatchingItem) -> Unit = {},
    showContinueWatchingManualPlayOption: Boolean = false,
    onRequestTrailerPreview: (String, String, String?, String) -> Unit,
    onLoadMoreCatalog: (String, String, String) -> Unit,
    onRemoveContinueWatching: (String, Int?, Int?, Boolean) -> Unit,
    onMarkContinueWatchingWatched: (ContinueWatchingItem) -> Unit = {},
    isCatalogItemWatched: (MetaPreview) -> Boolean = { false },
    onCatalogItemLongPress: (MetaPreview, String) -> Unit = { _, _ -> },
    onNavigateToFolderDetail: (String, String) -> Unit = { _, _ -> },
    onItemFocus: (MetaPreview) -> Unit = {},
    onSettledItemFocus: (MetaPreview) -> Unit = onItemFocus,
    onCancelPendingItemFocus: () -> Unit = {},
    onPreloadAdjacentItem: (MetaPreview) -> Unit = {},
    onSaveFocusState: (Int, Int, String?, Map<String, String>, Map<String, Int>, Map<String, String>, Int, Int) -> Unit,
    onFocusedRowKeyChanged: (String?) -> Unit = {},
    scrollToTopTrigger: Int = 0,
    onRequestLazyCatalogLoad: (String) -> Unit = {},
    onRowItemFocusedCallback: (String, Int, Boolean) -> Unit = { _, _, _ -> },
    blockLeftOnFirstExpandedItem: Boolean = false,
    artworkStartInset: Dp = 0.dp
) {
    val onRowItemFocusedPassedDown = rememberUpdatedState(onRowItemFocusedCallback)
    val sidebarExpanded = LocalSidebarExpanded.current
    val isSidebarExpanded = rememberUpdatedState(sidebarExpanded)
    val lifecycleOwner = LocalLifecycleOwner.current
    val useLandscapePosters = uiState.modernLandscapePostersEnabled
    val alwaysShowLandscapeClearlogo = uiState.alwaysShowLandscapeClearlogo
    val fullScreenBackdrop = uiState.modernHeroFullScreenBackdropEnabled
    val backgroundMode = uiState.homeBackgroundMode
    val trailerPlaybackTarget = uiState.focusedPosterBackdropTrailerPlaybackTarget
    val effectiveAutoplayEnabled =
        uiState.focusedPosterBackdropTrailerEnabled &&
            (useLandscapePosters || uiState.focusedPosterBackdropExpandEnabled)
    val landscapeExpandedCardMode =
        useLandscapePosters &&
            effectiveAutoplayEnabled &&
            trailerPlaybackTarget == FocusedPosterTrailerPlaybackTarget.EXPANDED_CARD
    val effectiveExpandEnabled =
        (uiState.focusedPosterBackdropExpandEnabled && !useLandscapePosters) ||
            landscapeExpandedCardMode
    val shouldActivateFocusedPosterFlow =
        effectiveExpandEnabled ||
            (effectiveAutoplayEnabled &&
                trailerPlaybackTarget != FocusedPosterTrailerPlaybackTarget.EXPANDED_CARD)
    val presentation = modernPresentation
    val carouselRows = presentation.rows

    val hasCollections = remember(uiState.homeRows) {
        uiState.homeRows.any { it is HomeRow.CollectionRow }
    }
    val hasCatalogs = uiState.catalogRows.isNotEmpty()
    if (hasCollections && !hasCatalogs && uiState.installedAddonsCount > 0 && uiState.isLoading) {
        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            LoadingIndicator()
        }
        return
    }

    if (carouselRows.list.isEmpty()) {
        if (uiState.heroSectionEnabled && uiState.heroItems.isNotEmpty()) {
            Box(modifier = Modifier.fillMaxSize()) {
                com.nuvio.tv.ui.components.HeroCarousel(
                    items = uiState.heroItems.asStable(),
                    showImdbRatings = uiState.homeImdbRatingsVisibility.showRatings,
                    descriptionAutoScrollEnabled = uiState.heroDescriptionAutoScrollEnabled,
                    onItemClick = { item ->
                        onNavigateToDetail(item.id, item.apiType, "")
                    },
                    onItemFocus = { item -> onItemFocus(item) }
                )
            }
        }
        return
    }

    val carouselLookups = presentation.lookups
    val rowIndexByKey = carouselLookups.rowIndexByKey
    val rowByKey = carouselLookups.rowByKey
    val rowKeyByGlobalRowIndex = carouselLookups.rowKeyByGlobalRowIndex
    val activeRowKeys = carouselLookups.activeRowKeys
    val activeCatalogItemIds = carouselLookups.activeCatalogItemIds

    val verticalScrollState = rememberHomeVerticalScrollState(
        initialFirstVisibleRowIndex = focusState.verticalScrollIndex,
        initialFirstVisibleRowOffsetPx = focusState.verticalScrollOffset
    )
    val isVerticalRowsScrollingState = remember(verticalScrollState) {
        derivedStateOf { verticalScrollState.isScrollInProgress }
    }

    val loadMoreRequestedTotals = remember { HashMap<String, Int>() }

    val focusedItemByRow = remember { HashMap<String, Int>() }
    val itemIdentitySnapshot = remember { ItemIdentitySnapshot() }
    val stableFocusedItemByRow = remember { StableRef<MutableMap<String, Int>>(focusedItemByRow) }
    val stableLoadMoreRequestedTotals = remember { StableRef<MutableMap<String, Int>>(loadMoreRequestedTotals) }
    val enrichedCardArtStore = remember {
        EnrichedCardArtStore(Snapshot.withoutReadObservation { enrichedPreviews.value })
    }
    val targetFocusStore = remember { TargetFocusStore() }
    LaunchedEffect(enrichedPreviews) {
        snapshotFlow { enrichedPreviews.value }
            .collect { map -> enrichedCardArtStore.publish(map) }
    }
    if (focusState.hasSavedFocus && focusedItemByRow.isEmpty()) {
        // Every row is saved, so restore every row, not only the one that held focus.
        val rowsByKey = carouselRows.list.associateBy { it.key }
        focusState.focusedItemKeyByRow.forEach { (rowKey, savedItemKey) ->
            if (savedItemKey.isBlank()) return@forEach
            val row = rowsByKey[rowKey] ?: return@forEach
            val itemIndex = row.items.list.indexOfFirst { it.key == savedItemKey }
            if (itemIndex >= 0) focusedItemByRow[rowKey] = itemIndex
        }
    }

    val focusHolder = remember {
        object {
            var activeRowKey: String? = null
            var activeItemIndex: Int = 0
            var lastKnownRowIndex: Int = 0
        }
    }
    val activeRowKey = remember { mutableStateOf<String?>(null) }
    val activeItemIndex = remember { mutableIntStateOf(0) }
    var initialAutoSelectedKey by remember { mutableStateOf<String?>(null) }
    val pendingRowFocusKey = remember { mutableStateOf<String?>(null) }
    val pendingRowFocusIndex = remember { mutableStateOf<Int?>(null) }
    val pendingRowFocusNonce = remember { mutableIntStateOf(0) }
    val restoredFromSavedState = remember { mutableStateOf(false) }
    val userHasNavigated = remember { mutableStateOf(false) }
    val optionsItem = remember { mutableStateOf<ContinueWatchingItem?>(null) }
    val lastFocusedContinueWatchingIndex = remember { mutableIntStateOf(-1) }
    val lastHeroNavigationAtMs = remember { mutableLongStateOf(0L) }
    val heroFocusSettleDelayMs = remember { mutableLongStateOf(MODERN_HERO_FOCUS_DEBOUNCE_MS) }
    val isFastScrolling = remember { mutableStateOf(false) }
    val isHorizontalHoldScrolling = remember { mutableStateOf(false) }
    val isRapidHorizontalNav = remember { mutableStateOf(false) }
    val settledHeroItemKey = remember { mutableStateOf<String?>(null) }
    val focusedCatalogSelection = remember { mutableStateOf<FocusedCatalogSelection?>(null) }
    var lastRequestedTrailerFocusKey by remember { mutableStateOf<String?>(null) }
    val expandedCatalogFocusKey = remember { mutableStateOf<String?>(null) }
    val focusedHeroMediaNonce = remember { mutableIntStateOf(0) }
    var endedCollectionHeroVideoPlaybackKey by remember { mutableStateOf<String?>(null) }
    var endedHeroTrailerFocusKey by remember { mutableStateOf<String?>(null) }
    val expansionInteractionNonce = remember { mutableIntStateOf(0) }

    // Improved Back navigation: when focused item is not the first in a row,
    // scroll the row to the start and focus the first item instead of opening the sidebar.
    // Disabled when the sidebar owns focus (expanded) so Back can exit the app.
    val backScrollScope = rememberCoroutineScope()
    val contentHasFocus = remember { mutableStateOf(false) }
    val fullscreenHeroTrailerPlaying = remember { mutableStateOf(false) }
    val stopHeroTrailer = remember { mutableStateOf<(() -> Unit)?>(null) }
    val shouldInterceptBack = remember {
        derivedStateOf {
            fullscreenHeroTrailerPlaying.value
        }
    }
    // The slots of the active card and of a focus request still waiting for its card.
    val currentTargetSlots = remember {
        {
            val activeKey = activeRowKey.value
            val activeSlot = if (activeKey != null) {
                TargetFocusStore.slotKey(activeKey, activeItemIndex.intValue)
            } else null
            val pendingKey = pendingRowFocusKey.value
            val pendingSlot = if (pendingKey != null) {
                TargetFocusStore.slotKey(pendingKey, pendingRowFocusIndex.value ?: 0)
            } else null
            activeSlot to pendingSlot
        }
    }
    LaunchedEffect(targetFocusStore) {
        snapshotFlow(currentTargetSlots).collect { (activeSlot, pendingSlot) ->
            targetFocusStore.updateTargets(activeSlot, pendingSlot)
        }
    }
    IsolatedReadScope {
        BackHandler(enabled = shouldInterceptBack.value) {
            if (fullscreenHeroTrailerPlaying.value) {
                stopHeroTrailer.value?.invoke()
            }
        }
    }

    LaunchedEffect(scrollToTopTrigger) {
        if (scrollToTopTrigger > 0) {
            verticalScrollState.scrollToRow(0, 0, smooth = false)
        }
    }

    val currentView = LocalView.current
    val metricsHolder = PerformanceMetricsState.getHolderForHierarchy(currentView)
    LaunchedEffect(verticalScrollState) {
        snapshotFlow { verticalScrollState.isScrollInProgress }
            .collect { scrolling ->
                metricsHolder.state?.putState("HomeScrolling", scrolling.toString())
            }
    }
    val currentEnrichingItemId by rememberUpdatedState(enrichingItemId)
    LaunchedEffect(Unit) {
        snapshotFlow { currentEnrichingItemId.value != null }
            .collect { enriching ->
                metricsHolder.state?.putState("HeroEnriching", enriching.toString())
            }
    }

    // Both effects restart when the settled selection or scroll state changes. Hosting them in their
    // own scope keeps those changes from recomposing the whole home content on every focus move.
    IsolatedReadScope {
        LaunchedEffect(
            focusedCatalogSelection.value?.focusKey,
            expansionInteractionNonce.intValue,
            shouldActivateFocusedPosterFlow,
            trailerPlaybackTarget,
            uiState.focusedPosterBackdropExpandDelaySeconds,
            verticalScrollState.isScrollInProgress,
            isHorizontalHoldScrolling.value,
            // Re-run when the sidebar takes/returns focus so a pending expand cannot
            // complete while the user is on the Home button (#2815).
            isSidebarExpanded.value
        ) {
            // Always clear first so sidebar open / selection change collapses immediately.
            expandedCatalogFocusKey.value = null
            endedHeroTrailerFocusKey = null
            if (!shouldActivateFocusedPosterFlow) return@LaunchedEffect
            if (isSidebarExpanded.value) return@LaunchedEffect
            if (verticalScrollState.isScrollInProgress || isHorizontalHoldScrolling.value) return@LaunchedEffect
            val selection = focusedCatalogSelection.value ?: return@LaunchedEffect
            if (selection.payload !is ModernPayload.Catalog) return@LaunchedEffect
            val expansionDelayMs = (uiState.focusedPosterBackdropExpandDelaySeconds.coerceAtLeast(0) * 1000L).coerceAtLeast(150L)
            delay(expansionDelayMs)
            if (!lifecycleOwner.lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED)) return@LaunchedEffect
            if (shouldActivateFocusedPosterFlow &&
                !isSidebarExpanded.value &&
                !verticalScrollState.isScrollInProgress &&
                !isHorizontalHoldScrolling.value &&
                focusedCatalogSelection.value?.focusKey == selection.focusKey
            ) {
                expandedCatalogFocusKey.value = selection.focusKey
            }
        }

        LaunchedEffect(
            focusedCatalogSelection.value?.focusKey,
            effectiveAutoplayEnabled,
            verticalScrollState.isScrollInProgress,
            isHorizontalHoldScrolling.value
        ) {
            if (!effectiveAutoplayEnabled) {
                lastRequestedTrailerFocusKey = null
                return@LaunchedEffect
            }
            if (verticalScrollState.isScrollInProgress || isHorizontalHoldScrolling.value) return@LaunchedEffect
            val selection = focusedCatalogSelection.value ?: run {
                lastRequestedTrailerFocusKey = null
                return@LaunchedEffect
            }
            val payload = selection.payload as? ModernPayload.Catalog ?: run {
                lastRequestedTrailerFocusKey = null
                return@LaunchedEffect
            }
            if (selection.focusKey == lastRequestedTrailerFocusKey) return@LaunchedEffect
            delay(MODERN_HERO_FOCUS_SETTLE_DELAY_MS)
            if (isHorizontalHoldScrolling.value || focusedCatalogSelection.value?.focusKey != selection.focusKey) return@LaunchedEffect
            onRequestTrailerPreview(
                payload.itemId,
                payload.trailerTitle,
                payload.trailerReleaseInfo,
                payload.trailerApiType
            )
            lastRequestedTrailerFocusKey = selection.focusKey
        }
    }

    val currentItemIdentitiesByRow = carouselLookups.itemIdentitiesByRow.map
    if (itemIdentitySnapshot.byRow !== currentItemIdentitiesByRow) {
        // Runs when the rows change, not when focus does: reading focusedItemByRow observably here
        // would subscribe this whole composable to every focus move.
        Snapshot.withoutReadObservation {
            var relocatedAny = false
            currentItemIdentitiesByRow.forEach { (rowKey, currentIdentities) ->
                val storedIndex = focusedItemByRow[rowKey]
                val relocatedIndex = findRelocatedItemIndex(
                    previousIdentities = itemIdentitySnapshot.byRow[rowKey]?.list,
                    currentIdentities = currentIdentities.list,
                    storedIndex = storedIndex
                )
                if (relocatedIndex != null && relocatedIndex != storedIndex) {
                    focusedItemByRow[rowKey] = relocatedIndex
                    // The hero reads its own index, synced by an effect keyed on the row size, so it
                    // would land a frame late and show whatever took the old index meanwhile.
                    if (rowKey == activeRowKey.value) {
                        focusHolder.activeItemIndex = relocatedIndex
                        activeItemIndex.intValue = relocatedIndex
                    }
                    // Focus restored on return can still be waiting for its card, as when playback
                    // returns to Home before Continue Watching moves the watched card to the front.
                    if (pendingRowFocusKey.value == rowKey && pendingRowFocusIndex.value == storedIndex) {
                        pendingRowFocusIndex.value = relocatedIndex
                        pendingRowFocusNonce.intValue++
                    }
                    relocatedAny = true
                }
            }
            // The cards are composed at their new places in this frame, but the store's flow only
            // catches up after it. Until then the store still marks the old place, and the card that
            // moved into it would take focus from the card that moved away.
            if (relocatedAny) {
                val (activeSlot, pendingSlot) = currentTargetSlots()
                targetFocusStore.updateTargets(activeSlot, pendingSlot)
            }
        }
        itemIdentitySnapshot.byRow = currentItemIdentitiesByRow
    }

    LaunchedEffect(carouselRows, focusState.hasSavedFocus) {
        loadMoreRequestedTotals.keys.retainAll(activeRowKeys)
        val staleSelection = focusedCatalogSelection.value?.let { selection ->
            when (val payload = selection.payload) {
                is ModernPayload.Catalog -> !payload.itemId.startsWith("__placeholder_") && payload.itemId !in activeCatalogItemIds.set
                is ModernPayload.CollectionFolder -> carouselRows.list.none { row ->
                    row.items.list.any { item ->
                        (item.payload as? ModernPayload.CollectionFolder)?.focusKey == selection.focusKey
                    }
                }
                is ModernPayload.ContinueWatching -> true
            }
        } ?: false
        if (staleSelection) {
            focusedCatalogSelection.value = null
            expandedCatalogFocusKey.value = null
        }
        val currentSelection = focusedCatalogSelection.value
        val currentCatalogPayload = currentSelection?.payload as? ModernPayload.Catalog
        if (currentSelection != null && currentCatalogPayload != null && currentCatalogPayload.itemId.startsWith("__placeholder_")) {
            val activeKey = focusHolder.activeRowKey
            val activeIdx = focusHolder.activeItemIndex
            val activeRow = activeKey?.let { rowByKey.map[it] }
            val realItem = activeRow?.items?.list?.getOrNull(activeIdx)
            val realPayload = realItem?.payload as? ModernPayload.Catalog
            if (realPayload != null && !realPayload.itemId.startsWith("__placeholder_")) {
                focusedCatalogSelection.value = FocusedCatalogSelection(
                    focusKey = realPayload.focusKey,
                    payload = realPayload
                )
                lastRequestedTrailerFocusKey = null
                expandedCatalogFocusKey.value = null
            }
        }

        carouselRows.list.forEach { row ->
            if (row.items.list.isNotEmpty() && row.key !in focusedItemByRow) {
                focusedItemByRow[row.key] = 0
            }
        }

        if (!restoredFromSavedState.value && focusState.hasSavedFocus) {
            val savedRowKey = focusState.focusedRowKey ?: when {
                focusState.focusedRowIndex == -1 && uiState.continueWatchingEnabled && uiState.continueWatchingItems.isNotEmpty() -> "continue_watching"
                focusState.focusedRowIndex >= 0 -> rowKeyByGlobalRowIndex.map[focusState.focusedRowIndex]
                else -> null
            }

            val resolvedRow = savedRowKey?.let { rowByKey.map[it] } ?: carouselRows.list.firstOrNull()
            if (resolvedRow != null) {
                val savedItemKey = focusState.focusedItemKeyByRow[resolvedRow.key]
                val resolvedIndex = if (savedItemKey != null) {
                    resolvedRow.items.list.indexOfFirst { it.key == savedItemKey }.coerceAtLeast(0)
                } else {
                    focusState.focusedItemIndex
                        .coerceAtLeast(0)
                        .coerceAtMost((resolvedRow.items.list.size - 1).coerceAtLeast(0))
                }

                focusHolder.activeRowKey = resolvedRow.key
                focusHolder.activeItemIndex = resolvedIndex
                focusHolder.lastKnownRowIndex = rowIndexByKey.map[resolvedRow.key] ?: focusHolder.lastKnownRowIndex
                activeRowKey.value = resolvedRow.key
                activeItemIndex.intValue = resolvedIndex
                focusedItemByRow[resolvedRow.key] = resolvedIndex
                pendingRowFocusKey.value = resolvedRow.key
                pendingRowFocusIndex.value = resolvedIndex
                pendingRowFocusNonce.intValue++
                restoredFromSavedState.value = true
                return@LaunchedEffect
            }
        }

        val hadActiveRow = focusHolder.activeRowKey != null
        val existingActive = focusHolder.activeRowKey
            ?.let { rowByKey[it] }
            ?.takeIf { it.items.list.isNotEmpty() }
        val firstRow = carouselRows.list.firstOrNull { it.items.list.isNotEmpty() }
            ?: carouselRows.list.firstOrNull()
        val recoveredAfterRemoval = hadActiveRow && existingActive == null

        val resolvedActive = when {
            !userHasNavigated.value && !focusState.hasSavedFocus -> firstRow
            existingActive != null -> existingActive
            recoveredAfterRemoval -> {
                val nearestIdx = findNearestNonEmptyRowIndexByVisibleIndices(
                    rows = carouselRows.list,
                    preferredIdx = focusHolder.lastKnownRowIndex,
                    visibleIndices = verticalScrollState.visibleRowIndices
                )
                if (nearestIdx >= 0) carouselRows.list[nearestIdx] else firstRow
            }
            else -> firstRow     // Initial state
        }

        if (resolvedActive != null) {
            val resolvedIndex = focusedItemByRow[resolvedActive.key]
                ?.coerceIn(0, (resolvedActive.items.size - 1).coerceAtLeast(0))
                ?: 0
            focusHolder.lastKnownRowIndex = rowIndexByKey.map[resolvedActive.key] ?: focusHolder.lastKnownRowIndex
            focusHolder.activeRowKey = resolvedActive.key
            focusHolder.activeItemIndex = resolvedIndex
            activeRowKey.value = resolvedActive.key
            activeItemIndex.intValue = resolvedIndex
            focusedItemByRow[resolvedActive.key] = resolvedIndex
            val resolvedItem = resolvedActive.items.getOrNull(resolvedIndex)
                ?: resolvedActive.items.firstOrNull()

            if (recoveredAfterRemoval) {
                focusedCatalogSelection.value = when (val payload = resolvedItem?.payload) {
                    is ModernPayload.Catalog -> if (!payload.itemId.startsWith("__placeholder_")) {
                        FocusedCatalogSelection(payload.focusKey, payload)
                    } else null
                    is ModernPayload.CollectionFolder -> FocusedCatalogSelection(payload.focusKey, payload)
                    else -> null
                }
            }

            if ((recoveredAfterRemoval && !isSidebarExpanded.value) ||
                (!focusState.hasSavedFocus && (!hadActiveRow || !userHasNavigated.value))
            ) {
                if (!focusState.hasSavedFocus && (!hadActiveRow || !userHasNavigated.value)) {
                    initialAutoSelectedKey = resolvedActive.key
                }
                pendingRowFocusKey.value = resolvedActive.key
                pendingRowFocusIndex.value = resolvedIndex
                pendingRowFocusNonce.intValue++
            }
        }

        if (!restoredFromSavedState.value && carouselRows.list.isNotEmpty()) {
            restoredFromSavedState.value = true
        }
    }

    LaunchedEffect(focusState.verticalScrollIndex, focusState.verticalScrollOffset) {
        val targetIndex = focusState.verticalScrollIndex
        val targetOffset = focusState.verticalScrollOffset
        if (verticalScrollState.firstVisibleRowIndex == targetIndex &&
            verticalScrollState.firstVisibleRowOffsetPx == targetOffset
        ) {
            return@LaunchedEffect
        }
        if (targetIndex > 0 || targetOffset > 0) {
            verticalScrollState.scrollToRow(targetIndex, targetOffset, smooth = false)
        }
    }

    // These derive from each other inside the derivations instead of through remember keys, so
    // nothing here reads them during composition of this whole function. The focused row and item
    // change on every D-pad press, and reading them here used to recompose all of the home content.
    val activeRowState = remember(carouselRows, rowByKey) {
        derivedStateOf {
            val activeKey = activeRowKey.value
            if (activeKey == null) null
            else rowByKey[activeKey]
        }
    }
    val clampedActiveItemIndexState = remember(activeRowState) {
        derivedStateOf {
            activeRowState.value?.let { row ->
                activeItemIndex.intValue.coerceIn(0, (row.items.size - 1).coerceAtLeast(0))
            } ?: 0
        }
    }
    val activeHeroItemKeyState = remember(activeRowState, clampedActiveItemIndexState) {
        derivedStateOf {
            val row = activeRowState.value ?: return@derivedStateOf null
            row.items.getOrNull(clampedActiveItemIndexState.value)?.key ?: row.items.firstOrNull()?.key
        }
    }

    // Detect rapid horizontal navigation (holding DPAD left/right).
    // Activates only when two successive item changes occur within the SAME row within 300ms
    // (evaluated in onRowItemFocused using the previous navigation timestamp before overwriting it).
    val rapidNavSettleTrigger = remember { mutableIntStateOf(0) }
    val onRapidHorizontalNavChangeLambda = remember {
        { rapid: Boolean ->
            if (rapid) {
                isRapidHorizontalNav.value = true
                rapidNavSettleTrigger.intValue += 1
            } else if (isRapidHorizontalNav.value) {
                isRapidHorizontalNav.value = false
            }
        }
    }
    // Written from the scope below the same way rememberUpdatedState would be, for the dispose save.
    val latestActiveRowHolder = remember { mutableStateOf<HeroCarouselRow?>(null) }

    IsolatedReadScope {
        val activeRow = activeRowState.value

        LaunchedEffect(activeRow?.key, activeRow?.items?.size) {
            val row = activeRow ?: return@LaunchedEffect
            val savedIdx = focusedItemByRow[row.key] ?: 0
            val clampedIndex = savedIdx.coerceIn(0, (row.items.size - 1).coerceAtLeast(0))
            if (focusHolder.activeItemIndex != clampedIndex) {
                focusHolder.activeItemIndex = clampedIndex
                activeItemIndex.intValue = clampedIndex
            }
            focusedItemByRow[row.key] = clampedIndex
        }

        if (isRapidHorizontalNav.value) {
            LaunchedEffect(rapidNavSettleTrigger.intValue) {
                delay(heroFocusSettleDelayMs.longValue)
                isRapidHorizontalNav.value = false
            }
        }

        val currentHeroFocusKey = activeHeroItemKeyState.value
        val latestOnHeroItemFocus by rememberUpdatedState(onSettledItemFocus)
        val latestOnCancelPendingItemFocus by rememberUpdatedState(onCancelPendingItemFocus)
        LaunchedEffect(currentHeroFocusKey, isHorizontalHoldScrolling.value) {
            if (isHorizontalHoldScrolling.value) {
                latestOnCancelPendingItemFocus()
                return@LaunchedEffect
            }
            if (currentHeroFocusKey == null) return@LaunchedEffect
            val currentSettled = settledHeroItemKey.value
            if (currentSettled == null || currentSettled.contains("__placeholder_")) {
                // First real poster on cold start shows immediately without a settle delay.
                settledHeroItemKey.value = currentHeroFocusKey
                return@LaunchedEffect
            }
            if (currentHeroFocusKey == currentSettled) return@LaunchedEffect
            latestOnCancelPendingItemFocus()
            delay(MODERN_HERO_FOCUS_SETTLE_DELAY_MS)
            if (!isHorizontalHoldScrolling.value) {
                settledHeroItemKey.value = currentHeroFocusKey
            }
        }

        // Fire TMDB / external meta / detail prefetch only after the hero item settles.
        val settledKey = settledHeroItemKey.value
        LaunchedEffect(settledKey) {
            if (settledKey == null || settledKey.contains("__placeholder_") || isHorizontalHoldScrolling.value) return@LaunchedEffect
            val row = activeRowState.value ?: return@LaunchedEffect
            val settledItem = row.items.list.firstOrNull { it.key == settledKey } ?: return@LaunchedEffect
            settledItem.metaPreview?.let { latestOnHeroItemFocus(it) }
        }

        latestActiveRowHolder.value = activeRow
    }

    val latestCarouselRows by rememberUpdatedState(carouselRows)
    val latestVerticalScrollState by rememberUpdatedState(verticalScrollState)
    val latestRowIndexByKey = rememberUpdatedState(rowIndexByKey)
    val latestSavedScrollAnchors by rememberUpdatedState(focusState.catalogRowScrollAnchors)
    DisposableEffect(Unit) {
        onDispose {
            val row = latestActiveRowHolder.value
            val focusedRowKey = row?.key
            // Only save focus state if home screen actually had focus (focusedRowKey is not null)
            // This prevents saving invalid state like row -1 when sidebar was open
            if (focusedRowKey == null) {
                // Home screen didn't have focus, don't overwrite the saved state
                return@onDispose
            }
            
            val focusedRowIndex = latestRowIndexByKey.value.map[focusedRowKey] ?: -1
            val focusedItemIndex = activeItemIndex.intValue
            
            val focusedItemKeyByRow = latestCarouselRows
                .associate { rowState ->
                    val focusedIdx = focusedItemByRow[rowState.key] ?: 0
                    val itemKey = rowState.items.list.getOrNull(focusedIdx)?.key ?: ""
                    rowState.key to itemKey
                }

            val catalogRowScrollStates = latestCarouselRows
                .associate { rowState ->
                    rowState.key to (focusedItemByRow[rowState.key] ?: 0)
                }

            val liveRowKeys = latestCarouselRows.map { it.key }.toSet()
            val catalogRowScrollAnchors = latestSavedScrollAnchors.filterKeys { it in liveRowKeys } +
                latestCarouselRows.mapNotNull { rowState ->
                    val idx = focusedItemByRow[rowState.key] ?: return@mapNotNull null
                    val anchorKey = rowState.items.list.getOrNull(idx)?.key ?: return@mapNotNull null
                    rowState.key to anchorKey
                }.toMap()

            onSaveFocusState(
                latestVerticalScrollState.firstVisibleRowIndex,
                latestVerticalScrollState.firstVisibleRowOffsetPx,
                focusedRowKey,
                focusedItemKeyByRow,
                catalogRowScrollStates,
                catalogRowScrollAnchors,
                focusedRowIndex,
                focusedItemIndex
            )
        }
    }

    val portraitBaseWidth = uiState.posterCardWidthDp.dp
    val portraitBaseHeight = uiState.posterCardHeightDp.dp
    val portraitModernPosterScale = 1.08f
    val landscapeModernPosterScale = 1.34f
    val portraitCatalogCardWidth = portraitBaseWidth * 0.84f * portraitModernPosterScale
    val portraitCatalogCardHeight = portraitBaseHeight * 0.84f * portraitModernPosterScale
    val landscapeCatalogCardWidth = portraitBaseWidth * 1.24f * landscapeModernPosterScale
    val landscapeCatalogCardHeight = landscapeCatalogCardWidth / 1.77f
    // Poster style reuses the portrait catalog dimensions so its artwork matches the catalogs below it.
    val continueWatchingStyle = uiState.continueWatchingCardStyle
    val continueWatchingScale = 1.34f
    val continueWatchingCardWidth = when (continueWatchingStyle) {
        ContinueWatchingCardStyle.POSTER -> portraitCatalogCardWidth
        // Wide still scales with the poster width setting so it matches the rest of the row.
        ContinueWatchingCardStyle.WIDE -> portraitBaseWidth * 2.1f
        ContinueWatchingCardStyle.CARD -> portraitBaseWidth * 1.24f * continueWatchingScale
    }
    val continueWatchingCardHeight = when (continueWatchingStyle) {
        ContinueWatchingCardStyle.POSTER -> portraitCatalogCardHeight
        ContinueWatchingCardStyle.WIDE -> continueWatchingCardWidth * WIDE_CARD_HEIGHT_RATIO
        ContinueWatchingCardStyle.CARD -> continueWatchingCardWidth / 1.77f
    }

    val localConfiguration = LocalConfiguration.current
    val screenWidth = localConfiguration.screenWidthDp.dp
    val screenHeight = localConfiguration.screenHeightDp.dp

    val backgroundTrailerController = LocalBackgroundTrailerController.current
    val imageViewport = remember {
        HomeStartCalm.begin()
        HomePosterViewport()
    }
    val rootBackgroundColor = NuvioTheme.colors.Background
    Box(
        modifier = Modifier
            .fillMaxSize()
            .drawBehind {
                if (backgroundMode == BackgroundMode.NORMAL && backgroundTrailerController?.isRenderingFor(HOME_HERO_TRAILER_OWNER) != true) drawRect(rootBackgroundColor)
            }
    ) {
            val posterCardCornerRadius = remember(uiState.posterCardCornerRadiusDp) { uiState.posterCardCornerRadiusDp.dp }
            val rowHorizontalPadding = 52.dp

            val activeCarouselItemState = remember(carouselRows, rowByKey) {
                derivedStateOf {
                    val activeKey = activeRowKey.value
                    val row = if (activeKey == null) null
                    else rowByKey[activeKey]
                    
                    val index = activeItemIndex.intValue
                    val clampedIdx = row?.let {
                        index.coerceIn(0, (it.items.size - 1).coerceAtLeast(0))
                    } ?: 0
                    row?.items?.getOrNull(clampedIdx)
                }
            }

            val resolvedHeroState = remember(activeCarouselItemState, enrichedPreviews, enrichingItemId, uiState.heroEnrichmentEnabled, uiState.homeImdbRatingsVisibility, failedEnrichmentIds) {
                derivedStateOf {
                    val activeCarouselItem = activeCarouselItemState.value
                    val activeItemId = activeCarouselItem?.metaPreview?.id
                    val enrichingId = enrichingItemId.value
                    val enrichmentActive = enrichingId != null && enrichingId == activeItemId

                    val enrichedItem = activeItemId?.let { enrichedPreviews.value[it] }
                    val enrichedHero = if (enrichedItem != null) {
                        HeroPreview(
                            title = enrichedItem.name,
                            logo = enrichedItem.logo,
                            description = enrichedItem.description,
                            contentTypeText = activeCarouselItem?.heroPreview?.contentTypeText,
                            isSeries = isSeriesType(enrichedItem.apiType),
                            yearText = extractYearText(enrichedItem.type, enrichedItem.releaseInfo, enrichedItem.released)
                                ?: activeCarouselItem?.heroPreview?.yearText,
                            runtimeText = formatHeroRuntime(enrichedItem.runtime)
                                ?: activeCarouselItem?.heroPreview?.runtimeText,
                            imdbText = enrichedItem.imdbRating
                                ?.let { String.format(java.util.Locale.US, "%.1f", it) },
                            ageRatingText = enrichedItem.ageRating,
                            statusText = enrichedItem.status,
                            countryText = enrichedItem.country,
                            languageText = enrichedItem.language?.uppercase(),
                            genres = enrichedItem.genres.take(3).asStable(),
                            poster = enrichedItem.poster,
                            backdrop = enrichedItem.backdropUrl,
                            imageUrl = activeCarouselItem?.heroPreview?.imageUrl,
                            mdbListRatings = enrichedItem.mdbListRatings,
                            mdbListRatingOrder = enrichedItem.mdbListRatingOrder,
                            frozenBackdropUrl = activeCarouselItem?.heroPreview?.frozenBackdropUrl,
                            frozenLogoUrl = activeCarouselItem?.heroPreview?.frozenLogoUrl
                        )
                    } else null

                    val resolvedHero = when {
                        activeCarouselItem == null -> null
                        enrichmentActive -> activeCarouselItem.heroPreview
                        enrichedHero != null -> enrichedHero
                        else -> activeCarouselItem.heroPreview
                    }
                    
                    // Only use the real enrichmentActive flag from the ViewModel.
                    // Additionally, if enrichment is enabled but no enriched data exists yet
                    // for this item, treat as pending to avoid showing un-enriched addon data.
                    // Exception: if enrichment already failed for this item, show addon data.
                    // Also treat as pending when activeCarouselItem is null (row not yet resolved).
                    val heroEnrichmentEnabled = uiState.heroEnrichmentEnabled
                    val enrichmentFailed = activeItemId != null && activeItemId in failedEnrichmentIds.value
                    val effectiveEnrichmentActive = activeCarouselItem == null || enrichmentActive ||
                        (enrichedHero == null && activeItemId != null && heroEnrichmentEnabled && !enrichmentFailed)
                    
                    val activeRowKeyVal = activeRowKey.value
                    val activeRow = activeRowKeyVal?.let { rowByKey[it] }
                    val activeRowFallbackBackdrop = activeRow?.items?.list?.firstNotNullOfOrNull { item ->
                        item.heroPreview.backdrop?.takeIf { it.isNotBlank() }
                    }
                    
                    val heroBackdrop = firstNonBlank(
                        resolvedHero?.backdrop,
                        resolvedHero?.imageUrl,
                        resolvedHero?.poster,
                        activeRowFallbackBackdrop
                    )
                    
                    Triple(heroBackdrop, resolvedHero, effectiveEnrichmentActive)
                }
            }

            val expandedFocusedSelectionState = remember {
                derivedStateOf {
                    focusedCatalogSelection.value
                        ?.takeIf { it.focusKey == expandedCatalogFocusKey.value }
                        ?.takeIf { it.payload is ModernPayload.Catalog }
                }
            }

            val heroTrailerUrlsState = remember(trailerPreviewUrls, trailerPreviewAudioUrls) {
                derivedStateOf {
                    val expandedFocusedSelection = expandedFocusedSelectionState.value
                        ?.takeIf { it.focusKey != endedHeroTrailerFocusKey }
                    val itemId = (expandedFocusedSelection?.payload as? ModernPayload.Catalog)?.itemId
                    val url = itemId?.let { trailerPreviewUrls[it] }
                    val audioUrl = itemId?.let { trailerPreviewAudioUrls[it] }
                    url to audioUrl
                }
            }
            // Derived so that this composable only recomposes when the collection video actually
            // changes. Reading focusedCatalogSelection directly here recomposed all of the home
            // content each time a catalog card settled focus, where both values stay null.
            val collectionHeroVideoUrlState = remember {
                derivedStateOf {
                    (focusedCatalogSelection.value?.payload as? ModernPayload.CollectionFolder)?.heroVideoUrl
                }
            }
            val collectionHeroVideoPlaybackKeyState = remember {
                derivedStateOf {
                    val focusKey = focusedCatalogSelection.value?.focusKey
                    val url = collectionHeroVideoUrlState.value?.takeIf { it.isNotBlank() }
                    if (focusKey != null && url != null) "$focusKey::${focusedHeroMediaNonce.intValue}::$url" else null
                }
            }
            val isScrollStoppedState = remember(verticalScrollState) {
                derivedStateOf { !verticalScrollState.isScrollInProgress }
            }
            val shouldPlayCatalogHeroTrailerState = remember(
                isScrollStoppedState,
                effectiveAutoplayEnabled,
                trailerPlaybackTarget,
                heroTrailerUrlsState,
                isSidebarExpanded,
                isRapidHorizontalNav
            ) {
                derivedStateOf {
                    isScrollStoppedState.value &&
                        effectiveAutoplayEnabled &&
                        !isSidebarExpanded.value &&
                        !isRapidHorizontalNav.value &&
                        trailerPlaybackTarget != FocusedPosterTrailerPlaybackTarget.EXPANDED_CARD &&
                        !heroTrailerUrlsState.value.first.isNullOrBlank()
                }
            }
            val shouldPlayCollectionHeroVideoState = remember(
                isScrollStoppedState,
                collectionHeroVideoUrlState,
                collectionHeroVideoPlaybackKeyState,
                endedCollectionHeroVideoPlaybackKey,
                isSidebarExpanded
            ) {
                derivedStateOf {
                    val collectionUrl = collectionHeroVideoUrlState.value
                    val collectionPlaybackKey = collectionHeroVideoPlaybackKeyState.value
                    isScrollStoppedState.value &&
                        !isSidebarExpanded.value &&
                        !collectionUrl.isNullOrBlank() &&
                        collectionPlaybackKey != null &&
                        endedCollectionHeroVideoPlaybackKey != collectionPlaybackKey
                }
            }
            val heroMediaDataState = remember(shouldPlayCollectionHeroVideoState, collectionHeroVideoUrlState, heroTrailerUrlsState, collectionHeroVideoPlaybackKeyState) {
                derivedStateOf {
                    val shouldPlayCollectionHeroVideo = shouldPlayCollectionHeroVideoState.value
                    val (heroTrailerUrl, heroTrailerAudioUrl) = heroTrailerUrlsState.value
                    val url = if (shouldPlayCollectionHeroVideo) collectionHeroVideoUrlState.value else heroTrailerUrl
                    val audioUrl = if (shouldPlayCollectionHeroVideo) null else heroTrailerAudioUrl
                    val playbackKey = if (shouldPlayCollectionHeroVideo) collectionHeroVideoPlaybackKeyState.value else heroTrailerUrl
                    Triple(url, audioUrl, playbackKey)
                }
            }
            val shouldPlayHeroTrailerState = remember(shouldPlayCatalogHeroTrailerState, shouldPlayCollectionHeroVideoState) {
                derivedStateOf { shouldPlayCatalogHeroTrailerState.value || shouldPlayCollectionHeroVideoState.value }
            }
            val heroMediaMutedState = remember(uiState.focusedPosterBackdropTrailerMuted) {
                derivedStateOf { uiState.focusedPosterBackdropTrailerMuted }
            }
            var heroTrailerFirstFrameRendered by remember { mutableStateOf(false) }
            IsolatedReadScope {
                LaunchedEffect(heroMediaDataState.value.third) {
                    heroTrailerFirstFrameRendered = false
                }
            }

            val liveHeroSceneState = remember(
                activeCarouselItemState,
                resolvedHeroState,
                shouldPlayHeroTrailerState,
                heroMediaDataState,
                heroMediaMutedState,
                fullScreenBackdrop
            ) {
                derivedStateOf {
                    val (heroBackdrop, resolvedHero, enrichmentActive) = resolvedHeroState.value
                    val (heroMediaUrl, heroMediaAudioUrl, heroMediaPlaybackKey) = heroMediaDataState.value
                    val preview = if (enrichmentActive) null else resolvedHero
                    ModernHeroSceneState(
                        heroBackdrop = heroBackdrop,
                        preview = preview,
                        enrichmentActive = enrichmentActive,
                        shouldPlayTrailer = shouldPlayHeroTrailerState.value,
                        trailerFirstFrameRendered = heroTrailerFirstFrameRendered,
                        trailerUrl = heroMediaUrl,
                        trailerAudioUrl = heroMediaAudioUrl,
                        trailerPlaybackKey = heroMediaPlaybackKey,
                        trailerMuted = heroMediaMutedState.value,
                        fullScreenBackdrop = fullScreenBackdrop,
                        previewFinal = activeCarouselItemState.value?.payload is ModernPayload.CollectionFolder
                    )
                }
            }
            val stableHeroRef = remember { arrayOfNulls<ModernHeroSceneState>(1) }
            val latestLiveHeroSceneState = rememberUpdatedState(liveHeroSceneState)
            val latestActiveHeroItemKeyState = rememberUpdatedState(activeHeroItemKeyState)

            val heroSceneStateLambda = remember {
                {
                    val currentLive = latestLiveHeroSceneState.value.value
                    val isScrolling = latestVerticalScrollState.isScrollInProgress
                    val isSettling = isHeroFocusSettling(
                        activeKey = latestActiveHeroItemKeyState.value.value,
                        settledKey = settledHeroItemKey.value
                    )
                    val holdStableDuringEnrichment =
                        currentLive.enrichmentActive && stableHeroRef[0] != null
                    val isRapidNav = isRapidHorizontalNav.value || isHorizontalHoldScrolling.value || isSettling || holdStableDuringEnrichment
                    stableHeroRef[0] = nextStableHeroSceneState(
                        currentLive = currentLive,
                        stable = stableHeroRef[0],
                        isScrolling = isScrolling,
                        isRapidNav = isRapidNav
                    )
                    resolveHeroSceneState(
                        currentLive = currentLive,
                        stable = stableHeroRef[0],
                        isScrolling = isScrolling,
                        isRapidNav = isRapidNav
                    )
                }
            }

            val isFullScreenState = remember {
                derivedStateOf { latestLiveHeroSceneState.value.value.fullScreenBackdrop }
            }
            val isFullScreenLambda = remember {
                { isFullScreenState.value }
            }

            val localDensity = LocalDensity.current
            val singleRowEnabled = uiState.modernSingleRowEnabled
            val rowsViewportHeightFraction = if (useLandscapePosters) 0.49f else 0.52f
            val activeCatalogHeight: Dp = if (useLandscapePosters) landscapeCatalogCardHeight else portraitCatalogCardHeight
            val rowTitleLineHeight = MaterialTheme.typography.titleMedium.lineHeight
            val rowTitleHeight = remember(rowTitleLineHeight, localDensity) {
                with(localDensity) {
                    runCatching { rowTitleLineHeight.toDp() }
                        .getOrDefault(NuvioTheme.spacing.xl)
                }
            }
            val rowLabelHeight = remember(uiState.posterLabelsEnabled, localDensity) {
                if (uiState.posterLabelsEnabled) {
                    (26f * localDensity.fontScale.coerceIn(1f, 1.4f)).dp
                } else {
                    0.dp
                }
            }
            val hasContinueWatchingRow = remember(carouselRows) {
                carouselRows.list.any {
                    it.key == MODERN_CONTINUE_WATCHING_ROW_KEY || it.key == MODERN_UPCOMING_ROW_KEY
                }
            }
            val rowsViewportHeight = remember(
                screenHeight,
                rowsViewportHeightFraction,
                singleRowEnabled,
                rowTitleHeight,
                activeCatalogHeight,
                continueWatchingCardHeight,
                hasContinueWatchingRow,
                rowLabelHeight
            ) {
                modernRowsViewportHeight(
                    screenHeight = screenHeight,
                    defaultFraction = rowsViewportHeightFraction,
                    singleRowEnabled = singleRowEnabled,
                    rowTitleHeight = rowTitleHeight,
                    catalogCardHeight = activeCatalogHeight,
                    continueWatchingCardHeight = continueWatchingCardHeight,
                    hasContinueWatchingRow = hasContinueWatchingRow,
                    labelHeight = rowLabelHeight
                )
            }
            val heroBackdropHeight = remember(screenHeight, rowsViewportHeight, rowTitleHeight) { (screenHeight - rowsViewportHeight + rowTitleHeight + 14.dp).coerceAtMost(screenHeight) }
            val contentFocusRequester = LocalContentFocusRequester.current
            val heroMediaWidthPx = remember(screenWidth, localDensity, fullScreenBackdrop) {
                with(localDensity) {
                    if (fullScreenBackdrop) screenWidth.roundToPx()
                    else (screenWidth * MODERN_HERO_MEDIA_WIDTH_FRACTION).roundToPx()
                }.coerceAtLeast(1)
            }
            val heroMediaHeightPx = remember(heroBackdropHeight, screenHeight, localDensity, fullScreenBackdrop) {
                with(localDensity) {
                    if (fullScreenBackdrop) screenHeight.roundToPx()
                    else heroBackdropHeight.roundToPx()
                }.coerceAtLeast(1)
            }

            val heroMediaModifier = remember(heroBackdropHeight, screenHeight, fullScreenBackdrop) {
                if (fullScreenBackdrop) {
                    Modifier.align(Alignment.TopStart).fillMaxWidth().height(screenHeight)
                } else {
                    Modifier.align(Alignment.TopEnd).offset(x = NuvioTheme.spacing.huge).fillMaxWidth(MODERN_HERO_MEDIA_WIDTH_FRACTION).height(heroBackdropHeight)
                }
            }

            val isRtl = LocalLayoutDirection.current == LayoutDirection.Rtl
            val artworkSpec = remember(backgroundMode, fullScreenBackdrop, screenWidth, screenHeight, heroBackdropHeight, artworkStartInset, isRtl) {
                heroArtworkSpec(
                    mode = backgroundMode,
                    fullScreen = fullScreenBackdrop,
                    screenWidth = screenWidth,
                    screenHeight = screenHeight,
                    backdropHeight = heroBackdropHeight,
                    startInset = artworkStartInset,
                    isRtl = isRtl
                )
            }

            val onTrailerEndedLambda = remember(shouldPlayCollectionHeroVideoState, collectionHeroVideoPlaybackKeyState) {
                {
                    val playbackKey = collectionHeroVideoPlaybackKeyState.value
                    if (shouldPlayCollectionHeroVideoState.value && playbackKey != null) {
                        endedCollectionHeroVideoPlaybackKey = playbackKey
                    } else {
                        endedHeroTrailerFocusKey = expandedCatalogFocusKey.value
                    }
                }
            }
            val onFirstFrameRenderedLambda = remember { { heroTrailerFirstFrameRendered = true } }
            val isHeroTrailerPlayingFullscreenState = remember(
                fullScreenBackdrop,
                shouldPlayCatalogHeroTrailerState,
                shouldPlayCollectionHeroVideoState
            ) {
                derivedStateOf {
                    fullScreenBackdrop &&
                        (shouldPlayCatalogHeroTrailerState.value || shouldPlayCollectionHeroVideoState.value) &&
                        heroTrailerFirstFrameRendered
                }
            }
            LaunchedEffect(isHeroTrailerPlayingFullscreenState) {
                androidx.compose.runtime.snapshotFlow { isHeroTrailerPlayingFullscreenState.value }.collect { playing ->
                    fullscreenHeroTrailerPlaying.value = playing
                }
            }
            androidx.compose.runtime.SideEffect {
                stopHeroTrailer.value = onTrailerEndedLambda
            }

            ModernHeroSection(
                heroSceneState = heroSceneStateLambda,
                isFullScreen = isFullScreenLambda,
                heroMediaWidthPx = heroMediaWidthPx,
                heroMediaHeightPx = heroMediaHeightPx,
                modifier = heroMediaModifier,
                onTrailerEnded = onTrailerEndedLambda,
                onFirstFrameRendered = onFirstFrameRenderedLambda,
                imageViewport = imageViewport,
                artworkSpec = artworkSpec,
                artworkStartInset = artworkStartInset
            )


            val heroMetadataBottomPadding = remember(
                screenHeight,
                rowsViewportHeightFraction,
                rowsViewportHeight
            ) {
                modernHeroMetadataBottomPadding(
                    screenHeight = screenHeight,
                    defaultFraction = rowsViewportHeightFraction,
                    rowsViewportHeight = rowsViewportHeight,
                    spacingAboveRows = NuvioTheme.spacing.lg
                )
            }
            val heroMetadataModifier = remember(rowHorizontalPadding, heroMetadataBottomPadding) {
                Modifier
                    .align(Alignment.BottomStart)
                    .padding(
                        start = rowHorizontalPadding,
                        end = NuvioTheme.spacing.xxxl,
                        bottom = heroMetadataBottomPadding
                    )
                    .fillMaxWidth(MODERN_HERO_TEXT_WIDTH_FRACTION)
            }

            HeroTitleBlock(
                previewProvider = {
                    val state = heroSceneStateLambda()
                    if (state.enrichmentActive) null
                    else state.preview
                },
                enrichmentActive = {
                    heroSceneStateLambda().enrichmentActive
                },
                portraitMode = !useLandscapePosters,
                showImdbRatings = uiState.homeImdbRatingsVisibility.showRatings,
                mdbListShowOnHero = uiState.mdbListShowOnHero,
                mdbListRatingOrder = uiState.mdbListRatingOrder,
                descriptionAutoScrollEnabled = uiState.heroDescriptionAutoScrollEnabled,
                imageViewport = imageViewport,
                modifier = heroMetadataModifier
            )

            val latestOnFocusedRowKeyChanged by rememberUpdatedState(onFocusedRowKeyChanged)
            val latestRowIndexByKey = rememberUpdatedState(rowIndexByKey)
            val onActiveRowKeyChangeLambda = remember {
                { key: String? ->
                    key?.let { latestRowIndexByKey.value.map[it] }?.let { idx ->
                        focusHolder.lastKnownRowIndex = idx
                    }
                    focusHolder.activeRowKey = key
                    activeRowKey.value = key
                    // saveFocusState only runs on dispose, which a system Home press never
                    // triggers, so report the focused row as it changes instead.
                    latestOnFocusedRowKeyChanged(key)
                }
            }
            val onActiveItemIndexChangeLambda = remember { { index: Int -> focusHolder.activeItemIndex = index; activeItemIndex.intValue = index } }
            val onLastHeroNavigationAtMsChangeLambda = remember { { ms: Long -> lastHeroNavigationAtMs.longValue = ms } }
            val onHeroFocusSettleDelayChangeLambda = remember { { delay: Long -> heroFocusSettleDelayMs.longValue = delay } }
            val onLastFocusedContinueWatchingIndexChangeLambda = remember { { index: Int -> lastFocusedContinueWatchingIndex.intValue = index } }
            val onFocusedCatalogSelectionChangeLambda = remember { { selection: FocusedCatalogSelection? -> focusedCatalogSelection.value = selection } }
            val onFocusedHeroMediaNonceChangeLambda = remember { { nonce: Int -> focusedHeroMediaNonce.intValue = nonce } }
            val onExpansionInteractionNonceChangeLambda = remember { { nonce: Int -> expansionInteractionNonce.intValue = nonce } }
            val onFastScrollingChangedLambda = remember { { scrolling: Boolean -> isFastScrolling.value = scrolling } }
            val latestCancelPendingFocusForHold = rememberUpdatedState(onCancelPendingItemFocus)
            val onHorizontalHoldChangedLambda = remember {
                { holding: Boolean ->
                    if (isHorizontalHoldScrolling.value != holding) {
                        isHorizontalHoldScrolling.value = holding
                        if (holding) {
                            latestCancelPendingFocusForHold.value()
                        }
                    }
                }
            }
            val onExpandedCatalogFocusKeyChangeLambda = remember { { key: String? -> expandedCatalogFocusKey.value = key } }
            val onBackdropInteractionLambda = remember { { expansionInteractionNonce.intValue++; Unit } }
            val onContinueWatchingOptionsLambda = remember { { item: ContinueWatchingItem -> optionsItem.value = item } }
            val onPendingRowFocusClearedLambda = remember {
                {
                    pendingRowFocusKey.value = null
                    pendingRowFocusIndex.value = null
                }
            }
            val onRowItemFocusedInternalLambda = remember(onRowItemFocusedPassedDown) {
                { rowKey: String, index: Int, isCw: Boolean ->
                    onRowItemFocusedPassedDown.value.invoke(rowKey, index, isCw)
                }
            }
            val stableExpandedTrailerPreviewUrl = remember(heroTrailerUrlsState) { { heroTrailerUrlsState.value.first } }
            val stableExpandedTrailerPreviewAudioUrl = remember(heroTrailerUrlsState) { { heroTrailerUrlsState.value.second } }
            val stableEnrichedPreviews = remember(enrichedPreviews) { derivedStateOf { enrichedPreviews.value.asStable() } }
            val stableTrailerPreviewUrls = remember(trailerPreviewUrls) { trailerPreviewUrls.asStable() }
            val stableTrailerPreviewAudioUrls = remember(trailerPreviewAudioUrls) { trailerPreviewAudioUrls.asStable() }

            val stableOnRequestLazyCatalogLoad = remember(onRequestLazyCatalogLoad) {
                { catalogKey: String -> onRequestLazyCatalogLoad(catalogKey) }
            }
            val stableOnItemFocus = remember(onItemFocus) { { item: MetaPreview -> onItemFocus(item) } }
            val stableOnPreloadAdjacentItem = remember(onPreloadAdjacentItem) { { item: MetaPreview -> onPreloadAdjacentItem(item) } }
            val onUserNavigatedLambda = remember { { userHasNavigated.value = true } }

            // [CUSTOM-HOOK: M05-LEANBACK] Use FastModernHomeRowsList (keeps upstream ModernHomeRowsList 0-diff)
            FastModernHomeRowsList(
                carouselRows = carouselRows,
                verticalScrollState = verticalScrollState,
                focusedItemByRow = stableFocusedItemByRow,
                loadMoreRequestedTotals = stableLoadMoreRequestedTotals,
                focusState = focusState,
                activeRowKey = activeRowKey,
                activeItemIndex = activeItemIndex,
                isFastScrolling = isFastScrolling,
                onFastScrollingChanged = onFastScrollingChangedLambda,
                isHorizontalHoldScrolling = isHorizontalHoldScrolling,
                onHorizontalHoldChanged = onHorizontalHoldChangedLambda,
                contentFocusRequester = contentFocusRequester,
                rowsViewportHeight = rowsViewportHeight,
                singleRowMode = singleRowEnabled,
                catalogBottomPadding = NuvioTheme.spacing.none,
                onRowItemFocusedInternal = onRowItemFocusedInternalLambda,
                onNavigateToDetail = onNavigateToDetail,
                onNavigateToFolderDetail = onNavigateToFolderDetail,
                onLoadMoreCatalog = onLoadMoreCatalog,
                onContinueWatchingClick = onContinueWatchingClick,
                onContinueWatchingOptions = onContinueWatchingOptionsLambda,
                onRequestLazyCatalogLoad = stableOnRequestLazyCatalogLoad,
                onBackdropInteraction = onBackdropInteractionLambda,
                onItemFocus = stableOnItemFocus,
                onPreloadAdjacentItem = stableOnPreloadAdjacentItem,
                onExpandedCatalogFocusKeyChange = onExpandedCatalogFocusKeyChangeLambda,
                isCatalogItemWatched = isCatalogItemWatched,
                onCatalogItemLongPress = onCatalogItemLongPress,
                enrichedPreviews = stableEnrichedPreviews,
                trailerPreviewUrls = stableTrailerPreviewUrls,
                trailerPreviewAudioUrls = stableTrailerPreviewAudioUrls,
                useLandscapePosters = useLandscapePosters,
                alwaysShowLandscapeClearlogo = alwaysShowLandscapeClearlogo,
                showLabels = uiState.posterLabelsEnabled,
                posterCardCornerRadius = posterCardCornerRadius,
                focusedPosterBackdropTrailerMuted = uiState.focusedPosterBackdropTrailerMuted,
                effectiveExpandEnabled = effectiveExpandEnabled,
                effectiveAutoplayEnabled = effectiveAutoplayEnabled,
                trailerPlaybackTarget = trailerPlaybackTarget,
                expandedCatalogFocusKey = expandedCatalogFocusKey,
                expandedTrailerPreviewUrl = stableExpandedTrailerPreviewUrl,
                expandedTrailerPreviewAudioUrl = stableExpandedTrailerPreviewAudioUrl,
                portraitCatalogCardWidth = portraitCatalogCardWidth,
                portraitCatalogCardHeight = portraitCatalogCardHeight,
                landscapeCatalogCardWidth = landscapeCatalogCardWidth,
                landscapeCatalogCardHeight = landscapeCatalogCardHeight,
                continueWatchingCardWidth = continueWatchingCardWidth,
                continueWatchingCardHeight = continueWatchingCardHeight,
                blurUnwatchedEpisodes = uiState.blurUnwatchedEpisodes,
                useEpisodeThumbnails = uiState.useEpisodeThumbnailsInCw,
                continueWatchingCardStyle = continueWatchingStyle,
                continueWatchingCornerRadius = uiState.posterCardCornerRadiusDp.dp,
                pendingRowFocusKey = pendingRowFocusKey,
                pendingRowFocusIndex = pendingRowFocusIndex,
                pendingRowFocusNonce = pendingRowFocusNonce,
                onPendingRowFocusCleared = onPendingRowFocusClearedLambda,
                onActiveRowKeyChange = onActiveRowKeyChangeLambda,
                onActiveItemIndexChange = onActiveItemIndexChangeLambda,
                lastHeroNavigationAtMs = lastHeroNavigationAtMs,
                onLastHeroNavigationAtMsChange = onLastHeroNavigationAtMsChangeLambda,
                onHeroFocusSettleDelayChange = onHeroFocusSettleDelayChangeLambda,
                lastFocusedContinueWatchingIndex = lastFocusedContinueWatchingIndex,
                onLastFocusedContinueWatchingIndexChange = onLastFocusedContinueWatchingIndexChangeLambda,
                focusedCatalogSelection = focusedCatalogSelection,
                onFocusedCatalogSelectionChange = onFocusedCatalogSelectionChangeLambda,
                focusedHeroMediaNonce = focusedHeroMediaNonce,
                onFocusedHeroMediaNonceChange = onFocusedHeroMediaNonceChangeLambda,
                onExpansionInteractionNonceChange = onExpansionInteractionNonceChangeLambda,
                blockLeftOnFirstExpandedItem = blockLeftOnFirstExpandedItem,
                onUserNavigated = onUserNavigatedLambda,
                imageViewport = imageViewport,
                isVerticalRowsScrollingState = isVerticalRowsScrollingState,
                modifier = Modifier
                    .align(Alignment.BottomStart)
                    .then(if (artworkSpec == null) Modifier else Modifier.clipBesideSidebar(artworkStartInset))
                    .onFocusChanged { contentHasFocus.value = it.hasFocus }
            )
    }

    val selectedOptionsItem = optionsItem.value
    if (selectedOptionsItem != null) {
        ContinueWatchingOptionsDialog(
            item = selectedOptionsItem,
            onDismiss = { optionsItem.value = null },
            onRemove = {
                val targetIndex = if (uiState.continueWatchingItems.size <= 1) null
                else (lastFocusedContinueWatchingIndex.intValue).coerceAtMost(uiState.continueWatchingItems.size - 2).coerceAtLeast(0)
                pendingRowFocusKey.value = if (targetIndex != null) "continue_watching" else null
                pendingRowFocusIndex.value = targetIndex
                pendingRowFocusNonce.intValue++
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
                val targetIndex = if (uiState.continueWatchingItems.size <= 1) null
                else lastFocusedContinueWatchingIndex.intValue.coerceAtMost(uiState.continueWatchingItems.lastIndex)
                pendingRowFocusKey.value = if (targetIndex != null) "continue_watching" else null
                pendingRowFocusIndex.value = targetIndex
                pendingRowFocusNonce.intValue++
                onMarkContinueWatchingWatched(selectedOptionsItem)
                optionsItem.value = null
            }
        )
    }
}
@Composable
private fun ModernHeroSection(
    heroSceneState: () -> ModernHeroSceneState,
    isFullScreen: () -> Boolean,
    heroMediaWidthPx: Int,
    heroMediaHeightPx: Int,
    modifier: Modifier,
    onTrailerEnded: () -> Unit,
    onFirstFrameRendered: () -> Unit,
    imageViewport: HomePosterViewport? = null,
    artworkSpec: ArtworkBackgroundSpec?,
    artworkStartInset: Dp
) {
    val highlighterEnabled = LocalRecompositionHighlighterEnabled.current
    val bgColor = NuvioTheme.colors.Background
    ModernHeroScene(
        state = heroSceneState,
        isFullScreen = isFullScreen,
        bgColor = bgColor,
        modifier = modifier.then(if (highlighterEnabled) Modifier.recompositionHighlighter() else Modifier),
        requestWidthPx = heroMediaWidthPx,
        requestHeightPx = heroMediaHeightPx,
        onTrailerEnded = onTrailerEnded,
        onFirstFrameRendered = onFirstFrameRendered,
        imageViewport = imageViewport,
        artworkSpec = artworkSpec,
        artworkStartInset = artworkStartInset
    )
}

/**
 * Runs [content] in its own recompose scope. Snapshot state read inside it recomposes only this
 * block when it changes, instead of the composable that calls it. ModernHomeContent is large, and
 * several of its effects key on focus state that changes on every D-pad press.
 */
@Composable
private fun IsolatedReadScope(content: @Composable () -> Unit) {
    content()
}
