package com.nuvio.tv.ui.screens.settings.nativeengine

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.ColorFilter
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PixelFormat
import android.graphics.RectF
import android.graphics.drawable.Drawable
import android.util.TypedValue
import android.view.View
import androidx.core.graphics.ColorUtils
import com.nuvio.tv.domain.model.SettingsUiStyle

internal fun Context.dpToPx(dp: Float): Int =
    TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, dp, resources.displayMetrics).toInt()

internal fun Context.dpToPxFloat(dp: Float): Float =
    TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, dp, resources.displayMetrics)

/**
 * Zero-allocation Drawable rendering row/tab/chip background and focus ring across all 3
 * [SettingsUiStyle] modes (`CLASSIC`, `ZEN`, `HORIZON`) directly in Android's draw phase.
 */
internal class SettingsFocusBackgroundDrawable(
    private val density: Float
) : Drawable() {

    private val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
    private val strokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE }
    private val rect = RectF()

    var fillColor: Int = Color.TRANSPARENT
    var strokeColor: Int = Color.TRANSPARENT
    var strokeWidthPx: Float = 0f
    var cornerRadiusPx: Float = 12f * density
    var pillCorners: Boolean = false

    fun applyRowState(
        theme: FastSettingsThemeStyle,
        focused: Boolean,
        selected: Boolean = false,
        enabled: Boolean = true,
        tallRow: Boolean = false,
        isTopBarTab: Boolean = false,
        isRailButton: Boolean = false
    ) {
        val alphaScale = if (enabled) 1f else 0.4f
        val d = density
        if (isTopBarTab) {
            pillCorners = true
            fillColor = when {
                focused -> theme.secondaryArgb
                selected -> theme.selectedFillArgb
                else -> Color.TRANSPARENT
            }
            strokeColor = Color.TRANSPARENT
            strokeWidthPx = 0f
        } else if (isRailButton) {
            when (theme.uiStyle) {
                SettingsUiStyle.CLASSIC -> {
                    pillCorners = true
                    fillColor = if (focused || selected) theme.backgroundCardArgb else theme.backgroundArgb
                    strokeColor = when {
                        focused -> theme.focusRingArgb
                        selected -> ColorUtils.setAlphaComponent(theme.focusRingArgb, 160)
                        else -> Color.TRANSPARENT
                    }
                    strokeWidthPx = when {
                        focused -> 2f * d
                        selected -> 1f * d
                        else -> 0f
                    }
                }
                SettingsUiStyle.ZEN, SettingsUiStyle.HORIZON -> {
                    pillCorners = false
                    cornerRadiusPx = 12f * d
                    fillColor = if (focused) theme.focusFillArgb else Color.TRANSPARENT
                    strokeColor = Color.TRANSPARENT
                    strokeWidthPx = 0f
                }
            }
        } else {
            when (theme.uiStyle) {
                SettingsUiStyle.CLASSIC -> {
                    pillCorners = !tallRow
                    cornerRadiusPx = 16f * d
                    fillColor = if (selected) theme.selectedFillArgb else theme.backgroundArgb
                    strokeColor = if (focused) {
                        ColorUtils.setAlphaComponent(theme.focusRingArgb, (255 * alphaScale).toInt())
                    } else {
                        Color.TRANSPARENT
                    }
                    strokeWidthPx = if (focused) 2f * d else 0f
                }
                SettingsUiStyle.ZEN -> {
                    pillCorners = false
                    cornerRadiusPx = 12f * d
                    fillColor = when {
                        focused -> theme.focusFillArgb
                        selected -> theme.selectedFillArgb
                        else -> Color.TRANSPARENT
                    }
                    strokeColor = Color.TRANSPARENT
                    strokeWidthPx = 0f
                }
                SettingsUiStyle.HORIZON -> {
                    pillCorners = false
                    cornerRadiusPx = 10f * d
                    fillColor = when {
                        focused -> theme.focusFillArgb
                        selected -> theme.selectedFillArgb
                        else -> Color.TRANSPARENT
                    }
                    strokeColor = Color.TRANSPARENT
                    strokeWidthPx = 0f
                }
            }
        }
        invalidateSelf()
    }

    override fun draw(canvas: Canvas) {
        val b = bounds
        if (b.width() <= 0 || b.height() <= 0) return
        val radius = if (pillCorners) b.height() * 0.5f else cornerRadiusPx

        if (fillColor != Color.TRANSPARENT && Color.alpha(fillColor) > 0) {
            fillPaint.color = fillColor
            rect.set(b.left.toFloat(), b.top.toFloat(), b.right.toFloat(), b.bottom.toFloat())
            canvas.drawRoundRect(rect, radius, radius, fillPaint)
        }
        if (strokeWidthPx > 0f && strokeColor != Color.TRANSPARENT && Color.alpha(strokeColor) > 0) {
            strokePaint.color = strokeColor
            strokePaint.strokeWidth = strokeWidthPx
            val half = strokeWidthPx * 0.5f
            rect.set(b.left + half, b.top + half, b.right - half, b.bottom - half)
            val adjRadius = (radius - half).coerceAtLeast(0f)
            canvas.drawRoundRect(rect, adjRadius, adjRadius, strokePaint)
        }
    }

    override fun setAlpha(alpha: Int) {
        fillPaint.alpha = alpha
        strokePaint.alpha = alpha
        invalidateSelf()
    }

    override fun setColorFilter(colorFilter: ColorFilter?) {
        fillPaint.colorFilter = colorFilter
        strokePaint.colorFilter = colorFilter
        invalidateSelf()
    }

    @Deprecated("Deprecated in Java")
    override fun getOpacity(): Int = PixelFormat.TRANSLUCENT
}

