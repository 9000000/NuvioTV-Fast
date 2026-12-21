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
import com.nuvio.tv.domain.model.flattenInSearchOrder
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

/** Hard ceiling for next-episode stream search to prevent hanging forever. */
private const val NEXT_EPISODE_HARD_TIMEOUT_MS = 5 * 60 * 1_000L
/**
 * How long "instant" next-episode selection still waits for the add-on that is playing before
 * considering cross-addon fallback. Kept short because settled empty/failed add-ons exit early.
 */
private const val INSTANT_TARGET_ADDON_WAIT_MS = 10 * 1_000L
/** Brief grace window after the target add-on settles empty/failed before picking the best fallback. */
private const val CROSS_ADDON_FALLBACK_GRACE_MS = 2_500L
/** Maximum age of a near-end warm-prepared candidate before playNextEpisode re-evaluates fresh. */
private const val WARM_PREPARED_MAX_AGE_MS = 2 * 60 * 1_000L
private const val CLOUD_LIBRARY_AUTO_NEXT_TIMEOUT_MS = 65_000L

internal data class PreparedNextEpisodeCandidate(
    val videoId: String,
    val sourceAddonName: String?,
    val sourceBingeGroup: String?,
    val reference: NextEpisodeSourceReference,
    val referenceFingerprint: StreamSpecFingerprint,
    val orderedCandidates: List<Stream>,
    val groups: List<AddonStreams>,
    val preparedAtMs: Long
)

/**
 * Schedules incremental badge matching for source streams in the background.
 * Only processes addon groups not yet badged, emits UI update every 5 streams.
 */
internal fun PlayerRuntimeController.scheduleSourceBadgeApplication() {
    val state = _uiState.value
    val newAddons = state.sourceAvailableAddons.filter { it !in sourceBadgedAddonNames }
    if (newAddons.isEmpty()) return

    sourceBadgeJob = scope.launch(kotlinx.coroutines.Dispatchers.Default) {
        val allNewStreams = newAddons.flatMap { addonName ->
            _uiState.value.sourceAllStreams.filter { it.addonGroupName == addonName }
        }
        if (allNewStreams.isEmpty() || !streamBadgePresentation.hasActiveFilters()) {
            sourceBadgedAddonNames = sourceBadgedAddonNames + newAddons.toSet()
            return@launch
        }
        val chunks = allNewStreams.chunked(5)
        for (chunk in chunks) {
            val chunkGroup = com.nuvio.tv.domain.model.AddonStreams(addonName = "", addonLogo = null, streams = chunk)
            val badgedChunk = streamBadgePresentation.apply(listOf(chunkGroup))
                .firstOrNull()?.streams ?: chunk
            val badgedByKey = badgedChunk.associateBy { it.sourceBadgeMergeKey() }
            _uiState.update { current ->
                val updatedAll = current.sourceAllStreams.map { s ->
                    badgedByKey[s.sourceBadgeMergeKey()] ?: s
                }
                val selectedAddon = current.sourceSelectedAddonFilter
                val fullFiltered = updatedAll.filterByAddon(selectedAddon)
                sourceFilterFullList = fullFiltered
                val pageEnd = current.sourceFilteredStreams.size.coerceAtMost(fullFiltered.size)
                    .coerceAtLeast(SOURCE_FILTER_PAGE_SIZE.coerceAtMost(fullFiltered.size))
                current.copy(
                    sourceAllStreams = updatedAll,
                    sourceFilteredStreams = if (pageEnd >= fullFiltered.size) fullFiltered
                        else fullFiltered.subList(0, pageEnd)
                )
            }
            val coveredAddons = chunk.map { it.addonGroupName }.toSet()
            sourceBadgedAddonNames = sourceBadgedAddonNames + coveredAddons
        }
    }
}

/**
 * Schedules badge matching for episode streams in the background.
 */
internal fun PlayerRuntimeController.scheduleEpisodeBadgeApplication() {
    episodeBadgeJob?.cancel()
    episodeBadgeJob = scope.launch(kotlinx.coroutines.Dispatchers.Default) {
        val streams = _uiState.value.episodeAllStreams
        if (streams.isEmpty()) return@launch
        val group = com.nuvio.tv.domain.model.AddonStreams(addonName = "", addonLogo = null, streams = streams)
        val badged = streamBadgePresentation.apply(listOf(group))
        val badgedStreams = badged.flatMap { it.streams }
        if (badgedStreams == streams) return@launch
        _uiState.update { current ->
            val selectedAddon = current.episodeSelectedAddonFilter
            current.copy(
                episodeAllStreams = badgedStreams,
                episodeFilteredStreams = badgedStreams.filterByAddon(selectedAddon)
            )
        }
    }
}

private fun Stream.sourceBadgeMergeKey(): String {
    infoHash?.lowercase()?.let { return "$addonName|$it:${fileIdx ?: ""}" }
    val playableUrl = url ?: clientResolve?.let { resolve ->
        resolve.stream?.raw?.filename ?: resolve.infoHash
    }
    if (playableUrl != null) return "$addonName|$playableUrl"
    return "$addonName|${name}:${title}:${description?.hashCode() ?: 0}"
}

internal fun PlayerRuntimeController.showEpisodesPanel() {
    _uiState.update {
        it.copy(
            showEpisodesPanel = true,
            showControls = true,
            showAudioOverlay = false,
            showSubtitleOverlay = false,
            showTtsOverlay = false,
            showSubtitleStylePanel = false,
            showSubtitleTimingDialog = false,
            showSpeedDialog = false,
            showMoreDialog = false
        )
    }

    val desiredSeason = currentSeason ?: _uiState.value.episodesSelectedSeason
    if (_uiState.value.episodesAll.isNotEmpty() && desiredSeason != null) {
        selectEpisodesSeason(desiredSeason)
    } else {
        loadEpisodesIfNeeded()
    }
}

private fun Stream.isReadyForDebridPreparation(): Boolean =
    getStreamUrl().isNullOrBlank() &&
        (isDirectDebrid() || (needsLocalDebridResolve() && debridCacheStatus?.state == StreamDebridCacheState.CACHED))

internal fun PlayerRuntimeController.showSourcesPanel() {
    _uiState.update {
        it.copy(
            showSourcesPanel = true,
            showControls = true,
            showAudioOverlay = false,
            showSubtitleOverlay = false,
            showTtsOverlay = false,
            showSubtitleStylePanel = false,
            showSubtitleTimingDialog = false,
            showSpeedDialog = false,
            showMoreDialog = false,
            showEpisodesPanel = false,
            showEpisodeStreams = false
        )
    }
    loadSourceStreams(forceRefresh = false)
}

internal fun PlayerRuntimeController.buildSourceRequestKey(type: String, videoId: String, season: Int?, episode: Int?): String {
    return "$type|$videoId|${season ?: -1}|${episode ?: -1}"
}

private data class SourceStreamsRequest(
    val type: String,
    val videoId: String,
    val season: Int?,
    val episode: Int?
)

private fun PlayerRuntimeController.currentSourceStreamsRequest(): SourceStreamsRequest? =
    if (contentType in listOf("series", "tv") && currentSeason != null && currentEpisode != null) {
        SourceStreamsRequest(
            type = contentType ?: return null,
            videoId = currentVideoId ?: contentId ?: return null,
            season = currentSeason,
            episode = currentEpisode
        )
    } else {
        SourceStreamsRequest(
            type = contentType ?: "movie",
            videoId = contentId ?: return null,
            season = null,
            episode = null
        )
    }

internal fun PlayerRuntimeController.loadSourceStreams(forceRefresh: Boolean) {
    streamRepository.setLocalPluginSearchPaused(false)
    val request = currentSourceStreamsRequest() ?: return
    val type = request.type
    val vid = request.videoId
    val seasonArg = request.season
    val episodeArg = request.episode

    val requestKey = buildSourceRequestKey(type = type, videoId = vid, season = seasonArg, episode = episodeArg)
    val state = _uiState.value
    val hasCachedPayload = state.sourceAllStreams.isNotEmpty() || state.sourceStreamsError != null

    // Fully completed cache hit — nothing to do
    if (!forceRefresh && requestKey == sourceStreamsCacheRequestKey && hasCachedPayload && sourceStreamsFetchCompleted) {
        return
    }
    // Already loading the same request — don't restart
    if (!forceRefresh && state.isLoadingSourceStreams && requestKey == sourceStreamsCacheRequestKey) {
        return
    }

    val targetChanged = requestKey != sourceStreamsCacheRequestKey
    val isResume = !forceRefresh && !targetChanged && requestKey == sourceStreamsCacheRequestKey && hasCachedPayload && !sourceStreamsFetchCompleted
    sourceStreamsScope?.cancel()
    sourceStreamsJob = null
    val newScope = kotlinx.coroutines.CoroutineScope(scope.coroutineContext + kotlinx.coroutines.SupervisorJob())
    sourceStreamsScope = newScope
    sourceChipErrorDismissJob?.cancel()
    sourceStreamsJob = newScope.launch {
        sourceStreamsCacheRequestKey = requestKey
        sourceStreamsFetchCompleted = false
        if (forceRefresh || targetChanged) sourceBadgedAddonNames = emptySet()
        _uiState.update {
            it.copy(
                isLoadingSourceStreams = true,
                sourceStreamsError = null,
                sourceAllStreams = if (forceRefresh || targetChanged) emptyList() else it.sourceAllStreams,
                sourceSelectedAddonFilter = if (forceRefresh || targetChanged) null else it.sourceSelectedAddonFilter,
                sourceFilteredStreams = if (forceRefresh || targetChanged) emptyList() else it.sourceFilteredStreams,
                sourceAvailableAddons = if (forceRefresh || targetChanged) emptyList() else it.sourceAvailableAddons,
                sourceChips = if (forceRefresh || targetChanged) emptyList() else it.sourceChips
            )
        }

        val installedAddons = streamAddonsFor(vid)
        val installedAddonOrder = installedAddons.map { it.displayName }
        val sourceOrder = streamSourceOrder(installedAddons)
        val installedAddonNames = installedAddonOrder.toSet()
        val preferredServerNames = serverStreams.preferredSourceNames(type, vid)
        var debridPreparationLaunched = false

        // On resume, skip chip reset — keep existing chip statuses
        if (!isResume) {
            updateSourceChipsForFetchStart(type, vid, installedAddons)
        }

        streamRepository.getStreamsFromAllAddons(
            type = type,
            videoId = vid,
            season = seasonArg,
            episode = episodeArg,
            forceRefresh = forceRefresh,
            priorityBingeGroup = currentStreamBingeGroup,
            contentId = contentId
        ).collect { result ->
            when (result) {
                is NetworkResult.Success -> {
                    val addonStreams = StreamAutoPlaySelector.orderAddonStreams(result.data, sourceOrder, preferredServerNames)
                    val allStreams = addonStreams.flattenInSearchOrder()
                    val availableAddons = addonStreams.map { it.addonName }
                    _uiState.update {
                        // On resume, merge fresh results with any previously cached streams
                        val mergedAllStreams = if (isResume && it.sourceAllStreams.isNotEmpty()) {
                            val cached = if (allStreams.any { stream -> stream.builtInUsenetRank != null }) {
                                it.sourceAllStreams.filter { stream -> stream.builtInUsenetRank == null }
                            } else {
                                it.sourceAllStreams
                            }
                            mergeSourceStreams(cached, allStreams)
                        } else {
                            allStreams
                        }
                        // Preserve badges already computed by prior badge jobs
                        val existingBadged = it.sourceAllStreams
                            .filter { s -> s.badges.isNotEmpty() }
                            .associateBy { s -> s.sourceBadgeMergeKey() }
                        val badgePreserved = if (existingBadged.isEmpty()) {
                            mergedAllStreams
                        } else {
                            mergedAllStreams.map { s ->
                                val existing = existingBadged[s.sourceBadgeMergeKey()]
                                if (existing != null && s.badges.isEmpty()) s.copy(badges = existing.badges) else s
                            }
                        }
                        val mergedAvailableAddons = if (isResume && it.sourceAvailableAddons.isNotEmpty()) {
                            val retainedAddons = mergedAllStreams.mapTo(mutableSetOf()) { stream -> stream.addonGroupName }
                            (it.sourceAvailableAddons.filter { name -> name in retainedAddons } + availableAddons).distinct()
                        } else {
                            availableAddons
                        }
                        val selectedAddon = it.sourceSelectedAddonFilter?.takeIf { name -> name in mergedAvailableAddons }
                        val filteredStreams = badgePreserved.filterByAddon(selectedAddon)
                        sourceFilterFullList = filteredStreams
                        val paginatedStreams = if (filteredStreams.size > SOURCE_FILTER_PAGE_SIZE) {
                            filteredStreams.subList(0, SOURCE_FILTER_PAGE_SIZE)
                        } else {
                            filteredStreams
                        }
                        it.copy(
                            isLoadingSourceStreams = true,
                            sourceAllStreams = badgePreserved,
                            sourceFilteredStreams = paginatedStreams,
                            sourceSelectedAddonFilter = selectedAddon,
                            sourceAvailableAddons = mergedAvailableAddons,
                            sourceChips = mergeSourceChipStatuses(
                                existing = it.sourceChips,
                                succeededNames = mergedAvailableAddons
                            ),
                            sourceStreamsError = null
                        )
                    }
                    launchSourceDebridPreparationIfNeeded(
                        launched = debridPreparationLaunched,
                        streams = allStreams,
                        season = seasonArg,
                        episode = episodeArg,
                        installedAddonNames = installedAddonNames,
                    ) { debridPreparationLaunched = true }
                    scheduleSourceBadgeApplication()
                }

                is NetworkResult.Error -> {
                    _uiState.update {
                        it.copy(
                            isLoadingSourceStreams = false,
                            sourceStreamsError = result.message
                        )
                    }
                }

                NetworkResult.Loading -> {
                    _uiState.update { it.copy(isLoadingSourceStreams = true) }
                }
            }
        }
        sourceStreamsFetchCompleted = true
        _uiState.update { it.copy(isLoadingSourceStreams = false) }
        markRemainingSourceChipsAsError()
    }
}

/**
 * Merge fresh stream results with previously cached streams.
 * Newer entries for the same stream (matched by addon + url/infoHash) replace older ones.
 */
private fun mergeSourceStreams(cached: List<Stream>, fresh: List<Stream>): List<Stream> {
    val merged = LinkedHashMap<String, Stream>()
    cached.forEach { stream -> merged[stream.mergeKey()] = stream }
    fresh.forEach { stream -> merged[stream.mergeKey()] = stream }
    return merged.values.toList()
}

private fun Stream.mergeKey(): String =
    infoHash?.lowercase()?.let { hash -> "$addonName|$hash:${fileIdx ?: ""}" }
        ?: "$addonName|${nzbUrl ?: getStreamUrl() ?: externalUrl ?: ytId ?: "${name}:${title}"}"

private fun PlayerRuntimeController.launchSourceDebridPreparationIfNeeded(
    launched: Boolean,
    streams: List<Stream>,
    season: Int?,
    episode: Int?,
    installedAddonNames: Set<String>,
    markLaunched: () -> Unit
) {
    if (launched || streams.none { it.isReadyForDebridPreparation() }) {
        return
    }
    markLaunched()
    // Off the main thread, like the stream screen: each prepared link rewrites the stream list.
    scope.launch(kotlinx.coroutines.Dispatchers.Default) {
        val playerSettings = playerSettingsDataStore.playerSettings.first()
        directDebridStreamPreparer.prepare(
            streams = streams,
            season = season,
            episode = episode,
            playerSettings = playerSettings,
            installedAddonNames = installedAddonNames
        ) { original, prepared ->
            replacePreparedSourceStream(original, prepared)
        }
    }
}

