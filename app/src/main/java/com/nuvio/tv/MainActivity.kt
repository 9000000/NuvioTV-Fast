package com.nuvio.tv

import android.content.Context
import android.content.Intent
import android.content.res.Configuration
import android.graphics.Color
import android.graphics.drawable.ColorDrawable
import android.os.Bundle
import android.view.KeyEvent
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.Toast
import androidx.activity.OnBackPressedCallback
import androidx.activity.viewModels
import androidx.appcompat.app.AppCompatActivity
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen
import androidx.fragment.app.commit
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import com.nuvio.tv.core.auth.AuthManager
import com.nuvio.tv.core.deeplink.DeepLinkHandler
import com.nuvio.tv.core.deeplink.DeepLinkInstallResult
import com.nuvio.tv.core.deeplink.DeepLinkParser
import com.nuvio.tv.core.player.PlayerWindowBackdrop
import com.nuvio.tv.core.profile.ProfileManager
import com.nuvio.tv.core.sync.StartupSyncService
import com.nuvio.tv.data.local.LayoutPreferenceDataStore
import com.nuvio.tv.data.repository.TrackingAddonConsentController
import com.nuvio.tv.data.simkl.SimklRewatchConsentRepository
import com.nuvio.tv.domain.deeplink.AppDeepLink
import com.nuvio.tv.domain.model.DiscoverLocation
import com.nuvio.tv.features.livetv.LiveTvChannelDeepLinkRequest
import com.nuvio.tv.features.livetv.LiveTvRepository
import com.nuvio.tv.ui.dpad.navigation.AppNavigator
import com.nuvio.tv.ui.dpad.navigation.AppNavigatorOwner
import com.nuvio.tv.ui.dpad.navigation.DpadScreenRegistryInitializer
import com.nuvio.tv.ui.dpad.navigation.MainSessionFragment
import com.nuvio.tv.ui.dpad.navigation.NavDestination
import com.nuvio.tv.ui.dpad.shell.NativeSidebarHostView
import com.nuvio.tv.ui.dpad.theme.NativeThemeController
import com.nuvio.tv.ui.dpad.widgets.TvDialogOverlayView
import com.nuvio.tv.ui.navigation.Screen
import com.nuvio.tv.updater.UpdateViewModel
import com.nuvio.tv.updater.ui.NativeUpdateBannerHostView
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.launch
import java.util.Locale
import javax.inject.Inject

/**
 * Pure Android View sidebar navigation item (zero Compose `ImageVector` dependency).
 */
data class DrawerItem(
    val route: String,
    val label: String,
    val iconRes: Int? = null,
    val icon: Any? = null
)

/**
 * 100% Pure Android View + Fragment + [com.rubensousa.dpadrecyclerview.DpadRecyclerView] Activity.
 *
 * Replaces the legacy 2,996-line Jetpack Compose + Haze `MainActivity` with a 5-layer hardware-
 * accelerated `FrameLayout` shell (`R.layout.activity_main_dpad`).
 */
@AndroidEntryPoint
open class MainActivity : AppCompatActivity(), AppNavigatorOwner {

    @Inject lateinit var themeController: NativeThemeController
    @Inject lateinit var layoutPreferenceDataStore: LayoutPreferenceDataStore
    @Inject lateinit var profileManager: ProfileManager
    @Inject lateinit var authManager: AuthManager
    @Inject lateinit var startupSyncService: StartupSyncService
    @Inject lateinit var deepLinkHandler: DeepLinkHandler
    @Inject lateinit var trackingAddonConsentController: TrackingAddonConsentController
    @Inject lateinit var rewatchConsentRepository: SimklRewatchConsentRepository

    private val updateViewModel: UpdateViewModel by viewModels()

    private lateinit var rootContainer: FrameLayout
    private lateinit var sessionContainer: FrameLayout
    private lateinit var sidebarLayer: FrameLayout
    private lateinit var updateBannerLayer: FrameLayout
    private lateinit var modalOverlayLayer: FrameLayout

