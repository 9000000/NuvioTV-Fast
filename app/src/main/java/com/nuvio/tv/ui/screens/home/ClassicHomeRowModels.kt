package com.nuvio.tv.ui.screens.home

import android.content.Context
import com.nuvio.tv.R
import com.nuvio.tv.domain.model.CatalogRow
import com.nuvio.tv.domain.model.Collection
import com.nuvio.tv.domain.model.CollectionFolder
import com.nuvio.tv.domain.model.ContinueWatchingCardStyle
import com.nuvio.tv.domain.model.MetaPreview
import com.nuvio.tv.domain.model.PosterShape
import com.nuvio.tv.domain.model.stableItemKey
import com.nuvio.tv.domain.model.stableKey
import com.nuvio.tv.ui.leanback.core.LeanbackCardExpandSpec
import com.nuvio.tv.ui.leanback.model.LeanbackCardItem
import com.nuvio.tv.ui.util.computeAirDateBadgeText
import com.nuvio.tv.ui.util.computePremiereBadgeText
import com.nuvio.tv.ui.util.localizedContentType
import com.nuvio.tv.ui.util.localizedGenreLabel

internal enum class ClassicRowKind {
    CONTINUE_WATCHING,
    UPCOMING,
    CATALOG,
    COLLECTION
}

internal sealed class ClassicHomeListRow(val key: String) {
    data class HeroRow(
        val items: List<MetaPreview>
    ) : ClassicHomeListRow(CLASSIC_HERO_ROW_KEY)

    data class NativeCardsRow(
        val rowKey: String,
        val kind: ClassicRowKind,
        val homeRowIndex: Int,
        val title: String,
        val subtitle: String? = null,
        val items: List<LeanbackCardItem>,
        val cardWidthPx: Int,
        val cardHeightPx: Int,
        val cornerRadiusPx: Float,
        val showLabels: Boolean,
        val expandEnabled: Boolean = false,
        val catalogRow: CatalogRow? = null,
        val collection: Collection? = null
    ) : ClassicHomeListRow(rowKey)
}

internal const val CLASSIC_HERO_ROW_KEY = "hero_carousel"
internal const val CLASSIC_CONTINUE_WATCHING_ROW_KEY = "continue_watching"
internal const val CLASSIC_UPCOMING_ROW_KEY = "upcoming_section"

internal fun computeClassicImmersiveBackdropAlpha(
    firstVisibleRowIndex: Int,
    firstVisibleRowOffsetPx: Int,
    fadeDistancePx: Float
): Float {
    if (firstVisibleRowIndex > 0 || fadeDistancePx <= 0f) return 0f
    return (1f - (firstVisibleRowOffsetPx.coerceAtLeast(0) / fadeDistancePx)).coerceIn(0f, 1f)
}

internal fun findNextClassicRowIndex(
    rows: List<ClassicHomeListRow>,
    currentIndex: Int,
    direction: Int
): Int {
    if (rows.isEmpty() || direction == 0) return -1
    val step = if (direction > 0) 1 else -1
    var candidate = currentIndex + step
    while (candidate in rows.indices) {
        val row = rows[candidate]
        val hasContent = when (row) {
            is ClassicHomeListRow.HeroRow -> row.items.isNotEmpty()
            is ClassicHomeListRow.NativeCardsRow -> row.items.isNotEmpty()
        }
        if (hasContent) return candidate
        candidate += step
    }
    return -1
}

internal fun mapContinueWatchingToLeanbackCards(
    items: List<ContinueWatchingItem>,
    cardStyle: ContinueWatchingCardStyle,
    globalLandscape: Boolean,
    alwaysShowLandscapeClearlogo: Boolean,
    context: Context
): List<LeanbackCardItem> {
    val isLandscapeCard = globalLandscape || cardStyle != ContinueWatchingCardStyle.POSTER
    val list = ArrayList<LeanbackCardItem>(items.size)
    items.forEachIndexed { index, item ->
        val expandedArt = item.resolveExpandedBackdropArtwork(
            alwaysShowLandscapeClearlogo = alwaysShowLandscapeClearlogo
        )
        when (item) {
            is ContinueWatchingItem.InProgress -> {
                val p = item.progress
                val pct = p.progressPercent?.toInt()
                    ?: if (p.duration > 0L) ((p.position.toFloat() / p.duration) * 100f).toInt() else 0
                val episodeCode = if (p.season != null && p.episode != null) {
                    context.getString(R.string.season_episode_format, p.season, p.episode)
                } else null
                val imageUrl = if (isLandscapeCard) {
                    expandedArt.imageUrl ?: p.backdrop ?: p.poster
                } else {
                    p.poster ?: p.backdrop
                }
                list.add(
                    LeanbackCardItem.Poster(
                        key = "cw_inprog_${p.contentId}_${p.season}_${p.episode}_$index",
                        title = p.name,
                        imageUrl = imageUrl,
                        fallbackImageUrl = expandedArt.fallbackUrl ?: item.originalPoster,
                        subtitle = episodeCode ?: p.episodeTitle,
                        isLandscape = isLandscapeCard,
                        progressPercent = pct.coerceIn(0, 100),
                        badgeText = episodeCode,
                        payload = item
                    )
                )
            }
            is ContinueWatchingItem.NextUp -> {
                val info = item.info
                val badge = when {
                    info.isPremiere -> computePremiereBadgeText(context, info.released, info.airDateLabel)
                        ?: context.getString(R.string.cw_premiere)
                    info.isReleaseAlert -> if (info.isNewSeasonRelease) {
                        context.getString(R.string.cw_new_season)
                    } else {
                        context.getString(R.string.cw_new_episode)
                    }
                    !info.hasAired -> computeAirDateBadgeText(context, info.released, info.airDateLabel)
                        ?: context.getString(R.string.cw_upcoming)
                    else -> context.getString(R.string.cw_next_up)
                }
                val episodeCode = context.getString(R.string.season_episode_format, info.season, info.episode)
                val imageUrl = if (isLandscapeCard) {
                    expandedArt.imageUrl ?: info.backdrop ?: info.poster
                } else {
                    info.poster ?: info.backdrop
                }
                list.add(
                    LeanbackCardItem.Poster(
                        key = "cw_nextup_${info.contentId}_${info.season}_${info.episode}_$index",
                        title = info.name,
                        imageUrl = imageUrl,
                        fallbackImageUrl = expandedArt.fallbackUrl ?: item.originalPoster,
                        subtitle = episodeCode,
                        isLandscape = isLandscapeCard,
                        badgeText = badge,
                        payload = item
                    )
                )
            }
        }
    }
    return list
}

