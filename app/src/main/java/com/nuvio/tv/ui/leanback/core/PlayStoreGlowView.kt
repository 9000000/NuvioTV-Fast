package com.nuvio.tv.ui.leanback.core

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.util.AttributeSet
import android.util.TypedValue
import android.view.View
import androidx.core.graphics.ColorUtils

/**
 * High-fidelity 3-tier Skia Gaussian Bloom Glow View for Android TV.
 * Renders atmospheric neon bloom around cards with round stroke caps,
 * synchronized with card corner radius or circular avatars.
 *
 * Optimization:
 * - Shares immutable [BlurMaskFilter] instances across all ViewHolders via a static cache.
 * - Allocates a `LAYER_TYPE_SOFTWARE` backing buffer ONLY while `visibility == VISIBLE`,
 *   releasing it (`LAYER_TYPE_NONE`) immediately on `GONE`/`INVISIBLE`/detach.
 */
class PlayStoreGlowView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
    defStyleAttr: Int = 0
) : View(context, attrs, defStyleAttr) {

    var glowColor: Int = Color.WHITE
        set(value) {
            if (field != value) {
                field = value
                updatePaints()
                syncSoftwareLayer()
                invalidate()
            }
        }

    var cornerRadiusPx: Float = 0f
        set(value) {
            if (field != value) {
                field = value
                invalidate()
            }
        }

    var isCircle: Boolean = false
        set(value) {
            if (field != value) {
                field = value
                invalidate()
            }
        }

    var drawCore: Boolean = true
        set(value) {
            if (field != value) {
                field = value
                invalidate()
            }
        }

    var glowSpreadPx: Float = 0f
        set(value) {
            if (field != value) {
                field = value
                updateFilters()
                syncSoftwareLayer()
                invalidate()
            }
        }

    var glowMarginPx: Float = 0f
        set(value) {
            if (field != value) {
                field = value
                invalidate()
            }
        }

    private val cardPath = Path()
    private val bloomPainter = SkiaFocusBloomPainter()
    private val corePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
        strokeJoin = Paint.Join.ROUND
    }

    init {
        isClickable = false
        isFocusable = false
        isFocusableInTouchMode = false
        updatePaints()
    }

    override fun setVisibility(visibility: Int) {
        super.setVisibility(visibility)
        syncSoftwareLayer()
    }

    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        syncSoftwareLayer()
    }

    override fun onDetachedFromWindow() {
        super.onDetachedFromWindow()
        if (layerType != LAYER_TYPE_NONE) {
            setLayerType(LAYER_TYPE_NONE, null)
        }
    }

    private fun syncSoftwareLayer() {
        val needsSoftwareLayer = isAttachedToWindow &&
            visibility == VISIBLE &&
            glowSpreadPx > 0f &&
            glowColor != 0
        val desiredLayer = if (needsSoftwareLayer) LAYER_TYPE_SOFTWARE else LAYER_TYPE_NONE
        if (layerType != desiredLayer) {
            setLayerType(desiredLayer, null)
        }
    }

    private fun updateFilters() {
        bloomPainter.updateSpread(glowSpreadPx)
        if (glowSpreadPx <= 0f) {
            corePaint.maskFilter = null
            return
        }
        val rCore = (glowSpreadPx * 0.15f).coerceAtLeast(1f)
        corePaint.maskFilter = LeanbackBlurFilterCache.get(rCore)
        corePaint.strokeWidth = TypedValue.applyDimension(
            TypedValue.COMPLEX_UNIT_DIP, 3.5f, resources.displayMetrics
        ).coerceAtLeast(2f)
    }

    private fun updatePaints() {
        if (glowColor == 0) return
        val coreColor = ColorUtils.blendARGB(glowColor, Color.WHITE, 0.15f)
        corePaint.color = ColorUtils.setAlphaComponent(coreColor, 255)
        bloomPainter.updateColor(glowColor)
    }

    override fun onDraw(canvas: Canvas) {
        if (glowColor == 0 || glowSpreadPx <= 0f) return
        val margin = if (glowMarginPx > 0f) glowMarginPx else glowSpreadPx
        val cardLeft = margin
        val cardTop = margin
        val cardRight = width - margin
        val cardBottom = height - margin
        if (cardRight <= cardLeft || cardBottom <= cardTop) return

        cardPath.reset()
        if (isCircle) {
            cardPath.addOval(cardLeft, cardTop, cardRight, cardBottom, Path.Direction.CW)
        } else if (cornerRadiusPx > 0f) {
            cardPath.addRoundRect(
                cardLeft,
                cardTop,
                cardRight,
                cardBottom,
                cornerRadiusPx,
                cornerRadiusPx,
                Path.Direction.CW
            )
        } else {
            cardPath.addRect(cardLeft, cardTop, cardRight, cardBottom, Path.Direction.CW)
        }

        bloomPainter.drawPath(canvas, cardPath)
        if (drawCore && corePaint.maskFilter != null) {
            canvas.drawPath(cardPath, corePaint)
        }
    }
}