private fun PlayerRuntimeController.replacePreparedSourceStream(
    original: Stream,
    prepared: Stream
) {
    _uiState.update { state ->
        val updatedStreams = replacePreparedFlatStreams(
            streams = state.sourceAllStreams,
            original = original,
            prepared = prepared
        )
        if (updatedStreams == state.sourceAllStreams) {
            state
        } else {
            val selectedAddon = state.sourceSelectedAddonFilter
            val fullFiltered = updatedStreams.filterByAddon(selectedAddon)
            sourceFilterFullList = fullFiltered
            val pageEnd = state.sourceFilteredStreams.size.coerceAtMost(fullFiltered.size)
                .coerceAtLeast(SOURCE_FILTER_PAGE_SIZE.coerceAtMost(fullFiltered.size))
            state.copy(
                sourceAllStreams = updatedStreams,
                sourceFilteredStreams = if (pageEnd >= fullFiltered.size) fullFiltered
                    else fullFiltered.subList(0, pageEnd)
            )
        }
    }
}

internal fun PlayerRuntimeController.dismissSourcesPanel() {
    sourceStreamsScope?.cancel()
    sourceStreamsScope = null
    sourceStreamsJob = null
    sourceChipErrorDismissJob?.cancel()
    streamRepository.setLocalPluginSearchPaused(true)
    _uiState.update {
        it.copy(
            showSourcesPanel = false,
            isLoadingSourceStreams = false
        )
    }
    scheduleHideControls()
}

internal fun PlayerRuntimeController.filterSourceStreamsByAddon(addonName: String?) {
    val allStreams = _uiState.value.sourceAllStreams
    val fullFiltered = allStreams.filterByAddon(addonName)
    sourceFilterFullList = fullFiltered
    val paginatedStreams = if (fullFiltered.size > SOURCE_FILTER_PAGE_SIZE) {
        fullFiltered.subList(0, SOURCE_FILTER_PAGE_SIZE)
    } else {
        fullFiltered
    }
    _uiState.update {
        it.copy(
            sourceSelectedAddonFilter = addonName,
            sourceFilteredStreams = paginatedStreams
        )
    }
}

internal fun PlayerRuntimeController.expandSourceFilteredStreamsIfNeeded() {
    val current = _uiState.value.sourceFilteredStreams
    val full = sourceFilterFullList
    if (current.size >= full.size) return
    val nextEnd = (current.size + SOURCE_FILTER_PAGE_SIZE).coerceAtMost(full.size)
    _uiState.update {
        it.copy(sourceFilteredStreams = full.subList(0, nextEnd))
    }
}

private const val SOURCE_FILTER_PAGE_SIZE = 100

private suspend fun PlayerRuntimeController.updateSourceChipsForFetchStart(
    type: String,
    videoId: String,
    installedAddons: List<com.nuvio.tv.domain.model.Addon>
) {
    val addonNames = installedAddons
        .filter { it.supportsStreamResourceForChip(type, videoId) }
        .map { it.displayName }

    val pluginNames = try {
        if (!serverStreams.isNativeRequest(videoId) && pluginManager.pluginsEnabled.first()) {
            val mediaType = when (type.lowercase()) {
                "series", "tv", "show" -> "tv"
                else -> type.lowercase()
            }
            val groupByRepository = pluginManager.groupStreamsByRepository.first()
            val scrapers = pluginManager.enabledScrapers.first()
                .filter { it.supportsType(mediaType) }
            if (groupByRepository) {
                val repositoriesById = pluginManager.repositories.first().associateBy { it.id }
                scrapers
                    .map { scraper ->
                        repositoriesById[scraper.repositoryId]?.name?.takeIf { it.isNotBlank() } ?: scraper.name
                    }
                    .distinct()
            } else {
                scrapers
                    .map { it.name }
                    .distinct()
            }
        } else {
            emptyList()
        }
    } catch (_: Exception) {
        emptyList()
    }

    val ordered = (serverSourceNames(type, videoId) + addonNames + pluginNames).distinct()
    _uiState.update {
        it.copy(
            sourceChips = ordered.map { name -> SourceChipItem(name, SourceChipStatus.LOADING) }
        )
    }
}

private fun PlayerRuntimeController.mergeSourceChipStatuses(
    existing: List<SourceChipItem>,
    succeededNames: List<String>
): List<SourceChipItem> {
    if (existing.isEmpty()) {
        return succeededNames.distinct().map { SourceChipItem(it, SourceChipStatus.SUCCESS) }
    }

    val successSet = succeededNames.toSet()
    val updated = existing.filter { it.status != SourceChipStatus.SUCCESS || it.name in successSet }
        .map { chip -> if (chip.name in successSet) chip.copy(status = SourceChipStatus.SUCCESS) else chip }
        .toMutableList()

    val known = updated.map { it.name }.toSet()
    succeededNames.forEach { name ->
        if (name !in known) updated += SourceChipItem(name, SourceChipStatus.SUCCESS)
    }
    return updated
}

private fun PlayerRuntimeController.markRemainingSourceChipsAsError() {
    var markedAnyError = false
    _uiState.update { state ->
        if (!state.sourceChips.any { it.status == SourceChipStatus.LOADING }) return@update state
        markedAnyError = true
        state.copy(
            sourceChips = state.sourceChips.map { chip ->
                if (chip.status == SourceChipStatus.LOADING) {
                    chip.copy(status = SourceChipStatus.ERROR)
                } else {
                    chip
                }
            }
        )
    }
    if (!markedAnyError) return

    sourceChipErrorDismissJob?.cancel()
    sourceChipErrorDismissJob = scope.launch {
        delay(1600L)
        _uiState.update { state ->
            state.copy(
                sourceChips = state.sourceChips.filterNot { it.status == SourceChipStatus.ERROR }
            )
        }
    }
}

private suspend fun PlayerRuntimeController.updateEpisodeSourceChipsForFetchStart(
    type: String,
    videoId: String,
    installedAddons: List<com.nuvio.tv.domain.model.Addon>
) {
    val addonNames = installedAddons
        .filter { it.supportsStreamResourceForChip(type, videoId) }
        .map { it.displayName }

    val pluginNames = try {
        if (!serverStreams.isNativeRequest(videoId) && pluginManager.pluginsEnabled.first()) {
            val mediaType = when (type.lowercase()) {
                "series", "tv", "show" -> "tv"
                else -> type.lowercase()
            }
            val groupByRepository = pluginManager.groupStreamsByRepository.first()
            val scrapers = pluginManager.enabledScrapers.first()
                .filter { it.supportsType(mediaType) }
            if (groupByRepository) {
                val repositoriesById = pluginManager.repositories.first().associateBy { it.id }
                scrapers
                    .map { scraper ->
                        repositoriesById[scraper.repositoryId]?.name?.takeIf { it.isNotBlank() } ?: scraper.name
                    }
                    .distinct()
            } else {
                scrapers
                    .map { it.name }
                    .distinct()
            }
        } else {
            emptyList()
        }
    } catch (_: Exception) {
        emptyList()
    }

    val ordered = buildList {
        addAll(serverSourceNames(type, videoId))
        addAll(addonNames)
        addAll(pluginNames)
    }.distinct()
    _uiState.update {
        it.copy(
            episodeSourceChips = ordered.map { name -> SourceChipItem(name, SourceChipStatus.LOADING) }
        )
    }
}

private fun PlayerRuntimeController.markRemainingEpisodeSourceChipsAsError() {
    var markedAnyError = false
    _uiState.update { state ->
        if (!state.episodeSourceChips.any { it.status == SourceChipStatus.LOADING }) return@update state
        markedAnyError = true
        state.copy(
            episodeSourceChips = state.episodeSourceChips.map { chip ->
                if (chip.status == SourceChipStatus.LOADING) {
                    chip.copy(status = SourceChipStatus.ERROR)
                } else {
                    chip
                }
            }
        )
    }
    if (!markedAnyError) return

    scope.launch {
        delay(1600L)
        _uiState.update { state ->
            state.copy(
                episodeSourceChips = state.episodeSourceChips.filterNot { it.status == SourceChipStatus.ERROR }
            )
        }
    }
}

private fun com.nuvio.tv.domain.model.Addon.supportsStreamResourceForChip(type: String, videoId: String): Boolean {
    return resources.any { resource ->
        resource.name == "stream" &&
            (resource.types.isEmpty() || resource.types.any { it.equals(type, ignoreCase = true) }) &&
            run {
                val prefixes = resource.idPrefixes?.takeIf { it.isNotEmpty() }
                    ?: idPrefixes.takeIf { it.isNotEmpty() }
                prefixes == null || prefixes.any { prefix -> videoId.startsWith(prefix) }
            }
    }
}

// The launch stream's filename belongs to that stream only, so a newly selected stream without a
// filename hint falls back to its own url rather than inheriting it.
internal fun streamFilenameFromUrl(url: String): String? =
    url.substringBefore('?').substringAfterLast('/', "")
        .takeIf { it.isNotBlank() && it.contains('.') }

private fun PlayerRuntimeController.applySelectedStreamState(
    stream: Stream,
    url: String,
    headers: Map<String, String>
) {
    val playbackRequest = PlayerMediaSourceFactory.normalizePlaybackRequest(url, headers)
    currentStreamUrl = playbackRequest.url
    currentHeaders = playbackRequest.headers
    currentClearKeys = stream.behaviorHints?.clearKeys
    currentFilename = stream.behaviorHints?.filename ?: streamFilenameFromUrl(playbackRequest.url)
    currentStreamResponseHeaders = stream.behaviorHints?.proxyHeaders?.response.orEmpty()
    currentStreamMimeType = PlayerMediaSourceFactory.inferMimeType(
        url = playbackRequest.url,
        filename = currentFilename,
        responseHeaders = currentStreamResponseHeaders,
        declaredType = stream.declaredType
    )
    // A source switch mints a new debrid link for the same file, and without a file index a
    // multi-file torrent could hand one file's bytes to another, so that case keys on the url.
    val fileIdx = stream.getEffectiveFileIdx()
    currentStreamCacheKey = stream.getEffectiveInfoHash()?.lowercase()?.takeIf { fileIdx != null }?.let { hash ->
        "$hash:$fileIdx"
    }
    parsingErrorProbeAttempted = false
    currentStreamBluray = null
    clipPlaylistProbedUrl = null
    resetDiscTitles()
    applyStreamMetadata(stream)
}

/**
 * Apply stream metadata that is common to both HTTP and torrent paths.
 * Ensures binge-group, addon info, and video hints are always set regardless
 * of stream type — critical for next-episode binge matching.
 */
internal fun PlayerRuntimeController.recordDistinctPluginPlay(
    bingeGroup: String?,
    playbackIdentity: String
) {
    val group = bingeGroup?.trim().orEmpty()
    if (scraperIdFromPluginBingeGroup(group) == null) return
    val identity = playbackIdentity.trim().ifEmpty { "$contentId|${currentSeason}|${currentEpisode}" }
    val key = "$group|$identity"
    if (key == recordedPluginPlayIdentity) return
    recordedPluginPlayIdentity = key
    pluginManager.recordPluginProviderPlay(group)
}

private fun PlayerRuntimeController.applyStreamMetadata(stream: Stream) {
    currentPlayingStream = stream
    currentStreamBingeGroup = stream.behaviorHints?.bingeGroup
    applyStreamAudioDelay(stream.behaviorHints?.audioDelayMs, stream.behaviorHints?.audioDelayLanguage)
    currentVideoHash = stream.behaviorHints?.videoHash
    currentVideoSize = stream.behaviorHints?.videoSize
    streamSubtitles = stream.subtitles
    currentAddonName = stream.addonName
    currentAddonLogo = stream.addonLogo
    currentStreamDescription = stream.description
    currentVideoCodec = null
    currentVideoWidth = null
    currentVideoHeight = null
    currentVideoBitrate = null
    persistBingeGroup(stream.behaviorHints?.bingeGroup, stream.behaviorHints?.filename, stream.infoHash)
}

// Persist binge group per content so subsequent episode plays
// (from CW, Details, or next-episode) can reuse the same source group.
private fun PlayerRuntimeController.persistBingeGroup(bingeGroup: String?, filename: String? = null, infoHash: String? = null) {
    val cid = contentId
    if (cid != null) {
        scope.launch(kotlinx.coroutines.NonCancellable) {
            bingeGroupCacheDataStore.replace(cid, bingeGroup, filename, infoHash)
        }
    }
}

/**
 * Moves the stream metadata onto the release an addon redirected playback to.
 *
 * Some addons fail over by redirecting the player to the next stream they listed, and the player
 * follows that silently, so without this the stream info, the filename hints and the saved link
 * keep describing the stream that never opened. The target is looked up
 * only among streams already in memory: a search started here would compete with playback.
 */
internal fun PlayerRuntimeController.handleStreamRedirect(requestedUrl: String, resolvedUrl: String) {
    scope.launch {
        if (requestedUrl != currentStreamUrl) return@launch
        val addonName = currentAddonName
        val target = findRedirectTargetStream(_uiState.value.sourceAllStreams, addonName, requestedUrl, resolvedUrl)
            ?: currentSourceStreamsRequest()?.let { request ->
                streamRepository.getCachedStreamsFromAllAddons(
                    type = request.type,
                    videoId = request.videoId,
                    season = request.season,
                    episode = request.episode
                )?.let { cached ->
                    findRedirectTargetStream(cached.flatMap { it.streams }, addonName, requestedUrl, resolvedUrl)
                }
            }
        if (target == null) {
            Log.d(PlayerRuntimeController.TAG, "Stream redirect matched no listed stream")
            return@launch
        }
        // The lookup suspends, so the user may have switched streams meanwhile.
        if (requestedUrl != currentStreamUrl) return@launch
        Log.i(
            PlayerRuntimeController.TAG,
            "Stream redirected to another listed release, now showing ${target.name ?: target.addonName}"
        )
        currentFilename = target.behaviorHints?.filename
        currentVideoHash = target.behaviorHints?.videoHash
        currentVideoSize = target.behaviorHints?.videoSize
        currentStreamBingeGroup = target.behaviorHints?.bingeGroup
        currentPlayingStream = target
        currentAddonName = target.addonName
        currentAddonLogo = target.addonLogo
        currentStreamDescription = target.description
        persistBingeGroup(currentStreamBingeGroup)
        _uiState.update {
            it.copy(
                currentStreamName = target.name ?: target.addonName,
                currentStreamAddonName = target.addonName,
                currentStreamDescription = target.description
            )
        }
        // The saved link points at the release that played, so a resume goes straight to it.
        val targetRequest = PlayerMediaSourceFactory.normalizePlaybackRequest(
            target.getStreamUrl() ?: resolvedUrl,
            currentHeaders
        )
        persistSelectedStreamForReuse(stream = target, url = targetRequest.url, headers = targetRequest.headers)
    }
}

