package com.nuvio.tv.ui.dpad.shell

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Color
import android.graphics.Rect
import android.graphics.RenderEffect
import android.graphics.Shader
import android.graphics.drawable.GradientDrawable
import android.os.Build
import android.util.AttributeSet
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.ImageView
import androidx.core.graphics.ColorUtils
import com.nuvio.tv.DrawerItem
import com.nuvio.tv.ui.components.NativeSidebarView
import com.nuvio.tv.ui.components.captureBlurredWindowRegion
import com.nuvio.tv.ui.components.findHostWindow
import com.nuvio.tv.ui.dpad.theme.NuvioNativeThemeTokens
import com.nuvio.tv.ui.dpad.widgets.dp
import com.nuvio.tv.ui.dpad.widgets.dpF
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * Pure Android View sidebar host wrapping [NativeSidebarView] (626 LOC) with zero Compose and
 * zero Haze dependencies:
 * - Android 12+ (API 31+): hardware-accelerated `RenderEffect.createBlurEffect` on the content layer.
 * - Android 7–11 (API 24–30): `PixelCopy` + StackBlur snapshot via [captureBlurredWindowRegion].
 * - Supports both Modern Floating Glass Panel (with collapsed pill) and Classic Full-Height Drawer.
 */
class NativeSidebarHostView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
    defStyleAttr: Int = 0
) : FrameLayout(context, attrs, defStyleAttr) {

    val sidebarView = NativeSidebarView(context)

    private val scrimView = View(context).apply {
        setBackgroundColor(0x88000000.toInt())
        alpha = 0f
        visibility = GONE
        isFocusable = false
        isClickable = false
    }

    private val panelContainer = FrameLayout(context).apply {
        clipToOutline = true
        elevation = dpF(16f)
    }

    private val legacyBlurImageView = ImageView(context).apply {
        scaleType = ImageView.ScaleType.CENTER_CROP
        visibility = GONE
        isFocusable = false
    }

    private val panelTintOverlay = View(context).apply {
        isFocusable = false
    }

    var isExpanded: Boolean = false
        private set

    var blurEnabled: Boolean = true
    var modernFloatingMode: Boolean = true
        set(value) {
            if (field != value) {
                field = value
                sidebarView.isFloating = value
                updatePanelLayoutParams()
            }
        }

    var onExpandedChanged: ((Boolean) -> Unit)? = null
    private var blurTargetContentView: View? = null
    private var blurSnapshotBitmap: Bitmap? = null
    private var blurJob: Job? = null
    private var themeTokens: NuvioNativeThemeTokens = NuvioNativeThemeTokens()

    init {
        clipChildren = false
        clipToPadding = false
        visibility = GONE

        addView(scrimView, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT))
        panelContainer.addView(legacyBlurImageView, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT))
        panelContainer.addView(panelTintOverlay, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT))
        panelContainer.addView(sidebarView, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT))
        addView(panelContainer)
        updatePanelLayoutParams()
    }

    fun attachContentBlurTarget(contentView: View) {
        blurTargetContentView = contentView
    }

    fun applyTheme(tokens: NuvioNativeThemeTokens) {
        themeTokens = tokens
        sidebarView.accentColor = tokens.secondary
        val cornerPx = if (modernFloatingMode) dpF(18f) else 0f
        val bgAlpha = if (blurEnabled) 0xCC else 0xF2
        val bgColor = ColorUtils.setAlphaComponent(tokens.panel, bgAlpha)
        val strokeColor = if (modernFloatingMode) ColorUtils.setAlphaComponent(tokens.border, 0x80) else Color.TRANSPARENT
        panelTintOverlay.background = GradientDrawable().apply {
            shape = GradientDrawable.RECTANGLE
            cornerRadius = cornerPx
            setColor(bgColor)
            if (modernFloatingMode) setStroke(dp(1), strokeColor)
        }
    }

    fun setItems(items: List<DrawerItem>, selectedRoute: String?) {
        sidebarView.setItems(items, selectedRoute)
    }

    fun setSelectedRoute(route: String?) {
        sidebarView.setSelectedRoute(route)
    }

    fun setHeader(profileName: String?, avatarColorHex: String?, showProfile: Boolean) {
        sidebarView.setHeader(profileName, avatarColorHex, showProfile)
    }

    fun open(scope: CoroutineScope, targetRoute: String? = null) {
        sidebarView.resetClosingState()
        if (isExpanded) {
            sidebarView.requestSidebarFocus(targetRoute)
            return
        }
        isExpanded = true
        visibility = VISIBLE
        scrimView.visibility = VISIBLE
        onExpandedChanged?.invoke(true)

        val animDuration = if (themeTokens.animationsEnabled) 180L else 0L
        val isRtl = layoutDirection == LAYOUT_DIRECTION_RTL
        val offscreenX = if (isRtl) dpF(280f) else -dpF(280f)

        if (animDuration > 0L) {
            panelContainer.translationX = offscreenX
            panelContainer.alpha = 0f
            scrimView.alpha = 0f
            scrimView.animate().alpha(1f).setDuration(animDuration).start()
            panelContainer.animate()
                .translationX(0f)
                .alpha(1f)
                .setDuration(animDuration)
                .start()
        } else {
            panelContainer.translationX = 0f
            panelContainer.alpha = 1f
            scrimView.alpha = 1f
        }

        applyBackdropBlur(scope)
        post { sidebarView.requestSidebarFocus(targetRoute) }
    }

    fun close(restoreContentFocus: () -> Unit = {}) {
        if (!isExpanded) return
        isExpanded = false
        clearBackdropBlur()
        onExpandedChanged?.invoke(false)

        val animDuration = if (themeTokens.animationsEnabled) 150L else 0L
        val isRtl = layoutDirection == LAYOUT_DIRECTION_RTL
        val offscreenX = if (isRtl) dpF(280f) else -dpF(280f)

        if (animDuration > 0L) {
            scrimView.animate().alpha(0f).setDuration(animDuration).start()
            panelContainer.animate()
                .translationX(offscreenX)
                .alpha(0f)
                .setDuration(animDuration)
                .withEndAction {
                    if (!isExpanded) {
                        visibility = GONE
                        scrimView.visibility = GONE
                        restoreContentFocus()
                    }
                }
                .start()
        } else {
            visibility = GONE
            scrimView.visibility = GONE
            restoreContentFocus()
        }
    }

    private fun updatePanelLayoutParams() {
        val widthPx = dp(248)
        val lp = LayoutParams(
            widthPx,
            if (modernFloatingMode) LayoutParams.WRAP_CONTENT else LayoutParams.MATCH_PARENT,
            Gravity.START or Gravity.CENTER_VERTICAL
        )
        if (modernFloatingMode) {
            lp.marginStart = dp(18)
            lp.topMargin = dp(24)
            lp.bottomMargin = dp(24)
        }
        panelContainer.layoutParams = lp
        applyTheme(themeTokens)
    }

    private fun applyBackdropBlur(scope: CoroutineScope) {
        blurJob?.cancel()
        if (!blurEnabled) return
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            blurTargetContentView?.setRenderEffect(
                RenderEffect.createBlurEffect(22f, 22f, Shader.TileMode.CLAMP)
            )
            legacyBlurImageView.visibility = GONE
        } else {
            val window = context.findHostWindow() ?: return
            blurJob = scope.launch {
                delay(16L)
                val loc = IntArray(2)
                panelContainer.getLocationInWindow(loc)
                val rect = Rect(
                    loc[0],
                    loc[1],
                    loc[0] + panelContainer.width.coerceAtLeast(dp(248)),
                    loc[1] + panelContainer.height.coerceAtLeast(dp(420))
                )
                val bmp = captureBlurredWindowRegion(window, rect, blurRadiusPx = 22f)
                if (bmp != null && isExpanded) {
                    val prev = blurSnapshotBitmap
                    blurSnapshotBitmap = bmp
                    legacyBlurImageView.setImageBitmap(bmp)
                    legacyBlurImageView.visibility = VISIBLE
                    prev?.recycle()
                } else {
                    bmp?.recycle()
                }
            }
        }
    }

    private fun clearBackdropBlur() {
        blurJob?.cancel()
        blurJob = null
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            blurTargetContentView?.setRenderEffect(null)
        }
        legacyBlurImageView.setImageDrawable(null)
        legacyBlurImageView.visibility = GONE
        blurSnapshotBitmap?.recycle()
        blurSnapshotBitmap = null
    }

    override fun onDetachedFromWindow() {
        clearBackdropBlur()
        super.onDetachedFromWindow()
    }
}
