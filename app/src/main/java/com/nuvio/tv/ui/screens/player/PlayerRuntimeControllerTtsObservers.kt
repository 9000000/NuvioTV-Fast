package com.nuvio.tv.ui.screens.player

import android.util.Log
import android.view.View
import androidx.media3.common.Player
import com.nuvio.tv.core.tts.toSubtitleTtsConfig
import com.nuvio.tv.ui.screens.player.autosync.AutoSyncPreferences
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/**
 * Isolated observers for Offline Subtitle TTS, Surround fork settings, AutoSync toggle revert,
 * and TTS playback-readiness gating. Keeps upstream [PlayerRuntimeControllerObservers] minimal-touch.
 */
internal fun PlayerRuntimeController.observeSurroundForkSettings() {
    scope.launch {
        surroundForkDataStore.settings.collect { settings ->
            currentSurroundForkSettings = settings
            if (settings.tunnelFrameReportDecoders.isNotEmpty()) {
                PlayerTunnelAvSyncPolicy.frameReportDecoders.addAll(settings.tunnelFrameReportDecoders)
            }
        }
    }
}

internal fun PlayerRuntimeController.observeSubtitleTts() {
    ttsStereoDownmixAudioProcessor.onDuckingActiveChanged = { isActive ->
        scope.launch {
            if (isUsingMpvEngine()) return@launch
            val player = _exoPlayer ?: return@launch
            val targetScale = ttsStereoDownmixAudioProcessor.currentTargetDuckingGain()
            val exoVolume = PlayerTtsVolumeDuckingPolicy.resolveExoPlayerVolumeScale(
                duckingScale = targetScale,
                isPcmProcessorDuckingActive = isActive
            )
            if (player.volume != exoVolume) {
                player.volume = exoVolume
            }
        }
    }

    scope.launch {
        var previousRouteSignature: Pair<Boolean, Boolean>? = null
        combine(
            ttsSettingsDataStore.settings,
            playerSettingsDataStore.playerSettings
                .map { it.subtitleStyle.preferredLanguage to it.subtitleStyle.secondaryPreferredLanguage }
                .distinctUntilChanged(),
        ) { tts, (preferredLang, secondaryLang) ->
            tts.toSubtitleTtsConfig(
                preferredSubtitleLanguage = preferredLang,
                secondarySubtitleLanguage = secondaryLang,
            )
        }
            .distinctUntilChanged()
            .collect { config ->
                _uiState.update { it.copy(ttsConfig = config) }
                if (!isUsingMpvEngine()) {
                    _exoPlayer?.let { player ->
                        val desiredSkipSilence = currentPlayerSettingsForReport.skipSilence && !config.enabled
                        if (player.skipSilenceEnabled != desiredSkipSilence) {
                            player.skipSilenceEnabled = desiredSkipSilence
                        }
                    }
                }
                val routeSignature = config.shouldForceStereoDownmix to config.shouldUseSurroundAc3Mix
                val routeChanged = previousRouteSignature != null &&
                    previousRouteSignature != routeSignature
                val desiredExoStereo = if (_exoPlayer != null && !isUsingMpvEngine()) {
                    resolveEffectiveStereoAudioConfig(config)
                } else {
                    null
                }
                val sinkDesynced = desiredExoStereo != null && (
                    ttsAudioSink?.isTtsForceStereoPcm() != desiredExoStereo.forceStereoForTts ||
                        ttsAudioSink?.isTtsAc3MixMode() != desiredExoStereo.ttsAc3SurroundMix ||
                        ttsStereoDownmixAudioProcessor.isEnabled() != desiredExoStereo.forceStereoForTts ||
                        ttsStereoDownmixAudioProcessor.isDuckingEnabled() != (config.enabled && !desiredExoStereo.ttsAc3SurroundMix)
                    )
                previousRouteSignature = routeSignature
                if (isReleasingPlayer) return@collect
                if (routeChanged || sinkDesynced) {
                    if (isUsingMpvEngine()) {
                        subtitleTtsCoordinator.setPcmSink(null)
                        applyEffectiveMpvAudioStereoModeInPlace("tts_toggle")
                    } else if (_exoPlayer != null) {
                        applyEffectiveAudioStereoModeInPlace("tts_toggle")
                    }
                } else if (!isUsingMpvEngine() &&
                    (config.shouldUseSurroundAc3Mix ||
                        ttsAudioSink?.isTtsAc3MixMode() == true ||
                        FfmpegTtsAc3Bridge.isTtsAc3MixActive(ffmpegAudioRenderer))
                ) {
                    val ac3MixEnabled = ttsAudioSink?.isTtsAc3MixMode() == true ||
                        FfmpegTtsAc3Bridge.isTtsAc3MixActive(ffmpegAudioRenderer)
                    // Live slider update for voice/center/surround gains without interrupting playback.
                    val applied = FfmpegTtsAc3Bridge.setTtsMixConfig(
                        renderer = ffmpegAudioRenderer,
                        enabled = ac3MixEnabled,
                        voiceGain = config.voiceVolume,
                        centerDuckGain = config.movieVolume,
                        surroundDuckGain = config.surroundDuckVolume
                    )
                    Log.d(
                        PlayerRuntimeController.TAG,
                        "TTS_MIX_GAINS: applied=$applied enabled=$ac3MixEnabled " +
                            "voice=${config.voiceVolume} center=${config.movieVolume} " +
                            "surround=${config.surroundDuckVolume} " +
                            "ac3Active=${FfmpegTtsAc3Bridge.isTtsAc3MixActive(ffmpegAudioRenderer)}"
                    )
                }
            }
    }

    scope.launch {
        AutoSyncPreferences.enabled
            .collect { enabled ->
                if (!enabled) {
                    invalidateAutomaticSubtitleSyncUserIntent()
                    revertSidecarAutoSyncTimeline()
                }
            }
    }

    scope.launch {
        subtitleTtsCoordinator.availability.collect { availability ->
            _uiState.update { it.copy(ttsAvailability = availability) }
        }
    }

    scope.launch {
        subtitleTtsCoordinator.voices.collect { voices ->
            _uiState.update { it.copy(ttsVoices = voices) }
        }
    }

    scope.launch {
        subtitleCueTracker.state.collect { cueState ->
            val text = if (cueState.visible) cueState.text else ""
            subtitleTtsCoordinator.onSubtitleCueChanged(text, cueState.timingContext)
        }
    }

    scope.launch {
        PlayerTtsVolumeDuckingPolicy.duckingRequests(
            isSpeaking = subtitleTtsCoordinator.isSpeaking,
            movieVolume = _uiState.map { it.ttsConfig.movieVolume }
        ).collect { (isSpeaking, movieVolume) ->
            val isPassthrough = if (isUsingMpvEngine()) {
                mpvView?.isAudioPassthroughActiveNow() == true
            } else {
                (ttsAudioSink?.isDirectPlaybackActive() == true) ||
                    (surroundIecAudioSink?.isIecHbrActive() == true)
            }
            if (_uiState.value.isDirectPassthroughActive != isPassthrough) {
                _uiState.update { it.copy(isDirectPassthroughActive = isPassthrough) }
            }
            val isNativeAc3TtsMixActive = !isUsingMpvEngine() &&
                FfmpegTtsAc3Bridge.isTtsAc3MixActive(ffmpegAudioRenderer)
            val duckingScale = if (isNativeAc3TtsMixActive) {
                1f
            } else {
                PlayerTtsVolumeDuckingPolicy.resolveDuckingVolumeScale(
                    isSpeaking = isSpeaking,
                    isDirectPassthroughActive = isPassthrough,
                    configuredMovieVolume = movieVolume
                )
            }
            applyExoTtsDuckingScale(_exoPlayer, duckingScale)
            mpvView?.applyAudioOutputLevel(duckingVolumeScale = duckingScale)
        }
    }

    scope.launch {
        _uiState.map { it.shouldHideVisualSubtitles }.distinctUntilChanged().collect { shouldHide ->
            exoSubtitleViewRef?.get()?.visibility = if (shouldHide) View.GONE else View.VISIBLE
            mpvView?.setTtsHideSubtitles(shouldHide)
        }
    }
}

