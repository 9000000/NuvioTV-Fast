package com.nuvio.tv.ui.screens.home

import android.animation.Animator
import android.animation.AnimatorListenerAdapter
import android.animation.ValueAnimator
import android.content.Context
import android.graphics.Color
import android.graphics.Outline
import android.graphics.Typeface
import android.graphics.drawable.BitmapDrawable
import android.graphics.drawable.GradientDrawable
import android.os.SystemClock
import android.text.TextUtils
import android.util.TypedValue
import android.view.Gravity
import android.view.KeyEvent
import android.view.View
import android.view.ViewGroup
import android.view.ViewOutlineProvider
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ProgressBar
import android.widget.TextView
import androidx.leanback.widget.BaseGridView
import androidx.leanback.widget.HorizontalGridView
import androidx.recyclerview.widget.DiffUtil
import androidx.recyclerview.widget.RecyclerView
import coil3.BitmapImage
import coil3.Image
import coil3.SingletonImageLoader
import coil3.request.Disposable
import com.nuvio.tv.core.image.HomeImageLoadingProfile
import com.nuvio.tv.core.image.HomePosterPriority
import com.nuvio.tv.core.image.HomePosterViewport
import com.nuvio.tv.core.image.HomeStartCalm
import com.nuvio.tv.domain.model.MetaPreview
import com.nuvio.tv.domain.model.isPlaceholder
import com.nuvio.tv.ui.leanback.adapter.LeanbackUpdatePlan
import com.nuvio.tv.ui.leanback.adapter.computeLeanbackUpdatePlan
import com.nuvio.tv.ui.leanback.core.HorizontalPrefetchProfileCache
import com.nuvio.tv.ui.leanback.core.LeanbackArtworkLoader
import com.nuvio.tv.ui.leanback.core.LeanbackCardExpandSpec
import com.nuvio.tv.ui.leanback.core.LeanbackColorEngine
import com.nuvio.tv.ui.leanback.core.LeanbackExpandedTrailerHost
import com.nuvio.tv.ui.leanback.core.LeanbackThemeStyle
import com.nuvio.tv.ui.leanback.core.PillProgressBarDrawable
import com.nuvio.tv.ui.leanback.holder.FocusIsolatedRootLayout
import com.nuvio.tv.ui.leanback.pool.LeanbackPoolManager

/**
 * Fixed-bounds [ImageView] for `MATCH_PARENT × MATCH_PARENT` `CENTER_CROP` poster/backdrop slots.
 * Suppresses Android's redundant `requestLayout()` inside `setImageDrawable` / `setImageBitmap`
 * once the view has already been laid out, preventing Coil async decodes from bubbling
 * `isLayoutRequested = true` up to `HorizontalGridView` and triggering Leanback's
 * `PF_FORCE_FULL_LAYOUT` smooth-scroll abort.
 */
internal class FixedSizePosterImageView(context: Context) : ImageView(context) {
    private var suppressImageRequestLayout = false

    override fun setImageDrawable(drawable: android.graphics.drawable.Drawable?) {
        val canSuppress = width > 0 && height > 0 && !isLayoutRequested
        suppressImageRequestLayout = canSuppress
        try {
            super.setImageDrawable(drawable)
        } finally {
            suppressImageRequestLayout = false
        }
        if (canSuppress) {
            invalidate()
        }
    }

    override fun requestLayout() {
        if (suppressImageRequestLayout) return
        super.requestLayout()
    }
}

private fun View.setOverlayVisible(visible: Boolean) {
    val target = if (visible) View.VISIBLE else View.INVISIBLE
    if (visibility != target) {
        visibility = target
    }
}