private fun PlayerRuntimeController.persistSelectedStreamForReuse(
    stream: Stream,
    url: String,
    headers: Map<String, String>
) {
    if (!streamReuseLastLinkEnabled || stream.serverTarget != null) return

    val key = streamCacheKey ?: return
    val streamName = (stream.name?.takeIf { it.isNotBlank() } ?: stream.addonName)?.takeIf { it.isNotBlank() }
        ?: title

    scope.launch {
        streamLinkCacheDataStore.save(
            contentKey = key,
            url = url,
            streamName = streamName,
            headers = headers,
            filename = currentFilename,
            videoHash = currentVideoHash,
            videoSize = currentVideoSize,
            infoHash = stream.getEffectiveInfoHash(),
            fileIdx = stream.getEffectiveFileIdx(),
            bingeGroup = stream.behaviorHints?.bingeGroup,
            contentLanguage = contentLanguage,
            year = year,
            audioDelayMs = stream.behaviorHints?.audioDelayMs,
            audioDelayLanguage = stream.behaviorHints?.audioDelayLanguage,
            clearKeys = stream.behaviorHints?.clearKeys,
            addonName = stream.addonName,
            addonLogo = stream.addonLogo,
            streamDescription = stream.description
        )
    }
}

private fun PlayerRuntimeController.persistTorrentStreamForReuse(stream: Stream) {
    if (!streamReuseLastLinkEnabled) return

    val key = streamCacheKey ?: return
    val infoHash = stream.getEffectiveInfoHash() ?: return
    val streamName = (stream.name?.takeIf { it.isNotBlank() } ?: stream.addonName)?.takeIf { it.isNotBlank() }
        ?: title

    scope.launch {
        streamLinkCacheDataStore.save(
            contentKey = key,
            url = "",
            streamName = streamName,
            headers = emptyMap(),
            filename = stream.behaviorHints?.filename,
            videoHash = stream.behaviorHints?.videoHash,
            videoSize = stream.behaviorHints?.videoSize,
            infoHash = infoHash,
            fileIdx = stream.getEffectiveFileIdx(),
            sources = stream.sources,
            bingeGroup = stream.behaviorHints?.bingeGroup,
            contentLanguage = contentLanguage,
            year = year,
            audioDelayMs = stream.behaviorHints?.audioDelayMs,
            audioDelayLanguage = stream.behaviorHints?.audioDelayLanguage,
            clearKeys = stream.behaviorHints?.clearKeys,
            addonName = stream.addonName,
            addonLogo = stream.addonLogo,
            streamDescription = stream.description
        )
    }
}

private fun PlayerRuntimeController.openExternalStreamInBrowser(
    stream: Stream,
    fromEpisodePanel: Boolean
): Boolean {
    if (!stream.isExternal()) return false

    val externalUrl = stream.getStreamUrl()
    if (externalUrl.isNullOrBlank()) {
        _uiState.update {
            if (fromEpisodePanel) {
                it.finishEpisodeAutoPlaySearch(showStreamPicker = true).copy(
                    episodeStreamsError = context.getString(com.nuvio.tv.R.string.player_stream_error_invalid_external_url)
                )
            } else {
                it.copy(sourceStreamsError = context.getString(com.nuvio.tv.R.string.player_stream_error_invalid_external_url))
            }
        }
        return true
    }

    val browserIntent = Intent(Intent.ACTION_VIEW, Uri.parse(externalUrl))
        .addCategory(Intent.CATEGORY_BROWSABLE)
        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)

    runCatching {
        context.startActivity(browserIntent)
    }.onSuccess {
        _uiState.update {
            if (fromEpisodePanel) {
                it.copy(
                    showEpisodesPanel = false,
                    showEpisodeStreams = false,
                    isLoadingEpisodeStreams = false,
                    isEpisodeAutoPlaySearching = false,
                    episodeStreamsError = null
                )
            } else {
                it.copy(
                    showSourcesPanel = false,
                    isLoadingSourceStreams = false,
                    sourceStreamsError = null
                )
            }
        }
    }.onFailure { error ->
        _uiState.update {
            if (fromEpisodePanel) {
                it.finishEpisodeAutoPlaySearch(showStreamPicker = true).copy(
                    episodeStreamsError = error.message ?: context.getString(com.nuvio.tv.R.string.player_stream_error_open_external_link_failed)
                )
            } else {
                it.copy(sourceStreamsError = error.message ?: context.getString(com.nuvio.tv.R.string.player_stream_error_open_external_link_failed))
            }
        }
    }

    return true
}

@androidx.annotation.OptIn(UnstableApi::class)
internal fun PlayerRuntimeController.switchToSourceStream(
    stream: Stream
) {
    if (resolveUsenetForSwitch(stream, fromEpisodePanel = false)) return
    sourceStreamsScope?.cancel()
    sourceStreamsScope = null
    sourceStreamsJob = null
    streamRepository.setLocalPluginSearchPaused(true)
    if (openExternalStreamInBrowser(stream = stream, fromEpisodePanel = false)) {
        return
    }

    if (isTorrServerStream(stream)) {
        prepareTorrServerFilePicker(stream, currentSeason, currentEpisode)
        return
    }

    if (stream.serverTarget != null && stream.getStreamUrl().isNullOrBlank()) {
        debridResolveJob?.cancel()
        _uiState.update { it.copy(isLoadingSourceStreams = true, sourceStreamsError = null) }
        debridResolveJob = scope.launch {
            val prepared = prepareServerStream(stream)
            debridResolveJob = null
            if (prepared != null) {
                switchToSourceStream(prepared)
            } else {
                _uiState.update { it.copy(isLoadingSourceStreams = false) }
            }
        }
        return
    }

    if (stream.youTubeIdToResolve() != null) {
        debridResolveJob?.cancel()
        _uiState.update { it.copy(isLoadingSourceStreams = true, sourceStreamsError = null) }
        debridResolveJob = scope.launch {
            val resolved = resolveYouTubeStream(stream)
            debridResolveJob = null
            if (resolved != null) {
                switchToSourceStream(resolved)
            } else {
                _uiState.update {
                    it.copy(
                        isLoadingSourceStreams = false,
                        sourceStreamsError = context.getString(com.nuvio.tv.R.string.youtube_resolution_failed)
                    )
                }
            }
        }
        return
    }

    if (stream.isTorrent()) {
        debridResolveJob?.cancel()
        _uiState.update { it.copy(isLoadingSourceStreams = true, sourceStreamsError = null) }
        debridResolveJob = scope.launch {
            val resolved = resolveDirectDebridStreamIfNeeded(stream, currentSeason, currentEpisode)
            debridResolveJob = null
            if (resolved != null && !resolved.getStreamUrl().isNullOrBlank()) {
                switchToSourceStream(resolved)
            } else if (resolved != null) {
                if (isTorrServerStream(resolved)) {
                    prepareTorrServerFilePicker(resolved, currentSeason, currentEpisode)
                } else {
                    switchToTorrentSourceStream(resolved)
                }
            } else {
                _uiState.update {
                    it.copy(
                        isLoadingSourceStreams = false,
                        sourceStreamsError = context.getString(com.nuvio.tv.R.string.player_stream_error_invalid_url)
                    )
                }
            }
        }
        return
    }

    val url = stream.getStreamUrl()
    if (url.isNullOrBlank()) {
        if (stream.isDirectDebrid()) {
            debridResolveJob?.cancel()
            _uiState.update { it.copy(isLoadingSourceStreams = true, sourceStreamsError = null) }
            debridResolveJob = scope.launch {
                val resolved = resolveDirectDebridStreamIfNeeded(stream, currentSeason, currentEpisode)
                if (resolved != null && !resolved.getStreamUrl().isNullOrBlank()) {
                    debridResolveJob = null
                    switchToSourceStream(resolved)
                } else {
                    debridResolveJob = null
                    _uiState.update {
                        it.copy(
                            isLoadingSourceStreams = false,
                            sourceStreamsError = context.getString(com.nuvio.tv.R.string.player_stream_error_invalid_url)
                        )
                    }
                }
            }
            return
        }
        _uiState.update { it.copy(sourceStreamsError = context.getString(com.nuvio.tv.R.string.player_stream_error_invalid_url)) }
        return
    }

    com.nuvio.tv.core.usenet.UsenetSidecar.peek()?.releaseIfDifferent(url)
    // Stop any active torrent before switching to HTTP stream
    stopTorrentStream()

    nextEpisodeAutoPlayJob?.cancel()
    nextEpisodeAutoPlayJob = null
    cancelNextEpisodePreload()

    val resumePositionMs = currentPlaybackPositionMs()?.coerceAtLeast(0L) ?: 0L
    flushPlaybackSnapshotForSwitchOrExit()

    val newHeaders = PlayerMediaSourceFactory.sanitizeHeaders(
        stream.behaviorHints?.proxyHeaders?.request
    )

    resetLoadingOverlayForNewStream()
    releasePlayer(flushPlaybackState = false)

    applySelectedStreamState(
        stream = stream,
        url = url,
        headers = newHeaders
    )
    val playbackUrl = currentStreamUrl
    val playbackHeaders = currentHeaders
    persistSelectedStreamForReuse(stream = stream, url = playbackUrl, headers = playbackHeaders)
    persistStreamRouteState(stream, isTorrent = false)

    // Reset stream-state error flags for the new stream.
    hasRetriedCurrentStreamAfter416 = false
    resetErrorRetryState()
    hasRetriedCurrentStreamAfterUnexpectedNpe = false
    hasRetriedCurrentStreamAfterMediaPeriodHolderCrash = false
    subtitleDisabledByPersistedPreference = false
    subtitleAddonRestoredByPersistedPreference = false
    pendingRestoredAddonSubtitle = null
    lastSavedPosition = 0L
    _exoPlayer?.stop()
    resetLoadingOverlayForNewStream()

    _uiState.update {
        it.clearFrameRateDetection().copy(
            isBuffering = true,
            error = null,
            currentStreamName = stream.name ?: stream.addonName,
            currentStreamUrl = playbackUrl,
            currentStreamInfoHash = stream.infoHash ?: stream.clientResolve?.infoHash,
            currentStreamFileIdx = stream.clientResolve?.fileIdx,
            currentStreamAddonName = stream.addonName,
            currentStreamDescription = stream.description,
            audioTracks = emptyList(),
            subtitleTracks = emptyList(),
            selectedAudioTrackIndex = -1,
            selectedSubtitleTrackIndex = -1,
            chapters = emptyList(),
            showChaptersPanel = false,
            showSourcesPanel = false,
            isLoadingSourceStreams = false,
            sourceStreamsError = null,
            isTorrentStream = false
        )
    }
    if (resumePositionMs > 0L) {
        pendingResumeProgress = null
        _uiState.update { it.copy(pendingSeekPosition = resumePositionMs) }
    }
    clearChapterSkipState()
    recomputeMergedSkipIntervals()
    showStreamSourceIndicator(stream)
    resetPostPlayOverlayState(clearEpisode = false)

    _exoPlayer?.let { player ->
        scope.launch {
            try {
                val playerSettings = playerSettingsDataStore.playerSettings.first()
                runAfrPreflightIfEnabled(
                    url = playbackUrl,
                    headers = playbackHeaders,
                    frameRateMatchingMode = playerSettings.frameRateMatchingMode,
                    resolutionMatchingEnabled = playerSettings.resolutionMatchingEnabled,
                    mimeType = currentStreamMimeType
                )
                player.setMediaSource(
                    mediaSourceFactory.createMediaSource(
                        context = context,
                        url = playbackUrl,
                        headers = playbackHeaders,
                        filename = currentFilename,
                        responseHeaders = currentStreamResponseHeaders,
                        mimeTypeOverride = currentStreamMimeType,
                        audioDelayUsProvider = audioDelayUs::get,
                        cacheKey = currentStreamCacheKey,
                        bluray = currentStreamBluray,
                        clearKeys = currentClearKeys
                    )
                )
                player.playWhenReady = true
                com.nuvio.tv.core.usenet.UsenetStartupDiagnostics.mark(playbackUrl, "prepare")
                player.prepare()
                recordDistinctPluginPlay(
                    bingeGroup = stream.behaviorHints?.bingeGroup,
                    playbackIdentity = stream.getEffectiveInfoHash() ?: playbackUrl
                )
            } catch (e: Exception) {
                _uiState.update { it.copy(error = e.message ?: context.getString(com.nuvio.tv.R.string.player_error_play_stream_failed)) }
            }
        }
    } ?: run {
        val fallbackPosition = streamFallbackResumePosition
        if (fallbackPosition != null) {
            pendingResumeProgress = null
            _uiState.update { it.copy(pendingSeekPosition = fallbackPosition) }
        }
        initializePlayer(playbackUrl, playbackHeaders, startPaused = fallbackPosition != null && streamFallbackStartPaused)
        if (playbackUrl.isNotEmpty()) {
            recordDistinctPluginPlay(
                bingeGroup = stream.behaviorHints?.bingeGroup,
                playbackIdentity = stream.getEffectiveInfoHash() ?: playbackUrl
            )
        }
    }

    if (streamFallbackResumePosition == null) loadSavedProgressFor(currentSeason, currentEpisode)
}

internal fun PlayerRuntimeController.dismissEpisodesPanel() {
    episodeStreamsScope?.cancel()
    episodeStreamsScope = null
    episodeStreamsJob = null
    if (_uiState.value.isEpisodeAutoPlaySearching) {
        debridResolveJob?.cancel()
        debridResolveJob = null
    }
    streamRepository.setLocalPluginSearchPaused(true)
    _uiState.update {
        it.copy(
            showEpisodesPanel = false,
            showEpisodeStreams = false,
            isLoadingEpisodeStreams = false,
            isEpisodeAutoPlaySearching = false
        )
    }
    scheduleHideControls()
}

internal fun PlayerRuntimeController.selectEpisodesSeason(season: Int) {
    val all = _uiState.value.episodesAll
    if (all.isEmpty()) return

    val seasons = _uiState.value.episodesAvailableSeasons
    if (seasons.isNotEmpty() && season !in seasons) return

    val episodesForSeason = all
        .filter { (it.season ?: -1) == season }
        .sortedWith(compareBy<Video> { it.episode ?: Int.MAX_VALUE }.thenBy { it.title })

    _uiState.update {
        it.copy(
            episodesSelectedSeason = season,
            episodes = episodesForSeason
        )
    }
}

@androidx.annotation.OptIn(UnstableApi::class)
private fun PlayerRuntimeController.switchToTorrentSourceStream(
    stream: Stream
) {
    val infoHash = stream.getEffectiveInfoHash() ?: return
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
    _uiState.update {
        it.clearFrameRateDetection().copy(
            isBuffering = true,
            error = null,
            currentStreamName = stream.name ?: stream.addonName,
            currentStreamUrl = "",
            currentStreamInfoHash = stream.infoHash ?: stream.clientResolve?.infoHash,
            currentStreamFileIdx = stream.clientResolve?.fileIdx,
            currentStreamAddonName = stream.addonName,
            currentStreamDescription = stream.description,
            audioTracks = emptyList(),
            subtitleTracks = emptyList(),
            selectedAudioTrackIndex = -1,
            selectedSubtitleTrackIndex = -1,
            chapters = emptyList(),
            showChaptersPanel = false,
            showSourcesPanel = false,
            isLoadingSourceStreams = false,
            sourceStreamsError = null,
            isTorrentStream = true
        )
    }
    clearChapterSkipState()
    recomputeMergedSkipIntervals()
    applyStreamMetadata(stream)
    currentFilename = stream.behaviorHints?.filename
    showStreamSourceIndicator(stream)
    resetPostPlayOverlayState(clearEpisode = false)
    launchTorrentSourceStream(stream, infoHash, loadSavedProgress = true)
    persistTorrentStreamForReuse(stream)
    persistStreamRouteState(stream, isTorrent = true)
}

