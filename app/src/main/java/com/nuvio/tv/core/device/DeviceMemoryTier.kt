package com.nuvio.tv.core.device

import android.app.ActivityManager
import android.content.Context
import java.io.File

/**
 * Single source of truth for the device physical-RAM memory tier.
 *
 * Physical RAM decides the tier rather than heap size: `largeHeap` reports similar
 * ~256-512MB heaps on 2GB TV boxes as on higher-RAM devices, and `isLowRamDevice`
 * is opt-in and frequently false on 2GB Android TV boxes (e.g. Mi Box 4).
 *
 * Two cuts:
 * - [isLowRam] (<= 1600MB): strictest fan-out / decode / cache comfort cuts.
 * - [isConstrained] (<= 2560MB): 2GB-class allocation safety & startup/scroll throttling.
 */
object DeviceMemoryTier {
    /** 1.5GB sticks report ~1.4GB of totalMem, leaving 2GB boxes out of [isLowRam]. */
    internal const val LOW_RAM_THRESHOLD_MB = 1600L

    /** 2GB TV boxes report ~1.8-2.0GB of totalMem, so the constrained cut sits at 2.5GB. */
    internal const val CONSTRAINED_THRESHOLD_MB = 2560L
    private const val BYTES_PER_MB = 1024L * 1024L

    private class Tier(
        val totalRamBytes: Long,
        val isLowRam: Boolean,
        val isConstrained: Boolean
    )

    @Volatile
    private var tier: Tier? = null

    fun init(context: Context) {
        val activityManager =
            context.getSystemService(Context.ACTIVITY_SERVICE) as? ActivityManager
        val totalRamBytes = activityManager
            ?.let { ActivityManager.MemoryInfo().also(it::getMemoryInfo).totalMem }
            ?.takeIf { it > 0L }
            ?: ramFromMemInfo()
        val totalRamMb = totalRamBytes / BYTES_PER_MB
        val isLowRamDevice = activityManager?.isLowRamDevice == true
        tier = Tier(
            totalRamBytes = totalRamBytes,
            isLowRam = computeIsLowRam(totalRamMb, isLowRamDevice),
            isConstrained = computeIsConstrained(totalRamMb, isLowRamDevice)
        )
    }

    internal fun computeIsLowRam(totalRamMb: Long, isLowRamDevice: Boolean): Boolean =
        isLowRamDevice || totalRamMb <= LOW_RAM_THRESHOLD_MB

    internal fun computeIsConstrained(totalRamMb: Long, isLowRamDevice: Boolean): Boolean =
        isLowRamDevice || totalRamMb <= CONSTRAINED_THRESHOLD_MB

    /** Physical RAM in bytes, or 0 when [init] has not run. */
    val totalRamBytes: Long
        get() = tier?.totalRamBytes ?: 0L

    val totalRamMb: Long
        get() = totalRamBytes / BYTES_PER_MB

    /** True on 1-1.5GB class devices (or when uninitialized, erring on the safe side). */
    val isLowRam: Boolean
        get() = tier?.isLowRam ?: true

    /** True on 2GB class devices and below (or when uninitialized). */
    val isConstrained: Boolean
        get() = tier?.isConstrained ?: true

    /**
     * Ceiling on addon stream fetches running concurrently.
     * Bounds simultaneous HTTP response bodies, parsed DTOs, and mapped stream lists
     * so users with 20+ installed addons don't trigger GC storms or LMK kills on 2GB boxes.
     */
    val streamFetchConcurrency: Int
        get() = streamFetchConcurrencyFor(isLowRam = isLowRam, isConstrained = isConstrained)

    internal fun streamFetchConcurrencyFor(isLowRam: Boolean, isConstrained: Boolean): Int =
        when {
            isLowRam -> 3
            isConstrained -> 6
            else -> 8
        }

    /**
     * Number of eager home catalog rows fetched at startup.
     * Constrained 2GB TV boxes load 2 rows eagerly (still filling the initial viewport)
     * and lazy-load the rest as the user scrolls, reducing startup GC and main-thread pressure.
     */
    val eagerHomeCatalogCount: Int
        get() = if (isConstrained) 2 else 4

    /** Fallback for when ActivityManager is unavailable or reports 0. */
    private fun ramFromMemInfo(): Long = try {
        File("/proc/meminfo").useLines { lines ->
            lines.firstOrNull { it.startsWith("MemTotal") }
                ?.let { Regex("\\d+").find(it)?.value?.toLong()?.times(1024L) }
                ?: 0L
        }
    } catch (_: Exception) {
        0L
    }
}
