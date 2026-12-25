package com.nuvio.tv.ui.dpad.screens.onboarding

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
import com.nuvio.tv.R
import com.nuvio.tv.domain.model.ExperienceMode
import com.nuvio.tv.domain.model.HomeLayout
import com.nuvio.tv.domain.model.UserProfile
import com.nuvio.tv.ui.dpad.container.DpadRowRecyclerView
import com.nuvio.tv.ui.dpad.icons.TvIcons
import com.nuvio.tv.ui.dpad.navigation.NavDestination
import com.nuvio.tv.ui.dpad.navigation.requireAppNavigator
import com.nuvio.tv.ui.dpad.screens.settings.TvTextInputDialog
import com.nuvio.tv.ui.dpad.theme.NativeThemeController
import com.nuvio.tv.ui.dpad.theme.NuvioNativeThemeTokens
import com.nuvio.tv.ui.dpad.widgets.TvActionButtonView
import com.nuvio.tv.ui.dpad.widgets.TvAvatarCircleView
import com.nuvio.tv.ui.dpad.widgets.applyTvFont
import com.nuvio.tv.ui.dpad.widgets.dp
import com.nuvio.tv.ui.dpad.widgets.dpF
import com.nuvio.tv.ui.screens.addon.AddonManagerViewModel
import com.nuvio.tv.ui.screens.profile.ProfileSelectionViewModel
import com.nuvio.tv.ui.screens.settings.ExperienceModeSettingsViewModel
import com.nuvio.tv.ui.screens.settings.LayoutSettingsEvent
import com.nuvio.tv.ui.screens.settings.LayoutSettingsViewModel
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.launch
import javax.inject.Inject

/**
 * Pure Android View Experience Mode onboarding screen (preserves BaselineProfile labels:
 * "Essential", "Advanced", "Continue").
 */
@AndroidEntryPoint
class DpadExperienceModeFragment : Fragment() {

    @Inject lateinit var themeController: NativeThemeController
    private val viewModel: ExperienceModeSettingsViewModel by viewModels()