private fun PlayerRuntimeController.switchToTorrentEpisodeStream(
    stream: Stream,
    forcedTargetVideo: Video?,
    isAutoPlay: Boolean
) {
    val infoHash = stream.getEffectiveInfoHash()
    if (infoHash == null) {
        _uiState.update {
            it.finishEpisodeAutoPlaySearch(showStreamPicker = true).copy(
                isLoadingEpisodeStreams = false,
                episodeStreamsError = context.getString(com.nuvio.tv.R.string.player_stream_error_invalid_url)
            )
        }
        return
    }
    consecutiveAutoPlayCount = nextConsecutiveAutoPlayCount(
        currentCount = consecutiveAutoPlayCount,
        isAutoPlay = isAutoPlay
    )
    stopTorrentStream()
    switchToEpisodeStreamCommon(stream, forcedTargetVideo, showSourceIndicator = !isAutoPlay)
    // A torrent source never falls back, so the episode starts with nothing to fall back from.
    restartSourceFallback(playbackUrl = "", autoSelection = null)
    launchTorrentSourceStream(stream, infoHash, loadSavedProgress = true)
    persistTorrentStreamForReuse(stream)
    persistStreamRouteState(stream, isTorrent = true)
}

internal fun PlayerRuntimeController.loadEpisodesIfNeeded() {
    val type = contentType
    val id = contentId
    if (type.isNullOrBlank() || id.isNullOrBlank()) return
    if (type !in listOf("series", "tv")) return
    if (_uiState.value.episodesAll.isNotEmpty() || _uiState.value.isLoadingEpisodes) return

    scope.launch {
        _uiState.update { it.copy(isLoadingEpisodes = true, episodesError = null) }

        when (
            val result = metaRepository.getMetaFromAllAddons(type = type, id = id)
                .first { it !is NetworkResult.Loading }
        ) {
            is NetworkResult.Success -> {
                val allEpisodes = result.data.videos
                    .sortedWith(
                        compareBy<Video> { it.season ?: Int.MAX_VALUE }
                            .thenBy { it.episode ?: Int.MAX_VALUE }
                            .thenBy { it.title }
                    )

                applyMetaDetails(result.data)

                val seasons = allEpisodes
                    .mapNotNull { it.season }
                    .distinct()
                    .sorted()

                val preferredSeason = when {
                    currentSeason != null && seasons.contains(currentSeason) -> currentSeason
                    initialSeason != null && seasons.contains(initialSeason) -> initialSeason
                    else -> seasons.firstOrNull { it > 0 } ?: seasons.firstOrNull() ?: 1
                }

                val selectedSeason = preferredSeason ?: 1
                val episodesForSeason = allEpisodes
                    .filter { (it.season ?: -1) == selectedSeason }
                    .sortedWith(compareBy<Video> { it.episode ?: Int.MAX_VALUE }.thenBy { it.title })

                _uiState.update {
                    it.copy(
                        isLoadingEpisodes = false,
                        episodesAll = allEpisodes,
                        episodesAvailableSeasons = seasons,
                        episodesSelectedSeason = selectedSeason,
                        episodes = episodesForSeason,
                        episodesError = null
                    )
                }
            }

            is NetworkResult.Error -> {
                _uiState.update { it.copy(isLoadingEpisodes = false, episodesError = result.message) }
            }

            NetworkResult.Loading -> {
            }
        }
    }
}

internal fun PlayerRuntimeController.loadStreamsForEpisode(video: Video) {
    loadStreamsForEpisode(video = video, forceRefresh = false, manualSelection = false)
}

internal fun PlayerRuntimeController.buildEpisodeRequestKey(type: String, video: Video): String {
    return "$type|${video.id}|${video.season ?: -1}|${video.episode ?: -1}"
}

internal fun PlayerRuntimeController.loadStreamsForEpisode(video: Video, forceRefresh: Boolean) {
    loadStreamsForEpisode(video, forceRefresh, manualSelection = true)
}

internal fun PlayerRuntimeController.loadStreamsForEpisode(
    video: Video,
    forceRefresh: Boolean,
    manualSelection: Boolean
) {
    streamRepository.setLocalPluginSearchPaused(false)
    val type = contentType
    if (type.isNullOrBlank()) {
        _uiState.update { it.copy(episodeStreamsError = context.getString(com.nuvio.tv.R.string.player_stream_error_missing_content_type)) }
        return
    }

    val requestKey = buildEpisodeRequestKey(type = type, video = video)
    episodeStreamsScope?.cancel()
    episodeStreamsScope = null
    episodeStreamsJob = null
    if (_uiState.value.isEpisodeAutoPlaySearching) {
        debridResolveJob?.cancel()
        debridResolveJob = null
    }
    _uiState.update { it.finishEpisodeAutoPlaySearch() }
    val newScope = kotlinx.coroutines.CoroutineScope(scope.coroutineContext + kotlinx.coroutines.SupervisorJob())
    episodeStreamsScope = newScope
    episodeStreamsJob = newScope.launch {
        val playerSettings = when {
            manualSelection -> null
            hasObservedPlayerSettings -> currentPlayerSettingsForReport
            else -> playerSettingsDataStore.playerSettings.first()
        }
        val autoPlaySettings = playerSettings?.takeIf { it.streamAutoPlayMode != StreamAutoPlayMode.MANUAL }
        _uiState.update { it.copy(isEpisodeAutoPlaySearching = autoPlaySettings != null) }
        val state = _uiState.value
        val hasCachedPayload = state.episodeAllStreams.isNotEmpty() || state.episodeStreamsError != null
        if (!forceRefresh && requestKey == episodeStreamsCacheRequestKey && hasCachedPayload) {
            if (autoPlaySettings != null) {
                val selectedStream = selectEpisodeAutoPlayStream(
                    video = video,
                    settings = autoPlaySettings,
                    streams = state.episodeAllStreams
                )
                if (selectedStream != null) {
                    switchToEpisodeStream(
                        stream = selectedStream,
                        forcedTargetVideo = video,
                        isAutoPlay = true,
                        autoSelection = SourceFallbackHandoff.TriedSources.None
                    )
                    return@launch
                }
            }
            _uiState.update {
                it.copy(
                    showEpisodeStreams = true,
                    isLoadingEpisodeStreams = false,
                    isEpisodeAutoPlaySearching = false,
                    episodeStreamsForVideoId = video.id,
                    episodeStreamsSeason = video.season,
                    episodeStreamsEpisode = video.episode,
                    episodeStreamsTitle = video.title
                )
            }
            return@launch
        }

        val targetChanged = requestKey != episodeStreamsCacheRequestKey
        episodeStreamsCacheRequestKey = requestKey
        val previousAddonFilter = _uiState.value.episodeSelectedAddonFilter
        _uiState.update {
            it.copy(
                showEpisodeStreams = autoPlaySettings == null,
                isLoadingEpisodeStreams = true,
                episodeStreamsError = null,
                episodeAllStreams = if (forceRefresh || targetChanged) emptyList() else it.episodeAllStreams,
                episodeSelectedAddonFilter = if (forceRefresh || targetChanged) null else it.episodeSelectedAddonFilter,
                episodeFilteredStreams = if (forceRefresh || targetChanged) emptyList() else it.episodeFilteredStreams,
                episodeAvailableAddons = if (forceRefresh || targetChanged) emptyList() else it.episodeAvailableAddons,
                episodeSourceChips = if (forceRefresh || targetChanged) emptyList() else it.episodeSourceChips,
                episodeStreamsForVideoId = video.id,
                episodeStreamsSeason = video.season,
                episodeStreamsEpisode = video.episode,
                episodeStreamsTitle = video.title
            )
        }

        val installedAddons = streamAddonsFor(video.id)
        val installedAddonOrder = installedAddons.map { it.displayName }
        val sourceOrder = streamSourceOrder(installedAddons)
        val installedAddonNames = installedAddonOrder.toSet()
        val preferredServerNames = serverStreams.preferredSourceNames(type, video.id)
        val preferWatchedAddon = (
            if (hasObservedPlayerSettings) currentPlayerSettingsForReport
            else playerSettingsDataStore.playerSettings.first()
        ).streamAutoPlayPreferBingeGroupForNextEpisode
        val firstAddonName = currentAddonName.takeIf { preferWatchedAddon && video.id == nextEpisodeVideo?.id }
        var debridPreparationLaunched = false

        // The episode list and the fallback picker search every source. Plugin-only
        // continuation stays on automatic next-episode playback and prefetch.
        updateEpisodeSourceChipsForFetchStart(
            type,
            video.id,
            installedAddons
        )

        streamRepository.getStreamsFromAllAddons(
            type = type,
            videoId = video.id,
            season = video.season,
            episode = video.episode,
            forceRefresh = forceRefresh,
            priorityBingeGroup = currentStreamBingeGroup,
            contentId = contentId
        ).collect { result ->
            when (result) {
                is NetworkResult.Success -> {
                    val addonStreams = StreamAutoPlaySelector.orderAddonStreams(
                        result.data, sourceOrder, preferredServerNames, firstAddonName
                    )
                    val allStreams = addonStreams.flattenInSearchOrder()
                    val availableAddons = addonStreams.map { it.addonName }
                    val currentFilter = _uiState.value.episodeSelectedAddonFilter?.takeIf { it in availableAddons }
                    val filteredStreams = allStreams.filterByAddon(currentFilter)
                    _uiState.update {
                        it.copy(
                            isLoadingEpisodeStreams = false,
                            episodeAllStreams = allStreams,
                            episodeFilteredStreams = filteredStreams,
                            episodeSelectedAddonFilter = currentFilter,
                            episodeAvailableAddons = availableAddons,
                            episodeSourceChips = mergeSourceChipStatuses(
                                existing = it.episodeSourceChips,
                                succeededNames = addonStreams.map { group -> group.addonName }
                            ),
                            episodeStreamsError = null
                        )
                    }
                    launchEpisodeDebridPreparationIfNeeded(
                        launched = debridPreparationLaunched,
                        streams = allStreams,
                        season = video.season,
                        episode = video.episode,
                        installedAddonNames = installedAddonNames,
                    ) { debridPreparationLaunched = true }
                    scheduleEpisodeBadgeApplication()
                }

                is NetworkResult.Error -> {
                    _uiState.update {
                        it.copy(
                            isLoadingEpisodeStreams = false,
                            episodeStreamsError = result.message
                        )
                    }
                }

                NetworkResult.Loading -> {
                    _uiState.update { it.copy(isLoadingEpisodeStreams = true) }
                }
            }
        }
        markRemainingEpisodeSourceChipsAsError()
        if (autoPlaySettings != null) {
            val selectedStream = selectEpisodeAutoPlayStream(
                video = video,
                settings = autoPlaySettings,
                streams = _uiState.value.episodeAllStreams
            )
            if (selectedStream != null) {
                switchToEpisodeStream(
                    stream = selectedStream,
                    forcedTargetVideo = video,
                    isAutoPlay = true,
                    autoSelection = SourceFallbackHandoff.TriedSources.None
                )
            } else {
                _uiState.update {
                    it.finishEpisodeAutoPlaySearch(showStreamPicker = true).copy(
                        showEpisodeStreams = true,
                        isLoadingEpisodeStreams = false
                    )
                }
            }
        }
    }
}

private suspend fun PlayerRuntimeController.selectEpisodeAutoPlayStream(
    video: Video,
    settings: PlayerSettings,
    streams: List<Stream>
): Stream? {
    val installedAddonNames = streamAddonsFor(video.id).map { it.displayName }.toSet()
    return StreamAutoPlaySelector.selectAutoPlayStream(
        streams = streams,
        mode = settings.streamAutoPlayMode,
        regexPattern = settings.streamAutoPlayRegex,
        source = settings.streamAutoPlaySource,
        installedAddonNames = installedAddonNames,
        selectedAddons = settings.streamAutoPlaySelectedAddons,
        selectedPlugins = settings.streamAutoPlaySelectedPlugins
    )
}

private fun PlayerRuntimeController.launchEpisodeDebridPreparationIfNeeded(
    launched: Boolean,
    streams: List<Stream>,
    season: Int?,
    episode: Int?,
    installedAddonNames: Set<String>,
    markLaunched: () -> Unit
) {
    if (launched || streams.none { it.isReadyForDebridPreparation() }) {
        return
    }
    markLaunched()
    // Off the main thread, like the stream screen: each prepared link rewrites the stream list.
    scope.launch(kotlinx.coroutines.Dispatchers.Default) {
        val playerSettings = playerSettingsDataStore.playerSettings.first()
        directDebridStreamPreparer.prepare(
            streams = streams,
            season = season,
            episode = episode,
            playerSettings = playerSettings,
            installedAddonNames = installedAddonNames
        ) { original, prepared ->
            replacePreparedEpisodeStream(original, prepared)
        }
    }
}

private fun PlayerRuntimeController.replacePreparedEpisodeStream(
    original: Stream,
    prepared: Stream
) {
    _uiState.update { state ->
        val updatedStreams = replacePreparedFlatStreams(
            streams = state.episodeAllStreams,
            original = original,
            prepared = prepared
        )
        if (updatedStreams == state.episodeAllStreams) {
            state
        } else {
            val selectedAddon = state.episodeSelectedAddonFilter
            state.copy(
                episodeAllStreams = updatedStreams,
                episodeFilteredStreams = updatedStreams.filterByAddon(selectedAddon)
            )
        }
    }
}

private fun PlayerRuntimeController.replacePreparedFlatStreams(
    streams: List<Stream>,
    original: Stream,
    prepared: Stream
): List<Stream> {
    if (streams.isEmpty()) return streams
    return directDebridStreamPreparer.replacePreparedStream(
        groups = listOf(
            AddonStreams(
                addonName = "",
                addonLogo = null,
                streams = streams
            )
        ),
        original = original,
        prepared = prepared
    ).firstOrNull()?.streams ?: streams
}

internal fun List<Stream>.filterByAddon(addonName: String?): List<Stream> =
    if (addonName == null) {
        this
    } else {
        filter { it.addonGroupName == addonName }
    }

internal fun PlayerRuntimeController.reloadEpisodeStreams() {
    val state = _uiState.value
    val targetVideoId = state.episodeStreamsForVideoId
    val targetVideo = sequenceOf(
        state.episodes.firstOrNull { it.id == targetVideoId },
        state.episodesAll.firstOrNull { it.id == targetVideoId },
        state.episodes.firstOrNull {
            it.season == state.episodeStreamsSeason && it.episode == state.episodeStreamsEpisode
        },
        state.episodesAll.firstOrNull {
            it.season == state.episodeStreamsSeason && it.episode == state.episodeStreamsEpisode
        }
    ).firstOrNull { it != null }

    if (targetVideo != null) {
        loadStreamsForEpisode(video = targetVideo, forceRefresh = true)
    }
}

/**
 * @param autoSelection non-null when auto source selection picked [stream]: the sources it tried
 * before it, so the fallback to the next matching source goes on from them.
 */
