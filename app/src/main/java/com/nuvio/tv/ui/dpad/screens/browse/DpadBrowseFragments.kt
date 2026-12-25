package com.nuvio.tv.ui.dpad.screens.browse

import android.os.Bundle
import android.text.TextUtils
import android.util.TypedValue
import android.view.Gravity
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.TextView
import androidx.fragment.app.Fragment
import androidx.fragment.app.viewModels
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import androidx.recyclerview.widget.RecyclerView
import com.nuvio.tv.R
import com.nuvio.tv.domain.model.MetaPreview
import com.nuvio.tv.ui.dpad.adapter.DpadCardAdapterFactory
import com.nuvio.tv.ui.dpad.container.DpadGridRecyclerView
import com.nuvio.tv.ui.dpad.container.DpadRowRecyclerView
import com.nuvio.tv.ui.dpad.navigation.NavDestination
import com.nuvio.tv.ui.dpad.navigation.requireAppNavigator
import com.nuvio.tv.ui.dpad.pool.DpadPoolManager
import com.nuvio.tv.ui.dpad.theme.NativeThemeController
import com.nuvio.tv.ui.dpad.theme.NuvioNativeThemeTokens
import com.nuvio.tv.ui.dpad.widgets.TvErrorStateView
import com.nuvio.tv.ui.dpad.widgets.TvFilterChipView
import com.nuvio.tv.ui.dpad.widgets.TvLoadingIndicatorView
import com.nuvio.tv.ui.dpad.widgets.applyTvFont
import com.nuvio.tv.ui.dpad.widgets.dp
import com.nuvio.tv.ui.dpad.widgets.dpF
import com.nuvio.tv.ui.leanback.adapter.LeanbackUniversalAdapter
import com.nuvio.tv.ui.leanback.model.LeanbackCardItem
import com.nuvio.tv.ui.screens.cast.CastDetailUiState
import com.nuvio.tv.ui.screens.cast.CastDetailViewModel
import com.nuvio.tv.ui.screens.collection.FolderDetailViewModel
import com.nuvio.tv.ui.screens.home.HomeEvent
import com.nuvio.tv.ui.screens.home.HomeViewModel
import com.nuvio.tv.ui.screens.tmdb.TmdbEntityBrowseUiState
import com.nuvio.tv.ui.screens.tmdb.TmdbEntityBrowseViewModel
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.launch
import javax.inject.Inject

/**
 * Pure [DpadGridRecyclerView] Catalog See-All screen (replaces `CatalogSeeAllScreen` + `LeanbackCatalogSeeAllScreen`).
 */
@AndroidEntryPoint
class DpadCatalogSeeAllFragment : Fragment() {

    private val viewModel: HomeViewModel by viewModels()

    @Inject
    lateinit var themeController: NativeThemeController

    private val sharedPool by lazy { DpadPoolManager.createGridPool() }
    private var rootLayout: LinearLayout? = null
    private var titleView: TextView? = null
    private var gridView: DpadGridRecyclerView? = null
    private var gridAdapter: LeanbackUniversalAdapter? = null

    override fun onCreateView(inflater: LayoutInflater, container: ViewGroup?, savedInstanceState: Bundle?): View {
        val ctx = requireContext()
        val catalogId = arguments?.getString("catalogId").orEmpty()
        val addonId = arguments?.getString("addonId").orEmpty()
        val apiType = arguments?.getString("type").orEmpty()

        val root = LinearLayout(ctx).apply {
            orientation = LinearLayout.VERTICAL
            layoutParams = ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT)
        }
        rootLayout = root

