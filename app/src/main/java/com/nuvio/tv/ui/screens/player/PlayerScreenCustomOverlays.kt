package com.nuvio.tv.ui.screens.player

import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.zIndex
import com.nuvio.tv.R
import com.nuvio.tv.data.local.InternalPlayerEngine
import com.nuvio.tv.ui.components.TorrentFilePickerDialog
import com.nuvio.tv.ui.theme.NuvioTheme

/**
 * Isolated custom overlay hosts for [PlayerScreen]:
 * - [PlayerLoadingOverlayHost] (streaming-stats scoped recomposition)
 * - [PlayerTorrentOverlayHost] (torrent speed/peer scoped recomposition)
 * - [PlayerCustomOverlays] (Playback Stats HUD, Offline Subtitle TTS overlay, TorrServer file picker)
 */
@Composable
internal fun PlayerLoadingOverlayHost(
    visible: Boolean,
    backdropUrl: String?,
    logoUrl: String?,
    title: String,
    isEpisodeAutoPlaySearching: Boolean,
    showPlayerLoadingStatus: Boolean,
    isTorrentStream: Boolean,
    loadingMessage: String?,
    loadingProgress: Float?,
    viewModel: PlayerViewModel,
    modifier: Modifier = Modifier
) {
    val hasLoadedBytes = if (visible && !isEpisodeAutoPlaySearching && !showPlayerLoadingStatus && !isTorrentStream) {
        viewModel.streamingStats.collectAsState().value.streamLoadedBytes > 0L
    } else {
        false
    }
    LoadingOverlay(
        visible = visible,
        backdropUrl = backdropUrl,
        logoUrl = logoUrl,
        title = title,
        message = if (isEpisodeAutoPlaySearching) {
            stringResource(R.string.stream_finding_source).takeIf { showPlayerLoadingStatus }
        } else {
            loadingMessage.takeIf { showPlayerLoadingStatus || isTorrentStream || hasLoadedBytes }
        },
        progress = loadingProgress.takeUnless { isEpisodeAutoPlaySearching },
        modifier = modifier
    )
}

@Composable
internal fun PlayerTorrentOverlayHost(
    visible: Boolean,
    viewModel: PlayerViewModel,
    modifier: Modifier = Modifier
) {
    val stats = if (visible) {
        viewModel.streamingStats.collectAsState().value
    } else {
        PlayerStreamingStatsState()
    }
    TorrentOverlay(
        visible = visible,
        downloadSpeed = stats.torrentDownloadSpeed,
        uploadSpeed = stats.torrentUploadSpeed,
        peers = stats.torrentPeers,
        seeds = stats.torrentSeeds,
        totalProgress = stats.torrentTotalProgress,
        modifier = modifier
    )
}

@Composable
internal fun BoxScope.PlayerCustomOverlays(
    uiState: PlayerUiState,
    postPlayVisible: Boolean,
    viewModel: PlayerViewModel,
    playerControlsDim: Modifier
) {
    PlaybackStatsOverlay(
        visible = uiState.showPlaybackStats && uiState.error == null &&
            !uiState.showLoadingOverlay && !postPlayVisible,
        viewModel = viewModel,
        modifier = Modifier
            .align(Alignment.TopEnd)
            .padding(top = NuvioTheme.spacing.xl, end = NuvioTheme.spacing.xl)
            .zIndex(2.76f)
            .then(playerControlsDim)
    )

    SubtitleTtsOverlay(
        visible = uiState.showTtsOverlay,
        config = uiState.ttsConfig,
        availability = uiState.ttsAvailability,
        voices = uiState.ttsVoices,
        onEnabledChange = { viewModel.onEvent(PlayerEvent.OnSetTtsEnabled(it)) },
        onVoiceSelected = { viewModel.onEvent(PlayerEvent.OnSetTtsVoiceName(it)) },
        onAllowNetworkVoiceFallbackChange = { viewModel.onEvent(PlayerEvent.OnSetTtsAllowNetworkVoiceFallback(it)) },
        onMovieVolumeChange = { viewModel.onEvent(PlayerEvent.OnSetTtsMovieVolume(it)) },
        onVoiceVolumeChange = { viewModel.onEvent(PlayerEvent.OnSetTtsVoiceVolume(it)) },
        onBaseSpeedChange = { viewModel.onEvent(PlayerEvent.OnSetTtsBaseSpeed(it)) },
        onPitchChange = { viewModel.onEvent(PlayerEvent.OnSetTtsPitch(it)) },
        onAutoSpeedEnabledChange = { viewModel.onEvent(PlayerEvent.OnSetTtsAutoSpeedEnabled(it)) },
        onMaxAutoSpeedChange = { viewModel.onEvent(PlayerEvent.OnSetTtsMaxAutoSpeed(it)) },
        onWaitForCueCompletionChange = { viewModel.onEvent(PlayerEvent.OnSetTtsWaitForCueCompletion(it)) },
        onTransliterateEnglishNamesChange = { viewModel.onEvent(PlayerEvent.OnSetTtsTransliterateEnglishNames(it)) },
        onHideSubtitlesChange = { viewModel.onEvent(PlayerEvent.OnSetTtsHideSubtitlesWhenEnabled(it)) },
        onAutoStereoDownmixChange = { viewModel.onEvent(PlayerEvent.OnSetTtsAutoStereoDownmix(it)) },
        supportsSurroundAc3Mix = uiState.internalPlayerEngine != InternalPlayerEngine.MVP_PLAYER,
        isSurroundAc3MixActiveNow = uiState.isTtsAc3MixActiveNow,
        onSurroundAc3MixChange = { viewModel.onEvent(PlayerEvent.OnSetTtsSurroundAc3MixEnabled(it)) },
        onSurroundDuckVolumeChange = { viewModel.onEvent(PlayerEvent.OnSetTtsSurroundDuckVolume(it)) },
        onSurroundLeadMsChange = { viewModel.onEvent(PlayerEvent.OnSetTtsSurroundLeadMs(it)) },
        onPreviewVoice = { viewModel.onEvent(PlayerEvent.OnPreviewTtsVoice()) },
        onOpenVoiceInstaller = { viewModel.onEvent(PlayerEvent.OnOpenTtsVoiceInstaller) },
        onDismiss = { viewModel.onEvent(PlayerEvent.OnDismissTransientOverlay) },
        modifier = Modifier
            .fillMaxSize()
            .zIndex(2.6f)
            .then(playerControlsDim)
    )

    if (uiState.showTorrentFilePicker) {
        TorrentFilePickerDialog(
            title = uiState.torrentFilePickerTitle,
            isLoading = uiState.torrentFilePickerLoading,
            error = uiState.torrentFilePickerError,
            files = uiState.torrentFilePickerFiles,
            targetSeason = uiState.torrentFilePickerTargetSeason ?: uiState.episodesSelectedSeason ?: uiState.currentSeason,
            targetEpisode = uiState.torrentFilePickerTargetEpisode ?: uiState.currentEpisode,
            contentType = uiState.contentType,
            onFileSelected = { fileId ->
                viewModel.onEvent(PlayerEvent.OnTorrentFileSelected(fileId))
            },
            onDismiss = {
                viewModel.onEvent(PlayerEvent.OnDismissTorrentFilePicker)
            }
        )
    }
}
