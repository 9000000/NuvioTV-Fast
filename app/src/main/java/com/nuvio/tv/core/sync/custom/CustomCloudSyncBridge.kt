package com.nuvio.tv.core.sync.custom

import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import com.google.gson.Gson
import com.nuvio.tv.core.network.ArcDns
import com.nuvio.tv.core.network.DnsChoice
import com.nuvio.tv.core.network.DnsService
import com.nuvio.tv.core.profile.ProfileManager
import com.nuvio.tv.core.torrent.TorrServerAddonConfig
import com.nuvio.tv.core.torrent.TorrServerAddonConfigData
import com.nuvio.tv.data.local.ProfileDataStoreFactory
import com.nuvio.tv.data.local.custom.CustomUiPreferencesDataStore
import com.nuvio.tv.data.local.custom.TtsSettingsDataStore
import com.nuvio.tv.features.livetv.LiveTvRepository
import com.nuvio.tv.features.livetv.LiveTvSettings
import com.nuvio.tv.features.livetv.LiveTvStalkerSettings
import com.nuvio.tv.features.livetv.LiveTvStorage
import com.nuvio.tv.features.livetv.LiveTvXtreamSettings
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import java.util.concurrent.atomic.AtomicBoolean

/**
 * Bridges non-ProfileDataStoreFactory custom settings (TorrServer, Live TV, Custom DNS DoH)
 * into a profile-scoped DataStore ("custom_extra_settings") so [com.nuvio.tv.core.sync.ProfileSettingsSyncService]
 * syncs 100% of fork customizations per profile via Nuvio's Supabase cloud blob.
 */
object CustomCloudSyncBridge {
    const val FEATURE = "custom_extra_settings"

    /**
     * Hardware/device-dependent custom preference keys that stay strictly local
     * and are never pushed to or overwritten by Supabase cloud sync.
     * (SurroundForkDataStore is excluded entirely at the feature level.)
     */
    private val localOnlyCustomKeys: Map<String, Set<String>> = mapOf(
        CustomUiPreferencesDataStore.FEATURE to setOf(
            "gpu_offscreen_compositing_enabled"
        ),
        TtsSettingsDataStore.FEATURE to setOf(
            "tts_auto_stereo_downmix",
            "tts_surround_ac3_mix_enabled",
            "tts_surround_duck_volume",
            "tts_surround_lead_ms"
        )
    )

    fun isLocalOnlyCustomKey(feature: String, keyName: String): Boolean {
        if (keyName.startsWith("migrated_from_")) return true
        return keyName in localOnlyCustomKeys[feature].orEmpty()
    }

    fun localOnlyKeysForFeature(feature: String): Set<String> =
        localOnlyCustomKeys[feature].orEmpty()

    private val gson = Gson()
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val autoSyncAttached = AtomicBoolean(false)

    @Volatile
    private var applyingFromCloud: Boolean = false

    @Volatile
    private var torrServerConfigRef: TorrServerAddonConfig? = null

    @Volatile
    private var factoryRef: ProfileDataStoreFactory? = null

    @Volatile
    private var profileManagerRef: ProfileManager? = null

    @Volatile
    private var pendingMirrorJob: Job? = null

    @Volatile
    private var torrServerObserverJob: Job? = null

    // TorrServer keys
    private val keyTsEnabled = booleanPreferencesKey("torrserver_enabled")
    private val keyTsEmbedded = booleanPreferencesKey("torrserver_use_embedded")
    private val keyTsServerUrl = stringPreferencesKey("torrserver_server_url")
    private val keyTsAddonUrl = stringPreferencesKey("torrserver_addon_url")
    private val keyTsAuthUser = stringPreferencesKey("torrserver_auth_username")
    private val keyTsAuthPass = stringPreferencesKey("torrserver_auth_password")
    private val keyTsPreload = booleanPreferencesKey("torrserver_preload")
    private val keyTsSaveToDb = booleanPreferencesKey("torrserver_save_to_db")
    private val keyTsGst = booleanPreferencesKey("torrserver_gst")

    // Live TV keys
    private val keyLiveTvNavEnabled = booleanPreferencesKey("livetv_nav_enabled")
    private val keyLiveTvPlaylistUrl = stringPreferencesKey("livetv_playlist_url")
    private val keyLiveTvPlaylistsBlob = stringPreferencesKey("livetv_playlists_blob")
    private val keyLiveTvFavoritesBlob = stringPreferencesKey("livetv_favorites_blob")
    private val keyLiveTvSettings = stringPreferencesKey("livetv_settings")
    private val keyLiveTvStalker = stringPreferencesKey("livetv_stalker_settings")
    private val keyLiveTvXtream = stringPreferencesKey("livetv_xtream_settings")

