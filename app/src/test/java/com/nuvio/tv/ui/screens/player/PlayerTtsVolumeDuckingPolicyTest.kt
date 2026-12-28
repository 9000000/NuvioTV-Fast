package com.nuvio.tv.ui.screens.player

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.take
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Test

class PlayerTtsVolumeDuckingPolicyTest {

    @Test
    fun `when not speaking returns unity volume scale`() {
        val scale = PlayerTtsVolumeDuckingPolicy.resolveDuckingVolumeScale(
            isSpeaking = false,
            isDirectPassthroughActive = false,
            configuredMovieVolume = 0.2f
        )
        assertEquals(1.0f, scale, 0.001f)
    }

    @Test
    fun `when speaking with direct passthrough returns unity volume scale`() {
        val scale = PlayerTtsVolumeDuckingPolicy.resolveDuckingVolumeScale(
            isSpeaking = true,
            isDirectPassthroughActive = true,
            configuredMovieVolume = 0.2f
        )
        assertEquals(1.0f, scale, 0.001f)
    }

    @Test
    fun `when speaking without passthrough returns configured volume scale`() {
        val scale = PlayerTtsVolumeDuckingPolicy.resolveDuckingVolumeScale(
            isSpeaking = true,
            isDirectPassthroughActive = false,
            configuredMovieVolume = 0.35f
        )
        assertEquals(0.35f, scale, 0.001f)
    }

    @Test
    fun `zero percent movie volume fully mutes movie while speaking`() {
        val scale = PlayerTtsVolumeDuckingPolicy.resolveDuckingVolumeScale(
            isSpeaking = true,
            isDirectPassthroughActive = false,
            configuredMovieVolume = 0.0f
        )
        assertEquals(0.0f, scale, 0.001f)
    }

    @Test
    fun `clamps configured volume scale to safe boundaries`() {
        val lowScale = PlayerTtsVolumeDuckingPolicy.resolveDuckingVolumeScale(
            isSpeaking = true,
            isDirectPassthroughActive = false,
            configuredMovieVolume = -0.1f
        )
        assertEquals(PlayerTtsVolumeDuckingPolicy.MIN_DUCKING_VOLUME_SCALE, lowScale, 0.001f)

        val highScale = PlayerTtsVolumeDuckingPolicy.resolveDuckingVolumeScale(
            isSpeaking = true,
            isDirectPassthroughActive = false,
            configuredMovieVolume = 1.8f
        )
        assertEquals(PlayerTtsVolumeDuckingPolicy.MAX_DUCKING_VOLUME_SCALE, highScale, 0.001f)
    }

    @Test
    fun `changing movie volume while speaking re-emits a ducking request`() = runTest(UnconfinedTestDispatcher()) {
        val isSpeaking = MutableStateFlow(true)
        val movieVolume = MutableStateFlow(0.25f)
        val received = mutableListOf<Pair<Boolean, Float>>()
        val job = launch {
            PlayerTtsVolumeDuckingPolicy.duckingRequests(isSpeaking, movieVolume)
                .take(2)
                .toList(received)
        }

        // Speaking state stays true; only the user-adjusted movie volume changes.
        movieVolume.value = 0.5f
        job.join()

        assertEquals(listOf(true to 0.25f, true to 0.5f), received)
    }

    @Test
    fun `resolveExoPlayerVolumeScale prevents double ducking when pcm processor handles ducking`() {
        assertEquals(
            1.0f,
            PlayerTtsVolumeDuckingPolicy.resolveExoPlayerVolumeScale(
                duckingScale = 0.25f,
                isPcmProcessorDuckingActive = true
            ),
            0.001f
        )
        assertEquals(
            0.25f,
            PlayerTtsVolumeDuckingPolicy.resolveExoPlayerVolumeScale(
                duckingScale = 0.25f,
                isPcmProcessorDuckingActive = false
            ),
            0.001f
        )
    }
}
