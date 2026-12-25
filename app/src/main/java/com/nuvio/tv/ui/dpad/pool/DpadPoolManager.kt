package com.nuvio.tv.ui.dpad.pool

import androidx.recyclerview.widget.RecyclerView
import com.nuvio.tv.R
import com.nuvio.tv.core.device.DeviceMemoryTier

/**
 * Memory-tier-aware [RecyclerView.RecycledViewPool] manager for all DpadRecyclerView screens.
 * Uses globally unique [R.id]`vt_dpad_*` viewType IDs so shared pools across nested horizontal rows,
 * 2D grids, and Settings panes can never suffer cross-type ViewHolder collisions.
 */
object DpadPoolManager {
    val VIEW_TYPE_POSTER: Int get() = R.id.vt_dpad_poster
    val VIEW_TYPE_POSTER_LANDSCAPE: Int get() = R.id.vt_dpad_poster_landscape
    val VIEW_TYPE_EPISODE: Int get() = R.id.vt_dpad_episode
    val VIEW_TYPE_AVATAR: Int get() = R.id.vt_dpad_avatar
    val VIEW_TYPE_MODERN_CARD: Int get() = R.id.vt_dpad_modern_card
    val VIEW_TYPE_ROW_SECTION: Int get() = R.id.vt_dpad_row_section
    val VIEW_TYPE_HERO: Int get() = R.id.vt_dpad_hero
    val VIEW_TYPE_STREAM: Int get() = R.id.vt_dpad_stream
    val VIEW_TYPE_CHIP: Int get() = R.id.vt_dpad_chip
    val VIEW_TYPE_LIVETV_GROUP: Int get() = R.id.vt_dpad_livetv_group
    val VIEW_TYPE_LIVETV_CHANNEL: Int get() = R.id.vt_dpad_livetv_channel
    val VIEW_TYPE_LIVETV_PROGRAM: Int get() = R.id.vt_dpad_livetv_program
    val VIEW_TYPE_CALENDAR_DAY: Int get() = R.id.vt_dpad_calendar_day
    val VIEW_TYPE_CALENDAR_AGENDA: Int get() = R.id.vt_dpad_calendar_agenda

    fun createHomeSharedPool(isConstrained: Boolean = DeviceMemoryTier.isConstrained): RecyclerView.RecycledViewPool {
        val scale = if (isConstrained) 0.6f else 1.0f
        fun cap(base: Int) = (base * scale).toInt().coerceAtLeast(4)
        return RecyclerView.RecycledViewPool().apply {
            setMaxRecycledViews(VIEW_TYPE_MODERN_CARD, cap(44))
            setMaxRecycledViews(VIEW_TYPE_POSTER, cap(36))
            setMaxRecycledViews(VIEW_TYPE_POSTER_LANDSCAPE, cap(28))
            setMaxRecycledViews(VIEW_TYPE_ROW_SECTION, cap(10))
            setMaxRecycledViews(VIEW_TYPE_HERO, 2)
        }
    }

    fun createDetailSharedPool(isConstrained: Boolean = DeviceMemoryTier.isConstrained): RecyclerView.RecycledViewPool {
        val scale = if (isConstrained) 0.65f else 1.0f
        fun cap(base: Int) = (base * scale).toInt().coerceAtLeast(4)
        return RecyclerView.RecycledViewPool().apply {
            setMaxRecycledViews(VIEW_TYPE_EPISODE, cap(14))
            setMaxRecycledViews(VIEW_TYPE_AVATAR, cap(16))
            setMaxRecycledViews(VIEW_TYPE_POSTER, cap(24))
            setMaxRecycledViews(VIEW_TYPE_POSTER_LANDSCAPE, cap(18))
            setMaxRecycledViews(VIEW_TYPE_CHIP, cap(16))
        }
    }

    fun createGridPool(isConstrained: Boolean = DeviceMemoryTier.isConstrained): RecyclerView.RecycledViewPool {
        val scale = if (isConstrained) 0.65f else 1.0f
        fun cap(base: Int) = (base * scale).toInt().coerceAtLeast(6)
        return RecyclerView.RecycledViewPool().apply {
            setMaxRecycledViews(VIEW_TYPE_POSTER, cap(32))
            setMaxRecycledViews(VIEW_TYPE_POSTER_LANDSCAPE, cap(24))
            setMaxRecycledViews(VIEW_TYPE_CHIP, cap(14))
        }
    }

    fun createStreamPool(): RecyclerView.RecycledViewPool {
        return RecyclerView.RecycledViewPool().apply {
            setMaxRecycledViews(VIEW_TYPE_STREAM, 18)
            setMaxRecycledViews(VIEW_TYPE_CHIP, 16)
        }
    }

    fun createLiveTvPool(): RecyclerView.RecycledViewPool {
        return RecyclerView.RecycledViewPool().apply {
            setMaxRecycledViews(VIEW_TYPE_LIVETV_GROUP, 16)
            setMaxRecycledViews(VIEW_TYPE_LIVETV_CHANNEL, 28)
            setMaxRecycledViews(VIEW_TYPE_LIVETV_PROGRAM, 20)
        }
    }

    fun createSettingsPool(): RecyclerView.RecycledViewPool {
        return RecyclerView.RecycledViewPool().apply {
            setMaxRecycledViews(R.id.vt_dpad_settings_header, 8)
            setMaxRecycledViews(R.id.vt_dpad_settings_toggle, 14)
            setMaxRecycledViews(R.id.vt_dpad_settings_picker, 14)
            setMaxRecycledViews(R.id.vt_dpad_settings_slider, 8)
            setMaxRecycledViews(R.id.vt_dpad_settings_action, 10)
            setMaxRecycledViews(R.id.vt_dpad_settings_nav, 14)
            setMaxRecycledViews(R.id.vt_dpad_settings_info, 6)
            setMaxRecycledViews(R.id.vt_dpad_settings_swatches, 4)
            setMaxRecycledViews(R.id.vt_dpad_settings_icons, 4)
            setMaxRecycledViews(R.id.vt_dpad_settings_reorder, 10)
            setMaxRecycledViews(R.id.vt_dpad_settings_banner, 4)
            setMaxRecycledViews(R.id.vt_dpad_settings_divider, 8)
        }
    }
}
