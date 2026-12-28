package com.nuvio.tv.ui.screens.home

import android.os.SystemClock
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.platform.LocalContext
import androidx.leanback.widget.HorizontalGridView
import coil3.decode.BlackholeDecoder
import coil3.imageLoader
import coil3.memory.MemoryCache
import coil3.request.CachePolicy
import coil3.request.ImageRequest
import coil3.request.SuccessResult
import coil3.request.crossfade
import com.nuvio.tv.core.image.ArtworkMemoryCache
import com.nuvio.tv.core.image.CustomPosterFallbackInterceptor
import com.nuvio.tv.core.image.HomePosterPriority
import com.nuvio.tv.core.image.HomePosterScroll
import com.nuvio.tv.core.image.HomePosterViewport
import com.nuvio.tv.core.image.HomePostersOnDisk
import com.nuvio.tv.core.image.HomeStartCalm
import com.nuvio.tv.core.image.collectionCover
import com.nuvio.tv.core.image.homePosterPriority
import com.nuvio.tv.core.image.sizedHomeArtworkUrl
import com.nuvio.tv.domain.model.isPlaceholder
import com.nuvio.tv.ui.leanback.core.LeanbackArtworkLoader
import com.nuvio.tv.ui.util.StableList
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.yield
import java.util.concurrent.atomic.AtomicBoolean

private const val HOME_WARMUP_IDLE_MS = 1_200L
private const val HOME_WARMUP_FOCUS_QUIET_MS = 800L
private const val HOME_WARMUP_STEP_DELAY_MS = 35L
private const val HOME_WARMUP_MAX_ON_DISK_KEYS = 4_000

internal fun homeWarmupFocusWaitMs(sinceLastFocusMs: Long): Long =
    if (sinceLastFocusMs in 0 until HOME_WARMUP_FOCUS_QUIET_MS) {
        HOME_WARMUP_FOCUS_QUIET_MS - sinceLastFocusMs
    } else {
        0L
    }

internal fun computeProgressiveWarmupRows(totalRows: Int, firstVisible: Int, lastVisible: Int): List<Int> {
    if (totalRows <= 0) return emptyList()
    val start = firstVisible.coerceIn(0, totalRows - 1)
    val end = lastVisible.coerceIn(start, totalRows - 1)
    val result = ArrayList<Int>(totalRows)
    for (i in start..end) result.add(i)
    var distance = 1
    while (end + distance < totalRows || start - distance >= 0) {
        if (end + distance < totalRows) result.add(end + distance)
        if (start - distance >= 0) result.add(start - distance)
        distance++
    }
    return result
}

internal fun computeProgressiveWarmupMemoryRows(
    totalRows: Int,
    firstVisible: Int,
    lastVisible: Int,
    previousFirst: Int,
    aheadRows: Int
): Set<Int> {
    if (totalRows <= 0 || firstVisible < 0 || lastVisible < firstVisible) return emptySet()
    val movingUp = previousFirst >= 0 && firstVisible < previousFirst
    val result = LinkedHashSet<Int>()
    for (i in firstVisible..lastVisible) {
        if (i in 0 until totalRows) result.add(i)
    }
    for (step in 1..aheadRows.coerceAtLeast(0)) {
        val candidate = if (movingUp) firstVisible - step else lastVisible + step
        if (candidate in 0 until totalRows) result.add(candidate)
    }
    return result
}

internal fun computeWarmupItemIndices(
    itemCount: Int,
    onScreen: Boolean,
    firstVisible: Int,
    lastVisible: Int,
    focusedIndex: Int,
    screenColumns: Int,
    screensAhead: Int
): List<Int> {
    if (itemCount <= 0) return emptyList()
    val cols = screenColumns.coerceIn(4, 12)
    if (onScreen && firstVisible >= 0 && lastVisible >= firstVisible) {
        val reach = (lastVisible - firstVisible + 1).coerceIn(4, 12) * screensAhead / 2
        val minIdx = (firstVisible - reach).coerceAtLeast(0)
        val maxIdx = (lastVisible + reach).coerceAtMost(itemCount - 1)
        val indices = ArrayList<Int>((maxIdx - minIdx + 1).coerceAtLeast(0))
        var distance = 1
        while (lastVisible + distance <= maxIdx || firstVisible - distance >= minIdx) {
            if (lastVisible + distance <= maxIdx) indices.add(lastVisible + distance)
            if (firstVisible - distance >= minIdx) indices.add(firstVisible - distance)
            distance++
        }
        return indices
    }
    val start = (focusedIndex - cols / 2).coerceIn(0, itemCount - 1)
    val end = (focusedIndex.coerceAtLeast(0) + cols * screensAhead).coerceAtMost(itemCount)
    return (start until end).toList()
}

