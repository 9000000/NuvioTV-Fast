package com.nuvio.tv.domain.model

/**
 * Controls the visual style of the focused poster border / focus ring.
 *
 * [THEME]        – Follows the active app theme accent gradient.
 * [POSTER_COLOR] – Dynamically matches each poster's dominant color, completely independent of the app theme (default).
 * [RAINBOW]      – Multi-color rainbow gradient.
 * [PRISM]        – Cut-edge prism glint with blue/amber chromatic sparkles (ported from Nuvio Arc).
 * [SOLID_WHITE]  – Plain white solid border.
 * [SOLID_RED]    – Vibrant red solid border.
 * [SOLID_BLUE]   – Electric blue solid border.
 * [SOLID_GOLD]   – Gold / amber solid border.
 * [NONE]         – No border on focused poster (transparent).
 */
enum class PosterBorderStyle {
    THEME,
    POSTER_COLOR,
    RAINBOW,
    PRISM,
    SOLID_WHITE,
    SOLID_RED,
    SOLID_BLUE,
    SOLID_GOLD,
    NONE;

    companion object {
        val Default: PosterBorderStyle = POSTER_COLOR
    }
}
