package com.nuvio.tv.ui.screens.collection

import com.nuvio.tv.ui.leanback.LeanbackNativeGrid
import com.nuvio.tv.ui.leanback.computeAdaptiveGridColumns
import com.nuvio.tv.ui.leanback.model.LeanbackCardItem

import com.nuvio.tv.ui.theme.NuvioTheme

import android.view.KeyEvent as AndroidKeyEvent
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListPrefetchStrategy
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.focusRestorer
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.type
import com.nuvio.tv.ui.util.contentTextDirection
import com.nuvio.tv.ui.util.dpadVerticalFastScroll
import com.nuvio.tv.ui.util.localizedContentType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.runtime.withFrameNanos
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.tv.material3.ExperimentalTvMaterial3Api
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.Tab
import androidx.tv.material3.TabRow
import androidx.tv.material3.Text
import coil3.compose.AsyncImage
import com.nuvio.tv.domain.model.FolderViewMode
import com.nuvio.tv.domain.model.HomeLayout
import com.nuvio.tv.ui.components.CatalogRowSection
import com.nuvio.tv.ui.components.LoadingIndicator
import com.nuvio.tv.R
import androidx.compose.ui.res.stringResource
import com.nuvio.tv.ui.components.PosterCardDefaults
import com.nuvio.tv.ui.components.PosterCardStyle
import com.nuvio.tv.ui.components.LocalLandscapePosterMode
import com.nuvio.tv.ui.screens.home.ClassicFocusArtwork
import com.nuvio.tv.ui.screens.home.ClassicFocusGradientBackdrop
import com.nuvio.tv.ui.screens.home.ClassicHomeContent
import com.nuvio.tv.ui.screens.home.toClassicFocusArtwork
import com.nuvio.tv.ui.screens.home.ContinueWatchingItem
import com.nuvio.tv.ui.screens.home.HeroBackdropState
import com.nuvio.tv.ui.screens.home.HomeScreenFocusState
import com.nuvio.tv.ui.screens.home.key
import com.nuvio.tv.domain.model.MetaPreview
import com.nuvio.tv.core.player.LocalBackgroundTrailerController
import com.nuvio.tv.ui.screens.home.ModernHomeContent
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

private const val LEANBACK_FOLDER_LOADING_INDICATOR_DELAY_MS = 500L

