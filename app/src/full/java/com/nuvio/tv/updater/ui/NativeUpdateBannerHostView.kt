package com.nuvio.tv.updater.ui

import android.content.Context
import android.util.AttributeSet
import android.util.TypedValue
import android.view.Gravity
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast
import androidx.core.graphics.ColorUtils
import com.nuvio.tv.R
import com.nuvio.tv.ui.dpad.theme.NuvioNativeThemeTokens
import com.nuvio.tv.ui.dpad.widgets.TvActionButtonView
import com.nuvio.tv.ui.dpad.widgets.TvDialogOverlayView
import com.nuvio.tv.ui.dpad.widgets.TvMarkdownFormatter
import com.nuvio.tv.ui.dpad.widgets.applyTvFont
import com.nuvio.tv.ui.dpad.widgets.dp
import com.nuvio.tv.ui.dpad.widgets.dpF
import com.nuvio.tv.ui.dpad.widgets.roundedRectDrawable
import com.nuvio.tv.updater.UpdateUiState
import com.nuvio.tv.updater.model.AppUpdate

/**
 * Pure Android View top-overlay update banner + release notes & installer dialogs (`full` flavor).
 * Renders release notes via [TvMarkdownFormatter] (zero Compose, zero `markdown-renderer-m3`).
 */
