package com.nuvio.tv.ui.dpad.navigation

import com.nuvio.tv.ui.dpad.screens.account.DpadAccountFragment
import com.nuvio.tv.ui.dpad.screens.account.DpadAuthQrSignInFragment
import com.nuvio.tv.ui.dpad.screens.account.DpadAuthSignInFragment
import com.nuvio.tv.ui.dpad.screens.account.DpadSyncCodeFragment
import com.nuvio.tv.ui.dpad.screens.addon.DpadAddonManagerFragment
import com.nuvio.tv.ui.dpad.screens.addon.DpadCatalogOrderFragment
import com.nuvio.tv.ui.dpad.screens.addon.DpadCollectionManagementFragment
import com.nuvio.tv.ui.dpad.screens.addon.DpadPartyFragment
import com.nuvio.tv.ui.dpad.screens.addon.DpadPluginFragment
import com.nuvio.tv.ui.dpad.screens.browse.DpadCastDetailFragment
import com.nuvio.tv.ui.dpad.screens.browse.DpadCatalogSeeAllFragment
import com.nuvio.tv.ui.dpad.screens.browse.DpadFolderDetailFragment
import com.nuvio.tv.ui.dpad.screens.browse.DpadTmdbEntityBrowseFragment
import com.nuvio.tv.ui.dpad.screens.calendar.DpadCalendarFragment
import com.nuvio.tv.ui.dpad.screens.detail.DpadMetaDetailsFragment
import com.nuvio.tv.ui.dpad.screens.home.DpadHomeFragment
import com.nuvio.tv.ui.dpad.screens.library.DpadLibraryFragment
import com.nuvio.tv.ui.dpad.screens.livetv.DpadLiveTvGuideFragment
import com.nuvio.tv.ui.dpad.screens.onboarding.DpadEssentialAddonSetupFragment
import com.nuvio.tv.ui.dpad.screens.onboarding.DpadExperienceModeFragment
import com.nuvio.tv.ui.dpad.screens.onboarding.DpadLayoutSelectionFragment
import com.nuvio.tv.ui.dpad.screens.onboarding.DpadProfileSelectionFragment
import com.nuvio.tv.ui.dpad.screens.player.DpadPlayerFragment
import com.nuvio.tv.ui.dpad.screens.stream.DpadStreamFragment
import com.nuvio.tv.ui.dpad.screens.search.DpadDiscoverFragment
import com.nuvio.tv.ui.dpad.screens.search.DpadSearchFragment
import com.nuvio.tv.ui.dpad.screens.settings.DpadLiveTvSettingsFragment
import com.nuvio.tv.ui.dpad.screens.settings.DpadSettingsFragment
import com.nuvio.tv.ui.dpad.screens.settings.DpadSimklFragment
import com.nuvio.tv.ui.dpad.screens.settings.DpadTorrServerSettingsFragment
import com.nuvio.tv.ui.dpad.screens.settings.DpadTraktFragment
import com.nuvio.tv.ui.navigation.Screen

/**
 * Registers ALL 38+ application destinations in [DpadFragmentRegistry] as 100% pure Android View
 * + [com.rubensousa.dpadrecyclerview.DpadRecyclerView] Fragments (zero Compose fallback).
 */
object DpadScreenRegistryInitializer {

    @Volatile
    private var initialized: Boolean = false

