package com.nuvio.tv.ui.screens.home

import androidx.compose.foundation.lazy.LazyListItemInfo
import com.nuvio.tv.domain.model.isPlaceholder
import kotlinx.coroutines.Job
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.launch

internal const val PREFETCH_DEDUP_MAX_SIZE = 768
internal const val PREFETCH_DEDUP_TRIM_BATCH = 192

internal fun findNearestNonEmptyRowIndex(
    rows: List<HeroCarouselRow>,
    preferredIdx: Int,
    visibleItems: List<LazyListItemInfo> = emptyList()
): Int = findNearestNonEmptyRowIndexByVisibleIndices(
    rows = rows,
    preferredIdx = preferredIdx,
    visibleIndices = if (visibleItems.isEmpty()) emptyList() else visibleItems.map { it.index }
)

internal fun findNearestNonEmptyRowIndexByVisibleIndices(
    rows: List<HeroCarouselRow>,
    preferredIdx: Int,
    visibleIndices: List<Int> = emptyList()
): Int {
    if (rows.isEmpty()) return -1
    val clamped = preferredIdx.coerceIn(0, rows.lastIndex)
    var bestVisibleIdx = -1
    var bestVisibleDist = Int.MAX_VALUE
    for (i in visibleIndices.indices) {
        val idx = visibleIndices[i]
        if (idx in rows.indices && rows[idx].items.list.isNotEmpty()) {
            val dist = kotlin.math.abs(idx - clamped)
            if (dist < bestVisibleDist || (dist == bestVisibleDist && idx >= clamped)) {
                bestVisibleDist = dist
                bestVisibleIdx = idx
            }
        }
    }
    if (bestVisibleIdx >= 0) return bestVisibleIdx
    for (offset in 0..rows.size) {
        val fwd = clamped + offset
        if (fwd in rows.indices && rows[fwd].items.list.isNotEmpty()) return fwd
        if (offset > 0) {
            val bwd = clamped - offset
            if (bwd in rows.indices && rows[bwd].items.list.isNotEmpty()) return bwd
        }
    }
    return -1
}

internal fun computeLazyCatalogPrefetchWindow(
    firstVisible: Int,
    lastVisible: Int,
    aheadCount: Int,
    totalCount: Int
): IntRange {
    if (lastVisible < 0 || totalCount <= 0) return IntRange.EMPTY
    val start = firstVisible.coerceAtLeast(0)
    val end = (lastVisible + aheadCount.coerceAtLeast(0)).coerceAtMost(totalCount - 1)
    return if (start <= end) start..end else IntRange.EMPTY
}

internal fun computeVerticalImagePrefetchWindow(
    lastVisibleRowIndex: Int,
    aheadRows: Int,
    totalRows: Int
): IntRange {
    if (lastVisibleRowIndex < 0 || aheadRows <= 0 || totalRows <= 0) return IntRange.EMPTY
    val start = (lastVisibleRowIndex + 1).coerceAtLeast(0)
    val end = (lastVisibleRowIndex + aheadRows).coerceAtMost(totalRows - 1)
    return if (start <= end) start..end else IntRange.EMPTY
}

internal fun computeRowCardPrefetchIndices(
    focusedIndex: Int,
    itemCount: Int,
    prefetchCount: Int
): IntRange {
    if (itemCount <= 0 || prefetchCount <= 0) return IntRange.EMPTY
    val count = prefetchCount.coerceAtMost(itemCount)
    val clampedFocused = focusedIndex.coerceIn(0, itemCount - 1)
    val maxStart = (itemCount - count).coerceAtLeast(0)
    val start = clampedFocused.coerceAtMost(maxStart)
    val end = (start + count - 1).coerceAtMost(itemCount - 1)
    return start..end
}

