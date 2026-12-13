package com.nuvio.tv.ui.screens.player

import android.media.AudioTrack
import android.os.SystemClock
import android.util.Log
import androidx.media3.common.C
import androidx.media3.common.Format
import androidx.media3.common.MimeTypes
import androidx.media3.common.PlaybackParameters
import androidx.media3.exoplayer.audio.AudioOffloadSupport
import androidx.media3.exoplayer.audio.AudioSink
import androidx.media3.exoplayer.audio.DefaultAudioSink
import androidx.media3.exoplayer.audio.ForwardingAudioSink
import androidx.media3.extractor.Ac3Util
import com.nuvio.tv.core.player.AudioPassthroughPolicy
import com.nuvio.tv.ui.screens.player.iec.IecPassthroughAudioSink
import java.nio.ByteBuffer

/**
 * Isolated decorator for the fork's surround/IEC/passthrough features:
 * - [AudioPassthroughPolicy] per-codec passthrough gating (Auto / Manual Surround)
 * - IEC 61937 HBR passthrough awareness and TrueHD forward sync-anchor recovery
 * - Passthrough water-level pacer and [PlaybackAudioSinkMonitor] telemetry
 * - Tunnel audio class tracking for [PlayerTunnelAvSyncPolicy]
 *
 * Wraps the upstream [PlaybackSpeedAwareAudioSink] without modifying its core speed/Bluetooth logic.
 */
