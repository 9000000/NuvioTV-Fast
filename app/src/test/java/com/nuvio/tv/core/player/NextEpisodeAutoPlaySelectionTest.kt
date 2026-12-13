package com.nuvio.tv.core.player

import com.nuvio.tv.data.local.StreamAutoPlayMode
import com.nuvio.tv.data.local.StreamAutoPlaySource
import com.nuvio.tv.domain.model.AddonStreams
import com.nuvio.tv.domain.model.Stream
import com.nuvio.tv.domain.model.StreamBehaviorHints
import com.nuvio.tv.domain.model.StreamDebridCacheState
import com.nuvio.tv.domain.model.StreamDebridCacheStatus
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class NextEpisodeAutoPlaySelectionTest {

    @Test
    fun `waits for target addon even at instant timeout before considering other addons`() {
        val reference = NextEpisodeSourceReference(
            addonName = "AddonA",
            stream = stream(
                addonName = "AddonA",
                name = "1080p",
                description = "Show.S01E01.1080p.WEB-DL.Vietsub",
                url = "https://a.example.com/ep1.mkv"
            ),
            currentSeason = 1,
            currentEpisode = 1,
            nextSeason = 1,
            nextEpisode = 2
        )
        val fastAddonB = AddonStreams(
            addonName = "AddonB",
            addonLogo = null,
            streams = listOf(
                stream(
                    addonName = "AddonB",
                    name = "4K",
                    description = "Show.S01E02.2160p.REMUX",
                    url = "https://b.example.com/ep2.mkv"
                )
            )
        )

        // While AddonA is still loading (not in groups yet) and target wait hasn't elapsed,
        // fast AddonB must NOT hijack selection even with cross-addon fallback enabled.
        val whileWaiting = evaluateNextEpisodeSelection(
            groups = listOf(fastAddonB),
            reference = reference,
            searchCompleted = false,
            waitElapsedForTargetAddon = false,
            waitElapsedOverall = false,
            mode = StreamAutoPlayMode.FIRST_STREAM,
            regexPattern = "",
            source = StreamAutoPlaySource.ALL_SOURCES,
            installedAddonNames = setOf("AddonA", "AddonB"),
            selectedAddons = emptySet(),
            selectedPlugins = emptySet(),
            allowCrossAddonFallback = true
        )
        assertEquals(NextEpisodeSelectionDecision.Waiting, whileWaiting)

        // As soon as AddonA arrives (even before other slow addons finish), lock AddonA candidates immediately.
        val matchingA = stream(
            addonName = "AddonA",
            name = "1080p",
            description = "Show.S01E02.1080p.WEB-DL.Vietsub",
            url = "https://a.example.com/ep2-1080.mkv"
        )
        val backupA = stream(
            addonName = "AddonA",
            name = "720p",
            description = "Show.S01E02.720p.WEB-DL.Vietsub",
            url = "https://a.example.com/ep2-720.mkv"
        )
        val targetGroup = AddonStreams("AddonA", null, listOf(backupA, matchingA))

        val settledOnA = evaluateNextEpisodeSelection(
            groups = listOf(fastAddonB, targetGroup),
            reference = reference,
            searchCompleted = false,
            waitElapsedForTargetAddon = false,
            waitElapsedOverall = false,
            mode = StreamAutoPlayMode.FIRST_STREAM,
            regexPattern = "",
            source = StreamAutoPlaySource.ALL_SOURCES,
            installedAddonNames = setOf("AddonA", "AddonB"),
            selectedAddons = emptySet(),
            selectedPlugins = emptySet(),
            allowCrossAddonFallback = true
        )

        assertTrue(settledOnA is NextEpisodeSelectionDecision.Selected)
        val candidates = (settledOnA as NextEpisodeSelectionDecision.Selected).orderedCandidates
        assertEquals(listOf(matchingA, backupA, fastAddonB.streams.single()), candidates)
    }

    @Test
    fun `waits while target addon still has torrent streams checking debrid cache`() {
        val reference = NextEpisodeSourceReference(
            addonName = "Torrentio",
            stream = stream(
                addonName = "Torrentio",
                name = "1080p",
                description = "Show.S01E01.1080p.HEVC",
                url = "https://debrid.example.com/ep1.mkv"
            ),
            currentSeason = 1,
            currentEpisode = 1,
            nextSeason = 1,
            nextEpisode = 2
        )

        val checkingGroup = AddonStreams(
            addonName = "Torrentio",
            addonLogo = null,
            streams = listOf(
                stream(
                    addonName = "Torrentio",
                    name = "1080p",
                    description = "Show.S01E02.1080p.HEVC",
                    url = null,
                    infoHash = "aaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaa",
                    cacheState = StreamDebridCacheState.CHECKING
                )
            )
        )
        val otherAddon = AddonStreams(
            addonName = "AddonB",
            addonLogo = null,
            streams = listOf(
                stream(
                    addonName = "AddonB",
                    name = "720p",
                    description = "Show.S01E02.720p",
                    url = "https://b.example.com/ep2.mkv"
                )
            )
        )

        val decisionWhileChecking = evaluateNextEpisodeSelection(
            groups = listOf(otherAddon, checkingGroup),
            reference = reference,
            searchCompleted = false,
            waitElapsedForTargetAddon = false,
            waitElapsedOverall = false,
            mode = StreamAutoPlayMode.FIRST_STREAM,
            regexPattern = "",
            source = StreamAutoPlaySource.ALL_SOURCES,
            installedAddonNames = setOf("Torrentio", "AddonB"),
            selectedAddons = emptySet(),
            selectedPlugins = emptySet(),
            allowCrossAddonFallback = true
        )
        assertEquals(NextEpisodeSelectionDecision.Waiting, decisionWhileChecking)

        val cachedStream = checkingGroup.streams.single().copy(
            debridCacheStatus = StreamDebridCacheStatus("rd", "Real-Debrid", StreamDebridCacheState.CACHED)
        )
        val decisionWhenCached = evaluateNextEpisodeSelection(
            groups = listOf(otherAddon, checkingGroup.copy(streams = listOf(cachedStream))),
            reference = reference,
            searchCompleted = false,
            waitElapsedForTargetAddon = false,
            waitElapsedOverall = false,
            mode = StreamAutoPlayMode.FIRST_STREAM,
            regexPattern = "",
            source = StreamAutoPlaySource.ALL_SOURCES,
            installedAddonNames = setOf("Torrentio", "AddonB"),
            selectedAddons = emptySet(),
            selectedPlugins = emptySet(),
            allowCrossAddonFallback = true
        )
        assertTrue(decisionWhenCached is NextEpisodeSelectionDecision.Selected)
        assertEquals(
            cachedStream,
            (decisionWhenCached as NextEpisodeSelectionDecision.Selected).orderedCandidates.first()
        )
    }

    @Test
    fun `when target addon returns empty and cross-addon fallback is off returns ManualSelectionRequired`() {
        val reference = NextEpisodeSourceReference(
            addonName = "AddonA",
            stream = stream(
                addonName = "AddonA",
                name = "1080p",
                description = "Show.S01E01.1080p",
                url = "https://a.example.com/ep1.mkv"
            ),
            currentSeason = 1,
            currentEpisode = 1,
            nextSeason = 1,
            nextEpisode = 2
        )
        val otherAddon = AddonStreams(
            addonName = "AddonB",
            addonLogo = null,
            streams = listOf(
                stream(
                    addonName = "AddonB",
                    name = "1080p",
                    description = "Show.S01E02.1080p",
                    url = "https://b.example.com/ep2.mkv"
                )
            )
        )

        val decision = evaluateNextEpisodeSelection(
            groups = listOf(otherAddon),
            reference = reference,
            searchCompleted = true,
            waitElapsedForTargetAddon = true,
            waitElapsedOverall = true,
            mode = StreamAutoPlayMode.MANUAL,
            regexPattern = "",
            source = StreamAutoPlaySource.ALL_SOURCES,
            installedAddonNames = setOf("AddonA", "AddonB"),
            selectedAddons = emptySet(),
            selectedPlugins = emptySet(),
            allowCrossAddonFallback = false
        )

        assertEquals(NextEpisodeSelectionDecision.ManualSelectionRequired, decision)
    }

    @Test
    fun `when target addon returns empty and cross-addon fallback is on selects closest matching spec from another addon`() {
        val reference = NextEpisodeSourceReference(
            addonName = "AddonA",
            stream = stream(
                addonName = "AddonA",
                name = "1080p",
                description = "Show.S01E01.1080p.WEB-DL.HEVC.Vietsub",
                url = "https://a.example.com/ep1.mkv"
            ),
            currentSeason = 1,
            currentEpisode = 1,
            nextSeason = 1,
            nextEpisode = 2
        )
        val emptyTarget = AddonStreams("AddonA", null, emptyList())
        val addonB4k = stream(
            addonName = "AddonB",
            name = "4K",
            description = "Show.S01E02.2160p.REMUX",
            url = "https://b.example.com/4k.mkv"
        )
        val addonC1080Vs = stream(
            addonName = "AddonC",
            name = "1080p",
            description = "Show.S01E02.1080p.WEB-DL.HEVC.Vietsub",
            url = "https://c.example.com/1080-vs.mkv"
        )

        val decision = evaluateNextEpisodeSelection(
            groups = listOf(emptyTarget, AddonStreams("AddonB", null, listOf(addonB4k)), AddonStreams("AddonC", null, listOf(addonC1080Vs))),
            reference = reference,
            searchCompleted = true,
            waitElapsedForTargetAddon = true,
            waitElapsedOverall = true,
            mode = StreamAutoPlayMode.MANUAL,
            regexPattern = "",
            source = StreamAutoPlaySource.ALL_SOURCES,
            installedAddonNames = setOf("AddonA", "AddonB", "AddonC"),
            selectedAddons = emptySet(),
            selectedPlugins = emptySet(),
            allowCrossAddonFallback = true
        )

        assertTrue(decision is NextEpisodeSelectionDecision.Selected)
        assertEquals(
            listOf(addonC1080Vs, addonB4k),
            (decision as NextEpisodeSelectionDecision.Selected).orderedCandidates
        )
    }

    @Test
    fun `initial playback without currentPlayingStream still builds reference and matches same addon without bingeGroup`() {
        val reference = buildCurrentNextEpisodeSourceReference(
            playing = null,
            addonName = "yastream",
            streamName = "KKPhim 1080p",
            streamDescription = "Tap 2 - Vietsub",
            sourceFilename = "index.m3u8",
            bingeGroup = null,
            infoHash = null,
            fileIdx = null,
            videoSize = null,
            currentSeason = 1,
            currentEpisode = 2,
            nextSeason = 1,
            nextEpisode = 3,
            playbackTechnicalHints = "1080p h264"
        )
        assertTrue(reference != null)

        val sameAddonNext = stream(
            addonName = "yastream",
            name = "KKPhim 1080p",
            description = "Tap 3 - Vietsub",
            url = "https://s4.phim1280.tv/20240912/next/index.m3u8"
        )
        val otherAddon = AddonStreams(
            addonName = "AIO-6R",
            addonLogo = null,
            streams = listOf(
                stream(
                    addonName = "AIO-6R",
                    name = "4K",
                    description = "Show.S01E03.2160p",
                    url = "https://other.example.com/ep3.mkv"
                )
            )
        )

        val decision = evaluateNextEpisodeSelection(
            groups = listOf(otherAddon, AddonStreams("yastream", null, listOf(sameAddonNext))),
            reference = reference!!,
            searchCompleted = false,
            waitElapsedForTargetAddon = false,
            waitElapsedOverall = false,
            mode = StreamAutoPlayMode.FIRST_STREAM,
            regexPattern = "",
            source = StreamAutoPlaySource.ALL_SOURCES,
            installedAddonNames = setOf("yastream", "AIO-6R"),
            selectedAddons = emptySet(),
            selectedPlugins = emptySet(),
            allowCrossAddonFallback = false
        )

        assertTrue(decision is NextEpisodeSelectionDecision.Selected)
        assertEquals(
            listOf(sameAddonNext),
            (decision as NextEpisodeSelectionDecision.Selected).orderedCandidates
        )
    }

    @Test
    fun `exits immediately when target addon settled empty and cross-addon fallback is off`() {
        val reference = NextEpisodeSourceReference(
            addonName = "AddonA",
            stream = stream(
                addonName = "AddonA",
                name = "1080p",
                description = "Show.S01E01.1080p",
                url = "https://a.example.com/ep1.mkv"
            ),
            currentSeason = 1,
            currentEpisode = 1,
            nextSeason = 1,
            nextEpisode = 2
        )
        val otherAddon = AddonStreams(
            addonName = "AddonB",
            addonLogo = null,
            streams = listOf(
                stream(
                    addonName = "AddonB",
                    name = "1080p",
                    description = "Show.S01E02.1080p",
                    url = "https://b.example.com/ep2.mkv"
                )
            )
        )

        val decision = evaluateNextEpisodeSelection(
            groups = listOf(otherAddon),
            reference = reference,
            searchCompleted = false,
            waitElapsedForTargetAddon = false,
            waitElapsedOverall = false,
            mode = StreamAutoPlayMode.FIRST_STREAM,
            regexPattern = "",
            source = StreamAutoPlaySource.ALL_SOURCES,
            installedAddonNames = setOf("AddonA", "AddonB"),
            selectedAddons = emptySet(),
            selectedPlugins = emptySet(),
            allowCrossAddonFallback = false,
            settledAddonNames = setOf("AddonA")
        )

        assertEquals(NextEpisodeSelectionDecision.ManualSelectionRequired, decision)
    }

    @Test
    fun `falls back after grace window when target addon settled empty without waiting for full completion`() {
        val reference = NextEpisodeSourceReference(
            addonName = "AddonA",
            stream = stream(
                addonName = "AddonA",
                name = "1080p",
                description = "Show.S01E01.1080p.WEB-DL.Vietsub",
                url = "https://a.example.com/ep1.mkv"
            ),
            currentSeason = 1,
            currentEpisode = 1,
            nextSeason = 1,
            nextEpisode = 2
        )
        val addonB = AddonStreams(
            addonName = "AddonB",
            addonLogo = null,
            streams = listOf(
                stream(
                    addonName = "AddonB",
                    name = "1080p",
                    description = "Show.S01E02.1080p.WEB-DL.Vietsub",
                    url = "https://b.example.com/ep2.mkv"
                )
            )
        )

        val decision = evaluateNextEpisodeSelection(
            groups = listOf(addonB),
            reference = reference,
            searchCompleted = false,
            waitElapsedForTargetAddon = false,
            waitElapsedOverall = false,
            mode = StreamAutoPlayMode.FIRST_STREAM,
            regexPattern = "",
            source = StreamAutoPlaySource.ALL_SOURCES,
            installedAddonNames = setOf("AddonA", "AddonB", "SlowAddonC"),
            selectedAddons = emptySet(),
            selectedPlugins = emptySet(),
            allowCrossAddonFallback = true,
            settledAddonNames = setOf("AddonA", "AddonB"),
            waitElapsedForFallback = true
        )

        assertTrue(decision is NextEpisodeSelectionDecision.Selected)
        assertEquals(
            listOf(addonB.streams.single()),
            (decision as NextEpisodeSelectionDecision.Selected).orderedCandidates
        )
    }

    @Test
    fun `includeCrossAddonWhenTargetSelected false returns only target addon candidates`() {
        val reference = NextEpisodeSourceReference(
            addonName = "AddonA",
            stream = stream(
                addonName = "AddonA",
                name = "1080p",
                description = "Show.S01E01.1080p.WEB-DL.Vietsub",
                url = "https://a.example.com/ep1.mkv"
            ),
            currentSeason = 1,
            currentEpisode = 1,
            nextSeason = 1,
            nextEpisode = 2
        )
        val targetStream = stream(
            addonName = "AddonA",
            name = "1080p",
            description = "Show.S01E02.1080p.WEB-DL.Vietsub",
            url = "https://a.example.com/ep2.mkv"
        )
        val otherStream = stream(
            addonName = "AddonB",
            name = "1080p",
            description = "Show.S01E02.1080p.WEB-DL.Vietsub",
            url = "https://b.example.com/ep2.mkv"
        )

        val decision = evaluateNextEpisodeSelection(
            groups = listOf(
                AddonStreams("AddonB", null, listOf(otherStream)),
                AddonStreams("AddonA", null, listOf(targetStream))
            ),
            reference = reference,
            searchCompleted = false,
            waitElapsedForTargetAddon = false,
            waitElapsedOverall = false,
            mode = StreamAutoPlayMode.FIRST_STREAM,
            regexPattern = "",
            source = StreamAutoPlaySource.ALL_SOURCES,
            installedAddonNames = setOf("AddonA", "AddonB"),
            selectedAddons = emptySet(),
            selectedPlugins = emptySet(),
            allowCrossAddonFallback = true,
            includeCrossAddonWhenTargetSelected = false
        )

        assertTrue(decision is NextEpisodeSelectionDecision.Selected)
        assertEquals(
            listOf(targetStream),
            (decision as NextEpisodeSelectionDecision.Selected).orderedCandidates
        )
    }

    private fun stream(
        addonName: String,
        name: String? = null,
        description: String? = null,
        url: String? = null,
        infoHash: String? = null,
        cacheState: StreamDebridCacheState? = null
    ): Stream = Stream(
        name = name,
        title = null,
        description = description,
        url = url,
        ytId = null,
        infoHash = infoHash,
        fileIdx = null,
        externalUrl = null,
        behaviorHints = StreamBehaviorHints(
            notWebReady = null,
            bingeGroup = null,
            countryWhitelist = null,
            proxyHeaders = null
        ),
        addonName = addonName,
        addonLogo = null,
        debridCacheStatus = cacheState?.let {
            StreamDebridCacheStatus(
                providerId = "rd",
                providerName = "Real-Debrid",
                state = it
            )
        }
    )
}
