package com.nuvio.tv.features.livetv

import android.content.Context
import androidx.media3.exoplayer.ExoPlayer
import io.mockk.every
import io.mockk.mockk
import io.mockk.verify
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.delay
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class LiveTvPerformanceFixesTest {

    private val testDispatcher = StandardTestDispatcher()

    @Before
    fun setUp() {
        Dispatchers.setMain(testDispatcher)
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    @Test
    fun epgSyncSignature_ignoresZappingFavoriteAndUnrelatedSettings() {
        val playlist = LiveTvPlaylist(
            id = "pl_1",
            name = "Main IPTV",
            type = LiveTvPlaylistType.Url,
            source = "https://example.com/playlist.m3u",
            epgUrl = "https://example.com/epg.xml"
        )
        val ch1 = LiveTvChannel(id = "ch1", name = "VTV1", streamUrl = "https://stream/1.m3u8")
        val ch2 = LiveTvChannel(id = "ch2", name = "VTV3", streamUrl = "https://stream/3.m3u8")

        val baseState = LiveTvUiState(
            playlists = listOf(playlist),
            channels = listOf(ch1, ch2),
            lastWatchedChannelId = "ch1",
            favoriteChannelIds = emptySet(),
            recentChannelIds = listOf("ch1"),
            settings = LiveTvSettings(customEpgUrl = "https://example.com/custom.xml", showPreview = true)
        )

        val afterZappingAndFavorite = baseState.copy(
            lastWatchedChannelId = "ch2",
            lastWatchedGroup = "News",
            favoriteChannelIds = setOf("ch2"),
            recentChannelIds = listOf("ch2", "ch1"),
            isQrModeActive = true,
            settings = baseState.settings.copy(showPreview = false, compactRows = true)
        )

        assertEquals(baseState.toEpgSyncSignature(), afterZappingAndFavorite.toEpgSyncSignature())
    }

    @Test
    fun epgSyncSignature_detectsPlaylistChannelAndCustomEpgChanges() {
        val ch1 = LiveTvChannel(id = "ch1", name = "VTV1", streamUrl = "https://stream/1.m3u8")
        val ch2 = LiveTvChannel(id = "ch2", name = "VTV3", streamUrl = "https://stream/3.m3u8")
        val baseState = LiveTvUiState(
            channels = listOf(ch1),
            settings = LiveTvSettings(customEpgUrl = "https://example.com/a.xml")
        )

        val changedChannels = baseState.copy(channels = listOf(ch1, ch2))
        val changedCustomEpg = baseState.copy(settings = baseState.settings.copy(customEpgUrl = "https://example.com/b.xml"))
        val changedPlaylists = baseState.copy(
            playlists = listOf(
                LiveTvPlaylist(id = "pl_1", name = "A", type = LiveTvPlaylistType.Url, source = "https://a.m3u")
            )
        )

        assertNotEquals(baseState.toEpgSyncSignature(), changedChannels.toEpgSyncSignature())
        assertNotEquals(baseState.toEpgSyncSignature(), changedCustomEpg.toEpgSyncSignature())
        assertNotEquals(baseState.toEpgSyncSignature(), changedPlaylists.toEpgSyncSignature())
    }

    @Test
    fun shouldSyncEpgFromNetwork_respectsRefreshIntervalAndForceFlag() {
        val sig = LiveTvEpgSyncSignature(
            playlistKeys = listOf("pl_1"),
            customEpgUrl = "https://example.com/epg.xml",
            channelKeys = listOf("ch1")
        )
        val ttlMs = 12 * 3_600_000L

        assertTrue(
            shouldSyncEpgFromNetwork(
                signature = sig,
                lastSyncedSignature = null,
                lastSyncedAtMs = 0L,
                nowMs = 1_000L,
                refreshIntervalMs = ttlMs,
                force = false
            )
        )
        assertFalse(
            shouldSyncEpgFromNetwork(
                signature = sig,
                lastSyncedSignature = sig,
                lastSyncedAtMs = 1_000L,
                nowMs = 1_000L + 60_000L,
                refreshIntervalMs = ttlMs,
                force = false
            )
        )
        assertTrue(
            shouldSyncEpgFromNetwork(
                signature = sig,
                lastSyncedSignature = sig,
                lastSyncedAtMs = 1_000L,
                nowMs = 1_000L + 60_000L,
                refreshIntervalMs = ttlMs,
                force = true
            )
        )
        assertTrue(
            shouldSyncEpgFromNetwork(
                signature = sig,
                lastSyncedSignature = sig,
                lastSyncedAtMs = 1_000L,
                nowMs = 1_000L + ttlMs,
                refreshIntervalMs = ttlMs,
                force = false
            )
        )
    }

    @Test
    fun playbackController_zappingDoesNotLeakAttachCountAndReleasesOnDetach() = runTest(testDispatcher) {
        val context = mockk<Context>(relaxed = true)
        val mockPlayer = mockk<ExoPlayer>(relaxed = true)
        every { mockPlayer.isPlaying } returns true

        val controller = LiveTvPlaybackController(context).apply {
            playerFactory = { mockPlayer }
            prepareChannelForPlayback = { it }
            mediaSourceBinder = { _, _, _ -> }
            releaseDelayMs = 100L
        }

        controller.attach()
        assertEquals(1, controller.activeAttachCount)

        repeat(10) { idx ->
            controller.play(
                LiveTvChannel(
                    id = "ch_$idx",
                    name = "Channel $idx",
                    streamUrl = "https://stream.example.com/$idx.m3u8"
                )
            )
            advanceUntilIdle()
        }

        assertEquals(1, controller.activeAttachCount)

        controller.detach()
        assertEquals(0, controller.activeAttachCount)
        advanceTimeBy(150L)
        advanceUntilIdle()

        verify(exactly = 1) { mockPlayer.release() }
        assertNull(controller.player)
    }

    @Test
    fun playbackController_fastZappingCancelsPreviousInFlightPlayJob() = runTest(testDispatcher) {
        val context = mockk<Context>(relaxed = true)
        val mockPlayer = mockk<ExoPlayer>(relaxed = true)
        every { mockPlayer.isPlaying } returns false

        val boundChannelIds = mutableListOf<String>()
        val controller = LiveTvPlaybackController(context).apply {
            playerFactory = { mockPlayer }
            prepareChannelForPlayback = { ch ->
                if (ch.id == "slow_ch") {
                    delay(500L)
                } else {
                    delay(10L)
                }
                ch
            }
            mediaSourceBinder = { _, ch, _ ->
                boundChannelIds += ch.id
            }
            releaseDelayMs = 50L
        }

        controller.attach()
        controller.play(LiveTvChannel(id = "slow_ch", name = "Slow", streamUrl = "https://stream/slow.m3u8"))
        advanceTimeBy(50L)
        controller.play(LiveTvChannel(id = "fast_ch", name = "Fast", streamUrl = "https://stream/fast.m3u8"))
        advanceUntilIdle()

        assertEquals(listOf("fast_ch"), boundChannelIds)
        assertEquals("fast_ch", controller.playingChannel?.id)

        controller.detach()
        advanceUntilIdle()
    }
}
