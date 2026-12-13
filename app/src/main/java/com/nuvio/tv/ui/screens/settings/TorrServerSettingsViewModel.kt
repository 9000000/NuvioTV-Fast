package com.nuvio.tv.ui.screens.settings

import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.nuvio.tv.R
import com.nuvio.tv.core.torrent.TorrentModeCoordinator
import com.nuvio.tv.core.torrent.TorrServerAddonConfig
import com.nuvio.tv.core.torrent.TorrServerRemoteApi
import com.nuvio.tv.core.torrent.TorrentSettings
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

data class TorrServerSettingsUiState(
    val enabled: Boolean = false,
    val useEmbeddedServer: Boolean = false,
    val hideTorrentStats: Boolean = false,
    val serverUrl: String = "http://127.0.0.1:8090",
    val authUsername: String = "",
    val authPassword: String = "",
    val preload: Boolean = true,
    val saveToDb: Boolean = false,
    val gst: Boolean = false,
    val isTestingServer: Boolean = false,
    val serverStatusMessage: String? = null,
    val serverStatusSuccess: Boolean? = null,
    val isCheckingGst: Boolean = false,
    val gstStatusMessage: String? = null,
    val gstStatusSuccess: Boolean? = null
)

sealed class TorrServerSettingsEvent {
    data class ToggleEnabled(val enabled: Boolean) : TorrServerSettingsEvent()
    data class ToggleUseEmbeddedServer(val enabled: Boolean) : TorrServerSettingsEvent()
    data class ToggleHideTorrentStats(val enabled: Boolean) : TorrServerSettingsEvent()
    data class UpdateServerUrl(val url: String) : TorrServerSettingsEvent()
    data class UpdateCredentials(val user: String, val pass: String) : TorrServerSettingsEvent()
    data class TogglePreload(val enabled: Boolean) : TorrServerSettingsEvent()
    data class ToggleSaveToDb(val enabled: Boolean) : TorrServerSettingsEvent()
    data class ToggleGst(val enabled: Boolean) : TorrServerSettingsEvent()
    data object TestServerConnection : TorrServerSettingsEvent()
    data object CheckGstSupport : TorrServerSettingsEvent()
}

