package com.nuvio.tv.core.image

import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.asSharedFlow
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicInteger

/**
 * Emits URLs of images that were refreshed by background revalidation.
 * Views and collectors observe [events] or query [versionFor] to reload visible posters in-place.
 */
object ImageInvalidationBus {
    private const val PRUNE_THRESHOLD = 512

    private val _events = MutableSharedFlow<String>(extraBufferCapacity = 32)
    val events: SharedFlow<String> = _events.asSharedFlow()

    private val urlVersions = ConcurrentHashMap<String, AtomicInteger>()

    fun versionFor(url: String): Int = urlVersions[url]?.get() ?: 0

    fun notifyInvalidated(url: String) {
        if (urlVersions.size >= PRUNE_THRESHOLD && !urlVersions.containsKey(url)) {
            val iter = urlVersions.keys.iterator()
            var removed = 0
            while (iter.hasNext() && removed < 128) {
                iter.next()
                iter.remove()
                removed++
            }
        }
        urlVersions.computeIfAbsent(url) { AtomicInteger(0) }.incrementAndGet()
        _events.tryEmit(url)
    }
}
