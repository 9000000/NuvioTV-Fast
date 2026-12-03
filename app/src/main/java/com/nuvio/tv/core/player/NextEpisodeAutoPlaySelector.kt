package com.nuvio.tv.core.player

import com.nuvio.tv.data.local.StreamAutoPlayMode
import com.nuvio.tv.data.local.StreamAutoPlaySource
import com.nuvio.tv.domain.model.AddonStreams
import com.nuvio.tv.domain.model.Stream
import com.nuvio.tv.domain.model.StreamDebridCacheState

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
    allowCrossAddonFallback: Boolean
): NextEpisodeSelectionDecision {
    val allStreams = groups.flatMap { it.streams }
    val regex = if (mode == StreamAutoPlayMode.REGEX_MATCH) regexPattern else ""
    val hasReferenceAddon = reference.addonName.isNotBlank() || !reference.serverConnectionId.isNullOrBlank()
    val targetGroup = if (hasReferenceAddon) {
        groups.firstOrNull { NextEpisodeSourceMatcher.matchesReferenceAddon(it, reference) }
    } else {
        null
    }

    if (targetGroup != null) {
        val targetPlayable = NextEpisodeSourceMatcher.rankSameAddonCandidates(
            streams = targetGroup.streams,
            reference = reference,
            regexPattern = regex
        )
        val targetHasPendingDebrid = targetGroup.streams.any { it.isPendingDebridCheck() }

        if (targetHasPendingDebrid && !searchCompleted && !waitElapsedForTargetAddon) {
            return NextEpisodeSelectionDecision.Waiting
        }

        if (targetPlayable.isNotEmpty()) {
            val crossAddon = NextEpisodeSourceMatcher.rankFallbackCandidates(
                streams = allStreams,
                reference = reference,
                mode = mode,
                regexPattern = regexPattern,
                source = source,
                installedAddonNames = installedAddonNames,
                selectedAddons = selectedAddons,
                selectedPlugins = selectedPlugins,
                allowCrossAddonFallback = allowCrossAddonFallback
            )
            return NextEpisodeSelectionDecision.Selected(targetPlayable + crossAddon)
        }

        // Target add-on has settled with 0 playable streams.
        if (!allowCrossAddonFallback) {
            return NextEpisodeSelectionDecision.ManualSelectionRequired
        }
        if (!searchCompleted && !waitElapsedOverall) {
            return NextEpisodeSelectionDecision.Waiting
        }
        val crossAddon = NextEpisodeSourceMatcher.rankFallbackCandidates(
            streams = allStreams,
            reference = reference,
            mode = mode,
            regexPattern = regexPattern,
            source = source,
            installedAddonNames = installedAddonNames,
            selectedAddons = selectedAddons,
            selectedPlugins = selectedPlugins,
            allowCrossAddonFallback = true
        )
        return if (crossAddon.isNotEmpty()) {
            NextEpisodeSelectionDecision.Selected(crossAddon)
        } else {
            NextEpisodeSelectionDecision.ManualSelectionRequired
        }
    }

    // Target add-on has not responded yet (or has no reference add-on name).
    if (hasReferenceAddon && !searchCompleted && !waitElapsedForTargetAddon) {
        return NextEpisodeSelectionDecision.Waiting
    }

    if (hasReferenceAddon && !allowCrossAddonFallback) {
        return if (searchCompleted || waitElapsedForTargetAddon) {
            NextEpisodeSelectionDecision.ManualSelectionRequired
        } else {
            NextEpisodeSelectionDecision.Waiting
        }
    }

    if (!searchCompleted && !waitElapsedOverall) {
        return NextEpisodeSelectionDecision.Waiting
    }

    val crossAddon = NextEpisodeSourceMatcher.rankFallbackCandidates(
        streams = allStreams,
        reference = reference,
        mode = mode,
        regexPattern = regexPattern,
        source = source,
        installedAddonNames = installedAddonNames,
        selectedAddons = selectedAddons,
        selectedPlugins = selectedPlugins,
        allowCrossAddonFallback = if (hasReferenceAddon) allowCrossAddonFallback else true
    )
    return if (crossAddon.isNotEmpty()) {
        NextEpisodeSelectionDecision.Selected(crossAddon)
    } else {
        NextEpisodeSelectionDecision.ManualSelectionRequired
    }
}
