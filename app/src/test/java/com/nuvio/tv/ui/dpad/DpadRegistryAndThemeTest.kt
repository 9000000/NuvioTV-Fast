package com.nuvio.tv.ui.dpad

import com.nuvio.tv.domain.model.AppTheme
import com.nuvio.tv.domain.model.CustomThemeColors
import com.nuvio.tv.ui.dpad.navigation.DpadFragmentRegistry
import com.nuvio.tv.ui.dpad.navigation.DpadScreenRegistryInitializer
import com.nuvio.tv.ui.dpad.navigation.NavDestination
import com.nuvio.tv.ui.dpad.navigation.PlaceholderNativeFragment
import com.nuvio.tv.ui.dpad.theme.NuvioNativePalettes
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class DpadRegistryAndThemeTest {

    @Test
    fun allCoreDestinationsAreRegisteredAsNativeFragments() {
        DpadScreenRegistryInitializer.ensureInitialized()
        val destinations = listOf(
            NavDestination.Home,
            NavDestination.Search,
            NavDestination.Discover,
            NavDestination.Library,
            NavDestination.Calendar,
            NavDestination.LiveTv,
            NavDestination.Settings,
            NavDestination.Detail(itemId = "tt0944947", itemType = "series"),
            NavDestination.Stream(videoId = "tt0944947:1:1", contentType = "series", title = "GoT"),
            NavDestination.Player(streamUrl = "https://example.com/v.mp4", title = "Demo"),
            NavDestination.CatalogSeeAll(catalogId = "top", addonId = "cinemeta", type = "movie"),
            NavDestination.FolderDetail(collectionId = "c1", folderId = "f1"),
            NavDestination.CastDetail(personId = 42, personName = "Actor"),
            NavDestination.TmdbEntityBrowse(entityKind = "network", entityId = 213, entityName = "Netflix", sourceType = "series"),
            NavDestination.LiveTvSettings,
            NavDestination.TorrServerSettings,
            NavDestination.Trakt,
            NavDestination.Simkl,
            NavDestination.Tracking,
            NavDestination.TmdbSettings,
            NavDestination.ThemeSettings,
            NavDestination.PlaybackSettings,
            NavDestination.LayoutSettings,
            NavDestination.AddonManager,
            NavDestination.CatalogOrder,
            NavDestination.Plugins,
            NavDestination.Collections,
            NavDestination.WatchParty(),
            NavDestination.ExperienceModeSelection,
            NavDestination.LayoutSelection,
            NavDestination.ProfileSelection,
            NavDestination.Account,
            NavDestination.AuthSignIn,
            NavDestination.AuthQrSignIn,
            NavDestination.SyncCodeGenerate,
            NavDestination.SyncCodeClaim
        )
        for (dest in destinations) {
            val frag = DpadFragmentRegistry.createFragment(dest)
            assertFalse(
                "Destination ${dest.routeKey} fell back to PlaceholderNativeFragment",
                frag is PlaceholderNativeFragment
            )
        }
    }

    @Test
    fun everyAppThemeResolvesValidNonZeroNativePalette() {
        for (theme in AppTheme.values()) {
            val palette = NuvioNativePalettes.forTheme(theme, CustomThemeColors.Default)
            assertNotNull(palette)
            assertNotEquals(0, palette.secondary)
            assertNotEquals(0, palette.background)
            assertNotEquals(0, palette.focusRing)
            assertTrue(palette.accentGradient.isNotEmpty())
        }
    }
}
