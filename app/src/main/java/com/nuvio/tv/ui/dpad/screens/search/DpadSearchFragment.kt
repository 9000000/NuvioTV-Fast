package com.nuvio.tv.ui.dpad.screens.search

import android.os.Bundle
import android.text.Editable
import android.text.TextUtils
import android.text.TextWatcher
import android.util.TypedValue
import android.view.Gravity
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.view.inputmethod.EditorInfo
import android.widget.EditText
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
import com.nuvio.tv.domain.model.CatalogRow
import com.nuvio.tv.domain.model.MetaPreview
import com.nuvio.tv.ui.dpad.adapter.DpadCardAdapterFactory
import com.nuvio.tv.ui.dpad.container.DpadRowRecyclerView
import com.nuvio.tv.ui.dpad.container.DpadVerticalRecyclerView
import com.nuvio.tv.ui.dpad.icons.TvIcons
import com.nuvio.tv.ui.dpad.navigation.NavDestination
import com.nuvio.tv.ui.dpad.navigation.requireAppNavigator
import com.nuvio.tv.ui.dpad.pool.DpadPoolManager
import com.nuvio.tv.ui.dpad.theme.NativeThemeController
import com.nuvio.tv.ui.dpad.theme.NuvioNativeThemeTokens
import com.nuvio.tv.ui.dpad.widgets.TvActionButtonView
import com.nuvio.tv.ui.dpad.widgets.TvFilterChipView
import com.nuvio.tv.ui.dpad.widgets.TvLoadingIndicatorView
import com.nuvio.tv.ui.dpad.widgets.applyTvFont
import com.nuvio.tv.ui.dpad.widgets.dp
import com.nuvio.tv.ui.dpad.widgets.dpF
import com.nuvio.tv.ui.dpad.widgets.roundedRectDrawable
import com.nuvio.tv.ui.leanback.model.LeanbackCardItem
import com.nuvio.tv.ui.screens.search.SearchEvent
import com.nuvio.tv.ui.screens.search.SearchUiState
import com.nuvio.tv.ui.screens.search.SearchViewModel
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.launch
import javax.inject.Inject

/**
 * Pure Android View + Nested [DpadVerticalRecyclerView] Search Screen.
 * Replaces `SearchScreen.kt` with native TV EditText, recent-search chips, and nested horizontal
 * [DpadRowRecyclerView] catalog results sharing [DpadPoolManager].
 */
@AndroidEntryPoint
class DpadSearchFragment : Fragment() {

    private val viewModel: SearchViewModel by viewModels()

    @Inject
    lateinit var themeController: NativeThemeController

    private val sharedPool by lazy { DpadPoolManager.createHomeSharedPool() }

    private var rootLayout: LinearLayout? = null
    private var searchInput: EditText? = null
    private var clearBtn: TvActionButtonView? = null
    private var recentRow: DpadRowRecyclerView? = null
    private var resultsRecycler: DpadVerticalRecyclerView? = null
    private var loadingView: TvLoadingIndicatorView? = null
    private var resultsAdapter: SearchRowsAdapter? = null
    private var suppressWatcher = false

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

