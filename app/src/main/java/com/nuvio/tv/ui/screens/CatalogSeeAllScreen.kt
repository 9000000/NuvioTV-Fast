@file:OptIn(ExperimentalTvMaterial3Api::class)

package com.nuvio.tv.ui.screens

import com.nuvio.tv.ui.leanback.LeanbackNativeGrid
import com.nuvio.tv.ui.leanback.computeAdaptiveGridColumns
import com.nuvio.tv.ui.leanback.model.LeanbackCardItem
import com.nuvio.tv.domain.model.catalogRowLegacyKey
import com.nuvio.tv.ui.theme.NuvioTheme

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.GridView
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshots.Snapshot
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.tv.material3.ExperimentalTvMaterial3Api
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.Text
import com.nuvio.tv.R
import com.nuvio.tv.ui.components.EmptyScreenState
import com.nuvio.tv.ui.components.LoadingIndicator
import com.nuvio.tv.ui.components.PosterCardDefaults
import com.nuvio.tv.ui.components.PosterCardStyle
import com.nuvio.tv.ui.screens.detail.requestFocusAfterFrames
import com.nuvio.tv.ui.screens.home.HomeEvent
import com.nuvio.tv.ui.screens.home.HomeViewModel
import com.nuvio.tv.ui.screens.search.SearchEvent
import com.nuvio.tv.ui.screens.search.SearchViewModel
import com.nuvio.tv.domain.model.MetaPreview
import com.nuvio.tv.domain.model.legacyKey
import com.nuvio.tv.domain.model.stableKey
import kotlin.math.roundToInt

/** Stable focus key for a catalog poster (survives list reloads; not a grid index). */
private fun catalogItemFocusKey(item: MetaPreview): String = "${item.apiType}:${item.id}"

