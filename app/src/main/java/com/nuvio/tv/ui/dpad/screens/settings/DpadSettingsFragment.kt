package com.nuvio.tv.ui.dpad.screens.settings

import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.os.Bundle
import android.text.TextUtils
import android.util.TypedValue
import android.view.Gravity
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import androidx.fragment.app.Fragment
import androidx.fragment.app.viewModels
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import androidx.recyclerview.widget.RecyclerView
import com.nuvio.tv.BuildConfig
import com.nuvio.tv.R
import com.nuvio.tv.core.image.PosterUpdateInterval
import com.nuvio.tv.data.local.AudioOutputChannels
import com.nuvio.tv.data.local.FrameRateMatchingMode
import com.nuvio.tv.data.local.InternalPlayerEngine
import com.nuvio.tv.data.local.MpvHardwareDecodeMode
import com.nuvio.tv.data.local.NightMode
import com.nuvio.tv.data.local.PlayerPreference
import com.nuvio.tv.data.local.PlayerSettings
import com.nuvio.tv.domain.model.AppFont
import com.nuvio.tv.domain.model.AppTheme
import com.nuvio.tv.domain.model.ExperienceMode
import com.nuvio.tv.domain.model.HomeLayout
import com.nuvio.tv.domain.model.SettingsUiStyle
import com.nuvio.tv.ui.dpad.container.DpadVerticalRecyclerView
import com.nuvio.tv.ui.dpad.navigation.NavDestination
import com.nuvio.tv.ui.dpad.navigation.requireAppNavigator
import com.nuvio.tv.ui.dpad.theme.NativeThemeController
import com.nuvio.tv.ui.dpad.theme.NuvioNativePalettes
import com.nuvio.tv.ui.dpad.theme.NuvioNativeThemeTokens
import com.nuvio.tv.ui.dpad.widgets.TvChoiceItem
import com.nuvio.tv.ui.dpad.widgets.TvChoiceListDialog
import com.nuvio.tv.ui.dpad.widgets.applyTvFont
import com.nuvio.tv.ui.dpad.widgets.dp
import com.nuvio.tv.ui.dpad.widgets.dpF
import com.nuvio.tv.ui.screens.settings.AdvancedSettingsEvent
import com.nuvio.tv.ui.screens.settings.AdvancedSettingsUiState
import com.nuvio.tv.ui.screens.settings.AdvancedSettingsViewModel
import com.nuvio.tv.ui.screens.settings.DebugSettingsEvent
import com.nuvio.tv.ui.screens.settings.DebugSettingsUiState
import com.nuvio.tv.ui.screens.settings.DebugSettingsViewModel
import com.nuvio.tv.ui.screens.settings.ExperienceModeSettingsViewModel
import com.nuvio.tv.ui.screens.settings.LayoutSettingsEvent
import com.nuvio.tv.ui.screens.settings.LayoutSettingsUiState
import com.nuvio.tv.ui.screens.settings.LayoutSettingsViewModel
import com.nuvio.tv.ui.screens.settings.PlaybackSettingsViewModel
import com.nuvio.tv.ui.screens.settings.ThemeSettingsEvent
import com.nuvio.tv.ui.screens.settings.ThemeSettingsUiState
import com.nuvio.tv.ui.screens.settings.ThemeSettingsViewModel
import com.nuvio.tv.ui.screens.settings.TmdbSettingsEvent
import com.nuvio.tv.ui.screens.settings.TmdbSettingsUiState
import com.nuvio.tv.ui.screens.settings.TmdbSettingsViewModel
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.launch
import javax.inject.Inject

/**
 * Master 2-pane pure Android View + [DpadRecyclerView] Settings screen.
 * Left rail: Category [DpadVerticalRecyclerView] (`LEFT` → Sidebar).
 * Right pane: Declarative [SettingsDpadAdapter] inside [DpadVerticalRecyclerView].
 */
@AndroidEntryPoint
class DpadSettingsFragment : Fragment() {

    enum class Category(val label: String) {
        APPEARANCE("Appearance"),
        LAYOUT("Layout"),
        PLAYBACK("Playback"),
        INTEGRATIONS("Integrations"),
        EXTENSIONS("Extensions & Live TV"),
        TRACKING("Tracking"),
        PROFILES("Profiles"),
        ACCOUNT("Account & Sync"),
        PARTY("Watch Party"),
        EXPERIENCE("Experience Mode"),
        ADVANCED("Advanced & Performance"),
        ABOUT("About"),
        DEBUG("Debug")
    }

