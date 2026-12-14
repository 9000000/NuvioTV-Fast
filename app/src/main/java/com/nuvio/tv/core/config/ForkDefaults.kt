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
}
