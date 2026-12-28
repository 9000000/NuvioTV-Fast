@file:OptIn(kotlinx.coroutines.ExperimentalCoroutinesApi::class)

package com.nuvio.tv.ui.screens.player

import androidx.lifecycle.SavedStateHandle
import com.nuvio.tv.core.torrent.TorrServerAddonConfig
import com.nuvio.tv.core.torrent.TorrServerAddonConfigData
import com.nuvio.tv.core.torrent.TorrServerPackSessionCache
import com.nuvio.tv.core.torrent.TorrServerRemoteApi
import com.nuvio.tv.core.torrent.TorrServerRemoteFile
import com.nuvio.tv.core.torrent.TorrServerRemoteStatus
import com.nuvio.tv.data.local.InternalPlayerEngine
import com.nuvio.tv.domain.model.Stream
import com.nuvio.tv.domain.model.StreamBehaviorHints
import com.nuvio.tv.domain.model.Subtitle
import com.nuvio.tv.domain.model.Video
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.every
import io.mockk.mockk
import io.mockk.verify
import okhttp3.Call
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.Protocol
import okhttp3.Request
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.util.concurrent.atomic.AtomicLong

class TorrServerNextEpisodeAndSubtitleTest {

    private val mainDispatcher = UnconfinedTestDispatcher()
    private val testDispatcher = StandardTestDispatcher()

    @Before
    fun setUp() {
        Dispatchers.setMain(mainDispatcher)
        TorrServerPackSessionCache.clear()
    }

    @After
    fun tearDown() {
        TorrServerPackSessionCache.clear()
        Dispatchers.resetMain()
    }

    @Test
    fun `extracts hash fileIdx and server base preserving reverse proxy subpath from TorrServer URL formats`() {
        val hash = "0123456789abcdef0123456789abcdef01234567"
        val streamUrl = "http://192.168.1.50:8090/stream?link=magnet%3A%3Fxt%3Durn%3Abtih%3A$hash&index=3&play"
        assertTrue(isTorrServerPlaybackUrl(streamUrl))
        assertEquals(hash, extractTorrServerHashFromUrl(streamUrl))
        assertEquals(3, extractTorrServerFileIdxFromUrl(streamUrl))
        assertEquals("http://192.168.1.50:8090", extractTorrServerServerBaseUrl(streamUrl))

        val namedStreamWithSubpath =
            "https://tv.example.com/torrserver/stream/Show.S01E01.mkv?link=magnet%3A%3Fxt%3Durn%3Abtih%3A$hash&index=4&play"
        assertTrue(isTorrServerPlaybackUrl(namedStreamWithSubpath))
        assertEquals(hash, extractTorrServerHashFromUrl(namedStreamWithSubpath))
        assertEquals(4, extractTorrServerFileIdxFromUrl(namedStreamWithSubpath))
        assertEquals("https://tv.example.com/torrserver", extractTorrServerServerBaseUrl(namedStreamWithSubpath))

        val directPlayUrl = "http://10.0.0.5:8090/play/$hash/7"
        assertTrue(isTorrServerPlaybackUrl(directPlayUrl))
        assertEquals(hash, extractTorrServerHashFromUrl(directPlayUrl))
        assertEquals(7, extractTorrServerFileIdxFromUrl(directPlayUrl))
        assertEquals("http://10.0.0.5:8090", extractTorrServerServerBaseUrl(directPlayUrl))

        val gstUrl = "https://torr.example.com/gst/$hash/master.m3u8?index=2"
        assertTrue(isTorrServerPlaybackUrl(gstUrl))
        assertEquals(hash, extractTorrServerHashFromUrl(gstUrl))
        assertEquals(2, extractTorrServerFileIdxFromUrl(gstUrl))
        assertEquals("https://torr.example.com", extractTorrServerServerBaseUrl(gstUrl))
    }

