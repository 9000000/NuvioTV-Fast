package com.nuvio.tv.ui.screens.player

import android.media.AudioDeviceCallback
import android.media.AudioDeviceInfo
import android.media.AudioManager
import android.os.Build
import android.util.Log
import androidx.media3.exoplayer.DefaultRenderersFactory
import com.nuvio.tv.ui.screens.player.iec.LiveDirectAudioPlayback
import com.nuvio.tv.ui.screens.player.iec.PlatformIecAudioTrackFactory
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/** Debounce window so flapping add/remove events coalesce into one route decision. */
private const val AUDIO_ROUTE_CHANGE_DEBOUNCE_MS = 700L

internal enum class BluetoothRoutePlaybackAction {
    NONE,
    UPDATE_SINK_IN_PLACE,
    UPDATE_MPV_IN_PLACE,
}

/**
 * Bluetooth connect/disconnect must never rebuild the player: that restarts video from a
 * seek point and shows the loading overlay. Update PCM/passthrough (Exo) or stereo/delay
 * (MPV) on the live engine instead.
 */
internal fun decideBluetoothRoutePlaybackAction(
    wasBluetooth: Boolean,
    isBluetooth: Boolean,
    usingMpv: Boolean,
    oldRouteKey: String? = null,
    newRouteKey: String? = null
): BluetoothRoutePlaybackAction {
    val bluetoothStateChanged = wasBluetooth != isBluetooth
    val bluetoothDeviceChanged = isBluetooth &&
        !oldRouteKey.isNullOrBlank() &&
        !newRouteKey.isNullOrBlank() &&
        oldRouteKey != newRouteKey
    if (!bluetoothStateChanged && !bluetoothDeviceChanged) {
        return BluetoothRoutePlaybackAction.NONE
    }
    return if (usingMpv) {
        BluetoothRoutePlaybackAction.UPDATE_MPV_IN_PLACE
    } else {
        BluetoothRoutePlaybackAction.UPDATE_SINK_IN_PLACE
    }
}

/**
 * Android answers every callback registration with an "added" event listing the outputs already
 * connected. Each new player registers again, so that echo is not a route change and must not
 * reset what was learned about the output during the same playback.
 */
internal fun addsOnlyKnownOutputs(knownOutputIds: Set<Int>, addedOutputIds: Collection<Int>): Boolean =
    addedOutputIds.isNotEmpty() && addedOutputIds.all { it in knownOutputIds }

internal object MpvBluetoothAudioPolicy {
    const val STEREO_CHANNELS = "stereo"
    const val AUTO_CHANNELS = "auto"

    fun audioChannels(isBluetooth: Boolean): String {
        return if (isBluetooth) STEREO_CHANNELS else AUTO_CHANNELS
    }

    fun shouldClearAudioSpdif(isBluetooth: Boolean): Boolean = isBluetooth
}

internal fun audioDelayMsToSeconds(delayMs: Int): Double {
    return delayMs.coerceIn(AUDIO_DELAY_MIN_MS, AUDIO_DELAY_MAX_MS) / 1000.0
}

internal suspend fun PlayerRuntimeController.applyStoredAudioDelayForCurrentRouteIfEnabled() {
    if (!rememberAudioDelayPerDeviceEnabled) return

    val route = AudioOutputRouteDetector.detect(context) ?: return
    currentAudioOutputRoute = route

    val storedDelayMs = audioDelayRouteDataStore.loadDelayMs(route.key) ?: 0
    audioDelayParts = audioDelayParts.withDevice(storedDelayMs)
    applyEffectiveAudioDelay()
    Log.d(
        PlayerRuntimeController.TAG,
        "Applied audio delay ${storedDelayMs}ms (+${audioDelayParts.streamMs}ms from stream, " +
            "${audioDelayParts.sessionAdjustMs}ms manual on stream) for route=${route.key}"
    )
}

internal fun PlayerRuntimeController.persistAudioDelayForCurrentRoute(delayMs: Int) {
    if (!rememberAudioDelayPerDeviceEnabled) return

    val route = AudioOutputRouteDetector.detect(context) ?: currentAudioOutputRoute ?: return
    currentAudioOutputRoute = route
    scope.launch {
        audioDelayRouteDataStore.saveDelayMs(route.key, delayMs)
    }
}

