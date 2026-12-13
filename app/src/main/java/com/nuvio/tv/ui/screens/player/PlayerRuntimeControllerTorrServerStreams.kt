package com.nuvio.tv.ui.screens.player

import android.content.Intent
import android.net.Uri
import android.util.Log
import androidx.media3.common.util.UnstableApi
import com.nuvio.tv.core.debrid.DirectDebridPlayableResult
import com.nuvio.tv.core.network.NetworkResult
import com.nuvio.tv.core.player.NextEpisodeSelectionDecision
import com.nuvio.tv.core.player.NextEpisodeSourceMatcher
import com.nuvio.tv.core.player.NextEpisodeSourceReference
import com.nuvio.tv.core.player.StreamAutoPlaySelector
import com.nuvio.tv.core.player.StreamSpecFingerprint
import com.nuvio.tv.core.player.buildCurrentNextEpisodeSourceReference
import com.nuvio.tv.core.player.evaluateNextEpisodeSelection
import com.nuvio.tv.core.player.isPendingDebridCheck
import com.nuvio.tv.data.local.PlayerSettings
import com.nuvio.tv.data.local.StreamAutoPlayMode
import com.nuvio.tv.data.local.StreamAutoPlaySource
import com.nuvio.tv.domain.model.AddonStreams
import com.nuvio.tv.domain.model.Stream
import com.nuvio.tv.domain.model.scraperIdFromPluginBingeGroup
import com.nuvio.tv.domain.model.StreamDebridCacheState
import com.nuvio.tv.domain.model.Video
import com.nuvio.tv.core.torrent.TorrentEpisodeMatcher
import com.nuvio.tv.ui.components.SourceChipItem
import com.nuvio.tv.ui.components.SourceChipStatus
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.cancel
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.firstOrNull
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull


