package com.nuvio.tv.ui.screens.player

import android.util.Log
import androidx.media3.common.util.UnstableApi
import com.nuvio.tv.core.torrent.TorrServerPackSessionCache
import com.nuvio.tv.core.torrent.TorrServerRemoteFile
import com.nuvio.tv.core.torrent.TorrServerStreamProvider
import com.nuvio.tv.core.torrent.TorrentEpisodeMatcher
import com.nuvio.tv.core.torrent.torrServerDisplayTitle
import com.nuvio.tv.domain.model.Stream
import com.nuvio.tv.domain.model.StreamBehaviorHints
import com.nuvio.tv.domain.model.Video
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private const val SAME_PACK_POLL_TIMEOUT_MS = 15_000L
private const val TORRSERVER_FILE_POLL_TIMEOUT_MS = 15_000L

private val TORRSERVER_PLAY_HASH_REGEX =
    Regex("""/(?:play|gst)/([a-fA-F0-9]{40}|[a-zA-Z2-7]{32})""")
private val TORRSERVER_BTIH_REGEX =
    Regex("""urn:btih:([a-fA-F0-9]{40}|[a-zA-Z2-7]{32})""", RegexOption.IGNORE_CASE)
private val TORRSERVER_PLAY_INDEX_REGEX =
    Regex("""/play/(?:[a-fA-F0-9]{40}|[a-zA-Z2-7]{32})/(\d+)""")
private val TORRSERVER_QUERY_INDEX_REGEX =
    Regex("""[?&]index=(\d+)""", RegexOption.IGNORE_CASE)
private val TORRSERVER_QUERY_LINK_REGEX =
    Regex("""[?&]link=([^&]+)""", RegexOption.IGNORE_CASE)
private val TORRSERVER_BASE_PATH_REGEX =
    Regex("""^(https?://[^?#]+?)(?:/stream(?:/[^?]*)?|/play/[^?#]*|/gst/[^?#]*)(?:[?#].*)?$""", RegexOption.IGNORE_CASE)
private val TORRSERVER_SERVER_ORIGIN_REGEX =
    Regex("""^(https?://[^/?#]+)""", RegexOption.IGNORE_CASE)

internal fun isTorrServerPlaybackUrl(url: String): Boolean =
    PlayerStreamUrlPolicy.isTorrServerUrl(url)

internal fun extractTorrServerRawLinkFromUrl(url: String): String? {
    if (url.isBlank()) return null
    val rawLink = TORRSERVER_QUERY_LINK_REGEX.find(url)?.groupValues?.getOrNull(1) ?: return null
    return runCatching { java.net.URLDecoder.decode(rawLink, "UTF-8") }
        .getOrDefault(rawLink)
        .trim()
        .takeIf { it.isNotBlank() }
}

internal fun extractTorrServerHashFromUrl(url: String): String? {
    if (url.isBlank()) return null
    TORRSERVER_PLAY_HASH_REGEX.find(url)?.let { return it.groupValues[1] }
    TORRSERVER_BTIH_REGEX.find(url)?.let { return it.groupValues[1] }
    val decodedLink = extractTorrServerRawLinkFromUrl(url) ?: return null
    TORRSERVER_BTIH_REGEX.find(decodedLink)?.let { return it.groupValues[1] }
    if ((decodedLink.length == 40 || decodedLink.length == 32) && decodedLink.all { it.isLetterOrDigit() }) {
        return decodedLink
    }
    return null
}

internal fun extractTorrServerFileIdxFromUrl(url: String): Int? {
    if (url.isBlank()) return null
    TORRSERVER_QUERY_INDEX_REGEX.find(url)?.groupValues?.getOrNull(1)?.toIntOrNull()?.let { return it }
    TORRSERVER_PLAY_INDEX_REGEX.find(url)?.groupValues?.getOrNull(1)?.toIntOrNull()?.let { return it }
    return null
}

/**
 * Extracts the TorrServer base URL while preserving any reverse-proxy subpath
 * (e.g. `https://tv.example.com/torrserver/stream/ep1.mkv?link=...` -> `https://tv.example.com/torrserver`).
 */
internal fun extractTorrServerServerBaseUrl(url: String): String? {
    if (!isTorrServerPlaybackUrl(url)) return null
    val trimmed = url.trim()
    TORRSERVER_BASE_PATH_REGEX.find(trimmed)?.groupValues?.getOrNull(1)?.trimEnd('/')?.takeIf { it.isNotBlank() }?.let {
        return it
    }
    return TORRSERVER_SERVER_ORIGIN_REGEX.find(trimmed)?.groupValues?.getOrNull(1)?.trimEnd('/')
}

