package com.nuvio.tv.ui.screens.player

import android.media.AudioDeviceInfo
import android.util.Log
import androidx.annotation.OptIn
import androidx.media3.common.C
import androidx.media3.common.Format
import androidx.media3.common.PlaybackException
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.ExoPlaybackException
import androidx.media3.exoplayer.audio.AudioSink
import androidx.media3.exoplayer.trackselection.ExoTrackSelection
import androidx.media3.exoplayer.trackselection.MappingTrackSelector
import com.nuvio.tv.core.player.AudioPassthroughPolicy
import com.nuvio.tv.data.local.custom.SurroundForkSettings
import com.nuvio.tv.ui.screens.player.iec.LiveDirectAudioPlayback
import com.nuvio.tv.ui.screens.player.iec.PlatformIecAudioTrackFactory
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.util.concurrent.ConcurrentHashMap

private val activeRefusalProbeJobs = ConcurrentHashMap<String, Job>()

/**
 * Isolated runtime bridge for the fork's Surround / IEC 61937 / Passthrough-Return / Tunnel-Watch
 * features (1B). Keeps upstream [PlayerRuntimeControllerAudioDelayRoutes] free of fork logic.
 */

/**
 * Android answers every callback registration with an "added" event listing the outputs already
 * connected. Each new player registers again, so that echo is not a route change and must not
 * reset what was learned about the output during the same playback.
 */
internal fun addsOnlyKnownOutputs(knownOutputIds: Set<Int>, addedOutputIds: Collection<Int>): Boolean =
    addedOutputIds.isNotEmpty() && addedOutputIds.all { it in knownOutputIds }

/**
 * Each player gets its own IEC61937 probe and the tunnel watch's quiet time after an output change.
 * A bitstream track of the previous player whose release was not reported counts as closed from here.
 */
internal fun PlayerRuntimeController.rearmOutputChecksForNewPlayer() {
    LiveDirectAudioPlayback.noteOwnTrackClosed()
    PlatformIecAudioTrackFactory.invalidateIec61937ProbeMemo()
    noteOutputChangeForTunnelWatch()
}

internal fun PlayerRuntimeController.handleSurroundForkKnownDevicesAddedEcho(
    addedDevices: Array<out AudioDeviceInfo>
): Boolean {
    val addedOutputs = addedDevices.filter { it.isSink }.map { it.id }
    val repeat = addsOnlyKnownOutputs(knownAudioOutputDeviceIds, addedOutputs)
    knownAudioOutputDeviceIds = knownAudioOutputDeviceIds + addedOutputs
    if (!repeat) return false
    Log.d(
        PlayerRuntimeController.TAG,
        "Audio device added (count=${addedDevices.size}, outputs already connected); output findings kept"
    )
    if (!isReleasingPlayer &&
        _exoPlayer != null &&
        currentAudioOutputRoute?.isBluetooth != true &&
        !isTtsAudioRouteOverrideActive()
    ) {
        schedulePassthroughReturnCheck("player start")
    }
    return true
}

internal fun PlayerRuntimeController.handleSurroundForkDevicesRemoved(
    removedDevices: Array<out AudioDeviceInfo>
) {
    knownAudioOutputDeviceIds = knownAudioOutputDeviceIds - removedDevices.map { it.id }.toSet()
}

internal suspend fun PlayerRuntimeController.onSurroundForkAudioRouteChanged(reason: String) {
    AudioRejectionReverifier.ledger.invalidate()
    saveAudioRefusalEvidence()
    AudioChainProbe.invalidate()
    PlatformIecAudioTrackFactory.invalidateIec61937ProbeMemo()
    applySurroundResolutionInPlace(reason)
}

internal fun PlayerRuntimeController.onSurroundForkNonBluetoothRouteSettled(
    reason: String,
    isBluetooth: Boolean
) {
    if (reason == "added" && !isBluetooth && !isTtsAudioRouteOverrideActive()) {
        schedulePassthroughReturnCheck("device added")
    }
}

/**
 * Rebuilds the player when the HDMI output is back and takes the current track as bitstream,
 * but the player was built while it did not (TV on another input, box asleep). Runs again a
 * little later because a receiver can report its formats a moment after the device appears.
 */
internal fun PlayerRuntimeController.schedulePassthroughReturnCheck(reason: String) {
    if (_exoPlayer == null || isUsingMpvEngine()) return
    passthroughReturnCheckJob?.cancel()
    passthroughReturnCheckJob = scope.launch {
        if (rebuildForReturnedPassthroughIfNeeded(reason)) return@launch
        delay(PassthroughOutputReturn.SECOND_CHECK_DELAY_MS)
        rebuildForReturnedPassthroughIfNeeded("$reason, second check")
    }
}

