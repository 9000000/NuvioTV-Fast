package com.nuvio.tv.ui.screens.home

import androidx.recyclerview.widget.RecyclerView
import com.nuvio.tv.ui.leanback.adapter.LeanbackUniversalAdapter
import com.nuvio.tv.ui.leanback.container.InteropHorizontalGridView
import com.nuvio.tv.ui.leanback.core.HorizontalHoldGlideMath
import com.nuvio.tv.ui.leanback.model.LeanbackCardItem
import io.mockk.every
import io.mockk.mockk
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs

class HorizontalHoldGlideControllerTest {

    @Test
    fun `computeGlideStepPx accumulates sub-pixel remainders accurately at 60Hz and 120Hz`() {
        val velocity = HorizontalHoldGlideMath.computeVelocityPxPerSec(cardStepPx = 260, msPerCardStep = 130f)
        assertEquals(2000f, velocity, 0.01f)

        // 60Hz: 60 frames over 1.0s should travel exact 2000px (+/- 1px remainder)
        var remainder60 = 0f
        var total60 = 0
        repeat(60) {
            val res = HorizontalHoldGlideMath.computeGlideStepPx(
                dtSec = 1f / 60f,
                velocityPxPerSec = velocity,
                scrollDxSign = 1,
                remainderPx = remainder60
            )
            total60 += res.stepPx
            remainder60 = res.newRemainder
        }
        assertTrue("Expected ~2000px at 60Hz, got $total60", abs(total60 - 2000) <= 1)

        // 120Hz reverse direction: 120 frames over 1.0s should travel exact -2000px (+/- 1px)
        var remainder120 = 0f
        var total120 = 0
        repeat(120) {
            val res = HorizontalHoldGlideMath.computeGlideStepPx(
                dtSec = 1f / 120f,
                velocityPxPerSec = velocity,
                scrollDxSign = -1,
                remainderPx = remainder120
            )
            total120 += res.stepPx
            remainder120 = res.newRemainder
        }
        assertTrue("Expected ~-2000px at 120Hz, got $total120", abs(total120 + 2000) <= 1)
    }

    @Test
    fun `computeGlideStepPx clamps oversized frame delta to MAX_FRAME_DT_SEC`() {
        val velocity = 2000f
        val res = HorizontalHoldGlideMath.computeGlideStepPx(
            dtSec = 0.500f,
            velocityPxPerSec = velocity,
            scrollDxSign = 1,
            remainderPx = 0f
        )
        val expectedMax = (velocity * HorizontalHoldGlideMath.MAX_FRAME_DT_SEC).toInt()
        assertEquals(expectedMax, res.stepPx)
    }