    @Test
    fun `stopTorrentStream keeps TorrServer torrent when switching within same hash and drops on different hash`() =
        runBlocking {
            val hashA = "aaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaa"
            val hashB = "bbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbb"
            val remoteApi = mockk<TorrServerRemoteApi>(relaxed = true)
            val testScope = CoroutineScope(SupervisorJob() + Dispatchers.Unconfined)
            try {
                val harness = createControllerHarness(
                    scope = testScope,
                    remoteApi = remoteApi,
                    initialHash = hashA,
                    initialFileIdx = 1,
                    initialStreamUrl = "http://127.0.0.1:8090/play/$hashA/1"
                )

                harness.controller.stopTorrentStream(keepTorrServerHash = hashA.uppercase())
                coVerify(exactly = 0) { remoteApi.dropTorrent(any(), any()) }

                harness.isTorrentStream = true
                harness.isTorrServerStream = true
                harness.currentInfoHash = hashA
                harness.controller.stopTorrentStream(keepTorrServerHash = hashB)
                coVerify(exactly = 1) { remoteApi.dropTorrent(hashA, any()) }
            } finally {
                testScope.cancel()
            }
        }

    @Test
    fun `switchToTorrServerStream episode switch updates identity clears previous episode subtitles and resets hash`() {
        val hash = "cccccccccccccccccccccccccccccccccccccccc"
        val remoteApi = mockk<TorrServerRemoteApi>(relaxed = true)
        val testScope = CoroutineScope(SupervisorJob() + testDispatcher)
        try {
            val ep1Sub = Subtitle(
                id = "ep1-vi-sub",
                url = "https://subs.example.com/ep1.srt",
                lang = "vi",
                addonName = "OpenSubtitles",
                addonLogo = null
            )
            val harness = createControllerHarness(
                scope = testScope,
                remoteApi = remoteApi,
                initialHash = hash,
                initialFileIdx = 1,
                initialStreamUrl = "http://192.168.1.10:8090/stream?link=$hash&index=1&play",
                initialVideoId = "tt1234567:1:1",
                initialSeason = 1,
                initialEpisode = 1,
                initialFilename = "Show.S01E01.1080p.mkv",
                initialVideoHash = "old_ep1_hash_1234",
                initialAddonSubtitles = listOf(ep1Sub),
                initialSelectedAddonSubtitle = ep1Sub
            )
            val staleSubtitleJob = Job()
            harness.subtitleFetchJob = staleSubtitleJob
            harness.persistedTrackPreference = PlayerRuntimeController.TrackPreference(
                audio = PlayerRuntimeController.RememberedTrackSelection(language = "ja", name = "Japanese"),
                subtitle = PlayerRuntimeController.RememberedSubtitleSelection.Addon(
                    id = ep1Sub.id,
                    url = ep1Sub.url,
                    language = ep1Sub.lang,
                    addonName = ep1Sub.addonName
                )
            )
            harness.rememberedTrackPreference = harness.persistedTrackPreference
            val genBefore = harness.subtitleFetchGeneration.get()

            val ep2Video = Video(
                id = "tt1234567:1:2",
                title = "Episode Two",
                released = "2026-01-08",
                thumbnail = null,
                overview = null,
                season = 1,
                episode = 2
            )
            val ep2Stream = Stream(
                name = "Torrentio 1080p",
                title = "Show.S01.COMPLETE",
                description = "Show.S01.COMPLETE.1080p",
                url = null,
                ytId = null,
                infoHash = hash,
                fileIdx = 2,
                externalUrl = null,
                behaviorHints = StreamBehaviorHints(
                    notWebReady = null,
                    bingeGroup = "torrentio-pack",
                    countryWhitelist = null,
                    proxyHeaders = null,
                    videoHash = "stale_pack_hash",
                    videoSize = 40_000_000_000L,
                    filename = null
                ),
                addonName = "Torrentio",
                addonLogo = null
            )
            val ep2Url = "http://192.168.1.10:8090/stream?link=$hash&index=2&play"

            harness.controller.switchToTorrServerStream(
                stream = ep2Stream,
                streamUrl = ep2Url,
                infoHash = hash,
                fileIdx = 2,
                filename = "Show.S01E02.1080p.mkv",
                fileSize = 2_400_000_000L,
                targetEpisodeVideo = ep2Video,
                targetSeasonOverride = 1,
                targetEpisodeOverride = 2,
                isEpisodeSwitch = true,
                showSourceIndicator = true
            )

            // Episode identity updated to Episode 2
            assertEquals("tt1234567:1:2", harness.currentVideoId)
            assertEquals(1, harness.currentSeason)
            assertEquals(2, harness.currentEpisode)
            assertEquals("Episode Two", harness.currentEpisodeTitle)
            assertEquals(2, harness.currentFileIdx)
            assertEquals("Show.S01E02.1080p.mkv", harness.currentFilename)
            assertEquals(2_400_000_000L, harness.currentVideoSize)
            assertEquals(ep2Url, harness.currentStreamUrl)

            // Previous episode subtitle hash, preference, list, and fetch job are completely cleared
            assertNull(harness.currentVideoHash)
            assertNull(harness.persistedTrackPreference)
            assertNull(harness.rememberedTrackPreference?.subtitle)
            assertEquals("ja", harness.rememberedTrackPreference?.audio?.language)
            assertTrue(harness.skipPersistedAddonSubtitleOnNextLoad)
            assertTrue(staleSubtitleJob.isCancelled)
            assertTrue(harness.subtitleFetchGeneration.get() > genBefore)

            val ui = harness.uiState.value
            assertEquals("tt1234567:1:2", ui.currentVideoId)
            assertEquals(1, ui.currentSeason)
            assertEquals(2, ui.currentEpisode)
            assertEquals(2, ui.currentStreamFileIdx)
            assertEquals("Torrentio", ui.currentStreamAddonName)
            assertTrue(ui.addonSubtitles.isEmpty())
            assertNull(ui.selectedAddonSubtitle)
            assertTrue(ui.isLoadingAddonSubtitles)

            // Same-hash torrent must NOT be dropped on TorrServer
            coVerify(exactly = 0) { remoteApi.dropTorrent(any(), any()) }
        } finally {
            testScope.cancel()
        }
    }

