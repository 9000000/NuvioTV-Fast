@file:OptIn(ExperimentalTvMaterial3Api::class)

package com.nuvio.tv.ui.screens.settings

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Extension
import androidx.compose.material.icons.filled.Search
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.tv.material3.ExperimentalTvMaterial3Api
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.Text
import com.nuvio.tv.R
import com.nuvio.tv.data.local.SearchSettingsDataStore
import com.nuvio.tv.ui.theme.NuvioTheme
import com.nuvio.tv.ui.util.localizedContentType

@Composable
fun SearchSettingsScreen(
    onBackPress: () -> Unit,
    onNavigateToAddons: (() -> Unit)? = null,
    viewModel: SearchSettingsViewModel = hiltViewModel()
) {
    BackHandler { onBackPress() }

    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val firstFocusRequester = remember { FocusRequester() }
    var hasRequestedInitialFocus by remember { mutableStateOf(false) }

    LaunchedEffect(uiState.isLoading, uiState.addons.size) {
        if (!uiState.isLoading && !hasRequestedInitialFocus) {
            hasRequestedInitialFocus = true
            runCatching { firstFocusRequester.requestFocus() }
        }
    }

    SettingsStandaloneScaffold(
        title = stringResource(R.string.settings_search_title),
        subtitle = stringResource(R.string.settings_search_subtitle)
    ) {
        SearchSettingsContent(
            viewModel = viewModel,
            initialFocusRequester = firstFocusRequester,
            onNavigateToAddons = onNavigateToAddons
        )
    }
}

