package com.nuvio.tv.data.local

import android.content.Context
import com.nuvio.tv.core.profile.ProfileManager
import com.nuvio.tv.domain.model.Addon
import com.nuvio.tv.domain.model.CatalogDescriptor
import com.nuvio.tv.domain.model.CatalogExtra
import com.nuvio.tv.domain.model.ContentType
import com.nuvio.tv.domain.model.isSearchable
import com.nuvio.tv.domain.model.searchableAddons
import com.nuvio.tv.domain.model.supportsSearch
import io.mockk.every
import io.mockk.mockk
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.io.File
import java.nio.file.Files

class SearchSettingsDataStoreTest {

    private lateinit var tempDir: File
    private lateinit var factory: ProfileDataStoreFactory
    private lateinit var store: SearchSettingsDataStore
    private val activeProfileFlow = MutableStateFlow(1)

    @Before
    fun setUp() {
        tempDir = Files.createTempDirectory("search_settings_datastore_test").toFile()
        val context = mockk<Context>(relaxed = true) {
            every { applicationContext } returns this
            every { filesDir } returns tempDir
        }
        factory = ProfileDataStoreFactory(context)
        val profileManager = mockk<ProfileManager> {
            every { activeProfileId } returns activeProfileFlow
        }
        store = SearchSettingsDataStore(factory, profileManager)
    }

    @After
    fun tearDown() {
        tempDir.deleteRecursively()
    }

    @Test
    fun `disabled search addon urls and catalog keys default to empty sets`() = runTest {
        assertEquals(emptySet<String>(), store.disabledSearchAddonUrls.first())
        assertEquals(emptySet<String>(), store.disabledSearchCatalogKeys.first())
        val settings = store.searchFilterSettings.first()
        assertTrue(store.isAddonSearchEnabled("https://v3-cinemeta.strem.io").first())
        assertTrue(
            store.isCatalogSearchEnabled(
                addonBaseUrl = "https://v3-cinemeta.strem.io",
                catalogType = "movie",
                catalogId = "top",
                settings = settings
            )
        )
    }

    @Test
    fun `disabling and re-enabling normalizes trailing slash manifest suffix and case`() = runTest {
        store.setAddonSearchEnabled("https://Cinemeta.Strem.IO/manifest.json/", enabled = false)

        val disabled = store.disabledSearchAddonUrls.first()
        assertEquals(setOf("https://cinemeta.strem.io"), disabled)
        assertFalse(store.isAddonSearchEnabled("https://cinemeta.strem.io").first())
        assertFalse(store.isAddonSearchEnabled("HTTPS://CINEMETA.STREM.IO/").first())

        store.setAddonSearchEnabled("https://cinemeta.strem.io/", enabled = true)

        assertEquals(emptySet<String>(), store.disabledSearchAddonUrls.first())
        assertTrue(store.isAddonSearchEnabled("https://cinemeta.strem.io/manifest.json").first())
    }

    @Test
    fun `toggling a single catalog isolates by addon url, content type, and catalog id`() = runTest {
        store.setCatalogSearchEnabled(
            addonBaseUrl = "https://v3-cinemeta.strem.io/manifest.json",
            catalogType = "series",
            catalogId = "top",
            enabled = false
        )

        val settings = store.searchFilterSettings.first()
        assertTrue(
            store.isCatalogSearchEnabled("https://v3-cinemeta.strem.io", "movie", "top", settings)
        )
        assertFalse(
            store.isCatalogSearchEnabled("https://v3-cinemeta.strem.io", "series", "top", settings)
        )
        assertTrue(
            store.isCatalogSearchEnabled("https://other-addon.test", "series", "top", settings)
        )

        store.setCatalogSearchEnabled(
            addonBaseUrl = "https://v3-cinemeta.strem.io/",
            catalogType = "SERIES",
            catalogId = "top",
            enabled = true
        )
        val reenabledSettings = store.searchFilterSettings.first()
        assertTrue(
            store.isCatalogSearchEnabled("https://v3-cinemeta.strem.io", "series", "top", reenabledSettings)
        )
    }

    @Test
    fun `disabling parent addon blocks all its catalogs while preserving individual catalog preferences`() = runTest {
        store.setCatalogSearchEnabled("https://cinemeta.test", "series", "top", enabled = false)
        store.setAddonSearchEnabled("https://cinemeta.test", enabled = false)

        val disabledParent = store.searchFilterSettings.first()
        assertFalse(store.isCatalogSearchEnabled("https://cinemeta.test", "movie", "top", disabledParent))
        assertFalse(store.isCatalogSearchEnabled("https://cinemeta.test", "series", "top", disabledParent))

        store.setAddonSearchEnabled("https://cinemeta.test", enabled = true)
        val restoredParent = store.searchFilterSettings.first()
        assertTrue(store.isCatalogSearchEnabled("https://cinemeta.test", "movie", "top", restoredParent))
        assertFalse(store.isCatalogSearchEnabled("https://cinemeta.test", "series", "top", restoredParent))
    }

