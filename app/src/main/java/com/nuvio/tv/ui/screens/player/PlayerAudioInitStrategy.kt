package com.nuvio.tv.ui.screens.player

import android.content.Context
import android.os.Build
import android.util.Log
import androidx.annotation.OptIn
import androidx.media3.common.C
import androidx.media3.common.MimeTypes
import androidx.media3.common.util.UnstableApi
import androidx.media3.decoder.ffmpeg.FfmpegAudioRenderer
import androidx.media3.decoder.ffmpeg.FfmpegLibrary
import androidx.media3.exoplayer.DefaultRenderersFactory
import androidx.media3.exoplayer.audio.AudioCapabilities
import androidx.media3.exoplayer.audio.AudioSink
import androidx.media3.exoplayer.audio.DefaultAudioSink
import androidx.media3.exoplayer.audio.DefaultAudioTrackBufferSizeProvider
import com.nuvio.tv.core.player.AudioPassthroughPolicy
import com.nuvio.tv.core.player.FrameRateUtils
import com.nuvio.tv.core.tts.SubtitleTtsConfig
import com.nuvio.tv.core.tts.toSubtitleTtsConfig
import com.nuvio.tv.data.local.AudioOutputChannels
import com.nuvio.tv.data.local.PlayerSettings
import com.nuvio.tv.data.local.custom.SurroundForkSettings
import com.nuvio.tv.data.local.custom.TtsSettings
import com.nuvio.tv.ui.screens.player.audiosync.AudioSyncSettings
import com.nuvio.tv.ui.screens.player.audiosync.AudioSyncTaps
import com.nuvio.tv.ui.screens.player.autosync.AutoSyncPreferences
import com.nuvio.tv.ui.screens.player.iec.IecPassthroughAudioSink
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.withContext

/**
 * Isolated startup audio strategy for Surround / IEC 61937 (1B) and Offline Subtitle TTS (2.0 & 5.1 AC-3 Mix).
 * Keeps upstream [PlayerRuntimeControllerInitialization] minimal-touch.
 */
internal data class PlayerAudioStartupContext(
    val surroundForkSettings: SurroundForkSettings,
    val ttsSettings: TtsSettings,
    val ttsConfig: SubtitleTtsConfig,
    val isBluetoothAudioOutput: Boolean,
    val initialSurround: SurroundResolveResult,
    val effectiveStereoConfig: EffectiveAudioStereoOutputConfig,
    val disableTunnelingForTts: Boolean
)

internal const val TTS_AC3_PASSTHROUGH_BUFFER_US = 100_000

