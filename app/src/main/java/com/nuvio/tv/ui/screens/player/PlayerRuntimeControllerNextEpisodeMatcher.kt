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


internal fun PlayerRuntimeController.fastPreloadNextEpisodeSources() {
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

internal fun PlayerRuntimeController.fastCancelNextEpisodePreload() {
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
                val filteredGroups = cachedGroups.fastWithoutAddonsWhenContinuingPlugin(capturedBingeGroup)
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
                    includeCrossAddonWhenTargetSelected = false,
                    allowUncachedTorrents = torrServerConfigData.enabled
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

internal fun PlayerRuntimeController.fastPlayNextEpisode(userInitiated: Boolean = false) {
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

            // [CUSTOM-HOOK: M04-TorrServer] Fast-path: switch directly to the next episode file inside
            // the currently active TorrServer magnet/pack without re-searching external addons.
            val allowSamePackTorrServerShortcut =
                userInitiated ||
                    playerSettings.streamAutoPlayMode != StreamAutoPlayMode.MANUAL ||
                    shouldAutoSelectInManualMode
            if (allowSamePackTorrServerShortcut &&
                tryPlayNextEpisodeInCurrentTorrServerPack(
                    nextVideo = nextVideo,
                    nextInfo = episodeForMode,
                    userInitiated = userInitiated
                )
            ) {
                return@launch
            }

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
                val rawReference = buildCurrentNextEpisodeSourceReference(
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
                val hasTorrServerAddonProvider =
                    torrServerConfigData.enabled && torrServerConfigData.addonUrl.isNotBlank()
                reference = if (
                    rawReference != null &&
                    rawReference.addonName.equals(
                        com.nuvio.tv.core.torrent.TorrServerStreamProvider.PROVIDER_NAME,
                        ignoreCase = true
                    ) && !hasTorrServerAddonProvider
                ) {
                    rawReference.copy(addonName = "")
                } else {
                    rawReference
                }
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
                val allowUncachedTorrents = torrServerConfigData.enabled
                val decision = withContext(Dispatchers.Default) {
                    val groups = data.orEmpty().fastWithoutAddonsWhenContinuingPlugin(currentStreamBingeGroup)
                    if (bingeGroupOnlyManualMode) {
                        val hasRefAddon = sourceReference.addonName.isNotBlank() ||
                            !sourceReference.serverConnectionId.isNullOrBlank()
                        val targetGroup = if (hasRefAddon) {
                            groups.firstOrNull { group ->
                                NextEpisodeSourceMatcher.matchesReferenceAddon(group, sourceReference)
                            }
                        } else {
                            null
                        }
                        val targetStreams = targetGroup?.streams.orEmpty()
                        val targetBingeGroup = currentStreamBingeGroup?.trim().orEmpty()
                        val candidate = if (targetGroup != null) {
                            val safeStreams = targetGroup.streams.filter { stream ->
                                NextEpisodeSourceMatcher.isSafePackEpisodeCandidate(stream, refFp)
                            }
                            val bingeMatch = if (targetBingeGroup.isNotEmpty()) {
                                StreamAutoPlaySelector.selectBingeGroupMatch(
                                    streams = safeStreams,
                                    targetBingeGroup = targetBingeGroup,
                                    allowUncachedTorrents = allowUncachedTorrents
                                )
                            } else {
                                null
                            }
                            bingeMatch ?: NextEpisodeSourceMatcher.rankSameAddonCandidates(
                                streams = safeStreams,
                                reference = sourceReference,
                                referenceFingerprint = refFp,
                                allowUncachedTorrents = allowUncachedTorrents
                            ).firstOrNull()
                        } else if (!hasRefAddon && groups.isNotEmpty()) {
                            val allSafeStreams = groups.flatMap { it.streams }.filter { stream ->
                                NextEpisodeSourceMatcher.isSafePackEpisodeCandidate(stream, refFp)
                            }
                            val bingeMatch = if (targetBingeGroup.isNotEmpty()) {
                                StreamAutoPlaySelector.selectBingeGroupMatch(
                                    streams = allSafeStreams,
                                    targetBingeGroup = targetBingeGroup,
                                    allowUncachedTorrents = allowUncachedTorrents
                                )
                            } else {
                                null
                            }
                            bingeMatch ?: refFp.p2pInfoHash?.let { targetHash ->
                                allSafeStreams.firstOrNull { stream ->
                                    !stream.isExternal() &&
                                        StreamAutoPlaySelector.isPlayable(stream, allowUncachedTorrents = allowUncachedTorrents) &&
                                        stream.getEffectiveInfoHash()?.equals(targetHash, ignoreCase = true) == true
                                }
                            }
                        } else {
                            null
                        }
                        if (candidate != null) return@withContext NextEpisodeSelectionDecision.Selected(listOf(candidate))
                        if (targetGroup != null) {
                            return@withContext if (!allowUncachedTorrents &&
                                targetStreams.any { it.isPendingDebridCheck() } &&
                                !searchCompletedSnapshot && !timeoutElapsedSnapshot
                            ) {
                                NextEpisodeSelectionDecision.Waiting
                            } else {
                                NextEpisodeSelectionDecision.ManualSelectionRequired
                            }
                        }
                        val settled = hasRefAddon && isTargetAddonSettled(data, settledSnapshot)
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
                        waitElapsedForFallback = fallbackWaitElapsedSnapshot,
                        allowUncachedTorrents = allowUncachedTorrents
                    )
                }
                matchTotalNanos += (System.nanoTime() - evalStart)
                return decision
            }

            suspend fun trySelectStream(data: List<AddonStreams>): Stream? {
                val sourceOrder = resolveSourceOrder()
                val orderedStreams = StreamAutoPlaySelector.orderAddonStreams(
                    data.fastWithoutAddonsWhenContinuingPlugin(currentStreamBingeGroup),
                    sourceOrder,
                    preferredServerNames
                )
                val allStreams = orderedStreams.flatMap { it.streams }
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
                    data.fastWithoutAddonsWhenContinuingPlugin(currentStreamBingeGroup),
                    sourceOrder,
                    preferredServerNames
                )
                val allStreams = orderedStreams.flatMap { it.streams }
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
                    data.fastWithoutAddonsWhenContinuingPlugin(currentStreamBingeGroup),
                    sourceOrder,
                    preferredServerNames
                )
                return orderedStreams.flatMap { it.streams }.firstOrNull { stream ->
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
                            val hasRefAddon = reference != null &&
                                (reference.addonName.isNotBlank() || !reference.serverConnectionId.isNullOrBlank())
                            if (useMatcher && (allowCrossAddonFallback || !hasRefAddon) && !searchCompleted) {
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
                val skipCountdownForUserTorrServer = userInitiated && isTorrServerStream(candidateToResolve)
                if (!skipCountdownForUserTorrServer) {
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
                        fallbackStreams = StreamAutoPlaySelector.orderAddonStreams(lastSuccessData.orEmpty(), sourceOrder).flatMap { it.streams },
                        // Auto source selection picked it whether or not the user asked for the episode.
                        autoSelection = SourceFallbackHandoff.TriedSources(
                            keys = resolveRun.triedKeys,
                            attempts = resolveRun.attempts,
                            sourceReference = reference,
                            allowCrossAddonFallback = allowCrossAddonFallback
                        ),
                        autoSelectTorrServerFile = true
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
            Log.e(
                PlayerRuntimeController.TAG,
                "fastPlayNextEpisode failed for S${nextVideo.season}E${nextVideo.episode}",
                e
            )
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
        isTorrServerStream(candidate) && candidate.getStreamUrl().isNullOrBlank() -> candidate
        isTorrServerPlaybackUrl(candidate.getStreamUrl().orEmpty()) -> candidate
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

private fun List<AddonStreams>.fastWithoutAddonsWhenContinuingPlugin(bingeGroup: String?): List<AddonStreams> {
    if (scraperIdFromPluginBingeGroup(bingeGroup) == null) return this
    return mapNotNull { group ->
        val streams = group.streams.filter { stream ->
            scraperIdFromPluginBingeGroup(stream.behaviorHints?.bingeGroup) != null
        }
        if (streams.isEmpty()) null else group.copy(streams = streams)
    }
}

