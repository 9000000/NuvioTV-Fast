package com.nuvio.tv.ui.leanback.core

import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import androidx.core.graphics.ColorUtils

/**
 * Shared zero-allocation 2-tier Skia Gaussian Bloom painter used across Home
 * ([com.nuvio.tv.ui.screens.home.ModernRowFloatingFocusRingView]), Leanback
 * ([PlayStoreGlowView]), and Compose TV ([com.nuvio.tv.ui.components.LightweightCard]).
 *
 * Keeping blur radii, stroke widths, and alpha falloff in one place guarantees every
 * screen renders the exact same outward+inward focus bloom as Home.
 */
class SkiaFocusBloomPainter {

    private val auraPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
        strokeJoin = Paint.Join.ROUND
    }

    private val midPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
        strokeJoin = Paint.Join.ROUND
    }

    private var lastSpreadPx: Float = -1f
    private var lastArgb: Int = 0
    private var lastAlphaScale: Float = -1f

    fun updateSpread(spreadPx: Float) {
        if (lastSpreadPx == spreadPx) return
        lastSpreadPx = spreadPx
        if (spreadPx <= 0f) {
            auraPaint.maskFilter = null
            midPaint.maskFilter = null
            return
        }
        auraPaint.maskFilter = LeanbackBlurFilterCache.get((spreadPx * AURA_BLUR_RATIO).coerceAtLeast(1f))
        midPaint.maskFilter = LeanbackBlurFilterCache.get((spreadPx * MID_BLUR_RATIO).coerceAtLeast(1f))
        auraPaint.strokeWidth = (spreadPx * AURA_STROKE_RATIO).coerceAtLeast(4f)
        midPaint.strokeWidth = (spreadPx * MID_STROKE_RATIO).coerceAtLeast(2f)
    }

    fun updateColor(argb: Int, alphaScale: Float = 1f) {
        if (argb == 0) return
        if (lastArgb == argb && lastAlphaScale == alphaScale) return
        lastArgb = argb
        lastAlphaScale = alphaScale
        auraPaint.color = ColorUtils.setAlphaComponent(
            argb,
            (AURA_ALPHA * alphaScale).toInt().coerceIn(0, 255)
        )
        midPaint.color = ColorUtils.setAlphaComponent(
            argb,
            (MID_ALPHA * alphaScale).toInt().coerceIn(0, 255)
        )
    }

    fun drawPath(canvas: Canvas, path: Path) {
        if (auraPaint.maskFilter != null) {
            canvas.drawPath(path, auraPaint)
        }
        if (midPaint.maskFilter != null) {
            canvas.drawPath(path, midPaint)
        }
    }

    fun drawRect(canvas: Canvas, left: Float, top: Float, right: Float, bottom: Float) {
        if (auraPaint.maskFilter != null) {
            canvas.drawRect(left, top, right, bottom, auraPaint)
        }
        if (midPaint.maskFilter != null) {
            canvas.drawRect(left, top, right, bottom, midPaint)
        }
    }

    companion object {
        const val AURA_BLUR_RATIO = 0.65f
        const val MID_BLUR_RATIO = 0.35f
        const val AURA_STROKE_RATIO = 0.75f
        const val MID_STROKE_RATIO = 0.40f
        const val AURA_ALPHA = 85
        const val MID_ALPHA = 185
    }
}