internal fun PlayerRuntimeController.switchToEpisodeStream(
    stream: Stream,
    forcedTargetVideo: Video? = null,
    isAutoPlay: Boolean = false,
    continuingSelection: Boolean = false,
    fallbackStreams: List<Stream>? = null,
    autoSelection: SourceFallbackHandoff.TriedSources? = null
) {
    if (!continuingSelection) {
        beginStreamFallbackSession(stream, fallbackStreams ?: _uiState.value.episodeFilteredStreams.ifEmpty { _uiState.value.episodeAllStreams })
    }
    if (resolveUsenetForSwitch(stream, fromEpisodePanel = true, forcedTargetVideo, isAutoPlay)) return
    if (openExternalStreamInBrowser(stream = stream, fromEpisodePanel = true)) {
        return
    }

    val resolveSeason = forcedTargetVideo?.season ?: _uiState.value.episodeStreamsSeason ?: currentSeason
    val resolveEpisode = forcedTargetVideo?.episode ?: _uiState.value.episodeStreamsEpisode ?: currentEpisode

    if (isTorrServerStream(stream)) {
        if (isAutoPlay) {
            autoPlayTorrServerEpisode(stream, resolveSeason, resolveEpisode, forcedTargetVideo)
        } else {
            prepareTorrServerFilePicker(stream, resolveSeason, resolveEpisode)
        }
        return
    }

    if (stream.serverTarget != null && stream.getStreamUrl().isNullOrBlank()) {
        debridResolveJob?.cancel()
        _uiState.update { it.copy(isLoadingEpisodeStreams = true, episodeStreamsError = null) }
        debridResolveJob = scope.launch {
            val prepared = prepareServerStream(stream)
            debridResolveJob = null
            if (prepared != null) {
                switchToEpisodeStream(prepared, forcedTargetVideo, isAutoPlay, autoSelection = autoSelection)
            } else {
                _uiState.update {
                    it.finishEpisodeAutoPlaySearch(showStreamPicker = true).copy(isLoadingEpisodeStreams = false)
                }
            }
        }
        return
    }

    if (stream.youTubeIdToResolve() != null) {
        debridResolveJob?.cancel()
        _uiState.update { it.copy(isLoadingEpisodeStreams = true, episodeStreamsError = null) }
        debridResolveJob = scope.launch {
            val resolved = resolveYouTubeStream(stream)
            debridResolveJob = null
            if (resolved != null) {
                switchToEpisodeStream(resolved, forcedTargetVideo, isAutoPlay, autoSelection = autoSelection)
            } else {
                _uiState.update {
                    it.finishEpisodeAutoPlaySearch(showStreamPicker = true).copy(
                        isLoadingEpisodeStreams = false,
                        episodeStreamsError = context.getString(com.nuvio.tv.R.string.youtube_resolution_failed)
                    )
                }
            }
        }
        return
    }

    if (stream.isTorrent()) {
        debridResolveJob?.cancel()
        _uiState.update { it.copy(isLoadingEpisodeStreams = true, episodeStreamsError = null) }
        debridResolveJob = scope.launch {
            val resolved = resolveDirectDebridStreamIfNeeded(stream, resolveSeason, resolveEpisode)
            debridResolveJob = null
            if (resolved != null && !resolved.getStreamUrl().isNullOrBlank()) {
                switchToEpisodeStream(resolved, forcedTargetVideo, isAutoPlay, continuingSelection = true, autoSelection = autoSelection)
            } else if (resolved != null) {
                if (isTorrServerStream(resolved)) {
                    if (isAutoPlay) {
                        autoPlayTorrServerEpisode(resolved, resolveSeason, resolveEpisode, forcedTargetVideo)
                    } else {
                        prepareTorrServerFilePicker(resolved, resolveSeason, resolveEpisode)
                    }
                } else {
                    switchToTorrentEpisodeStream(resolved, forcedTargetVideo, isAutoPlay)
                }
            } else {
                _uiState.update {
                    it.finishEpisodeAutoPlaySearch(showStreamPicker = true).copy(
                        isLoadingEpisodeStreams = false,
                        episodeStreamsError = context.getString(com.nuvio.tv.R.string.player_stream_error_invalid_url)
                    )
                }
            }
        }
        return
    }

    val url = stream.getStreamUrl()
    if (url.isNullOrBlank()) {
        if (stream.isDirectDebrid()) {
            val resolveSeason = forcedTargetVideo?.season ?: _uiState.value.episodeStreamsSeason ?: currentSeason
            val resolveEpisode = forcedTargetVideo?.episode ?: _uiState.value.episodeStreamsEpisode ?: currentEpisode
            debridResolveJob?.cancel()
            _uiState.update { it.copy(isLoadingEpisodeStreams = true, episodeStreamsError = null) }
            debridResolveJob = scope.launch {
                val resolved = resolveDirectDebridStreamIfNeeded(stream, resolveSeason, resolveEpisode)
                if (resolved != null && !resolved.getStreamUrl().isNullOrBlank()) {
                    debridResolveJob = null
                    switchToEpisodeStream(resolved, forcedTargetVideo, isAutoPlay, continuingSelection = true, autoSelection = autoSelection)
                } else {
                    debridResolveJob = null
                    _uiState.update {
                        it.finishEpisodeAutoPlaySearch(showStreamPicker = true).copy(
                            isLoadingEpisodeStreams = false,
                            episodeStreamsError = context.getString(com.nuvio.tv.R.string.player_stream_error_invalid_url)
                        )
                    }
                }
            }
            return
        }
        _uiState.update {
            it.finishEpisodeAutoPlaySearch(showStreamPicker = true).copy(
                episodeStreamsError = context.getString(com.nuvio.tv.R.string.player_stream_error_invalid_url)
            )
        }
        return
    }

    consecutiveAutoPlayCount = nextConsecutiveAutoPlayCount(
        currentCount = consecutiveAutoPlayCount,
        isAutoPlay = isAutoPlay,
    )

    com.nuvio.tv.core.usenet.UsenetSidecar.peek()?.releaseIfDifferent(url)
    // Stop any active torrent before switching to HTTP stream
    stopTorrentStream()

    nextEpisodeAutoPlayJob?.cancel()
    nextEpisodeAutoPlayJob = null
    stillWatchingPromptJob?.cancel()
    stillWatchingPromptJob = null

    flushPlaybackSnapshotForSwitchOrExit()

    // Pause current playback immediately so the old stream doesn't continue
    // playing audio/video in the background while the new episode is being prepared.
    _exoPlayer?.stop()
    cancelAfrPreflight()

    val newHeaders = PlayerMediaSourceFactory.sanitizeHeaders(
        stream.behaviorHints?.proxyHeaders?.request
    )
    val targetVideo = forcedTargetVideo
        ?: _uiState.value.episodes.firstOrNull { it.id == _uiState.value.episodeStreamsForVideoId }

    currentStreamBingeGroup = stream.behaviorHints?.bingeGroup
    currentVideoHash = stream.behaviorHints?.videoHash
    currentVideoSize = stream.behaviorHints?.videoSize
    pendingAddonSubtitleLanguage = null
    pendingAddonSubtitleTrackId = null
    pendingAudioSelectionAfterSubtitleRefresh = null
    attachedAddonSubtitleKeys = emptySet()

    applySelectedStreamState(
        stream = stream,
        url = url,
        headers = newHeaders
    )
    val playbackUrl = currentStreamUrl
    val playbackHeaders = currentHeaders
    restartSourceFallback(playbackUrl, autoSelection)
    val targetVideoId = targetVideo?.id ?: _uiState.value.episodeStreamsForVideoId ?: currentVideoId
    // Do not persist an episode switch under the outgoing episode's reuse key.
    if (targetVideoId == currentVideoId) {
        persistSelectedStreamForReuse(stream = stream, url = playbackUrl, headers = playbackHeaders)
    }
    persistedTrackPreference = null
    subtitleDisabledByPersistedPreference = false
    subtitleAddonRestoredByPersistedPreference = false
    pendingRestoredAddonSubtitle = null
    hasRetriedCurrentStreamAfter416 = false
    resetErrorRetryState()
    currentVideoId = targetVideoId
    currentSeason = targetVideo?.season ?: _uiState.value.episodeStreamsSeason ?: currentSeason
    currentEpisode = targetVideo?.episode ?: _uiState.value.episodeStreamsEpisode ?: currentEpisode
    currentEpisodeTitle = targetVideo?.title ?: _uiState.value.episodeStreamsTitle ?: currentEpisodeTitle
    persistStreamRouteState(stream, isTorrent = false)
    // Until the new file loads, MPV keeps reporting the old one, which is often at its end.
    hasRenderedFirstFrame = false
    mpvView?.markMediaRequested(playbackUrl)
    endDetectionArmed = false
    mpvEofSeenClear = false
    exoEndOverrunHandled = false
    currentTraktEpisodeMapping = null
    currentTraktEpisodeMappingKey = null
    lastSavedPosition = 0L
    resetPlaybackTimeline()

    _uiState.update {
        it.clearFrameRateDetection().copy(
            isBuffering = true,
            error = null,
            currentSeason = currentSeason,
            currentEpisode = currentEpisode,
            currentVideoId = currentVideoId,
            currentEpisodeTitle = currentEpisodeTitle,
            currentStreamName = stream.name ?: stream.addonName,
            currentStreamUrl = playbackUrl,
            currentStreamInfoHash = stream.infoHash ?: stream.clientResolve?.infoHash,
            currentStreamFileIdx = stream.clientResolve?.fileIdx,
            currentStreamAddonName = stream.addonName,
            currentStreamDescription = stream.description,
            audioTracks = emptyList(),
            subtitleTracks = emptyList(),
            selectedAudioTrackIndex = -1,
            selectedSubtitleTrackIndex = -1,
            chapters = emptyList(),
            showChaptersPanel = false,
            showEpisodesPanel = false,
            showEpisodeStreams = false,
            isLoadingEpisodeStreams = false,
            episodeStreamsError = null,
            isTorrentStream = false,

            parentalWarnings = emptyList(),
            showParentalGuide = false,
            parentalGuideHasShown = false,

            activeSkipInterval = null,
            skipIntervalDismissed = false,
            postPlayMode = null,
            postPlayDismissedForCurrentEpisode = true,
            playbackEnded = false,
            isNextEpisodeMetadataResolved = false,
        )
    }
    if (!isAutoPlay) showStreamSourceIndicator(stream)
    recomputeNextEpisode(resetVisibility = true)

    updateEpisodeDescription()

    playbackStartedForParentalGuide = false
    skipIntervals = emptyList()
    apiSkipIntervals = emptyList()
    clearChapterSkipState()
    skipIntroFetchedKey = null
    lastActiveSkipType = null
    autoSkippedIntervalKeys.clear()

    fetchParentalGuide(contentId, contentType, currentSeason, currentEpisode)
    fetchSkipIntervals(contentId, currentSeason, currentEpisode)

    queuePlaybackRawEventLine(
        "LINK_SELECTED: source=in_player_source host=${playbackUrl.safeStreamTraceHost()} " +
            "streamName=${stream.name} addon=${stream.addonName} " +
            "contentId=${contentId ?: "n/a"} videoId=${currentVideoId ?: "n/a"} " +
            "S${currentSeason ?: "-"}E${currentEpisode ?: "-"} torrent=false"
    )
    preparePlaybackBeforeStart(
        url = playbackUrl,
        headers = playbackHeaders,
        loadSavedProgress = true
    )
    recordDistinctPluginPlay(
        bingeGroup = stream.behaviorHints?.bingeGroup,
        playbackIdentity = stream.getEffectiveInfoHash() ?: playbackUrl
    )
}

private fun String.safeStreamTraceHost(): String {
    return runCatching {
        Uri.parse(this).host ?: substringBefore("://").takeIf { it.isNotBlank() } ?: "unknown"
    }.getOrDefault("unknown")
}

/**
 * Shared episode stream setup used by both torrent and HTTP episode switching.
 */
private fun PlayerRuntimeController.switchToEpisodeStreamCommon(
    stream: Stream,
    forcedTargetVideo: Video? = null,
    showSourceIndicator: Boolean = true
) {
    episodeStreamsScope?.cancel()
    episodeStreamsScope = null
    episodeStreamsJob = null
    nextEpisodeAutoPlayJob?.cancel()
    nextEpisodeAutoPlayJob = null
    stillWatchingPromptJob?.cancel()
    stillWatchingPromptJob = null
    streamRepository.setLocalPluginSearchPaused(true)
    flushPlaybackSnapshotForSwitchOrExit()

    val targetVideo = forcedTargetVideo
        ?: _uiState.value.episodes.firstOrNull { it.id == _uiState.value.episodeStreamsForVideoId }

    resetLoadingOverlayForNewStream()
    releasePlayer(flushPlaybackState = false)

    applyStreamMetadata(stream)
    currentFilename = stream.behaviorHints?.filename

    persistedTrackPreference = null
    subtitleDisabledByPersistedPreference = false
    subtitleAddonRestoredByPersistedPreference = false
    pendingRestoredAddonSubtitle = null
    // Reset stream-state error flags for the new stream.
    hasRetriedCurrentStreamAfter416 = false
    hasRetriedCurrentStreamAfterUnexpectedNpe = false
    hasRetriedCurrentStreamAfterMediaPeriodHolderCrash = false

    currentVideoId = targetVideo?.id ?: _uiState.value.episodeStreamsForVideoId ?: currentVideoId
    currentSeason = targetVideo?.season ?: _uiState.value.episodeStreamsSeason ?: currentSeason
    currentEpisode = targetVideo?.episode ?: _uiState.value.episodeStreamsEpisode ?: currentEpisode
    currentEpisodeTitle = targetVideo?.title ?: _uiState.value.episodeStreamsTitle ?: currentEpisodeTitle
    refreshScrobbleItem()

    lastSavedPosition = 0L
    _exoPlayer?.stop()
    resetLoadingOverlayForNewStream()

    _uiState.update {
        it.clearFrameRateDetection().copy(
            isBuffering = true,
            error = null,
            currentSeason = currentSeason,
            currentEpisode = currentEpisode,
            currentEpisodeTitle = currentEpisodeTitle,
            currentStreamName = stream.name ?: stream.addonName,
            currentStreamUrl = "",
            currentStreamInfoHash = stream.infoHash ?: stream.clientResolve?.infoHash,
            currentStreamFileIdx = stream.clientResolve?.fileIdx,
            currentStreamAddonName = stream.addonName,
            currentStreamDescription = stream.description,
            audioTracks = emptyList(),
            subtitleTracks = emptyList(),
            selectedAudioTrackIndex = -1,
            selectedSubtitleTrackIndex = -1,
            chapters = emptyList(),
            showChaptersPanel = false,
            showEpisodesPanel = false,
            showEpisodeStreams = false,
            isLoadingEpisodeStreams = false,
            episodeStreamsError = null,
            isTorrentStream = true,

            parentalWarnings = emptyList(),
            showParentalGuide = false,
            parentalGuideHasShown = false,

            activeSkipInterval = null,
            skipIntervalDismissed = false,
            postPlayMode = null,
            postPlayDismissedForCurrentEpisode = true,
            playbackEnded = false,
            isNextEpisodeMetadataResolved = false,
        )
    }
    if (showSourceIndicator) showStreamSourceIndicator(stream)
    recomputeNextEpisode(resetVisibility = true)
    updateEpisodeDescription()
    refreshSubtitlesForCurrentEpisode()

    playbackStartedForParentalGuide = false
    skipIntervals = emptyList()
    apiSkipIntervals = emptyList()
    clearChapterSkipState()
    skipIntroFetchedKey = null
    lastActiveSkipType = null
    autoSkippedIntervalKeys.clear()

    fetchParentalGuide(contentId, contentType, currentSeason, currentEpisode)
    fetchSkipIntervals(contentId, currentSeason, currentEpisode)
}