        titleView = TextView(ctx).apply {
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 24f)
            setPaddingRelative(dp(48), dp(28), dp(48), dp(12))
        }.also { root.addView(it) }

        val grid = DpadGridRecyclerView(ctx).apply {
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f)
            setRecycledViewPool(sharedPool)
            configureGrid(
                spanCount = 6,
                horizontalSpacingPx = dp(16),
                verticalSpacingPx = dp(20),
                paddingStartPx = dp(48),
                paddingTopPx = dp(12),
                paddingEndPx = dp(48),
                paddingBottomPx = dp(48)
            )
            onNavigateBack = { requireAppNavigator().popBackStack(); true }
            onLoadMore = { viewModel.onEvent(HomeEvent.OnLoadMoreCatalog(catalogId, addonId, apiType)) }
        }
        gridView = grid
        root.addView(grid)

        val adapter = DpadCardAdapterFactory.create(
            cardWidthPx = ctx.dp(126),
            cardHeightPx = ctx.dp(189),
            cornerRadiusPx = ctx.dpF(12f),
            showLabels = true,
            tokensProvider = { themeController.tokens.value },
            onItemClick = { card ->
                val item = card.payload as? MetaPreview ?: return@create
                val addonUrl = viewModel.fullCatalogRows.value
                    .firstOrNull { it.catalogId == catalogId && it.addonId == addonId }?.addonBaseUrl
                requireAppNavigator().navigate(NavDestination.Detail(item.id, item.apiType, addonUrl))
            }
        )
        gridAdapter = adapter
        grid.adapter = adapter
        return root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        val catalogId = arguments?.getString("catalogId").orEmpty()
        val addonId = arguments?.getString("addonId").orEmpty()
        viewLifecycleOwner.lifecycleScope.launch {
            viewLifecycleOwner.repeatOnLifecycle(Lifecycle.State.STARTED) {
                launch {
                    themeController.tokens.collect { t ->
                        rootLayout?.setBackgroundColor(t.background)
                        titleView?.setTextColor(t.textPrimary)
                        titleView?.applyTvFont(t, bold = true)
                    }
                }
                launch {
                    viewModel.fullCatalogRows.collect { rows ->
                        val match = rows.firstOrNull { it.catalogId == catalogId && it.addonId == addonId }
                        titleView?.text = match?.catalogName ?: catalogId
                        val items = match?.items.orEmpty()
                        gridAdapter?.submitItems(items.map { p ->
                            LeanbackCardItem.Poster(
                                key = "seeall_${p.id}",
                                title = p.name,
                                imageUrl = p.poster,
                                fallbackImageUrl = p.background,
                                badgeText = p.imdbRating?.let { "★ %.1f".format(it) },
                                payload = p
                            )
                        })
                    }
                }
            }
        }
    }

    override fun onDestroyView() {
        gridView?.adapter = null
        super.onDestroyView()
    }
}

/**
 * Pure [DpadRowRecyclerView] + [DpadGridRecyclerView] Folder Detail screen
 * (replaces `FolderDetailScreen` + `LeanbackFolderDetailScreen`).
 */
@AndroidEntryPoint
class DpadFolderDetailFragment : Fragment() {

    private val viewModel: FolderDetailViewModel by viewModels()

    @Inject
    lateinit var themeController: NativeThemeController

    private val sharedPool by lazy { DpadPoolManager.createGridPool() }
    private var rootLayout: LinearLayout? = null
    private var titleView: TextView? = null
    private var tabsRow: DpadRowRecyclerView? = null
    private var gridView: DpadGridRecyclerView? = null
    private var gridAdapter: LeanbackUniversalAdapter? = null

    override fun onCreateView(inflater: LayoutInflater, container: ViewGroup?, savedInstanceState: Bundle?): View {
        val ctx = requireContext()
        val root = LinearLayout(ctx).apply {
            orientation = LinearLayout.VERTICAL
            layoutParams = ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT)
        }
        rootLayout = root

