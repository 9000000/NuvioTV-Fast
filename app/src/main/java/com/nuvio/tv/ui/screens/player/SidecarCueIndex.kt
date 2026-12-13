package com.nuvio.tv.ui.screens.player

import androidx.media3.common.C
import androidx.media3.common.text.Cue
import androidx.media3.extractor.text.CuesWithTiming
import com.nuvio.tv.core.tts.SubtitleCuePlaybackContext
import com.nuvio.tv.core.tts.SubtitleTimelineTimingHelper
import com.nuvio.tv.core.tts.SubtitleTtsTextCleaner
import com.nuvio.tv.ui.screens.player.autosync.AutoSyncSyncedSubtitle

/**
 * Isolated O(log N) sidecar subtitle interval lookup and TTS lookahead timing helpers.
 * Keeps upstream [PlayerSidecarSubtitles] minimal-touch.
 */

internal fun sidecarCueEndUs(entry: CuesWithTiming, defaultDurationIfUnsetUs: Long?): Long = when {
    defaultDurationIfUnsetUs != null && entry.durationUs != C.TIME_UNSET -> entry.startTimeUs + entry.durationUs
    entry.endTimeUs != C.TIME_UNSET -> entry.endTimeUs
    entry.durationUs != C.TIME_UNSET -> entry.startTimeUs + entry.durationUs
    defaultDurationIfUnsetUs != null -> entry.startTimeUs + defaultDurationIfUnsetUs
    else -> Long.MAX_VALUE
}

/**
 * Precomputes prefix maximum end timestamps for O(log N) active-cue interval lookups
 * over a [cues] list sorted by [CuesWithTiming.startTimeUs].
 */
internal fun buildSidecarPrefixMaxEndUs(cues: List<CuesWithTiming>): LongArray {
    if (cues.isEmpty()) return LongArray(0)
    val prefixMax = LongArray(cues.size)
    var runningMax = Long.MIN_VALUE
    for (i in cues.indices) {
        val endUs = maxOf(
            sidecarCueEndUs(cues[i], defaultDurationIfUnsetUs = null),
            sidecarCueEndUs(cues[i], defaultDurationIfUnsetUs = 2_000_000L)
        )
        if (endUs > runningMax) runningMax = endUs
        prefixMax[i] = runningMax
    }
    return prefixMax
}

/** Largest index `i` in [cues] where `cues[i].startTimeUs <= positionUs`, or -1 if none. */
internal fun upperBoundStartIndex(cues: List<CuesWithTiming>, positionUs: Long): Int {
    var lo = 0
    var hi = cues.lastIndex
    var ans = -1
    while (lo <= hi) {
        val mid = (lo + hi) ushr 1
        if (cues[mid].startTimeUs <= positionUs) {
            ans = mid
            lo = mid + 1
        } else {
            hi = mid - 1
        }
    }
    return ans
}

/**
 * Finds the start time (ms) of the next non-blank cue strictly after [earliestStartUs]
 * and at/after [positionUs] in O(log N) time.
 */
internal fun findNextSidecarCueStartMs(
    cues: List<CuesWithTiming>,
    earliestStartUs: Long,
    positionUs: Long
): Long? {
    if (cues.isEmpty()) return null
    val minStartUs = maxOf(earliestStartUs + 1L, positionUs)
    var lo = 0
    var hi = cues.size
    while (lo < hi) {
        val mid = (lo + hi) ushr 1
        if (cues[mid].startTimeUs < minStartUs) {
            lo = mid + 1
        } else {
            hi = mid
        }
    }
    for (i in lo until cues.size) {
        val candidate = cues[i]
        if (candidate.cues.any { !it.text.isNullOrBlank() }) {
            return candidate.startTimeUs / 1_000L
        }
    }
    return null
}

/**
 * Collects active sidecar timed cues that still carry speakable text after SDH filtering and TTS
 * text cleaning so ending SDH/music cues never shift startMs for ongoing dialogue.
 */
internal fun collectSpeakableSidecarTimedCues(
    cues: List<CuesWithTiming>,
    positionUs: Long,
    stripSdh: Boolean,
    prefixMaxEndUs: LongArray? = null,
): List<CuesWithTiming> {
    val active = collectActiveSidecarTimedCues(cues, positionUs, prefixMaxEndUs)
    if (active.isEmpty()) return emptyList()
    return active.filter { entry ->
        val sanitized = entry.cues.map { SubtitleMojibakeSanitizer.sanitizeCue(it) }
        val filtered = if (stripSdh) SubtitleSdhFilter.filterCues(sanitized) else sanitized
        filtered.any { cue ->
            val raw = cue.text?.toString().orEmpty()
            raw.isNotBlank() && SubtitleTtsTextCleaner.clean(raw).isNotBlank()
        }
    }
}