@Composable
internal fun SearchSettingsContent(
    viewModel: SearchSettingsViewModel = hiltViewModel(),
    initialFocusRequester: FocusRequester? = null,
    onNavigateToAddons: (() -> Unit)? = null
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val firstFocusModifier = initialFocusRequester?.let { Modifier.focusRequester(it) } ?: Modifier
    var expandedAddonKeys by rememberSaveable { mutableStateOf(emptyList<String>()) }

    Column(
        modifier = Modifier.fillMaxSize(),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        SettingsDetailHeader(
            title = stringResource(R.string.settings_search_title),
            subtitle = stringResource(R.string.settings_search_subtitle)
        )

        SettingsGroupCard(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f)
        ) {
            when {
                uiState.isLoading -> {
                    Text(
                        text = stringResource(R.string.settings_search_loading),
                        style = MaterialTheme.typography.bodyMedium,
                        color = NuvioTheme.colors.TextSecondary,
                        modifier = Modifier.padding(NuvioTheme.spacing.sm)
                    )
                }

                uiState.addons.isEmpty() -> {
                    Column(
                        verticalArrangement = Arrangement.spacedBy(NuvioTheme.spacing.sm),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = stringResource(R.string.settings_search_empty_title),
                            style = MaterialTheme.typography.titleSmall,
                            color = NuvioTheme.colors.TextPrimary
                        )
                        Text(
                            text = stringResource(R.string.settings_search_empty_subtitle),
                            style = MaterialTheme.typography.bodySmall,
                            color = NuvioTheme.colors.TextSecondary
                        )
                        if (onNavigateToAddons != null) {
                            Spacer(modifier = Modifier.height(NuvioTheme.spacing.xs))
                            SettingsActionRow(
                                title = stringResource(R.string.settings_search_open_addons),
                                subtitle = stringResource(R.string.settings_content_discovery_addons_list_subtitle),
                                onClick = onNavigateToAddons,
                                leadingIcon = Icons.Default.Extension,
                                modifier = firstFocusModifier
                            )
                        }
                    }
                }

                else -> {
                    val listState = rememberLazyListState()
                    val showBulkToggle = uiState.addons.size > 1 || uiState.addons.any { it.catalogs.size > 1 }
                    Box(modifier = Modifier.fillMaxSize()) {
                        LazyColumn(
                            state = listState,
                            modifier = Modifier.fillMaxSize(),
                            contentPadding = PaddingValues(bottom = NuvioTheme.spacing.sm),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            if (showBulkToggle) {
                                item(key = "search_all_addons_toggle") {
                                    SettingsToggleRow(
                                        title = stringResource(R.string.settings_search_all_addons),
                                        subtitle = stringResource(
                                            R.string.settings_search_enabled_catalogs_count,
                                            uiState.enabledCatalogCount,
                                            uiState.totalCatalogCount
                                        ),
                                        checked = uiState.allEnabled,
                                        onToggle = { viewModel.setAllEnabled(!uiState.allEnabled) },
                                        modifier = firstFocusModifier
                                    )
                                }
                            }

                            item(key = "search_addons_label") {
                                ServerSectionLabel(stringResource(R.string.settings_search_addons_section))
                            }

                            itemsIndexed(
                                items = uiState.addons,
                                key = { _, item -> item.addonStorageKey() }
                            ) { index, item ->
                                val itemKey = item.addonStorageKey()
                                val itemFocusRequester = if (!showBulkToggle && index == 0) {
                                    initialFocusRequester
                                } else {
                                    null
                                }
                                if (item.catalogs.size <= 1) {
                                    val singleCatalog = item.catalogs.firstOrNull()
                                    val singleSubtitle = buildSingleCatalogSubtitle(singleCatalog)
                                    SettingsToggleRow(
                                        title = item.name,
                                        subtitle = singleSubtitle,
                                        checked = item.allCatalogsEnabled,
                                        onToggle = { viewModel.toggleAddon(item.baseUrl) },
                                        modifier = itemFocusRequester?.let { Modifier.focusRequester(it) } ?: Modifier
                                    )
                                } else {
                                    val expanded = itemKey in expandedAddonKeys
                                    val description = item.searchCatalogNames
                                        .takeIf { it.isNotEmpty() }
                                        ?.joinToString(" · ")
                                        ?: stringResource(R.string.settings_search_addon_default_subtitle)
                                    SettingsCollapsibleSection(
                                        title = item.name,
                                        description = description,
                                        value = stringResource(
                                            R.string.settings_search_addon_catalog_ratio,
                                            item.enabledCatalogCount,
                                            item.catalogs.size
                                        ),
                                        expanded = expanded,
                                        onToggle = {
                                            expandedAddonKeys = if (expanded) {
                                                expandedAddonKeys - itemKey
                                            } else {
                                                expandedAddonKeys + itemKey
                                            }
                                        },
                                        icon = Icons.Default.Search,
                                        focusRequester = itemFocusRequester
                                    ) {
                                        SettingsToggleRow(
                                            title = stringResource(R.string.settings_search_addon_all_catalogs),
                                            subtitle = stringResource(
                                                R.string.settings_search_addon_all_catalogs_subtitle,
                                                item.name
                                            ),
                                            checked = item.allCatalogsEnabled,
                                            onToggle = { viewModel.toggleAddon(item.baseUrl) }
                                        )
                                        item.catalogs.forEach { catalog ->
                                            val typeLabel = localizedContentType(catalog.apiType)
                                            val rowTitle = catalog.name.ifBlank {
                                                typeLabel.ifBlank { catalog.catalogId }
                                            }
                                            SettingsToggleRow(
                                                title = rowTitle,
                                                subtitle = typeLabel.takeIf { it.isNotBlank() && it != rowTitle },
                                                checked = item.enabled && catalog.enabled,
                                                onToggle = {
                                                    viewModel.toggleCatalog(
                                                        addonBaseUrl = item.baseUrl,
                                                        catalogType = catalog.apiType,
                                                        catalogId = catalog.catalogId
                                                    )
                                                }
                                            )
                                        }
                                    }
                                }
                            }
                        }
                        SettingsVerticalScrollIndicators(state = listState)
                    }
                }
            }
        }
    }
}

private fun SearchAddonItem.addonStorageKey(): String =
    SearchSettingsDataStore.normalizeAddonUrlKey(baseUrl).ifEmpty { id }

@Composable
private fun buildSingleCatalogSubtitle(catalog: SearchAddonCatalogItem?): String {
    if (catalog == null) return stringResource(R.string.settings_search_addon_default_subtitle)
    val typeLabel = localizedContentType(catalog.apiType)
    val name = catalog.name
    return listOfNotNull(
        name.takeIf { it.isNotBlank() },
        typeLabel.takeIf { it.isNotBlank() && !it.equals(name, ignoreCase = true) }
    ).joinToString(" · ")
        .ifBlank { stringResource(R.string.settings_search_addon_default_subtitle) }
}
