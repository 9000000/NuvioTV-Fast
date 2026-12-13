package com.nuvio.tv.ui.screens.search

import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.unit.dp
import com.nuvio.tv.LocalOpenSidebar
import com.nuvio.tv.domain.model.MetaPreview
import com.nuvio.tv.ui.components.LocalLandscapePosterMode
import com.nuvio.tv.ui.components.PosterCardStyle
import com.nuvio.tv.ui.leanback.LeanbackNativeGrid
import com.nuvio.tv.ui.leanback.computeAdaptiveGridColumns
import com.nuvio.tv.ui.leanback.model.LeanbackCardItem
import com.nuvio.tv.ui.theme.NuvioTheme

/**
 * Isolated Leanback native grid implementation for [DiscoverGrid], keeping upstream
 * Compose grid code intact inside [SearchDiscoverSection.kt].
 */
@Composable
internal fun LeanbackDiscoverGrid(
    items: List<MetaPreview>,
    posterCardStyle: PosterCardStyle,
    watchedMovieIds: Set<String>,
    watchedSeriesIds: Set<String>,
    focusResults: Boolean,
    firstItemFocusRequester: FocusRequester,
    focusedItemIndex: Int,
    shouldRestoreFocusedItem: Boolean,
    onRestoreFocusedItemHandled: () -> Unit,
    onItemFocused: (Int) -> Unit,
    canLoadMore: Boolean,
    isLoadingMore: Boolean,
    onLoadMore: () -> Unit,
    onItemClick: (Int, MetaPreview) -> Unit,
    onItemLongPress: (MetaPreview) -> Unit = {},
    filterKey: String = "",
    filterFocusRequester: FocusRequester? = null
) {
    val openSidebar = LocalOpenSidebar.current
    val globalLandscape = LocalLandscapePosterMode.current
    val effectiveWidth = if (globalLandscape) 260.dp else posterCardStyle.width
    val effectiveHeight = if (globalLandscape) 146.dp else (posterCardStyle.width * 1.5f)

    val leanbackItems = remember(items, globalLandscape, watchedMovieIds, watchedSeriesIds) {
        items.mapIndexed { index, item ->
            val isSeries = item.apiType.equals("series", ignoreCase = true) || item.apiType.equals("tv", ignoreCase = true)
            val isWatched = if (isSeries) item.id in watchedSeriesIds else item.id in watchedMovieIds
            LeanbackCardItem.Poster(
                key = item.id.ifEmpty { "discover_${filterKey}_$index" },
                title = item.name,
                imageUrl = if (globalLandscape) (item.landscapePoster ?: item.backdropUrl ?: item.poster) else (item.poster ?: item.backdropUrl),
                fallbackImageUrl = item.rawPosterUrl,
                isLandscape = globalLandscape,
                isWatched = isWatched,
                payload = Pair(index, item)
            )
        }
    }

    val initialPos = when {
        shouldRestoreFocusedItem && focusedItemIndex in items.indices -> focusedItemIndex
        focusResults && items.isNotEmpty() -> 0
        else -> focusedItemIndex.coerceIn(0, (items.size - 1).coerceAtLeast(0))
    }

    LaunchedEffect(shouldRestoreFocusedItem) {
        if (shouldRestoreFocusedItem) {
            onRestoreFocusedItemHandled()
        }
    }

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val horizontalSpacing = 10.dp
        val numCols = computeAdaptiveGridColumns(
            availableWidth = maxWidth - (NuvioTheme.spacing.xxxl * 2),
            cardWidth = effectiveWidth,
            horizontalSpacing = horizontalSpacing
        )
        LeanbackNativeGrid(
            modifier = Modifier.focusRequester(firstItemFocusRequester),
            gridKey = "discover_grid_$filterKey",
            items = leanbackItems,
            numColumns = numCols,
            cardWidth = effectiveWidth,
            cardHeight = effectiveHeight,
            cornerRadius = posterCardStyle.cornerRadius,
            showLabels = true,
            animationsEnabled = NuvioTheme.animationsEnabled,
            paddingValues = PaddingValues(
                start = NuvioTheme.spacing.xxxl,
                end = NuvioTheme.spacing.xxxl,
                top = NuvioTheme.spacing.md,
                bottom = NuvioTheme.spacing.xxl
            ),
            horizontalSpacing = horizontalSpacing,
            verticalSpacing = NuvioTheme.spacing.lg,
            initialFocusPosition = initialPos,
            requestInitialFocus = focusResults || shouldRestoreFocusedItem,
            onItemFocused = { _, cardItem ->
                val pair = cardItem.payload as? Pair<*, *> ?: return@LeanbackNativeGrid
                val index = pair.first as? Int ?: return@LeanbackNativeGrid
                onItemFocused(index)
            },
            onItemClick = { cardItem ->
                val pair = cardItem.payload as? Pair<*, *> ?: return@LeanbackNativeGrid
                val index = pair.first as? Int ?: return@LeanbackNativeGrid
                val item = pair.second as? MetaPreview ?: return@LeanbackNativeGrid
                onItemClick(index, item)
            },
            onItemLongClick = { cardItem ->
                val pair = cardItem.payload as? Pair<*, *> ?: return@LeanbackNativeGrid
                val item = pair.second as? MetaPreview ?: return@LeanbackNativeGrid
                onItemLongPress(item)
            },
            onLoadMore = {
                if (canLoadMore && !isLoadingMore) {
                    onLoadMore()
                }
            },
            onNavigateUpOnFirstRow = {
                filterFocusRequester?.let {
                    runCatching { it.requestFocus() }.isSuccess
                } ?: false
            },
            onNavigateLeftOnFirstColumn = {
                if (openSidebar != null) {
                    openSidebar()
                    true
                } else {
                    false
                }
            }
        )
    }
}