internal fun PlayerRuntimeController.prepareTorrServerFilePicker(
    stream: Stream,
    targetSeason: Int? = null,
    targetEpisode: Int? = null
) {
    torrentFilePickerJob?.cancel()
    _uiState.update {
        it.copy(
            showTorrentFilePicker = true,
            torrentFilePickerLoading = true,
            torrentFilePickerError = null,
            torrentFilePickerTitle = stream.name ?: stream.title ?: title ?: "",
            torrentFilePickerFiles = emptyList(),
            torrentFilePickerPendingStream = stream,
            torrentFilePickerPendingHash = stream.getEffectiveInfoHash(),
            torrentFilePickerTargetSeason = targetSeason,
            torrentFilePickerTargetEpisode = targetEpisode
        )
    }

    torrentFilePickerJob = scope.launch(Dispatchers.IO) {
        try {
            val magnet = stream.torrentMagnetUri()
                ?: stream.url?.takeIf { it.startsWith("magnet:", ignoreCase = true) }
                ?: stream.getEffectiveInfoHash()?.let { hash ->
                    val trackers = stream.sources
                        ?.filter { it.startsWith("tracker:") }
                        ?.map { it.removePrefix("tracker:") }
                        ?: emptyList()
                    val tr = trackers.joinToString("") { "&tr=$it" }
                    "magnet:?xt=urn:btih:$hash$tr"
                }

            if (magnet.isNullOrBlank()) {
                _uiState.update {
                    it.copy(
                        torrentFilePickerLoading = false,
                        torrentFilePickerError = "Không tìm thấy thông tin magnet/hash cho torrent này"
                    )
                }
                return@launch
            }

            val config = torrServerAddonConfig.config.first()
            val serverUrl = config.effectiveServerUrl

            val hash = torrServerRemoteApi.addTorrent(
                magnetLink = magnet,
                title = com.nuvio.tv.core.torrent.torrServerDisplayTitle(contentName ?: title),
                poster = poster,
                serverUrlOverride = serverUrl
            ) ?: stream.getEffectiveInfoHash()

            if (hash == null) {
                _uiState.update {
                    it.copy(
                        torrentFilePickerLoading = false,
                        torrentFilePickerError = "Không thể thêm torrent vào TorrServer"
                    )
                }
                return@launch
            }

            _uiState.update {
                it.copy(torrentFilePickerPendingHash = hash)
            }

            val deadline = System.currentTimeMillis() + 15_000L
            var files: List<com.nuvio.tv.core.torrent.TorrServerRemoteFile> = emptyList()
            var pollDelay = 250L

            while (isActive && System.currentTimeMillis() < deadline) {
                val details = torrServerRemoteApi.getTorrentDetails(hash, serverUrlOverride = serverUrl)
                if (details != null && details.files.isNotEmpty()) {
                    files = details.files
                    break
                }
                delay(pollDelay)
                pollDelay = (pollDelay * 2).coerceAtMost(1000L)
            }

            if (files.isEmpty()) {
                _uiState.update {
                    it.copy(
                        torrentFilePickerLoading = false,
                        torrentFilePickerError = "Quá thời gian tải danh sách file từ torrent"
                    )
                }
            } else {
                _uiState.update {
                    it.copy(
                        torrentFilePickerLoading = false,
                        torrentFilePickerFiles = files
                    )
                }
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(PlayerRuntimeController.TAG, "prepareTorrServerFilePicker error", e)
            _uiState.update {
                it.copy(
                    torrentFilePickerLoading = false,
                    torrentFilePickerError = e.message ?: "Lỗi tải danh sách file"
                )
            }
        }
    }
}

internal fun PlayerRuntimeController.dismissTorrentFilePicker() {
    torrentFilePickerJob?.cancel()
    torrentFilePickerJob = null
    _uiState.update {
        it.copy(
            showTorrentFilePicker = false,
            torrentFilePickerLoading = false,
            torrentFilePickerError = null,
            torrentFilePickerFiles = emptyList(),
            torrentFilePickerPendingStream = null,
            torrentFilePickerPendingHash = null,
            torrentFilePickerTargetSeason = null,
            torrentFilePickerTargetEpisode = null
        )
    }
}

internal fun PlayerRuntimeController.autoPlayTorrServerEpisode(
    stream: Stream,
    targetSeason: Int?,
    targetEpisode: Int?,
    forcedTargetVideo: Video?
) {
    scope.launch(Dispatchers.IO) {
        val magnet = stream.torrentMagnetUri()
            ?: stream.url?.takeIf { it.startsWith("magnet:", ignoreCase = true) }
            ?: stream.getEffectiveInfoHash()?.let { hash ->
                val trackers = stream.sources
                    ?.filter { it.startsWith("tracker:") }
                    ?.map { it.removePrefix("tracker:") }
                    ?: emptyList()
                val tr = trackers.joinToString("") { "&tr=$it" }
                "magnet:?xt=urn:btih:$hash$tr"
            }

        if (magnet.isNullOrBlank()) {
            withContext(Dispatchers.Main) {
                prepareTorrServerFilePicker(stream, targetSeason, targetEpisode)
            }
            return@launch
        }

        val config = torrServerAddonConfig.config.first()
        val serverUrl = config.effectiveServerUrl

        val hash = torrServerRemoteApi.addTorrent(
            magnetLink = magnet,
            title = com.nuvio.tv.core.torrent.torrServerDisplayTitle(contentName ?: title),
            poster = poster,
            serverUrlOverride = serverUrl
        ) ?: stream.getEffectiveInfoHash()

        if (hash == null) {
            withContext(Dispatchers.Main) {
                prepareTorrServerFilePicker(stream, targetSeason, targetEpisode)
            }
            return@launch
        }

        val deadline = System.currentTimeMillis() + 15_000L
        var files: List<com.nuvio.tv.core.torrent.TorrServerRemoteFile> = emptyList()
        var pollDelay = 250L

        while (isActive && System.currentTimeMillis() < deadline) {
            val details = torrServerRemoteApi.getTorrentDetails(hash, serverUrlOverride = serverUrl)
            if (details != null && details.files.isNotEmpty()) {
                files = details.files
                break
            }
            delay(pollDelay)
            pollDelay = (pollDelay * 2).coerceAtMost(1000L)
        }

        val fileId = TorrentEpisodeMatcher.selectBestMatchingFileId(
            files = files,
            requestedIdx = stream.getEffectiveFileIdx(),
            targetSeason = targetSeason,
            targetEpisode = targetEpisode
        )

        if (fileId == null) {
            withContext(Dispatchers.Main) {
                prepareTorrServerFilePicker(stream, targetSeason, targetEpisode)
            }
            return@launch
        }

        val selectedFile = files.firstOrNull { it.id == fileId }
        val streamUrl = torrServerRemoteApi.buildStreamUrl(
            serverUrl = serverUrl,
            magnetLink = magnet,
            fileIdx = fileId,
            preload = config.preload,
            save = config.saveToDb,
            gst = config.gst,
            hash = hash
        )
        val filename = selectedFile?.path?.substringAfterLast('/') ?: stream.behaviorHints?.filename

        withContext(Dispatchers.Main) {
            this@autoPlayTorrServerEpisode.switchToEpisodeStreamCommon(stream, forcedTargetVideo, showSourceIndicator = true)
            switchToTorrServerStream(
                stream = stream,
                streamUrl = streamUrl,
                infoHash = hash,
                fileIdx = fileId,
                filename = filename
            )
        }
    }
}

internal fun PlayerRuntimeController.resolveTorrServerPlaybackAndSwitch(fileId: Int) {
    val pendingStream = _uiState.value.torrentFilePickerPendingStream ?: return
    val hash = _uiState.value.torrentFilePickerPendingHash ?: pendingStream.getEffectiveInfoHash() ?: return
    val selectedFile = _uiState.value.torrentFilePickerFiles.firstOrNull { it.id == fileId }

    dismissTorrentFilePicker()

    scope.launch(Dispatchers.IO) {
        val config = torrServerAddonConfig.config.first()
        val serverUrl = config.effectiveServerUrl
        val magnet = pendingStream.torrentMagnetUri()
            ?: pendingStream.url?.takeIf { it.startsWith("magnet:", ignoreCase = true) }
            ?: "magnet:?xt=urn:btih:$hash"

        val streamUrl = torrServerRemoteApi.buildStreamUrl(
            serverUrl = serverUrl,
            magnetLink = magnet,
            fileIdx = fileId,
            preload = config.preload,
            save = config.saveToDb,
            gst = config.gst,
            hash = hash
        )
        val filename = selectedFile?.path?.substringAfterLast('/') ?: pendingStream.behaviorHints?.filename

        withContext(Dispatchers.Main) {
            switchToTorrServerStream(
                stream = pendingStream,
                streamUrl = streamUrl,
                infoHash = hash,
                fileIdx = fileId,
                filename = filename
            )
        }
    }
}

@androidx.annotation.OptIn(UnstableApi::class)
internal fun PlayerRuntimeController.switchToTorrServerStream(
    stream: Stream,
    streamUrl: String,
    infoHash: String,
    fileIdx: Int,
    filename: String?
) {
    sourceStreamsScope?.cancel()
    sourceStreamsScope = null
    sourceStreamsJob = null
    stopTorrentStream()
    nextEpisodeAutoPlayJob?.cancel()
    nextEpisodeAutoPlayJob = null
    flushPlaybackSnapshotForSwitchOrExit()
    resetLoadingOverlayForNewStream()
    releasePlayer(flushPlaybackState = false)
    hasRetriedCurrentStreamAfter416 = false
    errorRetryCount = 0
    subtitleDisabledByPersistedPreference = false
    subtitleAddonRestoredByPersistedPreference = false
    pendingRestoredAddonSubtitle = null
    lastSavedPosition = 0L

    isTorrentStream = true
    _uiState.update {
        it.copy(
            isBuffering = true,
            error = null,
            currentStreamName = stream.name ?: stream.addonName,
            currentStreamUrl = streamUrl,
            currentStreamInfoHash = infoHash,
            currentStreamFileIdx = fileIdx,
            currentStreamAddonName = com.nuvio.tv.core.torrent.TorrServerStreamProvider.PROVIDER_NAME,
            audioTracks = emptyList(),
            subtitleTracks = emptyList(),
            selectedAudioTrackIndex = -1,
            selectedSubtitleTrackIndex = -1,
            showSourcesPanel = false,
            showEpisodesPanel = false,
            isLoadingSourceStreams = false,
            sourceStreamsError = null,
            isTorrentStream = true,
            isTorrServerStream = true,
            showLoadingOverlay = true,
            hideTorrentStats = false
        )
    }
    isTorrServerStream = true
    applyStreamMetadata(stream)
    currentFilename = filename ?: stream.behaviorHints?.filename ?: navigationArgs.filename
    currentStreamUrl = streamUrl
    currentHeaders = emptyMap()
    showStreamSourceIndicator(stream)
    resetPostPlayOverlayState(clearEpisode = false)
    startRemoteTorrServerStatsPolling(infoHash, streamUrl)
    scope.launch {
        val finalUrl = awaitRemoteTorrServerPreload(
            hash = infoHash,
            streamUrl = streamUrl
        )
        currentStreamUrl = finalUrl
        preparePlaybackBeforeStart(
            url = finalUrl,
            headers = emptyMap(),
            loadSavedProgress = true
        )
    }
    persistSelectedStreamForReuse(
        stream = stream,
        url = streamUrl,
        headers = emptyMap()
    )
}

