package com.nuvio.tv.ui.screens.player

import android.util.Log
import androidx.media3.exoplayer.DefaultRenderersFactory
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/**
 * Isolated runtime bridge for Offline Subtitle TTS audio modes (2.0 Stereo PCM & 5.1 AC-3 Mix).
 *
 * Keeps upstream audio routing untouched when TTS is disabled; all TTS-specific sink/processor/
 * renderer/MPV transitions live in this file.
 */
/**
 * Lead time applied to subtitle TTS triggering when live 5.1 AC-3 mixing is active,
 * compensating for FFmpeg AC-3 encode/FIFO + passthrough AudioTrack + AVR decode + TTS synthesis.
 */
internal const val TTS_AC3_MIX_LOOKAHEAD_US: Long = 550_000L

internal fun resolveTtsAc3MixLookaheadUs(
    ttsEnabled: Boolean,
    ttsAc3MixActive: Boolean,
    playbackSpeed: Float,
    leadMs: Int = (TTS_AC3_MIX_LOOKAHEAD_US / 1_000L).toInt()
): Long {
    if (!ttsEnabled || !ttsAc3MixActive) return 0L
    val safeSpeed = playbackSpeed.takeIf { it.isFinite() && it > 0f } ?: 1f
    return (leadMs.coerceAtLeast(0) * 1_000L * safeSpeed).toLong()
}

internal fun PlayerRuntimeController.activeTtsAc3MixLookaheadUs(): Long =
    resolveTtsAc3MixLookaheadUs(
        ttsEnabled = _uiState.value.ttsConfig.enabled,
        ttsAc3MixActive = isTtsAc3MixActive(),
        playbackSpeed = _uiState.value.playbackSpeed,
        leadMs = _uiState.value.ttsConfig.surroundLeadMs
    )

/**
 * Resolves timing metadata (`startMs`, `endMs`, `nextCueStartMs`) for built-in Media3 subtitle
 * tracks using an O(log N) in-memory lookup against any cached container timeline (zero I/O),
 * falling back to the live adjusted media clock so consecutive identical lines never collide.
 */
internal fun PlayerRuntimeController.buildBuiltInTtsTimingContext(
    cues: List<androidx.media3.common.text.Cue>,
): com.nuvio.tv.core.tts.SubtitleCuePlaybackContext? {
    if (!_uiState.value.ttsConfig.enabled) return null
    val text = cues.mapNotNull { it.text?.toString()?.trim()?.takeIf(String::isNotBlank) }
        .joinToString("\n")
    if (text.isBlank()) return null

    val player = _exoPlayer
    val playbackSpeed = player?.playbackParameters?.speed
        ?.takeIf { it.isFinite() && it > 0.05f }
        ?: _uiState.value.playbackSpeed
    val basePosMs = player?.currentPosition?.coerceAtLeast(0L) ?: 0L
    val adjustedPosMs = (
        basePosMs +
            (audioDelayUs.get() - subtitleDelayUs.get() - streamSubtitleDelayUs.get() + activeTtsAc3MixLookaheadUs()) / 1_000L
        ).coerceAtLeast(0L)

    val indexed = com.nuvio.tv.ui.screens.player.autosync.EmbeddedSubtitleTimelineLoader.peekCached(
        sourceUrl = currentStreamUrl,
        sourceHeaders = currentHeaders,
    )
    if (indexed != null && indexed.tracks.isNotEmpty()) {
        val selectedTrack = _uiState.value.subtitleTracks.getOrNull(_uiState.value.selectedSubtitleTrackIndex)
        val targetLang = selectedTrack?.language?.trim()?.lowercase()?.substringBefore('-')
        val refTrack = indexed.tracks.firstOrNull { track ->
            val trackLang = track.language?.trim()?.lowercase()?.substringBefore('-')
            targetLang != null && trackLang == targetLang && track.cues.isNotEmpty()
        } ?: indexed.tracks.firstOrNull { it.cues.isNotEmpty() }

        val refCues = refTrack?.cues
        if (!refCues.isNullOrEmpty()) {
            val matchIndex = findClosestIndexedCueIndex(refCues, adjustedPosMs)
            if (matchIndex >= 0) {
                val matched = refCues[matchIndex]
                val nextStart = refCues.getOrNull(matchIndex + 1)?.startTimeMs
                return com.nuvio.tv.core.tts.SubtitleTimelineTimingHelper.createTimingContext(
                    rawText = text,
                    startMs = matched.startTimeMs,
                    endMs = matched.endTimeMs,
                    playbackSpeed = playbackSpeed,
                    nextCueStartMs = nextStart,
                    positionMs = adjustedPosMs,
                )
            }
        }
    }

    return com.nuvio.tv.core.tts.SubtitleCuePlaybackContext(
        currentCue = com.nuvio.tv.core.tts.TimedSpeechCue(
            rawText = text,
            startMs = adjustedPosMs,
            endMs = null,
            nextCueStartMs = null,
        ),
        playbackSpeed = playbackSpeed,
        positionMs = adjustedPosMs,
    )
}

