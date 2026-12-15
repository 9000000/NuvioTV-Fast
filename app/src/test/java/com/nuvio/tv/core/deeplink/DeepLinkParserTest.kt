package com.nuvio.tv.core.deeplink

import com.nuvio.tv.domain.deeplink.AppDeepLink
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class DeepLinkParserTest {
    @Test
    fun parsesMetaQueryDeepLink() {
        assertEquals(
            AppDeepLink.Meta(type = "series", id = "tt0944947"),
            DeepLinkParser.parse("nuvio://meta?type=series&id=tt0944947")
        )
    }

    @Test
    fun parsesPartyInviteDeepLink() {
        assertEquals(AppDeepLink.Party("ABC234"), DeepLinkParser.parse("nuvio://party/abc234"))
        assertEquals(AppDeepLink.Party("ABC234"), DeepLinkParser.parse("nuvio://party?code=ABC-234"))
        assertNull(DeepLinkParser.parse("nuvio://party/ABC10"))
    }

    @Test
    fun parsesAddonInstallDeepLink() {
        assertEquals(
            AppDeepLink.AddonInstall("https://free.nebulapro.xyz/sports/i/free/manifest.json"),
            DeepLinkParser.parse("nuvio://free.nebulapro.xyz/sports/i/free/manifest.json")
        )
    }

    @Test
    fun parsesStremioAddonInstallDeepLink() {
        assertEquals(
            AppDeepLink.AddonInstall("https://free.nebulapro.xyz/sports/i/free/manifest.json"),
            DeepLinkParser.parse("stremio://free.nebulapro.xyz/sports/i/free/manifest.json")
        )
    }

    @Test
    fun parsesDirectImdbDetailDeepLink() {
        assertEquals(
            AppDeepLink.Meta(type = "series", id = "tt0944947"),
            DeepLinkParser.parse("nuvio://series/tt0944947")
        )
    }

    @Test
    fun parsesProviderImdbDetailDeepLink() {
        assertEquals(
            AppDeepLink.Meta(type = "series", id = "tt0944947"),
            DeepLinkParser.parse("nuvio://imdb/series/tt0944947")
        )
    }

    @Test
    fun parsesProviderTmdbDetailDeepLink() {
        assertEquals(
            AppDeepLink.Meta(type = "series", id = "tmdb:1399"),
            DeepLinkParser.parse("nuvio://tmdb/tv/1399")
        )
    }

    @Test
    fun doesNotTreatAuthLinkAsAddonInstall() {
        assertNull(DeepLinkParser.parse("nuvio://auth/trakt?code=abc"))
    }

    @Test
    fun doesNotTreatNonHostStremioLinkAsAddonInstall() {
        assertNull(DeepLinkParser.parse("stremio://detail/series/tt0944947"))
    }

    @Test
    fun parsesBareLiveTvDeepLink() {
        val parsed = DeepLinkParser.parse("nuvio://livetv")
        assertEquals(AppDeepLink.LiveTv(), parsed)
        assertEquals(false, (parsed as AppDeepLink.LiveTv).hasChannelTarget)
    }

    @Test
    fun parsesLiveTvChannelPathDeepLink() {
        assertEquals(
            AppDeepLink.LiveTv(channel = "VTV1 HD"),
            DeepLinkParser.parse("nuvio://livetv/channel/VTV1%20HD")
        )
        assertEquals(
            AppDeepLink.LiveTv(channel = "http://example.com/live.m3u8"),
            DeepLinkParser.parse("nuvio://livetv/channel/http%3A%2F%2Fexample.com%2Flive.m3u8")
        )
    }

    @Test
    fun parsesLiveTvQueryDeepLink() {
        val parsed = DeepLinkParser.parse(
            "nuvio://livetv?tvgId=vtv1.vn&name=VTV1%20HD&playlist=VN%20IPTV&fullscreen=false"
        )
        assertEquals(
            AppDeepLink.LiveTv(
                tvgId = "vtv1.vn",
                name = "VTV1 HD",
                playlist = "VN IPTV",
                fullscreen = false,
            ),
            parsed
        )
        assertEquals(true, (parsed as AppDeepLink.LiveTv).hasChannelTarget)
    }

    @Test
    fun rejectsMalformedLiveTvPaths() {
        assertNull(DeepLinkParser.parse("nuvio://livetv/invalid"))
        assertNull(DeepLinkParser.parse("nuvio://livetv/channel"))
    }
}