internal fun PlayerRuntimeController.isActiveTorrServerPlayback(): Boolean =
    isTorrServerStream ||
        _uiState.value.isTorrServerStream ||
        isTorrServerPlaybackUrl(currentStreamUrl)

internal fun PlayerRuntimeController.activeTorrServerInfoHash(): String? =
    currentInfoHash?.takeIf { it.isNotBlank() }
        ?: _uiState.value.currentStreamInfoHash?.takeIf { it.isNotBlank() }
        ?: extractTorrServerHashFromUrl(currentStreamUrl)

internal fun PlayerRuntimeController.activeTorrServerFileIdx(): Int? =
    currentFileIdx
        ?: _uiState.value.currentStreamFileIdx
        ?: extractTorrServerFileIdxFromUrl(currentStreamUrl)

private fun buildMagnetWithTrackers(hash: String, sources: List<String>?): String {
    val trackers = sources
        ?.filter { it.startsWith("tracker:") }
        ?.map { it.removePrefix("tracker:") }
        .orEmpty()
    val tr = trackers.joinToString("") { "&tr=$it" }
    return "magnet:?xt=urn:btih:$hash$tr"
}

private fun resolveTorrServerMagnet(
    stream: Stream?,
    fallbackHash: String? = null,
    currentUrl: String? = null,
    fallbackSources: List<String>? = null
): String? {
    val fromStream = stream?.torrentMagnetUri()
        ?: stream?.url?.takeIf { it.startsWith("magnet:", ignoreCase = true) }
        ?: stream?.getEffectiveInfoHash()?.let { hash ->
            buildMagnetWithTrackers(hash, stream.sources ?: fallbackSources)
        }
    if (!fromStream.isNullOrBlank()) return fromStream

    val fromCurrentUrl = currentUrl?.let(::extractTorrServerRawLinkFromUrl)
    if (!fromCurrentUrl.isNullOrBlank()) return fromCurrentUrl

    val cleanHash = fallbackHash?.trim()?.takeIf { it.isNotBlank() } ?: return null
    return buildMagnetWithTrackers(cleanHash, fallbackSources)
}

private fun PlayerRuntimeController.findEpisodeVideoByNumber(season: Int?, episode: Int?): Video? {
    if (season == null && episode == null) return null
    val state = _uiState.value
    return sequenceOf(metaVideos, state.episodesAll, state.episodes)
        .flatten()
        .firstOrNull { video ->
            (season == null || video.season == season) &&
                (episode == null || video.episode == episode)
        }
}

private fun PlayerRuntimeController.buildSamePackNextEpisodeStream(
    activeHash: String,
    matchedFile: TorrServerRemoteFile,
    matchedFilename: String
): Stream {
    val base = currentPlayingStream
    val resolvedAddonName = base?.addonName?.takeIf { it.isNotBlank() }
        ?: currentAddonName?.takeIf { it.isNotBlank() }
        ?: TorrServerStreamProvider.PROVIDER_NAME
    val baseHints = base?.behaviorHints
    val updatedHints = (baseHints ?: StreamBehaviorHints(null, null, null, null)).copy(
        filename = matchedFilename,
        videoHash = null,
        videoSize = matchedFile.length.takeIf { it > 0L },
        bingeGroup = baseHints?.bingeGroup ?: currentStreamBingeGroup
    )
    return base?.copy(
        url = null,
        infoHash = activeHash,
        fileIdx = matchedFile.id,
        behaviorHints = updatedHints,
        addonName = resolvedAddonName
    ) ?: Stream(
        name = _uiState.value.currentStreamName ?: matchedFilename,
        title = matchedFilename,
        description = currentStreamDescription,
        url = null,
        ytId = null,
        infoHash = activeHash,
        fileIdx = matchedFile.id,
        externalUrl = null,
        behaviorHints = updatedHints,
        addonName = resolvedAddonName,
        addonLogo = currentAddonLogo
    )
}

/**
 * Direct same-pack shortcut for multi-episode TorrServer torrents:
 * 1. Reads cached pack files from [TorrServerPackSessionCache] (populated by TorrentFilePickerDialog)
 *    for instant 0ms lookup, falling back to TorrServer `/torrents` (`get`/`add`) or `/stream?stat`.
 * 2. Matches [targetVideo] strictly via [TorrentEpisodeMatcher.selectNextEpisodeInPack] (including
 *    safe sequential fallback for anime/custom-numbered packs).
 * 3. Switches directly to the matched file inside the same magnet without dropping the torrent
 *    or searching external addons.
 */
