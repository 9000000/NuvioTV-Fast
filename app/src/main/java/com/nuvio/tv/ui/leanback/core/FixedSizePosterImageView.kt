package com.nuvio.tv.ui.leanback.core

import android.content.Context
import android.widget.ImageView

/**
 * Fixed-bounds [ImageView] for `MATCH_PARENT x MATCH_PARENT` `CENTER_CROP` poster/backdrop slots.
 *
 * Suppresses Android's redundant `requestLayout()` inside `setImageDrawable` / `setImageBitmap`
 * once the view has already been laid out, preventing Coil async decodes from bubbling
 * `isLayoutRequested = true` up to `HorizontalGridView` and triggering Leanback's
 * `PF_FORCE_FULL_LAYOUT` smooth-scroll abort or mid-glide relayout hitches.
 */
internal class FixedSizePosterImageView(context: Context) : ImageView(context) {
    private var suppressImageRequestLayout = false

    override fun setImageDrawable(drawable: android.graphics.drawable.Drawable?) {
        val canSuppress = width > 0 && height > 0 && !isLayoutRequested
        suppressImageRequestLayout = canSuppress
        try {
            super.setImageDrawable(drawable)
        } finally {
            suppressImageRequestLayout = false
        }
        if (canSuppress) {
            invalidate()
        }
    }

    override fun requestLayout() {
        if (suppressImageRequestLayout) return
        super.requestLayout()
    }
}
