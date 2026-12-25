package com.nuvio.tv.ui.dpad.widgets

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Color
import android.graphics.PorterDuff
import android.graphics.drawable.GradientDrawable
import android.text.TextUtils
import android.util.AttributeSet
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ProgressBar
import android.widget.TextView
import androidx.annotation.DrawableRes
import androidx.core.graphics.ColorUtils
import coil3.imageLoader
import coil3.request.ImageRequest
import coil3.request.transformations
import coil3.target.ImageViewTarget
import coil3.transform.CircleCropTransformation
import com.nuvio.tv.ui.dpad.theme.NuvioNativeThemeTokens

/**
 * Pure Android View TV focusable action button (replaces Compose TV Button / Card actions).
 */
class TvActionButtonView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
    defStyleAttr: Int = 0
) : LinearLayout(context, attrs, defStyleAttr) {

    private val iconView = ImageView(context).apply {
        visibility = GONE
        scaleType = ImageView.ScaleType.FIT_CENTER
    }
    private val labelView = TextView(context).apply {
        setTextSize(TypedValue.COMPLEX_UNIT_SP, 15f)
        maxLines = 1
        ellipsize = TextUtils.TruncateAt.END
        gravity = Gravity.CENTER_VERTICAL
    }

    var isPrimaryStyle: Boolean = false
        set(value) {
            field = value
            refreshVisuals()
        }

    var isDestructiveStyle: Boolean = false
        set(value) {
            field = value
            refreshVisuals()
        }

    private var themeTokens: NuvioNativeThemeTokens = NuvioNativeThemeTokens()

    init {
        orientation = HORIZONTAL
        gravity = Gravity.CENTER
        isFocusable = true
        isFocusableInTouchMode = true
        isClickable = true
        setPaddingRelative(dp(20), dp(11), dp(20), dp(11))
        addView(iconView, LayoutParams(dp(18), dp(18)).apply { marginEnd = dp(8) })
        addView(labelView, LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT))
        setOnFocusChangeListener { _, focused ->
            refreshVisuals(focused)
            animateTvFocusScale(focused, scale = 1.04f, animated = themeTokens.animationsEnabled)
        }
        refreshVisuals(false)
    }

    fun setLabel(text: CharSequence) {
        labelView.text = text
        if (contentDescription.isNullOrEmpty()) {
            contentDescription = text
        }
    }

    fun setIcon(@DrawableRes resId: Int?) {
        if (resId == null || resId == 0) {
            iconView.visibility = GONE
            iconView.setImageDrawable(null)
        } else {
            iconView.setImageResource(resId)
            iconView.visibility = VISIBLE
        }
        refreshVisuals()
    }

    fun applyTheme(tokens: NuvioNativeThemeTokens) {
        themeTokens = tokens
        labelView.applyTvFont(tokens, bold = true)
        refreshVisuals()
    }

    private fun refreshVisuals(focused: Boolean = isFocused) {
        val bgColor = when {
            focused && isDestructiveStyle -> themeTokens.error
            focused -> themeTokens.secondary
            isPrimaryStyle -> ColorUtils.setAlphaComponent(themeTokens.secondary, 0x38)
            isDestructiveStyle -> ColorUtils.setAlphaComponent(themeTokens.error, 0x26)
            else -> themeTokens.surfaceVariant
        }
        val fgColor = when {
            focused && isDestructiveStyle -> Color.WHITE
            focused -> themeTokens.onSecondary
            isDestructiveStyle -> themeTokens.error
            else -> themeTokens.textPrimary
        }
        val strokeColor = if (focused) themeTokens.focusRing else ColorUtils.setAlphaComponent(themeTokens.border, 0x70)
        val strokeWidth = if (focused) dp(2) else dp(1)
        background = roundedRectDrawable(bgColor, dpF(10f), strokeColor, strokeWidth)
        labelView.setTextColor(fgColor)
        iconView.setColorFilter(fgColor, PorterDuff.Mode.SRC_IN)
    }
}

/**
 * Pure Android View TV filter/status chip used inside [com.nuvio.tv.ui.dpad.container.DpadRowRecyclerView].
 */
