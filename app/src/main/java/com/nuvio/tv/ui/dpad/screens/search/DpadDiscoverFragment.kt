package com.nuvio.tv.ui.dpad.screens.search

import android.os.Bundle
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
import com.nuvio.tv.ui.dpad.widgets.TvFilterChipView
import com.nuvio.tv.ui.dpad.widgets.TvLoadingIndicatorView
import com.nuvio.tv.ui.dpad.widgets.applyTvFont
import com.nuvio.tv.ui.dpad.widgets.dp
import com.nuvio.tv.ui.dpad.widgets.dpF
import com.nuvio.tv.ui.leanback.adapter.LeanbackUniversalAdapter
import com.nuvio.tv.ui.leanback.model.LeanbackCardItem
import com.nuvio.tv.ui.screens.search.DiscoverCatalog
import com.nuvio.tv.ui.screens.search.SearchEvent
import com.nuvio.tv.ui.screens.search.SearchUiState
import com.nuvio.tv.ui.screens.search.SearchViewModel
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.launch
import javax.inject.Inject

/**
 * Pure Android View + [DpadGridRecyclerView] Discover Screen.
 * Replaces `DiscoverScreen.kt` + `LeanbackDiscoverGrid.kt`.
 */
@AndroidEntryPoint
class DpadDiscoverFragment : Fragment() {

    private val viewModel: SearchViewModel by viewModels()

    @Inject
    lateinit var themeController: NativeThemeController

    private val sharedPool by lazy { DpadPoolManager.createGridPool() }

    private var rootLayout: LinearLayout? = null
    private var headerTitle: TextView? = null
    private var typeRow: DpadRowRecyclerView? = null
    private var catalogRow: DpadRowRecyclerView? = null
    private var genreRow: DpadRowRecyclerView? = null
    private var gridView: DpadGridRecyclerView? = null
    private var loadingView: TvLoadingIndicatorView? = null
    private var gridAdapter: LeanbackUniversalAdapter? = null

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View {
        val ctx = requireContext()
        val root = LinearLayout(ctx).apply {
            orientation = LinearLayout.VERTICAL
            layoutParams = ViewGroup.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT
            )
            clipChildren = false
            clipToPadding = false
        }
        rootLayout = root