    @Test
    fun `tryPlayNextEpisodeInCurrentTorrServerPack returns false when next season is absent from current pack`() =
        runBlocking {
            val hash = "dddddddddddddddddddddddddddddddddddddddd"
            val remoteApi = mockk<TorrServerRemoteApi>(relaxed = true)
            coEvery { remoteApi.getTorrentDetails(hash, any()) } returns TorrServerRemoteStatus(
                hash = hash,
                title = "Show S01",
                stat = 3,
                statString = "Torrent working",
                downloadSpeed = 0L,
                uploadSpeed = 0L,
                preloadedBytes = 0L,
                preloadSize = 0L,
                loadedSize = 0L,
                torrentSize = 10_000_000_000L,
                activePeers = 5,
                connectedSeeders = 2,
                totalPeers = 10,
                files = listOf(
                    TorrServerRemoteFile(1, "Show/Season 01/Show.S01E01.mkv", 1_000_000_000L),
                    TorrServerRemoteFile(2, "Show/Season 01/Show.S01E02.mkv", 1_000_000_000L)
                )
            )
            val testScope = CoroutineScope(SupervisorJob() + testDispatcher)
            try {
                val harness = createControllerHarness(
                    scope = testScope,
                    remoteApi = remoteApi,
                    initialHash = hash,
                    initialFileIdx = 2,
                    initialStreamUrl = "http://192.168.1.10:8090/stream?link=$hash&index=2&play",
                    initialVideoId = "tt1234567:1:2",
                    initialSeason = 1,
                    initialEpisode = 2
                )
                val s2e1 = Video(
                    id = "tt1234567:2:1",
                    title = "S2 Premiere",
                    released = "2026-02-01",
                    thumbnail = null,
                    overview = null,
                    season = 2,
                    episode = 1
                )
                val nextInfo = NextEpisodeInfo(
                    videoId = s2e1.id,
                    season = 2,
                    episode = 1,
                    title = s2e1.title,
                    thumbnail = null,
                    overview = null,
                    released = s2e1.released,
                    hasAired = true,
                    unairedMessage = null
                )

                val handled = harness.controller.tryPlayNextEpisodeInCurrentTorrServerPack(
                    nextVideo = s2e1,
                    nextInfo = nextInfo,
                    userInitiated = true
                )

                assertFalse(handled)
                assertEquals("tt1234567:1:2", harness.currentVideoId)
            } finally {
                testScope.cancel()
            }
        }