internal suspend fun PlayerRuntimeController.tryPlayEpisodeInCurrentTorrServerPack(
    targetVideo: Video,
    nextInfo: NextEpisodeInfo? = null,
    userInitiated: Boolean = true
): Boolean {
    if (!isActiveTorrServerPlayback()) return false
    val targetSeason = targetVideo.season
    val targetEpisode = targetVideo.episode
    if (targetSeason == null && targetEpisode == null) return false

    var resolvedHash = activeTorrServerInfoHash()
    val currentFileId = activeTorrServerFileIdx()
    val cachedPack = TorrServerPackSessionCache.get(resolvedHash)
    val rawUrlLink = extractTorrServerRawLinkFromUrl(currentStreamUrl)
    val config = torrServerAddonConfig.config.first()
    val serverUrl = cachedPack?.serverUrl?.takeIf { it.isNotBlank() }
        ?: extractTorrServerServerBaseUrl(currentStreamUrl)
        ?: config.effectiveServerUrl.takeIf { it.isNotBlank() }
        ?: return false

    var magnet = cachedPack?.magnetLink?.takeIf { it.isNotBlank() }
        ?: resolveTorrServerMagnet(
            stream = currentPlayingStream,
            fallbackHash = resolvedHash,
            currentUrl = currentStreamUrl,
            fallbackSources = currentTorrentSources
        )
    if (magnet.isNullOrBlank() && resolvedHash.isNullOrBlank()) return false

    val files = if (cachedPack != null && cachedPack.files.isNotEmpty()) {
        cachedPack.files
    } else {
        withContext(Dispatchers.IO) {
            val fromHash = resolvedHash?.let { hash ->
                torrServerRemoteApi.getTorrentDetails(hash, serverUrlOverride = serverUrl)?.files.orEmpty()
            }.orEmpty()
            if (fromHash.isNotEmpty()) {
                fromHash
            } else {
                val fromLinkStatus = rawUrlLink?.let { link ->
                    torrServerRemoteApi.getTorrentDetailsByLink(link, serverUrlOverride = serverUrl)
                }
                if (fromLinkStatus != null) {
                    if (resolvedHash.isNullOrBlank() && fromLinkStatus.hash.isNotBlank()) {
                        resolvedHash = fromLinkStatus.hash
                    }
                    if (fromLinkStatus.files.isNotEmpty()) {
                        return@withContext fromLinkStatus.files
                    }
                }
                val effectiveMagnet = magnet ?: resolvedHash?.let { buildMagnetWithTrackers(it, currentTorrentSources) }
                    ?: return@withContext emptyList()
                val reAddedHash = torrServerRemoteApi.addTorrent(
                    magnetLink = effectiveMagnet,
                    title = torrServerDisplayTitle(contentName ?: title),
                    poster = poster,
                    serverUrlOverride = serverUrl
                ) ?: resolvedHash
                if (resolvedHash.isNullOrBlank() && !reAddedHash.isNullOrBlank()) {
                    resolvedHash = reAddedHash
                }
                if (reAddedHash.isNullOrBlank()) {
                    emptyList()
                } else {
                    pollTorrServerFiles(reAddedHash, serverUrl, SAME_PACK_POLL_TIMEOUT_MS)
                }
            }
        }
    }

    val activeHash = resolvedHash?.takeIf { it.isNotBlank() } ?: return false
    if (magnet.isNullOrBlank()) {
        magnet = buildMagnetWithTrackers(activeHash, currentTorrentSources)
    }
    if (files.isNotEmpty()) {
        TorrServerPackSessionCache.put(
            infoHash = activeHash,
            serverUrl = serverUrl,
            magnetLink = magnet,
            files = files
        )
    }

    val matchedFile = TorrentEpisodeMatcher.selectNextEpisodeInPack(
        files = files,
        currentFileId = currentFileId,
        currentSeason = currentSeason,
        currentEpisode = currentEpisode,
        targetSeason = targetSeason,
        targetEpisode = targetEpisode
    ) ?: return false

    val matchedFilename = matchedFile.path.substringAfterLast('/').substringAfterLast('\\')
    val streamUrl = torrServerRemoteApi.buildStreamUrl(
        serverUrl = serverUrl,
        magnetLink = magnet,
        fileIdx = matchedFile.id,
        preload = config.preload,
        save = config.saveToDb,
        gst = config.gst,
        hash = activeHash
    )
    val nextStream = buildSamePackNextEpisodeStream(
        activeHash = activeHash,
        matchedFile = matchedFile,
        matchedFilename = matchedFilename
    )
    val displayedSourceName = (nextStream.name?.takeIf { it.isNotBlank() } ?: nextStream.addonName).trim()

    Log.i(
        PlayerRuntimeController.TAG,
        "TorrServer same-pack episode shortcut hit: hash=$activeHash S${targetSeason}E${targetEpisode} " +
            "fileIdx=${matchedFile.id} filename=$matchedFilename cachedFiles=${cachedPack != null} userInitiated=$userInitiated"
    )

    // Option 1A: play immediately when user explicitly clicks Next/Episode; keep 3s countdown on auto-next.
    if (!userInitiated && nextInfo != null) {
        for (remaining in 3 downTo 1) {
            _uiState.update { current ->
                val episodeForMode = current.nextEpisode ?: nextInfo
                current.copy(
                    postPlayMode = PostPlayMode.AutoPlay(
                        nextEpisode = episodeForMode,
                        searching = false,
                        sourceName = displayedSourceName,
                        countdownSec = remaining,
                    ),
                )
            }
            delay(1000)
        }
    }

    withContext(Dispatchers.Main) {
        consecutiveAutoPlayCount = nextConsecutiveAutoPlayCount(
            currentCount = consecutiveAutoPlayCount,
            isAutoPlay = !userInitiated
        )
        // Clear job/scope references before switch so switchToTorrServerStream does not self-cancel.
        nextEpisodeAutoPlayJob = null
        episodeStreamsJob = null
        episodeStreamsScope = null
        switchToTorrServerStream(
            stream = nextStream,
            streamUrl = streamUrl,
            infoHash = activeHash,
            fileIdx = matchedFile.id,
            filename = matchedFilename,
            fileSize = matchedFile.length.takeIf { it > 0L },
            targetEpisodeVideo = targetVideo,
            targetSeasonOverride = targetSeason,
            targetEpisodeOverride = targetEpisode,
            isEpisodeSwitch = true,
            showSourceIndicator = userInitiated
        )
    }
    return true
}

