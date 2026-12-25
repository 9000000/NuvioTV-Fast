package com.nuvio.tv.ui.dpad.container

import android.content.Context
import android.graphics.Rect
import android.util.AttributeSet
import android.view.KeyEvent
import android.view.View
import android.view.ViewGroup
import androidx.recyclerview.widget.RecyclerView
import com.rubensousa.dpadrecyclerview.ChildAlignment
import com.rubensousa.dpadrecyclerview.DpadRecyclerView
import com.rubensousa.dpadrecyclerview.OnViewHolderSelectedListener
import com.rubensousa.dpadrecyclerview.ParentAlignment
import com.rubensousa.dpadrecyclerview.spacing.DpadLinearSpacingDecoration

/**
 * Hardware-accelerated Horizontal [DpadRecyclerView] tuned for Android TV media carousels
 * (Modern Home rows, Classic Home rows, Detail episodes/cast/similar rows, Filter chip bars).
 *
 * Replaces both Compose `LazyRow` and Leanback `HorizontalGridView` (`InteropHorizontalGridView`).
 */
class DpadRowRecyclerView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
    defStyleAttr: Int = 0
) : DpadRecyclerView(context, attrs, defStyleAttr) {

    var onNavigateStartEdge: (() -> Boolean)? = null
    var onNavigateEndEdge: (() -> Boolean)? = null
    var onNavigateUp: (() -> Boolean)? = null
    var onNavigateDown: (() -> Boolean)? = null
    var onNavigateBack: (() -> Boolean)? = null
    var onLoadMore: (() -> Unit)? = null
    var onItemSelected: ((position: Int, viewHolder: RecyclerView.ViewHolder?) -> Unit)? = null
    var loadMoreThreshold: Int = 5

    private var spacingDecoration: DpadLinearSpacingDecoration? = null
    private val tempRect = Rect()
    private var lastLoadMoreCount: Int = -1

    init {
        setOrientation(RecyclerView.HORIZONTAL)
        clipChildren = false
        clipToPadding = false
        descendantFocusability = ViewGroup.FOCUS_AFTER_DESCENDANTS
        itemAnimator = null
        setItemViewCacheSize(8)
        setFocusSearchDebounceMs(DEFAULT_HORIZONTAL_DEBOUNCE_MS)
        setParentAlignment(
            ParentAlignment(
                edge = ParentAlignment.Edge.NONE,
                fraction = 0f,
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
                if (total > 0 && position >= total - loadMoreThreshold && total != lastLoadMoreCount) {
                    lastLoadMoreCount = total
                    post { onLoadMore?.invoke() }
                }
            }
        })
        setOnKeyInterceptListener(object : DpadRecyclerView.OnKeyInterceptListener {
            override fun onInterceptKeyEvent(event: KeyEvent): Boolean = handleEdgeKeyEvent(event)
        })
    }

    fun configureAlignmentAndSpacing(
        startPaddingPx: Int,
        endPaddingPx: Int = startPaddingPx,
        verticalPaddingPx: Int = 0,
        itemSpacingPx: Int = 0,
        edgeMode: ParentAlignment.Edge = ParentAlignment.Edge.NONE
    ) {
        setPaddingRelative(startPaddingPx, verticalPaddingPx, endPaddingPx, verticalPaddingPx)
        setParentAlignment(
            ParentAlignment(
                edge = edgeMode,
                fraction = 0f,
                offset = startPaddingPx
            )
        )
        spacingDecoration?.let { removeItemDecoration(it) }
        if (itemSpacingPx > 0) {
            val dec = DpadLinearSpacingDecoration.create(
                itemSpacing = itemSpacingPx,
                edgeSpacing = 0,
                perpendicularEdgeSpacing = 0
            )
            spacingDecoration = dec
            addItemDecoration(dec)
        } else {
            spacingDecoration = null
        }
    }

    fun resetLoadMoreGate() {
        lastLoadMoreCount = -1
    }

    fun ensureExpandedChildVisible(childView: View) {
        if (!isAttachedToWindow || !childView.isAttachedToWindow || width <= 0) return
        tempRect.set(0, 0, childView.width, childView.height)
        val ok = runCatching { offsetDescendantRectToMyCoords(childView, tempRect); true }.getOrDefault(false)
        if (!ok) return
        val isRtl = layoutDirection == LAYOUT_DIRECTION_RTL
        if (!isRtl) {
            val overflow = tempRect.right - (width - paddingRight)
            if (overflow > 0) smoothScrollBy(overflow, 0)
        } else {
            val overflow = tempRect.left - paddingLeft
            if (overflow < 0) smoothScrollBy(overflow, 0)
        }
    }

    private fun handleEdgeKeyEvent(event: KeyEvent): Boolean {
        if (event.action == KeyEvent.ACTION_DOWN) {
            val isRtl = layoutDirection == LAYOUT_DIRECTION_RTL
            val pos = getSelectedPosition()
            val count = adapter?.itemCount ?: 0
            val startKey = if (isRtl) KeyEvent.KEYCODE_DPAD_RIGHT else KeyEvent.KEYCODE_DPAD_LEFT
            val endKey = if (isRtl) KeyEvent.KEYCODE_DPAD_LEFT else KeyEvent.KEYCODE_DPAD_RIGHT

            when (event.keyCode) {
                startKey -> if (pos <= 0 && onNavigateStartEdge?.invoke() == true) return true
                endKey -> if (count > 0 && pos >= count - 1 && onNavigateEndEdge?.invoke() == true) return true
                KeyEvent.KEYCODE_DPAD_UP -> if (onNavigateUp?.invoke() == true) return true
                KeyEvent.KEYCODE_DPAD_DOWN -> if (onNavigateDown?.invoke() == true) return true
                KeyEvent.KEYCODE_BACK -> if (onNavigateBack?.invoke() == true) return true
            }
        }
        return false
    }

    companion object {
        const val DEFAULT_HORIZONTAL_DEBOUNCE_MS: Int = 115
    }
}
