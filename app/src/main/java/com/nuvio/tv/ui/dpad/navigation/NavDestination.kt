package com.nuvio.tv.ui.dpad.navigation

import android.os.Bundle
import android.os.SystemClock
import androidx.core.os.bundleOf
import com.nuvio.tv.ui.navigation.DetailEntryEpisodeFocus
import com.nuvio.tv.ui.navigation.Screen
import org.json.JSONArray
import org.json.JSONObject

/**
 * Type-safe navigation destinations covering all 38 routes in [Screen].
 * [toArgumentsBundle] strictly preserves exact key names and value types expected by all 8
 * `@HiltViewModel` classes that consume `SavedStateHandle`.
 */
sealed interface NavDestination {
    val routeKey: String
    val isRootTab: Boolean get() = false

    fun toArgumentsBundle(): Bundle = Bundle()

    data object Home : NavDestination {
        override val routeKey: String = Screen.Home.route
        override val isRootTab: Boolean = true
    }

    data object Search : NavDestination {
        override val routeKey: String = Screen.Search.route
        override val isRootTab: Boolean = true
    }

    data object Discover : NavDestination {
        override val routeKey: String = Screen.Discover.route
        override val isRootTab: Boolean = true
    }

    data object Library : NavDestination {
        override val routeKey: String = Screen.Library.route
        override val isRootTab: Boolean = true
    }

    data object Calendar : NavDestination {
        override val routeKey: String = Screen.Calendar.route
        override val isRootTab: Boolean = true
    }

    data object LiveTv : NavDestination {
        override val routeKey: String = Screen.LiveTv.route
        override val isRootTab: Boolean = true
    }

    data object Settings : NavDestination {
        override val routeKey: String = Screen.Settings.route
        override val isRootTab: Boolean = true
    }

    data class Detail(
        val itemId: String,
        val itemType: String,
        val addonBaseUrl: String? = null,
        val returnFocusSeason: Int? = null,
        val returnFocusEpisode: Int? = null,
        val returnFocusAllowSeasonAdvance: Boolean = true,
        val returnToHomeOnBack: Boolean = false,
        val heroBackdropUrl: String? = null,
        val playOnLoad: Boolean = false,
        val manualSelection: Boolean = false,
        val entryEpisodeFocus: DetailEntryEpisodeFocus? = null
    ) : NavDestination {
        override val routeKey: String = Screen.Detail.route

        override fun toArgumentsBundle(): Bundle = bundleOf(
            "itemId" to itemId,
            "itemType" to itemType,
            "addonBaseUrl" to addonBaseUrl,
            "returnFocusSeason" to returnFocusSeason?.toString(),
            "returnFocusEpisode" to returnFocusEpisode?.toString(),
            "returnFocusAllowSeasonAdvance" to returnFocusAllowSeasonAdvance,
            "returnToHomeOnBack" to returnToHomeOnBack.toString(),
            "heroBackdropUrl" to heroBackdropUrl,
            "playOnLoad" to playOnLoad.toString(),
            "manualSelection" to manualSelection.toString(),
            "entryVideoId" to entryEpisodeFocus?.videoId,
            "entrySeason" to entryEpisodeFocus?.season?.toString(),
            "entryEpisode" to entryEpisodeFocus?.episode?.toString()
        )
    }

    data class Stream(
        val videoId: String,
        val contentType: String,
        val title: String,
        val poster: String? = null,
        val backdrop: String? = null,
        val logo: String? = null,
        val season: Int? = null,
        val episode: Int? = null,
        val episodeName: String? = null,
        val genres: String? = null,
        val year: String? = null,
        val contentId: String? = null,
        val contentName: String? = null,
        val runtime: Int? = null,
        val manualSelection: Boolean = false,
        val returnToDetailOnBack: Boolean = false,
        val returnToHomeOnBack: Boolean = false,
        val startFromBeginning: Boolean = false,
        val contentLanguage: String? = null,
        val profileId: Int? = null
    ) : NavDestination {
        override val routeKey: String = Screen.Stream.route

        override fun toArgumentsBundle(): Bundle = bundleOf(
            "videoId" to videoId,
            "contentType" to contentType,
            "title" to title,
            "poster" to poster,
            "backdrop" to backdrop,
            "logo" to logo,
            "season" to season?.toString(),
            "episode" to episode?.toString(),
            "episodeName" to episodeName,
            "genres" to genres,
            "year" to year,
            "contentId" to contentId,
            "contentName" to contentName,
            "runtime" to runtime?.toString(),
            "manualSelection" to manualSelection.toString(),
            "returnToDetailOnBack" to returnToDetailOnBack.toString(),
            "returnToHomeOnBack" to returnToHomeOnBack.toString(),
            "startFromBeginning" to startFromBeginning.toString(),
            "contentLanguage" to contentLanguage,
            "profileId" to profileId?.toString()
        )
    }