        titleView = TextView(ctx).apply {
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 24f)
            setPaddingRelative(dp(48), dp(24), dp(48), dp(10))
        }.also { root.addView(it) }

        tabsRow = DpadRowRecyclerView(ctx).apply {
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(48))
            configureAlignmentAndSpacing(dp(48), dp(48), dp(4), dp(10))
        }.also { root.addView(it) }

        val grid = DpadGridRecyclerView(ctx).apply {
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f)
            setRecycledViewPool(sharedPool)
            configureGrid(
                spanCount = 6,
                horizontalSpacingPx = dp(16),
                verticalSpacingPx = dp(20),
                paddingStartPx = dp(48),
                paddingTopPx = dp(14),
                paddingEndPx = dp(48),
                paddingBottomPx = dp(48)
            )
            onNavigateBack = { requireAppNavigator().popBackStack(); true }
            onLoadMore = { viewModel.loadMoreItems(viewModel.uiState.value.selectedTabIndex) }
        }
        gridView = grid
        root.addView(grid)

        val adapter = DpadCardAdapterFactory.create(
            cardWidthPx = ctx.dp(126),
            cardHeightPx = ctx.dp(189),
            cornerRadiusPx = ctx.dpF(12f),
            showLabels = true,
            tokensProvider = { themeController.tokens.value },
            onItemClick = { card ->
                val item = card.payload as? MetaPreview ?: return@create
                requireAppNavigator().navigate(NavDestination.Detail(item.id, item.apiType))
            }
        )
        gridAdapter = adapter
        grid.adapter = adapter
        return root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        viewLifecycleOwner.lifecycleScope.launch {
            viewLifecycleOwner.repeatOnLifecycle(Lifecycle.State.STARTED) {
                launch {
                    themeController.tokens.collect { t ->
                        rootLayout?.setBackgroundColor(t.background)
                        titleView?.setTextColor(t.textPrimary)
                        titleView?.applyTvFont(t, bold = true)
                    }
                }
                launch {
                    viewModel.uiState.collect { ui ->
                        val tokens = themeController.tokens.value
                        titleView?.text = ui.folder?.title ?: ui.collectionTitle
                        tabsRow?.visibility = if (ui.tabs.size > 1) View.VISIBLE else View.GONE
                        if (ui.tabs.size > 1) {
                            tabsRow?.adapter = object : RecyclerView.Adapter<RecyclerView.ViewHolder>() {
                                override fun getItemCount(): Int = ui.tabs.size
                                override fun onCreateViewHolder(parent: ViewGroup, viewType: Int) =
                                    object : RecyclerView.ViewHolder(TvFilterChipView(parent.context)) {}
                                override fun onBindViewHolder(holder: RecyclerView.ViewHolder, position: Int) {
                                    val chip = holder.itemView as TvFilterChipView
                                    chip.applyTheme(tokens)
                                    chip.isChipSelected = position == ui.selectedTabIndex
                                    chip.setLabel(ui.tabs[position].label)
                                    chip.setOnClickListener { viewModel.selectTab(position) }
                                }
                            }
                        }
                        val activeTab = ui.tabs.getOrNull(ui.selectedTabIndex)
                        val items = activeTab?.catalogRow?.items.orEmpty()
                        gridAdapter?.submitItems(items.map { p ->
                            LeanbackCardItem.Poster(
                                key = "folder_${ui.selectedTabIndex}_${p.id}",
                                title = p.name,
                                imageUrl = p.poster,
                                fallbackImageUrl = p.background,
                                badgeText = p.imdbRating?.let { "★ %.1f".format(it) },
                                payload = p
                            )
                        })
                    }
                }
            }
        }
    }

    override fun onDestroyView() {
        gridView?.adapter = null
        tabsRow?.adapter = null
        super.onDestroyView()
    }
}

/**
 * Pure [DpadGridRecyclerView] Cast Detail screen (replaces `CastDetailScreen` + `LeanbackCastDetailScreen`).
 */
@AndroidEntryPoint
class DpadCastDetailFragment : Fragment() {

    private val viewModel: CastDetailViewModel by viewModels()

    @Inject
    lateinit var themeController: NativeThemeController

    private val sharedPool by lazy { DpadPoolManager.createGridPool() }
    private var rootLayout: LinearLayout? = null
    private var nameView: TextView? = null
    private var bioView: TextView? = null
    private var gridView: DpadGridRecyclerView? = null
    private var loadingView: TvLoadingIndicatorView? = null
    private var errorView: TvErrorStateView? = null
    private var gridAdapter: LeanbackUniversalAdapter? = null

    override fun onCreateView(inflater: LayoutInflater, container: ViewGroup?, savedInstanceState: Bundle?): View {
        val ctx = requireContext()
        val root = LinearLayout(ctx).apply {
            orientation = LinearLayout.VERTICAL
            layoutParams = ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT)
        }
        rootLayout = root