internal inline fun encodeVerticalPrefetchWindowSignature(
    anchorRowIndex: Int,
    window: IntRange,
    crossinline rowKey: (Int) -> String,
    crossinline isLoading: (Int) -> Boolean,
    crossinline firstRealUrl: (Int) -> String?,
    crossinline itemCount: (Int) -> Int,
    crossinline focusedIndex: (String) -> Int
): String {
    if (window.isEmpty()) return "last=$anchorRowIndex|empty"
    return buildString {
        append("last=").append(anchorRowIndex)
        for (idx in window) {
            val key = rowKey(idx)
            val realUrl = firstRealUrl(idx)?.takeIf { it.isNotBlank() && !it.isPlaceholder() } ?: "placeholder"
            append('|')
            append(key).append(':')
            append(isLoading(idx)).append(':')
            append(realUrl).append(':')
            append(itemCount(idx)).append(':')
            append(focusedIndex(key))
        }
    }
}

internal fun buildVerticalImagePrefetchSignature(
    lastVisibleRowIndex: Int,
    rows: List<HeroCarouselRow>,
    aheadRows: Int,
    focusedIndexProvider: (String) -> Int
): String {
    val window = computeVerticalImagePrefetchWindow(
        lastVisibleRowIndex = lastVisibleRowIndex,
        aheadRows = aheadRows,
        totalRows = rows.size
    )
    return encodeVerticalPrefetchWindowSignature(
        anchorRowIndex = lastVisibleRowIndex,
        window = window,
        rowKey = { rows[it].key },
        isLoading = { rows[it].isLoading },
        firstRealUrl = { idx ->
            rows[idx].items.list.firstNotNullOfOrNull { item ->
                (item.imageUrl ?: item.heroPreview.poster ?: item.heroPreview.backdrop)
                    ?.takeIf { !it.isBlank() && !it.isPlaceholder() }
            }
        },
        itemCount = { rows[it].items.list.size },
        focusedIndex = focusedIndexProvider
    )
}

internal fun MutableSet<String>.tryMarkPrefetchedBounded(
    key: String,
    maxSize: Int = PREFETCH_DEDUP_MAX_SIZE,
    trimBatch: Int = PREFETCH_DEDUP_TRIM_BATCH
): Boolean {
    if (contains(key)) return false
    if (size >= maxSize) {
        val iter = iterator()
        repeat(trimBatch) {
            if (iter.hasNext()) {
                iter.next()
                iter.remove()
            }
        }
    }
    add(key)
    return true
}

/**
 * Leading+trailing throttle that never starves during continuous D-pad scrolling and
 * always flushes the latest value once emissions settle.
 */
internal suspend fun <T> Flow<T>.collectThrottledLeadingTrailing(
    leadingIntervalMs: Long,
    trailingDelayMs: Long,
    nowMs: () -> Long = { android.os.SystemClock.uptimeMillis() },
    shouldBypassThrottle: (T) -> Boolean = { false },
    action: suspend (T) -> Unit
) {
    coroutineScope {
        var lastTriggerMs = Long.MIN_VALUE
        var trailingJob: Job? = null
        var pendingValue: T? = null
        var hasPending = false

        try {
            collect { value ->
                val currentMs = nowMs()
                val elapsed = if (lastTriggerMs == Long.MIN_VALUE) leadingIntervalMs else currentMs - lastTriggerMs
                if (shouldBypassThrottle(value) || elapsed >= leadingIntervalMs) {
                    trailingJob?.cancel()
                    trailingJob = null
                    pendingValue = null
                    hasPending = false
                    lastTriggerMs = currentMs
                    action(value)
                } else {
                    pendingValue = value
                    hasPending = true
                    if (trailingJob?.isActive != true) {
                        trailingJob = launch {
                            delay(trailingDelayMs)
                            if (hasPending) {
                                val latest = pendingValue
                                pendingValue = null
                                hasPending = false
                                lastTriggerMs = nowMs()
                                @Suppress("UNCHECKED_CAST")
                                action(latest as T)
                            }
                        }
                    }
                }
            }
        } finally {
            trailingJob?.cancel()
        }
    }
}