    data class Player(
        val streamUrl: String,
        val title: String,
        val streamName: String? = null,
        val year: String? = null,
        val headers: Map<String, String>? = null,
        val contentId: String? = null,
        val contentType: String? = null,
        val contentName: String? = null,
        val poster: String? = null,
        val backdrop: String? = null,
        val logo: String? = null,
        val videoId: String? = null,
        val season: Int? = null,
        val episode: Int? = null,
        val episodeTitle: String? = null,
        val bingeGroup: String? = null,
        val autoPlayNav: Boolean = false,
        val returnToDetailOnBack: Boolean = false,
        val returnToHomeOnBack: Boolean = false,
        val filename: String? = null,
        val videoHash: String? = null,
        val videoSize: Long? = null,
        val startFromBeginning: Boolean = false,
        val addonName: String? = null,
        val addonLogo: String? = null,
        val streamDescription: String? = null,
        val infoHash: String? = null,
        val fileIdx: Int? = null,
        val sources: List<String>? = null,
        val contentLanguage: String? = null,
        val cloudSessionToken: String? = null,
        val launchStartedAtMs: Long = SystemClock.elapsedRealtime(),
        val profileId: Int? = null,
        val drmType: String? = null,
        val drmKey: String? = null,
        val audioDelayMs: Int? = null,
        val audioDelayLanguage: String? = null,
        val fromLinkCache: Boolean = false,
        val streamType: String? = null,
        val clearKeys: String? = null
    ) : NavDestination {
        override val routeKey: String = Screen.Player.route

        override fun toArgumentsBundle(): Bundle = bundleOf(
            "streamUrl" to streamUrl,
            "title" to title,
            "streamName" to streamName,
            "year" to year,
            "headers" to headers?.let { JSONObject(it).toString() },
            "contentId" to contentId,
            "contentType" to contentType,
            "contentName" to contentName,
            "poster" to poster,
            "backdrop" to backdrop,
            "logo" to logo,
            "videoId" to videoId,
            "season" to season?.toString(),
            "episode" to episode?.toString(),
            "episodeTitle" to episodeTitle,
            "bingeGroup" to bingeGroup,
            "autoPlayNav" to autoPlayNav.toString(),
            "returnToDetailOnBack" to returnToDetailOnBack.toString(),
            "returnToHomeOnBack" to returnToHomeOnBack.toString(),
            "filename" to filename,
            "videoHash" to videoHash,
            "videoSize" to videoSize?.toString(),
            "startFromBeginning" to startFromBeginning.toString(),
            "addonName" to addonName,
            "addonLogo" to addonLogo,
            "streamDescription" to streamDescription,
            "infoHash" to infoHash,
            "fileIdx" to fileIdx?.toString(),
            "sources" to sources?.let { JSONArray(it).toString() },
            "contentLanguage" to contentLanguage,
            "cloudSessionToken" to cloudSessionToken,
            "launchStartedAtMs" to launchStartedAtMs.toString(),
            "profileId" to profileId?.toString(),
            "drmType" to drmType,
            "drmKey" to drmKey,
            "audioDelayMs" to audioDelayMs?.toString(),
            "audioDelayLanguage" to audioDelayLanguage,
            "fromLinkCache" to fromLinkCache.toString(),
            "streamType" to streamType,
            "clearKeys" to clearKeys
        )
    }

    data class CatalogSeeAll(
        val catalogId: String,
        val addonId: String,
        val type: String,
        val fromSearch: Boolean = false
    ) : NavDestination {
        override val routeKey: String = Screen.CatalogSeeAll.route
        override fun toArgumentsBundle(): Bundle = bundleOf(
            "catalogId" to catalogId,
            "addonId" to addonId,
            "type" to type,
            "fromSearch" to fromSearch
        )
    }

    data class FolderDetail(
        val collectionId: String,
        val folderId: String
    ) : NavDestination {
        override val routeKey: String = Screen.FolderDetail.route
        override fun toArgumentsBundle(): Bundle = bundleOf(
            "collectionId" to collectionId,
            "folderId" to folderId
        )
    }