class NativeUpdateBannerHostView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
    defStyleAttr: Int = 0
) : FrameLayout(context, attrs, defStyleAttr) {

    var onDismissBanner: () -> Unit = {}
    var onDownload: () -> Unit = {}
    var onInstall: () -> Unit = {}
    var onConfirmOptimizedInstall: () -> Unit = {}
    var onUseSystemInstaller: () -> Unit = {}
    var onDismissOptimizedInstallNotice: () -> Unit = {}
    var onDismissUnknownSources: () -> Unit = {}
    var onOpenUnknownSources: () -> Unit = {}
    var onFeedbackShown: () -> Unit = {}
    var onShowModalDialog: ((TvDialogOverlayView) -> Unit)? = null
    var onDismissModalDialog: ((TvDialogOverlayView) -> Unit)? = null

    private var themeTokens: NuvioNativeThemeTokens = NuvioNativeThemeTokens()
    private var currentUpdate: AppUpdate? = null
    private var activeDialog: TvDialogOverlayView? = null
    private var activeDialogKind: String? = null

    private val bannerRow = LinearLayout(context).apply {
        orientation = LinearLayout.HORIZONTAL
        gravity = Gravity.CENTER_VERTICAL
        setPaddingRelative(dp(24), dp(12), dp(24), dp(12))
        elevation = dpF(12f)
    }

    private val titleView = TextView(context).apply {
        setTextSize(TypedValue.COMPLEX_UNIT_SP, 15f)
        maxLines = 1
    }

    private val primaryBtn = TvActionButtonView(context).apply { isPrimaryStyle = true }
    private val notesBtn = TvActionButtonView(context)
    private val dismissBtn = TvActionButtonView(context)

    init {
        visibility = GONE
        bannerRow.addView(titleView, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        bannerRow.addView(primaryBtn, LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
            marginStart = dp(12)
        })
        bannerRow.addView(notesBtn, LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
            marginStart = dp(8)
        })
        bannerRow.addView(dismissBtn, LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
            marginStart = dp(8)
        })
        addView(bannerRow, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT).apply {
            setMargins(dp(48), dp(12), dp(48), 0)
        })

        notesBtn.setLabel(context.getString(R.string.update_release_notes))
        notesBtn.setOnClickListener {
            currentUpdate?.let { showReleaseNotesDialog(it) }
        }
        dismissBtn.setLabel(context.getString(R.string.update_close))
        dismissBtn.setOnClickListener { onDismissBanner() }
    }

    fun applyTheme(tokens: NuvioNativeThemeTokens) {
        themeTokens = tokens
        bannerRow.background = roundedRectDrawable(
            fillColor = ColorUtils.setAlphaComponent(tokens.backgroundElevated, 0xF0),
            cornerRadiusPx = dpF(12f),
            strokeColor = tokens.secondary,
            strokeWidthPx = dp(1)
        )
        titleView.setTextColor(tokens.textPrimary)
        titleView.applyTvFont(tokens, bold = true)
        primaryBtn.applyTheme(tokens)
        notesBtn.applyTheme(tokens)
        dismissBtn.applyTheme(tokens)
    }

    fun render(state: UpdateUiState) {
        state.feedbackMessage?.let { msg ->
            Toast.makeText(context, msg, Toast.LENGTH_SHORT).show()
            onFeedbackShown()
        }
        val update = state.update ?: state.installedUpdate
        currentUpdate = update
        val showBanner = state.showBanner && update != null
        visibility = if (showBanner) VISIBLE else GONE
        if (showBanner && update != null) {
            val isInstalled = state.update == null
            titleView.text = when {
                isInstalled -> "${context.getString(R.string.update_installed_automatically)} • ${update.tag}"
                state.isDownloading -> {
                    val pct = ((state.downloadProgress ?: 0f) * 100f).toInt().coerceIn(0, 100)
                    "${update.tag} • $pct%"
                }
                else -> "${context.getString(R.string.update_available)} • ${update.tag}"
            }
            when {
                isInstalled -> primaryBtn.visibility = GONE
                state.downloadedApkPath != null -> {
                    primaryBtn.visibility = VISIBLE
                    primaryBtn.setLabel(context.getString(R.string.update_install))
                    primaryBtn.setOnClickListener { onInstall() }
                }
                state.isDownloading -> primaryBtn.visibility = GONE
                else -> {
                    primaryBtn.visibility = VISIBLE
                    primaryBtn.setLabel(context.getString(R.string.update_download))
                    primaryBtn.setOnClickListener { onDownload() }
                }
            }
        }

        if (state.showOptimizedInstallNotice && activeDialogKind != "optimized") {
            showOptimizedInstallDialog()
        } else if (!state.showOptimizedInstallNotice && activeDialogKind == "optimized") {
            dismissActiveDialog()
        }

        if (state.showUnknownSourcesDialog && activeDialogKind != "unknown_sources") {
            showUnknownSourcesDialog()
        } else if (!state.showUnknownSourcesDialog && activeDialogKind == "unknown_sources") {
            dismissActiveDialog()
        }
    }

    fun requestBannerFocus(): Boolean {
        if (visibility != VISIBLE) return false
        return if (primaryBtn.visibility == VISIBLE) primaryBtn.requestFocus() else dismissBtn.requestFocus()
    }

    private fun showReleaseNotesDialog(update: AppUpdate) {
        dismissActiveDialog()
        val dialog = TvDialogOverlayView(context, themeTokens) { dismissActiveDialog() }
        dialog.setHeader(update.tag, context.getString(R.string.update_release_notes))
        dialog.setPanelWidthDp(620)
        val scroll = ScrollView(context).apply {
            layoutParams = FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(320))
        }
        val notesText = TextView(context).apply {
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f)
            setTextColor(themeTokens.textSecondary)
            applyTvFont(themeTokens, bold = false)
            text = TvMarkdownFormatter.format(
                markdown = update.notes.ifBlank { context.getString(R.string.update_no_release_notes) },
                headingColor = themeTokens.textPrimary,
                codeColor = themeTokens.secondary
            )
        }
        scroll.addView(notesText)
        dialog.bodyContainer.addView(scroll)
        val closeBtn = dialog.addAction(context.getString(R.string.update_close), isPrimary = true) {
            dismissActiveDialog()
        }
        activeDialog = dialog
        activeDialogKind = "notes"
        onShowModalDialog?.invoke(dialog)
        dialog.post { closeBtn.requestFocus() }
    }

    private fun showOptimizedInstallDialog() {
        dismissActiveDialog()
        val dialog = TvDialogOverlayView(context, themeTokens) {
            dismissActiveDialog()
            onDismissOptimizedInstallNotice()
        }
        dialog.setHeader(
            context.getString(R.string.update_optimized_install_title),
            context.getString(R.string.update_optimized_install_message)
        )
        val installBtn = dialog.addAction(context.getString(R.string.update_install), isPrimary = true) {
            dismissActiveDialog()
            onConfirmOptimizedInstall()
        }
        dialog.addAction(context.getString(R.string.update_use_system_installer)) {
            dismissActiveDialog()
            onUseSystemInstaller()
        }
        activeDialog = dialog
        activeDialogKind = "optimized"
        onShowModalDialog?.invoke(dialog)
        dialog.post { installBtn.requestFocus() }
    }

    private fun showUnknownSourcesDialog() {
        dismissActiveDialog()
        val dialog = TvDialogOverlayView(context, themeTokens) {
            dismissActiveDialog()
            onDismissUnknownSources()
        }
        dialog.setHeader(
            context.getString(R.string.update_title),
            context.getString(R.string.update_unknown_sources)
        )
        val openBtn = dialog.addAction(context.getString(R.string.update_open_settings), isPrimary = true) {
            onOpenUnknownSources()
        }
        dialog.addAction(context.getString(R.string.update_close)) {
            dismissActiveDialog()
            onDismissUnknownSources()
        }
        activeDialog = dialog
        activeDialogKind = "unknown_sources"
        onShowModalDialog?.invoke(dialog)
        dialog.post { openBtn.requestFocus() }
    }

    private fun dismissActiveDialog() {
        activeDialog?.let { onDismissModalDialog?.invoke(it) }
        activeDialog = null
        activeDialogKind = null
    }
}
