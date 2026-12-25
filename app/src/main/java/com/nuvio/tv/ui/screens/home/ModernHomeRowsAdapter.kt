package com.nuvio.tv.ui.screens.home

import android.graphics.Typeface
import android.text.TextUtils
import android.util.TypedValue
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.TextView
import androidx.leanback.widget.BaseGridView
import androidx.leanback.widget.HorizontalGridView
import androidx.recyclerview.widget.DiffUtil
import androidx.recyclerview.widget.RecyclerView
import com.nuvio.tv.core.image.HomePosterViewport
import com.nuvio.tv.domain.model.MetaPreview
import com.nuvio.tv.domain.model.isPlaceholder
import com.nuvio.tv.ui.leanback.core.LeanbackExpandedTrailerHost
import com.nuvio.tv.ui.leanback.core.LeanbackThemeStyle
import com.nuvio.tv.ui.leanback.pool.LeanbackPoolManager

internal data class ModernRowVisualConfig(
    val themeStyle: LeanbackThemeStyle,
    val titleColor: Int,
    val titleTextSizeSp: Float,
    val titleBottomPaddingPx: Int,
    val startPaddingPx: Int,
    val spacingPx: Int,
    val verticalPaddingPx: Int,
    val labelHeightPx: Int,
    val showLabels: Boolean,
    val animationsEnabled: Boolean,
    val useLandscapePosters: Boolean,
    val posterCornerRadiusPx: Float,
    val continueWatchingCornerRadiusPx: Float,
    val portraitCardWidthPx: Int,
    val portraitCardHeightPx: Int,
    val landscapeCardWidthPx: Int,
    val landscapeCardHeightPx: Int,
    val continueWatchingCardWidthPx: Int,
    val continueWatchingCardHeightPx: Int,
    val singleRowMode: Boolean,
    val singleRowMinHeightPx: Int,
    val blurUnwatchedEpisodes: Boolean,
    val backdropExpandEnabled: Boolean,
    val alwaysShowLandscapeClearlogo: Boolean,
    val playTrailerInExpandedCard: Boolean,
    val trailerMuted: Boolean
)

internal class ModernHomeRowViewHolder(
    val root: LinearLayout,
    val titleText: TextView,
    val rowContainer: ModernRowContainerLayout,
    val gridView: ModernInteropHorizontalGridView,
    val floatingRingView: ModernRowFloatingFocusRingView,
    val rowAdapter: LeanbackRowAdapter
) : RecyclerView.ViewHolder(root) {

    var boundRowKey: String? = null
    var boundRowIndex: Int = RecyclerView.NO_POSITION
    var wasPlaceholderRow: Boolean = false
    private var configuredRingCardWidthPx: Int = Int.MIN_VALUE
    private var configuredRingCardHeightPx: Int = Int.MIN_VALUE

    fun ensureRingSize(cardWidthPx: Int, cardHeightPx: Int) {
        if (configuredRingCardWidthPx == cardWidthPx && configuredRingCardHeightPx == cardHeightPx) return
        configuredRingCardWidthPx = cardWidthPx
        configuredRingCardHeightPx = cardHeightPx
        val totalGlowMargin = (floatingRingView.glowMarginPx * 2).toInt()
        val targetW = cardWidthPx + totalGlowMargin
        val targetH = cardHeightPx + totalGlowMargin
        val lp = floatingRingView.layoutParams
        if (lp != null && (lp.width != targetW || lp.height != targetH)) {
            lp.width = targetW
            lp.height = targetH
            floatingRingView.layoutParams = lp
        }
    }

    fun prepareForRowLeave() {
        rowAdapter.collapseExpandedCardImmediate(notifyRing = false)
        gridView.prepareForRowChange()
        floatingRingView.hideRing(true)
    }
}

/**
 * Native [RecyclerView.Adapter] for Modern Home vertical rows.
 *
 * Recycles the entire row shell ([ModernHomeRowViewHolder]: title + [ModernInteropHorizontalGridView]
 * + [ModernRowFloatingFocusRingView]) across rows while sharing a single [sharedCardPool] across all
 * horizontal grids. Preserves per-row horizontal scroll/focus indices in [focusedItemByRow].
 */