    @Inject lateinit var themeController: NativeThemeController

    private val themeVm: ThemeSettingsViewModel by viewModels()
    private val layoutVm: LayoutSettingsViewModel by viewModels()
    private val playbackVm: PlaybackSettingsViewModel by viewModels()
    private val tmdbVm: TmdbSettingsViewModel by viewModels()
    private val advancedVm: AdvancedSettingsViewModel by viewModels()
    private val experienceVm: ExperienceModeSettingsViewModel by viewModels()
    private val debugVm: DebugSettingsViewModel by viewModels()

    private var rootLayout: LinearLayout? = null
    private var categoryList: DpadVerticalRecyclerView? = null
    private var detailHeader: TextView? = null
    private var detailList: DpadVerticalRecyclerView? = null
    private var detailAdapter: SettingsDpadAdapter? = null

    private var selectedCategory: Category = Category.APPEARANCE
    private var themeState: ThemeSettingsUiState = ThemeSettingsUiState()
    private var layoutState: LayoutSettingsUiState = LayoutSettingsUiState()
    private var playbackState: PlayerSettings = PlayerSettings()
    private var transparentLetterbox: Boolean = false
    private var p2pEnabled: Boolean = false
    private var tmdbState: TmdbSettingsUiState = TmdbSettingsUiState()
    private var advancedState: AdvancedSettingsUiState = AdvancedSettingsUiState()
    private var experienceMode: ExperienceMode = ExperienceMode.ADVANCED
    private var debugState: DebugSettingsUiState = DebugSettingsUiState()