    @Test
    fun `resolveMomentumLandingIndex applies 35 percent forward bias symmetrically in forward and backward directions`() {
        val step = 200

        // Moving forward (+1): card 4 is 34% past keyline (-68px) -> lands on card 4
        val forwardJustUnder = listOf(
            HorizontalHoldGlideMath.VisibleCardSlot(adapterPosition = 4, leadingOffsetPx = -68, widthPx = 180),
            HorizontalHoldGlideMath.VisibleCardSlot(adapterPosition = 5, leadingOffsetPx = 132, widthPx = 180)
        )
        assertEquals(
            4,
            HorizontalHoldGlideMath.resolveMomentumLandingIndex(
                slots = forwardJustUnder,
                cardStepPx = step,
                indexDirection = 1,
                totalCount = 20,
                fallbackIndex = 4
            )
        )

        // Moving forward (+1): card 4 is 36% past keyline (-72px) -> carries forward onto card 5
        val forwardPastThreshold = listOf(
            HorizontalHoldGlideMath.VisibleCardSlot(adapterPosition = 4, leadingOffsetPx = -72, widthPx = 180),
            HorizontalHoldGlideMath.VisibleCardSlot(adapterPosition = 5, leadingOffsetPx = 128, widthPx = 180)
        )
        assertEquals(
            5,
            HorizontalHoldGlideMath.resolveMomentumLandingIndex(
                slots = forwardPastThreshold,
                cardStepPx = step,
                indexDirection = 1,
                totalCount = 20,
                fallbackIndex = 4
            )
        )

        // Moving backward (-1): card 5 moved +68px (34% away) -> lands on card 5
        val backwardJustUnder = listOf(
            HorizontalHoldGlideMath.VisibleCardSlot(adapterPosition = 4, leadingOffsetPx = -132, widthPx = 180),
            HorizontalHoldGlideMath.VisibleCardSlot(adapterPosition = 5, leadingOffsetPx = 68, widthPx = 180)
        )
        assertEquals(
            5,
            HorizontalHoldGlideMath.resolveMomentumLandingIndex(
                slots = backwardJustUnder,
                cardStepPx = step,
                indexDirection = -1,
                totalCount = 20,
                fallbackIndex = 5
            )
        )

        // Moving backward (-1): card 5 moved +72px (36% away, card 4 is 36% revealed) -> carries onto card 4
        val backwardPastThreshold = listOf(
            HorizontalHoldGlideMath.VisibleCardSlot(adapterPosition = 4, leadingOffsetPx = -128, widthPx = 180),
            HorizontalHoldGlideMath.VisibleCardSlot(adapterPosition = 5, leadingOffsetPx = 72, widthPx = 180)
        )
        assertEquals(
            4,
            HorizontalHoldGlideMath.resolveMomentumLandingIndex(
                slots = backwardPastThreshold,
                cardStepPx = step,
                indexDirection = -1,
                totalCount = 20,
                fallbackIndex = 5
            )
        )
    }

    @Test
    fun `computeLeadingOffsetPx and computeRemainingKeylineScrollDx handle LTR and RTL accurately`() {
        // LTR: keyline = paddingLeft = 52
        assertEquals(
            0,
            HorizontalHoldGlideMath.computeLeadingOffsetPx(
                childLeft = 52, childRight = 252, parentWidth = 1000, paddingLeft = 52, paddingRight = 52, isRtl = false
            )
        )
        assertEquals(
            60,
            HorizontalHoldGlideMath.computeRemainingKeylineScrollDx(
                childLeft = 112, childRight = 312, parentWidth = 1000, paddingLeft = 52, paddingRight = 52, isRtl = false
            )
        )

        // RTL: keyline = parentWidth - paddingRight = 948
        assertEquals(
            0,
            HorizontalHoldGlideMath.computeLeadingOffsetPx(
                childLeft = 748, childRight = 948, parentWidth = 1000, paddingLeft = 52, paddingRight = 52, isRtl = true
            )
        )
        // RTL: childRight = 888 (60px left of keyline 948 -> ahead toward higher index)
        assertEquals(
            60,
            HorizontalHoldGlideMath.computeLeadingOffsetPx(
                childLeft = 688, childRight = 888, parentWidth = 1000, paddingLeft = 52, paddingRight = 52, isRtl = true
            )
        )
        // RTL: to shift childRight 888 -> 948 (+60px right), scrollBy(dx = -60, 0) since offsetChildrenPrimary(-dx)
        assertEquals(
            -60,
            HorizontalHoldGlideMath.computeRemainingKeylineScrollDx(
                childLeft = 688, childRight = 888, parentWidth = 1000, paddingLeft = 52, paddingRight = 52, isRtl = true
            )
        )
    }