        nameView = TextView(ctx).apply {
            text = viewModel.personName
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 28f)
            setPaddingRelative(dp(48), dp(28), dp(48), dp(6))
        }.also { root.addView(it) }

        bioView = TextView(ctx).apply {
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f)
            maxLines = 3
            ellipsize = TextUtils.TruncateAt.END
            setPaddingRelative(dp(48), 0, dp(48), dp(12))
        }.also { root.addView(it) }

        val frame = FrameLayout(ctx).apply {
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f)
        }
        val grid = DpadGridRecyclerView(ctx).apply {
            layoutParams = FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT)
            setRecycledViewPool(sharedPool)
            configureGrid(6, dp(16), dp(20), dp(48), dp(12), dp(48), dp(48))
            onNavigateBack = { requireAppNavigator().popBackStack(); true }
        }
        gridView = grid
        frame.addView(grid)

        loadingView = TvLoadingIndicatorView(ctx).apply {
            layoutParams = FrameLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.CENTER)
            visibility = View.GONE
        }.also { frame.addView(it) }

        errorView = TvErrorStateView(ctx).apply {
            layoutParams = FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT)
            visibility = View.GONE
        }.also { frame.addView(it) }

        root.addView(frame)

        val adapter = DpadCardAdapterFactory.create(
            cardWidthPx = ctx.dp(126),
            cardHeightPx = ctx.dp(189),
            cornerRadiusPx = ctx.dpF(12f),
            showLabels = true,
            tokensProvider = { themeController.tokens.value },
            onItemClick = { card ->
                val item = card.payload as? MetaPreview ?: return@create
                requireAppNavigator().navigate(NavDestination.Detail(item.id, item.apiType))
            }
        )
        gridAdapter = adapter
        grid.adapter = adapter
        return root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        viewLifecycleOwner.lifecycleScope.launch {
            viewLifecycleOwner.repeatOnLifecycle(Lifecycle.State.STARTED) {
                launch {
                    themeController.tokens.collect { t ->
                        rootLayout?.setBackgroundColor(t.background)
                        nameView?.setTextColor(t.textPrimary)
                        nameView?.applyTvFont(t, bold = true)
                        bioView?.setTextColor(t.textSecondary)
                        bioView?.applyTvFont(t, bold = false)
                        loadingView?.applyTheme(t)
                    }
                }
                launch {
                    viewModel.uiState.collect { state ->
                        val ctx = context ?: return@collect
                        val tokens = themeController.tokens.value
                        when (state) {
                            is CastDetailUiState.Loading -> {
                                loadingView?.visibility = View.VISIBLE
                                errorView?.visibility = View.GONE
                            }
                            is CastDetailUiState.Error -> {
                                loadingView?.visibility = View.GONE
                                errorView?.visibility = View.VISIBLE
                                errorView?.bind(ctx.getString(R.string.web_status_error), state.message, ctx.getString(R.string.action_retry), tokens) {
                                    viewModel.retry()
                                }
                            }
                            is CastDetailUiState.Success -> {
                                loadingView?.visibility = View.GONE
                                errorView?.visibility = View.GONE
                                val detail = state.personDetail
                                nameView?.text = detail.name
                                bioView?.text = detail.biography.orEmpty()
                                bioView?.visibility = if (detail.biography.isNullOrBlank()) View.GONE else View.VISIBLE
                                val credits = (detail.movieCredits + detail.tvCredits).distinctBy { it.id }
                                gridAdapter?.submitItems(credits.map { p ->
                                    LeanbackCardItem.Poster(
                                        key = "cast_credit_${p.id}",
                                        title = p.name,
                                        imageUrl = p.poster,
                                        fallbackImageUrl = p.background,
                                        badgeText = p.imdbRating?.let { "★ %.1f".format(it) },
                                        payload = p
                                    )
                                })
                            }
                        }
                    }
                }
            }
        }
    }

    override fun onDestroyView() {
        gridView?.adapter = null
        super.onDestroyView()
    }
}

/**
 * Pure [DpadGridRecyclerView] TMDB Entity Browse screen
 * (replaces `TmdbEntityBrowseScreen` + `LeanbackTmdbEntityBrowseScreen`).
 */
@AndroidEntryPoint
class DpadTmdbEntityBrowseFragment : Fragment() {

    private val viewModel: TmdbEntityBrowseViewModel by viewModels()

