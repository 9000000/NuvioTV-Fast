package com.nuvio.tv.ui.dpad.screens.home

import android.text.TextUtils
import android.util.TypedValue
import android.view.ViewGroup
import android.widget.LinearLayout
import android.widget.TextView
import androidx.recyclerview.widget.RecyclerView
import com.nuvio.tv.R
import com.nuvio.tv.domain.model.MetaPreview
import com.nuvio.tv.ui.dpad.pool.DpadPoolManager
import com.nuvio.tv.ui.dpad.theme.NuvioNativeThemeTokens
import com.nuvio.tv.ui.dpad.widgets.applyTvFont
import com.nuvio.tv.ui.dpad.widgets.dp
import com.nuvio.tv.ui.leanback.adapter.LeanbackUniversalAdapter
import com.nuvio.tv.ui.leanback.holder.LeanbackPosterViewHolder
import com.nuvio.tv.ui.leanback.model.LeanbackCardItem
import com.nuvio.tv.ui.screens.home.GridItem
import com.rubensousa.dpadrecyclerview.DpadSpanSizeLookup

/**
 * Pure [com.nuvio.tv.ui.dpad.container.DpadGridRecyclerView] adapter for Grid Home layout.
 * Uses [DpadSpanSizeLookup] to render full-span Section Dividers / Collection Headers alongside
 * N-column hardware-accelerated Poster cards inside a single unified `DpadRecyclerView`.
 */
class DpadGridHomeAdapter(
    private val tokensProvider: () -> NuvioNativeThemeTokens,
    private val isWatched: (MetaPreview) -> Boolean,
    private val onContentClick: (GridItem.Content) -> Unit,
    private val onContentLongClick: (GridItem.Content) -> Unit,
    private val onSeeAllClick: (GridItem.SeeAll) -> Unit,
    private val onFolderClick: (GridItem.CollectionFolder) -> Unit
) : RecyclerView.Adapter<RecyclerView.ViewHolder>() {

    private var items: List<GridItem> = emptyList()
    var cardWidthPx: Int = 220
    var cardHeightPx: Int = 330
    var cornerRadiusPx: Float = 24f
    var showLabels: Boolean = true

    private val delegateAdapter: LeanbackUniversalAdapter by lazy {
        LeanbackUniversalAdapter(
            cardWidthPx = cardWidthPx,
            cardHeightPx = cardHeightPx,
            cornerRadiusPx = cornerRadiusPx,
            showLabels = showLabels,
            animationsEnabled = { tokensProvider().animationsEnabled },
            onItemFocused = { _, _ -> },
            onItemClick = { card ->
                when (val payload = card.payload) {
                    is GridItem.Content -> onContentClick(payload)
                    is GridItem.SeeAll -> onSeeAllClick(payload)
                    is GridItem.CollectionFolder -> onFolderClick(payload)
                }
            },
            onItemLongClick = { card ->
                (card.payload as? GridItem.Content)?.let(onContentLongClick)
            },
            onLoadMore = {},
            themeStyle = tokensProvider().toDpadThemeStyle()
        )
    }

    fun spanSizeLookup(spanCountProvider: () -> Int): DpadSpanSizeLookup = object : DpadSpanSizeLookup() {
        override fun getSpanSize(position: Int): Int {
            return when (items.getOrNull(position)) {
                is GridItem.Hero,
                is GridItem.SectionDivider,
                is GridItem.CollectionHeader -> spanCountProvider().coerceAtLeast(1)
                else -> 1
            }
        }
    }

    fun submitGridItems(newItems: List<GridItem>) {
        // Filter out GridItem.Hero when rendered in header or map inline cleanly
        val filtered = newItems.filterNot { it is GridItem.Hero }
        if (items == filtered) return
        items = filtered
        notifyDataSetChanged()
    }

    override fun getItemCount(): Int = items.size

    override fun getItemViewType(position: Int): Int = when (items[position]) {
        is GridItem.SectionDivider,
        is GridItem.CollectionHeader -> R.id.vt_dpad_settings_header
        else -> DpadPoolManager.VIEW_TYPE_POSTER
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): RecyclerView.ViewHolder {
        val ctx = parent.context
        if (viewType == R.id.vt_dpad_settings_header) {
            val tv = TextView(ctx).apply {
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 19f)
                maxLines = 1
                ellipsize = TextUtils.TruncateAt.END
                isFocusable = false
                setPaddingRelative(0, dp(16), 0, dp(6))
                layoutParams = RecyclerView.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT
                )
            }
            return HeaderViewHolder(tv)
        }
        return LeanbackPosterViewHolder.create(
            context = ctx,
            cardWidthPx = cardWidthPx,
            cardHeightPx = cardHeightPx,
            cornerRadiusPx = cornerRadiusPx,
            showLabels = showLabels,
            adapter = delegateAdapter
        )
    }

    override fun onBindViewHolder(holder: RecyclerView.ViewHolder, position: Int) {
        val item = items.getOrNull(position) ?: return
        val tokens = tokensProvider()
        if (holder is HeaderViewHolder) {
            val title = when (item) {
                is GridItem.SectionDivider -> item.catalogName
                is GridItem.CollectionHeader -> item.title
                else -> ""
            }
            holder.titleView.text = title
            holder.titleView.setTextColor(tokens.textPrimary)
            holder.titleView.applyTvFont(tokens, bold = true)
            return
        }
        if (holder is LeanbackPosterViewHolder) {
            delegateAdapter.themeStyle = tokens.toDpadThemeStyle()
            val card = when (item) {
                is GridItem.Content -> LeanbackCardItem.Poster(
                    key = "${item.catalogId}_${item.item.id}",
                    title = item.item.name,
                    imageUrl = item.item.poster,
                    fallbackImageUrl = item.item.background,
                    badgeText = item.item.imdbRating?.let { "★ %.1f".format(it) },
                    isWatched = isWatched(item.item),
                    payload = item
                )
                is GridItem.SeeAll -> LeanbackCardItem.Poster(
                    key = "see_all_${item.catalogId}_${item.addonId}",
                    title = holder.itemView.context.getString(R.string.action_see_all),
                    imageUrl = null,
                    isSeeAll = true,
                    payload = item
                )
                is GridItem.CollectionFolder -> LeanbackCardItem.Poster(
                    key = "folder_${item.collectionId}_${item.folder.id}",
                    title = item.folder.title,
                    imageUrl = item.folder.coverImageUrl,
                    payload = item
                )
                else -> return
            }
            holder.bind(
                item = card,
                cardWidthPx = cardWidthPx,
                cardHeightPx = cardHeightPx,
                cornerRadiusPx = cornerRadiusPx,
                showLabels = showLabels
            )
        }
    }

    override fun onViewRecycled(holder: RecyclerView.ViewHolder) {
        if (holder is LeanbackPosterViewHolder) {
            holder.unbind()
        }
        super.onViewRecycled(holder)
    }

    private class HeaderViewHolder(val titleView: TextView) : RecyclerView.ViewHolder(titleView)
}
