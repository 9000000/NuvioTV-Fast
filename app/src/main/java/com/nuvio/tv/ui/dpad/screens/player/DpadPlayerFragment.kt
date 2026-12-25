package com.nuvio.tv.ui.dpad.screens.player

import android.graphics.Color
import android.os.Bundle
import android.view.KeyEvent
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.view.WindowManager
import android.widget.FrameLayout
import androidx.activity.OnBackPressedCallback
import androidx.fragment.app.Fragment
import androidx.fragment.app.viewModels
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import androidx.media3.common.Player
import androidx.media3.common.text.CueGroup
import androidx.media3.ui.PlayerView
import com.nuvio.tv.core.player.PlayerWindowBackdrop
import com.nuvio.tv.data.local.InternalPlayerEngine
import com.nuvio.tv.ui.dpad.navigation.NavDestination
import com.nuvio.tv.ui.dpad.navigation.requireAppNavigator
import com.nuvio.tv.ui.dpad.theme.NativeThemeController
import com.nuvio.tv.ui.screens.player.NuvioMpvSurfaceView
import com.nuvio.tv.ui.screens.player.PlayerEvent
import com.nuvio.tv.ui.screens.player.PlayerUiState
import com.nuvio.tv.ui.screens.player.PlayerViewModel
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.launch
import javax.inject.Inject

/**
 * Pure Android View + [DpadRecyclerView] Video Player screen (ExoPlayer + MPV).
 * Replaces the 4,854-line Compose `PlayerScreen.kt` with zero Compose/Haze overhead.
 */
@AndroidEntryPoint
class DpadPlayerFragment : Fragment() {

    @Inject lateinit var themeController: NativeThemeController

    private val viewModel: PlayerViewModel by viewModels()

    private var rootFrame: FrameLayout? = null
    private var videoHost: FrameLayout? = null
    private var exoPlayerView: PlayerView? = null
    private var mpvSurfaceView: NuvioMpvSurfaceView? = null
    private var subtitleOverlay: NativeStyledSubtitleOverlayView? = null
    private var hudOverlay: NativePlayerHudOverlayView? = null
    private var sidePanels: NativePlayerSidePanels? = null

    private var activeEngine: InternalPlayerEngine? = null
    private var boundExoPlayer: Player? = null
    private var latestUiState: PlayerUiState = PlayerUiState()
    private var transparentBackdropAcquired: Boolean = false

    private val exoCueListener = object : Player.Listener {
        override fun onCues(cueGroup: CueGroup) {
            subtitleOverlay?.setExoCues(cueGroup.cues)
        }
    }

    private val backCallback = object : OnBackPressedCallback(true) {
        override fun handleOnBackPressed() {
            val panels = sidePanels
            if (panels != null && panels.isPanelVisible() && panels.dismissActivePanel(latestUiState)) {
                return
            }
            if (latestUiState.showControls || latestUiState.showSeekOverlay) {
                viewModel.hideControls()
                return
            }
            isEnabled = false
            requireAppNavigator().popBackStack()
        }
    }

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View {
        val ctx = requireContext()
        val tokens = themeController.tokens.value

        val root = object : FrameLayout(ctx) {
            override fun dispatchKeyEvent(event: KeyEvent): Boolean {
                if (handlePlayerKeyEvent(event)) return true
                return super.dispatchKeyEvent(event)
            }
        }.apply {
            layoutParams = ViewGroup.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT
            )
            setBackgroundColor(Color.BLACK)
            keepScreenOn = true
            isFocusable = true
            isFocusableInTouchMode = true
        }
        rootFrame = root

