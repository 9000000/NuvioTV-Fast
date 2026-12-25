package com.nuvio.tv.updater.ui

import android.content.Context
import android.util.AttributeSet
import android.widget.FrameLayout
import com.nuvio.tv.ui.dpad.theme.NuvioNativeThemeTokens
import com.nuvio.tv.ui.dpad.widgets.TvDialogOverlayView
import com.nuvio.tv.updater.UpdateUiState

/**
 * No-op native updater overlay host for the `playstore` flavor.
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

    init {
        visibility = GONE
    }

    fun applyTheme(tokens: NuvioNativeThemeTokens) = Unit
    fun render(state: UpdateUiState) = Unit
    fun requestBannerFocus(): Boolean = false
}
