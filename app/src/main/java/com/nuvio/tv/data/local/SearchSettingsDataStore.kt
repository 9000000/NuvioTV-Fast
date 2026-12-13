package com.nuvio.tv.data.local

import androidx.compose.runtime.Immutable
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringSetPreferencesKey
import com.nuvio.tv.core.profile.ProfileManager
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import javax.inject.Inject
import javax.inject.Singleton

@Immutable
data class SearchFilterSettings(
    val disabledAddonUrls: Set<String> = emptySet(),
    val disabledCatalogKeys: Set<String> = emptySet()
)

/**
 * Profile-scoped search preferences storing per-addon and per-catalog search exclusions (opt-out).
 *
 * Every searchable add-on and catalog is enabled for keyword search unless its normalized URL is
 * in [SearchFilterSettings.disabledAddonUrls] or its catalog key is in
 * [SearchFilterSettings.disabledCatalogKeys]. Toggling preferences here never mutates `Addon.enabled`
 * and therefore leaves Home, Discover, Meta Details, Streams, and Subtitles untouched.
 */
@Singleton
@OptIn(ExperimentalCoroutinesApi::class)
class SearchSettingsDataStore @Inject constructor(
    private val factory: ProfileDataStoreFactory,
    private val profileManager: ProfileManager
) {
    companion object {
        const val FEATURE = "search_settings"
        private const val MANIFEST_SUFFIX = "/manifest.json"
        private val disabledSearchAddonUrlsKey = stringSetPreferencesKey("disabled_search_addon_urls")
        private val disabledSearchCatalogKeysKey = stringSetPreferencesKey("disabled_search_catalog_keys")

        /**
         * Canonicalizes an add-on base or manifest URL so `https://host/`, `https://host/manifest.json`,
         * and case variants map consistently to the same search exclusion key.
         */
        fun normalizeAddonUrlKey(url: String): String {
            val trimmed = url.trim().trimEnd('/')
            if (trimmed.isEmpty()) return ""
            val queryStart = trimmed.indexOf('?')
            val path = if (queryStart >= 0) trimmed.substring(0, queryStart) else trimmed
            val query = if (queryStart >= 0) trimmed.substring(queryStart) else ""
            val cleanPath = if (path.endsWith(MANIFEST_SUFFIX, ignoreCase = true)) {
                path.dropLast(MANIFEST_SUFFIX.length).trimEnd('/')
            } else {
                path.trimEnd('/')
            }
            return (cleanPath + query).lowercase()
        }

        /**
         * Builds the stable exclusion key for a searchable catalog inside an add-on, scoped by
         * normalized add-on URL (or fallback ID), content type, and catalog ID.
         */
        fun catalogPreferenceKey(
            addonBaseUrl: String,
            catalogType: String,
            catalogId: String,
            addonId: String = ""
        ): String {
            val addonKey = normalizeAddonUrlKey(addonBaseUrl)
                .ifEmpty { addonId.trim().lowercase() }
            val normalizedType = catalogType.trim().lowercase()
            val normalizedId = catalogId.trim()
            return if (addonKey.isEmpty() || normalizedId.isEmpty()) {
                ""
            } else {
                "$addonKey|$normalizedType|$normalizedId"
            }
        }

        private fun normalizeUrlSet(raw: Set<String>?): Set<String> =
            raw?.map(::normalizeAddonUrlKey)
                ?.filter { it.isNotEmpty() }
                ?.toSet()
                .orEmpty()

        private fun normalizeKeySet(raw: Set<String>?): Set<String> =
            raw?.map { it.trim() }
                ?.filter { it.isNotEmpty() }
                ?.toSet()
                .orEmpty()
    }

    private fun store(profileId: Int = profileManager.activeProfileId.value) =
        factory.get(profileId, FEATURE)

    val searchFilterSettings: Flow<SearchFilterSettings> = profileManager.activeProfileId
        .flatMapLatest { profileId ->
            store(profileId).data.map { preferences ->
                SearchFilterSettings(
                    disabledAddonUrls = normalizeUrlSet(preferences[disabledSearchAddonUrlsKey]),
                    disabledCatalogKeys = normalizeKeySet(preferences[disabledSearchCatalogKeysKey])
                )
            }
        }
        .distinctUntilChanged()

    val disabledSearchAddonUrls: Flow<Set<String>> = searchFilterSettings
        .map { it.disabledAddonUrls }
        .distinctUntilChanged()

    val disabledSearchCatalogKeys: Flow<Set<String>> = searchFilterSettings
        .map { it.disabledCatalogKeys }
        .distinctUntilChanged()

    fun isAddonSearchEnabled(addonBaseUrl: String): Flow<Boolean> {
        val normalized = normalizeAddonUrlKey(addonBaseUrl)
        if (normalized.isEmpty()) return flowOf(true)
        return disabledSearchAddonUrls.map { normalized !in it }
    }

    fun isAddonSearchEnabled(addonBaseUrl: String, disabledUrls: Set<String>): Boolean {
        val normalized = normalizeAddonUrlKey(addonBaseUrl)
        return normalized.isEmpty() || normalized !in disabledUrls
    }

    fun isCatalogSearchEnabled(
        addonBaseUrl: String,
        catalogType: String,
        catalogId: String,
        settings: SearchFilterSettings,
        addonId: String = ""
    ): Boolean {
        if (!isAddonSearchEnabled(addonBaseUrl, settings.disabledAddonUrls)) return false
        val catalogKey = catalogPreferenceKey(addonBaseUrl, catalogType, catalogId, addonId)
        return catalogKey.isEmpty() || catalogKey !in settings.disabledCatalogKeys
    }

    suspend fun setAddonSearchEnabled(
        addonBaseUrl: String,
        enabled: Boolean,
        catalogKeysToClear: Collection<String> = emptyList()
    ) {
        val normalized = normalizeAddonUrlKey(addonBaseUrl)
        if (normalized.isEmpty()) return
        val keysToClear = catalogKeysToClear.map { it.trim() }.filter { it.isNotEmpty() }.toSet()
        store().edit { preferences ->
            val currentUrls = normalizeUrlSet(preferences[disabledSearchAddonUrlsKey])
            preferences[disabledSearchAddonUrlsKey] = if (enabled) {
                currentUrls - normalized
            } else {
                currentUrls + normalized
            }
            if (enabled && keysToClear.isNotEmpty()) {
                val currentCatalogs = normalizeKeySet(preferences[disabledSearchCatalogKeysKey])
                preferences[disabledSearchCatalogKeysKey] = currentCatalogs - keysToClear
            }
        }
    }

    suspend fun setCatalogSearchEnabled(
        addonBaseUrl: String,
        catalogType: String,
        catalogId: String,
        enabled: Boolean,
        addonId: String = ""
    ) {
        val catalogKey = catalogPreferenceKey(addonBaseUrl, catalogType, catalogId, addonId)
        if (catalogKey.isEmpty()) return
        store().edit { preferences ->
            val current = normalizeKeySet(preferences[disabledSearchCatalogKeysKey])
            preferences[disabledSearchCatalogKeysKey] = if (enabled) {
                current - catalogKey
            } else {
                current + catalogKey
            }
        }
    }

    suspend fun enableSingleCatalog(
        addonBaseUrl: String,
        enabledCatalogKey: String,
        siblingCatalogKeys: Collection<String>
    ) {
        val normalizedUrl = normalizeAddonUrlKey(addonBaseUrl)
        val normalizedEnabledKey = enabledCatalogKey.trim()
        if (normalizedEnabledKey.isEmpty()) return
        val siblingSet = siblingCatalogKeys.map { it.trim() }.filter { it.isNotEmpty() }.toSet()
        store().edit { preferences ->
            if (normalizedUrl.isNotEmpty()) {
                val currentUrls = normalizeUrlSet(preferences[disabledSearchAddonUrlsKey])
                preferences[disabledSearchAddonUrlsKey] = currentUrls - normalizedUrl
            }
            val currentCatalogs = normalizeKeySet(preferences[disabledSearchCatalogKeysKey])
            preferences[disabledSearchCatalogKeysKey] =
                (currentCatalogs + (siblingSet - normalizedEnabledKey)) - normalizedEnabledKey
        }
    }

    suspend fun setAllSearchEnabled(
        addonBaseUrls: Collection<String>,
        catalogKeys: Collection<String> = emptyList(),
        enabled: Boolean
    ) {
        val normalizedTargets = addonBaseUrls
            .map(::normalizeAddonUrlKey)
            .filter { it.isNotEmpty() }
            .toSet()
        val normalizedCatalogKeys = catalogKeys.map { it.trim() }.filter { it.isNotEmpty() }.toSet()
        if (normalizedTargets.isEmpty() && normalizedCatalogKeys.isEmpty()) return
        store().edit { preferences ->
            if (normalizedTargets.isNotEmpty()) {
                val currentUrls = normalizeUrlSet(preferences[disabledSearchAddonUrlsKey])
                preferences[disabledSearchAddonUrlsKey] = if (enabled) {
                    currentUrls - normalizedTargets
                } else {
                    currentUrls + normalizedTargets
                }
            }
            if (enabled && normalizedCatalogKeys.isNotEmpty()) {
                val currentCatalogs = normalizeKeySet(preferences[disabledSearchCatalogKeysKey])
                preferences[disabledSearchCatalogKeysKey] = currentCatalogs - normalizedCatalogKeys
            }
        }
    }

    suspend fun setAllAddonsSearchEnabled(addonBaseUrls: Collection<String>, enabled: Boolean) {
        setAllSearchEnabled(addonBaseUrls = addonBaseUrls, enabled = enabled)
    }
}
