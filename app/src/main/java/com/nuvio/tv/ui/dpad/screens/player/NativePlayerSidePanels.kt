package com.nuvio.tv.ui.dpad.screens.player

import android.content.Context
import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.text.TextUtils
import android.util.AttributeSet
import android.util.TypedValue
import android.view.Gravity
import android.view.KeyEvent
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.TextView
import androidx.recyclerview.widget.RecyclerView
import com.nuvio.tv.R
import com.nuvio.tv.data.local.NightMode
import com.nuvio.tv.data.local.SubtitleStyleSettings
import com.nuvio.tv.ui.dpad.container.DpadRowRecyclerView
import com.nuvio.tv.ui.dpad.container.DpadVerticalRecyclerView
import com.nuvio.tv.ui.dpad.theme.NuvioNativeThemeTokens
import com.nuvio.tv.ui.dpad.widgets.TvFilterChipView
import com.nuvio.tv.ui.dpad.widgets.applyTvFont
import com.nuvio.tv.ui.dpad.widgets.dp
import com.nuvio.tv.ui.dpad.widgets.dpF
import com.nuvio.tv.ui.screens.player.PLAYBACK_SPEEDS
import com.nuvio.tv.ui.screens.player.PlayerEvent
import com.nuvio.tv.ui.screens.player.PlayerUiState
import com.nuvio.tv.ui.screens.player.StreamInfoData
import com.nuvio.tv.ui.screens.player.SubtitleSyncAction
import java.util.Locale

/**
 * Pure Android View + [DpadRecyclerView] slide-in side panel host for the Video Player.
 * Replaces Compose `StreamSourcesSidePanel`, `EpisodesSidePanel`, `ChaptersSidePanel`,
 * `AudioSelectionOverlay`, `SubtitleSelectionOverlay`, `SubtitleStyleSidePanel`,
 * `SubtitleSyncSidePanel`, `SubtitleTimingDialog`, `SubtitleTtsOverlay`, `SpeedDialog`,
 * `StreamInfoOverlay`, and `TorrentFilePickerDialog`.
 */
