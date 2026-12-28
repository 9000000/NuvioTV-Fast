package com.nuvio.tv.core.image

import android.os.SystemClock
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import coil3.Extras
import coil3.decode.DataSource
import coil3.imageLoader
import coil3.intercept.Interceptor
import coil3.memory.MemoryCache
import coil3.request.ImageRequest
import coil3.request.ImageResult
import coil3.request.SuccessResult
import coil3.size.Dimension
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.util.concurrent.atomic.AtomicInteger

const val HOME_POSTER_DOWNLOADS = 8
const val HOME_POSTER_BACKGROUND_DOWNLOADS = 2
private const val MIB = 1024L * 1024L
private const val SMALL_BOX_TOTAL_BYTES = 1_536L * MIB
private const val STRONG_BOX_TOTAL_BYTES = 2_560L * MIB
private const val HOME_SCROLL_REPORT_STALE_MS = 3_000L

/**
 * Disk-hit decode lanes by device class (separate from network download lanes):
 * - Low-RAM / < 1.5 GB / < 4 cores: 2 lanes
 * - 1.5 GB .. 2.5 GB with >= 4 cores (e.g. Sony BRAVIA MT5891): 3 lanes
 * - >= 2.5 GB: 4 lanes
 */
fun homePosterDiskDecodeSlots(
    totalRamBytes: Long,
    lowRamDevice: Boolean,
    cores: Int
): Int = when {
    lowRamDevice || totalRamBytes < SMALL_BOX_TOTAL_BYTES || cores < 4 -> 2
    totalRamBytes >= STRONG_BOX_TOTAL_BYTES -> HOME_POSTER_BITMAP_PARALLELISM
    else -> 3
}

/** Background poster lanes left while a Home list is moving. Visible posters keep all lanes. */
internal fun homePosterBackgroundLanes(lanes: Int, scrolling: Boolean): Int =
    if (scrolling) 1 else lanes

/** A request waiting for a download or disk-decode lane. */
internal interface PosterWaiter {
    fun rank(): Int
    val background: Boolean
}

/**
 * Serializes identical requests without retaining completed keys or sharing a cancelled result.
 * Whoever runs first queues with the most urgent rank of everyone waiting for the same poster,
 * so a visible card never waits behind a prefetch that started first.
 */
internal class PosterRequestLocks {
    private class Entry(val mutex: Mutex = Mutex(), var users: Int = 0) {
        val waiters = mutableListOf<PosterWaiter>()
        val group = object : PosterWaiter {
            override fun rank(): Int = synchronized(waiters) { waiters.minOfOrNull { it.rank() } } ?: Int.MAX_VALUE
            override val background: Boolean get() = synchronized(waiters) { waiters.all { it.background } }
        }
    }

    private val entries = mutableMapOf<String, Entry>()

    suspend fun <T> run(key: String, waiter: PosterWaiter? = null, block: suspend (PosterWaiter) -> T): T {
        val entry = synchronized(entries) { entries.getOrPut(key) { Entry() }.also { it.users++ } }
        if (waiter != null) synchronized(entry.waiters) { entry.waiters += waiter }
        try {
            return entry.mutex.withLock { block(entry.group) }
        } finally {
            if (waiter != null) synchronized(entry.waiters) { entry.waiters.remove(waiter) }
            synchronized(entries) { if (--entry.users == 0) entries.remove(key) }
        }
    }
}

/** Shared live viewport state so queued Home artwork requests always follow the scrolling user. */
class HomePosterViewport {
    var firstRow by mutableIntStateOf(0)
    var lastRow by mutableIntStateOf(1)
    var scrolling by mutableStateOf(false)
    @Volatile
    var horizontalScrolling: Boolean = false
    internal val visibleRequests = AtomicInteger()

    @Volatile
    var lastFocusMoveAtMs: Long = 0L

    internal val progressiveLock = Mutex()

    suspend fun <T> warmWhenIdle(stillIdle: () -> Boolean, block: suspend () -> T): T? =
        progressiveLock.withLock {
            while (visibleRequests.get() > 0 && stillIdle()) delay(50)
            if (scrolling || horizontalScrolling || !stillIdle()) return@withLock null
            block()
        }
}