/**
 * Lightweight native pill switch (44dp x 24dp) drawn on Canvas with zero ViewGroup inflation.
 */
internal class SettingsNativeTogglePillView(context: Context) : View(context) {
    private val trackPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
    private val borderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE }
    private val thumbPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
    private val trackRect = RectF()

    var checked: Boolean = false
        set(value) {
            if (field != value) {
                field = value
                invalidate()
            }
        }
    var enabledVisual: Boolean = true
        set(value) {
            if (field != value) {
                field = value
                invalidate()
            }
        }
    var accentColor: Int = Color.parseColor("#38BDF8")
        set(value) {
            if (field != value) {
                field = value
                invalidate()
            }
        }
    var offTrackColor: Int = Color.parseColor("#2A2A32")
        set(value) {
            if (field != value) {
                field = value
                invalidate()
            }
        }
    var borderColor: Int = ColorUtils.setAlphaComponent(Color.WHITE, 48)
        set(value) {
            if (field != value) {
                field = value
                invalidate()
            }
        }
    var thumbOnColor: Int = Color.BLACK
        set(value) {
            if (field != value) {
                field = value
                invalidate()
            }
        }
    var thumbOffColor: Int = Color.WHITE
        set(value) {
            if (field != value) {
                field = value
                invalidate()
            }
        }

    init {
        isFocusable = false
        isFocusableInTouchMode = false
    }

    override fun onDraw(canvas: Canvas) {
        val w = width.toFloat()
        val h = height.toFloat()
        if (w <= 0f || h <= 0f) return
        val d = resources.displayMetrics.density
        val alphaFactor = if (enabledVisual) 1f else 0.4f
        val r = h * 0.5f

        val rawTrack = if (checked) accentColor else offTrackColor
        trackPaint.color = ColorUtils.setAlphaComponent(rawTrack, (Color.alpha(rawTrack) * alphaFactor).toInt())
        trackRect.set(0f, 0f, w, h)
        canvas.drawRoundRect(trackRect, r, r, trackPaint)

        if (!checked) {
            borderPaint.strokeWidth = 1f * d
            borderPaint.color = ColorUtils.setAlphaComponent(borderColor, (Color.alpha(borderColor) * alphaFactor).toInt())
            val half = borderPaint.strokeWidth * 0.5f
            trackRect.set(half, half, w - half, h - half)
            canvas.drawRoundRect(trackRect, r - half, r - half, borderPaint)
        }

        val thumbRadius = (h - 6f * d) * 0.5f
        val isRtl = layoutDirection == LAYOUT_DIRECTION_RTL
        val onRight = if (isRtl) !checked else checked
        val cx = if (onRight) w - r else r
        val cy = r
        val rawThumb = if (checked) thumbOnColor else thumbOffColor
        thumbPaint.color = ColorUtils.setAlphaComponent(rawThumb, (Color.alpha(rawThumb) * alphaFactor).toInt())
        canvas.drawCircle(cx, cy, thumbRadius, thumbPaint)
    }
}