    private lateinit var sidebarHost: NativeSidebarHostView
    private lateinit var updateBannerHost: NativeUpdateBannerHostView

    private val pendingDeepLinkUrl = MutableStateFlow<String?>(null)
    private var activeConsentDialog: View? = null
    private var activeRewatchDialog: View? = null
    private var activeSessionProfileId: Int = -1
    private var lastBackPressedMs: Long = 0L

    override val appNavigator: AppNavigator = object : AppNavigator {
        override fun navigate(destination: NavDestination, popCurrent: Boolean) {
            currentSessionFragment()?.appNavigator?.navigate(destination, popCurrent)
        }

        override fun navigateRoot(route: String) {
            currentSessionFragment()?.appNavigator?.navigateRoot(route)
        }

        override fun popBackStack(): Boolean =
            currentSessionFragment()?.appNavigator?.popBackStack() == true

        override fun openSidebar(): Boolean {
            val route = currentSessionFragment()?.currentRoute() ?: Screen.Home.route
            if (route !in NavDestination.ROOT_ROUTES) return false
            sidebarHost.open(lifecycleScope, targetRoute = route)
            return true
        }

        override fun closeSidebar() {
            sidebarHost.close {
                currentSessionFragment()?.requestCurrentContentFocus()
            }
        }

        override fun isSidebarExpanded(): Boolean = sidebarHost.isExpanded

        override fun switchProfile() {
            closeSidebar()
            navigate(NavDestination.ProfileSelection)
        }

        override fun showModalOverlay(view: View) {
            if (view.parent is ViewGroup) {
                (view.parent as ViewGroup).removeView(view)
            }
            modalOverlayLayer.addView(
                view,
                FrameLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.MATCH_PARENT
                )
            )
            view.post { view.requestFocus() }
        }

        override fun dismissModalOverlay(view: View) {
            modalOverlayLayer.removeView(view)
            if (modalOverlayLayer.childCount == 0) {
                currentSessionFragment()?.requestCurrentContentFocus()
            }
        }