internal fun findClosestIndexedCueIndex(
    cues: List<SubtitleSyncCue>,
    positionMs: Long,
    toleranceMs: Long = 1_500L,
): Int {
    if (cues.isEmpty()) return -1
    var lo = 0
    var hi = cues.lastIndex
    while (lo <= hi) {
        val mid = (lo + hi) ushr 1
        val cue = cues[mid]
        when {
            positionMs < cue.startTimeMs -> hi = mid - 1
            positionMs > cue.endTimeMs -> lo = mid + 1
            else -> return mid
        }
    }
    var bestIdx = -1
    var bestDist = Long.MAX_VALUE
    for (candidate in intArrayOf(hi, lo)) {
        if (candidate !in cues.indices) continue
        val cue = cues[candidate]
        val dist = when {
            positionMs < cue.startTimeMs -> cue.startTimeMs - positionMs
            positionMs > cue.endTimeMs -> positionMs - cue.endTimeMs
            else -> 0L
        }
        if (dist <= toleranceMs && dist < bestDist) {
            bestDist = dist
            bestIdx = candidate
        }
    }
    return bestIdx
}

internal fun PlayerRuntimeController.isTtsStereoForceActive(): Boolean =
    _uiState.value.ttsConfig.shouldForceStereoDownmix

internal fun PlayerRuntimeController.isTtsAc3MixActive(): Boolean =
    ttsAudioSink?.isTtsAc3MixMode() == true ||
        FfmpegTtsAc3Bridge.isTtsAc3MixActive(ffmpegAudioRenderer)

internal fun PlayerRuntimeController.isTtsAudioRouteOverrideActive(): Boolean =
    isTtsStereoForceActive() || isTtsAc3MixActive()

internal fun PlayerRuntimeController.applyExoTtsDuckingScale(
    player: androidx.media3.exoplayer.ExoPlayer?,
    duckingScale: Float
) {
    ttsStereoDownmixAudioProcessor.setDuckingGain(duckingScale)
    val exoVolume = PlayerTtsVolumeDuckingPolicy.resolveExoPlayerVolumeScale(
        duckingScale = duckingScale,
        isPcmProcessorDuckingActive = ttsStereoDownmixAudioProcessor.isHandlingDucking()
    )
    if (player != null && player.volume != exoVolume) {
        player.volume = exoVolume
    }
}

internal fun PlayerRuntimeController.onTtsAudioRouteChanged(
    reason: String,
    isBluetooth: Boolean
): Boolean {
    if (!isUsingMpvEngine() && _exoPlayer != null && !isBluetooth && isTtsAc3MixActive()) {
        applyEffectiveAudioStereoModeInPlace(reason)
        return true
    }
    return false
}

internal fun PlayerRuntimeController.onTtsTracksChanged() {
    if (isUsingMpvEngine() || _exoPlayer == null || !_uiState.value.ttsConfig.enabled) return
    val desired = resolveEffectiveStereoAudioConfig()
    val sinkDesynced =
        ttsAudioSink?.isTtsAc3MixMode() != desired.ttsAc3SurroundMix ||
            ttsAudioSink?.isTtsForceStereoPcm() != desired.forceStereoForTts ||
            ttsStereoDownmixAudioProcessor.isEnabled() != desired.forceStereoForTts
    if (sinkDesynced) {
        applyEffectiveAudioStereoModeInPlace("track_changed")
    }
}

internal fun PlayerRuntimeController.onTtsOrOpticalPlaybackSpeedChanged() {
    if (isUsingMpvEngine() || _exoPlayer == null) return
    if (_uiState.value.ttsConfig.enabled || currentPlayerSettingsForReport.isForceOpticalActive) {
        applyEffectiveAudioStereoModeInPlace("playback_speed")
    }
}

