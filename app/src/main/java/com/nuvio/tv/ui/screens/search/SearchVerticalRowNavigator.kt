package com.nuvio.tv.ui.screens.search

import android.os.SystemClock
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.platform.SoftwareKeyboardController
import com.nuvio.tv.domain.model.CatalogRow
import com.nuvio.tv.domain.model.stableKey
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

/**
 * Isolated vertical row navigation state machine for [SearchScreen].
 * Handles smooth & rapid-repeat D-pad Up/Down across search catalog rows without bloating SearchScreen.kt.
 */
internal class SearchVerticalRowNavigator(
    private val listState: LazyListState,
    private val coroutineScope: CoroutineScope,
    private val rowEntryFocusRequesters: Map<String, FocusRequester>,
    private val rowFocusRequesters: Map<String, FocusRequester>,
    private val visibleCatalogRowsProvider: () -> List<CatalogRow>,
    private val lastInputFocusRequesterProvider: () -> FocusRequester
) {
    var currentActiveRowIndex: Int = -1
    private var verticalNavJob: Job? = null
    private var lastVerticalStepTimeMs: Long = 0L

    fun navigateToFirstResult(keyboardController: SoftwareKeyboardController?) {
        keyboardController?.hide()
        verticalNavJob?.cancel()
        verticalNavJob = coroutineScope.launch {
            currentActiveRowIndex = 0
            val isFirstRowVisible = listState.layoutInfo.visibleItemsInfo.any {
                it.index == 1 && it.offset >= 0
            }
            if (!isFirstRowVisible) {
                runCatching { listState.animateScrollToItem(1) }
            }
            val firstKey = visibleCatalogRowsProvider().firstOrNull()?.stableKey()
            if (firstKey != null) {
                focusRowWithRetries(firstKey)
            }
        }
    }

    fun stepDown(fromIndex: Int): Boolean {
        val visibleCatalogRows = visibleCatalogRowsProvider()
        val now = SystemClock.uptimeMillis()
        val isRapidRepeat = (now - lastVerticalStepTimeMs) < 220L
        lastVerticalStepTimeMs = now
        val baseIndex = if (verticalNavJob?.isActive == true && currentActiveRowIndex >= fromIndex) {
            currentActiveRowIndex
        } else {
            fromIndex
        }
        val nextIndex = baseIndex + 1
        if (nextIndex in visibleCatalogRows.indices) {
            currentActiveRowIndex = nextIndex
            val nextKey = visibleCatalogRows[nextIndex].stableKey()
            val isNextVisible = listState.layoutInfo.visibleItemsInfo.any {
                it.index == nextIndex + 1 &&
                    (it.offset + it.size) <= listState.layoutInfo.viewportEndOffset &&
                    it.offset >= 0
            }
            verticalNavJob?.cancel()
            verticalNavJob = coroutineScope.launch {
                if (!isNextVisible) {
                    runCatching {
                        if (isRapidRepeat) {
                            listState.scrollToItem(nextIndex + 1)
                        } else {
                            listState.animateScrollToItem(nextIndex + 1)
                        }
                    }
                }
                focusRowWithRetries(nextKey)
            }
        }
        return true
    }

    fun stepUp(fromIndex: Int): Boolean {
        val visibleCatalogRows = visibleCatalogRowsProvider()
        val now = SystemClock.uptimeMillis()
        val isRapidRepeat = (now - lastVerticalStepTimeMs) < 220L
        lastVerticalStepTimeMs = now
        val baseIndex = if (verticalNavJob?.isActive == true && currentActiveRowIndex in 0..fromIndex) {
            currentActiveRowIndex
        } else {
            fromIndex
        }
        if (baseIndex <= 0) {
            currentActiveRowIndex = -1
            val isInputVisible = listState.layoutInfo.visibleItemsInfo.any { it.index == 0 && it.offset >= 0 }
            val inputReq = lastInputFocusRequesterProvider()
            verticalNavJob?.cancel()
            verticalNavJob = coroutineScope.launch {
                if (!isInputVisible) {
                    runCatching {
                        if (isRapidRepeat) {
                            listState.scrollToItem(0)
                        } else {
                            listState.animateScrollToItem(0)
                        }
                    }
                }
                for (attempt in 0..10) {
                    withFrameNanos { }
                    val ok = runCatching { inputReq.requestFocus(); true }.getOrDefault(false)
                    if (ok) break
                }
            }
            return true
        } else {
            val prevIndex = baseIndex - 1
            currentActiveRowIndex = prevIndex
            val prevKey = visibleCatalogRows[prevIndex].stableKey()
            val isPrevVisible = listState.layoutInfo.visibleItemsInfo.any {
                it.index == prevIndex + 1 && it.offset >= 0
            }
            verticalNavJob?.cancel()
            verticalNavJob = coroutineScope.launch {
                if (!isPrevVisible) {
                    runCatching {
                        if (isRapidRepeat) {
                            listState.scrollToItem(prevIndex + 1)
                        } else {
                            listState.animateScrollToItem(prevIndex + 1)
                        }
                    }
                }
                focusRowWithRetries(prevKey)
            }
            return true
        }
    }

    private suspend fun focusRowWithRetries(rowKey: String) {
        for (attempt in 0..10) {
            withFrameNanos { }
            val req = rowEntryFocusRequesters[rowKey] ?: rowFocusRequesters[rowKey]
            if (req != null) {
                val ok = runCatching { req.requestFocus(); true }.getOrDefault(false)
                if (ok) break
            }
        }
    }
}
