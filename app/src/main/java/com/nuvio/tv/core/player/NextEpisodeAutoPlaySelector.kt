package com.nuvio.tv.core.player

import com.nuvio.tv.data.local.StreamAutoPlayMode
import com.nuvio.tv.data.local.StreamAutoPlaySource
import com.nuvio.tv.domain.model.AddonStreams
import com.nuvio.tv.domain.model.Stream
import com.nuvio.tv.domain.model.StreamDebridCacheState

internal fun buildCurrentNextEpisodeSourceReference(
    playing: Stream?,
    addonName: String?,
    streamName: String?,
    streamDescription: String?,
    sourceFilename: String?,
    bingeGroup: String?,
    infoHash: String?,
    fileIdx: Int?,
    videoSize: Long?,
    currentSeason: Int?,
    currentEpisode: Int,
    nextSeason: Int?,
    nextEpisode: Int,
    playbackTechnicalHints: String?
): NextEpisodeSourceReference? {
    val resolvedAddonName = playing?.addonName?.trim()?.takeIf { it.isNotEmpty() }
        ?: addonName?.trim().orEmpty()
    val resolvedStreamName = streamName?.takeIf { it.isNotBlank() }
        ?: playing?.name?.takeIf { it.isNotBlank() }
    val resolvedDescription = playing?.description?.takeIf { it.isNotBlank() }
        ?: streamDescription?.takeIf { it.isNotBlank() }
    val resolvedFilename = playing?.behaviorHints?.filename?.takeIf { it.isNotBlank() }
        ?: sourceFilename?.takeIf { it.isNotBlank() }
    val resolvedBingeGroup = playing?.behaviorHints?.bingeGroup?.takeIf { it.isNotBlank() }
        ?: bingeGroup?.takeIf { it.isNotBlank() }
    val resolvedInfoHash = playing?.getEffectiveInfoHash()?.takeIf { it.isNotBlank() }
        ?: infoHash?.takeIf { it.isNotBlank() }
    val resolvedFileIdx = playing?.getEffectiveFileIdx() ?: fileIdx
    val resolvedVideoSize = playing?.behaviorHints?.videoSize ?: videoSize

    if (playing == null &&
        resolvedAddonName.isEmpty() &&
        resolvedStreamName == null &&
        resolvedDescription == null &&
        resolvedFilename == null &&
        resolvedBingeGroup == null &&
        resolvedInfoHash == null
    ) {
        return null
    }

    return NextEpisodeSourceReference(
        addonName = resolvedAddonName,
        stream = playing,
        streamName = resolvedStreamName,
        streamDescription = resolvedDescription,
        sourceFilename = resolvedFilename,
        bingeGroup = resolvedBingeGroup,
        infoHash = resolvedInfoHash,
        fileIdx = resolvedFileIdx,
        videoSize = resolvedVideoSize,
        pluginSourceName = playing?.pluginSourceName,
        currentSeason = currentSeason,
        currentEpisode = currentEpisode,
        nextSeason = nextSeason,
        nextEpisode = nextEpisode,
        playbackTechnicalHints = playbackTechnicalHints
    )
}

internal sealed interface NextEpisodeSelectionDecision {
    data object Waiting : NextEpisodeSelectionDecision
    data class Selected(val orderedCandidates: List<Stream>) : NextEpisodeSelectionDecision
    data object ManualSelectionRequired : NextEpisodeSelectionDecision
}

internal fun Stream.isPendingDebridCheck(): Boolean =
    isTorrent() && debridCacheStatus?.state == StreamDebridCacheState.CHECKING

/**
 * Pure two-phase next-episode stream selector:
 * 1. Lock onto and wait for the target add-on currently playing (including its debrid cache checks)
 *    before allowing any faster add-on to preempt it.
 * 2. Rank streams inside the target add-on by similarity to [reference], and only append or fall
 *    back to other add-ons (also ranked by similarity) when [allowCrossAddonFallback] is enabled.
 */
