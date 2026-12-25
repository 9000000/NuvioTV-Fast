package com.nuvio.tv.ui.dpad.screens.settings

import android.os.Bundle
import android.util.TypedValue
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
import com.nuvio.tv.R
import com.nuvio.tv.data.simkl.SimklConnectionMode
import com.nuvio.tv.features.livetv.LiveTvRepository
import com.nuvio.tv.features.livetv.LiveTvStalkerSettings
import com.nuvio.tv.features.livetv.LiveTvUiState
import com.nuvio.tv.features.livetv.LiveTvViewModel
import com.nuvio.tv.features.livetv.LiveTvXtreamSettings
import com.nuvio.tv.ui.dpad.container.DpadVerticalRecyclerView
import com.nuvio.tv.ui.dpad.navigation.requireAppNavigator
import com.nuvio.tv.ui.dpad.theme.NativeThemeController
import com.nuvio.tv.ui.dpad.widgets.TvDialogOverlayView
import com.nuvio.tv.ui.dpad.widgets.TvQrCodeView
import com.nuvio.tv.ui.dpad.widgets.applyTvFont
import com.nuvio.tv.ui.dpad.widgets.dp
import com.nuvio.tv.ui.screens.settings.SimklSettingsUiState
import com.nuvio.tv.ui.screens.settings.SimklSettingsViewModel
import com.nuvio.tv.ui.screens.settings.TorrServerSettingsEvent
import com.nuvio.tv.ui.screens.settings.TorrServerSettingsUiState
import com.nuvio.tv.ui.screens.settings.TorrServerSettingsViewModel
import com.nuvio.tv.ui.screens.settings.TraktConnectionMode
import com.nuvio.tv.ui.screens.settings.TraktUiState
import com.nuvio.tv.ui.screens.settings.TraktViewModel
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.launch
import javax.inject.Inject

/**
 * Shared base Fragment for standalone Settings sub-screens backed by [SettingsDpadAdapter].
 */
abstract class BaseDpadSettingsListFragment : Fragment() {

    @Inject lateinit var themeController: NativeThemeController

    protected var rootLayout: LinearLayout? = null
    protected var titleView: TextView? = null
    protected var listView: DpadVerticalRecyclerView? = null
    protected var adapter: SettingsDpadAdapter? = null

    protected abstract fun screenTitle(): String

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View {
        val ctx = requireContext()
        val tokens = themeController.tokens.value

        val root = LinearLayout(ctx).apply {
            orientation = LinearLayout.VERTICAL
            layoutParams = ViewGroup.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT
            )
            setBackgroundColor(tokens.background)
            setPaddingRelative(ctx.dp(56), ctx.dp(32), ctx.dp(56), ctx.dp(24))
        }
        rootLayout = root

        val title = TextView(ctx).apply {
            text = screenTitle()
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 26f)
            setTextColor(tokens.textPrimary)
            applyTvFont(tokens, bold = true)
        }
        titleView = title
        root.addView(title, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
            bottomMargin = ctx.dp(18)
        })

        val list = DpadVerticalRecyclerView(ctx).apply {
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f)
            configureVerticalLayout(paddingTopPx = ctx.dp(4), paddingBottomPx = ctx.dp(40), itemSpacingPx = ctx.dp(8))
        }
        val dpadAdapter = SettingsDpadAdapter { themeController.tokens.value }
        list.adapter = dpadAdapter
        listView = list
        adapter = dpadAdapter
        root.addView(list)

        return root
    }

    override fun onDestroyView() {
        listView?.adapter = null
        rootLayout = null
        titleView = null
        listView = null
        adapter = null
        super.onDestroyView()
    }

    protected fun promptInput(
        title: String,
        subtitle: String? = null,
        initial: String = "",
        isPassword: Boolean = false,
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
            isPassword = isPassword,
            tokens = themeController.tokens.value,
            onConfirm = { v ->
                nav.dismissModalOverlay(dlg)
                onConfirm(v)
            },
            onDismiss = { nav.dismissModalOverlay(dlg) }
        )
        nav.showModalOverlay(dlg)
    }
}

/**
 * Pure [DpadRecyclerView] Live TV Settings (M3U playlists, Xtream, Stalker, Custom EPG, QR setup).
 */
@AndroidEntryPoint
class DpadLiveTvSettingsFragment : BaseDpadSettingsListFragment() {

    private val viewModel: LiveTvViewModel by viewModels()
    private var activeQrDialog: View? = null

