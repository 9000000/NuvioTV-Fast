package com.nuvio.tv.ui.screens.stream

import android.content.Context
import android.util.Log
import com.nuvio.tv.R
import com.nuvio.tv.core.torrent.TorrServerAddonConfig
import com.nuvio.tv.core.torrent.TorrServerAddonConfigData
import com.nuvio.tv.core.torrent.TorrServerPackSessionCache
import com.nuvio.tv.core.torrent.TorrServerRemoteApi
import com.nuvio.tv.core.torrent.TorrServerRemoteFile
import com.nuvio.tv.core.torrent.TorrServerStreamProvider
import com.nuvio.tv.core.torrent.TorrentEpisodeMatcher
import com.nuvio.tv.core.torrent.torrServerDisplayTitle
import com.nuvio.tv.domain.model.Stream
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * Isolated TorrServer resolution and file-picker controller for [StreamScreenViewModel].
 */
internal class StreamTorrServerDelegate(
    private val context: Context,
    private val scope: CoroutineScope,
    private val torrServerRemoteApi: TorrServerRemoteApi,
    private val torrServerAddonConfig: TorrServerAddonConfig,
    private val title: String,
    private val contentName: String?,
    private val poster: String?,
    private val season: Int?,
    private val episode: Int?,
    private val uiStateProvider: () -> StreamScreenUiState,
    private val updateUiState: ((StreamScreenUiState) -> StreamScreenUiState) -> Unit,
    private val buildBasePlaybackInfo: (Stream) -> StreamPlaybackInfo,
    private val preparePlaybackForStream: suspend (Double) -> Unit
) {
    companion object {
        private const val TAG = "StreamTorrServer"
    }

    @Volatile
    var configData: TorrServerAddonConfigData = TorrServerAddonConfigData()
    private var torrentFilePickerJob: Job? = null

    fun isTorrServerStream(stream: Stream): Boolean {
        val isExplicitTorrServer = stream.addonName == TorrServerStreamProvider.PROVIDER_NAME
        return isExplicitTorrServer || (configData.enabled && stream.isTorrent())
    }

    suspend fun resolveTorrServerPlaybackDirect(stream: Stream): StreamPlaybackInfo? = withContext(Dispatchers.IO) {
        val magnet = resolveMagnet(stream) ?: return@withContext null
        val config = torrServerAddonConfig.config.first()
        val serverUrl = config.effectiveServerUrl

        val hash = torrServerRemoteApi.addTorrent(
            magnetLink = magnet,
            title = torrServerDisplayTitle(contentName ?: title),
            poster = poster,
            serverUrlOverride = serverUrl
        ) ?: stream.getEffectiveInfoHash() ?: return@withContext null

        val files = pollTorrentFiles(hash, serverUrl)
        if (files.isNotEmpty()) {
            TorrServerPackSessionCache.put(
                infoHash = hash,
                serverUrl = serverUrl,
                magnetLink = magnet,
                files = files
            )
        }
        val fileId = TorrentEpisodeMatcher.selectBestMatchingFileId(
            files = files,
            requestedIdx = stream.getEffectiveFileIdx(),
            targetSeason = season,
            targetEpisode = episode
        ) ?: 1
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
        val authHeaders = torrServerRemoteApi.resolveAuthHeaders(streamUrl)

        val baseInfo = buildBasePlaybackInfo(stream)
        val mergedHeaders = if (authHeaders.isEmpty()) {
            baseInfo.headers
        } else {
            (baseInfo.headers.orEmpty() + authHeaders)
        }
        baseInfo.copy(
            url = streamUrl,
            headers = mergedHeaders,
            isTorrent = true,
            isTorrServer = true,
            infoHash = hash,
            fileIdx = fileId,
            filename = selectedFile?.path?.substringAfterLast('/')?.substringAfterLast('\\') ?: baseInfo.filename,
            videoSize = selectedFile?.length ?: baseInfo.videoSize,
            addonName = baseInfo.addonName?.takeIf { it.isNotBlank() } ?: TorrServerStreamProvider.PROVIDER_NAME
        )
    }

    fun prepareTorrServerFilePicker(stream: Stream) {
        torrentFilePickerJob?.cancel()
        torrentFilePickerJob = scope.launch {
            updateUiState {
                it.copy(
                    showTorrentFilePicker = true,
                    torrentFilePickerLoading = true,
                    torrentFilePickerError = null,
                    torrentFilePickerTitle = stream.name ?: stream.title ?: title,
                    torrentFilePickerFiles = emptyList(),
                    torrentFilePickerPendingStream = stream,
                    torrentFilePickerPendingHash = stream.getEffectiveInfoHash()
                )
            }

            try {
                val magnet = resolveMagnet(stream)
                if (magnet == null) {
                    updateUiState {
                        it.copy(
                            torrentFilePickerLoading = false,
                            torrentFilePickerError = context.getString(R.string.torrserver_error_no_magnet)
                        )
                    }
                    return@launch
                }

                val config = torrServerAddonConfig.config.first()
                val serverUrl = config.effectiveServerUrl

                val hash = torrServerRemoteApi.addTorrent(
                    magnetLink = magnet,
                    title = torrServerDisplayTitle(contentName ?: title),
                    poster = poster,
                    serverUrlOverride = serverUrl
                ) ?: stream.getEffectiveInfoHash()

                if (hash == null) {
                    updateUiState {
                        it.copy(
                            torrentFilePickerLoading = false,
                            torrentFilePickerError = context.getString(R.string.torrserver_error_add_failed)
                        )
                    }
                    return@launch
                }

                updateUiState {
                    it.copy(torrentFilePickerPendingHash = hash)
                }

                val files = pollTorrentFiles(hash, serverUrl)
                if (files.isNotEmpty()) {
                    TorrServerPackSessionCache.put(
                        infoHash = hash,
                        serverUrl = serverUrl,
                        magnetLink = magnet,
                        files = files
                    )
                }
                updateUiState {
                    it.copy(
                        torrentFilePickerLoading = false,
                        torrentFilePickerFiles = files,
                        torrentFilePickerError = if (files.isEmpty()) {
                            context.getString(R.string.torrserver_error_no_files_timeout)
                        } else {
                            null
                        }
                    )
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "prepareTorrServerFilePicker error", e)
                updateUiState {
                    it.copy(
                        torrentFilePickerLoading = false,
                        torrentFilePickerError = e.message ?: context.getString(R.string.torrserver_error_load_files)
                    )
                }
            }
        }
    }

    suspend fun resolveTorrServerPlayback(
        fileId: Int,
        progressPercent: Double = 0.0
    ): StreamPlaybackInfo? {
        val state = uiStateProvider()
        val pendingStream = state.torrentFilePickerPendingStream ?: return null
        val hash = state.torrentFilePickerPendingHash ?: pendingStream.getEffectiveInfoHash() ?: return null
        val config = torrServerAddonConfig.config.first()
        val serverUrl = config.effectiveServerUrl

        val magnet = resolveMagnet(pendingStream)
            ?: "magnet:?xt=urn:btih:$hash"
        val pickerFiles = state.torrentFilePickerFiles
        if (pickerFiles.isNotEmpty()) {
            TorrServerPackSessionCache.put(
                infoHash = hash,
                serverUrl = serverUrl,
                magnetLink = magnet,
                files = pickerFiles
            )
        }

        val streamUrl = torrServerRemoteApi.buildStreamUrl(
            serverUrl = serverUrl,
            magnetLink = magnet,
            fileIdx = fileId,
            preload = config.preload,
            save = config.saveToDb,
            gst = config.gst,
            hash = hash
        )
        val authHeaders = torrServerRemoteApi.resolveAuthHeaders(streamUrl)
        val selectedFile = pickerFiles.firstOrNull { it.id == fileId }

        dismissTorrentFilePicker()
        preparePlaybackForStream(progressPercent)

        val baseInfo = buildBasePlaybackInfo(pendingStream)
        val mergedHeaders = if (authHeaders.isEmpty()) {
            baseInfo.headers
        } else {
            (baseInfo.headers.orEmpty() + authHeaders)
        }
        return baseInfo.copy(
            url = streamUrl,
            headers = mergedHeaders,
            isTorrent = true,
            isTorrServer = true,
            infoHash = hash,
            fileIdx = fileId,
            filename = selectedFile?.path?.substringAfterLast('/')?.substringAfterLast('\\') ?: baseInfo.filename,
            videoSize = selectedFile?.length ?: baseInfo.videoSize,
            addonName = baseInfo.addonName?.takeIf { it.isNotBlank() } ?: TorrServerStreamProvider.PROVIDER_NAME
        )
    }

    fun dismissTorrentFilePicker() {
        torrentFilePickerJob?.cancel()
        torrentFilePickerJob = null
        updateUiState {
            it.copy(
                showTorrentFilePicker = false,
                torrentFilePickerLoading = false,
                torrentFilePickerError = null,
                torrentFilePickerFiles = emptyList(),
                torrentFilePickerPendingStream = null,
                torrentFilePickerPendingHash = null
            )
        }
    }

    private fun resolveMagnet(stream: Stream): String? =
        stream.torrentMagnetUri()
            ?: stream.url?.takeIf { it.startsWith("magnet:", ignoreCase = true) }
            ?: stream.getEffectiveInfoHash()?.let { hash ->
                val trackers = stream.sources
                    ?.filter { it.startsWith("tracker:") }
                    ?.map { it.removePrefix("tracker:") }
                    ?: emptyList()
                val tr = trackers.joinToString("") { "&tr=$it" }
                "magnet:?xt=urn:btih:$hash$tr"
            }

    private suspend fun pollTorrentFiles(hash: String, serverUrl: String): List<TorrServerRemoteFile> {
        val deadline = System.currentTimeMillis() + 15_000L
        var pollDelay = 250L
        while (kotlinx.coroutines.currentCoroutineContext().isActive && System.currentTimeMillis() < deadline) {
            val details = torrServerRemoteApi.getTorrentDetails(hash, serverUrlOverride = serverUrl)
            if (details != null && details.files.isNotEmpty()) {
                return details.files
            }
            delay(pollDelay)
            pollDelay = (pollDelay * 2).coerceAtMost(1000L)
        }
        return emptyList()
    }
}
