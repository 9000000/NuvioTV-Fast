package com.nuvio.tv.ui.screens.player

import android.media.AudioDeviceInfo
import android.util.Log
import com.nuvio.tv.ui.screens.player.iec.LiveDirectAudioPlayback
import com.nuvio.tv.ui.screens.player.iec.PlatformIecAudioTrackFactory
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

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