internal fun PlayerRuntimeController.resolveEffectiveStereoAudioConfig(
    ttsConfig: com.nuvio.tv.core.tts.SubtitleTtsConfig = _uiState.value.ttsConfig
): EffectiveAudioStereoOutputConfig {
    val player = _exoPlayer
    val ttsSink = ttsAudioSink
    val surroundSink = surroundIecAudioSink
    val isBluetooth = currentAudioOutputRoute?.isBluetooth == true
    val settings = currentPlayerSettingsForReport
    val effectiveCachedDecoderPriority = if (ffmpegAudioRenderer != null) {
        DefaultRenderersFactory.EXTENSION_RENDERER_MODE_ON
    } else {
        cachedDecoderPriority
    }
    val nativeTtsAc3Supported = FfmpegTtsAc3Bridge.isSupported(ffmpegAudioRenderer)
    val sinkSupportsAc3 = ttsSink?.supportsAc3DirectOutput()
        ?: surroundSink?.supportsAc3DirectOutput()
        ?: false
    val liveAc3Capable = sinkSupportsAc3 ||
        PassthroughOutputReturn.capabilities(context).supportsEncoding(androidx.media3.common.C.ENCODING_AC3)
    val supportsAc3Output = liveAc3Capable &&
        TtsAudioStereoPolicy.isAc3AllowedBySettings(settings, currentSurroundForkSettings)
    val selectedTrackChannels = _uiState.value.audioTracks
        .getOrNull(_uiState.value.selectedAudioTrackIndex)
        ?.channelCount
        ?.takeIf { it > 0 }
    val activeChannelCount = player?.audioFormat?.channelCount?.takeIf { it > 0 }
        ?: selectedTrackChannels
        ?: 6
    return TtsAudioStereoPolicy.resolveEffectiveOutput(
        isBluetooth = isBluetooth,
        ttsEnabled = ttsConfig.enabled,
        ttsAutoStereoDownmix = ttsConfig.autoStereoDownmix,
        settings = settings,
        lastSurround = lastAppliedSurroundResolve,
        cachedDecoderPriority = effectiveCachedDecoderPriority,
        activeAudioMimeType = player?.audioFormat?.sampleMimeType,
        ttsSurroundAc3MixEnabled = ttsConfig.surroundAc3MixEnabled,
        playbackSpeed = _uiState.value.playbackSpeed,
        supportsAc3Output = supportsAc3Output,
        activeChannelCount = activeChannelCount,
        nativeTtsAc3MixSupported = nativeTtsAc3Supported || ffmpegAudioRenderer == null
    )
}

