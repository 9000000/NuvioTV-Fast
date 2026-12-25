package com.nuvio.tv.ui.dpad.screens.addon

import android.os.Bundle
import android.view.View
import android.widget.Toast
import androidx.fragment.app.viewModels
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import com.nuvio.tv.R
import com.nuvio.tv.ui.dpad.navigation.NavDestination
import com.nuvio.tv.ui.dpad.navigation.requireAppNavigator
import com.nuvio.tv.ui.dpad.screens.settings.BaseDpadSettingsListFragment
import com.nuvio.tv.ui.dpad.screens.settings.SettingsRowItem
import com.nuvio.tv.ui.dpad.widgets.TvDialogOverlayView
import com.nuvio.tv.ui.dpad.widgets.TvQrCodeView
import com.nuvio.tv.ui.screens.addon.AddonManagerUiState
import com.nuvio.tv.ui.screens.addon.AddonManagerViewModel
import com.nuvio.tv.ui.screens.addon.CatalogOrderUiState
import com.nuvio.tv.ui.screens.addon.CatalogOrderViewModel
import com.nuvio.tv.ui.screens.collection.CollectionManagementUiState
import com.nuvio.tv.ui.screens.collection.CollectionManagementViewModel
import com.nuvio.tv.ui.screens.party.PartyViewModel
import com.nuvio.tv.ui.screens.plugin.PluginUiEvent
import com.nuvio.tv.ui.screens.plugin.PluginUiState
import com.nuvio.tv.ui.screens.plugin.PluginViewModel
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.launch

/**
 * Pure [DpadRecyclerView] Stremio Addon Manager (Install URL, Enable/Disable, Remove, QR Config).
 */
@AndroidEntryPoint
class DpadAddonManagerFragment : BaseDpadSettingsListFragment() {

    private val viewModel: AddonManagerViewModel by viewModels()
    private var activeQrDialog: View? = null

    override fun screenTitle(): String = "Manage Addons"

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        viewLifecycleOwner.lifecycleScope.launch {
            viewLifecycleOwner.repeatOnLifecycle(Lifecycle.State.STARTED) {
                viewModel.uiState.collect { ui ->
                    render(ui)
                    handleQr(ui)
                }
            }
        }
    }

    override fun onDestroyView() {
        viewModel.stopQrMode()
        dismissQr()
        super.onDestroyView()
    }

    private fun render(ui: AddonManagerUiState) {
        val rows = buildList {
            ui.error?.let { add(SettingsRowItem.InfoCard("err", "Error", it, highlight = true)) }
            if (!viewModel.isReadOnly) {
                add(SettingsRowItem.SectionHeader("h_actions", "Add & Configure"))
                add(SettingsRowItem.Action("install_url", "Install Addon by URL", "Paste a Stremio manifest.json URL") {
                    promptInput("Addon Manifest URL", "https://.../manifest.json") { url ->
                        if (url.isNotBlank()) {
                            viewModel.onInstallUrlChange(url)
                            viewModel.installAddon()
                        }
                    }
                })
                add(SettingsRowItem.Action("qr_mgr", "Manage from Phone (QR)", "Open web dashboard on your phone") {
                    viewModel.startQrMode()
                })
                add(SettingsRowItem.Action("sync_now", "Sync Addons Now") {
                    viewModel.requestAddonSyncNow()
                })
            }
            add(SettingsRowItem.SectionHeader("h_list", "Installed Addons (${ui.installedAddons.size})"))
            ui.installedAddons.forEach { addon ->
                add(SettingsRowItem.Toggle("ad_${addon.id}", addon.displayName, addon.baseUrl, addon.enabled) { en ->
                    viewModel.setAddonEnabled(addon.baseUrl, en)
                })
                if (!viewModel.isReadOnly) {
                    add(SettingsRowItem.Action("rm_${addon.id}", "Remove ${addon.displayName}", destructive = true) {
                        viewModel.removeAddon(addon.baseUrl)
                    })
                }
            }
        }
        adapter?.submitList(rows)
    }

    private fun handleQr(ui: AddonManagerUiState) {
        if (!ui.isQrModeActive || ui.qrCodeBitmap == null) {
            dismissQr()
            return
        }
        if (activeQrDialog != null) return
        val ctx = context ?: return
        val nav = requireAppNavigator()
        val dlg = TvDialogOverlayView(ctx, themeController.tokens.value) { viewModel.stopQrMode() }.apply {
            setHeader("Manage Addons from Phone", ui.serverUrl)
            bodyContainer.addView(TvQrCodeView(ctx).apply { setQrBitmap(ui.qrCodeBitmap) })
            addAction(ctx.getString(R.string.action_close), isPrimary = true) { viewModel.stopQrMode() }
        }
        activeQrDialog = dlg
        nav.showModalOverlay(dlg)
    }

    private fun dismissQr() {
        activeQrDialog?.let { runCatching { requireAppNavigator().dismissModalOverlay(it) } }
        activeQrDialog = null
    }
}

