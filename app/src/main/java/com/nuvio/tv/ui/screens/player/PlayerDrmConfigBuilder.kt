package com.nuvio.tv.ui.screens.player

import android.content.Context
import android.util.Log
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.drm.DefaultDrmSessionManager
import androidx.media3.exoplayer.drm.DrmSessionManagerProvider
import androidx.media3.exoplayer.drm.FrameworkMediaDrm
import androidx.media3.exoplayer.drm.HttpMediaDrmCallback
import androidx.media3.exoplayer.drm.LocalMediaDrmCallback
import java.util.Locale

/**
 * Isolated IPTV / Live TV DRM session manager & MediaItem.DrmConfiguration builder
 * (ClearKey JSON/HTTP, Widevine, PlayReady, and `url|Header=...` pipe syntax).
 */
@UnstableApi
internal object PlayerDrmConfigBuilder {

    private const val TAG = "PlayerDrmConfigBuilder"

    fun configure(
        context: Context,
        drmType: String?,
        drmKey: String?,
        sanitizedHeaders: Map<String, String>,
        mediaItemBuilder: MediaItem.Builder
    ): DrmSessionManagerProvider? {
        if (drmType.isNullOrBlank() && drmKey.isNullOrBlank()) return null

        val (cleanDrmKey, drmPipeHeaders) = if (!drmKey.isNullOrBlank() && drmKey.contains('|')) {
            val rawKeyUrl = drmKey.substringBefore('|').trim()
            val pipeParams = drmKey.substringAfter('|').trim()
            val parsedPipe = mutableMapOf<String, String>()
            pipeParams.split('&').forEach { param ->
                val k = param.substringBefore('=').trim()
                val v = param.substringAfter('=', "").trim()
                if (k.isNotBlank() && v.isNotBlank()) {
                    val normK = when (k.lowercase(Locale.ROOT)) {
                        "user-agent" -> "User-Agent"
                        "referer" -> "Referer"
                        "origin" -> "Origin"
                        "authorization" -> "Authorization"
                        else -> k
                    }
                    parsedPipe[normK] = v
                }
            }
            rawKeyUrl to parsedPipe
        } else {
            (drmKey?.trim().orEmpty()) to emptyMap<String, String>()
        }

        val allLicenseHeaders = sanitizedHeaders + drmPipeHeaders
        val effectiveLicenseHeaders = buildMap {
            putAll(allLicenseHeaders)
            if (!containsKey("User-Agent")) {
                val streamUa = sanitizedHeaders.entries
                    .firstOrNull { it.key.equals("User-Agent", ignoreCase = true) }?.value
                put("User-Agent", streamUa ?: IptvHeaderProvider.DEFAULT_IPTV_USER_AGENT)
            }
        }

        val drmDataSourceFactory = PlayerPlaybackNetworking.createDataSourceFactory(
            context = context,
            defaultHeaders = effectiveLicenseHeaders,
            streamUrl = cleanDrmKey
        )

        val isClearKey = drmType?.equals("clearkey", ignoreCase = true) == true ||
            drmType?.equals("org.w3.clearkey", ignoreCase = true) == true ||
            (drmType.isNullOrBlank() && cleanDrmKey.isNotBlank() &&
                (cleanDrmKey.contains(':') || cleanDrmKey.startsWith('{')) &&
                !cleanDrmKey.startsWith("http", ignoreCase = true))

        val isWidevine = drmType?.contains("widevine", ignoreCase = true) == true ||
            (drmType.isNullOrBlank() && cleanDrmKey.startsWith("http", ignoreCase = true))

        val isPlayReady = drmType?.contains("playready", ignoreCase = true) == true

        val clearKeyJson = if (isClearKey && cleanDrmKey.isNotBlank()) {
            ClearKeyUtil.normalizeToJwkJson(cleanDrmKey) ?: runCatching {
                if (cleanDrmKey.startsWith("http://", ignoreCase = true) ||
                    cleanDrmKey.startsWith("https://", ignoreCase = true)
                ) {
                    ClearKeyUtil.fetchClearKeyJson(cleanDrmKey, effectiveLicenseHeaders)
                } else null
            }.getOrNull()
        } else null

        val provider: DrmSessionManagerProvider? = when {
            isClearKey && clearKeyJson != null -> runCatching {
                val drmCallback = LocalMediaDrmCallback(clearKeyJson.toByteArray(Charsets.UTF_8))
                val manager = DefaultDrmSessionManager.Builder()
                    .setUuidAndExoMediaDrmProvider(C.CLEARKEY_UUID, FrameworkMediaDrm.DEFAULT_PROVIDER)
                    .setMultiSession(true)
                    .setPlayClearSamplesWithoutKeys(true)
                    .build(drmCallback)
                DrmSessionManagerProvider { manager }
            }.onFailure { Log.e(TAG, "Failed to build ClearKey DrmSessionManager", it) }.getOrNull()

            isClearKey && cleanDrmKey.startsWith("http", ignoreCase = true) -> buildHttpDrm(
                uuid = C.CLEARKEY_UUID,
                licenseUrl = cleanDrmKey,
                headers = effectiveLicenseHeaders,
                dataSourceFactory = drmDataSourceFactory,
                label = "ClearKey HTTP"
            )

            isWidevine && cleanDrmKey.isNotBlank() -> buildHttpDrm(
                uuid = C.WIDEVINE_UUID,
                licenseUrl = cleanDrmKey,
                headers = effectiveLicenseHeaders,
                dataSourceFactory = drmDataSourceFactory,
                label = "Widevine"
            )

            isPlayReady && cleanDrmKey.isNotBlank() -> buildHttpDrm(
                uuid = C.PLAYREADY_UUID,
                licenseUrl = cleanDrmKey,
                headers = effectiveLicenseHeaders,
                dataSourceFactory = drmDataSourceFactory,
                label = "PlayReady"
            )

            else -> null
        }

        when {
            isClearKey && (provider != null || cleanDrmKey.isNotBlank()) -> {
                val b = MediaItem.DrmConfiguration.Builder(C.CLEARKEY_UUID).setMultiSession(true)
                if (cleanDrmKey.startsWith("http", ignoreCase = true)) {
                    b.setLicenseUri(cleanDrmKey)
                    if (effectiveLicenseHeaders.isNotEmpty()) b.setLicenseRequestHeaders(effectiveLicenseHeaders)
                }
                mediaItemBuilder.setDrmConfiguration(b.build())
            }
            isWidevine && cleanDrmKey.isNotBlank() -> {
                val b = MediaItem.DrmConfiguration.Builder(C.WIDEVINE_UUID)
                    .setLicenseUri(cleanDrmKey)
                    .setMultiSession(true)
                if (effectiveLicenseHeaders.isNotEmpty()) b.setLicenseRequestHeaders(effectiveLicenseHeaders)
                mediaItemBuilder.setDrmConfiguration(b.build())
            }
            isPlayReady && cleanDrmKey.isNotBlank() -> {
                val b = MediaItem.DrmConfiguration.Builder(C.PLAYREADY_UUID)
                    .setLicenseUri(cleanDrmKey)
                    .setMultiSession(true)
                if (effectiveLicenseHeaders.isNotEmpty()) b.setLicenseRequestHeaders(effectiveLicenseHeaders)
                mediaItemBuilder.setDrmConfiguration(b.build())
            }
        }

        return provider
    }

    private fun buildHttpDrm(
        uuid: java.util.UUID,
        licenseUrl: String,
        headers: Map<String, String>,
        dataSourceFactory: androidx.media3.datasource.DataSource.Factory,
        label: String
    ): DrmSessionManagerProvider? = runCatching {
        val drmCallback = HttpMediaDrmCallback(licenseUrl, dataSourceFactory).apply {
            headers.forEach { (k, v) -> setKeyRequestProperty(k, v) }
        }
        val manager = DefaultDrmSessionManager.Builder()
            .setUuidAndExoMediaDrmProvider(uuid, FrameworkMediaDrm.DEFAULT_PROVIDER)
            .setMultiSession(true)
            .setPlayClearSamplesWithoutKeys(true)
            .build(drmCallback)
        DrmSessionManagerProvider { manager }
    }.onFailure { Log.e(TAG, "Failed to build $label DrmSessionManager", it) }.getOrNull()
}
