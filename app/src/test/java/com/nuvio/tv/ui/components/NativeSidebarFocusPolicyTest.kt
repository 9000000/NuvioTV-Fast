package com.nuvio.tv.ui.components

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class NativeSidebarFocusPolicyTest {

    private val routes = listOf("home", "discover", "livetv", "search", "library", "calendar", "settings")

    @Test
    fun `resolveSidebarFocusTargetRoute prefers explicit valid target route`() {
        val resolved = resolveSidebarFocusTargetRoute(
            targetRoute = "library",
            selectedRoute = "home",
            availableRoutes = routes
        )

        assertEquals("library", resolved)
    }

    @Test
    fun `resolveSidebarFocusTargetRoute uses currently active route when target is null`() {
        val resolved = resolveSidebarFocusTargetRoute(
            targetRoute = null,
            selectedRoute = "settings",
            availableRoutes = routes
        )

        assertEquals("settings", resolved)
    }

    @Test
    fun `resolveSidebarFocusTargetRoute falls back to active route when explicit target is unavailable`() {
        val resolved = resolveSidebarFocusTargetRoute(
            targetRoute = "removed_route",
            selectedRoute = "search",
            availableRoutes = routes
        )

        assertEquals("search", resolved)
    }

    @Test
    fun `resolveSidebarFocusTargetRoute falls back to first item when selected route is null or removed`() {
        assertEquals(
            "home",
            resolveSidebarFocusTargetRoute(
                targetRoute = null,
                selectedRoute = null,
                availableRoutes = routes
            )
        )
        assertEquals(
            "home",
            resolveSidebarFocusTargetRoute(
                targetRoute = null,
                selectedRoute = "calendar",
                availableRoutes = listOf("home", "search", "library", "settings")
            )
        )
    }

    @Test
    fun `resolveSidebarFocusTargetRoute returns null when no drawer items exist`() {
        assertNull(
            resolveSidebarFocusTargetRoute(
                targetRoute = "home",
                selectedRoute = "home",
                availableRoutes = emptyList()
            )
        )
    }

    @Test
    fun `shouldDirectSidebarEntryFocusToActiveItem redirects only on external entry while open`() {
        assertTrue(shouldDirectSidebarEntryFocusToActiveItem(isClosing = false, hasFocus = false))
        assertFalse(shouldDirectSidebarEntryFocusToActiveItem(isClosing = false, hasFocus = true))
        assertFalse(shouldDirectSidebarEntryFocusToActiveItem(isClosing = true, hasFocus = false))
        assertFalse(shouldDirectSidebarEntryFocusToActiveItem(isClosing = true, hasFocus = true))
    }
}