internal fun mapCatalogRowToLeanbackCards(
    catalogRow: CatalogRow,
    isLandscape: Boolean,
    showSeeAll: Boolean,
    seeAllLabel: String,
    showImdbRatings: Boolean,
    isItemWatched: (MetaPreview) -> Boolean,
    expandEnabled: Boolean,
    context: Context
): List<LeanbackCardItem> {
    val list = ArrayList<LeanbackCardItem>(catalogRow.items.size + if (showSeeAll) 1 else 0)
    catalogRow.items.forEach { item ->
        val isPlaceholder = item.id.startsWith("__placeholder_")
        val ratingBadge = if (showImdbRatings && !isPlaceholder) {
            item.imdbRating?.let { rating ->
                if (rating > 0f) String.format(java.util.Locale.US, "★ %.1f", rating) else null
            }
        } else null
        val metaTokens = if (expandEnabled && !isPlaceholder) {
            LeanbackCardExpandSpec.formatExpandedMetaTokens(
                apiType = item.apiType,
                contentType = item.type,
                genres = item.genres,
                seasonCount = item.seasonCount,
                releaseInfo = item.releaseInfo,
                imdbRating = item.imdbRating,
                showImdbRatings = showImdbRatings,
                localizeGenre = { genre -> localizedGenreLabel(context, genre) }
            )
        } else emptyList()
        list.add(
            LeanbackCardItem.Poster(
                key = catalogRow.stableItemKey(item),
                title = item.name,
                imageUrl = if (isLandscape) {
                    item.landscapePoster ?: item.backdropUrl ?: item.poster
                } else {
                    item.poster ?: item.backdropUrl
                },
                fallbackImageUrl = item.rawPosterUrl,
                subtitle = item.releaseInfo?.takeIf { it.isNotBlank() && !isPlaceholder },
                isLandscape = isLandscape,
                badgeText = ratingBadge,
                isWatched = !isPlaceholder && isItemWatched(item),
                payload = item,
                backdropUrl = if (expandEnabled && !isPlaceholder) item.backdropUrl else null,
                landscapePosterUrl = if (expandEnabled && !isPlaceholder) item.landscapePoster else null,
                logoUrl = if (expandEnabled && !isPlaceholder) item.logo else null,
                expandedMetaTokens = metaTokens,
                ageRating = if (expandEnabled && !isPlaceholder) item.ageRating else null,
                description = if (expandEnabled && !isPlaceholder) item.description else null
            )
        )
    }
    if (showSeeAll) {
        list.add(
            LeanbackCardItem.Poster(
                key = "${catalogRow.type}_${catalogRow.catalogId}_see_all",
                title = seeAllLabel,
                imageUrl = null,
                isLandscape = isLandscape,
                isSeeAll = true,
                payload = "SEE_ALL"
            )
        )
    }
    return list
}

internal fun mapCollectionRowToLeanbackCards(
    collection: Collection
): List<LeanbackCardItem> {
    val list = ArrayList<LeanbackCardItem>(collection.folders.size)
    collection.folders.forEach { folder: CollectionFolder ->
        val isLandscape = folder.tileShape == PosterShape.LANDSCAPE
        list.add(
            LeanbackCardItem.Poster(
                key = "collection_${collection.id}_folder_${folder.id}",
                title = folder.title,
                imageUrl = folder.coverImageUrl,
                isLandscape = isLandscape,
                payload = folder,
                isCollectionCover = true
            )
        )
    }
    return list
}

internal fun formatClassicCatalogHeader(
    catalogRow: CatalogRow,
    showAddonName: Boolean,
    showCatalogTypeSuffix: Boolean,
    context: Context
): Pair<String, String?> {
    val rawType = catalogRow.rawType.takeIf { it.isNotBlank() } ?: catalogRow.apiType
    val typeLabel = localizedContentType(context, rawType)
    val formattedName = catalogRow.catalogName.replaceFirstChar { it.uppercase() }
    val title = when {
        formattedName.isBlank() -> ""
        showCatalogTypeSuffix && typeLabel.isNotEmpty() -> "$formattedName - $typeLabel"
        else -> formattedName
    }
    val subtitle = if (showAddonName && title.isNotBlank()) {
        context.getString(R.string.catalog_from_addon, catalogRow.addonName)
    } else null
    return title to subtitle
}
