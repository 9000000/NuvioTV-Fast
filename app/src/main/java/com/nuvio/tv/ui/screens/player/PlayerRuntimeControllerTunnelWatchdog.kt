package com.nuvio.tv.ui.screens.player

import android.os.Build
import android.os.SystemClock
import android.util.Log
import androidx.annotation.OptIn
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

/**
 * Isolated tunnelled A/V sync stall watchdog & dead-clock memo persistence (Decision 1B).
 * Keeps upstream [PlayerRuntimeControllerObservers] free of fork tunneling logic.
 */
internal fun PlayerRuntimeController.retryCurrentStreamWithoutTunneling(fromPositionMs: Long) {
    scheduleDeferredPlayerReinitialize(fromPositionMs = fromPositionMs)
}

internal fun PlayerRuntimeController.retryCurrentStreamKeepingTunneling(fromPositionMs: Long) {
    scheduleDeferredPlayerReinitialize(fromPositionMs = fromPositionMs)
}

internal fun PlayerRuntimeController.cancelTunnelAvSyncWatchdog() {
    tunnelAvSyncWatchdogJob?.cancel()
    tunnelAvSyncWatchdogJob = null
}

@OptIn(UnstableApi::class)
internal fun PlayerRuntimeController.maybeScheduleTunnelAvSyncWatchdog() {
    if (!isTunnelingActiveForCurrentPlayback) return
    if (_exoPlayer?.isTunnelingEnabled != true) return
    if (!currentStreamHasVideoTrack) return
    if (tunnelingDisabledStreamUrls.contains(currentStreamUrl)) return
    if (tunnelAvSyncWatchdogJob?.isActive == true) return

    tunnelAvSyncWatchdogJob = scope.launch {
        var lastPositionMs: Long? = null
        var stalledMs = 0L
        var readyMs = 0L
        var firstReadyPositionMs: Long? =
            PlayerTunnelAvSyncPolicy.strikeForStream(currentStreamUrl, tunnelStallStrike)?.firstReadyPositionMs
        var pendingDeadClockMemo: Pair<String, String>? = null
        while (isActive) {
            delay(PlayerRuntimeController.TUNNEL_AV_SYNC_CHECK_MS)
            val livePlayer = _exoPlayer ?: return@launch
            val positionMs = livePlayer.currentPosition
            if (firstReadyPositionMs == null && livePlayer.playbackState == Player.STATE_READY) {
                firstReadyPositionMs = positionMs
            }
            val renderedFrames = livePlayer.videoDecoderCounters
                ?.also { it.ensureUpdated() }
                ?.renderedOutputBufferCount
            val frameReportKey = PlayerTunnelAvSyncPolicy.frameReportKey(
                Build.FINGERPRINT,
                playbackAnalyticsDiagnostics.hudSample().videoDecoderName
            )
            if (frameReportKey != null && renderedFrames != null && renderedFrames > 0 &&
                livePlayer.isTunnelingEnabled && PlayerTunnelAvSyncPolicy.frameReportDecoders.add(frameReportKey)
            ) {
                Log.i(PlayerRuntimeController.TAG, "TUNNEL_AV_SYNC: tunnelled frames reported by $frameReportKey")
                scope.launch { runCatching { surroundForkDataStore.addTunnelFrameReportDecoder(frameReportKey) } }
            }
            val result = PlayerTunnelAvSyncPolicy.evaluate(
                PlayerTunnelAvSyncPolicy.Input(
                    isTunnelingActive = isTunnelingActiveForCurrentPlayback,
                    isTunnelingApplied = livePlayer.isTunnelingEnabled,
                    hasVideoTrack = currentStreamHasVideoTrack,
                    isReady = livePlayer.playbackState == Player.STATE_READY,
                    playWhenReady = livePlayer.playWhenReady,
                    userPausedManually = userPausedManually,
                    positionMs = positionMs,
                    bufferedPositionMs = livePlayer.bufferedPosition,
                    lastPositionMs = lastPositionMs,
                    stalledMs = stalledMs,
                    intervalMs = PlayerRuntimeController.TUNNEL_AV_SYNC_CHECK_MS,
                    stallThresholdMs = PlayerRuntimeController.TUNNEL_AV_SYNC_STALL_MS,
                    renderedOutputBufferCount = renderedFrames,
                    frameReportsTrusted = frameReportKey != null &&
                        frameReportKey in PlayerTunnelAvSyncPolicy.frameReportDecoders,
                    readyMs = readyMs,
                    noFrameThresholdMs = PlayerRuntimeController.TUNNEL_AV_SYNC_NO_FRAME_MS,
                    tunnelingAlreadyDisarmed = tunnelingDisabledStreamUrls.contains(currentStreamUrl),
                )
            )
            lastPositionMs = positionMs
            stalledMs = result.stalledMs
            readyMs = result.readyMs
            when (result.decision) {
                PlayerTunnelAvSyncPolicy.Decision.Stop -> return@launch
                PlayerTunnelAvSyncPolicy.Decision.None -> Unit
                PlayerTunnelAvSyncPolicy.Decision.DisableTunnelingAndRebuild -> {
                    val audioClass = surroundIecAudioSink?.currentTunnelAudioClass
                    val audioLabel = audioClass ?: "unknown"
                    val response = PlayerTunnelAvSyncPolicy.stallResponse(
                        result.reason, currentStreamUrl, tunnelStallStrike
                    )
                    if (response == PlayerTunnelAvSyncPolicy.StallResponse.ReloadKeepingTunnel) {
                        tunnelStallStrike = PlayerTunnelAvSyncPolicy.StallStrike(currentStreamUrl, firstReadyPositionMs)
                        Log.w(
                            PlayerRuntimeController.TAG,
                            "TUNNEL_AV_SYNC: position frozen at ${positionMs}ms for ${stalledMs}ms under " +
                                "tunnelling (audio=$audioLabel); first stall in this play; reloading with tunnelling kept"
                        )
                        queuePlaybackRawEventLine(
                            "tunnel_av_sync_reload_keep_tunneling stalledMs=$stalledMs positionMs=$positionMs " +
                                "audioClass=$audioLabel reason=position-frozen"
                        )
                        retryCurrentStreamKeepingTunneling(positionMs)
                        return@launch
                    }
                    val remembered = PlayerTunnelAvSyncPolicy.remembersStall(
                        SystemClock.elapsedRealtime(),
                        lastOutputChangeForTunnelMs
                    )
                    if (result.reason == PlayerTunnelAvSyncPolicy.Reason.PositionFrozen) {
                        if (!remembered) {
                            Log.i(
                                PlayerRuntimeController.TAG,
                                "TUNNEL_AV_SYNC: freeze right after a display or audio output change; not remembered"
                            )
                        }
                        if (audioClass != null && remembered) {
                            PlayerTunnelAvSyncPolicy.deadAudioClasses.add(audioClass)
                            val signature = tunnelDeadClockSignature
                            if (signature != null && positionMs == firstReadyPositionMs) {
                                pendingDeadClockMemo = audioClass to signature
                            }
                        }
                        Log.w(
                            PlayerRuntimeController.TAG,
                            "TUNNEL_AV_SYNC: position frozen at ${positionMs}ms for ${stalledMs}ms under " +
                                "tunnelling (audio=$audioLabel); disabling tunnelling for this stream"
                        )
                        queuePlaybackRawEventLine(
                            "tunnel_av_sync_disable_tunneling stalledMs=$stalledMs positionMs=$positionMs " +
                                "audioClass=$audioLabel reason=position-frozen"
                        )
                    } else {
                        Log.w(
                            PlayerRuntimeController.TAG,
                            "TUNNEL_AV_SYNC: no tunnelled video frame rendered after ${readyMs}ms at " +
                                "position ${positionMs}ms (audio=$audioLabel); disabling tunnelling for this stream"
                        )
                        queuePlaybackRawEventLine(
                            "tunnel_av_sync_disable_tunneling readyMs=$readyMs positionMs=$positionMs " +
                                "audioClass=$audioLabel reason=no-rendered-frames"
                        )
                    }
                    tunnelingDisabledStreamUrls.add(currentStreamUrl)
                    val rebuiltFrom = livePlayer
                    retryCurrentStreamWithoutTunneling(positionMs)
                    pendingDeadClockMemo?.let { (memoClass, signature) ->
                        persistDeadClockMemoWhenRebuildPlays(memoClass, signature, currentStreamUrl, rebuiltFrom)
                    }
                    return@launch
                }
            }
        }
    }
}