/**
 * Pure [DpadRecyclerView] Catalog Order Manager (Toggle visibility + Move Up/Down).
 */
@AndroidEntryPoint
class DpadCatalogOrderFragment : BaseDpadSettingsListFragment() {

    private val viewModel: CatalogOrderViewModel by viewModels()

    override fun screenTitle(): String = "Catalog Order"

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        viewLifecycleOwner.lifecycleScope.launch {
            viewLifecycleOwner.repeatOnLifecycle(Lifecycle.State.STARTED) {
                viewModel.uiState.collect { render(it) }
            }
        }
    }

    private fun render(ui: CatalogOrderUiState) {
        val rows = buildList {
            add(SettingsRowItem.SectionHeader("h_cat", "Home Catalog Rows (${ui.items.size})"))
            ui.items.forEach { item ->
                add(
                    SettingsRowItem.Toggle(
                        id = "cat_${item.key}",
                        title = item.catalogName,
                        subtitle = "${item.addonName}  •  ${item.typeLabel}",
                        checked = !item.isDisabled
                    ) {
                        viewModel.toggleCatalogEnabled(item.disableKey)
                    }
                )
                if (item.canMoveUp) {
                    add(SettingsRowItem.Action("up_${item.key}", "↑ Move '${item.catalogName}' Up") {
                        viewModel.enterMoveMode(item.key)
                        viewModel.moveDuringDrag(item.key, -1)
                        viewModel.confirmMove()
                    })
                }
            }
        }
        adapter?.submitList(rows)
    }
}

/**
 * Pure [DpadRecyclerView] Local JS Plugins Manager (`full` flavor).
 */
@AndroidEntryPoint
class DpadPluginFragment : BaseDpadSettingsListFragment() {

    private val viewModel: PluginViewModel by viewModels()
    private var activeQrDialog: View? = null

    override fun screenTitle(): String = "Local Plugins"

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        viewLifecycleOwner.lifecycleScope.launch {
            viewLifecycleOwner.repeatOnLifecycle(Lifecycle.State.STARTED) {
                viewModel.uiState.collect { ui ->
                    render(ui)
                    handleQr(ui)
                }
            }
        }
    }

    override fun onDestroyView() {
        viewModel.onEvent(PluginUiEvent.StopQrMode)
        dismissQr()
        super.onDestroyView()
    }

    private fun render(ui: PluginUiState) {
        val rows = buildList {
            ui.errorMessage?.let { add(SettingsRowItem.InfoCard("err", "Error", it, highlight = true)) }
            add(SettingsRowItem.Toggle("plg_en", "Enable Local Plugins", null, ui.pluginsEnabled) {
                viewModel.onEvent(PluginUiEvent.SetPluginsEnabled(it))
            })
            if (!viewModel.isReadOnly) {
                add(SettingsRowItem.Action("add_repo", "Add Repository URL") {
                    promptInput("Plugin Repository URL") { url ->
                        if (url.isNotBlank()) viewModel.onEvent(PluginUiEvent.AddRepository(url))
                    }
                })
                add(SettingsRowItem.Action("qr_repo", "Manage from Phone (QR)") {
                    viewModel.onEvent(PluginUiEvent.StartQrMode)
                })
            }
            add(SettingsRowItem.SectionHeader("h_repos", "Repositories (${ui.repositories.size})"))
            ui.repositories.forEach { repo ->
                add(SettingsRowItem.Action("ref_${repo.id}", "Refresh: ${repo.name}", repo.url) {
                    viewModel.onEvent(PluginUiEvent.RefreshRepository(repo.id))
                })
                if (!viewModel.isReadOnly) {
                    add(SettingsRowItem.Action("del_${repo.id}", "Remove ${repo.name}", destructive = true) {
                        viewModel.onEvent(PluginUiEvent.RemoveRepository(repo.id))
                    })
                }
            }
            add(SettingsRowItem.SectionHeader("h_scr", "Scrapers (${ui.scrapers.size})"))
            ui.scrapers.forEach { s ->
                add(SettingsRowItem.Toggle("scr_${s.id}", s.name, s.description, s.enabled) { en ->
                    viewModel.onEvent(PluginUiEvent.ToggleScraper(s.id, en))
                })
            }
        }
        adapter?.submitList(rows)
    }

    private fun handleQr(ui: PluginUiState) {
        if (!ui.isQrModeActive || ui.qrCodeBitmap == null) {
            dismissQr()
            return
        }
        if (activeQrDialog != null) return
        val ctx = context ?: return
        val nav = requireAppNavigator()
        val dlg = TvDialogOverlayView(ctx, themeController.tokens.value) {
            viewModel.onEvent(PluginUiEvent.StopQrMode)
        }.apply {
            setHeader("Manage Plugins from Phone", ui.serverUrl)
            bodyContainer.addView(TvQrCodeView(ctx).apply { setQrBitmap(ui.qrCodeBitmap) })
            addAction(ctx.getString(R.string.action_close), isPrimary = true) {
                viewModel.onEvent(PluginUiEvent.StopQrMode)
            }
        }
        activeQrDialog = dlg
        nav.showModalOverlay(dlg)
    }

    private fun dismissQr() {
        activeQrDialog?.let { runCatching { requireAppNavigator().dismissModalOverlay(it) } }
        activeQrDialog = null
    }
}

