package com.nuvio.tv.ui.dpad.screens.library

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
import com.nuvio.tv.domain.model.LibraryEntry
import com.nuvio.tv.domain.model.LibraryListTab
import com.nuvio.tv.domain.model.localizedTitle
import com.nuvio.tv.ui.dpad.adapter.DpadCardAdapterFactory
import com.nuvio.tv.ui.dpad.container.DpadGridRecyclerView
import com.nuvio.tv.ui.dpad.container.DpadRowRecyclerView
import com.nuvio.tv.ui.dpad.navigation.NavDestination
import com.nuvio.tv.ui.dpad.navigation.requireAppNavigator
import com.nuvio.tv.ui.dpad.pool.DpadPoolManager
import com.nuvio.tv.ui.dpad.theme.NativeThemeController
import com.nuvio.tv.ui.dpad.theme.NuvioNativeThemeTokens
import com.nuvio.tv.ui.dpad.widgets.TvEmptyStateView
import com.nuvio.tv.ui.dpad.widgets.TvFilterChipView
import com.nuvio.tv.ui.dpad.widgets.TvLoadingIndicatorView
import com.nuvio.tv.ui.dpad.widgets.applyTvFont
import com.nuvio.tv.ui.dpad.widgets.dp
import com.nuvio.tv.ui.dpad.widgets.dpF
import com.nuvio.tv.ui.leanback.adapter.LeanbackUniversalAdapter
import com.nuvio.tv.ui.leanback.model.LeanbackCardItem
import com.nuvio.tv.ui.screens.library.LibraryTypeTab
import com.nuvio.tv.ui.screens.library.LibraryUiState
import com.nuvio.tv.ui.screens.library.LibraryViewModel
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.launch
import javax.inject.Inject

/**
 * Pure Android View + [DpadGridRecyclerView] Library Screen (replaces `LibraryScreen.kt` 1,633 LOC).
 * Features horizontal list/type filter chips ([DpadRowRecyclerView]) and 60fps adaptive poster grid
 * sharing a screen-scoped [DpadPoolManager] pool.
 */
@AndroidEntryPoint
class DpadLibraryFragment : Fragment() {

    private val viewModel: LibraryViewModel by viewModels()

    @Inject
    lateinit var themeController: NativeThemeController

    private val sharedPool by lazy { DpadPoolManager.createGridPool() }

