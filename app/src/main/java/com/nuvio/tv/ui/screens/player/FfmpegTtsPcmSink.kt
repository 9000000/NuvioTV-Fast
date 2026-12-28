package com.nuvio.tv.ui.screens.player

import androidx.media3.decoder.ffmpeg.FfmpegAudioRenderer
import com.nuvio.tv.core.tts.TtsPcmSink

/**
 * Direct zero-reflection bridge into [FfmpegAudioRenderer]'s native 5.1 AC-3 TTS mixer methods.
 *
 * Calls the typed methods directly with zero varargs/boxing allocations on the hot PCM streaming
 * path, while still degrading gracefully to `false`/no-op if an older prebuilt FFmpeg AAR without
 * TTS mix hooks is ever loaded (latched once on [LinkageError]).
 */
internal object FfmpegTtsAc3Bridge {

    @Volatile
    private var directMethodsUnavailable: Boolean = false

    fun isSupported(renderer: FfmpegAudioRenderer?): Boolean {
        if (renderer == null || directMethodsUnavailable) return false
        return try {
            renderer.isTtsAc3MixActive()
            true
        } catch (_: LinkageError) {
            directMethodsUnavailable = true
            false
        } catch (_: Throwable) {
            false
        }
    }

    fun setTtsMixConfig(
        renderer: FfmpegAudioRenderer?,
        enabled: Boolean,
        voiceGain: Float,
        centerDuckGain: Float,
        surroundDuckGain: Float,
    ): Boolean {
        if (renderer == null || directMethodsUnavailable) return false
        return try {
            renderer.setTtsMixConfig(enabled, voiceGain, centerDuckGain, surroundDuckGain)
            true
        } catch (_: LinkageError) {
            directMethodsUnavailable = true
            false
        } catch (_: Throwable) {
            false
        }
    }

    fun pushTtsPcm(
        renderer: FfmpegAudioRenderer?,
        pcmData: ByteArray,
        offsetBytes: Int,
        lengthBytes: Int,
        sampleRate: Int,
        channelCount: Int,
        isFloat: Boolean,
    ) {
        if (renderer == null || directMethodsUnavailable) return
        try {
            renderer.pushTtsPcm(
                pcmData,
                offsetBytes,
                lengthBytes,
                sampleRate,
                channelCount,
                isFloat,
            )
        } catch (_: LinkageError) {
            directMethodsUnavailable = true
        } catch (_: Throwable) {
            // Best-effort PCM delivery; never crash TTS worker thread.
        }
    }

    fun clearTtsPcm(renderer: FfmpegAudioRenderer?) {
        if (renderer == null || directMethodsUnavailable) return
        try {
            renderer.clearTtsPcm()
        } catch (_: LinkageError) {
            directMethodsUnavailable = true
        } catch (_: Throwable) {
            // Ignore
        }
    }

    fun getTtsBufferedMs(renderer: FfmpegAudioRenderer?): Int {
        if (renderer == null || directMethodsUnavailable) return 0
        return try {
            renderer.getTtsBufferedMs()
        } catch (_: LinkageError) {
            directMethodsUnavailable = true
            0
        } catch (_: Throwable) {
            0
        }
    }

    fun isTtsAc3MixActive(renderer: FfmpegAudioRenderer?): Boolean {
        if (renderer == null || directMethodsUnavailable) return false
        return try {
            renderer.isTtsAc3MixActive()
        } catch (_: LinkageError) {
            directMethodsUnavailable = true
            false
        } catch (_: Throwable) {
            false
        }
    }
}

/**
 * [TtsPcmSink] implementation forwarding synthesized TTS PCM chunks into the live
 * [FfmpegAudioRenderer] 5.1 AC-3 transcode pipeline.
 */
internal class FfmpegTtsPcmSink(
    private val rendererProvider: () -> FfmpegAudioRenderer?,
) : TtsPcmSink {

    override fun isReadyForPcm(): Boolean {
        return FfmpegTtsAc3Bridge.isTtsAc3MixActive(rendererProvider())
    }

    override fun pushPcm(
        pcmData: ByteArray,
        offsetBytes: Int,
        lengthBytes: Int,
        sampleRate: Int,
        channelCount: Int,
        isFloat: Boolean,
    ) {
        FfmpegTtsAc3Bridge.pushTtsPcm(
            renderer = rendererProvider(),
            pcmData = pcmData,
            offsetBytes = offsetBytes,
            lengthBytes = lengthBytes,
            sampleRate = sampleRate,
            channelCount = channelCount,
            isFloat = isFloat,
        )
    }

    override fun clear() {
        FfmpegTtsAc3Bridge.clearTtsPcm(rendererProvider())
    }

    override fun getBufferedDurationMs(): Long {
        return FfmpegTtsAc3Bridge.getTtsBufferedMs(rendererProvider()).toLong().coerceAtLeast(0L)
    }
}
