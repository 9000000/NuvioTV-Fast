package com.nuvio.tv.ui.dpad.screens.home

import android.os.Bundle
import android.view.Gravity
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import androidx.fragment.app.Fragment
import androidx.fragment.app.viewModels
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import com.nuvio.tv.R
import com.nuvio.tv.core.image.HomePosterScroll
import com.nuvio.tv.core.image.HomePosterViewport
import com.nuvio.tv.core.image.HomeStartCalm
import com.nuvio.tv.domain.model.HomeLayout
import com.nuvio.tv.domain.model.MetaPreview
import com.nuvio.tv.ui.dpad.container.DpadGridRecyclerView
import com.nuvio.tv.ui.dpad.container.DpadVerticalRecyclerView
import com.nuvio.tv.ui.dpad.core.DpadRowStateRegistry
import com.nuvio.tv.ui.dpad.navigation.NavDestination
import com.nuvio.tv.ui.dpad.navigation.requireAppNavigator
import com.nuvio.tv.ui.dpad.pool.DpadPoolManager
import com.nuvio.tv.ui.dpad.theme.NativeThemeController
import com.nuvio.tv.ui.dpad.theme.NuvioNativeThemeTokens
import com.nuvio.tv.ui.dpad.widgets.TvChoiceItem
import com.nuvio.tv.ui.dpad.widgets.TvChoiceListDialog
import com.nuvio.tv.ui.dpad.widgets.TvErrorStateView
import com.nuvio.tv.ui.dpad.widgets.TvLoadingIndicatorView
import com.nuvio.tv.ui.dpad.widgets.dp
import com.nuvio.tv.ui.dpad.widgets.dpF
import com.nuvio.tv.ui.screens.home.ContinueWatchingItem
import com.nuvio.tv.ui.screens.home.HeroCarouselRow
import com.nuvio.tv.ui.screens.home.HomeEvent
import com.nuvio.tv.ui.screens.home.HomeUiState
import com.nuvio.tv.ui.screens.home.HomeViewModel
import com.nuvio.tv.ui.screens.home.ModernCarouselItem
import com.nuvio.tv.ui.screens.home.ModernPayload
import com.nuvio.tv.ui.screens.home.canMarkWatched
import com.nuvio.tv.ui.screens.home.homeItemStatusKey
import com.nuvio.tv.ui.screens.home.opensDetails
import com.rubensousa.dpadrecyclerview.ParentAlignment
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.launch
import javax.inject.Inject

/**
 * Pure Android View + Nested [com.rubensousa.dpadrecyclerview.DpadRecyclerView] Home Screen
 * supporting all 3 layouts ([HomeLayout.MODERN], [HomeLayout.CLASSIC], [HomeLayout.GRID]).
 *
 * Replaces `HomeScreen.kt`, `ModernHomeContent.kt`, `FastModernHomeRowsList.kt`,
 * `ClassicHomeContent.kt`, and `GridHomeContent.kt` with zero Compose & zero Leanback grids.
 */
@AndroidEntryPoint
class DpadHomeFragment : Fragment() {

    private val viewModel: HomeViewModel by viewModels()

    @Inject
    lateinit var themeController: NativeThemeController

    private val stateRegistry = DpadRowStateRegistry()
    private val imageViewport = HomePosterViewport()
    private val sharedCardPool by lazy { DpadPoolManager.createHomeSharedPool() }

    private var rootContainer: FrameLayout? = null
    private var heroView: DpadModernHomeHeroView? = null
    private var verticalRowsRecycler: DpadVerticalRecyclerView? = null
    private var gridRecycler: DpadGridRecyclerView? = null
    private var loadingView: TvLoadingIndicatorView? = null
    private var errorView: TvErrorStateView? = null

    private var rowsAdapter: DpadHomeRowsAdapter? = null
    private var gridAdapter: DpadGridHomeAdapter? = null
    private var activeLayout: HomeLayout? = null
    private var latestUiState: HomeUiState = HomeUiState()
    private var latestMovieWatched: Map<String, Boolean> = emptyMap()
    private var initialHeroRendered: Boolean = false

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View {
        stateRegistry.restoreFromBundle(savedInstanceState, "home_dpad")
        HomeStartCalm.begin()
        val ctx = requireContext()

        val root = FrameLayout(ctx).apply {
            layoutParams = ViewGroup.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT
            )
            clipChildren = false
            clipToPadding = false
        }
        rootContainer = root