    @Test
    fun `isHomePosterWarmupIdle pauses warmup during any horizontal scrolling or hold state`() {
        assertTrue(
            isHomePosterWarmupIdle(
                verticalScrolling = false,
                viewportScrolling = false,
                verticalGlideActive = false,
                holdScrolling = false,
                horizontalHoldScrolling = false,
                viewportHorizontalScrolling = false,
                globalScrollSignal = false
            )
        )
        assertFalse(
            isHomePosterWarmupIdle(
                verticalScrolling = false,
                viewportScrolling = false,
                verticalGlideActive = false,
                holdScrolling = false,
                horizontalHoldScrolling = true,
                viewportHorizontalScrolling = false,
                globalScrollSignal = false
            )
        )
        assertFalse(
            isHomePosterWarmupIdle(
                verticalScrolling = false,
                viewportScrolling = false,
                verticalGlideActive = false,
                holdScrolling = false,
                horizontalHoldScrolling = false,
                viewportHorizontalScrolling = true,
                globalScrollSignal = false
            )
        )
        assertFalse(
            isHomePosterWarmupIdle(
                verticalScrolling = false,
                viewportScrolling = false,
                verticalGlideActive = false,
                holdScrolling = false,
                horizontalHoldScrolling = false,
                viewportHorizontalScrolling = false,
                globalScrollSignal = true
            )
        )
    }

    @Test
    fun `modern and universal adapters defer submitItems during horizontal hold even when scrollState is IDLE`() {
        val modernItemsInitial = listOf(modernItem("m0"), modernItem("m1"))
        val modernItemsLoaded = listOf(modernItem("m0"), modernItem("m1"), modernItem("m2"), modernItem("m3"))
        val focusedModern = mutableListOf<Pair<Int, String>>()

        val modernGrid = mockk<ModernInteropHorizontalGridView>(relaxed = true)
        every { modernGrid.isAttachedToWindow } returns true
        every { modernGrid.isComputingLayout } returns false
        every { modernGrid.isInLayout } returns false
        every { modernGrid.scrollState } returns RecyclerView.SCROLL_STATE_IDLE
        every { modernGrid.isHoldingHorizontalKey } returns false
        every { modernGrid.childCount } returns 0

        val modernAdapter = LeanbackRowAdapter(
            cardWidthPx = 200,
            cardHeightPx = 300,
            cornerRadiusPx = 12f,
            showLabels = true,
            animationsEnabled = { true },
            onItemFocused = { pos, item -> focusedModern += pos to item.key },
            onItemClick = {},
            onItemLongClick = {},
            onLoadMore = {}
        ).withTestObservable().apply {
            attachedRecyclerView = modernGrid
            submitItems(modernItemsInitial)
        }
        assertEquals(2, modernAdapter.itemCount)

        // While VSync glide is active, scrollState stays IDLE but isHoldingHorizontalKey is true -> must defer
        every { modernGrid.isHoldingHorizontalKey } returns true
        modernAdapter.submitItems(modernItemsLoaded)
        assertEquals(2, modernAdapter.itemCount)

        // Record landing position and flush on settle
        every { modernGrid.isHoldingHorizontalKey } returns false
        modernAdapter.recordPendingFocusedPosition(1)
        modernAdapter.onScrollSettled()
        assertEquals(4, modernAdapter.itemCount)
        assertEquals(listOf(1 to "m1"), focusedModern)

        // Same contract for LeanbackUniversalAdapter (Classic Home)
        val classicItemsInitial = listOf(posterItem("p0"), posterItem("p1"))
        val classicItemsLoaded = listOf(posterItem("p0"), posterItem("p1"), posterItem("p2"))
        val focusedClassic = mutableListOf<Pair<Int, String>>()

        val classicGrid = mockk<InteropHorizontalGridView>(relaxed = true)
        every { classicGrid.isAttachedToWindow } returns true
        every { classicGrid.isComputingLayout } returns false
        every { classicGrid.isInLayout } returns false
        every { classicGrid.scrollState } returns RecyclerView.SCROLL_STATE_IDLE
        every { classicGrid.isHoldingHorizontalKey } returns false
        every { classicGrid.childCount } returns 0

        val classicAdapter = LeanbackUniversalAdapter(
            cardWidthPx = 200,
            cardHeightPx = 300,
            cornerRadiusPx = 12f,
            showLabels = true,
            animationsEnabled = { true },
            onItemFocused = { pos, item -> focusedClassic += pos to item.key },
            onItemClick = {},
            onItemLongClick = {},
            onLoadMore = {}
        ).withTestObservable().apply {
            attachedRecyclerView = classicGrid
            submitItems(classicItemsInitial)
        }
        assertEquals(2, classicAdapter.itemCount)

        every { classicGrid.isHoldingHorizontalKey } returns true
        classicAdapter.submitItems(classicItemsLoaded)
        assertEquals(2, classicAdapter.itemCount)

        every { classicGrid.isHoldingHorizontalKey } returns false
        classicAdapter.recordPendingFocusedPosition(1)
        classicAdapter.onScrollSettled()
        assertEquals(3, classicAdapter.itemCount)
        assertEquals(listOf(1 to "p1"), focusedClassic)
    }