    @Test
    fun `tryPlayNextEpisodeInCurrentTorrServerPack switches immediately to matched next episode in same pack`() =
        runBlocking {
            val hash = "eeeeeeeeeeeeeeeeeeeeeeeeeeeeeeeeeeeeeeee"
            val ep2Url = "http://192.168.1.10:8090/stream?link=magnet%3A%3Fxt%3Durn%3Abtih%3A$hash&index=2&play"
            val remoteApi = mockk<TorrServerRemoteApi>(relaxed = true)
            coEvery { remoteApi.getTorrentDetails(hash, any()) } returns TorrServerRemoteStatus(
                hash = hash,
                title = "Show S01 Complete",
                stat = 3,
                statString = "Torrent working",
                downloadSpeed = 0L,
                uploadSpeed = 0L,
                preloadedBytes = 0L,
                preloadSize = 0L,
                loadedSize = 0L,
                torrentSize = 20_000_000_000L,
                activePeers = 5,
                connectedSeeders = 2,
                totalPeers = 10,
                files = listOf(
                    TorrServerRemoteFile(1, "Show/Season 01/Show.S01E01.1080p.mkv", 2_000_000_000L),
                    TorrServerRemoteFile(2, "Show/Season 01/Show.S01E02.1080p.mkv", 2_300_000_000L)
                )
            )
            every {
                remoteApi.buildStreamUrl(
                    serverUrl = "http://192.168.1.10:8090",
                    magnetLink = any(),
                    fileIdx = 2,
                    preload = any(),
                    save = any(),
                    gst = any(),
                    hash = hash
                )
            } returns ep2Url

            val testScope = CoroutineScope(SupervisorJob() + testDispatcher)
            try {
                val ep1Sub = Subtitle(
                    id = "ep1-sub",
                    url = "https://subs.example.com/s01e01.srt",
                    lang = "vi",
                    addonName = "OpenSubtitles",
                    addonLogo = null
                )
                val harness = createControllerHarness(
                    scope = testScope,
                    remoteApi = remoteApi,
                    initialHash = hash,
                    initialFileIdx = 1,
                    initialStreamUrl = "http://192.168.1.10:8090/stream?link=$hash&index=1&play",
                    initialVideoId = "tt1234567:1:1",
                    initialSeason = 1,
                    initialEpisode = 1,
                    initialFilename = "Show.S01E01.1080p.mkv",
                    initialVideoHash = "ep1_stale_hash",
                    initialAddonSubtitles = listOf(ep1Sub),
                    initialSelectedAddonSubtitle = ep1Sub
                )
                val s1e2 = Video(
                    id = "tt1234567:1:2",
                    title = "Episode Two",
                    released = "2026-01-08",
                    thumbnail = null,
                    overview = null,
                    season = 1,
                    episode = 2
                )
                val nextInfo = NextEpisodeInfo(
                    videoId = s1e2.id,
                    season = 1,
                    episode = 2,
                    title = s1e2.title,
                    thumbnail = null,
                    overview = null,
                    released = s1e2.released,
                    hasAired = true,
                    unairedMessage = null
                )

                val handled = harness.controller.tryPlayNextEpisodeInCurrentTorrServerPack(
                    nextVideo = s1e2,
                    nextInfo = nextInfo,
                    userInitiated = true
                )

                assertTrue(handled)
                assertEquals("tt1234567:1:2", harness.currentVideoId)
                assertEquals(1, harness.currentSeason)
                assertEquals(2, harness.currentEpisode)
                assertEquals(2, harness.currentFileIdx)
                assertEquals("Show.S01E02.1080p.mkv", harness.currentFilename)
                assertEquals(2_300_000_000L, harness.currentVideoSize)
                assertNull(harness.currentVideoHash)
                assertTrue(harness.uiState.value.addonSubtitles.isEmpty())
                assertNull(harness.uiState.value.selectedAddonSubtitle)
                coVerify(exactly = 0) { remoteApi.dropTorrent(any(), any()) }
            } finally {
                testScope.cancel()
            }
        }

