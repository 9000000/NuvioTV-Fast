package com.nuvio.tv.ui.dpad.screens.account

import android.os.Bundle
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
import com.nuvio.tv.R
import com.nuvio.tv.domain.model.AuthState
import com.nuvio.tv.ui.dpad.navigation.NavDestination
import com.nuvio.tv.ui.dpad.navigation.requireAppNavigator
import com.nuvio.tv.ui.dpad.screens.settings.BaseDpadSettingsListFragment
import com.nuvio.tv.ui.dpad.screens.settings.SettingsRowItem
import com.nuvio.tv.ui.dpad.theme.NativeThemeController
import com.nuvio.tv.ui.dpad.widgets.TvActionButtonView
import com.nuvio.tv.ui.dpad.widgets.TvQrCodeView
import com.nuvio.tv.ui.dpad.widgets.applyTvFont
import com.nuvio.tv.ui.dpad.widgets.dp
import com.nuvio.tv.ui.screens.account.AccountUiState
import com.nuvio.tv.ui.screens.account.AccountViewModel
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.launch
import javax.inject.Inject

/**
 * Pure [DpadRecyclerView] Account Overview screen.
 */
@AndroidEntryPoint
class DpadAccountFragment : BaseDpadSettingsListFragment() {

    private val viewModel: AccountViewModel by viewModels()

    override fun screenTitle(): String = "Nuvio Account"

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        viewLifecycleOwner.lifecycleScope.launch {
            viewLifecycleOwner.repeatOnLifecycle(Lifecycle.State.STARTED) {
                viewModel.uiState.collect { render(it) }
            }
        }
    }

    private fun render(ui: AccountUiState) {
        val rows = buildList {
            when (val auth = ui.authState) {
                is AuthState.FullAccount -> {
                    val stats = ui.connectedStats
                    add(
                        SettingsRowItem.InfoCard(
                            id = "acc_signed_in",
                            title = auth.email ?: "Signed In",
                            body = if (stats != null) {
                                "Addons: ${stats.addons}  •  Library: ${stats.library}  •  Progress: ${stats.watchProgress}"
                            } else {
                                "Account sync active"
                            },
                            highlight = true
                        )
                    )
                    add(SettingsRowItem.Action("gen_sync", "Generate Sync Code", "Link another TV or mobile device") {
                        requireAppNavigator().navigate(NavDestination.SyncCodeGenerate)
                    })
                    add(SettingsRowItem.Action("claim_sync", "Claim Sync Code", "Import settings from another device") {
                        requireAppNavigator().navigate(NavDestination.SyncCodeClaim)
                    })
                    add(SettingsRowItem.Action("sign_out", "Sign Out", destructive = true) {
                        viewModel.signOut()
                    })
                }
                else -> {
                    add(
                        SettingsRowItem.InfoCard(
                            id = "acc_guest",
                            title = "Not Signed In",
                            body = "Sign in to sync your addons, library, profiles and watch history across devices."
                        )
                    )
                    add(SettingsRowItem.Action("qr_signin", "Sign In with QR Code", "Scan with your phone") {
                        requireAppNavigator().navigate(NavDestination.AuthQrSignIn)
                    })
                    if (viewModel.usesEmailPasswordLogin) {
                        add(SettingsRowItem.Action("email_signin", "Sign In with Email & Password") {
                            requireAppNavigator().navigate(NavDestination.AuthSignIn)
                        })
                    }
                    add(SettingsRowItem.Action("skip_acc", "Continue without account") {
                        requireAppNavigator().navigateRoot(NavDestination.Home.routeKey)
                    })
                }
            }
        }
        adapter?.submitList(rows)
    }
}

/**
 * Pure Android View QR Sign-In screen (preserves BaselineProfile "Continue without account" CTA).
 */
@AndroidEntryPoint
class DpadAuthQrSignInFragment : Fragment() {

    @Inject lateinit var themeController: NativeThemeController
    private val viewModel: AccountViewModel by viewModels()

