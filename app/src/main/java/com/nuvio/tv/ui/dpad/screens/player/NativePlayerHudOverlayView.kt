package com.nuvio.tv.ui.dpad.screens.player

import android.content.Context
import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.text.TextUtils
import android.text.format.DateFormat
import android.util.AttributeSet
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import coil3.imageLoader
import coil3.request.ImageRequest
import coil3.request.crossfade
import coil3.target.ImageViewTarget
import com.nuvio.tv.R
import com.nuvio.tv.data.local.InternalPlayerEngine
import com.nuvio.tv.ui.dpad.icons.TvIcons
import com.nuvio.tv.ui.dpad.theme.NuvioNativeThemeTokens
import com.nuvio.tv.ui.dpad.widgets.TvActionButtonView
import com.nuvio.tv.ui.dpad.widgets.TvLoadingIndicatorView
import com.nuvio.tv.ui.dpad.widgets.applyTvFont
import com.nuvio.tv.ui.dpad.widgets.dp
import com.nuvio.tv.ui.dpad.widgets.dpF
import com.nuvio.tv.ui.screens.player.PlaybackTimelineState
import com.nuvio.tv.ui.screens.player.PlayerEvent
import com.nuvio.tv.ui.screens.player.PlayerStreamingStatsState
import com.nuvio.tv.ui.screens.player.PlayerUiState
import com.nuvio.tv.ui.screens.player.PostPlayMode
import com.nuvio.tv.ui.screens.player.PostPlayRecommendationUiState
import java.util.Date
import java.util.Locale

/**
 * Pure Android View Video Player HUD & Status Overlays (zero Compose / zero Haze).
 *
 * Preserves exact BaselineProfile accessibility descriptions (`"Pause"`, `"Play"`,
 * `"Sources"`, `"Subtitles"`) so UIAutomator macrobenchmarks continue to pass.
 */