internal fun PlayerRuntimeController.applyEffectiveAudioStereoModeInPlace(reason: String) {
    val player = _exoPlayer ?: return
    val speedSink = playbackSpeedAwareAudioSink
    val surroundSink = surroundIecAudioSink
    val ttsSink = ttsAudioSink
    val isBluetooth = currentAudioOutputRoute?.isBluetooth == true
    val ttsConfig = _uiState.value.ttsConfig
    val settings = currentPlayerSettingsForReport
    val config = resolveEffectiveStereoAudioConfig(ttsConfig)

    if (config.requiresRebuildForSoftwareDecoder) {
        Log.i(
            PlayerRuntimeController.TAG,
            "TTS audio mode ($reason) needs FFmpeg software audio renderer for ${player.audioFormat?.sampleMimeType}; " +
                "rebuilding ExoPlayer at current position"
        )
        ttsStereoDownmixAudioProcessor.setEnabled(config.forceStereoForTts)
        ttsSink?.setTtsForceStereoPcm(config.forceStereoForTts)
        ttsSink?.setTtsAc3MixMode(config.ttsAc3SurroundMix)
        scheduleOwnedPlaybackRecovery(player.currentPosition, 0L)
        return
    }

    val wasPlaying = hasActivePlayIntent() && !userPausedManually
    val btChanged = speedSink?.setBluetoothForcePcm(isBluetooth) == true
    val ttsSinkChanged = ttsSink?.setTtsForceStereoPcm(config.forceStereoForTts) == true
    val ttsAc3MixChanged = ttsSink?.setTtsAc3MixMode(config.ttsAc3SurroundMix) == true
    val downmixChanged = ttsStereoDownmixAudioProcessor.setEnabled(config.forceStereoForTts)
    val duckingChanged = ttsStereoDownmixAudioProcessor.setDuckingEnabled(
        ttsConfig.enabled && !config.ttsAc3SurroundMix
    )
    val processorChanged = downmixChanged || duckingChanged

    ffmpegAudioRenderer?.applyDownmixSettings(
        downmixEnabled = config.ffmpegDownmixEnabled,
        audioOutputChannels = config.ffmpegAudioOutputChannels,
        downmixNormalizationEnabled = !settings.maintainOriginalAudioOnDownmix,
        lfeMixLevel = settings.downmixLfeLevel.level,
        forceOpticalPassthrough = config.forceOpticalPassthrough,
        deniedTranscodeMimes = config.deniedTranscodeMimes
    )
    val nativeMixApplied = FfmpegTtsAc3Bridge.setTtsMixConfig(
        renderer = ffmpegAudioRenderer,
        enabled = config.ttsAc3SurroundMix,
        voiceGain = ttsConfig.voiceVolume,
        centerDuckGain = ttsConfig.movieVolume,
        surroundDuckGain = ttsConfig.surroundDuckVolume
    )
    subtitleTtsCoordinator.setPcmSink(
        if (config.ttsAc3SurroundMix && nativeMixApplied) ffmpegTtsPcmSink else null
    )

    // FfmpegAudioRenderer keeps its existing FfmpegAudioDecoder instance across a lightweight
    // trackSelectionParameters refresh if the same renderer stays selected. When toggling between
    // PCM and 5.1 AC-3 transcoding on an already-active FfmpegAudioRenderer, rebuild cleanly at
    // the current position so createDecoder() re-opens with the matching transcodeToAc3 mode.
    val ffmpegActive = ffmpegAudioRenderer?.isAudioPathActive == true
    val ffmpegTranscodingAc3 = ffmpegAudioRenderer?.isTranscodingToAc3() == true
    val sinkSupportsAc3Now = ttsSink?.supportsAc3DirectOutput()
        ?: surroundSink?.supportsAc3DirectOutput()
        ?: false
    val needsDecoderModeRebuild =
        (config.ttsAc3SurroundMix && nativeMixApplied && (!sinkSupportsAc3Now || (ffmpegActive && !ffmpegTranscodingAc3))) ||
            (!config.ttsAc3SurroundMix && ttsAc3MixChanged && ffmpegTranscodingAc3 && !config.forceOpticalPassthrough)
    if (needsDecoderModeRebuild) {
        Log.i(
            PlayerRuntimeController.TAG,
            "TTS 5.1 AC-3 mix ($reason) requires FfmpegAudioDecoder recreate " +
                "(targetAc3Mix=${config.ttsAc3SurroundMix}, wasTranscodingAc3=$ffmpegTranscodingAc3); " +
                "rebuilding ExoPlayer at current position"
        )
        scheduleOwnedPlaybackRecovery(player.currentPosition, 0L)
        return
    }

    val desiredTunneling = baseTunnelingActiveForCurrentPlayback &&
        !isSafeAudioModeActiveForCurrentPlayback &&
        !config.disableTunneling
    isTunnelingActiveForCurrentPlayback = desiredTunneling
    if (!desiredTunneling) {
        cancelTunnelAvSyncWatchdog()
    }
    if (_uiState.value.tunnelingEnabled != (desiredTunneling && !isUsingMpvEngine())) {
        _uiState.update { it.copy(tunnelingEnabled = desiredTunneling && !isUsingMpvEngine()) }
    }
    val selector = trackSelector
    val tunnelingChanged = if (selector != null && selector.parameters.tunnelingEnabled != desiredTunneling) {
        selector.setParameters(
            selector.buildUponParameters().setTunnelingEnabled(desiredTunneling)
        )
        true
    } else {
        false
    }

    val anyChanged = btChanged || ttsSinkChanged || ttsAc3MixChanged || processorChanged || tunnelingChanged
    if (!anyChanged) {
        Log.d(
            PlayerRuntimeController.TAG,
            "Effective audio stereo policy already in sync (reason=$reason, bt=$isBluetooth, " +
                "ttsForceStereo=${config.forceStereoForTts}, ttsAc3Mix=${config.ttsAc3SurroundMix}); " +
                if (wasPlaying) "player keeps running" else "player stays paused"
        )
        val isPassthroughNow = if (config.forceStereoPcm) {
            false
        } else {
            (ttsSink?.isDirectPlaybackActive() == true) ||
                (surroundSink?.isIecHbrActive() == true)
        }
        val duckingScale = if (config.ttsAc3SurroundMix && nativeMixApplied) {
            1f
        } else {
            PlayerTtsVolumeDuckingPolicy.resolveDuckingVolumeScale(
                isSpeaking = subtitleTtsCoordinator.isSpeaking.value,
                isDirectPassthroughActive = isPassthroughNow,
                configuredMovieVolume = ttsConfig.movieVolume
            )
        }
        applyExoTtsDuckingScale(player, duckingScale)
        updateAudioControlAvailability()
        if (!wasPlaying || userPausedManually) {
            player.playWhenReady = false
            player.pause()
        }
        return
    }

    Log.i(
        PlayerRuntimeController.TAG,
        "Applying effective audio stereo mode in place (reason=$reason, bt=$isBluetooth, " +
            "ttsForceStereo=${config.forceStereoForTts}, ttsAc3Mix=${config.ttsAc3SurroundMix}, " +
            "optical=${config.forceOpticalPassthrough}, tunneling=$desiredTunneling)"
    )

    if (processorChanged) {
        ttsSink?.requestPcmReconfigureForAudioProcessorChange()
    }
    notifyActiveAudioSinkCapabilitiesChanged()
    player.trackSelectionParameters = player.trackSelectionParameters.buildUpon().build()
    if (!wasPlaying || userPausedManually) {
        player.playWhenReady = false
        player.pause()
    }

    val isPassthroughNow = if (config.forceStereoPcm) {
        false
    } else {
        (ttsSink?.isDirectPlaybackActive() == true) ||
            (surroundSink?.isIecHbrActive() == true)
    }
    if (_uiState.value.isDirectPassthroughActive != isPassthroughNow) {
        _uiState.update { it.copy(isDirectPassthroughActive = isPassthroughNow) }
    }
    updateAudioControlAvailability()
    val duckingScale = if (config.ttsAc3SurroundMix && nativeMixApplied) {
        1f
    } else {
        PlayerTtsVolumeDuckingPolicy.resolveDuckingVolumeScale(
            isSpeaking = subtitleTtsCoordinator.isSpeaking.value,
            isDirectPassthroughActive = isPassthroughNow,
            configuredMovieVolume = ttsConfig.movieVolume
        )
    }
    applyExoTtsDuckingScale(player, duckingScale)

    if (!config.forceStereoPcm && !config.ttsAc3SurroundMix && reason == "tts_toggle") {
        if (ttsSinkChanged || ttsAc3MixChanged) {
            scope.launch { applySurroundResolutionInPlace("tts_disabled") }
        }
        schedulePassthroughReturnCheck("tts disabled")
    }
}

