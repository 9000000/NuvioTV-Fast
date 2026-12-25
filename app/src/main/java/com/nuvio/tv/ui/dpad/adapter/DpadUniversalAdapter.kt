package com.nuvio.tv.ui.dpad.adapter

import com.nuvio.tv.ui.dpad.theme.NuvioNativeThemeTokens
import com.nuvio.tv.ui.leanback.adapter.LeanbackUniversalAdapter
import com.nuvio.tv.ui.leanback.model.LeanbackCardItem

/**
 * Factory creating [LeanbackUniversalAdapter] instances wired directly to [NuvioNativeThemeTokens]
 * for use inside [com.nuvio.tv.ui.dpad.container.DpadRowRecyclerView] and
 * [com.nuvio.tv.ui.dpad.container.DpadGridRecyclerView].
 */
object DpadCardAdapterFactory {
    fun create(
        cardWidthPx: Int,
        cardHeightPx: Int,
        cornerRadiusPx: Float,
        showLabels: Boolean,
        tokensProvider: () -> NuvioNativeThemeTokens,
        onItemFocused: (Int, LeanbackCardItem) -> Unit = { _, _ -> },
        onItemClick: (LeanbackCardItem) -> Unit,
        onItemLongClick: (LeanbackCardItem) -> Unit = {},
        onLoadMore: () -> Unit = {}
    ): LeanbackUniversalAdapter {
        val initialTokens = tokensProvider()
        return LeanbackUniversalAdapter(
            cardWidthPx = cardWidthPx,
            cardHeightPx = cardHeightPx,
            cornerRadiusPx = cornerRadiusPx,
            showLabels = showLabels,
            animationsEnabled = { tokensProvider().animationsEnabled },
            onItemFocused = onItemFocused,
            onItemClick = onItemClick,
            onItemLongClick = onItemLongClick,
            onLoadMore = onLoadMore,
            themeStyle = initialTokens.toDpadThemeStyle()
        )
    }
}