internal fun PlayerRuntimeController.showEpisodeStreamPicker(video: Video, forceRefresh: Boolean = true) {
    _uiState.update {
        it.copy(
            showEpisodesPanel = true,
            showEpisodeStreams = true,
            showSourcesPanel = false,
            showControls = true,
            showAudioOverlay = false,
            showSubtitleOverlay = false,
            showTtsOverlay = false,
            showSubtitleStylePanel = false,
            showSubtitleTimingDialog = false,
            showSpeedDialog = false,
            showMoreDialog = false,
            episodesSelectedSeason = video.season ?: it.episodesSelectedSeason
        )
    }
    loadEpisodesIfNeeded()
    loadStreamsForEpisode(video = video, forceRefresh = forceRefresh)
}

internal suspend fun PlayerRuntimeController.resolveYouTubeStream(stream: Stream): Stream? {
    recordLoadingDiagnosticEvent(
        phase = "resolving_youtube",
        message = context.getString(com.nuvio.tv.R.string.youtube_resolving_stream),
        detail = stream.addonName
    )
    val resolved = youTubeStreamResolver.resolve(stream)
    recordLoadingDiagnosticEvent(
        phase = if (resolved != null) "resolving_youtube_done" else "resolving_youtube_failed",
        message = context.getString(com.nuvio.tv.R.string.youtube_resolving_stream),
        detail = stream.addonName
    )
    return resolved
}

internal suspend fun PlayerRuntimeController.resolveDirectDebridStreamIfNeeded(
    stream: Stream,
    season: Int?,
    episode: Int?
): Stream? {
    recordLoadingDiagnosticEvent(
        phase = "resolving_debrid",
        message = context.getString(com.nuvio.tv.R.string.player_loading_preparing),
        detail = stream.addonName
    )
    return when (val result = directDebridResolver.resolveToPlayableStream(stream, season, episode)) {
        is DirectDebridPlayableResult.Success -> {
            recordLoadingDiagnosticEvent(
                phase = "resolving_debrid_done",
                message = context.getString(com.nuvio.tv.R.string.player_loading_preparing),
                detail = stream.addonName
            )
            result.stream
        }
        DirectDebridPlayableResult.MissingApiKey,
        DirectDebridPlayableResult.NotCached,
        DirectDebridPlayableResult.Stale,
        DirectDebridPlayableResult.Error -> {
            recordLoadingDiagnosticEvent(
                phase = "resolving_debrid_failed",
                message = context.getString(com.nuvio.tv.R.string.player_loading_preparing),
                detail = result.javaClass.simpleName
            )
            null
        }
    }
}

/**
 * Starts fetching addon streams for the next episode in the background.
 * Results are stored in [StreamSearchSessionCache] so that the subsequent
 * [playNextEpisode] call hits the cache and plays instantly.
 */
internal fun PlayerRuntimeController.preloadNextEpisodeSources() {
    val nextVideo = nextEpisodeVideo ?: run {
        cancelNextEpisodePreload()
        return
    }
    if (nextEpisodePreloadVideoId == nextVideo.id) return
    cancelNextEpisodePreload()

    val type = contentType ?: return
    if (type.equals("cloud", ignoreCase = true)) return
    val nextInfo = _uiState.value.nextEpisode ?: return
    if (!nextInfo.hasAired) return

    nextEpisodePreloadVideoId = nextVideo.id
    val priorityAddon = currentPlayingStream?.addonName ?: currentAddonName
    nextEpisodePreloadJob = scope.launch {
        Log.d(PlayerRuntimeController.TAG, "Preloading sources for next episode: S${nextVideo.season}E${nextVideo.episode}")
        // The plugin-only modes continue a plugin series. After an addon stream they would
        // narrow the search and keep it from being reused by the episode picker.
        val continuingPlugin = scraperIdFromPluginBingeGroup(currentStreamBingeGroup) != null
        streamRepository.getStreamsWithProgressFromAllAddons(
            type = type,
            videoId = nextVideo.id,
            season = nextVideo.season,
            episode = nextVideo.episode,
            priorityBingeGroup = currentStreamBingeGroup,
            preferredPluginOnly = continuingPlugin,
            continuePluginOnly = continuingPlugin,
            contentId = contentId,
            priorityAddonName = priorityAddon
        ).collect { /* results cached by StreamSearchSessionCache */ }
    }
}

internal fun PlayerRuntimeController.cancelNextEpisodeWarmPrepare() {
    nextEpisodeWarmPrepareJob?.cancel()
    nextEpisodeWarmPrepareJob = null
    nextEpisodeWarmPrepared = null
}

internal fun PlayerRuntimeController.cancelNextEpisodePreload() {
    cancelNextEpisodeWarmPrepare()
    nextEpisodePreloadJob?.cancel()
    nextEpisodePreloadJob = null
    nextEpisodePreloadVideoId = null
}

/**
 * Near-end Tier-2 warm prepare: ranks already-cached sources on Dispatchers.Default and warms
 * ONLY the top-1 direct-debrid candidate so the subsequent playNextEpisode() hits memory cache.
 */
