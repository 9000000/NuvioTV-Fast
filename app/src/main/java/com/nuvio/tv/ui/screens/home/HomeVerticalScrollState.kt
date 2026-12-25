package com.nuvio.tv.ui.screens.home

import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue

/**
 * Lightweight Compose-observable vertical scroll state driven directly by native
 * [androidx.leanback.widget.VerticalGridView] hosts on Modern Home and Classic Home.
 *
 * Replaces `LazyListState` for Hero freeze, trailer gating, warmup/prefetch triggers,
 * immersive backdrop fade, and focus save/restore without wrapping rows in a Compose `LazyColumn`.
 */
@Stable
internal class HomeVerticalScrollState(
    initialFirstVisibleRowIndex: Int = 0,
    initialFirstVisibleRowOffsetPx: Int = 0
) {
    var firstVisibleRowIndex by mutableIntStateOf(initialFirstVisibleRowIndex.coerceAtLeast(0))
        internal set

    var lastVisibleRowIndex by mutableIntStateOf(initialFirstVisibleRowIndex.coerceAtLeast(0))
        internal set

    var firstVisibleRowOffsetPx by mutableIntStateOf(initialFirstVisibleRowOffsetPx.coerceAtLeast(0))
        internal set

    var visibleRowIndices by mutableStateOf<List<Int>>(emptyList())
        internal set

    var isScrollInProgress by mutableStateOf(false)
        internal set

    var isHoldScrolling by mutableStateOf(false)
        internal set

    @Volatile
    private var scrollCommandHandler: ((index: Int, offsetPx: Int, smooth: Boolean) -> Unit)? = null

    @Volatile
    private var restoreFocusHandler: (() -> Boolean)? = null

    fun attachHandlers(
        onScrollToRow: (index: Int, offsetPx: Int, smooth: Boolean) -> Unit,
        onRestoreFocus: () -> Boolean
    ) {
        scrollCommandHandler = onScrollToRow
        restoreFocusHandler = onRestoreFocus
    }

    fun detachHandlers() {
        scrollCommandHandler = null
        restoreFocusHandler = null
    }

    fun updateVisibleRange(
        firstIndex: Int,
        lastIndex: Int,
        firstOffsetPx: Int,
        indices: List<Int>
    ) {
        val safeFirst = firstIndex.coerceAtLeast(0)
        val safeLast = lastIndex.coerceAtLeast(safeFirst)
        val safeOffset = firstOffsetPx.coerceAtLeast(0)
        if (firstVisibleRowIndex != safeFirst) firstVisibleRowIndex = safeFirst
        if (lastVisibleRowIndex != safeLast) lastVisibleRowIndex = safeLast
        if (firstVisibleRowOffsetPx != safeOffset) firstVisibleRowOffsetPx = safeOffset
        if (visibleRowIndices != indices) visibleRowIndices = indices
    }

    fun updateScrolling(scrolling: Boolean, holding: Boolean = isHoldScrolling) {
        if (isScrollInProgress != scrolling) isScrollInProgress = scrolling
        if (isHoldScrolling != holding) isHoldScrolling = holding
    }

    fun scrollToRow(index: Int, offsetPx: Int = 0, smooth: Boolean = false) {
        val safeIdx = index.coerceAtLeast(0)
        val safeOffset = offsetPx.coerceAtLeast(0)
        val handler = scrollCommandHandler
        if (handler != null) {
            handler(safeIdx, safeOffset, smooth)
        } else {
            firstVisibleRowIndex = safeIdx
            firstVisibleRowOffsetPx = safeOffset
        }
    }

    fun restoreFocusToActiveRow(): Boolean = restoreFocusHandler?.invoke() == true
}

@Composable
internal fun rememberHomeVerticalScrollState(
    initialFirstVisibleRowIndex: Int = 0,
    initialFirstVisibleRowOffsetPx: Int = 0
): HomeVerticalScrollState = remember {
    HomeVerticalScrollState(
        initialFirstVisibleRowIndex = initialFirstVisibleRowIndex,
        initialFirstVisibleRowOffsetPx = initialFirstVisibleRowOffsetPx
    )
}