    private var selectedMode: ExperienceMode = ExperienceMode.ADVANCED
    private var essentialCard: LinearLayout? = null
    private var advancedCard: LinearLayout? = null

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View {
        val ctx = requireContext()
        val tokens = themeController.tokens.value

        val root = LinearLayout(ctx).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            setBackgroundColor(tokens.background)
            setPadding(ctx.dp(64), ctx.dp(40), ctx.dp(64), ctx.dp(40))
            layoutParams = ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT)
        }

        val title = TextView(ctx).apply {
            text = "Choose Your Experience"
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 28f)
            setTextColor(tokens.textPrimary)
            applyTvFont(tokens, bold = true)
        }
        root.addView(title)

        val cardsRow = LinearLayout(ctx).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER
        }
        val ess = buildModeCard(
            title = "Essential",
            desc = "Simple, clean streaming setup with minimal menus.",
            tokens = tokens
        ) {
            selectedMode = ExperienceMode.ESSENTIAL
            updateSelection(tokens)
        }
        val adv = buildModeCard(
            title = "Advanced",
            desc = "Full customization, debrid, IPTV, plugins & advanced player controls.",
            tokens = tokens
        ) {
            selectedMode = ExperienceMode.ADVANCED
            updateSelection(tokens)
        }
        essentialCard = ess
        advancedCard = adv
        cardsRow.addView(ess, LinearLayout.LayoutParams(ctx.dp(340), ctx.dp(170)).apply { marginEnd = ctx.dp(24) })
        cardsRow.addView(adv, LinearLayout.LayoutParams(ctx.dp(340), ctx.dp(170)))
        root.addView(cardsRow, LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
            topMargin = ctx.dp(32)
            bottomMargin = ctx.dp(32)
        })

        val continueBtn = TvActionButtonView(ctx).apply {
            applyTheme(tokens)
            isPrimaryStyle = true
            setLabel("Continue")
            contentDescription = "Continue"
            setOnClickListener {
                viewModel.setMode(selectedMode)
                requireAppNavigator().navigateRoot(NavDestination.Home.routeKey)
            }
        }
        root.addView(continueBtn)

        updateSelection(tokens)
        adv.post { adv.requestFocus() }
        return root
    }

    private fun buildModeCard(
        title: String,
        desc: String,
        tokens: NuvioNativeThemeTokens,
        onClick: () -> Unit
    ): LinearLayout {
        val ctx = requireContext()
        return LinearLayout(ctx).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_VERTICAL
            isFocusable = true
            isFocusableInTouchMode = true
            isClickable = true
            contentDescription = title
            setPadding(ctx.dp(24), ctx.dp(20), ctx.dp(24), ctx.dp(20))
            val tvTitle = TextView(ctx).apply {
                text = title
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 20f)
                setTextColor(tokens.textPrimary)
                applyTvFont(tokens, bold = true)
            }
            val tvDesc = TextView(ctx).apply {
                text = desc
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 13.5f)
                setTextColor(tokens.textSecondary)
                applyTvFont(tokens)
            }
            addView(tvTitle)
            addView(tvDesc, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
                topMargin = ctx.dp(8)
            })
            setOnFocusChangeListener { _, _ -> updateSelection(tokens) }
            setOnClickListener { onClick() }
        }
    }

    private fun updateSelection(tokens: NuvioNativeThemeTokens) {
        fun style(card: LinearLayout?, selected: Boolean) {
            card ?: return
            val focused = card.hasFocus()
            card.background = GradientDrawable().apply {
                shape = GradientDrawable.RECTANGLE
                cornerRadius = card.dpF(16f)
                setColor(if (focused) tokens.focusBackground else if (selected) tokens.backgroundElevated else tokens.backgroundCard)
                setStroke(
                    if (focused || selected) card.dp(2) else card.dp(1),
                    if (focused) tokens.focusRing else if (selected) tokens.primary else tokens.border
                )
            }
        }
        style(essentialCard, selectedMode == ExperienceMode.ESSENTIAL)
        style(advancedCard, selectedMode == ExperienceMode.ADVANCED)
    }
}

/**
 * Pure Android View Layout Selection screen (Modern, Classic, Grid).
 */
@AndroidEntryPoint
class DpadLayoutSelectionFragment : Fragment() {

    @Inject lateinit var themeController: NativeThemeController
    private val viewModel: LayoutSettingsViewModel by viewModels()

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View {
        val ctx = requireContext()
        val tokens = themeController.tokens.value

        val root = LinearLayout(ctx).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            setBackgroundColor(tokens.background)
            setPadding(ctx.dp(64), ctx.dp(40), ctx.dp(64), ctx.dp(40))
            layoutParams = ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT)
        }
        val title = TextView(ctx).apply {
            text = "Choose Home Layout"
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 28f)
            setTextColor(tokens.textPrimary)
            applyTvFont(tokens, bold = true)
        }
        root.addView(title)

        val row = LinearLayout(ctx).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER
        }
        HomeLayout.values().forEachIndexed { idx, layout ->
            val btn = TvActionButtonView(ctx).apply {
                applyTheme(tokens)
                isPrimaryStyle = layout == HomeLayout.MODERN
                setLabel(layout.name.lowercase().replaceFirstChar { it.uppercase() })
                setOnClickListener {
                    viewModel.onEvent(LayoutSettingsEvent.SelectLayout(layout))
                    requireAppNavigator().navigateRoot(NavDestination.Home.routeKey)
                }
            }
            row.addView(btn, LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
                if (idx > 0) marginStart = ctx.dp(16)
            })
        }
        root.addView(row, LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
            topMargin = ctx.dp(28)
        })
        return root
    }
}

/**
 * Pure [DpadRowRecyclerView] Profile Selection & Creation screen.
 * Preserves exact BaselineProfile label matching (e.g., "Profile 1").
 */
@AndroidEntryPoint
class DpadProfileSelectionFragment : Fragment() {

    @Inject lateinit var themeController: NativeThemeController
    private val viewModel: ProfileSelectionViewModel by viewModels()

