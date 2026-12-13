package com.nuvio.tv.ui.screens.player

import android.util.Log
import com.nuvio.tv.R
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull

private const val TAG = "PlayerTorrServer"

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
