package com.nuvio.tv.ui.screens.player

import android.util.Log
import com.nuvio.tv.R
import com.nuvio.tv.core.torrent.TorrentState
import com.nuvio.tv.core.torrent.torrentInitialLoadingProgress
import com.nuvio.tv.domain.model.Stream
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

private const val TAG = "PlayerTorrent"
// [CUSTOM-HOOK: M04-TorrServer]
internal const val TORRENT_UI_STATS_UPDATE_INTERVAL_MS = 1_000L

internal fun shouldEmitTorrentPlaybackStats(
    nowMs: Long,
    lastUpdateMs: Long,
    messageChanged: Boolean
): Boolean = messageChanged || lastUpdateMs == 0L || (nowMs - lastUpdateMs) >= TORRENT_UI_STATS_UPDATE_INTERVAL_MS

internal suspend fun PlayerRuntimeController.startTorrentStream(
    infoHash: String,
    fileIdx: Int?,
    filename: String? = null,
    trackers: List<String> = emptyList()
): String {
    isTorrentStream = true
    currentInfoHash = infoHash
    currentFileIdx = fileIdx

    setLoadingStatus(
        phase = "torrent_starting_engine",
        message = context.getString(R.string.player_torrent_starting_engine),
        showOverlay = true
    )
    _uiState.update {
        it.copy(
            showLoadingOverlay = true,
            loadingMessage = context.getString(R.string.player_torrent_starting_engine),
            loadingProgress = null,
            isTorrentStream = true
        )
    }

    val effectiveFilename = filename ?: currentFilename
    return torrentService.startStream(infoHash, fileIdx, effectiveFilename, trackers)
}

internal fun PlayerRuntimeController.stopTorrentStream(keepTorrServerHash: String? = null) {
    torrentStreamJob?.cancel()
    torrentStreamJob = null
    torrentStateObserverJob?.cancel()
    torrentStateObserverJob = null

    if (isTorrentStream) {
        torrentService.stopStream()
        // [CUSTOM-HOOK: M04-TorrServer]
        currentInfoHash?.let { hash ->
            val keepSameTorrent = !keepTorrServerHash.isNullOrBlank() &&
                hash.equals(keepTorrServerHash, ignoreCase = true)
            if (!keepSameTorrent) {
                scope.launch(kotlinx.coroutines.NonCancellable + kotlinx.coroutines.Dispatchers.IO) {
                    torrServerRemoteApi.dropTorrent(hash)
                }
            }
        }
    }

    isTorrentStream = false
    isTorrServerStream = false
    currentInfoHash = null
    currentFileIdx = null
    _streamingStats.value = PlayerStreamingStatsState()
    lastTorrentUiStatsUpdateMs = 0L
}

internal fun PlayerRuntimeController.observeTorrentState() {
    torrentStateObserverJob?.cancel()
    torrentStateObserverJob = scope.launch {
        torrentService.state.collectLatest { torrentState ->
            when (torrentState) {
                is TorrentState.Idle -> Unit
                is TorrentState.Connecting -> onTorrentConnecting(torrentState)
                is TorrentState.Streaming -> onTorrentStreaming(torrentState)
                is TorrentState.Error -> {
                    Log.e(TAG, "Torrent error: ${torrentState.message}")
                    _streamingStats.update {
                        it.copy(torrentBufferingMessage = null, torrentBufferingProgress = 0f)
                    }
                    _uiState.update {
                        it.copy(
                            error = context.getString(R.string.player_error_torrent, torrentState.message),
                            showLoadingOverlay = false
                        )
                    }
                }
            }
        }
    }
}

private fun PlayerRuntimeController.onTorrentConnecting(torrentState: TorrentState.Connecting) {
    if (hasRenderedFirstFrame) return
    val phaseLabel = context.getString(
        when (torrentState.phase) {
            "add_magnet" -> R.string.player_torrent_fetching_metadata
            "prepare_stream", "attach_route" -> R.string.player_torrent_preparing_stream
            else -> R.string.player_torrent_starting_engine
        }
    )
    val message = if (_uiState.value.hideTorrentStats) {
        phaseLabel
    } else {
        context.getString(
            R.string.player_torrent_connecting_status,
            phaseLabel,
            context.getString(R.string.player_torrent_peer_info, torrentState.seeds, torrentState.peers),
            formatSpeed(context, torrentState.downloadSpeed)
        )
    }
    recordLoadingDiagnosticEvent(
        phase = "torrent_connecting_peers",
        message = message
    )
    _streamingStats.update {
        it.copy(torrentBufferingMessage = null, torrentBufferingProgress = 0f)
    }
    _uiState.update {
        it.copy(
            showLoadingOverlay = true,
            loadingMessage = message,
            loadingProgress = null
        )
    }
}

