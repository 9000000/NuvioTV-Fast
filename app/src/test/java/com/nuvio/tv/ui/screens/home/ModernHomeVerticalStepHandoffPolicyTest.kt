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
    fun `hold navigation protects focus on vertical grids and avoids repeat recomposition and deferred scroll starvation`() {
        val root = listOf(java.io.File("src/main/java"), java.io.File("app/src/main/java")).first { it.isDirectory }
        val modernV = java.io.File(root, "com/nuvio/tv/ui/screens/home/ModernHomeVerticalGridView.kt").readText()
        val classicV = java.io.File(root, "com/nuvio/tv/ui/screens/home/ClassicHomeVerticalGridView.kt").readText()
        val modernH = java.io.File(root, "com/nuvio/tv/ui/screens/home/ModernInteropHorizontalGridView.kt").readText()
        val classicH = java.io.File(root, "com/nuvio/tv/ui/leanback/container/InteropHorizontalGridView.kt").readText()

        // Bug #1: Vertical hold must claim self-focus (!isFocused, not !hasFocus()) and guard clearChildFocus
        assertTrue(modernV.contains("override fun clearChildFocus(child: View?)"))
        assertTrue(classicV.contains("override fun clearChildFocus(child: View?)"))
        val modernVHold = modernV.substringAfter("fun onVerticalHoldRepeat(").substringBefore("fun endVerticalHoldScroll(")
        val classicVHold = classicV.substringAfter("fun onVerticalHoldRepeat(").substringBefore("fun endVerticalHoldScroll(")
        assertTrue(modernVHold.contains("if (!isFocused)"))
        assertFalse(modernVHold.contains("if (!hasFocus())"))
        assertTrue(classicVHold.contains("if (!isFocused)"))
        assertFalse(classicVHold.contains("if (!hasFocus())"))

        // Bug #2: Horizontal grids must not spam onBackdropInteraction on every repeat key event
        assertTrue(modernH.contains("if (event.repeatCount == 0 || hasExpandedOrAnimating)"))
        assertTrue(classicH.contains("if (event.repeatCount == 0 || hasExpandedOrAnimating)"))

        // Bug #3: Deferred smooth selection must coalesce target without cancelling pending flush token
        assertTrue(modernH.contains("val hadPendingFlush = deferredSmoothTarget != RecyclerView.NO_POSITION"))
        assertTrue(classicH.contains("val hadPendingFlush = deferredSmoothTarget != RecyclerView.NO_POSITION"))
        assertTrue(modernH.contains("scheduleDeferredSmoothFlush("))
        assertTrue(classicH.contains("scheduleDeferredSmoothFlush("))

        // UP offscreen GridLinearSmoothScroller speed factor matches DOWN smoothScrollBy pace
        assertTrue(modernV.contains("setSmoothScrollSpeedFactor(VERTICAL_STEP_SMOOTH_SCROLL_SPEED_FACTOR)"))
        assertTrue(classicV.contains("setSmoothScrollSpeedFactor(VERTICAL_STEP_SMOOTH_SCROLL_SPEED_FACTOR)"))
        assertTrue(modernV.contains("setSmoothScrollSpeedFactor(VERTICAL_HOLD_SMOOTH_SCROLL_SPEED_FACTOR)"))
        assertTrue(classicV.contains("setSmoothScrollSpeedFactor(VERTICAL_HOLD_SMOOTH_SCROLL_SPEED_FACTOR)"))

        // Dataset re-layout on active row must never synchronously reset horizontal grid or orphan layout
        assertTrue(modernV.contains("shouldClaimRowFocusOnVerticalSelect("))
        assertTrue(modernV.contains("if (isInLayout || isComputingLayout)"))
        assertTrue(classicV.contains("if (isInLayout || isComputingLayout)"))
        assertTrue(modernH.contains("ensureAncestorLayoutPropagation()"))
        assertTrue(classicH.contains("ensureAncestorLayoutPropagation()"))
        assertFalse(modernH.contains("RightHoldDiag"))
        assertFalse(modernV.contains("RightHoldDiag"))
    }

    @Test
    fun `shouldClaimRowFocusOnVerticalSelect never interrupts already focused or scrolling horizontal row`() {
        // Active row already owns focus while loadMore / submitRows re-layouts the vertical grid -> DO NOT reset!
        assertFalse(
            shouldClaimRowFocusOnVerticalSelect(
                isPendingFocusRow = false,
                isExpectedActiveRow = true,
                verticalGridHasFocus = true,
                rowGridAlreadyHasFocus = true,
                rowGridHasPendingHorizontalNav = false
            )
        )
        assertFalse(
            shouldClaimRowFocusOnVerticalSelect(
                isPendingFocusRow = false,
                isExpectedActiveRow = true,
                verticalGridHasFocus = true,
                rowGridAlreadyHasFocus = false,
                rowGridHasPendingHorizontalNav = true
            )
        )
        // Genuine recovery when vertical grid holds focus on itself and row is idle/unfocused -> claim focus
        assertTrue(
            shouldClaimRowFocusOnVerticalSelect(
                isPendingFocusRow = false,
                isExpectedActiveRow = true,
                verticalGridHasFocus = true,
                rowGridAlreadyHasFocus = false,
                rowGridHasPendingHorizontalNav = false
            )
        )
        // Explicit pending vertical navigation target -> always claim focus
        assertTrue(
            shouldClaimRowFocusOnVerticalSelect(
                isPendingFocusRow = true,
                isExpectedActiveRow = false,
                verticalGridHasFocus = false,
                rowGridAlreadyHasFocus = true,
                rowGridHasPendingHorizontalNav = true
            )
        )
        // Unrelated row or vertical grid unfocused -> never claim
        assertFalse(
            shouldClaimRowFocusOnVerticalSelect(
                isPendingFocusRow = false,
                isExpectedActiveRow = false,
                verticalGridHasFocus = true,
                rowGridAlreadyHasFocus = false,
                rowGridHasPendingHorizontalNav = false
            )
        )
        assertFalse(
            shouldClaimRowFocusOnVerticalSelect(
                isPendingFocusRow = false,
                isExpectedActiveRow = true,
                verticalGridHasFocus = false,
                rowGridAlreadyHasFocus = false,
                rowGridHasPendingHorizontalNav = false
            )
        )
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