internal suspend fun PlayerRuntimeController.tryPlayNextEpisodeInCurrentTorrServerPack(
    nextVideo: Video,
    nextInfo: NextEpisodeInfo,
    userInitiated: Boolean
): Boolean = tryPlayEpisodeInCurrentTorrServerPack(
    targetVideo = nextVideo,
    nextInfo = nextInfo,
    userInitiated = userInitiated
)

/**
 * Switches directly to a TorrServer stream that already carries a direct HTTP playback URL
 * (e.g., returned by an external TorrServer Stremio addon with `infoHash == null`).
 */
internal fun PlayerRuntimeController.switchToDirectTorrServerHttpStream(
    stream: Stream,
    streamUrl: String,
    targetEpisodeVideo: Video? = null,
    targetSeasonOverride: Int? = null,
    targetEpisodeOverride: Int? = null,
    isEpisodeSwitch: Boolean = false,
    isAutoPlay: Boolean = false
) {
    val hash = stream.getEffectiveInfoHash()
        ?: extractTorrServerHashFromUrl(streamUrl)
        ?: ""
    val fileIdx = extractTorrServerFileIdxFromUrl(streamUrl)
        ?: stream.getEffectiveFileIdx()
        ?: 1
    val filename = stream.behaviorHints?.filename
        ?: streamFilenameFromUrl(streamUrl)
    consecutiveAutoPlayCount = nextConsecutiveAutoPlayCount(
        currentCount = consecutiveAutoPlayCount,
        isAutoPlay = isAutoPlay
    )
    switchToTorrServerStream(
        stream = stream,
        streamUrl = streamUrl,
        infoHash = hash,
        fileIdx = fileIdx,
        filename = filename,
        fileSize = stream.behaviorHints?.videoSize,
        targetEpisodeVideo = targetEpisodeVideo,
        targetSeasonOverride = targetSeasonOverride,
        targetEpisodeOverride = targetEpisodeOverride,
        isEpisodeSwitch = isEpisodeSwitch,
        showSourceIndicator = !isAutoPlay
    )
}

internal fun PlayerRuntimeController.prepareTorrServerFilePicker(
    stream: Stream,
    targetSeason: Int? = null,
    targetEpisode: Int? = null,
    targetVideo: Video? = null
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
            torrentFilePickerTargetEpisode = targetEpisode,
            torrentFilePickerTargetVideo = targetVideo
        )
    }

    torrentFilePickerJob = scope.launch(Dispatchers.IO) {
        try {
            val magnet = resolveTorrServerMagnet(stream)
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
                title = torrServerDisplayTitle(contentName ?: title),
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

            val files = pollTorrServerFiles(hash, serverUrl, TORRSERVER_FILE_POLL_TIMEOUT_MS)
            if (files.isEmpty()) {
                _uiState.update {
                    it.copy(
                        torrentFilePickerLoading = false,
                        torrentFilePickerError = "Quá thời gian tải danh sách file từ torrent"
                    )
                }
            } else {
                TorrServerPackSessionCache.put(
                    infoHash = hash,
                    serverUrl = serverUrl,
                    magnetLink = magnet,
                    files = files
                )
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
            torrentFilePickerTargetEpisode = null,
            torrentFilePickerTargetVideo = null
        )
    }
}

