package com.nuvio.tv.ui.dpad.screens.home

import android.content.Context
import android.graphics.Color
import android.text.TextUtils
import android.util.TypedValue
import android.view.Gravity
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.TextView
import androidx.recyclerview.widget.DiffUtil
import androidx.recyclerview.widget.RecyclerView
import com.nuvio.tv.R
import com.nuvio.tv.domain.model.MetaPreview
import com.nuvio.tv.ui.dpad.adapter.DpadCardAdapterFactory
import com.nuvio.tv.ui.dpad.container.DpadRowRecyclerView
import com.nuvio.tv.ui.dpad.core.DpadRowStateRegistry
import com.nuvio.tv.ui.dpad.pool.DpadPoolManager
import com.nuvio.tv.ui.dpad.theme.NuvioNativeThemeTokens
import com.nuvio.tv.ui.dpad.widgets.applyTvFont
import com.nuvio.tv.ui.dpad.widgets.dp
import com.nuvio.tv.ui.dpad.widgets.dpF
import com.nuvio.tv.ui.leanback.adapter.LeanbackUniversalAdapter
import com.nuvio.tv.ui.leanback.model.LeanbackCardItem
import com.nuvio.tv.ui.screens.home.ContinueWatchingItem
import com.nuvio.tv.ui.screens.home.HeroCarouselRow
import com.nuvio.tv.ui.screens.home.MODERN_CONTINUE_WATCHING_ROW_KEY
import com.nuvio.tv.ui.screens.home.MODERN_UPCOMING_ROW_KEY
import com.nuvio.tv.ui.screens.home.ModernCarouselItem
import com.nuvio.tv.ui.screens.home.ModernPayload

/**
 * Pure Nested [com.rubensousa.dpadrecyclerview.DpadRecyclerView] vertical adapter for Home rows
 * (used by Modern Home and Classic Home).
 *
 * Each row ViewHolder contains a header [TextView] + a horizontal [DpadRowRecyclerView] sharing
 * one [RecyclerView.RecycledViewPool] and saving/restoring horizontal scroll state via
 * [DpadRowStateRegistry]. Eliminates Compose `LazyColumn` ↔ `AndroidView` jank completely.
 */
