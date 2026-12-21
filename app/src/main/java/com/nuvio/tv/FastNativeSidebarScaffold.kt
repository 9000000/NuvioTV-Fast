package com.nuvio.tv

import android.os.Build
import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.FastOutLinearInEasing
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearOutSlowInEasing
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.core.updateTransition
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusDirection
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInWindow
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.viewinterop.AndroidView
import androidx.navigation.NavHostController
import com.nuvio.tv.ui.components.NativeSidebarView
import com.nuvio.tv.ui.components.captureBlurredWindowRegion
import com.nuvio.tv.ui.components.findHostWindow
import com.nuvio.tv.ui.navigation.NuvioNavHost
import com.nuvio.tv.ui.navigation.Screen
import com.nuvio.tv.ui.theme.NuvioComponents
import com.nuvio.tv.ui.theme.NuvioMotion
import com.nuvio.tv.ui.theme.NuvioStrokes
import com.nuvio.tv.ui.theme.NuvioTheme
import com.nuvio.tv.ui.util.isRtlLayout
import dev.chrisbanes.haze.HazeInputScale
import dev.chrisbanes.haze.HazeState
import dev.chrisbanes.haze.hazeEffect
import dev.chrisbanes.haze.hazeSource
import kotlinx.coroutines.delay

private const val FAST_SIDEBAR_PILL_COLLAPSE_DELAY_MS = 3_000L
private const val FAST_SIDEBAR_FOCUS_RECOVERY_TIMEOUT_MS = 3_000L

/**
 * Isolated native-View TV sidebar host ([NativeSidebarView] + Android < 12 PixelCopy snapshot blur
 * + Android 12+ realtime Haze blur).
 *
 * Preserves standard upstream Back behavior (Decision 5A):
 * - Back while sidebar is closed opens the sidebar.
 * - Back while sidebar is open invokes [onExitApp] (which honors `confirmExitEnabled`).
 */
