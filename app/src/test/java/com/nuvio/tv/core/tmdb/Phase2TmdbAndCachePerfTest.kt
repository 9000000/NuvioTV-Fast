package com.nuvio.tv.core.tmdb

import com.nuvio.tv.data.remote.api.TmdbAggregateCastMember
import com.nuvio.tv.data.remote.api.TmdbAggregateCreditsResponse
import com.nuvio.tv.data.remote.api.TmdbAlternativeTitle
import com.nuvio.tv.data.remote.api.TmdbAlternativeTitlesResponse
import com.nuvio.tv.data.remote.api.TmdbApi
import com.nuvio.tv.data.remote.api.TmdbCastMember
import com.nuvio.tv.data.remote.api.TmdbCreditsResponse
import com.nuvio.tv.data.remote.api.TmdbDetailsResponse
import com.nuvio.tv.data.remote.api.TmdbExternalIdsResponse
import com.nuvio.tv.data.remote.api.TmdbImage
import com.nuvio.tv.data.remote.api.TmdbImagesResponse
import com.nuvio.tv.data.remote.api.TmdbMovieReleaseDatesResponse
import com.nuvio.tv.data.remote.api.TmdbMovieReleaseDateCountry
import com.nuvio.tv.data.remote.api.TmdbMovieReleaseDateItem
import com.nuvio.tv.data.remote.api.TmdbVideoResult
import com.nuvio.tv.data.remote.api.TmdbVideosResponse
import com.nuvio.tv.domain.model.ContentType
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.mockk
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test
import retrofit2.Response

@OptIn(ExperimentalCoroutinesApi::class)
class Phase2TmdbAndCachePerfTest {

    @Test
    fun fetchEnrichment_usesSingleAppendToResponseCallAndSkipsLegacyEndpoints() = runTest {
        val api = mockk<TmdbApi>()
        coEvery {
            api.getMovieDetailsEnriched(
                movieId = 550,
                apiKey = any(),
                language = any(),
                appendToResponse = any(),
                includeImageLanguage = any(),
                includeVideoLanguage = any()
            )
        } returns Response.success(
            TmdbDetailsResponse(
                id = 550,
                title = "Fight Club",
                overview = "Rule one",
                releaseDate = "1999-10-15",
                credits = TmdbCreditsResponse(
                    cast = listOf(TmdbCastMember(id = 1, name = "Brad Pitt", character = "Tyler Durden"))
                ),
                images = TmdbImagesResponse(
                    logos = listOf(TmdbImage(filePath = "/logo.png", iso6391 = "en"))
                ),
                releaseDates = TmdbMovieReleaseDatesResponse(
                    results = listOf(
                        TmdbMovieReleaseDateCountry(
                            iso31661 = "US",
                            releaseDates = listOf(TmdbMovieReleaseDateItem(certification = "R"))
                        )
                    )
                ),
                alternativeTitles = TmdbAlternativeTitlesResponse(
                    movieTitles = listOf(TmdbAlternativeTitle(title = "FC"))
                ),
                videos = TmdbVideosResponse(
                    id = 550,
                    results = listOf(
                        TmdbVideoResult(
                            key = "SUXWAEX2jlg",
                            site = "YouTube",
                            type = "Trailer",
                            official = true,
                            iso6391 = "en"
                        )
                    )
                ),
                externalIds = TmdbExternalIdsResponse(id = 550, imdbId = "tt0137523")
            )
        )

        val service = TmdbMetadataService(api)
        val result = service.fetchEnrichment(tmdbId = "550", contentType = ContentType.MOVIE, language = "en")

        assertNotNull(result)
        assertEquals("Fight Club", result?.localizedTitle)
        assertEquals("R", result?.ageRating)
        assertEquals("tt0137523", result?.imdbId)
        assertEquals(listOf("FC"), result?.alternativeTitles)
        assertEquals("SUXWAEX2jlg", result?.trailers?.firstOrNull()?.ytId)
        assertEquals("Brad Pitt", result?.castMembers?.firstOrNull()?.name)

        coVerify(exactly = 1) {
            api.getMovieDetailsEnriched(550, any(), any(), any(), any(), any())
        }
        coVerify(exactly = 0) { api.getMovieDetails(any(), any(), any()) }
        coVerify(exactly = 0) { api.getMovieCredits(any(), any(), any()) }
        coVerify(exactly = 0) { api.getMovieImages(any(), any(), any()) }
        coVerify(exactly = 0) { api.getMovieReleaseDates(any(), any()) }
        coVerify(exactly = 0) { api.getMovieAlternativeTitles(any(), any()) }
        coVerify(exactly = 0) { api.getMovieVideos(any(), any(), any()) }
    }

    @Test
    fun boundedMemoryCache_evictsLeastRecentlyUsedAndTrimsToHalf() {
        val cache = BoundedMemoryCache<String, Int>(maxEntries = 3)
        cache["a"] = 1
        cache["b"] = 2
        cache["c"] = 3
        // Touch "a" so "b" becomes LRU
        assertEquals(1, cache["a"])
        cache["d"] = 4

        assertEquals(3, cache.size)
        assertNull(cache["b"])
        assertEquals(1, cache["a"])
        assertEquals(3, cache["c"])
        assertEquals(4, cache["d"])

        cache.trimToHalf()
        assertEquals(1, cache.size)

        cache.clear()
        assertEquals(0, cache.size)
    }

    @Test
    fun fetchEnrichment_capsCastMembersTo100OnAppendToResponsePath() = runTest {
        val api = mockk<TmdbApi>()
        val largeCast = (1..150).map { index ->
            TmdbAggregateCastMember(
                id = index,
                name = "Actor $index",
                roles = emptyList()
            )
        }
        coEvery {
            api.getTvDetailsEnriched(
                tvId = 2734,
                apiKey = any(),
                language = any(),
                appendToResponse = any(),
                includeImageLanguage = any(),
                includeVideoLanguage = any()
            )
        } returns Response.success(
            TmdbDetailsResponse(
                id = 2734,
                name = "Long Running Show",
                aggregateCredits = TmdbAggregateCreditsResponse(cast = largeCast)
            )
        )

        val service = TmdbMetadataService(api)
        val result = service.fetchEnrichment(tmdbId = "2734", contentType = ContentType.SERIES, language = "en")

        assertNotNull(result)
        assertEquals(100, result?.castMembers?.size)
        assertEquals("Actor 1", result?.castMembers?.firstOrNull()?.name)
        assertEquals("Actor 100", result?.castMembers?.lastOrNull()?.name)
    }
}
