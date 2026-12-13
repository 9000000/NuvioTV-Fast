package com.nuvio.tv.ui.screens.settings

import com.nuvio.tv.data.local.SearchFilterSettings
import com.nuvio.tv.data.local.SearchSettingsDataStore
import com.nuvio.tv.data.mediaserver.ServerCatalog
import com.nuvio.tv.domain.model.Addon
import com.nuvio.tv.domain.model.CatalogDescriptor
import com.nuvio.tv.domain.model.CatalogExtra
import com.nuvio.tv.domain.model.ContentType
import com.nuvio.tv.domain.repository.AddonRepository
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.every
import io.mockk.mockk
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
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
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class SearchSettingsViewModelTest {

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
                val key = SearchSettingsDataStore.normalizeAddonUrlKey(firstArg())
                val disabled = secondArg<Set<String>>()
                key.isEmpty() || key !in disabled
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
                val key = SearchSettingsDataStore.normalizeAddonUrlKey(firstArg())
                val enabled = secondArg<Boolean>()
                val clearCatalogs = thirdArg<Collection<String>>().toSet()
                filterSettingsFlow.update { current ->
                    current.copy(
                        disabledAddonUrls = if (enabled) current.disabledAddonUrls - key else current.disabledAddonUrls + key,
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
            coEvery { enableSingleCatalog(any(), any(), any()) } answers {
                val addonKey = SearchSettingsDataStore.normalizeAddonUrlKey(firstArg())
                val enabledCatalogKey = secondArg<String>()
                val siblingKeys = thirdArg<Collection<String>>().toSet()
                filterSettingsFlow.update { current ->
                    current.copy(
                        disabledAddonUrls = current.disabledAddonUrls - addonKey,
                        disabledCatalogKeys = (current.disabledCatalogKeys + (siblingKeys - enabledCatalogKey)) - enabledCatalogKey
                    )
                }
            }
            coEvery { setAllSearchEnabled(any(), any(), any()) } answers {
                val addonKeys = firstArg<Collection<String>>()
                    .map(SearchSettingsDataStore::normalizeAddonUrlKey)
                    .filter { it.isNotEmpty() }
                    .toSet()
                val catalogKeys = secondArg<Collection<String>>().toSet()
                val enabled = thirdArg<Boolean>()
                filterSettingsFlow.update { current ->
                    current.copy(
                        disabledAddonUrls = if (enabled) current.disabledAddonUrls - addonKeys else current.disabledAddonUrls + addonKeys,
                        disabledCatalogKeys = if (enabled) current.disabledCatalogKeys - catalogKeys else current.disabledCatalogKeys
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
    fun `exposes only enabled searchable addons with individual catalogs defaulting on`() = runTest {
        val searchableAddon = addon(
            id = "cinemeta",
            name = "Cinemeta",
            baseUrl = "https://v3-cinemeta.strem.io",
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
                    type = ContentType.MOVIE,
                    id = "top_movies",
                    name = "Popular",
                    extra = listOf(CatalogExtra(name = "skip"))
                )
            )
        )
        val nonSearchableAddon = addon(
            id = "catalog-only",
            name = "Catalog Only",
            baseUrl = "https://catalog-only.test",
            catalogs = listOf(
                CatalogDescriptor(
                    type = ContentType.MOVIE,
                    id = "popular",
                    name = "Popular",
                    extra = listOf(CatalogExtra(name = "skip"))
                )
            )
        )
        val disabledGloballyAddon = addon(
            id = "globally-disabled",
            name = "Disabled Globally",
            baseUrl = "https://disabled.test",
            enabled = false,
            catalogs = listOf(
                CatalogDescriptor(
                    type = ContentType.MOVIE,
                    id = "search_disabled",
                    name = "Search",
                    extra = listOf(CatalogExtra(name = "search"))
                )
            )
        )
        val serverAddon = addon(
            id = "server.plex1",
            name = "Home Plex",
            baseUrl = "nuvio-server://plex1",
            catalogs = listOf(
                CatalogDescriptor(
                    type = ContentType.MOVIE,
                    id = "search.movie",
                    name = "Movies",
                    extra = listOf(CatalogExtra(name = "search", isRequired = true))
                )
            )
        )

        val addonRepository = mockk<AddonRepository>(relaxed = true)
        every { addonRepository.getInstalledAddons() } returns flowOf(
            listOf(searchableAddon, nonSearchableAddon, disabledGloballyAddon)
        )
        val serverCatalog = mockk<ServerCatalog> {
            every { searchAddons } returns flowOf(listOf(serverAddon))
        }

        val viewModel = SearchSettingsViewModel(
            addonRepository = addonRepository,
            serverCatalog = serverCatalog,
            searchSettingsDataStore = searchSettingsDataStore
        )
        advanceUntilIdle()

        val state = viewModel.uiState.value
        assertFalse(state.isLoading)
        assertEquals(listOf("cinemeta", "server.plex1"), state.addons.map { it.id })
        assertEquals(listOf("Movies Search", "Series Search"), state.addons[0].searchCatalogNames)
        assertEquals(2, state.addons[0].enabledCatalogCount)
        assertTrue(state.allEnabled)
        assertEquals(3, state.totalCatalogCount)
        assertEquals(3, state.enabledCatalogCount)
    }

    @Test
    fun `toggling individual catalog inside addon leaves sibling catalog enabled and supports re-enabling one from disabled addon`() = runTest {
        val cinemeta = addon(
            id = "cinemeta",
            name = "Cinemeta",
            baseUrl = "https://cinemeta.test",
            catalogs = listOf(
                CatalogDescriptor(
                    type = ContentType.MOVIE,
                    id = "search_movies",
                    name = "Movies",
                    extra = listOf(CatalogExtra(name = "search"))
                ),
                CatalogDescriptor(
                    type = ContentType.SERIES,
                    id = "search_series",
                    name = "Series",
                    extra = listOf(CatalogExtra(name = "search"))
                )
            )
        )
        val addonRepository = mockk<AddonRepository>(relaxed = true)
        every { addonRepository.getInstalledAddons() } returns flowOf(listOf(cinemeta))
        val serverCatalog = mockk<ServerCatalog> {
            every { searchAddons } returns flowOf(emptyList())
        }

        val viewModel = SearchSettingsViewModel(
            addonRepository = addonRepository,
            serverCatalog = serverCatalog,
            searchSettingsDataStore = searchSettingsDataStore
        )
        advanceUntilIdle()

        // Disable only Series inside Cinemeta.
        viewModel.toggleCatalog(cinemeta.baseUrl, "series", "search_series")
        advanceUntilIdle()

        val afterOneOff = viewModel.uiState.value
        assertFalse(afterOneOff.allEnabled)
        assertEquals(1, afterOneOff.enabledCatalogCount)
        assertTrue(afterOneOff.addons.single().catalogs[0].enabled)
        assertFalse(afterOneOff.addons.single().catalogs[1].enabled)

        // Disable whole addon via parent toggle.
        // Because addon isn't fully enabled right now (1/2), tapping toggleAddon enables both catalogs back to 2/2,
        // and tapping toggleAddon again disables the whole addon to 0/2.
        viewModel.toggleAddon(cinemeta.baseUrl)
        advanceUntilIdle()
        assertEquals(2, viewModel.uiState.value.enabledCatalogCount)

        viewModel.toggleAddon(cinemeta.baseUrl)
        advanceUntilIdle()
        assertEquals(0, viewModel.uiState.value.enabledCatalogCount)
        assertFalse(viewModel.uiState.value.addons.single().enabled)

        // Enabling one individual catalog while whole addon is disabled unlocks only that catalog.
        viewModel.toggleCatalog(cinemeta.baseUrl, "movie", "search_movies")
        advanceUntilIdle()
        val afterSingleUnlock = viewModel.uiState.value.addons.single()
        assertTrue(afterSingleUnlock.enabled)
        assertTrue(afterSingleUnlock.catalogs[0].enabled)
        assertFalse(afterSingleUnlock.catalogs[1].enabled)
        assertEquals(1, afterSingleUnlock.enabledCatalogCount)

        // Bulk enable restores every addon and every catalog.
        viewModel.setAllEnabled(true)
        advanceUntilIdle()
        assertTrue(viewModel.uiState.value.allEnabled)
        assertEquals(2, viewModel.uiState.value.enabledCatalogCount)

        coVerify(exactly = 0) { addonRepository.setAddonEnabled(any(), any()) }
    }

    private fun addon(
        id: String,
        name: String,
        baseUrl: String,
        enabled: Boolean = true,
        catalogs: List<CatalogDescriptor>
    ): Addon = Addon(
        id = id,
        name = name,
        version = "1.0.0",
        description = null,
        logo = null,
        baseUrl = baseUrl,
        catalogs = catalogs,
        types = listOf(ContentType.MOVIE),
        resources = emptyList(),
        enabled = enabled
    )
}