    private var qrView: TvQrCodeView? = null
    private var codeLabel: TextView? = null
    private var statusLabel: TextView? = null

    var onContinueWithoutAccount: (() -> Unit)? = null

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View {
        val ctx = requireContext()
        val tokens = themeController.tokens.value

        val root = LinearLayout(ctx).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER
            setBackgroundColor(tokens.background)
            setPadding(ctx.dp(64), ctx.dp(40), ctx.dp(64), ctx.dp(40))
            layoutParams = ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT)
        }

        val qr = TvQrCodeView(ctx)
        qrView = qr
        root.addView(qr, LinearLayout.LayoutParams(ctx.dp(260), ctx.dp(260)).apply { marginEnd = ctx.dp(48) })

        val right = LinearLayout(ctx).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_VERTICAL
        }
        val title = TextView(ctx).apply {
            text = "Sign in to Nuvio"
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 28f)
            setTextColor(tokens.textPrimary)
            applyTvFont(tokens, bold = true)
        }
        val code = TextView(ctx).apply {
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 24f)
            setTextColor(tokens.primary)
            applyTvFont(tokens, bold = true)
        }
        codeLabel = code
        val status = TextView(ctx).apply {
            text = "Scan the QR code on your phone to sign in."
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f)
            setTextColor(tokens.textSecondary)
            applyTvFont(tokens)
        }
        statusLabel = status

        val skipBtn = TvActionButtonView(ctx).apply {
            applyTheme(tokens)
            isPrimaryStyle = true
            setLabel("Continue without account")
            contentDescription = "Continue without account"
            setOnClickListener {
                onContinueWithoutAccount?.invoke()
                    ?: requireAppNavigator().navigateRoot(NavDestination.Home.routeKey)
            }
        }
        val retryBtn = TvActionButtonView(ctx).apply {
            applyTheme(tokens)
            setLabel("Refresh QR")
            setOnClickListener { viewModel.startQrLogin() }
        }

        right.addView(title)
        right.addView(code, LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
            topMargin = ctx.dp(12)
        })
        right.addView(status, LinearLayout.LayoutParams(ctx.dp(420), ViewGroup.LayoutParams.WRAP_CONTENT).apply {
            topMargin = ctx.dp(8)
            bottomMargin = ctx.dp(24)
        })
        val btnRow = LinearLayout(ctx).apply { orientation = LinearLayout.HORIZONTAL }
        btnRow.addView(skipBtn)
        btnRow.addView(retryBtn, LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
            marginStart = ctx.dp(12)
        })
        right.addView(btnRow)
        root.addView(right)

        skipBtn.post { skipBtn.requestFocus() }
        return root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        viewModel.startQrLogin()
        viewLifecycleOwner.lifecycleScope.launch {
            viewLifecycleOwner.repeatOnLifecycle(Lifecycle.State.STARTED) {
                viewModel.uiState.collect { ui ->
                    ui.qrLoginBitmap?.let { qrView?.setQrBitmap(it) }
                    codeLabel?.text = ui.qrLoginUserCode.orEmpty()
                    statusLabel?.text = ui.error ?: ui.qrLoginVerificationUri ?: "Scan QR code on your phone"
                    if (ui.authState is AuthState.FullAccount) {
                        onContinueWithoutAccount?.invoke()
                            ?: requireAppNavigator().navigateRoot(NavDestination.Home.routeKey)
                    }
                }
            }
        }
    }
}

/**
 * Pure [DpadRecyclerView] Email/Password Sign-In screen.
 */
@AndroidEntryPoint
class DpadAuthSignInFragment : BaseDpadSettingsListFragment() {

    private val viewModel: AccountViewModel by viewModels()
    private var email: String = ""
    private var password: String = ""