@Composable
fun CatalogSeeAllScreen(
    catalogId: String,
    addonId: String,
    type: String,
    searchViewModel: SearchViewModel? = null,
    serverCatalog: ServerCatalogViewModel? = null,
    viewModel: HomeViewModel = hiltViewModel(),
    posterOptionsViewModel: com.nuvio.tv.ui.components.posteroptions.PosterOptionsViewModel = hiltViewModel(),
    onNavigateToDetail: (String, String, String) -> Unit,
    onBackPress: () -> Unit
) {
    val posterOptionsController = searchViewModel?.posterOptions ?: posterOptionsViewModel.controller
    val uiState by viewModel.uiState.collectAsState()
    val fullCatalogRows by viewModel.fullCatalogRows.collectAsState()
    val posterCardStyle = remember(uiState.posterCardWidthDp, uiState.posterCardCornerRadiusDp) {
        val computedHeightDp = (uiState.posterCardWidthDp * 1.5f).roundToInt()
        PosterCardStyle(
            width = uiState.posterCardWidthDp.dp,
            height = computedHeightDp.dp,
            cornerRadius = uiState.posterCardCornerRadiusDp.dp,
            focusedBorderWidth = PosterCardDefaults.Style.focusedBorderWidth,
            focusedScale = PosterCardDefaults.Style.focusedScale
        )
    }

    BackHandler { onBackPress() }

    val isSearchMode = searchViewModel != null
    val catalogKey = catalogRowLegacyKey(addonId, type, catalogId)

    // In search mode, get the catalog row from SearchViewModel's existing results.
    // Otherwise fall back to HomeViewModel's fullCatalogRows (home screen catalogs).
    val searchUiState = searchViewModel?.uiState?.collectAsState()
    val searchWatchedMovieIds = searchViewModel?.watchedMovieIds?.collectAsState()
    val searchWatchedSeriesIds = searchViewModel?.watchedSeriesIds?.collectAsState()
    val searchCatalogRows = searchUiState?.value?.catalogRows
    val searchCatalogRow = remember(searchCatalogRows, catalogKey) {
        searchCatalogRows?.find { it.legacyKey() == catalogKey }
    }
    val homeCatalogRow = remember(fullCatalogRows, catalogKey) {
        fullCatalogRows.find { it.legacyKey() == catalogKey }
    }
    val serverRow = serverCatalog?.row?.collectAsState()
    val serverFailed = serverCatalog?.failed?.collectAsState()
    val catalogRow = when {
        serverCatalog != null -> serverRow?.value
        isSearchMode -> searchCatalogRow
        else -> homeCatalogRow
    }

    LaunchedEffect(catalogKey, isSearchMode, catalogRow != null) {
        if (!isSearchMode && serverCatalog == null && catalogRow == null) {
            viewModel.requestLazyCatalogLoad(catalogKey)
        }
    }

    // Persist the focused catalog item by stable id (not grid index) so return-from-Details
    // can re-focus the same poster even if the row reloads or the first cell steals focus.
    var focusedItemKey by rememberSaveable(catalogKey) { mutableStateOf<String?>(null) }
    var restoreFocusNonce by rememberSaveable(catalogKey) { mutableStateOf(0) }
    val lifecycleOwner = LocalLifecycleOwner.current

    // Only resolve the saved key on initial load or return-from-Details resume,
    // avoiding list scans and recomposition on every D-pad focus move.
    val focusedItemIndex = remember(restoreFocusNonce, catalogRow?.items) {
        val items = catalogRow?.items.orEmpty()
        if (items.isEmpty()) return@remember 0
        val key = Snapshot.withoutReadObservation { focusedItemKey }
        if (key.isNullOrBlank()) return@remember 0
        items.indexOfFirst { catalogItemFocusKey(it) == key }.takeIf { it >= 0 } ?: 0
    }

    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME && !focusedItemKey.isNullOrBlank()) {
                restoreFocusNonce += 1
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
        }
    }
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(vertical = NuvioTheme.spacing.xl)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = NuvioTheme.spacing.xxxl),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = catalogRow?.catalogName ?: stringResource(R.string.catalog_see_all_title_fallback),
                style = MaterialTheme.typography.headlineLarge,
                color = NuvioTheme.colors.TextPrimary
            )
        }

        if (uiState.catalogAddonNameEnabled) {
            catalogRow?.addonName?.let { addonName ->
                Text(
                    modifier = Modifier.padding(horizontal = NuvioTheme.spacing.xxxl),
                    text = stringResource(R.string.catalog_see_all_from, addonName),
                    style = MaterialTheme.typography.bodyMedium,
                    color = NuvioTheme.colors.TextSecondary
                )
            }
        }

        Spacer(modifier = Modifier.height(NuvioTheme.spacing.xl))

        val hasItems = catalogRow?.items?.isNotEmpty() == true
        val isCatalogLoading = if (catalogRow == null) serverFailed?.value != true else catalogRow.isLoading

        if (hasItems && catalogRow != null) {
            val isLandscape = com.nuvio.tv.ui.components.LocalLandscapePosterMode.current
            val effectiveWidth = if (isLandscape) 260.dp else posterCardStyle.width
            val effectiveHeight = if (isLandscape) 146.dp else posterCardStyle.height
            val watchedSeriesIds = searchWatchedSeriesIds?.value
            val watchedMovieIds = searchWatchedMovieIds?.value

            val leanbackItems = remember(
                catalogRow.items,
                isSearchMode,
                isLandscape,
                uiState.movieWatchedStatus,
                watchedSeriesIds,
                watchedMovieIds
            ) {
                catalogRow.items.mapIndexed { index, item ->
                    val isWatched = if (isSearchMode) {
                        val isSeries = item.apiType.equals("series", ignoreCase = true) || item.apiType.equals("tv", ignoreCase = true)
                        if (isSeries) item.id in (watchedSeriesIds ?: emptySet())
                        else item.id in (watchedMovieIds ?: emptySet())
                    } else {
                        uiState.movieWatchedStatus[com.nuvio.tv.ui.screens.home.homeItemStatusKey(item.id, item.apiType)] == true
                    }
                    LeanbackCardItem.Poster(
                        key = "${catalogRow.stableKey()}_${item.id}_$index",
                        title = item.name,
                        imageUrl = if (isLandscape) (item.landscapePoster ?: item.backdropUrl ?: item.poster) else (item.poster ?: item.backdropUrl),
                        fallbackImageUrl = item.rawPosterUrl,
                        isLandscape = isLandscape,
                        isWatched = isWatched,
                        payload = item
                    )
                }
            }

            BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
                val horizontalPadding = NuvioTheme.spacing.xxxl + NuvioTheme.spacing.xl
                val horizontalSpacing = NuvioTheme.spacing.md
                val numCols = computeAdaptiveGridColumns(
                    availableWidth = maxWidth - horizontalPadding,
                    cardWidth = effectiveWidth,
                    horizontalSpacing = horizontalSpacing
                )
                LeanbackNativeGrid(
                    gridKey = "see_all_${catalogRow.stableKey()}",
                    items = leanbackItems,
                    numColumns = numCols,
                    cardWidth = effectiveWidth,
                    cardHeight = effectiveHeight,
                    cornerRadius = posterCardStyle.cornerRadius,
                    showLabels = uiState.posterLabelsEnabled,
                    animationsEnabled = NuvioTheme.animationsEnabled,
                    paddingValues = PaddingValues(
                        start = NuvioTheme.spacing.xxxl,
                        end = NuvioTheme.spacing.xl,
                        top = NuvioTheme.spacing.md,
                        bottom = NuvioTheme.spacing.xxl
                    ),
                    horizontalSpacing = horizontalSpacing,
                    verticalSpacing = NuvioTheme.spacing.lg,
                    onItemFocused = { _, cardItem ->
                        val item = cardItem.payload as? MetaPreview ?: return@LeanbackNativeGrid
                        focusedItemKey = catalogItemFocusKey(item)
                    },
                    onItemClick = { cardItem ->
                        val item = cardItem.payload as? MetaPreview ?: return@LeanbackNativeGrid
                        focusedItemKey = catalogItemFocusKey(item)
                        onNavigateToDetail(item.id, item.apiType, catalogRow.addonBaseUrl)
                    },
                    onItemLongClick = { cardItem ->
                        val item = cardItem.payload as? MetaPreview ?: return@LeanbackNativeGrid
                        focusedItemKey = catalogItemFocusKey(item)
                        posterOptionsController.show(item, catalogRow.addonBaseUrl)
                    },
                    onLoadMore = {
                        val row = catalogRow
                        if (row.hasMore && !row.isLoading) {
                            if (serverCatalog != null) {
                                serverCatalog.loadMore()
                            } else if (isSearchMode) {
                                searchViewModel.onEvent(SearchEvent.LoadMoreCatalog(row.catalogId, row.addonId, row.apiType))
                            } else {
                                viewModel.onEvent(HomeEvent.OnLoadMoreCatalog(row.catalogId, row.addonId, row.apiType))
                            }
                        }
                    },
                    initialFocusPosition = focusedItemIndex,
                    restoreFocusNonce = restoreFocusNonce
                )
            }
        } else if (isCatalogLoading) {
            Box(
                modifier = Modifier.fillMaxSize(),
                contentAlignment = Alignment.Center
            ) {
                LoadingIndicator()
            }
        } else {
            EmptyScreenState(
                title = stringResource(R.string.catalog_see_all_empty_title),
                subtitle = stringResource(R.string.catalog_see_all_empty_subtitle),
                icon = Icons.Default.GridView
            )
        }

        val posterOptionsState by posterOptionsController.state.collectAsState()
        com.nuvio.tv.ui.components.posteroptions.PosterOptionsHost(
            state = posterOptionsState,
            controller = posterOptionsController,
            onNavigateToDetail = { id, type2, addonBaseUrl ->
                onNavigateToDetail(id, type2, addonBaseUrl)
            }
        )
    }
}
