package com.nuvio.tv.data.local

import android.content.Context
import android.os.Build
import com.nuvio.tv.core.image.PosterUpdateInterval
import com.nuvio.tv.core.image.PosterUpdates
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class ImagePerformancePreferences @Inject constructor(
    @param:ApplicationContext context: Context
) {
    private val preferences = context.getSharedPreferences(PREFERENCES_NAME, Context.MODE_PRIVATE)
    private val cacheLock = Any()

    @Volatile
    private var cachedRgb565Enabled: Boolean? = null

    @Volatile
    private var cachedHardwareBitmapsEnabled: Boolean? = null

    @Volatile
    private var cachedPosterUpdateInterval: PosterUpdateInterval? = null

    val rgb565Enabled: Boolean
        get() = cachedRgb565Enabled ?: synchronized(cacheLock) {
            cachedRgb565Enabled ?: preferences.getBoolean(KEY_RGB565_ENABLED, true).also {
                cachedRgb565Enabled = it
            }
        }

    fun setRgb565Enabled(enabled: Boolean): Boolean = synchronized(cacheLock) {
        val committed = preferences.edit()
            .putBoolean(KEY_RGB565_ENABLED, enabled)
            .commit()
        if (committed) {
            cachedRgb565Enabled = enabled
        }
        committed
    }

    val hardwareBitmapsEnabled: Boolean
        get() = cachedHardwareBitmapsEnabled ?: synchronized(cacheLock) {
            cachedHardwareBitmapsEnabled ?: preferences.getBoolean(
                KEY_HARDWARE_BITMAPS_ENABLED,
                Build.VERSION.SDK_INT <= Build.VERSION_CODES.R
            ).also {
                cachedHardwareBitmapsEnabled = it
            }
        }

    fun setHardwareBitmapsEnabled(enabled: Boolean): Boolean = synchronized(cacheLock) {
        val committed = preferences.edit()
            .putBoolean(KEY_HARDWARE_BITMAPS_ENABLED, enabled)
            .commit()
        if (committed) {
            cachedHardwareBitmapsEnabled = enabled
        }
        committed
    }

    val posterUpdateInterval: PosterUpdateInterval
        get() = cachedPosterUpdateInterval ?: synchronized(cacheLock) {
            cachedPosterUpdateInterval ?: PosterUpdateInterval.fromStorage(
                preferences.getString(KEY_POSTER_UPDATES, null)
            ).also {
                cachedPosterUpdateInterval = it
            }
        }

    fun setPosterUpdateInterval(interval: PosterUpdateInterval) {
        synchronized(cacheLock) {
            preferences.edit()
                .putString(KEY_POSTER_UPDATES, interval.storageValue)
                .apply()
            cachedPosterUpdateInterval = interval
        }
        PosterUpdates.interval = interval
    }

    private companion object {
        const val PREFERENCES_NAME = "image_performance"
        const val KEY_RGB565_ENABLED = "rgb565_enabled"
        const val KEY_HARDWARE_BITMAPS_ENABLED = "hardware_bitmaps_enabled"
        const val KEY_POSTER_UPDATES = "poster_updates"
    }
}