    override fun screenTitle(): String = getString(R.string.settings_livetv_title)

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        viewLifecycleOwner.lifecycleScope.launch {
            viewLifecycleOwner.repeatOnLifecycle(Lifecycle.State.STARTED) {
                viewModel.uiState.collect { ui ->
                    render(ui)
                    handleQrOverlay(ui)
                }
            }
        }
    }

    override fun onDestroyView() {
        LiveTvRepository.stopQrMode()
        dismissQrDialog()
        super.onDestroyView()
    }

    private fun render(ui: LiveTvUiState) {
        val ctx = context ?: return
        val rows = buildList {
            add(SettingsRowItem.SectionHeader("h_qr", ctx.getString(R.string.livetv_manage_from_phone_title)))
            add(SettingsRowItem.Action("qr_start", ctx.getString(R.string.livetv_manage_from_phone_title), ctx.getString(R.string.livetv_manage_from_phone_subtitle)) {
                LiveTvRepository.startQrMode(ctx)
            })
            add(SettingsRowItem.SectionHeader("h_nav", ctx.getString(R.string.livetv_section_navigation)))
            add(SettingsRowItem.Toggle("nav_show", ctx.getString(R.string.livetv_nav_show_title), ctx.getString(R.string.livetv_nav_show_desc), ui.isNavigationEnabled) {
                LiveTvRepository.setNavigationEnabled(it)
            })
            add(SettingsRowItem.Toggle("recent_grp", ctx.getString(R.string.livetv_show_recent_group_title), ctx.getString(R.string.livetv_show_recent_group_desc), ui.settings.showRecentGroup) {
                viewModel.updateSettings(ui.settings.copy(showRecentGroup = it))
            })
            add(SettingsRowItem.SectionHeader("h_m3u", ctx.getString(R.string.livetv_section_playlists)))
            add(SettingsRowItem.Action("add_m3u", ctx.getString(R.string.livetv_add_playlist), ctx.getString(R.string.livetv_add_playlist_desc)) {
                promptInput(ctx.getString(R.string.livetv_playlist_url), ctx.getString(R.string.livetv_playlist_dialog_subtitle)) { url ->
                    if (url.isNotBlank()) LiveTvRepository.addPlaylistUrl(url)
                }
            })
            ui.playlists.forEach { pl ->
                add(SettingsRowItem.Toggle("pl_${pl.id}", pl.name.ifBlank { pl.source }, pl.source, pl.isEnabled) { enabled ->
                    LiveTvRepository.setPlaylistEnabled(pl.id, enabled)
                })
                add(SettingsRowItem.Action("rm_${pl.id}", "Remove ${pl.name.ifBlank { "Playlist" }}", destructive = true) {
                    LiveTvRepository.removePlaylist(pl.id)
                })
            }
            add(SettingsRowItem.SectionHeader("h_epg", ctx.getString(R.string.livetv_section_epg)))
            add(SettingsRowItem.Choice("epg_url", ctx.getString(R.string.livetv_epg_source_title), ctx.getString(R.string.livetv_epg_source_desc), ui.settings.customEpgUrl.ifBlank { "Default" }) {
                promptInput(ctx.getString(R.string.livetv_epg_url), ctx.getString(R.string.livetv_epg_dialog_subtitle), ui.settings.customEpgUrl) { url ->
                    LiveTvRepository.setCustomEpgUrl(url)
                }
            })
            add(SettingsRowItem.Action("epg_sync", ctx.getString(R.string.livetv_epg_sync_title), ctx.getString(R.string.livetv_epg_sync_desc)) {
                viewModel.refreshChannels()
                Toast.makeText(ctx, ctx.getString(R.string.livetv_epg_sync_started), Toast.LENGTH_SHORT).show()
            })
            add(SettingsRowItem.SectionHeader("h_xtream", ctx.getString(R.string.livetv_section_xtream)))
            add(SettingsRowItem.Choice("xt_url", ctx.getString(R.string.livetv_xtream_server), null, ui.xtreamSettings.serverUrl.ifBlank { "Not set" }) {
                promptInput(ctx.getString(R.string.livetv_xtream_server), initial = ui.xtreamSettings.serverUrl) { url ->
                    LiveTvRepository.saveXtreamSettings(ui.xtreamSettings.copy(serverUrl = url))
                }
            })
            add(SettingsRowItem.Choice("xt_user", ctx.getString(R.string.livetv_username), null, ui.xtreamSettings.username.ifBlank { "Not set" }) {
                promptInput(ctx.getString(R.string.livetv_username), initial = ui.xtreamSettings.username) { u ->
                    LiveTvRepository.saveXtreamSettings(ui.xtreamSettings.copy(username = u))
                }
            })
            add(SettingsRowItem.Choice("xt_pass", ctx.getString(R.string.livetv_password), null, if (ui.xtreamSettings.password.isNotBlank()) "••••••" else "Not set") {
                promptInput(ctx.getString(R.string.livetv_password), initial = ui.xtreamSettings.password, isPassword = true) { p ->
                    LiveTvRepository.saveXtreamSettings(ui.xtreamSettings.copy(password = p))
                }
            })
            add(SettingsRowItem.SectionHeader("h_stalker", ctx.getString(R.string.livetv_section_stalker)))
            add(SettingsRowItem.Choice("st_url", ctx.getString(R.string.livetv_stalker_portal), null, ui.stalkerSettings.portalUrl.ifBlank { "Not set" }) {
                promptInput(ctx.getString(R.string.livetv_stalker_portal), initial = ui.stalkerSettings.portalUrl) { url ->
                    LiveTvRepository.saveStalkerSettings(ui.stalkerSettings.copy(portalUrl = url))
                }
            })
            add(SettingsRowItem.Choice("st_mac", ctx.getString(R.string.livetv_stalker_mac), null, ui.stalkerSettings.macAddress.ifBlank { "Not set" }) {
                promptInput(ctx.getString(R.string.livetv_stalker_mac), initial = ui.stalkerSettings.macAddress) { mac ->
                    LiveTvRepository.saveStalkerSettings(ui.stalkerSettings.copy(macAddress = mac))
                }
            })
        }
        adapter?.submitList(rows)
    }

    private fun handleQrOverlay(ui: LiveTvUiState) {
        if (!ui.isQrModeActive || ui.qrCodeBitmap == null) {
            dismissQrDialog()
            return
        }
        if (activeQrDialog != null) return
        val ctx = context ?: return
        val nav = requireAppNavigator()
        val dlg = TvDialogOverlayView(ctx, themeController.tokens.value) {
            LiveTvRepository.stopQrMode()
        }.apply {
            setHeader(ctx.getString(R.string.livetv_manage_from_phone_title), ui.serverUrl ?: ctx.getString(R.string.livetv_qr_scan_instruction))
            val qrView = TvQrCodeView(ctx).apply { setQrBitmap(ui.qrCodeBitmap) }
            bodyContainer.addView(qrView)
            addAction(ctx.getString(R.string.action_close), isPrimary = true) { LiveTvRepository.stopQrMode() }
        }
        activeQrDialog = dlg
        nav.showModalOverlay(dlg)
    }

    private fun dismissQrDialog() {
        activeQrDialog?.let { runCatching { requireAppNavigator().dismissModalOverlay(it) } }
        activeQrDialog = null
    }
}

