package com.nuvio.tv.ui.dpad.screens.stream

import android.content.Intent
import android.graphics.drawable.GradientDrawable
import android.net.Uri
import android.os.Bundle
import android.text.TextUtils
import android.util.TypedValue
import android.view.Gravity
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import androidx.fragment.app.Fragment
import androidx.fragment.app.viewModels
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import androidx.recyclerview.widget.DiffUtil
import androidx.recyclerview.widget.ListAdapter
import androidx.recyclerview.widget.RecyclerView
import coil3.imageLoader
import coil3.request.ImageRequest
import coil3.request.crossfade
import coil3.target.ImageViewTarget
import com.nuvio.tv.R
import com.nuvio.tv.core.torrent.TorrServerStreamProvider
import com.nuvio.tv.data.local.PlayerPreference
import com.nuvio.tv.domain.model.Stream
import com.nuvio.tv.domain.model.StreamDebridCacheState
import com.nuvio.tv.ui.dpad.container.DpadRowRecyclerView
import com.nuvio.tv.ui.dpad.container.DpadVerticalRecyclerView
import com.nuvio.tv.ui.dpad.icons.TvIcons
import com.nuvio.tv.ui.dpad.navigation.NavDestination
import com.nuvio.tv.ui.dpad.navigation.requireAppNavigator
import com.nuvio.tv.ui.dpad.theme.NativeThemeController
import com.nuvio.tv.ui.dpad.theme.NuvioNativeThemeTokens
import com.nuvio.tv.ui.dpad.widgets.TvActionButtonView
import com.nuvio.tv.ui.dpad.widgets.TvChoiceItem
import com.nuvio.tv.ui.dpad.widgets.TvChoiceListDialog
import com.nuvio.tv.ui.dpad.widgets.TvDialogOverlayView
import com.nuvio.tv.ui.dpad.widgets.TvEmptyStateView
import com.nuvio.tv.ui.dpad.widgets.TvErrorStateView
import com.nuvio.tv.ui.dpad.widgets.TvFilterChipView
import com.nuvio.tv.ui.dpad.widgets.TvLoadingIndicatorView
import com.nuvio.tv.ui.dpad.widgets.applyTvFont
import com.nuvio.tv.ui.dpad.widgets.dp
import com.nuvio.tv.ui.dpad.widgets.dpF
import com.nuvio.tv.ui.screens.stream.StreamPlaybackInfo
import com.nuvio.tv.ui.screens.stream.StreamScreenEvent
import com.nuvio.tv.ui.screens.stream.StreamScreenUiState
import com.nuvio.tv.ui.screens.stream.StreamScreenViewModel
import com.nuvio.tv.ui.screens.stream.streamResumeProgress
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import javax.inject.Inject

/**
 * Pure Android View + [DpadRecyclerView] Stream Source Picker screen.
 * Replaces Compose `StreamScreen` + Haze overlays with zero-alloc native ViewHolders.
 */
@AndroidEntryPoint
class DpadStreamFragment : Fragment() {

    @Inject lateinit var themeController: NativeThemeController

    private val viewModel: StreamScreenViewModel by viewModels()

    private var rootFrame: FrameLayout? = null
    private var backdropView: ImageView? = null
    private var scrimView: View? = null
    private var logoView: ImageView? = null
    private var titleView: TextView? = null
    private var subtitleView: TextView? = null
    private var resumeBadgeView: TextView? = null
    private var refreshButton: TvActionButtonView? = null
    private var filterRow: DpadRowRecyclerView? = null
    private var streamsList: DpadVerticalRecyclerView? = null
    private var loadingView: TvLoadingIndicatorView? = null
    private var emptyView: TvEmptyStateView? = null
    private var errorView: TvErrorStateView? = null
    private var autoPlayOverlay: LinearLayout? = null
    private var autoPlaySpinner: TvLoadingIndicatorView? = null

    private var streamsAdapter: StreamListAdapter? = null
    private var activeBackdropUrl: String? = null
    private var activeLogoUrl: String? = null

    private var startFromBeginning: Boolean = false
    private var returnToDetailOnBack: Boolean = false
    private var latestPlayerPreference: PlayerPreference? = null
    private var latestP2pEnabled: Boolean = false
    private var latestResumePercent: Float? = null

