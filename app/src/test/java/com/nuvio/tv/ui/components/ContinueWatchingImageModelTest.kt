package com.nuvio.tv.ui.components

import com.nuvio.tv.core.poster.CustomPosterScreen
import com.nuvio.tv.core.poster.withHomeLandscapePosters
import com.nuvio.tv.domain.model.CatalogRow
import com.nuvio.tv.domain.model.ContentType
import com.nuvio.tv.domain.model.ContinueWatchingCardStyle
import com.nuvio.tv.domain.model.MetaPreview
import com.nuvio.tv.domain.model.PosterShape
import com.nuvio.tv.domain.model.WatchProgress
import com.nuvio.tv.ui.screens.home.ContinueWatchingItem
import com.nuvio.tv.ui.screens.home.NextUpInfo
import com.nuvio.tv.ui.screens.home.logoUrl
import com.nuvio.tv.ui.screens.home.resolveExpandedBackdropArtwork
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

class ContinueWatchingImageModelTest {

    @Before
    fun clearBrokenUrls() {
        brokenImageUrls.clear()
    }

    private fun inProgress(
        poster: String? = null,
        backdrop: String? = null,
        thumbnail: String? = null
    ) = ContinueWatchingItem.InProgress(
        progress = WatchProgress(
            contentId = "tt123",
            contentType = "series",
            name = "Show",
            poster = poster,
            backdrop = backdrop,
            logo = null,
            videoId = "tt123:1:1",
            season = 1,
            episode = 1,
            episodeTitle = "Pilot",
            position = 60_000L,
            duration = 600_000L,
            lastWatched = 100L
        ),
        episodeThumbnail = thumbnail
    )

    private fun nextUp(
        poster: String? = null,
        backdrop: String? = null,
        thumbnail: String? = null,
        hasAired: Boolean = true
    ) = ContinueWatchingItem.NextUp(
        info = NextUpInfo(
            contentId = "tt123",
            contentType = "series",
            name = "Show",
            poster = poster,
            backdrop = backdrop,
            logo = null,
            videoId = "tt123:1:2",
            season = 1,
            episode = 2,
            episodeTitle = "Next",
            thumbnail = thumbnail,
            hasAired = hasAired,
            lastWatched = 100L,
            sortTimestamp = 100L
        )
    )

    @Test
    fun `poster style does not fall back to the episode thumbnail before artwork hydrates`() {
        val item = inProgress(poster = null, backdrop = null, thumbnail = "thumb.jpg")

        assertNull(
            continueWatchingImageModel(item, useEpisodeThumbnails = false, preferPosterArtwork = true)
        )
    }

    @Test
    fun `poster style does not fall back to the thumbnail when the poster url is broken`() {
        brokenImageUrls.add("poster.jpg")
        val item = inProgress(poster = "poster.jpg", backdrop = null, thumbnail = "thumb.jpg")

        assertNull(
            continueWatchingImageModel(item, useEpisodeThumbnails = false, preferPosterArtwork = true)
        )
    }

    @Test
    fun `landscape style with thumbnails off does not fall back to the thumbnail`() {
        val item = inProgress(poster = null, backdrop = null, thumbnail = "thumb.jpg")

        assertNull(
            continueWatchingImageModel(item, useEpisodeThumbnails = false, preferPosterArtwork = false)
        )
    }

    @Test
    fun `next up with thumbnails off does not fall back to the thumbnail`() {
        val item = nextUp(poster = null, backdrop = null, thumbnail = "thumb.jpg")

        assertNull(
            continueWatchingImageModel(item, useEpisodeThumbnails = false, preferPosterArtwork = false)
        )
    }

    @Test
    fun `unaired next up with thumbnails off does not fall back to the thumbnail`() {
        val item = nextUp(poster = null, backdrop = null, thumbnail = "thumb.jpg", hasAired = false)

        assertNull(
            continueWatchingImageModel(item, useEpisodeThumbnails = false, preferPosterArtwork = false)
        )
    }

    @Test
    fun `poster style still prefers poster then backdrop`() {
        val withPoster = inProgress(poster = "poster.jpg", backdrop = "backdrop.jpg", thumbnail = "thumb.jpg")
        assertEquals(
            "poster.jpg",
            continueWatchingImageModel(withPoster, useEpisodeThumbnails = false, preferPosterArtwork = true)
        )

        val backdropOnly = inProgress(poster = null, backdrop = "backdrop.jpg", thumbnail = "thumb.jpg")
        assertEquals(
            "backdrop.jpg",
            continueWatchingImageModel(backdropOnly, useEpisodeThumbnails = false, preferPosterArtwork = true)
        )
    }

    @Test
    fun `thumbnails on still outrank poster art`() {
        val item = inProgress(poster = "poster.jpg", backdrop = "backdrop.jpg", thumbnail = "thumb.jpg")

        assertEquals(
            "thumb.jpg",
            continueWatchingImageModel(item, useEpisodeThumbnails = true, preferPosterArtwork = true)
        )
    }