@OptIn(ExperimentalTvMaterial3Api::class, androidx.compose.ui.ExperimentalComposeUiApi::class)
@Composable
internal fun LeanbackFolderDetailScreen(
    viewModel: FolderDetailViewModel = hiltViewModel(),
    onNavigateToDetail: (String, String, String) -> Unit,
    onBack: () -> Unit
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val rowsFocusState by viewModel.rowsFocusState.collectAsStateWithLifecycle()
    val followLayoutFocusState by viewModel.followLayoutFocusState.collectAsStateWithLifecycle()
    val tabFocusStates by viewModel.tabFocusStates.collectAsStateWithLifecycle()
    val folder = uiState.folder

    if (uiState.isLoading) {
        LeanbackFolderLoadingIndicator()
        return
    }

    if (folder == null) {
        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            Text(stringResource(R.string.folder_detail_not_found), color = NuvioTheme.colors.TextSecondary)
        }
        return
    }

    val homeState = uiState.followLayoutHomeState
    val isContentReady = uiState.viewMode != FolderViewMode.FOLLOW_LAYOUT ||
        (homeState != null && !(homeState.isLoading && homeState.catalogRows.isEmpty()))
    if (isContentReady) {
        val backgroundColor = NuvioTheme.colors.Background
        val backgroundTrailerController = LocalBackgroundTrailerController.current
        Box(
            modifier = Modifier
                .fillMaxSize()
                .drawBehind {
                    if (backgroundTrailerController?.activeRequest == null) drawRect(backgroundColor)
                }
        )
    }

    val isItemWatched: (MetaPreview) -> Boolean = remember(uiState.movieWatchedStatus) {
        { item -> uiState.movieWatchedStatus[com.nuvio.tv.ui.screens.home.homeItemStatusKey(item.id, item.apiType)] == true }
    }

    // Kept as State down to ModernHomeContent, like ModernHomeRoute: reading the values here would
    // recompose the whole folder screen on every enrichment update.
    val enrichingItemId = viewModel.enrichingItemId.collectAsStateWithLifecycle()
    val enrichedPreviews = viewModel.enrichedPreviews.collectAsStateWithLifecycle()
    val failedEnrichmentIds = viewModel.failedEnrichmentIds.collectAsStateWithLifecycle()
    val trailerPreviewUrls by viewModel.trailerPreviewUrls.collectAsStateWithLifecycle()
    val trailerPreviewAudioUrls by viewModel.trailerPreviewAudioUrls.collectAsStateWithLifecycle()
    val scrollToTopTrigger by viewModel.scrollToTopTrigger.collectAsStateWithLifecycle()
    val onNavigateToDetailWithTrailer = remember(onNavigateToDetail, viewModel) {
        { itemId: String, itemType: String, addonBaseUrl: String ->
            viewModel.beginTrailerHandoff(itemId)
            onNavigateToDetail(itemId, itemType, addonBaseUrl)
        }
    }

    if (uiState.viewMode == FolderViewMode.FOLLOW_LAYOUT) {
        FollowLayoutContent(
            uiState = uiState,
            focusState = followLayoutFocusState,
            tabFocusState = tabFocusStates[uiState.selectedTabIndex] ?: FolderDetailGridFocusState(),
            enrichingItemId = enrichingItemId,
            enrichedPreviews = enrichedPreviews,
            failedEnrichmentIds = failedEnrichmentIds,
            onNavigateToDetail = onNavigateToDetailWithTrailer,
            onLoadMoreCatalog = viewModel::loadMoreForCatalog,
            onSelectTab = viewModel::selectTab,
            onLoadMoreForSelectedTab = { viewModel.loadMoreItems(viewModel.uiState.value.selectedTabIndex) },
            onSaveFocusState = { vi, vo, rk, ikm, m, ma, ri, ii ->
                viewModel.saveFollowLayoutFocusState(vi, vo, rk, ikm, m, ma, ri, ii)
            },
            onSaveTabFocusState = { verticalIndex, verticalOffset, focusedItemKey ->
                viewModel.saveTabFocusState(
                    tabIndex = uiState.selectedTabIndex,
                    verticalScrollIndex = verticalIndex,
                    verticalScrollOffset = verticalOffset,
                    focusedItemKey = focusedItemKey
                )
            },
            onItemFocus = viewModel::onItemFocused,
            onPreloadAdjacentItem = viewModel::preloadAdjacentItem,
            onCatalogItemLongPress = { item, addonBaseUrl ->
                viewModel.posterOptions.show(item, addonBaseUrl)
            },
            trailerPreviewUrls = trailerPreviewUrls,
            trailerPreviewAudioUrls = trailerPreviewAudioUrls,
            onRequestTrailerPreview = viewModel::requestTrailerPreview,
            onFocusedRowKeyChanged = viewModel::onFocusedRowChanged,
            scrollToTopTrigger = scrollToTopTrigger
        )
    } else {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(top = NuvioTheme.spacing.xl)
        ) {
            when (uiState.viewMode) {
                FolderViewMode.TABBED_GRID -> TabbedGridContent(
                    uiState = uiState,
                    folder = folder,
                    tabFocusState = tabFocusStates[uiState.selectedTabIndex] ?: FolderDetailGridFocusState(),
                    onSelectTab = viewModel::selectTab,
                    onNavigateToDetail = onNavigateToDetail,
                    isItemWatched = isItemWatched,
                    onLoadMore = { viewModel.loadMoreItems(uiState.selectedTabIndex) },
                    onSaveFocusState = { verticalIndex, verticalOffset, focusedItemKey ->
                        viewModel.saveTabFocusState(
                            tabIndex = uiState.selectedTabIndex,
                            verticalScrollIndex = verticalIndex,
                            verticalScrollOffset = verticalOffset,
                            focusedItemKey = focusedItemKey
                        )
                    },
                    onItemLongPress = { item, addonBaseUrl ->
                        viewModel.posterOptions.show(item, addonBaseUrl)
                    },
                    scrollToTopTrigger = scrollToTopTrigger
                )
                FolderViewMode.ROWS -> {
                    FolderHeader(folder = folder)
                    RowsContent(
                        uiState = uiState,
                        focusState = rowsFocusState,
                        onNavigateToDetail = onNavigateToDetail,
                        isItemWatched = isItemWatched,
                        onLoadMoreCatalog = viewModel::loadMoreForCatalog,
                        onSaveFocusState = { vi, vo, rk, ikm, m, ma, ri, ii ->
                            viewModel.saveRowsFocusState(vi, vo, rk, ikm, m, ma, ri, ii)
                        },
                        onItemFocus = viewModel::onItemFocused,
                        onItemLongPress = { item, addonBaseUrl ->
                            viewModel.posterOptions.show(item, addonBaseUrl)
                        },
                        scrollToTopTrigger = scrollToTopTrigger
                    )
                }
                FolderViewMode.FOLLOW_LAYOUT -> {} // handled above
            }
        }
    }

    val posterOptionsState by viewModel.posterOptions.state.collectAsStateWithLifecycle()
    com.nuvio.tv.ui.components.posteroptions.PosterOptionsHost(
        state = posterOptionsState,
        controller = viewModel.posterOptions,
        onNavigateToDetail = { id, type, addonBaseUrl ->
            onNavigateToDetail(id, type, addonBaseUrl)
        }
    )
}

@Composable
private fun LeanbackFolderLoadingIndicator() {
    var visible by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) {
        delay(LEANBACK_FOLDER_LOADING_INDICATOR_DELAY_MS)
        visible = true
    }
    if (visible) {
        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            LoadingIndicator()
        }
    }
}

