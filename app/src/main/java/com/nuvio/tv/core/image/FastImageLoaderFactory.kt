package com.nuvio.tv.core.image

import android.app.ActivityManager
import android.content.Context
import android.os.Build
import coil3.ImageLoader
import coil3.bitmapFactoryMaxParallelism
import coil3.disk.DiskCache
import coil3.gif.AnimatedImageDecoder
import coil3.gif.GifDecoder
import coil3.map.Mapper
import coil3.memory.MemoryCache
import coil3.network.NetworkFetcher
import coil3.network.okhttp.asNetworkClient
import coil3.request.allowHardware
import coil3.request.allowRgb565
import coil3.request.crossfade
import coil3.request.maxBitmapSize
import coil3.size.Dimension
import coil3.size.Precision
import coil3.size.Size
import coil3.svg.SvgDecoder
import com.nuvio.tv.core.network.ArcDns
import com.nuvio.tv.core.network.IPv4FirstDns
import com.nuvio.tv.core.network.NoDelaySocketFactory
import com.nuvio.tv.core.network.imageConnectivityChecker
import com.nuvio.tv.data.local.ImagePerformancePreferences
import com.nuvio.tv.data.mediaserver.plex.PlexArtworkInterceptor
import com.nuvio.tv.data.mediaserver.plex.PlexArtworkSigner
import com.nuvio.tv.data.mediaserver.silo.SiloArtworkInterceptor
import com.nuvio.tv.data.mediaserver.silo.SiloArtworkRefresher
import com.nuvio.tv.ui.screens.settings.MemoryBudget
import okhttp3.ConnectionPool
import okhttp3.Dispatcher
import okhttp3.OkHttpClient
import okio.Path.Companion.toOkioPath
import java.util.concurrent.TimeUnit

/**
 * Isolated Coil 3 ImageLoader builder for NuvioTV-Fast:
 * - Device RAM-tiered HomeImageLoadingProfile concurrency & decode parallelism
 * - ArtworkMemoryCache (2-bucket small/large) + PictureDiet maxBitmapSize
 * - TMDB URL downscaler Mapper + SavedCopyOnErrorFetcher + ImageFreshness floor
 * - ArcDns change eviction hook & opt-in ArtworkDiagnostics
 */
object FastImageLoaderFactory {