    private var profilesRow: DpadRowRecyclerView? = null
    private var addBtn: TvActionButtonView? = null

    var onProfileSelectedCallback: ((Int) -> Unit)? = null

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View {
        val ctx = requireContext()
        val tokens = themeController.tokens.value

        val root = LinearLayout(ctx).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            setBackgroundColor(tokens.background)
            setPadding(ctx.dp(48), ctx.dp(40), ctx.dp(48), ctx.dp(40))
            layoutParams = ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT)
        }

        val title = TextView(ctx).apply {
            text = "Who's Watching?"
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 30f)
            setTextColor(tokens.textPrimary)
            applyTvFont(tokens, bold = true)
            gravity = Gravity.CENTER
        }
        root.addView(title, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
            bottomMargin = ctx.dp(32)
        })

        val row = DpadRowRecyclerView(ctx).apply {
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ctx.dp(210))
            configureAlignmentAndSpacing(
                startPaddingPx = ctx.dp(64),
                endPaddingPx = ctx.dp(64),
                verticalPaddingPx = ctx.dp(12),
                itemSpacingPx = ctx.dp(24)
            )
        }
        profilesRow = row
        root.addView(row)

        val add = TvActionButtonView(ctx).apply {
            applyTheme(tokens)
            setIcon(TvIcons.Add)
            setLabel("Add Profile")
            setOnClickListener { promptCreateProfile() }
        }
        addBtn = add
        root.addView(add, LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
            topMargin = ctx.dp(24)
        })

        return root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        viewLifecycleOwner.lifecycleScope.launch {
            viewLifecycleOwner.repeatOnLifecycle(Lifecycle.State.STARTED) {
                viewModel.profiles.collect { profiles ->
                    renderProfiles(profiles)
                }
            }
        }
    }

    override fun onDestroyView() {
        profilesRow?.adapter = null
        profilesRow = null
        addBtn = null
        super.onDestroyView()
    }

    private fun renderProfiles(profiles: List<UserProfile>) {
        val tokens = themeController.tokens.value
        addBtn?.visibility = if (viewModel.canAddProfile) View.VISIBLE else View.GONE
        profilesRow?.adapter = object : RecyclerView.Adapter<RecyclerView.ViewHolder>() {
            override fun getItemCount(): Int = profiles.size
            override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): RecyclerView.ViewHolder {
                val pCtx = parent.context
                val card = LinearLayout(pCtx).apply {
                    orientation = LinearLayout.VERTICAL
                    gravity = Gravity.CENTER
                    isFocusable = true
                    isFocusableInTouchMode = true
                    isClickable = true
                    setPadding(pCtx.dp(18), pCtx.dp(18), pCtx.dp(18), pCtx.dp(16))
                    layoutParams = RecyclerView.LayoutParams(pCtx.dp(164), pCtx.dp(184))
                }
                val avatar = TvAvatarCircleView(pCtx).apply { id = android.R.id.icon }
                val name = TextView(pCtx).apply {
                    id = android.R.id.text1
                    setTextSize(TypedValue.COMPLEX_UNIT_SP, 16f)
                    maxLines = 1
                    ellipsize = TextUtils.TruncateAt.END
                    gravity = Gravity.CENTER
                }
                card.addView(avatar, LinearLayout.LayoutParams(pCtx.dp(96), pCtx.dp(96)))
                card.addView(name, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
                    topMargin = pCtx.dp(14)
                })
                return object : RecyclerView.ViewHolder(card) {}
            }

            override fun onBindViewHolder(holder: RecyclerView.ViewHolder, position: Int) {
                val p = profiles[position]
                val card = holder.itemView as LinearLayout
                val avatar = card.findViewById<TvAvatarCircleView>(android.R.id.icon)
                val name = card.findViewById<TextView>(android.R.id.text1)
                card.contentDescription = p.name
                avatar.bind(
                    name = p.name,
                    colorHex = p.avatarColorHex,
                    avatarImageUrl = viewModel.getAvatarImageUrl(p.avatarId),
                    tokens = tokens
                )
                name.text = p.name
                name.setTextColor(tokens.textPrimary)
                name.applyTvFont(tokens, bold = true)

                fun style(focused: Boolean) {
                    card.background = GradientDrawable().apply {
                        shape = GradientDrawable.RECTANGLE
                        cornerRadius = card.dpF(16f)
                        setColor(if (focused) tokens.focusBackground else tokens.backgroundCard)
                        setStroke(if (focused) card.dp(2) else card.dp(1), if (focused) tokens.focusRing else tokens.border)
                    }
                    card.scaleX = if (focused) 1.06f else 1f
                    card.scaleY = if (focused) 1.06f else 1f
                }
                style(card.hasFocus())
                card.setOnFocusChangeListener { _, f -> style(f) }
                card.setOnClickListener {
                    viewModel.selectProfile(
                        id = p.id,
                        onComplete = {
                            onProfileSelectedCallback?.invoke(p.id)
                                ?: requireAppNavigator().navigateRoot(NavDestination.Home.routeKey)
                        },
                        onFailure = {
                            Toast.makeText(requireContext(), "Failed to switch profile", Toast.LENGTH_SHORT).show()
                        }
                    )
                }
            }
        }
        profilesRow?.post { profilesRow?.requestFocus() }
    }

    private fun promptCreateProfile() {
        val ctx = context ?: return
        val nav = requireAppNavigator()
        lateinit var dlg: View
        dlg = TvTextInputDialog.buildView(
            context = ctx,
            title = "Create Profile",
            subtitle = "Enter profile name",
            tokens = themeController.tokens.value,
            onConfirm = { name ->
                nav.dismissModalOverlay(dlg)
                if (name.isNotBlank()) {
                    viewModel.createProfile(
                        name = name,
                        avatarColorHex = "#3B82F6",
                        avatarId = null,
                        copyFromProfileId = null
                    )
                }
            },
            onDismiss = { nav.dismissModalOverlay(dlg) }
        )
        nav.showModalOverlay(dlg)
    }
}