/** [cues] must be ordered by [CuesWithTiming.startTimeUs]. Uses O(log N) binary search when [prefixMaxEndUs] is provided. */
internal fun collectActiveSidecarTimedCues(
    cues: List<CuesWithTiming>,
    positionUs: Long,
    prefixMaxEndUs: LongArray? = null
): List<CuesWithTiming> {
    if (cues.isEmpty()) return emptyList()
    if (prefixMaxEndUs != null && prefixMaxEndUs.size == cues.size) {
        val hi = upperBoundStartIndex(cues, positionUs)
        if (hi < 0) return emptyList()
        val reversed = ArrayList<CuesWithTiming>(4)
        for (i in hi downTo 0) {
            if (prefixMaxEndUs[i] <= positionUs) break
            val entry = cues[i]
            val endUs = sidecarCueEndUs(entry, defaultDurationIfUnsetUs = 2_000_000L)
            if (positionUs < endUs) {
                reversed.add(entry)
            }
        }
        if (reversed.size > 1) reversed.reverse()
        return reversed
    }
    val out = ArrayList<CuesWithTiming>()
    for (entry in cues) {
        if (entry.startTimeUs > positionUs) break
        val endUs = sidecarCueEndUs(entry, defaultDurationIfUnsetUs = 2_000_000L)
        if (positionUs < endUs) {
            out.add(entry)
        }
    }
    return out
}

internal fun buildSidecarTtsTimingContext(
    cues: List<CuesWithTiming>,
    positionUs: Long,
    stripSdh: Boolean,
    prefixMaxEndUs: LongArray,
    merged: List<Cue>,
    playbackSpeed: Float
): SubtitleCuePlaybackContext? {
    val activeTimed = collectSpeakableSidecarTimedCues(
        cues = cues,
        positionUs = positionUs,
        stripSdh = stripSdh,
        prefixMaxEndUs = prefixMaxEndUs,
    )
    if (activeTimed.isEmpty()) return null
    val earliestStartUs = activeTimed.minOf { it.startTimeUs }
    val earliestStartMs = earliestStartUs / 1_000L
    val latestEndUs = activeTimed.maxOf {
        if (it.durationUs != C.TIME_UNSET) {
            it.startTimeUs + it.durationUs
        } else {
            it.startTimeUs + 2_000_000L
        }
    }
    val latestEndMs = latestEndUs / 1_000L
    val nextCueStartMs = findNextSidecarCueStartMs(cues, earliestStartUs, positionUs)
    val text = merged.mapNotNull { it.text?.toString()?.takeIf(String::isNotBlank) }.joinToString("\n")
    return SubtitleTimelineTimingHelper.createTimingContext(
        rawText = text,
        startMs = earliestStartMs,
        endMs = latestEndMs,
        playbackSpeed = playbackSpeed,
        nextCueStartMs = nextCueStartMs,
        positionMs = positionUs / 1_000L
    )
}

/**
 * Restores the un-retimed cues saved before AutoSync modified the active sidecar subtitle.
 * Returns true if original cues were restored.
 */
internal fun PlayerRuntimeController.revertSidecarAutoSyncTimeline(): Boolean {
    val activeKey = activeSidecarSubtitleKey ?: return false
    val originalKey = originalSidecarSubtitleKey ?: return false
    val originalCues = originalSidecarTimedCues
    if (originalCues.isEmpty() || activeKey != originalKey) return false
    if (sidecarTimedCues === originalCues) return false

    sidecarTimedCues = originalCues
    lastSidecarCueSignature = null
    lastSidecarTtsCueSignature = null
    AutoSyncSyncedSubtitle.clear()
    renderSidecarCuesAtCurrentPosition()
    return true
}

internal fun PlayerRuntimeController.dispatchSidecarTtsLookaheadIfNeeded(
    cues: List<CuesWithTiming>,
    positionUs: Long,
    ttsLeadUs: Long,
    stripSdh: Boolean,
    prefixMaxEndUs: LongArray,
    playbackSpeed: Float
) {
    if (ttsLeadUs > 0L) {
        val ttsPositionUs = positionUs + ttsLeadUs
        val ttsActive = collectActiveSidecarCues(cues, ttsPositionUs, prefixMaxEndUs)
        val ttsSignature = activeSidecarCueSignatureForTts(ttsActive, stripSdh)
        if (ttsSignature != lastSidecarTtsCueSignature) {
            lastSidecarTtsCueSignature = ttsSignature
            val ttsSanitized = ttsActive.map { SubtitleMojibakeSanitizer.sanitizeCue(it) }
            val ttsFiltered = if (stripSdh) SubtitleSdhFilter.filterCues(ttsSanitized) else ttsSanitized
            val ttsMerged = PlayerSubtitleUtils.mergeOverlappingCues(ttsFiltered)
            val ttsTimingContext = buildSidecarTtsTimingContext(
                cues = cues,
                positionUs = ttsPositionUs,
                stripSdh = stripSdh,
                prefixMaxEndUs = prefixMaxEndUs,
                merged = ttsMerged,
                playbackSpeed = playbackSpeed
            )
            subtitleCueTracker.updateWithTiming(ttsMerged, ttsTimingContext)
        }
    } else if (lastSidecarTtsCueSignature != null) {
        lastSidecarTtsCueSignature = null
    }
}

private fun activeSidecarCueSignatureForTts(cues: List<Cue>, stripSdh: Boolean): Long {
    var h = if (stripSdh) 1469598103934665603L else -3750763034362895579L
    for (cue in cues) {
        val text = cue.text?.toString()
        if (text != null) {
            for (i in text.indices) {
                h = (h xor text[i].code.toLong()) * 1099511628211L
            }
        }
        h = (h xor 0xFFL) * 1099511628211L
    }
    return h
}