    private var rootLayout: LinearLayout? = null
    private var headerTitle: TextView? = null
    private var listTabsRow: DpadRowRecyclerView? = null
    private var typeTabsRow: DpadRowRecyclerView? = null
    private var gridView: DpadGridRecyclerView? = null
    private var emptyView: TvEmptyStateView? = null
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
            text = ctx.getString(R.string.library_title)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 26f)
            setPaddingRelative(dp(48), dp(28), dp(48), dp(10))
        }
        headerTitle = title
        root.addView(title)

        val listsRow = DpadRowRecyclerView(ctx).apply {
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(48))
            configureAlignmentAndSpacing(
                startPaddingPx = dp(48),
                endPaddingPx = dp(48),
                verticalPaddingPx = dp(4),
                itemSpacingPx = dp(10)
            )
            onNavigateStartEdge = { requireAppNavigator().openSidebar() }
        }
        listTabsRow = listsRow
        root.addView(listsRow)

        val typesRow = DpadRowRecyclerView(ctx).apply {
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(48))
            configureAlignmentAndSpacing(
                startPaddingPx = dp(48),
                endPaddingPx = dp(48),
                verticalPaddingPx = dp(4),
                itemSpacingPx = dp(10)
            )
            onNavigateStartEdge = { requireAppNavigator().openSidebar() }
        }
        typeTabsRow = typesRow
        root.addView(typesRow)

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
                paddingTopPx = dp(18),
                paddingEndPx = dp(48),
                paddingBottomPx = dp(48)
            )
            onNavigateStartEdge = { requireAppNavigator().openSidebar() }
        }
        gridView = grid
        bodyFrame.addView(grid)

        val empty = TvEmptyStateView(ctx).apply {
            layoutParams = FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT
            )
            visibility = View.GONE
        }
        emptyView = empty
        bodyFrame.addView(empty)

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
            onItemFocused = { _, card ->
                val entry = card.payload as? LibraryEntry ?: return@create
                viewModel.prefetchMetaOnFocus(entry.id, entry.type)
            },
            onItemClick = { card ->
                val entry = card.payload as? LibraryEntry ?: return@create
                requireAppNavigator().navigate(
                    NavDestination.Detail(
                        itemId = entry.id,
                        itemType = entry.type,
                        addonBaseUrl = entry.addonBaseUrl,
                        heroBackdropUrl = viewModel.getCachedBackdrop(entry.id, entry.type)
                    )
                )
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
        listTabsRow?.adapter = null
        typeTabsRow?.adapter = null
        rootLayout = null
        headerTitle = null
        listTabsRow = null
        typeTabsRow = null
        gridView = null
        emptyView = null
        loadingView = null
        super.onDestroyView()
    }

    private fun applyTheme(tokens: NuvioNativeThemeTokens) {
        rootLayout?.setBackgroundColor(tokens.background)
        headerTitle?.setTextColor(tokens.textPrimary)
        headerTitle?.applyTvFont(tokens, bold = true)
        loadingView?.applyTheme(tokens)
    }

    private fun renderState(ui: LibraryUiState) {
        val ctx = context ?: return
        val tokens = themeController.tokens.value

        listTabsRow?.visibility = if (ui.listTabs.size > 1) View.VISIBLE else View.GONE
        if (ui.listTabs.size > 1) {
            listTabsRow?.adapter = ListTabAdapter(ui.listTabs, ui.selectedListKey, tokens) { tab ->
                viewModel.onSelectListTab(tab.key)
            }
        }

        typeTabsRow?.visibility = if (ui.availableTypeTabs.size > 1) View.VISIBLE else View.GONE
        if (ui.availableTypeTabs.size > 1) {
            typeTabsRow?.adapter = TypeTabAdapter(ui.availableTypeTabs, ui.selectedTypeTab, tokens) { tab ->
                viewModel.onSelectTypeTab(tab)
            }
        }

        val items = ui.visibleItems
        loadingView?.visibility = if (ui.isLoading && items.isEmpty()) View.VISIBLE else View.GONE
        emptyView?.visibility = if (!ui.isLoading && items.isEmpty()) View.VISIBLE else View.GONE
        if (items.isEmpty() && !ui.isLoading) {
            emptyView?.bind(
                title = ctx.getString(R.string.library_empty_title),
                subtitle = ctx.getString(R.string.library_empty_local_hint),
                tokens = tokens
            )
        }
        gridAdapter?.updateConfig(
            newWidthPx = ctx.dp(126),
            newHeightPx = ctx.dp(189),
            newRadiusPx = ctx.dpF(12f),
            newShowLabels = true,
            newThemeStyle = tokens.toDpadThemeStyle()
        )
        gridAdapter?.submitItems(
            items.map { entry ->
                LeanbackCardItem.Poster(
                    key = "${entry.type}_${entry.id}",
                    title = entry.name,
                    imageUrl = entry.poster,
                    fallbackImageUrl = entry.background,
                    payload = entry
                )
            }
        )
    }

    private class ListTabAdapter(
        private val tabs: List<LibraryListTab>,
        private val selectedKey: String?,
        private val tokens: NuvioNativeThemeTokens,
        private val onSelect: (LibraryListTab) -> Unit
    ) : RecyclerView.Adapter<RecyclerView.ViewHolder>() {
        override fun getItemCount(): Int = tabs.size
        override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): RecyclerView.ViewHolder =
            object : RecyclerView.ViewHolder(TvFilterChipView(parent.context)) {}
        override fun onBindViewHolder(holder: RecyclerView.ViewHolder, position: Int) {
            val tab = tabs[position]
            val chip = holder.itemView as TvFilterChipView
            chip.applyTheme(tokens)
            chip.isChipSelected = tab.key == selectedKey
            chip.setLabel(tab.localizedTitle(holder.itemView.context))
            chip.setOnClickListener { onSelect(tab) }
        }
    }

    private class TypeTabAdapter(
        private val tabs: List<LibraryTypeTab>,
        private val selected: LibraryTypeTab?,
        private val tokens: NuvioNativeThemeTokens,
        private val onSelect: (LibraryTypeTab) -> Unit
    ) : RecyclerView.Adapter<RecyclerView.ViewHolder>() {
        override fun getItemCount(): Int = tabs.size
        override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): RecyclerView.ViewHolder =
            object : RecyclerView.ViewHolder(TvFilterChipView(parent.context)) {}
        override fun onBindViewHolder(holder: RecyclerView.ViewHolder, position: Int) {
            val tab = tabs[position]
            val chip = holder.itemView as TvFilterChipView
            chip.applyTheme(tokens)
            chip.isChipSelected = tab.key == selected?.key
            chip.setLabel(tab.label)
            chip.setOnClickListener { onSelect(tab) }
        }
    }
}