private fun PlayerRuntimeController.rebuildForReturnedPassthroughIfNeeded(reason: String): Boolean {
    if (isReleasingPlayer || isInBackground || playbackRecoveryJob?.isActive == true) return false
    if (isUsingMpvEngine()) return false
    if (isTtsAudioRouteOverrideActive()) return false
    val player = _exoPlayer ?: return false
    val sink = surroundIecAudioSink ?: return false
    val format = player.audioFormat ?: return false
    val encoding = PassthroughOutputReturn.encodingOf(format) ?: return false
    if (AudioOutputRouteDetector.isBluetoothMediaOutput(context)) return false
    val live = PassthroughOutputReturn.liveEncodings(context)
    val rebuildsSoFar = passthroughReturnRebuilds[currentStreamUrl] ?: 0
    val rebuild = PassthroughOutputReturn.shouldRebuild(
        encoding = encoding,
        pinned = sink.pinnedOutputEncodings,
        live = live,
        alreadyBitstream = sink.isDirectPlaybackActive() || sink.isIecHbrActive(),
        claimedByIec = sink.demandsNonTunnelledVideo(format),
        policyDenies = currentAudioPassthroughPolicy?.deniesPassthrough(format.sampleMimeType) == true,
        forcedPcm = hasTriedAudioPcmFallback ||
            _uiState.value.playbackSpeed != 1f ||
            currentStreamUrl in preferFfmpegAudioStreamUrls,
        rebuildsSoFar = rebuildsSoFar
    )
    if (!rebuild) return false
    passthroughReturnRebuilds[currentStreamUrl] = rebuildsSoFar + 1
    Log.i(
        PlayerRuntimeController.TAG,
        "PASSTHROUGH_RETURN rebuild reason=$reason encoding=$encoding " +
            "pinned=${sink.pinnedOutputEncodings} live=$live route=${currentAudioOutputRoute?.key}"
    )
    scheduleOwnedPlaybackRecovery(player.currentPosition, 0L)
    return true
}

internal fun PlayerRuntimeController.notifyActiveAudioSinkCapabilitiesChanged() {
    ttsAudioSink?.notifyAudioProcessingRequirementChanged()
        ?: surroundIecAudioSink?.notifyAudioProcessingRequirementChanged()
        ?: playbackSpeedAwareAudioSink?.notifyAudioProcessingRequirementChanged()
}

/**
 * Pure policy check for disarming video tunneling when the selected audio track requires
 * non-tunnelled playback:
 * 1) IEC 61937 HBR passthrough (TrueHD / DTS-HD / DTS:X / DTS Express) when System Passthrough is off,
 *    or when IEC actively claims the format.
 * 2) Audio classes already memorized by [PlayerTunnelAvSyncPolicy.deadAudioClasses] as broken under
 *    tunneling on this hardware/output chain.
 */
internal fun shouldDisableTunnelingForAudioDecision(
    hbrDemandsNonTunnelledVideo: Boolean,
    iecClaimsHbr: Boolean,
    useSystemPassthrough: Boolean,
    tunnelAudioClass: String?,
    deadAudioClasses: Set<String>
): Boolean {
    if (iecClaimsHbr) return true
    if (!useSystemPassthrough && hbrDemandsNonTunnelledVideo) return true
    if (tunnelAudioClass != null && tunnelAudioClass in deadAudioClasses) return true
    return false
}

@OptIn(UnstableApi::class)
internal fun extractSelectedAudioFormat(
    mappedTrackInfo: MappingTrackSelector.MappedTrackInfo,
    selections: Array<ExoTrackSelection.Definition?>
): Format? {
    for (rendererIndex in 0 until mappedTrackInfo.rendererCount) {
        if (mappedTrackInfo.getRendererType(rendererIndex) != C.TRACK_TYPE_AUDIO) continue
        val definition = selections.getOrNull(rendererIndex) ?: continue
        val trackIndex = definition.tracks.firstOrNull() ?: continue
        if (trackIndex in 0 until definition.group.length) {
            return definition.group.getFormat(trackIndex)
        }
    }
    return null
}