private class WarmupScan(
    val row: Int,
    val indices: List<Int>,
    val memoryColumns: IntRange
) {
    var cursor = 0
    fun hasNext(): Boolean = cursor < indices.size
    fun next(): Int = indices[cursor++]
}

internal fun isHomePosterWarmupIdle(
    verticalScrolling: Boolean,
    viewportScrolling: Boolean,
    verticalGlideActive: Boolean,
    holdScrolling: Boolean,
    horizontalHoldScrolling: Boolean,
    viewportHorizontalScrolling: Boolean,
    globalScrollSignal: Boolean
): Boolean = !verticalScrolling &&
    !viewportScrolling &&
    !verticalGlideActive &&
    !holdScrolling &&
    !horizontalHoldScrolling &&
    !viewportHorizontalScrolling &&
    !globalScrollSignal

/**
 * Background Home poster warm-up for [FastModernHomeRowsList] when idle:
 * 1. Offscreen cards of visible rows.
 * 2. Immediate next row(s) into memory cache within 1/3 of [ArtworkMemoryCache.posterMaxSize].
 * 3. Remaining loaded rows written to disk cache only via [BlackholeDecoder] (0 Bitmap RAM).
 */
@OptIn(coil3.annotation.ExperimentalCoilApi::class)
@Composable
internal fun FastHomePosterWarmup(
    rowsState: State<StableList<HeroCarouselRow>>,
    viewport: HomePosterViewport,
    rowGrids: Map<String, HorizontalGridView>,
    focusedItemByRow: Map<String, Int>,
    isVerticalScrolling: () -> Boolean,
    isVerticalGlideActive: () -> Boolean,
    isHorizontalHoldScrolling: () -> Boolean = { false },
    isConstrainedDevice: Boolean,
    rowCardDimensionsPx: (String) -> Triple<Int, Int, Float>
) {
    val context = LocalContext.current
    val loader = context.imageLoader
    val latestRowGrids = rememberUpdatedState(rowGrids)
    val latestFocused = rememberUpdatedState(focusedItemByRow)
    val latestIsVerticalScrolling = rememberUpdatedState(isVerticalScrolling)
    val latestIsVerticalGlide = rememberUpdatedState(isVerticalGlideActive)
    val latestIsHorizontalHold = rememberUpdatedState(isHorizontalHoldScrolling)
    val latestCardDims = rememberUpdatedState(rowCardDimensionsPx)

    LaunchedEffect(viewport, loader, isConstrainedDevice) {
        fun isIdle(): Boolean = isHomePosterWarmupIdle(
            verticalScrolling = latestIsVerticalScrolling.value(),
            viewportScrolling = viewport.scrolling,
            verticalGlideActive = latestIsVerticalGlide.value(),
            holdScrolling = LeanbackArtworkLoader.isHoldScrolling,
            horizontalHoldScrolling = latestIsHorizontalHold.value(),
            viewportHorizontalScrolling = viewport.horizontalScrolling,
            globalScrollSignal = HomePosterScroll.scrolling
        )

        val seenOnDisk = HashSet<String>()
        var previousFirstRow = -1

        while (isActive) {
            HomeStartCalm.awaitEnd { viewport.visibleRequests.get() > 0 }
            snapshotFlow { isIdle() }.first { it }
            delay(HOME_WARMUP_IDLE_MS)
            while (true) {
                val wait = homeWarmupFocusWaitMs(SystemClock.uptimeMillis() - viewport.lastFocusMoveAtMs)
                if (wait <= 0L) break
                delay(wait)
            }
            if (!isIdle()) continue

            val catalogue = rowsState.value.list
            if (catalogue.isEmpty()) {
                snapshotFlow { rowsState.value.list !== catalogue }.first { it }
                continue
            }

            val firstRow = viewport.firstRow.coerceIn(0, catalogue.lastIndex)
            val lastRow = viewport.lastRow.coerceIn(firstRow, catalogue.lastIndex)
            val boundsSnapshot = HashMap<String, Pair<Int, Int>>(lastRow - firstRow + 1)
            val focusSnapshot = HashMap<String, Int>(catalogue.size)
            for (rIdx in catalogue.indices) {
                val key = catalogue[rIdx].key
                focusSnapshot[key] = latestFocused.value[key] ?: 0
                if (rIdx in firstRow..lastRow) {
                    boundsSnapshot[key] = LeanbackArtworkLoader.resolveVisibleBounds(latestRowGrids.value[key])
                }
            }

            val changed = AtomicBoolean(false)
            val watcher = launch {
                snapshotFlow {
                    !isIdle() ||
                        rowsState.value.list !== catalogue ||
                        viewport.firstRow != firstRow ||
                        viewport.lastRow != lastRow
                }.first { it }
                changed.set(true)
            }
            fun stillCurrent(): Boolean = !changed.get() &&
                isIdle() &&
                homeWarmupFocusWaitMs(SystemClock.uptimeMillis() - viewport.lastFocusMoveAtMs) <= 0L

            val memoryAheadRows = if (isConstrainedDevice) 1 else 3
            val diskWarmScreens = if (isConstrainedDevice) 2 else 3
            val memoryScreens = if (isConstrainedDevice) 1 else 2
            val memoryRows = computeProgressiveWarmupMemoryRows(
                totalRows = catalogue.size,
                firstVisible = firstRow,
                lastVisible = lastRow,
                previousFirst = previousFirstRow,
                aheadRows = memoryAheadRows
            )
            previousFirstRow = firstRow

            val memoryCache = loader.memoryCache
            val posterBudgetBase = (memoryCache as? ArtworkMemoryCache)?.posterMaxSize
                ?: ((memoryCache?.maxSize ?: 0L) * 3 / 4)
            var memoryBudget = (posterBudgetBase / 3L).coerceAtLeast(0L)
            var skipped = 0

            val complete = withContext(Dispatchers.Default) {
                val visibleRowSet = firstRow..lastRow
                val estimatedScreenCols = visibleRowSet.maxOfOrNull { rIdx ->
                    val b = boundsSnapshot[catalogue[rIdx].key]
                    if (b != null && b.second >= b.first && b.first >= 0) b.second - b.first + 1 else 0
                }?.takeIf { it > 0 } ?: 6

                val orderedRows = computeProgressiveWarmupRows(catalogue.size, firstRow, lastRow)
                val scans = ArrayList<WarmupScan>(orderedRows.size)
                for (rIdx in orderedRows) {
                    val row = catalogue[rIdx]
                    val items = row.items.list
                    if (items.isEmpty()) continue
                    val onScreen = rIdx in visibleRowSet
                    val (bFirst, bLast) = boundsSnapshot[row.key] ?: (-1 to -1)
                    val focusedIdx = focusSnapshot[row.key] ?: 0
                    val indices = computeWarmupItemIndices(
                        itemCount = items.size,
                        onScreen = onScreen && bLast >= bFirst,
                        firstVisible = bFirst,
                        lastVisible = bLast,
                        focusedIndex = focusedIdx,
                        screenColumns = estimatedScreenCols,
                        screensAhead = diskWarmScreens
                    )
                    if (indices.isEmpty()) continue
                    val anchor = if (onScreen && bFirst >= 0) bFirst else focusedIdx.coerceAtLeast(0)
                    val span = if (onScreen && bLast >= bFirst) (bLast - bFirst + 1).coerceIn(4, 12) else estimatedScreenCols
                    val memRange = (anchor - span / 2).coerceAtLeast(0)..(anchor + span * memoryScreens - 1)
                    scans.add(WarmupScan(rIdx, indices, memRange))
                }

                val phases = listOf(
                    scans.filter { it.row in visibleRowSet },
                    scans.filter { it.row !in visibleRowSet && it.row in memoryRows },
                    scans.filter { it.row !in visibleRowSet && it.row !in memoryRows }
                )

                for (phase in phases) {
                    while (stillCurrent() && phase.any { it.hasNext() }) {
                        for (scan in phase) {
                            if (!stillCurrent()) break
                            if (!scan.hasNext()) continue
                            val itemIdx = scan.next()
                            val row = catalogue[scan.row]
                            val item = row.items.list.getOrNull(itemIdx) ?: continue
                            val rawUrl = (item.imageUrl ?: item.heroPreview.poster ?: item.heroPreview.backdrop)?.trim()
                            if (rawUrl.isNullOrEmpty() || rawUrl.isPlaceholder()) continue

                            val (wPx, hPx, _) = latestCardDims.value(row.key)
                            val w = wPx.coerceAtLeast(1)
                            val h = hPx.coerceAtLeast(1)
                            val cwPayload = item.payload as? ModernPayload.ContinueWatching
                            val fallbackUrl = LeanbackArtworkLoader.resolveNormalizedFallbackUrl(
                                imageUrl = rawUrl,
                                fallbackUrl = cwPayload?.fallbackImageUrl ?: item.metaPreview?.rawPosterUrl
                            )
                            val baseMemKey = LeanbackArtworkLoader.buildBaseMemoryKey(rawUrl, w, h, blurred = false)
                            val extras = if (fallbackUrl != null) {
                                mapOf(CustomPosterFallbackInterceptor.FALLBACK_URL_KEY to fallbackUrl)
                            } else {
                                emptyMap()
                            }
                            val diskKey = sizedHomeArtworkUrl(rawUrl, w, h)
                            val allowMemory = scan.row in memoryRows &&
                                itemIdx in scan.memoryColumns &&
                                memoryBudget >= w.toLong() * h * 4L

                            if (!allowMemory && diskKey in seenOnDisk) {
                                if (++skipped % 16 == 0) yield()
                                continue
                            }

                            viewport.warmWhenIdle(::stillCurrent) {
                                val cached = if (allowMemory) {
                                    loader.memoryCache?.get(MemoryCache.Key(baseMemKey, extras)) != null
                                } else {
                                    diskKey in HomePostersOnDisk || withContext(Dispatchers.IO) {
                                        loader.diskCache?.openSnapshot(diskKey)?.use { true } ?: false
                                    }
                                }
                                if (cached) {
                                    if (!allowMemory) {
                                        if (seenOnDisk.size >= HOME_WARMUP_MAX_ON_DISK_KEYS) seenOnDisk.clear()
                                        seenOnDisk.add(diskKey)
                                    }
                                    return@warmWhenIdle
                                }
                                if (!stillCurrent()) return@warmWhenIdle
                                val req = ImageRequest.Builder(context)
                                    .data(rawUrl)
                                    .size(w, h)
                                    .crossfade(false)
                                    .diskCacheKey(diskKey)
                                    .memoryCacheKey(baseMemKey)
                                    .memoryCacheKeyExtras(extras)
                                    .apply {
                                        if (item.payload is ModernPayload.CollectionFolder) {
                                            collectionCover()
                                        }
                                        if (!allowMemory) {
                                            memoryCachePolicy(CachePolicy.DISABLED)
                                            decoderFactory(BlackholeDecoder.Factory())
                                        }
                                    }
                                    .homePosterPriority(
                                        HomePosterPriority(
                                            viewport = viewport,
                                            row = scan.row,
                                            prefetch = true,
                                            progressive = true
                                        )
                                    )
                                    .build()
                                val result = loader.execute(req)
                                if (result is SuccessResult) {
                                    if (allowMemory) {
                                        memoryBudget -= result.image.size
                                    } else {
                                        if (seenOnDisk.size >= HOME_WARMUP_MAX_ON_DISK_KEYS) seenOnDisk.clear()
                                        seenOnDisk.add(diskKey)
                                        HomePostersOnDisk.add(diskKey)
                                    }
                                }
                            }
                            delay(HOME_WARMUP_STEP_DELAY_MS)
                        }
                    }
                }
                scans.none { it.hasNext() }
            }

            if (complete) watcher.join() else watcher.cancel()
        }
    }
}
