package com.nuvio.tv.ui.screens.player

import androidx.media3.common.C
import androidx.media3.common.Format
import androidx.media3.common.MimeTypes
import androidx.media3.common.PlaybackParameters
import androidx.media3.common.Player
import androidx.media3.exoplayer.audio.AudioOffloadSupport
import androidx.media3.exoplayer.audio.AudioSink
import com.nuvio.tv.core.player.AudioPassthroughPolicy
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.nio.ByteBuffer

class PlaybackSpeedAwareAudioSinkHbrTunnelGuardTest {

    @Test
    fun everyHbrFormat_demandsNonTunnelledVideo() {
        val sink = surroundSink()
        for (mime in HBR_MIMES) {
            assertTrue(mime, sink.hbrDemandsNonTunnelledVideo(format(mime)))
        }
    }

    @Test
    fun otherFormats_keepTheirTunnel() {
        val sink = surroundSink()
        for (mime in NON_HBR_MIMES) {
            assertFalse(mime, sink.hbrDemandsNonTunnelledVideo(format(mime)))
        }
        assertFalse(sink.hbrDemandsNonTunnelledVideo(Format.Builder().build()))
    }

    @Test
    fun stillDemandsIt_whileTheFormatIsBeingDecodedToPcm() {
        val sink = surroundSink()
        sink.setPlaybackParameters(PlaybackParameters(1.25f))
        assertTrue(sink.shouldForcePcmForFormat(format(MimeTypes.AUDIO_TRUEHD)))
        assertTrue(sink.hbrDemandsNonTunnelledVideo(format(MimeTypes.AUDIO_TRUEHD)))
    }

    @Test
    fun stillDemandsIt_whileThePolicyDeniesTheFormat() {
        val denyAll = AudioPassthroughPolicy(
            allowAc3 = false, allowEac3 = false, allowTrueHd = false, allowDts = false, allowDtsHd = false
        )
        val sink = surroundSink(passthroughPolicy = denyAll)
        val trueHd = format(MimeTypes.AUDIO_TRUEHD)
        assertEquals(AudioSink.SINK_FORMAT_UNSUPPORTED, sink.getFormatSupport(trueHd))
        assertTrue(sink.hbrDemandsNonTunnelledVideo(trueHd))
        assertTrue(sink.setPassthroughPolicy(AudioPassthroughPolicy.ALLOW_ALL))
        assertTrue(sink.hbrDemandsNonTunnelledVideo(trueHd))
    }

    @Test
    fun iecRule_isUnchanged() {
        val sink = surroundSink()
        assertFalse(sink.demandsNonTunnelledVideo(format(MimeTypes.AUDIO_TRUEHD)))
        assertFalse(sink.demandsNonTunnelledVideo(format(MimeTypes.AUDIO_AC3)))
    }

    @Test
    fun tunnelAudioClass_isPcm_whenSpeedForcesDecode() {
        val sink = surroundSink()
        sink.setPlaybackParameters(PlaybackParameters(1.25f))
        sink.configure(format(MimeTypes.AUDIO_TRUEHD), 0, null)
        assertEquals(PlaybackSpeedAwareAudioSink.TUNNEL_AUDIO_CLASS_PCM, sink.currentTunnelAudioClass)
        assertEquals(
            PlaybackSpeedAwareAudioSink.TUNNEL_AUDIO_CLASS_PCM,
            sink.tunnelAudioClass(format(MimeTypes.AUDIO_TRUEHD))
        )
    }

    @Test
    fun tunnelAudioClass_isBitstream_whenPassthroughIsLive() {
        val sink = surroundSink()
        sink.configure(format(MimeTypes.AUDIO_AC3), 0, null)
        assertEquals(MimeTypes.AUDIO_AC3, sink.currentTunnelAudioClass)
    }

