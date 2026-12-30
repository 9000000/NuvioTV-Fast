package com.nuvio.tv

import com.nuvio.tv.ui.util.isRtlLayout
import android.content.Context
import android.content.Intent
import android.content.res.Configuration
import android.graphics.drawable.ColorDrawable
import android.os.Build
import android.os.Bundle
import android.util.Log
import android.view.KeyEvent
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearOutSlowInEasing
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.animation.core.updateTransition
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusGroup
import androidx.compose.foundation.gestures.LocalBringIntoViewSpec
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.Explore
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.LiveTv
import androidx.compose.material.icons.filled.Search
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.MotionDurationScale
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.focus.FocusDirection
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.focusRestorer
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorProducer
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import com.nuvio.tv.ui.screens.ambient.AmbientIdleController
import com.nuvio.tv.ui.screens.ambient.AmbientModeHost
import com.nuvio.tv.ui.screens.ambient.LocalAmbientIdleController
import com.nuvio.tv.ui.components.CrystalSplashStyle
import com.nuvio.tv.ui.components.LaunchAnimation
import com.nuvio.tv.ui.components.LaunchAnimationState
import com.nuvio.tv.ui.components.LocalStartupLoadingState
import com.nuvio.tv.ui.components.LocalStartupSplashEnabled
import com.nuvio.tv.ui.components.StartupLoadingState
import com.nuvio.tv.ui.components.StartupDestination
import com.nuvio.tv.ui.components.shouldShowStartupSplash
import com.nuvio.tv.ui.components.startupDestinationForRoute
import com.nuvio.tv.core.runtime.PluginRuntimeHooks
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.TextUnitType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.res.use
import androidx.core.os.ConfigurationCompat
import androidx.core.splashscreen.R as SplashR
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.lifecycleScope
import androidx.metrics.performance.JankStats
import androidx.metrics.performance.PerformanceMetricsState
import androidx.navigation.NavHostController
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.tv.material3.DrawerValue
import androidx.tv.material3.ExperimentalTvMaterial3Api
import androidx.tv.material3.Icon
import androidx.tv.material3.LocalTextStyle
import androidx.tv.material3.ModalNavigationDrawer
import androidx.tv.material3.Surface
import androidx.tv.material3.SurfaceDefaults
import androidx.tv.material3.Text
import androidx.tv.material3.contentColorFor
import androidx.tv.material3.rememberDrawerState
import com.nuvio.tv.R
import com.nuvio.tv.core.auth.AuthManager
import com.nuvio.tv.core.auth.DeviceSessionRegistration
import com.nuvio.tv.core.deeplink.DeepLinkHandler
import com.nuvio.tv.core.deeplink.DeepLinkInstallResult
import com.nuvio.tv.data.repository.TrackingAddonConsentController
import com.nuvio.tv.ui.components.TrackingAddonConsentDialog
import com.nuvio.tv.core.deeplink.DeepLinkParser
import com.nuvio.tv.core.player.PlayerWindowBackdrop
import com.nuvio.tv.core.party.PartyRepository
import com.nuvio.tv.core.profile.ProfileManager
import com.nuvio.tv.core.sync.ProfileSyncService
import com.nuvio.tv.core.sync.StartupSyncService
import com.nuvio.tv.core.tracking.TrackingProgressRefreshCoordinator
import com.nuvio.tv.core.tracking.TrackingRefreshIntent
import com.nuvio.tv.data.local.AppOnboardingDataStore
import com.nuvio.tv.data.local.AuthSessionNoticeDataStore
import com.nuvio.tv.data.local.ExperienceModeDataStore
import com.nuvio.tv.data.local.LayoutPreferenceDataStore
import com.nuvio.tv.data.local.StartupAuthNotice
import com.nuvio.tv.data.local.ThemeDataStore
import com.nuvio.tv.data.repository.MemberAccessRepository
import com.nuvio.tv.data.remote.supabase.AvatarRepository
import com.nuvio.tv.data.simkl.SimklRewatchConsentRepository
import com.nuvio.tv.domain.model.AppFont
import com.nuvio.tv.domain.model.AppTheme
import com.nuvio.tv.domain.model.CustomThemeColors
import com.nuvio.tv.domain.model.AuthState
import com.nuvio.tv.domain.model.CardDepthStyle
import com.nuvio.tv.domain.model.CosmeticEntitlement
import com.nuvio.tv.domain.model.DiscoverLocation
import com.nuvio.tv.domain.model.ExperienceMode
import com.nuvio.tv.domain.model.MemberAccess
import com.nuvio.tv.domain.model.ProfileBackgroundSelection
import com.nuvio.tv.domain.model.resolveProfileBackgroundSelection
import com.nuvio.tv.domain.model.SettingsUiStyle
import com.nuvio.tv.domain.model.SidebarGlass
import com.nuvio.tv.domain.model.resolveAppTheme
import com.nuvio.tv.domain.model.resolveCustomThemeColors
import com.nuvio.tv.domain.deeplink.AppDeepLink
import com.nuvio.tv.features.livetv.LiveTvChannelDeepLinkRequest
import com.nuvio.tv.features.livetv.LiveTvRepository
import com.nuvio.tv.domain.repository.AddonRepository
import com.nuvio.tv.ui.components.NuvioScrollDefaults
import com.nuvio.tv.ui.components.BrandWordmark
import com.nuvio.tv.ui.components.LocalCardDepthStyle
import com.nuvio.tv.ui.components.LocalLandscapePosterMode
import com.nuvio.tv.ui.components.LocalAlwaysBackdropWithLogo
import com.nuvio.tv.ui.components.ProfileAvatarCircle
import com.nuvio.tv.ui.components.RewatchPromptOverlay
import com.nuvio.tv.ui.components.captureBlurredWindowRegion
import com.nuvio.tv.ui.components.findHostWindow
import com.nuvio.tv.ui.navigation.LocalNavViewModelStoreOwner
import com.nuvio.tv.ui.navigation.NuvioNavHost
import com.nuvio.tv.ui.navigation.Screen
import com.nuvio.tv.ui.navigation.rememberNavSessionViewModelStoreOwner
import com.nuvio.tv.ui.screens.party.PartyEffects
import com.nuvio.tv.ui.membership.LocalMemberAccess
import com.nuvio.tv.ui.screens.account.AuthQrSignInScreen
import com.nuvio.tv.ui.screens.addon.EssentialAddonSetupScreen
import com.nuvio.tv.ui.screens.home.HeroArtworkState
import com.nuvio.tv.ui.screens.profile.ProfileSelectionScreen
import com.nuvio.tv.ui.theme.NuvioComponents
import com.nuvio.tv.ui.theme.NuvioLayout
import com.nuvio.tv.ui.theme.NuvioMotion
import com.nuvio.tv.ui.theme.NuvioPrimitives
import com.nuvio.tv.ui.theme.NuvioRadii
import com.nuvio.tv.ui.theme.NuvioStrokes
import com.nuvio.tv.ui.theme.NuvioTheme
import com.nuvio.tv.ui.theme.ThemeColors
import com.nuvio.tv.ui.theme.accentBrush
import com.nuvio.tv.ui.theme.brandWordmarkResource
import com.nuvio.tv.ui.theme.rememberTvWindowMetrics
import com.nuvio.tv.ui.util.LocalFastHorizontalNavigationEnabled
import com.nuvio.tv.ui.util.LocalRecompositionHighlighterEnabled
import com.nuvio.tv.ui.util.rememberDrawerItemFocusRequesters
import com.nuvio.tv.ui.util.rememberRawSvgPainter
import com.nuvio.tv.updater.UpdateViewModel
import com.nuvio.tv.updater.ui.UpdateBannerHost
import dagger.hilt.android.AndroidEntryPoint
import dev.chrisbanes.haze.HazeState
import dev.chrisbanes.haze.hazeSource
import java.util.Locale
import javax.inject.Inject
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch

val LocalSidebarExpanded = compositionLocalOf { false }
val LocalRootContentInset = compositionLocalOf { 0.dp }
val LocalContentFocusRequester = compositionLocalOf { FocusRequester.Default }

data class SplashBackground(
    val profileColorHex: String? = null,
    val backgroundUrl: String? = null,
    val backgroundCacheKey: String? = null,
    val skipGradient: Boolean = false,
    val brandWordmarkRes: Int? = null
)
val LocalSplashBackground = compositionLocalOf { SplashBackground() }

private const val SIDEBAR_AUTO_COLLAPSE_DELAY_MS = 3_000L
private const val SIDEBAR_FOCUS_RECOVERY_ATTEMPTS = 15

data class DrawerItem(
    val route: String,
    val label: String,
    val iconRes: Int? = null,
    val icon: ImageVector? = null
)

private data class MainUiPrefs(
    val theme: AppTheme = AppTheme.WHITE,
    val customThemeColors: CustomThemeColors = CustomThemeColors.Default,
    val memberAccess: MemberAccess = MemberAccess.None,
    val font: AppFont = AppFont.INTER,
    val amoledMode: Boolean = false,
    val amoledSurfacesMode: Boolean = false,
    val hasChosenLayout: Boolean? = null,
    val experienceMode: ExperienceMode? = null,
    val experienceModeLoaded: Boolean = false,
    val addonSetupSkipped: Boolean = false,
    val sidebarCollapsed: Boolean = false,
    val modernSidebarEnabled: Boolean = false,
    val modernSidebarGlass: SidebarGlass = SidebarGlass.NONE,
    val discoverLocation: DiscoverLocation? = null,
    val startupTab: com.nuvio.tv.domain.model.StartupTab = com.nuvio.tv.domain.model.StartupTab.HOME,
    val hideCalendar: Boolean = false,
    val smoothBringIntoViewEnabled: Boolean = true,
    val fastHorizontalNavigationEnabled: Boolean = false,
    val composeHighlighterEnabled: Boolean = false,
    val settingsUiStyle: SettingsUiStyle = SettingsUiStyle.CLASSIC,
    val cardDepthStyle: CardDepthStyle = CardDepthStyle(),
    val animationsEnabled: Boolean = true,
    val posterBorderStyle: com.nuvio.tv.domain.model.PosterBorderStyle = com.nuvio.tv.domain.model.PosterBorderStyle.Default,
    val landscapePosterMode: Boolean = false,
    val alwaysBackdropWithLogo: Boolean = false,
    val gpuOffscreenCompositingEnabled: Boolean = false
)

@AndroidEntryPoint
open class MainActivity : ComponentActivity() {

    @Inject
    lateinit var themeDataStore: ThemeDataStore

    @Inject
    lateinit var layoutPreferenceDataStore: LayoutPreferenceDataStore

    // [CUSTOM-HOOK: M17-CustomUiPrefs]
    @Inject
    lateinit var customUiPreferencesDataStore: com.nuvio.tv.data.local.custom.CustomUiPreferencesDataStore

    @Inject
    lateinit var experienceModeDataStore: ExperienceModeDataStore

    @Inject
    lateinit var memberAccessRepository: MemberAccessRepository

    @Inject
    lateinit var libraryRepository: dagger.Lazy<com.nuvio.tv.domain.repository.LibraryRepository>

    @Inject
    lateinit var addonRepository: AddonRepository

    @Inject
    lateinit var trackingProgressRefreshCoordinator: dagger.Lazy<TrackingProgressRefreshCoordinator>

    @Inject
    lateinit var startupSyncService: dagger.Lazy<StartupSyncService>

    @Inject
    lateinit var profileSyncService: dagger.Lazy<ProfileSyncService>

    @Inject
    lateinit var profileManager: ProfileManager

    @Inject
    lateinit var authManager: AuthManager

    @Inject
    lateinit var deviceSessionRegistration: dagger.Lazy<DeviceSessionRegistration>

    @Inject
    lateinit var authSessionNoticeDataStore: AuthSessionNoticeDataStore

    @Inject
    lateinit var appOnboardingDataStore: AppOnboardingDataStore

    @Inject
    lateinit var avatarRepository: dagger.Lazy<AvatarRepository>

    @Inject
    lateinit var profileBackgroundRepository: com.nuvio.tv.data.remote.supabase.ProfileBackgroundRepository

    @Inject
    lateinit var trailerPlayerPool: com.nuvio.tv.core.player.TrailerPlayerPool

    @Inject
    lateinit var backgroundTrailerController: com.nuvio.tv.core.player.BackgroundTrailerController

    @Inject
    lateinit var externalPlaybackTracker: dagger.Lazy<com.nuvio.tv.core.player.ExternalPlaybackTracker>

    @Inject
    lateinit var deepLinkHandler: dagger.Lazy<DeepLinkHandler>

    @Inject
    lateinit var trackingAddonConsentController: TrackingAddonConsentController

    @Inject
    lateinit var partyRepository: dagger.Lazy<PartyRepository>

    /*
     * Held in the activity, not in the player screen: the rewatch question has to survive navigation,
     * the way mobile holds it in `MainAppContent.kt`. `SimklRewatchConsentRepository` is a `@Singleton`
     * and not a `@HiltViewModel`, so it is injected into the activity, not taken from `hiltViewModel`.
     */
    @Inject
    lateinit var rewatchConsentRepository: SimklRewatchConsentRepository

    private val pendingDeepLinkUrl = MutableStateFlow<String?>(null)
    private val pendingLaunchIntent = MutableStateFlow<Intent?>(null)

    private lateinit var jankStats: JankStats

    /** Activity-level launcher for external video players. Survives all navigation changes. */
    private val externalPlayerLauncher = registerForActivityResult(
        com.nuvio.tv.core.player.ExternalPlayerResultContract()
    ) { result ->
        Log.d("MainActivity", "External player ActivityResult: $result")
        externalTrackerReady = true
        externalPlaybackTracker.get().onActivityResult(result)
    }

    /** True until the first onResume after onCreate completes. */
    private var isFirstResumeAfterCreate = false
    @Volatile
    private var periodicPullsActive = false
    @Volatile
    private var externalTrackerReady = false
    private var launchAnimation: LaunchAnimationState? = null

    @OptIn(ExperimentalTvMaterial3Api::class, ExperimentalFoundationApi::class)
    override fun attachBaseContext(newBase: Context) {
        val tag = LocaleCache.localeTag.takeIf { it != LocaleCache.UNSET }

        if (!tag.isNullOrEmpty()) {
            val locale = Locale.forLanguageTag(tag)
            Locale.setDefault(locale)
            val config = Configuration(newBase.resources.configuration)
            config.setLocale(locale)
            super.attachBaseContext(newBase.createConfigurationContext(config))
        } else {
            // Cache not ready yet (very early cold start) — use system locale
            // The IO coroutine in Application.onCreate will finish before any activity
            // is usually created, but if not, we just use system locale until next launch
            super.attachBaseContext(newBase)
        }
    }

