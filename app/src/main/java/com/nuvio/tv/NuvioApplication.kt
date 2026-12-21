package com.nuvio.tv

import android.app.Activity
import android.app.ActivityManager
import android.app.Application
import android.content.ComponentCallbacks2
import android.content.Context
import android.os.Build
import android.os.Bundle
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import coil3.ImageLoader
import coil3.SingletonImageLoader
import coil3.network.NetworkFetcher
import coil3.network.okhttp.asNetworkClient
import com.nuvio.tv.core.image.CollectionCoverNetworkClient
import com.nuvio.tv.core.image.CustomPosterFallbackInterceptor
import com.nuvio.tv.core.image.HardwareBitmapSettingInterceptor
import coil3.disk.DiskCache
import coil3.memory.MemoryCache
import coil3.gif.GifDecoder
import coil3.gif.AnimatedImageDecoder
import coil3.svg.SvgDecoder
import coil3.request.crossfade
import coil3.request.allowHardware
import coil3.request.allowRgb565
import coil3.request.maxBitmapSize
import coil3.bitmapFactoryMaxParallelism

import okio.Path.Companion.toOkioPath
import com.nuvio.tv.core.diagnostics.SentryInitializer
import com.nuvio.tv.core.runtime.PluginRuntimeHooks
import com.nuvio.tv.core.sync.androidtv.AndroidTvChannelSyncService
import com.nuvio.tv.core.network.IPv4FirstDns
import com.nuvio.tv.core.network.NoDelaySocketFactory
import com.nuvio.tv.core.network.imageConnectivityChecker
import com.nuvio.tv.data.local.ImagePerformancePreferences
import com.nuvio.tv.data.local.SentrySettingsDataStore
import com.nuvio.tv.data.mediaserver.ServerUserStateProjection
import com.nuvio.tv.data.mediaserver.plex.PlexArtworkInterceptor
import com.nuvio.tv.data.mediaserver.plex.PlexArtworkSigner
import com.nuvio.tv.data.mediaserver.silo.SiloArtworkInterceptor
import com.nuvio.tv.data.mediaserver.silo.SiloArtworkRefresher
import com.nuvio.tv.data.repository.LibraryStatusAutomation
import com.nuvio.tv.data.simkl.SimklAnimeIdPreferenceHolder
import com.nuvio.tv.ui.screens.home.HomeCatalogPrefetcher
import com.nuvio.tv.ui.screens.settings.MemoryBudget
import dagger.Lazy
import dagger.hilt.android.HiltAndroidApp
import okhttp3.Cookie
import okhttp3.CookieJar
import okhttp3.HttpUrl
import okhttp3.OkHttpClient
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit
import javax.inject.Inject

@HiltAndroidApp
class NuvioApplication : Application(), SingletonImageLoader.Factory {

    @Inject lateinit var androidTvChannelSyncService: Lazy<AndroidTvChannelSyncService>
    @Inject lateinit var sentrySettingsDataStore: SentrySettingsDataStore
    @Inject lateinit var imagePerformancePreferences: ImagePerformancePreferences
    @Inject lateinit var simklAnimeIdPreferenceHolder: SimklAnimeIdPreferenceHolder
    @Inject lateinit var serverUserStateProjection: Lazy<ServerUserStateProjection>
    @Inject lateinit var libraryStatusAutomation: Lazy<LibraryStatusAutomation>
    @Inject lateinit var plexArtworkSigner: Lazy<PlexArtworkSigner>
    @Inject lateinit var siloArtworkRefresher: Lazy<SiloArtworkRefresher>
    @Inject lateinit var homeCatalogPrefetcher: Lazy<HomeCatalogPrefetcher>
    @Inject lateinit var tmdbMetadataService: Lazy<com.nuvio.tv.core.tmdb.TmdbMetadataService>

    @Volatile
    private var imageLoaderCreated = false

    private val appStartupScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val deferredServicesStarted = java.util.concurrent.atomic.AtomicBoolean(false)

    fun startDeferredServices() {
        if (!deferredServicesStarted.compareAndSet(false, true)) return
        appStartupScope.launch {
            androidTvChannelSyncService.get().start()
        }
        appStartupScope.launch {
            libraryStatusAutomation.get().start()
        }
    }

