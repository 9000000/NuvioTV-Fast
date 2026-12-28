package com.nuvio.tv.core.torrent

/**
 * Lightweight in-memory session cache retaining the TorrServer torrent file list and magnet URI
 * fetched when opening a torrent (e.g. from TorrentFilePickerDialog on StreamScreen).
 *
 * Allows in-player Next Episode and Episodes-panel switches to jump directly to the next file
 * inside the same TorrServer pack without redundant addon searches or losing magnet trackers.
 */
data class TorrServerPackSession(
    val infoHash: String,
    val serverUrl: String,
    val magnetLink: String,
    val files: List<TorrServerRemoteFile>,
    val updatedAtMs: Long = System.currentTimeMillis()
)

object TorrServerPackSessionCache {
    private const val MAX_ENTRIES = 6

    private val entries = object : LinkedHashMap<String, TorrServerPackSession>(MAX_ENTRIES + 2, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, TorrServerPackSession>?): Boolean {
            return size > MAX_ENTRIES
        }
    }

    @Synchronized
    fun put(
        infoHash: String,
        serverUrl: String,
        magnetLink: String,
        files: List<TorrServerRemoteFile>
    ) {
        val key = infoHash.trim().lowercase()
        if (key.isEmpty() || files.isEmpty()) return
        val existing = entries[key]
        val resolvedServerUrl = serverUrl.trim().trimEnd('/').ifEmpty { existing?.serverUrl.orEmpty() }
        val resolvedMagnet = magnetLink.trim().ifEmpty { existing?.magnetLink.orEmpty() }
        entries[key] = TorrServerPackSession(
            infoHash = key,
            serverUrl = resolvedServerUrl,
            magnetLink = resolvedMagnet,
            files = files.toList()
        )
    }

    @Synchronized
    fun get(infoHash: String?): TorrServerPackSession? {
        val key = infoHash?.trim()?.lowercase()?.takeIf { it.isNotEmpty() } ?: return null
        return entries[key]
    }

    @Synchronized
    fun clear() {
        entries.clear()
    }
}