@Composable
private fun FolderHeader(folder: com.nuvio.tv.domain.model.CollectionFolder) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = NuvioTheme.spacing.xxxl, vertical = NuvioTheme.spacing.sm),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(NuvioTheme.spacing.lg)
    ) {
        if (!folder.coverImageUrl.isNullOrBlank()) {
            val iconWidth: androidx.compose.ui.unit.Dp
            val iconHeight: androidx.compose.ui.unit.Dp
            when (folder.tileShape) {
                com.nuvio.tv.domain.model.PosterShape.POSTER -> { iconWidth = NuvioTheme.spacing.xxl; iconHeight = NuvioTheme.spacing.xxxl }
                com.nuvio.tv.domain.model.PosterShape.LANDSCAPE -> { iconWidth = 64.dp; iconHeight = 36.dp }
                com.nuvio.tv.domain.model.PosterShape.SQUARE -> { iconWidth = NuvioTheme.spacing.xxxl; iconHeight = NuvioTheme.spacing.xxxl }
            }
            AsyncImage(
                model = folder.coverImageUrl,
                contentDescription = null,
                modifier = Modifier
                    .width(iconWidth)
                    .height(iconHeight)
                    .clip(RoundedCornerShape(NuvioTheme.radii.sm)),
                contentScale = ContentScale.FillBounds
            )
        } else if (!folder.coverEmoji.isNullOrBlank()) {
            Text(
                text = folder.coverEmoji,
                style = MaterialTheme.typography.headlineLarge
            )
        }
        Text(
            text = folder.title,
            style = MaterialTheme.typography.headlineMedium.copy(
                textDirection = folder.title.contentTextDirection()
            ),
            color = NuvioTheme.colors.TextPrimary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@OptIn(ExperimentalTvMaterial3Api::class, androidx.compose.ui.ExperimentalComposeUiApi::class)
@Composable
private fun TabbedGridContent(
    uiState: FolderDetailUiState,
    folder: com.nuvio.tv.domain.model.CollectionFolder,
    tabFocusState: FolderDetailGridFocusState,
    onSelectTab: (Int) -> Unit,
    onNavigateToDetail: (String, String, String) -> Unit,
    onSaveFocusState: (Int, Int, String?) -> Unit,
    onLoadMore: () -> Unit = {},
    isItemWatched: (MetaPreview) -> Boolean = { false },
    onItemLongPress: (MetaPreview, String) -> Unit = { _, _ -> },
    scrollToTopTrigger: Int = 0
) {
    val tabFocusRequesters = remember(uiState.tabs.size) { uiState.tabs.indices.map { FocusRequester() } }
    var gridHasFocus by remember { mutableStateOf(false) }
    var tabBarHasFocus by remember { mutableStateOf(false) }
    var gridScrollToTopTrigger by remember { mutableIntStateOf(0) }
    var activeGridView by remember { mutableStateOf<com.nuvio.tv.ui.leanback.container.InteropVerticalGridView?>(null) }
    var activeGridFocusedIndex by remember(uiState.selectedTabIndex) { mutableIntStateOf(0) }
    val animationsEnabled = NuvioTheme.animationsEnabled

    LaunchedEffect(scrollToTopTrigger) {
        if (scrollToTopTrigger > 0) {
            gridScrollToTopTrigger++
        }
    }

    LaunchedEffect(uiState.tabs.size, tabFocusState.hasSavedFocus) {
        if (uiState.tabs.size > 1 && !tabFocusState.hasSavedFocus && !gridHasFocus) {
            repeat(2) { androidx.compose.runtime.withFrameNanos { } }
            val targetIdx = uiState.selectedTabIndex.coerceIn(0, uiState.tabs.lastIndex)
            runCatching { tabFocusRequesters.getOrNull(targetIdx)?.requestFocus() }
        }
    }

    // Grid Back: focus on grid -> move focus to active tab (grid stays scrolled).
    BackHandler(enabled = gridHasFocus && uiState.tabs.size > 1) {
        tabFocusRequesters.getOrNull(uiState.selectedTabIndex)?.let { runCatching { it.requestFocus() } }
    }

    // Single-tab Grid Back: scroll back to the top item before exiting the folder.
    BackHandler(enabled = gridHasFocus && uiState.tabs.size <= 1 && activeGridFocusedIndex > 0) {
        gridScrollToTopTrigger++
    }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = NuvioTheme.spacing.xxxl, end = NuvioTheme.spacing.xxxl, top = NuvioTheme.spacing.sm, bottom = NuvioTheme.spacing.sm),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(NuvioTheme.spacing.md)
    ) {
        if (!folder.coverImageUrl.isNullOrBlank()) {
            val iconWidth: androidx.compose.ui.unit.Dp
            val iconHeight: androidx.compose.ui.unit.Dp
            when (folder.tileShape) {
                com.nuvio.tv.domain.model.PosterShape.POSTER -> { iconWidth = NuvioTheme.spacing.xxl; iconHeight = NuvioTheme.spacing.xxxl }
                com.nuvio.tv.domain.model.PosterShape.LANDSCAPE -> { iconWidth = 64.dp; iconHeight = 36.dp }
                com.nuvio.tv.domain.model.PosterShape.SQUARE -> { iconWidth = NuvioTheme.spacing.xxxl; iconHeight = NuvioTheme.spacing.xxxl }
            }
            AsyncImage(
                model = folder.coverImageUrl,
                contentDescription = null,
                modifier = Modifier
                    .width(iconWidth)
                    .height(iconHeight)
                    .clip(RoundedCornerShape(NuvioTheme.radii.sm)),
                contentScale = ContentScale.FillBounds
            )
        } else if (!folder.coverEmoji.isNullOrBlank()) {
            Text(
                text = folder.coverEmoji,
                style = MaterialTheme.typography.headlineLarge
            )
        }
        Text(
            text = folder.title,
            style = MaterialTheme.typography.headlineMedium.copy(
                textDirection = folder.title.contentTextDirection()
            ),
            color = NuvioTheme.colors.TextPrimary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.widthIn(max = 300.dp)
        )

        if (uiState.tabs.size > 1) {
            TabRow(
                selectedTabIndex = uiState.selectedTabIndex,
                modifier = Modifier
                    .onFocusChanged { tabBarHasFocus = it.hasFocus }
                    .onPreviewKeyEvent { event ->
                        val native = event.nativeKeyEvent
                        if (native.action == AndroidKeyEvent.ACTION_DOWN &&
                            native.keyCode == AndroidKeyEvent.KEYCODE_DPAD_DOWN
                        ) {
                            val grid = activeGridView
                            if (grid != null && grid.isAttachedToWindow && (grid.adapter?.itemCount ?: 0) > 0) {
                                grid.requestFocus()
                            } else {
                                false
                            }
                        } else {
                            false
                        }
                    }
                    .focusRestorer {
                        tabFocusRequesters.getOrNull(uiState.selectedTabIndex) ?: FocusRequester.Default
                    }
            ) {
                uiState.tabs.forEachIndexed { index, tab ->
                    Tab(
                        selected = index == uiState.selectedTabIndex,
                        onFocus = { onSelectTab(index) },
                        onClick = {
                            val clickedActiveTab = index == uiState.selectedTabIndex
                            onSelectTab(index)
                            if (clickedActiveTab) {
                                gridScrollToTopTrigger++
                            }
                        },
                        modifier = if (index < tabFocusRequesters.size) {
                            Modifier.focusRequester(tabFocusRequesters[index])
                        } else Modifier
                    ) {
                        Column(
                            modifier = Modifier.padding(horizontal = NuvioTheme.spacing.lg, vertical = NuvioTheme.spacing.sm),
                            horizontalAlignment = Alignment.Start
                        ) {
                            Text(
                                text = if (tab.isAllTab) stringResource(R.string.collections_tab_all) else tab.label,
                                style = MaterialTheme.typography.labelLarge
                            )
                            if (uiState.catalogTypeSuffixEnabled && tab.typeLabel.isNotBlank()) {
                                val localizedType = when {
                                    tab.isAllTab -> stringResource(R.string.collections_tab_combined)
                                    tab.rawType.lowercase() == "movie" -> stringResource(R.string.type_movie)
                                    tab.rawType.lowercase() == "series" -> stringResource(R.string.type_series)
                                    else -> tab.typeLabel
                                }
                                Text(
                                    text = localizedType,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = NuvioTheme.colors.TextTertiary
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    val currentTab = uiState.tabs.getOrNull(uiState.selectedTabIndex)
    if (currentTab == null) return

    when {
        currentTab.isLoading -> {
            LeanbackFolderLoadingIndicator()
        }
        currentTab.error != null -> {
            Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Text(
                    text = currentTab.error,
                    color = NuvioTheme.colors.TextSecondary
                )
            }
        }
        currentTab.catalogRow != null -> {
            val items = currentTab.catalogRow.items
            val posterCardStyle = PosterCardStyle(
                width = uiState.posterCardWidthDp.dp,
                height = (uiState.posterCardWidthDp * 1.5f).dp,
                cornerRadius = uiState.posterCardCornerRadiusDp.dp
            )
            val catalogRow = currentTab.catalogRow
            val globalLandscape = LocalLandscapePosterMode.current
            val representativeShape = if (globalLandscape) {
                com.nuvio.tv.domain.model.PosterShape.LANDSCAPE
            } else {
                items.firstOrNull { !it.id.startsWith("__placeholder_") }?.posterShape
                    ?: items.firstOrNull()?.posterShape
                    ?: com.nuvio.tv.domain.model.PosterShape.POSTER
            }
            val effectiveWidth = when (representativeShape) {
                com.nuvio.tv.domain.model.PosterShape.LANDSCAPE -> 260.dp
                com.nuvio.tv.domain.model.PosterShape.SQUARE -> posterCardStyle.height
                com.nuvio.tv.domain.model.PosterShape.POSTER -> posterCardStyle.width
            }
            val effectiveHeight = when (representativeShape) {
                com.nuvio.tv.domain.model.PosterShape.LANDSCAPE -> 146.dp
                com.nuvio.tv.domain.model.PosterShape.SQUARE -> posterCardStyle.height
                com.nuvio.tv.domain.model.PosterShape.POSTER -> posterCardStyle.height
            }
            val useLandscapeArtwork = representativeShape == com.nuvio.tv.domain.model.PosterShape.LANDSCAPE

            var watchedMaskHash = 1
            for (i in items.indices) {
                watchedMaskHash = 31 * watchedMaskHash + if (isItemWatched(items[i])) 1231 else 1237
            }
            val leanbackItems = remember(items, useLandscapeArtwork, uiState.selectedTabIndex, watchedMaskHash) {
                items.mapIndexed { index, item ->
                    LeanbackCardItem.Poster(
                        key = "${item.id}_${uiState.selectedTabIndex}_$index",
                        title = item.name,
                        imageUrl = if (useLandscapeArtwork) (item.landscapePoster ?: item.backdropUrl ?: item.poster) else (item.poster ?: item.backdropUrl),
                        fallbackImageUrl = item.rawPosterUrl,
                        isLandscape = useLandscapeArtwork,
                        isWatched = isItemWatched(item),
                        payload = item
                    )
                }
            }

            // Capture whether focus is currently on TabRow when the tab becomes active so
            // horizontal tab navigation never steals focus down into a previously visited grid.
            val allowGridRestoreFocus = remember(uiState.selectedTabIndex) {
                !tabBarHasFocus && (tabFocusState.hasSavedFocus || uiState.tabs.size <= 1)
            }

            var focusedIndex by remember(uiState.selectedTabIndex) {
                val initial = if (tabFocusState.hasSavedFocus && tabFocusState.focusedItemKey != null) {
                    items.indexOfFirst { "${it.id}" == tabFocusState.focusedItemKey }.takeIf { it >= 0 }
                        ?: tabFocusState.verticalScrollIndex.coerceIn(0, (items.size - 1).coerceAtLeast(0))
                } else {
                    0
                }
                activeGridFocusedIndex = initial
                mutableIntStateOf(initial)
            }

            LaunchedEffect(uiState.selectedTabIndex, tabFocusState.hasSavedFocus, tabFocusState.focusedItemKey, items.size) {
                if (tabFocusState.hasSavedFocus && !gridHasFocus && tabFocusState.focusedItemKey != null) {
                    val resolved = items.indexOfFirst { "${it.id}" == tabFocusState.focusedItemKey }
                    if (resolved >= 0 && resolved != focusedIndex) {
                        focusedIndex = resolved
                        activeGridFocusedIndex = resolved
                    }
                }
            }

            LaunchedEffect(gridScrollToTopTrigger) {
                if (gridScrollToTopTrigger > 0) {
                    focusedIndex = 0
                    activeGridFocusedIndex = 0
                    activeGridView?.let { grid ->
                        if (grid.isAttachedToWindow && (grid.adapter?.itemCount ?: 0) > 0) {
                            if (animationsEnabled) {
                                grid.setSelectedPositionSmooth(0)
                            } else {
                                grid.setSelectedPosition(0)
                            }
                        }
                    }
                }
            }

            DisposableEffect(uiState.selectedTabIndex) {
                onDispose {
                    activeGridView = null
                    val key = items.getOrNull(focusedIndex)?.id
                    onSaveFocusState(
                        focusedIndex,
                        0,
                        key
                    )
                }
            }

            BoxWithConstraints(modifier = Modifier.fillMaxSize().onFocusChanged { gridHasFocus = it.hasFocus }) {
                val horizontalSpacing = NuvioTheme.spacing.lg
                val numCols = computeAdaptiveGridColumns(
                    availableWidth = maxWidth - (NuvioTheme.spacing.xxxl * 2),
                    cardWidth = effectiveWidth,
                    horizontalSpacing = horizontalSpacing
                )
                LeanbackNativeGrid(
                    gridKey = "folder_grid_${uiState.selectedTabIndex}",
                    items = leanbackItems,
                    numColumns = numCols,
                    cardWidth = effectiveWidth,
                    cardHeight = effectiveHeight,
                    cornerRadius = posterCardStyle.cornerRadius,
                    showLabels = uiState.posterLabelsEnabled,
                    animationsEnabled = NuvioTheme.animationsEnabled,
                    paddingValues = PaddingValues(
                        start = NuvioTheme.spacing.xxxl,
                        end = NuvioTheme.spacing.xxxl,
                        top = NuvioTheme.spacing.lg,
                        bottom = NuvioTheme.spacing.xxxl
                    ),
                    horizontalSpacing = horizontalSpacing,
                    verticalSpacing = NuvioTheme.spacing.lg,
                    initialFocusPosition = focusedIndex,
                    requestInitialFocus = allowGridRestoreFocus,
                    onGridCreated = { grid -> activeGridView = grid },
                    onItemFocused = { idx, cardItem ->
                        focusedIndex = idx
                        activeGridFocusedIndex = idx
                        val item = cardItem.payload as? MetaPreview ?: return@LeanbackNativeGrid
                        HeroBackdropState.update(item.backdropUrl)
                    },
                    onItemClick = { cardItem ->
                        val item = cardItem.payload as? MetaPreview ?: return@LeanbackNativeGrid
                        HeroBackdropState.update(item.backdropUrl)
                        onNavigateToDetail(
                            item.id,
                            item.apiType,
                            currentTab.catalogRow.addonBaseUrl
                        )
                    },
                    onItemLongClick = { cardItem ->
                        val item = cardItem.payload as? MetaPreview ?: return@LeanbackNativeGrid
                        onItemLongPress(item, currentTab.catalogRow.addonBaseUrl)
                    },
                    onLoadMore = {
                        if (catalogRow != null && catalogRow.hasMore && !catalogRow.isLoading) {
                            onLoadMore()
                        }
                    },
                    onNavigateUpOnFirstRow = {
                        if (uiState.tabs.size > 1) {
                            tabFocusRequesters.getOrNull(uiState.selectedTabIndex)?.let {
                                runCatching { it.requestFocus() }.isSuccess
                            } ?: false
                        } else {
                            false
                        }
                    }
                )
            }
        }
    }
}

@OptIn(ExperimentalTvMaterial3Api::class, ExperimentalFoundationApi::class)
@Composable
private fun RowsContent(
    uiState: FolderDetailUiState,
    focusState: HomeScreenFocusState,
    onNavigateToDetail: (String, String, String) -> Unit,
    onLoadMoreCatalog: (String, String, String) -> Unit = { _, _, _ -> },
    onSaveFocusState: (Int, Int, String?, Map<String, String>, Map<String, Int>, Map<String, String>, Int, Int) -> Unit,
    isItemWatched: (MetaPreview) -> Boolean = { false },
    onItemFocus: (MetaPreview) -> Unit = {},
    onItemLongPress: (MetaPreview, String) -> Unit = { _, _ -> },
    posterCardStyle: PosterCardStyle = PosterCardDefaults.Style,
    focusedPosterBackdropExpandEnabled: Boolean = false,
    focusedPosterBackdropExpandDelaySeconds: Int = 3,
    focusedPosterBackdropTrailerEnabled: Boolean = false,
    focusedPosterBackdropTrailerMuted: Boolean = true,
    trailerPreviewUrls: Map<String, String> = emptyMap(),
    trailerPreviewAudioUrls: Map<String, String> = emptyMap(),
    onRequestTrailerPreview: (MetaPreview) -> Unit = {},
    scrollToTopTrigger: Int = 0
) {
    val sourceTabs = uiState.tabs.filter { tab ->
        if (tab.isAllTab) return@filter false
        // Hide sources that returned zero results after loading completed
        if (!tab.isLoading && tab.error == null &&
            tab.catalogRow != null && tab.catalogRow.items.isEmpty()
        ) return@filter false
        true
    }
    
    // Nested prefetch: pre-compose cards in nested LazyRows to prevent frame spikes
    val nestedPrefetchStrategy = remember { LazyListPrefetchStrategy(nestedPrefetchItemCount = 2) }
    
    val columnListState = rememberLazyListState(
        initialFirstVisibleItemIndex = focusState.verticalScrollIndex,
        initialFirstVisibleItemScrollOffset = focusState.verticalScrollOffset,
        prefetchStrategy = nestedPrefetchStrategy
    )
    val rowStates = remember { mutableMapOf<String, LazyListState>() }
    val rowFocusRequesters = remember { mutableMapOf<String, FocusRequester>() }
    val rowEntryFocusRequesters = remember { mutableMapOf<String, FocusRequester>() }
    val rowFocusedItemIndex = remember { mutableMapOf<String, Int>() }
    val focusedItemByRow = remember { mutableStateMapOf<String, Int>() }
    val rowResetNonceByRow = remember { mutableStateMapOf<String, Int>() }
    val currentFocusedRowKey = remember { mutableStateOf(focusState.focusedRowKey) }
    val folderScope = rememberCoroutineScope()

    // Improved Back: scroll to first item in row before exiting collection
    BackHandler(enabled = run {
        val rowKey = currentFocusedRowKey.value ?: return@run false
        val itemIndex = focusedItemByRow[rowKey] ?: rowFocusedItemIndex[rowKey] ?: 0
        itemIndex > 0
    }) {
        val rowKey = currentFocusedRowKey.value ?: return@BackHandler
        rowFocusedItemIndex[rowKey] = 0
        focusedItemByRow[rowKey] = 0
        rowResetNonceByRow[rowKey] = (rowResetNonceByRow[rowKey] ?: 0) + 1
    }

    // Keep a stable ref to the latest sourceTabs so DisposableEffect.onDispose
    // (which captures its closure only once) can read the most recent data.
    val currentSourceTabs by rememberUpdatedState(sourceTabs)

    DisposableEffect(Unit) {
        onDispose {
            val focusedRowKey = currentFocusedRowKey.value
            val itemKeys = mutableMapOf<String, String>()
            currentSourceTabs.forEach { tab ->
                val row = tab.catalogRow
                if (row != null) {
                    val rowKey = row.key()
                    val focusedIdx = rowFocusedItemIndex[rowKey] ?: 0
                    val itemId = row.items.getOrNull(focusedIdx)?.id ?: ""
                    itemKeys[rowKey] = itemId
                }
            }

            onSaveFocusState(
                columnListState.firstVisibleItemIndex,
                columnListState.firstVisibleItemScrollOffset,
                focusedRowKey,
                itemKeys,
                rowStates.mapValues { it.value.firstVisibleItemIndex },
                emptyMap(), // rows here are restored by index
                -1, // rowIndex
                rowFocusedItemIndex[focusedRowKey] ?: 0 // itemIndex — positional fallback
            )
        }
    }

    LaunchedEffect(focusState.hasSavedFocus) {
        if (focusState.hasSavedFocus && focusedItemByRow.isEmpty()) {
            val savedRowKey = focusState.focusedRowKey
            if (savedRowKey != null) {
                val savedItemKey = focusState.focusedItemKeyByRow[savedRowKey]
                sourceTabs.forEach { tab ->
                    val row = tab.catalogRow
                    if (row != null) {
                        val rowKey = row.key()
                        if (rowKey == savedRowKey) {
                            val itemIdx = if (savedItemKey != null) {
                                row.items.indexOfFirst { it.id == savedItemKey }.coerceAtLeast(0)
                            } else 0
                            focusedItemByRow[savedRowKey] = itemIdx
                            rowFocusedItemIndex[savedRowKey] = itemIdx
                        }
                    }
                }
            }
        }
    }

    LaunchedEffect(scrollToTopTrigger) {
        if (scrollToTopTrigger > 0) {
            columnListState.animateScrollToItem(0)
        }
    }

    LaunchedEffect(focusState.verticalScrollIndex, focusState.verticalScrollOffset) {
        val targetIndex = focusState.verticalScrollIndex
        val targetOffset = focusState.verticalScrollOffset
        if (columnListState.firstVisibleItemIndex == targetIndex &&
            columnListState.firstVisibleItemScrollOffset == targetOffset
        ) {
            return@LaunchedEffect
        }
        if (targetIndex > 0 || targetOffset > 0) {
            columnListState.scrollToItem(targetIndex, targetOffset)
        }
    }

    val loadMoreLabel = stringResource(R.string.action_load_more)

    val firstReadyTabIndex = remember(sourceTabs) {
        sourceTabs.indexOfFirst { !it.isLoading && it.error == null && it.catalogRow != null }
    }

    LazyColumn(
        state = columnListState,
        modifier = Modifier
            .fillMaxSize()
            .focusRestorer()
            .dpadVerticalFastScroll(
                scrollableState = columnListState,
                resolveVerticalLanding = { sign ->
                    // Pick the item at the leading edge and map to its FocusRequester
                    val layoutInfo = columnListState.layoutInfo
                    val visibleItems = layoutInfo.visibleItemsInfo
                    val lastIdx = layoutInfo.totalItemsCount - 1
                    val viewportEnd = layoutInfo.viewportEndOffset
                    val lastItemAtBottom = lastIdx >= 0 &&
                        visibleItems.lastOrNull { it.index == lastIdx }?.let {
                            it.offset + it.size <= viewportEnd
                        } == true
                    val upwardTopItem = if (sign < 0) {
                        visibleItems.firstOrNull()?.takeIf {
                            it.offset > -it.size / 2
                        }
                    } else null
                    val target = when {
                        lastItemAtBottom -> visibleItems.lastOrNull { it.index == lastIdx }
                        upwardTopItem != null -> upwardTopItem
                        else ->
                            visibleItems.firstOrNull { it.offset >= 0 }
                                ?: visibleItems.firstOrNull()
                    }
                    fun requesterForKey(k: String?): FocusRequester? = when {
                        k == null -> null
                        rowEntryFocusRequesters.containsKey(k) -> rowEntryFocusRequesters[k]
                        else -> {
                            val baseKey = k.substringBeforeLast('_')
                            rowEntryFocusRequesters[baseKey]
                        }
                    }
                    val requester = if (target == null) null
                    else requesterForKey(target.key as? String)
                        ?: visibleItems.firstNotNullOfOrNull { requesterForKey(it.key as? String) }

                    requester?.let { req ->
                        folderScope.launch {
                            repeat(6) {
                                val ok = runCatching { req.requestFocus(); true }
                                    .getOrDefault(false)
                                if (ok) return@launch
                                withFrameNanos { }
                            }
                        }
                    }
                    null
                },
            ),
        contentPadding = PaddingValues(top = NuvioTheme.spacing.lg, bottom = NuvioTheme.spacing.xxxl),
        verticalArrangement = Arrangement.spacedBy(NuvioTheme.spacing.xxl)
    ) {
        sourceTabs.forEachIndexed { index, tab ->
            // Compute rowKey early so we can use it as item key for focus restoration
            val catalogRow = tab.catalogRow
            val rowKey = if (catalogRow != null) {
                catalogRow.key()
            } else {
                "row_${index}_${tab.label}"
            }
            item(key = "${rowKey}_$index") {
                val folderContext = LocalContext.current
                val localizedTypeLabel = remember(tab.rawType, folderContext) {
                    localizedContentType(folderContext, tab.rawType)
                }
                val rowTitle = remember(tab.label, localizedTypeLabel, uiState.catalogTypeSuffixEnabled) {
                    if (uiState.catalogTypeSuffixEnabled && tab.label != tab.typeLabel && localizedTypeLabel.isNotEmpty()) {
                        "${tab.label} - $localizedTypeLabel"
                    } else {
                        tab.label
                    }
                }
                val globalLandscape = LocalLandscapePosterMode.current
                val isTabLandscape = globalLandscape ||
                    catalogRow?.items?.firstOrNull { !it.id.startsWith("__placeholder_") }?.posterShape ==
                    com.nuvio.tv.domain.model.PosterShape.LANDSCAPE
                val containerHeight = if (isTabLandscape) {
                    posterCardStyle.width / com.nuvio.tv.domain.model.PosterShape.LANDSCAPE.aspectRatio()
                } else {
                    posterCardStyle.height
                }
                when {
                    tab.isLoading -> {
                        Column(modifier = Modifier.fillMaxWidth()) {
                            Text(
                                text = rowTitle,
                                style = MaterialTheme.typography.headlineSmall,
                                color = NuvioTheme.colors.TextPrimary,
                                modifier = Modifier.padding(start = NuvioTheme.spacing.xxxl, end = NuvioTheme.spacing.xxxl, bottom = NuvioTheme.spacing.md)
                            )
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(containerHeight),
                                contentAlignment = Alignment.Center
                            ) {
                                LoadingIndicator()
                            }
                        }
                    }
                    tab.error != null -> {
                        Column(modifier = Modifier.fillMaxWidth()) {
                            Text(
                                text = rowTitle,
                                style = MaterialTheme.typography.headlineSmall,
                                color = NuvioTheme.colors.TextPrimary,
                                modifier = Modifier.padding(start = NuvioTheme.spacing.xxxl, end = NuvioTheme.spacing.xxxl, bottom = NuvioTheme.spacing.md)
                            )
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(containerHeight),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(text = tab.error, color = NuvioTheme.colors.TextSecondary)
                            }
                        }
                    }
                    catalogRow != null -> {
                        val listState = rowStates.getOrPut(rowKey) {
                            LazyListState(
                                firstVisibleItemIndex = focusState.catalogRowScrollStates[rowKey] ?: 0
                            )
                        }
                        val rowFocusRequester = rowFocusRequesters.getOrPut(rowKey) { FocusRequester() }
                        CatalogRowSection(
                            catalogRow = catalogRow,
                            onItemClick = onNavigateToDetail,
                            onItemLongPress = onItemLongPress,
                            posterCardStyle = posterCardStyle,
                            focusedPosterBackdropExpandEnabled = focusedPosterBackdropExpandEnabled,
                            focusedPosterBackdropExpandDelaySeconds = focusedPosterBackdropExpandDelaySeconds,
                            focusedPosterBackdropTrailerEnabled = focusedPosterBackdropTrailerEnabled,
                            focusedPosterBackdropTrailerMuted = focusedPosterBackdropTrailerMuted,
                            trailerPreviewUrls = trailerPreviewUrls,
                            trailerPreviewAudioUrls = trailerPreviewAudioUrls,
                            onRequestTrailerPreview = onRequestTrailerPreview,
                            onSeeAll = {
                                onLoadMoreCatalog(
                                    catalogRow.catalogId,
                                    catalogRow.addonId,
                                    catalogRow.apiType
                                )
                            },
                            showSeeAll = catalogRow.hasMore && !catalogRow.isLoading,
                            seeAllLabel = loadMoreLabel,
                            showPosterLabels = true,
                            showAddonName = false,
                            showCatalogTypeSuffix = uiState.catalogTypeSuffixEnabled,
                            isItemWatched = isItemWatched,
                            onItemFocus = onItemFocus,
                            listState = listState,
                            rowFocusRequester = rowFocusRequester,
                            entryFocusRequester = rowEntryFocusRequesters.getOrPut(rowKey) { FocusRequester() },
                            enableRowFocusRestorer = true,
                            focusedItemIndex = when {
                                focusState.hasSavedFocus && focusState.focusedRowKey == rowKey ->
                                    focusState.focusedItemIndex
                                !focusState.hasSavedFocus && index == firstReadyTabIndex -> 0
                                else -> -1
                            },
                            restorerFocusedIndex = rowFocusedItemIndex[rowKey]
                                ?: if (focusState.hasSavedFocus && focusState.focusedRowKey == rowKey) focusState.focusedItemIndex else -1,
                            resetToStartNonce = rowResetNonceByRow[rowKey] ?: 0,
                            onItemFocused = { itemIndex ->
                                currentFocusedRowKey.value = rowKey
                                rowFocusedItemIndex[rowKey] = itemIndex
                                focusedItemByRow[rowKey] = itemIndex
                            }
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun FollowLayoutContent(
    uiState: FolderDetailUiState,
    focusState: HomeScreenFocusState,
    tabFocusState: FolderDetailGridFocusState = FolderDetailGridFocusState(),
    enrichingItemId: State<String?>,
    enrichedPreviews: State<Map<String, MetaPreview>>,
    failedEnrichmentIds: State<Set<String>>,
    onNavigateToDetail: (String, String, String) -> Unit,
    onLoadMoreCatalog: (String, String, String) -> Unit = { _, _, _ -> },
    onSelectTab: (Int) -> Unit = {},
    onLoadMoreForSelectedTab: () -> Unit = {},
    onSaveFocusState: (Int, Int, String?, Map<String, String>, Map<String, Int>, Map<String, String>, Int, Int) -> Unit,
    onSaveTabFocusState: (Int, Int, String?) -> Unit = { _, _, _ -> },
    onItemFocus: (MetaPreview) -> Unit = {},
    onPreloadAdjacentItem: (MetaPreview) -> Unit = {},
    onCatalogItemLongPress: (MetaPreview, String) -> Unit = { _, _ -> },
    trailerPreviewUrls: Map<String, String> = emptyMap(),
    trailerPreviewAudioUrls: Map<String, String> = emptyMap(),
    onRequestTrailerPreview: (String, String, String?, String) -> Unit = { _, _, _, _ -> },
    onFocusedRowKeyChanged: (String?) -> Unit = {},
    scrollToTopTrigger: Int = 0
) {
    val homeState = uiState.followLayoutHomeState

    if (homeState == null || (homeState.isLoading && homeState.catalogRows.isEmpty())) {
        LeanbackFolderLoadingIndicator()
        return
    }

    val posterCardStyle = remember {
        PosterCardStyle(
            width = homeState.posterCardWidthDp.dp,
            height = homeState.posterCardHeightDp.dp,
            cornerRadius = homeState.posterCardCornerRadiusDp.dp
        )
    }
    val noOpCwClick: (ContinueWatchingItem) -> Unit = remember { { } }
    val noOpRemoveCw: (String, Int?, Int?, Boolean) -> Unit = remember { { _, _, _, _ -> } }
    val noOpFolderDetail: (String, String) -> Unit = remember { { _, _ -> } }
    val isItemWatched: (MetaPreview) -> Boolean = remember(homeState.movieWatchedStatus) {
        { item -> homeState.movieWatchedStatus[com.nuvio.tv.ui.screens.home.homeItemStatusKey(item.id, item.apiType)] == true }
    }
    val loadMoreLabel = stringResource(R.string.action_load_more)

    when (uiState.homeLayout) {
        HomeLayout.CLASSIC -> {
            val classicPosterCardStyle = remember(posterCardStyle) {
                val scale = 1.35f // matches CLASSIC_CATALOG_POSTER_SCALE in ClassicHomeContent
                posterCardStyle.copy(
                    width = posterCardStyle.width * scale,
                    height = posterCardStyle.height * scale
                )
            }
            var focusedArtwork by remember { mutableStateOf<ClassicFocusArtwork?>(null) }
            val classicFocusGradientEnabled = homeState.classicFocusGradientEnabled
            val focusedPosterBackdropExpandEnabled = homeState.focusedPosterBackdropExpandEnabled

            LaunchedEffect(classicFocusGradientEnabled) {
                if (!classicFocusGradientEnabled) {
                    focusedArtwork = null
                }
            }

            val handleItemFocus: (MetaPreview) -> Unit = remember(classicFocusGradientEnabled, focusedPosterBackdropExpandEnabled) {
                { item ->
                    if (classicFocusGradientEnabled) {
                        focusedArtwork = item.toClassicFocusArtwork(focusedPosterBackdropExpandEnabled)
                    }
                    onItemFocus(item)
                }
            }

            Box(modifier = Modifier.fillMaxSize()) {
                ClassicFocusGradientBackdrop(
                    artworkProvider = { focusedArtwork },
                    enabled = classicFocusGradientEnabled,
                    modifier = Modifier.fillMaxSize()
                )
                RowsContent(
                    uiState = uiState,
                    focusState = focusState,
                    onNavigateToDetail = onNavigateToDetail,
                    onLoadMoreCatalog = onLoadMoreCatalog,
                    onSaveFocusState = onSaveFocusState,
                    isItemWatched = isItemWatched,
                    onItemFocus = handleItemFocus,
                    onItemLongPress = onCatalogItemLongPress,
                    posterCardStyle = classicPosterCardStyle,
                    focusedPosterBackdropExpandEnabled = focusedPosterBackdropExpandEnabled,
                    focusedPosterBackdropExpandDelaySeconds = homeState.focusedPosterBackdropExpandDelaySeconds,
                    focusedPosterBackdropTrailerEnabled = homeState.focusedPosterBackdropTrailerEnabled,
                    focusedPosterBackdropTrailerMuted = homeState.focusedPosterBackdropTrailerMuted,
                    trailerPreviewUrls = trailerPreviewUrls,
                    trailerPreviewAudioUrls = trailerPreviewAudioUrls,
                    onRequestTrailerPreview = { item ->
                        onRequestTrailerPreview(item.id, item.name, item.releaseInfo, item.apiType)
                    },
                    scrollToTopTrigger = scrollToTopTrigger
                )
            }
        }
        HomeLayout.GRID -> {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(top = NuvioTheme.spacing.xl)
            ) {
                TabbedGridContent(
                    uiState = uiState,
                    folder = uiState.folder ?: return,
                    tabFocusState = tabFocusState,
                    onSelectTab = onSelectTab,
                    onNavigateToDetail = onNavigateToDetail,
                    isItemWatched = isItemWatched,
                    onLoadMore = onLoadMoreForSelectedTab,
                    onSaveFocusState = onSaveTabFocusState,
                    onItemLongPress = onCatalogItemLongPress,
                    scrollToTopTrigger = scrollToTopTrigger
                )
            }
        }
        HomeLayout.MODERN -> ModernHomeContent(
            uiState = homeState,
            modernPresentation = homeState.modernHomePresentation,
            focusState = focusState,
            enrichingItemId = enrichingItemId,
            enrichedPreviews = enrichedPreviews,
            failedEnrichmentIds = failedEnrichmentIds,
            trailerPreviewUrls = trailerPreviewUrls,
            trailerPreviewAudioUrls = trailerPreviewAudioUrls,
            onNavigateToDetail = onNavigateToDetail,
            onContinueWatchingClick = noOpCwClick,
            onRequestTrailerPreview = onRequestTrailerPreview,
            onLoadMoreCatalog = onLoadMoreCatalog,
            onRemoveContinueWatching = noOpRemoveCw,
            isCatalogItemWatched = isItemWatched,
            onCatalogItemLongPress = onCatalogItemLongPress,
            onNavigateToFolderDetail = noOpFolderDetail,
            onItemFocus = onItemFocus,
            onPreloadAdjacentItem = onPreloadAdjacentItem,
            onSaveFocusState = onSaveFocusState,
            onFocusedRowKeyChanged = onFocusedRowKeyChanged,
            scrollToTopTrigger = scrollToTopTrigger,
            blockLeftOnFirstExpandedItem = true
        )
    }
}
