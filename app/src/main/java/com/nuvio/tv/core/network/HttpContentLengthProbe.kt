package com.nuvio.tv.core.network

import okhttp3.OkHttpClient
import okhttp3.Request

/**
 * Shared R2/S3-safe content-length probe using `GET Range: bytes=0-0` instead of `HEAD`.
 * Cloudflare R2 / AWS S3 presigned URLs sign only `host` (`X-Amz-SignedHeaders=host`) and reject
 * `HEAD` with HTTP 403; a 1-byte range `GET` is universally accepted and reports total size via
 * `Content-Range: bytes 0-0/TOTAL` (falling back to `Content-Length` on HTTP 200).
 */
object HttpContentLengthProbe {

    fun buildProbeRequest(
        url: String,
        headers: Map<String, String>,
        defaultUserAgent: String? = null
    ): Request {
        val builder = Request.Builder()
            .url(url)
            .get()
            .header("Range", "bytes=0-0")
        headers.forEach { (k, v) ->
            if (!k.equals("Range", ignoreCase = true)) {
                builder.header(k, v)
            }
        }
        if (defaultUserAgent != null && headers.none { it.key.equals("User-Agent", ignoreCase = true) }) {
            builder.header("User-Agent", defaultUserAgent)
        }
        return builder.build()
    }

    fun extractTotalLength(
        contentRange: String?,
        contentLengthHeader: String?,
        bodyContentLength: Long?
    ): Long? {
        if (!contentRange.isNullOrBlank()) {
            val fromRange = contentRange.substringAfterLast('/', "").trim().toLongOrNull()
            if (fromRange != null && fromRange > 0L) return fromRange
        }
        val fromHeader = contentLengthHeader?.trim()?.toLongOrNull()
        if (fromHeader != null && fromHeader > 0L) return fromHeader
        return bodyContentLength?.takeIf { it > 0L }
    }

    fun probeContentLength(
        client: OkHttpClient,
        url: String,
        headers: Map<String, String>,
        defaultUserAgent: String? = null
    ): Long? {
        val request = buildProbeRequest(url, headers, defaultUserAgent)
        return client.newCall(request).execute().use { response ->
            if (!response.isSuccessful) return null
            extractTotalLength(
                contentRange = response.header("Content-Range"),
                contentLengthHeader = response.header("Content-Length"),
                bodyContentLength = response.body?.contentLength()
            )
        }
    }
}
