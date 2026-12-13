package com.nuvio.tv.ui.screens.settings

import androidx.compose.runtime.Immutable
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.nuvio.tv.data.local.SearchSettingsDataStore
import com.nuvio.tv.data.mediaserver.ServerCatalog
import com.nuvio.tv.domain.model.enabledAddons
import com.nuvio.tv.domain.model.isSearchable
import com.nuvio.tv.domain.model.searchableAddons
import com.nuvio.tv.domain.repository.AddonRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import javax.inject.Inject

@Immutable
data class SearchAddonCatalogItem(
    val catalogId: String,
    val name: String,
    val apiType: String,
    val enabled: Boolean
)

@Immutable
data class SearchAddonItem(
    val id: String,
    val name: String,
    val baseUrl: String,
    val catalogs: List<SearchAddonCatalogItem>,
    val enabled: Boolean
) {
    val searchCatalogNames: List<String>
        get() = catalogs.map { it.name }.filter { it.isNotEmpty() }.distinct()

    val enabledCatalogCount: Int
        get() = if (!enabled) 0 else catalogs.count { it.enabled }

    val allCatalogsEnabled: Boolean
        get() = enabled && catalogs.all { it.enabled }
}

@Immutable
data class SearchSettingsUiState(
    val addons: List<SearchAddonItem> = emptyList(),
    val isLoading: Boolean = true
) {
    val enabledCount: Int
        get() = addons.count { it.enabledCatalogCount > 0 }

    val totalCatalogCount: Int
        get() = addons.sumOf { it.catalogs.size }

    val enabledCatalogCount: Int
        get() = addons.sumOf { it.enabledCatalogCount }

    val allEnabled: Boolean
        get() = addons.isNotEmpty() && addons.all { it.allCatalogsEnabled }
}

@HiltViewModel
class SearchSettingsViewModel @Inject constructor(
    private val addonRepository: AddonRepository,
    private val serverCatalog: ServerCatalog,
    private val searchSettingsDataStore: SearchSettingsDataStore
) : ViewModel() {

    private val _uiState = MutableStateFlow(SearchSettingsUiState())
    val uiState: StateFlow<SearchSettingsUiState> = _uiState.asStateFlow()

    init {
        viewModelScope.launch {
            combine(
                addonRepository.getInstalledAddons().map { it.enabledAddons() },
                serverCatalog.searchAddons,
                searchSettingsDataStore.searchFilterSettings
            ) { installedAddons, serverAddons, filterSettings ->
                (installedAddons + serverAddons)
                    .searchableAddons()
                    .distinctBy { addon ->
                        SearchSettingsDataStore.normalizeAddonUrlKey(addon.baseUrl)
                            .ifEmpty { addon.id }
                    }
                    .map { addon ->
                        val addonEnabled = searchSettingsDataStore.isAddonSearchEnabled(
                            addonBaseUrl = addon.baseUrl,
                            disabledUrls = filterSettings.disabledAddonUrls
                        )
                        val catalogItems = addon.catalogs
                            .asSequence()
                            .filter { it.isSearchable() }
                            .distinctBy { "${it.apiType.trim().lowercase()}:${it.id.trim()}" }
                            .map { catalog ->
                                SearchAddonCatalogItem(
                                    catalogId = catalog.id,
                                    name = catalog.name.trim(),
                                    apiType = catalog.apiType,
                                    enabled = searchSettingsDataStore.isCatalogSearchEnabled(
                                        addonBaseUrl = addon.baseUrl,
                                        catalogType = catalog.apiType,
                                        catalogId = catalog.id,
                                        settings = filterSettings,
                                        addonId = addon.id
                                    )
                                )
                            }
                            .toList()
                        SearchAddonItem(
                            id = addon.id,
                            name = addon.displayName,
                            baseUrl = addon.baseUrl,
                            catalogs = catalogItems,
                            enabled = addonEnabled
                        )
                    }
            }.collectLatest { items ->
                _uiState.value = SearchSettingsUiState(
                    addons = items,
                    isLoading = false
                )
            }
        }
    }

    fun setAddonSearchEnabled(addonBaseUrl: String, enabled: Boolean) {
        val item = findAddonItem(addonBaseUrl)
        val catalogKeys = item?.catalogKeys().orEmpty()
        viewModelScope.launch {
            searchSettingsDataStore.setAddonSearchEnabled(
                addonBaseUrl = addonBaseUrl,
                enabled = enabled,
                catalogKeysToClear = if (enabled) catalogKeys else emptyList()
            )
        }
    }

    fun toggleAddon(addonBaseUrl: String) {
        val current = findAddonItem(addonBaseUrl)
        val nextEnabled = !(current?.allCatalogsEnabled ?: true)
        setAddonSearchEnabled(addonBaseUrl, nextEnabled)
    }

    fun toggleCatalog(addonBaseUrl: String, catalogType: String, catalogId: String) {
        val item = findAddonItem(addonBaseUrl) ?: return
        val catalogItem = item.catalogs.firstOrNull {
            it.apiType.equals(catalogType, ignoreCase = true) && it.catalogId == catalogId
        } ?: return

        viewModelScope.launch {
            if (!item.enabled) {
                val targetKey = SearchSettingsDataStore.catalogPreferenceKey(
                    addonBaseUrl = item.baseUrl,
                    catalogType = catalogItem.apiType,
                    catalogId = catalogItem.catalogId,
                    addonId = item.id
                )
                searchSettingsDataStore.enableSingleCatalog(
                    addonBaseUrl = item.baseUrl,
                    enabledCatalogKey = targetKey,
                    siblingCatalogKeys = item.catalogKeys()
                )
            } else {
                searchSettingsDataStore.setCatalogSearchEnabled(
                    addonBaseUrl = item.baseUrl,
                    catalogType = catalogItem.apiType,
                    catalogId = catalogItem.catalogId,
                    enabled = !catalogItem.enabled,
                    addonId = item.id
                )
            }
        }
    }

    fun setAllEnabled(enabled: Boolean) {
        val addons = _uiState.value.addons
        if (addons.isEmpty()) return
        val urls = addons.map { it.baseUrl }
        val catalogKeys = addons.flatMap { it.catalogKeys() }
        viewModelScope.launch {
            searchSettingsDataStore.setAllSearchEnabled(
                addonBaseUrls = urls,
                catalogKeys = catalogKeys,
                enabled = enabled
            )
        }
    }

    private fun findAddonItem(addonBaseUrl: String): SearchAddonItem? {
        val targetKey = SearchSettingsDataStore.normalizeAddonUrlKey(addonBaseUrl)
        return _uiState.value.addons.firstOrNull { item ->
            SearchSettingsDataStore.normalizeAddonUrlKey(item.baseUrl) == targetKey
        }
    }

    private fun SearchAddonItem.catalogKeys(): List<String> =
        catalogs.mapNotNull { catalog ->
            SearchSettingsDataStore.catalogPreferenceKey(
                addonBaseUrl = baseUrl,
                catalogType = catalog.apiType,
                catalogId = catalog.catalogId,
                addonId = id
            ).takeIf { it.isNotEmpty() }
        }
}
