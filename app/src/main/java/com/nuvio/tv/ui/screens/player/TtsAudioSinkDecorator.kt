package com.nuvio.tv.ui.screens.player

import android.util.Log
import androidx.media3.common.Format
import androidx.media3.common.MimeTypes
import androidx.media3.common.PlaybackParameters
import androidx.media3.decoder.ffmpeg.FfmpegLibrary
import androidx.media3.exoplayer.audio.AudioOffloadSupport
import androidx.media3.exoplayer.audio.AudioSink
import androidx.media3.exoplayer.audio.ForwardingAudioSink
import java.nio.ByteBuffer

/**
 * Isolated outermost [AudioSink] decorator for Offline Subtitle TTS audio modes:
 * - TTS 2.0 Auto-Stereo PCM downmix ([ttsForceStereoPcm])
 * - TTS 5.1 AC-3 realtime Center-channel mix ([ttsAc3MixMode])
 * - In-place PCM sink reconfiguration when [TtsStereoDownmixAudioProcessor] toggles
 *
 * Zero-impact guarantee: when both [ttsForceStereoPcm] and [ttsAc3MixMode] are false (and no
 * in-place PCM reconfigure is pending), every method delegates transparently to [delegate]
 * without altering upstream speed, Bluetooth, or Surround/IEC passthrough behavior.
 */