    @OptIn(ExperimentalFoundationApi::class)
    override fun onCreate(savedInstanceState: Bundle?) {
        val (animationRes, iconRes) = theme.obtainStyledAttributes(
            intArrayOf(R.attr.launchAnimation, SplashR.attr.windowSplashScreenAnimatedIcon)
        ).use {
            it.getResourceId(0, 0) to it.getResourceId(1, R.drawable.ic_splash_logo)
        }
        val crystalSplashStyle = theme.obtainStyledAttributes(
            intArrayOf(R.attr.launchSplashStyle)
        ).use {
            CrystalSplashStyle.fromAttrValue(it.getInt(0, 0))
        }
        val splashScreen = installSplashScreen()
        super.onCreate(savedInstanceState)
        isFirstResumeAfterCreate = true
        window?.setBackgroundDrawable(ColorDrawable(android.graphics.Color.TRANSPARENT))

        PluginRuntimeHooks.onActivityCreate(this)

        window?.decorView?.post {
            val snapshot = com.nuvio.tv.core.player.DisplayCapabilities.detect(this)
            com.nuvio.tv.core.player.DisplayCapabilities.logSummary(snapshot)
        }

        // Extract extras set by the Continue Watching launcher channel preview programs.
        val isFreshLaunch = isFreshLaunchIntent(
            hasSavedInstanceState = savedInstanceState != null,
            intentFlags = intent?.flags ?: 0
        )
        val launchContentId = intent?.getStringExtra("contentId")?.takeIf { isFreshLaunch }
        val startupSplashCachedEnabled = getSharedPreferences("startup_splash", MODE_PRIVATE)
            .getBoolean("enabled", true)
        if (isFreshLaunch && launchContentId == null && (animationRes != 0 || crystalSplashStyle != null) &&
            intent?.action != Intent.ACTION_VIEW && intent?.data == null &&
            startupSplashCachedEnabled
        ) {
            launchAnimation = LaunchAnimationState(animationRes, iconRes, crystalSplashStyle)
            splashScreen.setOnExitAnimationListener { it.remove() }
        }
        val launchContentType = intent?.getStringExtra("contentType")
        val launchMode = intent?.getStringExtra("launchMode")
        val launchVideoId = intent?.getStringExtra("videoId")
        val launchName = intent?.getStringExtra("name")
        val launchPoster = intent?.getStringExtra("poster")
        val launchBackdrop = intent?.getStringExtra("backdrop")
        val launchLogo = intent?.getStringExtra("logo")
        val launchSeason = intent?.getIntExtra("season", -1)?.takeIf { it >= 0 }
        val launchEpisode = intent?.getIntExtra("episode", -1)?.takeIf { it >= 0 }
        val launchEpisodeTitle = intent?.getStringExtra("episodeTitle")
        captureDeepLinkIntent(intent)

        setContent {
            var hasSelectedProfileThisSession by rememberSaveable { mutableStateOf(false) }
            var startupSession by remember { mutableIntStateOf(0) }
            // Triggered immediately on profile click (before system confirms selection).
            var splashTriggered by remember { mutableStateOf(false) }
            // Overrides splash background with the currently focused profile
            // so the splash matches the profile selection background.
            var focusedSplashColor by remember { mutableStateOf<String?>(null) }
            var focusedSplashBgUrl by remember { mutableStateOf<String?>(null) }
            var focusedSplashCacheKey by remember { mutableStateOf<String?>(null) }
            var focusedSplashTheme by remember { mutableStateOf<AppTheme?>(null) }
            var onboardingCompletedThisSession by remember { mutableStateOf(false) }
            var onboardingProfileSyncInProgress by remember { mutableStateOf(false) }
            val hasSeenAuthQrFlow = remember(appOnboardingDataStore) {
                appOnboardingDataStore.hasSeenAuthQrOnFirstLaunch.map<Boolean, Boolean?> { it }
            }
            val hasSeenAuthQrOnFirstLaunch by hasSeenAuthQrFlow.collectAsState(initial = null)
            val authState by authManager.authState.collectAsState()
            val context = LocalContext.current

            LaunchedEffect(authSessionNoticeDataStore, context) {
                authSessionNoticeDataStore.pendingNotice.collect { notice ->
                    if (notice == StartupAuthNotice.NUVIO) {
                        Toast.makeText(
                            context,
                            context.getString(R.string.auth_notice_nuvio_logged_out),
                            Toast.LENGTH_LONG
                        ).show()
                        authSessionNoticeDataStore.consumeNotice(notice)
                    }
                }
            }

            val activeProfileId by profileManager.activeProfileId.collectAsState()
            val startupSplashEnabled by profileManager.startupSplashEnabled.collectAsState()
            val motionScale = rememberCoroutineScope().coroutineContext[MotionDurationScale]
            val intro = launchAnimation?.takeIf { startupSplashEnabled && motionScale?.scaleFactor != 0f }
            LaunchedEffect(intro) {
                if (intro == null) launchAnimation?.playing = false
            }
            val startupLoadingState = remember(activeProfileId, startupSession) { StartupLoadingState() }
            var postStartupReady by remember { mutableStateOf(false) }
            var externalTrackerBound by remember { mutableStateOf(externalTrackerReady) }
            LaunchedEffect(startupLoadingState.complete) {
                if (startupLoadingState.complete) {
                    postStartupReady = true
                }
            }
            LaunchedEffect(Unit) {
                kotlinx.coroutines.delay(3_000L)
                postStartupReady = true
            }
            LaunchedEffect(postStartupReady) {
                if (!postStartupReady) return@LaunchedEffect
                val tracker = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                    externalPlaybackTracker.get()
                }
                tracker.activityLauncher = externalPlayerLauncher
                externalTrackerReady = true
                externalTrackerBound = true
            }

            if (postStartupReady) {
                PartyEffects(partyRepository.get())
            }

            LaunchedEffect(hasSeenAuthQrOnFirstLaunch, authState) {
                if (hasSeenAuthQrOnFirstLaunch == false && authState is AuthState.FullAccount) {
                    appOnboardingDataStore.setHasSeenAuthQrOnFirstLaunch(true)
                    onboardingCompletedThisSession = true
                }
            }

            val profiles by profileManager.profiles.collectAsState()
            val hasEverSelectedProfile by profileManager.hasEverSelectedProfile.collectAsState()
            val rememberLastProfileEnabled by profileManager.rememberLastProfileEnabled.collectAsState()
            val activeProfile = remember(activeProfileId, profiles) {
                profiles.firstOrNull { it.id == activeProfileId }
            }
            var profilePinStates by remember { mutableStateOf<Map<Int, Boolean>>(emptyMap()) }

            LaunchedEffect(authState, profiles) {
                if (authState is AuthState.FullAccount) {
                    kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                        profileSyncService.get().pullProfileLockStates()
                    }
                        .onSuccess { profilePinStates = it }
                        .onFailure { profilePinStates = emptyMap() }
                } else {
                    profilePinStates = emptyMap()
                }
            }

            val activeProfileHasPin = remember(activeProfileId, profilePinStates) {
                profilePinStates[activeProfileId] == true
            }

            var profileSwitchedManually by remember { mutableStateOf(false) }
            val shouldAutoSelectProfile = rememberLastProfileEnabled &&
                hasEverSelectedProfile && !activeProfileHasPin &&
                !hasSelectedProfileThisSession && !profileSwitchedManually
            if (shouldAutoSelectProfile && !splashTriggered) {
                splashTriggered = true
                hasSelectedProfileThisSession = true
            }
            LaunchedEffect(shouldAutoSelectProfile) {
                if (shouldAutoSelectProfile) {
                    if (authManager.authState.value is AuthState.FullAccount) {
                        lifecycleScope.launch(kotlinx.coroutines.Dispatchers.IO) {
                            startupSyncService.get().requestWarmSyncIfNeeded()
                        }
                    }
                    // Preload profile background catalog so the splash can show it
                    activeProfile?.profileBackgroundId?.let {
                        profileBackgroundRepository.loadSelectedAndPreload(it)
                    }
                }
            }

            var avatarCatalog by remember { mutableStateOf(emptyList<com.nuvio.tv.data.remote.supabase.AvatarCatalogItem>()) }
            val avatarMemberAccess by memberAccessRepository.access.collectAsState()
            val hasProfileAvatarAccess = avatarMemberAccess.entitlements
                .includes(CosmeticEntitlement.PROFILE_AVATARS)

