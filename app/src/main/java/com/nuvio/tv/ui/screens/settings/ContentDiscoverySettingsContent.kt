@file:OptIn(ExperimentalTvMaterial3Api::class)

package com.nuvio.tv.ui.screens.settings

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Dns
import androidx.compose.material.icons.filled.Extension
import androidx.compose.material.icons.filled.Power
import androidx.compose.material.icons.filled.Search
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.res.stringResource
import androidx.tv.material3.ExperimentalTvMaterial3Api
import com.nuvio.tv.R
import com.nuvio.tv.ui.theme.NuvioTheme

@Composable
internal fun ContentDiscoverySettingsContent(
    onNavigateToAddons: () -> Unit,
    onNavigateToPlugins: () -> Unit,
    showPlugins: Boolean,
    initialFocusRequester: FocusRequester?
) {
    var subPage by rememberSaveable { mutableStateOf<String?>(null) }
    var focusPluginsOnReturn by rememberSaveable { mutableStateOf(false) }
    val hubSearchRequester = remember { FocusRequester() }
    val hubServersRequester = remember { FocusRequester() }
    val searchSettingsRequester = remember { FocusRequester() }
    val serversRequester = remember { FocusRequester() }
    val serverRequester = remember { FocusRequester() }
    var returningFromSubPage by remember { mutableStateOf<String?>(null) }

    BackHandler(enabled = subPage != null) {
        val current = subPage
        subPage = when (current) {
            SEARCH_PAGE, SERVERS_PAGE -> null
            else -> SERVERS_PAGE
        }
        if (subPage == null) returningFromSubPage = current
    }

    LaunchedEffect(subPage) {
        val requester = when (subPage) {
            null -> when (returningFromSubPage) {
                SEARCH_PAGE -> hubSearchRequester
                SERVERS_PAGE -> hubServersRequester
                else -> null
            }
            SEARCH_PAGE -> searchSettingsRequester
            SERVERS_PAGE -> serversRequester
            else -> serverRequester
        } ?: return@LaunchedEffect
        returningFromSubPage = null
        runCatching { requester.requestFocus() }
    }

    when (val page = subPage) {
        null -> ContentDiscoveryHub(
            onNavigateToAddons = {
                focusPluginsOnReturn = false
                onNavigateToAddons()
            },
            onNavigateToSearch = { subPage = SEARCH_PAGE },
            onNavigateToServers = { subPage = SERVERS_PAGE },
            onNavigateToPlugins = {
                focusPluginsOnReturn = true
                onNavigateToPlugins()
            },
            showPlugins = showPlugins,
            initialFocusRequester = initialFocusRequester,
            focusPluginsOnReturn = focusPluginsOnReturn && showPlugins,
            searchFocusRequester = hubSearchRequester,
            serversFocusRequester = hubServersRequester
        )
        SEARCH_PAGE -> SearchSettingsContent(
            initialFocusRequester = searchSettingsRequester,
            onNavigateToAddons = {
                focusPluginsOnReturn = false
                onNavigateToAddons()
            }
        )
        SERVERS_PAGE -> MediaServersSettingsContent(
            initialFocusRequester = serversRequester,
            onOpenServer = { subPage = it }
        )
        else -> MediaServerSettingsContent(
            connectionId = page,
            initialFocusRequester = serverRequester,
            onOpenServer = { subPage = it },
            onBack = { subPage = SERVERS_PAGE }
        )
    }
}

@Composable
private fun ContentDiscoveryHub(
    onNavigateToAddons: () -> Unit,
    onNavigateToSearch: () -> Unit,
    onNavigateToServers: () -> Unit,
    onNavigateToPlugins: () -> Unit,
    showPlugins: Boolean,
    initialFocusRequester: FocusRequester?,
    focusPluginsOnReturn: Boolean,
    searchFocusRequester: FocusRequester,
    serversFocusRequester: FocusRequester
) {
    Column(
        modifier = Modifier.fillMaxSize(),
        verticalArrangement = Arrangement.spacedBy(NuvioTheme.spacing.md)
    ) {
        SettingsDetailHeader(
            title = stringResource(R.string.settings_content_discovery),
            subtitle = stringResource(R.string.settings_content_discovery_subtitle)
        )
        SettingsGroupCard(modifier = Modifier.fillMaxWidth()) {
            SettingsActionRow(
                title = stringResource(R.string.addon_title),
                subtitle = stringResource(R.string.settings_content_discovery_addons_subtitle),
                onClick = onNavigateToAddons,
                leadingIcon = Icons.Default.Extension,
                modifier = if (initialFocusRequester != null && !focusPluginsOnReturn) {
                    Modifier.focusRequester(initialFocusRequester)
                } else {
                    Modifier
                }
            )
            SettingsActionRow(
                title = stringResource(R.string.settings_search_title),
                subtitle = stringResource(R.string.settings_search_hub_subtitle),
                onClick = onNavigateToSearch,
                leadingIcon = Icons.Default.Search,
                modifier = Modifier.focusRequester(searchFocusRequester)
            )
            SettingsActionRow(
                title = stringResource(R.string.settings_media_servers),
                subtitle = stringResource(R.string.settings_media_servers_subtitle),
                onClick = onNavigateToServers,
                leadingIcon = Icons.Default.Dns,
                modifier = Modifier.focusRequester(serversFocusRequester)
            )
            if (showPlugins) {
                SettingsActionRow(
                    title = stringResource(R.string.plugin_title),
                    subtitle = stringResource(R.string.settings_content_discovery_plugins_subtitle),
                    onClick = onNavigateToPlugins,
                    leadingIcon = Icons.Default.Power,
                    modifier = if (initialFocusRequester != null && focusPluginsOnReturn) {
                        Modifier.focusRequester(initialFocusRequester)
                    } else {
                        Modifier
                    }
                )
            }
        }
    }
}

private const val SEARCH_PAGE = "search"
private const val SERVERS_PAGE = "servers"
