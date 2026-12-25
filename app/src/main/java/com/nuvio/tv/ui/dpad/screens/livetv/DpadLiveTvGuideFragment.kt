package com.nuvio.tv.ui.dpad.screens.livetv

import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.os.Bundle
import android.text.TextUtils
import android.util.TypedValue
import android.view.Gravity
import android.view.KeyEvent
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import androidx.activity.OnBackPressedCallback
import androidx.fragment.app.Fragment
import androidx.fragment.app.viewModels
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import androidx.media3.ui.PlayerView
import androidx.recyclerview.widget.RecyclerView
import coil3.imageLoader
import coil3.request.ImageRequest
import coil3.target.ImageViewTarget
import com.nuvio.tv.R
import com.nuvio.tv.features.livetv.ChannelGroup
import com.nuvio.tv.features.livetv.EpgProgram
import com.nuvio.tv.features.livetv.LivePlaybackState
import com.nuvio.tv.features.livetv.LiveTvChannel
import com.nuvio.tv.features.livetv.LiveTvUiState
import com.nuvio.tv.features.livetv.LiveTvViewModel
import com.nuvio.tv.features.livetv.buildLiveTvChannelGroups
import com.nuvio.tv.features.livetv.buildLiveTvPlaylistOptions
import com.nuvio.tv.features.livetv.filterChannelsForGroup
import com.nuvio.tv.features.livetv.scopeChannelsByPlaylist
import com.nuvio.tv.ui.dpad.container.DpadGridRecyclerView
import com.nuvio.tv.ui.dpad.container.DpadVerticalRecyclerView
import com.nuvio.tv.ui.dpad.icons.TvIcons
import com.nuvio.tv.ui.dpad.navigation.NavDestination
import com.nuvio.tv.ui.dpad.navigation.requireAppNavigator
import com.nuvio.tv.ui.dpad.theme.NativeThemeController
import com.nuvio.tv.ui.dpad.theme.NuvioNativeThemeTokens
import com.nuvio.tv.ui.dpad.widgets.TvActionButtonView
import com.nuvio.tv.ui.dpad.widgets.TvChoiceItem
import com.nuvio.tv.ui.dpad.widgets.TvChoiceListDialog
import com.nuvio.tv.ui.dpad.widgets.TvEmptyStateView
import com.nuvio.tv.ui.dpad.widgets.TvErrorStateView
import com.nuvio.tv.ui.dpad.widgets.TvLoadingIndicatorView
import com.nuvio.tv.ui.dpad.widgets.applyTvFont
import com.nuvio.tv.ui.dpad.widgets.dp
import com.nuvio.tv.ui.dpad.widgets.dpF
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import javax.inject.Inject

/**
 * Pure Android View + 3-Pane [DpadRecyclerView] Live TV Guide & Fullscreen Player.
 * Replaces Compose `LiveTvGuideScreen` + `LiveTvGuidePanels` + `LiveTvComponents`.
 */
@AndroidEntryPoint
class DpadLiveTvGuideFragment : Fragment() {

    @Inject lateinit var themeController: NativeThemeController

    private val viewModel: LiveTvViewModel by viewModels()

    private var rootFrame: FrameLayout? = null
    private var guideContainer: LinearLayout? = null
    private var fullscreenContainer: FrameLayout? = null
    private var fullscreenOsdTitle: TextView? = null
    private var fullscreenOsdSub: TextView? = null

    private var playlistFilterBtn: TvActionButtonView? = null
    private var groupsList: DpadVerticalRecyclerView? = null
    private var channelsGrid: DpadGridRecyclerView? = null
    private var previewPlayerHost: FrameLayout? = null
    private var previewPlayerView: PlayerView? = null
    private var epgList: DpadVerticalRecyclerView? = null

    private var loadingView: TvLoadingIndicatorView? = null
    private var emptyView: TvEmptyStateView? = null
    private var errorView: TvErrorStateView? = null

