package com.nuvio.tv.ui.screens.player

import androidx.media3.common.MimeTypes
import com.nuvio.tv.data.local.AudioOutputChannels
import com.nuvio.tv.data.local.PlayerSettings
import com.nuvio.tv.data.local.custom.SurroundForkSettings
import com.nuvio.tv.data.local.custom.SurroundFormatMode

internal data class EffectiveAudioStereoOutputConfig(
    val forceStereoForTts: Boolean,
    val forceStereoPcm: Boolean,
    val ttsAc3SurroundMix: Boolean = false,
    val forceOpticalPassthrough: Boolean,
    val downmixEnabled: Boolean,
    val audioOutputChannels: AudioOutputChannels,
    val ffmpegDownmixEnabled: Boolean,
    val ffmpegAudioOutputChannels: AudioOutputChannels,
    val deniedTranscodeMimes: Set<String>,
    val disableTunneling: Boolean,
    val requiresRebuildForSoftwareDecoder: Boolean
)

/**
 * Pure policy resolving the effective audio output route when subtitle TTS auto-stereo
 * downmix and/or Bluetooth audio routing are active, and cleanly restoring the user's
 * original multichannel/passthrough settings once deactivated.
 */
internal object TtsAudioStereoPolicy {

    private val SOFTWARE_ONLY_SURROUND_MIMES: Set<String> = setOf(
        MimeTypes.AUDIO_TRUEHD,
        MimeTypes.AUDIO_DTS,
        MimeTypes.AUDIO_DTS_HD,
        MimeTypes.AUDIO_DTS_EXPRESS,
        MimeTypes.AUDIO_DTS_X,
        "audio/mlp",
        "audio/vnd.dts.hd",
        "audio/vnd.dts.uhd"
    )

    fun shouldForceStereoForTts(
        ttsEnabled: Boolean,
        ttsAutoStereoDownmix: Boolean
    ): Boolean = ttsEnabled && ttsAutoStereoDownmix

    /**
     * Respects the user's original Manual Surround setting when deciding if TTS 5.1 AC-3 mix
     * may engage: if AC-3 passthrough was explicitly disabled (and Force Optical is off),
     * TTS 5.1 AC-3 mix will not override that preference.
     */
    fun isAc3AllowedBySettings(
        settings: PlayerSettings,
        surroundSettings: SurroundForkSettings = SurroundForkSettings()
    ): Boolean {
        if (settings.forceOpticalPassthrough && settings.decoderPriority != 0) return true
        if (surroundSettings.surroundFormatMode == SurroundFormatMode.MANUAL && !surroundSettings.allowAc3Passthrough) {
            return false
        }
        return true
    }

    fun shouldUseAc3SurroundMixForTts(
        isBluetooth: Boolean,
        ttsEnabled: Boolean,
        ttsSurroundAc3MixEnabled: Boolean,
        playbackSpeed: Float = 1f,
        supportsAc3Output: Boolean = true,
        activeChannelCount: Int = 6,
        nativeTtsAc3MixSupported: Boolean = true
    ): Boolean {
        if (!ttsEnabled || !ttsSurroundAc3MixEnabled) return false
        if (isBluetooth) return false
        if (playbackSpeed != 1f) return false
        if (!supportsAc3Output || !nativeTtsAc3MixSupported) return false
        // Unknown channelCount (<= 0) is allowed so container-unknown surround codecs (TrueHD/DTS)
        // can enter FFmpeg AC-3 mix; confirmed mono/stereo (1..2) falls back to regular stereo PCM.
        if (activeChannelCount in 1..2) return false
        return true
    }

    fun shouldForceStereoPcm(
        isBluetooth: Boolean,
        ttsEnabled: Boolean,
        ttsAutoStereoDownmix: Boolean
    ): Boolean = isBluetooth || shouldForceStereoForTts(ttsEnabled, ttsAutoStereoDownmix)

    /**
     * MPV does not run ExoPlayer's FFmpeg 5.1 AC-3 TTS mixer. Because enabling
     * [ttsSurroundAc3MixEnabled] automatically turns off [ttsAutoStereoDownmix] in DataStore,
     * MPV must treat either TTS surround/stereo flag as requiring stereo PCM when TTS is on.
     */
    fun shouldForceStereoPcmForMpv(
        isBluetooth: Boolean,
        ttsEnabled: Boolean,
        ttsAutoStereoDownmix: Boolean,
        ttsSurroundAc3MixEnabled: Boolean
    ): Boolean = isBluetooth || (ttsEnabled && (ttsAutoStereoDownmix || ttsSurroundAc3MixEnabled))