    companion object {
        /**
         * Shared cookie jar for CloudStream extension HTTP requests.
         * Accessible so the player's OkHttpClient can share cookies
         * obtained during scraping (e.g., session tokens needed for playback).
         */
        val extensionCookieJar: CookieJar = object : CookieJar {
            private val store = ConcurrentHashMap<String, MutableList<Cookie>>()

            override fun loadForRequest(url: HttpUrl): List<Cookie> {
                val hostCookies = store[url.host] ?: return emptyList()
                synchronized(hostCookies) {
                    return hostCookies.filter { cookie ->
                        cookie.expiresAt > System.currentTimeMillis()
                    }
                }
            }

            override fun saveFromResponse(url: HttpUrl, cookies: List<Cookie>) {
                val hostCookies = store.getOrPut(url.host) { mutableListOf() }
                synchronized(hostCookies) {
                    cookies.forEach { newCookie ->
                        hostCookies.removeAll { it.name == newCookie.name }
                        hostCookies.add(newCookie)
                    }
                }
            }
        }
    }

    @androidx.annotation.OptIn(androidx.media3.common.util.UnstableApi::class)
    override fun onCreate() {
        // Before super.onCreate(): Hilt creates injected services there, and the budget is read once.
        MemoryBudget.init(this)
        com.nuvio.tv.core.network.ArcDns.init(this)
        super.onCreate()
        com.nuvio.tv.features.livetv.LiveTvStorage.init(this)
        registerActivityLifecycleCallbacks(com.nuvio.tv.core.usenet.UsenetAppLifecycle())
        registerActivityLifecycleCallbacks(object : ActivityLifecycleCallbacks {
            override fun onActivityCreated(activity: Activity, savedInstanceState: Bundle?) {
                if (activity is MainActivity) {
                    appStartupScope.launch { homeCatalogPrefetcher.get().startIfNeeded() }
                    appStartupScope.launch { serverUserStateProjection.get().start() }
                }
            }
            override fun onActivityStarted(activity: Activity) = Unit
            override fun onActivityResumed(activity: Activity) = Unit
            override fun onActivityPaused(activity: Activity) = Unit
            override fun onActivityStopped(activity: Activity) = Unit
            override fun onActivitySaveInstanceState(activity: Activity, outState: Bundle) = Unit
            override fun onActivityDestroyed(activity: Activity) = Unit
        })
        SentryInitializer.start(this, sentrySettingsDataStore)
        PluginRuntimeHooks.onApplicationCreate(this)
        // Load locale synchronously so it's available before Activity.attachBaseContext.
        // SharedPreferences reads are fast (cached in memory after first access).
        val tag = getSharedPreferences("app_locale", Context.MODE_PRIVATE)
            .getString("locale_tag", null)
        LocaleCache.localeTag = tag ?: ""
    }

    override fun onTrimMemory(level: Int) {
        super.onTrimMemory(level)
        try {
            if (imageLoaderCreated) {
                val memoryCache = SingletonImageLoader.get(this).memoryCache
                if (level >= ComponentCallbacks2.TRIM_MEMORY_RUNNING_CRITICAL) {
                    memoryCache?.clear()
                } else if (level >= ComponentCallbacks2.TRIM_MEMORY_BACKGROUND) {
                    memoryCache?.trimToSize((memoryCache.size) / 2)
                }
            }
            if (::tmdbMetadataService.isInitialized) {
                if (level >= ComponentCallbacks2.TRIM_MEMORY_RUNNING_CRITICAL) {
                    tmdbMetadataService.get().clearCaches()
                } else if (level >= ComponentCallbacks2.TRIM_MEMORY_BACKGROUND) {
                    tmdbMetadataService.get().trimCaches()
                }
            }
        } catch (_: Exception) { }
    }

    override fun onLowMemory() {
        super.onLowMemory()
        try {
            if (imageLoaderCreated) {
                SingletonImageLoader.get(this).memoryCache?.clear()
            }
            if (::tmdbMetadataService.isInitialized) {
                tmdbMetadataService.get().clearCaches()
            }
        } catch (_: Exception) { }
    }