    @Test
    fun `landscape style with thumbnails on still prefers the thumbnail`() {
        val item = inProgress(poster = "poster.jpg", backdrop = "backdrop.jpg", thumbnail = "thumb.jpg")

        assertEquals(
            "thumb.jpg",
            continueWatchingImageModel(item, useEpisodeThumbnails = true, preferPosterArtwork = false)
        )
    }

    @Test
    fun `unaired next up with thumbnails on keeps the thumbnail as a last resort`() {
        val item = nextUp(poster = null, backdrop = null, thumbnail = "thumb.jpg", hasAired = false)

        assertEquals(
            "thumb.jpg",
            continueWatchingImageModel(item, useEpisodeThumbnails = true, preferPosterArtwork = false)
        )
    }

    @Test
    fun `poster style disables episode thumbnails regardless of the setting`() {
        assertFalse(
            continueWatchingUsesEpisodeThumbnails(ContinueWatchingCardStyle.POSTER, useEpisodeThumbnails = true)
        )
        assertTrue(
            continueWatchingUsesEpisodeThumbnails(ContinueWatchingCardStyle.CARD, useEpisodeThumbnails = true)
        )
        assertTrue(
            continueWatchingUsesEpisodeThumbnails(ContinueWatchingCardStyle.WIDE, useEpisodeThumbnails = true)
        )
    }

    @Test
    fun `poster cards never blur because the thumbnail is never resolved`() {
        val item = nextUp(poster = null, backdrop = null, thumbnail = "thumb.jpg")
        val gated = continueWatchingUsesEpisodeThumbnails(
            ContinueWatchingCardStyle.POSTER,
            useEpisodeThumbnails = true
        )

        assertFalse(
            continueWatchingShouldBlur(
                item = item,
                blurUnwatchedEpisodes = true,
                useEpisodeThumbnails = gated,
                preferPosterArtwork = true
            )
        )
    }

    @Test
    fun `in progress episode thumbnails remain blurred until watched`() {
        val item = inProgress(poster = "poster.jpg", backdrop = "backdrop.jpg", thumbnail = "thumb.jpg")

        assertTrue(
            continueWatchingShouldBlur(
                item = item,
                blurUnwatchedEpisodes = true,
                useEpisodeThumbnails = true,
                preferPosterArtwork = false
            )
        )
    }

    @Test
    fun `completed in progress episodes are not blurred`() {
        val item = inProgress(thumbnail = "thumb.jpg").let { inProgress ->
            inProgress.copy(
                progress = inProgress.progress.copy(
                    position = 540_000L,
                    duration = 600_000L
                )
            )
        }

        assertFalse(
            continueWatchingShouldBlur(
                item = item,
                blurUnwatchedEpisodes = true,
                useEpisodeThumbnails = true,
                preferPosterArtwork = false
            )
        )
    }

    @Test
    fun `fallback artwork is not blurred when the episode thumbnail is unavailable`() {
        val item = nextUp(poster = "poster.jpg", backdrop = "backdrop.jpg", thumbnail = null)

        assertFalse(
            continueWatchingShouldBlur(
                item = item,
                blurUnwatchedEpisodes = true,
                useEpisodeThumbnails = true,
                preferPosterArtwork = false
            )
        )
    }

    @Test
    fun `series artwork given as the episode thumbnail is not blurred`() {
        val sameAsBackdrop = nextUp(poster = "poster.jpg", backdrop = "backdrop.jpg", thumbnail = "backdrop.jpg", hasAired = false)
        val sameAsPoster = nextUp(poster = "poster.jpg", backdrop = null, thumbnail = "poster.jpg")

        assertFalse(
            continueWatchingShouldBlur(
                item = sameAsBackdrop,
                blurUnwatchedEpisodes = true,
                useEpisodeThumbnails = true,
                preferPosterArtwork = false
            )
        )
        assertFalse(
            continueWatchingShouldBlur(
                item = sameAsPoster,
                blurUnwatchedEpisodes = true,
                useEpisodeThumbnails = true,
                preferPosterArtwork = false
            )
        )
    }

    @Test
    fun `broken image url expires after ttl so transient failures retry`() {
        val set = ExpiringUrlSet(ttlMs = 30L)
        assertTrue(set.add("https://img.example/poster.jpg"))
        assertTrue("https://img.example/poster.jpg" in set)
        Thread.sleep(45L)
        assertFalse("https://img.example/poster.jpg" in set)
        assertEquals(0, set.size)
    }

    @Test
    fun `expanded continue watching artwork prefers custom landscape poster over backdrop and ignores episode thumbnail`() {
        val item = inProgress(
            poster = "poster.jpg",
            backdrop = "backdrop.jpg",
            thumbnail = "thumb.jpg"
        ).copy(
            progress = inProgress().progress.copy(
                poster = "poster.jpg",
                backdrop = "backdrop.jpg",
                logo = "logo.png"
            ),
            customLandscapePoster = "custom-landscape.jpg",
            originalPoster = "raw-poster.jpg"
        )

        val resolved = item.resolveExpandedBackdropArtwork(alwaysShowLandscapeClearlogo = false)

        assertEquals("custom-landscape.jpg", resolved.imageUrl)
        assertEquals("backdrop.jpg", resolved.fallbackUrl)
        assertEquals("logo.png", item.logoUrl)
        assertTrue(resolved.usesLandscapePosterArt)
        assertFalse(resolved.showOverlay)
    }