    @Test
    fun tunnelingDecision_disablesForHbrOnIecPath_butKeepsForSystemPassthrough() {
        assertTrue(
            shouldDisableTunnelingForAudioDecision(
                hbrDemandsNonTunnelledVideo = true,
                iecClaimsHbr = false,
                useSystemPassthrough = false,
                tunnelAudioClass = MimeTypes.AUDIO_TRUEHD,
                deadAudioClasses = emptySet()
            )
        )
        assertFalse(
            shouldDisableTunnelingForAudioDecision(
                hbrDemandsNonTunnelledVideo = true,
                iecClaimsHbr = false,
                useSystemPassthrough = true,
                tunnelAudioClass = MimeTypes.AUDIO_TRUEHD,
                deadAudioClasses = emptySet()
            )
        )
        assertTrue(
            shouldDisableTunnelingForAudioDecision(
                hbrDemandsNonTunnelledVideo = false,
                iecClaimsHbr = true,
                useSystemPassthrough = true,
                tunnelAudioClass = MimeTypes.AUDIO_TRUEHD,
                deadAudioClasses = emptySet()
            )
        )
    }

    @Test
    fun tunnelingDecision_disablesForRememberedDeadAudioClass_onlyWhenMatched() {
        assertTrue(
            shouldDisableTunnelingForAudioDecision(
                hbrDemandsNonTunnelledVideo = false,
                iecClaimsHbr = false,
                useSystemPassthrough = false,
                tunnelAudioClass = MimeTypes.AUDIO_E_AC3,
                deadAudioClasses = setOf(MimeTypes.AUDIO_E_AC3)
            )
        )
        assertFalse(
            shouldDisableTunnelingForAudioDecision(
                hbrDemandsNonTunnelledVideo = false,
                iecClaimsHbr = false,
                useSystemPassthrough = false,
                tunnelAudioClass = MimeTypes.AUDIO_AC3,
                deadAudioClasses = setOf(MimeTypes.AUDIO_E_AC3)
            )
        )
    }

    @Test
    fun audioRejectionLedger_stashCommitAndOutageForgetFlow() {
        val ledger = AudioRejectionLedger()
        val routeKey = "type:hdmi:1"
        val trueHdEntry = AudioRejectionLedger.entry(routeKey, AudioPassthroughPolicy.Group.TRUEHD)
        val ac3Entry = AudioRejectionLedger.entry(routeKey, AudioPassthroughPolicy.Group.AC3)

        ledger.noteOpenRefused(routeKey, AudioPassthroughPolicy.Group.TRUEHD, nowMs = 1_000L)
        ledger.stashPending("https://example.com/a.mkv", trueHdEntry)
        val taken = ledger.takePendingFor("https://example.com/a.mkv")
        assertEquals(trueHdEntry, taken)
        val firstCommit = ledger.commit(taken!!, nowMs = 2_000L)
        assertTrue(firstCommit.learn)
        assertTrue(firstCommit.forget.isEmpty())

        // A subsequent Dolby Core (AC-3) refusal on the same route without a bitstream open in
        // between signals an output outage: do not learn AC-3 and forget the earlier TrueHD entry.
        ledger.noteOpenRefused(routeKey, AudioPassthroughPolicy.Group.AC3, nowMs = 3_000L)
        ledger.stashPending("https://example.com/b.mkv", ac3Entry)
        val outageCommit = ledger.commit(ledger.takePendingFor("https://example.com/b.mkv")!!, nowMs = 4_000L)
        assertFalse(outageCommit.learn)
        assertEquals(listOf(trueHdEntry), outageCommit.forget)

        // Clean bitstream open clears the outage evidence for that route.
        assertTrue(ledger.noteBitstreamOpened(routeKey))
        assertFalse(ledger.noteBitstreamOpened(routeKey))
    }

    @Test
    fun surroundAacToAc3_defersMultichannelAacWithInitData_onlyWhenArmed() {
        val sink = surroundSink()
        val aac51 = Format.Builder()
            .setSampleMimeType(MimeTypes.AUDIO_AAC)
            .setChannelCount(6)
            .setSampleRate(48_000)
            .setInitializationData(listOf(byteArrayOf(0x11, 0xB0.toByte())))
            .build()
        val aacStereo = Format.Builder()
            .setSampleMimeType(MimeTypes.AUDIO_AAC)
            .setChannelCount(2)
            .setSampleRate(48_000)
            .setInitializationData(listOf(byteArrayOf(0x11, 0x90.toByte())))
            .build()

        assertFalse(sink.isSurroundAacTranscodedToAc3(aac51))
        sink.setAc3TranscodeMimes(setOf(MimeTypes.AUDIO_AAC))
        assertTrue(sink.isSurroundAacTranscodedToAc3(aac51))
        assertTrue(sink.shouldDeferToExtensionDecoder(aac51))
        assertFalse(sink.isSurroundAacTranscodedToAc3(aacStereo))
    }

