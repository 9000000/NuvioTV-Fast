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

internal const val VERTICAL_REPEAT_INTERVAL_MS = 115L
internal const val VERTICAL_STEP_SCROLL_DURATION_MS = 165
internal const val VERTICAL_HOLD_SCROLL_DURATION_MS = 140
internal const val VERTICAL_SMOOTH_SCROLL_SPEED_FACTOR = 2.0f
private const val MODERN_VERTICAL_EXTRA_LAYOUT_SPACE_DP = 360f
private const val MODERN_VERTICAL_HOLD_IDLE_TIMEOUT_MS = 380L
private val MODERN_VERTICAL_STEP_INTERPOLATOR = DecelerateInterpolator(1.35f)
private val MODERN_VERTICAL_HOLD_INTERPOLATOR = LinearInterpolator()

internal fun resolveVerticalSmoothScrollDurationMs(
    isHolding: Boolean,
    dy: Int
): Int {
    if (dy == 0) return 0
    // Strictly direction-invariant: UP (dy < 0) and DOWN (dy > 0) always share identical duration.
    return if (isHolding) VERTICAL_HOLD_SCROLL_DURATION_MS else VERTICAL_STEP_SCROLL_DURATION_MS
}

internal data class VerticalRowStepResult(
    val targetIndex: Int,
    val skippedEmptyIndices: List<Int>
)

internal fun findNextNonEmptyModernRowStep(
    rows: List<HeroCarouselRow>,
    currentIndex: Int,
    direction: Int
): VerticalRowStepResult {
    if (rows.isEmpty() || direction == 0) {
        return VerticalRowStepResult(targetIndex = -1, skippedEmptyIndices = emptyList())
    }
    val step = if (direction > 0) 1 else -1
    var candidate = currentIndex + step
    var skipped: MutableList<Int>? = null
    while (candidate in rows.indices && rows[candidate].items.list.isEmpty()) {
        if (skipped == null) skipped = ArrayList(2)
        skipped.add(candidate)
        candidate += step
    }
    val resolvedTarget = if (candidate in rows.indices) candidate else -1
    return VerticalRowStepResult(
        targetIndex = resolvedTarget,
        skippedEmptyIndices = skipped ?: emptyList()
    )
}

internal fun shouldExitVerticalGridUpToBanner(
    direction: Int,
    targetIndex: Int
): Boolean = direction < 0 && targetIndex < 0

/**
 * Single native [VerticalGridView] hosting all Modern Home rows inside one `AndroidView`.
 *
 * Eliminates Compose `LazyColumn` + per-row `AndroidView` composition churn by recycling both
 * row shells (`rowPool`) and poster cards (`sharedCardPool`), while keeping all vertical and
 * horizontal D-pad focus transitions strictly inside the Android View hierarchy.
 */
