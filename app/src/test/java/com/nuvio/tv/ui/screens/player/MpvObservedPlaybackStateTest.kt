package com.nuvio.tv.ui.screens.player

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class MpvObservedPlaybackStateTest {

    @Test
    fun `observed playback properties drive position, duration, and flags without JNI reads`() {
        val state = MpvObservedPlaybackState()
        assertEquals(0L, state.currentPositionMs())
        assertEquals(0L, state.durationMs())
        assertFalse(state.isPlayingNow())

        state.onDoubleProperty(MPV_DURATION_PROPERTY, 180.5)
        state.onDoubleProperty(MPV_TIME_POS_PROPERTY, 42.25)
        state.onBooleanProperty(MPV_PAUSE_PROPERTY, false)
        state.onBooleanProperty(MPV_PAUSED_FOR_CACHE_PROPERTY, true)
        state.onBooleanProperty(MPV_CORE_IDLE_PROPERTY, false)

        assertEquals(180_500L, state.durationMs())
        assertEquals(42_250L, state.currentPositionMs())
        assertTrue(state.isPlayingNow())
        assertTrue(state.isPausedForCacheNow())
        assertFalse(state.isCoreIdleNow())
    }

    @Test
    fun `optimistic seek and audio-pts glitch guard match mpvPlaybackPositionSec rules`() {
        val state = MpvObservedPlaybackState()
        state.onDoubleProperty(MPV_TIME_POS_PROPERTY, 0.0)
        state.onDoubleProperty(MPV_AUDIO_PTS_PROPERTY, 123.785)
        state.onBooleanProperty(MPV_SEEKING_PROPERTY, false)
        assertEquals(123_785L, state.currentPositionMs())

        state.onOptimisticSeek(10.0)
        assertEquals(10_000L, state.currentPositionMs())

        state.onBooleanProperty(MPV_SEEKING_PROPERTY, false)
        state.onPropertyUnavailable(MPV_AUDIO_PTS_PROPERTY)
        assertEquals(10_000L, state.currentPositionMs())
    }

    @Test
    fun `resetForNewMedia clears stream state and ignores non-finite doubles`() {
        val state = MpvObservedPlaybackState()
        state.onDoubleProperty(MPV_TIME_POS_PROPERTY, 55.0)
        state.onDoubleProperty(MPV_TIME_POS_PROPERTY, Double.NaN)
        assertEquals(55_000L, state.currentPositionMs())

        state.onDoubleProperty(MPV_DURATION_PROPERTY, 120.0)
        state.onDoubleProperty(MPV_AUDIO_DELAY_PROPERTY, 0.25)
        state.onBooleanProperty(MPV_PAUSE_PROPERTY, false)
        state.onBooleanProperty(MPV_PAUSED_FOR_CACHE_PROPERTY, true)
        state.onBooleanProperty(MPV_CORE_IDLE_PROPERTY, true)

        state.resetForNewMedia()
        assertEquals(0L, state.currentPositionMs())
        assertEquals(0L, state.durationMs())
        assertFalse(state.isPlayingNow())
        assertFalse(state.isPausedForCacheNow())
        assertFalse(state.isCoreIdleNow())
    }
}