        val title = TextView(ctx).apply {
            text = ctx.getString(R.string.nav_discover)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 26f)
            setPaddingRelative(dp(48), dp(24), dp(48), dp(8))
        }
        headerTitle = title
        root.addView(title)

        fun createFilterBar(): DpadRowRecyclerView = DpadRowRecyclerView(ctx).apply {
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(46))
            configureAlignmentAndSpacing(
                startPaddingPx = dp(48),
                endPaddingPx = dp(48),
                verticalPaddingPx = dp(4),
                itemSpacingPx = dp(10)
            )
            onNavigateStartEdge = { requireAppNavigator().openSidebar() }
        }

        typeRow = createFilterBar().also { root.addView(it) }
        catalogRow = createFilterBar().also { root.addView(it) }
        genreRow = createFilterBar().also { root.addView(it) }

        val bodyFrame = FrameLayout(ctx).apply {
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f)
            clipChildren = false
            clipToPadding = false
        }
        val grid = DpadGridRecyclerView(ctx).apply {
            layoutParams = FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT
            )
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
            onNavigateStartEdge = { requireAppNavigator().openSidebar() }
            onLoadMore = { viewModel.onEvent(SearchEvent.LoadNextDiscoverResults) }
        }
        gridView = grid
        bodyFrame.addView(grid)

        val loading = TvLoadingIndicatorView(ctx).apply {
            layoutParams = FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT,
                ViewGroup.LayoutParams.WRAP_CONTENT,
                Gravity.CENTER
            )
            visibility = View.GONE
        }
        loadingView = loading
        bodyFrame.addView(loading)
        root.addView(bodyFrame)

        val adapter = DpadCardAdapterFactory.create(
            cardWidthPx = ctx.dp(126),
            cardHeightPx = ctx.dp(189),
            cornerRadiusPx = ctx.dpF(12f),
            showLabels = true,
            tokensProvider = { themeController.tokens.value },
            onItemClick = { card ->
                val item = card.payload as? MetaPreview ?: return@create
                val activeCat = viewModel.uiState.value.discoverCatalogs
                    .firstOrNull { it.key == viewModel.uiState.value.selectedDiscoverCatalogKey }
                requireAppNavigator().navigate(
                    NavDestination.Detail(item.id, item.apiType, activeCat?.addonBaseUrl)
                )
            },
            onLoadMore = { viewModel.onEvent(SearchEvent.LoadNextDiscoverResults) }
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
                    themeController.tokens.collect { tokens -> applyTheme(tokens) }
                }
                launch {
                    viewModel.uiState.collect { ui -> renderState(ui) }
                }
            }
        }
    }

    override fun onDestroyView() {
        gridView?.adapter = null
        typeRow?.adapter = null
        catalogRow?.adapter = null
        genreRow?.adapter = null
        rootLayout = null
        headerTitle = null
        typeRow = null
        catalogRow = null
        genreRow = null
        gridView = null
        loadingView = null
        super.onDestroyView()
    }

    private fun applyTheme(tokens: NuvioNativeThemeTokens) {
        rootLayout?.setBackgroundColor(tokens.background)
        headerTitle?.setTextColor(tokens.textPrimary)
        headerTitle?.applyTvFont(tokens, bold = true)
        loadingView?.applyTheme(tokens)
    }

    private fun renderState(ui: SearchUiState) {
        val ctx = context ?: return
        val tokens = themeController.tokens.value

        val types = ui.discoverCatalogs.map { it.type }.distinct().ifEmpty { listOf("movie", "series") }
        typeRow?.adapter = SimpleChipAdapter(
            labels = types.map { it to it.replaceFirstChar { c -> c.uppercase() } },
            selectedId = ui.selectedDiscoverType,
            tokens = tokens
        ) { selectedType -> viewModel.onEvent(SearchEvent.SelectDiscoverType(selectedType)) }

        val catalogsForType: List<DiscoverCatalog> = ui.discoverCatalogs.filter { it.type == ui.selectedDiscoverType }
        catalogRow?.visibility = if (catalogsForType.isNotEmpty()) View.VISIBLE else View.GONE
        catalogRow?.adapter = SimpleChipAdapter(
            labels = catalogsForType.map { it.key to it.catalogName },
            selectedId = ui.selectedDiscoverCatalogKey,
            tokens = tokens
        ) { key -> viewModel.onEvent(SearchEvent.SelectDiscoverCatalog(key)) }

        val activeCat = catalogsForType.firstOrNull { it.key == ui.selectedDiscoverCatalogKey }
        val genres = activeCat?.genres.orEmpty()
        genreRow?.visibility = if (genres.isNotEmpty()) View.VISIBLE else View.GONE
        if (genres.isNotEmpty()) {
            val genrePairs = listOf("" to ctx.getString(R.string.library_type_all)) + genres.map { it to it }
            genreRow?.adapter = SimpleChipAdapter(
                labels = genrePairs,
                selectedId = ui.selectedDiscoverGenre.orEmpty(),
                tokens = tokens
            ) { g -> viewModel.onEvent(SearchEvent.SelectDiscoverGenre(g.takeIf { it.isNotBlank() })) }
        }

        loadingView?.visibility = if (ui.discoverLoading && ui.discoverResults.isEmpty()) View.VISIBLE else View.GONE
        gridAdapter?.updateConfig(
            newWidthPx = ctx.dp(ui.posterCardWidthDp),
            newHeightPx = ctx.dp(ui.posterCardHeightDp),
            newRadiusPx = ctx.dpF(ui.posterCardCornerRadiusDp.toFloat()),
            newShowLabels = ui.posterLabelsEnabled,
            newThemeStyle = tokens.toDpadThemeStyle()
        )
        gridAdapter?.submitItems(
            ui.discoverResults.map { p ->
                LeanbackCardItem.Poster(
                    key = "disc_${p.id}",
                    title = p.name,
                    imageUrl = p.poster,
                    fallbackImageUrl = p.background,
                    badgeText = p.imdbRating?.let { "★ %.1f".format(it) },
                    payload = p
                )
            }
        )
    }

    private class SimpleChipAdapter(
        private val labels: List<Pair<String, String>>,
        private val selectedId: String?,
        private val tokens: NuvioNativeThemeTokens,
        private val onSelect: (String) -> Unit
    ) : RecyclerView.Adapter<RecyclerView.ViewHolder>() {
        override fun getItemCount(): Int = labels.size
        override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): RecyclerView.ViewHolder =
            object : RecyclerView.ViewHolder(TvFilterChipView(parent.context)) {}
        override fun onBindViewHolder(holder: RecyclerView.ViewHolder, position: Int) {
            val (id, text) = labels[position]
            val chip = holder.itemView as TvFilterChipView
            chip.applyTheme(tokens)
            chip.isChipSelected = id == selectedId
            chip.setLabel(text)
            chip.setOnClickListener { onSelect(id) }
        }
    }
}
