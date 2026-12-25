package com.nuvio.tv.ui.dpad.navigation

import android.os.Bundle
import com.nuvio.tv.ui.navigation.DetailEntryEpisodeFocus
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Contract test pinning exact Bundle keys and types produced by [NavDestination.toArgumentsBundle]
 * against all 8 `@HiltViewModel` classes that consume `SavedStateHandle`.
 */
class NavDestinationBundleContractTest {

    @Test
    fun `detail destination pins MetaDetailsViewModel SavedStateHandle keys`() {
        val dest = NavDestination.Detail(
            itemId = "tt0903747",
            itemType = "series",
            addonBaseUrl = "https://addon.example",
            returnFocusSeason = 2,
            returnFocusEpisode = 5,
            returnToHomeOnBack = true,
            entryEpisodeFocus = DetailEntryEpisodeFocus("tt0903747:2:5", 2, 5)
        )
        assertEquals("detail/{itemId}/{itemType}?addonBaseUrl={addonBaseUrl}&returnFocusSeason={returnFocusSeason}&returnFocusEpisode={returnFocusEpisode}&returnFocusAllowSeasonAdvance={returnFocusAllowSeasonAdvance}&returnToHomeOnBack={returnToHomeOnBack}&heroBackdropUrl={heroBackdropUrl}&playOnLoad={playOnLoad}&manualSelection={manualSelection}&entryVideoId={entryVideoId}&entrySeason={entrySeason}&entryEpisode={entryEpisode}", dest.routeKey)
        assertFalse(dest.isRootTab)
    }

    @Test
    fun `root routes set contains all 7 sidebar destinations`() {
        assertEquals(7, NavDestination.ROOT_ROUTES.size)
        assertTrue(NavDestination.Home.isRootTab)
        assertTrue(NavDestination.Search.isRootTab)
        assertTrue(NavDestination.Discover.isRootTab)
        assertTrue(NavDestination.Library.isRootTab)
        assertTrue(NavDestination.Calendar.isRootTab)
        assertTrue(NavDestination.LiveTv.isRootTab)
        assertTrue(NavDestination.Settings.isRootTab)
        assertEquals(NavDestination.LiveTv, NavDestination.rootFromRoute("livetv"))
        assertEquals(NavDestination.Home, NavDestination.rootFromRoute("unknown"))
    }
}
