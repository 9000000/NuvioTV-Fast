package com.nuvio.tv.data.repository

import android.os.SystemClock
import android.system.Os
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import java.io.File
import java.util.concurrent.atomic.AtomicBoolean

/**
 * Counts what this process holds open (files, connections, picture buffers). Some TV makers load a library into
 * every app that fails above 1,024, so work that only fills caches steps back well before that.
 */
object OpenFilesGuard {
    const val HIGH = 700
    private const val DESCRIBE_FROM = 600
    private const val REFRESH_MS = 5_000L
    private const val KINDS_SHOWN = 5

    private val refreshScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val refreshInFlight = AtomicBoolean(false)

    @Volatile private var lastCount = 0
    @Volatile private var lastAtMs = 0L

    /**
     * Returns the last sampled open-FD count without blocking the calling thread.
     * When the sample is older than [REFRESH_MS], schedules a single background scan on [Dispatchers.IO].
     */
    fun count(): Int {
        val now = SystemClock.elapsedRealtime()
        if (lastAtMs != 0L && now - lastAtMs < REFRESH_MS) return lastCount
        if (refreshInFlight.compareAndSet(false, true)) {
            refreshScope.launch {
                try {
                    lastCount = runCatching { File("/proc/self/fd").list()?.size }.getOrNull() ?: 0
                    lastAtMs = SystemClock.elapsedRealtime()
                } finally {
                    refreshInFlight.set(false)
                }
            }
        }
        return lastCount
    }

    fun isHigh(): Boolean = count() >= HIGH

    /** One line for the crash snapshot once the count is worth explaining, null below that. */
    fun line(): String? {
        val names = runCatching { File("/proc/self/fd").list() }.getOrNull() ?: return null
        if (names.size < DESCRIBE_FROM) return null
        val targets = names.mapNotNull { runCatching { Os.readlink("/proc/self/fd/$it") }.getOrNull() }
        return "Open file kinds: ${names.size} (${kinds(targets)})"
    }

    internal fun kinds(targets: List<String>): String =
        targets.groupingBy(::kindOf).eachCount().entries.sortedByDescending { it.value }.take(KINDS_SHOWN)
            .joinToString(", ") { "${it.key} ${it.value}" }

    internal fun kindOf(target: String): String = when {
        target.startsWith("socket:") -> "connection"
        target.contains("dmabuf") || target.contains("dma_buf") -> "picture buffer"
        target.startsWith("anon_inode:") -> target.removePrefix("anon_inode:").trim('[', ']')
        target.startsWith("pipe:") -> "pipe"
        target.startsWith("/dev/ashmem") || target.contains("memfd:") -> "shared memory"
        target.startsWith("/dev/") -> "device"
        target.startsWith("/data/") -> "app file"
        target.startsWith("/") -> "system file"
        else -> "other"
    }
}
