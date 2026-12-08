package com.nuvio.tv.ui.screens.player

import androidx.media3.common.MimeTypes
import com.nuvio.tv.core.player.SurroundFormatResolver
import com.nuvio.tv.core.tts.toSubtitleTtsConfig
import com.nuvio.tv.data.local.AudioOutputChannels
import com.nuvio.tv.data.local.PlayerSettings
import com.nuvio.tv.data.local.SurroundFormatMode
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class TtsAudioStereoPolicyTest {

    @Test
    fun `tts off preserves original multichannel and optical passthrough settings`() {
        val settings = PlayerSettings(
            downmixEnabled = false,
            audioOutputChannels = AudioOutputChannels.CHANNELS_5_1,
            forceOpticalPassthrough = true,
            decoderPriority = 2,
            ttsEnabled = false,
            ttsAutoStereoDownmix = true
        )

        val config = TtsAudioStereoPolicy.resolveEffectiveOutput(
            isBluetooth = false,
            ttsEnabled = false,
            ttsAutoStereoDownmix = true,
            settings = settings
        )

        assertFalse(config.forceStereoForTts)
        assertFalse(config.forceStereoPcm)
        assertTrue(config.forceOpticalPassthrough)
        assertFalse(config.downmixEnabled)
        assertEquals(AudioOutputChannels.CHANNELS_5_1, config.audioOutputChannels)
        assertFalse(config.ffmpegDownmixEnabled)
        assertEquals(AudioOutputChannels.CHANNELS_5_1, config.ffmpegAudioOutputChannels)
        assertFalse(config.disableTunneling)
        assertFalse(config.requiresRebuildForSoftwareDecoder)
    }

    @Test
    fun `tts on with autoStereoDownmix enabled forces 2_0 stereo and pauses optical and tunneling`() {
        val settings = PlayerSettings(
            downmixEnabled = false,
            audioOutputChannels = AudioOutputChannels.CHANNELS_7_1,
            forceOpticalPassthrough = true,
            decoderPriority = 2,
            ttsEnabled = true,
            ttsAutoStereoDownmix = true
        )

        val config = TtsAudioStereoPolicy.resolveEffectiveOutput(
            isBluetooth = false,
            ttsEnabled = true,
            ttsAutoStereoDownmix = true,
            settings = settings
        )

        assertTrue(config.forceStereoForTts)
        assertTrue(config.forceStereoPcm)
        assertFalse(config.forceOpticalPassthrough)
        assertTrue(config.downmixEnabled)
        assertEquals(AudioOutputChannels.CHANNELS_2_0, config.audioOutputChannels)
        // Non-BT keeps FFmpeg layout intact so disabling TTS restores native 7.1 PCM cleanly.
        assertFalse(config.ffmpegDownmixEnabled)
        assertEquals(AudioOutputChannels.CHANNELS_7_1, config.ffmpegAudioOutputChannels)
        assertTrue(config.deniedTranscodeMimes.isEmpty())
        assertTrue(config.disableTunneling)
        assertFalse(config.requiresRebuildForSoftwareDecoder)
    }

    @Test
    fun `tts on with autoStereoDownmix disabled respects user preference and keeps original output`() {
        val settings = PlayerSettings(
            downmixEnabled = false,
            audioOutputChannels = AudioOutputChannels.CHANNELS_5_1,
            forceOpticalPassthrough = true,
            decoderPriority = 2
        )

        val config = TtsAudioStereoPolicy.resolveEffectiveOutput(
            isBluetooth = false,
            ttsEnabled = true,
            ttsAutoStereoDownmix = false,
            settings = settings
        )

        assertFalse(config.forceStereoForTts)
        assertFalse(config.forceStereoPcm)
        assertTrue(config.forceOpticalPassthrough)
        assertFalse(config.downmixEnabled)
        assertEquals(AudioOutputChannels.CHANNELS_5_1, config.audioOutputChannels)
        assertFalse(config.disableTunneling)
    }

    @Test
    fun `disabling tts restores lastSurround resolution and deniedTranscodeMimes`() {
        val settings = PlayerSettings(
            downmixEnabled = false,
            audioOutputChannels = AudioOutputChannels.CHANNELS_7_1,
            forceOpticalPassthrough = false,
            decoderPriority = 1
        )
        val lastSurround = SurroundResolveResult(
            resolution = SurroundFormatResolver.Resolution.INERT,
            targetChannels = 6,
            downmixEnabled = true,
            audioOutputChannels = AudioOutputChannels.CHANNELS_5_1,
            deniedTranscodeMimes = setOf(MimeTypes.AUDIO_DTS)
        )

        val activeConfig = TtsAudioStereoPolicy.resolveEffectiveOutput(
            isBluetooth = false,
            ttsEnabled = true,
            ttsAutoStereoDownmix = true,
            settings = settings,
            lastSurround = lastSurround
        )
        assertTrue(activeConfig.forceStereoForTts)
        assertEquals(AudioOutputChannels.CHANNELS_2_0, activeConfig.audioOutputChannels)
        assertTrue(activeConfig.deniedTranscodeMimes.isEmpty())

        val restoredConfig = TtsAudioStereoPolicy.resolveEffectiveOutput(
            isBluetooth = false,
            ttsEnabled = false,
            ttsAutoStereoDownmix = true,
            settings = settings,
            lastSurround = lastSurround
        )
        assertFalse(restoredConfig.forceStereoForTts)
        assertFalse(restoredConfig.forceStereoPcm)
        assertTrue(restoredConfig.downmixEnabled)
        assertEquals(AudioOutputChannels.CHANNELS_5_1, restoredConfig.audioOutputChannels)
        assertEquals(setOf(MimeTypes.AUDIO_DTS), restoredConfig.deniedTranscodeMimes)
    }

    @Test
    fun `bluetooth output stays 2_0 stereo PCM even after tts is turned off`() {
        val settings = PlayerSettings(
            downmixEnabled = false,
            audioOutputChannels = AudioOutputChannels.CHANNELS_5_1,
            forceOpticalPassthrough = true,
            decoderPriority = 2
        )

        val config = TtsAudioStereoPolicy.resolveEffectiveOutput(
            isBluetooth = true,
            ttsEnabled = false,
            ttsAutoStereoDownmix = true,
            settings = settings
        )

        assertFalse(config.forceStereoForTts)
        assertTrue(config.forceStereoPcm)
        assertFalse(config.forceOpticalPassthrough)
        assertTrue(config.downmixEnabled)
        assertEquals(AudioOutputChannels.CHANNELS_2_0, config.audioOutputChannels)
        assertTrue(config.ffmpegDownmixEnabled)
        assertEquals(AudioOutputChannels.CHANNELS_2_0, config.ffmpegAudioOutputChannels)
    }

    @Test
    fun `decoderPriority zero with TrueHD or DTS requires software decoder rebuild only when tts forces stereo`() {
        val settings = PlayerSettings(decoderPriority = 0)

        val trueHdRebuild = TtsAudioStereoPolicy.resolveEffectiveOutput(
            isBluetooth = false,
            ttsEnabled = true,
            ttsAutoStereoDownmix = true,
            settings = settings,
            cachedDecoderPriority = 0,
            activeAudioMimeType = MimeTypes.AUDIO_TRUEHD
        )
        assertTrue(trueHdRebuild.requiresRebuildForSoftwareDecoder)

        val dtsRebuild = TtsAudioStereoPolicy.resolveEffectiveOutput(
            isBluetooth = false,
            ttsEnabled = true,
            ttsAutoStereoDownmix = true,
            settings = settings,
            cachedDecoderPriority = 0,
            activeAudioMimeType = MimeTypes.AUDIO_DTS_HD
        )
        assertTrue(dtsRebuild.requiresRebuildForSoftwareDecoder)

        val ac3NoRebuild = TtsAudioStereoPolicy.resolveEffectiveOutput(
            isBluetooth = false,
            ttsEnabled = true,
            ttsAutoStereoDownmix = true,
            settings = settings,
            cachedDecoderPriority = 0,
            activeAudioMimeType = MimeTypes.AUDIO_AC3
        )
        assertFalse(ac3NoRebuild.requiresRebuildForSoftwareDecoder)

        val ffmpegPresentNoRebuild = TtsAudioStereoPolicy.resolveEffectiveOutput(
            isBluetooth = false,
            ttsEnabled = true,
            ttsAutoStereoDownmix = true,
            settings = settings,
            cachedDecoderPriority = 1,
            activeAudioMimeType = MimeTypes.AUDIO_TRUEHD
        )
        assertFalse(ffmpegPresentNoRebuild.requiresRebuildForSoftwareDecoder)
    }

    @Test
    fun `player settings maps ttsAutoStereoDownmix to SubtitleTtsConfig with default enabled`() {
        val defaultConfig = PlayerSettings().toSubtitleTtsConfig()
        assertTrue(defaultConfig.autoStereoDownmix)
        assertFalse(defaultConfig.shouldForceStereoDownmix)

        val activeConfig = PlayerSettings(ttsEnabled = true).toSubtitleTtsConfig()
        assertTrue(activeConfig.shouldForceStereoDownmix)

        val optedOutConfig = PlayerSettings(
            ttsEnabled = true,
            ttsAutoStereoDownmix = false
        ).toSubtitleTtsConfig()
        assertFalse(optedOutConfig.autoStereoDownmix)
        assertFalse(optedOutConfig.shouldForceStereoDownmix)
    }

    @Test
    fun `tts surround AC-3 mix stays 5_1 without forcing stereo on multichannel HDMI`() {
        val settings = PlayerSettings(
            ttsEnabled = true,
            ttsAutoStereoDownmix = true,
            ttsSurroundAc3MixEnabled = true,
            ttsSurroundDuckVolume = 0.70f,
            decoderPriority = 2
        )

        val config = TtsAudioStereoPolicy.resolveEffectiveOutput(
            isBluetooth = false,
            ttsEnabled = true,
            ttsAutoStereoDownmix = true,
            settings = settings,
            ttsSurroundAc3MixEnabled = true,
            playbackSpeed = 1f,
            supportsAc3Output = true,
            activeChannelCount = 6,
            nativeTtsAc3MixSupported = true
        )

        assertTrue(config.ttsAc3SurroundMix)
        assertFalse(config.forceStereoForTts)
        assertFalse(config.forceStereoPcm)
        assertFalse(config.downmixEnabled)
        assertEquals(AudioOutputChannels.CHANNELS_5_1, config.audioOutputChannels)
        assertTrue(config.disableTunneling)
        assertFalse(config.requiresRebuildForSoftwareDecoder)
    }

    @Test
    fun `tts 5_1 AC-3 lookahead is non-zero only when TTS and 5_1 AC-3 mix are active`() {
        assertEquals(
            0L,
            resolveTtsAc3MixLookaheadUs(ttsEnabled = false, ttsAc3MixActive = true, playbackSpeed = 1f)
        )
        assertEquals(
            0L,
            resolveTtsAc3MixLookaheadUs(ttsEnabled = true, ttsAc3MixActive = false, playbackSpeed = 1f)
        )
        assertEquals(
            TTS_AC3_MIX_LOOKAHEAD_US,
            resolveTtsAc3MixLookaheadUs(ttsEnabled = true, ttsAc3MixActive = true, playbackSpeed = 1f)
        )
        assertEquals(
            (TTS_AC3_MIX_LOOKAHEAD_US * 1.5f).toLong(),
            resolveTtsAc3MixLookaheadUs(ttsEnabled = true, ttsAc3MixActive = true, playbackSpeed = 1.5f)
        )
    }

    @Test
    fun `tts surround AC-3 mix falls back to stereo on Bluetooth, non-1x speed, or stereo track`() {
        val settings = PlayerSettings(
            ttsEnabled = true,
            ttsAutoStereoDownmix = true,
            ttsSurroundAc3MixEnabled = true,
            decoderPriority = 2
        )

        val btConfig = TtsAudioStereoPolicy.resolveEffectiveOutput(
            isBluetooth = true,
            ttsEnabled = true,
            ttsAutoStereoDownmix = true,
            settings = settings,
            ttsSurroundAc3MixEnabled = true,
            playbackSpeed = 1f,
            supportsAc3Output = true,
            activeChannelCount = 6
        )
        assertFalse(btConfig.ttsAc3SurroundMix)
        assertTrue(btConfig.forceStereoPcm)

        val speedConfig = TtsAudioStereoPolicy.resolveEffectiveOutput(
            isBluetooth = false,
            ttsEnabled = true,
            ttsAutoStereoDownmix = true,
            settings = settings,
            ttsSurroundAc3MixEnabled = true,
            playbackSpeed = 1.25f,
            supportsAc3Output = true,
            activeChannelCount = 6
        )
        assertFalse(speedConfig.ttsAc3SurroundMix)
        assertTrue(speedConfig.forceStereoForTts)

        val stereoTrackConfig = TtsAudioStereoPolicy.resolveEffectiveOutput(
            isBluetooth = false,
            ttsEnabled = true,
            ttsAutoStereoDownmix = true,
            settings = settings,
            ttsSurroundAc3MixEnabled = true,
            playbackSpeed = 1f,
            supportsAc3Output = true,
            activeChannelCount = 2
        )
        assertFalse(stereoTrackConfig.ttsAc3SurroundMix)
        assertTrue(stereoTrackConfig.forceStereoForTts)

        // When DataStore auto-cleared ttsAutoStereoDownmix because ttsSurroundAc3MixEnabled was
        // enabled, falling back from 5.1 AC-3 (e.g. non-AC3 output) must still force stereo PCM
        // so software movie ducking works instead of falling into un-duckable passthrough.
        val noAc3FallbackConfig = TtsAudioStereoPolicy.resolveEffectiveOutput(
            isBluetooth = false,
            ttsEnabled = true,
            ttsAutoStereoDownmix = false,
            settings = settings.copy(ttsAutoStereoDownmix = false),
            ttsSurroundAc3MixEnabled = true,
            playbackSpeed = 1f,
            supportsAc3Output = false,
            activeChannelCount = 6
        )
        assertFalse(noAc3FallbackConfig.ttsAc3SurroundMix)
        assertTrue(noAc3FallbackConfig.forceStereoForTts)
        assertTrue(noAc3FallbackConfig.forceStereoPcm)
    }

    @Test
    fun `tts surround AC-3 mix requests software decoder rebuild when decoderPriority is zero`() {
        val settings = PlayerSettings(
            ttsEnabled = true,
            ttsSurroundAc3MixEnabled = true,
            decoderPriority = 0
        )

        val config = TtsAudioStereoPolicy.resolveEffectiveOutput(
            isBluetooth = false,
            ttsEnabled = true,
            ttsAutoStereoDownmix = true,
            settings = settings,
            cachedDecoderPriority = 0,
            ttsSurroundAc3MixEnabled = true,
            supportsAc3Output = true,
            activeChannelCount = 6
        )
        assertTrue(config.ttsAc3SurroundMix)
        assertTrue(config.requiresRebuildForSoftwareDecoder)
    }

    @Test
    fun `player settings maps ttsSurroundAc3MixEnabled and clamps ttsSurroundDuckVolume`() {
        val config = PlayerSettings(
            ttsEnabled = true,
            ttsAutoStereoDownmix = true,
            ttsSurroundAc3MixEnabled = true,
            ttsSurroundDuckVolume = 0.75f
        ).toSubtitleTtsConfig()
        assertTrue(config.shouldUseSurroundAc3Mix)
        assertFalse(config.shouldForceStereoDownmix)
        assertEquals(0.75f, config.surroundDuckVolume, 0.0001f)
    }

    @Test
    fun `tts disabled preserves 100 percent of upstream settings even when ttsSurroundAc3MixEnabled is true`() {
        val settings = PlayerSettings(
            decoderPriority = 1,
            tunnelingEnabled = true,
            downmixEnabled = false,
            audioOutputChannels = AudioOutputChannels.CHANNELS_7_1,
            forceOpticalPassthrough = true,
            ttsEnabled = false,
            ttsAutoStereoDownmix = false,
            ttsSurroundAc3MixEnabled = true
        )
        val lastSurround = SurroundResolveResult(
            resolution = SurroundFormatResolver.Resolution.INERT,
            targetChannels = 6,
            downmixEnabled = true,
            audioOutputChannels = AudioOutputChannels.CHANNELS_5_1,
            deniedTranscodeMimes = setOf(MimeTypes.AUDIO_TRUEHD)
        )

        val config = TtsAudioStereoPolicy.resolveEffectiveOutput(
            isBluetooth = false,
            ttsEnabled = false,
            ttsAutoStereoDownmix = false,
            settings = settings,
            lastSurround = lastSurround,
            ttsSurroundAc3MixEnabled = true,
            supportsAc3Output = true,
            activeChannelCount = 6
        )

        assertFalse(config.ttsAc3SurroundMix)
        assertFalse(config.forceStereoForTts)
        assertFalse(config.forceStereoPcm)
        assertFalse(config.disableTunneling)
        assertTrue(config.forceOpticalPassthrough)
        assertTrue(config.downmixEnabled)
        assertEquals(AudioOutputChannels.CHANNELS_5_1, config.audioOutputChannels)
        assertEquals(setOf(MimeTypes.AUDIO_TRUEHD), config.deniedTranscodeMimes)
        assertFalse(config.requiresRebuildForSoftwareDecoder)
    }

    @Test
    fun `isAc3AllowedBySettings respects manual surround AC-3 disabled preference`() {
        val manualAc3Off = PlayerSettings(
            surroundFormatMode = SurroundFormatMode.MANUAL,
            allowAc3Passthrough = false,
            forceOpticalPassthrough = false,
            decoderPriority = 1
        )
        assertFalse(TtsAudioStereoPolicy.isAc3AllowedBySettings(manualAc3Off))

        val manualAc3On = manualAc3Off.copy(allowAc3Passthrough = true)
        assertTrue(TtsAudioStereoPolicy.isAc3AllowedBySettings(manualAc3On))

        val autoMode = PlayerSettings(
            surroundFormatMode = SurroundFormatMode.AUTO,
            allowAc3Passthrough = false
        )
        assertTrue(TtsAudioStereoPolicy.isAc3AllowedBySettings(autoMode))

        val opticalOverride = manualAc3Off.copy(forceOpticalPassthrough = true, decoderPriority = 2)
        assertTrue(TtsAudioStereoPolicy.isAc3AllowedBySettings(opticalOverride))
    }

    @Test
    fun `tts 5_1 AC-3 mix with autoStereoDownmix off disables tunneling and keeps bluetooth stereo fallback`() {
        val settings = PlayerSettings(
            decoderPriority = 1,
            tunnelingEnabled = true,
            ttsEnabled = true,
            ttsAutoStereoDownmix = false,
            ttsSurroundAc3MixEnabled = true
        )

        val hdmiConfig = TtsAudioStereoPolicy.resolveEffectiveOutput(
            isBluetooth = false,
            ttsEnabled = true,
            ttsAutoStereoDownmix = false,
            settings = settings,
            ttsSurroundAc3MixEnabled = true,
            supportsAc3Output = true,
            activeChannelCount = 6
        )
        assertTrue(hdmiConfig.ttsAc3SurroundMix)
        assertTrue(hdmiConfig.disableTunneling)
        assertFalse(hdmiConfig.forceStereoForTts)

        val btConfig = TtsAudioStereoPolicy.resolveEffectiveOutput(
            isBluetooth = true,
            ttsEnabled = true,
            ttsAutoStereoDownmix = false,
            settings = settings,
            ttsSurroundAc3MixEnabled = true,
            supportsAc3Output = false,
            activeChannelCount = 6
        )
        assertFalse(btConfig.ttsAc3SurroundMix)
        assertTrue(btConfig.forceStereoPcm)
        assertEquals(AudioOutputChannels.CHANNELS_2_0, btConfig.audioOutputChannels)
    }

    @Test
    fun `mpv forces stereo PCM when tts is enabled with either autoStereo or surroundAc3Mix`() {
        assertTrue(
            TtsAudioStereoPolicy.shouldForceStereoPcmForMpv(
                isBluetooth = false,
                ttsEnabled = true,
                ttsAutoStereoDownmix = false,
                ttsSurroundAc3MixEnabled = true
            )
        )
        assertTrue(
            TtsAudioStereoPolicy.shouldForceStereoPcmForMpv(
                isBluetooth = false,
                ttsEnabled = true,
                ttsAutoStereoDownmix = true,
                ttsSurroundAc3MixEnabled = false
            )
        )
        assertFalse(
            TtsAudioStereoPolicy.shouldForceStereoPcmForMpv(
                isBluetooth = false,
                ttsEnabled = true,
                ttsAutoStereoDownmix = false,
                ttsSurroundAc3MixEnabled = false
            )
        )
        assertFalse(
            TtsAudioStereoPolicy.shouldForceStereoPcmForMpv(
                isBluetooth = false,
                ttsEnabled = false,
                ttsAutoStereoDownmix = true,
                ttsSurroundAc3MixEnabled = true
            )
        )
        assertTrue(
            TtsAudioStereoPolicy.shouldForceStereoPcmForMpv(
                isBluetooth = true,
                ttsEnabled = false,
                ttsAutoStereoDownmix = false,
                ttsSurroundAc3MixEnabled = false
            )
        )
    }

    @Test
    fun `force optical passthrough with software decoder disables tunneling compatibility`() {
        val opticalPreferDevice = PlayerSettings(
            decoderPriority = 1,
            forceOpticalPassthrough = true,
            tunnelingEnabled = true
        )
        assertTrue(opticalPreferDevice.isForceOpticalActive)
        assertFalse(opticalPreferDevice.isTunnelingCompatible)
        assertFalse(opticalPreferDevice.effectiveTunnelingEnabled)

        val opticalDeviceOnly = PlayerSettings(
            decoderPriority = 0,
            forceOpticalPassthrough = true,
            tunnelingEnabled = true
        )
        assertFalse(opticalDeviceOnly.isForceOpticalActive)
        assertTrue(opticalDeviceOnly.isTunnelingCompatible)
        assertTrue(opticalDeviceOnly.effectiveTunnelingEnabled)

        val preferApp = PlayerSettings(
            decoderPriority = 2,
            forceOpticalPassthrough = false,
            tunnelingEnabled = true,
            downmixEnabled = true
        )
        assertFalse(preferApp.isTunnelingCompatible)
        assertFalse(preferApp.effectiveTunnelingEnabled)
        assertTrue(preferApp.effectiveDownmixEnabled)

        val preferDeviceDownmix = PlayerSettings(
            decoderPriority = 1,
            downmixEnabled = true
        )
        assertFalse(preferDeviceDownmix.effectiveDownmixEnabled)

        val preferAppWithOptical = PlayerSettings(
            decoderPriority = 2,
            downmixEnabled = true,
            forceOpticalPassthrough = true
        )
        assertTrue(preferAppWithOptical.isForceOpticalActive)
        assertFalse(preferAppWithOptical.effectiveDownmixEnabled)
    }

    @Test
    fun `force optical passthrough pauses at non-1x playback speed and restores at 1x`() {
        val settings = PlayerSettings(
            decoderPriority = 1,
            forceOpticalPassthrough = true,
            ttsEnabled = false
        )

        val normalSpeed = TtsAudioStereoPolicy.resolveEffectiveOutput(
            isBluetooth = false,
            ttsEnabled = false,
            ttsAutoStereoDownmix = true,
            settings = settings,
            playbackSpeed = 1.0f
        )
        assertTrue(normalSpeed.forceOpticalPassthrough)

        val fastSpeed = TtsAudioStereoPolicy.resolveEffectiveOutput(
            isBluetooth = false,
            ttsEnabled = false,
            ttsAutoStereoDownmix = true,
            settings = settings,
            playbackSpeed = 1.25f
        )
        assertFalse(fastSpeed.forceOpticalPassthrough)
    }
}
