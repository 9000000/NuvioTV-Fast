package com.nuvio.tv.ui.dpad.screens.home

import android.content.Context
import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.text.TextUtils
import android.util.AttributeSet
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import coil3.asDrawable
import coil3.imageLoader
import coil3.request.ImageRequest
import coil3.request.crossfade
import coil3.target.ImageViewTarget
import com.nuvio.tv.core.image.HomePosterPriority
import com.nuvio.tv.core.image.HomePosterViewport
import com.nuvio.tv.core.image.homePosterPriority
import com.nuvio.tv.ui.dpad.theme.NuvioNativeThemeTokens
import com.nuvio.tv.ui.dpad.widgets.applyTvFont
import com.nuvio.tv.ui.dpad.widgets.dp
import com.nuvio.tv.ui.dpad.widgets.dpF
import com.nuvio.tv.ui.dpad.widgets.pillDrawable
import com.nuvio.tv.ui.screens.home.HeroPreview
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * Pure Android View Modern Home Hero layer:
 * - Crossfading hardware-accelerated backdrop ImageView with priority Coil 3 loading.
 * - Dual horizontal + vertical Skia GradientDrawable scrims (zero RenderNode bloat).
 * - Anchored top-left Clearlogo / Title, metadata badges, and clipped-safe synopsis.
 * - Built-in focus settle debounce (550ms) so fast D-pad scrolling never causes bitmap upload jank.
 */
