package com.nuvio.tv.ui.screens.home

import android.content.Context
import android.graphics.Rect
import android.os.SystemClock
import android.util.AttributeSet
import android.view.KeyEvent
import android.view.View
import android.view.ViewGroup
import android.view.animation.DecelerateInterpolator
import android.view.animation.Interpolator
import android.view.animation.LinearInterpolator
import androidx.leanback.widget.BaseGridView
import androidx.leanback.widget.OnChildViewHolderSelectedListener
import androidx.leanback.widget.VerticalGridView
import androidx.recyclerview.widget.RecyclerView
import com.nuvio.tv.core.image.HomePosterScroll
import com.nuvio.tv.ui.leanback.core.LeanbackArtworkLoader

private const val CLASSIC_VERTICAL_EXTRA_LAYOUT_SPACE_DP = 360f
private const val CLASSIC_VERTICAL_HOLD_IDLE_TIMEOUT_MS = 380L
private val CLASSIC_VERTICAL_STEP_INTERPOLATOR = DecelerateInterpolator(1.35f)
private val CLASSIC_VERTICAL_HOLD_INTERPOLATOR = LinearInterpolator()

/**
 * Single native [VerticalGridView] hosting all Classic Home rows inside one `AndroidView`.
 *
 * Hosts `HeroCarousel` at position 0 via a single-slot `ComposeView` ViewHolder when enabled,
 * and recycles all horizontal rows below (Continue Watching, Upcoming, Catalogs, Collections)
 * across both row-level (`rowPool`) and card-level (`sharedCardPool`) RecycledViewPools.
 */
