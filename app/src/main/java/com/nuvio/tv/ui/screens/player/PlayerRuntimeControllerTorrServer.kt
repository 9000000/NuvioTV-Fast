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

    val serverUrl = extractTorrServerServerBaseUrl(streamUrl)
        ?: runCatching {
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
                    val statsHidden = false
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

private const val TORRSERVER_PRELOAD_TIMEOUT_MS = 60_000L
private const val TORRSERVER_SAME_HASH_PRELOAD_TIMEOUT_MS = 25_000L
private val TORRSERVER_PRELOAD_QUERY_REGEX = Regex("""([?&])preload(?:=[^&]*)?(?=&|$)""", RegexOption.IGNORE_CASE)
private val TORRSERVER_PLAY_QUERY_REGEX = Regex("""[?&]play(?:=[^&]*)?(?=&|$)""", RegexOption.IGNORE_CASE)

internal fun hasTorrServerPreloadParam(streamUrl: String): Boolean =
    TORRSERVER_PRELOAD_QUERY_REGEX.containsMatchIn(streamUrl)

internal fun convertTorrServerPreloadUrlToPlayUrl(streamUrl: String): String {
    if (!hasTorrServerPreloadParam(streamUrl)) return streamUrl
    val withoutPreload = streamUrl
        .replace(Regex("""&preload(?:=[^&]*)?(?=&|$)""", RegexOption.IGNORE_CASE), "")
        .replace(Regex("""\?preload(?:=[^&]*)?&""", RegexOption.IGNORE_CASE), "?")
        .replace(Regex("""\?preload(?:=[^&]*)?$""", RegexOption.IGNORE_CASE), "")
    if (TORRSERVER_PLAY_QUERY_REGEX.containsMatchIn(withoutPreload)) {
        return withoutPreload
    }
    val separator = if (withoutPreload.contains('?')) '&' else '?'
    return "${withoutPreload}${separator}play"
}

internal suspend fun PlayerRuntimeController.awaitRemoteTorrServerPreload(
    hash: String,
    streamUrl: String,
    isSameHashFileSwitch: Boolean = false
): String {
    if (!hasTorrServerPreloadParam(streamUrl)) {
        return streamUrl
    }

    val playbackTargetUrl = convertTorrServerPreloadUrlToPlayUrl(streamUrl)
    val serverUrl = extractTorrServerServerBaseUrl(streamUrl)
        ?: runCatching {
            val uri = android.net.Uri.parse(streamUrl)
            "${uri.scheme}://${uri.host}${if (uri.port != -1) ":${uri.port}" else ""}"
        }.getOrNull()
    val preloadHttpCompleted = java.util.concurrent.atomic.AtomicBoolean(false)
    val preloadHttpFailed = java.util.concurrent.atomic.AtomicBoolean(false)
    var preloadHttpBytesRead = 0L
    val preloadCall = torrServerRemoteApi.newStreamCall(streamUrl)
    val preloadJob = scope.launch(kotlinx.coroutines.Dispatchers.IO) {
        try {
            preloadCall.execute().use { response ->
                if (response.isSuccessful) {
                    val byteStream = response.body?.byteStream()
                    if (byteStream != null) {
                        val buffer = ByteArray(16384)
                        while (isActive) {
                            val read = byteStream.read(buffer)
                            if (read == -1) break
                            preloadHttpBytesRead += read
                        }
                    }
                    preloadHttpCompleted.set(true)
                    Log.d(TAG, "Remote TorrServer preload HTTP completed (bytesRead=$preloadHttpBytesRead)")
                } else {
                    preloadHttpFailed.set(true)
                    Log.w(TAG, "Remote TorrServer preload request failed: ${response.code}")
                }
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            preloadHttpFailed.set(true)
            Log.w(TAG, "Remote TorrServer preload request ended: ${e.message}")
        }
    }

    val startTime = System.currentTimeMillis()
    val timeoutMs = if (isSameHashFileSwitch) {
        TORRSERVER_SAME_HASH_PRELOAD_TIMEOUT_MS
    } else {
        TORRSERVER_PRELOAD_TIMEOUT_MS
    }
    var pollCount = 0
    var sawTorrentPreloadState = false

    return try {
        val playbackUrl = withTimeoutOrNull(timeoutMs) {
            while (kotlinx.coroutines.currentCoroutineContext().isActive) {
                pollCount++

                // If player has already started rendering frames, exit preload wait immediately
                if (hasRenderedFirstFrame) {
                    Log.d(TAG, "Player already rendered first frame; ending preload wait")
                    return@withTimeoutOrNull playbackTargetUrl
                }

                if (preloadHttpCompleted.get()) {
                    Log.d(TAG, "Remote TorrServer preload HTTP finished cleanly; handing stream to player")
                    return@withTimeoutOrNull playbackTargetUrl
                }

                if (preloadHttpFailed.get()) {
                    Log.w(TAG, "Remote TorrServer preload HTTP failed; falling back to direct play URL")
                    return@withTimeoutOrNull playbackTargetUrl
                }

                val stats = torrServerRemoteApi.getTorrentDetails(hash, serverUrlOverride = serverUrl)
                if (stats != null) {
                    if (stats.stat == 2 || stats.statString?.contains("preload", ignoreCase = true) == true) {
                        sawTorrentPreloadState = true
                    }
                    if (isSameHashFileSwitch) {
                        // In TorrServer MatriX, PreloadedBytes = cache.GetState().Filled (torrent-wide),
                        // so switching index=1 -> index=2 immediately reports Ep 1's stale >=95% cache.
                        // Wait for HTTP preload completion or an observed TorrentPreload -> Working cycle
                        // so ExoPlayer/MPV never collides with TorrServer's uncancellable torr.Preload().
                        if (sawTorrentPreloadState && stats.stat == 3) {
                            Log.d(TAG, "Remote TorrServer same-hash preload transitioned Preload -> Working")
                            return@withTimeoutOrNull playbackTargetUrl
                        }
                    } else if (stats.isPreloadReady) {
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
                        }
                    }
                }
                delay(if (isSameHashFileSwitch) 250L else 500L)
            }
            null
        }

        if (playbackUrl == null) {
            Log.w(TAG, "Remote TorrServer preload status timeout; handing stream to player anyway")
        }
        playbackUrl ?: playbackTargetUrl
    } finally {
        if (!preloadHttpCompleted.get()) {
            preloadCall.cancel()
        }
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
