package com.nuvio.tv.ui.leanback.pool

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.recyclerview.widget.RecyclerView

/**
 * RecycledViewPool Manager for Android Leanback Native Lists and Grids.
 * Right-sizes view pools per ViewType so heavy Episode/Avatar holders never over-allocate
 * while Poster rows and 2D grids eliminate inflation stutter during rapid navigation.
 */
object LeanbackPoolManager {
    const val VIEW_TYPE_POSTER = 0
    const val VIEW_TYPE_EPISODE = 1
    const val VIEW_TYPE_AVATAR = 2
    const val VIEW_TYPE_POSTER_LANDSCAPE = 3
    // Dedicated view type for Modern Home cards so they never collide with LeanbackUniversalAdapter view types.
    const val VIEW_TYPE_MODERN_CARD = 100
    // Dedicated view types for nested native vertical Home rows (row-level recycling).
    const val VIEW_TYPE_MODERN_ROW = 200
    const val VIEW_TYPE_CLASSIC_HERO = 201
    const val VIEW_TYPE_CLASSIC_ROW = 202
    // Dedicated view types for Native Leanback Settings Engine (Level 3).
    const val VIEW_TYPE_SETTINGS_SECTION_HEADER = 300
    const val VIEW_TYPE_SETTINGS_COLLAPSIBLE = 301
    const val VIEW_TYPE_SETTINGS_TOGGLE = 302
    const val VIEW_TYPE_SETTINGS_ACTION = 303
    const val VIEW_TYPE_SETTINGS_SLIDER = 304
    const val VIEW_TYPE_SETTINGS_CHOICE_STRIP = 305
    const val VIEW_TYPE_SETTINGS_NOTE = 306
    const val VIEW_TYPE_SETTINGS_BUTTON = 307
    const val VIEW_TYPE_SETTINGS_COMPOSE_SLOT = 308
    const val VIEW_TYPE_SETTINGS_CHOICE_OPTION = 309

    fun createSharedPool(
        maxPosters: Int = 40,
        maxLandscapePosters: Int = 32,
        maxAvatars: Int = 16,
        maxEpisodes: Int = 12
    ): RecyclerView.RecycledViewPool {
        return RecyclerView.RecycledViewPool().apply {
            setMaxRecycledViews(VIEW_TYPE_POSTER, maxPosters)
            setMaxRecycledViews(VIEW_TYPE_POSTER_LANDSCAPE, maxLandscapePosters)
            setMaxRecycledViews(VIEW_TYPE_AVATAR, maxAvatars)
            setMaxRecycledViews(VIEW_TYPE_EPISODE, maxEpisodes)
        }
    }

    fun createGridPool(
        maxPosters: Int = 30,
        maxLandscapePosters: Int = 24
    ): RecyclerView.RecycledViewPool {
        return RecyclerView.RecycledViewPool().apply {
            setMaxRecycledViews(VIEW_TYPE_POSTER, maxPosters)
            setMaxRecycledViews(VIEW_TYPE_POSTER_LANDSCAPE, maxLandscapePosters)
        }
    }

    fun createModernHomePool(maxPerType: Int = 48): RecyclerView.RecycledViewPool {
        return RecyclerView.RecycledViewPool().apply {
            setMaxRecycledViews(VIEW_TYPE_MODERN_CARD, maxPerType)
        }
    }

    fun createHomeRowPool(
        maxModernRows: Int = 6,
        maxClassicRows: Int = 6,
        maxClassicHero: Int = 1
    ): RecyclerView.RecycledViewPool {
        return RecyclerView.RecycledViewPool().apply {
            setMaxRecycledViews(VIEW_TYPE_MODERN_ROW, maxModernRows)
            setMaxRecycledViews(VIEW_TYPE_CLASSIC_ROW, maxClassicRows)
            setMaxRecycledViews(VIEW_TYPE_CLASSIC_HERO, maxClassicHero)
        }
    }

    fun createSettingsPool(): RecyclerView.RecycledViewPool {
        return RecyclerView.RecycledViewPool().apply {
            setMaxRecycledViews(VIEW_TYPE_SETTINGS_SECTION_HEADER, 8)
            setMaxRecycledViews(VIEW_TYPE_SETTINGS_COLLAPSIBLE, 14)
            setMaxRecycledViews(VIEW_TYPE_SETTINGS_TOGGLE, 24)
            setMaxRecycledViews(VIEW_TYPE_SETTINGS_ACTION, 24)
            setMaxRecycledViews(VIEW_TYPE_SETTINGS_SLIDER, 10)
            setMaxRecycledViews(VIEW_TYPE_SETTINGS_CHOICE_STRIP, 6)
            setMaxRecycledViews(VIEW_TYPE_SETTINGS_NOTE, 8)
            setMaxRecycledViews(VIEW_TYPE_SETTINGS_BUTTON, 6)
            setMaxRecycledViews(VIEW_TYPE_SETTINGS_COMPOSE_SLOT, 2)
            setMaxRecycledViews(VIEW_TYPE_SETTINGS_CHOICE_OPTION, 20)
        }
    }
}

val LocalLeanbackRecycledViewPool = staticCompositionLocalOf<RecyclerView.RecycledViewPool?> { null }

@Composable
fun rememberSharedLeanbackPool(
    maxPosters: Int = 40,
    maxLandscapePosters: Int = 32,
    maxAvatars: Int = 16,
    maxEpisodes: Int = 12
): RecyclerView.RecycledViewPool {
    return remember(maxPosters, maxLandscapePosters, maxAvatars, maxEpisodes) {
        LeanbackPoolManager.createSharedPool(
            maxPosters = maxPosters,
            maxLandscapePosters = maxLandscapePosters,
            maxAvatars = maxAvatars,
            maxEpisodes = maxEpisodes
        )
    }
}