/**
 * Lightweight native slider progress bar drawn directly on Canvas with RTL support.
 */
internal class SettingsNativeSliderBarView(context: Context) : View(context) {
    private val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
    private val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
    private val thumbPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
    private val trackRect = RectF()

    var progressFraction: Float = 0f
        set(value) {
            val clamped = value.coerceIn(0f, 1f)
            if (field != clamped) {
                field = clamped
                invalidate()
            }
        }
    var enabledVisual: Boolean = true
        set(value) {
            if (field != value) {
                field = value
                invalidate()
            }
        }
    var activeColor: Int = Color.parseColor("#38BDF8")
        set(value) {
            if (field != value) {
                field = value
                invalidate()
            }
        }
    var trackColor: Int = ColorUtils.setAlphaComponent(Color.WHITE, 46)
        set(value) {
            if (field != value) {
                field = value
                invalidate()
            }
        }
    var thumbColor: Int = Color.WHITE
        set(value) {
            if (field != value) {
                field = value
                invalidate()
            }
        }

    init {
        isFocusable = false
        isFocusableInTouchMode = false
    }

    override fun onDraw(canvas: Canvas) {
        val w = width.toFloat()
        val h = height.toFloat()
        if (w <= 0f || h <= 0f) return
        val d = resources.displayMetrics.density
        val alphaFactor = if (enabledVisual) 1f else 0.4f
        val barH = 5f * d
        val thumbR = 6.5f * d
        val cy = h * 0.5f
        val startX = thumbR
        val endX = (w - thumbR).coerceAtLeast(startX)
        val span = (endX - startX).coerceAtLeast(1f)
        val isRtl = layoutDirection == LAYOUT_DIRECTION_RTL

        bgPaint.color = ColorUtils.setAlphaComponent(trackColor, (Color.alpha(trackColor) * alphaFactor).toInt())
        trackRect.set(startX, cy - barH * 0.5f, endX, cy + barH * 0.5f)
        canvas.drawRoundRect(trackRect, barH * 0.5f, barH * 0.5f, bgPaint)

        val thumbX = if (isRtl) endX - span * progressFraction else startX + span * progressFraction
        fillPaint.color = ColorUtils.setAlphaComponent(activeColor, (Color.alpha(activeColor) * alphaFactor).toInt())
        if (isRtl) {
            trackRect.set(thumbX, cy - barH * 0.5f, endX, cy + barH * 0.5f)
        } else {
            trackRect.set(startX, cy - barH * 0.5f, thumbX, cy + barH * 0.5f)
        }
        canvas.drawRoundRect(trackRect, barH * 0.5f, barH * 0.5f, fillPaint)

        thumbPaint.color = ColorUtils.setAlphaComponent(thumbColor, (Color.alpha(thumbColor) * alphaFactor).toInt())
        canvas.drawCircle(thumbX, cy, thumbR, thumbPaint)
    }
}

/**
 * Crisp geometric vector icon view drawn directly on Canvas — eliminates vector inflation
 * and Compose ImageVector overhead for all Rail & Settings rows.
 */