    @Inject
    lateinit var themeController: NativeThemeController

    private val sharedPool by lazy { DpadPoolManager.createGridPool() }
    private var rootLayout: LinearLayout? = null
    private var titleView: TextView? = null
    private var gridView: DpadGridRecyclerView? = null
    private var loadingView: TvLoadingIndicatorView? = null
    private var errorView: TvErrorStateView? = null
    private var gridAdapter: LeanbackUniversalAdapter? = null

    override fun onCreateView(inflater: LayoutInflater, container: ViewGroup?, savedInstanceState: Bundle?): View {
        val ctx = requireContext()
        val root = LinearLayout(ctx).apply {
            orientation = LinearLayout.VERTICAL
            layoutParams = ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT)
        }
        rootLayout = root

        titleView = TextView(ctx).apply {
            text = viewModel.entityName
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 26f)
            setPaddingRelative(dp(48), dp(28), dp(48), dp(12))
        }.also { root.addView(it) }

        val frame = FrameLayout(ctx).apply {
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f)
        }
        val grid = DpadGridRecyclerView(ctx).apply {
            layoutParams = FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT)
            setRecycledViewPool(sharedPool)
            configureGrid(6, dp(16), dp(20), dp(48), dp(12), dp(48), dp(48))
            onNavigateBack = { requireAppNavigator().popBackStack(); true }
        }
        gridView = grid
        frame.addView(grid)

        loadingView = TvLoadingIndicatorView(ctx).apply {
            layoutParams = FrameLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.CENTER)
            visibility = View.GONE
        }.also { frame.addView(it) }

        errorView = TvErrorStateView(ctx).apply {
            layoutParams = FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT)
            visibility = View.GONE
        }.also { frame.addView(it) }

        root.addView(frame)

        val adapter = DpadCardAdapterFactory.create(
            cardWidthPx = ctx.dp(126),
            cardHeightPx = ctx.dp(189),
            cornerRadiusPx = ctx.dpF(12f),
            showLabels = true,
            tokensProvider = { themeController.tokens.value },
            onItemClick = { card ->
                val item = card.payload as? MetaPreview ?: return@create
                requireAppNavigator().navigate(NavDestination.Detail(item.id, item.apiType))
            }
        )
        gridAdapter = adapter
        grid.adapter = adapter
        return root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        viewLifecycleOwner.lifecycleScope.launch {
            viewLifecycleOwner.repeatOnLifecycle(Lifecycle.State.STARTED) {
                launch {
                    themeController.tokens.collect { t ->
                        rootLayout?.setBackgroundColor(t.background)
                        titleView?.setTextColor(t.textPrimary)
                        titleView?.applyTvFont(t, bold = true)
                        loadingView?.applyTheme(t)
                    }
                }
                launch {
                    viewModel.uiState.collect { state ->
                        val ctx = context ?: return@collect
                        val tokens = themeController.tokens.value
                        when (state) {
                            is TmdbEntityBrowseUiState.Loading -> {
                                loadingView?.visibility = View.VISIBLE
                                errorView?.visibility = View.GONE
                            }
                            is TmdbEntityBrowseUiState.Error -> {
                                loadingView?.visibility = View.GONE
                                errorView?.visibility = View.VISIBLE
                                errorView?.bind(ctx.getString(R.string.web_status_error), state.message, ctx.getString(R.string.action_retry), tokens) {
                                    viewModel.retry()
                                }
                            }
                            is TmdbEntityBrowseUiState.Success -> {
                                loadingView?.visibility = View.GONE
                                errorView?.visibility = View.GONE
                                val allItems = state.data.rails.flatMap { it.items }.distinctBy { it.id }
                                gridAdapter?.submitItems(allItems.map { p ->
                                    LeanbackCardItem.Poster(
                                        key = "tmdb_${p.id}",
                                        title = p.name,
                                        imageUrl = p.poster,
                                        fallbackImageUrl = p.background,
                                        badgeText = p.imdbRating?.let { "★ %.1f".format(it) },
                                        payload = p
                                    )
                                })
                            }
                        }
                    }
                }
            }
        }
    }

    override fun onDestroyView() {
        gridView?.adapter = null
        super.onDestroyView()
    }
}