class LeanbackCardViewHolder(
    val root: LinearLayout,
    val cardContainer: FrameLayout,
    val posterImage: ImageView,
    val titleText: TextView?,
    val progressBar: ProgressBar?,
    var cornerRadiusPx: Float,
    var adapter: LeanbackRowAdapter,
    val watchedBadgeView: TextView? = null,
    val emojiCoverView: TextView? = null,
    val fallbackTitleText: TextView? = null,
    private val progressBarHeightPx: Float = 7f,
    val mediaClipContainer: FrameLayout? = null,
    backdropImage: ImageView? = null,
    trailerContainer: FrameLayout? = null,
    trailerCoverImage: ImageView? = null,
    expandedGradientView: View? = null,
    expandedLogoImage: ImageView? = null,
    expandedTitleFallback: TextView? = null
) : RecyclerView.ViewHolder(root) {

    var backdropImage: ImageView? = backdropImage
        private set
    var trailerContainer: FrameLayout? = trailerContainer
        private set
    var trailerCoverImage: ImageView? = trailerCoverImage
        private set
    var expandedGradientView: View? = expandedGradientView
        private set
    var expandedLogoImage: ImageView? = expandedLogoImage
        private set
    var expandedTitleFallback: TextView? = expandedTitleFallback
        private set

    /**
     * Lazily attaches the 6 expanded-card / Clearlogo overlay views into [mediaClipContainer]
     * only when a card actually expands or displays a Continue Watching Clearlogo.
     * Keeps normal catalog cards lean (9 views instead of 15) during fast horizontal glide.
     */
    private fun ensureExpandedMediaViews() {
        val clip = mediaClipContainer ?: return
        if (backdropImage != null && expandedGradientView != null) return
        val context = root.context
        val metrics = context.resources.displayMetrics
        var insertIndex = (clip.indexOfChild(posterImage) + 1).coerceIn(0, clip.childCount)

        if (backdropImage == null) {
            val view = FixedSizePosterImageView(context).apply {
                layoutParams = FrameLayout.LayoutParams(
                    FrameLayout.LayoutParams.MATCH_PARENT,
                    FrameLayout.LayoutParams.MATCH_PARENT
                )
                scaleType = ImageView.ScaleType.CENTER_CROP
                visibility = View.GONE
            }
            clip.addView(view, insertIndex++)
            backdropImage = view
        }
        if (trailerContainer == null) {
            val view = FrameLayout(context).apply {
                layoutParams = FrameLayout.LayoutParams(
                    FrameLayout.LayoutParams.MATCH_PARENT,
                    FrameLayout.LayoutParams.MATCH_PARENT
                )
                setBackgroundColor(Color.BLACK)
                visibility = View.GONE
            }
            clip.addView(view, insertIndex++)
            trailerContainer = view
        }
        if (trailerCoverImage == null) {
            val view = FixedSizePosterImageView(context).apply {
                layoutParams = FrameLayout.LayoutParams(
                    FrameLayout.LayoutParams.MATCH_PARENT,
                    FrameLayout.LayoutParams.MATCH_PARENT
                )
                scaleType = ImageView.ScaleType.CENTER_CROP
                visibility = View.GONE
            }
            clip.addView(view, insertIndex++)
            trailerCoverImage = view
        }
        val overlayHorizPadPx = TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, 10f, metrics).toInt()
        val overlayBottomPadPx = TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, 8f, metrics).toInt()
        if (expandedGradientView == null) {
            val view = View(context).apply {
                layoutParams = FrameLayout.LayoutParams(
                    FrameLayout.LayoutParams.MATCH_PARENT,
                    FrameLayout.LayoutParams.MATCH_PARENT
                )
                background = GradientDrawable(
                    GradientDrawable.Orientation.BOTTOM_TOP,
                    intArrayOf(Color.argb(194, 0, 0, 0), Color.argb(60, 0, 0, 0), Color.TRANSPARENT)
                )
                visibility = View.GONE
            }
            clip.addView(view, insertIndex++)
            expandedGradientView = view
        }
        if (expandedLogoImage == null) {
            val view = ImageView(context).apply {
                layoutParams = FrameLayout.LayoutParams(
                    FrameLayout.LayoutParams.WRAP_CONTENT,
                    FrameLayout.LayoutParams.WRAP_CONTENT,
                    Gravity.BOTTOM or Gravity.START
                ).apply {
                    marginStart = overlayHorizPadPx
                    marginEnd = overlayHorizPadPx
                    bottomMargin = overlayBottomPadPx
                }
                scaleType = ImageView.ScaleType.FIT_START
                visibility = View.GONE
            }
            clip.addView(view, insertIndex++)
            expandedLogoImage = view
            defaultLogoBottomMarginPx = overlayBottomPadPx
        }
        if (expandedTitleFallback == null) {
            val titleBottomPadPx = TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, 10f, metrics).toInt()
            val view = TextView(context).apply {
                layoutParams = FrameLayout.LayoutParams(
                    FrameLayout.LayoutParams.WRAP_CONTENT,
                    FrameLayout.LayoutParams.WRAP_CONTENT,
                    Gravity.BOTTOM or Gravity.START
                ).apply {
                    marginStart = overlayHorizPadPx
                    marginEnd = overlayHorizPadPx
                    bottomMargin = titleBottomPadPx
                }
                setTextColor(Color.WHITE)
                adapter.themeStyle.typeface?.let { typeface = it }
                setTypeface(typeface, Typeface.BOLD)
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 15f)
                maxLines = 2
                ellipsize = TextUtils.TruncateAt.END
                setShadowLayer(4f, 0f, 1f, Color.argb(180, 0, 0, 0))
                visibility = View.GONE
            }
            clip.addView(view, insertIndex)
            expandedTitleFallback = view
            defaultTitleFallbackBottomMarginPx = titleBottomPadPx
        }
    }

    internal var lastProgressAccentColor: Int = 0

    private val placeholderBackgroundDrawable = GradientDrawable().apply {
        setColor(adapter.themeStyle.placeholderColor)
        cornerRadius = cornerRadiusPx
        alpha = 0
    }

    private fun ensurePlaceholderBackground() {
        placeholderBackgroundDrawable.setColor(adapter.themeStyle.placeholderColor)
        placeholderBackgroundDrawable.cornerRadius = cornerRadiusPx
        if (placeholderBackgroundDrawable.alpha != 255) {
            placeholderBackgroundDrawable.alpha = 255
        }
        if (cardContainer.background !== placeholderBackgroundDrawable) {
            cardContainer.background = placeholderBackgroundDrawable
        }
    }

    private fun hidePlaceholderBackground() {
        if (placeholderBackgroundDrawable.alpha != 0) {
            placeholderBackgroundDrawable.alpha = 0
        }
    }

    fun updateCornerRadius(newRadiusPx: Float) {
        val radiusChanged = cornerRadiusPx != newRadiusPx
        if (!radiusChanged) return
        cornerRadiusPx = newRadiusPx

        placeholderBackgroundDrawable.cornerRadius = newRadiusPx
        (cardContainer.background as? GradientDrawable)?.cornerRadius = newRadiusPx
        mediaClipContainer?.invalidateOutline()
        posterImage.invalidateOutline()

        val horizMargin = (newRadiusPx * 0.75f).toInt().coerceAtLeast(6)
        (progressBar?.layoutParams as? FrameLayout.LayoutParams)?.let { lp ->
            if (lp.marginStart != horizMargin || lp.marginEnd != horizMargin) {
                lp.marginStart = horizMargin
                lp.marginEnd = horizMargin
                progressBar.layoutParams = lp
            }
        }

        if (root.hasFocus()) {
            updateFocusVisual(true)
        }
    }

    private var currentItem: ModernCarouselItem? = null
    var currentDominantColor: Int = Color.WHITE
    internal var imageDisposable: Disposable? = null
    private var boundImageUrl: String? = null
    private var boundFallbackUrl: String? = null
    private var boundWidthPx: Int = 0
    private var boundHeightPx: Int = 0
    private var boundBlurred: Boolean = false
    private var lastLoadedColorKey: String? = null

    var isBackdropExpanded: Boolean = false
        private set
    private var widthAnimator: ValueAnimator? = null
    private var animatingTargetWidthPx: Int = -1
    val isAnimatingWidth: Boolean
        get() = widthAnimator?.isRunning == true
    private var backdropDisposable: Disposable? = null
    private var logoDisposable: Disposable? = null
    private var boundBackdropUrl: String? = null
    private var boundLogoUrl: String? = null
    private var logoLoadFailed: Boolean = false
    private var isStaticCwOverlayActive: Boolean = false
    private var defaultLogoBottomMarginPx: Int =
        (expandedLogoImage?.layoutParams as? FrameLayout.LayoutParams)?.bottomMargin ?: 0
    private var defaultTitleFallbackBottomMarginPx: Int =
        (expandedTitleFallback?.layoutParams as? FrameLayout.LayoutParams)?.bottomMargin ?: 0
    private var trailerFirstFrameRendered: Boolean = false
    private var activeTrailerOwnerKey: String? = null
    private var lastBoundCardWidthPx: Int = 0
    private var lastBoundCardHeightPx: Int = 0

    init {
        root.isFocusable = true
        root.isFocusableInTouchMode = true
        root.descendantFocusability = ViewGroup.FOCUS_BLOCK_DESCENDANTS
        cardContainer.background = placeholderBackgroundDrawable

        val clipOutlineProvider = object : ViewOutlineProvider() {
            override fun getOutline(view: View, outline: Outline) {
                if (cornerRadiusPx > 0f) {
                    outline.setRoundRect(0, 0, view.width, view.height, cornerRadiusPx)
                } else {
                    outline.setRect(0, 0, view.width, view.height)
                }
            }
        }
        if (mediaClipContainer != null) {
            mediaClipContainer.outlineProvider = clipOutlineProvider
            mediaClipContainer.clipToOutline = true
        } else {
            posterImage.outlineProvider = clipOutlineProvider
            posterImage.clipToOutline = true
        }

        root.onFocusChangeListener = View.OnFocusChangeListener { _, hasFocus ->
            val gridView = adapter.attachedRecyclerView as? ModernInteropHorizontalGridView
            if (hasFocus && gridView?.mayTakeFocus() == false) {
                // Reject stray focus on an inactive row
                gridView.descendantFocusability = ViewGroup.FOCUS_BLOCK_DESCENDANTS
                root.clearFocus()
                resetExpandedStateImmediate()
                updateFocusVisual(false)
                return@OnFocusChangeListener
            }
            if (!hasFocus && isBackdropExpanded) {
                val shouldAnimateCollapse = adapter.animationsEnabled() &&
                    gridView?.isAttachedToWindow == true &&
                    gridView.mayTakeFocus() &&
                    !gridView.isHoldingHorizontalKey &&
                    gridView.scrollState == RecyclerView.SCROLL_STATE_IDLE
                if (shouldAnimateCollapse) {
                    collapseToBaseWidth(animated = true)
                } else {
                    resetExpandedStateImmediate()
                }
            }
            updateFocusVisual(hasFocus)
            if (hasFocus) {
                val pos = bindingAdapterPosition
                val item = currentItem
                if (pos != RecyclerView.NO_POSITION && item != null) {
                    adapter.dispatchItemFocused(pos, item)
                    if (gridView?.isHoldingHorizontalKey != true) {
                        prefetchExpandedBackdropIfNeeded(item)
                    }
                }
            }
        }

        root.setOnKeyListener { _, keyCode, event ->
            if (event.action == KeyEvent.ACTION_DOWN &&
                event.repeatCount == 0 &&
                keyCode == KeyEvent.KEYCODE_MENU
            ) {
                currentItem?.let { adapter.onItemLongClick(it) }
                return@setOnKeyListener true
            }
            false
        }

        root.setOnClickListener {
            currentItem?.let { adapter.onItemClick(it) }
        }

        root.setOnLongClickListener {
            currentItem?.let { adapter.onItemLongClick(it) }
            true
        }
    }

    fun updateFocusVisual(hasFocus: Boolean) {
        root.animate().cancel()
        if (root.scaleX != 1.0f) root.scaleX = 1.0f
        if (root.scaleY != 1.0f) root.scaleY = 1.0f

        val gridView = adapter.attachedRecyclerView as? ModernInteropHorizontalGridView
        val isHoldingHorizontal = gridView?.isHoldingHorizontalKey == true
        val item = currentItem
        if (hasFocus && item != null) {
            val loadableUrl = (item.imageUrl ?: item.heroPreview.poster ?: item.heroPreview.backdrop)
                ?.takeIf { it.isNotBlank() && !it.trim().isPlaceholder() }
            val colorCacheKey = loadableUrl ?: item.key
            val cachedColor = LeanbackColorEngine.getCachedColor(colorCacheKey)
            if (cachedColor != null) {
                currentDominantColor = cachedColor
                lastLoadedColorKey = colorCacheKey
            } else if (!isHoldingHorizontal && loadableUrl != null && lastLoadedColorKey != colorCacheKey) {
                val bmp = (posterImage.drawable as? BitmapDrawable)?.bitmap
                if (bmp != null && !bmp.isRecycled) {
                    lastLoadedColorKey = colorCacheKey
                    val boundKey = item.key
                    LeanbackColorEngine.extractDominantColorAsync(colorCacheKey, bmp) { extracted ->
                        if (currentItem?.key == boundKey) {
                            val changed = currentDominantColor != extracted
                            currentDominantColor = extracted
                            if (root.hasFocus() && changed) {
                                updateFocusVisual(true)
                            }
                        }
                    }
                }
            }
        }

        titleText?.let { tv ->
            val shouldMarquee = hasFocus && !isHoldingHorizontal
            if (tv.isSelected != shouldMarquee) {
                tv.isSelected = shouldMarquee
            }
        }

        val targetTranslationZ = if (hasFocus) 12f else 0f
        if (root.translationZ != targetTranslationZ) root.translationZ = targetTranslationZ
        if (cardContainer.elevation != 0f) cardContainer.elevation = 0f
        if (cardContainer.translationZ != 0f) cardContainer.translationZ = 0f
        if (cardContainer.foreground != null) cardContainer.foreground = null

        if (hasFocus) {
            gridView?.notifyCardFocused(
                cardContainer = cardContainer,
                dominantColor = currentDominantColor,
                isExpandedCard = isBackdropExpanded,
                explicitCardWidthPx = currentEffectiveCardWidthPx(),
                explicitCardHeightPx = currentEffectiveCardHeightPx()
            )
        }
    }

    internal fun currentEffectiveCardWidthPx(): Int {
        val baseW = lastBoundCardWidthPx.takeIf { it > 0 } ?: adapter.cardWidthPx
        return LeanbackCardExpandSpec.resolveEffectiveCardDimensionPx(
            explicitPx = null,
            layoutParamPx = cardContainer.layoutParams?.width,
            measuredPx = cardContainer.width,
            isLayoutRequested = cardContainer.isLayoutRequested,
            fallbackPx = baseW
        )
    }

    internal fun currentEffectiveCardHeightPx(): Int {
        val baseH = lastBoundCardHeightPx.takeIf { it > 0 } ?: adapter.cardHeightPx
        return LeanbackCardExpandSpec.resolveEffectiveCardDimensionPx(
            explicitPx = null,
            layoutParamPx = cardContainer.layoutParams?.height,
            measuredPx = cardContainer.height,
            isLayoutRequested = cardContainer.isLayoutRequested,
            fallbackPx = baseH
        )
    }

    private fun applyWidthPx(widthPx: Int, heightPx: Int, fromBind: Boolean = false) {
        val safeW = widthPx.coerceAtLeast(1)
        val safeH = heightPx.coerceAtLeast(1)
        var layoutMutated = false
        val cardLp = cardContainer.layoutParams
        if (cardLp != null) {
            val lpMismatch = cardLp.width != safeW || cardLp.height != safeH
            val measuredMismatch = !fromBind && (cardContainer.width != safeW || cardContainer.height != safeH)
            if (lpMismatch || measuredMismatch) {
                cardLp.width = safeW
                cardLp.height = safeH
                cardContainer.layoutParams = cardLp
                layoutMutated = true
            }
        }
        val rootLp = root.layoutParams
        if (rootLp != null) {
            val lpMismatch = rootLp.width != safeW
            val measuredMismatch = !fromBind && root.width != safeW
            if (lpMismatch || measuredMismatch) {
                rootLp.width = safeW
                root.layoutParams = rootLp
                layoutMutated = true
            }
        }
        if (layoutMutated) {
            mediaClipContainer?.invalidateOutline()
            if (!fromBind) {
                val gridView = adapter.attachedRecyclerView
                if (gridView != null && gridView.isAttachedToWindow && !gridView.isInLayout) {
                    gridView.requestLayout()
                }
            }
        }
    }

    private fun resolveItemBackdropAndLogo(item: ModernCarouselItem): Triple<String?, String?, String?> {
        val catalogPayload = item.payload as? ModernPayload.Catalog
        val enriched = catalogPayload?.itemId?.let { adapter.enrichedPreviewsProvider()[it] }
        val backdrop = enriched?.backdropUrl?.takeIf { it.isNotBlank() && !it.isPlaceholder() }
            ?: item.heroPreview.backdrop?.takeIf { it.isNotBlank() && !it.isPlaceholder() }
            ?: item.heroPreview.frozenBackdropUrl?.takeIf { it.isNotBlank() && !it.isPlaceholder() }
        val landscapePoster = item.metaPreview?.landscapePoster?.takeIf { it.isNotBlank() && !it.isPlaceholder() }
        val logo = enriched?.logo?.takeIf { it.isNotBlank() && !it.isPlaceholder() }
            ?: item.heroPreview.logo?.takeIf { it.isNotBlank() && !it.isPlaceholder() }
            ?: item.heroPreview.frozenLogoUrl?.takeIf { it.isNotBlank() && !it.isPlaceholder() }
        return Triple(backdrop, landscapePoster, logo)
    }

    private fun prefetchExpandedBackdropIfNeeded(item: ModernCarouselItem) {
        if (!adapter.backdropExpandEnabled) return
        if (item.payload !is ModernPayload.Catalog) return
        val baseW = lastBoundCardWidthPx.takeIf { it > 0 } ?: adapter.cardWidthPx
        val baseH = lastBoundCardHeightPx.takeIf { it > 0 } ?: adapter.cardHeightPx
        val expandedW = LeanbackCardExpandSpec.computeExpandedCardWidthPx(
            baseWidthPx = baseW,
            cardHeightPx = baseH,
            isLandscape = adapter.useLandscapePosters
        )
        val (backdrop, landscapePoster, logo) = resolveItemBackdropAndLogo(item)
        val resolution = LeanbackCardExpandSpec.resolveExpandedBackdropArtwork(
            posterUrl = item.imageUrl ?: item.heroPreview.poster,
            backdropUrl = backdrop,
            landscapePosterUrl = landscapePoster,
            rawPosterFallbackUrl = item.metaPreview?.rawPosterUrl,
            alwaysShowLandscapeClearlogo = adapter.alwaysShowLandscapeClearlogo,
            isLandscape = adapter.useLandscapePosters
        )
        val ctx = root.context
        if (!resolution.imageUrl.isNullOrBlank()) {
            LeanbackArtworkLoader.prefetch(
                context = ctx,
                imageUrl = resolution.imageUrl,
                fallbackUrl = resolution.fallbackUrl,
                widthPx = expandedW,
                heightPx = baseH,
                priority = adapter.backgroundPosterPriority()
            )
        }
        if (resolution.showOverlay && !logo.isNullOrBlank()) {
            val logoH = (baseH * LeanbackCardExpandSpec.EXPANDED_LOGO_HEIGHT_FRACTION).toInt().coerceAtLeast(1)
            val logoW = (expandedW * LeanbackCardExpandSpec.EXPANDED_LOGO_WIDTH_FRACTION).toInt().coerceAtLeast(1)
            LeanbackArtworkLoader.prefetch(
                context = ctx,
                imageUrl = logo,
                widthPx = logoW,
                heightPx = logoH,
                priority = adapter.backgroundPosterPriority()
            )
        }
    }

    private fun updateExpandedOverlayVisibility(
        item: ModernCarouselItem,
        showOverlay: Boolean,
        logoUrl: String?,
        expandedWidthPx: Int,
        cardHeightPx: Int,
        bottomOffsetPx: Int = 0,
        requireExpandedState: Boolean = true
    ) {
        if (showOverlay) {
            ensureExpandedMediaViews()
        }
        val grad = expandedGradientView
        val logoView = expandedLogoImage
        val fallbackTitle = expandedTitleFallback
        if (!showOverlay) {
            grad?.visibility = View.GONE
            logoView?.visibility = View.GONE
            fallbackTitle?.visibility = View.GONE
            return
        }
        grad?.visibility = View.VISIBLE
        val hasLogo = !logoUrl.isNullOrBlank() && !logoLoadFailed && logoView != null
        if (hasLogo) {
            fallbackTitle?.visibility = View.GONE
            val logoH = (cardHeightPx * LeanbackCardExpandSpec.EXPANDED_LOGO_HEIGHT_FRACTION).toInt().coerceAtLeast(1)
            val logoW = (expandedWidthPx * LeanbackCardExpandSpec.EXPANDED_LOGO_WIDTH_FRACTION).toInt().coerceAtLeast(1)
            val targetBottomMargin = defaultLogoBottomMarginPx + bottomOffsetPx
            val lp = logoView.layoutParams as? FrameLayout.LayoutParams
            if (lp != null && (lp.width != logoW || lp.height != logoH || lp.bottomMargin != targetBottomMargin)) {
                lp.width = logoW
                lp.height = logoH
                lp.bottomMargin = targetBottomMargin
                logoView.layoutParams = lp
            }
            logoView.visibility = View.VISIBLE
            if (boundLogoUrl != logoUrl || logoView.drawable == null) {
                boundLogoUrl = logoUrl
                logoDisposable?.dispose()
                val boundKey = item.key
                logoDisposable = LeanbackArtworkLoader.loadIntoImageView(
                    imageView = logoView,
                    imageUrl = logoUrl,
                    widthPx = logoW,
                    heightPx = logoH,
                    isStillBound = {
                        currentItem?.key == boundKey &&
                            if (requireExpandedState) isBackdropExpanded else isStaticCwOverlayActive
                    },
                    onCacheHit = {
                        logoView.visibility = View.VISIBLE
                        fallbackTitle?.visibility = View.GONE
                    },
                    onAsyncSuccess = {
                        logoView.visibility = View.VISIBLE
                        fallbackTitle?.visibility = View.GONE
                    },
                    onAsyncError = {
                        logoLoadFailed = true
                        logoView.visibility = View.GONE
                        val stillActive = if (requireExpandedState) isBackdropExpanded else isStaticCwOverlayActive
                        if (stillActive && currentItem?.key == boundKey) {
                            val titleTargetBottomMargin = defaultTitleFallbackBottomMarginPx + bottomOffsetPx
                            val titleLp = fallbackTitle?.layoutParams as? FrameLayout.LayoutParams
                            val maxW = (expandedWidthPx * LeanbackCardExpandSpec.EXPANDED_LOGO_WIDTH_FRACTION).toInt().coerceAtLeast(1)
                            if (titleLp != null && (titleLp.width != maxW || titleLp.bottomMargin != titleTargetBottomMargin)) {
                                titleLp.width = maxW
                                titleLp.bottomMargin = titleTargetBottomMargin
                                fallbackTitle.layoutParams = titleLp
                            }
                            fallbackTitle?.text = item.title
                            fallbackTitle?.visibility = if (item.title.isNotBlank()) View.VISIBLE else View.GONE
                        }
                    }
                )
            }
        } else {
            logoView?.visibility = View.GONE
            if (fallbackTitle != null && item.title.isNotBlank()) {
                val maxW = (expandedWidthPx * LeanbackCardExpandSpec.EXPANDED_LOGO_WIDTH_FRACTION).toInt().coerceAtLeast(1)
                val targetBottomMargin = defaultTitleFallbackBottomMarginPx + bottomOffsetPx
                val lp = fallbackTitle.layoutParams as? FrameLayout.LayoutParams
                if (lp != null && (lp.width != maxW || lp.bottomMargin != targetBottomMargin)) {
                    lp.width = maxW
                    lp.bottomMargin = targetBottomMargin
                    fallbackTitle.layoutParams = lp
                }
                fallbackTitle.text = item.title
                fallbackTitle.visibility = View.VISIBLE
            } else {
                fallbackTitle?.visibility = View.GONE
            }
        }
    }

    internal fun applyExpandedState(
        expanded: Boolean,
        animated: Boolean,
        trailerUrl: String? = null,
        trailerAudioUrl: String? = null
    ) {
        val item = currentItem
        val catalogPayload = item?.payload as? ModernPayload.Catalog
        val canExpand = expanded &&
            item != null &&
            catalogPayload != null &&
            !catalogPayload.itemId.startsWith("__placeholder_") &&
            adapter.backdropExpandEnabled &&
            root.hasFocus()

        if (!canExpand) {
            if (isBackdropExpanded || widthAnimator != null || activeTrailerOwnerKey != null) {
                collapseToBaseWidth(animated = animated)
            }
            return
        }

        val resolvedItem = item
        val ownerKey = catalogPayload.focusKey
        val baseW = lastBoundCardWidthPx.takeIf { it > 0 } ?: adapter.cardWidthPx
        val baseH = lastBoundCardHeightPx.takeIf { it > 0 } ?: adapter.cardHeightPx
        val targetW = LeanbackCardExpandSpec.computeExpandedCardWidthPx(
            baseWidthPx = baseW,
            cardHeightPx = baseH,
            isLandscape = adapter.useLandscapePosters
        )
        val wasExpanded = isBackdropExpanded
        isBackdropExpanded = true
        ensureExpandedMediaViews()

        val (backdrop, landscapePoster, logo) = resolveItemBackdropAndLogo(resolvedItem)
        val resolution = LeanbackCardExpandSpec.resolveExpandedBackdropArtwork(
            posterUrl = resolvedItem.imageUrl ?: resolvedItem.heroPreview.poster,
            backdropUrl = backdrop,
            landscapePosterUrl = landscapePoster,
            rawPosterFallbackUrl = resolvedItem.metaPreview?.rawPosterUrl,
            alwaysShowLandscapeClearlogo = adapter.alwaysShowLandscapeClearlogo,
            isLandscape = adapter.useLandscapePosters,
            trailerFirstFrameRendered = trailerFirstFrameRendered
        )

        val bdView = backdropImage
        val resolvedArtworkUrl = resolution.imageUrl
        if (bdView != null && !resolvedArtworkUrl.isNullOrBlank()) {
            if (boundBackdropUrl != resolvedArtworkUrl || bdView.drawable == null) {
                boundBackdropUrl = resolvedArtworkUrl
                backdropDisposable?.dispose()
                val boundKey = resolvedItem.key
                backdropDisposable = LeanbackArtworkLoader.loadIntoImageView(
                    imageView = bdView,
                    imageUrl = resolvedArtworkUrl,
                    fallbackUrl = resolution.fallbackUrl,
                    widthPx = targetW,
                    heightPx = baseH,
                    isStillBound = { currentItem?.key == boundKey && isBackdropExpanded },
                    onCacheHit = {
                        bdView.animate().cancel()
                        bdView.visibility = View.VISIBLE
                        if (!wasExpanded && animated && adapter.animationsEnabled()) {
                            bdView.alpha = 0f
                            bdView.animate()
                                .alpha(1f)
                                .setDuration(LeanbackCardExpandSpec.BACKDROP_FADE_IN_DURATION_MS)
                                .start()
                        } else {
                            bdView.alpha = 1f
                        }
                        if (trailerContainer?.visibility == View.VISIBLE && !trailerFirstFrameRendered) {
                            trailerCoverImage?.setImageDrawable(bdView.drawable)
                        }
                    },
                    onAsyncSuccess = {
                        bdView.animate().cancel()
                        bdView.visibility = View.VISIBLE
                        if (adapter.animationsEnabled()) {
                            bdView.alpha = 0f
                            bdView.animate()
                                .alpha(1f)
                                .setDuration(LeanbackCardExpandSpec.BACKDROP_FADE_IN_DURATION_MS)
                                .start()
                        } else {
                            bdView.alpha = 1f
                        }
                        if (trailerContainer?.visibility == View.VISIBLE && !trailerFirstFrameRendered) {
                            trailerCoverImage?.setImageDrawable(bdView.drawable)
                        }
                    },
                    onAsyncError = {
                        bdView.visibility = View.GONE
                    }
                )
            } else {
                bdView.alpha = 1f
                bdView.visibility = View.VISIBLE
            }
        } else {
            bdView?.visibility = View.GONE
        }

        if (titleText != null) {
            titleText.visibility = if (adapter.showLabels && resolvedItem.title.isNotBlank()) {
                View.VISIBLE
            } else {
                View.GONE
            }
        }

        updateExpandedOverlayVisibility(
            item = resolvedItem,
            showOverlay = resolution.showOverlay,
            logoUrl = logo,
            expandedWidthPx = targetW,
            cardHeightPx = baseH
        )

        val host = adapter.expandedTrailerHost
        val container = trailerContainer
        val shouldPlayTrailer = adapter.playTrailerInExpandedCard &&
            !trailerUrl.isNullOrBlank() &&
            host != null &&
            container != null
        if (shouldPlayTrailer) {
            val cover = trailerCoverImage
            if (!host.isPlayingFor(ownerKey)) {
                trailerFirstFrameRendered = false
                if (cover != null) {
                    cover.animate().cancel()
                    cover.setImageDrawable(backdropImage?.drawable ?: posterImage.drawable)
                    cover.alpha = 1f
                    cover.visibility = View.VISIBLE
                }
            }
            activeTrailerOwnerKey = ownerKey
            host.attachAndPlay(
                container = container,
                ownerKey = ownerKey,
                videoUrl = trailerUrl,
                audioUrl = trailerAudioUrl,
                muted = adapter.trailerMuted,
                cropToFill = true,
                overscanZoom = LeanbackCardExpandSpec.MODERN_EXPANDED_TRAILER_OVERSCAN_ZOOM,
                onFirstFrameRendered = {
                    if (currentItem?.key != resolvedItem.key || !isBackdropExpanded) return@attachAndPlay
                    trailerFirstFrameRendered = true
                    cover?.let { coverView ->
                        coverView.animate().cancel()
                        if (adapter.animationsEnabled()) {
                            coverView.animate()
                                .alpha(0f)
                                .setDuration(LeanbackCardExpandSpec.TRAILER_COVER_FADE_OUT_DURATION_MS)
                                .withEndAction { coverView.visibility = View.GONE }
                                .start()
                        } else {
                            coverView.alpha = 0f
                            coverView.visibility = View.GONE
                        }
                    }
                    val postFrameResolution = LeanbackCardExpandSpec.resolveExpandedBackdropArtwork(
                        posterUrl = resolvedItem.imageUrl ?: resolvedItem.heroPreview.poster,
                        backdropUrl = backdrop,
                        landscapePosterUrl = landscapePoster,
                        rawPosterFallbackUrl = resolvedItem.metaPreview?.rawPosterUrl,
                        alwaysShowLandscapeClearlogo = adapter.alwaysShowLandscapeClearlogo,
                        isLandscape = adapter.useLandscapePosters,
                        trailerFirstFrameRendered = true
                    )
                    updateExpandedOverlayVisibility(
                        item = resolvedItem,
                        showOverlay = postFrameResolution.showOverlay,
                        logoUrl = logo,
                        expandedWidthPx = targetW,
                        cardHeightPx = baseH
                    )
                },
                onEnded = {
                    if (activeTrailerOwnerKey == ownerKey) {
                        activeTrailerOwnerKey = null
                    }
                    trailerFirstFrameRendered = false
                    trailerCoverImage?.visibility = View.GONE
                    adapter.onExpandedTrailerEnded()
                },
                onError = {
                    if (activeTrailerOwnerKey == ownerKey) {
                        activeTrailerOwnerKey = null
                    }
                    trailerFirstFrameRendered = false
                    trailerCoverImage?.visibility = View.GONE
                }
            )
        } else {
            detachTrailerIfOwned()
        }

        val isAlreadyAnimatingToTarget = LeanbackCardExpandSpec.shouldRetainRunningWidthAnimation(
            isRunning = widthAnimator?.isRunning == true,
            animatingTargetWidthPx = animatingTargetWidthPx,
            desiredTargetWidthPx = targetW
        )
        if (!isAlreadyAnimatingToTarget && (!wasExpanded || cardContainer.layoutParams?.width != targetW || cardContainer.width != targetW)) {
            animateOrSnapWidth(targetWidthPx = targetW, heightPx = baseH, animated = animated, expanded = true)
        }
    }

    private fun detachTrailerIfOwned() {
        val owner = activeTrailerOwnerKey
        if (owner != null) {
            adapter.expandedTrailerHost?.detach(owner)
            activeTrailerOwnerKey = null
        }
        trailerFirstFrameRendered = false
        trailerContainer?.visibility = View.GONE
        trailerCoverImage?.let {
            it.animate().cancel()
            it.setImageDrawable(null)
            it.visibility = View.GONE
        }
    }

    private fun hideExpandedVisuals() {
        detachTrailerIfOwned()
        backdropDisposable?.dispose()
        backdropDisposable = null
        logoDisposable?.dispose()
        logoDisposable = null
        boundBackdropUrl = null
        boundLogoUrl = null
        logoLoadFailed = false
        isStaticCwOverlayActive = false
        backdropImage?.let {
            it.animate().cancel()
            it.setImageDrawable(null)
            it.visibility = View.GONE
        }
        expandedGradientView?.visibility = View.GONE
        expandedLogoImage?.let {
            it.setImageDrawable(null)
            it.visibility = View.GONE
        }
        expandedTitleFallback?.visibility = View.GONE
        val item = currentItem
        if (adapter.showLabels && titleText != null && item != null && item.title.isNotBlank()) {
            titleText.visibility = View.VISIBLE
        }
    }

    internal fun collapseToBaseWidth(animated: Boolean) {
        isBackdropExpanded = false
        hideExpandedVisuals()
        val baseW = lastBoundCardWidthPx.takeIf { it > 0 } ?: adapter.cardWidthPx
        val baseH = lastBoundCardHeightPx.takeIf { it > 0 } ?: adapter.cardHeightPx
        if (baseW <= 0 || baseH <= 0) return
        val isAlreadyCollapsingToBase = LeanbackCardExpandSpec.shouldRetainRunningWidthAnimation(
            isRunning = widthAnimator?.isRunning == true,
            animatingTargetWidthPx = animatingTargetWidthPx,
            desiredTargetWidthPx = baseW
        )
        if (animated && isAlreadyCollapsingToBase) {
            return
        }
        animateOrSnapWidth(targetWidthPx = baseW, heightPx = baseH, animated = animated, expanded = false)
    }

    private fun cancelActiveWidthAnimator() {
        val prev = widthAnimator
        if (prev != null) {
            widthAnimator = null
            animatingTargetWidthPx = -1
            adapter.onCardWidthAnimationChanged(active = false)
            prev.cancel()
        }
    }

    internal fun resetExpandedStateImmediate() {
        cancelActiveWidthAnimator()
        isBackdropExpanded = false
        hideExpandedVisuals()
        val baseW = lastBoundCardWidthPx.takeIf { it > 0 } ?: adapter.cardWidthPx
        val baseH = lastBoundCardHeightPx.takeIf { it > 0 } ?: adapter.cardHeightPx
        if (baseW > 0 && baseH > 0) {
            applyWidthPx(baseW, baseH)
        }
    }

    private fun animateOrSnapWidth(
        targetWidthPx: Int,
        heightPx: Int,
        animated: Boolean,
        expanded: Boolean
    ) {
        cancelActiveWidthAnimator()
        val startW = currentEffectiveCardWidthPx().takeIf { it > 0 } ?: targetWidthPx
        val gridView = adapter.attachedRecyclerView as? ModernInteropHorizontalGridView

        if (!animated || !adapter.animationsEnabled() || startW == targetWidthPx || !root.isAttachedToWindow) {
            applyWidthPx(targetWidthPx, heightPx)
            if (root.hasFocus() && cardContainer.isAttachedToWindow) {
                gridView?.notifyFocusedCardBoundsChanged(
                    cardContainer = cardContainer,
                    isAnimatingWidth = false,
                    isExpandedCard = isBackdropExpanded,
                    dominantColor = currentDominantColor,
                    explicitCardWidthPx = targetWidthPx,
                    explicitCardHeightPx = heightPx,
                    bufferCardWidthPx = targetWidthPx
                )
            }
            return
        }

        val bufferW = maxOf(startW, targetWidthPx)
        val durationMs = if (expanded) {
            LeanbackCardExpandSpec.CARD_EXPAND_ANIMATION_DURATION_MS
        } else {
            LeanbackCardExpandSpec.CARD_COLLAPSE_ANIMATION_DURATION_MS
        }
        val animator = ValueAnimator.ofInt(startW, targetWidthPx).apply {
            duration = durationMs
            interpolator = LeanbackCardExpandSpec.createExpandInterpolator()
            addUpdateListener { anim ->
                val animatedW = anim.animatedValue as Int
                applyWidthPx(animatedW, heightPx)
                if (root.hasFocus()) {
                    gridView?.notifyFocusedCardBoundsChanged(
                        cardContainer = cardContainer,
                        isAnimatingWidth = true,
                        isExpandedCard = expanded,
                        dominantColor = currentDominantColor,
                        explicitCardWidthPx = animatedW,
                        explicitCardHeightPx = heightPx,
                        bufferCardWidthPx = bufferW
                    )
                }
            }
            addListener(object : AnimatorListenerAdapter() {
                private var isCancelled = false

                override fun onAnimationCancel(animation: Animator) {
                    isCancelled = true
                }

                override fun onAnimationEnd(animation: Animator) {
                    if (widthAnimator === animation) {
                        widthAnimator = null
                        animatingTargetWidthPx = -1
                        adapter.onCardWidthAnimationChanged(active = false)
                    }
                    // Android always dispatches onAnimationEnd after cancel(); never overwrite
                    // the caller's new target width when this tween was explicitly cancelled.
                    if (isCancelled) return

                    applyWidthPx(targetWidthPx, heightPx)
                    if (root.hasFocus() && cardContainer.isAttachedToWindow) {
                        gridView?.notifyFocusedCardBoundsChanged(
                            cardContainer = cardContainer,
                            isAnimatingWidth = false,
                            isExpandedCard = isBackdropExpanded,
                            dominantColor = currentDominantColor,
                            explicitCardWidthPx = targetWidthPx,
                            explicitCardHeightPx = heightPx,
                            bufferCardWidthPx = targetWidthPx
                        )
                    } else {
                        gridView?.onSiblingCardWidthAnimationFinished()
                    }
                }
            })
        }
        widthAnimator = animator
        animatingTargetWidthPx = targetWidthPx
        adapter.onCardWidthAnimationChanged(active = true)
        animator.start()
    }

    private fun resolveCardColorFromImage(
        result: Image,
        boundKey: String,
        boundColorKey: String,
        notifyIfCachedAndFocused: Boolean
    ) {
        val existingColor = LeanbackColorEngine.getCachedColor(boundColorKey)
        if (existingColor != null) {
            lastLoadedColorKey = boundColorKey
            currentDominantColor = existingColor
            if (notifyIfCachedAndFocused && root.hasFocus()) {
                updateFocusVisual(true)
            }
            return
        }
        val isHoldingHorizontal = (adapter.attachedRecyclerView as? ModernInteropHorizontalGridView)?.isHoldingHorizontalKey == true
        if (isHoldingHorizontal) {
            return
        }
        lastLoadedColorKey = boundColorKey
        val bmp = (result as? BitmapImage)?.bitmap
        if (bmp != null && !bmp.isRecycled) {
            LeanbackColorEngine.extractDominantColorAsync(boundColorKey, bmp) { extracted ->
                if (currentItem?.key == boundKey) {
                    currentDominantColor = extracted
                    if (root.hasFocus()) {
                        updateFocusVisual(true)
                    }
                }
            }
        } else if (notifyIfCachedAndFocused && root.hasFocus()) {
            updateFocusVisual(true)
        }
    }

    fun bind(
        item: ModernCarouselItem,
        cardWidthPx: Int,
        cardHeightPx: Int,
        cornerRadiusPx: Float,
        showLabels: Boolean
    ) {
        val cwPayload = item.payload as? ModernPayload.ContinueWatching
        val rawCandidateUrl = item.imageUrl ?: item.heroPreview.poster ?: item.heroPreview.backdrop
        val hasLoadableImage = !rawCandidateUrl.isNullOrBlank() && !rawCandidateUrl.trim().isPlaceholder()
        val imageUrl = if (hasLoadableImage) rawCandidateUrl else null
        val fallbackUrl = (cwPayload?.fallbackImageUrl ?: item.metaPreview?.rawPosterUrl)
            ?.takeIf { !it.isBlank() && !it.trim().isPlaceholder() }
        val shouldBlur = false
        val colorCacheKey = imageUrl ?: item.key
        val wPx = cardWidthPx.coerceAtLeast(1)
        val hPx = cardHeightPx.coerceAtLeast(1)
        val sameImageRequest = hasLoadableImage &&
            currentItem?.key == item.key &&
            boundImageUrl == imageUrl &&
            boundFallbackUrl == fallbackUrl &&
            boundWidthPx == wPx &&
            boundHeightPx == hPx &&
            boundBlurred == shouldBlur &&
            (posterImage.drawable != null || imageDisposable?.isDisposed == false)

        val previousKey = currentItem?.key
        if (previousKey != item.key && (isBackdropExpanded || widthAnimator != null || activeTrailerOwnerKey != null)) {
            resetExpandedStateImmediate()
        }
        lastBoundCardWidthPx = cardWidthPx
        lastBoundCardHeightPx = cardHeightPx

        currentItem = item
        updateCornerRadius(cornerRadiusPx)

        if (!sameImageRequest) {
            lastLoadedColorKey = null
        }

        val cachedColor = LeanbackColorEngine.getCachedColor(colorCacheKey)
        currentDominantColor = cachedColor ?: LeanbackColorEngine.defaultFallbackColor

        // Set dimensions (preserve expanded width if this exact focused item is expanded)
        val catalogPayload = item.payload as? ModernPayload.Catalog
        val shouldStayExpanded = isBackdropExpanded &&
            adapter.backdropExpandEnabled &&
            catalogPayload != null &&
            catalogPayload.focusKey == adapter.expandedCatalogFocusKey
        val desiredWidthPx = if (shouldStayExpanded) {
            LeanbackCardExpandSpec.computeExpandedCardWidthPx(cardWidthPx, cardHeightPx, adapter.useLandscapePosters)
        } else {
            if (isBackdropExpanded) {
                resetExpandedStateImmediate()
            }
            cardWidthPx
        }
        applyWidthPx(desiredWidthPx, cardHeightPx, fromBind = true)

        // Title, typography & accessibility description
        val style = adapter.themeStyle
        style.typeface?.let { tf ->
            if (titleText != null && titleText.typeface !== tf) titleText.typeface = tf
            if (fallbackTitleText != null && fallbackTitleText.typeface !== tf) fallbackTitleText.typeface = tf
        }
        fallbackTitleText?.setTextColor(style.titleColor)
        if (showLabels && titleText != null && item.title.isNotBlank()) {
            if (titleText.visibility != View.VISIBLE) {
                titleText.visibility = View.VISIBLE
            }
            titleText.setTextColor(style.titleColor)
            if (titleText.text?.toString() != item.title) {
                titleText.text = item.title
            }
        } else if (titleText != null && titleText.visibility != View.GONE) {
            titleText.visibility = View.GONE
        }

        // Watched badge (hidden for placeholder items)
        val isPlaceholderItem = item.imageUrl?.trim()?.isPlaceholder() == true ||
            (item.payload as? ModernPayload.Catalog)?.itemId?.startsWith("__placeholder_") == true
        val isWatched = !isPlaceholderItem &&
            item.metaPreview?.let { adapter.isCatalogItemWatched(it) } == true
        applyWatchedBadgeState(isWatched, item)

        // Collection folder emoji cover when no artwork image is available
        val folderEmoji = (item.payload as? ModernPayload.CollectionFolder)
            ?.coverEmoji
            ?.takeIf { imageUrl == null && it.isNotBlank() }
        if (emojiCoverView != null) {
            if (folderEmoji != null) {
                if (emojiCoverView.text?.toString() != folderEmoji) {
                    emojiCoverView.text = folderEmoji
                }
                emojiCoverView.setOverlayVisible(true)
            } else {
                emojiCoverView.setOverlayVisible(false)
            }
        }

        val shouldShowFallbackTitle = !isPlaceholderItem &&
            folderEmoji == null &&
            !showLabels &&
            item.title.isNotBlank()

        // Progress bar for Continue Watching
        if (progressBar != null && lastProgressAccentColor != style.accentColor) {
            progressBar.progressDrawable = PillProgressBarDrawable.create(
                heightPx = progressBarHeightPx,
                progressColor = style.accentColor
            )
            lastProgressAccentColor = style.accentColor
        }
        val progressItem = cwPayload?.item as? ContinueWatchingItem.InProgress
        if (progressItem != null && progressBar != null) {
            progressBar.setOverlayVisible(true)
            val pct = progressItem.progress.progressPercent?.toInt()
                ?: if (progressItem.progress.duration > 0) {
                    ((progressItem.progress.position.toFloat() / progressItem.progress.duration) * 100).toInt()
                } else 0
            progressBar.progress = pct.coerceIn(0, 100)
        } else {
            progressBar?.setOverlayVisible(false)
        }

        // Static expanded-style Clearlogo overlay for Home Continue Watching / Upcoming cards
        if (cwPayload != null) {
            if (previousKey != item.key) {
                logoLoadFailed = false
                boundLogoUrl = null
                logoDisposable?.dispose()
                logoDisposable = null
                expandedLogoImage?.setImageDrawable(null)
            }
            isStaticCwOverlayActive = cwPayload.showClearlogoOverlay
            val progressOffsetPx = if (progressItem != null) {
                (progressBarHeightPx + TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, 5f, root.resources.displayMetrics)).toInt()
            } else {
                0
            }
            updateExpandedOverlayVisibility(
                item = item,
                showOverlay = cwPayload.showClearlogoOverlay,
                logoUrl = cwPayload.item.logoUrl ?: item.heroPreview.logo,
                expandedWidthPx = wPx,
                cardHeightPx = hPx,
                bottomOffsetPx = progressOffsetPx,
                requireExpandedState = false
            )
        } else {
            if (isStaticCwOverlayActive && !shouldStayExpanded) {
                hideExpandedVisuals()
            }
        }

        // Image loading via unified LeanbackArtworkLoader (matches CustomPoster FALLBACK_URL_KEY fast-path)
        if (imageUrl != null) {
            if (!sameImageRequest) {
                fallbackTitleText?.setOverlayVisible(false)
                val boundKey = item.key
                val boundColorKey = colorCacheKey
                boundImageUrl = imageUrl
                boundFallbackUrl = fallbackUrl
                boundWidthPx = wPx
                boundHeightPx = hPx
                boundBlurred = shouldBlur
                imageDisposable?.dispose()
                var hitMemoryCache = false
                imageDisposable = LeanbackArtworkLoader.loadIntoImageView(
                    imageView = posterImage,
                    imageUrl = imageUrl,
                    fallbackUrl = fallbackUrl,
                    widthPx = wPx,
                    heightPx = hPx,
                    blurred = shouldBlur,
                    isCollectionCover = item.payload is ModernPayload.CollectionFolder,
                    priority = adapter.visiblePosterPriority(),
                    isStillBound = { currentItem?.key == boundKey },
                    onCacheHit = { result ->
                        hitMemoryCache = true
                        hidePlaceholderBackground()
                        fallbackTitleText?.setOverlayVisible(false)
                        if (root.hasFocus() || bindingAdapterPosition == 0) {
                            resolveCardColorFromImage(
                                result = result,
                                boundKey = boundKey,
                                boundColorKey = boundColorKey,
                                notifyIfCachedAndFocused = false
                            )
                        }
                    },
                    onAsyncSuccess = { result ->
                        hidePlaceholderBackground()
                        fallbackTitleText?.setOverlayVisible(false)
                        if (root.hasFocus() || bindingAdapterPosition == 0) {
                            resolveCardColorFromImage(
                                result = result,
                                boundKey = boundKey,
                                boundColorKey = boundColorKey,
                                notifyIfCachedAndFocused = true
                            )
                        }
                    },
                    onAsyncError = {
                        boundImageUrl = null
                        ensurePlaceholderBackground()
                        if (shouldShowFallbackTitle && fallbackTitleText != null) {
                            if (fallbackTitleText.text?.toString() != item.title) {
                                fallbackTitleText.text = item.title
                            }
                            fallbackTitleText.setOverlayVisible(true)
                        }
                    }
                )
                if (!hitMemoryCache) {
                    posterImage.setImageDrawable(null)
                    ensurePlaceholderBackground()
                }
            }
        } else {
            imageDisposable?.dispose()
            imageDisposable = null
            boundImageUrl = null
            boundFallbackUrl = null
            boundWidthPx = 0
            boundHeightPx = 0
            boundBlurred = false
            lastLoadedColorKey = null
            posterImage.setImageDrawable(null)
            ensurePlaceholderBackground()
            if (shouldShowFallbackTitle && fallbackTitleText != null) {
                if (fallbackTitleText.text?.toString() != item.title) {
                    fallbackTitleText.text = item.title
                }
                fallbackTitleText.setOverlayVisible(true)
            } else {
                fallbackTitleText?.setOverlayVisible(false)
            }
        }

        // Sync focus visual to current focus state when bound or recycled
        val gridView = adapter.attachedRecyclerView as? ModernInteropHorizontalGridView
        val mayTakeFocus = gridView?.mayTakeFocus() != false
        val isRowFocused = mayTakeFocus && gridView?.hasFocus() == true
        val isScrollingOrHolding = gridView?.isHoldingHorizontalKey == true ||
            (gridView != null && gridView.scrollState != RecyclerView.SCROLL_STATE_IDLE)
        val targetPos = gridView?.selectedPosition?.coerceAtLeast(0) ?: 0
        val isCurrentSelectedPos = isRowFocused && bindingAdapterPosition != RecyclerView.NO_POSITION && bindingAdapterPosition == targetPos

        if (mayTakeFocus && (root.hasFocus() || (isCurrentSelectedPos && !isScrollingOrHolding))) {
            if (!root.hasFocus()) {
                root.requestFocus()
            }
            updateFocusVisual(true)
            val catalogFocusKey = (item.payload as? ModernPayload.Catalog)?.focusKey
            if (adapter.backdropExpandEnabled &&
                catalogFocusKey != null &&
                catalogFocusKey == adapter.expandedCatalogFocusKey
            ) {
                applyExpandedState(
                    expanded = true,
                    animated = false,
                    trailerUrl = adapter.expandedTrailerUrl,
                    trailerAudioUrl = adapter.expandedTrailerAudioUrl
                )
            }
        } else {
            if (!mayTakeFocus && root.hasFocus()) {
                root.clearFocus()
            }
            if (isBackdropExpanded) {
                resetExpandedStateImmediate()
            }
            updateFocusVisual(false)
        }
    }

    internal fun applyWatchedBadgeState(isWatched: Boolean, item: ModernCarouselItem? = currentItem) {
        if (watchedBadgeView != null) {
            watchedBadgeView.setOverlayVisible(isWatched)
            if (isWatched) {
                (watchedBadgeView.background as? GradientDrawable)?.setColor(adapter.themeStyle.accentColor)
            }
        }
        if (item != null) {
            root.contentDescription = buildString {
                append(item.title)
                if (!item.subtitle.isNullOrBlank()) {
                    if (isNotEmpty()) append(", ")
                    append(item.subtitle)
                }
                if (isWatched) {
                    if (isNotEmpty()) append(", ")
                    append("Watched")
                }
            }.ifBlank { null }
        }
    }

    fun unbind() {
        resetExpandedStateImmediate()
        root.animate().cancel()
        root.scaleX = 1.0f
        root.scaleY = 1.0f
        root.contentDescription = null
        titleText?.isSelected = false
        watchedBadgeView?.setOverlayVisible(false)
        emojiCoverView?.setOverlayVisible(false)
        fallbackTitleText?.setOverlayVisible(false)
        progressBar?.setOverlayVisible(false)
        isStaticCwOverlayActive = false
        imageDisposable?.dispose()
        imageDisposable = null
        currentItem = null
        boundImageUrl = null
        boundFallbackUrl = null
        boundWidthPx = 0
        boundHeightPx = 0
        boundBlurred = false
        lastLoadedColorKey = null
        posterImage.setImageDrawable(null)
        cardContainer.foreground = null
        ensurePlaceholderBackground()
    }
}