@Composable
internal fun FastNativeSidebarScaffold(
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
    modernSidebarBlurEnabled: Boolean,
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
    val sidebarTokens = NuvioComponents.tokens.sidebar
    val openSidebarWidth = sidebarTokens.expandedWidth

    val focusManager = LocalFocusManager.current
    val isRtl = isRtlLayout()
    val keyboardController = LocalSoftwareKeyboardController.current

    var isSidebarExpanded by remember { mutableStateOf(false) }
    var sidebarCollapsePending by remember { mutableStateOf(false) }
    var pendingContentFocusTransfer by remember { mutableStateOf(false) }
    var nativeSidebarRef by remember { mutableStateOf<NativeSidebarView?>(null) }
    var sidebarHasFocus by remember { mutableStateOf(false) }
    val sidebarFocusRequester = remember { FocusRequester() }
    var isFloatingPillIconOnly by remember { mutableStateOf(false) }
    var pillExpandRequestCount by remember { mutableIntStateOf(0) }
    val keepFloatingPillExpanded = false

    val openSidebarNow: () -> Unit = {
        isSidebarExpanded = true
        sidebarCollapsePending = false
        pendingContentFocusTransfer = false
        nativeSidebarRef?.takeIf { it.isAttachedToWindow }?.let { view ->
            view.resetClosingState()
            view.setSelectedRoute(selectedDrawerRoute)
            runCatching { sidebarFocusRequester.requestFocus() }
            view.requestSidebarFocus(selectedDrawerRoute)
        }
    }

    val closeSidebarToContent: () -> Unit = {
        nativeSidebarRef?.prepareForDetach()
        sidebarHasFocus = false
        isSidebarExpanded = false
        sidebarCollapsePending = false
        pendingContentFocusTransfer = true
        runCatching { contentFocusRequester.requestFocus() }
    }

    val handleSidebarItemClick: (String) -> Unit = { targetRoute ->
        nativeSidebarRef?.prepareForDetach()
        sidebarHasFocus = false
        keyboardController?.hide()
        onNavigate(targetRoute)
        navigateToDrawerRoute(
            navController = navController,
            currentRoute = currentRoute,
            targetRoute = targetRoute
        )
        isSidebarExpanded = false
        sidebarCollapsePending = false
        pendingContentFocusTransfer = currentRoute == targetRoute
    }

    LaunchedEffect(showSidebar) {
        if (!showSidebar) {
            nativeSidebarRef?.prepareForDetach()
            sidebarHasFocus = false
            isSidebarExpanded = false
            sidebarCollapsePending = false
            pendingContentFocusTransfer = false
            isFloatingPillIconOnly = false
        }
    }

    LaunchedEffect(currentRoute) {
        if (isSidebarExpanded && showSidebar) {
            sidebarCollapsePending = true
        }
    }

    LaunchedEffect(keepFloatingPillExpanded, showSidebar) {
        if (!showSidebar || keepFloatingPillExpanded) {
            isFloatingPillIconOnly = false
        }
    }

    LaunchedEffect(selectedDrawerRoute) {
        if (showSidebar && !isSidebarExpanded) {
            isFloatingPillIconOnly = false
            pillExpandRequestCount++
        }
    }

    // Standard upstream Back behavior (Decision 5A):
    // Closed -> open sidebar; Open -> trigger onExitApp (honoring confirmExitEnabled).
    BackHandler(enabled = currentRoute in rootRoutes && !isSidebarExpanded && !sidebarCollapsePending) {
        openSidebarNow()
    }

    BackHandler(enabled = currentRoute in rootRoutes && isSidebarExpanded && !sidebarCollapsePending) {
        if (longPressBackHeld.value) return@BackHandler
        onExitApp()
    }

    LaunchedEffect(sidebarCollapsePending, isSidebarExpanded, showSidebar) {
        if (!showSidebar || !sidebarCollapsePending) {
            return@LaunchedEffect
        }
        if (!isSidebarExpanded) {
            sidebarCollapsePending = false
            return@LaunchedEffect
        }
        delay(95L)
        nativeSidebarRef?.prepareForDetach()
        sidebarHasFocus = false
        isSidebarExpanded = false
        sidebarCollapsePending = false
    }

    LaunchedEffect(isFloatingPillIconOnly, keepFloatingPillExpanded, showSidebar, isSidebarExpanded, pillExpandRequestCount) {
        if (!showSidebar || isFloatingPillIconOnly || keepFloatingPillExpanded || isSidebarExpanded) {
            return@LaunchedEffect
        }
        delay(FAST_SIDEBAR_PILL_COLLAPSE_DELAY_MS)
        isFloatingPillIconOnly = true
    }

    val sidebarVisible = showSidebar && (isSidebarExpanded || !sidebarCollapsed)
    val sidebarHazeState = remember { HazeState() }
    val animationEasing = if (sidebarVisible) FastOutSlowInEasing else FastOutLinearInEasing
    val sidebarSurfaceAlpha by animateFloatAsState(
        targetValue = if (isSidebarExpanded) 1f else 0f,
        animationSpec = if (NuvioTheme.animationsEnabled) {
            tween(durationMillis = if (isSidebarExpanded) 220 else 180, easing = animationEasing)
        } else {
            tween(durationMillis = 0)
        },
        label = "fastSidebarSurfaceAlpha"
    )
    val sidebarTransition = updateTransition(
        targetState = isSidebarExpanded,
        label = "fastSidebarTransition"
    )
    val sidebarExpandProgress by sidebarTransition.animateFloat(
        transitionSpec = {
            if (!NuvioTheme.animationsEnabled) {
                tween(durationMillis = 0)
            } else if (targetState) {
                tween(durationMillis = NuvioMotion.tokens.durations.sidebarPanelIn, easing = FastOutSlowInEasing)
            } else {
                tween(durationMillis = NuvioMotion.tokens.durations.sidebarPanelOut, easing = LinearOutSlowInEasing)
            }
        },
        label = "fastSidebarExpandProgress"
    ) { expanded ->
        if (expanded) 1f else 0f
    }

    val sidebarBlocksContentKeys by remember { derivedStateOf { isSidebarExpanded || sidebarExpandProgress > 0.05f } }
    val sidebarShowExpandedPanel by remember { derivedStateOf { sidebarExpandProgress > 0.01f } }
    val sidebarShowCollapsedPill by remember { derivedStateOf { sidebarExpandProgress < 0.98f } }
    val supportsRealtimeHazeBlur = Build.VERSION.SDK_INT >= Build.VERSION_CODES.S
    val useRealtimeHazeBlur = modernSidebarBlurEnabled && supportsRealtimeHazeBlur
    val useLegacySnapshotBlur = modernSidebarBlurEnabled && !supportsRealtimeHazeBlur
    val shouldApplySidebarHaze = showSidebar && useRealtimeHazeBlur
    val sidebarTranslucent = modernSidebarBlurEnabled

    val hostContext = LocalContext.current
    val hostDensity = LocalDensity.current
    val blurPanelRadius = NuvioTheme.effects.blurPanel
    var panelBoundsInWindow by remember { mutableStateOf<android.graphics.Rect?>(null) }
    var legacyBlurImageBitmap by remember { mutableStateOf<ImageBitmap?>(null) }
    var legacyBlurRawBitmap by remember { mutableStateOf<android.graphics.Bitmap?>(null) }
    var legacyBlurCaptureReady by remember { mutableStateOf(false) }

    val awaitingLegacyBlurSnapshot = useLegacySnapshotBlur && isSidebarExpanded && !legacyBlurCaptureReady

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
            legacyBlurCaptureReady = false
        }
    }

    LaunchedEffect(isSidebarExpanded, useLegacySnapshotBlur, showSidebar) {
        if (!showSidebar || !useLegacySnapshotBlur || !isSidebarExpanded) {
            return@LaunchedEffect
        }
        try {
            withFrameNanos { }
            withFrameNanos { }
            val window = hostContext.findHostWindow()
            val bounds = panelBoundsInWindow
            if (window != null && bounds != null) {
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
        } finally {
            legacyBlurCaptureReady = true
        }
    }

    LaunchedEffect(isSidebarExpanded, sidebarCollapsePending, pendingContentFocusTransfer, showSidebar) {
        if (!showSidebar || !pendingContentFocusTransfer || isSidebarExpanded || sidebarCollapsePending) {
            return@LaunchedEffect
        }
        runCatching { contentFocusRequester.requestFocus() }
        delay(35L)
        runCatching { contentFocusRequester.requestFocus() }
        pendingContentFocusTransfer = false
    }

    LaunchedEffect(
        isSidebarExpanded,
        sidebarCollapsePending,
        showSidebar,
        selectedDrawerRoute,
        sidebarHasFocus,
        nativeSidebarRef
    ) {
        if (!showSidebar || !isSidebarExpanded || sidebarCollapsePending) {
            return@LaunchedEffect
        }
        val currentSidebar = nativeSidebarRef
        if (sidebarHasFocus && currentSidebar != null && currentSidebar.isAttachedToWindow && currentSidebar.hasFocus()) {
            return@LaunchedEffect
        }
        val targetRoute = selectedDrawerRoute ?: drawerItems.firstOrNull()?.route
        var attempt = 0
        var recoveryElapsedMs = 0L
        while (isSidebarExpanded && !sidebarCollapsePending) {
            val sidebar = nativeSidebarRef
            if (sidebar != null && sidebar.isAttachedToWindow) {
                if (sidebar.hasFocus()) {
                    sidebarHasFocus = true
                    return@LaunchedEffect
                }
                sidebar.resetClosingState()
                sidebar.setSelectedRoute(selectedDrawerRoute)
                runCatching { sidebarFocusRequester.requestFocus() }
                sidebar.requestSidebarFocus(targetRoute)
            }
            if (recoveryElapsedMs >= FAST_SIDEBAR_FOCUS_RECOVERY_TIMEOUT_MS) {
                // If focus cannot be restored, release the key trap so Home remains usable.
                closeSidebarToContent()
                return@LaunchedEffect
            }
            attempt++
            val retryDelayMs = if (attempt <= 15) 16L else 120L
            delay(retryDelayMs)
            recoveryElapsedMs += retryDelayMs
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .onPreviewKeyEvent { keyEvent ->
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
                .then(
                    if (shouldApplySidebarHaze) Modifier.hazeSource(state = sidebarHazeState)
                    else Modifier
                )
                .onPreviewKeyEvent { keyEvent ->
                    if (keyEvent.key == Key.Back) {
                        if (
                            keyEvent.type == KeyEventType.KeyDown &&
                            showSidebar &&
                            !isSidebarExpanded &&
                            !sidebarCollapsePending &&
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
                    val closeKey = if (isRtl) Key.DirectionLeft else Key.DirectionRight
                    if (
                        isSidebarExpanded &&
                        keyEvent.type == KeyEventType.KeyDown &&
                        keyEvent.key == closeKey
                    ) {
                        closeSidebarToContent()
                        return@onPreviewKeyEvent true
                    }
                    if (
                        isSidebarExpanded &&
                        !sidebarCollapsePending &&
                        sidebarBlocksContentKeys &&
                        keyEvent.type == KeyEventType.KeyDown &&
                        isBlockedContentKey(keyEvent.key)
                    ) {
                        val sidebar = nativeSidebarRef
                        if (sidebar != null && sidebar.isAttachedToWindow) {
                            if (!sidebar.hasFocus()) {
                                sidebar.resetClosingState()
                                sidebar.setSelectedRoute(selectedDrawerRoute)
                                runCatching { sidebarFocusRequester.requestFocus() }
                                sidebar.requestSidebarFocus(selectedDrawerRoute)
                            }
                            true
                        } else {
                            // Never trap the user in dead silence if the native sidebar failed to attach.
                            false
                        }
                    } else {
                        false
                    }
                }
                .onKeyEvent { keyEvent ->
                    if (showSidebar && !isSidebarExpanded && keyEvent.type == KeyEventType.KeyDown) {
                        if (!keepFloatingPillExpanded) {
                            when (keyEvent.key) {
                                Key.DirectionDown -> isFloatingPillIconOnly = true
                                Key.DirectionUp -> {
                                    isFloatingPillIconOnly = false
                                    pillExpandRequestCount++
                                }
                                else -> Unit
                            }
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
                LocalOpenSidebar provides if (showSidebar) {
                    { openSidebarNow() }
                } else null
            ) {
                NuvioNavHost(
                    navController = navController,
                    startDestination = startDestination,
                    hideBuiltInHeaders = hideBuiltInHeaders,
                    discoverIsRoot = Screen.Discover.route in rootRoutes
                )
            }
        }

        if (showSidebar && (sidebarVisible || sidebarShowExpandedPanel)) {
            val showExpandedPanel = isSidebarExpanded || sidebarShowExpandedPanel

            Box(
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .width(openSidebarWidth)
                    .fillMaxHeight()
                    .padding(
                        start = NuvioTheme.spacing.lg - NuvioTheme.spacing.xxs,
                        top = NuvioTheme.spacing.lg,
                        bottom = NuvioTheme.spacing.md,
                        end = NuvioTheme.spacing.sm
                    )
                    .graphicsLayer {
                        alpha = if (awaitingLegacyBlurSnapshot) 0f else sidebarSurfaceAlpha
                    }
                    .selectableGroup()
            ) {
                if (showExpandedPanel) {
                    val sidebarAccentColor = NuvioTheme.colors.Secondary.toArgb()
                    val panelShape = RoundedCornerShape(sidebarTokens.panelRadius)
                    val panelCornerRadiusPx = with(LocalDensity.current) { sidebarTokens.panelRadius.toPx() }
                    val delayedBlurProgress = ((sidebarExpandProgress - 0.34f) / 0.66f).coerceIn(0f, 1f)
                    val showRealtimePanelBlur = useRealtimeHazeBlur && delayedBlurProgress > 0f
                    val bgElevated = NuvioTheme.colors.BackgroundElevated
                    val borderBase = NuvioTheme.colors.Border
                    val isAmoledBlack = bgElevated == Color.Black
                    val hasActiveLegacyBlur = useLegacySnapshotBlur && legacyBlurImageBitmap != null
                    val panelBackgroundColor = remember(
                        sidebarTranslucent,
                        isAmoledBlack,
                        useLegacySnapshotBlur,
                        hasActiveLegacyBlur
                    ) {
                        val baseColor = if (isAmoledBlack) Color.Black else Color(0xFF161618)
                        val alpha = when {
                            sidebarTranslucent && (!useLegacySnapshotBlur || hasActiveLegacyBlur) -> 0.70f
                            sidebarTranslucent -> 0.88f
                            isAmoledBlack -> 1f
                            else -> 0.97f
                        }
                        baseColor.copy(alpha = alpha)
                    }
                    val panelBorderColor = if (!sidebarTranslucent && isAmoledBlack) {
                        borderBase.copy(alpha = 0.9f)
                    } else {
                        Color.Transparent
                    }
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .onGloballyPositioned { coords ->
                                val pos = coords.positionInWindow()
                                val size = coords.size
                                if (size.width > 0 && size.height > 0) {
                                    panelBoundsInWindow = android.graphics.Rect(
                                        pos.x.toInt(),
                                        pos.y.toInt(),
                                        (pos.x + size.width).toInt(),
                                        (pos.y + size.height).toInt()
                                    )
                                }
                            }
                            .clip(panelShape)
                            .then(
                                if (showRealtimePanelBlur) {
                                    Modifier.hazeEffect(state = sidebarHazeState) {
                                        blurRadius = blurPanelRadius * delayedBlurProgress
                                        noiseFactor = 0.04f * delayedBlurProgress
                                        inputScale = HazeInputScale.Fixed(0.66f)
                                    }
                                } else {
                                    Modifier
                                }
                            )
                    ) {
                        if (useLegacySnapshotBlur) {
                            legacyBlurImageBitmap?.let { blurredSnapshot ->
                                Image(
                                    bitmap = blurredSnapshot,
                                    contentDescription = null,
                                    contentScale = ContentScale.FillBounds,
                                    filterQuality = FilterQuality.Medium,
                                    modifier = Modifier.fillMaxSize()
                                )
                            }
                        }
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .background(color = panelBackgroundColor)
                                .then(
                                    if (panelBorderColor != Color.Transparent) {
                                        Modifier.border(
                                            width = NuvioStrokes.tokens.hairline,
                                            color = panelBorderColor,
                                            shape = panelShape
                                        )
                                    } else {
                                        Modifier
                                    }
                                )
                        )
                        AndroidView(
                            modifier = Modifier
                                .fillMaxSize()
                                .focusRequester(sidebarFocusRequester),
                            factory = { ctx ->
                                NativeSidebarView(ctx).apply {
                                    this.isFloating = true
                                    this.panelCornerRadiusPx = panelCornerRadiusPx
                                    this.accentColor = sidebarAccentColor
                                    nativeSidebarRef = this
                                    onFocusStateChanged = { focused ->
                                        if (nativeSidebarRef === this) {
                                            sidebarHasFocus = focused
                                        }
                                    }
                                    setHeader(
                                        profileName = activeProfileName,
                                        avatarColorHex = activeProfileColorHex,
                                        showProfile = showProfileSelector
                                    )
                                    setItems(drawerItems, selectedDrawerRoute)
                                    onDrawerItemClick = handleSidebarItemClick
                                    onNavigateRight = closeSidebarToContent
                                    onNavigateBack = {
                                        // Let Compose BackHandler in FastNativeSidebarScaffold handle KEYCODE_BACK
                                        // exactly once on ACTION_UP (prevents ACTION_DOWN + ACTION_UP double-fire).
                                        false
                                    }
                                    this.onSwitchProfile = onSwitchProfile
                                }
                            },
                            update = { view ->
                                nativeSidebarRef = view
                                view.onFocusStateChanged = { focused ->
                                    if (nativeSidebarRef === view) {
                                        sidebarHasFocus = focused
                                    }
                                }
                                view.panelCornerRadiusPx = panelCornerRadiusPx
                                view.accentColor = sidebarAccentColor
                                view.setHeader(
                                    profileName = activeProfileName,
                                    avatarColorHex = activeProfileColorHex,
                                    showProfile = showProfileSelector
                                )
                                view.setItems(drawerItems, selectedDrawerRoute)
                                view.setSelectedRoute(selectedDrawerRoute)
                                view.onDrawerItemClick = handleSidebarItemClick
                                view.onNavigateRight = closeSidebarToContent
                                view.onNavigateBack = { false }
                                view.onSwitchProfile = onSwitchProfile
                                if (isSidebarExpanded && !sidebarCollapsePending) {
                                    view.resetClosingState()
                                    if (!view.hasFocus()) {
                                        view.requestSidebarFocus(selectedDrawerRoute)
                                    }
                                }
                            },
                            onRelease = { view ->
                                view.onFocusStateChanged = null
                                view.prepareForDetach()
                                if (nativeSidebarRef === view) {
                                    nativeSidebarRef = null
                                    sidebarHasFocus = false
                                }
                            }
                        )
                    }
                }
            }

            if (
                !sidebarCollapsed &&
                sidebarShowCollapsedPill &&
                selectedDrawerRoute != Screen.Search.route
            ) {
                CollapsedSidebarPill(
                    label = selectedDrawerItem.label,
                    iconRes = selectedDrawerItem.iconRes,
                    icon = selectedDrawerItem.icon,
                    iconOnly = isFloatingPillIconOnly && !keepFloatingPillExpanded,
                    blurEnabled = useRealtimeHazeBlur,
                    translucent = sidebarTranslucent,
                    hazeState = if (useRealtimeHazeBlur) sidebarHazeState else null,
                    modifier = Modifier
                        .align(Alignment.TopStart)
                        .offset {
                            IntOffset(
                                (NuvioTheme.spacing.lg - NuvioTheme.spacing.xxs).roundToPx(),
                                NuvioTheme.spacing.lg.roundToPx()
                            )
                        }
                        .graphicsLayer {
                            alpha = if (awaitingLegacyBlurSnapshot) 0f else (1f - sidebarExpandProgress)
                        },
                    onExpand = openSidebarNow
                )
            }
        }
    }
}