internal fun PlayerRuntimeController.registerAudioDelayRouteCallback() {
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.M || audioOutputRouteCallback != null) return

    val audioManager = context.getSystemService(android.content.Context.AUDIO_SERVICE) as? AudioManager ?: return
    val callback = object : AudioDeviceCallback() {
        override fun onAudioDevicesAdded(addedDevices: Array<out AudioDeviceInfo>) {
            val addedOutputs = addedDevices.filter { it.isSink }.map { it.id }
            val repeat = addsOnlyKnownOutputs(knownAudioOutputDeviceIds, addedOutputs)
            knownAudioOutputDeviceIds = knownAudioOutputDeviceIds + addedOutputs
            if (repeat) {
                Log.d(
                    PlayerRuntimeController.TAG,
                    "Audio device added (count=${addedDevices.size}, outputs already connected); output findings kept"
                )
                if (!isReleasingPlayer &&
                    _exoPlayer != null &&
                    currentAudioOutputRoute?.isBluetooth != true &&
                    !isTtsAudioRouteOverrideActive()
                ) {
                    schedulePassthroughReturnCheck("player start")
                }
                return
            }
            onAudioOutputRouteMaybeChanged("added", addedDevices)
        }

        override fun onAudioDevicesRemoved(removedDevices: Array<out AudioDeviceInfo>) {
            knownAudioOutputDeviceIds = knownAudioOutputDeviceIds - removedDevices.map { it.id }.toSet()
            onAudioOutputRouteMaybeChanged("removed", removedDevices)
        }
    }

    runCatching {
        knownAudioOutputDeviceIds = audioManager.getDevices(AudioManager.GET_DEVICES_OUTPUTS).map { it.id }.toSet()
        audioManager.registerAudioDeviceCallback(callback, null)
        audioOutputRouteCallback = callback
        Log.d(PlayerRuntimeController.TAG, "Registered audio output route callback")
    }.onFailure {
        Log.w(PlayerRuntimeController.TAG, "Failed to register audio route callback", it)
    }
}

/**
 * Each player gets its own IEC61937 probe and the tunnel watch's quiet time after an output change. A bitstream
 * track of the previous player whose release was not reported counts as closed from here.
 */
internal fun PlayerRuntimeController.rearmOutputChecksForNewPlayer() {
    LiveDirectAudioPlayback.noteOwnTrackClosed()
    PlatformIecAudioTrackFactory.invalidateIec61937ProbeMemo()
    noteOutputChangeForTunnelWatch()
}

internal fun PlayerRuntimeController.unregisterAudioDelayRouteCallback() {
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.M) return
    val callback = audioOutputRouteCallback ?: return
    val audioManager = context.getSystemService(android.content.Context.AUDIO_SERVICE) as? AudioManager ?: return
    runCatching {
        audioManager.unregisterAudioDeviceCallback(callback)
    }.onFailure {
        Log.w(PlayerRuntimeController.TAG, "Failed to unregister audio route callback", it)
    }
    audioOutputRouteCallback = null
}

private fun PlayerRuntimeController.onAudioOutputRouteMaybeChanged(
    reason: String,
    devices: Array<out AudioDeviceInfo>
) {
    if (isReleasingPlayer) return
    if (_exoPlayer == null && !isUsingMpvEngine()) return
    if (!SurroundRecheckGuard.eventHasOutput(devices.map { it.isSink })) {
        Log.d(
            PlayerRuntimeController.TAG,
            "Audio device $reason ignored (count=${devices.size}, no output device)"
        )
        return
    }
    noteOutputChangeForTunnelWatch()

    Log.d(
        PlayerRuntimeController.TAG,
        "Audio device $reason (count=${devices.size}); scheduling route re-probe"
    )

    audioRouteChangeJob?.cancel()
    audioRouteChangeJob = scope.launch {
        delay(AUDIO_ROUTE_CHANGE_DEBOUNCE_MS)
        if (isReleasingPlayer) return@launch

        val oldRoute = currentAudioOutputRoute
        val newRoute = AudioOutputRouteDetector.detect(context)
        if (newRoute != null) {
            currentAudioOutputRoute = newRoute
        }
        AudioRejectionReverifier.ledger.invalidate()
        saveAudioRefusalEvidence()
        AudioChainProbe.invalidate()
        PlatformIecAudioTrackFactory.invalidateIec61937ProbeMemo()
        applySurroundResolutionInPlace(reason)

        if (rememberAudioDelayPerDeviceEnabled) {
            applyStoredAudioDelayForCurrentRouteIfEnabled()
        }

        val wasBluetooth = oldRoute?.isBluetooth == true
        val isBluetooth = (newRoute ?: currentAudioOutputRoute)?.isBluetooth == true
        when (
            decideBluetoothRoutePlaybackAction(
                wasBluetooth = wasBluetooth,
                isBluetooth = isBluetooth,
                usingMpv = isUsingMpvEngine(),
                oldRouteKey = oldRoute?.key,
                newRouteKey = (newRoute ?: currentAudioOutputRoute)?.key
            )
        ) {
            BluetoothRoutePlaybackAction.NONE -> {
                Log.d(
                    PlayerRuntimeController.TAG,
                    "Audio route after device $reason: bluetooth=$isBluetooth (was=$wasBluetooth); player stays running"
                )
                if (!isUsingMpvEngine() && _exoPlayer != null && !isBluetooth && isTtsAc3MixActive()) {
                    applyEffectiveAudioStereoModeInPlace("route_$reason")
                } else if (reason == "added" && !isBluetooth && !isTtsAudioRouteOverrideActive()) {
                    schedulePassthroughReturnCheck("device added")
                }
            }
            BluetoothRoutePlaybackAction.UPDATE_SINK_IN_PLACE -> {
                if (_exoPlayer == null) return@launch
                Log.i(
                    PlayerRuntimeController.TAG,
                    "Bluetooth media route changed $wasBluetooth → $isBluetooth after device $reason; " +
                        "updating PCM policy in place (player stays running)"
                )
                applyBluetoothAudioRouteInPlace(isBluetooth)
            }
            BluetoothRoutePlaybackAction.UPDATE_MPV_IN_PLACE -> {
                Log.i(
                    PlayerRuntimeController.TAG,
                    "Bluetooth media route changed $wasBluetooth → $isBluetooth after device $reason; " +
                        "updating MPV stereo/delay in place (player stays running)"
                )
                applyMpvBluetoothAudioRouteInPlace(isBluetooth)
            }
        }
    }
}

