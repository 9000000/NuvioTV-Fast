package com.nuvio.tv.ui.screens.home

import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ModernHeroBackdropSettleTest {

    private data class FakeModel(val url: String)

    @Test
    fun `settle delay is 550ms on Modern Home`() {
        assertEquals(550L, MODERN_HERO_FOCUS_SETTLE_DELAY_MS)
    }

    @Test
    fun `isHeroFocusSettling is false on cold start, placeholder replacement, and when returning to active item`() {
        assertFalse(isHeroFocusSettling(activeKey = "row1:tt1", settledKey = null))
        assertFalse(isHeroFocusSettling(activeKey = "row1:tt1", settledKey = "row1:__placeholder_0"))
        assertFalse(isHeroFocusSettling(activeKey = null, settledKey = "row1:tt1"))
        assertFalse(isHeroFocusSettling(activeKey = "row1:tt1", settledKey = "row1:tt1"))
    }

    @Test
    fun `isHeroFocusSettling is synchronously true when moving to a new poster`() {
        assertTrue(isHeroFocusSettling(activeKey = "row1:tt2", settledKey = "row1:tt1"))
        assertTrue(isHeroFocusSettling(activeKey = "row2:tt5", settledKey = "row1:tt1"))
    }

    @Test
    fun `applyTransition waits for hidden slot decode before crossfading`() = runBlocking {
        val modelA = FakeModel("https://img/a.jpg")
        val modelB = FakeModel("https://img/b.jpg")
        val controller = HeroBackdropSlotController(initialModel = modelA)
        controller.onSuccess(0, modelA)

        val events = mutableListOf<String>()
        var blend = 0f

        controller.applyTransition(
            newModel = modelB,
            currentBlend = { blend },
            isTrailerOverlayVisible = { false },
            snapBlend = {
                events += "snap:$it"
                blend = it
            },
            animateBlend = {
                events += "animate:$it"
                blend = it
            },
            awaitTargetReady = {
                events += "await"
                controller.onSuccess(1, modelB)
                true
            }
        )

        assertEquals(listOf("await", "animate:1.0"), events)
        assertEquals(1f, blend, 0f)
    }

    @Test
    fun `applyTransition aborts crossfade when incoming backdrop fails to load`() = runBlocking {
        val modelA = FakeModel("https://img/a.jpg")
        val modelB = FakeModel("https://img/b.jpg")
        val controller = HeroBackdropSlotController(initialModel = modelA)
        controller.onSuccess(0, modelA)

        val events = mutableListOf<String>()
        var blend = 0f

        controller.applyTransition(
            newModel = modelB,
            currentBlend = { blend },
            isTrailerOverlayVisible = { false },
            snapBlend = {
                events += "snap:$it"
                blend = it
            },
            animateBlend = {
                events += "animate:$it"
                blend = it
            },
            awaitTargetReady = {
                events += "await"
                controller.onError(1, modelB)
                false
            }
        )

        assertEquals(listOf("await"), events)
        assertEquals("Old loaded backdrop must stay fully visible on load error", 0f, blend, 0f)
    }
}