        val surfaceHost = FrameLayout(ctx).apply {
            isFocusable = false
            descendantFocusability = ViewGroup.FOCUS_BLOCK_DESCENDANTS
        }
        videoHost = surfaceHost
        root.addView(surfaceHost, FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT))

        val subtitles = NativeStyledSubtitleOverlayView(ctx)
        subtitleOverlay = subtitles
        root.addView(subtitles, FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT))

        val hud = NativePlayerHudOverlayView(ctx).apply {
            applyTheme(tokens)
            onPlayerEvent = { ev -> viewModel.onEvent(ev) }
            onNavigateBack = { requireAppNavigator().popBackStack() }
            onOpenRecommendation = { id, type ->
                requireAppNavigator().navigate(
                    NavDestination.Detail(itemId = id, itemType = type),
                    popCurrent = true
                )
            }
        }
        hudOverlay = hud
        root.addView(hud, FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT))

        val panels = NativePlayerSidePanels(ctx).apply {
            applyTheme(tokens)
            onPlayerEvent = { ev -> viewModel.onEvent(ev) }
            streamInfoProvider = { viewModel.getStreamInfoSnapshot() }
        }
        sidePanels = panels
        root.addView(panels, FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT))

        return root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        requireActivity().window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        requireActivity().onBackPressedDispatcher.addCallback(viewLifecycleOwner, backCallback)

        viewModel.attachHostActivity(requireActivity())
        viewModel.startInitialPlaybackIfNeeded()

        viewLifecycleOwner.lifecycleScope.launch {
            viewLifecycleOwner.repeatOnLifecycle(Lifecycle.State.STARTED) {
                launch {
                    themeController.tokens.collect { tokens ->
                        hudOverlay?.applyTheme(tokens)
                        sidePanels?.applyTheme(tokens)
                    }
                }
                launch {
                    combine(
                        viewModel.uiState,
                        viewModel.playbackTimeline,
                        viewModel.streamingStats,
                        viewModel.postPlayRecommendationUiState
                    ) { ui, timeline, stats, rec -> PlayerQuad(ui, timeline, stats, rec) }
                        .collect { (ui, timeline, stats, rec) ->
                            latestUiState = ui
                            ensureVideoSurface(ui)
                            updateTransparentBackdrop(ui.transparentLetterbox)
                            rootFrame?.setBackgroundColor(if (ui.transparentLetterbox) Color.TRANSPARENT else Color.BLACK)

                            hudOverlay?.render(ui, timeline, stats, rec)
                            sidePanels?.render(ui)

                            val lift = hudOverlay?.getControlBarLiftPx() ?: 0f
                            subtitleOverlay?.updateStyle(
                                newStyle = ui.effectiveSubtitleStyle,
                                newLiftPx = lift,
                                hideVisualSubtitles = ui.shouldHideVisualSubtitles
                            )
                            mpvSurfaceView?.setTtsHideSubtitles(ui.shouldHideVisualSubtitles)

                            if (ui.pendingExitReason != null) {
                                viewModel.consumePendingExitReason()
                                requireAppNavigator().popBackStack()
                            }
                        }
                }
            }
        }
    }

    override fun onResume() {
        super.onResume()
        viewModel.resumeForLifecycle()
    }

    override fun onPause() {
        viewModel.pauseForLifecycle()
        super.onPause()
    }

    override fun onStop() {
        viewModel.stopScrobbleForBackground()
        super.onStop()
    }

    override fun onDestroyView() {
        activity?.window?.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        updateTransparentBackdrop(false)
        detachExoPlayer()
        detachMpvView()
        viewModel.attachHostActivity(null)
        rootFrame = null
        videoHost = null
        subtitleOverlay = null
        hudOverlay = null
        sidePanels = null
        activeEngine = null
        super.onDestroyView()
    }

    override fun onDestroy() {
        if (isRemoving || activity?.isFinishing == true) {
            viewModel.stopAndRelease()
        }
        super.onDestroy()
    }

    private fun ensureVideoSurface(ui: PlayerUiState) {
        val host = videoHost ?: return
        val engine = ui.internalPlayerEngine
        if (engine != activeEngine) {
            activeEngine = engine
            host.removeAllViews()
            detachExoPlayer()
            detachMpvView()

            if (engine == InternalPlayerEngine.MVP_PLAYER) {
                val mpv = NuvioMpvSurfaceView(requireContext()).apply {
                    isFocusable = false
                    isFocusableInTouchMode = false
                    setTtsHideSubtitles(ui.shouldHideVisualSubtitles)
                }
                mpvSurfaceView = mpv
                host.addView(mpv, FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT))
                viewModel.attachMpvView(mpv)
            } else {
                val pv = PlayerView(requireContext()).apply {
                    useController = false
                    isFocusable = false
                    isFocusableInTouchMode = false
                    descendantFocusability = ViewGroup.FOCUS_BLOCK_DESCENDANTS
                    keepScreenOn = false
                    resizeMode = ui.resizeMode
                }
                exoPlayerView = pv
                host.addView(pv, FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT))
                pv.subtitleView?.visibility = View.GONE
                viewModel.bindExoSubtitleView(pv.subtitleView)
            }
        }

        if (engine == InternalPlayerEngine.EXOPLAYER) {
            val pv = exoPlayerView ?: return
            pv.resizeMode = ui.resizeMode
            val exo = viewModel.exoPlayer
            if (exo !== boundExoPlayer) {
                boundExoPlayer?.removeListener(exoCueListener)
                boundExoPlayer = exo
                pv.player = exo
                exo?.addListener(exoCueListener)
            }
        }
    }

    private fun updateTransparentBackdrop(requested: Boolean) {
        if (requested && !transparentBackdropAcquired) {
            PlayerWindowBackdrop.acquireTransparent()
            transparentBackdropAcquired = true
        } else if (!requested && transparentBackdropAcquired) {
            PlayerWindowBackdrop.releaseTransparent()
            transparentBackdropAcquired = false
        }
    }

    private fun detachExoPlayer() {
        boundExoPlayer?.removeListener(exoCueListener)
        boundExoPlayer = null
        exoPlayerView?.player = null
        viewModel.bindExoSubtitleView(null)
        exoPlayerView = null
    }

    private fun detachMpvView() {
        if (mpvSurfaceView != null) {
            viewModel.attachMpvView(null)
            mpvSurfaceView = null
        }
    }

    private fun handlePlayerKeyEvent(event: KeyEvent): Boolean {
        if (event.action != KeyEvent.ACTION_DOWN) return false
        viewModel.onUserInteraction()

        // Let active side panels handle all D-pad events natively
        if (sidePanels?.isPanelVisible() == true) {
            return false
        }

        val controlsVisible = latestUiState.showControls || latestUiState.showSeekOverlay
        return when (event.keyCode) {
            KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE -> {
                viewModel.onEvent(PlayerEvent.OnPlayPause)
                true
            }
            KeyEvent.KEYCODE_MEDIA_PLAY -> {
                viewModel.onEvent(PlayerEvent.OnSetPlaybackPaused(false))
                true
            }
            KeyEvent.KEYCODE_MEDIA_PAUSE -> {
                viewModel.onEvent(PlayerEvent.OnSetPlaybackPaused(true))
                true
            }
            KeyEvent.KEYCODE_MEDIA_FAST_FORWARD -> {
                viewModel.onEvent(PlayerEvent.OnSeekForward)
                true
            }
            KeyEvent.KEYCODE_MEDIA_REWIND -> {
                viewModel.onEvent(PlayerEvent.OnSeekBackward)
                true
            }
            KeyEvent.KEYCODE_INFO, KeyEvent.KEYCODE_MENU -> {
                viewModel.onEvent(PlayerEvent.OnShowStreamInfo)
                true
            }
            KeyEvent.KEYCODE_CAPTIONS -> {
                viewModel.onEvent(PlayerEvent.OnShowSubtitleOverlay)
                true
            }
            KeyEvent.KEYCODE_DPAD_CENTER, KeyEvent.KEYCODE_ENTER -> {
                if (!controlsVisible && latestUiState.error == null) {
                    viewModel.onEvent(PlayerEvent.OnToggleControls)
                    true
                } else {
                    false
                }
            }
            KeyEvent.KEYCODE_DPAD_LEFT -> {
                if (!controlsVisible && latestUiState.error == null) {
                    viewModel.onEvent(PlayerEvent.OnSeekBackward)
                    true
                } else {
                    false
                }
            }
            KeyEvent.KEYCODE_DPAD_RIGHT -> {
                if (!controlsVisible && latestUiState.error == null) {
                    viewModel.onEvent(PlayerEvent.OnSeekForward)
                    true
                } else {
                    false
                }
            }
            KeyEvent.KEYCODE_DPAD_UP, KeyEvent.KEYCODE_DPAD_DOWN -> {
                if (!controlsVisible && latestUiState.error == null) {
                    viewModel.onEvent(PlayerEvent.OnToggleControls)
                    true
                } else {
                    false
                }
            }
            else -> false
        }
    }

    private data class PlayerQuad<A, B, C, D>(val a: A, val b: B, val c: C, val d: D)
}
