package com.nuvio.tv.ui.screens.player

import android.content.Context
import android.os.Build
import android.os.Handler
import androidx.media3.common.C
import androidx.media3.common.Format
import androidx.media3.common.MimeTypes
import androidx.media3.common.util.Util
import androidx.media3.exoplayer.RendererCapabilities
import androidx.media3.exoplayer.audio.AudioRendererEventListener
import androidx.media3.exoplayer.audio.AudioSink
import androidx.media3.exoplayer.audio.MediaCodecAudioRenderer
import androidx.media3.exoplayer.mediacodec.MediaCodecAdapter
import androidx.media3.exoplayer.mediacodec.MediaCodecInfo
import androidx.media3.exoplayer.mediacodec.MediaCodecSelector
import androidx.media3.exoplayer.mediacodec.MediaCodecUtil

/**
 * Upstream MediaCodecAudioRenderer subclass that delegates PCM forcing to [audioSink] and exposes
 * a single optional [shouldDeferToExtensionDecoder] predicate so isolated audio decorators
 * (Surround policy, TTS 5.1 AC-3 mix) can route specific tracks to FFmpeg without embedding
 * feature-specific logic inside this renderer.
 */
internal class PlaybackSpeedAwareAudioRenderer(
    private val rendererContext: Context,
    codecAdapterFactory: MediaCodecAdapter.Factory,
    mediaCodecSelector: MediaCodecSelector,
    enableDecoderFallback: Boolean,
    eventHandler: Handler?,
    eventListener: AudioRendererEventListener?,
    private val audioSink: AudioSink,
    private val shouldForcePcmForFormat: (Format) -> Boolean,
    private val shouldDeferToExtensionDecoder: (Format) -> Boolean = { false }
) : MediaCodecAudioRenderer(
    rendererContext,
    codecAdapterFactory,
    mediaCodecSelector,
    enableDecoderFallback,
    eventHandler,
    eventListener,
    audioSink
) {

    override fun supportsFormat(mediaCodecSelector: MediaCodecSelector, format: Format): Int {
        if (!MimeTypes.isAudio(format.sampleMimeType)) {
            return RendererCapabilities.create(C.FORMAT_UNSUPPORTED_TYPE)
        }
        val formatHasDrm = format.cryptoType != C.CRYPTO_TYPE_NONE
        val supportsFormatDrm = supportsFormatDrm(format)
        if (shouldDeferToExtensionDecoder(format)) {
            return RendererCapabilities.create(C.FORMAT_UNSUPPORTED_SUBTYPE)
        }
        val forcePcm = shouldForcePcmForFormat(format)

        var audioOffloadSupport = AUDIO_OFFLOAD_NOT_SUPPORTED
        if (supportsFormatDrm && (!formatHasDrm || MediaCodecUtil.getDecryptOnlyDecoderInfo() != null)) {
            audioOffloadSupport = getRendererAudioOffloadSupport(format, forcePcm)
            if (!forcePcm && audioSink.supportsFormat(format)) {
                return RendererCapabilities.create(
                    C.FORMAT_HANDLED,
                    ADAPTIVE_NOT_SEAMLESS,
                    TUNNELING_SUPPORTED,
                    audioOffloadSupport
                )
            }
        }
        if (MimeTypes.AUDIO_RAW == format.sampleMimeType && !audioSink.supportsFormat(format)) {
            return RendererCapabilities.create(C.FORMAT_UNSUPPORTED_SUBTYPE)
        }
        if (!audioSink.supportsFormat(
                Util.getPcmFormat(C.ENCODING_PCM_16BIT, format.channelCount, format.sampleRate)
            )
        ) {
            return RendererCapabilities.create(C.FORMAT_UNSUPPORTED_SUBTYPE)
        }
        val decoderInfos = getDecoderInfos(mediaCodecSelector, format, false)
        if (decoderInfos.isEmpty()) {
            return RendererCapabilities.create(C.FORMAT_UNSUPPORTED_SUBTYPE)
        }
        if (!supportsFormatDrm) {
            return RendererCapabilities.create(C.FORMAT_UNSUPPORTED_DRM)
        }
        var decoderInfo = decoderInfos[0]
        var isFormatSupported = decoderInfo.isFormatSupported(format)
        var isPreferredDecoder = true
        if (!isFormatSupported) {
            for (i in 1 until decoderInfos.size) {
                val otherDecoderInfo = decoderInfos[i]
                if (otherDecoderInfo.isFormatSupported(format)) {
                    decoderInfo = otherDecoderInfo
                    isFormatSupported = true
                    isPreferredDecoder = false
                    break
                }
            }
        }
        val formatSupport = if (isFormatSupported) C.FORMAT_HANDLED else C.FORMAT_EXCEEDS_CAPABILITIES
        val adaptiveSupport =
            if (isFormatSupported && decoderInfo.isSeamlessAdaptationSupported(format)) ADAPTIVE_SEAMLESS
            else ADAPTIVE_NOT_SEAMLESS
        val hardwareAccelerationSupport =
            if (decoderInfo.hardwareAccelerated) HARDWARE_ACCELERATION_SUPPORTED
            else HARDWARE_ACCELERATION_NOT_SUPPORTED
        val decoderSupport = if (isPreferredDecoder) DECODER_SUPPORT_PRIMARY else DECODER_SUPPORT_FALLBACK
        return RendererCapabilities.create(
            formatSupport,
            adaptiveSupport,
            TUNNELING_SUPPORTED,
            hardwareAccelerationSupport,
            decoderSupport,
            audioOffloadSupport
        )
    }

    override fun getDecoderInfos(
        mediaCodecSelector: MediaCodecSelector,
        format: Format,
        requiresSecureDecoder: Boolean
    ): List<MediaCodecInfo> {
        if (shouldDeferToExtensionDecoder(format)) {
            return emptyList()
        }
        val decoderInfos = if (!shouldForcePcmForFormat(format) && audioSink.supportsFormat(format)) {
            MediaCodecUtil.getDecryptOnlyDecoderInfo()?.let(::listOf)
                ?: MediaCodecUtil.getDecoderInfosSoftMatch(
                    mediaCodecSelector,
                    format,
                    requiresSecureDecoder,
                    false
                )
        } else {
            MediaCodecUtil.getDecoderInfosSoftMatch(
                mediaCodecSelector,
                format,
                requiresSecureDecoder,
                false
            )
        }
        return MediaCodecUtil.getDecoderInfosSortedByFormatSupport(decoderInfos, format)
    }

    override fun getCodecNeedsEosPropagation(): Boolean {
        return super.getCodecNeedsEosPropagation() ||
            needsAmazonAc3EosWorkaround(
                Build.VERSION.SDK_INT,
                Build.MANUFACTURER,
                Build.MODEL,
                codecInfo?.name
            )
    }

    override fun onDisabled() {
        // A kept decoder would stop shouldUseBypass() being asked again on the next enable.
        releaseCodec()
        super.onDisabled()
    }

    override fun shouldUseBypass(format: Format): Boolean {
        if (shouldForcePcmForFormat(format)) {
            return false
        }
        return super.shouldUseBypass(format)
    }

    private fun getRendererAudioOffloadSupport(format: Format, forcePcm: Boolean): Int {
        if (forcePcm) {
            return AUDIO_OFFLOAD_NOT_SUPPORTED
        }
        val audioSinkOffloadSupport = audioSink.getFormatOffloadSupport(format)
        if (!audioSinkOffloadSupport.isFormatSupported) {
            return AUDIO_OFFLOAD_NOT_SUPPORTED
        }
        var audioOffloadSupport = AUDIO_OFFLOAD_SUPPORTED
        if (audioSinkOffloadSupport.isGaplessSupported) {
            audioOffloadSupport = audioOffloadSupport or AUDIO_OFFLOAD_GAPLESS_SUPPORTED
        }
        if (audioSinkOffloadSupport.isSpeedChangeSupported) {
            audioOffloadSupport = audioOffloadSupport or AUDIO_OFFLOAD_SPEED_CHANGE_SUPPORTED
        }
        return audioOffloadSupport
    }

    companion object {
        // The Dolby AC-3 decoder on Fire TV with Android 10 or older can freeze when it is sent end of stream.
        fun needsAmazonAc3EosWorkaround(
            sdkInt: Int,
            manufacturer: String?,
            model: String?,
            codecName: String?
        ): Boolean {
            return sdkInt <= 29 &&
                manufacturer == "Amazon" &&
                model?.startsWith("AFT") == true &&
                codecName == "OMX.dolby.ac3.decoder"
        }
    }
}