internal class ModernHomeRowsAdapter(
    private val sharedCardPool: RecyclerView.RecycledViewPool,
    private val focusedItemByRow: MutableMap<String, Int>,
    private val loadMoreRequestedTotals: MutableMap<String, Int>,
    private val activeRowGrids: MutableMap<String, HorizontalGridView>,
    private val imageViewport: HomePosterViewport,
    private var visualConfig: ModernRowVisualConfig,
    private val resolveRowDimensionsPx: (HeroCarouselRow) -> Triple<Int, Int, Float>
) : RecyclerView.Adapter<ModernHomeRowViewHolder>() {

    var isSidebarExpandedProvider: () -> Boolean = { false }
    var activeRowKeyProvider: () -> String? = { null }
    var isVerticalHoldingProvider: () -> Boolean = { false }
    var isCatalogItemWatchedProvider: (MetaPreview) -> Boolean = { false }
    var enrichedPreviewsProvider: () -> Map<String, MetaPreview> = { emptyMap() }
    var expandedTrailerHost: LeanbackExpandedTrailerHost? = null
    var expandedCatalogFocusKey: String? = null
    var expandedTrailerUrl: String? = null
    var expandedTrailerAudioUrl: String? = null

    var onRowItemFocused: (rowKey: String, index: Int, item: ModernCarouselItem, isContinueWatching: Boolean) -> Unit = { _, _, _, _ -> }
    var onItemClick: (ModernCarouselItem) -> Unit = {}
    var onItemLongClick: (ModernCarouselItem) -> Unit = {}
    var onLoadMoreCatalog: (catalogId: String, addonId: String, apiType: String) -> Unit = { _, _, _ -> }
    var onNavigateDown: () -> Boolean = { false }
    var onNavigateUp: () -> Boolean = { false }
    var onVerticalHoldScroll: (Int) -> Boolean = { false }
    var onVerticalHoldRelease: () -> Unit = {}
    var onNavigateLeftOnFirstItem: (rowKey: String) -> Boolean = { false }
    var onNavigateBackToFirst: (rowKey: String, grid: ModernInteropHorizontalGridView) -> Boolean = { _, _ -> false }
    var onBackdropInteraction: () -> Unit = {}
    var onExpandedTrailerEnded: () -> Unit = {}

    private var rows: List<HeroCarouselRow> = emptyList()
    private val attachedHolders = LinkedHashSet<ModernHomeRowViewHolder>()

    fun currentRows(): List<HeroCarouselRow> = rows

    fun getRow(position: Int): HeroCarouselRow? = rows.getOrNull(position)

    fun indexOfRowKey(rowKey: String): Int = rows.indexOfFirst { it.key == rowKey }

    fun activeGridFor(rowKey: String): ModernInteropHorizontalGridView? =
        activeRowGrids[rowKey] as? ModernInteropHorizontalGridView

    fun savedCardIndexFor(rowKey: String, itemCount: Int): Int {
        if (itemCount <= 0) return 0
        return (focusedItemByRow[rowKey] ?: 0).coerceIn(0, itemCount - 1)
    }

    override fun getItemCount(): Int = rows.size

    override fun getItemViewType(position: Int): Int = LeanbackPoolManager.VIEW_TYPE_MODERN_ROW

    fun submitRows(newRows: List<HeroCarouselRow>) {
        val oldRows = rows
        if (oldRows === newRows) {
            syncWatchedStatesOnAttached()
            return
        }
        rows = newRows
        if (oldRows.isEmpty() || newRows.isEmpty()) {
            notifyDataSetChanged()
            return
        }
        val diff = DiffUtil.calculateDiff(object : DiffUtil.Callback() {
            override fun getOldListSize(): Int = oldRows.size
            override fun getNewListSize(): Int = newRows.size

            override fun areItemsTheSame(oldItemPosition: Int, newItemPosition: Int): Boolean =
                oldRows[oldItemPosition].key == newRows[newItemPosition].key

            override fun areContentsTheSame(oldItemPosition: Int, newItemPosition: Int): Boolean {
                val o = oldRows[oldItemPosition]
                val n = newRows[newItemPosition]
                return o.title == n.title &&
                    o.isLoading == n.isLoading &&
                    o.items.list === n.items.list
            }

            override fun getChangePayload(oldItemPosition: Int, newItemPosition: Int): Any = PAYLOAD_ITEMS
        }, false)
        diff.dispatchUpdatesTo(this)
        for (holder in attachedHolders) {
            val pos = holder.bindingAdapterPosition
            if (pos in rows.indices) {
                holder.boundRowIndex = pos
                holder.rowAdapter.rowIndex = pos
            }
        }
    }

    fun updateVisualConfig(newConfig: ModernRowVisualConfig) {
        if (visualConfig == newConfig) return
        visualConfig = newConfig
        for (holder in attachedHolders) {
            val pos = holder.bindingAdapterPosition
            if (pos in rows.indices) {
                applyRowConfigAndItems(holder, rows[pos], pos, rowKeyChanged = false)
            }
        }
    }

    fun updateExpandedState(
        focusKey: String?,
        trailerUrl: String?,
        trailerAudioUrl: String?
    ) {
        val changed = expandedCatalogFocusKey != focusKey ||
            expandedTrailerUrl != trailerUrl ||
            expandedTrailerAudioUrl != trailerAudioUrl
        expandedCatalogFocusKey = focusKey
        expandedTrailerUrl = trailerUrl
        expandedTrailerAudioUrl = trailerAudioUrl
        if (!changed) return
        for (holder in attachedHolders) {
            val isCw = isContinueWatchingKey(holder.boundRowKey)
            holder.rowAdapter.expandedTrailerHost =
                if (visualConfig.playTrailerInExpandedCard && !isCw) expandedTrailerHost else null
            holder.rowAdapter.updateExpandedCardState(
                expandedFocusKey = if (!isCw && visualConfig.backdropExpandEnabled) focusKey else null,
                trailerUrl = if (!isCw && visualConfig.playTrailerInExpandedCard) trailerUrl else null,
                trailerAudioUrl = if (!isCw && visualConfig.playTrailerInExpandedCard) trailerAudioUrl else null
            )
        }
    }

    fun syncWatchedStatesOnAttached() {
        for (holder in attachedHolders) {
            holder.rowAdapter.isCatalogItemWatched = isCatalogItemWatchedProvider
            holder.rowAdapter.syncWatchedStateChanges()
        }
    }

    fun hideNonActiveRings(activeKey: String?) {
        for (holder in attachedHolders) {
            if (holder.boundRowKey != activeKey) {
                holder.floatingRingView.hideRing(false)
            }
        }
    }

    /**
     * Pre-warms at most ONE ViewHolder per call (card or row) into [sharedCardPool] / [rowPool]
     * during post-startup idle frames so the first ~1s of holding any D-pad direction hits warm
     * pools instead of bursting `onCreateViewHolder` on the main thread.
     *
     * @return `true` if additional ViewHolders remain to be warmed on subsequent idle frames.
     */
    fun prewarmNextPoolItem(
        parent: RecyclerView,
        rowPool: RecyclerView.RecycledViewPool,
        targetRows: Int,
        targetCards: Int
    ): Boolean {
        if (!parent.isAttachedToWindow) return false
        val currentCards = sharedCardPool.getRecycledViewCount(LeanbackPoolManager.VIEW_TYPE_MODERN_CARD)
        if (currentCards < targetCards) {
            val seedHolder = attachedHolders.firstOrNull() ?: return false
            val cardHolder = seedHolder.rowAdapter.createViewHolder(
                seedHolder.gridView,
                LeanbackPoolManager.VIEW_TYPE_MODERN_CARD
            )
            sharedCardPool.putRecycledView(cardHolder)
            return currentCards + 1 < targetCards ||
                rowPool.getRecycledViewCount(LeanbackPoolManager.VIEW_TYPE_MODERN_ROW) < targetRows
        }
        val currentRows = rowPool.getRecycledViewCount(LeanbackPoolManager.VIEW_TYPE_MODERN_ROW)
        if (currentRows < targetRows) {
            val rowHolder = createViewHolder(parent, LeanbackPoolManager.VIEW_TYPE_MODERN_ROW)
            rowPool.putRecycledView(rowHolder)
            return currentRows + 1 < targetRows
        }
        return false
    }

    fun refreshAllVisibleRowImages() {
        for (holder in attachedHolders) {
            val grid = holder.gridView
            if (!grid.isAttachedToWindow) continue
            grid.post {
                if (!grid.isAttachedToWindow) return@post
                val adapter = holder.rowAdapter
                adapter.onScrollSettled()
                adapter.prefetchFromVisibleRange(grid.context)
                for (i in 0 until grid.childCount) {
                    val child = grid.getChildAt(i) ?: continue
                    val vh = grid.getChildViewHolder(child) as? LeanbackCardViewHolder ?: continue
                    if (vh.posterImage.drawable == null) {
                        val pos = grid.getChildAdapterPosition(child)
                        if (pos != RecyclerView.NO_POSITION && pos in 0 until adapter.itemCount) {
                            adapter.onBindViewHolder(vh, pos)
                        }
                    }
                }
            }
        }
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): ModernHomeRowViewHolder {
        val context = parent.context
        val cfg = visualConfig

        val root = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            clipChildren = false
            clipToPadding = false
            layoutParams = ViewGroup.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            )
        }

        val titleText = TextView(context).apply {
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            )
            setPaddingRelative(cfg.startPaddingPx, 0, cfg.startPaddingPx, cfg.titleBottomPaddingPx)
            setTextColor(cfg.titleColor)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, cfg.titleTextSizeSp)
            cfg.themeStyle.typeface?.let { typeface = it }
            setTypeface(typeface, Typeface.BOLD)
            isSingleLine = true
            maxLines = 1
            ellipsize = TextUtils.TruncateAt.END
            isFocusable = false
            isFocusableInTouchMode = false
        }
        root.addView(titleText)

        val defaultCardW = if (cfg.useLandscapePosters) cfg.landscapeCardWidthPx else cfg.portraitCardWidthPx
        val defaultCardH = if (cfg.useLandscapePosters) cfg.landscapeCardHeightPx else cfg.portraitCardHeightPx
        val defaultTotalH = defaultCardH + cfg.labelHeightPx + (cfg.verticalPaddingPx * 2)

        val rowContainer = ModernRowContainerLayout(context).apply {
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                defaultTotalH
            )
            clipChildren = false
            clipToPadding = false
        }

        lateinit var holderRef: ModernHomeRowViewHolder

        val rowAdapter = LeanbackRowAdapter(
            cardWidthPx = defaultCardW,
            cardHeightPx = defaultCardH,
            cornerRadiusPx = cfg.posterCornerRadiusPx,
            showLabels = cfg.showLabels,
            animationsEnabled = { visualConfig.animationsEnabled },
            onItemFocused = { index, item ->
                val rowKey = holderRef.boundRowKey ?: return@LeanbackRowAdapter
                onRowItemFocused(rowKey, index, item, isContinueWatchingKey(rowKey))
            },
            onItemClick = { item -> onItemClick(item) },
            onItemLongClick = { item -> onItemLongClick(item) },
            onLoadMore = {
                val pos = holderRef.bindingAdapterPosition
                val row = rows.getOrNull(pos) ?: return@LeanbackRowAdapter
                val catalogId = row.catalogId
                val addonId = row.addonId
                val apiType = row.apiType
                if (row.supportsSkip &&
                    row.hasMore &&
                    !row.isLoading &&
                    !catalogId.isNullOrBlank() &&
                    !addonId.isNullOrBlank() &&
                    !apiType.isNullOrBlank()
                ) {
                    val total = row.items.list.size
                    if (loadMoreRequestedTotals[row.key] != total) {
                        loadMoreRequestedTotals[row.key] = total
                        onLoadMoreCatalog(catalogId, addonId, apiType)
                    }
                }
            },
            themeStyle = cfg.themeStyle,
            isCatalogItemWatched = { meta -> isCatalogItemWatchedProvider(meta) },
            blurUnwatchedEpisodes = cfg.blurUnwatchedEpisodes
        ).also {
            it.imageViewport = imageViewport
            it.enrichedPreviewsProvider = { enrichedPreviewsProvider() }
            it.onExpandedTrailerEnded = { onExpandedTrailerEnded() }
        }

        val gridView = ModernInteropHorizontalGridView(context).apply {
            layoutParams = FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT,
                defaultTotalH
            )
            setRowHeight(defaultTotalH)
            configuredRowHeightPx = defaultTotalH
            setNumRows(1)
            focusScrollStrategy = BaseGridView.FOCUS_SCROLL_ALIGNED
            windowAlignment = BaseGridView.WINDOW_ALIGN_NO_EDGE
            windowAlignmentOffset = cfg.startPaddingPx
            windowAlignmentOffsetPercent = BaseGridView.WINDOW_ALIGN_OFFSET_PERCENT_DISABLED
            itemAlignmentOffset = 0
            itemAlignmentOffsetPercent = 0f
            setItemSpacing(cfg.spacingPx)
            configuredSpacingPx = cfg.spacingPx
            clipToPadding = false
            clipChildren = false
            setPaddingRelative(cfg.startPaddingPx, cfg.verticalPaddingPx, cfg.startPaddingPx, cfg.verticalPaddingPx)
            configuredStartPaddingPx = cfg.startPaddingPx
            configuredVerticalPaddingPx = cfg.verticalPaddingPx
            adapter = rowAdapter
            setItemViewCacheSize(6)
            setRecycledViewPool(sharedCardPool)
        }

        val floatingRingView = ModernRowFloatingFocusRingView(context).apply {
            cornerRadiusPx = cfg.posterCornerRadiusPx
            isGlowEnabled = cfg.animationsEnabled
            themeStyle = cfg.themeStyle
            elevation = 30f
            val totalGlowMargin = (glowMarginPx * 2).toInt()
            layoutParams = FrameLayout.LayoutParams(
                defaultCardW + totalGlowMargin,
                defaultCardH + totalGlowMargin
            )
        }

        gridView.floatingRingView = floatingRingView
        rowContainer.gridView = gridView
        rowContainer.floatingRingView = floatingRingView
        rowContainer.addView(gridView)
        rowContainer.addView(floatingRingView)
        root.addView(rowContainer)

        holderRef = ModernHomeRowViewHolder(
            root = root,
            titleText = titleText,
            rowContainer = rowContainer,
            gridView = gridView,
            floatingRingView = floatingRingView,
            rowAdapter = rowAdapter
        )

        gridView.onNavigateDown = { onNavigateDown() }
        gridView.onNavigateUp = { onNavigateUp() }
        gridView.onVerticalHoldScroll = { sign -> onVerticalHoldScroll(sign) }
        gridView.onVerticalHoldRelease = { onVerticalHoldRelease() }
        gridView.isVerticalGlideActive = { isVerticalHoldingProvider() }
        gridView.onNavigateLeftOnFirstItem = {
            val rk = holderRef.boundRowKey
            if (rk != null) onNavigateLeftOnFirstItem(rk) else false
        }
        gridView.onNavigateBack = {
            val rk = holderRef.boundRowKey
            if (rk != null) onNavigateBackToFirst(rk, gridView) else false
        }
        gridView.canTakeFocus = {
            val rk = holderRef.boundRowKey
            rk != null && !isSidebarExpandedProvider() && rk == activeRowKeyProvider()
        }

        return holderRef
    }

    override fun onBindViewHolder(holder: ModernHomeRowViewHolder, position: Int) {
        val row = rows[position]
        val previousKey = holder.boundRowKey
        val rowKeyChanged = previousKey != row.key
        if (rowKeyChanged && previousKey != null) {
            val livePos = holder.gridView.resolveCurrentFocusedPosition()
            if (livePos >= 0) {
                focusedItemByRow[previousKey] = livePos
            }
            if (activeRowGrids[previousKey] === holder.gridView) {
                activeRowGrids.remove(previousKey)
            }
            holder.prepareForRowLeave()
        }

        holder.boundRowKey = row.key
        holder.boundRowIndex = position
        activeRowGrids[row.key] = holder.gridView

        applyRowConfigAndItems(holder, row, position, rowKeyChanged = rowKeyChanged)
    }

    override fun onBindViewHolder(
        holder: ModernHomeRowViewHolder,
        position: Int,
        payloads: MutableList<Any>
    ) {
        if (payloads.isEmpty()) {
            onBindViewHolder(holder, position)
            return
        }
        val row = rows[position]
        if (holder.boundRowKey != row.key) {
            onBindViewHolder(holder, position)
            return
        }
        holder.boundRowIndex = position
        applyRowConfigAndItems(holder, row, position, rowKeyChanged = false)
    }

    private fun applyRowConfigAndItems(
        holder: ModernHomeRowViewHolder,
        row: HeroCarouselRow,
        position: Int,
        rowKeyChanged: Boolean
    ) {
        val cfg = visualConfig
        val isCw = isContinueWatchingKey(row.key)
        val (cardW, cardH, cornerRadiusPx) = resolveRowDimensionsPx(row)
        val totalRowH = cardH + cfg.labelHeightPx + (cfg.verticalPaddingPx * 2)
        val effectiveExpand = cfg.backdropExpandEnabled && !isCw
        val effectivePlayTrailer = cfg.playTrailerInExpandedCard && !isCw
        val effectiveRowIsLandscape = row.isLandscapeRow(cfg.useLandscapePosters)

        val desiredMinHeight = if (cfg.singleRowMode) cfg.singleRowMinHeightPx else 0
        if (holder.root.minimumHeight != desiredMinHeight) {
            holder.root.minimumHeight = desiredMinHeight
        }

        if (holder.titleText.text?.toString() != row.title) {
            holder.titleText.text = row.title
        }
        holder.titleText.textDirection = resolveTextDirection(row.title)
        holder.titleText.setTextColor(cfg.titleColor)
        cfg.themeStyle.typeface?.let { tf ->
            if (holder.titleText.typeface !== tf) {
                holder.titleText.setTypeface(tf, Typeface.BOLD)
            }
        }

        val grid = holder.gridView
        val container = holder.rowContainer
        val ring = holder.floatingRingView
        container.isDetaching = false
        grid.isDetaching = false

        if (grid.configuredRowHeightPx != totalRowH) {
            val containerLp = container.layoutParams
            if (containerLp != null && containerLp.height != totalRowH) {
                containerLp.height = totalRowH
                container.layoutParams = containerLp
            }
            val gridLp = grid.layoutParams
            if (gridLp != null && gridLp.height != totalRowH) {
                gridLp.height = totalRowH
                grid.layoutParams = gridLp
            }
            grid.setRowHeight(totalRowH)
            grid.configuredRowHeightPx = totalRowH
        }

        if (grid.configuredStartPaddingPx != cfg.startPaddingPx ||
            grid.configuredVerticalPaddingPx != cfg.verticalPaddingPx
        ) {
            grid.windowAlignmentOffset = cfg.startPaddingPx
            grid.setPaddingRelative(cfg.startPaddingPx, cfg.verticalPaddingPx, cfg.startPaddingPx, cfg.verticalPaddingPx)
            grid.configuredStartPaddingPx = cfg.startPaddingPx
            grid.configuredVerticalPaddingPx = cfg.verticalPaddingPx
        }
        if (grid.configuredSpacingPx != cfg.spacingPx) {
            grid.setItemSpacing(cfg.spacingPx)
            grid.configuredSpacingPx = cfg.spacingPx
        }
        val desiredExtraSpace = (cardW * 1.5f).toInt().coerceAtLeast(1)
        if (grid.configuredExtraLayoutSpacePx != desiredExtraSpace) {
            grid.setExtraLayoutSpace(desiredExtraSpace)
            grid.configuredExtraLayoutSpacePx = desiredExtraSpace
        }
        if (grid.configuredAnimationsEnabled != cfg.animationsEnabled ||
            grid.configuredBackdropExpandEnabled != effectiveExpand
        ) {
            grid.animationsEnabled = cfg.animationsEnabled
            grid.setAnimateChildLayout(cfg.animationsEnabled && !effectiveExpand)
            grid.setHasFixedSize(!effectiveExpand)
            grid.configuredAnimationsEnabled = cfg.animationsEnabled
            grid.configuredBackdropExpandEnabled = effectiveExpand
        }
        grid.onBackdropInteraction = if (effectiveExpand) { { onBackdropInteraction() } } else null

        if (ring.cornerRadiusPx != cornerRadiusPx) ring.cornerRadiusPx = cornerRadiusPx
        if (ring.isGlowEnabled != cfg.animationsEnabled) ring.isGlowEnabled = cfg.animationsEnabled
        if (ring.themeStyle != cfg.themeStyle) ring.themeStyle = cfg.themeStyle
        holder.ensureRingSize(cardW, cardH)

        val rowAdapter = holder.rowAdapter
        rowAdapter.imageViewport = imageViewport
        rowAdapter.rowIndex = position
        rowAdapter.backdropExpandEnabled = effectiveExpand
        rowAdapter.useLandscapePosters = effectiveRowIsLandscape
        rowAdapter.alwaysShowLandscapeClearlogo = cfg.alwaysShowLandscapeClearlogo
        rowAdapter.playTrailerInExpandedCard = effectivePlayTrailer
        rowAdapter.trailerMuted = cfg.trailerMuted
        rowAdapter.expandedTrailerHost = if (effectivePlayTrailer) expandedTrailerHost else null
        rowAdapter.isCatalogItemWatched = isCatalogItemWatchedProvider

        rowAdapter.updateConfig(
            newWidthPx = cardW,
            newHeightPx = cardH,
            newRadiusPx = cornerRadiusPx,
            newShowLabels = cfg.showLabels,
            newThemeStyle = cfg.themeStyle,
            newBlurUnwatchedEpisodes = cfg.blurUnwatchedEpisodes
        )

        val items = row.items.list
        val firstUrl = items.firstOrNull()?.imageUrl
        val isNowPlaceholder = row.isLoading && firstUrl.isPlaceholder()
        val transitionedFromPlaceholder = !rowKeyChanged && holder.wasPlaceholderRow && !isNowPlaceholder
        holder.wasPlaceholderRow = isNowPlaceholder

        rowAdapter.submitItems(items)

        val savedPos = savedCardIndexFor(row.key, items.size)
        if (items.isNotEmpty() && rowKeyChanged) {
            grid.restoredPosition = savedPos
            if (grid.selectedPosition != savedPos) {
                grid.setSelectedPosition(savedPos)
            }
        }

        if (transitionedFromPlaceholder &&
            items.isNotEmpty() &&
            !isSidebarExpandedProvider() &&
            row.key == activeRowKeyProvider()
        ) {
            grid.post {
                if (grid.isAttachedToWindow &&
                    holder.boundRowKey == row.key &&
                    !isSidebarExpandedProvider() &&
                    row.key == activeRowKeyProvider()
                ) {
                    grid.prepareForIncomingFocus()
                    grid.setSelectedPosition(savedPos)
                    if (!grid.hasFocus()) {
                        grid.requestFocus()
                    }
                    grid.ensureChildFocusAndRing(targetPos = savedPos, animated = false)
                }
            }
        }

        if (effectiveExpand && expandedCatalogFocusKey != null && row.key == activeRowKeyProvider()) {
            rowAdapter.updateExpandedCardState(
                expandedFocusKey = expandedCatalogFocusKey,
                trailerUrl = if (effectivePlayTrailer) expandedTrailerUrl else null,
                trailerAudioUrl = if (effectivePlayTrailer) expandedTrailerAudioUrl else null
            )
        } else if (rowKeyChanged) {
            rowAdapter.collapseExpandedCardImmediate(notifyRing = false)
        }
    }

    override fun onViewAttachedToWindow(holder: ModernHomeRowViewHolder) {
        super.onViewAttachedToWindow(holder)
        attachedHolders.add(holder)
        holder.boundRowKey?.let { key ->
            activeRowGrids[key] = holder.gridView
        }
    }

    override fun onViewDetachedFromWindow(holder: ModernHomeRowViewHolder) {
        attachedHolders.remove(holder)
        holder.boundRowKey?.let { key ->
            val livePos = holder.gridView.resolveCurrentFocusedPosition()
            if (livePos >= 0) {
                focusedItemByRow[key] = livePos
            }
            if (activeRowGrids[key] === holder.gridView) {
                activeRowGrids.remove(key)
            }
        }
        holder.floatingRingView.hideRing(true)
        super.onViewDetachedFromWindow(holder)
    }

    override fun onViewRecycled(holder: ModernHomeRowViewHolder) {
        attachedHolders.remove(holder)
        holder.boundRowKey?.let { key ->
            val livePos = holder.gridView.resolveCurrentFocusedPosition()
            if (livePos >= 0) {
                focusedItemByRow[key] = livePos
            }
            if (activeRowGrids[key] === holder.gridView) {
                activeRowGrids.remove(key)
            }
        }
        holder.prepareForRowLeave()
        holder.boundRowKey = null
        holder.boundRowIndex = RecyclerView.NO_POSITION
        holder.wasPlaceholderRow = false
        super.onViewRecycled(holder)
    }

    private fun isContinueWatchingKey(key: String?): Boolean =
        key == MODERN_CONTINUE_WATCHING_ROW_KEY || key == MODERN_UPCOMING_ROW_KEY

    private fun resolveTextDirection(text: String): Int {
        for (ch in text) {
            when (Character.getDirectionality(ch)) {
                Character.DIRECTIONALITY_RIGHT_TO_LEFT,
                Character.DIRECTIONALITY_RIGHT_TO_LEFT_ARABIC -> return View.TEXT_DIRECTION_RTL
                Character.DIRECTIONALITY_LEFT_TO_RIGHT -> return View.TEXT_DIRECTION_LTR
            }
        }
        return View.TEXT_DIRECTION_LOCALE
    }

    private companion object {
        const val PAYLOAD_ITEMS = "items"
    }
}