data class HomePosterPriority(
    val viewport: HomePosterViewport,
    val row: Int,
    val prefetch: Boolean = false,
    val progressive: Boolean = false,
    val hero: Boolean = false
) : PosterWaiter {
    override val background: Boolean get() = prefetch || progressive

    override fun rank(): Int {
        if (hero && !background) return -1
        val first = viewport.firstRow
        val last = viewport.lastRow
        return when {
            progressive -> 100_000 + row
            row in first..last -> (row - first) * 100 + if (prefetch) 5_000 else 0
            row > last -> 10_000 + (row - last) * 100
            else -> 20_000 + (first - row) * 100
        }
    }
}

private val HomePosterPriorityKey = Extras.Key<HomePosterPriority?>(null)

fun ImageRequest.Builder.homePosterPriority(priority: HomePosterPriority?): ImageRequest.Builder = apply {
    if (priority != null) extras[HomePosterPriorityKey] = priority
}

internal class HomeScrollSignal(private val nowMs: () -> Long) {
    private val lock = Any()
    private var verticalReported = false
    private var verticalReportedAtMs = 0L
    private val horizontalTokens = HashSet<Any>()
    private var horizontalReportedAtMs = 0L
    @Volatile var onStopped: (() -> Unit)? = null

    val scrolling: Boolean
        get() = synchronized(lock) { scrollingLocked(nowMs()) }

    private fun scrollingLocked(now: Long): Boolean {
        val verticalActive = verticalReported && now - verticalReportedAtMs < HOME_SCROLL_REPORT_STALE_MS
        val horizontalActive = horizontalTokens.isNotEmpty() && now - horizontalReportedAtMs < HOME_SCROLL_REPORT_STALE_MS
        return verticalActive || horizontalActive
    }

    fun reportScrolling() {
        synchronized(lock) {
            verticalReportedAtMs = nowMs()
            verticalReported = true
        }
    }

    fun reportStopped() {
        val stopped = synchronized(lock) {
            verticalReported = false
            !scrollingLocked(nowMs())
        }
        if (stopped) onStopped?.invoke()
    }

    fun reportHorizontalScrolling(token: Any) {
        synchronized(lock) {
            horizontalTokens.add(token)
            horizontalReportedAtMs = nowMs()
        }
    }

    fun reportHorizontalStopped(token: Any) {
        val stopped = synchronized(lock) {
            val removed = horizontalTokens.remove(token)
            removed && !scrollingLocked(nowMs())
        }
        if (stopped) onStopped?.invoke()
    }
}

internal val HomePosterScroll = HomeScrollSignal { SystemClock.uptimeMillis() }

/**
 * Bounded set of keys recently seen in disk cache. Only chooses the decode lane; the fetcher
 * still verifies the snapshot itself, so a stale entry costs at most a queue hop.
 */
internal class KnownDiskKeys(private val limit: Int = 4_000) {
    private val keys = HashSet<String>()

    operator fun contains(key: String): Boolean = synchronized(keys) { key in keys }

    fun add(key: String) {
        synchronized(keys) {
            if (keys.size >= limit) keys.clear()
            keys += key
        }
    }

    fun remove(key: String) {
        synchronized(keys) { keys.remove(key) }
    }

    fun clear() {
        synchronized(keys) { keys.clear() }
    }
}

internal val HomePostersOnDisk = KnownDiskKeys()

/**
 * Bounded priority queue; cancellation always releases its slot cleanly.
 * Background work holds at most [backgroundConcurrency] slots (reduced to 1 while scrolling).
 */
internal class ImagePriorityQueue(
    private val concurrency: Int,
    private val backgroundConcurrency: Int = concurrency,
    private val scrolling: () -> Boolean = { false }
) {
    private class Ticket(
        val rank: () -> Int,
        val background: () -> Boolean,
        val ready: CompletableDeferred<Unit> = CompletableDeferred()
    ) {
        var countedAsBackground = false
    }

    private val waiting = mutableListOf<Ticket>()
    private var active = 0
    private var activeBackground = 0

    init {
        require(concurrency > 0 && backgroundConcurrency > 0)
    }

    suspend fun <T> run(rank: () -> Int, background: () -> Boolean = { false }, block: suspend () -> T): T {
        val ticket = Ticket(rank, background)
        synchronized(waiting) {
            waiting += ticket
            drain()
        }
        try {
            ticket.ready.await()
            return block()
        } finally {
            synchronized(waiting) {
                if (!waiting.remove(ticket)) {
                    active--
                    if (ticket.countedAsBackground) activeBackground--
                }
                drain()
            }
        }
    }

    fun recheck() {
        synchronized(waiting) { drain() }
    }

    private fun drain() {
        while (active < concurrency) {
            val backgroundRoom = activeBackground < homePosterBackgroundLanes(backgroundConcurrency, scrolling())
            val next = waiting.filter { backgroundRoom || !it.background() }.minByOrNull { it.rank() } ?: return
            waiting.remove(next)
            active++
            if (next.background()) {
                next.countedAsBackground = true
                activeBackground++
            }
            next.ready.complete(Unit)
        }
    }
}

