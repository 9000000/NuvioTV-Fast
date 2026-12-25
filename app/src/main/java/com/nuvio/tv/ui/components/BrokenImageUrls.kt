package com.nuvio.tv.ui.components

import java.util.concurrent.ConcurrentHashMap

internal val brokenImageUrls: MutableSet<String> = ExpiringUrlSet(ttlMs = 60_000L)

internal class ExpiringUrlSet(private val ttlMs: Long) : AbstractMutableSet<String>() {
    private val failedAt = ConcurrentHashMap<String, Long>()
    private fun now() = System.nanoTime() / 1_000_000L
    private fun pruneExpired() {
        val current = now()
        failedAt.entries.removeIf { current - it.value >= ttlMs }
    }
    override fun add(element: String): Boolean {
        val current = now()
        val prev = failedAt.put(element, current)
        return prev == null || current - prev >= ttlMs
    }
    override fun contains(element: String): Boolean {
        val ts = failedAt[element] ?: return false
        return now() - ts < ttlMs
    }
    override val size: Int
        get() {
            pruneExpired()
            return failedAt.size
        }
    override fun iterator(): MutableIterator<String> {
        pruneExpired()
        return failedAt.keys.iterator()
    }
}