internal fun PlayerRuntimeController.applyEffectiveMpvAudioStereoModeInPlace(reason: String) {
    val view = mpvView ?: return
    val wasPlaying = hasActivePlayIntent() && !userPausedManually
    val ttsConfig = _uiState.value.ttsConfig
    val forceStereo = TtsAudioStereoPolicy.shouldForceStereoPcmForMpv(
        isBluetooth = currentAudioOutputRoute?.isBluetooth == true,
        ttsEnabled = ttsConfig.enabled,
        ttsAutoStereoDownmix = ttsConfig.autoStereoDownmix,
        ttsSurroundAc3MixEnabled = ttsConfig.surroundAc3MixEnabled
    )
    Log.i(
        PlayerRuntimeController.TAG,
        "Applying effective MPV audio stereo mode in place (reason=$reason, forceStereo=$forceStereo)"
    )
    view.applyStereoPcmOverride(forceStereo = forceStereo, reloadOutput = true)
    // ao-reload can drop live properties; re-pin the current per-route delay and gain/ducking level.
    view.setAudioDelayMs(_uiState.value.audioDelayMs)
    view.applyAudioAmplificationDb(_uiState.value.audioAmplificationDb)
    if (!wasPlaying || userPausedManually) {
        view.setPaused(true)
    }
}