            LaunchedEffect(postStartupReady, hasProfileAvatarAccess) {
                if (!postStartupReady) return@LaunchedEffect
                avatarCatalog = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                    runCatching {
                        avatarRepository.get().getAvatarCatalog(hasProfileAvatarAccess)
                    }.getOrDefault(emptyList())
                }
            }

            val activeProfileAvatarImageUrl = remember(activeProfile, avatarCatalog) {
                activeProfile?.avatarUrl?.takeIf { it.isNotBlank() }
                    ?: activeProfile?.avatarId?.takeIf { avatarCatalog.isNotEmpty() }?.let {
                        avatarRepository.get().getAvatarImageUrl(it, avatarCatalog)
                    }
            }

            val mainUiPrefsFlow = remember(
                activeProfileId,
                startupSession,
                themeDataStore,
                layoutPreferenceDataStore,
                customUiPreferencesDataStore,
                experienceModeDataStore,
                memberAccessRepository
            ) {
                val activeThemeFlow = combine(
                    themeDataStore.themeSelection,
                    memberAccessRepository.access
                ) { selection, memberAccess ->
                    selection.copy(
                        theme = resolveAppTheme(selection.theme, memberAccess.entitlements),
                        customColors = resolveCustomThemeColors(selection.customColors, memberAccess.tier)
                    ) to memberAccess
                }
                // Group flows into two batches to reduce intermediate flow allocations.
                // Each batch uses a single combine() instead of chaining .combine() calls,
                // which avoids N intermediate flow objects and redundant emissions on startup.
                val themeAndExperienceFlow = combine(
                    activeThemeFlow,
                    themeDataStore.selectedFont,
                    themeDataStore.amoledMode,
                    themeDataStore.amoledSurfacesMode,
                    experienceModeDataStore.mode,
                ) { themeAndAccess, font, amoledMode, amoledSurfacesMode, experienceMode ->
                    MainUiPrefs(
                        theme = themeAndAccess.first.theme ?: AppTheme.WHITE,
                        customThemeColors = themeAndAccess.first.customColors,
                        memberAccess = themeAndAccess.second,
                        font = font,
                        amoledMode = amoledMode,
                        amoledSurfacesMode = amoledSurfacesMode,
                        experienceMode = experienceMode,
                        experienceModeLoaded = true,
                    )
                }
                val layoutAndFeaturesFlow = combine(
                    layoutPreferenceDataStore.hasChosenLayout,
                    layoutPreferenceDataStore.sidebarCollapsedByDefault,
                    layoutPreferenceDataStore.modernSidebarEnabled,
                    layoutPreferenceDataStore.modernSidebarGlass,
                    combine(
                        layoutPreferenceDataStore.discoverLocation,
                        layoutPreferenceDataStore.hideCalendar,
                        ::Pair
                    ),
                ) { hasChosenLayout, sidebarCollapsed, modernSidebarEnabled, modernSidebarGlass, (discoverLocation, hideCalendar) ->
                    MainUiPrefs(
                        hasChosenLayout = hasChosenLayout,
                        sidebarCollapsed = sidebarCollapsed,
                        modernSidebarEnabled = modernSidebarEnabled,
                        modernSidebarGlass = modernSidebarGlass,
                        discoverLocation = discoverLocation,
                        hideCalendar = hideCalendar,
                    )
                }
                val extraFeaturesFlow = combine(
                    experienceModeDataStore.addonSetupSkipped,
                    layoutPreferenceDataStore.smoothBringIntoViewEnabled,
                    layoutPreferenceDataStore.fastHorizontalNavigationEnabled,
                    layoutPreferenceDataStore.composeHighlighterEnabled,
                    themeDataStore.settingsUiStyle,
                ) { addonSetupSkipped, smoothBringIntoView, fastHorizontalNav, composeHighlighter, settingsUiStyle ->
                    MainUiPrefs(
                        addonSetupSkipped = addonSetupSkipped,
                        smoothBringIntoViewEnabled = smoothBringIntoView,
                        fastHorizontalNavigationEnabled = fastHorizontalNav,
                        composeHighlighterEnabled = composeHighlighter,
                        settingsUiStyle = settingsUiStyle,
                    )
                }
                val landscapePrefsFlow = combine(
                    layoutPreferenceDataStore.modernLandscapePostersEnabled,
                    layoutPreferenceDataStore.alwaysShowLandscapeClearlogo
                ) { landscape, backdropWithLogo -> landscape to backdropWithLogo }

                // [CUSTOM-HOOK: M17-CustomUiPrefs] Combine isolated fork UI preferences
                val customVisualPrefsFlow = combine(
                    customUiPreferencesDataStore.startupTab,
                    customUiPreferencesDataStore.animationsEnabled,
                    customUiPreferencesDataStore.posterBorderStyle,
                    customUiPreferencesDataStore.gpuOffscreenCompositingEnabled
                ) { startupTab, animationsEnabled, posterBorderStyle, gpuOffscreen ->
                    MainUiPrefs(
                        startupTab = startupTab,
                        animationsEnabled = animationsEnabled,
                        posterBorderStyle = posterBorderStyle,
                        gpuOffscreenCompositingEnabled = gpuOffscreen
                    )
                }

                combine(
                    themeAndExperienceFlow,
                    layoutAndFeaturesFlow,
                    extraFeaturesFlow,
                    combine(layoutPreferenceDataStore.cardDepthStyle, customVisualPrefsFlow, ::Pair),
                    landscapePrefsFlow
                ) { themePrefs, layoutPrefs, extraPrefs, (cardDepthStyle, customVisualPrefs), (landscapePosterMode, alwaysBackdropWithLogo) ->
                    themePrefs.copy(
                        hasChosenLayout = layoutPrefs.hasChosenLayout,
                        sidebarCollapsed = layoutPrefs.sidebarCollapsed,
                        modernSidebarEnabled = layoutPrefs.modernSidebarEnabled,
                        modernSidebarGlass = layoutPrefs.modernSidebarGlass,
                        discoverLocation = layoutPrefs.discoverLocation,
                        startupTab = customVisualPrefs.startupTab,
                        hideCalendar = layoutPrefs.hideCalendar,
                        addonSetupSkipped = extraPrefs.addonSetupSkipped,
                        smoothBringIntoViewEnabled = extraPrefs.smoothBringIntoViewEnabled,
                        fastHorizontalNavigationEnabled = extraPrefs.fastHorizontalNavigationEnabled,
                        composeHighlighterEnabled = extraPrefs.composeHighlighterEnabled,
                        settingsUiStyle = extraPrefs.settingsUiStyle,
                        cardDepthStyle = cardDepthStyle,
                        animationsEnabled = customVisualPrefs.animationsEnabled,
                        posterBorderStyle = customVisualPrefs.posterBorderStyle,
                        landscapePosterMode = landscapePosterMode,
                        alwaysBackdropWithLogo = alwaysBackdropWithLogo,
                        gpuOffscreenCompositingEnabled = customVisualPrefs.gpuOffscreenCompositingEnabled
                    )
                }
            }
            val mainUiPrefs by key(activeProfileId, startupSession) {
                mainUiPrefsFlow.collectAsState(initial = MainUiPrefs(hasChosenLayout = null))
            }
            val installedAddons by key(activeProfileId, startupSession) {
                remember(addonRepository) {
                    addonRepository.getInstalledAddons()
                }.collectAsState(initial = null)
            }
            val discoverLocation = mainUiPrefs.discoverLocation
            val hideCalendar = mainUiPrefs.hideCalendar

            NuvioTheme(
                appTheme = mainUiPrefs.theme,
                customThemeColors = mainUiPrefs.customThemeColors,
                appFont = mainUiPrefs.font,
                amoledMode = mainUiPrefs.amoledMode,
                amoledSurfacesMode = mainUiPrefs.amoledSurfacesMode,
                settingsUiStyle = mainUiPrefs.settingsUiStyle,
                // [CUSTOM-HOOK: M17-Theme]
                animationsEnabled = mainUiPrefs.animationsEnabled,
                posterBorderStyle = mainUiPrefs.posterBorderStyle
            ) {
                val defaultBringIntoViewSpec = LocalBringIntoViewSpec.current
                val bringIntoViewSpec = if (mainUiPrefs.smoothBringIntoViewEnabled) {
                    NuvioScrollDefaults.smoothScrollSpec
                } else {
                    defaultBringIntoViewSpec
                }
                val tvWindow = rememberTvWindowMetrics()
                val highlighterEnabled = BuildConfig.IS_DEBUG_BUILD && mainUiPrefs.composeHighlighterEnabled
                com.nuvio.tv.ui.util.RecompositionHighlighterFlag.enabled = highlighterEnabled
                // [CUSTOM-HOOK: M12-Leanback]
                val sharedLeanbackPool = com.nuvio.tv.ui.leanback.pool.rememberSharedLeanbackPool()
                val profileBgSelection = resolveProfileBackgroundSelection(
                    profile = activeProfile,
                    entitlements = mainUiPrefs.memberAccess.entitlements
                )
                val profileBgCatalog by profileBackgroundRepository.catalog.collectAsState()
                // Cache splash background in SharedPreferences so the splash
                // can show the correct background on cold start when
                // "remember last profile" skips the profile selection screen.
                val splashPrefs = remember {
                    context.getSharedPreferences("startup_splash", android.content.Context.MODE_PRIVATE)
                }
                val splashPreferencesReady = mainUiPrefs.hasChosenLayout != null && mainUiPrefs.experienceModeLoaded
                // [CUSTOM-HOOK: M13-Splash] Offload splashPrefs writes to Dispatchers.IO
                val resolvedProfileBgUrl = remember(profileBgSelection, profileBgCatalog) {
                    when (profileBgSelection) {
                        is ProfileBackgroundSelection.Custom -> profileBgSelection.url
                        is ProfileBackgroundSelection.Catalog -> {
                            profileBgCatalog.firstOrNull { it.id == profileBgSelection.id }
                                ?.imageFile?.toURI()?.toString()
                        }
                        else -> null
                    }
                }
                LaunchedEffect(
                    splashPreferencesReady,
                    activeProfileId,
                    activeProfile,
                    profileBgSelection,
                    resolvedProfileBgUrl,
                    mainUiPrefs.theme,
                    startupSplashEnabled
                ) {
                    if (!splashPreferencesReady) return@LaunchedEffect
                    val colorHex = activeProfile?.avatarColorHex
                    val activeTheme = mainUiPrefs.theme
                    kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                        val editor = splashPrefs.edit()
                        editor.putBoolean("enabled", startupSplashEnabled)
                        if (colorHex != null) {
                            editor.putString("color_$activeProfileId", colorHex)
                        }
                        if (resolvedProfileBgUrl != null) {
                            editor.putString("bg_url_$activeProfileId", resolvedProfileBgUrl)
                        } else if (profileBgSelection == null && activeProfile != null) {
                            editor.remove("bg_url_$activeProfileId")
                        }
                        if (activeTheme != AppTheme.WHITE) {
                            editor.putString("theme_$activeProfileId", activeTheme.name)
                        } else {
                            editor.remove("theme_$activeProfileId")
                        }
                        editor.apply()
                    }
                }
                val splashBackground = remember(
                    profileBgSelection, profileBgCatalog, resolvedProfileBgUrl, activeProfile, activeProfileId,
                    focusedSplashColor, focusedSplashBgUrl, focusedSplashCacheKey,
                    focusedSplashTheme, splashPreferencesReady, mainUiPrefs.theme
                ) {
                    val colorHex = activeProfile?.avatarColorHex
                    val activeTheme = mainUiPrefs.theme
                    val hasFocusedOverride = focusedSplashColor != null
                    val fallbackColor = if (colorHex == null && !hasFocusedOverride) splashPrefs.getString("color_$activeProfileId", null) else null
                    val fallbackBg = if (
                        resolvedProfileBgUrl == null && !hasFocusedOverride && (!splashPreferencesReady || profileBgSelection != null)
                    ) splashPrefs.getString("bg_url_$activeProfileId", null) else null
                    val resolvedBgUrl = if (hasFocusedOverride) focusedSplashBgUrl else (resolvedProfileBgUrl ?: fallbackBg)
                    val skipGradient = !hasFocusedOverride && resolvedBgUrl == null &&
                        profileBgSelection is ProfileBackgroundSelection.Catalog
                    // Resolve branded logo: focused theme (profile screen) > active theme > cached theme > default
                    val resolvedTheme = focusedSplashTheme
                        ?: activeTheme.takeIf { splashPreferencesReady }
                        ?: splashPrefs.getString("theme_$activeProfileId", null)
                            ?.let { name -> AppTheme.entries.firstOrNull { it.name == name } }
                        ?: AppTheme.WHITE
                    SplashBackground(
                        profileColorHex = if (hasFocusedOverride) focusedSplashColor else (colorHex ?: fallbackColor),
                        backgroundUrl = resolvedBgUrl,
                        backgroundCacheKey = if (hasFocusedOverride) focusedSplashCacheKey else when (profileBgSelection) {
                            is ProfileBackgroundSelection.Catalog -> profileBgCatalog
                                .firstOrNull { it.id == profileBgSelection.id }
                                ?.let { "profile-background-${it.id}-v${it.assetVersion}" }
                            is ProfileBackgroundSelection.Custom -> "custom-profile-background-${profileBgSelection.url}"
                            null -> null
                        },
                        skipGradient = skipGradient,
                        brandWordmarkRes = resolvedTheme.brandWordmarkResource
                    )
                }
                @OptIn(kotlinx.coroutines.ExperimentalCoroutinesApi::class)
                val libraryMembershipLookup = remember {
                    val noLibraryMembership = com.nuvio.tv.core.tracking.LibraryMembershipLookup { _, _ -> false }
                    layoutPreferenceDataStore.showLibraryBadge
                        .distinctUntilChanged()
                        .flatMapLatest { showLibraryBadge ->
                            if (showLibraryBadge) libraryRepository.get().membershipLookup else flowOf(noLibraryMembership)
                        }
                }.collectAsState(initial = com.nuvio.tv.core.tracking.LibraryMembershipLookup { _, _ -> false })
                CompositionLocalProvider(
                    com.nuvio.tv.ui.components.LocalLibraryMembershipLookup provides libraryMembershipLookup,
                    LocalDensity provides tvWindow.density,
                    LocalConfiguration provides tvWindow.configuration,
                    LocalBringIntoViewSpec provides bringIntoViewSpec,
                    LocalFastHorizontalNavigationEnabled provides mainUiPrefs.fastHorizontalNavigationEnabled,
                    LocalRecompositionHighlighterEnabled provides highlighterEnabled,
                    LocalCardDepthStyle provides mainUiPrefs.cardDepthStyle,
                    LocalLandscapePosterMode provides mainUiPrefs.landscapePosterMode,
                    LocalAlwaysBackdropWithLogo provides mainUiPrefs.alwaysBackdropWithLogo,
                    LocalMemberAccess provides mainUiPrefs.memberAccess,
                    LocalAmbientIdleController provides ambientIdleController,
                    com.nuvio.tv.core.player.LocalTrailerPlayerPool provides trailerPlayerPool,
                    com.nuvio.tv.core.player.LocalBackgroundTrailerController provides backgroundTrailerController,
                    LocalSplashBackground provides splashBackground,
                    LocalStartupLoadingState provides startupLoadingState,
                    LocalStartupSplashEnabled provides startupSplashEnabled,
                    // [CUSTOM-HOOK: M12-Leanback]
                    com.nuvio.tv.ui.components.LocalGpuOffscreenCompositing provides mainUiPrefs.gpuOffscreenCompositingEnabled,
                    com.nuvio.tv.ui.leanback.pool.LocalLeanbackRecycledViewPool provides sharedLeanbackPool
                ) {
                val transparentPlayerBackdrop = PlayerWindowBackdrop.isTransparentRequested
                Surface(
                    modifier = Modifier.fillMaxSize(),
                    shape = RectangleShape,
                    colors = SurfaceDefaults.colors(
                        containerColor = if (transparentPlayerBackdrop) {
                            Color.Transparent
                        } else {
                            NuvioTheme.colors.Background
                        },
                        contentColor = contentColorFor(NuvioTheme.colors.Background)
                    )
                ) {
                    // Wrap everything in a Box. This prevents any black flash between
                    // profile selection and the home content
                    Box(modifier = Modifier.fillMaxSize().onPreviewKeyEvent {
                        intro?.playing == true && it.key != Key.Back
                    }) {

                    // [CUSTOM-HOOK: M13-Splash] Let the hardware video splash draw Frame 0 immediately
                    // before mounting the heavy Home/NavHost Compose tree underneath it (applies to all 9 MP4 splashes).
                    val effectiveIntro = if (NuvioTheme.animationsEnabled) intro else null
                    var appContentAllowed by remember(effectiveIntro) {
                        mutableStateOf(effectiveIntro == null || effectiveIntro.firstFrameRendered.isCompleted)
                    }
                    LaunchedEffect(effectiveIntro) {
                        if (effectiveIntro == null) {
                            appContentAllowed = true
                            return@LaunchedEffect
                        }
                        kotlinx.coroutines.withTimeoutOrNull(750L) {
                            effectiveIntro.firstFrameRendered.await()
                        }
                        appContentAllowed = true
                    }

                    var startupDestination = StartupDestination.Loading
                    val surfaceContentReady = appContentAllowed &&
                        hasSeenAuthQrOnFirstLaunch != null &&
                        authState !is AuthState.Loading

                    if (!surfaceContentReady) {
                        // Still loading auth state; nothing to show yet.
                    } else if (
                        hasSeenAuthQrOnFirstLaunch == false &&
                        authState !is AuthState.FullAccount &&
                        !onboardingCompletedThisSession
                    ) {
                        startupDestination = StartupDestination.Setup
                        AuthQrSignInScreen(
                            onBackPress = { finish() },
                            onContinue = {
                                lifecycleScope.launch {
                                    val shouldRunRemoteOnboardingSync =
                                        authManager.authState.value is AuthState.FullAccount

                                    if (shouldRunRemoteOnboardingSync) {
                                        if (onboardingProfileSyncInProgress) return@launch
                                        onboardingProfileSyncInProgress = true
                                        val maxAttempts = 3
                                        var synced = false
                                        for (attempt in 0 until maxAttempts) {
                                            val result = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                                                profileSyncService.get().pullFromRemote()
                                            }
                                            if (result.isSuccess) {
                                                synced = true
                                                break
                                            }
                                            if (attempt < maxAttempts - 1) {
                                                delay(1_000)
                                            }
                                        }
                                        if (!synced) {
                                            android.util.Log.w(
                                                "MainActivity",
                                                "Onboarding profile sync failed after retries; continuing"
                                            )
                                        }
                                    }
                                    appOnboardingDataStore.setHasSeenAuthQrOnFirstLaunch(true)
                                    onboardingCompletedThisSession = true
                                    onboardingProfileSyncInProgress = false
                                }
                                if (authManager.authState.value is AuthState.FullAccount) {
                                    lifecycleScope.launch(kotlinx.coroutines.Dispatchers.IO) {
                                        startupSyncService.get().requestSyncNow()
                                    }
                                }
                            }
                        )
                    } else {

                    val shouldShowProfileSelection =
                        !hasSelectedProfileThisSession && (profiles.size > 1 || activeProfileHasPin)

                    if (shouldShowProfileSelection) {
                        startupDestination = if (splashTriggered) StartupDestination.Loading else StartupDestination.ProfileSelection
                        ProfileSelectionScreen(
                            onProfileClicked = {
                                splashTriggered = true
                            },
                            onProfileSelectionFailed = {
                                splashTriggered = false
                            },
                            onProfileFocusChanged = { colorHex, bgUrl, cacheKey ->
                                if (!splashTriggered) {
                                    focusedSplashColor = colorHex
                                    focusedSplashBgUrl = bgUrl
                                    focusedSplashCacheKey = cacheKey
                                }
                            },
                            onProfileThemeFocused = { theme ->
                                if (!splashTriggered) {
                                    focusedSplashTheme = theme
                                }
                            },
                            onProfileSelected = {
                                hasSelectedProfileThisSession = true
                                if (authManager.authState.value is AuthState.FullAccount) {
                                    lifecycleScope.launch(kotlinx.coroutines.Dispatchers.IO) {
                                        startupSyncService.get().requestSyncNow()
                                    }
                                }
                            }
                        )
                    } else {

                    val layoutChosen = mainUiPrefs.hasChosenLayout
                    val prefsLoading = layoutChosen == null || !mainUiPrefs.experienceModeLoaded || installedAddons == null
                    if (!prefsLoading) {
                    val effectiveExperienceMode = mainUiPrefs.experienceMode
                        ?: if (layoutChosen) ExperienceMode.ADVANCED else null
                    val needsExperienceSelection = effectiveExperienceMode == null
                    val needsEssentialAddonSetup =
                        effectiveExperienceMode == ExperienceMode.ESSENTIAL &&
                            installedAddons.orEmpty().isEmpty() &&
                            !mainUiPrefs.addonSetupSkipped
                    val pendingDeepLink by pendingDeepLinkUrl.collectAsState()

                    LaunchedEffect(pendingDeepLink) {
                        val url = pendingDeepLink ?: return@LaunchedEffect
                        val deepLink = DeepLinkParser.parse(url)
                        if (deepLink is AppDeepLink.AddonInstall && (needsEssentialAddonSetup || !layoutChosen)) {
                            Toast.makeText(context, context.getString(R.string.addon_installing), Toast.LENGTH_SHORT).show()
                            val installResult = deepLinkHandler.get().installAddon(deepLink.manifestUrl)
                            if (pendingDeepLinkUrl.value == url) {
                                pendingDeepLinkUrl.value = null
                            }
                            if (installResult !is DeepLinkInstallResult.ConsentRequired) {
                                Toast.makeText(context, installResult.message, Toast.LENGTH_LONG).show()
                            }
                        }
                    }

                    val pendingTrackingInstall by trackingAddonConsentController.pending.collectAsState()
                    pendingTrackingInstall?.let { pending ->
                        TrackingAddonConsentDialog(
                            addonName = pending.addon.displayName.ifBlank { pending.addon.baseUrl },
                            onInstall = {
                                lifecycleScope.launch {
                                    val installed = trackingAddonConsentController.install() ?: return@launch
                                    Toast.makeText(
                                        context,
                                        context.getString(
                                            R.string.addon_install_success,
                                            installed.displayName.ifBlank { installed.baseUrl }
                                        ),
                                        Toast.LENGTH_LONG
                                    ).show()
                                }
                            },
                            onDismiss = trackingAddonConsentController::dismiss
                        )
                    }

                    if (needsEssentialAddonSetup) {
                        startupDestination = StartupDestination.Setup
                        EssentialAddonSetupScreen(
                            onSkip = {
                                lifecycleScope.launch {
                                    experienceModeDataStore.setAddonSetupSkipped(true)
                                }
                            }
                        )
                    } else {
                    val sidebarCollapsed = mainUiPrefs.sidebarCollapsed
                    val modernSidebarEnabled = mainUiPrefs.modernSidebarEnabled
                    val hideBuiltInHeadersForFloatingPill = modernSidebarEnabled && !sidebarCollapsed

                    // [CUSTOM-HOOK: M03-LiveTv] Decoupled drawer flag via FastShellHooks
                    val showLiveTvInDrawer by remember { FastShellHooks.isLiveTvNavEnabledFlow() }.collectAsState()

                    val startDestination = when {
                        needsExperienceSelection -> Screen.ExperienceModeSelection.route
                        layoutChosen -> when (mainUiPrefs.startupTab) {
                            com.nuvio.tv.domain.model.StartupTab.LIVE_TV ->
                                if (showLiveTvInDrawer) Screen.LiveTv.route else Screen.Home.route
                            com.nuvio.tv.domain.model.StartupTab.DISCOVER ->
                                if (discoverLocation == DiscoverLocation.IN_SIDEBAR) Screen.Discover.route else Screen.Home.route
                            com.nuvio.tv.domain.model.StartupTab.SEARCH -> Screen.Search.route
                            com.nuvio.tv.domain.model.StartupTab.LIBRARY -> Screen.Library.route
                            com.nuvio.tv.domain.model.StartupTab.HOME -> Screen.Home.route
                        }
                        else -> Screen.LayoutSelection.route
                    }
                    val navController = rememberNavController()
                    val navViewModelStoreOwner = rememberNavSessionViewModelStoreOwner(navController)
                    var optimisticRoute by remember { mutableStateOf<String?>(null) }
                    val navBackStackEntry by navController.currentBackStackEntryAsState()
                    val actualRoute = navBackStackEntry?.destination?.route
                    val currentRoute = optimisticRoute ?: actualRoute
                    startupDestination = startupDestinationForRoute(actualRoute ?: startDestination)

                    LaunchedEffect(actualRoute) {
                        optimisticRoute = null
                        ambientIdleController.onInteraction()
                    }

                    // The player and home are routes inside this activity, so leaving the
                    // player or returning home never reaches onResume. Ask for the same
                    // throttled watch state pull a foreground return gets.
                    LaunchedEffect(navController) {
                        var previousRoute: String? = null
                        navController.currentBackStackEntryFlow.collect { entry ->
                            val route = entry.destination.route
                            if (route == previousRoute) return@collect
                            val leftPlayer = previousRoute == Screen.Player.route
                            val returnedHome = previousRoute != null && route == Screen.Home.route
                            if (leftPlayer || returnedHome) {
                                lifecycleScope.launch(kotlinx.coroutines.Dispatchers.IO) {
                                    startupSyncService.get().requestNavigationSync()
                                }
                            }
                            previousRoute = route
                        }
                    }

                    // Auto-play next episode for EXTERNAL players: the tracker resolves the
                    // next episode and we navigate into the same Screen.Stream auto-play route
                    // the internal onPlaybackEnded path uses. Collected from the root composable
                    // so it survives StreamScreen's self-pop and a process kill (metadata is
                    // recovered from disk and the event replayed).
                    LaunchedEffect(navController, externalTrackerBound) {
                        if (!externalTrackerBound) return@LaunchedEffect
                        val tracker = externalPlaybackTracker.get()
                        tracker.autoPlayNext.collect { next ->
                            if (!tracker.claimAutoPlayNextNavigation(next)) {
                                return@collect
                            }
                            Log.d(
                                "MainActivity",
                                "autoPlayNext received: S${next.nextSeason}E${next.nextEpisode} " +
                                    "videoId=${next.nextVideoId}; navigating to Stream"
                            )
                            navController.navigate(
                                Screen.Stream.createRoute(
                                    videoId = next.nextVideoId,
                                    contentType = next.contentType,
                                    title = next.contentName,
                                    poster = next.poster,
                                    backdrop = next.backdrop,
                                    logo = next.logo,
                                    season = next.nextSeason,
                                    episode = next.nextEpisode,
                                    year = next.year,
                                    contentId = next.contentId,
                                    contentName = next.contentName,
                                    returnToDetailOnBack = next.contentType.equals("series", ignoreCase = true),
                                    profileId = next.profileId
                                )
                            ) {
                                // Replace any lingering Stream screen (e.g. the previous
                                // episode's, restored from the backstack after a process restart).
                                popUpTo(Screen.Stream.route) { inclusive = true }
                                launchSingleTop = true
                            }
                        }
                    }

                    // Navigate to content when launched from the Continue Watching channel row.
                    LaunchedEffect(navController) {
                        if (launchContentId != null && launchContentType != null && layoutChosen) {
                            if (launchMode == "stream" && launchVideoId != null && launchName != null) {
                                navController.navigate(
                                    Screen.Stream.createRoute(
                                        videoId = launchVideoId,
                                        contentType = launchContentType,
                                        title = launchName,
                                        poster = launchPoster,
                                        backdrop = launchBackdrop,
                                        logo = launchLogo,
                                        season = launchSeason,
                                        episode = launchEpisode,
                                        episodeName = launchEpisodeTitle,
                                        contentId = launchContentId,
                                        contentName = launchName,
                                        returnToDetailOnBack = launchContentType.equals("series", ignoreCase = true),
                                        returnToHomeOnBack = true
                                    )
                                )
                            } else {
                                navController.navigate(
                                    Screen.Detail.createRoute(
                                        itemId = launchContentId,
                                        itemType = launchContentType
                                    )
                                )
                            }
                        }
                    }

                    val pendingLaunch by pendingLaunchIntent.collectAsState()
                    LaunchedEffect(navController, layoutChosen, pendingLaunch) {
                        val intent = pendingLaunch ?: return@LaunchedEffect
                        if (!layoutChosen) return@LaunchedEffect
                        pendingLaunchIntent.value = null
                        val contentId = intent.getStringExtra("contentId") ?: return@LaunchedEffect
                        val contentType = intent.getStringExtra("contentType") ?: return@LaunchedEffect
                        val videoId = intent.getStringExtra("videoId")
                        val name = intent.getStringExtra("name")
                        if (videoId != null && name != null) {
                            navController.navigate(
                                Screen.Stream.createRoute(
                                    videoId = videoId,
                                    contentType = contentType,
                                    title = name,
                                    poster = intent.getStringExtra("poster"),
                                    backdrop = intent.getStringExtra("backdrop"),
                                    logo = intent.getStringExtra("logo"),
                                    season = intent.getIntExtra("season", -1).takeIf { it >= 0 },
                                    episode = intent.getIntExtra("episode", -1).takeIf { it >= 0 },
                                    episodeName = intent.getStringExtra("episodeTitle"),
                                    contentId = contentId,
                                    contentName = name,
                                    returnToDetailOnBack = contentType.equals("series", ignoreCase = true),
                                    returnToHomeOnBack = true
                                )
                            )
                        } else {
                            navController.navigate(
                                Screen.Detail.createRoute(
                                    itemId = contentId,
                                    itemType = contentType
                                )
                            )
                        }
                    }

                    LaunchedEffect(navController, layoutChosen, pendingDeepLink) {
                        val url = pendingDeepLink ?: return@LaunchedEffect
                        if (!layoutChosen) return@LaunchedEffect
                        when (val deepLink = DeepLinkParser.parse(url)) {
                            is AppDeepLink.Meta -> {
                                pendingDeepLinkUrl.value = null
                                navController.navigate(
                                    Screen.Detail.createRoute(
                                        itemId = deepLink.id,
                                        itemType = deepLink.type
                                    )
                                ) {
                                    launchSingleTop = true
                                }
                            }
                            is AppDeepLink.Party -> {
                                pendingDeepLinkUrl.value = null
                                navController.navigate(Screen.WatchParty.createRoute(deepLink.code)) {
                                    launchSingleTop = true
                                }
                            }
                            is AppDeepLink.LiveTv -> {
                                pendingDeepLinkUrl.value = null
                                if (deepLink.hasChannelTarget) {
                                    LiveTvRepository.requestChannelDeepLink(
                                        LiveTvChannelDeepLinkRequest(
                                            channel = deepLink.channel,
                                            id = deepLink.id,
                                            tvgId = deepLink.tvgId,
                                            name = deepLink.name,
                                            streamUrl = deepLink.streamUrl,
                                            playlist = deepLink.playlist,
                                            fullscreen = deepLink.fullscreen,
                                        )
                                    )
                                }
                                navController.navigate(Screen.LiveTv.route) {
                                    launchSingleTop = true
                                }
                            }
                            is AppDeepLink.AddonInstall -> {
                                navController.navigate(Screen.AddonManager.route) {
                                    launchSingleTop = true
                                }
                                Toast.makeText(context, context.getString(R.string.addon_installing), Toast.LENGTH_SHORT).show()
                                val installResult = deepLinkHandler.get().installAddon(deepLink.manifestUrl)
                                if (pendingDeepLinkUrl.value == url) {
                                    pendingDeepLinkUrl.value = null
                                }
                                if (installResult !is DeepLinkInstallResult.ConsentRequired) {
                                    Toast.makeText(context, installResult.message, Toast.LENGTH_LONG).show()
                                }
                            }
                            null -> {
                                pendingDeepLinkUrl.value = null
                            }
                        }
                    }

                    val view = LocalView.current
                    LaunchedEffect(currentRoute) {
                        val holder = PerformanceMetricsState.getHolderForHierarchy(view)
                        if (currentRoute != null) {
                            holder.state?.putState("Screen", currentRoute)
                        }
                    }

                    LaunchedEffect(discoverLocation, currentRoute) {
                        if (discoverLocation == null) return@LaunchedEffect
                        val onDiscoverRoute = currentRoute == Screen.Discover.route ||
                            currentRoute?.startsWith("${Screen.Discover.route}/") == true
                        if (discoverLocation == DiscoverLocation.OFF && onDiscoverRoute) {
                            navController.navigate(Screen.Home.route) {
                                popUpTo(navController.graph.startDestinationId) { saveState = false }
                                launchSingleTop = true
                            }
                        }
                    }

                    LaunchedEffect(hideCalendar, currentRoute) {
                        if (hideCalendar && currentRoute == Screen.Calendar.route) {
                            navController.navigate(Screen.Home.route) {
                                popUpTo(navController.graph.startDestinationId) { saveState = false }
                                launchSingleTop = true
                            }
                        }
                    }

                    val rootRoutes = remember(discoverLocation, showLiveTvInDrawer, hideCalendar) {
                        buildSet {
                            add(Screen.Home.route)
                            // [CUSTOM-HOOK: M03-LiveTv]
                            if (showLiveTvInDrawer) {
                                add(Screen.LiveTv.route)
                            }
                            add(Screen.Search.route)
                            add(Screen.Library.route)
                            if (!hideCalendar) {
                                add(Screen.Calendar.route)
                            }
                            add(Screen.Settings.route)
                            if (discoverLocation == DiscoverLocation.IN_SIDEBAR) {
                                add(Screen.Discover.route)
                            }
                        }
                    }

                    val strNavHome = stringResource(R.string.nav_home)
                    val strNavDiscover = stringResource(R.string.nav_discover)
                    val strNavSearch = stringResource(R.string.nav_search)
                    val strNavLibrary = stringResource(R.string.nav_library)
                    val strNavCalendar = stringResource(R.string.nav_calendar)
                    val strNavSettings = stringResource(R.string.nav_settings)
                    // [CUSTOM-HOOK: M03-LiveTv]
                    val strNavLiveTv = stringResource(R.string.nav_livetv)
                    val drawerItems = remember(
                        strNavHome,
                        strNavDiscover,
                        strNavSearch,
                        strNavLibrary,
                        strNavCalendar,
                        strNavSettings,
                        strNavLiveTv,
                        showLiveTvInDrawer,
                        discoverLocation,
                        hideCalendar
                    ) {
                        buildList {
                            add(
                                DrawerItem(
                                    route = Screen.Home.route,
                                    label = strNavHome,
                                    icon = Icons.Default.Home
                                )
                            )
                            if (discoverLocation == DiscoverLocation.IN_SIDEBAR) {
                                add(
                                    DrawerItem(
                                        route = Screen.Discover.route,
                                        label = strNavDiscover,
                                        icon = Icons.Default.Explore
                                    )
                                )
                            }
                            // [CUSTOM-HOOK: M03-LiveTv]
                            if (showLiveTvInDrawer) {
                                add(
                                    DrawerItem(
                                        route = Screen.LiveTv.route,
                                        label = strNavLiveTv,
                                        icon = Icons.Default.LiveTv
                                    )
                                )
                            }
                            add(
                                DrawerItem(
                                    route = Screen.Search.route,
                                    label = strNavSearch,
                                    iconRes = R.raw.sidebar_search
                                )
                            )
                            add(
                                DrawerItem(
                                    route = Screen.Library.route,
                                    label = strNavLibrary,
                                    iconRes = R.raw.sidebar_library
                                )
                            )
                            if (!hideCalendar) {
                                add(
                                    DrawerItem(
                                        route = Screen.Calendar.route,
                                        label = strNavCalendar,
                                        icon = Icons.Default.CalendarMonth
                                    )
                                )
                            }
                            add(
                                DrawerItem(
                                    route = Screen.Settings.route,
                                    label = strNavSettings,
                                    iconRes = R.raw.sidebar_settings
                                )
                            )
                        }
                    }
                    val selectedDrawerRoute = drawerItems.firstOrNull { item ->
                        currentRoute == item.route || currentRoute?.startsWith("${item.route}/") == true
                    }?.route
                    val selectedDrawerItem = drawerItems.firstOrNull { it.route == selectedDrawerRoute } ?: drawerItems.first()

                    val confirmExitEnabled by profileManager.confirmExitEnabled.collectAsState()
                    var backPressedOnce by remember { mutableStateOf(false) }
                    var lastBackExitAtMs by remember { mutableLongStateOf(0L) }
                    LaunchedEffect(backPressedOnce) {
                        if (backPressedOnce) {
                            delay(2000L)
                            backPressedOnce = false
                        }
                    }
                    val handleExitApp: () -> Unit = {
                        val nowMs = android.os.SystemClock.elapsedRealtime()
                        if (backPressedOnce && (nowMs - lastBackExitAtMs) <= 2000L) {
                            finishAffinity()
                            finishAndRemoveTask()
                            if (confirmExitEnabled) {
                                // Kill the process to free RAM on low-memory devices.
                                android.os.Process.killProcess(android.os.Process.myPid())
                            }
                        } else {
                            backPressedOnce = true
                            lastBackExitAtMs = nowMs
                            Toast.makeText(this@MainActivity, getString(R.string.confirm_exit_toast), Toast.LENGTH_SHORT).show()
                        }
                    }

                    val updateViewModel: UpdateViewModel = hiltViewModel(this@MainActivity)
                    val updateState by updateViewModel.uiState.collectAsState()
                    val updateBannerState = updateState.copy(
                        showBanner = updateState.showBanner && currentRoute?.startsWith("player/") != true
                    )

                    // [CUSTOM-HOOK: M13-NativeSidebar]
                    val contentFocusRequester = remember { FocusRequester() }
                    val updateBannerActionFocusRequester = remember { FocusRequester() }
                    val requestUpdateBannerFocus = remember(updateBannerState.showBanner) {
                        if (updateBannerState.showBanner) {
                            {
                                runCatching {
                                    updateBannerActionFocusRequester.requestFocus()
                                    true
                                }.getOrDefault(false)
                            }
                        } else null
                    }

                    CompositionLocalProvider(
                        LocalRequestUpdateBannerFocus provides requestUpdateBannerFocus,
                        LocalContentFocusRequester provides contentFocusRequester
                    ) {
                    UpdateBannerHost(
                        state = updateBannerState,
                        // [CUSTOM-HOOK: M15-Updater]
                        actionFocusRequester = updateBannerActionFocusRequester,
                        contentFocusRequester = contentFocusRequester,
                        onDismissBanner = updateViewModel::dismissBanner,
                        onDownload = updateViewModel::downloadUpdate,
                        onInstall = updateViewModel::installUpdateOrRequestPermission,
                        onConfirmOptimizedInstall = updateViewModel::confirmOptimizedInstall,
                        onUseSystemInstaller = updateViewModel::installWithSystemInstaller,
                        onDismissOptimizedInstallNotice = updateViewModel::dismissOptimizedInstallNotice,
                        onDismissUnknownSources = updateViewModel::dismissUnknownSourcesDialog,
                        onOpenUnknownSources = updateViewModel::openUnknownSourcesSettings,
                        onFeedbackShown = updateViewModel::consumeFeedbackMessage
                    ) {
                        val handleSwitchProfile = {
                            startupSession++
                            splashTriggered = false
                            profileSwitchedManually = true
                            focusedSplashColor = null
                            focusedSplashBgUrl = null
                            focusedSplashCacheKey = null
                            focusedSplashTheme = null
                            hasSelectedProfileThisSession = false
                        }
                        Box(modifier = Modifier.fillMaxSize()) {
                            CompositionLocalProvider(LocalNavViewModelStoreOwner provides navViewModelStoreOwner) {
                                // [CUSTOM-HOOK: M13-UnifiedSidebar] Single unified 60fps Compose focus tree
                                if (modernSidebarEnabled) {
                                    ModernSidebarScaffold(
                                        contentFocusRequester = contentFocusRequester,
                                        longPressBackHeld = longPressBackHeld,
                                        navController = navController,
                                        startDestination = startDestination,
                                        currentRoute = currentRoute,
                                        rootRoutes = rootRoutes,
                                        drawerItems = drawerItems,
                                        selectedDrawerRoute = selectedDrawerRoute,
                                        selectedDrawerItem = selectedDrawerItem,
                                        sidebarCollapsed = sidebarCollapsed,
                                        modernSidebarGlass = mainUiPrefs.modernSidebarGlass,
                                        hideBuiltInHeaders = hideBuiltInHeadersForFloatingPill,
                                        activeProfileName = activeProfile?.name ?: "",
                                        activeProfileColorHex = activeProfile?.avatarColorHex ?: "#1E88E5",
                                        activeProfileAvatarImageUrl = activeProfileAvatarImageUrl,
                                        showProfileSelector = profiles.size > 1,
                                        onSwitchProfile = handleSwitchProfile,
                                        onNavigate = { optimisticRoute = it },
                                        onExitApp = handleExitApp
                                    )
                                } else {
                                    LegacySidebarScaffold(
                                        contentFocusRequester = contentFocusRequester,
                                        longPressBackHeld = longPressBackHeld,
                                        navController = navController,
                                        startDestination = startDestination,
                                        currentRoute = currentRoute,
                                        rootRoutes = rootRoutes,
                                        drawerItems = drawerItems,
                                        selectedDrawerRoute = selectedDrawerRoute,
                                        sidebarCollapsed = sidebarCollapsed,
                                        hideBuiltInHeaders = false,
                                        activeProfileName = activeProfile?.name ?: "",
                                        activeProfileColorHex = activeProfile?.avatarColorHex ?: "#1E88E5",
                                        activeProfileAvatarImageUrl = activeProfileAvatarImageUrl,
                                        showProfileSelector = profiles.size > 1,
                                        onSwitchProfile = handleSwitchProfile,
                                        onNavigate = { optimisticRoute = it },
                                        onExitApp = handleExitApp
                                    )
                                }
                            }

                            val autoNextOverlay by remember(externalTrackerBound) {
                                if (externalTrackerBound) externalPlaybackTracker.get().autoNextOverlay
                                else flowOf(null)
                            }.collectAsState(initial = null)
                            autoNextOverlay?.let { ov ->
                                com.nuvio.tv.ui.screens.player.LoadingOverlay(
                                    visible = true,
                                    backdropUrl = ov.backdrop,
                                    logoUrl = ov.logo,
                                    title = ov.title,
                                    message = ov.message ?: stringResource(R.string.external_auto_next_loading),
                                    progress = ov.progress,
                                    modifier = Modifier.fillMaxSize()
                                )
                            }


                            val isTrailerPlaying by trailerPlayerPool.isTrailerPlaying.collectAsState()
                            // [CUSTOM-HOOK: M14-Ambient]
                            val isAmbientShowing by ambientIdleController.isShowing.collectAsState()
                            LaunchedEffect(isTrailerPlaying, isAmbientShowing) {
                                if (!isTrailerPlaying && !isAmbientShowing) {
                                    ambientIdleController.onInteraction()
                                }
                            }
                            val isPlayerActive = currentRoute?.startsWith("player/") == true
                            val isLiveTvActive = currentRoute == Screen.LiveTv.route ||
                                currentRoute?.startsWith("${Screen.LiveTv.route}/") == true
                            val rewatchPromptQuestion by rewatchConsentRepository.question.collectAsState()
                            /*
                             * The rewatch question belongs at the same layer as `NuvioNavHost`, above
                             * the screens and next to the other app wide overlays. Hanging it in
                             * `PlayerScreen` alone would drop it when moving to another screen, even
                             * though the answer is still being written. Mobile has it in
                             * `MainAppContent.kt` at the same level.
                             */
                            RewatchPromptOverlay(repository = rewatchConsentRepository)
                            AmbientModeHost(
                                controller = ambientIdleController,
                                allowed = !isPlayerActive &&
                                    !isLiveTvActive &&
                                    autoNextOverlay == null &&
                                    rewatchPromptQuestion == null &&
                                    (!isTrailerPlaying || isAmbientShowing),
                                onShown = { trailerPlayerPool.stop() }
                            )
                        }
                    }
                    }
                } 
            } 
        } 
    }

                    LaunchedEffect(startupDestination, startupLoadingState) {
                        if (startupDestination == StartupDestination.Content) {
                            startupLoadingState.complete = true
                        }
                    }
                    val showSplash = shouldShowStartupSplash(
                        enabled = startupSplashEnabled,
                        complete = startupLoadingState.complete,
                        destination = startupDestination
                    )
                    StartupSplashOverlay(
                        showSplash = showSplash || effectiveIntro?.playing == true,
                        intro = effectiveIntro,
                        startupDestination = startupDestination,
                        splashBackground = splashBackground,
                        onSplashHidden = {
                            focusedSplashColor = null
                            focusedSplashBgUrl = null
                            focusedSplashCacheKey = null
                            focusedSplashTheme = null
                        }
                    )
                    }
                }
                }
            }
        }

        // [CUSTOM-HOOK: M13-Perf] Debug-only JankStats
        if (BuildConfig.IS_DEBUG_BUILD) {
            jankStats = JankStats.createAndTrack(window) { frameData ->
                if (frameData.isJank) {
                    Log.w(
                        "JankStats",
                        "JANK: ${frameData.frameDurationUiNanos / 1_000_000}ms | states: ${frameData.states}"
                    )
                }
            }
        }
    }

    override fun onEnterAnimationComplete() {
        super.onEnterAnimationComplete()
        launchAnimation?.windowEntered?.complete(Unit)
    }

    private fun runForegroundResumeSync(firstResume: Boolean = false) {
        (application as? NuvioApplication)?.startDeferredServices()
        memberAccessRepository.refreshIfStale()
        lifecycleScope.launch(kotlinx.coroutines.Dispatchers.IO) {
            startupSyncService.get().requestForegroundSync()
            if (!periodicPullsActive) {
                periodicPullsActive = true
                startupSyncService.get().startPeriodicSurfacePulls()
            }
            deviceSessionRegistration.get().requestForegroundRegistration()
            val refreshIntent = if (firstResume) {
                TrackingRefreshIntent.INVALIDATED
            } else {
                TrackingRefreshIntent.AUTOMATIC
            }
            trackingProgressRefreshCoordinator.get().refreshConnected(refreshIntent)
        }
    }

    override fun onResume() {
        super.onResume()
        ambientIdleController.dismiss()
        if (::jankStats.isInitialized) jankStats.isTrackingEnabled = true
        val firstResume = isFirstResumeAfterCreate
        if (firstResume) {
            isFirstResumeAfterCreate = false
            val syncDispatched = java.util.concurrent.atomic.AtomicBoolean(false)
            val dispatchOnce = {
                if (syncDispatched.compareAndSet(false, true)) {
                    runForegroundResumeSync(firstResume = true)
                }
            }
            fullyDrawnReporter.addOnReportDrawnListener { dispatchOnce() }
            lifecycleScope.launch {
                kotlinx.coroutines.delay(3_000L)
                dispatchOnce()
            }
        } else {
            runForegroundResumeSync(firstResume = false)
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        captureDeepLinkIntent(intent)
        captureLaunchIntent(intent)
    }

    private fun captureDeepLinkIntent(intent: Intent?) {
        val url = intent?.dataString?.trim()?.takeIf(String::isNotBlank) ?: return
        pendingDeepLinkUrl.value = url
    }

    private fun captureLaunchIntent(intent: Intent?) {
        val contentId = intent?.getStringExtra("contentId") ?: return
        val launchMode = intent.getStringExtra("launchMode") ?: return
        if (launchMode != "stream") return
        pendingLaunchIntent.value = intent
    }

    override fun onPause() {
        super.onPause()
        if (::jankStats.isInitialized) jankStats.isTrackingEnabled = false
    }

    // Intercept Back at the Activity level, before any Compose BackHandler, so the auto-next loader
    // can always be dismissed. Compose back-dispatch ordering kept putting the destination screen's
    // handler above the loader's, so Back never reached it.
    // Tracks whether a long-press Back sequence is in progress. When true, all Back
    // key events are consumed at the Activity level so that repeated DOWN events from a
    // held Back key don't cascade through Compose BackHandlers (e.g. opening the sidebar
    // and then immediately exiting the app).
    val longPressBackHeld = mutableStateOf(false)

    private val ambientIdleController = AmbientIdleController()

    override fun onUserInteraction() {
        super.onUserInteraction()
        ambientIdleController.onInteraction()
    }

    override fun dispatchKeyEvent(event: KeyEvent): Boolean {
        if (ambientIdleController.consumeKeyEvent(event)) return true
        com.nuvio.tv.ui.leanback.core.FocusArrivalTracker.onKey(event)
        if (event.keyCode == KeyEvent.KEYCODE_BACK) {
            if (longPressBackHeld.value) {
                if (event.action == KeyEvent.ACTION_UP) longPressBackHeld.value = false
                return true
            }
        }
        if (event.keyCode == KeyEvent.KEYCODE_BACK &&
            externalTrackerReady &&
            externalPlaybackTracker.get().autoNextOverlay.value != null
        ) {
            if (event.action == KeyEvent.ACTION_UP) {
                Log.d("ExtAutoNext", "dispatchKeyEvent BACK -> dismissAutoNextOverlay (loader showing)")
                externalPlaybackTracker.get().dismissAutoNextOverlay()
            }
            return true
        }
        return super.dispatchKeyEvent(event)
    }

    override fun onStart() {
        // Returning from an external player: raise the auto-next loader before the player's
        // result is dispatched and before the window repaints, so the transition shows the
        // loader instantly with no episode-list flash. No-op unless a series episode is being
        // tracked; onActivityResult keeps it for a completion or dismisses it otherwise.
        if (externalTrackerReady) {
            externalPlaybackTracker.get().raiseAutoNextOverlayOnReturn()
        }
        super.onStart()
        com.nuvio.tv.core.image.PosterUpdates.cameBack(
            nowMillis = System.currentTimeMillis(),
            nowElapsedMs = android.os.SystemClock.elapsedRealtime()
        )
        if (!isFirstResumeAfterCreate) {
            lifecycleScope.launch(kotlinx.coroutines.Dispatchers.IO) {
                periodicPullsActive = true
                startupSyncService.get().startPeriodicSurfacePulls()
            }
        }
    }

    override fun onStop() {
        if (externalTrackerReady) {
            externalPlaybackTracker.get().onExternalPlayerCoveredApp()
        }
        super.onStop()
        com.nuvio.tv.core.image.PosterUpdates.wentAway(System.currentTimeMillis())
        if (periodicPullsActive) {
            periodicPullsActive = false
            startupSyncService.get().stopPeriodicSurfacePulls()
        }
    }

    override fun onDestroy() {
        // [CUSTOM-HOOK: M13-LeakFix]
        if (externalTrackerReady && externalPlaybackTracker.get().activityLauncher === externalPlayerLauncher) {
            externalPlaybackTracker.get().activityLauncher = null
        }
        super.onDestroy()
        PluginRuntimeHooks.onActivityDestroy()
    }
}