internal class SurroundIecAudioSinkDecorator(
    private val upstreamSink: PlaybackSpeedAwareAudioSink,
    private val iecSink: IecPassthroughAudioSink? = null,
    passthroughPolicy: AudioPassthroughPolicy = AudioPassthroughPolicy.ALLOW_ALL,
    private val onDiagnosticEvent: ((String) -> Unit)? = null,
    // Claims AC-3 up to 5.1 whatever the platform reports, for Force AC-3 and for
    // denied formats that are transcoded.
    private val forceAc3Support: Boolean = false,
    // Test harness: refuses the first passthrough buffer of this MIME as a failed open.
    private val faultInjectRejectMime: String? = null,
    reducedStartThresholdFrames: Int = 0,
    platformSink: DefaultAudioSink? = null,
    // Encodings the platform sink was pinned to when built; null when it follows the output live.
    val pinnedOutputEncodings: Set<Int>? = null
) : ForwardingAudioSink(upstreamSink) {

    @Volatile
    private var passthroughPolicy: AudioPassthroughPolicy = passthroughPolicy

    @Volatile
    private var ac3TranscodeMimes: Set<String> = emptySet()

    @Volatile
    private var currentInputFormat: Format? = null

    val activeInputFormat: Format?
        get() = currentInputFormat

    @Volatile
    var currentTunnelAudioClass: String? = null
        private set

    @Volatile
    private var listener: AudioSink.Listener? = null

    private val passthroughPacer = PassthroughWaterLevelPacer(onDiagnosticEvent)
    private val monitor = PlaybackAudioSinkMonitor(platformSink, iecSink, reducedStartThresholdFrames)

    @Volatile
    private var isCurrentlyPassthrough: Boolean = false

    private var faultInjectFiredForCurrentConfig: Boolean = false

    private var forwardAnchorPending: Boolean = false
    private var forwardUnsyncedChunks: Int = 0
    private var forwardFirstPtsUs: Long = C.TIME_UNSET
    private var forwardLastEvaluatedPtsUs: Long = C.TIME_UNSET
    private var forwardForceResync: Boolean = false
    private var forwardArmedBy: String = "configure"

    fun setPassthroughPolicy(policy: AudioPassthroughPolicy): Boolean {
        if (policy == passthroughPolicy) return false
        passthroughPolicy = policy
        return true
    }

    fun setLowLatencyAc3Pacing(enabled: Boolean) {
        passthroughPacer.setLowLatencyAc3(enabled)
    }

    fun setAc3TranscodeMimes(mimeTypes: Set<String>) {
        ac3TranscodeMimes = mimeTypes
    }

    /** Surround AAC goes to the FFmpeg renderer, which sends it on as Dolby Digital 5.1. */
    fun isSurroundAacTranscodedToAc3(format: Format): Boolean =
        format.sampleMimeType == MimeTypes.AUDIO_AAC &&
            format.channelCount > 2 &&
            format.cryptoType == C.CRYPTO_TYPE_NONE &&
            format.initializationData.isNotEmpty() &&
            format.codecs?.contains("mp4a.40.42") != true &&
            MimeTypes.AUDIO_AAC in ac3TranscodeMimes

    fun shouldDeferToExtensionDecoder(format: Format): Boolean =
        isPolicyDeniedPassthrough(format) || isSurroundAacTranscodedToAc3(format)

    fun isPolicyDeniedPassthrough(format: Format): Boolean {
        return passthroughPolicy.deniesPassthrough(format.sampleMimeType)
    }

    fun isIecHbrActive(): Boolean = iecSink?.isIecActive == true

    fun isDirectPlaybackActive(): Boolean = isCurrentlyPassthrough

    fun setPlaybackActive(active: Boolean) = monitor.setPlaybackActive(active)

    fun audioClockJitter(): AudioClockJitter? = monitor.audioClockJitter()

    fun nativeAudioTrackUnderrunCount(): Int? = monitor.nativeAudioTrackUnderrunCount()

    fun sampleAudioRoute(): AudioRouteSnapshot? = monitor.sampleAudioRoute()

    fun platformOutputTimestamp(): AudioOutputTimestamp? = monitor.platformOutputTimestamp()

    fun demandsNonTunnelledVideo(format: Format): Boolean = iecSink?.claimsHbr(format) == true

    fun hbrDemandsNonTunnelledVideo(format: Format): Boolean =
        IecPassthroughAudioSink.isHbrPassthrough(format)

    fun supportsAc3DirectOutput(): Boolean {
        if (upstreamSink.isBluetoothForcePcm() || upstreamSink.isStartedWithForcedPcm) return false
        if (forceAc3Support) return true
        val probe = Format.Builder()
            .setSampleMimeType(MimeTypes.AUDIO_AC3)
            .setChannelCount(6)
            .setSampleRate(48000)
            .build()
        if (isPolicyDeniedPassthrough(probe)) return false
        // DefaultAudioSink asserts it is only queried on the playback thread. This method is
        // also called from main (track-change callbacks), so fall back to the last known answer.
        return try {
            (super.getFormatSupport(probe) == AudioSink.SINK_FORMAT_SUPPORTED_DIRECTLY)
                .also { lastAc3DirectSupport = it }
        } catch (_: IllegalStateException) {
            lastAc3DirectSupport
        }
    }

    @Volatile
    private var lastAc3DirectSupport: Boolean = false

    fun shouldForcePcmForFormat(format: Format): Boolean {
        if (upstreamSink.shouldForcePcmForFormat(format)) return true
        return isEncodedPassthroughCandidate(format) && isPolicyDeniedPassthrough(format)
    }

    fun tunnelAudioClass(format: Format): String {
        val mime = format.sampleMimeType ?: return PlaybackSpeedAwareAudioSink.TUNNEL_AUDIO_CLASS_PCM
        if (mime == MimeTypes.AUDIO_RAW) return PlaybackSpeedAwareAudioSink.TUNNEL_AUDIO_CLASS_PCM
        return if (getFormatSupport(format) == AudioSink.SINK_FORMAT_SUPPORTED_DIRECTLY) {
            mime
        } else {
            PlaybackSpeedAwareAudioSink.TUNNEL_AUDIO_CLASS_PCM
        }
    }

    fun notifyAudioProcessingRequirementChanged() {
        listener?.onAudioCapabilitiesChanged() ?: upstreamSink.notifyAudioProcessingRequirementChanged()
    }

    override fun setListener(listener: AudioSink.Listener) {
        this.listener = listener
        super.setListener(listener)
    }

    override fun configure(inputFormat: Format, specifiedBufferSize: Int, outputChannels: IntArray?) {
        currentInputFormat = inputFormat
        passthroughPacer.onFormat(inputFormat, nowMs())
        currentTunnelAudioClass = tunnelAudioClass(inputFormat)
        isCurrentlyPassthrough =
            isEncodedPassthroughCandidate(inputFormat) && !shouldForcePcmForFormat(inputFormat)
        faultInjectFiredForCurrentConfig = false
        monitor.onTrackReset()
        super.configure(inputFormat, specifiedBufferSize, outputChannels)
        passthroughPacer.setIecPacked(iecSink?.isIecActive == true)
        armForwardAnchor(armedBy = "configure")
    }

    override fun play() {
        passthroughPacer.onPlay(nowMs())
        super.play()
    }

    override fun pause() {
        passthroughPacer.onPause(nowMs())
        super.pause()
    }

    override fun flush() {
        passthroughPacer.onTimelineReset(nowMs())
        monitor.onTrackReset()
        super.flush()
        armForwardAnchor(armedBy = "flush")
    }

    override fun reset() {
        passthroughPacer.onReset()
        super.reset()
    }

    override fun playToEndOfStream() {
        val iecWasActive = iecSink?.isIecActive == true
        super.playToEndOfStream()
        noteIecFallbackIfFlipped(iecWasActive)
    }

    override fun handleDiscontinuity() {
        passthroughPacer.onTimelineReset(nowMs())
        super.handleDiscontinuity()
    }

    override fun handleBuffer(
        buffer: ByteBuffer,
        presentationTimeUs: Long,
        encodedAccessUnitCount: Int
    ): Boolean {
        if (isCurrentlyPassthrough) {
            monitor.maybeApplyStartThreshold()
            maybeInjectOpenFailure()
        }
        if (forwardAnchorPending && presentationTimeUs != forwardLastEvaluatedPtsUs) {
            forwardLastEvaluatedPtsUs = presentationTimeUs
            evaluateForwardAnchor(buffer, presentationTimeUs)
        }
        val speed = upstreamSink.currentPlaybackSpeed
        val passthrough = passthroughPacer.appliesTo(currentInputFormat)
        if (passthrough &&
            !passthroughPacer.shouldAcceptBuffer(presentationTimeUs, nowMs(), speed)
        ) {
            return false
        }
        val encodedBytes = if (currentInputFormat?.sampleMimeType != MimeTypes.AUDIO_RAW) {
            buffer.remaining()
        } else {
            0
        }
        val iecWasActive = iecSink?.isIecActive == true
        val handled = super.handleBuffer(buffer, presentationTimeUs, encodedAccessUnitCount)
        noteIecFallbackIfFlipped(iecWasActive)
        if (handled && passthrough) {
            passthroughPacer.onBufferAccepted(presentationTimeUs)
        }
        if (handled && encodedBytes > 0) {
            PlayerAudioBitrateMeter.record(encodedBytes, presentationTimeUs)
        }
        return handled
    }

    override fun getCurrentPositionUs(sourceEnded: Boolean): Long {
        val speed = upstreamSink.currentPlaybackSpeed
        val sinkPositionUs = super.getCurrentPositionUs(sourceEnded)
        monitor.onPositionRead(sinkPositionUs, speed)
        if (!passthroughPacer.appliesTo(currentInputFormat)) {
            return sinkPositionUs
        }
        return passthroughPacer.clampPositionUs(sinkPositionUs, nowMs(), speed)
    }

    override fun setPlaybackParameters(playbackParameters: PlaybackParameters) {
        super.setPlaybackParameters(playbackParameters)
        currentInputFormat?.let { currentTunnelAudioClass = tunnelAudioClass(it) }
    }

    override fun supportsFormat(format: Format): Boolean =
        getFormatSupport(format) != AudioSink.SINK_FORMAT_UNSUPPORTED

    override fun getFormatSupport(format: Format): Int {
        if (isEncodedPassthroughCandidate(format) && isPolicyDeniedPassthrough(format)) {
            return AudioSink.SINK_FORMAT_UNSUPPORTED
        }
        val support = super.getFormatSupport(format)
        if (forceAc3Support &&
            !upstreamSink.shouldForcePcmForFormat(format) &&
            support == AudioSink.SINK_FORMAT_UNSUPPORTED &&
            format.sampleMimeType == MimeTypes.AUDIO_AC3 &&
            format.channelCount <= 6
        ) {
            return AudioSink.SINK_FORMAT_SUPPORTED_DIRECTLY
        }
        return support
    }

    override fun getFormatOffloadSupport(format: Format): AudioOffloadSupport {
        if (isEncodedPassthroughCandidate(format) && isPolicyDeniedPassthrough(format)) {
            return AudioOffloadSupport.DEFAULT_UNSUPPORTED
        }
        return super.getFormatOffloadSupport(format)
    }

    private fun isEncodedPassthroughCandidate(format: Format): Boolean {
        return PassthroughWaterLevelPacer.isPassthroughMime(format.sampleMimeType) ||
            PlaybackSpeedAwareAudioSink.isEncodedPassthroughCandidate(format)
    }

    private fun nowMs(): Long = SystemClock.elapsedRealtime()

    private fun maybeInjectOpenFailure() {
        val rejectMime = faultInjectRejectMime ?: return
        val format = currentInputFormat ?: return
        if (faultInjectFiredForCurrentConfig || format.sampleMimeType != rejectMime) return
        faultInjectFiredForCurrentConfig = true
        Log.w(TAG, "FAULT_INJECT: refusing passthrough AudioTrack for $rejectMime (simulated HAL rejection)")
        throw AudioSink.InitializationException(
            "AudioTrack init failed ${AudioTrack.STATE_UNINITIALIZED} fault-injected $rejectMime",
            AudioTrack.STATE_UNINITIALIZED,
            format,
            true,
            null
        )
    }

    private fun noteIecFallbackIfFlipped(iecWasActive: Boolean) {
        if (iecWasActive && iecSink?.isIecActive == false) {
            passthroughPacer.setIecPacked(false)
            armForwardAnchor(armedBy = "fallback", forceResync = true)
        }
    }

    private fun armForwardAnchor(armedBy: String, forceResync: Boolean = false) {
        forwardAnchorPending =
            currentInputFormat?.sampleMimeType == MimeTypes.AUDIO_TRUEHD &&
                iecSink?.isIecActive != true
        forwardUnsyncedChunks = 0
        forwardFirstPtsUs = C.TIME_UNSET
        forwardLastEvaluatedPtsUs = C.TIME_UNSET
        forwardForceResync = forwardAnchorPending && forceResync
        forwardArmedBy = armedBy
    }

    private fun evaluateForwardAnchor(buffer: ByteBuffer, presentationTimeUs: Long) {
        if (presentationTimeUs == C.TIME_UNSET) return
        if (forwardFirstPtsUs == C.TIME_UNSET) forwardFirstPtsUs = presentationTimeUs
        if (Ac3Util.findTrueHdSyncframeOffset(buffer) == C.INDEX_UNSET) {
            forwardUnsyncedChunks++
            return
        }
        val deltaUs = presentationTimeUs - forwardFirstPtsUs
        val resynced = forwardUnsyncedChunks > 0 || forwardForceResync
        if (resynced) {
            handleDiscontinuity()
        }
        val line = "forward_anchor mime=true-hd droppedChunks=$forwardUnsyncedChunks " +
            "deltaUs=$deltaUs resynced=$resynced armedBy=$forwardArmedBy"
        onDiagnosticEvent?.invoke(line)
        Log.i(TAG, line)
        forwardAnchorPending = false
        forwardForceResync = false
    }

    companion object {
        private const val TAG = "SurroundIecSink"
    }
}
