package com.nuvio.tv.core.config

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import com.nuvio.tv.domain.model.AmbientDisplayMode

/**
 * Centralized default overrides for the NuvioTV-Fast fork.
 * Keeping defaults here minimizes inline diffs in upstream DataStores and models.
 */
object ForkDefaults {
    const val STREAM_AUTOPLAY_TIMEOUT_SECONDS: Int = 30
    const val PRELOAD_NEXT_EPISODE_SOURCES: Boolean = true
    const val TRAILER_ALLOW_4K: Boolean = false

    // Decision 4A: preserve upstream legal/consent safety defaults for Native P2P
    const val P2P_ENABLED: Boolean = false
    const val HIDE_TORRENT_STATS: Boolean = false

    // Subtitle defaults
    val SUBTITLE_TEXT_COLOR_ARGB: Int = Color.Yellow.toArgb()
    const val SUBTITLE_OUTLINE_WIDTH_MAX: Int = 15

    // Ambient Mode defaults
    const val AMBIENT_ENABLED: Boolean = true
    const val AMBIENT_TIMEOUT_MINUTES: Int = 1
    val AMBIENT_DISPLAY_MODE: AmbientDisplayMode = AmbientDisplayMode.TRAILER
    const val AMBIENT_TRAILER_AUDIO_ENABLED: Boolean = true

    // Layout / Focused poster expand & trailer autoplay defaults
    const val FOCUSED_POSTER_BACKDROP_EXPAND_ENABLED: Boolean = true
    const val FOCUSED_POSTER_BACKDROP_EXPAND_DELAY_SECONDS: Int = 2
    const val FOCUSED_POSTER_BACKDROP_TRAILER_ENABLED: Boolean = true

    // Stream search & ExoPlayer native memory defaults
    const val SHOW_STREAM_SEARCH: Boolean = true
    const val NUVIO_PERFORMANCE_MODE_ENABLED: Boolean = true
}