@OptIn(UnstableApi::class)
internal suspend fun PlayerRuntimeController.prepareAudioStartupStrategy(
    url: String,
    playerSettings: PlayerSettings
): PlayerAudioStartupContext {
    val surroundForkSettings = surroundForkDataStore.settings.first()
    currentSurroundForkSettings = surroundForkSettings
    if (surroundForkSettings.tunnelFrameReportDecoders.isNotEmpty()) {
        PlayerTunnelAvSyncPolicy.frameReportDecoders.addAll(surroundForkSettings.tunnelFrameReportDecoders)
    }

    val ttsSettings = ttsSettingsDataStore.settings.first()
    val ttsConfig = ttsSettings.toSubtitleTtsConfig(
        preferredSubtitleLanguage = playerSettings.subtitleStyle.preferredLanguage,
        secondarySubtitleLanguage = playerSettings.subtitleStyle.secondaryPreferredLanguage
    )
    _uiState.update { it.copy(ttsConfig = ttsConfig) }

    rearmOutputChecksForNewPlayer()
    runCatching {
        AudioRejectionReverifier.ledger.restoreEvidence(
            surroundForkDataStore.audioRefusalEvidence()
        )
    }

    val isBluetoothAudioOutput = currentAudioOutputRoute?.isBluetooth == true ||
        AudioOutputRouteDetector.isBluetoothMediaOutput(context)
    val initialRouteKey = currentAudioOutputRoute?.key
    val initialChainSnapshot = if (isBluetoothAudioOutput) {
        null
    } else {
        AudioChainProbe.snapshot(context, initialRouteKey)
    }
    val currentChainSignature = PlayerTunnelAvSyncPolicy.chainSignature(
        fingerprint = Build.FINGERPRINT,
        routeKey = initialRouteKey ?: "unknown",
        direct = initialChainSnapshot?.direct,
        maxPcmChannels = initialChainSnapshot?.maxPcmChannels
    )
    tunnelDeadClockSignature = currentChainSignature
    PlayerTunnelAvSyncPolicy.seedFromStore(
        classes = surroundForkSettings.tunnelDeadAudioClasses,
        storedSignature = surroundForkSettings.tunnelDeadAudioSignature,
        currentSignature = currentChainSignature
    )

    val softwareDecodersAvailable = playerSettings.decoderPriority != 0
    val preferFfmpegAudioActive = playerSettings.decoderPriority == 2 ||
        url in preferFfmpegAudioStreamUrls
    val baseForceOpticalActive = !isBluetoothAudioOutput &&
        playerSettings.forceOpticalPassthrough &&
        softwareDecodersAvailable
    val initialSurroundInputs = SurroundResolveInputs(
        routeKey = initialRouteKey,
        isBluetooth = isBluetoothAudioOutput,
        softwareDecodersAvailable = softwareDecodersAvailable,
        forceOpticalActive = baseForceOpticalActive,
        effectiveDownmixEnabled = playerSettings.effectiveDownmixEnabled,
        effectiveAudioOutputChannels = playerSettings.audioOutputChannels,
        surroundAacToAc3Allowed = softwareDecodersAvailable &&
            !preferFfmpegAudioActive &&
            runCatching { FfmpegLibrary.isAvailable() }.getOrDefault(false)
    )
    surroundResolveInputs = initialSurroundInputs
    val initialSurround = resolveSurroundForRoute(
        context = context,
        surroundSettings = surroundForkSettings,
        inputs = initialSurroundInputs
    )
    startSurroundRejectionReverifyIfNeeded(
        routeKey = initialRouteKey,
        isBluetooth = isBluetoothAudioOutput,
        settings = surroundForkSettings
    )
    lastAppliedSurroundResolve = initialSurround
    lastAppliedSurroundHdmi = if (isBluetoothAudioOutput) {
        null
    } else {
        AudioChainProbe.hdmiPlugSnapshot(context)
    }
    currentAudioPassthroughPolicy = initialSurround.resolution.policy

    @Suppress("DEPRECATION")
    val liveAc3Supported = baseForceOpticalActive ||
        initialChainSnapshot?.direct?.ac3 == true ||
        PassthroughOutputReturn.capabilities(context).supportsEncoding(C.ENCODING_AC3) ||
        AudioCapabilities.getCapabilities(context).supportsEncoding(C.ENCODING_AC3)
    val deviceSupportsAc3Output = !isBluetoothAudioOutput &&
        TtsAudioStereoPolicy.isAc3AllowedBySettings(playerSettings, surroundForkSettings) &&
        (baseForceOpticalActive || !initialSurround.resolution.policy.deniesPassthrough(MimeTypes.AUDIO_AC3)) &&
        liveAc3Supported
    val effectiveStereoConfig = TtsAudioStereoPolicy.resolveEffectiveOutput(
        isBluetooth = isBluetoothAudioOutput,
        ttsEnabled = ttsSettings.enabled,
        ttsAutoStereoDownmix = ttsSettings.autoStereoDownmix,
        settings = playerSettings,
        lastSurround = initialSurround,
        ttsSurroundAc3MixEnabled = ttsSettings.surroundAc3MixEnabled,
        playbackSpeed = _uiState.value.playbackSpeed,
        supportsAc3Output = deviceSupportsAc3Output
    )

    return PlayerAudioStartupContext(
        surroundForkSettings = surroundForkSettings,
        ttsSettings = ttsSettings,
        ttsConfig = ttsConfig,
        isBluetoothAudioOutput = isBluetoothAudioOutput,
        initialSurround = initialSurround,
        effectiveStereoConfig = effectiveStereoConfig,
        disableTunnelingForTts = effectiveStereoConfig.disableTunneling
    )
}

internal fun PlayerRuntimeController.ensureTtsSessionForInitialize() {
    if (ttsSessionToken == null) {
        val preserveHistory = preserveTtsSpokenHistoryOnNextInit
        preserveTtsSpokenHistoryOnNextInit = false
        ttsSessionToken = subtitleTtsCoordinator.startSession(
            initiallyPlaying = false,
            preserveSpokenHistory = preserveHistory,
        )
    } else {
        subtitleTtsCoordinator.setPlaybackActive(false)
    }
}

internal suspend fun PlayerRuntimeController.awaitAfrHdmiSoundGapIfNeeded(
    hdmiGapChecked: Boolean,
    switchMarkBeforeAfr: Long,
    hdmiFormatsBeforeAfr: Set<Int>
) {
    if (!hdmiGapChecked) return
    val switchedThisStart = FrameRateUtils.lastSwitchRequestedAtElapsed != switchMarkBeforeAfr
    val gap = AfrHdmiSoundGap.awaitIfDropped(
        switchedThisStart = switchedThisStart,
        before = hdmiFormatsBeforeAfr,
        requestedAtElapsed = FrameRateUtils.lastSwitchRequestedAtElapsed,
        read = { withContext(Dispatchers.Default) { PassthroughOutputReturn.liveEncodings(context) } }
    )
    Log.i(
        PlayerRuntimeController.TAG,
        "HDMI_SOUND_GAP: ${gap.reason.text}, build held ${gap.waitedMs} ms " +
            "before=$hdmiFormatsBeforeAfr now=${gap.formats}"
    )
}