internal fun evaluateNextEpisodeSelection(
    groups: List<AddonStreams>,
    reference: NextEpisodeSourceReference,
    searchCompleted: Boolean,
    waitElapsedForTargetAddon: Boolean,
    waitElapsedOverall: Boolean,
    mode: StreamAutoPlayMode,
    regexPattern: String,
    source: StreamAutoPlaySource,
    installedAddonNames: Set<String>,
    selectedAddons: Set<String>,
    selectedPlugins: Set<String>,
    allowCrossAddonFallback: Boolean,
    referenceFingerprint: StreamSpecFingerprint = NextEpisodeSourceMatcher.referenceFingerprint(reference),
    includeCrossAddonWhenTargetSelected: Boolean = true,
    settledAddonNames: Set<String> = emptySet(),
    waitElapsedForFallback: Boolean = false,
    allowUncachedTorrents: Boolean = false
): NextEpisodeSelectionDecision {
    val regex = if (mode == StreamAutoPlayMode.REGEX_MATCH) regexPattern else ""
    val hasReferenceAddon = reference.addonName.isNotBlank() || !reference.serverConnectionId.isNullOrBlank()
    val targetGroup = if (hasReferenceAddon) {
        groups.firstOrNull { NextEpisodeSourceMatcher.matchesReferenceAddon(it, reference) }
    } else {
        null
    }
    val targetAddonSettled = hasReferenceAddon &&
        reference.addonName.isNotBlank() &&
        settledAddonNames.any { it.trim().equals(reference.addonName.trim(), ignoreCase = true) }

    if (targetGroup != null) {
        val targetPlayable = NextEpisodeSourceMatcher.rankSameAddonCandidates(
            streams = targetGroup.streams,
            reference = reference,
            regexPattern = regex,
            referenceFingerprint = referenceFingerprint,
            allowUncachedTorrents = allowUncachedTorrents
        )
        val targetHasPendingDebrid = !allowUncachedTorrents &&
            targetGroup.streams.any { it.isPendingDebridCheck() }

        if (targetHasPendingDebrid && !searchCompleted && !waitElapsedForTargetAddon) {
            return NextEpisodeSelectionDecision.Waiting
        }

        if (targetPlayable.isNotEmpty()) {
            if (!includeCrossAddonWhenTargetSelected || !allowCrossAddonFallback) {
                return NextEpisodeSelectionDecision.Selected(targetPlayable)
            }
            val allStreams = groups.flatMap { it.streams }
            val crossAddon = NextEpisodeSourceMatcher.rankFallbackCandidates(
                streams = allStreams,
                reference = reference,
                mode = mode,
                regexPattern = regexPattern,
                source = source,
                installedAddonNames = installedAddonNames,
                selectedAddons = selectedAddons,
                selectedPlugins = selectedPlugins,
                allowCrossAddonFallback = true,
                referenceFingerprint = referenceFingerprint,
                allowUncachedTorrents = allowUncachedTorrents
            )
            return NextEpisodeSelectionDecision.Selected(targetPlayable + crossAddon)
        }

        // Target add-on has settled with 0 playable streams.
        if (!allowCrossAddonFallback) {
            return NextEpisodeSelectionDecision.ManualSelectionRequired
        }
        if (!searchCompleted && !waitElapsedOverall && !waitElapsedForFallback) {
            return NextEpisodeSelectionDecision.Waiting
        }
        val allStreams = groups.flatMap { it.streams }
        val crossAddon = NextEpisodeSourceMatcher.rankFallbackCandidates(
            streams = allStreams,
            reference = reference,
            mode = mode,
            regexPattern = regexPattern,
            source = source,
            installedAddonNames = installedAddonNames,
            selectedAddons = selectedAddons,
            selectedPlugins = selectedPlugins,
            allowCrossAddonFallback = true,
            referenceFingerprint = referenceFingerprint,
            allowUncachedTorrents = allowUncachedTorrents
        )
        return if (crossAddon.isNotEmpty()) {
            NextEpisodeSelectionDecision.Selected(crossAddon)
        } else if (searchCompleted || waitElapsedOverall) {
            NextEpisodeSelectionDecision.ManualSelectionRequired
        } else {
            NextEpisodeSelectionDecision.Waiting
        }
    }

    // Target add-on has not responded yet (or has no reference add-on name).
    if (hasReferenceAddon && !targetAddonSettled && !searchCompleted && !waitElapsedForTargetAddon) {
        return NextEpisodeSelectionDecision.Waiting
    }

    if (hasReferenceAddon && !allowCrossAddonFallback) {
        return if (targetAddonSettled || searchCompleted || waitElapsedForTargetAddon) {
            NextEpisodeSelectionDecision.ManualSelectionRequired
        } else {
            NextEpisodeSelectionDecision.Waiting
        }
    }

    if (!searchCompleted && !waitElapsedOverall && !waitElapsedForFallback) {
        return NextEpisodeSelectionDecision.Waiting
    }

    val allStreams = groups.flatMap { it.streams }
    val crossAddon = NextEpisodeSourceMatcher.rankFallbackCandidates(
        streams = allStreams,
        reference = reference,
        mode = mode,
        regexPattern = regexPattern,
        source = source,
        installedAddonNames = installedAddonNames,
        selectedAddons = selectedAddons,
        selectedPlugins = selectedPlugins,
        allowCrossAddonFallback = if (hasReferenceAddon) allowCrossAddonFallback else true,
        referenceFingerprint = referenceFingerprint,
        allowUncachedTorrents = allowUncachedTorrents
    )
    return if (crossAddon.isNotEmpty()) {
        NextEpisodeSelectionDecision.Selected(crossAddon)
    } else if (searchCompleted || waitElapsedOverall) {
        NextEpisodeSelectionDecision.ManualSelectionRequired
    } else {
        NextEpisodeSelectionDecision.Waiting
    }
}