class TvFilterChipView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
    defStyleAttr: Int = 0
) : LinearLayout(context, attrs, defStyleAttr) {

    private val dotView = View(context).apply { visibility = GONE }
    private val labelView = TextView(context).apply {
        setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f)
        maxLines = 1
        ellipsize = TextUtils.TruncateAt.END
    }

    var isChipSelected: Boolean = false
        set(value) {
            if (field != value) {
                field = value
                isSelected = value
                refreshVisuals()
            }
        }

    private var themeTokens: NuvioNativeThemeTokens = NuvioNativeThemeTokens()

    init {
        orientation = HORIZONTAL
        gravity = Gravity.CENTER_VERTICAL
        isFocusable = true
        isFocusableInTouchMode = true
        isClickable = true
        setPaddingRelative(dp(16), dp(8), dp(16), dp(8))
        addView(dotView, LayoutParams(dp(8), dp(8)).apply { marginEnd = dp(8) })
        addView(labelView, LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT))
        setOnFocusChangeListener { _, focused ->
            refreshVisuals(focused)
            animateTvFocusScale(focused, scale = 1.05f, animated = themeTokens.animationsEnabled)
        }
        refreshVisuals(false)
    }

    fun setLabel(text: CharSequence) {
        labelView.text = text
        contentDescription = text
    }

    fun setStatusDotColor(color: Int?) {
        if (color == null) {
            dotView.visibility = GONE
        } else {
            dotView.background = GradientDrawable().apply {
                shape = GradientDrawable.OVAL
                setColor(color)
            }
            dotView.visibility = VISIBLE
        }
    }

    fun applyTheme(tokens: NuvioNativeThemeTokens) {
        themeTokens = tokens
        labelView.applyTvFont(tokens, bold = isChipSelected || isFocused)
        refreshVisuals()
    }

    private fun refreshVisuals(focused: Boolean = isFocused) {
        val bg = when {
            focused -> themeTokens.secondary
            isChipSelected -> themeTokens.focusBackground
            else -> themeTokens.surface
        }
        val fg = when {
            focused -> themeTokens.onSecondary
            isChipSelected -> themeTokens.textPrimary
            else -> themeTokens.textSecondary
        }
        val stroke = when {
            focused -> themeTokens.focusRing
            isChipSelected -> themeTokens.secondary
            else -> ColorUtils.setAlphaComponent(themeTokens.border, 0x66)
        }
        background = pillDrawable(bg, stroke, if (focused) dp(2) else dp(1))
        labelView.setTextColor(fg)
        labelView.applyTvFont(themeTokens, bold = focused || isChipSelected)
    }
}

/**
 * Single-line marquee TextView that only scrolls horizontally when selected/focused.
 */
class TvFocusMarqueeTextView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
    defStyleAttr: Int = 0
) : TextView(context, attrs, defStyleAttr) {
    init {
        isSingleLine = true
        ellipsize = TextUtils.TruncateAt.MARQUEE
        marqueeRepeatLimit = -1
        setHorizontallyScrolling(true)
    }

    fun setMarqueeActive(active: Boolean) {
        isSelected = active
    }
}

/**
 * Pure Android View empty screen state.
 */
class TvEmptyStateView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
    defStyleAttr: Int = 0
) : LinearLayout(context, attrs, defStyleAttr) {

    private val titleView = TextView(context).apply {
        setTextSize(TypedValue.COMPLEX_UNIT_SP, 20f)
        gravity = Gravity.CENTER
    }
    private val subtitleView = TextView(context).apply {
        setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f)
        gravity = Gravity.CENTER
    }
    val actionButton = TvActionButtonView(context).apply { visibility = GONE }

    init {
        orientation = VERTICAL
        gravity = Gravity.CENTER
        setPadding(dp(32), dp(32), dp(32), dp(32))
        addView(titleView, LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT))
        addView(subtitleView, LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT).apply {
            topMargin = dp(8)
        })
        addView(actionButton, LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT).apply {
            topMargin = dp(20)
        })
    }

    fun bind(
        title: CharSequence,
        subtitle: CharSequence? = null,
        tokens: NuvioNativeThemeTokens = NuvioNativeThemeTokens(),
        actionLabel: CharSequence? = null,
        onAction: (() -> Unit)? = null
    ) {
        titleView.text = title
        titleView.setTextColor(tokens.textPrimary)
        titleView.applyTvFont(tokens, bold = true)
        subtitleView.text = subtitle ?: ""
        subtitleView.visibility = if (subtitle.isNullOrBlank()) GONE else VISIBLE
        subtitleView.setTextColor(tokens.textSecondary)
        subtitleView.applyTvFont(tokens, bold = false)
        if (!actionLabel.isNullOrBlank() && onAction != null) {
            actionButton.visibility = VISIBLE
            actionButton.applyTheme(tokens)
            actionButton.setLabel(actionLabel)
            actionButton.setOnClickListener { onAction() }
        } else {
            actionButton.visibility = GONE
        }
    }
}