    fun ensureInitialized() {
        if (initialized) return
        synchronized(this) {
            if (initialized) return
            // Root tabs (7)
            DpadFragmentRegistry.register(Screen.Home.route) { DpadHomeFragment() }
            DpadFragmentRegistry.register(Screen.Search.route) { DpadSearchFragment() }
            DpadFragmentRegistry.register(Screen.Discover.route) { DpadDiscoverFragment() }
            DpadFragmentRegistry.register(Screen.Library.route) { DpadLibraryFragment() }
            DpadFragmentRegistry.register(Screen.Calendar.route) { DpadCalendarFragment() }
            DpadFragmentRegistry.register(Screen.LiveTv.route) { DpadLiveTvGuideFragment() }
            DpadFragmentRegistry.register(Screen.Settings.route) { DpadSettingsFragment() }

            // Media Details, Browse, Stream & Player
            DpadFragmentRegistry.register(Screen.Detail.route) { DpadMetaDetailsFragment() }
            DpadFragmentRegistry.register(Screen.Stream.route) { DpadStreamFragment() }
            DpadFragmentRegistry.register(Screen.Player.route) { DpadPlayerFragment() }
            DpadFragmentRegistry.register(Screen.CatalogSeeAll.route) { DpadCatalogSeeAllFragment() }
            DpadFragmentRegistry.register(Screen.FolderDetail.route) { DpadFolderDetailFragment() }
            DpadFragmentRegistry.register(Screen.CastDetail.route) { DpadCastDetailFragment() }
            DpadFragmentRegistry.register(Screen.TmdbEntityBrowse.route) { DpadTmdbEntityBrowseFragment() }

            // Settings sub-routes
            DpadFragmentRegistry.register(Screen.LiveTvSettings.route) { DpadLiveTvSettingsFragment() }
            DpadFragmentRegistry.register(Screen.TorrServerSettings.route) { DpadTorrServerSettingsFragment() }
            DpadFragmentRegistry.register(NavDestination.Trakt.routeKey) { DpadTraktFragment() }
            DpadFragmentRegistry.register(NavDestination.Simkl.routeKey) { DpadSimklFragment() }
            DpadFragmentRegistry.register(Screen.Tracking.route) { DpadSettingsFragment.newInstance(DpadSettingsFragment.Category.TRACKING) }
            DpadFragmentRegistry.register(Screen.TmdbSettings.route) { DpadSettingsFragment.newInstance(DpadSettingsFragment.Category.INTEGRATIONS) }
            DpadFragmentRegistry.register(Screen.ThemeSettings.route) { DpadSettingsFragment.newInstance(DpadSettingsFragment.Category.APPEARANCE) }
            DpadFragmentRegistry.register(Screen.PlaybackSettings.route) { DpadSettingsFragment.newInstance(DpadSettingsFragment.Category.PLAYBACK) }
            DpadFragmentRegistry.register(Screen.LayoutSettings.route) { DpadSettingsFragment.newInstance(DpadSettingsFragment.Category.LAYOUT) }
            DpadFragmentRegistry.register(Screen.SearchSettings.route) { DpadSettingsFragment.newInstance(DpadSettingsFragment.Category.EXTENSIONS) }
            DpadFragmentRegistry.register(Screen.About.route) { DpadSettingsFragment.newInstance(DpadSettingsFragment.Category.ABOUT) }
            DpadFragmentRegistry.register(Screen.SupportersContributors.route) { DpadSettingsFragment.newInstance(DpadSettingsFragment.Category.ABOUT) }
            DpadFragmentRegistry.register(Screen.LicensesAttributions.route) { DpadSettingsFragment.newInstance(DpadSettingsFragment.Category.ABOUT) }

            // Addons, Plugins, Collections, Party
            DpadFragmentRegistry.register(Screen.AddonManager.route) { DpadAddonManagerFragment() }
            DpadFragmentRegistry.register(Screen.CatalogOrder.route) { DpadCatalogOrderFragment() }
            DpadFragmentRegistry.register(Screen.Plugins.route) { DpadPluginFragment() }
            DpadFragmentRegistry.register(Screen.Collections.route) { DpadCollectionManagementFragment() }
            DpadFragmentRegistry.register(Screen.CollectionEditor.route) { DpadCollectionManagementFragment() }
            DpadFragmentRegistry.register(Screen.WatchParty.route) { DpadPartyFragment() }

            // Onboarding, Auth, Sync & Profiles
            DpadFragmentRegistry.register(Screen.ExperienceModeSelection.route) { DpadExperienceModeFragment() }
            DpadFragmentRegistry.register(Screen.LayoutSelection.route) { DpadLayoutSelectionFragment() }
            DpadFragmentRegistry.register(Screen.ProfileSelection.route) { DpadProfileSelectionFragment() }
            DpadFragmentRegistry.register(Screen.ManageProfiles.route) { DpadProfileSelectionFragment() }
            DpadFragmentRegistry.register(Screen.Account.route) { DpadAccountFragment() }
            DpadFragmentRegistry.register(Screen.AuthSignIn.route) { DpadAuthSignInFragment() }
            DpadFragmentRegistry.register(Screen.AuthQrSignIn.route) { DpadAuthQrSignInFragment() }
            DpadFragmentRegistry.register(Screen.SyncCodeGenerate.route) { DpadSyncCodeFragment.newInstance(claimMode = false) }
            DpadFragmentRegistry.register(Screen.SyncCodeClaim.route) { DpadSyncCodeFragment.newInstance(claimMode = true) }
            DpadFragmentRegistry.register("essential_addon_setup") { DpadEssentialAddonSetupFragment() }

            initialized = true
        }
    }
}