    private var selectedPlaylistId: String? = null
    private var selectedGroupId: String = ChannelGroup.ALL
    private var focusedChannel: LiveTvChannel? = null
    private var isFullscreen: Boolean = false
    private var latestUi: LiveTvUiState = LiveTvUiState()
    private var latestPrograms: Map<String, List<EpgProgram>> = emptyMap()
    private var latestNowMs: Long = System.currentTimeMillis()
    private var latestScopedChannels: List<LiveTvChannel> = emptyList()
    private var latestGroupChannels: List<LiveTvChannel> = emptyList()

    private val timeFormat = SimpleDateFormat("HH:mm", Locale.getDefault())

    private val backCallback = object : OnBackPressedCallback(false) {
        override fun handleOnBackPressed() {
            if (isFullscreen) {
                setFullscreenMode(false)
            }
        }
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

        val guide = LinearLayout(ctx).apply {
            orientation = LinearLayout.HORIZONTAL
            setPaddingRelative(ctx.dp(28), ctx.dp(24), ctx.dp(28), ctx.dp(20))
        }
        guideContainer = guide

        // Pane 1: Left Category/Group Rail (22%)
        val leftCol = LinearLayout(ctx).apply {
            orientation = LinearLayout.VERTICAL
            setPaddingRelative(0, 0, ctx.dp(16), 0)
        }
        val playlistBtn = TvActionButtonView(ctx).apply {
            setIcon(TvIcons.LiveTv)
            setLabel(ctx.getString(R.string.livetv_playlist_all))
            setOnClickListener { showPlaylistPicker() }
        }
        playlistFilterBtn = playlistBtn
        leftCol.addView(playlistBtn, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
            bottomMargin = ctx.dp(12)
        })