class LeanbackRowAdapter(
    var cardWidthPx: Int,
    var cardHeightPx: Int,
    var cornerRadiusPx: Float,
    var showLabels: Boolean,
    var animationsEnabled: () -> Boolean,
    var onItemFocused: (Int, ModernCarouselItem) -> Unit,
    var onItemClick: (ModernCarouselItem) -> Unit,
    var onItemLongClick: (ModernCarouselItem) -> Unit,
    onLoadMore: () -> Unit,
    var themeStyle: LeanbackThemeStyle = LeanbackThemeStyle.Default,
    var isCatalogItemWatched: (MetaPreview) -> Boolean = { false },
    var blurUnwatchedEpisodes: Boolean = false
) : RecyclerView.Adapter<LeanbackCardViewHolder>() {

    private var lastLoadMoreTimestampMs = 0L
    private var rawOnLoadMore: () -> Unit = onLoadMore
    private val debouncedLoadMore: () -> Unit = {
        val now = SystemClock.uptimeMillis()
        if (now - lastLoadMoreTimestampMs >= 250L) {
            lastLoadMoreTimestampMs = now
            rawOnLoadMore()
        }
    }

    var onLoadMore: () -> Unit
        get() = debouncedLoadMore
        set(value) {
            rawOnLoadMore = value
        }

    private var items: List<ModernCarouselItem> = emptyList()
    private var watchedStates: BooleanArray = BooleanArray(0)
    internal var lastWatchedMaskHash: Int = 0
    private var pendingItems: List<ModernCarouselItem>? = null
    private var pendingApplyPosted: Boolean = false
    private var pendingFocusedPosition: Int = RecyclerView.NO_POSITION
    private var pendingFocusedItem: ModernCarouselItem? = null
    private var lastDispatchedFocusedPosition: Int = RecyclerView.NO_POSITION
    private var lastDispatchedFocusedKey: String? = null
    private var lastHorizontalPrefetchPosition: Int = RecyclerView.NO_POSITION
    var isSubmittingItems: Boolean = false
        private set

    var backdropExpandEnabled: Boolean = false
    var useLandscapePosters: Boolean = false
    var alwaysShowLandscapeClearlogo: Boolean = false
    var playTrailerInExpandedCard: Boolean = false
    var trailerMuted: Boolean = true
    var expandedTrailerHost: LeanbackExpandedTrailerHost? = null
    var enrichedPreviewsProvider: () -> Map<String, MetaPreview> = { emptyMap() }
    var imageViewport: HomePosterViewport? = null
    var rowIndex: Int = 0

    internal fun visiblePosterPriority(): HomePosterPriority? =
        imageViewport?.let { HomePosterPriority(viewport = it, row = rowIndex, prefetch = false) }

    internal fun backgroundPosterPriority(): HomePosterPriority? =
        imageViewport?.let { HomePosterPriority(viewport = it, row = rowIndex, prefetch = true) }

    internal fun isHomeStartCalmActive(): Boolean =
        HomeStartCalm.active(visibleLoading = (imageViewport?.visibleRequests?.get() ?: 0) > 0)
    var onExpandedTrailerEnded: () -> Unit = {}

    var expandedCatalogFocusKey: String? = null
        private set
    var expandedTrailerUrl: String? = null
        private set
    var expandedTrailerAudioUrl: String? = null
        private set

    val hasExpandedCard: Boolean
        get() {
            val rv = attachedRecyclerView ?: return false
            for (i in 0 until rv.childCount) {
                val vh = rv.getChildViewHolder(rv.getChildAt(i)) as? LeanbackCardViewHolder ?: continue
                if (vh.isBackdropExpanded) return true
            }
            return false
        }

    private var animatingWidthCount: Int = 0

    internal fun onCardWidthAnimationChanged(active: Boolean) {
        animatingWidthCount = if (active) {
            animatingWidthCount + 1
        } else {
            (animatingWidthCount - 1).coerceAtLeast(0)
        }
    }

    val hasAnimatingWidthCard: Boolean
        get() = animatingWidthCount > 0

    fun findExpandedOrAnimatingHolder(): LeanbackCardViewHolder? {
        val rv = attachedRecyclerView ?: return null
        for (i in 0 until rv.childCount) {
            val vh = rv.getChildViewHolder(rv.getChildAt(i)) as? LeanbackCardViewHolder ?: continue
            if (vh.isBackdropExpanded || vh.isAnimatingWidth) return vh
        }
        return null
    }

    fun updateExpandedCardState(
        expandedFocusKey: String?,
        trailerUrl: String?,
        trailerAudioUrl: String?
    ) {
        expandedCatalogFocusKey = if (backdropExpandEnabled) expandedFocusKey else null
        expandedTrailerUrl = if (playTrailerInExpandedCard) trailerUrl else null
        expandedTrailerAudioUrl = if (playTrailerInExpandedCard) trailerAudioUrl else null

        val rv = attachedRecyclerView ?: return
        val targetKey = expandedCatalogFocusKey
        val grid = rv as? ModernInteropHorizontalGridView
        val allowAnimatedCollapse = animationsEnabled() &&
            grid?.isHoldingHorizontalKey != true &&
            (grid == null || grid.scrollState == RecyclerView.SCROLL_STATE_IDLE)
        for (i in 0 until rv.childCount) {
            val child = rv.getChildAt(i) ?: continue
            val vh = rv.getChildViewHolder(child) as? LeanbackCardViewHolder ?: continue
            val pos = vh.bindingAdapterPosition
            val item = if (pos in items.indices) items[pos] else null
            val itemFocusKey = (item?.payload as? ModernPayload.Catalog)?.focusKey
            val shouldExpand = targetKey != null &&
                backdropExpandEnabled &&
                itemFocusKey == targetKey &&
                vh.root.hasFocus()
            if (shouldExpand) {
                vh.applyExpandedState(
                    expanded = true,
                    animated = true,
                    trailerUrl = expandedTrailerUrl,
                    trailerAudioUrl = expandedTrailerAudioUrl
                )
            } else if (vh.isBackdropExpanded) {
                vh.applyExpandedState(expanded = false, animated = allowAnimatedCollapse)
            }
        }
    }

    fun collapseExpandedCard(animated: Boolean, notifyRing: Boolean = true) {
        val prevKey = expandedCatalogFocusKey
        expandedCatalogFocusKey = null
        expandedTrailerUrl = null
        expandedTrailerAudioUrl = null
        if (prevKey != null) {
            expandedTrailerHost?.detach(prevKey)
        }
        val rv = attachedRecyclerView ?: return
        for (i in 0 until rv.childCount) {
            val child = rv.getChildAt(i) ?: continue
            val vh = rv.getChildViewHolder(child) as? LeanbackCardViewHolder ?: continue
            if (vh.isBackdropExpanded || (!animated && vh.isAnimatingWidth)) {
                if (animated && animationsEnabled()) {
                    vh.collapseToBaseWidth(animated = true)
                } else {
                    vh.resetExpandedStateImmediate()
                    if (notifyRing && vh.root.hasFocus()) {
                        val baseW = vh.currentEffectiveCardWidthPx()
                        val baseH = vh.currentEffectiveCardHeightPx()
                        (rv as? ModernInteropHorizontalGridView)?.notifyFocusedCardBoundsChanged(
                            cardContainer = vh.cardContainer,
                            isAnimatingWidth = false,
                            isExpandedCard = false,
                            dominantColor = vh.currentDominantColor,
                            explicitCardWidthPx = baseW,
                            explicitCardHeightPx = baseH,
                            bufferCardWidthPx = baseW
                        )
                    }
                }
            }
        }
    }

    fun collapseExpandedCardImmediate(notifyRing: Boolean = true) {
        collapseExpandedCard(animated = false, notifyRing = notifyRing)
    }

    fun getItem(position: Int): ModernCarouselItem? = items.getOrNull(position)

    fun dispatchItemFocused(position: Int, item: ModernCarouselItem) {
        if (position !in items.indices) return
        val gridView = attachedRecyclerView as? ModernInteropHorizontalGridView
        if (gridView?.isHoldingHorizontalKey == true) {
            pendingFocusedPosition = position
            pendingFocusedItem = item
            return
        }
        pendingFocusedPosition = RecyclerView.NO_POSITION
        pendingFocusedItem = null
        lastDispatchedFocusedPosition = position
        lastDispatchedFocusedKey = item.key
        onItemFocused(position, item)
    }

    fun clearPendingFocusedItem() {
        pendingFocusedPosition = RecyclerView.NO_POSITION
        pendingFocusedItem = null
    }

    /**
     * Records the target landing index produced by continuous horizontal VSync glide so
     * [flushPendingFocusedItem] always notifies Compose/Hero once on release even though
     * intermediate cards never called `requestFocus()`.
     */
    fun recordPendingFocusedPosition(position: Int) {
        if (position in items.indices) {
            pendingFocusedPosition = position
            pendingFocusedItem = items[position]
        }
    }

    fun flushPendingFocusedItem() {
        val pos = pendingFocusedPosition
        val pending = pendingFocusedItem
        pendingFocusedPosition = RecyclerView.NO_POSITION
        pendingFocusedItem = null
        if (pos in items.indices) {
            val resolvedItem = items[pos]
            if (pos != lastDispatchedFocusedPosition || resolvedItem.key != lastDispatchedFocusedKey) {
                lastDispatchedFocusedPosition = pos
                lastDispatchedFocusedKey = resolvedItem.key
                onItemFocused(pos, resolvedItem)
            }
            return
        }
        if (pending != null) {
            val relocatedPos = items.indexOfFirst { it.key == pending.key }
            if (relocatedPos >= 0) {
                val resolvedItem = items[relocatedPos]
                if (relocatedPos != lastDispatchedFocusedPosition || resolvedItem.key != lastDispatchedFocusedKey) {
                    lastDispatchedFocusedPosition = relocatedPos
                    lastDispatchedFocusedKey = resolvedItem.key
                    onItemFocused(relocatedPos, resolvedItem)
                }
                return
            }
        }
        val gridView = attachedRecyclerView as? ModernInteropHorizontalGridView
        val selectedPos = gridView?.selectedPosition ?: RecyclerView.NO_POSITION
        if (selectedPos in items.indices && gridView?.hasFocus() == true && gridView.mayTakeFocus()) {
            val selectedItem = items[selectedPos]
            if (selectedPos != lastDispatchedFocusedPosition || selectedItem.key != lastDispatchedFocusedKey) {
                lastDispatchedFocusedPosition = selectedPos
                lastDispatchedFocusedKey = selectedItem.key
                onItemFocused(selectedPos, selectedItem)
            }
        }
    }

    private fun resolveItemWatchedState(item: ModernCarouselItem): Boolean {
        val isPlaceholderItem = item.imageUrl?.trim()?.isPlaceholder() == true ||
            (item.payload as? ModernPayload.Catalog)?.itemId?.startsWith("__placeholder_") == true
        return !isPlaceholderItem && item.metaPreview?.let { isCatalogItemWatched(it) } == true
    }

    /**
     * Synchronizes watched badges in-place when [isCatalogItemWatched] changes for any item
     * even if the [ModernCarouselItem] list reference itself has not changed.
     * Returns the adapter positions whose watched state changed.
     */
    fun syncWatchedStateChanges(targetList: List<ModernCarouselItem> = items): List<Int> {
        val size = targetList.size
        if (size == 0) {
            if (watchedStates.isNotEmpty()) watchedStates = BooleanArray(0)
            return emptyList()
        }
        val oldStates = watchedStates
        if (oldStates.size != size) {
            watchedStates = BooleanArray(size) { resolveItemWatchedState(targetList[it]) }
            return emptyList()
        }
        var changedPositions: MutableList<Int>? = null
        val rv = attachedRecyclerView
        for (i in 0 until size) {
            val item = targetList[i]
            val nowWatched = resolveItemWatchedState(item)
            if (oldStates[i] != nowWatched) {
                oldStates[i] = nowWatched
                if (changedPositions == null) {
                    changedPositions = ArrayList(4)
                }
                changedPositions.add(i)
                val liveVh = rv?.findViewHolderForAdapterPosition(i) as? LeanbackCardViewHolder
                if (liveVh != null) {
                    liveVh.applyWatchedBadgeState(nowWatched, item)
                } else if (rv != null && (rv.isComputingLayout || rv.isInLayout)) {
                    val changedIndex = i
                    rv.post {
                        if (attachedRecyclerView === rv && changedIndex in items.indices) {
                            notifyItemChanged(changedIndex)
                        }
                    }
                } else {
                    notifyItemChanged(i)
                }
            }
        }
        return changedPositions ?: emptyList()
    }

    fun updateConfig(
        newWidthPx: Int,
        newHeightPx: Int,
        newRadiusPx: Float,
        newShowLabels: Boolean,
        newThemeStyle: LeanbackThemeStyle = themeStyle,
        newBlurUnwatchedEpisodes: Boolean = blurUnwatchedEpisodes
    ) {
        val changed = cardWidthPx != newWidthPx ||
            cardHeightPx != newHeightPx ||
            cornerRadiusPx != newRadiusPx ||
            showLabels != newShowLabels ||
            themeStyle != newThemeStyle ||
            blurUnwatchedEpisodes != newBlurUnwatchedEpisodes
        if (changed) {
            cardWidthPx = newWidthPx
            cardHeightPx = newHeightPx
            cornerRadiusPx = newRadiusPx
            showLabels = newShowLabels
            themeStyle = newThemeStyle
            blurUnwatchedEpisodes = newBlurUnwatchedEpisodes
            if (items.isNotEmpty()) {
                val rv = attachedRecyclerView
                if (rv != null && (rv.isComputingLayout || rv.isInLayout)) {
                    rv.post {
                        if (attachedRecyclerView === rv && items.isNotEmpty()) {
                            notifyItemRangeChanged(0, items.size)
                        }
                    }
                } else {
                    notifyItemRangeChanged(0, items.size)
                }
            }
        }
    }

    var attachedRecyclerView: RecyclerView? = null

    override fun onAttachedToRecyclerView(recyclerView: RecyclerView) {
        super.onAttachedToRecyclerView(recyclerView)
        attachedRecyclerView = recyclerView
        scheduleInitialEdgePrefetch(recyclerView, items)
    }

    override fun onDetachedFromRecyclerView(recyclerView: RecyclerView) {
        collapseExpandedCardImmediate()
        super.onDetachedFromRecyclerView(recyclerView)
        if (attachedRecyclerView === recyclerView) {
            attachedRecyclerView = null
            pendingApplyPosted = false
        }
    }

    private fun hasSameCardVisuals(a: ModernCarouselItem, b: ModernCarouselItem): Boolean {
        if (a === b) return true
        if (a.key != b.key || a.title != b.title || a.subtitle != b.subtitle || a.imageUrl != b.imageUrl) return false
        if (a.heroPreview.poster != b.heroPreview.poster ||
            a.heroPreview.backdrop != b.heroPreview.backdrop ||
            a.heroPreview.logo != b.heroPreview.logo ||
            a.heroPreview.secondaryHighlightText != b.heroPreview.secondaryHighlightText
        ) return false
        if (a.metaPreview?.rawPosterUrl != b.metaPreview?.rawPosterUrl) return false
        val cwA = (a.payload as? ModernPayload.ContinueWatching)?.item
        val cwB = (b.payload as? ModernPayload.ContinueWatching)?.item
        if (cwA != cwB) return false
        return true
    }

    private fun itemsMatchVisuals(a: List<ModernCarouselItem>, b: List<ModernCarouselItem>, count: Int): Boolean {
        for (i in 0 until count) {
            if (!hasSameCardVisuals(a[i], b[i])) return false
        }
        return true
    }

    fun submitItems(newItems: List<ModernCarouselItem>) {
        if (items === newItems) {
            syncWatchedStateChanges(items)
            return
        }
        if (items.size == newItems.size && itemsMatchVisuals(items, newItems, items.size)) {
            items = newItems
            pendingItems = null
            syncWatchedStateChanges(newItems)
            return
        }

        val rv = attachedRecyclerView
        val isHoldingHorizontal = (rv as? ModernInteropHorizontalGridView)?.isHoldingHorizontalKey == true
        if (rv != null && (rv.isComputingLayout || rv.isInLayout || rv.scrollState != RecyclerView.SCROLL_STATE_IDLE || isHoldingHorizontal)) {
            pendingItems = newItems
            return
        }
        pendingItems = null
        applyItems(newItems)
    }

    fun onScrollSettled() {
        flushPendingFocusedItem()
        lastHorizontalPrefetchPosition = RecyclerView.NO_POSITION
        val rv = attachedRecyclerView
        if (rv != null) {
            val mayTakeFocus = (rv as? ModernInteropHorizontalGridView)?.mayTakeFocus() != false
            for (i in 0 until rv.childCount) {
                val child = rv.getChildAt(i)
                val vh = rv.getChildViewHolder(child) as? LeanbackCardViewHolder ?: continue
                if (vh.itemView.hasFocus()) {
                    if (mayTakeFocus) {
                        vh.updateFocusVisual(true)
                    } else {
                        vh.itemView.clearFocus()
                        vh.updateFocusVisual(false)
                    }
                }
                if (vh.posterImage.drawable == null && vh.imageDisposable == null) {
                    val pos = rv.getChildAdapterPosition(child)
                    if (pos != RecyclerView.NO_POSITION && pos in items.indices) {
                        val item = items[pos]
                        val rawUrl = item.imageUrl ?: item.heroPreview.poster ?: item.heroPreview.backdrop
                        if (!rawUrl.isNullOrBlank() && !rawUrl.trim().isPlaceholder()) {
                            onBindViewHolder(vh, pos)
                        }
                    }
                }
            }
        }
        val pending = pendingItems
        if (pending != null) {
            pendingItems = null
            applyItems(pending)
        }
        val settledRv = attachedRecyclerView
        if (settledRv != null && settledRv.isAttachedToWindow && hasRealItems(items)) {
            prefetchFromVisibleRange(settledRv.context)
        }
    }

    private fun scheduleFlushPendingItems(rv: RecyclerView) {
        if (pendingApplyPosted) return
        pendingApplyPosted = true
        rv.post {
            pendingApplyPosted = false
            if (attachedRecyclerView !== rv) return@post
            if (rv.isComputingLayout || rv.isInLayout) {
                scheduleFlushPendingItems(rv)
                return@post
            }
            if (rv.scrollState != RecyclerView.SCROLL_STATE_IDLE) return@post
            val pending = pendingItems ?: return@post
            pendingItems = null
            applyItems(pending)
        }
    }

    private fun applyItems(newItems: List<ModernCarouselItem>) {
        val rv = attachedRecyclerView
        if (rv != null && (rv.isComputingLayout || rv.isInLayout)) {
            // Defer updating `items` until RecyclerView finishes layout so getItemCount() stays consistent.
            pendingItems = newItems
            scheduleFlushPendingItems(rv)
            return
        }

        val oldItems = items
        val oldSize = oldItems.size
        val newSize = newItems.size
        items = newItems
        watchedStates = BooleanArray(newSize) { resolveItemWatchedState(newItems[it]) }
        applyItemsInternal(oldItems, oldSize, newSize, newItems)
    }

    private fun applyItemsInternal(
        oldItems: List<ModernCarouselItem>,
        oldSize: Int,
        newSize: Int,
        newItems: List<ModernCarouselItem>
    ) {
        val rv = attachedRecyclerView as? ModernInteropHorizontalGridView
        val hadFocus = rv?.hasFocus() == true
        val prevSelectedPos = rv?.selectedPosition?.coerceAtLeast(0) ?: 0

        val plan = computeLeanbackUpdatePlan(
            oldItems = oldItems,
            newItems = newItems,
            keyOf = { it.key },
            visualsMatch = ::hasSameCardVisuals
        )
        if (plan is LeanbackUpdatePlan.NoOp) return

        try {
            isSubmittingItems = true
            when (plan) {
                is LeanbackUpdatePlan.NoOp -> Unit
                is LeanbackUpdatePlan.InPlaceChanges -> {
                    val positions = plan.changedPositions
                    for (i in positions.indices) {
                        notifyItemChanged(positions[i])
                    }
                }
                is LeanbackUpdatePlan.AppendAndChange -> {
                    notifyItemRangeInserted(plan.insertStart, plan.insertCount)
                    val positions = plan.changedPrefixPositions
                    for (i in positions.indices) {
                        notifyItemChanged(positions[i])
                    }
                }
                is LeanbackUpdatePlan.MyersDiff -> {
                    try {
                        val diffResult = DiffUtil.calculateDiff(object : DiffUtil.Callback() {
                            override fun getOldListSize(): Int = oldSize
                            override fun getNewListSize(): Int = newSize
                            override fun areItemsTheSame(oldItemPosition: Int, newItemPosition: Int): Boolean {
                                return oldItems[oldItemPosition].key == newItems[newItemPosition].key
                            }
                            override fun areContentsTheSame(oldItemPosition: Int, newItemPosition: Int): Boolean {
                                return hasSameCardVisuals(oldItems[oldItemPosition], newItems[newItemPosition])
                            }
                        }, false)
                        diffResult.dispatchUpdatesTo(this)
                    } catch (_: Exception) {
                        notifyDataSetChanged()
                    }
                }
                is LeanbackUpdatePlan.FullReset -> {
                    notifyDataSetChanged()
                }
            }
        } finally {
            isSubmittingItems = false
        }

        // Placeholder-to-Data Focus Guard
        if (hadFocus && newItems.isNotEmpty()) {
            rv.post {
                val focusedChild = rv.findFocus()
                val cardStillHasFocus = focusedChild != null && focusedChild !== rv
                if (rv.isAttachedToWindow && !cardStillHasFocus && rv.mayTakeFocus() && items.isNotEmpty()) {
                    val liveTarget = rv.activePendingTargetPosition()
                        .takeIf { it != RecyclerView.NO_POSITION }
                        ?: rv.selectedPosition.takeIf { it >= 0 }
                        ?: prevSelectedPos
                    val safePos = liveTarget.coerceIn(0, items.lastIndex)
                    rv.setSelectedPosition(safePos)
                    val vh = rv.findViewHolderForAdapterPosition(safePos)
                    if (vh != null) {
                        vh.itemView.requestFocus()
                        (vh as? LeanbackCardViewHolder)?.updateFocusVisual(true)
                    } else {
                        rv.post {
                            val deferredFocusedChild = rv.findFocus()
                            val deferredCardHasFocus = deferredFocusedChild != null && deferredFocusedChild !== rv
                            if (rv.isAttachedToWindow && !deferredCardHasFocus && rv.mayTakeFocus() && items.isNotEmpty()) {
                                val deferredPos = (rv.activePendingTargetPosition()
                                    .takeIf { it != RecyclerView.NO_POSITION }
                                    ?: rv.selectedPosition.takeIf { it >= 0 }
                                    ?: safePos)
                                    .coerceIn(0, items.lastIndex)
                                val deferredVh = rv.findViewHolderForAdapterPosition(deferredPos)
                                deferredVh?.itemView?.requestFocus()
                                (deferredVh as? LeanbackCardViewHolder)?.updateFocusVisual(true)
                                rv.ensureChildFocusAndRing(targetPos = deferredPos, animated = false)
                            }
                        }
                    }
                    rv.ensureChildFocusAndRing(targetPos = safePos, animated = false)
                }
            }
        }

        val hostRv = attachedRecyclerView
        if (!isHomeStartCalmActive() &&
            newItems.size > 1 && hasRealItems(newItems) && hostRv != null && hostRv.isAttachedToWindow &&
            (hostRv.hasFocus() || LeanbackArtworkLoader.isRowNearViewport(hostRv))
        ) {
            val (firstVisible, lastVisible) = LeanbackArtworkLoader.resolveVisibleBounds(hostRv)
            if (lastVisible < 0 || firstVisible > 0 || newItems.size > lastVisible + 1) {
                hostRv.post {
                    if (isHomeStartCalmActive()) return@post
                    if (attachedRecyclerView === hostRv && hostRv.isAttachedToWindow && hasRealItems(items)) {
                        prefetchFromVisibleRange(hostRv.context)
                    }
                }
            }
        }
    }

    override fun getItemCount(): Int = items.size

    override fun getItemViewType(position: Int): Int = LeanbackPoolManager.VIEW_TYPE_MODERN_CARD

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): LeanbackCardViewHolder {
        val context = parent.context
        val metrics = context.resources.displayMetrics

        val root = FocusIsolatedRootLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            clipChildren = false
            clipToPadding = false
            layoutParams = ViewGroup.LayoutParams(cardWidthPx, ViewGroup.LayoutParams.WRAP_CONTENT)
        }

        val cardContainer = FrameLayout(context).apply {
            layoutParams = LinearLayout.LayoutParams(cardWidthPx, cardHeightPx)
            clipToOutline = false
            clipChildren = false
        }

        val mediaClipContainer = FrameLayout(context).apply {
            layoutParams = FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT,
                FrameLayout.LayoutParams.MATCH_PARENT
            )
            clipChildren = true
            clipToOutline = true
        }

        val posterImage = FixedSizePosterImageView(context).apply {
            layoutParams = FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT,
                FrameLayout.LayoutParams.MATCH_PARENT
            )
            scaleType = ImageView.ScaleType.CENTER_CROP
        }
        mediaClipContainer.addView(posterImage)

        val emojiCoverView = TextView(context).apply {
            layoutParams = FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.WRAP_CONTENT,
                FrameLayout.LayoutParams.WRAP_CONTENT,
                Gravity.CENTER
            )
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 32f)
            gravity = Gravity.CENTER
            visibility = View.INVISIBLE
        }
        mediaClipContainer.addView(emojiCoverView)

        val badgeSizePx = TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, 22f, metrics).toInt()
        val badgeMarginPx = TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, 6f, metrics).toInt()
        val watchedBadgeView = TextView(context).apply {
            layoutParams = FrameLayout.LayoutParams(badgeSizePx, badgeSizePx).apply {
                gravity = Gravity.TOP or Gravity.START
                marginStart = badgeMarginPx
                marginEnd = badgeMarginPx
                topMargin = badgeMarginPx
            }
            background = GradientDrawable().apply {
                shape = GradientDrawable.OVAL
                setColor(themeStyle.accentColor)
            }
            text = "\u2713"
            setTextColor(Color.WHITE)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
            setTypeface(null, Typeface.BOLD)
            gravity = Gravity.CENTER
            visibility = View.INVISIBLE
        }
        mediaClipContainer.addView(watchedBadgeView)

        val pbHeightPx = TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, 3.5f, metrics)
        val progressBar = ProgressBar(context, null, android.R.attr.progressBarStyleHorizontal).apply {
            val h = pbHeightPx.toInt().coerceAtLeast(2)
            val horizMargin = (cornerRadiusPx * 0.75f).toInt().coerceAtLeast(6)
            val bMargin = TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, 4f, metrics).toInt()
            layoutParams = FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT,
                h
            ).apply {
                gravity = Gravity.BOTTOM
                marginStart = horizMargin
                marginEnd = horizMargin
                bottomMargin = bMargin
            }
            max = 100
            progress = 0
            progressDrawable = PillProgressBarDrawable.create(
                heightPx = pbHeightPx,
                progressColor = themeStyle.accentColor
            )
            visibility = View.INVISIBLE
        }
        mediaClipContainer.addView(progressBar)

        val fallbackPadPx = TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, 10f, metrics).toInt()
        val fallbackTitleText = TextView(context).apply {
            layoutParams = FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT,
                FrameLayout.LayoutParams.MATCH_PARENT
            )
            setPadding(fallbackPadPx, fallbackPadPx, fallbackPadPx, fallbackPadPx)
            gravity = Gravity.CENTER
            setTextColor(themeStyle.titleColor)
            themeStyle.typeface?.let { typeface = it }
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
            maxLines = 3
            ellipsize = TextUtils.TruncateAt.END
            visibility = View.INVISIBLE
        }
        mediaClipContainer.addView(fallbackTitleText)

        cardContainer.addView(mediaClipContainer)
        root.addView(cardContainer)

        val titleText = TextView(context).apply {
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply {
                topMargin = TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, 6f, metrics).toInt()
            }
            setTextColor(themeStyle.titleColor)
            themeStyle.typeface?.let { typeface = it }
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f)
            isSingleLine = true
            maxLines = 1
            ellipsize = TextUtils.TruncateAt.MARQUEE
            marqueeRepeatLimit = -1
            visibility = if (showLabels) View.VISIBLE else View.GONE
        }.also { root.addView(it) }

        return LeanbackCardViewHolder(
            root = root,
            cardContainer = cardContainer,
            posterImage = posterImage,
            titleText = titleText,
            progressBar = progressBar,
            cornerRadiusPx = cornerRadiusPx,
            adapter = this,
            watchedBadgeView = watchedBadgeView,
            emojiCoverView = emojiCoverView,
            fallbackTitleText = fallbackTitleText,
            progressBarHeightPx = pbHeightPx,
            mediaClipContainer = mediaClipContainer
        ).also {
            it.lastProgressAccentColor = themeStyle.accentColor
        }
    }

    private val prefetchedKeys = LinkedHashSet<String>()
    private val loadingProfileCache = HorizontalPrefetchProfileCache()

    internal var loadingProfileProvider: ((Context) -> HomeImageLoadingProfile)?
        get() = loadingProfileCache.providerOverride
        set(value) {
            loadingProfileCache.providerOverride = value
        }

    internal fun resolveLoadingProfile(context: Context): HomeImageLoadingProfile =
        loadingProfileCache.get(context)

    override fun onBindViewHolder(holder: LeanbackCardViewHolder, position: Int) {
        holder.adapter = this
        val item = items[position]
        holder.bind(item, cardWidthPx, cardHeightPx, cornerRadiusPx, showLabels)
    }

    private fun hasRealItems(list: List<ModernCarouselItem>): Boolean {
        for (i in list.indices) {
            val item = list[i]
            val url = item.imageUrl ?: item.heroPreview.poster ?: item.heroPreview.backdrop
            if (!url.isNullOrBlank() && !url.trim().isPlaceholder()) {
                return true
            }
        }
        return false
    }

    private fun scheduleInitialEdgePrefetch(rv: RecyclerView, list: List<ModernCarouselItem>) {
        if (list.size <= 1 || !hasRealItems(list)) return
        rv.post {
            if (isHomeStartCalmActive()) return@post
            if (attachedRecyclerView === rv &&
                rv.isAttachedToWindow &&
                hasRealItems(items) &&
                (rv.hasFocus() || LeanbackArtworkLoader.isRowNearViewport(rv))
            ) {
                val (firstVisible, lastVisible) = LeanbackArtworkLoader.resolveVisibleBounds(rv)
                if (lastVisible < 0 || firstVisible > 0 || items.size > lastVisible + 1) {
                    prefetchFromVisibleRange(rv.context)
                }
            }
        }
    }

    private fun prefetchItemAt(context: Context, imageLoader: coil3.ImageLoader, index: Int) {
        val nextItem = items.getOrNull(index) ?: return
        val wPx = cardWidthPx.coerceAtLeast(1)
        val hPx = cardHeightPx.coerceAtLeast(1)
        val nextUrl = nextItem.imageUrl ?: nextItem.heroPreview.poster ?: nextItem.heroPreview.backdrop
        val cwPayload = nextItem.payload as? ModernPayload.ContinueWatching
        LeanbackArtworkLoader.prefetch(
            context = context,
            imageLoader = imageLoader,
            imageUrl = nextUrl,
            fallbackUrl = cwPayload?.fallbackImageUrl ?: nextItem.metaPreview?.rawPosterUrl,
            widthPx = wPx,
            heightPx = hPx,
            blurred = false,
            isCollectionCover = nextItem.payload is ModernPayload.CollectionFolder,
            prefetchedKeysTracker = prefetchedKeys,
            priority = backgroundPosterPriority()
        )
    }

    private fun prefetchRowIndices(
        context: Context,
        focusedPosition: Int,
        firstVisiblePosition: Int,
        lastVisiblePosition: Int,
        aheadCount: Int? = null,
        behindCount: Int? = null
    ) {
        val count = items.size
        if (count <= 1) return
        val resolvedAhead = aheadCount ?: resolveLoadingProfile(context).horizontalPrefetchAhead
        val resolvedBehind = behindCount ?: resolveLoadingProfile(context).horizontalPrefetchBehind
        val indices = LeanbackArtworkLoader.computeHorizontalPrefetchIndices(
            focusedPosition = focusedPosition,
            firstVisiblePosition = firstVisiblePosition,
            lastVisiblePosition = lastVisiblePosition,
            itemCount = count,
            aheadCount = resolvedAhead,
            behindCount = resolvedBehind
        )
        if (indices.isEmpty()) return
        val imageLoader = SingletonImageLoader.get(context)
        for (i in indices.indices) {
            prefetchItemAt(context, imageLoader, indices[i])
        }
    }

    @JvmOverloads
    fun prefetchFromVisibleRange(
        context: Context,
        aheadCount: Int? = null,
        behindCount: Int? = null
    ) {
        val rv = attachedRecyclerView ?: return
        val count = items.size
        if (count <= 1 || !hasRealItems(items)) return
        val (firstVisible, lastVisible) = LeanbackArtworkLoader.resolveVisibleBounds(rv)
        val focusedPosition = (rv as? BaseGridView)?.selectedPosition
            ?.takeIf { it in 0 until count }
            ?: if (firstVisible >= 0) firstVisible else 0
        prefetchRowIndices(
            context = context,
            focusedPosition = focusedPosition,
            firstVisiblePosition = firstVisible,
            lastVisiblePosition = lastVisible,
            aheadCount = aheadCount,
            behindCount = behindCount
        )
    }

    @JvmOverloads
    fun onFocusedPositionChanged(
        context: Context,
        position: Int,
        aheadCount: Int? = null,
        behindCount: Int? = null
    ) {
        val count = items.size
        if (count <= 1) return
        val isHoldingHorizontal = (attachedRecyclerView as? ModernInteropHorizontalGridView)?.isHoldingHorizontalKey == true
        if (isHoldingHorizontal &&
            lastHorizontalPrefetchPosition != RecyclerView.NO_POSITION &&
            kotlin.math.abs(position - lastHorizontalPrefetchPosition) < HORIZONTAL_HOLD_PREFETCH_STRIDE
        ) {
            return
        }
        lastHorizontalPrefetchPosition = position
        val (firstVisible, lastVisible) = LeanbackArtworkLoader.resolveVisibleBounds(attachedRecyclerView)
        prefetchRowIndices(
            context = context,
            focusedPosition = position,
            firstVisiblePosition = firstVisible,
            lastVisiblePosition = lastVisible,
            aheadCount = aheadCount,
            behindCount = behindCount
        )
    }

    override fun onViewRecycled(holder: LeanbackCardViewHolder) {
        holder.unbind()
    }

    companion object {
        internal const val HORIZONTAL_HOLD_PREFETCH_STRIDE = 3
    }
}

internal fun resolveRowTargetGlowColor(
    grid: HorizontalGridView?,
    cardIndex: Int,
    fallbackItem: ModernCarouselItem?
): Int {
    val vh = grid?.findViewHolderForAdapterPosition(cardIndex) as? LeanbackCardViewHolder
    if (vh != null && vh.currentDominantColor != 0 &&
        vh.currentDominantColor != Color.WHITE &&
        vh.currentDominantColor != Color.BLACK
    ) {
        return vh.currentDominantColor
    }
    if (fallbackItem != null) {
        val rawUrl = fallbackItem.imageUrl ?: fallbackItem.heroPreview.poster ?: fallbackItem.heroPreview.backdrop
        val colorCacheKey = rawUrl?.takeIf { !it.isBlank() && !it.trim().isPlaceholder() } ?: fallbackItem.key
        val cachedColor = LeanbackColorEngine.getCachedColor(colorCacheKey)
        if (cachedColor != null && cachedColor != 0 && cachedColor != Color.WHITE && cachedColor != Color.BLACK) {
            return cachedColor
        }
    }
    return DEFAULT_MODERN_FOCUS_COLOR
}