    private val visibleCategories: List<Category>
        get() = Category.values().filter { it != Category.DEBUG || BuildConfig.DEBUG }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        arguments?.getString(ARG_INITIAL_CATEGORY)?.let { raw ->
            Category.values().firstOrNull { it.name == raw }?.let { selectedCategory = it }
        }
    }

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View {
        val ctx = requireContext()
        val tokens = themeController.tokens.value

        val root = LinearLayout(ctx).apply {
            orientation = LinearLayout.HORIZONTAL
            layoutParams = ViewGroup.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT
            )
            setBackgroundColor(tokens.background)
            setPaddingRelative(ctx.dp(40), ctx.dp(28), ctx.dp(40), ctx.dp(20))
        }
        rootLayout = root

        // Left Category Rail (28%)
        val leftCol = LinearLayout(ctx).apply {
            orientation = LinearLayout.VERTICAL
            setPaddingRelative(0, 0, ctx.dp(24), 0)
        }
        val title = TextView(ctx).apply {
            text = ctx.getString(R.string.nav_settings)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 24f)
            setTextColor(tokens.textPrimary)
            applyTvFont(tokens, bold = true)
        }
        leftCol.addView(title, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
            bottomMargin = ctx.dp(16)
        })

        val cats = DpadVerticalRecyclerView(ctx).apply {
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f)
            configureVerticalLayout(paddingTopPx = ctx.dp(4), paddingBottomPx = ctx.dp(24), itemSpacingPx = ctx.dp(6))
            onNavigateStartEdge = { requireAppNavigator().openSidebar() }
        }
        categoryList = cats
        leftCol.addView(cats)
        root.addView(leftCol, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 0.28f))

        // Right Detail Pane (72%)
        val rightCol = LinearLayout(ctx).apply {
            orientation = LinearLayout.VERTICAL
        }
        val header = TextView(ctx).apply {
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 22f)
        }
        detailHeader = header
        rightCol.addView(header, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
            bottomMargin = ctx.dp(14)
        })

        val details = DpadVerticalRecyclerView(ctx).apply {
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f)
            configureVerticalLayout(paddingTopPx = ctx.dp(4), paddingBottomPx = ctx.dp(40), itemSpacingPx = ctx.dp(8))
            onNavigateStartEdge = {
                categoryList?.requestFocus()
                true
            }
        }
        val adapter = SettingsDpadAdapter { themeController.tokens.value }
        details.adapter = adapter
        detailList = details
        detailAdapter = adapter
        rightCol.addView(details)

        root.addView(rightCol, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 0.72f))
        applyTheme(tokens)
        return root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        renderCategories()
        renderDetailPane()

        viewLifecycleOwner.lifecycleScope.launch {
            viewLifecycleOwner.repeatOnLifecycle(Lifecycle.State.STARTED) {
                launch {
                    themeController.tokens.collect {
                        applyTheme(it)
                        renderCategories()
                        renderDetailPane()
                    }
                }
                launch {
                    themeVm.uiState.collect {
                        themeState = it
                        if (selectedCategory == Category.APPEARANCE) renderDetailPane()
                    }
                }
                launch {
                    layoutVm.uiState.collect {
                        layoutState = it
                        if (selectedCategory == Category.LAYOUT) renderDetailPane()
                    }
                }
                launch {
                    playbackVm.playerSettings.collect {
                        playbackState = it
                        if (selectedCategory == Category.PLAYBACK) renderDetailPane()
                    }
                }
                launch {
                    playbackVm.transparentLetterbox.collect {
                        transparentLetterbox = it
                        if (selectedCategory == Category.PLAYBACK) renderDetailPane()
                    }
                }
                launch {
                    playbackVm.torrentSettingsFlow.collect {
                        p2pEnabled = it.p2pEnabled
                        if (selectedCategory == Category.PLAYBACK) renderDetailPane()
                    }
                }
                launch {
                    tmdbVm.uiState.collect {
                        tmdbState = it
                        if (selectedCategory == Category.INTEGRATIONS) renderDetailPane()
                    }
                }
                launch {
                    advancedVm.uiState.collect {
                        advancedState = it
                        if (selectedCategory == Category.ADVANCED) renderDetailPane()
                    }
                }
                launch {
                    experienceVm.mode.collect { mode ->
                        if (mode != null) {
                            experienceMode = mode
                            if (selectedCategory == Category.EXPERIENCE) renderDetailPane()
                        }
                    }
                }
                launch {
                    debugVm.uiState.collect {
                        debugState = it
                        if (selectedCategory == Category.DEBUG) renderDetailPane()
                    }
                }
            }
        }
    }

    override fun onDestroyView() {
        categoryList?.adapter = null
        detailList?.adapter = null
        rootLayout = null
        categoryList = null
        detailHeader = null
        detailList = null
        detailAdapter = null
        super.onDestroyView()
    }

    private fun applyTheme(tokens: NuvioNativeThemeTokens) {
        rootLayout?.setBackgroundColor(tokens.background)
        detailHeader?.setTextColor(tokens.textPrimary)
        detailHeader?.applyTvFont(tokens, bold = true)
    }

    private fun renderCategories() {
        val tokens = themeController.tokens.value
        val cats = visibleCategories
        categoryList?.adapter = object : RecyclerView.Adapter<RecyclerView.ViewHolder>() {
            override fun getItemCount(): Int = cats.size
            override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): RecyclerView.ViewHolder {
                val pCtx = parent.context
                val tv = TextView(pCtx).apply {
                    setTextSize(TypedValue.COMPLEX_UNIT_SP, 15f)
                    isFocusable = true
                    isFocusableInTouchMode = true
                    maxLines = 1
                    ellipsize = TextUtils.TruncateAt.END
                    setPaddingRelative(pCtx.dp(16), pCtx.dp(12), pCtx.dp(16), pCtx.dp(12))
                    layoutParams = RecyclerView.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT,
                        ViewGroup.LayoutParams.WRAP_CONTENT
                    )
                }
                return object : RecyclerView.ViewHolder(tv) {}
            }

            override fun onBindViewHolder(holder: RecyclerView.ViewHolder, position: Int) {
                val cat = cats[position]
                val tv = holder.itemView as TextView
                val isSel = cat == selectedCategory
                tv.text = cat.label
                tv.setTextColor(if (isSel) tokens.primary else tokens.textPrimary)
                tv.applyTvFont(tokens, bold = isSel)

                fun style(focused: Boolean) {
                    tv.background = GradientDrawable().apply {
                        shape = GradientDrawable.RECTANGLE
                        cornerRadius = tv.dpF(10f)
                        setColor(
                            when {
                                focused -> tokens.focusBackground
                                isSel -> tokens.backgroundElevated
                                else -> Color.TRANSPARENT
                            }
                        )
                        if (focused) setStroke(tv.dp(2), tokens.focusRing)
                    }
                }
                style(tv.hasFocus())
                tv.setOnFocusChangeListener { _, focused ->
                    style(focused)
                    if (focused && selectedCategory != cat) {
                        selectedCategory = cat
                        renderDetailPane()
                    }
                }
                tv.setOnClickListener {
                    selectedCategory = cat
                    renderDetailPane()
                    detailList?.requestFocus()
                }
            }
        }
    }

    private fun renderDetailPane() {
        detailHeader?.text = selectedCategory.label
        val rows = when (selectedCategory) {
            Category.APPEARANCE -> buildAppearanceRows()
            Category.LAYOUT -> buildLayoutRows()
            Category.PLAYBACK -> buildPlaybackRows()
            Category.INTEGRATIONS -> buildIntegrationsRows()
            Category.EXTENSIONS -> buildExtensionsRows()
            Category.TRACKING -> buildTrackingRows()
            Category.PROFILES -> buildProfilesRows()
            Category.ACCOUNT -> buildAccountRows()
            Category.PARTY -> buildPartyRows()
            Category.EXPERIENCE -> buildExperienceRows()
            Category.ADVANCED -> buildAdvancedRows()
            Category.ABOUT -> buildAboutRows()
            Category.DEBUG -> buildDebugRows()
        }
        detailAdapter?.submitList(rows)
    }

    private fun buildAppearanceRows(): List<SettingsRowItem> {
        val swatches = themeState.availableThemes.map { t ->
            val pal = NuvioNativePalettes.forTheme(t, themeState.customThemeColors)
            SettingsRowItem.ColorSwatchRow.Swatch(
                key = t.name,
                label = t.name.lowercase().replaceFirstChar { it.uppercase() },
                colorArgb = pal.secondary,
                selected = t == themeState.selectedTheme
            )
        }
        return listOf(
            SettingsRowItem.SectionHeader("hdr_theme", "Theme & Palette"),
            SettingsRowItem.ColorSwatchRow("theme_swatches", "Accent Theme", swatches) { key ->
                AppTheme.values().firstOrNull { it.name == key }?.let {
                    themeVm.onEvent(ThemeSettingsEvent.SelectTheme(it))
                }
            },
            SettingsRowItem.Choice("font", "App Font", "Typography across all TV screens", themeState.selectedFont.name) {
                showEnumPicker("App Font", themeState.availableFonts, themeState.selectedFont) { f ->
                    themeVm.onEvent(ThemeSettingsEvent.SelectFont(f))
                }
            },
            SettingsRowItem.Toggle("amoled", "AMOLED Black Background", "Pure #000000 backdrop for OLED TVs", themeState.amoledMode) {
                themeVm.onEvent(ThemeSettingsEvent.ToggleAmoledMode(it))
            },
            SettingsRowItem.Toggle("amoled_surf", "AMOLED Surfaces", "Darker cards and modal panels", themeState.amoledSurfacesMode) {
                themeVm.onEvent(ThemeSettingsEvent.ToggleAmoledSurfacesMode(it))
            },
            SettingsRowItem.Choice("settings_style", "Settings Style", null, themeState.settingsUiStyle.name) {
                showEnumPicker("Settings Style", themeState.availableSettingsUiStyles, themeState.settingsUiStyle) { st ->
                    themeVm.onEvent(ThemeSettingsEvent.SelectSettingsUiStyle(st))
                }
            }
        )
    }

    private fun buildLayoutRows(): List<SettingsRowItem> = listOf(
        SettingsRowItem.SectionHeader("hdr_home_layout", "Home Layout"),
        SettingsRowItem.Choice("home_layout", "Home Screen Layout", "Switch between Modern, Classic, and Grid", layoutState.selectedLayout.name) {
            showEnumPicker("Home Layout", HomeLayout.values().toList(), layoutState.selectedLayout) {
                layoutVm.onEvent(LayoutSettingsEvent.SelectLayout(it))
            }
        },
        SettingsRowItem.Toggle("modern_sidebar", "Modern Sidebar", "Floating sidebar overlay", layoutState.modernSidebarEnabled) {
            layoutVm.onEvent(LayoutSettingsEvent.SetModernSidebarEnabled(it))
        },
        SettingsRowItem.Toggle("sidebar_blur", "Sidebar Blur Effect", "Frosted glass backdrop behind sidebar", layoutState.modernSidebarBlurEnabled) {
            layoutVm.onEvent(LayoutSettingsEvent.SetModernSidebarBlurEnabled(it))
        },
        SettingsRowItem.Toggle("landscape_posters", "Landscape Posters", "Use 16:9 backdrop cards on Home", layoutState.modernLandscapePostersEnabled) {
            layoutVm.onEvent(LayoutSettingsEvent.SetModernLandscapePostersEnabled(it))
        },
        SettingsRowItem.Toggle("hero_enabled", "Hero Section", "Show hero banner on Home", layoutState.heroSectionEnabled) {
            layoutVm.onEvent(LayoutSettingsEvent.SetHeroSectionEnabled(it))
        },
        SettingsRowItem.Toggle("poster_labels", "Show Poster Labels", "Display title under poster cards", layoutState.posterLabelsEnabled) {
            layoutVm.onEvent(LayoutSettingsEvent.SetPosterLabelsEnabled(it))
        },
        SettingsRowItem.Toggle("catalog_addon", "Show Addon Name on Rows", null, layoutState.catalogAddonNameEnabled) {
            layoutVm.onEvent(LayoutSettingsEvent.SetCatalogAddonNameEnabled(it))
        },
        SettingsRowItem.Toggle("blur_unwatched", "Blur Unwatched Episodes", "Hide spoilers in episode thumbnails", layoutState.blurUnwatchedEpisodes) {
            layoutVm.onEvent(LayoutSettingsEvent.SetBlurUnwatchedEpisodes(it))
        },
        SettingsRowItem.Toggle("hide_calendar", "Hide Calendar Tab", null, layoutState.hideCalendar) {
            layoutVm.onEvent(LayoutSettingsEvent.SetHideCalendar(it))
        },
        SettingsRowItem.SectionHeader("hdr_catalogs", "Catalogs & Collections"),
        SettingsRowItem.Action("catalog_order", "Catalog Order", "Reorder or toggle Home screen rows") {
            requireAppNavigator().navigate(NavDestination.CatalogOrder)
        },
        SettingsRowItem.Action("collections", "Manage Collections", "Create and organize custom folders") {
            requireAppNavigator().navigate(NavDestination.Collections)
        }
    )

    private fun buildPlaybackRows(): List<SettingsRowItem> = listOf(
        SettingsRowItem.SectionHeader("hdr_engine", "Player Engine"),
        SettingsRowItem.Choice("player_pref", "Player Mode", "Internal, External, or Ask Every Time", playbackState.playerPreference.name) {
            showEnumPicker("Player Mode", PlayerPreference.values().toList(), playbackState.playerPreference) { pref ->
                viewLifecycleOwner.lifecycleScope.launch { playbackVm.setPlayerPreference(pref) }
            }
        },
        SettingsRowItem.Choice("internal_engine", "Internal Player Engine", "ExoPlayer (Media3) or MPV", playbackState.internalPlayerEngine.name) {
            showEnumPicker("Internal Engine", InternalPlayerEngine.values().toList(), playbackState.internalPlayerEngine) { eng ->
                viewLifecycleOwner.lifecycleScope.launch { playbackVm.setInternalPlayerEngine(eng) }
            }
        },
        SettingsRowItem.Toggle("auto_switch_engine", "Auto-Switch Engine on Error", "Fallback between ExoPlayer and MPV", playbackState.autoSwitchInternalPlayerOnError) {
            viewLifecycleOwner.lifecycleScope.launch { playbackVm.setAutoSwitchInternalPlayerOnError(it) }
        },
        SettingsRowItem.Choice("mpv_hw", "MPV Hardware Decode", null, playbackState.mpvHardwareDecodeMode.name) {
            showEnumPicker("MPV Hardware Decode", MpvHardwareDecodeMode.values().toList(), playbackState.mpvHardwareDecodeMode) { m ->
                viewLifecycleOwner.lifecycleScope.launch { playbackVm.setMpvHardwareDecodeMode(m) }
            }
        },
        SettingsRowItem.SectionHeader("hdr_display", "Display & Audio"),
        SettingsRowItem.Choice("afr_mode", "Frame Rate Matching (AFR)", null, playbackState.frameRateMatchingMode.name) {
            showEnumPicker("Frame Rate Matching", FrameRateMatchingMode.values().toList(), playbackState.frameRateMatchingMode) { m ->
                viewLifecycleOwner.lifecycleScope.launch { playbackVm.setFrameRateMatchingMode(m) }
            }
        },
        SettingsRowItem.Toggle("tunneling", "Tunneled Playback", "Hardware AV sync on supported TVs", playbackState.tunnelingEnabled) {
            viewLifecycleOwner.lifecycleScope.launch { playbackVm.setTunnelingEnabled(it) }
        },
        SettingsRowItem.Choice("audio_ch", "Audio Output Channels", null, playbackState.audioOutputChannels.name) {
            showEnumPicker("Audio Channels", AudioOutputChannels.values().toList(), playbackState.audioOutputChannels) { ch ->
                viewLifecycleOwner.lifecycleScope.launch { playbackVm.setAudioOutputChannels(ch) }
            }
        },
        SettingsRowItem.Choice("night_mode", "Night Mode (DRC)", null, playbackState.nightMode.name) {
            showEnumPicker("Night Mode", NightMode.values().toList(), playbackState.nightMode) { nm ->
                viewLifecycleOwner.lifecycleScope.launch { playbackVm.setNightMode(nm) }
            }
        },
        SettingsRowItem.SectionHeader("hdr_overlays", "Player Overlays"),
        SettingsRowItem.Toggle("loading_ov", "Loading Overlay", null, playbackState.loadingOverlayEnabled) {
            viewLifecycleOwner.lifecycleScope.launch { playbackVm.setLoadingOverlayEnabled(it) }
        },
        SettingsRowItem.Toggle("pause_ov", "Pause Metadata Overlay", null, playbackState.pauseOverlayEnabled) {
            viewLifecycleOwner.lifecycleScope.launch { playbackVm.setPauseOverlayEnabled(it) }
        },
        SettingsRowItem.Toggle("osd_clock", "OSD Clock", null, playbackState.osdClockEnabled) {
            viewLifecycleOwner.lifecycleScope.launch { playbackVm.setOsdClockEnabled(it) }
        },
        SettingsRowItem.Toggle("trans_letterbox", "Transparent Letterbox", null, transparentLetterbox) {
            viewLifecycleOwner.lifecycleScope.launch { playbackVm.setTransparentLetterbox(it) }
        },
        SettingsRowItem.Toggle("skip_intro", "Skip Intro / Outro", null, playbackState.skipIntroEnabled) {
            viewLifecycleOwner.lifecycleScope.launch { playbackVm.setSkipIntroEnabled(it) }
        },
        SettingsRowItem.Toggle("chapters", "Show Chapters", null, playbackState.exoChaptersEnabled) {
            viewLifecycleOwner.lifecycleScope.launch { playbackVm.setExoChaptersEnabled(it) }
        },
        SettingsRowItem.SectionHeader("hdr_torrent", "Native P2P Torrent"),
        SettingsRowItem.Toggle("p2p_enabled", "Enable Native P2P Streaming", "Mutually exclusive with TorrServer", p2pEnabled) {
            playbackVm.setP2pEnabled(it)
        },
        SettingsRowItem.Action("clear_torrent_cache", "Clear Torrent Cache", "Free local storage used by P2P streams") {
            viewLifecycleOwner.lifecycleScope.launch {
                playbackVm.clearTorrentCache()
                Toast.makeText(requireContext(), "Torrent cache cleared", Toast.LENGTH_SHORT).show()
            }
        }
    )

    private fun buildIntegrationsRows(): List<SettingsRowItem> = listOf(
        SettingsRowItem.SectionHeader("hdr_tmdb", "TMDB Metadata Enrichment"),
        SettingsRowItem.Toggle("tmdb_en", "Enable TMDB Enrichment", "Enhance artwork, cast, ratings & trailers", tmdbState.enabled) {
            tmdbVm.onEvent(TmdbSettingsEvent.ToggleEnabled(it))
        },
        SettingsRowItem.Toggle("tmdb_home", "Enrich Modern Home", null, tmdbState.modernHomeEnabled) {
            tmdbVm.onEvent(TmdbSettingsEvent.ToggleModernHomeEnabled(it))
        },
        SettingsRowItem.Toggle("tmdb_cw", "Enrich Continue Watching", null, tmdbState.enrichContinueWatching) {
            tmdbVm.onEvent(TmdbSettingsEvent.ToggleEnrichContinueWatching(it))
        },
        SettingsRowItem.Toggle("tmdb_art", "Use TMDB Artwork", null, tmdbState.useArtwork) {
            tmdbVm.onEvent(TmdbSettingsEvent.ToggleArtwork(it))
        },
        SettingsRowItem.Toggle("tmdb_credits", "Use TMDB Cast & Crew", null, tmdbState.useCredits) {
            tmdbVm.onEvent(TmdbSettingsEvent.ToggleCredits(it))
        },
        SettingsRowItem.Toggle("tmdb_mlt", "More Like This", null, tmdbState.useMoreLikeThis) {
            tmdbVm.onEvent(TmdbSettingsEvent.ToggleMoreLikeThis(it))
        },
        SettingsRowItem.Choice("tmdb_lang", "TMDB Language", "ISO language code (e.g. en, vi)", tmdbState.language) {
            showTextInput("TMDB Language", "Enter ISO-639-1 code (e.g. en, vi, ja)", tmdbState.language) { lang ->
                if (lang.isNotBlank()) tmdbVm.onEvent(TmdbSettingsEvent.SetLanguage(lang))
            }
        }
    )

    private fun buildExtensionsRows(): List<SettingsRowItem> = buildList {
        add(SettingsRowItem.SectionHeader("hdr_ext", "Addons & Extensions"))
        add(SettingsRowItem.Action("addons", "Manage Addons", "Install, configure, or reorder Stremio addons") {
            requireAppNavigator().navigate(NavDestination.AddonManager)
        })
        if (BuildConfig.FLAVOR == "full") {
            add(SettingsRowItem.Action("plugins", "Local JS Plugins", "Manage scraper plugins") {
                requireAppNavigator().navigate(NavDestination.Plugins)
            })
        }
        add(SettingsRowItem.Action("livetv_cfg", "Live TV (IPTV / EPG)", "M3U playlists, Xtream Codes, Stalker Portal") {
            requireAppNavigator().navigate(NavDestination.LiveTvSettings)
        })
        add(SettingsRowItem.Action("torrserver_cfg", "TorrServer", "Configure remote or embedded TorrServer") {
            requireAppNavigator().navigate(NavDestination.TorrServerSettings)
        })
    }

    private fun buildTrackingRows(): List<SettingsRowItem> = listOf(
        SettingsRowItem.SectionHeader("hdr_track", "Watch History & Scrobbling"),
        SettingsRowItem.Action("trakt", "Trakt.tv", "Connect Trakt account, sync library & scrobble") {
            requireAppNavigator().navigate(NavDestination.Trakt)
        },
        SettingsRowItem.Action("simkl", "Simkl", "Connect Simkl account, sync watchlist & anime") {
            requireAppNavigator().navigate(NavDestination.Simkl)
        }
    )

    private fun buildProfilesRows(): List<SettingsRowItem> = listOf(
        SettingsRowItem.SectionHeader("hdr_prof", "Profiles"),
        SettingsRowItem.Action("switch_prof", "Switch / Manage Profiles", "Change active profile or edit avatars") {
            requireAppNavigator().switchProfile()
        }
    )

    private fun buildAccountRows(): List<SettingsRowItem> = listOf(
        SettingsRowItem.SectionHeader("hdr_acc", "Nuvio Account & Sync"),
        SettingsRowItem.Action("account", "Account Overview", "Sign in, manage sync and linked devices") {
            requireAppNavigator().navigate(NavDestination.Account)
        },
        SettingsRowItem.Action("qr_login", "Sign In with QR Code", "Scan from phone to sign in instantly") {
            requireAppNavigator().navigate(NavDestination.AuthQrSignIn)
        },
        SettingsRowItem.Action("sync_code", "Generate Sync Code", "Create a sync code for another device") {
            requireAppNavigator().navigate(NavDestination.SyncCodeGenerate)
        },
        SettingsRowItem.Action("sync_code_claim", "Claim Sync Code", "Link this TV using a code from another device") {
            requireAppNavigator().navigate(NavDestination.SyncCodeClaim)
        }
    )

    private fun buildPartyRows(): List<SettingsRowItem> = listOf(
        SettingsRowItem.SectionHeader("hdr_party", "Watch Party"),
        SettingsRowItem.Action("open_party", "Open Watch Party", "Host or join synchronized playback sessions") {
            requireAppNavigator().navigate(NavDestination.WatchParty())
        }
    )

    private fun buildExperienceRows(): List<SettingsRowItem> = listOf(
        SettingsRowItem.SectionHeader("hdr_exp", "Experience Mode"),
        SettingsRowItem.Choice("exp_mode", "Active Mode", "Essential (simplified) vs Advanced (full power)", experienceMode.name) {
            showEnumPicker("Experience Mode", ExperienceMode.values().toList(), experienceMode) { m ->
                experienceVm.setMode(m)
            }
        },
        SettingsRowItem.Action("exp_wizard", "Open Experience Setup", "Re-run the mode onboarding screen") {
            requireAppNavigator().navigate(NavDestination.ExperienceModeSelection)
        }
    )

    private fun buildAdvancedRows(): List<SettingsRowItem> = listOf(
        SettingsRowItem.SectionHeader("hdr_perf", "TV Performance & Memory"),
        SettingsRowItem.Toggle("rgb565", "RGB_565 Posters", "Halves bitmap RAM on 2 GB Android TV boxes", advancedState.rgb565Enabled) {
            advancedVm.onEvent(AdvancedSettingsEvent.SetRgb565Enabled(it))
        },
        SettingsRowItem.Toggle("hw_bitmaps", "Hardware Bitmaps", "Use GPU-backed bitmaps (disable on legacy Mali GPUs)", advancedState.hardwareBitmapsEnabled) {
            advancedVm.onEvent(AdvancedSettingsEvent.SetHardwareBitmapsEnabled(it))
        },
        SettingsRowItem.Choice("poster_interval", "Poster Update Interval", null, advancedState.posterUpdateInterval.name) {
            showEnumPicker("Poster Update Interval", PosterUpdateInterval.values().toList(), advancedState.posterUpdateInterval) { iv ->
                advancedVm.onEvent(AdvancedSettingsEvent.SetPosterUpdateInterval(iv))
            }
        },
        SettingsRowItem.Toggle("fast_h_nav", "Fast Horizontal Navigation", "Reduce key-repeat latency on rows", advancedState.fastHorizontalNavigationEnabled) {
            advancedVm.onEvent(AdvancedSettingsEvent.SetFastHorizontalNavigationEnabled(it))
        },
        SettingsRowItem.Toggle("stats_hud", "Player Stats HUD", "Show real-time decoder/FPS stats during playback", advancedState.playerStatsHudEnabled) {
            advancedVm.onEvent(AdvancedSettingsEvent.SetPlayerStatsHudEnabled(it))
        },
        SettingsRowItem.Toggle("sentry", "Crash Reporting (Sentry)", "Send anonymized crash diagnostics", advancedState.sentryEnabled) {
            advancedVm.onEvent(AdvancedSettingsEvent.SetSentryEnabled(it))
        }
    )

    private fun buildAboutRows(): List<SettingsRowItem> = listOf(
        SettingsRowItem.SectionHeader("hdr_about", "Application"),
        SettingsRowItem.InfoCard(
            id = "about_info",
            title = "NuvioTV Fast — Native DpadRecyclerView UI",
            body = "Version ${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE})\n100% Pure Android View + DpadRecyclerView Architecture",
            highlight = true
        )
    )

    private fun buildDebugRows(): List<SettingsRowItem> = listOf(
        SettingsRowItem.SectionHeader("hdr_debug", "Developer Tools"),
        SettingsRowItem.Toggle("dbg_buf", "ExoPlayer Buffer Logs", null, debugState.bufferLogsEnabled) {
            debugVm.onEvent(DebugSettingsEvent.ToggleBufferLogs(it))
        },
        SettingsRowItem.Toggle("dbg_acc", "Account Tab Enabled", null, debugState.accountTabEnabled) {
            debugVm.onEvent(DebugSettingsEvent.ToggleAccountTab(it))
        },
        SettingsRowItem.Action("dbg_gen_lib", "Generate 25 Test Library Items", debugState.generateLibraryResult) {
            debugVm.onEvent(DebugSettingsEvent.GenerateLibraryItems(25))
        }
    )

    private fun <T : Enum<T>> showEnumPicker(
        title: String,
        options: List<T>,
        current: T,
        onSelected: (T) -> Unit
    ) {
        val ctx = context ?: return
        val nav = requireAppNavigator()
        val items = options.map { opt ->
            TvChoiceItem(
                id = opt.name,
                title = opt.name.replace('_', ' ').lowercase().replaceFirstChar { it.uppercase() },
                selected = opt == current
            )
        }
        lateinit var dlg: View
        dlg = TvChoiceListDialog.buildView(
            context = ctx,
            title = title,
            items = items,
            tokens = themeController.tokens.value,
            onSelect = { chosen ->
                nav.dismissModalOverlay(dlg)
                options.firstOrNull { it.name == chosen.id }?.let(onSelected)
            },
            onDismiss = { nav.dismissModalOverlay(dlg) }
        )
        nav.showModalOverlay(dlg)
    }

    private fun showTextInput(
        title: String,
        subtitle: String?,
        initial: String,
        onConfirm: (String) -> Unit
    ) {
        val ctx = context ?: return
        val nav = requireAppNavigator()
        lateinit var dlg: View
        dlg = TvTextInputDialog.buildView(
            context = ctx,
            title = title,
            subtitle = subtitle,
            initialValue = initial,
            tokens = themeController.tokens.value,
            onConfirm = { value ->
                nav.dismissModalOverlay(dlg)
                onConfirm(value)
            },
            onDismiss = { nav.dismissModalOverlay(dlg) }
        )
        nav.showModalOverlay(dlg)
    }

    companion object {
        const val ARG_INITIAL_CATEGORY = "initial_category"

        fun newInstance(category: Category): DpadSettingsFragment = DpadSettingsFragment().apply {
            arguments = Bundle().apply { putString(ARG_INITIAL_CATEGORY, category.name) }
        }
    }
}