internal fun resolveEffectiveStartupDecoderPriority(
    hasTriedAudioPcmFallback: Boolean,
    isForcePassthroughActive: Boolean,
    isBluetoothAudioOutput: Boolean,
    effectiveStereoConfig: EffectiveAudioStereoOutputConfig,
    decoderPriority: Int
): Int = when {
    hasTriedAudioPcmFallback ||
        isForcePassthroughActive ||
        effectiveStereoConfig.ttsAc3SurroundMix ||
        isBluetoothAudioOutput -> DefaultRenderersFactory.EXTENSION_RENDERER_MODE_PREFER
    effectiveStereoConfig.forceStereoForTts && decoderPriority == 0 ->
        DefaultRenderersFactory.EXTENSION_RENDERER_MODE_ON
    else -> decoderPriority
}

internal fun PlayerRuntimeController.applyTtsStartupAudioProcessors(
    audioCtx: PlayerAudioStartupContext
) {
    val cfg = audioCtx.effectiveStereoConfig
    ttsStereoDownmixAudioProcessor.setEnabled(cfg.forceStereoForTts)
    ttsStereoDownmixAudioProcessor.setDuckingEnabled(
        audioCtx.ttsSettings.enabled && !cfg.ttsAc3SurroundMix
    )
    ttsStereoDownmixAudioProcessor.setDuckingGain(1f)
    if (audioCtx.isBluetoothAudioOutput) {
        Log.i(
            PlayerRuntimeController.TAG,
            "Bluetooth media output active (route=${currentAudioOutputRoute?.key}): " +
                "PCM-only sink, stereo downmix, no optical passthrough"
        )
    } else if (cfg.ttsAc3SurroundMix) {
        Log.i(
            PlayerRuntimeController.TAG,
            "Subtitle TTS 5.1 AC-3 mix active: decoding multichannel -> Center TTS mix -> AC-3 5.1 encode"
        )
    } else if (cfg.forceStereoForTts) {
        Log.i(
            PlayerRuntimeController.TAG,
            "Subtitle TTS auto-stereo active: forcing 2.0 Stereo PCM in place (passthrough temporarily paused)"
        )
    }
}

internal fun PlayerRuntimeController.configureFfmpegTtsMixOnStartup(
    renderer: FfmpegAudioRenderer?,
    audioCtx: PlayerAudioStartupContext
) {
    val ac3Mix = audioCtx.effectiveStereoConfig.ttsAc3SurroundMix
    val nativeTtsMixApplied = FfmpegTtsAc3Bridge.setTtsMixConfig(
        renderer = renderer,
        enabled = ac3Mix,
        voiceGain = audioCtx.ttsSettings.voiceVolume,
        centerDuckGain = audioCtx.ttsSettings.movieVolume,
        surroundDuckGain = audioCtx.ttsSettings.surroundDuckVolume
    )
    subtitleTtsCoordinator.setPcmSink(
        if (ac3Mix && nativeTtsMixApplied) ffmpegTtsPcmSink else null
    )
}