@Composable
private fun FastStartupSplashOverlay(
    startupSplashEnabled: Boolean,
    startupLoadingState: StartupLoadingState,
    startupDestination: StartupDestination,
    splashBackground: SplashBackground,
    onClearFocusedOverride: () -> Unit
) {
    val showSplash = shouldShowStartupSplash(
        enabled = startupSplashEnabled,
        complete = startupLoadingState.complete,
        destination = startupDestination
    )
    val animatedSplashAlphaState = animateFloatAsState(
        targetValue = if (showSplash) 1f else 0f,
        animationSpec = tween(if (showSplash) 0 else 400),
        label = "startupSplashAlpha"
    )
    val isVisible by remember(showSplash) {
        derivedStateOf { showSplash || animatedSplashAlphaState.value > 0f }
    }
    LaunchedEffect(isVisible, startupDestination) {
        if (!isVisible && startupDestination != StartupDestination.ProfileSelection) {
            onClearFocusedOverride()
        }
    }
    if (isVisible) {
        com.nuvio.tv.ui.components.StartupSplashScreen(
            profileColorHex = splashBackground.profileColorHex,
            profileBackgroundUrl = splashBackground.backgroundUrl,
            backgroundCacheKey = splashBackground.backgroundCacheKey,
            skipGradient = splashBackground.skipGradient,
            brandWordmarkRes = splashBackground.brandWordmarkRes,
            modifier = Modifier.graphicsLayer {
                alpha = if (showSplash) 1f else animatedSplashAlphaState.value
            }
        )
    }
}