    private var activeModalView: View? = null
    private var activeTorrentDialog: View? = null
    private var activeRewatchDialog: View? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        @Suppress("DEPRECATION")
        startFromBeginning = arguments?.get("startFromBeginning")?.toString()?.toBooleanStrictOrNull() ?: false
        @Suppress("DEPRECATION")
        returnToDetailOnBack = arguments?.get("returnToDetailOnBack")?.toString()?.toBooleanStrictOrNull() ?: false
    }

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View {
        val ctx = requireContext()
        val tokens = themeController.tokens.value

        val frame = FrameLayout(ctx).apply {
            layoutParams = ViewGroup.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT
            )
            setBackgroundColor(tokens.background)
        }
        rootFrame = frame

        val backdrop = ImageView(ctx).apply {
            scaleType = ImageView.ScaleType.CENTER_CROP
            alpha = 0.45f
        }
        backdropView = backdrop
        frame.addView(backdrop, FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT))

        val scrim = View(ctx).apply {
            background = GradientDrawable(
                GradientDrawable.Orientation.LEFT_RIGHT,
                intArrayOf(
                    (tokens.background and 0x00FFFFFF) or (0xF2 shl 24),
                    (tokens.background and 0x00FFFFFF) or (0xC8 shl 24),
                    (tokens.background and 0x00FFFFFF) or (0x78 shl 24)
                )
            )
        }
        scrimView = scrim
        frame.addView(scrim, FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT))

        val split = LinearLayout(ctx).apply {
            orientation = LinearLayout.HORIZONTAL
            setPaddingRelative(ctx.dp(48), ctx.dp(36), ctx.dp(48), ctx.dp(28))
        }

        val leftPane = LinearLayout(ctx).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.BOTTOM or Gravity.START
            setPaddingRelative(0, 0, ctx.dp(32), ctx.dp(16))
        }
        val logo = ImageView(ctx).apply {
            scaleType = ImageView.ScaleType.FIT_START
            visibility = View.GONE
        }
        logoView = logo
        leftPane.addView(logo, LinearLayout.LayoutParams(ctx.dp(260), ctx.dp(72)).apply {
            bottomMargin = ctx.dp(12)
        })

        val title = TextView(ctx).apply {
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 28f)
            maxLines = 3
            ellipsize = TextUtils.TruncateAt.END
        }
        titleView = title
        leftPane.addView(title, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))

        val subtitle = TextView(ctx).apply {
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 15f)
            maxLines = 2
            ellipsize = TextUtils.TruncateAt.END
        }
        subtitleView = subtitle
        leftPane.addView(subtitle, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
            topMargin = ctx.dp(8)
        })

        val resumeBadge = TextView(ctx).apply {
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f)
            setPaddingRelative(ctx.dp(12), ctx.dp(6), ctx.dp(12), ctx.dp(6))
            visibility = View.GONE
        }
        resumeBadgeView = resumeBadge
        leftPane.addView(resumeBadge, LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
            topMargin = ctx.dp(12)
        })

        val refreshBtn = TvActionButtonView(ctx).apply {
            setIcon(TvIcons.Refresh)
            setLabel(ctx.getString(R.string.action_retry))
            contentDescription = "Refresh"
            setOnClickListener { viewModel.onEvent(StreamScreenEvent.OnRefresh) }
        }
        refreshButton = refreshBtn
        leftPane.addView(refreshBtn, LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
            topMargin = ctx.dp(18)
        })

        split.addView(leftPane, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 0.34f))

        val rightPane = LinearLayout(ctx).apply {
            orientation = LinearLayout.VERTICAL
        }

        val chips = DpadRowRecyclerView(ctx).apply {
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ctx.dp(52))
            configureAlignmentAndSpacing(
                startPaddingPx = ctx.dp(4),
                endPaddingPx = ctx.dp(24),
                verticalPaddingPx = ctx.dp(4),
                itemSpacingPx = ctx.dp(10)
            )
        }
        filterRow = chips
        rightPane.addView(chips)

        val listContainer = FrameLayout(ctx).apply {
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f).apply {
                topMargin = ctx.dp(12)
            }
        }

        val list = DpadVerticalRecyclerView(ctx).apply {
            layoutParams = FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT)
            configureVerticalLayout(
                paddingTopPx = ctx.dp(8),
                paddingBottomPx = ctx.dp(40),
                itemSpacingPx = ctx.dp(10)
            )
        }
        val adapter = StreamListAdapter(
            tokensProvider = { themeController.tokens.value },
            onSelect = { stream -> onUserSelectedStream(stream) }
        )
        list.adapter = adapter
        streamsList = list
        streamsAdapter = adapter
        listContainer.addView(list)

        val loading = TvLoadingIndicatorView(ctx).apply {
            visibility = View.GONE
            applyTheme(tokens, ctx.getString(R.string.stream_finding_source))
        }
        loadingView = loading
        listContainer.addView(loading, FrameLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.CENTER))

        val empty = TvEmptyStateView(ctx).apply { visibility = View.GONE }
        emptyView = empty
        listContainer.addView(empty, FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT))

        val error = TvErrorStateView(ctx).apply { visibility = View.GONE }
        errorView = error
        listContainer.addView(error, FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT))

        rightPane.addView(listContainer)
        split.addView(rightPane, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 0.66f))
        frame.addView(split, FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT))

        val overlay = LinearLayout(ctx).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            setBackgroundColor((tokens.background and 0x00FFFFFF) or (0xEA shl 24))
            visibility = View.GONE
            isClickable = true
            isFocusable = true
        }
        val spinner = TvLoadingIndicatorView(ctx)
        autoPlaySpinner = spinner
        overlay.addView(spinner)
        autoPlayOverlay = overlay
        frame.addView(overlay, FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT))

        applyTheme(tokens)
        return frame
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        viewModel.rewatchConsentRepository.setLocalHostActive(true)

        viewLifecycleOwner.lifecycleScope.launch {
            viewLifecycleOwner.repeatOnLifecycle(Lifecycle.State.STARTED) {
                launch {
                    themeController.tokens.collect { applyTheme(it) }
                }
                launch {
                    viewModel.playerPreference.collect { latestPlayerPreference = it }
                }
                launch {
                    viewModel.p2pEnabled.collect { latestP2pEnabled = it }
                }
                launch {
                    viewModel.watchProgress.collect { progress ->
                        val resume = streamResumeProgress(progress, startFromBeginning)
                        latestResumePercent = resume?.progressPercentage?.takeIf { it > 0f }
                        updateResumeBadge(resume?.position, latestResumePercent)
                    }
                }
                launch {
                    viewModel.uiState.collect { ui ->
                        renderState(ui)
                        handleAutoPlay(ui)
                        handleTorrentFilePicker(ui)
                        ui.playbackErrorMessage?.let { msg ->
                            Toast.makeText(requireContext(), msg, Toast.LENGTH_SHORT).show()
                            viewModel.onPlaybackErrorShown()
                        }
                        if (!ui.isLoading) {
                            viewModel.dismissExternalAutoNextOverlay(
                                forceRelease = !ui.isDirectAutoPlayFlow ||
                                    latestPlayerPreference != PlayerPreference.EXTERNAL
                            )
                        }
                    }
                }
                launch {
                    viewModel.rewatchConsentRepository.question.collect { question ->
                        if (question != null) showRewatchDialog() else dismissRewatchDialog()
                    }
                }
            }
        }
    }

    override fun onResume() {
        super.onResume()
        viewModel.stopExternalPlayerTracking()
        viewModel.onEvent(StreamScreenEvent.OnResume)
    }

    override fun onStop() {
        super.onStop()
        viewModel.onHostStopped()
    }

    override fun onDestroyView() {
        viewModel.rewatchConsentRepository.setLocalHostActive(false)
        if (viewModel.rewatchConsentRepository.question.value != null) {
            viewModel.rewatchConsentRepository.dismiss()
        }
        viewModel.abandonPendingUsenetPlayback()
        dismissActiveModal()
        dismissTorrentDialog()
        dismissRewatchDialog()
        streamsList?.adapter = null
        filterRow?.adapter = null
        rootFrame = null
        backdropView = null
        scrimView = null
        logoView = null
        titleView = null
        subtitleView = null
        resumeBadgeView = null
        refreshButton = null
        filterRow = null
        streamsList = null
        streamsAdapter = null
        loadingView = null
        emptyView = null
        errorView = null
        autoPlayOverlay = null
        autoPlaySpinner = null
        super.onDestroyView()
    }

    private fun applyTheme(tokens: NuvioNativeThemeTokens) {
        val ctx = context ?: return
        rootFrame?.setBackgroundColor(tokens.background)
        scrimView?.background = GradientDrawable(
            GradientDrawable.Orientation.LEFT_RIGHT,
            intArrayOf(
                (tokens.background and 0x00FFFFFF) or (0xF2 shl 24),
                (tokens.background and 0x00FFFFFF) or (0xC8 shl 24),
                (tokens.background and 0x00FFFFFF) or (0x78 shl 24)
            )
        )
        titleView?.setTextColor(tokens.textPrimary)
        titleView?.applyTvFont(tokens, bold = true)
        subtitleView?.setTextColor(tokens.textSecondary)
        subtitleView?.applyTvFont(tokens)
        resumeBadgeView?.setTextColor(tokens.onSecondary)
        resumeBadgeView?.applyTvFont(tokens, bold = true)
        resumeBadgeView?.background = GradientDrawable().apply {
            shape = GradientDrawable.RECTANGLE
            cornerRadius = ctx.dpF(8f)
            setColor(tokens.secondary)
        }
        refreshButton?.applyTheme(tokens)
        loadingView?.applyTheme(tokens, ctx.getString(R.string.stream_finding_source))
        autoPlaySpinner?.applyTheme(tokens)
    }

    private fun updateResumeBadge(positionMs: Long?, percent: Float?) {
        val ctx = context ?: return
        val label = when {
            positionMs != null && positionMs > 0L -> ctx.getString(
                R.string.stream_resume_from_time,
                com.nuvio.tv.ui.screens.detail.formatPlaybackTime(positionMs)
            )
            percent != null && percent > 0f -> ctx.getString(
                R.string.stream_resume_from_percent,
                (percent * 100f).toInt()
            )
            else -> null
        }
        resumeBadgeView?.text = label.orEmpty()
        resumeBadgeView?.visibility = if (label != null) View.VISIBLE else View.GONE
    }

    private fun renderState(ui: StreamScreenUiState) {
        val ctx = context ?: return
        val tokens = themeController.tokens.value

        val bg = ui.backdrop ?: ui.poster
        if (!bg.isNullOrBlank() && bg != activeBackdropUrl) {
            activeBackdropUrl = bg
            backdropView?.let { iv ->
                ctx.imageLoader.enqueue(
                    ImageRequest.Builder(ctx).data(bg).crossfade(250).target(ImageViewTarget(iv)).build()
                )
            }
        }
        if (!ui.logo.isNullOrBlank() && ui.logo != activeLogoUrl) {
            activeLogoUrl = ui.logo
            logoView?.visibility = View.VISIBLE
            logoView?.let { iv ->
                ctx.imageLoader.enqueue(
                    ImageRequest.Builder(ctx).data(ui.logo).crossfade(180).target(ImageViewTarget(iv)).build()
                )
            }
        }
        titleView?.text = ui.title
        val sub = buildList {
            if (ui.season != null && ui.episode != null) {
                add(ctx.getString(R.string.stream_episode_label, ui.season, ui.episode))
            }
            ui.episodeName?.takeIf { it.isNotBlank() }?.let { add(it) }
            ui.year?.takeIf { it.isNotBlank() }?.let { add(it) }
            ui.genres?.takeIf { it.isNotBlank() }?.let { add(it) }
        }.joinToString("  •  ")
        subtitleView?.text = sub

        val filterEntries = buildList<Pair<String?, String>> {
            add(null to ctx.getString(R.string.stream_filter_all))
            ui.availableAddons.forEach { add(it to it) }
        }
        filterRow?.adapter = FilterChipAdapter(
            entries = filterEntries,
            selectedAddon = ui.selectedAddonFilter,
            tokens = tokens
        ) { selected ->
            viewModel.onEvent(StreamScreenEvent.OnAddonFilterSelected(selected))
        }

        val showAutoOverlay = ui.showDirectAutoPlayOverlay || ui.externalPlayerOverlayVisible
        autoPlayOverlay?.visibility = if (showAutoOverlay) View.VISIBLE else View.GONE
        autoPlaySpinner?.applyTheme(tokens, ui.directAutoPlayMessage ?: ctx.getString(R.string.stream_finding_source))

        val streams = ui.filteredStreams
        loadingView?.visibility = if (ui.isLoading && streams.isEmpty()) View.VISIBLE else View.GONE
        errorView?.visibility = if (ui.error != null && streams.isEmpty() && !ui.isLoading) View.VISIBLE else View.GONE
        if (ui.error != null && streams.isEmpty() && !ui.isLoading) {
            errorView?.bind(
                title = ctx.getString(R.string.stream_no_streams),
                message = ui.error,
                retryLabel = ctx.getString(R.string.stream_retry),
                tokens = tokens,
                onRetry = { viewModel.onEvent(StreamScreenEvent.OnRetry) }
            )
        }
        emptyView?.visibility = if (!ui.isLoading && ui.error == null && streams.isEmpty()) View.VISIBLE else View.GONE
        if (!ui.isLoading && ui.error == null && streams.isEmpty()) {
            emptyView?.bind(
                title = ctx.getString(R.string.stream_no_streams),
                subtitle = ctx.getString(R.string.stream_no_streams_hint),
                tokens = tokens
            )
        }

        streamsAdapter?.submitList(streams)
    }

    private fun handleAutoPlay(ui: StreamScreenUiState) {
        val autoStream = ui.autoPlayStream
        if (autoStream != null) {
            if (viewModel.isAutoNextContinuationAborted()) {
                viewModel.consumeAbortedAutoNextContinuation()
                viewModel.onEvent(StreamScreenEvent.OnAutoPlayConsumed)
                return
            }
            viewLifecycleOwner.lifecycleScope.launch {
                val info = viewModel.resolveAutoPlayStreamForPlayback(
                    stream = autoStream,
                    progressPercent = (latestResumePercent?.toDouble() ?: 0.0) * 100.0
                )
                if (info == null) {
                    viewModel.onEvent(StreamScreenEvent.OnAutoPlayConsumed)
                    return@launch
                }
                if (info.url != null || (info.isTorrent && info.infoHash != null)) {
                    viewModel.awaitStreamLinkCacheSave()
                    routeAutoPlay(info, ui.isDirectAutoPlayFlow)
                }
            }
            return
        }

        val cachedInfo = ui.autoPlayPlaybackInfo ?: return
        if (viewModel.isAutoNextContinuationAborted()) {
            viewModel.consumeAbortedAutoNextContinuation()
            viewModel.onEvent(StreamScreenEvent.OnAutoPlayConsumed)
            return
        }
        if (cachedInfo.url != null || (cachedInfo.isTorrent && cachedInfo.infoHash != null)) {
            if (cachedInfo.isTorrent && cachedInfo.addonName != TorrServerStreamProvider.PROVIDER_NAME && !latestP2pEnabled) {
                showP2pConsentDialog(cachedInfo, isDirectAutoPlay = true)
                return
            }
            viewLifecycleOwner.lifecycleScope.launch {
                viewModel.preparePlayback(
                    cachedInfo,
                    (latestResumePercent?.toDouble() ?: 0.0) * 100.0
                )
                routeAutoPlay(cachedInfo, isDirectAutoPlay = true)
            }
        }
    }

    private fun onUserSelectedStream(stream: Stream) {
        if (viewModel.isTorrServerStream(stream)) {
            viewModel.prepareTorrServerFilePicker(stream)
            return
        }
        viewLifecycleOwner.lifecycleScope.launch {
            val info = viewModel.resolveStreamForPlayback(
                stream = stream,
                saveLastLink = true,
                progressPercent = (latestResumePercent?.toDouble() ?: 0.0) * 100.0
            ) ?: return@launch
            viewModel.awaitStreamLinkCacheSave()
            routePlayback(info)
        }
    }

    private fun openExternalInBrowser(playbackInfo: StreamPlaybackInfo): Boolean {
        if (!playbackInfo.isExternal) return false
        val url = playbackInfo.url?.takeIf { it.isNotBlank() } ?: return false
        val intent = Intent(Intent.ACTION_VIEW, Uri.parse(url)).addCategory(Intent.CATEGORY_BROWSABLE)
        val ok = runCatching { requireContext().startActivity(intent) }.isSuccess
        if (!ok) {
            launchExternalPlayer(playbackInfo, autoLaunch = false)
            return true
        }
        viewModel.rememberPlayedPlugin(playbackInfo.bingeGroup)
        return true
    }

    private fun routePlayback(playbackInfo: StreamPlaybackInfo) {
        if (openExternalInBrowser(playbackInfo)) return
        if (playbackInfo.isTorrent && playbackInfo.addonName != TorrServerStreamProvider.PROVIDER_NAME && !latestP2pEnabled) {
            showP2pConsentDialog(playbackInfo, isDirectAutoPlay = false)
            return
        }
        val pref = if (playbackInfo.forcesInternalPlayer) PlayerPreference.INTERNAL
        else latestPlayerPreference ?: PlayerPreference.INTERNAL
        when (pref) {
            PlayerPreference.INTERNAL -> launchInternalPlayer(playbackInfo, replaceStream = false)
            PlayerPreference.EXTERNAL -> launchExternalPlayer(playbackInfo, autoLaunch = false)
            PlayerPreference.ASK_EVERY_TIME -> showPlayerChoiceDialog(playbackInfo, isDirectAutoPlay = false)
        }
    }

    private fun routeAutoPlay(playbackInfo: StreamPlaybackInfo, isDirectAutoPlay: Boolean) {
        if (openExternalInBrowser(playbackInfo)) {
            viewModel.onEvent(StreamScreenEvent.OnAutoPlayConsumed)
            return
        }
        if (playbackInfo.isTorrent && playbackInfo.addonName != TorrServerStreamProvider.PROVIDER_NAME && !latestP2pEnabled) {
            showP2pConsentDialog(playbackInfo, isDirectAutoPlay = isDirectAutoPlay)
            return
        }
        val pref = if (playbackInfo.forcesInternalPlayer) PlayerPreference.INTERNAL
        else latestPlayerPreference ?: PlayerPreference.INTERNAL
        when (pref) {
            PlayerPreference.EXTERNAL -> {
                launchExternalPlayer(playbackInfo, autoLaunch = true)
                viewLifecycleOwner.lifecycleScope.launch {
                    delay(1000L)
                    viewModel.onEvent(StreamScreenEvent.OnAutoPlayConsumed)
                    if (isDirectAutoPlay) requireAppNavigator().popBackStack()
                }
            }
            PlayerPreference.ASK_EVERY_TIME -> {
                showPlayerChoiceDialog(playbackInfo, isDirectAutoPlay = isDirectAutoPlay)
                viewModel.onEvent(StreamScreenEvent.OnAutoPlayConsumed)
            }
            else -> {
                launchInternalPlayer(playbackInfo, replaceStream = isDirectAutoPlay)
                viewModel.onEvent(StreamScreenEvent.OnAutoPlayConsumed)
            }
        }
    }

    private fun launchExternalPlayer(playbackInfo: StreamPlaybackInfo, autoLaunch: Boolean) {
        val url = playbackInfo.url ?: if (playbackInfo.isTorrent) "torrent://${playbackInfo.infoHash}" else return
        val ctx = context ?: return
        viewLifecycleOwner.lifecycleScope.launch {
            viewModel.launchExternalPlayer(
                playbackInfo = playbackInfo,
                url = url,
                startFromBeginning = startFromBeginning,
                autoLaunch = autoLaunch,
                context = ctx
            )
        }
    }

    private fun launchInternalPlayer(playbackInfo: StreamPlaybackInfo, replaceStream: Boolean) {
        val streamUrl = playbackInfo.url
            ?: if (playbackInfo.isTorrent && playbackInfo.infoHash != null) "torrent://${playbackInfo.infoHash}" else return
        viewLifecycleOwner.lifecycleScope.launch {
            viewModel.onInternalPlayerLaunching(playbackInfo)
            val nav = requireAppNavigator()
            nav.navigate(
                destination = NavDestination.Player(
                    streamUrl = streamUrl,
                    title = playbackInfo.title,
                    streamName = playbackInfo.streamName,
                    year = playbackInfo.year,
                    headers = playbackInfo.headers,
                    contentId = playbackInfo.contentId,
                    contentType = playbackInfo.contentType,
                    contentName = playbackInfo.contentName,
                    poster = playbackInfo.poster,
                    backdrop = playbackInfo.backdrop,
                    logo = playbackInfo.logo,
                    videoId = playbackInfo.videoId,
                    season = playbackInfo.season,
                    episode = playbackInfo.episode,
                    episodeTitle = playbackInfo.episodeTitle,
                    bingeGroup = playbackInfo.bingeGroup,
                    filename = playbackInfo.filename,
                    videoHash = playbackInfo.videoHash,
                    videoSize = playbackInfo.videoSize,
                    addonName = playbackInfo.addonName,
                    addonLogo = playbackInfo.addonLogo,
                    streamDescription = playbackInfo.streamDescription,
                    infoHash = playbackInfo.infoHash,
                    fileIdx = playbackInfo.fileIdx,
                    sources = playbackInfo.sources,
                    contentLanguage = playbackInfo.contentLanguage,
                    audioDelayMs = playbackInfo.audioDelayMs,
                    audioDelayLanguage = playbackInfo.audioDelayLanguage,
                    clearKeys = playbackInfo.clearKeys,
                    profileId = playbackInfo.profileId,
                    startFromBeginning = startFromBeginning,
                    returnToDetailOnBack = returnToDetailOnBack,
                    streamType = playbackInfo.streamType
                ),
                popCurrent = replaceStream
            )
        }
    }

    private fun showPlayerChoiceDialog(info: StreamPlaybackInfo, isDirectAutoPlay: Boolean) {
        val ctx = context ?: return
        val nav = requireAppNavigator()
        dismissActiveModal()
        val choices = listOf(
            TvChoiceItem("internal", ctx.getString(R.string.stream_player_internal)),
            TvChoiceItem("external", ctx.getString(R.string.stream_player_external))
        )
        val view = TvChoiceListDialog.buildView(
            context = ctx,
            title = ctx.getString(R.string.stream_player_picker_title),
            items = choices,
            tokens = themeController.tokens.value,
            onSelect = { item ->
                dismissActiveModal()
                if (item.id == "internal") {
                    launchInternalPlayer(info, replaceStream = isDirectAutoPlay)
                } else {
                    launchExternalPlayer(info, autoLaunch = isDirectAutoPlay)
                }
            },
            onDismiss = { dismissActiveModal() }
        )
        activeModalView = view
        nav.showModalOverlay(view)
    }

    private fun showP2pConsentDialog(info: StreamPlaybackInfo, isDirectAutoPlay: Boolean) {
        val ctx = context ?: return
        val nav = requireAppNavigator()
        dismissActiveModal()
        val onCancel = {
            dismissActiveModal()
            viewModel.onEvent(StreamScreenEvent.OnAutoPlayConsumed)
        }
        val overlay = TvDialogOverlayView(ctx, themeController.tokens.value, onCancel).apply {
            setHeader(
                title = ctx.getString(R.string.stream_type_torrent),
                subtitle = ctx.getString(R.string.stream_finding_source)
            )
            addAction(ctx.getString(R.string.action_cancel), isPrimary = false) { onCancel() }
            addAction(ctx.getString(R.string.action_apply), isPrimary = true) {
                viewModel.enableP2p()
                latestP2pEnabled = true
                dismissActiveModal()
                if (isDirectAutoPlay) routeAutoPlay(info, isDirectAutoPlay = true) else routePlayback(info)
            }
        }
        activeModalView = overlay
        nav.showModalOverlay(overlay)
    }

    private fun handleTorrentFilePicker(ui: StreamScreenUiState) {
        if (!ui.showTorrentFilePicker) {
            dismissTorrentDialog()
            return
        }
        val ctx = context ?: return
        val nav = requireAppNavigator()
        dismissTorrentDialog()
        val choices = ui.torrentFilePickerFiles.map { file ->
            val sizeMb = String.format(java.util.Locale.US, "%.1f MB", file.length / 1_048_576.0)
            TvChoiceItem(
                id = file.id.toString(),
                title = file.path.substringAfterLast('/'),
                subtitle = sizeMb
            )
        }
        val dialogView = if (choices.isNotEmpty()) {
            TvChoiceListDialog.buildView(
                context = ctx,
                title = ui.torrentFilePickerTitle.ifBlank { ctx.getString(R.string.stream_type_torrent) },
                items = choices,
                tokens = themeController.tokens.value,
                onSelect = { item ->
                    val fileId = item.id.toIntOrNull() ?: return@buildView
                    viewModel.dismissTorrentFilePicker()
                    viewLifecycleOwner.lifecycleScope.launch {
                        val info = viewModel.resolveTorrServerPlayback(
                            fileId = fileId,
                            progressPercent = (latestResumePercent?.toDouble() ?: 0.0) * 100.0
                        ) ?: return@launch
                        routePlayback(info)
                    }
                },
                onDismiss = { viewModel.dismissTorrentFilePicker() }
            )
        } else {
            TvDialogOverlayView(ctx, themeController.tokens.value) {
                viewModel.dismissTorrentFilePicker()
            }.apply {
                setHeader(
                    title = ui.torrentFilePickerTitle.ifBlank { ctx.getString(R.string.stream_type_torrent) },
                    subtitle = ui.torrentFilePickerError ?: ctx.getString(R.string.stream_finding_source)
                )
                addAction(ctx.getString(R.string.action_close)) { viewModel.dismissTorrentFilePicker() }
            }
        }
        activeTorrentDialog = dialogView
        nav.showModalOverlay(dialogView)
    }

    private fun showRewatchDialog() {
        val ctx = context ?: return
        val nav = requireAppNavigator()
        dismissRewatchDialog()
        val overlay = TvDialogOverlayView(ctx, themeController.tokens.value) {
            viewModel.rewatchConsentRepository.dismiss()
        }.apply {
            setHeader(
                title = ctx.getString(R.string.rewatch_prompt_title),
                subtitle = ctx.getString(R.string.rewatch_prompt_subtitle)
            )
            addAction(ctx.getString(R.string.rewatch_prompt_dismiss), isPrimary = false) {
                viewModel.rewatchConsentRepository.decline()
            }
            addAction(ctx.getString(R.string.rewatch_prompt_confirm), isPrimary = true) {
                viewModel.rewatchConsentRepository.grant()
            }
        }
        viewModel.rewatchConsentRepository.markQuestionShown()
        activeRewatchDialog = overlay
        nav.showModalOverlay(overlay)
    }

    private fun dismissActiveModal() {
        activeModalView?.let { v ->
            runCatching { requireAppNavigator().dismissModalOverlay(v) }
        }
        activeModalView = null
    }

    private fun dismissTorrentDialog() {
        activeTorrentDialog?.let { v ->
            runCatching { requireAppNavigator().dismissModalOverlay(v) }
        }
        activeTorrentDialog = null
    }

    private fun dismissRewatchDialog() {
        activeRewatchDialog?.let { v ->
            runCatching { requireAppNavigator().dismissModalOverlay(v) }
        }
        activeRewatchDialog = null
    }

    private class FilterChipAdapter(
        private val entries: List<Pair<String?, String>>,
        private val selectedAddon: String?,
        private val tokens: NuvioNativeThemeTokens,
        private val onSelect: (String?) -> Unit
    ) : RecyclerView.Adapter<RecyclerView.ViewHolder>() {
        override fun getItemCount(): Int = entries.size
        override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): RecyclerView.ViewHolder =
            object : RecyclerView.ViewHolder(TvFilterChipView(parent.context)) {}

        override fun onBindViewHolder(holder: RecyclerView.ViewHolder, position: Int) {
            val (key, label) = entries[position]
            val chip = holder.itemView as TvFilterChipView
            chip.applyTheme(tokens)
            chip.isChipSelected = key == selectedAddon
            chip.setLabel(label)
            chip.contentDescription = label
            chip.setOnClickListener { onSelect(key) }
        }
    }

    private class StreamListAdapter(
        private val tokensProvider: () -> NuvioNativeThemeTokens,
        private val onSelect: (Stream) -> Unit
    ) : ListAdapter<Stream, StreamListAdapter.StreamVH>(DIFF) {

        override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): StreamVH {
            val ctx = parent.context
            val card = LinearLayout(ctx).apply {
                orientation = LinearLayout.VERTICAL
                isFocusable = true
                isFocusableInTouchMode = true
                setPaddingRelative(ctx.dp(18), ctx.dp(14), ctx.dp(18), ctx.dp(14))
                layoutParams = RecyclerView.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT
                )
            }
            return StreamVH(card, tokensProvider, onSelect)
        }

        override fun onBindViewHolder(holder: StreamVH, position: Int) {
            holder.bind(getItem(position))
        }

        class StreamVH(
            private val container: LinearLayout,
            private val tokensProvider: () -> NuvioNativeThemeTokens,
            private val onSelect: (Stream) -> Unit
        ) : RecyclerView.ViewHolder(container) {

            private val topRow = LinearLayout(container.context).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
            }
            private val titleTv = TextView(container.context).apply {
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 15f)
                maxLines = 2
                ellipsize = TextUtils.TruncateAt.END
            }
            private val addonTv = TextView(container.context).apply {
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 11f)
                setPaddingRelative(container.dp(8), container.dp(3), container.dp(8), container.dp(3))
            }
            private val descTv = TextView(container.context).apply {
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f)
                maxLines = 3
                ellipsize = TextUtils.TruncateAt.END
            }
            private val badgesTv = TextView(container.context).apply {
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 11f)
                maxLines = 1
                ellipsize = TextUtils.TruncateAt.END
                visibility = View.GONE
            }

            private var boundStream: Stream? = null

            init {
                topRow.addView(titleTv, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
                topRow.addView(addonTv, LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
                    marginStart = container.dp(10)
                })
                container.addView(topRow, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))
                container.addView(descTv, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
                    topMargin = container.dp(6)
                })
                container.addView(badgesTv, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
                    topMargin = container.dp(6)
                })
                container.setOnFocusChangeListener { _, hasFocus -> updateCardChrome(hasFocus) }
                container.setOnClickListener { boundStream?.let(onSelect) }
            }

            fun bind(stream: Stream) {
                boundStream = stream
                val tokens = tokensProvider()
                titleTv.text = stream.getDisplayName()
                titleTv.setTextColor(tokens.textPrimary)
                titleTv.applyTvFont(tokens, bold = true)

                addonTv.text = stream.addonGroupName
                addonTv.setTextColor(tokens.textPrimary)
                addonTv.applyTvFont(tokens, bold = true)
                addonTv.background = GradientDrawable().apply {
                    shape = GradientDrawable.RECTANGLE
                    cornerRadius = container.dpF(6f)
                    setColor(tokens.backgroundElevated)
                }

                val desc = stream.getDisplayDescription().orEmpty()
                descTv.text = desc
                descTv.setTextColor(tokens.textSecondary)
                descTv.applyTvFont(tokens)
                descTv.visibility = if (desc.isNotBlank() && desc != stream.getDisplayName()) View.VISIBLE else View.GONE

                val chips = buildList {
                    when (stream.debridCacheStatus?.state) {
                        StreamDebridCacheState.CACHED -> add("⚡ ${stream.debridCacheStatus.providerName}")
                        StreamDebridCacheState.NOT_CACHED -> add("☁ ${stream.debridCacheStatus.providerName}")
                        else -> Unit
                    }
                    if (stream.isTorrent()) add("P2P")
                    if (stream.isUsenet()) add("NZB")
                    stream.badges.take(6).forEach { b ->
                        if (b.name.isNotBlank()) add(b.name)
                    }
                }
                if (chips.isNotEmpty()) {
                    badgesTv.text = chips.joinToString("  •  ")
                    badgesTv.setTextColor(tokens.primary)
                    badgesTv.applyTvFont(tokens, bold = true)
                    badgesTv.visibility = View.VISIBLE
                } else {
                    badgesTv.visibility = View.GONE
                }

                updateCardChrome(container.hasFocus())
            }

            private fun updateCardChrome(focused: Boolean) {
                val tokens = tokensProvider()
                container.background = GradientDrawable().apply {
                    shape = GradientDrawable.RECTANGLE
                    cornerRadius = container.dpF(12f)
                    setColor(if (focused) tokens.focusBackground else tokens.backgroundCard)
                    setStroke(
                        if (focused) container.dp(2) else container.dp(1),
                        if (focused) tokens.focusRing else tokens.border
                    )
                }
                container.scaleX = if (focused) 1.015f else 1f
                container.scaleY = if (focused) 1.015f else 1f
            }
        }

        private companion object {
            val DIFF = object : DiffUtil.ItemCallback<Stream>() {
                override fun areItemsTheSame(oldItem: Stream, newItem: Stream): Boolean =
                    oldItem.url == newItem.url &&
                        oldItem.infoHash == newItem.infoHash &&
                        oldItem.addonName == newItem.addonName &&
                        oldItem.name == newItem.name

                override fun areContentsTheSame(oldItem: Stream, newItem: Stream): Boolean = oldItem == newItem
            }
        }
    }
}