@OptIn(UnstableApi::class)
internal fun buildForkAudioSinkChain(
    context: Context,
    enableFloatOutput: Boolean,
    enableAudioTrackPlaybackParams: Boolean,
    bluetoothForcePcm: Boolean,
    forceOpticalPassthrough: Boolean,
    pinOpticalCapabilitiesForRestore: Boolean,
    ttsAc3MixMode: Boolean,
    ttsForceStereoPcm: Boolean,
    useSystemPassthrough: Boolean,
    passthroughPolicy: AudioPassthroughPolicy,
    deniedTranscodeMimes: Set<String>,
    initialForcePcm: Boolean,
    playbackSpeed: Float,
    ttsStereoDownmixAudioProcessor: TtsStereoDownmixAudioProcessor,
    nightModeAudioProcessor: NightModeAudioProcessor,
    gainAudioProcessor: GainAudioProcessor,
    stableCapabilitiesBuilder: (Context, Boolean) -> AudioCapabilities,
    onDiagnosticEvent: ((String) -> Unit)?,
    onPlaybackSpeedAwareAudioSinkCreated: (PlaybackSpeedAwareAudioSink) -> Unit,
    onSurroundIecAudioSinkCreated: (SurroundIecAudioSinkDecorator) -> Unit,
    onTtsAudioSinkCreated: (TtsAudioSinkDecorator) -> Unit
): AudioSink {
    var pinnedOutputEncodings: Set<Int>? = null
    val builder = when {
        bluetoothForcePcm -> {
            val btCaps = AudioOutputRouteDetector.bluetoothPcmOnlyCapabilities()
            pinnedOutputEncodings = PassthroughOutputReturn.encodingsOf(btCaps)
            DefaultAudioSink.Builder().setAudioCapabilities(btCaps)
        }
        forceOpticalPassthrough || pinOpticalCapabilitiesForRestore || ttsAc3MixMode -> {
            @Suppress("DEPRECATION")
            val stableCaps = stableCapabilitiesBuilder(context, true)
            pinnedOutputEncodings = PassthroughOutputReturn.encodingsOf(stableCaps)
            DefaultAudioSink.Builder().setAudioCapabilities(stableCaps)
        }
        else -> DefaultAudioSink.Builder(context)
    }
        .setEnableFloatOutput(enableFloatOutput)
        .setEnableAudioTrackPlaybackParams(enableAudioTrackPlaybackParams)
        .apply {
            if (ttsAc3MixMode) {
                setAudioTrackBufferSizeProvider(
                    DefaultAudioTrackBufferSizeProvider.Builder()
                        .setPassthroughBufferDurationUs(TTS_AC3_PASSTHROUGH_BUFFER_US)
                        .setAc3BufferMultiplicationFactor(1)
                        .build()
                )
            }
        }
        .setAudioProcessors(
            arrayOf(
                ttsStereoDownmixAudioProcessor,
                nightModeAudioProcessor,
                gainAudioProcessor
            )
        )

    val baseAudioSink = builder.build()
    val audioSinkForPlayback = if (
        AutoSyncPreferences.isEnabled(context) &&
        AudioSyncSettings.fallbackEnabled.value
    ) {
        AudioSyncTaps.wrapAudioSink(baseAudioSink)
    } else {
        baseAudioSink
    }

    var topSinkRef: TtsAudioSinkDecorator? = null
    val iecSinkInstance: IecPassthroughAudioSink? = if (
        !useSystemPassthrough &&
        !bluetoothForcePcm &&
        !forceOpticalPassthrough
    ) {
        IecPassthroughAudioSink(
            sink = audioSinkForPlayback,
            hbrIecEnabled = true,
            onDiagnosticEvent = onDiagnosticEvent,
            onIecBecameReady = {
                topSinkRef?.notifyAudioProcessingRequirementChanged()
            }
        )
    } else {
        null
    }
    val sinkWithOptionalIec: AudioSink = iecSinkInstance ?: audioSinkForPlayback

    // Layer A (upstream): PlaybackSpeed + Bluetooth PCM sink.
    val playbackSpeedAwareAudioSink = PlaybackSpeedAwareAudioSink(
        sink = sinkWithOptionalIec,
        initialForcePcm = initialForcePcm,
        forcePcmForBluetooth = bluetoothForcePcm
    )
    playbackSpeedAwareAudioSink.setInitialPlaybackSpeed(playbackSpeed)
    onPlaybackSpeedAwareAudioSinkCreated(playbackSpeedAwareAudioSink)

    // Layer B (isolated fork decorator): Surround policy + IEC monitor/pacer + TrueHD anchor.
    val surroundIecAudioSink = SurroundIecAudioSinkDecorator(
        upstreamSink = playbackSpeedAwareAudioSink,
        iecSink = iecSinkInstance,
        passthroughPolicy = passthroughPolicy,
        onDiagnosticEvent = onDiagnosticEvent,
        forceAc3Support = forceOpticalPassthrough ||
            pinOpticalCapabilitiesForRestore ||
            deniedTranscodeMimes.isNotEmpty() ||
            ttsAc3MixMode,
        platformSink = baseAudioSink,
        pinnedOutputEncodings = pinnedOutputEncodings
    )
    surroundIecAudioSink.setAc3TranscodeMimes(deniedTranscodeMimes)
    onSurroundIecAudioSinkCreated(surroundIecAudioSink)

    // Layer C (isolated custom TTS decorator): zero-impact pass-through when TTS is off.
    val ttsAudioSink = TtsAudioSinkDecorator(
        delegate = surroundIecAudioSink,
        upstreamSpeedSink = playbackSpeedAwareAudioSink,
        surroundSink = surroundIecAudioSink,
        forcePcmForTts = ttsForceStereoPcm,
        ttsAc3MixMode = ttsAc3MixMode
    )
    topSinkRef = ttsAudioSink
    onTtsAudioSinkCreated(ttsAudioSink)
    return ttsAudioSink
}

internal fun surroundTargetToOutputChannels(
    channels: Int,
    fallback: AudioOutputChannels
): AudioOutputChannels = when (channels) {
    2 -> AudioOutputChannels.CHANNELS_2_0
    3 -> AudioOutputChannels.CHANNELS_2_1
    4 -> AudioOutputChannels.CHANNELS_3_1
    6 -> AudioOutputChannels.CHANNELS_5_1
    8 -> AudioOutputChannels.CHANNELS_7_1
    else -> fallback
}
