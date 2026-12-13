package com.nuvio.tv.ui.screens.home

import androidx.compose.ui.unit.dp
import com.nuvio.tv.domain.model.ContentType
import com.nuvio.tv.domain.model.MetaPreview
import com.nuvio.tv.domain.model.PosterShape
import com.nuvio.tv.ui.util.asStable
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ModernHomeRowPosterShapeTest {

    private val portraitW = 110.dp
    private val portraitH = 165.dp
    private val landscapeW = 240.dp
    private val landscapeH = 135.dp
    private val cwW = 260.dp
    private val cwH = 146.dp

    private fun stubHeroPreview(title: String) = HeroPreview(
        title = title,
        logo = null,
        description = null,
        contentTypeText = null,
        yearText = null,
        imdbText = null,
        genres = emptyList<String>().asStable(),
        poster = null,
        backdrop = null,
        imageUrl = null
    )

    private fun catalogItem(
        id: String,
        posterShape: PosterShape,
        apiType: String = "tv"
    ): ModernCarouselItem {
        val meta = MetaPreview(
            id = id,
            type = ContentType.fromString(apiType),
            rawType = apiType,
            name = "Item $id",
            poster = "https://example.com/$id.jpg",
            posterShape = posterShape,
            background = null,
            logo = null,
            description = null,
            releaseInfo = null,
            imdbRating = null,
            genres = emptyList()
        )
        return ModernCarouselItem(
            key = "catalog_$id",
            title = meta.name,
            subtitle = null,
            imageUrl = meta.poster,
            heroPreview = stubHeroPreview(meta.name),
            payload = ModernPayload.Catalog(
                focusKey = "row::$id",
                itemId = id,
                itemType = apiType,
                addonBaseUrl = "https://addon.example.com",
                trailerTitle = meta.name,
                trailerReleaseInfo = null,
                trailerApiType = apiType
            ),
            metaPreview = meta
        )
    }

    private fun catalogRow(
        key: String = "tv_row",
        items: List<ModernCarouselItem>
    ) = HeroCarouselRow(
        key = key,
        title = "TV Channels",
        globalRowIndex = 0,
        items = items.asStable()
    )

    @Test
    fun `catalog row with addon LANDSCAPE posterShape resolves landscape metrics even when global toggle is off`() {
        val row = catalogRow(items = listOf(catalogItem("ch1", PosterShape.LANDSCAPE)))

        val metrics = row.effectiveCatalogCardMetrics(
            useLandscapePosters = false,
            portraitCardWidth = portraitW,
            portraitCardHeight = portraitH,
            landscapeCardWidth = landscapeW,
            landscapeCardHeight = landscapeH,
            continueWatchingCardWidth = cwW,
            continueWatchingCardHeight = cwH
        )

        assertEquals(landscapeW, metrics.width)
        assertEquals(landscapeH, metrics.height)
        assertTrue(row.isLandscapeRow(useLandscapePosters = false))
    }

    @Test
    fun `catalog row with addon SQUARE posterShape resolves square metrics when global toggle is off`() {
        val row = catalogRow(items = listOf(catalogItem("ch2", PosterShape.SQUARE)))

        val metrics = row.effectiveCatalogCardMetrics(
            useLandscapePosters = false,
            portraitCardWidth = portraitW,
            portraitCardHeight = portraitH,
            landscapeCardWidth = landscapeW,
            landscapeCardHeight = landscapeH,
            continueWatchingCardWidth = cwW,
            continueWatchingCardHeight = cwH
        )

        assertEquals(portraitH, metrics.width)
        assertEquals(portraitH, metrics.height)
        assertFalse(row.isLandscapeRow(useLandscapePosters = false))
    }

    @Test
    fun `catalog row skips placeholder items when resolving posterShape`() {
        val row = catalogRow(
            items = listOf(
                catalogItem("__placeholder_0", PosterShape.POSTER),
                catalogItem("ch3", PosterShape.LANDSCAPE)
            )
        )

        val metrics = row.effectiveCatalogCardMetrics(
            useLandscapePosters = false,
            portraitCardWidth = portraitW,
            portraitCardHeight = portraitH,
            landscapeCardWidth = landscapeW,
            landscapeCardHeight = landscapeH,
            continueWatchingCardWidth = cwW,
            continueWatchingCardHeight = cwH
        )

        assertEquals(landscapeW, metrics.width)
        assertEquals(landscapeH, metrics.height)
        assertTrue(row.isLandscapeRow(useLandscapePosters = false))
    }

    @Test
    fun `collection folder row keeps its own tileShape even when global landscape toggle is on`() {
        val folderItem = ModernCarouselItem(
            key = "folder_1",
            title = "Folder",
            subtitle = null,
            imageUrl = null,
            heroPreview = stubHeroPreview("Folder"),
            payload = ModernPayload.CollectionFolder(
                focusKey = "collection_c1::f1",
                collectionId = "c1",
                collectionTitle = "Collection",
                folderId = "f1",
                posterShape = PosterShape.POSTER,
                focusGlowEnabled = false,
                focusGifEnabled = false,
                focusGifUrl = null,
                heroBackdropUrl = null,
                heroVideoUrl = null,
                titleLogoUrl = null
            )
        )
        val row = catalogRow(key = "collection_c1", items = listOf(folderItem))

        val metrics = row.effectiveCatalogCardMetrics(
            useLandscapePosters = true,
            portraitCardWidth = portraitW,
            portraitCardHeight = portraitH,
            landscapeCardWidth = landscapeW,
            landscapeCardHeight = landscapeH,
            continueWatchingCardWidth = cwW,
            continueWatchingCardHeight = cwH
        )

        assertEquals(portraitW, metrics.width)
        assertEquals(portraitH, metrics.height)
        assertFalse(row.isLandscapeRow(useLandscapePosters = true))
    }

    @Test
    fun `continue watching row uses continue watching dimensions`() {
        val row = catalogRow(
            key = MODERN_CONTINUE_WATCHING_ROW_KEY,
            items = listOf(catalogItem("m1", PosterShape.LANDSCAPE, apiType = "movie"))
        )

        val metrics = row.effectiveCatalogCardMetrics(
            useLandscapePosters = false,
            portraitCardWidth = portraitW,
            portraitCardHeight = portraitH,
            landscapeCardWidth = landscapeW,
            landscapeCardHeight = landscapeH,
            continueWatchingCardWidth = cwW,
            continueWatchingCardHeight = cwH
        )

        assertEquals(cwW, metrics.width)
        assertEquals(cwH, metrics.height)
        assertFalse(row.isLandscapeRow(useLandscapePosters = true))
    }
}