internal fun PlayerRuntimeController.warmPrepareNextEpisodeStreamIfEligible() {
    val nextVideo = nextEpisodeVideo ?: return
    val type = contentType ?: return
    if (type.equals("cloud", ignoreCase = true)) return
    if (nextEpisodeWarmPrepareJob?.isActive == true) return
    val existing = nextEpisodeWarmPrepared
    if (existing != null &&
        existing.videoId == nextVideo.id &&
        existing.sourceAddonName == (currentPlayingStream?.addonName ?: currentAddonName) &&
        existing.sourceBingeGroup == currentStreamBingeGroup &&
        (System.currentTimeMillis() - existing.preparedAtMs) < WARM_PREPARED_MAX_AGE_MS
    ) {
        return
    }

    val playerSettings = if (hasObservedPlayerSettings) {
        currentPlayerSettingsForReport
    } else {
        return
    }
    val shouldAutoSelectInManualMode =
        playerSettings.streamAutoPlayMode == StreamAutoPlayMode.MANUAL &&
            (playerSettings.streamAutoPlayNextEpisodeEnabled ||
                playerSettings.streamAutoPlayPreferBingeGroupForNextEpisode)
    if (playerSettings.streamAutoPlayMode == StreamAutoPlayMode.MANUAL && !shouldAutoSelectInManualMode) {
        return
    }
    val bingeGroupOnlyManualMode =
        shouldAutoSelectInManualMode &&
            !playerSettings.streamAutoPlayNextEpisodeEnabled &&
            playerSettings.streamAutoPlayPreferBingeGroupForNextEpisode
    if (bingeGroupOnlyManualMode) return

    val capturedAddonName = currentPlayingStream?.addonName ?: currentAddonName
    val capturedBingeGroup = currentStreamBingeGroup
    val reference = buildCurrentNextEpisodeSourceReference(
        playing = currentPlayingStream,
        addonName = currentAddonName,
        streamName = _uiState.value.currentStreamName,
        streamDescription = currentStreamDescription,
        sourceFilename = currentFilename,
        bingeGroup = currentStreamBingeGroup,
        infoHash = _uiState.value.currentStreamInfoHash,
        fileIdx = _uiState.value.currentStreamFileIdx,
        videoSize = currentVideoSize,
        currentSeason = currentSeason,
        currentEpisode = currentEpisode ?: 0,
        nextSeason = nextVideo.season,
        nextEpisode = nextVideo.episode ?: 0,
        playbackTechnicalHints = runCatching {
            playbackMatchText(playerMediaInfo(), emptyList())
        }.getOrNull()?.takeIf { it.isNotBlank() }
    ) ?: return

    nextEpisodeWarmPrepareJob = scope.launch {
        try {
            val cachedGroups = streamRepository.getCachedStreamsFromAllAddons(
                type = type,
                videoId = nextVideo.id,
                season = nextVideo.season,
                episode = nextVideo.episode
            ) ?: return@launch
            if (cachedGroups.isEmpty()) return@launch

            val installedAddonNames = streamAddonsFor(nextVideo.id).map { it.displayName }.toSet()
            val effectiveMode = if (shouldAutoSelectInManualMode) {
                StreamAutoPlayMode.FIRST_STREAM
            } else {
                playerSettings.streamAutoPlayMode
            }
            val effectiveSource = if (shouldAutoSelectInManualMode) {
                StreamAutoPlaySource.ALL_SOURCES
            } else {
                playerSettings.streamAutoPlaySource
            }
            val effectiveSelectedAddons = if (shouldAutoSelectInManualMode) emptySet() else playerSettings.streamAutoPlaySelectedAddons
            val effectiveSelectedPlugins = if (shouldAutoSelectInManualMode) emptySet() else playerSettings.streamAutoPlaySelectedPlugins
            val effectiveRegex = if (shouldAutoSelectInManualMode) "" else playerSettings.streamAutoPlayRegex

            val (refFp, decision) = withContext(Dispatchers.Default) {
                val fp = NextEpisodeSourceMatcher.referenceFingerprint(reference)
                val filteredGroups = cachedGroups.withoutAddonsWhenContinuingPlugin(capturedBingeGroup)
                val evaluated = evaluateNextEpisodeSelection(
                    groups = filteredGroups,
                    reference = reference,
                    searchCompleted = false,
                    waitElapsedForTargetAddon = false,
                    waitElapsedOverall = false,
                    mode = effectiveMode,
                    regexPattern = effectiveRegex,
                    source = effectiveSource,
                    installedAddonNames = installedAddonNames,
                    selectedAddons = effectiveSelectedAddons,
                    selectedPlugins = effectiveSelectedPlugins,
                    allowCrossAddonFallback = playerSettings.streamAutoPlayNextEpisodeFallbackEnabled,
                    referenceFingerprint = fp,
                    includeCrossAddonWhenTargetSelected = false
                )
                fp to evaluated
            }
            val selectedDecision = decision as? NextEpisodeSelectionDecision.Selected ?: return@launch
            val topCandidate = selectedDecision.orderedCandidates.firstOrNull() ?: return@launch

            nextEpisodeWarmPrepared = PreparedNextEpisodeCandidate(
                videoId = nextVideo.id,
                sourceAddonName = capturedAddonName,
                sourceBingeGroup = capturedBingeGroup,
                reference = reference,
                referenceFingerprint = refFp,
                orderedCandidates = selectedDecision.orderedCandidates,
                groups = cachedGroups,
                preparedAtMs = System.currentTimeMillis()
            )

            // Warm-resolve ONLY top-1 when it requires direct debrid resolution and is not yet cached.
            if (!topCandidate.isUsenet() &&
                directDebridResolver.shouldResolveToPlayableStream(topCandidate) &&
                directDebridResolver.cachedPlayableStream(topCandidate, nextVideo.season, nextVideo.episode) == null
            ) {
                Log.d(
                    PlayerRuntimeController.TAG,
                    "Warm-resolving top next-episode candidate from ${topCandidate.addonName} for S${nextVideo.season}E${nextVideo.episode}"
                )
                directDebridResolver.resolveToPlayableStream(topCandidate, nextVideo.season, nextVideo.episode)
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.d(PlayerRuntimeController.TAG, "Warm prepare skipped: ${e.message}")
        }
    }
}

internal fun PlayerRuntimeController.playNextEpisode(userInitiated: Boolean = false) {
    if (isPartyControlLocked) {
        if (userInitiated) partyBlocksControl()
        return
    }
    val nextVideo = nextEpisodeVideo ?: return
    val type = contentType ?: return
    val hasPreloadedNextEpisodeSources = nextEpisodePreloadVideoId == nextVideo.id

    val state = _uiState.value
    val nextInfo = state.nextEpisode ?: return
    if (!nextInfo.hasAired) {
        return
    }
    val activeAutoPlay = state.postPlayMode as? PostPlayMode.AutoPlay
    if (activeAutoPlay != null &&
        (activeAutoPlay.searching || activeAutoPlay.countdownSec != null)
    ) {
        return
    }

    if (type.equals("cloud", ignoreCase = true)) {
        playNextCloudLibraryFile(nextVideo = nextVideo, userInitiated = userInitiated)
        return
    }

    val episodeForMode = state.nextEpisode ?: nextInfo
    _uiState.update {
        it.copy(
            postPlayMode = PostPlayMode.AutoPlay(
                nextEpisode = episodeForMode,
                searching = true,
            ),
            playbackEnded = false,
        )
    }

    nextEpisodeAutoPlayJob?.cancel()
    nextEpisodeAutoPlayJob = scope.launch {
        val startedAtNanos = System.nanoTime()
        var matchTotalNanos = 0L
        try {
            streamRepository.setLocalPluginSearchPaused(false)
            val playerSettings = if (hasObservedPlayerSettings) {
                currentPlayerSettingsForReport
            } else {
                playerSettingsDataStore.playerSettings.first()
            }
            val shouldAutoSelectInManualMode =
                playerSettings.streamAutoPlayMode == StreamAutoPlayMode.MANUAL &&
                    (
                        playerSettings.streamAutoPlayNextEpisodeEnabled ||
                            playerSettings.streamAutoPlayPreferBingeGroupForNextEpisode
                        )
            val bingeGroupOnlyManualMode =
                shouldAutoSelectInManualMode &&
                    !playerSettings.streamAutoPlayNextEpisodeEnabled &&
                    playerSettings.streamAutoPlayPreferBingeGroupForNextEpisode
            if (playerSettings.streamAutoPlayMode == StreamAutoPlayMode.MANUAL && !shouldAutoSelectInManualMode) {
                _uiState.update {
                    it.copy(
                        postPlayMode = null,
                        postPlayDismissedForCurrentEpisode = true,
                    )
                }
                if (hasPreloadedNextEpisodeSources) {
                    episodeStreamsCacheRequestKey = null
                }
                // Keep what was preloaded instead of searching the addons a second time.
                showEpisodeStreamPicker(
                    video = nextVideo,
                    forceRefresh = !hasPreloadedNextEpisodeSources
                )
                return@launch
            }

            val installedAddons = streamAddonsFor(nextVideo.id)
            val installedAddonOrder = installedAddons.map { it.displayName }
            val installedAddonNamesSet = installedAddonOrder.toSet()
            var cachedSourceOrder: List<String>? = null
            suspend fun resolveSourceOrder(): List<String> =
                cachedSourceOrder ?: streamSourceOrder(installedAddons).also { cachedSourceOrder = it }
            val preferredServerNames = serverStreams.preferredSourceNames(type, nextVideo.id)
            val configDoneNanos = System.nanoTime()

            val effectiveMode = if (shouldAutoSelectInManualMode) {
                StreamAutoPlayMode.FIRST_STREAM
            } else {
                playerSettings.streamAutoPlayMode
            }
            val effectiveSource = if (shouldAutoSelectInManualMode) {
                StreamAutoPlaySource.ALL_SOURCES
            } else {
                playerSettings.streamAutoPlaySource
            }
            val effectiveSelectedAddons = if (shouldAutoSelectInManualMode) {
                emptySet()
            } else {
                playerSettings.streamAutoPlaySelectedAddons
            }
            val effectiveSelectedPlugins = if (shouldAutoSelectInManualMode) {
                emptySet()
            } else {
                playerSettings.streamAutoPlaySelectedPlugins
            }
            val effectiveRegex = if (shouldAutoSelectInManualMode) {
                ""
            } else {
                playerSettings.streamAutoPlayRegex
            }
            val allowCrossAddonFallback = playerSettings.streamAutoPlayNextEpisodeFallbackEnabled
            // The addon of the episode that is ending gets the first chance to supply the next one.
            val watchedAddonName = currentAddonName?.takeIf {
                it.isNotBlank() && playerSettings.streamAutoPlayPreferBingeGroupForNextEpisode
            }

            var selectedStream: Stream? = null
            var selectedOrderedCandidates: List<Stream> = emptyList()
            var lastSuccessData: List<AddonStreams>? = null
            var lastSettledAddons: Set<String> = emptySet()
            var autoSelectTriggered = false
            var timeoutElapsed = false
            var fallbackWaitElapsed = false
            var overallWaitElapsed = false
            var searchCompleted = false
            var lastError: NetworkResult.Error? = null
            var manualSelectionRequired = false
            var usedWarmPrepared = false

            // Fast-path: consume Tier-2 warm-prepared candidate when still fresh and source matches.
            val currentSourceAddon = currentPlayingStream?.addonName ?: currentAddonName
            val warmPrepared = nextEpisodeWarmPrepared?.takeIf { prepared ->
                !bingeGroupOnlyManualMode &&
                    prepared.videoId == nextVideo.id &&
                    prepared.sourceAddonName == currentSourceAddon &&
                    prepared.sourceBingeGroup == currentStreamBingeGroup &&
                    prepared.orderedCandidates.isNotEmpty() &&
                    (System.currentTimeMillis() - prepared.preparedAtMs) < WARM_PREPARED_MAX_AGE_MS
            }

            val reference: NextEpisodeSourceReference?
            val referenceFingerprint: StreamSpecFingerprint?
            if (warmPrepared != null) {
                usedWarmPrepared = true
                reference = warmPrepared.reference
                referenceFingerprint = warmPrepared.referenceFingerprint
                lastSuccessData = warmPrepared.groups
                selectedOrderedCandidates = warmPrepared.orderedCandidates
                selectedStream = warmPrepared.orderedCandidates.first()
                autoSelectTriggered = true
            } else {
                // The add-on and stream profile the viewer is on: the next episode should stay there.
                // Build from currentPlayingStream when available, or fall back to PlayerNavigationArgs
                // metadata for the initial episode launched from StreamScreen (where currentPlayingStream is null).
                reference = buildCurrentNextEpisodeSourceReference(
                    playing = currentPlayingStream,
                    addonName = currentAddonName,
                    streamName = _uiState.value.currentStreamName,
                    streamDescription = currentStreamDescription,
                    sourceFilename = currentFilename,
                    bingeGroup = currentStreamBingeGroup,
                    infoHash = _uiState.value.currentStreamInfoHash,
                    fileIdx = _uiState.value.currentStreamFileIdx,
                    videoSize = currentVideoSize,
                    currentSeason = currentSeason,
                    currentEpisode = currentEpisode ?: 0,
                    nextSeason = nextVideo.season,
                    nextEpisode = nextVideo.episode ?: 0,
                    playbackTechnicalHints = runCatching {
                        playbackMatchText(playerMediaInfo(), emptyList())
                    }.getOrNull()?.takeIf { it.isNotBlank() }
                )
                referenceFingerprint = reference?.let { ref ->
                    withContext(Dispatchers.Default) {
                        NextEpisodeSourceMatcher.referenceFingerprint(ref)
                    }
                }
            }

            val useMatcher = reference != null
            val searchSettled = CompletableDeferred<Unit>()
            val phase1Done = CompletableDeferred<Unit>()

            fun isTargetAddonSettled(data: List<AddonStreams>?, settled: Set<String>): Boolean {
                val sourceReference = reference ?: return true
                val hasRefAddon = sourceReference.addonName.isNotBlank() || !sourceReference.serverConnectionId.isNullOrBlank()
                if (!hasRefAddon) return true
                val targetGroup = data?.firstOrNull { NextEpisodeSourceMatcher.matchesReferenceAddon(it, sourceReference) }
                if (targetGroup != null) {
                    return targetGroup.streams.none { it.isPendingDebridCheck() }
                }
                val refName = sourceReference.addonName.trim()
                return refName.isNotEmpty() && settled.any { it.trim().equals(refName, ignoreCase = true) }
            }

            suspend fun evaluateSelection(): NextEpisodeSelectionDecision? {
                val data = lastSuccessData
                val sourceReference = reference ?: return null
                val refFp = referenceFingerprint ?: return null
                val settledSnapshot = lastSettledAddons
                val searchCompletedSnapshot = searchCompleted
                val timeoutElapsedSnapshot = timeoutElapsed
                val fallbackWaitElapsedSnapshot = fallbackWaitElapsed
                val overallWaitElapsedSnapshot = overallWaitElapsed
                val evalStart = System.nanoTime()
                val decision = withContext(Dispatchers.Default) {
                    val groups = data.orEmpty().withoutAddonsWhenContinuingPlugin(currentStreamBingeGroup)
                    if (bingeGroupOnlyManualMode) {
                        val targetGroup = groups.firstOrNull { group ->
                            NextEpisodeSourceMatcher.matchesReferenceAddon(group, sourceReference)
                        }
                        val targetStreams = targetGroup?.streams.orEmpty()
                        val targetBingeGroup = currentStreamBingeGroup?.trim().orEmpty()
                        val candidate = targetGroup?.let { group ->
                            val safeStreams = group.streams.filter { stream ->
                                NextEpisodeSourceMatcher.isSafePackEpisodeCandidate(stream, refFp)
                            }
                            val bingeMatch = if (targetBingeGroup.isNotEmpty()) {
                                StreamAutoPlaySelector.selectBingeGroupMatch(
                                    streams = safeStreams,
                                    targetBingeGroup = targetBingeGroup
                                )
                            } else {
                                null
                            }
                            bingeMatch ?: NextEpisodeSourceMatcher.rankSameAddonCandidates(
                                streams = safeStreams,
                                reference = sourceReference,
                                referenceFingerprint = refFp
                            ).firstOrNull()
                        }
                        if (candidate != null) return@withContext NextEpisodeSelectionDecision.Selected(listOf(candidate))
                        if (targetGroup != null) {
                            return@withContext if (targetStreams.any { it.isPendingDebridCheck() } &&
                                !searchCompletedSnapshot && !timeoutElapsedSnapshot
                            ) {
                                NextEpisodeSelectionDecision.Waiting
                            } else {
                                NextEpisodeSelectionDecision.ManualSelectionRequired
                            }
                        }
                        val settled = isTargetAddonSettled(data, settledSnapshot)
                        return@withContext if (settled || searchCompletedSnapshot || timeoutElapsedSnapshot) {
                            NextEpisodeSelectionDecision.ManualSelectionRequired
                        } else {
                            NextEpisodeSelectionDecision.Waiting
                        }
                    }
                    evaluateNextEpisodeSelection(
                        groups = groups,
                        reference = sourceReference,
                        searchCompleted = searchCompletedSnapshot,
                        waitElapsedForTargetAddon = timeoutElapsedSnapshot,
                        waitElapsedOverall = searchCompletedSnapshot || overallWaitElapsedSnapshot,
                        mode = effectiveMode,
                        regexPattern = effectiveRegex,
                        source = effectiveSource,
                        installedAddonNames = installedAddonNamesSet,
                        selectedAddons = effectiveSelectedAddons,
                        selectedPlugins = effectiveSelectedPlugins,
                        allowCrossAddonFallback = allowCrossAddonFallback,
                        referenceFingerprint = refFp,
                        includeCrossAddonWhenTargetSelected = false,
                        settledAddonNames = settledSnapshot,
                        waitElapsedForFallback = fallbackWaitElapsedSnapshot
                    )
                }
                matchTotalNanos += (System.nanoTime() - evalStart)
                return decision
            }

            suspend fun trySelectStream(data: List<AddonStreams>): Stream? {
                val sourceOrder = resolveSourceOrder()
                val orderedStreams = StreamAutoPlaySelector.orderAddonStreams(
                    data.withoutAddonsWhenContinuingPlugin(currentStreamBingeGroup),
                    sourceOrder,
                    preferredServerNames,
                    watchedAddonName
                )
                val allStreams = orderedStreams.flattenInSearchOrder()
                return StreamAutoPlaySelector.selectAutoPlayStream(
                    streams = allStreams,
                    mode = effectiveMode,
                    regexPattern = effectiveRegex,
                    source = effectiveSource,
                    installedAddonNames = installedAddonNamesSet,
                    selectedAddons = effectiveSelectedAddons,
                    selectedPlugins = effectiveSelectedPlugins,
                    preferredBingeGroup = if (playerSettings.streamAutoPlayPreferBingeGroupForNextEpisode) {
                        currentStreamBingeGroup
                    } else {
                        null
                    },
                    preferBingeGroupInSelection = playerSettings.streamAutoPlayPreferBingeGroupForNextEpisode,
                    bingeGroupOnly = bingeGroupOnlyManualMode
                )
            }

            suspend fun tryBingeGroupOnly(data: List<AddonStreams>): Stream? {
                if (currentStreamBingeGroup == null || !playerSettings.streamAutoPlayPreferBingeGroupForNextEpisode) return null
                val sourceOrder = resolveSourceOrder()
                val orderedStreams = StreamAutoPlaySelector.orderAddonStreams(
                    data.withoutAddonsWhenContinuingPlugin(currentStreamBingeGroup),
                    sourceOrder,
                    preferredServerNames,
                    watchedAddonName
                )
                val allStreams = orderedStreams.flattenInSearchOrder()
                // Early: binge group + filename match (most precise)
                val nextFilename = com.nuvio.tv.core.player.FilenameEpisodeMatcher.buildNextFilename(
                    filename = currentFilename.orEmpty(),
                    currentSeason = _uiState.value.currentSeason,
                    currentEpisode = _uiState.value.currentEpisode ?: 0,
                    nextSeason = nextVideo.season,
                    nextEpisode = nextVideo.episode ?: 0
                ) ?: currentFilename?.takeIf { it.isNotBlank() }
                if (nextFilename != null) {
                    val bingeAndFilename = StreamAutoPlaySelector.selectEarlyBingeGroupMatch(
                        allStreams.filter { stream ->
                            !stream.isExternal() &&
                                com.nuvio.tv.core.player.FilenameEpisodeMatcher.matches(
                                    stream.behaviorHints?.filename, nextFilename
                                )
                        },
                        currentStreamBingeGroup.orEmpty()
                    )
                    if (bingeAndFilename != null) return bingeAndFilename
                }
                return StreamAutoPlaySelector.selectAutoPlayStream(
                    streams = allStreams,
                    mode = effectiveMode,
                    regexPattern = effectiveRegex,
                    source = effectiveSource,
                    installedAddonNames = installedAddonNamesSet,
                    selectedAddons = effectiveSelectedAddons,
                    selectedPlugins = effectiveSelectedPlugins,
                    preferredBingeGroup = currentStreamBingeGroup,
                    preferBingeGroupInSelection = true,
                    bingeGroupOnly = true
                )
            }

            suspend fun tryFilenameOnly(data: List<AddonStreams>): Stream? {
                val nextFilename = com.nuvio.tv.core.player.FilenameEpisodeMatcher.buildNextFilename(
                    filename = currentFilename.orEmpty(),
                    currentSeason = _uiState.value.currentSeason,
                    currentEpisode = _uiState.value.currentEpisode ?: 0,
                    nextSeason = nextVideo.season,
                    nextEpisode = nextVideo.episode ?: 0
                ) ?: currentFilename?.takeIf { it.isNotBlank() }
                    ?: return null
                val sourceOrder = resolveSourceOrder()
                val orderedStreams = StreamAutoPlaySelector.orderAddonStreams(
                    data.withoutAddonsWhenContinuingPlugin(currentStreamBingeGroup),
                    sourceOrder,
                    preferredServerNames,
                    watchedAddonName
                )
                return orderedStreams.flattenInSearchOrder().firstOrNull { stream ->
                    !stream.isExternal() &&
                        com.nuvio.tv.core.player.FilenameEpisodeMatcher.matches(
                            stream.behaviorHints?.filename, nextFilename
                        )
                }
            }

            fun recordSelection(candidates: List<Stream>) {
                val top = candidates.firstOrNull() ?: return
                autoSelectTriggered = true
                selectedOrderedCandidates = candidates
                selectedStream = top
                phase1Done.complete(Unit)
                searchSettled.complete(Unit)
            }

            fun recordManualSelectionRequired() {
                manualSelectionRequired = true
                phase1Done.complete(Unit)
                searchSettled.complete(Unit)
            }

            if (!usedWarmPrepared) {
                val timeoutSeconds = playerSettings.streamAutoPlayTimeoutSeconds
                val targetAddonWaitMs = when {
                    PlayerSettings.isBoundedTimeout(timeoutSeconds) -> timeoutSeconds * 1_000L
                    timeoutSeconds == 0 -> INSTANT_TARGET_ADDON_WAIT_MS
                    else -> NEXT_EPISODE_HARD_TIMEOUT_MS
                }

                val continuingPlugin = scraperIdFromPluginBingeGroup(currentStreamBingeGroup) != null
                val innerJob = launch {
                    streamRepository.getStreamsWithProgressFromAllAddons(
                        type = type,
                        videoId = nextVideo.id,
                        season = nextVideo.season,
                        episode = nextVideo.episode,
                        priorityBingeGroup = currentStreamBingeGroup,
                        preferredPluginOnly = continuingPlugin,
                        continuePluginOnly = continuingPlugin,
                        contentId = contentId,
                        priorityAddonName = reference?.addonName?.takeIf { it.isNotBlank() }
                    ).collect { progress ->
                        lastSettledAddons = progress.settledAddonNames
                        when (val result = progress.result) {
                            is NetworkResult.Success -> lastSuccessData = result.data
                            is NetworkResult.Error -> lastError = result
                            NetworkResult.Loading -> Unit
                        }

                        if (!autoSelectTriggered && !manualSelectionRequired) {
                            if (useMatcher) {
                                val decision = evaluateSelection()
                                if (!autoSelectTriggered && !manualSelectionRequired) {
                                    when (decision) {
                                        is NextEpisodeSelectionDecision.Selected ->
                                            recordSelection(decision.orderedCandidates)
                                        NextEpisodeSelectionDecision.ManualSelectionRequired ->
                                            recordManualSelectionRequired()
                                        NextEpisodeSelectionDecision.Waiting, null -> {
                                            if (isTargetAddonSettled(lastSuccessData, lastSettledAddons)) {
                                                phase1Done.complete(Unit)
                                            }
                                        }
                                    }
                                }
                            } else {
                                val data = lastSuccessData
                                if (data != null) {
                                    val candidate = when {
                                        timeoutElapsed -> trySelectStream(data)
                                        playerSettings.streamAutoPlayPreferBingeGroupForNextEpisode ->
                                            tryBingeGroupOnly(data)
                                        else -> null
                                    }
                                    if (candidate != null && !autoSelectTriggered) {
                                        recordSelection(listOf(candidate))
                                    }
                                }
                            }
                        }
                    }
                    searchCompleted = true
                    phase1Done.complete(Unit)
                    if (!autoSelectTriggered && !manualSelectionRequired) {
                        if (useMatcher) {
                            val decision = evaluateSelection()
                            if (!autoSelectTriggered && !manualSelectionRequired) {
                                when (decision) {
                                    is NextEpisodeSelectionDecision.Selected ->
                                        recordSelection(decision.orderedCandidates)
                                    NextEpisodeSelectionDecision.ManualSelectionRequired ->
                                        recordManualSelectionRequired()
                                    NextEpisodeSelectionDecision.Waiting, null -> Unit
                                }
                            }
                        } else {
                            lastSuccessData?.let { data ->
                                trySelectStream(data)?.let { recordSelection(listOf(it)) }
                            }
                        }
                    }
                    searchSettled.complete(Unit)
                }

                val selectionDeadlineNanos = System.nanoTime() + NEXT_EPISODE_HARD_TIMEOUT_MS * 1_000_000L
                fun remainingSearchTimeMs(): Long =
                    ((selectionDeadlineNanos - System.nanoTime()).coerceAtLeast(0L) / 1_000_000L)

                // Phase 1 (event-driven, zero polling): wait for target add-on to select or settle.
                if (useMatcher && !autoSelectTriggered && !manualSelectionRequired && !searchCompleted) {
                    val targetWaitMs = minOf(targetAddonWaitMs, remainingSearchTimeMs())
                    if (targetWaitMs > 0L) {
                        withTimeoutOrNull(targetWaitMs) { phase1Done.await() }
                    }
                }
                timeoutElapsed = true

                // Legacy shortcut when no source reference is available.
                if (!useMatcher && !autoSelectTriggered && !manualSelectionRequired && allowCrossAddonFallback) {
                    lastSuccessData?.let { tryFilenameOnly(it)?.let { stream -> recordSelection(listOf(stream)) } }
                }

                // Phase 2: target add-on timed out or settled empty; apply brief fallback grace window
                // instead of blocking for the 5-minute ceiling or slow local plugins.
                if (!autoSelectTriggered && !manualSelectionRequired) {
                    when (val decision = if (useMatcher) evaluateSelection() else null) {
                        is NextEpisodeSelectionDecision.Selected ->
                            recordSelection(decision.orderedCandidates)
                        NextEpisodeSelectionDecision.ManualSelectionRequired ->
                            recordManualSelectionRequired()
                        else -> {
                            if (useMatcher && allowCrossAddonFallback && !searchCompleted) {
                                val graceMs = minOf(CROSS_ADDON_FALLBACK_GRACE_MS, remainingSearchTimeMs())
                                if (graceMs > 0L) {
                                    withTimeoutOrNull(graceMs) { searchSettled.await() }
                                }
                                fallbackWaitElapsed = true
                                if (!autoSelectTriggered && !manualSelectionRequired) {
                                    when (val graceDecision = evaluateSelection()) {
                                        is NextEpisodeSelectionDecision.Selected ->
                                            recordSelection(graceDecision.orderedCandidates)
                                        NextEpisodeSelectionDecision.ManualSelectionRequired ->
                                            recordManualSelectionRequired()
                                        else -> Unit
                                    }
                                }
                            }
                            if (!autoSelectTriggered && !manualSelectionRequired) {
                                val remainingWaitMs = remainingSearchTimeMs()
                                if (remainingWaitMs > 0L) {
                                    withTimeoutOrNull(remainingWaitMs) { searchSettled.await() }
                                }
                                if (!searchCompleted && remainingSearchTimeMs() == 0L) {
                                    overallWaitElapsed = true
                                }
                                if (!autoSelectTriggered && !manualSelectionRequired) {
                                    when (val finalDecision = if (useMatcher) evaluateSelection() else null) {
                                        is NextEpisodeSelectionDecision.Selected ->
                                            recordSelection(finalDecision.orderedCandidates)
                                        NextEpisodeSelectionDecision.ManualSelectionRequired ->
                                            recordManualSelectionRequired()
                                        else -> {
                                            if (!useMatcher) {
                                                lastSuccessData?.let { data ->
                                                    trySelectStream(data)?.let { recordSelection(listOf(it)) }
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
                innerJob.cancel()
            }

            val selectionDoneNanos = System.nanoTime()
            val candidateToResolve = selectedStream
            if (candidateToResolve != null) {
                val allStreamsSnapshot = lastSuccessData.orEmpty().flatMap { addon -> addon.streams }
                val resolveStartNanos = System.nanoTime()
                // Overlap link resolution (Direct Debrid / Media Server / YouTube) with the 3s countdown.
                val resolveDeferred = async {
                    resolveNextEpisodeStream(
                        selected = candidateToResolve,
                        nextVideo = nextVideo,
                        streams = allStreamsSnapshot,
                        preRankedCandidates = selectedOrderedCandidates,
                        playerSettings = playerSettings,
                        installedAddonNames = installedAddonNamesSet,
                        sourceReference = reference,
                        referenceFingerprint = referenceFingerprint,
                        allowCrossAddonFallback = allowCrossAddonFallback
                    )
                }

                var displayedSourceName = (candidateToResolve.name?.takeIf { it.isNotBlank() } ?: candidateToResolve.addonName).trim()
                var resolveFailedEarly = false
                for (remaining in 3 downTo 1) {
                    if (resolveDeferred.isCompleted) {
                        val completedRun = resolveDeferred.await()
                        val resolvedEarly = completedRun.resolved
                        if (resolvedEarly == null) {
                            resolveFailedEarly = true
                            break
                        }
                        displayedSourceName = (resolvedEarly.name?.takeIf { it.isNotBlank() } ?: resolvedEarly.addonName).trim()
                    }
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

                val resolveRun = if (resolveFailedEarly) {
                    resolveDeferred.await()
                } else {
                    if (!resolveDeferred.isCompleted) {
                        _uiState.update { current ->
                            val episodeForMode = current.nextEpisode ?: nextInfo
                            current.copy(
                                postPlayMode = PostPlayMode.AutoPlay(
                                    nextEpisode = episodeForMode,
                                    searching = true,
                                    sourceName = displayedSourceName,
                                    countdownSec = null,
                                ),
                            )
                        }
                    }
                    resolveDeferred.await()
                }
                val resolveDoneNanos = System.nanoTime()
                val streamToPlay = resolveRun.resolved

                Log.d(
                    PlayerRuntimeController.TAG,
                    "NextEpisodeAutoPlay timings: S${nextVideo.season}E${nextVideo.episode} " +
                        "cacheHit=$hasPreloadedNextEpisodeSources warmPrepared=$usedWarmPrepared " +
                        "configMs=${(configDoneNanos - startedAtNanos) / 1_000_000L} " +
                        "waitSelectMs=${(selectionDoneNanos - configDoneNanos) / 1_000_000L} " +
                        "matchMs=${matchTotalNanos / 1_000_000L} " +
                        "resolveOverlapMs=${(resolveDoneNanos - resolveStartNanos) / 1_000_000L} " +
                        "totalMs=${(resolveDoneNanos - startedAtNanos) / 1_000_000L} " +
                        "resolved=${streamToPlay != null}"
                )

                if (streamToPlay != null) {
                    _uiState.update {
                        it.copy(
                            postPlayMode = null,
                            postPlayDismissedForCurrentEpisode = true,
                            playbackEnded = false,
                        )
                    }
                    val sourceOrder = resolveSourceOrder()
                    switchToEpisodeStream(
                        stream = streamToPlay,
                        forcedTargetVideo = nextVideo,
                        isAutoPlay = !userInitiated,
                        fallbackStreams = StreamAutoPlaySelector.orderAddonStreams(
                            lastSuccessData.orEmpty(),
                            sourceOrder,
                            preferredServerNames,
                            watchedAddonName
                        ).flattenInSearchOrder(),
                        // Auto source selection picked it whether or not the user asked for the episode.
                        autoSelection = SourceFallbackHandoff.TriedSources(
                            keys = resolveRun.triedKeys,
                            attempts = resolveRun.attempts,
                            sourceReference = reference,
                            allowCrossAddonFallback = allowCrossAddonFallback
                        )
                    )
                } else {
                    _uiState.update {
                        it.copy(
                            postPlayMode = null,
                            postPlayDismissedForCurrentEpisode = true,
                        )
                    }
                    showEpisodeStreamPicker(
                        video = nextVideo,
                        forceRefresh = lastError != null || selectedStream != null
                    )
                }
            } else {
                Log.d(
                    PlayerRuntimeController.TAG,
                    "NextEpisodeAutoPlay timings: S${nextVideo.season}E${nextVideo.episode} " +
                        "cacheHit=$hasPreloadedNextEpisodeSources warmPrepared=$usedWarmPrepared " +
                        "configMs=${(configDoneNanos - startedAtNanos) / 1_000_000L} " +
                        "waitSelectMs=${(selectionDoneNanos - configDoneNanos) / 1_000_000L} " +
                        "matchMs=${matchTotalNanos / 1_000_000L} resolved=false"
                )
                _uiState.update {
                    it.copy(
                        postPlayMode = null,
                        postPlayDismissedForCurrentEpisode = true,
                    )
                }
                showEpisodeStreamPicker(
                    video = nextVideo,
                    forceRefresh = lastError != null
                )
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            _uiState.update {
                it.copy(
                    postPlayMode = null,
                    postPlayDismissedForCurrentEpisode = true,
                )
            }
            showEpisodeStreamPicker(video = nextVideo, forceRefresh = false)
        }
    }
}

private suspend fun PlayerRuntimeController.resolveSingleNextEpisodeCandidate(
    candidate: Stream,
    season: Int?,
    episode: Int?
): Stream? {
    return when {
        candidate.isUsenet() -> candidate
        candidate.serverTarget != null && candidate.getStreamUrl().isNullOrBlank() ->
            prepareServerStream(candidate)
        candidate.youTubeIdToResolve() != null ->
            resolveYouTubeStream(candidate)
        else ->
            resolveDirectDebridStreamIfNeeded(candidate, season, episode)
    }
}

/**
 * Resolves the stream auto-play picked for the next episode.
 *
 * When its debrid/server result cannot be played and falling back to the next matching source is on,
 * the next stream from [preRankedCandidates] (or ranked from [streams]) is resolved instead, up to
 * the configured number of further sources. Only when none resolves does the episode's source list
 * open. The run says which sources were tried, so the fallback in the player goes on from them if
 * the stream that resolved fails to start.
 */
private suspend fun PlayerRuntimeController.resolveNextEpisodeStream(
    selected: Stream,
    nextVideo: Video,
    streams: List<Stream>,
    preRankedCandidates: List<Stream> = emptyList(),
    playerSettings: PlayerSettings? = null,
    installedAddonNames: Set<String>? = null,
    sourceReference: NextEpisodeSourceReference? = null,
    referenceFingerprint: StreamSpecFingerprint? = null,
    allowCrossAddonFallback: Boolean
): AutoPlayFallbackRun<Stream, Unit> {
    val settings = playerSettings ?: playerSettingsDataStore.playerSettings.first()
    if (!settings.streamAutoPlayFallbackActive) {
        return AutoPlayFallbackRun(
            resolved = resolveSingleNextEpisodeCandidate(selected, nextVideo.season, nextVideo.episode),
            failure = null,
            triedKeys = setOf(selected.sourceFallbackKey()),
            attempts = 0
        )
    }
    val addonNames = installedAddonNames
        ?: streamAddonsFor(nextVideo.id).map { addon -> addon.displayName }.toSet()
    return resolveWithSourceFallback<Stream, Unit>(
        first = selected,
        maxSources = settings.streamAutoPlayFallbackMaxSources,
        resolve = { candidate ->
            resolveSingleNextEpisodeCandidate(candidate, nextVideo.season, nextVideo.episode)
                ?.let { resolved -> AutoPlayResolveAttempt.Resolved(resolved) }
                ?: AutoPlayResolveAttempt.Failed(Unit)
        },
        nextCandidate = { failed, triedKeys ->
            nextSourceFallbackCandidate(
                streams = streams,
                settings = settings,
                installedAddonNames = addonNames,
                triedKeys = triedKeys,
                failedAddonName = failed.addonName,
                failedInfoHash = failed.getEffectiveInfoHash(),
                sourceReference = sourceReference,
                allowCrossAddonFallback = allowCrossAddonFallback,
                preRankedCandidates = preRankedCandidates,
                referenceFingerprint = referenceFingerprint
            )?.also { next ->
                Log.i(
                    PlayerRuntimeController.TAG,
                    "Next episode source from ${failed.addonName} could not be resolved, " +
                        "falling back to ${next.name ?: next.addonName} from ${next.addonName}"
                )
            }
        }
    )
}

private fun PlayerRuntimeController.playNextCloudLibraryFile(
    nextVideo: Video,
    userInitiated: Boolean
) {
    val playbackContext = cloudPlaybackContext ?: return
    val nextFile = playbackContext.nextFile ?: return
    val nextInfo = _uiState.value.nextEpisode ?: return
    _uiState.update {
        it.copy(postPlayMode = PostPlayMode.AutoPlay(nextEpisode = nextInfo, searching = true))
    }

    nextEpisodeAutoPlayJob?.cancel()
    nextEpisodeAutoPlayJob = scope.launch {
        try {
            when (val result = withTimeoutOrNull(CLOUD_LIBRARY_AUTO_NEXT_TIMEOUT_MS) {
                cloudLibraryRepository.resolvePlayback(playbackContext.item, nextFile)
            }) {
                is com.nuvio.tv.core.cloud.CloudLibraryPlaybackResult.Success -> {
                    val filename = result.filename ?: nextFile.name
                    val stream = Stream(
                        name = playbackContext.item.providerName,
                        title = filename,
                        description = playbackContext.item.name,
                        url = result.url,
                        ytId = null,
                        infoHash = null,
                        fileIdx = null,
                        externalUrl = null,
                        behaviorHints = com.nuvio.tv.domain.model.StreamBehaviorHints(
                            notWebReady = null,
                            bingeGroup = null,
                            countryWhitelist = null,
                            proxyHeaders = null,
                            videoSize = result.videoSizeBytes ?: nextFile.sizeBytes,
                            filename = filename
                        ),
                        addonName = playbackContext.item.providerName,
                        addonLogo = null
                    )
                    val advancedContext = playbackContext.advanceTo(nextFile)
                    cloudSessionToken?.let { cloudPlaybackSessionStore.update(it, advancedContext) }
                    cloudPlaybackContext = advancedContext
                    _uiState.update { it.copy(title = filename) }
                    switchToEpisodeStream(
                        stream = stream,
                        forcedTargetVideo = nextVideo,
                        isAutoPlay = !userInitiated
                    )
                }
                else -> {
                    _uiState.update {
                        it.copy(
                            postPlayMode = null,
                            postPlayDismissedForCurrentEpisode = true,
                            error = context.getString(com.nuvio.tv.R.string.cloud_library_play_failed)
                        )
                    }
                }
            }
        } catch (error: CancellationException) {
            throw error
        } catch (_: Exception) {
            _uiState.update {
                it.copy(
                    postPlayMode = null,
                    postPlayDismissedForCurrentEpisode = true,
                    error = context.getString(com.nuvio.tv.R.string.cloud_library_play_failed)
                )
            }
        }
    }
}

private fun List<AddonStreams>.withoutAddonsWhenContinuingPlugin(bingeGroup: String?): List<AddonStreams> {
    if (scraperIdFromPluginBingeGroup(bingeGroup) == null) return this
    return mapNotNull { group ->
        val streams = group.streams.filter { stream ->
            scraperIdFromPluginBingeGroup(stream.behaviorHints?.bingeGroup) != null
        }
        if (streams.isEmpty()) null else group.copy(streams = streams)
    }
}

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