internal fun PlayerRuntimeController.autoPlayTorrServerEpisode(
    stream: Stream,
    targetSeason: Int?,
    targetEpisode: Int?,
    forcedTargetVideo: Video?,
    isAutoPlay: Boolean = false
) {
    val resolvedEpisodeVideo = forcedTargetVideo
        ?: _uiState.value.episodes.firstOrNull { it.id == _uiState.value.episodeStreamsForVideoId }
        ?: findEpisodeVideoByNumber(targetSeason, targetEpisode)

    // Direct HTTP TorrServer URLs from Stremio addons already specify the exact stream endpoint.
    val directHttpUrl = stream.getStreamUrl()?.takeIf { isTorrServerPlaybackUrl(it) }
    if (directHttpUrl != null) {
        switchToDirectTorrServerHttpStream(
            stream = stream,
            streamUrl = directHttpUrl,
            targetEpisodeVideo = resolvedEpisodeVideo,
            targetSeasonOverride = targetSeason,
            targetEpisodeOverride = targetEpisode,
            isEpisodeSwitch = true,
            isAutoPlay = isAutoPlay
        )
        return
    }

    torrentFilePickerJob?.cancel()
    _uiState.update {
        it.copy(
            showEpisodesPanel = false,
            showEpisodeStreams = false,
            isLoadingEpisodeStreams = false,
            isEpisodeAutoPlaySearching = false,
            showLoadingOverlay = true,
            isTorrentStream = true,
            isTorrServerStream = true
        )
    }

    torrentFilePickerJob = scope.launch(Dispatchers.IO) {
        val magnet = resolveTorrServerMagnet(stream)
        if (magnet.isNullOrBlank()) {
            withContext(Dispatchers.Main) {
                prepareTorrServerFilePicker(stream, targetSeason, targetEpisode, resolvedEpisodeVideo)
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
            withContext(Dispatchers.Main) {
                prepareTorrServerFilePicker(stream, targetSeason, targetEpisode, resolvedEpisodeVideo)
            }
            return@launch
        }

        val cachedFiles = TorrServerPackSessionCache.get(hash)?.files.orEmpty()
        val files = if (cachedFiles.isNotEmpty()) {
            cachedFiles
        } else {
            pollTorrServerFiles(hash, serverUrl, TORRSERVER_FILE_POLL_TIMEOUT_MS)
        }
        if (files.isNotEmpty()) {
            TorrServerPackSessionCache.put(
                infoHash = hash,
                serverUrl = serverUrl,
                magnetLink = magnet,
                files = files
            )
        }
        val sameHashAsCurrent = hash.equals(activeTorrServerInfoHash(), ignoreCase = true)
        val excludeFileId = if (sameHashAsCurrent) activeTorrServerFileIdx() else null
        val selectedFile = if (sameHashAsCurrent) {
            TorrentEpisodeMatcher.selectNextEpisodeInPack(
                files = files,
                currentFileId = excludeFileId,
                currentSeason = currentSeason,
                currentEpisode = currentEpisode,
                targetSeason = targetSeason,
                targetEpisode = targetEpisode
            )
        } else {
            TorrentEpisodeMatcher.selectFileForAutoPlay(
                files = files,
                requestedIdx = stream.getEffectiveFileIdx(),
                targetSeason = targetSeason,
                targetEpisode = targetEpisode,
                excludeFileId = excludeFileId
            )
        }

        if (selectedFile == null) {
            withContext(Dispatchers.Main) {
                prepareTorrServerFilePicker(stream, targetSeason, targetEpisode, resolvedEpisodeVideo)
            }
            return@launch
        }

        val streamUrl = torrServerRemoteApi.buildStreamUrl(
            serverUrl = serverUrl,
            magnetLink = magnet,
            fileIdx = selectedFile.id,
            preload = config.preload,
            save = config.saveToDb,
            gst = config.gst,
            hash = hash
        )
        val filename = selectedFile.path.substringAfterLast('/').substringAfterLast('\\')

        withContext(Dispatchers.Main) {
            consecutiveAutoPlayCount = nextConsecutiveAutoPlayCount(
                currentCount = consecutiveAutoPlayCount,
                isAutoPlay = isAutoPlay
            )
            switchToTorrServerStream(
                stream = stream,
                streamUrl = streamUrl,
                infoHash = hash,
                fileIdx = selectedFile.id,
                filename = filename,
                fileSize = selectedFile.length.takeIf { it > 0L },
                targetEpisodeVideo = resolvedEpisodeVideo,
                targetSeasonOverride = targetSeason,
                targetEpisodeOverride = targetEpisode,
                isEpisodeSwitch = true,
                showSourceIndicator = !isAutoPlay
            )
        }
    }
}

internal fun PlayerRuntimeController.resolveTorrServerPlaybackAndSwitch(fileId: Int) {
    val state = _uiState.value
    val pendingStream = state.torrentFilePickerPendingStream ?: return
    val hash = state.torrentFilePickerPendingHash ?: pendingStream.getEffectiveInfoHash() ?: return
    val pickerFiles = state.torrentFilePickerFiles
    val selectedFile = pickerFiles.firstOrNull { it.id == fileId }
    val targetSeason = state.torrentFilePickerTargetSeason
    val targetEpisode = state.torrentFilePickerTargetEpisode
    val targetVideo = state.torrentFilePickerTargetVideo
        ?: state.episodes.firstOrNull { it.id == state.episodeStreamsForVideoId }
            ?.takeIf {
                (targetSeason == null || it.season == targetSeason) &&
                    (targetEpisode == null || it.episode == targetEpisode)
            }
        ?: findEpisodeVideoByNumber(targetSeason, targetEpisode)

    val isEpisodeSwitch = (targetVideo != null && (
        targetVideo.id != currentVideoId ||
            targetVideo.season != currentSeason ||
            targetVideo.episode != currentEpisode
        )) ||
        (targetSeason != null && targetSeason != currentSeason) ||
        (targetEpisode != null && targetEpisode != currentEpisode)

    dismissTorrentFilePicker()

    scope.launch(Dispatchers.IO) {
        val config = torrServerAddonConfig.config.first()
        val serverUrl = config.effectiveServerUrl
        val magnet = resolveTorrServerMagnet(pendingStream, hash) ?: "magnet:?xt=urn:btih:$hash"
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
        val filename = selectedFile?.path?.substringAfterLast('/')?.substringAfterLast('\\')
            ?: pendingStream.behaviorHints?.filename

        withContext(Dispatchers.Main) {
            switchToTorrServerStream(
                stream = pendingStream,
                streamUrl = streamUrl,
                infoHash = hash,
                fileIdx = fileId,
                filename = filename,
                fileSize = selectedFile?.length?.takeIf { it > 0L },
                targetEpisodeVideo = targetVideo,
                targetSeasonOverride = targetSeason,
                targetEpisodeOverride = targetEpisode,
                isEpisodeSwitch = isEpisodeSwitch,
                showSourceIndicator = true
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
    filename: String?,
    fileSize: Long? = null,
    targetEpisodeVideo: Video? = null,
    targetSeasonOverride: Int? = null,
    targetEpisodeOverride: Int? = null,
    isEpisodeSwitch: Boolean = false,
    showSourceIndicator: Boolean = true
) {
    // Capture whether we are switching files within the same TorrServer magnet BEFORE stopping.
    val previousHash = activeTorrServerInfoHash()
    val isSameHashSwitch = infoHash.isNotBlank() &&
        !previousHash.isNullOrBlank() &&
        infoHash.equals(previousHash, ignoreCase = true)

    // 1. Cancel any stale fetches/preloads before mutating episode or stream state.
    cancelPendingAddonSubtitleFetch()
    sourceStreamsScope?.cancel()
    sourceStreamsScope = null
    sourceStreamsJob = null
    episodeStreamsScope?.cancel()
    episodeStreamsScope = null
    episodeStreamsJob = null
    nextEpisodeAutoPlayJob?.cancel()
    nextEpisodeAutoPlayJob = null
    stillWatchingPromptJob?.cancel()
    stillWatchingPromptJob = null
    playbackPreparationJob?.cancel()
    playbackPreparationJob = null
    streamRepository.setLocalPluginSearchPaused(true)

    // 2. Persist outgoing episode progress BEFORE changing episode identity.
    flushPlaybackSnapshotForSwitchOrExit()
    cancelAfrPreflight()

    // 3. Stop previous torrent without dropping TorrServer cache when staying on the same magnet hash.
    stopTorrentStream(keepTorrServerHash = infoHash.takeIf { it.isNotBlank() })
    resetLoadingOverlayForNewStream()
    if (isUsingMpvEngine()) {
        // Keep the mounted MPV surface/context alive (matching HTTP switchToEpisodeStream);
        // calling releasePlayer() destroys libmpv while Compose keeps the SurfaceView mounted.
        stopSidecarAddonSubtitle(clearView = true)
        progressJob?.cancel()
        watchProgressSaveJob?.cancel()
        seekProgressSyncJob?.cancel()
        mpvTrackRefreshJob?.cancel()
        mpvTrackRefreshJob = null
        mpvTrackRefreshInProgress = false
        mpvMediaLoadPrepared = false
        delayMpvResumeSeekUntilVideoTrack = false
        subtitleCueTracker.reset()
    } else {
        releasePlayer(flushPlaybackState = false)
        _exoPlayer?.stop()
    }

    hasRetriedCurrentStreamAfter416 = false
    resetErrorRetryState()
    hasRetriedCurrentStreamAfterUnexpectedNpe = false
    hasRetriedCurrentStreamAfterMediaPeriodHolderCrash = false
    lastSavedPosition = 0L

    // 4. Advance episode identity & clear all per-episode subtitle/track state cleanly.
    if (isEpisodeSwitch) {
        val nextVideoId = targetEpisodeVideo?.id
            ?: _uiState.value.episodeStreamsForVideoId?.takeIf {
                targetEpisodeVideo == null &&
                    _uiState.value.episodeStreamsSeason == targetSeasonOverride &&
                    _uiState.value.episodeStreamsEpisode == targetEpisodeOverride
            }
            ?: currentVideoId
        val nextSeason = targetEpisodeVideo?.season ?: targetSeasonOverride ?: currentSeason
        val nextEpisode = targetEpisodeVideo?.episode ?: targetEpisodeOverride ?: currentEpisode
        val nextEpisodeTitle = targetEpisodeVideo?.title
            ?: _uiState.value.episodeStreamsTitle?.takeIf { targetEpisodeVideo == null }
            ?: currentEpisodeTitle

        currentVideoId = nextVideoId
        currentSeason = nextSeason
        currentEpisode = nextEpisode
        currentEpisodeTitle = nextEpisodeTitle

        // Clear all remembered/persisted addon subtitle state from the outgoing episode so
        // releasePlayer() or series-wide trackPreferenceDataStore cannot restore the previous episode's sub.
        persistedTrackPreference = null
        loadedTrackPreference = null
        skipPersistedAddonSubtitleOnNextLoad = true
        rememberedTrackPreference = rememberedTrackPreference?.let { remembered ->
            if (remembered.subtitle is PlayerRuntimeController.RememberedSubtitleSelection.Addon) {
                remembered.copy(subtitle = null)
                    .takeUnless { it.audio == null && it.subtitle == null }
            } else {
                remembered
            }
        }
        subtitleDisabledByPersistedPreference = false
        subtitleAddonRestoredByPersistedPreference = false
        pendingRestoredAddonSubtitle = null
        subtitleDelayUs.set(0L)
        currentTraktEpisodeMapping = null
        currentTraktEpisodeMappingKey = null
        resetPlaybackTimeline()
        hasRenderedFirstFrame = false
        mpvView?.markMediaRequested(streamUrl)
        endDetectionArmed = false
        mpvEofSeenClear = false
        exoEndOverrunHandled = false

        playbackStartedForParentalGuide = false
        skipIntervals = emptyList()
        apiSkipIntervals = emptyList()
        clearChapterSkipState()
        skipIntroFetchedKey = null
        lastActiveSkipType = null
        autoSkippedIntervalKeys.clear()
    } else {
        subtitleDisabledByPersistedPreference = false
        subtitleAddonRestoredByPersistedPreference = false
        pendingRestoredAddonSubtitle = null
    }

    resetAddonSubtitleStateForNewStream()
    resetSubtitleAutoSyncState()
    invalidateAutomaticSubtitleSyncPlayback()
    styledSubtitles.clear()

    // 5. Apply new TorrServer stream metadata with exact file identity (never inherit launch filename/hash).
    val resolvedAddonName = stream.addonName.takeIf { it.isNotBlank() }
        ?: currentAddonName?.takeIf { it.isNotBlank() }
        ?: TorrServerStreamProvider.PROVIDER_NAME
    val effectiveFilename = filename?.takeIf { it.isNotBlank() }
        ?: stream.behaviorHints?.filename?.takeIf { it.isNotBlank() }
    val effectiveVideoSize = fileSize?.takeIf { it > 0L } ?: stream.behaviorHints?.videoSize
    val baseStreamHeaders = PlayerMediaSourceFactory.sanitizeHeaders(
        stream.behaviorHints?.proxyHeaders?.request
    )

    applyStreamMetadata(stream)
    isTorrentStream = true
    isTorrServerStream = true
    currentInfoHash = infoHash.takeIf { it.isNotBlank() }
    currentFileIdx = fileIdx
    currentFilename = effectiveFilename
    currentVideoHash = null
    currentVideoSize = effectiveVideoSize
    currentStreamUrl = streamUrl
    currentHeaders = baseStreamHeaders
    currentStreamMimeType = PlayerMediaSourceFactory.inferMimeType(
        url = streamUrl,
        filename = effectiveFilename,
        responseHeaders = emptyMap(),
        declaredType = stream.declaredType
    )

    val streamForRouteState = stream.copy(
        infoHash = infoHash.takeIf { it.isNotBlank() } ?: stream.infoHash,
        fileIdx = fileIdx,
        addonName = resolvedAddonName,
        behaviorHints = (stream.behaviorHints ?: StreamBehaviorHints(null, null, null, null)).copy(
            filename = effectiveFilename,
            videoHash = null,
            videoSize = effectiveVideoSize
        )
    )
    persistStreamRouteState(streamForRouteState, isTorrent = false)

    _uiState.update { state ->
        state.clearFrameRateDetection().copy(
            isBuffering = true,
            error = null,
            currentVideoId = currentVideoId,
            currentSeason = currentSeason,
            currentEpisode = currentEpisode,
            currentEpisodeTitle = currentEpisodeTitle,
            currentStreamName = stream.name ?: resolvedAddonName,
            currentStreamUrl = streamUrl,
            currentStreamInfoHash = infoHash.takeIf { it.isNotBlank() },
            currentStreamFileIdx = fileIdx,
            currentStreamAddonName = resolvedAddonName,
            currentStreamDescription = stream.description,
            audioTracks = emptyList(),
            subtitleTracks = emptyList(),
            addonSubtitles = emptyList(),
            selectedAudioTrackIndex = -1,
            selectedSubtitleTrackIndex = -1,
            selectedAddonSubtitle = null,
            isLoadingAddonSubtitles = true,
            addonSubtitlesError = null,
            subtitleDelayMs = if (isEpisodeSwitch) 0 else state.subtitleDelayMs,
            chapters = emptyList(),
            showChaptersPanel = false,
            showSourcesPanel = false,
            showEpisodesPanel = false,
            showEpisodeStreams = false,
            isLoadingSourceStreams = false,
            isLoadingEpisodeStreams = false,
            isEpisodeAutoPlaySearching = false,
            sourceStreamsError = null,
            episodeStreamsError = null,
            isTorrentStream = true,
            isTorrServerStream = true,
            showLoadingOverlay = true,
            hideTorrentStats = false,
            parentalWarnings = if (isEpisodeSwitch) emptyList() else state.parentalWarnings,
            showParentalGuide = if (isEpisodeSwitch) false else state.showParentalGuide,
            parentalGuideHasShown = if (isEpisodeSwitch) false else state.parentalGuideHasShown,
            activeSkipInterval = if (isEpisodeSwitch) null else state.activeSkipInterval,
            skipIntervalDismissed = if (isEpisodeSwitch) false else state.skipIntervalDismissed,
            postPlayMode = null,
            postPlayDismissedForCurrentEpisode = if (isEpisodeSwitch) true else state.postPlayDismissedForCurrentEpisode,
            playbackEnded = false,
            isNextEpisodeMetadataResolved = if (isEpisodeSwitch) false else state.isNextEpisodeMetadataResolved
        )
    }

    if (showSourceIndicator) showStreamSourceIndicator(stream)

    if (isEpisodeSwitch) {
        refreshScrobbleItem()
        recomputeNextEpisode(resetVisibility = true)
        updateEpisodeDescription()
        fetchParentalGuide(contentId, contentType, currentSeason, currentEpisode)
        fetchSkipIntervals(contentId, currentSeason, currentEpisode)
    } else {
        resetPostPlayOverlayState(clearEpisode = false)
    }

    // 6. Start stats polling & track preload in torrentStreamJob so rapid switches cancel cleanly.
    // Subtitles will be fetched ONCE inside initializePlayer() after finalUrl + new episode metadata are active.
    if (infoHash.isNotBlank()) {
        startRemoteTorrServerStatsPolling(infoHash, streamUrl)
    }
    torrentStreamJob = scope.launch {
        val finalUrl = if (infoHash.isNotBlank()) {
            awaitRemoteTorrServerPreload(
                hash = infoHash,
                streamUrl = streamUrl,
                isSameHashFileSwitch = isSameHashSwitch
            )
        } else {
            streamUrl
        }
        val effectiveHeaders = if (baseStreamHeaders.keys.none { it.equals("Authorization", ignoreCase = true) }) {
            baseStreamHeaders + torrServerRemoteApi.resolveAuthHeaders(finalUrl)
        } else {
            baseStreamHeaders
        }
        currentStreamUrl = finalUrl
        currentHeaders = effectiveHeaders
        persistStreamRouteState(streamForRouteState, isTorrent = false)
        preparePlaybackBeforeStart(
            url = finalUrl,
            headers = effectiveHeaders,
            loadSavedProgress = true
        )
    }
    if (!isEpisodeSwitch) {
        persistSelectedStreamForReuse(
            stream = stream,
            url = streamUrl,
            headers = baseStreamHeaders
        )
    }
}

private suspend fun PlayerRuntimeController.pollTorrServerFiles(
    hash: String,
    serverUrl: String,
    timeoutMs: Long
): List<TorrServerRemoteFile> {
    val deadline = System.currentTimeMillis() + timeoutMs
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