/**
 * Pure playback-readiness gate for subtitle TTS so narration never speaks while the stream is
 * still loading, buffering, priming its first frame, paused, backgrounded, or waiting on a seek.
 */
internal fun shouldAllowTtsPlayback(
    isPlaying: Boolean,
    isBuffering: Boolean,
    hasRenderedFirstFrame: Boolean,
    hasVideoTrackOrUnknown: Boolean,
    hasPendingSeek: Boolean,
    isPositionFromRequestedMedia: Boolean,
    isReleasingPlayer: Boolean,
    isInBackground: Boolean,
): Boolean {
    if (isReleasingPlayer || isInBackground) return false
    if (!isPlaying || isBuffering) return false
    if (hasPendingSeek) return false
    if (!isPositionFromRequestedMedia) return false
    if (hasVideoTrackOrUnknown && !hasRenderedFirstFrame) return false
    return true
}

internal fun PlayerRuntimeController.syncTtsPlaybackActive() {
    val hasPendingSeek = _uiState.value.pendingSeekPosition != null || pendingResumeProgress != null
    val active = if (isUsingMpvEngine()) {
        val view = mpvView
        if (view == null) {
            false
        } else {
            shouldAllowTtsPlayback(
                isPlaying = view.isPlayingNow(),
                isBuffering = view.isPausedForCacheNow() || view.isCoreIdleNow(),
                hasRenderedFirstFrame = hasRenderedFirstFrame,
                hasVideoTrackOrUnknown = true,
                hasPendingSeek = hasPendingSeek,
                isPositionFromRequestedMedia = view.isPositionFromRequestedMedia(),
                isReleasingPlayer = isReleasingPlayer,
                isInBackground = isInBackground,
            )
        }
    } else {
        val player = _exoPlayer
        if (player == null) {
            false
        } else {
            shouldAllowTtsPlayback(
                isPlaying = player.isPlaying,
                isBuffering = player.playbackState != Player.STATE_READY,
                hasRenderedFirstFrame = hasRenderedFirstFrame,
                hasVideoTrackOrUnknown = player.currentTracks.groups.isEmpty() || currentStreamHasVideoTrack,
                hasPendingSeek = hasPendingSeek,
                isPositionFromRequestedMedia = true,
                isReleasingPlayer = isReleasingPlayer,
                isInBackground = isInBackground,
            )
        }
    }
    subtitleTtsCoordinator.setPlaybackActive(active)
}