private const val SIDEBAR_FOCUS_RETRY_WINDOW_MS = 200L

private class SidebarPillController {
    var iconOnly by mutableStateOf(false)
    var expandRequestCount by mutableIntStateOf(0)

    fun showLabel() {
        iconOnly = false
        expandRequestCount += 1
    }

    fun collapseToIcon() {
        if (!iconOnly) {
            iconOnly = true
        }
    }

    fun reset() {
        iconOnly = false
    }
}

private suspend fun requestFocusUntilLanded(
    requester: FocusRequester,
    windowMs: Long = SIDEBAR_FOCUS_RETRY_WINDOW_MS
): Boolean {
    if (runCatching { requester.requestFocus() }.getOrDefault(false)) return true
    val deadline = System.nanoTime() + windowMs * 1_000_000L
    while (System.nanoTime() < deadline) {
        withFrameNanos { }
        if (runCatching { requester.requestFocus() }.getOrDefault(false)) return true
    }
    return false
}

private fun restoreContentFocusSync(
    contentFocusRequester: FocusRequester,
    contentContainerFocusRequester: FocusRequester
): Boolean {
    if (runCatching { contentFocusRequester.requestFocus() }.getOrDefault(false)) {
        return true
    }
    return runCatching { contentContainerFocusRequester.requestFocus() }.getOrDefault(false)
}

private suspend fun restoreContentFocusUntilLanded(
    contentFocusRequester: FocusRequester,
    contentContainerFocusRequester: FocusRequester,
    windowMs: Long = SIDEBAR_FOCUS_RETRY_WINDOW_MS
): Boolean {
    if (restoreContentFocusSync(contentFocusRequester, contentContainerFocusRequester)) return true
    val deadline = System.nanoTime() + windowMs * 1_000_000L
    while (System.nanoTime() < deadline) {
        withFrameNanos { }
        if (restoreContentFocusSync(contentFocusRequester, contentContainerFocusRequester)) return true
    }
    return false
}

@Composable
private fun SidebarFocusRecoveryEffect(
    drawerItems: List<DrawerItem>,
    selectedDrawerRoute: String?,
    drawerItemFocusRequesters: Map<String, FocusRequester>,
    sidebarOwnsFocus: Boolean,
    sidebarHasFocus: Boolean
) {
    LaunchedEffect(drawerItems, sidebarOwnsFocus, selectedDrawerRoute, sidebarHasFocus) {
        if (!sidebarOwnsFocus) {
            return@LaunchedEffect
        }
        val selectedVisible = selectedDrawerRoute != null && drawerItems.any { it.route == selectedDrawerRoute }
        if (selectedVisible && sidebarHasFocus) {
            return@LaunchedEffect
        }
        val targetRoute = if (selectedVisible) selectedDrawerRoute else drawerItems.firstOrNull()?.route
        val requester = targetRoute?.let { drawerItemFocusRequesters[it] } ?: return@LaunchedEffect
        if (runCatching { requester.requestFocus() }.getOrDefault(false)) return@LaunchedEffect
        repeat(SIDEBAR_FOCUS_RECOVERY_ATTEMPTS) {
            withFrameNanos { }
            if (runCatching { requester.requestFocus() }.getOrDefault(false)) return@LaunchedEffect
        }
    }
}

