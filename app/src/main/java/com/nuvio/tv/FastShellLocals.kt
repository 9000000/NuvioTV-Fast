package com.nuvio.tv

import androidx.compose.runtime.compositionLocalOf
import androidx.navigation.NavGraphBuilder
import androidx.navigation.NavHostController
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

val LocalOpenSidebar = compositionLocalOf<(() -> Unit)?> { null }
val LocalRequestUpdateBannerFocus = compositionLocalOf<(() -> Boolean)?> { null }

/**
 * Decouples [MainActivity] and [com.nuvio.tv.ui.navigation.NuvioNavHost] from custom feature
 * modules (Live TV, TorrServer, Search Settings, etc.) so upstream shell files stay minimal-touch.
 */
object FastShellHooks {
    private val defaultFalseFlow = MutableStateFlow(false)

    @Volatile
    var isLiveTvNavEnabledFlow: () -> StateFlow<Boolean> = { defaultFalseFlow }

    @Volatile
    var onLiveTvDrawerClick: () -> Unit = {}

    @Volatile
    var registerCustomNavRoutes: NavGraphBuilder.(NavHostController) -> Unit = {}
}