@OptIn(UnstableApi::class)
internal fun PlayerRuntimeController.shouldDisableTunnelingForSelectedAudioFormat(
    format: Format
): Boolean {
    val sink = surroundIecAudioSink ?: return false
    return shouldDisableTunnelingForAudioDecision(
        hbrDemandsNonTunnelledVideo = sink.hbrDemandsNonTunnelledVideo(format),
        iecClaimsHbr = sink.demandsNonTunnelledVideo(format),
        useSystemPassthrough = currentSurroundForkSettings.useSystemPassthrough,
        tunnelAudioClass = sink.tunnelAudioClass(format),
        deadAudioClasses = PlayerTunnelAvSyncPolicy.deadAudioClasses
    )
}

/**
 * Re-tests previously learned audio rejections once per route per session so a firmware update or
 * receiver input change clears stale denials automatically.
 */
internal fun PlayerRuntimeController.startSurroundRejectionReverifyIfNeeded(
    routeKey: String?,
    isBluetooth: Boolean,
    settings: SurroundForkSettings
) {
    if (isBluetooth || routeKey.isNullOrBlank()) return
    if (settings.audioRejectionsConfirmed.isEmpty()) return
    AudioRejectionReverifier.start(
        routeKey = routeKey,
        persisted = settings.audioRejectionsConfirmed
    ) { verifiedEntry ->
        scope.launch {
            runCatching { surroundForkDataStore.clearAudioRejection(verifiedEntry) }
        }
    }
}

/**
 * Records a refused bitstream open (ERROR_CODE_AUDIO_TRACK_INIT_FAILED) into [AudioRejectionLedger]
 * as pending until fallback playback succeeds, filtering out transient output contention via
 * [CompressedOutputCheck].
 */
@OptIn(UnstableApi::class)
internal fun PlayerRuntimeController.onSurroundAudioTrackInitFailed(error: PlaybackException) {
    if (error.errorCode != PlaybackException.ERROR_CODE_AUDIO_TRACK_INIT_FAILED) return
    if (isUsingMpvEngine() || isTtsAudioRouteOverrideActive()) return
    if (hasTriedAudioPcmFallback) return
    val route = currentAudioOutputRoute ?: return
    if (route.isBluetooth) return
    val routeKey = route.key
    val failingFormat = (error.cause as? AudioSink.InitializationException)?.format
        ?: (error as? ExoPlaybackException)?.rendererFormat
        ?: surroundIecAudioSink?.activeInputFormat
        ?: return
    val group = AudioPassthroughPolicy.groupOf(failingFormat.sampleMimeType) ?: return
    if (group == AudioPassthroughPolicy.Group.AC3 &&
        currentPlayerSettingsForReport.forceOpticalPassthrough
    ) {
        return
    }
    val sink = surroundIecAudioSink
    if (sink != null && sink.shouldForcePcmForFormat(failingFormat)) return

    val streamUrl = currentStreamUrl
    val refusedEncoding = PassthroughOutputReturn.encodingOf(failingFormat)
    val live = PassthroughOutputReturn.liveEncodings(context)
    val refusedListedLive = refusedEncoding != null && PassthroughOutputReturn.canPass(live, refusedEncoding)
    val companionEncoding = if (refusedEncoding != null && refusedListedLive) {
        CompressedOutputCheck.companionEncoding(refusedEncoding, live)
    } else {
        null
    }
    val ownTrackMayHold = CompressedOutputCheck.ownTrackMayHoldOutput(
        ownPassthroughLive = LiveDirectAudioPlayback.ownTrackOpen(),
        msSinceOwnCleared = LiveDirectAudioPlayback.msSinceOwnTrackClosed()
    )

    if (companionEncoding != null && !ownTrackMayHold) {
        activeRefusalProbeJobs.remove(streamUrl)?.cancel()
        val job = scope.launch(Dispatchers.IO) {
            val companionOpened = AudioRejectionReverifier.opensNow(companionEncoding)
            applySurroundRefusalEvidence(
                streamUrl = streamUrl,
                routeKey = routeKey,
                group = group,
                refusedListedLive = refusedListedLive,
                companionOpened = companionOpened
            )
        }
        activeRefusalProbeJobs[streamUrl] = job
        job.invokeOnCompletion { activeRefusalProbeJobs.remove(streamUrl, job) }
    } else {
        applySurroundRefusalEvidence(
            streamUrl = streamUrl,
            routeKey = routeKey,
            group = group,
            refusedListedLive = refusedListedLive,
            companionOpened = null
        )
    }
}