@OptIn(ExperimentalTvMaterial3Api::class)
@Composable
private fun LegacySidebarScaffold(
    contentFocusRequester: FocusRequester,
    longPressBackHeld: MutableState<Boolean>,
    navController: NavHostController,
    startDestination: String,
    currentRoute: String?,
    rootRoutes: Set<String>,
    drawerItems: List<DrawerItem>,
    selectedDrawerRoute: String?,
    sidebarCollapsed: Boolean,
    hideBuiltInHeaders: Boolean,
    activeProfileName: String,
    activeProfileColorHex: String,
    activeProfileAvatarImageUrl: String?,
    showProfileSelector: Boolean,
    onSwitchProfile: () -> Unit,
    onNavigate: (String) -> Unit,
    onExitApp: () -> Unit
) {
    val drawerState = rememberDrawerState(initialValue = DrawerValue.Closed)
    val drawerItemFocusRequesters = rememberDrawerItemFocusRequesters(drawerItems)
    val profileFocusRequester = remember { FocusRequester() }
    val contentContainerFocusRequester = remember { FocusRequester() }
    val keyboardController = androidx.compose.ui.platform.LocalSoftwareKeyboardController.current
    val showSidebar = currentRoute in rootRoutes
    var sidebarRoute by remember { mutableStateOf(currentRoute) }
    if (showSidebar) sidebarRoute = currentRoute
    val legacySidebarPresenceState = animateFloatAsState(
        targetValue = if (showSidebar) 1f else 0f,
        animationSpec = if (NuvioTheme.animationsEnabled) {
            tween(
                durationMillis = if (showSidebar) NuvioMotion.tokens.durations.medium else 520,
                easing = FastOutSlowInEasing
            )
        } else {
            snap()
        },
        label = "legacySidebarPresence"
    )
    val legacySidebarVisible by remember(showSidebar) {
        derivedStateOf { showSidebar || legacySidebarPresenceState.value > 0.01f }
    }

    LaunchedEffect(currentRoute) {
        longPressBackHeld.value = false
        drawerState.setValue(DrawerValue.Closed)
    }

    val sidebarTokens = NuvioComponents.tokens.sidebar
    val closedDrawerWidth = if (sidebarCollapsed) NuvioTheme.spacing.none else sidebarTokens.legacyCollapsedWidth
    val openDrawerWidth = sidebarTokens.legacyExpandedWidth
    val openDrawerItemWidth = sidebarTokens.itemWidth
    val hasSidebarProfileItem = showProfileSelector && activeProfileName.isNotEmpty()
    val sidebarTopBoundaryIndex = if (hasSidebarProfileItem) drawerItems.size else 0

    val focusManager = LocalFocusManager.current
    val isRtl = isRtlLayout()
    var pendingContentFocusTransfer by remember { mutableStateOf(false) }
    var pendingSidebarFocusRequest by remember { mutableStateOf(false) }
    var drawerHasFocus by remember { mutableStateOf(false) }
    val focusedDrawerIndexState = remember { mutableIntStateOf(-1) }

    val openLegacySidebarNow: () -> Unit = {
        pendingContentFocusTransfer = false
        pendingSidebarFocusRequest = true
        drawerState.setValue(DrawerValue.Open)
        val targetRoute = selectedDrawerRoute ?: drawerItems.firstOrNull()?.route
        targetRoute?.let { route ->
            runCatching { drawerItemFocusRequesters[route]?.requestFocus() }
        }
    }

    val closeLegacySidebarToContent: () -> Unit = {
        pendingSidebarFocusRequest = false
        drawerState.setValue(DrawerValue.Closed)
        val landed = restoreContentFocusSync(contentFocusRequester, contentContainerFocusRequester)
        pendingContentFocusTransfer = !landed
    }

    BackHandler(enabled = currentRoute in rootRoutes && drawerState.currentValue == DrawerValue.Closed) {
        openLegacySidebarNow()
    }

    BackHandler(enabled = currentRoute in rootRoutes && drawerState.currentValue == DrawerValue.Open) {
        if (longPressBackHeld.value) return@BackHandler
        onExitApp()
    }

    LaunchedEffect(drawerState.currentValue, pendingContentFocusTransfer) {
        if (!pendingContentFocusTransfer || drawerState.currentValue != DrawerValue.Closed) {
            return@LaunchedEffect
        }
        restoreContentFocusUntilLanded(contentFocusRequester, contentContainerFocusRequester)
        pendingContentFocusTransfer = false
    }

    LaunchedEffect(drawerState.currentValue, selectedDrawerRoute, showSidebar, pendingSidebarFocusRequest) {
        if (!showSidebar || !pendingSidebarFocusRequest || drawerState.currentValue != DrawerValue.Open) {
            return@LaunchedEffect
        }
        val targetRoute = selectedDrawerRoute ?: drawerItems.firstOrNull()?.route ?: run {
            pendingSidebarFocusRequest = false
            return@LaunchedEffect
        }
        val requester = drawerItemFocusRequesters[targetRoute] ?: run {
            pendingSidebarFocusRequest = false
            return@LaunchedEffect
        }
        requestFocusUntilLanded(requester)
        pendingSidebarFocusRequest = false
    }

    SidebarFocusRecoveryEffect(
        drawerItems = drawerItems,
        selectedDrawerRoute = selectedDrawerRoute,
        drawerItemFocusRequesters = drawerItemFocusRequesters,
        sidebarOwnsFocus = showSidebar && drawerState.currentValue == DrawerValue.Open,
        sidebarHasFocus = drawerHasFocus
    )

    ModalNavigationDrawer(
        drawerState = drawerState,
        drawerContent = { drawerValue ->
            if (legacySidebarVisible) {
                val isExpanded = drawerValue == DrawerValue.Open
                val drawerWidth = if (isExpanded) openDrawerWidth else closedDrawerWidth
                val itemWidth = if (isExpanded) openDrawerItemWidth else NuvioTheme.sizes.avatars.md
                val drawerBackground = NuvioTheme.colors.Background
                val drawerBackgroundAlpha = animateFloatAsState(
                    targetValue = if (
                        drawerValue == DrawerValue.Closed &&
                        sidebarRoute == Screen.Home.route &&
                        HeroArtworkState.reachesUnderSidebar
                    ) 0f else 1f,
                    animationSpec = if (NuvioTheme.animationsEnabled) {
                        tween(NuvioMotion.tokens.durations.medium)
                    } else {
                        snap()
                    },
                    label = "legacySidebarBackground"
                )
                Box(
                    modifier = Modifier
                        .fillMaxHeight()
                        .width(drawerWidth)
                        .graphicsLayer {
                            val p = legacySidebarPresenceState.value
                            alpha = p
                            translationX = -(1f - p) * 80.dp.toPx()
                        }
                        .drawBehind { drawRect(drawerBackground, alpha = drawerBackgroundAlpha.value) }
                        .padding(NuvioTheme.spacing.card.outer)
                        .selectableGroup()
                        .onFocusChanged { drawerHasFocus = it.hasFocus }
                        .onPreviewKeyEvent { keyEvent ->
                            if (!isExpanded || keyEvent.type != KeyEventType.KeyDown) {
                                return@onPreviewKeyEvent false
                            }
                            val closeKey = if (isRtl) Key.DirectionLeft else Key.DirectionRight
                            val stayKey = if (isRtl) Key.DirectionRight else Key.DirectionLeft
                            val focusedIdx = focusedDrawerIndexState.intValue
                            when (keyEvent.key) {
                                closeKey -> {
                                    closeLegacySidebarToContent()
                                    true
                                }
                                stayKey -> true
                                Key.DirectionUp -> {
                                    when {
                                        focusedIdx == sidebarTopBoundaryIndex -> true
                                        focusedIdx == 0 && hasSidebarProfileItem -> {
                                            runCatching { profileFocusRequester.requestFocus() }
                                            true
                                        }
                                        focusedIdx > 0 && focusedIdx < drawerItems.size -> {
                                            val prevRoute = drawerItems[focusedIdx - 1].route
                                            runCatching { drawerItemFocusRequesters[prevRoute]?.requestFocus() }
                                            true
                                        }
                                        else -> {
                                            focusManager.moveFocus(FocusDirection.Up)
                                            true
                                        }
                                    }
                                }
                                Key.DirectionDown -> {
                                    when {
                                        focusedIdx == drawerItems.lastIndex -> true
                                        focusedIdx == drawerItems.size && hasSidebarProfileItem -> {
                                            drawerItems.firstOrNull()?.route?.let { route ->
                                                runCatching { drawerItemFocusRequesters[route]?.requestFocus() }
                                            }
                                            true
                                        }
                                        focusedIdx >= 0 && focusedIdx < drawerItems.lastIndex -> {
                                            val nextRoute = drawerItems[focusedIdx + 1].route
                                            runCatching { drawerItemFocusRequesters[nextRoute]?.requestFocus() }
                                            true
                                        }
                                        else -> {
                                            focusManager.moveFocus(FocusDirection.Down)
                                            true
                                        }
                                    }
                                }
                                else -> false
                            }
                        }
                ) {
                    Column(modifier = Modifier.fillMaxSize()) {
                        if (isExpanded) {
                            Spacer(modifier = Modifier.height(NuvioTheme.spacing.md))
                            if (hasSidebarProfileItem) {
                                LegacySidebarProfileRow(
                                    profileName = activeProfileName,
                                    profileColorHex = activeProfileColorHex,
                                    profileAvatarImageUrl = activeProfileAvatarImageUrl,
                                    itemWidth = itemWidth,
                                    itemHeight = 46.dp,
                                    focusRequester = profileFocusRequester,
                                    onFocused = { focusedDrawerIndexState.intValue = drawerItems.size },
                                    onClick = {
                                        onSwitchProfile()
                                        drawerState.setValue(DrawerValue.Closed)
                                    }
                                )
                            } else {
                                BrandWordmark(
                                    contentDescription = stringResource(R.string.app_name),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(34.dp)
                                )
                            }
                            Spacer(modifier = Modifier.height(NuvioTheme.spacing.sm))
                        }

                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxWidth()
                                .verticalScroll(rememberScrollState()),
                            contentAlignment = Alignment.CenterStart
                        ) {
                            Column(
                                modifier = Modifier.fillMaxWidth(),
                                verticalArrangement = Arrangement.spacedBy(NuvioTheme.spacing.sm - NuvioTheme.spacing.xxs),
                                horizontalAlignment = Alignment.Start
                            ) {
                                drawerItems.forEachIndexed { index, item ->
                                    key(item.route) {
                                        LegacySidebarButton(
                                            label = item.label,
                                            iconRes = item.iconRes,
                                            icon = item.icon,
                                            selected = selectedDrawerRoute == item.route,
                                            expanded = isExpanded,
                                            onFocused = { focusedDrawerIndexState.intValue = index },
                                            onClick = {
                                                keyboardController?.hide()
                                                onNavigate(item.route)
                                                navigateToDrawerRoute(
                                                    navController = navController,
                                                    currentRoute = currentRoute,
                                                    targetRoute = item.route
                                                )
                                                drawerState.setValue(DrawerValue.Closed)
                                                if (currentRoute == item.route) {
                                                    val landed = restoreContentFocusSync(
                                                        contentFocusRequester,
                                                        contentContainerFocusRequester
                                                    )
                                                    pendingContentFocusTransfer = !landed
                                                } else {
                                                    pendingContentFocusTransfer = false
                                                }
                                            },
                                            modifier = Modifier
                                                .focusRequester(drawerItemFocusRequesters.getValue(item.route))
                                                .width(itemWidth)
                                                .offset(x = NuvioTheme.spacing.md)
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    ) {
        val rootContentInset = if (sidebarCollapsed) {
            NuvioTheme.spacing.none
        } else {
            NuvioLayout.tokens.sidebarContentOffset
        }
        Box(
            modifier = Modifier
                .fillMaxSize()
                .focusRequester(contentContainerFocusRequester)
                .focusRestorer()
                .focusGroup()
                .onPreviewKeyEvent { keyEvent ->
                    // Long-press Back on a root route directly opens the sidebar,
                    // bypassing the "scroll row to start" BackHandler in home content.
                    if (keyEvent.key == Key.Back) {
                        if (
                            keyEvent.type == KeyEventType.KeyDown &&
                            showSidebar &&
                            drawerState.currentValue == DrawerValue.Closed &&
                            currentRoute in rootRoutes &&
                            keyEvent.nativeKeyEvent.isLongPress
                        ) {
                            if (!longPressBackHeld.value) {
                                longPressBackHeld.value = true
                                openLegacySidebarNow()
                            }
                            return@onPreviewKeyEvent true
                        }
                        if (longPressBackHeld.value) {
                            if (keyEvent.type == KeyEventType.KeyUp) longPressBackHeld.value = false
                            return@onPreviewKeyEvent true
                        }
                    }
                    false
                }
                .onKeyEvent { keyEvent ->
                    val openKey = if (isRtl) Key.DirectionRight else Key.DirectionLeft
                    if (
                        showSidebar &&
                        drawerState.currentValue == DrawerValue.Closed &&
                        keyEvent.type == KeyEventType.KeyDown &&
                        keyEvent.key == openKey
                    ) {
                        if (focusManager.moveFocus(if (isRtl) FocusDirection.Right else FocusDirection.Left)) {
                            true
                        } else {
                            openLegacySidebarNow()
                            true
                        }
                    } else {
                        false
                    }
                }
        ) {
            CompositionLocalProvider(
                LocalSidebarExpanded provides (drawerState.currentValue == DrawerValue.Open),
                LocalRootContentInset provides rootContentInset,
                LocalContentFocusRequester provides contentFocusRequester,
                LocalOpenSidebar provides if (showSidebar) openLegacySidebarNow else null
            ) {
                NuvioNavHost(
                    navController = navController,
                    startDestination = startDestination,
                    hideBuiltInHeaders = hideBuiltInHeaders,
                    discoverIsRoot = Screen.Discover.route in rootRoutes
                )
            }
        }
    }
}

@Composable
private fun LegacySidebarProfileRow(
    profileName: String,
    profileColorHex: String,
    profileAvatarImageUrl: String?,
    itemWidth: androidx.compose.ui.unit.Dp,
    itemHeight: androidx.compose.ui.unit.Dp,
    focusRequester: FocusRequester,
    onFocused: () -> Unit,
    onClick: () -> Unit
) {
    val focusState = remember { mutableStateOf(false) }
    val profileLeadingInset = NuvioTheme.spacing.lg + NuvioTheme.spacing.xxs
    val profileAvatarSize = NuvioTheme.sizes.sidebar.leadingVisual
    val profileLabelStart = 60.dp
    val profileGapAfterAvatar =
        (profileLabelStart - profileLeadingInset - profileAvatarSize).coerceAtLeast(NuvioTheme.spacing.none)
    val focusedBg = NuvioTheme.colors.FocusBackground
    val focusRingBrush = NuvioTheme.focusRing.brush()
    val focusBorderWidth = NuvioTheme.spacing.xxs
    val textPrimary = NuvioTheme.colors.TextPrimary
    val textSecondary = NuvioTheme.colors.TextSecondary
    val textStyle = LocalTextStyle.current.copy(
        fontWeight = FontWeight.SemiBold,
        textAlign = TextAlign.Start
    )

    Box(
        modifier = Modifier.fillMaxWidth(),
        contentAlignment = Alignment.Center
    ) {
        Row(
            modifier = Modifier
                .width(itemWidth)
                .height(itemHeight)
                .focusRequester(focusRequester)
                .semantics { role = Role.Button }
                .onFocusChanged { state ->
                    val nowFocused = state.isFocused
                    if (focusState.value != nowFocused) {
                        focusState.value = nowFocused
                        if (nowFocused) onFocused()
                    }
                }
                .drawBehind {
                    if (focusState.value) {
                        val radiusPx = size.height * 0.5f
                        drawRoundRect(
                            color = focusedBg,
                            cornerRadius = CornerRadius(radiusPx, radiusPx)
                        )
                        val strokePx = focusBorderWidth.toPx()
                        val half = strokePx * 0.5f
                        drawRoundRect(
                            brush = focusRingBrush,
                            topLeft = Offset(half, half),
                            size = Size(size.width - strokePx, size.height - strokePx),
                            cornerRadius = CornerRadius((radiusPx - half).coerceAtLeast(0f)),
                            style = Stroke(width = strokePx)
                        )
                    }
                }
                .clickable(
                    interactionSource = null,
                    indication = null,
                    onClick = onClick
                ),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Spacer(modifier = Modifier.width(profileLeadingInset))
            ProfileAvatarCircle(
                name = profileName,
                colorHex = profileColorHex,
                size = profileAvatarSize,
                avatarImageUrl = profileAvatarImageUrl,
                imageCrossfade = false
            )
            Spacer(modifier = Modifier.width(profileGapAfterAvatar))
            BasicText(
                text = profileName,
                style = textStyle,
                color = ColorProducer { if (focusState.value) textPrimary else textSecondary },
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun LegacySidebarButton(
    label: String,
    iconRes: Int?,
    icon: ImageVector?,
    selected: Boolean,
    expanded: Boolean,
    modifier: Modifier = Modifier,
    onFocused: () -> Unit = {},
    onClick: () -> Unit
) {
    val focusState = remember { mutableStateOf(false) }
    val colors = NuvioTheme.colors
    val focusBg = colors.FocusBackground
    val selectedExpandedBg = colors.Secondary
    val focusRingBrush = NuvioTheme.focusRing.brush()
    val focusBorderWidth = NuvioTheme.spacing.xxs
    val textStyle = LocalTextStyle.current
    val maxFontSize = if (textStyle.fontSize.type == TextUnitType.Sp) textStyle.fontSize else 14.sp
    val labelStyle = remember(textStyle) { textStyle.copy(textAlign = TextAlign.Start) }
    val labelAutoSize = remember(maxFontSize) {
        TextAutoSize.StepBased(minFontSize = 9.sp, maxFontSize = maxFontSize, stepSize = 1.sp)
    }

    Box(
        modifier = modifier
            .height(46.dp)
            .semantics {
                contentDescription = label
                role = Role.Tab
                this.selected = selected
            }
            .focusProperties { canFocus = expanded }
            .onFocusChanged { state ->
                val nowFocused = state.hasFocus
                if (focusState.value != nowFocused) {
                    focusState.value = nowFocused
                    if (nowFocused) onFocused()
                }
            }
            .drawBehind {
                val focused = focusState.value
                val bg = when {
                    focused -> focusBg
                    expanded && selected -> selectedExpandedBg
                    else -> Color.Transparent
                }
                val radiusPx = size.height * 0.5f
                if (bg.alpha > 0f) {
                    drawRoundRect(
                        color = bg,
                        cornerRadius = CornerRadius(radiusPx, radiusPx)
                    )
                }
                if (focused) {
                    val strokePx = focusBorderWidth.toPx()
                    val half = strokePx * 0.5f
                    drawRoundRect(
                        brush = focusRingBrush,
                        topLeft = Offset(half, half),
                        size = Size(size.width - strokePx, size.height - strokePx),
                        cornerRadius = CornerRadius((radiusPx - half).coerceAtLeast(0f)),
                        style = Stroke(width = strokePx)
                    )
                }
            }
            .clickable(
                enabled = expanded,
                interactionSource = null,
                indication = null,
                onClick = onClick
            )
    ) {
        LegacySidebarButtonIcon(
            iconRes = iconRes,
            icon = icon,
            selected = selected,
            expanded = expanded,
            focusState = focusState,
            modifier = Modifier
                .size(NuvioComponents.tokens.sidebar.iconSize)
                .align(Alignment.CenterStart)
                .offset(x = 13.dp)
        )
        if (expanded) {
            BasicText(
                text = label,
                style = labelStyle,
                color = ColorProducer {
                    when {
                        focusState.value -> colors.TextPrimary
                        selected -> colors.OnSecondary
                        else -> colors.TextSecondary
                    }
                },
                autoSize = labelAutoSize,
                maxLines = 1,
                softWrap = false,
                overflow = TextOverflow.Clip,
                modifier = Modifier
                    .align(Alignment.CenterStart)
                    .padding(start = 54.dp, end = 14.dp)
            )
        }
    }
}

@Composable
private fun LegacySidebarButtonIcon(
    iconRes: Int?,
    icon: ImageVector?,
    selected: Boolean,
    expanded: Boolean,
    focusState: State<Boolean>,
    modifier: Modifier = Modifier
) {
    val colors = NuvioTheme.colors
    val iconTint = when {
        focusState.value -> colors.TextPrimary
        expanded && selected -> colors.OnSecondary
        selected -> colors.Secondary
        !expanded -> colors.TextTertiary
        else -> colors.TextSecondary
    }
    DrawerItemIcon(
        iconRes = iconRes,
        icon = icon,
        tint = iconTint,
        modifier = modifier
    )
}

@Composable
private fun ModernSidebarScaffold(
    contentFocusRequester: FocusRequester,
    longPressBackHeld: MutableState<Boolean>,
    navController: NavHostController,
    startDestination: String,
    currentRoute: String?,
    rootRoutes: Set<String>,
    drawerItems: List<DrawerItem>,
    selectedDrawerRoute: String?,
    selectedDrawerItem: DrawerItem,
    sidebarCollapsed: Boolean,
    modernSidebarGlass: SidebarGlass,
    hideBuiltInHeaders: Boolean,
    activeProfileName: String,
    activeProfileColorHex: String,
    activeProfileAvatarImageUrl: String?,
    showProfileSelector: Boolean,
    onSwitchProfile: () -> Unit,
    onNavigate: (String) -> Unit,
    onExitApp: () -> Unit
) {
    val showSidebar = currentRoute in rootRoutes
    val focusManager = LocalFocusManager.current
    val isRtl = isRtlLayout()
    val contentContainerFocusRequester = remember { FocusRequester() }
    val drawerItemFocusRequesters = rememberDrawerItemFocusRequesters(drawerItems)
    val keyboardController = androidx.compose.ui.platform.LocalSoftwareKeyboardController.current
    val sidebarHazeState = remember { HazeState() }
    val pillController = remember { SidebarPillController() }

    var isSidebarExpanded by remember { mutableStateOf(false) }
    var pendingContentFocusTransfer by remember { mutableStateOf(false) }
    var pendingSidebarFocusRequest by remember { mutableStateOf(false) }

    val supportsRealtimeHazeBlur = Build.VERSION.SDK_INT >= Build.VERSION_CODES.S
    val blurRequested = modernSidebarGlass != SidebarGlass.NONE
    val useRealtimeHazeBlur = blurRequested && supportsRealtimeHazeBlur
    val useLegacySnapshotBlur = blurRequested && !supportsRealtimeHazeBlur
    val effectiveRealtimeGlass = if (useRealtimeHazeBlur) modernSidebarGlass else SidebarGlass.NONE
    val shouldApplySidebarHaze = showSidebar && useRealtimeHazeBlur

    val requestSidebarFocusSync: () -> Boolean = {
        val targetRoute = selectedDrawerRoute ?: drawerItems.firstOrNull()?.route
        targetRoute?.let { route ->
            runCatching { drawerItemFocusRequesters[route]?.requestFocus() }.getOrDefault(false)
        } ?: false
    }

    val openSidebarNow: () -> Unit = {
        isSidebarExpanded = true
        pendingContentFocusTransfer = false
        pendingSidebarFocusRequest = true
        requestSidebarFocusSync()
    }

    val closeSidebarToContent: () -> Unit = {
        pendingSidebarFocusRequest = false
        isSidebarExpanded = false
        val landed = restoreContentFocusSync(contentFocusRequester, contentContainerFocusRequester)
        pendingContentFocusTransfer = !landed
    }

    val handleSidebarItemClick: (String) -> Unit = { targetRoute ->
        keyboardController?.hide()
        onNavigate(targetRoute)
        navigateToDrawerRoute(
            navController = navController,
            currentRoute = currentRoute,
            targetRoute = targetRoute
        )
        pendingSidebarFocusRequest = false
        isSidebarExpanded = false
        if (currentRoute == targetRoute) {
            val landed = restoreContentFocusSync(contentFocusRequester, contentContainerFocusRequester)
            pendingContentFocusTransfer = !landed
        } else {
            pendingContentFocusTransfer = false
        }
    }

    LaunchedEffect(showSidebar) {
        if (!showSidebar) {
            isSidebarExpanded = false
            pendingContentFocusTransfer = false
            pendingSidebarFocusRequest = false
            pillController.reset()
        }
    }

    LaunchedEffect(currentRoute) {
        if (isSidebarExpanded && showSidebar) {
            pendingSidebarFocusRequest = false
            isSidebarExpanded = false
        }
    }

    LaunchedEffect(selectedDrawerRoute, showSidebar) {
        if (showSidebar && !isSidebarExpanded) {
            pillController.showLabel()
        }
    }

    // Standard upstream Back behavior (Decision 5A):
    // Closed -> open sidebar; Open -> trigger onExitApp (honoring confirmExitEnabled).
    BackHandler(enabled = currentRoute in rootRoutes && !isSidebarExpanded) {
        openSidebarNow()
    }

    BackHandler(enabled = currentRoute in rootRoutes && isSidebarExpanded) {
        if (longPressBackHeld.value) return@BackHandler
        onExitApp()
    }

    LaunchedEffect(isSidebarExpanded, pendingContentFocusTransfer, showSidebar) {
        if (!showSidebar || !pendingContentFocusTransfer || isSidebarExpanded) {
            return@LaunchedEffect
        }
        restoreContentFocusUntilLanded(contentFocusRequester, contentContainerFocusRequester)
        pendingContentFocusTransfer = false
    }

    LaunchedEffect(isSidebarExpanded, pendingSidebarFocusRequest, showSidebar, selectedDrawerRoute) {
        if (!showSidebar || !pendingSidebarFocusRequest || !isSidebarExpanded) {
            return@LaunchedEffect
        }
        val targetRoute = selectedDrawerRoute ?: drawerItems.firstOrNull()?.route ?: run {
            pendingSidebarFocusRequest = false
            return@LaunchedEffect
        }
        val requester = drawerItemFocusRequesters[targetRoute] ?: run {
            pendingSidebarFocusRequest = false
            return@LaunchedEffect
        }
        requestFocusUntilLanded(requester)
        pendingSidebarFocusRequest = false
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .onPreviewKeyEvent { keyEvent ->
                // Consume all Back key events after long-press until released,
                // preventing the exit-app BackHandler from firing during the hold.
                if (longPressBackHeld.value && keyEvent.key == Key.Back) {
                    if (keyEvent.type == KeyEventType.KeyUp) longPressBackHeld.value = false
                    return@onPreviewKeyEvent true
                }
                false
            }
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .focusRequester(contentContainerFocusRequester)
                .focusRestorer()
                .focusGroup()
                .then(
                    if (shouldApplySidebarHaze) Modifier.hazeSource(state = sidebarHazeState)
                    else Modifier
                )
                .onPreviewKeyEvent { keyEvent ->
                    // Long-press Back on a root route directly opens the sidebar,
                    // bypassing the "scroll row to start" BackHandler in home content.
                    if (keyEvent.key == Key.Back) {
                        if (
                            keyEvent.type == KeyEventType.KeyDown &&
                            showSidebar &&
                            !isSidebarExpanded &&
                            currentRoute in rootRoutes &&
                            keyEvent.nativeKeyEvent.isLongPress
                        ) {
                            if (!longPressBackHeld.value) {
                                longPressBackHeld.value = true
                                openSidebarNow()
                            }
                            return@onPreviewKeyEvent true
                        }
                        if (longPressBackHeld.value) {
                            if (keyEvent.type == KeyEventType.KeyUp) longPressBackHeld.value = false
                            return@onPreviewKeyEvent true
                        }
                    }
                    if (isSidebarExpanded && keyEvent.type == KeyEventType.KeyDown) {
                        val closeKey = if (isRtl) Key.DirectionLeft else Key.DirectionRight
                        if (keyEvent.key == closeKey) {
                            closeSidebarToContent()
                            return@onPreviewKeyEvent true
                        }
                        if (isBlockedContentKey(keyEvent.key)) {
                            requestSidebarFocusSync()
                            return@onPreviewKeyEvent true
                        }
                    }
                    false
                }
                .onKeyEvent { keyEvent ->
                    if (showSidebar && !isSidebarExpanded && keyEvent.type == KeyEventType.KeyDown) {
                        when (keyEvent.key) {
                            Key.DirectionDown -> pillController.collapseToIcon()
                            Key.DirectionUp -> pillController.showLabel()
                            else -> Unit
                        }
                        val openKey = if (isRtl) Key.DirectionRight else Key.DirectionLeft
                        if (keyEvent.key == openKey) {
                            if (focusManager.moveFocus(if (isRtl) FocusDirection.Right else FocusDirection.Left)) {
                                true
                            } else {
                                openSidebarNow()
                                true
                            }
                        } else {
                            false
                        }
                    } else {
                        false
                    }
                }
        ) {
            CompositionLocalProvider(
                LocalSidebarExpanded provides isSidebarExpanded,
                LocalContentFocusRequester provides contentFocusRequester,
                LocalOpenSidebar provides if (showSidebar) openSidebarNow else null
            ) {
                NuvioNavHost(
                    navController = navController,
                    startDestination = startDestination,
                    hideBuiltInHeaders = hideBuiltInHeaders,
                    discoverIsRoot = Screen.Discover.route in rootRoutes
                )
            }
        }

        ModernSidebarOverlayHost(
            showSidebar = showSidebar,
            isSidebarExpanded = isSidebarExpanded,
            pendingContentFocusTransfer = pendingContentFocusTransfer,
            sidebarCollapsed = sidebarCollapsed,
            modernSidebarGlass = effectiveRealtimeGlass,
            useLegacySnapshotBlur = useLegacySnapshotBlur,
            sidebarHazeState = sidebarHazeState,
            drawerItems = drawerItems,
            selectedDrawerRoute = selectedDrawerRoute,
            selectedDrawerItem = selectedDrawerItem,
            drawerItemFocusRequesters = drawerItemFocusRequesters,
            activeProfileName = activeProfileName,
            activeProfileColorHex = activeProfileColorHex,
            activeProfileAvatarImageUrl = activeProfileAvatarImageUrl,
            showProfileSelector = showProfileSelector,
            pillController = pillController,
            onSwitchProfile = onSwitchProfile,
            onDrawerItemClick = handleSidebarItemClick,
            onOpenSidebar = openSidebarNow,
            onCloseSidebar = closeSidebarToContent,
            modifier = Modifier.fillMaxSize()
        )
    }
}

/**
 * Isolated overlay composable owning all sidebar animation, focus-tracking, legacy blur snapshot,
 * and floating-pill states so [NuvioNavHost] never recomposes during sidebar motion or Home scroll.
 */
@Composable
private fun ModernSidebarOverlayHost(
    showSidebar: Boolean,
    isSidebarExpanded: Boolean,
    pendingContentFocusTransfer: Boolean,
    sidebarCollapsed: Boolean,
    modernSidebarGlass: SidebarGlass,
    useLegacySnapshotBlur: Boolean,
    sidebarHazeState: HazeState,
    drawerItems: List<DrawerItem>,
    selectedDrawerRoute: String?,
    selectedDrawerItem: DrawerItem,
    drawerItemFocusRequesters: Map<String, FocusRequester>,
    activeProfileName: String,
    activeProfileColorHex: String,
    activeProfileAvatarImageUrl: String?,
    showProfileSelector: Boolean,
    pillController: SidebarPillController,
    onSwitchProfile: () -> Unit,
    onDrawerItemClick: (String) -> Unit,
    onOpenSidebar: () -> Unit,
    onCloseSidebar: () -> Unit,
    modifier: Modifier = Modifier
) {
    val sidebarTokens = NuvioComponents.tokens.sidebar
    val isRtl = isRtlLayout()
    val focusManager = LocalFocusManager.current
    val hostContext = LocalContext.current
    val hostDensity = LocalDensity.current
    val blurPanelRadius = sidebarPanelBlur(modernSidebarGlass, NuvioTheme.effects.blurPanel)

    val profileFocusRequester = remember { FocusRequester() }
    var sidebarHasFocus by remember { mutableStateOf(false) }
    val focusedDrawerIndexState = remember { mutableIntStateOf(-1) }
    val hasSidebarProfileItem = showProfileSelector && activeProfileName.isNotEmpty()
    val sidebarTopBoundaryIndex = if (hasSidebarProfileItem) drawerItems.size else 0
    val keepSidebarFocusDuringCollapse = isSidebarExpanded || pendingContentFocusTransfer
    val sidebarVisible = showSidebar && (isSidebarExpanded || !sidebarCollapsed)

    val sidebarPresenceState = animateFloatAsState(
        targetValue = if (showSidebar) 1f else 0f,
        animationSpec = if (NuvioTheme.animationsEnabled) {
            tween(
                durationMillis = if (showSidebar) NuvioMotion.tokens.durations.medium else 320,
                easing = FastOutSlowInEasing
            )
        } else {
            snap()
        },
        label = "sidebarPresence"
    )
    val sidebarHasPresence by remember { derivedStateOf { sidebarPresenceState.value > 0.01f } }

    val sidebarTransition = updateTransition(
        targetState = isSidebarExpanded,
        label = "sidebarTransition"
    )
    val sidebarExpandProgressState = sidebarTransition.animateFloat(
        transitionSpec = {
            if (!NuvioTheme.animationsEnabled) {
                tween(durationMillis = 0)
            } else if (targetState) {
                tween(durationMillis = NuvioMotion.tokens.durations.sidebarPanelIn, easing = FastOutSlowInEasing)
            } else {
                tween(durationMillis = NuvioMotion.tokens.durations.sidebarPanelOut, easing = LinearOutSlowInEasing)
            }
        },
        label = "sidebarExpandProgress"
    ) { expanded ->
        if (expanded) 1f else 0f
    }

    val sidebarShowExpandedPanel by remember { derivedStateOf { sidebarExpandProgressState.value > 0.01f } }
    val sidebarShowCollapsedPill by remember { derivedStateOf { sidebarExpandProgressState.value < 0.98f } }

    var panelBoundsInWindow by remember { mutableStateOf<android.graphics.Rect?>(null) }
    var legacyBlurImageBitmap by remember { mutableStateOf<ImageBitmap?>(null) }
    var legacyBlurRawBitmap by remember { mutableStateOf<android.graphics.Bitmap?>(null) }

    DisposableEffect(Unit) {
        onDispose {
            legacyBlurImageBitmap = null
            legacyBlurRawBitmap?.let { bmp -> if (!bmp.isRecycled) bmp.recycle() }
            legacyBlurRawBitmap = null
        }
    }

    LaunchedEffect(isSidebarExpanded, sidebarShowExpandedPanel, useLegacySnapshotBlur) {
        if (!useLegacySnapshotBlur || (!isSidebarExpanded && !sidebarShowExpandedPanel)) {
            legacyBlurImageBitmap = null
            legacyBlurRawBitmap?.let { bmp -> if (!bmp.isRecycled) bmp.recycle() }
            legacyBlurRawBitmap = null
        }
    }

    // Non-blocking Android < 12 blur snapshot: panel opens immediately at Frame 0 with
    // translucent scrim, then composites the blurred bitmap underneath once ready.
    LaunchedEffect(isSidebarExpanded, useLegacySnapshotBlur, showSidebar) {
        if (!showSidebar || !useLegacySnapshotBlur || !isSidebarExpanded) {
            return@LaunchedEffect
        }
        withFrameNanos { }
        val window = hostContext.findHostWindow() ?: return@LaunchedEffect
        val bounds = panelBoundsInWindow ?: return@LaunchedEffect
        val blurRadiusPx = with(hostDensity) { blurPanelRadius.toPx() }
        val captured = captureBlurredWindowRegion(
            window = window,
            regionInWindow = bounds,
            blurRadiusPx = blurRadiusPx
        )
        if (captured != null) {
            val previous = legacyBlurRawBitmap
            legacyBlurRawBitmap = captured
            legacyBlurImageBitmap = captured.asImageBitmap()
            if (previous != null && previous !== captured && !previous.isRecycled) {
                previous.recycle()
            }
        }
    }

    SidebarFocusRecoveryEffect(
        drawerItems = drawerItems,
        selectedDrawerRoute = selectedDrawerRoute,
        drawerItemFocusRequesters = drawerItemFocusRequesters,
        sidebarOwnsFocus = showSidebar && isSidebarExpanded,
        sidebarHasFocus = sidebarHasFocus
    )

    if (!((showSidebar && (sidebarVisible || sidebarShowExpandedPanel)) || sidebarHasPresence)) {
        return
    }

    val panelShape = remember(sidebarTokens.panelRadius) {
        RoundedCornerShape(sidebarTokens.panelRadius)
    }
    val showExpandedPanel = isSidebarExpanded || sidebarShowExpandedPanel

    Box(modifier = modifier) {
        if (showSidebar && showExpandedPanel) {
            Box(
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .width(sidebarTokens.expandedWidth)
                    .fillMaxHeight()
                    .padding(
                        start = NuvioTheme.spacing.lg - NuvioTheme.spacing.xxs,
                        top = NuvioTheme.spacing.lg,
                        bottom = NuvioTheme.spacing.md,
                        end = NuvioTheme.spacing.sm
                    )
                    .selectableGroup()
                    .onFocusChanged { sidebarHasFocus = it.hasFocus }
                    .onPreviewKeyEvent { keyEvent ->
                        if (!isSidebarExpanded || keyEvent.type != KeyEventType.KeyDown) {
                            return@onPreviewKeyEvent false
                        }
                        val focusedIdx = focusedDrawerIndexState.intValue
                        val collapseKey = if (isRtl) Key.DirectionLeft else Key.DirectionRight
                        val stayKey = if (isRtl) Key.DirectionRight else Key.DirectionLeft
                        when (keyEvent.key) {
                            Key.DirectionUp -> {
                                when {
                                    focusedIdx == sidebarTopBoundaryIndex -> true
                                    focusedIdx == 0 && hasSidebarProfileItem -> {
                                        runCatching { profileFocusRequester.requestFocus() }
                                        true
                                    }
                                    focusedIdx > 0 && focusedIdx < drawerItems.size -> {
                                        val prevRoute = drawerItems[focusedIdx - 1].route
                                        runCatching { drawerItemFocusRequesters[prevRoute]?.requestFocus() }
                                        true
                                    }
                                    else -> {
                                        focusManager.moveFocus(FocusDirection.Up)
                                        true
                                    }
                                }
                            }
                            Key.DirectionDown -> {
                                when {
                                    focusedIdx == drawerItems.lastIndex -> true
                                    focusedIdx == drawerItems.size && hasSidebarProfileItem -> {
                                        drawerItems.firstOrNull()?.route?.let { route ->
                                            runCatching { drawerItemFocusRequesters[route]?.requestFocus() }
                                        }
                                        true
                                    }
                                    focusedIdx >= 0 && focusedIdx < drawerItems.lastIndex -> {
                                        val nextRoute = drawerItems[focusedIdx + 1].route
                                        runCatching { drawerItemFocusRequesters[nextRoute]?.requestFocus() }
                                        true
                                    }
                                    else -> {
                                        focusManager.moveFocus(FocusDirection.Down)
                                        true
                                    }
                                }
                            }
                            collapseKey -> {
                                onCloseSidebar()
                                true
                            }
                            stayKey -> true
                            else -> false
                        }
                    }
            ) {
                ModernSidebarBlurPanel(
                    drawerItems = drawerItems,
                    selectedDrawerRoute = selectedDrawerRoute,
                    keepSidebarFocusDuringCollapse = keepSidebarFocusDuringCollapse,
                    sidebarLabelAlpha = 1f,
                    sidebarIconScale = 1f,
                    sidebarExpandProgressState = sidebarExpandProgressState,
                    glass = modernSidebarGlass,
                    sidebarHazeState = sidebarHazeState,
                    panelShape = panelShape,
                    drawerItemFocusRequesters = drawerItemFocusRequesters,
                    onDrawerItemFocused = { focusedDrawerIndexState.intValue = it },
                    onDrawerItemClick = onDrawerItemClick,
                    activeProfileName = activeProfileName,
                    activeProfileColorHex = activeProfileColorHex,
                    activeProfileAvatarImageUrl = activeProfileAvatarImageUrl,
                    showProfileSelector = showProfileSelector,
                    onSwitchProfile = onSwitchProfile,
                    profileFocusRequester = profileFocusRequester,
                    useLegacySnapshotBlur = useLegacySnapshotBlur,
                    legacyBlurImageBitmap = legacyBlurImageBitmap,
                    onPanelBoundsChanged = if (useLegacySnapshotBlur) {
                        { bounds -> panelBoundsInWindow = bounds }
                    } else null
                )
            }
        }

        if (
            !sidebarCollapsed &&
            sidebarShowCollapsedPill &&
            selectedDrawerRoute != Screen.Search.route
        ) {
            CollapsedSidebarPillHost(
                showSidebar = showSidebar,
                isSidebarExpanded = isSidebarExpanded,
                selectedDrawerItem = selectedDrawerItem,
                glass = modernSidebarGlass,
                translucent = useLegacySnapshotBlur,
                pillController = pillController,
                sidebarExpandProgressState = sidebarExpandProgressState,
                sidebarPresenceState = sidebarPresenceState,
                onExpand = onOpenSidebar,
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .offset {
                        IntOffset(
                            (NuvioTheme.spacing.lg - NuvioTheme.spacing.xxs).roundToPx(),
                            NuvioTheme.spacing.lg.roundToPx()
                        )
                    }
            )
        }
    }
}

@Composable
private fun CollapsedSidebarPillHost(
    showSidebar: Boolean,
    isSidebarExpanded: Boolean,
    selectedDrawerItem: DrawerItem,
    glass: SidebarGlass,
    translucent: Boolean,
    pillController: SidebarPillController,
    sidebarExpandProgressState: State<Float>,
    sidebarPresenceState: State<Float>,
    onExpand: () -> Unit,
    modifier: Modifier = Modifier
) {
    val iconOnly = pillController.iconOnly
    val expandRequestCount = pillController.expandRequestCount

    LaunchedEffect(iconOnly, showSidebar, isSidebarExpanded, expandRequestCount) {
        if (!showSidebar || iconOnly || isSidebarExpanded) {
            return@LaunchedEffect
        }
        delay(SIDEBAR_AUTO_COLLAPSE_DELAY_MS)
        pillController.collapseToIcon()
    }

    CollapsedSidebarPill(
        label = selectedDrawerItem.label,
        iconRes = selectedDrawerItem.iconRes,
        icon = selectedDrawerItem.icon,
        iconOnly = iconOnly,
        glass = glass,
        translucent = translucent,
        modifier = modifier.graphicsLayer {
            val progress = sidebarExpandProgressState.value
            val presence = sidebarPresenceState.value
            alpha = (1f - progress) * presence
            translationX = -(1f - presence) * 80.dp.toPx()
            val s = 0.9f + (0.1f * (1f - progress))
            scaleX = s
            scaleY = s
            transformOrigin = TransformOrigin(0f, 0f)
        },
        onExpand = onExpand
    )
}

@Composable
internal fun CollapsedSidebarPill(
    label: String,
    iconRes: Int?,
    icon: ImageVector?,
    iconOnly: Boolean,
    glass: SidebarGlass = SidebarGlass.NONE,
    translucent: Boolean = false,
    modifier: Modifier = Modifier,
    onExpand: () -> Unit
) {
    val pillShape = RoundedCornerShape(NuvioRadii.tokens.full)
    val isTranslucent = glass != SidebarGlass.NONE || translucent
    val defaultPillColor = remember(isTranslucent) {
        Color(0xFF1C1C1E).copy(alpha = if (isTranslucent) 0.78f else 0.96f)
    }
    val pillBackgroundColor = sidebarGlassColor(glass, defaultPillColor)

    Row(
        modifier = modifier
            .focusProperties { canFocus = false }
            .clickable(
                interactionSource = null,
                indication = null,
                onClick = onExpand
            )
            .semantics {
                role = Role.Button
                contentDescription = label
            }
            .padding(horizontal = NuvioTheme.spacing.hairline, vertical = NuvioTheme.spacing.xxs),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier
                .height(NuvioTheme.sizes.player.control)
                .clip(pillShape)
                .background(color = pillBackgroundColor, shape = pillShape)
        ) {
            Row(
                modifier = Modifier
                    .align(Alignment.CenterStart)
                    .fillMaxHeight()
                    .padding(start = 5.dp, end = 5.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier
                        .size(NuvioTheme.sizes.sidebar.leadingVisual),
                    contentAlignment = Alignment.Center
                ) {
                    DrawerItemIcon(
                        iconRes = iconRes,
                        icon = icon,
                        tint = NuvioTheme.colors.text.onOverlay,
                        modifier = Modifier
                            .size(NuvioTheme.sizes.sidebar.leadingVisual - NuvioTheme.spacing.md)
                            .offset(y = (-0.5).dp)
                    )
                }

                if (!iconOnly) {
                    Text(
                        text = label,
                        color = NuvioTheme.colors.text.onOverlay,
                        style = androidx.tv.material3.MaterialTheme.typography.titleLarge.copy(
                            lineHeight = 30.sp
                        ),
                        modifier = Modifier
                            .padding(start = 9.dp, end = NuvioTheme.spacing.md - 5.dp)
                            .offset(y = (-0.5).dp),
                        maxLines = 1
                    )
                }
            }
        }
    }
}

internal fun navigateToDrawerRoute(
    navController: NavHostController,
    currentRoute: String?,
    targetRoute: String
) {
    // [CUSTOM-HOOK: M03-LiveTv]
    if (targetRoute == Screen.LiveTv.route) {
        FastShellHooks.onLiveTvDrawerClick()
    }
    if (currentRoute == targetRoute) {
        if (targetRoute == Screen.Home.route) {
            // Scroll Home to top by clearing saved focus/scroll state on the ViewModel.
            val homeEntry = try {
                navController.getBackStackEntry(Screen.Home.route)
            } catch (_: IllegalArgumentException) {
                // "home" not yet on the back stack (e.g. nav graph not fully initialized).
                return
            }
            val homeViewModel = androidx.lifecycle.ViewModelProvider(homeEntry)[com.nuvio.tv.ui.screens.home.HomeViewModel::class.java]
            homeViewModel.requestScrollToTop()
        }
        return
    }
    try {
        navController.navigate(targetRoute) {
            popUpTo(navController.graph.startDestinationId) {
                saveState = true
            }
            launchSingleTop = true
            restoreState = true
        }
    } catch (e: IllegalArgumentException) {
        Log.w("NuvioNavigation", "Route not found in nav graph: $targetRoute", e)
    }
}

internal fun isBlockedContentKey(key: Key): Boolean {
    return key == Key.DirectionUp ||
        key == Key.DirectionDown ||
        key == Key.DirectionLeft ||
        key == Key.DirectionRight ||
        key == Key.DirectionCenter ||
        key == Key.Enter
}

@Composable
private fun DrawerItemIcon(
    iconRes: Int?,
    icon: ImageVector?,
    modifier: Modifier = Modifier,
    tint: Color = androidx.tv.material3.LocalContentColor.current,
    brush: Brush? = null
) {
    val iconModifier = if (brush == null) {
        modifier
    } else {
        modifier
            .graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }
            .drawWithCache {
                onDrawWithContent {
                    drawContent()
                    drawRect(brush = brush, blendMode = BlendMode.SrcIn)
                }
            }
    }
    val iconTint = if (brush == null) tint else Color.White
    when {
        icon != null -> Icon(
            imageVector = icon,
            contentDescription = null,
            tint = iconTint,
            modifier = iconModifier
        )

        iconRes != null -> Icon(
            painter = rememberRawSvgPainter(iconRes),
            contentDescription = null,
            tint = iconTint,
            modifier = iconModifier
        )
    }
}

@Composable
internal fun StartupSplashOverlay(
    showSplash: Boolean,
    startupDestination: StartupDestination,
    splashBackground: SplashBackground,
    intro: LaunchAnimationState? = null,
    onSplashHidden: () -> Unit
) {
    val animatedSplashAlpha = animateFloatAsState(
        targetValue = if (showSplash) 1f else 0f,
        animationSpec = tween(if (showSplash) 0 else 400),
        label = "startupSplashAlpha"
    )
    val splashVisible by remember(showSplash) {
        derivedStateOf { showSplash || animatedSplashAlpha.value > 0f }
    }
    LaunchedEffect(splashVisible, showSplash, startupDestination) {
        if (!splashVisible && !showSplash && startupDestination != StartupDestination.ProfileSelection) {
            onSplashHidden()
        }
    }
    if (splashVisible) {
        val modifier = Modifier.graphicsLayer {
            alpha = if (showSplash) 1f else animatedSplashAlpha.value
        }
        val initialLaunch = remember { intro?.playing == true }
        if (initialLaunch && intro != null) {
            LaunchAnimation(intro, fadingOut = !showSplash, modifier = modifier)
            return
        }
        com.nuvio.tv.ui.components.StartupSplashScreen(
            profileColorHex = splashBackground.profileColorHex,
            profileBackgroundUrl = splashBackground.backgroundUrl,
            backgroundCacheKey = splashBackground.backgroundCacheKey,
            skipGradient = splashBackground.skipGradient,
            brandWordmarkRes = splashBackground.brandWordmarkRes,
            modifier = modifier
        )
    }
}

object LocaleCache {
    const val UNSET = "__UNSET__"

    @Volatile
    var localeTag: String = UNSET
}