class DpadHomeRowsAdapter(
    private val sharedCardPool: RecyclerView.RecycledViewPool,
    private val stateRegistry: DpadRowStateRegistry,
    private val tokensProvider: () -> NuvioNativeThemeTokens,
    private val isWatched: (MetaPreview) -> Boolean,
    private val onOpenSidebar: () -> Boolean,
    private val onRowFocused: (rowIndex: Int, row: HeroCarouselRow) -> Unit,
    private val onItemFocused: (row: HeroCarouselRow, index: Int, item: ModernCarouselItem) -> Unit,
    private val onItemClick: (row: HeroCarouselRow, item: ModernCarouselItem) -> Unit,
    private val onItemLongClick: (row: HeroCarouselRow, item: ModernCarouselItem) -> Unit,
    private val onLoadMoreRow: (HeroCarouselRow) -> Unit
) : RecyclerView.Adapter<DpadHomeRowsAdapter.RowSectionViewHolder>() {

    data class RowMetrics(
        val portraitWidthPx: Int,
        val portraitHeightPx: Int,
        val landscapeWidthPx: Int,
        val landscapeHeightPx: Int,
        val cwWidthPx: Int,
        val cwHeightPx: Int,
        val cornerRadiusPx: Float,
        val showLabels: Boolean,
        val useLandscapePosters: Boolean
    )

    private var rows: List<HeroCarouselRow> = emptyList()
    var metrics: RowMetrics? = null
        private set

    fun updateMetrics(newMetrics: RowMetrics) {
        if (metrics != newMetrics) {
            metrics = newMetrics
            notifyItemRangeChanged(0, rows.size, PAYLOAD_METRICS)
        }
    }

    fun submitRows(newRows: List<HeroCarouselRow>) {
        if (rows === newRows) return
        val oldRows = rows
        if (oldRows.isEmpty() || newRows.isEmpty()) {
            rows = newRows
            notifyDataSetChanged()
            return
        }
        val diff = DiffUtil.calculateDiff(object : DiffUtil.Callback() {
            override fun getOldListSize(): Int = oldRows.size
            override fun getNewListSize(): Int = newRows.size
            override fun areItemsTheSame(oldPos: Int, newPos: Int): Boolean =
                oldRows[oldPos].key == newRows[newPos].key

            override fun areContentsTheSame(oldPos: Int, newPos: Int): Boolean =
                oldRows[oldPos] == newRows[newPos]

            override fun getChangePayload(oldPos: Int, newPos: Int): Any = PAYLOAD_ITEMS
        }, false)
        rows = newRows
        diff.dispatchUpdatesTo(this)
    }

    fun getRowAt(position: Int): HeroCarouselRow? = rows.getOrNull(position)

    override fun getItemCount(): Int = rows.size

    override fun getItemViewType(position: Int): Int = DpadPoolManager.VIEW_TYPE_ROW_SECTION

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): RowSectionViewHolder {
        val ctx = parent.context
        val root = LinearLayout(ctx).apply {
            orientation = LinearLayout.VERTICAL
            clipChildren = false
            clipToPadding = false
            layoutParams = RecyclerView.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            )
        }
        return RowSectionViewHolder(root, sharedCardPool)
    }

    override fun onBindViewHolder(holder: RowSectionViewHolder, position: Int) {
        val row = rows.getOrNull(position) ?: return
        val m = metrics ?: defaultMetrics(holder.itemView.context)
        holder.bind(row, position, m)
    }

    override fun onBindViewHolder(
        holder: RowSectionViewHolder,
        position: Int,
        payloads: MutableList<Any>
    ) {
        if (payloads.isEmpty()) {
            onBindViewHolder(holder, position)
            return
        }
        val row = rows.getOrNull(position) ?: return
        val m = metrics ?: defaultMetrics(holder.itemView.context)
        holder.bind(row, position, m)
    }

    override fun onViewRecycled(holder: RowSectionViewHolder) {
        holder.onRecycled()
        super.onViewRecycled(holder)
    }

    private fun defaultMetrics(context: Context): RowMetrics = RowMetrics(
        portraitWidthPx = context.dp(126),
        portraitHeightPx = context.dp(189),
        landscapeWidthPx = context.dp(248),
        landscapeHeightPx = context.dp(140),
        cwWidthPx = context.dp(248),
        cwHeightPx = context.dp(140),
        cornerRadiusPx = context.dpF(12f),
        showLabels = true,
        useLandscapePosters = false
    )

    inner class RowSectionViewHolder(
        root: LinearLayout,
        sharedPool: RecyclerView.RecycledViewPool
    ) : RecyclerView.ViewHolder(root) {

        private val titleView = TextView(root.context).apply {
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 17f)
            maxLines = 1
            ellipsize = TextUtils.TruncateAt.END
            setPaddingRelative(dp(52), dp(4), dp(52), dp(6))
        }

        val rowRecycler = DpadRowRecyclerView(root.context).apply {
            setRecycledViewPool(sharedPool)
            configureAlignmentAndSpacing(
                startPaddingPx = context.dp(52),
                endPaddingPx = context.dp(52),
                verticalPaddingPx = context.dp(14),
                itemSpacingPx = context.dp(14)
            )
            onNavigateStartEdge = onOpenSidebar
        }

        private var boundRow: HeroCarouselRow? = null
        private var boundRowIndex: Int = -1
        private var cardAdapter: LeanbackUniversalAdapter? = null

        init {
            root.addView(titleView, LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            ))
            root.addView(rowRecycler, LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            ))
        }

        fun bind(row: HeroCarouselRow, rowIndex: Int, m: RowMetrics) {
            val prevKey = boundRow?.key
            if (prevKey != null && prevKey != row.key) {
                stateRegistry.saveRowState(prevKey, rowRecycler)
            }
            boundRow = row
            boundRowIndex = rowIndex

            val tokens = tokensProvider()
            titleView.text = row.title
            titleView.setTextColor(tokens.textPrimary)
            titleView.applyTvFont(tokens, bold = true)

            val isCw = row.key == MODERN_CONTINUE_WATCHING_ROW_KEY || row.key == MODERN_UPCOMING_ROW_KEY
            val isLandscape = isCw || m.useLandscapePosters
            val cardW = when {
                isCw -> m.cwWidthPx
                isLandscape -> m.landscapeWidthPx
                else -> m.portraitWidthPx
            }
            val cardH = when {
                isCw -> m.cwHeightPx
                isLandscape -> m.landscapeHeightPx
                else -> m.portraitHeightPx
            }
            val labelH = if (m.showLabels) rowRecycler.dp(40) else 0
            val totalH = cardH + labelH + rowRecycler.dp(32)
            val lp = rowRecycler.layoutParams
            if (lp.height != totalH) {
                lp.height = totalH
                rowRecycler.layoutParams = lp
            }

            val adapter = cardAdapter ?: DpadCardAdapterFactory.create(
                cardWidthPx = cardW,
                cardHeightPx = cardH,
                cornerRadiusPx = m.cornerRadiusPx,
                showLabels = m.showLabels,
                tokensProvider = tokensProvider,
                onItemFocused = { pos, _ ->
                    val currentRow = boundRow ?: return@create
                    stateRegistry.recordRowPosition(currentRow.key, pos)
                    onRowFocused(boundRowIndex, currentRow)
                    currentRow.items.list.getOrNull(pos)?.let { modernItem ->
                        onItemFocused(currentRow, pos, modernItem)
                    }
                },
                onItemClick = { card ->
                    val currentRow = boundRow ?: return@create
                    val modernItem = card.payload as? ModernCarouselItem ?: return@create
                    onItemClick(currentRow, modernItem)
                },
                onItemLongClick = { card ->
                    val currentRow = boundRow ?: return@create
                    val modernItem = card.payload as? ModernCarouselItem ?: return@create
                    onItemLongClick(currentRow, modernItem)
                },
                onLoadMore = {
                    val currentRow = boundRow ?: return@create
                    if (currentRow.hasMore) onLoadMoreRow(currentRow)
                }
            ).also {
                cardAdapter = it
                rowRecycler.adapter = it
            }

            adapter.updateConfig(
                newWidthPx = cardW,
                newHeightPx = cardH,
                newRadiusPx = m.cornerRadiusPx,
                newShowLabels = m.showLabels,
                newThemeStyle = tokens.toDpadThemeStyle(borderWidthDp = 2.0f)
            )
            val mapped = row.items.list.map { item -> item.toCardItem(isLandscape = isLandscape, isWatched = isWatched) }
            adapter.submitItems(mapped)
            if (prevKey != row.key) {
                stateRegistry.restoreRowState(row.key, rowRecycler)
            }
        }

        fun onRecycled() {
            boundRow?.key?.let { stateRegistry.saveRowState(it, rowRecycler) }
            boundRow = null
        }
    }

    private companion object {
        const val PAYLOAD_METRICS = "metrics"
        const val PAYLOAD_ITEMS = "items"
    }
}