    override fun screenTitle(): String = "Sign In"

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        viewLifecycleOwner.lifecycleScope.launch {
            viewLifecycleOwner.repeatOnLifecycle(Lifecycle.State.STARTED) {
                viewModel.uiState.collect { ui ->
                    render(ui)
                    if (ui.authState is AuthState.FullAccount) {
                        requireAppNavigator().popBackStack()
                    }
                }
            }
        }
    }

    private fun render(ui: AccountUiState) {
        val rows = buildList {
            ui.error?.let { add(SettingsRowItem.InfoCard("err", "Error", it, highlight = true)) }
            add(SettingsRowItem.Choice("email", "Email", null, email.ifBlank { "Enter email" }) {
                promptInput("Email", initial = email) {
                    email = it
                    render(viewModel.uiState.value)
                }
            })
            add(SettingsRowItem.Choice("pass", "Password", null, if (password.isNotBlank()) "••••••" else "Enter password") {
                promptInput("Password", initial = password, isPassword = true) {
                    password = it
                    render(viewModel.uiState.value)
                }
            })
            add(SettingsRowItem.Action("do_signin", if (ui.isLoading) "Signing in…" else "Sign In") {
                if (email.isNotBlank() && password.isNotBlank()) {
                    viewModel.signIn(email, password)
                } else {
                    Toast.makeText(requireContext(), "Enter email and password", Toast.LENGTH_SHORT).show()
                }
            })
            add(SettingsRowItem.Action("continue_guest", "Continue without account") {
                requireAppNavigator().navigateRoot(NavDestination.Home.routeKey)
            })
        }
        adapter?.submitList(rows)
    }
}

/**
 * Pure [DpadRecyclerView] Sync Code (Generate or Claim) screen.
 */
@AndroidEntryPoint
class DpadSyncCodeFragment : BaseDpadSettingsListFragment() {

    private val viewModel: AccountViewModel by viewModels()
    private var isClaimMode: Boolean = false
    private var syncCode: String = ""
    private var pin: String = ""

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        isClaimMode = arguments?.getBoolean(ARG_CLAIM_MODE, false) ?: false
    }

    override fun screenTitle(): String = if (isClaimMode) "Claim Sync Code" else "Generate Sync Code"

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        viewLifecycleOwner.lifecycleScope.launch {
            viewLifecycleOwner.repeatOnLifecycle(Lifecycle.State.STARTED) {
                viewModel.uiState.collect { render(it) }
            }
        }
    }

    private fun render(ui: AccountUiState) {
        val rows = buildList {
            ui.error?.let { add(SettingsRowItem.InfoCard("err", "Error", it, highlight = true)) }
            ui.generatedSyncCode?.let {
                add(SettingsRowItem.InfoCard("gen_code", "Your Sync Code: $it", "Enter this code and your PIN on your other device.", highlight = true))
            }
            if (ui.syncClaimSuccess) {
                add(SettingsRowItem.InfoCard("claim_ok", "Sync Code Claimed!", "Your data is syncing now.", highlight = true))
            }
            if (isClaimMode) {
                add(SettingsRowItem.Choice("code", "Sync Code", null, syncCode.ifBlank { "Enter code" }) {
                    promptInput("Sync Code", initial = syncCode) {
                        syncCode = it
                        render(viewModel.uiState.value)
                    }
                })
            }
            add(SettingsRowItem.Choice("pin", "PIN", null, if (pin.isNotBlank()) "••••" else "Enter PIN") {
                promptInput("Sync PIN", initial = pin, isPassword = true) {
                    pin = it
                    render(viewModel.uiState.value)
                }
            })
            add(SettingsRowItem.Action("submit", if (isClaimMode) "Claim Sync Code" else "Generate Sync Code") {
                if (isClaimMode) viewModel.claimSyncCode(syncCode, pin) else viewModel.generateSyncCode(pin)
            })
        }
        adapter?.submitList(rows)
    }

    companion object {
        private const val ARG_CLAIM_MODE = "claim_mode"
        fun newInstance(claimMode: Boolean) = DpadSyncCodeFragment().apply {
            arguments = Bundle().apply { putBoolean(ARG_CLAIM_MODE, claimMode) }
        }
    }
}