class NativePlayerSidePanels @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
    defStyleAttr: Int = 0
) : FrameLayout(context, attrs, defStyleAttr) {

    var onPlayerEvent: ((PlayerEvent) -> Unit)? = null
    var streamInfoProvider: (() -> StreamInfoData?)? = null

    private var themeTokens: NuvioNativeThemeTokens = NuvioNativeThemeTokens()
    private var activePanelKey: String? = null

    private val panelContainer = LinearLayout(context).apply {
        orientation = LinearLayout.VERTICAL
        setPaddingRelative(dp(24), dp(24), dp(24), dp(24))
        isFocusable = false
    }
    private val headerTitle = TextView(context).apply {
        setTextSize(TypedValue.COMPLEX_UNIT_SP, 20f)
        maxLines = 1
        ellipsize = TextUtils.TruncateAt.END
    }
    private val headerSub = TextView(context).apply {
        setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f)
        visibility = GONE
    }
    private val filterChipsRow = DpadRowRecyclerView(context).apply {
        layoutParams = LinearLayout.LayoutParams(LayoutParams.MATCH_PARENT, dp(48)).apply {
            topMargin = dp(10)
        }
        configureAlignmentAndSpacing(
            startPaddingPx = dp(2),
            endPaddingPx = dp(12),
            verticalPaddingPx = dp(2),
            itemSpacingPx = dp(8)
        )
        visibility = GONE
    }
    private val listView = DpadVerticalRecyclerView(context).apply {
        layoutParams = LinearLayout.LayoutParams(LayoutParams.MATCH_PARENT, 0, 1f).apply {
            topMargin = dp(12)
        }
        configureVerticalLayout(
            paddingTopPx = dp(4),
            paddingBottomPx = dp(24),
            itemSpacingPx = dp(8)
        )
    }

    init {
        setBackgroundColor(0x99000000.toInt())
        visibility = GONE
        isClickable = true
        descendantFocusability = ViewGroup.FOCUS_AFTER_DESCENDANTS

        panelContainer.addView(headerTitle)
        panelContainer.addView(headerSub)
        panelContainer.addView(filterChipsRow)
        panelContainer.addView(listView)

        addView(
            panelContainer,
            LayoutParams(dp(440), LayoutParams.MATCH_PARENT, Gravity.END)
        )
    }

    fun applyTheme(tokens: NuvioNativeThemeTokens) {
        themeTokens = tokens
        panelContainer.background = GradientDrawable().apply {
            shape = GradientDrawable.RECTANGLE
            setColor(tokens.modal)
            setStroke(dp(1), tokens.border)
        }
        headerTitle.setTextColor(tokens.textPrimary)
        headerTitle.applyTvFont(tokens, bold = true)
        headerSub.setTextColor(tokens.textSecondary)
        headerSub.applyTvFont(tokens)
    }

    fun isPanelVisible(): Boolean = visibility == VISIBLE

    fun dismissActivePanel(ui: PlayerUiState): Boolean {
        val ev = when {
            ui.showTorrentFilePicker -> PlayerEvent.OnDismissTorrentFilePicker
            ui.showStreamInfoOverlay -> PlayerEvent.OnDismissStreamInfo
            ui.showTtsOverlay -> PlayerEvent.OnDismissTtsOverlay
            ui.subtitleSyncPanel != null -> PlayerEvent.OnDismissSubtitleSyncPanel
            ui.showSubtitleTimingDialog -> PlayerEvent.OnDismissSubtitleTimingDialog
            ui.showSubtitleStylePanel -> PlayerEvent.OnDismissSubtitleStylePanel
            ui.showEpisodeStreams -> PlayerEvent.OnBackFromEpisodeStreams
            ui.showEpisodesPanel -> PlayerEvent.OnDismissEpisodesPanel
            ui.showSourcesPanel -> PlayerEvent.OnDismissSourcesPanel
            ui.showChaptersPanel -> PlayerEvent.OnDismissChaptersPanel
            ui.showAudioOverlay || ui.showSubtitleOverlay || ui.showSpeedDialog || ui.showDiscTitlesDialog || ui.showMoreDialog ->
                PlayerEvent.OnDismissTransientOverlay
            else -> null
        } ?: return false
        onPlayerEvent?.invoke(ev)
        return true
    }

    override fun focusSearch(focused: View?, direction: Int): View? {
        val next = super.focusSearch(focused, direction)
        return if (next != null && isDescendant(next)) next else focused
    }

    override fun dispatchKeyEvent(event: KeyEvent): Boolean {
        if (visibility != VISIBLE) return false
        return super.dispatchKeyEvent(event)
    }

    private fun isDescendant(view: View): Boolean {
        var cur = view.parent
        while (cur != null) {
            if (cur === this) return true
            cur = cur.parent
        }
        return false
    }

    fun render(ui: PlayerUiState) {
        val panelKey = when {
            ui.showTorrentFilePicker -> "torrent_picker"
            ui.showStreamInfoOverlay -> "stream_info"
            ui.showTtsOverlay -> "tts"
            ui.subtitleSyncPanel != null -> "sub_sync"
            ui.showSubtitleTimingDialog -> "sub_timing"
            ui.showSubtitleStylePanel -> "sub_style"
            ui.showSubtitleOverlay -> "subtitles"
            ui.showAudioOverlay -> "audio"
            ui.showSourcesPanel -> "sources"
            ui.showEpisodesPanel -> if (ui.showEpisodeStreams) "ep_streams" else "episodes"
            ui.showChaptersPanel -> "chapters"
            ui.showSpeedDialog -> "speed"
            ui.showDiscTitlesDialog -> "disc_titles"
            else -> null
        }

        if (panelKey == null) {
            activePanelKey = null
            visibility = GONE
            return
        }

        val switched = panelKey != activePanelKey
        activePanelKey = panelKey
        visibility = VISIBLE
        filterChipsRow.visibility = GONE
        headerSub.visibility = GONE

        val rows: List<PanelRow> = when (panelKey) {
            "subtitles" -> buildSubtitlesRows(ui)
            "sub_style" -> buildSubtitleStyleRows(ui)
            "sub_timing" -> buildSubtitleTimingRows(ui)
            "sub_sync" -> buildSubtitleSyncRows(ui)
            "audio" -> buildAudioRows(ui)
            "sources" -> buildSourcesRows(ui)
            "episodes" -> buildEpisodesRows(ui)
            "ep_streams" -> buildEpisodeStreamsRows(ui)
            "chapters" -> buildChaptersRows(ui)
            "speed" -> buildSpeedRows(ui)
            "tts" -> buildTtsRows(ui)
            "stream_info" -> buildStreamInfoRows(ui)
            "torrent_picker" -> buildTorrentPickerRows(ui)
            "disc_titles" -> buildDiscTitlesRows(ui)
            else -> emptyList()
        }

        listView.adapter = PanelAdapter(rows, themeTokens)
        if (switched && rows.isNotEmpty()) {
            listView.post {
                listView.setSelectedPosition(0)
                listView.requestFocus()
            }
        }
    }

    private fun buildSubtitlesRows(ui: PlayerUiState): List<PanelRow> {
        headerTitle.text = "Subtitles"
        return buildList {
            add(PanelRow("Subtitle Style", "Size, font, outline, vertical offset") {
                onPlayerEvent?.invoke(PlayerEvent.OnOpenSubtitleStylePanel)
            })
            add(PanelRow("Subtitle Timing / Delay", "Current offset: ${ui.subtitleDelayMs} ms") {
                onPlayerEvent?.invoke(PlayerEvent.OnShowSubtitleTimingDialog)
            })
            add(PanelRow("Disable Subtitles", selected = ui.selectedSubtitleTrackIndex < 0 && ui.selectedAddonSubtitle == null) {
                onPlayerEvent?.invoke(PlayerEvent.OnDisableSubtitles)
            })
            ui.subtitleTracks.forEach { t ->
                add(
                    PanelRow(
                        title = t.name,
                        subtitle = listOfNotNull(t.language, t.codec, if (t.isForced) "Forced" else null).joinToString(" • ").ifBlank { null },
                        selected = t.index == ui.selectedSubtitleTrackIndex && ui.selectedAddonSubtitle == null
                    ) { onPlayerEvent?.invoke(PlayerEvent.OnSelectSubtitleTrack(t.index)) }
                )
            }
            if (ui.addonSubtitles.isNotEmpty()) {
                add(PanelRow("── ADDON SUBTITLES (${ui.addonSubtitles.size}) ──", isHeader = true))
                ui.addonSubtitles.forEach { sub ->
                    val isSel = ui.selectedAddonSubtitle?.id == sub.id
                    add(
                        PanelRow(
                            title = "${sub.lang.uppercase(Locale.US)}  •  ${sub.addonName}",
                            subtitle = sub.url.substringAfterLast('/').take(48),
                            selected = isSel
                        ) { onPlayerEvent?.invoke(PlayerEvent.OnSelectAddonSubtitle(sub)) }
                    )
                }
            }
        }
    }

    private fun buildSubtitleStyleRows(ui: PlayerUiState): List<PanelRow> {
        headerTitle.text = "Subtitle Style"
        val s = ui.editableSubtitleStyle
        return listOf(
            PanelRow("Size: ${s.size}% (+10%)", "Tap to increase") {
                val next = if (s.size >= 200) 60 else (s.size + 10)
                onPlayerEvent?.invoke(PlayerEvent.OnSetSubtitleSize(next))
            },
            PanelRow("Vertical Offset: ${s.verticalOffset}% (+5%)", "Tap to shift") {
                val next = if (s.verticalOffset >= 40) 0 else (s.verticalOffset + 5)
                onPlayerEvent?.invoke(PlayerEvent.OnSetSubtitleVerticalOffset(next))
            },
            PanelRow("Bold", if (s.bold) "ON" else "OFF", selected = s.bold) {
                onPlayerEvent?.invoke(PlayerEvent.OnSetSubtitleBold(!s.bold))
            },
            PanelRow("Outline", if (s.outlineEnabled) "ON (width ${s.outlineWidth})" else "OFF", selected = s.outlineEnabled) {
                onPlayerEvent?.invoke(PlayerEvent.OnSetSubtitleOutlineEnabled(!s.outlineEnabled))
            },
            PanelRow("Shadow", if (s.shadowEnabled) "ON" else "OFF", selected = s.shadowEnabled) {
                onPlayerEvent?.invoke(PlayerEvent.OnSetSubtitleShadowEnabled(!s.shadowEnabled))
            },
            PanelRow("Background Box", if (Color.alpha(s.backgroundColor) > 0) "Semi-transparent" else "Transparent") {
                val next = if (Color.alpha(s.backgroundColor) > 0) Color.TRANSPARENT else 0x99000000.toInt()
                onPlayerEvent?.invoke(PlayerEvent.OnSetSubtitleBackgroundColor(next))
            },
            PanelRow("Reset Subtitle Defaults") {
                onPlayerEvent?.invoke(PlayerEvent.OnResetSubtitleDefaults)
            }
        )
    }

    private fun buildSubtitleTimingRows(ui: PlayerUiState): List<PanelRow> {
        headerTitle.text = "Subtitle Timing"
        headerSub.text = "Delay: ${ui.subtitleDelayMs} ms"
        headerSub.visibility = VISIBLE
        return buildList {
            add(PanelRow("-500 ms (Earlier)") { onPlayerEvent?.invoke(PlayerEvent.OnAdjustSubtitleDelay(-500)) })
            add(PanelRow("-100 ms (Earlier)") { onPlayerEvent?.invoke(PlayerEvent.OnAdjustSubtitleDelay(-100)) })
            add(PanelRow("+100 ms (Later)") { onPlayerEvent?.invoke(PlayerEvent.OnAdjustSubtitleDelay(+100)) })
            add(PanelRow("+500 ms (Later)") { onPlayerEvent?.invoke(PlayerEvent.OnAdjustSubtitleDelay(+500)) })
            add(PanelRow("Reset Delay (0 ms)") { onPlayerEvent?.invoke(PlayerEvent.OnResetSubtitleDelay()) })
            add(PanelRow("Capture Current Time for Sync") { onPlayerEvent?.invoke(PlayerEvent.OnCaptureSubtitleAutoSyncTime) })
            if (ui.subtitleAutoSyncCues.isNotEmpty()) {
                add(PanelRow("── SELECT MATCHING CUE ──", isHeader = true))
                ui.subtitleAutoSyncCues.take(40).forEach { cue ->
                    add(PanelRow(cue.text, "${cue.startTimeMs / 1000}s") {
                        onPlayerEvent?.invoke(PlayerEvent.OnApplySubtitleAutoSyncCue(cue.startTimeMs))
                    })
                }
            }
        }
    }

    private fun buildSubtitleSyncRows(ui: PlayerUiState): List<PanelRow> {
        headerTitle.text = "Auto-Sync Subtitles"
        val panel = ui.subtitleSyncPanel ?: return emptyList()
        return buildList {
            if (panel.audioSyncAvailable) {
                add(PanelRow("Force Audio Sync") { onPlayerEvent?.invoke(PlayerEvent.OnApplySubtitleSyncAction(SubtitleSyncAction.FORCE_AUDIO)) })
            }
            add(PanelRow("Use Embedded Sync") { onPlayerEvent?.invoke(PlayerEvent.OnApplySubtitleSyncAction(SubtitleSyncAction.USE_EMBEDDED)) })
            add(PanelRow("Enable Auto-Sync") { onPlayerEvent?.invoke(PlayerEvent.OnApplySubtitleSyncAction(SubtitleSyncAction.ENABLE)) })
            add(PanelRow("Disable Auto-Sync") { onPlayerEvent?.invoke(PlayerEvent.OnApplySubtitleSyncAction(SubtitleSyncAction.DISABLE)) })
        }
    }

    private fun buildAudioRows(ui: PlayerUiState): List<PanelRow> {
        headerTitle.text = "Audio"
        return buildList {
            ui.audioTracks.forEach { t ->
                val sub = listOfNotNull(
                    t.language,
                    t.codec,
                    t.channelCount?.let { "${it}ch" }
                ).joinToString(" • ").ifBlank { null }
                add(PanelRow(t.name, sub, selected = t.index == ui.selectedAudioTrackIndex) {
                    onPlayerEvent?.invoke(PlayerEvent.OnSelectAudioTrack(t.index))
                })
            }
            add(PanelRow("── AUDIO CONTROLS ──", isHeader = true))
            add(PanelRow("Audio Delay: ${ui.audioDelayMs} ms (-50 ms)") {
                onPlayerEvent?.invoke(PlayerEvent.OnSetAudioDelayMs(ui.audioDelayMs - 50))
            })
            add(PanelRow("Audio Delay: ${ui.audioDelayMs} ms (+50 ms)") {
                onPlayerEvent?.invoke(PlayerEvent.OnSetAudioDelayMs(ui.audioDelayMs + 50))
            })
            if (ui.isAudioAmplificationAvailable) {
                add(PanelRow("Audio Boost: +${ui.audioAmplificationDb} dB") {
                    val next = if (ui.audioAmplificationDb >= 12) 0 else ui.audioAmplificationDb + 3
                    onPlayerEvent?.invoke(PlayerEvent.OnSetAudioAmplificationDb(next))
                })
            }
            if (ui.isNightModeAvailable) {
                add(PanelRow("Night Mode: ${ui.nightMode.name}") {
                    val modes = NightMode.values()
                    val next = modes[(ui.nightMode.ordinal + 1) % modes.size]
                    onPlayerEvent?.invoke(PlayerEvent.OnSetNightMode(next))
                })
            }
        }
    }

    private fun buildSourcesRows(ui: PlayerUiState): List<PanelRow> {
        headerTitle.text = "Sources"
        headerSub.text = if (ui.isLoadingSourceStreams) "Loading streams…" else "${ui.sourceFilteredStreams.size} streams"
        headerSub.visibility = VISIBLE
        setupAddonChips(
            addons = ui.sourceAvailableAddons,
            selected = ui.sourceSelectedAddonFilter,
            onSelect = { onPlayerEvent?.invoke(PlayerEvent.OnSourceAddonFilterSelected(it)) }
        )
        return buildList {
            add(PanelRow("Reload Sources") { onPlayerEvent?.invoke(PlayerEvent.OnReloadSourceStreams) })
            ui.sourceFilteredStreams.forEach { s ->
                val isCurrent = s.url != null && s.url == ui.currentStreamUrl
                add(PanelRow(s.getDisplayName(), s.addonGroupName, selected = isCurrent) {
                    onPlayerEvent?.invoke(PlayerEvent.OnSourceStreamSelected(s))
                })
            }
        }
    }

    private fun buildEpisodesRows(ui: PlayerUiState): List<PanelRow> {
        headerTitle.text = "Episodes"
        if (ui.episodesAvailableSeasons.size > 1) {
            filterChipsRow.visibility = VISIBLE
            filterChipsRow.adapter = object : RecyclerView.Adapter<RecyclerView.ViewHolder>() {
                override fun getItemCount(): Int = ui.episodesAvailableSeasons.size
                override fun onCreateViewHolder(parent: ViewGroup, viewType: Int) =
                    object : RecyclerView.ViewHolder(TvFilterChipView(parent.context)) {}
                override fun onBindViewHolder(holder: RecyclerView.ViewHolder, position: Int) {
                    val season = ui.episodesAvailableSeasons[position]
                    val chip = holder.itemView as TvFilterChipView
                    chip.applyTheme(themeTokens)
                    chip.isChipSelected = season == ui.episodesSelectedSeason
                    chip.setLabel(if (season == 0) "Specials" else "Season $season")
                    chip.setOnClickListener { onPlayerEvent?.invoke(PlayerEvent.OnEpisodeSeasonSelected(season)) }
                }
            }
        }
        return ui.episodes.map { ep ->
            val isCur = ep.id == ui.currentVideoId
            PanelRow(
                title = "E${ep.episode ?: 0}  •  ${ep.title}",
                subtitle = ep.overview?.take(72),
                selected = isCur
            ) { onPlayerEvent?.invoke(PlayerEvent.OnEpisodeSelected(ep)) }
        }
    }

    private fun buildEpisodeStreamsRows(ui: PlayerUiState): List<PanelRow> {
        headerTitle.text = ui.episodeStreamsTitle ?: "Episode Sources"
        setupAddonChips(
            addons = ui.episodeAvailableAddons,
            selected = ui.episodeSelectedAddonFilter,
            onSelect = { onPlayerEvent?.invoke(PlayerEvent.OnEpisodeAddonFilterSelected(it)) }
        )
        return buildList {
            add(PanelRow("← Back to Episodes") { onPlayerEvent?.invoke(PlayerEvent.OnBackFromEpisodeStreams) })
            ui.episodeFilteredStreams.forEach { s ->
                add(PanelRow(s.getDisplayName(), s.addonGroupName) {
                    onPlayerEvent?.invoke(PlayerEvent.OnEpisodeStreamSelected(s))
                })
            }
        }
    }

    private fun buildChaptersRows(ui: PlayerUiState): List<PanelRow> {
        headerTitle.text = "Chapters"
        return ui.chapters.mapIndexed { idx, ch ->
            val sec = ch.startMs / 1000L
            val ts = String.format(Locale.US, "%02d:%02d", sec / 60L, sec % 60L)
            PanelRow(ch.title ?: "Chapter ${idx + 1}", ts) {
                onPlayerEvent?.invoke(PlayerEvent.OnSelectChapter(idx))
            }
        }
    }

    private fun buildSpeedRows(ui: PlayerUiState): List<PanelRow> {
        headerTitle.text = "Playback Speed"
        return PLAYBACK_SPEEDS.map { spd ->
            PanelRow("${spd}x", selected = spd == ui.playbackSpeed) {
                onPlayerEvent?.invoke(PlayerEvent.OnSetPlaybackSpeed(spd))
            }
        }
    }

    private fun buildTtsRows(ui: PlayerUiState): List<PanelRow> {
        headerTitle.text = "Subtitle TTS"
        val cfg = ui.ttsConfig
        return buildList {
            add(PanelRow("Enable Subtitle TTS", if (cfg.enabled) "ON" else "OFF", selected = cfg.enabled) {
                onPlayerEvent?.invoke(PlayerEvent.OnSetTtsEnabled(!cfg.enabled))
            })
            add(PanelRow("Hide Visual Subtitles", if (cfg.hideSubtitlesWhenEnabled) "ON" else "OFF", selected = cfg.hideSubtitlesWhenEnabled) {
                onPlayerEvent?.invoke(PlayerEvent.OnSetTtsHideSubtitlesWhenEnabled(!cfg.hideSubtitlesWhenEnabled))
            })
            add(PanelRow("Voice Speed: ${String.format(Locale.US, "%.2fx", cfg.baseSpeed)}") {
                val next = if (cfg.baseSpeed >= 1.8f) 0.8f else (cfg.baseSpeed + 0.15f)
                onPlayerEvent?.invoke(PlayerEvent.OnSetTtsBaseSpeed(next))
            })
            add(PanelRow("Movie Volume: ${(cfg.movieVolume * 100).toInt()}%") {
                val next = if (cfg.movieVolume >= 0.95f) 0.2f else (cfg.movieVolume + 0.2f).coerceAtMost(1f)
                onPlayerEvent?.invoke(PlayerEvent.OnSetTtsMovieVolume(next))
            })
            add(PanelRow("Voice Volume: ${(cfg.voiceVolume * 100).toInt()}%") {
                val next = if (cfg.voiceVolume >= 0.95f) 0.4f else (cfg.voiceVolume + 0.2f).coerceAtMost(1f)
                onPlayerEvent?.invoke(PlayerEvent.OnSetTtsVoiceVolume(next))
            })
            add(PanelRow("Preview Voice") {
                onPlayerEvent?.invoke(PlayerEvent.OnPreviewTtsVoice())
            })
            if (ui.ttsVoices.isNotEmpty()) {
                add(PanelRow("── VOICES ──", isHeader = true))
                ui.ttsVoices.take(25).forEach { v ->
                    add(PanelRow(v.displayName, v.localeTag, selected = v.name == cfg.voiceName) {
                        onPlayerEvent?.invoke(PlayerEvent.OnSetTtsVoiceName(v.name))
                    })
                }
            }
        }
    }

    private fun buildStreamInfoRows(ui: PlayerUiState): List<PanelRow> {
        headerTitle.text = "Stream Info"
        val info = ui.streamInfoData ?: streamInfoProvider?.invoke()
        if (info == null) return listOf(PanelRow("No stream info available"))
        return buildList {
            info.playerEngine?.let { add(PanelRow("Engine", it)) }
            info.addonName?.let { add(PanelRow("Source", it)) }
            info.filename?.let { add(PanelRow("Filename", it)) }
            info.fileSize?.let { add(PanelRow("File Size", String.format(Locale.US, "%.2f GB", it / 1_073_741_824.0))) }
            if (info.videoWidth != null && info.videoHeight != null) {
                add(PanelRow("Resolution", "${info.videoWidth}×${info.videoHeight}"))
            }
            info.videoCodec?.let { add(PanelRow("Video Codec", it)) }
            info.videoDolbyVisionInfo?.let { add(PanelRow("Dolby Vision", it)) }
            info.videoFrameRate?.let { add(PanelRow("Frame Rate", String.format(Locale.US, "%.3f fps", it))) }
            info.audioCodec?.let { add(PanelRow("Audio Codec", it)) }
            info.audioChannels?.let { add(PanelRow("Audio Channels", it)) }
            info.subtitleName?.let { add(PanelRow("Subtitle", it)) }
            add(PanelRow("Toggle Stats HUD", if (ui.showPlaybackStats) "ON" else "OFF", selected = ui.showPlaybackStats) {
                onPlayerEvent?.invoke(PlayerEvent.OnTogglePlaybackStats)
            })
        }
    }

    private fun buildTorrentPickerRows(ui: PlayerUiState): List<PanelRow> {
        headerTitle.text = ui.torrentFilePickerTitle.ifBlank { "Torrent Files" }
        return ui.torrentFilePickerFiles.map { f ->
            val sizeMb = String.format(Locale.US, "%.1f MB", f.length / 1_048_576.0)
            PanelRow(f.path.substringAfterLast('/'), sizeMb) {
                onPlayerEvent?.invoke(PlayerEvent.OnTorrentFileSelected(f.id))
            }
        }
    }

    private fun buildDiscTitlesRows(ui: PlayerUiState): List<PanelRow> {
        headerTitle.text = "Disc Titles"
        return ui.discTitles.map { t ->
            PanelRow(t.name, "${t.durationMs / 60_000L} min", selected = t.name == ui.currentDiscTitle) {
                onPlayerEvent?.invoke(PlayerEvent.OnSelectDiscTitle(t.name))
            }
        }
    }

    private fun setupAddonChips(
        addons: List<String>,
        selected: String?,
        onSelect: (String?) -> Unit
    ) {
        if (addons.isEmpty()) {
            filterChipsRow.visibility = GONE
            return
        }
        filterChipsRow.visibility = VISIBLE
        val entries = listOf(null to context.getString(R.string.stream_filter_all)) + addons.map { it to it }
        filterChipsRow.adapter = object : RecyclerView.Adapter<RecyclerView.ViewHolder>() {
            override fun getItemCount(): Int = entries.size
            override fun onCreateViewHolder(parent: ViewGroup, viewType: Int) =
                object : RecyclerView.ViewHolder(TvFilterChipView(parent.context)) {}
            override fun onBindViewHolder(holder: RecyclerView.ViewHolder, position: Int) {
                val (key, label) = entries[position]
                val chip = holder.itemView as TvFilterChipView
                chip.applyTheme(themeTokens)
                chip.isChipSelected = key == selected
                chip.setLabel(label)
                chip.setOnClickListener { onSelect(key) }
            }
        }
    }

    private data class PanelRow(
        val title: String,
        val subtitle: String? = null,
        val selected: Boolean = false,
        val isHeader: Boolean = false,
        val onClick: (() -> Unit)? = null
    )

    private class PanelAdapter(
        private val rows: List<PanelRow>,
        private val tokens: NuvioNativeThemeTokens
    ) : RecyclerView.Adapter<RecyclerView.ViewHolder>() {

        override fun getItemCount(): Int = rows.size

        override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): RecyclerView.ViewHolder {
            val ctx = parent.context
            val row = LinearLayout(ctx).apply {
                orientation = LinearLayout.VERTICAL
                setPaddingRelative(ctx.dp(14), ctx.dp(10), ctx.dp(14), ctx.dp(10))
                layoutParams = RecyclerView.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT
                )
            }
            val title = TextView(ctx).apply {
                id = android.R.id.text1
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f)
                maxLines = 2
                ellipsize = TextUtils.TruncateAt.END
            }
            val sub = TextView(ctx).apply {
                id = android.R.id.text2
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 11.5f)
                maxLines = 2
                ellipsize = TextUtils.TruncateAt.END
            }
            row.addView(title)
            row.addView(sub, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
                topMargin = ctx.dp(2)
            })
            return object : RecyclerView.ViewHolder(row) {}
        }

        override fun onBindViewHolder(holder: RecyclerView.ViewHolder, position: Int) {
            val item = rows[position]
            val row = holder.itemView as LinearLayout
            val title = row.findViewById<TextView>(android.R.id.text1)
            val sub = row.findViewById<TextView>(android.R.id.text2)

            if (item.isHeader) {
                row.isFocusable = false
                row.isFocusableInTouchMode = false
                row.background = null
                title.text = item.title
                title.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11.5f)
                title.setTextColor(tokens.textSecondary)
                title.applyTvFont(tokens, bold = true)
                sub.visibility = GONE
                row.setOnClickListener(null)
                return
            }

            row.isFocusable = true
            row.isFocusableInTouchMode = true
            title.text = if (item.selected) "✓  ${item.title}" else item.title
            title.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f)
            title.setTextColor(if (item.selected) tokens.primary else tokens.textPrimary)
            title.applyTvFont(tokens, bold = item.selected)

            if (!item.subtitle.isNullOrBlank()) {
                sub.text = item.subtitle
                sub.setTextColor(tokens.textSecondary)
                sub.applyTvFont(tokens)
                sub.visibility = VISIBLE
            } else {
                sub.visibility = GONE
            }

            fun style(focused: Boolean) {
                row.background = GradientDrawable().apply {
                    shape = GradientDrawable.RECTANGLE
                    cornerRadius = row.dpF(10f)
                    setColor(
                        when {
                            focused -> tokens.focusBackground
                            item.selected -> tokens.backgroundElevated
                            else -> tokens.backgroundCard
                        }
                    )
                    if (focused) setStroke(row.dp(2), tokens.focusRing)
                }
            }
            style(row.hasFocus())
            row.setOnFocusChangeListener { _, focused -> style(focused) }
            row.setOnClickListener { item.onClick?.invoke() }
        }
    }
}
