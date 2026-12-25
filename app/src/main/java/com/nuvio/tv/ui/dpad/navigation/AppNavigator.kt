package com.nuvio.tv.ui.dpad.navigation

import android.view.View
import androidx.fragment.app.Fragment

/**
 * Host-level navigation & shell contract implemented by the native Fragment shell host.
 * Decouples every screen Fragment from Activity internals and eliminates Compose `CompositionLocal`s
 * (`LocalOpenSidebar`, `LocalSidebarExpanded`, `LocalRequestUpdateBannerFocus`).
 */
interface AppNavigator {
    fun navigate(destination: NavDestination, popCurrent: Boolean = false)
    fun navigateRoot(route: String)
    fun popBackStack(): Boolean
    fun openSidebar(): Boolean
    fun closeSidebar()
    fun isSidebarExpanded(): Boolean
    fun switchProfile()
    fun showModalOverlay(view: View)
    fun dismissModalOverlay(view: View)
    fun requestUpdateBannerFocus(): Boolean = false
}

interface AppNavigatorOwner {
    val appNavigator: AppNavigator
}

fun Fragment.findAppNavigator(): AppNavigator? {
    var current: Fragment? = parentFragment
    while (current != null) {
        if (current is AppNavigatorOwner) return current.appNavigator
        current = current.parentFragment
    }
    return (activity as? AppNavigatorOwner)?.appNavigator
}

fun Fragment.requireAppNavigator(): AppNavigator =
    findAppNavigator() ?: error("Host Activity or parent Fragment must implement AppNavigatorOwner")