    // Custom DNS (ArcDns) keys
    private val keyDnsService = stringPreferencesKey("dns_service")
    private val keyDnsCustomUrl = stringPreferencesKey("dns_custom_url")

    fun attachTorrServerConfig(config: TorrServerAddonConfig) {
        if (torrServerConfigRef === config && torrServerObserverJob?.isActive == true) return
        torrServerObserverJob?.cancel()
        torrServerConfigRef = config
        startTorrServerObserverIfReady()
    }

    fun attachAutoSync(factory: ProfileDataStoreFactory, profileManager: ProfileManager) {
        factoryRef = factory
        profileManagerRef = profileManager
        if (autoSyncAttached.compareAndSet(false, true)) {
            ArcDns.onChange { notifyLocalChanged() }
            LiveTvStorage.onSettingsChanged = { notifyLocalChanged() }
        }
        startTorrServerObserverIfReady()
    }

    private fun startTorrServerObserverIfReady() {
        val config = torrServerConfigRef ?: return
        if (factoryRef == null || profileManagerRef == null) return
        if (torrServerObserverJob?.isActive == true) return
        torrServerObserverJob = scope.launch {
            var initialized = false
            config.config.collectLatest {
                if (!initialized) {
                    initialized = true
                    return@collectLatest
                }
                notifyLocalChanged()
            }
        }
    }

    fun notifyLocalChanged() {
        if (applyingFromCloud) return
        val factory = factoryRef ?: return
        val profileId = profileManagerRef?.activeProfileId?.value ?: return
        pendingMirrorJob?.cancel()
        pendingMirrorJob = scope.launch {
            delay(300L)
            syncLocalToSnapshot(factory, profileId)
        }
    }

    suspend fun syncLocalToSnapshot(factory: ProfileDataStoreFactory, profileId: Int) {
        runCatching {
            val ts = torrServerConfigRef?.config?.first()
            val dns = ArcDns.choice.value
            val navEnabled = LiveTvStorage.loadNavigationEnabled()
            val playlistUrl = LiveTvStorage.loadPlaylistUrl()
            val playlistsBlob = LiveTvStorage.loadPlaylistsBlob()
            val favoritesBlob = LiveTvStorage.loadFavoriteChannelIdsBlob()
            val liveTvSettingsJson = runCatching { gson.toJson(LiveTvStorage.loadLiveTvSettings()) }.getOrNull()
            val stalkerJson = runCatching { gson.toJson(LiveTvStorage.loadStalkerSettings()) }.getOrNull()
            val xtreamJson = runCatching { gson.toJson(LiveTvStorage.loadXtreamSettings()) }.getOrNull()

            val store = factory.get(profileId, FEATURE)
            val cur = store.data.first()

            val needsWrite =
                (ts != null && (
                    cur[keyTsEnabled] != ts.enabled ||
                        cur[keyTsEmbedded] != ts.useEmbeddedServer ||
                        cur[keyTsServerUrl] != ts.serverUrl ||
                        cur[keyTsAddonUrl] != ts.addonUrl ||
                        cur[keyTsAuthUser] != ts.authUsername ||
                        cur[keyTsAuthPass] != ts.authPassword ||
                        cur[keyTsPreload] != ts.preload ||
                        cur[keyTsSaveToDb] != ts.saveToDb ||
                        cur[keyTsGst] != ts.gst
                    )) ||
                cur[keyDnsService] != dns.service.id ||
                cur[keyDnsCustomUrl] != dns.customUrl ||
                (navEnabled != null && cur[keyLiveTvNavEnabled] != navEnabled) ||
                (playlistUrl != null && cur[keyLiveTvPlaylistUrl] != playlistUrl) ||
                (playlistsBlob != null && cur[keyLiveTvPlaylistsBlob] != playlistsBlob) ||
                (favoritesBlob != null && cur[keyLiveTvFavoritesBlob] != favoritesBlob) ||
                (liveTvSettingsJson != null && cur[keyLiveTvSettings] != liveTvSettingsJson) ||
                (stalkerJson != null && cur[keyLiveTvStalker] != stalkerJson) ||
                (xtreamJson != null && cur[keyLiveTvXtream] != xtreamJson)

            if (!needsWrite) return

            store.edit { dst ->
                if (ts != null) {
                    dst[keyTsEnabled] = ts.enabled
                    dst[keyTsEmbedded] = ts.useEmbeddedServer
                    dst[keyTsServerUrl] = ts.serverUrl
                    dst[keyTsAddonUrl] = ts.addonUrl
                    dst[keyTsAuthUser] = ts.authUsername
                    dst[keyTsAuthPass] = ts.authPassword
                    dst[keyTsPreload] = ts.preload
                    dst[keyTsSaveToDb] = ts.saveToDb
                    dst[keyTsGst] = ts.gst
                }
                dst[keyDnsService] = dns.service.id
                dst[keyDnsCustomUrl] = dns.customUrl
                navEnabled?.let { dst[keyLiveTvNavEnabled] = it }
                playlistUrl?.let { dst[keyLiveTvPlaylistUrl] = it }
                playlistsBlob?.let { dst[keyLiveTvPlaylistsBlob] = it }
                favoritesBlob?.let { dst[keyLiveTvFavoritesBlob] = it }
                liveTvSettingsJson?.let { dst[keyLiveTvSettings] = it }
                stalkerJson?.let { dst[keyLiveTvStalker] = it }
                xtreamJson?.let { dst[keyLiveTvXtream] = it }
            }
        }
    }