    @Test
    fun `modern and classic home horizontal hold wiring meets smoothness contracts`() {
        val root = listOf(java.io.File("src/main/java"), java.io.File("app/src/main/java")).first { it.isDirectory }
        val modernGrid = java.io.File(root, "com/nuvio/tv/ui/screens/home/ModernInteropHorizontalGridView.kt").readText()
        val modernAdapter = java.io.File(root, "com/nuvio/tv/ui/screens/home/LeanbackModernRowAdapter.kt").readText()
        val classicGrid = java.io.File(root, "com/nuvio/tv/ui/leanback/container/InteropHorizontalGridView.kt").readText()
        val classicHolder = java.io.File(root, "com/nuvio/tv/ui/leanback/holder/LeanbackPosterViewHolder.kt").readText()
        val modernContent = java.io.File(root, "com/nuvio/tv/ui/screens/home/ModernHomeContent.kt").readText()
        val classicContent = java.io.File(root, "com/nuvio/tv/ui/screens/home/ClassicHomeContent.kt").readText()

        assertTrue(modernGrid.contains("HorizontalHoldGlideController("))
        assertTrue(modernGrid.contains("setSmoothScrollSpeedFactor(HorizontalHoldGlideMath.HORIZONTAL_STEP_SMOOTH_SCROLL_SPEED_FACTOR)"))
        assertTrue(modernGrid.contains("descendantFocusability = ViewGroup.FOCUS_BLOCK_DESCENDANTS"))
        assertTrue(classicGrid.contains("HorizontalHoldGlideController("))
        assertTrue(classicGrid.contains("setSmoothScrollSpeedFactor(HorizontalHoldGlideMath.HORIZONTAL_STEP_SMOOTH_SCROLL_SPEED_FACTOR)"))
        assertTrue(classicGrid.contains("updateGlidingHighlightForKeyline()"))

        // Regression guards from Mi Box 4 hardware benchmark:
        // 1. clearChildFocus must guard active glide BEFORE trying targetVh.itemView.requestFocus()
        val modernClearChildFocus = modernGrid.substringAfter("override fun clearChildFocus(child: View?)")
            .substringBefore("super.clearChildFocus(child)")
        assertTrue(
            modernClearChildFocus.indexOf("horizontalGlideController.isGliding") in
                0 until modernClearChildFocus.indexOf("targetVh.itemView.requestFocus()")
        )
        val classicClearChildFocus = classicGrid.substringAfter("override fun clearChildFocus(child: View?)")
            .substringBefore("super.clearChildFocus(child)")
        assertTrue(
            classicClearChildFocus.indexOf("horizontalGlideController.isGliding") in
                0 until classicClearChildFocus.indexOf("targetVh.itemView.requestFocus()")
        )
        // 2. Do not invoke onLoadMore mid-glide (causes 60ms+ Compose recomposition spikes)
        val modernGlideFrame = modernGrid.substringAfter("private fun handleHorizontalGlideFrame(")
            .substringBefore("private fun finishHorizontalHoldGlide(")
        assertFalse(modernGlideFrame.contains("onLoadMore"))
        // 3. Lazy-inflate expanded card overlay views & avoid gridView.requestLayout() during bind()
        assertTrue(modernAdapter.contains("private fun ensureExpandedMediaViews()"))
        assertTrue(modernAdapter.contains("applyWidthPx(desiredWidthPx, cardHeightPx, fromBind = true)"))
        // 4. Prevent backward snap-back & view-recycling starvation during long horizontal holds:
        //    keep GridLayoutManager.mFocusPosition synced with setScrollEnabled(false), defer requestLayout/onLayout
        //    while gliding, and avoid cardContainer.background = null requestLayout() storms on async image finish.
        assertTrue(modernGrid.contains("setScrollEnabled(false)"))
        assertTrue(modernGrid.contains("syncLeanbackFocusPositionDuringGlide()"))
        assertTrue(modernGrid.contains("restoreScrollEnabledSilently()"))
        assertTrue(classicGrid.contains("setScrollEnabled(false)"))
        assertTrue(classicGrid.contains("syncLeanbackFocusPositionDuringGlide()"))
        assertTrue(classicGrid.contains("restoreScrollEnabledSilently()"))
        assertTrue(modernAdapter.contains("hidePlaceholderBackground()"))
        assertFalse(modernAdapter.contains("cardContainer.background = null"))
        assertTrue(classicHolder.contains("hidePlaceholderBackground()"))
        assertFalse(classicHolder.contains("cardContainer.background = null"))
        // 5. requestLayout/onLayout must read primitive isHorizontalGliding (safe during super(context) init)
        val modernRequestLayout = modernGrid.substringAfter("override fun requestLayout()").substringBefore("override fun onLayout(")
        assertTrue(modernRequestLayout.contains("isHorizontalGliding"))
        assertFalse(modernRequestLayout.contains("horizontalGlideController"))
        val classicRequestLayout = classicGrid.substringAfter("override fun requestLayout()").substringBefore("override fun onLayout(")
        assertTrue(classicRequestLayout.contains("isHorizontalGliding"))
        assertFalse(classicRequestLayout.contains("horizontalGlideController"))

        // Classic poster cards suppress Coil setImageDrawable requestLayout() and avoid View.GONE overlays
        assertTrue(classicHolder.contains("FixedSizePosterImageView(context)"))
        assertTrue(classicHolder.contains("private fun View.setOverlayVisible("))

        // Both Home layouts gate settle/expand/trailer effects on horizontal hold
        assertTrue(modernContent.contains("val isHorizontalHoldScrolling = remember { mutableStateOf(false) }"))
        assertTrue(modernContent.contains("LaunchedEffect(currentHeroFocusKey, isHorizontalHoldScrolling.value)"))
        assertTrue(classicContent.contains("val isHorizontalHoldScrolling = remember { mutableStateOf(false) }"))
        assertTrue(classicContent.contains("updatesPausedProvider = { isVerticalScrollingState.value || isHorizontalHoldScrolling.value }"))
    }

