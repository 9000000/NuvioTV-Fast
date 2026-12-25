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