class NativePlayerHudOverlayView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
    defStyleAttr: Int = 0
) : FrameLayout(context, attrs, defStyleAttr) {

    var onPlayerEvent: ((PlayerEvent) -> Unit)? = null
    var onNavigateBack: (() -> Unit)? = null
    var onOpenRecommendation: ((id: String, contentType: String) -> Unit)? = null

    private var themeTokens: NuvioNativeThemeTokens = NuvioNativeThemeTokens()
    private var loadedBackdropUrl: String? = null
    private var loadedLogoUrl: String? = null

    // 1. Controls Overlay (Top + Bottom bars)
    private val controlsLayer = FrameLayout(context).apply { visibility = GONE }
    private val topBar = LinearLayout(context).apply {
        orientation = LinearLayout.HORIZONTAL
        gravity = Gravity.CENTER_VERTICAL
        setPaddingRelative(dp(40), dp(26), dp(40), dp(22))
        background = GradientDrawable(
            GradientDrawable.Orientation.TOP_BOTTOM,
            intArrayOf(0xD8000000.toInt(), 0x00000000)
        )
    }
    private val titleColumn = LinearLayout(context).apply { orientation = LinearLayout.VERTICAL }
    private val titleView = TextView(context).apply {
        setTextSize(TypedValue.COMPLEX_UNIT_SP, 22f)
        setTextColor(Color.WHITE)
        maxLines = 1
        ellipsize = TextUtils.TruncateAt.END
    }
    private val subtitleView = TextView(context).apply {
        setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f)
        setTextColor(0xCCFFFFFF.toInt())
        maxLines = 1
        ellipsize = TextUtils.TruncateAt.END
    }
    private val clockView = TextView(context).apply {
        setTextSize(TypedValue.COMPLEX_UNIT_SP, 16f)
        setTextColor(0xE6FFFFFF.toInt())
    }

    private val bottomBar = LinearLayout(context).apply {
        orientation = LinearLayout.VERTICAL
        setPaddingRelative(dp(40), dp(26), dp(40), dp(28))
        background = GradientDrawable(
            GradientDrawable.Orientation.BOTTOM_TOP,
            intArrayOf(0xE6000000.toInt(), 0x80000000.toInt(), 0x00000000)
        )
    }
    private val chapterTitleView = TextView(context).apply {
        setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f)
        setTextColor(0xCCFFFFFF.toInt())
        visibility = GONE
    }
    private val timelineRow = LinearLayout(context).apply {
        orientation = LinearLayout.HORIZONTAL
        gravity = Gravity.CENTER_VERTICAL
    }
    private val positionText = TextView(context).apply {
        setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f)
        setTextColor(Color.WHITE)
    }
    private val progressTrack = FrameLayout(context).apply {
        background = GradientDrawable().apply {
            shape = GradientDrawable.RECTANGLE
            cornerRadius = dpF(3f)
            setColor(0x44FFFFFF)
        }
    }
    private val bufferedBar = View(context).apply {
        background = GradientDrawable().apply {
            shape = GradientDrawable.RECTANGLE
            cornerRadius = dpF(3f)
            setColor(0x66FFFFFF)
        }
    }
    private val playedBar = View(context).apply {
        background = GradientDrawable().apply {
            shape = GradientDrawable.RECTANGLE
            cornerRadius = dpF(3f)
            setColor(Color.WHITE)
        }
    }
    private val durationText = TextView(context).apply {
        setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f)
        setTextColor(0xCCFFFFFF.toInt())
    }

    private val buttonsRow = LinearLayout(context).apply {
        orientation = LinearLayout.HORIZONTAL
        gravity = Gravity.CENTER_VERTICAL
    }
    val playPauseBtn = TvActionButtonView(context).apply {
        setIcon(TvIcons.Pause)
        setLabel("Pause")
        contentDescription = "Pause"
        setOnClickListener { onPlayerEvent?.invoke(PlayerEvent.OnPlayPause) }
    }
    private val subtitlesBtn = TvActionButtonView(context).apply {
        setIcon(TvIcons.Subtitles)
        setLabel("Subtitles")
        contentDescription = "Subtitles"
        setOnClickListener { onPlayerEvent?.invoke(PlayerEvent.OnShowSubtitleOverlay) }
    }
    private val audioBtn = TvActionButtonView(context).apply {
        setIcon(TvIcons.VolumeUp)
        setLabel("Audio")
        contentDescription = "Audio"
        setOnClickListener { onPlayerEvent?.invoke(PlayerEvent.OnShowAudioOverlay) }
    }
    private val sourcesBtn = TvActionButtonView(context).apply {
        setIcon(TvIcons.List)
        setLabel("Sources")
        contentDescription = "Sources"
        setOnClickListener { onPlayerEvent?.invoke(PlayerEvent.OnShowSourcesPanel) }
    }
    private val episodesBtn = TvActionButtonView(context).apply {
        setIcon(TvIcons.Grid)
        setLabel("Episodes")
        visibility = GONE
        setOnClickListener { onPlayerEvent?.invoke(PlayerEvent.OnShowEpisodesPanel) }
    }
    private val chaptersBtn = TvActionButtonView(context).apply {
        setIcon(TvIcons.History)
        setLabel("Chapters")
        visibility = GONE
        setOnClickListener { onPlayerEvent?.invoke(PlayerEvent.OnShowChaptersPanel) }
    }
    private val speedBtn = TvActionButtonView(context).apply {
        setIcon(TvIcons.Speed)
        setLabel("1x")
        setOnClickListener { onPlayerEvent?.invoke(PlayerEvent.OnShowSpeedDialog) }
    }
    private val aspectBtn = TvActionButtonView(context).apply {
        setIcon(TvIcons.AspectRatio)
        setLabel("Aspect")
        setOnClickListener { onPlayerEvent?.invoke(PlayerEvent.OnToggleAspectRatio) }
    }
    private val ttsBtn = TvActionButtonView(context).apply {
        setIcon(TvIcons.Mic)
        setLabel("TTS")
        setOnClickListener { onPlayerEvent?.invoke(PlayerEvent.OnShowTtsOverlay) }
    }
    private val infoBtn = TvActionButtonView(context).apply {
        setIcon(TvIcons.Info)
        setLabel("Info")
        setOnClickListener { onPlayerEvent?.invoke(PlayerEvent.OnShowStreamInfo) }
    }
    private val engineBtn = TvActionButtonView(context).apply {
        setIcon(TvIcons.Tune)
        setLabel("MPV")
        setOnClickListener { onPlayerEvent?.invoke(PlayerEvent.OnSwitchInternalPlayerEngine) }
    }

    // 2. Loading Overlay
    private val loadingLayer = FrameLayout(context).apply {
        setBackgroundColor(Color.BLACK)
        visibility = GONE
    }
    private val loadingBackdrop = ImageView(context).apply {
        scaleType = ImageView.ScaleType.CENTER_CROP
        alpha = 0.42f
    }
    private val loadingCenter = LinearLayout(context).apply {
        orientation = LinearLayout.VERTICAL
        gravity = Gravity.CENTER
    }
    private val loadingLogo = ImageView(context).apply {
        scaleType = ImageView.ScaleType.FIT_CENTER
        visibility = GONE
    }
    private val loadingSpinner = TvLoadingIndicatorView(context)
    private val loadingTorrentStats = TextView(context).apply {
        setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f)
        setTextColor(0xCCFFFFFF.toInt())
        gravity = Gravity.CENTER
        visibility = GONE
    }

    // 3. Pause Metadata Overlay
    private val pauseOverlay = LinearLayout(context).apply {
        orientation = LinearLayout.VERTICAL
        gravity = Gravity.CENTER_VERTICAL
        setPaddingRelative(dp(64), dp(48), dp(220), dp(48))
        setBackgroundColor(0xAA000000.toInt())
        visibility = GONE
    }
    private val pauseTitle = TextView(context).apply {
        setTextSize(TypedValue.COMPLEX_UNIT_SP, 30f)
        setTextColor(Color.WHITE)
    }
    private val pauseDesc = TextView(context).apply {
        setTextSize(TypedValue.COMPLEX_UNIT_SP, 15f)
        setTextColor(0xCCFFFFFF.toInt())
        maxLines = 4
        ellipsize = TextUtils.TruncateAt.END
    }

    // 4. Floating badges & prompts
    private val skipIntroBtn = TvActionButtonView(context).apply {
        setIcon(TvIcons.SkipNext)
        setLabel("Skip Intro")
        isPrimaryStyle = true
        visibility = GONE
        setOnClickListener { onPlayerEvent?.invoke(PlayerEvent.OnSkipIntro) }
    }
    private val toastPill = TextView(context).apply {
        setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f)
        setTextColor(Color.WHITE)
        setPaddingRelative(dp(18), dp(10), dp(18), dp(10))
        visibility = GONE
    }
    private val statsBadge = TextView(context).apply {
        setTextSize(TypedValue.COMPLEX_UNIT_SP, 11.5f)
        setTextColor(0xE6FFFFFF.toInt())
        setPaddingRelative(dp(12), dp(8), dp(12), dp(8))
        visibility = GONE
    }
    private val parentalBanner = TextView(context).apply {
        setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f)
        setTextColor(Color.WHITE)
        setPaddingRelative(dp(16), dp(10), dp(16), dp(10))
        visibility = GONE
    }

    // 5. Next Episode / PostPlay Card
    private val postPlayCard = LinearLayout(context).apply {
        orientation = LinearLayout.VERTICAL
        setPadding(dp(20), dp(16), dp(20), dp(16))
        visibility = GONE
    }
    private val postPlayLabel = TextView(context).apply {
        setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
    }
    private val postPlayTitle = TextView(context).apply {
        setTextSize(TypedValue.COMPLEX_UNIT_SP, 17f)
        maxLines = 2
        ellipsize = TextUtils.TruncateAt.END
    }
    private val postPlayActions = LinearLayout(context).apply {
        orientation = LinearLayout.HORIZONTAL
    }
    private val postPlayPrimaryBtn = TvActionButtonView(context).apply { isPrimaryStyle = true }
    private val postPlayDismissBtn = TvActionButtonView(context)

    // 6. Error Overlay
    private val errorLayer = LinearLayout(context).apply {
        orientation = LinearLayout.VERTICAL
        gravity = Gravity.CENTER
        setBackgroundColor(0xE6000000.toInt())
        setPadding(dp(48), dp(32), dp(48), dp(32))
        visibility = GONE
    }
    private val errorMessageTv = TextView(context).apply {
        setTextSize(TypedValue.COMPLEX_UNIT_SP, 17f)
        setTextColor(Color.WHITE)
        gravity = Gravity.CENTER
    }
    private val errorButtonsRow = LinearLayout(context).apply {
        orientation = LinearLayout.HORIZONTAL
        gravity = Gravity.CENTER
    }
    private val retryBtn = TvActionButtonView(context).apply {
        setIcon(TvIcons.Refresh)
        setLabel(context.getString(R.string.action_retry))
        isPrimaryStyle = true
        setOnClickListener { onPlayerEvent?.invoke(PlayerEvent.OnRetry) }
    }
    private val switchMpvBtn = TvActionButtonView(context).apply {
        setLabel("Switch to MPV")
        visibility = GONE
        setOnClickListener { onPlayerEvent?.invoke(PlayerEvent.OnSwitchToMpvPlayer) }
    }
    private val playNoAudioBtn = TvActionButtonView(context).apply {
        setLabel("Play without audio")
        visibility = GONE
        setOnClickListener { onPlayerEvent?.invoke(PlayerEvent.OnPlayWithoutAudio) }
    }
    private val backErrorBtn = TvActionButtonView(context).apply {
        setLabel(context.getString(R.string.action_back))
        setOnClickListener { onNavigateBack?.invoke() }
    }

    init {
        // Build Controls Layer
        titleColumn.addView(titleView)
        titleColumn.addView(subtitleView)
        topBar.addView(titleColumn, LinearLayout.LayoutParams(0, LayoutParams.WRAP_CONTENT, 1f))
        topBar.addView(clockView, LinearLayout.LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT))
        controlsLayer.addView(topBar, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT, Gravity.TOP))

        progressTrack.addView(bufferedBar, LayoutParams(0, LayoutParams.MATCH_PARENT))
        progressTrack.addView(playedBar, LayoutParams(0, LayoutParams.MATCH_PARENT))
        timelineRow.addView(positionText, LinearLayout.LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT).apply {
            marginEnd = dp(12)
        })
        timelineRow.addView(progressTrack, LinearLayout.LayoutParams(0, dp(6), 1f))
        timelineRow.addView(durationText, LinearLayout.LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT).apply {
            marginStart = dp(12)
        })

        listOf(
            playPauseBtn, subtitlesBtn, audioBtn, sourcesBtn, episodesBtn,
            chaptersBtn, speedBtn, aspectBtn, ttsBtn, infoBtn, engineBtn
        ).forEachIndexed { idx, btn ->
            buttonsRow.addView(btn, LinearLayout.LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT).apply {
                if (idx > 0) marginStart = dp(8)
            })
        }

        bottomBar.addView(chapterTitleView, LinearLayout.LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT).apply {
            bottomMargin = dp(6)
        })
        bottomBar.addView(timelineRow, LinearLayout.LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT).apply {
            bottomMargin = dp(14)
        })
        bottomBar.addView(buttonsRow, LinearLayout.LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT))
        controlsLayer.addView(bottomBar, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT, Gravity.BOTTOM))
        addView(controlsLayer, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT))

        // Pause overlay
        pauseOverlay.addView(pauseTitle)
        pauseOverlay.addView(pauseDesc, LinearLayout.LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT).apply {
            topMargin = dp(12)
        })
        addView(pauseOverlay, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT))

        // Skip Intro button (bottom-end above controls)
        addView(skipIntroBtn, LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT, Gravity.BOTTOM or Gravity.END).apply {
            marginEnd = dp(44)
            bottomMargin = dp(148)
        })

        // PostPlay Card (bottom-end)
        postPlayActions.addView(postPlayPrimaryBtn)
        postPlayActions.addView(postPlayDismissBtn, LinearLayout.LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT).apply {
            marginStart = dp(10)
        })
        postPlayCard.addView(postPlayLabel)
        postPlayCard.addView(postPlayTitle, LinearLayout.LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT).apply {
            topMargin = dp(4)
            bottomMargin = dp(12)
        })
        postPlayCard.addView(postPlayActions)
        addView(postPlayCard, LayoutParams(dp(400), LayoutParams.WRAP_CONTENT, Gravity.BOTTOM or Gravity.END).apply {
            marginEnd = dp(44)
            bottomMargin = dp(128)
        })

        // Transient pill & stats badges
        addView(toastPill, LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT, Gravity.TOP or Gravity.CENTER_HORIZONTAL).apply {
            topMargin = dp(28)
        })
        addView(parentalBanner, LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT, Gravity.TOP or Gravity.START).apply {
            marginStart = dp(40)
            topMargin = dp(28)
        })
        addView(statsBadge, LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT, Gravity.TOP or Gravity.END).apply {
            marginEnd = dp(32)
            topMargin = dp(76)
        })

        // Loading Layer
        loadingLayer.addView(loadingBackdrop, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT))
        loadingCenter.addView(loadingLogo, LinearLayout.LayoutParams(dp(300), dp(90)).apply { bottomMargin = dp(18) })
        loadingCenter.addView(loadingSpinner)
        loadingCenter.addView(loadingTorrentStats, LinearLayout.LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT).apply {
            topMargin = dp(12)
        })
        loadingLayer.addView(loadingCenter, LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT, Gravity.CENTER))
        addView(loadingLayer, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT))

        // Error Layer
        errorButtonsRow.addView(retryBtn)
        errorButtonsRow.addView(switchMpvBtn, LinearLayout.LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT).apply { marginStart = dp(10) })
        errorButtonsRow.addView(playNoAudioBtn, LinearLayout.LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT).apply { marginStart = dp(10) })
        errorButtonsRow.addView(backErrorBtn, LinearLayout.LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT).apply { marginStart = dp(10) })
        errorLayer.addView(errorMessageTv, LinearLayout.LayoutParams(dp(640), LayoutParams.WRAP_CONTENT).apply { bottomMargin = dp(20) })
        errorLayer.addView(errorButtonsRow)
        addView(errorLayer, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT))
    }

    fun applyTheme(tokens: NuvioNativeThemeTokens) {
        themeTokens = tokens
        titleView.applyTvFont(tokens, bold = true)
        subtitleView.applyTvFont(tokens)
        clockView.applyTvFont(tokens, bold = true)
        chapterTitleView.applyTvFont(tokens)
        positionText.applyTvFont(tokens, bold = true)
        durationText.applyTvFont(tokens)
        pauseTitle.applyTvFont(tokens, bold = true)
        pauseDesc.applyTvFont(tokens)
        errorMessageTv.applyTvFont(tokens, bold = true)
        (playedBar.background as? GradientDrawable)?.setColor(tokens.secondary)
        listOf(
            playPauseBtn, subtitlesBtn, audioBtn, sourcesBtn, episodesBtn, chaptersBtn,
            speedBtn, aspectBtn, ttsBtn, infoBtn, engineBtn, skipIntroBtn,
            postPlayPrimaryBtn, postPlayDismissBtn, retryBtn, switchMpvBtn, playNoAudioBtn, backErrorBtn
        ).forEach { it.applyTheme(tokens) }
        loadingSpinner.applyTheme(tokens)
        toastPill.background = GradientDrawable().apply {
            shape = GradientDrawable.RECTANGLE
            cornerRadius = dpF(10f)
            setColor(0xCC111111.toInt())
            setStroke(dp(1), tokens.border)
        }
        statsBadge.background = GradientDrawable().apply {
            shape = GradientDrawable.RECTANGLE
            cornerRadius = dpF(8f)
            setColor(0xB8000000.toInt())
        }
        parentalBanner.background = GradientDrawable().apply {
            shape = GradientDrawable.RECTANGLE
            cornerRadius = dpF(8f)
            setColor(0xCC1A1A1A.toInt())
            setStroke(dp(1), tokens.primary)
        }
        postPlayCard.background = GradientDrawable().apply {
            shape = GradientDrawable.RECTANGLE
            cornerRadius = dpF(14f)
            setColor(tokens.modal)
            setStroke(dp(1), tokens.border)
        }
        postPlayLabel.setTextColor(tokens.primary)
        postPlayLabel.applyTvFont(tokens, bold = true)
        postPlayTitle.setTextColor(tokens.textPrimary)
        postPlayTitle.applyTvFont(tokens, bold = true)
    }

    fun render(
        ui: PlayerUiState,
        timeline: PlaybackTimelineState,
        stats: PlayerStreamingStatsState,
        postPlayRec: PostPlayRecommendationUiState
    ) {
        val brightness = ui.playerControlsBrightness.coerceIn(0.3f, 1f)
        controlsLayer.alpha = brightness

        // Controls visibility
        val showControls = (ui.showControls || ui.showSeekOverlay) && ui.error == null && !ui.showLoadingOverlay
        val becameVisible = showControls && controlsLayer.visibility != VISIBLE
        controlsLayer.visibility = if (showControls) VISIBLE else GONE
        if (becameVisible) {
            playPauseBtn.post { playPauseBtn.requestFocus() }
        }

        // Top Bar
        titleView.text = ui.contentName ?: ui.title
        subtitleView.text = buildList {
            if (ui.currentSeason != null && ui.currentEpisode != null) {
                add("S${ui.currentSeason} E${ui.currentEpisode}")
            }
            ui.currentEpisodeTitle?.takeIf { it.isNotBlank() }?.let { add(it) }
            ui.currentStreamName?.takeIf { it.isNotBlank() }?.let { add(it) }
        }.joinToString("  •  ")
        clockView.visibility = if (ui.osdClockEnabled) VISIBLE else GONE
        if (ui.osdClockEnabled) {
            clockView.text = DateFormat.getTimeFormat(context).format(Date())
        }

        // Bottom Bar buttons
        if (ui.isPlaying) {
            playPauseBtn.setIcon(TvIcons.Pause)
            playPauseBtn.setLabel("Pause")
            playPauseBtn.contentDescription = "Pause"
        } else {
            playPauseBtn.setIcon(TvIcons.Play)
            playPauseBtn.setLabel("Play")
            playPauseBtn.contentDescription = "Play"
        }
        episodesBtn.visibility = if (ui.currentSeason != null || ui.episodesAll.isNotEmpty()) VISIBLE else GONE
        chaptersBtn.visibility = if (ui.chaptersEnabled && ui.chapters.size >= 2) VISIBLE else GONE
        speedBtn.setLabel(if (ui.playbackSpeed == 1f) "1x" else "${ui.playbackSpeed}x")
        engineBtn.setLabel(if (ui.internalPlayerEngine == InternalPlayerEngine.MVP_PLAYER) "Exo" else "MPV")

        // Timeline & chapter
        val activePos = ui.pendingPreviewSeekPosition ?: timeline.currentPosition
        val dur = timeline.duration.coerceAtLeast(1L)
        positionText.text = formatClock(activePos)
        durationText.text = if (timeline.isLive) "LIVE" else formatClock(timeline.duration)
        val trackW = progressTrack.width
        if (trackW > 0) {
            val playedW = ((activePos.toFloat() / dur) * trackW).toInt().coerceIn(0, trackW)
            val bufW = ((timeline.bufferedPosition.toFloat() / dur) * trackW).toInt().coerceIn(0, trackW)
            playedBar.layoutParams = playedBar.layoutParams.apply { width = playedW }
            bufferedBar.layoutParams = bufferedBar.layoutParams.apply { width = bufW }
            playedBar.requestLayout()
            bufferedBar.requestLayout()
        }
        val activeChapter = if (ui.chaptersEnabled && ui.showChapterTitle && ui.chapters.isNotEmpty()) {
            ui.chapters.lastOrNull { it.startMs <= activePos }?.title
        } else null
        chapterTitleView.text = activeChapter.orEmpty()
        chapterTitleView.visibility = if (!activeChapter.isNullOrBlank()) VISIBLE else GONE

        // Loading overlay
        val showLoading = (ui.showLoadingOverlay && ui.loadingOverlayEnabled) ||
            (ui.isEpisodeAutoPlaySearching && ui.loadingOverlayEnabled)
        loadingLayer.visibility = if (showLoading && ui.error == null) VISIBLE else GONE
        if (showLoading) {
            if (!ui.backdrop.isNullOrBlank() && ui.backdrop != loadedBackdropUrl) {
                loadedBackdropUrl = ui.backdrop
                context.imageLoader.enqueue(
                    ImageRequest.Builder(context).data(ui.backdrop).crossfade(200).target(ImageViewTarget(loadingBackdrop)).build()
                )
            }
            if (!ui.logo.isNullOrBlank() && ui.logo != loadedLogoUrl) {
                loadedLogoUrl = ui.logo
                loadingLogo.visibility = VISIBLE
                context.imageLoader.enqueue(
                    ImageRequest.Builder(context).data(ui.logo).crossfade(200).target(ImageViewTarget(loadingLogo)).build()
                )
            }
            loadingSpinner.applyTheme(themeTokens, ui.loadingMessage ?: ui.title)
            if (ui.isTorrentStream && !ui.hideTorrentStats) {
                val dlMb = stats.torrentDownloadSpeed / 1_048_576.0
                loadingTorrentStats.text = String.format(
                    Locale.US,
                    "↓ %.1f MB/s  •  Peers: %d  •  Seeds: %d  •  Buffer: %.0f%%",
                    dlMb, stats.torrentPeers, stats.torrentSeeds, stats.torrentBufferProgress * 100f
                )
                loadingTorrentStats.visibility = VISIBLE
            } else {
                loadingTorrentStats.visibility = GONE
            }
        }

        // Pause overlay
        pauseOverlay.visibility = if (ui.showPauseOverlay && ui.pauseOverlayEnabled && !showControls && ui.error == null) VISIBLE else GONE
        if (pauseOverlay.visibility == VISIBLE) {
            pauseTitle.text = ui.contentName ?: ui.title
            pauseDesc.text = ui.description.orEmpty()
        }

        // Skip intro
        val skip = ui.activeSkipInterval?.takeIf { !ui.skipIntervalDismissed }
        skipIntroBtn.visibility = if (skip != null && ui.error == null && !showLoading) VISIBLE else GONE
        if (skip != null) {
            skipIntroBtn.setLabel(if (ui.activeSkipTargetsPostCredits) "Skip Credits" else "Skip Intro")
        }

        // Transient pill (Display Mode / Aspect Ratio / Stream Source / Subtitle Delay)
        val pillText = when {
            ui.showSubtitleDelayOverlay -> "Subtitle Delay: ${ui.subtitleDelayMs} ms"
            ui.showDisplayModeInfo -> ui.displayModeInfo?.let {
                it.statusMessage ?: "${it.width}×${it.height} @ ${String.format(Locale.US, "%.2f", it.refreshRate)} Hz"
            }
            ui.showAspectRatioIndicator -> ui.aspectRatioIndicatorText
            ui.showPlayerEngineSwitchInfo -> ui.playerEngineSwitchInfoText
            ui.showStreamSourceIndicator -> ui.streamSourceIndicatorText
            else -> null
        }
        toastPill.text = pillText.orEmpty()
        toastPill.visibility = if (!pillText.isNullOrBlank()) VISIBLE else GONE

        // Parental guide
        if (ui.showParentalGuide && ui.parentalWarnings.isNotEmpty()) {
            parentalBanner.text = ui.parentalWarnings.joinToString("  •  ") { "${it.label}: ${it.severity}" }
            parentalBanner.visibility = VISIBLE
        } else {
            parentalBanner.visibility = GONE
        }

        // Stats HUD / Torrent Stats
        if ((ui.showPlaybackStats || (ui.showTorrentStats && ui.isTorrentStream && !ui.hideTorrentStats)) && !showLoading) {
            val lines = buildList {
                if (ui.showPlaybackStats) {
                    val engine = if (ui.internalPlayerEngine == InternalPlayerEngine.MVP_PLAYER) "MPV" else "ExoPlayer"
                    add("Engine: $engine  •  FPS: ${String.format(Locale.US, "%.2f", ui.detectedFrameRate)}")
                    if (ui.isHdrVideo) add("HDR Active")
                }
                if (ui.showTorrentStats && ui.isTorrentStream && !ui.hideTorrentStats) {
                    val dl = stats.torrentDownloadSpeed / 1_048_576.0
                    add(String.format(Locale.US, "Torrent ↓ %.1f MB/s  P:%d S:%d", dl, stats.torrentPeers, stats.torrentSeeds))
                }
            }
            statsBadge.text = lines.joinToString("\n")
            statsBadge.visibility = VISIBLE
        } else {
            statsBadge.visibility = GONE
        }

        // PostPlay / Next Episode / Recommendation Card
        val mode = ui.postPlayMode
        val rec = postPlayRec.recommendation?.takeIf { postPlayRec.isVisible }
        if (mode != null && !ui.postPlayDismissedForCurrentEpisode && ui.error == null) {
            postPlayCard.visibility = VISIBLE
            when (mode) {
                is PostPlayMode.AutoPlay -> {
                    val cd = mode.countdownSec?.let { " (${it}s)" }.orEmpty()
                    postPlayLabel.text = "NEXT EPISODE$cd"
                    postPlayTitle.text = "S${mode.nextEpisode.season} E${mode.nextEpisode.episode}  •  ${mode.nextEpisode.title}"
                    postPlayPrimaryBtn.setLabel("Play Next")
                    postPlayPrimaryBtn.setOnClickListener { onPlayerEvent?.invoke(PlayerEvent.OnPlayNextEpisode) }
                    postPlayDismissBtn.setLabel(context.getString(R.string.action_close))
                    postPlayDismissBtn.setOnClickListener { onPlayerEvent?.invoke(PlayerEvent.OnDismissNextEpisodeCard) }
                }
                is PostPlayMode.StillWatching -> {
                    postPlayLabel.text = "STILL WATCHING?"
                    postPlayTitle.text = "S${mode.nextEpisode.season} E${mode.nextEpisode.episode}  •  ${mode.nextEpisode.title}"
                    postPlayPrimaryBtn.setLabel("Continue")
                    postPlayPrimaryBtn.setOnClickListener { onPlayerEvent?.invoke(PlayerEvent.OnStillWatchingContinue) }
                    postPlayDismissBtn.setLabel(context.getString(R.string.action_close))
                    postPlayDismissBtn.setOnClickListener { onPlayerEvent?.invoke(PlayerEvent.OnDismissStillWatchingPrompt) }
                }
            }
        } else if (rec != null && ui.error == null) {
            postPlayCard.visibility = VISIBLE
            postPlayLabel.text = "RECOMMENDED NEXT"
            postPlayTitle.text = rec.title
            postPlayPrimaryBtn.setLabel("Open Details")
            postPlayPrimaryBtn.setOnClickListener { onOpenRecommendation?.invoke(rec.id, rec.contentType) }
            postPlayDismissBtn.setLabel(context.getString(R.string.action_close))
            postPlayDismissBtn.setOnClickListener { onNavigateBack?.invoke() }
        } else {
            postPlayCard.visibility = GONE
        }

        // Error overlay
        if (ui.error != null) {
            val wasGone = errorLayer.visibility != VISIBLE
            errorLayer.visibility = VISIBLE
            errorMessageTv.text = ui.error
            switchMpvBtn.visibility = if (ui.showSwitchToMpvErrorAction) VISIBLE else GONE
            playNoAudioBtn.visibility = if (ui.canPlayWithoutAudio) VISIBLE else GONE
            if (wasGone) retryBtn.post { retryBtn.requestFocus() }
        } else {
            errorLayer.visibility = GONE
        }
    }

    fun getControlBarLiftPx(): Float =
        if (controlsLayer.visibility == VISIBLE) bottomBar.height.toFloat().coerceAtLeast(dp(120).toFloat()) else 0f

    private fun formatClock(ms: Long): String {
        val totalSec = (ms / 1000L).coerceAtLeast(0L)
        val hours = totalSec / 3600L
        val minutes = (totalSec % 3600L) / 60L
        val seconds = totalSec % 60L
        return if (hours > 0L) {
            String.format(Locale.US, "%d:%02d:%02d", hours, minutes, seconds)
        } else {
            String.format(Locale.US, "%02d:%02d", minutes, seconds)
        }
    }
}