/**
 * Pure [DpadRecyclerView] Collections Management screen.
 */
@AndroidEntryPoint
class DpadCollectionManagementFragment : BaseDpadSettingsListFragment() {

    private val viewModel: CollectionManagementViewModel by viewModels()

    override fun screenTitle(): String = "Collections"

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        viewLifecycleOwner.lifecycleScope.launch {
            viewLifecycleOwner.repeatOnLifecycle(Lifecycle.State.STARTED) {
                viewModel.uiState.collect { render(it) }
            }
        }
    }

    private fun render(ui: CollectionManagementUiState) {
        val rows = buildList {
            add(SettingsRowItem.SectionHeader("h_cols", "Custom Collections (${ui.collections.size})"))
            if (ui.collections.isEmpty() && !ui.isLoading) {
                add(SettingsRowItem.InfoCard("empty", "No Collections Yet", "Use Addons → Manage from Phone (QR) to create and customize collections."))
            }
            ui.collections.forEach { col ->
                add(SettingsRowItem.Action("col_${col.id}", col.title, "${col.folders.size} folders") {
                    val firstFolder = col.folders.firstOrNull()
                    if (firstFolder != null) {
                        requireAppNavigator().navigate(NavDestination.FolderDetail(col.id, firstFolder.id))
                    }
                })
                add(SettingsRowItem.Action("del_${col.id}", "Delete '${col.title}'", destructive = true) {
                    viewModel.deleteCollection(col.id)
                })
            }
        }
        adapter?.submitList(rows)
    }
}

/**
 * Pure [DpadRecyclerView] Watch Party hub screen.
 */
@AndroidEntryPoint
class DpadPartyFragment : BaseDpadSettingsListFragment() {

    private val viewModel: PartyViewModel by viewModels()

    override fun screenTitle(): String = "Watch Party"

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        viewLifecycleOwner.lifecycleScope.launch {
            viewLifecycleOwner.repeatOnLifecycle(Lifecycle.State.STARTED) {
                viewModel.party.state.collect { state ->
                    val party = state.party
                    val rows = buildList {
                        if (party != null) {
                            add(
                                SettingsRowItem.InfoCard(
                                    id = "party_active",
                                    title = "Party Code: ${party.code}",
                                    body = "Members: ${party.members.size}  •  ${if (party.isHost) "You are Host" else "Guest"}",
                                    highlight = true
                                )
                            )
                            add(SettingsRowItem.Action("leave_party", "Leave Party", destructive = true) {
                                viewModel.party.leave()
                            })
                        } else {
                            add(SettingsRowItem.InfoCard("party_none", "No Active Party", "Start a Watch Party or join with a friend's room code."))
                            add(SettingsRowItem.Action("join_party", "Join Party by Code") {
                                promptInput("Party Code", "Enter room code") { code ->
                                    if (code.isNotBlank()) {
                                        viewLifecycleOwner.lifecycleScope.launch {
                                            viewModel.party.join(code.trim().uppercase())
                                        }
                                        Toast.makeText(requireContext(), "Joining party $code…", Toast.LENGTH_SHORT).show()
                                    }
                                }
                            })
                        }
                    }
                    adapter?.submitList(rows)
                }
            }
        }
    }
}