/**
 * Pure [DpadRecyclerView] TorrServer Settings screen.
 */
@AndroidEntryPoint
class DpadTorrServerSettingsFragment : BaseDpadSettingsListFragment() {

    private val viewModel: TorrServerSettingsViewModel by viewModels()

    override fun screenTitle(): String = "TorrServer Settings"

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        viewLifecycleOwner.lifecycleScope.launch {
            viewLifecycleOwner.repeatOnLifecycle(Lifecycle.State.STARTED) {
                viewModel.uiState.collect { render(it) }
            }
        }
    }

    private fun render(ui: TorrServerSettingsUiState) {
        val rows = buildList {
            add(SettingsRowItem.Toggle("ts_en", "Enable TorrServer", "Mutually exclusive with Native P2P", ui.enabled) {
                viewModel.onEvent(TorrServerSettingsEvent.ToggleEnabled(it))
            })
            add(SettingsRowItem.Toggle("ts_emb", "Use Embedded TorrServer", "Run local server on this Android TV", ui.useEmbeddedServer) {
                viewModel.onEvent(TorrServerSettingsEvent.ToggleUseEmbeddedServer(it))
            })
            add(SettingsRowItem.Choice("ts_url", "Server URL", null, ui.serverUrl) {
                promptInput("TorrServer URL", "e.g. http://192.168.1.10:8090", ui.serverUrl) { url ->
                    if (url.isNotBlank()) viewModel.onEvent(TorrServerSettingsEvent.UpdateServerUrl(url))
                }
            })
            add(SettingsRowItem.Toggle("ts_preload", "Preload Buffer", null, ui.preload) {
                viewModel.onEvent(TorrServerSettingsEvent.TogglePreload(it))
            })
            add(SettingsRowItem.Toggle("ts_save", "Save Torrents to DB", null, ui.saveToDb) {
                viewModel.onEvent(TorrServerSettingsEvent.ToggleSaveToDb(it))
            })
            add(SettingsRowItem.Action("ts_test", if (ui.isTestingServer) "Testing Connection…" else "Test Server Connection", ui.serverStatusMessage) {
                viewModel.onEvent(TorrServerSettingsEvent.TestServerConnection)
            })
        }
        adapter?.submitList(rows)
    }
}

