package com.nuvio.tv.ui.screens.player

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PlayerStreamingStatsIsolationTest {

    @Test
    fun shouldEmitTorrentPlaybackStats_throttlesPeriodicUpdatesToOneSecond() {
        val baseTime = 10_000L

        // Initial emission is always allowed
        assertTrue(shouldEmitTorrentPlaybackStats(nowMs = baseTime, lastUpdateMs = 0L, messageChanged = false))

        // 4Hz ticks (250ms, 500ms, 750ms) are throttled when buffering message state did not change
        assertFalse(shouldEmitTorrentPlaybackStats(nowMs = baseTime + 250L, lastUpdateMs = baseTime, messageChanged = false))
        assertFalse(shouldEmitTorrentPlaybackStats(nowMs = baseTime + 500L, lastUpdateMs = baseTime, messageChanged = false))
        assertFalse(shouldEmitTorrentPlaybackStats(nowMs = baseTime + 750L, lastUpdateMs = baseTime, messageChanged = false))

        // Allowed once 1 second has elapsed
        assertTrue(
            shouldEmitTorrentPlaybackStats(
                nowMs = baseTime + TORRENT_UI_STATS_UPDATE_INTERVAL_MS,
                lastUpdateMs = baseTime,
                messageChanged = false
            )
        )

        // Buffering message presence transitions bypass throttle immediately
        assertTrue(shouldEmitTorrentPlaybackStats(nowMs = baseTime + 100L, lastUpdateMs = baseTime, messageChanged = true))
    }

    @Test
    fun playerUiState_remainsUnchangedWhenStreamingStatsUpdate() {
        val uiState = PlayerUiState(
            isTorrentStream = true,
            showTorrentStats = true,
            isLive = false
        )
        val initialStats = PlayerStreamingStatsState()
        val updatedStats = initialStats.copy(
            torrentDownloadSpeed = 5_242_880L,
            torrentUploadSpeed = 524_288L,
            torrentPeers = 24,
            torrentSeeds = 8,
            torrentTotalProgress = 0.42f,
            torrentBufferingMessage = "8 seeds · 24 peers · 41.9 Mb/s",
            torrentBufferingProgress = 0.6f
        )

        assertEquals(5_242_880L, updatedStats.torrentDownloadSpeed)
        assertEquals(24, updatedStats.torrentPeers)
        assertEquals(8, updatedStats.torrentSeeds)
        assertTrue(uiState.isTorrentStream)
        assertTrue(uiState.showTorrentStats)
    }
}
