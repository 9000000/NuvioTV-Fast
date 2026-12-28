package com.nuvio.tv.ui.screens.player

import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged

/**
 * Pure policy calculator for background movie audio ducking while subtitle TTS is speaking.
 *
 * Rules:
 * 1. When TTS is not speaking, volume scale is always 1.0f (no attenuation).
 * 2. When TTS is speaking and direct bitstream passthrough (IEC/optical) is active,
 *    software PCM ducking is bypassed (scale 1.0f) to avoid audio corruption or renderer crashes.
 * 3. When TTS is speaking and audio is decoded locally, the movie volume scale is clamped
 *    between [MIN_DUCKING_VOLUME_SCALE, MAX_DUCKING_VOLUME_SCALE].
 */
object PlayerTtsVolumeDuckingPolicy {
    const val DEFAULT_DUCKING_VOLUME_SCALE = 0.30f
    const val MIN_DUCKING_VOLUME_SCALE = 0.00f
    const val MAX_DUCKING_VOLUME_SCALE = 1.00f

    fun resolveDuckingVolumeScale(
        isSpeaking: Boolean,
        isDirectPassthroughActive: Boolean,
        configuredMovieVolume: Float
    ): Float {
        if (!isSpeaking) return 1.0f
        if (isDirectPassthroughActive) return 1.0f
        return configuredMovieVolume.coerceIn(MIN_DUCKING_VOLUME_SCALE, MAX_DUCKING_VOLUME_SCALE)
    }

    /**
     * Resolves the `ExoPlayer.volume` scale without double-ducking when
     * [TtsStereoDownmixAudioProcessor] is already applying in-pipeline PCM ducking.
     *
     * When the PCM processor is actively ducking samples, `ExoPlayer.volume` stays at `1.0f` so
     * a configured `0.25f` movie volume is not squared to `0.0625f` on HALs that honor
     * `AudioTrack.setVolume`. When the processor is inactive, `ExoPlayer.volume` receives
     * [duckingScale] as a fallback.
     */
    fun resolveExoPlayerVolumeScale(
        duckingScale: Float,
        isPcmProcessorDuckingActive: Boolean
    ): Float {
        if (isPcmProcessorDuckingActive) return MAX_DUCKING_VOLUME_SCALE
        return duckingScale.coerceIn(MIN_DUCKING_VOLUME_SCALE, MAX_DUCKING_VOLUME_SCALE)
    }

    /**
     * Emits (isSpeaking, movieVolume) whenever either input changes, so a movie volume adjusted
     * mid-speech is applied immediately instead of waiting for the next speaking transition.
     */
    fun duckingRequests(
        isSpeaking: Flow<Boolean>,
        movieVolume: Flow<Float>
    ): Flow<Pair<Boolean, Float>> =
        combine(isSpeaking, movieVolume.distinctUntilChanged(), ::Pair)
}
