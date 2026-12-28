package com.nuvio.tv.core.player

import com.nuvio.tv.data.local.StreamAutoPlayMode
import com.nuvio.tv.data.local.StreamAutoPlaySource
import com.nuvio.tv.domain.model.Stream
import com.nuvio.tv.domain.model.StreamBadge
import com.nuvio.tv.domain.model.StreamBehaviorHints
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class NextEpisodeSourceMatcherTest {

    @Test
    fun `same addon without bingeGroup selects matching quality codec and subtitle variant over higher resolution`() {
        val previous = stream(
            addonName = "Torrentio",
            name = "Torrentio\n1080p",
            description = "Show.S01E01.1080p.WEB-DL.HEVC.DDP5.1.Vietsub-NTG\n💾 1.8 GB",
            filename = "Show.S01E01.1080p.WEB-DL.HEVC.DDP5.1.Vietsub-NTG.mkv"
        )
        val reference = NextEpisodeSourceReference(
            addonName = "Torrentio",
            stream = previous,
            currentSeason = 1,
            currentEpisode = 1,
            nextSeason = 1,
            nextEpisode = 2
        )

        val candidate4kEng = stream(
            addonName = "Torrentio",
            name = "Torrentio\n4K",
            description = "Show.S01E02.2160p.REMUX.DV.TrueHD.ENG-FLUX\n💾 14.0 GB",
            filename = "Show.S01E02.2160p.REMUX.DV.TrueHD.ENG-FLUX.mkv",
            url = "https://cdn.example.com/4k.mkv"
        )
        val candidate720Tm = stream(
            addonName = "Torrentio",
            name = "Torrentio\n720p",
            description = "Show.S01E02.720p.ThuyetMinh.AVC-TM\n💾 0.9 GB",
            filename = "Show.S01E02.720p.ThuyetMinh.AVC-TM.mkv",
            url = "https://cdn.example.com/720-tm.mkv"
        )
        val candidateMatching = stream(
            addonName = "Torrentio",
            name = "Torrentio\n1080p",
            description = "Show.S01E02.1080p.WEB-DL.HEVC.DDP5.1.Vietsub-NTG\n💾 1.9 GB",
            filename = "Show.S01E02.1080p.WEB-DL.HEVC.DDP5.1.Vietsub-NTG.mkv",
            url = "https://cdn.example.com/1080-vs.mkv"
        )

        val ranked = NextEpisodeSourceMatcher.rankSameAddonCandidates(
            streams = listOf(candidate4kEng, candidate720Tm, candidateMatching),
            reference = reference
        )

        assertEquals(candidateMatching, ranked.first())
    }

    @Test
    fun `same bingeGroup within same addon still prefers matching resolution over first candidate`() {
        val previous = stream(
            addonName = "AIOStreams",
            name = "AIO 1080p",
            description = "Anime.S01E01.1080p.WEB-DL.AAC.Vietsub",
            bingeGroup = "aiostreams-pack",
            url = "https://cdn.example.com/ep1.mkv"
        )
        val reference = NextEpisodeSourceReference(
            addonName = "AIOStreams",
            stream = previous,
            bingeGroup = "aiostreams-pack",
            currentSeason = 1,
            currentEpisode = 1,
            nextSeason = 1,
            nextEpisode = 2
        )

        val first4k = stream(
            addonName = "AIOStreams",
            name = "AIO 4K",
            description = "Anime.S01E02.2160p.REMUX.DV",
            bingeGroup = "aiostreams-pack",
            url = "https://cdn.example.com/ep2-4k.mkv"
        )
        val matching1080p = stream(
            addonName = "AIOStreams",
            name = "AIO 1080p",
            description = "Anime.S01E02.1080p.WEB-DL.AAC.Vietsub",
            bingeGroup = "aiostreams-pack",
            url = "https://cdn.example.com/ep2-1080.mkv"
        )

        val ranked = NextEpisodeSourceMatcher.rankSameAddonCandidates(
            streams = listOf(first4k, matching1080p),
            reference = reference
        )

        assertEquals(listOf(matching1080p, first4k), ranked)
    }

    @Test
    fun `never confuses vietsub with thuyet minh or long tieng`() {
        val previous = stream(
            addonName = "VNAddon",
            name = "Server VIP",
            description = "Phim Bộ Tập 1 - 1080p Vietsub",
            url = "https://vn.example.com/ep1.m3u8"
        )
        val reference = NextEpisodeSourceReference(
            addonName = "VNAddon",
            stream = previous,
            currentEpisode = 1,
            nextEpisode = 2
        )

        val thuyetMinh = stream(
            addonName = "VNAddon",
            name = "Server VIP",
            description = "Phim Bộ Tập 2 - 1080p Thuyết Minh",
            url = "https://vn.example.com/ep2-tm.m3u8"
        )
        val longTieng = stream(
            addonName = "VNAddon",
            name = "Server VIP",
            description = "Phim Bộ Tập 2 - 1080p Lồng Tiếng",
            url = "https://vn.example.com/ep2-lt.m3u8"
        )
        val vietsub = stream(
            addonName = "VNAddon",
            name = "Server VIP",
            description = "Phim Bộ Tập 2 - 1080p Vietsub",
            url = "https://vn.example.com/ep2-vs.m3u8"
        )

        val ranked = NextEpisodeSourceMatcher.rankSameAddonCandidates(
            streams = listOf(thuyetMinh, longTieng, vietsub),
            reference = reference
        )

        assertEquals(vietsub, ranked.first())
    }

    @Test
    fun `uses playbackTechnicalHints to preserve quality when original stream label is generic`() {
        val genericPrevious = stream(
            addonName = "PluginRepo",
            name = "Server VIP",
            description = "Watch online",
            pluginSourceName = "MovieBox",
            url = "https://host.example.com/play/1"
        )
        val reference = NextEpisodeSourceReference(
            addonName = "PluginRepo",
            stream = genericPrevious,
            pluginSourceName = "MovieBox",
            playbackTechnicalHints = "1080p FHD HEVC H265 DD+ EAC3 5.1",
            currentSeason = 1,
            currentEpisode = 1,
            nextSeason = 1,
            nextEpisode = 2
        )

        val lowQualitySameServer = stream(
            addonName = "PluginRepo",
            name = "Server VIP",
            description = "360p SD AVC AAC 2.0",
            pluginSourceName = "MovieBox",
            url = "https://host.example.com/play/2-low"
        )
        val matchingQualitySameServer = stream(
            addonName = "PluginRepo",
            name = "Server VIP",
            description = "1080p HEVC DD+ 5.1",
            pluginSourceName = "MovieBox",
            url = "https://host.example.com/play/2-hd"
        )
        val wrongScraper = stream(
            addonName = "PluginRepo",
            name = "Backup",
            description = "1080p HEVC DD+ 5.1",
            pluginSourceName = "OtherScraper",
            url = "https://other.example.com/play/2"
        )

        val ranked = NextEpisodeSourceMatcher.rankSameAddonCandidates(
            streams = listOf(lowQualitySameServer, wrongScraper, matchingQualitySameServer),
            reference = reference
        )

        assertEquals(matchingQualitySameServer, ranked.first())
    }

    @Test
    fun `matches pack infoHash and badges strongly within addon`() {
        val packHash = "abcdef0123456789abcdef0123456789abcdef01"
        val previous = stream(
            addonName = "Torrentio",
            name = "Torrentio 1080p",
            description = "Season 1 Pack S01E01",
            infoHash = packHash,
            badges = listOf(StreamBadge("CACHED"), StreamBadge("RD")),
            url = "https://debrid.example.com/ep1.mkv"
        )
        val reference = NextEpisodeSourceReference(
            addonName = "Torrentio",
            stream = previous,
            infoHash = packHash,
            currentSeason = 1,
            currentEpisode = 1,
            nextSeason = 1,
            nextEpisode = 2
        )

        val otherStream = stream(
            addonName = "Torrentio",
            name = "Torrentio 1080p",
            description = "Single Episode S01E02",
            infoHash = "1111111111111111111111111111111111111111",
            url = "https://debrid.example.com/ep2-other.mkv"
        )
        val samePack = stream(
            addonName = "Torrentio",
            name = "Torrentio 1080p",
            description = "Season 1 Pack S01E02",
            infoHash = packHash,
            badges = listOf(StreamBadge("CACHED"), StreamBadge("RD")),
            url = "https://debrid.example.com/ep2-pack.mkv"
        )

        val ranked = NextEpisodeSourceMatcher.rankSameAddonCandidates(
            streams = listOf(otherStream, samePack),
            reference = reference
        )

        assertEquals(samePack, ranked.first())
    }

    @Test
    fun `fallback candidates only cross addon when allowed and pick most similar spec`() {
        val previous = stream(
            addonName = "AddonA",
            name = "AddonA 1080p",
            description = "Show.S01E01.1080p.WEB-DL.HEVC.Vietsub",
            url = "https://a.example.com/ep1.mkv"
        )
        val reference = NextEpisodeSourceReference(
            addonName = "AddonA",
            stream = previous,
            currentSeason = 1,
            currentEpisode = 1,
            nextSeason = 1,
            nextEpisode = 2
        )

        val other4k = stream(
            addonName = "AddonB",
            name = "AddonB 4K",
            description = "Show.S01E02.2160p.REMUX.DV",
            url = "https://b.example.com/4k.mkv"
        )
        val otherMatching = stream(
            addonName = "AddonC",
            name = "AddonC 1080p",
            description = "Show.S01E02.1080p.WEB-DL.HEVC.Vietsub",
            url = "https://c.example.com/1080.mkv"
        )

        val blocked = NextEpisodeSourceMatcher.rankFallbackCandidates(
            streams = listOf(other4k, otherMatching),
            reference = reference,
            mode = StreamAutoPlayMode.FIRST_STREAM,
            regexPattern = "",
            source = StreamAutoPlaySource.ALL_SOURCES,
            installedAddonNames = setOf("AddonA", "AddonB", "AddonC"),
            selectedAddons = emptySet(),
            selectedPlugins = emptySet(),
            allowCrossAddonFallback = false
        )
        assertTrue(blocked.isEmpty())

        val allowed = NextEpisodeSourceMatcher.rankFallbackCandidates(
            streams = listOf(other4k, otherMatching),
            reference = reference,
            mode = StreamAutoPlayMode.FIRST_STREAM,
            regexPattern = "",
            source = StreamAutoPlaySource.ALL_SOURCES,
            installedAddonNames = setOf("AddonA", "AddonB", "AddonC"),
            selectedAddons = emptySet(),
            selectedPlugins = emptySet(),
            allowCrossAddonFallback = true
        )
        assertEquals(otherMatching, allowed.first())
        assertFalse(NextEpisodeSourceMatcher.matchesReferenceAddon(otherMatching, reference))
    }

    @Test
    fun `same addon candidates prioritize regex match first when regex mode is active without leaving addon`() {
        val previous = stream(
            addonName = "AddonA",
            name = "AddonA 1080p",
            description = "Show.S01E01.1080p.HEVC"
        )
        val reference = NextEpisodeSourceReference(
            addonName = "AddonA",
            stream = previous,
            currentSeason = 1,
            currentEpisode = 1,
            nextSeason = 1,
            nextEpisode = 2
        )
        val nonRegexExact = stream(
            addonName = "AddonA",
            name = "AddonA 1080p",
            description = "Show.S01E02.1080p.HEVC-GRP1",
            url = "https://a.example.com/1.mkv"
        )
        val regexPreferred = stream(
            addonName = "AddonA",
            name = "AddonA 1080p",
            description = "Show.S01E02.1080p.HEVC-PREF",
            url = "https://a.example.com/2.mkv"
        )

        val ranked = NextEpisodeSourceMatcher.rankSameAddonCandidates(
            streams = listOf(nonRegexExact, regexPreferred),
            reference = reference,
            regexPattern = "PREF"
        )

        assertEquals(listOf(regexPreferred, nonRegexExact), ranked)
    }

    @Test
    fun `ranks large candidate list accurately and preserves tie-breaker order`() {
        val previous = stream(
            addonName = "Torrentio",
            name = "Torrentio 1080p",
            description = "Show.S01E01.1080p.WEB-DL.HEVC.DDP5.1.Vietsub-NTG",
            filename = "Show.S01E01.1080p.WEB-DL.HEVC.DDP5.1.Vietsub-NTG.mkv",
            bingeGroup = "torrentio-ntg-1080"
        )
        val reference = NextEpisodeSourceReference(
            addonName = "Torrentio",
            stream = previous,
            bingeGroup = "torrentio-ntg-1080",
            currentSeason = 1,
            currentEpisode = 1,
            nextSeason = 1,
            nextEpisode = 2
        )
        val noise = (1..298).map { idx ->
            stream(
                addonName = "Torrentio",
                name = "Torrentio 720p",
                description = "Show.S01E02.720p.HDTV.x264-NOISE$idx",
                url = "https://cdn.example.com/noise-$idx.mkv"
            )
        }
        val bestFirst = stream(
            addonName = "Torrentio",
            name = "Torrentio 1080p",
            description = "Show.S01E02.1080p.WEB-DL.HEVC.DDP5.1.Vietsub-NTG",
            filename = "Show.S01E02.1080p.WEB-DL.HEVC.DDP5.1.Vietsub-NTG.mkv",
            bingeGroup = "torrentio-ntg-1080",
            url = "https://cdn.example.com/best-1.mkv"
        )
        val bestSecondTie = bestFirst.copy(url = "https://cdn.example.com/best-2.mkv")
        val input = noise.take(150) + bestFirst + noise.drop(150) + bestSecondTie

        val refFp = NextEpisodeSourceMatcher.referenceFingerprint(reference)
        val ranked = NextEpisodeSourceMatcher.rankSameAddonCandidates(
            streams = input,
            reference = reference,
            referenceFingerprint = refFp
        )

        assertEquals(300, ranked.size)
        assertEquals(bestFirst, ranked[0])
        assertEquals(bestSecondTie, ranked[1])
    }

    @Test
    fun `allows same infoHash magnet season pack candidate while still blocking wrong-episode HTTP link`() {
        val packHash = "1234567890abcdef1234567890abcdef12345678"
        val previous = stream(
            addonName = "Torrentio",
            name = "Torrentio 1080p",
            description = "Show.S01.COMPLETE.1080p",
            url = null,
            filename = "Show.S01E01.1080p.mkv",
            infoHash = packHash
        )
        val reference = NextEpisodeSourceReference(
            addonName = "Torrentio",
            stream = previous,
            sourceFilename = "Show.S01E01.1080p.mkv",
            infoHash = packHash,
            currentSeason = 1,
            currentEpisode = 1,
            nextSeason = 1,
            nextEpisode = 2
        )
        val refFp = NextEpisodeSourceMatcher.referenceFingerprint(reference)

        val rawMagnetPackNoFilename = stream(
            addonName = "Torrentio",
            name = "Torrentio 1080p",
            description = "Show.S01.COMPLETE.1080p",
            url = null,
            filename = null,
            infoHash = packHash
        )
        val wrongEpisodeHttpUrl = stream(
            addonName = "Torrentio",
            name = "Torrentio 1080p",
            description = "Show.S01E01.1080p.mkv",
            url = "https://debrid.example.com/same-ep1.mkv",
            filename = "Show.S01E01.1080p.mkv",
            infoHash = packHash
        )

        val ranked = NextEpisodeSourceMatcher.rankSameAddonCandidates(
            streams = listOf(wrongEpisodeHttpUrl, rawMagnetPackNoFilename),
            reference = reference,
            referenceFingerprint = refFp
        )

        assertEquals(listOf(rawMagnetPackNoFilename), ranked)
    }

    @Test
    fun `allowUncachedTorrents includes NOT_CACHED torrents for TorrServer playback`() {
        val uncachedTorrent = Stream(
            name = "Torrentio 1080p",
            title = "Show.S01E02.1080p.mkv",
            description = "Show.S01E02.1080p.mkv",
            url = null,
            ytId = null,
            infoHash = "aaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaa",
            fileIdx = 1,
            externalUrl = null,
            behaviorHints = null,
            addonName = "Torrentio",
            addonLogo = null,
            debridCacheStatus = com.nuvio.tv.domain.model.StreamDebridCacheStatus(
                state = com.nuvio.tv.domain.model.StreamDebridCacheState.NOT_CACHED,
                providerId = "rd",
                providerName = "Real-Debrid"
            )
        )
        val reference = NextEpisodeSourceReference(
            addonName = "Torrentio",
            streamName = "Torrentio 1080p",
            currentSeason = 1,
            currentEpisode = 1,
            nextSeason = 1,
            nextEpisode = 2
        )

        assertEquals(
            emptyList<Stream>(),
            NextEpisodeSourceMatcher.rankSameAddonCandidates(
                streams = listOf(uncachedTorrent),
                reference = reference,
                allowUncachedTorrents = false
            )
        )
        assertEquals(
            listOf(uncachedTorrent),
            NextEpisodeSourceMatcher.rankSameAddonCandidates(
                streams = listOf(uncachedTorrent),
                reference = reference,
                allowUncachedTorrents = true
            )
        )
    }

    private fun stream(
        addonName: String,
        name: String? = null,
        description: String? = null,
        url: String? = "https://example.com/stream.mkv",
        filename: String? = null,
        bingeGroup: String? = null,
        infoHash: String? = null,
        pluginSourceName: String? = null,
        badges: List<StreamBadge> = emptyList()
    ): Stream = Stream(
        name = name,
        title = null,
        description = description,
        url = url,
        ytId = null,
        infoHash = infoHash,
        fileIdx = null,
        externalUrl = null,
        behaviorHints = if (bingeGroup != null || filename != null) {
            StreamBehaviorHints(
                notWebReady = null,
                bingeGroup = bingeGroup,
                countryWhitelist = null,
                proxyHeaders = null,
                filename = filename
            )
        } else null,
        addonName = addonName,
        addonLogo = null,
        badges = badges,
        pluginSourceName = pluginSourceName
    )
}
