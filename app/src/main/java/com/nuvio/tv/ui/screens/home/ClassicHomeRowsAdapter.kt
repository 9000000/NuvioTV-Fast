package com.nuvio.tv.ui.screens.home

import android.graphics.Typeface
import android.text.TextUtils
import android.util.TypedValue
import android.view.View
import android.view.ViewGroup
import android.widget.LinearLayout
import android.widget.TextView
import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.platform.ViewCompositionStrategy
import androidx.leanback.widget.BaseGridView
import androidx.recyclerview.widget.DiffUtil
import androidx.recyclerview.widget.RecyclerView
import com.nuvio.tv.core.image.HomePosterViewport
import com.nuvio.tv.ui.leanback.adapter.LeanbackUniversalAdapter
import com.nuvio.tv.ui.leanback.container.InteropHorizontalGridView
import com.nuvio.tv.ui.leanback.core.LeanbackExpandedTrailerHost
import com.nuvio.tv.ui.leanback.core.LeanbackThemeStyle
import com.nuvio.tv.ui.leanback.model.LeanbackCardItem
import com.nuvio.tv.ui.leanback.pool.LeanbackPoolManager

internal data class ClassicRowVisualConfig(
    val themeStyle: LeanbackThemeStyle,
    val titleColor: Int,
    val subtitleColor: Int,
    val titleTextSizeSp: Float,
    val subtitleTextSizeSp: Float,
    val startPaddingPx: Int,
    val headerBottomPaddingPx: Int,
    val spacingPx: Int,
    val verticalPaddingPx: Int,
    val labelHeightPx: Int,
    val animationsEnabled: Boolean,
    val alwaysShowLandscapeClearlogo: Boolean,
    val playTrailerInExpandedCard: Boolean,
    val trailerMuted: Boolean
)

internal class ClassicHeroViewHolder(
    val composeView: ComposeView
) : RecyclerView.ViewHolder(composeView)

internal class ClassicRowViewHolder(
    val root: LinearLayout,
    val headerContainer: LinearLayout,
    val titleText: TextView,
    val subtitleText: TextView,
    val gridView: InteropHorizontalGridView,
    val rowAdapter: LeanbackUniversalAdapter
) : RecyclerView.ViewHolder(root) {
    var boundRowKey: String? = null
    var boundRow: ClassicHomeListRow.NativeCardsRow? = null
}

/**
 * Native [RecyclerView.Adapter] for Classic Home vertical rows.
 *
 * Uses 2 view types:
 * - [LeanbackPoolManager.VIEW_TYPE_CLASSIC_HERO]: single-slot [ComposeView] hosting `HeroCarousel`.
 * - [LeanbackPoolManager.VIEW_TYPE_CLASSIC_ROW]: recycled native row shell (`TextView` header +
 *   [InteropHorizontalGridView] + [LeanbackUniversalAdapter]) sharing a single [sharedCardPool].
 */