class ClassicHomeVerticalGridView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
    defStyleAttr: Int = 0
) : VerticalGridView(context, attrs, defStyleAttr) {

    var animationsEnabled: Boolean = true
    var isSidebarExpandedProvider: () -> Boolean = { false }
    var activeRowKeyProvider: () -> String? = { null }
    var onNavigateUpOnFirstRow: (() -> Boolean)? = null
    var onFastScrollingChanged: ((Boolean) -> Unit)? = null
    var onRequestHeroFocus: (() -> Boolean)? = null
    var onActiveRowSelected: ((rowKey: String, adapterIndex: Int) -> Unit)? = null
    var onVisibleRangeChanged: ((firstIdx: Int, lastIdx: Int, firstOffsetPx: Int, visibleIndices: List<Int>) -> Unit)? = null
    var onScrollStateChangedCallback: ((scrolling: Boolean, holding: Boolean) -> Unit)? = null

    internal var configuredRowSpacingPx: Int = Int.MIN_VALUE
    internal var configuredTopPaddingPx: Int = Int.MIN_VALUE
    internal var configuredBottomPaddingPx: Int = Int.MIN_VALUE
    internal var configuredAlignmentOffsetPx: Int = Int.MIN_VALUE

    var isHoldingVerticalKey: Boolean = false
        private set

    private var lastVerticalRepeatAtMs: Long = 0L
    private var holdCurrentRowIndex: Int = RecyclerView.NO_POSITION
    private var pendingFocusRowIndex: Int = RecyclerView.NO_POSITION
    private var pendingFocusCardIndex: Int = -1
    private var lastPublishedFirstIdx: Int = Int.MIN_VALUE
    private var lastPublishedLastIdx: Int = Int.MIN_VALUE
    private var lastPublishedFirstOffsetPx: Int = Int.MIN_VALUE
    private var clearFocusDepth: Int = 0

    private val holdIdleTimeoutRunnable = Runnable {
        if (isHoldingVerticalKey) {
            endVerticalHoldScroll()
        }
    }

    private val rowsAdapter: ClassicHomeRowsAdapter?
        get() = adapter as? ClassicHomeRowsAdapter

    init {
        setNumColumns(1)
        focusScrollStrategy = BaseGridView.FOCUS_SCROLL_ALIGNED
        windowAlignment = BaseGridView.WINDOW_ALIGN_BOTH_EDGE
        windowAlignmentOffsetPercent = BaseGridView.WINDOW_ALIGN_OFFSET_PERCENT_DISABLED
        itemAlignmentOffset = 0
        itemAlignmentOffsetPercent = 0f
        clipToPadding = false
        clipChildren = false
        descendantFocusability = ViewGroup.FOCUS_AFTER_DESCENDANTS
        itemAnimator = null
        layoutManager?.isItemPrefetchEnabled = true
        setItemViewCacheSize(4)
        setExtraLayoutSpace(
            (CLASSIC_VERTICAL_EXTRA_LAYOUT_SPACE_DP * resources.displayMetrics.density)
                .toInt()
                .coerceAtLeast(1)
        )
        setSmoothScrollSpeedFactor(VERTICAL_SMOOTH_SCROLL_SPEED_FACTOR)
        setSmoothScrollByBehavior(object : SmoothScrollByBehavior {
            override fun configSmoothScrollByDuration(dx: Int, dy: Int): Int {
                return if (dy != 0 && dx == 0) {
                    resolveVerticalSmoothScrollDurationMs(isHolding = isHoldingVerticalKey, dy = dy)
                } else {
                    RecyclerView.UNDEFINED_DURATION
                }
            }

            override fun configSmoothScrollByInterpolator(dx: Int, dy: Int): Interpolator? {
                return if (dy != 0 && dx == 0) {
                    if (isHoldingVerticalKey) CLASSIC_VERTICAL_HOLD_INTERPOLATOR else CLASSIC_VERTICAL_STEP_INTERPOLATOR
                } else {
                    null
                }
            }
        })

        addOnScrollListener(object : RecyclerView.OnScrollListener() {
            override fun onScrollStateChanged(recyclerView: RecyclerView, newState: Int) {
                val scrolling = newState != RecyclerView.SCROLL_STATE_IDLE
                if (scrolling) {
                    HomePosterScroll.reportScrolling()
                } else {
                    HomePosterScroll.reportStopped()
                }
                onScrollStateChangedCallback?.invoke(scrolling, isHoldingVerticalKey)
                publishVisibleRange()

                if (!scrolling && !isHoldingVerticalKey) {
                    val targetIdx = pendingFocusRowIndex
                    if (targetIdx != RecyclerView.NO_POSITION) {
                        val cardIdx = pendingFocusCardIndex
                        pendingFocusRowIndex = RecyclerView.NO_POSITION
                        pendingFocusCardIndex = -1
                        focusRowHolder(targetIdx, cardIdx)
                    }
                    rowsAdapter?.refreshAllVisibleRowImages()
                }
            }

            override fun onScrolled(recyclerView: RecyclerView, dx: Int, dy: Int) {
                publishVisibleRange()
            }
        })

        addOnChildViewHolderSelectedListener(object : OnChildViewHolderSelectedListener() {
            override fun onChildViewHolderSelected(
                parent: RecyclerView,
                child: RecyclerView.ViewHolder?,
                position: Int,
                subposition: Int
            ) {
                publishVisibleRange()
                if (isHoldingVerticalKey || isSidebarExpandedProvider()) return
                if (pendingFocusRowIndex == position) {
                    val cardIdx = pendingFocusCardIndex
                    pendingFocusRowIndex = RecyclerView.NO_POSITION
                    pendingFocusCardIndex = -1
                    focusRowHolder(position, cardIdx)
                }
            }
        })
    }

    internal fun publishVisibleRange(force: Boolean = false) {
        val count = childCount
        if (count == 0) return
        val viewHeight = height
        val topBound = paddingTop
        var firstIdx = Int.MAX_VALUE
        var lastIdx = Int.MIN_VALUE
        var firstOffsetPx = 0
        val visible = ArrayList<Int>(count)
        for (i in 0 until count) {
            val child = getChildAt(i) ?: continue
            // Exclude rows kept attached solely inside extraLayoutSpace above/below the viewport
            // so Classic Hero backdrop fade and visible range remain exact.
            if (viewHeight > 0 && (child.bottom <= topBound || child.top >= viewHeight)) {
                continue
            }
            val pos = getChildAdapterPosition(child)
            if (pos != RecyclerView.NO_POSITION) {
                visible.add(pos)
                if (pos < firstIdx) {
                    firstIdx = pos
                    firstOffsetPx = (topBound - child.top).coerceAtLeast(0)
                }
                if (pos > lastIdx) {
                    lastIdx = pos
                }
            }
        }
        if (firstIdx == Int.MAX_VALUE || lastIdx == Int.MIN_VALUE) return
        if (!force &&
            firstIdx == lastPublishedFirstIdx &&
            lastIdx == lastPublishedLastIdx &&
            firstOffsetPx == lastPublishedFirstOffsetPx
        ) {
            return
        }
        lastPublishedFirstIdx = firstIdx
        lastPublishedLastIdx = lastIdx
        lastPublishedFirstOffsetPx = firstOffsetPx
        visible.sort()
        onVisibleRangeChanged?.invoke(firstIdx, lastIdx, firstOffsetPx, visible)
    }

    override fun smoothScrollBy(dx: Int, dy: Int) {
        if (dy != 0 && dx == 0) {
            val duration = resolveVerticalSmoothScrollDurationMs(isHolding = isHoldingVerticalKey, dy = dy)
            val interpolator = if (isHoldingVerticalKey) {
                CLASSIC_VERTICAL_HOLD_INTERPOLATOR
            } else {
                CLASSIC_VERTICAL_STEP_INTERPOLATOR
            }
            super.smoothScrollBy(dx, dy, interpolator, duration)
        } else {
            super.smoothScrollBy(dx, dy)
        }
    }

    override fun onDetachedFromWindow() {
        removeCallbacks(holdIdleTimeoutRunnable)
        if (isHoldingVerticalKey) {
            isHoldingVerticalKey = false
            LeanbackArtworkLoader.isHoldScrolling = false
            onFastScrollingChanged?.invoke(false)
        }
        HomePosterScroll.reportStopped()
        super.onDetachedFromWindow()
    }

    override fun onLayout(changed: Boolean, l: Int, t: Int, r: Int, b: Int) {
        try {
            super.onLayout(changed, l, t, r, b)
            publishVisibleRange()
        } catch (e: Exception) {
            android.util.Log.e("ClassicHomeVerticalGrid", "Layout error in classic vertical grid", e)
        }
    }

    override fun removeViewAt(index: Int) {
        try { super.removeViewAt(index) } catch (_: Exception) {}
    }

    override fun removeViews(start: Int, count: Int) {
        try { super.removeViews(start, count) } catch (_: Exception) {}
    }

    override fun removeView(view: View) {
        try { super.removeView(view) } catch (_: Exception) {}
    }

    override fun removeViewInLayout(view: View?) {
        try { super.removeViewInLayout(view) } catch (_: Exception) {}
    }

    override fun clearFocus() {
        clearFocusDepth++
        try {
            super.clearFocus()
        } finally {
            clearFocusDepth--
        }
    }

    override fun requestFocus(direction: Int, previouslyFocusedRect: Rect?): Boolean {
        if (clearFocusDepth > 0 || isSidebarExpandedProvider()) return false
        if (isHoldingVerticalKey) {
            return super.requestFocus(direction, previouslyFocusedRect)
        }
        descendantFocusability = ViewGroup.FOCUS_AFTER_DESCENDANTS
        if (restoreFocusToActiveRow()) {
            return true
        }
        return super.requestFocus(direction, previouslyFocusedRect)
    }

    fun scrollToRowIndex(index: Int, offsetPx: Int = 0, smooth: Boolean = false) {
        val count = rowsAdapter?.itemCount ?: return
        if (count <= 0) return
        val clamped = index.coerceIn(0, count - 1)
        if (smooth && animationsEnabled) {
            setSelectedPositionSmooth(clamped)
        } else {
            setSelectedPosition(clamped)
            if (offsetPx > 0) {
                post {
                    if (isAttachedToWindow) {
                        scrollBy(0, offsetPx)
                        publishVisibleRange()
                    }
                }
            }
        }
    }

    fun focusRowByKey(rowKey: String, cardIndex: Int = -1, smoothScroll: Boolean = false): Boolean {
        val adapterRef = rowsAdapter ?: return false
        val idx = adapterRef.indexOfRowKey(rowKey)
        if (idx < 0) return false
        descendantFocusability = ViewGroup.FOCUS_AFTER_DESCENDANTS
        pendingFocusRowIndex = idx
        pendingFocusCardIndex = cardIndex
        if (selectedPosition != idx) {
            if (smoothScroll && animationsEnabled) {
                setSelectedPositionSmooth(idx)
            } else {
                setSelectedPosition(idx)
            }
        }
        val holder = findViewHolderForAdapterPosition(idx)
        if (holder != null) {
            pendingFocusRowIndex = RecyclerView.NO_POSITION
            pendingFocusCardIndex = -1
            focusViewHolderDirect(holder, cardIndex)
            return true
        }
        post {
            if (isAttachedToWindow && !isSidebarExpandedProvider() && !isHoldingVerticalKey) {
                focusRowHolder(idx, cardIndex)
            }
        }
        return true
    }

    fun restoreFocusToActiveRow(): Boolean {
        if (isSidebarExpandedProvider()) return false
        val adapterRef = rowsAdapter ?: return false
        val rows = adapterRef.currentRows()
        if (rows.isEmpty()) return false
        val activeKey = activeRowKeyProvider()
        val idx = activeKey?.let { adapterRef.indexOfRowKey(it) }?.takeIf { it in rows.indices }
            ?: 0
        val row = rows[idx]
        val cardIdx = when (row) {
            is ClassicHomeListRow.HeroRow -> -1
            is ClassicHomeListRow.NativeCardsRow -> adapterRef.savedCardIndexFor(row.key, row.items.size)
        }
        return focusRowByKey(row.key, cardIdx, smoothScroll = false)
    }

    fun stepRow(direction: Int): Boolean {
        if (isHoldingVerticalKey) {
            endVerticalHoldScroll()
        }
        holdCurrentRowIndex = RecyclerView.NO_POSITION
        val adapterRef = rowsAdapter ?: return false
        val rows = adapterRef.currentRows()
        if (rows.isEmpty()) return false

        val currentIdx = activeRowKeyProvider()?.let { adapterRef.indexOfRowKey(it) }
            ?.takeIf { it in rows.indices }
            ?: selectedPosition.coerceIn(0, rows.lastIndex)

        val targetIdx = findNextClassicRowIndex(rows, currentIdx, direction)
        if (direction < 0 && targetIdx < 0) {
            return onNavigateUpOnFirstRow?.invoke() == true
        }
        if (targetIdx !in rows.indices) return false

        val targetRow = rows[targetIdx]
        val targetCardIdx = when (targetRow) {
            is ClassicHomeListRow.HeroRow -> -1
            is ClassicHomeListRow.NativeCardsRow -> adapterRef.savedCardIndexFor(targetRow.key, targetRow.items.size)
        }
        onActiveRowSelected?.invoke(targetRow.key, targetIdx)
        pendingFocusRowIndex = targetIdx
        pendingFocusCardIndex = targetCardIdx

        if (animationsEnabled) {
            setSelectedPositionSmooth(targetIdx)
        } else {
            setSelectedPosition(targetIdx)
        }

        val holder = findViewHolderForAdapterPosition(targetIdx)
        if (holder != null) {
            pendingFocusRowIndex = RecyclerView.NO_POSITION
            pendingFocusCardIndex = -1
            focusViewHolderDirect(holder, targetCardIdx)
        } else {
            isFocusable = true
            isFocusableInTouchMode = true
            if (!hasFocus()) {
                super.requestFocus()
            }
            post {
                if (isAttachedToWindow && !isSidebarExpandedProvider() && !isHoldingVerticalKey) {
                    focusRowHolder(targetIdx, targetCardIdx)
                }
            }
        }
        return true
    }

    fun onVerticalHoldRepeat(direction: Int): Boolean {
        val adapterRef = rowsAdapter ?: return false
        val rows = adapterRef.currentRows()
        if (rows.isEmpty()) return false

        val now = SystemClock.uptimeMillis()
        if (isHoldingVerticalKey && now - lastVerticalRepeatAtMs < VERTICAL_REPEAT_INTERVAL_MS) {
            armHoldIdleTimeout()
            return true
        }
        lastVerticalRepeatAtMs = now

        val currentIdx = if (isHoldingVerticalKey && holdCurrentRowIndex in rows.indices) {
            holdCurrentRowIndex
        } else {
            activeRowKeyProvider()?.let { adapterRef.indexOfRowKey(it) }
                ?.takeIf { it in rows.indices }
                ?: selectedPosition.coerceIn(0, rows.lastIndex)
        }
        val targetIdx = findNextClassicRowIndex(rows, currentIdx, direction)
        if (targetIdx !in rows.indices) {
            if (isHoldingVerticalKey) endVerticalHoldScroll()
            return true
        }

        if (!isHoldingVerticalKey) {
            isHoldingVerticalKey = true
            LeanbackArtworkLoader.isHoldScrolling = true
            HomePosterScroll.reportScrolling()
            onFastScrollingChanged?.invoke(true)
            onScrollStateChangedCallback?.invoke(true, true)
            descendantFocusability = ViewGroup.FOCUS_BLOCK_DESCENDANTS
            isFocusable = true
            isFocusableInTouchMode = true
            if (!hasFocus()) {
                super.requestFocus()
            }
        }

        val targetRow = rows[targetIdx]
        val cardIdx = when (targetRow) {
            is ClassicHomeListRow.HeroRow -> -1
            is ClassicHomeListRow.NativeCardsRow -> adapterRef.savedCardIndexFor(targetRow.key, targetRow.items.size)
        }
        // Defer Compose activeRow updates until hold release to keep 60fps during rapid vertical hold.
        holdCurrentRowIndex = targetIdx
        pendingFocusRowIndex = targetIdx
        pendingFocusCardIndex = cardIdx

        if (animationsEnabled) {
            setSelectedPositionSmooth(targetIdx)
        } else {
            setSelectedPosition(targetIdx)
        }
        armHoldIdleTimeout()
        return true
    }

    fun endVerticalHoldScroll() {
        removeCallbacks(holdIdleTimeoutRunnable)
        val wasHolding = isHoldingVerticalKey
        val holdLandedIdx = holdCurrentRowIndex
        holdCurrentRowIndex = RecyclerView.NO_POSITION
        isHoldingVerticalKey = false
        LeanbackArtworkLoader.isHoldScrolling = false
        if (wasHolding) {
            onFastScrollingChanged?.invoke(false)
            HomePosterScroll.reportStopped()
            onScrollStateChangedCallback?.invoke(scrollState != RecyclerView.SCROLL_STATE_IDLE, false)
        }
        descendantFocusability = ViewGroup.FOCUS_AFTER_DESCENDANTS

        val adapterRef = rowsAdapter ?: return
        val rows = adapterRef.currentRows()
        if (rows.isEmpty()) return

        val landedIdx = when {
            holdLandedIdx in rows.indices -> holdLandedIdx
            pendingFocusRowIndex in rows.indices -> pendingFocusRowIndex
            selectedPosition in rows.indices -> selectedPosition
            else -> 0
        }
        val landedRow = rows[landedIdx]
        val cardIdx = when (landedRow) {
            is ClassicHomeListRow.HeroRow -> -1
            is ClassicHomeListRow.NativeCardsRow -> adapterRef.savedCardIndexFor(landedRow.key, landedRow.items.size)
        }
        pendingFocusRowIndex = landedIdx
        pendingFocusCardIndex = cardIdx
        onActiveRowSelected?.invoke(landedRow.key, landedIdx)
        publishVisibleRange(force = true)
        adapterRef.refreshAllVisibleRowImages()
        focusRowHolder(landedIdx, cardIdx)
    }

    private fun armHoldIdleTimeout() {
        removeCallbacks(holdIdleTimeoutRunnable)
        postDelayed(holdIdleTimeoutRunnable, CLASSIC_VERTICAL_HOLD_IDLE_TIMEOUT_MS)
    }

    private fun focusRowHolder(rowIndex: Int, cardIndex: Int, retryCount: Int = 0) {
        if (!isAttachedToWindow || isSidebarExpandedProvider() || isHoldingVerticalKey) return
        val holder = findViewHolderForAdapterPosition(rowIndex)
        if (holder != null) {
            pendingFocusRowIndex = RecyclerView.NO_POSITION
            pendingFocusCardIndex = -1
            focusViewHolderDirect(holder, cardIndex)
        } else if (retryCount < 6) {
            postOnAnimation {
                focusRowHolder(rowIndex, cardIndex, retryCount + 1)
            }
        }
    }

    private fun focusViewHolderDirect(holder: RecyclerView.ViewHolder, cardIndex: Int) {
        if (isSidebarExpandedProvider() || isHoldingVerticalKey) return
        when (holder) {
            is ClassicHeroViewHolder -> {
                if (onRequestHeroFocus?.invoke() != true) {
                    holder.composeView.requestFocus()
                }
            }
            is ClassicRowViewHolder -> {
                val grid = holder.gridView
                val total = holder.rowAdapter.itemCount
                if (total <= 0) return
                val safeIdx = (if (cardIndex >= 0) cardIndex else grid.selectedPosition.coerceAtLeast(0))
                    .coerceIn(0, total - 1)
                if (grid.selectedPosition != safeIdx) {
                    grid.setSelectedPosition(safeIdx)
                }
                if (!grid.hasFocus()) {
                    grid.requestFocus()
                }
                val vh = grid.findViewHolderForAdapterPosition(safeIdx)
                if (vh != null && !vh.itemView.hasFocus()) {
                    vh.itemView.requestFocus()
                }
            }
        }
    }

    override fun dispatchKeyEvent(event: KeyEvent?): Boolean {
        if (event == null) return false
        if (event.action == KeyEvent.ACTION_UP) {
            when (event.keyCode) {
                KeyEvent.KEYCODE_DPAD_UP, KeyEvent.KEYCODE_DPAD_DOWN -> {
                    if (isHoldingVerticalKey) {
                        endVerticalHoldScroll()
                        return true
                    }
                }
            }
        }
        if (isHoldingVerticalKey || findFocus() === this) {
            if (event.action == KeyEvent.ACTION_DOWN) {
                when (event.keyCode) {
                    KeyEvent.KEYCODE_DPAD_DOWN -> {
                        return if (event.repeatCount > 0) onVerticalHoldRepeat(1) else stepRow(1)
                    }
                    KeyEvent.KEYCODE_DPAD_UP -> {
                        return if (event.repeatCount > 0) onVerticalHoldRepeat(-1) else stepRow(-1)
                    }
                    KeyEvent.KEYCODE_DPAD_LEFT,
                    KeyEvent.KEYCODE_DPAD_RIGHT,
                    KeyEvent.KEYCODE_DPAD_CENTER,
                    KeyEvent.KEYCODE_ENTER,
                    KeyEvent.KEYCODE_BACK -> {
                        if (isHoldingVerticalKey) {
                            endVerticalHoldScroll()
                        } else {
                            restoreFocusToActiveRow()
                        }
                        return true
                    }
                }
            }
        }
        return super.dispatchKeyEvent(event)
    }
}
