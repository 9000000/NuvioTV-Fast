package com.nuvio.tv.ui.screens.player

import android.net.Uri
import java.net.URI
import java.util.Locale

/**
 * Isolated URL classification and header sanitization policies for TorrServer, Cloudflare R2 /
 * AWS S3 presigned URLs, and IPTV streams, keeping [PlayerMediaSourceFactory] minimal-touch.
 */
internal object PlayerStreamUrlPolicy {

    fun isPresignedOrR2Url(url: String?): Boolean {
        if (url.isNullOrBlank()) return false
        return url.contains("X-Amz-Signature", ignoreCase = true) ||
            url.contains("X-Amz-SignedHeaders", ignoreCase = true) ||
            url.contains("X-Amz-Algorithm", ignoreCase = true) ||
            url.contains("r2.cloudflarestorage.com", ignoreCase = true) ||
            url.contains(".r2.dev", ignoreCase = true)
    }

    fun sanitizeHeadersForUrl(
        url: String,
        sanitizedHeaders: Map<String, String>
    ): Map<String, String> {
        if (isPresignedOrR2Url(url)) {
            return sanitizedHeaders.filterNot { it.key.equals("Authorization", ignoreCase = true) }
        }
        return sanitizedHeaders
    }

    fun isTorrServerUrl(url: String): Boolean {
        if (url.isBlank()) return false

        if (url.contains(":8091") || url.contains(":8090")) {
            if (url.contains("/stream") || url.contains("/play/") || url.contains("/gst/")) {
                return true
            }
        }
        if (url.contains("/stream?link=") || (url.contains("/stream?") && url.contains("link="))) {
            return true
        }
        if (url.contains("/stream?") && url.contains("play")) {
            return true
        }

        val uri = runCatching { URI(url) }.getOrNull()
        val host: String
        val port: Int
        val path: String
        val query: String
        if (uri != null) {
            host = uri.host?.lowercase(Locale.ROOT) ?: ""
            port = uri.port
            path = uri.path ?: ""
            query = uri.query ?: ""
        } else {
            val androidUri = runCatching { Uri.parse(url) }.getOrNull() ?: return false
            host = androidUri.host?.lowercase(Locale.ROOT) ?: ""
            port = androidUri.port
            path = androidUri.path ?: ""
            query = androidUri.query ?: ""
        }

        if ((host == "127.0.0.1" || host == "localhost") && (port == 8091 || port == 8090)) {
            return true
        }
        val hasStreamSegment = path == "/stream" ||
            path.startsWith("/stream/") ||
            path.endsWith("/stream") ||
            path.contains("/stream/")
        if (hasStreamSegment) {
            if (query.contains("link=") || query.contains("play") || port == 8091 || port == 8090) {
                return true
            }
        }
        return path.startsWith("/play/") ||
            path.startsWith("/gst/") ||
            TORRSERVER_HASH_PATH_REGEX.containsMatchIn(path)
    }

    private val TORRSERVER_HASH_PATH_REGEX =
        Regex("""/(?:play|gst)/(?:[a-fA-F0-9]{40}|[a-zA-Z2-7]{32})(?:/|$)""")
}