@HiltViewModel
class TorrServerSettingsViewModel @Inject constructor(
    @ApplicationContext private val context: Context,
    private val addonConfig: TorrServerAddonConfig,
    private val remoteApi: TorrServerRemoteApi,
    private val torrentSettings: TorrentSettings,
    private val torrentModeCoordinator: TorrentModeCoordinator
) : ViewModel() {

    private val _uiState = MutableStateFlow(TorrServerSettingsUiState())
    val uiState: StateFlow<TorrServerSettingsUiState> = _uiState.asStateFlow()

    init {
        viewModelScope.launch {
            addonConfig.config.collectLatest { config ->
                _uiState.update {
                    it.copy(
                        enabled = config.enabled,
                        useEmbeddedServer = config.useEmbeddedServer,
                        serverUrl = config.serverUrl,
                        authUsername = config.authUsername,
                        authPassword = config.authPassword,
                        preload = config.preload,
                        saveToDb = config.saveToDb,
                        gst = config.gst
                    )
                }
            }
        }
        viewModelScope.launch {
            torrentSettings.settings.collectLatest { settings ->
                _uiState.update {
                    it.copy(hideTorrentStats = settings.hideTorrentStats)
                }
            }
        }
    }

    fun onEvent(event: TorrServerSettingsEvent) {
        when (event) {
            is TorrServerSettingsEvent.ToggleEnabled -> {
                torrentModeCoordinator.onTorrServerEnabledChanged(event.enabled)
            }
            is TorrServerSettingsEvent.ToggleUseEmbeddedServer -> {
                addonConfig.setUseEmbeddedServer(event.enabled)
                _uiState.update { it.copy(serverStatusMessage = null, serverStatusSuccess = null) }
            }
            is TorrServerSettingsEvent.ToggleHideTorrentStats -> {
                torrentSettings.setHideTorrentStats(event.enabled)
            }
            is TorrServerSettingsEvent.UpdateServerUrl -> {
                val normalized = TorrServerRemoteApi.normalizeServerUrl(event.url)
                addonConfig.setServerUrl(normalized)
                _uiState.update { it.copy(serverUrl = normalized, serverStatusMessage = null, serverStatusSuccess = null) }
            }
            is TorrServerSettingsEvent.UpdateCredentials -> {
                addonConfig.setCredentials(event.user, event.pass)
                _uiState.update { it.copy(serverStatusMessage = null, serverStatusSuccess = null) }
            }
            is TorrServerSettingsEvent.TogglePreload -> {
                addonConfig.setPreload(event.enabled)
            }
            is TorrServerSettingsEvent.ToggleSaveToDb -> {
                addonConfig.setSaveToDb(event.enabled)
            }
            is TorrServerSettingsEvent.ToggleGst -> {
                addonConfig.setGst(event.enabled)
                if (event.enabled) {
                    checkGstSupport()
                } else {
                    _uiState.update { it.copy(gstStatusMessage = null, gstStatusSuccess = null) }
                }
            }
            TorrServerSettingsEvent.TestServerConnection -> testServerConnection()
            TorrServerSettingsEvent.CheckGstSupport -> checkGstSupport()
        }
    }

    fun checkGstSupport() {
        viewModelScope.launch {
            _uiState.update { it.copy(isCheckingGst = true, gstStatusMessage = null, gstStatusSuccess = null) }
            val current = _uiState.value
            val normalizedUrl = TorrServerRemoteApi.normalizeServerUrl(current.serverUrl)
            if (normalizedUrl != current.serverUrl && normalizedUrl.isNotBlank()) {
                addonConfig.setServerUrl(normalizedUrl)
                _uiState.update { it.copy(serverUrl = normalizedUrl) }
            }
            val result = remoteApi.checkGStreamerSupport(
                serverUrl = normalizedUrl,
                username = current.authUsername,
                password = current.authPassword
            )
            result.fold(
                onSuccess = { supported ->
                    _uiState.update {
                        it.copy(
                            isCheckingGst = false,
                            gstStatusMessage = context.getString(
                                if (supported) R.string.torrserver_gst_supported else R.string.torrserver_gst_unsupported
                            ),
                            gstStatusSuccess = supported
                        )
                    }
                },
                onFailure = { error ->
                    _uiState.update {
                        it.copy(
                            isCheckingGst = false,
                            gstStatusMessage = error.message ?: context.getString(R.string.torrserver_error_gst_check_failed),
                            gstStatusSuccess = false
                        )
                    }
                }
            )
        }
    }

    fun testServerConnection() {
        viewModelScope.launch {
            _uiState.update { it.copy(isTestingServer = true, serverStatusMessage = null, serverStatusSuccess = null) }
            val current = _uiState.value
            val normalizedUrl = TorrServerRemoteApi.normalizeServerUrl(current.serverUrl)
            if (normalizedUrl != current.serverUrl && normalizedUrl.isNotBlank()) {
                addonConfig.setServerUrl(normalizedUrl)
                _uiState.update { it.copy(serverUrl = normalizedUrl) }
            }
            val result = remoteApi.healthCheck(
                serverUrl = normalizedUrl,
                username = current.authUsername,
                password = current.authPassword
            )
            result.fold(
                onSuccess = { version ->
                    _uiState.update {
                        it.copy(
                            isTestingServer = false,
                            serverStatusMessage = version,
                            serverStatusSuccess = true
                        )
                    }
                },
                onFailure = { error ->
                    _uiState.update {
                        it.copy(
                            isTestingServer = false,
                            serverStatusMessage = error.message ?: context.getString(R.string.torrserver_error_connection_failed),
                            serverStatusSuccess = false
                        )
                    }
                }
            )
        }
    }
}