private fun PlayerRuntimeController.onTorrentStreaming(torrentState: TorrentState.Streaming) {
    val speed = formatSpeed(context, torrentState.downloadSpeed)
    val peerInfo = context.getString(R.string.player_torrent_peer_info, torrentState.seeds, torrentState.peers)
    val statsHidden = _uiState.value.hideTorrentStats

    if (!hasRenderedFirstFrame) {
        val bufferedAheadMs = _exoPlayer
            ?.let { player -> (player.bufferedPosition - player.currentPosition).coerceAtLeast(0L) }
            ?: 0L
        val progress = torrentInitialLoadingProgress(
            bufferedAheadMs = bufferedAheadMs,
            downloadedBytes = torrentState.downloadedBytes,
            deliveredBytes = torrentState.deliveredBytes
        )
        val message = if (statsHidden) {
            null
        } else {
            context.getString(
                R.string.player_torrent_loading_status,
                formatMB(context, torrentState.loadedBytes),
                peerInfo,
                speed
            )
        }
        recordLoadingDiagnosticEvent(
            phase = "torrent_preloading",
            message = message,
            progress = progress,
            detail = "${torrentState.seeds}/${torrentState.peers}"
        )
        _streamingStats.update {
            it.copy(
                torrentDownloadSpeed = torrentState.downloadSpeed,
                torrentUploadSpeed = torrentState.uploadSpeed,
                torrentPeers = torrentState.peers,
                torrentSeeds = torrentState.seeds,
                torrentBufferProgress = torrentState.bufferProgress,
                torrentTotalProgress = torrentState.totalProgress,
                torrentBufferingMessage = null
            )
        }
        _uiState.update {
            it.copy(
                showLoadingOverlay = true,
                loadingMessage = message,
                loadingProgress = progress
            )
        }
    } else {
        val currentState = _uiState.value
        val currentStats = _streamingStats.value
        val isBuffering = currentState.isBuffering
        val statsOverlayVisible = currentState.showTorrentStats && !statsHidden
        if (!isBuffering && !statsOverlayVisible && currentStats.torrentBufferingMessage == null) {
            return
        }
        val message = if (isBuffering && !statsHidden) {
            context.getString(R.string.player_torrent_status, peerInfo, speed)
        } else {
            null
        }
        val nowMs = System.currentTimeMillis()
        val messagePresenceChanged = (message == null) != (currentStats.torrentBufferingMessage == null)
        if (!shouldEmitTorrentPlaybackStats(nowMs, lastTorrentUiStatsUpdateMs, messagePresenceChanged)) {
            return
        }
        lastTorrentUiStatsUpdateMs = nowMs
        if (currentState.loadingProgress != null) {
            _uiState.update { it.copy(loadingProgress = null) }
        }
        _streamingStats.update {
            it.copy(
                torrentDownloadSpeed = torrentState.downloadSpeed,
                torrentUploadSpeed = torrentState.uploadSpeed,
                torrentPeers = torrentState.peers,
                torrentSeeds = torrentState.seeds,
                torrentBufferProgress = torrentState.bufferProgress,
                torrentTotalProgress = torrentState.totalProgress,
                torrentBufferingMessage = message
            )
        }
    }
}

internal fun PlayerRuntimeController.launchTorrentSourceStream(
    stream: Stream,
    infoHash: String,
    loadSavedProgress: Boolean
) {
    torrentStreamJob?.cancel()
    torrentStreamJob = scope.launch {
        try {
            observeTorrentState()

            currentTorrentSources = stream.sources
            val trackers = stream.sources
                ?.filter { it.startsWith("tracker:") }
                ?.map { it.removePrefix("tracker:") }
                ?: emptyList()
            val localUrl = startTorrentStream(
                infoHash = infoHash,
                fileIdx = stream.getEffectiveFileIdx(),
                filename = stream.behaviorHints?.filename,
                trackers = trackers
            )

            currentStreamUrl = localUrl
            currentHeaders = emptyMap()
            currentClearKeys = null
            currentStreamMimeType = null
            recordDistinctPluginPlay(
                bingeGroup = stream.behaviorHints?.bingeGroup ?: currentStreamBingeGroup,
                playbackIdentity = infoHash
            )

            preparePlaybackBeforeStart(
                url = localUrl,
                headers = emptyMap(),
                loadSavedProgress = loadSavedProgress
            )
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "Failed to start torrent stream", e)
            _uiState.update {
                it.copy(
                    error = context.getString(
                        R.string.player_error_failed_start_torrent,
                        e.message ?: context.getString(R.string.error_unknown)
                    ),
                    showLoadingOverlay = false,
                    loadingProgress = null
                )
            }
        }
    }
}

internal fun formatSpeed(context: android.content.Context, bytesPerSec: Long): String {
    val bitsPerSec = bytesPerSec * 8.0
    return when {
        bitsPerSec >= 1_000_000.0 -> context.getString(
            R.string.unit_speed_mb_s,
            String.format(java.util.Locale.US, "%.1f", bitsPerSec / 1_000_000.0)
        )
        bitsPerSec >= 1_000.0 -> context.getString(
            R.string.unit_speed_kb_s,
            String.format(java.util.Locale.US, "%.0f", bitsPerSec / 1_000.0)
        )
        else -> context.getString(R.string.unit_speed_b_s, bitsPerSec.toLong())
    }
}

internal fun formatMB(context: android.content.Context, bytes: Long): String =
    context.getString(R.string.unit_size_mb, String.format("%.1f", bytes / 1_048_576.0))