        override fun requestUpdateBannerFocus(): Boolean =
            updateBannerHost.requestBannerFocus()
    }

    override fun attachBaseContext(newBase: Context) {
        val tag = LocaleCache.localeTag.takeIf { it != LocaleCache.UNSET }
        if (!tag.isNullOrEmpty()) {
            val locale = Locale.forLanguageTag(tag)
            Locale.setDefault(locale)
            val config = Configuration(newBase.resources.configuration)
            config.setLocale(locale)
            super.attachBaseContext(newBase.createConfigurationContext(config))
        } else {
            super.attachBaseContext(newBase)
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        installSplashScreen()
        super.onCreate(savedInstanceState)

        DpadScreenRegistryInitializer.ensureInitialized()
        setContentView(R.layout.activity_main_dpad)

        rootContainer = findViewById(R.id.dpad_root_container)
        sessionContainer = findViewById(R.id.dpad_session_container)
        sidebarLayer = findViewById(R.id.dpad_sidebar_layer)
        updateBannerLayer = findViewById(R.id.dpad_update_banner_layer)
        modalOverlayLayer = findViewById(R.id.dpad_modal_overlay_layer)

        setupSidebarHost()
        setupUpdateBannerHost()
        setupBackHandler()

        if (savedInstanceState == null) {
            mountSessionForProfile(profileManager.activeProfileId.value, Screen.Home.route)
        } else {
            activeSessionProfileId = profileManager.activeProfileId.value
            currentSessionFragment()?.let { attachSessionCallbacks(it) }
        }

        captureDeepLinkIntent(intent)
        observeShellState()
        updateViewModel.checkForUpdates(force = false, showNoUpdateFeedback = false)
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        captureDeepLinkIntent(intent)
    }

    override fun dispatchKeyEvent(event: KeyEvent): Boolean {
        if (event.action == KeyEvent.ACTION_DOWN && event.keyCode == KeyEvent.KEYCODE_MENU) {
            if (sidebarHost.isExpanded) {
                appNavigator.closeSidebar()
                return true
            }
            if (appNavigator.openSidebar()) {
                return true
            }
        }
        return super.dispatchKeyEvent(event)
    }

    private fun setupSidebarHost() {
        sidebarHost = NativeSidebarHostView(this).apply {
            attachContentBlurTarget(sessionContainer)
            sidebarView.onDrawerItemClick = { route ->
                appNavigator.navigateRoot(route)
            }
            sidebarView.onNavigateRight = {
                appNavigator.closeSidebar()
            }
            sidebarView.onNavigateBack = {
                appNavigator.closeSidebar()
                true
            }
            sidebarView.onSwitchProfile = {
                appNavigator.switchProfile()
            }
        }
        sidebarLayer.addView(
            sidebarHost,
            FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT)
        )
    }

    private fun setupUpdateBannerHost() {
        updateBannerHost = NativeUpdateBannerHostView(this).apply {
            onDismissBanner = { updateViewModel.dismissBanner() }
            onDownload = { updateViewModel.downloadUpdate() }
            onInstall = { updateViewModel.installUpdateOrRequestPermission() }
            onConfirmOptimizedInstall = { updateViewModel.confirmOptimizedInstall() }
            onUseSystemInstaller = { updateViewModel.installWithSystemInstaller() }
            onDismissOptimizedInstallNotice = { updateViewModel.dismissOptimizedInstallNotice() }
            onDismissUnknownSources = { updateViewModel.dismissUnknownSourcesDialog() }
            onOpenUnknownSources = { updateViewModel.openUnknownSourcesSettings() }
            onFeedbackShown = { updateViewModel.consumeFeedbackMessage() }
            onShowModalDialog = { dlg -> appNavigator.showModalOverlay(dlg) }
            onDismissModalDialog = { dlg -> appNavigator.dismissModalOverlay(dlg) }
        }
        updateBannerLayer.addView(
            updateBannerHost,
            FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
        )
    }

    private fun setupBackHandler() {
        onBackPressedDispatcher.addCallback(this, object : OnBackPressedCallback(true) {
            override fun handleOnBackPressed() {
                if (modalOverlayLayer.childCount > 0) {
                    modalOverlayLayer.removeViewAt(modalOverlayLayer.childCount - 1)
                    if (modalOverlayLayer.childCount == 0) {
                        currentSessionFragment()?.requestCurrentContentFocus()
                    }
                    return
                }
                if (sidebarHost.isExpanded) {
                    appNavigator.closeSidebar()
                    return
                }
                val session = currentSessionFragment()
                if (session != null && session.appNavigator.popBackStack()) {
                    return
                }
                val route = session?.currentRoute()
                if (route != null && route != Screen.Home.route) {
                    appNavigator.navigateRoot(Screen.Home.route)
                    return
                }
                val now = System.currentTimeMillis()
                if (now - lastBackPressedMs < 2_000L) {
                    finish()
                } else {
                    lastBackPressedMs = now
                    Toast.makeText(this@MainActivity, getString(R.string.action_back), Toast.LENGTH_SHORT).show()
                }
            }
        })
    }

    private fun mountSessionForProfile(profileId: Int, startRoot: String) {
        activeSessionProfileId = profileId
        val session = MainSessionFragment.newInstance(startRoot)
        attachSessionCallbacks(session)
        supportFragmentManager.commit {
            setReorderingAllowed(true)
            replace(R.id.dpad_session_container, session, "session_$profileId")
        }
    }

    private fun attachSessionCallbacks(session: MainSessionFragment) {
        session.hostNavigatorDelegate = appNavigator
        session.onCurrentRouteChanged = { route ->
            sidebarHost.setSelectedRoute(route)
            if (route !in NavDestination.ROOT_ROUTES && sidebarHost.isExpanded) {
                sidebarHost.close()
            }
        }
    }

    private fun currentSessionFragment(): MainSessionFragment? =
        supportFragmentManager.findFragmentById(R.id.dpad_session_container) as? MainSessionFragment

    private fun observeShellState() {
        lifecycleScope.launch {
            repeatOnLifecycle(Lifecycle.State.STARTED) {
                launch {
                    combine(
                        themeController.tokens,
                        PlayerWindowBackdrop.isTransparentRequestedFlow
                    ) { tokens, transparent -> tokens to transparent }
                        .collect { (tokens, transparent) ->
                            val bg = if (transparent) Color.TRANSPARENT else tokens.background
                            window.setBackgroundDrawable(ColorDrawable(bg))
                            rootContainer.setBackgroundColor(bg)
                            sidebarHost.applyTheme(tokens)
                            updateBannerHost.applyTheme(tokens)
                        }
                }
                launch {
                    combine(
                        layoutPreferenceDataStore.modernSidebarEnabled,
                        layoutPreferenceDataStore.modernSidebarBlurEnabled,
                        layoutPreferenceDataStore.discoverLocation,
                        layoutPreferenceDataStore.hideCalendar,
                        LiveTvRepository.uiState
                    ) { modernSidebar, blur, discoverLoc, hideCalendar, liveTv ->
                        SidebarConfig(modernSidebar, blur, discoverLoc, hideCalendar, liveTv.showInNavigation)
                    }.collect { cfg ->
                        sidebarHost.modernFloatingMode = cfg.modernSidebar
                        sidebarHost.blurEnabled = cfg.blur
                        val items = buildDrawerItems(cfg.discoverLoc, cfg.hideCalendar, cfg.showLiveTv)
                        sidebarHost.setItems(items, currentSessionFragment()?.currentRoute() ?: Screen.Home.route)
                    }
                }
                launch {
                    combine(
                        profileManager.activeProfileId,
                        profileManager.profiles
                    ) { activeId, profiles -> activeId to profiles }
                        .collect { (activeId, profiles) ->
                            val active = profiles.firstOrNull { it.id == activeId }
                            sidebarHost.setHeader(
                                profileName = active?.name,
                                avatarColorHex = active?.avatarColorHex,
                                showProfile = profiles.size > 1 || active != null
                            )
                            if (activeSessionProfileId != -1 && activeSessionProfileId != activeId) {
                                mountSessionForProfile(activeId, Screen.Home.route)
                            }
                        }
                }
                launch {
                    updateViewModel.uiState.collect { state ->
                        updateBannerHost.render(state)
                    }
                }
                launch {
                    pendingDeepLinkUrl.collect { url ->
                        if (!url.isNullOrBlank()) {
                            pendingDeepLinkUrl.value = null
                            handleDeepLink(url)
                        }
                    }
                }
                launch {
                    trackingAddonConsentController.pending.collect { req ->
                        activeConsentDialog?.let { appNavigator.dismissModalOverlay(it) }
                        activeConsentDialog = null
                        if (req != null) {
                            val dlg = TvDialogOverlayView(this@MainActivity, themeController.tokens.value) {
                                trackingAddonConsentController.dismiss()
                            }.apply {
                                setHeader(req.addon.displayName, req.installUrl)
                                addAction(getString(R.string.action_cancel)) {
                                    trackingAddonConsentController.dismiss()
                                }
                                addAction(getString(R.string.action_apply), isPrimary = true) {
                                    lifecycleScope.launch { trackingAddonConsentController.install() }
                                }
                            }
                            activeConsentDialog = dlg
                            appNavigator.showModalOverlay(dlg)
                        }
                    }
                }
                launch {
                    rewatchConsentRepository.question.collect { question ->
                        activeRewatchDialog?.let { appNavigator.dismissModalOverlay(it) }
                        activeRewatchDialog = null
                        if (question != null && !rewatchConsentRepository.localHostActive.value) {
                            val dlg = TvDialogOverlayView(this@MainActivity, themeController.tokens.value) {
                                rewatchConsentRepository.dismiss()
                            }.apply {
                                setHeader(getString(R.string.rewatch_prompt_title), getString(R.string.rewatch_prompt_subtitle))
                                addAction(getString(R.string.rewatch_prompt_dismiss)) { rewatchConsentRepository.decline() }
                                addAction(getString(R.string.rewatch_prompt_confirm), isPrimary = true) { rewatchConsentRepository.grant() }
                            }
                            rewatchConsentRepository.markQuestionShown()
                            activeRewatchDialog = dlg
                            appNavigator.showModalOverlay(dlg)
                        }
                    }
                }
            }
        }
    }

    private fun buildDrawerItems(
        discoverLocation: DiscoverLocation,
        hideCalendar: Boolean,
        showLiveTv: Boolean
    ): List<DrawerItem> = buildList {
        add(DrawerItem(Screen.Home.route, getString(R.string.nav_home), R.drawable.ic_nav_home))
        add(DrawerItem(Screen.Search.route, getString(R.string.nav_search), R.drawable.ic_nav_search))
        if (discoverLocation == DiscoverLocation.IN_SIDEBAR) {
            add(DrawerItem(Screen.Discover.route, getString(R.string.nav_discover), R.drawable.ic_nav_explore))
        }
        add(DrawerItem(Screen.Library.route, getString(R.string.nav_library), R.drawable.ic_nav_library))
        if (!hideCalendar) {
            add(DrawerItem(Screen.Calendar.route, getString(R.string.calendar_title), R.drawable.ic_nav_calendar))
        }
        if (showLiveTv) {
            add(DrawerItem(Screen.LiveTv.route, getString(R.string.nav_livetv), R.drawable.ic_nav_livetv))
        }
        add(DrawerItem(Screen.Settings.route, getString(R.string.nav_settings), R.drawable.ic_nav_settings))
    }

    private fun captureDeepLinkIntent(intent: Intent?) {
        val url = intent?.dataString?.trim()?.takeIf(String::isNotBlank) ?: return
        pendingDeepLinkUrl.value = url
    }

    private fun handleDeepLink(rawUrl: String) {
        when (val parsed = DeepLinkParser.parse(rawUrl)) {
            is AppDeepLink.Meta -> {
                appNavigator.navigate(NavDestination.Detail(itemId = parsed.id, itemType = parsed.type))
            }
            is AppDeepLink.Party -> {
                appNavigator.navigate(NavDestination.WatchParty(code = parsed.code))
            }
            is AppDeepLink.LiveTv -> {
                if (parsed.hasChannelTarget) {
                    LiveTvRepository.requestChannelDeepLink(
                        LiveTvChannelDeepLinkRequest(
                            channel = parsed.channel,
                            id = parsed.id,
                            tvgId = parsed.tvgId,
                            name = parsed.name,
                            streamUrl = parsed.streamUrl,
                            playlist = parsed.playlist,
                            fullscreen = parsed.fullscreen
                        )
                    )
                }
                appNavigator.navigateRoot(Screen.LiveTv.route)
            }
            is AppDeepLink.AddonInstall -> {
                lifecycleScope.launch {
                    val result = deepLinkHandler.installAddon(parsed.manifestUrl)
                    if (result !is DeepLinkInstallResult.ConsentRequired && result.message.isNotBlank()) {
                        Toast.makeText(this@MainActivity, result.message, Toast.LENGTH_SHORT).show()
                    }
                }
            }
            null -> Unit
        }
    }

    private data class SidebarConfig(
        val modernSidebar: Boolean,
        val blur: Boolean,
        val discoverLoc: DiscoverLocation,
        val hideCalendar: Boolean,
        val showLiveTv: Boolean
    )
}

object LocaleCache {
    const val UNSET = "__UNSET__"

    @Volatile
    var localeTag: String = UNSET
}