internal class SettingsNativeIconView(context: Context) : View(context) {
    private val strokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
        strokeJoin = Paint.Join.ROUND
    }
    private val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
    }
    private val path = Path()
    private val rect = RectF()

    var iconKind: FastSettingsIconKind = FastSettingsIconKind.NONE
        set(value) {
            if (field != value) {
                field = value
                invalidate()
            }
        }
    var tintColor: Int = Color.WHITE
        set(value) {
            if (field != value) {
                field = value
                invalidate()
            }
        }

    init {
        isFocusable = false
        isFocusableInTouchMode = false
    }

    override fun onDraw(canvas: Canvas) {
        if (iconKind == FastSettingsIconKind.NONE) return
        val w = width.toFloat()
        val h = height.toFloat()
        if (w <= 0f || h <= 0f) return
        val s = minOf(w, h)
        val ox = (w - s) * 0.5f
        val oy = (h - s) * 0.5f
        val sw = (s * 0.095f).coerceAtLeast(1.5f)
        strokePaint.color = tintColor
        strokePaint.strokeWidth = sw
        fillPaint.color = tintColor
        path.reset()

        when (iconKind) {
            FastSettingsIconKind.PERSON -> {
                canvas.drawCircle(ox + s * 0.5f, oy + s * 0.34f, s * 0.16f, strokePaint)
                rect.set(ox + s * 0.2f, oy + s * 0.58f, ox + s * 0.8f, oy + s * 1.04f)
                canvas.drawArc(rect, 180f, 180f, false, strokePaint)
            }
            FastSettingsIconKind.PEOPLE, FastSettingsIconKind.GROUPS -> {
                canvas.drawCircle(ox + s * 0.38f, oy + s * 0.36f, s * 0.13f, strokePaint)
                canvas.drawCircle(ox + s * 0.67f, oy + s * 0.40f, s * 0.10f, strokePaint)
                rect.set(ox + s * 0.14f, oy + s * 0.58f, ox + s * 0.62f, oy + s * 0.96f)
                canvas.drawArc(rect, 180f, 180f, false, strokePaint)
                rect.set(ox + s * 0.52f, oy + s * 0.60f, ox + s * 0.86f, oy + s * 0.92f)
                canvas.drawArc(rect, 180f, 180f, false, strokePaint)
            }
            FastSettingsIconKind.PALETTE -> {
                canvas.drawCircle(ox + s * 0.5f, oy + s * 0.5f, s * 0.34f, strokePaint)
                canvas.drawCircle(ox + s * 0.38f, oy + s * 0.40f, s * 0.055f, fillPaint)
                canvas.drawCircle(ox + s * 0.56f, oy + s * 0.36f, s * 0.055f, fillPaint)
                canvas.drawCircle(ox + s * 0.64f, oy + s * 0.52f, s * 0.055f, fillPaint)
            }
            FastSettingsIconKind.GRID, FastSettingsIconKind.DASHBOARD -> {
                val r = s * 0.06f
                rect.set(ox + s * 0.16f, oy + s * 0.16f, ox + s * 0.45f, oy + s * 0.45f)
                canvas.drawRoundRect(rect, r, r, strokePaint)
                rect.set(ox + s * 0.55f, oy + s * 0.16f, ox + s * 0.84f, oy + s * 0.45f)
                canvas.drawRoundRect(rect, r, r, strokePaint)
                rect.set(ox + s * 0.16f, oy + s * 0.55f, ox + s * 0.45f, oy + s * 0.84f)
                canvas.drawRoundRect(rect, r, r, strokePaint)
                rect.set(ox + s * 0.55f, oy + s * 0.55f, ox + s * 0.84f, oy + s * 0.84f)
                canvas.drawRoundRect(rect, r, r, strokePaint)
            }
            FastSettingsIconKind.EXPLORE -> {
                canvas.drawCircle(ox + s * 0.5f, oy + s * 0.5f, s * 0.34f, strokePaint)
                path.moveTo(ox + s * 0.38f, oy + s * 0.62f)
                path.lineTo(ox + s * 0.45f, oy + s * 0.45f)
                path.lineTo(ox + s * 0.62f, oy + s * 0.38f)
                path.lineTo(ox + s * 0.55f, oy + s * 0.55f)
                path.close()
                canvas.drawPath(path, fillPaint)
            }
            FastSettingsIconKind.PLAY, FastSettingsIconKind.DISPLAY, FastSettingsIconKind.VIDEO -> {
                path.moveTo(ox + s * 0.32f, oy + s * 0.24f)
                path.lineTo(ox + s * 0.76f, oy + s * 0.50f)
                path.lineTo(ox + s * 0.32f, oy + s * 0.76f)
                path.close()
                canvas.drawPath(path, fillPaint)
            }
            FastSettingsIconKind.LINK, FastSettingsIconKind.HUB -> {
                rect.set(ox + s * 0.14f, oy + s * 0.36f, ox + s * 0.52f, oy + s * 0.64f)
                canvas.drawRoundRect(rect, s * 0.14f, s * 0.14f, strokePaint)
                rect.set(ox + s * 0.48f, oy + s * 0.36f, ox + s * 0.86f, oy + s * 0.64f)
                canvas.drawRoundRect(rect, s * 0.14f, s * 0.14f, strokePaint)
            }
            FastSettingsIconKind.EXTENSION, FastSettingsIconKind.LAYERS, FastSettingsIconKind.DEPTH -> {
                rect.set(ox + s * 0.22f, oy + s * 0.22f, ox + s * 0.78f, oy + s * 0.78f)
                canvas.drawRoundRect(rect, s * 0.10f, s * 0.10f, strokePaint)
                canvas.drawLine(ox + s * 0.5f, oy + s * 0.22f, ox + s * 0.5f, oy + s * 0.78f, strokePaint)
                canvas.drawLine(ox + s * 0.22f, oy + s * 0.5f, ox + s * 0.78f, oy + s * 0.5f, strokePaint)
            }
            FastSettingsIconKind.SYNC, FastSettingsIconKind.RESET, FastSettingsIconKind.HISTORY -> {
                rect.set(ox + s * 0.20f, oy + s * 0.20f, ox + s * 0.80f, oy + s * 0.80f)
                canvas.drawArc(rect, -45f, 270f, false, strokePaint)
                path.moveTo(ox + s * 0.66f, oy + s * 0.18f)
                path.lineTo(ox + s * 0.82f, oy + s * 0.30f)
                path.lineTo(ox + s * 0.64f, oy + s * 0.36f)
                canvas.drawPath(path, strokePaint)
            }
            FastSettingsIconKind.BUILD, FastSettingsIconKind.TUNE, FastSettingsIconKind.SETTINGS -> {
                canvas.drawLine(ox + s * 0.18f, oy + s * 0.32f, ox + s * 0.82f, oy + s * 0.32f, strokePaint)
                canvas.drawLine(ox + s * 0.18f, oy + s * 0.68f, ox + s * 0.82f, oy + s * 0.68f, strokePaint)
                canvas.drawCircle(ox + s * 0.38f, oy + s * 0.32f, s * 0.09f, fillPaint)
                canvas.drawCircle(ox + s * 0.64f, oy + s * 0.68f, s * 0.09f, fillPaint)
            }
            FastSettingsIconKind.INFO -> {
                canvas.drawCircle(ox + s * 0.5f, oy + s * 0.5f, s * 0.34f, strokePaint)
                canvas.drawCircle(ox + s * 0.5f, oy + s * 0.34f, s * 0.045f, fillPaint)
                canvas.drawLine(ox + s * 0.5f, oy + s * 0.46f, ox + s * 0.5f, oy + s * 0.68f, strokePaint)
            }
            FastSettingsIconKind.BUG -> {
                rect.set(ox + s * 0.32f, oy + s * 0.30f, ox + s * 0.68f, oy + s * 0.78f)
                canvas.drawRoundRect(rect, s * 0.18f, s * 0.18f, strokePaint)
                canvas.drawLine(ox + s * 0.18f, oy + s * 0.45f, ox + s * 0.32f, oy + s * 0.45f, strokePaint)
                canvas.drawLine(ox + s * 0.68f, oy + s * 0.45f, ox + s * 0.82f, oy + s * 0.45f, strokePaint)
                canvas.drawLine(ox + s * 0.18f, oy + s * 0.63f, ox + s * 0.32f, oy + s * 0.63f, strokePaint)
                canvas.drawLine(ox + s * 0.68f, oy + s * 0.63f, ox + s * 0.82f, oy + s * 0.63f, strokePaint)
            }
            FastSettingsIconKind.VOLUME -> {
                path.moveTo(ox + s * 0.20f, oy + s * 0.40f)
                path.lineTo(ox + s * 0.36f, oy + s * 0.40f)
                path.lineTo(ox + s * 0.54f, oy + s * 0.24f)
                path.lineTo(ox + s * 0.54f, oy + s * 0.76f)
                path.lineTo(ox + s * 0.36f, oy + s * 0.60f)
                path.lineTo(ox + s * 0.20f, oy + s * 0.60f)
                path.close()
                canvas.drawPath(path, fillPaint)
                rect.set(ox + s * 0.56f, oy + s * 0.32f, ox + s * 0.78f, oy + s * 0.68f)
                canvas.drawArc(rect, -50f, 100f, false, strokePaint)
            }
            FastSettingsIconKind.SUBTITLES, FastSettingsIconKind.DESCRIPTION -> {
                rect.set(ox + s * 0.16f, oy + s * 0.24f, ox + s * 0.84f, oy + s * 0.76f)
                canvas.drawRoundRect(rect, s * 0.08f, s * 0.08f, strokePaint)
                canvas.drawLine(ox + s * 0.28f, oy + s * 0.50f, ox + s * 0.56f, oy + s * 0.50f, strokePaint)
                canvas.drawLine(ox + s * 0.28f, oy + s * 0.64f, ox + s * 0.72f, oy + s * 0.64f, strokePaint)
            }
            FastSettingsIconKind.CLOUD_DOWNLOAD, FastSettingsIconKind.NETWORK -> {
                rect.set(ox + s * 0.18f, oy + s * 0.34f, ox + s * 0.82f, oy + s * 0.68f)
                canvas.drawRoundRect(rect, s * 0.16f, s * 0.16f, strokePaint)
                canvas.drawLine(ox + s * 0.50f, oy + s * 0.44f, ox + s * 0.50f, oy + s * 0.78f, strokePaint)
            }
            FastSettingsIconKind.DNS, FastSettingsIconKind.AGENDA, FastSettingsIconKind.LIST, FastSettingsIconKind.PLAYLIST, FastSettingsIconKind.REORDER -> {
                canvas.drawLine(ox + s * 0.20f, oy + s * 0.30f, ox + s * 0.80f, oy + s * 0.30f, strokePaint)
                canvas.drawLine(ox + s * 0.20f, oy + s * 0.50f, ox + s * 0.80f, oy + s * 0.50f, strokePaint)
                canvas.drawLine(ox + s * 0.20f, oy + s * 0.70f, ox + s * 0.80f, oy + s * 0.70f, strokePaint)
            }
            FastSettingsIconKind.FAST_FORWARD, FastSettingsIconKind.QUEUE_NEXT -> {
                path.moveTo(ox + s * 0.20f, oy + s * 0.28f)
                path.lineTo(ox + s * 0.48f, oy + s * 0.50f)
                path.lineTo(ox + s * 0.20f, oy + s * 0.72f)
                path.close()
                path.moveTo(ox + s * 0.52f, oy + s * 0.28f)
                path.lineTo(ox + s * 0.80f, oy + s * 0.50f)
                path.lineTo(ox + s * 0.52f, oy + s * 0.72f)
                path.close()
                canvas.drawPath(path, fillPaint)
            }
            FastSettingsIconKind.FOLDER, FastSettingsIconKind.PHOTO -> {
                rect.set(ox + s * 0.16f, oy + s * 0.28f, ox + s * 0.84f, oy + s * 0.76f)
                canvas.drawRoundRect(rect, s * 0.08f, s * 0.08f, strokePaint)
                canvas.drawLine(ox + s * 0.16f, oy + s * 0.42f, ox + s * 0.84f, oy + s * 0.42f, strokePaint)
            }
            FastSettingsIconKind.POWER -> {
                rect.set(ox + s * 0.22f, oy + s * 0.24f, ox + s * 0.78f, oy + s * 0.80f)
                canvas.drawArc(rect, -55f, 290f, false, strokePaint)
                canvas.drawLine(ox + s * 0.50f, oy + s * 0.16f, ox + s * 0.50f, oy + s * 0.50f, strokePaint)
            }
            FastSettingsIconKind.SIDEBAR -> {
                rect.set(ox + s * 0.16f, oy + s * 0.22f, ox + s * 0.84f, oy + s * 0.78f)
                canvas.drawRoundRect(rect, s * 0.08f, s * 0.08f, strokePaint)
                canvas.drawLine(ox + s * 0.38f, oy + s * 0.22f, ox + s * 0.38f, oy + s * 0.78f, strokePaint)
            }
            FastSettingsIconKind.FOCUS, FastSettingsIconKind.ROUNDED -> {
                rect.set(ox + s * 0.20f, oy + s * 0.20f, ox + s * 0.80f, oy + s * 0.80f)
                canvas.drawRoundRect(rect, s * 0.18f, s * 0.18f, strokePaint)
                canvas.drawCircle(ox + s * 0.50f, oy + s * 0.50f, s * 0.10f, fillPaint)
            }
            FastSettingsIconKind.NONE -> Unit
        }
    }
}