/**
 * Pure Android View error screen state with retry CTA.
 */
class TvErrorStateView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
    defStyleAttr: Int = 0
) : FrameLayout(context, attrs, defStyleAttr) {
    private val inner = TvEmptyStateView(context)

    init {
        addView(inner, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT))
    }

    fun bind(
        title: CharSequence,
        message: CharSequence?,
        retryLabel: CharSequence,
        tokens: NuvioNativeThemeTokens,
        onRetry: () -> Unit
    ) {
        inner.bind(title, message, tokens, retryLabel, onRetry)
    }

    fun requestRetryFocus(): Boolean = inner.actionButton.requestFocus()
}

/**
 * Lightweight centered native spinner + optional status text.
 */
class TvLoadingIndicatorView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
    defStyleAttr: Int = 0
) : LinearLayout(context, attrs, defStyleAttr) {

    private val spinner = ProgressBar(context).apply {
        isIndeterminate = true
    }
    private val messageView = TextView(context).apply {
        setTextSize(TypedValue.COMPLEX_UNIT_SP, 15f)
        visibility = GONE
        gravity = Gravity.CENTER
    }

    init {
        orientation = VERTICAL
        gravity = Gravity.CENTER
        addView(spinner, LayoutParams(dp(44), dp(44)))
        addView(messageView, LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT).apply {
            topMargin = dp(12)
        })
    }

    fun applyTheme(tokens: NuvioNativeThemeTokens, message: CharSequence? = null) {
        spinner.indeterminateDrawable?.setColorFilter(tokens.secondary, PorterDuff.Mode.SRC_IN)
        messageView.setTextColor(tokens.textSecondary)
        messageView.applyTvFont(tokens, bold = false)
        if (message.isNullOrBlank()) {
            messageView.visibility = GONE
        } else {
            messageView.text = message
            messageView.visibility = VISIBLE
        }
    }
}

/**
 * Circular profile avatar view using Coil 3 native [ImageLoader] or colored initial fallback.
 */
class TvAvatarCircleView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
    defStyleAttr: Int = 0
) : FrameLayout(context, attrs, defStyleAttr) {

    private val initialView = TextView(context).apply {
        gravity = Gravity.CENTER
        setTextColor(Color.WHITE)
        setTextSize(TypedValue.COMPLEX_UNIT_SP, 18f)
    }
    private val imageView = ImageView(context).apply {
        scaleType = ImageView.ScaleType.CENTER_CROP
        visibility = GONE
    }

    init {
        addView(initialView, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT))
        addView(imageView, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT))
    }

    fun bind(name: String, colorHex: String?, avatarImageUrl: String?, tokens: NuvioNativeThemeTokens) {
        val bgColor = runCatching { Color.parseColor(colorHex ?: "#38BDF8") }.getOrDefault(tokens.secondary)
        background = GradientDrawable().apply {
            shape = GradientDrawable.OVAL
            setColor(bgColor)
        }
        initialView.text = name.trim().firstOrNull()?.uppercase() ?: "?"
        initialView.applyTvFont(tokens, bold = true)
        if (!avatarImageUrl.isNullOrBlank()) {
            imageView.visibility = VISIBLE
            val request = ImageRequest.Builder(context)
                .data(avatarImageUrl)
                .transformations(CircleCropTransformation())
                .target(ImageViewTarget(imageView))
                .build()
            context.imageLoader.enqueue(request)
        } else {
            imageView.setImageDrawable(null)
            imageView.visibility = GONE
        }
    }
}

/**
 * Crisp white-bordered QR code ImageView for TV sign-in and Addon NanoHTTPD pairing.
 */
class TvQrCodeView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
    defStyleAttr: Int = 0
) : FrameLayout(context, attrs, defStyleAttr) {

    private val imageView = ImageView(context).apply {
        scaleType = ImageView.ScaleType.FIT_CENTER
    }

    init {
        background = roundedRectDrawable(Color.WHITE, dpF(12f))
        setPadding(dp(12), dp(12), dp(12), dp(12))
        addView(imageView, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT))
    }

    fun setQrBitmap(bitmap: Bitmap?) {
        imageView.setImageBitmap(bitmap)
    }
}