    @Test
    fun audioReselectGuard_waitsUntilTracksExistOnSamePlayer() {
        val player = Any()
        val other = Any()
        assertFalse(audioReselectHasPlayingPeriod(Player.STATE_IDLE, tracksEmpty = false))
        assertFalse(audioReselectHasPlayingPeriod(Player.STATE_BUFFERING, tracksEmpty = true))
        assertTrue(audioReselectHasPlayingPeriod(Player.STATE_BUFFERING, tracksEmpty = false))
        assertTrue(audioReselectResendDue(player, player, Player.STATE_READY, tracksEmpty = false))
        assertFalse(audioReselectResendDue(player, other, Player.STATE_READY, tracksEmpty = false))
    }

    private fun surroundSink(
        passthroughPolicy: AudioPassthroughPolicy = AudioPassthroughPolicy.ALLOW_ALL
    ): SurroundIecAudioSinkDecorator = SurroundIecAudioSinkDecorator(
        upstreamSink = PlaybackSpeedAwareAudioSink(sink = PlainSink()),
        passthroughPolicy = passthroughPolicy
    )

    private fun format(mime: String): Format = Format.Builder()
        .setSampleMimeType(mime)
        .setChannelCount(6)
        .setSampleRate(48_000)
        .build()

    private class PlainSink : AudioSink {
        override fun setListener(listener: AudioSink.Listener) = Unit
        override fun supportsFormat(format: Format): Boolean = true
        override fun getFormatSupport(format: Format): Int = AudioSink.SINK_FORMAT_SUPPORTED_DIRECTLY
        override fun getFormatOffloadSupport(format: Format): AudioOffloadSupport =
            AudioOffloadSupport.DEFAULT_UNSUPPORTED
        override fun getCurrentPositionUs(sourceEnded: Boolean): Long = 0L
        override fun getAudioTrackBufferSizeUs(): Long = C.TIME_UNSET
        override fun configure(inputFormat: Format, specifiedBufferSize: Int, outputChannels: IntArray?) = Unit
        override fun play() = Unit
        override fun handleDiscontinuity() = Unit
        override fun handleBuffer(
            buffer: ByteBuffer,
            presentationTimeUs: Long,
            encodedAccessUnitCount: Int
        ): Boolean {
            buffer.position(buffer.limit())
            return true
        }
        override fun playToEndOfStream() = Unit
        override fun isEnded(): Boolean = false
        override fun hasPendingData(): Boolean = false
        override fun setPlaybackParameters(playbackParameters: PlaybackParameters) = Unit
        override fun getPlaybackParameters(): PlaybackParameters = PlaybackParameters.DEFAULT
        override fun setSkipSilenceEnabled(skipSilenceEnabled: Boolean) = Unit
        override fun getSkipSilenceEnabled(): Boolean = false
        override fun setAudioAttributes(audioAttributes: androidx.media3.common.AudioAttributes) = Unit
        override fun getAudioAttributes(): androidx.media3.common.AudioAttributes? = null
        override fun setAudioSessionId(audioSessionId: Int) = Unit
        override fun setAuxEffectInfo(auxEffectInfo: androidx.media3.common.AuxEffectInfo) = Unit
        override fun enableTunnelingV21() = Unit
        override fun disableTunneling() = Unit
        override fun setVolume(volume: Float) = Unit
        override fun pause() = Unit
        override fun flush() = Unit
        override fun reset() = Unit
        override fun release() = Unit
    }

    private companion object {
        val HBR_MIMES = listOf(
            MimeTypes.AUDIO_TRUEHD,
            MimeTypes.AUDIO_DTS_HD,
            MimeTypes.AUDIO_DTS_X,
            MimeTypes.AUDIO_DTS_EXPRESS,
            "audio/vnd.dts.hd",
            "audio/vnd.dts.uhd"
        )
        val NON_HBR_MIMES = listOf(
            MimeTypes.AUDIO_AC3,
            MimeTypes.AUDIO_E_AC3,
            MimeTypes.AUDIO_E_AC3_JOC,
            MimeTypes.AUDIO_AC4,
            MimeTypes.AUDIO_DTS,
            MimeTypes.AUDIO_AAC,
            MimeTypes.AUDIO_RAW
        )
    }
}