/**
 * Rebuilds the player when the HDMI output is back and takes the current track as bitstream,
 * but the player was built while it did not (TV on another input, box asleep). Runs again a
 * little later because a receiver can report its formats a moment after the device appears.
 */
internal fun PlayerRuntimeController.schedulePassthroughReturnCheck(reason: String) {
    if (_exoPlayer == null || isUsingMpvEngine()) return
    passthroughReturnCheckJob?.cancel()
    passthroughReturnCheckJob = scope.launch {
        if (rebuildForReturnedPassthroughIfNeeded(reason)) return@launch
        delay(PassthroughOutputReturn.SECOND_CHECK_DELAY_MS)
        rebuildForReturnedPassthroughIfNeeded("$reason, second check")
    }
}

private fun PlayerRuntimeController.rebuildForReturnedPassthroughIfNeeded(reason: String): Boolean {
    if (isReleasingPlayer || isInBackground || playbackRecoveryJob?.isActive == true) return false
    if (isUsingMpvEngine()) return false
    if (isTtsAudioRouteOverrideActive()) return false
    val player = _exoPlayer ?: return false
    val sink = playbackSpeedAwareAudioSink ?: return false
    val format = player.audioFormat ?: return false
    val encoding = PassthroughOutputReturn.encodingOf(format) ?: return false
    if (AudioOutputRouteDetector.isBluetoothMediaOutput(context)) return false
    val live = PassthroughOutputReturn.liveEncodings(context)
    val rebuildsSoFar = passthroughReturnRebuilds[currentStreamUrl] ?: 0
    val rebuild = PassthroughOutputReturn.shouldRebuild(
        encoding = encoding,
        pinned = sink.pinnedOutputEncodings,
        live = live,
        alreadyBitstream = sink.isDirectPlaybackActive() || sink.isIecHbrActive(),
        claimedByIec = sink.demandsNonTunnelledVideo(format),
        policyDenies = currentAudioPassthroughPolicy?.deniesPassthrough(format.sampleMimeType) == true,
        forcedPcm = hasTriedAudioPcmFallback ||
            _uiState.value.playbackSpeed != 1f ||
            currentStreamUrl in preferFfmpegAudioStreamUrls,
        rebuildsSoFar = rebuildsSoFar
    )
    if (!rebuild) return false
    passthroughReturnRebuilds[currentStreamUrl] = rebuildsSoFar + 1
    Log.i(
        PlayerRuntimeController.TAG,
        "PASSTHROUGH_RETURN rebuild reason=$reason encoding=$encoding " +
            "pinned=${sink.pinnedOutputEncodings} live=$live route=${currentAudioOutputRoute?.key}"
    )
    scheduleOwnedPlaybackRecovery(player.currentPosition, 0L)
    return true
}

