package com.nuvio.tv.core.image

import android.os.SystemClock
import kotlinx.coroutines.delay

const val HOME_START_CALM_MIN_MS = 3_000L
const val HOME_START_CALM_MAX_MS = 8_000L

/** Still calm during the first [HOME_START_CALM_MIN_MS], and longer while visible posters load, up to [HOME_START_CALM_MAX_MS]. */
internal fun homeStartCalm(sinceStartMs: Long, visibleLoading: Boolean): Boolean =
    sinceStartMs in 0 until HOME_START_CALM_MIN_MS ||
        (visibleLoading && sinceStartMs in 0 until HOME_START_CALM_MAX_MS)

/**
 * First seconds of Home after launch. Visible posters and catalog rows load immediately; background
 * prefetch and idle warm-up wait so 100% of network/decode lanes serve on-screen cards.
 */
object HomeStartCalm {
    @Volatile
    private var startedAtMs = 0L

    fun begin(nowMs: Long = now()) {
        if (startedAtMs == 0L) startedAtMs = nowMs
    }

    fun active(visibleLoading: Boolean = false, nowMs: Long = now()): Boolean =
        startedAtMs != 0L && homeStartCalm(nowMs - startedAtMs, visibleLoading)

    suspend fun awaitEnd(visibleLoading: () -> Boolean) {
        while (active(visibleLoading())) delay(100)
    }

    internal fun resetForTest() {
        startedAtMs = 0L
    }

    private fun now() = SystemClock.uptimeMillis()
}