class DpadModernHomeHeroView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
    defStyleAttr: Int = 0
) : FrameLayout(context, attrs, defStyleAttr) {

    private val backdropImage = ImageView(context).apply {
        scaleType = ImageView.ScaleType.CENTER_CROP
    }

    private val horizontalScrim = View(context)
    private val verticalScrim = View(context)

    private val metadataColumn = LinearLayout(context).apply {
        orientation = LinearLayout.VERTICAL
        gravity = Gravity.BOTTOM or Gravity.START
    }

    private val logoImage = ImageView(context).apply {
        scaleType = ImageView.ScaleType.FIT_START
        adjustViewBounds = true
        visibility = GONE
    }

    private val titleView = TextView(context).apply {
        setTextSize(TypedValue.COMPLEX_UNIT_SP, 30f)
        maxLines = 2
        ellipsize = TextUtils.TruncateAt.END
    }

    private val metaBadgesRow = LinearLayout(context).apply {
        orientation = LinearLayout.HORIZONTAL
        gravity = Gravity.CENTER_VERTICAL
    }

    private val synopsisView = TextView(context).apply {
        setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f)
        maxLines = 3
        ellipsize = TextUtils.TruncateAt.END
        setLineSpacing(dpF(3f), 1f)
    }

    private var themeTokens: NuvioNativeThemeTokens = NuvioNativeThemeTokens()
    private var currentBackdropUrl: String? = null
    private var currentLogoUrl: String? = null
    private var settleJob: Job? = null

    init {
        isFocusable = false
        isClickable = false
        descendantFocusability = FOCUS_BLOCK_DESCENDANTS

        addView(backdropImage, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT))
        addView(horizontalScrim, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT))
        addView(verticalScrim, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT))

        metadataColumn.addView(logoImage, LinearLayout.LayoutParams(dp(340), dp(82)).apply {
            bottomMargin = dp(8)
        })
        metadataColumn.addView(titleView, LinearLayout.LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT).apply {
            bottomMargin = dp(6)
        })
        metadataColumn.addView(metaBadgesRow, LinearLayout.LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT).apply {
            bottomMargin = dp(8)
        })
        metadataColumn.addView(synopsisView, LinearLayout.LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT))

        addView(
            metadataColumn,
            LayoutParams(dp(500), LayoutParams.WRAP_CONTENT, Gravity.START or Gravity.TOP).apply {
                marginStart = dp(52)
                topMargin = dp(40)
            }
        )
        applyTheme(themeTokens)
    }

    fun applyTheme(tokens: NuvioNativeThemeTokens) {
        themeTokens = tokens
        val bg = tokens.background
        val bgTransparent = bg and 0x00FFFFFF
        horizontalScrim.background = GradientDrawable(
            GradientDrawable.Orientation.LEFT_RIGHT,
            intArrayOf(bg, (bg and 0x00FFFFFF) or 0xCC000000.toInt(), bgTransparent)
        )
        verticalScrim.background = GradientDrawable(
            GradientDrawable.Orientation.BOTTOM_TOP,
            intArrayOf(bg, (bg and 0x00FFFFFF) or 0xCC000000.toInt(), bgTransparent)
        )
        titleView.setTextColor(tokens.textPrimary)
        titleView.applyTvFont(tokens, bold = true)
        synopsisView.setTextColor(tokens.textSecondary)
        synopsisView.applyTvFont(tokens, bold = false)
    }

    fun bindPreview(
        preview: HeroPreview,
        scope: CoroutineScope,
        viewport: HomePosterViewport,
        immediate: Boolean = false
    ) {
        settleJob?.cancel()
        if (immediate) {
            renderNow(preview, viewport)
            return
        }
        settleJob = scope.launch {
            delay(SETTLE_DELAY_MS)
            renderNow(preview, viewport)
        }
    }

    private fun renderNow(preview: HeroPreview, viewport: HomePosterViewport) {
        // 1. Clearlogo or fallback title
        val logo = preview.logo?.takeIf { it.isNotBlank() }
        if (logo != null) {
            titleView.visibility = GONE
            logoImage.visibility = VISIBLE
            if (currentLogoUrl != logo) {
                currentLogoUrl = logo
                val req = ImageRequest.Builder(context)
                    .data(logo)
                    .crossfade(if (themeTokens.animationsEnabled) 180 else 0)
                    .target(
                        onSuccess = { image -> logoImage.setImageDrawable(image.asDrawable(context.resources)) },
                        onError = {
                            logoImage.visibility = GONE
                            titleView.visibility = VISIBLE
                            titleView.text = preview.title
                        }
                    )
                    .build()
                context.imageLoader.enqueue(req)
            }
        } else {
            currentLogoUrl = null
            logoImage.visibility = GONE
            titleView.visibility = VISIBLE
            titleView.text = preview.title
        }

        // 2. Metadata badges
        metaBadgesRow.removeAllViews()
        val chips = buildList {
            preview.imdbText?.takeIf { it.isNotBlank() }?.let { add("★ $it" to true) }
            preview.yearText?.takeIf { it.isNotBlank() }?.let { add(it to false) }
            preview.runtimeText?.takeIf { it.isNotBlank() }?.let { add(it to false) }
            preview.ageRatingText?.takeIf { it.isNotBlank() }?.let { add(it to false) }
            preview.genres.list.take(3).forEach { g -> add(g to false) }
        }
        for ((index, pair) in chips.withIndex()) {
            val (label, isRating) = pair
            val chip = TextView(context).apply {
                text = label
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
                setTextColor(if (isRating) themeTokens.rating else themeTokens.textPrimary)
                applyTvFont(themeTokens, bold = isRating)
                setPaddingRelative(dp(8), dp(3), dp(8), dp(3))
                background = pillDrawable(
                    fillColor = if (isRating) 0x33FFD700 else 0x33FFFFFF,
                    strokeColor = if (isRating) themeTokens.rating else Color.TRANSPARENT,
                    strokeWidthPx = if (isRating) dp(1) else 0
                )
            }
            metaBadgesRow.addView(
                chip,
                LinearLayout.LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT).apply {
                    if (index > 0) marginStart = dp(6)
                }
            )
        }

        // 3. Synopsis
        val desc = preview.description?.trim().orEmpty()
        synopsisView.text = desc
        synopsisView.visibility = if (desc.isEmpty()) GONE else VISIBLE

        // 4. Backdrop image
        val targetBackdrop = preview.backdrop ?: preview.imageUrl ?: preview.poster
        if (!targetBackdrop.isNullOrBlank() && targetBackdrop != currentBackdropUrl) {
            currentBackdropUrl = targetBackdrop
            val req = ImageRequest.Builder(context)
                .data(targetBackdrop)
                .homePosterPriority(HomePosterPriority(viewport = viewport, row = 0, hero = true))
                .crossfade(if (themeTokens.animationsEnabled) 240 else 0)
                .target(ImageViewTarget(backdropImage))
                .build()
            context.imageLoader.enqueue(req)
        }
    }

    fun clearPendingSettle() {
        settleJob?.cancel()
        settleJob = null
    }

    companion object {
        private const val SETTLE_DELAY_MS = 550L
    }
}