    fun isSoftwareOnlySurroundMime(mimeType: String?): Boolean {
        if (mimeType.isNullOrBlank()) return false
        return mimeType in SOFTWARE_ONLY_SURROUND_MIMES
    }

    fun resolveEffectiveOutput(
        isBluetooth: Boolean,
        ttsEnabled: Boolean,
        ttsAutoStereoDownmix: Boolean,
        settings: PlayerSettings,
        lastSurround: SurroundResolveResult? = null,
        cachedDecoderPriority: Int = settings.decoderPriority,
        activeAudioMimeType: String? = null,
        ttsSurroundAc3MixEnabled: Boolean = false,
        playbackSpeed: Float = 1f,
        supportsAc3Output: Boolean = true,
        activeChannelCount: Int = 6,
        nativeTtsAc3MixSupported: Boolean = true
    ): EffectiveAudioStereoOutputConfig {
        val ttsAc3SurroundMix = shouldUseAc3SurroundMixForTts(
            isBluetooth = isBluetooth,
            ttsEnabled = ttsEnabled,
            ttsSurroundAc3MixEnabled = ttsSurroundAc3MixEnabled,
            playbackSpeed = playbackSpeed,
            supportsAc3Output = supportsAc3Output,
            activeChannelCount = activeChannelCount,
            nativeTtsAc3MixSupported = nativeTtsAc3MixSupported
        )
        val forceStereoForTts = !ttsAc3SurroundMix && (
            shouldForceStereoForTts(ttsEnabled, ttsAutoStereoDownmix) ||
                (ttsEnabled && ttsSurroundAc3MixEnabled)
            )
        val forceStereoPcm = isBluetooth || forceStereoForTts
        val forceOptical = !forceStereoPcm &&
            !ttsAc3SurroundMix &&
            playbackSpeed == 1f &&
            settings.isForceOpticalActive

        val downmixEnabled = when {
            forceStereoPcm -> true
            ttsAc3SurroundMix -> false
            lastSurround != null -> lastSurround.downmixEnabled
            else -> settings.effectiveDownmixEnabled
        }
        val audioOutputChannels = when {
            forceStereoPcm -> AudioOutputChannels.CHANNELS_2_0
            ttsAc3SurroundMix -> AudioOutputChannels.CHANNELS_5_1
            lastSurround != null -> lastSurround.audioOutputChannels
            else -> settings.audioOutputChannels
        }
        // Keep FFmpeg decoder's own channel layout intact when only TTS (not Bluetooth) is
        // forcing stereo: TtsStereoDownmixAudioProcessor downmixes multichannel PCM to 2.0
        // in DefaultAudioSink so disabling TTS restores native 5.1/7.1 PCM immediately.
        val ffmpegDownmixEnabled = when {
            isBluetooth -> true
            ttsAc3SurroundMix -> false
            lastSurround != null -> lastSurround.downmixEnabled
            else -> settings.effectiveDownmixEnabled
        }
        val ffmpegAudioOutputChannels = when {
            isBluetooth -> AudioOutputChannels.CHANNELS_2_0
            ttsAc3SurroundMix -> AudioOutputChannels.CHANNELS_5_1
            lastSurround != null -> lastSurround.audioOutputChannels
            else -> settings.audioOutputChannels
        }
        val deniedTranscodeMimes = if (forceStereoPcm || ttsAc3SurroundMix) {
            emptySet()
        } else {
            lastSurround?.deniedTranscodeMimes ?: emptySet()
        }

        // If ExoPlayer was built with decoderPriority == 0 (no FFmpeg audio renderer),
        // switching to TTS 5.1 AC-3 mix or software-only TrueHD/DTS stereo PCM requires
        // rebuilding with the FFmpeg audio renderer enabled.
        val requiresRebuild = (ttsAc3SurroundMix && cachedDecoderPriority == 0) ||
            (forceStereoForTts &&
                cachedDecoderPriority == 0 &&
                isSoftwareOnlySurroundMime(activeAudioMimeType))

        return EffectiveAudioStereoOutputConfig(
            forceStereoForTts = forceStereoForTts,
            forceStereoPcm = forceStereoPcm,
            ttsAc3SurroundMix = ttsAc3SurroundMix,
            forceOpticalPassthrough = forceOptical,
            downmixEnabled = downmixEnabled,
            audioOutputChannels = audioOutputChannels,
            ffmpegDownmixEnabled = ffmpegDownmixEnabled,
            ffmpegAudioOutputChannels = ffmpegAudioOutputChannels,
            deniedTranscodeMimes = deniedTranscodeMimes,
            disableTunneling = forceStereoForTts || ttsAc3SurroundMix,
            requiresRebuildForSoftwareDecoder = requiresRebuild
        )
    }
}