    @OptIn(coil3.annotation.ExperimentalCoilApi::class)
    @androidx.annotation.OptIn(androidx.media3.common.util.UnstableApi::class)
    fun create(
        appContext: Context,
        imagePerformancePreferences: ImagePerformancePreferences,
        plexArtworkSignerProvider: () -> PlexArtworkSigner?,
        siloArtworkRefresherProvider: () -> SiloArtworkRefresher?
    ): ImageLoader {
        val activityManager = appContext.getSystemService(Context.ACTIVITY_SERVICE) as ActivityManager
        val memoryInfo = ActivityManager.MemoryInfo()
        activityManager.getMemoryInfo(memoryInfo)
        val totalRamMb = memoryInfo.totalMem / (1024 * 1024)
        val loadingProfile = HomeImageLoadingProfile.forDevice(memoryInfo.totalMem)
        val diskDecodeSlots = homePosterDiskDecodeSlots(
            totalRamBytes = memoryInfo.totalMem,
            lowRamDevice = activityManager.isLowRamDevice,
            cores = Runtime.getRuntime().availableProcessors()
        )
        val decodeParallelism = minOf(loadingProfile.bitmapDecodeParallelism, diskDecodeSlots)
        PosterUpdates.interval = imagePerformancePreferences.posterUpdateInterval
        PosterUpdates.started(
            nowMillis = System.currentTimeMillis(),
            nowElapsedMs = android.os.SystemClock.elapsedRealtime()
        )

        val imageOkHttpClient by lazy {
            val imageDispatcher = Dispatcher().apply {
                maxRequests = loadingProfile.okHttpMaxRequests
                maxRequestsPerHost = loadingProfile.okHttpMaxRequestsPerHost
            }
            OkHttpClient.Builder()
                .eventListenerFactory(ArtworkDiagnostics.networkEvents)
                .dispatcher(imageDispatcher)
                .connectionPool(ConnectionPool(loadingProfile.connectionPoolMaxIdle, 5, TimeUnit.MINUTES))
                .dns(IPv4FirstDns())
                .socketFactory(NoDelaySocketFactory)
                .connectTimeout(4, TimeUnit.SECONDS)
                .readTimeout(5, TimeUnit.SECONDS)
                .callTimeout(8, TimeUnit.SECONDS)
                .addInterceptor(PlexArtworkInterceptor { plexArtworkSignerProvider() })
                .addNetworkInterceptor(PlexArtworkInterceptor.Token { plexArtworkSignerProvider() })
                .addInterceptor(SiloArtworkInterceptor(siloArtworkRefresherProvider))
                .addInterceptor { chain ->
                    try {
                        chain.proceed(chain.request())
                    } catch (_: java.net.SocketTimeoutException) {
                        chain.withConnectTimeout(3, TimeUnit.SECONDS)
                            .withReadTimeout(4, TimeUnit.SECONDS)
                            .proceed(chain.request())
                    }
                }
                .followRedirects(true)
                .followSslRedirects(true)
                .build()
                .also { ArcDns.onChange(it.connectionPool::evictAll) }
        }

        return ImageLoader.Builder(appContext)
            .eventListenerFactory(ArtworkDiagnostics.imageEvents)
            .components {
                add(HardwareBitmapSettingInterceptor { imagePerformancePreferences.hardwareBitmapsEnabled })
                add(CustomPosterFallbackInterceptor())
                add(HomePosterLoadingInterceptor(diskDecodeSlots))
                add(Mapper<String, String> { data, options ->
                    val w = (options.size.width as? Dimension.Pixels)?.px
                    val h = (options.size.height as? Dimension.Pixels)?.px
                    sizedHomeArtworkUrl(data, w, h).takeIf { it != data }
                })
                if (Build.VERSION.SDK_INT >= 28) {
                    add(AnimatedImageDecoder.Factory())
                } else {
                    add(GifDecoder.Factory())
                }
                add(SvgDecoder.Factory())
                add(
                    SavedCopyOnErrorFetcher.Factory(
                        NetworkFetcher.Factory(
                            networkClient = { CollectionCoverNetworkClient(imageOkHttpClient.asNetworkClient()) },
                            cacheStrategy = { imageCacheStrategy },
                            connectivityChecker = ::imageConnectivityChecker,
                        )
                    )
                )
            }
            .memoryCache {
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
                        .maxSizePercent(appContext, cachePercent)
                        .build().maxSize
                }
                val baseCacheBytes = pictureMemoryCacheBytes(heapBudget, memoryInfo.totalMem)
                val effectiveCacheBytes = when {
                    totalRamMb in 1L..1600L -> minOf(baseCacheBytes, 20L * 1024 * 1024)
                    totalRamMb in 1601L..2560L -> minOf(baseCacheBytes, 28L * 1024 * 1024)
                    else -> baseCacheBytes
                }
                ArtworkMemoryCache(effectiveCacheBytes)
            }
            .diskCache {
                val freeStorage = runCatching { appContext.cacheDir.usableSpace }.getOrDefault(0L)
                DiskCache.Builder()
                    .directory(appContext.cacheDir.resolve("image_cache").toOkioPath())
                    .maxSizeBytes(imageDiskCacheBytes(memoryInfo.totalMem, freeStorage))
                    .build()
            }
            .crossfade(false)
            .precision(Precision.INEXACT)
            .allowHardware(false)
            .allowRgb565(imagePerformancePreferences.rgb565Enabled)
            .maxBitmapSize(
                pictureMaxBitmapSide(
                    appContext.resources.displayMetrics.widthPixels,
                    appContext.resources.displayMetrics.heightPixels
                ).let { Size(it, it) }
            )
            .bitmapFactoryMaxParallelism(decodeParallelism)
            .build()
    }
}