    @Test
    fun `enableSingleCatalog unlocks parent addon and keeps sibling catalogs disabled`() = runTest {
        val movieKey = SearchSettingsDataStore.catalogPreferenceKey("https://cinemeta.test", "movie", "top")
        val seriesKey = SearchSettingsDataStore.catalogPreferenceKey("https://cinemeta.test", "series", "top")

        store.setAddonSearchEnabled("https://cinemeta.test", enabled = false)
        store.enableSingleCatalog(
            addonBaseUrl = "https://cinemeta.test",
            enabledCatalogKey = movieKey,
            siblingCatalogKeys = listOf(movieKey, seriesKey)
        )

        val settings = store.searchFilterSettings.first()
        assertTrue(store.isCatalogSearchEnabled("https://cinemeta.test", "movie", "top", settings))
        assertFalse(store.isCatalogSearchEnabled("https://cinemeta.test", "series", "top", settings))
    }

    @Test
    fun `bulk enable clears both addon and catalog exclusions`() = runTest {
        val urls = listOf(
            "https://addon-one.test/manifest.json",
            "https://addon-two.test/"
        )
        val catalogKeys = listOf(
            SearchSettingsDataStore.catalogPreferenceKey("https://addon-one.test", "movie", "c1"),
            SearchSettingsDataStore.catalogPreferenceKey("https://addon-two.test", "series", "c2")
        )

        store.setCatalogSearchEnabled("https://addon-one.test", "movie", "c1", enabled = false)
        store.setAllSearchEnabled(urls, catalogKeys, enabled = false)
        assertEquals(
            setOf("https://addon-one.test", "https://addon-two.test"),
            store.disabledSearchAddonUrls.first()
        )

        store.setAllSearchEnabled(urls, catalogKeys, enabled = true)
        assertEquals(emptySet<String>(), store.disabledSearchAddonUrls.first())
        assertEquals(emptySet<String>(), store.disabledSearchCatalogKeys.first())
    }

    @Test
    fun `disabled search addons and catalog keys are isolated per profile`() = runTest {
        activeProfileFlow.value = 1
        store.setAddonSearchEnabled("https://addon-one.test", enabled = false)
        store.setCatalogSearchEnabled("https://addon-three.test", "movie", "c1", enabled = false)
        assertEquals(setOf("https://addon-one.test"), store.disabledSearchAddonUrls.first())
        assertEquals(
            setOf(SearchSettingsDataStore.catalogPreferenceKey("https://addon-three.test", "movie", "c1")),
            store.disabledSearchCatalogKeys.first()
        )

        activeProfileFlow.value = 2
        assertEquals(emptySet<String>(), store.disabledSearchAddonUrls.first())
        assertEquals(emptySet<String>(), store.disabledSearchCatalogKeys.first())
        store.setAddonSearchEnabled("https://addon-two.test", enabled = false)
        assertEquals(setOf("https://addon-two.test"), store.disabledSearchAddonUrls.first())

        activeProfileFlow.value = 1
        assertEquals(setOf("https://addon-one.test"), store.disabledSearchAddonUrls.first())
        assertEquals(
            setOf(SearchSettingsDataStore.catalogPreferenceKey("https://addon-three.test", "movie", "c1")),
            store.disabledSearchCatalogKeys.first()
        )
    }

    @Test
    fun `searchableAddons extracts only addons with search catalogs not blocked by other required extras`() {
        val fullSearchAddon = addon(
            id = "full-search",
            baseUrl = "https://full-search.test",
            catalogs = listOf(
                CatalogDescriptor(
                    type = ContentType.MOVIE,
                    id = "search_movies",
                    name = "Movies",
                    extra = listOf(CatalogExtra(name = "search", isRequired = false))
                )
            )
        )
        val shortFormSearchAddon = addon(
            id = "short-search",
            baseUrl = "https://short-search.test",
            catalogs = listOf(
                CatalogDescriptor(
                    type = ContentType.SERIES,
                    id = "search_series",
                    name = "Series",
                    extraSupported = listOf("search")
                )
            )
        )
        val genreRequiredAddon = addon(
            id = "genre-required",
            baseUrl = "https://genre-required.test",
            catalogs = listOf(
                CatalogDescriptor(
                    type = ContentType.MOVIE,
                    id = "top",
                    name = "Top",
                    extra = listOf(
                        CatalogExtra(name = "search", isRequired = false),
                        CatalogExtra(name = "genre", isRequired = true)
                    )
                )
            )
        )
        val browseOnlyAddon = addon(
            id = "browse-only",
            baseUrl = "https://browse-only.test",
            catalogs = listOf(
                CatalogDescriptor(
                    type = ContentType.MOVIE,
                    id = "popular",
                    name = "Popular",
                    extra = listOf(CatalogExtra(name = "skip", isRequired = false))
                )
            )
        )

        val result = listOf(fullSearchAddon, genreRequiredAddon, shortFormSearchAddon, browseOnlyAddon)
            .searchableAddons()

        assertEquals(listOf("full-search", "short-search"), result.map { it.id })
        assertTrue(fullSearchAddon.supportsSearch())
        assertTrue(shortFormSearchAddon.supportsSearch())
        assertFalse(genreRequiredAddon.supportsSearch())
        assertFalse(browseOnlyAddon.supportsSearch())
        assertTrue(shortFormSearchAddon.catalogs.single().isSearchable())
        assertFalse(genreRequiredAddon.catalogs.single().isSearchable())
    }

    private fun addon(
        id: String,
        baseUrl: String,
        catalogs: List<CatalogDescriptor>
    ): Addon = Addon(
        id = id,
        name = id,
        version = "1.0.0",
        description = null,
        logo = null,
        baseUrl = baseUrl,
        catalogs = catalogs,
        types = listOf(ContentType.MOVIE),
        resources = emptyList()
    )
}