/**
 * Pure [DpadRecyclerView] Trakt settings & OAuth device linking screen.
 */
@AndroidEntryPoint
class DpadTraktFragment : BaseDpadSettingsListFragment() {

    private val viewModel: TraktViewModel by viewModels()

    override fun screenTitle(): String = "Trakt.tv"

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        viewLifecycleOwner.lifecycleScope.launch {
            viewLifecycleOwner.repeatOnLifecycle(Lifecycle.State.STARTED) {
                viewModel.uiState.collect { render(it) }
            }
        }
    }

    private fun render(ui: TraktUiState) {
        val rows = buildList {
            when (ui.mode) {
                TraktConnectionMode.DISCONNECTED -> {
                    add(SettingsRowItem.InfoCard("tr_status", "Not Connected", ui.errorMessage ?: "Sign in to Trakt to sync watch history, lists and scrobbling."))
                    add(SettingsRowItem.Action("tr_connect", "Connect Trakt Account", "Generate activation code") {
                        viewModel.onConnectClick()
                    })
                }
                TraktConnectionMode.AWAITING_APPROVAL -> {
                    add(
                        SettingsRowItem.InfoCard(
                            id = "tr_code",
                            title = "Activation Code: ${ui.deviceUserCode.orEmpty()}",
                            body = "Visit ${ui.verificationUrl ?: "https://trakt.tv/activate"} and enter the code above.",
                            highlight = true
                        )
                    )
                    add(SettingsRowItem.Action("tr_retry", "Check Authorization Now") { viewModel.onRetryPolling() })
                    add(SettingsRowItem.Action("tr_cancel", "Cancel", destructive = true) { viewModel.onCancelDeviceFlow() })
                }
                TraktConnectionMode.CONNECTED -> {
                    add(SettingsRowItem.InfoCard("tr_conn", "Connected as ${ui.username ?: "Trakt User"}", ui.statusMessage ?: "Sync active", highlight = true))
                    add(SettingsRowItem.Action("tr_sync", "Sync Now") { viewModel.onSyncNow() })
                    add(SettingsRowItem.Toggle("tr_comments", "Show Trakt Reviews", null, ui.showMetaComments) {
                        viewModel.onShowMetaCommentsChanged(it)
                    })
                    add(SettingsRowItem.Action("tr_disc", "Disconnect Trakt", destructive = true) { viewModel.onDisconnectClick() })
                }
            }
        }
        adapter?.submitList(rows)
    }
}

/**
 * Pure [DpadRecyclerView] Simkl settings & PIN linking screen.
 */
@AndroidEntryPoint
class DpadSimklFragment : BaseDpadSettingsListFragment() {

    private val viewModel: SimklSettingsViewModel by viewModels()

    override fun screenTitle(): String = "Simkl"

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        viewLifecycleOwner.lifecycleScope.launch {
            viewLifecycleOwner.repeatOnLifecycle(Lifecycle.State.STARTED) {
                viewModel.uiState.collect { render(it) }
            }
        }
    }

    private fun render(ui: SimklSettingsUiState) {
        val rows = buildList {
            when (ui.mode) {
                SimklConnectionMode.DISCONNECTED -> {
                    add(SettingsRowItem.InfoCard("sk_status", "Not Connected", ui.errorMessage ?: "Connect Simkl to track movies, shows, and anime."))
                    add(SettingsRowItem.Action("sk_connect", "Connect Simkl Account") { viewModel.onConnect() })
                }
                SimklConnectionMode.AWAITING_APPROVAL -> {
                    add(
                        SettingsRowItem.InfoCard(
                            id = "sk_code",
                            title = "PIN Code: ${ui.userCode.orEmpty()}",
                            body = "Visit ${ui.verificationUri ?: "https://simkl.com/pin"} and enter the PIN above.",
                            highlight = true
                        )
                    )
                    add(SettingsRowItem.Action("sk_retry", "Check Authorization Now") { viewModel.onRetryPolling() })
                    add(SettingsRowItem.Action("sk_cancel", "Cancel", destructive = true) { viewModel.onCancel() })
                }
                SimklConnectionMode.CONNECTED -> {
                    add(SettingsRowItem.InfoCard("sk_conn", "Connected as ${ui.username ?: "Simkl User"}", ui.statusMessage ?: "Sync active", highlight = true))
                    add(SettingsRowItem.Action("sk_sync", "Sync Now") { viewModel.onSyncNow() })
                    add(SettingsRowItem.Action("sk_disc", "Disconnect Simkl", destructive = true) { viewModel.onDisconnect() })
                }
            }
        }
        adapter?.submitList(rows)
    }
}