/**
 * Essential addon onboarding screen.
 */
@AndroidEntryPoint
class DpadEssentialAddonSetupFragment : Fragment() {

    @Inject lateinit var themeController: NativeThemeController
    private val viewModel: AddonManagerViewModel by viewModels()

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View {
        val ctx = requireContext()
        val tokens = themeController.tokens.value
        val root = LinearLayout(ctx).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            setBackgroundColor(tokens.background)
            setPadding(ctx.dp(64), ctx.dp(40), ctx.dp(64), ctx.dp(40))
            layoutParams = ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT)
        }
        val title = TextView(ctx).apply {
            text = "Install Addons"
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 28f)
            setTextColor(tokens.textPrimary)
            applyTvFont(tokens, bold = true)
        }
        val sub = TextView(ctx).apply {
            text = "Add a Stremio addon manifest URL or continue straight to Home."
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 15f)
            setTextColor(tokens.textSecondary)
            applyTvFont(tokens)
        }
        val row = LinearLayout(ctx).apply { orientation = LinearLayout.HORIZONTAL }
        val openManager = TvActionButtonView(ctx).apply {
            applyTheme(tokens)
            setIcon(TvIcons.Extension)
            setLabel("Manage Addons")
            setOnClickListener { requireAppNavigator().navigate(NavDestination.AddonManager) }
        }
        val cont = TvActionButtonView(ctx).apply {
            applyTheme(tokens)
            isPrimaryStyle = true
            setLabel("Continue")
            contentDescription = "Continue"
            setOnClickListener { requireAppNavigator().navigateRoot(NavDestination.Home.routeKey) }
        }
        row.addView(openManager)
        row.addView(cont, LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
            marginStart = ctx.dp(16)
        })
        root.addView(title)
        root.addView(sub, LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
            topMargin = ctx.dp(10)
            bottomMargin = ctx.dp(28)
        })
        root.addView(row)
        cont.post { cont.requestFocus() }
        return root
    }
}
