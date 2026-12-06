package com.nuvio.tv.ui.screens.player

import android.util.Log
import com.nuvio.tv.R
import com.nuvio.tv.core.torrent.TorrentState
import com.nuvio.tv.core.torrent.torrentInitialLoadingProgress
import com.nuvio.tv.domain.model.Stream
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull

private const val TAG = "PlayerTorrent"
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

internal fun PlayerRuntimeController.stopTorrentStream() {
    torrentStreamJob?.cancel()
    torrentStreamJob = null
    torrentStateObserverJob?.cancel()
    torrentStateObserverJob = null

    if (isTorrentStream) {
        torrentService.stopStream()
        currentInfoHash?.let { hash ->
            scope.launch(kotlinx.coroutines.NonCancellable + kotlinx.coroutines.Dispatchers.IO) {
                torrServerRemoteApi.dropTorrent(hash)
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

private fun formatSpeed(context: android.content.Context, bytesPerSec: Long): String {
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

private fun formatMB(context: android.content.Context, bytes: Long): String =
    context.getString(R.string.unit_size_mb, String.format("%.1f", bytes / 1_048_576.0))

/**
 * Starts remote TorrServer stats polling.
 * Reuses the existing TorrentOverlay and loading progress logic.
 */
internal fun PlayerRuntimeController.startRemoteTorrServerStatsPolling(
    hash: String,
    streamUrl: String
) {
    torrentStateObserverJob?.cancel()
    isTorrentStream = true
    isTorrServerStream = true
    currentInfoHash = hash

    val serverUrl = runCatching {
        val uri = android.net.Uri.parse(streamUrl)
        "${uri.scheme}://${uri.host}${if (uri.port != -1) ":${uri.port}" else ""}"
    }.getOrNull()

    _uiState.update {
        it.copy(
            isTorrentStream = true,
            isTorrServerStream = true,
            showLoadingOverlay = true
        )
    }

    torrentStateObserverJob = scope.launch {
        var lastLoadingMessage: String? = null
        var lastLoadingProgress: Float? = -1f
        var lastDownloadSpeed = Long.MIN_VALUE
        var lastLoadedSize = Long.MIN_VALUE
        var lastBufferingMessage: String? = null
        var lastActivePeers = -1
        var lastConnectedSeeders = -1
        val hasPreloadParam = runCatching {
            val uri = android.net.Uri.parse(streamUrl)
            uri.queryParameterNames.any { it.equals("preload", ignoreCase = true) }
        }.getOrDefault(false)

        while (isActive) {
            try {
                val stats = torrServerRemoteApi.getTorrentDetails(hash, serverUrlOverride = serverUrl)
                if (stats != null) {
                    val statsHidden = _uiState.value.hideTorrentStats
                    val speed = formatSpeed(context, stats.downloadSpeed)
                    val peerInfo = context.getString(
                        R.string.player_torrent_peer_info,
                        stats.connectedSeeders,
                        stats.activePeers
                    )
                    val (message, progress) = formatTorrentLoadingDisplay(
                        context = context,
                        isPreloadActive = hasPreloadParam,
                        isPreloadReady = stats.isPreloadReady,
                        preloadProgress = stats.preloadProgress,
                        stat = stats.stat,
                        statString = stats.statString,
                        downloadSpeed = stats.downloadSpeed,
                        loadedSize = stats.loadedSize,
                        seeds = stats.connectedSeeders,
                        peers = stats.activePeers,
                        statsHidden = statsHidden
                    )

                    if (!hasRenderedFirstFrame) {
                        recordLoadingDiagnosticEvent(
                            phase = if (progress != null) "torrent_preloading" else "torrent_buffering",
                            message = message,
                            progress = progress ?: 0f
                        )
                        val changed = message != lastLoadingMessage ||
                            progress != lastLoadingProgress ||
                            stats.downloadSpeed != lastDownloadSpeed ||
                            stats.loadedSize != lastLoadedSize ||
                            stats.activePeers != lastActivePeers ||
                            stats.connectedSeeders != lastConnectedSeeders
                        if (changed) {
                            _streamingStats.update {
                                it.copy(
                                    torrentDownloadSpeed = stats.downloadSpeed,
                                    torrentUploadSpeed = stats.uploadSpeed,
                                    torrentPeers = stats.activePeers,
                                    torrentSeeds = stats.connectedSeeders,
                                    torrentBufferProgress = progress ?: 0f,
                                    torrentTotalProgress = progress ?: 0f,
                                    torrentBufferingMessage = null,
                                    streamDownloadSpeed = stats.downloadSpeed,
                                    streamLoadedBytes = stats.loadedSize
                                )
                            }
                            if (message != lastLoadingMessage || progress != lastLoadingProgress || !_uiState.value.showLoadingOverlay) {
                                _uiState.update {
                                    it.copy(
                                        isTorrentStream = true,
                                        isTorrServerStream = true,
                                        showLoadingOverlay = true,
                                        loadingMessage = message,
                                        loadingProgress = progress
                                    )
                                }
                            }
                            lastLoadingMessage = message
                            lastLoadingProgress = progress
                            lastDownloadSpeed = stats.downloadSpeed
                            lastLoadedSize = stats.loadedSize
                            lastActivePeers = stats.activePeers
                            lastConnectedSeeders = stats.connectedSeeders
                        }
                    } else {
                        val currentState = _uiState.value
                        val isBuffering = currentState.isBuffering
                        val statsOverlayVisible = currentState.showTorrentStats && !statsHidden
                        val rebufferingMessage = if (isBuffering && !statsHidden) {
                            context.getString(R.string.player_torrent_status, peerInfo, speed)
                        } else {
                            null
                        }

                        // Avoid redundant state updates during smooth playback; never mutate root _uiState
                        if (isBuffering || statsOverlayVisible || _streamingStats.value.torrentBufferingMessage != null) {
                            val changed = rebufferingMessage != lastBufferingMessage ||
                                stats.downloadSpeed != lastDownloadSpeed ||
                                stats.activePeers != lastActivePeers ||
                                stats.connectedSeeders != lastConnectedSeeders
                            if (changed) {
                                if (currentState.loadingProgress != null) {
                                    _uiState.update { it.copy(loadingProgress = null) }
                                }
                                _streamingStats.update {
                                    it.copy(
                                        torrentDownloadSpeed = stats.downloadSpeed,
                                        torrentUploadSpeed = stats.uploadSpeed,
                                        torrentPeers = stats.activePeers,
                                        torrentSeeds = stats.connectedSeeders,
                                        torrentBufferProgress = 0f,
                                        torrentTotalProgress = if (stats.torrentSize > 0L) {
                                            (stats.loadedSize.toFloat() / stats.torrentSize.toFloat()).coerceIn(0f, 1f)
                                        } else {
                                            0f
                                        },
                                        torrentBufferingMessage = rebufferingMessage,
                                        torrentBufferingProgress = 0f,
                                        bufferingMessage = rebufferingMessage,
                                        streamDownloadSpeed = stats.downloadSpeed,
                                        streamLoadedBytes = stats.loadedSize
                                    )
                                }
                                lastBufferingMessage = rebufferingMessage
                                lastDownloadSpeed = stats.downloadSpeed
                                lastActivePeers = stats.activePeers
                                lastConnectedSeeders = stats.connectedSeeders
                            }
                        }
                    }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.w(TAG, "Remote TorrServer stats polling error: ${e.message}")
            }
            val pollDelay = if (!hasRenderedFirstFrame) {
                1000L
            } else if (_uiState.value.isBuffering) {
                1000L
            } else {
                3000L
            }
            kotlinx.coroutines.delay(pollDelay)
        }
    }
}

internal suspend fun PlayerRuntimeController.awaitRemoteTorrServerPreload(
    hash: String,
    streamUrl: String
): String {
    val uri = runCatching { android.net.Uri.parse(streamUrl) }.getOrNull()
        ?: return streamUrl
    if (!uri.queryParameterNames.any { it.equals("preload", ignoreCase = true) }) {
        return streamUrl
    }

    val serverUrl = "${uri.scheme}://${uri.host}${if (uri.port != -1) ":${uri.port}" else ""}"
    var preloadHttpCompleted = false
    var preloadHttpBytesRead = 0L
    val preloadCall = torrServerRemoteApi.newStreamCall(streamUrl)
    val preloadJob = scope.launch(kotlinx.coroutines.Dispatchers.IO) {
        try {
            preloadCall.execute().use { response ->
                if (response.isSuccessful) {
                    val byteStream = response.body?.byteStream() ?: return@use
                    val buffer = ByteArray(16384)
                    while (isActive) {
                        val read = byteStream.read(buffer)
                        if (read == -1) break
                        preloadHttpBytesRead += read
                    }
                    preloadHttpCompleted = true
                    Log.d(TAG, "Remote TorrServer preload HTTP completed (bytesRead=$preloadHttpBytesRead)")
                } else {
                    Log.w(TAG, "Remote TorrServer preload request failed: ${response.code}")
                }
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.w(TAG, "Remote TorrServer preload request ended: ${e.message}")
        }
    }

    val startTime = System.currentTimeMillis()
    var pollCount = 0

    return try {
        val playbackUrl = withTimeoutOrNull(60_000L) {
            while (kotlinx.coroutines.currentCoroutineContext().isActive) {
                pollCount++
                val playbackTargetUrl = uri.toTorrServerPlaybackUrl()

                // If player has already started rendering frames, exit preload wait immediately
                if (hasRenderedFirstFrame) {
                    Log.d(TAG, "Player already rendered first frame; ending preload wait")
                    return@withTimeoutOrNull playbackTargetUrl
                }

                if (preloadHttpCompleted) {
                    Log.d(TAG, "Remote TorrServer preload HTTP stream finished; handing stream to player")
                    return@withTimeoutOrNull playbackTargetUrl
                }

                val stats = torrServerRemoteApi.getTorrentDetails(hash, serverUrlOverride = serverUrl)
                if (stats != null) {
                    // Ready at target preload threshold (95%)
                    if (stats.isPreloadReady) {
                        // User note: when starting, server may already be in active state.
                        // Ensure that on early polls (< 2 seconds), we only accept ready state
                        // if there is already substantial data buffered on the server.
                        val elapsedMs = System.currentTimeMillis() - startTime
                        val hasSufficientBuffer = stats.loadedSize >= 10_485_760L ||
                            stats.preloadedBytes >= 10_485_760L ||
                            (stats.preloadSize > 0 && stats.preloadedBytes >= stats.preloadSize * 95 / 100)
                        if (hasSufficientBuffer || elapsedMs >= 2000L || pollCount > 4) {
                            Log.d(
                                TAG,
                                "Remote TorrServer preload ready (95%): preloaded=${stats.preloadedBytes}, " +
                                    "preloadSize=${stats.preloadSize}, loaded=${stats.loadedSize}, stat=${stats.statString}"
                            )
                            return@withTimeoutOrNull playbackTargetUrl
                        } else {
                            Log.d(
                                TAG,
                                "Remote TorrServer server is active but buffer not yet sufficient; continuing preload wait..."
                            )
                        }
                    }
                }
                delay(500L)
            }
            null
        }

        if (playbackUrl == null) {
            Log.w(TAG, "Remote TorrServer preload status timeout; handing stream to player anyway")
        }
        playbackUrl ?: uri.toTorrServerPlaybackUrl()
    } finally {
        preloadCall.cancel()
        preloadJob.cancel()
    }
}

private fun formatTorrentLoadingDisplay(
    context: android.content.Context,
    isPreloadActive: Boolean,
    isPreloadReady: Boolean,
    preloadProgress: Float,
    stat: Int,
    statString: String?,
    downloadSpeed: Long,
    loadedSize: Long,
    seeds: Int,
    peers: Int,
    statsHidden: Boolean
): Pair<String?, Float?> {
    if (statsHidden) return Pair(null, null)
    val speed = formatSpeed(context, downloadSpeed)
    val peerInfo = context.getString(R.string.player_torrent_peer_info, seeds, peers)

    // Preload phase: only when preload is configured and not yet ready
    if (isPreloadActive && !isPreloadReady) {
        val percentStr = when {
            preloadProgress > 0f -> "${(preloadProgress * 100).toInt()}%"
            stat == 1 || stat == 2 -> cleanTorrServerStatString(statString) ?: "0%"
            else -> "0%"
        }
        val statusParts = listOfNotNull(
            percentStr,
            peerInfo,
            speed
        )
        return Pair(statusParts.joinToString(" · "), preloadProgress)
    }

    // Player buffering phase (preload completed or disabled):
    val message = if (loadedSize > 0) {
        context.getString(
            R.string.player_torrent_loading_status,
            formatMB(context, loadedSize),
            peerInfo,
            speed
        )
    } else {
        context.getString(R.string.player_torrent_status, peerInfo, speed)
    }
    return Pair(message, null)
}

internal fun cleanTorrServerStatString(statString: String?): String? {
    if (statString.isNullOrBlank()) return null
    // Extract percentage if available, e.g. "25%"
    val percentMatch = Regex("""\b(\d{1,3})%""").find(statString)
    if (percentMatch != null) {
        return "${percentMatch.groupValues[1]}%"
    }
    // Otherwise strip any seed/peer references (e.g. "peers: 12", "12 peers", "seeds: 5", "5 seeds")
    val stripped = statString
        .replace(Regex("""(?i)\(?(?:\d+[\s:]*(?:seeds?|peers?|s/p)|(?:seeds?|peers?|s/p)[\s:]*\d+|seeds?|peers?)\)?\s*"""), "")
        .trim(' ', '·', '-', '(', ')', ',', ':')
    return stripped.takeIf { it.isNotBlank() && it.any { ch -> ch.isLetterOrDigit() } }
}

private fun android.net.Uri.toTorrServerPlaybackUrl(): String {
    val builder = buildUpon().clearQuery()
    var hasPlay = false
    queryParameterNames
        .filterNot { it.equals("preload", ignoreCase = true) }
        .forEach { name ->
            if (name.equals("play", ignoreCase = true)) {
                hasPlay = true
            }
            getQueryParameters(name).forEach { value ->
                if (value.isNullOrEmpty()) {
                    builder.appendQueryParameter(name, "")
                } else {
                    builder.appendQueryParameter(name, value)
                }
            }
        }
    if (!hasPlay) {
        builder.appendQueryParameter("play", "")
    }
    return builder.build().toString()
        .replace("play=", "play")
        .replace("save=", "save")
        .replace("&&", "&")
        .trimEnd('&', '?')
}
