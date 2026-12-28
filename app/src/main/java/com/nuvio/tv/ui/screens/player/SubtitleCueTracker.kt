package com.nuvio.tv.ui.screens.player

import android.os.Handler
import android.os.Looper
import androidx.media3.common.text.Cue
import androidx.media3.common.text.CueGroup
import androidx.media3.exoplayer.text.TextOutput
import com.nuvio.tv.core.tts.SubtitleCuePlaybackContext
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

internal data class SubtitleCueState(
    val version: Long = 0L,
    val visible: Boolean = false,
    val text: String = "",
    val hasBitmap: Boolean = false,
    val timingContext: SubtitleCuePlaybackContext? = null
)

internal class SubtitleCueTracker {
    private val mutableState = MutableStateFlow(SubtitleCueState())
    val state: StateFlow<SubtitleCueState> = mutableState.asStateFlow()
    private val mutablePrescannedTexts = MutableStateFlow<List<String>>(emptyList())
    val prescannedTexts: StateFlow<List<String>> = mutablePrescannedTexts.asStateFlow()

    @Volatile
    private var lastKey: String? = null

    @Volatile
    private var lastStartMs: Long? = null

    fun update(cues: List<Cue>) {
        updateWithTiming(cues, null)
    }

    fun updateWithTiming(cues: List<Cue>, timingContext: SubtitleCuePlaybackContext? = null) {
        val hasBitmap = cues.any { it.bitmap != null }
        val text = cues.mapNotNull { it.text?.toString()?.trim()?.takeIf(String::isNotBlank) }.joinToString("\n")
        val key = buildString {
            append(text)
            if (hasBitmap) {
                for (cue in cues) {
                    cue.bitmap?.let {
                        append('\u0001')
                        append(System.identityHashCode(it))
                    }
                }
            }
        }
        publish(
            key = key,
            visible = text.isNotBlank() || hasBitmap,
            text = text,
            hasBitmap = hasBitmap,
            timingContext = timingContext
        )
    }

    fun updateText(text: String?) {
        updateTextWithTiming(text, null)
    }

    fun updateTextWithTiming(text: String?, timingContext: SubtitleCuePlaybackContext? = null) {
        val normalized = text?.trim().orEmpty()
        publish(
            key = normalized,
            visible = normalized.isNotBlank(),
            text = normalized,
            hasBitmap = false,
            timingContext = timingContext
        )
    }

    fun setPrescannedTexts(texts: List<String>) {
        mutablePrescannedTexts.value = texts
    }

    @Synchronized
    fun reset() {
        lastKey = null
        lastStartMs = null
        val current = mutableState.value
        if (current.visible || current.text.isNotEmpty() || current.hasBitmap || current.timingContext != null) {
            mutableState.value = SubtitleCueState(version = current.version + 1)
        }
    }

    @Synchronized
    private fun publish(
        key: String,
        visible: Boolean,
        text: String,
        hasBitmap: Boolean,
        timingContext: SubtitleCuePlaybackContext? = null
    ) {
        val startMs = timingContext?.currentCue?.startMs
        if (key == lastKey && (startMs == null || startMs == lastStartMs)) return
        lastKey = key
        lastStartMs = startMs
        mutableState.value = SubtitleCueState(
            version = mutableState.value.version + 1,
            visible = visible,
            text = text,
            hasBitmap = hasBitmap,
            timingContext = timingContext
        )
    }
}

/**
 * Media-clock-driven delay queue that decouples visual subtitle rendering from TTS lookahead.
 *
 * When 5.1 AC-3 TTS lookahead is active on built-in subtitles (e.g. +700ms) while visual subtitles
 * remain visible, `SubtitleOffsetRenderer` advances the Media3 `TextRenderer` clock by
 * `+lookaheadUs` so TTS receives cues early, while this buffer holds visual `CueGroup` emissions
 * until the true media clock reaches their original presentation time. Because flushing is driven
 * by ExoPlayer's media `positionUs`, pause/resume/speed changes never drift and seek clears cleanly.
 */
