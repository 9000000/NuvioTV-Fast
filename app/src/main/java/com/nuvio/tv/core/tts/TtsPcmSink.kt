package com.nuvio.tv.core.tts

/**
 * Receiver for raw PCM chunks synthesized by [GoogleOfflineTtsEngine] when routing subtitle
 * narration directly into the native 5.1 AC-3 realtime mixer instead of Android AudioFlinger.
 */
interface TtsPcmSink {
    /** Returns true when the underlying 5.1 AC-3 native pipeline is actively accepting TTS PCM. */
    fun isReadyForPcm(): Boolean

    /** Pushes a chunk of interleaved PCM samples (16-bit signed LE or 32-bit float LE). */
    fun pushPcm(
        pcmData: ByteArray,
        offsetBytes: Int,
        lengthBytes: Int,
        sampleRate: Int,
        channelCount: Int,
        isFloat: Boolean,
    )

    /** Immediately drops any queued/unplayed TTS PCM samples (called on seek, stop, track change). */
    fun clear()

    /** Estimated milliseconds of unplayed TTS audio currently buffered in the native ring buffer. */
    fun getBufferedDurationMs(): Long
}