private fun PlayerRuntimeController.persistDeadClockMemoWhenRebuildPlays(
    audioClass: String,
    signature: String,
    streamUrl: String,
    rebuiltFrom: Player
) {
    scope.launch {
        var lastPositionMs: Long? = null
        var playedMs = 0L
        repeat(PlayerTunnelAvSyncPolicy.MEMO_CONFIRM_SAMPLES) {
            delay(PlayerRuntimeController.TUNNEL_AV_SYNC_CHECK_MS)
            if (isReleasingPlayer || currentStreamUrl != streamUrl) return@launch
            val player = _exoPlayer ?: return@repeat
            if (player === rebuiltFrom || player.playbackState != Player.STATE_READY) return@repeat
            val positionMs = player.currentPosition
            lastPositionMs?.let { last ->
                playedMs += PlayerTunnelAvSyncPolicy.memoAdvanceMs(
                    last, positionMs, PlayerRuntimeController.TUNNEL_AV_SYNC_CHECK_MS
                )
            }
            lastPositionMs = positionMs
            if (PlayerTunnelAvSyncPolicy.memoConfirmed(playedMs)) {
                surroundForkDataStore.recordTunnelDeadAudioClass(audioClass, signature)
                Log.i(
                    PlayerRuntimeController.TAG,
                    "TUNNEL_AV_SYNC: dead-clock memo persisted class=$audioClass (untunnelled rebuild playing)"
                )
                return@launch
            }
        }
    }
}