    @Test
    fun `expanded continue watching artwork uses backdrop when override is on or no custom landscape`() {
        val itemWithCustom = nextUp(
            poster = "poster.jpg",
            backdrop = "backdrop.jpg",
            thumbnail = "thumb.jpg"
        ).copy(
            info = nextUp().info.copy(
                poster = "poster.jpg",
                backdrop = "backdrop.jpg",
                logo = "logo.png",
                thumbnail = "thumb.jpg"
            ),
            customLandscapePoster = "custom-landscape.jpg"
        )

        val overrideOn = itemWithCustom.resolveExpandedBackdropArtwork(alwaysShowLandscapeClearlogo = true)
        assertEquals("backdrop.jpg", overrideOn.imageUrl)
        assertEquals("poster.jpg", overrideOn.fallbackUrl)
        assertEquals("logo.png", itemWithCustom.logoUrl)
        assertFalse(overrideOn.usesLandscapePosterArt)

        val withoutCustom = itemWithCustom.copy(customLandscapePoster = null)
            .resolveExpandedBackdropArtwork(alwaysShowLandscapeClearlogo = false)
        assertEquals("backdrop.jpg", withoutCustom.imageUrl)
    }

    @Test
    fun `expanded continue watching artwork falls back to poster and skips broken urls without ever using episode thumbnail`() {
        brokenImageUrls.add("backdrop.jpg")
        val inProgressItem = inProgress(
            poster = "poster.jpg",
            backdrop = "backdrop.jpg",
            thumbnail = "thumb.jpg"
        )
        val inProgressResolved = inProgressItem.resolveExpandedBackdropArtwork(
            alwaysShowLandscapeClearlogo = false,
            brokenUrls = brokenImageUrls
        )
        assertEquals("poster.jpg", inProgressResolved.imageUrl)

        val thumbnailOnlyUpcoming = nextUp(
            poster = null,
            backdrop = null,
            thumbnail = "thumb.jpg",
            hasAired = false
        )
        val upcomingResolved = thumbnailOnlyUpcoming.resolveExpandedBackdropArtwork(
            alwaysShowLandscapeClearlogo = false
        )
        assertNull(upcomingResolved.imageUrl)
    }

    @Test
    fun `continue watching inherits addon and catalog landscapePoster and falls back to home custom poster pattern`() {
        val cwItem = inProgress(
            poster = "poster.jpg",
            backdrop = "tmdb-backdrop.jpg",
            thumbnail = "thumb.jpg"
        ).copy(
            progress = inProgress().progress.copy(
                contentId = "tt123456",
                poster = "poster.jpg",
                backdrop = "tmdb-backdrop.jpg",
                logo = "clearlogo.png"
            )
        )
        val catalogRow = CatalogRow(
            addonId = "addon1",
            addonName = "Addon",
            addonBaseUrl = "https://addon.example",
            catalogId = "cat1",
            catalogName = "Trending",
            type = ContentType.MOVIE,
            items = listOf(
                MetaPreview(
                    id = "tmdb:999",
                    imdbId = "tt123456",
                    type = ContentType.MOVIE,
                    name = "Ramayana",
                    poster = "poster.jpg",
                    posterShape = PosterShape.POSTER,
                    background = "tmdb-backdrop.jpg",
                    logo = "clearlogo.png",
                    description = null,
                    releaseInfo = "2026",
                    imdbRating = null,
                    genres = emptyList(),
                    landscapePoster = "https://addon.example/ramayana-landscape-title.jpg"
                )
            )
        )

        val enriched = listOf(cwItem).withHomeLandscapePosters(
            catalogRows = listOf(catalogRow),
            customPosterPattern = "",
            enabledScreens = CustomPosterScreen.ALL
        ).single()

        val resolved = enriched.resolveExpandedBackdropArtwork(alwaysShowLandscapeClearlogo = false)
        assertEquals("https://addon.example/ramayana-landscape-title.jpg", resolved.imageUrl)
        assertEquals("tmdb-backdrop.jpg", resolved.fallbackUrl)
        assertTrue(resolved.usesLandscapePosterArt)
        assertFalse(resolved.showOverlay)

        // When only HOME screen is enabled for custom posters, CW inherits the HOME {shape}=landscape URL.
        val fromHomePattern = listOf(cwItem).withHomeLandscapePosters(
            catalogRows = emptyList(),
            customPosterPattern = "https://posters.example/{shape}/{imdb_id}.jpg",
            enabledScreens = setOf(CustomPosterScreen.HOME)
        ).single()
        val resolvedFromHome = fromHomePattern.resolveExpandedBackdropArtwork(alwaysShowLandscapeClearlogo = false)
        assertEquals("https://posters.example/landscape/tt123456.jpg", resolvedFromHome.imageUrl)
        assertTrue(resolvedFromHome.usesLandscapePosterArt)
    }
}