    data class CastDetail(
        val personId: Int,
        val personName: String,
        val preferCrew: Boolean = false
    ) : NavDestination {
        override val routeKey: String = Screen.CastDetail.route
        override fun toArgumentsBundle(): Bundle = bundleOf(
            "personId" to personId.toString(),
            "personName" to personName,
            "preferCrew" to preferCrew
        )
    }

    data class TmdbEntityBrowse(
        val entityKind: String,
        val entityId: Int,
        val entityName: String,
        val sourceType: String
    ) : NavDestination {
        override val routeKey: String = Screen.TmdbEntityBrowse.route
        override fun toArgumentsBundle(): Bundle = bundleOf(
            "entityKind" to entityKind,
            "entityId" to entityId,
            "entityName" to entityName,
            "sourceType" to sourceType
        )
    }

    data class CollectionEditor(val collectionId: String? = null) : NavDestination {
        override val routeKey: String = Screen.CollectionEditor.route
        override fun toArgumentsBundle(): Bundle = bundleOf("collectionId" to collectionId.orEmpty())
    }

    data class WatchParty(val code: String = "") : NavDestination {
        override val routeKey: String = Screen.WatchParty.route
        override fun toArgumentsBundle(): Bundle = bundleOf("code" to code)
    }

    data object LiveTvSettings : NavDestination { override val routeKey = Screen.LiveTvSettings.route }
    data object Tracking : NavDestination { override val routeKey = Screen.Tracking.route }
    data object Trakt : NavDestination { override val routeKey = "trakt" }
    data object Simkl : NavDestination { override val routeKey = "simkl" }
    data object TmdbSettings : NavDestination { override val routeKey = Screen.TmdbSettings.route }
    data object TorrServerSettings : NavDestination { override val routeKey = Screen.TorrServerSettings.route }
    data object ThemeSettings : NavDestination { override val routeKey = Screen.ThemeSettings.route }
    data object PlaybackSettings : NavDestination { override val routeKey = Screen.PlaybackSettings.route }
    data object About : NavDestination { override val routeKey = Screen.About.route }
    data object SupportersContributors : NavDestination { override val routeKey = Screen.SupportersContributors.route }
    data object LicensesAttributions : NavDestination { override val routeKey = Screen.LicensesAttributions.route }
    data object AddonManager : NavDestination { override val routeKey = Screen.AddonManager.route }
    data object CatalogOrder : NavDestination { override val routeKey = Screen.CatalogOrder.route }
    data object Plugins : NavDestination { override val routeKey = Screen.Plugins.route }
    data object ExperienceModeSelection : NavDestination { override val routeKey = Screen.ExperienceModeSelection.route }
    data object LayoutSelection : NavDestination { override val routeKey = Screen.LayoutSelection.route }
    data object LayoutSettings : NavDestination { override val routeKey = Screen.LayoutSettings.route }
    data object SearchSettings : NavDestination { override val routeKey = Screen.SearchSettings.route }
    data object Account : NavDestination { override val routeKey = Screen.Account.route }
    data object ManageProfiles : NavDestination { override val routeKey = Screen.ManageProfiles.route }
    data object AuthSignIn : NavDestination { override val routeKey = Screen.AuthSignIn.route }
    data object AuthQrSignIn : NavDestination { override val routeKey = Screen.AuthQrSignIn.route }
    data object SyncCodeGenerate : NavDestination { override val routeKey = Screen.SyncCodeGenerate.route }
    data object SyncCodeClaim : NavDestination { override val routeKey = Screen.SyncCodeClaim.route }
    data object Collections : NavDestination { override val routeKey = Screen.Collections.route }
    data object ProfileSelection : NavDestination { override val routeKey = Screen.ProfileSelection.route }

    companion object {
        val ROOT_ROUTES: Set<String> = setOf(
            Screen.Home.route,
            Screen.Search.route,
            Screen.Discover.route,
            Screen.Library.route,
            Screen.Calendar.route,
            Screen.LiveTv.route,
            Screen.Settings.route
        )

        fun rootFromRoute(route: String): NavDestination = when (route) {
            Screen.Search.route -> Search
            Screen.Discover.route -> Discover
            Screen.Library.route -> Library
            Screen.Calendar.route -> Calendar
            Screen.LiveTv.route -> LiveTv
            Screen.Settings.route -> Settings
            else -> Home
        }
    }
}