class ModernHomeVerticalGridView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
    defStyleAttr: Int = 0
) : VerticalGridView(context, attrs, defStyleAttr) {

    var animationsEnabled: Boolean = true
    var isSidebarExpandedProvider: () -> Boolean = { false }
    var activeRowKeyProvider: () -> String? = { null }
    var onUserNavigated: (() -> Unit)? = null
    var onNavigateUpOnFirstRow: (() -> Boolean)? = null
    var onFastScrollingChanged: ((Boolean) -> Unit)? = null
    var onActiveRowTargetChanged: ((rowKey: String, rowIndex: Int, cardIndex: Int) -> Unit)? = null
    var onRequestLazyForRowIndex: ((Int) -> Unit)? = null
    var onVisibleRangeChanged: ((firstIdx: Int, lastIdx: Int, firstOffsetPx: Int, visibleIndices: List<Int>) -> Unit)? = null
    var onScrollStateChangedCallback: ((scrolling: Boolean, holding: Boolean) -> Unit)? = null

    internal var configuredRowSpacingPx: Int = Int.MIN_VALUE
    internal var configuredBottomPaddingPx: Int = Int.MIN_VALUE

    var isHoldingVerticalKey: Boolean = false
        private set

    private var lastVerticalRepeatAtMs: Long = 0L
    private var holdCurrentRowIndex: Int = RecyclerView.NO_POSITION
    private var pendingFocusRowIndex: Int = RecyclerView.NO_POSITION
    private var pendingFocusCardIndex: Int = 0
    private var lastPublishedFirstIdx: Int = Int.MIN_VALUE
    private var lastPublishedLastIdx: Int = Int.MIN_VALUE
    private var lastPublishedFirstOffsetPx: Int = Int.MIN_VALUE
    private var isNavigatingOutOfGrid: Boolean = false
    private var clearFocusDepth: Int = 0

    private val holdIdleTimeoutRunnable = Runnable {
        if (isHoldingVerticalKey) {
            endVerticalHoldScroll()
        }
    }

    private val rowsAdapter: ModernHomeRowsAdapter?
        get() = adapter as? ModernHomeRowsAdapter

    init {
        setNumColumns(1)
        focusScrollStrategy = BaseGridView.FOCUS_SCROLL_ALIGNED
        windowAlignment = BaseGridView.WINDOW_ALIGN_NO_EDGE
        windowAlignmentOffset = 0
        windowAlignmentOffsetPercent = BaseGridView.WINDOW_ALIGN_OFFSET_PERCENT_DISABLED
        itemAlignmentOffset = 0
        itemAlignmentOffsetPercent = 0f
        clipToPadding = false
        clipChildren = false
        descendantFocusability = ViewGroup.FOCUS_AFTER_DESCENDANTS
        itemAnimator = null
        layoutManager?.isItemPrefetchEnabled = true
        setItemViewCacheSize(4)
        // Keep ~1 extra row laid out above top and below bottom so UP (idx - 1) and DOWN (idx + 1)
        // both hit smoothScrollBy with identical timing instead of UP falling back to offscreen scroller.
        setExtraLayoutSpace(
            (MODERN_VERTICAL_EXTRA_LAYOUT_SPACE_DP * resources.displayMetrics.density)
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
                    if (isHoldingVerticalKey) MODERN_VERTICAL_HOLD_INTERPOLATOR else MODERN_VERTICAL_STEP_INTERPOLATOR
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
                    val targetRowIdx = pendingFocusRowIndex
                    if (targetRowIdx != RecyclerView.NO_POSITION) {
                        val cardIdx = pendingFocusCardIndex
                        pendingFocusRowIndex = RecyclerView.NO_POSITION
                        focusRowHolder(targetRowIdx, cardIdx)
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
                val holder = child as? ModernHomeRowViewHolder ?: return
                val row = rowsAdapter?.getRow(position) ?: return
                val expectedKey = activeRowKeyProvider()
                val shouldClaimFocus = pendingFocusRowIndex == position ||
                    (expectedKey != null && expectedKey == row.key && hasFocus())
                if (shouldClaimFocus) {
                    val cardIdx = if (pendingFocusRowIndex == position) {
                        pendingFocusCardIndex
                    } else {
                        rowsAdapter?.savedCardIndexFor(row.key, row.items.list.size) ?: 0
                    }
                    if (pendingFocusRowIndex == position) {
                        pendingFocusRowIndex = RecyclerView.NO_POSITION
                    }
                    focusRowViewHolderDirect(holder, cardIdx)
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
            // Exclude rows kept attached solely inside extraLayoutSpace above/below the viewport.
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
        if (!force) {
            if (isHoldingVerticalKey && firstIdx == lastPublishedFirstIdx && lastIdx == lastPublishedLastIdx) {
                return
            }
            if (firstIdx == lastPublishedFirstIdx &&
                lastIdx == lastPublishedLastIdx &&
                firstOffsetPx == lastPublishedFirstOffsetPx
            ) {
                return
            }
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
                MODERN_VERTICAL_HOLD_INTERPOLATOR
            } else {
                MODERN_VERTICAL_STEP_INTERPOLATOR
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
            android.util.Log.e("ModernHomeVerticalGrid", "Layout error in vertical home grid", e)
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
        isNavigatingOutOfGrid = false
        if (isHoldingVerticalKey) {
            return super.requestFocus(direction, previouslyFocusedRect)
        }
        descendantFocusability = ViewGroup.FOCUS_AFTER_DESCENDANTS
        if (restoreFocusToActiveRow()) {
            return true
        }
        return super.requestFocus(direction, previouslyFocusedRect)
    }

    override fun focusSearch(focused: View?, direction: Int): View? {
        if (isComputingLayout || isInLayout || !isAttachedToWindow) {
            return focused ?: findFocus() ?: this
        }
        if (direction == View.FOCUS_LEFT || direction == View.FOCUS_RIGHT) {
            return focused ?: findFocus()
        }
        val result = super.focusSearch(focused, direction)
        if (result == null || !isDescendantView(result)) {
            return focused ?: findFocus()
        }
        return result
    }

    private fun isDescendantView(view: View): Boolean {
        var current: View? = view
        while (current != null) {
            if (current === this) return true
            current = current.parent as? View
        }
        return false
    }

    fun scrollToRowIndex(index: Int, offsetPx: Int = 0, smooth: Boolean = false) {
        val adapterRef = rowsAdapter ?: return
        val count = adapterRef.itemCount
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

    fun focusRowByKey(rowKey: String, cardIndex: Int, smoothScroll: Boolean = false): Boolean {
        val adapterRef = rowsAdapter ?: return false
        val rowIdx = adapterRef.indexOfRowKey(rowKey)
        if (rowIdx < 0) return false
        val row = adapterRef.getRow(rowIdx) ?: return false
        if (row.items.list.isEmpty()) return false
        val safeCardIdx = cardIndex.coerceIn(0, row.items.list.lastIndex)

        isNavigatingOutOfGrid = false
        descendantFocusability = ViewGroup.FOCUS_AFTER_DESCENDANTS
        adapterRef.hideNonActiveRings(rowKey)
        pendingFocusRowIndex = rowIdx
        pendingFocusCardIndex = safeCardIdx

        val currentHolder = findViewHolderForAdapterPosition(rowIdx) as? ModernHomeRowViewHolder
        if (selectedPosition != rowIdx) {
            if (smoothScroll && animationsEnabled) {
                setSelectedPositionSmooth(rowIdx)
            } else {
                setSelectedPosition(rowIdx)
            }
        }
        if (currentHolder != null) {
            pendingFocusRowIndex = RecyclerView.NO_POSITION
            focusRowViewHolderDirect(currentHolder, safeCardIdx)
            return true
        }
        post {
            if (isAttachedToWindow && !isSidebarExpandedProvider() && !isHoldingVerticalKey) {
                focusRowHolder(rowIdx, safeCardIdx)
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
        val rowIdx = activeKey?.let { adapterRef.indexOfRowKey(it) }
            ?.takeIf { it in rows.indices && rows[it].items.list.isNotEmpty() }
            ?: rows.indexOfFirst { it.items.list.isNotEmpty() }
        if (rowIdx < 0) return false
        val row = rows[rowIdx]
        val cardIdx = adapterRef.savedCardIndexFor(row.key, row.items.list.size)
        return focusRowByKey(row.key, cardIdx, smoothScroll = false)
    }

    fun stepRow(direction: Int): Boolean {
        onUserNavigated?.invoke()
        if (isHoldingVerticalKey) {
            endVerticalHoldScroll()
        }
        holdCurrentRowIndex = RecyclerView.NO_POSITION
        val adapterRef = rowsAdapter ?: return false
        val rows = adapterRef.currentRows()
        if (rows.isEmpty()) return false

        val currentKey = activeRowKeyProvider()
        val currentIdx = currentKey?.let { adapterRef.indexOfRowKey(it) }
            ?.takeIf { it in rows.indices }
            ?: selectedPosition.coerceIn(0, rows.lastIndex)

        val stepResult = findNextNonEmptyModernRowStep(rows, currentIdx, direction)
        for (i in stepResult.skippedEmptyIndices.indices) {
            onRequestLazyForRowIndex?.invoke(stepResult.skippedEmptyIndices[i])
        }

        if (shouldExitVerticalGridUpToBanner(direction, stepResult.targetIndex)) {
            if (onNavigateUpOnFirstRow?.invoke() == true) {
                isNavigatingOutOfGrid = true
                adapterRef.hideNonActiveRings(null)
                return true
            }
            return false
        }

        val targetIdx = stepResult.targetIndex
        if (targetIdx !in rows.indices) return false
        val targetRow = rows[targetIdx]
        val targetCardIdx = adapterRef.savedCardIndexFor(targetRow.key, targetRow.items.list.size)

        onRequestLazyForRowIndex?.invoke(targetIdx)

        // Prepare outgoing row before changing active row so its ring and expanded card collapse cleanly.
        if (currentIdx != targetIdx) {
            val prevHolder = findViewHolderForAdapterPosition(currentIdx) as? ModernHomeRowViewHolder
            prevHolder?.prepareForRowLeave()
        }

        onActiveRowTargetChanged?.invoke(targetRow.key, targetIdx, targetCardIdx)
        adapterRef.hideNonActiveRings(targetRow.key)
        pendingFocusRowIndex = targetIdx
        pendingFocusCardIndex = targetCardIdx

        if (animationsEnabled) {
            setSelectedPositionSmooth(targetIdx)
        } else {
            setSelectedPosition(targetIdx)
        }

        val targetHolder = findViewHolderForAdapterPosition(targetIdx) as? ModernHomeRowViewHolder
        if (targetHolder != null) {
            pendingFocusRowIndex = RecyclerView.NO_POSITION
            focusRowViewHolderDirect(targetHolder, targetCardIdx)
        } else {
            // Park focus on this native VerticalGridView while scrolling to an offscreen row so
            // recycling the outgoing row never drops focus to Compose/Sidebar.
            isFocusable = true
            isFocusableInTouchMode = true
            if (!hasFocus()) {
                super.requestFocus()
            }
            post {
                if (isAttachedToWindow && !isSidebarExpandedProvider() && !isHoldingVerticalKey &&
                    activeRowKeyProvider() == targetRow.key
                ) {
                    focusRowHolder(targetIdx, targetCardIdx)
                }
            }
        }
        return true
    }

    fun onVerticalHoldRepeat(direction: Int): Boolean {
        onUserNavigated?.invoke()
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

        val stepResult = findNextNonEmptyModernRowStep(rows, currentIdx, direction)
        val targetIdx = stepResult.targetIndex
        if (targetIdx !in rows.indices) {
            if (isHoldingVerticalKey) {
                endVerticalHoldScroll()
            }
            return true
        }

        if (!isHoldingVerticalKey) {
            isHoldingVerticalKey = true
            LeanbackArtworkLoader.isHoldScrolling = true
            HomePosterScroll.reportScrolling()
            onFastScrollingChanged?.invoke(true)
            onScrollStateChangedCallback?.invoke(true, true)
            (findViewHolderForAdapterPosition(currentIdx) as? ModernHomeRowViewHolder)?.prepareForRowLeave()
            adapterRef.hideNonActiveRings(null)
            // Keep focus safely anchored on VerticalGridView itself during rapid vertical glide
            // so recycling rows passing underneath cannot drop focus or trigger per-row ring churn.
            descendantFocusability = ViewGroup.FOCUS_BLOCK_DESCENDANTS
            isFocusable = true
            isFocusableInTouchMode = true
            if (!hasFocus()) {
                super.requestFocus()
            }
        }

        val targetRow = rows[targetIdx]
        val targetCardIdx = adapterRef.savedCardIndexFor(targetRow.key, targetRow.items.list.size)
        // Defer Compose state updates and lazy JSON catalog loads until hold release to eliminate
        // 12 MB mid-hold GC storms and Compose recomposition stutter during the first second.
        holdCurrentRowIndex = targetIdx
        pendingFocusRowIndex = targetIdx
        pendingFocusCardIndex = targetCardIdx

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
            else -> activeRowKeyProvider()?.let { adapterRef.indexOfRowKey(it) }?.takeIf { it in rows.indices } ?: 0
        }
        val landedRow = rows[landedIdx]
        val cardIdx = adapterRef.savedCardIndexFor(landedRow.key, landedRow.items.list.size)
        pendingFocusRowIndex = landedIdx
        pendingFocusCardIndex = cardIdx
        onActiveRowTargetChanged?.invoke(landedRow.key, landedIdx, cardIdx)
        onRequestLazyForRowIndex?.invoke(landedIdx)
        publishVisibleRange(force = true)
        adapterRef.refreshAllVisibleRowImages()
        focusRowHolder(landedIdx, cardIdx)
    }

    private fun armHoldIdleTimeout() {
        removeCallbacks(holdIdleTimeoutRunnable)
        postDelayed(holdIdleTimeoutRunnable, MODERN_VERTICAL_HOLD_IDLE_TIMEOUT_MS)
    }

    private fun focusRowHolder(rowIndex: Int, cardIndex: Int, retryCount: Int = 0) {
        if (!isAttachedToWindow || isSidebarExpandedProvider() || isHoldingVerticalKey) return
        val holder = findViewHolderForAdapterPosition(rowIndex) as? ModernHomeRowViewHolder
        if (holder != null) {
            pendingFocusRowIndex = RecyclerView.NO_POSITION
            focusRowViewHolderDirect(holder, cardIndex)
        } else if (retryCount < 6) {
            postOnAnimation {
                focusRowHolder(rowIndex, cardIndex, retryCount + 1)
            }
        }
    }

    private fun focusRowViewHolderDirect(holder: ModernHomeRowViewHolder, cardIndex: Int) {
        if (isSidebarExpandedProvider() || isHoldingVerticalKey) return
        val grid = holder.gridView
        val total = holder.rowAdapter.itemCount
        if (total <= 0) return
        val safeIdx = cardIndex.coerceIn(0, total - 1)
        grid.prepareForIncomingFocus()
        grid.restoredPosition = safeIdx
        if (grid.selectedPosition != safeIdx) {
            grid.setSelectedPosition(safeIdx)
        }
        if (!grid.hasFocus()) {
            grid.requestFocus()
        }
        grid.ensureChildFocusAndRing(targetPos = safeIdx, animated = false)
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
                        val activeKey = activeRowKeyProvider()
                        val grid = activeKey?.let { rowsAdapter?.activeGridFor(it) }
                        if (grid != null && grid.isAttachedToWindow) {
                            val clone = KeyEvent(event)
                            grid.post {
                                if (grid.isAttachedToWindow) {
                                    grid.dispatchKeyEvent(clone)
                                }
                            }
                            return true
                        }
                    }
                }
            }
        }
        return super.dispatchKeyEvent(event)
    }
}