    @Test
    fun `tryPlayEpisodeInCurrentTorrServerPack uses TorrServerPackSessionCache with zero network lookups`() =
        runBlocking {
            val hash = "ffffffffffffffffffffffffffffffffffffffff"
            val magnetWithTracker = "magnet:?xt=urn:btih:$hash&tr=udp%3A%2F%2Ftracker.example.com%3A80"
            val ep2Url = "http://192.168.1.10:8090/stream?link=$hash&index=2&preload"
            TorrServerPackSessionCache.put(
                infoHash = hash,
                serverUrl = "http://192.168.1.10:8090",
                magnetLink = magnetWithTracker,
                files = listOf(
                    TorrServerRemoteFile(1, "Show/Show.S01E01.1080p.mkv", 2_000_000_000L),
                    TorrServerRemoteFile(2, "Show/Show.S01E02.1080p.mkv", 2_200_000_000L)
                )
            )
            val remoteApi = mockk<TorrServerRemoteApi>(relaxed = true)
            every {
                remoteApi.buildStreamUrl(
                    serverUrl = "http://192.168.1.10:8090",
                    magnetLink = magnetWithTracker,
                    fileIdx = 2,
                    preload = any(),
                    save = any(),
                    gst = any(),
                    hash = hash
                )
            } returns ep2Url

            val testScope = CoroutineScope(SupervisorJob() + testDispatcher)
            try {
                val harness = createControllerHarness(
                    scope = testScope,
                    remoteApi = remoteApi,
                    initialHash = hash,
                    initialFileIdx = 1,
                    initialStreamUrl = "http://192.168.1.10:8090/stream/Show.S01E01.1080p.mkv?link=$hash&index=1&play",
                    initialVideoId = "tt1234567:1:1",
                    initialSeason = 1,
                    initialEpisode = 1
                )
                val s1e2 = Video(
                    id = "tt1234567:1:2",
                    title = "Episode Two",
                    released = "2026-01-08",
                    thumbnail = null,
                    overview = null,
                    season = 1,
                    episode = 2
                )

                val handled = harness.controller.tryPlayEpisodeInCurrentTorrServerPack(
                    targetVideo = s1e2,
                    nextInfo = null,
                    userInitiated = true
                )

                assertTrue(handled)
                assertEquals("tt1234567:1:2", harness.currentVideoId)
                assertEquals(2, harness.currentFileIdx)
                assertEquals("Show.S01E02.1080p.mkv", harness.currentFilename)
                coVerify(exactly = 0) { remoteApi.getTorrentDetails(any(), any()) }
                coVerify(exactly = 0) { remoteApi.addTorrent(any(), any(), any(), any(), any()) }
            } finally {
                testScope.cancel()
            }
        }