        val bar = LinearLayout(ctx).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPaddingRelative(dp(48), dp(28), dp(48), dp(12))
        }

        val input = EditText(ctx).apply {
            hint = ctx.getString(R.string.search_placeholder)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 17f)
            isSingleLine = true
            imeOptions = EditorInfo.IME_ACTION_SEARCH
            setPaddingRelative(dp(18), dp(12), dp(18), dp(12))
            setOnEditorActionListener { _, actionId, _ ->
                if (actionId == EditorInfo.IME_ACTION_SEARCH) {
                    viewModel.onEvent(SearchEvent.SubmitSearch)
                    true
                } else false
            }
            addTextChangedListener(object : TextWatcher {
                override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) = Unit
                override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) = Unit
                override fun afterTextChanged(s: Editable?) {
                    if (!suppressWatcher) {
                        viewModel.onEvent(SearchEvent.QueryChanged(s?.toString().orEmpty()))
                    }
                }
            })
        }
        searchInput = input
        bar.addView(input, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))

        val clear = TvActionButtonView(ctx).apply {
            setIcon(TvIcons.Close)
            setLabel(ctx.getString(R.string.action_clear))
            setOnClickListener { viewModel.onEvent(SearchEvent.ClearQuery) }
        }
        clearBtn = clear
        bar.addView(clear, LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
            marginStart = ctx.dp(12)
        })
        root.addView(bar)

        val recent = DpadRowRecyclerView(ctx).apply {
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(48))
            configureAlignmentAndSpacing(
                startPaddingPx = dp(48),
                endPaddingPx = dp(48),
                verticalPaddingPx = dp(4),
                itemSpacingPx = dp(10)
            )
            onNavigateStartEdge = { requireAppNavigator().openSidebar() }
        }
        recentRow = recent
        root.addView(recent)

        val bodyFrame = FrameLayout(ctx).apply {
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f)
            clipChildren = false
            clipToPadding = false
        }

        val results = DpadVerticalRecyclerView(ctx).apply {
            layoutParams = FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT
            )
            configureVerticalLayout(
                topKeylinePx = dp(16),
                paddingBottomPx = dp(48),
                itemSpacingPx = dp(12)
            )
        }
        resultsRecycler = results
        bodyFrame.addView(results)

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

        val adapter = SearchRowsAdapter()
        resultsAdapter = adapter
        results.adapter = adapter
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
        resultsRecycler?.adapter = null
        recentRow?.adapter = null
        rootLayout = null
        searchInput = null
        clearBtn = null
        recentRow = null
        resultsRecycler = null
        loadingView = null
        super.onDestroyView()
    }

    private fun applyTheme(tokens: NuvioNativeThemeTokens) {
        rootLayout?.setBackgroundColor(tokens.background)
        searchInput?.let { et ->
            et.setTextColor(tokens.textPrimary)
            et.setHintTextColor(tokens.textTertiary)
            et.applyTvFont(tokens, bold = false)
            et.background = roundedRectDrawable(tokens.field, et.dpF(10f), tokens.border, et.dp(1))
        }
        clearBtn?.applyTheme(tokens)
        loadingView?.applyTheme(tokens)
    }

    private fun renderState(ui: SearchUiState) {
        val tokens = themeController.tokens.value
        if (searchInput?.text?.toString() != ui.query) {
            suppressWatcher = true
            searchInput?.setText(ui.query)
            searchInput?.setSelection(ui.query.length)
            suppressWatcher = false
        }
        clearBtn?.visibility = if (ui.query.isNotEmpty()) View.VISIBLE else View.GONE
        loadingView?.visibility = if (ui.isSearching && ui.catalogRows.isEmpty()) View.VISIBLE else View.GONE

        val showRecent = ui.query.isBlank() && ui.recentSearches.isNotEmpty()
        recentRow?.visibility = if (showRecent) View.VISIBLE else View.GONE
        if (showRecent) {
            recentRow?.adapter = object : RecyclerView.Adapter<RecyclerView.ViewHolder>() {
                override fun getItemCount(): Int = ui.recentSearches.size
                override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): RecyclerView.ViewHolder =
                    object : RecyclerView.ViewHolder(TvFilterChipView(parent.context)) {}
                override fun onBindViewHolder(holder: RecyclerView.ViewHolder, position: Int) {
                    val term = ui.recentSearches[position]
                    val chip = holder.itemView as TvFilterChipView
                    chip.applyTheme(tokens)
                    chip.setLabel(term)
                    chip.setOnClickListener {
                        viewModel.onEvent(SearchEvent.QueryChanged(term))
                        viewModel.onEvent(SearchEvent.SubmitSearch)
                    }
                }
            }
        }
        resultsAdapter?.submitRows(ui.catalogRows)
    }

    private inner class SearchRowsAdapter : RecyclerView.Adapter<SearchRowsAdapter.RowHolder>() {
        private var rows: List<CatalogRow> = emptyList()

        fun submitRows(newRows: List<CatalogRow>) {
            rows = newRows
            notifyDataSetChanged()
        }

        override fun getItemCount(): Int = rows.size
        override fun getItemViewType(position: Int): Int = DpadPoolManager.VIEW_TYPE_ROW_SECTION

        override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): RowHolder {
            val root = LinearLayout(parent.context).apply {
                orientation = LinearLayout.VERTICAL
                clipChildren = false
                clipToPadding = false
                layoutParams = RecyclerView.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT
                )
            }
            return RowHolder(root)
        }

        override fun onBindViewHolder(holder: RowHolder, position: Int) {
            holder.bind(rows[position])
        }

        inner class RowHolder(root: LinearLayout) : RecyclerView.ViewHolder(root) {
            private val titleView = TextView(root.context).apply {
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 17f)
                maxLines = 1
                ellipsize = TextUtils.TruncateAt.END
                setPaddingRelative(dp(48), dp(4), dp(48), dp(6))
            }
            private val rowRecycler = DpadRowRecyclerView(root.context).apply {
                setRecycledViewPool(sharedPool)
                configureAlignmentAndSpacing(
                    startPaddingPx = dp(48),
                    endPaddingPx = dp(48),
                    verticalPaddingPx = dp(12),
                    itemSpacingPx = dp(14)
                )
                onNavigateStartEdge = { requireAppNavigator().openSidebar() }
            }

            init {
                root.addView(titleView)
                root.addView(rowRecycler)
            }

            fun bind(row: CatalogRow) {
                val ctx = rowRecycler.context
                val tokens = themeController.tokens.value
                titleView.text = "${row.catalogName} • ${row.addonName}"
                titleView.setTextColor(tokens.textPrimary)
                titleView.applyTvFont(tokens, bold = true)

                val cardW = ctx.dp(126)
                val cardH = ctx.dp(189)
                rowRecycler.layoutParams = LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    cardH + ctx.dp(66)
                )
                val adapter = DpadCardAdapterFactory.create(
                    cardWidthPx = cardW,
                    cardHeightPx = cardH,
                    cornerRadiusPx = ctx.dpF(12f),
                    showLabels = true,
                    tokensProvider = { themeController.tokens.value },
                    onItemClick = { card ->
                        val item = card.payload as? MetaPreview ?: return@create
                        viewModel.onEvent(SearchEvent.RememberSearchFromTextInput)
                        requireAppNavigator().navigate(
                            NavDestination.Detail(item.id, item.apiType, row.addonBaseUrl)
                        )
                    },
                    onLoadMore = {
                        if (row.hasMore) {
                            viewModel.onEvent(SearchEvent.LoadMoreCatalog(row.catalogId, row.addonId, row.apiType))
                        }
                    }
                )
                rowRecycler.adapter = adapter
                adapter.submitItems(
                    row.items.map { p ->
                        LeanbackCardItem.Poster(
                            key = "${row.addonId}_${row.catalogId}_${p.id}",
                            title = p.name,
                            imageUrl = p.poster,
                            fallbackImageUrl = p.background,
                            badgeText = p.imdbRating?.let { "★ %.1f".format(it) },
                            payload = p
                        )
                    }
                )
            }
        }
    }
}
