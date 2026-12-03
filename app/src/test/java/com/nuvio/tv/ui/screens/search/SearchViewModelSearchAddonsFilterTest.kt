package com.nuvio.tv.ui.screens.search

import android.content.Context
import com.nuvio.tv.R
import com.nuvio.tv.core.network.NetworkResult
import com.nuvio.tv.data.local.DiscoverSelectionDataStore
import com.nuvio.tv.data.local.LayoutPreferenceDataStore
import com.nuvio.tv.data.local.SearchFilterSettings
import com.nuvio.tv.data.local.SearchHistoryDataStore
import com.nuvio.tv.data.local.SearchSettingsDataStore
import com.nuvio.tv.data.local.WatchedSeriesStateHolder
import com.nuvio.tv.data.mediaserver.ServerCatalog
import com.nuvio.tv.domain.model.Addon
import com.nuvio.tv.domain.model.CatalogDescriptor
import com.nuvio.tv.domain.model.CatalogExtra
import com.nuvio.tv.domain.model.CatalogRow
import com.nuvio.tv.domain.model.ContentType
import com.nuvio.tv.domain.model.DiscoverLocation
import com.nuvio.tv.domain.model.MetaPreview
import com.nuvio.tv.domain.model.PosterShape
import com.nuvio.tv.domain.repository.AddonRepository
import com.nuvio.tv.domain.repository.CatalogRepository
import com.nuvio.tv.domain.repository.WatchProgressRepository
import com.nuvio.tv.ui.components.posteroptions.PosterOptionsController
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.every
import io.mockk.mockk
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class SearchViewModelSearchAddonsFilterTest {

    private val mainDispatcher = StandardTestDispatcher()
    private lateinit var filterSettingsFlow: MutableStateFlow<SearchFilterSettings>
    private lateinit var searchSettingsDataStore: SearchSettingsDataStore

    @Before
    fun setUp() {
        Dispatchers.setMain(mainDispatcher)
        filterSettingsFlow = MutableStateFlow(SearchFilterSettings())
        searchSettingsDataStore = mockk {
            every { searchFilterSettings } returns filterSettingsFlow
            every { disabledSearchAddonUrls } returns filterSettingsFlow.map { it.disabledAddonUrls }
            every { disabledSearchCatalogKeys } returns filterSettingsFlow.map { it.disabledCatalogKeys }
            every { isAddonSearchEnabled(any(), any()) } answers {
                val url = SearchSettingsDataStore.normalizeAddonUrlKey(firstArg())
                val disabled = secondArg<Set<String>>()
                url.isEmpty() || url !in disabled
            }
            every { isCatalogSearchEnabled(any(), any(), any(), any(), any()) } answers {
                val baseUrl = firstArg<String>()
                val type = secondArg<String>()
                val catalogId = thirdArg<String>()
                val settings = arg<SearchFilterSettings>(3)
                val addonId = arg<String>(4)
                val addonKey = SearchSettingsDataStore.normalizeAddonUrlKey(baseUrl)
                val catalogKey = SearchSettingsDataStore.catalogPreferenceKey(baseUrl, type, catalogId, addonId)
                (addonKey.isEmpty() || addonKey !in settings.disabledAddonUrls) &&
                    catalogKey !in settings.disabledCatalogKeys
            }
            coEvery { setAddonSearchEnabled(any(), any(), any()) } answers {
                val url = SearchSettingsDataStore.normalizeAddonUrlKey(firstArg())
                val enabled = secondArg<Boolean>()
                val clearCatalogs = thirdArg<Collection<String>>().toSet()
                filterSettingsFlow.update { current ->
                    current.copy(
                        disabledAddonUrls = if (enabled) current.disabledAddonUrls - url else current.disabledAddonUrls + url,
                        disabledCatalogKeys = if (enabled) current.disabledCatalogKeys - clearCatalogs else current.disabledCatalogKeys
                    )
                }
            }
            coEvery { setCatalogSearchEnabled(any(), any(), any(), any(), any()) } answers {
                val baseUrl = firstArg<String>()
                val type = secondArg<String>()
                val catalogId = thirdArg<String>()
                val enabled = arg<Boolean>(3)
                val addonId = arg<String>(4)
                val catalogKey = SearchSettingsDataStore.catalogPreferenceKey(baseUrl, type, catalogId, addonId)
                filterSettingsFlow.update { current ->
                    current.copy(
                        disabledCatalogKeys = if (enabled) current.disabledCatalogKeys - catalogKey else current.disabledCatalogKeys + catalogKey
                    )
                }
            }
        }
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    @Test
    fun `disabling an addon excludes it from keyword search without disabling it in AddonRepository or Discover`() = runTest {
        val addonA = searchableAndDiscoverAddon(
            id = "addon-a",
            name = "Addon A",
            baseUrl = "https://addon-a.test",
            searchCatalogId = "search_a",
            discoverCatalogId = "popular_a"
        )
        val addonB = searchableAndDiscoverAddon(
            id = "addon-b",
            name = "Addon B",
            baseUrl = "https://addon-b.test",
            searchCatalogId = "search_b",
            discoverCatalogId = "popular_b"
        )
        val addonRepository = mockk<AddonRepository>(relaxed = true)
        every { addonRepository.getInstalledAddons() } returns flowOf(listOf(addonA, addonB))
        val catalogRepository = RecordingCatalogRepository()

        searchSettingsDataStore.setAddonSearchEnabled(addonA.baseUrl, enabled = false)
        val viewModel = newViewModel(
            addonRepository = addonRepository,
            catalogRepository = catalogRepository,
            discoverLocation = DiscoverLocation.IN_SEARCH
        )
        viewModel.ensureDiscoverLoaded()
        advanceUntilIdle()

        // Discover must remain unaffected even though addonA is disabled for keyword search.
        assertEquals(
            listOf("addon-a", "addon-b"),
            viewModel.uiState.value.discoverCatalogs.map { it.addonId }.distinct()
        )

        catalogRepository.requestedCatalogs.clear()
        viewModel.onEvent(SearchEvent.QueryChanged("batman"))
        viewModel.onEvent(SearchEvent.SubmitSearch)
        advanceUntilIdle()

        assertEquals(listOf("addon-b:search_b"), catalogRepository.requestedCatalogs)
        assertEquals(listOf("addon-b"), viewModel.uiState.value.catalogRows.map { it.addonId })
        coVerify(exactly = 0) { addonRepository.setAddonEnabled(any(), any()) }
    }

    @Test
    fun `disabling a single search catalog inside a multi-catalog addon filters only that catalog and leaves Discover intact`() = runTest {
        val multiCatalogAddon = Addon(
            id = "cinemeta",
            name = "Cinemeta",
            version = "1.0.0",
            description = null,
            logo = null,
            baseUrl = "https://cinemeta.test",
            catalogs = listOf(
                CatalogDescriptor(
                    type = ContentType.MOVIE,
                    id = "search_movies",
                    name = "Movies Search",
                    extra = listOf(CatalogExtra(name = "search"))
                ),
                CatalogDescriptor(
                    type = ContentType.SERIES,
                    id = "search_series",
                    name = "Series Search",
                    extra = listOf(CatalogExtra(name = "search"))
                ),
                CatalogDescriptor(
                    type = ContentType.SERIES,
                    id = "popular_series",
                    name = "Popular Series",
                    extra = listOf(CatalogExtra(name = "skip"))
                )
            ),
            types = listOf(ContentType.MOVIE, ContentType.SERIES),
            resources = emptyList()
        )
        val addonRepository = mockk<AddonRepository>(relaxed = true)
        every { addonRepository.getInstalledAddons() } returns flowOf(listOf(multiCatalogAddon))
        val catalogRepository = RecordingCatalogRepository()

        searchSettingsDataStore.setCatalogSearchEnabled(
            addonBaseUrl = multiCatalogAddon.baseUrl,
            catalogType = "series",
            catalogId = "search_series",
            enabled = false
        )
        val viewModel = newViewModel(
            addonRepository = addonRepository,
            catalogRepository = catalogRepository,
            discoverLocation = DiscoverLocation.IN_SEARCH
        )
        viewModel.ensureDiscoverLoaded()
        advanceUntilIdle()

        // Discover must remain untouched (still includes search_series even though search-disabled).
        assertEquals(
            listOf("search_movies", "search_series", "popular_series"),
            viewModel.uiState.value.discoverCatalogs.map { it.catalogId }
        )

        catalogRepository.requestedCatalogs.clear()
        viewModel.onEvent(SearchEvent.QueryChanged("batman"))
        viewModel.onEvent(SearchEvent.SubmitSearch)
        advanceUntilIdle()

        assertEquals(listOf("cinemeta:search_movies"), catalogRepository.requestedCatalogs)
        assertEquals(listOf("search_movies"), viewModel.uiState.value.catalogRows.map { it.catalogId })

        // Re-enabling the series search catalog triggers an automatic refresh for the active query.
        catalogRepository.requestedCatalogs.clear()
        searchSettingsDataStore.setCatalogSearchEnabled(
            addonBaseUrl = multiCatalogAddon.baseUrl,
            catalogType = "series",
            catalogId = "search_series",
            enabled = true
        )
        advanceUntilIdle()

        assertEquals(
            listOf("cinemeta:search_movies", "cinemeta:search_series"),
            catalogRepository.requestedCatalogs
        )
        assertEquals(
            listOf("search_movies", "search_series"),
            viewModel.uiState.value.catalogRows.map { it.catalogId }
        )
    }

    @Test
    fun `changing disabled search addons automatically re-queries active submitted search`() = runTest {
        val addonA = searchableAndDiscoverAddon(
            id = "addon-a",
            name = "Addon A",
            baseUrl = "https://addon-a.test",
            searchCatalogId = "search_a",
            discoverCatalogId = "popular_a"
        )
        val addonB = searchableAndDiscoverAddon(
            id = "addon-b",
            name = "Addon B",
            baseUrl = "https://addon-b.test",
            searchCatalogId = "search_b",
            discoverCatalogId = "popular_b"
        )
        val addonRepository = mockk<AddonRepository>(relaxed = true)
        every { addonRepository.getInstalledAddons() } returns flowOf(listOf(addonA, addonB))
        val catalogRepository = RecordingCatalogRepository()

        val viewModel = newViewModel(
            addonRepository = addonRepository,
            catalogRepository = catalogRepository
        )
        advanceUntilIdle()

        viewModel.onEvent(SearchEvent.QueryChanged("batman"))
        viewModel.onEvent(SearchEvent.SubmitSearch)
        advanceUntilIdle()
        assertEquals(listOf("addon-a", "addon-b"), viewModel.uiState.value.catalogRows.map { it.addonId })

        catalogRepository.requestedCatalogs.clear()
        searchSettingsDataStore.setAddonSearchEnabled(addonA.baseUrl, enabled = false)
        advanceUntilIdle()

        assertEquals(listOf("addon-b:search_b"), catalogRepository.requestedCatalogs)
        assertEquals(listOf("addon-b"), viewModel.uiState.value.catalogRows.map { it.addonId })
        assertEquals(null, viewModel.uiState.value.error)

        catalogRepository.requestedCatalogs.clear()
        searchSettingsDataStore.setAddonSearchEnabled(addonA.baseUrl, enabled = true)
        advanceUntilIdle()

        assertEquals(
            listOf("addon-a:search_a", "addon-b:search_b"),
            catalogRepository.requestedCatalogs
        )
        assertEquals(listOf("addon-a", "addon-b"), viewModel.uiState.value.catalogRows.map { it.addonId })
    }

    @Test
    fun `suggestions use first enabled searchable addon when first addon is search-disabled`() = runTest {
        val addonA = searchableAndDiscoverAddon(
            id = "addon-a",
            name = "Addon A",
            baseUrl = "https://addon-a.test",
            searchCatalogId = "search_a",
            discoverCatalogId = "popular_a"
        )
        val addonB = searchableAndDiscoverAddon(
            id = "addon-b",
            name = "Addon B",
            baseUrl = "https://addon-b.test",
            searchCatalogId = "search_b",
            discoverCatalogId = "popular_b"
        )
        val addonRepository = mockk<AddonRepository>(relaxed = true)
        every { addonRepository.getInstalledAddons() } returns flowOf(listOf(addonA, addonB))
        val catalogRepository = RecordingCatalogRepository(
            titlesByAddon = mapOf(
                "addon-a" to listOf("Alpha Excluded"),
                "addon-b" to listOf("Aladdin")
            )
        )

        searchSettingsDataStore.setAddonSearchEnabled(addonA.baseUrl, enabled = false)
        val viewModel = newViewModel(
            addonRepository = addonRepository,
            catalogRepository = catalogRepository
        )
        advanceUntilIdle()

        viewModel.onEvent(SearchEvent.QueryChanged("al"))
        advanceUntilIdle()

        assertTrue(catalogRepository.requestedCatalogs.all { it.startsWith("addon-b:") })
        assertEquals(listOf("Aladdin"), viewModel.uiState.value.suggestions)
    }

    @Test
    fun `disabling all searchable catalogs individually surfaces dedicated error without sending queries`() = runTest {
        val addonA = searchableAndDiscoverAddon(
            id = "addon-a",
            name = "Addon A",
            baseUrl = "https://addon-a.test",
            searchCatalogId = "search_a",
            discoverCatalogId = "popular_a"
        )
        val addonRepository = mockk<AddonRepository>(relaxed = true)
        every { addonRepository.getInstalledAddons() } returns flowOf(listOf(addonA))
        val catalogRepository = RecordingCatalogRepository()

        searchSettingsDataStore.setCatalogSearchEnabled(
            addonBaseUrl = addonA.baseUrl,
            catalogType = "movie",
            catalogId = "search_a",
            enabled = false
        )
        val viewModel = newViewModel(
            addonRepository = addonRepository,
            catalogRepository = catalogRepository
        )
        advanceUntilIdle()

        viewModel.onEvent(SearchEvent.QueryChanged("batman"))
        viewModel.onEvent(SearchEvent.SubmitSearch)
        advanceUntilIdle()

        assertEquals(emptyList<String>(), catalogRepository.requestedCatalogs)
        assertTrue(viewModel.uiState.value.catalogRows.isEmpty())
        assertEquals("all_search_addons_disabled", viewModel.uiState.value.error)
    }

    private fun newViewModel(
        addonRepository: AddonRepository,
        catalogRepository: CatalogRepository,
        discoverLocation: DiscoverLocation = DiscoverLocation.OFF,
        serverSearchAddons: List<Addon> = emptyList()
    ): SearchViewModel {
        val layoutPreferences = mockk<LayoutPreferenceDataStore>()
        every { layoutPreferences.discoverLocation } returns flowOf(discoverLocation)
        every { layoutPreferences.posterCardWidthDp } returns flowOf(126)
        every { layoutPreferences.posterLabelsEnabled } returns flowOf(true)
        every { layoutPreferences.catalogAddonNameEnabled } returns flowOf(true)
        every { layoutPreferences.posterCardHeightDp } returns flowOf(189)
        every { layoutPreferences.posterCardCornerRadiusDp } returns flowOf(12)
        every { layoutPreferences.catalogTypeSuffixEnabled } returns flowOf(true)
        every { layoutPreferences.hideUnreleasedContent } returns flowOf(false)

        val discoverSelection = mockk<DiscoverSelectionDataStore>(relaxed = true)
        coEvery { discoverSelection.getSelectedCatalogKey() } returns null

        val history = mockk<SearchHistoryDataStore>(relaxed = true)
        every { history.recentSearches } returns flowOf(emptyList())

        val watchProgress = mockk<WatchProgressRepository>()
        every { watchProgress.observeWatchedMovieIds() } returns flowOf(emptySet())

        val watchedSeries = mockk<WatchedSeriesStateHolder>()
        every { watchedSeries.fullyWatchedSeriesIds } returns MutableStateFlow(emptySet())

        val serverCatalog = mockk<ServerCatalog> {
            every { searchAddons } returns flowOf(serverSearchAddons)
        }

        val appContext = mockk<Context>(relaxed = true) {
            every { getString(R.string.search_error_no_catalogs) } returns "no_searchable_catalogs"
            every { getString(R.string.search_error_all_addons_disabled) } returns "all_search_addons_disabled"
        }

        return SearchViewModel(
            addonRepository = addonRepository,
            catalogRepository = catalogRepository,
            metaRepository = mockk(relaxed = true),
            discoverSelectionDataStore = discoverSelection,
            layoutPreferenceDataStore = layoutPreferences,
            searchHistoryDataStore = history,
            searchSettingsDataStore = searchSettingsDataStore,
            watchProgressRepository = watchProgress,
            watchedSeriesStateHolder = watchedSeries,
            posterOptions = mockk<PosterOptionsController>(relaxed = true),
            serverCatalog = serverCatalog,
            context = appContext
        )
    }

    private class RecordingCatalogRepository(
        private val titlesByAddon: Map<String, List<String>> = emptyMap()
    ) : CatalogRepository {
        val requestedCatalogs = mutableListOf<String>()

        override fun getCatalog(
            addonBaseUrl: String,
            addonId: String,
            addonName: String,
            catalogId: String,
            catalogName: String,
            type: String,
            skip: Int,
            skipStep: Int,
            extraArgs: Map<String, String>,
            supportsSkip: Boolean,
            posterScreen: com.nuvio.tv.core.poster.CustomPosterScreen
        ): Flow<NetworkResult<CatalogRow>> = flow {
            requestedCatalogs += "$addonId:$catalogId"
            emit(NetworkResult.Loading)
            val titles = titlesByAddon[addonId] ?: listOf("${extraArgs["search"].orEmpty().ifBlank { catalogId }} Hit")
            val items = titles.mapIndexed { index, title ->
                MetaPreview(
                    id = "${addonId}_$index",
                    type = ContentType.MOVIE,
                    name = title,
                    poster = null,
                    posterShape = PosterShape.POSTER,
                    background = null,
                    logo = null,
                    description = null,
                    releaseInfo = null,
                    imdbRating = null,
                    genres = emptyList()
                )
            }
            emit(
                NetworkResult.Success(
                    CatalogRow(
                        addonId = addonId,
                        addonName = addonName,
                        addonBaseUrl = addonBaseUrl,
                        catalogId = catalogId,
                        catalogName = catalogName,
                        type = ContentType.fromString(type),
                        rawType = type,
                        items = items
                    )
                )
            )
        }
    }

    private fun searchableAndDiscoverAddon(
        id: String,
        name: String,
        baseUrl: String,
        searchCatalogId: String,
        discoverCatalogId: String
    ): Addon = Addon(
        id = id,
        name = name,
        version = "1.0.0",
        description = null,
        logo = null,
        baseUrl = baseUrl,
        catalogs = listOf(
            CatalogDescriptor(
                type = ContentType.MOVIE,
                id = searchCatalogId,
                name = "$name Search",
                extra = listOf(CatalogExtra(name = "search", isRequired = false))
            ),
            CatalogDescriptor(
                type = ContentType.MOVIE,
                id = discoverCatalogId,
                name = "$name Popular",
                extra = listOf(CatalogExtra(name = "skip", isRequired = false))
            )
        ),
        types = listOf(ContentType.MOVIE),
        resources = emptyList()
    )
}
