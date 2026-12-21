package com.nuvio.tv.data.repository

import android.content.Context
import android.os.SystemClock
import android.util.Log
import com.nuvio.tv.core.network.NetworkResult
import com.nuvio.tv.core.network.safeApiCall
import com.nuvio.tv.core.poster.CustomPosterScreen
import com.nuvio.tv.core.poster.patternForScreen
import com.nuvio.tv.core.poster.withCustomPosterUrls
import com.nuvio.tv.core.profile.ProfileManager
import com.nuvio.tv.data.mapper.toDomainOrNull
import com.nuvio.tv.data.mediaserver.ServerCatalog
import com.nuvio.tv.data.mediaserver.messageRes
import com.nuvio.tv.data.mediaserver.serverFailure
import com.nuvio.tv.data.local.LayoutPreferenceDataStore
import com.nuvio.tv.data.remote.api.AddonApi
import com.nuvio.tv.data.remote.dto.CatalogResponseDto
import com.nuvio.tv.domain.model.CatalogRow
import com.nuvio.tv.domain.model.ContentType
import com.nuvio.tv.domain.model.MetaPreview
import com.nuvio.tv.domain.repository.CatalogRepository
import com.squareup.moshi.Moshi
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import java.io.File
import java.net.URLEncoder
import java.util.Collections
import java.util.concurrent.ConcurrentHashMap
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class CatalogRepositoryImpl(
    private val context: Context,
    private val api: AddonApi,
    private val layoutPreferenceDataStore: LayoutPreferenceDataStore,
    private val serverCatalog: ServerCatalog,
    private val activeProfileIdFlow: StateFlow<Int>? = null,
    prefetchDispatcher: CoroutineDispatcher = Dispatchers.IO,
    private val elapsedRealtimeMs: () -> Long = SystemClock::elapsedRealtime,
    private val enableMemoryAndDiskCache: Boolean = false
) : CatalogRepository {
    @Inject
    constructor(
        @ApplicationContext context: Context,
        api: AddonApi,
        layoutPreferenceDataStore: LayoutPreferenceDataStore,
        serverCatalog: ServerCatalog,
        profileManager: ProfileManager
    ) : this(
        context = context,
        api = api,
        layoutPreferenceDataStore = layoutPreferenceDataStore,
        serverCatalog = serverCatalog,
        activeProfileIdFlow = profileManager.activeProfileId,
        prefetchDispatcher = Dispatchers.IO,
        elapsedRealtimeMs = SystemClock::elapsedRealtime,
        enableMemoryAndDiskCache = true
    )

    companion object {
        private const val TAG = "CatalogRepository"
        private const val PREFETCH_TTL_MS = 30_000L
        private const val IN_FLIGHT_PREFETCH_MAX_AGE_MS = PREFETCH_TTL_MS * 2L
        private const val MAX_PREFETCH_CONCURRENCY = 3

        // In-memory freshness cache: short TTL, drop-stale, skip-network-on-hit.
        private const val CATALOG_CACHE_TTL_MS = 90_000L
        private const val CATALOG_CACHE_MAX_ENTRIES = 64
        private const val SEARCH_CACHE_MAX_ENTRIES = 48

        private const val DISK_CACHE_DIR_NAME = "catalog_rows"
        private const val LEGACY_DISK_CACHE_FILE_NAME = "catalog_rows_v1.json"

        private data class CacheEntry(val row: CatalogRow, val storedAtMs: Long)

        private val catalogCache: MutableMap<String, CacheEntry> = lruCache(CATALOG_CACHE_MAX_ENTRIES)
        private val searchCache: MutableMap<String, CacheEntry> = lruCache(SEARCH_CACHE_MAX_ENTRIES)

        private fun lruCache(maxEntries: Int): MutableMap<String, CacheEntry> =
            Collections.synchronizedMap(
                object : LinkedHashMap<String, CacheEntry>(16, 0.75f, true) {
                    override fun removeEldestEntry(eldest: Map.Entry<String, CacheEntry>): Boolean =
                        size > maxEntries
                }
            )

        private fun cacheFor(extraArgs: Map<String, String>): MutableMap<String, CacheEntry> =
            if (extraArgs.containsKey("search")) searchCache else catalogCache
    }

    private class PrefetchedCatalogEntry(
        val createdAtMs: Long,
        val deferred: Deferred<NetworkResult<CatalogRow>>,
        @Volatile var completedAtMs: Long? = null
    ) {
        fun isExpired(nowMs: Long): Boolean {
            if (deferred.isCancelled) return true
            val completedAt = completedAtMs
            return if (completedAt != null) {
                nowMs - completedAt > PREFETCH_TTL_MS
            } else {
                nowMs - createdAtMs > IN_FLIGHT_PREFETCH_MAX_AGE_MS
            }
        }
    }

    private val moshi: Moshi = Moshi.Builder().build()
    private val catalogResponseAdapter = moshi.adapter(CatalogResponseDto::class.java)

    @Volatile private var cachedPosterPattern: String? = null
    @Volatile private var cachedEnabledScreens: Set<CustomPosterScreen>? = null

    private val prefetchScope = CoroutineScope(SupervisorJob() + prefetchDispatcher)
    private val prefetchSemaphore = Semaphore(MAX_PREFETCH_CONCURRENCY)
    private val prefetchedCatalogs = ConcurrentHashMap<String, PrefetchedCatalogEntry>()

    private val ioScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val diskStore: CatalogDiskStore? by lazy {
        if (!enableMemoryAndDiskCache) return@lazy null
        runCatching {
            val cacheDir = context.cacheDir
            CatalogDiskStore(
                dir = File(cacheDir, DISK_CACHE_DIR_NAME),
                legacyFiles = listOf(File(cacheDir, LEGACY_DISK_CACHE_FILE_NAME)),
                scope = ioScope
            )
        }.getOrNull()
    }

    init {
        activeProfileIdFlow?.let { flow ->
            prefetchScope.launch(start = CoroutineStart.UNDISPATCHED) {
                flow.drop(1).collect {
                    clearPrefetchedCatalogs()
                    if (enableMemoryAndDiskCache) {
                        catalogCache.clear()
                        searchCache.clear()
                    }
                }
            }
        }
        if (enableMemoryAndDiskCache) {
            ioScope.launch { runCatching { diskStore?.warm() } }
            ioScope.launch {
                try {
                    layoutPreferenceDataStore.customPosterUrlPattern.collect { pattern ->
                        cachedPosterPattern = pattern
                    }
                } catch (e: CancellationException) {
                    throw e
                } catch (_: Throwable) {
                }
            }
            ioScope.launch {
                try {
                    layoutPreferenceDataStore.customPosterEnabledScreens.collect { screens ->
                        cachedEnabledScreens = screens
                    }
                } catch (e: CancellationException) {
                    throw e
                } catch (_: Throwable) {
                }
            }
        }
    }

    private fun prefetchCacheKey(
        profileId: Int,
        url: String,
        posterScreen: CustomPosterScreen
    ): String = "$profileId|$url|${posterScreen.name}"

    private fun evictExpiredPrefetches(nowMs: Long) {
        for ((key, entry) in prefetchedCatalogs) {
            if (entry.isExpired(nowMs)) {
                if (prefetchedCatalogs.remove(key, entry)) {
                    entry.deferred.cancel()
                }
            }
        }
    }

    override fun prefetchCatalog(
        addonBaseUrl: String,
        addonId: String,
        addonName: String,
        catalogId: String,
        catalogName: String,
        type: String,
        skipStep: Int,
        supportsSkip: Boolean,
        posterScreen: CustomPosterScreen,
        profileId: Int?
    ) {
        if (ServerCatalog.isServerAddon(addonBaseUrl)) return
        val currentActiveProfileId = activeProfileIdFlow?.value
        val targetProfileId = profileId ?: currentActiveProfileId ?: 1
        if (profileId != null && currentActiveProfileId != null && currentActiveProfileId != profileId) {
            return
        }
        val url = buildCatalogUrl(addonBaseUrl, type, catalogId, skip = 0, extraArgs = emptyMap())
        val now = elapsedRealtimeMs()
        evictExpiredPrefetches(now)
        val cacheKey = prefetchCacheKey(targetProfileId, url, posterScreen)
        val existing = prefetchedCatalogs[cacheKey]
        if (existing != null && !existing.isExpired(now)) {
            return
        }
        val deferred = prefetchScope.async {
            if (activeProfileIdFlow != null && activeProfileIdFlow.value != targetProfileId) {
                throw CancellationException("Active profile changed before catalog prefetch")
            }
            prefetchSemaphore.withPermit {
                if (activeProfileIdFlow != null && activeProfileIdFlow.value != targetProfileId) {
                    throw CancellationException("Active profile changed during catalog prefetch")
                }
                fetchRemoteCatalog(
                    url = url,
                    addonBaseUrl = addonBaseUrl,
                    addonId = addonId,
                    addonName = addonName,
                    catalogId = catalogId,
                    catalogName = catalogName,
                    type = type,
                    skip = 0,
                    skipStep = skipStep,
                    extraArgs = emptyMap(),
                    supportsSkip = supportsSkip,
                    posterScreen = posterScreen
                )
            }
        }
        val entry = PrefetchedCatalogEntry(now, deferred)
        deferred.invokeOnCompletion { entry.completedAtMs = elapsedRealtimeMs() }
        val previous = prefetchedCatalogs.put(cacheKey, entry)
        previous?.deferred?.cancel()
        if (activeProfileIdFlow != null && activeProfileIdFlow.value != targetProfileId) {
            if (prefetchedCatalogs.remove(cacheKey, entry)) {
                entry.deferred.cancel()
            }
        }
    }

    override fun clearPrefetchedCatalogs() {
        val entries = prefetchedCatalogs.values.toList()
        prefetchedCatalogs.clear()
        entries.forEach { it.deferred.cancel() }
    }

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
        posterScreen: CustomPosterScreen
    ): Flow<NetworkResult<CatalogRow>> = getCatalog(
        addonBaseUrl = addonBaseUrl,
        addonId = addonId,
        addonName = addonName,
        catalogId = catalogId,
        catalogName = catalogName,
        type = type,
        skip = skip,
        skipStep = skipStep,
        extraArgs = extraArgs,
        supportsSkip = supportsSkip,
        posterScreen = posterScreen,
        bypassPrefetch = false
    )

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
        posterScreen: CustomPosterScreen,
        bypassPrefetch: Boolean
    ): Flow<NetworkResult<CatalogRow>> = flow {
        emit(NetworkResult.Loading)

        if (ServerCatalog.isServerAddon(addonBaseUrl)) {
            val row = try {
                serverCatalog.catalog(addonBaseUrl, addonId, addonName, catalogId, catalogName, type, skip, extraArgs)
            } catch (error: CancellationException) {
                throw error
            } catch (error: Exception) {
                emit(NetworkResult.Error(context.getString(error.serverFailure().messageRes())))
                return@flow
            }
            emit(NetworkResult.Success(row))
            return@flow
        }

        val url = buildCatalogUrl(addonBaseUrl, type, catalogId, skip, extraArgs)
        val effectivePosterPattern = resolveEffectivePosterPattern(posterScreen)
        fun CatalogRow.withPosterPattern(): CatalogRow =
            if (effectivePosterPattern.isBlank()) this else copy(items = items.withCustomPosterUrls(effectivePosterPattern))

        val consumerProfileId = activeProfileIdFlow?.value
        if (!bypassPrefetch && skip == 0 && extraArgs.isEmpty()) {
            val now = elapsedRealtimeMs()
            evictExpiredPrefetches(now)
            val cacheKey = prefetchCacheKey(consumerProfileId ?: 1, url, posterScreen)
            val prefetched = prefetchedCatalogs[cacheKey]
            if (prefetched != null && !prefetched.isExpired(now)) {
                val wasDone = prefetched.deferred.isCompleted
                val result = try {
                    prefetched.deferred.await()
                } catch (error: CancellationException) {
                    currentCoroutineContext().ensureActive()
                    prefetchedCatalogs.remove(cacheKey, prefetched)
                    if (consumerProfileId != null && activeProfileIdFlow?.value != consumerProfileId) {
                        return@flow
                    }
                    null
                }
                if (consumerProfileId != null && activeProfileIdFlow?.value != consumerProfileId) {
                    return@flow
                }
                if (result != null) {
                    prefetchedCatalogs.remove(cacheKey, prefetched)
                    when (result) {
                        is NetworkResult.Success -> {
                            emit(result)
                            return@flow
                        }
                        is NetworkResult.Error -> {
                            if (!wasDone) {
                                emit(result)
                                return@flow
                            }
                        }
                        NetworkResult.Loading -> Unit
                    }
                }
            }
        }

        // 1) In-memory freshness cache hit within TTL: serve and skip network
        if (enableMemoryAndDiskCache && !bypassPrefetch) {
            val memoryCache = cacheFor(extraArgs)
            val cached = memoryCache[url]
            if (cached != null) {
                if (elapsedRealtimeMs() - cached.storedAtMs <= CATALOG_CACHE_TTL_MS) {
                    Log.d(TAG, "Catalog cache hit type=$type catalogId=$catalogId skip=$skip url=$url")
                    emit(NetworkResult.Success(cached.row.withPosterPattern()))
                    return@flow
                } else {
                    memoryCache.remove(url)
                }
            }
        }

        // 2) Disk first-paint cache (first page of a row only). Serve stale immediately, then revalidate over network.
        val diskEligible = enableMemoryAndDiskCache && skip == 0 && extraArgs.isEmpty()
        var servedDiskRow: CatalogRow? = null
        if (diskEligible) {
            val diskRow = runCatching {
                readDiskRow(
                    url = url,
                    addonBaseUrl = addonBaseUrl,
                    addonId = addonId,
                    addonName = addonName,
                    catalogId = catalogId,
                    catalogName = catalogName,
                    type = type,
                    skip = skip,
                    skipStep = skipStep,
                    supportsSkip = supportsSkip
                )
            }.getOrNull()?.withPosterPattern()
            if (diskRow != null) {
                Log.d(TAG, "Catalog disk hit (serving stale, revalidating) type=$type catalogId=$catalogId url=$url")
                servedDiskRow = diskRow
                emit(NetworkResult.Success(diskRow))
            }
        }

        when (
            val result = fetchRemoteCatalog(
                url = url,
                addonBaseUrl = addonBaseUrl,
                addonId = addonId,
                addonName = addonName,
                catalogId = catalogId,
                catalogName = catalogName,
                type = type,
                skip = skip,
                skipStep = skipStep,
                extraArgs = extraArgs,
                supportsSkip = supportsSkip,
                posterScreen = posterScreen
            )
        ) {
            is NetworkResult.Success -> {
                if (servedDiskRow == null || servedDiskRow != result.data) {
                    emit(result)
                }
            }
            is NetworkResult.Error -> {
                // If we already served from disk, do not emit Error to disrupt user's view
                if (servedDiskRow == null) {
                    emit(result)
                }
            }
            NetworkResult.Loading -> Unit
        }
    }

    private suspend fun resolveEffectivePosterPattern(posterScreen: CustomPosterScreen): String {
        val posterPattern = cachedPosterPattern
            ?: layoutPreferenceDataStore.customPosterUrlPattern.first().also { cachedPosterPattern = it }
        val enabledScreens = cachedEnabledScreens
            ?: layoutPreferenceDataStore.customPosterEnabledScreens.first().also { cachedEnabledScreens = it }
        return patternForScreen(posterPattern, posterScreen, enabledScreens)
    }

    private suspend fun fetchRemoteCatalog(
        url: String,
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
        posterScreen: CustomPosterScreen
    ): NetworkResult<CatalogRow> {
        Log.d(
            TAG,
            "Fetching catalog addonId=$addonId addonName=$addonName type=$type catalogId=$catalogId skip=$skip skipStep=$skipStep supportsSkip=$supportsSkip url=$url"
        )

        return when (val result = safeApiCall(context) { api.getCatalog(url) }) {
            is NetworkResult.Success -> {
                val catalogRow = buildCatalogRow(
                    data = result.data,
                    addonBaseUrl = addonBaseUrl,
                    addonId = addonId,
                    addonName = addonName,
                    catalogId = catalogId,
                    catalogName = catalogName,
                    type = type,
                    skip = skip,
                    skipStep = skipStep,
                    supportsSkip = supportsSkip,
                    extraArgs = extraArgs
                )
                Log.d(
                    TAG,
                    "Catalog fetch success addonId=$addonId type=$type catalogId=$catalogId items=${catalogRow.items.size}"
                )

                if (enableMemoryAndDiskCache) {
                    cacheFor(extraArgs)[url] = CacheEntry(catalogRow, elapsedRealtimeMs())
                    if (skip == 0 && extraArgs.isEmpty()) {
                        val data = result.data
                        runCatching {
                            diskStore?.put(url, data.metas.size) { sink -> catalogResponseAdapter.toJson(sink, data) }
                        }
                    }
                }

                val effectivePosterPattern = resolveEffectivePosterPattern(posterScreen)
                val shownRow = if (effectivePosterPattern.isBlank()) {
                    catalogRow
                } else {
                    catalogRow.copy(items = catalogRow.items.withCustomPosterUrls(effectivePosterPattern))
                }
                NetworkResult.Success(shownRow)
            }
            is NetworkResult.Error -> {
                Log.w(
                    TAG,
                    "Catalog fetch failed addonId=$addonId type=$type catalogId=$catalogId code=${result.code} message=${result.message} url=$url"
                )
                result
            }
            NetworkResult.Loading -> NetworkResult.Loading
        }
    }

    private fun buildCatalogRow(
        data: CatalogResponseDto,
        addonBaseUrl: String,
        addonId: String,
        addonName: String,
        catalogId: String,
        catalogName: String,
        type: String,
        skip: Int,
        skipStep: Int,
        supportsSkip: Boolean,
        extraArgs: Map<String, String>
    ): CatalogRow {
        val rawItemCount = data.metas.size
        val merged = LinkedHashMap<String, MetaPreview>(rawItemCount)
        data.metas.forEach { dto ->
            val item = dto?.toDomainOrNull(type, addonBaseUrl) ?: return@forEach
            val prior = merged[item.id]
            merged[item.id] = if (prior == null) {
                item
            } else {
                prior.copy(
                    poster = prior.poster ?: item.poster,
                    background = prior.background ?: item.background,
                    logo = prior.logo ?: item.logo,
                    description = prior.description ?: item.description,
                    releaseInfo = prior.releaseInfo ?: item.releaseInfo,
                    imdbRating = prior.imdbRating ?: item.imdbRating,
                    landscapePoster = prior.landscapePoster ?: item.landscapePoster,
                    behaviorHints = prior.behaviorHints ?: item.behaviorHints
                )
            }
        }
        val items = merged.values.toList()
        return CatalogRow(
            addonId = addonId,
            addonName = addonName,
            addonBaseUrl = addonBaseUrl,
            catalogId = catalogId,
            catalogName = catalogName,
            type = ContentType.fromString(type),
            rawType = type,
            items = items,
            isLoading = false,
            hasMore = supportsSkip && rawItemCount > 0,
            currentPage = if (skipStep > 0) skip / skipStep else 0,
            supportsSkip = supportsSkip,
            skipStep = skipStep,
            nextSkip = if (supportsSkip && rawItemCount > 0) skip + rawItemCount else skip,
            extraArgs = extraArgs
        )
    }

    private suspend fun readDiskRow(
        url: String,
        addonBaseUrl: String,
        addonId: String,
        addonName: String,
        catalogId: String,
        catalogName: String,
        type: String,
        skip: Int,
        skipStep: Int,
        supportsSkip: Boolean
    ): CatalogRow? {
        val dto = diskStore?.read(url) { source -> catalogResponseAdapter.fromJson(source) } ?: return null
        return buildCatalogRow(
            data = dto,
            addonBaseUrl = addonBaseUrl,
            addonId = addonId,
            addonName = addonName,
            catalogId = catalogId,
            catalogName = catalogName,
            type = type,
            skip = skip,
            skipStep = skipStep,
            supportsSkip = supportsSkip,
            extraArgs = emptyMap()
        )
    }

    suspend fun clearCaches() {
        catalogCache.clear()
        searchCache.clear()
        clearPrefetchedCatalogs()
        runCatching { diskStore?.clear() }
    }

    private fun buildCatalogUrl(
        baseUrl: String,
        type: String,
        catalogId: String,
        skip: Int,
        extraArgs: Map<String, String>
    ): String {
        val trimmedBase = baseUrl.trimEnd('/')
        val queryStart = trimmedBase.indexOf('?')
        val basePath = if (queryStart >= 0) trimmedBase.substring(0, queryStart).trimEnd('/') else trimmedBase
        val baseQuery = if (queryStart >= 0) trimmedBase.substring(queryStart) else ""

        val catalogPath = if (extraArgs.isEmpty()) {
            if (skip > 0) {
                "$basePath/catalog/$type/$catalogId/skip=$skip.json"
            } else {
                "$basePath/catalog/$type/$catalogId.json"
            }
        } else {
            val allArgs = LinkedHashMap<String, String>()
            allArgs.putAll(extraArgs)

            if (!allArgs.containsKey("skip") && skip > 0) {
                allArgs["skip"] = skip.toString()
            }

            val encodedArgs = allArgs.entries.joinToString("&") { (key, value) ->
                "${encodeArg(key)}=${encodeArg(value)}"
            }

            "$basePath/catalog/$type/$catalogId/$encodedArgs.json"
        }

        return catalogPath + baseQuery
    }

    private fun encodeArg(value: String): String {
        return URLEncoder.encode(value, "UTF-8").replace("+", "%20")
    }
}