    suspend fun applySnapshotToLocal(factory: ProfileDataStoreFactory, profileId: Int) {
        applyingFromCloud = true
        try {
            runCatching {
                val prefs = factory.get(profileId, FEATURE).data.first()
                if (prefs.asMap().isEmpty()) return

                // 1. Restore TorrServer
                val tsRef = torrServerConfigRef
                if (tsRef != null && keyTsEnabled in prefs) {
                    val current = tsRef.config.first()
                    val restored = TorrServerAddonConfigData(
                        enabled = prefs[keyTsEnabled] ?: current.enabled,
                        useEmbeddedServer = prefs[keyTsEmbedded] ?: current.useEmbeddedServer,
                        serverUrl = prefs[keyTsServerUrl] ?: current.serverUrl,
                        addonUrl = prefs[keyTsAddonUrl] ?: current.addonUrl,
                        authUsername = prefs[keyTsAuthUser] ?: current.authUsername,
                        authPassword = prefs[keyTsAuthPass] ?: current.authPassword,
                        preload = prefs[keyTsPreload] ?: current.preload,
                        saveToDb = prefs[keyTsSaveToDb] ?: current.saveToDb,
                        gst = prefs[keyTsGst] ?: current.gst
                    )
                    if (restored != current) {
                        tsRef.updateConfig(restored)
                    }
                }

                // 2. Restore Custom DNS (DoH)
                val dnsServiceId = prefs[keyDnsService]
                if (dnsServiceId != null) {
                    val restoredDns = DnsChoice(
                        service = DnsService.fromId(dnsServiceId),
                        customUrl = prefs[keyDnsCustomUrl].orEmpty()
                    )
                    if (ArcDns.choice.value != restoredDns) {
                        ArcDns.set(restoredDns)
                    }
                }

                // 3. Restore Live TV settings & playlists
                prefs[keyLiveTvNavEnabled]?.let { enabled ->
                    LiveTvStorage.saveNavigationEnabled(enabled)
                    runCatching { LiveTvRepository.setNavigationEnabled(enabled) }
                }
                prefs[keyLiveTvPlaylistUrl]?.let { LiveTvStorage.savePlaylistUrl(it) }
                prefs[keyLiveTvPlaylistsBlob]?.let { LiveTvStorage.savePlaylistsBlob(it) }
                prefs[keyLiveTvFavoritesBlob]?.let { LiveTvStorage.saveFavoriteChannelIdsBlob(it) }
                prefs[keyLiveTvSettings]?.let { json ->
                    runCatching { gson.fromJson(json, LiveTvSettings::class.java) }
                        .getOrNull()
                        ?.let { LiveTvStorage.saveLiveTvSettings(it) }
                }
                prefs[keyLiveTvStalker]?.let { json ->
                    runCatching { gson.fromJson(json, LiveTvStalkerSettings::class.java) }
                        .getOrNull()
                        ?.let { LiveTvStorage.saveStalkerSettings(it) }
                }
                prefs[keyLiveTvXtream]?.let { json ->
                    runCatching { gson.fromJson(json, LiveTvXtreamSettings::class.java) }
                        .getOrNull()
                        ?.let { LiveTvStorage.saveXtreamSettings(it) }
                }
            }
        } finally {
            applyingFromCloud = false
        }
    }
}
