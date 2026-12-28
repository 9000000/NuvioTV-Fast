package com.nuvio.tv.ui.screens.player

import android.net.Uri
import android.util.Log
import androidx.media3.common.util.UnstableApi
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

private const val SAME_PACK_POLL_TIMEOUT_MS = 6_000L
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
private val TORRSERVER_SERVER_ORIGIN_REGEX =
    Regex("""^(https?://[^/?#]+)""", RegexOption.IGNORE_CASE)

internal fun isTorrServerPlaybackUrl(url: String): Boolean =
    url.contains("/stream?link=", ignoreCase = true) ||
        url.contains("/play/", ignoreCase = true) ||
        url.contains("/gst/", ignoreCase = true)

internal fun extractTorrServerHashFromUrl(url: String): String? {
    if (url.isBlank()) return null
    TORRSERVER_PLAY_HASH_REGEX.find(url)?.let { return it.groupValues[1] }
    TORRSERVER_BTIH_REGEX.find(url)?.let { return it.groupValues[1] }
    val rawLink = TORRSERVER_QUERY_LINK_REGEX.find(url)?.groupValues?.getOrNull(1) ?: return null
    val decodedLink = runCatching { java.net.URLDecoder.decode(rawLink, "UTF-8") }.getOrDefault(rawLink)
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

internal fun extractTorrServerServerBaseUrl(url: String): String? {
    if (!isTorrServerPlaybackUrl(url)) return null
    return TORRSERVER_SERVER_ORIGIN_REGEX.find(url.trim())?.groupValues?.getOrNull(1)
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

private fun resolveTorrServerMagnet(stream: Stream?, fallbackHash: String? = null): String? {
    val fromStream = stream?.torrentMagnetUri()
        ?: stream?.url?.takeIf { it.startsWith("magnet:", ignoreCase = true) }
        ?: stream?.getEffectiveInfoHash()?.let { hash ->
            val trackers = stream.sources
                ?.filter { it.startsWith("tracker:") }
                ?.map { it.removePrefix("tracker:") }
                ?: emptyList()
            val tr = trackers.joinToString("") { "&tr=$it" }
            "magnet:?xt=urn:btih:$hash$tr"
        }
    if (!fromStream.isNullOrBlank()) return fromStream
    val cleanHash = fallbackHash?.trim()?.takeIf { it.isNotBlank() } ?: return null
    return "magnet:?xt=urn:btih:$cleanHash"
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
 * Fast-path for multi-episode TorrServer season packs: inspects the currently active torrent
 * on TorrServer before querying external addons. When a strict match for [nextVideo] exists in
 * the same magnet, switches directly to that file without dropping the torrent or opening a picker.
 */
internal suspend fun PlayerRuntimeController.tryPlayNextEpisodeInCurrentTorrServerPack(
    nextVideo: Video,
    nextInfo: NextEpisodeInfo,
    userInitiated: Boolean
): Boolean {
    if (!isActiveTorrServerPlayback()) return false
    val targetSeason = nextVideo.season
    val targetEpisode = nextVideo.episode
    if (targetSeason == null && targetEpisode == null) return false

    val activeHash = activeTorrServerInfoHash() ?: return false
    val currentFileId = activeTorrServerFileIdx()
    val magnet = resolveTorrServerMagnet(currentPlayingStream, activeHash) ?: return false

    val config = torrServerAddonConfig.config.first()
    val serverUrl = extractTorrServerServerBaseUrl(currentStreamUrl)
        ?: config.effectiveServerUrl.takeIf { it.isNotBlank() }
        ?: return false

    val files = withContext(Dispatchers.IO) {
        val existingFiles = torrServerRemoteApi
            .getTorrentDetails(activeHash, serverUrlOverride = serverUrl)
            ?.files
            .orEmpty()
        if (existingFiles.isNotEmpty()) {
            existingFiles
        } else {
            val reAddedHash = torrServerRemoteApi.addTorrent(
                magnetLink = magnet,
                title = torrServerDisplayTitle(contentName ?: title),
                poster = poster,
                serverUrlOverride = serverUrl
            ) ?: activeHash
            pollTorrServerFiles(reAddedHash, serverUrl, SAME_PACK_POLL_TIMEOUT_MS)
        }
    }

    val matchedFile = TorrentEpisodeMatcher.selectStrictMatchingFile(
        files = files,
        targetSeason = targetSeason,
        targetEpisode = targetEpisode,
        excludeFileId = currentFileId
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
        "TorrServer same-pack next episode hit: hash=$activeHash S${targetSeason}E${targetEpisode} " +
            "fileIdx=${matchedFile.id} filename=$matchedFilename userInitiated=$userInitiated"
    )

    // Option 1A: play immediately when user explicitly clicks Next Episode; keep 3s countdown on auto-next.
    if (!userInitiated) {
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
        // Clear reference before switch so switchToTorrServerStream does not self-cancel this coroutine.
        nextEpisodeAutoPlayJob = null
        switchToTorrServerStream(
            stream = nextStream,
            streamUrl = streamUrl,
            infoHash = activeHash,
            fileIdx = matchedFile.id,
            filename = matchedFilename,
            fileSize = matchedFile.length.takeIf { it > 0L },
            targetEpisodeVideo = nextVideo,
            targetSeasonOverride = targetSeason,
            targetEpisodeOverride = targetEpisode,
            isEpisodeSwitch = true,
            showSourceIndicator = userInitiated
        )
    }
    return true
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
    torrentFilePickerJob?.cancel()
    val resolvedEpisodeVideo = forcedTargetVideo
        ?: _uiState.value.episodes.firstOrNull { it.id == _uiState.value.episodeStreamsForVideoId }
        ?: findEpisodeVideoByNumber(targetSeason, targetEpisode)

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

        val files = pollTorrServerFiles(hash, serverUrl, TORRSERVER_FILE_POLL_TIMEOUT_MS)
        val sameHashAsCurrent = hash.equals(activeTorrServerInfoHash(), ignoreCase = true)
        val excludeFileId = if (sameHashAsCurrent) activeTorrServerFileIdx() else null
        val selectedFile = TorrentEpisodeMatcher.selectFileForAutoPlay(
            files = files,
            requestedIdx = stream.getEffectiveFileIdx(),
            targetSeason = targetSeason,
            targetEpisode = targetEpisode,
            excludeFileId = excludeFileId
        )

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
    val selectedFile = state.torrentFilePickerFiles.firstOrNull { it.id == fileId }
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
    stopTorrentStream(keepTorrServerHash = infoHash)
    resetLoadingOverlayForNewStream()
    releasePlayer(flushPlaybackState = false)
    _exoPlayer?.stop()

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
        ?: TorrServerStreamProvider.PROVIDER_NAME
    val effectiveFilename = filename?.takeIf { it.isNotBlank() }
        ?: stream.behaviorHints?.filename?.takeIf { it.isNotBlank() }
    val effectiveVideoSize = fileSize?.takeIf { it > 0L } ?: stream.behaviorHints?.videoSize

    applyStreamMetadata(stream)
    isTorrentStream = true
    isTorrServerStream = true
    currentInfoHash = infoHash
    currentFileIdx = fileIdx
    currentFilename = effectiveFilename
    currentVideoHash = null
    currentVideoSize = effectiveVideoSize
    currentStreamUrl = streamUrl
    currentHeaders = emptyMap()
    currentStreamMimeType = PlayerMediaSourceFactory.inferMimeType(
        url = streamUrl,
        filename = effectiveFilename,
        responseHeaders = emptyMap(),
        declaredType = stream.declaredType
    )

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
            currentStreamInfoHash = infoHash,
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
    startRemoteTorrServerStatsPolling(infoHash, streamUrl)
    torrentStreamJob = scope.launch {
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
    if (!isEpisodeSwitch) {
        persistSelectedStreamForReuse(
            stream = stream,
            url = streamUrl,
            headers = emptyMap()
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