    private fun <T : RecyclerView.Adapter<*>> T.withTestObservable(): T = apply {
        val observableField = RecyclerView.Adapter::class.java.getDeclaredField("mObservable").apply {
            isAccessible = true
        }
        val observable = observableField.get(this)
        val observersField = android.database.Observable::class.java.getDeclaredField("mObservers").apply {
            isAccessible = true
        }
        if (observersField.get(observable) == null) {
            observersField.set(observable, ArrayList<Any>())
        }
    }

    private fun modernItem(key: String): ModernCarouselItem = ModernCarouselItem(
        key = key,
        title = key,
        subtitle = null,
        imageUrl = null,
        heroPreview = HeroPreview(
            title = key,
            logo = null,
            description = null,
            contentTypeText = null,
            yearText = null,
            imdbText = null,
            genres = com.nuvio.tv.ui.util.StableList(emptyList()),
            poster = null,
            backdrop = null,
            imageUrl = null
        ),
        payload = ModernPayload.Catalog(
            itemId = key,
            itemType = "movie",
            addonBaseUrl = "",
            focusKey = "row::$key",
            trailerTitle = key,
            trailerReleaseInfo = null,
            trailerApiType = "movie"
        )
    )

    private fun posterItem(key: String): LeanbackCardItem.Poster = LeanbackCardItem.Poster(
        key = key,
        title = key,
        imageUrl = null
    )
}