internal fun ModernCarouselItem.toCardItem(
    isLandscape: Boolean,
    isWatched: (MetaPreview) -> Boolean
): LeanbackCardItem.Poster {
    val progressPct: Int? = when (val p = payload) {
        is ModernPayload.ContinueWatching -> when (val cw = p.item) {
            is ContinueWatchingItem.InProgress -> cw.progress.progressPercentage.times(100f).toInt().coerceIn(1, 100)
            is ContinueWatchingItem.NextUp -> null
        }
        else -> null
    }
    val watched = metaPreview != null && isWatched(metaPreview)
    val badge = when (val p = payload) {
        is ModernPayload.ContinueWatching -> when (val cw = p.item) {
            is ContinueWatchingItem.NextUp -> cw.info.airDateLabel ?: "S${cw.info.season} E${cw.info.episode}"
            is ContinueWatchingItem.InProgress -> cw.progress.season?.let { s ->
                cw.progress.episode?.let { e -> "S$s E$e" }
            }
        }
        else -> metaPreview?.imdbRating?.let { "★ %.1f".format(it) }
    }
    return LeanbackCardItem.Poster(
        key = key,
        title = title,
        imageUrl = imageUrl ?: heroPreview.poster ?: heroPreview.backdrop,
        fallbackImageUrl = (payload as? ModernPayload.ContinueWatching)?.fallbackImageUrl ?: heroPreview.backdrop,
        subtitle = subtitle,
        isLandscape = isLandscape,
        progressPercent = progressPct,
        badgeText = badge,
        isWatched = watched,
        payload = this,
        backdropUrl = heroPreview.backdrop,
        logoUrl = heroPreview.logo,
        ageRating = heroPreview.ageRatingText,
        description = heroPreview.description
    )
}
