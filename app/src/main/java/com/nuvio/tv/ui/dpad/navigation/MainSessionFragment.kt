package com.nuvio.tv.ui.dpad.navigation

import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import androidx.fragment.app.Fragment
import androidx.fragment.app.commit
import com.nuvio.tv.R
import com.nuvio.tv.ui.navigation.Screen
import com.nuvio.tv.ui.screens.home.HeroBackdropState
import dagger.hilt.android.AndroidEntryPoint

/**
 * Fragment-level registry mapping each [NavDestination] to its native `DpadRecyclerView` Fragment.
 * Phases 3–8 register their native Fragments here progressively; any unregistered route falls back
 * to the temporary Strangler-Fig bridge until Phase 9 removes Compose completely.
 */
object DpadFragmentRegistry {
    private val factories = LinkedHashMap<String, (NavDestination) -> Fragment>()
    @Volatile
    var legacyFallbackFactory: ((NavDestination) -> Fragment)? = null

    fun register(routeKey: String, factory: (NavDestination) -> Fragment) {
        factories[routeKey] = factory
    }

    fun createFragment(destination: NavDestination): Fragment {
        val fragment = factories[destination.routeKey]?.invoke(destination)
            ?: legacyFallbackFactory?.invoke(destination)
            ?: PlaceholderNativeFragment()
        val bundle = destination.toArgumentsBundle()
        if (!bundle.isEmpty) {
            fragment.arguments = bundle
        }
        return fragment
    }
}

/**
 * Safety fallback fragment when no destination factory is registered in isolated tests.
 */
class PlaceholderNativeFragment : Fragment() {
    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View = FrameLayout(requireContext())
}

/**
 * Root session Fragment hosting a single Profile's entire navigation tree (7 root tabs with
 * instant hide/show preservation + pushed detail/stream/player/settings stack).
 *
 * Replacing [MainSessionFragment] on profile switch automatically destroys its `ViewModelStore`
 * and every child Fragment's `ViewModelStore`, eliminating `NavSessionViewModelStore.kt`.
 */
@AndroidEntryPoint
class MainSessionFragment : Fragment(), AppNavigatorOwner {

    private var activeRootRoute: String = Screen.Home.route
    private var rootContainerId: Int = View.generateViewId()
    private var stackContainerId: Int = View.generateViewId()

    var onCurrentRouteChanged: ((String) -> Unit)? = null
    var hostNavigatorDelegate: AppNavigator? = null