private fun PlayerRuntimeController.applySurroundRefusalEvidence(
    streamUrl: String,
    routeKey: String,
    group: AudioPassthroughPolicy.Group,
    refusedListedLive: Boolean,
    companionOpened: Boolean?
) {
    if (CompressedOutputCheck.outputUnavailable(refusedListedLive, companionOpened)) {
        Log.i(
            PlayerRuntimeController.TAG,
            "AUDIO_REJECTION_SKIPPED: route=$routeKey group=$group output unavailable (companion refused)"
        )
        return
    }
    val entry = AudioRejectionLedger.entry(routeKey, group)
    AudioRejectionReverifier.ledger.noteOpenRefused(routeKey, group)
    AudioRejectionReverifier.ledger.stashPending(streamUrl, entry)
    saveAudioRefusalEvidence()
    Log.i(
        PlayerRuntimeController.TAG,
        "AUDIO_REJECTION_STASHED: entry=$entry refusedListedLive=$refusedListedLive companionOpened=$companionOpened"
    )
}

/**
 * Called once playback renders its first frame (or tunneled ready):
 * - Commits any stashed refusal for the current stream after PCM/safe-audio fallback succeeded.
 * - Otherwise, if bitstream opened cleanly, clears outage evidence for the active route.
 */
internal fun PlayerRuntimeController.onSurroundPlaybackEstablished() {
    if (isUsingMpvEngine() || isTtsAudioRouteOverrideActive()) return
    val route = currentAudioOutputRoute ?: return
    if (route.isBluetooth) return
    val streamUrl = currentStreamUrl
    val routeKey = route.key
    val pendingProbe = activeRefusalProbeJobs[streamUrl]
    if (pendingProbe != null && pendingProbe.isActive) {
        scope.launch {
            pendingProbe.join()
            commitOrConfirmSurroundPlayback(streamUrl, routeKey)
        }
    } else {
        commitOrConfirmSurroundPlayback(streamUrl, routeKey)
    }
}

private fun PlayerRuntimeController.commitOrConfirmSurroundPlayback(
    streamUrl: String,
    routeKey: String
) {
    val pendingEntry = AudioRejectionReverifier.ledger.takePendingFor(streamUrl)
    if (pendingEntry != null) {
        val commit = AudioRejectionReverifier.ledger.commit(pendingEntry)
        val pendingRoute = AudioRejectionLedger.routeOf(pendingEntry)
        val pendingGroup = AudioRejectionLedger.groupOf(pendingEntry)
        scope.launch {
            if (commit.learn && pendingRoute != null && pendingGroup != null) {
                runCatching {
                    surroundForkDataStore.recordAudioRejection(pendingRoute, pendingGroup.name)
                }
            }
            for (forgetEntry in commit.forget) {
                runCatching { surroundForkDataStore.clearAudioRejection(forgetEntry) }
            }
            saveAudioRefusalEvidence()
        }
        Log.i(
            PlayerRuntimeController.TAG,
            "AUDIO_REJECTION_COMMIT: entry=$pendingEntry learn=${commit.learn} forget=${commit.forget}"
        )
        return
    }
    val sink = surroundIecAudioSink ?: return
    if (sink.isDirectPlaybackActive() || sink.isIecHbrActive()) {
        if (AudioRejectionReverifier.ledger.noteBitstreamOpened(routeKey)) {
            saveAudioRefusalEvidence()
        }
    }
}

internal fun PlayerRuntimeController.noteOutputChangeForTunnelWatch() {
    lastOutputChangeForTunnelMs = android.os.SystemClock.elapsedRealtime()
}

internal fun PlayerRuntimeController.saveAudioRefusalEvidence() {
    scope.launch {
        surroundForkDataStore.saveAudioRefusalEvidence(AudioRejectionReverifier.ledger.evidenceSnapshot())
    }
}

internal fun PlayerRuntimeController.scheduleOwnedPlaybackRecovery(
    positionMs: Long,
    delayMs: Long,
    awaitOutputFor: Int? = null
) {
    val url = currentStreamUrl
    val headers = currentHeaders.toMap()
    val paused = userPausedManually
    val position = _uiState.value.pendingSeekPosition ?: positionMs.coerceAtLeast(0L)
    showRecoveryOverlay()
    playbackRecoveryJob?.cancel()
    playbackRecoveryJob = scope.launch {
        releasePlayer(flushPlaybackState = false)
        if (delayMs > 0L) delay(delayMs)
        if (currentStreamUrl != url) return@launch
        _uiState.update { it.copy(pendingSeekPosition = position, error = null) }
        playbackRecoveryJob = null
        initializePlayer(url, headers, startPaused = paused)
    }
}