        val hero = DpadModernHomeHeroView(ctx).apply {
            layoutParams = FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT
            )
        }
        heroView = hero
        root.addView(hero)

        val vRecycler = DpadVerticalRecyclerView(ctx).apply {
            layoutParams = FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT
            )
            configureVerticalLayout(
                topKeylinePx = ctx.dp(16),
                paddingBottomPx = ctx.dp(48),
                itemSpacingPx = ctx.dp(12),
                edgeMode = ParentAlignment.Edge.MIN
            )
            onNavigateUpOnFirstItem = {
                requireAppNavigator().requestUpdateBannerFocus()
            }
            onRowSelected = { rowPos, _ ->
                stateRegistry.recordVerticalPosition(rowPos)
                imageViewport.firstRow = rowPos
                imageViewport.lastRow = rowPos + 2
                // Trigger lazy catalog loading 2 rows ahead
                val currentRows = latestUiState.homeRows
                for (ahead in rowPos..(rowPos + 3)) {
                    val placeholder = currentRows.getOrNull(ahead) as? com.nuvio.tv.ui.screens.home.HomeRow.PlaceholderCatalog
                    if (placeholder != null) {
                        viewModel.requestLazyCatalogLoad(placeholder.catalogKey)
                    }
                }
            }
        }
        vRecycler.addOnScrollListener(object : androidx.recyclerview.widget.RecyclerView.OnScrollListener() {
            override fun onScrollStateChanged(recyclerView: androidx.recyclerview.widget.RecyclerView, newState: Int) {
                val scrolling = newState != androidx.recyclerview.widget.RecyclerView.SCROLL_STATE_IDLE
                imageViewport.scrolling = scrolling
                if (scrolling) HomePosterScroll.reportScrolling() else HomePosterScroll.reportStopped()
            }
        })
        verticalRowsRecycler = vRecycler
        root.addView(vRecycler)

        val gRecycler = DpadGridRecyclerView(ctx).apply {
            layoutParams = FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT
            )
            visibility = View.GONE
            setRecycledViewPool(sharedCardPool)
            onNavigateStartEdge = { requireAppNavigator().openSidebar() }
            onNavigateUpOnFirstRow = { requireAppNavigator().requestUpdateBannerFocus() }
        }
        gridRecycler = gRecycler
        root.addView(gRecycler)

        val loading = TvLoadingIndicatorView(ctx).apply {
            layoutParams = FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT,
                ViewGroup.LayoutParams.WRAP_CONTENT,
                Gravity.CENTER
            )
            visibility = View.GONE
        }
        loadingView = loading
        root.addView(loading)

        val error = TvErrorStateView(ctx).apply {
            layoutParams = FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT
            )
            visibility = View.GONE
        }
        errorView = error
        root.addView(error)

        setupAdapters()
        return root
    }

    private fun setupAdapters() {
        val adapter = DpadHomeRowsAdapter(
            sharedCardPool = sharedCardPool,
            stateRegistry = stateRegistry,
            tokensProvider = { themeController.tokens.value },
            isWatched = { meta ->
                latestMovieWatched[homeItemStatusKey(meta.id, meta.apiType)] == true
            },
            onOpenSidebar = { requireAppNavigator().openSidebar() },
            onRowFocused = { rowIdx, _ ->
                stateRegistry.recordVerticalPosition(rowIdx)
            },
            onItemFocused = { _, _, modernItem ->
                heroView?.bindPreview(
                    preview = modernItem.heroPreview,
                    scope = viewLifecycleOwner.lifecycleScope,
                    viewport = imageViewport,
                    immediate = !initialHeroRendered
                )
                initialHeroRendered = true
                modernItem.metaPreview?.let { meta ->
                    viewModel.onItemFocus(meta)
                }
            },
            onItemClick = { _, modernItem -> handleModernItemClick(modernItem) },
            onItemLongClick = { _, modernItem -> handleModernItemLongClick(modernItem) },
            onLoadMoreRow = { row ->
                val catId = row.catalogId ?: return@DpadHomeRowsAdapter
                val addonId = row.addonId ?: return@DpadHomeRowsAdapter
                val apiType = row.apiType ?: return@DpadHomeRowsAdapter
                viewModel.onEvent(HomeEvent.OnLoadMoreCatalog(catId, addonId, apiType))
            }
        )
        rowsAdapter = adapter
        verticalRowsRecycler?.adapter = adapter

        val gAdapter = DpadGridHomeAdapter(
            tokensProvider = { themeController.tokens.value },
            isWatched = { meta ->
                latestMovieWatched[homeItemStatusKey(meta.id, meta.apiType)] == true
            },
            onContentClick = { content ->
                requireAppNavigator().navigate(
                    NavDestination.Detail(
                        itemId = content.item.id,
                        itemType = content.item.apiType,
                        addonBaseUrl = content.addonBaseUrl
                    )
                )
            },
            onContentLongClick = { content ->
                showPosterOptionsDialog(content.item, content.addonBaseUrl)
            },
            onSeeAllClick = { seeAll ->
                requireAppNavigator().navigate(
                    NavDestination.CatalogSeeAll(seeAll.catalogId, seeAll.addonId, seeAll.type)
                )
            },
            onFolderClick = { folder ->
                requireAppNavigator().navigate(
                    NavDestination.FolderDetail(folder.collectionId, folder.folder.id)
                )
            }
        )
        gridAdapter = gAdapter
        gridRecycler?.let { gr ->
            gr.adapter = gAdapter
            gr.configureGrid(
                spanCount = 6,
                horizontalSpacingPx = gr.dp(16),
                verticalSpacingPx = gr.dp(20),
                paddingStartPx = gr.dp(48),
                paddingTopPx = gr.dp(32),
                paddingEndPx = gr.dp(48),
                paddingBottomPx = gr.dp(48),
                spanSizeLookup = gAdapter.spanSizeLookup { gr.currentSpanCount }
            )
        }
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)

        viewLifecycleOwner.lifecycleScope.launch {
            viewLifecycleOwner.repeatOnLifecycle(Lifecycle.State.STARTED) {
                launch {
                    themeController.tokens.collect { tokens ->
                        applyTheme(tokens)
                    }
                }
                launch {
                    viewModel.movieWatchedStatus.collect { status ->
                        latestMovieWatched = status
                    }
                }
                launch {
                    combine(
                        viewModel.uiState,
                        viewModel.modernHomePresentation
                    ) { ui, presentation -> ui to presentation }.collect { (ui, presentation) ->
                        latestUiState = ui
                        renderState(ui, presentation.rows.list)
                    }
                }
            }
        }
    }

    override fun onResume() {
        super.onResume()
        viewModel.beginShuffleHomeVisit()
        viewModel.refreshHomeCatalogsIfStale()
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        stateRegistry.saveToBundle(outState, "home_dpad")
    }

    override fun onDestroyView() {
        HomePosterScroll.reportStopped()
        heroView?.clearPendingSettle()
        verticalRowsRecycler?.adapter = null
        gridRecycler?.adapter = null
        rootContainer = null
        heroView = null
        verticalRowsRecycler = null
        gridRecycler = null
        loadingView = null
        errorView = null
        super.onDestroyView()
    }

    private fun applyTheme(tokens: NuvioNativeThemeTokens) {
        rootContainer?.setBackgroundColor(tokens.background)
        heroView?.applyTheme(tokens)
        loadingView?.applyTheme(tokens)
    }

    private fun renderState(ui: HomeUiState, carouselRows: List<HeroCarouselRow>) {
        val ctx = context ?: return
        val tokens = themeController.tokens.value

        if (ui.error != null && carouselRows.isEmpty() && ui.gridItems.isEmpty()) {
            loadingView?.visibility = View.GONE
            errorView?.visibility = View.VISIBLE
            errorView?.bind(
                title = ctx.getString(R.string.web_status_error),
                message = ui.error,
                retryLabel = ctx.getString(R.string.action_retry),
                tokens = tokens,
                onRetry = { viewModel.onEvent(HomeEvent.OnRetry) }
            )
            return
        }
        errorView?.visibility = View.GONE

        val hasData = carouselRows.isNotEmpty() || ui.gridItems.isNotEmpty()
        loadingView?.visibility = if (ui.isLoading && !hasData) View.VISIBLE else View.GONE

        val layout = ui.homeLayout
        if (activeLayout != layout) {
            activeLayout = layout
            when (layout) {
                HomeLayout.MODERN -> {
                    heroView?.visibility = if (ui.heroSectionEnabled) View.VISIBLE else View.GONE
                    verticalRowsRecycler?.visibility = View.VISIBLE
                    gridRecycler?.visibility = View.GONE
                    val topOffset = if (ui.heroSectionEnabled) ctx.dp(330) else ctx.dp(32)
                    (verticalRowsRecycler?.layoutParams as? FrameLayout.LayoutParams)?.let { lp ->
                        lp.topMargin = topOffset
                        verticalRowsRecycler?.layoutParams = lp
                    }
                }
                HomeLayout.CLASSIC -> {
                    heroView?.visibility = View.GONE
                    verticalRowsRecycler?.visibility = View.VISIBLE
                    gridRecycler?.visibility = View.GONE
                    (verticalRowsRecycler?.layoutParams as? FrameLayout.LayoutParams)?.let { lp ->
                        lp.topMargin = ctx.dp(24)
                        verticalRowsRecycler?.layoutParams = lp
                    }
                }
                HomeLayout.GRID -> {
                    heroView?.visibility = View.GONE
                    verticalRowsRecycler?.visibility = View.GONE
                    gridRecycler?.visibility = View.VISIBLE
                }
            }
        }

        if (layout == HomeLayout.GRID) {
            val gAdapter = gridAdapter ?: return
            gAdapter.cardWidthPx = ctx.dp(ui.posterCardWidthDp)
            gAdapter.cardHeightPx = ctx.dp(ui.posterCardHeightDp)
            gAdapter.cornerRadiusPx = ctx.dpF(ui.posterCardCornerRadiusDp.toFloat())
            gAdapter.showLabels = ui.posterLabelsEnabled
            gAdapter.submitGridItems(ui.gridItems)
        } else {
            val rAdapter = rowsAdapter ?: return
            rAdapter.updateMetrics(
                DpadHomeRowsAdapter.RowMetrics(
                    portraitWidthPx = ctx.dp(ui.posterCardWidthDp),
                    portraitHeightPx = ctx.dp(ui.posterCardHeightDp),
                    landscapeWidthPx = ctx.dp(248),
                    landscapeHeightPx = ctx.dp(140),
                    cwWidthPx = ctx.dp(248),
                    cwHeightPx = ctx.dp(140),
                    cornerRadiusPx = ctx.dpF(ui.posterCardCornerRadiusDp.toFloat()),
                    showLabels = ui.posterLabelsEnabled,
                    useLandscapePosters = ui.modernLandscapePostersEnabled
                )
            )
            rAdapter.submitRows(carouselRows)
            if (!initialHeroRendered && layout == HomeLayout.MODERN) {
                carouselRows.firstOrNull()?.items?.list?.firstOrNull()?.heroPreview?.let { preview ->
                    heroView?.bindPreview(preview, viewLifecycleOwner.lifecycleScope, imageViewport, immediate = true)
                    initialHeroRendered = true
                }
            }
        }
    }

    private fun handleModernItemClick(item: ModernCarouselItem) {
        val nav = requireAppNavigator()
        when (val payload = item.payload) {
            is ModernPayload.Catalog -> {
                nav.navigate(
                    NavDestination.Detail(
                        itemId = payload.itemId,
                        itemType = payload.itemType,
                        addonBaseUrl = payload.addonBaseUrl,
                        heroBackdropUrl = item.heroPreview.backdrop
                    )
                )
            }
            is ModernPayload.CollectionFolder -> {
                nav.navigate(NavDestination.FolderDetail(payload.collectionId, payload.folderId))
            }
            is ModernPayload.ContinueWatching -> {
                val cw = payload.item
                if (latestUiState.continueWatchingClickAction.opensDetails(cw)) {
                    navigateToContinueWatchingDetails(cw)
                } else {
                    navigateToContinueWatchingStream(cw)
                }
            }
        }
    }

    private fun handleModernItemLongClick(item: ModernCarouselItem) {
        when (val payload = item.payload) {
            is ModernPayload.ContinueWatching -> showContinueWatchingOptionsDialog(payload.item)
            is ModernPayload.Catalog -> item.metaPreview?.let { showPosterOptionsDialog(it, payload.addonBaseUrl) }
            else -> Unit
        }
    }

    private fun navigateToContinueWatchingDetails(cw: ContinueWatchingItem) {
        val nav = requireAppNavigator()
        when (cw) {
            is ContinueWatchingItem.InProgress -> nav.navigate(
                NavDestination.Detail(
                    itemId = cw.progress.contentId,
                    itemType = cw.progress.contentType,
                    heroBackdropUrl = cw.progress.backdrop
                )
            )
            is ContinueWatchingItem.NextUp -> nav.navigate(
                NavDestination.Detail(
                    itemId = cw.info.contentId,
                    itemType = cw.info.contentType,
                    heroBackdropUrl = cw.info.backdrop
                )
            )
        }
    }

    private fun navigateToContinueWatchingStream(
        cw: ContinueWatchingItem,
        manualSelection: Boolean = false,
        startFromBeginning: Boolean = false
    ) {
        val nav = requireAppNavigator()
        val dest = when (cw) {
            is ContinueWatchingItem.InProgress -> NavDestination.Stream(
                videoId = cw.progress.videoId,
                contentType = cw.progress.contentType,
                title = cw.progress.name,
                poster = cw.progress.poster,
                backdrop = cw.progress.backdrop,
                logo = cw.progress.logo,
                season = cw.progress.season,
                episode = cw.progress.episode,
                episodeName = cw.progress.episodeTitle,
                contentId = cw.progress.contentId,
                contentName = cw.progress.name,
                manualSelection = manualSelection,
                returnToDetailOnBack = cw.progress.contentType.equals("series", ignoreCase = true),
                returnToHomeOnBack = true,
                startFromBeginning = startFromBeginning,
                contentLanguage = cw.contentLanguage
            )
            is ContinueWatchingItem.NextUp -> NavDestination.Stream(
                videoId = cw.info.videoId,
                contentType = cw.info.contentType,
                title = cw.info.name,
                poster = cw.info.poster,
                backdrop = cw.info.backdrop,
                logo = cw.info.logo,
                season = cw.info.season,
                episode = cw.info.episode,
                episodeName = cw.info.episodeTitle,
                contentId = cw.info.contentId,
                contentName = cw.info.name,
                manualSelection = manualSelection,
                returnToDetailOnBack = true,
                returnToHomeOnBack = true,
                startFromBeginning = startFromBeginning,
                contentLanguage = cw.info.contentLanguage
            )
        }
        nav.navigate(dest)
    }

    private fun showContinueWatchingOptionsDialog(cw: ContinueWatchingItem) {
        val ctx = context ?: return
        val nav = requireAppNavigator()
        val tokens = themeController.tokens.value
        val title = when (cw) {
            is ContinueWatchingItem.InProgress -> cw.progress.name
            is ContinueWatchingItem.NextUp -> cw.info.name
        }
        val choices = buildList {
            add(TvChoiceItem("details", ctx.getString(R.string.cw_action_go_to_details)))
            add(TvChoiceItem("manual_play", ctx.getString(R.string.play_manually)))
            if (cw is ContinueWatchingItem.InProgress) {
                add(TvChoiceItem("restart", ctx.getString(R.string.cw_action_start_from_beginning)))
            }
            if (cw.canMarkWatched()) {
                add(TvChoiceItem("mark_watched", ctx.getString(R.string.hero_mark_watched)))
            }
            add(TvChoiceItem("remove", ctx.getString(R.string.cw_action_remove), destructive = true))
        }
        lateinit var dialogView: View
        dialogView = TvChoiceListDialog.buildView(
            context = ctx,
            title = title,
            items = choices,
            tokens = tokens,
            onSelect = { selected ->
                nav.dismissModalOverlay(dialogView)
                when (selected.id) {
                    "details" -> navigateToContinueWatchingDetails(cw)
                    "manual_play" -> navigateToContinueWatchingStream(cw, manualSelection = true)
                    "restart" -> navigateToContinueWatchingStream(cw, startFromBeginning = true)
                    "mark_watched" -> viewModel.onEvent(HomeEvent.OnMarkContinueWatchingWatched(cw))
                    "remove" -> when (cw) {
                        is ContinueWatchingItem.InProgress -> viewModel.onEvent(
                            HomeEvent.OnRemoveContinueWatching(
                                contentId = cw.progress.contentId,
                                season = cw.progress.season,
                                episode = cw.progress.episode,
                                isNextUp = false
                            )
                        )
                        is ContinueWatchingItem.NextUp -> viewModel.onEvent(
                            HomeEvent.OnRemoveContinueWatching(
                                contentId = cw.info.contentId,
                                season = cw.info.season,
                                episode = cw.info.episode,
                                isNextUp = true
                            )
                        )
                    }
                }
            },
            onDismiss = { nav.dismissModalOverlay(dialogView) }
        )
        nav.showModalOverlay(dialogView)
    }

    private fun showPosterOptionsDialog(item: MetaPreview, addonBaseUrl: String) {
        val ctx = context ?: return
        val nav = requireAppNavigator()
        val tokens = themeController.tokens.value
        val choices = listOf(
            TvChoiceItem("details", ctx.getString(R.string.cw_action_go_to_details))
        )
        lateinit var dialogView: View
        dialogView = TvChoiceListDialog.buildView(
            context = ctx,
            title = item.name,
            items = choices,
            tokens = tokens,
            onSelect = {
                nav.dismissModalOverlay(dialogView)
                nav.navigate(
                    NavDestination.Detail(
                        itemId = item.id,
                        itemType = item.apiType,
                        addonBaseUrl = addonBaseUrl
                    )
                )
            },
            onDismiss = { nav.dismissModalOverlay(dialogView) }
        )
        nav.showModalOverlay(dialogView)
    }
}
