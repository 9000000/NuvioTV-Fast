package com.nuvio.tv.ui.screens.player.autosync

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlin.math.roundToInt
import kotlin.math.roundToLong

internal enum class AutoSyncState { IN_PROGRESS, SYNCED, PARTIAL, NOT_NEEDED, NO_FIT, NO_REFERENCE, FAILED, DISABLED }

internal enum class AutoSyncVia { EMBEDDED, AUDIO }

internal data class AutoSyncSegment(val fromMediaMs: Long, val scale: Double, val shiftMs: Double)

internal data class AutoSyncDetails(
    val url: String,
    val via: AutoSyncVia,
    val segments: List<AutoSyncSegment>,
    val applied: Boolean = true,
    val coveragePercent: Int? = null,
) {
    fun offsetMsAt(positionMs: Long): Long {
        val segment = segments.lastOrNull { it.fromMediaMs <= positionMs } ?: segments.first()
        val subtitleMs = (positionMs - segment.shiftMs) / segment.scale
        return (positionMs - subtitleMs).roundToLong()
    }

    fun scaleAt(positionMs: Long): Double =
        (segments.lastOrNull { it.fromMediaMs <= positionMs } ?: segments.first()).scale
}

internal fun AutoSyncTimelineRetimeResult.toAutoSyncDetails(url: String, applied: Boolean) = AutoSyncDetails(
    url = url,
    via = AutoSyncVia.EMBEDDED,
    segments = buildList {
        add(AutoSyncSegment(fromMediaMs = 0L, scale = alignmentScale, shiftMs = alignmentInterceptMs))
        for (edit in edits) {
            val totalShift = alignmentInterceptMs + edit.shiftMs
            val mediaMs = (edit.startMs.toDouble() * alignmentScale + totalShift)
                .roundToLong()
                .coerceAtLeast(0L)
            add(AutoSyncSegment(fromMediaMs = mediaMs, scale = alignmentScale, shiftMs = totalShift))
        }
    },
    applied = applied,
    coveragePercent = (targetCoverage * 100).roundToInt().coerceIn(0, 100),
)

internal object AutoSyncSyncedSubtitle {
    class Status(val url: String, val state: AutoSyncState, val via: AutoSyncVia = AutoSyncVia.EMBEDDED)

    private val _status = MutableStateFlow<Status?>(null)
    val status: StateFlow<Status?> = _status.asStateFlow()

    private val _embeddedSyncedUrls = MutableStateFlow<Set<String>>(emptySet())

    private val _details = MutableStateFlow<AutoSyncDetails?>(null)
    val details: StateFlow<AutoSyncDetails?> = _details.asStateFlow()

    fun publish(details: AutoSyncDetails?) {
        _details.value = details
    }

    val embeddedSyncedUrls: StateFlow<Set<String>> = _embeddedSyncedUrls.asStateFlow()

    fun start(subtitleUrl: String, via: AutoSyncVia = AutoSyncVia.EMBEDDED): Status {
        _details.value = null
        return Status(subtitleUrl, AutoSyncState.IN_PROGRESS, via).also { _status.value = it }
    }

    fun mark(
        subtitleUrl: String,
        state: AutoSyncState = AutoSyncState.SYNCED,
        via: AutoSyncVia = AutoSyncVia.EMBEDDED,
    ): Status {
        val next = Status(subtitleUrl, state, via)
        _status.value = next
        if (
            via == AutoSyncVia.EMBEDDED &&
            (state == AutoSyncState.SYNCED || state == AutoSyncState.PARTIAL || state == AutoSyncState.NOT_NEEDED)
        ) {
            _embeddedSyncedUrls.value = _embeddedSyncedUrls.value + subtitleUrl
        }
        return next
    }

    fun fail(run: Status?) {
        if (run != null) _status.compareAndSet(run, Status(run.url, AutoSyncState.FAILED, run.via))
    }

    fun end(run: Status?) {
        if (run != null) _status.compareAndSet(run, null)
    }

    fun clear() {
        _status.value = null
        _details.value = null
    }
}