        val groups = DpadVerticalRecyclerView(ctx).apply {
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f)
            configureVerticalLayout(paddingTopPx = ctx.dp(4), paddingBottomPx = ctx.dp(24), itemSpacingPx = ctx.dp(6))
            onNavigateStartEdge = { requireAppNavigator().openSidebar() }
        }
        groupsList = groups
        leftCol.addView(groups)
        guide.addView(leftCol, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 0.22f))

        // Pane 2: Center 2-Column Channel Grid (44%)
        val grid = DpadGridRecyclerView(ctx).apply {
            layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 0.44f).apply {
                marginEnd = ctx.dp(16)
            }
            configureGrid(
                spanCount = 2,
                horizontalSpacingPx = ctx.dp(10),
                verticalSpacingPx = ctx.dp(10),
                paddingStartPx = ctx.dp(6),
                paddingTopPx = ctx.dp(6),
                paddingEndPx = ctx.dp(6),
                paddingBottomPx = ctx.dp(6)
            )
            onNavigateStartEdge = {
                groupsList?.requestFocus()
                true
            }
        }
        channelsGrid = grid
        guide.addView(grid)

        // Pane 3: Right Preview Player + Vertical EPG Schedule (34%)
        val rightCol = LinearLayout(ctx).apply {
            orientation = LinearLayout.VERTICAL
        }

        val playerHost = FrameLayout(ctx).apply {
            isFocusable = true
            isFocusableInTouchMode = true
            background = GradientDrawable().apply {
                shape = GradientDrawable.RECTANGLE
                cornerRadius = ctx.dpF(12f)
                setColor(Color.BLACK)
                setStroke(ctx.dp(1), tokens.border)
            }
            clipToOutline = true
            setOnClickListener {
                if (viewModel.playback.playingChannel != null) {
                    setFullscreenMode(true)
                }
            }
        }
        val playerView = PlayerView(ctx).apply {
            useController = false
            keepScreenOn = true
        }
        previewPlayerView = playerView
        playerHost.addView(playerView, FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT))
        previewPlayerHost = playerHost
        rightCol.addView(playerHost, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ctx.dp(190)).apply {
            bottomMargin = ctx.dp(12)
        })

        val epgHeader = TextView(ctx).apply {
            text = ctx.getString(R.string.livetv_guide_schedule_title)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
            setTextColor(tokens.textSecondary)
            applyTvFont(tokens, bold = true)
        }
        rightCol.addView(epgHeader, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
            bottomMargin = ctx.dp(6)
        })

        val epg = DpadVerticalRecyclerView(ctx).apply {
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f)
            configureVerticalLayout(paddingTopPx = ctx.dp(4), paddingBottomPx = ctx.dp(24), itemSpacingPx = ctx.dp(6))
            onNavigateStartEdge = {
                channelsGrid?.requestFocus()
                true
            }
        }
        epgList = epg
        rightCol.addView(epg)

        guide.addView(rightCol, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 0.34f))
        frame.addView(guide, FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT))

        val full = FrameLayout(ctx).apply {
            setBackgroundColor(Color.BLACK)
            visibility = View.GONE
            isFocusable = true
            isFocusableInTouchMode = true
            setOnKeyListener { _, keyCode, event ->
                if (event.action == KeyEvent.ACTION_DOWN) {
                    when (keyCode) {
                        KeyEvent.KEYCODE_DPAD_UP, KeyEvent.KEYCODE_CHANNEL_UP -> {
                            zapChannel(-1)
                            return@setOnKeyListener true
                        }
                        KeyEvent.KEYCODE_DPAD_DOWN, KeyEvent.KEYCODE_CHANNEL_DOWN -> {
                            zapChannel(+1)
                            return@setOnKeyListener true
                        }
                        KeyEvent.KEYCODE_BACK -> {
                            setFullscreenMode(false)
                            return@setOnKeyListener true
                        }
                    }
                }
                false
            }
        }
        val osd = LinearLayout(ctx).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(ctx.dp(36), ctx.dp(20), ctx.dp(36), ctx.dp(24))
            background = GradientDrawable(
                GradientDrawable.Orientation.BOTTOM_TOP,
                intArrayOf(0xCC000000.toInt(), 0x00000000)
            )
        }
        val osdTitle = TextView(ctx).apply {
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 22f)
            setTextColor(Color.WHITE)
            applyTvFont(tokens, bold = true)
        }
        val osdSub = TextView(ctx).apply {
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f)
            setTextColor(0xCCFFFFFF.toInt())
            applyTvFont(tokens)
        }
        fullscreenOsdTitle = osdTitle
        fullscreenOsdSub = osdSub
        osd.addView(osdTitle)
        osd.addView(osdSub)
        full.addView(osd, FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.BOTTOM))
        fullscreenContainer = full
        frame.addView(full, FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT))

        val loading = TvLoadingIndicatorView(ctx).apply { visibility = View.GONE }
        loadingView = loading
        frame.addView(loading, FrameLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.CENTER))

        val empty = TvEmptyStateView(ctx).apply { visibility = View.GONE }
        emptyView = empty
        frame.addView(empty, FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT))

        val error = TvErrorStateView(ctx).apply { visibility = View.GONE }
        errorView = error
        frame.addView(error, FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT))

        return frame
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        requireActivity().onBackPressedDispatcher.addCallback(viewLifecycleOwner, backCallback)

        val player = viewModel.playback.attach()
        previewPlayerView?.player = player

        viewLifecycleOwner.lifecycleScope.launch {
            viewLifecycleOwner.repeatOnLifecycle(Lifecycle.State.STARTED) {
                launch {
                    themeController.tokens.collect { applyTheme(it) }
                }
                launch {
                    combine(
                        viewModel.uiState,
                        viewModel.programs,
                        viewModel.now,
                        viewModel.playbackState
                    ) { ui, progs, nowMs, pb -> Quad(ui, progs, nowMs, pb) }
                        .collect { (ui, progs, nowMs, pb) ->
                            latestUi = ui
                            latestPrograms = progs
                            latestNowMs = nowMs
                            renderState(ui, progs, nowMs, pb)
                        }
                }
            }
        }
    }

    override fun onDestroyView() {
        previewPlayerView?.player = null
        viewModel.playback.detach()
        groupsList?.adapter = null
        channelsGrid?.adapter = null
        epgList?.adapter = null
        rootFrame = null
        guideContainer = null
        fullscreenContainer = null
        fullscreenOsdTitle = null
        fullscreenOsdSub = null
        playlistFilterBtn = null
        groupsList = null
        channelsGrid = null
        previewPlayerHost = null
        previewPlayerView = null
        epgList = null
        loadingView = null
        emptyView = null
        errorView = null
        super.onDestroyView()
    }

    private fun applyTheme(tokens: NuvioNativeThemeTokens) {
        rootFrame?.setBackgroundColor(tokens.background)
        playlistFilterBtn?.applyTheme(tokens)
        loadingView?.applyTheme(tokens)
    }

    private fun renderState(
        ui: LiveTvUiState,
        programs: Map<String, List<EpgProgram>>,
        nowMs: Long,
        playbackState: LivePlaybackState
    ) {
        val ctx = context ?: return
        val tokens = themeController.tokens.value

        val showLoading = ui.isLoading && ui.channels.isEmpty()
        val showError = !showLoading && ui.errorMessage != null && ui.channels.isEmpty()
        val showEmpty = !showLoading && !showError && (!ui.hasPlaylist || ui.channels.isEmpty())

        loadingView?.visibility = if (showLoading) View.VISIBLE else View.GONE
        errorView?.visibility = if (showError) View.VISIBLE else View.GONE
        emptyView?.visibility = if (showEmpty) View.VISIBLE else View.GONE
        guideContainer?.visibility = if (!showLoading && !showError && !showEmpty && !isFullscreen) View.VISIBLE else View.GONE

        if (showError) {
            errorView?.bind(
                title = ctx.getString(R.string.nav_livetv),
                message = ui.errorMessage,
                retryLabel = ctx.getString(R.string.action_retry),
                tokens = tokens,
                onRetry = { viewModel.refreshChannels() }
            )
            return
        }
        if (showEmpty) {
            emptyView?.bind(
                title = ctx.getString(R.string.livetv_empty_title),
                subtitle = ctx.getString(R.string.livetv_empty_desc),
                tokens = tokens,
                actionLabel = ctx.getString(R.string.livetv_configure_now),
                onAction = { requireAppNavigator().navigate(NavDestination.LiveTvSettings) }
            )
            return
        }

        val playlists = buildLiveTvPlaylistOptions(ui, ctx.getString(R.string.livetv_playlist_all))
        val activePlaylist = playlists.firstOrNull { it.id == selectedPlaylistId } ?: playlists.first()
        playlistFilterBtn?.setLabel("${activePlaylist.name} (${activePlaylist.channelCount})")

        val scoped = scopeChannelsByPlaylist(ui.channels, selectedPlaylistId)
        latestScopedChannels = scoped

        val groups = buildLiveTvChannelGroups(
            scopedChannels = scoped,
            favoriteIds = ui.favoriteChannelIds,
            recentIds = ui.recentChannelIds,
            favoritesLabel = ctx.getString(R.string.livetv_group_favorites),
            recentLabel = ctx.getString(R.string.livetv_group_recent),
            allLabel = ctx.getString(R.string.livetv_group_all),
            allChannels = ui.channels,
            showRecent = ui.settings.showRecentGroup
        )
        if (groups.none { it.id == selectedGroupId }) {
            selectedGroupId = groups.firstOrNull { it.channelCount > 0 }?.id ?: ChannelGroup.ALL
        }

        groupsList?.adapter = GroupAdapter(groups, selectedGroupId, tokens) { group ->
            selectedGroupId = group.id
            renderChannelsAndEpg(ui, programs, nowMs, playbackState)
        }

        renderChannelsAndEpg(ui, programs, nowMs, playbackState)
    }

    private fun renderChannelsAndEpg(
        ui: LiveTvUiState,
        programs: Map<String, List<EpgProgram>>,
        nowMs: Long,
        playbackState: LivePlaybackState
    ) {
        val tokens = themeController.tokens.value
        val channels = filterChannelsForGroup(
            scopedChannels = latestScopedChannels,
            groupId = selectedGroupId,
            favoriteIds = ui.favoriteChannelIds,
            recentIds = ui.recentChannelIds,
            allChannels = ui.channels
        )
        latestGroupChannels = channels

        channelsGrid?.adapter = ChannelGridAdapter(
            channels = channels,
            programs = programs,
            nowMs = nowMs,
            playingKey = playbackState.channelKey,
            favorites = ui.favoriteChannelIds,
            tokens = tokens,
            onFocused = { ch ->
                focusedChannel = ch
                renderEpgForChannel(ch, programs[ch.key].orEmpty(), nowMs)
            },
            onClick = { ch ->
                focusedChannel = ch
                if (playbackState.channelKey == ch.key) {
                    setFullscreenMode(true)
                } else {
                    viewModel.play(ch, watchedInGroupId = selectedGroupId)
                    if (ui.settings.openFullscreenOnSelect) {
                        setFullscreenMode(true)
                    }
                }
            },
            onLongClick = { ch ->
                val wasFav = ch.id in ui.favoriteChannelIds
                viewModel.toggleFavorite(ch)
                val msg = if (wasFav) getString(R.string.livetv_favorite_removed, ch.name)
                else getString(R.string.livetv_favorite_added, ch.name)
                Toast.makeText(requireContext(), msg, Toast.LENGTH_SHORT).show()
            }
        )

        val targetCh = focusedChannel?.takeIf { c -> channels.any { it.key == c.key } }
            ?: channels.firstOrNull { it.key == playbackState.channelKey }
            ?: channels.firstOrNull()
        if (targetCh != null) {
            focusedChannel = targetCh
            renderEpgForChannel(targetCh, programs[targetCh.key].orEmpty(), nowMs)
            updateFullscreenOsd(targetCh, programs[targetCh.key].orEmpty(), nowMs)
        }
    }

    private fun renderEpgForChannel(channel: LiveTvChannel, items: List<EpgProgram>, nowMs: Long) {
        val tokens = themeController.tokens.value
        epgList?.adapter = EpgAdapter(
            channel = channel,
            programs = items,
            nowMs = nowMs,
            timeFormat = timeFormat,
            tokens = tokens,
            onClick = { prog ->
                if (prog.isLive(nowMs)) {
                    viewModel.play(channel, watchedInGroupId = selectedGroupId)
                    setFullscreenMode(true)
                } else if (prog.stopMs <= nowMs && channel.catchup != null) {
                    if (viewModel.playCatchup(channel, prog)) {
                        setFullscreenMode(true)
                    }
                }
            }
        )
    }

    private fun updateFullscreenOsd(channel: LiveTvChannel, programs: List<EpgProgram>, nowMs: Long) {
        fullscreenOsdTitle?.text = channel.name
        val live = programs.firstOrNull { it.isLive(nowMs) }
        fullscreenOsdSub?.text = if (live != null) {
            "${timeFormat.format(Date(live.startMs))} - ${timeFormat.format(Date(live.stopMs))}  •  ${live.title}"
        } else {
            getString(R.string.livetv_default_program_title)
        }
    }

    private fun setFullscreenMode(fullscreen: Boolean) {
        if (isFullscreen == fullscreen) return
        isFullscreen = fullscreen
        backCallback.isEnabled = fullscreen
        val pv = previewPlayerView ?: return
        (pv.parent as? ViewGroup)?.removeView(pv)
        if (fullscreen) {
            guideContainer?.visibility = View.GONE
            fullscreenContainer?.visibility = View.VISIBLE
            fullscreenContainer?.addView(pv, 0, FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT))
            fullscreenContainer?.requestFocus()
        } else {
            fullscreenContainer?.visibility = View.GONE
            guideContainer?.visibility = View.VISIBLE
            previewPlayerHost?.addView(pv, 0, FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT))
            channelsGrid?.requestFocus()
        }
    }

    private fun zapChannel(delta: Int) {
        val list = latestGroupChannels.ifEmpty { latestScopedChannels }
        if (list.isEmpty()) return
        val currentKey = viewModel.playback.playingChannel?.key ?: focusedChannel?.key
        val idx = list.indexOfFirst { it.key == currentKey }.coerceAtLeast(0)
        val next = list[(idx + delta + list.size) % list.size]
        focusedChannel = next
        viewModel.play(next, watchedInGroupId = selectedGroupId)
        updateFullscreenOsd(next, latestPrograms[next.key].orEmpty(), latestNowMs)
    }

    private fun showPlaylistPicker() {
        val ctx = context ?: return
        val nav = requireAppNavigator()
        val options = buildLiveTvPlaylistOptions(latestUi, ctx.getString(R.string.livetv_playlist_all))
        val choices = options.map { opt ->
            TvChoiceItem(
                id = opt.id ?: "__ALL__",
                title = opt.name,
                subtitle = ctx.getString(R.string.livetv_channels_count, opt.channelCount),
                selected = opt.id == selectedPlaylistId
            )
        }
        lateinit var dlg: View
        dlg = TvChoiceListDialog.buildView(
            context = ctx,
            title = ctx.getString(R.string.livetv_select_playlist),
            items = choices,
            tokens = themeController.tokens.value,
            onSelect = { item ->
                nav.dismissModalOverlay(dlg)
                selectedPlaylistId = item.id.takeUnless { it == "__ALL__" }
                renderState(latestUi, latestPrograms, latestNowMs, viewModel.playbackState.value)
            },
            onDismiss = { nav.dismissModalOverlay(dlg) }
        )
        nav.showModalOverlay(dlg)
    }

    private data class Quad<A, B, C, D>(val a: A, val b: B, val c: C, val d: D)

    private class GroupAdapter(
        private val groups: List<ChannelGroup>,
        private val selectedId: String,
        private val tokens: NuvioNativeThemeTokens,
        private val onSelect: (ChannelGroup) -> Unit
    ) : RecyclerView.Adapter<RecyclerView.ViewHolder>() {

        override fun getItemCount(): Int = groups.size

        override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): RecyclerView.ViewHolder {
            val ctx = parent.context
            val row = LinearLayout(ctx).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                isFocusable = true
                isFocusableInTouchMode = true
                setPaddingRelative(ctx.dp(14), ctx.dp(11), ctx.dp(14), ctx.dp(11))
                layoutParams = RecyclerView.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
            }
            val label = TextView(ctx).apply {
                id = android.R.id.text1
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f)
                maxLines = 1
                ellipsize = TextUtils.TruncateAt.END
            }
            val count = TextView(ctx).apply {
                id = android.R.id.text2
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
            }
            row.addView(label, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
            row.addView(count, LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
                marginStart = ctx.dp(8)
            })
            return object : RecyclerView.ViewHolder(row) {}
        }

        override fun onBindViewHolder(holder: RecyclerView.ViewHolder, position: Int) {
            val grp = groups[position]
            val row = holder.itemView as LinearLayout
            val label = row.findViewById<TextView>(android.R.id.text1)
            val count = row.findViewById<TextView>(android.R.id.text2)
            val isSelected = grp.id == selectedId
            label.text = grp.name
            label.setTextColor(if (isSelected) tokens.primary else tokens.textPrimary)
            label.applyTvFont(tokens, bold = isSelected)
            count.text = grp.channelCount.toString()
            count.setTextColor(tokens.textSecondary)
            count.applyTvFont(tokens)

            fun style(focused: Boolean) {
                row.background = GradientDrawable().apply {
                    shape = GradientDrawable.RECTANGLE
                    cornerRadius = row.dpF(10f)
                    setColor(
                        when {
                            focused -> tokens.focusBackground
                            isSelected -> tokens.backgroundElevated
                            else -> Color.TRANSPARENT
                        }
                    )
                    if (focused) setStroke(row.dp(2), tokens.focusRing)
                }
            }
            style(row.hasFocus())
            row.setOnFocusChangeListener { _, focused -> style(focused) }
            row.setOnClickListener { onSelect(grp) }
        }
    }

    private class ChannelGridAdapter(
        private val channels: List<LiveTvChannel>,
        private val programs: Map<String, List<EpgProgram>>,
        private val nowMs: Long,
        private val playingKey: String?,
        private val favorites: Set<String>,
        private val tokens: NuvioNativeThemeTokens,
        private val onFocused: (LiveTvChannel) -> Unit,
        private val onClick: (LiveTvChannel) -> Unit,
        private val onLongClick: (LiveTvChannel) -> Unit
    ) : RecyclerView.Adapter<ChannelGridAdapter.ChannelVH>() {

        override fun getItemCount(): Int = channels.size

        override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): ChannelVH {
            val ctx = parent.context
            val card = LinearLayout(ctx).apply {
                orientation = LinearLayout.VERTICAL
                isFocusable = true
                isFocusableInTouchMode = true
                setPaddingRelative(ctx.dp(12), ctx.dp(10), ctx.dp(12), ctx.dp(10))
                layoutParams = RecyclerView.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ctx.dp(108))
            }
            return ChannelVH(card, tokens)
        }

        override fun onBindViewHolder(holder: ChannelVH, position: Int) {
            val ch = channels[position]
            val liveProg = programs[ch.key]?.firstOrNull { it.isLive(nowMs) }
            holder.bind(
                channel = ch,
                liveProg = liveProg,
                nowMs = nowMs,
                isPlaying = ch.key == playingKey,
                isFav = ch.id in favorites,
                onFocused = onFocused,
                onClick = onClick,
                onLongClick = onLongClick
            )
        }

        class ChannelVH(
            private val card: LinearLayout,
            private val tokens: NuvioNativeThemeTokens
        ) : RecyclerView.ViewHolder(card) {

            private val headerRow = LinearLayout(card.context).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
            }
            private val logoIv = ImageView(card.context).apply {
                scaleType = ImageView.ScaleType.FIT_CENTER
            }
            private val nameTv = TextView(card.context).apply {
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f)
                maxLines = 1
                ellipsize = TextUtils.TruncateAt.END
            }
            private val favTv = TextView(card.context).apply {
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
            }
            private val progTv = TextView(card.context).apply {
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
                maxLines = 1
                ellipsize = TextUtils.TruncateAt.END
            }
            private val progressTrack = LinearLayout(card.context).apply {
                orientation = LinearLayout.HORIZONTAL
                background = GradientDrawable().apply {
                    shape = GradientDrawable.RECTANGLE
                    cornerRadius = card.dpF(2f)
                    setColor(0x33FFFFFF)
                }
            }
            private val progressFill = View(card.context).apply {
                background = GradientDrawable().apply {
                    shape = GradientDrawable.RECTANGLE
                    cornerRadius = card.dpF(2f)
                    setColor(tokens.primary)
                }
            }
            private val progressRemain = View(card.context)

            init {
                headerRow.addView(logoIv, LinearLayout.LayoutParams(card.dp(34), card.dp(26)).apply {
                    marginEnd = card.dp(8)
                })
                headerRow.addView(nameTv, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
                headerRow.addView(favTv, LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT))
                card.addView(headerRow, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))
                card.addView(progTv, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
                    topMargin = card.dp(8)
                })
                progressTrack.addView(progressFill, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 0f))
                progressTrack.addView(progressRemain, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 1f))
                card.addView(progressTrack, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, card.dp(4)).apply {
                    topMargin = card.dp(8)
                })
            }

            fun bind(
                channel: LiveTvChannel,
                liveProg: EpgProgram?,
                nowMs: Long,
                isPlaying: Boolean,
                isFav: Boolean,
                onFocused: (LiveTvChannel) -> Unit,
                onClick: (LiveTvChannel) -> Unit,
                onLongClick: (LiveTvChannel) -> Unit
            ) {
                val ctx = card.context
                val prefix = if (channel.number > 0) "${channel.number}. " else ""
                nameTv.text = "$prefix${channel.name}"
                nameTv.setTextColor(if (isPlaying) tokens.primary else tokens.textPrimary)
                nameTv.applyTvFont(tokens, bold = true)

                favTv.text = buildString {
                    if (isPlaying) append("● ")
                    if (isFav) append("★")
                }
                favTv.setTextColor(tokens.rating)

                val logo = channel.logoUrl
                if (!logo.isNullOrBlank()) {
                    logoIv.visibility = View.VISIBLE
                    ctx.imageLoader.enqueue(
                        ImageRequest.Builder(ctx).data(logo).target(ImageViewTarget(logoIv)).build()
                    )
                } else {
                    logoIv.visibility = View.GONE
                }

                progTv.text = liveProg?.title ?: ctx.getString(R.string.livetv_default_program_title)
                progTv.setTextColor(tokens.textSecondary)
                progTv.applyTvFont(tokens)

                val pct = (liveProg?.progress(nowMs) ?: 0f).coerceIn(0f, 1f)
                (progressFill.layoutParams as LinearLayout.LayoutParams).weight = pct
                (progressRemain.layoutParams as LinearLayout.LayoutParams).weight = (1f - pct).coerceAtLeast(0.0001f)
                progressTrack.requestLayout()
                progressTrack.visibility = if (liveProg != null) View.VISIBLE else View.INVISIBLE

                fun style(focused: Boolean) {
                    card.background = GradientDrawable().apply {
                        shape = GradientDrawable.RECTANGLE
                        cornerRadius = card.dpF(10f)
                        setColor(if (focused) tokens.focusBackground else tokens.backgroundCard)
                        setStroke(
                            if (focused) card.dp(2) else card.dp(1),
                            when {
                                focused -> tokens.focusRing
                                isPlaying -> tokens.primary
                                else -> tokens.border
                            }
                        )
                    }
                }
                style(card.hasFocus())
                card.setOnFocusChangeListener { _, focused ->
                    style(focused)
                    if (focused) onFocused(channel)
                }
                card.setOnClickListener { onClick(channel) }
                card.setOnLongClickListener {
                    onLongClick(channel)
                    true
                }
            }
        }
    }

    private class EpgAdapter(
        private val channel: LiveTvChannel,
        private val programs: List<EpgProgram>,
        private val nowMs: Long,
        private val timeFormat: SimpleDateFormat,
        private val tokens: NuvioNativeThemeTokens,
        private val onClick: (EpgProgram) -> Unit
    ) : RecyclerView.Adapter<RecyclerView.ViewHolder>() {

        override fun getItemCount(): Int = programs.size

        override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): RecyclerView.ViewHolder {
            val ctx = parent.context
            val row = LinearLayout(ctx).apply {
                orientation = LinearLayout.VERTICAL
                isFocusable = true
                isFocusableInTouchMode = true
                setPaddingRelative(ctx.dp(12), ctx.dp(8), ctx.dp(12), ctx.dp(8))
                layoutParams = RecyclerView.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
            }
            val meta = TextView(ctx).apply {
                id = android.R.id.text1
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 11f)
            }
            val title = TextView(ctx).apply {
                id = android.R.id.text2
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 13.5f)
                maxLines = 2
                ellipsize = TextUtils.TruncateAt.END
            }
            row.addView(meta)
            row.addView(title, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
                topMargin = ctx.dp(2)
            })
            return object : RecyclerView.ViewHolder(row) {}
        }

        override fun onBindViewHolder(holder: RecyclerView.ViewHolder, position: Int) {
            val prog = programs[position]
            val row = holder.itemView as LinearLayout
            val ctx = row.context
            val meta = row.findViewById<TextView>(android.R.id.text1)
            val title = row.findViewById<TextView>(android.R.id.text2)
            val isLive = prog.isLive(nowMs)
            val isPast = prog.stopMs <= nowMs
            val badge = when {
                isLive -> ctx.getString(R.string.livetv_live_badge)
                isPast && channel.catchup != null -> ctx.getString(R.string.livetv_catchup_badge)
                isPast -> ctx.getString(R.string.livetv_past_badge)
                else -> ctx.getString(R.string.livetv_upcoming_badge)
            }
            val timeRange = "${timeFormat.format(Date(prog.startMs))} - ${timeFormat.format(Date(prog.stopMs))}"
            meta.text = "$timeRange  •  $badge"
            meta.setTextColor(if (isLive) tokens.primary else tokens.textSecondary)
            meta.applyTvFont(tokens, bold = isLive)

            title.text = prog.title
            title.setTextColor(if (isLive) tokens.textPrimary else tokens.textSecondary)
            title.applyTvFont(tokens, bold = isLive)

            fun style(focused: Boolean) {
                row.background = GradientDrawable().apply {
                    shape = GradientDrawable.RECTANGLE
                    cornerRadius = row.dpF(8f)
                    setColor(
                        when {
                            focused -> tokens.focusBackground
                            isLive -> tokens.backgroundElevated
                            else -> tokens.backgroundCard
                        }
                    )
                    if (focused) setStroke(row.dp(2), tokens.focusRing)
                }
            }
            style(row.hasFocus())
            row.setOnFocusChangeListener { _, focused -> style(focused) }
            row.setOnClickListener { onClick(prog) }
        }
    }
}
