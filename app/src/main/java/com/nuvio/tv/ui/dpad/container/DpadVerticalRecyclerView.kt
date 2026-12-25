package com.nuvio.tv.ui.dpad.container

import android.content.Context
import android.util.AttributeSet
import android.view.KeyEvent
import android.view.ViewGroup
import androidx.recyclerview.widget.RecyclerView
import com.rubensousa.dpadrecyclerview.ChildAlignment
import com.rubensousa.dpadrecyclerview.DpadRecyclerView
import com.rubensousa.dpadrecyclerview.OnViewHolderSelectedListener
import com.rubensousa.dpadrecyclerview.ParentAlignment
import com.rubensousa.dpadrecyclerview.spacing.DpadLinearSpacingDecoration

/**
 * Hardware-accelerated Vertical [DpadRecyclerView] used as the outer nested host for Home,
 * MetaDetails, Search, Stream Picker, Live TV panels, Settings, and Dialog choice lists.
 *
 * Eliminates the Compose `LazyColumn` ↔ `AndroidView(HorizontalGridView)` interop layer
 * responsible for 60–79% vertical scroll jank on 2 GB RAM Android TV boxes.
 */
class DpadVerticalRecyclerView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
    defStyleAttr: Int = 0
) : DpadRecyclerView(context, attrs, defStyleAttr) {

    var onNavigateUpOnFirstItem: (() -> Boolean)? = null
    var onNavigateDownOnLastItem: (() -> Boolean)? = null
    var onNavigateStartEdge: (() -> Boolean)? = null
    var onNavigateEndEdge: (() -> Boolean)? = null
    var onNavigateBack: (() -> Boolean)? = null
    var onLoadMore: (() -> Unit)? = null
    var onRowSelected: ((position: Int, viewHolder: RecyclerView.ViewHolder?) -> Unit)? = null
    var loadMoreThreshold: Int = 3

    private var spacingDecoration: DpadLinearSpacingDecoration? = null
    private var lastLoadMoreCount: Int = -1

    init {
        setOrientation(RecyclerView.VERTICAL)
        clipChildren = false
        clipToPadding = false
        descendantFocusability = ViewGroup.FOCUS_AFTER_DESCENDANTS
        itemAnimator = null
        setItemViewCacheSize(4)
        setFocusSearchDebounceMs(DEFAULT_VERTICAL_DEBOUNCE_MS)
        setParentAlignment(
            ParentAlignment(
                edge = ParentAlignment.Edge.MIN,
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
                onRowSelected?.invoke(position, child)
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

    fun configureVerticalLayout(
        topKeylinePx: Int = 0,
        paddingStartPx: Int = 0,
        paddingTopPx: Int = 0,
        paddingEndPx: Int = 0,
        paddingBottomPx: Int = 0,
        itemSpacingPx: Int = 0,
        edgeMode: ParentAlignment.Edge = ParentAlignment.Edge.MIN,
        alignmentFraction: Float = 0f
    ) {
        setPaddingRelative(paddingStartPx, paddingTopPx, paddingEndPx, paddingBottomPx)
        setParentAlignment(
            ParentAlignment(
                edge = edgeMode,
                fraction = alignmentFraction,
                offset = topKeylinePx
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

    private fun handleEdgeKeyEvent(event: KeyEvent): Boolean {
        if (event.action == KeyEvent.ACTION_DOWN) {
            val isRtl = layoutDirection == LAYOUT_DIRECTION_RTL
            val pos = getSelectedPosition()
            val count = adapter?.itemCount ?: 0
            val startKey = if (isRtl) KeyEvent.KEYCODE_DPAD_RIGHT else KeyEvent.KEYCODE_DPAD_LEFT
            val endKey = if (isRtl) KeyEvent.KEYCODE_DPAD_LEFT else KeyEvent.KEYCODE_DPAD_RIGHT

            when (event.keyCode) {
                KeyEvent.KEYCODE_DPAD_UP -> if (pos <= 0 && onNavigateUpOnFirstItem?.invoke() == true) return true
                KeyEvent.KEYCODE_DPAD_DOWN -> if (count > 0 && pos >= count - 1 && onNavigateDownOnLastItem?.invoke() == true) return true
                startKey -> if (onNavigateStartEdge?.invoke() == true) return true
                endKey -> if (onNavigateEndEdge?.invoke() == true) return true
                KeyEvent.KEYCODE_BACK -> if (onNavigateBack?.invoke() == true) return true
            }
        }
        return false
    }

    companion object {
        const val DEFAULT_VERTICAL_DEBOUNCE_MS: Int = 95
    }
}
