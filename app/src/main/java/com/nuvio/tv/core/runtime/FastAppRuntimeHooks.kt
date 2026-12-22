package com.nuvio.tv.core.runtime

import android.app.Application
import android.content.ComponentCallbacks2
import coil3.SingletonImageLoader
import com.nuvio.tv.FastShellHooks
import com.nuvio.tv.core.network.ArcDns
import com.nuvio.tv.core.network.DnsFallbackHook
import com.nuvio.tv.core.network.DynamicHostFallback
import com.nuvio.tv.core.tmdb.TmdbMetadataService
import com.nuvio.tv.features.livetv.LiveTvRepository
import com.nuvio.tv.features.livetv.LiveTvStorage
import com.nuvio.tv.ui.navigation.CustomNavGraph
import dagger.Lazy

/**
 * Minimal lifecycle hooks invoked from NuvioApplication so fork initialization
 * (ArcDns, optional feature storage, memory trimming) stays outside upstream code.
 */
object FastAppRuntimeHooks {
    @Volatile
    var useFastImageLoader: Boolean = true

    @Volatile
    private var imageLoaderCreated: Boolean = false

    @Volatile
    var onFeatureAppCreate: ((Application) -> Unit)? = null

    fun onBeforeSuperCreate(app: Application) {
        com.nuvio.tv.core.device.DeviceMemoryTier.init(app)
        ArcDns.init(app)
        DnsFallbackHook.fallbackHostResolver = DynamicHostFallback::getFallbackHost
    }

    fun onAfterSuperCreate(app: Application) {
        LiveTvStorage.init(app)
        FastShellHooks.isLiveTvNavEnabledFlow = { LiveTvRepository.isNavigationEnabled }
        FastShellHooks.onLiveTvDrawerClick = { LiveTvRepository.requestResetToNavigationDefault() }
        FastShellHooks.registerCustomNavRoutes = { navController ->
            CustomNavGraph.registerRoutes(this, navController)
        }
        onFeatureAppCreate?.invoke(app)
    }

    fun markImageLoaderCreated() {
        imageLoaderCreated = true
    }

    fun onTrimMemory(
        app: Application,
        level: Int,
        tmdbMetadataService: Lazy<TmdbMetadataService>?
    ) {
        try {
            if (imageLoaderCreated) {
                val memoryCache = SingletonImageLoader.get(app).memoryCache
                if (level >= ComponentCallbacks2.TRIM_MEMORY_RUNNING_CRITICAL) {
                    memoryCache?.clear()
                } else if (level >= ComponentCallbacks2.TRIM_MEMORY_BACKGROUND) {
                    memoryCache?.trimToSize(memoryCache.size / 2)
                }
            }
            if (tmdbMetadataService != null) {
                if (level >= ComponentCallbacks2.TRIM_MEMORY_RUNNING_CRITICAL) {
                    tmdbMetadataService.get().clearCaches()
                } else if (level >= ComponentCallbacks2.TRIM_MEMORY_BACKGROUND) {
                    tmdbMetadataService.get().trimCaches()
                }
            }
        } catch (_: Exception) {
        }
    }

    fun onLowMemory(
        app: Application,
        tmdbMetadataService: Lazy<TmdbMetadataService>?
    ) {
        try {
            if (imageLoaderCreated) {
                SingletonImageLoader.get(app).memoryCache?.clear()
            }
            tmdbMetadataService?.get()?.clearCaches()
        } catch (_: Exception) {
        }
    }
}