internal class TtsAudioSinkDecorator(
    private val delegate: AudioSink,
    private val upstreamSpeedSink: PlaybackSpeedAwareAudioSink,
    private val surroundSink: SurroundIecAudioSinkDecorator? = null,
    forcePcmForTts: Boolean = false,
    ttsAc3MixMode: Boolean = false
) : ForwardingAudioSink(delegate) {

    @Volatile
    private var ttsForceStereoPcm: Boolean = forcePcmForTts

    @Volatile
    private var ttsAc3MixMode: Boolean = ttsAc3MixMode

    init {
        surroundSink?.setLowLatencyAc3Pacing(this.ttsAc3MixMode)
    }

    @Volatile
    private var listener: AudioSink.Listener? = null

    @Volatile
    private var sinkPlaying: Boolean = false

    @Volatile
    private var pendingPcmReconfigure: Boolean = false

    @Volatile
    private var isCurrentlyPassthrough: Boolean = false

    private var lastConfiguredInputFormat: Format? = null
    private var lastConfiguredBufferSize: Int = 0
    private var lastConfiguredOutputChannels: IntArray? = null

    fun setTtsForceStereoPcm(enabled: Boolean): Boolean {
        val changed = ttsForceStereoPcm != enabled
        ttsForceStereoPcm = enabled
        return changed
    }

    fun isTtsForceStereoPcm(): Boolean = ttsForceStereoPcm

    fun setTtsAc3MixMode(enabled: Boolean): Boolean {
        val changed = ttsAc3MixMode != enabled
        ttsAc3MixMode = enabled
        surroundSink?.setLowLatencyAc3Pacing(enabled)
        return changed
    }

    fun isTtsAc3MixMode(): Boolean = ttsAc3MixMode

    fun isDirectPlaybackActive(): Boolean {
        if (ttsForceStereoPcm) return false
        if (lastConfiguredInputFormat?.sampleMimeType == MimeTypes.AUDIO_RAW) return false
        return surroundSink?.isDirectPlaybackActive() ?: isCurrentlyPassthrough
    }

    fun supportsAc3DirectOutput(): Boolean {
        if (surroundSink != null) {
            return surroundSink.supportsAc3DirectOutput()
        }
        if (upstreamSpeedSink.isBluetoothForcePcm() || upstreamSpeedSink.isStartedWithForcedPcm) {
            return false
        }
        val probe = Format.Builder()
            .setSampleMimeType(MimeTypes.AUDIO_AC3)
            .setChannelCount(6)
            .setSampleRate(48000)
            .build()
        // DefaultAudioSink asserts playback-thread access; this is also called from main.
        return try {
            (super.getFormatSupport(probe) == AudioSink.SINK_FORMAT_SUPPORTED_DIRECTLY)
                .also { lastAc3DirectSupport = it }
        } catch (_: IllegalStateException) {
            lastAc3DirectSupport
        }
    }

    @Volatile
    private var lastAc3DirectSupport: Boolean = false

    /**
     * When TTS 5.1 AC-3 Mix is active, route multichannel compressed tracks (including native AC-3)
     * away from MediaCodecAudioRenderer so FfmpegAudioRenderer decodes, mixes TTS into Center, and
     * re-encodes to AC-3 5.1. Returns false immediately when TTS AC-3 mix is off.
     */
    fun shouldRouteToFfmpegForTtsAc3Mix(format: Format): Boolean {
        if (!ttsAc3MixMode ||
            ttsForceStereoPcm ||
            upstreamSpeedSink.isBluetoothForcePcm() ||
            upstreamSpeedSink.currentPlaybackSpeed != 1f
        ) {
            return false
        }
        val mime = format.sampleMimeType ?: return false
        if (mime == MimeTypes.AUDIO_RAW) return false
        if (format.channelCount in 1..2) return false
        if (!supportsAc3DirectOutput()) return false
        return runCatching { FfmpegLibrary.isAvailable() && FfmpegLibrary.supportsFormat(mime) }
            .getOrDefault(false)
    }

    fun isSurroundPolicyDeniedPassthrough(format: Format): Boolean {
        if (ttsForceStereoPcm) {
            return surroundSink?.isPolicyDeniedPassthrough(format) == true
        }
        return surroundSink?.shouldDeferToExtensionDecoder(format) == true
    }

    fun shouldForcePcmForFormat(format: Format): Boolean {
        if (ttsForceStereoPcm && PlaybackSpeedAwareAudioSink.isEncodedPassthroughCandidate(format)) {
            return true
        }
        return surroundSink?.shouldForcePcmForFormat(format)
            ?: upstreamSpeedSink.shouldForcePcmForFormat(format)
    }

    /**
     * Marks an already-configured multichannel PCM sink for in-place reconfiguration on the next
     * audio buffer, so [TtsStereoDownmixAudioProcessor] toggles take effect on non-passthrough
     * 5.1/7.1 tracks without restarting video playback.
     */
    fun requestPcmReconfigureForAudioProcessorChange() {
        pendingPcmReconfigure = true
    }

    fun notifyAudioProcessingRequirementChanged() {
        listener?.onAudioCapabilitiesChanged()
            ?: surroundSink?.notifyAudioProcessingRequirementChanged()
            ?: upstreamSpeedSink.notifyAudioProcessingRequirementChanged()
    }

    override fun setListener(listener: AudioSink.Listener) {
        this.listener = listener
        super.setListener(listener)
    }

    override fun configure(inputFormat: Format, specifiedBufferSize: Int, outputChannels: IntArray?) {
        lastConfiguredInputFormat = inputFormat
        lastConfiguredBufferSize = specifiedBufferSize
        lastConfiguredOutputChannels = outputChannels?.copyOf()
        pendingPcmReconfigure = false
        isCurrentlyPassthrough =
            PlaybackSpeedAwareAudioSink.isEncodedPassthroughCandidate(inputFormat) &&
                !shouldForcePcmForFormat(inputFormat)
        super.configure(inputFormat, specifiedBufferSize, outputChannels)
    }

    override fun play() {
        sinkPlaying = true
        super.play()
    }

    override fun pause() {
        sinkPlaying = false
        super.pause()
    }

    override fun reset() {
        sinkPlaying = false
        pendingPcmReconfigure = false
        lastConfiguredInputFormat = null
        lastConfiguredOutputChannels = null
        super.reset()
    }

    override fun handleBuffer(
        buffer: ByteBuffer,
        presentationTimeUs: Long,
        encodedAccessUnitCount: Int
    ): Boolean {
        if (pendingPcmReconfigure) {
            pendingPcmReconfigure = false
            val fmt = lastConfiguredInputFormat
            if (fmt != null &&
                !isDirectPlaybackActive() &&
                fmt.sampleMimeType == MimeTypes.AUDIO_RAW
            ) {
                runCatching {
                    super.flush()
                    super.configure(fmt, lastConfiguredBufferSize, lastConfiguredOutputChannels)
                    if (sinkPlaying) {
                        super.play()
                    }
                }.onFailure {
                    Log.w(TAG, "Failed to reconfigure PCM AudioSink in place for TTS stereo toggle: ${it.message}")
                }
            }
        }
        return super.handleBuffer(buffer, presentationTimeUs, encodedAccessUnitCount)
    }

    override fun setPlaybackParameters(playbackParameters: PlaybackParameters) {
        val previousSpeed = upstreamSpeedSink.currentPlaybackSpeed
        super.setPlaybackParameters(playbackParameters)
        val newSpeed = upstreamSpeedSink.currentPlaybackSpeed
        if (ttsAc3MixMode && ((previousSpeed == 1f) != (newSpeed == 1f))) {
            listener?.onAudioCapabilitiesChanged()
        }
    }

    override fun supportsFormat(format: Format): Boolean =
        getFormatSupport(format) != AudioSink.SINK_FORMAT_UNSUPPORTED

    override fun getFormatSupport(format: Format): Int {
        if (ttsForceStereoPcm && PlaybackSpeedAwareAudioSink.isEncodedPassthroughCandidate(format)) {
            return AudioSink.SINK_FORMAT_UNSUPPORTED
        }
        return super.getFormatSupport(format)
    }

    override fun getFormatOffloadSupport(format: Format): AudioOffloadSupport {
        if (ttsForceStereoPcm && PlaybackSpeedAwareAudioSink.isEncodedPassthroughCandidate(format)) {
            return AudioOffloadSupport.DEFAULT_UNSUPPORTED
        }
        return super.getFormatOffloadSupport(format)
    }

    companion object {
        private const val TAG = "TtsAudioSink"
    }
}