    @Test
    fun `awaitRemoteTorrServerPreload on same-hash file switch waits for HTTP preload completion instead of stale cache`() =
        runBlocking {
            val hash = "1111111111111111111111111111111111111111"
            val preloadUrl = "http://192.168.1.10:8090/stream?link=$hash&index=2&preload"
            val expectedPlayUrl = "http://192.168.1.10:8090/stream?link=$hash&index=2&play"
            val remoteApi = mockk<TorrServerRemoteApi>(relaxed = true)
            val httpFinished = java.util.concurrent.atomic.AtomicBoolean(false)
            val call = mockk<Call>(relaxed = true)
            every { call.execute() } answers {
                Thread.sleep(150)
                httpFinished.set(true)
                Response.Builder()
                    .request(Request.Builder().url(preloadUrl).build())
                    .protocol(Protocol.HTTP_1_1)
                    .code(200)
                    .message("OK")
                    .body("".toResponseBody("application/octet-stream".toMediaType()))
                    .build()
            }
            coEvery { remoteApi.newStreamCall(preloadUrl) } returns call
            // Simulate stale Episode 1 cache >= 95% full on poll #1
            coEvery { remoteApi.getTorrentDetails(hash, any()) } returns TorrServerRemoteStatus(
                hash = hash,
                title = "Show",
                stat = 3,
                statString = "Torrent working",
                downloadSpeed = 5_000_000L,
                uploadSpeed = 0L,
                preloadedBytes = 33_554_432L,
                preloadSize = 33_554_432L,
                loadedSize = 67_108_864L,
                torrentSize = 10_000_000_000L,
                activePeers = 10,
                connectedSeeders = 5,
                totalPeers = 20,
                files = emptyList()
            )

            val testScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
            try {
                val harness = createControllerHarness(
                    scope = testScope,
                    remoteApi = remoteApi,
                    initialHash = hash,
                    initialFileIdx = 1,
                    initialStreamUrl = "http://192.168.1.10:8090/stream?link=$hash&index=1&play"
                )
                val resultUrl = harness.controller.awaitRemoteTorrServerPreload(
                    hash = hash,
                    streamUrl = preloadUrl,
                    isSameHashFileSwitch = true
                )

                assertTrue(httpFinished.get())
                assertEquals(expectedPlayUrl, resultUrl)
                verify(exactly = 0) { call.cancel() }
            } finally {
                testScope.cancel()
            }
        }

    @Test
    fun `switchToTorrServerStream keeps mpvView alive when MPV engine is active`() {
        val hash = "2222222222222222222222222222222222222222"
        val remoteApi = mockk<TorrServerRemoteApi>(relaxed = true)
        val mpvView = mockk<NuvioMpvSurfaceView>(relaxed = true)
        val testScope = CoroutineScope(SupervisorJob() + testDispatcher)
        try {
            val harness = createControllerHarness(
                scope = testScope,
                remoteApi = remoteApi,
                initialHash = hash,
                initialFileIdx = 1,
                initialStreamUrl = "http://192.168.1.10:8090/stream?link=$hash&index=1&play",
                engine = InternalPlayerEngine.MVP_PLAYER,
                mpvView = mpvView
            )
            val ep2Stream = Stream(
                name = "Torrentio 1080p",
                title = "Show.S01E02.mkv",
                description = null,
                url = null,
                ytId = null,
                infoHash = hash,
                fileIdx = 2,
                externalUrl = null,
                behaviorHints = null,
                addonName = "Torrentio",
                addonLogo = null
            )

            harness.controller.switchToTorrServerStream(
                stream = ep2Stream,
                streamUrl = "http://192.168.1.10:8090/stream?link=$hash&index=2&play",
                infoHash = hash,
                fileIdx = 2,
                filename = "Show.S01E02.mkv",
                fileSize = 2_000_000_000L,
                targetSeasonOverride = 1,
                targetEpisodeOverride = 2,
                isEpisodeSwitch = true,
                showSourceIndicator = true
            )

            verify(exactly = 0) { mpvView.releasePlayer() }
            verify(atLeast = 1) { mpvView.markMediaRequested(any()) }
        } finally {
            testScope.cancel()
        }
    }