    @OptIn(coil3.annotation.ExperimentalCoilApi::class)
    @androidx.annotation.OptIn(androidx.media3.common.util.UnstableApi::class)
    override fun newImageLoader(context: android.content.Context): ImageLoader {
        imageLoaderCreated = true
        val activityManager = getSystemService(Context.ACTIVITY_SERVICE) as ActivityManager
        val memoryInfo = ActivityManager.MemoryInfo()
        activityManager.getMemoryInfo(memoryInfo)
        val loadingProfile = com.nuvio.tv.core.image.HomeImageLoadingProfile.forDevice(memoryInfo.totalMem)

        val imageOkHttpClient by lazy {
            val imageDispatcher = okhttp3.Dispatcher().apply {
                maxRequests = loadingProfile.okHttpMaxRequests
                maxRequestsPerHost = loadingProfile.okHttpMaxRequestsPerHost
            }
            OkHttpClient.Builder()
                .eventListenerFactory(com.nuvio.tv.core.image.ArtworkDiagnostics.networkEvents)
                .dispatcher(imageDispatcher)
                .connectionPool(okhttp3.ConnectionPool(loadingProfile.connectionPoolMaxIdle, 5, TimeUnit.MINUTES))
                .dns(IPv4FirstDns())
                .socketFactory(NoDelaySocketFactory)
                .connectTimeout(4, TimeUnit.SECONDS)
                .readTimeout(5, TimeUnit.SECONDS)
                .callTimeout(8, TimeUnit.SECONDS)
                .addInterceptor(PlexArtworkInterceptor { if (::plexArtworkSigner.isInitialized) plexArtworkSigner.get() else null })
                .addNetworkInterceptor(PlexArtworkInterceptor.Token { if (::plexArtworkSigner.isInitialized) plexArtworkSigner.get() else null })
                .addInterceptor(SiloArtworkInterceptor({ if (::siloArtworkRefresher.isInitialized) siloArtworkRefresher.get() else null }))
                .addInterceptor { chain ->
                    try {
                        chain.proceed(chain.request())
                    } catch (e: java.net.SocketTimeoutException) {
                        chain.withConnectTimeout(3, TimeUnit.SECONDS)
                            .withReadTimeout(4, TimeUnit.SECONDS)
                            .proceed(chain.request())
                    }
                }
                .followRedirects(true)
                .followSslRedirects(true)
                .build()
                .also {
                    com.nuvio.tv.core.network.ArcDns.onChange(it.connectionPool::evictAll)
                }
        }

        return ImageLoader.Builder(this)
            .eventListenerFactory(com.nuvio.tv.core.image.ArtworkDiagnostics.imageEvents)
            .components {
                add(HardwareBitmapSettingInterceptor { imagePerformancePreferences.hardwareBitmapsEnabled })
                add(CustomPosterFallbackInterceptor())
                // Size-aware TMDB downscaler: rewrite multi-MB original/w780/w500 poster URLs to w342/w500 matching target
                add(coil3.map.Mapper<String, String> { data, options ->
                    val w = (options.size.width as? coil3.size.Dimension.Pixels)?.px
                    val h = (options.size.height as? coil3.size.Dimension.Pixels)?.px
                    com.nuvio.tv.core.image.sizedHomeArtworkUrl(data, w, h).takeIf { it != data }
                })
                if (Build.VERSION.SDK_INT >= 28) {
                    add(AnimatedImageDecoder.Factory())
                } else {
                    add(GifDecoder.Factory())
                }
                add(SvgDecoder.Factory())
                add(
                    com.nuvio.tv.core.image.SavedCopyOnErrorFetcher.Factory(
                        NetworkFetcher.Factory(
                            networkClient = { CollectionCoverNetworkClient(imageOkHttpClient.asNetworkClient()) },
                            cacheStrategy = { com.nuvio.tv.core.image.imageCacheStrategy },
                            connectivityChecker = ::imageConnectivityChecker,
                        )
                    )
                )
            }
            .memoryCache {
                val totalRamMb = memoryInfo.totalMem / (1024 * 1024)
                val cachePercent = when {
                    totalRamMb <= 2048 -> 0.15
                    totalRamMb <= 3072 -> 0.20
                    else -> 0.25
                }
                val budgetHeapBytes = MemoryBudget.heapMb * 1024L * 1024L
                val heapBudget = if (budgetHeapBytes < Runtime.getRuntime().maxMemory()) {
                    (budgetHeapBytes * cachePercent).toLong()
                } else {
                    MemoryCache.Builder()
                        .maxSizePercent(context, cachePercent)
                        .build().maxSize
                }
                com.nuvio.tv.core.image.ArtworkMemoryCache(
                    com.nuvio.tv.core.image.pictureMemoryCacheBytes(heapBudget, memoryInfo.totalMem)
                )
            }
            .diskCache {
                val freeStorage = runCatching { cacheDir.usableSpace }.getOrDefault(0L)
                DiskCache.Builder()
                    .directory(cacheDir.resolve("image_cache").toOkioPath())
                    .maxSizeBytes(com.nuvio.tv.core.image.imageDiskCacheBytes(memoryInfo.totalMem, freeStorage))
                    .build()
            }
            .crossfade(false)
            .precision(coil3.size.Precision.INEXACT)
            .allowHardware(false)
            .allowRgb565(imagePerformancePreferences.rgb565Enabled)
            .maxBitmapSize(
                com.nuvio.tv.core.image.pictureMaxBitmapSide(
                    resources.displayMetrics.widthPixels, resources.displayMetrics.heightPixels
                ).let { coil3.size.Size(it, it) }
            )
            .bitmapFactoryMaxParallelism(loadingProfile.bitmapDecodeParallelism)
            .build()
    }
}
