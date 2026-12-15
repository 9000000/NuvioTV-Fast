package com.nuvio.tv.core.sync.custom

import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import com.google.gson.Gson
import com.nuvio.tv.core.network.ArcDns
import com.nuvio.tv.core.network.DnsChoice
import com.nuvio.tv.core.network.DnsService
import com.nuvio.tv.core.profile.ProfileManager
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
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import java.util.concurrent.atomic.AtomicBoolean

/**
 * Bridges non-ProfileDataStoreFactory custom settings (Live TV, Custom DNS DoH)
 * into a profile-scoped DataStore ("custom_extra_settings") so [com.nuvio.tv.core.sync.ProfileSettingsSyncService]
 * syncs them per profile via Nuvio's Supabase cloud blob. TorrServer stays device-local.
 */
object CustomCloudSyncBridge {
    const val FEATURE = "custom_extra_settings"
    internal const val MAX_CLOUD_PLAYLISTS_BLOB_CHARS = 256 * 1024

    internal fun sanitizeCloudPlaylistsBlob(blob: String?): String? =
        blob?.takeIf { it.length <= MAX_CLOUD_PLAYLISTS_BLOB_CHARS }

    /**
     * Device-local custom preference keys that stay strictly local and are never
     * pushed to or overwritten by Supabase cloud sync.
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
        ),
        FEATURE to setOf(
            "torrserver_enabled",
            "torrserver_use_embedded",
            "torrserver_server_url",
            "torrserver_addon_url",
            "torrserver_auth_username",
            "torrserver_auth_password",
            "torrserver_preload",
            "torrserver_save_to_db",
            "torrserver_gst"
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
    private var pendingCloudDnsChoice: DnsChoice? = null

    @Volatile
    private var factoryRef: ProfileDataStoreFactory? = null

    @Volatile
    private var profileManagerRef: ProfileManager? = null

    @Volatile
    private var pendingMirrorJob: Job? = null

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

    fun attachAutoSync(factory: ProfileDataStoreFactory, profileManager: ProfileManager) {
        factoryRef = factory
        profileManagerRef = profileManager
        if (autoSyncAttached.compareAndSet(false, true)) {
            ArcDns.onChange {
                val applied = pendingCloudDnsChoice
                if (applied != null) {
                    pendingCloudDnsChoice = null
                    if (ArcDns.choice.value == applied) return@onChange
                }
                notifyLocalChanged()
            }
            LiveTvStorage.onSettingsChanged = { notifyLocalChanged() }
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
            val dns = ArcDns.choice.value
            val navEnabled = LiveTvStorage.loadNavigationEnabled()
            val playlistUrl = LiveTvStorage.loadPlaylistUrl()
            val rawPlaylistsBlob = LiveTvStorage.loadPlaylistsBlob()
            val playlistsBlob = sanitizeCloudPlaylistsBlob(rawPlaylistsBlob)
            val dropOversizedBlob = rawPlaylistsBlob != null && playlistsBlob == null
            if (dropOversizedBlob) {
                runCatching {
                    android.util.Log.w(
                        "CustomCloudSyncBridge",
                        "Skipping oversized livetv_playlists_blob from cloud snapshot (${rawPlaylistsBlob.length} chars)"
                    )
                }
            }
            val favoritesBlob = LiveTvStorage.loadFavoriteChannelIdsBlob()
            val liveTvSettingsJson = runCatching { gson.toJson(LiveTvStorage.loadLiveTvSettings()) }.getOrNull()
            val stalkerJson = runCatching { gson.toJson(LiveTvStorage.loadStalkerSettings()) }.getOrNull()
            val xtreamJson = runCatching { gson.toJson(LiveTvStorage.loadXtreamSettings()) }.getOrNull()

            val store = factory.get(profileId, FEATURE)
            val cur = store.data.first()

            val needsWrite =
                cur[keyDnsService] != dns.service.id ||
                cur[keyDnsCustomUrl] != dns.customUrl ||
                (navEnabled != null && cur[keyLiveTvNavEnabled] != navEnabled) ||
                (playlistUrl != null && cur[keyLiveTvPlaylistUrl] != playlistUrl) ||
                (playlistsBlob != null && cur[keyLiveTvPlaylistsBlob] != playlistsBlob) ||
                (dropOversizedBlob && cur[keyLiveTvPlaylistsBlob] != null) ||
                (favoritesBlob != null && cur[keyLiveTvFavoritesBlob] != favoritesBlob) ||
                (liveTvSettingsJson != null && cur[keyLiveTvSettings] != liveTvSettingsJson) ||
                (stalkerJson != null && cur[keyLiveTvStalker] != stalkerJson) ||
                (xtreamJson != null && cur[keyLiveTvXtream] != xtreamJson)

            if (!needsWrite) return

            store.edit { dst ->
                dst[keyDnsService] = dns.service.id
                dst[keyDnsCustomUrl] = dns.customUrl
                navEnabled?.let { dst[keyLiveTvNavEnabled] = it }
                playlistUrl?.let { dst[keyLiveTvPlaylistUrl] = it }
                if (dropOversizedBlob) {
                    dst.remove(keyLiveTvPlaylistsBlob)
                } else {
                    playlistsBlob?.let { dst[keyLiveTvPlaylistsBlob] = it }
                }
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

                // 1. Restore Custom DNS (DoH) without echoing ArcDns's async listener back as a local edit
                val dnsServiceId = prefs[keyDnsService]
                if (dnsServiceId != null) {
                    val restoredDns = DnsChoice(
                        service = DnsService.fromId(dnsServiceId),
                        customUrl = prefs[keyDnsCustomUrl].orEmpty()
                    )
                    if (ArcDns.choice.value != restoredDns) {
                        pendingCloudDnsChoice = restoredDns
                        ArcDns.set(restoredDns)
                    }
                }

                // 2. Restore Live TV settings & playlists, then reload repository state once
                var touchedLiveTv = false
                prefs[keyLiveTvNavEnabled]?.let {
                    LiveTvStorage.saveNavigationEnabled(it)
                    touchedLiveTv = true
                }
                prefs[keyLiveTvPlaylistUrl]?.let {
                    LiveTvStorage.savePlaylistUrl(it)
                    touchedLiveTv = true
                }
                sanitizeCloudPlaylistsBlob(prefs[keyLiveTvPlaylistsBlob])?.let {
                    LiveTvStorage.savePlaylistsBlob(it)
                    touchedLiveTv = true
                }
                prefs[keyLiveTvFavoritesBlob]?.let {
                    LiveTvStorage.saveFavoriteChannelIdsBlob(it)
                    touchedLiveTv = true
                }
                prefs[keyLiveTvSettings]?.let { json ->
                    runCatching { gson.fromJson(json, LiveTvSettings::class.java) }
                        .getOrNull()
                        ?.let {
                            LiveTvStorage.saveLiveTvSettings(it)
                            touchedLiveTv = true
                        }
                }
                prefs[keyLiveTvStalker]?.let { json ->
                    runCatching { gson.fromJson(json, LiveTvStalkerSettings::class.java) }
                        .getOrNull()
                        ?.let {
                            LiveTvStorage.saveStalkerSettings(it)
                            touchedLiveTv = true
                        }
                }
                prefs[keyLiveTvXtream]?.let { json ->
                    runCatching { gson.fromJson(json, LiveTvXtreamSettings::class.java) }
                        .getOrNull()
                        ?.let {
                            LiveTvStorage.saveXtreamSettings(it)
                            touchedLiveTv = true
                        }
                }
                if (touchedLiveTv) {
                    runCatching { LiveTvRepository.reloadFromStorage() }
                }
            }
        } finally {
            applyingFromCloud = false
        }
    }
}
