package com.nuvio.tv.ui.screens.player

import androidx.media3.decoder.ffmpeg.FfmpegAudioRenderer
import com.nuvio.tv.core.tts.TtsPcmSink
import java.lang.reflect.Method

/**
 * Reflection-safe bridge into [FfmpegAudioRenderer]'s native 5.1 AC-3 TTS mixer methods.
 *
 * Caching the reflected [Method] handles avoids per-chunk lookup overhead while gracefully
 * degrading to `false`/no-op if an older prebuilt FFmpeg AAR without TTS mix hooks is loaded.
 */
internal object FfmpegTtsAc3Bridge {

    private data class Handles(
        val setTtsMixConfig: Method?,
        val pushTtsPcm: Method?,
        val clearTtsPcm: Method?,
        val getTtsBufferedMs: Method?,
        val isTtsAc3MixActive: Method?,
    ) {
        val supported: Boolean
            get() = setTtsMixConfig != null &&
                pushTtsPcm != null &&
                clearTtsPcm != null &&
                getTtsBufferedMs != null &&
                isTtsAc3MixActive != null
    }

    @Volatile
    private var cachedClass: Class<*>? = null

    @Volatile
    private var cachedHandles: Handles? = null

    private fun resolve(renderer: FfmpegAudioRenderer): Handles {
        val clazz = renderer.javaClass
        val existing = cachedHandles
        if (existing != null && cachedClass == clazz) {
            return existing
        }
        val handles = Handles(
            setTtsMixConfig = runCatching {
                clazz.getMethod(
                    "setTtsMixConfig",
                    Boolean::class.javaPrimitiveType,
                    Float::class.javaPrimitiveType,
                    Float::class.javaPrimitiveType,
                    Float::class.javaPrimitiveType,
                )
            }.getOrNull(),
            pushTtsPcm = runCatching {
                clazz.getMethod(
                    "pushTtsPcm",
                    ByteArray::class.java,
                    Int::class.javaPrimitiveType,
                    Int::class.javaPrimitiveType,
                    Int::class.javaPrimitiveType,
                    Int::class.javaPrimitiveType,
                    Boolean::class.javaPrimitiveType,
                )
            }.getOrNull(),
            clearTtsPcm = runCatching {
                clazz.getMethod("clearTtsPcm")
            }.getOrNull(),
            getTtsBufferedMs = runCatching {
                clazz.getMethod("getTtsBufferedMs")
            }.getOrNull(),
            isTtsAc3MixActive = runCatching {
                clazz.getMethod("isTtsAc3MixActive")
            }.getOrNull(),
        )
        cachedClass = clazz
        cachedHandles = handles
        return handles
    }

    fun isSupported(renderer: FfmpegAudioRenderer?): Boolean {
        if (renderer == null) return false
        return resolve(renderer).supported
    }

    fun setTtsMixConfig(
        renderer: FfmpegAudioRenderer?,
        enabled: Boolean,
        voiceGain: Float,
        centerDuckGain: Float,
        surroundDuckGain: Float,
    ): Boolean {
        if (renderer == null) return false
        val method = resolve(renderer).setTtsMixConfig ?: return false
        return runCatching {
            method.invoke(renderer, enabled, voiceGain, centerDuckGain, surroundDuckGain)
            true
        }.getOrDefault(false)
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
        if (renderer == null) return
        val method = resolve(renderer).pushTtsPcm ?: return
        runCatching {
            method.invoke(
                renderer,
                pcmData,
                offsetBytes,
                lengthBytes,
                sampleRate,
                channelCount,
                isFloat,
            )
        }
    }

    fun clearTtsPcm(renderer: FfmpegAudioRenderer?) {
        if (renderer == null) return
        val method = resolve(renderer).clearTtsPcm ?: return
        runCatching { method.invoke(renderer) }
    }

    fun getTtsBufferedMs(renderer: FfmpegAudioRenderer?): Int {
        if (renderer == null) return 0
        val method = resolve(renderer).getTtsBufferedMs ?: return 0
        return runCatching { (method.invoke(renderer) as? Int) ?: 0 }.getOrDefault(0)
    }

    fun isTtsAc3MixActive(renderer: FfmpegAudioRenderer?): Boolean {
        if (renderer == null) return false
        val method = resolve(renderer).isTtsAc3MixActive ?: return false
        return runCatching { (method.invoke(renderer) as? Boolean) == true }.getOrDefault(false)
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