    private class ControllerHarness(
        val controller: PlayerRuntimeController,
        val uiState: MutableStateFlow<PlayerUiState>,
        val subtitleFetchGeneration: AtomicLong
    ) {
        var isTorrentStream: Boolean = true
        var isTorrServerStream: Boolean = true
        var currentInfoHash: String? = null
        var currentFileIdx: Int? = null
        var currentStreamUrl: String = ""
        var currentVideoId: String? = null
        var currentSeason: Int? = null
        var currentEpisode: Int? = null
        var currentEpisodeTitle: String? = null
        var currentFilename: String? = null
        var currentVideoHash: String? = null
        var currentVideoSize: Long? = null
        var subtitleFetchJob: Job? = null
        var persistedTrackPreference: PlayerRuntimeController.TrackPreference? = null
        var rememberedTrackPreference: PlayerRuntimeController.TrackPreference? = null
        var skipPersistedAddonSubtitleOnNextLoad: Boolean = false
    }

    private fun createControllerHarness(
        scope: CoroutineScope,
        remoteApi: TorrServerRemoteApi,
        initialHash: String,
        initialFileIdx: Int,
        initialStreamUrl: String,
        initialVideoId: String = "tt1234567:1:1",
        initialSeason: Int = 1,
        initialEpisode: Int = 1,
        initialFilename: String = "Show.S01E01.1080p.mkv",
        initialVideoHash: String? = null,
        initialAddonSubtitles: List<Subtitle> = emptyList(),
        initialSelectedAddonSubtitle: Subtitle? = null,
        engine: InternalPlayerEngine = InternalPlayerEngine.EXOPLAYER,
        mpvView: NuvioMpvSurfaceView? = null
    ): ControllerHarness {
        val controller = mockk<PlayerRuntimeController>(relaxed = true)
        val savedStateHandle = SavedStateHandle()
        val uiState = MutableStateFlow(
            PlayerUiState(
                currentVideoId = initialVideoId,
                currentSeason = initialSeason,
                currentEpisode = initialEpisode,
                currentStreamUrl = initialStreamUrl,
                currentStreamInfoHash = initialHash,
                currentStreamFileIdx = initialFileIdx,
                isTorrentStream = true,
                isTorrServerStream = true,
                internalPlayerEngine = engine,
                addonSubtitles = initialAddonSubtitles,
                selectedAddonSubtitle = initialSelectedAddonSubtitle
            )
        )
        val generation = AtomicLong(0L)
        val harness = ControllerHarness(controller, uiState, generation).apply {
            currentInfoHash = initialHash
            currentFileIdx = initialFileIdx
            currentStreamUrl = initialStreamUrl
            currentVideoId = initialVideoId
            currentSeason = initialSeason
            currentEpisode = initialEpisode
            currentEpisodeTitle = "Episode One"
            currentFilename = initialFilename
            currentVideoHash = initialVideoHash
        }

        val addonConfig = mockk<TorrServerAddonConfig>(relaxed = true)
        every { addonConfig.config } returns flowOf(
            TorrServerAddonConfigData(enabled = true, serverUrl = "http://192.168.1.10:8090")
        )

        every { controller.scope } returns scope
        every { controller.savedStateHandle } returns savedStateHandle
        every { controller.currentInternalPlayerEngine } returns engine
        every { controller.currentTorrentSources } returns null
        every { controller._uiState } returns uiState
        every { controller._streamingStats } returns MutableStateFlow(PlayerStreamingStatsState())
        every { controller._playbackTimeline } returns MutableStateFlow(PlaybackTimelineState())
        every { controller.torrServerRemoteApi } returns remoteApi
        every { controller.torrServerAddonConfig } returns addonConfig
        every { controller._exoPlayer } returns null
        every { controller.exoPlayerView } returns null
        every { controller.exoSubtitleViewRef } returns null
        every { controller.mpvView } returns mpvView
        every { controller.subtitleFetchGeneration } returns generation
        every { controller.subtitleDelayUs } returns java.util.concurrent.atomic.AtomicLong(0L)
        every { controller.autoSkippedIntervalKeys } returns mutableSetOf()
        every { controller.metaVideos } returns emptyList()
        every { controller.contentType } returns "series"
        every { controller.contentId } returns "tt1234567"
        every { controller.contentName } returns "Show"
        every { controller.title } returns "Show"
        every { controller.poster } returns null
        every { controller.currentPlayingStream } returns null
        every { controller.currentAddonName } returns "Torrentio"
        every { controller.currentStreamBingeGroup } returns null
        every { controller.currentStreamDescription } returns null
        every { controller.currentAddonLogo } returns null
        every { controller.sourceStreamsScope } returns null
        every { controller.episodeStreamsScope } returns null
        every { controller.nextEpisodeAutoPlayJob } returns null
        every { controller.stillWatchingPromptJob } returns null
        every { controller.playbackPreparationJob } returns null
        every { controller.torrentStreamJob } returns null
        every { controller.torrentStateObserverJob } returns null
        every { controller.torrentFilePickerJob } returns null
        every { controller.debridResolveJob } returns null
        every { controller.subtitleAutoSyncLoadJob } returns null

        every { controller.isTorrentStream } answers { harness.isTorrentStream }
        every { controller.isTorrentStream = any() } answers { harness.isTorrentStream = firstArg() }
        every { controller.isTorrServerStream } answers { harness.isTorrServerStream }
        every { controller.isTorrServerStream = any() } answers { harness.isTorrServerStream = firstArg() }
        every { controller.currentInfoHash } answers { harness.currentInfoHash }
        every { controller.currentInfoHash = any() } answers { harness.currentInfoHash = firstArg() }
        every { controller.currentFileIdx } answers { harness.currentFileIdx }
        every { controller.currentFileIdx = any() } answers { harness.currentFileIdx = firstArg() }
        every { controller.currentStreamUrl } answers { harness.currentStreamUrl }
        every { controller.currentStreamUrl = any() } answers { harness.currentStreamUrl = firstArg() }
        every { controller.currentVideoId } answers { harness.currentVideoId }
        every { controller.currentVideoId = any() } answers { harness.currentVideoId = firstArg() }
        every { controller.currentSeason } answers { harness.currentSeason }
        every { controller.currentSeason = any() } answers { harness.currentSeason = firstArg() }
        every { controller.currentEpisode } answers { harness.currentEpisode }
        every { controller.currentEpisode = any() } answers { harness.currentEpisode = firstArg() }
        every { controller.currentEpisodeTitle } answers { harness.currentEpisodeTitle }
        every { controller.currentEpisodeTitle = any() } answers { harness.currentEpisodeTitle = firstArg() }
        every { controller.currentFilename } answers { harness.currentFilename }
        every { controller.currentFilename = any() } answers { harness.currentFilename = firstArg() }
        every { controller.currentVideoHash } answers { harness.currentVideoHash }
        every { controller.currentVideoHash = any() } answers { harness.currentVideoHash = firstArg() }
        every { controller.currentVideoSize } answers { harness.currentVideoSize }
        every { controller.currentVideoSize = any() } answers { harness.currentVideoSize = firstArg() }
        every { controller.subtitleFetchJob } answers { harness.subtitleFetchJob }
        every { controller.subtitleFetchJob = any() } answers { harness.subtitleFetchJob = firstArg() }
        every { controller.persistedTrackPreference } answers { harness.persistedTrackPreference }
        every { controller.persistedTrackPreference = any() } answers { harness.persistedTrackPreference = firstArg() }
        every { controller.rememberedTrackPreference } answers { harness.rememberedTrackPreference }
        every { controller.rememberedTrackPreference = any() } answers { harness.rememberedTrackPreference = firstArg() }
        every { controller.skipPersistedAddonSubtitleOnNextLoad } answers { harness.skipPersistedAddonSubtitleOnNextLoad }
        every { controller.skipPersistedAddonSubtitleOnNextLoad = any() } answers { harness.skipPersistedAddonSubtitleOnNextLoad = firstArg() }

        return harness
    }
}
