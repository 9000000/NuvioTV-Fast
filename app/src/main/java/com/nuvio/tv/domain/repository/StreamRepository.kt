package com.nuvio.tv.domain.repository

import com.nuvio.tv.core.network.NetworkResult
import com.nuvio.tv.domain.model.Addon
import com.nuvio.tv.domain.model.AddonStreams
import com.nuvio.tv.domain.model.Stream
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

data class StreamSearchProgress(
    val result: NetworkResult<List<AddonStreams>>,
    val settledAddonNames: Set<String> = emptySet()
)

interface StreamRepository {
    /** Suspends local plugin work while playback owns the device, then resumes the same search. */
    fun setLocalPluginSearchPaused(paused: Boolean)

    /**
     * Fetches streams from all installed addons for a given video ID
     * @param type The content type (movie, series, etc.)
     * @param videoId The video ID (for movies: IMDB ID, for series: IMDB_ID:season:episode)
     * @param season Optional season number for TV shows (used by local plugins)
     * @param episode Optional episode number for TV shows (used by local plugins)
     * @param contentId The title's own id (its meta's), when known; built-in Usenet reads it when
     * the video id is an anime catalog's
     * @return Flow of AddonStreams grouped by addon
     */
    fun getStreamsFromAllAddons(
        type: String,
        videoId: String,
        season: Int? = null,
        episode: Int? = null,
        forceRefresh: Boolean = false,
        priorityBingeGroup: String? = null,
        preferredPluginOnly: Boolean = false,
        continuePluginOnly: Boolean = false,
        contentId: String? = null
    ): Flow<NetworkResult<List<AddonStreams>>>

    /**
     * Same shared search session as [getStreamsFromAllAddons], but also reports which add-ons
     * have already settled (including empty/failed responses) so callers such as next-episode
     * auto-play do not wait for a timeout after the target add-on has already finished.
     */
    fun getStreamsWithProgressFromAllAddons(
        type: String,
        videoId: String,
        season: Int? = null,
        episode: Int? = null,
        forceRefresh: Boolean = false,
        priorityBingeGroup: String? = null,
        preferredPluginOnly: Boolean = false,
        continuePluginOnly: Boolean = false,
        contentId: String? = null,
        priorityAddonName: String? = null
    ): Flow<StreamSearchProgress> = getStreamsFromAllAddons(
        type = type,
        videoId = videoId,
        season = season,
        episode = episode,
        forceRefresh = forceRefresh,
        priorityBingeGroup = priorityBingeGroup,
        preferredPluginOnly = preferredPluginOnly,
        continuePluginOnly = continuePluginOnly,
        contentId = contentId
    ).map { StreamSearchProgress(result = it) }

    /**
     * Returns streams a recent search already holds for this video, including a plugin
     * continuation stored under a different search mode. Never starts a search.
     */
    suspend fun getCachedStreamsFromAllAddons(
        type: String,
        videoId: String,
        season: Int? = null,
        episode: Int? = null
    ): List<AddonStreams>?

    /**
     * Fetches streams from a specific addon.
     *
     * Takes the installed [Addon] rather than a bare base URL so the display name and logo
     * stamped onto the returned streams come from the manifest already held in memory.
     *
     * @param addon The installed addon to query
     * @param type The content type
     * @param videoId The video ID
     * @return NetworkResult containing list of streams
     */
    suspend fun getStreamsFromAddon(
        addon: Addon,
        type: String,
        videoId: String
    ): NetworkResult<List<Stream>>
}
