package com.nuvio.tv.ui.screens.home

import com.nuvio.tv.ui.util.StableList
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ModernHomeVerticalStepHandoffPolicyTest {

    @Test
    fun `findNextNonEmptyModernRowStep skips empty rows and records skipped indices`() {
        val rows = listOf(
            nonEmptyRow("r0"),
            emptyRow("r1"),
            emptyRow("r2"),
            nonEmptyRow("r3")
        )

        val stepDown = findNextNonEmptyModernRowStep(rows, currentIndex = 0, direction = 1)
        assertEquals(3, stepDown.targetIndex)
        assertEquals(listOf(1, 2), stepDown.skippedEmptyIndices)

        val stepUp = findNextNonEmptyModernRowStep(rows, currentIndex = 3, direction = -1)
        assertEquals(0, stepUp.targetIndex)
        assertEquals(listOf(2, 1), stepUp.skippedEmptyIndices)
    }

    @Test
    fun `shouldExitVerticalGridUpToBanner triggers only when stepping up past first row`() {
        val rows = listOf(nonEmptyRow("r0"), nonEmptyRow("r1"))

        val upFromTop = findNextNonEmptyModernRowStep(rows, currentIndex = 0, direction = -1)
        assertEquals(-1, upFromTop.targetIndex)
        assertTrue(shouldExitVerticalGridUpToBanner(direction = -1, targetIndex = upFromTop.targetIndex))

        val downFromBottom = findNextNonEmptyModernRowStep(rows, currentIndex = 1, direction = 1)
        assertEquals(-1, downFromBottom.targetIndex)
        assertFalse(shouldExitVerticalGridUpToBanner(direction = 1, targetIndex = downFromBottom.targetIndex))

        val upFromSecond = findNextNonEmptyModernRowStep(rows, currentIndex = 1, direction = -1)
        assertEquals(0, upFromSecond.targetIndex)
        assertFalse(shouldExitVerticalGridUpToBanner(direction = -1, targetIndex = upFromSecond.targetIndex))
    }

    @Test
    fun `homeVerticalScrollState tracks visible range and delegates scroll commands`() {
        val state = HomeVerticalScrollState(initialFirstVisibleRowIndex = 2, initialFirstVisibleRowOffsetPx = 12)
        assertEquals(2, state.firstVisibleRowIndex)
        assertEquals(12, state.firstVisibleRowOffsetPx)

        var lastCommand: Triple<Int, Int, Boolean>? = null
        state.attachHandlers(
            onScrollToRow = { idx, offset, smooth -> lastCommand = Triple(idx, offset, smooth) },
            onRestoreFocus = { true }
        )
        state.scrollToRow(4, 24, smooth = true)
        assertEquals(Triple(4, 24, true), lastCommand)
        assertTrue(state.restoreFocusToActiveRow())

        state.updateVisibleRange(firstIndex = 1, lastIndex = 3, firstOffsetPx = 18, indices = listOf(1, 2, 3))
        state.updateScrolling(scrolling = true, holding = true)
        assertEquals(1, state.firstVisibleRowIndex)
        assertEquals(3, state.lastVisibleRowIndex)
        assertEquals(18, state.firstVisibleRowOffsetPx)
        assertEquals(listOf(1, 2, 3), state.visibleRowIndices)
        assertTrue(state.isScrollInProgress)
        assertTrue(state.isHoldScrolling)

        state.detachHandlers()
        assertFalse(state.restoreFocusToActiveRow())
    }

    @Test
    fun `computeClassicImmersiveBackdropAlpha fades linearly over fadeDistance and clamps to 0 when past row 0`() {
        assertEquals(1f, computeClassicImmersiveBackdropAlpha(0, 0, 180f), 0.001f)
        assertEquals(0.5f, computeClassicImmersiveBackdropAlpha(0, 90, 180f), 0.001f)
        assertEquals(0f, computeClassicImmersiveBackdropAlpha(0, 200, 180f), 0.001f)
        assertEquals(0f, computeClassicImmersiveBackdropAlpha(1, 0, 180f), 0.001f)
    }

    @Test
    fun `findNextClassicRowIndex skips empty native rows cleanly`() {
        val rows = listOf(
            ClassicHomeListRow.HeroRow(items = emptyList()),
            ClassicHomeListRow.NativeCardsRow(
                rowKey = "r1",
                kind = ClassicRowKind.CATALOG,
                homeRowIndex = 0,
                title = "Row 1",
                items = listOf(
                    com.nuvio.tv.ui.leanback.model.LeanbackCardItem.Poster(
                        key = "p1",
                        title = "Movie 1",
                        imageUrl = "https://example.test/1.jpg"
                    )
                ),
                cardWidthPx = 180,
                cardHeightPx = 270,
                cornerRadiusPx = 12f,
                showLabels = true
            ),
            ClassicHomeListRow.NativeCardsRow(
                rowKey = "r2_empty",
                kind = ClassicRowKind.CATALOG,
                homeRowIndex = 1,
                title = "Empty",
                items = emptyList(),
                cardWidthPx = 180,
                cardHeightPx = 270,
                cornerRadiusPx = 12f,
                showLabels = true
            ),
            ClassicHomeListRow.NativeCardsRow(
                rowKey = "r3",
                kind = ClassicRowKind.COLLECTION,
                homeRowIndex = 2,
                title = "Collection",
                items = listOf(
                    com.nuvio.tv.ui.leanback.model.LeanbackCardItem.Poster(
                        key = "c1",
                        title = "Folder 1",
                        imageUrl = null,
                        isCollectionCover = true
                    )
                ),
                cardWidthPx = 180,
                cardHeightPx = 270,
                cornerRadiusPx = 12f,
                showLabels = true
            )
        )

        assertEquals(3, findNextClassicRowIndex(rows, currentIndex = 1, direction = 1))
        assertEquals(1, findNextClassicRowIndex(rows, currentIndex = 3, direction = -1))
        assertEquals(-1, findNextClassicRowIndex(rows, currentIndex = 1, direction = -1))
        assertEquals(-1, findNextClassicRowIndex(rows, currentIndex = 3, direction = 1))
    }

    @Test
    fun `vertical and horizontal smooth scroll durations are strictly symmetric across opposite directions`() {
        assertEquals(0, resolveVerticalSmoothScrollDurationMs(isHolding = false, dy = 0))
        assertEquals(0, resolveVerticalSmoothScrollDurationMs(isHolding = true, dy = 0))
        assertEquals(
            VERTICAL_STEP_SCROLL_DURATION_MS,
            resolveVerticalSmoothScrollDurationMs(isHolding = false, dy = 360)
        )
        assertEquals(
            resolveVerticalSmoothScrollDurationMs(isHolding = false, dy = 360),
            resolveVerticalSmoothScrollDurationMs(isHolding = false, dy = -360)
        )
        assertEquals(
            VERTICAL_HOLD_SCROLL_DURATION_MS,
            resolveVerticalSmoothScrollDurationMs(isHolding = true, dy = 360)
        )
        assertEquals(
            resolveVerticalSmoothScrollDurationMs(isHolding = true, dy = 360),
            resolveVerticalSmoothScrollDurationMs(isHolding = true, dy = -360)
        )

        assertEquals(0, resolveHorizontalSmoothScrollDurationMs(isHolding = false, dx = 0))
        assertEquals(0, resolveHorizontalSmoothScrollDurationMs(isHolding = true, dx = 0))
        assertEquals(
            HORIZONTAL_STEP_SCROLL_DURATION_MS,
            resolveHorizontalSmoothScrollDurationMs(isHolding = false, dx = 240)
        )
        assertEquals(
            resolveHorizontalSmoothScrollDurationMs(isHolding = false, dx = 240),
            resolveHorizontalSmoothScrollDurationMs(isHolding = false, dx = -240)
        )
        assertEquals(
            HORIZONTAL_HOLD_SCROLL_DURATION_MS,
            resolveHorizontalSmoothScrollDurationMs(isHolding = true, dx = 240)
        )
        assertEquals(
            resolveHorizontalSmoothScrollDurationMs(isHolding = true, dx = 240),
            resolveHorizontalSmoothScrollDurationMs(isHolding = true, dx = -240)
        )
    }

    @Test
    fun `vertical home grids configure symmetric extraLayoutSpace and defer Compose and lazy loads during hold`() {
        val root = listOf(java.io.File("src/main/java"), java.io.File("app/src/main/java")).first { it.isDirectory }
        val modernGrid = java.io.File(root, "com/nuvio/tv/ui/screens/home/ModernHomeVerticalGridView.kt").readText()
        val classicGrid = java.io.File(root, "com/nuvio/tv/ui/screens/home/ClassicHomeVerticalGridView.kt").readText()

        assertTrue(modernGrid.contains("setExtraLayoutSpace("))
        assertTrue(modernGrid.contains("setSmoothScrollByBehavior("))
        assertTrue(modernGrid.contains("setSmoothScrollSpeedFactor(VERTICAL_SMOOTH_SCROLL_SPEED_FACTOR)"))
        assertTrue(classicGrid.contains("setExtraLayoutSpace("))
        assertTrue(classicGrid.contains("setSmoothScrollByBehavior("))
        assertTrue(classicGrid.contains("setSmoothScrollSpeedFactor(VERTICAL_SMOOTH_SCROLL_SPEED_FACTOR)"))

        val modernHoldBody = modernGrid
            .substringAfter("fun onVerticalHoldRepeat(")
            .substringBefore("fun endVerticalHoldScroll(")
        assertFalse("Modern vertical hold must not trigger lazy catalog loads mid-hold", modernHoldBody.contains("onRequestLazyForRowIndex?.invoke"))
        assertFalse("Modern vertical hold must not spam Compose activeRow updates mid-hold", modernHoldBody.contains("onActiveRowTargetChanged?.invoke"))

        val classicHoldBody = classicGrid
            .substringAfter("fun onVerticalHoldRepeat(")
            .substringBefore("fun endVerticalHoldScroll(")
        assertFalse("Classic vertical hold must not spam Compose activeRow updates mid-hold", classicHoldBody.contains("onActiveRowSelected?.invoke"))
    }

    private fun nonEmptyRow(key: String): HeroCarouselRow =
        HeroCarouselRow(
            key = key,
            title = key,
            globalRowIndex = 0,
            items = StableList(
                listOf(
                    ModernCarouselItem(
                        key = "${key}_0",
                        title = key,
                        subtitle = null,
                        imageUrl = "https://example.test/poster.jpg",
                        heroPreview = HeroPreview(
                            title = key,
                            logo = null,
                            description = null,
                            contentTypeText = null,
                            yearText = null,
                            imdbText = null,
                            genres = StableList(emptyList()),
                            poster = null,
                            backdrop = null,
                            imageUrl = null
                        ),
                        payload = ModernPayload.Catalog(
                            focusKey = "${key}_0",
                            itemId = "${key}_id",
                            itemType = "movie",
                            addonBaseUrl = "",
                            trailerTitle = key,
                            trailerReleaseInfo = null,
                            trailerApiType = "movie"
                        )
                    )
                )
            )
        )

    private fun emptyRow(key: String): HeroCarouselRow =
        HeroCarouselRow(
            key = key,
            title = key,
            globalRowIndex = 0,
            items = StableList(emptyList())
        )
}
