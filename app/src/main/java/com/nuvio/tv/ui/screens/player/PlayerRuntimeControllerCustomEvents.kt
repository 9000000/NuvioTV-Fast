package com.nuvio.tv.ui.screens.player

import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/**
 * Isolated handler for custom [PlayerEvent] variants (Offline TTS, Playback Stats HUD,
 * TorrServer file picker, AutoSync revert) and runtime snapshot builders.
 * Keeps upstream [PlayerRuntimeControllerPlaybackEvents] minimal-touch.
 */
internal fun PlayerRuntimeController.handleCustomPlayerEvent(event: PlayerEvent): Boolean {
    when (event) {
        PlayerEvent.OnRevertAutoSyncSubtitle -> {
            invalidateAutomaticSubtitleSyncUserIntent()
            if (revertSidecarAutoSyncTimeline()) {
                setSubtitleDelayMs(targetMs = 0, showOverlay = false)
            }
        }
        PlayerEvent.OnDismissTorrentFilePicker -> {
            dismissTorrentFilePicker()
        }
        is PlayerEvent.OnTorrentFileSelected -> {
            resolveTorrServerPlaybackAndSwitch(event.fileId)
        }
        is PlayerEvent.OnSetSubtitleOutlineWidth -> {
            scope.launch { playerSettingsDataStore.setSubtitleOutlineWidth(event.width) }
        }
        PlayerEvent.OnTogglePlaybackStats -> {
            _uiState.update { it.copy(showPlaybackStats = !it.showPlaybackStats) }
        }
        PlayerEvent.OnShowTtsOverlay -> {
            hideControlsJob?.cancel()
            cancelPauseOverlay()
            subtitleTtsCoordinator.refreshVoices()
            _uiState.update {
                it.copy(
                    showTtsOverlay = true,
                    showAudioOverlay = false,
                    showSubtitleOverlay = false,
                    showSubtitleStylePanel = false,
                    showMoreDialog = false,
                    showSubtitleTimingDialog = false,
                    showSubtitleDelayOverlay = false,
                    showSpeedDialog = false,
                    showControls = true
                )
            }
        }
        PlayerEvent.OnDismissTtsOverlay -> {
            _uiState.update { it.copy(showTtsOverlay = false) }
            scheduleHideControls()
        }
        is PlayerEvent.OnSetTtsEnabled -> {
            scope.launch { ttsSettingsDataStore.setTtsEnabled(event.enabled) }
        }
        is PlayerEvent.OnSetTtsVoiceName -> {
            scope.launch { ttsSettingsDataStore.setTtsVoiceName(event.voiceName) }
        }
        is PlayerEvent.OnSetTtsAllowNetworkVoiceFallback -> {
            scope.launch { ttsSettingsDataStore.setTtsAllowNetworkVoiceFallback(event.allowed) }
        }
        is PlayerEvent.OnSetTtsMovieVolume -> {
            scope.launch { ttsSettingsDataStore.setTtsMovieVolume(event.volume) }
        }
        is PlayerEvent.OnSetTtsVoiceVolume -> {
            scope.launch { ttsSettingsDataStore.setTtsVoiceVolume(event.volume) }
        }
        is PlayerEvent.OnSetTtsBaseSpeed -> {
            scope.launch { ttsSettingsDataStore.setTtsBaseSpeed(event.speed) }
        }
        is PlayerEvent.OnSetTtsPitch -> {
            scope.launch { ttsSettingsDataStore.setTtsPitch(event.pitch) }
        }
        is PlayerEvent.OnSetTtsAutoSpeedEnabled -> {
            scope.launch { ttsSettingsDataStore.setTtsAutoSpeedEnabled(event.enabled) }
        }
        is PlayerEvent.OnSetTtsMaxAutoSpeed -> {
            scope.launch { ttsSettingsDataStore.setTtsMaxAutoSpeed(event.maxSpeed) }
        }
        is PlayerEvent.OnSetTtsWaitForCueCompletion -> {
            scope.launch { ttsSettingsDataStore.setTtsWaitForCueCompletion(event.waitForCue) }
        }
        is PlayerEvent.OnSetTtsTransliterateEnglishNames -> {
            scope.launch { ttsSettingsDataStore.setTtsTransliterateEnglishNames(event.enabled) }
        }
        is PlayerEvent.OnSetTtsHideSubtitlesWhenEnabled -> {
            scope.launch { ttsSettingsDataStore.setTtsHideSubtitlesWhenEnabled(event.hideSubtitles) }
        }
        is PlayerEvent.OnSetTtsAutoStereoDownmix -> {
            scope.launch { ttsSettingsDataStore.setTtsAutoStereoDownmix(event.enabled) }
        }
        is PlayerEvent.OnSetTtsSurroundAc3MixEnabled -> {
            scope.launch { ttsSettingsDataStore.setTtsSurroundAc3MixEnabled(event.enabled) }
        }
        is PlayerEvent.OnSetTtsSurroundDuckVolume -> {
            scope.launch { ttsSettingsDataStore.setTtsSurroundDuckVolume(event.volume) }
        }
        is PlayerEvent.OnSetTtsSurroundLeadMs -> {
            scope.launch { ttsSettingsDataStore.setTtsSurroundLeadMs(event.leadMs) }
        }
        is PlayerEvent.OnPreviewTtsVoice -> {
            if (event.sampleText != null) {
                subtitleTtsCoordinator.previewVoice(sampleText = event.sampleText)
            } else {
                subtitleTtsCoordinator.previewVoice()
            }
        }
        PlayerEvent.OnOpenTtsVoiceInstaller -> {
            subtitleTtsCoordinator.openOfflineVoiceDataInstaller(context)
        }
        else -> return false
    }
    return true
}

internal data class PlaybackStatsRuntimeSnapshot(
    val streamInfo: StreamInfoData,
    val hudSample: PlayerPlaybackAnalyticsDiagnostics.HudSample,
    val audioRoute: AudioRouteSnapshot?,
    val audioJitter: AudioClockJitter?,
    val nativeAudioUnderruns: Int?,
    val backBufferMs: Int,
    val rebufferCount: Int,
    val rebufferTotalMs: Long,
    val useParallelConnections: Boolean,
    val parallelConnectionCount: Int,
    val parallelChunkSizeKb: Int
)

internal fun PlayerRuntimeController.buildPlaybackStatsRuntimeSnapshot(): PlaybackStatsRuntimeSnapshot {
    val sink = surroundIecAudioSink
    return PlaybackStatsRuntimeSnapshot(
        streamInfo = buildStreamInfoData(),
        hudSample = playbackAnalyticsDiagnostics.hudSample(),
        audioRoute = sink?.sampleAudioRoute(),
        audioJitter = sink?.audioClockJitter(),
        nativeAudioUnderruns = sink?.nativeAudioTrackUnderrunCount(),
        backBufferMs = effectiveBackBufferDurationMs,
        rebufferCount = rebufferCount,
        rebufferTotalMs = rebufferTotalMs,
        useParallelConnections = mediaSourceFactory.useParallelConnections,
        parallelConnectionCount = mediaSourceFactory.parallelConnectionCount,
        parallelChunkSizeKb = mediaSourceFactory.parallelChunkSizeKb
    )
}