internal class ClassicHomeRowsAdapter(
    private val sharedCardPool: RecyclerView.RecycledViewPool,
    private val focusedItemByRow: MutableMap<String, Int>,
    private val imageViewport: HomePosterViewport,
    private var visualConfig: ClassicRowVisualConfig,
    private val heroContent: @Composable () -> Unit
) : RecyclerView.Adapter<RecyclerView.ViewHolder>() {

    var isSidebarExpandedProvider: () -> Boolean = { false }
    var expandedTrailerHost: LeanbackExpandedTrailerHost? = null
    var expandedRowKey: String? = null
    var expandedItemKey: String? = null
    var expandedTrailerUrl: String? = null
    var expandedTrailerAudioUrl: String? = null

    var onItemFocused: (row: ClassicHomeListRow.NativeCardsRow, itemIndex: Int, item: LeanbackCardItem) -> Unit = { _, _, _ -> }
    var onItemClick: (row: ClassicHomeListRow.NativeCardsRow, item: LeanbackCardItem) -> Unit = { _, _ -> }
    var onItemLongClick: (row: ClassicHomeListRow.NativeCardsRow, item: LeanbackCardItem) -> Unit = { _, _ -> }
    var onNavigateDown: () -> Boolean = { false }
    var onNavigateUp: () -> Boolean = { false }
    var onVerticalHoldScroll: (Int) -> Boolean = { false }
    var onVerticalHoldRelease: () -> Unit = {}
    var onNavigateLeftOnFirstItem: () -> Boolean = { false }
    var onNavigateBackToFirst: (rowKey: String, grid: InteropHorizontalGridView) -> Boolean = { _, _ -> false }
    var onBackdropInteraction: () -> Unit = {}
    var onExpandedTrailerEnded: () -> Unit = {}

    private var rows: List<ClassicHomeListRow> = emptyList()
    private val attachedRowHolders = LinkedHashSet<ClassicRowViewHolder>()

    fun currentRows(): List<ClassicHomeListRow> = rows

    fun indexOfRowKey(rowKey: String): Int = rows.indexOfFirst { it.key == rowKey }

    fun savedCardIndexFor(rowKey: String, itemCount: Int): Int {
        if (itemCount <= 0) return 0
        return (focusedItemByRow[rowKey] ?: 0).coerceIn(0, itemCount - 1)
    }

    fun activeGridFor(rowKey: String): InteropHorizontalGridView? =
        attachedRowHolders.firstOrNull { it.boundRowKey == rowKey }?.gridView

    override fun getItemCount(): Int = rows.size

    override fun getItemViewType(position: Int): Int = when (rows[position]) {
        is ClassicHomeListRow.HeroRow -> LeanbackPoolManager.VIEW_TYPE_CLASSIC_HERO
        is ClassicHomeListRow.NativeCardsRow -> LeanbackPoolManager.VIEW_TYPE_CLASSIC_ROW
    }

    fun submitRows(newRows: List<ClassicHomeListRow>) {
        val oldRows = rows
        if (oldRows === newRows) return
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

            override fun areContentsTheSame(oldItemPosition: Int, newItemPosition: Int): Boolean =
                oldRows[oldItemPosition] == newRows[newItemPosition]

            override fun getChangePayload(oldItemPosition: Int, newItemPosition: Int): Any = PAYLOAD_ITEMS
        }, false)
        diff.dispatchUpdatesTo(this)
        for (holder in attachedRowHolders) {
            val pos = holder.bindingAdapterPosition
            if (pos in rows.indices) {
                holder.rowAdapter.rowIndex = pos
            }
        }
    }

    fun updateVisualConfig(newConfig: ClassicRowVisualConfig) {
        if (visualConfig == newConfig) return
        visualConfig = newConfig
        for (holder in attachedRowHolders) {
            val pos = holder.bindingAdapterPosition
            val row = rows.getOrNull(pos) as? ClassicHomeListRow.NativeCardsRow ?: continue
            bindNativeRow(holder, row, pos, rowKeyChanged = false)
        }
    }

    fun updateExpandedState(
        rowKey: String?,
        itemKey: String?,
        trailerUrl: String?,
        trailerAudioUrl: String?
    ) {
        val changed = expandedRowKey != rowKey ||
            expandedItemKey != itemKey ||
            expandedTrailerUrl != trailerUrl ||
            expandedTrailerAudioUrl != trailerAudioUrl
        expandedRowKey = rowKey
        expandedItemKey = itemKey
        expandedTrailerUrl = trailerUrl
        expandedTrailerAudioUrl = trailerAudioUrl
        if (!changed) return
        for (holder in attachedRowHolders) {
            val row = holder.boundRow
            val matches = row != null && row.expandEnabled && row.key == rowKey && itemKey != null
            holder.rowAdapter.expandedTrailerHost =
                if (row?.expandEnabled == true && visualConfig.playTrailerInExpandedCard) expandedTrailerHost else null
            holder.rowAdapter.updateExpandedCardState(
                expandedKey = if (matches) itemKey else null,
                trailerUrl = if (matches && visualConfig.playTrailerInExpandedCard) trailerUrl else null,
                trailerAudioUrl = if (matches && visualConfig.playTrailerInExpandedCard) trailerAudioUrl else null
            )
        }
    }

    fun refreshAllVisibleRowImages() {
        for (holder in attachedRowHolders) {
            val grid = holder.gridView
            if (!grid.isAttachedToWindow) continue
            grid.post {
                if (!grid.isAttachedToWindow) return@post
                holder.rowAdapter.onScrollSettled()
                holder.rowAdapter.prefetchFromVisibleRange(grid.context)
            }
        }
    }

    /**
     * Pre-warms at most ONE ViewHolder per call into [sharedCardPool] / [rowPool] during idle
     * post-startup frames so holding D-pad in any direction immediately reuses warm holders.
     */
    fun prewarmNextPoolItem(
        parent: RecyclerView,
        rowPool: RecyclerView.RecycledViewPool,
        targetRows: Int,
        targetCards: Int,
        cardViewType: Int
    ): Boolean {
        if (!parent.isAttachedToWindow) return false
        val currentCards = sharedCardPool.getRecycledViewCount(cardViewType)
        if (currentCards < targetCards) {
            val seedHolder = attachedRowHolders.firstOrNull() ?: return false
            val cardHolder = seedHolder.rowAdapter.createViewHolder(seedHolder.gridView, cardViewType)
            sharedCardPool.putRecycledView(cardHolder)
            return currentCards + 1 < targetCards ||
                rowPool.getRecycledViewCount(LeanbackPoolManager.VIEW_TYPE_CLASSIC_ROW) < targetRows
        }
        val currentRows = rowPool.getRecycledViewCount(LeanbackPoolManager.VIEW_TYPE_CLASSIC_ROW)
        if (currentRows < targetRows) {
            val rowHolder = createViewHolder(parent, LeanbackPoolManager.VIEW_TYPE_CLASSIC_ROW)
            rowPool.putRecycledView(rowHolder)
            return currentRows + 1 < targetRows
        }
        return false
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): RecyclerView.ViewHolder {
        val context = parent.context
        if (viewType == LeanbackPoolManager.VIEW_TYPE_CLASSIC_HERO) {
            val composeView = ComposeView(context).apply {
                layoutParams = ViewGroup.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT
                )
                setViewCompositionStrategy(ViewCompositionStrategy.DisposeOnViewTreeLifecycleDestroyed)
                setContent { heroContent() }
            }
            return ClassicHeroViewHolder(composeView)
        }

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

        val headerContainer = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            )
            setPaddingRelative(cfg.startPaddingPx, 0, cfg.startPaddingPx, cfg.headerBottomPaddingPx)
            isFocusable = false
            isFocusableInTouchMode = false
        }

        val titleText = TextView(context).apply {
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            )
            setTextColor(cfg.titleColor)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, cfg.titleTextSizeSp)
            cfg.themeStyle.typeface?.let { typeface = it }
            setTypeface(typeface, Typeface.BOLD)
            maxLines = 2
            ellipsize = TextUtils.TruncateAt.END
            isFocusable = false
            isFocusableInTouchMode = false
        }
        val subtitleText = TextView(context).apply {
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            )
            setTextColor(cfg.subtitleColor)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, cfg.subtitleTextSizeSp)
            cfg.themeStyle.typeface?.let { typeface = it }
            isSingleLine = true
            maxLines = 1
            ellipsize = TextUtils.TruncateAt.END
            visibility = View.GONE
            isFocusable = false
            isFocusableInTouchMode = false
        }
        headerContainer.addView(titleText)
        headerContainer.addView(subtitleText)
        root.addView(headerContainer)

        lateinit var holderRef: ClassicRowViewHolder
        val rowAdapter = LeanbackUniversalAdapter(
            cardWidthPx = 180,
            cardHeightPx = 270,
            cornerRadiusPx = 16f,
            showLabels = true,
            animationsEnabled = { visualConfig.animationsEnabled },
            onItemFocused = { index, item ->
                val row = holderRef.boundRow ?: return@LeanbackUniversalAdapter
                focusedItemByRow[row.key] = index
                onItemFocused(row, index, item)
            },
            onItemClick = { item ->
                val row = holderRef.boundRow ?: return@LeanbackUniversalAdapter
                onItemClick(row, item)
            },
            onItemLongClick = { item ->
                val row = holderRef.boundRow ?: return@LeanbackUniversalAdapter
                onItemLongClick(row, item)
            },
            onLoadMore = {},
            themeStyle = cfg.themeStyle
        ).also {
            it.imageViewport = imageViewport
            it.onExpandedTrailerEnded = { onExpandedTrailerEnded() }
        }

        val gridView = InteropHorizontalGridView(context).apply {
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                320
            )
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
        root.addView(gridView)

        holderRef = ClassicRowViewHolder(
            root = root,
            headerContainer = headerContainer,
            titleText = titleText,
            subtitleText = subtitleText,
            gridView = gridView,
            rowAdapter = rowAdapter
        )

        gridView.onNavigateDown = { onNavigateDown() }
        gridView.onNavigateUp = { onNavigateUp() }
        gridView.onVerticalHoldScroll = { sign -> onVerticalHoldScroll(sign) }
        gridView.onVerticalHoldRelease = { onVerticalHoldRelease() }
        gridView.onNavigateLeftOnFirstItem = { onNavigateLeftOnFirstItem() }
        gridView.onNavigateBack = {
            val key = holderRef.boundRowKey
            if (key != null) onNavigateBackToFirst(key, gridView) else false
        }
        gridView.canTakeFocus = { !isSidebarExpandedProvider() }

        return holderRef
    }

    override fun onBindViewHolder(holder: RecyclerView.ViewHolder, position: Int) {
        when (val row = rows[position]) {
            is ClassicHomeListRow.HeroRow -> Unit // Driven reactively by Compose state inside ComposeView
            is ClassicHomeListRow.NativeCardsRow -> {
                val rowHolder = holder as ClassicRowViewHolder
                val previousKey = rowHolder.boundRowKey
                val rowKeyChanged = previousKey != row.key
                if (rowKeyChanged && previousKey != null) {
                    val livePos = rowHolder.gridView.selectedPosition
                    if (livePos >= 0) {
                        focusedItemByRow[previousKey] = livePos
                    }
                    rowHolder.rowAdapter.collapseExpandedCardImmediate()
                }
                rowHolder.boundRowKey = row.key
                rowHolder.boundRow = row
                bindNativeRow(rowHolder, row, position, rowKeyChanged = rowKeyChanged)
            }
        }
    }

    override fun onBindViewHolder(
        holder: RecyclerView.ViewHolder,
        position: Int,
        payloads: MutableList<Any>
    ) {
        if (payloads.isEmpty()) {
            onBindViewHolder(holder, position)
            return
        }
        val row = rows[position]
        if (row is ClassicHomeListRow.NativeCardsRow && holder is ClassicRowViewHolder) {
            val rowKeyChanged = holder.boundRowKey != row.key
            holder.boundRowKey = row.key
            holder.boundRow = row
            bindNativeRow(holder, row, position, rowKeyChanged = rowKeyChanged)
        }
    }

    private fun bindNativeRow(
        holder: ClassicRowViewHolder,
        row: ClassicHomeListRow.NativeCardsRow,
        position: Int,
        rowKeyChanged: Boolean
    ) {
        val cfg = visualConfig
        val labelH = if (row.showLabels) cfg.labelHeightPx else 0
        val totalRowH = row.cardHeightPx + labelH + (cfg.verticalPaddingPx * 2)
        val effectivePlayTrailer = row.expandEnabled && cfg.playTrailerInExpandedCard

        if (holder.titleText.text?.toString() != row.title) {
            holder.titleText.text = row.title
        }
        holder.titleText.visibility = if (row.title.isBlank()) View.GONE else View.VISIBLE
        holder.titleText.setTextColor(cfg.titleColor)
        holder.titleText.textDirection = resolveClassicTextDirection(row.title)

        if (!row.subtitle.isNullOrBlank()) {
            holder.subtitleText.text = row.subtitle
            holder.subtitleText.setTextColor(cfg.subtitleColor)
            holder.subtitleText.visibility = View.VISIBLE
        } else {
            holder.subtitleText.visibility = View.GONE
        }

        val grid = holder.gridView
        if (grid.configuredRowHeightPx != totalRowH) {
            val lp = grid.layoutParams
            if (lp != null && lp.height != totalRowH) {
                lp.height = totalRowH
                grid.layoutParams = lp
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
        val desiredExtraSpace = (row.cardWidthPx * 1.5f).toInt().coerceAtLeast(1)
        if (grid.configuredExtraLayoutSpacePx != desiredExtraSpace) {
            grid.setExtraLayoutSpace(desiredExtraSpace)
            grid.configuredExtraLayoutSpacePx = desiredExtraSpace
        }
        if (grid.configuredAnimationsEnabled != cfg.animationsEnabled ||
            grid.configuredBackdropExpandEnabled != row.expandEnabled
        ) {
            grid.animationsEnabled = cfg.animationsEnabled
            grid.setAnimateChildLayout(cfg.animationsEnabled && !row.expandEnabled)
            grid.setHasFixedSize(!row.expandEnabled)
            grid.configuredAnimationsEnabled = cfg.animationsEnabled
            grid.configuredBackdropExpandEnabled = row.expandEnabled
        }
        grid.onBackdropInteraction = if (row.expandEnabled) { { onBackdropInteraction() } } else null

        val rowAdapter = holder.rowAdapter
        rowAdapter.imageViewport = imageViewport
        rowAdapter.rowIndex = position
        rowAdapter.backdropExpandEnabled = row.expandEnabled
        rowAdapter.alwaysShowLandscapeClearlogo = cfg.alwaysShowLandscapeClearlogo
        rowAdapter.playTrailerInExpandedCard = effectivePlayTrailer
        rowAdapter.trailerMuted = cfg.trailerMuted
        rowAdapter.expandedTrailerHost = if (effectivePlayTrailer) expandedTrailerHost else null

        rowAdapter.updateConfig(
            newWidthPx = row.cardWidthPx,
            newHeightPx = row.cardHeightPx,
            newRadiusPx = row.cornerRadiusPx,
            newShowLabels = row.showLabels,
            newThemeStyle = cfg.themeStyle
        )
        rowAdapter.submitItems(row.items)

        val savedPos = savedCardIndexFor(row.key, row.items.size)
        if (row.items.isNotEmpty() && rowKeyChanged) {
            if (grid.selectedPosition != savedPos) {
                grid.setSelectedPosition(savedPos)
            }
        }

        if (row.expandEnabled && expandedRowKey == row.key && expandedItemKey != null) {
            rowAdapter.updateExpandedCardState(
                expandedKey = expandedItemKey,
                trailerUrl = if (effectivePlayTrailer) expandedTrailerUrl else null,
                trailerAudioUrl = if (effectivePlayTrailer) expandedTrailerAudioUrl else null
            )
        } else if (rowKeyChanged) {
            rowAdapter.collapseExpandedCardImmediate()
        }
    }

    override fun onViewAttachedToWindow(holder: RecyclerView.ViewHolder) {
        super.onViewAttachedToWindow(holder)
        if (holder is ClassicRowViewHolder) {
            attachedRowHolders.add(holder)
        }
    }

    override fun onViewDetachedFromWindow(holder: RecyclerView.ViewHolder) {
        if (holder is ClassicRowViewHolder) {
            attachedRowHolders.remove(holder)
            holder.boundRowKey?.let { key ->
                val pos = holder.gridView.selectedPosition
                if (pos >= 0) focusedItemByRow[key] = pos
            }
        }
        super.onViewDetachedFromWindow(holder)
    }

    override fun onViewRecycled(holder: RecyclerView.ViewHolder) {
        if (holder is ClassicRowViewHolder) {
            attachedRowHolders.remove(holder)
            holder.boundRowKey?.let { key ->
                val pos = holder.gridView.selectedPosition
                if (pos >= 0) focusedItemByRow[key] = pos
            }
            holder.rowAdapter.collapseExpandedCardImmediate()
            holder.boundRowKey = null
            holder.boundRow = null
        }
        super.onViewRecycled(holder)
    }

    private fun resolveClassicTextDirection(text: String): Int {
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