internal fun PlayerRuntimeController.isTtsStereoForceActive(): Boolean =
    _uiState.value.ttsConfig.shouldForceStereoDownmix

internal fun PlayerRuntimeController.isTtsAc3MixActive(): Boolean =
    playbackSpeedAwareAudioSink?.isTtsAc3MixMode() == true ||
        FfmpegTtsAc3Bridge.isTtsAc3MixActive(ffmpegAudioRenderer)

internal fun PlayerRuntimeController.isTtsAudioRouteOverrideActive(): Boolean =
    isTtsStereoForceActive() || isTtsAc3MixActive()

internal fun PlayerRuntimeController.resolveEffectiveStereoAudioConfig(
    ttsConfig: com.nuvio.tv.core.tts.SubtitleTtsConfig = _uiState.value.ttsConfig
): EffectiveAudioStereoOutputConfig {
    val player = _exoPlayer
    val sink = playbackSpeedAwareAudioSink
    val isBluetooth = currentAudioOutputRoute?.isBluetooth == true
    val settings = currentPlayerSettingsForReport
    val effectiveCachedDecoderPriority = if (ffmpegAudioRenderer != null) {
        DefaultRenderersFactory.EXTENSION_RENDERER_MODE_ON
    } else {
        cachedDecoderPriority
    }
    val nativeTtsAc3Supported = FfmpegTtsAc3Bridge.isSupported(ffmpegAudioRenderer)
    val supportsAc3Output = sink?.supportsAc3DirectOutput() == true &&
        TtsAudioStereoPolicy.isAc3AllowedBySettings(settings)
    val activeChannelCount = player?.audioFormat?.channelCount ?: 6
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
    val sink = playbackSpeedAwareAudioSink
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
        sink?.setTtsForceStereoPcm(config.forceStereoForTts)
        sink?.setTtsAc3MixMode(config.ttsAc3SurroundMix)
        scheduleOwnedPlaybackRecovery(player.currentPosition, 0L)
        return
    }

    val wasPlaying = hasActivePlayIntent() && !userPausedManually
    val btChanged = sink?.setBluetoothForcePcm(isBluetooth) == true
    val ttsSinkChanged = sink?.setTtsForceStereoPcm(config.forceStereoForTts) == true
    val ttsAc3MixChanged = sink?.setTtsAc3MixMode(config.ttsAc3SurroundMix) == true
    val processorChanged = ttsStereoDownmixAudioProcessor.setEnabled(config.forceStereoForTts)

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

    val desiredTunneling = baseTunnelingActiveForCurrentPlayback &&
        !isSafeAudioModeActiveForCurrentPlayback &&
        !config.disableTunneling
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
        if (config.ttsAc3SurroundMix) {
            player.volume = 1f
        }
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
        sink?.requestPcmReconfigureForAudioProcessorChange()
    }
    sink?.notifyAudioProcessingRequirementChanged()
    player.trackSelectionParameters = player.trackSelectionParameters.buildUpon().build()
    if (!wasPlaying || userPausedManually) {
        player.playWhenReady = false
        player.pause()
    }

    val isPassthroughNow = if (config.forceStereoPcm) {
        false
    } else {
        sink?.let { s -> s.isDirectPlaybackActive() || s.isIecHbrActive() } == true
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
    player.volume = duckingScale

    if (!config.forceStereoPcm && !config.ttsAc3SurroundMix && reason == "tts_toggle") {
        if (ttsSinkChanged || ttsAc3MixChanged) {
            scope.launch { applySurroundResolutionInPlace("tts_disabled") }
        }
        schedulePassthroughReturnCheck("tts disabled")
    }
}

internal fun PlayerRuntimeController.applyBluetoothAudioRouteInPlace(isBluetooth: Boolean) {
    applyEffectiveAudioStereoModeInPlace("bluetooth_route")
}

internal fun PlayerRuntimeController.applyEffectiveMpvAudioStereoModeInPlace(reason: String) {
    val view = mpvView ?: return
    val wasPlaying = hasActivePlayIntent() && !userPausedManually
    val ttsConfig = _uiState.value.ttsConfig
    val forceStereo = TtsAudioStereoPolicy.shouldForceStereoPcm(
        isBluetooth = currentAudioOutputRoute?.isBluetooth == true,
        ttsEnabled = ttsConfig.enabled,
        ttsAutoStereoDownmix = ttsConfig.autoStereoDownmix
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

internal fun PlayerRuntimeController.applyMpvBluetoothAudioRouteInPlace(isBluetooth: Boolean) {
    applyEffectiveMpvAudioStereoModeInPlace("bluetooth_route")
}