    override val appNavigator: AppNavigator = object : AppNavigator {
        override fun navigate(destination: NavDestination, popCurrent: Boolean) {
            if (destination.isRootTab) {
                navigateRoot(destination.routeKey)
                return
            }
            if (popCurrent && childFragmentManager.backStackEntryCount > 0) {
                childFragmentManager.popBackStackImmediate()
            }
            val fragment = DpadFragmentRegistry.createFragment(destination)
            childFragmentManager.commit {
                setReorderingAllowed(true)
                replace(stackContainerId, fragment, destination.routeKey)
                addToBackStack(destination.routeKey)
            }
            onCurrentRouteChanged?.invoke(destination.routeKey)
        }

        override fun navigateRoot(route: String) {
            // Clear any pushed detail/settings stack when switching root tabs via Sidebar.
            while (childFragmentManager.backStackEntryCount > 0) {
                childFragmentManager.popBackStackImmediate()
            }
            showRootTab(route)
            closeSidebar()
        }

        override fun popBackStack(): Boolean {
            val topStack = childFragmentManager.findFragmentById(stackContainerId)
            if (topStack is DetailChildHostCapable && topStack.popChildDetail()) {
                return true
            }
            if (childFragmentManager.backStackEntryCount > 0) {
                childFragmentManager.popBackStackImmediate()
                val newTop = childFragmentManager.findFragmentById(stackContainerId)
                onCurrentRouteChanged?.invoke(newTop?.tag ?: activeRootRoute)
                return true
            }
            return false
        }

        override fun openSidebar(): Boolean = hostNavigatorDelegate?.openSidebar() == true
        override fun closeSidebar() { hostNavigatorDelegate?.closeSidebar() }
        override fun isSidebarExpanded(): Boolean = hostNavigatorDelegate?.isSidebarExpanded() == true
        override fun switchProfile() { hostNavigatorDelegate?.switchProfile() }
        override fun showModalOverlay(view: View) { hostNavigatorDelegate?.showModalOverlay(view) }
        override fun dismissModalOverlay(view: View) { hostNavigatorDelegate?.dismissModalOverlay(view) }
        override fun requestUpdateBannerFocus(): Boolean = hostNavigatorDelegate?.requestUpdateBannerFocus() == true
    }

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View {
        val ctx = requireContext()
        val root = FrameLayout(ctx).apply {
            layoutParams = ViewGroup.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT
            )
            clipChildren = false
            clipToPadding = false
        }
        val rootTabsLayer = FrameLayout(ctx).apply {
            id = rootContainerId
            layoutParams = FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT
            )
            clipChildren = false
            clipToPadding = false
        }
        val stackLayer = FrameLayout(ctx).apply {
            id = stackContainerId
            layoutParams = FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT
            )
            clipChildren = false
            clipToPadding = false
        }
        root.addView(rootTabsLayer)
        root.addView(stackLayer)
        return root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        val initialRoute = savedInstanceState?.getString(KEY_ACTIVE_ROOT)
            ?: arguments?.getString(ARG_START_ROOT)
            ?: Screen.Home.route
        showRootTab(initialRoute)
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        outState.putString(KEY_ACTIVE_ROOT, activeRootRoute)
    }

    override fun onDestroy() {
        if (activity?.isChangingConfigurations != true) {
            HeroBackdropState.reset()
        }
        super.onDestroy()
    }

    fun currentRoute(): String {
        val topStack = childFragmentManager.findFragmentById(stackContainerId)
        return topStack?.tag ?: activeRootRoute
    }

    fun isOnRootTab(): Boolean = childFragmentManager.backStackEntryCount == 0

    fun requestCurrentContentFocus() {
        val top = childFragmentManager.findFragmentById(stackContainerId)
            ?: childFragmentManager.findFragmentByTag(rootTag(activeRootRoute))
        top?.view?.requestFocus()
    }

    private fun showRootTab(route: String) {
        val normalizedRoute = if (route in NavDestination.ROOT_ROUTES) route else Screen.Home.route
        val targetTag = rootTag(normalizedRoute)
        val existingTarget = childFragmentManager.findFragmentByTag(targetTag)
        childFragmentManager.commit {
            setReorderingAllowed(true)
            for (r in NavDestination.ROOT_ROUTES) {
                val frag = childFragmentManager.findFragmentByTag(rootTag(r)) ?: continue
                if (r != normalizedRoute && !frag.isHidden) {
                    hide(frag)
                }
            }
            if (existingTarget != null) {
                show(existingTarget)
            } else {
                val dest = NavDestination.rootFromRoute(normalizedRoute)
                add(rootContainerId, DpadFragmentRegistry.createFragment(dest), targetTag)
            }
        }
        activeRootRoute = normalizedRoute
        onCurrentRouteChanged?.invoke(normalizedRoute)
    }

    private fun rootTag(route: String): String = "root_$route"

    companion object {
        private const val ARG_START_ROOT = "start_root"
        private const val KEY_ACTIVE_ROOT = "active_root"

        fun newInstance(startRoot: String = Screen.Home.route): MainSessionFragment =
            MainSessionFragment().apply {
                arguments = Bundle().apply { putString(ARG_START_ROOT, startRoot) }
            }
    }
}

/**
 * Implemented by `MetaDetailsFragment` to host up to 8 nested child overlays
 * (CastDetail -> Detail -> TmdbEntityBrowse -> Detail) natively inside `childFragmentManager`.
 */
interface DetailChildHostCapable {
    fun pushChildDetail(destination: NavDestination)
    fun popChildDetail(): Boolean
}