/**
 * Only Home requests that attach [HomePosterPriority] opt in.
 * - Memory-cache hits never wait.
 * - Disk-cache hits use the dedicated [cached] lane so slow network downloads never stall them.
 * - Network downloads use [downloads] where visible cards always beat background prefetch.
 */
class HomePosterLoadingInterceptor(diskDecodeSlots: Int = 3) : Interceptor {
    private val downloads = ImagePriorityQueue(HOME_POSTER_DOWNLOADS, HOME_POSTER_BACKGROUND_DOWNLOADS) {
        HomePosterScroll.scrolling
    }
    private val cached = diskDecodeSlots.coerceIn(1, HOME_POSTER_BITMAP_PARALLELISM).let { slots ->
        ImagePriorityQueue(slots, (slots - 1).coerceAtLeast(1)) { HomePosterScroll.scrolling }
    }
    private val locks = PosterRequestLocks()

    init {
        HomePosterScroll.onStopped = {
            downloads.recheck()
            cached.recheck()
        }
    }

    override suspend fun intercept(chain: Interceptor.Chain): ImageResult {
        val priority = chain.request.extras[HomePosterPriorityKey] ?: return chain.proceed()
        val visible = !priority.prefetch && !priority.progressive
        if (visible) priority.viewport.visibleRequests.incrementAndGet()
        try {
            return interceptPrioritized(chain, priority)
        } finally {
            if (visible) priority.viewport.visibleRequests.decrementAndGet()
        }
    }

    private suspend fun interceptPrioritized(chain: Interceptor.Chain, priority: HomePosterPriority): ImageResult {
        val request = chain.request
        val loader = request.context.imageLoader
        val key = request.memoryCacheKey
            ?: return downloads.run(priority::rank, { priority.background }) { chain.proceed() }

        return locks.run(key, priority) { shared ->
            val memoryKey = MemoryCache.Key(key, request.memoryCacheKeyExtras)
            if (request.memoryCachePolicy.readEnabled && loader.memoryCache?.get(memoryKey) != null) {
                return@run chain.proceed()
            }
            val diskKey = request.diskCacheKey ?: (request.data as? String)?.let {
                sizedHomeArtworkUrl(
                    it,
                    (chain.size.width as? Dimension.Pixels)?.px,
                    (chain.size.height as? Dimension.Pixels)?.px
                )
            }
            val known = diskKey != null && diskKey in HomePostersOnDisk
            val onDisk = request.diskCachePolicy.readEnabled && diskKey != null &&
                (known || withContext(Dispatchers.IO) {
                    loader.diskCache?.openSnapshot(diskKey)?.use { true } ?: false
                })
            val loaded = (if (onDisk) cached else downloads).run(shared::rank, { shared.background }) {
                chain.proceed()
            }
            if (diskKey != null) {
                when {
                    loaded is SuccessResult && loaded.dataSource == DataSource.DISK -> {
                        HomePostersOnDisk.add(diskKey)
                    }
                    loaded is SuccessResult && loaded.dataSource == DataSource.NETWORK && request.diskCachePolicy.writeEnabled -> {
                        HomePostersOnDisk.add(diskKey)
                    }
                    onDisk && known && loaded !is SuccessResult -> {
                        val stillPresent = withContext(Dispatchers.IO) {
                            loader.diskCache?.openSnapshot(diskKey)?.use { true } ?: false
                        }
                        if (!stillPresent) HomePostersOnDisk.remove(diskKey)
                    }
                }
            }
            loaded
        }
    }
}
