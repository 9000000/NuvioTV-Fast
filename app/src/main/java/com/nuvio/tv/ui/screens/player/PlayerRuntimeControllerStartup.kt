package com.nuvio.tv.ui.screens.player

import android.app.Activity
import android.os.SystemClock
import android.util.Log
import com.nuvio.tv.R
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.lang.ref.WeakReference

internal fun PlayerRuntimeController.attachHostActivity(activity: Activity?) {
    hostActivityRef = activity?.let { WeakReference(it) }
}

internal fun PlayerRuntimeController.startInitialPlaybackIfNeeded() {
    if (initialPlaybackStarted) return

    initialPlaybackStarted = true
    streamCacheKey?.let { key ->
        streamFallbackSession = com.nuvio.tv.core.player.StreamFallbackHandoff.take(key, profileId, initialStreamUrl)
            ?: com.nuvio.tv.core.player.StreamFallbackHandoff.take(key, profileId, currentStreamUrl)
    }

    val bg = navigationArgs.bingeGroup
    val cid = contentId
    if (cid != null && bg != null) {
        scope.launch(kotlinx.coroutines.NonCancellable) {
            val existingFilename = bingeGroupCacheDataStore.getFilename(cid)
            val existingInfoHash = bingeGroupCacheDataStore.getInfoHash(cid)
            bingeGroupCacheDataStore.replace(cid, bg, existingFilename, existingInfoHash)
        }
    }

    // [CUSTOM-HOOK: torrserver]
    val isTorrServer = navigationArgs.addonName == com.nuvio.tv.core.torrent.TorrServerStreamProvider.PROVIDER_NAME ||
        PlayerStreamUrlPolicy.isTorrServerUrl(currentStreamUrl)
    val effectiveInfoHash = navigationArgs.infoHash
        ?: if (initialStreamUrl.startsWith("torrent://")) {
            initialStreamUrl.removePrefix("torrent://").substringBefore("/")
        } else if (isTorrServer) {
            extractTorrServerHashFromUrl(currentStreamUrl)
        } else {
            null
        }

    val clickElapsedMs = launchStartedAtElapsedMs
        ?.let { (SystemClock.elapsedRealtime() - it).coerceAtLeast(0L) }
        ?: -1L
    queuePlaybackRawEventLine(
        "PLAYER_START_REQUEST: clickElapsedMs=$clickElapsedMs host=${initialStreamUrl.safeStartupHost()} " +
            "contentId=${contentId ?: "n/a"} videoId=${currentVideoId ?: "n/a"} " +
            "S${currentSeason ?: "-"}E${currentEpisode ?: "-"} infoHash=${effectiveInfoHash != null} " +
            "startFromBeginning=${navigationArgs.startFromBeginning} streamName=${streamName ?: "n/a"}"
    )
    Log.d(
        "PlayerStartup",
        "startInitialPlayback: infoHash=$effectiveInfoHash host=${currentStreamUrl.safeStartupHost()} " +
            "urlHash=${currentStreamUrl.hashCode().toUInt().toString(16)}"
    )
    if (effectiveInfoHash != null && isTorrServer) {
        Log.d("PlayerStartup", "Starting remote TorrServer stream for $effectiveInfoHash: $currentStreamUrl")
        isTorrentStream = true
        isTorrServerStream = true
        _uiState.update {
            it.copy(
                isTorrentStream = true,
                isTorrServerStream = true,
                showLoadingOverlay = true,
                hideTorrentStats = false
            )
        }
        startRemoteTorrServerStatsPolling(effectiveInfoHash, currentStreamUrl)
        torrentStreamJob = scope.launch {
            val finalUrl = awaitRemoteTorrServerPreload(
                hash = effectiveInfoHash,
                streamUrl = currentStreamUrl
            )
            currentStreamUrl = finalUrl
            val authHeaders = if (currentHeaders.keys.none { it.equals("Authorization", ignoreCase = true) }) {
                currentHeaders + torrServerRemoteApi.resolveAuthHeaders(finalUrl)
            } else {
                currentHeaders
            }
            currentHeaders = authHeaders
            preparePlaybackBeforeStart(
                url = finalUrl,
                headers = authHeaders,
                loadSavedProgress = !navigationArgs.startFromBeginning
            )
        }
        return
    }
    if (effectiveInfoHash != null && !initialStreamUrl.startsWith("http")) {
        torrentStreamJob = scope.launch {
            try {
                Log.d("PlayerStartup", "Starting torrent stream for $effectiveInfoHash")
                observeTorrentState()
                val localUrl = startTorrentStream(
                    infoHash = effectiveInfoHash,
                    fileIdx = navigationArgs.fileIdx,
                    filename = navigationArgs.filename,
                    trackers = navigationArgs.torrentTrackers
                )
                Log.d("PlayerStartup", "Torrent stream ready: $localUrl")
                currentStreamUrl = localUrl
                currentHeaders = emptyMap()
                recordDistinctPluginPlay(
                    bingeGroup = navigationArgs.bingeGroup,
                    playbackIdentity = effectiveInfoHash
                )
                preparePlaybackBeforeStart(
                    url = localUrl,
                    headers = emptyMap(),
                    loadSavedProgress = true
                )
            } catch (e: kotlinx.coroutines.CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e("PlayerStartup", "Failed to start torrent", e)
                _uiState.update {
                    it.copy(
                        error = context.getString(
                            R.string.player_error_failed_start_torrent,
                            e.message ?: context.getString(R.string.error_unknown)
                        ),
                        showLoadingOverlay = false
                    )
                }
            }
        }
        return
    }

    preparePlaybackBeforeStart(
        url = currentStreamUrl,
        headers = currentHeaders,
        loadSavedProgress = !navigationArgs.startFromBeginning
    )
    recordDistinctPluginPlay(
        bingeGroup = navigationArgs.bingeGroup,
        playbackIdentity = navigationArgs.infoHash ?: initialStreamUrl
    )
}

internal fun PlayerRuntimeController.currentHostActivity(): Activity? {
    return hostActivityRef?.get()
}

private fun String.safeStartupHost(): String {
    return runCatching {
        android.net.Uri.parse(this).host ?: substringBefore("://").takeIf { it.isNotBlank() } ?: "unknown"
    }.getOrDefault("unknown")
}
