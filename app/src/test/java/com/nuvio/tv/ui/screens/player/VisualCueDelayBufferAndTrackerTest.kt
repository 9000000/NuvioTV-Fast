package com.nuvio.tv.ui.screens.player

import androidx.media3.common.text.Cue
import androidx.media3.common.text.CueGroup
import com.nuvio.tv.core.tts.SubtitleCuePlaybackContext
import com.nuvio.tv.core.tts.TimedSpeechCue
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class VisualCueDelayBufferAndTrackerTest {

    @Test
    fun `SubtitleCueTracker emits consecutive identical lines with distinct startMs`() {
        val tracker = SubtitleCueTracker()
        val cue = Cue.Builder().setText("Ừ.").build()

        val ctx1 = SubtitleCuePlaybackContext(TimedSpeechCue("Ừ.", startMs = 1_000L, endMs = 2_000L))
        tracker.updateWithTiming(listOf(cue), ctx1)
        val v1 = tracker.state.value.version

        // Same text and same startMs must stay deduplicated.
        tracker.updateWithTiming(listOf(cue), ctx1.copy(positionMs = 1_300L))
        assertEquals(v1, tracker.state.value.version)

        // Same text at a later startMs must publish as a new cue.
        val ctx2 = SubtitleCuePlaybackContext(TimedSpeechCue("Ừ.", startMs = 4_000L, endMs = 5_000L))
        tracker.updateWithTiming(listOf(cue), ctx2)
        assertEquals(v1 + 1, tracker.state.value.version)
        assertEquals(4_000L, tracker.state.value.timingContext?.currentCue?.startMs)
    }

    @Test
    fun `VisualCueDelayBuffer holds visual cues until media clock reaches lookahead time and clears on seek`() {
        val delivered = mutableListOf<String>()
        val buffer = VisualCueDelayBuffer(
            outputLooper = null,
            onDeliverVisual = { group ->
                delivered += group.cues.joinToString("\n") { it.text?.toString().orEmpty() }
            }
        )

        val lookaheadUs = 700_000L
        buffer.onRenderTick(visualPositionUs = 10_000_000L, lookaheadUs = lookaheadUs)

        val cueGroup = CueGroup(listOf(Cue.Builder().setText("Xin chào").build()), 10_700_000L)
        buffer.enqueueOrDeliver(cueGroup, shouldDelayVisual = true)

        // Visual cue is still buffered while media clock < 10.7s (including when paused).
        assertTrue(delivered.isEmpty())
        assertEquals(1, buffer.pendingCountForTest())

        buffer.onRenderTick(visualPositionUs = 10_500_000L, lookaheadUs = lookaheadUs)
        assertTrue(delivered.isEmpty())

        // Once media clock reaches 10.7s, visual cue is delivered on time.
        buffer.onRenderTick(visualPositionUs = 10_700_000L, lookaheadUs = lookaheadUs)
        assertEquals(listOf("Xin chào"), delivered)
        assertEquals(0, buffer.pendingCountForTest())

        // Enqueue another cue and seek immediately: queue clears and empty cue clears screen.
        buffer.onRenderTick(visualPositionUs = 12_000_000L, lookaheadUs = lookaheadUs)
        buffer.enqueueOrDeliver(
            CueGroup(listOf(Cue.Builder().setText("Câu sắp tới").build()), 12_700_000L),
            shouldDelayVisual = true
        )
        assertEquals(1, buffer.pendingCountForTest())

        buffer.onPositionReset(positionUs = 5_000_000L)
        assertEquals(0, buffer.pendingCountForTest())
        assertEquals(listOf("Xin chào", ""), delivered)
    }

    @Test
    fun `findClosestIndexedCueIndex matches active and nearby built-in cues in O log N`() {
        val cues = listOf(
            SubtitleSyncCue(startTimeMs = 1_000L, endTimeMs = 3_000L, text = ""),
            SubtitleSyncCue(startTimeMs = 5_000L, endTimeMs = 7_500L, text = ""),
            SubtitleSyncCue(startTimeMs = 12_000L, endTimeMs = 15_000L, text = ""),
        )

        assertEquals(0, findClosestIndexedCueIndex(cues, 1_500L))
        assertEquals(1, findClosestIndexedCueIndex(cues, 5_000L))
        assertEquals(1, findClosestIndexedCueIndex(cues, 4_200L))
        assertEquals(2, findClosestIndexedCueIndex(cues, 14_999L))
        assertEquals(-1, findClosestIndexedCueIndex(cues, 25_000L))
    }
}