internal class VisualCueDelayBuffer(
    private val outputLooper: Looper? = null,
    private val onDeliverVisual: (CueGroup) -> Unit,
) {
    private data class ScheduledVisualCue(
        val releaseAtVisualUs: Long,
        val cueGroup: CueGroup,
    )

    private val lock = Any()
    private val outputHandler: Handler? = outputLooper?.let(::Handler)
    private val pending = ArrayDeque<ScheduledVisualCue>(16)

    @Volatile
    private var latestAdjustedPositionUs: Long = 0L

    @Volatile
    private var lastVisualPositionUs: Long = 0L

    @Volatile
    private var activeLookaheadUs: Long = 0L

    fun onRenderTick(visualPositionUs: Long, lookaheadUs: Long) {
        val safeVisual = visualPositionUs.coerceAtLeast(0L)
        val safeLookahead = lookaheadUs.coerceAtLeast(0L)
        lastVisualPositionUs = safeVisual
        latestAdjustedPositionUs = safeVisual + safeLookahead
        activeLookaheadUs = safeLookahead

        var toDeliver: CueGroup? = null
        synchronized(lock) {
            if (pending.isEmpty()) return
            if (safeLookahead == 0L) {
                // Lookahead was disabled mid-playback: flush the freshest cue immediately.
                toDeliver = pending.last().cueGroup
                pending.clear()
            } else {
                while (pending.isNotEmpty() && pending.first().releaseAtVisualUs <= safeVisual) {
                    toDeliver = pending.removeFirst().cueGroup
                }
            }
        }
        toDeliver?.let(::dispatchVisual)
    }

    fun enqueueOrDeliver(cueGroup: CueGroup, shouldDelayVisual: Boolean) {
        val lookahead = activeLookaheadUs
        if (!shouldDelayVisual || lookahead <= 0L) {
            synchronized(lock) { pending.clear() }
            onDeliverVisual(cueGroup)
            return
        }
        val releaseAtUs = latestAdjustedPositionUs
        if (releaseAtUs <= lastVisualPositionUs) {
            onDeliverVisual(cueGroup)
            return
        }
        synchronized(lock) {
            // Bound queue size defensively so corrupted streams can never grow memory unbounded.
            while (pending.size >= MAX_QUEUED_VISUAL_CUES) {
                pending.removeFirst()
            }
            pending.addLast(ScheduledVisualCue(releaseAtVisualUs = releaseAtUs, cueGroup = cueGroup))
        }
    }

    fun clear() {
        synchronized(lock) {
            pending.clear()
            lastVisualPositionUs = 0L
            latestAdjustedPositionUs = 0L
        }
    }

    fun onPositionReset(positionUs: Long) {
        val safePos = positionUs.coerceAtLeast(0L)
        synchronized(lock) {
            pending.clear()
            lastVisualPositionUs = safePos
            latestAdjustedPositionUs = safePos
        }
        dispatchVisual(CueGroup.EMPTY_TIME_ZERO)
    }

    internal fun pendingCountForTest(): Int = synchronized(lock) { pending.size }

    private fun dispatchVisual(cueGroup: CueGroup) {
        val handler = outputHandler
        if (handler == null || Looper.myLooper() == outputLooper) {
            onDeliverVisual(cueGroup)
        } else {
            handler.post { onDeliverVisual(cueGroup) }
        }
    }

    companion object {
        private const val MAX_QUEUED_VISUAL_CUES = 32
    }
}

internal class CueTrackingTextOutput(
    private val delegate: TextOutput,
    private val visualDelayBuffer: VisualCueDelayBuffer? = null,
    private val shouldDelayVisualProvider: () -> Boolean = { false },
    private val onCueGroupShown: ((CueGroup) -> Unit)? = null,
    private val onCuesShown: (List<Cue>) -> Unit,
) : TextOutput {
    override fun onCues(cueGroup: CueGroup) {
        val delayBuffer = visualDelayBuffer
        if (delayBuffer != null) {
            delayBuffer.enqueueOrDeliver(cueGroup, shouldDelayVisualProvider())
        } else {
            delegate.onCues(cueGroup)
        }
        if (onCueGroupShown != null) {
            onCueGroupShown.invoke(cueGroup)
        } else {
            onCuesShown(cueGroup.cues)
        }
    }

    @Deprecated("Uses the deprecated Media3 callback for text outputs.")
    override fun onCues(cues: List<Cue>) {
        // Media3 TextRenderer invokes both deprecated onCues(List) and onCues(CueGroup) for every
        // cue update; forward to delegate for compatibility without firing onCuesShown twice.
        if (visualDelayBuffer == null || !shouldDelayVisualProvider()) {
            @Suppress("DEPRECATION")
            delegate.onCues(cues)
        }
    }
}
