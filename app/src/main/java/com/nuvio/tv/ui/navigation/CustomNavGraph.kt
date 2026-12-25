package com.nuvio.tv.ui.navigation

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Modifier
import androidx.navigation.NavGraphBuilder
import androidx.navigation.NavHostController
import androidx.navigation.compose.composable
import com.nuvio.tv.LocalRootContentInset
import com.nuvio.tv.features.livetv.LiveTvGuideScreen
import com.nuvio.tv.features.livetv.LiveTvRepository
import com.nuvio.tv.ui.screens.settings.LiveTvSettingsScreen
import com.nuvio.tv.ui.screens.settings.SearchSettingsScreen
import com.nuvio.tv.ui.screens.settings.TorrServerSettingsScreen
import kotlinx.coroutines.launch

/**
 * Isolated custom navigation destinations registered into [NuvioNavHost] via [com.nuvio.tv.FastShellHooks].
 */
object CustomNavGraph {
    @Volatile
    var registerSettingsSubRoutes: (NavGraphBuilder.(NavHostController) -> Unit)? = null

    fun registerRoutes(builder: NavGraphBuilder, navController: NavHostController) {
        builder.composable(Screen.LiveTv.route) {
            val liveTvScope = rememberCoroutineScope()
            Box(modifier = Modifier.padding(start = LocalRootContentInset.current)) {
            LiveTvGuideScreen(
                onChannelSelected = { channel ->
                    liveTvScope.launch {
                        val playableChannel = runCatching {
                            LiveTvRepository.prepareForPlayback(channel)
                        }.getOrDefault(channel)
                        val effectiveType = playableChannel.streamType?.takeIf(String::isNotBlank)
                            ?: when {
                                playableChannel.streamUrl.contains(".flv", ignoreCase = true) -> "flv"
                                playableChannel.streamUrl.contains(".ts", ignoreCase = true) -> "ts"
                                playableChannel.streamUrl.contains(".mp4", ignoreCase = true) -> "mp4"
                                playableChannel.streamUrl.contains(".mkv", ignoreCase = true) -> "mkv"
                                playableChannel.streamUrl.contains(".mpd", ignoreCase = true) -> "mpd"
                                playableChannel.streamUrl.contains(".m3u8", ignoreCase = true) -> "m3u8"
                                else -> "m3u8"
                            }
                        val filename = "live.$effectiveType"
                        val route = Screen.Player.createRoute(
                            streamUrl = playableChannel.streamUrl,
                            title = playableChannel.name,
                            headers = playableChannel.headers,
                            logo = playableChannel.logoUrl,
                            contentType = "livetv",
                            drmType = playableChannel.drmType,
                            drmKey = playableChannel.drmKey,
                            filename = filename
                        )
                        navController.navigate(route)
                    }
                },
                onNavigateToSettings = {
                    navController.navigate(Screen.LiveTvSettings.route)
                }
            )
            }
        }
        builder.composable(Screen.LiveTvSettings.route) {
            LiveTvSettingsScreen(
                onBackPress = { navController.popBackStack() }
            )
        }
        builder.composable(Screen.TorrServerSettings.route) {
            TorrServerSettingsScreen(
                onBackPress = { navController.popBackStack() }
            )
        }
        builder.composable(Screen.SearchSettings.route) {
            SearchSettingsScreen(
                onBackPress = { navController.popBackStack() },
                onNavigateToAddons = { navController.navigate(Screen.AddonManager.route) }
            )
        }
        registerSettingsSubRoutes?.invoke(builder, navController)
    }
}
