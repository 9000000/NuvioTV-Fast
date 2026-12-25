package com.nuvio.tv.ui.dpad.container

import android.content.Context
import android.util.AttributeSet
import android.view.KeyEvent
import android.view.ViewGroup
import androidx.recyclerview.widget.RecyclerView
import com.rubensousa.dpadrecyclerview.ChildAlignment
import com.rubensousa.dpadrecyclerview.DpadRecyclerView
import com.rubensousa.dpadrecyclerview.DpadSpanSizeLookup
import com.rubensousa.dpadrecyclerview.OnViewHolderSelectedListener
import com.rubensousa.dpadrecyclerview.ParentAlignment
import com.rubensousa.dpadrecyclerview.spacing.DpadGridSpacingDecoration

/**
 * Hardware-accelerated 2D Grid [DpadRecyclerView] supporting adaptive span counts and
 * [DpadSpanSizeLookup] (full-span headers/rows mixed seamlessly with N-column poster grids).
 *
 * Replaces Compose `LazyVerticalGrid` and Leanback `VerticalGridView` (`InteropVerticalGridView`).
 */
class DpadGridRecyclerView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
    defStyleAttr: Int = 0
) : DpadRecyclerView(context, attrs, defStyleAttr) {

    var onNavigateUpOnFirstRow: (() -> Boolean)? = null
    var onNavigateDownOnLastRow: (() -> Boolean)? = null
    var onNavigateStartEdge: (() -> Boolean)? = null
    var onNavigateEndEdge: (() -> Boolean)? = null
    var onNavigateBack: (() -> Boolean)? = null
    var onLoadMore: (() -> Unit)? = null
    var onItemSelected: ((position: Int, viewHolder: RecyclerView.ViewHolder?) -> Unit)? = null

    var currentSpanCount: Int = 5
        private set

    private var spacingDecoration: DpadGridSpacingDecoration? = null
    private var lastLoadMoreCount: Int = -1

    init {
        setOrientation(RecyclerView.VERTICAL)
        setSpanCount(currentSpanCount)
        clipChildren = false
        clipToPadding = false
        descendantFocusability = ViewGroup.FOCUS_AFTER_DESCENDANTS
        itemAnimator = null
        setItemViewCacheSize(12)
        setFocusSearchDebounceMs(DEFAULT_GRID_DEBOUNCE_MS)
        setParentAlignment(
            ParentAlignment(
                edge = ParentAlignment.Edge.MIN,
                fraction = 0.2f,
                offset = 0
            )
        )
        setChildAlignment(
            ChildAlignment(
                fraction = 0f,
                offset = 0,
                includePadding = false
            )
        )
        addOnViewHolderSelectedListener(object : OnViewHolderSelectedListener {
            override fun onViewHolderSelected(
                parent: DpadRecyclerView,
                child: RecyclerView.ViewHolder?,
                position: Int,
                subPosition: Int
            ) {
                onItemSelected?.invoke(position, child)
                val total = adapter?.itemCount ?: 0
                if (total > 0 && position >= total - (currentSpanCount * 2) && total != lastLoadMoreCount) {
                    lastLoadMoreCount = total
                    post { onLoadMore?.invoke() }
                }
            }
        })
        setOnKeyInterceptListener(object : DpadRecyclerView.OnKeyInterceptListener {
            override fun onInterceptKeyEvent(event: KeyEvent): Boolean = handleEdgeKeyEvent(event)
        })
    }

    fun configureGrid(
        spanCount: Int,
        horizontalSpacingPx: Int,
        verticalSpacingPx: Int,
        paddingStartPx: Int = 0,
        paddingTopPx: Int = 0,
        paddingEndPx: Int = paddingStartPx,
        paddingBottomPx: Int = 0,
        spanSizeLookup: DpadSpanSizeLookup? = null
    ) {
        val safeSpan = spanCount.coerceAtLeast(1)
        if (currentSpanCount != safeSpan) {
            currentSpanCount = safeSpan
            setSpanCount(safeSpan)
        }
        if (spanSizeLookup != null) {
            setSpanSizeLookup(spanSizeLookup)
        }
        setPaddingRelative(paddingStartPx, paddingTopPx, paddingEndPx, paddingBottomPx)
        setParentAlignment(
            ParentAlignment(
                edge = ParentAlignment.Edge.MIN,
                fraction = 0f,
                offset = paddingTopPx
            )
        )
        spacingDecoration?.let { removeItemDecoration(it) }
        val dec = DpadGridSpacingDecoration.create(
            itemSpacing = verticalSpacingPx,
            perpendicularItemSpacing = horizontalSpacingPx,
            edgeSpacing = 0
        )
        spacingDecoration = dec
        addItemDecoration(dec)
    }

    fun resetLoadMoreGate() {
        lastLoadMoreCount = -1
    }

    private fun handleEdgeKeyEvent(event: KeyEvent): Boolean {
        if (event.action == KeyEvent.ACTION_DOWN) {
            val isRtl = layoutDirection == LAYOUT_DIRECTION_RTL
            val pos = getSelectedPosition()
            val count = adapter?.itemCount ?: 0
            val startKey = if (isRtl) KeyEvent.KEYCODE_DPAD_RIGHT else KeyEvent.KEYCODE_DPAD_LEFT
            val endKey = if (isRtl) KeyEvent.KEYCODE_DPAD_LEFT else KeyEvent.KEYCODE_DPAD_RIGHT
            val col = if (currentSpanCount > 0 && pos >= 0) pos % currentSpanCount else 0

            when (event.keyCode) {
                startKey -> if (col == 0 && onNavigateStartEdge?.invoke() == true) return true
                endKey -> if ((col == currentSpanCount - 1 || pos == count - 1) && onNavigateEndEdge?.invoke() == true) return true
                KeyEvent.KEYCODE_DPAD_UP -> if (pos in 0 until currentSpanCount && onNavigateUpOnFirstRow?.invoke() == true) return true
                KeyEvent.KEYCODE_DPAD_DOWN -> if (count > 0 && pos >= count - currentSpanCount && onNavigateDownOnLastRow?.invoke() == true) return true
                KeyEvent.KEYCODE_BACK -> if (onNavigateBack?.invoke() == true) return true
            }
        }
        return false
    }

    companion object {
        const val DEFAULT_GRID_DEBOUNCE_MS: Int = 95

        fun computeAdaptiveColumns(
            availableWidthPx: Int,
            cardWidthPx: Int,
            horizontalSpacingPx: Int,
            minColumns: Int = 2,
            maxColumns: Int = 8
        ): Int {
            val safeMin = minColumns.coerceAtLeast(1)
            val safeMax = maxColumns.coerceAtLeast(safeMin)
            if (availableWidthPx <= 0 || cardWidthPx <= 0) return safeMin
            val step = cardWidthPx + horizontalSpacingPx
            if (step <= 0) return safeMin
            val cols = (availableWidthPx + horizontalSpacingPx) / step
            return cols.coerceIn(safeMin, safeMax)
        }
    }
}
